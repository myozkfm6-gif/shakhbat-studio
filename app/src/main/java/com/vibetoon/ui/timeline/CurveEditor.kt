package com.vibetoon.ui.timeline

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import com.vibetoon.ui.motion.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import com.vibetoon.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibetoon.domain.anim.Curve
import com.vibetoon.domain.anim.CurveHit
import com.vibetoon.domain.anim.CurveLoop
import com.vibetoon.domain.anim.CurveProc
import com.vibetoon.domain.anim.CurveView
import com.vibetoon.domain.anim.UserCurves
import com.vibetoon.domain.ui.CurveEditorLayout
import com.vibetoon.domain.ui.CurvePreviewBall
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.vibetoon.ui.i18n.L
import com.vibetoon.ui.shell.AdaptiveDialog
import com.vibetoon.ui.shell.coachTarget

private const val HIT_DP = 26f
/** Спринт 67: касание внутри видимого жёлтого круга выбранного узла - всегда сам узел, а не его усик. */
private const val CORE_DP = 12f
private const val G_CANCEL = 0
private const val G_UP = 1
private const val G_DRAG = 2
private const val G_LONG = 3
/** Поля графика: слева - подписи значений, снизу - подписи времени. */
private const val PAD_LEFT_DP = 40f
private const val PAD_DP = 16f
private const val PAD_BOTTOM_DP = 22f

/** Вкладки окна графиков (как в Alight Motion: ручная правка, библиотека пресетов, физика). */
private enum class CurveTab(val title: String) { BEZIER("Безье"), PRESETS("Пресеты"), PHYSICS("Физика"), LOOP("Цикл") }

/** Быстрые формы - всегда на виду над вкладками: линейно, разгон, торможение, S-кривая, перелёт, отскок. */
private val QUICK: List<Pair<String, () -> Curve>> = listOf(
    "Линейно" to { Curve.LINEAR },
    "Плавное начало" to { Curve.of(com.vibetoon.domain.anim.EasingType.EASE_IN) },
    "Плавный конец" to { Curve.of(com.vibetoon.domain.anim.EasingType.EASE_OUT) },
    "Плавно и там и там" to { Curve.of(com.vibetoon.domain.anim.EasingType.EASE_IN_OUT) },
    "Перелёт в конце" to { Curve.bezier(0.34f, 1.56f, 0.64f, 1f) },
    "Отскок" to { Curve(CurveProc.defaults(CurveProc.Kind.BOUNCE)) }
)

/**
 * Редактор кривой плавности (0.3.4, по образцу Alight Motion): график «время (x) - значение (y)» между двумя ключами.
 * Время всегда 0..1 (усики не выходят за левый и правый край), значение может уходить ниже 0 и выше 1 (перелёт, замах):
 * сетка с подписями в процентах и окно графика расширяется, чтобы перелёт был виден целиком.
 * Окно подстраивается под экран ([CurveEditorLayout]): на широком - график слева, параметры справа; в портрете
 * телефона - график сверху, параметры с прокруткой снизу. Над вкладками - быстрые формы; вкладки:
 *  - «Безье» - узлы и усики (In красный, Out синий), точные X / Y выбранного узла;
 *  - «Пресеты» - группы готовых кривых с миниатюрами и «Мои кривые»;
 *  - «Физика» - отскок, упругость, пружина, колебания между двумя ключами с настройкой амплитуды, частоты и затухания
 *    (без дублирования ключей вручную).
 * Меню «⋮» (иконка) в заголовке: «Копировать», «Вставить», «Сохранить…», «Сбросить». Изменения применяются сразу;
 * [onChange] получает кривую и признак «начало жеста» (точка отмены).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CurveEditorDialog(
    initial: Curve, onChange: (Curve, Boolean) -> Unit, title: String = "Кривая плавности", note: String? = null,
    // спринт 49: буфер обмена кривой и свои кривые (общие для всех проектов)
    clipboard: List<Float>? = null, onCopy: ((Curve) -> Unit)? = null,
    userCurves: List<UserCurves.Saved> = emptyList(), onSaveUser: ((String, Curve) -> Unit)? = null, onDeleteUser: ((String) -> Unit)? = null,
    // 0.7.5: кривая отдельного свойства трансформации (null - выбора нет: у ключей окна нет трансформации)
    channel: Int = com.vibetoon.domain.anim.Channels.ALL, onChannel: ((Int) -> Unit)? = null, ownChannels: Set<Int> = emptySet(),
    onDismiss: () -> Unit
) {
    // 0.3.7: форма одного цикла (её правят узлы, пресеты и физика) и цикл отдельно; в ключи уходит форма с циклом
    var curve by remember { mutableStateOf(initial.base()) }
    var loop by remember { mutableStateOf(initial.loop) }
    var sel by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var saveOpen by remember { mutableStateOf(false) }
    var deleteName by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableStateOf(if (initial.proc != null) CurveTab.PHYSICS else CurveTab.BEZIER) }
    // окно значений графика: пересчитывается до касания и после отпускания, но не во время жеста
    // 0.3.7: окно выровнено по сетке 25 % и меняется с гистерезисом (CurveView.snapped / settle) - при правке кривой,
    // «Перелёте» и ползунках физики окно не дрожит
    var view by remember { mutableStateOf(CurveView.snapped(initial.base())) }
    // 0.4.1: окно графика без анимации границ: кривая, узлы и усики-стрелки сразу рисуются в текущем состоянии.
    // Раньше границы «доезжали» 220 мс (tween) - после пресета, отпускания или перекомпоновки стрелки и узлы
    // появлялись на старом месте и догоняли; от дрожания окна по-прежнему защищают сетка 25 % и гистерезис (settle)
    var dragging by remember { mutableStateOf(false) }
    // текущая точка под пальцем (время, значение) - подпись над графиком
    var readout by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    // ползунки физики: одна точка отмены на одно движение ползунка
    var slideKey by remember { mutableStateOf("") }
    // 0.7.5: связанные усики - у гладкого узла второй усик поворачивается вслед (как в Alight Motion); у угла - раздельно
    var linkHandles by remember { mutableStateOf(true) }
    var slideAt by remember { mutableLongStateOf(0L) }
    // 0.7.6: смена свойства - то же окно (без key(curveChannel) и пересоздания диалога): кривая, узел и окно значений -
    // нового свойства, вкладка и прокрутка остаются (CurveEditorLayout.tabAfterChannel) - экран не прыгает
    var shownChannel by remember { mutableIntStateOf(channel) }
    androidx.compose.runtime.LaunchedEffect(channel) {
        if (shownChannel != channel) {
            shownChannel = channel
            val b = initial.base()
            curve = b; loop = initial.loop; sel = 0; readout = null; dragging = false
            view = CurveView.snapped(b)
            tab = CurveTab.values()[CurveEditorLayout.tabAfterChannel(tab.ordinal, initial.proc != null)]
        }
    }
    // 0.7.6: высота содержимого вкладок не уменьшается при переключении (CurveEditorLayout.stableMinHeight)
    var tabsMinPx by remember { mutableIntStateOf(0) }
    var tabsWidthPx by remember { mutableIntStateOf(-1) }
    val pasted = remember(clipboard) { com.vibetoon.domain.anim.CurveClipboard.valid(clipboard) }
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    val ink = MaterialTheme.colorScheme.onSurface
    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    val over = Color(0xFFFF7043)
    val loopColor = Color(0xFF26C6DA)
    val measurer = rememberTextMeasurer()
    // 0.3.8: шаг урока про вкладку окна графика сам открывает её (кнопка шага сразу на экране)
    val coachTargets = com.vibetoon.ui.shell.Coach.session?.steps?.getOrNull(com.vibetoon.ui.shell.Coach.index)?.targets
    androidx.compose.runtime.LaunchedEffect(coachTargets) {
        com.vibetoon.domain.tutorial.CurveCoach.tabFor(coachTargets)?.let { tab = CurveTab.values()[it] }
    }

    fun emit(c: Curve, first: Boolean) = onChange(c.looped(loop), first)
    fun push(c: Curve, first: Boolean) { curve = c; emit(c, first); if (!dragging) view = CurveView.settle(view, CurveView.snapped(c)) }
    /** Новая форма целиком (пресет, физика, сброс): окно сразу по ней. [exact] - кривая со своим циклом (вставка, «Мои кривые»). */
    fun choose(c: Curve, exact: Boolean = false) {
        sel = 0
        if (exact) loop = c.loop
        val b = c.base()
        curve = b; emit(b, true); view = CurveView.settle(view, CurveView.snapped(b), 0f)
    }
    fun setLoop(l: CurveLoop?, first: Boolean) { loop = l?.takeIf { it.cycles > 1 }; emit(curve, first) }
    fun slide(key: String, c: Curve) {
        val now = System.currentTimeMillis()
        val first = key != slideKey || now - slideAt > 700L
        slideKey = key; slideAt = now
        push(c, first)
    }

    AdaptiveDialog(
        onDismissRequest = onDismiss, title = title, maxWidth = 1040.dp, scrollable = false,
        headerActions = {
            // как в Alight Motion: копирование, вставка и сохранение формы - в меню «три точки»
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.coachTarget("curve:menu")) { Icon(Icons.Default.MoreVert, L("Действия с кривой")) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (onCopy != null) {
                        DropdownMenuItem(text = { Text("Копировать") }, onClick = { menu = false; onCopy(curve.looped(loop)) })
                        DropdownMenuItem(text = { Text("Вставить") }, enabled = pasted != null, onClick = { menu = false; pasted?.let { choose(it, exact = true); tab = if (it.proc != null) CurveTab.PHYSICS else CurveTab.BEZIER } })
                    }
                    if (onSaveUser != null) DropdownMenuItem(text = { Text("Сохранить…") }, onClick = { menu = false; saveOpen = true })
                    DropdownMenuItem(text = { Text("Сбросить") }, onClick = { menu = false; loop = null; choose(Curve.LINEAR); tab = CurveTab.BEZIER })
                }
            }
        },
        buttons = { TextButton(onClick = onDismiss, modifier = Modifier.coachTarget("curve:done")) { Text("Готово") } },
        // 0.3.8: урок «Ключи и графики» - подсказки и подсветка внутри окна графика (у диалога своё окно)
        overlay = { if (com.vibetoon.ui.shell.Coach.session != null) com.vibetoon.ui.shell.CoachOverlay(dialog = true) }
    ) {
        val graph = @Composable { m: Modifier ->
            Canvas(
                m.coachTarget("curve:graph").clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    // спринт 67: ОДИН обработчик на весь жест - цель (узел / усик In / усик Out) выбирается один раз при
                    // касании (ближайшая точка, жёлтый круг - всегда узел) и держится до отпускания, соседние точки не
                    // двигаются. Тап - выбрать узел, двойной тап по линии - новый узел, долгое нажатие по узлу БЕЗ движения
                    // и отпускание - удалить (удержание перед перетягиванием больше не удаляет узел).
                    // 0.3.4: у физической кривой узлов нет - форма задаётся ползунками вкладки «Физика».
                    .pointerInput(Unit) {
                        val padL = PAD_LEFT_DP.dp.toPx(); val pad = PAD_DP.dp.toPx(); val padB = PAD_BOTTOM_DP.dp.toPx()
                        val reach = HIT_DP.dp.toPx()
                        val core = CORE_DP.dp.toPx()
                        val doubleReach = 32.dp.toPx()
                        fun gw() = (size.width - padL - pad).coerceAtLeast(1f)
                        fun gh() = (size.height - pad - padB).coerceAtLeast(1f)
                        fun px(x: Float) = padL + x * gw()
                        // окно читается из состояния при каждом событии (обработчик живёт весь диалог - pointerInput(Unit))
                        fun py(y: Float) = pad + (1f - (y - view.first) / (view.second - view.first)) * gh()
                        fun gx(p: Float) = (p - padL) / gw()
                        fun gy(p: Float) = view.first + (1f - (p - pad) / gh()) * (view.second - view.first)
                        fun pts(c: Curve) = c.nodes.map { CurveHit.P(px(it.x), py(it.y)) }
                        var lastTapAt = 0L
                        var lastTapPos = Offset.Zero
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val c0 = curve
                            if (c0.proc != null || c0.nodes.isEmpty()) return@awaitEachGesture
                            val s0 = sel.coerceIn(0, c0.nodes.size - 1)
                            val n0 = c0.nodes[s0]
                            val touch = CurveHit.P(down.position.x, down.position.y)
                            val hit = CurveHit.pick(
                                pts(c0), s0,
                                if (s0 > 0) CurveHit.P(px(n0.x + n0.inX), py(n0.y + n0.inY)) else null,
                                if (s0 < c0.nodes.size - 1) CurveHit.P(px(n0.x + n0.outX), py(n0.y + n0.outY)) else null,
                                touch, reach, core
                            )
                            // 0.4.1: узел под пальцем выбирается сразу при касании - его стрелки видны без задержки
                            sel = CurveHit.selectedOnDown(sel, hit)
                            val slop = viewConfiguration.touchSlop
                            var upAt = -1L
                            var phase = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                var r = G_CANCEL
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (ev.changes.count { it.pressed } > 1) break
                                    if (!ch.pressed) { upAt = ch.uptimeMillis; r = G_UP; break }
                                    if ((ch.position - down.position).getDistance() > slop) {
                                        // мимо точек - жест отдаётся прокрутке окна
                                        if (hit != null) { ch.consume(); r = G_DRAG }
                                        break
                                    }
                                }
                                r
                            } ?: G_LONG
                            if (phase == G_LONG) {
                                // долгое нажатие: удалить узел, только если палец так и не поехал
                                var r = G_CANCEL
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (ev.changes.count { it.pressed } > 1) break
                                    if (!ch.pressed) { r = G_LONG; break }
                                    if ((ch.position - down.position).getDistance() > slop) { if (hit != null) { ch.consume(); r = G_DRAG }; break }
                                }
                                phase = r
                                if (phase == G_LONG) {
                                    val i = CurveHit.nodeAt(pts(c0), touch, reach)
                                    if (curve === c0 && hit != null && hit.kind == CurveHit.Kind.NODE && i == hit.index && i > 0 && i < c0.nodes.size - 1) {
                                        sel = (i - 1).coerceAtLeast(0); push(c0.without(i), true)
                                    }
                                    return@awaitEachGesture
                                }
                            }
                            if (phase == G_UP) {
                                val dbl = upAt - lastTapAt <= viewConfiguration.doubleTapTimeoutMillis &&
                                    (down.position - lastTapPos).getDistance() <= doubleReach
                                if (dbl) {
                                    lastTapAt = 0L
                                    val added = c0.insertAt(gx(down.position.x))
                                    if (added !== c0) {
                                        val idx = added.nodes.indexOfFirst { n -> c0.nodes.none { it === n } }
                                        if (idx >= 0) sel = idx
                                        push(added, true)
                                    }
                                } else {
                                    lastTapAt = upAt; lastTapPos = down.position
                                    if (hit != null && hit.kind == CurveHit.Kind.NODE) sel = hit.index
                                }
                                return@awaitEachGesture
                            }
                            if (phase != G_DRAG || hit == null) return@awaitEachGesture
                            // перетаскивание: цель зафиксирована; сдвиг от точки захвата (точка не прыгает под палец)
                            val at = CurveHit.positionOf(c0, hit) ?: return@awaitEachGesture
                            val grab = down.position - Offset(px(at.first), py(at.second))
                            sel = hit.index
                            emit(c0, true)
                            dragging = true
                            readout = at
                            var mine = c0
                            try {
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed || ev.changes.count { it.pressed } > 1) break
                                    // спринт 54: кривую заменили во время жеста (пресет, вставка, Undo) - жест закончен
                                    if (curve !== mine) break
                                    ch.consume()
                                    val p = ch.position - grab
                                    val updated = CurveHit.drag(mine, hit, gx(p.x), gy(p.y), linkHandles)
                                    if (updated !== mine) {
                                        mine = updated; curve = updated; emit(updated, false)
                                        readout = CurveHit.positionOf(updated, hit)
                                    }
                                }
                            } finally {
                                // после отпускания окно графика подстраивается под перелёт
                                dragging = false; readout = null; view = CurveView.settle(view, CurveView.snapped(curve))
                            }
                        }
                    }
            ) {
                val padL = PAD_LEFT_DP.dp.toPx(); val pad = PAD_DP.dp.toPx(); val padB = PAD_BOTTOM_DP.dp.toPx()
                val w = (size.width - padL - pad).coerceAtLeast(1f); val h = (size.height - pad - padB).coerceAtLeast(1f)
                val lo = view.first; val hi = view.second
                fun px(x: Float) = padL + x * w
                fun py(y: Float) = pad + (1f - (y - lo) / (hi - lo)) * h
                val label = TextStyle(fontSize = 10.sp, color = dim)
                // зона перелёта (выше 100 %) и замаха (ниже 0 %) - подкрашена
                if (hi > 1f) drawRect(over.copy(alpha = 0.07f), Offset(px(0f), py(hi)), androidx.compose.ui.geometry.Size(w, py(1f) - py(hi)))
                if (lo < 0f) drawRect(over.copy(alpha = 0.07f), Offset(px(0f), py(0f)), androidx.compose.ui.geometry.Size(w, py(lo) - py(0f)))
                // время: вертикали через 1/8, подписи 0 / 50 / 100 %
                for (i in 0..8) {
                    val x = px(i / 8f); drawLine(grid, Offset(x, py(hi)), Offset(x, py(lo)), 1.dp.toPx())
                }
                for (t in listOf(0f, 0.5f, 1f)) {
                    val tl = measurer.measure(CurveView.percent(t), label)
                    drawText(tl, topLeft = Offset((px(t) - tl.size.width / 2f).coerceIn(0f, size.width - tl.size.width), py(lo) + 3.dp.toPx()))
                }
                // значение: линии сетки с подписями; 0 % и 100 % (значения ключей) - ярче
                for (v in CurveView.gridLines(lo, hi)) {
                    val key = v == 0f || v == 1f
                    val y = py(v)
                    if (key) drawLine(ink.copy(alpha = 0.5f), Offset(px(0f), y), Offset(px(1f), y), 1.5.dp.toPx())
                    else drawLine(grid, Offset(px(0f), y), Offset(px(1f), y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                    val tl = measurer.measure(CurveView.percent(v), if (v > 1f || v < 0f) label.copy(color = over) else label)
                    drawText(tl, topLeft = Offset(padL - tl.size.width - 4.dp.toPx(), y - tl.size.height / 2f))
                }
                drawLine(ink, Offset(px(0f), py(lo)), Offset(px(0f), py(hi)), 1.5.dp.toPx())
                drawLine(ink, Offset(px(1f), py(lo)), Offset(px(1f), py(hi)), 1.dp.toPx())
                val path = Path()
                val steps = 200
                for (i in 0..steps) {
                    val t = i / steps.toFloat()
                    val o = Offset(px(t), py(curve.eval(t).coerceIn(lo, hi)))
                    if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                }
                drawPath(path, line, style = Stroke(3.dp.toPx()))
                // 0.3.7: цикл - тонкая линия: весь отрезок до следующего ключа (форма повторяется), пунктир - стыки циклов
                loop?.let { lp ->
                    val whole = curve.looped(lp)
                    if (lp.showBoundaries(px(1f) - px(0f), 4.dp.toPx())) for (b in lp.boundaries()) drawLine(loopColor.copy(alpha = 0.55f), Offset(px(b), py(hi)), Offset(px(b), py(lo)), 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f)))
                    val lp2 = Path()
                    val n = lp.graphSamples()   // 0.4.8: до ×99 - не меньше 24 точек на цикл
                    var prevK = -1
                    for (i in 0..n) {
                        val t = i / n.toFloat()
                        val k = lp.cycleAt(t).first
                        val o = Offset(px(t), py(whole.eval(t).coerceIn(lo, hi)))
                        // у «Повтора» стык - скачок: линия не тянется через него
                        if (i == 0 || (k != prevK && lp.mode == CurveLoop.Mode.REPEAT)) lp2.moveTo(o.x, o.y) else lp2.lineTo(o.x, o.y)
                        prevK = k
                    }
                    drawPath(lp2, loopColor, style = Stroke(1.6f.dp.toPx()))
                }
                if (curve.proc == null) {
                    val s = sel.coerceIn(0, curve.nodes.size - 1)
                    for ((i, n) in curve.nodes.withIndex()) {
                        val c = Offset(px(n.x), py(n.y))
                        if (i == s) {
                            if (i > 0) {
                                val hiP = Offset(px(n.x + n.inX), py(n.y + n.inY))
                                drawLine(Color(0xFFE53935), c, hiP, 2.dp.toPx())
                                drawCircle(Color.White, 9.dp.toPx(), hiP); drawCircle(Color(0xFFE53935), 6.5f.dp.toPx(), hiP)
                            }
                            if (i < curve.nodes.size - 1) {
                                val ho = Offset(px(n.x + n.outX), py(n.y + n.outY))
                                drawLine(Color(0xFF1E88E5), c, ho, 2.dp.toPx())
                                drawCircle(Color.White, 9.dp.toPx(), ho); drawCircle(Color(0xFF1E88E5), 6.5f.dp.toPx(), ho)
                            }
                            drawCircle(Color(0xFFFFA726), 11.dp.toPx(), c); drawCircle(Color.White, 5.dp.toPx(), c)
                        } else {
                            drawCircle(Color.White, 8.dp.toPx(), c); drawCircle(line, 5.5f.dp.toPx(), c)
                        }
                    }
                } else {
                    // ключи физической кривой: начало и конец
                    for (c in listOf(Offset(px(0f), py(0f)), Offset(px(1f), py(1f)))) { drawCircle(Color.White, 8.dp.toPx(), c); drawCircle(line, 5.5f.dp.toPx(), c) }
                }
                // подпись точки под пальцем: время и значение
                readout?.let { (t, v) ->
                    val tl = measurer.measure("${CurveView.percent(t)} · ${CurveView.percent(v)}", TextStyle(fontSize = 12.sp, color = Color.White))
                    val bx = (px(t) - tl.size.width / 2f).coerceIn(padL, size.width - tl.size.width - 8.dp.toPx())
                    val by = (py(v) - tl.size.height - 22.dp.toPx()).coerceAtLeast(2.dp.toPx())
                    drawRoundRect(Color(0xCC000000), Offset(bx - 6.dp.toPx(), by - 3.dp.toPx()),
                        androidx.compose.ui.geometry.Size(tl.size.width + 12.dp.toPx(), tl.size.height + 6.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()))
                    drawText(tl, topLeft = Offset(bx, by))
                }
            }
        }

        val panel = @Composable {
            // спринт 44: «Кривая ключа» - какой ключ правится (остальные не меняются)
            if (note != null) Text(note, fontSize = 12.sp, color = dim)
            // 0.7.5: свойство, чью кривую правит окно: все (общая кривая ключа) или одно - X, Y, поворот, масштаб, прозрачность
            if (onChannel != null) Row(Modifier.fillMaxWidth().coachTarget("curve:channels").horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = channel == com.vibetoon.domain.anim.Channels.ALL, onClick = { onChannel(com.vibetoon.domain.anim.Channels.ALL) },
                    label = { Text("Все свойства", maxLines = 1, softWrap = false) })
                for ((g, title) in com.vibetoon.domain.anim.Channels.GROUPS) FilterChip(selected = channel == g, onClick = { onChannel(g) },
                    label = { androidx.compose.material3.Text(if (g in ownChannels) L(title) + " · f(x)" else L(title), maxLines = 1, softWrap = false) })
            }
            // перелёт / замах текущей формы
            // 0.3.7: строка всегда на месте и одной высоты (раньше появлялась и исчезала - окно прыгало); меняется только текст
            val up = CurveView.overshoot(curve); val down = CurveView.undershoot(curve)
            Box(Modifier.fillMaxWidth().coachTarget("curve:overshoot")) { Box(Modifier.fillMaxWidth().height(18.dp), contentAlignment = Alignment.CenterStart) {
                androidx.compose.material3.Text(
                    if (up > 0f || down > 0f) buildString {
                        if (up > 0f) append(L("Перелёт: +${CurveView.percent(up)}"))
                        if (up > 0f && down > 0f) append(" · ")
                        if (down > 0f) append(L("Замах: -${CurveView.percent(down)}"))
                    } else L("Без перелёта и замаха"),
                    fontSize = 12.sp, color = if (up > 0f || down > 0f) over else dim, maxLines = 1, softWrap = false,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            } }
            // быстрые формы - всегда на виду
            Row(Modifier.fillMaxWidth().coachTarget("curve:quick").horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((name, make) in QUICK) {
                    val c = remember(name) { make() }
                    Box(
                        Modifier.size(width = 52.dp, height = 44.dp).clip(RoundedCornerShape(10.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .clickable(onClickLabel = L(name)) { choose(make()); tab = if (c.proc != null) CurveTab.PHYSICS else CurveTab.BEZIER },
                        contentAlignment = Alignment.Center
                    ) { CurvePreview(c, line) }
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (t in CurveTab.values()) FilterChip(selected = tab == t, onClick = { tab = t }, modifier = when (t) {
                    CurveTab.BEZIER -> Modifier.coachTarget("curve:tab:bezier")
                    CurveTab.PRESETS -> Modifier.coachTarget("curve:tab:presets")
                    CurveTab.PHYSICS -> Modifier.coachTarget("curve:tab:physics")
                    CurveTab.LOOP -> Modifier.coachTarget("curve:tab:loop")
                }, label = {
                    Text(if (t == CurveTab.LOOP && loop != null) "Цикл ×${loop!!.cycles}" else t.title, maxLines = 1, softWrap = false)
                })
            }
            // 0.7.6: Box отдаёт содержимому свободную высоту (своя высота меряется без нижней границы), граница - на Box;
            // другая ширина колонки (поворот, размер окна) - высота меряется заново
            Box(Modifier.fillMaxWidth().heightIn(min = with(androidx.compose.ui.platform.LocalDensity.current) { tabsMinPx.toDp() })) {
            Column(
                Modifier.fillMaxWidth().onSizeChanged { sz ->
                    tabsMinPx = if (sz.width != tabsWidthPx) { tabsWidthPx = sz.width; sz.height } else CurveEditorLayout.stableMinHeight(tabsMinPx, sz.height)
                },
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
            when (tab) {
                CurveTab.BEZIER -> {
                    if (curve.proc != null) {
                        Text("Это физическая кривая: её форма считается по формуле. Чтобы двигать узлы вручную, превратите её в узлы.", fontSize = 12.sp, color = dim)
                        OutlinedButton(onClick = { choose(curve.baked()) }) { Text("Превратить в узлы") }
                    } else {
                        // точные значения выбранного узла
                        val s = sel.coerceIn(0, curve.nodes.size - 1)
                        val n = curve.nodes[s]
                        Text("Узел ${s + 1}", fontSize = 12.sp)
                        FlowRow(Modifier.coachTarget("curve:nodexy"), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val inner = s > 0 && s < curve.nodes.size - 1
                            // 0.6.1: ввод числа - одна точка отмены на серию нажатий (как ползунки), шарик и график - сразу
                            NumField("X", n.x, inner) { v ->
                                val lo = curve.nodes[s - 1].x + 0.01f; val hi = curve.nodes[s + 1].x - 0.01f
                                slide("x$s", curve.withNode(s, n.copy(x = v.coerceIn(lo, hi))))
                            }
                            NumField("Y", n.y, inner) { v -> slide("y$s", curve.withNode(s, n.copy(y = v.coerceIn(CurveView.EDIT_MIN, CurveView.EDIT_MAX)))) }
                        }
                        // 0.7.5: форма узла и связь усиков
                        FlowRow(Modifier.coachTarget("curve:node:link"), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(selected = linkHandles, onClick = { linkHandles = !linkHandles }, label = { Text("Связанные усики", maxLines = 1, softWrap = false) })
                            if (s > 0 && s < curve.nodes.size - 1) OutlinedButton(onClick = { push(CurveHit.smooth(curve, s), true) }) { Text("Сгладить", maxLines = 1, softWrap = false) }
                            OutlinedButton(onClick = { push(CurveHit.corner(curve, s), true) }) { Text("Острый угол", maxLines = 1, softWrap = false) }
                            OutlinedButton(onClick = { push(CurveHit.flat(curve, s), true) }) { Text("Ровно", maxLines = 1, softWrap = false) }
                        }
                        Text("Узлов: ${curve.nodes.size}", fontSize = 12.sp, color = dim)
                        Text(
                            "Палец берёт ближайшую точку и до отпускания двигает только её. Двойной тап по линии — новый узел, долгое нажатие на узел без движения — удалить. Тяните узел и красный (In) / синий (Out) усики: так делают S-образные кривые, пружины и затухание. Время → вправо, значение ↑ вверх.",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                    }
                }
                CurveTab.PRESETS -> {
                    for ((group, items) in Curve.PRESET_GROUPS) {
                        Text(group, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            for ((name, make) in items) PresetCard(name, remember(name) { make() }, line) { val c = make(); choose(c, exact = c.loop != null); if (c.proc != null) tab = CurveTab.PHYSICS }
                        }
                    }
                    // спринт 49: свои кривые - выбрать заново или удалить
                    Text("Мои кривые", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                    if (userCurves.isEmpty()) Text("Здесь появятся кривые, сохранённые через «Сохранить…» в меню окна", fontSize = 11.sp, color = dim)
                    for (u in userCurves) {
                        val c = u.curve
                        if (c != null) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { choose(c, exact = true); tab = if (c.proc != null) CurveTab.PHYSICS else CurveTab.BEZIER }.padding(vertical = 2.dp)) {
                            CurvePreview(c, line)
                            Spacer(Modifier.width(8.dp))
                            // имя пользователя показывается как есть (без перевода)
                            androidx.compose.material3.Text(u.name, maxLines = 1, modifier = Modifier.weight(1f))
                            if (onDeleteUser != null) IconButton(onClick = { deleteName = u.name }, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Default.Delete, L("Удалить"), Modifier.size(18.dp))
                            }
                        }
                    }
                }
                CurveTab.PHYSICS -> {
                    Text("Колебания между двумя ключами считаются формулой - ключи дублировать не нужно.", fontSize = 12.sp, color = dim)
                    val p = curve.proc
                    FlowRow(Modifier.coachTarget("curve:physics"), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (k in CurveProc.Kind.values()) FilterChip(
                            selected = p?.kind == k,
                            onClick = { if (p?.kind != k) choose(Curve(CurveProc.defaults(k))) },
                            label = { Text(CurveProc.TITLES.getValue(k), maxLines = 1, softWrap = false) }
                        )
                    }
                    if (p == null) Text("Выберите вид: кривая ключа заменится физической, параметры настраиваются ниже.", fontSize = 12.sp, color = dim)
                    else {
                        val bounce = p.kind == CurveProc.Kind.BOUNCE
                        ParamSlider(
                            if (bounce) "Высота отскока" else "Амплитуда",
                            if (bounce || p.kind == CurveProc.Kind.OSCILLATE) CurveView.percent(p.amplitude) else "×" + "%.2f".format(p.amplitude),
                            p.amplitude, CurveProc.ampRange(p.kind)
                        ) { v -> slide("amp", Curve(p.copy(amplitude = v).clamped())) }
                        ParamSlider(
                            if (bounce) "Число отскоков" else "Частота (колебаний)",
                            if (bounce) "${p.frequency.toInt()}" else "%.1f".format(p.frequency),
                            p.frequency, CurveProc.freqRange(p.kind)
                        ) { v -> slide("freq", Curve(p.copy(frequency = if (bounce) kotlin.math.round(v) else v).clamped())) }
                        ParamSlider("Затухание", CurveView.percent(p.damping), p.damping, 0f..1f) { v -> slide("damp", Curve(p.copy(damping = v).clamped())) }
                        TextButton(onClick = { choose(Curve(CurveProc.defaults(p.kind))) }) { Text("Сбросить параметры") }
                    }
                }
                CurveTab.LOOP -> {
                    Text("Форма кривой повторяется на отрезке до следующего ключа - дублировать ключи не нужно. Узлы, пресеты и физика правят один цикл.", fontSize = 12.sp, color = dim)
                    val lp = loop
                    FlowRow(Modifier.coachTarget("curve:loop:modes"), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(selected = lp == null, onClick = { if (lp != null) setLoop(null, true) }, label = { Text("Без цикла", maxLines = 1, softWrap = false) })
                        for (m in CurveLoop.Mode.values()) FilterChip(
                            selected = lp?.mode == m,
                            onClick = { if (lp?.mode != m) setLoop(CurveLoop(m, lp?.cycles ?: 3), true) },
                            label = { Text(CurveLoop.TITLES.getValue(m), maxLines = 1, softWrap = false) }
                        )
                    }
                    if (lp != null) {
                        Box(Modifier.fillMaxWidth().coachTarget("curve:loop:cycles")) { com.vibetoon.ui.shell.StudioSlider("Циклов", lp.cycles.toFloat(), CurveLoop.MIN_CYCLES.toFloat()..CurveLoop.MAX_CYCLES.toFloat(), "×${lp.cycles}", 1f) { v ->
                            val n = kotlin.math.round(v).toInt().coerceIn(CurveLoop.MIN_CYCLES, CurveLoop.MAX_CYCLES)
                            if (n != loop?.cycles) {
                                val now = System.currentTimeMillis()
                                val first = slideKey != "loop" || now - slideAt > 700L
                                slideKey = "loop"; slideAt = now
                                setLoop(lp.copy(cycles = n), first)
                            }
                        } }
                        Text(when (lp.mode) {
                            CurveLoop.Mode.REPEAT -> "Повтор: каждый цикл заново от значения этого ключа до следующего - на стыках скачок назад (пила)."
                            CurveLoop.Mode.PING_PONG -> "Туда-обратно: чётные циклы идут обратно по той же кривой - без скачков на стыках."
                            CurveLoop.Mode.OFFSET -> "Со смещением: каждый цикл продолжает с места, где закончился предыдущий, - значение идёт к следующему ключу ступенями."
                        }, fontSize = 12.sp, color = dim)
                        // 0.7.5: сдвиг фазы (начало цикла), баланс (асимметрия подъёма и спада), обратный ход, отражение формы
                        fun slideLoop(key: String, l: CurveLoop) {
                            val now = System.currentTimeMillis()
                            val first = slideKey != key || now - slideAt > 700L
                            slideKey = key; slideAt = now
                            setLoop(l.clamped(), first)
                        }
                        Box(Modifier.fillMaxWidth().coachTarget("curve:loop:phase")) { com.vibetoon.ui.shell.StudioSlider("Сдвиг фазы", lp.phase, 0f..0.99f, CurveView.percent(lp.phase), 0.01f) { v -> slideLoop("phase", lp.copy(phase = v)) } }
                        Box(Modifier.fillMaxWidth().coachTarget("curve:loop:skew")) { com.vibetoon.ui.shell.StudioSlider("Баланс", lp.skew, CurveLoop.MIN_SKEW..CurveLoop.MAX_SKEW, CurveView.percent(lp.skew), 0.01f) { v -> slideLoop("skew", lp.copy(skew = v)) } }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(selected = lp.skew == 0.5f, onClick = { setLoop(lp.copy(skew = 0.5f), true) }, label = { Text("Симметрично", maxLines = 1, softWrap = false) })
                            FilterChip(selected = lp.reverse, onClick = { setLoop(lp.copy(reverse = !lp.reverse), true) }, label = { Text("Обратный ход", maxLines = 1, softWrap = false) })
                            FilterChip(selected = lp.invert, onClick = { setLoop(lp.copy(invert = !lp.invert), true) }, label = { Text("Отразить форму", maxLines = 1, softWrap = false) })
                            if (!lp.isClassic) TextButton(onClick = { setLoop(CurveLoop(lp.mode, lp.cycles), true) }) { Text("Сбросить настройки цикла") }
                        }
                        Text("Баланс 50 % - симметричная волна; меньше - быстрый подъём и медленный спад, больше - наоборот. Сдвиг фазы - с какого места цикла начинается движение.", fontSize = 11.sp, color = dim)
                        if (lp.jumpsAtStart()) Text("Со сдвигом фазы или обратным ходом движение начинается не со значения ключа: на ключе будет скачок.", fontSize = 12.sp, color = over)
                        if (lp.jumpsAtEnd()) Text(if (lp.isClassic) "Чётное число циклов «Туда-обратно» возвращает движение к началу: на следующем ключе значение перескочит. Выберите нечётное число, чтобы прийти к следующему ключу плавно."
                            else "Цикл заканчивается не на значении следующего ключа: на нём значение перескочит.", fontSize = 12.sp, color = over)
                        Text("Голубая линия на графике - весь отрезок с циклами, пунктир - стыки циклов.", fontSize = 11.sp, color = dim)
                    }
                }
            }
            }
            }
        }

        // 0.6.0: живой предпросмотр - шарик бежит по дорожке рядом с графиком (CurvePreviewBall). Время анимации читается
        // только при рисовании дорожки: перерисовывается одна дорожка, график и панель не пересобираются.
        val ballClock = rememberInfiniteTransition(label = "curveBall").animateFloat(
            0f, (CurvePreviewBall.PERIOD_MS + CurvePreviewBall.HOLD_MS).toFloat(),
            infiniteRepeatable(tween(CurvePreviewBall.PERIOD_MS + CurvePreviewBall.HOLD_MS, easing = LinearEasing), RepeatMode.Restart), label = "curveBallT"
        )
        // 0.6.1: форма для шарика - та же, что уходит в ключи (с циклом), без кэша по ключам remember: каждая правка узла,
        // усика, X / Y, добавление и удаление узла сразу дают новую кривую дорожке (CurvePreviewBall.shown)
        val ballCurve = CurvePreviewBall.shown(curve, loop)
        val ball = @Composable { m: Modifier, axis: CurvePreviewBall.Axis ->
            CurveBallTrack(m, axis, ballCurve, view.first, view.second, ballClock, line, ink, over)
        }

        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val plan = CurveEditorLayout.plan(maxWidth.value, maxHeight.value)
            val split = CurvePreviewBall.split(plan)
            if (plan.mode == CurveEditorLayout.Mode.SIDE) Row(horizontalArrangement = Arrangement.spacedBy(CurveEditorLayout.GAP_DP.dp)) {
                // широкое окно: дорожка под графиком, шарик едет слева направо
                Column(verticalArrangement = Arrangement.spacedBy(CurvePreviewBall.TRACK_GAP_DP.dp)) {
                    graph(Modifier.size(split.graphWidthDp.dp, split.graphHeightDp.dp))
                    if (split.trackHeightDp > 0f) ball(Modifier.size(split.trackWidthDp.dp, split.trackHeightDp.dp), split.axis)
                }
                // 0.3.7: высота колонки параметров постоянная (= высота графика) - смена вкладки, строка «Перелёт» и
                // подсказки цикла не меняют размер окна (окно по центру экрана больше не прыгает)
                Column(
                    Modifier.width(plan.panelWidthDp.dp).height(plan.graphHeightDp.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) { panel() }
            } else Column(verticalArrangement = Arrangement.spacedBy(CurveEditorLayout.GAP_DP.dp)) {
                // портрет: график чуть левее, вертикальная дорожка справа - шарик едет снизу вверх на высоте точки кривой
                Row(horizontalArrangement = Arrangement.spacedBy(CurvePreviewBall.TRACK_GAP_DP.dp)) {
                    graph(Modifier.width(split.graphWidthDp.dp).height(plan.graphHeightDp.dp))
                    if (split.trackWidthDp > 0f) ball(Modifier.size(split.trackWidthDp.dp, split.trackHeightDp.dp), split.axis)
                }
                Column(
                    Modifier.fillMaxWidth().height(plan.panelHeightDp.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) { panel() }
            }
        }
    }
    if (saveOpen && onSaveUser != null) SaveCurveDialog(userCurves, onDismiss = { saveOpen = false }) { name -> saveOpen = false; onSaveUser(name, curve.looped(loop)) }
    deleteName?.let { name ->
        AlertDialog(
            onDismissRequest = { deleteName = null },
            confirmButton = { TextButton(onClick = { deleteName = null; onDeleteUser?.invoke(name) }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { deleteName = null }) { Text("Отмена") } },
            title = { Text("Удалить кривую «$name»?") },
            text = { Text("Кривая пропадёт из «Моих кривых». Ключи, которым она уже назначена, не изменятся.") }
        )
    }
}

/**
 * 0.6.0: дорожка предпросмотра кривой: шарик в положении «значение кривой в текущей доле времени» (CurvePreviewBall).
 * Окно значений [lo]..[hi] - то же, что у графика (у вертикальной дорожки и отступы те же: шарик на высоте точки кривой).
 * Отметки - значения ключей 0 % и 100 %, зона перелёта / замаха подкрашена. [clock] читается только при рисовании.
 */
@Composable
private fun CurveBallTrack(
    m: Modifier, axis: CurvePreviewBall.Axis, curve: Curve, lo: Float, hi: Float, clock: androidx.compose.runtime.State<Float>,
    color: Color, ink: Color, over: Color
) {
    val describe = L("Предпросмотр кривой: шарик движется по ней")
    // 0.6.1: кривая и окно значений читаются при рисовании через состояния: правка кривой перерисовывает дорожку сразу,
    // даже если Compose оставил прежнюю лямбду рисования (график и шарик не расходятся ни на кадр)
    val curveNow = androidx.compose.runtime.rememberUpdatedState(curve)
    val loNow = androidx.compose.runtime.rememberUpdatedState(lo)
    val hiNow = androidx.compose.runtime.rememberUpdatedState(hi)
    Canvas(m.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
        .semantics { contentDescription = describe }) {
        val lo = loNow.value; val hi = hiNow.value
        val pos = CurvePreviewBall.at(curveNow.value, clock.value.toLong(), lo, hi)
        val p0 = CurvePreviewBall.position(0f, lo, hi); val p1 = CurvePreviewBall.position(1f, lo, hi)
        val r = 8.dp.toPx()
        val rail = ink.copy(alpha = 0.35f)
        if (axis == CurvePreviewBall.Axis.HORIZONTAL) {
            val a = PAD_LEFT_DP.dp.toPx(); val b = (size.width - PAD_DP.dp.toPx()).coerceAtLeast(a + 1f)
            val cy = size.height / 2f
            fun x(p: Float) = a + p * (b - a)
            if (p0 > 0f) drawLine(over.copy(alpha = 0.5f), Offset(a, cy), Offset(x(p0), cy), 3.dp.toPx())
            if (p1 < 1f) drawLine(over.copy(alpha = 0.5f), Offset(x(p1), cy), Offset(b, cy), 3.dp.toPx())
            drawLine(rail, Offset(x(p0), cy), Offset(x(p1), cy), 3.dp.toPx())
            for (p in floatArrayOf(p0, p1)) drawLine(ink.copy(alpha = 0.6f), Offset(x(p), cy - 7.dp.toPx()), Offset(x(p), cy + 7.dp.toPx()), 1.5.dp.toPx())
            val c = Offset(x(pos), cy)
            drawCircle(Color.White, r + 2.dp.toPx(), c); drawCircle(color, r, c)
        } else {
            val top = PAD_DP.dp.toPx(); val bottom = (size.height - PAD_BOTTOM_DP.dp.toPx()).coerceAtLeast(top + 1f)
            val cx = size.width / 2f
            fun y(p: Float) = bottom - p * (bottom - top)
            if (p0 > 0f) drawLine(over.copy(alpha = 0.5f), Offset(cx, bottom), Offset(cx, y(p0)), 3.dp.toPx())
            if (p1 < 1f) drawLine(over.copy(alpha = 0.5f), Offset(cx, y(p1)), Offset(cx, top), 3.dp.toPx())
            drawLine(rail, Offset(cx, y(p0)), Offset(cx, y(p1)), 3.dp.toPx())
            for (p in floatArrayOf(p0, p1)) drawLine(ink.copy(alpha = 0.6f), Offset(cx - 7.dp.toPx(), y(p)), Offset(cx + 7.dp.toPx(), y(p)), 1.5.dp.toPx())
            val c = Offset(cx, y(pos))
            drawCircle(Color.White, r + 2.dp.toPx(), c); drawCircle(color, r, c)
        }
    }
}

/** Карточка пресета: миниатюра формы и подпись (касание - применить). */
@Composable
private fun PresetCard(name: String, c: Curve, color: Color, onClick: () -> Unit) {
    Column(
        Modifier.width(84.dp).clip(RoundedCornerShape(10.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CurvePreview(c, color, Modifier.size(width = 64.dp, height = 36.dp))
        Text(name, fontSize = 10.sp, maxLines = 2, lineHeight = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** Параметр физической кривой: подпись, значение и ползунок. */
@Composable
private fun ParamSlider(label: String, value: String, v: Float, range: ClosedFloatingPointRange<Float>, onValue: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 12.sp, modifier = Modifier.weight(1f))
            androidx.compose.material3.Text(value, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
        }
        com.vibetoon.ui.inspector.SafeSlider(v, onValue, range, description = L(label))
    }
}

/** Спринт 49: имя своей кривой; такое же имя перезаписывает прежнюю кривую (с предупреждением). */
@Composable
private fun SaveCurveDialog(list: List<UserCurves.Saved>, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val base = com.vibetoon.ui.i18n.L(UserCurves.DEFAULT_NAME)
    var name by remember { mutableStateOf(UserCurves.uniqueName(list, base)) }
    val clean = UserCurves.sanitize(name)
    val overwrite = clean != null && UserCurves.exists(list, clean)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { clean?.let(onSave) }, enabled = clean != null) { Text(if (overwrite) "Перезаписать" else "Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        title = { Text("Сохранить кривую") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(UserCurves.NAME_MAX) }, singleLine = true,
                    label = { Text("Название", fontSize = 11.sp) }
                )
                Text(
                    if (overwrite) "Кривая с таким названием уже есть - она будет перезаписана" else "Кривая появится в «Пресетах» → «Мои кривые» во всех проектах",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        }
    )
}

/** Маленький график кривой (пресеты, быстрые формы, «Мои кривые»): масштаб по самой кривой, перелёт не обрезается. */
@Composable
private fun CurvePreview(c: Curve, color: Color, modifier: Modifier = Modifier.size(width = 34.dp, height = 22.dp)) {
    val range = remember(c) { CurveView.range(c) }
    Canvas(modifier) {
        val (lo, hi) = range
        val path = Path()
        for (i in 0..48) {
            val t = i / 48f
            val x = t * size.width
            val y = size.height * (1f - (c.eval(t) - lo) / (hi - lo))
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawLine(color.copy(alpha = 0.25f), Offset(0f, size.height * (1f - (0f - lo) / (hi - lo))), Offset(size.width, size.height * (1f - (0f - lo) / (hi - lo))), 1f)
        drawLine(color.copy(alpha = 0.25f), Offset(0f, size.height * (1f - (1f - lo) / (hi - lo))), Offset(size.width, size.height * (1f - (1f - lo) / (hi - lo))), 1f)
        drawPath(path, color, style = Stroke(2.dp.toPx()))
    }
}

@Composable
private fun NumField(label: String, value: Float, enabled: Boolean, onValue: (Float) -> Unit) {
    // 0.6.1: набираемый текст не сбрасывается на каждом нажатии (раньше «0.» превращалось в «0.000» и курсор прыгал);
    // значение, изменённое снаружи (перетаскивание узла, пресет), подставляется, если оно не то, что набрано
    var text by remember { mutableStateOf("%.3f".format(value)) }
    androidx.compose.runtime.LaunchedEffect(value) {
        if (!com.vibetoon.domain.ui.CurvePreviewBall.sameNumber(text, value)) text = "%.3f".format(value)
    }
    OutlinedTextField(
        value = text, onValueChange = { t -> text = t; t.replace(',', '.').toFloatOrNull()?.let(onValue) },
        label = { Text(label, fontSize = 11.sp) }, enabled = enabled, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.width(110.dp),
        textStyle = TextStyle(fontSize = 13.sp)
    )
}
