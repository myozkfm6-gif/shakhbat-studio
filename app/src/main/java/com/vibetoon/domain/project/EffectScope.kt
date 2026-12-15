package com.vibetoon.domain.project

import com.vibetoon.domain.anim.Effect

/**
 * 0.5.9 (дополнение): эффект покадрового слоя на выбранных рисунках.
 *
 * Раньше эффект (например, Line Boil) действовал на весь слой: чтобы он был только на части кадров, приходилось
 * ставить ключи на каждом кадре по отдельности. Теперь у эффекта может быть набор рисунков ([Effect.cells] - файлы
 * рисунков): на кадрах этих рисунков эффект действует, на остальных слой рисуется без него. Как и сетка ([MeshScope]),
 * привязка - по файлу рисунка, а не по номеру кадра: укорочение, подтяжка, перенос и вставка рисунков её не сбивают.
 *
 *  - [Effect.cells] = null - эффект на всём слое (как раньше; так же у обычного слоя и групп).
 *  - Рисунок из набора удалён - на нём эффекта нет; «Отменить» возвращает рисунок вместе с эффектом.
 */
object EffectScope {
    /** Эффекты слоя с рисунками [cells], которые действуют на кадре [frame]. Без наборов - тот же список (без копий). */
    fun at(effects: List<Effect>, cells: List<FrameCell>?, frame: Int): List<Effect> {
        if (cells.isNullOrEmpty() || effects.none { it.cells != null }) return effects
        val file = FrameMath.active(cells, frame)?.file
        // на кадре действуют все эффекты - тот же список (без копии на каждом кадре Play)
        if (effects.all { e -> e.cells == null || (file != null && file in e.cells) }) return effects
        return effects.filter { e -> e.cells == null || (file != null && file in e.cells) }
    }

    /**
     * 0.7.4: «глазик» - эффекты слоя без выключенных ([Effect.enabled] = false). Все включены - тот же список (без копии:
     * кэш записей статичных эффектов 0.7.2 узнаёт цепочку по ссылке).
     */
    fun enabled(effects: List<Effect>): List<Effect> = if (effects.all { it.enabled }) effects else effects.filter { it.enabled }

    /**
     * 0.7.4: карта эффектов для отрисовки (холст, Play, протяжка, экспорт, формы символов): выключенные «глазиком» убраны,
     * слой, у которого не осталось включённых, - без эффектов. Нет выключенных - та же карта.
     */
    fun enabledOnly(fx: Map<Int, List<Effect>>): Map<Int, List<Effect>> {
        if (fx.values.all { l -> l.all { it.enabled } }) return fx
        val out = LinkedHashMap<Int, List<Effect>>(fx.size)
        for ((id, l) in fx) { val v = enabled(l); if (v.isNotEmpty()) out[id] = v }
        return out
    }

    /** Есть ли у слоёв эффекты с набором рисунков (иначе [active] возвращает ту же карту). */
    fun any(fx: Map<Int, List<Effect>>): Boolean = fx.values.any { l -> l.any { it.cells != null } }

    /** Эффекты всех слоёв на кадре [frame]. [cellsOf] - рисунки слоя (null/пусто - не покадровый слой). */
    fun active(fx: Map<Int, List<Effect>>, frame: Int, cellsOf: (Int) -> List<FrameCell>?): Map<Int, List<Effect>> {
        if (fx.isEmpty() || !any(fx)) return fx
        var out: HashMap<Int, List<Effect>>? = null
        for ((id, l) in fx) {
            if (l.none { it.cells != null }) continue
            val v = at(l, cellsOf(id), frame)
            if (v !== l) (out ?: HashMap(fx).also { out = it })[id] = v
        }
        return out ?: fx
    }

    /**
     * Набор рисунков для выделенных рисунков [picked] (начала) слоя с рисунками [cells]: все рисунки слоя - null (эффект
     * на всём слое, и на будущих рисунках тоже); пусто - null.
     */
    fun forPicked(cells: List<FrameCell>, picked: Set<Int>): Set<String>? {
        val files = cells.filter { it.start in picked }.mapTo(LinkedHashSet()) { it.file }
        if (files.isEmpty()) return null
        return if (cells.all { it.file in files }) null else files
    }

    /** Эффект [e] на рисунках [files] (null - на всём слое). */
    fun scoped(e: Effect, files: Set<String>?): Effect = if (e.cells == files) e else e.copy(cells = files)

    /** На скольких рисунках слоя ([cells]) действует эффект [e]; -1 - на всём слое. */
    fun count(e: Effect, cells: List<FrameCell>): Int = e.cells?.let { s -> cells.count { it.file in s } } ?: -1

    /**
     * Рисунки слоя переименованы или скопированы ([map]: старый файл -> новые файлы): набор эффекта идёт за рисунком.
     * [keepOld] - копия (дубль, вставка): старый файл остаётся в наборе; иначе (вставка картинки в рисунок пишет новый
     * файл) - заменяется. Без наборов - тот же список.
     */
    fun follow(effects: List<Effect>, map: Map<String, List<String>>, keepOld: Boolean): List<Effect> {
        if (map.isEmpty() || effects.none { it.cells != null }) return effects
        return effects.map { e ->
            val s = e.cells ?: return@map e
            if (s.none { it in map }) return@map e
            val n = LinkedHashSet<String>()
            for (f in s) { if (keepOld || f !in map) n += f; map[f]?.let { n += it } }
            e.copy(cells = n)
        }
    }

    /**
     * Копия слоя ([from] -> [to] рисунки, например «Дублировать слой»): набор переходит на рисунки копии с теми же
     * порядковыми номерами. Копия без кадров получает эффект, только если копируемый рисунок ([fromFile] на кадре
     * копирования) в наборе (тогда - на всём слое копии).
     */
    fun cloned(effects: List<Effect>, fromCells: List<FrameCell>, toCells: List<FrameCell>, fromFrame: Int): List<Effect> {
        if (effects.none { it.cells != null }) return effects
        val shown = FrameMath.active(fromCells, fromFrame)?.file
        return effects.mapNotNull { e ->
            val s = e.cells ?: return@mapNotNull e
            if (toCells.isEmpty()) return@mapNotNull if (shown != null && shown in s) e.copy(cells = null) else null
            val n = LinkedHashSet<String>()
            for ((i, c) in fromCells.withIndex()) if (c.file in s) toCells.getOrNull(i)?.let { n += it.file }
            e.copy(cells = n)
        }
    }
}
