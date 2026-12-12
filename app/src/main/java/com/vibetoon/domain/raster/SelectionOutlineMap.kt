package com.vibetoon.domain.raster

/** 0.3.9: контур выделения из пикселей слоя на экран - аффинно по трём углам слоя (как матрица заливки выделения). */
object SelectionOutlineMap {
    /** [corners] - экранные точки (0,0), (1,0), (0,1) единичного квадрата слоя [w]×[h]: x0, y0, x1, y1, x2, y2. */
    fun toScreen(lines: List<FloatArray>, w: Int, h: Int, corners: FloatArray): List<FloatArray> {
        if (lines.isEmpty() || w <= 0 || h <= 0 || corners.size < 6) return emptyList()
        val ex = (corners[2] - corners[0]) / w; val ey = (corners[3] - corners[1]) / w
        val fx = (corners[4] - corners[0]) / h; val fy = (corners[5] - corners[1]) / h
        return lines.map { l ->
            FloatArray(l.size).also { o ->
                var i = 0
                while (i + 1 < l.size) {
                    val x = l[i]; val y = l[i + 1]
                    o[i] = corners[0] + x * ex + y * fx; o[i + 1] = corners[1] + x * ey + y * fy
                    i += 2
                }
            }
        }
    }
}
