package com.vibetoon.domain.ui

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * 0.3.6: ползунки конструктора кистей - свои, не общие с быстрой панелью кисти. Чистая математика (JVM-тесты):
 *  - касание в любом месте дорожки ставит значение туда ([SliderMath.valueAt]), протяжка ведёт от этой точки;
 *  - палец, отведённый от дорожки вверх или вниз дальше [FINE_DP], ведёт точнее ([dragScale]: в 4 раза медленнее);
 *  - кнопки − / + меняют на точный шаг ([autoStep] или заданный) с привязкой к сетке шага, удержание повторяет
 *    шаг с ускорением ([repeatDelayMs]);
 *  - решение жеста - [decide]: вертикальный/диагональный сдвиг и быстрый свайп остаются прокрутке списка,
 *    удержание пальца на месте [HOLD_MS] захватывает ползунок (дальше - любое направление).
 */
object StudioSliderMath {
    const val HOLD_MS = 320L
    const val FINE_DP = 44f
    const val FINE_SCALE = 0.25f
    const val TRACK_DP = 44f
    const val BUTTON_DP = 40f

    /** Красивый шаг ≈ 1/100 диапазона: наибольшее из 1·10ⁿ, 2·10ⁿ, 5·10ⁿ, не превышающее span/100. */
    fun autoStep(min: Float, max: Float): Float {
        val span = abs(max - min)
        if (!span.isFinite() || span <= 0f) return 0f
        val raw = span / 100f
        // допуск: 0.01f в double - 0.0099999998, без него шаг вышел бы 0.005
        val p = 10.0.pow(floor(log10(raw.toDouble()) + 1e-6))
        val m = raw / p
        val k = when { m >= 5.0 - 1e-4 -> 5.0; m >= 2.0 - 1e-4 -> 2.0; else -> 1.0 }
        return (k * p).toFloat()
    }

    /**
     * Значение после кнопки: [dir] = −1 / +1. Сначала привязка к сетке шага от [min] (значение между делениями
     * встаёт на ближайшее деление в сторону нажатия), затем ограничение диапазоном.
     */
    fun nudge(value: Float, dir: Int, step: Float, min: Float, max: Float): Float {
        val lo = minOf(min, max); val hi = maxOf(min, max)
        val v = if (value.isFinite()) value.coerceIn(lo, hi) else lo
        if (dir == 0 || !step.isFinite() || step <= 0f) return v
        val idx = (v - lo) / step
        val near = idx.toDouble().roundToLong()
        val onGrid = abs(idx - near) < 1e-3
        val target = when {
            onGrid -> near + dir
            dir > 0 -> kotlin.math.ceil(idx.toDouble()).toLong()
            else -> floor(idx.toDouble()).toLong()
        }
        return (lo + target * step).coerceIn(lo, hi)
    }

    /** Чувствительность протяжки: палец у дорожки - 1, отведён по вертикали дальше [fineDist] - [FINE_SCALE]. */
    fun dragScale(dyFromTrack: Float, fineDist: Float): Float =
        if (dyFromTrack.isFinite() && abs(dyFromTrack) > fineDist) FINE_SCALE else 1f

    /** Значение после сдвига [dx] px при ширине дорожки [width] и чувствительности [scale]. */
    fun drag(value: Float, dx: Float, width: Float, scale: Float, min: Float, max: Float): Float =
        SliderMath.dragValue(value, dx * scale, width, min, max)

    /** Пауза перед [i]-м повтором шага при удержании кнопки: 400 мс, затем быстрее до 40 мс. */
    fun repeatDelayMs(i: Int): Long = when {
        i <= 0 -> 400L
        i < 4 -> 160L
        i < 12 -> 80L
        else -> 40L
    }

    enum class Decision { PENDING, TAP, DRAG, SCROLL }

    /**
     * Решение по касанию дорожки: сдвиг ([dx], [dy]) за [elapsed] мс. Удержание без сдвига [HOLD_MS] - захват
     * (DRAG в любом направлении); явно горизонтальная протяжка после [ScrubGesture.SLIDER_SETTLE_MS] - DRAG; иначе
     * сдвиг - прокрутка списка; отпускание без сдвига - TAP. [parentBusy] - список ещё едет: касание его останавливает.
     */
    fun decide(dx: Float, dy: Float, elapsed: Long, up: Boolean, slop: Float, stylus: Boolean, parentBusy: Boolean, penSettleMs: Long = 0L): Decision {
        // 0.8.22: «Отклик пера на панелях» - перо листает панель, ползунок берёт только после удержания
        if (stylus && penSettleMs > 0L) return when (com.vibetoon.domain.input.PenPanelResponse.decide(dx, dy, elapsed, up, slop, penSettleMs, true, parentBusy)) {
            com.vibetoon.domain.input.PenPanelResponse.Decision.ADJUST -> Decision.DRAG
            com.vibetoon.domain.input.PenPanelResponse.Decision.SCROLL -> Decision.SCROLL
            com.vibetoon.domain.input.PenPanelResponse.Decision.TAP -> Decision.TAP
            com.vibetoon.domain.input.PenPanelResponse.Decision.PENDING -> Decision.PENDING
        }
        val finite = dx.isFinite() && dy.isFinite()
        val moved = !finite || kotlin.math.hypot(dx, dy) > maxOf(0f, slop)
        val horizontal = finite && abs(dx) > abs(dy) * ScrubGesture.DOMINANCE
        return when {
            parentBusy -> Decision.SCROLL
            moved && !horizontal -> Decision.SCROLL
            moved && (stylus || elapsed >= ScrubGesture.SLIDER_SETTLE_MS) -> Decision.DRAG
            moved -> Decision.SCROLL
            up -> Decision.TAP
            elapsed >= HOLD_MS -> Decision.DRAG
            else -> Decision.PENDING
        }
    }
}
