package com.vibetoon.ui.inspector

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import com.vibetoon.domain.ui.ScrubGesture
import com.vibetoon.domain.ui.SliderMath

/**
 * 0.3.3: панель с ползунками сообщает, что она прокручивается (или только что остановилась) - см.
 * [ScrubGesture.parentBusy]. Касание в это время ползунок не трогает.
 */
val LocalSliderScrollBusy = androidx.compose.runtime.compositionLocalOf<() -> Boolean> { { false } }

/**
 * 0.3.2: ползунок, который не сдвигается от прокрутки списка. Касание ничего не меняет, пока жест не решён
 * ([ScrubGesture.Mode.SLIDER]): тап ставит значение в точку касания, явно горизонтальная протяжка ведёт значение
 * от исходного (без скачка), вертикальный/диагональный сдвиг остаётся прокрутке. Доступность - setProgress.
 */
@Composable
fun SafeSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    description: String = ""
) {
    val cur by rememberUpdatedState(value)
    val out by rememberUpdatedState(onValueChange)
    val busy by rememberUpdatedState(LocalSliderScrollBusy.current)
    // 0.8.22: «Отклик пера на панелях» - перо листает панель, ползунок берёт после удержания
    val penSettle = com.vibetoon.domain.input.PenPanelResponse.settleMs(com.vibetoon.ui.theme.LocalAppSettings.current?.penPanelResponse ?: com.vibetoon.domain.input.PenPanelResponse.DEFAULT)
    val min = valueRange.start
    val max = valueRange.endInclusive
    var active by remember { mutableStateOf(false) }
    val primary = MaterialTheme.colorScheme.primary
    val trackOff = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val alpha = if (enabled) 1f else 0.38f
    val thumbDp = 10.dp
    Box(
        modifier
            .fillMaxWidth()
            .height(36.dp)
            .semantics {
                if (description.isNotEmpty()) contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(minOf(min, max), maxOf(min, max)), minOf(min, max)..maxOf(min, max))
                if (enabled) setProgress { v -> out(v.coerceIn(minOf(min, max), maxOf(min, max))); true } else disabled()
            }
            .then(if (!enabled) Modifier else Modifier.pointerInput(min, max, penSettle) {
                val slop = viewConfiguration.touchSlop
                val pad = thumbDp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    val stylus = down.type == PointerType.Stylus || down.type == PointerType.Eraser
                    val parentBusy = busy()   // 0.3.3: касание во время прокрутки панели - остановка прокрутки, не регулировка
                    var decision = ScrubGesture.Decision.PENDING
                    var last = down.position
                    while (decision == ScrubGesture.Decision.PENDING) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                        // прокрутка-родитель или второй палец уже забрали жест - ползунок не трогаем
                        if (c.isConsumed || ev.changes.count { it.pressed } > 1) return@awaitEachGesture
                        last = c.position
                        decision = ScrubGesture.decide(ScrubGesture.Mode.SLIDER, last.x - down.position.x, last.y - down.position.y,
                            c.uptimeMillis - down.uptimeMillis, !c.pressed, slop, stylus, parentBusy, penSettle)
                        if (decision == ScrubGesture.Decision.SCRUB || decision == ScrubGesture.Decision.TAP) c.consume()
                    }
                    val w = size.width - 2f * pad
                    when (decision) {
                        ScrubGesture.Decision.TAP -> out(SliderMath.valueAt(down.position.x - pad, w, min, max))
                        ScrubGesture.Decision.SCRUB -> {
                            active = true
                            try {
                                val start = cur
                                val from = last.x
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!c.pressed) { c.consume(); break }
                                    c.consume()
                                    out(SliderMath.dragValue(start, c.position.x - from, w, min, max))
                                }
                            } finally { active = false }
                        }
                        else -> Unit
                    }
                }
            }),
        contentAlignment = Alignment.CenterStart
    ) {
        Canvas(Modifier.fillMaxWidth().height(36.dp)) {
            val pad = thumbDp.toPx()
            val y = size.height / 2f
            val f = SliderMath.fraction(value, min, max)
            val x = pad + (size.width - 2f * pad) * f
            drawLine(trackOff.copy(alpha = trackOff.alpha * alpha), Offset(pad, y), Offset(size.width - pad, y), 4.dp.toPx(), StrokeCap.Round)
            drawLine(primary.copy(alpha = alpha), Offset(pad, y), Offset(x, y), 4.dp.toPx(), StrokeCap.Round)
            drawCircle(primary.copy(alpha = alpha), radius = if (active) pad * 1.15f else pad, center = Offset(x, y))
        }
    }
}
