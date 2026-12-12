package com.vibetoon.domain.paint

import kotlin.math.hypot

/**
 * Screen-space affine layer quad and gesture for the GPU gradient.
 *
 * 0.4.5: радиальный градиент - первая точка касания - центр, отпускание - край круга ([radial] = true: в конец массива
 * дописывается признак 1, линейный остаётся массивом из 10 чисел, как раньше). Стирающий градиент - тот же жест,
 * но штрих в режиме ластика (альфа слоя уходит от 100 % у начала до 0 % у края). [alpha] - та же формула, что в шейдере.
 */
object GradientGeometry {
    enum class Shape { LINEAR, RADIAL }

    fun create(quad: FloatArray, startX: Float, startY: Float, endX: Float, endY: Float, radial: Boolean = false): FloatArray? {
        if (quad.size != 8 || quad.any { !it.isFinite() } ||
            listOf(startX, startY, endX, endY).any { !it.isFinite() } ||
            hypot(endX - startX, endY - startY) < 2f) return null
        val base = floatArrayOf(quad[0], quad[1], quad[2] - quad[0], quad[3] - quad[1],
            quad[6] - quad[0], quad[7] - quad[1], startX, startY, endX, endY)
        if (!base.all(Float::isFinite)) return null
        return if (radial) base + 1f else base
    }

    /** Непрозрачность (или сила стирания) градиента в точке экрана [x], [y]: 1 у начала, 0 у конца/края круга. */
    fun alpha(shape: Shape, x: Float, y: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax; val dy = by - ay
        val d2 = dx * dx + dy * dy
        if (!(d2 > 0f)) return 0f
        return when (shape) {
            Shape.LINEAR -> 1f - (((x - ax) * dx + (y - ay) * dy) / d2).coerceIn(0f, 1f)
            Shape.RADIAL -> 1f - (hypot(x - ax, y - ay) / kotlin.math.sqrt(d2)).coerceIn(0f, 1f)
        }
    }

    /** Режим кисти для paintBegin: стирающий градиент - ластик (2), цветной - обычный штрих (0). */
    fun paintMode(erase: Boolean): Int = if (erase) StrokeMode.ERASE.gl else 0

    /**
     * Замок прозрачности штриха градиента: цветной «По альфе рисунка» красит только по рисунку; стирающий градиент
     * этот режим не использует (под замком ластик ничего бы не стёр) - действует только замок самого слоя.
     */
    fun alphaLock(layerLock: Boolean, byAlpha: Boolean, erase: Boolean): Boolean = layerLock || (byAlpha && !erase)
}
