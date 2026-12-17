"""محرك رسم البوت: ينفذ نفس أوامر بروتوكول الرسم (protocol.py) على السيرفر بدون فتح التطبيق.

الصراحة: هذا مو محرك أندرويد (VibeToon/Rust) — هذا تنفيذ بايثون لنفس الأوامر ونفس الإحداثيات (0..1000)
ونفس الطبقات (طبقة لكل جزء مسمى) ونفس الإطارات. الفرش تقريبية (قلم/رصاص/ماركر/ممحاة)، فالنتيجة
قريبة من اللي يرسمه التطبيق بس مو مطابقة بكسل ببكسل.

المخرجات: صورة PNG نهائية، وGIF يبين الرسم ضربة ضربة، وGIF للإطارات إذا الرسم بيه تحريك.
"""
from __future__ import annotations

import math
from dataclasses import dataclass, field
from typing import Any

from PIL import Image, ImageDraw

SIZE = 1000          # إحداثيات البروتوكول
OUT = 720            # حجم الصورة الطالعة (تصغير = نعومة حواف)
PAPER = (255, 255, 255, 255)


def rgba(h: str, opacity: float = 1.0) -> tuple[int, int, int, int]:
    h = h.lstrip("#")
    if len(h) == 8:   # AARRGGBB مثل أندرويد
        a, r, g, b = int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), int(h[6:8], 16)
    else:
        a, r, g, b = 255, int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16)
    return r, g, b, max(0, min(255, round(a * opacity)))


def smooth(pts: list[list[float]], closed: bool, steps: int = 6) -> list[tuple[float, float]]:
    """منحنى Catmull-Rom يمر بكل النقاط، حتى الخط يطلع ناعم مثل ضربة يد."""
    p = [(float(x), float(y)) for x, y in pts]
    if len(p) < 3:
        return p
    out = []
    n = len(p)
    rng = range(n) if closed else range(n - 1)
    for i in rng:
        p0 = p[(i - 1) % n] if closed else p[max(i - 1, 0)]
        p1, p2 = p[i], p[(i + 1) % n]
        p3 = p[(i + 2) % n] if closed else p[min(i + 2, n - 1)]
        for s in range(steps):
            t = s / steps; t2 = t * t; t3 = t2 * t
            out.append(tuple(0.5 * ((2 * p1[k]) + (-p0[k] + p2[k]) * t + (2 * p0[k] - 5 * p1[k] + 4 * p2[k] - p3[k]) * t2
                                    + (-p0[k] + 3 * p1[k] - 3 * p2[k] + p3[k]) * t3) for k in (0, 1)))
    out.append(p[0] if closed else p[-1])
    return out


def ellipse_pts(cx, cy, rx, ry, rot, n=72) -> list[tuple[float, float]]:
    c, s = math.cos(math.radians(rot)), math.sin(math.radians(rot))
    return [(cx + rx * math.cos(a) * c - ry * math.sin(a) * s, cy + rx * math.cos(a) * s + ry * math.sin(a) * c)
            for a in (2 * math.pi * i / n for i in range(n + 1))]


@dataclass
class Brush:
    tool: str = "pen"
    color: str = "#1A1A1A"
    size: float = 8
    opacity: float = 1.0


@dataclass
class Frame:
    order: list[str] = field(default_factory=list)          # ترتيب الطبقات (أول جزء تحت)
    layers: dict[str, Image.Image] = field(default_factory=dict)


class Renderer:
    def __init__(self):
        self.frames = [Frame()]
        self.cur = 0
        self.layer: str | None = None
        self.history: dict[str, list[Image.Image]] = {}
        self.brush = Brush()
        self.steps: list[Image.Image] = []   # لقطات الرسم ضربة ضربة

    # ---- الطبقات
    @property
    def frame(self) -> Frame:
        return self.frames[self.cur]

    def _layer(self, name: str) -> Image.Image:
        f = self.frame
        if name not in f.layers:
            f.layers[name] = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0)); f.order.append(name)
        return f.layers[name]

    def _target(self) -> Image.Image:
        return self._layer(self.layer or "sketch")

    # ---- الضربات
    def _stroke(self, pts: list[tuple[float, float]], taper: bool):
        img = self._target()
        w = max(1.0, self.brush.size)
        if self.brush.tool == "eraser":
            mask = Image.new("L", img.size, 0); d = ImageDraw.Draw(mask)
            self._polyline(d, pts, w, 255, taper=False)
            a = img.getchannel("A"); a.paste(0, mask=mask); img.putalpha(a); return
        op = self.brush.opacity * (0.75 if self.brush.tool == "pencil" else 0.6 if self.brush.tool == "marker" else 1.0)
        col = rgba(self.brush.color, op)
        # نرسم على طبقة مؤقتة بلون كامل ثم ندمج بالشفافية، حتى تداخل الضربة ويا نفسها ما يغمق
        tmp = Image.new("L", img.size, 0); d = ImageDraw.Draw(tmp)
        self._polyline(d, pts, w * (1.4 if self.brush.tool == "marker" else 1.0), 255, taper and self.brush.tool != "marker")
        layer = Image.new("RGBA", img.size, col[:3] + (0,)); layer.putalpha(tmp.point(lambda v: v * col[3] // 255))
        img.alpha_composite(layer)

    @staticmethod
    def _polyline(d: ImageDraw.ImageDraw, pts, w, fill, taper):
        n = len(pts)
        for i in range(n - 1):
            k = 1.0
            if taper and n > 6:
                e = min(i, n - 2 - i) / max(1, n * 0.15)
                k = 0.35 + 0.65 * min(1.0, e)
            ww = max(1, round(w * k))
            d.line([pts[i], pts[i + 1]], fill=fill, width=ww)
            r = ww / 2
            d.ellipse([pts[i + 1][0] - r, pts[i + 1][1] - r, pts[i + 1][0] + r, pts[i + 1][1] + r], fill=fill)
        if n == 1:
            r = w / 2; d.ellipse([pts[0][0] - r, pts[0][1] - r, pts[0][0] + r, pts[0][1] + r], fill=fill)

    def _fill(self, poly, color, opacity):
        img = self._target()
        layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
        ImageDraw.Draw(layer).polygon(poly, fill=rgba(color, opacity))
        img.alpha_composite(layer)

    # ---- تنفيذ الأمر
    def apply(self, a: dict[str, Any]):
        t = a["t"]
        if t == "part":
            name = a["name"]
            if name in self.frame.layers:   # جزء موجود: نحفظ نسخة للتراجع ونمسحه ونعيد رسمه
                self.history.setdefault(name, []).append(self.frame.layers[name].copy())
                self.frame.layers[name] = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
            else:
                self._layer(name)
            self.layer = name
        elif t == "use":
            self._layer(a["name"]); self.layer = a["name"]
        elif t == "revert":
            h = self.history.get(a["name"])
            if h: self.frame.layers[a["name"]] = h.pop()
        elif t == "remove":
            if a["name"] in self.frame.layers:
                self.frame.layers[a["name"]] = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
        elif t == "brush":
            self.brush = Brush(a["tool"], a["color"], a["size"], a["opacity"])
        elif t == "line":
            self._stroke(smooth(a["pts"], a.get("closed", False)), a.get("taper", True))
        elif t == "ellipse":
            self._stroke(ellipse_pts(a["cx"], a["cy"], a["rx"], a["ry"], a.get("rot", 0)), False)
        elif t == "fill":
            self._fill([tuple(q) for q in a["pts"]], a["color"], a.get("opacity", 1))   # مثل fill.lasso: النقاط كما هي
        elif t == "fill_ellipse":
            self._fill(ellipse_pts(a["cx"], a["cy"], a["rx"], a["ry"], a.get("rot", 0)), a["color"], a.get("opacity", 1))
        elif t == "frame_new":
            # إطار جديد يبدأ بنسخة من الإطار الحالي (مثل onion/duplicate بالتطبيق)
            prev = self.frame
            nf = Frame(list(prev.order), {k: v.copy() for k, v in prev.layers.items()})
            self.frames.append(nf); self.cur = len(self.frames) - 1
        elif t == "frame_go":
            i = a["index"]
            while i >= len(self.frames): self.frames.append(Frame())
            self.cur = i

    def compose(self, idx: int | None = None) -> Image.Image:
        f = self.frames[self.cur if idx is None else idx]
        out = Image.new("RGBA", (SIZE, SIZE), PAPER)
        for name in f.order:
            out.alpha_composite(f.layers[name])
        return out.convert("RGB").resize((OUT, OUT), Image.LANCZOS)


def render(actions: list[dict[str, Any]], max_steps: int = 48) -> dict[str, Any]:
    """ينفذ الأوامر ويرجع: الصورة النهائية، لقطات التقدم، صور الإطارات، والطبقات."""
    r = Renderer()
    drawing = [i for i, a in enumerate(actions) if a["t"] in ("line", "ellipse", "fill", "fill_ellipse")]
    every = max(1, math.ceil(len(drawing) / max_steps))
    steps = []
    for i, a in enumerate(actions):
        r.apply(a)
        if i in drawing and (drawing.index(i) % every == 0 or i == drawing[-1]):
            steps.append(r.compose().resize((OUT // 2, OUT // 2)))
    frames = [r.compose(k) for k in range(len(r.frames))]
    return {"image": frames[0] if len(frames) > 1 else r.compose(), "steps": steps, "frames": frames,
            "layers": list(r.frames[0].order)}


def save(result: dict[str, Any], base: str) -> dict[str, str]:
    """يحفظ base.png وbase-steps.gif و(إذا بيه إطارات) base-anim.gif. يرجع المسارات."""
    out = {"png": base + ".png"}
    result["image"].save(out["png"], optimize=True)
    st = result["steps"]
    if len(st) > 1:
        out["steps"] = base + "-steps.gif"
        st[0].save(out["steps"], save_all=True, append_images=st[1:] + [st[-1]] * 6, duration=140, loop=0, optimize=True)
    fr = result["frames"]
    if len(fr) > 1:
        out["anim"] = base + "-anim.gif"
        small = [f.resize((OUT * 2 // 3, OUT * 2 // 3)) for f in fr]
        small[0].save(out["anim"], save_all=True, append_images=small[1:], duration=160, loop=0, optimize=True)
    return out
