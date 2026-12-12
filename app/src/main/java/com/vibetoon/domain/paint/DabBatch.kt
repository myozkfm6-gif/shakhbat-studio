package com.vibetoon.domain.paint

/**
 * 0.4.5 (отклик пера): штампы штриха копятся здесь между кадрами GL и уходят в native одним пакетом.
 *
 * Было: каждая точка пера (120-240 Гц, плюс исторические точки) ставила в очередь GL отдельную задачу, и каждая задача
 * запекала превью штриха в слой и пересобирала mip-уровни всей текстуры слоя. На планшете с большим холстом GL-поток
 * не успевал: за кадр - 4-8 запеканий, штрих догонял перо рывками, кисть «тянулась».
 *
 * Стало: [add] дописывает штампы в один буфер и говорит, нужно ли поставить задачу (только если её ещё нет в очереди);
 * задача берёт всё накопленное ([take]) - одно запекание и одни mip-уровни на кадр, сколько бы точек ни пришло.
 * Порядок не меняется: задача ставится раньше любой следующей операции штриха (конец, отмена, новый штрих).
 * Буфер переиспользуется (растёт удвоением, не сжимается в пределах [KEEP_FLOATS]).
 */
class DabBatch(initialFloats: Int = 1024) {
    companion object {
        /** Больше этого буфер после [take] сжимается обратно (длинный штрих не держит память). */
        const val KEEP_FLOATS = 64 * 1024
    }

    private var buf = FloatArray(initialFloats.coerceAtLeast(DabStroker.STRIDE))
    private var n = 0
    private var scheduled = false

    /** Сколько пакетов отдано и сколько вызовов [add] пришло (для журнала и тестов). */
    var batches = 0L
        private set
    var adds = 0L
        private set

    /** Дописывает [count] штампов из [dabs]; true - задачи в очереди нет, её нужно поставить. */
    @Synchronized
    fun add(dabs: FloatArray, count: Int): Boolean {
        val floats = (count * DabStroker.STRIDE).coerceAtMost(dabs.size - dabs.size % DabStroker.STRIDE)
        if (floats <= 0) return false
        adds++
        if (n + floats > buf.size) buf = buf.copyOf(maxOf(n + floats, buf.size * 2))
        System.arraycopy(dabs, 0, buf, n, floats)
        n += floats
        if (scheduled) return false
        scheduled = true
        return true
    }

    /** Всё накопленное (null - пусто); следующая [add] снова попросит задачу. */
    @Synchronized
    fun take(): FloatArray? {
        scheduled = false
        if (n == 0) return null
        val out = buf.copyOf(n)
        n = 0
        if (buf.size > KEEP_FLOATS) buf = FloatArray(1024)
        batches++
        return out
    }

    @get:Synchronized
    val pendingDabs: Int get() = n / DabStroker.STRIDE
}
