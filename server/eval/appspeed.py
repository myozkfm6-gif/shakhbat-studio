#!/usr/bin/env python3
"""Real app-path timing: the app's own fixed instructions, streamed reply, several messages in a row.
Prints time to first words and total time. Neutral test text only. Args: base_url cert_file"""
import json, os, ssl, sys, time, urllib.request
base, cert = sys.argv[1], sys.argv[2]
key = os.environ["KEY"]
system = open(os.path.join(os.path.dirname(__file__), "app_system.txt"), encoding="utf-8").read()
ctx = ssl.create_default_context(cafile=cert); ctx.check_hostname = False
def turn(user):
    body = {"model": "shakhbat", "max_tokens": 900, "stream": True, "messages": [
        {"role": "system", "content": system},
        {"role": "user", "content": "حالة اللوحة الآن:\nفارغة\n\nرسالة المستخدم:\n" + user}]}
    req = urllib.request.Request(base + "/chat/completions", json.dumps(body).encode(),
                                 {"Content-Type": "application/json", "Authorization": "Bearer " + key})
    t0 = time.time(); first = None; say_at = None; text = ""
    with urllib.request.urlopen(req, timeout=600, context=ctx) as r:
        for line in r:
            line = line.decode("utf-8", "replace").strip()
            if not line.startswith("data:"): continue
            d = line[5:].strip()
            if d == "[DONE]": break
            try: c = json.loads(d)["choices"][0]["delta"].get("content") or ""
            except Exception: continue
            if c and first is None: first = time.time() - t0
            text += c
            if say_at is None and '"say"' in text and len(text.split('"say"', 1)[1]) > 25: say_at = time.time() - t0
    total = time.time() - t0
    print(f"{user[:26]:26} | أول كلمة {first or 0:5.1f}ث | الكلام يبين {say_at or 0:5.1f}ث | الرد كامل {total:6.1f}ث | {len(text)} حرف")
for u in ["هلو شخبط شلونك؟", "شنو أحسن طريقة أرسم بيها عيون كرتونية؟", "ارسملي قطة كرتونية قاعدة", "ارسم شمس صفرة بالزاوية"]:
    turn(u)
