package com.vibetoon.ui.shell

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * 0.7.2: рамки панелей, лежащих поверх верхнего края холста (строка кнопок режима рисования, строки инструментов,
 * баннер символа, кнопки угла). Бейдж угла поворота холста встаёт ниже них ([com.vibetoon.domain.ui.AngleBadgePlacement]),
 * чтобы градусы всегда были видны целиком. Рамка снимается, когда панель уходит из композиции.
 */
object CanvasTopBands {
    val bands = mutableStateMapOf<String, FloatArray>()
}

fun Modifier.canvasTopBand(key: String): Modifier = composed {
    DisposableEffect(key) { onDispose { CanvasTopBands.bands.remove(key) } }
    onGloballyPositioned { c ->
        val r = c.boundsInRoot()
        val arr = floatArrayOf(r.left, r.top, r.right, r.bottom)
        val old = CanvasTopBands.bands[key]
        if (old == null || !old.contentEquals(arr)) {
            if (r.width <= 0f || r.height <= 0f) CanvasTopBands.bands.remove(key) else CanvasTopBands.bands[key] = arr
        }
    }
}
