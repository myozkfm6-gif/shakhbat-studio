package com.vibetoon.domain.project

/**
 * Спринт 64: согласование текстуры покадрового слоя с нужным рисунком.
 *
 * У покадрового слоя одна текстура, в которую по очереди подставляются рисунки кадров. Патч (штрих, заливка,
 * перенос выделения, Undo/Redo) можно класть в текстуру, только если в ней сейчас именно рисунок этого патча и
 * подмена не идёт - иначе пиксели одного рисунка попадали в другой («частично стёртый» соседний кадр).
 */
object CellSync {
    /**
     * Подмена рисунка закончилась загрузкой [uploaded]: если за это время Undo/Redo или смена кадра поменяли нужный
     * рисунок (а повторный вызов был пропущен из-за занятости), подменить ещё раз.
     */
    fun needsResync(cells: List<FrameCell>, frame: Int, layerFile: String, shown: String?, uploaded: String?): Boolean {
        val want = FrameMath.shownFile(cells, frame, layerFile, shown) ?: return false
        return want != uploaded
    }

    /**
     * 0.5.6: подмена рисунка кадра [started] не легла - билет загрузки устарел ([stale]: текстуру слоя за это время
     * заменили). Если кадр уже другой ([now]), повторный вызов для него был пропущен из-за занятости слоя - подменить
     * сразу. Тот же кадр - без повтора (текстуру заменил более новый владелец), другой проект или фон - без повтора.
     */
    fun retryAfterStale(stale: Boolean, started: Int, now: Int, sameProject: Boolean, background: Boolean): Boolean =
        stale && sameProject && !background && started != now

    /** Патч рисунка [patchCell] (null - обычный слой) можно положить в текстуру, где показан [shown]. */
    fun patchAllowed(patchCell: String?, shown: String?, swapping: Boolean): Boolean =
        !swapping && (patchCell == null || patchCell == shown)

    /** Результат, посчитанный по рисунку [readCell], можно записать, если рисунок не сменился. */
    fun commitAllowed(readCell: String?, shown: String?, swapping: Boolean): Boolean = !swapping && readCell == shown
}
