# مشروع OpenBone «الصاروخ بعظام دقيقة»: مبني من مثال rocket الأصلي (الأصل ما يتغير).
import json, math, sys, os, copy
from PIL import Image, ImageDraw, ImageFilter
EX = sys.argv[1]; OUT = os.path.join(EX, "rocket-rig.obone")
GEN = os.path.join(EX, "assets/shakhbat"); os.makedirs(GEN, exist_ok=True)
d = json.load(open(os.path.join(EX, "rocket.obone")))
src = Image.open(os.path.join(EX, "assets/eleven/rocket-ship.png")).convert("RGBA")
W0, H0 = src.size; S = 118 / W0
def R(px, py): return ((px - W0 / 2) * S, 130 + (H0 / 2 - py) * S)   # بكسل الصورة ← إحداثيات عظمة الصاروخ (y لفوق)
px = src.load()
def lum(c): return 0.3 * c[0] + 0.59 * c[1] + 0.11 * c[2]
def is_red(c): return c[3] > 20 and c[0] > 120 and c[0] > c[1] * 1.6
def dark(c): return c[3] > 20 and lum(c) < 90
BODY_COL = (232, 228, 222, 255)
parts = {}
def mask_part(name, box, keep):
    x0, y0, x1, y1 = box; im = Image.new("RGBA", (x1 - x0, y1 - y0), (0, 0, 0, 0)); q = im.load(); taken = []
    for y in range(y0, y1):
        for x in range(x0, x1):
            c = px[x, y]
            if c[3] > 0 and keep(x, y, c): q[x - x0, y - y0] = c; taken.append((x, y))
    parts[name] = (box, im); return taken
# الزعانف: أحمر أو خط أسود ضمن منطقتها
finL = mask_part("fin-left", (0, 262, 50, 428), lambda x, y, c: is_red(c) or (dark(c) and x < 44))
finR = mask_part("fin-right", (147, 262, W0, 428), lambda x, y, c: is_red(c) or (dark(c) and x > 153))
finC = mask_part("fin-center", (78, 262, 120, 424), lambda x, y, c: is_red(c) or (dark(c) and 82 <= x <= 116 and y > 266))
noz = mask_part("engine", (40, 362, 158, H0), lambda x, y, c: True)
nose = mask_part("nose", (30, 0, 168, 82), lambda x, y, c: True)
WCX, WCY, WR = 98, 157, 45
win = mask_part("window", (WCX - WR, WCY - WR, WCX + WR, WCY + WR), lambda x, y, c: (x - WCX) ** 2 + (y - WCY) ** 2 <= WR * WR)
# الجسم: الصورة ناقص الأجزاء؛ مكان الزعنفة الوسطى والشباك ينملي بلون الجسم حتى ما يبين ثقب
body = src.copy(); bq = body.load()
for (x, y) in finL + finR + noz + nose: bq[x, y] = (0, 0, 0, 0)
for (x, y) in finC + win:
    if 40 < x < 156: bq[x, y] = BODY_COL
up = body.crop((0, 78, W0, 252)); lo = body.crop((0, 248, W0, 366))
parts["hull-upper"] = ((0, 78, W0, 252), up); parts["hull-lower"] = ((0, 248, W0, 366), lo)
# اللهب: 3 طبقات مرسومة (أحمر، برتقالي، أصفر)
def flame(name, w, h, col):
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0)); g = ImageDraw.Draw(im)
    pts = [(w / 2 + (w / 2) * math.sin(t) * (1 - (math.cos(t) + 1) / 2 * 0.0) * (1 - max(0, -math.cos(t)) * 0.85), h / 2 - (h / 2) * math.cos(t)) for t in [i / 60 * 2 * math.pi for i in range(61)]]
    g.polygon(pts, fill=col); im = im.filter(ImageFilter.GaussianBlur(1.2)); parts[name] = (None, im)
flame("flame-outer", 70, 150, (255, 80, 40, 235)); flame("flame-mid", 50, 115, (255, 160, 40, 240)); flame("flame-core", 28, 75, (255, 245, 170, 255))
for n, (_, im) in parts.items(): im.save(os.path.join(GEN, "rocket-" + n + ".png"))

sk = d["skeleton"]; bones = sk["bones"]; slots = sk["slots"]; skin = sk["skins"][0]["attachments"]
ROCKET = next(b for b in bones if b["name"] == "rocket")["id"]
for n, (_, im) in parts.items():
    d["images"].append({"id": "img_rk_" + n.replace("-", "_"), "name": "rocket-" + n, "src": "assets/shakhbat/rocket-%s.png" % n, "width": im.width, "height": im.height})
# العظام: موضع واتجاه بفضاء الصاروخ، ثم نحولها لفضاء الأب
W = {ROCKET: (0.0, 0.0, 0.0)}
def add_bone(name, parent, start, end, color):
    (sx, sy), (ex, ey) = start, end
    rot = math.degrees(math.atan2(ey - sy, ex - sx)); L = math.hypot(ex - sx, ey - sy)
    pxw, pyw, pr = W[parent]; a = math.radians(-pr); dx, dy = sx - pxw, sy - pyw
    lx, ly = dx * math.cos(a) - dy * math.sin(a), dx * math.sin(a) + dy * math.cos(a)
    bid = "bone_rk_" + name.replace("-", "_"); W[bid] = (sx, sy, rot)
    bones.append({"id": bid, "name": name, "parent": parent, "length": round(L, 2), "x": round(lx, 3), "y": round(ly, 3), "rotation": round(rot - pr, 3), "scaleX": 1, "scaleY": 1, "shearX": 0, "shearY": 0, "inherit": "normal", "color": color})
    return bid
B = {}
B["hull-lower"] = add_bone("hull-lower", ROCKET, R(98.5, 362), R(98.5, 250), "#e5e7eb")
B["hull-upper"] = add_bone("hull-upper", B["hull-lower"], R(98.5, 250), R(98.5, 80), "#f9fafb")
B["nose"] = add_bone("nose", B["hull-upper"], R(98.5, 80), R(98.5, 2), "#ef4444")
B["window"] = add_bone("window", B["hull-upper"], R(WCX, WCY + 30), R(WCX, WCY - 30), "#38bdf8")
B["fin-left"] = add_bone("fin-left", B["hull-lower"], R(40, 285), R(8, 410), "#f87171")
B["fin-right"] = add_bone("fin-right", B["hull-lower"], R(157, 285), R(189, 410), "#f87171")
B["fin-center"] = add_bone("fin-center", B["hull-lower"], R(98.5, 270), R(98.5, 418), "#dc2626")
B["engine"] = add_bone("engine", B["hull-lower"], R(98.5, 362), R(98.5, 432), "#6b7280")
B["flame-1"] = add_bone("flame-1", B["engine"], R(98.5, 432), R(98.5, 470), "#fb923c")
B["flame-2"] = add_bone("flame-2", B["flame-1"], R(98.5, 470), R(98.5, 505), "#fdba74")
B["flame-3"] = add_bone("flame-3", B["flame-2"], R(98.5, 505), R(98.5, 535), "#fde68a")
def region_on(bone, name, cx, cy, w, h):
    bx, by, br = W[bone]; a = math.radians(-br); dx, dy = cx - bx, cy - by
    return {"type": "region", "name": "rocket-" + name, "image": "img_rk_" + name.replace("-", "_"), "x": round(dx * math.cos(a) - dy * math.sin(a), 3), "y": round(dx * math.sin(a) + dy * math.cos(a), 3),
            "rotation": round(-br, 3), "scaleX": 1, "scaleY": 1, "width": round(w, 3), "height": round(h, 3), "color": "#ffffff"}
body_slot = next(s for s in slots if s["name"] == "body"); body_slot["attachment"] = None   # الصورة الكاملة تنطفي، الأجزاء تاخذ مكانها
def slot(name, bone, part, before=False, box=None, center=None):
    _, im = parts[part]
    if box: cx, cy = R((box[0] + box[2]) / 2, (box[1] + box[3]) / 2)
    else: cx, cy = center
    sid = "slot_rk_" + name.replace("-", "_")
    s = {"id": sid, "name": name, "bone": bone, "color": "#ffffff", "attachment": "rocket-" + part, "blend": "normal"}
    i = slots.index(body_slot); slots.insert(i if before else i + 1, s); skin[sid] = {"rocket-" + part: region_on(bone, part, cx, cy, im.width * S, im.height * S)}
    return sid
# ترتيب الرسم من الخلف للأمام: لهب، محرك، زعانف جانبية، جسم سفلي/علوي، رأس، شباك، زعنفة وسطى
FL = {}
for n, b, top, ln in [("flame-outer", "flame-1", 428, 150), ("flame-mid", "flame-2", 430, 115), ("flame-core", "flame-3", 430, 75)]:
    _, im = parts[n]; FL[n] = slot(n, B[b], n, before=True, center=R(98.5, top + im.height / 2 / (S / S)))
order = [("engine", "engine"), ("fin-left", "fin-left"), ("fin-right", "fin-right"), ("hull-lower", "hull-lower"), ("hull-upper", "hull-upper"), ("nose", "nose"), ("window", "window"), ("fin-center", "fin-center")]
# نضيفهم بالترتيب: كل واحد بعد السابق
last = body_slot
for n, b in order:
    box, im = parts[n]; cx, cy = R((box[0] + box[2]) / 2, (box[1] + box[3]) / 2)
    sid = "slot_rk_" + n.replace("-", "_"); s = {"id": sid, "name": n, "bone": B[b], "color": "#ffffff", "attachment": "rocket-" + n, "blend": "normal"}
    slots.insert(slots.index(last) + 1, s); skin[sid] = {"rocket-" + n: region_on(B[b], n, cx, cy, im.width * S, im.height * S)}; last = s
# اللهب: موضعه تحت المحرك بالبكسل
for n, b in [("flame-outer", "flame-1"), ("flame-mid", "flame-2"), ("flame-core", "flame-3")]:
    _, im = parts[n]; cx, cy = R(98.5, 426 + im.height / 2 * 0.62)
    skin[FL[n]]["rocket-" + n] = region_on(B[b], n, cx, cy, im.width * 0.62, im.height * 0.62)

# خلفية بنفسجية، بدون سما ومركز فضاء وأرض ومنصة
d["background"] = "#5B21B6FF"
for s in slots:
    if s["name"] in ("sky", "space-centre", "ground", "launch-pad", "smoke"): s["attachment"] = None
FPS = 30
def tl(bid, prop, f, dur=4.0): return {"target": "bone", "id": bid, "property": prop, "keys": [{"time": round(i / FPS, 3), "value": round(f(i / FPS), 3), "curve": "linear"} for i in range(int(dur * FPS) + 1)]}
def base(n, prop): return next(b for b in bones if b["id"] == B[n])[prop]
rk = next(b for b in bones if b["id"] == ROCKET)
TAU = 2 * math.pi
hover = [
    tl(ROCKET, "y", lambda t: rk["y"] + 40 + 14 * math.sin(TAU * t / 2)),
    tl(ROCKET, "rotation", lambda t: 3 * math.sin(TAU * t / 4)),
    tl(B["hull-lower"], "scaleX", lambda t: 1 + 0.03 * math.sin(TAU * t)), tl(B["hull-lower"], "scaleY", lambda t: 1 - 0.03 * math.sin(TAU * t)),
    tl(B["hull-upper"], "rotation", lambda t: base("hull-upper", "rotation") + 2 * math.sin(TAU * t / 2 + 0.6)),
    tl(B["nose"], "rotation", lambda t: base("nose", "rotation") + 5 * math.sin(TAU * t / 2 + 1.2)),
    tl(B["window"], "scaleX", lambda t: 1 + 0.06 * max(0, math.sin(TAU * t / 2))), tl(B["window"], "scaleY", lambda t: 1 + 0.06 * max(0, math.sin(TAU * t / 2))),
    tl(B["fin-left"], "rotation", lambda t: base("fin-left", "rotation") + 9 * math.sin(TAU * t)),
    tl(B["fin-right"], "rotation", lambda t: base("fin-right", "rotation") - 9 * math.sin(TAU * t)),
    tl(B["fin-center"], "scaleY", lambda t: 1 + 0.04 * math.sin(TAU * t * 2)),
    tl(B["engine"], "scaleX", lambda t: 1 + 0.05 * math.sin(TAU * t * 4)),
]
for i, n in enumerate(["flame-1", "flame-2", "flame-3"]):
    hover.append(tl(B[n], "scaleX", lambda t, i=i: 1 + 0.25 * abs(math.sin(TAU * t * (5 + i) + i)) + 0.1 * math.sin(TAU * t * 11 + i * 2)))
    hover.append(tl(B[n], "rotation", lambda t, i=i, n=n: base(n, "rotation") + (6 + 3 * i) * math.sin(TAU * t * (1.5 + i * 0.7) + i)))
d["animations"].insert(0, {"id": "anim_rk_hover", "name": "hover", "duration": 4, "timelines": hover, "events": []})
# الوقوف: لهب مطفي
park = next(a for a in d["animations"] if a["name"] == "parked")
for n in FL.values(): park["timelines"].append({"target": "slot", "id": n, "property": "attachment", "keys": [{"time": 0, "value": None, "curve": "stepped"}]})
d["name"] = "rocket-rig"
json.dump(d, open(OUT, "w"))
print("wrote", OUT, len(bones), "bones;", [a["name"] for a in d["animations"]])
