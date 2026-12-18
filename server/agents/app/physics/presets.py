"""الأنظمة الـ14 بأسمائها، وحالة كل وحد بصراحة، ومشهد جاهز (Preset) لكل نظام."""
from __future__ import annotations

import copy

from .sim import default_scene


def _s(name: str, objects: list, **kw) -> dict:
    s = default_scene(); s["name"] = name; s["objects"] = objects
    for k, v in kw.items():
        if isinstance(v, dict) and isinstance(s.get(k), dict):
            s[k] = {**s[k], **v}
        else:
            s[k] = v
    return s


SYSTEMS = [
    {"id": "skeletal", "ar": "فيزياء العظام", "en": "Skeletal Physics", "icon": "bone", "status": "implemented",
     "what": "هيكل بمفاصل وحدود زوايا (الركبة لقدام، الكوع لجهة وحدة) يطيح ويتقلب كراكدول",
     "scene": _s("راكدول يطيح", [{"type": "ragdoll", "id": "dummy", "x": 420, "tilt": 35, "drop": 260, "vx": 160}], seconds=3)},
    {"id": "cloth", "ar": "فيزياء القماش", "en": "Cloth Physics", "icon": "flag", "status": "implemented",
     "what": "قماش بشبكة قيود (شد، قص، ثني) يتجعد ويتأثر بالهوا والاصطدام",
     "scene": _s("ستارة ويا كرة", [{"type": "cloth", "id": "curtain", "x": 500, "y": 120, "w": 360, "h": 380, "material": "silk"},
                                  {"type": "rigid", "id": "ball", "shape": "circle", "x": 90, "y": 380, "size": 110, "vx": 900, "vy": -250, "material": "rubber", "color": "#E4572E"}],
                 wind={"strength": 110, "dir": [1, 0.1], "gust": 0.7})},
    {"id": "hair", "ar": "فيزياء الشعر", "en": "Hair Physics", "icon": "wind", "status": "implemented",
     "what": "خصل بقيود طول وثني، جذورها ملزوقة بالراس، تتمايل بالحركة والهوا",
     "scene": _s("شعر بالهوا", [{"type": "jiggle", "id": "head", "x": 260, "y": 460, "r": 75, "color": "#F2C9A0", "ears": False, "tail": False,
                                 "path": [[0, 260, 460], [1.2, 520, 420], [2.4, 700, 470], [4, 700, 470]]},
                                {"type": "hair", "id": "hair", "attach": "head", "x": 260, "y": 440, "strands": 16, "length": 230, "curl": 0.4}],
                 wind={"strength": 160, "dir": [-1, 0], "turbulence": 0.5})},
    {"id": "softbody", "ar": "الأجسام الطرية", "en": "Soft Body", "icon": "circle", "status": "implemented",
     "what": "حلقة تحافظ على مساحتها (ضغط داخلي) فتنعصر وترجع: جلي، مطاط، لحم",
     "scene": _s("جلي يطيح", [{"type": "softbody", "id": "jelly", "x": 400, "y": 250, "r": 110, "material": "jelly", "vx": 120},
                              {"type": "softbody", "id": "rubber", "x": 680, "y": 120, "r": 70, "material": "rubber"}])},
    {"id": "muscle", "ar": "العضلات", "en": "Muscle Simulation", "icon": "activity", "status": "implemented",
     "what": "ألياف تنقبض حسب منحنى تفعيل فتثني الكوع، وبطن العضلة ينتفخ لأن مساحته محفوظة",
     "scene": _s("عضلة الزند", [{"type": "muscle", "id": "arm", "x": 300, "y": 520}], ground=None)},
    {"id": "rigid", "ar": "الأجسام الصلبة", "en": "Rigid Body", "icon": "box", "status": "implemented",
     "what": "صناديق ودوائر ومثلثات بمطابقة الشكل (ما تتشوه) تتصادم وتتكدس",
     "scene": _s("صناديق تطيح", [{"type": "rigid", "id": f"b{i}", "x": 380 + i * 60, "y": 120 + i * -90, "size": 100, "angle": i * 17,
                                  "material": "wood" if i % 2 else "metal", "shape": ["box", "box", "triangle", "circle"][i]} for i in range(4)])},
    {"id": "fluid", "ar": "السوائل", "en": "Fluid Simulation", "icon": "droplet", "status": "implemented",
     "what": "جسيمات PBF تحافظ على كثافتها (ماي، عسل، زيت) وتنرسم كسطح واحد متصل",
     "scene": _s("ماي ينكب", [{"type": "fluid", "id": "water", "x": 140, "y": 260, "w": 260, "h": 300, "material": "water"},
                              {"type": "rigid", "id": "rock", "x": 640, "y": 800, "size": 120, "material": "stone", "static": True}], seconds=3)},
    {"id": "wind", "ar": "الرياح", "en": "Wind Simulation", "icon": "wind", "status": "implemented",
     "what": "مجال رياح باتجاه وقوة وهبات واضطراب، يسحب القماش والشعر والدخان والثلج",
     "scene": _s("علم بعاصفة", [{"type": "flag", "id": "flag", "x": 250, "y": 200, "w": 380, "h": 230, "material": "cotton", "color": "#2A9D8F"},
                               {"type": "particles", "kind": "snow", "id": "snow"}],
                 wind={"strength": 300, "dir": [1, -0.05], "gust": 0.7, "turbulence": 0.7})},
    {"id": "fire", "ar": "النار والدخان", "en": "Fire & Smoke", "icon": "flame", "status": "implemented",
     "what": "جسيمات حارة تطوف بالطفو وتبرد (أبيض ← أصفر ← برتقالي ← أحمر) ودخان يتوسع ويتلاشى",
     "scene": _s("نار مخيم", [{"type": "fire", "id": "campfire", "x": 500, "y": 860, "w": 90}], wind={"strength": 40, "dir": [1, 0]})},
    {"id": "particles", "ar": "الجسيمات", "en": "Particle Physics", "icon": "sparkles", "status": "implemented",
     "what": "رمل حبيبي يتكوم بالاحتكاك، ثلج يتراكم على الأرض، مطر يطشر، كونفيتي",
     "scene": _s("رمل وثلج", [{"type": "sand", "id": "sand", "x": 380, "y": 120, "w": 200, "h": 220},
                              {"type": "particles", "kind": "snow", "id": "snow"}], seconds=4)},
    {"id": "cartoon", "ar": "الفيزياء الكرتونية", "en": "Cartoon Physics", "icon": "smile", "status": "implemented",
     "what": "مط وعصر بالسرعة والضربة، تعليق بالقمة، تحضير قبل القفزة، ومسحة حركة",
     "scene": _s("كرة كرتونية", [{"type": "cartoon_ball", "id": "toon", "x": 200, "y": 250, "r": 70, "vx": 260}],
                 cartoon={"squash": 1.0, "stretch": 1.0, "hang": 0.6, "anticipation": 0.5, "smear": 0.6})},
    {"id": "secondary", "ar": "الحركة الثانوية", "en": "Secondary Motion", "icon": "repeat", "status": "implemented",
     "what": "الجسم الأساسي يمشي بمسار، والأذنين والذيل يلحقون ويرتدون ويتأخرون تلقائياً",
     "scene": _s("مخلوق يقفز", [{"type": "jiggle", "id": "critter"}])},
    {"id": "ground", "ar": "التلامس الأرضي", "en": "Ground Contact", "icon": "footprints", "status": "implemented",
     "what": "مشي بدورة خطوات: القدم تنقفل بالأرض وقت الارتكاز (ما تزحلق)، الركبة تنحل بالقيود",
     "scene": _s("شخصية تمشي", [{"type": "walker", "id": "walker", "x": 180, "speed": 140},
                                {"type": "cape", "id": "cape", "attach": "walker", "x": 175, "y": 545, "w": 90, "h": 170, "cols": 7, "rows": 9, "pin": "corners", "material": "silk", "z": 1}],
                 seconds=4)},
    {"id": "multi", "ar": "تعدد الشخصيات", "en": "Multi-Character", "icon": "users", "status": "implemented",
     "what": "عدة شخصيات طرية تتصادم وتتدافع وية بعض (كل وحدة مجموعة تصادم مستقلة)",
     "scene": _s("تدافع", [{"type": "crowd", "id": "gang", "count": 3}])},
]

BY_ID = {s["id"]: s for s in SYSTEMS}


def preset(sid: str) -> dict:
    if sid not in BY_ID:
        raise KeyError(sid)
    return copy.deepcopy(BY_ID[sid]["scene"])


def listing() -> list[dict]:
    return [{k: v for k, v in s.items() if k != "scene"} for s in SYSTEMS]
