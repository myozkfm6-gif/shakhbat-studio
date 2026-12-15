package com.vibetoon.domain.raster

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * 0.3.9: сглаженный край выделения (лассо и овал).
 *
 * Раньше маска была двоичной (центр пикселя внутри/снаружи), а контур рисовался «шагающими» пикселями уменьшенной
 * копии маски - на экране получалась лесенка. Теперь:
 *  - [coverage] - покрытие 0..255 каждого пикселя (аналитически по горизонтали, 4 подстроки по вертикали, как у
 *    лассо-заливки). Двоичная маска для переносов/трансформаций = покрытие не меньше половины ([binary]) - их логика
 *    не меняется;
 *  - заливка, «Очистить» и отделение в новый слой учитывают покрытие: край мягкий ровно на 1 px, остальное изображение
 *    не размывается;
 *  - контур на экране - векторные линии (marching squares по покрытию, [outline]), заливка маски - плавная
 *    ([overlayAlpha], масштабируется с билинейной фильтрацией).
 */
object SelectionEdge {
    /** Наибольшая сторона сетки контура/заливки на экране: дешёвый пересчёт и плавный край при любом зуме. */
    const val OVERLAY_MAX = 512
    const val HALF = 128

    /** Покрытие замкнутого контура [pts] (x0, y0, x1, y1, … в пикселях слоя) на весь слой [w]×[h]; правило чёт-нечет как у polygonMask. */
    fun coverage(w: Int, h: Int, pts: FloatArray): ByteArray? {
        if (w <= 0 || h <= 0 || w.toLong() * h > Int.MAX_VALUE) return null
        val c = LassoFill.coverage(pts, w, h, LassoFill.Rule.EVEN_ODD) ?: return null
        val out = ByteArray(w * h)
        for (y in 0 until c.h) System.arraycopy(c.a, y * c.w, out, (c.y + y) * w + c.x, c.w)
        return out
    }

    /** Покрытие овала, вписанного в прямоугольник (x0, y0)-(x1, y1); [segments] - точность многоугольника. */
    fun ovalCoverage(w: Int, h: Int, x0: Float, y0: Float, x1: Float, y1: Float, segments: Int = 0): ByteArray? {
        val cx = (x0 + x1) / 2f; val cy = (y0 + y1) / 2f
        val rx = kotlin.math.abs(x1 - x0) / 2f; val ry = kotlin.math.abs(y1 - y0) / 2f
        if (rx < 0.5f || ry < 0.5f) return null
        val n = if (segments > 0) segments else (ceil(max(rx, ry).toDouble() * 0.75).toInt()).coerceIn(48, 2048)
        val pts = FloatArray(n * 2)
        for (i in 0 until n) {
            val t = 2.0 * Math.PI * i / n
            pts[i * 2] = (cx + rx * kotlin.math.cos(t)).toFloat(); pts[i * 2 + 1] = (cy + ry * kotlin.math.sin(t)).toFloat()
        }
        return coverage(w, h, pts)
    }

    /** Двоичная маска 0/1 из покрытия (не меньше половины пикселя - выделено). */
    fun binary(cov: ByteArray): ByteArray = ByteArray(cov.size) { if ((cov[it].toInt() and 0xFF) >= HALF) 1 else 0 }

    /** Покрытие из двоичной маски (0 или 255). */
    fun fromBinary(mask: ByteArray): ByteArray = ByteArray(mask.size) { if (mask[it].toInt() != 0) -1 else 0 }

    /** Сочетание мягких масок (одного размера): добавить - максимум, вычесть - a·(1-b), пересечь - минимум. */
    fun combine(old: ByteArray?, new: ByteArray, op: SelectionOps.Combine): ByteArray {
        if (old == null || old.size != new.size) return when (op) {
            SelectionOps.Combine.REPLACE, SelectionOps.Combine.ADD -> new.copyOf()
            SelectionOps.Combine.SUBTRACT, SelectionOps.Combine.INTERSECT -> ByteArray(new.size)
        }
        return ByteArray(new.size) { i ->
            val a = old[i].toInt() and 0xFF; val b = new[i].toInt() and 0xFF
            when (op) {
                SelectionOps.Combine.REPLACE -> b
                SelectionOps.Combine.ADD -> max(a, b)
                SelectionOps.Combine.SUBTRACT -> (a * (255 - b) + 127) / 255
                SelectionOps.Combine.INTERSECT -> min(a, b)
            }.toByte()
        }
    }

    fun invert(cov: ByteArray): ByteArray = ByteArray(cov.size) { (255 - (cov[it].toInt() and 0xFF)).toByte() }

    /** Границы ненулевого покрытия; null - пусто. */
    fun bounds(cov: ByteArray, w: Int, h: Int): IRect? = RasterMath.bounds(cov, w, h)

    /**
     * «Очистить» с мягким краем: пиксель умножается на (1 - покрытие). Премультиплированные каналы масштабируются вместе
     * с альфой - цвет края не темнеет. null - ничего не изменилось.
     */
    fun clearSoft(px: ByteArray, off: Int, w: Int, h: Int, cov: ByteArray): RasterMath.FillResult? {
        if (w <= 0 || h <= 0 || cov.size < w * h || off < 0 || off.toLong() + w.toLong() * h * 4 > px.size) return null
        val b = bounds(cov, w, h) ?: return null
        val rowBytes = b.w * 4
        val before = ByteArray(b.w * b.h * 4)
        for (yy in 0 until b.h) System.arraycopy(px, off + ((b.y + yy) * w + b.x) * 4, before, yy * rowBytes, rowBytes)
        val after = before.copyOf()
        var changed = false
        // 0.3.9 perf: строки копируются целиком, меняются только пиксели под выделением; полное покрытие - сразу ноль
        for (yy in 0 until b.h) {
            val rowCov = (b.y + yy) * w + b.x
            val rowOut = yy * rowBytes
            for (xx in 0 until b.w) {
                val cv = cov[rowCov + xx].toInt() and 0xFF
                if (cv == 0) continue
                val di = rowOut + xx * 4
                if (cv == 255) {
                    if (after[di].toInt() or after[di + 1].toInt() or after[di + 2].toInt() or after[di + 3].toInt() != 0) {
                        after[di] = 0; after[di + 1] = 0; after[di + 2] = 0; after[di + 3] = 0; changed = true
                    }
                    continue
                }
                val keep = 255 - cv
                for (c in 0..3) {
                    val v = after[di + c].toInt() and 0xFF
                    if (v == 0) continue
                    val nv = (v * keep + 127) / 255
                    if (nv != v) { after[di + c] = nv.toByte(); changed = true }
                }
            }
        }
        return if (changed) RasterMath.FillResult(IRect(b.x, b.y, b.w, b.h), before, after) else null
    }

    // ---- экран: плавная заливка и векторный контур ----

    /** Сетка покрытия для экрана: усреднение блоков step×step (0..1). */
    class Grid(val w: Int, val h: Int, val step: Int, val v: FloatArray)

    /** [mask] - двоичная маска, [soft] - покрытие (или null). Сетка не больше [maxSide] по стороне. */
    fun grid(mask: ByteArray, soft: ByteArray?, w: Int, h: Int, maxSide: Int = OVERLAY_MAX): Grid? {
        if (w <= 0 || h <= 0 || mask.size < w * h) return null
        val step = max(1, ceil(max(w, h).toDouble() / maxSide).toInt())
        val gw = (w + step - 1) / step; val gh = (h + step - 1) / step
        val sum = FloatArray(gw * gh); val cnt = IntArray(gw * gh)
        val useSoft = soft != null && soft.size >= w * h
        var selected = 0L
        for (y in 0 until h) {
            val gy = y / step
            for (x in 0 until w) {
                val i = y * w + x
                val c = if (useSoft) (soft!![i].toInt() and 0xFF) / 255f else if (mask[i].toInt() != 0) 1f else 0f
                val g = gy * gw + x / step
                sum[g] += c; cnt[g]++
                if (mask[i].toInt() != 0) selected++
            }
        }
        val v = FloatArray(gw * gh) { if (cnt[it] == 0) 0f else sum[it] / cnt[it] }
        // 0.8.1: мелкое выделение на большом слое (глаз на рисунке 4096²) усреднением блоков step×step падало ниже 0.5 -
        // контур и заливка пропадали, выделение казалось несработавшим. У мелкого выделения блок с выделенными пикселями
        // поднимается до [SMALL_LEVEL]; крупные выделения не меняются.
        if (step > 1 && selected in 1 until smallLimit(step)) {
            for (y in 0 until h) {
                val row = (y / step) * gw
                for (x in 0 until w) if (mask[y * w + x].toInt() != 0) { val g = row + x / step; if (v[g] < SMALL_LEVEL) v[g] = SMALL_LEVEL }
            }
        }
        return Grid(gw, gh, step, v)
    }

    /** 0.8.1: уровень блока мелкого выделения в сетке экрана (выше порога контура 0.5). */
    const val SMALL_LEVEL = 0.6f

    /** 0.8.1: «мелкое» выделение - меньше (12 блоков)² выделенных пикселей. */
    fun smallLimit(step: Int): Long = (step * 12L) * (step * 12L)

    /** Альфа заливки (ARGB) по сетке: [argb] с альфой, умноженной на покрытие. */
    fun overlayPixels(g: Grid, argb: Int): IntArray {
        val a = (argb ushr 24) and 0xFF; val rgb = argb and 0xFFFFFF
        return IntArray(g.w * g.h) { i -> val k = (a * g.v[i] + 0.5f).toInt().coerceIn(0, 255); if (k == 0) 0 else (k shl 24) or rgb }
    }

    /**
     * Контур уровня 0.5 сетки [g] (marching squares с линейной интерполяцией) - замкнутые/открытые ломаные в пикселях
     * слоя: x0, y0, x1, y1, … Значение сетки (i, j) стоит в центре своего блока. За краем сетки - ноль: контур замыкается.
     */
    fun outline(g: Grid, level: Float = 0.5f): List<FloatArray> {
        val gw = g.w + 2; val gh = g.h + 2   // кольцо нулей вокруг
        fun at(i: Int, j: Int): Float { val x = i - 1; val y = j - 1; return if (x < 0 || y < 0 || x >= g.w || y >= g.h) 0f else g.v[y * g.w + x] }
        // ребро: горизонтальное (i,j)-(i+1,j) = 2*(j*gw+i), вертикальное (i,j)-(i,j+1) = 2*(j*gw+i)+1
        val px = HashMap<Int, FloatArray>()
        fun point(e: Int): FloatArray = px.getOrPut(e) {
            val base = e / 2; val i = base % gw; val j = base / gw
            val a = at(i, j)
            val (i2, j2) = if (e % 2 == 0) (i + 1) to j else i to (j + 1)
            val b = at(i2, j2)
            val t = if (a == b) 0.5f else ((level - a) / (b - a)).coerceIn(0f, 1f)
            val gx = i + (i2 - i) * t - 1 + 0.5f; val gy = j + (j2 - j) * t - 1 + 0.5f
            floatArrayOf(gx * g.step, gy * g.step)
        }
        val next = HashMap<Int, Int>(); val prev = HashMap<Int, Int>()
        fun seg(a: Int, b: Int) { next[a] = b; prev[b] = a }
        for (j in 0 until gh - 1) for (i in 0 until gw - 1) {
            val v0 = at(i, j); val v1 = at(i + 1, j); val v2 = at(i + 1, j + 1); val v3 = at(i, j + 1)
            val c = (if (v0 >= level) 1 else 0) or (if (v1 >= level) 2 else 0) or (if (v2 >= level) 4 else 0) or (if (v3 >= level) 8 else 0)
            if (c == 0 || c == 15) continue
            val top = 2 * (j * gw + i); val bottom = 2 * ((j + 1) * gw + i)
            val left = 2 * (j * gw + i) + 1; val right = 2 * (j * gw + i + 1) + 1
            // обход: выделенное слева от направления (по часовой на экране с осью y вниз)
            when (c) {
                1 -> seg(left, top); 2 -> seg(top, right); 3 -> seg(left, right); 4 -> seg(right, bottom)
                5 -> if ((v0 + v1 + v2 + v3) / 4f >= level) { seg(left, bottom); seg(right, top) } else { seg(left, top); seg(right, bottom) }
                6 -> seg(top, bottom); 7 -> seg(left, bottom); 8 -> seg(bottom, left); 9 -> seg(bottom, top)
                10 -> if ((v0 + v1 + v2 + v3) / 4f >= level) { seg(top, left); seg(bottom, right) } else { seg(top, right); seg(bottom, left) }
                11 -> seg(bottom, right); 12 -> seg(right, left); 13 -> seg(right, top); 14 -> seg(top, left)
            }
        }
        val out = ArrayList<FloatArray>()
        val used = HashSet<Int>()
        fun walk(start: Int) {
            val pts = ArrayList<Float>()
            var e = start
            var guard = 0
            while (guard++ <= next.size + 1) {
                val p = point(e); pts += p[0]; pts += p[1]
                if (!used.add(e)) break
                e = next[e] ?: break
                if (e == start) { val q = point(e); pts += q[0]; pts += q[1]; break }
            }
            if (pts.size >= 4) out += pts.toFloatArray()
        }
        // сначала открытые цепочки (начало без предшественника), затем замкнутые
        for (s in next.keys) if (s !in prev && s !in used) walk(s)
        for (s in next.keys) if (s !in used) walk(s)
        return out
    }

    /** Общее число точек контура (для бюджета отрисовки). */
    fun pointCount(lines: List<FloatArray>): Int = lines.sumOf { it.size / 2 }
}
