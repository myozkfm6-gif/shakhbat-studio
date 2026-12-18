"""وكيل رسام البكسل + مفتش دقة البكسل: يرسم خلية بخلية بمحرك البكسل (app.pixel)، يفحص، ويصلح.

المسار: الطلب ← النموذج يرجّع أوامر خلايا بالأشكال (ellipse/rect/poly/line/px/rows) على طبقات ← المحرك ينفذها خلية بخلية
← حد خارجي + تنظيف ← المفتش ← إذا ضعيف: نرجّع للنموذج المشاكل ويا «صورة نصية» للشبكة (كل خلية حرف) حتى يشوف شنو رسم
ويصلح الجزء الخطأ بس. ما نعتبر الرسم ناجح لأن الأوامر خلصت؛ القرار للمفتش.
"""
from __future__ import annotations

import base64
import json
import re
import time
from pathlib import Path
from typing import Any, Callable

from app import pixel as P
from app.model_client import ModelClient

SKILLS = Path(__file__).parent / "skills"


def skill(*names: str) -> str:
    out = []
    for n in names:
        f = SKILLS / f"{n}.md"
        if f.exists():
            out.append(f.read_text(encoding="utf-8").strip())
    return "\n\n".join(out)


EXAMPLE = json.dumps({"say": "رسمت كلب أبيض بأذن سودة وطوق أحمر.", "size": 32, "outline": True, "fps": 8,
                      "ops": P.example_dog()[:-1], "frames": []}, ensure_ascii=False, separators=(",", ":"))

SYSTEM = """أنت «رسام البكسل» باستوديو شخبط. ترسم بالخلايا الحقيقية بمحرك البكسل: كل أمر يملي خلايا بالشبكة، ما ترسل صور.
ردك كائن JSON واحد بس:
{"say":"جملة قصيرة باللهجة العراقية","size":32,"outline":true,"fps":8,"ops":[...],"frames":[[...],[...]]}
- size: عرض وطول الشبكة (16 أو 24 أو 32 أو 48 أو 64). الإحداثيات خلايا: x من اليسار، y من الأعلى.
- ops: أوامر الإطار الأول. frames: (اختياري، للتحريك) قائمة؛ كل عنصر أوامر إطار جديد يبدأ نسخة من الي قبله ويغير المتحرك بس.
الأوامر (c لون hex):
{"t":"layer","name":"color|shade|detail|line|background"}  اختيار الطبقة للأوامر الي بعدها
{"t":"ellipse","cx":16,"cy":10,"rx":7,"ry":6,"c":"#FFFFFF"}   بيضوي مملي (fill:false للحافة بس)
{"t":"rect","x":12,"y":16,"w":7,"h":9,"c":"#FFFFFF"}
{"t":"poly","pts":[[x,y],[x,y],[x,y]],"c":"#..."}             مضلع مملي (أذن، ذيل، قبعة)
{"t":"line","pts":[[x,y],[x,y]],"c":"#...","w":1}              خط بكسل (Bresenham)
{"t":"px","pts":[[x,y],[x,y]],"c":"#..."}                       خلايا مفردة (عيون، تفاصيل)
{"t":"rows","x":0,"y":0,"k":{"a":"#hex","b":"#hex"},"rows":["..aa..","aabbaa"]}  رسم صف بصف (للأشكال الصغيرة الدقيقة)
{"t":"fill","x":5,"y":5,"c":"#..."}  تعبئة منطقة  |  {"t":"erase","pts":[[x,y]]}  مسح  |  {"t":"mirror","axis":"x"}  نسخ النص اليسار لليمين
{"t":"shift","layer":"color","dx":0,"dy":1}  تحريك طبقة كاملة (للإطارات)
لا تكتب أوامر خارج هالقائمة. خلّي outline=true حتى المحرك يضيف حد خارجي بكسل واحد نظيف (لا ترسم الحد الخارجي بنفسك).
مثال كامل (كلب جانبي 32):
""" + EXAMPLE + "\n\nقواعد الفن:\n" + skill("pixel-art-drawing", "pixel-grid-reasoning", "pixel-character-design")

ANIM = skill("sprite-animation", "frame-by-frame-drawing")
FIX = ("هذي نتيجة رسمتك على الشبكة كما نفذها المحرك (كل حرف خلية، «.» فارغ، والمفتاح يوضح الألوان)، وتقرير المفتش. "
       "صلّح المشاكل المذكورة بس: رجّع نفس الشكل JSON بـops تنضاف فوق الموجود (erase للخلايا الغلط، px/rect/ellipse للناقص). "
       "لا تعيد الرسمة كلها إلا إذا الشكل كله غلط، وبهذي الحالة ابدأ بـ{\"t\":\"clear\"} لكل طبقة.")


def ascii_view(doc: P.PixelDoc, frame: int = 0) -> str:
    """الشبكة كنص: حتى النموذج «يشوف» الرسمة بدون رؤية صور (حرف لكل لون)."""
    flat = doc.flat(frame)
    keys: dict[tuple, str] = {}
    letters = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"
    rows = []
    for y in range(doc.h):
        r = ""
        for x in range(doc.w):
            c = flat[y * doc.w + x]
            if c[3] == 0:
                r += "."
                continue
            k = c[:3]
            if k not in keys:
                keys[k] = letters[len(keys) % len(letters)]
            r += keys[k]
        rows.append(f"{y:02d} {r}")
    legend = ", ".join(f"{v}={P.rgb_hex(k)}" for k, v in keys.items())
    return "   " + "".join(str(x % 10) for x in range(doc.w)) + "\n" + "\n".join(rows) + "\nالمفتاح: " + legend


def _json(raw: str) -> dict:
    s = raw.strip()
    s = re.sub(r"^```(?:json)?|```$", "", s, flags=re.M).strip()
    i, j = s.find("{"), s.rfind("}")
    if i < 0 or j <= i:
        raise ValueError("ماكو JSON")
    return json.loads(s[i:j + 1])


def wanted_size(msg: str, default: int = 32) -> int:
    m = re.search(r"\b(16|24|32|48|64|128)\b", msg or "")
    return int(m.group(1)) if m else default


def build(doc: P.PixelDoc | None, o: dict, size: int) -> tuple[P.PixelDoc, dict]:
    if doc is None:
        size = int(o.get("size") or size)
        size = min(P.SIZES, key=lambda s: abs(s - size))
        doc = P.PixelDoc(size, size, ["#1A1A1A", "#FFFFFF"], "رسم البكسل")
        doc.layer("color"); doc.frame_new()
    doc.fps = int(o.get("fps") or doc.fps or 8)
    rep = P.apply_ops(doc, o.get("ops") or [], 0)
    rejected = list(rep["rejected"])
    base_frames = len(doc.frames)
    for k, fops in enumerate((o.get("frames") or [])[:16]):
        if not isinstance(fops, list):
            continue
        fi = doc.frame_new(len(doc.frames) - 1)
        r = P.apply_ops(doc, fops, fi)
        rejected += [{**x, "frame": fi} for x in r["rejected"]]
    stats = {"outline": 0, "orphans": 0, "jaggies": 0}
    if o.get("outline", True):
        # الحد الخارجي التلقائي بطبقة لحالها («outline») ينعاد توليده لكل إطار، حتى ما يمس خطوط الرسام بطبقة line
        for fi in range(len(doc.frames)):
            g = doc.cel(fi, doc.layer("outline"))
            g.c = [-1] * (doc.w * doc.h)
            stats["outline"] += P.outline_layer(doc, fi, "#1A1A1A", [l["name"] for l in doc.layers if l["name"] in ("color", "shade", "detail")], "outline")
    for fi in range(len(doc.frames)):
        c = P.cleanup(doc, fi)
        stats["orphans"] += c["orphans"]; stats["jaggies"] += c["jaggies"]
    return doc, {"rejected": rejected[:20], **stats}


async def run_pixel(payload: dict, client: ModelClient, emit: Callable[[dict], None] | None = None) -> dict:
    emit = emit or (lambda e: None)
    t0 = time.monotonic()
    msg = str(payload.get("message", ""))
    size = int(payload.get("size") or wanted_size(msg))
    cur = P.PixelDoc.from_json(payload["doc"]) if isinstance(payload.get("doc"), dict) and payload["doc"].get("frames") else None
    want_anim = bool(re.search(r"حرك|تحريك|يمشي|يركض|ينط|يقفز|يرمش|يلوح|متحرك|animation|walk|run|jump|gif|فيديو", msg, re.I)) or int(payload.get("frames") or 0) > 1
    system = SYSTEM + ("\n\n" + ANIM if want_anim else "")
    hist = [{"role": r, "content": str(c)[:800]} for r, c in (payload.get("history") or [])[-6:] if r in ("user", "assistant")]
    user = f"الطلب: {msg}\nحجم الشبكة المطلوب: {size}×{size}" + (f"\nالإطارات المطلوبة: {payload.get('frames')}" if payload.get("frames") else "")
    if cur is not None:
        user += "\nهذي الرسمة الحالية (عدل عليها بس، لا تعيدها):\n" + ascii_view(cur)
    steps, meeting = [], []
    emit({"type": "plan", "agents": ["pixel_artist", "pixel_inspector"], "kind": "pixel"})
    msgs = hist + [{"role": "user", "content": user}]
    doc, built, o, report = None, {}, {}, {}
    for attempt in range(3):
        agent = "pixel_artist"
        emit({"type": "agent_start", "agent": agent, "attempt": attempt})
        ta = time.monotonic()
        raw, prov = await client.complete(agent, system, msgs, 3000, 0.35)
        try:
            o = _json(raw)
        except (ValueError, json.JSONDecodeError) as e:
            steps.append({"agent": agent, "ok": False, "error": str(e)[:120], "ms": int((time.monotonic() - ta) * 1000), "provider": prov})
            msgs = msgs + [{"role": "assistant", "content": raw[:1500]}, {"role": "user", "content": "ردك ما انقرى. رجّع كائن JSON واحد بس."}]
            continue
        base = cur if attempt == 0 else doc
        if attempt > 0 and doc is not None:
            o = {**o, "outline": o.get("outline", True)}
        doc, built = build(base if base is not None else None, o, size)
        report = P.inspect(doc)
        say = str(o.get("say", ""))[:300]
        steps.append({"agent": agent, "ok": True, "ms": int((time.monotonic() - ta) * 1000), "provider": prov,
                      "output": {"ops": len(o.get("ops") or []), "frames": len(doc.frames), "rejected": len(built["rejected"])}})
        line = {"agent": agent, "name_ar": "رسام البكسل", "text": say or "رسمت."}
        meeting.append(line); emit({"type": "agent_done", "agent": agent, "ok": True, "chat": line["text"]})
        ins = {"agent": "pixel_inspector", "name_ar": "مفتش البكسل",
               "text": (f"النتيجة {report['score']:.0%}. " + ("تمام 👍" if report["ok"] and not report["issues"] else
                        "لاحظت: " + "؛ ".join(i["why"] for i in report["issues"][:3])))}
        meeting.append(ins); emit({"type": "agent_done", "agent": "pixel_inspector", "ok": True, "chat": ins["text"]})
        steps.append({"agent": "pixel_inspector", "ok": True, "ms": 0, "provider": "local-tool", "output": report})
        if report["ok"] and report["score"] >= 0.8 and not built["rejected"]:
            break
        if attempt < 2:
            emit({"type": "revise", "why": [i["why"] for i in report["issues"]]})
            msgs = msgs + [{"role": "assistant", "content": json.dumps({**o, "ops": f"[{len(o.get('ops') or [])} أمر]"}, ensure_ascii=False)[:600]},
                           {"role": "user", "content": FIX + "\n\n" + ascii_view(doc) + "\n\nتقرير المفتش: " +
                            json.dumps({"issues": report["issues"], "scores": report["scores"], "rejected": built["rejected"][:5]}, ensure_ascii=False)}]
    if doc is None:
        return {"kind": "pixel", "status": "failed", "reply": "ما كدرت أرسم، النموذج ما رجّع أوامر مفهومة.", "steps": steps, "meeting": meeting}
    say = str(o.get("say") or "خلصت الرسمة.")
    return {"kind": "pixel", "status": "completed", "reply": say, "pixel": doc.to_json(), "inspect": report, "build": built,
            "preview_png": base64.b64encode(P.png(doc, 0, bg="#FFFFFF")).decode(),
            "preview_gif": base64.b64encode(P.gif(doc)).decode() if len(doc.frames) > 1 else None,
            "steps": steps, "meeting": meeting, "selected_agents": ["pixel_artist", "pixel_inspector"],
            "ms": int((time.monotonic() - t0) * 1000)}
