package com.mersam.art

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * هندسة مرسام: نقاط ومسارات وعناصر رسم (Prim) بلغة الأشكال الأساسية.
 * كل الرسم في مرسام يمر من هنا: الشخصيات والخلفيات ولوحات القصة. الكود نقي (بلا أندرويد) فيُختبر على JVM.
 */
data class P(val x: Float, val y: Float) {
    operator fun plus(o: P) = P(x + o.x, y + o.y)
    operator fun minus(o: P) = P(x - o.x, y - o.y)
    operator fun times(k: Float) = P(x * k, y * k)
    fun len() = hypot(x, y)
    fun dist(o: P) = hypot(x - o.x, y - o.y)
    fun norm(): P { val l = len(); return if (l < 1e-6f) P(0f, 0f) else P(x / l, y / l) }
    /** عمودي على المتجه (دوران 90°). */
    fun perp() = P(-y, x)
    fun rot(deg: Float): P { val r = deg * DEG; val c = cos(r); val s = sin(r); return P(x * c - y * s, x * s + y * c) }
    fun lerp(o: P, t: Float) = P(x + (o.x - x) * t, y + (o.y - y) * t)
    fun angle() = atan2(y, x) / DEG

    companion object { val ZERO = P(0f, 0f) }
}

const val DEG = (PI / 180.0).toFloat()

/** أوامر المسار: نفس مفردات Canvas وPath2D. */
sealed interface Cmd {
    data class Move(val p: P) : Cmd
    data class Line(val p: P) : Cmd
    data class Quad(val c: P, val p: P) : Cmd
    data class Cubic(val c1: P, val c2: P, val p: P) : Cmd
    data object Close : Cmd
}

/** تحويل أفيني: يُطبَّق على نقاط المسار (إزاحة، تدوير، تحجيم، انعكاس). */
data class Xf(val a: Float = 1f, val b: Float = 0f, val c: Float = 0f, val d: Float = 1f, val tx: Float = 0f, val ty: Float = 0f) {
    fun map(p: P) = P(a * p.x + c * p.y + tx, b * p.x + d * p.y + ty)
    /** this بعد o: النقطة تمر بـ o أولاً. */
    operator fun times(o: Xf) = Xf(
        a * o.a + c * o.b, b * o.a + d * o.b,
        a * o.c + c * o.d, b * o.c + d * o.d,
        a * o.tx + c * o.ty + tx, b * o.tx + d * o.ty + ty
    )
    val scale get() = kotlin.math.sqrt(kotlin.math.abs(a * d - b * c))

    companion object {
        val ID = Xf()
        fun t(x: Float, y: Float) = Xf(tx = x, ty = y)
        fun s(sx: Float, sy: Float = sx) = Xf(a = sx, d = sy)
        fun r(deg: Float): Xf { val r = deg * DEG; val c = cos(r); val s = sin(r); return Xf(c, s, -s, c) }
        /** تحجيم حول نقطة. */
        fun sAt(sx: Float, sy: Float, at: P) = t(at.x, at.y) * s(sx, sy) * t(-at.x, -at.y)
        fun rAt(deg: Float, at: P) = t(at.x, at.y) * r(deg) * t(-at.x, -at.y)
    }
}

/** نوع العنصر: يحدد كيف يُرسم في كل مستوى من مستويات الرسم. */
enum class Kind {
    /** شكل نهائي: تعبئة و/أو خط خارجي. */
    SHAPE,
    /** خط تفصيلي داخلي (حاجب، تجعيدة شعر، طية قماش). */
    DETAIL,
    /** خطوط البناء الأولية: أشكال هندسية، خط الحركة، محاور الوجه. تظهر في السكتش فقط. */
    CONSTRUCTION,
    /** ظل مسطح (مستوى الرسم النهائي فقط). */
    SHADE,
    /** إضاءة (مستوى الرسم النهائي فقط). */
    HIGHLIGHT
}

/**
 * عنصر رسم واحد. الألوان رموز (Token) لا قيم: تُحل من لوحة ألوان الشخصية المقفلة، فلا يتغير لون بين إطارين.
 * [part] اسم الجزء (head, shirt, armL...) لفحص الاستمرارية وللتعديل الانتقائي (مثل تغيير لون القميص فقط).
 */
data class Prim(
    val cmds: List<Cmd>,
    val fill: String? = null,
    val stroke: String? = null,
    val width: Float = 0f,
    val part: String = "",
    val kind: Kind = Kind.SHAPE,
    /** شفافية 0..1 (للظلال والجلد الشفاف). */
    val alpha: Float = 1f
) {
    fun map(x: Xf): Prim = copy(cmds = cmds.map { mapCmd(it, x) }, width = width * x.scale)

    companion object {
        fun mapCmd(c: Cmd, x: Xf): Cmd = when (c) {
            is Cmd.Move -> Cmd.Move(x.map(c.p))
            is Cmd.Line -> Cmd.Line(x.map(c.p))
            is Cmd.Quad -> Cmd.Quad(x.map(c.c), x.map(c.p))
            is Cmd.Cubic -> Cmd.Cubic(x.map(c.c1), x.map(c.c2), x.map(c.p))
            Cmd.Close -> Cmd.Close
        }
    }
}

/** بانٍ للمسارات بلغة الأشكال: دائرة، بيضاوي، مستطيل بزوايا، مثلث، كبسولة (طرف)، منحنيات. */
class Path {
    val cmds = ArrayList<Cmd>()
    fun moveTo(p: P) = apply { cmds += Cmd.Move(p) }
    fun lineTo(p: P) = apply { cmds += Cmd.Line(p) }
    fun quadTo(c: P, p: P) = apply { cmds += Cmd.Quad(c, p) }
    fun cubicTo(c1: P, c2: P, p: P) = apply { cmds += Cmd.Cubic(c1, c2, p) }
    fun close() = apply { cmds += Cmd.Close }
    fun moveTo(x: Float, y: Float) = moveTo(P(x, y))
    fun lineTo(x: Float, y: Float) = lineTo(P(x, y))

    companion object {
        private const val K = 0.5522848f

        /** بيضاوي بأربعة منحنيات بيزييه (الدائرة حالة خاصة)، مع دوران اختياري. */
        fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, rot: Float = 0f): List<Cmd> {
            val x = Xf.t(cx, cy) * Xf.r(rot)
            val ox = rx * K; val oy = ry * K
            return Path().moveTo(x.map(P(rx, 0f)))
                .cubicTo(x.map(P(rx, oy)), x.map(P(ox, ry)), x.map(P(0f, ry)))
                .cubicTo(x.map(P(-ox, ry)), x.map(P(-rx, oy)), x.map(P(-rx, 0f)))
                .cubicTo(x.map(P(-rx, -oy)), x.map(P(-ox, -ry)), x.map(P(0f, -ry)))
                .cubicTo(x.map(P(ox, -ry)), x.map(P(rx, -oy)), x.map(P(rx, 0f)))
                .close().cmds
        }

        fun circle(c: P, r: Float) = ellipse(c.x, c.y, r, r)

        /** مستطيل بزوايا مستديرة، مع دوران حول مركزه (رأس أدومي «مربع مستدير مائل»). */
        fun roundRect(cx: Float, cy: Float, w: Float, h: Float, r: Float, rot: Float = 0f): List<Cmd> {
            val x = Xf.t(cx, cy) * Xf.r(rot)
            val hw = w / 2; val hh = h / 2
            val rr = min(r, min(hw, hh))
            val k = rr * (1 - K)
            fun m(px: Float, py: Float) = x.map(P(px, py))
            return Path().moveTo(m(-hw + rr, -hh))
                .lineTo(m(hw - rr, -hh)).cubicTo(m(hw - k, -hh), m(hw, -hh + k), m(hw, -hh + rr))
                .lineTo(m(hw, hh - rr)).cubicTo(m(hw, hh - k), m(hw - k, hh), m(hw - rr, hh))
                .lineTo(m(-hw + rr, hh)).cubicTo(m(-hw + k, hh), m(-hw, hh - k), m(-hw, hh - rr))
                .lineTo(m(-hw, -hh + rr)).cubicTo(m(-hw, -hh + k), m(-hw + k, -hh), m(-hw + rr, -hh))
                .close().cmds
        }

        fun polygon(pts: List<P>, closed: Boolean = true): List<Cmd> {
            if (pts.isEmpty()) return emptyList()
            val p = Path().moveTo(pts[0])
            for (i in 1 until pts.size) p.lineTo(pts[i])
            if (closed) p.close()
            return p.cmds
        }

        /** خط ناعم يمر بالنقاط (Catmull-Rom محوّل إلى بيزييه). */
        fun smooth(pts: List<P>, closed: Boolean = false, tension: Float = 1f): List<Cmd> {
            if (pts.size < 2) return emptyList()
            if (pts.size == 2) return Path().moveTo(pts[0]).lineTo(pts[1]).cmds
            val n = pts.size
            fun at(i: Int): P = if (closed) pts[((i % n) + n) % n] else pts[i.coerceIn(0, n - 1)]
            val p = Path().moveTo(pts[0])
            val segs = if (closed) n else n - 1
            for (i in 0 until segs) {
                val p0 = at(i - 1); val p1 = at(i); val p2 = at(i + 1); val p3 = at(i + 2)
                val c1 = p1 + (p2 - p0) * (tension / 6f)
                val c2 = p2 - (p3 - p1) * (tension / 6f)
                p.cubicTo(c1, c2, p2)
            }
            if (closed) p.close()
            return p.cmds
        }

        /**
         * كبسولة متدرجة بين نقطتين: شكل الذراع أو الساق أو الإصبع. [ra] نصف العرض عند a و[rb] عند b،
         * بطرفين نصف دائريين.
         */
        fun capsule(a: P, b: P, ra: Float, rb: Float): List<Cmd> {
            val d = (b - a).norm().let { if (it.len() < 1e-6f) P(0f, 1f) else it }
            val n = d.perp()
            val p = Path()
            p.moveTo(a + n * ra).lineTo(b + n * rb)
            // نصف دائرة حول b
            arcPts(b, rb, n, d).forEach { p.lineTo(it) }
            p.lineTo(a - n * ra)
            arcPts(a, ra, n * -1f, d * -1f).forEach { p.lineTo(it) }
            return p.close().cmds
        }

        /** نقاط نصف دائرة من الاتجاه from إلى -from مروراً بـ via. */
        private fun arcPts(c: P, r: Float, from: P, via: P, steps: Int = 8): List<P> {
            val out = ArrayList<P>(steps)
            for (i in 1..steps) {
                val t = i / steps.toFloat() * PI.toFloat()
                val v = from * cos(t) + via * sin(t)
                out += c + v * r
            }
            return out
        }

        /** قوس دائري (للحواجب والعيون المغمضة والابتسامة). الزوايا بالدرجات، 0 = يمين، باتجاه عقارب الساعة على الشاشة. */
        fun arc(c: P, rx: Float, ry: Float, fromDeg: Float, toDeg: Float, steps: Int = 10): List<P> {
            val out = ArrayList<P>(steps + 1)
            for (i in 0..steps) {
                val a = (fromDeg + (toDeg - fromDeg) * i / steps) * DEG
                out += P(c.x + rx * cos(a), c.y + ry * sin(a))
            }
            return out
        }
    }
}

/** حدود تقريبية لمجموعة عناصر (لقص طبقة الشخصية وحساب مكان الشخصيات). */
data class Box(val l: Float, val t: Float, val r: Float, val b: Float) {
    val w get() = r - l
    val h get() = b - t
    val cx get() = (l + r) / 2
    val cy get() = (t + b) / 2
    fun union(o: Box) = Box(min(l, o.l), min(t, o.t), max(r, o.r), max(b, o.b))
    fun inflate(d: Float) = Box(l - d, t - d, r + d, b + d)

    companion object {
        fun of(prims: List<Prim>): Box? {
            var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
            var any = false
            for (pr in prims) for (c in pr.cmds) {
                val pts = when (c) {
                    is Cmd.Move -> listOf(c.p); is Cmd.Line -> listOf(c.p)
                    is Cmd.Quad -> listOf(c.c, c.p); is Cmd.Cubic -> listOf(c.c1, c.c2, c.p); Cmd.Close -> emptyList()
                }
                val pad = pr.width / 2
                for (p in pts) { any = true; l = min(l, p.x - pad); t = min(t, p.y - pad); r = max(r, p.x + pad); b = max(b, p.y + pad) }
            }
            return if (any) Box(l, t, r, b) else null
        }
    }
}

/** مولّد عشوائي ثابت البذرة: نفس البذرة = نفس الرسم في كل إطار (ثبات تجاعيد الشعر وخطوط السكتش). */
class Rng(seed: Long) {
    private var s = seed xor 0x5DEECE66DL
    fun next(): Float { s = (s * 0x5DEECE66DL + 0xBL) and ((1L shl 48) - 1); return (s ushr 24).toFloat() / (1L shl 24).toFloat() }
    fun range(a: Float, b: Float) = a + (b - a) * next()
}

/** تنعيم الحركة (Slow in / Slow out) ومنحنيات التوقيت. */
object Ease {
    fun linear(t: Float) = t
    fun inOut(t: Float) = t * t * (3 - 2 * t)
    fun out(t: Float) = 1 - (1 - t) * (1 - t)
    fun inn(t: Float) = t * t
    /** تجاوز ثم استقرار (Follow through). */
    fun overshoot(t: Float): Float { val s = 1.7f; val u = t - 1; return u * u * ((s + 1) * u + s) + 1 }
    fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
}
