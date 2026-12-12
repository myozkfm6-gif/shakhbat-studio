package com.vibetoon.domain.raster

/**
 * 0.4.4: выделение как маска рисования (как в ibisPaint). Пока есть выделение, кисть, ластик, градиент, заливка,
 * лассо-заливка и смазка меняют только пиксели внутри него; мягкий край лассо/овала действует частично.
 *
 * Покрытие - байт на пиксель слоя (0 - снаружи, 255 - внутри), строка 0 - строка 0 слоя. Кисть/ластик/градиент
 * обрезаются на GPU (Renderer::paintSetClip), заливка и смазка - здесь, на CPU, по готовому патчу «до/после».
 */
object SelectionClip {

    /** То, что уходит в GL: ключ выделения, размер слоя, охват x0, y0, x1, y1 (x1/y1 не включены) и покрытие. */
    class Gpu(val key: Long, val w: Int, val h: Int, val bounds: IntArray, val coverage: ByteArray)

    /** Покрытие выделения: мягкое (лассо/овал) как есть, двоичная маска (прямоугольник, палочка) - 0 или 255. */
    fun coverage(mask: ByteArray, soft: ByteArray?): ByteArray =
        if (soft != null && soft.size == mask.size) soft else SelectionEdge.fromBinary(mask)

    /** Маска действует только на слой выделения с тем же размером текстуры (после расширения слоя - нет). */
    fun applies(selId: Int, selW: Int, selH: Int, id: Int, w: Int, h: Int): Boolean =
        selId == id && selW == w && selH == h && w > 0 && h > 0

    /** Охват непрозрачной части покрытия: x0, y0, x1, y1 (x1/y1 не включены) или null, если выделение пустое. */
    fun bounds(cov: ByteArray, w: Int, h: Int): IntArray? {
        if (w <= 0 || h <= 0 || cov.size < w * h) return null
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        for (y in 0 until h) {
            val row = y * w
            var first = -1
            for (x in 0 until w) if (cov[row + x].toInt() != 0) { first = x; break }
            if (first < 0) continue
            var last = first
            for (x in w - 1 downTo first) if (cov[row + x].toInt() != 0) { last = x; break }
            if (first < x0) x0 = first
            if (last > x1) x1 = last
            if (y < y0) y0 = y
            y1 = y
        }
        return if (x1 < 0) null else intArrayOf(x0, y0, x1 + 1, y1 + 1)
    }

    /**
     * Патч «после» с учётом выделения: пиксель = до + (после - до) * покрытие. [before]/[after] - RGBA прямоугольника
     * [r] (по 4 байта на пиксель), [cov] - покрытие всего слоя шириной [layerW]. Входные массивы не меняются.
     */
    fun blend(before: ByteArray, after: ByteArray, r: IRect, cov: ByteArray, layerW: Int): ByteArray {
        val out = after.copyOf()
        for (yy in 0 until r.h) {
            val crow = (r.y + yy) * layerW + r.x
            val prow = yy * r.w * 4
            for (xx in 0 until r.w) {
                val c = cov[crow + xx].toInt() and 0xFF
                if (c == 255) continue
                val o = prow + xx * 4
                if (c == 0) { out[o] = before[o]; out[o + 1] = before[o + 1]; out[o + 2] = before[o + 2]; out[o + 3] = before[o + 3]; continue }
                for (k in 0 until 4) {
                    val b = before[o + k].toInt() and 0xFF
                    val a = after[o + k].toInt() and 0xFF
                    out[o + k] = (b + ((a - b) * c + (if (a >= b) 127 else -127)) / 255).coerceIn(0, 255).toByte()
                }
            }
        }
        return out
    }

    /**
     * Готовая правка (заливка) внутри выделения: патч смешивается с покрытием и обрезается до изменившихся пикселей.
     * null - вся правка оказалась за выделением (в Undo нечего записывать).
     */
    fun clipResult(res: RasterMath.FillResult, cov: ByteArray, layerW: Int): RasterMath.FillResult? {
        val r = res.rect
        val after = blend(res.before, res.after, r, cov, layerW)
        return trim(r, res.before, after)
    }

    /** Прямоугольник, где [after] отличается от [before]; патчи обрезаются под него. null - отличий нет. */
    fun trim(r: IRect, before: ByteArray, after: ByteArray): RasterMath.FillResult? {
        var x0 = r.w; var y0 = r.h; var x1 = -1; var y1 = -1
        for (yy in 0 until r.h) {
            val row = yy * r.w * 4
            for (xx in 0 until r.w) {
                val o = row + xx * 4
                if (before[o] != after[o] || before[o + 1] != after[o + 1] || before[o + 2] != after[o + 2] || before[o + 3] != after[o + 3]) {
                    if (xx < x0) x0 = xx
                    if (xx > x1) x1 = xx
                    if (yy < y0) y0 = yy
                    y1 = yy
                }
            }
        }
        if (x1 < 0) return null
        if (x0 == 0 && y0 == 0 && x1 == r.w - 1 && y1 == r.h - 1) return RasterMath.FillResult(r, before, after)
        val nw = x1 - x0 + 1; val nh = y1 - y0 + 1
        val nb = ByteArray(nw * nh * 4); val na = ByteArray(nw * nh * 4)
        for (yy in 0 until nh) {
            val src = ((y0 + yy) * r.w + x0) * 4
            System.arraycopy(before, src, nb, yy * nw * 4, nw * 4)
            System.arraycopy(after, src, na, yy * nw * 4, nw * 4)
        }
        return RasterMath.FillResult(IRect(r.x + x0, r.y + y0, nw, nh), nb, na)
    }

    /** Заливка выделения поверх холста - только с инструментом «Выделение»; при рисовании - лишь контур (цвет штриха не искажается). */
    fun showFill(selectToolOn: Boolean): Boolean = selectToolOn

    /** Нужно ли расширять буфер слоя под штрих: при выделении на слое - нет, кисть всё равно не выйдет за него. */
    fun growNeeded(clipActive: Boolean): Boolean = !clipActive
}
