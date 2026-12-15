package com.vibetoon.domain.ui

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Спринт 62: поля «потяни» (Размер, Непр., Жёстк. ...) внутри прокручиваемой строки инструментов на телефоне.
 *
 * Было: горизонтальный свайп по полю сразу менял значение. Строка инструментов в портрете сама прокручивается вбок,
 * и, долистав до полей размера и прозрачности, пользователь продолжал листать - палец попадал на поле и сбивал размер
 * или прозрачность кисти.
 *
 * Стало (режим [Mode.HOLD], телефон): быстрый свайп по полю прокручивает строку, значение не меняется. Чтобы
 * регулировать, палец держат на поле [HOLD_MS] без движения (поле подсвечивается) и ведут - тогда строка не
 * прокручивается. Короткое касание левой или правой трети поля - шаг ‹ › на одно деление. Вертикальная прокрутка
 * значение не трогает. На планшете ([Mode.DIRECT]) - как раньше, протяжка сразу. Чистые функции - Sprint62Test.
 */
object ScrubGesture {
    const val HOLD_MS = 280L
    /** Доля ширины поля слева/справа, где касание - шаг ‹ / ›; середина - без действия. */
    const val STEP_ZONE = 0.34f
    /** 0.3.2 (GUARDED): сдвиг за первые FLICK_MS мс - свайп строки, а не регулировка. */
    const val FLICK_MS = 140L
    /** 0.3.2 (GUARDED, SLIDER): регулировка - только если сдвиг по горизонтали во столько раз больше вертикального. */
    const val DOMINANCE = 1.5f
    /**
     * 0.3.3 (SLIDER): палец должен лечь на ползунок хотя бы на столько мс, прежде чем повести, - быстрый свайп по
     * панели параметров (даже горизонтальный) значение не меняет. Перо регулирует сразу.
     */
    const val SLIDER_SETTLE_MS = 110L
    /** 0.3.3: столько мс после остановки прокрутки панели касание ползунка ещё считается частью прокрутки. */
    const val SCROLL_COOLDOWN_MS = 250L

    /**
     * 0.3.3: панель параметров ещё прокручивается ([scrolling]: идёт протяжка или инерция) или только что остановилась
     * ([lastScrollEndMs] - время остановки, 0 - не прокручивалась). Касание в это время останавливает прокрутку и
     * ползунок не трогает.
     */
    fun parentBusy(scrolling: Boolean, lastScrollEndMs: Long, nowMs: Long): Boolean =
        scrolling || (lastScrollEndMs > 0L && nowMs - lastScrollEndMs in 0L until SCROLL_COOLDOWN_MS)

    /**
     * DIRECT - планшет, строка помещается целиком: протяжка сразу. HOLD - телефон: регулировка после удержания.
     * 0.3.2: GUARDED - планшет, строка инструментов прокручивается: быстрый свайп листает строку, медленная
     * протяжка (палец сначала лёг, потом повёл) или удержание - регулировка; перо регулирует сразу.
     * SLIDER - ползунок внутри вертикального списка (конструктор кистей): только явно горизонтальная протяжка.
     */
    enum class Mode { DIRECT, HOLD, GUARDED, SLIDER }
    enum class Decision { PENDING, SCRUB, SCROLL, TAP }

    /**
     * Что делать с касанием, пока решение не принято: палец сдвинулся на ([dx], [dy]) px за [elapsed] мс, [up] -
     * отпущен. Сдвиг в основном по вертикали - всегда прокрутка (список/панель), значение не трогается.
     * DIRECT: сдвиг вбок дальше порога [slop] - сразу регулировка. HOLD: сдвиг до [HOLD_MS] - прокрутка (отдаём
     * строке), удержание без сдвига - регулировка; отпускание без сдвига - касание (шаг).
     */
    fun decide(mode: Mode, dx: Float, dy: Float, elapsed: Long, up: Boolean, slop: Float, stylus: Boolean = false, parentBusy: Boolean = false,
               penSettleMs: Long = 0L): Decision {
        // 0.8.22: перо с «Откликом пера на панелях» не «сразу» - сначала прокрутка, регулировка после удержания (PenPanelResponse)
        if (stylus && penSettleMs > 0L) return when (com.vibetoon.domain.input.PenPanelResponse.decide(dx, dy, elapsed, up, slop, penSettleMs, true, parentBusy)) {
            com.vibetoon.domain.input.PenPanelResponse.Decision.ADJUST -> Decision.SCRUB
            com.vibetoon.domain.input.PenPanelResponse.Decision.SCROLL -> Decision.SCROLL
            com.vibetoon.domain.input.PenPanelResponse.Decision.TAP -> Decision.TAP
            com.vibetoon.domain.input.PenPanelResponse.Decision.PENDING -> Decision.PENDING
        }
        val finite = dx.isFinite() && dy.isFinite()
        val moved = !finite || kotlin.math.hypot(dx, dy) > max(0f, slop)
        val vertical = finite && abs(dy) > abs(dx)
        if (mode == Mode.SLIDER) {
            // 0.3.3: ползунок в прокручиваемой панели меняется только осознанно
            val horizontal = finite && abs(dx) > abs(dy) * DOMINANCE
            return when {
                parentBusy -> Decision.SCROLL                                    // касание остановило прокрутку панели
                moved && !horizontal -> Decision.SCROLL                          // вертикально или по диагонали
                moved && (stylus || elapsed >= SLIDER_SETTLE_MS) -> Decision.SCRUB
                moved -> Decision.SCROLL                                         // быстрый свайп - не регулировка
                up -> Decision.TAP
                else -> Decision.PENDING
            }
        }
        if (mode == Mode.GUARDED) {
            val horizontal = finite && abs(dx) > abs(dy) * DOMINANCE
            return when {
                moved && !horizontal -> Decision.SCROLL                       // вертикально или по диагонали - прокрутка
                moved && (stylus || elapsed >= FLICK_MS) -> Decision.SCRUB      // перо или осознанная протяжка
                moved -> Decision.SCROLL                                        // быстрый свайп пальцем - листает строку
                up -> Decision.TAP
                mode == Mode.GUARDED && elapsed >= HOLD_MS -> Decision.SCRUB
                else -> Decision.PENDING
            }
        }
        return when {
            moved && (vertical || !finite) -> Decision.SCROLL
            mode == Mode.DIRECT && moved -> Decision.SCRUB
            moved -> Decision.SCROLL
            up -> Decision.TAP
            mode == Mode.HOLD && elapsed >= HOLD_MS -> Decision.SCRUB
            else -> Decision.PENDING
        }
    }

    /** Режим полей: телефон (короткая сторона окна < 600 dp - строка инструментов прокручивается) - HOLD. */
    fun modeFor(phone: Boolean): Mode = if (phone) Mode.HOLD else Mode.DIRECT

    /**
     * 0.3.2: режим поля в строке инструментов. Телефон - HOLD; планшет - GUARDED, если строка сейчас прокручивается
     * ([rowScrolls]: содержимое шире видимой части), иначе DIRECT. Так свайп по верхней панели кисти на планшете
     * листает её, а не сбивает непрозрачность и размер.
     */
    fun modeFor(phone: Boolean, rowScrolls: Boolean): Mode = when {
        phone -> Mode.HOLD
        rowScrolls -> Mode.GUARDED
        else -> Mode.DIRECT
    }

    /** Нужен ли таймер удержания (решение может прийти без движения пальца). */
    fun waitsForHold(mode: Mode): Boolean = mode == Mode.HOLD || mode == Mode.GUARDED

    /** Шаг касания по координате [x] на поле шириной [width]: -1 (левая треть), +1 (правая), 0 (середина). */
    fun tapStep(x: Float, width: Float): Int {
        if (!x.isFinite() || !width.isFinite() || width <= 0f) return 0
        val f = x / width
        return when { f < STEP_ZONE -> -1; f > 1f - STEP_ZONE -> 1; else -> 0 }
    }

    /** Значение после протяжки на [total] px от [start]: [log] - множитель, иначе [perPx] за пиксель; в [min]..[max]. */
    fun dragValue(start: Float, total: Float, min: Float, max: Float, log: Boolean, perPx: Float): Float {
        val s = if (start.isFinite()) start else min
        val t = if (total.isFinite()) total else 0f
        val v = if (log) s * exp(t * 0.008f) else s + t * perPx
        return clampTo(v, min, max)
    }

    /**
     * Значение после шага ‹ › ([dir] = ±1): у логарифмических (размер) - ×1.1, но не меньше 1; у линейных - 1 единица
     * (если диапазон шире 1) или сотая диапазона. Результат в [min]..[max], на краю - без изменения.
     */
    fun stepValue(value: Float, dir: Int, min: Float, max: Float, log: Boolean): Float {
        if (dir == 0) return clampTo(value, min, max)
        val v = clampTo(value, min, max)
        val span = max - min
        val step = when {
            log -> max(1f, abs(v) * 0.1f)
            span > 1f -> max(1f, (span / 100f).roundToInt().toFloat())
            else -> span / 100f
        }
        val next = if (log) (if (dir > 0) max(v + 1f, v * 1.1f) else minOf(v - 1f, v / 1.1f)) else v + step * dir.coerceIn(-1, 1)
        return clampTo(if (log) next else (next / step).roundToInt() * step, min, max)
    }

    private fun clampTo(v: Float, min: Float, max: Float): Float {
        val lo = minOf(min, max); val hi = maxOf(min, max)
        // долгая протяжка у логарифмического поля даёт exp(...) = ∞ - это «до упора вправо», а не минимум
        return when { v.isNaN() -> lo; v == Float.POSITIVE_INFINITY -> hi; else -> v.coerceIn(lo, hi) }
    }
}
