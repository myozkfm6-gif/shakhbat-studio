"""فيديو حركة بشرية ← هيكل حركة ثنائي الأبعاد قابل للتعديل (MediaPipe Pose Landmarker، يشتغل على المعالج CPU).

الناتج:
- keyframes: لكل إطار مفاصل الهيكل (head, neck, shoulder_l/r, elbow_l/r, wrist_l/r, hip, hip_l/r, knee_l/r, ankle_l/r)
  بإحداثيات لوحة 0..1000، ويا ثقة كل مفصل.
- actions: نفس الحركة كأوامر رسم بالمحرك (طبقة لكل عضو، frame_new لكل إطار) حتى تنفتح وتنعدل بالاستوديو.
النموذج (pose_landmarker_lite.task، ~5.8 م.ب) ينحمل مرة وحدة عند أول استعمال، وما يرسل الفيديو لأي جهة خارجية.
"""
from __future__ import annotations

import os
import tempfile
import threading
from pathlib import Path
from typing import Any

from app.config import settings

MODEL_URL = "https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/latest/pose_landmarker_lite.task"
MODEL_SHA256 = "59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a"
# أرقام نقاط MediaPipe (33 نقطة)
MP = {"nose": 0, "shoulder_l": 11, "shoulder_r": 12, "elbow_l": 13, "elbow_r": 14, "wrist_l": 15, "wrist_r": 16,
      "hip_l": 23, "hip_r": 24, "knee_l": 25, "knee_r": 26, "ankle_l": 27, "ankle_r": 28}
BONES = [("spine", ["neck", "hip"]), ("arm_l", ["shoulder_l", "elbow_l", "wrist_l"]), ("arm_r", ["shoulder_r", "elbow_r", "wrist_r"]),
         ("leg_l", ["hip_l", "knee_l", "ankle_l"]), ("leg_r", ["hip_r", "knee_r", "ankle_r"]), ("shoulders", ["shoulder_l", "neck", "shoulder_r"]),
         ("hips", ["hip_l", "hip", "hip_r"])]
_lock = threading.Lock()


def available() -> tuple[bool, str]:
    try:
        import cv2  # noqa: F401
        import mediapipe  # noqa: F401
    except Exception as e:   # المكتبة مو منصّبة على هذا الجهاز
        return False, f"mediapipe/opencv غير منصّبة: {type(e).__name__}"
    return True, "ok"


def model_path() -> Path:
    p = Path(settings.data_dir) / "models" / "pose_landmarker_lite.task"
    if p.is_file():
        return p
    import hashlib
    import urllib.request
    p.parent.mkdir(parents=True, exist_ok=True)
    tmp = p.with_suffix(".part")
    with urllib.request.urlopen(MODEL_URL, timeout=120) as r, open(tmp, "wb") as f:
        f.write(r.read())
    if hashlib.sha256(tmp.read_bytes()).hexdigest() != MODEL_SHA256:
        tmp.unlink(missing_ok=True)
        raise RuntimeError("نموذج الوضعيات نزل بس بصمته ما تطابق؛ ما راح يستعمل")
    tmp.replace(p)
    return p


def _joints(lm, w: int, h: int, fit) -> dict[str, list[float]]:
    j = {}
    for k, i in MP.items():
        p = lm[i]
        j[k] = [*fit(p.x * w, p.y * h), round(float(getattr(p, "visibility", 1.0) or 0), 2)]
    mid = lambda a, b: [(j[a][0] + j[b][0]) / 2, (j[a][1] + j[b][1]) / 2, min(j[a][2], j[b][2])]
    j["neck"] = mid("shoulder_l", "shoulder_r")
    j["hip"] = mid("hip_l", "hip_r")
    j["head"] = j.pop("nose")
    return {k: [round(v[0], 1), round(v[1], 1), v[2]] for k, v in j.items()}


def video_to_skeleton(data: bytes, max_frames: int = 24, fps_out: int = 8) -> dict[str, Any]:
    ok, why = available()
    if not ok:
        raise RuntimeError(why)
    import cv2
    import mediapipe as mp
    from mediapipe.tasks.python import BaseOptions
    from mediapipe.tasks.python.vision import PoseLandmarker, PoseLandmarkerOptions, RunningMode
    max_frames = max(2, min(48, int(max_frames)))
    with tempfile.NamedTemporaryFile(suffix=".mp4", delete=False) as f:
        f.write(data); path = f.name
    try:
        cap = cv2.VideoCapture(path)
        if not cap.isOpened():
            raise ValueError("ما انفتح الفيديو (الصيغة غير مدعومة)")
        src_fps = cap.get(cv2.CAP_PROP_FPS) or 25
        total = int(cap.get(cv2.CAP_PROP_FRAME_COUNT) or 0)
        step = max(1, round(src_fps / max(1, fps_out)))
        if total and total / step > max_frames:
            step = max(step, total // max_frames)
        opts = PoseLandmarkerOptions(base_options=BaseOptions(model_asset_path=str(model_path())), running_mode=RunningMode.VIDEO, num_poses=1)
        frames = []; idx = 0; seen = 0; W = H = 0
        with _lock, PoseLandmarker.create_from_options(opts) as det:
            while len(frames) < max_frames:
                ok, img = cap.read()
                if not ok:
                    break
                if idx % step == 0:
                    H, W = img.shape[:2]
                    sc = 900 / max(W, H); ox = (1000 - W * sc) / 2; oy = (1000 - H * sc) / 2
                    fit = lambda x, y: (ox + x * sc, oy + y * sc)
                    rgb = cv2.cvtColor(img, cv2.COLOR_BGR2RGB)
                    res = det.detect_for_video(mp.Image(image_format=mp.ImageFormat.SRGB, data=rgb), int(idx * 1000 / src_fps))
                    seen += 1
                    if res.pose_landmarks:
                        frames.append({"t": round(idx / src_fps, 3), "joints": _joints(res.pose_landmarks[0], W, H, fit)})
                idx += 1
        cap.release()
    finally:
        os.unlink(path)
    if not frames:
        raise ValueError(f"ما لگيت شخص بالفيديو ({seen} إطار انفحص)")
    return {"fps": fps_out, "frames_checked": seen, "frames": frames, "source": {"width": W, "height": H, "fps": round(src_fps, 2)},
            "bones": [b for b, _ in BONES], "actions": skeleton_actions(frames)}


def skeleton_actions(frames: list[dict], color: str = "#182020", limit: int = 10) -> list[dict]:
    """الهيكل كأوامر رسم: طبقة لكل عضو، والرأس دائرة؛ frame_new لكل إطار (part يمسح وضعية الإطار المنسوخ).
    حد أوامر الدور الواحد 260، فناخذ لحد 10 إطارات موزعة بالتساوي (كل الإطارات موجودة بـkeyframes)."""
    if len(frames) > limit:
        frames = [frames[round(k * (len(frames) - 1) / (limit - 1))] for k in range(limit)]
    acts: list[dict] = []
    for i, fr in enumerate(frames):
        j = fr["joints"]
        if i:
            acts.append({"t": "frame_new"})
        for b, chain in BONES:
            acts.append({"t": "part", "name": b})
            acts.append({"t": "brush", "tool": "pen", "color": color, "size": 10, "opacity": 1})
            acts.append({"t": "line", "pts": [[j[c][0], j[c][1]] for c in chain], "closed": False, "taper": False})
        n, hd = j["neck"], j["head"]
        r = max(25.0, min(90.0, ((n[0] - hd[0]) ** 2 + (n[1] - hd[1]) ** 2) ** 0.5 * 0.8))
        acts.append({"t": "part", "name": "head"})
        acts.append({"t": "brush", "tool": "pen", "color": color, "size": 10, "opacity": 1})
        acts.append({"t": "ellipse", "cx": hd[0], "cy": hd[1], "rx": r, "ry": r, "rot": 0})
    return acts
