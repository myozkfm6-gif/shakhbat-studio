package com.vibetoon.domain.paint

import com.vibetoon.domain.raster.IRect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 0.3.3: «Отзеркалить существующий слой» - уже нарисованное на слое дублируется отражениями относительно текущей оси
 * симметрии (X, Y, обе или радиально, с учётом поворота оси). Исходный рисунок остаётся сверху, копии - под ним.
 *
 * Ось задана на холсте, пиксели - в текстуре слоя (слой может быть сдвинут, повёрнут, растянут): преобразования
 * холста переводятся в пиксели слоя сопряжением с аффинным отображением четырёхугольника слоя ([toTexture]), так
 * отражение точно и при неравномерном масштабе слоя. Пиксели - RGBA premultiplied, выборка - ближайший пиксель
 * (резкие края, без размытия). Чистая логика, unit-тесты.
 */
object SymmetryMirror {
    /** x' = a·x + b·y + tx; y' = c·x + d·y + ty. */
    data class Affine(val a: Float, val b: Float, val c: Float, val d: Float, val tx: Float, val ty: Float) {
        fun x(px: Float, py: Float) = a * px + b * py + tx
        fun y(px: Float, py: Float) = c * px + d * py + ty
        fun det() = a * d - b * c
        fun inverse(): Affine? {
            val k = det()
            if (!k.isFinite() || abs(k) < 1e-9f) return null
            val ia = d / k; val ib = -b / k; val ic = -c / k; val id = a / k
            return Affine(ia, ib, ic, id, -(ia * tx + ib * ty), -(ic * tx + id * ty))
        }
        /** this ∘ inner (сначала inner). */
        fun compose(inner: Affine): Affine = Affine(
            a * inner.a + b * inner.c, a * inner.b + b * inner.d,
            c * inner.a + d * inner.c, c * inner.b + d * inner.d,
            a * inner.tx + b * inner.ty + tx, c * inner.tx + d * inner.ty + ty)
    }

    private fun reflection(cx: Float, cy: Float, dx: Float, dy: Float): Affine {
        // p' = c + 2((p - c)·d)d - (p - c) = R p + (c - R c), R = 2 d dᵀ - I
        val a = 2 * dx * dx - 1; val b = 2 * dx * dy; val d = 2 * dy * dy - 1
        return Affine(a, b, b, d, cx - (a * cx + b * cy), cy - (b * cx + d * cy))
    }

    private fun rotation(cx: Float, cy: Float, angle: Double): Affine {
        val c = cos(angle).toFloat(); val s = sin(angle).toFloat()
        return Affine(c, -s, s, c, cx - (c * cx - s * cy), cy - (s * cx + c * cy))
    }

    /**
     * Зеркальные копии (без исходного) в координатах холста - те же, что у [DrawingGuides.mirrorImages]. Пусто -
     * симметрия выключена или центр не число.
     */
    fun canvasMaps(s: DrawingGuides.State): List<Affine> {
        val cx = s.symCenter.x; val cy = s.symCenter.y
        if (!cx.isFinite() || !cy.isFinite()) return emptyList()
        val v = DrawingGuides.axisDir(s, false); val h = DrawingGuides.axisDir(s, true)
        return when (s.symmetry) {
            DrawingGuides.Symmetry.OFF -> emptyList()
            DrawingGuides.Symmetry.VERTICAL -> listOf(reflection(cx, cy, v.x, v.y))
            DrawingGuides.Symmetry.HORIZONTAL -> listOf(reflection(cx, cy, h.x, h.y))
            DrawingGuides.Symmetry.BOTH -> listOf(reflection(cx, cy, v.x, v.y), reflection(cx, cy, h.x, h.y), rotation(cx, cy, PI))
            DrawingGuides.Symmetry.RADIAL -> {
                val n = DrawingGuides.mirrorCount(s)
                (1 until n).map { k -> rotation(cx, cy, 2.0 * PI * k / n) }
            }
        }
    }

    /**
     * Перевод преобразований холста в пиксели текстуры слоя: [quad] - углы слоя на холсте (x0,y0 - (0,0) текстуры,
     * x1,y1 - (1,0), x3,y3 - (0,1)), текстура [w]x[h]. null - слой выродился в линию.
     */
    fun toTexture(maps: List<Affine>, quad: FloatArray, w: Int, h: Int): List<Affine>? {
        if (quad.size < 8 || w <= 0 || h <= 0 || quad.any { !it.isFinite() }) return null
        val ex = quad[2] - quad[0]; val ey = quad[3] - quad[1]
        val fx = quad[6] - quad[0]; val fy = quad[7] - quad[1]
        // текстура -> холст: c = q0 + (x/w)·e + (y/h)·f
        val texToCanvas = Affine(ex / w, fx / h, ey / w, fy / h, quad[0], quad[1])
        val canvasToTex = texToCanvas.inverse() ?: return null
        return maps.map { m -> canvasToTex.compose(m.compose(texToCanvas)) }
    }

    /** Итог: прямоугольник правки и пиксели до/после (как у заливки) - запись в слой и одна запись Undo. */
    class Result(val rect: IRect, val before: ByteArray, val after: ByteArray)

    /** Прямоугольник непрозрачных пикселей [x0, y0, x1, y1) или null - слой пуст. */
    fun contentBounds(px: ByteArray, off: Int, w: Int, h: Int): IntArray? {
        if (w <= 0 || h <= 0 || px.size < off + w.toLong() * h * 4) return null
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        for (y in 0 until h) {
            var row = off + y * w * 4 + 3
            for (x in 0 until w) {
                if (px[row].toInt() != 0) {
                    if (x < x0) x0 = x; if (x > x1) x1 = x
                    if (y < y0) y0 = y; if (y > y1) y1 = y
                }
                row += 4
            }
        }
        return if (x1 < 0) null else intArrayOf(x0, y0, x1 + 1, y1 + 1)
    }

    /**
     * Отражения рисунка [px] (RGBA premultiplied с [off]-го байта, [w]x[h]) по [texMaps] (преобразования в пикселях
     * текстуры): копии ложатся под исходный рисунок. null - слой пуст, все копии вне слоя или ничего не изменилось.
     */
    fun apply(px: ByteArray, off: Int, w: Int, h: Int, texMaps: List<Affine>): Result? {
        if (texMaps.isEmpty()) return null
        val box = contentBounds(px, off, w, h) ?: return null
        val inv = ArrayList<Affine>(texMaps.size)
        var ux0 = w; var uy0 = h; var ux1 = 0; var uy1 = 0
        for (m in texMaps) {
            val im = m.inverse() ?: continue
            val xs = floatArrayOf(m.x(box[0].toFloat(), box[1].toFloat()), m.x(box[2].toFloat(), box[1].toFloat()), m.x(box[0].toFloat(), box[3].toFloat()), m.x(box[2].toFloat(), box[3].toFloat()))
            val ys = floatArrayOf(m.y(box[0].toFloat(), box[1].toFloat()), m.y(box[2].toFloat(), box[1].toFloat()), m.y(box[0].toFloat(), box[3].toFloat()), m.y(box[2].toFloat(), box[3].toFloat()))
            if (xs.any { !it.isFinite() } || ys.any { !it.isFinite() }) continue
            val bx0 = max(0, floor(xs.min()).toInt() - 1); val by0 = max(0, floor(ys.min()).toInt() - 1)
            val bx1 = min(w, ceil(xs.max()).toInt() + 1); val by1 = min(h, ceil(ys.max()).toInt() + 1)
            if (bx1 <= bx0 || by1 <= by0) continue
            inv += im
            ux0 = min(ux0, bx0); uy0 = min(uy0, by0); ux1 = max(ux1, bx1); uy1 = max(uy1, by1)
        }
        if (inv.isEmpty() || ux1 <= ux0 || uy1 <= uy0) return null
        val rw = ux1 - ux0; val rh = uy1 - uy0
        val before = ByteArray(rw * rh * 4); val after = ByteArray(rw * rh * 4)
        var changed = false
        for (yy in 0 until rh) {
            val y = uy0 + yy
            val cy = y + 0.5f
            for (xx in 0 until rw) {
                val x = ux0 + xx
                val si = off + (y * w + x) * 4
                val di = (yy * rw + xx) * 4
                val oa = px[si + 3].toInt() and 0xFF
                before[di] = px[si]; before[di + 1] = px[si + 1]; before[di + 2] = px[si + 2]; before[di + 3] = px[si + 3]
                if (oa == 255) { after[di] = px[si]; after[di + 1] = px[si + 1]; after[di + 2] = px[si + 2]; after[di + 3] = px[si + 3]; continue }
                // копии: первая - нижняя, следующие поверх (premultiplied «поверх»)
                var mr = 0f; var mg = 0f; var mb = 0f; var ma = 0f
                val cx = x + 0.5f
                for (im in inv) {
                    val sx = floor(im.x(cx, cy)).toInt(); val sy = floor(im.y(cx, cy)).toInt()
                    if (sx < box[0] || sy < box[1] || sx >= box[2] || sy >= box[3]) continue
                    val qi = off + (sy * w + sx) * 4
                    val qa = (px[qi + 3].toInt() and 0xFF) / 255f
                    if (qa <= 0f) continue
                    val k = 1f - qa
                    mr = (px[qi].toInt() and 0xFF) / 255f + mr * k
                    mg = (px[qi + 1].toInt() and 0xFF) / 255f + mg * k
                    mb = (px[qi + 2].toInt() and 0xFF) / 255f + mb * k
                    ma = qa + ma * k
                }
                val k = 1f - oa / 255f
                val r = (px[si].toInt() and 0xFF) + mr * k * 255f
                val g = (px[si + 1].toInt() and 0xFF) + mg * k * 255f
                val b = (px[si + 2].toInt() and 0xFF) + mb * k * 255f
                val a = oa + ma * k * 255f
                after[di] = Math.round(r).coerceIn(0, 255).toByte()
                after[di + 1] = Math.round(g).coerceIn(0, 255).toByte()
                after[di + 2] = Math.round(b).coerceIn(0, 255).toByte()
                after[di + 3] = Math.round(a).coerceIn(0, 255).toByte()
                if (!changed && (after[di] != before[di] || after[di + 1] != before[di + 1] || after[di + 2] != before[di + 2] || after[di + 3] != before[di + 3])) changed = true
            }
        }
        return if (changed) Result(IRect(ux0, uy0, rw, rh), before, after) else null
    }
}
