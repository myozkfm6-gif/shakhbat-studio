"""Telegram helpers. Token and chat id live root-only in /opt/shakhbat (never in Git)."""
import json, os, subprocess, time, urllib.parse, urllib.request
D = "/opt/shakhbat"
TZ = "Asia/Baghdad"

def creds():
    tok = open(f"{D}/tg.token").read().strip()
    chat = open(f"{D}/tg.chat").read().strip()
    return tok, chat

def send(text, photo=None):
    tok, chat = creds()
    if photo and os.path.exists(photo):
        r = subprocess.run(["curl", "-s", "-m", "60", "-F", f"chat_id={chat}", "-F", f"caption={text[:1000]}",
                            "-F", f"photo=@{photo}", f"https://api.telegram.org/bot{tok}/sendPhoto"], capture_output=True, text=True)
        return '"ok":true' in r.stdout
    data = urllib.parse.urlencode({"chat_id": chat, "text": text[:4000]}).encode()
    try:
        return json.load(urllib.request.urlopen(f"https://api.telegram.org/bot{tok}/sendMessage", data, timeout=30)).get("ok", False)
    except Exception:
        return False

def sh(cmd):
    return subprocess.run(cmd, shell=True, capture_output=True, text=True).stdout.strip()

def status_text(title):
    mt, mu, ma = sh("free -m | awk '/Mem:/{print $2, $3, $7}'").split()
    disk = sh("df -h / | awk 'NR==2{print $4\" فاضي من \"$2\" (\"$5\" مستخدم)\"}'")
    up = sh("uptime -p").replace("up ", "")
    load = sh("cut -d' ' -f1-3 /proc/loadavg")
    cpu = sh("top -bn1 | awk '/Cpu\\(s\\)/{print 100-$8}'")
    svcs = []
    for s, label in [("shakhbat-a", "النموذج"), ("shakhbat-brain", "خدمة المعرفة"), ("shakhbat-bot", "البوت"), ("shakhbat-https", "بوابة HTTPS")]:
        if sh(f"systemctl list-unit-files {s}.service --no-legend"):
            svcs.append(f"• {label}: {'✅ شغّال' if sh(f'systemctl is-active {s}') == 'active' else '❌ ' + sh(f'systemctl is-active {s}')}")
    model = sh(f"cat {D}/model.txt 2>/dev/null") or "غير معروف"
    health = sh("curl -s -m 5 http://127.0.0.1:8090/health")
    now = sh(f"TZ={TZ} date '+%Y-%m-%d %H:%M'")
    return (f"{title}\n🕒 {now} (توقيت بغداد)\n⏱️ شغّال من: {up}\n🧠 النموذج: {model}\n" + "\n".join(svcs) +
            f"\n📚 خدمة المعرفة: {health or 'ما ترد'}\n🖥️ المعالج: {cpu}% | الحمل: {load}\n💾 الرام: {ma} MB متاح من {mt} MB (مستخدم {mu})\n🗄️ التخزين: {disk}")

def events_since(sec):
    out = {"drawing": 0, "video": 0, "task_failed": 0}
    try:
        cut = time.time() - sec
        for l in open(f"{D}/events.jsonl", encoding="utf-8"):
            e = json.loads(l)
            if e.get("at", 0) >= cut and e.get("type") in out: out[e["type"]] += 1
    except FileNotFoundError:
        pass
    return out
