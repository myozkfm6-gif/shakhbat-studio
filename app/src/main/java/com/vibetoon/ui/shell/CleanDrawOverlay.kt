package com.vibetoon.ui.shell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.HighlightAlt
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.Polyline
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.LineWeight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibetoon.domain.ui.CleanDrawLayout
import com.vibetoon.ui.MainViewModel
import com.vibetoon.ui.SelMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.vibetoon.ui.i18n.L
import com.vibetoon.ui.i18n.Text

/**
 * 0.4.0: рисование поверх чистого холста (полный экран + круглая кнопка кисти). Тот же движок и те же функции, что в
 * обычном режиме: кисти и их настройки, лассо-заливка, симметрия, слои, отмена/повтор. Раскладка - [CleanDrawLayout]
 * (телефон/планшет, портрет/ландшафт: ничего не наезжает и не обрезается, касания не меньше 44 dp).
 *
 * Сверху - круглые кнопки (отмена, повтор, выделение, стабилизатор, фигуры, линейка/симметрия), снизу - панель:
 * меню инструментов, настройки кисти, круг цвета по центру, стрелка «упростить», слои и «Закончить рисование».
 * Правый верхний угол занят кнопками «кисть» и «выход из полного экрана» (их рисует EditorShell).
 */
@Composable
internal fun CleanDrawOverlay(
    vm: MainViewModel,
    tool: String,
    color: Long,
    simplified: Boolean,
    onSimplified: (Boolean) -> Unit,
    onTool: (ToolId) -> Unit,
    onText: () -> Unit,
    onColor: () -> Unit,
    onExit: () -> Unit,
    toolSettings: @Composable () -> Unit,
    /** 0.4.1: панель слоёв режима ([CleanLayersPanel]); аргумент - планшет (крупнее строки). */
    layers: @Composable (Boolean) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val spec = remember(maxWidth, maxHeight, simplified) { CleanDrawLayout.of(maxWidth.value, maxHeight.value, simplified) }
        var panel by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Panel?>(null) }   // 0.4.7: панель открыта и после пересоздания (выбор файла)
        // 0.4.2: урок сам открывает окно «Кисти», «Слои» или «Инструменты» на своём шаге и закрывает их после
        val coachTargets = Coach.session?.steps?.getOrNull(Coach.index)?.targets
        var panelByCoach by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(coachTargets) {
            when (com.vibetoon.domain.tutorial.CoachMenuTargets.cleanPanelFor(coachTargets)) {
                com.vibetoon.domain.tutorial.CoachMenuTargets.CleanPanel.BRUSH -> {
                    if (!com.vibetoon.domain.ui.BrushPickerSpec.opensPicker(tool)) onTool(ToolId.BRUSH)
                    panel = Panel.BRUSH; panelByCoach = true
                }
                com.vibetoon.domain.tutorial.CoachMenuTargets.CleanPanel.LAYERS -> { panel = Panel.LAYERS; panelByCoach = true }
                com.vibetoon.domain.tutorial.CoachMenuTargets.CleanPanel.TOOLS -> { panel = Panel.TOOLS; panelByCoach = true }
                null -> if (panelByCoach) { panel = null; panelByCoach = false }
            }
            // 0.4.5: шаг про настройки градиента - урок сам включает градиент (строка настроек видна над панелью)
            if (com.vibetoon.domain.tutorial.CoachMenuTargets.needsGradient(coachTargets)) {
                onTool(ToolId.BRUSH); vm.setPaintTool(MainViewModel.PaintTool.BRUSH)
                if (!vm.gradientMode.value) vm.toggleGradient()
            }
        }
        val canUndo by vm.canUndo.collectAsStateWithLifecycle()
        val canRedo by vm.canRedo.collectAsStateWithLifecycle()
        // открытая панель: тап по холсту закрывает её (как в ibisPaint), а не рисует
        if (panel != null) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { panel = null } })

        // ---- верхние круглые кнопки: строкой от левого края или колонкой у правого (низкий ландшафт)
        val topItems: List<CleanDrawLayout.Top?> = spec.topShown + (if (spec.topOverflow.isNotEmpty()) listOf<CleanDrawLayout.Top?>(null) else emptyList())
        val topContent: @Composable () -> Unit = {
            for (t in topItems) {
                // узкий экран: кнопки из «⋯» подсвечиваются уроком на самой «⋯» (через неё они и открываются)
                if (t == null) RoundButton(Icons.Default.MoreHoriz, "Ещё", spec.topButtonDp, active = panel == Panel.MORE,
                    modifier = Modifier.coachTarget(com.vibetoon.domain.tutorial.CoachLayer.MORE_CLEAN)
                        .then(if (CleanDrawLayout.Top.RULER in spec.topOverflow) Modifier.coachTarget("clean:ruler") else Modifier)
                        .then(if (CleanDrawLayout.Top.UNDO in spec.topOverflow) Modifier.coachTarget("clean:undo") else Modifier)
                ) { panel = toggle(panel, Panel.MORE) }
                else TopButton(t, spec.topButtonDp, panel, canUndo, canRedo, vm) { p -> panel = toggle(panel, p) }
            }
        }
        if (spec.topVertical) Column(
            Modifier.align(Alignment.TopEnd).padding(top = (CleanDrawLayout.CORNER_H_DP + CleanDrawLayout.GAP_DP).dp, end = CleanDrawLayout.EDGE_DP.dp)
                .coachTarget("clean:top").canvasTopBand("clean:top"),
            verticalArrangement = Arrangement.spacedBy(CleanDrawLayout.GAP_DP.dp)
        ) { topContent() }
        else Row(
            Modifier.align(Alignment.TopStart).padding(CleanDrawLayout.EDGE_DP.dp).coachTarget("clean:top").canvasTopBand("clean:top"),
            horizontalArrangement = Arrangement.spacedBy(CleanDrawLayout.GAP_DP.dp)
        ) { topContent() }

        // ---- всплывающие панели верхних кнопок: под строкой кнопок или слева от колонки
        val topPanel = panel?.takeIf { it.top }
        if (topPanel != null) {
            val m = if (spec.topVertical) Modifier.align(Alignment.TopEnd)
                .padding(top = CleanDrawLayout.CORNER_H_DP.dp, end = (CleanDrawLayout.EDGE_DP + spec.topButtonDp + CleanDrawLayout.GAP_DP).dp)
            else Modifier.align(Alignment.TopStart).padding(start = CleanDrawLayout.EDGE_DP.dp, top = (CleanDrawLayout.EDGE_DP + spec.topButtonDp + CleanDrawLayout.GAP_DP).dp)
            PanelCard(m, spec.panelWidthDp, spec.panelMaxHeightDp) {
                when (topPanel) {
                    Panel.SELECTION -> SelectionPanel(vm, onTool) { panel = null }
                    Panel.STABILIZER -> StabilizerPanel()
                    Panel.SHAPE -> ShapePanel(vm, spec.toolColumns) { panel = null }
                    Panel.RULER -> RulerPanel(vm)
                    Panel.MORE -> MorePanel(spec.topOverflow, vm, canUndo, canRedo) { p -> panel = p }
                    else -> {}
                }
            }
        }

        // ---- низ: всплывающая панель (инструменты / настройки кисти / слои), ползунки, сама панель
        // 0.4.2: у кисти и ластика кнопка открывает окно «Кисти» (модально, поверх всего режима), у других - их настройки
        val picker = panel == Panel.BRUSH && com.vibetoon.domain.ui.BrushPickerSpec.opensPicker(tool)
        val bottomPanel = panel?.takeIf { !it.top && !picker }
        if (bottomPanel != null) {
            val align = when (bottomPanel) {
                Panel.LAYERS -> Alignment.BottomEnd
                else -> Alignment.BottomStart
            }
            val wide = bottomPanel == Panel.BRUSH
            val avail = CleanDrawLayout.bottomPanelMaxHeight(spec)
            PanelCard(
                Modifier.align(align).padding(start = CleanDrawLayout.EDGE_DP.dp, end = CleanDrawLayout.bottomPanelEndInset(spec).dp, bottom = (spec.bottomReserveDp + CleanDrawLayout.GAP_DP).dp),
                // 0.4.1: слои - шире обычных панелей (крупные строки, как в ibisPaint)
                if (wide) CleanDrawLayout.wideCardWidth(spec) else if (bottomPanel == Panel.LAYERS) com.vibetoon.domain.ui.CleanLayersSpec.panelWidth(spec) else spec.panelWidthDp,
                avail,
                scroll = bottomPanel != Panel.LAYERS && !wide
            ) {
                when (bottomPanel) {
                    Panel.TOOLS -> ToolsPanel(vm, tool, spec.toolColumns, onTool = { t -> panel = null; onTool(t) }, onText = { panel = null; onText() })
                    Panel.BRUSH -> toolSettings()
                    Panel.LAYERS -> Box(Modifier.fillMaxWidth().height(CleanDrawLayout.layersHeight(spec).dp)) { layers(minOf(spec.widthDp, spec.heightDp) >= 600f) }
                    else -> {}
                }
            }
        }
        val barContent: @Composable () -> Unit = {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f), shape = RoundedCornerShape(50),
                shadowElevation = 4.dp, modifier = Modifier.width(spec.barWidthDp.dp).height(spec.barHeightDp.dp).opaque().coachTarget("clean:bar")
            ) {
                Row(Modifier.fillMaxSize().padding(horizontal = spec.barPadDp.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    for (slot in spec.bar) when (slot) {
                        CleanDrawLayout.Slot.TOOLS -> SlotButton(com.vibetoon.ui.VtIcons.ToolsMenu, "Инструменты", spec.slotDp, panel == Panel.TOOLS, Modifier.coachTarget("clean:tools")) { panel = toggle(panel, Panel.TOOLS) }
                        CleanDrawLayout.Slot.BRUSH -> SlotButton(runCatching { ToolId.valueOf(tool).icon }.getOrDefault(ToolId.BRUSH.icon), "Настройки инструмента", spec.slotDp, panel == Panel.BRUSH, Modifier.coachTarget("clean:brush")) { panel = toggle(panel, Panel.BRUSH) }
                        // 0.4.2: одно касание - кисть ↔ ластик (подсвечена, пока включён ластик)
                        CleanDrawLayout.Slot.SWAP -> SlotButton(Icons.Default.SwapHoriz, "Кисть ↔ Ластик", spec.slotDp, tool == ToolId.ERASER.name, Modifier.coachTarget("clean:swap")) {
                            onTool(ToolId.valueOf(com.vibetoon.domain.ui.BrushPickerSpec.swapTarget(tool)))
                        }
                        CleanDrawLayout.Slot.COLOR -> ColorWheel(color, spec.colorDp) { panel = null; onColor() }
                        CleanDrawLayout.Slot.COLLAPSE -> SlotButton(if (simplified) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            if (simplified) "Полная панель" else "Упростить панель", spec.slotDp, false, Modifier.coachTarget("clean:collapse")) { panel = null; onSimplified(!simplified) }
                        CleanDrawLayout.Slot.LAYERS -> SlotButton(Icons.Default.Layers, "Слои", spec.slotDp, panel == Panel.LAYERS, Modifier.coachTarget("clean:layers")) { panel = toggle(panel, Panel.LAYERS) }
                        CleanDrawLayout.Slot.EXIT -> SlotButton(Icons.Default.Close, "Закончить рисование", spec.slotDp, false, Modifier.coachTarget("clean:exit")) { panel = null; onExit() }
                    }
                }
            }
        }
        if (spec.showSliders && spec.slidersInline) Row(
            // 0.4.1: низкий ландшафт - размер слева от панели, непрозрачность справа, всё в одной строке
            Modifier.align(Alignment.BottomCenter).padding(bottom = CleanDrawLayout.EDGE_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CleanDrawLayout.GAP_DP.dp)
        ) {
            BrushSliders(vm, spec.inlineSliderDp, part = SliderPart.SIZE)
            barContent()
            BrushSliders(vm, spec.inlineSliderDp, part = SliderPart.OPACITY)
        }
        else Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = CleanDrawLayout.EDGE_DP.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(CleanDrawLayout.GAP_DP.dp)
        ) {
            if (spec.showSliders) BrushSliders(vm, CleanDrawLayout.slidersWidth(spec))
            barContent()
        }
        // 0.4.5: градиент включён - над панелью его настройки (линейный/радиальный, стирающий, по альфе рисунка)
        val gradientOn by vm.gradientMode.collectAsStateWithLifecycle()
        if (gradientOn && tool == ToolId.BRUSH.name && panel == null) Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f), shape = RoundedCornerShape(50), shadowElevation = 4.dp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = (spec.bottomReserveDp + CleanDrawLayout.GAP_DP).dp)
                .widthIn(max = (spec.widthDp - 2 * CleanDrawLayout.EDGE_DP).coerceAtLeast(120f).dp).opaque().coachTarget("clean:gradientopts")
        ) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { GradientOptions(vm) }
        }
        // 0.8.1: рамка выделения открыта (сразу после выделения) - «Применить» и «Отмена» всегда под рукой, без панели
        val selFrame by vm.selTransform.collectAsStateWithLifecycle()
        val frameBusy by vm.selectionExtractBusy.collectAsStateWithLifecycle()
        if (selFrame != null && panel == null) Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f), shape = RoundedCornerShape(50), shadowElevation = 4.dp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = (spec.bottomReserveDp + CleanDrawLayout.GAP_DP).dp)
                .widthIn(max = (spec.widthDp - 2 * CleanDrawLayout.EDGE_DP).coerceAtLeast(120f).dp).opaque().coachTarget("clean:selframe")
        ) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Рамка выделения", fontSize = 12.sp, maxLines = 1, softWrap = false)
                OutlinedButton(onClick = vm::cancelSelectionTransform, enabled = !frameBusy, modifier = Modifier.heightIn(min = 40.dp)) { Text("Отмена", fontSize = 13.sp, maxLines = 1, softWrap = false) }
                androidx.compose.material3.Button(onClick = vm::applySelectionTransform, enabled = !frameBusy, modifier = Modifier.heightIn(min = 40.dp)) { Text("Применить", fontSize = 13.sp, maxLines = 1, softWrap = false) }
            }
        }
        if (picker) CleanBrushPicker(vm, tool, onTool = { t -> onTool(t) }, onClose = { panel = null })
    }
}

/** 0.4.2: пункт «Градиент» в меню инструментов режима рисования. */
private const val GRADIENT = "Градиент"

private enum class Panel(val top: Boolean) { SELECTION(true), STABILIZER(true), SHAPE(true), RULER(true), MORE(true), TOOLS(false), BRUSH(false), LAYERS(false) }

private fun toggle(cur: Panel?, p: Panel): Panel? = if (cur == p) null else p

/** Касание по фону панели не проваливается на холст (как opaqueToCanvas у панелей редактора). */
private fun Modifier.opaque(): Modifier = pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }

/** Круглая кнопка в стиле кнопки выхода из полного экрана: полупрозрачный круг, значок по центру. */
@Composable
internal fun RoundButton(icon: ImageVector, desc: String, sizeDp: Float, enabled: Boolean = true, active: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)
    Box(
        modifier.size(sizeDp.dp).clip(CircleShape).background(bg)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, L(desc), modifier = Modifier.size(22.dp),
            tint = if (!enabled) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f) else if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun TopButton(t: CleanDrawLayout.Top, sizeDp: Float, panel: Panel?, canUndo: Boolean, canRedo: Boolean, vm: MainViewModel, open: (Panel) -> Unit) {
    when (t) {
        CleanDrawLayout.Top.UNDO -> RoundButton(Icons.Default.Undo, "Отменить", sizeDp, enabled = canUndo, modifier = Modifier.coachTarget("clean:undo")) { vm.undo() }
        CleanDrawLayout.Top.REDO -> RoundButton(Icons.Default.Redo, "Повторить", sizeDp, enabled = canRedo) { vm.redo() }
        CleanDrawLayout.Top.SELECTION -> RoundButton(Icons.Default.HighlightAlt, "Выделение", sizeDp, active = panel == Panel.SELECTION, modifier = Modifier.coachTarget("clean:selection")) { open(Panel.SELECTION) }
        CleanDrawLayout.Top.STABILIZER -> RoundButton(com.vibetoon.ui.VtIcons.Stabilizer, "Стабилизатор", sizeDp, active = panel == Panel.STABILIZER, modifier = Modifier.coachTarget("clean:stab")) { open(Panel.STABILIZER) }
        CleanDrawLayout.Top.SHAPE -> RoundButton(Icons.Default.Category, "Фигуры", sizeDp, active = panel == Panel.SHAPE) { open(Panel.SHAPE) }
        CleanDrawLayout.Top.RULER -> RoundButton(com.vibetoon.ui.VtIcons.RulerSymmetry, "Линейка и симметрия", sizeDp, active = panel == Panel.RULER, modifier = Modifier.coachTarget("clean:ruler")) { open(Panel.RULER) }
    }
}

@Composable
private fun SlotButton(icon: ImageVector, desc: String, sizeDp: Float, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(sizeDp.dp).clip(CircleShape)
            .background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, L(desc), modifier = Modifier.size(26.dp), tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}

/** Круг цвета по центру панели: кольцо оттенков, внутри - текущий цвет кисти. Тап открывает выбор цвета. */
@Composable
private fun ColorWheel(color: Long, sizeDp: Float, onClick: () -> Unit) {
    val desc = L("Цвет")
    Box(Modifier.coachTarget("clean:color").size(sizeDp.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(2.dp).semantics { contentDescription = desc }) {
            val ring = size.minDimension * 0.16f
            drawCircle(
                Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)),
                radius = size.minDimension / 2f - ring / 2f, style = Stroke(width = ring)
            )
            drawCircle(Color(color), radius = size.minDimension / 2f - ring - 2.dp.toPx())
            drawCircle(Color.White.copy(alpha = 0.9f), radius = size.minDimension / 2f - ring - 2.dp.toPx(), style = Stroke(width = 1.5.dp.toPx()))
        }
    }
}

/** 0.4.1: какие ползунки показать: оба (строка над панелью) или один (по бокам панели в низком ландшафте). */
private enum class SliderPart { BOTH, SIZE, OPACITY }

/** Размер (логарифмически) и непрозрачность текущей кисти или ластика - над панелью или (0.4.1) по бокам от неё. */
@Composable
private fun BrushSliders(vm: MainViewModel, widthDp: Float, part: SliderPart = SliderPart.BOTH) {
    val tool by vm.paintTool.collectAsStateWithLifecycle()
    val brush by vm.brush.collectAsStateWithLifecycle()
    val eraser by vm.eraser.collectAsStateWithLifecycle()
    val p = if (tool == MainViewModel.PaintTool.ERASER) eraser else brush
    val target = when (part) { SliderPart.OPACITY -> "clean:sliders:opacity"; else -> "clean:sliders" }
    var sizeDrag by remember { mutableStateOf(false) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (sizeDrag) vm.holdSizePreview(false) } }
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f), shape = RoundedCornerShape(22.dp),
        modifier = Modifier.width(widthDp.dp).height(CleanDrawLayout.SLIDERS_H_DP.dp).opaque().coachTarget(target)
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (part != SliderPart.OPACITY) {
                Icon(Icons.Default.LineWeight, L("Размер"), Modifier.size(18.dp))
                Slider(
                    value = com.vibetoon.domain.ui.CleanDrawSliders.sizeToSlider(p.size),
                    // 0.4.4: кружок размера виден на холсте всё время, пока палец двигает ползунок, и ещё миг после
                    onValueChange = { v ->
                        if (!sizeDrag) { sizeDrag = true; vm.holdSizePreview(true) }
                        vm.updatePaint { it.copy(size = com.vibetoon.domain.ui.CleanDrawSliders.sliderToSize(v)) }
                    },
                    onValueChangeFinished = { sizeDrag = false; vm.holdSizePreview(false); vm.pulseSizePreview() },
                    modifier = Modifier.weight(1f)
                )
                Text("${Math.round(p.size)}", fontSize = 11.sp, maxLines = 1, softWrap = false, modifier = Modifier.width(34.dp))
            }
            if (part != SliderPart.SIZE) {
                Icon(Icons.Default.Opacity, L("Непрозрачность"), Modifier.size(18.dp))
                Slider(
                    value = p.opacity.coerceIn(0.01f, 1f),
                    onValueChange = { v -> vm.updatePaint { it.copy(opacity = v.coerceIn(0.01f, 1f)) } },
                    valueRange = 0.01f..1f,
                    modifier = Modifier.weight(1f)
                )
                Text("${Math.round(p.opacity * 100)}%", fontSize = 11.sp, maxLines = 1, softWrap = false, modifier = Modifier.width(34.dp))
            }
        }
    }
}

@Composable
private fun PanelCard(modifier: Modifier, widthDp: Float, maxHeightDp: Float, scroll: Boolean = true, content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f), shape = RoundedCornerShape(16.dp),
        tonalElevation = 4.dp, shadowElevation = 8.dp,
        modifier = modifier.width(widthDp.dp).heightIn(max = maxHeightDp.dp).opaque()
    ) {
        Column(if (scroll) Modifier.verticalScroll(rememberScrollState()).padding(10.dp) else Modifier.padding(6.dp)) { content() }
    }
}

@Composable
private fun PanelTitle(text: String) { Text(text, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp)) }

/** Кнопка-строка всплывающей панели. */
@Composable
private fun PanelAction(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)) { Text(text, fontSize = 13.sp, maxLines = 1, softWrap = false) }
}

/** Меню инструментов (низ слева): трансформ, выделение, лассо, палец (смазка), заливка, текст, пипетка… */
@Composable
private fun ToolsPanel(vm: MainViewModel, tool: String, columns: Int, onTool: (ToolId) -> Unit, onText: () -> Unit) {
    val selMode by vm.selMode.collectAsStateWithLifecycle()
    val gradient by vm.gradientMode.collectAsStateWithLifecycle()
    PanelTitle("Инструменты")
    val items: List<Triple<ImageVector, String, () -> Unit>> = listOf(
        Triple(ToolId.BRUSH.icon, ToolId.BRUSH.title) { if (gradient) vm.toggleGradient(); onTool(ToolId.BRUSH) },
        Triple(ToolId.ERASER.icon, ToolId.ERASER.title) { onTool(ToolId.ERASER) },
        Triple(ToolId.SMUDGE.icon, "Палец (смазка)") { onTool(ToolId.SMUDGE) },
        Triple(ToolId.DEFORM.icon, ToolId.DEFORM.title) { onTool(ToolId.DEFORM) },   // 0.8.1: кисти деформации
        Triple(ToolId.FILL.icon, ToolId.FILL.title) { onTool(ToolId.FILL) },
        Triple(ToolId.LASSO_FILL.icon, ToolId.LASSO_FILL.title) { onTool(ToolId.LASSO_FILL) },
        // 0.4.2: градиент - кисть в режиме «Градиент» (от точки касания к точке отпускания); сначала кисть, потом режим:
        // смена инструмента выключает градиент
        Triple(Icons.Default.Gradient, GRADIENT) { onTool(ToolId.BRUSH); vm.setPaintTool(MainViewModel.PaintTool.BRUSH); if (!vm.gradientMode.value) vm.toggleGradient() },
        Triple(ToolId.SELECTION.icon, ToolId.SELECTION.title) { if (selMode == SelMode.LASSO) vm.setSelMode(SelMode.RECT); onTool(ToolId.SELECTION) },
        Triple(Icons.Default.Polyline, "Лассо") { vm.setSelMode(SelMode.LASSO); onTool(ToolId.SELECTION) },
        Triple(ToolId.PIPETTE.icon, ToolId.PIPETTE.title) { onTool(ToolId.PIPETTE) },
        Triple(ToolId.TRANSFORM.icon, ToolId.TRANSFORM.title) { onTool(ToolId.TRANSFORM) },
        Triple(ToolId.TEXT.icon, ToolId.TEXT.title) { onText() },
        Triple(ToolId.PATH.icon, ToolId.PATH.title) { onTool(ToolId.PATH) }
    )
    fun isOn(title: String) = when (title) {
        "Лассо" -> tool == ToolId.SELECTION.name && selMode == SelMode.LASSO
        ToolId.SELECTION.title -> tool == ToolId.SELECTION.name && selMode != SelMode.LASSO
        "Палец (смазка)" -> tool == ToolId.SMUDGE.name
        GRADIENT -> tool == ToolId.BRUSH.name && gradient
        ToolId.BRUSH.title -> tool == ToolId.BRUSH.name && !gradient
        else -> ToolId.values().firstOrNull { it.title == title }?.name == tool
    }
    for (row in items.chunked(columns)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((icon, title, act) in row) {
                val on = isOn(title)
                Column(
                    Modifier.weight(1f).heightIn(min = 56.dp).then(if (title == GRADIENT) Modifier.coachTarget("clean:gradient") else Modifier).clip(RoundedCornerShape(10.dp))
                        .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .clickable(onClick = act).padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                ) {
                    Icon(icon, L(title), Modifier.size(24.dp), tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    Text(title, fontSize = 10.sp, maxLines = 2, lineHeight = 11.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            repeat(columns - row.size) { Box(Modifier.weight(1f)) }
        }
    }
}

/** Действия с выделением (верхняя кнопка): выделить всё, снять, инверсия, очистить, в новый слой, трансформ. */
@Composable
private fun SelectionPanel(vm: MainViewModel, onTool: (ToolId) -> Unit, close: () -> Unit) {
    val has by vm.hasSel.collectAsStateWithLifecycle()
    val hasFragment by vm.hasFragment.collectAsStateWithLifecycle()   // 0.6.2
    val mode by vm.selMode.collectAsStateWithLifecycle()
    val partName = L("часть")
    PanelTitle("Выделение")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        // 0.6.4: режимы - значками (пунктирные прямоугольник, овал, петля и палочка с искрами)
        for ((m, t) in SEL_MODE_TITLES) SelModeIcon(m, t, mode == m) { vm.setSelMode(m); onTool(ToolId.SELECTION) }
    }
    Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        PanelAction("Выделить всё") { vm.selectAllPixels(); close() }
        PanelAction("Снять", enabled = has) { vm.clearSelection(); close() }
        PanelAction("Инверсия", enabled = has) { vm.invertSelection(); close() }
        PanelAction("Очистить", enabled = has) { vm.clearSelectionContent(); close() }
        // 0.6.2: буфер фрагмента между кадрами и слоями
        // 0.6.4: «Копировать» и «Вставить» - рядом (два касания)
        PanelAction("Копировать фрагмент", enabled = has) { vm.copyFragment(); close() }
        PanelAction("Вставить фрагмент", enabled = hasFragment) { vm.pasteFragment(); close() }
        PanelAction("Вырезать фрагмент", enabled = has) { vm.cutFragment(); close() }
        PanelAction("Копировать в новый слой", enabled = has) { vm.copySelectionToNewLayer(partName); close() }
        PanelAction("Вырезать в новый слой", enabled = has) { vm.selectionToNewLayer(partName); close() }
        PanelAction("Трансформ", enabled = has) { onTool(ToolId.SELECTION); vm.beginSelectionTransform(); close() }
    }
}

/** Стабилизатор 1–10 - та же общая настройка, что «Стаб.» на панели кисти и в настройках пера. */
@Composable
private fun StabilizerPanel() {
    PanelTitle("Стабилизатор")
    val st = com.vibetoon.ui.theme.LocalAppSettings.current
    if (st == null) { Text("Настройка недоступна", fontSize = 12.sp); return }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Slider(
            value = st.stabilization.toFloat(), valueRange = 1f..10f, steps = 8,
            onValueChange = { v -> val level = Math.round(v).coerceIn(1, 10); if (level != st.stabilization) { st.stabilization = level; st.saveStylus() } },
            modifier = Modifier.weight(1f)
        )
        Text("${st.stabilization}", fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp).width(24.dp))
    }
    Text("Чем больше, тем плавнее линия и сильнее отставание от пальца", fontSize = 11.sp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
    // 0.4.4: быстрые настройки пера - те же, что во вкладке «Стилус» (правка здесь сразу действует и там)
    HorizontalDivider(Modifier.padding(vertical = 6.dp))
    PanelTitle("Стилус")
    StylusQuickSettings(st, showStabilizer = false)
}

@Composable
private fun ShapePanel(vm: MainViewModel, columns: Int, close: () -> Unit) {
    PanelTitle("Фигуры")
    val kinds = com.vibetoon.domain.paint.ShapeKind.values().toList()
    for (row in kinds.chunked(columns.coerceAtMost(4))) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (k in row) Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .clickable { vm.addShape(k); close() },
                contentAlignment = Alignment.Center
            ) { Text(k.title, fontSize = 12.sp, maxLines = 1, softWrap = false) }
            repeat(columns.coerceAtMost(4) - row.size) { Box(Modifier.weight(1f)) }
        }
        Box(Modifier.height(4.dp))
    }
}

/** Линейка, направляющие и симметрия - те же режимы, что на панели кисти. */
@Composable
private fun RulerPanel(vm: MainViewModel) {
    val ruler by vm.rulerMode.collectAsStateWithLifecycle()
    val guides by vm.guides.collectAsStateWithLifecycle()
    val guideEdit by vm.guideEdit.collectAsStateWithLifecycle()
    PanelTitle("Линейка и симметрия")
    Text("Линейка", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((mode, title) in listOf(
            com.vibetoon.domain.paint.RulerPath.Mode.OFF to "Выкл",
            com.vibetoon.domain.paint.RulerPath.Mode.LINE to "Обычная линейка",
            com.vibetoon.domain.paint.RulerPath.Mode.COMPASS to "Циркуль"
        )) FilterChip(selected = ruler == mode, onClick = { vm.setRulerMode(mode) }, label = { Text(title, fontSize = 12.sp, maxLines = 1, softWrap = false) })
    }
    HorizontalDivider(Modifier.padding(vertical = 6.dp))
    for ((symmetry, title) in listOf(
        com.vibetoon.domain.paint.DrawingGuides.Symmetry.OFF to "Без симметрии",
        com.vibetoon.domain.paint.DrawingGuides.Symmetry.VERTICAL to "Симметрия: вертикальная ось",
        com.vibetoon.domain.paint.DrawingGuides.Symmetry.HORIZONTAL to "Симметрия: горизонтальная ось",
        com.vibetoon.domain.paint.DrawingGuides.Symmetry.BOTH to "Симметрия: обе оси",
        com.vibetoon.domain.paint.DrawingGuides.Symmetry.RADIAL to "Симметрия: радиальная"
    )) ChoiceRow(title, guides.symmetry == symmetry) { vm.setSymmetry(symmetry) }
    if (guides.symmetry == com.vibetoon.domain.paint.DrawingGuides.Symmetry.RADIAL)
        com.vibetoon.ui.inspector.ScrubBox("Лучи", guides.radial.toFloat(), com.vibetoon.domain.paint.DrawingGuides.MIN_RADIAL.toFloat(), com.vibetoon.domain.paint.DrawingGuides.MAX_RADIAL.toFloat(), { v -> vm.setRadialCount(Math.round(v)) }, perPx = 0.05f)
    HorizontalDivider(Modifier.padding(vertical = 6.dp))
    for ((kind, title) in listOf(
        com.vibetoon.domain.paint.DrawingGuides.Kind.OFF to "Без направляющих",
        com.vibetoon.domain.paint.DrawingGuides.Kind.ISOMETRIC to "Изометрическая сетка",
        com.vibetoon.domain.paint.DrawingGuides.Kind.PERSPECTIVE_1 to "Перспектива: 1 точка",
        com.vibetoon.domain.paint.DrawingGuides.Kind.PERSPECTIVE_2 to "Перспектива: 2 точки",
        com.vibetoon.domain.paint.DrawingGuides.Kind.PERSPECTIVE_3 to "Перспектива: 3 точки",
        com.vibetoon.domain.paint.DrawingGuides.Kind.ELLIPSE to "Эллипс и круг"
    )) ChoiceRow(title, guides.kind == kind) { vm.setGuideKind(kind) }
    if (guides.active) {
        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = guideEdit, onClick = vm::toggleGuideEdit, label = { Text("Править направляющие", fontSize = 12.sp, maxLines = 1, softWrap = false) })
            if (guides.symmetry != com.vibetoon.domain.paint.DrawingGuides.Symmetry.OFF)
                FilterChip(selected = guides.symLocked, onClick = vm::toggleSymmetryLock, label = { Text("Замок оси", fontSize = 12.sp, maxLines = 1, softWrap = false) })
        }
        PanelAction("Сбросить направляющие") { vm.resetGuides() }
    }
}

@Composable
private fun ChoiceRow(title: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp))
            .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) { Text((if (on) "✓ " else "") + L(title), fontSize = 13.sp, maxLines = 1, softWrap = false) }
}

/** Кнопки, которым не хватило места сверху (узкий экран) - строками со значком. */
@Composable
private fun MorePanel(items: List<CleanDrawLayout.Top>, vm: MainViewModel, canUndo: Boolean, canRedo: Boolean, open: (Panel) -> Unit) {
    for (t in items) {
        val (icon, title, p) = when (t) {   // Triple<ImageVector, String, Panel?>
            CleanDrawLayout.Top.UNDO -> Triple(Icons.Default.Undo, "Отменить", null)
            CleanDrawLayout.Top.REDO -> Triple(Icons.Default.Redo, "Повторить", null)
            CleanDrawLayout.Top.SELECTION -> Triple(Icons.Default.HighlightAlt, "Выделение", Panel.SELECTION)
            CleanDrawLayout.Top.STABILIZER -> Triple(com.vibetoon.ui.VtIcons.Stabilizer, "Стабилизатор", Panel.STABILIZER)
            CleanDrawLayout.Top.SHAPE -> Triple(Icons.Default.Category, "Фигуры", Panel.SHAPE)
            CleanDrawLayout.Top.RULER -> Triple(com.vibetoon.ui.VtIcons.RulerSymmetry, "Линейка и симметрия", Panel.RULER)
        }
        val enabled = when (t) { CleanDrawLayout.Top.UNDO -> canUndo; CleanDrawLayout.Top.REDO -> canRedo; else -> true }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = enabled) {
                when (t) { CleanDrawLayout.Top.UNDO -> vm.undo(); CleanDrawLayout.Top.REDO -> vm.redo(); else -> if (p != null) open(p) }
            }.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, L(title), Modifier.size(22.dp))
            Text(title, fontSize = 13.sp, maxLines = 1, softWrap = false)
        }
    }
}
