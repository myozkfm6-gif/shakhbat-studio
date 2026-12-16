package com.shakhbat.rig

import com.shakhbat.rig.Organic.Pt
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * شخصيات «الشكل الواحد» الأصلية لاستوديو شخبط: الجسم والراس شكل واحد (غيمة، شمس، شبح، قطرة...) والملامح عليه،
 * وأطراف مطاطية رفيعة وأيدي بأصابع منفصلة. مبنية على نفس أسماء العظام والخانات مثل بندق ولوز، فكل حركات
 * المكتبة (مشي، تلويح، قفز، تعابير، رمش) تشتغل عليها بدون تعديل.
 * التصاميم أصلية ومستوحاة من «نوع» الأسلوب (ما منسوخة من شخصيات أحد).
 */
data class Mascot(
    val id: String,
    val nameAr: String,
    val personalityAr: String,
    /** blob, cloud, sun, star, ghost, drop, heart, box, capsule, fuzzy, lemon, pear, egg, tooth */
    val shape: String,
    val w: Float, val h: Float,
    val color: Int,
    val limbColor: Int = 0xFF1B1B1F.toInt(),
    /** line: أطراف رفيعة سوداء (خرطوم مطاطي). tube: أطراف بلون الجسم بحد أسود. */
    val limbs: String = "line",
    val legLen: Float = 46f, val armLen: Float = 40f, val limbR: Float = 4.2f, val handR: Float = 11f,
    val handColor: Int = 0xFFFFFFFF.toInt(),
    val shoe: Int = 0xFF1B1B1F.toInt(),
    /** big: عيون بيضاء وبؤبؤ. dot: نقاط سود بلمعة. */
    val eyes: String = "big",
    val eyeR: Float = 13f, val eyeGap: Float = 0.36f, val eyeY: Float = 0.18f,
    val extras: Set<String> = emptySet(),
    val extraColor: Int = 0xFFE8504A.toInt(),
    val outline: Int = 0xFF1B1B1F.toInt(),
    val lineW: Float = 4.2f,
) {
    val height get() = legLen + 2 * h
}

object MascotBuilder {
    private const val BLACK = 0xFF1B1B1F.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val CHEEK = 0x66FF6F7D

    /** حدّ الشكل (نقاط بالعالم) حول المركز (cx, cy) بنصف عرض [w] ونصف ارتفاع [h]. */
    fun outline(shape: String, cx: Float, cy: Float, w: Float, h: Float, seed: Int = 1): List<Pt> = when (shape) {
        "cloud" -> polar(72) { a -> val k = 1f + 0.10f * abs(sin(a * 4.5f)); Pt(cx + cos(a) * w * k * 0.92f, cy + sin(a) * h * k * 0.92f) }
        "fuzzy" -> polar(110) { a -> val k = 1f + 0.06f * (if ((a * 30).toInt() % 2 == 0) 1f else -0.4f); Pt(cx + cos(a) * w * k, cy + sin(a) * h * k) }
        "sun" -> polar(48) { a -> val k = if ((a / (2 * Math.PI.toFloat()) * 24).toInt() % 2 == 0) 1f else 0.78f; Pt(cx + cos(a) * w * k, cy + sin(a) * h * k) }
        "star" -> polar(10) { a0 -> val a = a0 + (Math.PI / 2).toFloat(); val i = (a0 / (2 * Math.PI.toFloat()) * 10).toInt(); val k = if (i % 2 == 0) 1f else 0.5f; Pt(cx + cos(a) * w * k, cy + sin(a) * h * k) }
        "ghost" -> {
            val top = polar(14, 0f, Math.PI.toFloat()) { a -> Pt(cx + cos(a) * w, cy + h * 0.15f + sin(a) * h * 0.85f) }
            val waves = (0..6).map { i -> val x = cx - w + 2 * w * i / 6f; Pt(x, cy - h + (if (i % 2 == 0) 0f else h * 0.14f)) }
            top + Pt(cx - w, cy - h * 0.6f) + waves + Pt(cx + w, cy - h * 0.6f)
        }
        "drop" -> polar(28) { a -> val up = sin(a); val k = if (up > 0) 1f - 0.55f * up * up else 1f; Pt(cx + cos(a) * w * k, cy + sin(a) * h * (if (up > 0) 1.15f else 1f)) }
        "heart" -> polar(40) { a0 -> val t = a0; val x = 16 * sin(t).let { it * it * it }; val y = 13 * cos(t) - 5 * cos(2 * t) - 2 * cos(3 * t) - cos(4 * t); Pt(cx + x / 16f * w, cy + y / 15f * h) }
        "box" -> roundRect(cx, cy, w, h, 0.32f)
        "capsule" -> roundRect(cx, cy, w, h, 0.95f)
        "tooth" -> roundRect(cx, cy, w, h, 0.45f)
        "lemon" -> polar(32) { a -> val tip = (1f + 0.12f * cos(2 * (a - Math.PI.toFloat() / 2)).let { it * it * it }); Pt(cx + cos(a) * w, cy + sin(a) * h * tip) }
        "pear" -> polar(30) { a -> val up = sin(a); Pt(cx + cos(a) * w * (if (up > 0) 1f - 0.32f * up else 1f), cy + sin(a) * h) }
        "egg" -> polar(30) { a -> val up = sin(a); Pt(cx + cos(a) * w * (if (up > 0) 1f - 0.18f * up else 1f), cy + sin(a) * h) }
        else -> Organic.bean(cx, cy, w, h, bulge = 0.12f, seed = seed, n = 18)
    }

    private fun polar(n: Int, from: Float = 0f, to: Float = (2 * Math.PI).toFloat(), f: (Float) -> Pt): List<Pt> {
        val closed = to - from >= 6.28f
        return List(if (closed) n else n + 1) { i -> f(from + (to - from) * i / n) }
    }

    private fun roundRect(cx: Float, cy: Float, w: Float, h: Float, r: Float): List<Pt> {
        val rr = minOf(w, h) * r
        val out = ArrayList<Pt>()
        for ((qx, qy, a0) in listOf(Triple(1f, 1f, 0f), Triple(-1f, 1f, 90f), Triple(-1f, -1f, 180f), Triple(1f, -1f, 270f))) {
            val ox = cx + qx * (w - rr); val oy = cy + qy * (h - rr)
            for (k in 0..3) { val a = (a0 + k * 30f) * DEG; out += Pt(ox + cos(a) * rr, oy + sin(a) * rr) }
        }
        return out
    }

    /**
     * يد كرتونية احترافية بفضاء عظمة اليد (المحور x باتجاه الساعد): كف وأربع أصابع منفصلة وإبهام.
     * الحد يُحسب كاتحاد كبسولات (مو كتل مدورة)، فتبين الفتحات بين الأصابع.
     */
    fun hand(r: Float, pose: String, thumbUp: Boolean): List<PathCmd> {
        val palm = Pt(r * 0.75f, 0f)
        data class F(val ang: Float, val len: Float, val rad: Float)
        val th = if (thumbUp) 1f else -1f
        val fingers = when (pose) {
            "fist" -> listOf(F(-42f, 0.95f, 0.27f), F(-14f, 1.02f, 0.28f), F(14f, 1.02f, 0.28f), F(42f, 0.95f, 0.27f), F(62f * th, 0.95f, 0.3f))
            "point" -> listOf(F(-6f, 1.75f, 0.24f), F(-34f, 0.92f, 0.27f), F(24f, 0.95f, 0.27f), F(48f, 0.88f, 0.26f), F(74f * th, 1.0f, 0.26f))
            else -> listOf(F(-36f, 1.45f, 0.23f), F(-12f, 1.7f, 0.24f), F(12f, 1.62f, 0.24f), F(35f, 1.3f, 0.22f), F(82f * th, 1.05f, 0.25f))
        }
        val segs = fingers.map { f ->
            val base = Pt(palm.x + cos(f.ang * DEG) * r * 0.25f, palm.y + sin(f.ang * DEG) * r * 0.25f)
            Triple(base, Pt(palm.x + cos(f.ang * DEG) * r * f.len, palm.y + sin(f.ang * DEG) * r * f.len), f.rad * r)
        }
        fun inside(x: Float, y: Float): Boolean {
            val dx = (x - palm.x) / (r * 0.82f); val dy = (y - palm.y) / (r * 0.74f)
            if (dx * dx + dy * dy <= 1f) return true
            for ((a, b, rad) in segs) if (segDist(x, y, a, b) <= rad) return true
            return false
        }
        val n = 120; val maxR = r * 2.4f; val step = r * 0.02f
        val pts = List(n) { i ->
            val a = 2 * Math.PI.toFloat() * i / n
            var t = maxR
            while (t > 0f && !inside(palm.x + cos(a) * t, palm.y + sin(a) * t)) t -= step
            Pt(palm.x + cos(a) * t, palm.y + sin(a) * t)
        }
        return Organic.closedSmooth(pts, 0.55f)
    }

    private fun segDist(x: Float, y: Float, a: Pt, b: Pt): Float {
        val vx = b.x - a.x; val vy = b.y - a.y
        val t = (((x - a.x) * vx + (y - a.y) * vy) / (vx * vx + vy * vy)).coerceIn(0f, 1f)
        return hypot(x - (a.x + vx * t), y - (a.y + vy * t))
    }

    /**
     * [turn]: 0 = أمامي، 1 = ثلاثة أرباع (الوجه يتجه لجهة +x، والعين البعيدة تصغر وتقرب، والأنف يطلع لجهة الحركة).
     * الاتجاه الفعلي (يمين/يسار) يجي من قلب الجذر بالمشهد، فنفس البناء يخدم الجهتين.
     */
    fun build(m: Mascot, turn: Float = 0f): SkeletonData {
        val tq = turn.coerceIn(0f, 1f); val fd = tq * m.w * 0.30f
        val bones = mutableListOf<BoneData>()
        fun bone(n: String, p: String?, x: Float, y: Float, rot: Float, len: Float, label: String, lim: JointLimit? = null) { bones += BoneData(n, p, x, y, rot, length = len, label = label, limit = lim) }
        val cy = m.legLen + m.h * 0.92f
        bone("root", null, 0f, 0f, 0f, 0f, "الجذر")
        bone("hips", "root", 0f, m.legLen, 0f, 0f, "الحوض")
        bone("body", "hips", 0f, 0f, 90f, m.h * 2f, "الجسم", JointLimit(-35f, 35f))
        bone("head", "body", cy - m.legLen, 0f, 0f, m.h, "الوجه والجسم", JointLimit(-30f, 30f))
        bone("face", "head", 0f, 0f, -90f, 0f, "الوجه")
        val ex = m.w * m.eyeGap; val ey = m.h * m.eyeY
        val exL = -ex * (1f - 0.5f * tq) + fd; val exR = ex * (1f - 0.12f * tq) + fd
        bone("eyeL", "face", exL, ey, 0f, 0f, "العين اليسرى")
        bone("eyeR", "face", exR, ey, 0f, 0f, "العين اليمنى")
        bone("pupilL", "eyeL", 0f, 0f, 0f, 0f, "بؤبؤ يسار")
        bone("pupilR", "eyeR", 0f, 0f, 0f, 0f, "بؤبؤ يمين")
        bone("browL", "face", exL, ey + m.eyeR * 1.55f, 0f, 0f, "الحاجب الأيسر", JointLimit(-35f, 35f))
        bone("browR", "face", exR, ey + m.eyeR * 1.55f, 0f, 0f, "الحاجب الأيمن", JointLimit(-35f, 35f))
        bone("nose", "face", fd * 1.25f, ey - m.eyeR * 0.9f, 0f, 0f, "الأنف")
        bone("jaw", "face", fd * 1.1f, ey - m.eyeR * 1.9f, 0f, 0f, "الفك")
        bone("mouth", "jaw", 0f, 0f, 0f, 0f, "الفم")
        bone("hair", "head", m.h * 0.95f, 0f, 0f, m.h * 0.4f, "زينة الراس", JointLimit(-40f, 40f))
        val shoulderY = cy - m.h * 0.12f
        for ((side, sg) in listOf("L" to -1f, "R" to 1f)) {
            val edge = edgeX(m, shoulderY - cy) * sg
            // ذراع متدلية للخارج قليلاً (زاوية العالم -90 = للأسفل)
            val armWorld = -90f - 22f * sg
            bone("upperArm$side", "body", shoulderY - m.legLen, -edge, armWorld - 90f, m.armLen * 0.52f, if (side == "L") "العضد الأيسر" else "العضد الأيمن")
            bone("foreArm$side", "upperArm$side", m.armLen * 0.52f, 0f, -8f * sg, m.armLen * 0.48f, if (side == "L") "الساعد الأيسر" else "الساعد الأيمن", JointLimit(-150f, 150f))
            bone("hand$side", "foreArm$side", m.armLen * 0.48f, 0f, 0f, m.handR * 2f, if (side == "L") "اليد اليسرى" else "اليد اليمنى", JointLimit(-70f, 70f))
            // ثلاثة أرباع (الوجه لجهة +x): الجهة البعيدة عن الكاميرا هي اليمنى +x، فالرجل اليمنى تقرب للنص، والرجلين تميل شوية لجهة الحركة
            val hx = m.w * 0.36f * sg * (if (side == "R") 1f - 0.4f * tq else 1f) + fd * 0.25f
            bone("thigh$side", "hips", hx, 2f, -90f, m.legLen * 0.52f, if (side == "L") "الفخذ الأيسر" else "الفخذ الأيمن")
            bone("shin$side", "thigh$side", m.legLen * 0.52f, 0f, 0f, m.legLen * 0.48f, if (side == "L") "الساق اليسرى" else "الساق اليمنى")
            bone("foot$side", "shin$side", m.legLen * 0.48f, 0f, 90f, m.handR * 1.8f, if (side == "L") "القدم اليسرى" else "القدم اليمنى", JointLimit(60f, 120f))
            bone("footTarget$side", "root", hx, m.legLen + 2f - m.legLen, 0f, 0f, if (side == "L") "هدف القدم اليسرى" else "هدف القدم اليمنى")
        }
        bone("shadow", "root", 0f, 0f, 0f, 0f, "ظل الأرض")
        val ik = listOf(IkData("legL", listOf("thighL", "shinL"), "footTargetL", bendPositive = false, order = 0), IkData("legR", listOf("thighR", "shinR"), "footTargetR", bendPositive = true, order = 1))
        val proto = SkeletonData(m.id, bones, emptyList(), emptyList(), ik)
        val setup = Skeleton(proto).apply { updateWorld() }
        val idx = proto.boneIndex
        fun inv(b: String) = setup.bone(b).world.inverse()
        fun local(b: String, cmds: List<PathCmd>): List<PathCmd> { val q = inv(b); return CharacterBuilder.mapCmds(cmds) { x, y -> q.x(x, y) to q.y(x, y) } }
        fun pts(cmds: List<PathCmd>): List<Pt> = buildList { for (c in cmds) when (c) { is PathCmd.M -> add(Pt(c.x, c.y)); is PathCmd.L -> add(Pt(c.x, c.y)); is PathCmd.C -> { add(Pt(c.x1, c.y1)); add(Pt(c.x2, c.y2)); add(Pt(c.x, c.y)) }; PathCmd.Z -> {} } }
        fun weighted(cmds: List<PathCmd>, f: (Float, Float) -> List<Pair<String, Float>>) = pts(cmds).map { p ->
            val ws = f(p.x, p.y).filter { it.second > 1e-3f }; val s = ws.sumOf { it.second.toDouble() }.toFloat()
            ws.map { (b, w) -> val q = inv(b); Influence(idx.getValue(b), q.x(p.x, p.y), q.y(p.x, p.y), w / s) }
        }

        val slots = mutableListOf<SlotData>(); val atts = linkedMapOf<String, MutableMap<String, Attachment>>()
        fun put(slot: String, bone: String, a: Attachment, default: Boolean = true) {
            if (slots.none { it.name == slot }) slots += SlotData(slot, bone, -1, if (default) a.name else null)
            else if (default) { val i = slots.indexOfFirst { it.name == slot }; slots[i] = slots[i].copy(attachment = a.name) }
            atts.getOrPut(slot) { linkedMapOf() }[a.name] = a
        }
        fun vec(name: String, cmds: List<PathCmd>, fill: Int?, stroke: Int? = m.outline, w: Float = m.lineW, weights: List<List<Influence>>? = null) = Attachment.Vector(name, cmds, fill, stroke, w, weights)

        put("shadow", "shadow", vec("shadow", Organic.closedSmooth(Organic.ellipse(0f, 0f, m.w * 1.05f, 7f)), 0x33000000, null))

        // ---------- الأطراف (الساقين والذراعين) كأنابيب رفيعة موزونة على عظمتين
        val limbFill = if (m.limbs == "line") m.limbColor else m.color
        val limbR = if (m.limbs == "line") m.limbR else m.limbR * 1.9f
        for (side in listOf("L", "R")) {
            val th = setup.bone("thigh$side"); val sh = setup.bone("shin$side"); val ft = setup.bone("foot$side")
            val (lp, ls) = Organic.tube(listOf(Pt(th.world.tx, th.world.ty + 6f), Pt(sh.world.tx, sh.world.ty), Pt(ft.world.tx, ft.world.ty)), listOf(limbR, limbR, limbR * 0.95f))
            val leg = Organic.polyline(lp, true)
            put("leg$side", "thigh$side", vec("leg", leg, limbFill, if (m.limbs == "line") null else m.outline, weights = weighted(leg) { x, y ->
                val s = ls[lp.indexOfFirst { it.x == x && it.y == y }.coerceAtLeast(0)]
                val k = Organic.smoothstep(m.legLen * 0.45f, m.legLen * 0.6f, s); listOf("thigh$side" to 1 - k, "shin$side" to k)
            }))
            val sgn = if (side == "L") -1f else 1f
            val shoe = Organic.closedSmooth(Organic.bean(ft.world.tx + sgn * m.handR * 0.45f, ft.world.ty - m.handR * 0.15f, m.handR * 1.05f, m.handR * 0.62f, bulge = 0.35f, seed = 3))
            put("foot$side", "foot$side", vec("foot", local("foot$side", shoe), m.shoe))
            val ua = setup.bone("upperArm$side"); val fa = setup.bone("foreArm$side"); val hd = setup.bone("hand$side")
            val (ap, as_) = Organic.tube(listOf(Pt(ua.world.tx - sgn * 4f, ua.world.ty), Pt(fa.world.tx, fa.world.ty), Pt(hd.world.tx, hd.world.ty)), listOf(limbR, limbR, limbR * 0.95f))
            val arm = Organic.polyline(ap, true)
            put("arm$side", "upperArm$side", vec("arm", arm, limbFill, if (m.limbs == "line") null else m.outline, weights = weighted(arm) { x, y ->
                val s = as_[ap.indexOfFirst { it.x == x && it.y == y }.coerceAtLeast(0)]
                val k = Organic.smoothstep(m.armLen * 0.44f, m.armLen * 0.6f, s); listOf("upperArm$side" to 1 - k, "foreArm$side" to k)
            }))
            // الإبهام لفوق دائماً بالنسبة للمشاهد (اليسرى واليمنى معكوستين)
            val up = side == "R"
            put("hand$side", "hand$side", vec("open", hand(m.handR, "open", up), m.handColor, w = m.lineW * 0.85f))
            put("hand$side", "hand$side", vec("fist", hand(m.handR, "fist", up), m.handColor, w = m.lineW * 0.85f), default = false)
            put("hand$side", "hand$side", vec("point", hand(m.handR, "point", up), m.handColor, w = m.lineW * 0.85f), default = false)
        }

        // ---------- الجسم (شكل واحد) موزون بين الحوض والجسم حتى ينضغط ويتمدد بمطاطية
        val bodyPts = outline(m.shape, 0f, cy, m.w, m.h, seed = m.id.length)
        val bodyCmds = if (m.shape in setOf("star", "sun", "ghost")) Organic.closedSmooth(bodyPts, if (m.shape == "ghost") 0.8f else 0.35f) else Organic.closedSmooth(bodyPts)
        val wf = { _: Float, y: Float -> val k = Organic.smoothstep(m.legLen, cy + m.h * 0.6f, y); listOf("hips" to 1 - k, "body" to k) }
        put("torso", "hips", vec("body", bodyCmds, m.color, weights = weighted(bodyCmds, wf)))
        // ظل هلال على الجهة البعيدة عن الضوء (الضوء من أعلى اليسار)
        val shade = shadeCrescent(m, cy)
        put("torsoShade", "hips", vec("shade", shade, Organic.shade(m.color, 0.86f), null, weights = weighted(shade, wf)))
        if (m.shape == "sun") {
            val disc = Organic.closedSmooth(Organic.ellipse(0f, cy, m.w * 0.66f, m.h * 0.66f, 20))
            put("accent", "hips", vec("disc", disc, Organic.shade(m.color, 1.08f).let { brighten(m.color) }, weights = weighted(disc, wf)))
        }

        // ---------- زينة
        val head = setup.bone("hair").world
        val top = cy + m.h
        val extra = ArrayList<Pair<List<PathCmd>, Int>>()
        if ("sprout" in m.extras) extra += Organic.closedSmooth(listOf(Pt(-3f, top - 4f), Pt(-2f, top + 18f), Pt(-24f, top + 30f), Pt(-30f, top + 20f), Pt(-8f, top + 16f), Pt(3f, top + 18f), Pt(24f, top + 34f), Pt(30f, top + 24f), Pt(6f, top + 14f), Pt(4f, top - 4f)), 0.7f) to 0xFF4CAF50.toInt()
        if ("antenna" in m.extras) extra += Organic.closedSmooth(listOf(Pt(-6f, top - 6f), Pt(-4f, top + 12f), Pt(0f, top + 16f), Pt(4f, top + 12f), Pt(6f, top - 6f)), 0.8f) to m.color
        if ("horns" in m.extras) for (s in listOf(-1f, 1f)) extra += Organic.closedSmooth(listOf(Pt(s * m.w * 0.42f, top - 10f), Pt(s * m.w * 0.62f, top + 22f), Pt(s * m.w * 0.72f, top + 26f), Pt(s * m.w * 0.66f, top - 2f)), 0.6f) to m.extraColor
        if ("beanie" in m.extras) {
            extra += Organic.closedSmooth(listOf(Pt(-m.w * 0.62f, top - 14f), Pt(-m.w * 0.55f, top + 26f), Pt(0f, top + 40f), Pt(m.w * 0.55f, top + 26f), Pt(m.w * 0.62f, top - 14f)), 0.8f) to m.extraColor
            extra += Organic.closedSmooth(Organic.ellipse(0f, top + 44f, 11f, 11f, 10)) to 0xFFE8504A.toInt()
            extra += Organic.closedSmooth(listOf(Pt(-m.w * 0.66f, top - 20f), Pt(m.w * 0.66f, top - 20f), Pt(m.w * 0.68f, top - 6f), Pt(-m.w * 0.68f, top - 6f)), 0.3f) to Organic.shade(m.extraColor, 0.85f)
        }
        if ("bolt" in m.extras) extra += Organic.polyline(listOf(Pt(6f, top + 52f), Pt(-12f, top + 22f), Pt(0f, top + 22f), Pt(-8f, top + 2f), Pt(14f, top + 34f), Pt(2f, top + 34f)), true) to 0xFFFFC928.toInt()
        if ("crown" in m.extras) extra += Organic.polyline(listOf(Pt(-24f, top - 4f), Pt(-26f, top + 22f), Pt(-12f, top + 10f), Pt(0f, top + 28f), Pt(12f, top + 10f), Pt(26f, top + 22f), Pt(24f, top - 4f)), true) to 0xFFFFC928.toInt()
        if ("curl" in m.extras) extra += Organic.closedSmooth(listOf(Pt(-6f, top - 6f), Pt(-14f, top + 18f), Pt(4f, top + 30f), Pt(18f, top + 18f), Pt(8f, top + 12f), Pt(2f, top + 20f), Pt(-4f, top + 14f), Pt(6f, top - 6f)), 0.8f) to Organic.shade(m.color, 0.8f)
        if ("broccoli" in m.extras) extra += Organic.closedSmooth(outline("cloud", 0f, top + m.h * 0.12f, m.w * 1.25f, m.h * 0.62f), 1f) to m.extraColor
        if ("craters" in m.extras) {
            val cr = Organic.shade(m.color, 0.88f)
            val cc = listOf(Triple(-0.45f, 0.45f, 0.16f), Triple(0.5f, 0.35f, 0.11f), Triple(0.35f, -0.55f, 0.13f), Triple(-0.55f, -0.35f, 0.09f))
                .flatMap { (dx, dy, r) -> Organic.closedSmooth(Organic.ellipse(dx * m.w, cy + dy * m.h, r * m.w, r * m.h * 0.85f, 10)) }
            put("accent", "hips", vec("craters", cc, cr, null, weights = weighted(cc, wf)))
        }
        if (extra.isNotEmpty()) {
            val all = extra.flatMap { it.first }
            // كل زينة شكل منفصل؛ نخليهن بخانة وحدة إذا نفس اللون، وإلا خانات متتالية
            extra.forEachIndexed { i, (c, col) -> put("hair${if (i == 0) "" else i}", "hair", vec("extra", local("hair", c), col)) }
            check(all.isNotEmpty() && head.tx.isFinite())
        }

        // ---------- الملامح
        val faceSlots = mutableListOf<String>()
        val r = m.eyeR
        for (side in listOf("L", "R")) {
            if ("oneEye" in m.extras && side == "R") continue
            val ox = if ("oneEye" in m.extras) ex else 0f // عين وحدة بالنص
            // العين البعيدة (جهة الالتفات +x) تنضغط وتقرب لحافة الشكل، والقريبة تبقى كاملة
            val far = if (side == "R" && "oneEye" !in m.extras) 1f - 0.28f * tq else 1f
            val rx = (if ("oneEye" in m.extras) r * 1.5f else r * 0.86f) * far; val ry = if ("oneEye" in m.extras) r * 1.5f else r
            val big = m.eyes == "big"
            val fillE = if (big) WHITE else BLACK
            put("eye$side", "eye$side", vec("open", Organic.closedSmooth(Organic.ellipse(ox, 0f, rx * (if (big) 1f else 0.55f), ry * (if (big) 1f else 0.62f), 12)), fillE, if (big) m.outline else null, m.lineW * 0.9f))
            put("eye$side", "eye$side", vec("half", Organic.closedSmooth(listOf(Pt(ox - rx, 0f), Pt(ox, ry * .3f), Pt(ox + rx, 0f), Pt(ox + rx * .7f, -ry * .7f), Pt(ox, -ry * .9f), Pt(ox - rx * .7f, -ry * .7f))), fillE, if (big) m.outline else null, m.lineW * 0.9f), default = false)
            put("eye$side", "eye$side", vec("closed", Organic.openSmooth(listOf(Pt(ox - rx * 0.8f, -ry * .05f), Pt(ox, -ry * .35f), Pt(ox + rx * 0.8f, -ry * .05f))), null, m.outline, m.lineW * 1.05f), default = false)
            put("eye$side", "eye$side", vec("happy", Organic.openSmooth(listOf(Pt(ox - rx * 0.8f, -ry * .2f), Pt(ox, ry * .35f), Pt(ox + rx * 0.8f, -ry * .2f))), null, m.outline, m.lineW * 1.05f), default = false)
            put("eye$side", "eye$side", vec("wide", Organic.closedSmooth(Organic.ellipse(ox, 0f, rx * 1.15f, ry * 1.2f, 12)), WHITE, m.outline, m.lineW * 0.9f), default = false)
            val s = if (side == "L") 1f else -1f
            put("eye$side", "eye$side", vec("angry", Organic.closedSmooth(listOf(Pt(ox - rx, ry * (0.1f + 0.5f * (-s).coerceAtLeast(0f))), Pt(ox + rx, ry * (0.1f + 0.5f * s.coerceAtLeast(0f))), Pt(ox + rx * .8f, -ry * .7f), Pt(ox, -ry), Pt(ox - rx * .8f, -ry * .7f))), fillE, if (big) m.outline else null, m.lineW * 0.9f), default = false)
            val pr = if (big) rx * 0.5f else rx * 0.16f
            if (big) put("pupil$side", "pupil$side", vec("pupil", Organic.closedSmooth(Organic.ellipse(ox + rx * 0.08f, -ry * 0.1f, pr, pr * 1.2f, 10)), BLACK, null))
            put("glint$side", "pupil$side", vec("glint", Organic.closedSmooth(Organic.ellipse(ox - pr * 0.3f + (if (big) 0f else rx * 0.12f), ry * (if (big) 0.12f else 0.2f), max(pr * 0.34f, 2.2f), max(pr * 0.34f, 2.2f), 8)), WHITE, null))
            val bw = rx * 0.95f
            put("brow$side", "brow$side", vec("brow", Organic.closedSmooth(listOf(Pt(ox - bw, -2f), Pt(ox, 3.5f), Pt(ox + bw, -1f), Pt(ox + bw * .9f, -4f), Pt(ox, -0.5f), Pt(ox - bw * .95f, -5f)), 0.8f), m.outline, null))
            faceSlots += listOf("eye$side", "pupil$side", "glint$side", "brow$side")
        }
        if ("cheeks" in m.extras) {
            put("nose", "nose", vec("cheeks", Organic.closedSmooth(Organic.ellipse(-ex * 1.45f, -r * 0.3f, r * 0.75f, r * 0.45f, 10)) + Organic.closedSmooth(Organic.ellipse(ex * 1.45f, -r * 0.3f, r * 0.75f, r * 0.45f, 10)), CHEEK, null))
            faceSlots += "nose"
        }
        if ("mustache" in m.extras) {
            put("jawAcc", "jaw", vec("mustache", Organic.closedSmooth(listOf(Pt(-r * 2.2f, 6f), Pt(-r * 1.2f, 14f), Pt(0f, 8f), Pt(r * 1.2f, 14f), Pt(r * 2.2f, 6f), Pt(r * 1.4f, 2f), Pt(0f, 4f), Pt(-r * 1.4f, 2f)), 0.9f), Organic.shade(m.extraColor, 0.7f)))
            faceSlots += "jawAcc"
        }
        val mw = m.w * 0.3f
        val inside = 0xFF5E1F2B.toInt(); val tongue = 0xFFFF7A8A.toInt()
        for (mm in MOUTHS) {
            var fill: Int? = inside
            val cmds: List<PathCmd> = when (mm) {
                "rest" -> { fill = null; Organic.openSmooth(listOf(Pt(-mw * .45f, 2f), Pt(0f, -2.5f), Pt(mw * .45f, 2f))) }
                "smile" -> { fill = null; Organic.openSmooth(listOf(Pt(-mw * .8f, 5f), Pt(-mw * .3f, -5f), Pt(mw * .3f, -5f), Pt(mw * .8f, 5f))) }
                "sad" -> { fill = null; Organic.openSmooth(listOf(Pt(-mw * .65f, -5f), Pt(0f, 3f), Pt(mw * .65f, -5f))) }
                "M" -> { fill = null; Organic.openSmooth(listOf(Pt(-mw * .4f, 0f), Pt(0f, -1f), Pt(mw * .4f, 0f))) }
                "angry" -> { fill = null; Organic.polyline(listOf(Pt(-mw * .55f, -2f), Pt(-mw * .25f, 2f), Pt(0f, -2f), Pt(mw * .25f, 2f), Pt(mw * .55f, -2f)), false) }
                "A" -> Organic.closedSmooth(Organic.bean(0f, -6f, mw * .5f, 11f, bulge = 0.5f, seed = 7, n = 10))
                "E" -> Organic.closedSmooth(Organic.bean(0f, -3f, mw * .7f, 6f, seed = 8, n = 10))
                "O" -> Organic.closedSmooth(Organic.ellipse(0f, -5f, mw * .32f, 9f, 10))
                "U" -> Organic.closedSmooth(Organic.ellipse(0f, -3f, mw * .2f, 5.5f, 8))
                "F" -> Organic.closedSmooth(listOf(Pt(-mw * .4f, 0f), Pt(0f, 2f), Pt(mw * .4f, 0f), Pt(mw * .25f, -5f), Pt(-mw * .25f, -5f)), 0.6f)
                "L" -> Organic.closedSmooth(Organic.bean(0f, -5f, mw * .45f, 8f, seed = 9, n = 10))
                "laugh" -> Organic.closedSmooth(listOf(Pt(-mw * .9f, 4f), Pt(0f, 6f), Pt(mw * .9f, 4f), Pt(mw * .55f, -15f), Pt(0f, -21f), Pt(-mw * .55f, -15f)))
                else -> Organic.closedSmooth(Organic.ellipse(0f, -8f, mw * .38f, 14f, 10))
            }
            put("mouth", "mouth", vec(mm, cmds, fill), default = mm == "smile")
        }
        // لسان ضمن الضحكة (خانة منفصلة تبين ويا laugh بس)
        faceSlots += "mouth"
        if ("teeth" in m.extras) { put("teeth", "mouth", vec("teeth", Organic.polyline(listOf(Pt(-mw * 0.5f, 4f), Pt(-mw * 0.3f, -4f), Pt(-mw * 0.1f, 4f), Pt(mw * 0.1f, -4f), Pt(mw * 0.3f, 4f), Pt(mw * 0.5f, -4f)), false), null, WHITE, 3f), default = false); faceSlots += "teeth" }
        check(tongue != 0)

        // ترتيب الذراعين يتبع الاتجاه: بالأمامي اليسرى ورا واليمنى كدام؛ بثلاثة أرباع اليمنى (البعيدة) تروح ورا الجسم
        // واليسرى (القريبة من الكاميرا) تصير كدامه، حتى الإيدين تمشي ويا الاتجاه مثل المنظر الجانبي الحقيقي
        val backArm = if (tq > 0.5f) "R" else "L"; val frontArm = if (backArm == "R") "L" else "R"
        val order = mutableListOf("shadow", "legL", "legR", "footL", "footR", "arm$backArm", "hand$backArm")
        order += atts.keys.filter { it.startsWith("hair") && "broccoli" !in m.extras }
        order += listOf("torso", "torsoShade", "accent")
        order += atts.keys.filter { it.startsWith("hair") && "broccoli" in m.extras }
        order += faceSlots
        order += listOf("arm$frontArm", "hand$frontArm")
        val finalSlots = order.distinct().mapNotNull { n -> slots.firstOrNull { it.name == n } }
        val missing = slots.filter { it.name !in order }
        return SkeletonData(
            name = m.nameAr, bones = bones, slots = finalSlots + missing, skins = listOf(Skin("default", atts.mapValues { it.value.toMap() })), ik = ik, fps = 24f,
            meta = mapOf("character" to m.id, "kind" to "mascot", "shape" to m.shape, "license" to "شخصية أصلية لاستوديو شخبط", "style" to "شكل واحد، خط أسود، ألوان مسطحة، أطراف مطاطية"),
        )
    }

    private fun brighten(c: Int): Int {
        fun ch(s: Int) = ((((c ushr s) and 255) + 255) / 2).coerceIn(0, 255) shl s
        return (c and 0xFF000000.toInt()) or ch(16) or ch(8) or ch(0)
    }

    /** نص العرض عند ارتفاع dy عن المركز (للكتفين). */
    private fun edgeX(m: Mascot, dy: Float): Float {
        val k = (1f - (dy / m.h).let { it * it }).coerceAtLeast(0.05f)
        val f = when (m.shape) { "box", "capsule", "tooth" -> 1f; "star" -> 0.5f; "sun" -> 0.82f; "heart" -> 0.85f; else -> sqrt(k) }
        return m.w * f * 0.96f
    }

    private fun shadeCrescent(m: Mascot, cy: Float): List<PathCmd> {
        val base = outline(m.shape, 0f, cy, m.w - m.lineW * 0.6f, m.h - m.lineW * 0.6f, seed = m.id.length)
        // الضوء من أعلى اليسار: الظل هلال على الحافة اليمنى-السفلى، سميك بالنص ويستدق للطرفين
        val sel = base.filter { p -> val a = atan2(p.y - cy, p.x); a < 0.5f && a > -2.5f }.sortedByDescending { atan2(it.y - cy, it.x) }
        if (sel.size < 4) return emptyList()
        val dx = -m.w * 0.2f; val dy = m.h * 0.2f
        val inner = sel.mapIndexed { i, p -> val k = sin(Math.PI.toFloat() * i / (sel.size - 1)); Pt(p.x + dx * k, p.y + dy * k) }.reversed()
        return Organic.closedSmooth(sel + inner, 0.5f)
    }
}

/** الشخصيات الأصلية الجاهزة (20) بأسماء عربية وشخصيات مختلفة. */
object Mascots {
    val ALL = listOf(
        Mascot("ghaym", "غيوم", "غيمة زرقة زعولة دايماً، بس قلبها طيب وتبچي مطر إذا تأثرت.", "cloud", 62f, 52f, 0xFF2F6FD6.toInt(), limbs = "tube", limbR = 5.5f, eyes = "big", eyeY = 0.2f, handColor = 0xFF2F6FD6.toInt(), shoe = 0xFF234F9C.toInt()),
        Mascot("shamsa", "شمسة", "شمس برتقالية مرحة، تضحك على كل شي وتركض بدل ما تمشي.", "sun", 64f, 64f, 0xFFFF9F1C.toInt(), handColor = 0xFFFFC94D.toInt(), limbs = "tube", limbR = 5f, eyeY = 0.18f, extras = setOf("cheeks")),
        Mascot("shabhoon", "شبحون", "شبح أبيض خجول، يحب الليل ويختفي إذا انحرج.", "ghost", 50f, 66f, 0xFFF7F4EE.toInt(), handColor = 0xFFF7F4EE.toInt(), shoe = 0xFFF2C14E.toInt(), eyeY = 0.3f, extras = setOf("cheeks")),
        Mascot("laymoon", "ليمون", "ليمونة صفرة كسولة، تحچي ببطء وتحب الشمس.", "lemon", 56f, 62f, 0xFFF4D12B.toInt(), extras = setOf("antenna")),
        Mascot("qatra", "قطرة", "قطرة ماي فضولية، تسأل عن كلشي وتنزلق من الحماس.", "drop", 46f, 56f, 0xFF4FA3F7.toInt(), eyes = "dot", eyeR = 12f, extras = setOf("cheeks")),
        Mascot("qalboon", "قلبون", "قلب وردي حنون، يحضن الكل ويحب الورد.", "heart", 58f, 56f, 0xFFF59AB8.toInt(), eyes = "dot", eyeR = 11f, eyeY = 0.25f, extras = setOf("cheeks")),
        Mascot("nijma", "نجمة", "نجمة صفرة واثقة من نفسها، تحب التصوير.", "star", 66f, 66f, 0xFFFFC928.toInt(), limbs = "tube", limbR = 5f, handColor = 0xFFFFC928.toInt(), eyeR = 10f, eyeY = 0.05f, extras = setOf("cheeks")),
        Mascot("kubba", "كبة", "مربع أخضر ضخم بعيون كبار، يخاف من الصراصر.", "box", 54f, 50f, 0xFF7BC74D.toInt(), limbs = "tube", limbR = 6f, handColor = 0xFF7BC74D.toInt(), eyeR = 17f, eyeGap = 0.42f),
        Mascot("waheed", "وحيد", "مونستر أحمر بعين وحدة وقرنين، قوي بس قلبه كبير.", "tooth", 54f, 56f, 0xFFE8473C.toInt(), eyeR = 14f, extras = setOf("oneEye", "horns", "teeth"), extraColor = 0xFFF2C14E.toInt()),
        Mascot("burum", "برعم", "حبة فاصوليا زرقة حالمة، طالع منها برعم أخضر.", "egg", 50f, 62f, 0xFF3D8FD4.toInt(), limbs = "tube", limbR = 5.5f, handColor = 0xFF3D8FD4.toInt(), extras = setOf("sprout", "cheeks")),
        Mascot("qunfud", "قنفذ", "كرة سودة منفوشة ساكتة، تحب تلكى الأشياء الضايعة.", "fuzzy", 52f, 60f, 0xFF262338.toInt(), limbColor = 0xFF2F5BD6.toInt(), extras = setOf("beanie", "cheeks"), extraColor = 0xFF3FA66B.toInt()),
        Mascot("barq", "برق", "غيمة بيضة متقلبة المزاج، يطلع فوگها برق من تزعل.", "cloud", 64f, 48f, 0xFFF6F7FB.toInt(), handColor = 0xFFF6F7FB.toInt(), shoe = 0xFFF2C14E.toInt(), extras = setOf("bolt", "cheeks")),
        Mascot("brookly", "بروكلي", "بروكلي بشوارب، يعتبر نفسه نجم سينما.", "capsule", 46f, 50f, 0xFF8BD35B.toInt(), limbs = "tube", limbR = 6f, handColor = 0xFF8BD35B.toInt(), eyeY = 0.12f, extras = setOf("broccoli", "mustache"), extraColor = 0xFF3E8E3A.toInt()),
        Mascot("khoukha", "خوخة", "خوخة وردية رقيقة تحب الرقص.", "pear", 52f, 58f, 0xFFFFB38A.toInt(), eyes = "dot", eyeR = 11f, extras = setOf("curl", "cheeks")),
        Mascot("banafsaj", "بنفسج", "كرة بنفسجية تضحك بصوت عالي وتسوي مقالب.", "blob", 56f, 54f, 0xFF9B6BEA.toInt(), eyeR = 13f, extras = setOf("teeth")),
        Mascot("fasfoor", "فسفور", "كبسولة صفرة نحيفة متحمسة، دايماً مستعجل.", "capsule", 40f, 66f, 0xFFFFD43B.toInt(), eyeR = 12f, extras = setOf("antenna")),
        Mascot("tamata", "طماطة", "طماطة حمرة عصبية، بس تهدى إذا أحد ضحكها.", "blob", 58f, 52f, 0xFFE94B3C.toInt(), limbs = "tube", limbR = 5.5f, handColor = 0xFFE94B3C.toInt(), extras = setOf("sprout")),
        Mascot("noomi", "نومي", "بيضة رصاصية نعسانة دايماً، تغفى بكل مكان.", "egg", 50f, 58f, 0xFFB9BCC7.toInt(), eyes = "dot", eyeR = 11f, extras = setOf("cheeks")),
        Mascot("malik", "مليك", "كرة ذهبية بتاج، يتصرف كأنه ملك الحارة.", "blob", 54f, 56f, 0xFFF2B33D.toInt(), extras = setOf("crown", "cheeks")),
        Mascot("ziryab", "زرياب", "غيمة فيروزية موسيقية، تغني وهي تمشي.", "cloud", 58f, 50f, 0xFF2BB3A6.toInt(), eyes = "dot", eyeR = 12f, extras = setOf("cheeks")),
    )
    /** شخصيات السماء للمشاريع الجاهزة (قمر وغيمة بيضة فرحانة). تتحرك بالعظام مثل الباقي، وعادة تنرسم بلا أطراف. */
    val SKY = listOf(
        Mascot("qamar", "قمور", "قمر فرحان ونشيط، يطلع بالليل يبتسم للكل.", "blob", 60f, 60f, 0xFFF6E7A8.toInt(), eyeR = 12f, extras = setOf("craters", "cheeks")),
        Mascot("ghayma", "غيمة بيضة", "غيمة بيضة فرحانة تمطر مطر الخير.", "cloud", 70f, 50f, 0xFFFDFDFF.toInt(), handColor = 0xFFFDFDFF.toInt(), eyes = "dot", eyeR = 11f, extras = setOf("cheeks")),
    )
    fun byId(id: String) = ALL.firstOrNull { it.id == id } ?: SKY.firstOrNull { it.id == id }
    fun byName(s: String) = (ALL + SKY).firstOrNull { s.contains(it.nameAr) }
}
