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
    for s, label in [("shakhbat-a", "النموذج"), ("shakhbat-brain", "خدمة المعرفة"), ("shakhbat-bot", "البوت"), ("shakhbat-tunnel", "نفق HTTPS")]:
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


def api(method, params):
    """Small Bot API call (form-encoded). Returns the parsed reply or {} on failure."""
    tok, _ = creds()
    try:
        return json.load(urllib.request.urlopen(f"https://api.telegram.org/bot{tok}/{method}", urllib.parse.urlencode(params).encode(), timeout=30))
    except Exception:
        return {}


def channel():
    """The channel finished works go to (from /opt/shakhbat/tg.channel), or "" if not set."""
    p = f"{D}/tg.channel"
    return open(p).read().strip() if os.path.exists(p) else ""


def send_file(chat, path, kind, caption=""):
    """Upload a photo or a video to [chat] (owner or channel). Bot API upload limit is 50 MB."""
    tok, _ = creds()
    method, field = {"video": ("sendVideo", "video"), "document": ("sendDocument", "document"),
                     "animation": ("sendAnimation", "animation")}.get(kind, ("sendPhoto", "photo"))
    args = ["curl", "-s", "-m", "300", "-F", f"chat_id={chat}", "-F", f"caption={caption[:1000]}", "-F", f"{field}=@{path}"]
    if kind == "video": args += ["-F", "supports_streaming=true"]
    r = subprocess.run(args + [f"https://api.telegram.org/bot{tok}/{method}"], capture_output=True, text=True)
    return '"ok":true' in r.stdout


QUEUE = f"{D}/cmds.json"


def _load_q():
    try: return json.load(open(QUEUE, encoding="utf-8"))
    except Exception: return []


def enqueue(cmd):
    """Commands for the app (drawings asked from Telegram). The app polls /commands and acks them."""
    q = _load_q(); cmd = dict(cmd, id=f"c{int(time.time() * 1000)}", at=time.time()); q.append(cmd)
    tmp = QUEUE + ".tmp"; json.dump(q[-50:], open(tmp, "w", encoding="utf-8"), ensure_ascii=False); os.replace(tmp, QUEUE)
    return cmd["id"]


def pending():
    return [c for c in _load_q() if time.time() - c.get("at", 0) < 86400]


def ack(ids):
    q = [c for c in _load_q() if c.get("id") not in set(ids)]
    tmp = QUEUE + ".tmp"; json.dump(q, open(tmp, "w", encoding="utf-8"), ensure_ascii=False); os.replace(tmp, QUEUE)


# ---- ربط التطبيق تلقائياً: رمز قصير العمر من البوت، والتطبيق يبدله بالمفاتيح عبر الاتصال المشفر
PAIR = f"{D}/pair.json"


def new_pair_code(minutes=15):
    import secrets
    code = "".join(secrets.choice("23456789ABCDEFGHJKLMNPQRSTUVWXYZ") for _ in range(8))
    umask_write(PAIR, json.dumps({"code": code, "exp": time.time() + minutes * 60, "tries": 0}))
    return code


def umask_write(path, text):
    fd = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
    with os.fdopen(fd, "w") as f: f.write(text)


def redeem_pair(code):
    """Returns the keys for a valid one-time code, else None. Five wrong tries burn the code."""
    try: p = json.load(open(PAIR))
    except Exception: return None
    if time.time() > p.get("exp", 0): return None
    if str(code).strip().upper() != p.get("code"):
        p["tries"] = p.get("tries", 0) + 1
        if p["tries"] >= 5: p["exp"] = 0
        umask_write(PAIR, json.dumps(p)); return None
    os.remove(PAIR)
    def rd(n):
        try: return open(f"{D}/{n}").read().strip()
        except Exception: return ""
    return {"brain_key": rd("api.key"), "bunduq_key": rd("jarvis.key")}


def app_link():
    try: return open(f"{D}/link.txt").read().strip()
    except Exception: return ""
