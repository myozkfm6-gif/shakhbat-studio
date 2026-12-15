#!/usr/bin/env python3
"""Protected Telegram commands (spec §19). Only the owner's chat id is answered;
nothing secret (passwords, keys, tokens, IPs) is ever printed."""
import json, os, sys, time, urllib.parse, urllib.request
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from tg import D, creds, send, sh, status_text, events_since

HELP = ("أوامر شخبط:\n/status حالة السيرفر والنموذج\n/today عدد الرسومات والفيديوهات اليوم\n"
        "/clean تجربة التنظيف (بدون حذف)\n/help هذه القائمة")
tok, chat = creds(); off = 0
while True:
    try:
        u = json.load(urllib.request.urlopen(f"https://api.telegram.org/bot{tok}/getUpdates?timeout=50&offset={off}", timeout=70))
    except Exception:
        time.sleep(10); continue
    for x in u.get("result", []):
        off = x["update_id"] + 1
        m = x.get("message") or {}
        if str(m.get("chat", {}).get("id")) != chat: continue   # not the owner: ignore silently
        t = (m.get("text") or "").strip().split("@")[0]
        if t in ("/start", "/help"): send(HELP)
        elif t == "/status": send(status_text("📊 حالة سيرفر شخبط"))
        elif t == "/today":
            c = events_since(86400); send(f"🎨 رسومات: {c['drawing']}\n🎬 فيديوهات: {c['video']}\n⚠️ فشل: {c['task_failed']}")
        elif t == "/clean": send("🧹 تجربة تنظيف (ما ينحذف شي):\n" + sh(f"python3 {D}/ops/cleanup.py --dry-run | tail -n 15"))
        else: send("ما فهمت الأمر. " + HELP)
