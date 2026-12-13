package com.mersam.art

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * مكتبة الحيوانات والأشياء (شخبط): كل موضوع يُبنى من كتل عضوية بخطوط ناعمة (منحنيات تمر بنقاط مدروسة)، لا من
 * دوائر ومستطيلات جاهزة. الدوائر تبقى خطوط بناء بالسكتش فقط (الرأس كتلة، الجسم كتلة، خط الحركة)، ثم تُنظّف.
 *
 * الوحدات: الأرض عند y = 0 والأعلى سالب، والموضوع متجه لليمين (+x). الترتيب من الخلف للأمام، فالأجزاء الأمامية
 * تخفي ما خلفها. كل جزء له اسم (ear، tail، paw...) حتى يُعدَّل وحده لاحقاً.
 */
object Creatures {
    enum class Id(val ar: String, val words: List<String>, val alive: Boolean = true) {
        DOG("كلب", listOf("كلب", "جرو", "جرو", "كلبه", "جراء", "dog", "puppy")),
        CAT("قطة", listOf("قطه", "قطة", "قط", "بزون", "بزونه", "هر", "cat", "kitten")),
        BIRD("عصفور", listOf("عصفور", "طير", "طائر", "بلبل", "bird")),
        FISH("سمكة", listOf("سمكه", "سمكة", "سمك", "fish")),
        RABBIT("أرنب", listOf("ارنب", "أرنب", "rabbit", "bunny")),
        TREE("شجرة", listOf("شجره", "شجرة", "شجر", "tree"), alive = false),
        FLOWER("وردة", listOf("ورده", "وردة", "زهره", "زهرة", "ورد", "flower"), alive = false),
        HOUSE("بيت", listOf("بيت", "منزل", "دار", "house", "home"), alive = false),
        CAR("سيارة", listOf("سياره", "سيارة", "سيارات", "car"), alive = false),
        APPLE("تفاحة", listOf("تفاحه", "تفاحة", "تفاح", "apple"), alive = false),
    }

    enum class Pose(val ar: String) { STAND("واقف"), SIT("قاعد") }

    /** ألوان افتراضية لكل موضوع (رموز مقفلة). */
    val PALETTES: Map<Id, Map<String, Int>> = mapOf(
        Id.DOG to mapOf("fur" to 0xFFC98B53.toInt(), "fur2" to 0xFF9C6436.toInt(), "belly" to 0xFFF2DCC0.toInt(), "nose" to 0xFF2A1E1A.toInt(), "blush" to 0xFFF4A3A8.toInt()),
        Id.CAT to mapOf("fur" to 0xFFF0A04B.toInt(), "fur2" to 0xFFC9762E.toInt(), "belly" to 0xFFFFF1E0.toInt(), "nose" to 0xFFF28CA0.toInt(), "inner_ear" to 0xFFF6B8C4.toInt(), "stripe" to 0xFFB4651F.toInt(), "blush" to 0xFFF4A3A8.toInt()),
        Id.BIRD to mapOf("fur" to 0xFF5BA8E0.toInt(), "fur2" to 0xFF3B7FB8.toInt(), "belly" to 0xFFF5E6B8.toInt(), "beak" to 0xFFF2A33A.toInt(), "blush" to 0xFFF4A3A8.toInt()),
        Id.FISH to mapOf("fur" to 0xFFF28B45.toInt(), "fur2" to 0xFFE0602A.toInt(), "fin" to 0xFFF7B267.toInt(), "belly" to 0xFFFFD9A8.toInt()),
        Id.RABBIT to mapOf("fur" to 0xFFEDE6DE.toInt(), "fur2" to 0xFFCFC3B7.toInt(), "belly" to 0xFFFFFFFF.toInt(), "nose" to 0xFFF28CA0.toInt(), "inner_ear" to 0xFFF6B8C4.toInt(), "blush" to 0xFFF4A3A8.toInt()),
        Id.TREE to mapOf("trunk" to 0xFF8A5A3A.toInt(), "trunk2" to 0xFF6B4329.toInt(), "leaf" to 0xFF5FAE5A.toInt(), "leaf2" to 0xFF3F8A43.toInt()),
        Id.FLOWER to mapOf("leaf" to 0xFF5FAE5A.toInt(), "leaf2" to 0xFF3F8A43.toInt(), "petal" to 0xFFF27BA0.toInt(), "petal2" to 0xFFD9577F.toInt(), "center" to 0xFFF7C948.toInt()),
        Id.HOUSE to mapOf("wall" to 0xFFF2D7B0.toInt(), "wall2" to 0xFFDDBB8E.toInt(), "roof" to 0xFFC8553D.toInt(), "roof2" to 0xFFA2402D.toInt(), "door" to 0xFF8A5A3A.toInt(), "window" to 0xFFA8D8F0.toInt(), "hub" to 0xFFE8C46A.toInt()),
        Id.CAR to mapOf("body" to 0xFFE04848.toInt(), "body2" to 0xFFB83333.toInt(), "glass" to 0xFFA8D8F0.toInt(), "wheel" to 0xFF2A2A2A.toInt(), "hub" to 0xFFCCCCCC.toInt(), "light" to 0xFFFFE08A.toInt()),
        Id.APPLE to mapOf("apple" to 0xFFE0413A.toInt(), "apple2" to 0xFFB82E2A.toInt(), "leaf" to 0xFF5FAE5A.toInt(), "stem" to 0xFF6B4A2E.toInt()),
    )

    /** يتعرف على الموضوع المطلوب من كلام المستخدم. */
    fun find(text: String): Id? {
        val t = " " + text.replace(Regex("[\u064B-\u0652]"), "").replace('أ', 'ا').replace('إ', 'ا').replace('ة', 'ه') + " "
        return Id.entries.firstOrNull { id -> id.words.any { w -> Regex("(^|[\\s،,.؟!و])(ال)?${Regex.escape(w.replace('أ', 'ا').replace('ة', 'ه'))}(ه|ات|ين|ا)?([\\s،,.؟!]|$)").containsMatchIn(t) } }
    }

    private const val LW = 3f
    private const val DW = 1.9f

    /** بانٍ صغير: كل دالة تضيف عنصراً باسم جزئه. */
    private class B {
        val out = ArrayList<Prim>()
        fun blob(pts: List<P>, fill: String?, part: String, stroke: String? = "line", w: Float = LW, tension: Float = 1f, kind: Kind = Kind.SHAPE, alpha: Float = 1f) {
            out += Prim(Path.smooth(pts, closed = true, tension = tension), fill, stroke, if (stroke == null) 0f else w, part, kind, alpha)
        }
        fun limb(pts: List<P>, radii: List<Float>, fill: String, part: String) { out += Prim(Shapes.limb(pts, radii), fill, "line", LW, part) }
        fun detail(pts: List<P>, part: String, w: Float = DW, stroke: String = "line") { out += Prim(Path.smooth(pts), null, stroke, w, part, Kind.DETAIL) }
        fun construct(cmds: List<Cmd>) { out += Prim(cmds, null, "sketch", 1.6f, "construct", Kind.CONSTRUCTION) }
        fun shade(pts: List<P>, part: String) { out += Prim(Path.smooth(pts, closed = true), "shadow", null, 0f, part, Kind.SHADE, 0.55f) }
        fun light(pts: List<P>, part: String) { out += Prim(Path.smooth(pts, closed = true), "highlight", null, 0f, part, Kind.HIGHLIGHT, 0.8f) }
        fun ground(cx: Float, rx: Float) { out += Prim(Path.smooth(egg(cx, -1f, rx, 7f), closed = true), "shadow", null, 0f, "shadow", Kind.SHADE, 0.45f) }
    }

    /** شكل بيضة عضوي (أعلى أعرض قليلاً من الأسفل) بنقاط تُنعَّم: للعيون والعجلات بدل الدائرة الهندسية. */
    fun egg(cx: Float, cy: Float, rx: Float, ry: Float, top: Float = 1f, bottom: Float = 0.92f, n: Int = 10): List<P> = (0 until n).map { i ->
        val a = 2 * PI.toFloat() * i / n
        val s = sin(a)
        P(cx + cos(a) * rx * (if (s < 0) top else bottom), cy + s * ry)
    }

    private fun bumpy(cx: Float, cy: Float, rx: Float, ry: Float, bumps: Int, depth: Float, n: Int = 36, phase: Float = 0f): List<P> = (0 until n).map { i ->
        val a = 2 * PI.toFloat() * i / n
        val r = 1f + depth * cos(bumps * a + phase).let { if (it > 0) it else it * 0.35f }
        P(cx + cos(a) * rx * r, cy + sin(a) * ry * r)
    }

    private fun mv(pts: List<P>, dx: Float, dy: Float) = pts.map { P(it.x + dx, it.y + dy) }

    /** عين كرتونية حسب التعبير، [look] اتجاه النظر. */
    private fun B.eye(c: P, rx: Float, ry: Float, e: Expr, look: P = P(0.25f, 0f), browSide: Float = 1f) {
        when (e) {
            Expr.LAUGH, Expr.SLEEP, Expr.SLEEPY -> {
                val up = if (e == Expr.LAUGH) -1f else 1f
                detail(listOf(P(c.x - rx, c.y), P(c.x, c.y + up * ry * 0.55f), P(c.x + rx, c.y)), "lid", LW * 0.8f)
                return
            }
            else -> Unit
        }
        val ryE = if (e == Expr.SURPRISED || e == Expr.SCARED) ry * 1.12f else ry
        blob(egg(c.x, c.y, rx, ryE), "eye", "eye", w = DW * 1.1f)
        val pr = if (e == Expr.SURPRISED || e == Expr.SCARED) min(rx, ryE) * 0.38f else min(rx, ryE) * 0.62f
        val pc = P(c.x + look.x * rx * 0.45f, c.y + look.y * ryE * 0.4f + if (e == Expr.SAD) ryE * 0.2f else 0f)
        blob(egg(pc.x, pc.y, pr, pr * 1.08f, n = 8), "iris", "pupil", stroke = null)
        light(egg(pc.x - pr * 0.35f, pc.y - pr * 0.4f, pr * 0.3f, pr * 0.3f, n = 6), "glint")
        val by = c.y - ryE * 1.45f
        when (e) {
            Expr.SAD, Expr.WORRIED, Expr.CRY -> detail(listOf(P(c.x - rx * browSide, by + 2f), P(c.x + rx * 0.9f * browSide, by - 3f)), "brow")
            Expr.ANGRY -> detail(listOf(P(c.x - rx * browSide, by - 3f), P(c.x + rx * 0.9f * browSide, by + 3f)), "brow", LW * 0.9f)
            Expr.SURPRISED, Expr.SCARED -> detail(listOf(P(c.x - rx * 0.8f, by - 2f), P(c.x, by - 5f), P(c.x + rx * 0.8f, by - 2f)), "brow")
            else -> Unit
        }
    }

    /** يبني عناصر الموضوع بوحداته. */
    fun prims(id: Id, e: Expr = Expr.HAPPY, pose: Pose = Pose.STAND): List<Prim> {
        val b = B()
        when (id) {
            Id.DOG -> if (pose == Pose.SIT) dogSit(b, e) else dogStand(b, e)
            Id.CAT -> cat(b, e)
            Id.BIRD -> bird(b, e)
            Id.FISH -> fish(b, e)
            Id.RABBIT -> rabbit(b, e)
            Id.TREE -> tree(b)
            Id.FLOWER -> flower(b)
            Id.HOUSE -> house(b)
            Id.CAR -> car(b)
            Id.APPLE -> apple(b)
        }
        return b.out
    }

    // ------------------------------------------------------------------------------------------- الكلب

    private fun dogHead(b: B, e: Expr, dx: Float, dy: Float) = with(b) {
        construct(Path.circle(P(95f + dx, -140f + dy), 36f))
        construct(Path.smooth(listOf(P(70f + dx, -142f + dy), P(98f + dx, -146f + dy), P(150f + dx, -126f + dy)))) // محور الوجه
        blob(mv(listOf(P(70f, -160f), P(58f, -150f), P(48f, -124f), P(54f, -106f), P(66f, -112f), P(76f, -138f)), dx, dy), "fur2", "ear")
        blob(mv(listOf(P(58f, -136f), P(62f, -160f), P(80f, -176f), P(104f, -177f), P(122f, -163f), P(129f, -141f), P(123f, -119f), P(105f, -106f), P(80f, -106f), P(63f, -116f)), dx, dy), "fur", "head")
        shade(mv(listOf(P(66f, -118f), P(84f, -108f), P(104f, -108f), P(96f, -114f), P(76f, -116f)), dx, dy), "head")
        blob(mv(listOf(P(108f, -139f), P(127f, -139f), P(142f, -133f), P(151f, -121f), P(147f, -108f), P(131f, -102f), P(112f, -104f), P(104f, -117f)), dx, dy), "belly", "snout")
        blob(mv(listOf(P(140f, -135f), P(152f, -132f), P(155f, -124f), P(147f, -119f), P(138f, -124f)), dx, dy), "nose", "nose", tension = 0.9f)
        light(mv(egg(145f, -130f, 3f, 2f, n = 6), dx, dy), "nose")
        val open = e == Expr.HAPPY || e == Expr.LAUGH
        if (open) blob(mv(listOf(P(128f, -107f), P(139f, -107f), P(140f, -96f), P(134f, -91f), P(127f, -96f)), dx, dy), "tongue", "tongue")
        val mouth = when (e) {
            Expr.SAD, Expr.CRY, Expr.WORRIED -> listOf(P(147f, -116f), P(141f, -110f), P(132f, -110f), P(125f, -106f))
            Expr.SURPRISED, Expr.SCARED -> listOf(P(147f, -116f), P(143f, -108f), P(136f, -104f))
            Expr.ANGRY -> listOf(P(147f, -116f), P(140f, -112f), P(128f, -113f))
            else -> listOf(P(147f, -117f), P(143f, -109f), P(134f, -106f), P(124f, -109f))
        }
        detail(mv(mouth, dx, dy), "mouth", LW * 0.8f)
        if (e == Expr.SURPRISED || e == Expr.SCARED) blob(mv(egg(136f, -101f, 4f, 5f, n = 8), dx, dy), "iris", "mouth", w = DW)
        blob(mv(listOf(P(84f, -171f), P(97f, -175f), P(102f, -160f), P(99f, -134f), P(90f, -118f), P(80f, -124f), P(78f, -148f)), dx, dy), "fur2", "ear")
        detail(mv(listOf(P(88f, -160f), P(92f, -140f), P(89f, -126f)), dx, dy), "ear", DW * 0.8f)
        eye(P(108f + dx, -147f + dy), 8f, 10f, e)
        eye(P(128f + dx, -149f + dy), 5.5f, 9f, e, browSide = -1f)
        if (e != Expr.ANGRY) blob(mv(egg(113f, -126f, 6f, 3.4f, n = 8), dx, dy), "blush", "blush", stroke = null, alpha = 0.55f)
        if (e == Expr.CRY) blob(mv(listOf(P(110f, -136f), P(114f, -126f), P(110f, -122f), P(106f, -126f)), dx, dy), "tear", "tear", w = DW)
    }

    private fun paw(b: B, x: Float, fill: String, part: String = "paw") {
        b.blob(listOf(P(x - 12f, -1f), P(x - 13f, -9f), P(x - 4f, -14f), P(x + 10f, -12f), P(x + 16f, -5f), P(x + 12f, 0f)), fill, part)
        b.detail(listOf(P(x + 4f, -1f), P(x + 5f, -6f)), part, DW * 0.8f)
        b.detail(listOf(P(x + 9f, -1f), P(x + 10f, -5f)), part, DW * 0.8f)
    }

    private fun dogStand(b: B, e: Expr) = with(b) {
        ground(5f, 100f)
        construct(Path.smooth(listOf(P(-95f, -120f), P(-60f, -100f), P(0f, -95f), P(60f, -112f), P(95f, -150f)))) // خط الحركة
        construct(Path.ellipse(-5f, -84f, 80f, 30f))
        val happyTail = e == Expr.HAPPY || e == Expr.LAUGH || e == Expr.SURPRISED
        if (happyTail) limb(listOf(P(-74f, -92f), P(-92f, -106f), P(-104f, -128f), P(-106f, -148f)), listOf(8f, 7f, 5.5f, 3f), "fur", "tail")
        else limb(listOf(P(-74f, -86f), P(-90f, -74f), P(-100f, -56f), P(-104f, -40f)), listOf(8f, 7f, 5.5f, 3f), "fur", "tail")
        limb(listOf(P(-52f, -72f), P(-60f, -42f), P(-55f, -12f)), listOf(12f, 9f, 8f), "fur2", "leg"); paw(this, -50f, "fur2")
        limb(listOf(P(44f, -72f), P(42f, -40f), P(45f, -12f)), listOf(10f, 8f, 8f), "fur2", "leg"); paw(this, 50f, "fur2")
        blob(listOf(P(76f, -78f), P(66f, -104f), P(30f, -113f), P(-20f, -111f), P(-66f, -105f), P(-87f, -86f), P(-80f, -64f), P(-50f, -56f), P(-6f, -58f), P(36f, -58f), P(66f, -62f)), "fur", "body")
        blob(listOf(P(-30f, -109f), P(-8f, -111f), P(12f, -101f), P(2f, -91f), P(-24f, -93f)), "fur2", "spot", stroke = null)
        shade(listOf(P(-70f, -66f), P(-30f, -60f), P(30f, -60f), P(60f, -64f), P(20f, -70f), P(-40f, -70f)), "body")
        blob(listOf(P(52f, -62f), P(72f, -68f), P(80f, -86f), P(70f, -99f), P(60f, -84f), P(48f, -72f)), "belly", "belly", stroke = null)
        detail(listOf(P(64f, -66f), P(68f, -60f), P(72f, -67f)), "belly")
        limb(listOf(P(-44f, -82f), P(-53f, -48f), P(-47f, -30f), P(-43f, -12f)), listOf(21f, 13f, 9.5f, 9f), "fur", "leg"); paw(this, -40f, "fur")
        limb(listOf(P(55f, -78f), P(59f, -44f), P(61f, -12f)), listOf(12.5f, 10f, 9f), "fur", "leg"); paw(this, 64f, "fur")
        blob(listOf(P(46f, -96f), P(56f, -120f), P(80f, -128f), P(98f, -114f), P(84f, -86f), P(62f, -78f)), "fur", "neck", stroke = null)
        dogHead(this, e, 0f, 0f)
    }

    private fun dogSit(b: B, e: Expr) = with(b) {
        ground(0f, 80f)
        construct(Path.smooth(listOf(P(-50f, -10f), P(-40f, -70f), P(10f, -120f), P(40f, -160f))))
        construct(Path.ellipse(-2f, -62f, 50f, 58f))
        limb(listOf(P(-40f, -10f), P(-62f, -8f), P(-82f, -14f), P(-94f, -28f)), listOf(8f, 7f, 6f, 3f), "fur", "tail")
        limb(listOf(P(34f, -82f), P(33f, -42f), P(36f, -12f)), listOf(10f, 8f, 8f), "fur2", "leg"); paw(this, 40f, "fur2")
        blob(listOf(P(-46f, -12f), P(-58f, -40f), P(-48f, -80f), P(-20f, -110f), P(14f, -122f), P(44f, -112f), P(55f, -80f), P(48f, -40f), P(30f, -14f), P(0f, -8f)), "fur", "body")
        blob(listOf(P(34f, -108f), P(50f, -94f), P(52f, -66f), P(42f, -50f), P(30f, -70f), P(28f, -96f)), "belly", "belly", stroke = null)
        blob(listOf(P(-44f, -14f), P(-50f, -40f), P(-36f, -62f), P(-10f, -62f), P(6f, -40f), P(4f, -16f), P(-16f, -8f)), "fur", "leg")
        detail(listOf(P(-30f, -54f), P(-14f, -50f), P(-4f, -36f)), "leg")
        paw(this, 12f, "fur")
        limb(listOf(P(46f, -88f), P(49f, -48f), P(51f, -12f)), listOf(11f, 9f, 9f), "fur", "leg"); paw(this, 55f, "fur")
        dogHead(this, e, -62f, -20f)
    }

    // ------------------------------------------------------------------------------------------- القطة

    private fun cat(b: B, e: Expr) = with(b) {
        ground(0f, 60f)
        construct(Path.circle(P(14f, -134f), 32f)); construct(Path.ellipse(-4f, -54f, 40f, 48f))
        limb(listOf(P(-30f, -10f), P(-52f, -12f), P(-66f, -28f), P(-68f, -52f), P(-58f, -68f)), listOf(7f, 7f, 6f, 5f, 4f), "fur", "tail")
        detail(listOf(P(-60f, -30f), P(-70f, -32f)), "tail", DW, "stripe"); detail(listOf(P(-64f, -50f), P(-74f, -50f)), "tail", DW, "stripe")
        limb(listOf(P(22f, -70f), P(20f, -34f), P(22f, -8f)), listOf(7f, 6f, 6f), "fur2", "leg")
        blob(listOf(P(-36f, -8f), P(-46f, -34f), P(-38f, -70f), P(-14f, -96f), P(14f, -103f), P(34f, -86f), P(39f, -52f), P(30f, -20f), P(10f, -8f)), "fur", "body")
        detail(listOf(P(-30f, -80f), P(-22f, -74f)), "body", DW, "stripe"); detail(listOf(P(-38f, -60f), P(-28f, -56f)), "body", DW, "stripe")
        blob(listOf(P(20f, -96f), P(34f, -82f), P(35f, -56f), P(26f, -46f), P(18f, -64f)), "belly", "belly", stroke = null)
        blob(listOf(P(-36f, -10f), P(-42f, -34f), P(-28f, -54f), P(-6f, -50f), P(2f, -28f), P(-4f, -10f), P(-20f, -6f)), "fur", "leg")
        limb(listOf(P(30f, -72f), P(32f, -36f), P(34f, -8f)), listOf(8f, 7f, 7f), "fur", "leg")
        blob(listOf(P(24f, -1f), P(24f, -9f), P(33f, -12f), P(42f, -8f), P(42f, -1f)), "fur", "paw")
        // الرأس والأذنان (الأذن تنتهي بطرف مدبب: شد منخفض)
        blob(listOf(P(-16f, -144f), P(-26f, -186f), P(-14f, -180f), P(4f, -160f)), "fur", "ear", tension = 0.45f)
        blob(listOf(P(26f, -162f), P(44f, -190f), P(50f, -178f), P(48f, -146f)), "fur", "ear", tension = 0.45f)
        blob(listOf(P(-22f, -128f), P(-20f, -150f), P(-4f, -163f), P(18f, -167f), P(40f, -159f), P(52f, -140f), P(50f, -118f), P(34f, -104f), P(10f, -100f), P(-12f, -108f)), "fur", "head")
        blob(listOf(P(-14f, -152f), P(-20f, -176f), P(-4f, -160f)), "inner_ear", "ear_inner", stroke = null, tension = 0.5f)
        blob(listOf(P(32f, -162f), P(43f, -182f), P(44f, -154f)), "inner_ear", "ear_inner", stroke = null, tension = 0.5f)
        detail(listOf(P(4f, -162f), P(8f, -152f)), "head", DW, "stripe"); detail(listOf(P(14f, -165f), P(15f, -154f)), "head", DW, "stripe"); detail(listOf(P(24f, -163f), P(22f, -153f)), "head", DW, "stripe")
        eye(P(5f, -135f), 7.5f, 8.5f, e, look = P(0.3f, 0.05f))
        eye(P(33f, -135f), 7.5f, 8.5f, e, look = P(0.3f, 0.05f), browSide = -1f)
        blob(listOf(P(16f, -125f), P(26f, -125f), P(21f, -119f)), "nose", "nose", tension = 0.6f, w = DW)
        val m = when (e) {
            Expr.SAD, Expr.CRY, Expr.WORRIED -> listOf(P(13f, -110f), P(21f, -114f), P(29f, -110f))
            Expr.SURPRISED, Expr.SCARED -> listOf(P(18f, -111f), P(21f, -108f), P(24f, -111f))
            else -> listOf(P(13f, -114f), P(17f, -111f), P(21f, -116f), P(25f, -111f), P(29f, -114f))
        }
        detail(m, "mouth", LW * 0.7f)
        if (e == Expr.HAPPY || e == Expr.LAUGH) blob(egg(21f, -109f, 3f, 3f, n = 6), "tongue", "tongue", w = DW * 0.8f)
        for ((y, d) in listOf(-120f to -4f, -116f to 0f, -112f to 4f)) { detail(listOf(P(0f, y), P(-26f, y + d)), "whisker", DW * 0.7f); detail(listOf(P(42f, y), P(66f, y + d)), "whisker", DW * 0.7f) }
        blob(egg(-2f, -121f, 5f, 3f, n = 8), "blush", "blush", stroke = null, alpha = 0.5f); blob(egg(44f, -121f, 5f, 3f, n = 8), "blush", "blush", stroke = null, alpha = 0.5f)
    }

    // ------------------------------------------------------------------------------------------- العصفور

    private fun bird(b: B, e: Expr) = with(b) {
        ground(0f, 40f)
        construct(Path.circle(P(4f, -62f), 40f)); construct(Path.circle(P(24f, -104f), 20f))
        for (x in listOf(-6f, 12f)) { detail(listOf(P(x, -26f), P(x - 2f, -4f)), "leg", LW * 0.8f, "beak"); detail(listOf(P(x - 10f, -1f), P(x - 2f, -4f), P(x + 8f, -1f)), "leg", LW * 0.7f, "beak") }
        blob(listOf(P(-40f, -50f), P(-72f, -46f), P(-82f, -36f), P(-64f, -32f), P(-40f, -36f)), "fur2", "tail", tension = 0.7f)
        blob(listOf(P(-40f, -46f), P(-30f, -82f), P(0f, -97f), P(30f, -89f), P(43f, -60f), P(30f, -30f), P(0f, -22f), P(-28f, -28f)), "fur", "body")
        blob(listOf(P(12f, -32f), P(34f, -46f), P(38f, -68f), P(26f, -62f), P(8f, -46f)), "belly", "belly", stroke = null)
        blob(listOf(P(-32f, -66f), P(-8f, -80f), P(14f, -70f), P(10f, -52f), P(-14f, -44f), P(-36f, -50f)), "fur2", "wing")
        detail(listOf(P(-22f, -60f), P(-6f, -64f), P(6f, -58f)), "wing"); detail(listOf(P(-26f, -52f), P(-10f, -54f), P(2f, -50f)), "wing")
        blob(listOf(P(20f, -124f), P(17f, -136f), P(26f, -128f), P(29f, -138f), P(31f, -124f)), "fur2", "crest", tension = 0.6f)
        blob(listOf(P(4f, -100f), P(8f, -118f), P(24f, -126f), P(40f, -118f), P(45f, -100f), P(35f, -86f), P(14f, -86f)), "fur", "head")
        blob(listOf(P(42f, -108f), P(60f, -103f), P(42f, -96f)), "beak", "beak", tension = 0.4f)
        if (e == Expr.HAPPY || e == Expr.LAUGH || e == Expr.SURPRISED) detail(listOf(P(43f, -102f), P(54f, -102f)), "beak", DW * 0.8f)
        eye(P(30f, -107f), 6f, 7f, e, look = P(0.35f, 0f))
        blob(egg(30f, -94f, 4f, 2.4f, n = 8), "blush", "blush", stroke = null, alpha = 0.5f)
    }

    // ------------------------------------------------------------------------------------------- السمكة

    private fun fish(b: B, e: Expr) = with(b) {
        construct(Path.ellipse(5f, -62f, 56f, 30f))
        blob(listOf(P(-48f, -60f), P(-78f, -88f), P(-88f, -82f), P(-74f, -60f), P(-88f, -38f), P(-78f, -32f)), "fur2", "fin", tension = 0.6f)
        blob(listOf(P(-14f, -88f), P(0f, -110f), P(22f, -106f), P(26f, -90f)), "fin", "fin", tension = 0.7f)
        blob(listOf(P(-50f, -60f), P(-30f, -85f), P(10f, -93f), P(44f, -81f), P(62f, -61f), P(44f, -40f), P(10f, -30f), P(-30f, -38f)), "fur", "body")
        blob(listOf(P(-20f, -42f), P(10f, -34f), P(40f, -44f), P(20f, -50f), P(-10f, -48f)), "belly", "belly", stroke = null)
        for (x in listOf(-24f, -8f, 8f)) detail(listOf(P(x, -76f), P(x + 6f, -64f), P(x, -52f)), "spot", DW * 0.8f)
        blob(listOf(P(8f, -60f), P(-6f, -50f), P(-18f, -40f), P(-8f, -38f), P(6f, -46f)), "fin", "fin", tension = 0.8f)
        detail(listOf(P(4f, -54f), P(-10f, -42f)), "fin", DW * 0.7f)
        eye(P(38f, -68f), 7f, 7.5f, e, look = P(0.4f, 0f))
        detail(if (e == Expr.SAD) listOf(P(52f, -50f), P(57f, -53f), P(61f, -50f)) else listOf(P(52f, -53f), P(57f, -50f), P(61f, -54f)), "mouth", LW * 0.7f)
    }

    // ------------------------------------------------------------------------------------------- الأرنب

    private fun rabbit(b: B, e: Expr) = with(b) {
        ground(0f, 55f)
        construct(Path.circle(P(14f, -98f), 24f)); construct(Path.ellipse(-4f, -42f, 36f, 40f))
        blob(bumpy(-40f, -26f, 13f, 12f, 5, 0.12f, 20), "belly", "tail")
        blob(listOf(P(-36f, -6f), P(-44f, -36f), P(-30f, -68f), P(0f, -80f), P(26f, -66f), P(32f, -36f), P(20f, -8f)), "fur", "body")
        blob(listOf(P(8f, -70f), P(24f, -60f), P(26f, -36f), P(14f, -30f), P(6f, -50f)), "belly", "belly", stroke = null)
        blob(listOf(P(-34f, -8f), P(-38f, -30f), P(-22f, -46f), P(0f, -40f), P(4f, -18f), P(-8f, -6f)), "fur", "leg")
        blob(listOf(P(-6f, -1f), P(-6f, -8f), P(10f, -10f), P(24f, -6f), P(22f, 0f)), "fur", "paw")
        blob(listOf(P(16f, -28f), P(18f, -40f), P(28f, -40f), P(30f, -28f), P(26f, -24f)), "fur", "paw")
        blob(listOf(P(0f, -116f), P(-12f, -166f), P(-4f, -184f), P(8f, -172f), P(11f, -122f)), "fur", "ear", tension = 0.8f)
        blob(listOf(P(2f, -126f), P(-5f, -166f), P(4f, -174f), P(7f, -130f)), "inner_ear", "ear_inner", stroke = null)
        blob(listOf(P(-10f, -94f), P(-8f, -114f), P(10f, -124f), P(32f, -118f), P(41f, -100f), P(31f, -82f), P(8f, -78f)), "fur", "head")
        blob(listOf(P(16f, -120f), P(20f, -170f), P(31f, -180f), P(35f, -162f), P(27f, -118f)), "fur", "ear", tension = 0.8f)
        blob(listOf(P(21f, -128f), P(25f, -166f), P(30f, -168f), P(27f, -130f)), "inner_ear", "ear_inner", stroke = null)
        eye(P(10f, -102f), 5.5f, 7f, e, look = P(0.3f, 0f)); eye(P(29f, -102f), 5.5f, 7f, e, look = P(0.3f, 0f), browSide = -1f)
        blob(listOf(P(17f, -91f), P(23f, -91f), P(20f, -87f)), "nose", "nose", tension = 0.6f, w = DW)
        detail(listOf(P(20f, -87f), P(20f, -83f)), "mouth", DW); detail(listOf(P(15f, -81f), P(20f, -83f), P(25f, -81f)), "mouth", DW)
        for (y in listOf(-88f, -84f)) { detail(listOf(P(6f, y), P(-12f, y - 2f)), "whisker", DW * 0.6f); detail(listOf(P(34f, y), P(52f, y - 2f)), "whisker", DW * 0.6f) }
        blob(egg(4f, -90f, 4f, 2.5f, n = 8), "blush", "blush", stroke = null, alpha = 0.5f); blob(egg(36f, -90f, 4f, 2.5f, n = 8), "blush", "blush", stroke = null, alpha = 0.5f)
    }

    // ------------------------------------------------------------------------------------------- الأشياء

    private fun tree(b: B) = with(b) {
        ground(0f, 60f)
        construct(Path.circle(P(0f, -150f), 70f)); construct(Path.smooth(listOf(P(0f, 0f), P(0f, -90f))))
        blob(listOf(P(-16f, 0f), P(-11f, -50f), P(-18f, -84f), P(-4f, -76f), P(0f, -94f), P(6f, -76f), P(20f, -86f), P(13f, -50f), P(18f, 0f)), "trunk", "trunk", tension = 0.8f)
        detail(listOf(P(-4f, -12f), P(-2f, -30f), P(-5f, -44f)), "trunk", DW, "trunk2"); detail(listOf(P(6f, -20f), P(5f, -36f)), "trunk", DW, "trunk2")
        blob(bumpy(0f, -150f, 72f, 60f, 7, 0.14f, 42), "leaf", "canopy")
        blob(bumpy(-22f, -128f, 30f, 22f, 4, 0.12f, 20), "leaf2", "canopy", stroke = null)
        detail(listOf(P(18f, -170f), P(30f, -176f), P(42f, -170f)), "canopy", DW, "leaf2"); detail(listOf(P(-40f, -176f), P(-28f, -184f), P(-16f, -180f)), "canopy", DW, "leaf2")
        light(bumpy(-24f, -182f, 18f, 10f, 3, 0.1f, 14), "canopy")
    }

    private fun flower(b: B) = with(b) {
        construct(Path.circle(P(2f, -132f), 30f)); construct(Path.smooth(listOf(P(0f, 0f), P(4f, -60f), P(2f, -110f))))
        limb(listOf(P(0f, 0f), P(4f, -40f), P(0f, -80f), P(2f, -112f)), listOf(3.2f, 3f, 2.8f, 2.6f), "leaf", "stem")
        blob(listOf(P(2f, -40f), P(22f, -54f), P(40f, -50f), P(26f, -38f)), "leaf", "leaf", tension = 0.7f); detail(listOf(P(4f, -42f), P(30f, -48f)), "leaf", DW * 0.8f, "leaf2")
        blob(listOf(P(0f, -66f), P(-20f, -80f), P(-38f, -76f), P(-22f, -64f)), "leaf", "leaf", tension = 0.7f); detail(listOf(P(-2f, -68f), P(-28f, -74f)), "leaf", DW * 0.8f, "leaf2")
        val c = P(2f, -132f)
        for (i in 0 until 6) {
            val a = (i * 60f - 90f) * PI.toFloat() / 180f
            val d = P(cos(a), sin(a)); val n = d.perp()
            val base = c + d * 8f; val tip = c + d * 36f
            blob(listOf(base + n * 4f, c + d * 20f + n * 13f, tip + n * 6f, tip + d * 2f, tip - n * 6f, c + d * 20f - n * 13f, base - n * 4f), if (i % 2 == 0) "petal" else "petal2", "petal", tension = 0.9f)
        }
        blob(bumpy(c.x, c.y, 11f, 11f, 6, 0.08f, 18), "center", "center")
        for (k in 0 until 4) detail(listOf(P(c.x - 4f + k * 3f, c.y - 2f), P(c.x - 3f + k * 3f, c.y + 1f)), "center", DW * 0.6f)
    }

    private fun house(b: B) = with(b) {
        ground(0f, 110f)
        construct(Path.polygon(listOf(P(-80f, 0f), P(-80f, -110f), P(80f, -110f), P(80f, 0f))))
        construct(Path.polygon(listOf(P(-96f, -106f), P(0f, -186f), P(96f, -106f))))
        blob(listOf(P(46f, -150f), P(46f, -186f), P(66f, -186f), P(66f, -134f)), "roof2", "chimney", tension = 0.2f)
        blob(listOf(P(-80f, 0f), P(-81f, -56f), P(-80f, -112f), P(0f, -113f), P(80f, -112f), P(81f, -56f), P(80f, 0f), P(0f, 1f)), "wall", "facade", tension = 0.25f)
        shade(listOf(P(-78f, -112f), P(78f, -112f), P(78f, -100f), P(-78f, -100f)), "facade")
        blob(listOf(P(-100f, -104f), P(-50f, -146f), P(0f, -190f), P(50f, -146f), P(100f, -104f), P(0f, -110f)), "roof", "roof", tension = 0.3f)
        for (k in 1..3) detail(listOf(P(-100f + k * 22f, -106f - k * 18f), P(100f - k * 22f, -106f - k * 18f)), "roof", DW * 0.8f, "roof2")
        blob(listOf(P(-20f, 0f), P(-21f, -40f), P(-18f, -66f), P(0f, -72f), P(18f, -66f), P(21f, -40f), P(20f, 0f)), "door", "door", tension = 0.6f)
        blob(egg(12f, -32f, 2.5f, 2.5f, n = 6), "hub", "door", w = DW * 0.7f)
        for (x in listOf(-54f, 54f)) {
            blob(listOf(P(x - 16f, -48f), P(x - 16f, -82f), P(x + 16f, -82f), P(x + 16f, -48f)), "window", "pane", tension = 0.2f)
            detail(listOf(P(x, -82f), P(x, -48f)), "pane", DW); detail(listOf(P(x - 16f, -65f), P(x + 16f, -65f)), "pane", DW)
            light(listOf(P(x - 13f, -79f), P(x - 4f, -79f), P(x - 12f, -70f)), "pane")
        }
    }

    private fun car(b: B) = with(b) {
        ground(0f, 100f)
        construct(Path.polygon(listOf(P(-92f, -26f), P(-92f, -60f), P(92f, -60f), P(92f, -26f)))); construct(Path.circle(P(-52f, -22f), 20f)); construct(Path.circle(P(52f, -22f), 20f))
        blob(listOf(P(-92f, -30f), P(-90f, -58f), P(-52f, -64f), P(-30f, -94f), P(30f, -96f), P(56f, -66f), P(90f, -60f), P(96f, -36f), P(84f, -24f), P(-82f, -24f)), "body", "body", tension = 0.8f)
        shade(listOf(P(-88f, -34f), P(90f, -36f), P(84f, -26f), P(-82f, -26f)), "body")
        blob(listOf(P(-40f, -64f), P(-24f, -88f), P(-4f, -89f), P(-4f, -64f)), "glass", "pane", tension = 0.5f)
        blob(listOf(P(4f, -64f), P(4f, -89f), P(26f, -88f), P(44f, -66f)), "glass", "pane", tension = 0.5f)
        detail(listOf(P(0f, -64f), P(0f, -30f)), "body", DW, "body2"); detail(listOf(P(8f, -50f), P(18f, -50f)), "body", LW * 0.8f)
        blob(listOf(P(84f, -50f), P(94f, -48f), P(94f, -40f), P(84f, -42f)), "light", "light", tension = 0.6f, w = DW)
        for (x in listOf(-52f, 52f)) {
            blob(egg(x, -20f, 20f, 20f, 0.98f, 1f, 12), "wheel", "wheel")
            blob(egg(x, -20f, 8f, 8f, 1f, 1f, 8), "hub", "wheel", w = DW)
        }
    }

    private fun apple(b: B) = with(b) {
        ground(0f, 40f)
        construct(Path.circle(P(0f, -42f), 44f))
        blob(listOf(P(0f, -72f), P(20f, -84f), P(40f, -76f), P(48f, -46f), P(34f, -10f), P(12f, -3f), P(0f, -9f), P(-12f, -3f), P(-34f, -10f), P(-48f, -46f), P(-40f, -76f), P(-20f, -84f)), "apple", "apple")
        shade(listOf(P(20f, -70f), P(40f, -50f), P(34f, -14f), P(16f, -8f), P(30f, -40f)), "apple")
        light(listOf(P(-30f, -66f), P(-22f, -72f), P(-26f, -52f)), "apple")
        limb(listOf(P(0f, -72f), P(2f, -84f), P(8f, -96f)), listOf(2.6f, 2.4f, 2.2f), "stem", "stem")
        blob(listOf(P(6f, -88f), P(22f, -102f), P(40f, -98f), P(24f, -86f)), "leaf", "leaf", tension = 0.7f); detail(listOf(P(8f, -89f), P(32f, -97f)), "leaf", DW * 0.7f)
    }

    // ------------------------------------------------------------------------------------------- التركيب

    /**
     * صورة الموضوع وحده على ورق فارغ بحجم [w]×[h] (لا خلفية ولا عناصر إضافية). [colors] تبديل ألوان مقصود
     * من المستخدم (مثل fur أسود)، و[flip] يقلب الاتجاه لليسار.
     */
    fun picture(id: Id, w: Int, h: Int, level: Level, e: Expr = Expr.HAPPY, pose: Pose = Pose.STAND, colors: Map<String, Int> = emptyMap(), flip: Boolean = false): Picture {
        val prims = prims(id, e, pose)
        val box = Box.of(prims) ?: return Picture(w, h, null, emptyList())
        val bw = box.r - box.l; val bh = box.b - box.t
        val s = min(w * 0.78f / bw, h * 0.74f / bh)
        val cx = (box.l + box.r) / 2f
        val ground = min(h * 0.9f - max(0f, box.b) * s, h / 2f - (box.t + box.b) / 2f * s)
        val xf = Xf.t(w / 2f, ground) * Xf.s(if (flip) -s else s, s) * Xf.t(-cx, 0f)
        val pal = (PALETTES[id] ?: emptyMap()) + colors
        val colorOf: (String) -> Int = { t -> pal[t] ?: Palette.COMMON[t] ?: error("اللون «$t» غير موجود في لوحة ${id.ar}") }
        val inks = Look.resolve(prims.map { it.map(xf) }, level, colorOf, id.ordinal.toLong() + 7)
        return Picture(w, h, null, inks)
    }

    /** لون أغمق قليلاً (للون الثاني عند تغيير اللون الأساسي). */
    fun darker(c: Int, k: Float = 0.78f): Int {
        val r = (((c shr 16) and 0xFF) * k).toInt(); val g = (((c shr 8) and 0xFF) * k).toInt(); val bl = ((c and 0xFF) * k).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }

    /** الرمز الأساسي لكل موضوع (اللون الذي يغيره «كلب أسود»). */
    fun mainToken(id: Id): String = when (id) {
        Id.TREE -> "leaf"; Id.FLOWER -> "petal"; Id.HOUSE -> "wall"; Id.CAR -> "body"; Id.APPLE -> "apple"; else -> "fur"
    }
}
