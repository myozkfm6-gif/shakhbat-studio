package com.vibetoon.domain.raster

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.max

/**
 * 0.4.7: точное уменьшение картинки при импорте (длинная сторона > 2048 px или Import → Resolution Limit).
 *
 * Раньше после грубого шага inSampleSize (степень двойки) картинка доуменьшалась `createScaledBitmap` - билинейно: при
 * сжатии почти вдвое половина исходных пикселей пропускалась (рябь и «лесенки» на мелком тексте и линиях скриншота),
 * а усреднение без premultiplied давало тёмную/светлую кайму на прозрачном крае PNG.
 *
 * Здесь каждый выходной пиксель - среднее по ПЛОЩАДИ его следа в исходнике (дробные веса на границах), цвет
 * усредняется с учётом прозрачности (premultiplied), результат - обычный ARGB (как ждёт `Bitmap.setPixels`).
 * Работает построчно: в памяти только одна исходная строка и одна строка накопителя - картинка 4096 px не копируется
 * в отдельный массив целиком.
 */
object AreaDownscale {

    /** Веса одной оси: для выходного индекса o - исходные индексы [start, start+count) и их доли (сумма = 1). */
    class Axis(val start: IntArray, val count: IntArray, val weights: Array<FloatArray>)

    fun axis(src: Int, dst: Int): Axis {
        require(src > 0 && dst > 0) { "size" }
        val f = src.toDouble() / dst
        val start = IntArray(dst); val count = IntArray(dst)
        val weights = arrayOfNulls<FloatArray>(dst)
        for (o in 0 until dst) {
            val a = o * f; val b = min(src.toDouble(), (o + 1) * f)
            val s0 = floor(a).toInt().coerceIn(0, src - 1)
            val s1 = max(s0 + 1, min(src, ceil(b - 1e-9).toInt()))
            val w = FloatArray(s1 - s0)
            var sum = 0.0
            for (s in s0 until s1) { val c = min(b, s + 1.0) - max(a, s.toDouble()); if (c > 0) { w[s - s0] = c.toFloat(); sum += c } }
            if (sum <= 0.0) { w.fill(0f); w[0] = 1f; sum = 1.0 }
            for (i in w.indices) w[i] = (w[i] / sum).toFloat()
            start[o] = s0; count[o] = s1 - s0; weights[o] = w
        }
        @Suppress("UNCHECKED_CAST")
        return Axis(start, count, weights as Array<FloatArray>)
    }

    /**
     * Уменьшает [sw]×[sh] до [dw]×[dh] (каждая сторона не больше исходной; больше - берётся исходная).
     * [readRow] (y, buf) заполняет buf[0 until sw] строкой y в ARGB (не premultiplied, как `Bitmap.getPixels`);
     * [writeRow] (y, row) получает выходную строку ARGB длиной dw (буфер переиспользуется - копировать, если нужно).
     */
    fun resample(sw: Int, sh: Int, dw0: Int, dh0: Int, readRow: (Int, IntArray) -> Unit, writeRow: (Int, IntArray) -> Unit) {
        val dw = dw0.coerceIn(1, sw); val dh = dh0.coerceIn(1, sh)
        val ax = axis(sw, dw); val ay = axis(sh, dh)
        val src = IntArray(sw)
        var srcY = -1
        val acc = FloatArray(dw * 4)
        val out = IntArray(dw)
        for (oy in 0 until dh) {
            acc.fill(0f)
            val wy = ay.weights[oy]
            for (k in 0 until ay.count[oy]) {
                val sy = ay.start[oy] + k
                if (sy != srcY) { readRow(sy, src); srcY = sy }
                val yw = wy[k]
                for (ox in 0 until dw) {
                    val wx = ax.weights[ox]; val sx0 = ax.start[ox]
                    var a = 0f; var r = 0f; var g = 0f; var b = 0f
                    for (j in 0 until ax.count[ox]) {
                        val c = src[sx0 + j]
                        val ca = (c ushr 24) * wx[j]
                        if (ca == 0f) continue
                        a += ca
                        r += ((c shr 16) and 0xFF) * ca
                        g += ((c shr 8) and 0xFF) * ca
                        b += (c and 0xFF) * ca
                    }
                    val i = ox * 4
                    acc[i] += a * yw; acc[i + 1] += r * yw; acc[i + 2] += g * yw; acc[i + 3] += b * yw
                }
            }
            for (ox in 0 until dw) {
                val i = ox * 4
                val a = acc[i]
                out[ox] = if (a <= 0.5f / 255f) 0 else {
                    val inv = 1f / a
                    (clamp(a) shl 24) or (clamp(acc[i + 1] * inv) shl 16) or (clamp(acc[i + 2] * inv) shl 8) or clamp(acc[i + 3] * inv)
                }
            }
            writeRow(oy, out)
        }
    }

    /** Удобная обёртка для массивов (тесты, маленькие картинки). */
    fun resample(px: IntArray, sw: Int, sh: Int, dw: Int, dh: Int): IntArray {
        val w = dw.coerceIn(1, sw); val h = dh.coerceIn(1, sh)
        val res = IntArray(w * h)
        resample(sw, sh, w, h, { y, buf -> System.arraycopy(px, y * sw, buf, 0, sw) }, { y, row -> System.arraycopy(row, 0, res, y * w, w) })
        return res
    }

    private fun clamp(v: Float): Int = (v + 0.5f).toInt().coerceIn(0, 255)
}
