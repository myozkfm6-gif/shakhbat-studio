package com.vibetoon.domain.ui

/**
 * 0.3.2: раскладка конструктора кистей. Было: одна колонка с песочницей до 220 dp и рядами кнопок; в альбомной
 * ориентации телефона на параметры не оставалось высоты (вместо ползунков - «–»), ряд действий обрезался справа.
 *
 * Стало:
 *  - [Mode.TWO_COLUMNS] - альбомная ориентация (ширина ≥ [TWO_COL_MIN_W] и заметно больше высоты) или широкий
 *    планшет (≥ [WIDE_W]) не ниже [TWO_COL_MIN_H]: слева песочница на всю высоту, справа действия, вкладки и параметры;
 *  - [Mode.ONE_COLUMN] - портрет: песочница сверху высотой [sandboxHeightDp], ниже вкладки и прокручиваемые параметры,
 *    которым всегда остаётся не меньше [MIN_PARAMS_DP].
 * Кнопки действий переносятся на новую строку (FlowRow) - ничего не обрезается. Чистые функции - Release032BrushTest.
 */
object StudioLayout {
    enum class Mode { ONE_COLUMN, TWO_COLUMNS }

    const val TWO_COL_MIN_W = 560f
    const val TWO_COL_MIN_H = 200f
    const val WIDE_W = 900f
    const val LANDSCAPE_RATIO = 1.15f
    const val MIN_SANDBOX_DP = 96f
    const val MAX_SANDBOX_DP = 280f
    /** Высота, которую песочница в портрете оставляет вкладкам и параметрам. */
    const val MIN_PARAMS_DP = 150f
    /** Доля ширины окна у колонки песочницы в двухколоночной раскладке. */
    const val LEFT_FRACTION = 0.46f

    fun mode(widthDp: Float, heightDp: Float): Mode {
        if (!widthDp.isFinite() || !heightDp.isFinite() || widthDp <= 0f || heightDp <= 0f) return Mode.ONE_COLUMN
        val landscape = widthDp >= TWO_COL_MIN_W && widthDp >= heightDp * LANDSCAPE_RATIO
        return if ((landscape || widthDp >= WIDE_W) && heightDp >= TWO_COL_MIN_H) Mode.TWO_COLUMNS else Mode.ONE_COLUMN
    }

    /**
     * Высота песочницы в одной колонке: 16:9 по ширине, но не больше трети высоты окна и не больше [MAX_SANDBOX_DP];
     * [chromeDp] - высота остальных строк (действия, список, вкладки) - после них параметрам остаётся [MIN_PARAMS_DP].
     */
    fun sandboxHeightDp(widthDp: Float, heightDp: Float, chromeDp: Float = 0f): Float {
        if (!widthDp.isFinite() || !heightDp.isFinite() || widthDp <= 0f || heightDp <= 0f) return MIN_SANDBOX_DP
        val byWidth = widthDp * 9f / 16f
        val byHeight = minOf(heightDp * 0.34f, heightDp - chromeDp.coerceAtLeast(0f) - MIN_PARAMS_DP)
        return minOf(byWidth, byHeight, MAX_SANDBOX_DP).coerceAtLeast(MIN_SANDBOX_DP)
    }

    /** Вкладка конструктора, на которую указывает шаг урока (цель «studio:tab:N»); null - шаг не про вкладку. */
    fun tabForCoach(targets: List<String>?, tabs: Int): Int? {
        val t = targets?.firstOrNull { it.startsWith(TAB_PREFIX) } ?: return null
        return t.removePrefix(TAB_PREFIX).toIntOrNull()?.takeIf { it in 0 until tabs }
    }

    const val TAB_PREFIX = "studio:tab:"

    /** Цели урока внутри окна конструктора (окно - отдельное, подсветка рисуется в нём самом). */
    fun inStudio(target: String): Boolean = target.startsWith("studio:")
}
