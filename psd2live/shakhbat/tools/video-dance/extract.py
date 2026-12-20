import sys, json, cv2, mediapipe as mp
from mediapipe.tasks.python import vision, BaseOptions
opt = vision.PoseLandmarkerOptions(base_options=BaseOptions(model_asset_path=sys.argv[2]), running_mode=vision.RunningMode.VIDEO)
lm = vision.PoseLandmarker.create_from_options(opt)
cap = cv2.VideoCapture(sys.argv[1]); fps = cap.get(cv2.CAP_PROP_FPS); out = []; i = 0
while True:
    ok, fr = cap.read()
    if not ok: break
    img = mp.Image(image_format=mp.ImageFormat.SRGB, data=cv2.cvtColor(fr, cv2.COLOR_BGR2RGB))
    r = lm.detect_for_video(img, int(i * 1000 / fps))
    out.append([[p.x, p.y, p.z, p.visibility] for p in r.pose_landmarks[0]] if r.pose_landmarks else None); i += 1
json.dump({"fps": fps, "frames": out}, open(sys.argv[3], "w"))
print(i, "frames", sum(1 for o in out if o), "with pose")
