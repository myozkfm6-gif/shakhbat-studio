"""المحاكاة: مسجّل (Recorder) + كاش يكمل من آخر لقطة + الفيزياء الكرتونية + التصدير (MP4/GIF/PNG/حركة/عظام/إطارات رسم).

الكاش بمجلد البيانات: physics/<id>/scene.json + frames.npz + snap_<frame>.pkl (لقطة كاملة كل 12 إطار).
الاستكمال: ينبني نفس المشهد (البناء حتمي)، ترجع آخر لقطة ≤ الإطار المطلوب، ويكمل منها بدون ما يعيد من الصفر.
"""
from __future__ import annotations

import copy
import io
import json
import math
import pickle
import shutil
import subprocess
import tempfile
import time
import uuid
from pathlib import Path

import numpy as np
from PIL import Image

from .render import Painter
from .systems import build

FORMAT = "shakhbat.physics.v1"
SNAP_EVERY = 12
MAX_SECONDS = 12.0


def default_scene() -> dict:
    return {"format": FORMAT, "name": "مشهد", "size": [1000, 1000], "fps": 24, "seconds": 4, "quality": "preview",
            "gravity": {"x": 0, "y": 1, "scale": 1}, "ground": {"y": 880, "friction": 0.6, "bounce": 0.15}, "walls": True,
            "wind": {"dir": [1, 0], "strength": 0, "gust": 0.3, "turbulence": 0.3}, "colliders": [], "forces": [], "objects": [],
            "cartoon": {"squash": 0.0, "stretch": 0.0, "hang": 0.0, "anticipation": 0.0, "smear": 0.0}, "background": "#F6F1E7", "debug": False}


def normalize(scene: dict) -> dict:
    s = default_scene()
    for k, v in (scene or {}).items():
        if isinstance(v, dict) and isinstance(s.get(k), dict):
            s[k] = {**s[k], **v}
        else:
            s[k] = v
    s["fps"] = int(max(6, min(30, s.get("fps", 24))))
    s["seconds"] = float(max(0.5, min(MAX_SECONDS, s.get("seconds", 4))))
    if len(s["objects"]) > 12:
        raise ValueError("الحد 12 جسم بالمشهد (السيرفر معالجين بس)")
    return s


class Simulation:
    def __init__(self, scene: dict, root: Path | None = None, sim_id: str | None = None):
        self.scene = normalize(scene)
        self.id = sim_id or uuid.uuid4().hex[:12]
        self.root = root
        self.world, self.fx, self.objs = build(copy.deepcopy(self.scene))
        self.X: list[np.ndarray] = []
        self.V: list[np.ndarray] = []
        self.F: list[dict] = []
        self.snaps: dict[int, bytes] = {}
        self.ms = 0

    @property
    def fps(self) -> int:
        return self.scene["fps"]

    def _record(self):
        self.X.append(self.world.x.astype(np.float32).copy())
        self.V.append(self.world.v.astype(np.float16).copy())
        f = self.fx
        self.F.append({"x": f.x.astype(np.float32).copy(), "v": f.v.astype(np.float32).copy(), "size": f.size.astype(np.float32).copy(),
                       "col": f.col.astype(np.uint8).copy(), "alpha": f.alpha().astype(np.float32), "kind": f.kind.copy(),
                       "snow_height": f.snow_height.copy()})

    def _snap(self, k: int):
        self.snaps[k] = pickle.dumps({"world": self.world.state(), "fx": self.fx.state(), "frame": k})

    def run(self, frames: int | None = None, on_progress=None) -> "Simulation":
        n = frames if frames is not None else int(round(self.scene["seconds"] * self.fps))
        t0 = time.monotonic()
        dt = 1.0 / self.fps
        if not self.X:
            self._record(); self._snap(0)
        for _ in range(n):
            self.world.step(dt)
            self.fx.step(dt, self.world.t, self.world.wind_at if self.world.wind["strength"] > 0 else None)
            self._record()
            k = len(self.X) - 1
            if k % SNAP_EVERY == 0:
                self._snap(k)
            if on_progress and k % 6 == 0:
                on_progress(k, n)
            if time.monotonic() - t0 > 240:
                raise TimeoutError("المحاكاة طولت أكثر من 4 دقايق؛ قلل الأجسام أو الثواني أو استعمل وضع المعاينة")
        self.ms += int((time.monotonic() - t0) * 1000)
        return self

    def resume_from(self, frame: int, extra: int, on_progress=None) -> "Simulation":
        """يكمل من لقطة الكاش (أقرب لقطة ≤ frame) بدل ما يعيد المحاكاة من البداية."""
        keys = sorted(k for k in self.snaps if k <= frame)
        if not keys:
            raise ValueError("ماكو لقطة بالكاش قبل هذا الإطار")
        k = keys[-1]
        st = pickle.loads(self.snaps[k])
        self.world.restore(st["world"]); self.fx.restore(st["fx"])
        self.X, self.F, self.V = self.X[:k + 1], self.F[:k + 1], self.V[:k + 1]
        self.snaps = {kk: v for kk, v in self.snaps.items() if kk <= k}
        total = (frame - k) + extra
        dt = 1.0 / self.fps
        t0 = time.monotonic()
        for _ in range(total):
            self.world.step(dt)
            self.fx.step(dt, self.world.t, self.world.wind_at if self.world.wind["strength"] > 0 else None)
            self._record()
            kk = len(self.X) - 1
            if kk % SNAP_EVERY == 0:
                self._snap(kk)
        self.ms += int((time.monotonic() - t0) * 1000)
        self.scene["seconds"] = round((len(self.X) - 1) / self.fps, 3)
        return self

    # ===== الكاش على القرص =====
    def save(self):
        if self.root is None:
            return
        d = self.root / self.id
        d.mkdir(parents=True, exist_ok=True)
        (d / "scene.json").write_text(json.dumps(self.scene, ensure_ascii=False))
        np.savez_compressed(d / "frames.npz", X=np.stack(self.X), V=np.stack(self.V))
        with open(d / "fx.pkl", "wb") as f:
            pickle.dump(self.F, f)
        for k, v in self.snaps.items():
            (d / f"snap_{k}.pkl").write_bytes(v)

    @classmethod
    def load(cls, root: Path, sim_id: str) -> "Simulation":
        d = root / sim_id
        if not (d / "scene.json").exists():
            raise FileNotFoundError(sim_id)
        s = cls(json.loads((d / "scene.json").read_text()), root, sim_id)
        z = np.load(d / "frames.npz"); s.X = list(z["X"]); s.V = list(z["V"]) if "V" in z else []
        with open(d / "fx.pkl", "rb") as f:
            s.F = pickle.load(f)
        for p in d.glob("snap_*.pkl"):
            s.snaps[int(p.stem.split("_")[1])] = p.read_bytes()
        return s

    # ===== الفيزياء الكرتونية: مط وعصر، تعليق بالقمة، تحضير، ومسحة حركة =====
    def cartoon_plan(self) -> tuple[list[int], list[dict]]:
        """يرجع ترتيب الإطارات (مع تكرار التعليق بالقمة وإطارات التحضير) وتشويه كل إطار لكل جسم كرتوني."""
        c = self.scene.get("cartoon") or {}
        sq, st, hang, ant, smear = (float(c.get(k, 0)) for k in ("squash", "stretch", "hang", "anticipation", "smear"))
        n = len(self.X)
        toons = [o for o in self.objs if len(o.idx) and (o.cartoon or (o.type in ("softbody", "rigid") and (sq or st)))]
        if not toons or not any((sq, st, hang, ant, smear)):
            return list(range(n)), [{} for _ in range(n)]
        gy = self.world.ground or 1e9
        deco = [{} for _ in range(n)]
        main = None
        for o in toons:
            cs = np.array([x[o.idx].mean(axis=0) for x in self.X])
            vel = np.gradient(cs, axis=0) * self.fps
            bottom = np.array([x[o.idx][:, 1].max() for x in self.X])
            if main is None:
                main = (o, cs, vel, bottom)
            impact = 0.0
            for i in range(n):
                v = vel[i]; sp = float(np.linalg.norm(v))
                if i > 0 and vel[i - 1][1] > 200 and v[1] <= 0 and bottom[i] > gy - 8:
                    impact = min(1.0, vel[i - 1][1] / 1400)            # لحظة الضربة: عصر قوي يتلاشى
                if impact > 0.02 and sq:
                    a = 1 + sq * 0.7 * impact
                    deco[i][o.id] = (np.array([cs[i][0], bottom[i]]), np.diag([a, 1 / a]))
                    impact *= 0.55
                elif st and sp > 250:
                    s_ = 1 + st * 0.5 * min(1.0, sp / 1600)
                    th = math.atan2(v[1], v[0]); R = np.array([[math.cos(th), -math.sin(th)], [math.sin(th), math.cos(th)]])
                    deco[i][o.id] = (cs[i], R @ np.diag([s_, 1 / s_]) @ R.T)
                if smear and sp > 700 and i >= 2:
                    deco[i].setdefault("_ghosts", []).append((o.id, [cs[i - 1] - cs[i], cs[i - 2] - cs[i]], smear))
        order = list(range(n))
        dout = [deco[i] for i in order]
        o, cs, vel, bottom = main
        if hang:   # تعليق بالقمة: الإطار الأعلى يتكرر (مثل الكرتون الكلاسيكي)
            for i in range(n - 2, 0, -1):
                if vel[i - 1][1] < 0 <= vel[i + 1][1] and bottom[i] < gy - 40:
                    rep = int(round(hang * 5))
                    pos = order.index(i)
                    order[pos:pos] = [i] * rep; dout[pos:pos] = [deco[i]] * rep
        if ant:    # تحضير: ينعصر ويتجمع قبل ما يتحرك
            k = int(round(ant * 8))
            pre_o, pre_d = [], []
            for j in range(k):
                u = math.sin(math.pi / 2 * (j + 1) / k)
                a = 1 + ant * 0.6 * u
                pre_o.append(0); pre_d.append({o.id: (np.array([cs[0][0], bottom[0]]), np.diag([a, 1 / a]))})
            order, dout = pre_o + order, pre_d + dout
        return order, dout

    # ===== الرسم والتصدير =====
    def painter(self, scale: float = 0.5, debug: bool | None = None) -> Painter:
        W, H = self.scene["size"][:2]
        return Painter(W, H, scale, self.scene.get("background", "#F6F1E7"), self.world.ground,
                       self.scene.get("debug", False) if debug is None else debug)

    def frames(self, scale: float = 0.5, debug: bool | None = None, limit: int | None = None):
        p = self.painter(scale, debug)
        order, deco = self.cartoon_plan()
        if limit:
            step = max(1, math.ceil(len(order) / limit)); sel = list(range(0, len(order), step))
        else:
            sel = range(len(order))
        for j in sel:
            i = order[j]
            if p.debug and i < len(self.V):
                self.world.v = self.V[i].astype(float)
            yield p.frame(self.X[i], self.objs, self.F[i], deco[j], self.world, i / self.fps)

    def png(self, frame: int = -1, scale: float = 0.6, debug: bool | None = None) -> bytes:
        p = self.painter(scale, debug)
        i = frame if frame >= 0 else len(self.X) - 1
        i = max(0, min(len(self.X) - 1, i))
        b = io.BytesIO(); p.frame(self.X[i], self.objs, self.F[i], {}, self.world, i / self.fps).save(b, "PNG")
        return b.getvalue()

    def mp4(self, scale: float = 0.5, debug: bool | None = None) -> bytes:
        if not shutil.which("ffmpeg"):
            raise RuntimeError("ffmpeg مو منصب")
        W, H = self.scene["size"][:2]
        w, h = int(W * scale) // 2 * 2, int(H * scale) // 2 * 2
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp) / "out.mp4"
            pr = subprocess.Popen(["ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{w}x{h}", "-r", str(self.fps),
                                   "-i", "-", "-c:v", "libx264", "-preset", "veryfast", "-pix_fmt", "yuv420p", "-movflags", "+faststart", str(out)],
                                  stdin=subprocess.PIPE)
            try:
                for im in self.frames(scale, debug):
                    pr.stdin.write(im.resize((w, h)).tobytes())
            finally:
                pr.stdin.close()
            if pr.wait(timeout=600) != 0:
                raise RuntimeError("ffmpeg فشل")
            return out.read_bytes()

    def gif(self, scale: float = 0.36, limit: int = 60) -> bytes:
        ims = [im.convert("P", palette=Image.ADAPTIVE, colors=96) for im in self.frames(scale, limit=limit)]
        b = io.BytesIO()
        step = max(1, math.ceil(len(self.X) / limit))
        ims[0].save(b, "GIF", save_all=True, append_images=ims[1:], duration=int(1000 * step / self.fps), loop=0, optimize=False)
        return b.getvalue()

    def motion(self, every: int = 1) -> dict:
        """بيانات الحركة: مواقع نقاط كل جسم لكل إطار (تنقرا بأي برنامج)."""
        objs = []
        for o in self.objs:
            if not len(o.idx):
                continue
            objs.append({"id": o.id, "type": o.type, "draw": o.draw,
                         "points": [np.round(x[o.idx], 1).tolist() for x in self.X[::every]],
                         "bones": [{"name": n, "from": int(np.nonzero(o.idx == a)[0][0]), "to": int(np.nonzero(o.idx == b)[0][0])} for n, a, b in o.bones]})
        return {"format": "shakhbat.physics.motion.v1", "fps": self.fps / every, "frames": len(self.X[::every]), "size": self.scene["size"], "objects": objs}

    def bones_rig(self) -> dict:
        """الفيزياء ← عظام: كل سلسلة (شعر، أذن، هيكل) تصير عظام بصيغة shakhbat-rig (Spine 4.2) وحركة اسمها physics.
        y لفوق بالعظام (عكس اللوحة)، والدوران بالدرجات نسبةً للأب."""
        bones, anim = [], {}
        fps = self.fps
        for o in self.objs:
            if not o.bones:
                continue
            ends = {b: n for n, a, b in o.bones}
            par = {n: ends.get(a) for n, a, b in o.bones}
            info = {n: (a, b) for n, a, b in o.bones}
            def wang(X, n):
                a, b = info[n]; d = X[b] - X[a]
                return math.degrees(math.atan2(-d[1], d[0])), float(np.hypot(*d))
            root = f"{o.id}_root"
            bones.append({"name": root, "parent": "root"} if bones else {"name": "root"})
            if bones[-1]["name"] == "root":
                bones.append({"name": root, "parent": "root"})
            X0 = self.X[0]
            for n, a, b in o.bones:
                p = par[n]
                ang0, ln = wang(X0, n)
                if p is None:
                    bones.append({"name": f"{o.id}.{n}", "parent": root, "x": round(float(X0[a][0]), 2), "y": round(float(-X0[a][1]), 2),
                                  "rotation": round(ang0, 3), "length": round(ln, 2)})
                else:
                    pa, plen = wang(X0, p)
                    bones.append({"name": f"{o.id}.{n}", "parent": f"{o.id}.{p}", "x": round(plen, 2), "rotation": round(ang0 - pa, 3), "length": round(ln, 2)})
                keys, tkeys = [], []
                for f, X in enumerate(self.X):
                    ang, _ = wang(X, n)
                    loc = ang - (wang(X, p)[0] if p else 0.0)
                    loc0 = ang0 - (wang(X0, p)[0] if p else 0.0)
                    dv = (loc - loc0 + 180) % 360 - 180
                    keys.append({"time": round(f / fps, 4), "value": round(dv, 3)})
                    if p is None:
                        tkeys.append({"time": round(f / fps, 4), "x": round(float(X[a][0] - X0[a][0]), 2), "y": round(float(-(X[a][1] - X0[a][1])), 2)})
                tl = {"rotate": keys}
                if tkeys:
                    tl["translate"] = tkeys
                anim[f"{o.id}.{n}"] = tl
        return {"skeleton": {"spine": "4.2.0", "fps": fps, "shakhbat": {"format": "shakhbat-rig", "source": "physics", "scene": self.scene.get("name")}},
                "bones": bones or [{"name": "root"}], "slots": [], "skins": [], "animations": {"physics": {"bones": anim}}}

    def drawing_actions(self, max_frames: int = 16) -> list[dict]:
        """الفيزياء ← إطارات 2D بمحرك الرسم: كل جسم طبقة، وكل إطار frame_new، فتنعدل ضربة ضربة."""
        acts: list[dict] = []
        n = len(self.X); step = max(1, math.ceil(n / max_frames))
        cl = lambda v: float(max(0.0, min(1000.0, round(float(v), 1))))
        P = lambda q: [[cl(a), cl(b)] for a, b in q]
        from .render import smooth_ring, smooth_open
        for fi, i in enumerate(range(0, n, step)):
            X = self.X[i]
            if fi:
                acts.append({"t": "frame_new"})
            for o in sorted(self.objs, key=lambda o: o.z):
                if not len(o.idx):
                    continue
                acts.append({"t": "part", "name": o.id[:30], "label": o.type})
                if o.draw in ("ring",):
                    q = smooth_ring(X[o.idx], 1)[:150]
                    acts.append({"t": "fill", "pts": P(q), "color": o.color})
                    acts += [{"t": "brush", "tool": "pen", "color": "#1A1A1A", "size": 5, "opacity": 1}, {"t": "line", "pts": P(q) + P(q[:1]), "closed": False, "taper": False}]
                elif o.draw == "mesh":
                    g = X[o.idx].reshape(o.rows, o.cols, 2)
                    edge = np.vstack([g[0, :], g[:, -1], g[-1, ::-1], g[::-1, 0]])[:150]
                    acts.append({"t": "fill", "pts": P(edge), "color": o.color})
                    acts += [{"t": "brush", "tool": "pen", "color": "#1A1A1A", "size": 5, "opacity": 1}, {"t": "line", "pts": P(edge) + P(edge[:1]), "closed": False, "taper": False}]
                elif o.draw in ("chains", "jiggle"):
                    if o.draw == "jiggle":
                        q = smooth_ring(X[np.array(o.meta["body"])], 1)
                        acts.append({"t": "fill", "pts": P(q), "color": o.color})
                    acts.append({"t": "brush", "tool": "marker", "color": o.color, "size": min(40, int(o.width * 1.6)), "opacity": 1})
                    for ch in o.chains:
                        acts.append({"t": "line", "pts": P(smooth_open(X[ch], 1)[:150]), "closed": False, "taper": True})
                elif o.draw == "skeleton":
                    acts.append({"t": "brush", "tool": "marker", "color": o.color, "size": 18, "opacity": 1})
                    for _, a, b in o.bones:
                        acts.append({"t": "line", "pts": P([X[a], X[b]]), "closed": False, "taper": False})
                    hx, hy = X[o.head]
                    acts.append({"t": "fill_ellipse", "cx": cl(hx), "cy": cl(hy), "rx": o.head_r, "ry": o.head_r, "color": "#F2C9A0"})
                elif o.draw == "muscle":
                    q = smooth_ring(X[np.array(o.meta["ring"])], 1)
                    acts.append({"t": "brush", "tool": "marker", "color": "#F2C9A0", "size": 26, "opacity": 1})
                    s_, e_, w_, _ = o.meta["arm"]
                    acts.append({"t": "line", "pts": P([X[s_], X[e_], X[w_]]), "closed": False, "taper": False})
                    acts.append({"t": "fill", "pts": P(q), "color": o.color})
                elif o.draw == "points":
                    sel = X[o.idx][:: max(1, len(o.idx) // 60)]
                    for x, y in sel:
                        acts.append({"t": "fill_ellipse", "cx": cl(x), "cy": cl(y), "rx": o.radius * 1.4, "ry": o.radius * 1.4, "color": o.color})
        return acts
