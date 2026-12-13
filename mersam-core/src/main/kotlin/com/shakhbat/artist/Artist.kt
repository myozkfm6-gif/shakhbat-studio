package com.shakhbat.artist

import com.mersam.art.*
import com.mersam.makari.Understand
import com.shakhbat.dcp.Doc
import com.shakhbat.dcp.FromPlan
import com.shakhbat.dcp.Regions

/** أنماط الرسم: كل نمط شي مستقل، ما ينخلطون. */
enum class Style(val ar: String, val level: Level) {
    SKETCH("سكتش", Level.ROUGH),
    LINE_ART("خطوط نظيفة (لاين آرت)", Level.LINE_ART),
    FLAT("تلوين مسطح", Level.FLAT),
    SHADED("ملون مع ظل", Level.FINAL),
    SHEET("ورقة شخصية (زوايا)", Level.FINAL),
    EXPRESSIONS("ورقة تعابير", Level.FINAL),
    FRAMES("فريم باي فريم", Level.FINAL),
    RIG("جاهز للعظام", Level.FINAL),
    BACKGROUND("خلفية", Level.FINAL),
    SCENE("مشهد", Level.FINAL)
}

sealed class Subject {
    abstract val ar: String
    data class Creature(val id: Creatures.Id, val pose: Creatures.Pose = Creatures.Pose.STAND) : Subject() { override val ar get() = id.ar }
    data class Person(val spec: CharacterSpec, val bible: Bible? = null) : Subject() { override val ar get() = spec.nameAr }
    data class Place(val id: String) : Subject() { override val ar get() = Backgrounds.info(id).ar }
}

/** الاتفاق البصري لرسمة واحدة. ما بيه شي ما طلبه المستخدم. */
data class ArtSpec(
    val subject: Subject,
    val style: Style,
    val expr: Expr = Expr.HAPPY,
    val humanPose: String? = null,
    val colors: Map<String, Int> = emptyMap(),
    val colorNotes: List<String> = emptyList(),
    val flip: Boolean = false
) {
    val title: String get() = buildString {
        append(subject.ar)
        if (subject !is Subject.Place && expr != Expr.HAPPY && expr != Expr.NEUTRAL) append(" ").append(expr.ar)
        (subject as? Subject.Creature)?.let { if (it.pose != Creatures.Pose.STAND) append(" ").append(it.pose.ar) }
        humanPose?.let { append(" ").append(POSE_AR[it] ?: it) }
    }

    fun summaryAr(): String = buildString {
        append("• الموضوع: ${subject.ar}")
        if (subject is Subject.Creature || subject is Subject.Person) append(" وحده، بدون خلفية وبدون أي عنصر إضافي")
        append("\n• النمط: ${style.ar}")
        if (subject !is Subject.Place) append("\n• التعبير: ${expr.ar}")
        (subject as? Subject.Creature)?.let { append("، الوضعية: ${it.pose.ar}") }
        humanPose?.let { append("، الوضعية: ${POSE_AR[it] ?: it}") }
        if (colorNotes.isNotEmpty()) append("\n• الألوان: ${colorNotes.joinToString("، ")}")
        append("\n• الاتجاه: ${if (flip) "يسار" else "يمين"}")
    }

    companion object {
        val POSE_AR = mapOf("stand" to "واقف", "sit" to "قاعد", "wave" to "يلوّح", "run" to "يركض", "jump" to "يقفز", "think" to "يفكر", "crossed_arms" to "مكتف إيديه", "sleep" to "نايم", "eat" to "ياكل", "dance" to "يرقص")
    }
}

/** طلبات التحكم بالرسم الحي. */
enum class Control(val ar: String) { PAUSE("إيقاف مؤقت"), RESUME("متابعة"), UNDO("تراجع"), CANCEL("إلغاء") }

sealed class Action {
    object None : Action()
    /** اتفاق ينتظر «ابدأ الرسم». */
    data class Propose(val spec: ArtSpec) : Action()
    /** ارسم الآن على اللوحة. */
    data class Draw(val spec: ArtSpec) : Action()
    /** تعديل جزء من آخر رسمة فقط. [recolor] رمز اللون والقيمة إن طُلب تغيير لون. */
    data class Correct(val regions: Set<String>, val recolor: Pair<String, Int>? = null, val note: String) : Action()
    /** ملف هوية جديد ينتظر الاعتماد. */
    data class NewCharacter(val bible: Bible) : Action()
    /** اعتماد ملف الهوية. */
    data class Approve(val bible: Bible, val drawNow: ArtSpec? = null) : Action()
    data class Ctl(val control: Control) : Action()
    /** شغل إنتاج (فيديو/تحريك/مشهد/عظام) يمر على مدير الإنتاج. */
    data class Produce(val text: String) : Action()
}

data class Turn(val text: String, val action: Action = Action.None)

/**
 * شخبط: فنان رقمي افتراضي عمره 20 سنة، يحچي عراقي، يمزح بالسوالف ودقيق بالشغل. هذا «عقل» الحوار بدون إنترنت:
 * يفهم الطلب، يعيد صياغته، يسأل سؤال واحد بس إذا شي جوهري ناقص، يثبت الاتفاق، وينتظر «ابدأ الرسم» إذا الشغل
 * يحتاج تثبيت (شخصية جديدة). الرسم نفسه أوامر DCP تنفذ على المحرك، مو صورة جاهزة.
 * مو إنسان حقيقي وما يدعي خبرة بشرية.
 */
class Artist {
    var pending: ArtSpec? = null
        private set
    var draft: Bible? = null
        private set
    var last: ArtSpec? = null
        private set

    fun restore(pending: ArtSpec?, draft: Bible?, last: ArtSpec?) { this.pending = pending; this.draft = draft; this.last = last }

    /** [bibles] الشخصيات المحفوظة. [hasDrawing] أكو رسمة سابقة بالمشروع المفتوح (للتصحيح الموضعي). */
    fun respond(raw: String, bibles: List<Bible>, hasDrawing: Boolean, newId: () -> String, now: Long = System.currentTimeMillis()): Turn {
        val t = " " + norm(raw) + " "
        fun has(vararg w: String) = w.any { t.contains(it) }

        // 1) التحكم بالرسم الجاري
        when {
            has(" وقف ", " توقف ", " اوكف ", " ستوب ", " بس وقف ", "وقف الرسم") && !has("ابدا") -> return Turn("وقفت. اللوحة على حالها، اكتب «كمل» وأكمل من آخر ضربة.", Action.Ctl(Control.PAUSE))
            has(" كمل ", " استمر ", " كمل الرسم ", " تابع ") && pending == null -> return Turn("ماشي، أكمل من آخر ضربة نجحت.", Action.Ctl(Control.RESUME))
            has(" تراجع ", " رجع خطوه ", " رجعها ", " undo ") -> return Turn("رجعت آخر ضربة.", Action.Ctl(Control.UNDO))
            has(" الغي ", " الغاء ", " كنسل ", " لا تكمل ") -> { pending = null; return Turn("ألغيت. الي انرسم يبقى بالمشروع، وتكدر تحذفه بالتراجع.", Action.Ctl(Control.CANCEL)) }
        }

        // 2) الاعتماد والبدء
        val start = has("ابدا الرسم", "ابدء الرسم", " ابدا ", " ابدء ", "ارسمها هسه", "يلا ارسم", "نفذ", "اعتمد وارسم")
        val approve = has(" اعتمد ", " اعتمدها ", " موافق ", " تمام ", " زين ", " اوكي ", " ok ") || start
        draft?.let { d ->
            if (approve && !has("لا ", "غير ", "بدل ")) {
                val a = d.approve(now); draft = null
                val spec = ArtSpec(Subject.Person(a.spec, a), Style.SHEET, a.spec.signatureExpr)
                return if (start) { last = spec; pending = null; Turn("اعتمدت ملف «${a.name}» (إصدار ${a.version}) وأبدأ أرسم ورقة الزوايا هسه، ضربة ضربة.", Action.Approve(a, spec)) }
                    else Turn("اعتمدت ملف «${a.name}». من هسه أرسمه بنفس الشكل والألوان دايماً. اكتب «ابدأ الرسم» حتى أرسم ورقة الزوايا، أو «ارسم ${a.name} حزين».", Action.Approve(a))
            }
            if (has("غير ", "خلي ", "بدل ", "اريده", "خليه")) {
                val merged = BibleBuilder.fromText(d.description + " " + raw, d.id, now, d.name)
                val nd = d.revise(merged.spec, "تعديل: ${raw.trim()}", now).copy(description = d.description + " " + raw.trim())
                draft = nd
                return Turn("عدلت الملف:\n${nd.summaryAr()}\n\nإذا تمام اكتب «اعتمد» أو «ابدأ الرسم».", Action.NewCharacter(nd))
            }
        }
        pending?.let { p ->
            if (start || (approve && raw.trim().length <= 12)) { pending = null; last = p; return Turn("يلا! أرسم «${p.title}» هسه على اللوحة: ${if (p.style == Style.SKETCH) "خطوط سكتش بس" else "سكتش، بعدين تلوين، بعدين حبر أسود"}.", Action.Draw(p)) }
        }

        // 3) شخصية جديدة
        if (has("رسم شخصيه", "صمم شخصيه", "شخصيه جديده", "سوي شخصيه", "سويلي شخصيه", "اصنع شخصيه", "انشئ شخصيه", "ابي شخصيه", "اريد شخصيه")) {
            val desc = raw.replace(Regex("(ارسم|صمم|سوي|سويلي|اصنع|انشئ|ابي|اريد)\\s*(لي)?\\s*(شخصي[ةه])\\s*(جديد[ةه])?"), "").trim()
            if (descriptive(desc) < 1) return Turn("حلو، نسوي شخصية جديدة 🙂 سؤال واحد بس: شلون توصفها (ولد لو بنت لو رجل، شكل الشعر، ألوان الملابس، واسمها إذا عندها اسم)؟")
            val b = BibleBuilder.fromText(desc, "c_" + newId(), now)
            draft = b
            return Turn("فهمت عليك. هذا الاتفاق البصري قبل ما أرسم:\n${b.summaryAr()}\n\nإذا تمام اكتب «اعتمد» أو «ابدأ الرسم». إذا تريد تغيير اكتب مثلاً «خلي القميص أحمر» أو «بدون نظارة».", Action.NewCharacter(b))
        }
        // جواب على سؤال الوصف
        if (draft == null && descriptive(raw) >= 2 && has("ولد", "بنت", "رجل", "امراه", "شاب") && !has("ارسم")) {
            val b = BibleBuilder.fromText(raw, "c_" + newId(), now); draft = b
            return Turn("تمام، هذا الملف:\n${b.summaryAr()}\n\nاكتب «اعتمد» أو «ابدأ الرسم»، أو كلي شنو أغير.", Action.NewCharacter(b))
        }

        // 4) شغل إنتاج (فيديو، تحريك، مشهد بمكان، عظام)
        if (has("فيديو", "حلقه", "قصه", "مسلسل") || (has("حرك", "تحريك", "متحرك", "يمشي", "يركض", "يرقص") && Creatures.find(raw) == null && !has("ارسم سكتش")))
            return Turn("هذا شغل إنتاج (فريمات وحركة). أحوله لمدير الإنتاج: يقسمه لمشاهد ويرسم كل فريم ويحفظه بمشروع.", Action.Produce(raw))

        // 5) تصحيح جزء من آخر رسمة
        val regions = Regions.fromText(raw)
        if (hasDrawing && last != null && has("صلح", "عدل", "غير", "اعد رسم", "عيد رسم", "خلي", "بدل", "لون") && regions.isNotEmpty() && !has("ارسم ")) {
            val c = Understand.colorIn(t)
            val recolor = c?.let { mainTokenFor(last!!, regions) to it.value.first.toInt() }
            if (recolor != null) last = last!!.copy(colors = last!!.colors + recolor, colorNotes = last!!.colorNotes + "${regions.joinToString { Regions.AR[it] ?: it }} ${c.value.second}")
            return Turn("أعدل ${regions.joinToString("، ") { Regions.AR[it] ?: it }} بس، والباقي ما أمسه.", Action.Correct(regions, recolor, raw.trim()))
        }

        // 6) طلب رسم
        val draw = has("ارسم", "ارسملي", "رسمه", "رسمة", "شخبط", "سكتش", "اسكتش", "لون لي", "سويلي رسمه")
        val spec = specOf(raw, t, bibles)
        if (spec != null) {
            val person = spec.subject as? Subject.Person
            if (person?.bible != null && !person.bible.approved) return Turn("ملف «${person.spec.nameAr}» بعده ما معتمد. اكتب «اعتمد» أول حتى أثبت شكله، وبعدين أرسمه.", Action.Propose(spec).also { draft = person.bible })
            if (spec.style == Style.FRAMES || spec.style == Style.RIG || spec.style == Style.SCENE) return Turn("هذا شغل إنتاج (${spec.style.ar}). أحوله لمدير الإنتاج.", Action.Produce(raw))
            return if (draw) { last = spec; pending = null; Turn("فهمت: ${spec.title}.\n${spec.summaryAr()}\nأبدأ هسه على اللوحة.", Action.Draw(spec)) }
            else { pending = spec; Turn("قصدك أرسم هيج؟\n${spec.summaryAr()}\nإذا تمام اكتب «ابدأ الرسم»، أو صحح الي تريده.", Action.Propose(spec)) }
        }
        if (draw) {
            val what = raw.replace(Regex(".*?(ارسملي|ارسم|رسمه|رسمة)"), "").trim().take(40)
            return Turn("بصراحة «${what.ifEmpty { "هذا" }}» بعدني ما أعرف أرسمه بشكل يرضيني، وما راح أرسم شي ثاني بداله. الي أعرفه هسه: ${Creatures.Id.entries.joinToString("، ") { it.ar }}، والشخصيات الي نصممها سوا (زر «رسم شخصية»)، والخلفيات: ${Backgrounds.ALL.dropLast(1).joinToString("، ") { it.ar }}.")
        }

        // 7) سوالف
        return Turn(chat(t))
    }

    private fun mainTokenFor(s: ArtSpec, regions: Set<String>): String = when (val sub = s.subject) {
        is Subject.Creature -> Creatures.mainToken(sub.id)
        is Subject.Person -> when { "hair" in regions -> "hair"; "limbs" in regions -> "pants"; else -> "shirt" }
        is Subject.Place -> "wall"
    }

    private fun descriptive(s: String): Int {
        val t = norm(s)
        var n = 0
        if (Understand.colorIn(t) != null) n++
        if (listOf("ولد", "بنت", "رجل", "امراه", "شاب", "طفل").any { t.contains(it) }) n++
        if (listOf("شعر", "قميص", "نظاره", "حجاب", "دشداشه", "تنوره", "جاكيت", "طويل", "قصير", "سمين", "نحيف", "اسمه", "اسمها").any { t.contains(it) }) n++
        return n
    }

    fun specOf(raw: String, t: String, bibles: List<Bible>): ArtSpec? {
        fun has(vararg w: String) = w.any { t.contains(it) }
        val style = when {
            has("خلفيه", "خلفيات", "منظر", "مكان فارغ") -> Style.BACKGROUND
            has("ورقه شخصيه", "زوايا", "دوران", "turnaround", "من كل الجهات") -> Style.SHEET
            has("ورقه تعابير", "كل التعابير", "تعابير الوجه") -> Style.EXPRESSIONS
            has("فريم", "اطار باطار", "frame") -> Style.FRAMES
            has("عظام", "ريغ", "rig", "جهز للتحريك") -> Style.RIG
            has("لاين ارت", "خطوط نظيفه", "تحبير", "بالحبر", "حبر بس", "خطوط بس", "بدون تلوين") -> Style.LINE_ART
            has("سكتش", "اسكتش", "مسوده", "بالرصاص", "رف ") -> Style.SKETCH
            has("مسطح", "فلات", "بدون ظل") -> Style.FLAT
            else -> Style.SHADED
        }
        val expr = EXPR_WORDS.firstOrNull { (_, ws) -> ws.any { t.contains(it) } }?.first ?: Expr.HAPPY
        val flip = has("يسار", "متجه لليسار", "يباوع يسار")
        if (style == Style.BACKGROUND) {
            val place = Backgrounds.ALL.firstOrNull { p -> p.words.any { t.contains(Understand.norm(it)) } }?.id ?: return null
            return ArtSpec(Subject.Place(place), style)
        }
        Creatures.find(raw)?.let { id ->
            val pose = if (has("قاعد", "جالس", "يكعد", "كاعد")) Creatures.Pose.SIT else Creatures.Pose.STAND
            val c = Understand.colorIn(t)
            val colors = HashMap<String, Int>(); val notes = ArrayList<String>()
            if (c != null) {
                val main = Creatures.mainToken(id); val v = c.value.first.toInt()
                colors[main] = v; Creatures.PALETTES[id]?.keys?.firstOrNull { it == main + "2" }?.let { colors[it] = Creatures.darker(v) }
                notes += "${id.ar} ${c.value.second}"
            }
            return ArtSpec(Subject.Creature(id, if (id == Creatures.Id.DOG) pose else Creatures.Pose.STAND), style, expr, colors = colors, colorNotes = notes, flip = flip)
        }
        val b = bibles.firstOrNull { t.contains(" " + norm(it.name) + " ") || t.contains(" " + norm(it.name)) }
        val person = b?.let { Subject.Person(it.spec, it) } ?: when {
            has(" ولد ", " طفل ", " صبي ") -> Subject.Person(Cast.BOY)
            has(" بنت ", " طفله ", " بنيه ") -> Subject.Person(Cast.GIRL)
            has(" رجل ", " استاذ ", " معلم ") -> Subject.Person(Cast.TEACHER)
            else -> null
        } ?: return null
        var spec = person.spec
        val notes = ArrayList<String>()
        if (b == null) {
            // ألوان مقصودة لشخصية عامة («ولد بقميص أحمر»)
            for ((w, tok) in listOf("قميص" to "shirt", "تيشيرت" to "shirt", "بنطلون" to "pants", "شعر" to "hair", "حذاء" to "shoes")) {
                val i = t.indexOf(w); if (i < 0) continue
                Understand.colorIn(t.substring(i, minOf(t.length, i + w.length + 14)))?.let { spec = spec.recolor(tok, it.value.first.toInt()); notes += "$w ${it.value.second}" }
            }
        }
        val pose = HUMAN_POSES.firstOrNull { (_, ws) -> ws.any { t.contains(it) } }?.first
        return ArtSpec(Subject.Person(spec, b), style, expr, pose, colorNotes = notes, flip = flip)
    }

    private fun chat(t: String): String = when {
        listOf("شلونك", "مرحبا", "هلو", "السلام", "هلا").any { t.contains(it) } -> "هلا بيك! آني شخبط، رسام الاستوديو 🙂 كلي شنو أرسم وأرسمه قدامك على اللوحة ضربة ضربة. جرب: «ارسم كلب»، أو اضغط «رسم شخصية» ونصمم شخصية سوا."
        listOf("منو انت", "شنو انت", "عرفني", "من انت").any { t.contains(it) } -> "آني شخبط: رسام رقمي افتراضي، عمري الفني 20 سنة 😄 مو إنسان حقيقي، بس أرسم بجد: سكتش أزرق خفيف، بعدين تلوين، بعدين حبر أسود، وكل ضربة أمر حقيقي على المحرك تكدر توقفه وترجعه."
        listOf("شتكدر", "شنو تكدر", "شنو تسوي", "قدراتك", "مساعده").any { t.contains(it) } -> HELP
        else -> com.shakhbat.knowledge.ArtKnowledge.answer(t) ?: "ما فهمت عليك بالضبط 😅 كلي «ارسم ...» وشنو تريد، أو «رسم شخصية» حتى نصمم وحدة جديدة.\n\n$HELP"
    }

    companion object {
        const val NAME = "شخبط"
        val HELP = """الي أكدر أسويه:
• «ارسم كلب» — كلب بس، بلا خلفية.
• «ارسم سكتش قطة» / «ارسم بطريقة لاين آرت» / «تلوين مسطح» — كل نمط وحده.
• «رسم شخصية» + وصف — نثبت ملف الهوية وبعدين أرسم الزوايا والتعابير.
• «صلح العين» / «خلي الذيل أسود» — أعدل الجزء بس.
• «وقف» «كمل» «تراجع» «الغي» — تحكم بالرسم الجاري.
• «فيديو عن ...» — يروح لمدير الإنتاج."""

        val EXPR_WORDS = listOf(
            Expr.SAD to listOf("حزين", "زعلان", "حزينه", "زعلانه"), Expr.ANGRY to listOf("غاضب", "معصب", "عصبي", "معصبه"),
            Expr.SURPRISED to listOf("متفاجئ", "مندهش", "منصدم"), Expr.SCARED to listOf("خايف", "خائف", "مرعوب"),
            Expr.LAUGH to listOf("يضحك", "ضاحك", "تضحك"), Expr.CRY to listOf("يبكي", "يبجي", "تبكي"),
            Expr.SLEEPY to listOf("نعسان", "نعسانه"), Expr.SLEEP to listOf("نايم", "نايمه"),
            Expr.NEUTRAL to listOf("هادئ", "عادي", "جدي"), Expr.HAPPY to listOf("فرحان", "سعيد", "مبتسم", "مستانس")
        )
        val HUMAN_POSES = listOf(
            "sit" to listOf("قاعد", "جالس", "يكعد", "كاعد"), "wave" to listOf("يلوح", "يأشر", "يسلم"), "run" to listOf("يركض", "راكض"),
            "jump" to listOf("يقفز", "يطفر"), "think" to listOf("يفكر", "محتار"), "crossed_arms" to listOf("مكتف", "متكتف"),
            "sleep" to listOf("نايم"), "eat" to listOf("ياكل", "تاكل"), "dance" to listOf("يرقص", "ترقص")
        )

        fun norm(s: String) = Understand.norm(s).trim()
    }
}

/** يحول الاتفاق إلى أوامر رسم حي (DCP) للمحرك. */
object Painter {
    fun pictures(spec: ArtSpec, w: Int, h: Int): Pair<Picture, Picture?> {
        val lvl = if (spec.style == Style.SKETCH) Level.FLAT else spec.style.level
        return when (val s = spec.subject) {
            is Subject.Creature -> Creatures.picture(s.id, w, h, lvl, spec.expr, s.pose, spec.colors, spec.flip) to Creatures.picture(s.id, w, h, Level.ROUGH, spec.expr, s.pose, spec.colors, spec.flip)
            is Subject.Person -> {
                var cs = s.spec
                spec.colors.forEach { (k, v) -> cs = cs.recolor(k, v) }
                when (spec.style) {
                    Style.SHEET -> Sheets.turnaround(cs) to null
                    Style.EXPRESSIONS -> Sheets.expressions(cs) to null
                    else -> {
                        val pose = (spec.humanPose?.let { Poses.named(it) } ?: Poses.named(cs.signaturePose)).let { p -> if (spec.flip) p.copy(yaw = -cs.signatureYaw) else p.copy(yaw = p.yaw.takeIf { it != 0f } ?: cs.signatureYaw) }
                        val face = Face(spec.expr)
                        Solo.picture(cs, w, h, lvl, pose, face) to Solo.picture(cs, w, h, Level.ROUGH, pose, face)
                    }
                }
            }
            is Subject.Place -> {
                val bd = Backgrounds.build(s.id, w.toFloat(), h.toFloat())
                Picture(w, h, null, Look.resolve(bd.prims, lvl, bd::color)) to Picture(w, h, null, Look.resolve(bd.prims, Level.ROUGH, bd::color))
            }
        }
    }

    fun doc(spec: ArtSpec, w: Int, h: Int, taskId: String, documentId: String): Doc {
        val (fin, rough) = pictures(spec, w, h)
        return FromPlan.build(BrushPlan.of(fin, rough), taskId, documentId, sketchOnly = spec.style == Style.SKETCH)
    }
}
