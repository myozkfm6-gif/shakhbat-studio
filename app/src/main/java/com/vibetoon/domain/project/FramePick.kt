package com.vibetoon.domain.project

/** 0.5.9 (дополнение): выделение рисунков покадрового слоя (долгое нажатие на рисунок) - «Выбрать все кадры». */
object FramePick {
    /** Кнопка «Выбрать все кадры»: выделено больше двух рисунков, но не все рисунки слоя. */
    fun offerSelectAll(picked: Int, total: Int): Boolean = picked > 2 && picked < total

    /** Все рисунки слоя (их начала). */
    fun all(cells: List<FrameCell>): Set<Int> = cells.sortedBy { it.start }.mapTo(LinkedHashSet()) { it.start }

    /** Выделение после Undo/Redo и правок: только рисунки, которые есть на слое; пусто - null. */
    fun pruned(pick: Pair<Int, Set<Int>>?, cellsOf: (Int) -> List<FrameCell>?): Pair<Int, Set<Int>>? {
        val p = pick ?: return null
        val cells = cellsOf(p.first) ?: return null
        val v = FrameClipboard.valid(p.second, cells)
        return when { v.isEmpty() -> null; v.size == p.second.size -> p; else -> p.first to v }
    }

    /**
     * Выделение после правки рисунков слоя ([old] -> [new], [renamed] - старый файл -> новый): рамка остаётся на тех же
     * рисунках, даже если они сдвинулись (удаление, подтяжка, «− / +» соседнего рисунка). Рисунки сопоставляются по
     * файлу и его порядковому вхождению (один файл может стоять на слое несколько раз). Без изменений - тот же набор.
     */
    fun followed(picked: Set<Int>, old: List<FrameCell>, new: List<FrameCell>, renamed: Map<String, String> = emptyMap()): Set<Int> {
        if (picked.isEmpty() || (old == new && renamed.isEmpty())) return picked
        val want = HashSet<Pair<String, Int>>()
        val seenOld = HashMap<String, Int>()
        for (c in old.sortedBy { it.start }) {
            val f = renamed[c.file] ?: c.file
            val k = seenOld.merge(f, 1, Int::plus)!!
            if (c.start in picked) want += f to k
        }
        val out = LinkedHashSet<Int>()
        val seenNew = HashMap<String, Int>()
        for (c in new.sortedBy { it.start }) {
            val k = seenNew.merge(c.file, 1, Int::plus)!!
            if ((c.file to k) in want) out += c.start
        }
        return if (out == picked) picked else out
    }
}
