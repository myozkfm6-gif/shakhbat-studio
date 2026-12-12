package com.vibetoon.domain.anim

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * 0.3.4: масштаб графика кривой по вертикали. Время (X) всегда 0..1 - усики не выходят за левый и правый край (время не
 * течёт назад), значение (Y) может выходить за 0..1 - перелёт (overshoot) и замах. Окно графика показывает 0..1 с
 * небольшим запасом и расширяется, чтобы перелёт и усики были видны целиком (но не дальше пределов правки [-1, 2]).
 * Окно не меняется во время жеста: редактор пересчитывает его до касания и после отпускания (точка не уезжает из-под пальца).
 */
object CurveView {
    const val BASE_MIN = -0.25f
    const val BASE_MAX = 1.25f
    const val LIMIT_MIN = -1.15f
    const val LIMIT_MAX = 2.15f

    /** Пределы значения при правке узлов и усиков (как в [CurveHit.drag]). */
    const val EDIT_MIN = -1f
    const val EDIT_MAX = 2f

    /** Видимый диапазон значений для кривой. */
    fun range(c: Curve): Pair<Float, Float> {
        val (lo, hi) = c.extent()
        val pad = maxOf(0.1f, (hi - lo) * 0.06f)
        return minOf(BASE_MIN, lo - pad).coerceAtLeast(LIMIT_MIN) to maxOf(BASE_MAX, hi + pad).coerceAtMost(LIMIT_MAX)
    }

    /** Шаг сетки значений (25 %): окно графика меняется только целыми шагами - подписи сетки не «плывут». */
    const val STEP = 0.25f

    /**
     * 0.3.7: окно графика, выровненное по сетке: [range] с расширением наружу до ближайших 25 %. Мелкое движение узла,
     * усика или ползунка физики больше не меняет окно (раньше каждое изменение кривой чуть-чуть сдвигало границы - сетка,
     * подписи и сама кривая дрожали).
     */
    fun snapped(c: Curve): Pair<Float, Float> {
        val (lo, hi) = range(c)
        val a = (kotlin.math.floor(lo / STEP + 1e-3f) * STEP).coerceAtLeast(LIMIT_MIN)
        val b = (kotlin.math.ceil(hi / STEP - 1e-3f) * STEP).coerceAtMost(LIMIT_MAX)
        return a to b
    }

    /**
     * 0.3.7: следующее окно графика с гистерезисом: если кривая не помещается - окно сразу расширяется до [target];
     * если стала меньше - окно сжимается, только когда лишнего места больше [slack] (по умолчанию - один шаг сетки).
     * Так перелёт, который колеблется около границы, не заставляет окно прыгать туда-сюда. Выбор пресета, вставка и сброс
     * передают [slack] = 0 (окно сразу по новой кривой).
     */
    fun settle(current: Pair<Float, Float>, target: Pair<Float, Float>, slack: Float = STEP): Pair<Float, Float> {
        val (cl, ch) = current
        val (tl, th) = target
        if (!cl.isFinite() || !ch.isFinite() || ch <= cl) return target
        val lo = when { tl < cl -> tl; cl < tl - slack - 1e-4f -> tl; else -> cl }
        val hi = when { th > ch -> th; ch > th + slack + 1e-4f -> th; else -> ch }
        return lo to hi
    }

    /** Горизонтальные линии сетки (шаг 25 %, в пределах окна); 0 и 1 - всегда. */
    fun gridLines(lo: Float, hi: Float): List<Float> {
        if (!lo.isFinite() || !hi.isFinite() || hi <= lo) return listOf(0f, 1f)
        val out = ArrayList<Float>()
        var k = ceil(lo * 4f - 1e-4f).toInt()
        val end = floor(hi * 4f + 1e-4f).toInt()
        while (k <= end && out.size < 40) { out += k / 4f; k++ }
        if (0f !in out) out += 0f
        if (1f !in out) out += 1f
        return out.sorted()
    }

    /** Подпись значения: доля пути в процентах (100 % - конечное значение ключа). */
    fun percent(v: Float): String = if (v.isFinite()) "${(v * 100f).roundToInt()}%" else "-"

    /** Перелёт выше цели (доля пути) и замах ниже начала; 0 - нет. */
    fun overshoot(c: Curve): Float = (maxCurve(c) - 1f).let { if (it > 0.004f) it else 0f }
    fun undershoot(c: Curve): Float = (-minCurve(c)).let { if (it > 0.004f) it else 0f }

    private fun maxCurve(c: Curve): Float { var m = 1f; for (i in 0..128) m = maxOf(m, c.eval(i / 128f)); return m }
    private fun minCurve(c: Curve): Float { var m = 0f; for (i in 0..128) m = minOf(m, c.eval(i / 128f)); return m }
}
