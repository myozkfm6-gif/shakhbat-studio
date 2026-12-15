package com.vibetoon.domain.raster

import kotlin.math.abs
import kotlin.math.floor

/**
 * 0.7.3: заливка по контуру другого слоя (как «Слой-образец» в ibisPaint): контур берётся с выбранного слоя линий,
 * цвет ложится на активный слой. Слой контура только читается - его пиксели не меняются, Undo/Redo - одна правка
 * активного слоя (commitRaster). Пиксели активного слоя барьером не служат: старую заливку можно перекрасить, а
 * линия и цвет не смешиваются в одном слое.
 *
 * Слои могут лежать по-разному (другой размер текстуры, сдвиг, поворот, масштаб): контур переводится в пиксели
 * активного слоя через их рамки на холсте ([mapping]) - ближайший пиксель, так линия не размывается и порог работает
 * как на одном слое. Зум и поворот вида на это не влияют (всё в координатах холста). Чистые функции - unit-тесты.
 *
 * Рамка слоя (quad) - 4 угла на холсте: (0,0), (1,0), (1,1), (0,1) текстуры, по 2 числа (как SceneData.texQuad).
 */
object FillReference {
    /** Режимы образца заливки ([com.vibetoon.ui.FillParams]): «Все слои», «Этот слой», «Слой контура». */
    const val SOURCE_ALL = 0; const val SOURCE_THIS = 1; const val SOURCE_LAYER = 2

    /** Слои совпадают пиксель в пиксель (тот же размер и рамка) - контур читается как есть, без пересчёта. */
    fun sameSpace(tw: Int, th: Int, tq: FloatArray?, rw: Int, rh: Int, rq: FloatArray?): Boolean =
        tw == rw && th == rh && FragmentClipboard.sameQuad(tq, rq, 0.5f)

    /**
     * Аффинное отображение пикселя активного слоя (x, y) -> пиксель слоя контура: 6 чисел [a, b, c, d, e, f],
     * rx = a*x + b*y + c, ry = d*x + e*y + f (центры пикселей - +0.5). null - рамка вырождена (нулевая площадь) или NaN.
     * Рамки - параллелограммы (сдвиг, поворот, масштаб, наклон); у перспективы берутся три угла.
     */
    fun mapping(tw: Int, th: Int, tq: FloatArray, rw: Int, rh: Int, rq: FloatArray): FloatArray? {
        if (tw <= 0 || th <= 0 || rw <= 0 || rh <= 0 || tq.size < 8 || rq.size < 8) return null
        if ((0 until 8).any { !tq[it].isFinite() || !rq[it].isFinite() }) return null
        // активный слой: холст = T0 + Tu * x/tw + Tv * y/th
        val tux = (tq[2] - tq[0]) / tw; val tuy = (tq[3] - tq[1]) / tw
        val tvx = (tq[6] - tq[0]) / th; val tvy = (tq[7] - tq[1]) / th
        // слой контура: холст = R0 + Ru * s/rw + Rv * t/rh  ->  (s, t) = M^-1 (холст - R0)
        val rux = (rq[2] - rq[0]) / rw; val ruy = (rq[3] - rq[1]) / rw
        val rvx = (rq[6] - rq[0]) / rh; val rvy = (rq[7] - rq[1]) / rh
        val det = rux * rvy - rvx * ruy
        if (abs(det) < 1e-9f || !det.isFinite()) return null
        val i00 = rvy / det; val i01 = -rvx / det; val i10 = -ruy / det; val i11 = rux / det
        val ox = tq[0] - rq[0]; val oy = tq[1] - rq[1]
        val out = floatArrayOf(
            i00 * tux + i01 * tuy, i00 * tvx + i01 * tvy, i00 * ox + i01 * oy,
            i10 * tux + i11 * tuy, i10 * tvx + i11 * tvy, i10 * ox + i11 * oy
        )
        return if (out.all { it.isFinite() }) out else null
    }

    /**
     * Пиксели слоя контура [src] ([off] - смещение первого пикселя, [rw] x [rh]) в пикселях активного слоя [tw] x [th]
     * по [m] ([mapping]): ближайший пиксель, за пределами слоя контура - прозрачно. RGBA по 4 байта, без заголовка.
     */
    fun resample(src: ByteArray, off: Int, rw: Int, rh: Int, tw: Int, th: Int, m: FloatArray): ByteArray {
        val out = ByteArray(tw * th * 4)
        if (m.size < 6 || off < 0 || off.toLong() + rw.toLong() * rh * 4 > src.size) return out
        for (y in 0 until th) {
            val cy = y + 0.5f
            var rx = m[0] * 0.5f + m[1] * cy + m[2]
            var ry = m[3] * 0.5f + m[4] * cy + m[5]
            var o = y * tw * 4
            for (x in 0 until tw) {
                val sx = floor(rx).toInt(); val sy = floor(ry).toInt()
                if (sx in 0 until rw && sy in 0 until rh) {
                    val i = off + (sy * rw + sx) * 4
                    out[o] = src[i]; out[o + 1] = src[i + 1]; out[o + 2] = src[i + 2]; out[o + 3] = src[i + 3]
                }
                rx += m[0]; ry += m[3]; o += 4
            }
        }
        return out
    }

    /** Пиксель активного слоя (x, y) попадает внутрь слоя контура (иначе там контура нет - касание мимо линий). */
    fun inside(x: Int, y: Int, rw: Int, rh: Int, m: FloatArray): Boolean {
        val rx = m[0] * (x + 0.5f) + m[1] * (y + 0.5f) + m[2]
        val ry = m[3] * (x + 0.5f) + m[4] * (y + 0.5f) + m[5]
        return rx >= 0f && ry >= 0f && rx < rw && ry < rh
    }

    /**
     * Барьер заливки по слою контура: 1 - пиксель линии (непохож на цвет слоя контура в точке касания больше [threshold]).
     * [ref] - пиксели слоя контура уже в пикселях активного слоя (sameSpace или [resample]).
     */
    fun barrier(ref: ByteArray, off: Int, w: Int, h: Int, sx: Int, sy: Int, threshold: Int): ByteArray {
        val lines = ByteArray(w * h)
        RasterMath.addBarrier(lines, ref, off, w, h, sx, sy, threshold)
        return lines
    }
}
