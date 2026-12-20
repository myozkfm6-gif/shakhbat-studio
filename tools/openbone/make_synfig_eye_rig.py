# مشروع OpenBone «عين سينفيغ بالعظام»: أجزاء مثال العين (مخرجة بمحرك سينفيغ، synfig_eye_parts.py) على هيكل عظمي.
# العظام: الرأس، الحاجب، كرة العين، القزحية (اسحبها حتى تباوع)، اللمعة، والجفن (5 حالات: مفتوح، واسع، نص، مسدود، مغمّض).
import json, math, sys, os
from PIL import Image
PARTS, EX = sys.argv[1], sys.argv[2]
OUT = os.path.join(EX, "synfig-eye-rig.obone"); GEN = os.path.join(EX, "assets/shakhbat"); os.makedirs(GEN, exist_ok=True)
W, H = 960, 540
def world(px, py): return (px - W / 2, H / 2 - py)          # بكسل الصورة ← عالم OpenBone (y لفوق، الأصل بالنص)
images, parts = [], {}
for n in ["sclera", "iris", "shine", "skin_open", "skin_wide", "skin_half", "skin_closed", "skin_squint", "brow"]:
    im = Image.open(os.path.join(PARTS, n + ".png")).convert("RGBA"); bb = im.getbbox(); c = im.crop(bb)
    if n.startswith("skin"): c = c.quantize(colors=255, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE).convert("RGBA") if False else c
    c.save(os.path.join(GEN, "synfig-eye-" + n.replace("_", "-") + ".png"), optimize=True)
    cx, cy = world((bb[0] + bb[2]) / 2, (bb[1] + bb[3]) / 2)
    parts[n] = dict(cx=cx, cy=cy, w=c.width, h=c.height, img="img_se_" + n)
    images.append({"id": "img_se_" + n, "name": "synfig-eye-" + n.replace("_", "-"), "src": "assets/shakhbat/synfig-eye-%s.png" % n.replace("_", "-"), "width": c.width, "height": c.height})
ib = Image.open(os.path.join(PARTS, "iris.png")).getbbox(); IX, IY = world((ib[0] + ib[2]) / 2, (ib[1] + ib[3]) / 2)
bones, Wb = [], {}
def bone(bid, name, parent, x, y, length, rot, color):
    px, py = Wb.get(parent, (0, 0)); Wb[bid] = (x, y)
    bones.append({"id": bid, "name": name, "parent": parent, "length": length, "x": round(x - px, 2), "y": round(y - py, 2), "rotation": rot, "scaleX": 1, "scaleY": 1, "shearX": 0, "shearY": 0, "inherit": "normal", "color": color})
bone("bone_se_root", "root", None, 0, 0, 0, 0, "#9ca3af")
bone("bone_se_head", "head", "bone_se_root", -330, -200, 120, 0, "#f59e0b")
bone("bone_se_brow", "brow", "bone_se_head", -40, 228, 200, 0, "#6b7280")
bone("bone_se_eye", "eyeball", "bone_se_head", IX - 150, IY, 100, 0, "#f3f4f6")
bone("bone_se_iris", "iris (اسحبها)", "bone_se_eye", IX, IY, 45, 0, "#3b82f6")
bone("bone_se_shine", "shine", "bone_se_eye", parts["shine"]["cx"], parts["shine"]["cy"], 20, 0, "#ffffff")
bone("bone_se_lid", "eyelid", "bone_se_head", IX - 160, IY + 95, 120, 0, "#d97706")
def region(n, b):
    p = parts[n]; bx, by = Wb[b]
    return {"type": "region", "name": "synfig-eye-" + n.replace("_", "-"), "image": p["img"], "x": round(p["cx"] - bx, 2), "y": round(p["cy"] - by, 2), "rotation": 0, "scaleX": 1, "scaleY": 1, "width": p["w"], "height": p["h"], "color": "#ffffff"}
# region rotation is relative to the bone: undo the bone's world rotation so the art stays upright
ROT = {}  # كل العظام أفقية (دوران العالم 0) فالأجزاء تبقى معدولة والإزاحات بفضاء العالم
def local(n, b):
    r = region(n, b); a = math.radians(-ROT.get(b, 0)); x, y = r["x"], r["y"]
    r["x"], r["y"] = round(x * math.cos(a) - y * math.sin(a), 2), round(x * math.sin(a) + y * math.cos(a), 2); r["rotation"] = -ROT.get(b, 0); return r
slots, skin = [], {}
def slot(sid, name, b, att, names):
    slots.append({"id": sid, "name": name, "bone": b, "color": "#ffffff", "attachment": "synfig-eye-" + att.replace("_", "-"), "blend": "normal"})
    skin[sid] = {"synfig-eye-" + n.replace("_", "-"): local(n, b) for n in names}
slot("slot_se_sclera", "sclera", "bone_se_eye", "sclera", ["sclera"])
slot("slot_se_iris", "iris", "bone_se_iris", "iris", ["iris"])
slot("slot_se_shine", "shine", "bone_se_shine", "shine", ["shine"])
slot("slot_se_lid", "eyelid", "bone_se_lid", "skin_open", ["skin_open", "skin_wide", "skin_half", "skin_closed", "skin_squint"])
slot("slot_se_brow", "brow", "bone_se_brow", "brow", ["brow"])
B = {b["id"]: b for b in bones}
def bk(bid, prop, keys, curve=[0.42, 0, 0.58, 1]):
    base = B[bid][prop]; add = prop in ("x", "y", "rotation")
    return {"target": "bone", "id": bid, "property": prop, "keys": [{"time": t, "value": round(base + v if add else v, 3), "curve": curve} for t, v in keys]}
def lid(keys): return {"target": "slot", "id": "slot_se_lid", "property": "attachment", "keys": [{"time": t, "value": "synfig-eye-" + v.replace("_", "-"), "curve": "stepped"} for t, v in keys]}
BLINK = [(0, "skin_open"), (0.06, "skin_half"), (0.12, "skin_closed"), (0.2, "skin_half"), (0.26, "skin_open")]
def blink_at(t0): return [(round(t0 + t, 3), v) for t, v in BLINK]
anims = []
anims.append({"id": "anim_se_idle", "name": "idle (تباوع وترمش)", "duration": 6, "events": [], "timelines": [
    bk("bone_se_iris", "x", [(0, 0), (0.8, 0), (1.1, -38), (2.2, -38), (2.5, 34), (3.6, 34), (3.9, 0), (4.6, 0), (4.8, 6), (5.0, -6), (5.3, 0), (6, 0)]),
    bk("bone_se_iris", "y", [(0, 0), (1.1, 4), (2.5, -6), (3.9, 10), (5.3, 0), (6, 0)]),
    bk("bone_se_shine", "x", [(0, 0), (1.1, -10), (2.5, 9), (3.9, 0), (6, 0)]),
    bk("bone_se_brow", "rotation", [(0, 0), (2.5, 2), (3.9, -1.5), (6, 0)]),
    lid([(0, "skin_open")] + blink_at(0.4) + blink_at(3.95) + [(6, "skin_open")]),
]})
anims.append({"id": "anim_se_blink", "name": "blink (ترمش)", "duration": 0.5, "events": [], "timelines": [lid(blink_at(0) + [(0.5, "skin_open")])]})
anims.append({"id": "anim_se_look", "name": "look around (تدور)", "duration": 4, "events": [], "timelines": [
    bk("bone_se_iris", "x", [(i / 10, 34 * math.cos(2 * math.pi * i / 40)) for i in range(41)], "linear"),
    bk("bone_se_iris", "y", [(i / 10, 16 * math.sin(2 * math.pi * i / 40)) for i in range(41)], "linear"),
    bk("bone_se_shine", "x", [(i / 10, 8 * math.cos(2 * math.pi * i / 40)) for i in range(41)], "linear")]})
anims.append({"id": "anim_se_surprise", "name": "surprised (تنصدم)", "duration": 2, "events": [], "timelines": [
    lid([(0, "skin_open"), (0.25, "skin_wide"), (1.6, "skin_open")]),
    bk("bone_se_brow", "y", [(0, 0), (0.25, 18), (1.6, 18), (2, 0)]),
    bk("bone_se_iris", "scaleX", [(0, 1), (0.25, 0.9), (1.6, 0.9), (2, 1)]), bk("bone_se_iris", "scaleY", [(0, 1), (0.25, 0.9), (1.6, 0.9), (2, 1)])]})
anims.append({"id": "anim_se_sleepy", "name": "sleepy (نعسانة)", "duration": 4, "events": [], "timelines": [
    lid([(0, "skin_open"), (0.6, "skin_half"), (1.8, "skin_closed"), (2.2, "skin_half"), (3.4, "skin_open")]),
    bk("bone_se_brow", "y", [(0, 0), (0.6, -8), (2.2, -10), (3.4, 0), (4, 0)])]})
anims.append({"id": "anim_se_angry", "name": "squint (تغمّض)", "duration": 2, "events": [], "timelines": [
    lid([(0, "skin_open"), (0.2, "skin_squint"), (1.6, "skin_open")]),
    bk("bone_se_brow", "rotation", [(0, 0), (0.2, -6), (1.6, -6), (2, 0)]), bk("bone_se_brow", "y", [(0, 0), (0.2, -10), (1.6, -10), (2, 0)])]})
d = {"format": "openbone", "version": 1, "name": "synfig-eye-rig", "width": W, "height": H, "originX": W / 2, "originY": H / 2, "background": "#F97316FF", "fps": 30,
     "images": images, "skeleton": {"bones": bones, "slots": slots, "skins": [{"id": "skin_default", "name": "default", "attachments": skin}], "ik": [], "transform": [], "path": [], "physics": []},
     "events": [], "animations": anims, "stateMachines": [], "scripts": [], "audio": {"master": 1, "muted": False, "assets": [], "buses": [], "sounds": []}}
json.dump(d, open(OUT, "w"), ensure_ascii=False)
print("wrote", OUT, len(bones), "bones", len(slots), "slots", [a["name"] for a in anims])
