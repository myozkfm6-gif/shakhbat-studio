"""المشرف: يقرأ الطلب (فصحى أو عراقي)، يحدد نوع المهمة، ويختار أقل فريق يكفي ويرتب مراحله.
قرار المشرف ما يحتاج طلب نموذج (أسرع وأرخص)؛ وبعد ما يخطط المخطط، المشرف يضيف الوكلاء الي طلبهم المخطط
إذا كانوا ضمن المسموح للمهمة وما تجاوزنا حد الخطوات. وبعد الناقد يقرر إذا الرسام يعيد مرة وحدة.
"""
from __future__ import annotations

import re

IRAQI = re.compile(r"(شلون|شنو|اريد|أريد|سويلي|سوي|خلي|هواية|هسه|هسة|ماكو|اكو|أكو|ليش|وين|شكد|بلش|كلش|زين|مال |دا |راح |يمعود|ابي|اكدر|أكدر)")
PATTERNS = [
    ("code", r"(كود|برمج|خطأ برمجي|خطا برمجي|استثناء|exception|crash|كراش|يطفي|ينهار|bug|باگ|بك |stack|kotlin|gradle|python|يعلق|تعليق التطبيق|سجل الأخطاء|تقرير أخطاء)"),
    ("research", r"(شلون ارسم|كيف ارسم|كيف أرسم|شلون أرسم|اشرح|علمني|علّمني|قاعدة|نصيحة|نصائح|مبادئ|شنو الفرق|ليش |لماذا|ما هي|ما هو|مرجع|كتاب)"),
    ("production", r"(إنتاج|انتاج|حلقة|مسلسل|جدول|مراحل|خطة إنتاج|تصدير|صدّر|صدر الفيديو|رندر)"),
    ("story", r"(قصة|قصه|حوار|سيناريو|نص الحلقة|يحچون|يحكون|كلام بين)"),
    ("animation", r"(حرك|حرّك|تحريك|انيميشن|أنيميشن|إطار|اطار|فريم|يمشي|يركض|ينط|يقفز|يطير|يرقص|يلوح|حركة|متحركة|متحرك|loop|لوب)"),
    ("scene", r"(مشهد|منظر|خلفية|بيئة|غرفة|شارع|غابة|حديقة|مدينة|بحر|سماء|فضاء|ستوري ?بورد|لقطات|لقطة)"),
    ("character", r"(شخصية|شخصيه|كاركتر|character|بطل|بطلة|ماسكوت)"),
]

# المراحل: كل عنصر قائمة وكلاء يشتغلون بالتوازي (محدود بحد التوازي بالعميل)
# كل قائمة داخلية = مرحلة تشتغل بالتوازي. المخطط يشتغل ويا الي ما يحتاجون خطته (أسرع بمرحلة كاملة)
TEAMS: dict[str, list[list[str]]] = {
    "character": [["planner", "character_bible", "art_director"], ["drawing"], ["critic"]],
    "draw": [["art_director"], ["drawing"], ["critic"]],
    "animation": [["planner", "character_bible"], ["animator"], ["drawing"], ["qa"]],
    "scene": [["planner", "storyboard", "background"], ["art_director"], ["drawing"], ["critic"]],
    "story": [["planner", "storyboard"], ["dialogue"], ["critic"]],
    "code": [["researcher"], ["code_engineer"], ["qa"]],
    "research": [["researcher"], ["qa"]],
    "production": [["planner", "storyboard"], ["production"], ["qa"]],
    "continue": [["drawing"]],
}
# الوكلاء الي يكدر المخطط يضيفهم لكل نوع (مرحلة قبل الرسام)
EXTRA_OK = {
    "draw": {"background", "character_bible", "researcher"},
    "character": {"background", "researcher", "animator"},
    "scene": {"character_bible", "dialogue", "researcher"},
    "animation": {"background", "storyboard", "researcher"},
    "story": {"dialogue", "background", "character_bible"},
    "production": {"animator", "background", "dialogue"},
}
DRAWS = {"character", "draw", "animation", "scene", "continue"}
TASK_TYPES = {"auto", "art", "character", "animation", "story", "production", "code", "research", "environment", "scene", "draw", "continue"}
ALIASES = {"art": "draw", "environment": "scene"}


def dialect(text: str) -> str:
    return "العراقية" if IRAQI.search(text or "") else "العربية الفصحى"


def classify(message: str, task_type: str = "auto") -> str:
    t = ALIASES.get(task_type, task_type)
    if t != "auto" and t in TEAMS:
        return t
    m = (message or "").lower()
    # «قابلة للتحريك / جاهزة للتحريك» وصف للشخصية (طبقات وأجزاء منفصلة)، مو طلب تحريك هسه
    m = re.sub(r"(قابل[ةه]?|جاهز[ةه]?|صالح[ةه]?) لل?تحريك", " ", m)
    hits = [k for k, rx in PATTERNS if re.search(rx, m)]
    if "code" in hits:
        return "code"
    if "animation" in hits:
        return "animation"
    if "scene" in hits and ("story" not in hits or re.search(r"(ارسم|أرسم|رسم)", m)):
        return "scene"
    if "story" in hits:
        return "story"
    if "production" in hits:
        return "production"
    if "character" in hits:
        return "character"
    if "research" in hits and (re.search(r"(شلون|كيف|ليش|لماذا|علمني|علّمني|اشرح)", m) or not re.search(r"(ارسم|أرسم|ارسملي|سويلي رسمة)", m)):
        return "research"
    return "draw"


def team(kind: str, explicit: list[str] | None = None) -> list[list[str]]:
    if explicit:
        return [[a] for a in explicit]
    return [list(s) for s in TEAMS[kind]]


def extend_after_plan(kind: str, stages: list[list[str]], idx: int, planner_out: dict | None, max_steps: int) -> list[list[str]]:
    """بعد المخطط: يضيف الوكلاء الي طلبهم إذا مسموحين ومو موجودين، كمرحلة وحدة قبل الرسام/المرحلة الأخيرة."""
    if not isinstance(planner_out, dict):
        return stages
    want = planner_out.get("agents") or []
    if not isinstance(want, list):
        return stages
    have = {a for s in stages for a in s}
    add = [a for a in want if isinstance(a, str) and a in EXTRA_OK.get(kind, set()) and a not in have]
    budget = max_steps - sum(len(s) for s in stages)
    add = add[:max(0, budget)][:2]
    if not add:
        return stages
    pos = next((i for i, s in enumerate(stages) if "drawing" in s), len(stages) - 1)
    pos = max(pos, idx + 1)
    return stages[:pos] + [add] + stages[pos:]
