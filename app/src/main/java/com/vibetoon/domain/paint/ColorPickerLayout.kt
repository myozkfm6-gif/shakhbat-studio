package com.vibetoon.domain.paint

/**
 * 0.3.1: раскладка окна выбора цвета для телефона (портрет/ландшафт) и планшета. Без Android - проверяется unit-тестами.
 *
 * Компактная (уже [WIDE_MIN_DP]): сверху круг слева, справа палитра с «⋮», образцы, пипетка с текущим цветом и HEX;
 * ниже на всю ширину - вкладки HSV / RGB / HSB равными долями (без прокрутки - ничего не обрезается), затем три ползунка
 * с полями чисел. Широкая (планшет, ландшафт): круг, превью и HEX слева, палитра, вкладки и ползунки справа.
 */
object ColorPickerLayout {
    /** С этой ширины содержимого окна (dp) - широкая раскладка. */
    const val WIDE_MIN_DP = 560f
    /** Уже этой ширины поле числа у ползунка узкое. */
    const val NARROW_DP = 340f
    /** Правой колонке компактной раскладки нужно не меньше: пипетка 40 + превью 2×34 + зазоры. */
    const val RIGHT_MIN_DP = 120f
    const val GAP_DP = 12f
    /** 0.8.22: плавающее окно цвета ([com.vibetoon.domain.ui.ColorWindow.W] 300 dp): круг и поле числа у ползунка. */
    const val WINDOW_WHEEL_DP = 140f
    const val WINDOW_FIELD_DP = 56f

    /** 0.8.23: круг окна цвета шириной [widthDp] (содержимое): правой колонке - не меньше [RIGHT_MIN_DP]. */
    fun windowWheelDp(widthDp: Float): Float {
        val w = if (widthDp.isFinite() && widthDp > 0f) widthDp else 284f
        return (w - 8f - RIGHT_MIN_DP).coerceIn(88f, WINDOW_WHEEL_DP)
    }
    /** Подпись канала, его суффикс, зазоры строки ползунка (Row spacedBy 8 × 3). */
    const val LABEL_DP = 16f
    const val SUFFIX_DP = 14f
    const val ROW_GAPS_DP = 24f

    data class Spec(val wide: Boolean, val wheelDp: Float, val fieldDp: Float) {
        /** Ширина правой колонки рядом с кругом (компактная раскладка) при ширине окна [widthDp]. */
        fun rightDp(widthDp: Float): Float = widthDp - wheelDp - GAP_DP
        /** Длина полосы ползунка: в компактной - на всю ширину, в широкой - в правой колонке. */
        fun trackDp(widthDp: Float): Float {
            val row = if (wide) rightDp(widthDp) else widthDp
            return row - LABEL_DP - fieldDp - SUFFIX_DP - ROW_GAPS_DP
        }
    }

    fun spec(widthDp: Float): Spec {
        val w = if (widthDp.isFinite() && widthDp > 0f) widthDp else NARROW_DP
        if (w >= WIDE_MIN_DP) return Spec(true, (w * 0.32f).coerceIn(160f, 220f), 72f)
        val wheel = (w * 0.42f).coerceIn(112f, 168f).coerceAtMost(w - GAP_DP - RIGHT_MIN_DP).coerceAtLeast(88f)
        return Spec(false, wheel, if (w < NARROW_DP) 60f else 72f)
    }

    /** Канал ползунка: подпись, максимум поля и суффикс (° для оттенка, % для насыщенности и яркости). */
    data class Channel(val label: String, val max: Int, val suffix: String)

    /** Три ползунка под вкладками: RGB 0-255, HSB/HSV - H 0-360°, S и B/V 0-100 %. */
    fun channels(mode: Int): List<Channel> = when (mode) {
        ColorModels.MODE_RGB -> listOf(Channel("R", 255, ""), Channel("G", 255, ""), Channel("B", 255, ""))
        ColorModels.MODE_HSB -> listOf(Channel("H", 360, "°"), Channel("S", 100, "%"), Channel("B", 100, "%"))
        else -> listOf(Channel("H", 360, "°"), Channel("S", 100, "%"), Channel("V", 100, "%"))
    }

    /** Подписи вкладок короткие и одинаковые на RU и EN - помещаются в равную треть даже на 280 dp. */
    fun tabLabels(): List<String> = ColorModels.MODES.map { ColorModels.modeLabel(it) }
}
