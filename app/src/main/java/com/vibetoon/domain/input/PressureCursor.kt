package com.vibetoon.domain.input

/**
 * 0.8.1: круг курсора кисти по нажиму пера - слабее нажим, меньше круг; сильнее - больше (в пределах). Настройка
 * «Круг курсора по нажиму» во вкладке «Стилус» (ключ [PREF] в настройках «vt_app» - попадает в ручную резервную копию);
 * выключена - круг фиксированного размера, как раньше. Палец и перо без датчика нажима (нажим 1) - всегда полный круг.
 * Чистые функции - unit-тест (Release081DrawingModeTest).
 */
object PressureCursor {
    const val PREF = "pressure_cursor"
    const val DEFAULT = true
    /** Самый маленький круг - доля полного размера кисти при едва заметном нажиме. */
    const val MIN_SCALE = 0.3f
    /** Круг не меньше этого радиуса на экране (px), чтобы не терялся под пером. */
    const val MIN_RADIUS_PX = 2f

    /** Множитель радиуса для нажима [pressure] (0..1, уже после кривой чувствительности). */
    fun scale(pressure: Float, enabled: Boolean, stylus: Boolean): Float {
        if (!enabled || !stylus || !pressure.isFinite()) return 1f
        val p = pressure.coerceIn(0f, 1f)
        return MIN_SCALE + (1f - MIN_SCALE) * p
    }

    /** Радиус круга на экране: полный радиус кисти [base] × множитель нажима, не меньше [MIN_RADIUS_PX]. */
    fun radius(base: Float, pressure: Float, enabled: Boolean, stylus: Boolean): Float =
        (base * scale(pressure, enabled, stylus)).coerceAtLeast(MIN_RADIUS_PX)
}
