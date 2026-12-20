#!/usr/bin/env bash
# Deploys the APPROVED brain only (spec §4/§21): one model, the knowledge gateway, the
# Telegram bot, timers, firewall. The studio itself is never uploaded here.
# Env: MODEL (hf repo:quant, required), BRAIN_API_KEY (optional), SSH_PORT (required)
set -euo pipefail
: "${MODEL:?missing}" "${SSH_PORT:?missing}"
# PUB_HOST / PUB_PORT: the public address the app uses (NAT: PUB_PORT outside -> 443 inside)
PUB_HOST="${PUB_HOST:-}"; PUB_PORT="${PUB_PORT:-}"
export DEBIAN_FRONTEND=noninteractive
D=/opt/shakhbat; mkdir -p $D/models $D/bin $D/brain $D/ops $D/kb $D/logs $D/tmp $D/backups
apt-get update -qq
apt-get install -y -qq curl unzip xz-utils ca-certificates openssl python3 libgomp1 ufw fail2ban unattended-upgrades >/dev/null
# llama.cpp official prebuilt (kept if already present)
if [ ! -x $D/bin/llama-server ]; then
  url=$(curl -s https://api.github.com/repos/ggml-org/llama.cpp/releases/latest | python3 -c 'import sys,json
d=json.load(sys.stdin); a=[x["browser_download_url"] for x in d.get("assets",[]) if "bin-ubuntu-x64" in x["name"] and (x["name"].endswith(".zip") or x["name"].endswith(".tar.gz"))]; print(a[0] if a else "")')
  mkdir -p $D/llama
  case "$url" in
    *.zip) curl -sL "$url" -o $D/tmp/llama.zip && unzip -q -o $D/tmp/llama.zip -d $D/llama && rm -f $D/tmp/llama.zip ;;
    *.tar.gz) curl -sL "$url" | tar -xz -C $D/llama ;;
  esac
  srv=$(find $D/llama -name llama-server -type f | head -1)
  if [ -z "$srv" ]; then   # one-time build, -j1 to stay gentle on the production CPU
    apt-get install -y -qq build-essential cmake git libcurl4-openssl-dev >/dev/null
    git clone -q --depth 1 https://github.com/ggml-org/llama.cpp $D/src
    cmake -S $D/src -B $D/src/b -DCMAKE_BUILD_TYPE=Release -DLLAMA_CURL=ON >/dev/null
    nice -n 19 cmake --build $D/src/b --target llama-server -j1 >/dev/null; srv=$D/src/b/bin/llama-server
  fi
  ln -sf "$srv" $D/bin/llama-server
fi
SRV=$(readlink -f $D/bin/llama-server); echo "llama-server: $($SRV --version 2>&1 | tail -1)"
# API key: given > existing > generated (then sent once to the owner's Telegram)
umask 077
newkey=0
if [ -n "${BRAIN_API_KEY:-}" ]; then printf '%s' "$BRAIN_API_KEY" > $D/api.key
elif [ ! -s $D/api.key ]; then python3 -c 'import secrets;print("shk-"+secrets.token_urlsafe(32),end="")' > $D/api.key; newkey=1; fi
umask 022
cp -f /root/up/brain/brain.py $D/brain/; cp -f /root/up/ops/*.py /root/up/ops/*.sh $D/ops/; chmod +x $D/ops/*
echo "$MODEL" > $D/model.txt
# download the approved weights ourselves (resumable), so the hashes are known and llama.cpp needs no HTTPS
REPO=${MODEL%%:*}; QUANT=${MODEL##*:}
read -r GG MM < <(curl -s "https://huggingface.co/api/models/$REPO" | python3 -c '
import sys,json; q=sys.argv[1].lower(); f=[x["rfilename"] for x in json.load(sys.stdin).get("siblings",[])]
g=[x for x in f if x.lower().endswith(".gguf") and q in x.lower() and "mmproj" not in x.lower() and "/" not in x]
m=sorted([x for x in f if "mmproj" in x.lower() and x.endswith(".gguf")], key=lambda x: (("bf16" not in x.lower()) and ("f16" not in x.lower()), x))
print(g[0] if g else "-", m[0] if m else "-")' "$QUANT")
[ "$GG" != "-" ] || { echo "MODEL_FILE_NOT_FOUND $MODEL"; exit 1; }
mkdir -p $D/models/$REPO
for f in $GG $MM; do
  [ "$f" = "-" ] && continue
  if [ ! -s "$D/models/$REPO/$f" ]; then
    nice -n 10 curl -sL --retry 5 -C - -o "$D/models/$REPO/$f.part" "https://huggingface.co/$REPO/resolve/main/$f" && mv "$D/models/$REPO/$f.part" "$D/models/$REPO/$f"
  fi
  echo "weights: $f $(du -h "$D/models/$REPO/$f" | cut -f1)"
done
MARGS="-m $D/models/$REPO/$GG"; [ "$MM" != "-" ] && MARGS="$MARGS --mmproj $D/models/$REPO/$MM"
# speed: reuse the cached long instructions instead of re-reading ~3000 tokens (~45 s) on every message
MARGS="$MARGS --cache-reuse 256"
$D/bin/llama-server --help 2>&1 | grep -q -- "--cache-ram" && MARGS="$MARGS --cache-ram 1024"
# old two-model services from the first install attempt are removed (models kept on disk)
for s in shakhbat-b; do systemctl disable --now $s 2>/dev/null || true; rm -f /etc/systemd/system/$s.service; done
cat > /etc/systemd/system/shakhbat-a.service <<UNIT
[Unit]
Description=Shakhbat brain model ($MODEL)
After=network-online.target
[Service]
Environment=LLAMA_CACHE=$D/models
Environment=LD_LIBRARY_PATH=$(dirname "$SRV")
ExecStart=$D/bin/llama-server $MARGS --host 127.0.0.1 --port 8080 -c 8192 -t 2 --api-key-file $D/api.key --jinja --reasoning-budget 0 -np 1 --no-webui
Restart=on-failure
RestartSec=10
MemoryMax=6G
[Install]
WantedBy=multi-user.target
UNIT
# self-signed certificate (kept across deploys so the app's pinned fingerprint stays valid)
mkdir -p $D/tls; chmod 700 $D/tls
if [ ! -s $D/tls/cert.pem ]; then
  SAN="DNS:shakhbat"; [ -n "$PUB_HOST" ] && SAN="$SAN,IP:$PUB_HOST"
  openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:prime256v1 -nodes -days 3650 \
    -subj "/CN=shakhbat" -addext "subjectAltName=$SAN" -keyout $D/tls/key.pem -out $D/tls/cert.pem 2>/dev/null
  chmod 600 $D/tls/key.pem; rm -f $D/.link_sent
fi
PIN=$(openssl x509 -in $D/tls/cert.pem -outform der | sha256sum | cut -c1-64)
echo "certificate pin: $PIN"
cat > /etc/systemd/system/shakhbat-brain.service <<UNIT
[Unit]
Description=Shakhbat knowledge gateway (RAG + API)
After=shakhbat-a.service
[Service]
Environment=BRAIN_TLS_PORT=443 BRAIN_TLS_CERT=$D/tls/cert.pem BRAIN_TLS_KEY=$D/tls/key.pem
ExecStart=/usr/bin/python3 $D/brain/brain.py
Restart=always
RestartSec=5
MemoryMax=600M
[Install]
WantedBy=multi-user.target
UNIT
cat > /etc/systemd/system/shakhbat-bot.service <<UNIT
[Unit]
Description=Shakhbat Telegram bot (owner only)
After=network-online.target
[Service]
ExecStart=/usr/bin/python3 $D/ops/bot.py
Restart=always
RestartSec=15
[Install]
WantedBy=multi-user.target
UNIT
# فريق الوكلاء (13 وكيل + مشرف) على 127.0.0.1:8095، يوصله العالم فقط عبر البوابة /team بنفس المفتاح.
# بيئة بايثون منفصلة حتى ما تخرب بايثون النظام. ترتيب المزودين يجي من agents.env (ما بيه أسرار).
if [ -d /root/up/agents ]; then
  apt-get install -y -qq python3-venv >/dev/null
  rm -rf $D/agents-src && cp -r /root/up/agents $D/agents-src
  [ -x $D/venv-agents/bin/pip ] || python3 -m venv $D/venv-agents
  $D/venv-agents/bin/pip install -q --upgrade pip >/dev/null
  $D/venv-agents/bin/pip install -q $D/agents-src >/dev/null
  # أدوات الرؤية (صورة←كرتون، قياس الأسلوب، فيديو←هيكل): MediaPipe يحتاج libEGL. إذا فشلت، الأساس يبقى شغال وتطلع «blocked» بالمختبر
  apt-get install -y -qq libegl1 libgles2 libgl1 libglib2.0-0 fonts-noto-core libfribidi0 libharfbuzz0b ffmpeg >/dev/null 2>&1 || true
  $D/venv-agents/bin/pip install -q "$D/agents-src[vision]" >/dev/null 2>&1 && echo "vision tools installed" || echo "vision tools NOT installed"
  mkdir -p $D/agents-data; chmod 700 $D/agents-data
  # وكيل محرك العظام: خادم OpenBone MCP الأصلي بـ Node 22 الرسمي (nodejs.org) بمجلد خاص، ما يلمس نظام السيرفر
  if [ -f $D/agents-src/openbone/openbone-mcp.mjs ]; then
    if [ ! -x $D/node/bin/node ] || ! $D/node/bin/node -e 'process.exit(+process.versions.node.split(".")[0] < 20)'; then
      NV=$(curl -s https://nodejs.org/dist/index.json | python3 -c 'import sys,json;print(next(x["version"] for x in json.load(sys.stdin) if x["version"].startswith("v22.")))')
      rm -rf $D/node && mkdir -p $D/node && curl -sL "https://nodejs.org/dist/$NV/node-$NV-linux-x64.tar.xz" | tar -xJ --strip-components=1 -C $D/node
    fi
    mkdir -p $D/openbone && cp -f $D/agents-src/openbone/openbone-mcp.mjs $D/agents-src/openbone/package.json $D/agents-src/openbone/LICENSE.openbone $D/openbone/
    (cd $D/openbone && PATH=$D/node/bin:$PATH nice -n 10 npm install --omit=dev --no-audit --no-fund -q >/dev/null 2>&1) && echo "openbone mcp: $($D/node/bin/node --version)" || echo "openbone mcp NOT installed"
  fi
  [ -f $D/agents.env ] || printf 'AGENT_PROVIDERS=%s\n' "${AGENT_PROVIDERS:-kilo,bunduq,local}" > $D/agents.env
  [ -n "${AGENT_PROVIDERS:-}" ] && sed -i "s/^AGENT_PROVIDERS=.*/AGENT_PROVIDERS=$AGENT_PROVIDERS/" $D/agents.env
  chmod 600 $D/agents.env
  cat > /etc/systemd/system/shakhbat-agents.service <<UNIT
[Unit]
Description=Shakhbat agent team (21 agents + studio tools, one shared model client)
After=network-online.target shakhbat-brain.service
[Service]
Environment=SHAKHBAT_HOME=$D
WorkingDirectory=$D
ExecStart=$D/venv-agents/bin/python -m app.main
Restart=always
RestartSec=10
MemoryMax=1536M
CPUQuota=150%
[Install]
WantedBy=multi-user.target
UNIT
  systemctl daemon-reload; systemctl enable -q shakhbat-agents; systemctl restart shakhbat-agents
  ok=0; for i in $(seq 1 24); do sleep 5; if curl -s -m 10 http://127.0.0.1:8095/health >/tmp/agents-health 2>/dev/null; then ok=1; break; fi; done
  if [ $ok = 1 ]; then head -c 400 /tmp/agents-health; echo; else echo "agents NOT healthy after 120s"; journalctl -u shakhbat-agents -n 30 --no-pager | tail -30; fi
fi
timer() { # name calendar command
cat > /etc/systemd/system/shakhbat-$1.service <<UNIT
[Unit]
Description=Shakhbat $1
[Service]
Type=oneshot
ExecStart=$3
UNIT
cat > /etc/systemd/system/shakhbat-$1.timer <<UNIT
[Unit]
Description=Shakhbat $1 timer
[Timer]
OnCalendar=$2
Persistent=true
[Install]
WantedBy=timers.target
UNIT
}
timer check  "*:0/5"                         "/usr/bin/python3 $D/ops/notify.py check"
timer daily  "*-*-* 00:00:00 Asia/Baghdad"   "/usr/bin/python3 $D/ops/notify.py daily"
timer clean  "*-*-* 00:10:00 Asia/Baghdad"   "/usr/bin/python3 $D/ops/cleanup.py --apply"
timer backup "*-*-* 00:20:00 Asia/Baghdad"   "/bin/bash $D/ops/backup.sh"
systemctl daemon-reload
systemctl enable -q shakhbat-a shakhbat-brain shakhbat-bot shakhbat-check.timer shakhbat-daily.timer shakhbat-clean.timer shakhbat-backup.timer
systemctl restart shakhbat-a shakhbat-brain shakhbat-bot
systemctl start shakhbat-check.timer shakhbat-daily.timer shakhbat-clean.timer shakhbat-backup.timer
# HTTPS without open ports: the server sits behind NAT, so Let's Encrypt cannot reach it.
# A Cloudflare quick tunnel (outbound connection only) gives an https://….trycloudflare.com address.
systemctl disable --now shakhbat-https 2>/dev/null || true; rm -f /etc/systemd/system/shakhbat-https.service
if [ ! -x /usr/local/bin/cloudflared ]; then
  curl -sL https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-linux-amd64 -o /usr/local/bin/cloudflared
  chmod +x /usr/local/bin/cloudflared
fi
cloudflared --version | head -1
cat > /etc/systemd/system/shakhbat-tunnel.service <<UNIT
[Unit]
Description=Shakhbat HTTPS tunnel (Cloudflare, outbound only)
After=network-online.target shakhbat-brain.service
[Service]
ExecStart=/usr/bin/python3 $D/ops/tunnel.py
Restart=always
RestartSec=15
MemoryMax=200M
[Install]
WantedBy=multi-user.target
UNIT
systemctl daemon-reload
# الأنفاق السريعة ما انحلّ اسمها (DNS) من هذا السيرفر؛ يتفعّل النفق بس إذا وُجد الملف tunnel.enabled
if [ -f $D/tunnel.enabled ]; then systemctl enable -q shakhbat-tunnel; systemctl restart shakhbat-tunnel
else systemctl disable --now shakhbat-tunnel 2>/dev/null || true; echo "tunnel: off"; fi
# firewall: SSH + the gateway's HTTPS (443 inside, forwarded from PUB_PORT); model and plain gateway stay local
ufw allow "$SSH_PORT"/tcp >/dev/null; ufw allow 443/tcp >/dev/null
for r in 80/tcp 8090/tcp; do ufw delete allow $r >/dev/null 2>&1 || true; done
ufw --force enable >/dev/null; ufw status | head -8
systemctl enable -q --now fail2ban; dpkg-reconfigure -f noninteractive unattended-upgrades >/dev/null 2>&1 || true
# wait for the model download + load
for i in $(seq 1 60); do
  [ "$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:8080/health)" = 200 ] && { echo "model ready"; break; }; sleep 10
done
curl -s -m 10 http://127.0.0.1:8090/health; echo
# local HTTPS check with the pinned certificate
code=$(curl -s -o /dev/null -w '%{http_code}' -m 15 --cacert $D/tls/cert.pem --resolve shakhbat:443:127.0.0.1 https://shakhbat:443/health || true)
echo "local https health: $code"
if [ -n "$PUB_HOST" ] && [ -n "$PUB_PORT" ]; then
  echo "https://$PUB_HOST:$PUB_PORT/v1#sha256=$PIN" > $D/link.txt; chmod 600 $D/link.txt
fi
( find $D/models -name "*.gguf" -exec sha256sum {} \; ) | tee $D/models.sha256
systemctl --no-pager --lines=0 status shakhbat-a shakhbat-brain shakhbat-bot shakhbat-agents | grep -E "●|Active|Memory" || true
systemctl list-timers 'shakhbat-*' --no-pager | head -8
free -m; df -h / | tail -1
[ $newkey = 1 ] && rm -f $D/.link_sent
if [ -s $D/link.txt ] && [ ! -f $D/.link_sent ] && [ "$code" = 200 ] && [ -s $D/tg.token ] && [ -s $D/tg.chat ]; then
  python3 - <<PY && touch $D/.link_sent && echo "app link (address + key) sent to the owner's Telegram (not printed here)"
import sys; sys.path.insert(0, "$D/ops"); from tg import send
k = open("$D/api.key").read().strip(); l = open("$D/link.txt").read().strip()
ok = send("🔑 ربط تطبيق شخبط بسيرفرك (لا تشاركه مع أحد):\nبالتطبيق: النماذج والاتصال ← «عقل شخبط (سيرفرك)»\n\nالعنوان (انسخه كامل ويا بصمة الشهادة بآخره):\n" + l + "\n\nالمفتاح:\n" + k + "\n\nالعناوين القديمة (trycloudflare) ما تشتغل، انساها. بعد ما تنسخهم امسح هذه الرسالة.")
sys.exit(0 if ok else 1)
PY
fi
python3 $D/ops/notify.py now
