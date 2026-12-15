package com.vibetoon.domain.raster

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 0.6.2: буфер выделенного фрагмента - «Копировать фрагмент», «Вырезать фрагмент», «Вставить фрагмент» между кадрами
 * (в том числе покадровыми рисунками) и слоями. Чистая математика без Android и OpenGL.
 *
 * Пиксели - RGBA premultiplied по 4 байта, как снимок слоя (у снимка 8 байт заголовка - смещение [off]). Фрагмент
 * хранит только охват непрозрачного под выделением (мягкий край лассо/овала - частичной альфой), положение в пикселях
 * слоя-источника и центр на холсте в момент копирования. Вставка - поверх (source-over) с сохранением альфы, обрезка
 * по краю рисунка (кадра); результат - один прямоугольник «до/после» (одна запись Undo, как у штриха).
 */
object FragmentClipboard {
    /** Наибольшая сторона фрагмента (как у текстуры слоя): больше - не копируется (память). */
    const val MAX_SIDE = 8192
    /** Наибольший объём пикселей фрагмента в байтах (64 МБ - слой 4096 x 4096). */
    const val MAX_BYTES = 64L * 1024 * 1024

    /**
     * Скопированный фрагмент: [w] x [h] пикселей [px] (premultiplied), левый верхний угол [x], [y] в слое-источнике
     * [layerId] размером [layerW] x [layerH]; [quad] - рамка слоя-источника на холсте (p00, p10, p11, p01) или null;
     * [canvasX], [canvasY] - центр фрагмента на холсте (NaN - неизвестен).
     */
    class Fragment(
        val w: Int, val h: Int, val px: ByteArray, val x: Int, val y: Int,
        val layerId: Int, val layerW: Int, val layerH: Int, val quad: FloatArray?,
        val canvasX: Float = Float.NaN, val canvasY: Float = Float.NaN
    ) {
        val bytes: Long get() = px.size.toLong()
        val hasCanvasCenter: Boolean get() = canvasX.isFinite() && canvasY.isFinite()
    }

    /** Итог вставки: изменение для слоя и Undo, маска вставленного (для нового выделения) и обрезан ли фрагмент краем. */
    class Paste(val change: RasterMath.FillResult, val mask: ByteArray, val clipped: Boolean)

    private fun ch(px: ByteArray, i: Int) = px[i].toInt() and 0xFF

    /**
     * Копия пикселей под покрытием [cov] (0..255 на пиксель, w*h) слоя [px]: каналы умножаются на покрытие, охват
     * обрезается до непрозрачного. null - под выделением пусто, размеры неверны или фрагмент слишком велик.
     */
    fun copy(px: ByteArray, off: Int, w: Int, h: Int, cov: ByteArray, layerId: Int = -1, quad: FloatArray? = null): Fragment? {
        if (w <= 0 || h <= 0 || off < 0 || cov.size < w * h || off.toLong() + w.toLong() * h * 4 > px.size) return null
        var minX = w; var minY = h; var maxX = -1; var maxY = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if (cov[row + x].toInt() == 0) continue
                if (px[off + (row + x) * 4 + 3].toInt() == 0) continue   // прозрачное в охват не входит
                if (x < minX) minX = x; if (x > maxX) maxX = x; if (y < minY) minY = y; if (y > maxY) maxY = y
            }
        }
        if (maxX < 0) return null
        val fw = maxX - minX + 1; val fh = maxY - minY + 1
        if (fw > MAX_SIDE || fh > MAX_SIDE || fw.toLong() * fh * 4 > MAX_BYTES) return null
        val out = ByteArray(fw * fh * 4)
        for (yy in 0 until fh) {
            val srcRow = (minY + yy) * w + minX
            for (xx in 0 until fw) {
                val c = cov[srcRow + xx].toInt() and 0xFF
                if (c == 0) continue
                val si = off + (srcRow + xx) * 4
                val di = (yy * fw + xx) * 4
                if (c == 255) { for (k in 0..3) out[di + k] = px[si + k] }
                else for (k in 0..3) out[di + k] = ((ch(px, si + k) * c + 127) / 255).toByte()   // premultiplied: все каналы вместе
            }
        }
        val center = quad?.let { canvasPoint(it, (minX + fw / 2f) / w, (minY + fh / 2f) / h) }
        return Fragment(fw, fh, out, minX, minY, layerId, w, h, quad?.copyOf(), center?.first ?: Float.NaN, center?.second ?: Float.NaN)
    }

    /** Доли (u, v) слоя -> точка холста по рамке [q] (p00 = q[0..1], p10 = q[2..3], p01 = q[6..7]; аффинно). */
    fun canvasPoint(q: FloatArray, u: Float, v: Float): Pair<Float, Float>? {
        if (q.size < 8) return null
        val x = q[0] + u * (q[2] - q[0]) + v * (q[6] - q[0])
        val y = q[1] + u * (q[3] - q[1]) + v * (q[7] - q[1])
        return if (x.isFinite() && y.isFinite()) x to y else null
    }

    /** Две рамки слоёв совпадают на холсте с точностью [tol] пикселей холста (тогда пиксели слоёв - одна система). */
    fun sameQuad(a: FloatArray?, b: FloatArray?, tol: Float = 0.5f): Boolean {
        if (a == null || b == null || a.size < 8 || b.size < 8) return false
        for (i in 0 until 8) if (!(abs(a[i] - b[i]) <= tol)) return false
        return true
    }

    /**
     * Где вставить фрагмент в слой [targetW] x [targetH]: в тот же слой или слой с тем же размером и той же рамкой
     * ([sameSpace]) - на прежнее место пиксель в пиксель (при любом зуме и повороте вида: координаты - пиксели слоя,
     * а не экрана). Иначе - центром в точку [cx], [cy] слоя (центр фрагмента на холсте, пересчитанный в слой), без
     * неё - в центр слоя. Возвращает левый верхний угол.
     */
    fun origin(f: Fragment, targetW: Int, targetH: Int, sameSpace: Boolean, cx: Float = Float.NaN, cy: Float = Float.NaN): IntArray {
        if (sameSpace && f.layerW == targetW && f.layerH == targetH) return intArrayOf(f.x, f.y)
        val px = if (cx.isFinite()) cx else targetW / 2f
        val py = if (cy.isFinite()) cy else targetH / 2f
        return intArrayOf((px - f.w / 2f).roundToInt(), (py - f.h / 2f).roundToInt())
    }

    /** Фрагмент в [ox], [oy] хотя бы частично попадает в слой w x h (иначе вставлять некуда). */
    fun overlaps(f: Fragment, w: Int, h: Int, ox: Int, oy: Int): Boolean =
        f.w > 0 && f.h > 0 && ox < w && oy < h && ox.toLong() + f.w > 0 && oy.toLong() + f.h > 0

    /**
     * Вставка [f] в слой [px] (w x h) левым верхним углом в [ox], [oy]: поверх существующих пикселей
     * (out = src + dst * (1 - src.a)), часть за краем обрезается. null - фрагмент целиком за краем или ничего не изменилось.
     */
    fun paste(px: ByteArray, off: Int, w: Int, h: Int, f: Fragment, ox: Int, oy: Int): Paste? {
        if (w <= 0 || h <= 0 || off < 0 || off.toLong() + w.toLong() * h * 4 > px.size) return null
        if (f.w <= 0 || f.h <= 0 || f.px.size < f.w * f.h * 4) return null
        val x0 = max(0, ox); val y0 = max(0, oy)
        val x1 = min(w.toLong(), ox.toLong() + f.w).toInt()
        val y1 = min(h.toLong(), oy.toLong() + f.h).toInt()
        if (x1 <= x0 || y1 <= y0) return null
        val rw = x1 - x0; val rh = y1 - y0
        val before = ByteArray(rw * rh * 4)
        for (yy in 0 until rh) System.arraycopy(px, off + ((y0 + yy) * w + x0) * 4, before, yy * rw * 4, rw * 4)
        val after = before.copyOf()
        val mask = ByteArray(w * h)
        var changed = false
        var any = false
        for (yy in 0 until rh) {
            val fy = y0 + yy - oy
            for (xx in 0 until rw) {
                val fx = x0 + xx - ox
                val si = (fy * f.w + fx) * 4
                val sa = ch(f.px, si + 3)
                if (sa == 0 && f.px[si].toInt() == 0 && f.px[si + 1].toInt() == 0 && f.px[si + 2].toInt() == 0) continue
                any = true
                mask[(y0 + yy) * w + x0 + xx] = 1
                val di = (yy * rw + xx) * 4
                val inv = 255 - sa
                for (k in 0..3) {
                    val d = after[di + k].toInt() and 0xFF
                    val v = min(255, ch(f.px, si + k) + (d * inv + 127) / 255)
                    if (v != d) { after[di + k] = v.toByte(); changed = true }
                }
            }
        }
        if (!any || !changed) return null
        val clipped = ox < 0 || oy < 0 || ox.toLong() + f.w > w || oy.toLong() + f.h > h
        return Paste(RasterMath.FillResult(IRect(x0, y0, rw, rh), before, after), mask, clipped)
    }
}
