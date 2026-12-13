package com.shakhbat.dcp

/**
 * خطوط مسح أفقية داخل مضلع صغير: لكل خط (y، أزواج x للدخول والخروج، سماكة الفرشاة).
 * تُستخدم بديلاً حين يرفض المحرك تعبئة قطعة صغيرة جداً.
 */
fun scanlines(poly: FloatArray): List<Triple<Float, List<Float>, Float>> {
    val n = poly.size / 2
    if (n < 3) return emptyList()
    var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
    for (i in 0 until n) { minY = minOf(minY, poly[2 * i + 1]); maxY = maxOf(maxY, poly[2 * i + 1]) }
    val h = maxY - minY
    if (!(h > 0f)) return emptyList()
    val size = (h / 3f).coerceIn(1.5f, 6f)
    val step = size * 0.6f
    val out = ArrayList<Triple<Float, List<Float>, Float>>()
    var y = minY + step / 2
    while (y < maxY) {
        val xs = ArrayList<Float>()
        for (i in 0 until n) {
            val x1 = poly[2 * i]; val y1 = poly[2 * i + 1]
            val j = (i + 1) % n; val x2 = poly[2 * j]; val y2 = poly[2 * j + 1]
            if ((y1 <= y && y2 > y) || (y2 <= y && y1 > y)) xs += x1 + (y - y1) / (y2 - y1) * (x2 - x1)
        }
        xs.sort()
        if (xs.size >= 2) out += Triple(y, xs.toList(), size)
        y += step
    }
    return out
}
