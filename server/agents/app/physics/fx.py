"""مؤثرات بالجسيمات: نار، دخان، ثلج، مطر، رمل متطاير، شرار، كونفيتي.

نظام منفصل عن قيود الأجسام (خفيف): كل جسيم عنده عمر وحجم ولون يتغير مع العمر. الدخان والنار يطوفون بالطفو ويتأثرون
بالرياح واضطراب ناعم؛ الثلج يترسب على الأرض ويتراكم؛ المطر يطشر نقاط من يضرب الأرض.
الفكرة مدروسة من smoke_splats/firex_gs/snowy_gs/rainy_gs بـ PhysStudio (Apache-2.0)، منفذة هنا كجسيمات 2D بسيطة.
"""
from __future__ import annotations

import math

import numpy as np

RAMPS = {
    "fire": [(0.0, (255, 250, 220)), (0.15, (255, 220, 90)), (0.4, (255, 140, 30)), (0.7, (215, 60, 20)), (1.0, (70, 50, 45))],
    "smoke": [(0.0, (120, 120, 120)), (1.0, (200, 200, 200))],
    "snow": [(0.0, (255, 255, 255)), (1.0, (240, 246, 255))],
    "rain": [(0.0, (120, 160, 220)), (1.0, (150, 185, 235))],
    "sand": [(0.0, (222, 190, 130)), (1.0, (200, 165, 105))],
    "spark": [(0.0, (255, 255, 200)), (0.5, (255, 200, 60)), (1.0, (230, 90, 20))],
    "confetti": [(0.0, (240, 80, 90)), (1.0, (240, 80, 90))],
}
CONFETTI = [(239, 71, 111), (255, 209, 102), (6, 214, 160), (17, 138, 178), (155, 93, 229)]


def ramp(kind: str, u: np.ndarray) -> np.ndarray:
    st = RAMPS.get(kind, RAMPS["smoke"])
    ts = np.array([s[0] for s in st]); cs = np.array([s[1] for s in st], float)
    return np.stack([np.interp(u, ts, cs[:, k]) for k in range(3)], axis=1)


class Emitter:
    """مصدر جسيمات. kind: fire | smoke | snow | rain | sand | spark | confetti."""

    def __init__(self, kind: str, x: float, y: float, w: float = 60, rate: float = 120, strength: float = 1.0,
                 t0: float = 0.0, t1: float = 1e9, seed: int = 7, size: float = 1.0):
        self.kind, self.x, self.y, self.w, self.rate, self.s = kind, x, y, w, rate, strength
        self.t0, self.t1, self.size = t0, t1, size
        self.rng = np.random.default_rng(seed)
        self.acc = 0.0


class FX:
    MAX = 2500

    def __init__(self, w: int = 1000, h: int = 1000, ground: float | None = 880.0):
        self.w, self.h, self.ground = w, h, ground
        self.x = np.zeros((0, 2)); self.v = np.zeros((0, 2)); self.age = np.zeros(0); self.life = np.ones(0)
        self.size = np.zeros(0); self.kind = np.zeros(0, dtype=object); self.col = np.zeros((0, 3))
        self.settled = np.zeros(0, dtype=bool)
        self.emitters: list[Emitter] = []
        self.snow_height = np.zeros(100)          # تراكم الثلج على الأرض (100 عمود)

    def add(self, e: Emitter):
        self.emitters.append(e)
        if e.kind in ("snow", "confetti") and e.t0 <= 0:
            # المشهد يبدي والثلج نازل أصلاً: نوزع دفعة على كل ارتفاع السما بدل ما يبدي من فوك بس
            n0 = len(self.x)
            self._spawn(e, int(e.rate * 4), 0.0)
            bottom = (self.ground or 880) - 20
            self.x[n0:, 1] = e.rng.uniform(e.y - 40, bottom, len(self.x) - n0)

    def _spawn(self, e: Emitter, n: int, t: float):
        if n <= 0 or len(self.x) >= self.MAX:
            return
        n = min(n, self.MAX - len(self.x))
        g = e.rng
        k = e.kind
        if k in ("snow", "rain", "confetti"):
            x = np.stack([g.uniform(e.x - e.w / 2, e.x + e.w / 2, n), g.uniform(e.y - 40, e.y, n)], axis=1)
        else:
            x = np.stack([e.x + g.normal(0, e.w / 4, n), e.y + g.normal(0, 4, n)], axis=1)
        if k == "fire":
            v = np.stack([g.normal(0, 30, n), -g.uniform(120, 260, n) * e.s], axis=1); life = g.uniform(0.5, 1.1, n); size = g.uniform(14, 26, n)
        elif k == "smoke":
            v = np.stack([g.normal(0, 20, n), -g.uniform(60, 120, n) * e.s], axis=1); life = g.uniform(1.8, 3.2, n); size = g.uniform(16, 26, n)
        elif k == "snow":
            v = np.stack([g.normal(0, 10, n), g.uniform(90, 150, n)], axis=1); life = np.full(n, 30.0); size = g.uniform(3, 7, n)
        elif k == "rain":
            v = np.stack([g.normal(0, 5, n), g.uniform(700, 900, n)], axis=1); life = np.full(n, 3.0); size = np.full(n, 2.5)
        elif k == "sand":
            v = np.stack([g.normal(0, 90, n) * e.s, -g.uniform(80, 220, n) * e.s], axis=1); life = g.uniform(1.5, 3, n); size = g.uniform(2, 4, n)
        elif k == "spark":
            a = g.uniform(0, 2 * math.pi, n); sp = g.uniform(150, 420, n) * e.s
            v = np.stack([np.cos(a) * sp, np.sin(a) * sp - 120], axis=1); life = g.uniform(0.3, 0.8, n); size = g.uniform(2, 4, n)
        else:  # confetti
            v = np.stack([g.normal(0, 40, n), g.uniform(60, 140, n)], axis=1); life = np.full(n, 8.0); size = g.uniform(5, 9, n)
        col = ramp(k, np.zeros(n)) if k != "confetti" else np.array([CONFETTI[i] for i in g.integers(0, len(CONFETTI), n)], float)
        self.x = np.vstack([self.x, x]); self.v = np.vstack([self.v, v]); self.age = np.concatenate([self.age, np.zeros(n)])
        self.life = np.concatenate([self.life, life]); self.size = np.concatenate([self.size, size * e.size])
        self.kind = np.concatenate([self.kind, np.full(n, k, dtype=object)]); self.col = np.vstack([self.col, col])
        self.settled = np.concatenate([self.settled, np.zeros(n, dtype=bool)])

    def step(self, dt: float, t: float, wind=None):
        for e in self.emitters:
            if e.t0 <= t <= e.t1:
                e.acc += e.rate * dt
                n = int(e.acc); e.acc -= n
                self._spawn(e, n, t)
        if not len(self.x):
            return
        k = self.kind
        fire, smoke, snow = k == "fire", k == "smoke", k == "snow"
        rain, sand, spark, conf = k == "rain", k == "sand", k == "spark", k == "confetti"
        live = ~self.settled
        a = np.zeros_like(self.x)
        a[fire | smoke, 1] -= np.where(fire[fire | smoke], 260.0, 90.0)        # طفو: الحار يصعد أسرع
        a[rain | sand | spark, 1] += 1200.0
        a[conf, 1] += 120.0
        # اضطراب: النار والدخان يتلولحون، الثلج والكونفيتي يتمايلون
        ph = self.x / 90.0
        turb = np.stack([np.sin(ph[:, 1] * 1.7 + t * 3.1) + np.sin(ph[:, 1] * 3.9 - t * 4.7), np.sin(ph[:, 0] * 2.1 - t * 2.3)], axis=1)
        amp = np.where(fire, 220, np.where(smoke, 120, np.where(snow | conf, 60, 0)))[:, None]
        a += turb * amp
        if wind is not None:
            wv = wind(self.x, t)
            coup = np.where(smoke | snow | conf, 1.6, np.where(fire, 0.9, np.where(rain | sand, 0.5, 0.3)))[:, None]
            a += coup * (wv - self.v) * 1.2
        self.v[live] += a[live] * dt
        self.v[smoke | fire] *= (1 - 0.8 * dt)
        self.x[live] += self.v[live] * dt
        self.age += dt
        u = np.clip(self.age / self.life, 0, 1)
        for kk in ("fire", "smoke", "spark", "sand"):
            m = k == kk
            if m.any():
                self.col[m] = ramp(kk, u[m])
        self.size[smoke] *= (1 + 0.45 * dt)          # الدخان يتوسع
        self.size[fire] *= (1 - 0.6 * dt)            # اللهب يصغر وهو يصعد
        if self.ground is not None:
            hitg = live & (self.x[:, 1] >= self.ground) & (snow | rain | sand | conf)
            if hitg.any():
                cols = np.clip((self.x[hitg, 0] / self.w * 100).astype(int), 0, 99)
                for c, kk in zip(cols, k[hitg]):
                    if kk == "snow":
                        self.snow_height[c] = min(self.snow_height[c] + 0.6, 60)
                sett = hitg & (snow | conf | sand)
                self.settled |= sett
                self.x[sett, 1] = self.ground - self.size[sett] * 0.5 - self.snow_height[np.clip((self.x[sett, 0] / self.w * 100).astype(int), 0, 99)] * 0.5
                rm = hitg & rain
                if rm.any():                          # طشة المطر: نقطتين صغار يطفرن
                    n = int(rm.sum())
                    rng = np.random.default_rng(int(t * 1000))
                    x = np.repeat(self.x[rm], 2, axis=0); x[:, 1] = self.ground - 2
                    v = np.stack([rng.normal(0, 70, 2 * n), -rng.uniform(80, 160, 2 * n)], axis=1)
                    self.age[rm] = self.life[rm] + 1   # النقطة الأصلية تنتهي
                    self.x = np.vstack([self.x, x]); self.v = np.vstack([self.v, v]); self.age = np.concatenate([self.age, np.zeros(2 * n)])
                    self.life = np.concatenate([self.life, np.full(2 * n, 0.25)]); self.size = np.concatenate([self.size, np.full(2 * n, 1.8)])
                    self.kind = np.concatenate([self.kind, np.full(2 * n, "spark_rain", dtype=object)])
                    self.col = np.vstack([self.col, np.tile([150, 185, 235], (2 * n, 1))]); self.settled = np.concatenate([self.settled, np.zeros(2 * n, dtype=bool)])
        sr = self.kind == "spark_rain"
        if sr.any():
            self.v[sr, 1] += 1200 * dt
        alive = (self.age < self.life) & (self.x[:, 1] > -200) & (self.x[:, 0] > -100) & (self.x[:, 0] < self.w + 100)
        if not alive.all():
            for name in ("x", "v", "age", "life", "size", "kind", "col", "settled"):
                setattr(self, name, getattr(self, name)[alive])

    def alpha(self) -> np.ndarray:
        u = np.clip(self.age / self.life, 0, 1)
        k = self.kind
        return np.where(k == "smoke", 0.55 * (1 - u) * np.minimum(1, u * 6 + 0.2),
               np.where(k == "fire", 0.9 * (1 - u ** 1.5), np.where(k == "spark", 1 - u, 1.0)))

    def state(self) -> dict:
        return {k: getattr(self, k).copy() for k in ("x", "v", "age", "life", "size", "kind", "col", "settled", "snow_height")}

    def restore(self, s: dict):
        for k, v in s.items():
            setattr(self, k, np.array(v, dtype=object if k == "kind" else None))
