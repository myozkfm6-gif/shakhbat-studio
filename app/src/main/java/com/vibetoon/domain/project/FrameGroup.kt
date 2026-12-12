package com.vibetoon.domain.project

/**
 * 0.4.8: групповые действия над несколькими выделенными рисунками покадрового слоя (выделение - долгое нажатие на
 * рисунок, см. [FrameClipboard.toggle]).
 *
 * Было: выделение работало только для буфера («Копировать» / «Вырезать» / «Вставить»); «Дубль кадра», перенос
 * пальцем, «−/+» длины и ручки рамки правили один рисунок - группу приходилось двигать и удлинять по одному рисунку,
 * каждый шаг - отдельная запись Undo.
 *
 * Стало:
 *  - [duplicate] - копии всех выделенных рисунков (с промежутками между ними и длинами) встают сразу за последним
 *    выделенным, следующие рисунки сдвигаются;
 *  - [move] - группа переносится целиком на [delta] кадров (промежутки внутри группы сохраняются); на новом месте
 *    следующие рисунки сдвигаются, освобождая место (как вставка блока); группа не уходит левее кадра 0;
 *  - [resize] - каждому выделенному рисунку длина меняется на [delta] кадров (не короче 1 и не длиннее maxHold);
 *    рисунки внутри группы и после неё едут вслед - группа остаётся плотной, при укорочении хвост за группой не
 *    двигается (как у одиночного «−»: остаётся пустой промежуток).
 *  Каждый результат - [FrameRipple.Edit]: вызывающий кладёт его одной записью Undo вместе с длиной проекта
 *  (авто-длина - в обе стороны). [Result.starts] - новые начала группы: выделение едет вместе с рисунками.
 *
 * Чистая логика, unit-тесты ([com.vibetoon.Release048FrameGroupTest]).
 */
object FrameGroup {
    /** Правка рисунков [edit] и новые начала выделенных рисунков [starts]. */
    data class Result(val edit: FrameRipple.Edit, val starts: Set<Int>)

    /** Группа - это хотя бы два выделенных рисунка (один рисунок правят обычные действия). */
    fun isGroup(picked: Collection<Int>?, cells: List<FrameCell>): Boolean =
        picked != null && picked.size >= 2 && cells.count { it.start in picked } >= 2

    /** Отрезок группы [первое начало, конец последнего) - для рамки группы на таймлайне. null - не группа. */
    fun span(cells: List<FrameCell>, picked: Collection<Int>, duration: Int): IntArray? {
        val sorted = cells.sortedBy { it.start }
        val inGroup = sorted.filter { it.start in picked }
        if (inGroup.size < 2) return null
        return intArrayOf(inGroup.first().start, FrameMath.end(sorted, inGroup.last(), duration))
    }

    /**
     * Копии выделенных рисунков с файлами [files] (новые имена по порядку рисунков) - сразу за концом последнего
     * выделенного рисунка. null - не группа, файлов не столько, сколько рисунков, или нет места до [maxDuration].
     */
    fun duplicate(cells: List<FrameCell>, picked: Collection<Int>, files: List<String>, duration: Int, maxDuration: Int,
                  maxHold: Int = Int.MAX_VALUE): Result? {
        if (!isGroup(picked, cells)) return null
        val entries = FrameClipboard.take(cells, picked, duration, maxHold)
        if (entries.size != files.size) return null
        val sorted = cells.sortedBy { it.start }
        val last = sorted.last { it.start in picked }
        val at = FrameMath.end(sorted, last, duration)
        val block = FrameClipboard.block(entries, files)
        val edit = FrameRipple.insertBlock(sorted.map { if (it.start in picked) it.copy(hold = lengthIn(sorted, it, duration, maxHold)) else it },
            at, block, duration, maxDuration) ?: return null
        return Result(edit, block.mapTo(LinkedHashSet()) { at + it.start })
    }

    /** Сколько выделенных рисунков создаст [duplicate] (столько новых имён файлов нужно). */
    fun count(cells: List<FrameCell>, picked: Collection<Int>): Int = cells.count { it.start in picked }

    /**
     * Перенос группы на [delta] кадров. Невыделенные рисунки стоят на месте; если группа встаёт на них - те, что
     * начинаются не раньше нового начала группы, сдвигаются вправо ровно настолько, чтобы освободить место.
     * null - не группа, сдвиг 0 (после ограничения кадром 0) или нет места.
     */
    fun move(cells: List<FrameCell>, picked: Collection<Int>, delta: Int, duration: Int, maxDuration: Int,
             maxHold: Int = Int.MAX_VALUE): Result? {
        if (!isGroup(picked, cells)) return null
        val sorted = cells.sortedBy { it.start }
        val first = sorted.first { it.start in picked }.start
        val at = (first.toLong() + delta).coerceIn(0L, maxDuration.toLong()).toInt()
        if (at == first) return null
        val entries = FrameClipboard.take(sorted, picked, duration, maxHold)
        val block = FrameClipboard.block(entries, entries.map { it.file })
        val rest = sorted.filter { it.start !in picked }
        val edit = if (rest.isEmpty()) {
            val out = block.map { FrameCell(at + it.start, it.file, it.hold) }
            val need = out.maxOf { it.start.toLong() + it.hold }
            if (need > maxDuration) return null
            FrameRipple.Edit(out, at, maxOf(duration.toLong(), need).toInt())
        } else {
            // рисунок без своей длины перед группой тянулся до её начала: теперь держит свою прежнюю экспозицию
            val fixed = rest.map { if (it.hold == 0) it.copy(hold = FrameMath.lengthOf(sorted, it, duration).coerceIn(1, maxOf(1, maxHold))) else it }
            FrameRipple.insertBlock(fixed, at, block, duration, maxDuration) ?: return null
        }
        return Result(edit.copy(target = at), block.mapTo(LinkedHashSet()) { at + it.start })
    }

    /**
     * Длина каждого выделенного рисунка меняется на [delta] (1..[maxHold]). Рисунки после изменённого едут на разницу
     * длин внутри группы; за группой - только вправо (удлинение сначала расходует свободный промежуток).
     * null - не группа или ничего не меняется (все упёрлись в 1 / [maxHold]).
     * 0.5.6: [pull] - группа стала короче, и рисунки за ней подтягиваются на освободившиеся кадры
     * ([FrameRipple.PREF_PULL]); [keepTail] - как в [FrameRipple.pulled].
     */
    fun resize(cells: List<FrameCell>, picked: Collection<Int>, delta: Int, duration: Int, maxDuration: Int,
               maxHold: Int = Int.MAX_VALUE, pull: Boolean = false, keepTail: Boolean = false): Result? {
        if (!isGroup(picked, cells) || delta == 0) return null
        val sorted = cells.sortedBy { it.start }
        val lastPicked = sorted.last { it.start in picked }.start
        val out = ArrayList<FrameCell>(sorted.size)
        val starts = LinkedHashSet<Int>()
        var shift = 0L
        var changed = false
        var groupEnd = 0L
        var oldGroupEnd = 0L
        for (c in sorted) {
            if (c.start > lastPicked) break
            val len = lengthIn(sorted, c, duration, maxHold)
            val ns = (c.start + shift).toInt()
            if (c.start in picked) {
                val nl = (len.toLong() + delta).coerceIn(1L, maxOf(1, maxHold).toLong()).toInt()
                if (nl != len) changed = true
                out += FrameCell(ns, c.file, nl)
                starts += ns
                shift += nl - len
                groupEnd = ns.toLong() + nl
                oldGroupEnd = FrameMath.end(sorted, c, duration).toLong()   // 0.5.6: настоящий конец (у длинного рисунка без своей длины - до следующего)
            } else {
                // невыделенный рисунок внутри группы едет вслед и держит свою экспозицию
                out += FrameCell(ns, c.file, if (c.hold == 0) len else c.hold)
            }
        }
        if (!changed) return null
        // хвост за группой: свободный промежуток расходуется первым, укорочение хвост не тянет
        val tail = sorted.filter { it.start > lastPicked }
        val push = tail.firstOrNull()?.let { maxOf(0L, groupEnd - it.start) } ?: 0L
        // 0.5.6: группа стала короче - хвост подтягивается на освободившиеся кадры (промежутки за группой сохраняются)
        val tailShift = if (push == 0L && pull && delta < 0 && tail.isNotEmpty() && groupEnd < oldGroupEnd) groupEnd - oldGroupEnd else push
        val tailLast = tail.lastOrNull()
        for (c in tail) out += if (tailShift < 0 && c === tailLast && c.hold == 0 && keepTail)
            FrameCell((c.start + tailShift).toInt(), c.file, FrameMath.lengthOf(sorted, c, duration).coerceAtLeast(1))   // экспозиция до конца - явной длиной
            else c.copy(start = (c.start + tailShift).toInt())
        val lastEnd = if (tail.isEmpty()) groupEnd else FrameMath.end(sorted, tail.last(), duration) + tailShift
        if (out.any { it.start < 0 } || lastEnd > maxDuration) return null
        // длина проекта не меньше прежней: укорочение решает вызывающий (авто-длина, [FrameRipple] - так же)
        val need = maxOf(duration.toLong(), lastEnd).toInt()
        return Result(FrameRipple.Edit(out, starts.first(), need), starts)
    }

    /** Призрак переноса на таймлайне: отрезки [start, end) выделенных рисунков [picked] из [spans], сдвинутые на [delta] (не левее 0). */
    fun movedSpans(spans: List<IntArray>, picked: Collection<Int>, delta: Int): List<IntArray> {
        val inGroup = spans.filter { it.size >= 2 && it[0] in picked }
        val first = inGroup.minOfOrNull { it[0] } ?: return emptyList()
        val d = maxOf(delta, -first)
        return inGroup.map { intArrayOf(it[0] + d, it[1] + d) }
    }

    /** Призрак длины группы: отрезок [первое начало, новый конец последнего выделенного) после [resize] на [delta]. */
    fun resizedSpan(spans: List<IntArray>, picked: Collection<Int>, delta: Int, maxHold: Int = Int.MAX_VALUE): IntArray? {
        val sorted = spans.filter { it.size >= 2 }.sortedBy { it[0] }
        val inGroup = sorted.filter { it[0] in picked }
        if (inGroup.size < 2) return null
        val lastStart = inGroup.last()[0]
        var shift = 0
        var end = 0
        for (s in sorted) {
            if (s[0] > lastStart) break
            val len = maxOf(1, s[1] - s[0])
            if (s[0] in picked) {
                val nl = (len + delta).coerceIn(1, maxOf(1, maxHold))
                end = s[0] + shift + nl
                shift += nl - len
            }
        }
        return intArrayOf(inGroup.first()[0], end)
    }

    private fun lengthIn(sorted: List<FrameCell>, c: FrameCell, duration: Int, maxHold: Int): Int =
        FrameMath.lengthOf(sorted, c, duration).coerceIn(1, maxOf(1, maxHold))
}
