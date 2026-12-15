package com.vibetoon.domain.input

/**
 * 0.8.22: «Отклик пера на панелях» (Стилус). Чистые функции - Release0822Test.
 *
 * Было: перо на полях «потяни» (Размер, Непр., Жёстк. в верхней строке кисти) и на ползунках панелей регулировало
 * значение сразу при сдвиге - прокрутка строки пером хватала поле и меняла размер или прозрачность кисти.
 *
 * Стало: перо, как палец, сначала листает строку/панель; регулировка - только если перо полежало на поле неподвижно
 * [settleMs] и затем повело (или удерживается). Уровни: [INSTANT] - сразу, как до 0.8.22; [NORMAL] (по умолчанию) и
 * [CAREFUL] - дольше удерживать. Кроме того, у строк инструментов есть полоска-хват слева: за неё строка листается
 * любым указателем, поля и ползунки не трогаются.
 */
object PenPanelResponse {
    const val PREF = "pen_panel_response"
    const val INSTANT = 0
    const val NORMAL = 1
    const val CAREFUL = 2
    const val DEFAULT = NORMAL
    val LEVELS = listOf(INSTANT, NORMAL, CAREFUL)
    /** Ширина полоски-хвата слева от строки инструментов (dp): за неё строка листается, поля не трогаются. */
    const val GRIP_DP = 22f

    fun sanitize(level: Int): Int = if (level in INSTANT..CAREFUL) level else DEFAULT

    /** Сколько мс перо лежит на поле без сдвига, прежде чем начнётся регулировка; 0 - сразу. */
    fun settleMs(level: Int): Long = when (sanitize(level)) {
        INSTANT -> 0L
        NORMAL -> 320L
        else -> 600L
    }

    /** Подпись уровня (русский - ключ перевода). */
    fun label(level: Int): String = when (sanitize(level)) {
        INSTANT -> "Сразу"
        NORMAL -> "После удержания"
        else -> "Долгое удержание"
    }

    enum class Decision { PENDING, ADJUST, SCROLL, TAP }

    /**
     * Решение по касанию пера ([settleMs] > 0): сдвиг ([dx], [dy]) за [elapsed] мс, [up] - перо поднято.
     * Сдвиг раньше [settleMs] - прокрутка (строка/панель), сдвиг после удержания - регулировка (у [horizontalOnly]
     * - только явно горизонтальный, иначе прокрутка), удержание без сдвига [settleMs] - регулировка, подъём без
     * сдвига - касание. [parentBusy] - панель ещё прокручивается: касание её останавливает.
     */
    fun decide(dx: Float, dy: Float, elapsed: Long, up: Boolean, slop: Float, settleMs: Long, horizontalOnly: Boolean, parentBusy: Boolean = false): Decision {
        val finite = dx.isFinite() && dy.isFinite()
        val moved = !finite || kotlin.math.hypot(dx, dy) > maxOf(0f, slop)
        val horizontal = finite && kotlin.math.abs(dx) > kotlin.math.abs(dy) * com.vibetoon.domain.ui.ScrubGesture.DOMINANCE
        return when {
            parentBusy -> Decision.SCROLL
            moved && elapsed < settleMs -> Decision.SCROLL
            moved && horizontalOnly && !horizontal -> Decision.SCROLL
            moved -> Decision.ADJUST
            up -> Decision.TAP
            elapsed >= settleMs -> Decision.ADJUST
            else -> Decision.PENDING
        }
    }
}
