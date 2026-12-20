"""المشرف: يقرأ الطلب (فصحى أو عراقي)، يحدد نوع المهمة، ويختار أقل فريق يكفي ويرتب مراحله.
قرار المشرف ما يحتاج طلب نموذج (أسرع وأرخص)؛ وبعد ما يخطط المخطط، المشرف يضيف الوكلاء الي طلبهم المخطط
إذا كانوا ضمن المسموح للمهمة وما تجاوزنا حد الخطوات. وبعد الناقد يقرر إذا الرسام يعيد مرة وحدة.
"""
from __future__ import annotations

import re

IRAQI = re.compile(r"(شلون|شنو|اريد|أريد|سويلي|سوي|خلي|هواية|هسه|هسة|ماكو|اكو|أكو|ليش|وين|شكد|بلش|كلش|زين|مال |دا |راح |يمعود|ابي|اكدر|أكدر)")
PATTERNS = [
    ("pixel", r"(بكسل|بيكسل|pixel|سبرايت|sprite|8.?bit|ثمان بت|رسم مربعات)"),
    ("episode", r"((سوي|سوّي|اكتب|ألف|الف|اصنع|جهز|جهّز|ابني|اريد|أريد|مصنع).{0,14}(حلقة|حلقه|حلقات|ايبسود|episode))|مصنع الحلقات"),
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
    # مصنع الحلقات: فكرة → كوميديا وتقطيع → ستوري بورد وحوار وكاميرا → إنتاج وذاكرة العالم → ناقد، وبالأخير موافقة المستخدم
    "episode": [["planner", "comedy_director", "scene_breakdown"], ["storyboard", "dialogue", "camera_director"], ["production", "world_keeper"], ["critic"]],
}
# مساعدين متخصصين ينضافون لأول مرحلة (بالتوازي، فما يزيدون مراحل) حسب كلمات الطلب
HELPERS = [
    ("hands", r"(ايد|إيد|يد |يده|يدها|ايده|ايدها|أصابع|اصابع|اصبع|إصبع|كف|قبضة|مسك|ماسك|يأشر|يأشّر|يلوح|يصفق|hand|finger)", {"character", "draw", "animation", "continue"}),
    ("physics", r"(ينط|يقفز|قفز|يطيح|يوكع|طاح|يركض|يدفع|يرمي|ينصدم|ضرب|يتزحلق|يرتد|كرة|bounce|jump)", {"animation"}),
    ("geometry", r"(منظور|زاوية|من فوق|من جوه|بناء|أشكال|اشكال|هندس|perspective)", {"character", "draw", "scene"}),
    ("turnaround", r"(من الجنب|من الخلف|من ورا|ربع|3/4|زوايا|كل الزوايا|turnaround|من الأمام والخلف)", {"character", "draw"}),
    ("camera_director", r"(كاميرا|قرّب|قرب على|زوم|zoom|ابعد|تتبع|يتابع|اهتزاز|هزة)", {"animation", "scene"}),
    ("comedy_director", r"(غبي|اغبياء|أغبياء|يضحك|مضحك|نكتة|كوميدي|مقلب|فشلة)", {"animation", "scene", "story"}),
]
# الوكلاء الي يكدر المخطط يضيفهم لكل نوع (مرحلة قبل الرسام)
EXTRA_OK = {
    "draw": {"background", "character_bible", "researcher"},
    "character": {"background", "researcher", "animator"},
    "scene": {"character_bible", "dialogue", "researcher"},
    "animation": {"background", "storyboard", "researcher"},
    "story": {"dialogue", "background", "character_bible"},
    "production": {"animator", "background", "dialogue"},
    "episode": {"background", "character_bible", "animator"},
}
DRAWS = {"character", "draw", "animation", "scene", "continue"}
TASK_TYPES = {"episode", "auto", "art", "character", "animation", "story", "production", "code", "research", "environment", "scene", "draw", "continue"}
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
    # محرك العظام OpenBone: وكيل خاص يبني الشخصية بأدوات الخادم الأصلي (openbone_agent)
    if t == "openbone" or re.search(r"openbone|open bone|اوبن ?بون|أوبن ?بون|محرك العظام|غرفة العظام|بالعظام", m):
        return "openbone"
    if t == "pixel" or "pixel" in hits:   # غرفة البكسل: محرك ووكيل خاص (pixel_agent)
        return "pixel"
    if "episode" in hits:   # «سوي حلقة» أوضح من كلمات الأخطاء (مثل «يعلقون صورة» ≠ «التطبيق يعلق»)
        return "episode"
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


def helpers(kind: str, message: str, stages: list[list[str]], max_steps: int) -> list[list[str]]:
    """يضيف المتخصصين الي يحتاجهم الطلب لأول مرحلة (بالتوازي). ما يكرر وكيل موجود ولا يتجاوز حد الخطوات."""
    if not stages:
        return stages
    have = {a for s in stages for a in s}
    room = max_steps - sum(len(s) for s in stages) - 2   # نخلي مجال لإعادة رسم وتكملة
    add = [a for a, rx, kinds in HELPERS if kind in kinds and a not in have and re.search(rx, (message or "").lower())][:max(0, min(2, room))]
    if not add:
        return stages
    return [stages[0] + add] + [list(s) for s in stages[1:]]
