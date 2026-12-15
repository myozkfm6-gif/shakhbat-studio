package com.vibetoon.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibetoon.domain.ui.ColorWindow
import com.vibetoon.ui.i18n.L
import com.vibetoon.ui.i18n.Text

/**
 * 0.8.22: плавающее окно цвета поверх редактора. Шапка двигает окно; отпущенное у левого или правого края окно
 * задвигается к краю - остаётся язычок с текущим цветом, касание выдвигает окно. Кнопка «×» закрывает окно и
 * возвращает кружок цвета на верхнюю панель. Каждое изменение цвета сразу уходит в [onColor] (как в диалоге).
 * Касания по окну не доходят до холста; холст не перерисовывается, пока окно двигают (это только слой интерфейса).
 */
@Composable
fun ColorWindowOverlay(
    frame: ColorWindow.Frame?,
    color: Long,
    onFrame: (ColorWindow.Frame) -> Unit,
    onColor: (Long) -> Unit,
    onEyedropper: () -> Unit,
    onClose: () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val areaW = maxWidth.value
        val areaH = maxHeight.value
        val left = com.vibetoon.ui.theme.LocalAppSettings.current?.leftHanded == true
        val f = ColorWindow.clamp(frame ?: ColorWindow.initial(areaW, areaH, left), areaW, areaH)
        val current by rememberUpdatedState(f)
        val density = LocalDensity.current.density
        if (f.hidden) {
            // язычок у края: текущий цвет и стрелка «выдвинуть»
            val shape = if (f.side == ColorWindow.Side.LEFT) RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp)
                else RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp)
            Surface(
                modifier = Modifier.offset(ColorWindow.tabX(f, areaW).dp, f.y.dp).size(ColorWindow.TAB_W.dp, ColorWindow.TAB_H.dp)
                    .clip(shape).clickable { onFrame(ColorWindow.show(current, areaW, areaH)) },
                shape = shape, tonalElevation = 6.dp, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface
            ) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
                    Box(Modifier.size(14.dp).clip(CircleShape).background(Color(color.toInt() or 0xFF000000.toInt())))
                    Icon(if (f.side == ColorWindow.Side.LEFT) Icons.Default.ChevronRight else Icons.Default.ChevronLeft, L("Показать окно цвета"), Modifier.size(18.dp))
                }
            }
        } else Surface(
            modifier = Modifier.offset(f.x.dp, f.y.dp).width(ColorWindow.width(areaW).dp).heightIn(max = (areaH - f.y).coerceAtLeast(ColorWindow.BAR).dp)
                // касания по пустому месту окна не проваливаются на холст
                .pointerInput(Unit) { detectDragGestures { change, _ -> change.consume() } },
            shape = RoundedCornerShape(10.dp), tonalElevation = 6.dp, shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().height(ColorWindow.BAR.dp).background(MaterialTheme.colorScheme.surfaceVariant)
                        .pointerInput(areaW, areaH) {
                            // рамка копится внутри жеста: между перерисовками приходит несколько сдвигов
                            var acc = current
                            detectDragGestures(
                                onDragStart = { acc = current },
                                onDragEnd = { onFrame(ColorWindow.release(acc, areaW, areaH)) },
                                onDragCancel = { onFrame(ColorWindow.clamp(acc, areaW, areaH)) }
                            ) { change, drag ->
                                change.consume()
                                acc = ColorWindow.moveBy(acc, drag.x / density, drag.y / density, areaW, areaH)
                                onFrame(acc)
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.DragIndicator, L("Перетащите, чтобы передвинуть окно"), modifier = Modifier.padding(start = 4.dp).size(18.dp))
                    Text("Цвет", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 4.dp))
                    IconButton({ onFrame(ColorWindow.hide(current, areaW, areaH)) }, Modifier.size(28.dp)) {
                        val toLeft = f.x + ColorWindow.width(areaW) / 2f < areaW / 2f
                        Icon(if (toLeft) Icons.Default.ChevronLeft else Icons.Default.ChevronRight, L("Задвинуть к краю"), Modifier.size(18.dp))
                    }
                    IconButton(onClose, Modifier.size(28.dp)) { Icon(Icons.Default.Close, L("Закрыть окно цвета"), Modifier.size(18.dp)) }
                }
                com.vibetoon.ui.inspector.ColorPickerDialog(
                    initial = color, onColor = onColor, onEyedropper = onEyedropper, onDismiss = onClose, asWindow = true
                )
            }
        }
    }
}
