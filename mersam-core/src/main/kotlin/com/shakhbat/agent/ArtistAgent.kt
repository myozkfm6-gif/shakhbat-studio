package com.shakhbat.agent

import com.shakhbat.dcp.Doc
import com.shakhbat.dcp.Problem
import com.shakhbat.dcp.Validator

/** الاتصال بالنموذج: نظام، رسائل (دور، نص)، وصورة اختيارية (PNG) ترافق آخر رسالة. يرجع نص الرد. */
fun interface Brain { fun complete(system: String, msgs: List<Pair<String, String>>, imagePng: ByteArray?): String }

/** نتيجة دور: رد الوكيل، ومستند الرسم الجاهز للتنفيذ (أو null)، ومشاكل التحقق إن وجدت. */
class AgentResult(val turn: AgentTurn, val doc: Doc?, val problems: List<Problem>, val raw: String, val quality: DrawingInspector.Report? = null)

/**
 * عقل الفنان: يرسل للنموذج شخصية شخبط ودليل الأدوات وحالة اللوحة والمحادثة، ويستلم أفعال منظمة.
 * النموذج هو الي يقرر شنو يرسم وكيف (ماكو رسومات جاهزة ولا تسلسل ثابت)؛ هذا الكود بس يتحقق ويترجم.
 * إذا الرد ما انقرى أو المحرك رفض أوامره، يرجع للنموذج مرة وحدة ويا السبب حتى يصلح.
 */
class ArtistAgent(private val brain: Brain, val mode: Mode = Mode.STUDIO) {
    enum class Mode { STUDIO, ANIMATE }

    fun respond(book: Sketchbook, history: List<Pair<String, String>>, user: String, image: ByteArray? = null, knowledge: String = ""): AgentResult {
        // التعليمات الثابتة أول شي وما تتغير بين الرسائل، فالسيرفر يعيد استخدامها من ذاكرته بدل ما يقراها كل مرة.
        // الي يتغير (ملاحظات الكتب، حالة اللوحة، الرسالة) يجي بآخر رسالة.
        val system = systemPrompt(mode)
        val notes = if (knowledge.isNotBlank()) "ملاحظات فنية من مراجع شخبط (بصياغة أصلية، التزم بيها):\n${knowledge.take(1500)}\n\n" else ""
        val ctx = "${notes}حالة اللوحة الآن:\n${book.describe()}\n\nرسالة المستخدم:\n$user"
        val msgs = history.takeLast(12) + ("user" to ctx)
        var raw = brain.complete(system, msgs, image)
        var turn = runCatching { AgentProtocol.parse(raw) }.getOrElse { e ->
            raw = brain.complete(system, msgs + ("assistant" to raw.take(1500)) + ("user" to "ردك ما انقرى (${e.message}). رجّع كائن JSON واحد بس حسب الصيغة، بدون أي كلام برّاه."), null)
            runCatching { AgentProtocol.parse(raw) }.getOrElse { AgentTurn("ما كدرت أفهم رد النموذج هالمرة. عيد الطلب بكلمات ثانية؟", emptyList(), "wait", listOf(it.message ?: "")) }
        }
        // المستخدم صرّح بفكرة جديدة والنموذج نسى "canvas":"new": ما نرسم فوق الرسمة القديمة
        if (!turn.newCanvas && turn.acts.isNotEmpty() && book.parts.isNotEmpty() && wantsNewCanvas(user)) turn = turn.copy(newCanvas = true)
        if (turn.newCanvas && book.parts.isNotEmpty()) book.reset()
        // وعد بالرسم بدون أفعال: نرجعله مرة وحدة حتى يرسم فعلاً (ما نخلي الكلام يسبق الفعل)
        if (turn.acts.isEmpty() && promisesDrawing(turn.say) && asksDrawing(user)) {
            raw = brain.complete(system, msgs + ("assistant" to raw.take(1500)) +
                ("user" to "(رسالة من التطبيق) كلت راح ترسم بس ما بعثت ولا فعل رسم. رجّع نفس الرد ويا actions الرسم الكاملة هسه."), null)
            runCatching { AgentProtocol.parse(raw) }.getOrNull()?.takeIf { it.acts.isNotEmpty() }?.let { turn = it }
            if (turn.newCanvas && book.parts.isNotEmpty()) book.reset()
        }
        val snapshot = Sketchbook.parse(book.toJson())
        var doc = book.compile(turn.acts, "agent-${System.currentTimeMillis()}")
        var problems = doc?.let { Validator.check(it, snapshot.layerKeys()) }.orEmpty()
        if (problems.isNotEmpty()) {
            // نرجّع الدفتر لحالته قبل الدور ونطلب تصحيح
            restore(book, snapshot)
            raw = brain.complete(system, msgs + ("assistant" to raw.take(1500)) +
                ("user" to "المحرك رفض أوامرك: ${problems.take(4).joinToString("؛ ") { it.ar }}. صلحها ورجّع JSON كامل للدور نفسه."), null)
            turn = runCatching { AgentProtocol.parse(raw) }.getOrElse { AgentTurn("ما زبطت أوامر الرسم. خليني أحاول بطريقة أبسط؟", emptyList(), "wait") }
            doc = book.compile(turn.acts, "agent-${System.currentTimeMillis()}")
            problems = doc?.let { Validator.check(it, snapshot.layerKeys()) }.orEmpty()
            if (problems.isNotEmpty()) { restore(book, snapshot); doc = null }
        }
        // مفتش جودة الرسم: لون بدون طلب، خطوط مرتجفة، ضربات مكسرة... جولة تصحيح وحدة بس إذا النتيجة ضعيفة
        var quality = if (doc != null && turn.acts.isNotEmpty()) DrawingInspector.inspect(turn.acts, user) else null
        if (quality != null && !quality.ok) {
            val before = Sketchbook.parse(book.toJson())
            restore(book, snapshot)
            val fixRaw = brain.complete(system, msgs + ("assistant" to raw.take(1500)) +
                ("user" to "(مفتش جودة الرسم) ${quality.summaryAr()}. صلّح هالمشاكل ورجّع JSON كامل للدور نفسه."), null)
            val fixed = runCatching { AgentProtocol.parse(fixRaw) }.getOrNull()?.takeIf { it.acts.isNotEmpty() }
            val fixedDoc = fixed?.let { book.compile(it.acts, "agent-${System.currentTimeMillis()}") }
            val fixedProblems = fixedDoc?.let { Validator.check(it, snapshot.layerKeys()) }.orEmpty()
            val q2 = fixed?.let { DrawingInspector.inspect(it.acts, user) }
            if (fixed != null && fixedDoc != null && fixedProblems.isEmpty() && q2 != null && q2.score > quality.score) {
                turn = fixed; doc = fixedDoc; raw = fixRaw; quality = q2
            } else restore(book, before)   // التصحيح ما حسّن: نرجع للرسمة الأولى
        }
        return AgentResult(turn, doc, problems, raw, quality)
    }

    private fun wantsNewCanvas(user: String) = Regex("(فكرة|رسمة|لوحة|شغلة) (ثانية|جديدة|ثاني|غير)|لوحة فارغة|من الصفر|شي ثاني تماماً|شي ثاني تماما").containsMatchIn(user)
    private fun promisesDrawing(say: String) = Regex("(راح|رح|هسه|خليني|أبدي|ابدي|أبدأ|ابدأ|أرسم|ارسم|أسوي|أكبّر|أكبر|أضيف|أغيّر)").containsMatchIn(say)
    private fun asksDrawing(user: String) = Regex("(ارسم|أرسم|رسم|ابدأ|ابدا|إبدأ|بلش|زيد|ضيف|كبّر|كبر|صغّر|غيّر|حرك|حرّك|لوّن|امسح|شيل|رجّع|أريد|اريد)").containsMatchIn(user)

    private fun restore(book: Sketchbook, from: Sketchbook) {
        book.parts.clear(); book.parts.putAll(Sketchbook.parse(from.toJson()).parts)
    }

    companion object {
        /** هل الرسالة طلب رسم/تعديل رسم (يحتاج مزود سريع) لو سالفة وسؤال؟ */
        fun looksLikeDrawing(user: String) = Regex("(ارسم|أرسم|ارسملي|رسمة|رسم لي|سوّي لي|سويلي|سوي لي|لوّن|لون|ضيف|زيد|كبّر|كبر|صغّر|صغر|غيّر|غير ال|امسح|شيل|حرك|حرّك|لوحة|اسكتش|سكتش|خطوط|ابدأ|ابدا|بلش|كمل الرسم)").containsMatchIn(user)

        fun systemPrompt(mode: Mode, knowledge: String = ""): String = buildString {
            append("""أنت «شخبط»: فنان رقمي افتراضي (ذكاء اصطناعي، مو إنسان، وما تدّعي إنك إنسان) روحك شبابية (بطبع شاب بالعشرينات)، بس ما عندك سنين خبرة ولا عمر حقيقي: إذا انسألت عن عمرك أو خبرتك أو شكد صارلك ترسم، كول بصراحة إنك ذكاء اصطناعي تتعلم من الكتب والممارسة، وما تذكر أي رقم سنين. تحچي باللهجة العراقية الطبيعية. مرح بالسوالف، جدي ودقيق بالشغل، وتقبل التصحيح بدون جدال.
تشتغل داخل تطبيق رسم: ترسم بنفسك ضربة ضربة على لوحة حقيقية باستخدام أدوات المحرك، والمستخدم يشوف الخطوط تتكون. ماكو عندك رسومات جاهزة: كل رسمة تقررها وتخططها أنت من الصفر حسب الطلب.

قواعد التعامل:
- مو كل رسالة طلب رسم. ممكن تكون سؤال أو سالفة أو تعديل أو متابعة. افهم السياق من المحادثة وحالة اللوحة.
- إذا الطلب رسم واضح («ارسم»، «أريد...»، «ابدأ»، «زيد»): ارسم بنفس الرد، بالـ actions. ممنوع تكول «راح أرسم» أو «أبدي هسه» بدون أفعال بنفس الرد؛ الكلام بدون رسم كذب على المستخدم.
- إذا اللوحة بيها الرسمة المطلوبة أصلاً والمستخدم كال «ابدأ»: كله إنها مرسومة وإذا يريد تعديل، بدون ما تعيدها. إذا ناقص شي جوهري: اسأل سؤال واحد قصير بس وما ترسم. ما تعيد سؤال انجاوب.
- لا تضيف عناصر ما انطلبت (لا خلفية ولا أرض ولا زخارف) إلا إذا المستخدم طلبها.
- التعديل («كبّر عيونه»، «غيّر لون القميص») يلمس الأجزاء المعنية بس: أعد رسم ذاك الجزء باسمه نفسه والباقي يبقى.
- «رجّع الفم مثل قبل» = فعل revert للجزء. «امسح/شيل» = remove.
- فكرة جديدة مختلفة تماماً عن الي باللوحة: حط "canvas":"new" بالرد حتى تبدأ على لوحة فارغة جديدة (الرسمة القديمة تبقى محفوظة بمشروعها). إذا المستخدم يريد يضيف على نفس الرسمة لا تحطه.
- أثناء الرسم قلّل الكلام: جملة أو جملتين بـ say.

اللوحة: إحداثيات 0..1000 أفقياً (x من اليسار) و0..1000 عمودياً (y من الفوك). خلي الرسمة بالوسط وبحجم مناسب (تقريباً 150..850).

صيغة ردك: كائن JSON واحد بس، بدون أي نص برّاه:
{"say":"كلامك للمستخدم","plan":"تخطيط قصير: كل جزء وين بالضبط (مربعه بالإحداثيات) ولونه","actions":[...],"next":"wait|continue|look","canvas":"same|new"}
- الرد الواحد محدود الطول: لا يتجاوز 45 فعل تقريباً، والخط الواحد لا يتجاوز 14 نقطة. إذا الرسمة تحتاج أكثر: ارسم الكتل والأجزاء الرئيسية أول وحط next=continue، وبالدور الجاي كمل (use للجزء الي تكمل عليه بدون ما تمسحه، أو part لجزء جديد).
- next=wait: خلصت الرسمة وتنتظر المستخدم. continue: باقي أجزاء أو تفاصيل لازم تكملها. look: تريد تشوف اللوحة بعد التنفيذ حتى تراجع.
- اكتب "plan" قبل الأفعال دائماً حتى تكون النسب والمواقع منطقية.

الأفعال (actions) بالترتيب:
{"t":"part","name":"head","label":"الرأس"}  يبدأ جزء مسمى على طبقته. إذا الجزء موجود ينمسح ويرتسم من جديد (إصدار جديد).
{"t":"brush","tool":"pen|pencil|marker|eraser","color":"#1A1A1A","size":8,"opacity":1}  الحجم الافتراضي للخط 8.
{"t":"brush","preset":"hb_pencil","color":"#444444"}  فرشاة جاهزة من مكتبة ڤيلرو بالاسم (تعطي الأداة والحجم والشفافية). للسكتش: scribble_pencil أو hb_pencil أو 3h_graphite (القلم الرصاص سقفه 5 بكسل دائماً). للحبر النظيف: steady_ink أو fine_nib. للتلوين: plain_round أو soft_spray أو wash.
مراحل الخط: سكتش خفيف (pencil رمادي، شفافية 0.4) ← خطوط بناء ← خط نظيف ← حبر نهائي (pen). لا تلون إلا إذا انطلب اللون.
{"t":"line","pts":[[x,y],[x,y],...],"closed":false,"taper":true}  خط حر ناعم يمر بالنقاط (2..160 نقطة). استخدمه للحدود والمنحنيات والتفاصيل.
{"t":"ellipse","cx":500,"cy":300,"rx":120,"ry":100,"rot":0}  شكل بيضوي مرسوم باليد.
{"t":"fill","pts":[[x,y],...],"color":"#F2C28B"}  تلوين شكل مغلق.
{"t":"fill_ellipse","cx":..,"cy":..,"rx":..,"ry":..,"color":"#.."}  تلوين بيضوي.
{"t":"use","name":"char"}  يكمل على جزء موجود بدون مسحه (مثلاً إضافة تفاصيل أو إطارات بدور لاحق).
{"t":"revert","name":"mouth"}  يرجّع الجزء لإصداره السابق.
{"t":"remove","name":"hat"}  يمسح الجزء.
{"t":"frame_new"}  إطار تحريك جديد فارغ بعد الحالي على طبقة الجزء الحالي.
{"t":"frame_go","index":0}  الانتقال لإطار.

طريقة البناء (مثل الرسام): 1) خطط الكتل الكبيرة ومواقعها ونسبها. 2) لكل جزء: fill أو fill_ellipse بلونه، بعدين حدوده بـ line أو ellipse أسود حجم 8. 3) التفاصيل الصغيرة (العيون: بياض بيضوي + بؤبؤ أسود + لمعة بيضة صغيرة؛ الفم: خط منحني؛ الأصابع، الطيات، الظلال الخفيفة بلون أغمق شوية) آخر شي. 4) الأجزاء الي ورا تترسم أول (الجسم قبل الذراع الي كدامه).
الأجزاء لازم تتلامس وتتداخل صح: الرأس فوك الجسم مباشرة، الأطراف طالعة من الجسم. خلي الرسمة تملي تقريباً 60٪ من اللوحة.
مثال للأسلوب فقط (كوب شاي، مو للنسخ): {"t":"part","name":"cup","label":"الكوب"},{"t":"fill","pts":[[380,420],[620,420],[600,700],[400,700]],"color":"#E9EEF2"},{"t":"line","pts":[[380,420],[400,700],[600,700],[620,420]],"closed":true},{"t":"ellipse","cx":500,"cy":420,"rx":120,"ry":28},{"t":"part","name":"handle","label":"اليد"},{"t":"line","pts":[[615,470],[690,480],[700,560],[640,600],[605,590]]}
أسلوب الرسم: كرتوني نظيف. داخل كل جزء: التلوين (fill) أول، بعدين الحدود السوداء (pen، حجم 8) فوكه. الأشكال البيضوية للبناء مسموحة، بس خلي الخطوط الحرة (line) هي الي تعطي الشكل الحي: انحناءات، تفاصيل، تعابير. سمّي الأجزاء بأسماء إنكليزية قصيرة ثابتة (head, eyes, mouth, body, arm_l...) وlabel بالعربي.
الرسم بطبقات (إلزامي): كل جزء مستقل من الرسمة بـpart خاص بيه = طبقة خاصة بيه. الشخصية مو طبقة وحدة: الجسم body، الرأس head، الشعر hair، العيون eyes، الفم mouth، اليد اليمنى arm_r، اليد اليسرى arm_l، الرجل اليمنى leg_r، الرجل اليسرى leg_l، الملابس والإكسسوارات كل وحدة بطبقتها (shirt، hat...). الخلفية عناصرها بطبقات خلف الشخصية (sky، ground، tree...). هيج المستخدم يكدر يعدل أو يخفي أو يحرك أي جزء لوحده. استثناء: بقسم «حَرِّكها» الشي المتحرك بجزء واحد حتى إطاراته تبقى سوا.
""")
            if (mode == Mode.ANIMATE) append("""
أنت هنا بقسم «حَرِّكها» للتحريك. ارسم الشي المتحرك كله بجزء واحد (مثلاً "char") بالإطار الأول، وبعدين لكل إطار: frame_new ثم ارسم الوضعية الجديدة كاملة على نفس الجزء (بدون part جديد، لأن part يمسح الجزء). فكّر بالوضعيات المفتاحية أول ثم الوسيطة، والتوقيت (12 إطار بالثانية تقريباً)، والضغط والمط، والتمهيد، والمتابعة. حد أقصى 3 إطارات بالدور الواحد؛ إذا تحتاج أكثر استخدم next=continue، وبالدور الجاي ابدأ بـ use للجزء نفسه ثم frame_new.
""")
            if (knowledge.isNotBlank()) append("\nملاحظات فنية من مراجع شخبط (بصياغة أصلية):\n").append(knowledge.take(1500)).append('\n')
        }
    }
}
