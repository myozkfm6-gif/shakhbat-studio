#!/usr/bin/env python3
"""Shakhbat Telegram bot. Answers the owner's chat only; nothing secret is ever printed.

Commands
  /m              list every chat model (buttons); the pick stays the default
  .<text>         chat with the selected model (e.g. ".كيف الحال يا شخبط")
  /draw <idea>    queue a drawing for the app (the app draws it live, then posts it to the channel)
  photo + caption queue a drawing from a reference photo (caption = what to draw)
  /status /today /clean /help
Finished drawings and videos are posted to the channel by the gateway (/publish)."""
import base64, json, os, sys, time, urllib.parse, urllib.request
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from tg import D, creds, send, sh, status_text, events_since, api, enqueue

HELP = ("أوامر شخبط:\n"
        "/m عرض كل النماذج واختيار الافتراضي\n"
        ".نص  محادثة ويا النموذج المختار (مثال: .كيف الحال يا شخبط)\n"
        "/draw فكرة  شخبط يرسمها بالتطبيق وتنزل بالقناة\n"
        "صورة + وصف  يرسم من الصورة المرجعية\n"
        "/status حالة السيرفر  /today إحصائية اليوم  /clean تجربة تنظيف")

LOCAL_URL = "http://127.0.0.1:8090/v1/chat/completions"
SYSTEM = "أنت «شخبط»، فنان رقمي مرح. تحچي باللهجة العراقية باختصار ووضوح."


def key(name):
    p = f"{D}/{name}"
    return open(p).read().strip() if os.path.exists(p) else ""


def models():
    """Every model the bot can talk to: (id, label). Local first, then the cloud ones that have a key."""
    out = []
    try:
        req = urllib.request.Request("http://127.0.0.1:8090/v1/models", headers={"Authorization": "Bearer " + key("api.key")})
        for m in json.load(urllib.request.urlopen(req, timeout=10)).get("data", []):
            out.append(("local:" + m["id"], "🖥️ سيرفرك: " + m["id"].split("/")[-1][:30]))
    except Exception:
        pass
    if not out: out.append(("local:default", "🖥️ سيرفرك"))
    if key("jarvis.key"):
        for m in ("gpt-6.1-sol", "gpt-6-astra"):
            out.append(("bunduq:" + m, "🌰 بندق: " + m))
    out.append(("pollinations:openai", "🌐 Pollinations (مجاني، بطيء)"))
    return out


def selected():
    s = key("bot_model.txt")
    ids = [m[0] for m in models()]
    return s if s in ids else ids[0]


def chat_local(model, text):
    body = {"model": model, "max_tokens": 400, "messages": [{"role": "system", "content": SYSTEM}, {"role": "user", "content": text}]}
    req = urllib.request.Request(LOCAL_URL, json.dumps(body).encode(), {"Content-Type": "application/json", "Authorization": "Bearer " + key("api.key")})
    return json.load(urllib.request.urlopen(req, timeout=300))["choices"][0]["message"]["content"]


def chat_bunduq(model, text):
    """jarvisai.to speaks the Responses API in streaming mode only."""
    body = {"model": model, "stream": True, "max_output_tokens": 600, "instructions": SYSTEM, "input": [{"role": "user", "content": text}]}
    req = urllib.request.Request("https://jarvisai.to/v1/responses", json.dumps(body).encode(),
                                 {"Content-Type": "application/json", "Authorization": "Bearer " + key("jarvis.key")})
    out = []
    with urllib.request.urlopen(req, timeout=300) as r:
        for raw in r:
            line = raw.decode("utf-8", "replace").strip()
            if not line.startswith("data:"): continue
            try: e = json.loads(line[5:].strip())
            except Exception: continue
            if e.get("type") == "response.output_text.delta": out.append(e.get("delta", ""))
            elif e.get("type") == "error": raise RuntimeError(str(e.get("message") or e)[:200])
    return "".join(out)


def chat_pollinations(model, text):
    body = {"model": model, "messages": [{"role": "system", "content": SYSTEM}, {"role": "user", "content": text}]}
    req = urllib.request.Request("https://text.pollinations.ai/openai", json.dumps(body).encode(), {"Content-Type": "application/json"})
    return json.load(urllib.request.urlopen(req, timeout=120))["choices"][0]["message"]["content"]


def answer(text):
    mid = selected(); kind, model = mid.split(":", 1)
    t0 = time.time()
    try:
        if kind == "local": r = chat_local(model, text)
        elif kind == "bunduq": r = chat_bunduq(model, text)
        else: r = chat_pollinations(model, text)
    except Exception as e:
        return f"⚠️ النموذج ما رد ({type(e).__name__}). جرب /m وبدّل النموذج."
    return f"{r.strip()}\n\n— {dict(models()).get(mid, mid)} • {time.time() - t0:.1f} ث"


def model_keyboard():
    cur = selected()
    return {"inline_keyboard": [[{"text": ("✅ " if mid == cur else "") + label, "callback_data": "m|" + mid[:60]}] for mid, label in models()]}


def photo_b64(file_id, tok):
    f = json.load(urllib.request.urlopen(f"https://api.telegram.org/bot{tok}/getFile?file_id={file_id}", timeout=30))["result"]
    if f.get("file_size", 0) > 8 * 1024 * 1024: raise ValueError("big")
    data = urllib.request.urlopen(f"https://api.telegram.org/file/bot{tok}/{f['file_path']}", timeout=60).read()
    return base64.b64encode(data).decode()


def main():
    tok, chat = creds(); off = 0
    while True:
        try:
            u = json.load(urllib.request.urlopen(f"https://api.telegram.org/bot{tok}/getUpdates?timeout=50&offset={off}", timeout=70))
        except Exception:
            time.sleep(10); continue
        for x in u.get("result", []):
            off = x["update_id"] + 1
            try: handle(x, tok, chat)
            except Exception as e: send(f"⚠️ خطأ بالبوت: {type(e).__name__}")


def handle(x, tok, chat):
    cb = x.get("callback_query")
    if cb:
        if str(cb.get("message", {}).get("chat", {}).get("id")) != chat: return
        mid = cb.get("data", "")[2:]; names = dict(models())
        if mid in names:
            open(f"{D}/bot_model.txt", "w").write(mid)
            api("answerCallbackQuery", {"callback_query_id": cb["id"], "text": "صار الافتراضي"})
            send("✅ النموذج الافتراضي هسه: " + names[mid])
        return
    m = x.get("message") or {}
    if str(m.get("chat", {}).get("id")) != chat: return   # not the owner: ignore silently
    if m.get("photo"):
        cap = (m.get("caption") or "").strip() or "ارسم هذي الصورة بأسلوب كرتوني"
        try:
            enqueue({"type": "draw", "text": cap, "image_b64": photo_b64(m["photo"][-1]["file_id"], tok)})
            send("📥 استلمت الصورة. شخبط يرسمها بالتطبيق من يكون مفتوح، والنتيجة تنزل بالقناة.")
        except Exception:
            send("⚠️ ما گدرت أستلم الصورة (لازم أقل من 8 م.ب).")
        return
    raw = (m.get("text") or "").strip()
    t = raw.split("@")[0] if raw.startswith("/") and " " not in raw else raw
    if t.startswith("."):
        q = t[1:].strip()
        if q: api("sendChatAction", {"chat_id": chat, "action": "typing"}); send(answer(q))
    elif t in ("/start", "/help"): send(HELP)
    elif t == "/m":
        api("sendMessage", {"chat_id": chat, "text": "اختار النموذج (يبقى الافتراضي):", "reply_markup": json.dumps(model_keyboard())})
    elif t.startswith("/draw"):
        idea = t[5:].strip()
        if not idea: send("اكتب الفكرة ويا الأمر، مثال: /draw قطة تقرأ كتاب")
        else: enqueue({"type": "draw", "text": idea}); send("🎨 انضاف للطابور. شخبط يرسمه بالتطبيق والنتيجة تنزل بالقناة.")
    elif t == "/status": send(status_text("📊 حالة سيرفر شخبط"))
    elif t == "/today":
        c = events_since(86400); send(f"🎨 رسومات: {c['drawing']}\n🎬 فيديوهات: {c['video']}\n⚠️ فشل: {c['task_failed']}")
    elif t == "/clean": send("🧹 تجربة تنظيف (ما ينحذف شي):\n" + sh(f"python3 {D}/ops/cleanup.py --dry-run | tail -n 15"))
    else: send("ما فهمت. للمحادثة حط نقطة قبل الكلام (.مرحبا)\n\n" + HELP)


if __name__ == "__main__":
    main()
