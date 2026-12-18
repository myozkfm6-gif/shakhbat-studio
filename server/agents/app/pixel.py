"""محرك البكسل بالسيرفر — صيغة «shakhbat.pixel.v1» (نفس صيغة محرك التطبيق com.shakhbat.pixel).

كل خلية بكسل حقيقي: (x, y) ولون من لوحة الألوان (أو شفاف). ماكو تنعيم ولا صورة ملصوقة تحت شبكة.
المستند: عرض×طول، لوحة ألوان، طبقات (اسم، ظاهرة، مقفولة)، وإطارات (مدة بالملي ثانية، وخلايا لكل طبقة).
الخلايا تنحفظ كصفوف نصية: كل حرف فهرس باللوحة («.» = شفاف)، حتى تنقرا وتنعدل وتنقل بسهولة.

خوارزميات مأخوذة (بإعادة كتابة بايثون) من PerfectPixel Studio — رخصة MIT، © 2026 PerfectPixel contributors:
  BuildSharedPalette (median-cut ودمج الألوان المتقاربة بمسافة إدراكية)، ApplyPalette، DetectPixelScale،
  Pixelize (اللون الغالب بكل خلية)، تثبيت مركز الشخصية بين الإطارات، وفحص انحراف الألوان والحركة بين الإطارات.
الباقي (الرسم بالأشكال على الشبكة، الحد الخارجي، تنظيف البكسلات، المفتش، الفيديو) مكتوب لشخبط.
"""
from __future__ import annotations

import io
import math
import subprocess
import tempfile
from collections import Counter, deque
from pathlib import Path
from typing import Any

FORMAT = "shakhbat.pixel.v1"
CHARS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"   # 62 لون حد أقصى
EMPTY = "."
SIZES = [16, 24, 32, 48, 64, 128, 256, 512]
MAX_SIDE = 512
LAYERS = ["background", "color", "shade", "outline", "line", "detail"]   # ترتيب الرسم: الخلفية أول، الخط والتفاصيل فوق


# ───────────────────────── الألوان ─────────────────────────

def hex_rgb(h: str) -> tuple[int, int, int]:
    h = str(h).strip().lstrip("#")
    if len(h) == 3:
        h = "".join(c * 2 for c in h)
    if len(h) == 8:
        h = h[2:]
    try:
        return int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16)
    except (ValueError, IndexError):
        return 26, 26, 26


def rgb_hex(c: tuple[int, int, int]) -> str:
    return "#%02X%02X%02X" % tuple(max(0, min(255, int(v))) for v in c[:3])


def dist2(a, b) -> int:
    """مسافة إدراكية (وزن الأخضر أعلى) — نفس PerfectPixel colorDist2."""
    dr, dg, db = a[0] - b[0], a[1] - b[1], a[2] - b[2]
    return 2 * dr * dr + 4 * dg * dg + 3 * db * db


def darker(c, k=0.55):
    return tuple(int(v * k) for v in c[:3])


def lighter(c, k=0.35):
    return tuple(int(v + (255 - v) * k) for v in c[:3])


def lum(c) -> float:
    return 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]


# ───────────────────────── المستند ─────────────────────────

class Grid:
    """طبقة بإطار واحد: مصفوفة فهارس (-1 شفاف)."""
    __slots__ = ("w", "h", "c")

    def __init__(self, w: int, h: int, cells: list[int] | None = None):
        self.w, self.h = w, h
        self.c = cells if cells is not None else [-1] * (w * h)

    def get(self, x, y):
        return self.c[y * self.w + x] if 0 <= x < self.w and 0 <= y < self.h else -1

    def set(self, x, y, v):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.c[y * self.w + x] = v

    def copy(self):
        return Grid(self.w, self.h, list(self.c))

    def count(self):
        return sum(1 for v in self.c if v >= 0)

    def rows(self) -> list[str]:
        out = []
        for y in range(self.h):
            r = self.c[y * self.w:(y + 1) * self.w]
            out.append("".join(EMPTY if v < 0 else CHARS[v] for v in r))
        return out

    @staticmethod
    def from_rows(w, h, rows: list[str]) -> "Grid":
        g = Grid(w, h)
        for y, r in enumerate(rows[:h]):
            for x, ch in enumerate(str(r)[:w]):
                i = CHARS.find(ch)
                if i >= 0:
                    g.c[y * w + x] = i
        return g


class PixelDoc:
    def __init__(self, w: int, h: int, palette: list[str] | None = None, name: str = "بكسل"):
        w, h = max(4, min(MAX_SIDE, int(w))), max(4, min(MAX_SIDE, int(h)))
        self.w, self.h, self.name = w, h, name
        self.palette: list[tuple[int, int, int]] = [hex_rgb(p) for p in (palette or ["#1A1A1A", "#FFFFFF"])][:len(CHARS)]
        self.locked_colors: set[int] = set()
        self.layers: list[dict] = []
        self.frames: list[dict] = []   # {"ms": 100, "cels": {layer: Grid}}
        self.fps = 8
        self.loop = True

    # الطبقات والإطارات
    def layer(self, name: str) -> str:
        if not any(l["name"] == name for l in self.layers):
            self.layers.append({"name": name, "visible": True, "locked": False})
            self.layers.sort(key=lambda l: LAYERS.index(l["name"]) if l["name"] in LAYERS else len(LAYERS))
        for f in self.frames:
            f["cels"].setdefault(name, Grid(self.w, self.h))
        return name

    def frame_new(self, copy_from: int | None = None, ms: int | None = None) -> int:
        cels = {l["name"]: (self.frames[copy_from]["cels"][l["name"]].copy() if copy_from is not None and self.frames else Grid(self.w, self.h))
                for l in self.layers}
        self.frames.append({"ms": int(ms or round(1000 / max(1, self.fps))), "cels": cels})
        return len(self.frames) - 1

    def cel(self, frame: int, layer: str) -> Grid:
        if not self.frames:
            self.frame_new()
        self.layer(layer)
        return self.frames[max(0, min(frame, len(self.frames) - 1))]["cels"][layer]

    def color_index(self, color) -> int:
        """يرجع فهرس اللون؛ يضيفه للوحة إذا جديد (أو أقرب لون إذا اللوحة مليانة)."""
        c = hex_rgb(color) if isinstance(color, str) else tuple(color[:3])
        for i, p in enumerate(self.palette):
            if p == c:
                return i
        if len(self.palette) < len(CHARS):
            self.palette.append(c)
            return len(self.palette) - 1
        return min(range(len(self.palette)), key=lambda i: dist2(self.palette[i], c))

    def flat(self, frame: int, onion: bool = False) -> list[tuple[int, int, int, int]]:
        """تركيب الطبقات الظاهرة (من تحت لفوق) → RGBA لكل خلية."""
        out = [(0, 0, 0, 0)] * (self.w * self.h)
        for l in self.layers:
            if not l["visible"]:
                continue
            g = self.frames[frame]["cels"][l["name"]]
            for i, v in enumerate(g.c):
                if v >= 0:
                    out[i] = (*self.palette[v], 255)
        return out

    # التسلسل
    def to_json(self) -> dict:
        return {"format": FORMAT, "name": self.name, "w": self.w, "h": self.h, "fps": self.fps, "loop": self.loop,
                "palette": [rgb_hex(p) for p in self.palette], "locked": sorted(self.locked_colors),
                "layers": [dict(l) for l in self.layers],
                "frames": [{"ms": f["ms"], "cels": {k: g.rows() for k, g in f["cels"].items() if g.count()}} for f in self.frames]}

    @staticmethod
    def from_json(d: dict) -> "PixelDoc":
        doc = PixelDoc(d.get("w", 32), d.get("h", 32), d.get("palette"), d.get("name", "بكسل"))
        doc.fps = int(d.get("fps", 8)); doc.loop = bool(d.get("loop", True))
        doc.locked_colors = set(int(i) for i in d.get("locked", []))
        for l in d.get("layers", []):
            doc.layers.append({"name": l["name"], "visible": l.get("visible", True), "locked": l.get("locked", False)})
        for f in d.get("frames", []):
            cels = {l["name"]: Grid.from_rows(doc.w, doc.h, f.get("cels", {}).get(l["name"], [])) for l in doc.layers}
            doc.frames.append({"ms": int(f.get("ms", 125)), "cels": cels})
        return doc


# ───────────────────────── أدوات الرسم على الخلايا ─────────────────────────

def line_cells(x0, y0, x1, y1) -> list[tuple[int, int]]:
    """Bresenham: خط بكسل حقيقي بدون تنعيم."""
    x0, y0, x1, y1 = int(round(x0)), int(round(y0)), int(round(x1)), int(round(y1))
    dx, dy = abs(x1 - x0), -abs(y1 - y0)
    sx, sy = (1 if x0 < x1 else -1), (1 if y0 < y1 else -1)
    err, out = dx + dy, []
    while True:
        out.append((x0, y0))
        if x0 == x1 and y0 == y1:
            return out
        e2 = 2 * err
        if e2 >= dy:
            err += dy; x0 += sx
        if e2 <= dx:
            err += dx; y0 += sy


def ellipse_cells(cx, cy, rx, ry, fill=True) -> list[tuple[int, int]]:
    """دائرة/بيضوي على الشبكة: الخلية داخل إذا مركزها داخل الشكل."""
    rx, ry = max(0.5, float(rx)), max(0.5, float(ry))
    out = []
    for y in range(int(math.floor(cy - ry)) - 1, int(math.ceil(cy + ry)) + 2):
        for x in range(int(math.floor(cx - rx)) - 1, int(math.ceil(cx + rx)) + 2):
            v = ((x + 0.5 - cx) / rx) ** 2 + ((y + 0.5 - cy) / ry) ** 2
            if v <= 1.0:
                out.append((x, y))
    if fill:
        return out
    s = set(out)
    return [(x, y) for x, y in out if any((x + dx, y + dy) not in s for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))]


def poly_cells(pts) -> list[tuple[int, int]]:
    """تعبئة مضلع (scanline بمراكز الخلايا)."""
    pts = [(float(p[0]), float(p[1])) for p in pts]
    if len(pts) < 3:
        return []
    ys = [p[1] for p in pts]
    out = []
    for y in range(int(math.floor(min(ys))), int(math.ceil(max(ys))) + 1):
        yc = y + 0.5
        xs = []
        for i in range(len(pts)):
            (x1, y1), (x2, y2) = pts[i], pts[(i + 1) % len(pts)]
            if (y1 <= yc < y2) or (y2 <= yc < y1):
                xs.append(x1 + (yc - y1) * (x2 - x1) / (y2 - y1))
        xs.sort()
        for a, b in zip(xs[0::2], xs[1::2]):
            for x in range(int(math.ceil(a - 0.5)), int(math.floor(b - 0.5)) + 1):
                out.append((x, y))
    return out


def rect_cells(x, y, w, h, fill=True):
    x, y, w, h = int(round(x)), int(round(y)), max(1, int(round(w))), max(1, int(round(h)))
    return [(i, j) for j in range(y, y + h) for i in range(x, x + w)
            if fill or i in (x, x + w - 1) or j in (y, y + h - 1)]


def flood(g: Grid, x, y, value, connect8=False) -> int:
    x, y = int(x), int(y)
    if not (0 <= x < g.w and 0 <= y < g.h):
        return 0
    target = g.get(x, y)
    if target == value:
        return 0
    q, n = deque([(x, y)]), 0
    nb = [(1, 0), (-1, 0), (0, 1), (0, -1)] + ([(1, 1), (-1, -1), (1, -1), (-1, 1)] if connect8 else [])
    while q:
        cx, cy = q.popleft()
        if g.get(cx, cy) != target or not (0 <= cx < g.w and 0 <= cy < g.h):
            continue
        g.set(cx, cy, value); n += 1
        for dx, dy in nb:
            q.append((cx + dx, cy + dy))
    return n


def thick(cells, w: int):
    if w <= 1:
        return cells
    r = (w - 1) / 2
    out = set()
    for x, y in cells:
        for dy in range(-int(math.ceil(r)), int(math.ceil(r)) + 1):
            for dx in range(-int(math.ceil(r)), int(math.ceil(r)) + 1):
                if dx * dx + dy * dy <= r * r + 0.25:
                    out.add((x + dx, y + dy))
    return list(out)


# ───────────────────────── تنفيذ أوامر البكسل ─────────────────────────

OPS = ["px", "line", "rect", "ellipse", "poly", "fill", "rows", "erase", "mirror", "shift", "frame_new", "frame_go", "layer", "outline", "clear"]


def apply_ops(doc: PixelDoc, ops: list[dict], frame: int = 0, mirror_x: bool = False) -> dict:
    """ينفذ أوامر الوكيل/المستخدم خلية بخلية. يرجع إحصاء + الأوامر المرفوضة بسببها (ما ننفذ شي ما نعرفه)."""
    if not doc.frames:
        doc.frame_new()
    layer, rejected, done = "color", [], 0
    for i, op in enumerate(ops or []):
        if not isinstance(op, dict):
            rejected.append({"i": i, "why": "مو كائن"}); continue
        t = op.get("t") or op.get("op")
        try:
            if t == "layer":
                layer = doc.layer(str(op.get("name", "color"))[:24]); done += 1; continue
            if t == "frame_new":
                frame = doc.frame_new(frame if op.get("copy", True) else None, op.get("ms")); done += 1; continue
            if t == "frame_go":
                frame = max(0, min(len(doc.frames) - 1, int(op.get("i", 0)))); done += 1; continue
            lay = doc.layer(str(op.get("layer", layer))[:24])
            if any(l["name"] == lay and l["locked"] for l in doc.layers):
                rejected.append({"i": i, "why": f"الطبقة {lay} مقفولة"}); continue
            g = doc.cel(frame, lay)
            ci = doc.color_index(op["c"]) if "c" in op else (doc.color_index(op["color"]) if "color" in op else 0)
            cells: list[tuple[int, int]] = []
            if t == "px":
                pts = op.get("pts") or [[op.get("x", 0), op.get("y", 0)]]
                cells = [(int(p[0]), int(p[1])) for p in pts]
            elif t == "line":
                pts = op.get("pts") or [[op["x0"], op["y0"]], [op["x1"], op["y1"]]]
                for a, b in zip(pts, pts[1:]):
                    cells += line_cells(a[0], a[1], b[0], b[1])
                cells = thick(cells, int(op.get("w", 1)))
            elif t == "rect":
                cells = rect_cells(op["x"], op["y"], op["w"], op["h"], op.get("fill", True))
            elif t == "ellipse":
                cells = ellipse_cells(op["cx"], op["cy"], op["rx"], op.get("ry", op["rx"]), op.get("fill", True))
            elif t == "poly":
                cells = poly_cells(op["pts"])
            elif t == "fill":
                flood(g, op["x"], op["y"], ci); done += 1; continue
            elif t == "erase":
                if "pts" in op:
                    for p in op["pts"]:
                        g.set(int(p[0]), int(p[1]), -1)
                else:
                    for x, y in rect_cells(op.get("x", 0), op.get("y", 0), op.get("w", 1), op.get("h", 1)):
                        g.set(x, y, -1)
                done += 1; continue
            elif t == "clear":
                g.c = [-1] * (doc.w * doc.h); done += 1; continue
            elif t == "rows":
                # صفوف نصية بلوحة محلية {"k": {"a":"#hex"}, "x":0,"y":0,"rows":[...]}
                key = {str(k)[:1]: doc.color_index(v) for k, v in (op.get("k") or {}).items()}
                ox, oy = int(op.get("x", 0)), int(op.get("y", 0))
                for j, r in enumerate(op.get("rows", [])[:doc.h]):
                    for i2, ch in enumerate(str(r)[:doc.w]):
                        if ch in key:
                            g.set(ox + i2, oy + j, key[ch])
                done += 1; continue
            elif t == "mirror":
                axis = op.get("axis", "x")
                src = g.copy()
                for y in range(doc.h):
                    for x in range(doc.w):
                        if axis == "x" and x < doc.w // 2 and src.get(x, y) >= 0:
                            g.set(doc.w - 1 - x, y, src.get(x, y))
                        elif axis == "y" and y < doc.h // 2 and src.get(x, y) >= 0:
                            g.set(x, doc.h - 1 - y, src.get(x, y))
                done += 1; continue
            elif t == "shift":
                dx, dy = int(op.get("dx", 0)), int(op.get("dy", 0))
                src = g.copy(); g.c = [-1] * (doc.w * doc.h)
                for y in range(doc.h):
                    for x in range(doc.w):
                        v = src.get(x, y)
                        if v >= 0:
                            g.set(x + dx, y + dy, v)
                done += 1; continue
            elif t == "outline":
                outline_layer(doc, frame, op.get("color", "#1A1A1A"), op.get("from"), op.get("into", "line"), op.get("selective", False))
                done += 1; continue
            else:
                rejected.append({"i": i, "why": f"أمر مو معروف: {t}"}); continue
            for x, y in cells:
                g.set(x, y, ci)
                if mirror_x or op.get("mirror"):
                    g.set(doc.w - 1 - x, y, ci)
            done += 1
        except (KeyError, TypeError, ValueError) as e:
            rejected.append({"i": i, "why": f"{t}: {type(e).__name__} {str(e)[:60]}"})
    return {"done": done, "rejected": rejected, "frame": frame}


# ───────────────────────── المعالجة الذكية ─────────────────────────

def silhouette(doc: PixelDoc, frame: int, layers: list[str] | None = None) -> set[tuple[int, int]]:
    out = set()
    for l in doc.layers:
        if layers and l["name"] not in layers:
            continue
        if not layers and l["name"] == "background":
            continue
        g = doc.frames[frame]["cels"][l["name"]]
        for i, v in enumerate(g.c):
            if v >= 0:
                out.add((i % doc.w, i // doc.w))
    return out


def outline_layer(doc: PixelDoc, frame: int, color="#1A1A1A", src_layers=None, into="line", selective=False) -> int:
    """حد خارجي بكسل واحد حول الشكل (4-اتصال، بدون زوايا زايدة). selective: لون الحد أغمق من لون الجار بدل أسود دايماً."""
    sil = silhouette(doc, frame, src_layers or [l["name"] for l in doc.layers if l["name"] not in ("background", "line", "outline")])
    if not sil:
        return 0
    g = doc.cel(frame, doc.layer(into))
    base = hex_rgb(color)
    flat = doc.flat(frame)
    n = 0
    for x, y in list(sil):
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nx, ny = x + dx, y + dy
            if (nx, ny) in sil or not (0 <= nx < doc.w and 0 <= ny < doc.h) or g.get(nx, ny) >= 0:
                continue
            c = base
            if selective:   # حد ملوّن غامق (أسلوب selout): درجة غامقة كلش من لون الجزء، والفاتح كلش ياخذ الأسود
                src = flat[y * doc.w + x]
                c = darker(src, 0.3) if 70 < lum(src) < 200 else base
            g.set(nx, ny, doc.color_index(c)); n += 1
    return n


def inner_lines(doc: PixelDoc, frame: int, color="#1A1A1A", layer="color") -> int:
    """خط داخلي بين جزأين لونهم مختلف كلش (مثل الأذن والوجه)، بنفس طبقة الخط."""
    g = doc.cel(frame, layer); ln = doc.cel(frame, doc.layer("line"))
    n = 0
    for y in range(doc.h):
        for x in range(doc.w):
            a = g.get(x, y)
            if a < 0:
                continue
            for dx, dy in ((1, 0), (0, 1)):
                b = g.get(x + dx, y + dy)
                if b >= 0 and b != a and dist2(doc.palette[a], doc.palette[b]) > 30000:
                    # الخط على الخلية الأفتح حتى الشكل الغامق يبقى
                    tx, ty = (x, y) if lum(doc.palette[a]) > lum(doc.palette[b]) else (x + dx, y + dy)
                    if ln.get(tx, ty) < 0:
                        ln.set(tx, ty, doc.color_index(darker(doc.palette[g.get(tx, ty)], 0.45))); n += 1
    return n


def shade(doc: PixelDoc, frame: int, light=(-1, -1), layer="color") -> int:
    """ظل بسيط: الخلايا البعيدة عن الضوء على حافة كل كتلة لونية تاخذ درجة أغمق (طبقة shade)."""
    g = doc.cel(frame, layer); sh = doc.cel(frame, doc.layer("shade"))
    lx, ly = light
    n = 0
    for y in range(doc.h):
        for x in range(doc.w):
            v = g.get(x, y)
            if v < 0 or lum(doc.palette[v]) < 50:
                continue
            nx, ny = x - lx, y - ly    # الجار باتجاه عكس الضوء
            if g.get(nx, ny) != v and g.get(nx - lx, ny - ly) != v or g.get(x - lx * 1, y) != v and g.get(x, y - ly) == v and g.get(x - lx, y - ly) != v:
                sh.set(x, y, doc.color_index(darker(doc.palette[v], 0.78))); n += 1
    return n


def cleanup(doc: PixelDoc, frame: int, layers=None) -> dict:
    """تنظيف: يشيل البكسلات اليتيمة (خلية لحالها بلون مختلف عن كل جيرانها) ويشيل زوايا L بخطوط البكسل الواحد (pixel-perfect)."""
    orphans = jaggies = 0
    for l in doc.layers:
        if layers and l["name"] not in layers:
            continue
        g = doc.frames[frame]["cels"][l["name"]]
        src = g.copy()
        for y in range(doc.h):
            for x in range(doc.w):
                v = src.get(x, y)
                if v < 0:
                    continue
                n4 = [src.get(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))]
                n8 = n4 + [src.get(x + dx, y + dy) for dx, dy in ((1, 1), (-1, -1), (1, -1), (-1, 1))]
                if all(n != v for n in n8) and l["name"] != "detail":
                    # يتيمة: تاخذ اللون الأكثر حولها أو تنشال
                    c = Counter(n for n in n4 if n >= 0).most_common(1)
                    g.set(x, y, c[0][0] if c and c[0][1] >= 3 else (-1 if l["name"] in ("line", "outline") else v))
                    if g.get(x, y) != v:
                        orphans += 1
        if l["name"] in ("line", "outline"):
            # pixel-perfect: خلية بالخط عدها جارين متعامدين (L) والجارين متصلين قطرياً → زايدة
            for y in range(doc.h):
                for x in range(doc.w):
                    if g.get(x, y) < 0:
                        continue
                    for (ax, ay), (bx, by) in (((1, 0), (0, 1)), ((-1, 0), (0, 1)), ((1, 0), (0, -1)), ((-1, 0), (0, -1))):
                        if g.get(x + ax, y + ay) >= 0 and g.get(x + bx, y + by) >= 0 and g.get(x + ax + bx, y + ay + by) < 0:
                            others = sum(1 for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)) if g.get(x + dx, y + dy) >= 0)
                            if others == 2:
                                g.set(x, y, -1); jaggies += 1
                                break
    return {"orphans": orphans, "jaggies": jaggies}


# ───────────────────────── PerfectPixel (MIT) — البكسلة ─────────────────────────

def shared_palette(pixels: list[tuple[int, int, int]], max_colors: int = 16) -> list[tuple[int, int, int]]:
    """median-cut على ألوان كل الإطارات سوية + دمج الألوان المتقاربة (≈8 لكل قناة) — BuildSharedPalette."""
    if not pixels:
        return [(26, 26, 26), (255, 255, 255)]
    step = max(1, len(pixels) // 65536)
    buckets = [pixels[::step]]
    while len(buckets) < max_colors:
        best, rng, ch = -1, 0, 0
        for bi, b in enumerate(buckets):
            if len(b) < 2:
                continue
            for k in range(3):
                vals = [c[k] for c in b]
                r = max(vals) - min(vals)
                if r > rng:
                    best, rng, ch = bi, r, k
        if best < 0 or rng == 0:
            break
        b = sorted(buckets[best], key=lambda c: c[ch])
        mid = len(b) // 2
        buckets[best] = b[:mid]; buckets.append(b[mid:])
    entries = []
    for b in buckets:
        if b:
            n = len(b)
            entries.append([tuple(sum(c[k] for c in b) // n for k in range(3)), n])
    entries.sort(key=lambda e: -e[1])
    merged: list[list] = []
    for c, n in entries:
        for m in merged:
            if dist2(c, m[0]) < 600:
                tot = m[1] + n
                m[0] = tuple((m[0][k] * m[1] + c[k] * n) // tot for k in range(3)); m[1] = tot
                break
        else:
            merged.append([c, n])
    return [tuple(m[0]) for m in merged]


def cluster_colors(colors: list[tuple[int, int, int]], max_colors: int = 16, thr: int = 2500) -> list[tuple[int, int, int]]:
    """تجميع جشع للألوان المتقاربة (للمراجع الي ألوانها قليلة وواضحة، مثل رسم بكسل جاهز):
    الأكثر تكرار أول، وكل لون قريب (مسافة إدراكية < thr) ينضم لمجموعته. ما يخلط الأسود بالأبيض مثل median-cut لما الأبيض هو الأغلب."""
    groups: list[list] = []
    for c, n in Counter(colors).most_common():
        for g in groups:
            if dist2(c, g[0]) < thr:
                g[1] = [g[1][k] + c[k] * n for k in range(3)]; g[2] += n
                break
        else:
            groups.append([c, [c[k] * n for k in range(3)], n])
    groups.sort(key=lambda g: -g[2])
    return [tuple(v // g[2] for v in g[1]) for g in groups[:max_colors]]


def detect_scale(img) -> int:
    """حجم بلوك البكسل الحقيقي بصورة «بكسل مزيف» (أكثر طول تكرار موزون) — DetectPixelScale."""
    w, h = img.size
    if w < 32 or h < 32:
        return 1
    px = img.load()
    mx = min(32, min(w, h) // 8)
    hist = [0] * (mx + 1)

    def near(a, b):
        return all(abs(a[k] - b[k]) <= 12 for k in range(3)) and (a[3] > 32) == (b[3] > 32)
    for y in range(0, h, max(1, h // 64)):
        run, prev = 1, px[0, y]
        for x in range(1, w):
            c = px[x, y]
            if near(c, prev):
                run += 1
            else:
                if 2 <= run <= mx:
                    hist[run] += 1
                run = 1
            prev = c
    best, bc = 1, 0
    for s in range(2, mx + 1):
        if hist[s] * s > bc:
            best, bc = s, hist[s] * s
    return best


def remove_background(img, tol: int = 40):
    """يشيل الخلفية: لون الحواف الغالب، بتعبئة من الحواف فقط (ما يمس الشكل) — مبسطة من RemoveBackground."""
    from PIL import Image
    img = img.convert("RGBA")
    w, h = img.size
    px = img.load()
    edge = [px[x, 0] for x in range(w)] + [px[x, h - 1] for x in range(w)] + [px[0, y] for y in range(h)] + [px[w - 1, y] for y in range(h)]
    key = Counter((c[0] // 16, c[1] // 16, c[2] // 16) for c in edge if c[3] > 32).most_common(1)
    if not key:
        return img
    kc = tuple(v * 16 + 8 for v in key[0][0])
    seen = bytearray(w * h)
    q = deque((x, y) for x in range(w) for y in (0, h - 1))
    q.extend((x, y) for y in range(h) for x in (0, w - 1))
    t2 = tol * tol * 3
    while q:
        x, y = q.popleft()
        if not (0 <= x < w and 0 <= y < h) or seen[y * w + x]:
            continue
        seen[y * w + x] = 1
        c = px[x, y]
        if c[3] > 32 and sum((c[k] - kc[k]) ** 2 for k in range(3)) > t2:
            continue
        px[x, y] = (0, 0, 0, 0)
        q.extend(((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)))
    return img


def bbox_alpha(img):
    return img.getchannel("A").point(lambda a: 255 if a > 32 else 0).getbbox()


def image_to_doc(images: list, size: int = 32, colors: int = 12, bg: bool = True, outline: bool = True,
                 name: str = "من مرجع", anchor: bool = True, ms: int = 125) -> PixelDoc:
    """صورة أو إطارات فيديو → مستند بكسل: إزالة خلفية، لوحة مشتركة لكل الإطارات، تثبيت المركز (القدم بنفس النقطة)،
    وتحويل كل بلوك للون الغالب بخلية. النتيجة خلايا حقيقية بطبقات تنعدل."""
    from PIL import Image
    frames = [remove_background(im) if bg else im.convert("RGBA") for im in images]
    # إطار موحد لكل الإطارات حتى الشخصية ما ترجف (تثبيت مركز القاعدة — فكرة anchor بـPerfectPixel)
    boxes = [bbox_alpha(f) for f in frames]
    boxes = [b for b in boxes if b] or [(0, 0, frames[0].size[0], frames[0].size[1])]
    if anchor:   # بمكانه (sprite): كل إطار بنفس القاعدة
        bw = max(b[2] - b[0] for b in boxes); bh = max(b[3] - b[1] for b in boxes)
    else:        # يتحرك بالمشهد: صندوق يجمع كل الإطارات، والمكان يبقى مثل الفيديو
        ub = (min(b[0] for b in boxes), min(b[1] for b in boxes), max(b[2] for b in boxes), max(b[3] for b in boxes))
        bw, bh = ub[2] - ub[0], ub[3] - ub[1]
    side = max(bw, bh)
    margin = 1 + (1 if outline else 0)
    inner = size - 2 * margin
    sc = inner / side
    doc = PixelDoc(size, size, [], name)
    doc.fps = max(1, round(1000 / ms))
    doc.layer("color")
    samples: list[tuple[int, int, int]] = []
    smalls = []
    for f, b in zip(frames, [bbox_alpha(f) or (0, 0, *f.size) for f in frames]):
        canvas = Image.new("RGBA", (side, side), (0, 0, 0, 0))
        if anchor:
            cx, foot = (b[0] + b[2]) / 2, b[3]
            canvas.paste(f, (int(side / 2 - cx), int(side - foot)))
        else:
            canvas.paste(f, (int((side - bw) / 2 - ub[0]), int(side - ub[3])))
        # تصغير بأغلب لون (مو متوسط): نصغر لحجم مضاعف ثم نختار الغالب بكل خلية
        k = 4
        mid = canvas.resize((inner * k, inner * k), Image.NEAREST)
        smalls.append(mid)
        mp = mid.load()
        for y in range(0, inner * k, 2):
            for x in range(0, inner * k, 2):
                c = mp[x, y]
                if c[3] > 128:
                    samples.append(c[:3])
    pal = shared_palette(samples, colors)
    doc.palette = list(pal)
    for fi, mid in enumerate(smalls):
        if fi > 0:
            doc.frame_new(ms=ms)
        elif not doc.frames:
            doc.frame_new(ms=ms)
        doc.frames[fi]["ms"] = ms
        g = doc.cel(fi, "color")
        mp = mid.load()
        k = 4
        cache: dict = {}
        for y in range(inner):
            for x in range(inner):
                cnt = Counter(); op = 0
                for dy in range(k):
                    for dx in range(k):
                        c = mp[x * k + dx, y * k + dy]
                        if c[3] > 128:
                            op += 1
                            cc = c[:3]
                            if cc not in cache:
                                cache[cc] = min(range(len(pal)), key=lambda i: dist2(pal[i], cc))
                            cnt[cache[cc]] += 1
                if op * 2 >= k * k and cnt:
                    g.set(x + margin, y + margin, cnt.most_common(1)[0][0])
        cleanup(doc, fi, ["color"])
        if outline:
            outline_layer(doc, fi, "#1A1A1A", ["color"])
    return doc


# ───────────────────────── مرجع هو أصلاً رسم بكسل/موزاييك ─────────────────────────

def detect_grid(img, lo: int = 5, hi: int = 80):
    """يكتشف حجم الخلية وبدايتها بصورة بكسل مكبّرة أو مصورة (ورق مربعات، موزاييك): تكرار تغيّر الألوان على المحورين
    (autocorrelation للحواف). يرجع (px, ox, py, oy) أو None إذا الصورة مو شبكة."""
    import numpy as np
    a = np.asarray(img.convert("L"), dtype=np.float32)
    res = []
    for axis in (1, 0):
        g = np.abs(np.diff(a, axis=axis)).mean(axis=1 - axis)      # قوة الحافة لكل عمود/صف
        g = g - g.mean()
        n = len(g)
        if n < hi * 3:
            hi2 = max(lo + 1, n // 3)
        else:
            hi2 = hi
        ac = np.array([float((g[:n - k] * g[k:]).mean()) if k < n else 0 for k in range(hi2 + 1)])
        ks = range(lo, hi2)
        if not len(ks):
            return None
        k = max(ks, key=lambda k: ac[k])
        # نفضّل أصغر دورة إذا مضاعفاتها قوية (حتى ما ناخذ 2×الخلية)
        for d in range(2, 5):
            if k // d >= lo and ac[k // d] > 0.6 * ac[k]:
                k = k // d
        if ac[k] <= 0.15 * ac[0]:
            return None
        # الدورة الحقيقية ممكن كسرية (21.6 بكسل): ندوّر أفضل دورة وبداية تخلي الحواف على خطوط الشبكة لكل الطول
        gp = np.maximum(g, 0)
        best = (-1.0, float(k), 0.0)
        for p10 in range(int((k - 1) * 20), int((k + 1) * 20) + 1):
            p = p10 / 20.0
            m = int(n / p)
            if m < 3:
                continue
            idx0 = np.arange(m) * p
            for o in np.arange(0, p, 0.5):
                idx = (idx0 + o).astype(int)
                idx = idx[idx < n]
                sc = float(gp[idx].sum()) / len(idx)
                if sc > best[0]:
                    best = (sc, p, float(o))
        res += [best[1], best[2] + 1]
    return tuple(res)


def grid_to_doc(img, colors: int = 12, name: str = "من مرجع بكسل", bg_tol: int = 60):
    """يقرا لون وسط كل خلية (الوسيط لنص الخلية الداخلي حتى خطوط الشبكة ما تأثر)، يوحّد الألوان، ويشيل الخلفية
    المتصلة بالحواف. النتيجة نفس الرسمة خلية بخلية."""
    import numpy as np
    det = detect_grid(img)
    if not det:
        return None
    px, ox, py, oy = det
    a = np.asarray(img.convert("RGB"), dtype=np.int16)
    H, W = a.shape[:2]
    cols = int((W - ox) // px); rows = int((H - oy) // py)
    if cols < 4 or rows < 4 or cols > MAX_SIDE or rows > MAX_SIDE:
        return None
    cells = []
    for j in range(rows):
        row = []
        for i in range(cols):
            x0, y0 = ox + i * px, oy + j * py
            cx0, cx1 = int(x0 + px * 0.3), int(x0 + px * 0.7)
            cy0, cy1 = int(y0 + py * 0.3), int(y0 + py * 0.7)
            blk = a[cy0:max(cy0 + 1, cy1), cx0:max(cx0 + 1, cx1)].reshape(-1, 3)
            row.append(tuple(int(v) for v in np.median(blk, axis=0)))
        cells.append(row)
    pal = cluster_colors([c for r in cells for c in r], colors)
    doc = PixelDoc(cols, rows, [], name)
    doc.palette = list(pal)
    doc.layer("color"); doc.frame_new()
    g = doc.cel(0, "color")
    for j in range(rows):
        for i in range(cols):
            g.set(i, j, min(range(len(pal)), key=lambda k: dist2(pal[k], cells[j][i])))
    # الخلفية: لون الحواف الغالب، نشيله بالتعبئة من الحواف بس (الأبيض داخل الحد الأسود يبقى)
    edge = Counter([g.get(i, 0) for i in range(cols)] + [g.get(i, rows - 1) for i in range(cols)] +
                   [g.get(0, j) for j in range(rows)] + [g.get(cols - 1, j) for j in range(rows)])
    bgi, cnt = edge.most_common(1)[0]
    if cnt >= (2 * (cols + rows)) * 0.5:
        for i in range(cols):
            for j in (0, rows - 1):
                if g.get(i, j) == bgi:
                    flood(g, i, j, -1)
        for j in range(rows):
            for i in (0, cols - 1):
                if g.get(i, j) == bgi:
                    flood(g, i, j, -1)
    # نقص الحواف الفارغة
    return trim(doc), {"cell_px": [round(px, 2), round(py, 2)], "grid": [cols, rows]}


def trim(doc: PixelDoc, pad: int = 1) -> PixelDoc:
    b = None
    for fi in range(len(doc.frames)):
        bb = _bbox(silhouette(doc, fi, [l["name"] for l in doc.layers]))
        if bb:
            b = bb if b is None else (min(b[0], bb[0]), min(b[1], bb[1]), max(b[2], bb[2]), max(b[3], bb[3]))
    if not b:
        return doc
    x0, y0 = max(0, b[0] - pad), max(0, b[1] - pad)
    x1, y1 = min(doc.w - 1, b[2] + pad), min(doc.h - 1, b[3] + pad)
    nd = PixelDoc(x1 - x0 + 1, y1 - y0 + 1, [rgb_hex(p) for p in doc.palette], doc.name)
    nd.fps, nd.loop = doc.fps, doc.loop
    for l in doc.layers:
        nd.layers.append(dict(l))
    for f in doc.frames:
        cels = {}
        for k, g in f["cels"].items():
            ng = Grid(nd.w, nd.h)
            for y in range(nd.h):
                for x in range(nd.w):
                    ng.set(x, y, g.get(x + x0, y + y0))
            cels[k] = ng
        nd.frames.append({"ms": f["ms"], "cels": cels})
    return nd


def reference_to_doc(img, size: int = 32, colors: int = 12):
    """مرجع: إذا هو أصلاً بكسل/موزاييك ناخذ خلاياه كما هي، وإلا نبكسله."""
    r = grid_to_doc(img, colors)
    if r:
        doc, meta = r
        meta["mode"] = "grid"
        return doc, meta
    return image_to_doc([img], size, colors), {"mode": "pixelize"}


# ───────────────────────── المفتش ─────────────────────────

def inspect(doc: PixelDoc, ref: PixelDoc | None = None) -> dict:
    """مفتش دقة البكسل: كل معيار من 0..1 ويا سبب، والنتيجة الكلية. ما نعتبر الرسم ناجح لأن المحرك خلص الأوامر."""
    issues, scores = [], {}
    f0 = 0
    sil = silhouette(doc, f0)
    area = doc.w * doc.h
    fill = len(sil) / area
    scores["الشكل"] = 1.0 if 0.12 <= fill <= 0.75 else max(0.0, 1 - abs(fill - 0.4) * 2)
    if fill < 0.08:
        issues.append({"k": "small", "why": f"الشكل صغير كلش ({fill:.0%} من اللوحة)"})
    if not sil:
        return {"score": 0.0, "scores": {"الشكل": 0.0}, "issues": [{"k": "empty", "why": "اللوحة فارغة"}], "ok": False}
    # الحد الخارجي: كم خلية على حافة الشكل خطها غامق
    flat = doc.flat(f0)
    edge = [(x, y) for x, y in sil if any((x + dx, y + dy) not in sil for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))]
    dark = sum(1 for x, y in edge if lum(flat[y * doc.w + x]) < 90)
    scores["الحدود"] = dark / max(1, len(edge))
    if scores["الحدود"] < 0.6:
        issues.append({"k": "outline", "why": f"الحد الخارجي ناقص ({scores['الحدود']:.0%} من الحافة غامقة)"})
    # الأيتام والضجيج
    orph = 0
    for x, y in sil:
        c = flat[y * doc.w + x]
        if all(flat[(y + dy) * doc.w + (x + dx)] != c for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (-1, -1), (1, -1), (-1, 1))
               if 0 <= x + dx < doc.w and 0 <= y + dy < doc.h):
            orph += 1
    scores["النظافة"] = max(0.0, 1 - orph / max(1, len(sil)) * 8)
    if orph > len(sil) * 0.03:
        issues.append({"k": "noise", "why": f"{orph} بكسل يتيم (ضجيج)"})
    # الألوان
    used = Counter(flat[y * doc.w + x][:3] for x, y in sil)
    nc = len(used)
    lim = 4 if doc.w <= 16 else 8 if doc.w <= 32 else 16 if doc.w <= 64 else 32
    scores["الألوان"] = 1.0 if 2 <= nc <= lim + 2 else max(0.0, 1 - (nc - lim) / (lim * 2)) if nc > lim else 0.5
    if nc > lim + 2:
        issues.append({"k": "colors", "why": f"{nc} لون لشبكة {doc.w}×{doc.h} (الأفضل ≤{lim})"})
    if nc < 2:
        issues.append({"k": "flat", "why": "لون واحد بس، ماكو تفاصيل"})
    # الأجزاء: كم كتلة منفصلة (الكثير = متكسر)
    seen, blobs = set(), 0
    for p in sil:
        if p in seen:
            continue
        blobs += 1
        q = deque([p])
        while q:
            a = q.popleft()
            if a in seen or a not in sil:
                continue
            seen.add(a)
            q.extend(((a[0] + 1, a[1]), (a[0] - 1, a[1]), (a[0], a[1] + 1), (a[0], a[1] - 1)))
    scores["الترابط"] = 1.0 if blobs <= 2 else max(0.0, 1 - (blobs - 2) / 6)
    if blobs > 3:
        issues.append({"k": "broken", "why": f"الشكل متكسر لـ{blobs} قطع منفصلة"})
    # الإطارات: انحراف الألوان والارتجاف (PerfectPixel: identity drift + anchor jitter)
    if len(doc.frames) > 1:
        hist0 = Counter(v for l in doc.layers for v in doc.frames[0]["cels"][l["name"]].c if v >= 0)
        drift, jit, still = 0.0, 0, 0
        b0 = _bbox(silhouette(doc, 0))
        prev = doc.flat(0)
        for fi in range(1, len(doc.frames)):
            h = Counter(v for l in doc.layers for v in doc.frames[fi]["cels"][l["name"]].c if v >= 0)
            tot = sum(h0 := hist0.values()) or 1
            drift = max(drift, sum(abs(hist0[k] - h[k]) for k in set(hist0) | set(h)) / (2 * max(tot, sum(h.values()) or 1)))
            b = _bbox(silhouette(doc, fi))
            if b and b0:
                jit = max(jit, abs(b[3] - b0[3]))
            cur = doc.flat(fi)
            if cur == prev:
                still += 1
            prev = cur
        scores["ثبات الشخصية"] = max(0.0, 1 - drift * 1.5)
        scores["الحركة"] = 1.0 - still / (len(doc.frames) - 1)
        if drift > 0.35:
            issues.append({"k": "drift", "why": f"ألوان الشخصية تتغير بين الإطارات ({drift:.0%})"})
        if still:
            issues.append({"k": "still", "why": f"{still} إطار مطابق للي قبله (ماكو حركة)"})
        if jit > 2:
            issues.append({"k": "jitter", "why": f"القاعدة ترجف {jit} بكسل بين الإطارات"})
    if ref is not None:
        scores["مطابقة المرجع"] = compare(doc, ref)
        if scores["مطابقة المرجع"] < 0.6:
            issues.append({"k": "ref", "why": f"المطابقة ويا المرجع {scores['مطابقة المرجع']:.0%}"})
    total = sum(scores.values()) / len(scores)
    return {"score": round(total, 3), "scores": {k: round(v, 3) for k, v in scores.items()}, "issues": issues,
            "ok": total >= 0.7 and not any(i["k"] in ("empty", "broken") for i in issues), "colors": nc, "cells": len(sil)}


def _bbox(s):
    if not s:
        return None
    xs = [p[0] for p in s]; ys = [p[1] for p in s]
    return min(xs), min(ys), max(xs), max(ys)


def compare(a: PixelDoc, b: PixelDoc, frame: int = 0) -> float:
    """تطابق الشكل (IoU) ويا تطابق الألوان بالخلايا المشتركة."""
    if (a.w, a.h) != (b.w, b.h):
        return 0.0
    sa, sb = silhouette(a, frame), silhouette(b, frame)
    if not sa and not sb:
        return 1.0
    iou = len(sa & sb) / max(1, len(sa | sb))
    fa, fb = a.flat(frame), b.flat(frame)
    both = sa & sb
    col = sum(1 for x, y in both if dist2(fa[y * a.w + x], fb[y * a.w + x]) < 3000) / max(1, len(both))
    return 0.6 * iou + 0.4 * col


# ───────────────────────── التصدير ─────────────────────────

def frame_image(doc: PixelDoc, frame: int, scale: int = 8, grid: bool = False, bg=None):
    """صورة إطار مكبّرة بـNearest Neighbor (حواف حادة)."""
    from PIL import Image
    im = Image.new("RGBA", (doc.w, doc.h))
    im.putdata(doc.flat(frame))
    if bg is not None:
        base = Image.new("RGBA", im.size, (*hex_rgb(bg), 255)) if isinstance(bg, str) else Image.new("RGBA", im.size, bg)
        base.alpha_composite(im); im = base
    im = im.resize((doc.w * scale, doc.h * scale), Image.NEAREST)
    if grid and scale >= 4:
        from PIL import ImageDraw
        d = ImageDraw.Draw(im)
        for i in range(doc.w + 1):
            d.line([(i * scale, 0), (i * scale, doc.h * scale)], fill=(0, 0, 0, 40))
        for j in range(doc.h + 1):
            d.line([(0, j * scale), (doc.w * scale, j * scale)], fill=(0, 0, 0, 40))
    return im


def auto_scale(doc: PixelDoc, target: int = 512) -> int:
    return max(1, min(32, target // max(doc.w, doc.h)))


def png(doc: PixelDoc, frame: int = 0, scale: int | None = None, grid: bool = False, bg=None) -> bytes:
    """bg=None يخلي الشفاف شفاف (للتصدير)، أو لون للمعاينة."""
    b = io.BytesIO(); frame_image(doc, frame, scale or auto_scale(doc), grid, bg).save(b, "PNG"); return b.getvalue()


def gif(doc: PixelDoc, scale: int | None = None, bg="#FFFFFF") -> bytes:
    s = scale or auto_scale(doc)
    ims = [frame_image(doc, i, s, bg=bg).convert("P", palette=0, colors=255) for i in range(len(doc.frames))]
    b = io.BytesIO()
    ims[0].save(b, "GIF", save_all=True, append_images=ims[1:], duration=[f["ms"] for f in doc.frames], loop=0 if doc.loop else 1, disposal=2)
    return b.getvalue()


def sprite_sheet(doc: PixelDoc, scale: int = 1, cols: int | None = None) -> tuple[bytes, dict]:
    """ورقة إطارات + بيانات بنفس فكرة manifest/Aseprite JSON (الإطار، مكانه، مدته)."""
    from PIL import Image
    n = len(doc.frames); cols = cols or n
    rows = math.ceil(n / cols)
    sheet = Image.new("RGBA", (doc.w * scale * cols, doc.h * scale * rows), (0, 0, 0, 0))
    meta = {"frames": [], "size": {"w": doc.w * scale * cols, "h": doc.h * scale * rows}, "frame_size": {"w": doc.w * scale, "h": doc.h * scale}}
    for i in range(n):
        x, y = (i % cols) * doc.w * scale, (i // cols) * doc.h * scale
        sheet.paste(frame_image(doc, i, scale), (x, y))
        meta["frames"].append({"i": i, "x": x, "y": y, "w": doc.w * scale, "h": doc.h * scale, "duration": doc.frames[i]["ms"]})
    b = io.BytesIO(); sheet.save(b, "PNG")
    return b.getvalue(), meta


def mp4(doc: PixelDoc, seconds: float | None = None, size: int = 720, bg="#FFFFFF") -> bytes:
    """فيديو MP4 (H.264) بالحلقة لحد المدة المطلوبة، كل خلية مربعة حادة (scale صحيح + Nearest)."""
    s = max(1, size // max(doc.w, doc.h))
    total = sum(f["ms"] for f in doc.frames) or 1
    loops = max(1, math.ceil((seconds or 3) * 1000 / total)) if doc.loop else 1
    with tempfile.TemporaryDirectory() as td:
        lst = []
        k = 0
        for _ in range(loops):
            for i, f in enumerate(doc.frames):
                p = Path(td) / f"f{k:05d}.png"
                im = frame_image(doc, i, s, bg=bg).convert("RGB")
                # H.264 يحتاج أبعاد زوجية
                w2, h2 = im.size[0] + im.size[0] % 2, im.size[1] + im.size[1] % 2
                if (w2, h2) != im.size:
                    from PIL import Image
                    base = Image.new("RGB", (w2, h2), hex_rgb(bg)); base.paste(im); im = base
                im.save(p)
                lst.append(f"file '{p}'\nduration {f['ms'] / 1000:.3f}")
                k += 1
        lst.append(f"file '{Path(td) / f'f{k - 1:05d}.png'}'")
        (Path(td) / "list.txt").write_text("\n".join(lst))
        out = Path(td) / "out.mp4"
        r = subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "concat", "-safe", "0", "-i", str(Path(td) / "list.txt"),
                            "-vf", "fps=30", "-c:v", "libx264", "-pix_fmt", "yuv420p", "-movflags", "+faststart", str(out)],
                           capture_output=True, timeout=180)
        if r.returncode != 0 or not out.exists():
            raise RuntimeError("ffmpeg: " + r.stderr.decode(errors="ignore")[-300:])
        return out.read_bytes()


# ───────────────────────── فيديو مرجعي ─────────────────────────

def video_frames(data: bytes, max_frames: int = 12, fps_out: float = 8.0, max_side: int = 480) -> tuple[list, float]:
    """يقرا الفيديو بـffmpeg ويطلع إطارات بالتساوي (حد أقصى) — الفيديو ما يطلع لأي جهة خارجية."""
    from PIL import Image
    with tempfile.TemporaryDirectory() as td:
        src = Path(td) / "in.bin"; src.write_bytes(data)
        pr = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", str(src)],
                            capture_output=True, text=True, timeout=30)
        try:
            dur = float(pr.stdout.strip() or 0)
        except ValueError:
            dur = 0
        if dur <= 0:
            raise ValueError("ما كدرت أقرا الفيديو")
        n = max(2, min(max_frames, int(dur * fps_out)))
        rate = n / dur
        r = subprocess.run(["ffmpeg", "-v", "error", "-i", str(src), "-vf", f"fps={rate:.4f},scale='min({max_side},iw)':-2",
                            "-frames:v", str(n), str(Path(td) / "f%03d.png")], capture_output=True, timeout=120)
        files = sorted(Path(td).glob("f*.png"))
        if not files:
            raise ValueError("ما طلع إطارات: " + r.stderr.decode(errors="ignore")[-200:])
        ims = [Image.open(f).convert("RGBA") for f in files]
        for im in ims:
            im.load()
        return ims, dur


def subject_masks(frames: list, thr: int = 28) -> list:
    """يفصل الشي المتحرك عن الخلفية الثابتة: الخلفية = الوسيط لكل الإطارات، والشخص = الي يختلف عنها.
    إذا الكاميرا تتحرك أو الخلفية مو ثابتة، نرجع لإزالة خلفية الحواف."""
    import numpy as np
    from PIL import Image, ImageFilter
    arr = np.stack([np.asarray(f.convert("RGB"), dtype=np.int16) for f in frames])
    med = np.median(arr, axis=0)
    out = []
    moving = 0
    for i, f in enumerate(frames):
        d = np.abs(arr[i] - med).sum(axis=2)
        m = (d > thr * 3).astype(np.uint8) * 255
        mi = Image.fromarray(m).filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.MinFilter(3))
        frac = (np.asarray(mi) > 0).mean()
        if 0.01 < frac < 0.6:
            moving += 1
        rgba = f.convert("RGBA"); rgba.putalpha(mi)
        out.append(rgba)
    if moving < len(frames) // 2:     # الخلفية مو ثابتة → نستعمل الحواف
        return [remove_background(f) for f in frames]
    return out


def video_to_doc(data: bytes, size: int = 48, colors: int = 12, max_frames: int = 10, fps: int = 8, in_place: bool = True) -> tuple[PixelDoc, dict]:
    """in_place=True: الشخصية بمكانها (مثل سبرايت الألعاب، المشي بدون ما تطلع من الإطار).
    False: نفس حركتها بالمشهد (تنتقل من مكان لمكان مثل الفيديو)."""
    ims, dur = video_frames(data, max_frames, fps)
    masked = subject_masks(ims)
    doc = image_to_doc(masked, size, colors, bg=False, outline=True, name="من فيديو", anchor=in_place, ms=int(1000 / max(1, fps)))
    return doc, {"duration": round(dur, 2), "frames": len(ims), "fps": fps, "in_place": in_place}


# ───────────────────────── أمثلة جاهزة للتعلم (few-shot) ─────────────────────────

def example_dog() -> list[dict]:
    """كلب أصلي جانبي 32×32 بالأشكال (مرجع للوكيل وللاختبار): جسم حنطي، أذن بنية غامقة، طوق أزرق."""
    W, B, R = "#E3B27A", "#141414", "#2F6FD6"
    E = "#6B3E1E"
    return [
        {"t": "layer", "name": "color"},
        {"t": "ellipse", "cx": 14, "cy": 10, "rx": 7.5, "ry": 6, "c": W},          # الرأس
        {"t": "ellipse", "cx": 8, "cy": 12, "rx": 4, "ry": 3, "c": W},             # الخطم
        {"t": "ellipse", "cx": 20, "cy": 11, "rx": 3, "ry": 4.5, "c": E},          # الأذن
        {"t": "rect", "x": 12, "y": 16, "w": 7, "h": 9, "c": W},                   # الجسم
        {"t": "rect", "x": 12, "y": 16, "w": 6, "h": 1, "c": R},                   # الطوق
        {"t": "rect", "x": 11, "y": 25, "w": 4, "h": 3, "c": W},                   # رجل
        {"t": "rect", "x": 16, "y": 25, "w": 4, "h": 3, "c": W},                   # رجل
        {"t": "layer", "name": "detail"},
        {"t": "px", "pts": [[4, 11], [4, 12], [5, 11]], "c": B},                   # الخشم
        {"t": "px", "pts": [[13, 8], [13, 9]], "c": B},                            # العين
        {"t": "outline", "color": B, "from": ["color"]},
    ]


def render_ops(ops: list[dict], size: int = 32, frames: int = 1) -> PixelDoc:
    doc = PixelDoc(size, size, ["#1A1A1A", "#FFFFFF"])
    doc.layer("color"); doc.frame_new()
    apply_ops(doc, ops)
    return doc
