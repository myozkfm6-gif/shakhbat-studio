package com.vibetoon.domain.project

/**
 * 0.5.9: сетка Mesh покадрового слоя принадлежит одному рисунку.
 *
 * Раньше сетка (вершины, пины, кисть сетки, скининг) хранилась на весь слой: у покадрового слоя она деформировала
 * КАЖДЫЙ рисунок. Сетка по контуру строится по альфе одного рисунка, поэтому соседние рисунки «плыли» (их сдвигали чужие
 * вершины) и обрезались (части рисунка вне треугольников чужого контура не рисовались), а удаление сетки сразу
 * возвращало все кадры в норму.
 *
 * Теперь у сетки есть рисунок-хозяин - файл рисунка ([FrameCell.file]), на котором её создали. Сетка действует только
 * на кадрах, где виден этот рисунок; другие рисунки слоя рисуются как без сетки (правки их не трогают). Привязка по
 * файлу, а не по номеру кадра, поэтому её не сбивают укорочение, подтяжка, перенос и вставка рисунков.
 *
 *  - Обычный слой (без кадров) - один рисунок, сетка действует всегда (привязка нужна, когда у слоя появятся кадры).
 *  - Привязки нет ([bound] = null) - сетка из проекта прошлой версии: как раньше, на все рисунки, пока её не тронут
 *    (первая правка привязывает её к показанному рисунку).
 *  - Рисунок-хозяин удалён - сетка не действует нигде (Undo вернёт рисунок вместе с сеткой).
 */
object MeshScope {
    /** Рисунок слоя на кадре: активный рисунок покадрового слоя, у обычного слоя - его файл. */
    fun drawingAt(cells: List<FrameCell>, file: String, frame: Int): String =
        if (cells.isEmpty()) file else FrameMath.active(cells, frame)?.file ?: file

    /** Действует ли сетка с привязкой [bound] на кадре [frame] слоя с рисунками [cells]. */
    fun applies(bound: String?, cells: List<FrameCell>, frame: Int): Boolean =
        bound == null || cells.isEmpty() || FrameMath.active(cells, frame)?.file == bound

    /**
     * Сетки, которые действуют на кадре: из [meshes] (id слоя -> что угодно) убираются слои, у которых сетка принадлежит
     * другому рисунку. [cellsOf] - рисунки слоя (null или пусто - не покадровый слой).
     */
    fun <T> active(meshes: Map<Int, T>, bound: Map<Int, String>, frame: Int, cellsOf: (Int) -> List<FrameCell>?): Map<Int, T> {
        if (bound.isEmpty() || meshes.isEmpty()) return meshes
        var out: HashMap<Int, T>? = null
        for (id in meshes.keys) {
            val b = bound[id] ?: continue
            if (applies(b, cellsOf(id).orEmpty(), frame)) continue
            (out ?: HashMap(meshes).also { out = it }).remove(id)
        }
        return out ?: meshes
    }

    /** Первый кадр рисунка-хозяина (куда перейти, чтобы править сетку); null - такого рисунка в слое нет. */
    fun ownerFrame(bound: String?, cells: List<FrameCell>): Int? =
        if (bound == null) null else cells.filter { it.file == bound }.minOfOrNull { it.start }

    /** Рисунок-хозяин удалён из слоя: сетка не действует ни на одном кадре. */
    fun orphan(bound: String?, cells: List<FrameCell>): Boolean = bound != null && cells.isNotEmpty() && cells.none { it.file == bound }

    /**
     * Привязка после правки рисунков слоя. Файл рисунка переименован (вставка картинки в рисунок пишет новый файл) -
     * привязка идёт за ним ([renamed]: старый файл -> новый). Обычный слой стал покадровым (первый «+ Кадр»): сетка
     * остаётся на исходном рисунке - бывшем файле слоя [file], даже если привязка была к устаревшему имени (или её не было).
     */
    fun afterCells(bound: String?, oldCells: List<FrameCell>, newCells: List<FrameCell>, file: String, renamed: Map<String, String> = emptyMap()): String? {
        // сетка обычного слоя без привязки (проект прошлой версии) при первом «+ Кадр» остаётся на исходном рисунке -
        // иначе как «старая» сетка она деформировала бы и новые рисунки
        if (bound == null) return if (oldCells.isEmpty() && newCells.isNotEmpty()) newCells.firstOrNull { it.file == file }?.file else null
        renamed[bound]?.let { return it }
        if (oldCells.isEmpty() && newCells.isNotEmpty() && newCells.none { it.file == bound }) return newCells.firstOrNull { it.file == file }?.file ?: bound
        return bound
    }

    /**
     * Копия сетки при копировании слоя ([from] -> [to], например «Дублировать»): у копии свои файлы рисунков - привязка
     * переходит на рисунок с тем же порядковым номером. Копия без кадров (выделение в новый слой) получает сетку,
     * только если копируется рисунок-хозяин ([fromFrame] - кадр, с которого копируют). Возвращает (копировать ли сетку,
     * привязка копии).
     */
    fun cloned(bound: String?, fromCells: List<FrameCell>, fromFile: String, toCells: List<FrameCell>, toFile: String, fromFrame: Int): Pair<Boolean, String?> {
        if (bound == null) return true to null
        if (fromCells.isEmpty()) return true to (if (toCells.isEmpty()) toFile else bound)
        val i = fromCells.indexOfFirst { it.file == bound }
        if (toCells.isEmpty()) return (drawingAt(fromCells, fromFile, fromFrame) == bound) to toFile
        if (i < 0) return true to bound
        return true to (toCells.getOrNull(i)?.file ?: bound)
    }

    /**
     * 0.6.5: слой с сеткой внутри группы [group] (в порядке [order], обычно визуальный сверху вниз): после «Объединить в
     * группу» выделена группа, и раньше панель Mesh писала «Сетки нет» - казалось, что сетка пропала. Теперь панель
     * показывает, у какого вложенного слоя сетка, и переводит выбор на него. null - в группе слоёв с сеткой нет.
     */
    fun meshedInside(group: Int, parentOf: Map<Int, Int>, meshed: Collection<Int>, order: List<Int>): Int? {
        if (meshed.isEmpty()) return null
        val set = meshed as? Set<Int> ?: meshed.toHashSet()
        for (id in order) {
            if (id !in set || id == group) continue
            var p = parentOf[id] ?: -1
            var guard = 0
            while (p >= 0 && guard++ < 256) { if (p == group) return id; p = parentOf[p] ?: -1 }
        }
        return null
    }
}
