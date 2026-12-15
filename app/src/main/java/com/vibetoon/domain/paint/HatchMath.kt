package com.vibetoon.domain.paint

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 0.8.20: модель на CPU «ленты» связанных штампов - штриховок «═», «║», перекрёстной и сухого маркера (render/Paint.cpp:
 * kDabVert при uLink = 1, ribbonPattern и ветка uLink == 1 в kDabFrag; render/BrushExtPolicy.h: chainPairs). Формулы
 * совпадают строка в строку - менять вместе.
 *
 * Как рисуется: соседние штампы одного штриха соединяются куском ленты - четырёхугольником между сечениями штампов по
 * их нормали (полуширина r * roundness + 1.5). Соседние куски делят сечение, поэтому лента цельная: без отдельных
 * «картинок», наложений и разрывов, и изгибается вместе с траекторией. Узор задаётся в координатах штриха: u - путь от
 * начала штриха (поле [DabStroker.ARC]), v - смещение поперёк. Шаг узора идёт по длине пути, а не по штампам.
 *
 * 0.8.19 рисовал каждый штамп отдельным квадом со своим кусочком узора (отрезок «от середины до середины соседей») -
 * на изгибах и при быстром пере это читалось как повторяющиеся штампы.
 *
 * 0.8.21 (по образцу Krita): размер узора - от радиуса кисти (на большой кисти не тонкие «волоски» через 8 px), на
 * линиях и сетке нет фактуры; «═» - 6 плотных линий; «║» - плотные прямоугольники с мягкими светлыми пятнами; внутри
 * крутого поворота часть ленты за центром поворота не рисуется (линии сходятся, а не перекрещиваются в кашу).
 */
object HatchMath {
    /** Шаг штампов радиуса [r] при базовом интервале [base] - как [BrushMath.effectiveSpacing] у штриховщика. */
    fun step(r: Float, base: Float): Float {
        val rr = max(r, 0.5f)
        return max(2f * rr * (base * (1f + rr / 300f)).coerceIn(base, max(base, 0.4f)), 1f)
    }

    /** Полуширина ленты (px) у штампа радиуса [r] при сплющенности [roundness] - вершинный шейдер. */
    fun halfWidth(r: Float, roundness: Float): Float = max(r, 0.5f) * max(roundness, 0.05f) + 1.5f

    /** Полуширина узора (px) - vStrip.z шейдера: без запаса 1.5 px на сглаживание края ленты. */
    fun patternHalf(r: Float, roundness: Float): Float = max(r, 0.5f) * max(roundness, 0.05f)

    /**
     * 0.8.21: период узора P (px) - от радиуса кисти без нажима [brushR] (постоянный по штриху), при неизвестном радиусе
     * ([brushR] = 0) - от полуширины [hw] в точке. P = 2/5 полуширины при масштабе зерна 1.
     */
    fun period(brushR: Float, roundness: Float, grainScale: Float, hw: Float = 0f): Float {
        val base = if (brushR > 0f) brushR * max(roundness, 0.05f) else hw
        return max(2f * base * grainScale / 5f, 2f)
    }

    /** Шаг прямоугольников «║» по длине пути (px). */
    fun acrossStep(brushR: Float, roundness: Float, grainScale: Float): Float = max(period(brushR, roundness, grainScale) * 2.1f, 3f)

    /** Число линий «═»: 6 при масштабе зерна 1 (как в Krita), постоянно вдоль штриха - при слабом нажиме линии сходятся. */
    fun lineCount(grainScale: Float): Int = max(2f, floor(6f / max(grainScale, 0.05f) + 0.5f)).toInt()

    private fun fract(v: Float) = v - floor(v)
    private fun c01(v: Float) = v.coerceIn(0f, 1f)
    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun smoothstep(e0: Float, e1: Float, x: Float): Float { val t = c01((x - e0) / (e1 - e0)); return t * t * (3f - 2f * t) }

    /** hash11 шейдера. */
    fun hash11(n: Float): Float = fract(sin(n * 127.1f + 311.7f) * 43758.5453f)
    private fun hash21(x: Float, y: Float): Float = fract(sin(x * 127.1f + y * 311.7f) * 43758.5453f)

    /** vnoise шейдера: значения 0..1, ячейки - целые координаты. */
    fun vnoise(x: Float, y: Float): Float {
        val ix = floor(x); val iy = floor(y)
        var fx = x - ix; var fy = y - iy
        fx = fx * fx * (3f - 2f * fx); fy = fy * fy * (3f - 2f * fy)
        val a = hash21(ix, iy); val b = hash21(ix + 1f, iy); val c = hash21(ix, iy + 1f); val d = hash21(ix + 1f, iy + 1f)
        return mix(mix(a, b, fx), mix(c, d, fx), fy)
    }

    /**
     * ribbonPattern шейдера: покрытие узора в точке ([u], [v]) ленты полуширины [hw]; [prs] - нажим, [p] - период ([period]),
     * [grainScale] - uGrainScale (число линий «═»), [turnR]/[turnSide] - радиус поворота куска и сторона его центра
     * (vTurn шейдера; 1e6/0 - прямо).
     */
    fun pattern(
        mode: Int, u: Float, v: Float, hw: Float, prs: Float, p: Float,
        grainScale: Float = 1f, turnR: Float = 1e6f, turnSide: Float = 0f
    ): Float {
        when (mode) {
            GrainGl.GL_HATCH_ALONG -> {
                // 6 плотных ровных линий без фактуры; толщина - от ширины ленты и нажима
                return alongLine(u, v, hw, prs, lineCount(grainScale))
            }
            GrainGl.GL_HATCH_ACROSS -> {
                val pu = max(p * 2.1f, 3f)
                val m = floor(u / pu)
                val du = (u - (m + 0.5f) * pu) * max(1f - turnSide * v / max(turnR, 1f), 0f)
                val bw = max(p * 0.36f * mix(0.75f, 1f, prs), 0.6f)
                val cov = c01(bw + 0.5f - abs(du)) * c01(hw - 0.5f - abs(v) + 0.5f)
                val blot = smoothstep(0.5f, 0.95f, vnoise(m * 7.31f + 2f, v / max(hw * 0.45f, 1f)))
                return cov * (1f - 0.7f * blot)
            }
            GrainGl.GL_HATCH_CROSS -> {
                val p2 = p * 1.41421356f
                val d1 = abs(fract((u + v) / p2) - 0.5f) * p; val d2 = abs(fract((u - v) / p2) - 0.5f) * p
                val lw = max(p * 0.12f * mix(0.5f, 1f, prs), 0.45f)
                return max(c01(lw + 0.5f - d1), c01(lw + 0.5f - d2))
            }
        }
        return 1f
    }

    /** Линия «═» номер по [v]: [n] линий на ширину ленты 2·[hw]. */
    fun alongLine(u: Float, v: Float, hw: Float, prs: Float, n: Int): Float {
        val nn = max(n, 2).toFloat()
        val gap = 2f * hw / nn
        val k = floor((v + hw) / gap).coerceIn(0f, nn - 1f)
        val d = abs(v - ((k + 0.5f) * gap - hw))
        val lw = max(gap * 0.28f * mix(0.45f, 1f, prs), 0.45f)
        val start = hash11(k + 3f) * min(hw * 0.3f, gap * 1.5f)
        return c01(lw + 0.5f - d) * c01(u - start + 0.5f)
    }

    /** dabContinues из BrushExtPolicy.h: [b] продолжает штрих штампа [a]. */
    fun continues(a: FloatArray, ao: Int, b: FloatArray, bo: Int): Boolean {
        val da = b[bo + DabStroker.ARC] - a[ao + DabStroker.ARC]
        if (!da.isFinite() || da <= 1e-3f) return false
        val rr = max(a[ao + 2], b[bo + 2])
        if (!rr.isFinite() || da > 4f * rr + 16f) return false
        val dx = b[bo] - a[ao]; val dy = b[bo + 1] - a[ao + 1]
        val d = sqrt(dx * dx + dy * dy)
        return d.isFinite() && abs(d - da) <= 0.25f * da + 0.75f
    }

    /**
     * chainPairs из BrushExtPolicy.h (до 8 концов штрихов - зеркала симметрии): на штамп 18 чисел - предыдущий штамп
     * его штриха и сам штамп; у первого штампа штриха предыдущий - он сам.
     */
    fun pairs(dabs: FloatArray): FloatArray {
        val s = DabStroker.STRIDE
        val n = dabs.size / s
        val out = FloatArray(n * 2 * s)
        val tails = Array(8) { FloatArray(s) }
        val use = IntArray(8)
        var count = 0; var clock = 0
        for (i in 0 until n) {
            val o = i * s
            var best = -1; var bestErr = 0f
            for (t in 0 until count) {
                if (!continues(tails[t], 0, dabs, o)) continue
                val dx = dabs[o] - tails[t][0]; val dy = dabs[o + 1] - tails[t][1]
                val err = abs(sqrt(dx * dx + dy * dy) - (dabs[o + DabStroker.ARC] - tails[t][DabStroker.ARC]))
                if (best < 0 || err < bestErr) { best = t; bestErr = err }
            }
            for (f in 0 until s) {
                out[i * 2 * s + f] = if (best >= 0) tails[best][f] else dabs[o + f]
                out[i * 2 * s + s + f] = dabs[o + f]
            }
            var slot = best
            if (slot < 0) {
                if (count < 8) slot = count++ else { slot = 0; for (t in 1 until 8) if (use[t] < use[slot]) slot = t }
            }
            for (f in 0 until s) tails[slot][f] = dabs[o + f]
            use[slot] = ++clock
        }
        return out
    }

    /** Кусок ленты: 4 вершины (t, s): x, y и интерполируемые u, v, hw, flow, radius, prs. */
    class Piece(
        val x: FloatArray, val y: FloatArray, val attr: Array<FloatArray>, val arc0: Float, val arc1: Float, val solo: Boolean,
        /** 0.8.21: радиус поворота куска (px) и сторона центра поворота (+1/-1; 0 - прямо) - vTurn шейдера. */
        val turnR: Float = 1e6f, val turnSide: Float = 0f
    )

    /** Вершинный шейдер (uLink = 1) для пары [pr] (18 чисел с [o]); [maxBlend] - буфер копит максимум (uLinkCap). */
    fun piece(pr: FloatArray, o: Int, base: Float, roundness: Float, maxBlend: Boolean = true): Piece {
        val s = DabStroker.STRIDE
        val c = o + s
        val p1x = pr[c]; val p1y = pr[c + 1]; val r1 = max(pr[c + 2], 0.5f)
        var p0x = pr[o]; var p0y = pr[o + 1]; var r0 = max(pr[o + 2], 0.5f)
        val rot1 = pr[c + DabStroker.ROT]
        var a0 = pr[o + DabStroker.ROT]
        var arc0 = pr[o + DabStroker.ARC]
        var pr0 = pr[o + DabStroker.PRESSURE]
        var f0 = pr[o + DabStroker.FLOW]
        val arc1 = pr[c + DabStroker.ARC]
        val t1x = cos(rot1); val t1y = sin(rot1)
        val dpx = p0x - p1x; val dpy = p0y - p1y
        val solo = abs(arc1 - arc0) < 1e-4f && sqrt(dpx * dpx + dpy * dpy) < 1e-3f
        if (solo) {
            val hs = 0.5f * max(2f * r1 * max(base, 0.02f), 1f)
            p0x = p1x - t1x * hs; p0y = p1y - t1y * hs; r0 = r1; a0 = rot1; arc0 = arc1 - hs
            pr0 = pr[c + DabStroker.PRESSURE]; f0 = pr[c + DabStroker.FLOW]
        }
        val k = max(roundness, 0.05f)
        val e0 = r0 * k + 1.5f; val e1 = r1 * k + 1.5f
        val n0x = -sin(a0); val n0y = cos(a0)
        val n1x = -sin(rot1); val n1y = cos(rot1)
        val t0x = cos(a0); val t0y = sin(a0)
        val back = if (solo) 1.5f else 0f
        val fwd = if (maxBlend) 1.5f else 0f
        val xs = FloatArray(4); val ys = FloatArray(4)
        val at = Array(4) { FloatArray(6) }
        // вершины: 0 = (t0, s-), 1 = (t1, s-), 2 = (t0, s+), 3 = (t1, s+)
        for (vtx in 0 until 4) {
            val end1 = vtx == 1 || vtx == 3
            val sg = if (vtx >= 2) 1f else -1f
            if (end1) {
                xs[vtx] = p1x + n1x * (sg * e1) + t1x * fwd; ys[vtx] = p1y + n1y * (sg * e1) + t1y * fwd
                at[vtx][0] = arc1 + fwd; at[vtx][1] = sg * e1; at[vtx][2] = r1 * k
                at[vtx][3] = pr[c + DabStroker.FLOW]; at[vtx][4] = r1; at[vtx][5] = pr[c + DabStroker.PRESSURE]
            } else {
                xs[vtx] = p0x + n0x * (sg * e0) - t0x * back; ys[vtx] = p0y + n0y * (sg * e0) - t0y * back
                at[vtx][0] = arc0 - back; at[vtx][1] = sg * e0; at[vtx][2] = r0 * k
                at[vtx][3] = f0; at[vtx][4] = r0; at[vtx][5] = pr0
            }
        }
        val dth = atan2(sin(rot1 - a0), cos(rot1 - a0))
        val turnR = if (abs(dth) > 1e-4f) max(arc1 - arc0, 0f) / abs(dth) else 1e6f
        val turnSide = if (abs(dth) > 1e-4f) sign(dth) else 0f
        return Piece(xs, ys, at, arc0, arc1, solo, turnR, turnSide)
    }

    /** Фрагментный шейдер ленты: покрытие по интерполированным атрибутам [a] (u, v, hw, flow, radius, prs). */
    fun fragment(
        mode: Int, a: FloatArray, pc: Piece, grainScale: Float, grainContrast: Float, brushR: Float, maxBlend: Boolean,
        roundness: Float = 1f
    ): Float {
        val u = a[0]; val v = a[1]; val hw = max(a[2], 0.5f)
        // 0.8.21: внутри крутого поворота - не дальше центра поворота (сухой маркер - как раньше)
        if (mode != GrainGl.GL_RIBBON && pc.turnSide * v > pc.turnR) return 0f
        val prs = c01(a[5])
        var ends = 1f
        if (pc.solo) ends *= c01(u - (pc.arc0 - 1f) + 0.5f)
        if (maxBlend) ends *= c01(pc.arc1 + 1f - u + 0.5f)
        val la = if (mode == GrainGl.GL_RIBBON) {
            val s = max(grainScale, 0.05f)
            val e = c01((hw + 0.6f - abs(v)) / 1.2f)
            val st = 0.7f * vnoise(u / (34f * s), v / (2.6f * s)) + 0.3f * vnoise(u / (11f * s) + 5f, v / (2f * s))
            val depth = grainContrast.coerceIn(0f, 2f) * 0.3f
            e * (1f - depth * (1f - st))
        } else {
            c01(hw + 1f - abs(v)) * pattern(mode, u, v, hw, prs, period(brushR, roundness, grainScale, hw), grainScale, pc.turnR, pc.turnSide)
        }
        return la * ends * a[3]
    }

    /**
     * Растр штриха [dabs] (штампы [DabStroker], поля ARC/PRESSURE заполнены) лентой в сетку [w] x [h]: куски между
     * соседними штампами, смешивание - максимум (буфер мазка штриховок). Возвращает покрытие 0..1 построчно.
     */
    fun raster(
        mode: Int, dabs: FloatArray, w: Int, h: Int, grainScale: Float, base: Float,
        brushR: Float = 0f, roundness: Float = 1f, grainContrast: Float = 1f
    ): FloatArray {
        val out = FloatArray(w * h)
        val pr = pairs(dabs)
        val n = dabs.size / DabStroker.STRIDE
        val tri = arrayOf(intArrayOf(0, 1, 2), intArrayOf(1, 3, 2))
        val att = FloatArray(6)
        for (i in 0 until n) {
            val pc = piece(pr, i * 2 * DabStroker.STRIDE, base, roundness)
            for (t in tri) {
                val ax = pc.x[t[0]]; val ay = pc.y[t[0]]; val bx = pc.x[t[1]]; val by = pc.y[t[1]]; val cx = pc.x[t[2]]; val cy = pc.y[t[2]]
                val area = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)
                if (abs(area) < 1e-6f || !area.isFinite()) continue
                val x0 = max(0, floor(min(ax, min(bx, cx))).toInt()); val x1 = min(w - 1, ceil(max(ax, max(bx, cx))).toInt())
                val y0 = max(0, floor(min(ay, min(by, cy))).toInt()); val y1 = min(h - 1, ceil(max(ay, max(by, cy))).toInt())
                for (py in y0..y1) for (px in x0..x1) {
                    val qx = px + 0.5f; val qy = py + 0.5f
                    val w0 = ((bx - qx) * (cy - qy) - (by - qy) * (cx - qx)) / area
                    val w1 = ((cx - qx) * (ay - qy) - (cy - qy) * (ax - qx)) / area
                    val w2 = 1f - w0 - w1
                    if (w0 < -1e-5f || w1 < -1e-5f || w2 < -1e-5f) continue
                    for (f in 0 until 6) att[f] = w0 * pc.attr[t[0]][f] + w1 * pc.attr[t[1]][f] + w2 * pc.attr[t[2]][f]
                    val a = fragment(mode, att, pc, grainScale, grainContrast, brushR, true, roundness)
                    val k = py * w + px
                    if (a > out[k]) out[k] = a
                }
            }
        }
        return out
    }
}
