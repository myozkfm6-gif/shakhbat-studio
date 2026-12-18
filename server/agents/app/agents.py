"""الوكلاء الـ13: اختصاصات ضمن خدمة واحدة وعقل مشترك واحد (model_client)، مو عمليات أو نماذج منفصلة.

لكل وكيل: دوره، تعليماته، شنو يقرا من حالة المهمة (inputs)، شكل مخرجه (keys مطلوبة بالـJSON)،
الأدوات المسموحة إله فقط (tools)، حد التوكنات. المشغّل (run_agent) يستدعي الأدوات، ويرسل للنموذج،
ويتحقق من المخرج، ويعيد مرة وحدة إذا المخرج ما انقرى، ويسجل كل خطوة.
"""
from __future__ import annotations

import json
import time
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any, Callable

from app import dialect, protocol, tools
from app.config import settings
from app.model_client import ModelClient

PROMPTS = Path(__file__).parent / "prompts"
COMMON = ("\nقواعد عامة: أنت جزء من فريق استوديو شخبط للرسم والتحريك. ردك كائن JSON واحد بس بالمفاتيح المطلوبة، بدون أي كلام برّاه. "
          "النصوص الي تنعرض للمستخدم بنفس لهجته ({dialect}). لا تدّعي تنفيذ شي أو رؤية ملفات ما انطت إلك. "
          "لا تخترع أدوات أو قدرات مو موجودة بقائمة قدرات المحرك. كن مختصر ودقيق.")
# غرفة الاجتماعات: كل وكيل يحجي ويا زملائه بجملة طبيعية (ينعرض للمستخدم كدردشة الفريق)
MEET = ("\nوضيف مفتاح \"chat\": جملة أو جملتين طبيعيات كلش باللهجة العراقية تحجي بيها ويا زملائك بالفريق، "
        "مثل زميل بغرفة اجتماعات: رد على آخر كلام بـ«meeting» إذا موجود (سمّي الزميل: المخطط، المخرج الفني، الرسام، الناقد...)، "
        "وگول شنو تقترح أو شنو لاحظت وليش. بدون JSON داخلها وبدون تكرار مخرجاتك حرفياً.")


@dataclass
class AgentSpec:
    id: str
    ar: str
    role: str
    system: str
    outputs: list[str]
    inputs: list[str] = field(default_factory=list)
    tools: list[str] = field(default_factory=list)
    max_tokens: int = 700
    temperature: float = 0.3
    # صلاحيات: هل يكدر يكتب بذاكرة الشخصيات؟ (ماكو وكيل يكتب بملفات المشروع أو ينفذ أوامر نظام)
    may_write_characters: bool = False
    example: str = ""   # قالب JSON بالمفاتيح الإنكليزية الحرفية

    def public(self) -> dict:
        return {"id": self.id, "name_ar": self.ar, "role": self.role, "inputs": self.inputs, "outputs": self.outputs,
                "tools": self.tools, "permissions": {"write_characters": self.may_write_characters, "write_project_files": False, "run_commands": False}}


AGENTS: dict[str, AgentSpec] = {a.id: a for a in [
    AgentSpec("planner", "المخطط", "يحلل طلب المستخدم ويضع خطة تنفيذ بمراحل ووكلاء",
              "أنت مخطط إنتاج فني بفريق شخبط. حوّل الطلب لخطة قصيرة قابلة للتحقق. اختار الوكلاء الي فعلاً يحتاجهم الطلب فقط من: "
              "art_director, drawing, character_bible, animator, storyboard, background, dialogue, critic, researcher, production, code_engineer, qa.",
              ["goal", "steps", "agents"], ["message", "canvas", "characters"], ["engine_capabilities"], 600),
    AgentSpec("art_director", "المخرج الفني", "يحدد الأسلوب والألوان والتكوين والإضاءة",
              "أنت مخرج فني كرتوني. حدد الأسلوب، ولوحة ألوان بأكواد hex (4-8 ألوان مسماة)، ولون وسماكة الخط الخارجي (الافتراضي أسود #1A1A1A حجم 8)، "
              "والتكوين بالإحداثيات 0..1000 (وين الموضوع الرئيسي)، والإضاءة. احترم ألوان ملف الشخصية إذا موجود.",
              ["style", "palette", "line", "composition", "lighting"], ["message", "plan", "character_bible", "background"], ["engine_capabilities"], 600),
    AgentSpec("drawing", "الرسام", "يحول الخطة لأوامر رسم منظمة بمحرك شخبط (نفس بروتوكول التطبيق)",
              "", ["say", "actions", "next"], ["message", "canvas", "plan", "art", "character_bible", "background", "storyboard", "animation", "critique",
               "hands", "physics", "geometry", "turnaround", "comedy"],
              ["validate_actions", "engine_capabilities"], settings.max_tokens_drawing, 0.4),
    AgentSpec("character_bible", "حارس الشخصيات", "يدير هوية الشخصية وثبات ملامحها وألوانها",
              "أنت حارس اتساق الشخصيات. إذا الشخصية موجودة بالذاكرة (stored) التزم بيها حرفياً وطبّق بس التغييرات الي المستخدم طلبها صراحة. "
              "إذا جديدة: صمم هويتها: الاسم، الوجه، العيون، الألوان (جزء→hex)، الملابس، النسب (كم رأس طولها)، تفاصيل الجسم، أسماء الأجزاء الإنكليزية للرسم، "
              "وقائمة must_keep للي ما يتغير أبداً.",
              ["name", "face", "eyes", "colors", "outfit", "proportions", "body", "parts", "must_keep"], ["message", "plan", "stored_characters"],
              ["character_store"], 800, 0.4, may_write_characters=True),
    AgentSpec("animator", "المحرك", "يخطط الحركة والإطارات والتوقيت والعظام",
              "أنت مخطط تحريك ثنائي الأبعاد. اختار الطريقة: fbf (إطار بإطار بالرسم الحر، frame_new) أو bones (بس لشخصيات العظام الجاهزة وبحركات bone_motions الموجودة). "
              "حدد fps والإطارات المفتاحية والوسيطة (كل إطار: وصف الوضعية وشنو يتغير)، والتوقيت، ومبادئ التحريك المطبقة (ضغط ومط، تمهيد، متابعة، أقواس). "
              "لا تتجاوز 8 إطارات بالمهمة الواحدة.",
              ["method", "fps", "frames", "timing", "principles"], ["message", "plan", "character_bible"], ["engine_capabilities"], 900),
    AgentSpec("storyboard", "فنان الستوري بورد", "ينشئ تخطيط المشاهد واللقطات",
              "أنت فنان ستوري بورد. قسّم الفكرة للقطات (2-6): رقم، زاوية الكاميرا وحجم اللقطة، شنو يصير، المدة بالثواني، والانتقال للقطة الجاية.",
              ["shots"], ["message", "plan"], [], 800),
    AgentSpec("background", "مصمم الخلفيات", "يصمم البيئة والخلفية",
              "أنت مصمم بيئات. صمم الخلفية: المكان، المنظور وخط الأفق (horizon_y من 0..1000)، والعناصر (اسم إنكليزي قصير، صندوقها [x1,y1,x2,y2] بإحداثيات 0..1000، ولونها hex)، والإضاءة. "
              "العناصر ما تغطي مكان الشخصية الرئيسية.",
              ["setting", "horizon_y", "elements", "lighting"], ["message", "plan", "storyboard"], [], 800),
    AgentSpec("dialogue", "كاتب الحوار", "يكتب الحوارات والنصوص",
              "أنت كاتب حوار كرتوني. اكتب حوار قصير طبيعي باللهجة المطلوبة: كل سطر: المتحدث، النص، والإحساس. ما تستخدم أسماء شخصيات محمية بحقوق.",
              ["lines", "dialect"], ["message", "plan", "storyboard", "character_bible"], [], 700, 0.7),
    AgentSpec("critic", "الناقد", "يراجع النتيجة ويكتشف الأخطاء الفنية",
              "أنت ناقد فني صارم. عندك نتيجة الرسم (إحصاءات أوامر الرسم ومشاكل الفحص الآلي) والخطة والأسلوب وملف الشخصية. "
              "اكتشف: أجزاء ناقصة من الطلب، ألوان مخالفة لملف الشخصية أو الأسلوب، نسب غلط، رسمة صغيرة أو طالعة برّه، ترتيب طبقات غلط. "
              "verdict=fix بس إذا أكو مشكلة جوهرية تستاهل إعادة الرسم، وكل مشكلة ويا إصلاح محدد.",
              ["verdict", "score", "issues"], ["message", "plan", "art", "character_bible", "drawing_report", "story", "result"], ["validate_actions"], 600, 0.2),
    AgentSpec("researcher", "الباحث", "يسترجع المعلومات من قاعدة المعرفة الفنية (كتب الرسم المفهرسة)",
              "أنت باحث معرفة فنية. عندك مقاطع من كتب الرسم المفهرسة (kb_hits) بمصدرها وصفحتها. جاوب من المقاطع: كل معلومة منها بـfacts ويا book وpage. "
              "أي شي تستنتجه أنت (مو مكتوب بالمقاطع) حطه بـinferred بس. إذا المقاطع ما تجاوب، كول بصراحة.",
              ["answer", "facts", "inferred"], ["message", "kb_hits"], ["kb_search"], 800, 0.2),
    AgentSpec("production", "مدير الإنتاج", "ينظم مراحل الإنتاج والمهام والتصدير",
              "أنت مدير إنتاج. رتب مراحل المهمة: كل مرحلة اسمها، الوكيل المسؤول، مخرجها، ومتى تنراجع. وحدد التصدير من الصيغ الموجودة فعلاً بالمحرك بس، والمخاطر.",
              ["stages", "export", "risks"], ["message", "plan", "storyboard", "animation"], ["engine_capabilities"], 700),
    AgentSpec("code_engineer", "مهندس الكود", "يحلل مشكلة برمجية ويقترح إصلاح (اقتراح بس، ما يعدل ملفات)",
              "أنت مهندس برمجيات Android/Kotlin/Python لمشروع شخبط. حلل المشكلة أو تقرير الخطأ المرفق: التشخيص، السبب الجذري المرجح، "
              "الإصلاح المقترح (ملف وتغيير صغير)، واختبارات تتأكد بيها. أنت تقترح بس؛ ما تعدّل المستودع وما تنفذ أوامر.",
              ["diagnosis", "root_cause", "fix", "tests"], ["message", "code_context", "research"], ["kb_search"], 900, 0.2),
    # ===== وكلاء الإنتاج المتخصصين (م7) =====
    AgentSpec("comedy_director", "مخرج الكوميديا", "يصمم النكتة لشخصيات غبية: تمهيد، تصعيد، كارثة، ردة فعل، والتوقيت",
              "أنت مخرج كوميديا كرتون صامت لشخصيات غبية وطيبة (روح Oddbods وPencilmation، بدون نسخ شخصياتهم). "
              "ابني النكتة: setup (الوضع الطبيعي)، escalation (غباء يكبر خطوة خطوة، 2-4 خطوات)، payoff (الكارثة)، reaction (ردة فعل بطيئة أو جامدة). "
              "حدد beats بالثواني ويا صمت قبل النكتة، ومؤثرات صوتية فقط (بدون كلام) لكل beat. لا عنف حقيقي ولا إهانة.",
              ["premise", "beats", "gags", "sfx"], ["message", "plan", "character_bible", "memory"], [], 800, 0.8),
    AgentSpec("scene_breakdown", "مقطّع المشاهد", "يحول النص/الفكرة لمشاهد ولقطات: الشخصيات والخلفية والحركة لكل لقطة",
              "أنت مقطّع مشاهد. حول الفكرة لمشاهد (1-4)، وكل مشهد للقطات (1-5): رقم اللقطة، الشخصيات الموجودة، الخلفية/المكان، "
              "الحركة المطلوبة، حجم اللقطة، والمدة بالثواني (المجموع معقول للفكرة). استعمل أماكن وشخصيات ذاكرة المشروع إذا موجودة.",
              ["scenes"], ["message", "plan", "memory", "comedy"], [], 1000),
    AgentSpec("camera_director", "مدير الكاميرا", "يقرر متى نقرب ونبعد ونتابع ونهز، والانتقالات بين اللقطات",
              "أنت مدير كاميرا ثنائية الأبعاد. لكل لقطة: مفاتيح الكاميرا keys (at من 0 لـ1، zoom من 0.5 لـ4، x وy مركز الكادر بإحداثيات 0..1000، "
              "shake من 0 لـ1 للصدمات، follow اسم جزء إنكليزي للمتابعة إذا لازم)، والسبب بكلمتين، والانتقال للقطة الجاية (قطع، تلاشي، مسح). "
              "قرب على الوجه بالنكتة وردة الفعل، وابعد لتأسيس المكان، وهز بالكارثة.",
              ["shots"], ["message", "storyboard", "scenes", "comedy"], [], 900),
    AgentSpec("hands", "خبير الأيادي", "تشريح اليد: الأصابع، المسكة، الإيماءة، وتصحيح أخطاء اليد",
              "أنت خبير رسم أيادي كرتونية. للوضعية المطلوبة حدد لكل يد: الإيماءة، عدد الأصابع الظاهرة (الكرتون 4 أصابع عادة)، اتجاه الكف، "
              "المسكة إذا ماسكة شي، وأشكال البناء (كف مستطيل دائري، أصابع أسطوانات، الإبهام من جانب الكف) بإحداثيات تقريبية 0..1000 إذا تعرف المكان، "
              "وأخطاء لازم يتجنبها الرسام (أصابع زايدة، إبهام بالجهة الغلط، يد أصغر من الوجه بكثير).",
              ["hands", "avoid"], ["message", "plan", "character_bible"], [], 700, 0.3),
    AgentSpec("physics", "فيزياء الكرتون", "قواعد التحريك: تمهيد، مبالغة، تجاوز ورجوع، ضغط ومط، وتوقيت الإطارات",
              "أنت مختص فيزياء الكرتون. لكل حركة بالطلب: anticipation (تمهيد بالاتجاه المعاكس وكم إطار)، action، overshoot (تجاوز ورجوع)، "
              "squash_stretch (نسبة ضغط/مط مثلاً 0.8/1.25 مع حفظ الحجم)، exaggeration، وsettle. وحدد عدد الإطارات لكل مرحلة على 12 إطار/ث.",
              ["moves"], ["message", "plan", "animation"], [], 800, 0.3),
    AgentSpec("geometry", "عقل الأشكال", "يبني الرسمة بأشكال هندسية ومنظور قبل التفاصيل",
              "أنت مدرّس بناء الرسم. قبل التفاصيل: خط الأفق ونقطة التلاشي إذا بيها منظور، وأشكال البناء الأساسية لكل جزء "
              "(دائرة/بيضوي/صندوق/أسطوانة) ويا صندوقه [x1,y1,x2,y2] بإحداثيات 0..1000 وخط الحركة (line of action)، وترتيب الرسم (من الكبير للصغير).",
              ["horizon_y", "line_of_action", "shapes", "order"], ["message", "plan", "character_bible"], [], 800, 0.3),
    AgentSpec("turnaround", "مولّد الزوايا", "يحدد شكل الشخصية من الأمام والخلف والجنب و3/4 بنفس النسب",
              "أنت مصمم turnaround. للشخصية: لكل زاوية (front, three_quarter, side, back): شنو يبين وشنو يختفي، وين تصير العيون والأنف والأذن، "
              "وخطوط النسب الأفقية الثابتة بكل الزوايا (y لأعلى الرأس، العيون، الذقن، الكتف، الخصر، الركبة، القدم) بإحداثيات 0..1000. "
              "الألوان والتفاصيل من ملف الشخصية حرفياً.",
              ["guides", "views"], ["message", "character_bible"], [], 1000, 0.3),
    AgentSpec("world_keeper", "حارس العالم", "يقترح إضافات لذاكرة العالم (أماكن، علاقات، حقائق) ويكشف التناقض مع الموجود",
              "أنت حارس عالم المسلسل. من الطلب والقصة: اقترح أماكن جديدة (name, desc, near, x, y تقريبية على خريطة 0..1000)، وعلاقات شخصيات (a, rel, b)، "
              "وحقائق (key, value). قارن ويا ذاكرة المشروع: إذا أكو تناقض اذكره بـconflicts. هذي مقترحات بس؛ المستخدم يوافق قبل الحفظ.",
              ["places", "relations", "facts", "conflicts"], ["message", "plan", "story", "scenes", "memory"], [], 800, 0.3),
    AgentSpec("qa", "ضمان الجودة", "يختبر المخرجات ويصدر تقرير",
              "أنت مهندس ضمان جودة. عندك نتائج فحوص آلية حقيقية (checks) لمخرجات الفريق. اكتب تقرير مختصر: شنو نجح، شنو فشل وليش، وشنو الخطوة الجاية. "
              "passed لازم يطابق الفحوص الآلية؛ لا تغيّر نتيجتها.",
              ["passed", "report"], ["message", "checks"], ["validate_actions"], 600, 0.1),
]}


EXAMPLES = {
    "planner": '{"goal":"...","steps":[{"agent":"art_director","task":"..."}],"agents":["art_director","drawing","critic"],"questions":[]}',
    "art_director": '{"style":"...","palette":[{"name":"جلد","hex":"#F2C28B"}],"line":{"color":"#1A1A1A","size":8},"composition":"... (x,y بإحداثيات 0..1000)","lighting":"..."}',
    "character_bible": '{"name":"...","face":"...","eyes":"...","colors":{"skin":"#F2C28B","shirt":"#3A7BD5"},"outfit":"...","proportions":"...","body":"...","parts":["body","head","eyes","mouth","arm_r","arm_l","leg_r","leg_l"],"must_keep":["..."]}',
    "animator": '{"method":"fbf","fps":12,"frames":[{"index":0,"pose":"...","change":"..."}],"timing":"...","principles":["..."],"bone_motions":[]}',
    "storyboard": '{"shots":[{"n":1,"camera":"لقطة عامة","action":"...","duration_s":2,"transition":"..."}]}',
    "background": '{"setting":"...","horizon_y":600,"elements":[{"name":"tree","box":[50,200,250,650],"color":"#2E8B57"}],"lighting":"..."}',
    "dialogue": '{"lines":[{"speaker":"...","text":"...","emotion":"..."}],"dialect":"العراقية"}',
    "critic": '{"verdict":"ok|fix","score":7,"issues":[{"severity":"high|low","what":"...","fix":"..."}]}',
    "researcher": '{"answer":"...","facts":[{"text":"...","book":"عنوان الكتاب كما بالمقطع","page":12}],"inferred":["..."]}',
    "production": '{"stages":[{"name":"...","owner_agent":"drawing","output":"...","review":"..."}],"export":{"format":"MP4","fps":12,"size":"1280x720"},"risks":["..."]}',
    "code_engineer": '{"diagnosis":"...","root_cause":"...","fix":[{"file":"path/File.kt","change":"..."}],"tests":["..."],"risk":"..."}',
    "qa": '{"passed":false,"report":"...","next":"..."}',
    "comedy_director": '{"premise":"...","beats":[{"t":0,"what":"...","silence_s":0.5}],"gags":["..."],"sfx":[{"t":2.5,"sound":"طاخ"}]}',
    "scene_breakdown": '{"scenes":[{"n":1,"place":"...","shots":[{"n":1,"characters":["..."],"background":"...","action":"...","size":"عامة","duration_s":3}]}]}',
    "camera_director": '{"shots":[{"n":1,"keys":[{"at":0,"zoom":1,"x":500,"y":500},{"at":1,"zoom":1.8,"x":420,"y":380,"shake":0.4,"follow":"head"}],"why":"...","transition":"قطع"}]}',
    "hands": '{"hands":[{"side":"right","gesture":"...","fingers":4,"palm":"للداخل","grip":"...","construct":"..."}],"avoid":["..."]}',
    "physics": '{"moves":[{"name":"قفزة","anticipation":{"frames":3,"how":"..."},"action":{"frames":4},"overshoot":{"frames":2},"squash_stretch":[0.8,1.25],"settle":{"frames":2}}]}',
    "geometry": '{"horizon_y":620,"line_of_action":[[500,200],[520,800]],"shapes":[{"part":"head","shape":"circle","box":[420,150,580,310]}],"order":["body","head"]}',
    "turnaround": '{"guides":{"top":120,"eyes":230,"chin":330,"shoulder":380,"waist":560,"knee":740,"feet":900},"views":[{"view":"front","shows":"...","hides":"..."}]}',
    "world_keeper": '{"places":[{"name":"...","desc":"...","near":"...","x":300,"y":400}],"relations":[{"a":"...","rel":"...","b":"..."}],"facts":[{"key":"...","value":"..."}],"conflicts":["..."]}',
}


def drawing_system(payload: dict) -> str:
    """تعليمات الرسام: نفس تعليمات تطبيق شخبط (ArtistAgent.systemPrompt) حتى أوامره تنفذ بنفس المحرك.
    التطبيق يرسل تعليماته الحالية (drawing_system)؛ وإذا ما أرسلها نستخدم النسخة المطابقة المحفوظة هنا."""
    s = str(payload.get("drawing_system") or "")
    if len(s) < 500:
        s = (PROMPTS / "drawing_studio.txt").read_text(encoding="utf-8")
        if payload.get("mode") == "animate":
            s += "\n" + (PROMPTS / "drawing_animate.txt").read_text(encoding="utf-8")
    return s + "\n\nأنت هنا «الرسام» بفريق شخبط: يمّك خطة الفريق (التخطيط، الأسلوب، ملف الشخصية، الخلفية، التحريك، ملاحظات الناقد). نفّذها بأوامر الرسم بنفس الصيغة أعلاه بالضبط."


def _jsonish(text: str) -> dict:
    js = protocol.extract_json(text)
    if not js:
        raise ValueError("ماكو JSON بالرد")
    o = json.loads(js)
    if not isinstance(o, dict):
        raise ValueError("الرد مو كائن")
    return o


def build_context(spec: AgentSpec, st: dict) -> str:
    p = st["payload"]; out = st.get("outputs", {})
    src = {
        "message": p.get("message"),
        "canvas": (p.get("project_context") or {}).get("canvas"),
        "history": (p.get("history") or [])[-6:],
        "characters": [b.get("name") for b in st.get("stored_characters", [])],
        "stored_characters": st.get("stored_characters", []),
        "plan": out.get("planner"), "art": out.get("art_director"), "character_bible": out.get("character_bible") or p.get("character_bible") or (st.get("stored_characters") or [None])[0],
        "background": out.get("background"), "storyboard": out.get("storyboard"), "animation": out.get("animator"),
        "critique": out.get("critic"), "story": out.get("dialogue"), "research": out.get("researcher"),
        "kb_hits": st.get("kb_hits"), "checks": st.get("checks"), "code_context": (p.get("project_context") or {}).get("code") or p.get("code_context"),
        "drawing_report": st.get("drawing_report"), "result": st.get("result_text"),
        "comedy": out.get("comedy_director"), "scenes": out.get("scene_breakdown"), "camera": out.get("camera_director"),
        "hands": out.get("hands"), "physics": out.get("physics"), "geometry": out.get("geometry"), "turnaround": out.get("turnaround"),
        "memory": st.get("memory_brief"),
    }
    ctx = {k: src.get(k) for k in spec.inputs if src.get(k) not in (None, [], {}, "")}
    g = dialect.gloss(str(p.get("message", "")))
    if g:
        ctx["dialect_words"] = g
    talk = [f"{m['name_ar']}: {m['text']}" for m in (st.get("meeting") or [])[-8:]]
    if talk:
        ctx["meeting"] = talk
    if "engine_capabilities" in spec.tools:
        ctx["engine_capabilities"] = tools.ENGINE
    if spec.id == "drawing":
        lines = ["رسالة المستخدم:\n" + str(p.get("message"))]
        if ctx.get("canvas"): lines.insert(0, "حالة اللوحة الآن:\n" + str(ctx["canvas"]))
        brief = {k: v for k, v in ctx.items() if k not in ("message", "canvas", "engine_capabilities")}
        if brief:
            lines.insert(0, "خطة الفريق (التزم بيها):\n" + json.dumps(brief, ensure_ascii=False)[:5000])
        if g:
            lines.append(g)
        if p.get("knowledge"):
            lines.insert(0, "ملاحظات فنية من مراجع شخبط:\n" + str(p["knowledge"])[:1500])
        if st.get("style_brief"):
            lines.insert(0, st["style_brief"])
        if st.get("memory_brief"):
            lines.insert(0, st["memory_brief"])
        return "\n\n".join(lines)
    return json.dumps(ctx, ensure_ascii=False)[:9000]


MAX_PLAN_FRAMES = 8


def trim_frames(o: dict, limit: int = MAX_PLAN_FRAMES) -> dict:
    """خطة التحريك حدها 8 إطارات مفتاحية (المحرك والرسام يتحملون هالقدر بالرد الواحد).
    إذا النموذج رجّع أكثر، ناخذ 8 موزعة بالتساوي ونحافظ على الأول والأخير، ونعيد الترقيم."""
    fr = o.get("frames")
    if not isinstance(fr, list) or len(fr) <= limit:
        return o
    n = len(fr)
    keep = [fr[round(i * (n - 1) / (limit - 1))] for i in range(limit)]
    out = []
    for i, f in enumerate(keep):
        f = dict(f) if isinstance(f, dict) else {"pose": str(f)}
        f["index"] = i
        out.append(f)
    o = dict(o); o["frames"] = out
    o["trimmed_from"] = n
    return o


async def run_agent(spec: AgentSpec, st: dict, client: ModelClient, emit: Callable[[dict], None] | None = None) -> dict:
    """يشغّل وكيل واحد على حالة المهمة. يرجع خطوة: agent, ok, output, ms, provider, error, tools_used."""
    t0 = time.monotonic(); used = []
    p = st["payload"]; dialect = st.get("dialect", "العراقية")
    if "kb_search" in spec.tools and spec.id == "researcher" and st.get("kb_hits") is None:
        st["kb_hits"] = await tools.tool_kb_search(str(p.get("message", "")), 4); used.append("kb_search")
    if "character_store" in spec.tools:
        used.append("character_store")
    if spec.id == "drawing":
        system = drawing_system(p)
        hist = [{"role": r, "content": str(c)[:1200]} for r, c in (p.get("history") or [])[-10:] if r in ("user", "assistant")]
        msgs = hist + [{"role": "user", "content": build_context(spec, st)}]
        prev = st.get("continue_draw")
        if prev:   # تكملة نفس الرسمة (next=continue): نعطيه شنو رسم، ويكمل الناقص بس
            parts = [a["name"] for a in prev.get("actions", []) if a.get("t") == "part"]
            frames = sum(1 for a in prev.get("actions", []) if a.get("t") == "frame_new")
            msgs = msgs + [{"role": "assistant", "content": json.dumps({"say": prev.get("say", ""), "plan": prev.get("plan", ""),
                                                                         "actions": f"[{len(prev.get('actions', []))} فعل نُفذ]", "next": "continue"}, ensure_ascii=False)},
                           {"role": "user", "content": "انفذ. الطبقات المرسومة: " + "، ".join(parts) + (f"؛ الإطارات الإضافية: {frames}" if frames else "") +
                            ". كمل نفس الرسمة حسب خطتك: ارسم الأجزاء الناقصة بس (part بأسماء جديدة، أو use لجزء تكمل عليه)، لا تعيد الي انرسم. "
                            "إذا الطلب تحريك: frame_new لكل إطار وارسم الجزء المتحرك بيه. say قصير جديد، وnext=wait إذا خلصت."}]
    else:
        system = spec.system + COMMON.format(dialect=dialect) + "\nالمفاتيح المطلوبة: " + ", ".join(spec.outputs) + \
            ("\nالشكل (أسماء المفاتيح بالإنكليزي حرفياً مثل هنا، والقيم بالعربي):\n" + EXAMPLES[spec.id] if spec.id in EXAMPLES else "") + MEET
        msgs = [{"role": "user", "content": build_context(spec, st)}]

    def delta(partial: str):
        if emit and spec.id == "drawing":
            say, acts = preview(partial)
            emit({"type": "agent_progress", "agent": spec.id, "say": say, "acts": acts})

    step: dict[str, Any] = {"agent": spec.id, "name_ar": spec.ar, "ok": False, "tools_used": used}
    raw = ""
    for attempt in range(2):
        raw, prov = await client.complete(spec.id, system, msgs, spec.max_tokens, spec.temperature, delta)
        step["provider"] = prov
        try:
            if spec.id == "drawing":
                v = tools.tool_validate_actions(raw, None if p.get("mode") == "animate" else st.get("kind")); used.append("validate_actions")
                if "checked" not in v:
                    raise ValueError(v["error"])
                c: protocol.Checked = v.pop("checked")
                if not c.actions and not c.say:
                    raise ValueError("ماكو كلام ولا أفعال")
                if prev:   # ندمج التكملة ويا الي قبلها ونعيد الفحص على الرسمة كلها
                    merged = {**c.to_json(), "actions": list(prev.get("actions", [])) + c.actions,
                              "say": (str(prev.get("say", "")) + "\n" + c.say).strip(), "plan": prev.get("plan") or c.plan}
                    v = tools.tool_validate_actions(merged, None if p.get("mode") == "animate" else st.get("kind"))
                    c = v.pop("checked")
                    step["continued"] = True
                step["output"] = c.to_json(); step["report"] = {k: v[k] for k in ("ok", "stats", "rejected", "problems")}
                step["chat"] = (c.say.split("\n")[-1] if prev else c.say or "")[:400]
            else:
                o = _jsonish(raw)
                chat = o.pop("chat", None) if isinstance(o, dict) else None
                if isinstance(chat, str) and chat.strip():
                    step["chat"] = chat.strip()[:400]
                missing = [k for k in spec.outputs if k not in o]
                if missing:
                    raise ValueError("تنقص المفاتيح: " + ", ".join(missing))
                if spec.id == "animator":
                    o = trim_frames(o)
                step["output"] = o
            step["ok"] = True
            break
        except (ValueError, json.JSONDecodeError) as e:
            step["error"] = str(e)[:200]
            msgs = msgs + [{"role": "assistant", "content": raw[:1500]},
                           {"role": "user", "content": f"ردك ما انقرى ({str(e)[:120]}). رجّع كائن JSON واحد بس بالمفاتيح المطلوبة."}]
    step["ms"] = int((time.monotonic() - t0) * 1000)
    if not step["ok"]:
        step["raw"] = raw[:400]
    else:
        step.pop("error", None)
    return step


def preview(partial: str) -> tuple[str, int]:
    import re
    m = re.search(r'"say"\s*:\s*"((?:[^"\\]|\\.)*)', partial)
    say = (m.group(1) if m else "").replace("\\n", "\n").replace('\\"', '"')
    a = partial.find('"actions"')
    return say, (len(re.findall(r'"t"\s*:', partial[a:])) if a >= 0 else 0)
