package com.vibetoon.domain.ui

/**
 * 0.3.4: раскладка окна графиков (кривых плавности) для телефона и планшета, в портрете и ландшафте.
 *  - [Mode.SIDE] - широкое окно (ландшафт, планшет): график слева на всю высоту, справа колонка с вкладками «Безье»,
 *    «Пресеты», «Физика» и параметрами (прокручивается);
 *  - [Mode.STACK] - узкое окно (портрет телефона): график сверху, параметры под ним с прокруткой.
 * График не меньше [MIN_GRAPH_DP] по каждой стороне (ручки и узлы удобно брать пальцем), не выше квадрата по ширине;
 * параметрам остаётся не меньше [MIN_PANEL_DP]. Размеры - dp области содержимого окна.
 */
object CurveEditorLayout {
    enum class Mode { SIDE, STACK }
    data class Plan(val mode: Mode, val graphWidthDp: Float, val graphHeightDp: Float, val panelWidthDp: Float, val panelHeightDp: Float)

    const val MIN_GRAPH_DP = 150f
    const val MIN_PANEL_DP = 140f
    const val GAP_DP = 12f
    const val SIDE_MIN_WIDTH_DP = 560f

    fun plan(widthDp: Float, heightDp: Float): Plan {
        val w = if (widthDp.isFinite() && widthDp > 0f) widthDp else 320f
        val h = if (heightDp.isFinite() && heightDp > 0f) heightDp else 480f
        val side = w >= SIDE_MIN_WIDTH_DP && (w >= h * 1.15f || w >= 900f) && h >= MIN_GRAPH_DP
        if (side) {
            val panel = (w * 0.38f).coerceIn(250f, 380f)
            val gw = (w - panel - GAP_DP).coerceAtLeast(MIN_GRAPH_DP)
            val gh = minOf(h, gw).coerceAtLeast(MIN_GRAPH_DP)
            return Plan(Mode.SIDE, gw, gh, panel, h)
        }
        // портрет: график - до 3/4 ширины по высоте и не больше половины окна, но параметрам - не меньше MIN_PANEL_DP
        var gh = minOf(w * 0.75f, h * 0.5f, 420f)
        gh = minOf(gh, h - MIN_PANEL_DP - GAP_DP).coerceAtLeast(MIN_GRAPH_DP)
        return Plan(Mode.STACK, w, gh, w, (h - gh - GAP_DP).coerceAtLeast(0f))
    }
}
