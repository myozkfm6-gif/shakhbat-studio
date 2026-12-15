package com.vibetoon.domain.raster

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.round

/**
 * 0.8.2: явная ручка поворота рамки выделения (и рамки векторных фигур) - круглая кнопка на «ножке» над верхней
 * стороной рамки, как у рамки слоя. Раньше поворот был только «касанием снаружи рамки» - на планшете его не находили,
 * а у нетронутой авто-рамки касание снаружи вообще начинает новое выделение.
 *
 *  - ножка идёт от середины верхней стороны наружу по нормали - вслед за поворотом рамки; если кнопка ушла бы за
 *    край экрана (рамка у верхнего края, крупный зум), она встаёт у нижней, затем у левой или правой стороны;
 *  - зона касания - [HIT_DP] (больше пальца), кнопка выигрывает у угла и середины стороны, если касание к ней не дальше
 *    (ножка длиннее зоны касания - зоны почти не пересекаются, у маленькой рамки кнопка всё равно снаружи);
 *  - поворот за кнопку прилипает к углам, кратным 15°, в пределах ±[SNAP_TOL_DEG] (ровно 0°/90° без «почти»);
 *    между ними - плавно, без шага.
 * Всё в экранных пикселях (кнопка постоянного размера при любом зуме). Чистые функции - Release082DeformRotateTest.
 */
object SelectionRotateKnob {
    /** Длина ножки от стороны рамки до центра кнопки, dp. */
    const val STALK_DP = 40f
    /** Радиус зоны касания кнопки, dp (у углов и сторон - 24). */
    const val HIT_DP = 30f
    /** Радиус нарисованной кнопки, dp. */
    const val DRAW_DP = 12f
    const val SNAP_DEG = 15.0
    const val SNAP_TOL_DEG = 2.0

    /** Порядок сторон (0 - верх: угол 0 -> 1, 1 - право, 2 - низ, 3 - лево): верх, низ, лево, право. */
    private val ORDER = intArrayOf(0, 2, 3, 1)

    /**
     * Ножка и кнопка для рамки [q] (экран: 4 угла по часовой от левого верхнего, 8+ чисел): (основаниеX, основаниеY,
     * кнопкаX, кнопкаY, сторона). Кнопка не дальше [margin] от края экрана [viewW]×[viewH], если хоть одна сторона это
     * позволяет; иначе - над верхней стороной. null - рамка не задана или вырождена в точку.
     */
    fun place(q: FloatArray?, stalk: Float, viewW: Float, viewH: Float, margin: Float): FloatArray? {
        if (q == null || q.size < 8 || (0 until 8).any { !q[it].isFinite() } || !(stalk > 0f)) return null
        val cx = (q[0] + q[2] + q[4] + q[6]) / 4f
        val cy = (q[1] + q[3] + q[5] + q[7]) / 4f
        var first: FloatArray? = null
        for (e in ORDER) {
            val cand = onEdge(q, e, cx, cy, stalk) ?: continue
            if (first == null) first = cand
            val x = cand[2]; val y = cand[3]
            if (viewW <= 0f || viewH <= 0f) return cand
            if (x >= margin && y >= margin && x <= viewW - margin && y <= viewH - margin) return cand
        }
        return first
    }

    private fun onEdge(q: FloatArray, e: Int, cx: Float, cy: Float, stalk: Float): FloatArray? {
        val a = e; val b = (e + 1) % 4
        val mx = (q[a * 2] + q[b * 2]) / 2f; val my = (q[a * 2 + 1] + q[b * 2 + 1]) / 2f
        val ex = q[b * 2] - q[a * 2]; val ey = q[b * 2 + 1] - q[a * 2 + 1]
        val len = hypot(ex, ey)
        var nx: Float; var ny: Float
        if (len > 1e-3f) { nx = ey / len; ny = -ex / len } else {
            val ox = mx - cx; val oy = my - cy; val ol = hypot(ox, oy)
            if (ol < 1e-3f) return null
            nx = ox / ol; ny = oy / ol
        }
        // наружу - от центра рамки (у отражённой рамки порядок углов против часовой)
        if (nx * (mx - cx) + ny * (my - cy) < 0f) { nx = -nx; ny = -ny }
        return floatArrayOf(mx, my, mx + nx * stalk, my + ny * stalk, e.toFloat())
    }

    /**
     * Касание ([x], [y]) берёт кнопку [knob] (результат [place]): не дальше [hitR] и не дальше, чем до любого угла
     * и середины стороны рамки [q] - ручка, к которой касание ближе, остаётся своей.
     */
    fun hit(knob: FloatArray?, q: FloatArray?, x: Float, y: Float, hitR: Float): Boolean {
        if (knob == null || knob.size < 4 || !x.isFinite() || !y.isFinite()) return false
        val d = hypot(knob[2] - x, knob[3] - y)
        if (!(d <= hitR)) return false
        if (q == null || q.size < 8) return true
        var other = Float.MAX_VALUE
        for (i in 0..3) {
            val j = (i + 1) % 4
            other = min(other, hypot(q[i * 2] - x, q[i * 2 + 1] - y))
            other = min(other, hypot((q[i * 2] + q[j * 2]) / 2f - x, (q[i * 2 + 1] + q[j * 2 + 1]) / 2f - y))
        }
        return d <= other
    }

    /** Угол верхней стороны рамки (угол 0 -> 1) в градусах, (-180, 180]. */
    fun angleDeg(b: TransformBox.Box): Double {
        val c = b.corners
        return norm(Math.toDegrees(atan2(c[1].y - c[0].y, c[1].x - c[0].x)))
    }

    /** Поворот за кнопку от [start] на [delta] радиан с прилипанием к углам, кратным [SNAP_DEG]. */
    fun snapDelta(start: TransformBox.Box, delta: Double): Double {
        if (!delta.isFinite()) return 0.0
        val a = angleDeg(start) + Math.toDegrees(delta)
        val s = round(a / SNAP_DEG) * SNAP_DEG
        return if (abs(a - s) <= SNAP_TOL_DEG) delta + Math.toRadians(s - a) else delta
    }

    /** Поворот рамки [start] за кнопку: касание ведут от [from] к [to] вокруг опоры (пиксели слоя), с прилипанием. */
    fun rotate(start: TransformBox.Box, from: TransformBox.P, to: TransformBox.P): TransformBox.Box {
        val p = start.pivot
        if (hypot(from.x - p.x, from.y - p.y) < 1e-6 || hypot(to.x - p.x, to.y - p.y) < 1e-6) return start
        var d = atan2(to.y - p.y, to.x - p.x) - atan2(from.y - p.y, from.x - p.x)
        if (d > PI) d -= 2 * PI else if (d < -PI) d += 2 * PI
        return TransformBox.rotate(start, snapDelta(start, d))
    }

    /** Подпись угла рамки при повороте: «45°». */
    fun label(b: TransformBox.Box): String {
        val a = round(angleDeg(b) * 10.0) / 10.0
        val v = if (a == -0.0) 0.0 else a
        return if (v == round(v)) "${v.toInt()}°" else "$v°"
    }

    private fun norm(deg: Double): Double {
        var d = deg % 360.0
        if (d <= -180.0) d += 360.0
        if (d > 180.0) d -= 360.0
        return d
    }
}
