package com.vibetoon.domain.export

/**
 * 0.3.9: фон экспорта. Раньше прозрачный фон проекта (ARGB с альфой 0) в рендерере превращался в серый 0.85 - это цвет
 * подложки редактора, и любой экспорт без флага «прозрачный» (MP4, GIF/PNG-ZIP с выключенным переключателем, снимки)
 * получал серый фон. Теперь:
 *  - форматы с альфой (PNG, PNG-ZIP, GIF, MOV) у прозрачного проекта по умолчанию сохраняют прозрачность;
 *  - форматы без альфы (MP4, JPEG) и выключенная прозрачность заливают фон определённым непрозрачным цветом
 *    (выбор пользователя для MP4, иначе белый), а не серым цветом подложки редактора.
 * Чистая логика: тот же код вызывает рендерер (VtRenderer.capture/экспорт MP4) и диалог экспорта.
 */
object ExportBackground {
    const val WHITE = 0xFFFFFFFF.toInt()
    const val BLACK = 0xFF000000.toInt()
    /** Хромакей: зелёный для последующего вырезания фона в видеоредакторе. */
    const val CHROMA_GREEN = 0xFF00B140.toInt()
    /** Заливка по умолчанию для форматов без альфы, если у проекта прозрачный фон. */
    const val DEFAULT_FILL = WHITE

    enum class Format(val supportsAlpha: Boolean) {
        MP4(false), MOV(true), GIF(true), PNG_SEQUENCE(true), PNG(true), JPEG(false)
    }

    /** Заливка MP4 для прозрачного проекта (подписи переводятся через I18n). */
    enum class Fill(val label: String, val argb: Int) {
        WHITE_FILL("Белый", WHITE), BLACK_FILL("Чёрный", BLACK), CHROMA("Хромакей (зелёный)", CHROMA_GREEN);
        companion object {
            fun of(key: String?): Fill = values().firstOrNull { it.name == key } ?: WHITE_FILL
        }
    }

    fun isTransparent(argb: Int): Boolean = (argb ushr 24) == 0
    fun isTransparent(argb: Long): Boolean = isTransparent(argb.toInt())

    /**
     * Непрозрачный фон для кадра без альфы: собственный цвет [argb], если он не прозрачный; иначе [fallback], если он
     * непрозрачный; иначе [DEFAULT_FILL]. Альфа результата всегда 255.
     */
    fun opaque(argb: Int, fallback: Int = DEFAULT_FILL): Int = when {
        !isTransparent(argb) -> argb or (0xFF shl 24)
        !isTransparent(fallback) -> fallback or (0xFF shl 24)
        else -> DEFAULT_FILL
    }

    /** Фон, который получает рендерер для снимка: при прозрачном снимке - как есть (рендерер его не рисует). */
    fun forCapture(argb: Int, transparent: Boolean, fallback: Int = DEFAULT_FILL): Int =
        if (transparent) argb else opaque(argb, fallback)

    /** Включён ли переключатель «Прозрачный фон» по умолчанию: формат с альфой и прозрачный фон проекта. */
    fun defaultAlpha(format: Format, projectBackground: Long): Boolean =
        format.supportsAlpha && isTransparent(projectBackground)

    /** Фактический флаг прозрачности снимка: формат без альфы никогда не получает прозрачный кадр. */
    fun effectiveAlpha(format: Format, requested: Boolean): Boolean = format.supportsAlpha && requested

    /** Нужна ли подсказка «MP4/JPEG не хранят прозрачность» для этого проекта и формата. */
    fun needsFillNote(format: Format, projectBackground: Long): Boolean =
        !format.supportsAlpha && isTransparent(projectBackground)
}
