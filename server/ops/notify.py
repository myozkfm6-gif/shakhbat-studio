#!/usr/bin/env python3
"""Usage: notify.py daily | check | event | now
 daily : midnight report (Asia/Baghdad), counts of the last 24h.
 check : every 5 min; alerts once per problem (model down, disk >= 90%, low memory, failed unit).
 event : called by the brain gateway; notifies the newest finished drawing/video/failure."""
import json, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from tg import D, send, sh, status_text, events_since

STATE = f"{D}/ops/alerts.json"

def daily():
    c = events_since(86400)
    clean = sh(f"tail -n 3 {D}/logs/cleanup.log 2>/dev/null")
    send(status_text("📋 التقرير اليومي لسيرفر شخبط") +
         f"\n\n🎨 رسومات اكتملت اليوم: {c['drawing']}\n🎬 فيديوهات اكتملت اليوم: {c['video']}\n⚠️ مهام فشلت: {c['task_failed']}" +
         (f"\n🧹 آخر تنظيف:\n{clean}" if clean else ""))

def check():
    st = json.load(open(STATE)) if os.path.exists(STATE) else {}
    problems = {}
    if sh("systemctl list-unit-files shakhbat-a.service --no-legend") and sh("systemctl is-active shakhbat-a") != "active":
        problems["model"] = "❌ النموذج متوقف"
    elif sh("curl -s -m 10 -o /dev/null -w '%{http_code}' http://127.0.0.1:8080/health") not in ("200",):
        if sh("systemctl list-unit-files shakhbat-a.service --no-legend"): problems["model"] = "❌ النموذج ما يرد"
    if sh("systemctl list-unit-files shakhbat-brain.service --no-legend") and sh("systemctl is-active shakhbat-brain") != "active":
        problems["brain"] = "❌ خدمة المعرفة متوقفة"
    use = int(sh("df --output=pcent / | tail -1").strip().rstrip("%") or 0)
    if use >= 90: problems["disk"] = f"🗄️ التخزين ممتلئ {use}%"
    avail = int(sh("free -m | awk '/Mem:/{print $7}'") or 0)
    if avail < 400: problems["mem"] = f"💾 ضغط على الذاكرة: {avail} MB متاح بس"
    failed = sh("systemctl --failed --no-legend --plain | awk '{print $1}' | grep shakhbat")
    if failed: problems["failed"] = "⚠️ خدمة فشلت: " + failed.replace("\n", ", ")
    for k, msg in problems.items():
        if st.get(k) != msg: send("🚨 تنبيه سيرفر شخبط\n" + msg); st[k] = msg
    for k in list(st):
        if k not in problems: send("✅ رجع طبيعي: " + st.pop(k))
    json.dump(st, open(STATE, "w"))

def event():
    try: e = json.loads(open(f"{D}/events.jsonl", encoding="utf-8").readlines()[-1])
    except Exception: return
    if e["type"] == "drawing": send(f"🎨 اكتملت رسمة: {e.get('title', '')}")
    elif e["type"] == "video":
        send(f"🎬 اكتمل فيديو: {e.get('title', '')}\n⏱️ {e.get('seconds', '?')} ثانية | {e.get('width', '?')}×{e.get('height', '?')} | {e.get('frames', '?')} إطار")
    else: send(f"⚠️ فشلت مهمة: {e.get('error', '')[:300]}")

{"daily": daily, "check": check, "event": event, "now": lambda: send(status_text("📊 حالة سيرفر شخبط الآن"))}[sys.argv[1]]()
