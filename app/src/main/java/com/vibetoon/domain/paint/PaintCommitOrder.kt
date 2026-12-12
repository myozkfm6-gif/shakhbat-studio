package com.vibetoon.domain.paint

/**
 * Спринт 65: правки пикселей попадают в историю в порядке, в котором они сделаны.
 *
 * Конец штриха отдаёт «до/после» асинхронно: GL читает пиксели через PBO, затем разбор и сжатие идут в фоне
 * (Dispatchers.Default). Раньше каждый штрих сам писал запись, как только его разбор закончился: короткий второй
 * штрих (точка) обгонял длинный первый, и записи ложились как [B, A]. Undo снимал «A» и возвращал его «до», в котором
 * ещё не было B, — пересекающаяся часть B стиралась, а следующий Undo/Redo возвращал её не туда (частично стёртый рисунок).
 * То же при синхронной записи операции выделения, пока предыдущий штрих ещё в пути.
 *
 * Теперь каждая правка берёт билет [reserve] в момент завершения (в главном потоке), а [complete] отдаёт готовые записи
 * строго по билетам: правка с бóльшим билетом ждёт все предыдущие. Правка без результата (null: пустой штрих, ошибка GL)
 * тоже закрывает свой билет, чтобы очередь не встала. [reset] - смена проекта: билеты прежнего поколения не пишутся в
 * новую историю (их результат отбрасывается), но всё равно считаются закрытыми — счётчик ожидающих записей не «висит».
 *
 * Только главный поток. Чистый класс — unit-тест.
 */
class PaintCommitOrder<T : Any> {
    /** Билет правки. Закрывается ровно один раз: повторный [complete] (поздний ответ после сторожа) ничего не меняет. */
    class Ticket internal constructor(val generation: Int, val seq: Long) {
        internal var closed = false
        override fun toString() = "Ticket($generation, $seq)"
    }

    /** Итог [complete]: [ready] - записи, которые можно писать в историю (по порядку); [closed] - сколько билетов закрыто. */
    data class Drain<T>(val ready: List<T>, val closed: Int)

    private var generation = 0
    private var nextSeq = 0L
    private var expected = 0L
    private val done = HashMap<Long, T?>()

    fun reserve(): Ticket = Ticket(generation, nextSeq++)

    /**
     * Результат правки с билетом [t] ([value] = null - записывать нечего). Возвращает записи, ставшие готовыми, и число
     * закрытых билетов (для счётчика ожидающих записей истории). Билет прежнего поколения закрывается сразу, без записи.
     */
    fun complete(t: Ticket, value: T?): Drain<T> {
        if (t.closed) return Drain(emptyList(), 0)   // повторное закрытие (сторож, поздний ответ) - игнор
        t.closed = true
        if (t.generation != generation) return Drain(emptyList(), 1)
        if (t.seq < expected || done.containsKey(t.seq)) return Drain(emptyList(), 0)
        done[t.seq] = value
        val ready = ArrayList<T>()
        var closed = 0
        while (done.containsKey(expected)) {
            done.remove(expected)?.let { ready += it }
            expected++
            closed++
        }
        return Drain(ready, closed)
    }

    /**
     * Сторож: билет без ответа дольше [STALL_MS] (ответ GL потерян — поверхность уничтожена, событие GL-очереди не
     * выполнено) закрывается без записи, чтобы следующие правки не ждали вечно. Поздний ответ после этого игнорируется.
     */
    fun expire(t: Ticket): Drain<T> = complete(t, null)

    /** Сколько билетов текущего поколения ещё не отдано в историю. */
    val waiting: Long get() = nextSeq - expected

    /**
     * Смена проекта. Возвращает число билетов, ждавших в буфере (их результат уже пришёл, но ждал предыдущих):
     * вызывающий закрывает их в счётчике ожидающих записей. Билеты, чей результат ещё не пришёл, закроются при
     * [complete] (как билеты прежнего поколения).
     */
    companion object { const val STALL_MS = 10_000L }

    fun reset(): Int {
        val parked = done.size
        done.clear()
        generation++
        nextSeq = 0L
        expected = 0L
        return parked
    }
}

/**
 * Спринт 65: ответы GL на конец штриха в порядке постановки. Раньше каждый штрих запускал свой цикл опроса paintPoll,
 * а native-очередь отдавала ГОЛОВУ очереди тому, кто спросил первым: при двух штрихах подряд второй мог получить пиксели
 * первого (и наоборот) — запись истории с чужим слоем/рисунком кадра. Теперь ответы и получатели связаны очередью:
 * i-й результат native-очереди получает i-й получатель. Синхронный путь (PBO недоступен) встаёт в ту же очередь с уже
 * готовым результатом и не обгоняет ранние штрихи.
 *
 * Только GL-поток. Чистый класс — unit-тест.
 */
class ReadbackFifo<R : Any> {
    private class Entry<R>(val callback: (R?) -> Unit, val async: Boolean) {
        var ready = false
        var value: R? = null
    }

    private val entries = ArrayDeque<Entry<R>>()

    /** Штрих поставил асинхронное чтение: его результат придёт из native-очереди. */
    fun enqueueAsync(callback: (R?) -> Unit) { entries.addLast(Entry(callback, async = true)) }

    /** Штрих завершён синхронно (результат уже есть). Возвращает получателей, которых можно вызвать сейчас. */
    fun enqueueReady(callback: (R?) -> Unit, value: R?): List<() -> Unit> {
        entries.addLast(Entry<R>(callback, async = false).also { it.ready = true; it.value = value })
        return drain()
    }

    /** Есть ли получатели, ждущие ответа native-очереди (нужно продолжать опрос). */
    fun awaitingNative(): Boolean = entries.any { it.async && !it.ready }

    /**
     * Ответ native-очереди: [value] - пиксели или null (ошибка чтения, либо очередь пуста: рендерер пересоздан или
     * проект сменён). Достаётся первому ещё не получившему асинхронному штриху; каждый null закрывает ровно одного
     * ожидающего, поэтому опрос пустой очереди по очереди закрывает всех.
     */
    fun deliver(value: R?): List<() -> Unit> {
        entries.firstOrNull { it.async && !it.ready }?.let { it.ready = true; it.value = value }
        return drain()
    }

    /**
     * Native-очередь чтений сброшена (clearTextures: смена проекта, потеря контекста). Все ждущие получают null СРАЗУ —
     * иначе чтение следующего штриха (уже нового проекта) досталось бы получателю прежнего.
     */
    fun abandon(): List<() -> Unit> {
        for (e in entries) if (e.async && !e.ready) { e.ready = true; e.value = null }
        return drain()
    }

    private fun drain(): List<() -> Unit> {
        val out = ArrayList<() -> Unit>()
        while (entries.firstOrNull()?.ready == true) {
            val e = entries.removeFirst()
            val v = e.value
            out += { e.callback(v) }
        }
        return out
    }

    val size: Int get() = entries.size
}
