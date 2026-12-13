package com.shakhbat.artist

import com.mersam.art.*
import com.mersam.makari.Understand
import com.mersam.util.JObj
import com.mersam.util.Json

/**
 * ملف هوية الشخصية (Character Bible): ذاكرة فنية دائمة لكل شخصية يصممها المستخدم ويا شخبط.
 * يحفظ الهيكل المقفل (رأس، شعر، عيون، أنف، ملابس، إكسسوارات، نسب، سماكة خط) ولوحة ألوان مقفلة، وملاحظات الأسلوب،
 * وحالة الاعتماد وتاريخ الإصدارات. الرسم يستعمل الهيكل نفسه دائماً، فما تتغير الشخصية بين زاوية وتعبير ورسمة.
 */
data class Bible(
    val spec: CharacterSpec,
    val description: String,
    val styleNotes: List<String> = emptyList(),
    val approved: Boolean = false,
    val version: Int = 1,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val history: List<String> = emptyList(),
    /** من وين جت المعلومة: «user_text» وصف المستخدم، «user_approved» اعتمدها المستخدم، «user_edit» تعديله. */
    val source: String = "user_text",
    /** كم من التفاصيل ذكرها المستخدم صراحة (0..1)؛ الباقي قيم محايدة. يصير 1 بعد الاعتماد. */
    val confidence: Float = 0.5f,
    /** المشروع الي انولدت بيه الشخصية (إذا معروف). */
    val projectId: String? = null,
) {
    val id get() = spec.id
    val name get() = spec.nameAr

    /** ملخص الاتفاق البصري بالعربي (يعرضه شخبط للاعتماد). */
    fun summaryAr(): String = buildString {
        append("ملف «${spec.nameAr}» (إصدار $version${if (approved) "، معتمد" else "، بانتظار اعتمادك"}):\n")
        append("• الرأس: ${HEAD_AR[spec.head]}، النسبة نحو ${"%.1f".format(spec.height / spec.headH)} رؤوس طولاً\n")
        append("• الشعر: ${HAIR_AR[spec.hair]}، العيون: ${EYES_AR[spec.eyes]}، الأنف: ${NOSE_AR[spec.nose]}\n")
        append("• الملابس: ${SLEEVES_AR[spec.sleeves]}، ${LEG_AR[spec.legwear]}\n")
        if (spec.accessories.isNotEmpty()) append("• إكسسوارات: ${spec.accessories.joinToString("، ") { ACC_AR[it] ?: it.name }}\n")
        append("• الألوان المقفلة: ")
        append(PALETTE_AR.filterKeys { it in spec.palette }.map { (k, ar) -> "$ar ${colorAr(spec.palette.getValue(k))}" }.joinToString("، "))
        append("\n• سماكة الخط: ${"%.1f".format(spec.lineWeight)}")
        if (styleNotes.isNotEmpty()) append("\n• الأسلوب: ${styleNotes.joinToString("، ")}")
        append("\n• مصدر المعلومات: ${SOURCE_AR[source] ?: source}، الثقة ${(confidence * 100).toInt()}٪")
    }

    fun approve(now: Long) = copy(approved = true, updatedAt = now, source = "user_approved", confidence = 1f, history = history + "اعتمد الإصدار $version")

    /** تعديل مقصود (لون أو جزء): إصدار جديد، ويرجع غير معتمد حتى توافق. */
    fun revise(newSpec: CharacterSpec, note: String, now: Long) =
        copy(spec = newSpec, version = version + 1, approved = false, updatedAt = now, source = "user_edit", history = history + "إصدار ${version + 1}: $note")

    fun toJson(): String = Json.write(mapOf(
        "bible" to 1, "description" to description, "styleNotes" to styleNotes, "approved" to approved, "version" to version,
        "createdAt" to createdAt.toDouble(), "updatedAt" to updatedAt.toDouble(), "history" to history,
        "source" to source, "confidence" to confidence.toDouble(), "projectId" to projectId,
        "fingerprint" to spec.fingerprint(), "spec" to specMap(spec)
    ), 1)

    companion object {
        val HEAD_AR = mapOf(HeadShape.ROUNDED_SQUARE to "مربع بزوايا مستديرة", HeadShape.EGG to "بيضوي طولي", HeadShape.ROUND to "دائري", HeadShape.OVAL_WIDE to "بيضوي عريض")
        val HAIR_AR = mapOf(HairStyle.CURLY_SCRIBBLE to "مجعد حلقات", HairStyle.BEANIE_FRINGE to "قبعة صوف وغرة", HairStyle.SHORT_SPIKY to "قصير مدبب", HairStyle.PONYTAIL to "ذيل حصان",
            HairStyle.HIJAB to "حجاب", HairStyle.BALD to "أصلع", HairStyle.SHORT_NEAT to "قصير مرتب", HairStyle.LONG to "طويل")
        val EYES_AR = mapOf(EyeStyle.HAPPY_ARCS to "مغمضة مبتسمة", EyeStyle.BIG_OVAL to "كبيرة بيضوية", EyeStyle.DOTS to "نقاط صغيرة")
        val NOSE_AR = mapOf(NoseStyle.ROUND_CURL to "دائري بلفة", NoseStyle.SMALL_L to "صغير حرف L", NoseStyle.BUTTON to "زر صغير", NoseStyle.TRIANGLE to "مثلث")
        val SLEEVES_AR = mapOf(Sleeves.SHORT to "قميص بكم قصير", Sleeves.LONG to "قميص بكم طويل", Sleeves.JACKET to "سترة")
        val LEG_AR = mapOf(Legwear.PANTS to "بنطلون", Legwear.SHORTS to "شورت", Legwear.SKIRT to "تنورة", Legwear.ROBE to "دشداشة")
        val ACC_AR = mapOf(Accessory.ROUND_GLASSES to "نظارة دائرية", Accessory.SCARF to "وشاح", Accessory.PENCIL_EAR to "قلم خلف الأذن", Accessory.BACKPACK to "حقيبة ظهر",
            Accessory.TIE to "ربطة عنق", Accessory.MUSTACHE to "شارب", Accessory.BEARD to "لحية", Accessory.KEFFIYEH to "يشماغ")
        val SOURCE_AR = mapOf("user_text" to "وصفك", "user_approved" to "اعتمادك", "user_edit" to "تعديلك")
        val PALETTE_AR = linkedMapOf("skin" to "البشرة", "hair" to "الشعر", "shirt" to "القميص", "pants" to "البنطلون", "shoes" to "الحذاء", "acc1" to "القبعة/الإكسسوار", "acc2" to "الوشاح")

        fun colorAr(c: Int): String {
            val best = Understand.COLORS.values.minByOrNull { (v, _) -> dist(v.toInt(), c) }
            return if (best != null && dist(best.first.toInt(), c) < 90) best.second else "#%06X".format(c and 0xFFFFFF)
        }
        private fun dist(a: Int, b: Int): Int = Math.abs(((a shr 16) and 255) - ((b shr 16) and 255)) + Math.abs(((a shr 8) and 255) - ((b shr 8) and 255)) + Math.abs((a and 255) - (b and 255))

        fun specMap(s: CharacterSpec): Map<String, Any?> = mapOf(
            "id" to s.id, "nameAr" to s.nameAr, "nameEn" to s.nameEn, "head" to s.head.name, "headW" to s.headW, "headH" to s.headH, "headD" to s.headD, "headTiltDeg" to s.headTiltDeg,
            "neckLen" to s.neckLen, "torsoLen" to s.torsoLen, "shoulderHalfW" to s.shoulderHalfW, "hipHalfW" to s.hipHalfW, "chestDepth" to s.chestDepth,
            "upperArm" to s.upperArm, "foreArm" to s.foreArm, "handLen" to s.handLen, "armR" to s.armR, "legLen" to s.legLen, "legR" to s.legR, "footLen" to s.footLen, "footH" to s.footH,
            "hair" to s.hair.name, "eyes" to s.eyes.name, "nose" to s.nose.name, "ears" to s.ears, "sleeves" to s.sleeves.name, "legwear" to s.legwear.name,
            "accessories" to s.accessories.map { it.name }, "palette" to s.palette.mapValues { "#%08X".format(it.value) }, "lineWeight" to s.lineWeight,
            "signaturePose" to s.signaturePose, "signatureExpr" to s.signatureExpr.name, "signatureYaw" to s.signatureYaw, "traits" to s.traits, "personality" to s.personality,
            "seed" to s.seed.toDouble()
        ).mapValues { (_, v) -> if (v is Float) v.toDouble() else v }

        fun specOf(o: JObj): CharacterSpec = CharacterSpec(
            id = o.str("id"), nameAr = o.str("nameAr"), nameEn = o.str("nameEn"), head = HeadShape.valueOf(o.str("head")),
            headW = o.float("headW"), headH = o.float("headH"), headD = o.float("headD"), headTiltDeg = o.float("headTiltDeg"),
            neckLen = o.float("neckLen"), torsoLen = o.float("torsoLen"), shoulderHalfW = o.float("shoulderHalfW"), hipHalfW = o.float("hipHalfW"), chestDepth = o.float("chestDepth"),
            upperArm = o.float("upperArm"), foreArm = o.float("foreArm"), handLen = o.float("handLen"), armR = o.float("armR"), legLen = o.float("legLen"), legR = o.float("legR"),
            footLen = o.float("footLen"), footH = o.float("footH"), hair = HairStyle.valueOf(o.str("hair")), eyes = EyeStyle.valueOf(o.str("eyes")), nose = NoseStyle.valueOf(o.str("nose")),
            ears = o.bool("ears"), sleeves = Sleeves.valueOf(o.str("sleeves")), legwear = Legwear.valueOf(o.str("legwear")),
            accessories = o.strs("accessories").map { Accessory.valueOf(it) }.toSet(),
            palette = (o.obj("palette")?.m ?: emptyMap()).mapValues { java.lang.Long.parseLong((it.value as String).removePrefix("#"), 16).toInt() },
            lineWeight = o.float("lineWeight", 6f), signaturePose = o.str("signaturePose", "stand"), signatureExpr = Expr.valueOf(o.str("signatureExpr", "HAPPY")),
            signatureYaw = o.float("signatureYaw"), traits = o.strs("traits"), personality = o.str("personality"), seed = o.num("seed").toLong()
        )

        fun parse(json: String): Bible {
            @Suppress("UNCHECKED_CAST") val o = JObj(Json.parse(json) as Map<String, Any?>)
            val spec = specOf(o.obj("spec") ?: error("ملف الهوية بلا هيكل"))
            val fp = o.strOrNull("fingerprint")
            if (fp != null && fp != spec.fingerprint()) error("ملف هوية «${spec.nameAr}» تالف: البصمة ما تطابق")
            return Bible(spec, o.str("description"), o.strs("styleNotes"), o.bool("approved"), o.int("version", 1), o.num("createdAt").toLong(), o.num("updatedAt").toLong(), o.strs("history"),
                o.str("source", "user_text"), o.float("confidence", if (o.bool("approved")) 1f else 0.5f), o.strOrNull("projectId"))
        }
    }
}

/**
 * يبني ملف هوية أولي من وصف المستخدم بالعربي. ما يخترع: أي شي ما انذكر ياخذ قيمة محايدة معقولة، ويُذكر بالملخص
 * حتى المستخدم يصححه قبل الاعتماد.
 */
object BibleBuilder {
    private val GIRL_WORDS = listOf("بنت", "بنيه", "فتاه", "امراه", "مرا", "طفله", "صبيه", "ام ", "جده")
    private val ADULT_WORDS = listOf("رجل", "رجال", "شايب", "ابو", "عم ", "استاذ", "معلم", "امراه", "ام ", "جد", "جده", "شاب")

    fun fromText(text: String, id: String, now: Long = 0L, explicitName: String? = null): Bible {
        val t = " " + Understand.norm(text) + " "
        fun has(vararg w: String) = w.any { t.contains(it) }
        val girl = GIRL_WORDS.any { t.contains(it) }
        val adult = ADULT_WORDS.any { t.contains(it) }
        // الأساس بلا أي إكسسوار: ما نضيف شي ما طلبه المستخدم
        var s = (if (adult) Cast.TEACHER else if (girl) Cast.GIRL else Cast.BOY).copy(accessories = emptySet())
        val base = s
        val name = explicitName ?: nameIn(text) ?: "شخصية جديدة"
        s = s.copy(id = id, nameAr = name, nameEn = id, traits = emptyList(), personality = "", seed = (id.hashCode().toLong() and 0xFFFFFF) + 1000L,
            signaturePose = "stand", signatureExpr = Expr.HAPPY, signatureYaw = -20f, palette = s.palette.filterKeys { it != "acc1" } + ("acc1" to (s.palette["acc1"] ?: Palette.argb(0xF2C94C))))
        // الرأس
        s = when {
            has("راس مربع", "مربع") -> s.copy(head = HeadShape.ROUNDED_SQUARE)
            has("بيضوي", "بيضه", "طولي") -> s.copy(head = HeadShape.EGG)
            has("عريض") -> s.copy(head = HeadShape.OVAL_WIDE)
            has("مدور", "دائري", "كروي") -> s.copy(head = HeadShape.ROUND)
            else -> s
        }
        if (has("راس كبير", "راسه كبير", "تشيبي", "chibi")) s = s.copy(headW = s.headW * 1.3f, headH = s.headH * 1.3f, headD = s.headD * 1.3f)
        if (has("راس صغير")) s = s.copy(headW = s.headW * 0.82f, headH = s.headH * 0.82f, headD = s.headD * 0.82f)
        // الجسم
        if (has("طويل", "طويله")) s = s.copy(legLen = s.legLen * 1.22f, torsoLen = s.torsoLen * 1.1f)
        if (has("قصير ", "قصيره", "قزم")) s = s.copy(legLen = s.legLen * 0.8f)
        if (has("نحيف", "ضعيف", "رفيع")) s = s.copy(shoulderHalfW = s.shoulderHalfW * 0.85f, hipHalfW = s.hipHalfW * 0.85f, armR = s.armR * 0.85f, legR = s.legR * 0.82f)
        if (has("سمين", "ممتلي", "دب", "مليان")) s = s.copy(shoulderHalfW = s.shoulderHalfW * 1.25f, hipHalfW = s.hipHalfW * 1.45f, chestDepth = s.chestDepth * 1.35f, armR = s.armR * 1.2f, legR = s.legR * 1.25f)
        // الشعر
        s = when {
            has("حجاب", "محجبه") -> s.copy(hair = HairStyle.HIJAB)
            has("اصلع", "بدون شعر") -> s.copy(hair = HairStyle.BALD)
            has("مجعد", "كيرلي", "حلقات") -> s.copy(hair = HairStyle.CURLY_SCRIBBLE)
            has("ذيل حصان", "كذيله", "ضفيره") -> s.copy(hair = HairStyle.PONYTAIL)
            has("شعر طويل", "شعرها طويل", "شعره طويل") -> s.copy(hair = HairStyle.LONG)
            has("قبعه صوف", "طاقيه صوف", "بيني") -> s.copy(hair = HairStyle.BEANIE_FRINGE)
            has("مدبب", "واقف", "سبايك") -> s.copy(hair = HairStyle.SHORT_SPIKY)
            has("شعر قصير", "مرتب") -> s.copy(hair = HairStyle.SHORT_NEAT)
            else -> s
        }
        // العيون والأنف
        s = when { has("عيون كبيره", "عيونه كبيره", "عيونها كبيره") -> s.copy(eyes = EyeStyle.BIG_OVAL); has("عيون مغمضه", "مبتسمه العيون") -> s.copy(eyes = EyeStyle.HAPPY_ARCS); has("عيون صغيره", "نقاط") -> s.copy(eyes = EyeStyle.DOTS); else -> s }
        s = when { has("انف مثلث") -> s.copy(nose = NoseStyle.TRIANGLE); has("انف دائري", "انف مدور") -> s.copy(nose = NoseStyle.ROUND_CURL); else -> s }
        // الملابس
        s = when { has("دشداشه", "ثوب", "جلابيه", "عبايه") -> s.copy(legwear = Legwear.ROBE); has("تنوره", "فستان") -> s.copy(legwear = Legwear.SKIRT); has("شورت") -> s.copy(legwear = Legwear.SHORTS); has("بنطلون", "بنطرون", "جينز") -> s.copy(legwear = Legwear.PANTS); else -> s }
        s = when { has("جاكيت", "سترة", "ستره", "معطف") -> s.copy(sleeves = Sleeves.JACKET); has("كم طويل", "ردن طويل") -> s.copy(sleeves = Sleeves.LONG); has("كم قصير", "تيشيرت", "تيشرت") -> s.copy(sleeves = Sleeves.SHORT); else -> s }
        val acc = s.accessories.toMutableSet()
        if (has("نظاره", "نظارات", "مناظر")) acc += Accessory.ROUND_GLASSES
        if (has("وشاح", "سكارف", "لفاف")) acc += Accessory.SCARF
        if (has("حقيبه", "جنطه", "شنطه")) acc += Accessory.BACKPACK
        if (has("ربطه", "كرافيت")) acc += Accessory.TIE
        if (has("شارب", "شوارب")) acc += Accessory.MUSTACHE
        if (has("لحيه", "لحية")) acc += Accessory.BEARD
        if (has("يشماغ", "شماغ", "كوفيه")) acc += Accessory.KEFFIYEH
        if (has("قلم")) acc += Accessory.PENCIL_EAR
        if (has("بدون نظاره")) acc -= Accessory.ROUND_GLASSES
        if (has("بدون حقيبه", "بدون جنطه")) acc -= Accessory.BACKPACK
        s = s.copy(accessories = acc)
        // الألوان: «قميص أزرق»، «شعر بني»...
        val pal = s.palette.toMutableMap()
        // كل ذكر للجزء بالترتيب، والذكر الأخير يغلب («قميص أحمر... خلي القميص أخضر» = أخضر)
        val hits = ArrayList<Triple<Int, String, Int>>()
        for ((words, token) in COLOR_PARTS) for (w in words) {
            var i = t.indexOf(w)
            while (i >= 0) {
                val near = t.substring(i, minOf(t.length, i + w.length + 16))
                Understand.colorIn(near)?.let { hits += Triple(i, token, it.value.first.toInt()) }
                i = t.indexOf(w, i + w.length)
            }
        }
        hits.sortedBy { it.first }.forEach { (_, tok, c) -> pal[tok] = c }
        if (has("بشره سمراء", "اسمر", "سمراء")) pal["skin"] = Palette.argb(0xB07A55)
        if (has("بشره بيضاء", "ابيض البشره", "بيضه البشره")) pal["skin"] = Palette.argb(0xF2D0B0)
        if (has("بشره حنطيه", "حنطي")) pal["skin"] = Palette.argb(0xD9A77C)
        s = s.copy(palette = pal)
        if (has("خط سميك", "خطوط سميكه")) s = s.copy(lineWeight = s.lineWeight * 1.35f)
        if (has("خط رفيع", "خطوط رفيعه")) s = s.copy(lineWeight = s.lineWeight * 0.75f)
        s = s.copy(traits = traitsOf(s))
        val notes = ArrayList<String>()
        if (has("شيبي", "تشيبي", "chibi")) notes += "رأس كبير ونسب طفولية"
        if (has("كاريكاتير", "مضحك")) notes += "مبالغة كاريكاتيرية بالتعابير"
        notes += "خط أسود خارجي واضح، تلوين مسطح، ظل واحد ناعم"
        // الثقة = نسبة الأقسام الي ذكرها المستخدم صراحة (الرأس، الشعر، العيون، الأنف، الملابس، الألوان، الإكسسوارات، الجسم)
        val explicit = listOf(s.head != base.head, s.hair != base.hair, s.eyes != base.eyes, s.nose != base.nose,
            s.legwear != base.legwear || s.sleeves != base.sleeves, s.palette != base.palette, s.accessories.isNotEmpty(),
            s.legLen != base.legLen || s.hipHalfW != base.hipHalfW || s.headW != base.headW).count { it }
        val conf = (0.2f + 0.7f * explicit / 8f).coerceIn(0.2f, 0.9f)
        return Bible(s, text.trim(), notes, approved = false, version = 1, createdAt = now, updatedAt = now, history = listOf("إصدار 1: من وصف المستخدم"),
            source = "user_text", confidence = conf)
    }

    private val COLOR_PARTS = listOf(
        listOf("قميص", "تيشيرت", "تيشرت", "بلوز", "جاكيت", "ستره", "سترة", "معطف", "دشداشه", "ثوب", "فستان") to "shirt",
        listOf("بنطلون", "بنطرون", "جينز", "تنوره", "شورت") to "pants",
        listOf("حذاء", "قندره", "جزمه", "بوت") to "shoes",
        listOf("شعر") to "hair",
        listOf("قبعه", "طاقيه", "حجاب", "كاب", "شماغ", "يشماغ") to "acc1",
        listOf("وشاح", "سكارف") to "acc2",
    )

    /** اسم الشخصية إن ذُكر: «اسمه سامي»، «اسمها ليلى»، «سميها...». */
    fun nameIn(text: String): String? = Regex("(?:اسمه|اسمها|اسمو|سميه|سميها|اسم الشخصيه|اسم الشخصية)\\s*[:=]?\\s*([\\p{L}]{2,20})").find(text)?.groupValues?.get(1)

    fun traitsOf(s: CharacterSpec): List<String> = buildList {
        add("رأس ${Bible.HEAD_AR[s.head]}")
        add("شعر ${Bible.HAIR_AR[s.hair]} بلون ${Bible.colorAr(s.palette["hair"] ?: 0)}")
        add("عيون ${Bible.EYES_AR[s.eyes]}، أنف ${Bible.NOSE_AR[s.nose]}")
        add("${Bible.SLEEVES_AR[s.sleeves]} ${Bible.colorAr(s.palette["shirt"] ?: 0)} و${Bible.LEG_AR[s.legwear]} ${Bible.colorAr(s.palette["pants"] ?: 0)}")
        s.accessories.forEach { add(Bible.ACC_AR[it] ?: it.name) }
    }
}
