"""خدمة غرفة الفيزياء: تشغيل المحاكاة بطابور، الكاش على القرص، والمخرجات (MP4/PNG/GIF/حركة/عظام/إطارات رسم).

وضعين:
- preview (معاينة خفيفة): دقة 0.4، أقصى 15 إطار/ث، ومدة ≤ 6 ث ← سريع على سيرفر معالجين.
- full (كاملة): دقة 0.7 وإطارات المشهد نفسها.
"""
from __future__ import annotations

import base64
import re
import shutil
import time
from pathlib import Path

from . import presets
from .sim import Simulation, normalize

ID_RX = re.compile(r"^[0-9a-f]{12}$")
KEEP = 40


def root(data_dir: str) -> Path:
    p = Path(data_dir) / "physics"
    p.mkdir(parents=True, exist_ok=True)
    return p


def _prune(r: Path):
    dirs = sorted((d for d in r.iterdir() if d.is_dir()), key=lambda d: d.stat().st_mtime)
    for d in dirs[:-KEEP]:
        shutil.rmtree(d, ignore_errors=True)


def prepare(scene: dict | None, preset_id: str | None, quality: str | None) -> dict:
    if scene is None and not preset_id:
        raise ValueError("لازم scene أو preset")
    s = normalize(scene if scene is not None else presets.preset(preset_id))
    if quality in ("preview", "full"):
        s["quality"] = quality
    if s.get("quality", "preview") == "preview":
        s["fps"] = min(s["fps"], 15)
        s["seconds"] = min(s["seconds"], 6.0)
    return s


def scale_for(scene: dict, scale: float | None) -> float:
    if scale:
        return float(max(0.2, min(1.0, scale)))
    return 0.4 if scene.get("quality", "preview") == "preview" else 0.7


def run(scene: dict, data_dir: str) -> Simulation:
    r = root(data_dir)
    sim = Simulation(scene, r).run()
    sim.save()
    _prune(r)
    return sim


def load(sim_id: str, data_dir: str) -> Simulation:
    if not ID_RX.match(sim_id or ""):
        raise ValueError("معرف محاكاة غلط")
    return Simulation.load(root(data_dir), sim_id)


def resume(sim_id: str, frame: int | None, extra_seconds: float, data_dir: str) -> Simulation:
    sim = load(sim_id, data_dir)
    last = len(sim.X) - 1
    frame = last if frame is None else int(max(0, min(last, frame)))
    extra = int(round(max(0.0, min(8.0, extra_seconds)) * sim.fps))
    if (frame + extra) / sim.fps > 14:
        raise ValueError("المجموع يتجاوز 14 ثانية")
    sim.resume_from(frame, extra)
    sim.save()
    return sim


def summary(sim: Simulation) -> dict:
    return {"sim_id": sim.id, "frames": len(sim.X), "fps": sim.fps, "seconds": round((len(sim.X) - 1) / sim.fps, 2),
            "ms": sim.ms, "objects": [{"id": o.id, "type": o.type, "points": int(len(o.idx))} for o in sim.objs],
            "cache_snaps": sorted(sim.snaps), "quality": sim.scene.get("quality", "preview")}


def outputs(sim: Simulation, want: list[str], scale: float | None = None, debug: bool | None = None, frame: int = -1) -> dict:
    sc = scale_for(sim.scene, scale)
    out: dict = {}
    t0 = time.monotonic()
    for w in want:
        if w == "mp4":
            out["mp4_b64"] = base64.b64encode(sim.mp4(sc, debug)).decode()
        elif w == "gif":
            out["gif_b64"] = base64.b64encode(sim.gif(min(sc, 0.36))).decode()
        elif w == "png":
            out["png_b64"] = base64.b64encode(sim.png(frame, max(sc, 0.5), debug)).decode()
        elif w == "motion":
            out["motion"] = sim.motion()
        elif w == "bones":
            out["bones"] = sim.bones_rig()
        elif w == "frames":
            out["actions"] = sim.drawing_actions()
    out["render_ms"] = int((time.monotonic() - t0) * 1000)
    return out
