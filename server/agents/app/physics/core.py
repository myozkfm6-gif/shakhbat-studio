"""نواة محرك الفيزياء ثنائي الأبعاد لغرفة الفيزياء (شخبط).

مكتوب من الصفر بـ numpy حتى يشتغل على معالج السيرفر (بدون كارت شاشة). الأفكار مدروسة من PhysStudio
(Apache-2.0، zju3dv): حل القيود بالمواقع XPBD، والسوائل بالمواقع PBF (نفس فكرة gaussian_splashing/physics.py:
predict ← lambda ← delta ← project)، والرياح كسحب هوائي على الجسيمات. ما انسخ كود؛ PhysStudio يشتغل بـ NVIDIA Warp على CUDA.

الإحداثيات: لوحة 1000×1000 مثل محرك الرسم، y لتحت، الزمن بالثواني.
"""
from __future__ import annotations

import math
from dataclasses import dataclass, field
from typing import Callable

import numpy as np


@dataclass
class Pin:
    """تثبيت جسيم: ثابت، أو يمشي على مسار مفاتيح، أو يلحق جسيم ثاني بإزاحة، أو يدار بدالة."""
    idx: int
    kind: str = "fixed"                     # fixed | path | follow | func
    pos: tuple[float, float] = (0.0, 0.0)
    keys: list[tuple[float, float, float]] = field(default_factory=list)   # (t, x, y)
    target: int = -1
    offset: tuple[float, float] = (0.0, 0.0)
    fn: Callable[[float], tuple[float, float] | None] | None = None
    t0: float = 0.0
    t1: float = 1e9

    def at(self, t: float, x: np.ndarray) -> tuple[float, float] | None:
        if not (self.t0 <= t <= self.t1):
            return None
        if self.kind == "fixed":
            return self.pos
        if self.kind == "follow":
            return float(x[self.target, 0] + self.offset[0]), float(x[self.target, 1] + self.offset[1])
        if self.kind == "func" and self.fn is not None:
            return self.fn(t)
        if self.kind == "path" and self.keys:
            k = self.keys
            if t <= k[0][0]:
                return k[0][1], k[0][2]
            for a, b in zip(k, k[1:]):
                if a[0] <= t <= b[0]:
                    u = (t - a[0]) / max(1e-9, b[0] - a[0])
                    u = u * u * (3 - 2 * u)            # تسهيل ناعم بين المفاتيح
                    return a[1] + (b[1] - a[1]) * u, a[2] + (b[2] - a[2]) * u
            return k[-1][1], k[-1][2]
        return None


@dataclass
class Force:
    """فرشاة قوة: دفع، سحب، دوامة، أو انفجار، بمنطقة دائرية وزمن."""
    kind: str
    x: float
    y: float
    r: float
    strength: float
    t0: float = 0.0
    t1: float = 0.3


class World:
    def __init__(self, w: int = 1000, h: int = 1000, gravity=(0.0, 1.0), g_scale: float = 1.0, ground: float | None = 880.0,
                 ground_friction: float = 0.6, ground_bounce: float = 0.15, walls: bool = True, substeps: int = 8, iters: int = 3,
                 damping: float = 0.02):
        self.w, self.h = w, h
        self.g = np.array(gravity, dtype=float) * 1500.0 * g_scale   # 1 = جاذبية كرتونية مقروءة على لوحة 1000 بكسل
        self.ground, self.gf, self.gb, self.walls = ground, ground_friction, ground_bounce, walls
        self.substeps, self.iters, self.damping = substeps, iters, damping
        self.t = 0.0
        self.x = np.zeros((0, 2)); self.v = np.zeros((0, 2)); self.wi = np.zeros(0); self.r = np.zeros(0)
        self.grp = np.zeros(0, dtype=int); self.collide = np.zeros(0, dtype=bool); self.fluid = np.zeros(0, dtype=bool)
        self.drag = np.zeros(0); self.fric = np.zeros(0); self.gscale = np.zeros(0)
        # قيود المسافة: الطرفين، الطول، المرونة (compliance)، مجموعة العضلة، نسبة الانقباض
        self.di = np.zeros((0, 2), dtype=int); self.drest = np.zeros(0); self.dcomp = np.zeros(0)
        self.dact = np.zeros(0, dtype=int); self.dfac = np.zeros(0); self.dtag = np.zeros(0, dtype=int)
        self.dmin = np.zeros(0)
        self.granular = np.zeros(0, dtype=bool)
        self.tris = np.zeros((0, 3), dtype=int); self.tri_k = np.zeros(0)   # مثلثات القماش للهوا (رفرفة)     # نسبة الانضغاط المسموحة بدون مقاومة (القماش ينطوي بحرية وما ينمط)
        self.areas: list[dict] = []          # {"idx", "rest", "comp", "pressure"}
        self.shapes: list[dict] = []         # {"idx", "rest"(محلي), "k"}
        self.angles: list[tuple[int, int, int, float, float]] = []   # (a, b, c, أدنى، أعلى) زاوية عند b
        self.pins: list[Pin] = []
        self.forces: list[Force] = []
        self.circles: list[tuple[float, float, float]] = []
        self.boxes: list[tuple[float, float, float, float]] = []
        self.activation: dict[int, Callable[[float], float]] = {}
        self.wind = {"dir": (1.0, 0.0), "strength": 0.0, "gust": 0.3, "turbulence": 0.3}
        self.fluid_h, self.fluid_rho0, self.fluid_visc = 26.0, None, 0.02
        self.contacts = 0; self._touch = np.zeros(0, dtype=int)
        self.max_speed = 4000.0

    # ===== بناء =====
    def add(self, pts, mass: float = 1.0, r: float = 6.0, grp: int = 0, collide: bool = True, fluid: bool = False,
            drag: float = 1.0, fric: float = 0.5, gscale: float = 1.0, vel=None, granular: bool = False) -> np.ndarray:
        pts = np.asarray(pts, dtype=float).reshape(-1, 2)
        n0, n = len(self.x), len(pts)
        self.x = np.vstack([self.x, pts])
        self.v = np.vstack([self.v, np.zeros((n, 2)) if vel is None else np.broadcast_to(np.asarray(vel, float), (n, 2))])
        self.wi = np.concatenate([self.wi, np.full(n, 0.0 if mass <= 0 else 1.0 / mass)])
        self.r = np.concatenate([self.r, np.full(n, r)])
        self.grp = np.concatenate([self.grp, np.full(n, grp, dtype=int)])
        self.collide = np.concatenate([self.collide, np.full(n, collide)])
        self.fluid = np.concatenate([self.fluid, np.full(n, fluid)])
        self.drag = np.concatenate([self.drag, np.full(n, drag)])
        self.fric = np.concatenate([self.fric, np.full(n, fric)])
        self.gscale = np.concatenate([self.gscale, np.full(n, gscale)])
        self.granular = np.concatenate([self.granular, np.full(n, granular)])
        return np.arange(n0, n0 + n)

    def add_aero(self, tris, k: float = 1.0):
        if not len(tris):
            return
        self.tris = np.concatenate([self.tris, np.asarray(tris, dtype=int)])
        self.tri_k = np.concatenate([self.tri_k, np.full(len(tris), float(k))])

    def link(self, pairs, comp: float = 0.0, act: int = -1, fac: float = 0.0, tag: int = 0, slack: float = 1.0):
        pairs = np.asarray(pairs, dtype=int).reshape(-1, 2)
        if not len(pairs):
            return
        rest = np.linalg.norm(self.x[pairs[:, 0]] - self.x[pairs[:, 1]], axis=1)
        self.di = np.vstack([self.di, pairs]); self.drest = np.concatenate([self.drest, rest])
        self.dcomp = np.concatenate([self.dcomp, np.full(len(pairs), comp)])
        self.dact = np.concatenate([self.dact, np.full(len(pairs), act, dtype=int)])
        self.dfac = np.concatenate([self.dfac, np.full(len(pairs), fac)])
        self.dtag = np.concatenate([self.dtag, np.full(len(pairs), tag, dtype=int)])
        self.dmin = np.concatenate([self.dmin, np.full(len(pairs), slack)])

    def area(self, idx, comp: float = 0.0, pressure: float = 1.0):
        idx = np.asarray(idx, dtype=int)
        self.areas.append({"idx": idx, "rest": poly_area(self.x[idx]) * pressure, "comp": comp})

    def shape(self, idx, k: float = 1.0):
        idx = np.asarray(idx, dtype=int)
        c = self.x[idx].mean(axis=0)
        self.shapes.append({"idx": idx, "rest": self.x[idx] - c, "k": k})

    def pin(self, p: Pin):
        self.pins.append(p)

    # ===== الخطوة =====
    def wind_at(self, x: np.ndarray, t: float) -> np.ndarray:
        s = self.wind["strength"]
        if s <= 0 or not len(x):
            return np.zeros_like(x)
        d = np.asarray(self.wind["dir"], float); d = d / (np.linalg.norm(d) or 1)
        gust = 1 + self.wind["gust"] * (0.6 * math.sin(t * 2.1) + 0.4 * math.sin(t * 5.3 + 1.7))
        base = d * s * gust
        tb = self.wind["turbulence"] * s
        # اضطراب ناعم من مجموع موجات (مجال دوار تقريباً بلا تباعد) حتى الخصل والقماش ما تتحرك ككتلة وحدة
        px, py = x[:, 0] / 180.0, x[:, 1] / 180.0
        tx = np.sin(py * 2.3 + t * 1.7) + 0.5 * np.sin(py * 5.1 - t * 2.9)
        ty = np.sin(px * 2.0 - t * 1.3) + 0.5 * np.sin(px * 4.7 + t * 2.3)
        return base + tb * 0.5 * np.stack([tx, ty], axis=1)

    def _accel(self, t: float) -> np.ndarray:
        a = np.outer(self.gscale, self.g)
        if self.wind["strength"] > 0:
            a += self.drag[:, None] * 4.5 * (self.wind_at(self.x, t) - self.v)
        if len(self.tris):
            # قوة هوائية على كل مثلث حسب اتجاهه: الهوا يدفع الوجه المقابل إله بس ← نفخ ورفرفة وطيات
            T = self.tris; a0, b0, c0 = self.x[T[:, 0]], self.x[T[:, 1]], self.x[T[:, 2]]
            cen = (a0 + b0 + c0) / 3
            vrel = (self.wind_at(cen, t) if self.wind["strength"] > 0 else 0) - (self.v[T[:, 0]] + self.v[T[:, 1]] + self.v[T[:, 2]]) / 3
            # بالـ2D "مساحة" المثلث المواجهة للهوا = طول ضلعه العمودي على الهوا؛ نستخدم كل الأضلاع
            f = np.zeros_like(self.x)
            for e0, e1 in ((a0, b0), (b0, c0), (c0, a0)):
                e = e1 - e0; L = np.linalg.norm(e, axis=1) + 1e-9
                nrm = np.stack([-e[:, 1], e[:, 0]], 1) / L[:, None]
                vn = (vrel * nrm).sum(1)
                fe = nrm * (vn * np.abs(vn) * L * 0.0025 * self.tri_k)[:, None]
                for col in range(3):
                    np.add.at(f, T[:, col], fe / 3)
            a += f * self.wi[:, None]
        if False:
            pass
        for f in self.forces:
            if not (f.t0 <= t <= f.t1):
                continue
            d = self.x - np.array([f.x, f.y]); dist = np.linalg.norm(d, axis=1) + 1e-6
            m = dist < f.r
            if not m.any():
                continue
            fall = (1 - dist[m] / f.r)[:, None]
            dirn = d[m] / dist[m][:, None]
            if f.kind == "pull":
                dirn = -dirn
            elif f.kind == "swirl":
                dirn = np.stack([-dirn[:, 1], dirn[:, 0]], axis=1)
            a[m] += dirn * f.strength * 60.0 * fall
        return a

    def step(self, dt: float):
        n = len(self.x)
        if n == 0:
            self.t += dt
            return
        h = dt / self.substeps
        for _ in range(self.substeps):
            free = self.wi > 0
            self.v[free] += self._accel(self.t)[free] * h
            self.v *= (1 - self.damping * h * 10)
            sp = np.linalg.norm(self.v, axis=1); fast = sp > self.max_speed
            if fast.any():
                self.v[fast] *= (self.max_speed / sp[fast])[:, None]
            prev = self.x.copy(); vpred = self.v.copy()
            p = self.x + self.v * h
            pinned = self._pins(p)
            for _ in range(self.iters):
                self._distance(p, h)
                self._areas(p, h)
                self._shapes(p)
                self._angles(p)
                if self.fluid.any():
                    self._fluid(p)
                self._collide_pairs(p, prev)
                self._bounds(p, prev)
                if pinned:
                    self._pins(p)
            self.v = (p - prev) / h
            gran = self.granular
            if gran.any():
                # الحبوب ما تكسب طاقة من فك التداخل (هذا يسبب انفجار الكومة لما توصل الأرض)
                sp0 = np.linalg.norm(vpred[gran], axis=1); sp1 = np.linalg.norm(self.v[gran], axis=1) + 1e-9
                cap = np.minimum(1.0, (sp0 + 15.0) / sp1)
                self.v[gran] *= cap[:, None]
                # مقاومة تدحرج: الحبة المحشورة بين حبتين أو أكثر تفقد سرعتها بسرعة ← تتكوم بزاوية
                packed = gran & (self._touch >= 2)
                self.v[packed] *= 0.78
            self._ground_friction(p, prev, vpred)
            if self.fluid.any():
                self._xsph()
            self.x = p
            self.t += h

    # ===== القيود =====
    def _pins(self, p) -> bool:
        any_ = False
        for pn in self.pins:
            q = pn.at(self.t, p)
            if q is not None:
                p[pn.idx] = q; any_ = True
        return any_

    def _distance(self, p, h):
        if not len(self.di):
            return
        i, j = self.di[:, 0], self.di[:, 1]
        rest = self.drest.copy()
        for g, fn in self.activation.items():
            m = self.dact == g
            if m.any():
                rest[m] = self.drest[m] * (1 - self.dfac[m] * max(0.0, min(1.0, fn(self.t))))
        d = p[i] - p[j]; L = np.linalg.norm(d, axis=1) + 1e-9
        wsum = self.wi[i] + self.wi[j]
        alpha = self.dcomp / (h * h)
        C = L - rest
        C = np.where((C < 0) & (L > rest * self.dmin), 0.0, np.where(C < 0, L - rest * self.dmin, C))
        lam = -C / (wsum + alpha + 1e-12)
        corr = (d / L[:, None]) * lam[:, None]
        dx = np.zeros_like(p); cnt = np.zeros(len(p))
        np.add.at(dx, i, corr * self.wi[i][:, None]); np.add.at(dx, j, -corr * self.wi[j][:, None])
        np.add.at(cnt, i, 1); np.add.at(cnt, j, 1)
        m = cnt > 0
        p[m] += 1.5 * dx[m] / cnt[m][:, None]          # Jacobi بتعويض (over-relaxation) حتى يقارب Gauss-Seidel

    def _areas(self, p, h):
        for a in self.areas:
            idx = a["idx"]; q = p[idx]
            A = poly_area(q)
            C = A - a["rest"]
            # تدرج المساحة لكل رأس: نص (الجار التالي - السابق) مدور 90 درجة
            nxt, prv = np.roll(q, -1, axis=0), np.roll(q, 1, axis=0)
            g = 0.5 * np.stack([nxt[:, 1] - prv[:, 1], prv[:, 0] - nxt[:, 0]], axis=1)
            w = self.wi[idx]
            den = (w * (g * g).sum(axis=1)).sum() + a["comp"] / (h * h)
            if den < 1e-12:
                continue
            lam = -C / den
            p[idx] += (lam * w)[:, None] * g

    def _shapes(self, p):
        for s in self.shapes:
            idx = s["idx"]; q = p[idx]; c = q.mean(axis=0); rel = q - c
            A = rel.T @ s["rest"]                           # مطابقة الشكل: أحسن دوران (Müller 2005)
            u, _, vt = np.linalg.svd(A)
            R = u @ vt
            if np.linalg.det(R) < 0:
                u[:, -1] *= -1; R = u @ vt
            goal = c + s["rest"] @ R.T
            m = self.wi[idx] > 0
            p[idx[m]] += s["k"] * (goal[m] - q[m])

    def _angles(self, p):
        for a, b, c, lo, hi in self.angles:
            u, w = p[a] - p[b], p[c] - p[b]
            ang = math.atan2(u[0] * w[1] - u[1] * w[0], u[0] * w[0] + u[1] * w[1])
            if lo <= ang <= hi or lo <= ang + 2 * math.pi <= hi or lo <= ang - 2 * math.pi <= hi:
                continue
            wrap = lambda d: (d + math.pi) % (2 * math.pi) - math.pi
            d_lo, d_hi = wrap(lo - ang), wrap(hi - ang)        # أقرب حد على الدائرة (الزاوية تلف عند ±180)
            rot = (d_lo if abs(d_lo) < abs(d_hi) else d_hi) * 0.5
            cs, sn = math.cos(rot), math.sin(rot)
            if self.wi[c] > 0:
                p[c] = p[b] + np.array([cs * w[0] - sn * w[1], sn * w[0] + cs * w[1]])
            if self.wi[a] > 0:
                cs, sn = math.cos(-rot), math.sin(-rot)
                p[a] = p[b] + np.array([cs * u[0] - sn * u[1], sn * u[0] + cs * u[1]])

    def _pairs(self, p, mask):
        idx = np.nonzero(mask)[0]
        if len(idx) < 2:
            return idx, np.zeros((0, 2), dtype=int)
        q = p[idx]
        d = q[:, None, :] - q[None, :, :]
        rr = self.r[idx][:, None] + self.r[idx][None, :]
        dist2 = (d ** 2).sum(-1)
        close = dist2 < rr ** 2
        np.fill_diagonal(close, False)
        a, b = np.nonzero(np.triu(close))
        return idx, np.stack([a, b], axis=1)

    def _collide_pairs(self, p, prev=None):
        mask = self.collide.copy()
        if mask.sum() > 1600:   # حماية الذاكرة على سيرفر صغير
            mask = mask & (np.arange(len(p)) % 2 == 0)
        idx, pr = self._pairs(p, mask)
        if not len(pr):
            self.contacts = 0; self._touch = np.zeros(len(p), dtype=int)
            return
        i, j = idx[pr[:, 0]], idx[pr[:, 1]]
        other = (self.grp[i] != self.grp[j]) | (self.grp[i] < 0)      # نفس الجسم ما يتصادم وية نفسه (قيوده تكفي)
        i, j = i[other], j[other]
        self.contacts = len(i)
        self._touch = np.bincount(np.concatenate([i, j]), minlength=len(p)) if len(i) else np.zeros(len(p), dtype=int)
        if not len(i):
            return
        d = p[i] - p[j]; L = np.linalg.norm(d, axis=1) + 1e-9
        pen = (self.r[i] + self.r[j]) - L
        wsum = self.wi[i] + self.wi[j] + 1e-12
        corr = (d / L[:, None]) * (pen / wsum)[:, None]
        dx = np.zeros_like(p)
        np.add.at(dx, i, corr * self.wi[i][:, None]); np.add.at(dx, j, -corr * self.wi[j][:, None])
        p += dx * 0.8
        # احتكاك بين الجسيمات (الرمل يتكوم بزاوية بدل ما ينبسط): نلغي جزء من الانزلاق المماسي
        if prev is not None:
            mu = np.minimum(self.fric[i], self.fric[j])
            m = mu > 0.3
            if m.any():
                i2, j2, n2 = i[m], j[m], (d / L[:, None])[m]
                rel = (p[i2] - prev[i2]) - (p[j2] - prev[j2])
                tan = rel - (rel * n2).sum(1, keepdims=True) * n2
                wsum2 = (self.wi[i2] + self.wi[j2] + 1e-12)[:, None]
                tl = np.linalg.norm(tan, axis=1)
                k = np.where(tl < 1.5, 1.0, np.minimum(1.0, mu[m] * 1.2))     # ساكن لما الانزلاق صغير، حركي لما كبير
                c = tan * k[:, None] / wsum2
                dx2 = np.zeros_like(p)
                np.add.at(dx2, i2, -c * self.wi[i2][:, None]); np.add.at(dx2, j2, c * self.wi[j2][:, None])
                p += dx2

    def _bounds(self, p, prev=None):
        r = self.r
        if prev is not None and self.ground is not None:
            # احتكاك ساكن بالأرض بالموضع: الحبة اللي على الأرض وانزلاقها صغير تنقفل بمكانها
            on = (p[:, 1] >= self.ground - r - 0.5) & (self.fric >= 0.7)
            if on.any():
                slide = p[on, 0] - prev[on, 0]
                k = np.where(np.abs(slide) < 2.5, 1.0, self.fric[on] * 0.6)
                p[on, 0] -= slide * k
        if self.ground is not None:
            below = p[:, 1] > self.ground - r
            p[below, 1] = self.ground - r[below]
        if self.walls:
            p[:, 0] = np.clip(p[:, 0], r, self.w - r)
            p[:, 1] = np.maximum(p[:, 1], -self.h)        # سقف بعيد حتى الدخان يطلع برا الكادر
        for cx, cy, cr in self.circles:
            d = p - np.array([cx, cy]); L = np.linalg.norm(d, axis=1) + 1e-9
            m = L < cr + r
            p[m] = np.array([cx, cy]) + d[m] / L[m][:, None] * (cr + r[m])[:, None]
        for x0, y0, x1, y1 in self.boxes:
            m = (p[:, 0] > x0 - r) & (p[:, 0] < x1 + r) & (p[:, 1] > y0 - r) & (p[:, 1] < y1 + r)
            if not m.any():
                continue
            q = p[m]; rr = r[m]
            dl, dr_, dt_, db = q[:, 0] - (x0 - rr), (x1 + rr) - q[:, 0], q[:, 1] - (y0 - rr), (y1 + rr) - q[:, 1]
            k = np.argmin(np.stack([dl, dr_, dt_, db], axis=1), axis=1)
            q[k == 0, 0] = (x0 - rr)[k == 0]; q[k == 1, 0] = (x1 + rr)[k == 1]
            q[k == 2, 1] = (y0 - rr)[k == 2]; q[k == 3, 1] = (y1 + rr)[k == 3]
            p[m] = q

    def _ground_friction(self, p, prev, vpred):
        if self.ground is None:
            return
        on = p[:, 1] >= self.ground - self.r - 0.5
        if not on.any():
            return
        f = np.clip(self.fric[on] * self.gf * 2, 0, 1)
        self.v[on, 0] *= (1 - f)
        hit = on & (prev[:, 1] < self.ground - self.r - 0.5) & (vpred[:, 1] > 0)   # لمسة جديدة: ارتداد
        self.v[hit, 1] = -vpred[hit, 1] * self.gb

    # ===== السوائل: PBF (Macklin & Müller 2013) =====
    def _fluid(self, p):
        idx = np.nonzero(self.fluid)[0]
        q = p[idx]; hh = self.fluid_h
        d = q[:, None, :] - q[None, :, :]
        r2 = (d ** 2).sum(-1)
        near = r2 < hh * hh
        poly6 = 4.0 / (math.pi * hh ** 8)
        W = np.where(near, poly6 * (hh * hh - r2) ** 3, 0.0)
        rho = W.sum(axis=1)
        if self.fluid_rho0 is None:
            self.fluid_rho0 = float(np.median(rho)) * 1.05
        rho0 = self.fluid_rho0
        r = np.sqrt(r2) + 1e-9
        spiky = -30.0 / (math.pi * hh ** 5)
        gmag = np.where(near & (r > 1e-6), spiky * (hh - r) ** 2, 0.0)
        grad = gmag[..., None] * d / r[..., None]                        # ∇W(pi - pj)
        C = rho / rho0 - 1
        g_i = grad.sum(axis=1) / rho0
        sumsq = (g_i ** 2).sum(-1) + ((grad / rho0) ** 2).sum(-1).sum(axis=1)
        lam = -C / (sumsq + 600.0 / rho0 ** 2 * 1e-3 + 1e-9)
        # ضغط مصطنع صغير (s_corr) يمنع التكتل
        wq = poly6 * (hh * hh - (0.2 * hh) ** 2) ** 3
        scorr = -0.0008 * (W / wq) ** 4
        dp = ((lam[:, None] + lam[None, :] + scorr)[..., None] * grad).sum(axis=1) / rho0
        dp = np.clip(dp, -hh * 0.3, hh * 0.3)
        p[idx] += dp

    def _xsph(self):
        idx = np.nonzero(self.fluid)[0]
        if len(idx) < 2:
            return
        q = self.x[idx]; hh = self.fluid_h
        d = q[:, None, :] - q[None, :, :]
        r2 = (d ** 2).sum(-1)
        W = np.where(r2 < hh * hh, (hh * hh - r2) ** 3, 0.0)
        W /= (W.sum(axis=1, keepdims=True) + 1e-9)
        vel = self.v[idx]
        self.v[idx] = vel + self.fluid_visc * 10 * (W @ vel - vel)

    # ===== حالة (للكاش والاستكمال) =====
    def state(self) -> dict:
        return {"t": self.t, "x": self.x.copy(), "v": self.v.copy(), "rho0": self.fluid_rho0}

    def restore(self, s: dict):
        self.t = float(s["t"]); self.x = np.array(s["x"], float); self.v = np.array(s["v"], float)
        if s.get("rho0") is not None:
            self.fluid_rho0 = float(s["rho0"])


def poly_area(q: np.ndarray) -> float:
    x, y = q[:, 0], q[:, 1]
    return 0.5 * float(np.dot(x, np.roll(y, -1)) - np.dot(y, np.roll(x, -1)))
