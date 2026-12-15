@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.vibetoon.ui.timeline

import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import com.vibetoon.ui.i18n.L
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.AssistChip
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.size
import com.vibetoon.ui.shell.LocalStub
import com.vibetoon.ui.thumbnailChecker
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.scrollBy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import com.vibetoon.ui.motion.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import com.vibetoon.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.vibetoon.ui.shell.coachTarget
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.input.pointer.PointerEventPass
import com.vibetoon.domain.input.ClipEdgeGate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import com.vibetoon.ui.dragEdgeAutoScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibetoon.domain.anim.EasingType
import com.vibetoon.domain.anim.TrackGroups
import com.vibetoon.domain.anim.TimeFormat
import com.vibetoon.domain.project.Clip
import com.vibetoon.ui.MainViewModel
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

private val ROW_H = 28.dp
private val RULER_H = 26.dp
private val MARKER_H = 26.dp
/** 0.8.11: высота полосы ключей 2D-контроллеров (круглые метки). */
private val PAD_KEYS_H = 22.dp
private val NAME_W = 156.dp
/** 0.3.1: рамка рисунка под плейхедом у выбранного покадрового слоя. */
/** 0.3.6: выделенный для буфера рисунок. */
internal val PICKED_CELL_COLOR = Color(0xFF29B6F6)
/** 0.8.18: зона цикла покадрового слоя (FrameCycle.zones) - янтарная, не путается с выделением (голубое) и плейхедом. */
internal val CYCLE_ZONE_COLOR = Color(0xFFFFB300)   // 0.5.9 (дополнение): и в инспекторе эффектов (эффект на кадрах)
private val SELECTED_CELL_COLOR = Color(0xFFE53935)
/** 0.3.7: значок зацикленной кривой у ключа (тот же цвет, что линия цикла в окне графика). */
private val LOOP_KEY_COLOR = Color(0xFF26C6DA)
private const val DEFAULT_FRAME_DP = 10f   // ширина одного кадра на линейке (меняется щипком)
private const val MIN_FRAME_DP = 1.5f
private const val MAX_FRAME_DP = 48f
private val PLAYHEAD_GRAB_W = 26.dp  // ширина зоны захвата вокруг красной линии
private val HANDLE_GRAB_W = 22.dp   // зона захвата края клипа
private const val INDENT_DP = 12     // отступ на каждый уровень вложенности

/**
 * Нижняя панель: Play/Pause, поле кадра, Add/Delete Key, сброс трансформации, цепочка пропорций,
 * линейка с playhead и дерево слоёв (группы сворачиваются) с ромбами ключей.
 */
@Composable
fun TimelinePanel(
    vm: MainViewModel, modifier: Modifier = Modifier, visibleRows: Int = 5,
    /** true - строки слоёв занимают всю оставшуюся высоту панели (ландшафтная раскладка). */
    fill: Boolean = false, collapsed: Boolean = false, onToggleCollapse: () -> Unit = {}
) {
    // Кадр читается только в draw/лямбдах: при скраббинге перерисовываются линейка и плейхед, а не вся панель со 100 строками
    val frameS = vm.frame.collectAsStateWithLifecycle()
    val frame by frameS
    val playing by vm.playing.collectAsStateWithLifecycle()
    val animation by vm.animation.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val hasKeyClip by vm.hasKeyClip.collectAsStateWithLifecycle()
    val audio by vm.audioTracks.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()
    val clips by vm.clips.collectAsStateWithLifecycle()
    val cellMap by vm.cellMap.collectAsStateWithLifecycle()
    val cellSpans by vm.cellSpans.collectAsStateWithLifecycle()
    // 0.8.18: зоны циклов покадровых слоёв - подсветка: границы, длина одного цикла и число циклов
    val cycleZones by vm.cycleZones.collectAsStateWithLifecycle()
    val zoneMeasurer = rememberTextMeasurer()
    val zoneCtx = androidx.compose.ui.platform.LocalContext.current
    val zoneLang = com.vibetoon.ui.theme.LocalAppSettings.current?.effectiveLang
    // спринт 66: перетаскивание рисунка: [слой, откуда, куда] или null
    var cellDrag by remember { mutableStateOf<IntArray?>(null) }
    // 0.3.3: ручки красной рамки: слой, начало рисунка, новое начало, новый конец (призрак до отпускания)
    var cellResize by remember { mutableStateOf<IntArray?>(null) }
    // 0.4.1: длина проекта, которую даст отпускание ручки рамки (авто-длина таймлайна) - полоса и «/ время» меняются вживую
    var liveDuration by remember { mutableStateOf<Int?>(null) }
    // 0.3.6: выделенные рисунки (буфер) и время, когда долгое нажатие взял рисунок (долгое нажатие строки тогда молчит)
    val cellPickAll by vm.cellPick.collectAsStateWithLifecycle()
    val cellLongAt = remember { longArrayOf(0L) }
    // 0.8.3: «Защита плашек от случайного касания» (Настройки таймлайна; ClipEdgeGate.PREF, по умолчанию выкл.)
    val clipGuard0 = clipGuardPref()
    val writeClipGuard = clipGuardWriter()
    var clipGuard by remember { mutableStateOf(clipGuard0) }
    val clipGuardNow = rememberUpdatedState(clipGuard)
    val symMarkers by vm.symMarkers.collectAsStateWithLifecycle()
    val waves by vm.waveforms.collectAsStateWithLifecycle()
    // пакет 11: плёнка кадров и волна звука на полосах видео-клипов
    val stripVer by vm.filmstripVersion.collectAsStateWithLifecycle()
    // 0.3.1: миниатюры рисунков покадровых слоёв (читается только в отрисовке полос) и кнопки звука у дорожек
    val frameThumbVer by vm.frameThumbVersion.collectAsStateWithLifecycle()
    val soundIds by vm.soundIds.collectAsStateWithLifecycle()
    val mutedIds by vm.mutedIds.collectAsStateWithLifecycle()
    val videoIds = remember(rows) { vm.videoIds() }
    val timeKeyMap by vm.timeKeys.collectAsStateWithLifecycle()
    val multi by vm.multiSelect.collectAsStateWithLifecycle()
    val keySel by vm.keySelection.collectAsStateWithLifecycle()
    val bones by vm.bones.collectAsStateWithLifecycle()
    val boneMode by vm.boneMode.collectAsStateWithLifecycle()
    // строки костей (пакет 7): в режиме «Кости» - все кости, иначе только кости с ключами; ключи - ромбы ◆
    val boneRowsAll = remember(bones, animation, boneMode) {
        val byId = bones.associateBy { it.id }
        com.vibetoon.domain.anim.BoneKeys.rows(bones.map { it.id }, animation.tracks, boneMode).mapNotNull { byId[it] }
    }
    // 0.8.15: группа костей сворачивается одной стрелкой (много костей не занимают таймлайн); ключи не меняются
    val boneGroupFolded by vm.boneGroupFolded.collectAsStateWithLifecycle()
    val boneRows = if (boneGroupFolded) emptyList() else boneRowsAll
    val boneSummary = remember(boneRowsAll, animation) {
        val out = java.util.TreeSet<Int>()
        for (b in boneRowsAll) out.addAll(com.vibetoon.domain.anim.BoneKeys.frames(b.id, animation.tracks))
        out.toIntArray()
    }
    val timeEaseDialog by vm.timeEaseDialog.collectAsStateWithLifecycle()
    if (timeEaseDialog) AlertDialog(
        onDismissRequest = vm::closeTimeEaseDialog,
        title = { Text("Общая кривая: ключи времени символа") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Переход от каждого выделенного ключа к следующему: Hold - резкая смена формы, остальные - форма плавно растворяется в форму следующего ключа по кривой (чужие формы не появляются).", fontSize = 12.sp)
                for (e in listOf(com.vibetoon.domain.project.TimeEase.HOLD, com.vibetoon.domain.project.TimeEase.LINEAR, com.vibetoon.domain.project.TimeEase.SMOOTH,
                        com.vibetoon.domain.project.TimeEase.EASE_IN, com.vibetoon.domain.project.TimeEase.EASE_OUT))
                    TextButton(onClick = { vm.applyTimeEaseToSelection(e) }) { Text(vm.timeEaseName(e)) }
                // спринт 46: своя кривая ключей времени - тот же редактор f(x), что у обычных ключей
                TextButton(onClick = { vm.openTimeKeysCurveEditor() }) { Text("График…") }
            }
        },
        confirmButton = { TextButton(vm::closeTimeEaseDialog) { Text("Отмена") } }
    )
    val markerSel by vm.markerSelection.collectAsStateWithLifecycle()
    val hasMarkerClip by vm.hasMarkerClip.collectAsStateWithLifecycle()
    val editingSym by vm.editingSymbol.collectAsStateWithLifecycle()
    val instMarkers by vm.instanceMarkers.collectAsStateWithLifecycle()
    // короткие подписи форм считаются один раз на изменение маркеров, а не в каждом кадре отрисовки строки
    val instShort = remember(instMarkers) { instMarkers.mapValues { (_, ms) -> com.vibetoon.domain.project.SymbolForms.compactLabels(ms.map { it.name }) } }
    val haptic = LocalHapticFeedback.current
    val keyScope = rememberCoroutineScope()
    var keyDragDelta by remember { mutableIntStateOf(0) }
    // Порядок строк = порядок слоёв; выделение его не меняет (иначе ломается «Лесенка»)
    var showSettings by remember { mutableStateOf(false) }
    // сцены (пакет 9)
    val scenes by vm.scenes.collectAsStateWithLifecycle()
    val scenePlayOnly by vm.scenePlayOnly.collectAsStateWithLifecycle()
    var showScenes by remember { mutableStateOf(false) }
    // текущая сцена меняется только на границах сцен: панель не перекомпонуется на каждом кадре Play
    val sceneNow by remember(scenes) { derivedStateOf { scenes.firstOrNull { frameS.value in it } } }
    // пакет 10: открытая сцена (внутри символа - его собственные кадры, сцены не действуют)
    val activeSceneId by vm.activeScene.collectAsStateWithLifecycle()
    val activeSc = if (editingSym == null) scenes.firstOrNull { it.id == activeSceneId } else null
    var sceneMenu by remember { mutableStateOf(false) }
    var showHierarchy by remember { mutableStateOf(false) }
    var showKeyList by remember { mutableStateOf(false) }   // пакет 11: список ключей выбранного слоя/кости
    // пакет 10: «Режим ключей» - только слои с ключами (и их группы)
    val keyMode by vm.keyMode.collectAsStateWithLifecycle()
    val keyedIds = remember(rows, animation, timeKeyMap, keyMode) {
        if (!keyMode) emptySet() else com.vibetoon.domain.anim.KeyMode.keyed(rows.map { it.layer.id }, animation.tracks, timeKeyMap)
    }
    // 0.8.3: в режиме ключей видны и покадровые слои (их рисунки), и выбранный слой - новый слой не пропадает (TimelineReveal)
    val shownRows = remember(rows, keyedIds, keyMode, cellMap, selection) {
        if (keyMode) com.vibetoon.domain.anim.TimelineReveal.keyModeRows(rows, keyedIds, cellMap.keys, selection) else rows
    }
    val duration = animation.settings.durationFrames
    // 0.4.1: показанная длина: пока тянут ручку рамки рисунка - будущая (жесты и масштаб - по настоящей длине)
    val shownDuration = liveDuration ?: duration
    val fps = animation.settings.fps

    // Обычный тап: выбрать слой (группа - свернуть/развернуть); в режиме мультивыделения - добавить/убрать
    fun tapRow(id: Int, isGroup: Boolean) {
        when {
            multi -> vm.toggleSelect(id)
            isGroup -> vm.toggleGroup(id)
            else -> vm.selectLayer(id)
        }
    }
    // Долгое нажатие: войти в мультивыделение
    fun longRow(id: Int) {
        if (android.os.SystemClock.uptimeMillis() - cellLongAt[0] < 1500L) return   // 0.3.6: долгое нажатие взял рисунок
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        vm.toggleSelect(id)
    }
    val markers by vm.markers.collectAsStateWithLifecycle()
    // 0.8.11 (Бета): ключи 2D-контроллеров - круглые метки на своей полосе «2D» под линейкой (только при «Бете»)
    val padBeta by vm.padBeta.collectAsStateWithLifecycle()
    val padList by vm.pads.collectAsStateWithLifecycle()
    val padActiveId by vm.padActive.collectAsStateWithLifecycle()
    val padFrames = remember(padList, padBeta) { vm.padKeyFrames(padList) }
    // 0.8.15: группа «2D» - строки контроллеров (папки, оси), выделение ключей 2D; строки - один раз на изменение данных
    val padFolders by vm.padFolders.collectAsStateWithLifecycle()
    val padTlFolded by vm.padTlFolded.collectAsStateWithLifecycle()
    val padTlAxes by vm.padTlAxes.collectAsStateWithLifecycle()
    val padKeySel by vm.padKeySelection.collectAsStateWithLifecycle()
    val padRows = remember(padList, padFolders, padTlFolded, padTlAxes, padBeta) { vm.padTimelineRows(padList, padFolders, padTlFolded, padTlAxes) }
    val padActiveFrames = remember(padList, padActiveId) { com.vibetoon.domain.anim.PadTimeline.frames(padList, padActiveId).toHashSet() }
    var padDragDx by remember { mutableIntStateOf(0) }
    // 0.8.4: подписи флажков, их меню и перенос долгим нажатием на линейке (TimelineFlags)
    val markerNames by vm.markerNames.collectAsStateWithLifecycle()
    var showFlags by remember { mutableStateOf(false) }
    var flagMenu by remember { mutableStateOf<Int?>(null) }
    var flagDrag by remember { mutableStateOf<IntArray?>(null) }
    // 0.8.4: переименование слоя/группы двойным тапом по строке имени (имя - в модели слоя, Undo/Redo, .tsproj)
    var renameRow by remember { mutableStateOf<Int?>(null) }
    val rowTaps = remember { com.vibetoon.domain.ui.RowTapGate() }
    renameRow?.let { rid -> TimelineRenameDialog(vm, rid) { renameRow = null } }
    flagMenu?.let { f -> FlagDialog(vm, f, markerNames[f].orEmpty()) { flagMenu = null } }
    if (showFlags) FlagListDialog(vm, markers, markerNames, { showFlags = false }) { f -> showFlags = false; flagMenu = f }
    // Масштаб таймлайна: dp на кадр; меняется щипком двумя пальцами
    var frameDpRaw by remember { mutableFloatStateOf(DEFAULT_FRAME_DP) }
    val hScroll = rememberScrollState()
    val density = LocalDensity.current
    // Спринт 41: длинные проекты (до 72 000 кадров) - масштаб ограничен так, чтобы ширина полосы помещалась в Compose
    val zoomDuration by rememberUpdatedState(duration)
    val frameDp = com.vibetoon.domain.anim.TimelineZoom.clamp(frameDpRaw, duration, density.density, MIN_FRAME_DP, MAX_FRAME_DP)
    val frameWPx = with(density) { frameDp.dp.toPx() }
    val frameW = frameDp.dp
    val frameNow = frameS
    var anchorX by remember { mutableFloatStateOf(0f) }
    // спринт 43: ключ слоя - любая его дорожка (трансформация, сетка, пины, Warp, перспектива, эффекты)
    val hasKey by remember { derivedStateOf { selected?.let { com.vibetoon.domain.anim.LayerKeyFlow.hasKey(animation, it, frameS.value) } ?: false } }
    val easing by remember { derivedStateOf { selected?.let { animation.easingAt(it, frameS.value) } } }
    val markerHere by remember { derivedStateOf { frameS.value in markers } }
    var easingMenu by remember { mutableStateOf(false) }
    val compact = PaddingValues(horizontal = 10.dp, vertical = 4.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            // Щипок двумя пальцами в любом месте панели: масштаб таймлайна вокруг playhead
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var last = 0f
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val down = ev.changes.filter { it.pressed }
                        if (down.isEmpty()) break
                        if (down.size >= 2) {
                            val d = (down[0].position - down[1].position).getDistance()
                            if (last > 0f && d > 0f) {
                                val cur = com.vibetoon.domain.anim.TimelineZoom.clamp(frameDpRaw, zoomDuration, density.density, MIN_FRAME_DP, MAX_FRAME_DP)
                                val next = com.vibetoon.domain.anim.TimelineZoom.clamp(cur * d / last, zoomDuration, density.density, MIN_FRAME_DP, MAX_FRAME_DP)
                                if (next != cur) {
                                    anchorX = frameNow.value * cur.dp.toPx() - hScroll.value
                                    frameDpRaw = next
                                }
                            }
                            last = d
                            ev.changes.forEach { it.consume() }
                        } else last = 0f
                    }
                }
            }
    ) {
        val stub = LocalStub.current
        val fx by vm.fx.collectAsStateWithLifecycle()
        val onion by vm.onion.collectAsStateWithLifecycle()
        var onionDialog by remember { mutableStateOf(false) }
        val loop by vm.loop.collectAsStateWithLifecycle()
        val magnet by vm.magnet.collectAsStateWithLifecycle()
        val layerLength by vm.layerLength.collectAsStateWithLifecycle()   // 0.8.6
        var selectMode by remember { mutableStateOf(false) }
        val phone = com.vibetoon.ui.shell.LocalPhone.current
        var toolsOpen by remember { mutableStateOf(false) }
        // 0.4.3: на телефоне вторая строка инструментов спрятана за «Ещё ⋮»: шаг урока с её кнопкой («Магнит», «Кривые (Easing)»,
        // «Список ключей», «Длительность и FPS»…) раскрывает строку сам и сворачивает, если раскрыл сам
        val toolsCoach = com.vibetoon.domain.tutorial.CoachMenuTargets.needsTimelineTools(com.vibetoon.ui.shell.Coach.session?.steps?.getOrNull(com.vibetoon.ui.shell.Coach.index)?.targets)
        var toolsByCoach by remember { mutableStateOf(false) }
        LaunchedEffect(toolsCoach, phone) {
            if (!phone) return@LaunchedEffect
            when (com.vibetoon.domain.tutorial.CoachMenuTargets.openAction(toolsCoach, toolsByCoach)) {
                true -> if (!toolsOpen) { toolsOpen = true; toolsByCoach = true }
                false -> { toolsOpen = false; toolsByCoach = false }
                null -> Unit
            }
        }
        if (onionDialog) OnionSkinDialog(vm) { onionDialog = false }   // спринт 37: до/после - свои глубина, прозрачность, цвет
        // спринт 51: точное время плашки и настройки лесенки
        var showExactTime by remember { mutableStateOf(false) }
        var showStagger by remember { mutableStateOf(false) }
        val exactId = selected
        if (showExactTime && exactId != null) ExactTimeDialog(vm, exactId) { showExactTime = false }
        if (showStagger) StaggerDialog(vm) { showStagger = false }
        val stepByFrames = com.vibetoon.ui.theme.LocalAppSettings.current?.stepFrames ?: true
        // ---- Панель воспроизведения ----
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            TlIcon(Icons.Default.FirstPage, "В начало") { vm.goStart() }
            TlIcon(Icons.Default.ChevronLeft, "Предыдущий кадр") { vm.stepTimeline(-1, stepByFrames) }
            FilledIconButton(onClick = vm::togglePlay, modifier = Modifier.size(40.dp).coachTarget("Играть")) {
                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, com.vibetoon.ui.i18n.L(if (playing) "Пауза" else "Играть"))
            }
            TlIcon(Icons.Default.ChevronRight, "Следующий кадр") { vm.stepTimeline(1, stepByFrames) }
            TlIcon(Icons.Default.LastPage, "В конец") { vm.goEnd() }
            // в открытой сцене время считается от её начала, справа - длина сцены
            FrameFieldHost(frameS, fps, activeSc?.start ?: 0, (activeSc?.length ?: duration) - 1, vm::scrubTo)
            Text("/ ${TimeFormat.format(activeSc?.length ?: shownDuration, fps)}", fontSize = 12.sp, maxLines = 1, softWrap = false)
            TlIcon(Icons.Default.AutoAwesome, "Эффекты (FX)", active = fx) { vm.toggleFx() }
            TlIcon(com.vibetoon.ui.VtIcons.OnionSkin, "Калька (Onion Skin)", active = onion, onLong = { onionDialog = true }) { vm.toggleOnion() }
            TlIcon(Icons.Default.Repeat, "Зацикливание", active = loop) { vm.toggleLoop() }
            // переключение сцен (пакет 10): список сцен, «Весь таймлайн», новая сцена, разрез, управление
            Box {
                AssistChip(onClick = { sceneMenu = true }, label = {
                    com.vibetoon.ui.DropText(activeSc?.let { sceneDisplayName(it.name) } ?: com.vibetoon.ui.i18n.L(if (scenes.isEmpty()) "Сцены" else "Весь таймлайн"))
                })
                SceneMenu(vm, sceneMenu, scenes, activeSc, playing) { open -> sceneMenu = false; if (open) showScenes = true }
            }
            OutlinedButton(
                onClick = vm::toggleKey,
                enabled = selected != null && !playing,
                contentPadding = compact,
                modifier = Modifier.coachTarget("◆ Add Key")   // спринт 45: цель вводного тура
            ) { Text(if (hasKey) "◇ Delete Key" else "◆ Add Key", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            TlIcon(Icons.Default.HighlightAlt, "Выделение ключей рамкой", active = selectMode) { selectMode = !selectMode; if (!selectMode) vm.clearKeySelection() }
            // 0.4.2: стрелка урока к «Ещё ⋮» таймлайна (кнопка шага спрятана под ней на телефоне)
            if (phone) Box(Modifier.coachTarget(com.vibetoon.domain.tutorial.CoachLayer.MORE_TIMELINE)) { TlIcon(Icons.Default.MoreVert, "Ещё", active = toolsOpen) { toolsOpen = !toolsOpen } }
            TlIcon(Icons.Default.Eject, if (collapsed) "Развернуть таймлайн" else "Свернуть таймлайн", active = collapsed) { onToggleCollapse() }
        }
        // ---- Выделение ключей: копировать / вырезать / вставить / удалить пачкой ----
        if (!collapsed && (selectMode || keySel.isNotEmpty() || hasKeyClip)) Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            Text(
                if (keySel.isEmpty()) (if (selectMode) "Рамкой по ключам" else "Ключи") else "Выбрано: ${keySel.size}",
                fontSize = 12.sp, maxLines = 1, softWrap = false
            )
            // пакет 8: снять выделение одним нажатием (раньше - только повторным долгим нажатием по каждому ключу)
            if (keySel.isNotEmpty()) TextButton(onClick = vm::clearKeySelection, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp), modifier = Modifier.height(32.dp)) {
                Text("✕ Снять выделение", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
            val keyBtn = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
            // спринт 44: один ромб - «Кривая ключа» (меняется только он), несколько - «Общая кривая» для всех выделенных;
            // кнопка первой в ряду, чтобы её не приходилось искать прокруткой
            // 0.8.17: значок графика (оси X/Y и волнистая кривая) вместо текста - подпись по долгому нажатию
            Box(Modifier.coachTarget("keys:curve")) {
                TlIcon(com.vibetoon.ui.VtIcons.SharedCurve, if (keySel.size == 1) "Кривая ключа" else "Общая кривая", enabled = keySel.isNotEmpty() && !playing, onClick = vm::openSelectedCurveEditor)
            }
            // спринт 49: кривая выделенного ключа - в буфер; скопированная кривая - всем выделенным ключам (одна запись Undo)
            val curveClip by vm.curveClipboard.collectAsStateWithLifecycle()
            OutlinedButton(onClick = vm::copySelectedCurve, enabled = keySel.isNotEmpty() && !playing, contentPadding = keyBtn, modifier = Modifier.height(32.dp).coachTarget("keys:copycurve")) { Text("Копировать кривую", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = vm::pasteCurveToSelection, enabled = keySel.isNotEmpty() && curveClip != null && !playing, contentPadding = keyBtn, modifier = Modifier.height(32.dp)) { Text("Вставить кривую", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            // спринт 43: все ключи только активного слоя - чтобы применить к ним общую кривую интерполяции
            OutlinedButton(onClick = vm::selectLayerKeys, enabled = selected != null && !playing, contentPadding = keyBtn, modifier = Modifier.height(32.dp)) { Text("Выбрать все ключи слоя", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = vm::copySelectedKeys, enabled = keySel.isNotEmpty() && !playing, contentPadding = keyBtn, modifier = Modifier.height(32.dp).coachTarget("keys:copy")) { Text("Копировать", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = vm::cutSelectedKeys, enabled = keySel.isNotEmpty() && !playing, contentPadding = keyBtn, modifier = Modifier.height(32.dp).coachTarget("keys:cut")) { Text("Вырезать", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = vm::pasteKeys, enabled = hasKeyClip && !playing, contentPadding = keyBtn, modifier = Modifier.height(32.dp).coachTarget("keys:paste")) { Text("Вставить", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            // 0.8.17: «Растянуть ×2» и «Сжать ÷2» переехали в «Свойства» → «Клип» (рядом со скоростью клипа);
            // «Реверс», «Дублировать», «Удалить» - значки (подпись по долгому нажатию)
            TlIcon(com.vibetoon.ui.VtIcons.Reverse, "Реверс", enabled = keySel.size >= 2 && !playing, onClick = vm::reverseSelectedKeys)
            Box(Modifier.coachTarget("keys:duplicate")) {
                TlIcon(com.vibetoon.ui.VtIcons.Duplicate, "Дублировать", enabled = keySel.isNotEmpty() && !playing, onClick = vm::duplicateSelectedKeys)
            }
            TlIcon(com.vibetoon.ui.VtIcons.Trash, "Удалить ключи", enabled = keySel.isNotEmpty() && !playing, onClick = vm::deleteSelectedKeys)
            // переход ключей времени символа (если они есть в выделении): резкая смена формы или плавное проигрывание кадров
            val tkInst = keySel.firstOrNull { (id, f) -> timeKeyMap[id]?.any { it.frame == f } == true }?.first
            if (tkInst != null) {
                // 0.8.16: быстрые кнопки пресетов убраны - «График…» и маленькое меню ▾ (Hold - резкая смена формы)
                OutlinedButton(onClick = { vm.openTimeKeysCurveEditor(tkInst) }, enabled = !playing, contentPadding = keyBtn, modifier = Modifier.height(32.dp)) { Text("Переход: График…", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                EaseMenu(enabled = !playing, current = -1, options = TIME_EASES) { vm.setTimeKeyEase(tkInst, it) }
            }
        }
        // ---- 0.8.15: выделенные ключи 2D-контроллеров: удалить, переход к следующему ключу, график, все ключи контроллера ----
        if (!collapsed && padBeta && padKeySel.isNotEmpty()) Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            // 0.8.16: «Снять выделение» - первой кнопкой (видна без прокрутки); тап по пустому месту полосы 2D тоже снимает
            val keyBtn = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
            OutlinedButton(onClick = vm::padClearKeySel, contentPadding = keyBtn, modifier = Modifier.height(32.dp)) {
                Text("✕ Снять выделение", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
            Text(L("Ключи 2D") + ": " + padKeySel.size, fontSize = 12.sp, maxLines = 1, softWrap = false)
            TlIcon(com.vibetoon.ui.VtIcons.Trash, "Удалить ключи", enabled = !playing, onClick = vm::padDeleteSelectedKeys)
            // 0.8.16: переход - через «График…» (быстрые кнопки пресетов убраны, панель не перегружена); Hold и пресеты,
            // которые нельзя нарисовать кривой, - в маленьком меню ▾ рядом
            val curEase = remember(padList, padKeySel) { vm.padSelectedEase() }
            OutlinedButton(onClick = vm::padOpenCurveEditor, enabled = !playing, contentPadding = keyBtn, modifier = Modifier.height(32.dp)) {
                Text(L("График…") + if (curEase >= 0) " · " + L(com.vibetoon.domain.anim.PadEase.title(curEase)) else "", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
            EaseMenu(enabled = !playing, current = curEase, options = PAD_EASES) { vm.padSetSelectedEase(it) }
            OutlinedButton(onClick = { padList.firstOrNull { it.id == padActiveId }?.let { vm.padSelectKeys(com.vibetoon.domain.anim.PadKeyEdit.allOf(it)) } },
                enabled = !playing, contentPadding = keyBtn, modifier = Modifier.height(32.dp)) { Text("Все ключи контроллера", fontSize = 12.sp, maxLines = 1, softWrap = false) }
        }
        // ---- Маркеры кадров открытого символа: те же операции, что у ключей ----
        if (!collapsed && editingSym != null && (markerSel.isNotEmpty() || hasMarkerClip)) Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            val mb = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
            Text(if (markerSel.isEmpty()) "Маркеры" else "Маркеров: ${markerSel.size}", fontSize = 12.sp, maxLines = 1, softWrap = false)
            if (markerSel.isNotEmpty()) TextButton(onClick = vm::clearMarkerSelection, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp), modifier = Modifier.height(32.dp)) {
                Text("✕ Снять выделение", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
            OutlinedButton(onClick = vm::copySelectedMarkers, enabled = markerSel.isNotEmpty() && !playing, contentPadding = mb, modifier = Modifier.height(32.dp)) { Text("Копировать", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = vm::cutSelectedMarkers, enabled = markerSel.isNotEmpty() && !playing, contentPadding = mb, modifier = Modifier.height(32.dp)) { Text("Вырезать", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = vm::pasteMarkers, enabled = hasMarkerClip && !playing, contentPadding = mb, modifier = Modifier.height(32.dp)) { Text("Вставить", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = vm::duplicateSelectedMarkers, enabled = markerSel.isNotEmpty() && !playing, contentPadding = mb, modifier = Modifier.height(32.dp)) { Text("Дублировать", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = vm::mirrorSelectedMarkers, enabled = markerSel.size >= 2 && !playing, contentPadding = mb, modifier = Modifier.height(32.dp)) { Text("Зеркало", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = vm::openSelectedCurveEditor, enabled = markerSel.isNotEmpty() && !playing, contentPadding = mb, modifier = Modifier.height(32.dp)) { Text("Общая кривая", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = vm::deleteSelectedMarkers, enabled = markerSel.isNotEmpty() && !playing, contentPadding = mb, modifier = Modifier.height(32.dp)) { Text("Удалить", fontSize = 12.sp, maxLines = 1, softWrap = false) }
        }
        // ---- Режим ключей (пакет 10): переход и выделение по ключам всех слоёв ----
        if (!collapsed && keyMode) Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            val kb = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
            Text("Слоёв с ключами: ${keyedIds.size}", fontSize = 12.sp, maxLines = 1, softWrap = false)
            OutlinedButton(onClick = { vm.jumpAnyKey(false) }, enabled = !playing, contentPadding = kb, modifier = Modifier.height(32.dp)) { Text("◀ Ключ", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = { vm.jumpAnyKey(true) }, enabled = !playing, contentPadding = kb, modifier = Modifier.height(32.dp)) { Text("Ключ ▶", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = vm::selectKeysAtFrame, enabled = !playing, contentPadding = kb, modifier = Modifier.height(32.dp)) { Text("Ключи кадра", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = vm::selectAllKeys, enabled = !playing, contentPadding = kb, modifier = Modifier.height(32.dp)) { Text("Все ключи", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = vm::selectLayerKeys, enabled = selected != null && !playing, contentPadding = kb, modifier = Modifier.height(32.dp)) { Text("Выбрать все ключи слоя", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            TextButton(onClick = vm::toggleKeyMode, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp), modifier = Modifier.height(32.dp)) { Text("Все слои", fontSize = 12.sp, maxLines = 1, softWrap = false) }
        }
        // ---- Спринт 51: покадровая анимация (как в ToonSquid) - рисунки на дорожке или слои-рисунки лесенкой ----
        if (!collapsed && selected != null) Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            val fb = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            val hold by vm.frameHold.collectAsStateWithLifecycle()
            var holdMenu by remember { mutableStateOf(false) }
            OutlinedButton(onClick = { vm.jumpDrawing(false) }, enabled = !playing, contentPadding = fb, modifier = Modifier.height(32.dp).coachTarget("< Кадр")) { Text("< Кадр", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = { vm.jumpDrawing(true) }, enabled = !playing, contentPadding = fb, modifier = Modifier.height(32.dp)) { Text("Кадр >", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = vm::addEmptyFrame, enabled = !playing, contentPadding = fb, modifier = Modifier.height(32.dp).coachTarget("+ Кадр")) { Text("+ Кадр", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            // 0.3.6: буфер рисунков - выделенные долгим нажатием (или рисунок на плейхеде); вставка - на плейхед
            val cellPick by vm.cellPick.collectAsStateWithLifecycle()
            val hasClip by vm.hasFrameClip.collectAsStateWithLifecycle()
            val picked = cellPick?.takeIf { it.first == selected }?.second?.size ?: 0
            // 0.4.8: выделено 2+ рисунка - «Дубль», «−/+» и перенос пальцем работают со всей группой
            val group = picked >= 2
            OutlinedButton(onClick = vm::duplicateFrame, enabled = !playing, contentPadding = fb, modifier = Modifier.height(32.dp).coachTarget("Дубль кадра")) { Text(if (group) "Дубль группы" else "Дубль кадра", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            TlIcon(com.vibetoon.ui.VtIcons.Trash, "Удалить кадр", enabled = !playing) { vm.deleteFrame() }
            TlIcon(Icons.Default.ContentCopy, "Копировать рисунки", enabled = !playing) { vm.copyFrames() }
            TlIcon(Icons.Default.ContentCut, "Вырезать рисунки", enabled = !playing) { vm.cutFrames() }
            TlIcon(Icons.Default.ContentPaste, "Вставить рисунки", enabled = !playing && hasClip) { vm.pasteFrames() }
            // 0.8.6: «Зациклить» - повторы выделенных рисунков (или рисунка на плейхеде) связаны с исходными (FrameCycle)
            Box {
                var cycleMenu by remember { mutableStateOf(false) }
                OutlinedButton(onClick = { cycleMenu = true }, enabled = !playing, contentPadding = fb, modifier = Modifier.height(32.dp).coachTarget("Зациклить")) {
                    Text("Зациклить", fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
                // 0.8.18: своя длина цикла (кадры или секунды) и «До конца проекта» - не только 1/2/3 повтора
                var cycleDialog by remember { mutableStateOf(false) }
                DropdownMenu(expanded = cycleMenu, onDismissRequest = { cycleMenu = false }) {
                    for ((n, title) in CYCLE_REPEATS) DropdownMenuItem(text = { Text(title) }, onClick = { cycleMenu = false; vm.makeFrameCycle(n) })
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("Своя длина цикла…") }, onClick = { cycleMenu = false; cycleDialog = true },
                        modifier = Modifier.coachTarget("Своя длина цикла…"))
                    DropdownMenuItem(text = { Text("До конца проекта") }, onClick = { cycleMenu = false; vm.fillFrameCycleToEnd() })
                }
                if (cycleDialog) FrameCycleDialog(vm) { cycleDialog = false }
            }
            if (picked > 0) TextButton(onClick = vm::clearCellPick, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp), modifier = Modifier.height(32.dp)) {
                Text("Выделено: $picked ✕", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
            // 0.5.9 (дополнение): выделено больше двух рисунков - «Выбрать все кадры» слоя (а не по одному долгим нажатием)
            val totalCells = cellSpans[selected]?.size ?: 0
            if (com.vibetoon.domain.project.FramePick.offerSelectAll(picked, totalCells)) OutlinedButton(
                onClick = vm::pickAllCells, enabled = !playing, contentPadding = fb, modifier = Modifier.height(32.dp)
            ) { Text("Выбрать все кадры", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            Text(if (group) "Длина группы:" else "Длина:", fontSize = 12.sp, maxLines = 1, softWrap = false, color = if (group) PICKED_CELL_COLOR else Color.Unspecified)
            // спринт 52: удержание - автоповтор с ускорением (сначала по 1 кадру, потом по 2 и по 4)
            RepeatIcon(Icons.Default.Remove, "Короче на кадр (удерживайте)", enabled = !playing) { vm.nudgeFrameLength(-it) }
            RepeatIcon(Icons.Default.Add, "Длиннее на кадр (удерживайте)", enabled = !playing) { vm.nudgeFrameLength(it) }
            // 0.8.7: длительность каждого кадра слоя - списком (−/+ у каждого рисунка, «Всем кадрам»)
            var durSheet by remember { mutableStateOf(false) }
            if (totalCells > 0) OutlinedButton(onClick = { durSheet = true }, enabled = !playing, contentPadding = fb,
                modifier = Modifier.height(32.dp).coachTarget("Длительность кадров")) { Text("Длительность кадров", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            if (durSheet) selected?.let { sid -> FrameDurationsDialog(vm, sid) { durSheet = false } }
            Box {
                // спринт 52: «Новый кадр: N» тянется влево-вправо, как ползунок (шаг - 12 dp); касание - меню с ползунком
                var dragHold by remember { mutableStateOf<Int?>(null) }
                val stepPx = with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.toPx() }
                val holdNow by rememberUpdatedState(hold)
                val shownHold = dragHold ?: hold
                AssistChip(
                    onClick = { holdMenu = true },
                    label = { Text("Новый кадр: $shownHold", fontSize = 12.sp, maxLines = 1, softWrap = false) },
                    leadingIcon = { Icon(Icons.Default.SwapHoriz, null, Modifier.size(16.dp)) },
                    modifier = Modifier.coachTarget("Новый кадр").pointerInput(playing) {   // спринт 53: цель урока покадровой анимации
                        if (playing) return@pointerInput
                        var start = 0; var acc = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { start = holdNow; acc = 0f; dragHold = holdNow },
                            onDragEnd = { dragHold?.let { vm.setFrameHold(it) }; dragHold = null },
                            onDragCancel = { dragHold = null },
                            onHorizontalDrag = { ch, dx ->
                                ch.consume(); acc += dx
                                dragHold = com.vibetoon.domain.anim.StepGestures.dragValue(start, acc, stepPx, 1, com.vibetoon.ui.MAX_FRAME_HOLD)
                            }
                        )
                    }
                )
                DropdownMenu(expanded = holdMenu, onDismissRequest = { holdMenu = false }) {
                    var sv by remember(holdMenu) { mutableStateOf(hold.toFloat()) }
                    Text("Длина нового кадра: ${sv.roundToInt()}", fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    androidx.compose.material3.Slider(
                        value = sv, onValueChange = { sv = it }, onValueChangeFinished = { vm.setFrameHold(sv.roundToInt()) },
                        valueRange = 1f..com.vibetoon.ui.MAX_FRAME_HOLD.toFloat(), steps = com.vibetoon.ui.MAX_FRAME_HOLD - 2,
                        modifier = Modifier.width(260.dp).padding(horizontal = 16.dp)
                    )
                    for (n in listOf(1, 2, 3, 4, 6, 8, 12, 24, 48)) DropdownMenuItem(
                        text = { Text("Длина нового кадра: $n") },
                        leadingIcon = { if (n == hold) Icon(Icons.Default.Check, null) },
                        onClick = { vm.setFrameHold(n); holdMenu = false }
                    )
                }
            }
        }
        // ---- Панель инструментов таймлайна ----
        if (!collapsed && (!phone || toolsOpen)) Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            TlIcon(Icons.Default.Adjust, "Магнит", active = magnet) { vm.toggleMagnet() }
            TlIcon(Icons.Default.AccountTree, "Иерархия трансформаций") { showHierarchy = true }
            TlIcon(Icons.Default.Timeline, "Режим ключей", active = keyMode) { vm.toggleKeyMode() }
            TlIcon(Icons.Default.FormatListBulleted, "Список ключей", enabled = selected != null) { showKeyList = true }
            // f(x): плавность сегмента от ключа выделенного слоя на текущем кадре
            Box {
                TlIcon(Icons.Default.ShowChart, "Кривые (Easing)", enabled = !playing) { vm.openCurveEditor(true) }
                DropdownMenu(expanded = easingMenu, onDismissRequest = { easingMenu = false }) {
                    val items = listOf(
                        EasingType.LINEAR to "Линейно",
                        EasingType.EASE_IN to "Плавное начало",
                        EasingType.EASE_OUT to "Плавный конец",
                        EasingType.EASE_IN_OUT to "Плавно и там и там",
                        EasingType.STEP to "Ступенька (Hold)"
                    )
                    for ((type, title) in items) {
                        DropdownMenuItem(
                            text = { Text(title) },
                            leadingIcon = { if (type == easing) Icon(Icons.Default.Check, null) },
                            onClick = { vm.setEasing(type); easingMenu = false }
                        )
                    }
                }
            }
            TlDivider()   // 0.8.4: группа «плашка слоя»
            // спринт 51: плашка выделенных слоёв - к плейхеду и флажкам, вписать между флажками, точное время
            Box {
                var clipMenu by remember { mutableStateOf(false) }
                TlIcon(Icons.Default.Straighten, "Плашка: флажки и плейхед", enabled = selected != null && !playing) { clipMenu = true }
                DropdownMenu(expanded = clipMenu, onDismissRequest = { clipMenu = false }) {
                    for ((op, title) in CLIP_OPS) DropdownMenuItem(text = { Text(title) }, enabled = !com.vibetoon.domain.anim.ClipTiming.needsMarker(op) || markers.isNotEmpty(),
                        onClick = { vm.clipTool(op); clipMenu = false })
                    DropdownMenuItem(text = { Text("Точное время…") }, onClick = { clipMenu = false; showExactTime = true })
                    DropdownMenuItem(text = { Text("Магнит (прилипание краёв)") }, leadingIcon = { if (magnet) Icon(Icons.Default.Check, null) }, onClick = { vm.toggleMagnet() })
                    // 0.8.6: начальная длина нового слоя-рисунка (настройка проекта, .tsproj; по умолчанию - умная)
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("Новый слой: умная длина (по окну)") },
                        leadingIcon = { if (layerLength == com.vibetoon.domain.anim.NewLayerLength.Mode.SMART) Icon(Icons.Default.Check, null) },
                        onClick = { vm.setLayerLength(com.vibetoon.domain.anim.NewLayerLength.Mode.SMART); clipMenu = false })
                    DropdownMenuItem(text = { Text("Новый слой: на весь таймлайн") },
                        leadingIcon = { if (layerLength == com.vibetoon.domain.anim.NewLayerLength.Mode.FULL) Icon(Icons.Default.Check, null) },
                        onClick = { vm.setLayerLength(com.vibetoon.domain.anim.NewLayerLength.Mode.FULL); clipMenu = false })
                }
            }
            TlIcon(Icons.Default.OpenInFull, "Расширить клип", enabled = selected != null && !playing) { vm.extendSelectedClips() }
            // Ножницы: разрезать клип выделенного слоя на плейхеде на две независимые части
            TlIcon(Icons.Default.ContentCut, "Разрезать клип", enabled = selected != null && !playing) { vm.splitSelected() }
            TlIcon(Icons.Default.ContentCopy, "Дублировать слой", enabled = selected != null && !playing) { vm.duplicateSelected() }
            // Лесенка: клипы выделенных слоёв встают со сдвигом на 1 кадр
            TlIcon(Icons.Default.Stairs, "Лесенка", enabled = selection.size >= 2 && !playing, onLong = { showStagger = true }) { vm.staggerSelected() }
            TlDivider()   // 0.8.4: группа «флажки»
            // Маркеры кадров: перейти к предыдущему, поставить/убрать, перейти к следующему
            // 0.8.4: долгое нажатие на флажок - список флажков (подпись, переход, удаление)
            TlIcon(Icons.Default.SkipPrevious, "Предыдущий маркер", enabled = markers.isNotEmpty()) { vm.jumpMarker(false) }
            TlIcon(Icons.Default.Flag, "Маркер кадра", active = markerHere, onLong = { showFlags = true }) { vm.toggleMarker() }
            TlIcon(Icons.Default.SkipNext, "Следующий маркер", enabled = markers.isNotEmpty()) { vm.jumpMarker(true) }
            TlDivider()   // 0.8.4: группа «проект»
            TlIcon(Icons.Default.RestartAlt, "Сбросить трансформацию", enabled = selected != null && !playing) { vm.resetLayerTransform() }
            // Сцены (пакет 9): создание, переход, переименование, удаление; Play и экспорт по сцене
            TlIcon(Icons.Default.Movie, "Сцены", active = scenes.isNotEmpty()) { showScenes = true }
            // Шестерёнка: длительность проекта и FPS
            TlIcon(Icons.Default.Settings, "Длительность и FPS") { showSettings = true }
        }

        if (!collapsed) {
        // ---- Линейка и дерево слоёв ----
        val vScroll = rememberScrollState()
        var vViewportPx by remember { mutableIntStateOf(0) }
        // 0.3.3: строки разной высоты - дорожка покадрового слоя заметно выше (крупные миниатюры), см. TimelineRows
        val layerRowHeightsDp = remember(shownRows, cellSpans) {
            shownRows.map { com.vibetoon.domain.ui.TimelineRows.heightDp(!it.isGroup && cellSpans[it.layer.id] != null) }
        }
        val rowOffsetsPx = remember(layerRowHeightsDp, boneRows.size, audio.size, density) {
            val n = layerRowHeightsDp.size + boneRows.size + audio.size
            com.vibetoon.domain.ui.TimelineRows.offsets(FloatArray(n) { i -> (layerRowHeightsDp.getOrNull(i) ?: com.vibetoon.domain.ui.TimelineRows.ROW_DP) * density.density })
        }
        val rowOffsetsNow = rememberUpdatedState(rowOffsetsPx)
        fun layerRowH(i: Int) = (layerRowHeightsDp.getOrNull(i) ?: com.vibetoon.domain.ui.TimelineRows.ROW_DP).dp
        // 0.8.3: новая строка (слой создан, строки пересобраны) - сначала кадр раскладки, чтобы maxValue прокрутки уже
        // учитывал её; строка выбранного слоя, сменившая место, доезжает в видимую часть, только если она не видна
        val selIndex = shownRows.indexOfFirst { it.layer.id == selected }
        val lastSel = remember { intArrayOf(Int.MIN_VALUE) }
        LaunchedEffect(selected, selIndex) {
            val i = selIndex
            val newSelection = lastSel[0] != (selected ?: -1)
            lastSel[0] = selected ?: -1
            if (i < 0) return@LaunchedEffect
            androidx.compose.runtime.withFrameNanos { }
            val top = com.vibetoon.domain.ui.TimelineRows.top(i, rowOffsetsNow.value).toInt()
            val bottom = com.vibetoon.domain.ui.TimelineRows.top(i + 1, rowOffsetsNow.value).toInt()
            com.vibetoon.domain.anim.TimelineReveal.rowScrollTarget(top, bottom, vScroll.value, vViewportPx, vScroll.maxValue, newSelection)
                ?.let { vScroll.animateScrollTo(it) }
        }
        val contentW = frameW * shownDuration
        val measurer = rememberTextMeasurer()
        val lineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
        val textColor = MaterialTheme.colorScheme.onSurface
        val accent = MaterialTheme.colorScheme.primary
        val playheadColor = Color(0xFFE53935)
        val markerColor = Color(0xFFFB8C00)
        val cellColor = Color(0xFF26C6DA)
        val hiddenCellShade = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)   // 0.8.3: рисунок за плашкой
        var viewportPx by remember { mutableIntStateOf(0) }
        val frameState = frameS
        val frameWPxNow = rememberUpdatedState(frameWPx)

        // После щипка playhead остаётся на том же месте экрана
        // открытие сцены: масштаб «сцена во всё окно» и прокрутка к её началу (пакет 10)
        LaunchedEffect(activeSc?.id, activeSc?.length, viewportPx) {
            val sc = activeSc ?: return@LaunchedEffect
            if (viewportPx <= 0) return@LaunchedEffect
            val dp = com.vibetoon.domain.anim.TimelineZoom.clamp(viewportPx / density.density / sc.length.coerceAtLeast(1), duration, density.density, MIN_FRAME_DP, MAX_FRAME_DP)
            anchorX = 0f
            frameDpRaw = dp
            androidx.compose.runtime.withFrameNanos { }
            androidx.compose.runtime.withFrameNanos { }
            hScroll.scrollTo((sc.start * with(density) { dp.dp.toPx() }).toInt().coerceIn(0, hScroll.maxValue))
        }
        LaunchedEffect(frameDp) {
            if (anchorX != 0f || hScroll.value != 0) hScroll.scrollTo((frame * frameWPx - anchorX).toInt().coerceAtLeast(0))
        }

        // 0.8.6: видимое окно таймлайна -> VM (умная длина нового слоя: оба края плашки на экране)
        LaunchedEffect(viewportPx) {
            snapshotFlow { Triple(hScroll.value, frameWPxNow.value, viewportPx) }.collect { (scroll, fw, vp) ->
                if (fw > 0f && vp > 0) vm.reportTimelineWindow(scroll / fw, vp / fw, fw, density.density)
            }
        }
        // Автопрокрутка: playhead всегда в видимой части (при Play, перемотке и вводе кадра)
        LaunchedEffect(viewportPx) {
            snapshotFlow { frameS.value }.collect { f ->
                val w = frameWPxNow.value
                TimelineMath.autoScrollTarget(f * w, hScroll.value, viewportPx, (w * 3).toInt())
                    ?.let { hScroll.scrollTo(it) }
            }
        }

        if (scenes.isNotEmpty() && editingSym == null) SceneStrip(vm, scenes, activeSc ?: sceneNow, activeSc != null, frameWPx, contentW, NAME_W, hScroll, viewportPx) { showScenes = true }
        Row {
            Box(Modifier.width(NAME_W).height(RULER_H))
            // Линейка не листается сама (enabled=false): тап и перетаскивание по ней - перемотка.
            // Листает таймлайн жест по полосам слоёв ниже.
            Box(
                Modifier
                    // размер измеряется ДО горизонтальной прокрутки: это ширина видимого окна, а не всего содержимого
                    .onSizeChanged { viewportPx = it.width }
                    .horizontalScroll(hScroll, enabled = false)
            ) {
                Canvas(
                    Modifier
                        .width(contentW)
                        .height(RULER_H)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .pointerInput(frameWPx, duration, markers) {
                            detectTapGestures { pt ->
                                // тап рядом с маркером прыгает точно на него
                                val snap = markers.minByOrNull { abs(it * frameWPx - pt.x) }?.takeIf { abs(it * frameWPx - pt.x) < 14.dp.toPx() }
                                // 0.8.4: повторный тап по флажку под плейхедом - его меню (подпись, перенос, удаление)
                                if (snap != null && snap == frameS.value) flagMenu = snap
                                else vm.scrubTo(snap ?: vm.snapFrame((pt.x / frameWPx).roundToInt(), (10.dp.toPx() / frameWPx).roundToInt().coerceAtLeast(1)))
                            }
                        }
                        // 0.8.4: долгое нажатие на флажок и перетаскивание - флажок переносится (одна запись Undo); без сдвига -
                        // открывается его меню. Касание мимо флажка этот жест не берёт: тап и перемотка пальцем - как раньше.
                        .pointerInput(frameWPx, duration, markers) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val hit = com.vibetoon.domain.anim.TimelineFlags.hit(markers, down.position.x, frameWPx, 14.dp.toPx()) ?: return@awaitEachGesture
                                val lp = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                                flagDrag = intArrayOf(hit, hit)
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                var dx = 0f
                                val done = drag(lp.id) { ch ->
                                    dx += ch.positionChange().x
                                    ch.consume()
                                    val t = com.vibetoon.domain.anim.TimelineFlags.dragTarget(hit, dx, frameWPx, duration)
                                    if (flagDrag?.get(1) != t) flagDrag = intArrayOf(hit, t)
                                }
                                val d = flagDrag
                                flagDrag = null
                                if (done && d != null) {
                                    currentEvent.changes.forEach { if (it.changedToUp()) it.consume() }   // отпускание - не тап по линейке
                                    if (d[1] != d[0]) vm.moveFlag(d[0], d[1]) else flagMenu = d[0]
                                }
                            }
                        }
                        .pointerInput(frameWPx, duration) {
                            // палец у края линейки: таймлайн сам прокручивается в эту сторону, пока палец удерживается
                            kotlinx.coroutines.coroutineScope {
                                val sc = this
                                var lastX = 0f
                                var job: Job? = null
                                fun scrub() = vm.scrubTo(vm.snapFrame((lastX / frameWPx).roundToInt(), (10.dp.toPx() / frameWPx).roundToInt().coerceAtLeast(1)))
                                detectHorizontalDragGestures(
                                    onDragStart = { p ->
                                        lastX = p.x
                                        job = sc.edgeScroll(hScroll, { viewportPx }, 56.dp.toPx(), 22.dp.toPx(), { lastX }) { used -> lastX += used; scrub() }
                                    },
                                    onDragEnd = { job?.cancel() }, onDragCancel = { job?.cancel() }
                                ) { change, _ ->
                                    lastX = change.position.x
                                    scrub()
                                    change.consume()
                                }
                            }
                        }
                ) {
                    // рисуем только видимую часть линейки (длинные проекты - тысячи кадров)
                    val first = ((hScroll.value / frameWPx).toInt() - 2).coerceAtLeast(0)
                    val last = (first + (viewportPx / frameWPx).toInt() + 5).coerceAtMost(shownDuration - 1)
                    // подписи секунд не чаще, чем раз в ~70dp; мелкие деления кадров - только при крупном масштабе
                    val labelEvery = max(1, ceil(70.dp.toPx() / (fps * frameWPx)).toInt())
                    for (f in first..last) {
                        val x = f * frameWPx
                        val major = f % fps == 0
                        if (!major && frameDp < 5f) continue
                        drawLine(lineColor, Offset(x, size.height * if (major) 0.4f else 0.75f), Offset(x, size.height))
                        if (major && (f / fps) % labelEvery == 0) {
                            drawText(
                                measurer, TimeFormat.formatSeconds(f, fps),
                                topLeft = Offset(x + 3f, 0f),
                                style = TextStyle(fontSize = 10.sp, color = textColor)
                            )
                        }
                    }
                    // Плейхед рисуется ПОД маркерами: раньше красная линия закрывала линию маркера, и был виден только
                    // флажок справа - казалось, что маркер встал правее текущего кадра. Теперь метка симметрична.
                    // вне открытой сцены линейка притушена (пакет 10)
                    activeSc?.let { sc ->
                        val shade = Color.Black.copy(alpha = 0.35f)
                        if (sc.start > 0) drawRect(shade, Offset.Zero, androidx.compose.ui.geometry.Size(sc.start * frameWPx, size.height))
                        if (sc.end < duration) drawRect(shade, Offset(sc.end * frameWPx, 0f), androidx.compose.ui.geometry.Size((duration - sc.end) * frameWPx, size.height))
                    }
                    drawPlayhead(frame * frameWPx, playheadColor)
                    // 0.8.4: перетаскиваемый флажок рисуется на будущем месте; подпись - справа от флажка, не длиннее места до
                    // следующего флажка (с многоточием)
                    val dragF = flagDrag
                    val shownFlags = if (dragF == null) markers else (markers - dragF[0] + dragF[1]).distinct().sorted()
                    for ((mi, m) in shownFlags.withIndex()) {
                        val dragged = dragF != null && m == dragF[1]
                        drawMarkerTag(m * frameWPx, if (dragged) accent else markerColor, 5.dp.toPx(), 10.dp.toPx())
                        val nm = markerNames[if (dragged) dragF!![0] else m] ?: continue
                        val x = m * frameWPx
                        val nextX = shownFlags.getOrNull(mi + 1)?.let { it * frameWPx } ?: size.width
                        val room = nextX - x - 8.dp.toPx()
                        if (room > 12.dp.toPx()) drawText(measurer, nm, topLeft = Offset(x + 6.dp.toPx(), size.height * 0.42f),
                            style = TextStyle(fontSize = 9.sp, color = markerColor), maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            size = androidx.compose.ui.geometry.Size(room, size.height * 0.58f))
                    }
                }
            }
        }

        // ---- 0.8.11 (Бета): ключи 2D-контроллеров - КРУГИ (круг не занят: ключи слоёв - ромбы, флажки - метки линейки).
        // Залитый круг - у активного контроллера есть ключ оси на кадре, кольцо с точкой - ключ только у других контроллеров.
        // 0.8.15: заголовок группы «2D» сворачивается (▸/▾); под ним - папки, строка каждого контроллера (ключи цвета его
        // метки) и строки осей; тап по ключу - выделить (как обычные ключи), долгое нажатие и перенос - сдвиг по кадрам,
        // «+◆» - ключ на текущем кадре. Рисуется только видимая часть.
        // 0.8.15: группа видна, как только есть контроллер (раньше - только с ключами): первый ключ ставится «+◆» строки
        if (padBeta && padList.isNotEmpty() && editingSym == null) Row {
            val padColor = Color(0xFF00897B)
            val groupFolded = com.vibetoon.domain.anim.PadTlRows.GROUP_ID in padTlFolded
            Row(Modifier.width(NAME_W).height(PAD_KEYS_H).padding(start = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (groupFolded) "▸" else "▾", fontSize = 13.sp, modifier = Modifier.clickable { vm.padTlToggle(com.vibetoon.domain.anim.PadTlRows.GROUP_ID) }.padding(horizontal = 3.dp))
                Canvas(Modifier.size(10.dp)) { drawCircle(padColor) }
                // 0.8.16: тап по имени группы тоже сворачивает/разворачивает (не нужно целиться в маленькую стрелку)
                Text("2D", modifier = Modifier.padding(start = 4.dp).weight(1f).clickable { vm.padTlToggle(com.vibetoon.domain.anim.PadTlRows.GROUP_ID) }, fontSize = 11.sp, maxLines = 1, softWrap = false)
                Icon(Icons.Default.SkipPrevious, L("Предыдущий ключ 2D-контроллера"), Modifier.size(22.dp).clickable { vm.padJumpKey(false) }.padding(2.dp))
                Icon(Icons.Default.SkipNext, L("Следующий ключ 2D-контроллера"), Modifier.size(22.dp).clickable { vm.padJumpKey(true) }.padding(2.dp))
            }
            val padFramesNow = rememberUpdatedState(padFrames)
            val groupRow = padRows.firstOrNull()
            // 0.8.16: метки общей полосы «2D» - цвета контроллеров с ключом на кадре (рот фиолетовый, глаз синий)
            val groupColors = remember(padList, groupRow) { if (groupRow == null) null else com.vibetoon.domain.anim.PadTlRows.frameColors(groupRow, padList) }
            Box(Modifier.horizontalScroll(hScroll, enabled = false)) {
                Canvas(
                    Modifier
                        .width(contentW)
                        .height(PAD_KEYS_H)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .pointerInput(frameWPx, duration) {
                            detectTapGestures { pt ->
                                val hit = com.vibetoon.domain.anim.PadTimeline.hit(padFramesNow.value, pt.x, frameWPx, 14.dp.toPx())
                                // 0.8.15: тап по кругу заголовка выделяет ключи всех контроллеров на этом кадре
                                if (hit != null && groupRow != null) vm.padTapKey(groupRow, hit) else vm.padClearKeySel()
                                vm.scrubTo(hit ?: (pt.x / frameWPx).roundToInt().coerceIn(0, duration - 1))
                            }
                        }
                ) {
                    val cy = size.height / 2f
                    drawLine(lineColor, Offset(0f, cy), Offset(size.width, cy))
                    drawPlayhead(frame * frameWPx, playheadColor)
                    val x0 = hScroll.value - 20.dp.toPx(); val x1 = hScroll.value + viewportPx + 20.dp.toPx()
                    val r = 5.dp.toPx(); val ring = 2.dp.toPx()
                    val ringStroke = androidx.compose.ui.graphics.drawscope.Stroke(ring)
                    val selOut = androidx.compose.ui.graphics.drawscope.Stroke(ring * 2.6f)
                    val selIn = androidx.compose.ui.graphics.drawscope.Stroke(ring * 1.5f)
                    val gFrames = groupRow?.frames ?: padFrames
                    for (i in gFrames.indices) {
                        val f = gFrames[i]
                        val x = f * frameWPx
                        if (x < x0 || x > x1) continue
                        val c = Offset(x, cy)
                        val mine = f in padActiveFrames
                        val picked = groupRow != null && com.vibetoon.domain.anim.PadTlRows.selectedAt(groupRow, padKeySel, f)
                        val cols = groupColors?.getOrNull(i)
                        if (cols == null) { if (mine) drawCircle(padColor, r, c) else drawCircle(padColor, r - ring / 2f, c, style = ringStroke) }
                        else drawPadKey(c, r, ring, cols, mine, picked, ringStroke, selOut, selIn)
                    }
                }
            }
        }
        // 0.8.15: строки группы «2D» (папки, контроллеры, оси) - под заголовком, пока группа развёрнута
        if (padBeta && padList.isNotEmpty() && editingSym == null) for (row in padRows) {
            if (row.kind == com.vibetoon.domain.anim.PadTlRow.GROUP) continue
            androidx.compose.runtime.key(row.kind, row.pad, row.axis, row.folder) {
                PadTimelineRow(vm, row, padList, padKeySel, padActiveId, frame, frameWPx, duration, contentW, hScroll, viewportPx, lineColor, playheadColor, accent,
                    padDragDx, { padDragDx = it })
            }
        }
        // 0.8.15: группа костей - одна строка-заголовок со сводкой ключей всех костей; ▸/▾ сворачивает строки костей
        if (boneRowsAll.isNotEmpty() && editingSym == null) Row {
            Row(Modifier.width(NAME_W).height(PAD_KEYS_H).clickable { vm.toggleBoneGroup() }.padding(start = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (boneGroupFolded) "▸" else "▾", fontSize = 13.sp, modifier = Modifier.padding(horizontal = 3.dp))
                Text("◆", fontSize = 11.sp, color = BONE_KEY_COLOR)
                Text(L("Кости") + " (" + boneRowsAll.size + ")", modifier = Modifier.padding(start = 4.dp), fontSize = 11.sp, maxLines = 1, softWrap = false)
            }
            Box(Modifier.horizontalScroll(hScroll, enabled = false)) {
                Canvas(
                    Modifier.width(contentW).height(PAD_KEYS_H)
                        .background(BONE_KEY_COLOR.copy(alpha = 0.08f))
                        .pointerInput(frameWPx, duration) { detectTapGestures { pt -> vm.scrubTo((pt.x / frameWPx).roundToInt().coerceIn(0, duration - 1)) } }
                ) {
                    val cy = size.height / 2f
                    drawLine(lineColor, Offset(0f, cy), Offset(size.width, cy))
                    drawPlayhead(frame * frameWPx, playheadColor)
                    val x0 = hScroll.value - 20.dp.toPx(); val x1 = hScroll.value + viewportPx + 20.dp.toPx()
                    val r = 4.dp.toPx()
                    for (f in boneSummary) {
                        val x = f * frameWPx
                        if (x < x0 || x > x1) continue
                        drawDiamond(x, cy, r, BONE_KEY_COLOR)
                    }
                }
            }
        }

        // ---- Полоса маркеров открытого символа: флажки с именами, диапазоны форм, выделение и перенос как у ключей ----
        if (editingSym != null) Row {
            Row(Modifier.width(NAME_W).height(MARKER_H).padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Flag, null, Modifier.size(14.dp), tint = Color(0xFFAB47BC))
                Text("Маркеры форм", modifier = Modifier.padding(start = 3.dp), fontSize = 11.sp, maxLines = 1, softWrap = false)
            }
            val markersNow = rememberUpdatedState(symMarkers)
            val mSelNow = rememberUpdatedState(markerSel)
            val multiNow = rememberUpdatedState(multi)
            var mDrag by remember { mutableIntStateOf(0) }
            Box(Modifier.horizontalScroll(hScroll, enabled = false)) {
                Canvas(
                    Modifier
                        .width(contentW)
                        .height(MARKER_H)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .pointerInput(frameWPx) {
                            val grab = 14.dp.toPx()
                            fun hitAt(x: Float): Int? = markersNow.value.minByOrNull { abs(it.frame * frameWPx - x) }
                                ?.takeIf { abs(it.frame * frameWPx - x) <= grab }?.frame
                            detectTapGestures { pt ->
                                val hit = hitAt(pt.x)
                                when {
                                    hit == null -> { vm.clearMarkerSelection(); vm.scrubTo((pt.x / frameWPx).roundToInt().coerceIn(0, duration - 1)) }
                                    // пакет 8: повторный тап по выделенному маркеру снимает с него выделение
                                    hit in mSelNow.value -> com.vibetoon.domain.anim.QuickDeselect.afterTap(mSelNow.value, hit)?.let { vm.selectMarkers(it) }
                                    multiNow.value -> vm.toggleMarkerSelected(hit)
                                    else -> { vm.selectMarkers(setOf(hit)); vm.scrubTo(hit) }
                                }
                            }
                        }
                        .pointerInput(frameWPx, duration) {
                            val grab = 14.dp.toPx()
                            var startX = 0f
                            var acc = 0f
                            var active = false
                            detectDragGesturesAfterLongPress(
                                onDragStart = { p ->
                                    val hit = markersNow.value.minByOrNull { abs(it.frame * frameWPx - p.x) }?.takeIf { abs(it.frame * frameWPx - p.x) <= grab }?.frame
                                    active = hit != null
                                    if (hit != null) {
                                        if (hit !in mSelNow.value) vm.selectMarkers(mSelNow.value + hit)
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    startX = p.x; acc = 0f; mDrag = 0
                                },
                                onDragEnd = { if (active && mDrag != 0) vm.moveSelectedMarkers(mDrag); mDrag = 0; active = false },
                                onDragCancel = { mDrag = 0; active = false }
                            ) { change, d ->
                                if (!active) return@detectDragGesturesAfterLongPress
                                change.consume()
                                acc += d.x
                                val sel = mSelNow.value
                                if (sel.isNotEmpty()) mDrag = (acc / frameWPx).roundToInt().coerceIn(-sel.min(), duration - 1 - sel.max())
                            }
                        }
                ) {
                    val purple = Color(0xFFAB47BC)
                    val sorted = symMarkers.sortedBy { it.frame }
                    val real = sorted.filter { !it.isAlias }
                    // диапазон формы: от маркера до следующего (последний - до конца); чередование оттенков разделяет соседние формы.
                    // Маркеры-ссылки (копии) своей формы не имеют - диапазон рисуется только у настоящих маркеров.
                    real.forEachIndexed { i, mk ->
                        val x0 = mk.frame * frameWPx
                        val x1 = (real.getOrNull(i + 1)?.frame ?: duration) * frameWPx
                        drawRect(purple.copy(alpha = if (i % 2 == 0) 0.16f else 0.08f), Offset(x0, size.height * 0.55f), androidx.compose.ui.geometry.Size((x1 - x0).coerceAtLeast(1f), size.height * 0.4f))
                    }
                    drawPlayhead(frame * frameWPx, playheadColor)
                    val shortM = com.vibetoon.domain.project.SymbolForms.compactLabels(sorted.map { it.name })
                    for ((mi, mk) in sorted.withIndex()) {
                        val picked = mk.frame in markerSel
                        val x = (mk.frame + if (picked) mDrag else 0) * frameWPx
                        val c = if (picked) Color(0xFFFB8C00) else if (mk.isAlias) purple.copy(alpha = 0.55f) else purple
                        if (picked) drawCircle(c.copy(alpha = 0.35f), size.height * 0.45f, Offset(x, size.height / 2f))
                        drawMarkerTag(x, c, 5.dp.toPx(), 9.dp.toPx())
                        val nm = shortM[mk.name] ?: mk.name
                        // подпись не длиннее расстояния до следующего маркера (с многоточием), иначе текст наезжал на соседей
                        val nextX = sorted.getOrNull(mi + 1)?.let { it.frame * frameWPx } ?: size.width
                        val room = nextX - x - 6.dp.toPx()
                        if (room > 10.dp.toPx()) drawText(measurer, if (mk.isAlias) "↪$nm" else nm, topLeft = Offset(x + 4.dp.toPx(), size.height * 0.45f),
                            style = TextStyle(fontSize = 9.sp, color = textColor), maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            size = androidx.compose.ui.geometry.Size(room, size.height * 0.55f))
                    }
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .then(if (fill) Modifier.weight(1f) else Modifier.height(ROW_H * visibleRows))
                .onSizeChanged { vViewportPx = it.height }
                .verticalScroll(vScroll)
        ) {
            // Дерево слоёв: отступы по вложенности, группы сворачиваются тапом, длинные имена обрезаются
            Column(Modifier.width(NAME_W)) {
                // Drag-and-drop порядка слоёв: тянем за ручку ≡ в конце строки, бросок на слой ставит на его место, на группу - внутрь
                var dragId by remember { mutableStateOf<Int?>(null) }
                var dragDy by remember { mutableFloatStateOf(0f) }
                val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                val rowTapGuard = remember { longArrayOf(0L) }
                val rowsForDrag = rememberUpdatedState(shownRows)
                for ((ri, r) in shownRows.withIndex()) {
                    val l = r.layer
                    Row(
                        Modifier
                            .width(NAME_W)
                            .height(layerRowH(ri))
                            .graphicsLayer { translationY = if (dragId == l.id) dragDy else 0f; alpha = if (dragId == l.id) 0.6f else 1f }
                            .background(if (l.id in selection) accent.copy(alpha = 0.25f) else Color.Transparent)
                            // 0.3.1: выбранный слой обведён рамкой - его видно и на светлой, и на тёмной теме
                            .then(if (l.id in selection) Modifier.border(1.5.dp, accent) else Modifier)
                            .combinedClickable(
                                onClick = {
                                    val now = android.os.SystemClock.uptimeMillis()
                                    if (now >= rowTapGuard[0]) {
                                        // 0.8.5: двойной тап по имени - «Имя слоя» (RowTapGate), обычный тап - сразу, без ожидания второго
                                        val t = if (multi || playing) null else rowTaps.onTap(l.id, now, willToggle = r.isGroup)
                                        if (t != null && t.double) { if (t.revertToggle) vm.toggleGroup(l.id); renameRow = l.id }
                                        else tapRow(l.id, r.isGroup)
                                    }
                                },
                                onLongClick = { if (android.os.SystemClock.uptimeMillis() >= rowTapGuard[0]) { rowTaps.reset(); longRow(l.id) } })
                            .padding(start = (4 + INDENT_DP * r.depth).dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (r.isGroup) Icon(if (r.expanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight, null, Modifier.size(16.dp))
                        else {
                            // миниатюра слоя слева от имени: сразу видно, чей это клип
                            val thumb = vm.thumbs[l.id]
                            LaunchedEffect(l.id, thumb) {
                                var tries = 0
                                while (vm.thumbs[l.id] == null && tries < 40) { vm.requestThumb(l.id); kotlinx.coroutines.delay(800); tries++ }
                            }
                            Box(
                                Modifier.padding(end = 4.dp).size(22.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(3.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                if (thumb != null) androidx.compose.foundation.Image(
                                    thumb, null, modifier = Modifier.fillMaxSize().thumbnailChecker(com.vibetoon.ui.theme.LocalAppSettings.current?.checkerThumbnails == true), contentScale = androidx.compose.ui.layout.ContentScale.Fit
                                )
                            }
                        }
                        Text(
                            l.name,
                            fontSize = 12.sp,
                            fontWeight = if (r.isGroup) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                        // 0.3.1: у видео со звуком - кнопка «Без звука» прямо в строке
                        if (l.id in soundIds) MuteButton(l.id in mutedIds) { vm.toggleMuted(l.id) }
                        // спринт 54: отступ между именем/миниатюрой и ручкой, узкая зона ручки
                        androidx.compose.foundation.layout.Spacer(Modifier.width(com.vibetoon.domain.input.HandleDragGate.GAP_DP.dp))
                        Box(
                            Modifier.width(com.vibetoon.domain.input.HandleDragGate.HANDLE_DP.dp).fillMaxHeight(0.8f)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                                .background(if (dragId == l.id) accent.copy(alpha = 0.3f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                                .pointerInput(l.id) {
                                // спринт 54: слой берётся только после короткого удержания на месте (HandleDragGate); сдвиг пальца раньше -
                                // это прокрутка таймлайна, жест отдаётся списку и порядок слоёв не меняется
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val slop = viewConfiguration.touchSlop
                                    var decision = com.vibetoon.domain.input.HandleDragGate.Decision.WAIT
                                    var now = down.uptimeMillis
                                    while (decision == com.vibetoon.domain.input.HandleDragGate.Decision.WAIT) {
                                        val left = com.vibetoon.domain.input.HandleDragGate.HOLD_MS - (now - down.uptimeMillis)
                                        val ev = withTimeoutOrNull(left.coerceAtLeast(1L)) { awaitPointerEvent() }
                                        decision = if (ev == null) com.vibetoon.domain.input.HandleDragGate.Decision.DRAG else {
                                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                            now = ch.uptimeMillis
                                            com.vibetoon.domain.input.HandleDragGate.decide(ch.uptimeMillis - down.uptimeMillis,
                                                (ch.position - down.position).getDistance(), slop, ch.pressed, ch.isConsumed)
                                        }
                                    }
                                    if (decision != com.vibetoon.domain.input.HandleDragGate.Decision.DRAG) return@awaitEachGesture
                                    rowTapGuard[0] = Long.MAX_VALUE   // строка под ручкой не открывает меню и не выделяется, пока слой тащат
                                    try {
                                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                        dragId = l.id; dragDy = 0f
                                        val list = rowsForDrag.value
                                        val start = list.indexOfFirst { it.layer.id == l.id }
                                        val downY = down.position.y
                                        // Пакет 8: палец у верхнего/нижнего края окна дорожек - список прокручивается сам
                                        val auto = keyScope.dragEdgeAutoScroll(vScroll, { vViewportPx }, 40.dp.toPx(), 16.dp.toPx(),
                                            { com.vibetoon.domain.ui.TimelineRows.contentPos(start, rowOffsetsNow.value, downY, dragDy) - vScroll.value }) { used -> dragDy += used }
                                        val lifted = try { drag(down.id) { ch -> dragDy += ch.positionChange().y; ch.consume() } } finally { auto.cancel() }
                                        if (lifted && start >= 0) {
                                            val t = list.getOrNull(com.vibetoon.domain.ui.TimelineRows.targetIndex(start, dragDy, rowOffsetsNow.value, list.size))
                                            if (t != null && t.layer.id != l.id) vm.dropLayer(l.id, t.layer.id)
                                        }
                                        dragId = null; dragDy = 0f
                                    } finally {
                                        dragId = null; dragDy = 0f
                                        rowTapGuard[0] = android.os.SystemClock.uptimeMillis() + 300
                                    }
                                }
                            },
                            contentAlignment = Alignment.Center
                        ) { Text("≡", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)) }
                    }
                }
                // Кости с ключами (в режиме «Кости» - все): имя кости и значок ◆
                for (b in boneRows) {
                    Row(
                        Modifier
                            .width(NAME_W).height(ROW_H)
                            .background(if (b.id in selection) BONE_KEY_COLOR.copy(alpha = 0.25f) else Color.Transparent)
                            .combinedClickable(onClick = { vm.selectBoneRow(b.id) })
                            .padding(start = 4.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("◆", fontSize = 12.sp, color = BONE_KEY_COLOR)
                        Text(com.vibetoon.ui.i18n.boneDisplayName(b.name), fontSize = 12.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    }
                }
                // Аудио: невизуальные дорожки с именем файла (звук играет при Play)
                for (a in audio) {
                    Row(
                        Modifier
                            .width(NAME_W).height(ROW_H)
                            .background(if (a.id in selection) accent.copy(alpha = 0.25f) else Color.Transparent)
                            .then(if (a.id in selection) Modifier.border(1.5.dp, accent) else Modifier)
                            .combinedClickable(onClick = { if (multi) vm.toggleSelect(a.id) else vm.selectLayer(a.id) }, onLongClick = { longRow(a.id) })
                            .padding(start = 4.dp, end = 0.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.MusicNote, null, Modifier.size(14.dp))
                        Text(a.name, fontSize = 12.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                            color = if (a.muted) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f) else Color.Unspecified)
                        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                        // 0.3.1: кнопка звука рядом с дорожкой (одна запись Undo, сохраняется в проекте)
                        MuteButton(a.muted) { vm.toggleMuted(a.id) }
                    }
                }
            }
            // Полосы слоёв с ромбами ключей; жест по ним листает таймлайн по горизонтали
            val marquee = remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
            val animNow = rememberUpdatedState(animation)
            val keySelNow = rememberUpdatedState(keySel)
            val timeKeysNow = rememberUpdatedState(timeKeyMap)
            val layerRowIds = remember(shownRows) { shownRows.map { it.layer.id } }
            val layerRowIdsNow = rememberUpdatedState(layerRowIds)
            val boneRowIds = remember(boneRows) { boneRows.map { it.id } }
            val boneRowIdsNow = rememberUpdatedState(boneRowIds)
            // строка ключей по индексу: сначала слои и группы, затем кости
            fun keyRowId(index: Int): Int? = com.vibetoon.domain.anim.BoneKeys.rowIdAt(index, layerRowIdsNow.value, boneRowIdsNow.value)
            fun keyRowCount() = layerRowIdsNow.value.size + boneRowIdsNow.value.size
            // ключи слоя + ключи времени экземпляра символа: оба вида выделяются, тянутся и копируются одинаково
            fun rowKeyFrames(id: Int): Collection<Int> {
                if (id >= com.vibetoon.domain.project.BONE_ID_BASE && id in boneRowIdsNow.value)
                    return com.vibetoon.domain.anim.BoneKeys.frames(id, animNow.value.tracks)
                val tk = timeKeysNow.value[id] ?: return TrackGroups.frames(id, animNow.value.tracks)
                return TrackGroups.frames(id, animNow.value.tracks).toHashSet().apply { tk.forEach { add(it.frame) } }
            }
            Box(Modifier.horizontalScroll(hScroll)) {
                Column(
                    Modifier.then(
                        if (selectMode || playing) Modifier else Modifier.pointerInput(frameWPx, duration) {
                            val grab = 14.dp.toPx()
                            val edge = 56.dp.toPx()
                            val maxStep = 22.dp.toPx()
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                val rowId = com.vibetoon.domain.ui.TimelineRows.indexAt(down.position.y, rowOffsetsNow.value)?.let { keyRowId(it) }
                                val frameHit = rowId?.let { rowKeyFrames(it)
                                    .minByOrNull { f -> abs(f * frameWPx - down.position.x) }
                                    ?.takeIf { f -> abs(f * frameWPx - down.position.x) <= grab } }
                                // пакет 8: короткий тап по пустому месту дорожек снимает выделение ключей, по выделенному ключу -
                                // снимает выделение с него; долгое нажатие, как раньше, добавляет ключ и тянет группу
                                if ((rowId == null || frameHit == null) && keySelNow.value.isEmpty()) return@awaitEachGesture
                                var tapUp: androidx.compose.ui.input.pointer.PointerInputChange? = null
                                val outcome = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                    while (true) {
                                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                                        val c = ev.changes.firstOrNull { it.id == down.id }
                                        if (c != null && !c.pressed && ev.changes.none { it.pressed }) { tapUp = c; return@withTimeoutOrNull TAP_UP }
                                        if (c == null || !c.pressed || ev.changes.count { it.pressed } != 1 ||
                                            (c.position - down.position).getDistance() > viewConfiguration.touchSlop) return@withTimeoutOrNull TAP_CANCEL
                                    }
                                    @Suppress("UNREACHABLE_CODE") TAP_CANCEL
                                } ?: TAP_LONG
                                if (rowId == null || frameHit == null) {
                                    // пустое место: только тап снимает выделение, обычное действие тапа (выбор слоя) остаётся
                                    if (outcome == TAP_UP) com.vibetoon.domain.anim.QuickDeselect.afterTap(keySelNow.value, null)?.let { vm.selectKeys(it) }
                                    return@awaitEachGesture
                                }
                                if (outcome == TAP_UP) {
                                    val next = com.vibetoon.domain.anim.QuickDeselect.afterTap(keySelNow.value, rowId to frameHit)
                                    if (next != null && (rowId to frameHit) in keySelNow.value) {
                                        tapUp?.consume()   // строка не получает тап: ключ просто снят с выделения
                                        vm.selectKeys(next)
                                    }
                                    return@awaitEachGesture
                                }
                                if (outcome != TAP_LONG) return@awaitEachGesture
                                val hit = rowId to frameHit
                                val group = keySelNow.value + hit
                                vm.selectKeysFocused(group)
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val low = group.minOf { it.second }
                                val high = group.maxOf { it.second }
                                var lastX = down.position.x
                                var dx = 0
                                var cancelledDrag = false
                                fun updateDelta() {
                                    dx = ((lastX - down.position.x) / frameWPx).roundToInt().coerceIn(-low, duration - 1 - high)
                                    keyDragDelta = dx
                                }
                                val job = keyScope.edgeScroll(hScroll, { viewportPx }, edge, maxStep, { lastX }) { used -> lastX += used; updateDelta() }
                                try {
                                    while (true) {
                                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                                        val c = ev.changes.firstOrNull { it.id == down.id }
                                        if (c == null || ev.changes.any { it.id != down.id && it.pressed }) { cancelledDrag = true; break }
                                        lastX = c.position.x
                                        updateDelta()
                                        c.consume()
                                        if (!c.pressed) break
                                    }
                                } finally { job.cancel(); keyDragDelta = 0 }
                                if (!cancelledDrag && dx != 0) vm.moveSelectedKeys(dx, singleGesture = true)
                            }
                        }
                    ).then(
                        if (!selectMode) Modifier else Modifier.pointerInput(frameWPx) {
                            val grab = 14.dp.toPx()
                            fun keysIn(r: androidx.compose.ui.geometry.Rect): Set<Pair<Int, Int>> {
                                val out = HashSet<Pair<Int, Int>>()
                                for (i in 0 until keyRowCount()) {
                                    val cy = com.vibetoon.domain.ui.TimelineRows.center(i, rowOffsetsNow.value)
                                    val id = keyRowId(i)
                                    if (id == null || cy < r.top || cy > r.bottom) continue
                                    rowKeyFrames(id).forEach { f ->
                                        val kx = f * frameWPx
                                        if (kx >= r.left && kx <= r.right) out += id to f
                                    }
                                }
                                return out
                            }
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                val rowIdx = com.vibetoon.domain.ui.TimelineRows.indexAt(down.position.y, rowOffsetsNow.value) ?: -1
                                val hit = keyRowId(rowIdx)?.let { rid ->
                                    rowKeyFrames(rid)
                                        .minByOrNull { abs(it * frameWPx - down.position.x) }
                                        ?.takeIf { abs(it * frameWPx - down.position.x) <= grab }
                                        ?.let { rid to it }
                                }
                                val moving = hit != null
                                val wasPicked = hit != null && hit in keySelNow.value
                                if (hit != null && hit !in keySelNow.value) vm.selectKeysFocused(setOf(hit))
                                var applied = 0
                                var dragged = false
                                while (true) {
                                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!c.pressed) break
                                    val d = c.position - down.position
                                    if (!dragged && d.getDistance() > viewConfiguration.touchSlop) dragged = true
                                    if (dragged) {
                                        c.consume()
                                        if (moving) {
                                            val target = (d.x / frameWPx).roundToInt()
                                            val group = if (hit != null && hit !in keySelNow.value) setOf(hit) else keySelNow.value
                                            if (group.isNotEmpty()) {
                                                applied = target.coerceIn(-group.minOf { it.second }, duration - 1 - group.maxOf { it.second })
                                                keyDragDelta = applied
                                            }
                                        } else {
                                            marquee.value = androidx.compose.ui.geometry.Rect(
                                                minOf(down.position.x, c.position.x), minOf(down.position.y, c.position.y),
                                                maxOf(down.position.x, c.position.x), maxOf(down.position.y, c.position.y)
                                            )
                                        }
                                    }
                                }
                                keyDragDelta = 0
                                if (moving && dragged && applied != 0) vm.moveSelectedKeys(applied, singleGesture = true)
                                // пакет 8: повторный тап по выделенному ключу снимает с него выделение
                                if (moving && !dragged && wasPicked && hit != null) com.vibetoon.domain.anim.QuickDeselect.afterTap(keySelNow.value, hit)?.let { vm.selectKeys(it) }
                                val m = marquee.value
                                if (!moving) {
                                    if (dragged && m != null) vm.selectKeysFocused(keysIn(m)) else vm.clearKeySelection()
                                }
                                marquee.value = null
                            }
                        }
                    )
                ) {
                    // 0.8.7: плашки групп по вложенным слоям - пересчёт при изменении слоёв, плашек, рисунков и длины
                    val groupBars = remember(rows, clips, cellSpans, duration) { vm.groupBars() }
                    for ((ri, r) in shownRows.withIndex()) {
                        val l = r.layer
                        // у группы тоже видны её собственные ключи (трансформация и Вращение/Качание/Ось растяжения группы)
                        val keys = animation.tracks[l.id]?.keys.orEmpty()
                        // ключи остальных дорожек слоя (Warp, вершины Mesh, пины, Perspective, Turbulent, эффекты): бледные ромбы
                        // пакет 8: считается при изменении анимации, а не при каждой перекомпоновке (60+ строк)
                        val warpFrames = remember(animation, l.id) { TrackGroups.frames(l.id, animation.tracks) - keys.mapTo(HashSet()) { it.frame } }
                        // 0.3.3: кадры с ключами эффектов - звезда-искра вместо ромба (векторная, не эмодзи)
                        val fxFrames = remember(animation, l.id) { TrackGroups.effectFrames(l.id, animation.tracks) }
                        val isSel = l.id in selection
                        // 0.8.7: плашка группы - по вложенным слоям (самый длинный задаёт конец), не весь таймлайн
                        val clip = if (r.isGroup) groupBars[l.id] ?: vm.rowClip(l.id) else clips[l.id] ?: vm.clipOf(l.id)
                        val clipNow = rememberUpdatedState(clip)
                        val isSelNow = rememberUpdatedState(isSel)
                        val spansNow = rememberUpdatedState(cellSpans[l.id].orEmpty())
                        val cellDragOn = cellSpans[l.id] != null && !selectMode && !playing
                        val cellAspect = remember(l.id, rows) { if (cellSpans[l.id] != null) vm.cellAspect(l.id) else 1f }
                        Canvas(
                            Modifier
                                .width(contentW)
                                .height(layerRowH(ri))
                                // Края полоски тянутся пальцем (начало/конец клипа), у выбранного слоя полоска целиком
                                // переносится за середину: меняется время начала, длительность остаётся
                                // спринт 66: рисунок покадрового слоя перетаскивается за свой квадрат (раньше перенести было нельзя);
                                // стоит раньше clipGestures - захват рисунка важнее переноса всей плашки
                                .then(if (!cellDragOn) Modifier
                                      else Modifier.cellDragGestures(l.id, frameWPx, clipNow, isSelNow, spansNow, frameS, vm, { r ->
                                          cellResize = r
                                          liveDuration = r?.takeIf { it.size >= 6 }?.let { vm.previewCellResizeDuration(it[0], it[1], it[4], it[5]) }
                                      },
                                          onLong = { cellLongAt[0] = android.os.SystemClock.uptimeMillis(); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }) { cellDrag = it })
                                .clipGestures(l.id, frameWPx, clipNow, isSelNow, vm, movable = !r.isGroup, cellOwns = if (cellDragOn) spansNow else null, guard = clipGuardNow, onArm = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }, scope = keyScope, hScroll = hScroll, viewportPx = { viewportPx })
                                .background(
                                    when {
                                        isSel -> accent.copy(alpha = 0.12f)
                                        r.isGroup -> lineColor.copy(alpha = 0.08f)
                                        else -> Color.Transparent
                                    }
                                )
                                .combinedClickable(onClick = { tapRow(l.id, r.isGroup) }, onLongClick = { longRow(l.id) })
                        ) {
                            drawLine(lineColor, Offset(0f, size.height), Offset(size.width, size.height))
                            for (m in markers) drawLine(markerColor.copy(alpha = 0.5f), Offset(m * frameWPx, 0f), Offset(m * frameWPx, size.height), strokeWidth = 1.5f)
                            for (sm in symMarkers) drawLine(Color(0xFFAB47BC).copy(alpha = 0.6f), Offset(sm.frame * frameWPx, 0f), Offset(sm.frame * frameWPx, size.height), strokeWidth = 1.5f)   // маркеры кадров открытого символа
                            // цветная полоска клипа с ручками по краям
                            val bx0 = clip.start * frameWPx
                            val bx1 = clip.end * frameWPx
                            drawRoundRect(
                                color = accent.copy(alpha = if (isSel) 0.38f else 0.2f),
                                topLeft = Offset(bx0, size.height * 0.12f),
                                size = androidx.compose.ui.geometry.Size((bx1 - bx0).coerceAtLeast(2f), size.height * 0.76f),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
                            )
                            // пакет 11: видео - плёнка кадров источника (декодируются в фоне) и волна его звука внизу полосы
                            if (l.id in videoIds) {
                                val top = size.height * 0.12f
                                val bh = size.height * 0.76f
                                val v0 = hScroll.value.toFloat()
                                val v1 = v0 + viewportPx
                                if (stripVer >= 0) clipRect(bx0, top, bx1, top + bh) {
                                    val tileW = (bh * vm.videoAspect(l.id)).coerceIn(12.dp.toPx(), 140.dp.toPx())
                                    for (t in vm.filmstripTiles(l.id, clip, frameWPx, tileW, v0, v1)) {
                                        val img = vm.filmstripFrame(l.id, t.sourceMs) ?: continue
                                        drawImage(img, dstOffset = IntOffset(t.x.toInt(), top.toInt()),
                                            dstSize = IntSize(kotlin.math.ceil(tileW).toInt().coerceAtLeast(1), bh.toInt().coerceAtLeast(1)), alpha = if (isSel) 0.95f else 0.75f)
                                    }
                                    waves[l.id]?.let { pk ->
                                        val step = 2.dp.toPx()
                                        val base = top + bh
                                        val hMax = bh * 0.35f
                                        var x = max(bx0, v0)
                                        val xe = kotlin.math.min(bx1, v1)
                                        while (x < xe) {
                                            val amp = com.vibetoon.domain.project.WaveformMath.amplitude(pk, clip, fps, x / frameWPx, (x + step) / frameWPx)
                                            if (amp > 0f) drawLine(Color(0xFF26C6DA), Offset(x, base), Offset(x, base - max(1f, amp * hMax)), strokeWidth = step * 0.75f)
                                            x += step
                                        }
                                    }
                                }
                            }
                            val hw = 5.dp.toPx()
                            drawRoundRect(accent, Offset(bx0, size.height * 0.12f), androidx.compose.ui.geometry.Size(hw, size.height * 0.76f), androidx.compose.ui.geometry.CornerRadius(4f, 4f))
                            drawRoundRect(accent, Offset(bx1 - hw, size.height * 0.12f), androidx.compose.ui.geometry.Size(hw, size.height * 0.76f), androidx.compose.ui.geometry.CornerRadius(4f, 4f))
                            // засечки рисунков покадрового слоя: квадрат на каждом кадре, где начинается рисунок, и полоска экспозиции до следующего
                            val cs = cellSpans[l.id]
                            if (cs != null) {
                                // спринт 51: у каждого рисунка своя полоска [начало, конец): длина рисунка, а не «до конца таймлайна»
                                val cy = size.height * 0.3f
                                val ch = size.height * 0.4f
                                // 0.3.1: плитки-миниатюры рисунков (как в Aseprite): только видимые и не уже MIN_TILE_DP, картинка - из кэша,
                                // декод заказывается в фоне и не во время Play; прокрутка ничего не декодирует заново
                                val tp = com.vibetoon.domain.perf.FrameThumbPolicy
                                val tileTop = size.height * 0.14f
                                val tileH = size.height * 0.72f
                                val tileGap = 2.dp.toPx()
                                val minTile = tp.MIN_TILE_DP.dp.toPx()
                                val vis0 = hScroll.value.toFloat()
                                val vis1 = vis0 + viewportPx
                                val selCell = if (isSel) tp.spanAt(cs, frame) else null
                                cs.forEach { sp ->
                                    val s = sp[0]
                                    // 0.8.3: рисунок целиком за плашкой - своей длиной и бледно (раньше - чёрточка в 1 кадр, не видно)
                                    val strip = com.vibetoon.domain.anim.TimelineReveal.cellStrip(s, sp[1], clip.start, clip.end)
                                    val end = strip.second.toFloat()
                                    val x0 = s * frameWPx
                                    val xe = (end * frameWPx).coerceAtLeast(x0 + frameWPx)
                                    drawRect(cellColor.copy(alpha = 0.25f), Offset(x0, cy), androidx.compose.ui.geometry.Size(xe - x0, ch))
                                    val tw = tp.tileWidth(xe - x0, tileH, cellAspect, tileGap)
                                    if (frameThumbVer >= 0 && tp.drawable(x0, tw, minTile, vis0, vis1)) {
                                        val tx = x0 + tileGap / 2f
                                        drawRect(Color.White, Offset(tx, tileTop), androidx.compose.ui.geometry.Size(tw, tileH))
                                        vm.frameThumb(l.id, s, decode = true)?.let { img ->
                                            val f = tp.fit(img.width, img.height, tw, tileH)
                                            drawImage(img, dstOffset = IntOffset((tx + f[0]).toInt(), (tileTop + f[1]).toInt()),
                                                dstSize = IntSize(f[2].toInt().coerceAtLeast(1), f[3].toInt().coerceAtLeast(1)))
                                        }
                                        drawRect(cellColor, Offset(tx, tileTop), androidx.compose.ui.geometry.Size(tw, tileH), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                                    } else drawRect(cellColor, Offset(x0, cy), androidx.compose.ui.geometry.Size(frameWPx.coerceAtLeast(6f), ch))
                                    drawLine(cellColor, Offset(xe, cy), Offset(xe, cy + ch), strokeWidth = 1.5f)
                                    if (strip.third) drawRect(hiddenCellShade, Offset(x0, tileTop), androidx.compose.ui.geometry.Size(xe - x0, tileH))
                                    // 0.3.6: выделенный для буфера рисунок - голубая заливка и рамка
                                    if (cellPickAll?.first == l.id && s in cellPickAll!!.second) {
                                        drawRect(PICKED_CELL_COLOR.copy(alpha = 0.22f), Offset(x0, tileTop), androidx.compose.ui.geometry.Size(xe - x0, tileH))
                                        drawRect(PICKED_CELL_COLOR, Offset(x0, tileTop), androidx.compose.ui.geometry.Size(xe - x0, tileH),
                                            style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                                    }
                                    // 0.3.1: рисунок под плейхедом у выбранного слоя - в красной рамке
                                    if (selCell == s) {
                                        val sw = 2.dp.toPx()
                                        drawRect(SELECTED_CELL_COLOR, Offset(x0 + sw / 2f, tileTop - sw), androidx.compose.ui.geometry.Size((xe - x0 - sw).coerceAtLeast(sw), tileH + sw * 2f),
                                            style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
                                        // 0.3.3: ручки-стрелки по краям рамки: тянуть - удлинить/укоротить рисунок
                                        if (cellDragOn) {
                                            drawCellHandle(x0, tileTop + tileH / 2f, tileH, left = true)
                                            drawCellHandle(xe, tileTop + tileH / 2f, tileH, left = false)
                                        }
                                    }
                                }
                                // 0.8.18: зона цикла - янтарная полоса под рисунками на всю длину зацикленного куска, первый цикл
                                // ярче (длина одного цикла), засечки на стыках циклов, края зоны - на всю высоту, подпись «N к. ×K»
                                cycleZones[l.id]?.forEach { z ->
                                    val zx0 = z.start * frameWPx; val zx1 = z.end * frameWPx
                                    if (zx1 >= vis0 && zx0 <= vis1) {
                                        val by = tileTop + tileH + 1.dp.toPx()
                                        val bh = (size.height - by - 1.dp.toPx()).coerceAtLeast(3.dp.toPx())
                                        drawRect(CYCLE_ZONE_COLOR.copy(alpha = 0.35f), Offset(zx0, by), androidx.compose.ui.geometry.Size(zx1 - zx0, bh))
                                        drawRect(CYCLE_ZONE_COLOR.copy(alpha = 0.85f), Offset(zx0, by), androidx.compose.ui.geometry.Size(minOf(z.period * frameWPx, zx1 - zx0), bh))
                                        drawRect(CYCLE_ZONE_COLOR.copy(alpha = 0.08f), Offset(zx0, tileTop), androidx.compose.ui.geometry.Size(zx1 - zx0, tileH))
                                        val ew = 2.dp.toPx()
                                        drawLine(CYCLE_ZONE_COLOR, Offset(zx0 + ew / 2f, tileTop - 2.dp.toPx()), Offset(zx0 + ew / 2f, by + bh), strokeWidth = ew)
                                        drawLine(CYCLE_ZONE_COLOR, Offset(zx1 - ew / 2f, tileTop - 2.dp.toPx()), Offset(zx1 - ew / 2f, by + bh), strokeWidth = ew)
                                        for (b in z.boundaries()) drawLine(CYCLE_ZONE_COLOR, Offset(b * frameWPx, tileTop), Offset(b * frameWPx, by + bh), strokeWidth = 1.dp.toPx(),
                                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5f, 4f)))
                                        val label = com.vibetoon.ui.i18n.translate(zoneCtx, zoneLang, "Цикл: ${z.period} кадров ×${z.cycles}")
                                        val room = zx1 - zx0 - 6.dp.toPx()
                                        if (room > 28.dp.toPx() && bh >= 8.dp.toPx()) {
                                            val lay = zoneMeasurer.measure(label, TextStyle(fontSize = 8.sp, color = Color.Black), maxLines = 1, softWrap = false)
                                            if (lay.size.width <= room) drawText(lay, topLeft = Offset(zx0 + 4.dp.toPx(), by + (bh - lay.size.height) / 2f))
                                        }
                                    }
                                }
                                // 0.3.3: призрак новой длины рисунка, пока тянется ручка рамки
                                // 0.4.8: выделенная группа (2+ рисунка) - общая голубая скобка над рисунками и число рисунков
                                val groupPick = cellPickAll?.takeIf { it.first == l.id && it.second.size >= 2 }?.second
                                if (groupPick != null) {
                                    val g0 = cs.firstOrNull { it[0] in groupPick }
                                    val g1 = cs.lastOrNull { it[0] in groupPick }
                                    if (g0 != null && g1 != null && g0 !== g1) {
                                        val gl = g0[0] * frameWPx; val gr = g1[1] * frameWPx
                                        val gy = tileTop - 3.dp.toPx()
                                        val gw = 2.dp.toPx()
                                        drawLine(PICKED_CELL_COLOR, Offset(gl, gy), Offset(gr, gy), strokeWidth = gw)
                                        drawLine(PICKED_CELL_COLOR, Offset(gl, gy), Offset(gl, tileTop + tileH), strokeWidth = gw)
                                        drawLine(PICKED_CELL_COLOR, Offset(gr, gy), Offset(gr, tileTop + tileH), strokeWidth = gw)
                                    }
                                }
                                // 0.4.8: призрак длины всей группы, пока тянется правая ручка рисунка из группы
                                cellResize?.takeIf { it[0] == l.id && it[4] == 2 && groupPick != null && it[1] in groupPick }?.let { d ->
                                    val sel0 = cs.firstOrNull { it[0] == d[1] }
                                    val delta = if (sel0 != null) d[5] - (sel0[1] - sel0[0]) else 0
                                    com.vibetoon.domain.project.FrameGroup.resizedSpan(cs, groupPick!!, delta, com.vibetoon.ui.MAX_FRAME_HOLD)?.let { g ->
                                        val gx0 = g[0] * frameWPx; val gx1 = (g[1] * frameWPx).coerceAtLeast(gx0 + 2f)
                                        drawRect(PICKED_CELL_COLOR.copy(alpha = 0.16f), Offset(gx0, tileTop), androidx.compose.ui.geometry.Size(gx1 - gx0, tileH))
                                        drawRect(PICKED_CELL_COLOR, Offset(gx0, tileTop), androidx.compose.ui.geometry.Size(gx1 - gx0, tileH),
                                            style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
                                    }
                                }
                                cellResize?.takeIf { it[0] == l.id }?.let { d ->
                                    val gx0 = d[2] * frameWPx
                                    val gx1 = (d[3] * frameWPx).coerceAtLeast(gx0 + 2f)
                                    drawRect(SELECTED_CELL_COLOR.copy(alpha = 0.18f), Offset(gx0, tileTop), androidx.compose.ui.geometry.Size(gx1 - gx0, tileH))
                                    drawRect(SELECTED_CELL_COLOR, Offset(gx0, tileTop), androidx.compose.ui.geometry.Size(gx1 - gx0, tileH),
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
                                }
                                // спринт 66: призрак перетаскиваемого рисунка на кадре, куда он встанет
                                // 0.4.8: взят рисунок из группы - призраки всех рисунков группы на новом месте
                                val dragGroup = cellDrag?.takeIf { it[0] == l.id && it[1] != it[2] && groupPick != null && it[1] in groupPick }
                                if (dragGroup != null) {
                                    for (g in com.vibetoon.domain.project.FrameGroup.movedSpans(cs, groupPick!!, dragGroup[2] - dragGroup[1])) {
                                        val gx0 = g[0] * frameWPx; val gx1 = (g[1] * frameWPx).coerceAtLeast(gx0 + frameWPx.coerceAtLeast(6f))
                                        drawRect(Color(0xFFFB8C00).copy(alpha = 0.35f), Offset(gx0, size.height * 0.2f), androidx.compose.ui.geometry.Size(gx1 - gx0, size.height * 0.6f))
                                        drawLine(Color(0xFFFB8C00), Offset(gx0, 0f), Offset(gx0, size.height), strokeWidth = 2f)
                                    }
                                } else cellDrag?.takeIf { it[0] == l.id && it[1] != it[2] }?.let { d ->
                                    val gx = d[2] * frameWPx
                                    drawRect(Color(0xFFFB8C00).copy(alpha = 0.55f), Offset(gx, size.height * 0.2f), androidx.compose.ui.geometry.Size(frameWPx.coerceAtLeast(6f), size.height * 0.6f))
                                    drawLine(Color(0xFFFB8C00), Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 2f)
                                }
                            }
                            val kh = ROW_H.toPx()   // 0.3.3: ключи обычного размера и в высокой строке покадрового слоя
                            for (wf in warpFrames) {
                                val pickedW = (l.id to wf) in keySel
                                val x = (wf + if (pickedW) keyDragDelta else 0) * frameWPx
                                if (pickedW) drawCircle(Color(0xFFFB8C00).copy(alpha = 0.45f), kh * 0.42f, Offset(x, size.height / 2f))
                                if (wf in fxFrames) drawFxStar(x, size.height / 2f, kh * 0.3f, if (pickedW) Color(0xFFFB8C00) else FX_KEY_COLOR)
                                else drawDiamond(x, size.height / 2f, kh * 0.2f, if (pickedW) Color(0xFFFB8C00) else Color(0xFFFFA726))
                            }
                            // ключ с плавностью рисуется кружком, линейный - ромбом
                            for (k in keys) {
                                val picked = (l.id to k.frame) in keySel
                                val kc = if (picked) Color(0xFFFB8C00) else accent
                                val x = (k.frame + if (picked) keyDragDelta else 0) * frameWPx
                                if (picked) drawCircle(kc.copy(alpha = 0.45f), kh * 0.42f, Offset(x, size.height / 2f))
                                if (k.easing == EasingType.LINEAR) drawDiamond(x, size.height / 2f, kh * 0.28f, kc)
                                else drawCircle(kc, kh * 0.26f, Offset(x, size.height / 2f))
                                // на том же кадре есть и ключ эффекта - маленькая искра над ключом слоя
                                if (k.frame in fxFrames) drawFxStar(x, size.height / 2f - kh * 0.34f, kh * 0.14f, if (picked) Color(0xFFFB8C00) else FX_KEY_COLOR)
                                // 0.3.7: зацикленная кривая ключа - маленькое голубое кольцо справа снизу от ключа
                                if (com.vibetoon.domain.anim.CurveLoop.isLooped(k.curve)) drawCircle(LOOP_KEY_COLOR, kh * 0.1f,
                                    Offset(x + kh * 0.3f, size.height / 2f + kh * 0.24f), style = androidx.compose.ui.graphics.drawscope.Stroke(kh * 0.05f))
                                // 0.7.5: ключ не всех свойств (раздельные ключи) - белая точка в центре ромба
                                if (k.mask != com.vibetoon.domain.anim.Channels.ALL) drawCircle(Color.White, kh * 0.08f, Offset(x, size.height / 2f))
                            }
                            // ключи времени символа: ровно на своём кадре (по центру, как ромбы ключей и плейхед).
                            // Раньше засечка рисовалась со сдвигом +3dp вправо и выглядела «сбоку» от красной линии.
                            timeKeyMap[l.id]?.let { tks ->
                                val purple = Color(0xFFAB47BC)
                                // отрезки одинаковой формы: сплошная полупрозрачная полоса + подпись; переход - клин к следующей форме
                                val names = instMarkers[l.id].orEmpty()
                                val short = instShort[l.id].orEmpty()
                                for (run in com.vibetoon.domain.project.SymbolMath.formRuns(tks, duration)) {
                                    val x0 = run.start * frameWPx
                                    val x1 = run.end * frameWPx
                                    val top = size.height * 0.62f
                                    val h = size.height * 0.26f
                                    if (run.hold) {
                                        drawRoundRect(purple.copy(alpha = 0.22f), Offset(x0, top), androidx.compose.ui.geometry.Size((x1 - x0).coerceAtLeast(2f), h), androidx.compose.ui.geometry.CornerRadius(4f, 4f))
                                        drawLine(purple.copy(alpha = 0.7f), Offset(x0, top + h / 2f), Offset(x1, top + h / 2f), strokeWidth = 1.5f)
                                    } else {
                                        val wedge = Path().apply { moveTo(x0, top + h); lineTo(x1, top); lineTo(x1, top + h); close() }
                                        drawPath(wedge, purple.copy(alpha = 0.3f))
                                    }
                                    // подпись: короткое имя формы («30» вместо «Обычный слой 30»), не шире своего отрезка -
                                    // соседние подписи больше не наезжают друг на друга
                                    val full = com.vibetoon.domain.project.SymbolForms.labelFor(names, run.value)?.name
                                    val label = full?.let { short[it] ?: it } ?: "${run.value + 1}"
                                    val room = (x1 - x0) - 8.dp.toPx()
                                    if (room > 12.dp.toPx()) drawText(measurer, label, topLeft = Offset(x0 + 5.dp.toPx(), top - 1.dp.toPx()),
                                        style = TextStyle(fontSize = 8.sp, color = textColor.copy(alpha = 0.85f)), maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        size = androidx.compose.ui.geometry.Size(room, size.height * 0.4f))
                                }
                                for (tk in tks) {
                                    val picked = (l.id to tk.frame) in keySel
                                    val x = (tk.frame + if (picked) keyDragDelta else 0) * frameWPx
                                    val c = if (picked) Color(0xFFFB8C00) else purple
                                    if (picked) drawCircle(c.copy(alpha = 0.45f), size.height * 0.42f, Offset(x, size.height / 2f))
                                    val w = 6.dp.toPx()
                                    // песочные часы = ключ времени; Hold - сплошные, плавный переход - контур
                                    val glass = Path().apply {
                                        moveTo(x - w / 2f, size.height * 0.14f); lineTo(x + w / 2f, size.height * 0.14f); lineTo(x, size.height * 0.5f)
                                        lineTo(x + w / 2f, size.height * 0.86f); lineTo(x - w / 2f, size.height * 0.86f); lineTo(x, size.height * 0.5f); close()
                                    }
                                    if (tk.ease == com.vibetoon.domain.project.TimeEase.HOLD) drawPath(glass, c)
                                    else drawPath(glass, c, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
                                }
                            }
                            drawPlayhead(frame * frameWPx, playheadColor)
                        }
                    }
                    // Строки костей: ключи позы - ромбы ◆ с белой обводкой (отличаются от ключей слоёв); тап по ромбу
                    // выбирает кость и ключ и переносит плейхед на кадр ключа, тап мимо - выбирает кость.
                    for (b in boneRows) {
                        val bFrames = remember(animation, b.id) { com.vibetoon.domain.anim.BoneKeys.frames(b.id, animation.tracks) }
                        val bFramesNow = rememberUpdatedState(bFrames)
                        val bSel = b.id in selection
                        Canvas(
                            Modifier
                                .width(contentW).height(ROW_H)
                                .background(if (bSel) BONE_KEY_COLOR.copy(alpha = 0.12f) else BONE_KEY_COLOR.copy(alpha = 0.04f))
                                .pointerInput(b.id, frameWPx) {
                                    detectTapGestures { pos ->
                                        val hitF = com.vibetoon.domain.anim.BoneKeys.hit(bFramesNow.value, pos.x, frameWPx, 14.dp.toPx())
                                        if (hitF != null) vm.selectBoneKey(b.id, hitF) else vm.selectBoneRow(b.id)
                                    }
                                }
                        ) {
                            drawLine(lineColor, Offset(0f, size.height), Offset(size.width, size.height))
                            drawLine(BONE_KEY_COLOR.copy(alpha = 0.35f), Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), strokeWidth = 1f)
                            for (m in markers) drawLine(markerColor.copy(alpha = 0.5f), Offset(m * frameWPx, 0f), Offset(m * frameWPx, size.height), strokeWidth = 1.5f)
                            for (f in bFrames) {
                                val picked = (b.id to f) in keySel
                                val x = (f + if (picked) keyDragDelta else 0) * frameWPx
                                if (picked) drawCircle(Color(0xFFFB8C00).copy(alpha = 0.45f), size.height * 0.42f, Offset(x, size.height / 2f))
                                drawBoneKey(x, size.height / 2f, size.height * 0.3f, if (picked) Color(0xFFFB8C00) else BONE_KEY_COLOR)
                            }
                            drawPlayhead(frame * frameWPx, playheadColor)
                        }
                    }
                    // Полосы аудио: клип звука (по умолчанию длина файла), края и середина тянутся как у слоёв
                    for (a in audio) {
                        val aclip = clips[a.id] ?: vm.clipOf(a.id)
                        val aclipNow = rememberUpdatedState(aclip)
                        val aSelNow = rememberUpdatedState(a.id in selection)
                        Canvas(
                            Modifier
                                .width(contentW).height(ROW_H)
                                .clipGestures(a.id, frameWPx, aclipNow, aSelNow, vm, scope = keyScope, hScroll = hScroll, viewportPx = { viewportPx })
                                .background(if (a.id in selection) accent.copy(alpha = 0.12f) else Color.Transparent)
                                .combinedClickable(onClick = { if (multi) vm.toggleSelect(a.id) else vm.selectLayer(a.id) }, onLongClick = { longRow(a.id) })
                        ) {
                            val x0 = aclip.start * frameWPx
                            val x1 = aclip.end * frameWPx
                            drawRoundRect(
                                color = accent.copy(alpha = 0.35f),
                                topLeft = Offset(x0, size.height * 0.2f),
                                size = androidx.compose.ui.geometry.Size((x1 - x0).coerceAtLeast(2f), size.height * 0.6f),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f)
                            )
                            // волновая форма: симметричная гистограмма пиков громкости, строго по времени источника (зум, скорость, реверс)
                            waves[a.id]?.let { pk ->
                                val step = 2.dp.toPx()
                                val vis0 = max(x0, hScroll.value.toFloat())
                                val vis1 = kotlin.math.min(x1, (hScroll.value + viewportPx).toFloat())
                                val mid = size.height / 2f
                                val half = size.height * 0.3f
                                var x = vis0
                                while (x < vis1) {
                                    val amp = com.vibetoon.domain.project.WaveformMath.amplitude(pk, aclip, fps, x / frameWPx, (x + step) / frameWPx)
                                    val h = max(1f, amp * half)
                                    drawLine(Color(0xFF26C6DA).copy(alpha = if (a.muted) 0.3f else 1f), Offset(x, mid - h), Offset(x, mid + h), strokeWidth = step * 0.75f)
                                    x += step
                                }
                                if (vis1 > vis0 && pk.isNotEmpty()) vm.waveformDrawn(a.id, pk)
                            }
                            val hw = 5.dp.toPx()
                            drawRoundRect(accent, Offset(x0, size.height * 0.2f), androidx.compose.ui.geometry.Size(hw, size.height * 0.6f), androidx.compose.ui.geometry.CornerRadius(4f, 4f))
                            drawRoundRect(accent, Offset(x1 - hw, size.height * 0.2f), androidx.compose.ui.geometry.Size(hw, size.height * 0.6f), androidx.compose.ui.geometry.CornerRadius(4f, 4f))
                            drawLine(lineColor, Offset(0f, size.height), Offset(size.width, size.height))
                            drawPlayhead(frame * frameWPx, playheadColor)
                        }
                    }
                }
                // Зона захвата playhead: широкая полоса вдоль ВСЕЙ красной линии на всю высоту,
                // перетаскивать можно в любом её месте, а не только за маркер.
                Box(Modifier.matchParentSize()) {
                    marquee.value?.let { m ->
                        Canvas(Modifier.matchParentSize()) {
                            drawRect(Color(0xFFFB8C00).copy(alpha = 0.18f), m.topLeft, m.size)
                            drawRect(Color(0xFFFB8C00), m.topLeft, m.size, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
                        }
                    }
                    Box(
                        Modifier
                            .offset { IntOffset((frameWPx * frameS.value - PLAYHEAD_GRAB_W.toPx() / 2f).roundToInt(), 0) }
                            .width(PLAYHEAD_GRAB_W)
                            .fillMaxHeight()
                            .pointerInput(frameWPx, duration) {
                                // красная линия у правого (или левого) края: холст таймлайна плавно прокручивается, пока палец удерживается
                                kotlinx.coroutines.coroutineScope {
                                    val sc = this
                                    var posPx = 0f
                                    var job: Job? = null
                                    fun scrub() = vm.scrubTo(vm.snapFrame((posPx / frameWPx).roundToInt(), (10.dp.toPx() / frameWPx).roundToInt().coerceAtLeast(1)))
                                    detectHorizontalDragGestures(
                                        onDragStart = {
                                            posPx = frameState.value * frameWPx
                                            job = sc.edgeScroll(hScroll, { viewportPx }, 56.dp.toPx(), 22.dp.toPx(), { posPx }) { used -> posPx += used; scrub() }
                                        },
                                        onDragEnd = { job?.cancel() }, onDragCancel = { job?.cancel() },
                                        onHorizontalDrag = { change, dragX ->
                                            change.consume()
                                            posPx += dragX
                                            scrub()
                                        }
                                    )
                                }
                            }
                    )
                }
            }
        }
        }
    }
    if (showSettings) TimelineSettingsDialog(duration, fps, vm::setTimeline, vm.autoTimelineLength(), vm::setAutoTimelineLength,
        guard0 = clipGuard, onGuard = { clipGuard = it; writeClipGuard(it) }) { showSettings = false }
    if (showScenes) ScenesDialog(vm, scenes, activeSc ?: sceneNow, activeSc != null, fps, scenePlayOnly) { showScenes = false }
    if (showHierarchy) TransformHierarchyDialog(vm, selected) { showHierarchy = false }
    selected?.let { sid -> if (showKeyList) KeyListDialog(vm, sid) { showKeyList = false } }
}

/**
 * Автопрокрутка у края: пока позиция пальца [pos] (в координатах содержимого таймлайна) ближе [edgePx] к краю окна,
 * таймлайн прокручивается в эту сторону со скоростью до [maxStepPx] за тик; [onMoved] получает реально пройденный путь.
 */
// исход ожидания долгого нажатия по дорожкам ключей
private const val TAP_UP = 0
private const val TAP_CANCEL = 1
private const val TAP_LONG = 2

private fun CoroutineScope.edgeScroll(
    hScroll: ScrollState, viewportPx: () -> Int, edgePx: Float, maxStepPx: Float, pos: () -> Float, onMoved: (Float) -> Unit
): Job = launch {
    while (true) {
        delay(16)
        val sx = pos() - hScroll.value
        val vp = viewportPx()
        val v = when {
            vp > 0 && sx > vp - edgePx -> ((sx - (vp - edgePx)) / edgePx).coerceIn(0f, 1f) * maxStepPx
            sx < edgePx && hScroll.value > 0 -> -((edgePx - sx) / edgePx).coerceIn(0f, 1f) * maxStepPx
            else -> 0f
        }
        if (v != 0f) {
            val used = hScroll.scrollBy(v)
            if (used != 0f) onMoved(used)
        }
    }
}

/**
 * Поле времени в формате ММ:СС:КК. Ввод как на калькуляторе: цифры выравниваются вправо
 * ("106" -> 00:01:06), на кадр значение переводится по FPS проекта.
 */
/** Поле времени читает кадр сам: пересоздаётся оно одно, а не вся панель. */
@Composable
private fun FrameFieldHost(frame: State<Int>, fps: Int, offset: Int, max: Int, onFrame: (Int) -> Unit) =
    FrameField((frame.value - offset).coerceAtLeast(0), fps, max) { onFrame(it + offset) }

@Composable
private fun FrameField(frame: Int, fps: Int, max: Int, onFrame: (Int) -> Unit) {
    var text by remember(frame, fps) { mutableStateOf(TimeFormat.format(frame, fps)) }
    androidx.compose.foundation.text.BasicTextField(
        value = text,
        onValueChange = { v ->
            val f = TimeFormat.parseDigits(v.filter { it.isDigit() }, fps).coerceIn(0, max)
            text = TimeFormat.format(f, fps)
            onFrame(f)
        },
        singleLine = true,
        textStyle = TextStyle(fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier
            .width(92.dp)
            .height(32.dp)
            .border(1.dp, MaterialTheme.colorScheme.outline, androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 7.dp)
    )
}

/**
 * Настройки таймлайна (спринт 41): длительность временем «ММ:СС» (или «ММ:СС:КК») и кадрами - поля связаны; FPS 1–120
 * пресетами и вводом. Смена FPS сохраняет длительность по времени. Предел - [TimeFormat.MAX_DURATION_FRAMES] кадров
 * (при 24 fps это 50 минут). Окно адаптивное: помещается на телефон и планшет, содержимое прокручивается.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TimelineSettingsDialog(duration: Int, fps: Int, onApply: (Int, Int) -> Unit, autoLength0: Boolean = true,
                                   onAutoLength: (Boolean) -> Unit = {}, pull0: Boolean = framePullPref(),
                                   onPull: (Boolean) -> Unit = framePullWriter(), guard0: Boolean = false,
                                   onGuard: (Boolean) -> Unit = {}, onDismiss: () -> Unit) {
    var frames by remember { mutableStateOf(duration.toString()) }
    var autoLength by remember { mutableStateOf(autoLength0) }
    var pull by remember { mutableStateOf(pull0) }
    var guard by remember { mutableStateOf(guard0) }
    var rate by remember { mutableStateOf(fps.toString()) }
    var time by remember { mutableStateOf(TimeFormat.durationText(duration, fps)) }
    val f = com.vibetoon.domain.anim.FrameRates.parse(rate)
    val d = frames.trim().toIntOrNull()?.takeIf { it in 1..TimeFormat.MAX_DURATION_FRAMES }
    val timeOk = f != null && TimeFormat.parseDuration(time, f)?.let { it in 1..TimeFormat.MAX_DURATION_FRAMES } == true
    // частота экрана: при fps выше неё просмотр пропускает кадры (воспроизведение идёт по времени), экспорт - нет
    val view = androidx.compose.ui.platform.LocalView.current
    val refresh = remember(view) { runCatching { view.display?.refreshRate }.getOrNull() ?: 60f }
    fun setRate(text: String) {
        val old = com.vibetoon.domain.anim.FrameRates.parse(rate)
        rate = text
        val now = com.vibetoon.domain.anim.FrameRates.parse(text) ?: return
        // длительность по времени остаётся прежней: пересчитываем число кадров
        val cur = frames.trim().toIntOrNull() ?: return
        if (old != null && old != now) {
            val n = TimeFormat.reframe(cur, old, now)
            frames = n.toString(); time = TimeFormat.durationText(n, now)
        }
    }
    com.vibetoon.ui.shell.AdaptiveDialog(
        onDismissRequest = onDismiss, title = "Настройки таймлайна", maxWidth = 520.dp,
        buttons = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
            TextButton(onClick = { if (d != null && f != null) { onApply(d, f); onDismiss() } }, enabled = d != null && f != null) { Text("Применить") }
        }
    ) {
        OutlinedTextField(
            value = time,
            onValueChange = { t ->
                time = t.filter { it.isDigit() || it == ':' || it == '.' || it == ',' }.take(12)
                val n = f?.let { TimeFormat.parseDuration(time, it) }
                if (n != null) frames = n.toString()
            },
            label = { Text("Длительность (мин:сек)") }, singleLine = true, isError = !timeOk,
            supportingText = { Text("Например 1:30 или 0:05:12 (мин:сек:кадры)", fontSize = 11.sp) },
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text)
        )
        OutlinedTextField(
            value = frames,
            onValueChange = { t ->
                frames = t.filter(Char::isDigit).take(6)
                val n = frames.toIntOrNull()
                if (n != null && f != null && n >= 1) time = TimeFormat.durationText(n, f)
            },
            label = { Text("Всего кадров") }, singleLine = true, isError = d == null,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )
        OutlinedTextField(
            value = rate, onValueChange = { setRate(it.filter(Char::isDigit).take(3)) },
            label = { Text("FPS (1-${TimeFormat.MAX_FPS})") }, singleLine = true,
            isError = f == null, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )
        androidx.compose.foundation.layout.FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (o in com.vibetoon.domain.anim.FrameRates.PROJECT_PRESETS) {
                FilterChip(selected = rate == o.toString(), onClick = { setRate(o.toString()) }, label = { Text("$o", maxLines = 1, softWrap = false) })
            }
        }
        Text(
            if (d != null && f != null) "Длительность: ${TimeFormat.format(d, f)} (мин:сек:кадры)" else "Введите числа",
            fontSize = 12.sp
        )
        if (f != null) Text("Наибольшая длительность при этой частоте: {}".replace("{}", TimeFormat.formatDuration(TimeFormat.MAX_DURATION_FRAMES, f)),
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        // 0.4.1: авто-длина таймлайна - переключатель здесь же, где задают длительность
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Авто-длина таймлайна", fontSize = 14.sp)
                Text("Длина проекта следует за последним рисунком или слоем: удлинили его за конец - проект растёт, укоротили у конца - сжимается. Undo отменяет и то, и другое",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
            androidx.compose.material3.Switch(checked = autoLength, onCheckedChange = { autoLength = it; onAutoLength(it) })
        }
        // 0.5.6: подтяжка следующих рисунков при укорочении (как авто-длина - применяется сразу)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Подтягивать следующие рисунки при укорочении", fontSize = 14.sp)
                Text("Укоротили рисунок покадрового слоя («−», ручка рамки, группа) - следующие рисунки сдвигаются влево на освободившиеся кадры, промежутки между ними сохраняются. Выкл. - остаётся пустой промежуток, как раньше. Undo отменяет одним шагом",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
            androidx.compose.material3.Switch(checked = pull, onCheckedChange = { pull = it; onPull(it) })
        }
        // 0.8.3: защита плашек от случайного касания (как подтяжка - применяется сразу)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Защита плашек от случайного касания", fontSize = 14.sp)
                Text("Край и перенос плашки слоя - только после короткого удержания пальца на месте (отклик вибрацией); быстрый свайп листает таймлайн и длину не меняет. Выкл. - край тянется сразу горизонтальным сдвигом. Вертикальная прокрутка длину не меняет в обоих случаях",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
            androidx.compose.material3.Switch(checked = guard, onCheckedChange = { guard = it; onGuard(it) })
        }
        if (f != null && com.vibetoon.domain.anim.FrameRates.exceedsDisplay(f, refresh))
            Text("Экран показывает до {} кадров в секунду: при просмотре часть кадров пропускается, в экспорт попадают все"
                .replace("{}", com.vibetoon.domain.anim.FrameRates.shownPerSecond(f, refresh).toString()),
                fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
        Text("Ключи остаются на своих номерах кадров.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
    }
}

/** 0.5.6: «Подтягивать следующие рисунки при укорочении» - значение из настроек (vt_app, по умолчанию вкл.). */
@Composable
private fun framePullPref(): Boolean {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return remember(ctx) {
        runCatching {
            ctx.getSharedPreferences("vt_app", android.content.Context.MODE_PRIVATE)
                .getBoolean(com.vibetoon.domain.project.FrameRipple.PREF_PULL, com.vibetoon.domain.project.FrameRipple.PULL_DEFAULT)
        }.getOrDefault(com.vibetoon.domain.project.FrameRipple.PULL_DEFAULT)
    }
}

/** 0.5.6: запись настройки подтяжки (тот же ключ читает MainViewModel.pullOnShrink). */
@Composable
private fun framePullWriter(): (Boolean) -> Unit {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return remember(ctx) {
        { on: Boolean ->
            runCatching {
                ctx.getSharedPreferences("vt_app", android.content.Context.MODE_PRIVATE).edit()
                    .putBoolean(com.vibetoon.domain.project.FrameRipple.PREF_PULL, on).apply()
            }
            Unit
        }
    }
}

/** 0.8.3: «Защита плашек от случайного касания» - значение из настроек (vt_app, по умолчанию выкл.). */
@Composable
private fun clipGuardPref(): Boolean {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return remember(ctx) {
        runCatching {
            ctx.getSharedPreferences("vt_app", android.content.Context.MODE_PRIVATE).getBoolean(ClipEdgeGate.PREF, ClipEdgeGate.DEFAULT)
        }.getOrDefault(ClipEdgeGate.DEFAULT)
    }
}

/** 0.8.3: запись настройки защиты плашек. */
@Composable
private fun clipGuardWriter(): (Boolean) -> Unit {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return remember(ctx) {
        { on: Boolean ->
            runCatching { ctx.getSharedPreferences("vt_app", android.content.Context.MODE_PRIVATE).edit().putBoolean(ClipEdgeGate.PREF, on).apply() }
            Unit
        }
    }
}

/** Метка маркера: треугольник остриём вниз, центр ровно на кадре [x], и тонкая линия кадра поверх плейхеда. */
private fun DrawScope.drawMarkerTag(x: Float, color: Color, halfW: Float, h: Float) {
    drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5f)
    val tag = Path().apply { moveTo(x - halfW, 0f); lineTo(x + halfW, 0f); lineTo(x, h); close() }
    drawPath(tag, color)
}

private fun DrawScope.drawPlayhead(x: Float, color: Color) {
    drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 3f)
}

/** Цвет ключей костей на таймлайне (голубой, как суставы костей на холсте). */
private val BONE_KEY_COLOR = Color(0xFF26C6DA)

/** Ключ кости: ромб ◆ с белой обводкой и тёмной сердцевиной - не путается с ромбами/кружками ключей слоёв. */
private fun DrawScope.drawBoneKey(cx: Float, cy: Float, r: Float, color: Color) {
    drawDiamond(cx, cy, r + 2.5f, Color.White)
    drawDiamond(cx, cy, r, color)
    drawDiamond(cx, cy, r * 0.38f, Color(0xFF102027))
}

/**
 * 0.3.3: ручка края красной рамки рисунка: красная плашка на краю со стрелкой наружу (◂ слева, ▸ справа) -
 * векторный треугольник, не символ шрифта.
 */
private fun DrawScope.drawCellHandle(x: Float, cy: Float, tileH: Float, left: Boolean) {
    val w = 9.dp.toPx()
    val h = (tileH * 0.62f).coerceIn(14.dp.toPx(), 40.dp.toPx())
    val bx = if (left) x - w * 0.35f else x - w * 0.65f
    drawRoundRect(SELECTED_CELL_COLOR, Offset(bx, cy - h / 2f), androidx.compose.ui.geometry.Size(w, h), androidx.compose.ui.geometry.CornerRadius(w / 2f, w / 2f))
    val a = w * 0.32f
    val mx = bx + w / 2f
    val tri = Path().apply {
        if (left) { moveTo(mx - a, cy); lineTo(mx + a * 0.8f, cy - a * 1.3f); lineTo(mx + a * 0.8f, cy + a * 1.3f) }
        else { moveTo(mx + a, cy); lineTo(mx - a * 0.8f, cy - a * 1.3f); lineTo(mx - a * 0.8f, cy + a * 1.3f) }
        close()
    }
    drawPath(tri, Color.White)
}

/** 0.3.3: цвет ключей эффектов (звезда-искра). */
private val FX_KEY_COLOR = Color(0xFFFFD54F)

/** 0.3.3: ключ эффекта - векторная четырёхлучевая звезда с тёмной обводкой (VectorGlyphs.fxStar), не ромб и не эмодзи. */
private fun DrawScope.drawFxStar(cx: Float, cy: Float, r: Float, color: Color) {
    val pts = com.vibetoon.domain.ui.VectorGlyphs.fxStar(cx, cy, r)
    val p = Path().apply {
        moveTo(pts[0], pts[1])
        var i = 2
        while (i + 1 < pts.size) { lineTo(pts[i], pts[i + 1]); i += 2 }
        close()
    }
    drawPath(p, Color(0xFF3E2723), style = androidx.compose.ui.graphics.drawscope.Stroke(width = (r * 0.35f).coerceAtLeast(1.5f)))
    drawPath(p, color)
}

/**
 * 0.8.15 (Бета): строка группы «2D» на таймлайне - папка, контроллер или ось контроллера. Ключи - круги цвета метки
 * контроллера (папки - её цвета): залитый круг - активный контроллер, кольцо с точкой - остальные; выделенные обведены.
 * Тап по ключу - выделить (в режиме «Несколько» - добавить/снять) и перейти к нему, мимо - перемотка и снять выделение;
 * долгое нажатие и перенос - сдвиг выделенных ключей по кадрам (одна запись Undo); «+◆» - ключ на текущем кадре.
 */
@Composable
private fun PadTimelineRow(vm: MainViewModel, row: com.vibetoon.domain.anim.PadTlRow, pads: List<com.vibetoon.domain.anim.ParamPad>,
                           sel: Set<com.vibetoon.domain.anim.PadKeyRef>, activeId: Int, frame: Int, frameWPx: Float, duration: Int,
                           contentW: androidx.compose.ui.unit.Dp, hScroll: ScrollState, viewportPx: Int, lineColor: Color, playheadColor: Color,
                           accent: Color, dragDx: Int, onDragDx: (Int) -> Unit) {
    val color = Color(row.color)
    // 0.8.16: у папки - цвета контроллеров с ключом на кадре; у контроллера и оси - цвет метки
    val colors = remember(row, pads) { com.vibetoon.domain.anim.PadTlRows.frameColors(row, pads) }
    val one = remember(row.color) { intArrayOf(row.color) }
    val rowNow = rememberUpdatedState(row)
    val padsNow = rememberUpdatedState(pads)
    val selNow = rememberUpdatedState(sel)
    val haptic = LocalHapticFeedback.current
    val activeFolder = pads.firstOrNull { it.id == activeId }?.folder ?: -1
    val activeFrames = remember(pads, activeId) { com.vibetoon.domain.anim.PadTimeline.frames(pads, activeId).toHashSet() }
    val indent = when (row.kind) {
        com.vibetoon.domain.anim.PadTlRow.FOLDER -> 8
        com.vibetoon.domain.anim.PadTlRow.PAD -> if (row.folder >= 0) 18 else 10
        else -> 32
    }
    Row {
        Row(Modifier.width(NAME_W).height(PAD_KEYS_H).padding(start = indent.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            when (row.kind) {
                com.vibetoon.domain.anim.PadTlRow.FOLDER -> {
                    Text(if (row.folded) "▸" else "▾", fontSize = 13.sp,
                        modifier = Modifier.clickable { vm.padTlToggle(com.vibetoon.domain.anim.PadTlRows.folderKey(row.folder)) }.padding(horizontal = 3.dp))
                    Icon(Icons.Default.Folder, null, Modifier.size(13.dp), tint = color)
                    Text(row.label, modifier = Modifier.padding(start = 4.dp).weight(1f).clickable { vm.padTlToggle(com.vibetoon.domain.anim.PadTlRows.folderKey(row.folder)) },
                        fontSize = 11.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
                com.vibetoon.domain.anim.PadTlRow.PAD -> {
                    val desc = L(if (row.folded) "Показать строки осей" else "Скрыть строки осей")
                    Text(if (row.folded) "▸" else "▾", fontSize = 12.sp,
                        modifier = Modifier.clickable { vm.padTlToggleAxes(row.pad) }.semantics { contentDescription = desc }.padding(horizontal = 3.dp))
                    Canvas(Modifier.size(9.dp)) { drawCircle(color) }
                    Text(row.label, modifier = Modifier.padding(start = 4.dp).weight(1f).clickable { vm.padSelect(row.pad) }, fontSize = 11.sp, maxLines = 1, softWrap = false,
                        overflow = TextOverflow.Ellipsis, fontWeight = if (row.pad == activeId) FontWeight.Bold else null)
                    val addDesc = L("Ключ контроллера на текущем кадре")
                    Text("+◆", fontSize = 12.sp, color = color, modifier = Modifier.clickable { vm.padKeyNow(row.pad) }.semantics { contentDescription = addDesc }.padding(horizontal = 5.dp))
                }
                else -> {
                    Text(row.label, modifier = Modifier.weight(1f), fontSize = 10.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val addDesc = L("Ключ оси на текущем кадре")
                    Text("+◆", fontSize = 12.sp, color = color, modifier = Modifier.clickable { vm.padKeyNow(row.pad, row.axis) }.semantics { contentDescription = addDesc }.padding(horizontal = 5.dp))
                }
            }
        }
        Box(Modifier.horizontalScroll(hScroll, enabled = false)) {
            Canvas(
                Modifier
                    .width(contentW)
                    .height(PAD_KEYS_H)
                    .background(color.copy(alpha = 0.07f))
                    .pointerInput(frameWPx, duration) {
                        // долгое нажатие - перенос (ниже); тап по ключу - выделение, мимо - перемотка
                        detectTapGestures(onLongPress = { }) { pt ->
                            val hit = com.vibetoon.domain.anim.PadTimeline.hit(rowNow.value.frames, pt.x, frameWPx, 14.dp.toPx())
                            if (hit != null) { vm.padTapKey(rowNow.value, hit); vm.scrubTo(hit) }
                            else { vm.padClearKeySel(); vm.scrubTo((pt.x / frameWPx).roundToInt().coerceIn(0, duration - 1)) }
                        }
                    }
                    .pointerInput(frameWPx, duration) {
                        var acc = 0f; var dx = 0; var on = false; var lo = 0; var hi = 0
                        detectDragGesturesAfterLongPress(
                            onDragStart = { o ->
                                val hit = com.vibetoon.domain.anim.PadTimeline.hit(rowNow.value.frames, o.x, frameWPx, 14.dp.toPx())
                                on = hit != null; acc = 0f; dx = 0
                                if (hit != null) {
                                    val refs = com.vibetoon.domain.anim.PadTlRows.refs(rowNow.value, padsNow.value, hit)
                                    val group = if (selNow.value.containsAll(refs)) selNow.value else refs
                                    if (group !== selNow.value) vm.padSelectKeys(group)
                                    on = group.isNotEmpty()
                                    if (on) { lo = group.minOf { it.frame }; hi = group.maxOf { it.frame } }
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            },
                            onDragEnd = { onDragDx(0); if (on && dx != 0) vm.padMoveSelectedKeys(dx); on = false; dx = 0 },
                            onDragCancel = { onDragDx(0); on = false; dx = 0 }
                        ) { ch, amt ->
                            if (!on) return@detectDragGesturesAfterLongPress
                            ch.consume()
                            acc += amt.x
                            dx = (acc / frameWPx).roundToInt().coerceIn(-lo, (duration - 1 - hi).coerceAtLeast(-lo))
                            onDragDx(dx)
                        }
                    }
            ) {
                val cy = size.height / 2f
                drawLine(lineColor.copy(alpha = 0.6f), Offset(0f, cy), Offset(size.width, cy))
                drawPlayhead(frame * frameWPx, playheadColor)
                val x0 = hScroll.value - 20.dp.toPx(); val x1 = hScroll.value + viewportPx + 20.dp.toPx()
                val r = 4.5.dp.toPx(); val ring = 1.8.dp.toPx()
                val stroke = androidx.compose.ui.graphics.drawscope.Stroke(ring)
                val selOut = androidx.compose.ui.graphics.drawscope.Stroke(ring * 2.6f)
                val selIn = androidx.compose.ui.graphics.drawscope.Stroke(ring * 1.5f)
                val frames = row.frames
                for (i in frames.indices) {
                    val f = frames[i]
                    val picked = com.vibetoon.domain.anim.PadTlRows.selectedAt(row, sel, f)
                    val x = (f + if (picked) dragDx else 0) * frameWPx
                    if (x < x0 || x > x1) continue
                    val c = Offset(x, cy)
                    val mine = if (row.kind == com.vibetoon.domain.anim.PadTlRow.FOLDER) activeFolder == row.folder && f in activeFrames else row.pad == activeId
                    drawPadKey(c, r, ring, colors.getOrElse(i) { one }, mine, picked, stroke, selOut, selIn)
                }
            }
        }
    }
}

/** 0.8.16: пресеты переходов в меню ▾ (вместо ряда кнопок): ключи 2D и ключи времени символа. */
private val PAD_EASES = listOf(
    com.vibetoon.domain.anim.PadEase.SMOOTH to "Плавно", com.vibetoon.domain.anim.PadEase.LINEAR to "Линейно", com.vibetoon.domain.anim.PadEase.HOLD to "Hold",
    com.vibetoon.domain.anim.PadEase.EASE_IN to "Плавное начало", com.vibetoon.domain.anim.PadEase.EASE_OUT to "Плавный конец",
    com.vibetoon.domain.anim.PadEase.EASE_IN_OUT to "Плавно в начале и в конце")
private val TIME_EASES = listOf(
    com.vibetoon.domain.project.TimeEase.HOLD to "Hold", com.vibetoon.domain.project.TimeEase.SMOOTH to "Плавно", com.vibetoon.domain.project.TimeEase.LINEAR to "Линейно",
    com.vibetoon.domain.project.TimeEase.EASE_IN to "Плавное начало", com.vibetoon.domain.project.TimeEase.EASE_OUT to "Плавный конец")

/** 0.8.16: маленькая кнопка ▾ с пресетами перехода - одна вместо ряда кнопок. */
@Composable
private fun EaseMenu(enabled: Boolean, current: Int, options: List<Pair<Int, String>>, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, enabled = enabled, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.ArrowDropDown, L("Пресеты перехода")) }
        DropdownMenu(open, { open = false }) {
            for ((e, t) in options) DropdownMenuItem(text = { Text((if (e == current) "✓ " else "") + L(t), fontSize = 13.sp) }, onClick = { open = false; onPick(e) })
        }
    }
}

/** 0.8.16: яркая обводка выделенного ключа 2D (янтарная с тёмным контуром - видна на светлой и тёмной теме). */
private val PAD_SEL_COLOR = Color(0xFFFFC400)

/**
 * 0.8.16: метка ключа 2D: залитый круг - активный контроллер, кольцо с точкой - остальные; несколько контроллеров на
 * кадре (общая полоса «2D», папка) - круг делится на доли их цветов. Выделенный ключ - толстое янтарное кольцо с тёмным
 * контуром. Без выделений памяти: штрихи создаются один раз на отрисовку полосы.
 */
private fun DrawScope.drawPadKey(c: Offset, r: Float, ring: Float, colors: IntArray, mine: Boolean, picked: Boolean,
                                 stroke: androidx.compose.ui.graphics.drawscope.Stroke, selOut: androidx.compose.ui.graphics.drawscope.Stroke,
                                 selIn: androidx.compose.ui.graphics.drawscope.Stroke) {
    drawCircle(Color.White, r + ring * 0.75f, c)
    val n = colors.size
    if (n <= 1) {
        val color = Color(if (n == 1) colors[0] else 0xFF00897B.toInt())
        if (mine) drawCircle(color, r, c)
        else { drawCircle(color, r - ring / 2f, c, style = stroke); drawCircle(color, ring * 0.7f, c) }
    } else {
        val sweep = 360f / n
        val ri = if (mine) r else r - ring / 2f
        val tl = Offset(c.x - ri, c.y - ri); val sz = androidx.compose.ui.geometry.Size(ri * 2f, ri * 2f)
        for (k in 0 until n) {
            if (mine) drawArc(Color(colors[k]), -90f + k * sweep, sweep, true, tl, sz)
            else drawArc(Color(colors[k]), -90f + k * sweep, sweep, false, tl, sz, style = stroke)
        }
        if (!mine) drawCircle(Color(colors[0]), ring * 0.7f, c)
    }
    if (picked) {
        val rs = r + ring * 2.4f
        drawCircle(Color.Black.copy(alpha = 0.6f), rs, c, style = selOut)
        drawCircle(PAD_SEL_COLOR, rs, c, style = selIn)
    }
}

private fun DrawScope.drawDiamond(cx: Float, cy: Float, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(cx, cy - r); lineTo(cx + r, cy); lineTo(cx, cy + r); lineTo(cx - r, cy); close()
    }
    drawPath(p, color)
}

/**
 * Жесты по полоске клипа в строке таймлайна. Край (зона HANDLE_GRAB_W) меняет начало или конец клипа.
 * Если слой выбран, перетаскивание за середину полоски сдвигает клип целиком; у невыбранного слоя
 * жест остаётся прокруткой таймлайна, а тап - выбором слоя.
 */
/**
 * Спринт 66 / 0.3.6: жесты полоски рисунков выбранного покадрового слоя ([FrameRipple.cellHit]).
 *  - Тело рисунка (любое место, не только квадрат начала): сдвиг больше touchSlop - перенос по кадрам ([preview] рисует
 *    призрак), отпускание - [MainViewModel.moveFrameCell] (на начало другого рисунка - меняются местами).
 *  - Ручки красной рамки рисунка под плейхедом (узкие полоски у краёв): сдвиг - длина / начало ([resizePreview]).
 *  - Долгое нажатие на рисунок (и на ручку): дальше палец переносит рисунок; отпустили на месте - выделить / снять
 *    выделение для буфера ([MainViewModel.toggleCellPick]). [onLong] - отклик и «долгое нажатие строки молчит».
 *  Было (0.3.5): ручки накрывали квадрат начала выделенного рисунка, а перенос брался только за этот квадрат -
 *  рисунок под плейхедом не переносился вовсе. Второй палец отменяет жест.
 */
private fun Modifier.cellDragGestures(id: Int, frameWPx: Float, clip: State<Clip>, selected: State<Boolean>,
                                      spans: State<List<IntArray>>, frameNow: State<Int>, vm: MainViewModel,
                                      resizePreview: (IntArray?) -> Unit, onLong: () -> Unit = {}, preview: (IntArray?) -> Unit): Modifier =
    pointerInput(id, frameWPx) {
        val reach = maxOf(frameWPx / 2f, 10.dp.toPx())
        val handleReach = maxOf(minOf(frameWPx * 0.45f, 18.dp.toPx()), 9.dp.toPx())
        val clipGrab = HANDLE_GRAB_W.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!selected.value) return@awaitEachGesture
            val y = down.position.y / size.height
            if (y < 0.08f || y > 0.92f) return@awaitEachGesture
            val all = spans.value
            val c0 = clip.value
            // 0.8.7: рамка рисунка под плейхедом - такой, как её видно (рисунок за краем плашки обрезан): ручка на экране и
            // зона касания совпадают (раньше касание ждали на полном конце экспозиции - ручка «не реагировала»)
            val sel = com.vibetoon.domain.project.FrameStretch.visibleSel(com.vibetoon.domain.perf.FrameThumbPolicy.spanAt(all, frameNow.value)
                ?.let { s0 -> all.firstOrNull { it[0] == s0 } }, c0.start, c0.end)
            val hit = com.vibetoon.domain.project.FrameRipple.cellHit(all, sel, down.position.x, frameWPx, handleReach, reach,
                c0.start * frameWPx, c0.end * frameWPx, clipGrab) ?: return@awaitEachGesture
            if (hit.mode == 3 && (y < 0.15f || y > 0.85f)) return@awaitEachGesture
            if (hit.mode != 3) down.consume()   // ручка: плашка и строка касание не получают
            // 1) решение: сдвиг больше touchSlop (ручка - длина, тело - перенос) или долгое нажатие (перенос / выделение)
            val slop = viewConfiguration.touchSlop
            var released = false
            var cancelled = false
            val decided = withTimeoutOrNull(maxOf(200L, (viewConfiguration.longPressTimeoutMillis * 0.8f).toLong())) {
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val c = ev.changes.firstOrNull { it.id == down.id }
                    if (c == null || ev.changes.any { it.id != down.id && it.pressed }) { cancelled = true; return@withTimeoutOrNull true }
                    if (!c.pressed) { released = true; return@withTimeoutOrNull true }
                    // 0.8.3: жест ушёл по вертикали (прокрутка строк) - ни длина, ни перенос рисунка (ClipEdgeGate.verticalFirst)
                    if (ClipEdgeGate.verticalFirst(c.position.x - down.position.x, c.position.y - down.position.y, slop)) { cancelled = true; return@withTimeoutOrNull true }
                    if (hit.mode != 3) c.consume()
                    if (abs(c.position.x - down.position.x) > slop) {
                        if (hit.mode == 3 && !hit.instant) { cancelled = true; return@withTimeoutOrNull true }   // быстрый свайп по телу - плашке (перенос всей плашки) и прокрутке, как раньше
                        c.consume(); return@withTimeoutOrNull true
                    }
                }
                @Suppress("UNREACHABLE_CODE")
                true
            }
            if (cancelled || released) return@awaitEachGesture   // касание без сдвига - выбор кадра строкой, как раньше
            val longPress = decided == null
            val mode = if (longPress) 3 else hit.mode
            val from = hit.start
            if (longPress) { onLong(); preview(intArrayOf(id, from, from)) }
            if (mode == 1 || mode == 2) {
                val s0 = sel?.get(0) ?: return@awaitEachGesture
                val e0 = sel[1]
                val prevEnd = all.filter { it[0] < s0 }.maxOfOrNull { it[1] } ?: 0
                val limit = com.vibetoon.domain.project.FrameStretch.dragLimit(e0 - s0)   // 0.8.7: длинный рисунок не «прыгает» к 48
                var value = if (mode == 2) e0 - s0 else s0
                var moved = false
                var shown = Int.MIN_VALUE   // 0.4.1: призрак и будущая длина проекта - только при смене кадра, не на каждое событие
                try {
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val c = ev.changes.firstOrNull { it.id == down.id }
                        if (c == null || ev.changes.any { it.id != down.id && it.pressed }) { cancelled = true; break }
                        val frames = ((c.position.x - down.position.x) / frameWPx).roundToInt()
                        if (frames != 0) moved = true
                        value = if (mode == 2) com.vibetoon.domain.project.FrameRipple.draggedLength(e0 - s0, frames, limit)
                                else (s0 + frames).coerceIn(maxOf(prevEnd, e0 - limit, 0), e0 - 1)
                        if (value != shown) {
                            shown = value
                            resizePreview(if (mode == 2) intArrayOf(id, s0, s0, s0 + value, mode, value) else intArrayOf(id, s0, value, e0, mode, value))
                        }
                        if (!c.pressed) break
                        c.consume()
                    }
                } finally { resizePreview(null) }
                if (!cancelled && moved) vm.resizeFrameCell(id, s0, mode, value)
                return@awaitEachGesture
            }
            var to = from
            var moved = false
            try {
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val c = ev.changes.firstOrNull { it.id == down.id }
                    if (c == null || ev.changes.any { it.id != down.id && it.pressed }) { cancelled = true; break }
                    if (!c.pressed) { c.consume(); break }
                    c.consume()
                    val dx = c.position.x - down.position.x
                    if (abs(dx) > slop) moved = true
                    to = (from + (dx / frameWPx).roundToInt()).coerceAtLeast(0)
                    preview(intArrayOf(id, from, to))
                }
            } finally { preview(null) }
            if (cancelled) return@awaitEachGesture
            if (to != from) vm.moveFrameCell(id, from, to)
            else if (longPress && !moved) vm.toggleCellPick(id, from)   // долгое нажатие на месте - выделить для буфера
        }
    }

/**
 * 0.8.3: решение по касанию плашки ([com.vibetoon.domain.input.ClipEdgeGate.decide]) и X пальца в момент решения.
 * Сдвиг, после которого решено «тянуть», забирается (прокрутка его не получает); до решения движения не трогаются.
 */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.awaitClipGate(
    down: androidx.compose.ui.input.pointer.PointerInputChange, slop: Float, guard: Boolean
): Pair<ClipEdgeGate.Decision, Float> {
    while (true) {
        val ev = awaitPointerEvent(PointerEventPass.Initial)
        val c = ev.changes.firstOrNull { it.id == down.id } ?: return ClipEdgeGate.Decision.RELEASED to down.position.x
        // рисунок или второй палец (щипок) забрали касание - плашку не трогаем
        if (c.isConsumed || ev.changes.any { it.id != down.id && it.pressed }) return ClipEdgeGate.Decision.SCROLL to c.position.x
        val d = ClipEdgeGate.decide(c.position.x - down.position.x, c.position.y - down.position.y, c.uptimeMillis - down.uptimeMillis, slop, guard, c.pressed)
        if (d != ClipEdgeGate.Decision.WAIT) {
            if (d == ClipEdgeGate.Decision.DRAG) c.consume()
            return d to c.position.x
        }
    }
}

/**
 * Края и перенос плашки слоя. 0.4.3: палец у края окна таймлайна - таймлайн сам прокручивается ([edgeScroll] в [scope]),
 * плашка едет вместе с ним; с «Авто-длиной» плашка уходит за конец проекта и проект растёт вживую (одна запись Undo).
 * Позиция пальца считается от абсолютной координаты в содержимом, а не суммой приращений: прокрутка не даёт рывков.
 */
private fun Modifier.clipGestures(id: Int, frameWPx: Float, clip: State<Clip>, selected: State<Boolean>, vm: MainViewModel,
                                  movable: Boolean = true, cellOwns: State<List<IntArray>>? = null,
                                  scope: CoroutineScope? = null, hScroll: ScrollState? = null, viewportPx: () -> Int = { 0 },
                                  guard: State<Boolean>? = null, onArm: () -> Unit = {}): Modifier =
    pointerInput(id, frameWPx, movable) {
        val grab = HANDLE_GRAB_W.toPx()
        val edge = 48.dp.toPx()
        val maxStep = 18.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.isConsumed) return@awaitEachGesture   // 0.3.3: касание взяла ручка рамки рисунка
            val c0 = clip.value
            val sx = c0.start * frameWPx
            val ex = c0.end * frameWPx
            // спринт 66: касание досталось рисунку (cellDragGestures, то же правило hitCell) - плашку не трогаем,
            // иначе край/перенос плашки и перенос рисунка шли бы одним пальцем одновременно
            if (cellOwns != null && selected.value && down.position.y / size.height in 0.15f..0.85f &&
                com.vibetoon.domain.project.FrameRipple.cellHit(cellOwns.value, null, down.position.x, frameWPx, 0f,
                    maxOf(frameWPx / 2f, 10.dp.toPx()), sx, ex, grab)?.instant == true) return@awaitEachGesture
            val dl = abs(down.position.x - sx)
            val dr = abs(down.position.x - ex)
            val mode = when {
                dl <= grab && dl <= dr -> 1                                              // левый край
                dr <= grab -> 2                                                          // правый край
                // 0.8.7: плашка группы считается по вложенным слоям - за середину не переносится (края - обрезка группы)
                movable && selected.value && down.position.x in sx..ex -> 3              // середина выбранного клипа
                else -> 0
            }
            if (mode == 0) return@awaitEachGesture
            if (mode != 3) down.consume()
            // 0.8.3: край и перенос - только осознанно ([com.vibetoon.domain.input.ClipEdgeGate]): сдвиг дальше порога касания
            // и в основном по горизонтали (вертикаль - прокрутка строк), а с защитой - после удержания пальца на месте.
            // Пока решения нет, движения не забираются - прокрутка таймлайна получает их как обычно.
            val guardOn = guard?.value == true
            val slop = viewConfiguration.touchSlop
            // защита: удержали на месте HOLD_MS (таймер или событие без сдвига) - правка; сдвинули раньше - прокрутка
            val (decision, startX) = if (ClipEdgeGate.waitsForHold(guardOn))
                withTimeoutOrNull(ClipEdgeGate.HOLD_MS) { awaitClipGate(down, slop, true) } ?: (ClipEdgeGate.Decision.DRAG to down.position.x)
            else awaitClipGate(down, slop, false)
            if (decision != ClipEdgeGate.Decision.DRAG) return@awaitEachGesture
            if (guardOn) onArm()   // отклик: плашка «взята», дальше палец меняет её
            val anchor = if (mode == 2) ex else sx
            var fingerX = startX
            var lastF = Int.MIN_VALUE
            val th = (10.dp.toPx() / frameWPx).roundToInt().coerceAtLeast(1)
            fun apply() {
                val f = ((anchor + fingerX - down.position.x) / frameWPx).roundToInt()
                if (f == lastF) return   // тот же кадр - без пересчёта и пересборки сцены
                lastF = f
                // спринт 51: магнит - края плашки прилипают к флажкам, плейхеду и краям соседних плашек
                val len = clip.value.length
                when (mode) {
                    // 0.8.4: при нескольких выделенных слоях край тянет края всех выделенных плашек (dragClipEdge)
                    1 -> vm.dragClipEdge(id, vm.snapClipDrag(id, 1, f, clip.value.end, th), clip.value.end)
                    2 -> vm.dragClipEdge(id, clip.value.start, vm.snapClipDrag(id, 2, clip.value.start, f, th))
                    else -> vm.moveClipTo(id, vm.snapClipDrag(id, 3, f, f + len, th))
                }
            }
            var job: Job? = null
            try {
                // первый шаг - сразу из точки решения (край идёт за пальцем от касания, порог кадры не «съедает»)
                if (fingerX != down.position.x) {
                    if (scope != null && hScroll != null)
                        job = scope.edgeScroll(hScroll, viewportPx, edge, maxStep, { fingerX }) { used -> fingerX += used; apply() }
                    apply()
                }
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed || c.isConsumed) break
                    fingerX = c.position.x
                    c.consume()
                    if (job == null && scope != null && hScroll != null)
                        job = scope.edgeScroll(hScroll, viewportPx, edge, maxStep, { fingerX }) { used -> fingerX += used; apply() }
                    apply()
                }
            } finally { job?.cancel() }
        }
    }

/**
 * Спринт 52: иконка «− / +» с удержанием: касание - один шаг; удержание дольше [StepGestures.FIRST_DELAY_MS] -
 * автоповтор с ускорением (пауза короче, шаг 1 → 2 → 4). [onStep] получает размер шага.
 */
@Composable
private fun RepeatIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, enabled: Boolean, onStep: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    val step by rememberUpdatedState(onStep)
    var pressed by remember { mutableStateOf(false) }
    Box(
        Modifier.size(36.dp).coachTarget(desc).clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (pressed) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false).consume()
                    pressed = true
                    step(1)
                    val repeat = scope.launch {
                        delay(com.vibetoon.domain.anim.StepGestures.FIRST_DELAY_MS)
                        var n = 0
                        while (true) {
                            step(com.vibetoon.domain.anim.StepGestures.stepAfter(n))
                            delay(com.vibetoon.domain.anim.StepGestures.delayAfter(n))
                            n++
                        }
                    }
                    try {
                        // отпускание или уход пальца (прокрутка строки) останавливает повтор
                        do {
                            val e = awaitPointerEvent()
                            e.changes.forEach { if (it.pressed) it.consume() }
                        } while (e.changes.any { it.pressed })
                    } finally {
                        repeat.cancel(); pressed = false
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, com.vibetoon.ui.i18n.L(desc), modifier = Modifier.size(20.dp),
            tint = LocalContentColor.current.copy(alpha = if (enabled) 1f else 0.38f))
    }
}

/**
 * 0.8.18: «Своя длина цикла»: длина зацикленного куска в кадрах или секундах; показаны длина одного цикла, число
 * повторов и итог (до целых циклов - последний цикл не обрывается). Одна запись Undo, как у «Повторить N раз».
 */
@Composable
private fun FrameCycleDialog(vm: MainViewModel, onClose: () -> Unit) {
    val info = remember { vm.frameCycleInfo() }
    if (info == null) {
        AlertDialog(onDismissRequest = onClose, title = { Text("Своя длина цикла") },
            text = { Text("Выделите рисунки цикла на покадровом слое или поставьте плейхед на рисунок") },
            confirmButton = { TextButton(onClick = onClose) { Text("Готово") } })
        return
    }
    val span = info[0]; val fps = info[3]
    val fc = com.vibetoon.domain.project.FrameCycle
    var seconds by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf((span * 2).toString()) }
    val frames = fc.parseLength(text, seconds, fps, span * (fc.MAX_REPEATS + 1))
    val repeats = frames?.let { fc.repeatsForLength(span, it) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Своя длина цикла") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Один цикл: $span кадров (${fc.secondsText(span, fps)} с)", fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = !seconds, onClick = {
                        if (seconds) { seconds = false; text = (fc.parseLength(text, true, fps) ?: span * 2).toString() }
                    }, label = { Text("Кадры") })
                    FilterChip(selected = seconds, onClick = {
                        if (!seconds) { seconds = true; text = fc.secondsText(fc.parseLength(text, false, fps) ?: span * 2, fps) }
                    }, label = { Text("Секунды") })
                }
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(8) }, singleLine = true,
                    label = { Text(if (seconds) "Длина цикла, секунд" else "Длина цикла, кадров") },
                    keyboardOptions = KeyboardOptions(keyboardType = if (seconds) KeyboardType.Decimal else KeyboardType.Number)
                )
                if (repeats != null) {
                    val total = fc.totalLength(span, repeats)
                    Text("Повторов: $repeats · итого $total кадров (${fc.secondsText(total, fps)} с)", fontSize = 13.sp)
                    if (total != frames) Text("Длина округляется до целых циклов: стык конца и начала совпадает", fontSize = 12.sp,
                        color = LocalContentColor.current.copy(alpha = 0.7f))
                } else Text("Введите длину больше нуля (не больше ${fc.MAX_REPEATS + 1} циклов)", fontSize = 12.sp, color = Color(0xFFE57373))
            }
        },
        confirmButton = { TextButton(onClick = { frames?.let { vm.makeFrameCycleLength(it) }; onClose() }, enabled = repeats != null) { Text("Зациклить") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Отмена") } }
    )
}

/** 0.8.6: пункты «Зациклить» (число повторов - подпись меню). */
private val CYCLE_REPEATS = listOf(1 to "Повторить 1 раз", 2 to "Повторить 2 раза", 3 to "Повторить 3 раза")

/** Спринт 51: команды меню «Плашка» (перенос и обрезка к плейхеду и ближайшему флажку). */
private val CLIP_OPS = listOf(
    com.vibetoon.domain.anim.ClipTiming.Op.START_TO_PLAYHEAD to "Начало к плейхеду",
    com.vibetoon.domain.anim.ClipTiming.Op.END_TO_PLAYHEAD to "Конец к плейхеду",
    com.vibetoon.domain.anim.ClipTiming.Op.TRIM_START_TO_PLAYHEAD to "Обрезать слева до плейхеда",
    com.vibetoon.domain.anim.ClipTiming.Op.TRIM_END_TO_PLAYHEAD to "Обрезать справа до плейхеда",
    com.vibetoon.domain.anim.ClipTiming.Op.START_TO_MARKER to "Начало к флажку",
    com.vibetoon.domain.anim.ClipTiming.Op.END_TO_MARKER to "Конец к флажку",
    com.vibetoon.domain.anim.ClipTiming.Op.TRIM_START_TO_MARKER to "Обрезать слева до флажка",
    com.vibetoon.domain.anim.ClipTiming.Op.TRIM_END_TO_MARKER to "Обрезать справа до флажка",
    com.vibetoon.domain.anim.ClipTiming.Op.FIT_MARKERS to "Вписать между флажками"
)

/** Компактная иконка-кнопка панелей таймлайна; [active] подсвечивает включённый режим. */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
private fun TlIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, enabled: Boolean = true, active: Boolean = false,
    onLong: (() -> Unit)? = null, onClick: () -> Unit
) {
    // 0.8.4: короткая подсказка с названием кнопки (на языке приложения) по долгому нажатию - у кнопок без своего
    // долгого нажатия (у «Лесенки», флажка и др. долгое нажатие по-прежнему открывает их настройку)
    val tip = rememberTooltipState()
    val tipScope = rememberCoroutineScope()
    val label = com.vibetoon.ui.i18n.L(desc)
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { androidx.compose.material3.Text(label) } },
        state = tip,
        enableUserInput = false
    ) {
        Box(
            Modifier.size(36.dp).coachTarget(desc).clip(androidx.compose.foundation.shape.CircleShape)
                .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLong ?: { tipScope.launch { tip.show() }; Unit }),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon, com.vibetoon.ui.i18n.L(desc), modifier = Modifier.size(20.dp),
                tint = (if (active) MaterialTheme.colorScheme.primary else LocalContentColor.current).copy(alpha = if (enabled) 1f else 0.38f)
            )
        }
    }
}

/** 0.8.4: тонкий разделитель групп кнопок панели таймлайна (клип, флажки, ключи, проект) - как в Alight Motion. */
@Composable
private fun TlDivider() {
    Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(22.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)))
}

/**
 * 0.3.1: кнопка «Без звука» рядом с дорожкой: значок динамика (перечёркнут - звук выключен), подпись для экранного
 * диктора и подсказка по долгому нажатию - на языке приложения.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun MuteButton(muted: Boolean, onToggle: () -> Unit) {
    val label = L(com.vibetoon.domain.project.AudioMute.actionLabel(muted))
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { androidx.compose.material3.Text(label) } },
        state = rememberTooltipState()
    ) {
        Box(
            Modifier.size(ROW_H).clip(androidx.compose.foundation.shape.CircleShape)
                .combinedClickable(onClickLabel = label, onClick = onToggle),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                L(com.vibetoon.domain.project.AudioMute.actionLabel(muted)),
                Modifier.size(16.dp),
                tint = if (muted) SELECTED_CELL_COLOR else LocalContentColor.current.copy(alpha = 0.75f)
            )
        }
    }
}

/**
 * 0.8.4: меню флажка линейки - подпись (например «припев», «поза 2»), переход, перенос на плейхед и удаление.
 * Каждая правка - одна запись Undo/Redo, подписи сохраняются в .tsproj.
 */
@Composable
private fun FlagDialog(vm: MainViewModel, frame: Int, name: String, onClose: () -> Unit) {
    var text by remember(frame) { mutableStateOf(name) }
    val fps = vm.animation.collectAsStateWithLifecycle().value.settings.fps
    val now by vm.frame.collectAsStateWithLifecycle()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Флажок") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                androidx.compose.material3.Text("${com.vibetoon.ui.i18n.L("Кадр")} ${frame + 1} · ${TimeFormat.format(frame, fps)}", fontSize = 12.sp)
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(com.vibetoon.domain.anim.TimelineFlags.MAX_NAME) },
                    label = { Text("Подпись флажка") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { vm.goToFlag(frame); onClose() }) { Text("Перейти") }
                    OutlinedButton(onClick = { vm.moveFlag(frame, now); onClose() }, enabled = now != frame) { Text("На плейхед") }
                }
                TextButton(onClick = { vm.deleteFlag(frame); onClose() }) { Text("Удалить флажок", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = { vm.renameFlag(frame, text); onClose() }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Отмена") } }
    )
}

/** 0.8.4: список флажков проекта (долгое нажатие на кнопку флажка): тап - меню флажка. */
@Composable
private fun FlagListDialog(vm: MainViewModel, flags: List<Int>, names: Map<Int, String>, onClose: () -> Unit, onPick: (Int) -> Unit) {
    val fps = vm.animation.collectAsStateWithLifecycle().value.settings.fps
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Флажки") },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (flags.isEmpty()) Text("Флажков нет: поставьте флажок кнопкой с флажком на плейхеде")
                for (f in flags) TextButton(onClick = { onPick(f) }, modifier = Modifier.fillMaxWidth()) {
                    androidx.compose.material3.Text("${TimeFormat.format(f, fps)}  ${names[f] ?: com.vibetoon.domain.anim.TimelineFlags.title(flags, emptyMap(), f).let { t -> com.vibetoon.ui.i18n.L("Флажок") + t.removePrefix("Флажок") }}",
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Закрыть") } }
    )
}

/**
 * 0.8.4: переименование слоя или группы с таймлайна (двойной тап по имени). Та же проверка имени, что в панели слоёв
 * ([com.vibetoon.domain.ui.CleanLayersSpec]); имя хранится в свойствах слоя по его id - Undo/Redo и .tsproj.
 */
@Composable
private fun TimelineRenameDialog(vm: MainViewModel, id: Int, onClose: () -> Unit) {
    val current = vm.layerNameOrNull(id)
    var nm by remember(id) {
        val (text, sel) = com.vibetoon.domain.ui.CleanLayersSpec.renameStart(current)
        mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(text, androidx.compose.ui.text.TextRange(sel.first, sel.last + 1)))
    }
    val focus = remember(id) { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(id) { androidx.compose.runtime.withFrameNanos { }; runCatching { focus.requestFocus() } }
    val ok = com.vibetoon.domain.ui.CleanLayersSpec.renamed(nm.text, current) != null
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Имя слоя") },
        text = {
            OutlinedTextField(
                value = nm,
                onValueChange = { nm = if (it.text.length <= com.vibetoon.domain.ui.CleanLayersSpec.MAX_NAME) it else it.copy(text = it.text.take(com.vibetoon.domain.ui.CleanLayersSpec.MAX_NAME)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { if (ok) vm.renameLayer(id, nm.text); onClose() })
            )
        },
        confirmButton = { TextButton(onClick = { vm.renameLayer(id, nm.text); onClose() }, enabled = ok) { Text("Готово") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Отмена") } }
    )
}

/**
 * 0.8.7: «Длительность кадров» выбранного покадрового слоя: у каждого рисунка своя длина с «−/+» (удержание -
 * автоповтор), касание строки - плейхед на рисунок; «Всем кадрам» - одна длина для всех. Следующие рисунки сдвигаются
 * на разницу, содержимое и остальные длины сохраняются ([com.vibetoon.domain.project.FrameStretch.setLengths]);
 * Undo/Redo, в .tsproj - «hold» рисунка.
 */
@Composable
private fun FrameDurationsDialog(vm: MainViewModel, layerId: Int, onClose: () -> Unit) {
    val spans by vm.cellSpans.collectAsStateWithLifecycle()
    val frame by vm.frame.collectAsStateWithLifecycle()
    val rows = remember(spans[layerId]) { vm.frameDurationRows(layerId) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Длительность кадров") },
        text = {
            // финальный аудит 0.8.7: ленивый список - на длинной покадровой (сотни и тысячи рисунков) строятся только
            // видимые строки, а смена кадра на Play/протяжке перерисовывает только их
            androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                item { Text("Следующие кадры сдвигаются, рисунки и остальные длины сохраняются", fontSize = 12.sp) }
                item { Text("Всем кадрам:", fontSize = 12.sp) }
                item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (n in listOf(1, 2, 3, 4, 6, 8, 12)) OutlinedButton(onClick = { vm.setFrameCellLength(layerId, null, n) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp), modifier = Modifier.height(30.dp)) {
                        androidx.compose.material3.Text("$n", fontSize = 12.sp)
                    }
                }
                }
                item { HorizontalDivider() }
                if (rows.isEmpty()) item { Text("У слоя нет своих рисунков") }
                items(rows.size) { i ->
                    val r = rows[i]
                    val start = r[0]
                    val len = r[1]
                    val here = frame >= start && frame < start + len
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                            .background(if (here) SELECTED_CELL_COLOR.copy(alpha = 0.12f) else Color.Transparent)
                            .clickable { vm.scrubTo(start) }
                    ) {
                        Text("Кадр ${i + 1} · с ${start + 1}", fontSize = 13.sp, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f).padding(start = 4.dp))
                        RepeatIcon(Icons.Default.Remove, "Короче на кадр (удерживайте)", enabled = len > 1) { step ->
                            vm.frameDurationRows(layerId).firstOrNull { it[0] == start }?.let { cur -> vm.setFrameCellLength(layerId, start, (cur[1] - step).coerceAtLeast(1)) }
                        }
                        androidx.compose.material3.Text("$len", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(36.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        RepeatIcon(Icons.Default.Add, "Длиннее на кадр (удерживайте)", enabled = len < com.vibetoon.domain.project.FrameStretch.DRAG_MAX) { step ->
                            vm.frameDurationRows(layerId).firstOrNull { it[0] == start }?.let { cur -> vm.setFrameCellLength(layerId, start, cur[1] + step) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Готово") } }
    )
}
