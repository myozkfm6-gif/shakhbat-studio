package com.vibetoon.domain.project

/**
 * 0.8.6: «Зациклить» (Make cycle / Recycle, как в Toon Boom и ToonSquid) для покадрового слоя.
 *
 * Было: чтобы повторить шаг ходьбы или мерцание, рисунки дублировали («Дубль группы») или копировали и вставляли:
 * каждая копия - отдельный PNG, правка исходника не доходила до повторов, а проект рос на размер всех копий.
 *
 * Стало: [make] ставит [repeats] повторов выделенных рисунков (или рисунка на плейхеде) сразу за ними. Повтор - это
 * те же файлы рисунков ([FrameCell.file] тот же), а не копии: дорисовали рисунок в исходнике или в любом повторе -
 * изменились все (файл один), места на диске повторы не занимают. Промежутки между рисунками и их длины
 * сохраняются, следующие рисунки сдвигаются, как при вставке блока ([FrameRipple.insertBlock]); с авто-длиной проект
 * растёт. Отвязать повтор - «Вставить картинку в рисунок» или «Дубль кадра» на нём (оба делают новый файл).
 *
 * Правка - одна запись Undo (как у «Дубль группы»). [linked] - начала рисунков, чей файл стоит больше чем в одном
 * месте слоя: для подсказки на дорожке и тестов. Чистая логика, unit-тесты ([com.vibetoon.Release086Test]).
 */
object FrameCycle {
    /** Наибольшее число повторов за одно действие (меню предлагает 1-3; больше - повторить действие). */
    const val MAX_REPEATS = 16

    /**
     * Повторы выделенных [picked] рисунков [repeats] раз сразу за последним выделенным. null - нечего повторять,
     * [repeats] вне 1..[MAX_REPEATS] или нет места до [maxDuration]. [FrameGroup.Result.starts] - начала всех повторов
     * (выделение переходит на них, чтобы следующее действие работало с ними).
     */
    fun make(cells: List<FrameCell>, picked: Collection<Int>, repeats: Int, duration: Int, maxDuration: Int,
             maxHold: Int = Int.MAX_VALUE): FrameGroup.Result? {
        if (repeats !in 1..MAX_REPEATS || duration < 1) return null
        val sorted = cells.sortedBy { it.start }
        val entries = FrameClipboard.take(sorted, picked, duration, maxHold)
        if (entries.isEmpty()) return null
        val span = spanOf(entries)
        if (span < 1) return null
        val last = sorted.last { it.start in picked }
        val at = FrameMath.end(sorted, last, duration)
        val block = ArrayList<FrameCell>(entries.size * repeats)
        for (k in 0 until repeats) for (e in entries) block += FrameCell(k * span + e.offset, e.file, e.length)
        // у выделенных рисунков фиксируется длина: без неё рисунок «до следующего» растянулся бы на весь повтор
        val fixed = sorted.map { if (it.start in picked) it.copy(hold = FrameMath.lengthOf(sorted, it, duration).coerceIn(1, maxOf(1, maxHold))) else it }
        val edit = FrameRipple.insertBlock(fixed, at, block, duration, maxDuration) ?: return null
        return FrameGroup.Result(edit, block.mapTo(LinkedHashSet()) { at + it.start })
    }

    private fun spanOf(entries: List<FrameClipboard.Entry>): Int = entries.maxOf { it.offset + it.length }

    /**
     * 0.8.18: длина одного цикла в кадрах (от начала первого выделенного рисунка до конца последнего, с промежутками) и
     * начало цикла. null - нечего повторять. Для окна «Своя длина цикла»: показать длину одного цикла и итог.
     */
    fun cycleOf(cells: List<FrameCell>, picked: Collection<Int>, duration: Int, maxHold: Int = Int.MAX_VALUE): IntArray? {
        val sorted = cells.sortedBy { it.start }
        val entries = FrameClipboard.take(sorted, picked, duration, maxHold)
        if (entries.isEmpty()) return null
        val span = spanOf(entries)
        if (span < 1) return null
        val first = sorted.first { it.start in picked }.start
        return intArrayOf(span, first)
    }

    /**
     * 0.8.18: сколько повторов цикла длиной [span] нужно, чтобы зацикленный кусок (исходник + повторы) был не короче
     * [totalFrames] кадров (своя длина вместо «1/2/3 раза»). Всегда 1..[MAX_REPEATS].
     */
    fun repeatsForLength(span: Int, totalFrames: Int): Int {
        if (span < 1) return 1
        val cycles = (totalFrames + span - 1) / span
        return (cycles - 1).coerceIn(1, MAX_REPEATS)
    }

    /**
     * 0.8.18: «До конца проекта» - сколько целых повторов помещается от начала цикла [cycleStart] до конца проекта
     * [projectEnd] (последний цикл кончается ровно на стыке, без обрывка). 0 - не помещается ни один повтор.
     */
    fun repeatsToFill(span: Int, cycleStart: Int, projectEnd: Int): Int {
        if (span < 1) return 0
        val cycles = (projectEnd - cycleStart) / span
        return (cycles - 1).coerceIn(0, MAX_REPEATS)
    }

    /**
     * 0.8.18: длина из поля окна «Своя длина цикла»: кадры (целое) или секунды (дробь через точку или запятую) при
     * [fps]. null - не число, ноль или больше [maxFrames].
     */
    fun parseLength(text: String, seconds: Boolean, fps: Int, maxFrames: Int = Int.MAX_VALUE): Int? {
        val t = text.trim().replace(',', '.')
        val frames = if (seconds) t.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }?.let { maxOf(1L, Math.round(it * fps.coerceAtLeast(1))) }
        else t.toLongOrNull()?.takeIf { it > 0 }
        return frames?.takeIf { it <= maxFrames }?.toInt()
    }

    /** Секунды для подписи: [frames] кадров при [fps], два знака после точки. */
    fun secondsText(frames: Int, fps: Int): String = String.format(java.util.Locale.ROOT, "%.2f", frames.toDouble() / fps.coerceAtLeast(1))

    /** Итоговая длина зацикленного куска: исходник и [repeats] повторов. */
    fun totalLength(span: Int, repeats: Int): Int = span * (repeats + 1)

    /**
     * 0.8.18: зона цикла на дорожке: [start]..[end) кадров, [period] - длина одного цикла в кадрах, [cycles] - сколько
     * раз он проигрывается (исходник + повторы), [drawings] - рисунков в одном цикле.
     */
    data class Zone(val start: Int, val end: Int, val period: Int, val cycles: Int, val drawings: Int) {
        /** Границы циклов внутри зоны (без начала зоны): засечки на дорожке. */
        fun boundaries(): List<Int> = (1 until cycles).map { start + it * period }
    }

    /** Наибольшее число рисунков в одном цикле, которое ищет [zones] (шаг ходьбы, мерцание - единицы-десятки). */
    const val MAX_ZONE_DRAWINGS = 48

    /**
     * 0.8.18: зоны циклов слоя для подсветки на таймлайне. Цикл - подряд идущие рисунки, чьи файлы и интервалы
     * повторяются с одним периодом хотя бы дважды (так их ставит «Зациклить»: повторы ссылаются на те же файлы).
     * Берётся период с наибольшим покрытием, при равенстве - короче. Чистая функция по данным слоя: ничего не
     * хранится в проекте, Undo/Redo и открытие .tsproj показывают зону сами.
     */
    fun zones(cells: List<FrameCell>, duration: Int): List<Zone> {
        if (cells.size < 2) return emptyList()
        val sorted = cells.sortedBy { it.start }
        val n = sorted.size
        val ends = FrameMath.endsSorted(sorted, duration)
        val out = ArrayList<Zone>()
        var i = 0
        while (i < n - 1) {
            var bestP = 0; var bestCycles = 0
            val maxP = minOf(MAX_ZONE_DRAWINGS, (n - i) / 2)
            for (p in 1..maxP) {
                val period = sorted[i + p].start - sorted[i].start
                if (period < 1) continue
                var k = i + p
                while (k < n && sorted[k].file == sorted[k - p].file && sorted[k].start - sorted[k - p].start == period) k++
                val cycles = (k - i) / p
                if (cycles >= 2 && cycles * p > bestCycles * bestP) { bestP = p; bestCycles = cycles }
            }
            if (bestP == 0) { i++; continue }
            val period = sorted[i + bestP].start - sorted[i].start
            val start = sorted[i].start
            val lastEnd = ends[i + bestCycles * bestP - 1]
            out += Zone(start, minOf(start + bestCycles * period, maxOf(lastEnd, start + (bestCycles - 1) * period + 1)), period, bestCycles, bestP)
            i += bestCycles * bestP
        }
        return out
    }

    /** Начала рисунков, чей файл встречается на слое больше одного раза (связанные повторы). */
    fun linked(cells: List<FrameCell>): Set<Int> {
        val count = HashMap<String, Int>(cells.size * 2)
        for (c in cells) count[c.file] = (count[c.file] ?: 0) + 1
        return cells.filter { (count[it.file] ?: 0) > 1 }.mapTo(LinkedHashSet()) { it.start }
    }

    /** Разные файлы среди [picked] рисунков - сколько рисунков на самом деле правится (повтор правится вместе с исходником). */
    fun distinctFiles(cells: List<FrameCell>, picked: Collection<Int>): List<String> =
        cells.sortedBy { it.start }.filter { it.start in picked }.map { it.file }.distinct()
}
