package com.vibetoon.domain.anim

import com.vibetoon.domain.project.Clip

/**
 * 0.8.4: край одной плашки из выделенных тянет края всех выделенных плашек (как в Alight Motion).
 *
 * Было: при нескольких выделенных слоях перенос за середину двигал все плашки ([MainViewModel.moveClipTo]), а край
 * менял только плашку под пальцем - чтобы укоротить или удлинить десять частей персонажа, каждую тянули отдельно.
 *
 * Стало: тот же край (начало или конец) всех выделенных плашек сдвигается на ту же разницу кадров, что у плашки под
 * пальцем (синхронно). Сдвиг ограничен так, чтобы ни одна плашка не стала короче [Clip.MIN_LENGTH] и не вышла за
 * [0, duration): упёрлась одна - останавливаются все, взаимное расположение не ломается. Ключи при обрезке краёв
 * не двигаются (как у одной плашки). Чистая логика.
 */
object ClipGroupEdge {
    const val START = 1
    const val END = 2

    /**
     * Допустимый сдвиг края [edge] на [want] кадров для всех [clips]: ограничен самой «тесной» плашкой.
     * [duration] - длина проекта (конец не дальше неё).
     */
    fun clampDelta(clips: Collection<Clip>, edge: Int, want: Int, duration: Int): Int {
        if (clips.isEmpty() || want == 0) return 0
        var lo = Int.MIN_VALUE
        var hi = Int.MAX_VALUE
        val d = duration.coerceAtLeast(Clip.MIN_LENGTH)
        for (c in clips) {
            if (edge == START) {
                lo = maxOf(lo, -c.start)                                   // начало не раньше 0
                hi = minOf(hi, c.end - Clip.MIN_LENGTH - c.start)           // не короче MIN_LENGTH
            } else {
                lo = maxOf(lo, c.start + Clip.MIN_LENGTH - c.end)
                hi = minOf(hi, d - c.end)                                  // конец не дальше проекта
            }
        }
        if (lo > hi) return 0
        return want.coerceIn(minOf(lo, 0), maxOf(hi, 0))
    }

    /** Плашки после сдвига края [edge] на [delta] (уже ограниченного [clampDelta]); остальные поля плашек не меняются. */
    fun apply(clips: Map<Int, Clip>, edge: Int, delta: Int): Map<Int, Clip> {
        if (delta == 0) return clips
        return clips.mapValues { (_, c) -> if (edge == START) c.copy(start = c.start + delta) else c.copy(end = c.end + delta) }
    }

    /** Какой край тянут: начало плашки [old] сменилось -> START, конец -> END, ничего - 0. */
    fun edgeOf(old: Clip, start: Int, end: Int): Int = when {
        start != old.start && end == old.end -> START
        end != old.end && start == old.start -> END
        else -> 0
    }
}
