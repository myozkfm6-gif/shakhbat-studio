package com.vibetoon.domain.ui

import com.vibetoon.domain.anim.Curve

/**
 * 0.6.0: живой предпросмотр кривой в окне «Кривая выбранных ключей» (и любом окне редактора кривой): шарик бежит по
 * дорожке рядом с графиком циклом [PERIOD_MS], его положение - значение кривой в текущей доле времени. Сразу видно
 * ускорение, замедление, перелёт и отскок - без Play и без перерисовки сцены (рисует лёгкий Compose Canvas окна).
 *
 *  - широкое окно (график слева, параметры справа): дорожка ПОД графиком, шарик едет слева направо;
 *  - портрет: график чуть уже, вертикальная дорожка СПРАВА от него, шарик едет снизу вверх - на той же высоте, что и
 *    точка кривой в этот момент (окно значений общее с графиком, перелёт выше 100 % виден над отметкой).
 */
object CurvePreviewBall {
    /** Один проход шарика (0 % -> 100 % времени). */
    const val PERIOD_MS = 1200
    /** Короткая пауза в конце прохода: видно, где шарик остановился (перелёт, недолёт). */
    const val HOLD_MS = 250
    /** Толщина дорожки и зазор до графика. */
    const val TRACK_DP = 30f
    const val TRACK_GAP_DP = 6f

    enum class Axis { HORIZONTAL, VERTICAL }

    /** Размеры графика и дорожки внутри места, отведённого графику планом [CurveEditorLayout]. */
    data class Split(val axis: Axis, val graphWidthDp: Float, val graphHeightDp: Float, val trackWidthDp: Float, val trackHeightDp: Float)

    fun axis(mode: CurveEditorLayout.Mode): Axis =
        if (mode == CurveEditorLayout.Mode.SIDE) Axis.HORIZONTAL else Axis.VERTICAL

    /**
     * Место графика из плана делится на график и дорожку. График не становится меньше [CurveEditorLayout.MIN_GRAPH_DP]:
     * на очень маленьком окне дорожка сжимается, а не график.
     */
    fun split(plan: CurveEditorLayout.Plan): Split {
        val ax = axis(plan.mode)
        val gw = plan.graphWidthDp.coerceAtLeast(0f)
        val gh = plan.graphHeightDp.coerceAtLeast(0f)
        return if (ax == Axis.HORIZONTAL) {
            val track = trackSize(gh)
            Split(ax, gw, gh - track - gapFor(track), gw, track)
        } else {
            val track = trackSize(gw)
            Split(ax, gw - track - gapFor(track), gh, track, gh)
        }
    }

    private fun trackSize(side: Float): Float =
        (side - CurveEditorLayout.MIN_GRAPH_DP - TRACK_GAP_DP).coerceIn(0f, TRACK_DP)

    private fun gapFor(track: Float): Float = if (track > 0f) TRACK_GAP_DP else 0f

    /** Доля времени 0..1 для времени анимации [ms] (проход [PERIOD_MS], потом пауза [HOLD_MS] на конце). */
    fun timeAt(ms: Long): Float {
        val cycle = (PERIOD_MS + HOLD_MS).toLong()
        val local = ((ms % cycle) + cycle) % cycle
        return if (local >= PERIOD_MS) 1f else local.toFloat() / PERIOD_MS
    }

    /** Значение кривой (уже с циклом) в доле времени [t]; нечисловое - линейное время. */
    fun value(curve: Curve, t: Float): Float {
        val tt = if (t.isFinite()) t.coerceIn(0f, 1f) else 0f
        val v = runCatching { curve.eval(tt) }.getOrDefault(tt)
        return if (v.isFinite()) v else tt
    }

    /** 0.6.1: кривая, которую показывает шарик: форма редактора [base] с циклом [loop] - та же, что уходит в ключи. */
    fun shown(base: Curve, loop: com.vibetoon.domain.anim.CurveLoop?): Curve = base.looped(loop)

    /** 0.6.1: положение шарика 0..1 для кривой [curve] во время анимации [ms] в окне значений [lo]..[hi]. */
    fun at(curve: Curve, ms: Long, lo: Float, hi: Float): Float = position(value(curve, timeAt(ms)), lo, hi)

    /**
     * 0.6.1: набранный в поле X / Y текст [text] уже означает значение [value] (с точностью поля): поле не перезаписывает
     * набираемое число, а значение, изменённое снаружи (перетаскивание), подставляет.
     */
    fun sameNumber(text: String, value: Float): Boolean {
        val v = text.trim().replace(',', '.').toFloatOrNull() ?: return false
        return kotlin.math.abs(v - value) < 5e-4f
    }

    /** Положение шарика 0..1 вдоль дорожки для значения [v] в окне значений графика [lo]..[hi]. */
    fun position(v: Float, lo: Float, hi: Float): Float {
        if (!v.isFinite() || !lo.isFinite() || !hi.isFinite() || hi - lo < 1e-6f) return 0f
        return ((v - lo) / (hi - lo)).coerceIn(0f, 1f)
    }
}
