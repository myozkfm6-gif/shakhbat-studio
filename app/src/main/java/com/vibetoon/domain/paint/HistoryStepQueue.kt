package com.vibetoon.domain.paint

/**
 * Спринт 64: очередь нажатий Undo/Redo.
 *
 * Почему быстрые ←/→ на покадровой анимации вели себя непредсказуемо:
 *  - штрих попадает в историю асинхронно (GL отдаёт «до/после», потом главный поток пишет запись). Undo, нажатый в
 *    этот промежуток, снимал ПРЕДЫДУЩУЮ запись (откат «на лишний шаг»), а пришедший следом штрих очищал Redo;
 *  - пиксели Undo/Redo восстанавливались отдельными фоновыми задачами без порядка: при двух быстрых нажатиях
 *    патчи могли лечь в обратном порядке (частично стёртый рисунок, искажение после Redo);
 *  - пока шла подмена рисунка кадра, патч мог лечь в текстуру соседнего рисунка;
 *  - во время транзакции текстуры нажатие просто терялось.
 *
 * Теперь каждое нажатие ставится в очередь и выполняется строго по порядку: следующий шаг начинается, только когда
 * предыдущий полностью закончен (модель, пиксели, рисунок кадра), а незаписанные штрихи и операции уже в истории.
 */
class HistoryStepQueue(val capacity: Int = 64) {
    enum class Step { UNDO, REDO }

    private val steps = ArrayDeque<Step>()

    /** false - очередь переполнена (нажатие отброшено, а не выполнено «когда-нибудь»). */
    @Synchronized fun offer(step: Step): Boolean {
        if (steps.size >= capacity) return false
        steps.addLast(step); return true
    }
    @Synchronized fun peek(): Step? = steps.firstOrNull()
    @Synchronized fun poll(): Step? = steps.removeFirstOrNull()
    @Synchronized fun clear() = steps.clear()
    @Synchronized fun isEmpty(): Boolean = steps.isEmpty()
    val size: Int @Synchronized get() = steps.size
}

/** Когда можно выполнить следующий шаг истории. */
object HistoryGate {
    /**
     * [pendingEntries] - операции, которые вот-вот запишутся в историю (штрих ждёт ответа GL, слой/кадр создаётся);
     * [stroke] - палец ещё рисует; [rasterTransaction] - идёт транзакция текстуры (перенос, Undo расширения);
     * [cellSwap] - подменяется рисунок кадра; [pixelRestore] - пиксели прошлого шага ещё восстанавливаются.
     */
    data class Busy(val pendingEntries: Int = 0, val stroke: Boolean = false, val rasterTransaction: Boolean = false,
                    val cellSwap: Boolean = false, val pixelRestore: Boolean = false) {
        val idle get() = pendingEntries <= 0 && !stroke && !rasterTransaction && !cellSwap && !pixelRestore
    }

    enum class Decision { RUN, WAIT, DROP }

    const val WAIT_LIMIT_MS = 6000L

    /**
     * Ждём, пока всё не закончится. Если дольше [limitMs]: штрих пальцем или транзакция текстуры - нажатия сбрасываются
     * (с сообщением), а не выполняются поверх; зависший счётчик записей или подмена рисунка - шаг выполняется (иначе
     * Undo мог бы заблокироваться навсегда).
     */
    fun decide(b: Busy, waitedMs: Long, limitMs: Long = WAIT_LIMIT_MS): Decision = when {
        b.idle -> Decision.RUN
        waitedMs < limitMs -> Decision.WAIT
        b.stroke || b.rasterTransaction -> Decision.DROP
        else -> Decision.RUN
    }
}
