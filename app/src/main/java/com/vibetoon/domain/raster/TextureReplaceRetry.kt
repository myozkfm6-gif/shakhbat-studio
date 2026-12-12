package com.vibetoon.domain.raster

/**
 * Спринт 65: native `replaceTextureChecked` отвечает UPLOADS_PENDING (-3) не только при загрузках слоя в очереди, но и
 * пока по слою идёт штрих (замена удалила бы текстуру из-под штриха). Это временный отказ: ждём и повторяем
 * ограниченное число раз; остальные отказы окончательны и не повторяются.
 */
object TextureReplaceRetry {
    const val MAX_ATTEMPTS = 20
    const val DELAY_MS = 50L

    /** Повторять ли после попытки [attempt] (с 1) с результатом [result]. */
    fun shouldRetry(result: TextureReplaceResult?, attempt: Int): Boolean =
        result == TextureReplaceResult.UPLOADS_PENDING && attempt < MAX_ATTEMPTS
}
