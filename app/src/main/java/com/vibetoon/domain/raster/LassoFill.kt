package com.vibetoon.domain.raster

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * 0.3.0: инструмент рисования «Лассо-заливка» (как Lasso Fill в Krita): контур, нарисованный пальцем или пером,
 * при отпускании замыкается и заливается текущим цветом (или стирает область). Это рисование, а не выделение:
 * результат - обычная правка пикселей слоя (Undo/Redo, сохранение - как у заливки).
 *
 * Растеризация - сканирующие строки с правилом ненулевой обмотки (петли и самопересечения закрашиваются целиком,
 * без «дыр» на перекрытиях), сглаживание - [SS]×[SS] подвыборок на пиксель по вертикали и точное покрытие по
 * горизонтали. Точки контура - в пикселях слоя (камера, зум, поворот, отражение холста и режим левши уже учтены
 * при переводе касаний в слой).
 */
object LassoFill {
    const val SS = 4
    const val MAX_POINTS = 20_000
    /** Покрытие меньше этого (px слоя) - случайное касание, а не контур. */
    const val MIN_AREA = 2f

    enum class Rule { NONZERO, EVEN_ODD }

    /** Покрытие 0..255 в прямоугольнике слоя (x, y, w, h). */
    class Coverage(val x: Int, val y: Int, val w: Int, val h: Int, val a: ByteArray)

    /** Точки без NaN/бесконечностей и без повторов ближе [minStep] px; не больше [MAX_POINTS]. */
    fun clean(pts: FloatArray, minStep: Float = 0.35f): FloatArray {
        val out = ArrayList<Float>(min(pts.size, MAX_POINTS * 2))
        var i = 0
        while (i + 1 < pts.size && out.size < MAX_POINTS * 2) {
            val x = pts[i]; val y = pts[i + 1]; i += 2
            if (!x.isFinite() || !y.isFinite()) continue
            val n = out.size
            if (n >= 2 && kotlin.math.abs(x - out[n - 2]) < minStep && kotlin.math.abs(y - out[n - 1]) < minStep) continue
            out += x; out += y
        }
        return out.toFloatArray()
    }

    /** Площадь замкнутого контура (по модулю, формула шнуровки). */
    fun area(pts: FloatArray): Float {
        val n = pts.size / 2
        if (n < 3) return 0f
        var s = 0.0
        for (k in 0 until n) {
            val j = (k + 1) % n
            s += pts[k * 2].toDouble() * pts[j * 2 + 1] - pts[j * 2].toDouble() * pts[k * 2 + 1]
        }
        return (kotlin.math.abs(s) / 2).toFloat()
    }

    /**
     * Сглаженная маска замкнутого контура [pts] (x0, y0, x1, y1, …; последняя точка соединяется с первой) в слое
     * [w]×[h]. null - контур вырожден (меньше 3 точек, нулевая площадь) или целиком вне слоя.
     */
    fun coverage(pts: FloatArray, w: Int, h: Int, rule: Rule = Rule.NONZERO, ss: Int = SS): Coverage? {
        if (w <= 0 || h <= 0 || ss <= 0) return null
        val p = clean(pts)
        val n = p.size / 2
        // площадь по шнуровке не годится как проверка: у «восьмёрки» петли гасят друг друга; пустой контур отсеется ниже
        if (n < 3) return null
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        for (k in 0 until n) { val x = p[k * 2]; val y = p[k * 2 + 1]; minX = min(minX, x); maxX = max(maxX, x); minY = min(minY, y); maxY = max(maxY, y) }
        val bx0 = max(0, floor(minX).toInt()); val by0 = max(0, floor(minY).toInt())
        val bx1 = min(w, ceil(maxX).toInt()); val by1 = min(h, ceil(maxY).toInt())
        if (bx1 <= bx0 || by1 <= by0) return null
        val bw = bx1 - bx0; val bh = by1 - by0
        // рёбра: (x0, y0, x1, y1, dir), y0 < y1; горизонтальные не участвуют
        val ex0 = FloatArray(n); val ey0 = FloatArray(n); val ex1 = FloatArray(n); val ey1 = FloatArray(n); val dir = IntArray(n)
        var m = 0
        for (k in 0 until n) {
            val j = (k + 1) % n
            val ax = p[k * 2]; val ay = p[k * 2 + 1]; val bxp = p[j * 2]; val byp = p[j * 2 + 1]
            if (ay == byp) continue
            if (ay < byp) { ex0[m] = ax; ey0[m] = ay; ex1[m] = bxp; ey1[m] = byp; dir[m] = 1 }
            else { ex0[m] = bxp; ey0[m] = byp; ex1[m] = ax; ey1[m] = ay; dir[m] = -1 }
            m++
        }
        // рёбра по началу - активный список растёт и убывает по строкам
        val order = (0 until m).sortedBy { ey0[it] }.toIntArray()
        var next = 0
        val active = ArrayList<Int>()
        val acc = FloatArray(bw * bh)
        val xs = FloatArray(m); val ds = IntArray(m)
        val idx = IntArray(m)
        val inv = 1f / ss
        for (row in 0 until bh) {
            for (sub in 0 until ss) {
                val sy = by0 + row + (sub + 0.5f) * inv
                while (next < m && ey0[order[next]] <= sy) { active += order[next]; next++ }
                active.removeAll { ey1[it] <= sy }
                var c = 0
                for (e in active) {
                    if (ey0[e] > sy) continue
                    val t = (sy - ey0[e]) / (ey1[e] - ey0[e])
                    xs[c] = ex0[e] + (ex1[e] - ex0[e]) * t; ds[c] = dir[e]; idx[c] = c; c++
                }
                if (c < 2) continue
                // сортировка пересечений по x (вставками: обычно их мало)
                for (a in 1 until c) { val v = idx[a]; var b = a - 1; while (b >= 0 && xs[idx[b]] > xs[v]) { idx[b + 1] = idx[b]; b-- }; idx[b + 1] = v }
                var wind = 0
                for (q in 0 until c - 1) {
                    wind += ds[idx[q]]
                    val inside = if (rule == Rule.NONZERO) wind != 0 else (wind and 1) != 0
                    if (!inside) continue
                    span(acc, row * bw, bx0, bw, xs[idx[q]], xs[idx[q + 1]], inv)
                }
            }
        }
        // случайное касание (почти нулевое покрытие) - не контур
        if (acc.sum() < MIN_AREA) return null
        val out = ByteArray(bw * bh)
        var any = false
        for (i in acc.indices) {
            val v = (acc[i] * 255f + 0.5f).toInt().coerceIn(0, 255)
            if (v > 0) any = true
            out[i] = v.toByte()
        }
        return if (any) Coverage(bx0, by0, bw, bh, out) else null
    }

    /** Точное горизонтальное покрытие отрезка [xa, xb) одной подстроки весом [weight]. */
    private fun span(acc: FloatArray, rowOff: Int, bx0: Int, bw: Int, xa: Float, xb: Float, weight: Float) {
        val a = max(xa, bx0.toFloat()); val b = min(xb, (bx0 + bw).toFloat())
        if (b <= a) return
        val ia = floor(a).toInt(); val ib = floor(b).toInt()
        if (ia == ib) { acc[rowOff + ia - bx0] += (b - a) * weight; return }
        acc[rowOff + ia - bx0] += (ia + 1 - a) * weight
        for (x in ia + 1 until min(ib, bx0 + bw)) acc[rowOff + x - bx0] += weight
        if (ib < bx0 + bw) acc[rowOff + ib - bx0] += (b - ib) * weight
    }

    /**
     * Наложение на пиксели слоя [px] (RGBA, premultiplied, со смещением [off]) размером [w]×[h]:
     *  - обычный режим - цвет [colorArgb] (straight ARGB) с непрозрачностью [opacity] поверх (source-over);
     *  - [erase] - стирание (альфа уменьшается на покрытие × непрозрачность);
     *  - [alphaLock] - только по непрозрачным пикселям, альфа слоя не меняется;
     *  - [selection] - маска выделения слоя (0 - вне, не 0 - внутри): заливка не выходит за неё.
     * null - ничего не изменилось (например, стирание пустого места).
     */
    fun apply(
        px: ByteArray, off: Int, w: Int, h: Int, cov: Coverage, colorArgb: Int, opacity: Float,
        erase: Boolean = false, alphaLock: Boolean = false, selection: ByteArray? = null,
        /** 0.3.9: покрытие мягкого края выделения 0..255 (вместо двоичной [selection]); null - только [selection]. */
        selectionCoverage: ByteArray? = null
    ): RasterMath.FillResult? {
        val op = if (opacity.isNaN()) 0f else opacity.coerceIn(0f, 1f)
        if (op <= 0f) return null
        if (erase && alphaLock) return null   // как у кисти: ластик при замке альфы ничего не делает
        val x0 = max(0, cov.x); val y0 = max(0, cov.y)
        val x1 = min(w, cov.x + cov.w); val y1 = min(h, cov.y + cov.h)
        if (x1 <= x0 || y1 <= y0) return null
        if (px.size < off + w * h * 4) return null
        val rw = x1 - x0; val rh = y1 - y0
        val before = ByteArray(rw * rh * 4); val after = ByteArray(rw * rh * 4)
        val ca = ((colorArgb ushr 24) and 0xFF) / 255f
        val cr = ((colorArgb shr 16) and 0xFF) / 255f; val cg = ((colorArgb shr 8) and 0xFF) / 255f; val cb = (colorArgb and 0xFF) / 255f
        val soft = selectionCoverage?.takeIf { it.size >= w * h }
        val useSel = soft == null && selection != null && selection.size >= w * h
        var changed = false
        for (yy in 0 until rh) for (xx in 0 until rw) {
            val lx = x0 + xx; val ly = y0 + yy
            val si = off + (ly * w + lx) * 4
            val di = (yy * rw + xx) * 4
            for (c in 0..3) { before[di + c] = px[si + c]; after[di + c] = px[si + c] }
            if (useSel && selection!![ly * w + lx].toInt() == 0) continue
            val edge = if (soft != null) (soft[ly * w + lx].toInt() and 0xFF) / 255f else 1f
            if (edge <= 0f) continue
            val k = (cov.a[(ly - cov.y) * cov.w + (lx - cov.x)].toInt() and 0xFF) / 255f * op * edge
            if (k <= 0f) continue
            val dr = (px[si].toInt() and 0xFF) / 255f; val dg = (px[si + 1].toInt() and 0xFF) / 255f
            val db = (px[si + 2].toInt() and 0xFF) / 255f; val da = (px[si + 3].toInt() and 0xFF) / 255f
            var r: Float; var g: Float; var b: Float; var a: Float
            when {
                erase -> { val f = 1f - k; r = dr * f; g = dg * f; b = db * f; a = da * f }
                alphaLock -> {
                    // цвет кисти поверх, но в пределах существующей альфы
                    val s = k * ca
                    r = dr + (cr * da - dr) * s; g = dg + (cg * da - dg) * s; b = db + (cb * da - db) * s; a = da
                }
                else -> {
                    val sa = k * ca
                    r = cr * sa + dr * (1f - sa); g = cg * sa + dg * (1f - sa); b = cb * sa + db * (1f - sa); a = sa + da * (1f - sa)
                }
            }
            after[di] = (r * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
            after[di + 1] = (g * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
            after[di + 2] = (b * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
            after[di + 3] = (a * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
            if (!changed) for (c in 0..3) if (before[di + c] != after[di + c]) { changed = true; break }
        }
        return if (changed) RasterMath.FillResult(IRect(x0, y0, rw, rh), before, after) else null
    }
}
