package com.vibetoon.ui.shell

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import com.vibetoon.ui.i18n.L
import com.vibetoon.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibetoon.domain.tutorial.CoachWindow
import kotlin.math.roundToInt

/** Шаг подсказки: заголовок, текст и id кнопки редактора, которую нужно подсветить (null - только текст). */
/** Учебный проект: после создания в нём автоматически появляются три фигуры на отдельных слоях. */
object Lesson { @Volatile var pending = false }

/**
 * [target] - главная цель (по ней ставится окно и открывается меню «Действия»); [targets] - все кнопки шага, их
 * подсвечивают одновременно (0.3.0); [hints] - подпись и место каждой цели для подсказки о скрытой кнопке.
 */
class CoachStep(
    val title: String, val text: String, val target: String?,
    val targets: List<String> = listOfNotNull(target),
    val hints: Map<String, Pair<String, String>> = emptyMap()
)

/** Подсказки поверх редактора (coachmarks): пульсирующая обводка кнопки и карточка с текстом внизу. */
object Coach {
    class Session(val title: String, val color: Color, val steps: List<CoachStep>)

    /** Активная сессия; null - подсказок нет. Читается из composable, поэтому это состояние Compose. */
    var session by mutableStateOf<Session?>(null)
        private set
    var index by mutableStateOf(0)
        private set

    /** Границы зарегистрированных кнопок в координатах окна. */
    val bounds = mutableStateMapOf<String, Rect>()
    /**
     * 0.3.6: геометрия цели во время урока - полный прямоугольник (без обрезки) и видимая часть ближайшего обрезающего
     * контейнера (прокручиваемая строка/столбец, панель); по ним CoachScroll понимает, куда листать.
     */
    val geometry = mutableStateMapOf<String, Pair<Rect, Rect?>>()
    /** Popup имеет собственное окно; подсветку для него рисуем внутри самого Popup. */
    var popupTargetVisible by mutableStateOf(false)
    /** 0.3.2: показанные сейчас цели внутри Popup меню кистей (CoachMenuTargets.POPUP). */
    val popupShown = mutableStateMapOf<String, Boolean>()

    /** Спринт 59: окно подсказки, сдвинутое пользователем (px окна редактора); null - авторазмещение сверху или снизу. */
    var customPos by mutableStateOf<CoachWindow.Pos?>(null)
        private set
    /** Спринт 59: окно свёрнуто в полоску «Шаг N из M» - видно интерфейс, урок не сбрасывается. */
    var compact by mutableStateOf(false)
        private set

    fun start(s: Session) { session = s; index = 0; customPos = null; compact = false }
    fun stop() { session = null; index = 0; popupTargetVisible = false; customPos = null; compact = false }
    fun toggleCompact() { compact = !compact }
    fun moveTo(p: CoachWindow.Pos) { customPos = p }
    fun next() { val s = session ?: return; if (index < s.steps.lastIndex) index++ else stop() }
    fun prev() { if (index > 0) index-- }
}

/**
 * Помечает элемент как цель подсказки: его границы сохраняются, пока он на экране. 0.3.2: цель внутри Popup меню кистей
 * (CoachMenuTargets.POPUP) подсвечивается рамкой в самом элементе - окно Popup лежит выше слоя подсказок редактора.
 */
fun Modifier.coachTarget(id: String): Modifier = composed {
    val popup = com.vibetoon.domain.tutorial.CoachMenuTargets.inPopup(id)
    DisposableEffect(id) { onDispose { Coach.bounds.remove(id); Coach.popupShown.remove(id); Coach.geometry.remove(id) } }
    val base = onGloballyPositioned { Coach.bounds[id] = it.boundsInWindow() }
        // 0.3.6: геометрия пишется всегда (урок может начаться, когда строка уже прокручена и больше не двигается);
        // одинаковую не пишем, а без урока её никто не читает - лишних перерисовок нет
        .onGloballyPositioned { coachGeometryOf(it).let { g -> if (Coach.geometry[id] != g) Coach.geometry[id] = g } }
        .then(if (popup) Modifier.onGloballyPositioned { if (Coach.popupShown[id] != true) Coach.popupShown[id] = true } else Modifier)
    val lit = popup && Coach.session?.steps?.getOrNull(Coach.index)?.targets?.contains(id) == true
    if (!lit) base else {
        val pulse = rememberInfiniteTransition(label = "coach-popup")
        val a by pulse.animateFloat(0.45f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "coach-popup-a")
        val color = Coach.session?.color ?: Color(0xFF26A69A)
        base.then(Modifier.drawWithContent {
            drawContent()
            drawRoundRect(color.copy(alpha = a), cornerRadius = CornerRadius(12f), style = Stroke(width = 5f))
        })
    }
}

/**
 * 0.3.6: полный прямоугольник цели в окне и видимая часть ближайшего предка, который её обрезает (первый предок, чьи
 * видимые границы не вмещают цель целиком, - окно прокручиваемой строки/столбца или панели).
 */
private fun coachGeometryOf(c: androidx.compose.ui.layout.LayoutCoordinates): Pair<Rect, Rect?> {
    val p = c.positionInWindow()
    val full = Rect(p, Size(c.size.width.toFloat(), c.size.height.toFloat()))
    var up = c.parentLayoutCoordinates
    var depth = 0
    while (up != null && up.isAttached && depth++ < 40) {
        val b = up.boundsInWindow()
        val holds = b.left <= full.left + 0.5f && b.top <= full.top + 0.5f && b.right >= full.right - 0.5f && b.bottom >= full.bottom - 0.5f
        if (!holds) return full to b
        up = up.parentLayoutCoordinates
    }
    return full to null
}

/** Спринт 59: последние размеры окна подсказки и области (px) - для перетаскивания между перерисовками; не состояние. */
private class CoachGeo {
    var pos = CoachWindow.Pos(0f, 0f)
    var w = 0f
    var h = 0f
    var areaW = 0f
    var areaH = 0f
}

/** Шапка окна подсказки: перетаскивание в пределах области редактора (как окно референса). */
private fun Modifier.coachDrag(geo: CoachGeo): Modifier = pointerInput(Unit) {
    detectDragGestures { change, drag ->
        change.consume()
        val cur = Coach.customPos ?: geo.pos
        Coach.moveTo(CoachWindow.moveBy(cur, drag.x, drag.y, geo.w, geo.h, geo.areaW, geo.areaH))
    }
}

/**
 * 0.4.2: перетаскивание карточки в верхнем окне урока: окно само едет за пальцем, поэтому локальные координаты касания
 * сдвигаются вместе с ним - сдвиг считается по экранным координатам (MotionEvent.rawX/rawY).
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private fun Modifier.coachDragRaw(geo: CoachGeo): Modifier = composed {
    val last = remember { FloatArray(3) }   // x, y, 1 - палец на ручке
    pointerInteropFilter { e ->
        when (e.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> { last[0] = e.rawX; last[1] = e.rawY; last[2] = 1f; true }
            android.view.MotionEvent.ACTION_MOVE -> {
                if (last[2] == 0f) false else {
                    val cur = Coach.customPos ?: geo.pos
                    Coach.moveTo(CoachWindow.moveBy(cur, e.rawX - last[0], e.rawY - last[1], geo.w, geo.h, geo.areaW, geo.areaH))
                    last[0] = e.rawX; last[1] = e.rawY
                    true
                }
            }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> { last[2] = 0f; true }
            else -> false
        }
    }
}

/**
 * [dialog] = true - слой подсказок внутри окна конструктора кистей (0.3.2) или окна графика (0.3.8): у диалога своё окно, поэтому здесь
 * подсвечиваются только его цели («studio:…»), а слой редактора их не рисует (у них координаты другого окна).
 */
@Composable
fun CoachOverlay(dialog: Boolean = false) {
    val s = Coach.session ?: return
    val step = s.steps.getOrNull(Coach.index) ?: return
    var origin by remember { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(Size.Zero) }
    val pulse = rememberInfiniteTransition(label = "coach")
    val k by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "k")
    // Координаты отдельного Popup нельзя смешивать с координатами окна редактора.
    // 0.3.0: подсвечиваются все кнопки шага; окно подсказки ставится по первой видимой
    fun onScreen(id: String): Boolean {
        // 0.3.8: цели окна графика («curve:…») - только в слое этого окна (у диалога своё окно и свои координаты)
        if (com.vibetoon.domain.tutorial.CurveCoach.inDialog(id)) return dialog && Coach.bounds[id]?.let { CoachGeometry.visible(it, origin, viewport) } != null
        if (com.vibetoon.domain.ui.StudioLayout.inStudio(id) != dialog) return false
        if (com.vibetoon.domain.tutorial.CoachMenuTargets.inPopup(id)) return Coach.popupShown[id] == true
        return Coach.bounds[id]?.let { CoachGeometry.visible(it, origin, viewport) } != null
    }
    val status = com.vibetoon.domain.tutorial.CoachTargets.status(step.targets, ::onScreen, Coach.popupTargetVisible)
    val rects = status.shown.filterNot { com.vibetoon.domain.tutorial.CoachMenuTargets.inActionsMenu(it) }
        .filterNot { com.vibetoon.domain.tutorial.CoachMenuTargets.inPopup(it) }   // 0.3.2: рамка - в самом Popup
        .mapNotNull { id -> Coach.bounds[id]?.let { CoachGeometry.visible(it, origin, viewport) } }
    val rect = rects.firstOrNull()
    // 0.3.6: для каждой скрытой цели - где она (за краем прокручиваемой панели и в какой стороне, панель скрыта,
    // кнопки нет в этом режиме) и конкретная подсказка: куда вести пальцем или как туда попасть
    val vpBox = com.vibetoon.domain.tutorial.CoachScroll.Box(origin.x, origin.y, origin.x + viewport.width, origin.y + viewport.height)
    fun boxOf(r: Rect) = com.vibetoon.domain.tutorial.CoachScroll.Box(r.left, r.top, r.right, r.bottom)
    val places = status.hidden.filterNot { com.vibetoon.domain.tutorial.CoachMenuTargets.inActionsMenu(it) || com.vibetoon.domain.tutorial.CoachMenuTargets.inPopup(it) }
        .associateWith { id ->
            val g = Coach.geometry[id]
            com.vibetoon.domain.tutorial.CoachScroll.classify(g?.first?.let(::boxOf), g?.second?.let(::boxOf), vpBox)
        }
    val arrowsOn = com.vibetoon.ui.theme.LocalAppSettings.current?.coachArrows != false
    val arrows = if (!arrowsOn) emptyList() else places.mapNotNull { (id, pl) ->
        val g = Coach.geometry[id] ?: return@mapNotNull null
        com.vibetoon.domain.tutorial.CoachScroll.arrow(pl, boxOf(g.first), g.second?.let(::boxOf), vpBox, 0f)
    }
    // автопроверка шага: ни одной цели не на экране - в окне подсказка, где их искать
    val targetHidden = status.allHidden
    // часть кнопок видна, часть - в другом режиме или подменю: подсказка с местом каждой скрытой
    val hiddenHints = status.hidden.mapNotNull { id -> step.hints[id]?.let { h -> CoachHint(h.first, h.second, places[id]) } }
    val geo = remember { CoachGeo() }
    var cardH by remember { mutableStateOf(0) }
    // 0.4.2: пульсирующая стрелка к «⋮/⋯» - кнопка шага на узком экране спрятана в меню «Ещё»: по местам скрытых целей
    // (CoachLayer.moreFor) и цели, зарегистрированные на самой «⋯» чистого холста (отмена, линейка в переполнении)
    val moreIds = if (dialog) emptyList() else buildList {
        addAll(com.vibetoon.domain.tutorial.CoachLayer.moreTargets(status.hidden.mapNotNull { step.hints[it]?.second }))
        val cleanMore = Coach.bounds[com.vibetoon.domain.tutorial.CoachLayer.MORE_CLEAN]
        if (cleanMore != null && step.targets.any { it != com.vibetoon.domain.tutorial.CoachLayer.MORE_CLEAN && Coach.bounds[it] == cleanMore })
            add(com.vibetoon.domain.tutorial.CoachLayer.MORE_CLEAN)
    }.distinct()
    val moreRects = moreIds.mapNotNull { id -> Coach.bounds[id]?.let { CoachGeometry.visible(it, origin, viewport) } }
    // рисунок подсветки: рамки целей, стрелки к краю панели и стрелки к «⋮/⋯»; [shift] - сдвиг окна слоя от окна редактора
    val drawLayer: androidx.compose.ui.graphics.drawscope.DrawScope.(Offset) -> Unit = { shift ->
        val grow = 4f + 10f * k
        for (r in rects) {
            val tl = r.topLeft - shift - Offset(grow, grow)
            val sz = Size(r.width + grow * 2, r.height + grow * 2)
            drawRoundRect(s.color.copy(alpha = 0.25f + 0.2f * k), tl, sz, CornerRadius(18f), style = Stroke(width = 14f))
            drawRoundRect(s.color, tl, sz, CornerRadius(18f), style = Stroke(width = 5f))
        }
        // 0.3.6: стрелка у края панели в сторону кнопки за краем (размер в dp - учитывает масштаб интерфейса)
        val arm = 12.dp.toPx(); val inset = 14.dp.toPx() + 4.dp.toPx() * k
        for ((ax, ay, deg) in arrows) {
            val rad = Math.toRadians(deg.toDouble())
            val dx = Math.cos(rad).toFloat(); val dy = Math.sin(rad).toFloat()
            val tip = Offset(ax - origin.x - dx * (inset - arm), ay - origin.y - dy * (inset - arm))
            val back = Offset(tip.x - dx * arm, tip.y - dy * arm)
            val side = Offset(-dy * arm * 0.8f, dx * arm * 0.8f)
            for ((w, a) in listOf(9.dp.toPx() to 0.35f, 4.dp.toPx() to 1f)) {
                drawLine(s.color.copy(alpha = a), back + side, tip, strokeWidth = w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(s.color.copy(alpha = a), back - side, tip, strokeWidth = w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
        // 0.4.2: «⋮/⋯» - кольцо вокруг кнопки и крупная стрелка, которая «клюёт» в неё
        for (r in moreRects) {
            val rr = Rect(r.left - shift.x, r.top - shift.y, r.right - shift.x, r.bottom - shift.y)
            val ring = 6f + 8f * k
            drawRoundRect(s.color.copy(alpha = 0.3f + 0.3f * k), Offset(rr.left - ring, rr.top - ring), Size(rr.width + ring * 2, rr.height + ring * 2), CornerRadius(rr.height), style = Stroke(width = 6.dp.toPx()))
            val a = com.vibetoon.domain.tutorial.CoachLayer.arrowTo(rr.left, rr.top, rr.right, rr.bottom, size.width, size.height, 44.dp.toPx(), 10.dp.toPx(), k)
            val tip = Offset(a[0], a[1]); val tail = Offset(a[2], a[3])
            val len = (tail - tip).getDistance().coerceAtLeast(1f)
            val ux = (tail.x - tip.x) / len; val uy = (tail.y - tip.y) / len
            val head = 14.dp.toPx()
            val side = Offset(-uy * head * 0.7f, ux * head * 0.7f)
            val base = Offset(tip.x + ux * head, tip.y + uy * head)
            for ((w, al) in listOf(10.dp.toPx() to 0.35f, 5.dp.toPx() to 1f)) {
                drawLine(s.color.copy(alpha = al), tail, tip, strokeWidth = w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(s.color.copy(alpha = al), base + side, tip, strokeWidth = w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(s.color.copy(alpha = al), base - side, tip, strokeWidth = w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
    }
    val hasDrawing = rects.isNotEmpty() || arrows.isNotEmpty() || moreRects.isNotEmpty()
    // спринт 53: подсвеченная кнопка внизу (таймлайн, строка рисунков) - карточка уходит наверх, чтобы не закрывать её
    val cardOnTop = rect != null && com.vibetoon.domain.tutorial.CoachPlacement.cardOnTop(rect.center.y, viewport.height)
    val compact = Coach.compact
    if (!dialog) {
        // 0.4.2: окно редактора - только «якорь» (позиция и размер области); подсветка и карточка - в верхних окнах
        // CoachTopLayer, выше всех меню, всплывающих панелей и меню кистей
        Box(Modifier.fillMaxSize().onGloballyPositioned {
            origin = it.positionInWindow()
            viewport = Size(it.size.width.toFloat(), it.size.height.toFloat())
        })
        if (viewport.width <= 0f || viewport.height <= 0f) return
        val density = androidx.compose.ui.platform.LocalDensity.current
        val ox = origin.x.roundToInt(); val oy = origin.y.roundToInt()
        if (hasDrawing) CoachTopLayer(ox, oy, viewport.width.roundToInt(), viewport.height.roundToInt(), touchable = false) {
            Canvas(Modifier.fillMaxSize()) { drawLayer(origin) }
        }
        val margin = with(density) { CoachWindow.MARGIN_DP.dp.toPx() }
        val w = CoachWindow.width(viewport.width, with(density) { (if (compact) CoachWindow.COMPACT_W_DP else CoachWindow.MAX_W_DP).dp.toPx() }, margin).roundToInt()
        val maxH = CoachWindow.maxHeight(viewport.height, with(density) { CoachWindow.MIN_HEIGHT_DP.dp.toPx() }).roundToInt()
        val pos = CoachWindow.place(Coach.customPos, w.toFloat(), cardH.toFloat(), viewport.width, viewport.height, margin, cardOnTop)
        geo.pos = pos; geo.w = w.toFloat(); geo.h = cardH.toFloat(); geo.areaW = viewport.width; geo.areaH = viewport.height
        CoachTopLayer(ox + pos.x.roundToInt(), oy + pos.y.roundToInt(), w, com.vibetoon.domain.tutorial.CoachLayer.WRAP, touchable = true) {
            Surface(
                color = MaterialTheme.colorScheme.surface, tonalElevation = 6.dp, shadowElevation = 8.dp,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.width(with(density) { w.toDp() }).heightIn(max = with(density) { maxH.toDp() })
                    .onSizeChanged { if (it.height != cardH) cardH = it.height }
            ) {
                if (compact) CoachCompactBar(s, step, geo, raw = true) else CoachCard(s, step, targetHidden, geo, hiddenHints, raw = true)
            }
        }
        return
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned {
        origin = it.positionInWindow()
        viewport = Size(it.size.width.toFloat(), it.size.height.toFloat())
    }) {
        if (hasDrawing) Canvas(Modifier.fillMaxSize()) { drawLayer(Offset.Zero) }   // только рисование: касания проходят к кнопкам
        // спринт 59: окно без ручки размера - ширина фиксирована, высота по тексту (не выше 60% области, текст
        // прокручивается); положение - авторазмещение или куда его перетащили, всегда целиком в области
        Layout(
            content = {
                Surface(
                    color = MaterialTheme.colorScheme.surface, tonalElevation = 6.dp, shadowElevation = 8.dp,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (compact) CoachCompactBar(s, step, geo) else CoachCard(s, step, targetHidden, geo, hiddenHints)
                }
            },
            modifier = Modifier.fillMaxSize()
        ) { measurables, c ->
            val areaW = c.maxWidth.toFloat()
            val areaH = c.maxHeight.toFloat()
            val margin = CoachWindow.MARGIN_DP.dp.toPx()
            val w = CoachWindow.width(areaW, (if (compact) CoachWindow.COMPACT_W_DP else CoachWindow.MAX_W_DP).dp.toPx(), margin).roundToInt()
            val maxH = CoachWindow.maxHeight(areaH, CoachWindow.MIN_HEIGHT_DP.dp.toPx()).roundToInt()
            val card = measurables.first().measure(Constraints(minWidth = w, maxWidth = w, minHeight = 0, maxHeight = maxH))
            layout(c.maxWidth, c.maxHeight) {
                val pos = CoachWindow.place(Coach.customPos, w.toFloat(), card.height.toFloat(), areaW, areaH, margin, cardOnTop)
                geo.pos = pos; geo.w = w.toFloat(); geo.h = card.height.toFloat(); geo.areaW = areaW; geo.areaH = areaH
                card.place(pos.x.roundToInt(), pos.y.roundToInt())
            }
        }
    }
}


/** Развёрнутое окно: шапка (перетаскивание, свернуть, закрыть), текст шага с прокруткой, «Пропустить / Назад / Далее». */
@Composable
private fun CoachCard(s: Coach.Session, step: CoachStep, targetHidden: Boolean, geo: CoachGeo, hiddenHints: List<CoachHint> = emptyList(), raw: Boolean = false) {
    Column(Modifier.padding(start = 12.dp, end = 6.dp, top = 2.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
            // ручка перетаскивания - значок и заголовок (кнопки «свернуть» и «закрыть» нажимаются отдельно)
            Row(Modifier.weight(1f).fillMaxHeight().then(if (raw) Modifier.coachDragRaw(geo) else Modifier.coachDrag(geo)), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.DragIndicator, L("Перетащите, чтобы передвинуть подсказку"), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                Text(
                    "${L(s.title)} · шаг ${Coach.index + 1} из ${s.steps.size}", fontSize = 11.sp, color = s.color,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 4.dp)
                )
            }
            IconButton(Coach::toggleCompact, Modifier.size(34.dp)) { Icon(Icons.Default.Remove, L("Свернуть подсказку"), Modifier.size(18.dp)) }
            IconButton(Coach::stop, Modifier.size(34.dp)) { Icon(Icons.Default.Close, L("Закрыть урок"), Modifier.size(18.dp)) }
        }
        // новый шаг - текст снова с начала
        val scroll: ScrollState = remember(s, Coach.index) { ScrollState(0) }
        Column(Modifier.weight(1f, fill = false).padding(end = 6.dp).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(step.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(step.text, fontSize = 13.sp, lineHeight = 18.sp)
            // 0.3.6: у каждой скрытой кнопки - своя подсказка по геометрии: куда вести пальцем или как туда попасть;
            // общая фраза - только если у шага нет описаний мест
            if (targetHidden && hiddenHints.isEmpty())
                Text("Кнопка сейчас не видна: выберите слой или откройте нужную панель или режим (на телефоне часть кнопок таймлайна - под «Ещё» ⋮).", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            for (h in hiddenHints) Text(coachHintText(h), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp, end = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = Coach::stop) { Text("Пропустить") }
            Spacer(Modifier.weight(1f))
            OutlinedButton(onClick = Coach::prev, enabled = Coach.index > 0) { Text("Назад") }
            Button(onClick = Coach::next) { Text(if (Coach.index == s.steps.lastIndex) "Готово" else "Далее") }
        }
    }
}

/** Свёрнутое окно: полоска «Шаг N из M: заголовок» - её можно двигать, развернуть обратно или закрыть урок. */
@Composable
private fun CoachCompactBar(s: Coach.Session, step: CoachStep, geo: CoachGeo, raw: Boolean = false) {
    Row(Modifier.fillMaxWidth().height(44.dp).padding(start = 8.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).fillMaxHeight().then(if (raw) Modifier.coachDragRaw(geo) else Modifier.coachDrag(geo)), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 4.dp, height = 22.dp).background(s.color, RoundedCornerShape(2.dp)))
            Icon(Icons.Default.DragIndicator, L("Перетащите, чтобы передвинуть подсказку"), Modifier.padding(start = 4.dp).size(18.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
            Text(
                "Шаг ${Coach.index + 1} из ${s.steps.size}: ${step.title}", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
            )
        }
        IconButton(Coach::toggleCompact, Modifier.size(38.dp)) { Icon(Icons.Default.CropSquare, L("Развернуть подсказку"), Modifier.size(18.dp)) }
        IconButton(Coach::stop, Modifier.size(38.dp)) { Icon(Icons.Default.Close, L("Закрыть урок"), Modifier.size(18.dp)) }
    }
}

/** 0.3.6: скрытая кнопка шага - подпись, место из урока и где она сейчас (CoachScroll). */
class CoachHint(val label: String, val where: String, val place: com.vibetoon.domain.tutorial.CoachScroll.Place?)

/**
 * Текст подсказки (русский шаблон - Text переводит его вместе с подставленными подписью, панелью и маршрутом):
 * за краем панели - где кнопка и куда вести пальцем; панели или кнопки нет на экране - как туда попасть.
 */
@Composable
private fun coachHintText(h: CoachHint): String {
    val label = h.label
    val where = h.where
    val dir = h.place?.takeIf { it.kind == com.vibetoon.domain.tutorial.CoachScroll.Kind.SCROLL }?.dir
    if (dir != null)
        return com.vibetoon.domain.tutorial.CoachScroll.fill(com.vibetoon.domain.tutorial.CoachScroll.hint(dir), label, com.vibetoon.domain.tutorial.CoachScroll.panelOf(where))
    val route = com.vibetoon.domain.tutorial.CoachScroll.route(where)
    return if (route != null) "Сейчас не на экране: «$label» ($where) - $route"
    else "Сейчас не видно: «${L(label)}» - ${L(where)}"
}
