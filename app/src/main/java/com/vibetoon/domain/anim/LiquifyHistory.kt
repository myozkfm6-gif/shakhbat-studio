package com.vibetoon.domain.anim

import com.vibetoon.domain.raster.IRect

/**
 * 0.3.4: мазок Liquify - обычная запись общей истории (Undo / Redo редактора), как штрих кисти. Раньше Liquify держал
 * свой список из 3 мазков и писал пиксели в файл мимо истории: общая кнопка Undo мазок не отменяла (жалоба тестера).
 *
 * Рабочий буфер Liquify - ARGB без premultiply (как `Bitmap.getPixels`), текстура слоя и патчи истории ([com.vibetoon.domain.paint.PaintOp])
 * - RGBA premultiplied. Здесь: прямоугольник, который изменил мазок (сравнение буфера до и после), и перевод
 * пикселей прямоугольника в байты патча с тем же округлением, что у Android/Skia при загрузке Bitmap в текстуру.
 */
object LiquifyHistory {
    /** Наименьший прямоугольник, где [before] и [after] различаются; null - мазок ничего не изменил или буферы неверные. */
    fun changedRect(before: IntArray, after: IntArray, w: Int, h: Int): IRect? {
        if (w <= 0 || h <= 0) return null
        val n = w.toLong() * h
        if (n > Int.MAX_VALUE || before.size.toLong() != n || after.size.toLong() != n) return null
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        for (y in 0 until h) {
            val row = y * w
            var first = -1
            for (x in 0 until w) if (before[row + x] != after[row + x]) { first = x; break }
            if (first < 0) continue
            var last = first
            for (x in w - 1 downTo first) if (before[row + x] != after[row + x]) { last = x; break }
            if (first < x0) x0 = first
            if (last > x1) x1 = last
            if (y < y0) y0 = y
            y1 = y
        }
        if (x1 < 0) return null
        return IRect(x0, y0, x1 - x0 + 1, y1 - y0 + 1)
    }

    /** Байты патча: пиксели прямоугольника [r] буфера [px] (ширина [w]) в RGBA premultiplied, строка за строкой. */
    fun premulRgba(px: IntArray, w: Int, r: IRect): ByteArray {
        require(r.x >= 0 && r.y >= 0 && r.w > 0 && r.h > 0 && r.x + r.w <= w && (r.y + r.h).toLong() * w <= px.size) { "rect outside buffer" }
        val out = ByteArray(r.w * r.h * 4)
        var o = 0
        for (y in r.y until r.y + r.h) {
            val row = y * w
            for (x in r.x until r.x + r.w) {
                val c = px[row + x]
                val a = c ushr 24
                out[o] = mul(c ushr 16 and 0xFF, a).toByte()
                out[o + 1] = mul(c ushr 8 and 0xFF, a).toByte()
                out[o + 2] = mul(c and 0xFF, a).toByte()
                out[o + 3] = a.toByte()
                o += 4
            }
        }
        return out
    }

    /** c * a / 255 с округлением (SkMulDiv255Round). */
    fun mul(c: Int, a: Int): Int {
        val p = c * a + 128
        return (p + (p ushr 8)) ushr 8
    }
}
