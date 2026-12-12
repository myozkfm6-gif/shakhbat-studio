package com.vibetoon.domain.vector

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 0.4.8: «резиновая» линия векторного инструмента во время жеста.
 *
 * Было: прямая, прямоугольник и эллипс показывались растром - на каждые 70 мс весь векторный слой (все фигуры, весь
 * холст) перерисовывался в Bitmap и грузился в GPU. На большом холсте и с десятками фигур линия отставала от пальца
 * и дёргалась (около 10 кадров в секунду), а финальная фигура появлялась рывком.
 *
 * Стало: во время жеста фигура - лёгкий контур поверх холста (ломаная в координатах холста, экран считает
 * вызывающий), обновляется на каждом кадре экрана; растр слоя перерисовывается один раз - на отпускании. Для «Пути»
 * контур - прорежённая линия жеста (не больше [MAX_PATH_POINTS] точек), растровый предпросмотр толщины - реже.
 * Чистая логика, unit-тесты ([com.vibetoon.Release048Test]).
 */
object VectorRubber {
    const val ELLIPSE_SEGMENTS = 48
    const val MAX_PATH_POINTS = 512

    /** Контур: [pts] - x0,y0,x1,y1... в пикселях холста, [closed] - замкнут (прямоугольник, эллипс). */
    class Outline(val pts: FloatArray, val closed: Boolean) {
        val size: Int get() = pts.size / 2
    }

    /**
     * Контур фигуры вида [kind] по точкам жеста [gesture] (x,y,... в пикселях холста). null - точек меньше двух или
     * вид не рисуется жестом (пресет, перо, булева операция).
     */
    fun outline(kind: VecKind, gesture: List<Float>): Outline? {
        if (gesture.size < 4) return null
        val sx = gesture[0]; val sy = gesture[1]; val ex = gesture[gesture.size - 2]; val ey = gesture[gesture.size - 1]
        return when (kind) {
            VecKind.LINE -> Outline(floatArrayOf(sx, sy, ex, ey), false)
            VecKind.RECT -> Outline(floatArrayOf(sx, sy, ex, sy, ex, ey, sx, ey), true)
            VecKind.ELLIPSE -> {
                val cx = (sx + ex) / 2f; val cy = (sy + ey) / 2f
                val rx = abs(ex - sx) / 2f; val ry = abs(ey - sy) / 2f
                val out = FloatArray(ELLIPSE_SEGMENTS * 2)
                for (i in 0 until ELLIPSE_SEGMENTS) {
                    val a = (2.0 * Math.PI * i / ELLIPSE_SEGMENTS)
                    out[i * 2] = cx + rx * cos(a).toFloat(); out[i * 2 + 1] = cy + ry * sin(a).toFloat()
                }
                Outline(out, true)
            }
            VecKind.PATH -> Outline(decimate(gesture, MAX_PATH_POINTS), false)
            VecKind.PRESET, VecKind.POLY, VecKind.POLYGON, VecKind.BOOL -> null
        }
    }

    /** Не больше [maxPoints] точек: равномерный шаг, первая и последняя точки сохраняются. */
    fun decimate(pts: List<Float>, maxPoints: Int): FloatArray {
        val n = pts.size / 2
        if (n <= maxPoints || maxPoints < 2) return FloatArray(n * 2) { pts[it] }
        val out = FloatArray(maxPoints * 2)
        for (i in 0 until maxPoints) {
            val src = ((i.toLong() * (n - 1)) / (maxPoints - 1)).toInt()
            out[i * 2] = pts[src * 2]; out[i * 2 + 1] = pts[src * 2 + 1]
        }
        return out
    }

    /** Фигура из двух точек (прямая, прямоугольник, эллипс): растр во время жеста не нужен - хватает контура. */
    fun outlineOnly(kind: VecKind): Boolean = kind == VecKind.LINE || kind == VecKind.RECT || kind == VecKind.ELLIPSE

    /** Растровый предпросмотр «Пути» (толщина векторной кисти) - не чаще, чем раз в столько мс. */
    const val PATH_RASTER_MS = 140L
}
