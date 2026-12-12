package com.vibetoon.domain.ui

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 0.3.9: рамка трансформации выделенного слоя на экране - углы (масштаб), середины сторон (масштаб по одной оси), ручка
 * поворота над верхней стороной и опорная точка (центр масштаба и поворота). Всё в пикселях экрана: ручки одного
 * размера в dp на любом экране и в любой ориентации, оси рамки берутся из самого четырёхугольника слоя - поворот,
 * отражение холста и масштаб учитываются сами собой. Чистая логика без Compose.
 */
object LayerHandles {
    enum class Kind { CORNER, EDGE_X, EDGE_Y, ROTATE }
    data class Handle(val kind: Kind, val index: Int, val x: Float, val y: Float)

    /** Наименьший множитель масштаба за одно перетаскивание (не схлопывать слой в точку и не выворачивать). */
    const val MIN_RATIO = 0.02f
    const val MAX_RATIO = 50f
    /** Притяжение поворота к кратным [SNAP_STEP] градусам ближе [SNAP_DEG]. */
    const val SNAP_STEP = 15f
    const val SNAP_DEG = 2.5f

    /**
     * Ручки рамки [corners] (8 float: углы (0,0), (1,0), (1,1), (0,1) слоя на экране). [rotateOffset] - вынос ручки
     * поворота за верхнюю сторону (px), [minEdge] - сторона короче этого (px): ручки сторон не рисуются (не налезают на углы).
     */
    fun handles(corners: FloatArray, rotateOffset: Float, minEdge: Float): List<Handle> {
        if (corners.size < 8 || corners.any { !it.isFinite() }) return emptyList()
        val out = ArrayList<Handle>(9)
        for (i in 0..3) out += Handle(Kind.CORNER, i, corners[i * 2], corners[i * 2 + 1])
        val cx = (corners[0] + corners[2] + corners[4] + corners[6]) / 4f
        val cy = (corners[1] + corners[3] + corners[5] + corners[7]) / 4f
        // стороны: 0 - верх (0-1), 1 - правая (1-2), 2 - низ (2-3), 3 - левая (3-0)
        for (i in 0..3) {
            val a = i; val b = (i + 1) % 4
            val ax = corners[a * 2]; val ay = corners[a * 2 + 1]; val bx = corners[b * 2]; val by = corners[b * 2 + 1]
            if (hypot(bx - ax, by - ay) < minEdge) continue
            out += Handle(if (i % 2 == 0) Kind.EDGE_Y else Kind.EDGE_X, i, (ax + bx) / 2f, (ay + by) / 2f)
        }
        // поворот: от середины верхней стороны наружу (от центра рамки)
        val mx = (corners[0] + corners[2]) / 2f; val my = (corners[1] + corners[3]) / 2f
        var dx = mx - cx; var dy = my - cy
        val len = hypot(dx, dy)
        if (len < 1e-3f) { dx = 0f; dy = -1f } else { dx /= len; dy /= len }
        out += Handle(Kind.ROTATE, 0, mx + dx * rotateOffset, my + dy * rotateOffset)
        return out
    }

    /** Ручка под пальцем в радиусе [radius] (ближайшая; при равенстве - поворот и углы важнее сторон). */
    fun hit(handles: List<Handle>, x: Float, y: Float, radius: Float): Handle? {
        var best: Handle? = null; var bestD = Float.MAX_VALUE
        for (h in handles) {
            val d = hypot(h.x - x, h.y - y) - if (h.kind == Kind.EDGE_X || h.kind == Kind.EDGE_Y) 0f else 0.5f
            if (d <= radius && d < bestD) { best = h; bestD = d }
        }
        return best
    }

    /** Начало перетаскивания: оси рамки (единичные векторы локальных X и Y слоя на экране) и точки опоры. */
    class Drag(val kind: Kind, val pivotX: Float, val pivotY: Float, val ux: Float, val uy: Float, val vx: Float, val vy: Float,
               val startX: Float, val startY: Float, val corners: FloatArray)

    fun begin(h: Handle, corners: FloatArray, pivotX: Float, pivotY: Float, x: Float, y: Float): Drag? {
        if (corners.size < 8) return null
        var ux = corners[2] - corners[0]; var uy = corners[3] - corners[1]
        var vx = corners[6] - corners[0]; var vy = corners[7] - corners[1]
        val lu = hypot(ux, uy); val lv = hypot(vx, vy)
        if (lu < 1e-3f || lv < 1e-3f || !pivotX.isFinite() || !pivotY.isFinite()) return null
        ux /= lu; uy /= lu; vx /= lv; vy /= lv
        return Drag(h.kind, pivotX, pivotY, ux, uy, vx, vy, x, y, corners.copyOf(8))
    }

    /** Итог с начала перетаскивания: множители по локальным осям и угол (градусы, по часовой на экране). */
    data class Total(val sx: Float, val sy: Float, val rotDeg: Float)

    fun total(d: Drag, x: Float, y: Float, uniform: Boolean, snap: Boolean = true): Total {
        val ax = d.startX - d.pivotX; val ay = d.startY - d.pivotY
        val bx = x - d.pivotX; val by = y - d.pivotY
        fun ratio(num: Float, den: Float): Float = if (abs(den) < 4f) 1f else (num / den).coerceIn(MIN_RATIO, MAX_RATIO)
        return when (d.kind) {
            Kind.ROTATE -> {
                var deg = Math.toDegrees((atan2(by, bx) - atan2(ay, ax)).toDouble()).toFloat()
                while (deg > 180f) deg -= 360f
                while (deg <= -180f) deg += 360f
                if (snap) { val s = (deg / SNAP_STEP).roundToInt() * SNAP_STEP; if (abs(deg - s) < SNAP_DEG) deg = s }
                Total(1f, 1f, deg)
            }
            Kind.CORNER -> if (uniform) {
                val r = ratio(hypot(bx, by), hypot(ax, ay)); Total(r, r, 0f)
            } else Total(ratio(bx * d.ux + by * d.uy, ax * d.ux + ay * d.uy), ratio(bx * d.vx + by * d.vy, ax * d.vx + ay * d.vy), 0f)
            Kind.EDGE_X -> Total(ratio(bx * d.ux + by * d.uy, ax * d.ux + ay * d.uy), 1f, 0f)
            Kind.EDGE_Y -> Total(1f, ratio(bx * d.vx + by * d.vy, ax * d.vx + ay * d.vy), 0f)
        }
    }

    /** Шаг для onTransformLayer: множители и угол относительно прошлого [prev] итога. */
    fun step(prev: Total, next: Total): Total = Total(
        if (prev.sx == 0f) 1f else next.sx / prev.sx, if (prev.sy == 0f) 1f else next.sy / prev.sy, next.rotDeg - prev.rotDeg)

    /** Подпись во время перетаскивания: «120 % × 80 %» или «35°». */
    fun label(t: Total, kind: Kind): String = when (kind) {
        Kind.ROTATE -> "${t.rotDeg.roundToInt()}°"
        Kind.CORNER -> if (abs(t.sx - t.sy) < 0.005f) "${(t.sx * 100).roundToInt()} %" else "${(t.sx * 100).roundToInt()} % × ${(t.sy * 100).roundToInt()} %"
        Kind.EDGE_X -> "↔ ${(t.sx * 100).roundToInt()} %"
        Kind.EDGE_Y -> "↕ ${(t.sy * 100).roundToInt()} %"
    }
}
