package com.mersam.makari

import com.mersam.art.Backgrounds
import com.mersam.art.Expr
import com.mersam.art.Level
import com.mersam.art.TimeOfDay

/** أنواع الطلبات. مكاري لا يخلط بينها: كل نوع له خط إنتاج ومخرجات مختلفة. */
enum class Mode(val code: String, val ar: String) {
    SKETCH("A", "سكتش فقط"),
    IMAGE("B", "صورة ثابتة"),
    CHARACTER("C", "شخصية كاملة جاهزة للتحريك"),
    SCENE("D", "مشهد كرتوني"),
    VIDEO("E", "فيديو كامل"),
    ANIMATE("E1", "تحريك شخصية (لقطة متحركة)"),
    EDIT("F", "تعديل مشروع موجود"),
    STOP("S", "إيقاف الإنتاج وحفظه"),
    RESUME("R", "متابعة من آخر مرحلة"),
    EXPLAIN("X", "شرح خطأ وإصلاحه"),
    CHAT("T", "محادثة ونقاش")
}

/** تعديل مطلوب على مشروع موجود. */
sealed class Edit {
    /** تغيير لون جزء من شخصية في كل المشاهد. [token] رمز اللون في لوحة الشخصية. */
    data class Recolor(val character: String, val token: String, val partAr: String, val argb: Int, val colorAr: String) : Edit()
    /** إعادة رسم إطار واحد فقط (رقمه من 1). */
    data class RedrawFrame(val frame: Int) : Edit()
    /** إعادة رسم لقطة واحدة. */
    data class RedrawShot(val shot: Int) : Edit()
    /** تغيير مستوى الرسم لكل المشروع (مثلاً: سكتش فقط). */
    data class ChangeLevel(val level: Level) : Edit()
}

/** نتيجة فهم الطلب. كل حقل مستنتج من النص، والفارغ يعني «قرار فني تلقائي». */
data class Intent(
    val mode: Mode,
    val start: Boolean,
    val level: Level,
    val characters: List<String>,
    val place: String?,
    val time: TimeOfDay,
    val motion: String?,
    val pose: String?,
    val expr: Expr?,
    val seconds: Float?,
    val edit: Edit?,
    val theme: String?,
    val iraqi: Boolean,
    val frameByFrame: Boolean,
    val text: String,
    /** سؤال واحد فقط إذا نقصت معلومة أساسية لا يمكن استنتاجها. */
    val question: String? = null,
) {
    fun summaryAr(): String = buildString {
        append("النوع: ${mode.ar}")
        append(" • المستوى: ${level.ar}")
        if (characters.isNotEmpty()) append(" • الشخصيات: ${characters.joinToString("، ") { Understand.nameAr(it) }}")
        place?.let { append(" • المكان: ${Backgrounds.info(it).ar}") }
        if (time != TimeOfDay.DAY) append(" • الوقت: ${time.ar}")
        motion?.let { append(" • الحركة: ${Understand.motionAr(it)}") }
        seconds?.let { append(" • المدة: ${it.toInt()} ثانية") }
        edit?.let { append(" • التعديل: ${Understand.editAr(it)}") }
    }
}

/**
 * يفهم الطلب العربي (فصحى ولهجة عراقية) ويحوله إلى [Intent]. بدون أي مزود: قواعد لغوية صريحة ومختبرة.
 * المزود (إن وُجد) يحسن القصة والحوار فقط، أما نوع الطلب فيحسمه هذا الفاهم حتى لا تختلط الأوضاع.
 */
object Understand {
    fun norm(s: String): String {
        val sb = StringBuilder()
        for (c in s) {
            if (c in 'ً'..'ٟ' || c == 'ٰ' || c == 'ـ') continue
            sb.append(when (c) { 'أ', 'إ', 'آ', 'ٱ' -> 'ا'; 'ى' -> 'ي'; 'ة' -> 'ه'; 'ؤ' -> 'و'; 'ئ' -> 'ي'; '٠' -> '0'; '١' -> '1'; '٢' -> '2'; '٣' -> '3'; '٤' -> '4'; '٥' -> '5'; '٦' -> '6'; '٧' -> '7'; '٨' -> '8'; '٩' -> '9'; else -> c.lowercaseChar() })
        }
        return " " + sb.toString().replace(Regex("[،,.!؟?:؛\"'()]"), " ").replace(Regex("\\s+"), " ").trim() + " "
    }

    private fun has(t: String, vararg w: String) = w.any { t.contains(it) }

    val NAMES = linkedMapOf(
        "adomi" to listOf("ادومي", "ادم ", "adomi"),
        "makari" to listOf("مكاري", "makari"),
        "teacher" to listOf("معلم", "استاذ", "المعلم", "الاستاذ", "مدرس", "ست "),
        "boy" to listOf("ولد", "طفل", "صبي", "تلميذ", "طالب"),
        "girl" to listOf("بنت", "طفله", "طالبه", "تلميذه"),
        "mom" to listOf("ام ", "امه", "امها", "ماما", "الام", "والده"),
        "dad" to listOf("اب ", "ابوه", "ابوها", "بابا", "الاب", "والد "),
    )

    fun nameAr(id: String) = when (id) { "adomi" -> "أدومي"; "makari" -> "مكاري"; "teacher" -> "المعلم"; "boy" -> "الولد"; "girl" -> "البنت"; "mom" -> "الأم"; "dad" -> "الأب"; else -> id }

    private val MOTIONS = listOf(
        "walk" to listOf("يمشي", "تمشي", "مشي", "يتمشي", "ماشي"),
        "run" to listOf("يركض", "تركض", "ركض", "يهرب", "يهرول", "راكض"),
        "jump" to listOf("يقفز", "تقفز", "قفز", "ينط", "يطفر", "قفزه"),
        "dance" to listOf("يرقص", "ترقص", "رقص", "يركص"),
        "eat" to listOf("ياكل", "تاكل", "اكل ", "ياكول", "يتغدي", "يفطر"),
        "sleep" to listOf("نايم", "ينام", "تنام", "نوم", "نايمه"),
        "wave" to listOf("يلوح", "يأشر", "يسلم", "يأشر بايده", "تلوح"),
        "talk" to listOf("يتكلم", "يحجي", "يحكي", "يتحدث", "يسولف", "تتكلم", "تحجي"),
        "sad" to listOf("حزين", "زعلان", "حزينه", "زعلانه"),
        "think" to listOf("يفكر", "تفكر", "يفكّر", "محتار"),
        "laugh" to listOf("يضحك", "تضحك", "ضحك", "يكهكه"),
        "fall" to listOf("يطيح", "يسقط", "وقع", "يوقع", "طاح"),
        "sit_down" to listOf("يجلس", "يكعد", "قاعد", "كاعد", "جالس", "تجلس"),
    )

    fun motionAr(id: String) = when (id) { "walk" -> "يمشي"; "run" -> "يركض"; "jump" -> "يقفز"; "dance" -> "يرقص"; "eat" -> "ياكل"; "sleep" -> "نايم"; "wave" -> "يلوّح"; "talk" -> "يتكلم"; "sad" -> "حزين"; "think" -> "يفكر"; "laugh" -> "يضحك"; "fall" -> "يطيح"; "sit_down" -> "يجلس"; "idle" -> "واقف"; else -> id }

    private val EXPRS = listOf(
        Expr.HAPPY to listOf("فرحان", "سعيد", "مبتسم", "مستانس", "فرحانه"),
        Expr.SAD to listOf("حزين", "زعلان", "حزينه"),
        Expr.ANGRY to listOf("غاضب", "معصب", "زعلان كلش", "عصبي"),
        Expr.SURPRISED to listOf("متفاجئ", "مندهش", "منصدم"),
        Expr.SCARED to listOf("خايف", "خائف", "مرعوب"),
        Expr.LAUGH to listOf("يضحك", "ضاحك"),
        Expr.CRY to listOf("يبكي", "يبجي", "تبكي"),
        Expr.THINK to listOf("يفكر", "محتار"),
        Expr.SLEEPY to listOf("نعسان", "نعسانه"),
    )

    val COLORS = linkedMapOf(
        "احمر" to (0xFFD9473F to "أحمر"), "حمراء" to (0xFFD9473F to "أحمر"), "ازرق" to (0xFF3F6FD1 to "أزرق"), "زرقاء" to (0xFF3F6FD1 to "أزرق"),
        "اخضر" to (0xFF3E9B5B to "أخضر"), "خضراء" to (0xFF3E9B5B to "أخضر"), "اصفر" to (0xFFF2C94C to "أصفر"), "صفراء" to (0xFFF2C94C to "أصفر"),
        "برتقالي" to (0xFFF08A3C to "برتقالي"), "بنفسجي" to (0xFF8A5FBF to "بنفسجي"), "وردي" to (0xFFF29AB8 to "وردي"), "بمبي" to (0xFFF29AB8 to "وردي"),
        "اسود" to (0xFF222222 to "أسود"), "سوداء" to (0xFF222222 to "أسود"), "ابيض" to (0xFFF4F4F0 to "أبيض"), "بيضاء" to (0xFFF4F4F0 to "أبيض"),
        "بني" to (0xFF7A4E2D to "بني"), "رمادي" to (0xFF8C8C8C to "رمادي"), "سمائي" to (0xFF7FC6EE to "سمائي"), "عنابي" to (0xFF7A3848 to "عنابي"),
    )

    /** لون مذكور بالنص كلمةً كاملة، مع السوابق الشائعة: ال، لل، بال، ب، ل، وال، و (مثل «للأزرق»، «بالأحمر»). */
    fun colorIn(t: String): Map.Entry<String, Pair<Long, String>>? {
        val words = norm(t).trim().split(' ').filter { it.isNotEmpty() }
        val pre = listOf("", "ال", "لل", "بال", "وال", "ب", "ل", "و", "فال")
        return COLORS.entries.firstOrNull { e -> words.any { w -> pre.any { w == it + e.key } } }
    }

    /** الأجزاء القابلة للتلوين ورموزها في لوحات الشخصيات. */
    /** الأجزاء القابلة للتلوين ورموزها في لوحات الشخصيات (جاكيت مكاري رمزه shirt). */
    private val PARTS = listOf(
        Triple(listOf("قميص", "تيشيرت", "تيشرت", "بلوز"), "shirt", "القميص"),
        Triple(listOf("جاكيت", "سترة", "سترة", "جاكت", "معطف"), "shirt", "الجاكيت"),
        Triple(listOf("بنطلون", "بنطرون", "بنطال", "سروال"), "pants", "البنطلون"),
        Triple(listOf("حذاء", "قندره", "جزمه", "حذاءه", "احذيه"), "shoes", "الحذاء"),
        Triple(listOf("شعر"), "hair", "الشعر"),
        Triple(listOf("قبعه", "طاقيه", "كاب", "عمامه"), "acc1", "القبعة"),
        Triple(listOf("وشاح", "لفاف", "سكارف", "شال"), "acc2", "الوشاح"),
        Triple(listOf("ملابس", "هدوم", "لبس"), "shirt", "الملابس"),
    )

    fun editAr(e: Edit) = when (e) {
        is Edit.Recolor -> "لون ${e.partAr} لـ${nameAr(e.character)} ← ${e.colorAr}"
        is Edit.RedrawFrame -> "إعادة رسم الإطار ${e.frame} فقط"
        is Edit.RedrawShot -> "إعادة رسم اللقطة ${e.shot}"
        is Edit.ChangeLevel -> "تحويل المشروع إلى ${e.level.ar}"
    }

    private val ORD = listOf("الاول" to 1, "الثاني" to 2, "الثالث" to 3, "الرابع" to 4, "الخامس" to 5, "السادس" to 6, "السابع" to 7, "الثامن" to 8, "التاسع" to 9, "العاشر" to 10)

    private fun number(t: String, after: List<String>): Int? {
        for (w in after) {
            val i = t.indexOf(w); if (i < 0) continue
            val rest = t.substring(i + w.length)
            Regex("^\\s*(?:رقم\\s*)?(\\d+)").find(rest)?.let { return it.groupValues[1].toInt() }
            for ((o, n) in ORD) if (rest.trimStart().startsWith(o)) return n
        }
        return null
    }

    /** يستنتج الطلب. [hasProject] هل يوجد مشروع مفتوح (يغير معنى «غير لون...» و«أعد رسم...»). */
    /** كلمات أمر تأتي بعد مناداة المساعد («أدومي ارسم…»). */
    private val CALL_VERBS = listOf("ارسم", "ارسملي", "ابدا", "ابدء", "حرك", "سوي", "سويلي", "اريد", "ابي", "لا ", "نفذ", "جهز", "انشي", "اعد", "غير", "اوقف", "وقف", "تابع", "كمل", "اشرح", "صور", "لون", "شنو", "شلون", "هلا", "مرحبا", "شلونك", "منو", "عرفني")

    /** يشيل مناداة المساعد من بداية الرسالة: «أدومي، ارسم قطة» = «ارسم قطة» (أما «ارسم أدومي» فيبقى). */
    fun stripCall(t: String): String {
        val name = Makari.CALL_NAMES.map { " " + norm(it).trim() + " " }.firstOrNull { t.startsWith(it) } ?: return t
        val rest = t.substring(name.length - 1)
        return if (rest.isBlank() || CALL_VERBS.any { rest.trimStart().startsWith(it) }) " " + rest.trimStart() else t
    }

    fun parse(text: String, hasProject: Boolean = false, failedStage: Boolean = false): Intent {
        val t = stripCall(norm(text))

        // الحركة: أول كلمة حركة في النص
        var motion: String? = null; var motionAt = Int.MAX_VALUE
        for ((id, ws) in MOTIONS) for (w in ws) { val i = t.indexOf(w); if (i in 0 until motionAt) { motionAt = i; motion = id } }
        val pose = when (motion) { "sleep" -> "sleep"; "sit_down" -> "sit"; "think" -> "think"; "sad" -> "sad"; else -> null }

        var expr: Expr? = null; var exprAt = Int.MAX_VALUE
        for ((e, ws) in EXPRS) for (w in ws) { val i = t.indexOf(w); if (i in 0 until exprAt) { exprAt = i; expr = e } }
        if (motion == "sleep") expr = Expr.SLEEP

        val chars = ArrayList<String>()
        val pos = HashMap<String, Int>()
        for ((id, ws) in NAMES) for (w in ws) { val i = t.indexOf(w); if (i >= 0) { pos[id] = minOf(pos[id] ?: i, i) } }
        chars += pos.entries.sortedBy { it.value }.map { it.key }
        // «ارسم نفسك» تعني مكاري نفسه
        if (has(t, "نفسك", "روحك", "صورتك")) { chars.remove("makari"); chars.add(0, "makari") }

        val place = Backgrounds.guess(t.replace(" ", " "))
        val time = when { has(t, "ليل", "بالليل", "مساء", "نجوم", "قمر") -> TimeOfDay.NIGHT; has(t, "غروب", "مغرب", "عصر") -> TimeOfDay.SUNSET; else -> TimeOfDay.DAY }

        val seconds: Float? = when {
            Regex("(\\d+)\\s*(دقيقه|دقايق|دقائق)").find(t) != null -> Regex("(\\d+)\\s*(دقيقه|دقايق|دقائق)").find(t)!!.groupValues[1].toFloat() * 60f
            has(t, "دقيقتين") -> 120f
            has(t, "نص دقيقه", "نصف دقيقه") -> 30f
            has(t, "دقيقه") -> 60f
            Regex("(\\d+)\\s*(ثانيه|ثواني|ثوان)").find(t) != null -> Regex("(\\d+)\\s*(ثانيه|ثواني|ثوان)").find(t)!!.groupValues[1].toFloat()
            else -> null
        }

        val noColor = has(t, "لا تلون", "بدون تلوين", "بلا تلوين", "بدون الوان", "لا تلونه", "ما تلون", "لاتلون")
        val sketchWord = has(t, "سكتش", "اسكتش", "سكيتش", "مسوده", "خطوط اوليه", "رسم اولي", "skitch", "sketch")
        val level = when {
            sketchWord -> if (has(t, "نظيف", "كلين")) Level.CLEAN else Level.ROUGH
            has(t, "لاين ارت", "line art", "خطوط نهائيه", "تحبير", "حبر") -> Level.LINE_ART
            noColor -> Level.LINE_ART
            has(t, "تلوين مسطح", "الوان مسطحه", "بدون ظل", "بلا ظل", "فلات") -> Level.FLAT
            else -> Level.FINAL
        }

        val start = has(t, " ابدا", "ابدء", "ابدأ", " نفذ", " يلا", "باشر", "شغل الانتاج", "انتج ", "سوي الفيديو", "اعمل الفيديو")
        val iraqi = !has(t, "فصحي", "بالفصحي", "لهجه مصريه", "انجليزي")
        val fbf = has(t, "فريم باي فريم", "فريم بفريم", "اطار باطار", "frame by frame", "اطار بعد اطار")

        // ------------------------------------------------------------------ أوامر التحكم أولاً
        val base = Intent(Mode.CHAT, start, level, chars, place, time, motion, pose, expr, seconds, null, null, iraqi, fbf, text)
        if (has(t, "اوقف", "وقف الانتاج", "توقف", "ستوب", "كافي", "اوكف", "وكف")) return base.copy(mode = Mode.STOP)
        if (has(t, "تابع", "كمل", "استانف", "استأنف", "اكمل", "من اخر مرحله", "من حيث توقفت")) return base.copy(mode = Mode.RESUME)
        if (has(t, "سبب الخطا", "اشرح الخطا", "شنو الخطا", "اصلح الخطا", "ليش فشل", "ليش ما اشتغل", "شنو المشكله") || (failedStage && has(t, "اصلح", "صلح", "صلحه"))) return base.copy(mode = Mode.EXPLAIN)

        // ------------------------------------------------------------------ التعديل (F)
        val redraw = has(t, "اعد رسم", "عيد رسم", "ارسم مره ثانيه", "اعاده رسم", "عيد الرسم")
        if (redraw) {
            number(t, listOf("الاطار", "اطار", "الفريم", "فريم", "الكادر"))?.let { return base.copy(mode = Mode.EDIT, edit = Edit.RedrawFrame(it)) }
            number(t, listOf("اللقطه", "لقطه", "المشهد", "مشهد", "الشوت"))?.let { return base.copy(mode = Mode.EDIT, edit = Edit.RedrawShot(it)) }
            if (has(t, "هذه اللقطه", "هاي اللقطه", "اللقطه هذه", "هذا المشهد", "هذي اللقطه")) return base.copy(mode = Mode.EDIT, edit = Edit.RedrawShot(-1))
        }
        val changeVerb = has(t, "غير", "بدل", "خلي لون", "اجعل لون", "لون ", "صبغ")
        val color = colorIn(t)
        if (changeVerb && color != null && (hasProject || has(t, "كل المشاهد", "جميع المشاهد", "كل الاطارات", "بكل", "في كل"))) {
            val part = PARTS.firstOrNull { (ws, _, _) -> ws.any { t.contains(it) } } ?: PARTS[0]
            val who = chars.firstOrNull() ?: "adomi"
            return base.copy(mode = Mode.EDIT, edit = Edit.Recolor(who, part.second, part.third, color.value.first.toInt(), color.value.second))
        }
        if (hasProject && (has(t, "حول المشروع", "خلي المشروع", "كل المشروع")) && level != Level.FINAL) return base.copy(mode = Mode.EDIT, edit = Edit.ChangeLevel(level))

        // ------------------------------------------------------------------ أنواع الإنتاج
        val videoWord = has(t, "فيديو", "فديو", "حلقه", "مسلسل", "فلم", "فيلم", "انميشن قصه", "قصه متحركه", "كرتون مدته", "مدته", "مدتها") || (seconds != null && seconds >= 15f)
        val charWord = has(t, "شخصيه جديده", "جهز شخصيه", "جهز الشخصيه", "للتحريك", "موديل شيت", "model sheet", "ورقه شخصيه", "تيرن اراوند", "turnaround", "ورقه تعابير", "من كل الزوايا", "من الامام والجانب")
        val animWord = has(t, "حرك", "حرّك", "تحريك", "متحرك", "انميشن", "animation", "حركه") || fbf
        val sceneWord = has(t, "مشهد", "سين ") || (chars.size >= 2 && (place != null || motion == "talk"))
        val drawWord = has(t, "ارسم", "رسم", "صوره", "لوحه", "صمم", "سوي", "سويلي", "اريد")

        val mode = when {
            videoWord -> Mode.VIDEO
            charWord -> Mode.CHARACTER
            level == Level.ROUGH && !animWord -> Mode.SKETCH
            animWord && motion != null -> Mode.ANIMATE
            animWord -> Mode.ANIMATE
            sceneWord -> Mode.SCENE
            drawWord -> Mode.IMAGE
            else -> Mode.CHAT
        }

        val theme = when {
            has(t, "مدرسه", "دوام", "تاخر", "متاخر", "يتاخر") -> "school_late"
            has(t, "عيد", "عيديه", "هدايا") -> "eid"
            has(t, "مطر", "عاصفه", "برد") -> "rain"
            has(t, "سوق", "يتسوق", "خضره") -> "market"
            has(t, "بحر", "شاطئ", "سباحه") -> "beach"
            else -> null
        }

        var intent = base.copy(mode = mode, theme = theme)
        // بلا شخصيات في صورة/مشهد/تحريك: المشهد خلفية فقط إلا إن ذكر فعلاً لشخص
        if (mode == Mode.ANIMATE && chars.isEmpty()) intent = intent.copy(characters = listOf("adomi"))
        if (mode == Mode.CHARACTER && chars.isEmpty()) intent = intent.copy(characters = listOf("makari"))
        if (mode == Mode.VIDEO && chars.isEmpty()) intent = intent.copy(characters = listOf("adomi", "makari"))
        if ((mode == Mode.IMAGE || mode == Mode.SKETCH || mode == Mode.SCENE) && chars.isEmpty() && place == null && motion != null) intent = intent.copy(characters = listOf("adomi"))
        if ((mode == Mode.IMAGE || mode == Mode.SKETCH) && chars.isEmpty() && place == null)
            intent = intent.copy(question = "شنو أرسم بالضبط؟ اكتب شخصية (أدومي، مكاري، ولد، بنت...) أو مكان (شارع، مدرسة، غرفة، حديقة...).")
        return intent
    }
}
