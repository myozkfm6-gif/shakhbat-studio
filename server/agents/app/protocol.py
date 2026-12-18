"""أوامر الرسم: نسخة بايثون من قواعد AgentProtocol.kt بالتطبيق (نفس الأنواع والحدود والرسائل).

السيرفر ما يرسم ولا ينفذ أي شي باللوحة. هذا الملف يتحقق من أوامر Drawing Agent قبل ما ترجع للتطبيق،
حتى الناقد والـQA يشتغلون على نتيجة حقيقية، والتطبيق يعيد نفس التحقق قبل التنفيذ بالمحرك (AgentProtocol.parse).
أي تغيير بالبروتوكول بالتطبيق لازم ينعكس هنا؛ اختبار test_protocol_matches_app يقارن القوائم بملف الكوتلن.
"""
from __future__ import annotations

import json
import math
import re
from dataclasses import dataclass, field
from typing import Any

MAX_ACTS = 260
MAX_LINE_POINTS = 160
TYPES = ["part", "brush", "line", "ellipse", "fill", "fill_ellipse", "use", "revert", "remove", "frame_new", "frame_go"]
BRUSHES = {"pen", "pencil", "marker", "eraser"}
SKETCH_MAX_PX = 5.0
_LIB: dict | None = None


def brush_library() -> dict:
    """مكتبة فرش ڤيلرو (48 فرشاة من ToonCraft، MIT أو Apache-2.0) محولة لإعدادات محرك شخبط."""
    global _LIB
    if _LIB is None:
        import json
        from pathlib import Path
        d = json.loads((Path(__file__).parent / "brushes" / "velro.json").read_text(encoding="utf-8"))
        _LIB = {}
        for st in d["sets"]:
            for b in st["brushes"]:
                _LIB[b["id"]] = {**b, "set": st["id"], "set_ar": st["name_ar"]}
    return _LIB


def brush_preset(name: str) -> dict | None:
    lib = brush_library()
    k = name.strip().lower().replace(" ", "_")
    return lib.get(k) or next((b for b in lib.values() if b["name"].lower() == name.strip().lower() or b["name_ar"] == name.strip()), None)
NEXT = {"wait", "continue", "look"}

# أدوات المحرك الحقيقية الي يترجم لها التطبيق كل فعل (للتوثيق والعرض؛ مأخوذة من Sketchbook.compile)
ENGINE_MAP = {
    "part": "layer.new / layer.clear (طبقة لكل جزء مسمى، مع إصدارات للتراجع)",
    "brush": "paint.tool + paint.color + paint.size + paint.opacity",
    "line": "paint.stroke (خط حر ناعم بالنقاط)",
    "ellipse": "paint.stroke (بيضوي مرسوم باليد)",
    "fill": "fill.lasso (تلوين شكل مغلق)",
    "fill_ellipse": "fill.lasso (بيضوي)",
    "use": "layer.select (يكمل على جزء موجود)",
    "revert": "layer.restore (يرجّع الإصدار السابق للجزء)",
    "remove": "layer.clear (يمسح الجزء)",
    "frame_new": "frame.add (إطار تحريك جديد)",
    "frame_go": "frame.select",
}


class ProtocolError(Exception):
    pass


@dataclass
class Checked:
    say: str
    actions: list[dict[str, Any]]
    next: str
    canvas: str
    plan: str = ""
    rejected: list[str] = field(default_factory=list)
    truncated: bool = False

    def to_json(self) -> dict[str, Any]:
        return {"say": self.say, "plan": self.plan, "actions": self.actions, "next": self.next, "canvas": self.canvas}

    def stats(self) -> dict[str, Any]:
        types: dict[str, int] = {}
        for a in self.actions:
            types[a["t"]] = types.get(a["t"], 0) + 1
        parts = [a["name"] for a in self.actions if a["t"] == "part"]
        xs, ys = [], []
        for a in self.actions:
            for p in a.get("pts", []):
                xs.append(p[0]); ys.append(p[1])
            if "cx" in a:
                xs += [a["cx"] - a["rx"], a["cx"] + a["rx"]]; ys += [a["cy"] - a["ry"], a["cy"] + a["ry"]]
        box = [min(xs), min(ys), max(xs), max(ys)] if xs else None
        return {"acts": len(self.actions), "types": types, "parts": parts, "rejected": len(self.rejected),
                "bbox": [round(v) for v in box] if box else None,
                "coverage": round(((box[2] - box[0]) * (box[3] - box[1])) / 1_000_000, 3) if box else 0.0,
                "frames": types.get("frame_new", 0)}


def extract_json(text: str) -> str | None:
    start = text.find("{")
    if start < 0:
        return None
    depth = 0; in_str = False; esc = False
    for i in range(start, len(text)):
        c = text[i]
        if in_str:
            if esc: esc = False
            elif c == "\\": esc = True
            elif c == '"': in_str = False
            continue
        if c == '"': in_str = True
        elif c == "{": depth += 1
        elif c == "}":
            depth -= 1
            if depth == 0:
                return text[start:i + 1]
    return None


def _num(m: dict, k: str) -> float:
    v = m.get(k)
    if isinstance(v, str):
        try: v = float(v)
        except ValueError: v = None
    if not isinstance(v, (int, float)) or isinstance(v, bool):
        raise ProtocolError(f"ينقص «{k}»")
    v = float(v)
    if not math.isfinite(v):
        raise ProtocolError(f"«{k}» مو رقم")
    return v


def _coord(m, k):
    v = _num(m, k)
    if v < -50 or v > 1050:
        raise ProtocolError(f"«{k}»={v:g} خارج 0..1000")
    return min(1000.0, max(0.0, v))


def _radius(m, k):
    v = _num(m, k)
    if v <= 0 or v > 1000:
        raise ProtocolError(f"«{k}»={v:g} خارج 1..1000")
    return v


_HEX = re.compile(r"^#?([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")


def _color(m, k, d=None) -> str:
    s = m.get(k, d)
    if s is None:
        raise ProtocolError(f"ينقص اللون «{k}»")
    if not isinstance(s, str) or not _HEX.match(s.strip()):
        raise ProtocolError(f"لون غير صالح «{s}»")
    h = s.strip().lstrip("#").upper()
    return "#" + h


def _points(m, k, mn):
    pts = m.get(k)
    if not isinstance(pts, list) or len(pts) < mn:
        raise ProtocolError(f"«{k}» يحتاج {mn} نقاط على الأقل")
    if len(pts) > MAX_LINE_POINTS:
        raise ProtocolError(f"«{k}» بيه {len(pts)} نقطة؛ الحد {MAX_LINE_POINTS}")
    out = []
    for p in pts:
        if not isinstance(p, list) or len(p) < 2 or not all(isinstance(x, (int, float)) and not isinstance(x, bool) for x in p[:2]):
            raise ProtocolError("نقطة مو [x,y]")
        x, y = float(p[0]), float(p[1])
        if not (math.isfinite(x) and math.isfinite(y)) or x < -50 or x > 1050 or y < -50 or y > 1050:
            raise ProtocolError("نقطة خارج 0..1000")
        out.append([round(min(1000, max(0, x)), 1), round(min(1000, max(0, y)), 1)])
    return out


def _name(m):
    n = str(m.get("name", "")).strip()[:40]
    if not n:
        raise ProtocolError("ينقص اسم الجزء")
    return n


def _f(m, k, d):
    v = m.get(k, d)
    return float(v) if isinstance(v, (int, float)) and not isinstance(v, bool) else float(d)


def act(m: dict) -> dict | None:
    t = m.get("t")
    if t == "part":
        return {"t": "part", "name": _name(m), "label": str(m.get("label", "")).strip()[:40]}
    if t == "brush":
        pre = None
        if m.get("preset"):
            pre = brush_preset(str(m["preset"]))
            if pre is None:
                raise ProtocolError(f"فرشاة «{m['preset']}» مو بالمكتبة")
            if pre["tool"] not in BRUSHES:
                raise ProtocolError(f"«{pre['name_ar']}» فرشاة {pre['set_ar']}؛ استعملها باستوديو البكسل أو بأمر fill")
        tool = m.get("tool") or (pre or {}).get("tool") or "pen"
        if tool not in BRUSHES:
            raise ProtocolError(f"فرشاة «{tool}» غير موجودة ({', '.join(sorted(BRUSHES))})")
        size = _f(m, "size", (pre or {}).get("size", 8))
        if not 1 <= size <= 80:
            raise ProtocolError(f"الحجم {size:g} خارج 1..80")
        if tool == "pencil":
            size = min(size, SKETCH_MAX_PX)   # السكتش: خط القلم ما يتجاوز 5 بكسل
        op = _f(m, "opacity", (pre or {}).get("opacity", 1))
        if not 0.05 <= op <= 1:
            raise ProtocolError("الشفافية خارج 0.05..1")
        out = {"t": "brush", "tool": tool, "color": "#FF000000" if tool == "eraser" else _color(m, "color", "#1A1A1A"), "size": size, "opacity": op}
        if pre:
            out["preset"] = pre["id"]
        return out
    if t == "line":
        return {"t": "line", "pts": _points(m, "pts", 2), "closed": bool(m.get("closed", False)), "taper": bool(m.get("taper", True))}
    if t == "ellipse":
        return {"t": "ellipse", "cx": _coord(m, "cx"), "cy": _coord(m, "cy"), "rx": _radius(m, "rx"), "ry": _radius(m, "ry"), "rot": _f(m, "rot", 0)}
    if t == "fill":
        return {"t": "fill", "pts": _points(m, "pts", 3), "color": _color(m, "color"), "opacity": min(1.0, max(0.05, _f(m, "opacity", 1)))}
    if t == "fill_ellipse":
        return {"t": "fill_ellipse", "cx": _coord(m, "cx"), "cy": _coord(m, "cy"), "rx": _radius(m, "rx"), "ry": _radius(m, "ry"),
                "rot": _f(m, "rot", 0), "color": _color(m, "color"), "opacity": min(1.0, max(0.05, _f(m, "opacity", 1)))}
    if t in ("use", "revert", "remove"):
        return {"t": t, "name": _name(m)}
    if t == "frame_new":
        return {"t": "frame_new"}
    if t == "frame_go":
        i = int(_f(m, "index", 0))
        if not 0 <= i <= 2000:
            raise ProtocolError("رقم الإطار خارج 0..2000")
        return {"t": "frame_go", "index": i}
    return None


def check(text_or_obj: str | dict) -> Checked:
    """يقرأ رد Drawing Agent ويتحقق من كل فعل. يرمي ProtocolError إذا ماكو JSON مقروء."""
    if isinstance(text_or_obj, dict):
        o = text_or_obj
    else:
        js = extract_json(text_or_obj)
        if js is None:
            raise ProtocolError("ماكو JSON بالرد")
        try:
            o = json.loads(js)
        except json.JSONDecodeError as e:
            raise ProtocolError(f"JSON مكسور: {str(e)[:80]}") from e
    if not isinstance(o, dict):
        raise ProtocolError("الرد مو كائن JSON")
    raw = o.get("actions") or []
    if not isinstance(raw, list):
        raise ProtocolError("actions مو قائمة")
    if len(raw) > MAX_ACTS:
        raise ProtocolError(f"أفعال هواية ({len(raw)}) بدور واحد؛ الحد {MAX_ACTS}. قسّم الرسم على أدوار.")
    acts, rejected = [], []
    for i, a in enumerate(raw):
        if not isinstance(a, dict):
            rejected.append(f"الفعل {i + 1}: مو كائن"); continue
        try:
            r = act(a)
            if r is None: rejected.append(f"الفعل {i + 1}: نوع «{a.get('t')}» غير معروف")
            else: acts.append(r)
        except ProtocolError as e:
            rejected.append(f"الفعل {i + 1} ({a.get('t')}): {e}")
    nxt = o.get("next", "wait")
    return Checked(str(o.get("say", "")).strip(), acts, nxt if nxt in NEXT else "wait",
                   "new" if o.get("canvas") == "new" else "same", str(o.get("plan", ""))[:2000], rejected)


MIN_LAYERS = {"character": 6, "scene": 5, "draw": 2}


def structure_problems(c: Checked, kind: str | None = None) -> list[str]:
    """فحص بنيوي (بدون نموذج): أشياء يعرف الناقد والـQA إنها غلط أكيد.
    kind: نوع المهمة؛ الشخصية والمشهد لازم ينرسمون بطبقات (part لكل جزء: arm_r، arm_l، ...)."""
    p = []
    if not c.actions:
        return ["ماكو ولا فعل رسم"]
    first_draw = next((a for a in c.actions if a["t"] in ("line", "ellipse", "fill", "fill_ellipse")), None)
    if first_draw is not None and c.actions.index(first_draw) < next((i for i, a in enumerate(c.actions) if a["t"] in ("part", "use")), 10**9):
        p.append("أكو رسم قبل أول part/use: التطبيق يرسمه على طبقة عامة")
    s = c.stats()
    if s["bbox"] and s["coverage"] < 0.04:
        p.append(f"الرسمة صغيرة كلش (تغطي {s['coverage'] * 100:.1f}٪ من اللوحة)")
    if s["types"].get("line", 0) + s["types"].get("ellipse", 0) == 0:
        p.append("ماكو حدود (line/ellipse): الرسمة تطلع بقع لون بدون خطوط")
    if c.rejected:
        p.append(f"{len(c.rejected)} فعل مرفوض: {c.rejected[0]}")
    names = [a["name"] for a in c.actions if a["t"] == "part"]
    seg, dup = [], set()   # نفس الجزء مرتين بنفس الإطار = غلط؛ بإطار جديد = طبيعي (التحريك)
    for a in c.actions:
        if a["t"] in ("frame_new", "frame_go"):
            seg = []
        elif a["t"] == "part":
            if a["name"] in seg: dup.add(a["name"])
            seg.append(a["name"])
    names = list(dict.fromkeys(names))
    if dup:
        p.append("نفس الجزء انفتح مرتين بنفس الدور (الثاني يمسح الأول): " + ", ".join(sorted(dup)))
    need = MIN_LAYERS.get(kind or "", 0)
    if kind == "draw" and len(c.actions) < 15:
        need = 0
    layers = len(set(names) | {a["name"] for a in c.actions if a["t"] == "use"})
    if need and layers < need:
        p.append(f"الرسمة بطبقات قليلة ({layers}): كل جزء لازم بطبقته (body، head، eyes، mouth، arm_r، arm_l، leg_r، leg_l، ملابس، عناصر الخلفية) — المطلوب {need} طبقات على الأقل")
    if kind == "animation" and s["frames"] == 0:
        p.append("التحريك بدون إطارات: بعد الإطار الأول سوّي frame_new لكل إطار وارسم بيه الجزء المتحرك (part بنفس الاسم) بوضعيته الجديدة")
    if kind == "character":
        low = {n.lower() for n in names}
        has = lambda *ks: any(k in n for n in low for k in ks)
        if has("head", "face", "راس", "وجه") and has("body", "torso", "dress", "shirt", "جسم"):
            missing = [ar for ar, ks in (("إيدين (arm_r، arm_l)", ("arm", "hand", "يد")), ("رجلين (leg_r، leg_l)", ("leg", "foot", "feet", "رجل")))
                       if not has(*ks)]
            if missing:
                p.append("الشخصية ناقصة: " + " و".join(missing) + " — كل طرف بطبقته حتى تنحرك")
    return p
