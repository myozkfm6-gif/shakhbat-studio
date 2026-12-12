package com.vibetoon.domain.ui

/**
 * 0.3.2: ползунок, который не сдвигается от прокрутки (конструктор кистей). Стандартный Slider ставит значение уже
 * в момент касания - вертикальная прокрутка списка параметров, начатая на ползунке, сбивала его. Здесь касание
 * ничего не меняет, пока жест не решён ([ScrubGesture.decide], режим SLIDER): короткий тап ставит значение в точку
 * касания, явно горизонтальная протяжка меняет значение относительно исходного (без скачка под палец),
 * вертикальный или диагональный сдвиг отдаётся прокрутке. Чистые функции - Release032BrushTest.
 */
object SliderMath {
    /** Доля 0..1 положения [value] в диапазоне; вырожденный диапазон или NaN - 0. */
    fun fraction(value: Float, min: Float, max: Float): Float {
        val span = max - min
        if (!value.isFinite() || !span.isFinite() || span <= 0f) return 0f
        return ((value - min) / span).coerceIn(0f, 1f)
    }

    /** Значение в точке [x] дорожки шириной [width] (тап). */
    fun valueAt(x: Float, width: Float, min: Float, max: Float): Float {
        if (!x.isFinite() || !width.isFinite() || width <= 0f) return min
        return clamp(min + (x / width).coerceIn(0f, 1f) * (max - min), min, max)
    }

    /** Значение после протяжки на [dx] px от значения [start] в момент касания (вся ширина [width] - весь диапазон). */
    fun dragValue(start: Float, dx: Float, width: Float, min: Float, max: Float): Float {
        val s = if (start.isFinite()) start else min
        if (!dx.isFinite() || !width.isFinite() || width <= 0f) return clamp(s, min, max)
        return clamp(s + dx / width * (max - min), min, max)
    }

    private fun clamp(v: Float, min: Float, max: Float): Float {
        val lo = minOf(min, max); val hi = maxOf(min, max)
        return if (v.isNaN()) lo else v.coerceIn(lo, hi)
    }
}
