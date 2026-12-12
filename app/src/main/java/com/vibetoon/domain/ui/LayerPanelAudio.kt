package com.vibetoon.domain.ui

/**
 * 0.4.9: звуковые дорожки в обычной панели «Слои» справа (раньше - только полосой внизу таймлайна, и выбрать звук
 * можно было лишь там). Раздел «Звук» под списком слоёв, в виде «Миниатюры» и «Список»: нота вместо миниатюры, имя,
 * начало и длина ([CleanAudioSpec.subtitle]); тап выбирает дорожку (верхняя корзина удаляет её - [QuickClear.Target]),
 * динамик - звук, ⋮ - действия [CleanAudioSpec]. Больше [VISIBLE_ROWS] дорожек - раздел прокручивается сам, список
 * слоёв не сжимается. Чистые функции - Release049Test.
 */
object LayerPanelAudio {
    const val ROW_DP = 48f
    const val THUMB_DP = 36f
    const val GAP_DP = 4
    const val VISIBLE_ROWS = 3
    /** Цель подсветки урока (первая строка звука). */
    const val COACH = "layers:audio"

    /** Заголовок раздела (русский ключ словаря). */
    fun header(count: Int): String = "Звук"

    /** Высота раздела: все строки, но не больше [VISIBLE_ROWS] (дальше - прокрутка внутри раздела). */
    fun maxHeightDp(count: Int): Float {
        val n = count.coerceIn(1, VISIBLE_ROWS)
        return n * ROW_DP + (n - 1) * GAP_DP + 2f
    }
}
