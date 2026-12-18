"""رسم إطارات المحاكاة بأسلوب كرتوني (خط أسود وألوان مسطحة) + المُظهِر التشخيصي (Debug Visualizer)."""
from __future__ import annotations

import math

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

from .systems import Obj

OUT = (26, 26, 26)


def _hex(h: str, a: int = 255) -> tuple[int, int, int, int]:
    h = (h or "#888888").lstrip("#")
    if len(h) == 3:
        h = "".join(c * 2 for c in h)
    return int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a


def _shade(c, k: float):
    return tuple(int(max(0, min(255, v * k))) for v in c[:3]) + (c[3] if len(c) > 3 else 255,)


def smooth_ring(q: np.ndarray, it: int = 2) -> np.ndarray:
    """تنعيم Chaikin حتى الحلقة تبين مدورة مو مضلع."""
    for _ in range(it):
        a, b = q, np.roll(q, -1, axis=0)
        q = np.empty((len(a) * 2, 2)); q[0::2] = 0.75 * a + 0.25 * b; q[1::2] = 0.25 * a + 0.75 * b
    return q


def smooth_open(q: np.ndarray, it: int = 2) -> np.ndarray:
    for _ in range(it):
        if len(q) < 3:
            return q
        a, b = q[:-1], q[1:]
        mid = np.empty((len(a) * 2, 2)); mid[0::2] = 0.75 * a + 0.25 * b; mid[1::2] = 0.25 * a + 0.75 * b
        q = np.vstack([q[:1], mid, q[-1:]])
    return q


class Painter:
    def __init__(self, w: int, h: int, scale: float = 1.0, bg: str = "#F6F1E7", ground: float | None = 880, debug: bool = False):
        self.W, self.H, self.k = int(w * scale), int(h * scale), scale
        self.bg, self.ground, self.debug = bg, ground, debug

    def P(self, q) -> list[tuple[float, float]]:
        return [(float(a) * self.k, float(b) * self.k) for a, b in q]

    def frame(self, X: np.ndarray, objs: list[Obj], fxs: dict | None = None, deco: dict | None = None, world=None, t: float = 0.0) -> Image.Image:
        k = self.k
        im = Image.new("RGBA", (self.W, self.H), _hex(self.bg))
        d = ImageDraw.Draw(im)
        if self.ground is not None:
            gy = self.ground * k
            d.rectangle([0, gy, self.W, self.H], fill=_hex("#CDB891"))
            d.line([(0, gy), (self.W, gy)], fill=OUT, width=max(2, int(4 * k)))
            if fxs is not None and fxs.get("snow_height") is not None and fxs["snow_height"].max() > 0:
                sh = fxs["snow_height"]; cols = len(sh)
                pts = [(i / (cols - 1) * self.W, gy - sh[i] * k) for i in range(cols)] + [(self.W, gy), (0, gy)]
                d.polygon(pts, fill=_hex("#FBFDFF"))
        if world is not None:
            for cx, cy, r in world.circles:
                d.ellipse([(cx - r) * k, (cy - r) * k, (cx + r) * k, (cy + r) * k], fill=_hex("#A9A39A"), outline=OUT, width=max(2, int(4 * k)))
            for x0, y0, x1, y1 in world.boxes:
                d.rectangle([x0 * k, y0 * k, x1 * k, y1 * k], fill=_hex("#8C6A4A"), outline=OUT, width=max(2, int(3 * k)))
        for oid, offs, sm in (deco or {}).get("_ghosts", []):     # مسحة الحركة: نسخ شفافة ورا الجسم السريع
            o = next((x for x in objs if x.id == oid), None)
            if o is None or o.draw != "ring":
                continue
            gl = Image.new("RGBA", im.size, (0, 0, 0, 0)); gd = ImageDraw.Draw(gl)
            for k_, off in enumerate(offs):
                q = smooth_ring(X[o.idx] + off, 1)
                gd.polygon(self.P(q), fill=_hex(o.color, int(110 * sm / (k_ + 1))))
            im.alpha_composite(gl)
        d = ImageDraw.Draw(im)
        for o in sorted(objs, key=lambda o: o.z):
            self._obj(im, d, X, o, deco or {})
        if fxs is not None and len(fxs.get("x", [])):
            self._fx(im, fxs)
        if self.debug and world is not None:
            self._debug(im, X, world, t)
        return im.convert("RGB")

    def _obj(self, im, d, X, o: Obj, deco: dict):
        k = self.k; lw = max(2, int(4 * k))
        col = _hex(o.color)
        tr = deco.get(o.id)
        q = X[o.idx] if len(o.idx) else np.zeros((0, 2))
        if tr is not None and len(q):                    # تشويه كرتوني (مط وعصر) حول المركز
            c, M = tr
            q = (q - c) @ M.T + c
        if o.draw == "mesh":
            R, C = o.rows, o.cols
            g = q.reshape(R, C, 2)
            for r in range(R - 1):                       # تظليل خفيف حسب ميل كل خلية حتى تبين التجاعيد
                for c_ in range(C - 1):
                    quad = [g[r, c_], g[r, c_ + 1], g[r + 1, c_ + 1], g[r + 1, c_]]
                    e1 = g[r, c_ + 1] - g[r, c_]; e2 = g[r + 1, c_] - g[r, c_]
                    cr = e1[0] * e2[1] - e1[1] * e2[0]
                    a0 = o.meta.get("cell_area") or 1.0
                    ratio = cr / a0                      # خلية منضغطة = طية ← أغمق، ممدودة = أفتح
                    sh = 0.62 + 0.45 * max(0.0, min(1.0, ratio))
                    d.polygon(self.P(quad), fill=_shade(col, sh))
            edge = np.vstack([g[0, :], g[:, -1], g[-1, ::-1], g[::-1, 0]])
            d.line(self.P(edge) + self.P(edge[:1]), fill=OUT, width=lw, joint="curve")
            if o.meta.get("pole"):
                x0 = o.meta["x0"]
                d.rectangle([(x0 - 14) * k, (o.meta["y0"] - 10) * k, (x0 - 4) * k, (self.ground or 900) * k], fill=_hex("#6B4F35"), outline=OUT, width=lw)
        elif o.draw == "ring":
            sm = smooth_ring(q, 2) if o.meta.get("shape") in (None, "circle") else q
            d.polygon(self.P(sm), fill=col, outline=OUT)
            d.line(self.P(sm) + self.P(sm[:1]), fill=OUT, width=lw, joint="curve")
            if o.face and o.type in ("softbody", "cartoon_ball"):
                self._face(d, q)
        elif o.draw in ("chains", "jiggle"):
            if o.draw == "jiggle":
                body = X[np.array(o.meta["body"])]
                if tr is not None:
                    body = (body - tr[0]) @ tr[1].T + tr[0]
                for ch in o.chains:
                    pts = smooth_open(X[ch], 2)
                    d.line(self.P(pts), fill=OUT, width=int(o.width * k * 2.2) + lw, joint="curve")
                    d.line(self.P(pts), fill=col, width=int(o.width * k * 2.2), joint="curve")
                sm = smooth_ring(body, 2)
                d.polygon(self.P(sm), fill=col); d.line(self.P(sm) + self.P(sm[:1]), fill=OUT, width=lw, joint="curve")
                self._face(d, body)
            else:
                for ci, ch in enumerate(o.chains):
                    pts = smooth_open(X[ch], 2)
                    col = _shade(_hex(o.color), 0.85 + 0.3 * ((ci * 5) % 4) / 4)
                    d.line(self.P(pts), fill=OUT, width=int((o.width + 3) * k), joint="curve")
                    d.line(self.P(pts), fill=col, width=int(o.width * k), joint="curve")
        elif o.draw == "points":
            self._blobs(im, q, o)
        elif o.draw == "skeleton":
            n = o.meta["names"]
            w_ = max(3, int(o.width * k))
            for name, a, b in o.bones:
                d.line(self.P([X[a], X[b]]), fill=OUT, width=w_ + lw, joint="curve")
            for name, a, b in o.bones:
                d.line(self.P([X[a], X[b]]), fill=col, width=w_, joint="curve")
            for j in (n["foot_l"], n["foot_r"]):
                fx_, fy = X[j]
                d.ellipse([(fx_ - 16) * k, (fy - 8) * k, (fx_ + 20) * k, (fy + 8) * k], fill=OUT)
            hx, hy = X[o.head]; r = o.head_r
            d.ellipse([(hx - r) * k, (hy - r) * k, (hx + r) * k, (hy + r) * k], fill=_hex("#F2C9A0"), outline=OUT, width=lw)
            d.ellipse([(hx + r * 0.25) * k, (hy - r * 0.2) * k, (hx + r * 0.45) * k, (hy + r * 0.05) * k], fill=OUT)
        elif o.draw == "muscle":
            s_, e_, w_, a_ = o.meta["arm"]
            bw = int(26 * k)
            for a, b in ((s_, e_), (e_, w_)):
                d.line(self.P([X[a], X[b]]), fill=OUT, width=bw + lw); d.line(self.P([X[a], X[b]]), fill=_hex("#F2C9A0"), width=bw)
            ring = smooth_ring(X[np.array(o.meta["ring"])], 2)
            d.polygon(self.P(ring), fill=col); d.line(self.P(ring) + self.P(ring[:1]), fill=OUT, width=lw, joint="curve")
            hx, hy = X[w_]; d.ellipse([(hx - 22) * k, (hy - 22) * k, (hx + 22) * k, (hy + 22) * k], fill=_hex("#F2C9A0"), outline=OUT, width=lw)

    def _face(self, d, q):
        c = q.mean(axis=0); R = np.linalg.norm(q - c, axis=1).mean(); k = self.k
        for sx in (-0.32, 0.32):
            ex, ey = c[0] + sx * R, c[1] - 0.15 * R
            d.ellipse([(ex - R * 0.13) * k, (ey - R * 0.18) * k, (ex + R * 0.13) * k, (ey + R * 0.18) * k], fill=(255, 255, 255, 255), outline=OUT, width=max(1, int(2 * k)))
            d.ellipse([(ex - R * 0.06) * k, (ey - R * 0.06) * k, (ex + R * 0.06) * k, (ey + R * 0.1) * k], fill=OUT)
        d.arc([(c[0] - R * 0.25) * k, (c[1] + R * 0.0) * k, (c[0] + R * 0.25) * k, (c[1] + R * 0.35) * k], 20, 160, fill=OUT, width=max(2, int(3 * k)))

    def _blobs(self, im, q, o: Obj):
        """السائل/الرمل: دوائر على قناع مصغر ← تنعيم ← عتبة = سطح واحد متصل، وحده أغمق كخط."""
        if not len(q):
            return
        k = self.k
        if o.meta.get("granular"):
            d = ImageDraw.Draw(im); r = o.radius * k; c = _hex(o.color)
            for i, (x, y) in enumerate(q):
                d.ellipse([x * k - r, y * k - r, x * k + r, y * k + r], fill=_shade(c, 0.9 + 0.2 * ((i * 7) % 5) / 5), outline=_shade(c, 0.7))
            return
        s = 0.25
        mw, mh = max(1, int(self.W * s)), max(1, int(self.H * s))
        m = Image.new("L", (mw, mh), 0); md = ImageDraw.Draw(m)
        r = o.radius * 1.5 * k * s
        for x, y in q:
            md.ellipse([x * k * s - r, y * k * s - r, x * k * s + r, y * k * s + r], fill=255)
        m = m.filter(ImageFilter.GaussianBlur(r * 0.8)).resize((self.W, self.H), Image.BILINEAR)
        body = m.point(lambda v: 255 if v > 110 else 0)
        edge = m.point(lambda v: 255 if 80 < v <= 110 else 0)
        col = _hex(o.color)
        im.paste(Image.new("RGBA", im.size, col), (0, 0), body)
        im.paste(Image.new("RGBA", im.size, _shade(col, 0.55)), (0, 0), edge)
        hl = m.point(lambda v: 255 if v > 235 else 0).filter(ImageFilter.MinFilter(9))
        im.paste(Image.new("RGBA", im.size, _shade(col, 1.25)), (0, 0), hl.point(lambda v: v // 3))

    def _fx(self, im, f):
        k = self.k
        lay = Image.new("RGBA", im.size, (0, 0, 0, 0)); d = ImageDraw.Draw(lay)
        add = Image.new("RGBA", im.size, (0, 0, 0, 0)); da = ImageDraw.Draw(add)
        order = np.argsort([0 if kk == "smoke" else 1 for kk in f["kind"]])
        for i in order:
            x, y = f["x"][i]; s = f["size"][i] * k; c = f["col"][i]; a = float(f["alpha"][i]); kk = f["kind"][i]
            rgba = (int(c[0]), int(c[1]), int(c[2]), int(255 * max(0, min(1, a))))
            if kk == "rain":
                vy = f["v"][i]
                d.line([(x * k, y * k), ((x - vy[0] * 0.02) * k, (y - vy[1] * 0.025) * k)], fill=rgba, width=max(1, int(2 * k)))
            elif kk == "fire":
                da.ellipse([x * k - s, y * k - s * 1.3, x * k + s, y * k + s], fill=rgba)
            elif kk == "confetti":
                d.rectangle([x * k - s * 0.5, y * k - s * 0.25, x * k + s * 0.5, y * k + s * 0.25], fill=rgba)
            else:
                d.ellipse([x * k - s, y * k - s, x * k + s, y * k + s], fill=rgba)
        if len(f["x"]) and (np.asarray(f["kind"]) == "fire").any():
            add = add.filter(ImageFilter.GaussianBlur(3 * k))
        im.alpha_composite(lay); im.alpha_composite(add)

    def _debug(self, im, X, world, t):
        """المُظهِر: القيود ملونة حسب الشد، السرعات أسهم، التثبيتات نقاط حمر، الرياح أسهم، فرش القوة دوائر."""
        k = self.k; d = ImageDraw.Draw(im)
        if len(world.di):
            a, b = X[world.di[:, 0]], X[world.di[:, 1]]
            L = np.linalg.norm(a - b, axis=1); strain = np.clip(np.abs(L - world.drest) / (world.drest + 1e-6) * 8, 0, 1)
            for (p, q, s) in zip(a[::2], b[::2], strain[::2]):
                d.line([(p[0] * k, p[1] * k), (q[0] * k, q[1] * k)], fill=(int(60 + 195 * s), int(200 * (1 - s)), 80, 255), width=1)
        v = world.v
        for i in range(0, len(X), max(1, len(X) // 120)):
            p = X[i]; q = p + v[i] * 0.04
            d.line([(p[0] * k, p[1] * k), (q[0] * k, q[1] * k)], fill=(40, 90, 230, 255), width=1)
        for pn in world.pins:
            p = X[pn.idx]; d.ellipse([p[0] * k - 4, p[1] * k - 4, p[0] * k + 4, p[1] * k + 4], fill=(220, 30, 30, 255))
        if world.wind["strength"] > 0:
            grid = np.array([[x, y] for x in range(80, world.w, 160) for y in range(80, int(world.ground or world.h), 160)], float)
            wv = world.wind_at(grid, t)
            for p, w in zip(grid, wv):
                q = p + w * 0.15
                d.line([(p[0] * k, p[1] * k), (q[0] * k, q[1] * k)], fill=(0, 150, 160, 255), width=2)
        for f in world.forces:
            on = f.t0 <= t <= f.t1
            d.ellipse([(f.x - f.r) * k, (f.y - f.r) * k, (f.x + f.r) * k, (f.y + f.r) * k], outline=(255, 120, 0, 255 if on else 90), width=2)
        d.text((10, 10), f"t={t:.2f}s  particles={len(X)}  constraints={len(world.di)}  contacts={world.contacts}", fill=(20, 20, 20, 255))
