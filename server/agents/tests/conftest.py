import json
import os
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
_tmp = tempfile.mkdtemp(prefix="shk-agents-")
os.environ.setdefault("SHAKHBAT_HOME", _tmp)
os.environ.setdefault("DATA_DIR", _tmp + "/data")
os.environ.setdefault("API_BEARER_TOKEN", "test-token")
os.environ.setdefault("AGENT_PROVIDERS", "kilo")

LAYERED = {"say": "رسمت الشخصية بطبقات", "plan": "...", "next": "wait", "canvas": "same", "actions": [
    *[x for n, cx in (("body", 500), ("head", 500), ("eyes", 500), ("mouth", 500), ("arm_r", 380), ("arm_l", 620), ("leg_r", 450), ("leg_l", 550))
      for x in ({"t": "part", "name": n, "label": n}, {"t": "fill_ellipse", "cx": cx, "cy": 500, "rx": 60, "ry": 90, "color": "#F2C28B"},
                {"t": "brush", "tool": "pen", "color": "#1A1A1A", "size": 8}, {"t": "ellipse", "cx": cx, "cy": 500, "rx": 60, "ry": 90})],
    {"t": "line", "pts": [[200, 200], [800, 850]]}]}
SINGLE = {"say": "رسمت", "next": "wait", "actions": [{"t": "part", "name": "char", "label": "الشخصية"},
                                                     {"t": "fill_ellipse", "cx": 500, "cy": 500, "rx": 200, "ry": 300, "color": "#F2C28B"},
                                                     {"t": "ellipse", "cx": 500, "cy": 500, "rx": 200, "ry": 300}]}

OUT = {
    "planner": {"goal": "شخصية كرتونية قابلة للتحريك", "steps": [{"agent": "character_bible", "task": "هوية"}], "agents": ["character_bible", "art_director", "drawing", "critic"]},
    "art_director": {"style": "كرتوني نظيف", "palette": [{"name": "جلد", "hex": "#F2C28B"}], "line": {"color": "#1A1A1A", "size": 8}, "composition": "وسط", "lighting": "ناعمة"},
    "character_bible": {"name": "زرزور", "face": "مدور", "eyes": "كبيرة", "colors": {"skin": "#F2C28B", "shirt": "#3A7BD5"}, "outfit": "قميص أزرق",
                        "proportions": "3 رؤوس", "body": "قصير", "parts": ["body", "head", "arm_r", "arm_l"], "must_keep": ["القميص الأزرق"]},
    "animator": {"method": "fbf", "fps": 12, "frames": [{"index": 0, "pose": "واكف"}, {"index": 1, "pose": "يلوح"}], "timing": "سريع", "principles": ["تمهيد"], "bone_motions": []},
    "storyboard": {"shots": [{"n": 1, "camera": "واسعة", "action": "يدخل", "duration_s": 2}, {"n": 2, "camera": "قريبة", "action": "يبتسم", "duration_s": 1}]},
    "background": {"setting": "حديقة", "horizon_y": 600, "elements": [{"name": "tree", "box": [50, 200, 250, 650], "color": "#2E8B57"}], "lighting": "عصر"},
    "dialogue": {"lines": [{"speaker": "زرزور", "text": "هلو!", "emotion": "فرح"}], "dialect": "العراقية"},
    "critic": {"verdict": "ok", "score": 8, "issues": []},
    "researcher": {"answer": "العيون الكبيرة تعطي براءة", "facts": [], "inferred": ["استنتاج"]},
    "production": {"stages": [{"name": "رسم", "owner_agent": "drawing"}], "export": {"format": "MP4", "fps": 12}, "risks": []},
    "code_engineer": {"diagnosis": "NPE", "root_cause": "قيمة فارغة", "fix": [{"file": "A.kt", "change": "?."}], "tests": ["اختبار"]},
    "qa": {"passed": True, "report": "كله تمام"},
    "comedy_director": {"premise": "يحاولون يعلقون صورة", "beats": [{"t": 0, "what": "يدق مسمار"}, {"t": 3, "what": "الحايط يطيح", "silence_s": 1}],
                        "gags": ["المطرقة بالمقلوب"], "sfx": [{"t": 3, "sound": "طاخ"}]},
    "scene_breakdown": {"scenes": [{"n": 1, "place": "غرفة", "shots": [{"n": 1, "characters": ["برق"], "background": "غرفة", "action": "يدق", "duration_s": 3},
                                                                        {"n": 2, "characters": ["برق"], "background": "غرفة", "action": "يطيح", "duration_s": 2}]}]},
    "camera_director": {"shots": [{"n": 1, "keys": [{"at": 0, "zoom": 1}, {"at": 1, "zoom": 2, "shake": 0.5}], "why": "صدمة", "transition": "قطع"}]},
    "hands": {"hands": [{"side": "right", "gesture": "مسكة مطرقة", "fingers": 4}], "avoid": ["خمس أصابع"]},
    "physics": {"moves": [{"name": "قفزة", "anticipation": {"frames": 3}}]},
    "geometry": {"horizon_y": 600, "shapes": [{"part": "head", "shape": "circle", "box": [400, 100, 600, 300]}], "order": ["body", "head"]},
    "turnaround": {"guides": {"top": 100, "feet": 900}, "views": [{"view": "front"}, {"view": "side"}]},
    "world_keeper": {"places": [{"name": "بيت برق", "desc": "طابق واحد", "x": 300, "y": 400}], "relations": [{"a": "برق", "rel": "جار", "b": "ليمون"}],
                     "facts": [], "conflicts": []},
}


def fake_factory(drawing_outputs=None, override=None):
    """نموذج وهمي (Mock) للاختبارات البنيوية فقط: يرجع JSON ثابت لكل وكيل. ما يثبت الاتصال بنموذج حقيقي."""
    seq = list(drawing_outputs or [LAYERED])
    calls = []

    async def fake(system, messages, agent, max_tokens):
        calls.append((agent, messages[-1]["content"]))
        if agent == "drawing":
            o = seq.pop(0) if len(seq) > 1 else seq[0]
            return json.dumps(o, ensure_ascii=False)
        o = (override or {}).get(agent, OUT[agent])
        return "```json\n" + json.dumps(o, ensure_ascii=False) + "\n```"
    fake.calls = calls
    return fake
