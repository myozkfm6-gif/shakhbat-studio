package com.vibetoon.domain.paint

import kotlin.math.exp

/**
 * 0.3.0: «Скорость → толщина». Значение настройки [MIN]..[maxFor]: 100 - нейтрально (×1.0), меньше 100 - быстрый
 * штрих тоньше, больше 100 - толще. Множитель радиуса k = 1 + (v - 100) / 100 * s, где s - сглаженная скорость,
 * нормированная к [REF_DP_PER_MS] (0..1). Итог жёстко ограничен [K_MIN]..[K_MAX], а радиус потом ещё и пределами
 * кисти (мин./макс. толщина, [BrushMath.MAX_SIZE]). Чистые функции - unit-тест.
 */
object SpeedThickness {
    const val NEUTRAL = 100
    const val MIN = -100
    /** Предел для обычных кистей. */
    const val MAX = 500
    /** Предел для аэрографа и скринтонов (крупные мягкие/растровые кисти). */
    const val MAX_SPRAY = 1000
    /** Обычный диапазон ползунка (до 200); числовым полем можно ввести до [maxFor]. */
    const val SLIDER_MAX = 200
    /** Скорость (dp/мс), при которой эффект максимален: ~3000 dp/с - быстрый росчерк. */
    const val REF_DP_PER_MS = 3f
    const val K_MIN = 0.05f
    const val K_MAX = 10f

    /** Кисть «аэрограф/скринтон»: пресет, зерно скринтона или мягкая накопительная кисть. */
    fun isSprayLike(p: BrushParams): Boolean =
        p.presetId.startsWith("airbrush") || p.presetId.startsWith("screentone") ||
            p.grain == GrainKind.SCREENTONE || p.grain == GrainKind.SCREENTONE_COARSE ||
            (p.mode == StrokeMode.ACCUMULATE && p.hardness <= 0.2f)

    fun maxFor(p: BrushParams): Int = if (isSprayLike(p)) MAX_SPRAY else MAX

    /** Значение из настроек/файла в допустимый диапазон этой кисти. */
    fun clamp(v: Int, p: BrushParams): Int = v.coerceIn(MIN, maxFor(p))

    /** Ключ «vt_app»: общая настройка «Скорость → толщина» (для кистей без своего значения). */
    const val PREF = "speed_thickness"

    /** Значение из настроек: повреждённое/вне диапазона - в [MIN]..[MAX_SPRAY] (предел кисти применяется в [effective]). */
    fun sanitizePref(v: Int): Int = v.coerceIn(MIN, MAX_SPRAY)

    /** Действующее значение для кисти: своё значение кисти (не 100) главнее общей настройки, итог - в пределах кисти. */
    fun effective(p: BrushParams, global: Int): Int = clamp(if (p.ext.speedSize != NEUTRAL) p.ext.speedSize else sanitizePref(global), p)

    /** Кисть с действующим значением скорости (без изменений - тот же объект: штрих как в 0.2). */
    fun apply(p: BrushParams, global: Int): BrushParams {
        val v = effective(p, global)
        return if (v == p.ext.speedSize) p else p.copy(ext = p.ext.copy(speedSize = v))
    }

    /**
     * Сколько dp экрана в одном пикселе слоя: [screenPxPerLayerPx] (зум и масштаб слоя) / [density]. Скорость в dp/мс
     * не зависит от зума и плотности экрана. Неверные числа - 1.
     */
    fun speedUnit(screenPxPerLayerPx: Float, density: Float): Float {
        val u = screenPxPerLayerPx / density
        return if (u.isFinite() && u > 0f) u.coerceIn(1e-3f, 1e3f) else 1f
    }

    /** Множитель для настройки [setting] и нормированной скорости [speedNorm] (0..1; NaN - 0). */
    fun factor(setting: Int, speedNorm: Float): Float {
        val s = if (speedNorm.isNaN()) 0f else speedNorm.coerceIn(0f, 1f)
        val k = 1f + (setting - NEUTRAL) / 100f * s
        return k.coerceIn(K_MIN, K_MAX)
    }
}

/**
 * Сглаженная скорость пальца/пера (dp/мс) по расстоянию и времени точек штриха.
 *  - dt = 0 (пачка исторических точек с одним временем) не делит на ноль: расстояние копится до [MIN_DT_MS];
 *  - отрицательный dt (сбой часов) сбрасывает отсчёт времени без обновления;
 *  - мгновенная скорость ограничена [V_MAX] (скачок при касании/отрыве);
 *  - первые [RAMP_MS] после касания сглаживание вдвое сильнее (первый отрезок часто «прыгает»);
 *  - экспоненциальное сглаживание: alpha = 1 - exp(-dt / tau).
 */
class StrokeSpeed(private val tauMs: Float = 45f) {
    companion object {
        const val MIN_DT_MS = 4L
        const val MAX_DT_MS = 150L
        const val RAMP_MS = 24L
        const val V_MAX = 8f
    }

    var smoothed = 0f
        private set
    private var lastT = -1L
    private var startT = -1L
    private var acc = 0f

    fun reset(t: Long) { smoothed = 0f; lastT = t; startT = t; acc = 0f }

    /** Новая точка: [distDp] от прошлой точки, время [t] (мс). Возвращает сглаженную скорость. */
    fun sample(distDp: Float, t: Long): Float {
        if (lastT < 0) { reset(t); return smoothed }
        if (distDp.isFinite() && distDp > 0f) acc += distDp
        val dt = t - lastT
        if (dt < 0) { lastT = t; acc = 0f; return smoothed }
        if (dt < MIN_DT_MS) return smoothed
        val span = dt.coerceAtMost(MAX_DT_MS).toFloat()
        // долгая пауза: скорость считается по реальному dt (палец стоял) - она маленькая, а не огромная
        val v = (acc / dt.toFloat()).coerceIn(0f, V_MAX)
        var alpha = 1f - exp(-span / tauMs)
        if (t - startT < RAMP_MS) alpha *= 0.5f
        smoothed += alpha * (v - smoothed)
        lastT = t
        acc = 0f
        return smoothed
    }

    fun normalized(): Float = (smoothed / SpeedThickness.REF_DP_PER_MS).coerceIn(0f, 1f)
}
