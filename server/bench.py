#!/usr/bin/env python3
"""Measures each brain on the server itself: speed, memory, Arabic replies, JSON validity.
Only neutral test text and one generated test image are sent, to 127.0.0.1."""
import base64, json, struct, subprocess, sys, time, urllib.request, zlib

KEY = open("/opt/shakhbat/api.key").read().strip()
PORTS = {"a": 8080, "b": 8081}
SYSTEM = ("انت شخبط، فنان رقمي بالذكاء الاصطناعي، تحچي عراقي بسيط. "
          "من يطلبون رسم، جاوب JSON فقط بهالشكل: "
          '{"say": "جملة قصيرة", "parts": [{"name": "اسم الجزء", "shape": "circle|ellipse|rect|path", '
          '"color": "#RRGGBB", "x": 0-1000, "y": 0-1000, "w": 0-1000, "h": 0-1000}]}')
SCHEMA = {"type": "object", "required": ["say", "parts"], "properties": {
    "say": {"type": "string"},
    "parts": {"type": "array", "maxItems": 12, "items": {"type": "object",
        "required": ["name", "shape", "color", "x", "y", "w", "h"], "properties": {
            "name": {"type": "string"}, "shape": {"enum": ["circle", "ellipse", "rect", "path"]},
            "color": {"type": "string", "pattern": "^#[0-9A-Fa-f]{6}$"},
            "x": {"type": "integer"}, "y": {"type": "integer"}, "w": {"type": "integer"}, "h": {"type": "integer"}}}}}}
CHAT = ["هلو شخبط، شلونك؟ عرفني بنفسك بجملتين.", "شنو الفرق بين السكتش والرسم الملون؟ باختصار."]
DRAW = ["ارسملي بطريق كرتوني أصفر", "ارسم قطة نايمة على مخدة زرقاء", "ارسم سيارة حمرة صغيرة كرتونية",
        "ارسم وجه ولد يضحك وشعره أسود", "ارسم شجرة وجنبها بيت صغير"]

def png_test():  # 64x64: red square on white, generated here (not a user image)
    rows = b"".join(b"\x00" + b"".join((b"\xff\x00\x00" if 16 <= x < 48 and 16 <= y < 48 else b"\xff\xff\xff")
                                       for x in range(64)) for y in range(64))
    def chunk(t, d): return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 64, 64, 8, 2, 0, 0, 0)) + \
        chunk(b"IDAT", zlib.compress(rows)) + chunk(b"IEND", b"")

def call(port, messages, schema=None, max_tokens=400):
    body = {"messages": messages, "max_tokens": max_tokens, "temperature": 0.4}
    if schema: body["response_format"] = {"type": "json_schema", "json_schema": {"name": "turn", "schema": schema}}
    req = urllib.request.Request(f"http://127.0.0.1:{port}/v1/chat/completions", json.dumps(body).encode(),
                                 {"Content-Type": "application/json", "Authorization": "Bearer " + KEY})
    t = time.time()
    d = json.load(urllib.request.urlopen(req, timeout=900))
    tm = d.get("timings", {})
    return d["choices"][0]["message"]["content"], time.time() - t, tm.get("prompt_per_second"), tm.get("predicted_per_second")

def rss(name):
    out = subprocess.run(["systemctl", "show", f"shakhbat-{name}", "-p", "MemoryCurrent"], capture_output=True, text=True).stdout
    try: return int(out.split("=")[1]) // (1024 * 1024)
    except Exception: return -1

only = sys.argv[1:] or list(PORTS)
for name in only:
    port = PORTS[name]
    print(f"\n######## brain {name} (port {port})")
    sysmsg = {"role": "system", "content": SYSTEM}
    for q in CHAT:
        a, s, pp, tg = call(port, [sysmsg, {"role": "user", "content": q}], max_tokens=200)
        print(f"-- chat {s:.0f}s prompt={pp and round(pp,1)}t/s gen={tg and round(tg,1)}t/s\nQ: {q}\nA: {a.strip()[:400]}")
    ok = 0
    for q in DRAW:
        a, s, pp, tg = call(port, [sysmsg, {"role": "user", "content": q}], schema=SCHEMA)
        try: j = json.loads(a); good = isinstance(j.get("parts"), list) and len(j["parts"]) > 0
        except Exception: good = False
        ok += good
        print(f"-- draw {s:.0f}s gen={tg and round(tg,1)}t/s json_ok={good}\nQ: {q}\nA: {a.strip()[:600]}")
    print(f"== json valid {ok}/{len(DRAW)}")
    img = "data:image/png;base64," + base64.b64encode(png_test()).decode()
    try:
        a, s, pp, tg = call(port, [{"role": "user", "content": [
            {"type": "text", "text": "شنو تشوف بالصورة؟ شنو الشكل ولونه وين موقعه؟ جاوب بالعربي بجملة."},
            {"type": "image_url", "image_url": {"url": img}}]}], max_tokens=120)
        print(f"-- vision {s:.0f}s\nA: {a.strip()[:300]}")
    except Exception as e:
        print(f"-- vision failed: {e}")
    print(f"== memory of service {name}: {rss(name)} MB")
print("\n== free -m"); print(subprocess.run(["free", "-m"], capture_output=True, text=True).stdout)
