package com.vibetoon.domain.raster

/**
 * 0.8.6: сверка геометрии рисования после цикла «выделить → переместить → снять выделение» (сообщение тестера: «выделил
 * и переместил, отменил выделение и потом перо начало мимо рисовать»).
 *
 * Перо переводит точку экрана в пиксель слоя так: экран → холст (камера вида) → доли рамки текстуры слоя (texQuad
 * сцены) → пиксель (доли × размер текстуры [paintSize], который VM помнит для слоя). Перенос выделения за край слоя
 * заменяет текстуру (другой размер и прямоугольник слоя, компенсирующая трансформация), перенос внутри слоя пишет
 * пиксели на месте, двумя пальцами - поворачивает и масштабирует. Если после этого хоть одно звено осталось от прежнего
 * состояния (размер текстуры в VM не совпал с GL, режим жеста переноса не сброшен, кэш обратной деформации - от прошлой
 * сцены), штамп ложится не под пером: смещение растёт к краю слоя (неверный масштаб) или постоянно (неверный сдвиг).
 *
 * Здесь - чистые правила; VM ([com.vibetoon.ui.MainViewModel.syncPaintGeometry]) вызывает сверку при снятии выделения,
 * при каждом новом выделении после записи переноса и при отмене рамки трансформации.
 */
object SelectionExitSync {
    /** Режимы растрового жеста, которые держат состояние переноса: 2 - перенос выделения, 7 - протяжка рамки. */
    private val MOVE_MODES = intArrayOf(2, 7)

    /** Режим жеста после снятия выделения: перенос и протяжка рамки сбрасываются, остальные (лассо и т.д.) - как были. */
    fun modeAfterExit(rasterMode: Int): Int = if (rasterMode in MOVE_MODES) 0 else rasterMode

    /** Размер текстуры в VM расходится с размером в GL (или его нет) - штамп лёг бы не под пером. */
    fun sizeMismatch(vm: IntArray?, gl: IntArray?): Boolean {
        if (gl == null || gl.size < 2 || gl[0] <= 0 || gl[1] <= 0) return false   // GL не ответил - нечего сверять
        return vm == null || vm.size < 2 || vm[0] != gl[0] || vm[1] != gl[1]
    }

    /**
     * Точка холста ([cx], [cy]) → пиксель текстуры [texW]×[texH] по рамке [quad] (углы (0,0), (1,0), (1,1), (0,1)
     * единичного квадрата на холсте; 8 чисел). Та же формула, что у кисти (MainViewModel.unitOf × paintSizes).
     * null - рамка вырождена.
     */
    fun layerPixel(quad: FloatArray, texW: Int, texH: Int, cx: Float, cy: Float): FloatArray? {
        if (quad.size < 8 || texW <= 0 || texH <= 0) return null
        val ex = quad[2] - quad[0]; val ey = quad[3] - quad[1]
        val fx = quad[6] - quad[0]; val fy = quad[7] - quad[1]
        val det = ex * fy - ey * fx
        if (kotlin.math.abs(det) < 1e-6f) return null
        val px = cx - quad[0]; val py = cy - quad[1]
        val u = (px * fy - py * fx) / det
        val v = (ex * py - ey * px) / det
        return floatArrayOf(u * texW, v * texH)
    }

    /** Пиксель текстуры → точка холста (обратное к [layerPixel]): где на холсте окажется штамп. */
    fun canvasPoint(quad: FloatArray, texW: Int, texH: Int, x: Float, y: Float): FloatArray? {
        if (quad.size < 8 || texW <= 0 || texH <= 0) return null
        val u = x / texW; val v = y / texH
        return floatArrayOf(quad[0] + u * (quad[2] - quad[0]) + v * (quad[6] - quad[0]),
            quad[1] + u * (quad[3] - quad[1]) + v * (quad[7] - quad[1]))
    }
}
