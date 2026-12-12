package com.mersam.art

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** أشكال مركبة يحتاجها رسم الشخصيات: أطراف منثنية بخط خارجي واحد، أيادٍ، أحذية، حلقات شعر. */
object Shapes {
    /**
     * طرف منثنٍ (ذراع أو ساق) بمخطط واحد بلا خطوط داخلية عند المفصل: إزاحة عمودية على كل مقطع مع تمهيد عند
     * المفاصل وطرفين مستديرين. [pts] نقاط المحور و[radii] نصف العرض عند كل نقطة.
     */
    fun limb(pts: List<P>, radii: List<Float>): List<Cmd> {
        if (pts.size < 2) return emptyList()
        val n = pts.size
        val normals = ArrayList<P>(n)
        for (i in 0 until n) {
            val dPrev = if (i > 0) (pts[i] - pts[i - 1]).norm() else null
            val dNext = if (i < n - 1) (pts[i + 1] - pts[i]).norm() else null
            val dd = when {
                dPrev == null -> dNext!!
                dNext == null -> dPrev
                else -> (dPrev + dNext).norm().let { if (it.len() < 1e-4f) dNext else it }
            }
            normals += dd.perp()
        }
        val left = (0 until n).map { pts[it] + normals[it] * radii[it] }
        val right = (0 until n).map { pts[it] - normals[it] * radii[it] }
        val out = ArrayList<P>()
        out += left
        // طرف مستدير عند النهاية
        val endDir = (pts[n - 1] - pts[n - 2]).norm()
        out += halfRound(pts[n - 1], radii[n - 1], normals[n - 1], endDir)
        out += right.reversed()
        val startDir = (pts[0] - pts[1]).norm()
        out += halfRound(pts[0], radii[0], normals[0] * -1f, startDir)
        return Path.smooth(out, closed = true, tension = 0.55f)
    }

    private fun halfRound(c: P, r: Float, from: P, via: P, steps: Int = 5): List<P> {
        val out = ArrayList<P>()
        for (i in 1 until steps) {
            val t = i / steps.toFloat() * PI.toFloat()
            out += c + (from * cos(t) + via * sin(t)) * r
        }
        return out
    }

    /** يد كرتونية عند الرسغ باتجاه الساعد. ترجع (شكل التعبئة، خطوط تفصيلية). */
    fun hand(wrist: P, dirIn: P, size: Float, shape: HandShape, mirror: Boolean): Pair<List<List<Cmd>>, List<List<Cmd>>> {
        val dir = dirIn.norm().let { if (it.len() < 1e-4f) P(0f, 1f) else it }
        val side = dir.perp() * (if (mirror) -1f else 1f)
        val palmC = wrist + dir * (size * 0.5f)
        val pr = size * 0.5f
        val fills = ArrayList<List<Cmd>>()
        val details = ArrayList<List<Cmd>>()
        fun finger(base: P, d: P, len: Float, r: Float) { fills += Path.capsule(base, base + d.norm() * len, r * 1.35f, r * 1.2f) }
        when (shape) {
            HandShape.FIST, HandShape.HOLD -> {
                fills += Path.ellipse(palmC.x, palmC.y, pr * 1.05f, pr * 0.95f, dir.angle())
                details += Path.smooth(listOf(palmC + side * (pr * 0.2f) - dir * (pr * 0.1f), palmC + side * (pr * 0.55f) + dir * (pr * 0.35f)))
                details += Path.smooth(listOf(palmC - side * (pr * 0.3f) + dir * (pr * 0.55f), palmC + side * (pr * 0.3f) + dir * (pr * 0.6f)))
            }
            HandShape.POINT -> {
                fills += Path.ellipse(palmC.x, palmC.y, pr, pr * 0.9f, dir.angle())
                finger(palmC + dir * (pr * 0.6f) + side * (pr * 0.3f), dir, size * 0.75f, size * 0.1f)
            }
            HandShape.OPEN, HandShape.WAVE, HandShape.RELAX -> {
                val spread = when (shape) { HandShape.WAVE -> 26f; HandShape.OPEN -> 16f; else -> 7f }
                val len = if (shape == HandShape.RELAX) size * 0.42f else size * 0.55f
                for (k in -1..2) {
                    val a = (k - 0.5f) * spread
                    val d = dir.rot(a)
                    finger(palmC + d * (pr * 0.55f) + side * ((k - 0.5f) * pr * 0.28f), d, len * (if (k == 2 || k == -1) 0.85f else 1f), size * 0.1f)
                }
                // الإبهام
                finger(palmC + side * (pr * 0.7f), dir.rot(if (mirror) -55f else 55f), size * 0.4f, size * 0.11f)
                fills += Path.ellipse(palmC.x, palmC.y, pr, pr * 0.92f, dir.angle())
            }
        }
        return fills to details
    }

    /** حلقة شعر مجعدة كالخربشة (أدومي): دائرة مهتزة مغلقة أو لولب مفتوح. */
    fun curl(c: P, r: Float, rng: Rng, open: Boolean): List<Cmd> {
        val pts = ArrayList<P>()
        val turns = if (open) 1.35f else 1.0f
        val steps = 9
        val start = rng.range(0f, 6.28f)
        for (i in 0..(steps * turns).toInt()) {
            val a = start + i / steps.toFloat() * 2f * PI.toFloat()
            val rr = r * (0.82f + rng.next() * 0.3f) * (if (open) (1f - i * 0.025f) else 1f)
            pts += P(c.x + cos(a) * rr, c.y + sin(a) * rr * 0.92f)
        }
        return Path.smooth(pts, closed = !open, tension = 0.9f)
    }

    /** شكل حذاء: كبسولة من الكعب إلى المقدمة، أو بيضاوي عريض عند النظر من الأمام. */
    fun shoe(heel: P, toe: P, ankle: P, h: Float, minW: Float): List<Cmd> {
        val d = toe - heel
        return if (d.len() < minW * 1.2f) {
            val c = P((heel.x + toe.x) / 2f, max(heel.y, toe.y) - h * 0.25f)
            Path.ellipse(c.x, c.y, max(minW * 0.62f, kotlin.math.abs(d.x) / 2f + h * 0.4f), h * 0.58f)
        } else {
            val r = h * 0.55f
            val toeUp = toe - P(0f, r * 0.15f)
            Path.capsule(heel, toeUp, r * 0.95f, r * 1.05f)
        }
    }
}
