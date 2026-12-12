package com.vibetoon.domain.ui

/**
 * 0.3.3: строки таймлайна разной высоты. Дорожка покадрового слоя ([CELL_ROW_DP]) заметно выше обычной ([ROW_DP]):
 * миниатюры рисунков крупные и читаются. Колонка имён и полосы дорожек берут высоту отсюда, а попадание пальцем,
 * выделение рамкой, перетаскивание порядка слоёв и прокрутка к выбранному слою считаются по накопленным верхним
 * краям ([offsets]) - раньше везде было `y / ROW_H`.
 */
object TimelineRows {
    const val ROW_DP = 28f
    const val CELL_ROW_DP = 84f

    /** Высота строки в dp: покадровый слой - высокая. */
    fun heightDp(cellLayer: Boolean): Float = if (cellLayer) CELL_ROW_DP else ROW_DP

    /** Верхние края строк и низ последней (размер n + 1); нечисловые и отрицательные высоты считаются нулём. */
    fun offsets(heights: FloatArray): FloatArray {
        val out = FloatArray(heights.size + 1)
        for (i in heights.indices) {
            val h = heights[i].takeIf { it.isFinite() && it > 0f } ?: 0f
            out[i + 1] = out[i] + h
        }
        return out
    }

    /** Индекс строки под [y] или null (выше первой, ниже последней, NaN). */
    fun indexAt(y: Float, offsets: FloatArray): Int? {
        val n = offsets.size - 1
        if (n <= 0 || !y.isFinite() || y < 0f || y >= offsets[n]) return null
        var lo = 0; var hi = n - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (offsets[mid] <= y) lo = mid else hi = mid - 1
        }
        return lo
    }

    /** Середина строки [i] по вертикали (для выделения ключей рамкой) или NaN, если строки нет. */
    fun center(i: Int, offsets: FloatArray): Float =
        if (i < 0 || i >= offsets.size - 1) Float.NaN else (offsets[i] + offsets[i + 1]) / 2f

    /** Верх строки [i] (прокрутка к выбранному слою); за пределами - ближайший край. */
    fun top(i: Int, offsets: FloatArray): Float = offsets[i.coerceIn(0, offsets.size - 1)]

    /**
     * Строка, над которой окажется перетаскиваемый слой: середина взятой строки ([start]) сдвинута на [dragDy];
     * результат в пределах 0 until [count]. Равные строки дают то же, что прежний `start + round(dy / rowPx)`.
     */
    fun targetIndex(start: Int, dragDy: Float, offsets: FloatArray, count: Int): Int {
        val n = minOf(count, offsets.size - 1)
        if (n <= 0 || start !in 0 until n) return start
        if (!dragDy.isFinite()) return start
        val y = center(start, offsets) + dragDy
        if (y < 0f) return 0
        if (y >= offsets[n]) return n - 1
        return indexAt(y, offsets)?.coerceIn(0, n - 1) ?: start
    }

    /** Положение пальца в содержимом списка при перетаскивании (для автопрокрутки у края). */
    fun contentPos(start: Int, offsets: FloatArray, downInRow: Float, dragDy: Float): Float = top(start, offsets) + downInRow + dragDy
}
