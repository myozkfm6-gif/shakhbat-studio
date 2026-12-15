#!/usr/bin/env bash
# Sends a server status message to the owner's Telegram.
# First run: token on stdin -> saved root-only; chat id taken from the latest /start message to the bot.
set -u
D=/opt/shakhbat; mkdir -p $D; umask 077
if [ ! -t 0 ]; then t=$(cat); [ -n "$t" ] && printf '%s' "$t" > $D/tg.token; fi
[ -s $D/tg.token ] || { echo "no telegram token"; exit 1; }
TOK=$(cat $D/tg.token); API="https://api.telegram.org/bot$TOK"
if [ ! -s $D/tg.chat ]; then
  curl -s -m 20 "$API/getUpdates" | python3 -c 'import sys,json
d=json.load(sys.stdin); ids=[u["message"]["chat"]["id"] for u in d.get("result",[]) if "message" in u and u["message"]["chat"].get("type")=="private"]
print(ids[-1] if ids else "")' > $D/tg.chat
fi
CHAT=$(cat $D/tg.chat)
[ -n "$CHAT" ] || { echo "NO_CHAT: send /start to the bot first"; rm -f $D/tg.chat; exit 2; }
# measurements
cpu=$(nproc); model=$(grep -m1 "model name" /proc/cpuinfo | cut -d: -f2 | xargs)
read -r mt mu ma <<<"$(free -m | awk '/Mem:/{print $2, $3, $7}')"
dsk=$(df -h / | awk 'NR==2{print $4" فاضي من "$2}')
up=$(uptime -p | sed 's/up //')
load=$(cut -d' ' -f1-3 /proc/loadavg)
t0=$(date +%s.%N); python3 -c 'import hashlib;h=hashlib.sha256()
for _ in range(400000): h.update(b"x"*64)' ; t1=$(date +%s.%N)
cpu_s=$(python3 -c "print(round($t1-$t0,2))")
down=$(curl -s -m 30 -o /dev/null -w '%{speed_download}' 'https://speed.cloudflare.com/__down?bytes=50000000' | python3 -c 'import sys;print(round(float(sys.stdin.read() or 0)*8/1e6,1))')
up_s=$(head -c 10000000 /dev/zero | curl -s -m 30 -o /dev/null -w '%{speed_upload}' --data-binary @- https://speed.cloudflare.com/__up | python3 -c 'import sys;print(round(float(sys.stdin.read() or 0)*8/1e6,1))')
svc=""; for s in a b; do systemctl list-unit-files shakhbat-$s.service >/dev/null 2>&1 && systemctl cat shakhbat-$s >/dev/null 2>&1 && svc="$svc
• عقل $s: $(systemctl is-active shakhbat-$s)"; done
[ -z "$svc" ] && svc="
• النماذج: لسه ما منصّبة"
msg="✅ سيرفر شخبط شغّال
🕒 شغّال من: $up
🧠 المعالج: $cpu أنوية ($model)
⚡ اختبار سرعة المعالج: ${cpu_s} ثانية (أقل = أسرع)
📊 الحمل: $load
💾 الرام: $ma MB متاح من $mt MB
🗄️ التخزين: $dsk
🌐 النت: تنزيل ${down} Mbps / رفع ${up_s} Mbps$svc"
r=$(curl -s -m 20 "$API/sendMessage" --data-urlencode "chat_id=$CHAT" --data-urlencode "text=$msg")
echo "$r" | python3 -c 'import sys,json; d=json.load(sys.stdin); print("SENT" if d.get("ok") else "FAIL "+str(d.get("description")))'
echo "$msg" | sed 's/^/  /'
