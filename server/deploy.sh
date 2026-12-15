#!/usr/bin/env bash
# Deploys the APPROVED brain only (spec §4/§21): one model, the knowledge gateway, the
# Telegram bot, timers, firewall. The studio itself is never uploaded here.
# Env: MODEL (hf repo:quant, required), BRAIN_API_KEY (optional), SSH_PORT (required)
set -euo pipefail
: "${MODEL:?missing}" "${SSH_PORT:?missing}"
export DEBIAN_FRONTEND=noninteractive
D=/opt/shakhbat; mkdir -p $D/models $D/bin $D/brain $D/ops $D/kb $D/logs $D/tmp $D/backups
apt-get update -qq
apt-get install -y -qq curl unzip ca-certificates python3 libgomp1 ufw fail2ban unattended-upgrades >/dev/null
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
cat > /etc/systemd/system/shakhbat-brain.service <<UNIT
[Unit]
Description=Shakhbat knowledge gateway (RAG + API)
After=shakhbat-a.service
[Service]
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
# HTTPS in front of the gateway: Caddy + a free Let's Encrypt certificate on <ip>.sslip.io,
# so the API key never travels in clear text. The gateway itself listens on 127.0.0.1 only.
if [ ! -x /usr/local/bin/caddy ]; then
  cu=$(curl -s https://api.github.com/repos/caddyserver/caddy/releases/latest | python3 -c 'import sys,json
d=json.load(sys.stdin); a=[x["browser_download_url"] for x in d.get("assets",[]) if x["name"].endswith("_linux_amd64.tar.gz")]; print(a[0] if a else "")')
  [ -n "$cu" ] || cu=https://github.com/caddyserver/caddy/releases/download/v2.8.4/caddy_2.8.4_linux_amd64.tar.gz
  curl -sL "$cu" | tar -xz -C /usr/local/bin caddy; chmod +x /usr/local/bin/caddy
fi
PUBIP=$(curl -4 -s -m 10 https://api.ipify.org || true)
HOSTN="$(echo "$PUBIP" | tr . -).sslip.io"
echo "$HOSTN" > $D/host.txt
mkdir -p /etc/caddy /var/lib/caddy
cat > /etc/caddy/Caddyfile <<CADDY
$HOSTN {
	encode gzip
	reverse_proxy 127.0.0.1:8090 {
		flush_interval -1
	}
}
CADDY
cat > /etc/systemd/system/shakhbat-https.service <<UNIT
[Unit]
Description=Shakhbat HTTPS front (Caddy)
After=network-online.target shakhbat-brain.service
[Service]
Environment=XDG_DATA_HOME=/var/lib/caddy
ExecStart=/usr/local/bin/caddy run --config /etc/caddy/Caddyfile --adapter caddyfile
Restart=always
RestartSec=10
MemoryMax=200M
[Install]
WantedBy=multi-user.target
UNIT
systemctl daemon-reload; systemctl enable -q shakhbat-https; systemctl restart shakhbat-https
# firewall: SSH + HTTPS only (model and gateway ports stay local)
ufw allow "$SSH_PORT"/tcp >/dev/null; ufw allow 80/tcp >/dev/null; ufw allow 443/tcp >/dev/null; ufw delete allow 8090/tcp >/dev/null 2>&1 || true
ufw --force enable >/dev/null; ufw status | head -8
systemctl enable -q --now fail2ban; dpkg-reconfigure -f noninteractive unattended-upgrades >/dev/null 2>&1 || true
# wait for the model download + load
for i in $(seq 1 60); do
  [ "$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:8080/health)" = 200 ] && { echo "model ready"; break; }; sleep 10
done
curl -s -m 10 http://127.0.0.1:8090/health; echo
for i in $(seq 1 18); do   # certificate issuance
  code=$(curl -s -o /dev/null -w '%{http_code}' -m 10 "https://$HOSTN/health" || true)
  [ "$code" = 200 ] && { echo "HTTPS_OK (valid certificate)"; break; }; sleep 10
done
[ "${code:-}" = 200 ] || { echo "HTTPS_NOT_READY"; journalctl -u shakhbat-https --no-pager -n 15 | sed "s/$PUBIP/<ip>/g"; }
( find $D/models -name "*.gguf" -exec sha256sum {} \; ) | tee $D/models.sha256
systemctl --no-pager --lines=0 status shakhbat-a shakhbat-brain shakhbat-bot | grep -E "●|Active|Memory" || true
systemctl list-timers 'shakhbat-*' --no-pager | head -8
free -m; df -h / | tail -1
if { [ $newkey = 1 ] || [ ! -f $D/.link_sent ]; } && [ -s $D/tg.token ] && [ -s $D/tg.chat ]; then
  python3 - <<PY
import sys; sys.path.insert(0, "$D/ops"); from tg import send
k = open("$D/api.key").read().strip()
h = open("$D/host.txt").read().strip()
send("🔑 ربط تطبيق شخبط بعقلك الخاص (لا تشاركه مع أحد):\nبالتطبيق: الإعدادات ← المزودون ← «عقل شخبط (سيرفرك)»\nالعنوان:\nhttps://" + h + "/v1\nالمفتاح:\n" + k + "\nبعد ما تنسخهم امسح هذه الرسالة.")
PY
  touch $D/.link_sent; echo "app link (address + key) sent to the owner's Telegram (not printed here)"
fi
python3 $D/ops/notify.py now
