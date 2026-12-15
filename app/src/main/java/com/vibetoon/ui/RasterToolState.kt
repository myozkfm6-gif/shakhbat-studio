package com.vibetoon.ui

import androidx.compose.ui.graphics.ImageBitmap

/** Растровые инструменты левой панели: заливка, пипетка, выделение, смазка, перо (контур). 0.8.1: DEFORM - кисти деформации. */
enum class RasterTool { FILL, PIPETTE, SELECT, SMUDGE, PATH, LASSO_FILL, DEFORM }

/** Способ выделения: прямоугольник, овал, лассо, волшебная палочка. */
enum class SelMode { RECT, OVAL, LASSO, WAND }

/** Параметры заливки: порог цвета (0..255), расширение под контур (px), закрытие зазоров (px). */
/** 0.6.2: [allLayers] - образец «Все слои»: контур берётся и с видимых слоёв того же места (линии на слое выше). */
/**
 * 0.7.3: [refLayer] - «Слой контура» (как слой-образец в ibisPaint): контур берётся только с этого слоя, цвет - на активный
 * слой ([com.vibetoon.domain.raster.FillReference]); -1 - образец по [allLayers]. Слой контура не меняется.
 */
data class FillParams(val threshold: Int = 32, val expand: Int = 1, val gap: Int = 2, val allLayers: Boolean = true, val refLayer: Int = -1) {
    val source: Int get() = when {
        refLayer >= 0 -> com.vibetoon.domain.raster.FillReference.SOURCE_LAYER
        allLayers -> com.vibetoon.domain.raster.FillReference.SOURCE_ALL
        else -> com.vibetoon.domain.raster.FillReference.SOURCE_THIS
    }
}

/** Параметры смазки: диаметр в пикселях слоя и сила (0..1). */
data class SmudgeParams(val size: Float = 48f, val strength: Float = 0.6f)

/**
 * 0.8.1: кисти деформации (Сжатие, Расширение, Толкание, Вихрь - [com.vibetoon.domain.raster.DeformBrush]): диаметр в
 * пикселях слоя, сила (0..1); [pressure] - нажим пера меняет силу.
 */
data class DeformParams(val mode: com.vibetoon.domain.raster.DeformBrush.Mode = com.vibetoon.domain.raster.DeformBrush.Mode.PINCH,
                        val size: Float = 120f, val strength: Float = 0.5f, val pressure: Boolean = true)

/** Выделение на экране: маска, нарисованная в слое, и три угла слоя на экране (левый верхний, правый верхний, левый нижний). */
/** [outline] (0.3.9) - векторный контур выделения на экране: ломаные x0, y0, x1, y1, … */
/** [frame] (0.3.9) - рамка выделения на экране: 4 угла по часовой, 8 чисел (пусто - рамки нет). */
class SelOverlay(val bmp: ImageBitmap? = null, val corners: FloatArray = FloatArray(0), val outline: List<FloatArray> = emptyList(), val frame: FloatArray = FloatArray(0))

/** Жест в процессе: 0 - прямоугольник, 1 - овал (2 точки), 2 - лассо (ломаная), 3 - контур пера (точки). Координаты - пиксели экрана. */
/** kind 4 - узлы векторных примитивов (редактирование): [sel] - индекс выбранного узла в [pts]. */
/** [freeHandles] (пакет 21): ручки узла независимы - по флагу на группу [handles]. [curve] (пакет 20): кривая контура пера в работе на экране, вместо прямых между точками. [handles] (пакет 19): ручки Безье выбранного контура на экране - по 6 чисел: узел x,y, вход x,y, выход x,y; [selHandle] - индекс ручки (узел*2+0/1). */
class ToolDrag(val kind: Int, val pts: FloatArray, val closed: Boolean = false, val sel: Int = -1, val handles: FloatArray? = null, val selHandle: Int = -1, val curve: FloatArray? = null, val freeHandles: BooleanArray? = null)
