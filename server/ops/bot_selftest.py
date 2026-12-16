#!/usr/bin/env python3
"""Self-test of the bot pieces on the server (channel post, model list, command queue, gateway publish)."""
import base64, json, os, struct, sys, urllib.request, zlib
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import tg, bot

print("channel msg:", tg.api("sendMessage", {"chat_id": tg.channel(), "text": "✅ بوت شخبط مربوط بقناة بهاء. أي رسمة أو فيديو يكمل بالتطبيق أو بالبوت ينزل هنا."}).get("ok"))
print("models:", [m[1] for m in bot.models()])
q = tg.enqueue({"type": "selftest", "text": "x"}); print("queue:", any(c["id"] == q for c in tg.pending()))
tg.ack([q]); print("ack:", not any(c["id"] == q for c in tg.pending()))
key = open(f"{tg.D}/api.key").read().strip()
def call(path, body=None):
    req = urllib.request.Request("http://127.0.0.1:8090" + path, json.dumps(body).encode() if body is not None else None,
                                 {"Authorization": "Bearer " + key, "Content-Type": "application/json"})
    return json.load(urllib.request.urlopen(req, timeout=120))
print("gateway /commands:", "commands" in call("/commands"))
def png():
    raw = b"".join(b"\x00" + b"\xff\x80\x5d" * 32 for _ in range(32))
    c = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    return b"\x89PNG\r\n\x1a\n" + c(b"IHDR", struct.pack(">IIBBBBB", 32, 32, 8, 2, 0, 0, 0)) + c(b"IDAT", zlib.compress(raw)) + c(b"IEND", b"")
print("publish:", call("/publish", {"kind": "photo", "caption": "اختبار النشر من بوابة شخبط (مربع مرجاني)", "data_b64": base64.b64encode(png()).decode()}))
for mid, label in bot.models():
    kind, model = mid.split(":", 1)
    if kind == "pollinations": continue
    import time; t0 = time.time()
    try:
        first = []
        on = lambda p: first.append(time.time() - t0) if not first else None
        r = bot.chat_local(model, "قل هلا بكلمتين", on) if kind == "local" else bot.chat_bunduq(model, "قل هلا بكلمتين", on)
        print(f"chat {label}: first word {first[0] if first else -1:.1f}s, full {time.time() - t0:.1f}s ok={bool(r.strip())}")
    except Exception as e:
        print(f"chat {label}: FAIL {type(e).__name__}")

# زر اختيار النموذج: نضغط كل زر برمجياً ونتأكد إنه انحفظ، وبالأخير نرجع لنموذج السيرفر
tok, chat = tg.creds()
for mid, label in bot.models():
    bot.handle({"callback_query": {"id": "0", "data": "m|" + mid[:60], "message": {"chat": {"id": int(chat)}, "message_id": 0}}}, tok, chat)
    print(f"pick {label}: saved={bot.selected() == mid}")
local = next(m for m, _ in bot.models() if m.startswith("local:"))
bot.handle({"callback_query": {"id": "0", "data": "m|" + local[:60], "message": {"chat": {"id": int(chat)}, "message_id": 0}}}, tok, chat)
print("default now:", bot.selected())

# ربط التطبيق: رمز من /app يتبدل بالمفاتيح مرة وحدة، والرمز الغلط ينرفض
code = tg.new_pair_code()
def pair(c):
    req = urllib.request.Request("http://127.0.0.1:8090/pair", json.dumps({"code": c}).encode(), {"Content-Type": "application/json"})
    try: return urllib.request.urlopen(req, timeout=20).status, json.load(urllib.request.urlopen(req, timeout=20)) if False else None
    except urllib.error.HTTPError as e: return e.code, None
print("pair wrong code:", pair("WRONG123")[0])
req = urllib.request.Request("http://127.0.0.1:8090/pair", json.dumps({"code": code}).encode(), {"Content-Type": "application/json"})
d = json.load(urllib.request.urlopen(req, timeout=20))
print("pair ok: brain_key", bool(d.get("brain_key")), "bunduq_key", bool(d.get("bunduq_key")))
print("pair reuse:", pair(code)[0])
