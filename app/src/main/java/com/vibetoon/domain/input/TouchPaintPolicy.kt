package com.vibetoon.domain.input

/**
 * 0.8.22: защита от ладони, усиленная. Чистые функции - Release0822Test.
 *
 * Было: ладонь, легшая на экран раньше пера (или после конца защитного интервала 1,2 с), начинала штрих пальцем -
 * через холст тянулась ложная линия; у края холста такой штрих ещё и расширял слой (окно «Создаём слой»).
 *
 * Стало (как «Рисование касанием: авто» в Krita):
 *  - [autoBlocked]: после первого касания пером в этом сеансе редактора палец больше не рисует (кисть, ластик,
 *    растровые инструменты) - пальцы только двигают, масштабируют и поворачивают холст, касание двумя/тремя
 *    пальцами - Undo/Redo. Настройка «Пальцем не рисовать после пера» (Стилус), по умолчанию включена;
 *    выключенная - прежнее поведение. «Рисование пальцем» выключено - палец не рисует никогда, как раньше;
 *  - [palmContact]: касание с крупным пятном (ширина пятна больше [PALM_MAJOR_DP]) - ладонь: начатый ею штрих
 *    отменяется, касание не считается касанием двумя пальцами. Устройства без данных о пятне (0) - не ладонь.
 */
object TouchPaintPolicy {
    const val PREF_AUTO = "touch_paint_auto"
    const val DEFAULT_AUTO = true
    const val PREF_PALM = "palm_contact_filter"
    const val DEFAULT_PALM = true
    /** Ширина пятна касания (dp), с которой касание считается ладонью: кончик пальца - около 8-20 dp, ладонь - от 40 dp. */
    const val PALM_MAJOR_DP = 34f

    /**
     * Палец не начинает рисование: [isTouch] - касание пальцем (перо и мышь не ограничиваются), [auto] - настройка
     * «Пальцем не рисовать после пера», [penSeen] - перо уже касалось холста в этом сеансе.
     */
    fun autoBlocked(isTouch: Boolean, auto: Boolean, penSeen: Boolean): Boolean = isTouch && auto && penSeen

    /** Пятно касания [touchMajorPx] (MotionEvent.getTouchMajor) при плотности [density] - ладонь? */
    fun palmContact(touchMajorPx: Float, density: Float, enabled: Boolean = true): Boolean {
        if (!enabled || !touchMajorPx.isFinite() || touchMajorPx <= 0f || !density.isFinite() || density <= 0f) return false
        return touchMajorPx / density > PALM_MAJOR_DP
    }
}
