# يبني مشروع OpenBone جديد «القطة البنفسجية تمشي وتعبّر» من مثال tail الأصلي (الأصل ما يتغير).
import json, copy, math, sys, os
from PIL import Image, ImageDraw
EX = sys.argv[1]            # مجلد examples (نسخة البناء)
OUT = os.path.join(EX, "tail-expressive.obone")
AS = os.path.join(EX, "assets/eleven")
GEN = os.path.join(EX, "assets/shakhbat"); os.makedirs(GEN, exist_ok=True)
d = json.load(open(os.path.join(EX, "tail.obone")))
body = Image.open(os.path.join(AS, "tail-body.png")).convert("RGBA")
S = 260 / 420
def sk(px, py): return ((px - 210) * S, 15 + (218 - py) * S)
FUR = body.getpixel((300, 135)); CREAM = body.getpixel((360, 240)); INK = (40, 20, 60, 255)

# ── الأرجل: نقص 4 قطع ونمسحها من الجسم ──
legs = {"leg-bn": (0, 350, 94, 436, True), "leg-bf": (94, 368, 168, 436, False), "leg-ff": (194, 360, 264, 436, False), "leg-fn": (262, 352, 340, 436, True)}
nolegs = body.copy(); dr = ImageDraw.Draw(nolegs)
imgs = {}
for n, (x0, y0, x1, y1, near) in legs.items():
    body.crop((x0, y0, x1, y1)).save(os.path.join(GEN, n + ".png")); imgs[n] = (x1 - x0, y1 - y0)
for n, (x0, y0, x1, y1, near) in legs.items():
    dr.rectangle((x0, y0 + 14, x1 - 1, y1), fill=(0, 0, 0, 0))   # نخلي 14 بكسل فوق حتى ما تبين فجوة
nolegs.save(os.path.join(GEN, "body-nolegs.png")); imgs["body-nolegs"] = body.size

# ── الوجه: جفن مسكّر، عين فرحانة، فم حزين، فم مبتسم مسكّر، حاجب حزين ──
def patch(name, box, draw):
    x0, y0, x1, y1 = box; im = Image.new("RGBA", (x1 - x0, y1 - y0), (0, 0, 0, 0)); g = ImageDraw.Draw(im); draw(g, x0, y0); im.save(os.path.join(GEN, name + ".png")); imgs[name] = im.size; return box
EYE = (310, 116, 382, 206)
def lid(g, x0, y0, happy):
    g.ellipse((312 - x0, 118 - y0, 380 - x0, 204 - y0), fill=FUR)
    g.rectangle((312 - x0, 190 - y0, 380 - x0, 204 - y0), fill=CREAM)
    if happy: g.arc((318 - x0, 150 - y0, 374 - x0, 196 - y0), 200, 340, fill=INK, width=6)   # ︶ مقلوب: عين تضحك
    else: g.arc((316 - x0, 130 - y0, 376 - x0, 178 - y0), 20, 160, fill=INK, width=6)      # ‿ جفن مسكّر
patch("eye-closed", EYE, lambda g, a, b: lid(g, a, b, False))
patch("eye-happy", EYE, lambda g, a, b: lid(g, a, b, True))
MOUTH = (356, 194, 404, 238)
def mouth(g, x0, y0, kind):
    g.ellipse((358 - x0, 196 - y0, 402 - x0, 236 - y0), fill=CREAM)
    if kind == "sad": g.arc((364 - x0, 214 - y0, 396 - x0, 238 - y0), 205, 335, fill=INK, width=5)
    else: g.arc((362 - x0, 196 - y0, 398 - x0, 222 - y0), 20, 160, fill=INK, width=5)
patch("mouth-sad", MOUTH, lambda g, a, b: mouth(g, a, b, "sad"))
patch("mouth-smile", MOUTH, lambda g, a, b: mouth(g, a, b, "smile"))
BROW = (318, 92, 384, 124)
patch("brow-sad", BROW, lambda g, a, b: g.line((324 - a, 114 - b, 376 - a, 98 - b), fill=INK, width=6))
TEAR = (322, 196, 340, 222)
patch("tear", TEAR, lambda g, a, b: (g.ellipse((323 - a, 204 - b, 339 - a, 221 - b), fill=(120, 190, 255, 230)), g.polygon([(331 - a, 196 - b), (324 - a, 210 - b), (338 - a, 210 - b)], fill=(120, 190, 255, 230))))

# ── المستند ──
def img_id(n): return "img_sh_" + n.replace("-", "_")
for n, (w, h) in imgs.items(): d["images"].append({"id": img_id(n), "name": n, "src": "assets/shakhbat/%s.png" % n, "width": w, "height": h})
bones = d["skeleton"]["bones"]; byname = {b["name"]: b for b in bones}
BODY = byname["body"]["id"]; ROOT = byname["root"]["id"]
skin = d["skeleton"]["skins"][0]["attachments"]; slots = d["skeleton"]["slots"]
body_slot = next(s for s in slots if s["name"] == "body")
skin[body_slot["id"]]["body-nolegs"] = {"type": "region", "name": "body-nolegs", "image": img_id("body-nolegs"), "x": 0, "y": 15, "rotation": 0, "scaleX": 1, "scaleY": 1, "width": 260, "height": 270, "color": "#ffffff"}
body_slot["attachment"] = "body-nolegs"
bi = slots.index(body_slot)
def add_slot(name, bone, att, region, after):  # after=True: قدام الجسم
    sid = "slot_sh_" + name.replace("-", "_")
    s = {"id": sid, "name": name, "bone": bone, "color": "#ffffff", "attachment": att, "blend": "normal"}
    idx = slots.index(body_slot)
    slots.insert(idx + 1 if after else idx, s); skin[sid] = region; return sid
def region(n, cx, cy, ox=0.0, oy=0.0):
    w, h = imgs[n]; return {"type": "region", "name": n, "image": img_id(n), "x": ox, "y": oy, "rotation": 0, "scaleX": 1, "scaleY": 1, "width": w * S, "height": h * S, "color": "#ffffff"}
legbone = {}
for n, (x0, y0, x1, y1, near) in legs.items():
    px, py = (x0 + x1) / 2, y0 + 8; bx, by = sk(px, py)
    bid = "bone_sh_" + n.replace("-", "_"); legbone[n] = bid
    bones.append({"id": bid, "name": n, "parent": BODY, "length": 0, "x": bx, "y": by - 15 + 15, "rotation": 0, "scaleX": 1, "scaleY": 1, "shearX": 0, "shearY": 0, "inherit": "normal"})
    w, h = imgs[n]; r = region(n, 0, 0, 0, -(h / 2 - 8) * S)
    add_slot(n, bid, n, {n: r}, near)
# الوجه على عظمة الجسم مباشرة
face = {}
for n, box, alts in [("eye", EYE, ["eye-closed", "eye-happy"]), ("mouth", MOUTH, ["mouth-sad", "mouth-smile"]), ("brow", BROW, ["brow-sad"]), ("tear", TEAR, ["tear"])]:
    cx, cy = sk((box[0] + box[2]) / 2, (box[1] + box[3]) / 2)
    face[n] = add_slot("face-" + n, BODY, None, {a: region(a, 0, 0, cx, cy) for a in alts}, True)
# body bone y لازم تبقى: الأرجل أبناء الجسم فإحداثياتها نسبة للجسم
for n in legbone:
    b = next(b for b in bones if b["id"] == legbone[n]); x0, y0, x1, y1, _ = legs[n]
    b["x"], b["y"] = sk((x0 + x1) / 2, y0 + 8)

# ── الحركات (4 ثواني كل وحدة) ──
FPS = 30
def bone_tl(bid, prop, keys): return {"target": "bone", "id": bid, "property": prop, "keys": [{"time": round(t, 3), "value": round(v, 3), "curve": "linear"} for t, v in keys]}
def att_tl(sid, keys): return {"target": "slot", "id": sid, "property": "attachment", "keys": [{"time": t, "value": v, "curve": "stepped"} for t, v in keys]}
def sample(f, dur=4.0): return [(i / FPS, f(i / FPS)) for i in range(int(dur * FPS) + 1)]
wag = next(a for a in d["animations"] if a["name"] == "wag")
def wag_loop(dur=4.0, amp=1.0):
    out = []
    for tl in wag["timelines"]:
        if tl["id"] == BODY: continue   # تنفّس الجسم الأصلي يتعارض ويا حركات الجسم الجديدة
        t2 = copy.deepcopy(tl); ks = []
        k = 0.0
        while k < dur:
            for key in tl["keys"]:
                t = key["time"] + k
                if t <= dur + 1e-6: kk = dict(key); kk["time"] = round(t, 3); kk["value"] = key["value"] * amp if (isinstance(key["value"], (int, float)) and tl["property"] in ("x", "y", "rotation")) else key["value"]; ks.append(kk)
            k += wag["duration"]
        dedup = {}
        for kk in ks: dedup[kk["time"]] = kk
        t2["keys"] = [dedup[t] for t in sorted(dedup)]; out.append(t2)
    return out
ant = [byname[n]["id"] for n in ("antenna-l1", "antenna-r1") if n in byname]
anims = []
# 1) تبتسم: فم مبتسم ← فم الضحكة الأصلي، عيون تضحك، ذيل يهتز، تنطط
anims.append({"id": "anim_sh_smile", "name": "smile", "duration": 4, "timelines": wag_loop() + [
    att_tl(face["mouth"], [(0, "mouth-smile"), (1.2, None)]),
    att_tl(face["eye"], [(0, None), (1.0, "eye-closed"), (1.12, None), (2.2, "eye-happy"), (3.3, None)]),
    bone_tl(BODY, "y", sample(lambda t: byname["body"]["y"] + 5 * abs(math.sin(t * math.pi * 2)) if t > 1.2 else byname["body"]["y"])),
    bone_tl(BODY, "rotation", sample(lambda t: 3 * math.sin(t * math.pi * 1.5) if t > 1.2 else 0)),
], "events": []})
# 2) ضايجة: فم حزين، حاجب، دمعة، الجسم ينزل، الذيل والقرون تنزل
tail_ids = [byname["tail%d" % i]["id"] for i in range(1, 9) if "tail%d" % i in byname]
sad = [att_tl(face["mouth"], [(0, None), (0.4, "mouth-sad")]), att_tl(face["brow"], [(0, None), (0.4, "brow-sad")]),
       att_tl(face["tear"], [(0, None), (1.6, "tear")]),
       att_tl(face["eye"], [(0, None), (2.4, "eye-closed"), (2.75, None)]),
       bone_tl(BODY, "scaleY", sample(lambda t: 1 - 0.04 * min(1, t / 0.8))),
       bone_tl(BODY, "rotation", sample(lambda t: -4 * min(1, t / 0.8) + 0.8 * math.sin(t * 2))),
       bone_tl(face["tear"].replace("slot", "bone") if False else BODY, "y", sample(lambda t: byname["body"]["y"] - 4 * min(1, t / 0.8)))]
for i, tid in enumerate(tail_ids): sad.append(bone_tl(tid, "rotation", sample(lambda t, i=i: next(b for b in bones if b["id"] == tid)["rotation"] - (6 if i == 0 else 4) * min(1, t / 1.0))))
for a in ant: sad.append(bone_tl(a, "rotation", sample(lambda t, a=a: next(b for b in bones if b["id"] == a)["rotation"] - 25 * min(1, t / 1.0))))
anims.append({"id": "anim_sh_sad", "name": "sad", "duration": 4, "timelines": sad, "events": []})
# 3) تفتح عينها وتسدها
anims.append({"id": "anim_sh_blink", "name": "blink", "duration": 4, "timelines": wag_loop(amp=0.4) + [
    att_tl(face["eye"], [(0, None), (0.7, "eye-closed"), (0.85, None), (1.6, "eye-closed"), (2.5, None), (3.0, "eye-closed"), (3.1, None), (3.25, "eye-closed"), (3.35, None)]),
    bone_tl(BODY, "rotation", sample(lambda t: 2 * math.sin(t * math.pi))),
], "events": []})
# 4) تمشي من أول اللوحة لآخرها: الجذر يتحرك، الأرجل بالتناوب، الجسم يتهزهز
W = d["width"]; ox = d.get("originX", W / 2)
start, end = -ox - 180, (W - ox) + 420
step = 0.5
walk = wag_loop() + [bone_tl(ROOT, "x", sample(lambda t: start + (end - start) * t / 4.0)),
        bone_tl(BODY, "y", sample(lambda t: byname["body"]["y"] + 5 * abs(math.sin(t * math.pi * 2 / step)))),
        bone_tl(BODY, "rotation", sample(lambda t: 1.5 * math.sin(t * math.pi * 2 / step)))]
for n, ph in [("leg-bn", 0), ("leg-ff", 0), ("leg-bf", math.pi), ("leg-fn", math.pi)]:
    walk.append(bone_tl(legbone[n], "rotation", sample(lambda t, ph=ph: 20 * math.sin(t * math.pi * 2 / (2 * step) * 2 + ph))))
anims.append({"id": "anim_sh_walk", "name": "walk", "duration": 4, "timelines": walk, "events": []})
d["animations"] = anims + d["animations"]
d["name"] = "tail-expressive"; d["background"] = "#F5913EFF"
for s in slots:
    if s["name"] in ("bg-far", "bg-near"): s["attachment"] = None
d["stateMachines"] = []  # آلة الحالة الأصلية تخص المثال الأصلي
json.dump(d, open(OUT, "w"))
print("wrote", OUT, [a["name"] for a in d["animations"]])
