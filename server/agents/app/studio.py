"""أدوات الاستوديو الحسابية (بدون نموذج لغة): كلها تطلع أوامر بنفس بروتوكول الرسم أو بيانات منظمة، قابلة للفحص والتراجع.

- دليل الأسلوب: أسلوب الحلقة المرجعية (مقاس من الفيديو نفسه) + قياس أسلوب من أي صور جديدة.
- صورة ← كرتون: يحلل الصورة ويحولها لرسمة بطبقات (أشكال كبيرة/متوسطة/صغيرة + خطوط) بنفس محرك الرسم، تنعدل.
- الإطارات الوسيطة: من وضعيتين بنفس أسماء الأجزاء يطلع الإطارات بينهم (تسهيل دخول/خروج).
- مدير الاستمرارية: يكشف تغيّر لون/مكان/اختفاء جزء بين الإطارات أو اللقطات بدون سبب.
- مدير الإنتاج: يعد اللقطات والإطارات والوقت المتوقع ويوزع الشغل على الوكلاء.
- الكاميرا الافتراضية: تقريب/إبعاد/تحريك/اهتزاز/متابعة جزء، تنطبق على إطارات الرسم المعروضة.
- إعادة الرسم: لقطة بعد كل ضربة، حتى تتفرج على الرسمة من أول خط لآخر خط.
"""
from __future__ import annotations

import io
import math
import re
from typing import Any

from PIL import Image, ImageFilter

# ===== دليل أسلوب الحلقة المرجعية =====
# مقاس فعلياً من الحلقة المرفقة (37 لقطة، 1280x720): أغلب الخطوط 2-3 بكسل (عرض 720) = 4 وحدات بلوحة 1000،
# لون الخط رصاصي غامق كلش مو أسود صافي، والألوان مطفية (بيج، رمادي، زيتوني، خمري، أخضر نعناعي).
EPISODE_STYLE: dict[str, Any] = {
    "id": "episode_ref",
    "name": "أسلوب الحلقة المرجعية",
    "source": "حلقة مرفقة من المستخدم (قياس آلي من 37 لقطة + ملاحظة بصرية)",
    "line": {"color": "#182020", "size": 4, "outer_size": 5, "detail_size": 3, "taper": False,
             "measured_px_at_720p": {"1": 14.8, "2": 24.6, "3": 23.7, "4": 15.6, "5": 8.0, "6+": 13.3}},
    "palette": [
        {"name": "جدار بيج", "hex": "#CCCCB4"}, {"name": "ضوء فاتح", "hex": "#E4E4CC"}, {"name": "ظل بيج", "hex": "#9C9C84"},
        {"name": "جلد", "hex": "#CCB49C"}, {"name": "جلد ظل", "hex": "#B49C9C"}, {"name": "قميص خمري", "hex": "#A04858"},
        {"name": "أخضر نعناعي", "hex": "#549C84"}, {"name": "ليل أزرق", "hex": "#24243C"}, {"name": "رمادي حجر", "hex": "#6C6C84"},
        {"name": "زيتوني غامق", "hex": "#3C3C24"}, {"name": "شمس", "hex": "#FCCC6C"}, {"name": "بنفسجي عباية", "hex": "#6C546C"},
    ],
    "shading": "ظل واحد مسطح (cel) بلون أغمق من نفس اللون، بدون تدرجات؛ ضوء الشباك يطلع كمساحة مائلة أفتح",
    "eyes": "عيون بيضاء كبيرة دائرية أو بيضوية متلاصقة، بؤبؤ نقطة سوداء صغيرة؛ الحاجب خط واحد سميك يعبر عن المزاج",
    "face": "رأس كبير مربع/مستطيل لأغلب الرجال، أنف كبير بسيط، فم صغير خطي، تجاعيد بخطوط قليلة",
    "proportions": "رأس كبير ≈ ثلث الطول للأطفال وربع للكبار، أطراف رفيعة، أيادي بأربع أصابع بسيطة",
    "backgrounds": "بيوت وجدران بغدادية بخطوط مرتجفة شوية، شقوق وخدوش صغيرة بالخط، ألوان مطفية، سماء فاتحة",
    "camera": "لقطات ثابتة غالباً، قريبة على الوجه للضحك، لقطة عامة للمكان، اهتزاز للصدمة",
    "humor": "تعابير جامدة وردود فعل بطيئة، صمت قبل النكتة، كارثة صغيرة (جرة تنكسر) ثم ردة فعل",
}
STYLES = {EPISODE_STYLE["id"]: EPISODE_STYLE}


def _styles_dir():
    from pathlib import Path
    from app.config import settings
    d = Path(settings.data_dir) / "styles"; d.mkdir(parents=True, exist_ok=True); return d


def all_styles() -> dict[str, dict]:
    """الأساليب الجاهزة + الي انقاست وانحفظت."""
    import json
    out = dict(STYLES)
    try:
        for p in sorted(_styles_dir().glob("*.json")):
            try:
                d = json.loads(p.read_text(encoding="utf-8")); out[d["id"]] = d
            except (OSError, ValueError, KeyError):
                continue
    except OSError:
        pass
    return out


def save_style(st: dict) -> dict:
    import json
    import time
    sid = "custom_" + str(int(time.time()))
    st = {**st, "id": sid}
    (_styles_dir() / f"{sid}.json").write_text(json.dumps(st, ensure_ascii=False, indent=1), encoding="utf-8")
    return st


def style_brief(style_id: str | None) -> str:
    s = all_styles().get(style_id or "")
    if not s:
        return ""
    pal = "، ".join(f"{p['name']} {p['hex']}" for p in s["palette"])
    ln = s["line"]
    extra = "".join(f" {lbl}: {s[k]}." for k, lbl in (("shading", "الظل"), ("eyes", "العيون"), ("face", "الوجه"), ("proportions", "النسب"), ("backgrounds", "الخلفيات")) if s.get(k))
    return (f"دليل الأسلوب «{s['name']}» (التزم بيه): الخط {ln['color']} بحجم {ln['size']} (الحدود الخارجية {ln.get('outer_size', ln['size'])}، التفاصيل {ln.get('detail_size', ln['size'])})، "
            f"بدون تدبيب. الألوان: {pal}.{extra}")


def _np():
    import numpy as np
    return np


def measure_style(images: list[Image.Image], name: str = "أسلوب جديد") -> dict[str, Any]:
    """يقيس أسلوب من صور: سماكة الخط (توزيع أطوال المقاطع الغامقة)، لون الخط، وأكثر الألوان."""
    np = _np()
    runs: dict[int, int] = {}; dark_cols: dict[tuple, int] = {}; cols: dict[tuple, int] = {}
    scale_ref = 720.0; used = 0
    for im in images:
        a = np.asarray(im.convert("RGB")).astype(int)
        h = a.shape[0]
        lum = a.mean(axis=2)
        if lum.mean() < 30:   # إطار أسود
            continue
        used += 1
        k = h / scale_ref
        dark = lum < 60
        for row in dark[::max(1, h // 100)]:
            edges = np.flatnonzero(np.diff(np.concatenate(([0], row.astype(int), [0]))))
            for s, e in zip(edges[::2], edges[1::2]):
                n = int(round((e - s) / k))
                if 1 <= n <= 12:
                    runs[n] = runs.get(n, 0) + 1
        for p in a[dark][::40]:
            key = tuple(int(x) // 8 * 8 for x in p); dark_cols[key] = dark_cols.get(key, 0) + 1
        q = (a[::6, ::6] // 24 * 24 + 12).reshape(-1, 3)
        u, c = np.unique(q, axis=0, return_counts=True)
        for p, n in zip(u.tolist(), c.tolist()):
            cols[tuple(p)] = cols.get(tuple(p), 0) + n
    if not used:
        raise ValueError("ماكو صور صالحة للقياس (كلها غامقة أو فارغة)")
    tot = max(1, sum(runs.values()))
    med = 3
    acc = 0
    for n in sorted(runs):
        acc += runs[n]
        if acc >= tot / 2:
            med = n; break
    hexc = lambda c: "#%02X%02X%02X" % tuple(min(255, x) for x in c)
    line_col = hexc(max(dark_cols, key=dark_cols.get)) if dark_cols else "#1A1A1A"
    pal = [hexc(c) for c, _ in sorted(cols.items(), key=lambda kv: -kv[1]) if sum(c) > 120][:12]
    size = max(2, round(med * 1000 / scale_ref))
    return {"id": "custom", "name": name, "source": f"قياس آلي من {used} صورة",
            "line": {"color": line_col, "size": size, "outer_size": size + 1, "detail_size": max(2, size - 1), "taper": False,
                     "measured_px_at_720p": {str(k): round(v / tot * 100, 1) for k, v in sorted(runs.items())}},
            "palette": [{"name": f"لون {i + 1}", "hex": h} for i, h in enumerate(pal)]}


# ===== صورة ← كرتون بطبقات =====
def _dense(poly: list[list[float]], cap: int) -> list[list[float]]:
    """نقاط على أضلاع المضلع بمسافات متساوية: المحرك ينعّم الخطوط (Catmull-Rom)، فالزوايا الحادة تحتاج نقاط كثيفة حتى تبقى مستقيمة.
    الزوايا نفسها تنحفظ دائماً."""
    if len(poly) < 3:
        return poly
    ring = poly + [poly[0]]
    per = sum(math.dist(a, b) for a, b in zip(ring, ring[1:]))
    budget = max(0, cap - len(poly))
    out = []
    for a, b in zip(ring, ring[1:]):
        out.append(list(a))
        extra = int(budget * math.dist(a, b) / per) if per else 0
        for j in range(1, extra + 1):
            u = j / (extra + 1)
            out.append([a[0] + (b[0] - a[0]) * u, a[1] + (b[1] - a[1]) * u])
    if len(out) > cap:   # مضلع زواياه أكثر من الحد: نأخذ عينات منتظمة
        step = len(out) / cap
        out = [out[int(i * step)] for i in range(cap)]
    return out



PHOTO_MODES = {"cartoon": "كرتون بألوان مسطحة", "lineart": "خطوط حبر بدون ألوان", "sketch": "سكتش رصاص"}


def photo_to_cartoon(data: bytes, colors: int = 10, style_id: str | None = "episode_ref", max_shapes: int = 140, mode: str = "cartoon") -> dict[str, Any]:
    """يحول صورة لرسمة كرتونية بأوامر المحرك: كل منطقة لون مسطح (fill) بطبقات حسب الحجم، وحدود الأشكال خطوط بأسلوب الحلقة.
    الشكل مأخوذ من الصورة نفسها (حدود المناطق)، فالأبعاد والنسب تبقى مثل الأصل."""
    import cv2
    np = _np()
    img = Image.open(io.BytesIO(data)).convert("RGB")
    w0, h0 = img.size
    work = 520
    sc = work / max(w0, h0)
    small = np.asarray(img.resize((max(8, round(w0 * sc)), max(8, round(h0 * sc))), Image.LANCZOS))
    h, w = small.shape[:2]
    smooth = cv2.bilateralFilter(small, 9, 60, 60)
    smooth = cv2.medianBlur(smooth, 5)
    lab = cv2.cvtColor(smooth, cv2.COLOR_RGB2LAB).reshape(-1, 3).astype(np.float32)
    k = max(3, min(12, int(colors)))
    cv2.setRNGSeed(7)
    _, labels, centers = cv2.kmeans(lab, k, None, (cv2.TERM_CRITERIA_EPS + cv2.TERM_CRITERIA_MAX_ITER, 30, 0.5), 3, cv2.KMEANS_PP_CENTERS)
    labels = labels.reshape(h, w)
    rgb_centers = cv2.cvtColor(centers.astype(np.uint8).reshape(1, -1, 3), cv2.COLOR_LAB2RGB).reshape(-1, 3)
    # من 0..w الى لوحة 1000 بهامش 50، مع حفظ النسبة
    fit = 900 / max(w, h)
    ox = (1000 - w * fit) / 2; oy = (1000 - h * fit) / 2
    P = lambda x, y: [round(ox + x * fit, 1), round(oy + y * fit, 1)]
    shapes = []
    kernel = np.ones((3, 3), np.uint8)
    for ci in range(k):
        m = (labels == ci).astype(np.uint8) * 255
        m = cv2.morphologyEx(m, cv2.MORPH_OPEN, kernel); m = cv2.morphologyEx(m, cv2.MORPH_CLOSE, kernel)
        # الحدود الخارجية بس: الفتحات تنسد بالمناطق الأصغر الي جواها (تنرسم بعدها لأن الترتيب من الأكبر للأصغر)
        cnts, _ = cv2.findContours(m, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
        for c in cnts:
            area = cv2.contourArea(c)
            if area < w * h * 0.0005:
                continue
            eps = 0.006 * cv2.arcLength(c, True)
            ap = cv2.approxPolyDP(c, max(1.0, eps), True).reshape(-1, 2)
            if len(ap) < 3:
                continue
            shapes.append((area, ci, _dense(ap.tolist(), 150)))
    shapes.sort(key=lambda s: -s[0])
    shapes = shapes[:max_shapes]
    hexc = lambda c: "#%02X%02X%02X" % tuple(int(x) for x in c)
    style = all_styles().get(style_id or "", EPISODE_STYLE)
    line_col = style["line"]["color"]; line_w = style["line"]["size"]
    total = w * h
    bands = [("shape_big", lambda a: a >= total * 0.04), ("shape_mid", lambda a: total * 0.008 <= a < total * 0.04), ("shape_small", lambda a: a < total * 0.008)]
    actions: list[dict] = []
    base = int(np.bincount(labels.ravel(), minlength=k).argmax())   # أرضية بلون المنطقة الأكبر حتى ما تطلع فراغات بيضاء
    actions.append({"t": "part", "name": "base", "label": "الأرضية"})
    if mode not in PHOTO_MODES:
        raise ValueError(f"أسلوب «{mode}» مو موجود؛ المتوفر: {', '.join(PHOTO_MODES)}")
    flat = mode == "cartoon"
    if not flat:   # خطوط بس: ورقة بيضاء، والحبر أسود، والسكتش رصاص رمادي رفيع (≤5 بكسل)
        line_col, line_w = ("#1A1A1A", 6) if mode == "lineart" else ("#4A4A4A", 3)
    actions.append({"t": "fill", "pts": [P(0, 0), P(w, 0), P(w, h), P(0, h)], "color": hexc(rgb_centers[base]) if flat else "#FFFFFF"})
    for name, ok in (bands if flat else []):
        group = [s for s in shapes if ok(s[0])]
        if not group:
            continue
        actions.append({"t": "part", "name": name, "label": {"shape_big": "أشكال كبيرة", "shape_mid": "أشكال متوسطة", "shape_small": "تفاصيل"}[name]})
        for area, ci, ap in group:
            actions.append({"t": "fill", "pts": [P(x, y) for x, y in ap], "color": hexc(rgb_centers[ci])})
    outlines = [s for s in shapes if s[0] >= total * 0.0015][: max(0, 180 - len(actions) - 2)]
    if outlines:
        actions.append({"t": "part", "name": "outline", "label": "الخطوط"})
        actions.append({"t": "brush", "tool": "pen" if mode != "sketch" else "pencil", "color": line_col, "size": line_w, "opacity": 1 if mode != "sketch" else 0.85})
        for area, ci, ap in outlines:
            pts = [P(x, y) for x, y in ap]
            actions.append({"t": "line", "pts": pts + [pts[0]], "closed": False, "taper": False})
    # خطوط التفاصيل (عيون، نظارات، تجاعيد): حواف Canny الطويلة كخطوط مفتوحة رفيعة، من الأطول للأقصر ضمن الحد
    room = 258 - len(actions) - 2
    if room > 5:
        gray = cv2.cvtColor(smooth, cv2.COLOR_RGB2GRAY)
        edges = cv2.Canny(gray, 50, 130)
        ecnts, _ = cv2.findContours(edges, cv2.RETR_LIST, cv2.CHAIN_APPROX_NONE)
        cand = []
        for c in ecnts:
            ln = cv2.arcLength(c, False)
            if ln < max(w, h) * 0.03:
                continue
            ap = cv2.approxPolyDP(c, 1.0, False).reshape(-1, 2).tolist()
            half = ap[: max(2, len(ap) // 2 + 1)]   # كفاف الحافة يلف عليها مرتين؛ نص يكفي
            if len(half) >= 2:
                cand.append((ln, half))
        cand.sort(key=lambda c: -c[0])
        if cand:
            actions.append({"t": "part", "name": "detail_lines", "label": "خطوط التفاصيل"})
            actions.append({"t": "brush", "tool": "pen" if mode != "sketch" else "pencil", "color": line_col, "size": style["line"].get("detail_size", 3) if flat else max(2, line_w - 2), "opacity": 1 if mode != "sketch" else 0.7})
            for ln, pl in cand[:room]:
                pts = [P(x, y) for x, y in pl]
                if len(pts) > 150:
                    step = len(pts) / 150; pts = [pts[int(i * step)] for i in range(150)]
                actions.append({"t": "line", "pts": pts, "closed": False, "taper": True})
    used = sorted({ci for _, ci, _ in shapes})
    counts = np.bincount(labels.ravel(), minlength=k)
    palette = [{"hex": hexc(rgb_centers[ci]), "share": round(float(counts[ci]) / total, 3)} for ci in used]
    palette.sort(key=lambda p: -p["share"])
    return {"actions": actions, "palette": palette if flat else [], "mode": mode, "line": {"color": line_col, "size": line_w},
            "source": {"width": w0, "height": h0, "aspect": round(w0 / h0, 4)},
            "stats": {"shapes": len(shapes), "outlines": len(outlines), "layers": [a["name"] for a in actions if a["t"] == "part"]}}


# ===== الإطارات الوسيطة =====
def _resample(pts: list[list[float]], n: int) -> list[list[float]]:
    if len(pts) == n:
        return [list(p) for p in pts]
    if len(pts) == 1:
        return [list(pts[0]) for _ in range(n)]
    d = [0.0]
    for a, b in zip(pts, pts[1:]):
        d.append(d[-1] + math.dist(a, b))
    L = d[-1] or 1.0
    out = []; j = 0
    for i in range(n):
        t = L * i / (n - 1)
        while j < len(d) - 2 and d[j + 1] < t:
            j += 1
        seg = (d[j + 1] - d[j]) or 1.0
        u = (t - d[j]) / seg
        out.append([pts[j][0] + (pts[j + 1][0] - pts[j][0]) * u, pts[j][1] + (pts[j + 1][1] - pts[j][1]) * u])
    return out


def _parts(actions: list[dict]) -> tuple[list[str], dict[str, list[dict]]]:
    """أوامر الإطار الأول بس (لحد أول frame_new) مقسمة حسب الجزء."""
    order: list[str] = []; parts: dict[str, list[dict]] = {}; cur = None
    for a in actions:
        if a["t"] in ("frame_new", "frame_go"):
            break
        if a["t"] in ("part", "use"):
            cur = a["name"]
            if cur not in parts:
                parts[cur] = []; order.append(cur)
            continue
        if cur is not None:
            parts[cur].append(a)
    return order, parts


EASE = {"linear": lambda t: t, "ease": lambda t: t * t * (3 - 2 * t), "in": lambda t: t * t, "out": lambda t: 1 - (1 - t) ** 2}


def _lerp_op(a: dict, b: dict, t: float) -> dict:
    L = lambda x, y: x + (y - x) * t
    if a["t"] in ("line", "fill"):
        n = max(len(a["pts"]), len(b["pts"]))
        pa, pb = _resample(a["pts"], n), _resample(b["pts"], n)
        r = dict(a); r["pts"] = [[round(L(p[0], q[0]), 1), round(L(p[1], q[1]), 1)] for p, q in zip(pa, pb)]
        return r
    if a["t"] in ("ellipse", "fill_ellipse"):
        r = dict(a)
        for k in ("cx", "cy", "rx", "ry", "rot"):
            r[k] = round(L(float(a.get(k, 0)), float(b.get(k, 0))), 2)
        return r
    if a["t"] == "brush":
        r = dict(a); r["size"] = round(L(a["size"], b["size"]), 2); return r
    return dict(a if t < 0.5 else b)


def inbetween(pose_a: list[dict], pose_b: list[dict], n: int = 3, ease: str = "ease") -> dict[str, Any]:
    """من وضعيتين (كل وحدة أوامر رسم بأجزاء) يطلع تحريك: الوضعية A، n إطارات وسيطة، الوضعية B.
    الجزء الي نفس ترتيب أوامره بالوضعيتين ينحسب بينهم؛ الي يختلف ينقلب بنص الطريق (ويتسجل بالتحذيرات)."""
    n = max(1, min(12, int(n)))
    f = EASE.get(ease, EASE["ease"])
    oa, pa = _parts(pose_a); ob, pb = _parts(pose_b)
    if not oa or not ob:
        raise ValueError("كل وضعية لازم بيها أجزاء (part) بأسماء")
    names = oa + [x for x in ob if x not in pa]
    warnings = []
    matched = []
    for nm in names:
        A, B = pa.get(nm), pb.get(nm)
        if A is None or B is None:
            warnings.append(f"«{nm}» موجود بوضعية وحدة بس: يظهر/يختفي بنص الحركة")
        elif [x["t"] for x in A] != [x["t"] for x in B]:
            warnings.append(f"«{nm}» أوامره مختلفة بين الوضعيتين: ينقلب بنص الحركة بدل ما ينحسب")
        else:
            matched.append(nm)
    def frame(t: float) -> list[dict]:
        out = []
        for nm in names:
            A, B = pa.get(nm), pb.get(nm)
            src = A if (B is None or (A is not None and t < 0.5)) else B
            if A is None and t < 0.5 or B is None and t >= 0.5:
                continue
            out.append({"t": "part", "name": nm})
            if nm in matched:
                out += [_lerp_op(x, y, f(t)) for x, y in zip(A, B)]
            else:
                out += [dict(x) for x in src]
        return out
    acts = frame(0.0)
    for i in range(1, n + 1):
        acts.append({"t": "frame_new"})
        for nm in names:   # نمسح الإطار المنسوخ قبل ما نرسم الوضعية الجديدة
            acts.append({"t": "remove", "name": nm})
        acts += frame(i / (n + 1))
    acts.append({"t": "frame_new"})
    for nm in names:
        acts.append({"t": "remove", "name": nm})
    acts += frame(1.0)
    return {"actions": acts, "frames": n + 2, "matched": matched, "warnings": warnings}


# ===== مدير الاستمرارية =====
def _frames(actions: list[dict]) -> list[dict[str, dict]]:
    """لكل إطار: الجزء ← {colors, bbox}. frame_new يبدأ بنسخة من السابق (مثل المحرك)."""
    frames: list[dict[str, dict]] = [{}]; cur = None; brush = "#1A1A1A"
    def touch(name):
        return frames[-1].setdefault(name, {"colors": set(), "pts": []})
    for a in actions:
        t = a["t"]
        if t == "frame_new":
            frames.append({k: {"colors": set(v["colors"]), "pts": list(v["pts"])} for k, v in frames[-1].items()}); continue
        if t == "part":
            cur = a["name"]; frames[-1][cur] = {"colors": set(), "pts": []}; continue
        if t == "use":
            cur = a["name"]; touch(cur); continue
        if t == "remove":
            frames[-1].pop(a["name"], None); continue
        if t == "brush":
            brush = a["color"]; continue
        if cur is None:
            continue
        e = touch(cur)
        if t in ("line", "ellipse"):
            e["colors"].add(brush[:7])
        if t in ("fill", "fill_ellipse"):
            e["colors"].add(a["color"][:7])
        if t in ("line", "fill"):
            e["pts"] += a["pts"]
        if t in ("ellipse", "fill_ellipse"):
            e["pts"] += [[a["cx"] - a["rx"], a["cy"] - a["ry"]], [a["cx"] + a["rx"], a["cy"] + a["ry"]]]
    for f in frames:
        for v in f.values():
            p = v.pop("pts")
            v["bbox"] = [min(q[0] for q in p), min(q[1] for q in p), max(q[0] for q in p), max(q[1] for q in p)] if p else None
    return frames


def continuity(actions: list[dict], move_limit: float = 180, allowed_changes: list[str] | None = None) -> dict[str, Any]:
    """يكشف بين كل إطارين متتاليين: جزء اختفى أو ظهر، لون جزء تبدل (ملابس/جلد)، وقفزة مكان أكبر من الحد."""
    allowed = set(allowed_changes or [])
    fr = _frames(actions)
    issues = []
    for i in range(1, len(fr)):
        a, b = fr[i - 1], fr[i]
        for nm in a:
            if nm not in b and nm not in allowed:
                issues.append({"frame": i, "part": nm, "kind": "missing", "ar": f"الإطار {i + 1}: «{nm}» اختفى"})
        for nm in b:
            if nm not in a and nm not in allowed:
                issues.append({"frame": i, "part": nm, "kind": "appeared", "ar": f"الإطار {i + 1}: «{nm}» ظهر فجأة"})
        for nm in set(a) & set(b):
            if nm in allowed:
                continue
            ca, cb = a[nm]["colors"], b[nm]["colors"]
            if ca and cb and not (ca & cb):
                issues.append({"frame": i, "part": nm, "kind": "color", "ar": f"الإطار {i + 1}: لون «{nm}» تبدل من {sorted(ca)} إلى {sorted(cb)}"})
            ba, bb = a[nm]["bbox"], b[nm]["bbox"]
            if ba and bb:
                d = math.dist(((ba[0] + ba[2]) / 2, (ba[1] + ba[3]) / 2), ((bb[0] + bb[2]) / 2, (bb[1] + bb[3]) / 2))
                if d > move_limit:
                    issues.append({"frame": i, "part": nm, "kind": "jump", "ar": f"الإطار {i + 1}: «{nm}» قفز {d:.0f} وحدة مرة وحدة"})
    return {"frames": len(fr), "ok": not issues, "issues": issues}


# ===== مدير الإنتاج =====
SECONDS_PER_FRAME = {"drawing": 9.0, "critic": 6.0}   # متوسط مقاس على السيرفر (الرسم ~45ث لـ4-5 إطارات)


def production_estimate(shots: list[dict], fps: int = 12, hold: int = 2) -> dict[str, Any]:
    """يحسب من لقطات الستوري بورد: عدد الإطارات المرسومة (on twos افتراضياً)، الوقت المتوقع، وتوزيع الشغل."""
    fps = max(6, min(30, int(fps))); hold = max(1, min(4, int(hold)))
    rows = []; total_frames = 0; secs = 0.0
    for i, s in enumerate(shots or []):
        dur = float(s.get("duration_s") or s.get("duration") or 2)
        dur = max(0.5, min(30.0, dur))
        drawn = max(1, math.ceil(dur * fps / hold))
        static = bool(re.search(r"(ثابت|صمت|static|hold)", str(s.get("action", "")) + str(s.get("camera", ""))))
        if static:
            drawn = 1
        t = drawn * SECONDS_PER_FRAME["drawing"] + SECONDS_PER_FRAME["critic"]
        rows.append({"shot": s.get("n", i + 1), "duration_s": dur, "frames_drawn": drawn, "frames_shown": round(dur * fps),
                     "agents": ["background", "drawing"] + (["animator"] if drawn > 1 else []) + ["critic"], "est_seconds": round(t)})
        total_frames += drawn; secs += t
    return {"fps": fps, "on": hold, "shots": len(rows), "frames_drawn": total_frames,
            "duration_s": round(sum(r["duration_s"] for r in rows), 1), "est_minutes": round(secs / 60, 1), "per_shot": rows}



# ===== الكاميرا الافتراضية =====
def _key(keys: list[dict], i: int, n: int) -> dict:
    """قيمة الكاميرا بالإطار i من مفاتيح {at:0..1, zoom, x, y, shake, follow} بتنعيم."""
    if not keys:
        return {"zoom": 1.0, "x": 500.0, "y": 500.0, "shake": 0.0, "follow": None}
    t = i / max(1, n - 1)
    ks = sorted(keys, key=lambda k: float(k.get("at", 0)))
    prev = ks[0]; nxt = ks[-1]
    for k in ks:
        if float(k.get("at", 0)) <= t: prev = k
    for k in reversed(ks):
        if float(k.get("at", 0)) >= t: nxt = k
    a0, a1 = float(prev.get("at", 0)), float(nxt.get("at", 0))
    u = 0.0 if a1 == a0 else (t - a0) / (a1 - a0)
    u = u * u * (3 - 2 * u)
    g = lambda k, d: float(prev.get(k, d)) + (float(nxt.get(k, d)) - float(prev.get(k, d))) * u
    return {"zoom": max(0.5, min(4.0, g("zoom", 1))), "x": g("x", 500), "y": g("y", 500), "shake": max(0.0, g("shake", 0)),
            "follow": prev.get("follow") or nxt.get("follow")}


def apply_camera(frames: list[Image.Image], keys: list[dict], actions: list[dict] | None = None, size: int = 480) -> list[Image.Image]:
    """يطبق حركة الكاميرا على إطارات الرسمة: تقريب/إبعاد (zoom)، تحريك (x,y بإحداثيات 0..1000)، اهتزاز، ومتابعة جزء (follow=اسم الجزء)."""
    import random
    rnd = random.Random(3)
    boxes = _frames(actions) if actions else []
    out = []
    n = len(frames)
    for i, im in enumerate(frames):
        c = _key(keys, i, n)
        W, H = im.size
        cx, cy = c["x"], c["y"]
        if c["follow"] and i < len(boxes) and (boxes[i].get(c["follow"]) or {}).get("bbox"):
            b = boxes[i][c["follow"]]["bbox"]; cx, cy = (b[0] + b[2]) / 2, (b[1] + b[3]) / 2
        if c["shake"]:
            cx += rnd.uniform(-1, 1) * c["shake"] * 20; cy += rnd.uniform(-1, 1) * c["shake"] * 20
        half = 500 / c["zoom"]
        cx = min(max(cx, half), 1000 - half) if half < 500 else 500
        cy = min(max(cy, half), 1000 - half) if half < 500 else 500
        s = W / 1000
        box = ((cx - half) * s, (cy - half) * s, (cx + half) * s, (cy + half) * s)
        out.append(im.crop(tuple(int(round(v)) for v in box)).resize((size, size), Image.LANCZOS))
    return out


# ===== إعادة الرسم ضربة بضربة =====
def replay(actions: list[dict], every: int = 1, size: int = 360) -> list[Image.Image]:
    """لقطة بعد كل ضربة (أو كل every ضربات) من أول خط لآخر خط، للإطار الأول."""
    from app import render as rd
    r = rd.Renderer()
    shots = []; k = 0
    for a in actions:
        if a["t"] == "frame_new":
            break
        r.apply(a)
        if a["t"] in ("line", "ellipse", "fill", "fill_ellipse"):
            k += 1
            if k % max(1, every) == 0:
                shots.append(r.compose().resize((size, size)))
    if not shots or k % max(1, every):
        shots.append(r.compose().resize((size, size)))
    return shots


def gif(frames: list[Image.Image], ms: int = 120, tail: int = 0) -> bytes:
    buf = io.BytesIO()
    fr = frames + [frames[-1]] * tail
    fr[0].save(buf, "GIF", save_all=True, append_images=fr[1:], duration=ms, loop=0, optimize=True)
    return buf.getvalue()


def png(img: Image.Image) -> bytes:
    buf = io.BytesIO(); img.save(buf, "PNG", optimize=True); return buf.getvalue()


_ = ImageFilter  # محجوز لفلاتر لاحقة
