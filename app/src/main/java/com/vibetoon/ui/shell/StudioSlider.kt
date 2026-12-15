package com.vibetoon.ui.shell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibetoon.domain.ui.SliderMath
import com.vibetoon.domain.ui.StudioSliderMath
import com.vibetoon.ui.i18n.L
import com.vibetoon.ui.i18n.Text

/**
 * 0.3.6: ползунок конструктора кистей (не общий с быстрой панелью кисти). Строка: подпись (до двух строк, не
 * обрезается на узком экране) и значение в плашке; под ней − [дорожка 44 dp] +. Касание в любом месте дорожки ставит
 * значение туда, протяжка ведёт его плавно, палец отведён вверх/вниз - точная регулировка; вертикальный свайп и
 * быстрый мах остаются прокрутке списка, удержание на месте захватывает ползунок. Кнопки − / + - точный шаг [step]
 * (0 - автоматически), удержание повторяет с ускорением.
 */
@Composable
fun StudioSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, shown: String, step: Float = 0f, onChange: (Float) -> Unit) {
    val min = range.start
    val max = range.endInclusive
    val cur by rememberUpdatedState(value.coerceIn(min, max))
    val out by rememberUpdatedState(onChange)
    val busy by rememberUpdatedState(com.vibetoon.ui.inspector.LocalSliderScrollBusy.current)
    // 0.8.22: «Отклик пера на панелях» (Стилус) - перо листает список, ползунок берёт после удержания
    val penSettle = com.vibetoon.domain.input.PenPanelResponse.settleMs(com.vibetoon.ui.theme.LocalAppSettings.current?.penPanelResponse ?: com.vibetoon.domain.input.PenPanelResponse.DEFAULT)
    val fine = if (step > 0f) step else StudioSliderMath.autoStep(min, max)
    val desc = L(label)
    val less = L("Меньше")
    val more = L("Больше")
    var active by remember { mutableStateOf(false) }
    var fineMode by remember { mutableStateOf(false) }
    val primary = MaterialTheme.colorScheme.primary
    val trackOff = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Box(
                Modifier.widthIn(min = 52.dp).clip(RoundedCornerShape(6.dp))
                    .background(if (active) primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.Text(shown, fontSize = 12.sp, maxLines = 1, softWrap = false,
                    color = if (active) primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (active && fineMode) Text("Точная регулировка", fontSize = 10.sp, color = primary)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            StepButton(Icons.Default.Remove, less, cur > min) { val v = StudioSliderMath.nudge(cur, -1, fine, min, max); if (v != cur) out(v) }
            Box(
                Modifier.weight(1f).height(StudioSliderMath.TRACK_DP.dp)
                    .semantics {
                        contentDescription = desc
                        progressBarRangeInfo = ProgressBarRangeInfo(cur, minOf(min, max)..maxOf(min, max))
                        setProgress { v -> out(v.coerceIn(minOf(min, max), maxOf(min, max))); true }
                    }
                    .pointerInput(min, max, penSettle) {
                        val slop = viewConfiguration.touchSlop
                        val pad = 10.dp.toPx()
                        val fineDist = StudioSliderMath.FINE_DP.dp.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = true)
                            val stylus = down.type == PointerType.Stylus || down.type == PointerType.Eraser
                            val parentBusy = busy()
                            val t0 = down.uptimeMillis
                            var decision = StudioSliderMath.Decision.PENDING
                            var last = down.position
                            var lastT = t0
                            while (decision == StudioSliderMath.Decision.PENDING) {
                                val holdMs = if (stylus) maxOf(StudioSliderMath.HOLD_MS, penSettle) else StudioSliderMath.HOLD_MS
                                val wait = (holdMs - (lastT - t0)).coerceAtLeast(1L)
                                val ev = withTimeoutOrNull(wait) { awaitPointerEvent() }
                                if (ev == null) {
                                    lastT = t0 + holdMs
                                    decision = StudioSliderMath.decide(last.x - down.position.x, last.y - down.position.y, lastT - t0, false, slop, stylus, parentBusy, penSettle)
                                    continue
                                }
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                                // список или второй палец уже забрали жест - ползунок в стороне
                                if (c.isConsumed || ev.changes.count { it.pressed } > 1) return@awaitEachGesture
                                last = c.position; lastT = c.uptimeMillis
                                decision = StudioSliderMath.decide(last.x - down.position.x, last.y - down.position.y, lastT - t0, !c.pressed, slop, stylus, parentBusy, penSettle)
                                if (decision == StudioSliderMath.Decision.DRAG || decision == StudioSliderMath.Decision.TAP) c.consume()
                            }
                            val w = size.width - 2f * pad
                            when (decision) {
                                StudioSliderMath.Decision.TAP -> out(SliderMath.valueAt(down.position.x - pad, w, min, max))
                                StudioSliderMath.Decision.DRAG -> {
                                    active = true
                                    try {
                                        // значение встаёт под палец в точке касания, дальше - плавно за пальцем
                                        var v = SliderMath.valueAt(down.position.x - pad, w, min, max)
                                        out(v)
                                        var prev = down.position.x
                                        val mid = size.height / 2f
                                        while (true) {
                                            val ev = awaitPointerEvent()
                                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                            if (!c.pressed) { c.consume(); break }
                                            c.consume()
                                            val scale = StudioSliderMath.dragScale(c.position.y - mid, fineDist)
                                            fineMode = scale < 1f
                                            v = StudioSliderMath.drag(v, c.position.x - prev, w, scale, min, max)
                                            prev = c.position.x
                                            out(v)
                                        }
                                    } finally { active = false; fineMode = false }
                                }
                                else -> Unit
                            }
                        }
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                Canvas(Modifier.fillMaxWidth().height(StudioSliderMath.TRACK_DP.dp)) {
                    val pad = 10.dp.toPx()
                    val y = size.height / 2f
                    val f = SliderMath.fraction(cur, min, max)
                    val x = pad + (size.width - 2f * pad) * f
                    val h = (if (active) 6.dp else 4.dp).toPx()
                    drawLine(trackOff, Offset(pad, y), Offset(size.width - pad, y), h, StrokeCap.Round)
                    drawLine(primary, Offset(pad, y), Offset(x, y), h, StrokeCap.Round)
                    if (active) drawCircle(primary.copy(alpha = 0.22f), radius = pad * 2f, center = Offset(x, y))
                    drawCircle(primary, radius = if (active) pad * 1.2f else pad, center = Offset(x, y))
                }
            }
            StepButton(Icons.Default.Add, more, cur < max) { val v = StudioSliderMath.nudge(cur, +1, fine, min, max); if (v != cur) out(v) }
        }
    }
}

/** Кнопка точного шага: касание - один шаг, удержание - повтор с ускорением (StudioSliderMath.repeatDelayMs). */
@Composable
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, enabled: Boolean, onStep: () -> Unit) {
    val step by rememberUpdatedState(onStep)
    val on by rememberUpdatedState(enabled)
    var pressed by remember { mutableStateOf(false) }
    val tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.85f else 0.3f)
    Box(
        Modifier.size(StudioSliderMath.BUTTON_DP.dp).clip(RoundedCornerShape(10.dp))
            .background(if (pressed) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else androidx.compose.ui.graphics.Color.Transparent)
            .semantics { contentDescription = desc }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    if (!on) return@awaitEachGesture
                    down.consume()
                    pressed = true
                    try {
                        step()
                        var i = 0
                        while (true) {
                            val ev = withTimeoutOrNull(StudioSliderMath.repeatDelayMs(i)) { awaitPointerEvent() }
                            if (ev == null) { if (on) step(); i++; continue }
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) { c.consume(); break }
                            // палец ушёл с кнопки - повтор прекращается
                            if (c.position.x < 0f || c.position.y < 0f || c.position.x > size.width || c.position.y > size.height) break
                            c.consume()
                        }
                    } finally { pressed = false }
                }
            },
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, Modifier.size(20.dp), tint = tint) }
}
