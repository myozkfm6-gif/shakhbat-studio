package com.vibetoon.domain.input

/** В одном жесте пикер допускается только для неподвижного одиночного указателя. */
object LongPressPicker {
    fun cancelled(pointerStillDown: Boolean, pressedCount: Int, consumed: Boolean, distance: Float, slop: Float): Boolean =
        !pointerStillDown || pressedCount != 1 || consumed || !distance.isFinite() || distance > slop

    /**
     * 0.8.17: какие инструменты пускают пипетку удержанием. Кисть и ластик - да (точка под неподвижным пальцем
     * отменяется, так пипетка работает и в режиме полного рисования); тянется направляющая линейки - нет; растровые
     * инструменты (лассо, выделение, заливка) - нет: у них удержание занято своим жестом.
     */
    fun toolAllows(paintTool: Boolean, draggingGuide: Boolean, rasterTool: Boolean): Boolean =
        !rasterTool && !(paintTool && draggingGuide)
}
