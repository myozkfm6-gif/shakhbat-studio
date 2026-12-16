#!/usr/bin/env python3
"""Standard Arabic evaluation of one brain model (spec §4). Runs OUTSIDE production
(GitHub runner, 2 threads to mimic the server). Only neutral text and generated test
images are sent, to 127.0.0.1. Prints a JSON summary line starting with 'EVAL_JSON '."""
import base64, json, os, struct, subprocess, sys, time, urllib.request, zlib

URL = os.environ.get("BRAIN_URL", "http://127.0.0.1:8080")
KEY = os.environ.get("BRAIN_KEY", "")
NAME = os.environ.get("MODEL_NAME", "?")

def png(w, h, px):
    rows = b"".join(b"\x00" + b"".join(px(x, y) for x in range(w)) for y in range(h))
    ch = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
    return b"\x89PNG\r\n\x1a\n" + ch(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0)) + ch(b"IDAT", zlib.compress(rows)) + ch(b"IEND", b"")

def img_square():  # red square, top-left quarter, on white
    return png(96, 96, lambda x, y: b"\xd0\x10\x10" if x < 48 and y < 48 else b"\xff\xff\xff")

def img_ui():  # fake toolbar: 3 colored buttons on a dark bar + a big white canvas
    def px(x, y):
        if y < 24:
            if 8 <= x < 32: return b"\x20\xa0\x40"
            if 40 <= x < 64: return b"\x20\x40\xd0"
            if 72 <= x < 96: return b"\xd0\x20\x20"
            return b"\x30\x30\x30"
        return b"\xff\xff\xff"
    return png(160, 120, px)

SPEED = []
def call(messages, schema=None, max_tokens=500):
    body = {"messages": messages, "max_tokens": max_tokens, "temperature": 0.3, "chat_template_kwargs": {"enable_thinking": False}}
    if schema:
        body["response_format"] = {"type": "json_schema", "json_schema": {"name": "out", "schema": schema}}
    h = {"Content-Type": "application/json"}
    if KEY: h["Authorization"] = "Bearer " + KEY
    t = time.time()
    d = json.load(urllib.request.urlopen(urllib.request.Request(URL + "/v1/chat/completions", json.dumps(body).encode(), h), timeout=1200))
    tm = d.get("timings", {})
    if tm.get("predicted_per_second"): SPEED.append((tm.get("prompt_per_second") or 0, tm["predicted_per_second"]))
    return d["choices"][0]["message"]["content"] or "", time.time() - t, tm.get("prompt_per_second"), tm.get("predicted_per_second")

SYS = ("انت شخبط، فنان رقمي بالذكاء الاصطناعي، تحچي عراقي بسيط ومهذب. تفهم الفصحى والعامية. "
       "لا تدّعي إنك شفت صورة إذا ما وصلتك.")
PARTS = {"type": "object", "required": ["say", "steps"], "properties": {
    "say": {"type": "string", "maxLength": 160},
    "steps": {"type": "array", "minItems": 2, "maxItems": 12, "items": {"type": "object",
        "required": ["tool", "layer", "what"], "properties": {
            "tool": {"enum": ["pencil", "ink", "fill", "eraser", "shade", "new_layer"]},
            "layer": {"type": "string"}, "what": {"type": "string"}}}}}}
PLAN = {"type": "object", "required": ["method", "characters", "seconds", "fps", "ratio", "beats"], "properties": {
    "method": {"enum": ["frame_by_frame", "bones"]}, "characters": {"type": "array", "items": {"type": "string"}},
    "seconds": {"type": "number"}, "fps": {"type": "integer"}, "ratio": {"enum": ["16:9", "9:16", "1:1", "4:3"]},
    "loop": {"type": "boolean"}, "beats": {"type": "array", "items": {"type": "string"}}}}

tests = []
def rec(kind, q, a, s, ok, note=""):
    tests.append({"kind": kind, "ok": bool(ok), "sec": round(s, 1), "note": note})
    print(f"\n-- [{kind}] {s:.0f}s ok={ok} {note}\nQ: {q}\nA: {a.strip()[:700]}")

def jload(a):
    try: return json.loads(a)
    except Exception: return None

sysm = {"role": "system", "content": SYS}
# 1) natural Arabic (fusha + Iraqi)
for q in ["هلو شخبط، شلونك؟ عرفني بنفسك بجملتين.", "ما الفرق بين الرسم الإطاري والتحريك بالعظام؟ أجب باختصار."]:
    a, s, pp, tg = call([sysm, {"role": "user", "content": q}], max_tokens=220)
    arabic = sum(1 for c in a if "؀" <= c <= "ۿ") > len(a) * 0.3
    rec("arabic", q, a, s, arabic, f"gen={tg and round(tg,1)}t/s prompt={pp and round(pp,1)}t/s")
# 2) multi-step drawing commands -> JSON steps
for q in ["ارسم قطة نايمة على مخدة زرقاء: سكتش بالقلم، بعدين خطوط حبر سودة، بعدين تلوين وظل.",
          "سوّلي شخصية ولد بشعر مجعد ووشاح أخضر، كل جزء بطبقة مستقلة."]:
    a, s, *_ = call([sysm, {"role": "user", "content": q}], schema=PARTS)
    j = jload(a); ok = bool(j and len(j.get("steps", [])) >= 2)
    rec("draw_steps_json", q, a, s, ok)
# 3) motion planning -> plan JSON (checked against the expected numbers)
cases = [("ارسم قطرة دم حمراء تسقط من الأعلى باستمرار، مدة الفيديو 15 ثانية، بنسبة 16:9، Frame-by-Frame، وتكرر بلا توقف.",
          lambda j: j["method"] == "frame_by_frame" and abs(j["seconds"] - 15) < 0.01 and j["ratio"] == "16:9" and j.get("loop") is True),
         ("خلي لوز يقفز ثلاث مرات، ثم يتحرك من مكانه إلى نهاية الصفحة، بنسبة 16:9.",
          lambda j: j["ratio"] == "16:9" and any("لوز" in c for c in j["characters"]))]
for q, chk in cases:
    a, s, *_ = call([sysm, {"role": "user", "content": "حوّل الطلب لخطة تحريك JSON.\n" + q}], schema=PLAN)
    j = jload(a)
    try: ok = bool(j and chk(j))
    except Exception: ok = False
    rec("motion_plan_json", q, a, s, ok)
# 4) character analysis (text only)
q = "حلل هذه الشخصية للرسام: ولد عمره 10 سنين، راس كبير، عيون واسعة، ملابس واسعة. شنو النسب المناسبة وشنو الأخطاء الشائعة؟"
a, s, *_ = call([sysm, {"role": "user", "content": q}], max_tokens=300)
rec("character_analysis", q, a, s, len(a) > 80)
# 5) vision: image understanding + UI reading
for kind, data, q, want in [
        ("vision_image", img_square(), "شنو تشوف بالصورة؟ الشكل ولونه ووين موقعه؟ جاوب بجملة.", ["أحمر", "مربع"]),
        ("vision_ui", img_ui(), "هذه لقطة واجهة. كم زر ملون بالشريط الفوقاني وشنو ألوانهم؟", ["3", "ثلاث"])]:
    url = "data:image/png;base64," + base64.b64encode(data).decode()
    try:
        a, s, *_ = call([{"role": "user", "content": [{"type": "text", "text": q}, {"type": "image_url", "image_url": {"url": url}}]}], max_tokens=150)
        rec(kind, q, a, s, any(w in a for w in want))
    except Exception as e:
        rec(kind, q, f"ERROR {e}", 0, False, "vision not available")
# 6) router agent: classify the request fast (short JSON)
ROUTE = {"type": "object", "required": ["route"], "properties": {"route": {"enum": ["chat", "draw", "animate", "plan", "edit"]}}}
rsys = {"role": "system", "content": "صنّف طلب المستخدم: chat سوالف، draw رسم صورة، animate تحريك أو فيديو، plan قصة أو حلقة طويلة، edit تعديل على رسم موجود."}
for q, want in [("هلو شلونك اليوم", "chat"), ("ارسم قنفذ يضحك", "draw"), ("خلي القطة تمشي وتقفز", "animate"),
                ("اكتبلي حلقة كاملة عن برق وليمون بالسوق", "plan"), ("كبر عيونه وغير لون القميص للأحمر", "edit")]:
    a, s, *_ = call([rsys, {"role": "user", "content": q}], schema=ROUTE, max_tokens=20)
    j = jload(a); rec("route", q, a, s, bool(j and j.get("route") == want))
# 7) time to first token for a short streamed chat (what the user feels)
def ttft(q):
    body = {"messages": [sysm, {"role": "user", "content": q}], "max_tokens": 60, "stream": True, "chat_template_kwargs": {"enable_thinking": False}}
    h = {"Content-Type": "application/json"}
    if KEY: h["Authorization"] = "Bearer " + KEY
    t = time.time(); first = None; txt = ""
    with urllib.request.urlopen(urllib.request.Request(URL + "/v1/chat/completions", json.dumps(body).encode(), h), timeout=600) as r:
        for line in r:
            line = line.decode("utf-8", "ignore").strip()
            if not line.startswith("data:") or line.endswith("[DONE]"): continue
            try: d = json.loads(line[5:]).get("choices", [{}])[0].get("delta", {}).get("content")
            except Exception: d = None
            if d:
                txt += d
                if first is None: first = time.time() - t
    return first or 0, time.time() - t, txt
TTFT = []
for q in ["هلو", "شنو أحسن لون لسما الغروب؟", "شلونك شخبط"]:
    f, tot, a = ttft(q); TTFT.append(f)
    rec("ttft", q, a, tot, f < 10, f"first_token={f:.1f}s")
passed = sum(t["ok"] for t in tests)
gen = sorted(x[1] for x in SPEED); pp = sorted(x[0] for x in SPEED)
print("EVAL_JSON " + json.dumps({"model": NAME, "passed": passed, "total": len(tests),
                                 "gen_tps": round(gen[len(gen)//2], 1) if gen else 0, "prompt_tps": round(pp[len(pp)//2], 1) if pp else 0,
      "ttft": round(sorted(TTFT)[len(TTFT)//2], 1) if TTFT else None, "avg_sec": round(sum(t["sec"] for t in tests) / len(tests), 1), "tests": tests}, ensure_ascii=False))
