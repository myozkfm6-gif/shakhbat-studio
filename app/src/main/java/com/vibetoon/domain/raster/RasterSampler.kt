package com.vibetoon.domain.raster

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min

/**
 * 0.4.7: выборка пикселей для запекания трансформаций выделения (двумя пальцами, рамка «Трансформ», ½ и 2×).
 *
 * Раньше поворот и масштаб двумя пальцами брали ближайший пиксель (грубые «лесенки» и «кубики» при увеличении),
 * а рамка - один билинейный отсчёт (при уменьшении пиксели пропускались: «лесенки» и шум). Теперь:
 *  - увеличение и умеренный масштаб - билинейная выборка (плавно, без «кубиков»);
 *  - уменьшение - усреднение по площади: в след выходного пикселя (параллелограмм в исходных пикселях)
 *    кладётся сетка билинейных отсчётов, до [MAX_TAPS] по каждой оси; так же по сплющенной оси при наклоне/искажении.
 * Цвета - premultiplied RGBA, как в слое: усреднение не даёт тёмной каймы у прозрачных краёв PNG.
 * В выборку идут только выделенные пиксели ([mask]); цвет нормируется на их покрытие.
 */
object RasterSampler {
    /** Предел отсчётов по оси: честное усреднение до уменьшения в 8 раз; дальше - всё ещё без пропусков строк. */
    const val MAX_TAPS = 8

    /** Отсчётов по оси для следа длиной [footprint] исходных пикселей на один выходной. */
    fun taps(footprint: Double): Int =
        if (!(footprint > 1.0 + 1e-9) || !footprint.isFinite()) 1 else min(MAX_TAPS, ceil(footprint - 1e-9).toInt())

    /**
     * Отсчёт в точке ([sx], [sy]) исходного слоя (центры пикселей на i + 0.5). ([ax], [ay]) и ([bx], [by]) - сдвиг
     * в исходных пикселях на один выходной пиксель вправо и вниз (якобиан обратного отображения).
     * [out] (4 значения) - premultiplied цвет, нормированный на покрытие выделением. Возвращает среднее покрытие 0..1
     * (0 - рядом нет выделенных пикселей, [out] не годится).
     */
    fun sample(rgba: ByteArray, offset: Int, width: Int, height: Int, mask: ByteArray?,
               sx: Double, sy: Double, ax: Double, ay: Double, bx: Double, by: Double, out: DoubleArray): Double {
        val nx = taps(hypot(ax, ay)); val ny = taps(hypot(bx, by))
        var cover = 0.0
        out[0] = 0.0; out[1] = 0.0; out[2] = 0.0; out[3] = 0.0
        for (j in 0 until ny) for (i in 0 until nx) {
            val fu = if (nx == 1) 0.0 else (i + .5) / nx - .5
            val fv = if (ny == 1) 0.0 else (j + .5) / ny - .5
            val px = sx + ax * fu + bx * fv - .5
            val py = sy + ay * fu + by * fv - .5
            val x0 = floor(px).toInt(); val y0 = floor(py).toInt()
            val fx = px - x0; val fy = py - y0
            for (jj in 0..1) for (ii in 0..1) {
                val qx = x0 + ii; val qy = y0 + jj
                if (qx !in 0 until width || qy !in 0 until height) continue
                if (mask != null && mask[qy * width + qx].toInt() == 0) continue
                val wt = (if (ii == 0) 1 - fx else fx) * (if (jj == 0) 1 - fy else fy)
                if (wt <= 0) continue
                cover += wt
                val k = offset + (qy * width + qx) * 4
                out[0] += wt * (rgba[k].toInt() and 255)
                out[1] += wt * (rgba[k + 1].toInt() and 255)
                out[2] += wt * (rgba[k + 2].toInt() and 255)
                out[3] += wt * (rgba[k + 3].toInt() and 255)
            }
        }
        if (cover <= 0.0) return 0.0
        out[0] /= cover; out[1] /= cover; out[2] /= cover; out[3] /= cover
        return cover / (nx * ny)
    }

    /** Наложение отсчёта [s] (premultiplied, уже нормированного) поверх пикселя [d] массива [dst] (source-over). */
    fun over(dst: ByteArray, d: Int, s: DoubleArray) {
        val sa = s[3].toInt().coerceIn(0, 255); val inv = 255 - sa
        for (c in 0..3) {
            val v = s[c].toInt().coerceIn(0, 255)
            dst[d + c] = min(255, v + (dst[d + c].toInt() and 255) * inv / 255).toByte()
        }
    }

    /**
     * Обратное отображение рамки [TransformBox]: выходная точка (X, Y) -> исходная (в пикселях слоя) и якобиан.
     * [inv] - обратная гомография (выход -> единичный квадрат), [src] - исходная рамка. [res] = sx, sy, ax, ay, bx, by.
     * false - точка вне рамки или вырожденная проекция.
     */
    fun warpAt(inv: DoubleArray, src: IRect, X: Double, Y: Double, res: DoubleArray): Boolean {
        val w = inv[6] * X + inv[7] * Y + inv[8]
        if (w <= 1e-12 || !w.isFinite()) return false
        val u = (inv[0] * X + inv[1] * Y + inv[2]) / w
        val v = (inv[3] * X + inv[4] * Y + inv[5]) / w
        if (u < 0 || u > 1 || v < 0 || v > 1) return false
        res[0] = src.x + u * src.w; res[1] = src.y + v * src.h
        // якобиан: соседние выходные пиксели (+1 по X и по Y) в исходных пикселях
        val wx = w + inv[6]; val wy = w + inv[7]
        if (wx > 1e-12 && wy > 1e-12) {
            res[2] = ((inv[0] * (X + 1) + inv[1] * Y + inv[2]) / wx - u) * src.w
            res[3] = ((inv[3] * (X + 1) + inv[4] * Y + inv[5]) / wx - v) * src.h
            res[4] = ((inv[0] * X + inv[1] * (Y + 1) + inv[2]) / wy - u) * src.w
            res[5] = ((inv[3] * X + inv[4] * (Y + 1) + inv[5]) / wy - v) * src.h
        } else { res[2] = 0.0; res[3] = 0.0; res[4] = 0.0; res[5] = 0.0 }
        return true
    }
}
