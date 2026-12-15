package com.vibetoon.domain.export

/** BT.601 limited-range YUV420, RGBA readback has its first row at the GL bottom. */
object VideoPixels {
    data class Yuv(val y: ByteArray, val u: ByteArray, val v: ByteArray)

    /**
     * 0.7.8: [into] - плоскости прошлого кадра того же размера, они заполняются заново (без трёх новых массивов на кадр).
     * Значения пикселей прежние: формулы и порядок обхода не менялись.
     */
    fun fromGlRgba(rgba: ByteArray, width: Int, height: Int, into: Yuv? = null): Yuv {
        require(width > 0 && height > 0 && width % 2 == 0 && height % 2 == 0)
        require(width.toLong() * height * 4 == rgba.size.toLong())
        val reuse = into?.takeIf { it.y.size == width * height && it.u.size == width * height / 4 && it.v.size == width * height / 4 }
        val y = reuse?.y ?: ByteArray(width * height)
        val u = reuse?.u ?: ByteArray(width * height / 4)
        val v = reuse?.v ?: ByteArray(u.size)
        fun component(x: Int, row: Int, c: Int) = rgba[((height - 1 - row) * width + x) * 4 + c].toInt() and 255
        for (row in 0 until height) for (x in 0 until width) {
            val r = component(x, row, 0); val g = component(x, row, 1); val b = component(x, row, 2)
            y[row * width + x] = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(16, 235).toByte()
        }
        for (row in 0 until height step 2) for (x in 0 until width step 2) {
            var r = 0; var g = 0; var b = 0
            for (dy in 0..1) for (dx in 0..1) {
                r += component(x + dx, row + dy, 0); g += component(x + dx, row + dy, 1); b += component(x + dx, row + dy, 2)
            }
            r = (r + 2) / 4; g = (g + 2) / 4; b = (b + 2) / 4
            val i = row / 2 * (width / 2) + x / 2
            u[i] = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(16, 240).toByte()
            v[i] = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(16, 240).toByte()
        }
        return reuse ?: Yuv(y, u, v)
    }

    /**
     * 0.7.8: плоскость [src] (width x height, плотно) в буфер кодека с шагом строки [rowStride] и пикселя [pixelStride]
     * от абсолютной позиции [start]. При pixelStride == 1 строка пишется одним блоком (раньше - put на каждый байт);
     * позиция исходного буфера не меняется, записанные байты те же.
     */
    fun writePlane(buffer: java.nio.ByteBuffer, start: Int, src: ByteArray, width: Int, height: Int, rowStride: Int, pixelStride: Int) {
        if (pixelStride == 1) {
            val d = buffer.duplicate()
            for (row in 0 until height) { d.position(start + row * rowStride); d.put(src, row * width, width) }
        } else {
            for (row in 0 until height) for (x in 0 until width)
                buffer.put(start + row * rowStride + x * pixelStride, src[row * width + x])
        }
    }
}
