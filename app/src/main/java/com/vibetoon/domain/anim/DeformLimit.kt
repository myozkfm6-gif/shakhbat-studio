package com.vibetoon.domain.anim

import kotlin.math.max

/**
 * 0.8.14: предел смещения вершин и пинов сетки - как в Live2D, деформация НЕ упирается в рамку выделения.
 *
 * Раньше смещение обрезалось в долях стороны слоя (±1.5 по каждой оси, на сцене ±3). У тонкого слоя (линия губы
 * 510×18 px) это ±27 px по вертикали - вершины и пины «вставали» у жёлтой рамки, рот не открывался, уголки не
 * поднимались. Теперь предел - в пикселях от БОЛЬШЕЙ стороны слоя ([SPAN] её длин, одинаково по обеим осям):
 * у тонкой губы по вертикали те же ~2000 px, что и по горизонтали. Это защита только от настоящего «улёта»
 * (повреждённые данные, сбой расчёта) и NaN/Inf; обычная правка никогда до неё не доходит.
 */
object DeformLimit {
    /** Предел правки (палец, кисть, форма ключа): столько длин большей стороны слоя. */
    const val SPAN = 4f
    /** Предел на сцене (защита от артефактов на весь экран): столько длин большей стороны слоя. */
    const val RENDER_SPAN = 8f

    /**
     * Предел в долях стороны [size] слоя размером [size]×[other] px: [span] длин большей стороны.
     * Неверные размеры (0, NaN) - как квадратный слой.
     */
    fun frac(size: Float, other: Float, span: Float = SPAN): Float {
        val s = if (size.isFinite() && size > 1e-3f) size else 1f
        val o = if (other.isFinite() && other > 1e-3f) other else s
        return span * max(s, o) / s
    }

    /** Смещение [x] (доли стороны [size]) в пределе; NaN/Inf -> 0. */
    fun clamp(x: Float, size: Float, other: Float, span: Float = SPAN): Float {
        if (!x.isFinite()) return 0f
        val l = frac(size, other, span)
        return if (x < -l) -l else if (x > l) l else x
    }

    /** Предел по оси u при отношении сторон [aspect] = w / h (сцена хранит только отношение). */
    fun fracU(aspect: Float, span: Float = RENDER_SPAN): Float = frac(if (aspect.isFinite() && aspect > 0f) aspect else 1f, 1f, span)

    /** Предел по оси v при отношении сторон [aspect] = w / h. */
    fun fracV(aspect: Float, span: Float = RENDER_SPAN): Float = frac(1f, if (aspect.isFinite() && aspect > 0f) aspect else 1f, span)
}
