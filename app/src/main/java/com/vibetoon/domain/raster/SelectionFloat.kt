package com.vibetoon.domain.raster

import kotlin.math.ceil
import kotlin.math.max

/**
 * 0.3.9: живой перенос выделения. Пока палец двигает выделенный фрагмент (Прямоугольник, Овал, Лассо, Палочка),
 * двумя пальцами или рамкой «Трансформ», экран показывает сам фрагмент - «поднятый» кусок пикселей - и его рамку
 * в новом месте, а не только контур. Пиксели слоя меняются один раз при отпускании (одна запись Undo), как и раньше.
 *
 * Всё здесь - чистые вычисления без Android: вырезание фрагмента в цвета ARGB для Bitmap, положение рамки фрагмента
 * на экране и перенос мягкого края выделения вместе с пикселями.
 */
object SelectionFloat {
    /** Наибольшая сторона рисунка фрагмента: больше экран всё равно не покажет, память - не больше 4 МБ. */
    const val MAX_SIDE = 1024

    /** Заливка выделения (ARGB): плотнее прежней 0x44 - выделенное видно и на белом, и на цветном рисунке. */
    const val FILL = 0x553B82F6

    /** Цвет рамки и контура выделения на экране (непрозрачный синий акцента) и прозрачность «дыры» на прежнем месте. */
    const val FRAME = 0xFF3B82F6.toInt()
    const val HOLE_ALPHA = 235

    /** Цвет «дыры» на прежнем месте фрагмента - фон проекта; у прозрачного фона (0) - белый. Всегда непрозрачный. */
    fun holeColor(background: Long): Int = if (background == 0L) -1 else (background.toInt() or (0xFF shl 24))

    /**
     * Фрагмент: [x], [y], [w], [h] - рамка выделения в пикселях слоя; [bw] x [bh] - размер рисунка (уменьшен с шагом
     * [step], если рамка больше [MAX_SIDE]); [argb] - цвета без premultiply (как ждёт Bitmap.createBitmap).
     */
    class Piece(val x: Int, val y: Int, val w: Int, val h: Int, val step: Int, val bw: Int, val bh: Int, val argb: IntArray)

    /**
     * Вырезает пиксели под маской из снимка слоя (RGBA premultiplied, как отдаёт GL). Блоки при уменьшении усредняются
     * в premultiplied (край без тёмной каймы), затем цвет делится на альфу. null - выделение пустое или данные не сходятся.
     */
    fun build(rgba: ByteArray, offset: Int, width: Int, height: Int, mask: ByteArray, maxSide: Int = MAX_SIDE): Piece? {
        if (width <= 0 || height <= 0 || mask.size < width * height || offset < 0 || offset.toLong() + width.toLong() * height * 4 > rgba.size) return null
        val b = RasterMath.bounds(mask, width, height) ?: return null
        val step = max(1, ceil(max(b.w, b.h).toDouble() / maxSide.coerceAtLeast(1)).toInt())
        val bw = (b.w + step - 1) / step; val bh = (b.h + step - 1) / step
        val out = IntArray(bw * bh)
        if (step == 1) {
            for (y in 0 until b.h) {
                val row = (b.y + y) * width
                for (x in 0 until b.w) {
                    val k = row + b.x + x
                    if (mask[k].toInt() == 0) continue
                    val p = offset + k * 4
                    out[y * bw + x] = unpremultiplied(rgba[p].toInt() and 255, rgba[p + 1].toInt() and 255, rgba[p + 2].toInt() and 255, rgba[p + 3].toInt() and 255)
                }
            }
            return Piece(b.x, b.y, b.w, b.h, 1, bw, bh, out)
        }
        val sr = IntArray(bw); val sg = IntArray(bw); val sb = IntArray(bw); val sa = IntArray(bw); val cnt = IntArray(bw)
        for (gy in 0 until bh) {
            sr.fill(0); sg.fill(0); sb.fill(0); sa.fill(0); cnt.fill(0)
            val y0 = b.y + gy * step; val y1 = minOf(b.y + b.h, y0 + step)
            for (y in y0 until y1) {
                val row = y * width
                for (x in 0 until b.w) {
                    val g = x / step; cnt[g]++
                    val k = row + b.x + x
                    if (mask[k].toInt() == 0) continue
                    val p = offset + k * 4
                    sr[g] += rgba[p].toInt() and 255; sg[g] += rgba[p + 1].toInt() and 255; sb[g] += rgba[p + 2].toInt() and 255; sa[g] += rgba[p + 3].toInt() and 255
                }
            }
            for (g in 0 until bw) {
                val n = cnt[g]; if (n == 0 || sa[g] == 0) continue
                out[gy * bw + g] = unpremultiplied(sr[g] / n, sg[g] / n, sb[g] / n, sa[g] / n)
            }
        }
        return Piece(b.x, b.y, b.w, b.h, step, bw, bh, out)
    }

    /** Premultiplied RGBA -> цвет ARGB без premultiply. */
    fun unpremultiplied(r: Int, g: Int, b: Int, a: Int): Int {
        if (a <= 0) return 0
        if (a >= 255) return (255 shl 24) or (r.coerceAtMost(255) shl 16) or (g.coerceAtMost(255) shl 8) or b.coerceAtMost(255)
        val rr = minOf(255, (r * 255 + a / 2) / a); val gg = minOf(255, (g * 255 + a / 2) / a); val bb = minOf(255, (b * 255 + a / 2) / a)
        return (a shl 24) or (rr shl 16) or (gg shl 8) or bb
    }

    /** Углы прямоугольника слоя (по часовой от левого верхнего) - 8 чисел x, y в пикселях слоя. */
    fun rectCorners(x: Double, y: Double, w: Double, h: Double): DoubleArray = doubleArrayOf(x, y, x + w, y, x + w, y + h, x, y + h)

    /** Те же углы, сдвинутые на ([dx], [dy]) пикселей слоя - перенос одним пальцем. */
    fun moved(corners: DoubleArray, dx: Double, dy: Double): DoubleArray = DoubleArray(8) { corners[it] + if (it % 2 == 0) dx else dy }

    /** Углы после подобия x' = a·x − b·y + tx, y' = b·x + a·y + ty (жест двумя пальцами, как FreeSelectionTransform). */
    fun similar(corners: DoubleArray, a: Double, b: Double, tx: Double, ty: Double): DoubleArray = DoubleArray(8).also { out ->
        for (i in 0..3) { val x = corners[i * 2]; val y = corners[i * 2 + 1]; out[i * 2] = a * x - b * y + tx; out[i * 2 + 1] = b * x + a * y + ty }
    }

    /**
     * Точки слоя -> экран. [c] - три угла слоя на экране (левый верхний, правый верхний, левый нижний, 6 чисел),
     * [lw] x [lh] - размер слоя в пикселях. Перевод аффинный: так же сидит заливка выделения (refreshSelOverlay).
     */
    fun toScreen(points: DoubleArray, lw: Int, lh: Int, c: FloatArray): FloatArray? {
        if (lw <= 0 || lh <= 0 || c.size < 6) return null
        val ex = (c[2] - c[0]) / lw; val ey = (c[3] - c[1]) / lw
        val fx = (c[4] - c[0]) / lh; val fy = (c[5] - c[1]) / lh
        val out = FloatArray(points.size)
        for (i in 0 until points.size / 2) {
            val x = points[i * 2].toFloat(); val y = points[i * 2 + 1].toFloat()
            out[i * 2] = c[0] + x * ex + y * fx; out[i * 2 + 1] = c[1] + x * ey + y * fy
        }
        return if (out.all { it.isFinite() }) out else null
    }

    /**
     * Мягкий край выделения после переноса: покрытие [soft] (размер [w] x [h]) сдвигается на ([ox], [oy]) в новую маску
     * [mask] размера [nw] x [nh]. Где пиксель обрезан краем рисунка (маска 0, а покрытие было бы >= половины) - 0,
     * чтобы двоичная маска и покрытие не расходились. Раньше перенос терял мягкий край - контур снова «лесенкой».
     */
    fun shiftSoft(soft: ByteArray, w: Int, h: Int, mask: ByteArray, nw: Int, nh: Int, ox: Int, oy: Int): ByteArray? {
        if (w <= 0 || h <= 0 || nw <= 0 || nh <= 0 || soft.size < w * h || mask.size < nw * nh) return null
        val out = ByteArray(nw * nh)
        for (y in 0 until nh) {
            val sy = y - oy
            if (sy !in 0 until h) continue
            for (x in 0 until nw) {
                val sx = x - ox
                if (sx !in 0 until w) continue
                val v = soft[sy * w + sx]
                val k = y * nw + x
                out[k] = if (mask[k].toInt() == 0 && (v.toInt() and 0xFF) >= SelectionEdge.HALF) 0 else if (mask[k].toInt() != 0 && (v.toInt() and 0xFF) < SelectionEdge.HALF) -1 else v
            }
        }
        return out
    }

    /** Сдвиг между масками до и после переноса по их рамкам (для слоя, который при переносе расширился или обрезался). */
    fun offset(before: ByteArray, w: Int, h: Int, after: ByteArray, nw: Int, nh: Int): Pair<Int, Int>? {
        val a = RasterMath.bounds(before, w, h) ?: return null
        val b = RasterMath.bounds(after, nw, nh) ?: return null
        if (a.w != b.w || a.h != b.h) return null
        return (b.x - a.x) to (b.y - a.y)
    }
}
