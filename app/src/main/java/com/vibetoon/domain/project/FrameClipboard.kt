package com.vibetoon.domain.project

/**
 * 0.3.6: буфер рисунков покадрового слоя - «Копировать», «Вырезать», «Вставить» для одного рисунка или нескольких
 * выделенных (долгое нажатие на рисунок без сдвига - выделить / снять выделение).
 *
 * В буфере - файлы рисунков и их места относительно первого (промежутки между ними сохраняются) с длинами. Вставка
 * копирует файлы под новыми именами (вставленный рисунок не связан с исходным: правка одного не меняет другой) и
 * встаёт по правилу [FrameRipple.pastePoint] со сдвигом следующих ([FrameRipple.insertBlock]). Буфер - в пределах
 * проекта (файлы лежат в папке проекта). Чистая логика, unit-тесты.
 */
object FrameClipboard {
    /** Рисунок в буфере: сдвиг от первого, файл (в папке проекта), длина в кадрах. */
    data class Entry(val offset: Int, val file: String, val length: Int)

    /** Буфер проекта [projectId]. */
    data class Clip(val projectId: String?, val entries: List<Entry>) {
        /** Длина блока в кадрах. */
        val span: Int get() = entries.maxOfOrNull { it.offset + it.length } ?: 0
    }

    /** Рисунки с началами из [starts] (нет таких - пусто); длина - экспозиция рисунка, не больше [maxHold]. */
    fun take(cells: List<FrameCell>, starts: Collection<Int>, duration: Int, maxHold: Int = Int.MAX_VALUE): List<Entry> {
        val sorted = cells.sortedBy { it.start }
        val picked = sorted.filter { it.start in starts }
        if (picked.isEmpty()) return emptyList()
        val first = picked.first().start
        return picked.map { c -> Entry(c.start - first, c.file, FrameMath.lengthOf(sorted, c, duration).coerceIn(1, maxOf(1, maxHold))) }
    }

    /**
     * Рисунки без вырезанных [starts]: остальные остаются на своих кадрах (предыдущий рисунок без своей длины держится
     * дальше, как у «Удалить кадр»). null - вырезать нечего или пришлось бы убрать все рисунки слоя.
     */
    fun remove(cells: List<FrameCell>, starts: Collection<Int>): List<FrameCell>? {
        val out = cells.filter { it.start !in starts }
        if (out.size == cells.size || out.isEmpty()) return null
        return out
    }

    /** Блок для [FrameRipple.insertBlock] с файлами [files] (новые копии по порядку записей). */
    fun block(entries: List<Entry>, files: List<String>): List<FrameCell> {
        require(files.size == entries.size)
        return entries.mapIndexed { i, e -> FrameCell(e.offset, files[i], e.length) }
    }

    /** Выделение после касания рисунка [start] долгим нажатием без сдвига: добавить или убрать. */
    fun toggle(sel: Set<Int>, start: Int): Set<Int> = if (start in sel) sel - start else sel + start

    /** Выделение, которое ещё указывает на рисунки слоя (после правок рисунки могли сдвинуться или исчезнуть). */
    fun valid(sel: Set<Int>, cells: List<FrameCell>): Set<Int> {
        if (sel.isEmpty()) return sel
        val starts = cells.mapTo(HashSet()) { it.start }
        return sel.filterTo(LinkedHashSet()) { it in starts }
    }
}
