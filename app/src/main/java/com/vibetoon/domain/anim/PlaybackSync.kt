package com.vibetoon.domain.anim

import kotlin.math.roundToInt

/**
 * 0.4.0: синхронизация кадра Play с часами и с готовностью рисунков (покадровая анимация на 12/24/30/60 FPS).
 *
 * Что было: кадр Play брался только по часам ([PlaybackMath.frameAt]). Если сборка кадра или подмена рисунка
 * покадрового слоя не успевали за вызов Choreographer, часы «перепрыгивали» короткий кадр: рисунок длиной 1-3 кадра
 * на 24 FPS не показывался совсем или мелькал вместе со сценой соседнего кадра. На 60 FPS при частоте экрана 60 Гц
 * дрожание vsync давало пары «повтор + пропуск» (floor от времени ровно на границе кадра).
 *
 * Теперь:
 *  - [elapsedFrames] - кадров от старта по часам с запасом в полпериода vsync: на границе кадра дрожание вызова
 *    Choreographer больше не даёт повтор и следом пропуск;
 *  - [next] - какой кадр показать: если показ отстаёт от часов не больше чем на [maxLag] кадров, кадры идут подряд
 *    (короткий рисунок не пропускается, показ догоняет часы за следующие vsync); пока рисунки уже показанного кадра
 *    не загружены ([ready] = false), кадр держится не дольше [maxHoldNanos]; большое отставание (тяжёлый проект,
 *    фризы) - сразу кадр часов, чтобы звук и картинка не расходились.
 * Чистая логика - JVM-тесты.
 */
object PlaybackSync {
    private const val SECOND = 1_000_000_000L

    /** Кадров от старта по часам; [vsyncNanos] - период обновления экрана (0 - без запаса). */
    fun elapsedFrames(elapsedNanos: Long, fps: Int, vsyncNanos: Long): Long {
        if (elapsedNanos <= 0L) return 0L
        val f = fps.coerceAtLeast(1)
        // запас не больше половины кадра анимации: первый кадр не укорачивается заметно
        val half = (vsyncNanos.coerceAtLeast(0L) / 2).coerceAtMost(SECOND / f / 2)
        return (elapsedNanos + half) * f / SECOND
    }

    /** Насколько показ может отставать от часов, догоняя кадрами подряд: десятая доля секунды, не меньше 2 кадров. */
    fun maxLag(fps: Int): Int = maxOf(2, (fps.coerceAtLeast(1) * 0.1f).roundToInt())

    /** Сколько держать кадр, пока его рисунки грузятся: полтора кадра, в пределах 20-100 мс. */
    fun maxHoldNanos(fps: Int): Long = (SECOND * 3 / (2L * fps.coerceAtLeast(1))).coerceIn(20_000_000L, 100_000_000L)

    /** На сколько кадров часы [target] впереди показанного [shown] внутри диапазона [first]..[last] (с циклом - через конец). */
    fun ahead(target: Int, shown: Int, first: Int, last: Int, looping: Boolean): Int = when {
        target == shown -> 0
        target > shown -> target - shown
        looping && last >= first -> (last - shown) + (target - first) + 1
        else -> 0
    }

    /**
     * Кадр для показа на этом vsync. [target] - кадр часов, [shown] - уже показанный, [ready] - рисунки показанного
     * кадра загружены, [heldNanos] - сколько кадр уже ждёт загрузки.
     */
    fun next(target: Int, shown: Int, ready: Boolean, heldNanos: Long, fps: Int, first: Int, last: Int, looping: Boolean): Int {
        if (last < first) return target
        if (shown < first || shown > last) return target
        val d = ahead(target, shown, first, last, looping)
        if (d <= 0) return shown
        if (!ready && heldNanos < maxHoldNanos(fps)) return shown
        if (d > maxLag(fps)) return target
        return if (shown >= last) (if (looping) first else last) else shown + 1
    }

    // ---- 0.4.8: Play на 24 FPS и ниже - короткие рисунки (1-3 кадра) больше не «проскакивают» ----

    /** До какой частоты кадров включается мягкое догоняние [nextPaced]. */
    const val PACED_MAX_FPS = 24

    /**
     * Отставание, которое на низкой частоте догоняется кадрами подряд: четверть секунды, не меньше 3 кадров (24 FPS - 6,
     * 12 FPS - 3). На 24 FPS один кадр длится 42 мс, и прежний предел в 2 кадра (83 мс) срабатывал от одной подгрузки
     * рисунка: показ прыгал к часам, и рисунок длиной 1-2 кадра не показывался совсем.
     */
    fun pacedLag(fps: Int): Int = maxOf(3, (fps.coerceAtLeast(1) * 0.25f).roundToInt())

    /**
     * Меньше скольких наносекунд кадр не показывается, пока показ догоняет часы: половина кадра анимации (24 FPS -
     * 21 мс, на 60 Гц это 2 vsync). Раньше при догонянии кадры шли по одному vsync (17 мс) - короткий рисунок мелькал.
     */
    fun minShowNanos(fps: Int): Long = SECOND / (2L * fps.coerceAtLeast(1))

    /**
     * [next] с мягким догонянием для [fps] не выше [PACED_MAX_FPS]: [shownNanos] - сколько уже показан кадр [shown].
     * Кадр, показанный меньше [minShowNanos], держится; отставание до [pacedLag] кадров догоняется подряд (не прыжком).
     * Для частоты выше - ровно [next].
     */
    fun nextPaced(target: Int, shown: Int, ready: Boolean, heldNanos: Long, shownNanos: Long, fps: Int, first: Int, last: Int, looping: Boolean): Int {
        if (fps > PACED_MAX_FPS) return next(target, shown, ready, heldNanos, fps, first, last, looping)
        if (last < first) return target
        if (shown < first || shown > last) return target
        val d = ahead(target, shown, first, last, looping)
        if (d <= 0) return shown
        if (d > pacedLag(fps)) return target
        if (!ready && heldNanos < maxHoldNanos(fps)) return shown
        if (d > 1 && shownNanos < minShowNanos(fps)) return shown
        return if (shown >= last) (if (looping) first else last) else shown + 1
    }
}
