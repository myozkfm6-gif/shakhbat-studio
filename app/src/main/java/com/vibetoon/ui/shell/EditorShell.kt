package com.vibetoon.ui.shell

import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Close
import android.app.Activity
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.zIndex
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.layout.onSizeChanged
import com.vibetoon.ui.dragEdgeAutoScroll
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.vibetoon.ui.RasterTool
import com.vibetoon.ui.SelMode
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import com.vibetoon.domain.model.LayerBlend
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import com.vibetoon.ui.i18n.Text
import com.vibetoon.ui.i18n.L
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibetoon.ui.AddActions
import com.vibetoon.ui.BoneTool
import com.vibetoon.ui.MeshTool
import com.vibetoon.ui.EditorCanvas
import com.vibetoon.ui.thumbnailChecker
import com.vibetoon.ui.MainViewModel
import com.vibetoon.ui.StatusLine
import com.vibetoon.ui.inspector.InspectorPanel
import com.vibetoon.ui.timeline.TimelinePanel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.toSize
import kotlin.math.roundToInt

/** Заглушка кнопки, у которой ещё нет логики: показывает Snackbar "<что> — в разработке". */
val LocalStub = staticCompositionLocalOf<(String) -> Unit> { {} }

/** true на телефоне: короткая сторона окна < 600 dp (спринт 60, EditorLayout; раньше - ширина < 800 dp). */
val LocalPhone = androidx.compose.runtime.compositionLocalOf { false }

/**
 * Каркас ландшафтного редактора (как у ToonSquid):
 *   верхняя панель
 *   [ слева инструменты | центр: холст + таймлайн | справа слои и свойства ]
 * Правая панель и таймлайн сворачиваются, холст занимает всё освободившееся место.
 */
@Composable
fun EditorShell(vm: MainViewModel, onBack: () -> Unit, add: AddActions, onExport: () -> Unit) {
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val stub: (String) -> Unit = { what ->
        scope.launch {
            snack.currentSnackbarData?.dismiss()
            snack.showSnackbar("$what — в разработке")
        }
    }
    var showSettings by remember { mutableStateOf(false) }
    var rightOpen by rememberSaveable { mutableStateOf(true) }
    // 0.3.9.1: была ли правая панель открыта до входа в телефонную раскладку (null - не в телефоне)
    var rightOpenBeforePhone by rememberSaveable { mutableStateOf<Boolean?>(null) }
    // 0.3.9.1: прежний класс окна для запаса у границы 600 dp (EditorLayout.phoneClass)
    val phoneClassState = remember { mutableStateOf<Boolean?>(null) }
    var timelineOpen by rememberSaveable { mutableStateOf(true) }
    var userTimelineDp by rememberSaveable { mutableStateOf(0f) }   // 0 - высота по умолчанию, иначе заданная хватом
    var tool by rememberSaveable { mutableStateOf(ToolId.TRANSFORM.name) }
    var mesh by rememberSaveable { mutableStateOf(false) }
    var full by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }   // спринт 60: переживает поворот и пересоздание
    // 0.4.0: рисование поверх чистого холста (круглая кнопка кисти рядом с выходом из полного экрана)
    var drawOnFull by rememberSaveable { mutableStateOf(false) }
    var drawSimple by rememberSaveable { mutableStateOf(false) }
    var toolBeforeDraw by rememberSaveable { mutableStateOf<String?>(null) }
    val drawOn = com.vibetoon.domain.ui.CleanDrawLayout.drawOn(full, drawOnFull)
    // 0.4.7: картинка, вставленная из панели «Слои» режима рисования, сразу получает рамку «Трансформ» для размещения
    val placeImage by vm.placeImage.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(placeImage, drawOn) {
        if (placeImage != null) { if (drawOn) tool = ToolId.TRANSFORM.name; vm.consumePlaceImage() }
    }
    var showExportChooser by remember { mutableStateOf(false) }
    var color by remember { mutableStateOf(0xFFE53935L) }
    var showColor by remember { mutableStateOf(false) }
    // 0.8.22: круг цвета можно открепить в плавающее окно (ColorWindowOverlay); пока оно открыто, кружка цвета на
    // верхней панели нет. Открепление и место окна помнятся между запусками (vt_colors)
    val colorPrefs = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("vt_colors", android.content.Context.MODE_PRIVATE)
    var colorDetached by remember { mutableStateOf(colorPrefs.getBoolean(com.vibetoon.domain.ui.ColorWindow.PREF_DETACHED, false)) }
    var colorFrame by remember { mutableStateOf(com.vibetoon.domain.ui.ColorWindow.decode(colorPrefs.getString(com.vibetoon.domain.ui.ColorWindow.PREF_FRAME, null))) }
    androidx.compose.runtime.LaunchedEffect(colorDetached) { colorPrefs.edit().putBoolean(com.vibetoon.domain.ui.ColorWindow.PREF_DETACHED, colorDetached).apply() }
    androidx.compose.runtime.LaunchedEffect(colorFrame) {
        val f = colorFrame ?: return@LaunchedEffect
        kotlinx.coroutines.delay(400)   // пока окно тянут, запись не идёт на каждый кадр
        colorPrefs.edit().putString(com.vibetoon.domain.ui.ColorWindow.PREF_FRAME, com.vibetoon.domain.ui.ColorWindow.encode(f)).apply()
    }
    /** Кнопка цвета: открытое окно выдвигается из-за края, иначе - полный выбор цвета (с кнопкой «В окно»). */
    fun openColor() {
        if (colorDetached) colorFrame = colorFrame?.copy(hidden = false) else showColor = true
    }
    val boneMode by vm.boneMode.collectAsStateWithLifecycle()
    val symEdit by vm.editingSymbol.collectAsStateWithLifecycle()
    var markerEdit by remember { mutableStateOf(false) }
    if (markerEdit && symEdit != null) com.vibetoon.ui.MarkerEditDialog(vm) { markerEdit = false }
    // 0.5.3: слияние с символом или покадровым слоем - выбор вместо молчаливой потери анимации (MergePlan.Result.Guard)
    val mergeGuard by vm.mergeGuard.collectAsStateWithLifecycle()
    mergeGuard?.let { g -> MergeGuardDialog(g, onPick = { vm.resolveMergeGuard(it) }, onDismiss = { vm.dismissMergeGuard() }) }
    val bindPoseNow by vm.bindPose.collectAsStateWithLifecycle()
    val boneToolNow by vm.boneTool.collectAsStateWithLifecycle()
    val warpOn by vm.warpTool.collectAsStateWithLifecycle()
    // инструмент Warp активен только в режиме объектов
    androidx.compose.runtime.LaunchedEffect(tool, boneMode, mesh) { vm.setWarpTool(tool == ToolId.WARP.name && !boneMode && !mesh) }
    androidx.compose.runtime.LaunchedEffect(boneMode, mesh) { vm.setMeshMode(mesh && !boneMode) }
    val perspOn by vm.perspTool.collectAsStateWithLifecycle()
    val liqOn by vm.liquifyTool.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(tool, boneMode, mesh) { vm.setLiquifyTool(tool == ToolId.LIQUIFY.name && !boneMode && !mesh) }
    androidx.compose.runtime.LaunchedEffect(tool, boneMode, mesh) { vm.setPerspTool(tool == ToolId.PERSPECTIVE.name && !boneMode && !mesh) }
    val paintOn by vm.paintTool.collectAsStateWithLifecycle()
    // شخبط: لمن الرسام يختار الفرشاة أو الممحاة من الكود، الشريط يتبعه حتى ما يبقى إطار «التحويل» فوق الرسمة
    androidx.compose.runtime.LaunchedEffect(paintOn) {
        when (paintOn) {
            MainViewModel.PaintTool.BRUSH -> if (tool != ToolId.BRUSH.name) tool = ToolId.BRUSH.name
            MainViewModel.PaintTool.ERASER -> if (tool != ToolId.ERASER.name) tool = ToolId.ERASER.name
            else -> Unit
        }
    }
    // Пакет 12: повторный тап по активному инструменту прячет/показывает его панель настроек (у кисти и ластика - открывает набор кистей)
    var toolRowHidden by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(tool, boneMode, mesh) {
        vm.setPaintTool(
            if (boneMode || mesh) null else when (tool) {
                ToolId.BRUSH.name -> MainViewModel.PaintTool.BRUSH
                ToolId.ERASER.name -> MainViewModel.PaintTool.ERASER
                else -> null
            }
        )
    }
    androidx.compose.runtime.LaunchedEffect(color) { vm.setBrushColor(color.toInt()) }
    // растровые инструменты: заливка, пипетка, выделение, смазка, перо
    androidx.compose.runtime.LaunchedEffect(tool, boneMode, mesh) {
        vm.setRasterTool(
            if (boneMode || mesh) null else when (tool) {
                ToolId.FILL.name -> RasterTool.FILL
                ToolId.PIPETTE.name -> RasterTool.PIPETTE
                ToolId.SELECTION.name -> RasterTool.SELECT
                ToolId.SMUDGE.name -> RasterTool.SMUDGE
                ToolId.DEFORM.name -> RasterTool.DEFORM
                ToolId.PATH.name -> RasterTool.PATH
                ToolId.LASSO_FILL.name -> RasterTool.LASSO_FILL
                else -> null
            }
        )
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.pickedColor.collect { color = it } }
    val rasterOn by vm.rasterTool.collectAsStateWithLifecycle()
    val meshToolNow by vm.meshTool.collectAsStateWithLifecycle()
    val view = LocalView.current
    // Полный экран: прячутся панели самого VibeToon (верхняя, инструменты, таймлайн, правая), остаётся холст и кнопка выхода;
    // системными панелями Android управляет Immersive Sticky в MainActivity
    // 0.4.0: рисование поверх чистого холста - инструмент рисования на время режима, при выходе - прежний инструмент
    fun enterDraw() {
        if (drawOnFull) return
        if (mesh) mesh = false
        if (boneMode) vm.setBoneMode(false)
        toolBeforeDraw = tool
        tool = com.vibetoon.domain.ui.CleanDrawLayout.toolOnEnter(tool)
        drawOnFull = true
    }
    fun exitDraw() {
        if (!drawOnFull) return
        drawOnFull = false
        vm.closeBrushMenu()
        tool = com.vibetoon.domain.ui.CleanDrawLayout.restore(toolBeforeDraw, tool)
        toolBeforeDraw = null
    }
    fun toggleFullscreen() { if (full) exitDraw(); full = !full }
    // 0.4.0: урок «Рисование» сам открывает чистый холст и панель рисования на шагах про них (и закрывает, если открыл сам)
    val cleanCoach = Coach.session?.steps?.getOrNull(Coach.index)?.targets
    var cleanByCoach by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(cleanCoach) {
        val act = com.vibetoon.domain.tutorial.CoachMenuTargets.cleanAction(cleanCoach, cleanByCoach, drawOnFull) ?: return@LaunchedEffect
        val (wantFull, wantDraw) = act
        if (wantFull && !full) { full = true; cleanByCoach = true }
        if (wantDraw && !drawOnFull) { enterDraw(); cleanByCoach = true }
        if (!wantDraw && drawOnFull) exitDraw()
        if (!wantFull && full) full = false
        if (!wantFull) cleanByCoach = false
    }
    val boneSelectNow by vm.boneSelectMode.collectAsStateWithLifecycle()
    val toolTitle = when {
        boneMode -> when (boneToolNow) {
            BoneTool.ADD -> "Кости: добавить кость"
            BoneTool.LASSO -> if (boneSelectNow == com.vibetoon.domain.input.BoneSelectMode.POINT) "Кости: точечный выбор" else "Кости: лассо"
            else -> "Кости: двигать кости"
        }
        mesh -> "Сетка"
        else -> ToolId.valueOf(tool).title
    }

    CompositionLocalProvider(LocalStub provides stub) {
        Scaffold(
            snackbarHost = { SnackbarHost(snack) { data -> androidx.compose.material3.Snackbar { Text(data.visuals.message) } } },
            contentWindowInsets = WindowInsets(0),
            containerColor = MaterialTheme.colorScheme.background
        ) { pad ->
            // Edge-to-Edge: холст тянется на весь экран; от выреза камеры и системных панелей отступают только панели с кнопками
            // спринт 49: без клавиатуры (safeDrawing включал её - холст и панели схлопывались при каждом вводе числа)
            BoxWithConstraints(Modifier.padding(pad).fillMaxSize().windowInsetsPadding(WindowInsets.editorSafe.only(WindowInsetsSides.Vertical))) {
                // Спринт 60: класс окна - по короткой стороне и ориентации (EditorLayout), а не по ширине: телефон в ландшафте
                // больше не получает планшетную раскладку, в портрете инструменты - строкой под холстом
                val leftHanded = com.vibetoon.ui.theme.LocalAppSettings.current?.leftHanded == true
                // 0.3.9.1: класс окна - по полному размеру окна (место после отступов + сами отступы системных панелей):
                // панель задач Samsung, показанная открытым меню, больше не превращает планшет около 600 dp в «телефон»
                val dens = androidx.compose.ui.platform.LocalDensity.current
                val barInsets = WindowInsets.editorSafe.only(WindowInsetsSides.Vertical)
                val fullH = maxHeight.value + with(dens) { (barInsets.getTop(dens) + barInsets.getBottom(dens)).toDp().value }
                val phoneNow = com.vibetoon.domain.ui.EditorLayout.phoneClass(maxWidth.value, fullH, phoneClassState.value)
                androidx.compose.runtime.SideEffect { phoneClassState.value = phoneNow }
                val spec = remember(maxWidth, maxHeight, leftHanded, phoneNow) { com.vibetoon.domain.ui.EditorLayout.of(maxWidth.value, maxHeight.value, leftHanded, phoneOverride = phoneNow) }
                CompositionLocalProvider(LocalPhone provides spec.phone) {
                val wide = spec.wide
                val phone = spec.phone
                // на телефоне правая панель по умолчанию закрыта: холст получает всю ширину; 0.3.9.1: при возврате в
                // планшет (поворот, раздельный экран) панель снова такая, какой была
                androidx.compose.runtime.LaunchedEffect(phone) {
                    val (open, saved) = com.vibetoon.domain.ui.EditorLayout.sidePanelOnClassChange(phone, rightOpen, rightOpenBeforePhone)
                    rightOpen = open; rightOpenBeforePhone = saved
                }
                // 0.3.6: шаг урока про вкладки и ползунки «Свойств» сам открывает правую панель (вкладку выбирает пользователь)
                // 0.4.3: и на любом шаге с кнопкой правой панели («Свойства», ⊕, «Мультивыбор», «Непр.», «Пивот в центр»…):
                // на телефоне панель закрыта по умолчанию - урок открывает её сам и закрывает, если открыл сам, когда шаг сменился
                val sideStep = com.vibetoon.domain.tutorial.CoachMenuTargets.needsSidePanel(Coach.session?.steps?.getOrNull(Coach.index)?.targets)
                var sideByCoach by remember { mutableStateOf(false) }
                androidx.compose.runtime.LaunchedEffect(sideStep, Coach.session) {
                    if (Coach.session == null) { if (sideByCoach && phone) rightOpen = false; sideByCoach = false; return@LaunchedEffect }
                    when (com.vibetoon.domain.tutorial.CoachMenuTargets.openAction(sideStep, sideByCoach)) {
                        true -> if (!rightOpen) { rightOpen = true; sideByCoach = true }
                        false -> { rightOpen = false; sideByCoach = false }
                        null -> Unit
                    }
                }
                // Режим левши: Row ниже раскладывается справа налево, правая панель оказывается у левого края
                // Спринт 57: правая панель планшета - выезжающий слой поверх края (SidePanelSlide): место в строке занято
                // только у полностью открытой панели, холст отодвигается по тому же ходу - без серого поля и скачка таймлайна
                val sideOpen = rightOpen && !full && !phone
                val sideAtRight = com.vibetoon.domain.settings.SidePanelEdge.atRightEdge(leftHanded)
                val sideAtRightNow by androidx.compose.runtime.rememberUpdatedState(sideAtRight)
                val sideP = remember { androidx.compose.animation.core.Animatable(if (sideOpen) 1f else 0f) }
                val sideWidthGuess = with(androidx.compose.ui.platform.LocalDensity.current) { (if (wide) 320.dp else 236.dp).roundToPx() }
                val sidePx = remember { androidx.compose.runtime.mutableIntStateOf(sideWidthGuess) }
                val rowBounds = remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
                // чтение хода - только в производных состояниях и в фазе раскладки: EditorShell не перекомпонуется на каждом кадре
                val sideShown by remember { androidx.compose.runtime.derivedStateOf { sideP.value > 0.001f } }
                val sideSettled by remember { androidx.compose.runtime.derivedStateOf { sideP.value >= 0.999f } }
                // Спринт 42: GL-поверхность на всё окно редактора, размер не зависит от панелей. Холст вписывается в видимую
                // область между панелями (slotBounds); область меняется плавно (пружина без отскока), поэтому выезд/перетаскивание
                // таймлайна и правой панели - только равномерный масштаб и сдвиг холста, без сплющивания и скачков.
                val surfOrigin = remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
                val slotBounds = remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
                val tlDragging = remember { mutableStateOf(false) }
                val viewRect = remember { androidx.compose.animation.core.Animatable(androidx.compose.ui.geometry.Rect.Zero, androidx.compose.ui.geometry.Rect.VectorConverter) }
                val motionOn = com.vibetoon.ui.motion.LocalMotion.current.enabled
                androidx.compose.runtime.LaunchedEffect(sideOpen, motionOn) {
                    val target = if (sideOpen) 1f else 0f
                    if (!motionOn) sideP.snapTo(target) else sideP.animateTo(target, com.vibetoon.ui.motion.Motions.sidePanelSpec(opening = sideOpen))
                }
                androidx.compose.runtime.LaunchedEffect(motionOn) {
                    androidx.compose.runtime.snapshotFlow {
                        // спринт 57: холст не заходит под выезжающую правую панель
                        val b = slotBounds.value; val row = rowBounds.value
                        val (l, r) = com.vibetoon.domain.settings.SidePanelSlide.canvasSpan(b.left, b.right, row.left, row.right, sideP.value, sidePx.intValue, sideAtRightNow)
                        androidx.compose.ui.geometry.Rect(l, b.top, r, b.bottom).translate(-surfOrigin.value)
                    }.collectLatest { target ->
                        if (target.width < 1f || target.height < 1f) return@collectLatest
                        // первый размер и выключенные анимации («Плавные анимации интерфейса» / системный масштаб 0) - сразу
                        // спринт 57: пока едет правая панель, край холста идёт за ней кадр в кадр (тот же ход, без отставания пружины)
                        if (viewRect.value.width < 1f || !motionOn || sideP.isRunning) viewRect.snapTo(target)
                        else viewRect.animateTo(target, androidx.compose.animation.core.spring(
                            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                            stiffness = com.vibetoon.domain.settings.UiMotion.CANVAS_FIT_STIFFNESS))
                    }
                }
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    androidx.compose.runtime.snapshotFlow { Triple(viewRect.value, viewRect.isRunning || sideP.isRunning, tlDragging.value) }.collect { (r, running, dragging) ->
                        // спринт 57: выезд панели - тоже «движение»: рендерер рисует облегчённо и один точный кадр в конце
                        if (r.width >= 1f && r.height >= 1f) com.vibetoon.render.RenderHost.setViewRect(r.left, r.top, r.width, r.height, running || dragging)
                    }
                }
                // поверхность - самый нижний слой: всё, что рисуется после неё (панели), лежит поверх
                com.vibetoon.ui.EditorSurface(vm, Modifier.fillMaxSize().onGloballyPositioned { surfOrigin.value = it.positionInRoot() })
                // слой жестов и наложений ровно над видимой областью холста (те же координаты, что у рендерера)
                EditorCanvas(vm, Modifier
                    .offset { androidx.compose.ui.unit.IntOffset(viewRect.value.left.roundToInt(), viewRect.value.top.roundToInt()) }
                    .layout { m, _ ->
                        val w = viewRect.value.width.roundToInt().coerceAtLeast(0)
                        val h = viewRect.value.height.roundToInt().coerceAtLeast(0)
                        val pl = m.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
                        layout(w, h) { pl.place(0, 0) }
                    })
                // Спринт 42: зона свайпа и стрелка у того края, где живёт правая панель (у левши - у левого)
                val edgeAlign = if (com.vibetoon.domain.settings.SidePanelEdge.atRightEdge(leftHanded)) Alignment.CenterEnd else Alignment.CenterStart
                val swipePx = with(androidx.compose.ui.platform.LocalDensity.current) { com.vibetoon.domain.settings.UiMotion.EDGE_SWIPE_DP.dp.toPx() }
                if (com.vibetoon.domain.settings.SidePanelEdge.showClosedHint(rightOpen, full)) Box(
                    Modifier.align(edgeAlign).zIndex(10f).width(if (phone) 28.dp else 36.dp).height(200.dp)   // поверх холста; зона исключена из системного жеста «Назад» (макс. 200 dp высоты)
                        .systemGestureExclusion()
                        .pointerInput(leftHanded, swipePx) {
                            var sum = 0f
                            // панель начинает выезжать, как только палец ушёл от края на 24 dp - не дожидаясь отпускания
                            detectHorizontalDragGestures(onDragStart = { sum = 0f }) { c, d ->
                                c.consume(); sum += d
                                if (!rightOpen && com.vibetoon.domain.settings.SidePanelEdge.opens(sum, swipePx, leftHanded)) rightOpen = true
                            }
                        },
                    contentAlignment = edgeAlign
                ) {
                    val hintShown = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
                    androidx.compose.animation.AnimatedVisibility(
                        visibleState = hintShown,
                        enter = com.vibetoon.ui.motion.Motions.hintEnter(),
                        exit = com.vibetoon.ui.motion.Motions.hintExit()
                    ) {
                        EdgeHandle(open = false, leftHanded = leftHanded, phone = phone) { rightOpen = true }
                    }
                }
                val tallScreen = !spec.modesInTopBar
                val maxHdp = maxHeight.value
                val maxWdp = maxWidth.value   // 0.4.0: размеры области редактора для раскладки рисования поверх холста
                // спринт 60: высота таймлайна по классу окна; холсту всегда остаётся не меньше 30 % высоты (EditorLayout)
                val timelineH = com.vibetoon.domain.ui.EditorLayout.timelineHeight(spec, maxHdp, userTimelineDp).dp
                val tlRange = com.vibetoon.domain.ui.EditorLayout.timelineDragRange(spec)
                // выбор инструмента - один для колонки у края и для строки под холстом (телефон в портрете)
                val pickTool: (ToolId) -> Unit = pick@{ t ->
                    val again = tool == t.name && !boneMode && !mesh
                    if (again && t != ToolId.TEXT) {
                        if (t == ToolId.BRUSH || t == ToolId.ERASER) { toolRowHidden = false; vm.toggleBrushMenu() }
                        else if (t in TOOLS_WITH_ROW) {
                            toolRowHidden = !toolRowHidden
                            vm.showMessage(if (toolRowHidden) "Панель инструмента скрыта: тап по нему ещё раз вернёт её" else "Панель инструмента показана")
                        }
                        return@pick
                    }
                    toolRowHidden = false
                    when (t) {
                        ToolId.TEXT -> add.text()
                        ToolId.TRANSFORM, ToolId.WARP, ToolId.PERSPECTIVE, ToolId.LIQUIFY, ToolId.BRUSH, ToolId.ERASER,
                        ToolId.FILL, ToolId.LASSO_FILL, ToolId.PIPETTE, ToolId.SELECTION, ToolId.SMUDGE, ToolId.DEFORM, ToolId.PATH -> tool = t.name
                        else -> {
                            tool = t.name
                            if (again && t in BRUSH_LIKE) stub("Настройки инструмента «${t.title}»") else stub("Инструмент «${t.title}»")
                        }
                    }
                }
                Column(Modifier.fillMaxSize()) {
                    // Спринт 31: при входе/выходе из полного экрана панели уезжают и возвращаются плавно (только сдвиг и прозрачность)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = !full,
                        enter = com.vibetoon.ui.motion.Motions.barEnter(fromTop = true),
                        exit = com.vibetoon.ui.motion.Motions.barExit(toTop = true)
                    ) {
                        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).opaqueToCanvas()) {   // спринт 42: непрозрачно поверх GL-поверхности
                            TopBar(
                                vm, wide, spec.compactHeader, onBack, add, onExport,
                                rightOpen = rightOpen, onToggleRight = { rightOpen = !rightOpen },
                                onSettings = { showSettings = true }, onFullscreen = ::toggleFullscreen,
                                modes = !tallScreen,   // на низком экране режимы живут в верхней строке
                                mesh = mesh, onMesh = { mesh = it }
                            )
                            if (tallScreen) ModeBar(vm, mesh) { mesh = it }
                        }
                    }
                    // Режим левши: Row раскладывается справа налево (панель инструментов справа, слои слева), содержимое каждой части остаётся обычным
                    Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { c -> rowBounds.value = androidx.compose.ui.geometry.Rect(c.positionInRoot(), c.size.toSize()) }) {
                    CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides (if (leftHanded) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr)) {
                    Row(Modifier.fillMaxSize()) {
                        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) { if (!spec.toolbarBottom) androidx.compose.animation.AnimatedVisibility(
                            visible = !full,
                            enter = com.vibetoon.ui.motion.Motions.panelEnter(fromEnd = leftHanded),
                            exit = com.vibetoon.ui.motion.Motions.panelExit(toEnd = leftHanded)
                        ) { Box(Modifier.fillMaxHeight().background(MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp)).opaqueToCanvas().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))) { LeftToolbar(
                            tool, spec.railDp, boneMode, mesh, boneToolNow, meshToolNow, vm,
                            onPick = pickTool
                        ) } } }
                        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                            Box(Modifier.weight(1f).fillMaxWidth()) {
                                // спринт 42: видимая область холста (сам холст и слой жестов - ниже по z, на всё окно)
                                Box(Modifier.matchParentSize().onGloballyPositioned { c ->
                                    slotBounds.value = androidx.compose.ui.geometry.Rect(c.positionInRoot(), c.size.toSize())
                                })
                                // спринт 42: язычок «>» у открытой правой панели (только планшет): тап или свайп к краю закрывает её
                                // спринт 57: язычок - когда панель встала (во время выезда край колонки ещё у края экрана)
                                if (com.vibetoon.domain.settings.SidePanelEdge.showOpenTab(phone, rightOpen, full) && sideSettled) Box(
                                    Modifier.align(if (com.vibetoon.domain.settings.SidePanelEdge.atRightEdge(leftHanded)) Alignment.CenterEnd else Alignment.CenterStart)
                                        .pointerInput(leftHanded, swipePx) {
                                            var sum = 0f
                                            detectHorizontalDragGestures(onDragStart = { sum = 0f }) { c, d ->
                                                c.consume(); sum += d
                                                if (rightOpen && com.vibetoon.domain.settings.SidePanelEdge.closes(sum, swipePx, leftHanded)) rightOpen = false
                                            }
                                        }
                                ) { EdgeHandle(open = true, leftHanded = leftHanded, phone = false) { rightOpen = false } }
                                val markerPanel by vm.markerPanel.collectAsStateWithLifecycle()
                                androidx.compose.animation.AnimatedVisibility(visible = markerPanel != null && !full, enter = com.vibetoon.ui.motion.Motions.popEnter(), exit = com.vibetoon.ui.motion.Motions.popExit()) {
                                    val last = remember { mutableStateOf(markerPanel) }
                                    if (markerPanel != null) last.value = markerPanel
                                    last.value?.let { mid -> com.vibetoon.ui.MarkerPanel(vm, mid) { vm.closeMarkerPanel() } }
                                }
                                // индикатор текущего инструмента; спринт 60: подпись сокращается по классу окна, в портрете телефона -
                                // внизу у строки инструментов (сверху живут панели инструментов), никогда не по центру холста
                                if (!full) Surface(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f), shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.align(if (spec.toolbarBottom) Alignment.BottomEnd else Alignment.TopEnd).padding(6.dp).canvasTopBand("toollabel")
                                ) { Text(com.vibetoon.domain.ui.EditorLayout.shortLabel(com.vibetoon.ui.i18n.L(toolTitle), spec.labelMaxChars), fontSize = if (phone) 11.sp else 12.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = if (phone) 8.dp else 10.dp, vertical = 2.dp)) }
                                // 0.4.0: поверх холста - панель рисования (тот же движок: кисти, лассо-заливка, симметрия, слои, отмена)
                                if (drawOn) CleanDrawOverlay(
                                    vm, tool, color, drawSimple, onSimplified = { drawSimple = it },
                                    onTool = { t -> toolRowHidden = false; tool = t.name },
                                    onText = { add.text() },
                                    onColor = { openColor() },
                                    onExit = ::exitDraw,
                                    toolSettings = {
                                        when {
                                            paintOn != null -> PaintToolRow(vm, com.vibetoon.domain.ui.ColorWindow.showOnTopBar(colorDetached)) { openColor() }
                                            rasterOn != null -> RasterToolRow(vm, rasterOn, color) { openColor() }
                                            else -> Text("У этого инструмента нет настроек: жесты - прямо на холсте", fontSize = 12.sp, modifier = Modifier.padding(8.dp))
                                        }
                                    },
                                    // 0.4.1: крупная панель слоёв в стиле ibisPaint (обычная вкладка «Слои» - в редакторе)
                                    layers = { tablet -> CleanLayersPanel(vm, tablet) }
                                )
                                if (full) IconButton(
                                    onClick = ::toggleFullscreen,
                                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(40.dp).coachTarget("clean:fullexit").canvasTopBand("corner:exit")
                                        .clip(CircleShape).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f))
                                ) { Icon(Icons.Default.FullscreenExit, com.vibetoon.ui.i18n.L("Выйти из полного экрана")) }
                                // 0.4.0: круглая кнопка кисти - в том же стиле слева от выхода: включает и выключает рисование поверх холста
                                if (full) RoundButton(
                                    Icons.Default.Brush, if (drawOn) "Закончить рисование" else "Рисовать поверх холста", com.vibetoon.domain.ui.CleanDrawLayout.CORNER_BUTTON_DP,
                                    active = drawOn,
                                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = (com.vibetoon.domain.ui.CleanDrawLayout.EDGE_DP + com.vibetoon.domain.ui.CleanDrawLayout.CORNER_BUTTON_DP + com.vibetoon.domain.ui.CleanDrawLayout.GAP_DP).dp).coachTarget("clean:draw").canvasTopBand("corner:draw")
                                ) { if (drawOn) exitDraw() else enterDraw() }
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = warpOn && !full && !toolRowHidden, modifier = Modifier.align(Alignment.TopStart),
                                    enter = com.vibetoon.ui.motion.Motions.toolbarEnter(),
                                    exit = com.vibetoon.ui.motion.Motions.toolbarExit()
                                ) {
                                    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), shape = RoundedCornerShape(16.dp), modifier = Modifier.padding(6.dp).canvasTopBand("toolrow1")) { WarpToolRow(vm) }
                                }
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = liqOn && !full && !toolRowHidden, modifier = Modifier.align(Alignment.TopStart),
                                    enter = com.vibetoon.ui.motion.Motions.toolbarEnter(),
                                    exit = com.vibetoon.ui.motion.Motions.toolbarExit()
                                ) {
                                    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), shape = RoundedCornerShape(16.dp), modifier = Modifier.padding(6.dp).canvasTopBand("toolrow2")) { LiquifyToolRow(vm) }
                                }
                                val brushMenuOpen by vm.brushMenu.collectAsStateWithLifecycle()
                                // 0.3.2: урок «Своя кисть» сам открывает меню кистей на шаге с «⋮» (кисть выбрана)
                                val brushCoach = Coach.session?.steps?.getOrNull(Coach.index)?.targets
                                androidx.compose.runtime.LaunchedEffect(brushCoach, paintOn) {
                                    if (com.vibetoon.domain.tutorial.CoachMenuTargets.needsBrushMenu(brushCoach)) {
                                        if (paintOn == null) tool = ToolId.BRUSH.name   // шаг «Кисть» пропущен - кисть включает урок
                                        else vm.openBrushMenu()
                                    } else if (com.vibetoon.domain.tutorial.CoachMenuTargets.needsPaintRow(brushCoach) && paintOn == null) {
                                        tool = ToolId.BRUSH.name   // 0.3.4: урок «Рисование» - шаг про панель кисти (симметрия, направляющие)
                                    }
                                }
                                // 0.4.6: урок «Векторы» сам выбирает (или создаёт) векторный слой и включает кисть или перо; урок
                                // «Рисование» на шаге про градиент сам включает градиент, чтобы его строка настроек была видна
                                androidx.compose.runtime.LaunchedEffect(brushCoach) {
                                    val vecTool = com.vibetoon.domain.tutorial.CoachMenuTargets.vectorToolFor(brushCoach)
                                    if (vecTool != null) {
                                        vm.coachVectorLayer()
                                        tool = if (vecTool == com.vibetoon.domain.tutorial.CoachMenuTargets.VectorTool.PEN) ToolId.PATH.name else ToolId.BRUSH.name
                                        if (brushCoach?.contains("vec:brush") == true) vm.setVecKind(com.vibetoon.domain.vector.VecKind.PATH)
                                    }
                                    if (com.vibetoon.domain.tutorial.CoachMenuTargets.needsPaintGradient(brushCoach) && !vm.gradientMode.value) {
                                        tool = ToolId.BRUSH.name; vm.setPaintTool(MainViewModel.PaintTool.BRUSH); vm.toggleGradient()
                                    }
                                }
                                // спринт 39: файлы кистей - лаунчеры живут вне Popup, чтобы результат выбора файла не терялся
                                // 0.5.6 (дополнение): файл - пакет .vtbrush, как в конструкторе (старые .json по-прежнему читаются)
                                val brushesOut = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip")) { uri -> if (uri != null) vm.exportBrushesTo(uri) }
                                val brushesIn = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.importBrushesFrom(uri) }
                                // 0.5.6 (дополнение): «Импорт кистей…»/«Экспорт кистей…» меню ⋮ спрашивают способ - файл .vtbrush или QR-код
                                var brushImportChoice by remember { mutableStateOf(false) }
                                var brushExportChoice by remember { mutableStateOf(false) }
                                var brushQrIn by remember { mutableStateOf(false) }
                                var brushQrOut by remember { mutableStateOf(false) }
                                var brushQrShot by remember { mutableStateOf<android.net.Uri?>(null) }
                                val brushQrImage = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.importBrushQrFrom(uri) }
                                val brushQrCamera = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicture()) { ok ->
                                    val shot = brushQrShot
                                    if (ok && shot != null) vm.importBrushQrFrom(shot)
                                }
                                if (brushImportChoice) BrushImportChoiceDialog(
                                    onFile = { brushesIn.launch(arrayOf("application/zip", "application/json", "text/plain", "application/octet-stream")) },
                                    onQr = { brushQrIn = true },
                                    onDismiss = { brushImportChoice = false }
                                )
                                if (brushExportChoice) BrushExportChoiceDialog(
                                    onFile = { brushesOut.launch("vibetoon-brushes.vtbrush") },
                                    onAll = null,
                                    onQr = { brushQrOut = true },
                                    onDismiss = { brushExportChoice = false }
                                )
                                if (brushQrIn) BrushQrImportDialog(
                                    onCamera = {
                                        brushQrIn = false
                                        runCatching { vm.qrCaptureUri().also { brushQrShot = it; brushQrCamera.launch(it) } }
                                            .onFailure { brushQrImage.launch(arrayOf("image/*")) }   // камеры нет - выбор картинки
                                    },
                                    onImage = { brushQrIn = false; brushQrImage.launch(arrayOf("image/*")) },
                                    onDismiss = { brushQrIn = false }
                                )
                                // 0.5.7: импорт из меню ⋮ (конструктор закрыт) - «Читаю…» и ошибка в окне импорта, а не строкой на
                                // холсте; при открытом конструкторе то же окно показывает он сам (поверх своего окна)
                                val studioOpenNow by vm.brushStudio.collectAsStateWithLifecycle()
                                val brushImportStatus by vm.brushImportStatus.collectAsStateWithLifecycle()
                                if (!studioOpenNow) brushImportStatus?.let { st ->
                                    BrushImportStatusDialog(st,
                                        onRetry = { vm.dismissBrushImportStatus(); if (st.qr) brushQrIn = true else brushesIn.launch(arrayOf("application/zip", "application/json", "text/plain", "application/octet-stream")) },
                                        onDismiss = vm::dismissBrushImportStatus,
                                        onRegion = vm::decodeBrushQrRegion)
                                }
                                // 0.4.8: кисть из QR без текстуры - окно с объяснением и при импорте из меню ⋮
                                val brushQrNotice by vm.brushQrNotice.collectAsStateWithLifecycle()
                                if (!studioOpenNow) brushQrNotice?.let { msg ->
                                    com.vibetoon.ui.motion.AlertDialog(
                                        onDismissRequest = vm::dismissBrushQrNotice,
                                        title = { Text("Кисть без текстуры") },
                                        text = { Text(msg, fontSize = 13.sp) },
                                        confirmButton = { TextButton(vm::dismissBrushQrNotice) { Text("Понятно") } }
                                    )
                                }
                                if (brushQrOut) {
                                    val enc = remember { vm.currentBrushQr() }
                                    BrushQrDialog(vm, vm.currentBrushTitle(), enc, onDismiss = { brushQrOut = false })
                                }
                                if (brushMenuOpen && paintOn != null && (!full || drawOn) && !boneMode && !mesh) {
                                    // Popup не обрезается холстом: на низком экране список кистей виден целиком
                                    val off = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.unit.IntOffset(6.dp.roundToPx(), 56.dp.roundToPx()) }
                                    androidx.compose.ui.window.Popup(
                                        alignment = Alignment.TopStart, offset = off,
                                        onDismissRequest = { vm.closeBrushMenu() },
                                        properties = androidx.compose.ui.window.PopupProperties(focusable = true)
                                    ) {
                                        val enter = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
                                        androidx.compose.animation.AnimatedVisibility(
                                            visibleState = enter,
                                            enter = com.vibetoon.ui.motion.Motions.panelEnter(fromEnd = false)
                                        ) { BrushMenu(vm, onImport = { vm.closeBrushMenu(); brushImportChoice = true }, onExport = { vm.closeBrushMenu(); brushExportChoice = true }) }
                                    }
                                }
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = paintOn != null && !full && !boneMode && !mesh && !toolRowHidden, modifier = Modifier.align(Alignment.TopStart),
                                    enter = com.vibetoon.ui.motion.Motions.toolbarEnter(),
                                    exit = com.vibetoon.ui.motion.Motions.toolbarExit()
                                ) {
                                    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), shape = RoundedCornerShape(16.dp), modifier = Modifier.padding(6.dp).canvasTopBand("toolrow3")) { PaintToolRow(vm, com.vibetoon.domain.ui.ColorWindow.showOnTopBar(colorDetached)) { openColor() } }
                                }
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = perspOn && !full && !toolRowHidden, modifier = Modifier.align(Alignment.TopStart),
                                    enter = com.vibetoon.ui.motion.Motions.toolbarEnter(),
                                    exit = com.vibetoon.ui.motion.Motions.toolbarExit()
                                ) {
                                    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), shape = RoundedCornerShape(16.dp), modifier = Modifier.padding(6.dp).canvasTopBand("toolrow4")) { PerspToolRow(vm) }
                                }
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = mesh && !boneMode && !full, modifier = Modifier.align(Alignment.TopStart),
                                    enter = com.vibetoon.ui.motion.Motions.toolbarEnter(),
                                    exit = com.vibetoon.ui.motion.Motions.toolbarExit()
                                ) {
                                    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), shape = RoundedCornerShape(16.dp), modifier = Modifier.padding(6.dp).canvasTopBand("toolrow5")) { MeshToolRow(vm) }
                                }
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = boneMode && !full, modifier = Modifier.align(Alignment.TopStart),
                                    enter = com.vibetoon.ui.motion.Motions.toolbarEnter(),
                                    exit = com.vibetoon.ui.motion.Motions.toolbarExit()
                                ) {
                                    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), shape = RoundedCornerShape(16.dp), modifier = Modifier.padding(6.dp).canvasTopBand("toolrow6")) { BoneToolRow(vm) }
                                }
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = rasterOn != null && !full && !boneMode && !mesh && !toolRowHidden, modifier = Modifier.align(Alignment.TopStart),
                                    enter = com.vibetoon.ui.motion.Motions.toolbarEnter(),
                                    exit = com.vibetoon.ui.motion.Motions.toolbarExit()
                                ) {
                                    val shown = remember { mutableStateOf(rasterOn) }
                                    if (rasterOn != null) shown.value = rasterOn
                                    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), shape = RoundedCornerShape(16.dp), modifier = Modifier.padding(6.dp).canvasTopBand("toolrow7")) {
                                        RasterToolRow(vm, shown.value, color) { openColor() }   // 0.7.4: кружок цвета у «Заливки» и «Лассо-заливки»
                                    }
                                }
                                symEdit?.let { sid ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f),
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.align(Alignment.TopCenter).padding(6.dp).canvasTopBand("symbol")
                                    ) {
                                        Row(Modifier.padding(horizontal = 10.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                            // спринт 60: на телефоне - короткие подписи, длинное имя символа сокращается
                                            androidx.compose.material3.TextButton(onClick = { vm.exitSymbol() }) { Text(if (phone) "◀" else "◀ На главную сцену", maxLines = 1, softWrap = false) }
                                            Text("Символ: ${com.vibetoon.domain.ui.EditorLayout.shortLabel(vm.symbolName(sid), spec.labelMaxChars)}", fontSize = 13.sp, maxLines = 1, softWrap = false)
                                            androidx.compose.material3.TextButton(onClick = { markerEdit = true }) { Text("Маркеры", maxLines = 1, softWrap = false) }
                                        }
                                    }
                                }
                                // 0.4.0: при рисовании поверх холста строка состояния - над нижней панелью и ползунками
                                val statusBottom = if (drawOn) com.vibetoon.domain.ui.CleanDrawLayout.of(maxWdp, maxHdp, drawSimple).bottomReserveDp + 6f else 6f
                                Box(Modifier.align(Alignment.BottomStart).padding(start = 6.dp, top = 6.dp, end = 6.dp, bottom = statusBottom.dp)) {
                                    StatusLine(vm)
                                }
                                // 0.8.22: открепленный круг цвета - плавающее окно поверх холста (выше панелей инструментов)
                                if (colorDetached) com.vibetoon.ui.ColorWindowOverlay(
                                    frame = colorFrame, color = color,
                                    onFrame = { colorFrame = it },
                                    onColor = { color = it },
                                    onEyedropper = { tool = ToolId.PIPETTE.name; vm.showMessage("Пипетка: ведите по холсту, отпустите - цвет взят") },
                                    onClose = { colorDetached = false }
                                )
                            }
                            // спринт 60: телефон в портрете - инструменты строкой под холстом (холст получает всю ширину)
                            if (spec.toolbarBottom) androidx.compose.animation.AnimatedVisibility(
                                visible = !full,
                                enter = com.vibetoon.ui.motion.Motions.barEnter(fromTop = false),
                                exit = com.vibetoon.ui.motion.Motions.barExit(toTop = false)
                            ) {
                                Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).opaqueToCanvas()) {
                                    // первой - кнопка панели «Слои / свойства / референс» (на телефоне панель выезжает поверх холста и сворачивается)
                                    BottomToolStrip(listOf(RailItem(Icons.Default.Layers, "Слои", rightOpen, dividerAfter = true) { rightOpen = !rightOpen }) +
                                        railItems(tool, boneMode, mesh, boneToolNow, meshToolNow, vm, pickTool), spec)
                                }
                            }
                            // хват на верхней границе таймлайна: тянуть вверх/вниз - меняет высоту панели
                            // Спринт 31: таймлайн уезжает вниз при полном экране и возвращается плавно
                            androidx.compose.animation.AnimatedVisibility(
                                visible = !full,
                                enter = com.vibetoon.ui.motion.Motions.barEnter(fromTop = false),
                                exit = com.vibetoon.ui.motion.Motions.barExit(toTop = false)
                            ) { Column(Modifier.liftAboveKeyboard().fillMaxWidth().background(MaterialTheme.colorScheme.background).opaqueToCanvas()) {   // спринт 42: непрозрачно поверх GL-поверхности; спринт 49: над клавиатурой, пока в нём ввод
                                if (timelineOpen) {
                                    val density = androidx.compose.ui.platform.LocalDensity.current
                                    Box(
                                        Modifier.fillMaxWidth().height(18.dp)
                                            .background(MaterialTheme.colorScheme.surface)
                                            .pointerInput(Unit) {
                                                detectVerticalDragGestures(
                                                    onDragStart = { tlDragging.value = true },
                                                    onDragEnd = { tlDragging.value = false },
                                                    onDragCancel = { tlDragging.value = false }
                                                ) { change, dy ->
                                                    change.consume()
                                                    val cur = if (userTimelineDp > 0f) userTimelineDp else timelineH.value
                                                    userTimelineDp = (cur - dy / density.density).coerceIn(tlRange.start, tlRange.endInclusive)
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(Modifier.width(44.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.outline))
                                    }
                                }
                                TimelinePanel(
                                    vm,
                                    modifier = if (timelineOpen) Modifier.height(timelineH) else Modifier,
                                    fill = true, collapsed = !timelineOpen,
                                    onToggleCollapse = { timelineOpen = !timelineOpen }
                                )
                            } }
                        } }
                        // спринт 57: место панели в строке - только у полностью открытой панели (под ней, невидимо)
                        if (sideOpen && sideSettled) {
                            val slotW = with(androidx.compose.ui.platform.LocalDensity.current) { sidePx.intValue.toDp() }
                            androidx.compose.foundation.layout.Spacer(Modifier.width(slotW).fillMaxHeight())
                        }
                    } }
                    // спринт 57: сама панель - слой поверх края строки; сдвиг читается в фазе раскладки (без перекомпоновки)
                    if (sideOpen || sideShown) Box(
                        Modifier.align(if (sideAtRight) androidx.compose.ui.AbsoluteAlignment.CenterRight else androidx.compose.ui.AbsoluteAlignment.CenterLeft)
                            .fillMaxHeight()
                            .offset { androidx.compose.ui.unit.IntOffset(com.vibetoon.domain.settings.SidePanelSlide.offsetPx(sideP.value, sidePx.intValue, sideAtRight), 0) }
                            .onSizeChanged { sz -> if (sz.width > 0) sidePx.intValue = sz.width }
                    ) {
                        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                            Box(Modifier.fillMaxHeight().background(MaterialTheme.colorScheme.background).opaqueToCanvas().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))) { RightPanel(
                                vm, add, color, { openColor() }, { rightOpen = false },
                                Modifier.width(if (wide) 320.dp else 236.dp).fillMaxHeight()
                            ) }
                        }
                    }
                    }
                }
                // телефон: правая панель выезжает поверх холста и закрывается кнопкой в её шапке или в верхней панели
                // тап по холсту рядом с панелью закрывает её
                if (phone && rightOpen && !full) Box(
                    Modifier.fillMaxSize().padding(top = 48.dp).pointerInput(Unit) { detectTapGestures { rightOpen = false } }
                )
                // спринт 42: в режиме левши панель телефона выезжает от левого края (как и на планшете)
                if (phone) androidx.compose.animation.AnimatedVisibility(
                    visible = rightOpen && !full,
                    modifier = Modifier.align(if (leftHanded) Alignment.BottomStart else Alignment.BottomEnd).padding(top = 48.dp),
                    enter = com.vibetoon.ui.motion.Motions.sidePanelEnter(fromEnd = !leftHanded),
                    exit = com.vibetoon.ui.motion.Motions.sidePanelExit(toEnd = !leftHanded)
                ) {
                    Surface(shadowElevation = 12.dp, tonalElevation = 3.dp,
                        shape = if (leftHanded) RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp) else RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)) {
                        RightPanel(
                            vm, add, color, { openColor() }, { rightOpen = false },
                            Modifier.width(spec.sidePanelDp.dp).fillMaxHeight()   // спринт 60: ширина по классу окна (в ландшафте телефона - не больше 42 %)
                        )
                    }
                }
                }
            }
        }
    }
    if (showSettings) SettingsDialog(vm) { showSettings = false }
    // 0.3.0: конструктор своих кистей (из меню кистей «⋮» и из Настроек → Инструменты)
    val brushStudioOpen by vm.brushStudio.collectAsStateWithLifecycle()
    // 0.3.2: урок «Своя кисть» открывает конструктор на шагах про него и закрывает, если открыл сам, при возврате назад
    val studioCoach = Coach.session?.steps?.getOrNull(Coach.index)?.targets
    var studioByCoach by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(studioCoach) {
        val need = studioCoach?.any { com.vibetoon.domain.ui.StudioLayout.inStudio(it) } == true
        if (need && !vm.brushStudio.value) { vm.openBrushStudio(); studioByCoach = true }
        else if (!need && studioByCoach) {
            // урок закончился - конструктор остаётся открытым: в нём можно продолжать
            if (Coach.session != null && vm.brushStudio.value) vm.closeBrushStudio()
            studioByCoach = false
        }
    }
    if (brushStudioOpen) BrushStudioDialog(vm)
    com.vibetoon.ui.timeline.DuplicateAnimationDialog(vm)   // спринт 51: дубль слоя с ключами - с анимацией или без
    if (showColor) com.vibetoon.ui.inspector.ColorPickerDialog(
        initial = color, onColor = { color = it }, onEyedropper = { showColor = false; tool = ToolId.PIPETTE.name; vm.showMessage("Пипетка: ведите по холсту, отпустите - цвет взят") }, onDismiss = { showColor = false },
        onDetach = { showColor = false; colorDetached = true; colorFrame = colorFrame?.copy(hidden = false) }
    )
}

/**
 * Спринт 42: панели лежат поверх слоя жестов холста. Пустое место панели (фон) тоже считается попаданием, поэтому касание
 * не проваливается на холст под ней, пока видимая область холста догоняет панель. Ничего не потребляет.
 */
private fun Modifier.opaqueToCanvas(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent() }
}

/**
 * Спринт 42: маленький полупрозрачный язычок со стрелкой у края правой панели. Закрытая панель - «<» у края экрана
 * (тап/свайп открывает), открытая (планшет) - «>» у её внутренней границы (тап/свайп закрывает). В режиме левши всё
 * зеркально. На телефоне язычок меньше, чтобы не загромождать экран.
 */
@Composable
private fun EdgeHandle(open: Boolean, leftHanded: Boolean, phone: Boolean, onClick: () -> Unit) {
    val atRight = com.vibetoon.domain.settings.SidePanelEdge.atRightEdge(leftHanded)
    // закрытая: язычок прижат к краю экрана; открытая: к границе панели с той же стороны - скругление со стороны холста
    val shape = if (atRight) RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp) else RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp)
    val label = if (open) L("Скрыть панель") else L("Показать панель")
    Box(
        Modifier.width(com.vibetoon.domain.settings.SidePanelEdge.hintWidthDp(phone).dp)
            .height(com.vibetoon.domain.settings.SidePanelEdge.hintHeightDp(phone).dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = if (phone) 0.45f else 0.55f))
            .clickable(onClickLabel = label) { onClick() }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            if (com.vibetoon.domain.settings.SidePanelEdge.arrowPointsLeft(open, leftHanded)) Icons.Default.ChevronLeft else Icons.Default.ChevronRight,
            null, Modifier.size(if (phone) 12.dp else 14.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
    }
}

// ---------------------------------------------------------------- верхняя панель

/** Рамка находится в том же Popup и layout, что и пункт меню: скролл/поворот не меняет её систему координат. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CoachMenuItem(label: String, highlight: Boolean, trailing: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    val requester = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    androidx.compose.runtime.DisposableEffect(highlight) {
        onDispose { if (highlight) Coach.popupTargetVisible = false }
    }
    androidx.compose.runtime.LaunchedEffect(highlight) {
        if (highlight) {
            kotlinx.coroutines.delay(150) // дождаться измерения и открытия Popup
            requester.bringIntoView()
        }
    }
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "popup-coach")
    val alpha by transition.animateFloat(0.55f, 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(900), androidx.compose.animation.core.RepeatMode.Reverse), label = "popup-coach-alpha")
    DropdownMenuItem(
        text = { Text(label) }, onClick = onClick,
        trailingIcon = trailing?.let { ic -> { Icon(ic, null) } },   // 0.8.4: галочка переключателя («Границы кадра»)
        modifier = Modifier.bringIntoViewRequester(requester).onGloballyPositioned { coordinates ->
            if (highlight) {
                val r = coordinates.boundsInWindow()
                Coach.popupTargetVisible = r.width > 0f && r.height > 0f
            }
        }.then(if (highlight) Modifier.border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = alpha), RoundedCornerShape(6.dp)) else Modifier)
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopBar(
    vm: MainViewModel, wide: Boolean, compact: Boolean, onBack: () -> Unit, add: AddActions, onExport: () -> Unit,
    rightOpen: Boolean, onToggleRight: () -> Unit, onSettings: () -> Unit, onFullscreen: () -> Unit, modes: Boolean,
    mesh: Boolean, onMesh: (Boolean) -> Unit
) {
    val stub = LocalStub.current
    val name by vm.projectName.collectAsStateWithLifecycle()
    val canUndo by vm.canUndo.collectAsStateWithLifecycle()
    val canRedo by vm.canRedo.collectAsStateWithLifecycle()
    val playing by vm.playing.collectAsStateWithLifecycle()
    val fxOn by vm.fx.collectAsStateWithLifecycle()
    var actions by remember { mutableStateOf(false) }
    val coachTarget = Coach.session?.steps?.getOrNull(Coach.index)?.target
    // спринт 57: урок открывает меню «Действия» на шаге с его пунктом и закрывает, когда шаг сменился
    var coachMenu by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(coachTarget) {
        when (com.vibetoon.domain.tutorial.CoachMenuTargets.menuAction(coachTarget, coachMenu)) {
            true -> { actions = true; coachMenu = true }
            false -> { actions = false; coachMenu = false }
            null -> Unit
        }
    }
    var more by remember { mutableStateOf(false) }

    val refocus = com.vibetoon.ui.theme.LocalAppSettings.current?.refocusButton == true
    val barFade = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp)
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
        // спринт 61: правая группа кнопок - полоса с прокруткой (ActionBarLayout): на узком телефоне кнопки не сжимаются,
        // имя проекта получает не меньше 96 dp и сокращается «…»
        val leftButtons = if (compact) 2 else 3
        val rightButtons = (if (refocus) 1 else 0) + 4 + (if (compact) 1 else 2) + (if (wide) 3 else 1)   // спринт 62: + «Очистить слой»   // кнопка Export с подписью - как две
        val plan = com.vibetoon.domain.ui.ActionBarLayout.plan(maxWidth.value - 8f - leftButtons * 42f, rightButtons, hasTitle = true, leftHanded = false, buttonDp = 42f)
        Row(
            Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            BarIcon(Icons.Default.ArrowBack, "Проекты", onClick = onBack)
            var showLibrary by remember { mutableStateOf(false) }
            // спринт 60: компактная шапка (телефон) - библиотека в меню «Ещё», чтобы кнопки не наезжали друг на друга
            if (!compact) BarIcon(Icons.Default.PhotoLibrary, "Библиотека") { showLibrary = true }
            if (showLibrary) AssetLibraryDialog(vm) { showLibrary = false }
            Box {
                BarIcon(Icons.Default.Menu, "Действия") { actions = true }
                DropdownMenu(expanded = actions, onDismissRequest = { actions = false }) {
                    DropdownMenuItem(text = { Text("Экспорт…") }, onClick = { actions = false; onExport() })
                    CoachMenuItem("Настройки", highlight = coachTarget == "Настройки") { actions = false; onSettings() }   // 0.4.3: цель урока «Ключи и траектория»
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("PSD-файл") }, onClick = { actions = false; add.psd() })
                    DropdownMenuItem(text = { Text("PSD в текущий проект") }, onClick = { actions = false; add.psdInsert() })
                    CoachMenuItem("SVG в текущий проект (векторные слои)", highlight = coachTarget == "SVG в текущий проект (векторные слои)") { actions = false; add.svgInsert() }   // 0.4.6: цель урока «Векторы»
                    DropdownMenuItem(text = { Text("Изображение (PNG, JPG)") }, onClick = { actions = false; add.image() })
                    DropdownMenuItem(text = { Text("Изображение как символ") }, onClick = { actions = false; add.imageAsSymbol() })
                    DropdownMenuItem(text = { Text("Секвенция картинок (покадровый слой)") }, onClick = { actions = false; add.sequence(false) })
                    DropdownMenuItem(text = { Text("Секвенция картинок как символ") }, onClick = { actions = false; add.sequence(true) })
                    DropdownMenuItem(text = { Text("Видео (MP4)") }, onClick = { actions = false; add.video() })
                    DropdownMenuItem(text = { Text("Видео как символ") }, onClick = { actions = false; add.videoAsSymbol() })
                    DropdownMenuItem(text = { Text("Аудио (MP3, WAV)") }, onClick = { actions = false; add.audio() })
                    DropdownMenuItem(text = { Text("Текст") }, onClick = { actions = false; add.text() })
                    CoachMenuItem("Камера (Pan & Zoom)", highlight = coachTarget == "Камера (Pan & Zoom)") { actions = false; vm.addCameraLayer() }   // 0.4.3: цель урока «Камера: Pan и Zoom»
                    // спринт 56: картинка-образец в плавающем окне (в проект и экспорт не попадает)
                    CoachMenuItem("Окно референса…", highlight = coachTarget == "Окно референса…") { actions = false; add.reference() }
                    HorizontalDivider()
                    CoachMenuItem("Сбросить вид холста", highlight = coachTarget == "Сбросить вид холста") { actions = false; vm.resetCamera() }   // 0.4.3: цель урока о холсте
                    // 0.8.4: постоянные границы кадра (обводка и затемнение за кадром), как рамка камеры в ToonSquid
                    val frameBoundsOn by vm.frameBounds.collectAsStateWithLifecycle()
                    CoachMenuItem("Границы кадра", highlight = coachTarget == "Границы кадра", trailing = if (frameBoundsOn) Icons.Default.Check else null) { vm.toggleFrameBounds() }
                    // 0.8.6: равномерное серое затемнение за кадром камеры (как в ToonSquid); действует, когда в сцене есть камера
                    val cameraDimOn by vm.cameraDim.collectAsStateWithLifecycle()
                    CoachMenuItem("Затемнение за камерой", highlight = coachTarget == "Затемнение за камерой", trailing = if (cameraDimOn) Icons.Default.Check else null) { vm.toggleCameraDim() }
                    DropdownMenuItem(text = { Text("Повернуть холст на 90°") }, onClick = { actions = false; vm.rotateCamera90() })
                    DropdownMenuItem(text = { Text("Сбросить поворот холста (0°)") }, onClick = { actions = false; vm.resetCameraRotation() })
                    DropdownMenuItem(text = { Text("Отразить холст по горизонтали") }, onClick = { actions = false; vm.flipCameraX() })
                    DropdownMenuItem(text = { Text("Отразить холст по вертикали") }, onClick = { actions = false; vm.flipCameraY() })
                    CoachMenuItem("Тестовый PSD", highlight = coachTarget == "Тестовый PSD") { actions = false; vm.parseTestPsd() }
                }
            }
            // спринт 59: на низком экране режимы в этой строке; свободное место правее них снимает выделение по тапу
            if (modes) TitleModesRow(vm, name, mesh, onMesh, Modifier.weight(1f))
            else Text(
                name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
            )
            val acts = buildList<@Composable () -> Unit> {
                if (refocus) add {
                    Box(Modifier.size(40.dp).combinedClickable(onClick = {}, onDoubleClick = vm::resetCamera), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.CropFree, com.vibetoon.ui.i18n.L("Дважды нажмите, чтобы сбросить вид холста"), modifier = Modifier.size(22.dp))
                    }
                }
                add { BarIcon(Icons.Default.AutoAwesome, "FX: вкл — правки пишутся в ключи, выкл — в базовую форму", active = fxOn) { vm.toggleFx() } }
                add { BarIcon(Icons.Default.Undo, "Отменить", enabled = canUndo && !playing) { vm.undo() } }
                add { BarIcon(Icons.Default.Redo, "Повторить", enabled = canRedo && !playing) { vm.redo() } }
                // спринт 62: очистка выбранного слоя рядом с Undo/Redo - подтверждение под кнопкой, «Отменить» вернёт рисунок
                add { QuickClearButton(vm, playing) }
                add {
                    if (compact) IconButton(onClick = onExport, modifier = Modifier.size(40.dp).coachTarget("Export")) {
                        Icon(Icons.Default.IosShare, com.vibetoon.ui.i18n.L("Экспорт…"), modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                    } else Button(onClick = onExport, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp), modifier = Modifier.height(34.dp).coachTarget("Export")) {
                        Text("Export", fontSize = 13.sp, maxLines = 1)
                    }
                }
                if (wide) {
                    add { BarIcon(Icons.Default.Settings, "Настройки", onClick = onSettings) }
                    add { BarIcon(Icons.Default.Fullscreen, "Полный экран", onClick = onFullscreen) }
                    add { BarIcon(Icons.Default.ViewSidebar, "Правая панель", active = rightOpen, onClick = onToggleRight) }
                } else add {
                    // телефон: второстепенное прячется в меню "Ещё"
                    Box(Modifier.coachTarget(com.vibetoon.domain.tutorial.CoachLayer.MORE_TOP)) {   // 0.4.2: стрелка урока к «⋮»
                        BarIcon(Icons.Default.MoreVert, "Ещё") { more = true }
                        DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                            if (compact) DropdownMenuItem(text = { Text("Библиотека") }, onClick = { more = false; showLibrary = true })
                            DropdownMenuItem(text = { Text("Настройки") }, onClick = { more = false; onSettings() })
                            DropdownMenuItem(text = { Text("Полный экран") }, onClick = { more = false; onFullscreen() })
                            DropdownMenuItem(text = { Text(if (rightOpen) "Скрыть правую панель" else "Показать правую панель") }, onClick = { more = false; onToggleRight() })
                        }
                    }
                }
            }
            ActionStrip(plan.stripDp.dp, mirrored = false, items = acts, fade = barFade)
        }
        }
    }
}

/**
 * Спринт 62: «Очистить слой» в верхней строке (телефон в портрете - без похода в панель слоёв). Нажатие открывает
 * подтверждение прямо под кнопкой; кнопка неактивна, когда выбранный слой очистить нельзя (QuickClear).
 */
@Composable
private fun QuickClearButton(vm: MainViewModel, playing: Boolean) {
    val sel by vm.selected.collectAsStateWithLifecycle()
    val rowsNow by vm.rows.collectAsStateWithLifecycle()
    val st = remember(sel, rowsNow, playing) { vm.quickClearState() }
    // 0.4.9: выбран звук или кости - та же кнопка удаляет их сразу (одна запись «Отменить»), иначе очищает слой
    val selSet by vm.selection.collectAsStateWithLifecycle()   // 0.4.9
    val audioNow by vm.audioTracks.collectAsStateWithLifecycle()
    val bonesNow by vm.bones.collectAsStateWithLifecycle()
    val target = remember(sel, selSet, audioNow, bonesNow) { vm.quickTrashTarget() }
    var confirm by remember { mutableStateOf(false) }
    if (target != com.vibetoon.domain.ui.QuickClear.Target.CLEAR) {
        val canDelete = com.vibetoon.domain.ui.QuickClear.deleteEnabled(target, playing)
        if (target == com.vibetoon.domain.ui.QuickClear.Target.DELETE_AUDIO) BarIcon(Icons.Default.Delete, "Удалить звуковую дорожку", enabled = canDelete) { vm.quickTrashDelete() }
        else BarIcon(Icons.Default.Delete, "Удалить кость", enabled = canDelete) { vm.quickTrashDelete() }
        return
    }
    Box {
        BarIcon(Icons.Default.DeleteSweep, "Очистить слой", enabled = com.vibetoon.domain.ui.QuickClear.enabled(st)) { confirm = true }
        DropdownMenu(expanded = confirm, onDismissRequest = { confirm = false }) {
            Text(com.vibetoon.ui.i18n.L("Очистить слой «{}»?").replace("{}", vm.quickClearName()), fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).widthIn(max = 260.dp))
            Text("Рисунок можно вернуть кнопкой «Отменить»", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 260.dp))
            DropdownMenuItem(
                text = { Text("Очистить", color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Default.DeleteSweep, null, tint = MaterialTheme.colorScheme.error) },
                onClick = { confirm = false; vm.quickClear() }
            )
            DropdownMenuItem(text = { Text("Отмена") }, onClick = { confirm = false })
        }
    }
}

@Composable
private fun BarIcon(icon: ImageVector, desc: String, enabled: Boolean = true, active: Boolean = false, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(40.dp).coachTarget(desc)) {
        Icon(
            icon, com.vibetoon.ui.i18n.L(desc), modifier = Modifier.size(22.dp),
            tint = if (active) MaterialTheme.colorScheme.primary else androidx.compose.material3.LocalContentColor.current
        )
    }
}

/** Режимы: Объект / Кости / Сетка (Mesh). Сетка пока только выбирает набор инструментов. */
@Composable
private fun ModeChips(vm: MainViewModel, mesh: Boolean, onMesh: (Boolean) -> Unit) {
    val boneMode by vm.boneMode.collectAsStateWithLifecycle()
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        FilterChip(modifier = Modifier.coachTarget("chip:Объект"), selected = !boneMode && !mesh, onClick = { onMesh(false); vm.setBoneMode(false) }, label = { Text("Объект", fontSize = 12.sp, maxLines = 1, softWrap = false) })
        FilterChip(modifier = Modifier.coachTarget("chip:Кости"), selected = boneMode, onClick = { onMesh(false); vm.setBoneMode(true) }, label = { Text("Кости", fontSize = 12.sp, maxLines = 1, softWrap = false) })
        FilterChip(modifier = Modifier.coachTarget("chip:Сетка"), selected = mesh, onClick = { vm.setBoneMode(false); onMesh(true) }, label = { Text("Сетка", fontSize = 12.sp, maxLines = 1, softWrap = false) })
    }
}

@Composable
private fun ModeBar(vm: MainViewModel, mesh: Boolean, onMesh: (Boolean) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        // спринт 59: вся строка правее режимов - зона «тап снимает выделение» (до правого края)
        Row(Modifier.fillMaxWidth().height(38.dp).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ModeChips(vm, mesh, onMesh)
            DeselectZone(vm, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

/**
 * Спринт 59: строка низкого экрана «имя проекта - Объект / Кости / Сетка - свободное место». Режимы не сжимаются,
 * имя сокращается многоточием, а свободному месту (зоне снятия выделения) остаётся не меньше 48 dp.
 */
@Composable
private fun TitleModesRow(vm: MainViewModel, name: String, mesh: Boolean, onMesh: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val minZone = with(androidx.compose.ui.platform.LocalDensity.current) { com.vibetoon.domain.input.TopBarDeselect.MIN_ZONE_DP.dp.roundToPx() }
    androidx.compose.ui.layout.Layout(
        content = {
            Text(name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
            ModeChips(vm, mesh, onMesh)
            DeselectZone(vm)
        },
        modifier = modifier.fillMaxHeight()
    ) { ms, c ->
        val h = c.maxHeight
        val chips = ms[1].measure(androidx.compose.ui.unit.Constraints(maxWidth = c.maxWidth, maxHeight = h))
        val titleMax = com.vibetoon.domain.input.TopBarDeselect.titleMax(c.maxWidth, chips.width, minZone)
        val title = ms[0].measure(androidx.compose.ui.unit.Constraints(maxWidth = titleMax, maxHeight = h))
        val zoneW = (c.maxWidth - chips.width - title.width).coerceAtLeast(0)
        val zone = ms[2].measure(androidx.compose.ui.unit.Constraints.fixed(zoneW, h))
        layout(c.maxWidth, h) {
            title.placeRelative(0, (h - title.height) / 2)
            chips.placeRelative(title.width, (h - chips.height) / 2)
            zone.placeRelative(title.width + chips.width, 0)
        }
    }
}

/**
 * Спринт 59: свободное место верхней панели правее режимов. Осознанный тап (один палец, без протяжки и долгого
 * удержания) снимает выделение слоя или кости - как тап в пустоту холста; протяжка, второй палец и долгое нажатие
 * ничего не делают. Кнопки режимов и правые кнопки панели в зону не входят.
 */
@Composable
private fun DeselectZone(vm: MainViewModel, modifier: Modifier = Modifier) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val label = L("Снять выделение")
    Box(
        modifier
            .semantics { onClick(label) { vm.deselectFromBar() } }
            .pointerInput(vm) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    var pointers = 1
                    var consumed = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        pointers = maxOf(pointers, ev.changes.count { it.pressed })
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (c.isConsumed) consumed = true
                        if (!c.pressed) {
                            val d = c.position - down.position
                            val tap = com.vibetoon.domain.input.TopBarDeselect.isTap(
                                d.x, d.y, c.uptimeMillis - down.uptimeMillis, viewConfiguration.touchSlop,
                                viewConfiguration.longPressTimeoutMillis, pointers, consumed
                            )
                            if (tap && vm.deselectFromBar()) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            break
                        }
                    }
                }
            }
    )
}

/**
 * 0.3.3: векторный набросок мини-мазка кисти (пока готовится превью с GPU): те же точки S-кривой и нажим, что у
 * BrushPreviewPlan, толщина - по масштабу кисти, сужение концов - по её настройкам.
 */
@Composable
internal fun BrushStrokeSketch(p: com.vibetoon.domain.paint.BrushParams, modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val w = 256; val h = 64
        val fit = com.vibetoon.domain.paint.BrushPreviewPlan.fit(p, w, h)
        val pts = com.vibetoon.domain.paint.BrushPreviewPlan.points(w, h)
        val sx = size.width / w; val sy = size.height / h
        val color = androidx.compose.ui.graphics.Color.Black.copy(alpha = (fit.opacity * 0.85f).coerceIn(0.15f, 0.85f))
        val total = com.vibetoon.domain.paint.BrushPreviewPlan.pathLength(w, h)
        var run = 0f
        for (i in 1 until pts.size) {
            val a = pts[i - 1]; val b = pts[i]
            run += kotlin.math.hypot(b[0] - a[0], b[1] - a[1])
            var k = b[2].coerceIn(fit.minSizePercent, 1f)
            val e = fit.ext
            if (e.startLengthPx > 0f && run < e.startLengthPx) k *= e.startThickness + (1f - e.startThickness) * (run / e.startLengthPx)
            if (e.endLengthPx > 0f && total - run < e.endLengthPx) k *= e.endThickness + (1f - e.endThickness) * ((total - run) / e.endLengthPx).coerceIn(0f, 1f)
            drawLine(color, androidx.compose.ui.geometry.Offset(a[0] * sx, a[1] * sy), androidx.compose.ui.geometry.Offset(b[0] * sx, b[1] * sy),
                strokeWidth = (fit.size * k * sy).coerceAtLeast(1f), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

/** Выезжающая панель кистей: список пресетов с превью S-образного мазка; тап выбирает кисть. */
@Composable
private fun BrushMenu(vm: MainViewModel, onImport: () -> Unit, onExport: () -> Unit) {
    val tool by vm.paintTool.collectAsStateWithLifecycle()
    val brush by vm.brush.collectAsStateWithLifecycle()
    val eraser by vm.eraser.collectAsStateWithLifecycle()
    val own by vm.customBrushes.collectAsStateWithLifecycle()
    val current = if (tool == MainViewModel.PaintTool.ERASER) eraser.presetId else brush.presetId
    val items = remember(tool, own) { vm.presetsForTool() }
    // 0.8.17: «Недавние» сверху и группы кистей (фильтр - только вид меню, не настройка кисти)
    val recent by vm.brushRecent.collectAsStateWithLifecycle()
    val groups by vm.brushGroups.collectAsStateWithLifecycle()
    var groupFilter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(com.vibetoon.domain.paint.BrushLibrary.ALL) }
    val rows = remember(items, recent, groups, groupFilter) { com.vibetoon.domain.paint.BrushLibrary.menu(items, recent, groups, groupFilter) }
    var more by remember { mutableStateOf(false) }
    // 0.3.2: урок «Своя кисть» раскрывает «⋮» на шаге с пунктом «Конструктор кистей…»
    val coachTargets = Coach.session?.steps?.getOrNull(Coach.index)?.targets
    androidx.compose.runtime.LaunchedEffect(coachTargets) { if (com.vibetoon.domain.tutorial.CoachMenuTargets.needsBrushMore(coachTargets)) more = true }
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f), shape = RoundedCornerShape(12.dp),
        tonalElevation = 6.dp, shadowElevation = 6.dp, modifier = Modifier.width(300.dp).heightIn(max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.78f).dp)
    ) {
        Column {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (tool == MainViewModel.PaintTool.ERASER) "Ластики" else "Кисти", fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, modifier = Modifier.weight(1f))
                // спринт 39: свои кисти - сохранить текущую, импорт и экспорт файлом (.json)
                Box {
                    Icon(Icons.Default.MoreVert, com.vibetoon.ui.i18n.L("Свои кисти"), modifier = Modifier.coachTarget("brush:more").clickable { more = true }.padding(6.dp).size(22.dp))
                    DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                        DropdownMenuItem(text = { Text("Сохранить текущую как свою") }, leadingIcon = { Icon(Icons.Default.BookmarkAdd, null) }, onClick = { more = false; vm.saveCurrentBrush() })
                        DropdownMenuItem(text = { Text("Конструктор кистей…") }, leadingIcon = { Icon(Icons.Default.Tune, null) }, onClick = { more = false; vm.openBrushStudio() },
                            modifier = Modifier.coachTarget("brush:studio"))
                        DropdownMenuItem(text = { Text("Импорт кистей…") }, leadingIcon = { Icon(Icons.Default.FileOpen, null) }, onClick = { more = false; onImport() })
                        DropdownMenuItem(text = { Text("Экспорт кистей…") }, leadingIcon = { Icon(Icons.Default.Save, null) }, onClick = { more = false; onExport() })
                    }
                }
                Icon(Icons.Default.Close, com.vibetoon.ui.i18n.L("Закрыть"), modifier = Modifier.clickable { vm.closeBrushMenu() }.padding(6.dp).size(22.dp))
            }
            if (own.isEmpty()) Text("Свои кисти: «⋮» → «Сохранить текущую как свою» или «Импорт кистей…»", fontSize = 10.sp, modifier = Modifier.padding(horizontal = 12.dp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
            BrushGroupChips(vm, groupFilter, { groupFilter = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp))
            androidx.compose.foundation.lazy.LazyColumn {
                items(rows.size, key = { rows[it].key }) { i ->
                    val row = rows[i]
                    val pr = row.preset
                    if (pr == null) { BrushSectionHeader(row.header ?: ""); return@items }
                    Row(
                        Modifier.fillMaxWidth()
                            .background(if (pr.id == current) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                            .clickable { vm.selectPreset(pr) }
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.width(150.dp).height(38.dp).clip(RoundedCornerShape(6.dp)).background(androidx.compose.ui.graphics.Color(0xFFF2F2F2)),
                            contentAlignment = Alignment.Center
                        ) {
                            val prev = vm.brushPreviews[pr.id]
                            if (prev != null) androidx.compose.foundation.Image(prev, com.vibetoon.ui.i18n.L(pr.title), modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds)
                            // 0.3.3: пока GPU строит превью - векторный мини-мазок по тем же точкам (не пустая плашка)
                            else BrushStrokeSketch(pr.params, Modifier.fillMaxSize())
                        }
                        Text(pr.title, fontSize = 13.sp, maxLines = 2, modifier = Modifier.padding(start = 10.dp).weight(1f))
                        BrushGroupButton(vm, pr.id)
                        if (vm.isCustomBrush(pr.id)) Icon(Icons.Default.Delete, com.vibetoon.ui.i18n.L("Удалить кисть"), modifier = Modifier.clickable { vm.deleteCustomBrush(pr.id) }.padding(4.dp).size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    }
                }
            }
        }
    }
}

/**
 * 0.7.4: кружок текущего цвета в строке «Заливки» и «Лассо-заливки» - как у кисти (28 dp в зоне касания 36 dp): касание
 * открывает окно цвета, выбранный цвет сразу становится цветом кисти, заливки и лассо-заливки (один общий цвет).
 */
@Composable
private fun FillColorDot(color: Long, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).coachTarget("Цвет заливки").clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color(color.toInt()))
            .border(BorderStroke(2.dp, MaterialTheme.colorScheme.outline), CircleShape))
    }
}

/** Панель растровых инструментов: параметры заливки, режимы выделения, смазка, перо. */
@Composable
private fun RasterToolRow(vm: MainViewModel, tool: RasterTool?, color: Long = 0xFFE53935L, onColor: (() -> Unit)? = null) {
    val fp by vm.fillParams.collectAsStateWithLifecycle()
    val sp by vm.smudgeParams.collectAsStateWithLifecycle()
    val dfp by vm.deformParams.collectAsStateWithLifecycle()   // 0.8.1
    val mode by vm.selMode.collectAsStateWithLifecycle()
    val has by vm.hasSel.collectAsStateWithLifecycle()
    val pendingLasso by vm.pendingLasso.collectAsStateWithLifecycle()
    val hasFragment by vm.hasFragment.collectAsStateWithLifecycle()   // 0.6.2: буфер фрагмента
    val pen by vm.penCount.collectAsStateWithLifecycle()
    val fillOn by vm.vecFill.collectAsStateWithLifecycle()
    val combine by vm.selCombine.collectAsStateWithLifecycle()
    val transformBox by vm.selTransform.collectAsStateWithLifecycle()
    val transformMode by vm.selTransformMode.collectAsStateWithLifecycle()
    val proportional by vm.selTransformProportional.collectAsStateWithLifecycle()
    var numericOpen by remember { mutableStateOf(false) }
    if (numericOpen) SelectionTransformDialog(onDismiss = { numericOpen = false }, onApply = { n -> numericOpen = false; vm.applySelTransformNumeric(n) })
    // спринт 36: рамка трансформации векторных фигур (наклон / искажение / свободно)
    val vecBox by vm.vecTransform.collectAsStateWithLifecycle()
    var vecNumericOpen by remember { mutableStateOf(false) }
    if (vecNumericOpen) SelectionTransformDialog(onDismiss = { vecNumericOpen = false }, onApply = { n -> vecNumericOpen = false; vm.applyVecTransformNumeric(n) })
    val rasterScroll = rememberScrollState()
    Row(verticalAlignment = Alignment.CenterVertically) {
    ToolRowGrip(rasterScroll)   // 0.8.22: хват прокрутки (как у панели кисти)
    Row(
        Modifier.horizontalScroll(rasterScroll).padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        when (tool) {
            RasterTool.FILL -> {
                if (onColor != null) FillColorDot(color, onColor)   // 0.7.4: цвет заливки - без правой панели
                Text("Заливка", fontSize = 12.sp, maxLines = 1, softWrap = false)
                com.vibetoon.ui.inspector.ScrubBox("Порог", fp.threshold.toFloat(), 0f, 128f, { v -> vm.setFillParams { it.copy(threshold = v.toInt()) } }, perPx = 0.4f)
                com.vibetoon.ui.inspector.ScrubBox("Расшир.", fp.expand.toFloat(), 0f, 6f, { v -> vm.setFillParams { it.copy(expand = v.toInt()) } }, perPx = 0.05f)
                com.vibetoon.ui.inspector.ScrubBox("Зазор", fp.gap.toFloat(), 0f, 8f, { v -> vm.setFillParams { it.copy(gap = v.toInt()) } }, perPx = 0.05f)
                // 0.6.2: образец заливки - контур с видимых слоёв того же места (линии на отдельном слое) или только этот слой
                androidx.compose.material3.FilterChip(modifier = Modifier.coachTarget("Все слои"), selected = fp.allLayers && fp.refLayer < 0, onClick = { vm.setFillParams { it.copy(allLayers = true, refLayer = -1) } }, label = { Text("Все слои", fontSize = 12.sp, maxLines = 1, softWrap = false) })
                androidx.compose.material3.FilterChip(selected = !fp.allLayers && fp.refLayer < 0, onClick = { vm.setFillParams { it.copy(allLayers = false, refLayer = -1) } }, label = { Text("Этот слой", fontSize = 12.sp, maxLines = 1, softWrap = false) })
                // 0.7.3: «Слой контура» (как слой-образец в ibisPaint) - контур с выбранного слоя, цвет на активный слой
                var refMenu by remember { mutableStateOf(false) }
                Box {
                    val refName = remember(fp.refLayer, refMenu) { vm.fillRefName() }
                    androidx.compose.material3.FilterChip(modifier = Modifier.coachTarget("Слой контура"), selected = fp.refLayer >= 0, onClick = { refMenu = true },
                        label = { Text(if (refName != null) "Контур: $refName" else "Слой контура", fontSize = 12.sp, maxLines = 1, softWrap = false) })
                    DropdownMenu(expanded = refMenu, onDismissRequest = { refMenu = false }) {
                        val cands = remember(refMenu) { vm.fillRefCandidates() }
                        if (cands.isEmpty()) DropdownMenuItem(text = { Text("Других слоёв нет: добавьте слой линий", fontSize = 12.sp) }, onClick = { refMenu = false })
                        for ((rid, name) in cands) DropdownMenuItem(text = { Text(name, fontSize = 13.sp, maxLines = 1) }, onClick = { refMenu = false; vm.setFillRefLayer(rid) })
                        if (fp.refLayer >= 0) DropdownMenuItem(text = { Text("Без слоя контура", fontSize = 13.sp) }, onClick = { refMenu = false; vm.setFillRefLayer(null) })
                    }
                }
                if (hasFragment) OutlinedButton(onClick = vm::pasteFragment, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Вставить фрагмент", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            }
            RasterTool.PIPETTE -> Text("Пипетка: ведите по холсту, отпустите - цвет взят", fontSize = 12.sp, maxLines = 1, softWrap = false)
            RasterTool.LASSO_FILL -> {
                // 0.3.0: лассо-заливка рисует, а не выделяет; цвет и непрозрачность - текущей кисти
                val lf by vm.lassoFillErase.collectAsStateWithLifecycle()
                if (onColor != null) FillColorDot(color, onColor)   // 0.7.4: цвет лассо-заливки - без правой панели
                Text("Лассо-заливка", fontSize = 12.sp, maxLines = 1, softWrap = false)
                androidx.compose.material3.FilterChip(selected = !lf, onClick = { vm.setLassoFillErase(false) }, label = { Text("Цвет кисти", fontSize = 12.sp, maxLines = 1, softWrap = false) })
                androidx.compose.material3.FilterChip(selected = lf, onClick = { vm.setLassoFillErase(true) }, label = { Text("Стирать", fontSize = 12.sp, maxLines = 1, softWrap = false) })
            }
            RasterTool.SELECT -> if (transformBox != null) {
                // Sprint 33: рамка свободной трансформации
                Text("Трансформ", fontSize = 12.sp, maxLines = 1, softWrap = false)
                for ((m, t) in listOf(com.vibetoon.domain.raster.TransformBox.Mode.FREE to "Свободно", com.vibetoon.domain.raster.TransformBox.Mode.SKEW to "Наклон",
                        com.vibetoon.domain.raster.TransformBox.Mode.DISTORT to "Искажение"))
                    androidx.compose.material3.FilterChip(selected = transformMode == m, onClick = { vm.setSelTransformMode(m) }, label = { Text(t, fontSize = 12.sp, maxLines = 1, softWrap = false) })
                androidx.compose.material3.FilterChip(selected = proportional, onClick = vm::toggleSelTransformProportional, label = { Text("Пропорционально", fontSize = 12.sp, maxLines = 1, softWrap = false) })
                var anchorMenu by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(onClick = { anchorMenu = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { com.vibetoon.ui.DropText("Опорная точка") }
                    DropdownMenu(expanded = anchorMenu, onDismissRequest = { anchorMenu = false }) {
                        for ((a, t) in listOf(
                            (1 to 1) to "Центр", (0 to 0) to "Левый верхний угол", (1 to 0) to "Верхний край", (2 to 0) to "Правый верхний угол",
                            (0 to 1) to "Левый край", (2 to 1) to "Правый край", (0 to 2) to "Левый нижний угол", (1 to 2) to "Нижний край", (2 to 2) to "Правый нижний угол"
                        )) DropdownMenuItem(text = { Text(t) }, onClick = { anchorMenu = false; vm.setSelTransformAnchor(a.first, a.second) })
                    }
                }
                OutlinedButton(onClick = { numericOpen = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Числа…", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                Button(onClick = vm::applySelectionTransform, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Применить", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                OutlinedButton(onClick = vm::cancelSelectionTransform, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Отмена", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            } else {
                // 0.6.4: режимы - значками (пунктирные прямоугольник, овал, петля и палочка с искрами)
                for ((m, t) in SEL_MODE_TITLES) SelModeIcon(m, t, mode == m) { vm.setSelMode(m) }
                if (pendingLasso) OutlinedButton(onClick = vm::cancelPendingLasso, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Отменить контур", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                if (mode == SelMode.WAND) com.vibetoon.ui.inspector.ScrubBox("Порог", fp.threshold.toFloat(), 0f, 128f, { v -> vm.setFillParams { it.copy(threshold = v.toInt()) } }, perPx = 0.4f)
                // Sprint 33: как новый контур сочетается с выделением
                var combineMenu by remember { mutableStateOf(false) }
                val combineTitles = listOf(com.vibetoon.domain.raster.SelectionOps.Combine.REPLACE to "Новое выделение", com.vibetoon.domain.raster.SelectionOps.Combine.ADD to "Добавить к выделению",
                    com.vibetoon.domain.raster.SelectionOps.Combine.SUBTRACT to "Вычесть из выделения", com.vibetoon.domain.raster.SelectionOps.Combine.INTERSECT to "Пересечь с выделением")
                Box {
                    OutlinedButton(onClick = { combineMenu = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { com.vibetoon.ui.DropText(combineTitles.first { it.first == combine }.second) }
                    DropdownMenu(expanded = combineMenu, onDismissRequest = { combineMenu = false }) {
                        for ((c, t) in combineTitles) DropdownMenuItem(text = { Text((if (combine == c) "✓ " else "") + com.vibetoon.ui.i18n.L(t)) }, onClick = { combineMenu = false; vm.setSelCombine(c) })
                    }
                }
                OutlinedButton(onClick = vm::selectAllPixels, enabled = !pendingLasso, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Выделить всё", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                // 0.6.2: буфер фрагмента - копировать/вырезать выделенное, перейти на другой кадр или слой и вставить
                // 0.6.4: «Копировать» и «Вставить» - рядом (два касания), «Вырезать» - после них
                if (has) Button(onClick = vm::copyFragment, enabled = !pendingLasso, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).coachTarget("Копировать фрагмент")) { Text("Копировать фрагмент", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                if (hasFragment) OutlinedButton(onClick = vm::pasteFragment, enabled = !pendingLasso, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).coachTarget("Вставить фрагмент")) { Text("Вставить фрагмент", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                if (has) OutlinedButton(onClick = vm::cutFragment, enabled = !pendingLasso, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).coachTarget("Вырезать фрагмент")) { Text("Вырезать фрагмент", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                if (has) {
                    OutlinedButton(onClick = vm::beginSelectionTransform, enabled = !pendingLasso, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Трансформ", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    OutlinedButton(onClick = { vm.growSelection(2) }, enabled = !pendingLasso, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Расширить на 2 px", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    OutlinedButton(onClick = { vm.growSelection(-2) }, enabled = !pendingLasso, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Сузить на 2 px", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    Text("Два пальца: поворот и масштаб выделения", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    val partName = com.vibetoon.ui.i18n.L("часть")
                    OutlinedButton(onClick = { vm.mirrorSelectedPixels(true) }, enabled = !pendingLasso, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Отразить X", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    OutlinedButton(onClick = { vm.mirrorSelectedPixels(false) }, enabled = !pendingLasso, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Отразить Y", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    OutlinedButton(onClick = { vm.rotateSelectedPixels(false) }, enabled = !pendingLasso, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Повернуть −90°", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    OutlinedButton(onClick = { vm.rotateSelectedPixels(true) }, enabled = !pendingLasso, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Повернуть +90°", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    OutlinedButton(onClick = { vm.scaleSelectedPixels(false) }, enabled = !pendingLasso, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Размер ½", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    OutlinedButton(onClick = { vm.scaleSelectedPixels(true) }, enabled = !pendingLasso, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Размер ×2", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    OutlinedButton(onClick = vm::clearSelectionContent, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Очистить", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    OutlinedButton(onClick = { vm.selectionToNewLayer(partName) }, enabled = !pendingLasso, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Вырезать в новый слой", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    OutlinedButton(onClick = { vm.copySelectionToNewLayer(partName) }, enabled = !pendingLasso, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Копировать в новый слой", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    OutlinedButton(onClick = vm::invertSelection, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Инверсия", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    OutlinedButton(onClick = vm::clearSelection, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Снять", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                }
            }
            RasterTool.SMUDGE -> {
                Text("Смазка", fontSize = 12.sp, maxLines = 1, softWrap = false)
                com.vibetoon.ui.inspector.ScrubBox("Размер", sp.size, 4f, 300f, { v -> vm.setSmudgeParams { it.copy(size = v) } }, log = true)
                com.vibetoon.ui.inspector.ScrubBox("Сила", sp.strength * 100f, 5f, 100f, { v -> vm.setSmudgeParams { it.copy(strength = v / 100f) } }, perPx = 0.35f)
            }
            RasterTool.PATH -> if (vecBox != null) {
                Text("Трансформ фигур", fontSize = 12.sp, maxLines = 1, softWrap = false)
                for ((m, t) in listOf(com.vibetoon.domain.raster.TransformBox.Mode.FREE to "Свободно", com.vibetoon.domain.raster.TransformBox.Mode.SKEW to "Наклон",
                        com.vibetoon.domain.raster.TransformBox.Mode.DISTORT to "Искажение"))
                    androidx.compose.material3.FilterChip(selected = transformMode == m, onClick = { vm.setSelTransformMode(m) }, label = { Text(t, fontSize = 12.sp, maxLines = 1, softWrap = false) })
                androidx.compose.material3.FilterChip(selected = proportional, onClick = vm::toggleSelTransformProportional, label = { Text("Пропорционально", fontSize = 12.sp, maxLines = 1, softWrap = false) })
                TransformAnchorMenu { ax, ay -> vm.setVecTransformAnchor(ax, ay) }
                OutlinedButton(onClick = { vecNumericOpen = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Числа…", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                Button(onClick = vm::applyVectorTransform, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Применить", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                OutlinedButton(onClick = vm::cancelVectorTransform, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Отмена", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            } else {
                Text("Перо", fontSize = 12.sp, maxLines = 1, softWrap = false, modifier = Modifier.coachTarget("vec:pen"))
                androidx.compose.material3.FilterChip(selected = fillOn, onClick = { vm.toggleVecFill() }, label = { Text("Заливка", fontSize = 12.sp, maxLines = 1, softWrap = false) })
                if (pen >= 2) OutlinedButton(onClick = { vm.penFinish(false) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Готово", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                if (pen >= 3) OutlinedButton(onClick = { vm.penFinish(true) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Замкнуть", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                if (pen >= 1) OutlinedButton(onClick = vm::penUndoPoint, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Убрать точку", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                if (pen == 0) OutlinedButton(onClick = vm::restyleSelectedVector, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Цвет и толщина кисти", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                if (pen == 0) OutlinedButton(onClick = vm::deleteVectorNode, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).coachTarget("vec:nodes")) { Text("Удалить узел", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                if (pen == 0) OutlinedButton(onClick = vm::deleteVectorShape, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Удалить примитив", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                // спринт 36: наклон / искажение выбранной фигуры или всех фигур слоя
                if (pen == 0) OutlinedButton(onClick = { vm.beginVectorTransform(false) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).coachTarget("vec:transform")) { Text("Наклон/искажение фигуры", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                if (pen == 0) OutlinedButton(onClick = { vm.beginVectorTransform(true) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Все фигуры слоя", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                // пакет 19: узлы Безье контуров пера
                if (pen == 0) for ((a, t) in listOf(0 to "Сгладить узел", 1 to "Острый угол", 3 to "Независимые ручки", 2 to "Сгладить контур"))
                    OutlinedButton(onClick = { vm.bezierVectorNode(a) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).then(if (a == 0) Modifier.coachTarget("vec:bezier") else Modifier)) { Text(t, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                // пакет 18: булевы операции выбранной фигуры с фигурой под ней
                if (pen == 0) for ((op, t) in listOf(
                    com.vibetoon.domain.vector.VectorBool.UNION to "Объединить", com.vibetoon.domain.vector.VectorBool.SUBTRACT to "Вычесть",
                    com.vibetoon.domain.vector.VectorBool.INTERSECT to "Пересечь", com.vibetoon.domain.vector.VectorBool.EXCLUDE to "Исключить"
                )) OutlinedButton(onClick = { vm.booleanVector(op) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).then(if (op == com.vibetoon.domain.vector.VectorBool.UNION) Modifier.coachTarget("vec:bool") else Modifier)) { Text(t, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                if (pen == 0) OutlinedButton(onClick = vm::releaseVectorShape, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Разобрать", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                if (pen >= 1) OutlinedButton(onClick = vm::penCancel, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Отмена", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            }
            RasterTool.DEFORM -> {
                // 0.8.1: кисти деформации - режим, размер, сила, нажим пера
                Text("Деформация", fontSize = 12.sp, maxLines = 1, softWrap = false)
                for (m in com.vibetoon.domain.raster.DeformBrush.Mode.entries)
                    androidx.compose.material3.FilterChip(modifier = Modifier.coachTarget("deform:${m.name}"), selected = dfp.mode == m, onClick = { vm.setDeformParams { it.copy(mode = m) } },
                        label = { Text(m.ru, fontSize = 12.sp, maxLines = 1, softWrap = false) })
                com.vibetoon.ui.inspector.ScrubBox("Размер", dfp.size, 4f, com.vibetoon.domain.raster.DeformBrush.MAX_RADIUS * 2f, { v -> vm.setDeformParams { it.copy(size = v) } }, log = true)
                com.vibetoon.ui.inspector.ScrubBox("Сила", dfp.strength * 100f, 5f, 100f, { v -> vm.setDeformParams { it.copy(strength = v / 100f) } }, perPx = 0.35f)
                androidx.compose.material3.FilterChip(selected = dfp.pressure, onClick = { vm.setDeformParams { it.copy(pressure = !it.pressure) } },
                    label = { Text("Нажим пера", fontSize = 12.sp, maxLines = 1, softWrap = false) })
            }
            null -> {}
        }
    }
    }
}

/** Панель рисования: режим, размер (логарифмический регулятор «потяни»), непрозрачность, жёсткость, форма, новый слой. */
@Composable
private fun PaintToolRow(vm: MainViewModel, colorOnBar: Boolean = true, onColor: () -> Unit) {
    val tool by vm.paintTool.collectAsStateWithLifecycle()
    val brush by vm.brush.collectAsStateWithLifecycle()
    val eraser by vm.eraser.collectAsStateWithLifecycle()
    val isEraser = tool == MainViewModel.PaintTool.ERASER
    val p = if (isEraser) eraser else brush
    // 0.3.2: строка прокручивается (не помещается) - поля размера/непрозрачности не ловят свайп строки (LocalToolRowScrolls)
    val rowScroll = rememberScrollState()
    androidx.compose.runtime.CompositionLocalProvider(com.vibetoon.ui.inspector.LocalToolRowScrolls provides (rowScroll.maxValue > 0)) {
    // 0.3.4: урок «Рисование» сам раскрывает меню «Направляющие» на шаге про оси симметрии и включает симметрию, если
    // шаг говорит о замке, повороте, лучах или зеркалировании слоя (иначе этих элементов нет на панели)
    val coachTargets = Coach.session?.steps?.getOrNull(Coach.index)?.targets
    val guidesNow by vm.guides.collectAsStateWithLifecycle()
    var guideMenu by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(coachTargets) {
        if (coachTargets == null) return@LaunchedEffect
        com.vibetoon.domain.tutorial.CoachMenuTargets.symmetryFor(coachTargets, guidesNow.symmetry.name)?.let {
            vm.setSymmetry(com.vibetoon.domain.paint.DrawingGuides.Symmetry.valueOf(it))
        }
        guideMenu = com.vibetoon.domain.tutorial.CoachMenuTargets.needsGuidesMenu(coachTargets)
    }
    val rowDesc = L("Панель кисти")
    // 0.8.22: слева - полоска-хват: протяжка по ней (пальцем или пером) прокручивает строку и никогда не двигает поля
    Row(verticalAlignment = Alignment.CenterVertically) {
    ToolRowGrip(rowScroll)
    Row(
        Modifier.coachTarget("paint:row").semantics { contentDescription = rowDesc }.horizontalScroll(rowScroll).padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Text(if (isEraser) "Ластик" else "Кисть", fontSize = 12.sp, maxLines = 1, softWrap = false)
        // 0.4.4: выделение ограничивает кисть и ластик - снять его можно прямо отсюда
        val selActive by vm.hasSel.collectAsStateWithLifecycle()
        if (selActive) androidx.compose.material3.FilterChip(selected = true, onClick = vm::clearSelection,
            label = { Text("Снять выделение", fontSize = 12.sp, maxLines = 1, softWrap = false) }, modifier = Modifier.coachTarget("paint:deselect"))
        OutlinedButton(onClick = vm::addPaintLayer, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) {
            Text("Новый слой", fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
        if (!isEraser) {
            val gradient by vm.gradientMode.collectAsStateWithLifecycle()
            androidx.compose.material3.FilterChip(selected = gradient, onClick = vm::toggleGradient, label = { Text("Градиент", fontSize = 12.sp) },
                modifier = Modifier.coachTarget("paint:gradient"))
            // 0.4.5: линейный/радиальный, стирающий, «По альфе рисунка» (урок «Рисование» подсвечивает всю строку)
            if (gradient) Row(Modifier.coachTarget("paint:gradientopts"), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { GradientOptions(vm) }
        }
        val ruler by vm.rulerMode.collectAsStateWithLifecycle()
        var rulerMenu by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(onClick = { rulerMenu = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) {
                com.vibetoon.ui.DropText("Линейка")
            }
            androidx.compose.material3.DropdownMenu(expanded = rulerMenu, onDismissRequest = { rulerMenu = false }) {
                for ((mode, title) in listOf(
                    com.vibetoon.domain.paint.RulerPath.Mode.OFF to "Выкл",
                    com.vibetoon.domain.paint.RulerPath.Mode.LINE to "Обычная линейка",
                    com.vibetoon.domain.paint.RulerPath.Mode.COMPASS to "Циркуль"
                )) androidx.compose.material3.DropdownMenuItem(text = { Text((if (ruler == mode) "✓ " else "") + com.vibetoon.ui.i18n.L(title)) }, onClick = { rulerMenu = false; vm.setRulerMode(mode) })
            }
        }
        // Sprint 33: направляющие рисования и симметрия
        val guides by vm.guides.collectAsStateWithLifecycle()
        val guideEdit by vm.guideEdit.collectAsStateWithLifecycle()
        Box {
            OutlinedButton(onClick = { guideMenu = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).coachTarget("paint:guides")) {
                com.vibetoon.ui.DropText("Направляющие")
            }
            androidx.compose.material3.DropdownMenu(expanded = guideMenu, onDismissRequest = { guideMenu = false }) {
                for ((kind, title) in listOf(
                    com.vibetoon.domain.paint.DrawingGuides.Kind.OFF to "Без направляющих",
                    com.vibetoon.domain.paint.DrawingGuides.Kind.ISOMETRIC to "Изометрическая сетка",
                    com.vibetoon.domain.paint.DrawingGuides.Kind.PERSPECTIVE_1 to "Перспектива: 1 точка",
                    com.vibetoon.domain.paint.DrawingGuides.Kind.PERSPECTIVE_2 to "Перспектива: 2 точки",
                    com.vibetoon.domain.paint.DrawingGuides.Kind.PERSPECTIVE_3 to "Перспектива: 3 точки",
                    com.vibetoon.domain.paint.DrawingGuides.Kind.ELLIPSE to "Эллипс и круг"
                )) androidx.compose.material3.DropdownMenuItem(text = { Text((if (guides.kind == kind) "✓ " else "") + com.vibetoon.ui.i18n.L(title)) }, onClick = { guideMenu = false; vm.setGuideKind(kind) })
                HorizontalDivider()
                for ((symmetry, title) in listOf(
                    com.vibetoon.domain.paint.DrawingGuides.Symmetry.OFF to "Без симметрии",
                    com.vibetoon.domain.paint.DrawingGuides.Symmetry.VERTICAL to "Симметрия: вертикальная ось",
                    com.vibetoon.domain.paint.DrawingGuides.Symmetry.HORIZONTAL to "Симметрия: горизонтальная ось",
                    com.vibetoon.domain.paint.DrawingGuides.Symmetry.BOTH to "Симметрия: обе оси",
                    com.vibetoon.domain.paint.DrawingGuides.Symmetry.RADIAL to "Симметрия: радиальная"
                )) androidx.compose.material3.DropdownMenuItem(text = { Text((if (guides.symmetry == symmetry) "✓ " else "") + com.vibetoon.ui.i18n.L(title)) }, onClick = { guideMenu = false; vm.setSymmetry(symmetry) },
                    // 0.3.4: пункты осей - цели урока «Рисование» (рамка рисуется в самом пункте меню)
                    modifier = when (symmetry) {
                        com.vibetoon.domain.paint.DrawingGuides.Symmetry.VERTICAL -> Modifier.coachTarget("guides:sym:v")
                        com.vibetoon.domain.paint.DrawingGuides.Symmetry.HORIZONTAL -> Modifier.coachTarget("guides:sym:h")
                        com.vibetoon.domain.paint.DrawingGuides.Symmetry.BOTH -> Modifier.coachTarget("guides:sym:both")
                        com.vibetoon.domain.paint.DrawingGuides.Symmetry.RADIAL -> Modifier.coachTarget("guides:sym:radial")
                        else -> Modifier
                    })
            }
        }
        if (guides.active) {
            androidx.compose.material3.FilterChip(selected = guideEdit, onClick = vm::toggleGuideEdit, label = { Text("Править направляющие", fontSize = 12.sp, maxLines = 1, softWrap = false) }, modifier = Modifier.coachTarget("paint:guideedit"))
            if (guides.kind != com.vibetoon.domain.paint.DrawingGuides.Kind.OFF) androidx.compose.material3.FilterChip(selected = guides.snap, onClick = vm::toggleGuideSnap, label = { Text("Притяжение", fontSize = 12.sp, maxLines = 1, softWrap = false) })
            if (guides.symmetry == com.vibetoon.domain.paint.DrawingGuides.Symmetry.RADIAL)
                com.vibetoon.ui.inspector.ScrubBox("Лучи", guides.radial.toFloat(), com.vibetoon.domain.paint.DrawingGuides.MIN_RADIAL.toFloat(), com.vibetoon.domain.paint.DrawingGuides.MAX_RADIAL.toFloat(), { v -> vm.setRadialCount(Math.round(v)) }, modifier = Modifier.coachTarget("paint:rays"), perPx = 0.05f)
            // 0.3.3: ось симметрии - замок, поворот и зеркалирование уже нарисованного
            if (guides.symmetry != com.vibetoon.domain.paint.DrawingGuides.Symmetry.OFF) {
                androidx.compose.material3.FilterChip(selected = guides.symLocked, onClick = vm::toggleSymmetryLock,
                    leadingIcon = { Icon(if (guides.symLocked) Icons.Default.Lock else Icons.Default.LockOpen, null, Modifier.size(16.dp)) },
                    label = { Text("Замок оси", fontSize = 12.sp, maxLines = 1, softWrap = false) }, modifier = Modifier.coachTarget("paint:symlock"))
                if (!guides.symLocked) com.vibetoon.ui.inspector.ScrubBox("Поворот оси, °", Math.toDegrees(guides.symAngle.toDouble()).toFloat(), -180f, 180f,
                    { v -> vm.setSymmetryAngle(v) }, modifier = Modifier.coachTarget("paint:symangle"), perPx = 0.5f)
                OutlinedButton(onClick = vm::mirrorLayerBySymmetry, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).coachTarget("paint:mirror")) {
                    Text("Отзеркалить существующий слой", fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
            }
            OutlinedButton(onClick = vm::resetGuides, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).coachTarget("paint:guidesreset")) { Text("Сбросить направляющие", fontSize = 12.sp, maxLines = 1, softWrap = false) }
        }
        var shapeMenu by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(onClick = { shapeMenu = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).coachTarget("vec:shapes")) {
                com.vibetoon.ui.DropText("Фигуры")
            }
            androidx.compose.material3.DropdownMenu(expanded = shapeMenu, onDismissRequest = { shapeMenu = false }) {
                for (k in com.vibetoon.domain.paint.ShapeKind.values()) {
                    androidx.compose.material3.DropdownMenuItem(text = { Text(k.title) }, onClick = { shapeMenu = false; vm.addShape(k) })
                }
            }
        }
        // векторный слой: что рисует жест, заливка, откат последнего примитива
        val selId by vm.selected.collectAsStateWithLifecycle()
        if (selId?.let { vm.isVectorLayer(it) } == true) {
            val vk by vm.vecKind.collectAsStateWithLifecycle()
            val vf by vm.vecFill.collectAsStateWithLifecycle()
            // 0.4.6: урок «Векторы» подсвечивает ряд видов фигуры, заливку, стили кисти и правку (vec:*)
            Row(Modifier.coachTarget("vec:kind"), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                for ((k, t) in listOf(
                    com.vibetoon.domain.vector.VecKind.PATH to "Путь", com.vibetoon.domain.vector.VecKind.LINE to "Линия",
                    com.vibetoon.domain.vector.VecKind.RECT to "Прямоугольник", com.vibetoon.domain.vector.VecKind.ELLIPSE to "Эллипс"
                )) androidx.compose.material3.FilterChip(selected = vk == k, onClick = { vm.setVecKind(k) }, label = { Text(t, fontSize = 12.sp, maxLines = 1, softWrap = false) })
            }
            androidx.compose.material3.FilterChip(selected = vf, onClick = { vm.toggleVecFill() }, label = { Text("Заливка", fontSize = 12.sp, maxLines = 1, softWrap = false) },
                modifier = Modifier.coachTarget("vec:fill"))
            // спринт 40: векторные кисти - толщина штриха «Путь» по нажиму/наклону, тушь с сужением, каллиграфия
            if (vk == com.vibetoon.domain.vector.VecKind.PATH) {
                val vb by vm.vecBrush.collectAsStateWithLifecycle()
                Row(Modifier.coachTarget("vec:brush"), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (style in com.vibetoon.domain.vector.VectorBrush.Style.values())
                        androidx.compose.material3.FilterChip(selected = vb == style, onClick = { vm.setVecBrush(style) }, label = { Text(style.ru, fontSize = 12.sp, maxLines = 1, softWrap = false) })
                }
            }
            OutlinedButton(onClick = vm::removeLastVector, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).coachTarget("vec:undo")) {
                Text("Убрать последнюю", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
            OutlinedButton(onClick = vm::clearVectors, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).coachTarget("vec:clear")) {
                Text("Очистить", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
            OutlinedButton(onClick = vm::restyleSelectedVector, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).coachTarget("vec:restyle")) {
                Text("Цвет/толщина", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
        }
        // выезжающая панель кистей: пресет с превью мазка
        val cur = vm.presetById(p.presetId)   // спринт 39: и свои кисти
        OutlinedButton(onClick = vm::toggleBrushMenu, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp), modifier = Modifier.height(36.dp).coachTarget("brush:menu")) {
            val prev = vm.brushPreviews[p.presetId]
            if (prev != null) androidx.compose.foundation.Image(prev, null, modifier = Modifier.height(24.dp).width(64.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
            com.vibetoon.ui.DropText(cur?.title ?: "Кисти", 12.sp, Modifier.padding(start = 6.dp))
        }
        // 0.8.22: цвет - сразу рядом с выбором кисти (раньше в конце прокручиваемой строки); пока круг цвета откреплён
        // в окно, кружка здесь нет
        if (!isEraser && colorOnBar) Box(
            Modifier.size(32.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color(brush.color))
                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                .clickable(onClick = onColor)
        )
        // спринт 62: пока размер меняется (удержание поля или шаг ‹ ›), на холсте виден кружок этого размера
        Box(Modifier.coachTarget("paint:size")) {   // 0.4.4: цель урока «Размер кисти и стилус»
        com.vibetoon.ui.inspector.ScrubBox("Размер", p.size, 1f, 1500f, { v -> vm.updatePaint { it.copy(size = v) } }, log = true,
            onHold = vm::holdSizePreview, onStep = vm::pulseSizePreview)
        }
        com.vibetoon.ui.inspector.ScrubBox("Непр.", p.opacity * 100f, 1f, 100f, { v -> vm.updatePaint { it.copy(opacity = v / 100f) } }, perPx = 0.35f)
        com.vibetoon.ui.inspector.ScrubBox("Жёстк.", p.hardness * 100f, 0f, 100f, { v -> vm.updatePaint { it.copy(hardness = v / 100f) } }, perPx = 0.35f)
        // Stylus sprint: стабилизация 1–10 общая для кисти и ластика (хранится в настройках и резервной копии)
        com.vibetoon.ui.theme.LocalAppSettings.current?.let { stab ->
            com.vibetoon.ui.inspector.ScrubBox("Стаб.", stab.stabilization.toFloat(), 1f, 10f, { v ->
                val level = Math.round(v).coerceIn(1, 10)
                if (level != stab.stabilization) { stab.stabilization = level; stab.saveStylus() }
            }, modifier = Modifier.coachTarget("paint:stab"), perPx = 0.04f)
        }
        // 0.4.4: быстрые настройки пера рядом со стабилизатором (те же, что во вкладке «Стилус»)
        com.vibetoon.ui.theme.LocalAppSettings.current?.let { st ->
            var penMenu by remember { mutableStateOf(false) }
            Box {
                OutlinedButton(onClick = { penMenu = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).coachTarget("paint:pen")) {
                    com.vibetoon.ui.DropText("Стилус")
                }
                androidx.compose.material3.DropdownMenu(expanded = penMenu, onDismissRequest = { penMenu = false }) {
                    Box(Modifier.width(320.dp).padding(horizontal = 12.dp, vertical = 4.dp)) { StylusQuickSettings(st, showStabilizer = true) }
                }
            }
        }
        // 0.3.0: «Скорость → толщина» (общая настройка пера; своя кисть со своим значением - главнее)
        com.vibetoon.ui.theme.LocalAppSettings.current?.let { st ->
            val maxSpeed = com.vibetoon.domain.paint.SpeedThickness.maxFor(p).toFloat()
            com.vibetoon.ui.inspector.ScrubBox("Скор.", st.speedThickness.toFloat().coerceAtMost(maxSpeed), com.vibetoon.domain.paint.SpeedThickness.MIN.toFloat(), maxSpeed, { v ->
                val level = com.vibetoon.domain.paint.SpeedThickness.sanitizePref(Math.round(v))
                if (level != st.speedThickness) { st.speedThickness = level; st.saveStylus() }
            }, perPx = 0.6f)
        }
        if (!isEraser && p.mode == com.vibetoon.domain.paint.StrokeMode.ACCUMULATE)
            com.vibetoon.ui.inspector.ScrubBox("Поток", p.flow * 100f, 1f, 100f, { v -> vm.updatePaint { it.copy(flow = v / 100f) } }, perPx = 0.35f)
    }
    }
    }
}

/**
 * 0.8.22: полоска-хват слева от прокручиваемой панели инструментов. Протяжка по ней прокручивает строку (перо на
 * самой строке сначала решает «прокрутка или ползунок» - см. PenPanelResponse); видна, только когда строка не
 * помещается.
 */
@Composable
internal fun ToolRowGrip(scroll: androidx.compose.foundation.ScrollState) {
    if (scroll.maxValue <= 0) return
    val desc = L("Потяните, чтобы прокрутить панель")
    Box(
        Modifier.padding(start = 4.dp).width(com.vibetoon.domain.input.PenPanelResponse.GRIP_DP.dp).height(34.dp).clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .semantics { contentDescription = desc }
            .pointerInput(scroll) {
                detectHorizontalDragGestures { change, dx -> change.consume(); scroll.dispatchRawDelta(-dx) }
            },
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.DragIndicator, null, Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
    }
}

/** Панель Liquify: размер кисти и откат последнего мазка. */
@Composable
private fun LiquifyToolRow(vm: MainViewModel) {
    val radius by vm.liqRadius.collectAsStateWithLifecycle()
    // 0.3.4: мазки Liquify - в общей истории: кнопка - тот же Undo, что в верхней панели (и наоборот)
    val undo by vm.canUndo.collectAsStateWithLifecycle()
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Liquify: проведите по картинке · кисть ${radius.toInt()}", fontSize = 12.sp, maxLines = 1, softWrap = false)
        com.vibetoon.ui.inspector.ScrubBox("R", radius, 20f, 600f, { vm.setLiqRadius(it) }, log = true)
        OutlinedButton(onClick = vm::liquifyUndo, enabled = undo, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) {
            Text("Откатить мазок", fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
    }
}

/** Панель Perspective: подсказка по FX и сброс перспективы слоя. */
@Composable
private fun PerspToolRow(vm: MainViewModel) {
    val fx by vm.fx.collectAsStateWithLifecycle()
    val overlay by vm.perspOverlay.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val isGroup = rows.any { it.layer.id == selected && it.layer.kind != com.vibetoon.nativebridge.LayerKind.LAYER }
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            if (overlay.isEmpty() && isGroup) "Перспектива для группы: нажмите «Включить для группы»" else if (overlay.isEmpty()) "Перспектива: выберите слой" else if (fx) "Перспектива · FX вкл: углы пишутся в ключи" else "Перспектива · FX выкл: базовая форма",
            fontSize = 12.sp, maxLines = 1, softWrap = false
        )
        if (isGroup && overlay.isEmpty()) OutlinedButton(onClick = vm::enableGroupPerspective,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) {
            Text("Включить для группы", fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
        if (isGroup) OutlinedButton(onClick = vm::prepareGroupDeformationAnchor,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) {
            Text("Подготовить область", fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
        if (isGroup) OutlinedButton(onClick = vm::clearGroupDeformationAnchor,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) {
            Text("Удалить область", fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
        // спринт 36: наклон целого слоя/группы (углы перспективы - искажение, наклон - числами)
        var skewOpen by remember { mutableStateOf<Pair<Float, Float>?>(null) }
        skewOpen?.let { cur -> LayerSkewDialog(cur, onDismiss = { skewOpen = null }, onApply = { kx, ky -> skewOpen = null; vm.skewLayer(kx, ky) }) }
        OutlinedButton(
            onClick = { skewOpen = vm.layerSkewNow() ?: (0f to 0f) }, enabled = overlay.isNotEmpty(),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)
        ) { Text("Наклон…", fontSize = 12.sp, maxLines = 1, softWrap = false) }
        OutlinedButton(
            onClick = vm::straightenLayer, enabled = overlay.isNotEmpty(),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)
        ) { Text("Выпрямить", fontSize = 12.sp, maxLines = 1, softWrap = false) }
        OutlinedButton(
            onClick = vm::resetPersp, enabled = overlay.isNotEmpty(),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)
        ) { Text("Сбросить", fontSize = 12.sp, maxLines = 1, softWrap = false) }
    }
}

/** Спринт 36: меню опорной точки рамки трансформации (сетка 3x3). */
@Composable
private fun TransformAnchorMenu(onPick: (Int, Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { com.vibetoon.ui.DropText("Опорная точка") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for ((a, t) in listOf(
                (1 to 1) to "Центр", (0 to 0) to "Левый верхний угол", (1 to 0) to "Верхний край", (2 to 0) to "Правый верхний угол",
                (0 to 1) to "Левый край", (2 to 1) to "Правый край", (0 to 2) to "Левый нижний угол", (1 to 2) to "Нижний край", (2 to 2) to "Правый нижний угол"
            )) DropdownMenuItem(text = { Text(t) }, onClick = { open = false; onPick(a.first, a.second) })
        }
    }
}

/** 0.6.1: подсказка инструмента «Точки и линии» по состоянию черновика (каждая строка - целиком, для перевода). */
private fun buildHint(b: com.vibetoon.ui.MeshBuildInfo?): String = when {
    b == null -> "Сетка: выберите слой"
    b.erase -> "Удаление: тап по точке убирает её с линиями, по линии - только линию"
    b.points == 0 -> "Ставьте точки по контуру: каждая соединяется с предыдущей"
    b.closed && b.changed -> "Контур замкнут: «Автозаполнение» построит треугольники"
    b.closed -> "Точки сетки: тяните точку, тап по линии добавляет точку на ней"
    else -> "Точек: ${b.points} · замкните контур тапом по первой точке"
}

/** Панель Mesh: сгенерировать сетку с выбранной плотностью и сбросить её. */
@Composable
private fun MeshToolRow(vm: MainViewModel) {
    val overlay by vm.meshOverlay.collectAsStateWithLifecycle()
    val fx by vm.fx.collectAsStateWithLifecycle()
    val tool by vm.meshTool.collectAsStateWithLifecycle()
    // 0.5.9: сетка покадрового слоя принадлежит одному рисунку; на других рисунках - подсказка, где она
    val elsewhere by vm.meshElsewhere.collectAsStateWithLifecycle()
    // 0.6.1: инструмент «Точки и линии» - своя подсказка и кнопки
    val build by vm.meshBuild.collectAsStateWithLifecycle()
    val selectedLayer by vm.selected.collectAsStateWithLifecycle()   // 0.6.2
    val inGroup by vm.meshInGroup.collectAsStateWithLifecycle()   // 0.6.5: выбрана группа со слоем с сеткой внутри
    // 0.8.12 (Бета): 2D-контроллер открыт - правка сетки и пинов ждёт ADD KEY, ключи таймлайна не пишутся
    val padBetaOn by vm.padBeta.collectAsStateWithLifecycle()
    val padOpenNow by vm.padPanel.collectAsStateWithLifecycle()
    val padHold = padBetaOn && padOpenNow
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            when {
                elsewhere > 0 -> "Сетка - на рисунке кадра $elsewhere"
                elsewhere == 0 -> "Рисунок с сеткой удалён"
                inGroup != null -> "Выбрана группа: сетка - у слоя «$inGroup»"
                tool == MeshTool.BUILD -> buildHint(build)
                // 0.6.2: слой выбран, сетки ещё нет - подсказать все способы создать её (а не «выберите слой»)
                overlay.points.isEmpty() && selectedLayer != null -> when (tool) {
                    MeshTool.PAINT -> "Кисть сетки: закрасьте область - в ней появятся вершины"
                    MeshTool.ERASE -> "Сетки нет: стирать нечего"
                    else -> "Сетки нет: «Авто-сетка», «Кисть сетки» или «Точки и линии» → «Автозаполнение»"
                }
                overlay.points.isEmpty() -> "Сетка: выберите слой"
                padHold && (tool == MeshTool.PIN_MOVE || tool == MeshTool.MOVE || tool == MeshTool.SMUDGE) -> "2D-контроллер: правка ждёт ADD KEY, ключи таймлайна не пишутся"
                tool == MeshTool.PIN_ADD -> "Тап по рисунку ставит пин"
                tool == MeshTool.PIN_MOVE -> if (fx) "FX вкл: пин пишется в ключи" else "FX выкл: тяните пин (форма привязки)"
                tool == MeshTool.ADD -> "Тап добавляет вершину"
                tool == MeshTool.DELETE -> "Тап по вершине удаляет её, сетка перестраивается"
                tool == MeshTool.CUT -> "Проведите по сетке: треугольники удаляются"
                tool == MeshTool.SMUDGE -> "Кисть: проведите по сетке, двигаются вершины"
                tool == MeshTool.PAINT -> "Кисть сетки: закрасьте область - в ней появятся вершины"
                tool == MeshTool.ERASE -> "Ластик сетки: проведите - треугольники стираются"
                fx -> "FX вкл: вершины пишутся в ключи"
                else -> "FX выкл: форма привязки"
            },
            fontSize = 12.sp, maxLines = 1, softWrap = false
        )
        if (inGroup != null) OutlinedButton(onClick = vm::selectMeshChild, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) {
            Text("К слою с сеткой", fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
        if (elsewhere > 0) OutlinedButton(onClick = vm::goToMeshDrawing, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) {
            Text("К рисунку с сеткой", fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
        val pin by vm.pinInfo.collectAsStateWithLifecycle()
        val b = build
        if (tool == MeshTool.BUILD && b != null && elsewhere < 0) {
            androidx.compose.material3.FilterChip(selected = !b.erase, onClick = { vm.setMeshBuildErase(false) }, label = { Text("Точки", fontSize = 12.sp) })
            androidx.compose.material3.FilterChip(selected = b.erase, onClick = { vm.setMeshBuildErase(true) }, label = { Text("Удаление", fontSize = 12.sp) })
            OutlinedButton(onClick = vm::meshBuildNewLine, enabled = b.drawing, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Новая линия", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            androidx.compose.material3.FilterChip(selected = b.interior, onClick = { vm.setMeshBuildInterior(!b.interior) }, label = { Text("Внутренние точки", fontSize = 12.sp) })
            Button(onClick = vm::meshBuildFill, enabled = b.points >= 3, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Автозаполнение", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = vm::meshBuildClear, enabled = b.points > 0, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Очистить точки", fontSize = 12.sp, maxLines = 1, softWrap = false) }
        }
        if (tool == MeshTool.SMUDGE) {
            val bm by vm.brushMode.collectAsStateWithLifecycle()
            val br by vm.brushRadius.collectAsStateWithLifecycle()
            for ((mode, label) in listOf(
                com.vibetoon.domain.anim.BrushMath.Mode.GRAB to "Сдвиг", com.vibetoon.domain.anim.BrushMath.Mode.SMOOTH to "Разгладить",
                com.vibetoon.domain.anim.BrushMath.Mode.BLOAT to "Раздуть", com.vibetoon.domain.anim.BrushMath.Mode.PINCH to "Сжать"
            )) androidx.compose.material3.FilterChip(selected = bm == mode, onClick = { vm.setBrushMode(mode) }, label = { Text(label, fontSize = 12.sp) })
            com.vibetoon.ui.inspector.ScrubBox("R", br, 30f, 600f, { vm.setBrushRadius(it) }, log = true,
                onHold = { vm.meshRadiusPreview(it) }, onStep = { vm.meshRadiusPreviewStep() })
        }
        // 0.6.0: кисть и ластик сетки - размер с показом радиуса в середине холста, пока он меняется
        if (tool == MeshTool.PAINT || tool == MeshTool.ERASE) {
            val br by vm.brushRadius.collectAsStateWithLifecycle()
            com.vibetoon.ui.inspector.ScrubBox("R", br, 30f, 600f, { vm.setBrushRadius(it) }, log = true,
                onHold = { vm.meshRadiusPreview(it) }, onStep = { vm.meshRadiusPreviewStep() })
        }
        if (tool == MeshTool.PIN_ADD || tool == MeshTool.PIN_MOVE) {
            Text("Пин ${if (pin.selected >= 0) pin.selected + 1 else "-"}/${pin.count}", fontSize = 12.sp, maxLines = 1, softWrap = false)
            // 0.6.0: несколько независимых цепочек пинов на одном рисунке
            if (pin.chains > 1 || pin.chain > pin.chains) Text("Цепочка ${pin.chain}/${maxOf(pin.chains, pin.chain)}", fontSize = 12.sp, maxLines = 1, softWrap = false)
            OutlinedButton(onClick = vm::pinNewChain, enabled = pin.count > 0, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Новая цепочка", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            androidx.compose.material3.FilterChip(selected = !pin.stiff, onClick = { vm.setPinStiff(false) }, label = { Text("Move", fontSize = 12.sp) })
            androidx.compose.material3.FilterChip(selected = pin.stiff, onClick = { vm.setPinStiff(true) }, label = { Text("Stiff", fontSize = 12.sp) })
            com.vibetoon.ui.inspector.ScrubBox("R", pin.radius, 30f, 2000f, { vm.setPinRadius(it) }, log = true)
            OutlinedButton(onClick = vm::pinAddKey, enabled = pin.selected >= 0, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("◆ Key", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = vm::pinDuplicate, enabled = pin.selected >= 0, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Дубль", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = vm::pinResetAll, enabled = pin.count > 0, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Сброс", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = vm::pinDeleteSelected, enabled = pin.selected >= 0, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("Удалить пин", fontSize = 12.sp, maxLines = 1, softWrap = false) }
        }
        // 0.8.8 (Бета): 2D-контроллер параметров - кнопка есть, только когда «Бета» включена в настройках
        val padBeta by vm.padBeta.collectAsStateWithLifecycle()
        if (padBeta) {
            val padOpen by vm.padPanel.collectAsStateWithLifecycle()
            androidx.compose.material3.FilterChip(selected = padOpen, onClick = { vm.setPadPanel(!padOpen) }, label = { Text("2D-контроллер β", fontSize = 12.sp, maxLines = 1, softWrap = false) },
                modifier = Modifier.coachTarget("pad:open"))
        }
        val high by vm.meshHigh.collectAsStateWithLifecycle()
        androidx.compose.material3.FilterChip(selected = !high, onClick = { vm.setMeshHigh(false) }, label = { Text("Стандарт", fontSize = 12.sp) })
        androidx.compose.material3.FilterChip(selected = high, onClick = { vm.setMeshHigh(true) }, label = { Text("Высокая", fontSize = 12.sp) })
        Button(onClick = vm::generateMeshContour, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).coachTarget("Авто-сетка")) {
            Text("Авто-сетка", fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
        val skinned by vm.skinned.collectAsStateWithLifecycle()
        OutlinedButton(onClick = vm::toggleSkin, enabled = overlay.points.isNotEmpty(), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).coachTarget("mesh:bones")) {
            if (skinned) com.vibetoon.ui.IconText(Icons.Default.Check, "Кости") else Text("Кости", fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
        OutlinedButton(
            onClick = vm::resetMesh, enabled = overlay.points.isNotEmpty() || elsewhere >= 0,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)
        ) { Text("Удалить", fontSize = 12.sp, maxLines = 1, softWrap = false) }
    }
}

/** Панель инструмента Warp: подсказка по режиму FX и сброс деформации слоя. */
@Composable
private fun WarpToolRow(vm: MainViewModel) {
    val fx by vm.fx.collectAsStateWithLifecycle()
    val overlay by vm.warpOverlay.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val isGroup = rows.any { it.layer.id == selected && it.layer.kind != com.vibetoon.nativebridge.LayerKind.LAYER }
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            if (overlay.points.isEmpty() && isGroup) "Warp для группы: нажмите «Включить для группы»" else if (overlay.points.isEmpty()) "Warp: выберите слой" else if (fx) "Warp · FX вкл: точки пишутся в ключи" else "Warp · FX выкл: базовая форма",
            fontSize = 12.sp, maxLines = 1, softWrap = false
        )
        if (isGroup && overlay.points.isEmpty()) OutlinedButton(onClick = vm::enableGroupWarp,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) {
            Text("Включить для группы", fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
        if (isGroup) OutlinedButton(onClick = vm::prepareGroupDeformationAnchor,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) {
            Text("Подготовить область", fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
        if (isGroup) OutlinedButton(onClick = vm::clearGroupDeformationAnchor,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) {
            Text("Удалить область", fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
        OutlinedButton(
            onClick = vm::resetWarp, enabled = overlay.points.isNotEmpty(),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)
        ) { Text("Сбросить", fontSize = 12.sp, maxLines = 1, softWrap = false) }
        if (overlay.points.isNotEmpty()) {
            Text("Раздел X", fontSize = 12.sp, maxLines = 1, softWrap = false)
            OutlinedButton(onClick = { vm.changeWarpGrid(true, -1) }, enabled = overlay.width > 2,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("−") }
            Text("${overlay.width - 1}", fontSize = 12.sp)
            OutlinedButton(onClick = { vm.changeWarpGrid(true, 1) }, enabled = overlay.width < 33,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("+") }
            Text("Раздел Y", fontSize = 12.sp, maxLines = 1, softWrap = false)
            OutlinedButton(onClick = { vm.changeWarpGrid(false, -1) }, enabled = overlay.height > 2,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("−") }
            Text("${overlay.height - 1}", fontSize = 12.sp)
            OutlinedButton(onClick = { vm.changeWarpGrid(false, 1) }, enabled = overlay.height < 33,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) { Text("+") }
        }
        if (overlay.width > 4 || overlay.height > 4)
            Text("Плотный Warp: статический, FX выкл", fontSize = 12.sp, maxLines = 1, softWrap = false)
    }
}

/** Инструменты костей и тумблер Bind Pose / Animation (виден только в режиме «Кости»). */
@Composable
private fun BoneToolRow(vm: MainViewModel) {
    val bindPose by vm.bindPose.collectAsStateWithLifecycle()
    val lasso by vm.lassoLayers.collectAsStateWithLifecycle()
    val boneTool by vm.boneTool.collectAsStateWithLifecycle()
    val selectMode by vm.boneSelectMode.collectAsStateWithLifecycle()
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        // спринт 49: как выбирать слои для привязки - обвести область или касаться конкретных слоёв
        if (boneTool == com.vibetoon.ui.BoneTool.LASSO) {
            FilterChip(modifier = Modifier.coachTarget("bones:lasso"), selected = selectMode == com.vibetoon.domain.input.BoneSelectMode.LASSO,
                onClick = { vm.setBoneSelectMode(com.vibetoon.domain.input.BoneSelectMode.LASSO) },
                label = { Text("Лассо", fontSize = 12.sp, maxLines = 1, softWrap = false) })
            FilterChip(modifier = Modifier.coachTarget("bones:point"), selected = selectMode == com.vibetoon.domain.input.BoneSelectMode.POINT,
                onClick = { vm.setBoneSelectMode(com.vibetoon.domain.input.BoneSelectMode.POINT) },
                label = { Text("Точечный выбор", fontSize = 12.sp, maxLines = 1, softWrap = false) })
        }
        if (lasso.isNotEmpty()) {
            Button(onClick = vm::bindLassoToBone, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).coachTarget("bones:bind")) {
                Text("Привязать (${lasso.size})", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
            OutlinedButton(onClick = vm::clearLasso, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) {
                Icon(Icons.Default.Close, com.vibetoon.ui.i18n.L("Сбросить"), Modifier.size(16.dp))
            }
        }
        OutlinedButton(onClick = vm::autoBind, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).coachTarget("Автопривязка")) {
            Text("Автопривязка", fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
        OutlinedButton(onClick = vm::detachBone, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(32.dp)) {
            Text("Без родителя", fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
        Text("Animation", fontSize = 12.sp, maxLines = 1, softWrap = false,
            color = if (!bindPose) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        Switch(checked = bindPose, onCheckedChange = vm::setBindPose, modifier = Modifier.height(28.dp).coachTarget("Bind Pose"))   // 0.3.0: цель урока костей
        Text("Bind Pose", fontSize = 12.sp, maxLines = 1, softWrap = false,
            color = if (bindPose) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
    }
}

// ---------------------------------------------------------------- левая панель инструментов

enum class ToolId(val title: String, val icon: ImageVector) {
    TRANSFORM("Трансформ", Icons.Default.OpenWith),
    SELECTION("Выделение", Icons.Default.HighlightAlt),
    BRUSH("Кисть", Icons.Default.Brush),
    ERASER("Ластик", com.vibetoon.ui.VtIcons.Eraser),   // 0.8.1: свой значок ластика (наклонный, стёртый конец - контур)
    SMUDGE("Смазка", Icons.Default.Gesture),
    DEFORM("Деформация", com.vibetoon.ui.VtIcons.Deform),   // 0.8.1: кисти деформации (Сжатие, Расширение, Толкание, Вихрь)
    FILL("Заливка", Icons.Default.FormatColorFill),
    LASSO_FILL("Лассо-заливка", Icons.Default.FormatPaint),
    PIPETTE("Пипетка", Icons.Default.Colorize),
    TEXT("Текст", Icons.Default.TextFields),
    PATH("Путь", Icons.Default.Timeline),
    WARP("Warp", Icons.Default.Transform),
    PERSPECTIVE("Перспектива", Icons.Default.CropFree),
    LIQUIFY("Liquify", Icons.Default.WaterDrop)
}

/** Повторное нажатие этих инструментов открывает настройки кисти. */
private val BRUSH_LIKE = setOf(ToolId.BRUSH, ToolId.ERASER, ToolId.SMUDGE)

/** Пакет 12: инструменты с панелью настроек над холстом - повторный тап прячет/показывает её. */
private val TOOLS_WITH_ROW = setOf(ToolId.SELECTION, ToolId.SMUDGE, ToolId.DEFORM, ToolId.FILL, ToolId.LASSO_FILL, ToolId.PIPETTE, ToolId.PATH, ToolId.WARP, ToolId.PERSPECTIVE, ToolId.LIQUIFY)

/** Один значок на левой панели; обычные инструменты и контекстные (кости, сетка) рисуются одинаково. */
@Composable
private fun RailButton(icon: ImageVector, title: String, on: Boolean, coach: Modifier? = null, onClick: () -> Unit) {
    Column(
        Modifier
            .padding(horizontal = 3.dp)
            .fillMaxWidth()
            .then(coach ?: Modifier.coachTarget(title))
            .clip(RoundedCornerShape(8.dp))
            .background(if (on) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, com.vibetoon.ui.i18n.L(title), modifier = Modifier.size(20.dp), tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        Text(title, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Clip, softWrap = false)
    }
}

/** Спринт 60: кнопка панели инструментов - одна для колонки у края и для строки под холстом. */
/** [coach] - своя цель подсветки уроков, если подпись совпадает с другой кнопкой панели (0.8.18: «Кисть» сетки и рисования). */
private class RailItem(val icon: ImageVector, val title: String, val on: Boolean, val dividerAfter: Boolean = false, val coach: Modifier? = null, val onClick: () -> Unit)

/** Инструменты текущего режима: контекстные (Кости / Сетка), затем общие. */
private fun railItems(
    selected: String, boneMode: Boolean, mesh: Boolean, boneTool: BoneTool, meshTool: MeshTool, vm: MainViewModel,
    onPick: (ToolId) -> Unit
): List<RailItem> {
    val out = ArrayList<RailItem>()
    // контекстные инструменты режима
    if (boneMode) {
        out += RailItem(Icons.Default.AddCircleOutline, "+Кость", boneTool == BoneTool.ADD) { vm.setBoneTool(BoneTool.ADD) }
        out += RailItem(Icons.Default.OpenWith, "Кости", boneTool == BoneTool.SELECT) { vm.setBoneTool(BoneTool.SELECT) }
        out += RailItem(Icons.Default.Polyline, "Лассо", boneTool == BoneTool.LASSO, dividerAfter = true) { vm.setBoneTool(BoneTool.LASSO) }
    } else if (mesh) {
        out += RailItem(Icons.Default.PinDrop, "+Пин", meshTool == MeshTool.PIN_ADD) { vm.setMeshTool(MeshTool.PIN_ADD) }
        out += RailItem(Icons.Default.OpenWith, "Пин", meshTool == MeshTool.PIN_MOVE, dividerAfter = true) { vm.setMeshTool(MeshTool.PIN_MOVE) }
        out += RailItem(Icons.Default.ContentCut, "Разрез", meshTool == MeshTool.CUT) { vm.setMeshTool(MeshTool.CUT) }
        // 0.8.18: деформирующая кисть сетки - своя цель подсветки (подпись «Кисть» совпадает с кистью рисования)
        out += RailItem(Icons.Default.Gesture, "Кисть", meshTool == MeshTool.SMUDGE, coach = Modifier.coachTarget("mesh:deform")) { vm.setMeshTool(MeshTool.SMUDGE) }
        // 0.6.0: ручная кисть и ластик сетки
        out += RailItem(Icons.Default.Brush, "Кисть сетки", meshTool == MeshTool.PAINT) { vm.setMeshTool(MeshTool.PAINT) }
        // 0.6.1: ручная сетка по точкам и линиям (как в Live2D) + «Автозаполнение»
        out += RailItem(Icons.Default.Polyline, "Точки и линии", meshTool == MeshTool.BUILD) { vm.setMeshTool(MeshTool.BUILD) }
        out += RailItem(com.vibetoon.ui.VtIcons.Eraser, "Ластик сетки", meshTool == MeshTool.ERASE, dividerAfter = true) { vm.setMeshTool(MeshTool.ERASE) }
    }
    for (t in ToolId.values()) out += RailItem(t.icon, t.title, t.name == selected && !boneMode && !mesh) { onPick(t) }
    return out
}

@Composable
private fun LeftToolbar(
    selected: String, railDp: Float, boneMode: Boolean, mesh: Boolean, boneTool: BoneTool, meshTool: MeshTool, vm: MainViewModel,
    onPick: (ToolId) -> Unit
) {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
        Column(
            Modifier.width(railDp.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            for (it in railItems(selected, boneMode, mesh, boneTool, meshTool, vm, onPick)) {
                RailButton(it.icon, it.title, it.on, it.coach, it.onClick)
                if (it.dividerAfter) HorizontalDivider(Modifier.padding(vertical = 2.dp))
            }
        }
    }
}

/**
 * Спринт 60: строка инструментов под холстом (телефон в портрете). Прокручивается по горизонтали, кнопки не
 * наезжают друг на друга. Режим левши: порядок зеркальный, строка начинается у правого края.
 */
@Composable
private fun BottomToolStrip(items: List<RailItem>, spec: com.vibetoon.domain.ui.EditorLayout.Spec) {
    val ordered = com.vibetoon.domain.ui.EditorLayout.stripOrder(items, spec)
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(com.vibetoon.domain.ui.EditorLayout.TOOL_STRIP_DP.dp), contentAlignment = if (spec.toolsAtEnd) Alignment.CenterEnd else Alignment.CenterStart) {
            Row(
                Modifier.horizontalScroll(rememberScrollState(), reverseScrolling = spec.toolsAtEnd).padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for ((i, it) in ordered.withIndex()) {
                    // разделитель групп остаётся между теми же кнопками и в зеркальном порядке
                    val divBefore = spec.toolsAtEnd && it.dividerAfter && i > 0
                    if (divBefore) androidx.compose.material3.VerticalDivider(Modifier.height(32.dp).padding(horizontal = 2.dp))
                    Box(Modifier.width(56.dp)) { RailButton(it.icon, it.title, it.on, it.coach, it.onClick) }
                    if (!spec.toolsAtEnd && it.dividerAfter) androidx.compose.material3.VerticalDivider(Modifier.height(32.dp).padding(horizontal = 2.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- правая панель

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RightPanel(vm: MainViewModel, add: AddActions, color: Long, onColor: () -> Unit, onClose: () -> Unit, modifier: Modifier) {
    val stub = LocalStub.current
    var tab by rememberSaveable { mutableStateOf(0) }
    // 0.4.3: шаг урока с кнопкой вкладки «Слои» (⊕, «Мультивыбор», «Непр.», «Alpha», «Clip») или «Свойства» («Пивот в центр»)
    // сам переключает вкладку - иначе кнопка шага спрятана на соседней вкладке
    val tabCoach = com.vibetoon.domain.tutorial.CoachMenuTargets.sideTabFor(Coach.session?.steps?.getOrNull(Coach.index)?.targets)
    androidx.compose.runtime.LaunchedEffect(tabCoach) { if (tabCoach != null) tab = tabCoach }
    // спринт 49: поля инспектора прокручиваются над клавиатурой, холст рядом не сжимается
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp, modifier = modifier.keyboardInsetPanel()) {
        Column(Modifier.fillMaxSize()) {
            // свайп вправо по шапке панели (вкладки) закрывает её
            SafeTabRow(
                selectedTabIndex = tab, tabCount = 2,
                modifier = Modifier.height(40.dp).pointerInput(Unit) {
                    var sum = 0f
                    detectHorizontalDragGestures(onDragStart = { sum = 0f }, onDragEnd = { if (sum > 80f) onClose() }) { _, d -> sum += d }
                }
            ) {
                Tab(modifier = Modifier.coachTarget("Слои"), selected = tab == 0, onClick = { tab = 0 }, text = { Text("Слои", fontSize = 13.sp) })
                Tab(modifier = Modifier.coachTarget("Свойства"), selected = tab == 1, onClick = { tab = 1 }, text = { Text("Свойства", fontSize = 13.sp) })
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (tab == 0) LayersTab(vm, add)
                else Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp)) {
                    val selId by vm.selected.collectAsStateWithLifecycle()
                    val boneList by vm.bones.collectAsStateWithLifecycle()
                    val bone = boneList.firstOrNull { it.id == selId }
                    if (bone != null) BoneInspector(vm, bone) else InspectorPanel(vm)
                }
            }
            HorizontalDivider()
            // быстрый доступ: цвет, слои, корзина, снять выделение, Undo/Redo
            val selection by vm.selection.collectAsStateWithLifecycle()
            val canUndo by vm.canUndo.collectAsStateWithLifecycle()
            val canRedo by vm.canRedo.collectAsStateWithLifecycle()
            val playing by vm.playing.collectAsStateWithLifecycle()
            val deleteDrawing = com.vibetoon.ui.theme.LocalAppSettings.current?.quickDeleteDrawing == true
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color(color.toInt()))
                        .border(BorderStroke(2.dp, MaterialTheme.colorScheme.outline), CircleShape)
                        .clickable { onColor() }
                )
                IconButton(onClick = { tab = 0 }, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.Layers, com.vibetoon.ui.i18n.L("Слои"), tint = if (tab == 0) MaterialTheme.colorScheme.primary else androidx.compose.material3.LocalContentColor.current) }
                IconButton(onClick = { vm.undo() }, enabled = canUndo && !playing, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.Undo, com.vibetoon.ui.i18n.L("Отменить")) }
                IconButton(onClick = { vm.redo() }, enabled = canRedo && !playing, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.Redo, com.vibetoon.ui.i18n.L("Повторить")) }
                IconButton(onClick = { vm.quickDelete(deleteDrawing) }, enabled = selection.isNotEmpty() && !playing, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.Delete, com.vibetoon.ui.i18n.L("Удалить")) }
                IconButton(onClick = { vm.selectLayer(null) }, enabled = selection.isNotEmpty(), modifier = Modifier.size(36.dp)) { Icon(Icons.Default.Deselect, com.vibetoon.ui.i18n.L("Снять выделение")) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LayersTab(vm: MainViewModel, add: AddActions) {
    val stub = LocalStub.current
    val rows by vm.rows.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()
    val lprops by vm.layerPropsState.collectAsStateWithLifecycle()
    val bonesList by vm.bones.collectAsStateWithLifecycle()
    val listMode by vm.layersList.collectAsStateWithLifecycle()   // спринт 39: вид «Миниатюры» / «Список»
    val opening by vm.opening.collectAsStateWithLifecycle()   // спринт 47: проект ещё открывается - не «пустой проект»
    var multi by remember { mutableStateOf(false) }   // режим галочек: выбрать несколько слоёв и привязать к кости за одно действие
    var boneMenu by remember { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<Int?>(null) }
    var renameFor by remember { mutableStateOf<Int?>(null) }
    val rowTaps = remember { com.vibetoon.domain.ui.RowTapGate() }
    var symbolModeFor by remember { mutableStateOf<Int?>(null) }
    symbolModeFor?.let { sid ->
        com.vibetoon.ui.motion.AlertDialog(
            onDismissRequest = { symbolModeFor = null },
            title = { Text("Создать символ") },
            text = { Text("Слои как кадры: каждый слой станет отдельным кадром символа, а на кадре появится маркер с именем слоя - удобно для форм рта и анимации по рисункам.\n\nСлои стопкой: все слои остаются вместе и видны одновременно (один составной объект).") },
            confirmButton = { androidx.compose.material3.TextButton({ symbolModeFor = null; vm.createSymbol(sid, asFrames = true) }) { Text("Слои как кадры") } },
            dismissButton = { androidx.compose.material3.TextButton({ symbolModeFor = null; vm.createSymbol(sid, asFrames = false) }) { Text("Слои стопкой") } }
        )
    }
    // Drag & Drop: долгое нажатие на строку и перетаскивание на группу (внутрь) или на слой (рядом с ним)
    var dragId by remember { mutableStateOf<Int?>(null) }
    var dragDy by remember { mutableStateOf(0f) }
    var dragStartIdx by remember { mutableStateOf(0) }
    val rowPx = with(androidx.compose.ui.platform.LocalDensity.current) { 40.dp.toPx() }
    // Пакет 8: автопрокрутка списка при перетаскивании у верхнего/нижнего края (проекты на 60+ слоёв)
    val listScroll = rememberScrollState()
    var listViewportPx by remember { mutableStateOf(0) }
    val rowsNow = androidx.compose.runtime.rememberUpdatedState(rows)
    // строка-цель пересчитывается при каждом движении пальца, но панель (60+ строк) перекомпонуется только при смене цели
    val targetIdx by remember(rowPx) {
        androidx.compose.runtime.derivedStateOf {
            if (dragId == null) -1 else com.vibetoon.domain.input.EdgeAutoScroll.targetIndex(dragStartIdx, dragDy, rowPx, rowsNow.value.size)
        }
    }
    val dragScope = androidx.compose.runtime.rememberCoroutineScope()
    val edgePx = with(androidx.compose.ui.platform.LocalDensity.current) { 56.dp.toPx() }
    val maxStepPx = with(androidx.compose.ui.platform.LocalDensity.current) { 18.dp.toPx() }
    renameFor?.let { rid ->
        // 0.5.3: поле в фокусе, имя выделено целиком (TextRange(0, len)); «Готово» - только если имя изменится
        val current = vm.layerNameOrNull(rid)
        var nm by remember(rid) {
            val (text, sel) = com.vibetoon.domain.ui.CleanLayersSpec.renameStart(current)
            mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(text, androidx.compose.ui.text.TextRange(sel.first, sel.last + 1)))
        }
        val focus = remember(rid) { androidx.compose.ui.focus.FocusRequester() }
        val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
        androidx.compose.runtime.LaunchedEffect(rid) {
            androidx.compose.runtime.withFrameNanos { }   // окно диалога уже на экране
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
        val ok = com.vibetoon.domain.ui.CleanLayersSpec.canRename(nm.text, current)
        com.vibetoon.ui.motion.AlertDialog(
            onDismissRequest = { renameFor = null },
            title = { Text("Имя слоя") },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = nm, onValueChange = { nm = if (it.text.length <= com.vibetoon.domain.ui.CleanLayersSpec.MAX_NAME) it else it.copy(text = it.text.take(com.vibetoon.domain.ui.CleanLayersSpec.MAX_NAME)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { if (ok) vm.renameLayer(rid, nm.text); renameFor = null })
                )
            },
            confirmButton = { TextButton({ vm.renameLayer(rid, nm.text); renameFor = null }, enabled = ok) { Text("Готово") } },
            dismissButton = { TextButton({ renameFor = null }) { Text("Отмена") } }
        )
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (opening) "Загрузка проекта…" else "Слоёв: ${rows.size}", fontSize = 12.sp, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
            // спринт 39: переключатель вида «Миниатюры» / «Список» (запоминается в настройках)
            IconButton(onClick = { vm.setLayersListMode(false) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.ViewModule, com.vibetoon.ui.i18n.L("Миниатюры"), tint = if (!listMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
            IconButton(onClick = { vm.setLayersListMode(true) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.ViewList, com.vibetoon.ui.i18n.L("Список"), tint = if (listMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
            IconButton(onClick = { multi = !multi }, modifier = Modifier.size(36.dp).coachTarget("Мультивыбор")) {   // спринт 53: цель уроков
                Icon(Icons.Default.Checklist, com.vibetoon.ui.i18n.L("Мультивыбор"), tint = if (multi) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            }
            Box {
                IconButton(onClick = { addMenu = true }, modifier = Modifier.size(36.dp).coachTarget("Добавить слой")) { Icon(Icons.Default.AddCircle, com.vibetoon.ui.i18n.L("Добавить слой")) }
                DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                    // 0.4.1: понятные новичку названия вместо «Пиксельный» / «Анимационный (покадровый)»
                    DropdownMenuItem(text = { Text("Слой для рисования") }, onClick = { addMenu = false; vm.addPaintLayer() })
                    DropdownMenuItem(text = { Text("Покадровая анимация (лесенка)") }, onClick = { addMenu = false; vm.addAnimationLayer() })
                    DropdownMenuItem(text = { Text("Векторный") }, onClick = { addMenu = false; vm.addVectorLayer() })
                    DropdownMenuItem(text = { Text("Группа") }, onClick = { addMenu = false; vm.addEmptyGroup() })
                    DropdownMenuItem(text = { Text("Фон") }, onClick = { addMenu = false; vm.addBackgroundLayer() })
                    DropdownMenuItem(text = { Text("Аудио") }, onClick = { addMenu = false; add.audio() })
                    DropdownMenuItem(text = { Text("Видео") }, onClick = { addMenu = false; add.video() })
                    DropdownMenuItem(text = { Text("Изображение") }, onClick = { addMenu = false; add.image() })
                    DropdownMenuItem(text = { Text("Секвенция картинок") }, onClick = { addMenu = false; add.sequence(false) })
                    DropdownMenuItem(text = { Text("Текст") }, onClick = { addMenu = false; add.text() })
                    DropdownMenuItem(text = { Text("Камера (Pan & Zoom)") }, onClick = { addMenu = false; vm.addCameraLayer() })
                    DropdownMenuItem(text = { Text("Transform Layer (null)") }, onClick = { addMenu = false; vm.addNullLayer() })
                    DropdownMenuItem(text = { Text("Слой-путь (Path)") }, onClick = { addMenu = false; vm.addPathLayer() })      // спринт 38
                    DropdownMenuItem(text = { Text("Слой костей (Bones)") }, onClick = { addMenu = false; vm.addBoneLayer() })
                }
            }
        }
        if (multi && selection.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { vm.deleteSelected() }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp), modifier = Modifier.height(32.dp)) {
                com.vibetoon.ui.IconText(Icons.Default.Delete, "Удалить выбранные (${selection.size})", 11.sp)
            }
            // спринт 54: «Слить в один слой» - первым и отдельно от «Сгруппировать (папка)», чтобы не перепутать
            OutlinedButton(onClick = { vm.mergeSelected() }, enabled = selection.size >= 2, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp), modifier = Modifier.height(32.dp)) {
                com.vibetoon.ui.IconText(Icons.Default.MergeType, "Слить в один слой", 11.sp)
            }
            OutlinedButton(onClick = { vm.groupSelected() }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp), modifier = Modifier.height(32.dp)) {
                com.vibetoon.ui.IconText(Icons.Default.Folder, "Сгруппировать (папка)", 11.sp)
            }
            Box {
                OutlinedButton(onClick = { boneMenu = true }, enabled = bonesList.isNotEmpty(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp), modifier = Modifier.height(32.dp)) {
                    com.vibetoon.ui.DropText("Привязать к кости (${selection.size})", 11.sp)
                }
                DropdownMenu(expanded = boneMenu, onDismissRequest = { boneMenu = false }) {
                    for (b in bonesList) DropdownMenuItem(text = { Text("Кость: ${com.vibetoon.ui.i18n.boneDisplayName(b.name)}") }, onClick = { boneMenu = false; vm.setParent(b.id) })
                }
            }
            TextButton(onClick = { vm.setParent(null) }) { Text("Отвязать", fontSize = 11.sp) }
            if (bonesList.isEmpty()) Text("Костей нет: создайте кость инструментом «Кости»", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
        }
        if (listMode) LayerListBody(
            vm, rows, selection, lprops, bonesList, multi, menuFor, stub, Modifier.weight(1f).fillMaxWidth(),
            onMenu = { menuFor = it }, onMulti = { multi = true }, onRename = { renameFor = it }, onSymbolMode = { symbolModeFor = it }
        ) else Column(Modifier.weight(1f).fillMaxWidth().onSizeChanged { listViewportPx = it.height }.verticalScroll(listScroll)) {
            if (rows.isEmpty() && !opening) Text(
                "Слоёв пока нет. Нажмите «+» вверху, чтобы добавить PSD, картинку, видео или текст.",
                fontSize = 12.sp, modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
            for ((rowIdx, r) in rows.withIndex()) {
                val l = r.layer
                val sel = l.id in selection
                val isDrag = dragId == l.id
                val isTarget = dragId != null && rowIdx == targetIdx && !isDrag
                val swipe = androidx.compose.material3.rememberSwipeToDismissBoxState(confirmValueChange = { v ->
                    when (v) {
                        androidx.compose.material3.SwipeToDismissBoxValue.EndToStart -> menuFor = l.id   // влево: Lock / Duplicate / Delete
                        androidx.compose.material3.SwipeToDismissBoxValue.StartToEnd -> vm.toggleSelect(l.id)   // вправо: мультивыбор
                        else -> {}
                    }
                    false
                })
                androidx.compose.material3.SwipeToDismissBox(
                    state = swipe,
                    backgroundContent = {
                        Row(
                            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Checklist, com.vibetoon.ui.i18n.L("Мультивыбор"))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.Lock, com.vibetoon.ui.i18n.L("Замок")); Icon(Icons.Default.ContentCopy, com.vibetoon.ui.i18n.L("Дублировать")); Icon(Icons.Default.Delete, com.vibetoon.ui.i18n.L("Удалить"))
                            }
                        }
                    }
                ) {
                  Box {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .height(40.dp)
                            .graphicsLayer { translationY = if (isDrag) dragDy else 0f; alpha = if (isDrag) 0.6f else 1f }
                            .background(
                                when {
                                    isTarget && r.isGroup -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)
                                    isTarget -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f)
                                    sel -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                    else -> androidx.compose.ui.graphics.Color.Transparent
                                }
                            )
                            .combinedClickable(
                                onClick = {
                                    // 0.8.5: двойной тап по строке - «Имя слоя», как на таймлайне (RowTapGate); обычный тап - сразу
                                    val t = if (multi || vm.playing.value) null else rowTaps.onTap(l.id, android.os.SystemClock.uptimeMillis(), willToggle = r.isGroup)
                                    if (t != null && t.double) { if (t.revertToggle) vm.toggleGroup(l.id); renameFor = l.id }
                                    else if (multi) vm.toggleSelect(l.id) else if (r.isGroup) vm.toggleGroup(l.id) else vm.selectLayer(l.id)
                                },
                                onLongClick = { rowTaps.reset(); menuFor = l.id }   // долгое нажатие: только контекстное меню; порядок меняется за ручку
                            )
                            .padding(start = (4 + 10 * r.depth).dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (multi) Icon(if (sel) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked, com.vibetoon.ui.i18n.L("Выбрать"), tint = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), modifier = Modifier.padding(end = 4.dp).size(24.dp).clickable { vm.toggleSelect(l.id) })
                        Icon(
                            if (lprops[l.id]?.visible == false) Icons.Default.VisibilityOff else Icons.Default.Visibility, com.vibetoon.ui.i18n.L("Видимость"),
                            modifier = Modifier.size(20.dp).clickable { vm.toggleVisible(l.id) }
                        )
                        Box(
                            Modifier.padding(horizontal = 6.dp).size(26.dp).clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            val type = vm.layerType(l.id)
                            val thumb = vm.thumbs[l.id]
                            if (!r.isGroup) androidx.compose.runtime.LaunchedEffect(l.id, thumb) {
                                var tries = 0
                                while (vm.thumbs[l.id] == null && tries < 40) { vm.requestThumb(l.id); kotlinx.coroutines.delay(800); tries++ }
                            }
                            if (thumb != null) androidx.compose.foundation.Image(
                                thumb, com.vibetoon.ui.i18n.L(type), modifier = Modifier.fillMaxSize().thumbnailChecker(com.vibetoon.ui.theme.LocalAppSettings.current?.checkerThumbnails == true), contentScale = androidx.compose.ui.layout.ContentScale.Fit
                            ) else Icon(
                                when (type) {
                                    "Текст" -> Icons.Default.TextFields; "Картинка" -> Icons.Default.Image; "Видео" -> Icons.Default.Videocam
                                    "Группа" -> Icons.Default.Folder; "Путь" -> Icons.Default.Timeline; "Слой костей" -> Icons.Default.AccountTree
                                    else -> Icons.Default.Layers
                                }, com.vibetoon.ui.i18n.L(type), modifier = Modifier.size(16.dp)
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (r.isGroup) Icon(if (r.expanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight, null, Modifier.size(14.dp))
                                Text(l.name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            val lp = lprops[l.id]
                            // 0.4.2: названия режима и значков - через таблицу строк (RU/EN/zh-CN), как в панели чистого холста
                            val blendName = if (lp != null && lp.blend != "norm") L(com.vibetoon.domain.ui.CleanLayersSpec.blendTitle(lp.blend)) else ""
                            val alphaName = L("Alpha"); val clipName = L("Clip")
                            val extra = (if (lp == null) "" else buildString {
                                if (blendName.isNotEmpty()) append(" · $blendName")
                                if (lp.opacity < 0.995f) append(" · ${(lp.opacity * 100).toInt()}%")
                                if (lp.alphaLock) append(" · $alphaName")
                                if (lp.clip) append(" · $clipName")
                                // спринт 38: маска слоя и прикрепление к пути видны в строке слоя
                                if (lp.mask >= 0) append(" · " + com.vibetoon.ui.i18n.L(if (lp.maskOff) "Маска выкл." else if (lp.maskInvert) "Маска (инверсия)" else "Маска"))
                                if (lp.path >= 0) append(" · " + com.vibetoon.ui.i18n.L("На пути"))
                            }) + (if (vm.maskTargetOf(l.id) != null) " · " + com.vibetoon.ui.i18n.L("Слой-маска") else "")
                            Text(vm.layerType(l.id) + extra, fontSize = 9.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
                        }
                        Box(
                            Modifier.width(36.dp).fillMaxHeight().pointerInput(l.id) {
                                // Ручка забирает нажатие сразу (consume): родительский combinedClickable не успевает открыть контекстное меню,
                                // перетаскивание Z-порядка начинается с первого касания и работает и без движения до долгого нажатия
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()
                                    val list = rowsNow.value
                                    dragId = l.id; dragDy = 0f; dragStartIdx = list.indexOfFirst { it.layer.id == l.id }
                                    val downY = down.position.y
                                    // палец у края окна списка - список едет сам, строка остаётся под пальцем
                                    val auto = dragScope.dragEdgeAutoScroll(listScroll, { listViewportPx }, edgePx, maxStepPx,
                                        { com.vibetoon.domain.input.EdgeAutoScroll.contentPos(dragStartIdx, rowPx, downY, dragDy) - listScroll.value }) { used -> dragDy += used }
                                    val lifted = try { drag(down.id) { ch -> dragDy += ch.positionChange().y; ch.consume() } } finally { auto.cancel() }
                                    val t = com.vibetoon.domain.input.EdgeAutoScroll.targetIndex(dragStartIdx, dragDy, rowPx, list.size)
                                    val target = list.getOrNull(t)?.layer?.id
                                    if (lifted && dragStartIdx >= 0 && t != dragStartIdx && target != null && target != l.id) vm.dropLayer(l.id, target)
                                    dragId = null; dragDy = 0f
                                }
                            },
                            contentAlignment = Alignment.Center
                        ) { Text("≡", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)) }
                        Icon(
                            if (lprops[l.id]?.locked == true) Icons.Default.Lock else Icons.Default.LockOpen, com.vibetoon.ui.i18n.L("Замок"),
                            modifier = Modifier.size(18.dp).clickable { vm.toggleLocked(l.id) }
                        )
                    }
                    LayerContextMenu(vm, l, menuFor == l.id, selection, stub, onClose = { menuFor = null }, onMulti = { multi = true }, onRename = { renameFor = it }, onSymbolMode = { symbolModeFor = it })
                  }
                }
            }
        }
        // 0.4.9: звуковые дорожки - в этом же списке, под слоями: нота вместо миниатюры, имя, начало и длина; тап
        // выбирает дорожку (верхняя корзина её удаляет), динамик - звук, ⋮ - сдвиг, порядок, удаление
        PanelAudioSection(vm, selection, multi, rowsCount = rows.size)
        val single = selection.singleOrNull()
        val selRow = rows.firstOrNull { it.layer.id == single }
        if (single != null && selRow != null) {
            HorizontalDivider()
            LayerPropsPanel(vm, single, selRow.isGroup, lprops)
        }
    }
}

/**
 * 0.4.9: раздел «Звук» обычной панели «Слои» ([com.vibetoon.domain.ui.LayerPanelAudio]): строки дорожек под списком
 * слоёв (в виде «Миниатюры» и «Список»), до [com.vibetoon.domain.ui.LayerPanelAudio.VISIBLE_ROWS] строк без прокрутки.
 */
@Composable
private fun PanelAudioSection(vm: MainViewModel, selection: Set<Int>, multi: Boolean, rowsCount: Int) {
    val audio by vm.audioTracks.collectAsStateWithLifecycle()
    if (audio.isEmpty()) return
    val clips by vm.clips.collectAsStateWithLifecycle()
    val anim by vm.animation.collectAsStateWithLifecycle()
    val playing by vm.playing.collectAsStateWithLifecycle()
    val fps = anim.settings.fps
    HorizontalDivider()
    Text(com.vibetoon.domain.ui.LayerPanelAudio.header(audio.size), fontSize = 12.sp,
        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
        modifier = Modifier.padding(start = 8.dp, top = 4.dp, bottom = 2.dp))
    Column(
        Modifier.fillMaxWidth().heightIn(max = com.vibetoon.domain.ui.LayerPanelAudio.maxHeightDp(audio.size).dp)
            .verticalScroll(rememberScrollState()).padding(horizontal = 6.dp),
        verticalArrangement = Arrangement.spacedBy(com.vibetoon.domain.ui.LayerPanelAudio.GAP_DP.dp)
    ) {
        for ((index, a) in audio.withIndex()) {
            AudioRow(vm, a, index, audio.size, a.id in selection, clips[a.id]?.start ?: 0, fps, -1,   // кадр - в самом меню ⋮
                com.vibetoon.domain.ui.LayerPanelAudio.ROW_DP, com.vibetoon.domain.ui.LayerPanelAudio.THUMB_DP, !playing,
                coach = com.vibetoon.domain.ui.LayerPanelAudio.COACH,
                onSelect = { if (multi) vm.toggleSelect(a.id) else vm.selectLayer(a.id) })
        }
    }
}

/**
 * Спринт 39: вид панели слоёв «Список» - компактные строки без миниатюр, поиск по имени, фильтры по типу,
 * папки (свернуть/развернуть все), маски (вкл/инверсия прямо в строке), слои-пути (сколько слоёв на пути) и
 * кости внутри слоя костей (тап выбирает кость). Порядок меняется стрелками у выбранного слоя или через меню.
 * Спринт 40: и перетаскиванием за ручку ≡ (LayerListDrag): бросок на группу - внутрь, на слой - на его место, у края
 * список прокручивается сам; при поиске/фильтре ручки нет.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LayerListBody(
    vm: MainViewModel, rows: List<com.vibetoon.domain.model.TreeRow>, selection: Set<Int>,
    lprops: Map<Int, com.vibetoon.domain.model.LayerProps>, bones: List<com.vibetoon.domain.project.Bone>,
    multi: Boolean, menuFor: Int?, stub: (String) -> Unit, modifier: Modifier,
    onMenu: (Int?) -> Unit, onMulti: () -> Unit, onRename: (Int) -> Unit, onSymbolMode: (Int) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val opening by vm.opening.collectAsStateWithLifecycle()   // спринт 47
    var filterName by rememberSaveable { mutableStateOf(com.vibetoon.domain.model.LayerListView.Filter.ALL.name) }
    val filter = com.vibetoon.domain.model.LayerListView.Filter.values().firstOrNull { it.name == filterName } ?: com.vibetoon.domain.model.LayerListView.Filter.ALL
    var bonesCollapsed by remember { mutableStateOf(setOf<Int>()) }
    val full = remember(rows, lprops) { vm.treeRowsExpanded() }
    val infoById = remember(full) { full.associate { it.layer.id to it.layer } }
    fun entryOf(r: com.vibetoon.domain.model.TreeRow): com.vibetoon.domain.model.LayerListView.Entry {
        val id = r.layer.id
        val lp = lprops[id]
        return com.vibetoon.domain.model.LayerListView.Entry(
            id, r.layer.name, r.depth, r.layer.parentId, com.vibetoon.domain.model.LayerListView.categoryOf(vm.layerType(id)),
            isGroup = r.isGroup, mask = (lp != null && lp.mask >= 0) || vm.maskTargetOf(id) != null
        )
    }
    val bonesByLayer = remember(bones) { bones.filter { it.layer != 0 }.groupBy { it.layer }.mapValues { (_, list) -> list.map { it.id to it.name } } }
    val shown = remember(rows, full, lprops, bonesByLayer, bonesCollapsed, filter, query) {
        com.vibetoon.domain.model.LayerListView.apply(
            com.vibetoon.domain.model.LayerListView.withBones(rows.map { entryOf(it) }, bonesByLayer, bonesCollapsed),
            com.vibetoon.domain.model.LayerListView.withBones(full.map { entryOf(it) }, bonesByLayer),
            filter, query
        )
    }
    val searching = com.vibetoon.domain.model.LayerListView.active(filter, query)
    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
    // спринт 40: перетаскивание за ручку ≡ (строка слоя 32 dp, кости 30 dp), автопрокрутка у края списка
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val dens = androidx.compose.ui.platform.LocalDensity.current
    val layerRowPx = with(dens) { 32.dp.toPx() }
    val boneRowPx = with(dens) { 30.dp.toPx() }
    val listEdgePx = with(dens) { 48.dp.toPx() }
    val listStepPx = with(dens) { 16.dp.toPx() }
    var listDragId by remember { mutableStateOf<Int?>(null) }
    var listDragDy by remember { mutableStateOf(0f) }
    var listDragStart by remember { mutableStateOf(-1) }
    val shownNow = androidx.compose.runtime.rememberUpdatedState(shown)
    val listDragScope = androidx.compose.runtime.rememberCoroutineScope()
    val listTarget by remember(layerRowPx, boneRowPx) {
        androidx.compose.runtime.derivedStateOf {
            val id = listDragId ?: return@derivedStateOf -1
            val es = shownNow.value.map { it.entry }
            com.vibetoon.domain.model.LayerListDrag.dropTarget(es, es.map { if (it.bone) boneRowPx else layerRowPx }, listDragStart, listDragDy, id) ?: -1
        }
    }
    Column(modifier) {
        androidx.compose.material3.OutlinedTextField(
            value = query, onValueChange = { query = it.take(60) }, singleLine = true,
            placeholder = { Text("Поиск слоя", fontSize = 12.sp) },
            leadingIcon = { Icon(Icons.Default.Search, com.vibetoon.ui.i18n.L("Поиск слоя"), modifier = Modifier.size(18.dp)) },
            trailingIcon = { if (query.isNotEmpty()) Icon(Icons.Default.Close, com.vibetoon.ui.i18n.L("Очистить поиск"), modifier = Modifier.size(18.dp).clickable { query = "" }) },
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = 44.dp)
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            for (f in com.vibetoon.domain.model.LayerListView.Filter.values())
                FilterChip(selected = f == filter, onClick = { filterName = f.name }, label = { Text(f.title, fontSize = 11.sp, maxLines = 1, softWrap = false) }, modifier = Modifier.height(28.dp))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(com.vibetoon.domain.model.LayerListView.countLabel(shown, full.size, filter, query), fontSize = 11.sp, color = dim, modifier = Modifier.weight(1f))
            IconButton(onClick = { vm.setAllGroupsCollapsed(true); bonesCollapsed = bonesByLayer.keys }, enabled = !searching, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.UnfoldLess, com.vibetoon.ui.i18n.L("Свернуть все"), modifier = Modifier.size(18.dp)) }
            IconButton(onClick = { vm.setAllGroupsCollapsed(false); bonesCollapsed = emptySet() }, enabled = !searching, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.UnfoldMore, com.vibetoon.ui.i18n.L("Развернуть все"), modifier = Modifier.size(18.dp)) }
        }
        if (shown.isEmpty() && !opening) Text(
            if (searching) "Ничего не найдено: измените поиск или фильтр" else "Слоёв пока нет. Нажмите «+» вверху, чтобы добавить PSD, картинку, видео или текст.",
            fontSize = 12.sp, modifier = Modifier.padding(12.dp), color = dim
        )
        if (searching) Text("Перетаскивание слоёв выключено во время поиска и фильтра", fontSize = 10.sp, color = dim, modifier = Modifier.padding(horizontal = 12.dp))
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().weight(1f), state = listState) {
            items(shown.size, key = { i -> (if (shown[i].entry.bone) "b" else "l") + shown[i].entry.id }) { i ->
                val sh = shown[i]
                val e = sh.entry
                val sel = e.id in selection
                val isListDrag = !e.bone && listDragId == e.id
                val isListTarget = !e.bone && listDragId != null && listTarget == e.id
                val rowColor = when {
                    isListTarget && e.isGroup -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)
                    isListTarget -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f)
                    sel -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                    else -> androidx.compose.ui.graphics.Color.Transparent
                }
                if (e.bone) {
                    // строка кости: тап - режим «Кости» и выбор этой кости
                    Row(
                        Modifier.fillMaxWidth().height(30.dp).background(rowColor).clickable { vm.selectBoneRow(e.id) }.padding(start = (8 + 12 * e.depth).dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Straighten, com.vibetoon.ui.i18n.L("Кость"), modifier = Modifier.size(14.dp), tint = dim)
                        Text(com.vibetoon.ui.i18n.boneDisplayName(e.name), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 6.dp).weight(1f), color = if (sh.matched) MaterialTheme.colorScheme.onSurface else dim)
                    }
                    return@items
                }
                val l = infoById[e.id] ?: rows.firstOrNull { it.layer.id == e.id }?.layer ?: return@items
                val lp = lprops[e.id]
                val type = vm.layerType(e.id)
                Box(Modifier.zIndex(if (isListDrag) 1f else 0f)) {
                    Row(
                        Modifier.fillMaxWidth().height(32.dp)
                            .graphicsLayer { translationY = if (isListDrag) listDragDy else 0f; alpha = if (isListDrag) 0.7f else 1f }
                            .background(if (isListDrag) MaterialTheme.colorScheme.surface else androidx.compose.ui.graphics.Color.Transparent)
                            .background(rowColor)
                            .combinedClickable(
                                onClick = { if (multi) vm.toggleSelect(e.id) else vm.selectLayer(e.id) },
                                onLongClick = { onMenu(e.id) }
                            )
                            .padding(start = (4 + 12 * e.depth).dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (multi) Icon(if (sel) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked, com.vibetoon.ui.i18n.L("Выбрать"), tint = if (sel) MaterialTheme.colorScheme.primary else dim, modifier = Modifier.padding(end = 2.dp).size(20.dp).clickable { vm.toggleSelect(e.id) })
                        val foldable = e.isGroup || e.category == com.vibetoon.domain.model.LayerListView.Category.BONES && bonesByLayer.containsKey(e.id)
                        val expanded = if (e.isGroup) rows.firstOrNull { it.layer.id == e.id }?.expanded ?: true else e.id !in bonesCollapsed
                        Box(Modifier.size(20.dp).then(if (foldable && !searching) Modifier.clickable {
                            if (!e.isGroup) bonesCollapsed = if (e.id in bonesCollapsed) bonesCollapsed - e.id else bonesCollapsed + e.id
                            if (e.isGroup) vm.toggleGroup(e.id)
                        } else Modifier), contentAlignment = Alignment.Center) {
                            if (foldable) Icon(if (expanded || searching) Icons.Default.ExpandMore else Icons.Default.ChevronRight, com.vibetoon.ui.i18n.L("Свернуть / развернуть"), modifier = Modifier.size(16.dp))
                        }
                        Icon(
                            when (type) {
                                "Текст" -> Icons.Default.TextFields; "Картинка" -> Icons.Default.Image; "Видео" -> Icons.Default.Videocam; "Аудио" -> Icons.Default.Audiotrack
                                "Группа" -> Icons.Default.Folder; "Символ" -> Icons.Default.Widgets; "Путь" -> Icons.Default.Timeline; "Слой костей" -> Icons.Default.AccountTree
                                "Вектор" -> Icons.Default.Gesture; "Камера" -> Icons.Default.Videocam
                                else -> Icons.Default.Brush
                            }, com.vibetoon.ui.i18n.L(type), modifier = Modifier.padding(horizontal = 4.dp).size(16.dp), tint = dim
                        )
                        Text(
                            l.name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                            color = if (sh.matched) MaterialTheme.colorScheme.onSurface else dim,
                            fontWeight = if (searching && sh.matched) androidx.compose.ui.text.font.FontWeight.Bold else null
                        )
                        // маска слоя: включить/выключить и инверсия прямо в строке
                        if (lp != null && lp.mask >= 0) {
                            Icon(Icons.Default.Masks, com.vibetoon.ui.i18n.L(if (lp.maskOff) "Маска выкл." else "Маска"), tint = if (lp.maskOff) dim else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp).clickable { vm.setMaskEnabled(e.id, lp.maskOff) }.padding(4.dp))
                            Icon(Icons.Default.InvertColors, com.vibetoon.ui.i18n.L("Маска (инверсия)"), tint = if (lp.maskInvert) MaterialTheme.colorScheme.primary else dim,
                                modifier = Modifier.size(26.dp).clickable { vm.setMaskInvert(e.id, !lp.maskInvert) }.padding(4.dp))
                        }
                        if (vm.maskTargetOf(e.id) != null) Text(com.vibetoon.ui.i18n.L("Слой-маска"), fontSize = 9.sp, color = dim, modifier = Modifier.padding(horizontal = 2.dp))
                        if (lp != null && lp.path >= 0) Text(com.vibetoon.ui.i18n.L("На пути"), fontSize = 9.sp, color = dim, modifier = Modifier.padding(horizontal = 2.dp))
                        if (e.category == com.vibetoon.domain.model.LayerListView.Category.PATH) {
                            val n = lprops.values.count { it.path == e.id }
                            if (n > 0) Text("Слоёв на пути: $n", fontSize = 9.sp, color = dim, modifier = Modifier.padding(horizontal = 2.dp))
                        }
                        if (sel && selection.size == 1 && !multi) {
                            Icon(Icons.Default.ArrowUpward, com.vibetoon.ui.i18n.L("Выше"), modifier = Modifier.size(28.dp).clickable { vm.moveLayerStep(e.id, up = true) }.padding(5.dp))
                            Icon(Icons.Default.ArrowDownward, com.vibetoon.ui.i18n.L("Ниже"), modifier = Modifier.size(28.dp).clickable { vm.moveLayerStep(e.id, up = false) }.padding(5.dp))
                        }
                        Icon(
                            if (lp?.visible == false) Icons.Default.VisibilityOff else Icons.Default.Visibility, com.vibetoon.ui.i18n.L("Видимость"),
                            modifier = Modifier.size(28.dp).clickable { vm.toggleVisible(e.id) }.padding(5.dp)
                        )
                        Icon(
                            if (lp?.locked == true) Icons.Default.Lock else Icons.Default.LockOpen, com.vibetoon.ui.i18n.L("Замок"),
                            modifier = Modifier.size(28.dp).clickable { vm.toggleLocked(e.id) }.padding(5.dp)
                        )
                        // спринт 40: ручка ≡ - перетаскивание слоя (как в виде «Миниатюры»): бросок на группу - внутрь, на слой - на его место
                        val dragDesc = com.vibetoon.ui.i18n.L("Перетащить слой")
                        if (com.vibetoon.domain.model.LayerListDrag.canDrag(e, searching, multi)) Box(
                            Modifier.width(32.dp).fillMaxHeight().semantics { contentDescription = dragDesc }.pointerInput(e.id) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()
                                    val start = shownNow.value.indexOfFirst { !it.entry.bone && it.entry.id == e.id }
                                    if (start < 0) return@awaitEachGesture
                                    listDragId = e.id; listDragDy = 0f; listDragStart = start
                                    val rowTop = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == start }?.offset?.toFloat() ?: 0f
                                    val downY = down.position.y
                                    var scrolled = 0f
                                    val auto = listDragScope.launch {
                                        while (true) {
                                            kotlinx.coroutines.delay(16)
                                            val pos = rowTop + downY + listDragDy - scrolled
                                            val v = com.vibetoon.domain.input.EdgeAutoScroll.velocity(pos, listState.layoutInfo.viewportSize.height, listEdgePx, listStepPx,
                                                listState.canScrollBackward, listState.canScrollForward)
                                            if (v != 0f) {
                                                val used = listState.scrollBy(v)
                                                if (used != 0f) { scrolled += used; listDragDy += used }
                                            }
                                        }
                                    }
                                    val lifted = try { drag(down.id) { ch -> listDragDy += ch.positionChange().y; ch.consume() } } finally { auto.cancel() }
                                    val es = shownNow.value.map { it.entry }
                                    val target = com.vibetoon.domain.model.LayerListDrag.dropTarget(es, es.map { if (it.bone) boneRowPx else layerRowPx }, start, listDragDy, e.id)
                                    listDragId = null; listDragDy = 0f; listDragStart = -1
                                    if (lifted && target != null) vm.dropLayer(e.id, target)
                                }
                            },
                            contentAlignment = Alignment.Center
                        ) { Text("≡", fontSize = 18.sp, color = dim) }
                    }
                    LayerContextMenu(vm, l, menuFor == e.id, selection, stub, onClose = { onMenu(null) }, onMulti = onMulti, onRename = onRename, onSymbolMode = onSymbolMode)
                }
            }
        }
    }
}

/** Контекстное меню слоя (долгое нажатие): общее для вида «Миниатюры» и «Список» (спринт 39). */
@Composable
private fun LayerContextMenu(
    vm: MainViewModel, l: com.vibetoon.nativebridge.LayerInfo, expanded: Boolean, selection: Set<Int>, stub: (String) -> Unit,
    onClose: () -> Unit, onMulti: () -> Unit, onRename: (Int) -> Unit, onSymbolMode: (Int) -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onClose) {
        for (title in listOf(
            "Выбрать несколько", "Переименовать", "Заблокировать / разблокировать", "Копировать", "Вставить выше",
            "Дублировать", "Наверх группы", "Вниз группы", "Удалить", "Очистить", "Маска вкл/выкл",
            "Растрировать", "Слить вниз", "Слить все видимые", "Создать символ"
        ) + (if (vm.isSymbolInstance(l.id)) listOf("Редактировать символ", "Выбрать маркер (фонему)") else emptyList())
          + (if (vm.maskOf(l.id) == null && vm.maskTargetOf(l.id) == null && vm.mediaKindOf(l.id).let { it == null || it == com.vibetoon.domain.project.MediaKind.IMAGE || it == com.vibetoon.domain.project.MediaKind.TEXT || it == com.vibetoon.domain.project.MediaKind.VIDEO || it == com.vibetoon.domain.project.MediaKind.GROUP || it == com.vibetoon.domain.project.MediaKind.SYMBOL }) listOf("Добавить маску слоя") else emptyList())
          + (if (vm.maskOf(l.id) != null) listOf("Удалить маску слоя") else emptyList())) {
            DropdownMenuItem(text = { Text(title) }, onClick = {
                onClose()
                when (title) {
                    "Выбрать несколько" -> { onMulti(); if (l.id !in selection) vm.toggleSelect(l.id) }
                    "Переименовать" -> onRename(l.id)
                    "Заблокировать / разблокировать" -> vm.toggleLocked(l.id)
                    "Копировать" -> vm.copyLayer(l.id)
                    "Вставить выше" -> vm.pasteAbove(l.id)
                    "Дублировать" -> { vm.selectLayer(l.id); vm.duplicateSelected() }
                    "Наверх группы" -> vm.moveLayerToEdge(l.id, top = true)   // пакет 25: PSD и медиа вперемешку
                    "Вниз группы" -> vm.moveLayerToEdge(l.id, top = false)
                    "Удалить" -> { vm.selectLayer(l.id); vm.deleteSelected() }
                    "Очистить" -> vm.clearLayer(l.id)
                    "Маска вкл/выкл" -> vm.toggleClipMask(l.id)
                    "Растрировать" -> vm.rasterizeLayer(l.id)
                    "Слить вниз" -> vm.mergeDown(l.id)
                    "Слить все видимые" -> vm.mergeVisible()
                    "Создать символ" -> if (selection.size >= 2 && l.id in selection) onSymbolMode(l.id) else vm.createSymbol(l.id)
                    "Редактировать символ" -> vm.enterSymbol(l.id)
                    "Выбрать маркер (фонему)" -> vm.openMarkerPanel(l.id)
                    "Добавить маску слоя" -> vm.addLayerMask(l.id)
                    "Удалить маску слоя" -> vm.deleteMask(l.id)
                    else -> stub(title)
                }
            })
        }
    }
}

/**
 * Свойства выбранного слоя: Opacity, Blend Mode, Alpha Lock (кисть рисует только по непрозрачным пикселям)
 * и Clipping Mask (слой обтравливается по альфе слоя под ним). Alpha Lock и обтравка - только у слоёв, не у групп.
 */
@Composable
private fun LayerPropsPanel(vm: MainViewModel, id: Int, isGroup: Boolean, all: Map<Int, com.vibetoon.domain.model.LayerProps>) {
    val p = all[id] ?: vm.layerPropsOf(id)
    var blendMenu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        // 0.4.3: цели уроков («Непр.», режим наложения, «Alpha», «Clip») - урок сам открывает правую панель на вкладке «Слои»
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.coachTarget("layer:opacity")) {
            Text("Непр.", fontSize = 11.sp, modifier = Modifier.width(38.dp))
            androidx.compose.material3.Slider(
                value = p.opacity, onValueChange = { v -> vm.updateLayerProps(id) { it.copy(opacity = v) } },
                valueRange = 0f..1f, modifier = Modifier.weight(1f).height(28.dp)
            )
            Text("${(p.opacity * 100).toInt()}%", fontSize = 11.sp, modifier = Modifier.width(34.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box {
                OutlinedButton(onClick = { blendMenu = true }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp), modifier = Modifier.height(30.dp).coachTarget("layer:blend")) {
                    Text(com.vibetoon.domain.ui.CleanLayersSpec.blendTitle(p.blend), fontSize = 11.sp, maxLines = 1)
                }
                // 0.4.2: те же режимы и порядок, что в панели слоёв чистого холста (названия переводятся на RU/EN/zh-CN)
                DropdownMenu(expanded = blendMenu, onDismissRequest = { blendMenu = false }) {
                    for ((key, title) in com.vibetoon.domain.ui.CleanLayersSpec.BLEND_MODES)
                        DropdownMenuItem(text = { Text(title) }, onClick = { blendMenu = false; vm.updateLayerProps(id) { it.copy(blend = key) } })
                }
            }
            if (!isGroup) {
                FilterChip(
                    selected = p.alphaLock, onClick = { vm.updateLayerProps(id) { it.copy(alphaLock = !it.alphaLock) } },
                    label = { Text("Alpha", fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Default.GridOn, com.vibetoon.ui.i18n.L("Замок прозрачности"), modifier = Modifier.size(14.dp)) },
                    modifier = Modifier.height(30.dp).coachTarget("layer:alpha")
                )
                FilterChip(
                    selected = p.clip, onClick = { vm.updateLayerProps(id) { it.copy(clip = !it.clip) } },
                    label = { Text("Clip", fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Default.SubdirectoryArrowRight, com.vibetoon.ui.i18n.L("Обтравочная маска"), modifier = Modifier.size(14.dp)) },
                    modifier = Modifier.height(30.dp).coachTarget("layer:clip")
                )
            }
        }
        Sprint38LayerExtras(vm, id, isGroup, p)
    }
}

/**
 * Спринт 38: свойства слоя-пути и слоя костей, маска слоя (вкл/выкл, инверсия, отвязать/удалить) и прикрепление к пути
 * (положение 0..100 % с ключами, ориентация по касательной). Все правки - с Undo/Redo и сохраняются в проекте.
 */
@Composable
private fun Sprint38LayerExtras(vm: MainViewModel, id: Int, isGroup: Boolean, p: com.vibetoon.domain.model.LayerProps) {
    val playing by vm.playing.collectAsStateWithLifecycle()
    val frame by vm.frame.collectAsStateWithLifecycle()
    val pathRev by vm.pathRevision.collectAsStateWithLifecycle()
    val pathDraw by vm.pathDraw.collectAsStateWithLifecycle()
    val bones by vm.bones.collectAsStateWithLifecycle()
    val kind = vm.mediaKindOf(id)
    val pad = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
    val hint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    when (kind) {
        com.vibetoon.domain.project.MediaKind.PATH -> {
            Text("Слой-путь: не рисуется и не экспортируется. Прикрепите слои к пути в их свойствах; трансформация пути двигает их вместе с ним.", fontSize = 10.sp, color = hint)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = pathDraw, enabled = !playing, onClick = { vm.setPathDraw(!pathDraw) }, label = { Text("Нарисовать путь", fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Default.Gesture, null, modifier = Modifier.size(14.dp)) }, modifier = Modifier.height(30.dp))
                for ((key, title) in listOf("line" to "Линия", "arc" to "Дуга", "wave" to "Волна", "circle" to "Круг"))
                    OutlinedButton(onClick = { vm.setPathPreset(key) }, enabled = !playing, contentPadding = pad, modifier = Modifier.height(30.dp)) { Text(title, fontSize = 11.sp) }
            }
            return
        }
        com.vibetoon.domain.project.MediaKind.BONES -> {
            val (own, free) = remember(bones, id) { vm.boneLayerCounts(id) }
            Text("Слой костей: хозяин скелета. Сдвиг, поворот и масштаб слоя двигают все его кости и привязанные к ним слои; глаз скрывает кости на холсте.", fontSize = 10.sp, color = hint)
            Text("Костей в слое: $own", fontSize = 11.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { vm.editBoneLayer(id) }, enabled = !playing, contentPadding = pad, modifier = Modifier.height(30.dp)) { Text("Кости этого слоя", fontSize = 11.sp) }
                if (free > 0) OutlinedButton(onClick = { vm.adoptFreeBones(id) }, enabled = !playing, contentPadding = pad, modifier = Modifier.height(30.dp)) { Text("Собрать свободные кости ($free)", fontSize = 11.sp) }
            }
            return
        }
        com.vibetoon.domain.project.MediaKind.NULLOBJ, com.vibetoon.domain.project.MediaKind.CAMERA, com.vibetoon.domain.project.MediaKind.AUDIO -> return
        else -> {}
    }
    // слой-маска: подсказка и переход к цели
    val target = vm.maskTargetOf(id)
    if (target != null) {
        Text("Маска слоя «${vm.layerName(target)}»: сама не рисуется. Ластик скрывает слой, кисть возвращает (с инверсией - наоборот).", fontSize = 10.sp, color = hint)
        OutlinedButton(onClick = { vm.selectLayer(target) }, contentPadding = pad, modifier = Modifier.height(30.dp)) { Text("К слою", fontSize = 11.sp) }
        return
    }
    // маска слоя
    val mask = if (p.mask >= 0) p.mask else null
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (mask == null) {
            OutlinedButton(onClick = { vm.addLayerMask(id) }, enabled = !playing, contentPadding = pad, modifier = Modifier.height(30.dp)) { Text("Добавить маску слоя", fontSize = 11.sp) }
            OutlinedButton(onClick = { vm.maskFromLayerAbove(id) }, enabled = !playing, contentPadding = pad, modifier = Modifier.height(30.dp)) { Text("Маска из слоя выше", fontSize = 11.sp) }
        } else {
            FilterChip(selected = !p.maskOff, enabled = !playing, onClick = { vm.setMaskEnabled(id, p.maskOff) }, label = { Text("Маска", fontSize = 11.sp) }, modifier = Modifier.height(30.dp))
            FilterChip(selected = p.maskInvert, enabled = !playing, onClick = { vm.setMaskInvert(id, !p.maskInvert) }, label = { Text("Инверсия", fontSize = 11.sp) }, modifier = Modifier.height(30.dp))
            OutlinedButton(onClick = { vm.selectLayer(mask) }, contentPadding = pad, modifier = Modifier.height(30.dp)) { Text("Править маску", fontSize = 11.sp) }
            OutlinedButton(onClick = { vm.unlinkMask(id) }, enabled = !playing, contentPadding = pad, modifier = Modifier.height(30.dp)) { Text("Отвязать", fontSize = 11.sp) }
            OutlinedButton(onClick = { vm.deleteMask(id) }, enabled = !playing, contentPadding = pad, modifier = Modifier.height(30.dp)) { Text("Удалить маску слоя", fontSize = 11.sp) }
        }
    }
    if (isGroup) return
    // прикрепление к пути
    val paths = remember(pathRev, id, p.path) { vm.pathLayers() }
    if (p.path < 0) {
        if (paths.isEmpty()) return
        var menu by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(onClick = { menu = true }, enabled = !playing, contentPadding = pad, modifier = Modifier.height(30.dp)) { Text("Прикрепить к пути…", fontSize = 11.sp) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                for ((pid, name) in paths) DropdownMenuItem(text = { Text(com.vibetoon.ui.i18n.layerDisplayName(name, false)) }, onClick = { menu = false; vm.attachToPath(id, pid) })
            }
        }
        return
    }
    val pos = remember(pathRev, frame, id) { vm.pathProgressOf(id) }
    val keyed = remember(pathRev, frame, id) { vm.pathKeyAt(id) }
    val pathName = paths.firstOrNull { it.first == p.path }?.second ?: "#${p.path}"
    Text("На пути «${com.vibetoon.ui.i18n.layerDisplayName(pathName, false)}»", fontSize = 11.sp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Полож.", fontSize = 11.sp, modifier = Modifier.width(44.dp))
        androidx.compose.material3.Slider(value = pos.coerceIn(0f, 100f), onValueChange = { vm.setPathProgress(id, it) }, enabled = !playing,
            valueRange = 0f..100f, modifier = Modifier.weight(1f).height(28.dp))
        Text("${pos.toInt()}%", fontSize = 11.sp, modifier = Modifier.width(38.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (keyed) OutlinedButton(onClick = { vm.deletePathKey(id) }, enabled = !playing, contentPadding = pad, modifier = Modifier.height(30.dp)) { Text("◇ Удалить ключ", fontSize = 11.sp) }
        else OutlinedButton(onClick = { vm.addPathKey(id) }, enabled = !playing, contentPadding = pad, modifier = Modifier.height(30.dp)) { Text("◆ Добавить ключ", fontSize = 11.sp) }
        FilterChip(selected = p.pathOrient, enabled = !playing, onClick = { vm.setPathOrient(id, !p.pathOrient) }, label = { Text("По касательной", fontSize = 11.sp) }, modifier = Modifier.height(30.dp))
        OutlinedButton(onClick = { vm.detachFromPath(id) }, enabled = !playing, contentPadding = pad, modifier = Modifier.height(30.dp)) { Text("Отцепить", fontSize = 11.sp) }
    }
}

/** Ключи позы кости (пакет 7): добавить/удалить, переход между ключами, плавность и график выделенного ключа. */
@Composable
private fun BoneKeyControls(vm: MainViewModel, bone: com.vibetoon.domain.project.Bone) {
    val animation by vm.animation.collectAsStateWithLifecycle()
    val keySel by vm.keySelection.collectAsStateWithLifecycle()
    val frame by vm.frame.collectAsStateWithLifecycle()
    val playing by vm.playing.collectAsStateWithLifecycle()
    val frames = remember(animation, bone.id) { com.vibetoon.domain.anim.BoneKeys.frames(bone.id, animation.tracks) }
    val active = com.vibetoon.domain.anim.BoneKeys.activeFrame(bone.id, frames, keySel, frame)
    val easing = active?.let { animation.easingAt(bone.id, it) }
    val hasCurve = active?.let { animation.curveAt(bone.id, it) } != null
    val pad = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Ключи кости: ${frames.size}", fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
        Text(if (active != null) "Выбран ключ: ${com.vibetoon.domain.anim.TimeFormat.format(active, animation.settings.fps)}" else "Ключ не выбран: тапните ◆ на таймлайне", fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
        val chainKeys = com.vibetoon.ui.theme.LocalAppSettings.current?.boneChainKeys != false
        Text(if (chainKeys) "Ключ и автоключ - всей цепочке кости и другим выбранным костям" else "Ключ - выбранным костям", fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { vm.stepBoneKey(-1) }, enabled = !playing && frames.any { it < frame }, contentPadding = pad, modifier = Modifier.height(32.dp)) {
                Text("◀ Предыдущий ключ", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
            // спринт 41: ключ ставится и цепочке/другим выбранным костям - кнопка доступна, даже если у этой кости ключ уже есть
            OutlinedButton(onClick = vm::addBoneKey, enabled = !playing, contentPadding = pad, modifier = Modifier.height(32.dp)) {
                Text("◆ Добавить ключ", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
            OutlinedButton(onClick = { vm.stepBoneKey(1) }, enabled = !playing && frames.any { it > frame }, contentPadding = pad, modifier = Modifier.height(32.dp)) {
                Text("Следующий ключ ▶", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
            OutlinedButton(onClick = vm::deleteBoneKey, enabled = !playing && active != null, contentPadding = pad, modifier = Modifier.height(32.dp)) {
                Text("◇ Удалить ключ", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
        }
        if (active != null) {
            Text("Переход к следующему ключу", fontSize = 12.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                for ((type, title) in listOf(
                    com.vibetoon.domain.anim.EasingType.LINEAR to "Линейно",
                    com.vibetoon.domain.anim.EasingType.EASE_IN to "Плавное начало",
                    com.vibetoon.domain.anim.EasingType.EASE_OUT to "Плавный конец",
                    com.vibetoon.domain.anim.EasingType.EASE_IN_OUT to "Плавно и там и там",
                    com.vibetoon.domain.anim.EasingType.STEP to "Ступенька (Hold)"
                )) androidx.compose.material3.FilterChip(
                    selected = !hasCurve && easing == type, enabled = !playing, onClick = { vm.setBoneKeyEasing(type) },
                    label = { Text(title, fontSize = 11.sp, maxLines = 1, softWrap = false) }, modifier = Modifier.height(30.dp)
                )
                androidx.compose.material3.FilterChip(
                    selected = hasCurve, enabled = !playing, onClick = vm::openBoneKeyCurve,
                    label = { Text("График…", fontSize = 11.sp, maxLines = 1, softWrap = false) }, modifier = Modifier.height(30.dp)
                )
            }
        }
    }
}

/** Инспектор кости; общий скролл Properties ограничивает высоту всего содержимого. */
@Composable
private fun BoneInspector(vm: MainViewModel, bone: com.vibetoon.domain.project.Bone) {
    val links by vm.links.collectAsStateWithLifecycle()
    val bones by vm.bones.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val props by vm.layerPropsState.collectAsStateWithLifecycle()
    val audio by vm.audioTracks.collectAsStateWithLifecycle()
    val parent = links[bone.id]
    val parentBone = bones.firstOrNull { it.id == parent }
    val parentName = if (parent == null) com.vibetoon.ui.i18n.L("нет (корневая)")
        else if (parentBone != null) com.vibetoon.ui.i18n.boneDisplayName(parentBone.name)
        else com.vibetoon.ui.i18n.layerDisplayName(vm.layerNameOrNull(parent) ?: "#$parent", props[parent]?.name != null)
    val bound = remember(bone.id, links, rows, props, audio) { vm.boundLayers(bone.id, links) }
    val checker = com.vibetoon.ui.theme.LocalAppSettings.current?.checkerThumbnails == true
    // Пакет 8: имя кости («Предплечье») - видно на таймлайне и в списке костей, сохраняется в проекте, Undo/Redo
    var renaming by remember(bone.id) { mutableStateOf(false) }
    if (renaming) {
        val shown = com.vibetoon.ui.i18n.boneDisplayName(bone.name)
        var nm by remember(bone.id) { mutableStateOf(shown) }
        val ok = com.vibetoon.domain.project.BoneRename.sanitize(nm, bone.name) != null && nm.trim() != shown
        com.vibetoon.ui.motion.AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Имя кости") },
            text = {
                androidx.compose.material3.OutlinedTextField(value = nm, onValueChange = { nm = it.take(com.vibetoon.domain.project.BoneRename.MAX_LEN) }, singleLine = true,
                    placeholder = { Text("Например: Предплечье") }, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = { TextButton({ vm.renameBone(bone.id, nm); renaming = false }, enabled = ok) { Text("Готово") } },
            dismissButton = { TextButton({ renaming = false }) { Text("Отмена") } }
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Кость: ${com.vibetoon.ui.i18n.boneDisplayName(bone.name)}", fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            IconButton(onClick = { renaming = true }, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.Edit, com.vibetoon.ui.i18n.L("Переименовать кость"), modifier = Modifier.size(18.dp)) }
        }
        Text("Длина: ${bone.length.toInt()} px", fontSize = 12.sp)
        Text("Родитель: $parentName", fontSize = 12.sp)
        Text("Привязано слоёв: ${bound.size}", fontSize = 12.sp)
        BoneKeyControls(vm, bone)
        if (bound.isNotEmpty()) androidx.compose.foundation.lazy.LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 150.dp)
        ) {
            items(count = bound.size, key = { bound[it].id }) { index ->
            val layer = bound[index]
            Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(26.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                    .thumbnailChecker(checker), contentAlignment = Alignment.Center) {
                    val thumb = vm.thumbs[layer.id]
                    if (!layer.isGroup) androidx.compose.runtime.LaunchedEffect(layer.id, thumb) {
                        var tries = 0
                        while (vm.thumbs[layer.id] == null && tries < 40) { vm.requestThumb(layer.id); kotlinx.coroutines.delay(800); tries++ }
                    }
                    if (thumb != null) androidx.compose.foundation.Image(thumb, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                    else Icon(if (layer.isGroup) Icons.Default.Folder else Icons.Default.Layers, null, modifier = Modifier.size(16.dp))
                }
                // Переводим только известные подписи по умолчанию, переименованные слои не трогаем.
                androidx.compose.material3.Text(com.vibetoon.ui.i18n.layerDisplayName(layer.name, props[layer.id]?.name != null), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Независимый поворот", fontSize = 14.sp)
                Text("Кость не наследует вращение родителя, но наследует позицию", fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
            Switch(checked = bone.independentRot, onCheckedChange = { vm.setBoneIndependent(bone.id, it) })
        }
    }
}

/**
 * Библиотека ассетов: папки «Картинки», «Видео», «Аудио», «PSD» (пакет 11) - файлы слоёв проекта и файлы удалённых
 * слоёв (миниатюры, у видео - первый кадр); тап вставляет как новый слой (видео - видео-слоем, аудио - дорожкой,
 * другой PSD - по PSD Import Mode, пакет 23). Кэш скрыт. Пакет 23: пользовательские папки - «+ Папка», долгое нажатие
 * на файл кладёт его в папку, долгое нажатие на папку - переименование и удаление.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun AssetLibraryDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val all = remember { vm.assetLibrary() }
    val hidden = remember { vm.assetServiceCount() }
    var folders by remember { mutableStateOf(vm.libraryFolders()) }
    var showUnused by remember { mutableStateOf(false) }
    var folder by remember { mutableStateOf<com.vibetoon.domain.project.AssetCatalog.Type?>(null) }
    var userFolder by remember { mutableStateOf<String?>(null) }
    var nameDialog by remember { mutableStateOf<String?>(null) }    // "" - новая папка, иначе имя переименуемой
    var folderMenu by remember { mutableStateOf<String?>(null) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val lang = com.vibetoon.ui.theme.LocalAppSettings.current?.effectiveLang
    fun toast(ru: String) = android.widget.Toast.makeText(ctx, com.vibetoon.ui.i18n.translate(ctx, lang, ru), android.widget.Toast.LENGTH_SHORT).show()
    fun save(next: com.vibetoon.domain.project.LibraryFolders) { if (vm.saveLibraryFolders(next)) folders = next else toast("Не удалось сохранить папки библиотеки") }
    val uf = userFolder
    val assets = when {
        uf != null -> folders.filesIn(uf).toSet().let { inF -> all.filter { it.file in inF } }
        folder == null -> all
        else -> com.vibetoon.domain.project.AssetCatalog.folder(all, folder!!)
    }
    val inProject = assets.filter { it.kind == com.vibetoon.domain.project.AssetCatalog.Kind.IN_PROJECT }
    val unused = assets.filter { it.kind == com.vibetoon.domain.project.AssetCatalog.Kind.UNUSED }
    val typeFolders = listOf(
        null to "Все",
        com.vibetoon.domain.project.AssetCatalog.Type.IMAGE to "Картинки",
        com.vibetoon.domain.project.AssetCatalog.Type.VIDEO to "Видео",
        com.vibetoon.domain.project.AssetCatalog.Type.AUDIO to "Аудио",
        com.vibetoon.domain.project.AssetCatalog.Type.PSD to "PSD"
    )
    val pick: (String) -> Unit = { vm.insertAsset(it); onDismiss() }
    val move: (String, String?) -> Unit = { file, to -> save(folders.assign(file, to)) }
    com.vibetoon.ui.motion.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Библиотека ассетов") },
        text = {
            androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for ((t, title) in typeFolders) {
                            val n = if (t == null) all.size else all.count { it.type == t }
                            androidx.compose.material3.FilterChip(selected = userFolder == null && folder == t, onClick = { folder = t; userFolder = null },
                                label = { Text(L(title) + " ($n)", fontSize = 12.sp, maxLines = 1) })
                        }
                        // пакет 23: пользовательские папки
                        for (name in folders.names) {
                            val n = folders.filesIn(name).count { f -> all.any { it.file == f } }
                            Box {
                                androidx.compose.material3.FilterChip(selected = userFolder == name, onClick = { userFolder = name; folder = null },
                                    leadingIcon = { Icon(Icons.Default.Folder, null, Modifier.size(16.dp)) },
                                    label = { Text("$name ($n)", fontSize = 12.sp, maxLines = 1, modifier = Modifier.combinedClickable(onClick = { userFolder = name; folder = null }, onLongClick = { folderMenu = name })) })
                                DropdownMenu(expanded = folderMenu == name, onDismissRequest = { folderMenu = null }) {
                                    DropdownMenuItem(text = { Text("Переименовать") }, onClick = { folderMenu = null; nameDialog = name })
                                    DropdownMenuItem(text = { Text("Удалить папку (файлы останутся)") }, onClick = {
                                        folderMenu = null; save(folders.delete(name)); if (userFolder == name) userFolder = null
                                    })
                                }
                            }
                        }
                        androidx.compose.material3.AssistChip(onClick = { nameDialog = "" }, label = { Text("+ Папка", fontSize = 12.sp) })
                    }
                }
                if (uf != null) item { Text("Долгое нажатие на папку - переименовать или удалить; на файл - переложить", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                else if (folders.names.isNotEmpty()) item { Text("Долгое нажатие на файл - положить в папку", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (assets.isEmpty()) item { Text(if (uf != null) "Папка пуста: долгое нажатие на файл в другой папке кладёт его сюда" else "Пока пусто: импортированные картинки, видео, аудио и рисунки слоёв появятся здесь") }
                if (inProject.isNotEmpty()) item { Text("В проекте", fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) }
                // спринт 55: строки по 3 считаются один раз, а не заново для каждой строки (было O(n²) на прокрутке)
                val projectRows = inProject.chunked(3)
                items(projectRows.size) { i -> AssetRow(vm, projectRows[i], folders, pick, move) }
                if (unused.isNotEmpty()) item {
                    androidx.compose.material3.TextButton(onClick = { showUnused = !showUnused }) {
                        Text(if (showUnused) "Скрыть файлы удалённых слоёв (${unused.size})" else "Файлы удалённых слоёв (${unused.size})", fontSize = 12.sp)
                    }
                }
                if (showUnused) { val unusedRows = unused.chunked(3); items(unusedRows.size) { i -> AssetRow(vm, unusedRows[i], folders, pick, move) } }
                if (hidden > 0) item { Text("Скрыто служебных файлов (кэш миниатюр, Liquify, кадры анимации): $hidden", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Закрыть") } }
    )
    nameDialog?.let { old ->
        var text by remember(old) { mutableStateOf(old) }
        com.vibetoon.ui.motion.AlertDialog(
            onDismissRequest = { nameDialog = null },
            title = { Text(if (old.isEmpty()) "Новая папка" else "Переименовать папку") },
            text = { androidx.compose.material3.OutlinedTextField(text, { text = it.take(com.vibetoon.domain.project.LibraryFolders.MAX_NAME) }, singleLine = true, label = { Text("Название") }) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val next = if (old.isEmpty()) folders.add(text) else folders.rename(old, text)
                    if (next == null) toast("Пустое название или такая папка уже есть")
                    else {
                        save(next); nameDialog = null
                        if (old.isEmpty()) { userFolder = next.names.last(); folder = null }
                        else if (userFolder == old) userFolder = com.vibetoon.domain.project.LibraryFolders.clean(text)
                    }
                }) { Text("Готово") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { nameDialog = null }) { Text("Отмена") } }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AssetRow(
    vm: MainViewModel, row: List<com.vibetoon.domain.project.AssetCatalog.Entry>, folders: com.vibetoon.domain.project.LibraryFolders,
    onPick: (String) -> Unit, onMove: (String, String?) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (e in row) {
            val thumb by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, e.rel) { value = vm.assetThumb(e.rel) }
            var menu by remember(e.file) { mutableStateOf(false) }
            val inFolder = folders.folderOf(e.file)
            Column(
                Modifier.width(84.dp).clip(RoundedCornerShape(8.dp)).combinedClickable(onClick = { onPick(e.rel) }, onLongClick = { menu = true }).padding(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.size(76.dp).background(androidx.compose.ui.graphics.Color(0xFFEFEFEF), RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                    val t = thumb
                    if (t != null) androidx.compose.foundation.Image(t, com.vibetoon.ui.i18n.L(e.title), Modifier.size(72.dp))
                    else when (e.type) {
                        com.vibetoon.domain.project.AssetCatalog.Type.AUDIO -> Icon(Icons.Default.MusicNote, L("Аудио"), Modifier.size(36.dp))
                        com.vibetoon.domain.project.AssetCatalog.Type.PSD -> Text("PSD", fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        else -> Text("…", fontSize = 12.sp)
                    }
                    if (e.type == com.vibetoon.domain.project.AssetCatalog.Type.VIDEO) Icon(Icons.Default.PlayArrow, L("Видео"), Modifier.align(Alignment.BottomEnd).size(18.dp))
                    if (inFolder != null) Icon(Icons.Default.Folder, com.vibetoon.ui.i18n.L(inFolder), Modifier.align(Alignment.TopEnd).size(14.dp))
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (folders.names.isEmpty()) DropdownMenuItem(text = { Text("Сначала создайте папку: «+ Папка»") }, onClick = { menu = false }, enabled = false)
                        for (name in folders.names) DropdownMenuItem(
                            text = { Text(if (name == inFolder) "✓ $name" else name, maxLines = 1) },
                            onClick = { menu = false; if (name != inFolder) onMove(e.file, name) })
                        if (inFolder != null) DropdownMenuItem(text = { Text("Убрать из папки") }, onClick = { menu = false; onMove(e.file, null) })
                    }
                }
                Text(e.title, fontSize = 11.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * 0.5.3: окно «Слияние с символом». Варианты по порядку [com.vibetoon.domain.model.MergePlan.choices]: группа и общий
 * символ сохраняют анимацию, копия кадра не трогает исходные слои, слияние с потерей - последним и с предупреждением.
 */
@Composable
internal fun MergeGuardDialog(g: com.vibetoon.ui.MainViewModel.MergeGuard, onPick: (com.vibetoon.domain.model.MergePlan.Choice) -> Unit, onDismiss: () -> Unit) {
    com.vibetoon.ui.motion.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (g.symbols > 0) "Слияние с символом" else "Слияние покадрового слоя") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (g.symbols > 0) "У символа своя внутренняя анимация. Плоское слияние оставит только текущий кадр: остальные формы символа пропадут."
                    else "В покадровом слое несколько рисунков. Плоское слияние оставит только рисунок текущего кадра.", fontSize = 13.sp)
                Text("Для объединения частей с символами без потери анимации используйте Группу слоёв или Иерархию привязок, а не плоское слияние слоёв", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                for (c in com.vibetoon.domain.model.MergePlan.choices()) {
                    TextButton(onClick = { onPick(c) }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            when (c) {
                                com.vibetoon.domain.model.MergePlan.Choice.GROUP -> "Объединить в группу (анимация сохранится)"
                                com.vibetoon.domain.model.MergePlan.Choice.SYMBOL -> "Создать общий символ (анимация сохранится)"
                                com.vibetoon.domain.model.MergePlan.Choice.BAKE_COPY -> "Запечь кадр в новый слой (исходные слои скроются)"
                                com.vibetoon.domain.model.MergePlan.Choice.FLATTEN -> "Слить с потерей анимации (Undo вернёт)"
                            },
                            color = if (com.vibetoon.domain.model.MergePlan.keepsAnimation(c)) androidx.compose.ui.graphics.Color.Unspecified else MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}
