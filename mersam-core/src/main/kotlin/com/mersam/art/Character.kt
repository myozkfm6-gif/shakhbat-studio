package com.mersam.art

/**
 * ملف هوية الشخصية (Character Identity Lock). كل ما يحدد شكل الشخصية هنا، ولا يتغير بين إطار وآخر:
 * النسب، شكل الرأس، الشعر، العيون، الأنف، الملابس، الإكسسوارات، لوحة الألوان المقفلة وسماكة الخط.
 * الوحدات: طول الشخصية نحو 1000 وحدة، والقدمان على y = 0 والأعلى سالب.
 */
data class CharacterSpec(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val head: HeadShape,
    val headW: Float,
    val headH: Float,
    /** عمق الرأس (يظهر عرضه من الجانب). */
    val headD: Float = headW * 0.9f,
    /** ميل الرأس الثابت المميز (أدومي رأسه مائل قليلاً). */
    val headTiltDeg: Float = 0f,
    val neckLen: Float,
    val torsoLen: Float,
    val shoulderHalfW: Float,
    val hipHalfW: Float,
    val chestDepth: Float,
    val upperArm: Float,
    val foreArm: Float,
    val handLen: Float,
    val armR: Float,
    val legLen: Float,
    val legR: Float,
    val footLen: Float,
    val footH: Float,
    val hair: HairStyle,
    val eyes: EyeStyle,
    val nose: NoseStyle,
    val ears: Boolean,
    val sleeves: Sleeves,
    val legwear: Legwear,
    val accessories: Set<Accessory>,
    /** اللوحة المقفلة: رمز اللون -> ARGB. الرموز المعتمدة: skin, hair, shirt, shirt2, pants, shoes, sole, mouth, tongue, eye, iris, line, acc1, acc2, acc3, blush. */
    val palette: Map<String, Int>,
    /** سماكة الخط الخارجي (بوحدات الشخصية). */
    val lineWeight: Float,
    /** الوضعية والتعبير الأساسيان (ورقة الشخصية). */
    val signaturePose: String,
    val signatureExpr: Expr,
    val signatureYaw: Float,
    /** الملامح المميزة بالعربية (تظهر في ملف الهوية ويقرؤها مكاري). */
    val traits: List<String>,
    val personality: String = "",
    /** بذرة ثابتة لتفاصيل الشعر والسكتش. */
    val seed: Long = id.hashCode().toLong()
) {
    val height: Float get() = footH + legLen + torsoLen + neckLen + headH

    /** بصمة الهوية: أي تغيير في الشكل أو الألوان يغيرها. تُحفظ مع كل مشروع للتحقق من الثبات. */
    fun fingerprint(): String {
        val s = buildString {
            append(id).append(head).append(headW).append(headH).append(headD).append(headTiltDeg).append(neckLen).append(torsoLen)
            append(shoulderHalfW).append(hipHalfW).append(upperArm).append(foreArm).append(handLen).append(armR).append(legLen).append(legR)
            append(footLen).append(hair).append(eyes).append(nose).append(ears).append(sleeves).append(legwear).append(accessories.sorted())
            palette.toSortedMap().forEach { (k, v) -> append(k).append(v) }
            append(lineWeight)
        }
        var h = 1469598103934665603L
        for (ch in s) { h = h xor ch.code.toLong(); h *= 1099511628211L }
        return java.lang.Long.toHexString(h)
    }

    fun color(token: String): Int = palette[token] ?: Palette.COMMON[token] ?: error("اللون «$token» غير موجود في لوحة ${nameAr}")

    /** نسخة بلون جديد لجزء واحد (تعديل مقصود من المستخدم: «غير لون قميص أدومي للأزرق»). */
    fun recolor(token: String, argb: Int): CharacterSpec = copy(palette = palette + (token to argb))
}

enum class HeadShape { ROUNDED_SQUARE, EGG, ROUND, OVAL_WIDE }
enum class HairStyle { CURLY_SCRIBBLE, BEANIE_FRINGE, SHORT_SPIKY, PONYTAIL, HIJAB, BALD, SHORT_NEAT, LONG }
enum class EyeStyle { HAPPY_ARCS, BIG_OVAL, DOTS }
enum class NoseStyle { ROUND_CURL, SMALL_L, BUTTON, TRIANGLE }
enum class Sleeves { SHORT, LONG, JACKET }
enum class Legwear { PANTS, SHORTS, SKIRT, ROBE }
enum class Accessory { ROUND_GLASSES, SCARF, PENCIL_EAR, BACKPACK, TIE, MUSTACHE, BEARD, KEFFIYEH }

/** التعابير. */
enum class Expr(val ar: String) {
    HAPPY("فرحان"), NEUTRAL("هادئ"), SAD("حزين"), SURPRISED("متفاجئ"), ANGRY("غاضب"), LAUGH("يضحك"),
    SCARED("خائف"), SLEEPY("نعسان"), THINK("يفكر"), CONFUSED("محتار"), WORRIED("قلقان"), CRY("يبكي"), SLEEP("نايم")
}

/** أشكال الفم للكلام (Lip Sync). */
enum class Viseme { REST, A, E, I, O, U, MBP, FV, L }

/** يد كرتونية بأربعة أشكال. */
enum class HandShape { OPEN, FIST, POINT, HOLD, WAVE, RELAX }

/** ألوان مشتركة يحق لكل الشخصيات استخدامها. */
object Palette {
    val COMMON = mapOf(
        "line" to 0xFF161616.toInt(),
        "eye" to 0xFFFFFFFF.toInt(),
        "iris" to 0xFF1B1B1B.toInt(),
        "tongue" to 0xFFC96A73.toInt(),
        "teeth" to 0xFFFFFFFF.toInt(),
        "tear" to 0xFF8FD3FF.toInt(),
        "shadow" to 0x55000000,
        "sketch" to 0xFF6E8FB5.toInt(),
        "sketch2" to 0xFF9DB4CF.toInt(),
        "clean" to 0xFF3A3A3A.toInt(),
        "highlight" to 0xCCFFFFFF.toInt(),
        "white" to 0xFFFFFFFF.toInt(),
        "black" to 0xFF000000.toInt(),
        "prop_food" to 0xFFE8A04A.toInt(),
        "prop_book" to 0xFF3D6FB6.toInt(),
        "prop_mic" to 0xFF8A8F98.toInt(),
        "prop_wood" to 0xFFB07A48.toInt(),
        "prop_bed" to 0xFF8FB3D9.toInt()
    )

    fun argb(rgb: Long): Int = (0xFF000000L or rgb).toInt()
}

/** الشخصيات الجاهزة. */
object Cast {
    /**
     * أدومي كما في صورته المرجعية التي أرسلها صاحب المشروع (رأس مربع مستدير كبير مائل، شعر حلقات سوداء،
     * عينان مغمضتان مبتسمتان، أنف دائري بلفة، ابتسامة وردية واسعة، قميص عنابي بكم قصير، بنطال أبيض، حذاء بني).
     * الألوان منقولة كما هي من ورقة شخصيته في استوديو ڤيلرو.
     */
    val ADOMI = CharacterSpec(
        id = "adomi", nameAr = "أدومي", nameEn = "Adomi",
        head = HeadShape.ROUNDED_SQUARE, headW = 360f, headH = 340f, headD = 320f, headTiltDeg = -6f,
        neckLen = 18f, torsoLen = 250f, shoulderHalfW = 92f, hipHalfW = 64f, chestDepth = 110f,
        upperArm = 118f, foreArm = 104f, handLen = 52f, armR = 23f,
        legLen = 300f, legR = 40f, footLen = 96f, footH = 36f,
        hair = HairStyle.CURLY_SCRIBBLE, eyes = EyeStyle.HAPPY_ARCS, nose = NoseStyle.ROUND_CURL, ears = false,
        sleeves = Sleeves.SHORT, legwear = Legwear.PANTS, accessories = emptySet(),
        palette = mapOf(
            "skin" to Palette.argb(0xB8957A), "shirt" to Palette.argb(0x7A3848), "pants" to Palette.argb(0xEDEDED),
            "shoes" to Palette.argb(0x5A3A22), "mouth" to Palette.argb(0xE49AA0), "hair" to Palette.argb(0x111111),
            "blush" to 0x33E07A7A
        ),
        lineWeight = 7f, signaturePose = "crossed_arms", signatureExpr = Expr.HAPPY, signatureYaw = -28f,
        traits = listOf(
            "رأس كبير جداً مربع بزوايا مستديرة، مائل قليلاً، نحو خُمسي الطول",
            "شعر أسود حلقات مجعدة كالخربشة، فوق الرأس ونازل على الجانبين، والبشرة تظهر من بينه",
            "عينان مغمضتان مبتسمتان على شكل قوسين",
            "أنف دائري بلفة صغيرة",
            "ابتسامة واسعة بفم وردي مفتوح وغمازتان",
            "قميص عنابي بكم قصير وفتحة رقبة دائرية، بنطال أبيض، حذاء بني",
            "الوضعية المميزة: ذراعان متقاطعتان على الصدر"
        ),
        personality = "مرح، يتأخر دائماً، طيب القلب ويحب المقالب الخفيفة",
        seed = 7171L
    )

    /**
     * مكاري: شخصية أصلية جديدة لمرسام، مختلفة عن أدومي في كل شيء: رأس بيضوي طولي أصغر، عينان كبيرتان مفتوحتان
     * خلف نظارة دائرية، قبعة صوف تركوازية، غرة مدببة، وشاح برتقالي، سترة خردلية بكم طويل، بنطال كحلي،
     * حذاء رياضي أبيض، وقلم رصاص خلف الأذن (هو رسام الاستوديو ومخرجه). أطول وأنحف من أدومي.
     */
    val MAKARI = CharacterSpec(
        id = "makari", nameAr = "مكاري", nameEn = "Makari",
        head = HeadShape.EGG, headW = 250f, headH = 290f, headD = 240f, headTiltDeg = 0f,
        neckLen = 34f, torsoLen = 270f, shoulderHalfW = 78f, hipHalfW = 54f, chestDepth = 90f,
        upperArm = 138f, foreArm = 128f, handLen = 54f, armR = 19f,
        legLen = 368f, legR = 25f, footLen = 98f, footH = 30f,
        hair = HairStyle.BEANIE_FRINGE, eyes = EyeStyle.BIG_OVAL, nose = NoseStyle.SMALL_L, ears = true,
        sleeves = Sleeves.JACKET, legwear = Legwear.PANTS,
        accessories = setOf(Accessory.ROUND_GLASSES, Accessory.SCARF, Accessory.PENCIL_EAR),
        palette = mapOf(
            "skin" to Palette.argb(0xE9BF97), "shirt" to Palette.argb(0xE0A22E), "shirt2" to Palette.argb(0xF4EBDD),
            "pants" to Palette.argb(0x2C4458), "shoes" to Palette.argb(0xF7F7F2), "sole" to Palette.argb(0xD64A3A),
            "mouth" to Palette.argb(0x8E3B3B), "hair" to Palette.argb(0x3A2A20),
            "acc1" to Palette.argb(0x1E8C8C), "acc2" to Palette.argb(0xF07B3F), "acc3" to Palette.argb(0xF2C94C),
            "blush" to 0x33F08A6A
        ),
        lineWeight = 6.5f, signaturePose = "think", signatureExpr = Expr.NEUTRAL, signatureYaw = 25f,
        traits = listOf(
            "رأس بيضوي طولي، أصغر نسبياً من أدومي",
            "قبعة صوف تركوازية بحافة مضلعة، وغرة شعر بني مدببة تحتها",
            "عينان كبيرتان بيضاويتان مفتوحتان خلف نظارة دائرية",
            "أنف صغير على شكل حرف L، وأذنان ظاهرتان",
            "وشاح برتقالي، سترة خردلية بكم طويل فوق قميص كريمي",
            "بنطال كحلي وحذاء رياضي أبيض بنعل أحمر",
            "قلم رصاص أصفر خلف أذنه اليمنى",
            "أطول وأنحف من أدومي، حركته هادئة ودقيقة"
        ),
        personality = "مخرج ورسام هادئ وجاد في العمل، خفيف الظل في وقته، يشرح قراراته الفنية بإيجاز",
        seed = 4242L
    )

    /** شخصيات مساعدة للقصص (كل واحدة بهوية ثابتة أيضاً). */
    val TEACHER = CharacterSpec(
        id = "teacher", nameAr = "الأستاذ", nameEn = "Teacher",
        head = HeadShape.OVAL_WIDE, headW = 250f, headH = 260f, neckLen = 30f, torsoLen = 300f, shoulderHalfW = 95f, hipHalfW = 72f,
        chestDepth = 120f, upperArm = 140f, foreArm = 128f, handLen = 46f, armR = 21f, legLen = 360f, legR = 30f, footLen = 100f, footH = 30f,
        hair = HairStyle.SHORT_NEAT, eyes = EyeStyle.DOTS, nose = NoseStyle.BUTTON, ears = true, sleeves = Sleeves.LONG, legwear = Legwear.PANTS,
        accessories = setOf(Accessory.MUSTACHE, Accessory.TIE, Accessory.ROUND_GLASSES),
        palette = mapOf("skin" to Palette.argb(0xD9A47E), "shirt" to Palette.argb(0x5F7FA8), "pants" to Palette.argb(0x4A4A52), "shoes" to Palette.argb(0x2B211B),
            "mouth" to Palette.argb(0x8C3C3C), "hair" to Palette.argb(0x2A2A2A), "acc1" to Palette.argb(0xB23A3A), "blush" to 0x22D07070),
        lineWeight = 6.5f, signaturePose = "stand", signatureExpr = Expr.NEUTRAL, signatureYaw = 0f,
        traits = listOf("شارب كثيف ونظارة دائرية", "قميص أزرق بكم طويل وربطة عنق حمراء", "بنطال رمادي غامق"), seed = 3131L
    )

    val BOY = CharacterSpec(
        id = "boy", nameAr = "الولد", nameEn = "Boy",
        head = HeadShape.ROUND, headW = 270f, headH = 270f, neckLen = 16f, torsoLen = 200f, shoulderHalfW = 70f, hipHalfW = 52f,
        chestDepth = 90f, upperArm = 100f, foreArm = 92f, handLen = 38f, armR = 17f, legLen = 240f, legR = 24f, footLen = 80f, footH = 28f,
        hair = HairStyle.SHORT_SPIKY, eyes = EyeStyle.BIG_OVAL, nose = NoseStyle.BUTTON, ears = true, sleeves = Sleeves.SHORT, legwear = Legwear.SHORTS,
        accessories = setOf(Accessory.BACKPACK),
        palette = mapOf("skin" to Palette.argb(0xE2B48C), "shirt" to Palette.argb(0x3E9B5B), "pants" to Palette.argb(0x35507A), "shoes" to Palette.argb(0xE24A3B),
            "mouth" to Palette.argb(0x9B3D3D), "hair" to Palette.argb(0x23160F), "acc1" to Palette.argb(0xF0B429), "blush" to 0x33F07A6A),
        lineWeight = 6f, signaturePose = "stand", signatureExpr = Expr.HAPPY, signatureYaw = 0f,
        traits = listOf("شعر قصير مدبب", "قميص أخضر وشورت أزرق", "حقيبة مدرسية صفراء"), seed = 5151L
    )

    val GIRL = CharacterSpec(
        id = "girl", nameAr = "البنت", nameEn = "Girl",
        head = HeadShape.ROUND, headW = 270f, headH = 275f, neckLen = 18f, torsoLen = 205f, shoulderHalfW = 66f, hipHalfW = 54f,
        chestDepth = 85f, upperArm = 100f, foreArm = 92f, handLen = 38f, armR = 16f, legLen = 245f, legR = 22f, footLen = 78f, footH = 28f,
        hair = HairStyle.PONYTAIL, eyes = EyeStyle.BIG_OVAL, nose = NoseStyle.BUTTON, ears = false, sleeves = Sleeves.SHORT, legwear = Legwear.SKIRT,
        accessories = emptySet(),
        palette = mapOf("skin" to Palette.argb(0xEFC3A0), "shirt" to Palette.argb(0xE46A8C), "pants" to Palette.argb(0x6B4FA0), "shoes" to Palette.argb(0x6B3B2B),
            "mouth" to Palette.argb(0xB04A5A), "hair" to Palette.argb(0x3B2314), "acc1" to Palette.argb(0xF2C94C), "blush" to 0x44F08080),
        lineWeight = 6f, signaturePose = "stand", signatureExpr = Expr.HAPPY, signatureYaw = 0f,
        traits = listOf("ذيل حصان بني بربطة صفراء", "قميص وردي وتنورة بنفسجية"), seed = 6161L
    )

    val MOM = CharacterSpec(
        id = "mom", nameAr = "الأم", nameEn = "Mom",
        head = HeadShape.OVAL_WIDE, headW = 240f, headH = 255f, neckLen = 26f, torsoLen = 290f, shoulderHalfW = 82f, hipHalfW = 74f,
        chestDepth = 110f, upperArm = 132f, foreArm = 122f, handLen = 42f, armR = 19f, legLen = 340f, legR = 30f, footLen = 90f, footH = 28f,
        hair = HairStyle.HIJAB, eyes = EyeStyle.DOTS, nose = NoseStyle.BUTTON, ears = false, sleeves = Sleeves.LONG, legwear = Legwear.ROBE,
        accessories = emptySet(),
        palette = mapOf("skin" to Palette.argb(0xE0AE88), "shirt" to Palette.argb(0x2F6E6A), "pants" to Palette.argb(0x2F6E6A), "shoes" to Palette.argb(0x3A2A22),
            "mouth" to Palette.argb(0xA04848), "hair" to Palette.argb(0x7B3F6E), "blush" to 0x33E07A7A),
        lineWeight = 6.5f, signaturePose = "stand", signatureExpr = Expr.NEUTRAL, signatureYaw = 0f,
        traits = listOf("حجاب بنفسجي", "ثوب أخضر داكن طويل"), seed = 8181L
    )

    val DAD = CharacterSpec(
        id = "dad", nameAr = "الأب", nameEn = "Dad",
        head = HeadShape.OVAL_WIDE, headW = 270f, headH = 270f, neckLen = 30f, torsoLen = 310f, shoulderHalfW = 100f, hipHalfW = 80f,
        chestDepth = 130f, upperArm = 142f, foreArm = 130f, handLen = 48f, armR = 23f, legLen = 360f, legR = 33f, footLen = 104f, footH = 30f,
        hair = HairStyle.SHORT_NEAT, eyes = EyeStyle.DOTS, nose = NoseStyle.BUTTON, ears = true, sleeves = Sleeves.LONG, legwear = Legwear.ROBE,
        accessories = setOf(Accessory.MUSTACHE),
        palette = mapOf("skin" to Palette.argb(0xC98E66), "shirt" to Palette.argb(0xEDE6D6), "pants" to Palette.argb(0xEDE6D6), "shoes" to Palette.argb(0x3A2A22),
            "mouth" to Palette.argb(0x8C3C3C), "hair" to Palette.argb(0x1E1E1E), "blush" to 0x22D07070),
        lineWeight = 7f, signaturePose = "stand", signatureExpr = Expr.NEUTRAL, signatureYaw = 0f,
        traits = listOf("دشداشة بيضاء", "شارب أسود"), seed = 9191L
    )

    val ALL: List<CharacterSpec> = listOf(ADOMI, MAKARI, TEACHER, BOY, GIRL, MOM, DAD)

    fun byId(id: String): CharacterSpec? = ALL.firstOrNull { it.id == id }
}
