package com.mersam.art

import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * خطة رسم بالفرشاة (شخبط): يحوّل رسمة أدومي من أشكال إلى ما يفعله رسام حقيقي على اللوحة:
 *  1) سكتش: خطوط بناء زرقاء خفيفة رفيعة (من مستوى السكتش الأولي).
 *  2) تلوين وحبر بترتيب الرسمة من الخلف للأمام: كل جزء يُعبّأ بأداة الحبل بحدوده الدقيقة ثم يُحبَّر خطه
 *     بضربة فرشاة بضغط متغير (خفيف بالبداية والنهاية، كامل بالوسط). الترتيب يخفي الخطوط الواقعة خلف
 *     أجزاء أمامية (مثل الرقبة خلف الذقن) كما يفعل الرسام. الخط الخارجي الغالب بحجم 8 والتفاصيل أرفع بالنسبة.
 *
 * النقاط بإحداثيات اللوحة (بكسل). لا يعتمد على أندرويد: يُختبر على الحاسوب.
 */
object BrushPlan {
    /** ضربة: ثلاثيات (x, y, ضغط 0..1). */
    class Stroke(val pts: FloatArray, val color: Int, val size: Float, val part: String) {
        val points: Int get() = pts.size / 3
    }
    /** شكل للتلوين بالحبل: أزواج (x, y). */
    class Fill(val poly: FloatArray, val color: Int, val part: String)
    /** [ops] عناصر من نوع [Fill] أو [Stroke] بترتيب التنفيذ. */
    class Plan(val width: Int, val height: Int, val background: Int?, val sketch: List<Stroke>, val ops: List<Any>) {
        val fills: List<Fill> get() = ops.filterIsInstance<Fill>()
        val ink: List<Stroke> get() = ops.filterIsInstance<Stroke>()
        val total: Int get() = sketch.size + ops.size
    }

    const val INK_SIZE = 8f
    const val DETAIL_SIZE = 5f
    const val SKETCH_SIZE = 3f
    val SKETCH_COLOR = 0xFF7FA6D9.toInt()

    /**
     * [final] الرسمة الملونة النهائية، و[rough] نفس الرسمة بمستوى السكتش الأولي (اختياري) لخطوط البناء.
     * [inkSize] حجم الخط الخارجي (افتراضياً 8). [step] المسافة بين نقاط الضربة بالبكسل.
     */
    fun of(final: Picture, rough: Picture? = null, inkSize: Float = INK_SIZE, step: Float = 3f): Plan {
        val ops = ArrayList<Any>()
        val widths = final.inks.mapNotNull { if (it.stroke != null && it.width > 0f) it.width else null }
        // عرض الخط الخارجي الغالب (الأكثر تكراراً)، لا الأعرض: الخطوط العريضة النادرة (الأرض مثلاً) لا تحدد المقياس
        val main = widths.groupingBy { (it * 2f).toInt() / 2f }.eachCount().maxByOrNull { it.value }?.key?.coerceAtLeast(0.5f) ?: 1f
        for (k in final.inks) {
            val subs = flatten(k.cmds, step)
            if (k.fill != null && alpha(k.fill) > 8) for ((xy, closed) in subs) if (closed && xy.size >= 6 && area(xy) > 4f) ops += Fill(xy, k.fill, k.part)
            if (k.stroke != null && k.width > 0f && alpha(k.stroke) > 8) {
                val size = if (k.width >= main * 0.75f) inkSize else max(1.5f, min(DETAIL_SIZE, inkSize * k.width / main))
                for ((xy, closed) in subs) if (xy.size >= 4) ops += Stroke(pressure(xy, closed), k.stroke, size, k.part)
            }
        }
        val sketch = ArrayList<Stroke>()
        if (rough != null) for (k in rough.inks) if (k.stroke != null && k.width > 0f) for ((xy, closed) in flatten(k.cmds, step * 1.5f))
            if (xy.size >= 4) sketch += Stroke(pressure(xy, closed, soft = true), SKETCH_COLOR, SKETCH_SIZE, k.part)
        return Plan(final.width, final.height, final.background, sketch, ops)
    }

    // --------------------------------------------------------------------------------- تسطيح المسارات

    /** يحوّل أوامر المسار إلى مسارات فرعية من نقاط متقاربة (المنحنيات تُقسَّم حسب طولها). */
    fun flatten(cmds: List<Cmd>, step: Float = 3f): List<Pair<FloatArray, Boolean>> {
        val out = ArrayList<Pair<FloatArray, Boolean>>()
        var cur = ArrayList<Float>(); var start: P? = null; var last: P? = null
        fun flush(closed: Boolean) {
            if (cur.size >= 4) out += cur.toFloatArray() to closed
            cur = ArrayList(); start = null
        }
        fun add(p: P) {
            val l = last
            if (l != null && cur.isNotEmpty() && hypot(p.x - l.x, p.y - l.y) < 0.01f) return
            cur += p.x; cur += p.y; last = p
        }
        for (c in cmds) when (c) {
            is Cmd.Move -> { flush(false); start = c.p; last = null; add(c.p) }
            is Cmd.Line -> add(c.p)
            is Cmd.Quad -> { val a = last ?: c.p; val n = segs(hypot(c.c.x - a.x, c.c.y - a.y) + hypot(c.p.x - c.c.x, c.p.y - c.c.y), step)
                for (i in 1..n) { val t = i / n.toFloat(); val u = 1 - t
                    add(P(u * u * a.x + 2 * u * t * c.c.x + t * t * c.p.x, u * u * a.y + 2 * u * t * c.c.y + t * t * c.p.y)) } }
            is Cmd.Cubic -> { val a = last ?: c.p
                val len = hypot(c.c1.x - a.x, c.c1.y - a.y) + hypot(c.c2.x - c.c1.x, c.c2.y - c.c1.y) + hypot(c.p.x - c.c2.x, c.p.y - c.c2.y)
                val n = segs(len, step)
                for (i in 1..n) { val t = i / n.toFloat(); val u = 1 - t
                    val b0 = u * u * u; val b1 = 3 * u * u * t; val b2 = 3 * u * t * t; val b3 = t * t * t
                    add(P(b0 * a.x + b1 * c.c1.x + b2 * c.c2.x + b3 * c.p.x, b0 * a.y + b1 * c.c1.y + b2 * c.c2.y + b3 * c.p.y)) } }
            Cmd.Close -> { start?.let { add(it) }; flush(true) }
        }
        flush(false)
        return out
    }

    private fun segs(len: Float, step: Float) = (len / max(0.5f, step)).toInt().coerceIn(2, 400)

    /**
     * ضغط القلم على طول الضربة: يبدأ خفيفاً، يمتلئ بالوسط، ويخف بالنهاية (مثل يد الرسام).
     * المسار المغلق يتداخل قليلاً عند نقطة الالتقاء حتى لا تبقى فجوة.
     */
    fun pressure(xy: FloatArray, closed: Boolean, soft: Boolean = false): FloatArray {
        val n = xy.size / 2
        val extra = if (closed) min(6, n - 1) else 0
        val total = n + extra
        val cum = FloatArray(total)
        fun px(i: Int) = xy[(i % n) * 2]
        fun py(i: Int) = xy[(i % n) * 2 + 1]
        for (i in 1 until total) cum[i] = cum[i - 1] + hypot(px(i) - px(i - 1), py(i) - py(i - 1))
        val len = max(1e-3f, cum[total - 1])
        val out = FloatArray(total * 3)
        val lo = if (soft) 0.25f else 0.3f; val hi = if (soft) 0.7f else 1f
        for (i in 0 until total) {
            val t = cum[i] / len
            val bell = sqrt(sin(PI.toFloat() * t.coerceIn(0f, 1f)).coerceAtLeast(0f))
            out[i * 3] = px(i); out[i * 3 + 1] = py(i); out[i * 3 + 2] = lo + (hi - lo) * bell
        }
        return out
    }

    private fun alpha(c: Int) = (c ushr 24) and 0xFF

    /** مساحة المضلع (لاستبعاد الأشكال المنهارة). */
    fun area(xy: FloatArray): Float {
        var a = 0f; val n = xy.size / 2
        for (i in 0 until n) { val j = (i + 1) % n; a += xy[i * 2] * xy[j * 2 + 1] - xy[j * 2] * xy[i * 2 + 1] }
        return kotlin.math.abs(a) / 2f
    }
}
