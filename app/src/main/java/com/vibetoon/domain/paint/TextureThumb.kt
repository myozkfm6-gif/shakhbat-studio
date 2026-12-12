package com.vibetoon.domain.paint

/**
 * 0.4.6: миниатюра текстуры кончика/узора для окна «Новая кисть». Раньше на 44 dp строилась картинка во весь размер
 * текстуры (1024² - 4 МБ ARGB на каждую строку при каждом открытии окна); теперь - уменьшенная копия не больше [MAX]
 * по стороне (усреднение блоками, края не теряются), форма и плотность кончика видны так же.
 */
object TextureThumb {
    const val MAX = 96

    class Thumb(val w: Int, val h: Int, val argb: IntArray)

    /** Альфа миниатюры = средняя яркость блока [step]×[step] исходной текстуры; null - текстура повреждена. */
    fun alpha(gray: ByteArray, w: Int, h: Int, max: Int = MAX): Thumb? {
        if (w <= 0 || h <= 0 || max <= 0 || gray.size.toLong() < w.toLong() * h) return null
        val step = maxOf(1, (maxOf(w, h) + max - 1) / max)
        val tw = (w + step - 1) / step
        val th = (h + step - 1) / step
        val out = IntArray(tw * th)
        for (ty in 0 until th) {
            val y0 = ty * step; val y1 = minOf(h, y0 + step)
            for (tx in 0 until tw) {
                val x0 = tx * step; val x1 = minOf(w, x0 + step)
                var sum = 0L
                for (y in y0 until y1) {
                    val row = y * w
                    for (x in x0 until x1) sum += gray[row + x].toInt() and 0xFF
                }
                val a = (sum / ((y1 - y0) * (x1 - x0))).toInt()
                out[ty * tw + tx] = a shl 24
            }
        }
        return Thumb(tw, th, out)
    }
}
