package com.vibetoon.domain.tutorial

/**
 * 0.4.2: верхний слой урока (карточка и подсветка выше всех меню, всплывающих панелей и меню кистей) и пульсирующая
 * стрелка к кнопке «⋮/⋯», за которой на узком экране спрятана кнопка шага. Чистая логика без Android - unit-тесты
 * ([com.vibetoon.Release042Test]); окна строит ui/shell/CoachTopLayer.kt.
 */
object CoachLayer {
    /**
     * WindowManager.LayoutParams.TYPE_APPLICATION_ABOVE_SUB_PANEL (1005): подслой 3 - выше TYPE_APPLICATION_PANEL (1000,
     * подслой 1), в котором Compose открывает DropdownMenu и Popup, и выше SUB_PANEL (подслой 2).
     */
    const val WINDOW_TYPE = 1005
    const val TYPE_APPLICATION_PANEL = 1000

    /** Высота окна «по содержимому» (WRAP_CONTENT). */
    const val WRAP = -2

    // флаги WindowManager.LayoutParams (значения из Android SDK)
    const val FLAG_NOT_FOCUSABLE = 0x00000008
    const val FLAG_NOT_TOUCHABLE = 0x00000010
    const val FLAG_NOT_TOUCH_MODAL = 0x00000020
    const val FLAG_LAYOUT_IN_SCREEN = 0x00000100
    const val FLAG_LAYOUT_NO_LIMITS = 0x00000200

    /**
     * Окно урока не забирает фокус (клавиатура и кнопка «Назад» остаются у редактора), касания вне него идут дальше;
     * окно подсветки ([touchable] = false) пропускает все касания - под ним можно нажимать подсвеченные кнопки.
     */
    fun flags(touchable: Boolean): Int =
        FLAG_NOT_FOCUSABLE or FLAG_NOT_TOUCH_MODAL or FLAG_LAYOUT_IN_SCREEN or FLAG_LAYOUT_NO_LIMITS or
            (if (touchable) 0 else FLAG_NOT_TOUCHABLE)

    // ---- кнопки «Ещё»

    /** Кнопка «⋮» верхней панели редактора на телефоне (Настройки, Полный экран, Правая панель). */
    const val MORE_TOP = "more:top"
    /** Кнопка «Ещё ⋮» панели таймлайна на телефоне (Лесенка, Кривые, Длительность…). */
    const val MORE_TIMELINE = "more:timeline"
    /** Кнопка «⋯» верхних круглых кнопок чистого холста (отмена, линейка - на узком экране). */
    const val MORE_CLEAN = "clean:more"
    val MORE_BUTTONS = setOf(MORE_TOP, MORE_TIMELINE, MORE_CLEAN)

    /**
     * К какой кнопке «Ещё» вести стрелку, если цель шага с местом [where] не видна: место упоминает «⋯» - кнопка чистого
     * холста, «⋮» (или «Ещё») таймлайна - кнопка таймлайна, «⋮» верхней панели - кнопка верхней панели. null - место не
     * про меню «Ещё» (стрелку ставить некуда).
     */
    fun moreFor(where: String): String? {
        val w = where.lowercase()
        return when {
            "⋯" in w -> MORE_CLEAN
            ("⋮" in w || MORE_WORD.containsMatchIn(w)) && TIMELINE.containsMatchIn(w) -> MORE_TIMELINE
            "⋮" in w && TOP.containsMatchIn(w) -> MORE_TOP
            else -> null
        }
    }

    // Служебные шаблоны поиска по русскому месту шага (не текст интерфейса; «^» - признак служебной строки для словаря).
    private val TIMELINE = Regex("^.*(таймлайн|воспроизведения|easing|кривые)", RegexOption.DOT_MATCHES_ALL)
    private val MORE_WORD = Regex("^.*«ещё»", RegexOption.DOT_MATCHES_ALL)
    private val TOP = Regex("^.*верхн", RegexOption.DOT_MATCHES_ALL)

    /** Кнопки «Ещё», к которым на шаге нужны стрелки: по местам ([wheres]) скрытых целей; без повторов, по порядку. */
    fun moreTargets(wheres: List<String>): List<String> = wheres.mapNotNull(::moreFor).distinct()

    /**
     * Пульсирующая стрелка к кнопке (left, top, right, bottom в px): кончик у края кнопки, хвост - со стороны центра
     * экрана (кнопка в верхней половине - стрелка снизу, иначе сверху; у правого края - наискосок слева). [k] 0..1 -
     * фаза пульса: стрелка «клюёт» в кнопку на [bobPx]. Возвращает tipX, tipY, tailX, tailY.
     */
    fun arrowTo(l: Float, t: Float, r: Float, b: Float, areaW: Float, areaH: Float, lenPx: Float, bobPx: Float, k: Float): FloatArray {
        val cx = (l + r) / 2f; val cy = (t + b) / 2f
        val fromBelow = cy < areaH / 2f
        val dx = when { cx > areaW * 0.75f -> -0.6f; cx < areaW * 0.25f -> 0.6f; else -> 0f }
        val dy = if (fromBelow) 1f else -1f
        val n = Math.sqrt((dx * dx + dy * dy).toDouble()).toFloat()
        val ux = dx / n; val uy = dy / n
        val gap = 4f + bobPx * (1f - k.coerceIn(0f, 1f))
        val tipX = cx + ux * ((r - l) / 2f * kotlin.math.abs(ux) + gap)
        val tipY = (if (fromBelow) b else t) + uy * gap
        return floatArrayOf(tipX, tipY, tipX + ux * lenPx, tipY + uy * lenPx)
    }
}
