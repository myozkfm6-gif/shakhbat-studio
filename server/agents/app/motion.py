"""مركّب الموشن غرافيك: نموذج تركيب مستوحى من HyperFrames (Apache-2.0) — مقاطع بزمن بداية ومدة ومسار (طبقة)،
وحركة دخول/خروج بمنحنيات تسهيل، وانتقالات — بس مكتوب من الصفر بـ PIL + ffmpeg (ما نشغّل متصفح ولا ننسخ كودهم).

صيغة التركيب (shakhbat.motion.v1):
{"w":1280,"h":720,"fps":24,"duration":6,"bg":"#101820",
 "clips":[{"type":"text","text":"شخبط","start":0,"duration":3,"track":1,"x":0.5,"y":0.4,"size":96,"color":"#FFFFFF",
           "enter":{"kind":"slide_up","dur":0.6,"ease":"out_back"},"exit":{"kind":"fade","dur":0.4}},
          {"type":"pixel","doc":{...shakhbat.pixel.v1...},"start":1,"duration":5,"track":2,"x":0.5,"y":0.65,"scale":6},
          {"type":"image","data_b64":"...","start":2,"duration":3,"x":0.8,"y":0.5,"w":0.3},
          {"type":"rect","start":0,"duration":6,"x":0.5,"y":0.92,"w":1.0,"h":0.08,"color":"#F59E0B","track":0}]}
x,y نسبية (0..1) لمركز المقطع. المسار الأعلى ينرسم فوق.
"""
from __future__ import annotations

import base64
import io
import math
import shutil
import subprocess
import tempfile
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

FORMAT = "shakhbat.motion.v1"
MAX_SECONDS = 30
MAX_SIDE = 1920
FONT_CANDIDATES = ["/usr/share/fonts/truetype/noto/NotoNaskhArabic-Bold.ttf", "/usr/share/fonts/truetype/noto/NotoSansArabic-Bold.ttf",
                   "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"]


# ───────── منحنيات التسهيل (معادلات قياسية) ─────────
def ease(name: str, t: float) -> float:
    t = max(0.0, min(1.0, t))
    if name == "linear":
        return t
    if name == "in":
        return t * t * t
    if name == "out":
        return 1 - (1 - t) ** 3
    if name == "out_back":
        c1 = 1.70158; c3 = c1 + 1
        return 1 + c3 * (t - 1) ** 3 + c1 * (t - 1) ** 2
    if name == "out_bounce":
        n, d = 7.5625, 2.75
        if t < 1 / d: return n * t * t
        if t < 2 / d: t -= 1.5 / d; return n * t * t + 0.75
        if t < 2.5 / d: t -= 2.25 / d; return n * t * t + 0.9375
        t -= 2.625 / d; return n * t * t + 0.984375
    return t * t * (3 - 2 * t)   # in_out


def _font(size: int):
    for f in FONT_CANDIDATES:
        if Path(f).exists():
            return ImageFont.truetype(f, size)
    return ImageFont.load_default()


def _rgba(hex_: str, a: float = 1.0) -> tuple[int, int, int, int]:
    h = hex_.lstrip("#")
    if len(h) == 3:
        h = "".join(c * 2 for c in h)
    return int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), int(255 * max(0.0, min(1.0, a)))


def _shape_text(s: str) -> str:
    """تشكيل العربي (وصل الحروف + الاتجاه) إذا المكتبات موجودة؛ وإلا النص كما هو."""
    try:
        import arabic_reshaper
        from bidi.algorithm import get_display
        return get_display(arabic_reshaper.reshape(s))
    except Exception:
        return s


class Comp:
    def __init__(self, d: dict):
        if d.get("format", FORMAT) != FORMAT:
            raise ValueError("صيغة تركيب غير معروفة")
        self.w = int(min(MAX_SIDE, max(64, d.get("w", 1280)))) // 2 * 2
        self.h = int(min(MAX_SIDE, max(64, d.get("h", 720)))) // 2 * 2
        self.fps = int(min(60, max(1, d.get("fps", 24))))
        self.duration = float(min(MAX_SECONDS, max(0.2, d.get("duration", 5))))
        self.bg = d.get("bg", "#000000")
        self.clips = sorted([self._clip(c, i) for i, c in enumerate(d.get("clips", []))], key=lambda c: (c["track"], c["i"]))

    def _clip(self, c: dict, i: int) -> dict:
        t = c.get("type")
        if t not in ("text", "image", "pixel", "rect", "ellipse"):
            raise ValueError(f"نوع مقطع غير معروف: {t}")
        out = {**c, "i": i, "track": int(c.get("track", 1)), "start": float(c.get("start", 0)), "duration": float(c.get("duration", self_dur(c)))}
        if t == "image":
            out["_img"] = Image.open(io.BytesIO(base64.b64decode(c["data_b64"]))).convert("RGBA")
        elif t == "pixel":
            from app import pixel as P
            doc = P.PixelDoc.from_json(c["doc"])
            sc = int(c.get("scale", 4))
            out["_frames"] = [P.frame_image(doc, f, sc) for f in range(len(doc.frames))]
            out["_ms"] = [f["ms"] for f in doc.frames]
        elif t == "text":
            out["_font"] = _font(int(c.get("size", 64)))
        return out

    # ───────── حالة المقطع بلحظة t: الظهور، الإزاحة، الحجم ─────────
    def _state(self, c: dict, t: float) -> tuple[float, float, float, float] | None:
        lt = t - c["start"]
        if lt < 0 or lt > c["duration"]:
            return None
        alpha, dx, dy, sc = 1.0, 0.0, 0.0, 1.0
        for which, phase in (("enter", lt), ("exit", c["duration"] - lt)):
            a = c.get(which)
            if not a:
                continue
            dur = max(0.01, float(a.get("dur", 0.5)))
            if phase >= dur:
                continue
            p = ease(a.get("ease", "out"), phase / dur)   # 0 = خارج المشهد، 1 = بمكانه
            k = a.get("kind", "fade")
            if k == "fade":
                alpha *= p
            elif k == "slide_up":
                dy += (1 - p) * 0.15 * self.h; alpha *= min(1.0, p * 1.5)
            elif k == "slide_left":
                dx += (1 - p) * 0.25 * self.w; alpha *= min(1.0, p * 1.5)
            elif k == "slide_right":
                dx -= (1 - p) * 0.25 * self.w; alpha *= min(1.0, p * 1.5)
            elif k in ("pop", "scale"):
                sc *= max(0.01, p)
        return alpha, dx, dy, sc

    def frame(self, t: float) -> Image.Image:
        im = Image.new("RGBA", (self.w, self.h), _rgba(self.bg))
        for c in self.clips:
            st = self._state(c, t)
            if st is None:
                continue
            alpha, dx, dy, sc = st
            cx = float(c.get("x", 0.5)) * self.w + dx
            cy = float(c.get("y", 0.5)) * self.h + dy
            layer = self._render(c, t - c["start"], sc)
            if layer is None:
                continue
            if alpha < 1:
                a = layer.getchannel("A").point(lambda v: int(v * alpha))
                layer.putalpha(a)
            im.alpha_composite(layer, (int(cx - layer.width / 2), int(cy - layer.height / 2)))
        return im.convert("RGB")

    def _render(self, c: dict, lt: float, sc: float) -> Image.Image | None:
        t = c["type"]
        if t == "text":
            txt = _shape_text(str(c.get("text", "")))
            f = c["_font"]
            box = ImageDraw.Draw(Image.new("RGBA", (1, 1))).textbbox((0, 0), txt, font=f)
            w, h = max(1, box[2] - box[0] + 8), max(1, box[3] - box[1] + 8)
            lay = Image.new("RGBA", (w, h), (0, 0, 0, 0))
            ImageDraw.Draw(lay).text((4 - box[0], 4 - box[1]), txt, font=f, fill=_rgba(c.get("color", "#FFFFFF")))
        elif t in ("rect", "ellipse"):
            w = max(1, int(float(c.get("w", 0.2)) * self.w)); h = max(1, int(float(c.get("h", 0.2)) * self.h))
            lay = Image.new("RGBA", (w, h), (0, 0, 0, 0)); dr = ImageDraw.Draw(lay)
            (dr.rectangle if t == "rect" else dr.ellipse)((0, 0, w - 1, h - 1), fill=_rgba(c.get("color", "#FFFFFF")))
        elif t == "image":
            src = c["_img"]; w = max(1, int(float(c.get("w", 0.3)) * self.w)); h = max(1, int(src.height * w / src.width))
            lay = src.resize((w, h), Image.LANCZOS)
        else:   # pixel: الإطار حسب الزمن (يتكرر)، تكبير nearest حتى البكسل يبقى حاد
            ms = c["_ms"]; total = max(1, sum(ms)); k = int(lt * 1000) % total; f = 0
            while k >= ms[f]:
                k -= ms[f]; f += 1
            lay = c["_frames"][f]
        if sc != 1.0:
            lay = lay.resize((max(1, int(lay.width * sc)), max(1, int(lay.height * sc))), Image.NEAREST if t == "pixel" else Image.BILINEAR)
        return lay


def self_dur(c: dict) -> float:
    return 3.0


def render_mp4(d: dict) -> bytes:
    comp = Comp(d)
    if not shutil.which("ffmpeg"):
        raise RuntimeError("ffmpeg مو منصب")
    n = max(1, int(round(comp.duration * comp.fps)))
    with tempfile.TemporaryDirectory() as tmp:
        out = Path(tmp) / "out.mp4"
        p = subprocess.Popen(["ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{comp.w}x{comp.h}", "-r", str(comp.fps),
                              "-i", "-", "-c:v", "libx264", "-preset", "veryfast", "-pix_fmt", "yuv420p", "-movflags", "+faststart", str(out)],
                             stdin=subprocess.PIPE)
        try:
            for i in range(n):
                p.stdin.write(comp.frame(i / comp.fps).tobytes())
        finally:
            p.stdin.close()
        if p.wait(timeout=600) != 0 or not out.exists():
            raise RuntimeError("ffmpeg فشل بالتركيب")
        return out.read_bytes()


def preview_png(d: dict, t: float) -> bytes:
    b = io.BytesIO(); Comp(d).frame(t).save(b, "PNG"); return b.getvalue()


def title_card(title: str, subtitle: str = "", pixel_doc: dict | None = None, seconds: float = 4, w: int = 1280, h: int = 720) -> dict:
    """قالب جاهز: عنوان يطلع من تحت، سطر ثاني، ورسمة بكسل تنط، وشريط لون."""
    clips = [{"type": "rect", "start": 0, "duration": seconds, "x": 0.5, "y": 0.94, "w": 1.0, "h": 0.06, "color": "#F59E0B", "track": 0,
              "enter": {"kind": "slide_left", "dur": 0.5}},
             {"type": "text", "text": title, "start": 0.2, "duration": seconds - 0.2, "x": 0.5, "y": 0.3, "size": int(h / 8), "track": 2,
              "enter": {"kind": "slide_up", "dur": 0.7, "ease": "out_back"}, "exit": {"kind": "fade", "dur": 0.4}}]
    if subtitle:
        clips.append({"type": "text", "text": subtitle, "start": 0.7, "duration": seconds - 0.7, "x": 0.5, "y": 0.45, "size": int(h / 18), "color": "#CBD5E1",
                      "track": 2, "enter": {"kind": "fade", "dur": 0.6}, "exit": {"kind": "fade", "dur": 0.4}})
    if pixel_doc:
        clips.append({"type": "pixel", "doc": pixel_doc, "start": 0.9, "duration": seconds - 0.9, "x": 0.5, "y": 0.7, "scale": max(2, int(h / 4 / max(1, pixel_doc.get("h", 32)))),
                      "track": 3, "enter": {"kind": "pop", "dur": 0.5, "ease": "out_bounce"}})
    return {"format": FORMAT, "w": w, "h": h, "fps": 24, "duration": seconds, "bg": "#101820", "clips": clips}
