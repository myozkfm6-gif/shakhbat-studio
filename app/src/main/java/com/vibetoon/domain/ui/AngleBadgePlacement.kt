package com.vibetoon.domain.ui

/**
 * 0.7.2: где показать бейдж угла поворота холста («45°»). Раньше он стоял у верхнего края холста по центру, а поверх
 * холста лежат панели: в режиме рисования - строка круглых кнопок (отмена, выделение, стабилизатор, «⋯»), в обычном -
 * строка инструмента (кисть, сетка, кости...), баннер символа. Они закрывали градусы.
 *
 * Панели поверх холста сообщают свои рамки ([bands], корневые координаты, px: left, top, right, bottom). Бейдж
 * опускается ниже всех рамок, которые пересекают его столбец по горизонтали (центр холста ± [halfWidthPx]) и лежат у
 * верхнего края холста. Рамки сбоку (кнопки угла справа, колонка кнопок в ландшафте) бейдж не сдвигают.
 * Чистая логика - unit-тест.
 */
object AngleBadgePlacement {
    /** Отступ бейджа от верхнего края холста и от панели над ним (dp). */
    const val MIN_TOP_DP = 8f
    const val GAP_DP = 6f
    /** Половина ширины бейджа с запасом («359°» + поля), dp. */
    const val HALF_WIDTH_DP = 40f
    /** Высота бейджа с полями, dp: ниже холста он не уходит. */
    const val HEIGHT_DP = 32f

    /**
     * Верх бейджа относительно верха холста (px). [canvasLeft], [canvasTop], [canvasWidth], [canvasHeight] - видимая
     * область холста в корневых координатах. Учитываются только рамки, начинающиеся в верхней половине холста.
     */
    fun topPx(canvasLeft: Float, canvasTop: Float, canvasWidth: Float, canvasHeight: Float, halfWidthPx: Float,
              bands: Collection<FloatArray>, minTopPx: Float, gapPx: Float, badgeHeightPx: Float): Float {
        val cx = canvasLeft + canvasWidth / 2f
        val l = cx - halfWidthPx; val r = cx + halfWidthPx
        var top = canvasTop + minTopPx
        // рамки могут стоять друг под другом (строка инструмента + баннер): повторяем, пока бейдж не встанет свободно
        val sorted = bands.filter { b -> b.size >= 4 && b.all { it.isFinite() } && b[2] > l && b[0] < r && b[3] > canvasTop && b[1] < canvasTop + canvasHeight / 2f }
            .sortedBy { it[1] }
        var moved = true; var guard = 0
        while (moved && guard++ < 16) {
            moved = false
            for (b in sorted) if (b[1] < top + badgeHeightPx && b[3] + gapPx > top) { top = b[3] + gapPx; moved = true }
        }
        val maxTop = canvasTop + (canvasHeight - badgeHeightPx - minTopPx).coerceAtLeast(minTopPx)
        return (top.coerceAtMost(maxTop) - canvasTop).coerceAtLeast(0f)
    }
}
