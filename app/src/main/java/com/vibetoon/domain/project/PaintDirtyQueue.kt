package com.vibetoon.domain.project

/**
 * Спринт 63: очередь слоёв с несохранённым рисунком (пиксели есть только в текстуре GPU).
 *
 * Причина «вечной» ошибки «Не удалось сохранить рисунок; проект не сохранён»: id слоя попадал в очередь (штрих, Undo
 * штриха, слияние), потом слой исчезал (удаление, слияние вниз, Undo «Добавить слой»), а запись его рисунка считалась
 * постоянным отказом и id возвращался в очередь - каждое следующее сохранение снова падало, выход из проекта, кадры и
 * копия .tsproj блокировались.
 *
 * Теперь id без живого растрового слоя не считается отказом: он «откладывается» ([park]). Если слой вернётся
 * (Undo удаления, Redo добавления), [reconcile] вернёт id в очередь, и рисунок из текстуры будет записан. Закрытие
 * проекта очищает и очередь, и отложенные id.
 *
 * Потокобезопасна: Undo штриха помечает слой из фонового потока.
 */
class PaintDirtyQueue {
    private val dirty = LinkedHashSet<Int>()
    private val parked = LinkedHashSet<Int>()

    /** Слой изменён (штрих, Undo/Redo штриха, слияние, восстановление текстуры). */
    @Synchronized fun mark(id: Int) { dirty += id; parked -= id }
    operator fun plusAssign(id: Int) = mark(id)
    @Synchronized fun addAll(ids: Collection<Int>) { for (id in ids) mark(id) }

    @Synchronized fun isEmpty(): Boolean = dirty.isEmpty()
    fun isNotEmpty(): Boolean = !isEmpty()
    @Synchronized operator fun contains(id: Int): Boolean = id in dirty
    /** Слои в очереди на запись (копия). */
    @Synchronized fun toIntArray(): IntArray = dirty.toIntArray()
    @Synchronized fun pending(): List<Int> = dirty.toList()
    /** Отложенные слои: рисунок есть в текстуре, а самого слоя в проекте сейчас нет. */
    @Synchronized fun parkedIds(): Set<Int> = LinkedHashSet(parked)

    /** Забрать всё для записи; не записанное вызывающий возвращает через [mark] или [park]. */
    @Synchronized fun take(): List<Int> { val c = dirty.toList(); dirty.clear(); return c }

    /** Слоя нет (или он больше не растровый): рисунок не пишется и не считается ошибкой сохранения. */
    @Synchronized fun park(id: Int) { dirty -= id; parked += id }

    /**
     * Сверка с моделью после удаления, слияния, Undo/Redo: id без живого слоя уходят в отложенные, отложенные с
     * вернувшимся слоем - обратно в очередь.
     */
    @Synchronized fun reconcile(isLive: (Int) -> Boolean): Change {
        val gone = dirty.filterNot(isLive)
        val back = parked.filter(isLive)
        dirty.removeAll(gone.toSet()); parked.addAll(gone)
        parked.removeAll(back.toSet()); dirty.addAll(back)
        return Change(gone, back)
    }

    /** Забыть id без записи (например, слои прежнего PSD после замены PSD - их файлы правок удаляются). */
    @Synchronized fun dropIf(predicate: (Int) -> Boolean) { dirty.removeAll(predicate); parked.removeAll(predicate) }

    /** Новый или закрытый проект: ничего не переносится. */
    @Synchronized fun clear() { dirty.clear(); parked.clear() }

    data class Change(val parked: List<Int>, val revived: List<Int>) {
        val isEmpty get() = parked.isEmpty() && revived.isEmpty()
    }
}

/** Спринт 63: куда пишется рисунок слоя - и можно ли его записать вообще. */
object PaintTargets {
    enum class Kind {
        /** Живой растровый слой: картинка, рисунок покадрового слоя или неудалённый слой PSD. */
        WRITE,
        /** Слоя нет в проекте (удалён, слит, отменено добавление). */
        GONE,
        /** Слой есть, но не растровый (текст, видео, символ...): рисунок некуда записать. */
        NOT_RASTER
    }

    /**
     * [media] - медиа-слой с этим id (null - нет), [mediaIsImage] - это картинка, [psdDeleted] - слой PSD удалён,
     * [mediaIdBase] - id меньше него принадлежат слоям PSD.
     */
    fun classify(id: Int, mediaExists: Boolean, mediaIsImage: Boolean, psdDeleted: Boolean, mediaIdBase: Int = MEDIA_ID_BASE): Kind = when {
        mediaExists -> if (mediaIsImage) Kind.WRITE else Kind.NOT_RASTER
        id in 0 until mediaIdBase -> if (psdDeleted) Kind.GONE else Kind.WRITE
        else -> Kind.GONE
    }
}

/**
 * Спринт 63: один проход записи рисунка по очереди [PaintDirtyQueue] - чистая логика без GL и диска, проверяется
 * unit-тестами. [write] записывает один слой и сообщает итог; отложенные слои отказом не считаются.
 */
object PaintFlush {
    enum class Outcome { WRITTEN, TRANSIENT, PERMANENT }

    /** Итог прохода: ok - всё записано (или отложено); transient - все отказы временные (стоит повторить). */
    data class Result(val ok: Boolean, val transient: Boolean, val written: List<Int>, val parked: List<Int>, val failed: Map<Int, Outcome>)

    suspend fun run(
        queue: PaintDirtyQueue,
        classify: (Int) -> PaintTargets.Kind,
        log: (String) -> Unit = {},
        write: suspend (Int) -> Outcome
    ): Result {
        val ids = queue.take()
        if (ids.isEmpty()) return Result(true, true, emptyList(), emptyList(), emptyMap())
        val written = ArrayList<Int>()
        val parked = ArrayList<Int>()
        val failed = LinkedHashMap<Int, Outcome>()
        var i = 0
        try {
            while (i < ids.size) {
                val id = ids[i]
                when (val k = classify(id)) {
                    PaintTargets.Kind.WRITE -> when (val o = write(id)) {
                        Outcome.WRITTEN -> written += id
                        else -> { failed[id] = o; queue.mark(id) }
                    }
                    else -> { parked += id; queue.park(id); log("layer=$id skipped: ${k.name.lowercase()}") }
                }
                i++
            }
        } catch (t: Throwable) {
            // проход прерван (отмена, сбой): необработанные слои остаются в очереди
            for (j in i until ids.size) queue.mark(ids[j])
            throw t
        }
        return Result(failed.isEmpty(), failed.values.none { it == Outcome.PERMANENT }, written, parked, failed)
    }
}
