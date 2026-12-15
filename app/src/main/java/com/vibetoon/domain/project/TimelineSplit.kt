package com.vibetoon.domain.project

/**
 * 0.8.4: «Ножницы» по выделению - разрезание сразу нескольких плашек слоёв или выделенных рисунков на плейхеде.
 *
 * Было: [ClipSplit.split] разрезал выделенные плашки только если плейхед внутри КАЖДОЙ из них - иначе ни одной
 * («Поставьте плейхед внутри клипа каждого выбранного слоя»); выделенные рисунки покадрового слоя ножницы не делили.
 *
 * Стало: плашки, внутри которых плейхед, режутся все сразу (одна запись Undo); остальные выделенные слои не меняются и
 * перечислены в подсказке. Если выделены рисунки покадрового слоя - режется экспозиция каждого выделенного рисунка,
 * внутри которой плейхед: с плейхеда начинается копия рисунка (свой файл - её можно перерисовать, не трогая первую
 * половину). Чистая логика, без Android.
 */
object TimelineSplit {
    /** Плашки, внутри которых кадр [frame] (строго внутри: не на краю): индекс в [clips] -> (левая, правая) половины. */
    fun clipsInside(clips: List<Clip>, frame: Int): Map<Int, Pair<Clip, Clip>> {
        val out = LinkedHashMap<Int, Pair<Clip, Clip>>()
        for ((i, c) in clips.withIndex()) {
            if (frame <= c.start || frame >= c.end) continue
            ClipSplit.split(listOf(c), frame)?.firstOrNull()?.let { out[i] = it }
        }
        return out
    }

    /** Результат разрезания рисунков: новые рисунки слоя и новые файлы (старый файл -> файл копии с плейхеда). */
    data class Cells(val cells: List<FrameCell>, val copies: List<Pair<String, String>>, val target: Int)

    /**
     * Разрезать экспозиции выделенных рисунков (начала [picked]) на кадре [frame]. Рисунок режется, если
     * start < frame < end его экспозиции. Своя длина ([FrameCell.hold]) делится: левая часть - frame - start, правая -
     * остаток; без своей длины обе части тянутся до следующего рисунка, как раньше. [newFile] - имя файла копии для
     * исходного файла (вызывающий копирует файл). null - резать нечего (плейхед не внутри выделенных рисунков).
     */
    fun cells(cells: List<FrameCell>, picked: Set<Int>, frame: Int, duration: Int, newFile: (FrameCell) -> String): Cells? {
        if (cells.isEmpty() || picked.isEmpty()) return null
        val sorted = cells.sortedBy { it.start }
        val out = ArrayList<FrameCell>(sorted.size + 1)
        val copies = ArrayList<Pair<String, String>>()
        for (c in sorted) {
            val end = FrameMath.end(sorted, c, duration)
            if (c.start in picked && frame > c.start && frame < end && out.none { it.start == frame } && sorted.none { it.start == frame }) {
                val file = newFile(c)
                out += if (c.hold > 0) c.copy(hold = frame - c.start) else c
                out += FrameCell(frame, file, if (c.hold > 0) end - frame else 0)
                copies += c.file to file
            } else out += c
        }
        if (copies.isEmpty()) return null
        return Cells(out.sortedBy { it.start }, copies, frame)
    }

    /** Выделенные рисунки под плейхедом, которые [cells] разрежет (для подсказки до правки). */
    fun cellsToCut(cells: List<FrameCell>, picked: Set<Int>, frame: Int, duration: Int): Int {
        val sorted = cells.sortedBy { it.start }
        return sorted.count { c -> c.start in picked && frame > c.start && frame < FrameMath.end(sorted, c, duration) }
    }
}
