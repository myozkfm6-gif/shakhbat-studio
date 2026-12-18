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


EXAMPLE = json.dumps({"say": "رسمت كلب حنطي بأذن بنية وطوق أزرق.",
                      "plan": [{"part": "رأس", "at": [7, 4, 15, 12]}, {"part": "خطم", "at": [4, 9, 8, 6]}, {"part": "أذن", "at": [17, 7, 6, 9]},
                               {"part": "جسم", "at": [12, 16, 7, 9]}, {"part": "طوق", "at": [12, 16, 6, 1]}, {"part": "رجلين", "at": [11, 25, 9, 3]},
                               {"part": "عين وخشم", "at": [4, 8, 10, 5]}],
                      "size": 32, "outline": True, "fps": 8, "ops": P.example_dog()[:-1], "frames": []}, ensure_ascii=False, separators=(",", ":"))

SYSTEM = """أنت «رسام البكسل» باستوديو شخبط. ترسم بالخلايا الحقيقية بمحرك البكسل: كل أمر يملي خلايا بالشبكة، ما ترسل صور.
ردك كائن JSON واحد بس:
{"say":"جملة قصيرة باللهجة العراقية","plan":[{"part":"اسم الجزء","at":[x,y,w,h]}],"size":32,"outline":true,"fps":8,"ops":[...],"frames":[[...],[...]],"cycle":"walk"}
- plan أول شي: قسّم الشي المطلوب لأجزائه المميزة (مثلاً القطة: رأس دائري، أذنين مثلثات فوق الرأس، عيون، شوارب، جسم، 4 رجول، ذيل) ووين كل جزء بالشبكة. بعدين ops ترسم كل جزء من الخطة. الشي لازم ينعرف من شكله (السلويت) حتى بدون ألوان.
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
للتحريك الجاهز: "cycle":"walk|bounce|blink|wave" بدل frames، والمحرك يولد الإطارات من الطبقات:
  walk: حط الرجول القدامية بطبقة "legs" والخلفية بطبقة "legs_back" (والجسم بـ color). bounce: الجسم كله ينط. blink: العيون بطبقة "eyes". wave: اليد/الذيل بطبقة "arm".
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


CYCLES = {"walk", "bounce", "blink", "wave", "idle"}
BODY_LAYERS = ("color", "shade", "detail", "eyes", "legs", "legs_back", "arm")


def apply_cycle(doc: P.PixelDoc, kind: str, n: int = 4) -> int:
    """دورات حركة جاهزة تنولد من طبقات الإطار الأول (خلايا حقيقية تنعدل بعدين إطار إطار):
    walk: الرجول القدامية والخلفية تتبادل خطوة ±1 والجسم يطلع وينزل خلية؛ bounce: الشخصية تنط؛ blink: رمشة؛ wave: الذراع تتأرجح."""
    names = [l["name"] for l in doc.layers]
    body = [l for l in names if l in BODY_LAYERS]
    n = max(2, min(8, n))
    made = 0
    for k in range(1, n):
        fi = doc.frame_new(0)
        ph = k % 4
        if kind == "walk":
            step = (0, 1, 0, -1)[ph]
            if "legs" in names: P.apply_ops(doc, [{"t": "shift", "layer": "legs", "dx": step, "dy": 0}], fi)
            if "legs_back" in names: P.apply_ops(doc, [{"t": "shift", "layer": "legs_back", "dx": -step, "dy": 0}], fi)
            if ph in (1, 3):
                P.apply_ops(doc, [{"t": "shift", "layer": l, "dx": 0, "dy": -1} for l in body if l not in ("legs", "legs_back")], fi)
        elif kind in ("bounce", "idle"):
            dy = (0, -1, -2, -1)[ph] if kind == "bounce" else (0, 0, -1, 0)[ph]
            P.apply_ops(doc, [{"t": "shift", "layer": l, "dx": 0, "dy": dy} for l in body], fi)
        elif kind == "blink" and "eyes" in names and ph == 2:
            P.apply_ops(doc, [{"t": "clear", "layer": "eyes"}], fi)
        elif kind == "wave" and "arm" in names:
            P.apply_ops(doc, [{"t": "shift", "layer": "arm", "dx": 0, "dy": (0, -1, -2, -1)[ph]}], fi)
        made += 1
    return made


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
    stats = {"outline": 0, "orphans": 0, "jaggies": 0, "cycle": 0}
    cyc = str(o.get("cycle") or "").strip().lower()
    if cyc in CYCLES and len(doc.frames) == base_frames:
        stats["cycle"] = apply_cycle(doc, cyc, int(o.get("cycle_frames") or 4))
    if o.get("outline", True):
        # الحد الخارجي التلقائي بطبقة لحالها («outline») ينعاد توليده لكل إطار، حتى ما يمس خطوط الرسام بطبقة line
        for fi in range(len(doc.frames)):
            g = doc.cel(fi, doc.layer("outline"))
            g.c = [-1] * (doc.w * doc.h)
            stats["outline"] += P.outline_layer(doc, fi, "#1A1A1A", [l["name"] for l in doc.layers if l["name"] in BODY_LAYERS], "outline")
    for fi in range(len(doc.frames)):
        c = P.cleanup(doc, fi)
        stats["orphans"] += c["orphans"]; stats["jaggies"] += c["jaggies"]
    return doc, {"rejected": rejected[:20], **stats}


LIKENESS = ("إنت مفتش رسم بكسل صارم. هذي رسمة على شبكة (كل حرف لون، «.» فارغ). الطلب كان: «{msg}».\n{grid}\n"
            "هل الشكل يشبه المطلوب فعلاً (من السلويت والأجزاء)؟ رجّع JSON بس: "
            '{{"looks_like":true/false,"seen":"شنو يبين","missing":["الأجزاء الناقصة أو الغلط"],"fix":"شنو يصلح الرسام بجملة"}}')


# الملامح الي تخلي الشكل ينقرا حتى بشبكة صغيرة. تنضاف لطلب الرسام ولقائمة فحص الشبه.
ANATOMY = {
    ("بزون", "قط", "قطة", "cat", "kitten"): "أذنين مثلثات مدببة فوق الراس، شوارب خطوط على الخدين، عيون بيضوية، ذيل طويل منحني، راس أصغر من الجسم وفوقه",
    ("كلب", "جرو", "dog", "puppy"): "خطم بارز للأمام وأنف غامق بطرفه، أذن متدلية أو واقفة، ذيل، أربع أرجل",
    ("ضفدع", "frog", "toad"): "راس عريض مسطح بدون رقبة وبدون أذنين، عيون كبيرة بارزة فوق الراس، فم عريض خط أفقي، أرجل خلفية طويلة مطوية على الجانبين، جلد أملس",
    ("بوم", "owl"): "جسم بيضوي، عيون كبيرة مدورة دوائر، منقار مثلث صغير بين العيون، خصلتين ريش فوق الراس، جناحين على الجانبين، أقدام صغيرة",
    ("طير", "عصفور", "bird"): "منقار مدبب، جناح، ذيل ريش، رجلين رفيعة",
    ("سمك", "fish"): "جسم بيضوي أفقي، زعنفة ذيل مثلثة، عين واحدة جانبية، زعانف صغيرة",
    ("أرنب", "ارنب", "rabbit", "bunny"): "أذنين طوال جداً واقفة فوق الراس، ذيل كرة صغير، أسنان أمامية",
    ("دب", "bear"): "أذنين صغار مدورة، خطم قصير، جسم ثقيل",
    ("دجاج", "chicken", "hen"): "عرف أحمر فوق الراس، منقار أصفر، دلاية حمرة تحت المنقار، جسم مدور، رجلين صفر",
    ("فار", "فأر", "mouse"): "أذنين كبار مدورة، خطم مدبب، ذيل رفيع طويل",
    ("سلحف", "turtle"): "صدفة مقببة بنقشة، راس صغير طالع، أربع أرجل قصيرة",
    ("فيل", "elephant"): "خرطوم طويل، أذنين كبار عريضة، أرجل غليظة",
    ("أسد", "اسد", "lion"): "لبدة شعر حول الراس، ذيل بطرفه خصلة",
    ("حصان", "horse"): "رقبة طويلة، راس طويل، عرف شعر، حوافر، ذيل شعر",
    ("بطريق", "penguin"): "جسم أسود وبطن أبيض، منقار برتقالي، أقدام برتقالية، جناحين قصار",
    ("سيارة", "car"): "جسم أفقي، عجلتين دوائر غامقة تحت، شبابيك، ضوء أمامي",
    ("بيت", "house"): "مربع وفوقه سقف مثلث، باب، شباك",
    ("شجر", "tree"): "جذع بني عمودي، تاج أوراق أخضر مدور فوقه",
}


def anatomy_for(msg: str) -> str:
    low = msg.lower()
    return "؛ ".join(v for ks, v in ANATOMY.items() if any(k in low for k in ks))


async def likeness(client: ModelClient, msg: str, doc: P.PixelDoc) -> dict | None:
    """فحص الشبه بالنموذج (المفتش المحلي يفحص النظافة بس، مو إذا القطة قطة)."""
    try:
        raw, prov = await client.complete("pixel_inspector", "رد بـJSON بس.", [{"role": "user", "content": LIKENESS.format(msg=msg[:300], grid=ascii_view(doc)) +
                                           (f"\nقائمة الملامح اللازمة (إذا وحدة ناقصة looks_like=false): {anatomy_for(msg)}" if anatomy_for(msg) else "")}], 400, 0.1)
        o = _json(raw)
        return {"looks_like": bool(o.get("looks_like")), "seen": str(o.get("seen", ""))[:160], "missing": [str(x)[:60] for x in (o.get("missing") or [])][:6],
                "fix": str(o.get("fix", ""))[:200], "provider": prov}
    except Exception:
        return None   # ما نوقف الرسم إذا الفحص نفسه فشل


async def run_pixel(payload: dict, client: ModelClient, emit: Callable[[dict], None] | None = None) -> dict:
    emit = emit or (lambda e: None)
    t0 = time.monotonic()
    msg = str(payload.get("message", ""))
    size = int(payload.get("size") or wanted_size(msg))
    cur = P.PixelDoc.from_json(payload["doc"]) if isinstance(payload.get("doc"), dict) and payload["doc"].get("frames") else None
    want_anim = bool(re.search(r"حرك|تحريك|يتنفس|يرقص|يطير|يسبح|يدور|يتحرك|breath|dance|fly|يمشييركض|ينط|يقفز|يرمش|يلوح|متحرك|animation|walk|run|jump|gif|فيديو", msg, re.I)) or int(payload.get("frames") or 0) > 1
    system = SYSTEM + ("\n\n" + ANIM if want_anim else "")
    hist = [{"role": r, "content": str(c)[:800]} for r, c in (payload.get("history") or [])[-6:] if r in ("user", "assistant")]
    user = f"الطلب: {msg}\nحجم الشبكة المطلوب: {size}×{size}" + (f"\nالإطارات المطلوبة: {payload.get('frames')}" if payload.get("frames") else "")
    if anatomy_for(msg) and cur is None:
        user += f"\nالملامح الي لازم تبين حتى ينعرف الشكل: {anatomy_for(msg)}. ارسمها بالبلان كأجزاء."
    if cur is not None:
        user += "\nهذي الرسمة الحالية (عدل عليها بس، لا تعيدها):\n" + ascii_view(cur)
    steps, meeting = [], []
    emit({"type": "plan", "agents": ["pixel_artist", "pixel_inspector"], "kind": "pixel"})
    msgs = hist + [{"role": "user", "content": user}]
    doc, built, o, report = None, {}, {}, {}
    best = None   # أحسن محاولة: الي تشبه المطلوب أولاً، بعدين الأعلى درجة
    for attempt in range(3):
        agent = "pixel_artist"
        emit({"type": "agent_start", "agent": agent, "attempt": attempt})
        ta = time.monotonic()
        raw, prov = await client.complete(agent, system, msgs, 4000 if want_anim else 3000, 0.35)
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
        if not want_anim and cur is None and len(doc.frames) > 1 and all(doc.flat(i) == doc.flat(0) for i in range(len(doc.frames))):
            doc.frames = doc.frames[:1]   # إطارات كلها نفس الشي وما انطلب تحريك: إطار واحد بدل التكرار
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
        like = None
        if cur is None and report["ok"]:
            tl = time.monotonic()
            like = await likeness(client, msg, doc)
            if like is not None:
                steps.append({"agent": "pixel_inspector", "ok": True, "ms": int((time.monotonic() - tl) * 1000), "provider": like["provider"], "output": {"likeness": like}})
                report["likeness"] = like
                if not like["looks_like"]:
                    report["ok"] = False
                    report["issues"] = report["issues"] + [{"k": "likeness", "why": f"الرسمة ما تشبه المطلوب (يبين: {like['seen']}). ناقص: {'، '.join(like['missing']) or '—'}. {like['fix']}"}]
                    line = {"agent": "pixel_inspector", "name_ar": "مفتش البكسل", "text": "ما تشبه المطلوب بعد: " + (like["fix"] or "، ".join(like["missing"]))}
                    meeting.append(line); emit({"type": "agent_done", "agent": "pixel_inspector", "ok": True, "chat": line["text"]})
        rank = (bool(like is None or like["looks_like"]), report["score"])
        if best is None or rank > best[0]:
            best = (rank, doc, built, o, report)
        if report["ok"] and report["score"] >= 0.8 and not built["rejected"]:
            break
        if attempt < 2:
            emit({"type": "revise", "why": [i["why"] for i in report["issues"]]})
            msgs = msgs + [{"role": "assistant", "content": json.dumps({**o, "ops": f"[{len(o.get('ops') or [])} أمر]"}, ensure_ascii=False)[:600]},
                           {"role": "user", "content": FIX + "\n\n" + ascii_view(doc) + "\n\nتقرير المفتش: " +
                            json.dumps({"issues": report["issues"], "scores": report["scores"], "rejected": built["rejected"][:5]}, ensure_ascii=False)}]
    if best is not None:
        _, doc, built, o, report = best
    if doc is None:
        return {"kind": "pixel", "status": "failed", "reply": "ما كدرت أرسم، النموذج ما رجّع أوامر مفهومة.", "steps": steps, "meeting": meeting}
    say = str(o.get("say") or "خلصت الرسمة.")
    return {"kind": "pixel", "status": "completed", "reply": say, "pixel": doc.to_json(), "inspect": report, "build": built,
            "preview_png": base64.b64encode(P.png(doc, 0, bg="#FFFFFF")).decode(),
            "preview_gif": base64.b64encode(P.gif(doc)).decode() if len(doc.frames) > 1 else None,
            "steps": steps, "meeting": meeting, "selected_agents": ["pixel_artist", "pixel_inspector"],
            "ms": int((time.monotonic() - t0) * 1000)}
