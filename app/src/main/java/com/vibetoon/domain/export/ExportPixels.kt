package com.vibetoon.domain.export

/**
 * 0.7.8: снимок кадра экспорта (premultiplied RGBA, строка 0 - низ, как отдаёт glReadPixels) -> прямой ARGB (строка 0 -
 * верх) для GIF, PNG-последовательности и PSD. Раньше это делал MainViewModel.captureArgb: новый IntArray на каждый
 * кадр и три целочисленных деления на каждый полупрозрачный пиксель.
 *
 * - Деление заменено таблицей [UNPREMUL] (256 x 256 байт, строится один раз): значение то же самое, min(255, c * 255 / a).
 * - [out] - буфер, который вызывающий переиспользует от кадра к кадру (GIF и PNG копируют пиксели сразу).
 *   Что кэшируется: только таблица (не зависит от проекта, никогда не освобождается, 64 КБ). Буфер принадлежит вызывающему
 *   и живёт до конца экспорта; при ошибке или отмене освобождается вместе с ним сборщиком мусора.
 */
object ExportPixels {
    /** min(255, c * 255 / a) для a в 1..254 (индекс a * 256 + c); a = 0 и a = 255 не используются. */
    private val UNPREMUL: ByteArray by lazy {
        ByteArray(256 * 256).also { t ->
            for (a in 1..254) for (c in 0..255) t[a * 256 + c] = minOf(255, c * 255 / a).toByte()
        }
    }

    /** Буфер длины w*h: [reuse], если он подходит по размеру, иначе новый. */
    fun buffer(reuse: IntArray?, w: Int, h: Int): IntArray = if (reuse != null && reuse.size == w * h) reuse else IntArray(w * h)

    /**
     * Premultiplied RGBA (строка 0 - низ) -> прямой ARGB (строка 0 - верх). Результат совпадает с прежним
     * MainViewModel.captureArgb бит в бит. [out] (если подходит по размеру) заполняется и возвращается.
     */
    fun argbFromGl(b: ByteArray, w: Int, h: Int, out: IntArray? = null): IntArray {
        require(w >= 0 && h >= 0 && b.size >= w * h * 4)
        val dst = buffer(out, w, h)
        val t = UNPREMUL
        for (y in 0 until h) {
            var o = (h - 1 - y) * w * 4
            var d = y * w
            for (x in 0 until w) {
                val a = b[o + 3].toInt() and 0xFF
                var r = b[o].toInt() and 0xFF; var g = b[o + 1].toInt() and 0xFF; var bl = b[o + 2].toInt() and 0xFF
                if (a in 1..254) {
                    val row = a shl 8
                    r = t[row + r].toInt() and 0xFF; g = t[row + g].toInt() and 0xFF; bl = t[row + bl].toInt() and 0xFF
                }
                dst[d++] = (a shl 24) or (r shl 16) or (g shl 8) or bl
                o += 4
            }
        }
        return dst
    }

    /**
     * 0.7.8: premultiplied RGBA без переворота строк (пиксели слоя из GL, начиная с байта [offset]) -> прямой ARGB, [count]
     * пикселей. Для сохранения рисунка кисти в PNG и пикселей «Пластики»: та же формула min(255, c * 255 / a), что была
     * в MainViewModel.writeLayerPng, только по таблице. Новый массив на вызов (его забирает Bitmap/кэш вызывающего).
     */
    fun argbFromRgba(b: ByteArray, offset: Int, count: Int): IntArray {
        require(offset >= 0 && count >= 0 && offset.toLong() + count.toLong() * 4 <= b.size)
        val dst = IntArray(count)
        val t = UNPREMUL
        var o = offset
        for (k in 0 until count) {
            val a = b[o + 3].toInt() and 0xFF
            var r = b[o].toInt() and 0xFF; var g = b[o + 1].toInt() and 0xFF; var bl = b[o + 2].toInt() and 0xFF
            if (a in 1..254) {
                val row = a shl 8
                r = t[row + r].toInt() and 0xFF; g = t[row + g].toInt() and 0xFF; bl = t[row + bl].toInt() and 0xFF
            }
            dst[k] = (a shl 24) or (r shl 16) or (g shl 8) or bl
            o += 4
        }
        return dst
    }
}
