package com.vibetoon.domain.raster

/**
 * 0.6.2: что делает растровый инструмент в пустом промежутке покадрового слоя (прошлый рисунок закончился своей длиной,
 * на кадре ничего не видно). Текстура слоя при этом всё ещё держит невидимый прошлый рисунок: раньше «Заливка»,
 * «Лассо-заливка» и «Смазка» писали прямо в него - правка уходила в чужой кадр. Теперь:
 *  - заливка, лассо-заливка и вставка фрагмента сначала создают новый пустой рисунок на этом кадре (как кисть) и
 *    действуют уже в нём;
 *  - смазка (ей нечего размазывать) и копирование отказывают с подсказкой.
 */
object GapPolicy {
    enum class Action { PROCEED, NEW_DRAWING, REFUSE }
    enum class Op { FILL, LASSO_FILL, PASTE, SMUDGE, COPY }

    fun action(op: Op, gap: Boolean): Action = when {
        !gap -> Action.PROCEED
        op == Op.FILL || op == Op.LASSO_FILL || op == Op.PASTE -> Action.NEW_DRAWING
        else -> Action.REFUSE
    }

    /**
     * Новый рисунок готов к правке: на кадре виден рисунок [visibleFile], текстура уже показывает его ([shownFile]),
     * подмена закончилась ([busy] = false) и размер текстуры известен ([sized]).
     */
    fun drawingReady(visibleFile: String?, shownFile: String?, busy: Boolean, sized: Boolean): Boolean =
        visibleFile != null && visibleFile == shownFile && !busy && sized
}
