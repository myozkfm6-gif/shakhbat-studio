package com.vibetoon.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibetoon.domain.ui.EyedropperSession
import com.vibetoon.domain.ui.ReferenceView
import com.vibetoon.domain.ui.ReferenceWindow
import com.vibetoon.ui.i18n.L
import com.vibetoon.ui.i18n.Text

/**
 * Спринт 56: плавающее окно референса поверх редактора (как в ibisPaint): картинка-образец, которую можно двигать за
 * шапку, сворачивать в полоску, заменять и закрывать. Это только окно интерфейса - сцена, кадр, проект и экспорт его
 * не видят. Касания по окну не доходят до холста.
 * 0.5.2: размер - за любую сторону (левую, правую, нижнюю) или нижний уголок; картинку внутри окна можно двигать,
 * масштабировать и поворачивать пальцами или пером (как холст), кнопка «Сбросить вид» возвращает её на место;
 * пипетка берёт цвет и с референса - инструментом «Пипетка» (касание) или долгим нажатием, с каплей над пальцем.
 */
@Composable
fun ReferenceWindowOverlay(vm: MainViewModel, onReplace: () -> Unit) {
    val ref by vm.reference.collectAsStateWithLifecycle()
    val r = ref ?: return
    val stored by vm.referenceFrame.collectAsStateWithLifecycle()
    val view by vm.referenceView.collectAsStateWithLifecycle()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val areaW = maxWidth.value
        val areaH = maxHeight.value
        val aspect = r.aspect
        val frame = ReferenceWindow.clamp(stored ?: ReferenceWindow.initial(aspect, areaW, areaH, com.vibetoon.ui.theme.LocalAppSettings.current?.leftHanded == true), aspect, areaW, areaH)
        val current by rememberUpdatedState(frame)
        val currentView by rememberUpdatedState(view)
        val (w, h) = ReferenceWindow.size(frame, aspect, areaW, areaH)
        val density = LocalDensity.current.density
        Surface(
            modifier = Modifier.offset(frame.x.dp, frame.y.dp).size(w.dp, h.dp),
            shape = RoundedCornerShape(8.dp),
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().height(ReferenceWindow.BAR.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .pointerInput(areaW, areaH, aspect) {
                            // рамка копится внутри жеста: между перерисовками приходит несколько сдвигов
                            var f = current
                            detectDragGestures(onDragStart = { f = current }) { change, drag ->
                                change.consume()
                                f = ReferenceWindow.moveBy(f, drag.x / density, drag.y / density, aspect, areaW, areaH)
                                vm.setReferenceFrame(f)
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.DragIndicator, L("Перетащите, чтобы передвинуть окно"), modifier = Modifier.padding(start = 4.dp).size(18.dp))
                    Text("Референс", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 4.dp))
                    IconButton(onReplace, Modifier.size(28.dp)) { Icon(Icons.Default.Image, L("Заменить картинку"), Modifier.size(18.dp)) }
                    // 0.5.2: вид картинки (сдвиг, масштаб, поворот) - на место
                    IconButton(vm::resetReferenceView, Modifier.size(28.dp), enabled = !view.isIdentity && !frame.collapsed) {
                        Icon(Icons.Default.CenterFocusStrong, L("Сбросить вид"), Modifier.size(18.dp))
                    }
                    IconButton({ vm.setReferenceFrame(ReferenceWindow.toggleCollapsed(current, aspect, areaW, areaH)) }, Modifier.size(28.dp)) {
                        if (frame.collapsed) Icon(Icons.Default.CropSquare, L("Развернуть окно"), Modifier.size(18.dp))
                        else Icon(Icons.Default.Remove, L("Свернуть окно"), Modifier.size(18.dp))
                    }
                    IconButton(vm::closeReference, Modifier.size(28.dp)) { Icon(Icons.Default.Close, L("Закрыть референс"), Modifier.size(18.dp)) }
                }
                if (!frame.collapsed) Box(
                    Modifier.fillMaxSize().clipToBounds()
                        .pointerInput(r) { referenceGestures(vm, r, { current }, { currentView }, density) }
                ) {
                    Image(
                        r.bitmap, contentDescription = r.name.ifEmpty { null }, contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            translationX = view.panX; translationY = view.panY
                            scaleX = view.zoom; scaleY = view.zoom
                            rotationZ = view.rotation
                        }
                    )
                    // уголок - подсказка: размер меняется за стороны и нижние уголки
                    Surface(Modifier.align(Alignment.BottomEnd).padding(4.dp), shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)) {
                        Icon(Icons.Default.OpenInFull, L("Потяните, чтобы изменить размер"), Modifier.padding(3.dp).size(14.dp))
                    }
                }
            }
        }
        if (!frame.collapsed) {
            // 0.5.2: ручки размера поверх краёв окна (наполовину снаружи - их легко поймать пальцем)
            val t = EDGE_TOUCH
            val c = CORNER_TOUCH
            fun handle(edge: ReferenceWindow.Edge, x: Float, y: Float, hw: Float, hh: Float) = Modifier
                .offset(x.dp, y.dp).size(hw.coerceAtLeast(1f).dp, hh.coerceAtLeast(1f).dp)
                .pointerInput(edge, areaW, areaH, aspect) {
                    var f = current
                    detectDragGestures(onDragStart = { f = current }) { change, drag ->
                        change.consume()
                        f = ReferenceWindow.resizeEdge(f, edge, drag.x / density, drag.y / density, aspect, areaW, areaH)
                        vm.setReferenceFrame(f)
                    }
                }
            Box(handle(ReferenceWindow.Edge.LEFT, frame.x - t / 2, frame.y + ReferenceWindow.BAR, t, h - ReferenceWindow.BAR - c / 2))
            Box(handle(ReferenceWindow.Edge.RIGHT, frame.x + w - t / 2, frame.y + ReferenceWindow.BAR, t, h - ReferenceWindow.BAR - c / 2))
            Box(handle(ReferenceWindow.Edge.BOTTOM, frame.x + c / 2, frame.y + h - t / 2, w - c, t))
            Box(handle(ReferenceWindow.Edge.BOTTOM_LEFT, frame.x - c / 2, frame.y + h - c / 2, c, c))
            Box(handle(ReferenceWindow.Edge.BOTTOM_RIGHT, frame.x + w - c / 2, frame.y + h - c / 2, c, c))
        }
        // 0.5.2: капля пипетки по референсу - над окном (не обрезается его краем)
        EyedropperLoupeLayer(vm, EyedropperSession.Source.REFERENCE)
    }
}

/** Толщина ручки стороны и размер ручки уголка, dp. */
private const val EDGE_TOUCH = 16f
private const val CORNER_TOUCH = 28f

/**
 * 0.5.2: жесты в области картинки: пипетка (инструмент «Пипетка», пипетка палитры или долгое нажатие) - капля идёт за
 * пальцем и берёт цвет при отпускании; иначе один палец/перо двигает картинку, два пальца - масштаб и поворот.
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.referenceGestures(
    vm: MainViewModel, r: MainViewModel.ReferenceImage, frameNow: () -> ReferenceWindow.Frame,
    viewNow: () -> ReferenceView.View, density: Float
) {
    val slop = viewConfiguration.touchSlop
    val holdMs = viewConfiguration.longPressTimeoutMillis
    val imgW = r.bitmap.width
    val imgH = r.bitmap.height
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        down.consume()
        val boxW = size.width.toFloat()
        val boxH = size.height.toFloat()
        val f0 = frameNow()
        // точка области картинки -> координаты слоя окна (там рисуется капля)
        val originX = f0.x * density
        val originY = (f0.y + ReferenceWindow.BAR) * density
        var v = viewNow()
        fun pick(phase: Int, p: Offset) {
            val px = if (phase <= 1) ReferenceView.toImage(p.x, p.y, boxW, boxH, imgW, imgH, v)?.let { (ix, iy) -> vm.referencePixel(ix, iy) } else null
            vm.referencePick(phase, originX + p.x, originY + p.y, px)
        }
        var last = down.position
        var early: PointerEvent? = null
        var picking = vm.referencePickByTool()
        if (!picking) {
            // удержание без движения - пипетка; сдвиг, второй палец или отпускание - обычный жест
            val held = withTimeoutOrNull(holdMs) {
                while (true) {
                    val ev = awaitPointerEvent()
                    val c = ev.changes.firstOrNull { it.id == down.id }
                    if (c == null || !c.pressed || ev.changes.count { it.pressed } >= 2 || (c.position - down.position).getDistance() > slop) {
                        early = ev
                        break
                    }
                    last = c.position
                    c.consume()
                }
                false
            } == null
            if (held) picking = true
        }
        if (picking) {
            pick(0, last)
            while (true) {
                val ev = awaitPointerEvent()
                val c = ev.changes.firstOrNull { it.id == down.id }
                ev.changes.forEach { it.consume() }
                if (c == null || ev.changes.count { it.pressed } >= 2) {
                    // второй палец - отмена: капля исчезает, жест дожидается отпускания всех пальцев
                    pick(3, last)
                    while (ev.changes.any { it.pressed } && awaitPointerEvent().changes.onEach { it.consume() }.any { it.pressed }) Unit
                    break
                }
                if (!c.pressed) { pick(2, last); break }
                last = c.position
                pick(1, last)
            }
            return@awaitEachGesture
        }
        var pendingEvent = early
        while (true) {
            val e = pendingEvent ?: awaitPointerEvent()
            pendingEvent = null
            if (e.changes.none { it.pressed }) break
            val centroid = e.calculateCentroid(useCurrent = false)
            val pan = e.calculatePan()
            val zoom = e.calculateZoom()
            val rot = e.calculateRotation()
            if (centroid.isSpecified && (zoom != 1f || rot != 0f || pan != Offset.Zero)) {
                v = ReferenceView.gesture(v, boxW, boxH, centroid.x, centroid.y, pan.x, pan.y, zoom, rot)
                vm.setReferenceView(v)
            }
            e.changes.forEach { it.consume() }
        }
    }
}
