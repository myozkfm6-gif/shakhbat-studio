"""الأنظمة الـ14 لغرفة الفيزياء: كل نظام يبني أجسام بالعالم (جسيمات + قيود) ويرجع وصف رسمه.

كل جسم بالمشهد كائن JSON بنوع (type) ومادة (material) وموقع. الأنواع:
skeleton/ragdoll (عظام ومفاصل)، cloth/flag/cape (قماش)، hair (شعر)، softbody (جسم طري)، muscle (عضلة)، rigid (صلب)،
fluid (سائل)، wind (مستوى المشهد)، fire/smoke (نار ودخان)، particles (رمل/ثلج/مطر/كونفيتي/شرار)، cartoon_ball (كرتوني)،
jiggle (حركة ثانوية)، walker (تلامس أرضي ومشي)، crowd (عدة شخصيات).
"""
from __future__ import annotations

import math
from dataclasses import dataclass, field

import numpy as np

from .core import Pin, World
from .fx import FX, Emitter

# مكتبة المواد (محرر المواد يغير هذي القيم لكل جسم). compliance: كل ما يكبر يصير أطرى.
MATERIALS: dict[str, dict] = {
    "silk":    {"ar": "حرير",      "comp": 1e-6, "bend": 2e-4, "mass": 0.6, "drag": 1.6, "fric": 0.3, "color": "#C0395B"},
    "cotton":  {"ar": "قطن",       "comp": 5e-7, "bend": 6e-5, "mass": 0.8, "drag": 1.2, "fric": 0.5, "color": "#4D8FD6"},
    "denim":   {"ar": "جينز",      "comp": 3e-8, "bend": 2e-6, "mass": 1.2, "drag": 0.8, "fric": 0.7, "color": "#2F4E7A"},
    "leather": {"ar": "جلد",       "comp": 1e-8, "bend": 5e-7, "mass": 1.5, "drag": 0.6, "fric": 0.8, "color": "#7A4A2A"},
    "hair":    {"ar": "شعر ناعم",  "comp": 0.0,  "bend": 3e-5, "mass": 0.3, "drag": 1.4, "fric": 0.3, "color": "#3B2418"},
    "hair_stiff": {"ar": "شعر خشن", "comp": 0.0, "bend": 2e-6, "mass": 0.3, "drag": 1.0, "fric": 0.3, "color": "#1E1E1E"},
    "jelly":   {"ar": "جلي",       "comp": 4e-6, "bend": 0.0,  "mass": 1.0, "drag": 0.4, "fric": 0.4, "color": "#7BD389", "pressure": 1.0, "area_comp": 2e-3},
    "rubber":  {"ar": "مطاط",      "comp": 6e-7, "bend": 0.0,  "mass": 1.0, "drag": 0.3, "fric": 0.8, "color": "#E4572E", "pressure": 1.0, "area_comp": 2e-4, "bounce": 0.6},
    "flesh":   {"ar": "لحم وجلد",  "comp": 2e-6, "bend": 0.0,  "mass": 1.2, "drag": 0.3, "fric": 0.6, "color": "#F2B38B", "pressure": 1.0, "area_comp": 5e-4},
    "wood":    {"ar": "خشب",       "comp": 0.0,  "bend": 0.0,  "mass": 2.0, "drag": 0.2, "fric": 0.7, "color": "#B07D48"},
    "metal":   {"ar": "حديد",      "comp": 0.0,  "bend": 0.0,  "mass": 5.0, "drag": 0.1, "fric": 0.4, "color": "#8A939B"},
    "stone":   {"ar": "حجر",       "comp": 0.0,  "bend": 0.0,  "mass": 4.0, "drag": 0.1, "fric": 0.9, "color": "#7D7A75"},
    "water":   {"ar": "ماي",       "visc": 0.02, "mass": 1.0, "drag": 0.5, "fric": 0.1, "color": "#3A8DDE"},
    "honey":   {"ar": "عسل",       "visc": 0.35, "mass": 1.4, "drag": 0.2, "fric": 0.6, "color": "#E0A526"},
    "oil":     {"ar": "زيت",       "visc": 0.12, "mass": 0.9, "drag": 0.3, "fric": 0.2, "color": "#C9A227"},
    "sand":    {"ar": "رمل",       "mass": 1.0, "drag": 0.3, "fric": 1.0, "color": "#DDBB82"},
    "snow":    {"ar": "ثلج",       "mass": 0.5, "drag": 1.0, "fric": 0.9, "color": "#F4F8FF"},
    "cartoon": {"ar": "كرتوني نطاط", "comp": 1e-6, "bend": 0.0, "mass": 1.0, "drag": 0.2, "fric": 0.5, "color": "#FFB000", "pressure": 1.0, "area_comp": 3e-4, "bounce": 0.75},
}


@dataclass
class Obj:
    id: str
    type: str
    idx: np.ndarray
    draw: str                               # mesh | ring | chain | chains | points | skeleton | poly
    color: str = "#888888"
    line: str = "#1A1A1A"
    width: float = 4.0
    z: int = 0
    rows: int = 0
    cols: int = 0
    chains: list[np.ndarray] = field(default_factory=list)
    bones: list[tuple[str, int, int]] = field(default_factory=list)   # (اسم، من، الى) للفيزياء ← عظام
    head: int = -1
    head_r: float = 0.0
    radius: float = 6.0
    cartoon: bool = False
    face: bool = False
    meta: dict = field(default_factory=dict)


def mat(name: str | None, kind: str = "cloth") -> dict:
    default = {"cloth": "cotton", "hair": "hair", "soft": "jelly", "rigid": "wood", "fluid": "water", "particles": "sand"}[kind]
    m = dict(MATERIALS.get(name or default, MATERIALS[default]))
    return m


def _f(o: dict, k: str, d: float) -> float:
    try:
        return float(o.get(k, d))
    except (TypeError, ValueError):
        return d


class Builder:
    """يبني مشهد كامل. grp لكل جسم حتى يتصادم وية الأجسام الثانية بس."""

    def __init__(self, world: World, fx: FX):
        self.w, self.fx = world, fx
        self.objs: list[Obj] = []
        self._g = 1
        self.by_id: dict[str, Obj] = {}

    def grp(self) -> int:
        self._g += 1
        return self._g

    def put(self, o: Obj) -> Obj:
        self.objs.append(o); self.by_id[o.id] = o
        return o

    # ---------- القماش ----------
    def cloth(self, o: dict) -> Obj:
        m = {**mat(o.get("material"), "cloth"), **(o.get("params") or {})}
        x0, y0 = _f(o, "x", 350), _f(o, "y", 150)
        W, H = _f(o, "w", 300), _f(o, "h", 260)
        cols = int(max(4, min(22, _f(o, "cols", 14)))); rows = int(max(4, min(22, _f(o, "rows", 12))))
        xs, ys = np.linspace(0, W, cols), np.linspace(0, H, rows)
        if o.get("type") == "flag":
            pts = np.array([[x0 + x, y0 + y] for y in ys for x in xs])
        else:
            pts = np.array([[x0 - W / 2 + x, y0 + y] for y in ys for x in xs])
        g = self.grp()
        sp = min(W / (cols - 1), H / (rows - 1))
        idx = self.w.add(pts, mass=m["mass"], r=max(3, sp * 0.35), grp=g, drag=m["drag"], fric=m["fric"])
        I = lambda r, c: idx[r * cols + c]
        st, sh, bd = [], [], []
        for r in range(rows):
            for c in range(cols):
                if c + 1 < cols: st.append((I(r, c), I(r, c + 1)))
                if r + 1 < rows: st.append((I(r, c), I(r + 1, c)))
                if c + 1 < cols and r + 1 < rows: sh += [(I(r, c), I(r + 1, c + 1)), (I(r, c + 1), I(r + 1, c))]
                if c + 2 < cols: bd.append((I(r, c), I(r, c + 2)))
                if r + 2 < rows: bd.append((I(r, c), I(r + 2, c)))
        # القماش يقاوم المط بس، والانضغاط حر لحد حد معين ← يتجمع ويتكسر بدل ما يبقى لوح
        self.w.link(st, m["comp"], slack=0.72); self.w.link(sh, m["comp"] * 4, slack=0.6); self.w.link(bd, m["bend"], slack=0.35)
        tris = []
        for r in range(rows - 1):
            for c in range(cols - 1):
                tris += [(I(r, c), I(r, c + 1), I(r + 1, c)), (I(r, c + 1), I(r + 1, c + 1), I(r + 1, c))]
        self.w.add_aero(tris, _f(o, "aero", m.get("aero", 1.0)))
        pin = o.get("pin", "left" if o.get("type") == "flag" else "top")
        tgt = self.by_id.get(str(o.get("attach", "")))
        if pin == "top":
            for c in range(cols):
                self._pin(I(0, c), tgt)
        elif pin == "corners":
            self._pin(I(0, 0), tgt); self._pin(I(0, cols - 1), tgt)
        elif pin == "left":
            for r in range(rows):
                self._pin(I(r, 0), tgt)
        if o.get("type") == "flag":
            self.w.boxes.append((x0 - 14, y0 - 10, x0 - 4, self.w.ground or 900))
        return self.put(Obj(str(o.get("id", f"cloth{g}")), "cloth", idx, "mesh", o.get("color", m["color"]), z=int(_f(o, "z", 2)),
                            rows=rows, cols=cols, radius=sp * 0.35, meta={"pole": o.get("type") == "flag", "x0": x0, "y0": y0,
                                                                         "cell_area": float(W / (cols - 1) * H / (rows - 1))}))

    def _pin(self, i: int, tgt: Obj | None):
        if tgt is not None and len(tgt.idx):
            # يلحق أقرب جسيم بالجسم المرتبط (كاب على كتف، شعر على راس)
            d = np.linalg.norm(self.w.x[tgt.idx] - self.w.x[i], axis=1)
            j = int(tgt.idx[int(np.argmin(d))])
            off = self.w.x[i] - self.w.x[j]
            self.w.pin(Pin(int(i), "follow", target=j, offset=(float(off[0]), float(off[1]))))
        else:
            self.w.pin(Pin(int(i), "fixed", pos=(float(self.w.x[i, 0]), float(self.w.x[i, 1]))))
            self.w.wi[i] = 0.0

    # ---------- الشعر ----------
    def hair(self, o: dict) -> Obj:
        m = {**mat(o.get("material"), "hair"), **(o.get("params") or {})}
        n = int(max(1, min(40, _f(o, "strands", 14)))); segs = int(max(3, min(16, _f(o, "segments", 9))))
        L = _f(o, "length", 220); spread = _f(o, "spread", 120); curl = _f(o, "curl", 0.0)
        x0, y0 = _f(o, "x", 500), _f(o, "y", 250)
        tgt = self.by_id.get(str(o.get("attach", "")))
        g = self.grp(); chains = []; allidx = []
        for s in range(n):
            a = -math.pi / 2 + (s / max(1, n - 1) - 0.5) * math.radians(spread) if n > 1 else -math.pi / 2
            rx, ry = x0 + math.cos(a) * 40, y0 + math.sin(a) * 30
            pts = []
            for k in range(segs + 1):
                u = k / segs
                side = 1 if rx >= x0 else -1
                pts.append([rx + side * u * 30 + curl * 14 * math.sin(u * 9 + s), ry + u * L])
            idx = self.w.add(pts, mass=m["mass"], r=3, grp=g, collide=False, drag=m["drag"], fric=m["fric"])
            self.w.link(list(zip(idx[:-1], idx[1:])), 0.0)
            self.w.link(list(zip(idx[:-2], idx[2:])), m["bend"])
            if len(idx) > 3:
                self.w.link(list(zip(idx[:-3], idx[3:])), m["bend"] * 8)
            self._pin(int(idx[0]), tgt)
            self._pin(int(idx[1]), tgt)     # جذرين: الخصلة تطلع بزاوية من الراس مو مفصل حر
            chains.append(idx); allidx.append(idx)
        idx = np.concatenate(allidx)
        bones = [(f"hair{s}_{k}", int(c[k]), int(c[k + 1])) for s, c in enumerate(chains) for k in range(len(c) - 1)]
        return self.put(Obj(str(o.get("id", f"hair{g}")), "hair", idx, "chains", o.get("color", m["color"]), width=_f(o, "thickness", 5),
                            z=int(_f(o, "z", 3)), chains=chains, bones=bones))

    # ---------- الجسم الطري / الكرتوني ----------
    def softbody(self, o: dict, cartoon: bool = False) -> Obj:
        m = {**mat(o.get("material") or ("cartoon" if cartoon else None), "soft"), **(o.get("params") or {})}
        cx, cy, R = _f(o, "x", 500), _f(o, "y", 300), _f(o, "r", 80)
        n = int(max(10, min(40, _f(o, "points", 24))))
        sx = _f(o, "sx", 1.0)
        ang = np.linspace(0, 2 * math.pi, n, endpoint=False)
        pts = np.stack([cx + R * sx * np.cos(ang), cy + R * np.sin(ang)], axis=1)
        g = self.grp()
        vel = (_f(o, "vx", 0), _f(o, "vy", 0))
        idx = self.w.add(pts, mass=m["mass"], r=max(5, R * 2 * math.pi / n * 0.45), grp=g, drag=m["drag"], fric=m["fric"], vel=vel)
        ring = list(zip(idx, np.roll(idx, -1)))
        self.w.link(ring, m["comp"]); self.w.link(list(zip(idx, np.roll(idx, -2))), m["comp"] * 3)
        self.w.area(idx, m.get("area_comp", 1e-3), m.get("pressure", 1.0))
        if o.get("shape_k"):
            self.w.shape(idx, _f(o, "shape_k", 0.05))   # يرجع لشكله (طري بس مو عجينة)
        if m.get("bounce"):
            self.w.gb = max(self.w.gb, m["bounce"])
        return self.put(Obj(str(o.get("id", f"soft{g}")), "cartoon_ball" if cartoon else "softbody", idx, "ring", o.get("color", m["color"]),
                            z=int(_f(o, "z", 1)), cartoon=cartoon or bool(o.get("cartoon")), face=bool(o.get("face", True)), radius=R))

    # ---------- الصلب ----------
    def rigid(self, o: dict) -> Obj:
        m = {**mat(o.get("material"), "rigid"), **(o.get("params") or {})}
        cx, cy, s = _f(o, "x", 500), _f(o, "y", 200), _f(o, "size", 90)
        shape = o.get("shape", "box"); rot = math.radians(_f(o, "angle", 0))
        if shape == "circle":
            n = 18; a = np.linspace(0, 2 * math.pi, n, endpoint=False); poly = np.stack([np.cos(a), np.sin(a)], axis=1) * s / 2
        elif shape == "triangle":
            poly = np.array([[0, -0.6], [0.55, 0.4], [-0.55, 0.4]]) * s
        else:
            hw, hh = s / 2 * _f(o, "aspect", 1.0), s / 2
            poly = np.array([[-hw, -hh], [hw, -hh], [hw, hh], [-hw, hh]])
        # نقاط على الحواف كل ~14 بكسل حتى ما يعبر جسم من خلال جسم
        pts = []
        for a, b in zip(poly, np.roll(poly, -1, axis=0)):
            k = max(1, int(np.linalg.norm(b - a) / 14))
            pts += [a + (b - a) * (i / k) for i in range(k)]
        pts = np.array(pts)
        R = np.array([[math.cos(rot), -math.sin(rot)], [math.sin(rot), math.cos(rot)]])
        pts = pts @ R.T + np.array([cx, cy])
        g = self.grp()
        idx = self.w.add(pts, mass=m["mass"], r=7, grp=g, drag=m["drag"], fric=m["fric"], vel=(_f(o, "vx", 0), _f(o, "vy", 0)))
        if o.get("static"):
            self.w.wi[idx] = 0.0
        else:
            self.w.shape(idx, 1.0)
        return self.put(Obj(str(o.get("id", f"rigid{g}")), "rigid", idx, "ring", o.get("color", m["color"]), z=int(_f(o, "z", 1)), meta={"shape": shape}))

    # ---------- السائل ----------
    def fluid(self, o: dict) -> Obj:
        m = {**mat(o.get("material"), "fluid"), **(o.get("params") or {})}
        x0, y0, W, H = _f(o, "x", 380), _f(o, "y", 200), _f(o, "w", 220), _f(o, "h", 200)
        sp = _f(o, "spacing", 18)
        xs, ys = np.arange(0, W, sp), np.arange(0, H, sp)
        pts = np.array([[x0 + x + (sp / 2 if int(y / sp) % 2 else 0), y0 + y] for y in ys for x in xs])
        pts = pts[:320]                                  # سقف حتى يبقى خفيف على معالجين
        idx = self.w.add(pts, mass=m["mass"], r=sp * 0.48, grp=-1, fluid=True, drag=m["drag"], fric=m["fric"], vel=(_f(o, "vx", 0), _f(o, "vy", 0)))
        self.w.fluid_h = sp * 1.7
        self.w.fluid_visc = m.get("visc", 0.02)
        return self.put(Obj(str(o.get("id", "fluid")), "fluid", idx, "points", o.get("color", m["color"]), z=int(_f(o, "z", 0)), radius=sp * 0.6))

    # ---------- الرمل الحبيبي (يتكوم) ----------
    def granular(self, o: dict) -> Obj:
        m = {**mat(o.get("material") or "sand", "particles"), **(o.get("params") or {})}
        x0, y0, W, H = _f(o, "x", 420), _f(o, "y", 120), _f(o, "w", 160), _f(o, "h", 200)
        sp = 13
        rng = np.random.default_rng(3)
        pts = np.array([[x0 + x + rng.uniform(-0.4, 0.4), y0 + y] for y in np.arange(0, H, sp) for x in np.arange(0, W, sp)])[:400]
        idx = self.w.add(pts, mass=m["mass"], r=6.0, grp=-1, drag=m["drag"], fric=m["fric"], granular=True)
        return self.put(Obj(str(o.get("id", "sand")), "particles", idx, "points", o.get("color", m["color"]), z=int(_f(o, "z", 0)), radius=6.5,
                            meta={"granular": True}))

    # ---------- المؤثرات ----------
    def emitter(self, o: dict) -> Obj:
        kind = o.get("kind") or {"fire": "fire", "smoke": "smoke"}.get(o.get("type"), "snow")
        full = kind in ("snow", "rain", "confetti")
        e = Emitter(kind, _f(o, "x", 500), _f(o, "y", -10 if full else 820), _f(o, "w", 1000 if full else 70),
                    _f(o, "rate", {"fire": 140, "smoke": 40, "snow": 90, "rain": 260, "sand": 120, "spark": 200, "confetti": 70}.get(kind, 80)),
                    _f(o, "strength", 1.0), _f(o, "t0", 0.0), _f(o, "t1", 1e9), size=_f(o, "size", 1.0))
        self.fx.add(e)
        if kind == "fire" and o.get("smoke", True):
            self.fx.add(Emitter("smoke", e.x, e.y - 90, e.w * 0.6, 22, 0.8, e.t0, e.t1, seed=11))
        return self.put(Obj(str(o.get("id", kind)), kind, np.zeros(0, dtype=int), "fx", meta={"emitter": kind, "x": e.x, "y": e.y}))

    # ---------- الهيكل العظمي (مشي بتلامس أرضي، أو راكدول) ----------
    def skeleton(self, o: dict, walk: bool) -> Obj:
        s = _f(o, "scale", 1.0)
        x0 = _f(o, "x", 250); gy = self.w.ground or 880
        hip = gy - 175 * s
        P = [x0, hip]; C = [x0, hip - 120 * s]; Hd = [x0, hip - 175 * s]
        KL, FL = [x0 + 12 * s, hip + 85 * s], [x0, gy - 8]
        KR, FR = [x0 + 12 * s, hip + 85 * s], [x0, gy - 8]
        EL, WL = [x0 - 12 * s, C[1] + 65 * s], [x0 - 6 * s, C[1] + 125 * s]
        ER, WR = [x0 + 12 * s, C[1] + 65 * s], [x0 + 6 * s, C[1] + 125 * s]
        g = self.grp()
        names = ["pelvis", "chest", "head", "knee_l", "foot_l", "knee_r", "foot_r", "elbow_l", "hand_l", "elbow_r", "hand_r"]
        pts = [P, C, Hd, KL, FL, KR, FR, EL, WL, ER, WR]
        if not walk:   # راكدول: يبدي مايل ومرفوع حتى يطيح ويتقلب
            rot = math.radians(_f(o, "tilt", 25)); c0 = np.array(P)
            R = np.array([[math.cos(rot), -math.sin(rot)], [math.sin(rot), math.cos(rot)]])
            pts = [list((np.array(p) - c0) @ R.T + c0 - np.array([0, _f(o, "drop", 250)])) for p in pts]
        idx = self.w.add(pts, mass=1.0, r=9 * s, grp=g, drag=0.2, fric=0.9, vel=(_f(o, "vx", 0), _f(o, "vy", 0)))
        I = dict(zip(names, idx))
        self.w.r[I["head"]] = 30 * s
        bones = [("spine", "pelvis", "chest"), ("neck", "chest", "head"), ("thigh_l", "pelvis", "knee_l"), ("shin_l", "knee_l", "foot_l"),
                 ("thigh_r", "pelvis", "knee_r"), ("shin_r", "knee_r", "foot_r"), ("upper_l", "chest", "elbow_l"), ("fore_l", "elbow_l", "hand_l"),
                 ("upper_r", "chest", "elbow_r"), ("fore_r", "elbow_r", "hand_r")]
        self.w.link([(I[a], I[b]) for _, a, b in bones], 0.0)
        self.w.link([(I["head"], I["pelvis"])], 1e-6)                 # جذع شبه صلب
        # حدود المفاصل: الركبة تنثني لقدام بس، والكوع لجهة وحدة (زاوية عند الوسط)
        for kn, ft in (("knee_l", "foot_l"), ("knee_r", "foot_r")):
            self.w.angles.append((I["pelvis"], I[kn], I[ft], -math.pi, -math.radians(35)))
        for el, hd in (("elbow_l", "hand_l"), ("elbow_r", "hand_r")):
            self.w.angles.append((I["chest"], I[el], I[hd], math.radians(30), math.pi))
        meta = {"names": {k: int(v) for k, v in I.items()}, "walk": walk}
        if walk:
            self._walk(I, o, s, x0, hip, gy, meta)
        return self.put(Obj(str(o.get("id", f"char{g}")), "walker" if walk else "ragdoll", idx, "skeleton", o.get("color", "#2D2A32"),
                            width=10 * s, z=int(_f(o, "z", 4)), head=int(I["head"]), head_r=30 * s,
                            bones=[(n, int(I[a]), int(I[b])) for n, a, b in bones], meta=meta))

    def _walk(self, I, o, s, x0, hip, gy, meta):
        speed = _f(o, "speed", 140) * s; T = _f(o, "period", 1.0); stance = 0.6
        stride = speed * T * stance
        lift = 34 * s
        bob = 7 * s
        px = lambda t: x0 + speed * t
        py = lambda t: hip - bob * abs(math.sin(math.pi * t / (T / 2)))
        self.w.pin(Pin(int(I["pelvis"]), "func", fn=lambda t: (px(t), py(t))))
        self.w.pin(Pin(int(I["chest"]), "func", fn=lambda t: (px(t) + 6 * s, py(t) - 120 * s)))
        self.w.pin(Pin(int(I["head"]), "func", fn=lambda t: (px(t) + 9 * s, py(t) - 175 * s)))

        def foot(off):
            def f(t):
                u = ((t / T) + off) % 1.0
                if u < stance:                                  # ثابت بالأرض: قفل القدم
                    rel = stride / 2 - stride * (u / stance)
                    return px(t) + rel, gy - 8
                v = (u - stance) / (1 - stance)
                v2 = v * v * (3 - 2 * v)
                return px(t) - stride / 2 + stride * v2, gy - 8 - lift * math.sin(math.pi * v)
            return f
        for nm, off in (("foot_l", 0.0), ("foot_r", 0.5)):
            fn = foot(off)
            self.w.pin(Pin(int(I[nm]), "func", fn=fn))
            self.w.x[int(I[nm])] = fn(0.0)           # يبدي من وضع الدورة نفسه، بدون قفزة بأول إطار
        for nm, fn in (("pelvis", lambda t: (px(t), py(t))),):
            self.w.x[int(I[nm])] = fn(0.0)
        meta.update({"speed": speed, "period": T, "stance": stance, "stride": stride})

    # ---------- العضلة ----------
    def muscle(self, o: dict) -> Obj:
        x0, y0 = _f(o, "x", 360), _f(o, "y", 300)
        L1, L2 = _f(o, "upper", 200), _f(o, "fore", 190)
        g = self.grp()
        b0 = math.radians(20)                          # الساعد مثني شوية بالبداية (من الاستقامة التامة ما يعرف يا جهة ينثني)
        S, E = [x0, y0], [x0 + L1, y0]
        W_ = [x0 + L1 + L2 * math.cos(b0), y0 - L2 * math.sin(b0)]
        A = [x0 + L1 + 45 * math.cos(b0), y0 - 45 * math.sin(b0)]   # نقطة ربط الوتر على الساعد
        idx = self.w.add([S, E, W_, A], mass=1.0, r=8, grp=g, collide=False, drag=0.1, gscale=0.15)
        s_, e_, w_, a_ = (int(i) for i in idx)
        self.w.wi[s_] = 0.0; self.w.pin(Pin(s_, "fixed", pos=tuple(S)))
        self.w.wi[e_] = 0.0; self.w.pin(Pin(e_, "fixed", pos=tuple(E)))      # الكوع ثابت والساعد يدور حوله
        self.w.wi[w_] = 0.4
        self.w.link([(e_, w_), (e_, a_), (w_, a_), (s_, e_)], 0.0)
        # ألياف العضلة: من الكتف لنقطة الوتر، تنقبض حسب منحنى التفعيل
        act_id = len(self.w.activation) + 1
        self.w.link([(s_, a_)], 2e-5, act=act_id, fac=_f(o, "contraction", 0.38))
        keys = o.get("activation") or [[0, 0], [0.6, 0], [1.4, 1], [2.4, 1], [3.2, 0], [4, 0]]
        ks = [(float(a), float(b)) for a, b in keys]
        self.w.activation[act_id] = lambda t, ks=ks: float(np.interp(t, [k[0] for k in ks], [k[1] for k in ks]))
        self.w.angles.append((s_, e_, w_, math.radians(25), math.pi))
        # بطن العضلة: حلقة تحافظ على مساحتها، طرفيها ملزوقين بالكتف والوتر ← تنتفخ من تنقبض
        n = 16; c = (np.array(S) + np.array(A)) / 2; Lm = np.linalg.norm(np.array(A) - np.array(S)) / 2; th = _f(o, "thickness", 34)
        ang = np.linspace(0, 2 * math.pi, n, endpoint=False)
        ring = np.stack([c[0] + Lm * np.cos(ang), c[1] - 20 + th * np.sin(ang)], axis=1)
        ridx = self.w.add(ring, mass=0.3, r=5, grp=g, collide=False, drag=0.1, gscale=0.0)
        self.w.link(list(zip(ridx, np.roll(ridx, -1))), 1e-6)
        self.w.area(ridx, 1e-4, 1.0)
        for end, tgt in ((n // 2, s_), (0, a_)):       # ang=π (يسار) عند الكتف، ang=0 (يمين) عند الوتر
            off = self.w.x[ridx[end]] - self.w.x[tgt]
            self.w.pin(Pin(int(ridx[end]), "follow", target=int(tgt), offset=(float(off[0]), float(off[1]))))
        self.w.link([(int(ridx[k]), a_) for k in (1, n - 1)] + [(int(ridx[k]), s_) for k in (n // 2 - 1, n // 2 + 1)], 1e-5)
        allidx = np.concatenate([idx, ridx])
        return self.put(Obj(str(o.get("id", "arm")), "muscle", allidx, "muscle", o.get("color", "#E07A5F"), z=2,
                            bones=[("upper", s_, e_), ("fore", e_, w_)], meta={"ring": ridx.tolist(), "arm": [s_, e_, w_, a_], "act": act_id}))

    # ---------- حركة ثانوية: جسم يتحرك بمسار، وآذان وذيل وبطن تلحقه ----------
    def jiggle(self, o: dict) -> Obj:
        x0, y0, R = _f(o, "x", 300), _f(o, "y", 520), _f(o, "r", 70)
        ears = bool(o.get("ears", True)); tail_on = bool(o.get("tail", True))
        keys = o.get("path") or [[0, x0, y0], [0.7, x0 + 160, y0 - 160], [1.4, x0 + 320, y0], [2.1, x0 + 480, y0 - 160], [2.8, x0 + 640, y0], [4, x0 + 640, y0]]
        n = 16; ang = np.linspace(0, 2 * math.pi, n, endpoint=False)
        g = self.grp()
        body = self.w.add(np.stack([x0 + R * np.cos(ang), y0 + R * np.sin(ang)], axis=1), mass=1, r=6, grp=g, collide=False)
        offs = self.w.x[body] - np.array([x0, y0])
        for i, off in zip(body, offs):   # الجسم الرئيسي مسوق بالمسار (حركة أساسية)
            self.w.pin(Pin(int(i), "path", keys=[(float(t), float(x) + off[0], float(y) + off[1]) for t, x, y in keys]))
            self.w.wi[i] = 0.0
        chains = []
        for side in ((-1, 1) if ears else ()):            # أذنين طوال ترتد بعد كل وقفة
            root = body[(n * 3 // 4 + side * 2) % n]
            pts = [[self.w.x[root, 0] + side * 6 * k, self.w.x[root, 1] - 22 * k] for k in range(7)]
            ear = self.w.add(pts, mass=0.4, r=3, grp=g, collide=False, drag=0.8)
            self.w.link(list(zip(ear[:-1], ear[1:])), 0.0); self.w.link(list(zip(ear[:-2], ear[2:])), 2e-5)
            for k in (0, 1):
                off = self.w.x[ear[k]] - self.w.x[root]
                self.w.pin(Pin(int(ear[k]), "follow", target=int(root), offset=(float(off[0]), float(off[1]))))
            chains.append(ear)
        if tail_on:
            troot = body[0]
            pts = [[self.w.x[troot, 0] + 20 * k, self.w.x[troot, 1] + 4 * k] for k in range(8)]
            tail = self.w.add(pts, mass=0.4, r=3, grp=g, collide=False, drag=0.6)
            self.w.link(list(zip(tail[:-1], tail[1:])), 0.0); self.w.link(list(zip(tail[:-2], tail[2:])), 8e-5)
            for k in (0, 1):
                off = self.w.x[tail[k]] - self.w.x[troot]
                self.w.pin(Pin(int(tail[k]), "follow", target=int(troot), offset=(float(off[0]), float(off[1]))))
            chains.append(tail)
        allidx = np.concatenate([body] + chains)
        if not chains:
            chains = []
        return self.put(Obj(str(o.get("id", "critter")), "jiggle", allidx, "jiggle", o.get("color", "#9B5DE5"), z=3, chains=chains, radius=R,
                            meta={"body": body.tolist()}, bones=[(f"ear{s}_{k}", int(c[k]), int(c[k + 1])) for s, c in enumerate(chains) for k in range(len(c) - 1)]))


def build(scene: dict) -> tuple[World, FX, list[Obj]]:
    """مشهد JSON ← عالم فيزياء + مؤثرات + أجسام للرسم."""
    W, H = (scene.get("size") or [1000, 1000])[:2]
    g = scene.get("gravity") or {}
    gr = scene.get("ground", {"y": 880})
    q = scene.get("quality", "preview")
    world = World(int(W), int(H), gravity=(float(g.get("x", 0)), float(g.get("y", 1))), g_scale=float(g.get("scale", 1.0)),
                  ground=None if gr is None else float(gr.get("y", 880)), ground_friction=float((gr or {}).get("friction", 0.6)),
                  ground_bounce=float((gr or {}).get("bounce", 0.15)), walls=bool(scene.get("walls", True)),
                  substeps=6 if q == "preview" else 12, iters=2 if q == "preview" else 4)
    wd = scene.get("wind") or {}
    world.wind = {"dir": tuple(wd.get("dir", (1, 0))), "strength": float(wd.get("strength", 0)), "gust": float(wd.get("gust", 0.3)),
                  "turbulence": float(wd.get("turbulence", 0.3))}
    fx = FX(int(W), int(H), world.ground)
    b = Builder(world, fx)
    for c in scene.get("colliders") or []:
        if c.get("type") == "circle":
            world.circles.append((float(c["x"]), float(c["y"]), float(c["r"])))
        elif c.get("type") == "box":
            world.boxes.append((float(c["x0"]), float(c["y0"]), float(c["x1"]), float(c["y1"])))
    from .core import Force
    for f in scene.get("forces") or []:
        world.forces.append(Force(str(f.get("type", "push")), float(f.get("x", 500)), float(f.get("y", 500)), float(f.get("r", 200)),
                                  float(f.get("strength", 30)), float(f.get("t0", 0)), float(f.get("t1", 0.3))))
    # الأجسام الي غيرها يتعلق بيها (شخصية) تنبنى أول
    objs = sorted(scene.get("objects") or [], key=lambda o: 0 if o.get("type") in ("walker", "ragdoll", "skeleton", "softbody", "rigid", "jiggle") else 1)
    for o in objs:
        t = o.get("type")
        if t in ("cloth", "flag", "cape"): b.cloth(o)
        elif t == "hair": b.hair(o)
        elif t == "softbody": b.softbody(o)
        elif t == "cartoon_ball": b.softbody(o, cartoon=True)
        elif t == "rigid": b.rigid(o)
        elif t == "fluid": b.fluid(o)
        elif t == "sand": b.granular(o)
        elif t in ("fire", "smoke", "particles"): b.emitter(o)
        elif t == "walker": b.skeleton(o, walk=True)
        elif t in ("ragdoll", "skeleton"): b.skeleton(o, walk=False)
        elif t == "muscle": b.muscle(o)
        elif t == "jiggle": b.jiggle(o)
        elif t == "crowd":
            for k in range(int(_f(o, "count", 3))):
                b.softbody({"id": f"{o.get('id', 'crowd')}{k}", "x": 200 + k * 280, "y": 300 - k * 60, "r": 70 - k * 6,
                            "vx": (1 if k % 2 == 0 else -1) * 260, "vy": -200, "material": o.get("material", "jelly"),
                            "color": ["#7BD389", "#F28482", "#84A59D", "#F6BD60"][k % 4], "shape_k": 0.03})
        else:
            raise ValueError(f"نوع جسم «{t}» مو معروف")
    return world, fx, b.objs
