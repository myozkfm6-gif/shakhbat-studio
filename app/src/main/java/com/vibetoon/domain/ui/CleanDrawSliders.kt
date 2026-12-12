package com.vibetoon.domain.ui

import kotlin.math.exp
import kotlin.math.ln

/**
 * 0.4.0: ползунок размера кисти над панелью рисования поверх холста - логарифмический (как поле «Размер» на панели
 * кисти): мелкие размеры 1–20 px занимают заметную часть хода, а не первые миллиметры.
 */
object CleanDrawSliders {
    const val MIN_SIZE = 1f
    const val MAX_SIZE = 1500f
    private val span = ln(MAX_SIZE / MIN_SIZE)

    /** Размер кисти (px) -> положение ползунка 0..1. */
    fun sizeToSlider(size: Float): Float {
        if (!size.isFinite()) return 0f
        return (ln(size.coerceIn(MIN_SIZE, MAX_SIZE) / MIN_SIZE) / span).coerceIn(0f, 1f)
    }

    /** Положение ползунка 0..1 -> размер кисти (px), с шагом 0,1 px до 10 px и целыми выше. */
    fun sliderToSize(v: Float): Float {
        val t = if (v.isFinite()) v.coerceIn(0f, 1f) else 0f
        val raw = (MIN_SIZE * exp(t * span)).coerceIn(MIN_SIZE, MAX_SIZE)
        return if (raw < 10f) Math.round(raw * 10f) / 10f else Math.round(raw).toFloat()
    }
}
