package com.vibetoon.domain.project

import kotlin.math.max
import kotlin.math.min

/**
 * Спринт 65: размеры текстового слоя до передачи в Bitmap -> текстуру C++.
 *
 * Kotlin `coerceIn` пропускает NaN: размер шрифта, обводка или интервал NaN из повреждённого проекта/ключа давали
 * блок NaN x NaN — текстура 1 x 1 и квадрат слоя с NaN-координатами (слой пропадал с холста, рамка выделения «улетала»).
 * Здесь все величины приводятся к конечным значениям в допустимых пределах; размер текстуры ограничен [maxSide] при
 * сохранении логического размера блока на холсте.
 */
object TextSizing {
    const val DEFAULT_SIZE = 64f

    fun size(px: Float, minSize: Float, maxSize: Float): Float =
        if (px.isFinite()) px.coerceIn(minSize, maxSize) else DEFAULT_SIZE.coerceIn(minSize, maxSize)

    fun stroke(w: Float, maxStroke: Float): Float = if (w.isFinite()) w.coerceIn(0f, maxStroke) else 0f

    fun lineSpacing(mul: Float): Float = if (mul.isFinite()) mul.coerceIn(0.5f, 3f) else 1f

    fun letterSpacing(em: Float): Float = if (em.isFinite()) em.coerceIn(-0.2f, 1f) else 0f

    fun angle(deg: Float): Float = if (deg.isFinite()) deg % 360f else 0f

    /**
     * Размер Bitmap для блока [totalW] x [totalH] (пиксели холста): масштаб k ≤ 1, длинная сторона ≤ [maxSide],
     * каждая сторона ≥ 1. Неконечный или неположительный блок — 1 x 1 (а не NaN).
     */
    fun bitmap(totalW: Float, totalH: Float, maxSide: Float): IntArray {
        if (!totalW.isFinite() || !totalH.isFinite() || totalW <= 0f || totalH <= 0f || !(maxSide > 0f)) return intArrayOf(1, 1)
        val k = min(1f, maxSide / max(totalW, totalH))
        return intArrayOf(max(1, (totalW * k).toInt()), max(1, (totalH * k).toInt()))
    }
}
