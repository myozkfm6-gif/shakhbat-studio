#!/usr/bin/env python3
"""فحص غرفة الفيزياء على السيرفر وإرسال النتائج للبوت:
1) الأنظمة الـ14 كل واحد لحاله (معاينة) ← فيديو MP4 لكل نظام لصاحب البوت، ويا زمن المحاكاة.
2) دردشة الوكيل بالعربي على نفس الجلسة: طلب ← تعديل ← تراجع (نفس الدالة الي يشغلها أمر «فيزياء ...»).
بدون أسرار بالمخرجات."""
import base64, json, os, sys, time
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import tg, bot

tok, chat = tg.creds()
only = sys.argv[1:]  # أسماء أنظمة اختيارية
systems = bot.team_api("GET", "/v1/physics/systems")["systems"]
ok = fail = 0
rows = []
for s in systems:
    if only and s["id"] not in only:
        continue
    t0 = time.time()
    try:
        r = bot.team_api("POST", "/v1/physics/simulate", {"preset": s["id"], "output": ["mp4"]}, timeout=320)
        el = time.time() - t0
        cap = f"🏀 {s['ar']} ({s['en']})\n{s['what']}\n⏱ محاكاة {r['ms'] / 1000:.1f} ث + رسم {r['render_ms'] / 1000:.1f} ث، {r['frames']} إطار"
        bot.send_bytes(chat, base64.b64decode(r["mp4_b64"]), ".mp4", "video", cap[:1000])
        ok += 1; rows.append(f"PASS {s['id']} sim={r['ms']}ms render={r['render_ms']}ms total={el:.1f}s frames={r['frames']}")
    except Exception as e:
        fail += 1; rows.append(f"FAIL {s['id']} {type(e).__name__}: {str(e)[:160]}")
    print(rows[-1], flush=True)

if not only:
    print("== agent chat", flush=True)
    sent = []
    orig = bot.send_bytes
    bot.send_bytes = lambda c, d, suf, kind, cap: (sent.append(cap.split("\n")[0]), orig(c, d, suf, kind, cap))[1]
    for q in ("ستارة بالهوا", "خلي الهوا أقوى وخليها جينز", "رجوع"):
        bot.physics(q, chat)
        print("chat", q, "->", sent[-1] if sent else "(no video)", flush=True)
tg.send(f"🏀 فحص غرفة الفيزياء على السيرفر: {ok} نجح، {fail} فشل من {ok + fail}\n" + "\n".join(rows))
print(f"SUMMARY ok={ok} fail={fail}")
