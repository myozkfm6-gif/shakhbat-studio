"""وكيل الفيزياء: يفهم الطلب بالعربي/العراقي ← يختار النظام ← يعدل المشهد بأوامر منظمة ← يحاكي.

الفهم بطبقتين:
1) قواعد (سريعة، بدون نموذج): كلمات الأنظمة والمواد والمعدلات (هوا أقوى، جاذبية أقل، أبطأ، مطر...).
2) إذا القواعد ما فهمت شي، وعدنا عميل نموذج: نطلب منه أوامر JSON بصيغة محددة، ونتحقق منها قبل التطبيق.

كل تعديل يمر بـ apply_ops (نفس الأوامر للقواعد وللنموذج وللتطبيق)، والجلسة تحفظ تاريخ المشاهد حتى التراجع.
"""
from __future__ import annotations

import copy
import json
import re
import time
from dataclasses import dataclass, field

from . import presets
from .sim import default_scene, normalize
from .systems import MATERIALS

# ===== كلمات الأنظمة =====
SYSTEM_WORDS: list[tuple[str, str]] = [
    ("fluid", r"ماي|ماء|مي |مَي|سائل|موج|بحر|عسل|زيت|يسيل|تنكب|ينكب|water|fluid|liquid"),
    ("cloth", r"قماش|ستار|ستارة|بطانية|شرشف|ملابس|قميص|تنورة|cloth|curtain"),
    ("wind", r"علم|راية|راية|flag"),
    ("hair", r"شعر|خصل|ضفيرة|hair"),
    ("muscle", r"عضل|ذراع|باي|زند|muscle|bicep"),
    ("softbody", r"جلي|جيلي|طري|مطاط|بالون|jelly|soft"),
    ("rigid", r"صندوق|مكعب|صناديق|حجر|طابوق|صلب|box|rigid"),
    ("fire", r"نار|حريق|دخان|شمعة|مخيم|fire|smoke"),
    ("particles", r"رمل|ثلج|مطر|كونفيتي|جسيمات|sand|snow|rain"),
    ("cartoon", r"كرتون|مط|عصر|مبالغ|نطة|تنط|squash|stretch"),
    ("secondary", r"ذيل|اذان|آذان|ثانوي|يرتد|secondary"),
    ("ground", r"يمشي|مشي|خطو|خطوات|قدم|walk"),
    ("skeletal", r"يطيح|سقوط|راكدول|يوكع|هيكل|ragdoll|fall"),
    ("multi", r"جماعة|تدافع|شخصيات|اكثر من شخصية|crowd"),
]

MATERIAL_WORDS = {"silk": r"حرير", "cotton": r"قطن", "denim": r"جينز|دنيم", "leather": r"جلد", "jelly": r"جلي|جيلي",
                  "rubber": r"مطاط", "wood": r"خشب", "metal": r"حديد|معدن", "stone": r"حجر", "honey": r"عسل", "oil": r"زيت",
                  "water": r"ماي|ماء", "sand": r"رمل", "snow": r"ثلج"}

TYPE_FOR = {"cloth": ("cloth", "flag", "cape"), "softbody": ("softbody", "cartoon_ball"), "rigid": ("rigid",), "fluid": ("fluid",),
            "hair": ("hair",), "particles": ("sand",)}
MAT_KIND = {"silk": "cloth", "cotton": "cloth", "denim": "cloth", "leather": "cloth", "jelly": "softbody", "rubber": "softbody",
            "wood": "rigid", "metal": "rigid", "stone": "rigid", "honey": "fluid", "oil": "fluid", "water": "fluid", "sand": "particles"}

MORE = r"اقوى|أقوى|اكثر|أكثر|زيد|زود|اعلى|أعلى|هواية|كلش|stronger|more"
LESS = r"اضعف|أضعف|اقل|أقل|نقص|خفف|شوية|weaker|less"

ALLOWED_SET = {"wind.strength": (0, 900), "wind.gust": (0, 1), "wind.turbulence": (0, 1), "gravity.scale": (0, 3),
               "ground.friction": (0, 1), "ground.bounce": (0, 0.95), "seconds": (0.5, 12), "fps": (6, 30),
               "cartoon.squash": (0, 1.5), "cartoon.stretch": (0, 1.5), "cartoon.hang": (0, 1.5), "cartoon.anticipation": (0, 1.5),
               "cartoon.smear": (0, 1.5), "debug": None, "quality": None}
OBJ_TYPES = {"cloth", "flag", "cape", "hair", "softbody", "cartoon_ball", "rigid", "fluid", "sand", "fire", "smoke", "particles",
             "walker", "ragdoll", "skeleton", "muscle", "jiggle", "crowd"}


LABEL = {"wind.strength": "قوة الهوا", "wind.gust": "الهبات", "wind.turbulence": "الاضطراب", "gravity.scale": "الجاذبية",
         "ground.friction": "احتكاك الأرض", "ground.bounce": "الارتداد", "seconds": "المدة (ث)", "fps": "الإطارات/ث",
         "cartoon.squash": "العصر", "cartoon.stretch": "المط", "cartoon.hang": "التعليق بالقمة", "cartoon.anticipation": "التحضير",
         "cartoon.smear": "مسحة الحركة", "debug": "عرض التصحيح", "quality": "الجودة"}


def _fmt(v):
    return {True: "شغال", False: "طافي"}.get(v, v) if isinstance(v, bool) else v


def _has(rx: str, t: str) -> bool:
    return re.search(rx, t) is not None


def detect_system(text: str) -> str | None:
    t = " " + text.lower() + " "
    for sid, rx in SYSTEM_WORDS:
        if _has(rx, t):
            return sid
    return None


# ===== الأوامر الموحدة =====
def _set_path(scene: dict, path: str, value):
    if path not in ALLOWED_SET:
        raise ValueError(f"إعداد غير مسموح: {path}")
    rng = ALLOWED_SET[path]
    if rng is not None:
        value = float(max(rng[0], min(rng[1], float(value))))
    elif path == "debug":
        value = bool(value)
    elif path == "quality":
        value = "full" if value == "full" else "preview"
    parts = path.split(".")
    d = scene
    for p in parts[:-1]:
        d = d.setdefault(p, {})
    d[parts[-1]] = value


def apply_ops(scene: dict, ops: list[dict]) -> tuple[dict, list[str]]:
    """يطبق أوامر منظمة على نسخة من المشهد. يرجع (المشهد الجديد، وصف عربي لكل أمر). أمر خاطئ ← ValueError."""
    s = copy.deepcopy(scene)
    notes: list[str] = []
    for op in ops[:20]:
        kind = op.get("op")
        if kind == "preset":
            s = presets.preset(str(op.get("id")))
            notes.append(f"بديت من مشهد «{presets.BY_ID[op['id']]['ar']}»")
        elif kind == "set":
            _set_path(s, str(op.get("path")), op.get("value"))
            notes.append(f"{LABEL.get(op['path'], op['path'])} = {_fmt(op.get('value'))}")
        elif kind == "scale":
            path = str(op.get("path")); cur = s
            for p in path.split("."):
                cur = cur.get(p) if isinstance(cur, dict) else None
            base = float(cur if isinstance(cur, (int, float)) else (120 if path == "wind.strength" else 1))
            _set_path(s, path, base * float(op.get("by", 1)))
            notes.append(f"{LABEL.get(path, path)} × {op.get('by')}")
        elif kind == "add":
            o = dict(op.get("object") or {})
            if o.get("type") not in OBJ_TYPES:
                raise ValueError(f"نوع جسم مو معروف: {o.get('type')}")
            o.setdefault("id", f"{o['type']}{len(s['objects']) + 1}")
            s["objects"].append(o)
            notes.append(f"ضفت {o['type']}")
        elif kind == "remove":
            before = len(s["objects"])
            s["objects"] = [o for o in s["objects"] if o.get("id") != op.get("id") and o.get("type") != op.get("type")]
            notes.append(f"شلت {before - len(s['objects'])} جسم")
        elif kind == "material":
            m = str(op.get("material"))
            if m not in MATERIALS:
                raise ValueError(f"مادة مو معروفة: {m}")
            hit = 0
            for o in s["objects"]:
                if (op.get("id") and o.get("id") == op["id"]) or (not op.get("id") and o.get("type") in TYPE_FOR.get(MAT_KIND.get(m, ""), ())):
                    o["material"] = m; hit += 1
            notes.append(f"المادة ← {MATERIALS[m]['ar']} ({hit} جسم)" if hit else f"ماكو جسم بالمشهد يناسب مادة {MATERIALS[m]['ar']}")
        elif kind == "edit":
            for o in s["objects"]:
                if o.get("id") == op.get("id"):
                    for k, v in (op.get("fields") or {}).items():
                        if k in ("x", "y", "w", "h", "r", "size", "vx", "vy", "color", "count", "strands", "length", "speed", "rate", "strength"):
                            o[k] = v
            notes.append(f"عدلت {op.get('id')}")
        else:
            raise ValueError(f"أمر مو معروف: {kind}")
    return normalize(s), notes


def rule_ops(text: str, scene: dict | None) -> list[dict]:
    """يحول الجملة لأوامر بالقواعد. يرجع [] إذا ما فهم شي."""
    t = " " + text.strip().lower() + " "
    ops: list[dict] = []
    sid = detect_system(t)
    has_scene = bool(scene and scene.get("objects"))
    modifier_only = has_scene and _has(r"خلي|خلّي|سوي|زيد|نقص|خفف|بدون|شيل|ضيف|غير|بدل|اقوى|اضعف|اسرع|ابطأ|ابطء|اطول|اقصر|ديبك|تصحيح", t)
    # نظام جديد إلا إذا الجملة تعديل على المشهد الحالي وكلمة النظام مجرد مادة أو مؤثر يضاف
    adders = {"fire": {"type": "fire", "x": 500, "y": 860, "w": 90}}
    fresh = _has(r"سويلي|سوي لي|اريد|أريد|ابغى|جديد|ابدي|ارسم|بدل المشهد|new", t)
    cartoon_mod = sid == "cartoon" and has_scene and not fresh and _has(r"كرتوني|مبالغ|خليه|خليها", t)
    if sid and not cartoon_mod and (fresh or not has_scene or not modifier_only):
        ops.append({"op": "preset", "id": sid})
    elif sid in adders and modifier_only:
        ops.append({"op": "add", "object": adders[sid]})
    # المؤثرات الجوية
    if _has(r"مطر|rain", t):
        ops.append({"op": "add", "object": {"type": "particles", "kind": "rain"}})
    if _has(r"ثلج|snow", t) and sid != "particles":
        ops.append({"op": "add", "object": {"type": "particles", "kind": "snow"}})
    # الهوا
    if _has(r"بدون هوا|بلا هوا|وكف الهوا|no wind", t):
        ops.append({"op": "set", "path": "wind.strength", "value": 0})
    elif _has(r"هوا|ريح|عاصف|wind", t):
        if _has(MORE, t) or _has(r"عاصف", t):
            ops.append({"op": "scale", "path": "wind.strength", "by": 1.7})
        elif _has(LESS, t):
            ops.append({"op": "scale", "path": "wind.strength", "by": 0.5})
        elif not any(o["op"] == "preset" and o["id"] == "wind" for o in ops) and not (scene and scene.get("wind", {}).get("strength", 0) > 0 and not ops):
            ops.append({"op": "set", "path": "wind.strength", "value": 260})
        if _has(r"يسار|left", t):
            ops.append({"op": "set_dir", "dir": [-1, 0]})
    # الجاذبية
    if _has(r"قمر|فضاء|بلا جاذبية|بدون جاذبية|جاذبية (اقل|أقل|قليلة|ضعيفة)|يطوف|moon|low gravity", t):
        ops.append({"op": "set", "path": "gravity.scale", "value": 0.0 if _has(r"بلا جاذبية|بدون جاذبية|فضاء", t) else 0.3})
    elif _has(r"جاذبية (اقوى|أقوى|اكثر|أكثر|عالية)|ثقيل|اثقل|أثقل|heavy", t):
        ops.append({"op": "set", "path": "gravity.scale", "value": 1.8})
    # الوقت
    if _has(r"ابطأ|ابطء|بطيء|سلو|slow", t):
        ops.append({"op": "set", "path": "fps", "value": 30}); ops.append({"op": "scale", "path": "seconds", "by": 1.5})
    if _has(r"اطول|أطول|longer", t):
        ops.append({"op": "scale", "path": "seconds", "by": 1.5})
    if _has(r"اقصر|أقصر|shorter", t):
        ops.append({"op": "scale", "path": "seconds", "by": 0.6})
    # الارتداد والاحتكاك
    if _has(r"ينط هواية|يرتد هواية|نطاط|bouncy", t):
        ops.append({"op": "set", "path": "ground.bounce", "value": 0.7})
    if _has(r"زلق|يزحلق|ثلج على الأرض|slippery", t):
        ops.append({"op": "set", "path": "ground.friction", "value": 0.05})
    # الكرتوني
    if _has(r"كرتوني|مبالغ|مط وعصر|cartoon", t) and not any(o.get("op") == "preset" and o.get("id") == "cartoon" for o in ops):
        for k, v in (("squash", 1.0), ("stretch", 1.0), ("hang", 0.6), ("anticipation", 0.5), ("smear", 0.5)):
            ops.append({"op": "set", "path": f"cartoon.{k}", "value": v})
    if _has(r"واقعي|بدون مبالغة|realistic", t):
        for k in ("squash", "stretch", "hang", "anticipation", "smear"):
            ops.append({"op": "set", "path": f"cartoon.{k}", "value": 0})
    # التصحيح والجودة
    if _has(r"ديبك|تصحيح|خطوط القوى|debug", t):
        ops.append({"op": "set", "path": "debug", "value": not _has(r"بدون|شيل|طفي", t)})
    if _has(r"جودة كاملة|عالية الجودة|نهائي|full quality", t):
        ops.append({"op": "set", "path": "quality", "value": "full"})
    # المواد
    for m, rx in MATERIAL_WORDS.items():
        if _has(rx, t) and m not in ("water", "sand", "snow"):
            ops.append({"op": "material", "material": m})
            break
    return ops


def apply_all(scene: dict, ops: list[dict]) -> tuple[dict, list[str]]:
    plain = [o for o in ops if o.get("op") != "set_dir"]
    s, notes = apply_ops(scene, plain)
    for o in ops:
        if o.get("op") == "set_dir":
            d = o.get("dir") or [1, 0]
            s["wind"]["dir"] = [float(max(-1, min(1, d[0]))), float(max(-1, min(1, d[1])))]
            notes.append("اتجاه الهوا ← " + ("يسار" if s["wind"]["dir"][0] < 0 else "يمين"))
    return s, notes


LLM_SYSTEM = """انت وكيل الفيزياء بأستوديو شخبط. تحول طلب المستخدم (عربي/عراقي) لأوامر JSON تعدل مشهد فيزياء 2D (إحداثيات 0..1000، الأرض y=880).
رجع JSON بس: {"say": "جملة عراقية قصيرة", "ops": [ ... ]}
الأوامر المسموحة:
{"op":"preset","id":ID}  ID من: skeletal,cloth,hair,softbody,muscle,rigid,fluid,wind,fire,particles,cartoon,secondary,ground,multi
{"op":"set","path":P,"value":V}  P من: wind.strength(0-900), wind.gust, wind.turbulence, gravity.scale(0-3), ground.friction, ground.bounce, seconds(0.5-12), fps, cartoon.squash, cartoon.stretch, cartoon.hang, cartoon.anticipation, cartoon.smear, debug
{"op":"add","object":{"type":T,...}}  T من: cloth,flag,cape,hair,softbody,cartoon_ball,rigid(shape box/circle/triangle, size),fluid(w,h,material water/honey/oil),sand,fire,particles(kind snow/rain/confetti),walker,ragdoll,muscle,jiggle,crowd(count)
{"op":"remove","id":ID}  {"op":"material","material":M}  M من: silk,cotton,denim,leather,jelly,rubber,wood,metal,stone,honey,oil,water
{"op":"edit","id":ID,"fields":{"x":..,"y":..,"vx":..,"color":"#hex"}}
لا تكتب شي غير الـJSON."""


def parse_llm(text: str) -> tuple[str, list[dict]]:
    m = re.search(r"\{.*\}", text or "", re.S)
    if not m:
        raise ValueError("النموذج ما رجع JSON")
    d = json.loads(m.group(0))
    ops = d.get("ops") or []
    if not isinstance(ops, list):
        raise ValueError("ops لازم قائمة")
    return str(d.get("say") or "")[:300], [o for o in ops if isinstance(o, dict)][:20]


# ===== الجلسة (تاريخ المشاهد للتراجع) =====
@dataclass
class Session:
    id: str
    history: list[dict] = field(default_factory=list)
    log: list[dict] = field(default_factory=list)
    last_sim: str | None = None
    touched: float = field(default_factory=time.time)

    @property
    def scene(self) -> dict | None:
        return self.history[-1] if self.history else None


SESSIONS: dict[str, Session] = {}


def session(sid: str) -> Session:
    for k in [k for k, v in SESSIONS.items() if time.time() - v.touched > 6 * 3600]:
        SESSIONS.pop(k, None)
    s = SESSIONS.get(sid)
    if s is None:
        s = SESSIONS[sid] = Session(sid)
    s.touched = time.time()
    return s


def push(sess: Session, scene: dict):
    sess.history.append(copy.deepcopy(scene))
    del sess.history[:-20]


def undo(sess: Session) -> dict | None:
    if len(sess.history) > 1:
        sess.history.pop()
    return sess.scene


async def interpret(text: str, scene: dict | None, client=None) -> dict:
    """يرجع {"scene", "ops", "notes", "say", "by"}. by = rules | model."""
    ops = rule_ops(text, scene)
    by = "rules"
    say = ""
    if not ops and client is not None:
        cur = json.dumps({k: scene[k] for k in ("objects", "wind", "gravity", "cartoon", "seconds")}, ensure_ascii=False)[:2500] if scene else "{}"
        raw, _ = await client.complete("physics", LLM_SYSTEM, [{"role": "user", "content": f"المشهد الحالي: {cur}\nالطلب: {text}"}], max_tokens=700, temperature=0.2)
        say, ops = parse_llm(raw)
        by = "model"
    if not ops:
        raise ValueError("ما فهمت شنو تريد بالفيزياء. جرب: «ستارة بالهوا»، «جلي يطيح»، «ماي ينكب»، «خلي الهوا أقوى»، «جاذبية القمر».")
    new, notes = apply_all(scene or default_scene(), ops)
    if not say:
        sid = next((o["id"] for o in ops if o.get("op") == "preset"), None)
        say = (f"تمام، سويت {presets.BY_ID[sid]['ar']}: " if sid else "عدلت المشهد: ") + "، ".join(notes[:6])
    return {"scene": new, "ops": ops, "notes": notes, "say": say, "by": by}
