package com.vibetoon.domain.project

/**
 * Спринт 66: правка рисунков покадрового слоя со сдвигом следующих (как в листе экспозиции).
 *
 * Было:
 *  - «+ Кадр» / «Дубль кадра» искали ПЕРВЫЙ СВОБОДНЫЙ кадр после текущего рисунка. Если сразу за ним стоял следующий
 *    рисунок (1, 2, 3 подряд), новый уезжал дальше — между 2-м и 3-м (или после 3-го), а не сразу за текущим;
 *  - «+» длины рисунка упиралась в следующий рисунок и молча ничего не делала («удлинить задний кадр, когда впереди
 *    уже что-то есть» — тупик); последний рисунок не удлинялся за конец проекта;
 *  - рисунки на таймлайне нельзя было перетащить.
 *
 * Стало: новый рисунок встаёт сразу за текущим, следующие сдвигаются ровно настолько, чтобы освободить ему место
 * (свободный промежуток расходуется первым); «+» длины так же сдвигает следующие; рисунок можно перенести на другой
 * кадр (на начало другого рисунка — меняются местами). Если рисунки уходят за конец проекта, проект удлиняется (до
 * [maxDuration]); не хватает и этого — null (ничего не меняется, вызывающий сообщает причину).
 *
 * Чистая логика, unit-тесты.
 */
object FrameRipple {
    /** [cells] - новый список (по кадрам), [target] - кадр нового/изменённого рисунка, [duration] - длина проекта после правки. */
    data class Edit(val cells: List<FrameCell>, val target: Int, val duration: Int)

    /**
     * 0.5.6: настройка «Подтягивать следующие рисунки при укорочении» (vt_app, по умолчанию вкл.). Вкл. - укороченный
     * рисунок («−», правая ручка рамки, группа) освобождает кадры, и следующие рисунки слоя сдвигаются влево ровно на
     * столько же (промежутки между ними и пустые кадры, заданные вручную, сохраняются). Выкл. - как раньше: следующие
     * рисунки стоят на своих кадрах, остаётся пустой промежуток. Попадает в «Резервную копию вручную» вместе с настройками.
     */
    const val PREF_PULL = "frame_pull_on_shrink"
    const val PULL_DEFAULT = true

    /**
     * 0.5.6: сдвиг влево рисунков [after] на [pull] кадров (pull > 0). У последнего рисунка без своей длины (тянулся до
     * конца проекта) при [keepTail] экспозиция сохраняется явной длиной - тогда длина проекта может уменьшиться вслед
     * (авто-длина решает вызывающий); без [keepTail] он по-прежнему тянется до конца проекта.
     */
    fun pulled(sorted: List<FrameCell>, after: (FrameCell) -> Boolean, pull: Int, duration: Int, keepTail: Boolean): List<FrameCell> {
        if (pull <= 0) return sorted
        val last = sorted.lastOrNull()
        return sorted.map { c ->
            if (!after(c)) c
            else if (c === last && c.hold == 0 && keepTail) FrameCell(c.start - pull, c.file, FrameMath.lengthOf(sorted, c, duration).coerceAtLeast(1))
            else c.copy(start = c.start - pull)
        }
    }

    /** Кадр сразу за экспозицией рисунка на [frame] (в пустом промежутке и до первого рисунка — сам [frame]). */
    fun slotAfter(cells: List<FrameCell>, frame: Int, duration: Int): Int {
        val sorted = cells.sortedBy { it.start }
        val a = FrameMath.active(sorted, frame) ?: return frame.coerceAtLeast(0)
        return when {
            frame < a.start -> frame.coerceAtLeast(0)
            FrameMath.visible(sorted, frame, duration) == null -> frame
            a.hold > 0 -> FrameMath.end(sorted, a, duration)
            else -> frame + 1   // рисунок без своей длины тянется до следующего: новый - на кадр после плейхеда
        }
    }

    /**
     * «+ Кадр» / «Дубль кадра»: рисунок [file] длиной [hold] сразу за текущим (см. [slotAfter]); следующие рисунки
     * сдвигаются на столько, на сколько новый заходит на них.
     */
    fun insertAfter(cells: List<FrameCell>, frame: Int, file: String, hold: Int, duration: Int, maxDuration: Int): Edit? {
        if (hold < 1 || duration < 1) return null
        val sorted = cells.sortedBy { it.start }
        val target = slotAfter(sorted, frame, duration)
        val next = sorted.firstOrNull { it.start >= target }
        val shift = if (next == null) 0 else maxOf(0, target + hold - next.start)
        val moved = sorted.map { if (it.start >= target) it.copy(start = it.start + shift) else it }
        val out = (moved + FrameCell(target, file, hold)).sortedBy { it.start }
        return fit(out, target, shiftedDuration(sorted, target, shift, duration), maxDuration)
    }

    /**
     * Новая длина [length] рисунка на [frame]. Удлинение сдвигает следующие рисунки (сначала расходуется свободный
     * промежуток); укорочение оставляет пустой промежуток (как раньше: следующие рисунки стоят на своих кадрах).
     * 0.5.6: [pull] - укорочение подтягивает следующие рисунки на освободившиеся кадры (см. [PREF_PULL], [pulled]).
     */
    fun resize(cells: List<FrameCell>, frame: Int, length: Int, duration: Int, maxDuration: Int,
               pull: Boolean = false, keepTail: Boolean = false): Edit? {
        if (length < 1 || duration < 1) return null
        val sorted = cells.sortedBy { it.start }
        val a = FrameMath.active(sorted, frame) ?: return null
        val next = sorted.firstOrNull { it.start > a.start }
        val newEnd = a.start.toLong() + length
        if (newEnd > maxDuration) return null
        if (pull && next != null) {
            val freed = FrameMath.lengthOf(sorted, a, duration) - length
            if (freed > 0) {
                val out = pulled(sorted, { it.start > a.start }, freed, duration, keepTail).map { if (it === a) it.copy(hold = length) else it }
                return fit(out, a.start, duration, maxDuration)
            }
        }
        val shift = if (next == null) 0 else maxOf(0L, newEnd - next.start).toInt()
        val out = sorted.map {
            when {
                it == a -> it.copy(hold = length)
                it.start > a.start -> it.copy(start = it.start + shift)
                else -> it
            }
        }
        // последний рисунок может удлинить проект (его конец - конец экспозиции)
        val need = if (next == null) newEnd.toInt() else shiftedDuration(sorted, a.start + 1, shift, duration)
        return fit(out, a.start, maxOf(duration, need), maxDuration)
    }

    /**
     * 0.3.3: левая ручка красной рамки - рисунок, начинающийся на [start], начинается с [newStart], а его конец
     * остаётся на месте (длина = конец - начало). Влево рисунок растягивается только в пустой промежуток перед ним
     * (на предыдущий рисунок не заходит), вправо - не короче 1 кадра; длина не больше [maxHold]. Начало упирается в
     * границу - берётся ближайший допустимый кадр. null - рисунка нет или менять нечего.
     */
    fun resizeStart(cells: List<FrameCell>, start: Int, newStart: Int, duration: Int, maxDuration: Int, maxHold: Int = Int.MAX_VALUE): Edit? {
        if (duration < 1 || maxHold < 1) return null
        val sorted = cells.sortedBy { it.start }
        val i = sorted.indexOfFirst { it.start == start }
        if (i < 0) return null
        val c = sorted[i]
        val end = FrameMath.end(sorted, c, duration)
        val prevEnd = if (i == 0) 0 else FrameMath.end(sorted, sorted[i - 1], duration)
        val lo = maxOf(prevEnd, end - maxHold, 0)
        val hi = end - 1
        if (lo > hi) return null
        val ns = newStart.coerceIn(lo, hi)
        if (ns == c.start && (c.hold == 0 || c.hold == end - ns)) return null
        val out = sorted.map { if (it === c) FrameCell(ns, c.file, end - ns) else it }
        return fit(out, ns, duration, maxDuration)
    }

    /** 0.3.3: длина рисунка при перетаскивании правой ручки на [dxFrames] кадров (1..[maxHold]). */
    fun draggedLength(len0: Int, dxFrames: Int, maxHold: Int): Int =
        (len0.toLong() + dxFrames).coerceIn(1L, maxOf(1, maxHold).toLong()).toInt()

    /**
     * 0.3.3: какая ручка красной рамки под пальцем: 1 - левая (у [x0]), 2 - правая (у [x1]), null - ни одна (дальше
     * [reach]). Ближе к какой - та и берётся; у узкого рисунка (уже двух ручек) правая важнее при равенстве -
     * удлинение нужнее.
     */
    fun edgeHandle(x: Float, x0: Float, x1: Float, reach: Float): Int? {
        if (!x.isFinite() || !x0.isFinite() || !x1.isFinite() || reach <= 0f) return null
        val dl = kotlin.math.abs(x - x0)
        val dr = kotlin.math.abs(x - x1)
        return when {
            dr <= reach && dr <= dl -> 2
            dl <= reach -> 1
            else -> null
        }
    }

    /**
     * Перенос рисунка, начинающегося на [from], на кадр [to] (перетаскивание на таймлайне). На начало другого рисунка —
     * рисунки меняются местами (вместе с длинами). null - переносить нечего или некуда.
     */
    fun move(cells: List<FrameCell>, from: Int, to: Int, duration: Int, maxDuration: Int): Edit? {
        if (to < 0 || from == to) return null
        val sorted = cells.sortedBy { it.start }
        val c = sorted.firstOrNull { it.start == from } ?: return null
        val other = sorted.firstOrNull { it.start == to }
        val out = sorted.map {
            when {
                it === c -> it.copy(start = to)
                other != null && it === other -> it.copy(start = from)
                else -> it
            }
        }.sortedBy { it.start }
        return fit(out, to, maxOf(duration, to + 1), maxDuration)
    }

    /**
     * Какой рисунок взят пальцем на таймлайне: ближайшее к [x] начало рисунка (центр его квадрата) в пределах [reach]
     * пикселей. Если край плашки ([clipStartX] / [clipEndX]) ближе к пальцу, чем центр квадрата, - null (палец тянет край).
     */
    fun hitCell(starts: List<Int>, x: Float, frameWPx: Float, reach: Float, clipStartX: Float, clipEndX: Float): Int? {
        if (frameWPx <= 0f || !x.isFinite()) return null
        val best = starts.minByOrNull { kotlin.math.abs((it + 0.5f) * frameWPx - x) } ?: return null
        val d = kotlin.math.abs((best + 0.5f) * frameWPx - x)
        if (d > reach) return null
        if (kotlin.math.abs(x - clipStartX) < d || kotlin.math.abs(x - clipEndX) < d) return null
        return best
    }

    /**
     * 0.3.6: что взято пальцем на полоске рисунков выбранного слоя. [mode]: 1 / 2 - левая / правая ручка красной рамки
     * рисунка под плейхедом, 3 - перенос рисунка, начинающегося на [start].
     */
    data class CellHit(val mode: Int, val start: Int, val instant: Boolean = true)

    /**
     * 0.3.6: касание полоски рисунков. Было: ручки рамки ([edgeHandle], до 18 dp) накрывали квадрат начала рисунка под
     * плейхедом - а перенос брался только за этот квадрат ([hitCell]); выделенный рисунок нельзя было перенести вовсе,
     * остальные - только точным попаданием в квадрат начала. Стало: перенос - за любое место тела рисунка
     * ([spans]: начало, конец (не включая)); у выделенного [sel] ручки - узкие полоски у краёв (не больше трети ширины)
     * и чуть снаружи (половина [handleReach]), середина - перенос сразу. У невыделенного рисунка квадрат начала - перенос
     * сразу, остальное тело - [CellHit.instant] = false: перенос после долгого нажатия, быстрый свайп листает таймлайн. У края плашки ([clipStartX] / [clipEndX], ближе
     * половины [clipGrab]) касание остаётся плашке. Долгое нажатие на ручку тоже переносит (решает жест).
     */
    fun cellHit(spans: List<IntArray>, sel: IntArray?, x: Float, frameWPx: Float, handleReach: Float, reach: Float,
                clipStartX: Float, clipEndX: Float, clipGrab: Float): CellHit? {
        if (frameWPx <= 0f || !x.isFinite()) return null
        if (sel != null && sel.size >= 2) {
            val x0 = sel[0] * frameWPx; val x1 = sel[1] * frameWPx
            val inner = minOf(handleReach, (x1 - x0) * 0.3f)
            val outer = handleReach / 2f
            when {
                x < x0 && x0 - x <= outer -> return CellHit(1, sel[0])
                x > x1 && x - x1 <= outer -> return CellHit(2, sel[0])
                x in x0..x1 -> return when {
                    x1 - x <= inner && x1 - x <= x - x0 -> CellHit(2, sel[0])   // узкий рисунок: правая важнее (удлинение)
                    x - x0 <= inner -> CellHit(1, sel[0])
                    else -> CellHit(3, sel[0])
                }
            }
        }
        val body = spans.firstOrNull { it.size >= 2 && x >= it[0] * frameWPx && x < it[1] * frameWPx }
        if (body != null) {
            // край плашки ближе половины clipGrab и ближе центра квадрата начала - касание плашке
            val dStart = kotlin.math.abs((body[0] + 0.5f) * frameWPx - x)
            val dl = kotlin.math.abs(x - clipStartX); val dr = kotlin.math.abs(x - clipEndX)
            if ((dl < clipGrab / 2f && dl < dStart) || (dr < clipGrab / 2f && dr < dStart)) return null
            // квадрат начала - перенос сразу (как раньше); остальное тело - после долгого нажатия (быстрый свайп листает таймлайн)
            return CellHit(3, body[0], instant = dStart <= reach)
        }
        return hitCell(spans.map { it[0] }, x, frameWPx, reach, clipStartX, clipEndX)?.let { CellHit(3, it) }
    }

    /**
     * 0.3.6: кадр, куда встаёт вставка из буфера: на плейхеде, если он на начале рисунка, в пустом промежутке или до
     * первого рисунка; если плейхед внутри рисунка - сразу за ним (рисунок не разрезается), как «Дубль кадра».
     */
    fun pastePoint(cells: List<FrameCell>, frame: Int, duration: Int): Int {
        val sorted = cells.sortedBy { it.start }
        val f = frame.coerceAtLeast(0)
        val a = FrameMath.active(sorted, f) ?: return f
        if (f <= a.start) return f
        if (FrameMath.visible(sorted, f, duration) == null) return f
        return slotAfter(sorted, f, duration)
    }

    /**
     * 0.3.6: вставка блока рисунков [block] (start - сдвиг от начала блока, hold - длина) с кадра [at]: рисунки с
     * началом от [at] сдвигаются ровно настолько, чтобы освободить место (свободный промежуток расходуется первым).
     */
    fun insertBlock(cells: List<FrameCell>, at: Int, block: List<FrameCell>, duration: Int, maxDuration: Int): Edit? {
        if (block.isEmpty() || at < 0 || duration < 1 || block.any { it.start < 0 }) return null
        val span = block.maxOf { it.start.toLong() + maxOf(1, it.hold) }
        if (at + span > maxDuration) return null
        val sorted = cells.sortedBy { it.start }
        val next = sorted.firstOrNull { it.start >= at }
        val shift = if (next == null) 0 else maxOf(0L, at + span - next.start).toInt()
        val moved = sorted.map { if (it.start >= at) it.copy(start = it.start + shift) else it }
        val out = (moved + block.map { FrameCell(at + it.start, it.file, maxOf(1, it.hold)) }).sortedBy { it.start }
        val need = maxOf(shiftedDuration(sorted, at, shift, duration).toLong(), at + span).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        return fit(out, at, need, maxDuration)
    }

    /**
     * Длина проекта после сдвига рисунков с кадра [from] на [shift]: последний рисунок сохраняет свою экспозицию
     * целиком (в том числе рисунок без своей длины, тянувшийся до конца проекта).
     */
    private fun shiftedDuration(sorted: List<FrameCell>, from: Int, shift: Int, duration: Int): Int {
        val last = sorted.lastOrNull() ?: return duration
        if (shift <= 0 || last.start < from) return duration
        val lastEnd = FrameMath.end(sorted, last, duration).toLong()
        return minOf(Int.MAX_VALUE.toLong(), maxOf(duration.toLong(), lastEnd + shift)).toInt()
    }

    /** Проверка итога: начала разные, не отрицательные; длина проекта - до последнего начала (и не больше предела). */
    private fun fit(out: List<FrameCell>, target: Int, duration: Int, maxDuration: Int): Edit? {
        if (out.isEmpty() || out.first().start < 0) return null
        for (i in 1 until out.size) if (out[i].start == out[i - 1].start) return null
        val last = out.last()
        val need = maxOf(duration.toLong(), last.start + maxOf(1L, last.hold.toLong()))
        if (need > maxDuration) return null
        return Edit(out, target, need.toInt())
    }
}
