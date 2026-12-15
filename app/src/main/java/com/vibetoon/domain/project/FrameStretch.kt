package com.vibetoon.domain.project

import com.vibetoon.domain.anim.TimelineReveal

/**
 * 0.8.7: растяжение покадрового слоя за ручку и длительность каждого кадра.
 *
 * Почему ручка «не реагировала»: красная ручка рамки рисунка рисуется на ВИДИМОМ конце рисунка (рисунок за краем
 * плашки слоя показывается обрезанным - [TimelineReveal.cellStrip]), а касание проверялось по ПОЛНОМУ концу экспозиции.
 * С умной длиной новых слоёв (0.8.6) плашка короче проекта, а последний рисунок без своей длины тянется до конца
 * проекта - ручка на экране и зона касания расходились на десятки кадров: палец на ручке попадал в «тело» рисунка
 * (перенос) или в край плашки. Вторая причина: длина рисунка при протяжке зажималась в 48 кадров - рисунок длиннее
 * (последний, до конца проекта) от первого же движения «прыгал» к 48, и дальше ручка не тянулась.
 *
 * Стало: касание - по тому же видимому отрезку, что и рисунок на экране ([visibleSel]); протяжка ограничена
 * [DRAG_MAX] кадров (и не меньше текущей длины); край плашки слоя следует за краем рисунка, который на нём стоял
 * ([followClip]) - покадровый слой растягивается и сжимается за ручку целиком, одной записью Undo.
 * Длительности отдельных кадров - [setLengths]: следующие рисунки сдвигаются на разницу, их содержимое (файлы),
 * длины и промежутки сохраняются.
 *
 * Чистая логика, unit-тесты (Release087Test).
 */
object FrameStretch {
    /** Наибольшая длина рисунка при протяжке ручки и в листе «Длительность кадров» (10 x шкала «Новый кадр»). */
    const val DRAG_MAX = 480

    /** Предел протяжки для рисунка длиной [len0]: не меньше его текущей длины (длинный рисунок не «прыгает»). */
    fun dragLimit(len0: Int, max: Int = DRAG_MAX): Int = maxOf(max, len0, 1)

    /** Рамка рисунка [sel] ([start, end)) такой, какой её видно на таймлайне при плашке слоя [clipStart, clipEnd). */
    fun visibleSel(sel: IntArray?, clipStart: Int, clipEnd: Int): IntArray? {
        if (sel == null || sel.size < 2) return sel
        val strip = TimelineReveal.cellStrip(sel[0], sel[1], clipStart, clipEnd)
        return intArrayOf(strip.first, strip.second)
    }

    /**
     * Плашка слоя после протяжки рисунка: конец рисунка был [oldEnd], стал [newEnd]. Рисунок доходил до края плашки
     * или заходил за него (ручка стояла на краю) - край плашки едет за рисунком в обе стороны; рисунок вышел за край -
     * плашка растёт до него. Плашка не сжимается, если после нового конца внутри неё начинается другой рисунок
     * ([cells] - рисунки после правки). Плашка не «прямая» (скорость, реверс, стоп-кадр, цикл) - null (не трогаем).
     */
    fun followClip(clip: Clip?, oldEnd: Int, newEnd: Int, cells: List<FrameCell>, duration: Int): Clip? {
        if (clip == null || duration < 1 || newEnd == oldEnd) return null
        if (clip.speed != 1f || clip.reverse || clip.freeze || clip.loop) return null
        val ne = newEnd.coerceIn(clip.start + 1, duration)
        return when {
            ne > clip.end -> Clip.clamped(clip.start, ne, duration, clip)
            oldEnd >= clip.end && ne < clip.end && cells.none { it.start in ne until clip.end } -> Clip.clamped(clip.start, ne, duration, clip)
            else -> null
        }.takeIf { it != clip }
    }

    /**
     * Новые длины кадров покадрового слоя: [lengths] - начало рисунка -> длина (кадры, 1..[DRAG_MAX]). Каждый следующий
     * рисунок сдвигается на накопленную разницу (рипл): файлы, порядок, длины остальных и пустые промежутки между
     * рисунками сохраняются. Последний рисунок без своей длины при сдвиге получает свою длину (иначе он растянулся бы
     * или сжался до конца проекта). Длина проекта растёт при нужде (до [maxDuration]); null - менять нечего или некуда.
     */
    fun setLengths(cells: List<FrameCell>, lengths: Map<Int, Int>, duration: Int, maxDuration: Int,
                   max: Int = DRAG_MAX): FrameRipple.Edit? {
        if (cells.isEmpty() || duration < 1 || lengths.isEmpty()) return null
        val sorted = cells.sortedBy { it.start }
        val ends = FrameMath.endsSorted(sorted, duration)   // финальный аудит 0.8.7: O(n) вместо lengthOf на каждый рисунок
        val out = ArrayList<FrameCell>(sorted.size)
        var shift = 0L
        var target = -1
        for ((i, c) in sorted.withIndex()) {
            val len0 = (ends[i] - c.start).coerceAtLeast(1)
            val want = lengths[c.start]
            val start = c.start + shift
            if (start < 0 || start > Int.MAX_VALUE) return null
            val last = i == sorted.lastIndex
            val cell = when {
                want != null -> {
                    val len = want.coerceIn(1, maxOf(max, len0))
                    if (target < 0) target = start.toInt()
                    val d = len - len0
                    val nc = FrameCell(start.toInt(), c.file, len)
                    shift += d
                    nc
                }
                last && c.hold == 0 && shift != 0L -> FrameCell(start.toInt(), c.file, len0)
                else -> c.copy(start = start.toInt())
            }
            out += cell
        }
        if (out == sorted || target < 0) return null
        val lastCell = out.last()
        val lastEnd = lastCell.start.toLong() + (if (lastCell.hold > 0) lastCell.hold else maxOf(1, duration - lastCell.start)).toLong()
        val need = maxOf(duration.toLong(), lastEnd)
        if (need > maxDuration) return null
        return FrameRipple.Edit(out, target, need.toInt())
    }

    /** Длины всех рисунков = [len] (кнопки «Всем кадрам» листа «Длительность кадров»). */
    fun uniform(cells: List<FrameCell>, len: Int, duration: Int, maxDuration: Int): FrameRipple.Edit? =
        setLengths(cells, cells.associate { it.start to len }, duration, maxDuration)

    /** Строки листа «Длительность кадров»: (начало, длина) по порядку. */
    fun rows(cells: List<FrameCell>, duration: Int): List<IntArray> {
        val sorted = cells.sortedBy { it.start }
        val ends = FrameMath.endsSorted(sorted, duration)   // финальный аудит 0.8.7: O(n) на длинной покадровой
        return sorted.mapIndexed { i, c -> intArrayOf(c.start, (ends[i] - c.start).coerceAtLeast(1)) }
    }
}
