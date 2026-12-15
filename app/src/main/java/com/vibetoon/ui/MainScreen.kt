package com.vibetoon.ui

import androidx.compose.material.icons.filled.Colorize
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.vibetoon.ui.motion.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import com.vibetoon.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.motionEventSpy
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.drawText
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.vibetoon.domain.project.MediaKind
import com.vibetoon.render.RenderHost
import com.vibetoon.render.VtGLSurfaceView
import com.vibetoon.ui.inspector.InspectorPanel
import com.vibetoon.ui.timeline.TimelinePanel
import kotlin.math.abs

/** Пальцы ближе этого расстояния по оси не дают надёжного отношения: масштаб по оси не меняем. */
private const val MIN_SPREAD_PX = 60f

/** Ширина, начиная с которой интерфейс переключается на планшетную раскладку. */
private val TABLET_BREAKPOINT = 840.dp
private val INSPECTOR_SIDE_WIDTH = 340.dp

/**
 * Отношения расстояний между двумя пальцами по осям экрана (горизонталь -> ScaleX,
 * вертикаль -> ScaleY) за один шаг жеста.
 */
private fun axisRatios(a: PointerInputChange, b: PointerInputChange): Pair<Float, Float> {
    fun ratio(prev: Float, cur: Float) = if (prev > MIN_SPREAD_PX) (cur / prev).coerceIn(0.5f, 2f) else 1f
    return ratio(abs(a.previousPosition.x - b.previousPosition.x), abs(a.position.x - b.position.x)) to
        ratio(abs(a.previousPosition.y - b.previousPosition.y), abs(a.position.y - b.position.y))
}

@Composable
fun MainScreen(vm: MainViewModel, projectId: String, pendingPsd: android.net.Uri? = null, onBack: () -> Unit) {
    // Открываем проект при входе на экран; системная кнопка "назад" возвращает к списку проектов
    // (пакет 13: PSD, выбранный в «Импорте» на экране проектов, загружается сразу после открытия нового проекта)
    LaunchedEffect(projectId) { vm.openProject(projectId, pendingPsd) }
    // системная «Назад» требует двойного нажатия, чтобы случайно не выйти из редактора (стрелка в шапке выходит сразу)
    var backAt by remember { mutableLongStateOf(0L) }
    val selectionExtractInProgress by vm.selectionExtractBusy.collectAsStateWithLifecycle()
    BackHandler {
        if (selectionExtractInProgress) return@BackHandler
        val now = System.currentTimeMillis()
        if (now - backAt < 2500) onBack() else { backAt = now; vm.showMessage("Нажмите «Назад» ещё раз, чтобы выйти в список проектов") }
    }
    // Автосохранение при сворачивании приложения
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> vm.onAppPaused()
                Lifecycle.Event.ON_RESUME -> vm.onAppResumed()
                Lifecycle.Event.ON_STOP -> vm.flushSave()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Системный диалог выбора файла: PSD из памяти телефона
    val openPsd = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.loadUserPsd(uri)
    }
    var showTextDialog by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    // Меню "+": картинка, видео, аудио - тот же системный диалог, разные типы файлов
    val importSettings = com.vibetoon.ui.theme.LocalAppSettings.current
    // спринт 66: можно выбрать несколько PNG/JPEG сразу (один файл - как раньше)
    val openImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        // «Import Images as Symbols» (пакет 10): картинка сразу становится символом
        if (uris.isNotEmpty()) vm.importImages(uris, importSettings?.importImagesAsSymbols == true)
    }
    val openImageAsSymbol = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importMediaAsSymbol(uri)
    }
    // пакет 11: секвенция картинок - покадровый слой или символ
    var sequenceAsSymbol by remember { mutableStateOf(false) }
    val openSequence = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.importImageSequence(uris, sequenceAsSymbol)
    }
    val openVideo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importMedia(MediaKind.VIDEO, uri)
    }
    val openPsdInsert = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.insertPsdFromUri(uri)   // пакет 23
    }
    val openSvgInsert = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.insertSvg(uri)   // спринт 36
    }
    val openVideoAsSymbol = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importVideoAsSymbol(uri)   // пакет 22
    }
    val openAudio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importMedia(MediaKind.AUDIO, uri)
    }
    // спринт 56: картинка для плавающего окна референса (в проект не добавляется)
    val openReference = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.loadReference(uri)
    }
    val addActions = AddActions(
        psd = { openPsd.launch(arrayOf("*/*")) },
        image = { openImage.launch(arrayOf("image/png", "image/jpeg", "image/webp", "image/*")) },
        video = { openVideo.launch(arrayOf("video/mp4", "video/*")) },
        audio = { openAudio.launch(arrayOf("audio/mpeg", "audio/wav", "audio/x-wav", "audio/*")) },
        text = { showTextDialog = true },
        imageAsSymbol = { openImageAsSymbol.launch(arrayOf("image/png", "image/jpeg", "image/webp", "image/*")) },
        sequence = { asSymbol -> sequenceAsSymbol = asSymbol; openSequence.launch(arrayOf("image/png", "image/jpeg", "image/webp", "image/*")) },
        videoAsSymbol = { openVideoAsSymbol.launch(arrayOf("video/mp4", "video/*")) },
        psdInsert = { openPsdInsert.launch(arrayOf("*/*")) },
        svgInsert = { openSvgInsert.launch(arrayOf("image/svg+xml", "text/xml", "application/xml", "*/*")) },
        reference = { openReference.launch(arrayOf("image/png", "image/jpeg", "image/webp", "image/*")) }
    )

    com.vibetoon.ui.shell.EditorShell(vm, onBack, addActions) { showExport = true }
    // спринт 63: проект не сохраняется, а пользователь выходит - причина и три пути вместо молчаливого отказа
    SaveRecoveryDialog(vm)
    // спринт 56: плавающее окно референса - над редактором, под окнами и подсказками
    ReferenceWindowOverlay(vm, onReplace = addActions.reference)
    ParamPadOverlay(vm)   // 0.8.8 (Бета): 2D-контроллер параметров - только при включённой «Бета» и открытой панели
    com.vibetoon.ui.shell.CoachOverlay()
    // спринт 36: итог вставки SVG - что не перенесено
    val svgNotes by vm.svgNotes.collectAsStateWithLifecycle()
    if (svgNotes.isNotEmpty()) AlertDialog(
        onDismissRequest = vm::dismissSvgNotes,
        title = { Text("Импорт SVG: что не перенесено") },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (note in svgNotes) Text("• " + com.vibetoon.ui.i18n.L(note), fontSize = 13.sp)
            }
        },
        confirmButton = { TextButton(vm::dismissSvgNotes) { Text("Понятно") } }
    )
    val extracting by vm.selectionExtractBusy.collectAsStateWithLifecycle()
    // 0.8.22: расширение слоя за край холста (мазок у края) - окно только если оно затянулось (BusyNotice); пока окна
    // нет, новые касания не проходят на панели и холст (идущий штрих продолжается и проигрывается в расширенный слой)
    val growing by vm.layerGrowing.collectAsStateWithLifecycle()
    var busyDialog by remember { mutableStateOf(false) }
    LaunchedEffect(extracting, growing) {
        busyDialog = false
        if (!extracting) return@LaunchedEffect
        val wait = com.vibetoon.domain.ui.BusyNotice.dialogDelayMs(growing)
        if (wait > 0L) kotlinx.coroutines.delay(wait)
        busyDialog = true
    }
    if (extracting && !busyDialog) Box(Modifier.fillMaxSize().pointerInput(Unit) {
        awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
    })
    if (extracting && busyDialog) AlertDialog(
        onDismissRequest = {},
        title = { Text(if (growing) "Расширяем слой" else "Подготовка выделения") },
        text = { Text(if (growing) "Мазок у края холста: слой получает поле за краем, пожалуйста, подождите" else "Создаём слой, пожалуйста, подождите") },
        confirmButton = {}
    )
    val curveOpen by vm.curveEditor.collectAsStateWithLifecycle()
    val curveTitle by vm.curveTitle.collectAsStateWithLifecycle()
    val curveNote by vm.curveNote.collectAsStateWithLifecycle()
    val curveClip by vm.curveClipboard.collectAsStateWithLifecycle()
    val curveSettings = com.vibetoon.ui.theme.LocalAppSettings.current
    // спринт 49: «Копировать»/«Вставить» и свои кривые («Сохранить…», «Пресеты» → «Мои кривые», удаление)
    // 0.3.8: урок «Ключи и графики» открывает окно графика на шагах про него и закрывает, если открыл сам
    val curveCoach = com.vibetoon.ui.shell.Coach.session?.steps?.getOrNull(com.vibetoon.ui.shell.Coach.index)?.targets
    var curveByCoach by remember { mutableStateOf(false) }
    LaunchedEffect(curveCoach) {
        val need = curveCoach?.any { com.vibetoon.domain.tutorial.CurveCoach.inDialog(it) } == true
        if (need && !vm.curveEditor.value) { vm.openCurveEditor(true); curveByCoach = vm.curveEditor.value }
        else if (!need && curveByCoach) {
            if (com.vibetoon.ui.shell.Coach.session != null && vm.curveEditor.value) vm.openCurveEditor(false)
            curveByCoach = false
        }
    }
    // 0.7.6: смена свойства (Все / X / Y / Поворот / Масштаб / Прозрачность) - то же окно с кривой этого свойства (без
    // ключа по свойству: пересоздание окна-диалога на планшете дёргало экран вверх-вниз и сбрасывало вкладку и прокрутку)
    val curveChannel by vm.curveChannel.collectAsStateWithLifecycle()
    if (curveOpen) com.vibetoon.ui.timeline.CurveEditorDialog(
        vm.currentCurve(), onChange = { c, first -> vm.setCurve(c, first) }, title = curveTitle, note = curveNote,
        channel = curveChannel, onChannel = if (vm.curveHasTransform()) vm::setCurveChannel else null, ownChannels = vm.curveOwnGroups(),
        clipboard = curveClip, onCopy = vm::copyCurve,
        userCurves = curveSettings?.userCurves.orEmpty(),
        onSaveUser = curveSettings?.let { st -> { name: String, c: com.vibetoon.domain.anim.Curve ->
            val had = com.vibetoon.domain.anim.UserCurves.exists(st.userCurves, name)
            st.saveUserCurves(com.vibetoon.domain.anim.UserCurves.save(st.userCurves, name, c))
            vm.showMessage(if (had) "Кривая перезаписана: $name" else "Кривая сохранена: $name")
        } },
        onDeleteUser = curveSettings?.let { st -> { name: String -> st.saveUserCurves(com.vibetoon.domain.anim.UserCurves.delete(st.userCurves, name)) } }
    ) { vm.openCurveEditor(false) }

    ExportDialog(vm, showExport) { showExport = false }

    // Новый текстовый слой: поле ввода с экранной клавиатурой
    if (showTextDialog) {
        var input by remember { mutableStateOf("") }
        val focus = remember { FocusRequester() }
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text("Новый текст") },
            text = {
                OutlinedTextField(
                    value = input, onValueChange = { input = it }, minLines = 2, maxLines = 5,
                    label = { Text("Введите текст") },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus)
                )
                // клавиатура открывается сразу; на части устройств фокус ещё не готов - не роняем приложение
                LaunchedEffect(Unit) {
                    kotlinx.coroutines.delay(150)
                    runCatching { focus.requestFocus() }
                }
            },
            confirmButton = { TextButton({ vm.addText(input); showTextDialog = false }) { Text("Добавить") } },
            dismissButton = { TextButton({ showTextDialog = false }) { Text("Отмена") } }
        )
    }
}

/** Что запускает меню "+" (системные диалоги выбора файла). */
class AddActions(
    val psd: () -> Unit, val image: () -> Unit, val video: () -> Unit, val audio: () -> Unit,
    val text: () -> Unit,
    val imageAsSymbol: () -> Unit = {},
    /** Пакет 11: секвенция картинок (true - как символ). */
    val sequence: (Boolean) -> Unit = {},
    /** Пакет 22: видео как символ (кадры - покадровый слой внутри символа). */
    val videoAsSymbol: () -> Unit = {},
    /** Пакет 23: другой PSD в текущий проект (по PSD Import Mode). */
    val psdInsert: () -> Unit = {},
    /** Спринт 36: фигуры SVG - векторными слоями текущего проекта. */
    val svgInsert: () -> Unit = {},
    /** Спринт 56: картинка в плавающее окно референса (не в проект). */
    val reference: () -> Unit = {}
)

@Composable
fun StatusLine(vm: MainViewModel) {
    val picking by vm.eyedropper.collectAsStateWithLifecycle()
    val audioReadiness by vm.audioReadiness.collectAsStateWithLifecycle()
    if (picking && audioReadiness !is com.vibetoon.domain.project.AudioReadiness.Preparing) {
        Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), shape = RoundedCornerShape(6.dp)) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.vibetoon.ui.IconText(androidx.compose.material.icons.Icons.Default.Colorize, "Коснитесь холста, чтобы взять цвет", 13.sp)
                OutlinedButton(onClick = vm::cancelEyedropper) { Text("Отмена") }
            }
        }
        return
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val psdName by vm.psdName.collectAsStateWithLifecycle()
    // временные сообщения гаснут сами через несколько секунд, чтобы не закрывать кадр
    androidx.compose.runtime.LaunchedEffect(state) {
        if (state is UiState.Message) { kotlinx.coroutines.delay(4000); vm.clearMessage(state) }
    }
    val errorTemplate = com.vibetoon.ui.i18n.L("Ошибка: {}")
    val errorMessage = (state as? UiState.Error)?.message?.let { com.vibetoon.ui.i18n.localizeDiagnostic(it) }
    val opening by vm.opening.collectAsStateWithLifecycle()
    val text = if (audioReadiness is com.vibetoon.domain.project.AudioReadiness.Preparing) "Подготовка аудио…"
        else if (opening && state !is UiState.Error) "Загрузка проекта…"   // спринт 47: не «пустой проект», пока данные не загружены
        else when (val s = state) {
        UiState.Idle -> if (!vm.hasLayers) "Импорт PSD, изображения, видео или аудио - в «Действиях» (сверху слева); рисовать можно сразу кистью" else ""
        is UiState.Message -> com.vibetoon.ui.i18n.boneStatusMessage(s.text)
        UiState.Loading -> "Загрузка…"
        is UiState.Rendering -> "Загрузка слоёв: ${s.done}/${s.total}"
        is UiState.Success -> "$psdName: текстур ${s.textures} (%.0f МБ). Выделено: ${selected ?: "—"}".format(s.mb)
        is UiState.Error -> errorTemplate.replace("{}", errorMessage ?: s.message)
    }
    // на очень низком холсте (поднятый таймлайн) плашка только мешает
    if (text.isEmpty() || (vm.canvasHeightPx < 300f && !opening && state !is UiState.Error && state != UiState.Loading && audioReadiness !is com.vibetoon.domain.project.AudioReadiness.Preparing)) return
    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f), shape = RoundedCornerShape(6.dp)) {
        Box(Modifier.widthIn(max = 460.dp).padding(horizontal = 8.dp, vertical = 2.dp)) {
            Text(text, maxLines = 2, fontSize = 13.sp)
        }
    }
}

/**
 * Спринт 47: пока проект открывается, холст закрыт плашкой с индикатором (доля загруженных текстур, если уже
 * известна). Касания холста в это время не доходят до инструментов.
 */
@Composable
private fun ProjectOpeningOverlay(vm: MainViewModel) {
    val opening by vm.opening.collectAsStateWithLifecycle()
    if (!opening) return
    val progress by vm.openProgress.collectAsStateWithLifecycle()
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
        contentAlignment = Alignment.Center
    ) {
        Column(Modifier.widthIn(max = 260.dp).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Загрузка проекта…", fontSize = 14.sp)
            if (progress >= 0f) androidx.compose.material3.LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            else androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

/** Пакет 19-20: ручки Безье (линии от узла и квадратики) - выбранный контур и контур пера в работе. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBezierHandles(d: com.vibetoon.ui.ToolDrag, dark: Color) {
    d.handles?.let { h ->
        val hl = 5.dp.toPx()
        for (k in 0 until h.size / 6) {
            val n = Offset(h[k * 6], h[k * 6 + 1])
            for (w in 0..1) {
                val e = Offset(h[k * 6 + 2 + w * 2], h[k * 6 + 3 + w * 2])
                if (e == n) continue
                // пакет 21: независимые ручки - сиреневые
                val tint = if (d.freeHandles?.getOrNull(k) == true) Color(0xFFCE93D8) else Color(0xFF26C6DA)
                drawLine(dark, n, e, 3.dp.toPx()); drawLine(tint, n, e, 1.5f.dp.toPx())
                val on = k * 2 + w == d.selHandle
                drawRect(dark, Offset(e.x - hl - 1.5f, e.y - hl - 1.5f), androidx.compose.ui.geometry.Size(hl * 2 + 3f, hl * 2 + 3f))
                drawRect(if (on) Color(0xFFFFB300) else tint, Offset(e.x - hl, e.y - hl), androidx.compose.ui.geometry.Size(hl * 2, hl * 2))
            }
        }
    }
}

/** Выделение (полупрозрачная маска с границей), рамка/лассо в процессе и точки пера - поверх холста. */
@Composable
private fun RasterOverlayLayer(vm: MainViewModel) {
    val so by vm.selOverlay.collectAsStateWithLifecycle()
    val drag by vm.toolDrag.collectAsStateWithLifecycle()
    // 0.3.9: живой перенос - рамка фрагмента читается только при рисовании (без перекомпоновки на каждое движение пальца)
    val liveState = vm.selLive.collectAsStateWithLifecycle()
    val piece by vm.selFloat.collectAsStateWithLifecycle()
    val projectBg by vm.projectBg.collectAsStateWithLifecycle()
    // 0.4.4: с кистью/ластиком/заливкой выделение - маска рисования: виден только контур, без заливки поверх штрихов
    val selTool by vm.rasterTool.collectAsStateWithLifecycle()
    val fillOn = com.vibetoon.domain.raster.SelectionClip.showFill(selTool == RasterTool.SELECT)
    val bmp = if (fillOn && com.vibetoon.ui.theme.LocalAppSettings.current?.selectionMaskVisible != false) so.bmp else null
    if (bmp == null && drag == null && so.outline.isEmpty() && so.frame.size < 8 && liveState.value == null) return
    val piecePaints = androidx.compose.runtime.remember(projectBg) {
        val hole = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG).apply {
            // прежнее место фрагмента закрывается цветом фона проекта по форме самих пикселей - кусок «поднят»
            colorFilter = android.graphics.PorterDuffColorFilter(com.vibetoon.domain.raster.SelectionFloat.holeColor(projectBg), android.graphics.PorterDuff.Mode.SRC_IN)
            alpha = com.vibetoon.domain.raster.SelectionFloat.HOLE_ALPHA
        }
        hole to android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
    }
    // 0.3.9: путь контура собирается один раз на смену выделения/вида, а не на каждую перерисовку
    val outlinePath = androidx.compose.runtime.remember(so) {
        if (so.outline.isEmpty()) null else androidx.compose.ui.graphics.Path().apply {
            for (l in so.outline) if (l.size >= 4) {
                moveTo(l[0], l[1])
                var i = 2
                while (i + 1 < l.size) { lineTo(l[i], l[i + 1]); i += 2 }
            }
        }
    }
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        val live = liveState.value
        val frame = so.frame
        // перевод «рамка на месте -> рамка в новом месте» (перенос, поворот, масштаб, искажение рамкой - одной матрицей)
        val follow = if (live != null && live.size >= 8 && frame.size >= 8) android.graphics.Matrix().takeIf { it.setPolyToPoly(frame, 0, live, 0, 4) } else null
        val fb = piece
        if (live != null && live.size >= 8 && fb != null) drawIntoCanvas { cv ->
            val src = floatArrayOf(0f, 0f, fb.width.toFloat(), 0f, fb.width.toFloat(), fb.height.toFloat(), 0f, fb.height.toFloat())
            val ab = fb.asAndroidBitmap()
            if (frame.size >= 8) android.graphics.Matrix().takeIf { it.setPolyToPoly(src, 0, frame, 0, 4) }?.let { cv.nativeCanvas.drawBitmap(ab, it, piecePaints.first) }
            android.graphics.Matrix().takeIf { it.setPolyToPoly(src, 0, live, 0, 4) }?.let { cv.nativeCanvas.drawBitmap(ab, it, piecePaints.second) }
        }
        drawIntoCanvas { cv -> cv.nativeCanvas.save(); follow?.let { cv.nativeCanvas.concat(it) } }
        if (bmp != null && so.corners.size >= 6) {
            val c = so.corners
            val ex = (c[2] - c[0]) / bmp.width; val ey = (c[3] - c[1]) / bmp.width
            val fx = (c[4] - c[0]) / bmp.height; val fy = (c[5] - c[1]) / bmp.height
            val m = androidx.compose.ui.graphics.Matrix(floatArrayOf(ex, ey, 0f, 0f, fx, fy, 0f, 0f, 0f, 0f, 1f, 0f, c[0], c[1], 0f, 1f))
            withTransform({ transform(m) }) { drawImage(bmp) }
        }
        run {
            // 0.3.9: граница выделения - векторный контур со сглаживанием: тёмная подложка и белый пунктир («муравьи»)
            val path = outlinePath
            if (path != null) {
                drawPath(path, Color.Black.copy(alpha = 0.75f), style = androidx.compose.ui.graphics.drawscope.Stroke(2.5f.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round))
                drawPath(path, Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(1.2f.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round,
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
            }
            // 0.3.9: рамка выделения (границы трансформации): тёмная подложка и синий пунктир, уголки - метки
            if (frame.size >= 8) {
                val fp = androidx.compose.ui.graphics.Path().apply { moveTo(frame[0], frame[1]); lineTo(frame[2], frame[3]); lineTo(frame[4], frame[5]); lineTo(frame[6], frame[7]); close() }
                drawPath(fp, Color.Black.copy(alpha = 0.55f), style = androidx.compose.ui.graphics.drawscope.Stroke(2.5f.dp.toPx()))
                drawPath(fp, Color(com.vibetoon.domain.raster.SelectionFloat.FRAME), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx()))))
                for (i in 0..3) {
                    val o = Offset(frame[i * 2], frame[i * 2 + 1])
                    drawCircle(Color.Black.copy(alpha = 0.6f), 4.5f.dp.toPx(), o)
                    drawCircle(Color.White, 3f.dp.toPx(), o)
                }
            }
        }
        drawIntoCanvas { cv -> cv.nativeCanvas.restore() }
        drag?.let { d ->
            val p = d.pts
            val white = Color.White; val dark = Color.Black.copy(alpha = 0.7f)
            val st = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx())
            when (d.kind) {
                0, 1 -> if (p.size >= 4) {
                    val tl = Offset(minOf(p[0], p[2]), minOf(p[1], p[3])); val sz = androidx.compose.ui.geometry.Size(kotlin.math.abs(p[2] - p[0]), kotlin.math.abs(p[3] - p[1]))
                    if (d.kind == 0) { drawRect(dark, tl, sz, style = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx())); drawRect(white, tl, sz, style = st) }
                    else { drawOval(dark, tl, sz, style = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx())); drawOval(white, tl, sz, style = st) }
                }
                4 -> {
                    drawBezierHandles(d, dark)
                    for (i in 0 until p.size / 2) {
                        val on = i == d.sel
                        drawCircle(dark, (if (on) 9 else 6).dp.toPx(), Offset(p[i * 2], p[i * 2 + 1]))
                        drawCircle(if (on) Color(0xFFFFB300) else white, (if (on) 7 else 4).dp.toPx(), Offset(p[i * 2], p[i * 2 + 1]))
                    }
                }
                2, 3, 5 -> {
                    val line = d.curve ?: p   // пакет 20: контур пера с ручками - кривая
                    for (i in 0 until line.size / 2 - 1) {
                        val a = Offset(line[i * 2], line[i * 2 + 1]); val b = Offset(line[i * 2 + 2], line[i * 2 + 3])
                        drawLine(dark, a, b, 4.dp.toPx()); drawLine(white, a, b, 2.dp.toPx())
                    }
                    // 0.3.0: контур лассо-заливки показывается замкнутым - так он и зальётся при отпускании
                    if (d.kind == 2 && d.closed && line.size >= 6) {
                        val a = Offset(line[line.size - 2], line[line.size - 1]); val b = Offset(line[0], line[1])
                        drawLine(dark, a, b, 4.dp.toPx()); drawLine(white.copy(alpha = 0.6f), a, b, 2.dp.toPx())
                    }
                    if (d.kind == 3) drawBezierHandles(d, dark)
                    if (d.kind == 5 && p.size >= 2) {
                        drawCircle(Color(0xFF26C6DA).copy(alpha = .3f), 24.dp.toPx(), Offset(p[0], p[1]))
                        drawCircle(Color(0xFF26C6DA), 5.dp.toPx(), Offset(p[0], p[1]))
                        if (p.size >= 4) drawCircle(Color(0xFFFFB300), 6.dp.toPx(), Offset(p[p.size - 2], p[p.size - 1]))
                    }
                    if (d.kind == 3) for (i in 0 until p.size / 2) drawCircle(if (i == 0) Color(0xFF26C6DA) else white, if (i == 0) 8.dp.toPx() else 5.dp.toPx(), Offset(p[i * 2], p[i * 2 + 1]))
                }
            }
        }
    }
}

/** Касание пера (TOOL_TYPE_STYLUS / TOOL_TYPE_ERASER). */
private fun PointerInputChange.isPen(): Boolean = type == PointerType.Stylus || type == PointerType.Eraser

/** 0.8.0: прижатых касаний пальцами в событии - для перехода от штриха к жесту холста ([com.vibetoon.domain.input.StrokeGestureHandoff]). */
private fun PointerEvent.touchPressedCount(): Int { var n = 0; for (c in changes) if (c.type == PointerType.Touch && c.pressed) n++; return n }

/** 0.8.0: перо касается экрана в этом событии. */
private fun PointerEvent.penPressedNow(): Boolean = changes.any { it.isPen() && it.pressed }

/** Спринт 58: новое касание пера в событии, которое должно забрать жест, начатый ладонью ([StylusTakeover]). */
private fun penTakeover(vm: MainViewModel, ev: PointerEvent, gestureByTouch: Boolean): PointerInputChange? =
    ev.changes.firstOrNull { it.isPen() && com.vibetoon.domain.input.StylusTakeover.shouldTakeOver(gestureByTouch, it.pressed, it.previousPressed, vm.paintToolActive()) }

/** 0.8.1: новое касание пера внутри жеста ладони при растровом инструменте ([com.vibetoon.domain.input.StylusTakeover.shouldTakeOverRaster]). */
private fun rasterPenTakeover(vm: MainViewModel, ev: PointerEvent): PointerInputChange? =
    ev.changes.firstOrNull { it.isPen() && com.vibetoon.domain.input.StylusTakeover.shouldTakeOverRaster(true, it.pressed, it.previousPressed, vm.rasterToolActive()) }

/**
 * 0.8.1: остаток жеста после перехвата пером при растровом инструменте: перо ведёт инструмент (контур лассо, рамка,
 * кисть деформации с нажимом), касания ладони поглощаются. Возвращается, когда отпущены все указатели.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.penRasterAfterTakeover(vm: MainViewModel, first: PointerInputChange) {
    vm.paintStylus(true)
    var lastP = com.vibetoon.domain.input.StylusSample.pressure(first.pressure, true)
    var anyPressed = true
    vm.rasterPressure(lastP, true)
    if (vm.rasterDown(first.position.x, first.position.y)) {
        var cancelled = false
        while (true) {
            val ev = try { awaitPointerEvent() } catch (e: kotlinx.coroutines.CancellationException) { vm.rasterCancel(); vm.paintStylus(false); throw e }
            val c = ev.changes.firstOrNull { it.id == first.id }
            ev.changes.forEach { it.consume() }   // ладонь не участвует
            anyPressed = ev.changes.any { it.pressed }
            if (c == null) { vm.rasterCancel(); cancelled = true; break }
            if (!c.pressed) break
            val p = com.vibetoon.domain.input.StylusSample.pressure(c.pressure, true, lastP)
            vm.rasterPressure(p, true)
            for (h in c.historical) vm.rasterMove(h.position.x, h.position.y)
            vm.rasterMove(c.position.x, c.position.y)
            lastP = p
        }
        if (!cancelled) vm.rasterUp()
    }
    vm.paintStylus(false)
    // ладонь ещё может лежать - ждём отпускания всех указателей (если уже отпущены - выходим сразу, не ждём чужой жест)
    while (anyPressed) {
        val ev = awaitPointerEvent()
        ev.changes.forEach { it.consume() }
        anyPressed = ev.changes.any { it.pressed }
    }
}

/**
 * Спринт 58: остаток жеста после перехвата пером. Перо рисует штрих (те же правила, что у обычного штриха пером:
 * обратный конец и кнопка, нажим с историей, наклон, отмена системой, фантом на отпускании), касания пальцем
 * поглощаются. Пока ладонь лежит, каждое новое касание пера - новый штрих. Возвращается, когда отпущены все указатели.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)   // PointerInputChange.historical
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.penStrokesAfterTakeover(
    vm: MainViewModel, first: PointerInputChange, tracker: StylusTracker, density: Float
) {
    var pen: PointerInputChange? = first
    while (true) {
        val down = pen
        if (down != null && vm.paintToolActive()) {
            vm.paintStylus(true)
            val draws = vm.stylusStart(down.type == PointerType.Eraser || tracker.eraserTip, tracker.barrelPressed, down.position.x, down.position.y)
            var lastP = com.vibetoon.domain.input.StylusSample.pressure(down.pressure, true)
            var lastPos = down.position
            if (draws) vm.paintTilt(tracker.tiltRadians, tracker.orientationRadians, first = true)
            if (draws && vm.paintDown(down.position.x, down.position.y, lastP, true)) {
                down.consume()
                var cancelled = false
                while (true) {
                    val ev = try { awaitPointerEvent() } catch (e: kotlinx.coroutines.CancellationException) {
                        vm.paintCancel(); vm.paintStylus(false); vm.stylusTipEnd(); throw e
                    }
                    ev.changes.filter { !it.isPen() }.forEach { it.consume() }   // ладонь не участвует
                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed && com.vibetoon.domain.input.StylusSample.release(c.isConsumed, c.uptimeMillis, c.previousUptimeMillis,
                            tracker.canceled(c.uptimeMillis)) == com.vibetoon.domain.input.StylusSample.Release.CANCEL) {
                        vm.paintCancel(); cancelled = true; break
                    }
                    if (!c.pressed) {
                        if (com.vibetoon.domain.input.StylusSample.keepReleasePoint(lastPos.x, lastPos.y, c.position.x, c.position.y, density))
                            vm.paintMove(c.position.x, c.position.y, com.vibetoon.domain.input.StylusSample.releasePressure(c.pressure, true, lastP))
                        break
                    }
                    val pm = com.vibetoon.domain.input.StylusSample.pressure(c.pressure, true, lastP)
                    vm.paintTilt(tracker.tiltRadians, tracker.orientationRadians)
                    val hp = com.vibetoon.domain.input.StylusSample.historical(tracker.historyFor(c.uptimeMillis), lastP, pm, c.historical.size, true)
                    c.historical.forEachIndexed { i, h -> vm.paintMove(h.position.x, h.position.y, hp[i]) }
                    vm.paintMove(c.position.x, c.position.y, pm)
                    lastP = pm; lastPos = c.position
                    c.consume()
                }
                if (!cancelled) vm.paintUp()
            }
            vm.stylusTipEnd()
            vm.paintStylus(false)
        }
        pen = null
        // ладонь ещё лежит: ждём следующего касания пера или отпускания всех указателей
        var any = false
        while (pen == null) {
            val ev = awaitPointerEvent()
            any = ev.changes.any { it.pressed }
            pen = penTakeover(vm, ev, gestureByTouch = true)
            ev.changes.filter { it !== pen }.forEach { it.consume() }
            if (!any) break
        }
        if (pen == null && !any) return
    }
}

/**
 * Спринт 42: поверхность OpenGL на всё окно редактора. Её размер не зависит от панелей (таймлайн, правая панель,
 * полный экран) - они непрозрачно лежат поверх, а холст вписывается в видимую область (RenderHost.setViewRect).
 * Поэтому при движении панелей буфер не растягивается и холст не сплющивается.
 */
@Composable
fun EditorSurface(vm: MainViewModel, modifier: Modifier) {
    AndroidView(
        factory = { ctx -> VtGLSurfaceView(ctx).also { it.onContextRecreated = { vm.onGlContextRecreated() }; it.onTextureEvents = { ev -> vm.onTextureEvents(ev) }; it.onExportParked = { on -> vm.onExportParked(on) }; RenderHost.view = it } },
        onRelease = { it.releaseNative(); if (RenderHost.view === it) RenderHost.view = null },
        modifier = modifier
    )
}

/** Прозрачный слой жестов и наложений над видимой областью холста (сама поверхность - [EditorSurface]). */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun EditorCanvas(vm: MainViewModel, modifier: Modifier) {
    val config = LocalViewConfiguration.current
    val slop = config.touchSlop
    val longPressMillis = config.longPressTimeoutMillis
    Box(modifier) {
        if (com.vibetoon.ui.theme.LocalAppSettings.current?.showGrid == true) CanvasGridLayer(vm)
        FrameBoundsLayer(vm)   // 0.8.4: постоянные границы кадра (как рамка камеры в ToonSquid)
        MotionPathLayer(vm)
        BoneOverlayLayer(vm)
        PathOverlayLayer(vm)   // спринт 38: путь слоя-пути
        WarpOverlayLayer(vm)
        MeshOverlayLayer(vm)
        PinOverlayLayer(vm)
        BrushCircleLayer(vm)
        BrushSizePreviewLayer(vm)   // спринт 62: кружок размера кисти, пока меняется размер
        CameraAngleBadge(vm)
        PerfHudLayer(vm)
        LayerHandlesLayer(vm)   // 0.3.9: рамка с ручками трансформации выделенного слоя
        PivotOverlay(vm)
        RulerGuideLayer(vm)
        DrawingGuideLayer(vm)
        PaintCursorLayer(vm)
        VecRubberLayer(vm)   // 0.4.8: контур векторной фигуры во время жеста
        PressureHudLayer(vm)
        PerspOverlayLayer(vm)
        ProjectOpeningOverlay(vm)   // спринт 47: индикатор открытия проекта сразу, без пустого холста
        RasterOverlayLayer(vm)
        SelectionTransformLayer(vm)
        MarqueeOverlay(vm)
        EyedropperLoupeLayer(vm, com.vibetoon.domain.ui.EyedropperSession.Source.CANVAS)   // 0.5.2: капля пипетки
        val gs = com.vibetoon.ui.theme.LocalAppSettings.current
        val hoverEnabled = gs?.cursorHoverPreview == true && gs.cursorEnabled
        val longPressEnabled = gs?.longPressPicker == true
        val touchFilter = remember { com.vibetoon.domain.input.StylusTouchFilter() }
        val stylusTracker = remember { StylusTracker() }
        // 0.8.22: ладонь по размеру касания (TouchPaintPolicy.palmContact) - плотность экрана и настройка «Стилус»
        stylusTracker.density = androidx.compose.ui.platform.LocalDensity.current.density
        stylusTracker.palmFilter = gs?.palmContactFilter != false
        LaunchedEffect(hoverEnabled) { if (!hoverEnabled) vm.clearPaintHover() }
        Box(
            modifier = Modifier.matchParentSize().onSizeChanged { vm.onViewSize(it.width.toFloat(), it.height.toFloat()) }
            // Stylus sprint: только наблюдение MotionEvent - нажим исторических точек, наклон, TOOL_TYPE_ERASER
            .motionEventSpy { stylusTracker.onEvent(it) }
            .pointerInput(hoverEnabled) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        if (event.type == PointerEventType.Exit) vm.clearPaintHover()
                        else if (hoverEnabled && event.type == PointerEventType.Move) {
                            val pen = event.changes.firstOrNull { it.type == PointerType.Stylus || it.type == PointerType.Eraser }
                            if (pen != null && !pen.pressed) vm.paintHover(pen.position.x, pen.position.y)
                        }
                    }
                }
            }
            // Начало/конец контакта пера; hover не запускает защитный интервал.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        val pens = event.changes.filter { it.type == PointerType.Stylus || it.type == PointerType.Eraser }
                        if (pens.isNotEmpty()) touchFilter.observePen(pens.any { it.pressed }, pens.maxOf { it.uptimeMillis })
                        // спринт 44: защита от ладони у рисующих инструментов - от любого контакта пера (не только штриха кистью)
                        if (pens.any { it.pressed || it.previousPressed }) vm.paintStylus(pens.any { it.pressed })
                    }
                }
            }
            // Наблюдаем только Initial, ничего не потребляем. Движение, ещё один палец или отпускание отменяют удержание.
            .pointerInput(longPressEnabled, longPressMillis, slop) {
                if (longPressEnabled) awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    if (touchFilter.blockTouch(gs?.touchDetection == true, down.type == PointerType.Touch, down.uptimeMillis) ||
                        !vm.canPickOnLongPress(down.position.x, down.position.y)) return@awaitEachGesture
                    val cancelled = withTimeoutOrNull(longPressMillis) {
                        while (true) {
                            val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            val point = event.changes.firstOrNull { it.id == down.id }
                            val distance = point?.let { (it.position - down.position).getDistance() } ?: Float.POSITIVE_INFINITY
                            if (com.vibetoon.domain.input.LongPressPicker.cancelled(point?.pressed == true,
                                    event.changes.count { it.pressed }, point?.isConsumed == true, distance, slop)) return@withTimeoutOrNull true
                        }
                        @Suppress("UNREACHABLE_CODE") false
                    } ?: false
                    if (!cancelled && gs?.longPressPicker == true &&
                        !touchFilter.blockTouch(gs.touchDetection, down.type == PointerType.Touch, android.os.SystemClock.uptimeMillis())) vm.pickBrushOnLongPress(down.position.x, down.position.y)
                }
            }
            // касание 2 пальцами (Undo) и 3 пальцами (Redo): только наблюдение за событиями (Initial, ничего не потребляется), решение при отпускании
            // 0.8.22: решение - TwoFingerTap: пальцы легли почти одновременно, не сдвинулись, расстояние между ними не
            // менялось, камера/слой в жесте и только что перед ним не двигались, без пера и ладони. Щипок и сдвиг
            // холста двумя пальцами больше не отменяют штрих.
            .pointerInput(Unit) {
                awaitEachGesture {
                    val first = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    val t0 = first.uptimeMillis
                    val sinceTransform = vm.lastCanvasTransformAt().let { at -> if (at <= 0L) Long.MAX_VALUE else t0 - at }
                    var maxN = 1
                    var validTouch = !touchFilter.blockTouch(gs?.touchDetection == true, first.type == PointerType.Touch, first.uptimeMillis) &&
                        (gs?.touchDetection != true || first.type == PointerType.Touch)
                    val start = HashMap<androidx.compose.ui.input.pointer.PointerId, Offset>()
                    val order = ArrayList<androidx.compose.ui.input.pointer.PointerId>(3)
                    start[first.id] = first.position; order += first.id
                    var firstArrival = t0
                    var lastArrival = t0
                    var maxMove = 0f
                    var spread0 = Float.NaN
                    var maxSpreadChange = 0f
                    var pen = false
                    var lastUp = t0
                    while (true) {
                        val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        // спринт 58: жест с пером - не «касание 2/3 пальцами» (ладонь + точка пером не делают Undo), при любой настройке
                        if (ev.changes.any { it.isPen() && (it.pressed || it.previousPressed) }) validTouch = false
                        if (ev.changes.any { it.isPen() }) pen = true
                        for (c in ev.changes) {
                            if (c.pressed && c.id !in start) {
                                start[c.id] = c.position; order += c.id
                                firstArrival = minOf(firstArrival, c.uptimeMillis); lastArrival = maxOf(lastArrival, c.uptimeMillis)
                            }
                            start[c.id]?.let { s0 -> maxMove = maxOf(maxMove, (c.position - s0).getDistance()) }
                        }
                        // расстояние между первыми двумя пальцами: его изменение - начало щипка, а не касание
                        if (order.size >= 2) {
                            val a = ev.changes.firstOrNull { it.id == order[0] }
                            val b = ev.changes.firstOrNull { it.id == order[1] }
                            if (a != null && b != null) {
                                val d = (a.position - b.position).getDistance()
                                if (spread0.isNaN()) spread0 = ((start[order[0]] ?: a.position) - (start[order[1]] ?: b.position)).getDistance()
                                maxSpreadChange = maxOf(maxSpreadChange, kotlin.math.abs(d - spread0))
                            }
                        }
                        maxN = maxOf(maxN, ev.changes.count { it.pressed })
                        lastUp = ev.changes.maxOf { it.uptimeMillis }
                        if (ev.changes.none { it.pressed }) break
                    }
                    val transformedHere = vm.lastCanvasTransformAt() >= t0
                    val n = com.vibetoon.domain.input.TwoFingerTap.decide(maxN, lastUp - t0, lastArrival - firstArrival, maxMove, maxSpreadChange, slop,
                        transformedHere, sinceTransform, pen, stylusTracker.palmInGesture)
                    if (validTouch && n == 2 && gs?.tap2Undo == true) vm.undo() else if (validTouch && n == 3 && gs?.tap3Redo == true) vm.redo()
                }
            }
            .pointerInput(Unit) {
                vm.onViewSize(size.width.toFloat(), size.height.toFloat())
                var tapUp = -1L
                var tapPoint = Offset.Zero
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    vm.beginCanvasGesture()
                    // 0.8.0: защита от ладони снята для этого жеста - два пальца после штриха двигают холст (StrokeGestureHandoff)
                    var handoff = false
                    if (touchFilter.blockTouch(gs?.touchDetection == true, down.type == PointerType.Touch, down.uptimeMillis)) {
                        tapUp = -1L
                        down.consume()
                        do {
                            val ev = awaitPointerEvent()
                            // спринт 58: перо коснулось при лежащей ладони - рисует (а не ждёт, пока ладонь поднимут)
                            val pen = penTakeover(vm, ev, gestureByTouch = true)
                            if (pen != null) { penStrokesAfterTakeover(vm, pen, stylusTracker, density); break }
                            // 0.8.1: ладонь лежит, перо коснулось при растровом инструменте (лассо, выделение, деформация) - жест пера
                            val rasterPen = rasterPenTakeover(vm, ev)
                            if (rasterPen != null) { ev.changes.forEach { it.consume() }; penRasterAfterTakeover(vm, rasterPen); break }
                            // 0.8.0: перо поднято, пальцев два и больше - это щипок/сдвиг холста, а не ладонь
                            if (!stylusTracker.palmInGesture && com.vibetoon.domain.input.StrokeGestureHandoff.guardEscape(ev.penPressedNow(), touchFilter.penPressed || vm.stylusIsDown(), ev.touchPressedCount())) { handoff = true; break }
                            ev.changes.filter { it.type == PointerType.Touch }.forEach { it.consume() }
                        } while (ev.changes.any { it.pressed })
                        if (!handoff) {
                            vm.finishCanvasGesture()
                            return@awaitEachGesture
                        }
                    }
                    val maySelect = gs?.doubleTapMultiSelect == true && down.type == PointerType.Touch && vm.canMarquee(gs.selectLayersOnCanvas)
                    val second = maySelect && com.vibetoon.domain.input.MarqueePolicy.secondTap(tapUp, down.uptimeMillis,
                        tapPoint.x, tapPoint.y, down.position.x, down.position.y, slop)
                    var interruptedMulti = false
                    if (second) {
                        tapUp = -1L
                        var dragging = false
                        var interrupted = false
                        var latest = down.position
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id }
                            if (c == null || ev.changes.any { it.id != down.id && it.pressed } || vm.isCanvasLongPressClaimed()) {
                                interruptedMulti = ev.changes.any { it.id != down.id && it.pressed }
                                interrupted = true; break
                            }
                            latest = c.position
                            if (!dragging && (latest - down.position).getDistance() > slop) dragging = true
                            if (dragging) { vm.updateMarquee(down.position.x, down.position.y, latest.x, latest.y); c.consume() }
                            if (!c.pressed) break
                        }
                        if (interrupted) vm.cancelMarquee()
                        else if (dragging) vm.finishMarquee(gs?.selectLayersOnCanvas != false)
                        else if (!vm.finishCanvasGesture()) vm.onTap(down.position.x, down.position.y, gs?.selectLayersOnCanvas != false)
                        if (!interrupted) { vm.finishCanvasGesture(); return@awaitEachGesture }
                        vm.finishCanvasGesture()
                        if (!interruptedMulti) return@awaitEachGesture
                        // Второй палец переходит в обычный обработчик камеры и мультитапов.
                    }
                    var multi = interruptedMulti || handoff
                    var multiTransformStarted = false
                    val multiStart = HashMap<androidx.compose.ui.input.pointer.PointerId, Offset>()
                    // Рисование (Кисть / Ластик): штрих идёт сразу, без порога сдвига. Перо: давление и исторические точки;
                    // касания пальцем рядом с пером игнорируются (ладонь). Второй палец при рисовании пальцем отменяет штрих
                    // и превращается в жест камеры (щипок/сдвиг).
                    // 0.8.22: и после пера в этом сеансе («Пальцем не рисовать после пера», как в Krita), и касание ладонью
                    if (vm.rasterToolActive() && down.type == PointerType.Touch && (vm.paintPalmBlocked() || vm.touchPaintBlocked(true) || stylusTracker.palmInGesture)) {
                        // спринт 44: ладонь рядом с пером не запускает растровый инструмент (как у кисти)
                        if (!handoff) {
                            down.consume()
                            var penDone = false
                            do {
                                val e = awaitPointerEvent()
                                // 0.8.1: перо коснулось, пока лежит ладонь - лассо/деформация пером
                                val rasterPen = rasterPenTakeover(vm, e)
                                if (rasterPen != null) { e.changes.forEach { it.consume() }; penRasterAfterTakeover(vm, rasterPen); penDone = true; break }
                                // 0.8.0: два пальца при поднятом пере - жест холста сразу, без ожидания конца защиты
                                if (!stylusTracker.palmInGesture && com.vibetoon.domain.input.StrokeGestureHandoff.guardEscape(e.penPressedNow(), touchFilter.penPressed || vm.stylusIsDown(), e.touchPressedCount())) { handoff = true; break }
                                e.changes.forEach { it.consume() }
                            } while (e.changes.any { it.pressed })
                            if (!handoff || penDone) {
                                vm.finishCanvasGesture()
                                return@awaitEachGesture
                            }
                        }
                        multi = true
                    }
                    if (!handoff && vm.rasterToolActive()) {
                        // 0.8.1: нажим и тип указателя - для кистей деформации (остальные растровые инструменты их не читают)
                        val rStylus = down.isPen()
                        var rLastP = com.vibetoon.domain.input.StylusSample.pressure(down.pressure, rStylus)
                        vm.rasterPressure(rLastP, rStylus)
                        if (vm.rasterDown(down.position.x, down.position.y)) {
                            down.consume()
                            var cancelled = false
                            while (true) {
                                val ev = try { awaitPointerEvent() } catch (e: kotlinx.coroutines.CancellationException) { vm.rasterCancel(); throw e }
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed && com.vibetoon.domain.input.StylusSample.release(c.isConsumed, c.uptimeMillis, c.previousUptimeMillis,
                                        stylusTracker.canceled(c.uptimeMillis)) == com.vibetoon.domain.input.StylusSample.Release.CANCEL) {
                                    vm.rasterCancel(); cancelled = true; break
                                }
                                val secondFinger = ev.changes.firstOrNull { it.id != down.id && it.pressed && !(gs?.touchDetection == true && (down.type == PointerType.Stylus || down.type == PointerType.Eraser) && it.type == PointerType.Touch) }
                                // 0.8.1: жест начат ладонью, коснулось перо - оно забирает растровый инструмент (лассо, деформация)
                                val rasterPen = if (!rStylus) rasterPenTakeover(vm, ev) else null
                                if (rasterPen != null) {
                                    vm.rasterCancel()
                                    ev.changes.forEach { it.consume() }
                                    penRasterAfterTakeover(vm, rasterPen)
                                    vm.finishCanvasGesture()
                                    return@awaitEachGesture
                                }
                                if (secondFinger != null) {
                                    if (c.pressed && vm.beginSelectionGesture(c.position.x, c.position.y, secondFinger.position.x, secondFinger.position.y)) {
                                        val otherId = secondFinger.id
                                        var lastA = c.position; var lastB = secondFinger.position; var invalid = false; var remaining = true
                                        ev.changes.forEach { it.consume() }
                                        while (true) {
                                            val next = awaitPointerEvent()
                                            val a = next.changes.firstOrNull { it.id == down.id }
                                            val b = next.changes.firstOrNull { it.id == otherId }
                                            remaining = next.changes.any { it.pressed }
                                            if (a == null || b == null || next.changes.any { it.id != down.id && it.id != otherId && it.pressed }) { invalid = true; break }
                                            lastA = a.position; lastB = b.position
                                            if (a.pressed && b.pressed) vm.updateSelectionGesture(lastA.x, lastA.y, lastB.x, lastB.y)   // 0.3.9: живой показ
                                            next.changes.forEach { it.consume() }
                                            if (!a.pressed || !b.pressed) break
                                        }
                                        vm.endSelectionGesture(lastA.x, lastA.y, lastB.x, lastB.y, invalid)
                                        while (remaining) { val rest = awaitPointerEvent(); remaining = rest.changes.any { it.pressed }; rest.changes.forEach { it.consume() } }
                                        return@awaitEachGesture
                                    }
                                    vm.rasterCancel(); cancelled = true; break
                                }
                                if (!c.pressed) break
                                val rp = com.vibetoon.domain.input.StylusSample.pressure(c.pressure, rStylus, rLastP)
                                vm.rasterPressure(rp, rStylus)
                                for (h in c.historical) vm.rasterMove(h.position.x, h.position.y)
                                vm.rasterMove(c.position.x, c.position.y)
                                rLastP = rp
                                ev.changes.forEach { it.consume() }
                            }
                            if (!cancelled) { vm.rasterUp(); return@awaitEachGesture }
                            multi = true
                        }
                    }
                    // спринт 44: ладонь рядом с пером не рисует. 0.8.0: проверка - отдельным шагом до штриха: два пальца при
                    // поднятом пере снимают защиту, и жест сразу становится щипком/сдвигом холста (раньше - гасился до подъёма пальцев)
                    // 0.8.22: палец после пера в этом сеансе («Пальцем не рисовать после пера», как в Krita) и касание ладонью
                    // (крупное пятно) тоже не рисуют: один палец гасится, два пальца - жест холста
                    if (!handoff && vm.paintToolActive() && com.vibetoon.domain.input.EditorInputPolicy.canStartStroke(down.type == PointerType.Touch, gs?.fingerDrawing != false) &&
                        !down.isPen() && (vm.paintPalmBlocked() || vm.touchPaintBlocked(down.type == PointerType.Touch) || stylusTracker.palmInGesture)) {
                        down.consume()
                        do {
                            val e = awaitPointerEvent()
                            // спринт 58: ладонь легла сразу после штриха, перо снова коснулось - новый штрих
                            val pen = penTakeover(vm, e, gestureByTouch = true)
                            if (pen != null) { penStrokesAfterTakeover(vm, pen, stylusTracker, density); break }
                            if (!stylusTracker.palmInGesture && com.vibetoon.domain.input.StrokeGestureHandoff.guardEscape(e.penPressedNow(), touchFilter.penPressed || vm.stylusIsDown(), e.touchPressedCount())) { handoff = true; break }
                            e.changes.forEach { it.consume() }
                        } while (e.changes.any { it.pressed })
                        if (!handoff) {
                            vm.finishCanvasGesture()
                            return@awaitEachGesture
                        }
                        multi = true
                    }
                    if (!handoff && vm.paintToolActive() && com.vibetoon.domain.input.EditorInputPolicy.canStartStroke(down.type == PointerType.Touch, gs?.fingerDrawing != false)) {
                        val stylus = down.type == PointerType.Stylus || down.type == PointerType.Eraser
                        if (stylus) vm.paintStylus(true)
                        // Stylus sprint: обратный конец пера - ластик; нажим 1.0 для пальца и пера без датчика;
                        // исторические точки получают свой нажим (MotionEvent или интерполяция), фантом на отпускании отбрасывается.
                        // Спринт 44: кнопка на корпусе пера - ластик, пока зажата, или пипетка (настройка «Кнопка пера»)
                        if (stylus && !vm.stylusStart(down.type == PointerType.Eraser || stylusTracker.eraserTip, stylusTracker.barrelPressed, down.position.x, down.position.y)) {
                            down.consume()
                            do { val e = awaitPointerEvent(); e.changes.forEach { it.consume() } } while (e.changes.any { it.pressed })
                            vm.paintStylus(false)
                            vm.finishCanvasGesture()
                            return@awaitEachGesture
                        }
                        var lastP = com.vibetoon.domain.input.StylusSample.pressure(down.pressure, stylus)
                        var lastPos = down.position
                        val screenDensity = this@pointerInput.density
                        // спринт 40: наклон и направление пера идут в кисть (режим наклона в настройках «Стилус»)
                        if (stylus) vm.paintTilt(stylusTracker.tiltRadians, stylusTracker.orientationRadians, first = true)
                        if (vm.paintDown(down.position.x, down.position.y, lastP, stylus)) {
                            down.consume()
                            var cancelled = false
                            while (true) {
                                // спринт 44: жест прерван (холст ушёл из композиции) - штрих отменяется, перо, ладонь и
                                // ластик обратного конца не «залипают» до следующего штриха
                                val ev = try { awaitPointerEvent() } catch (e: kotlinx.coroutines.CancellationException) {
                                    vm.paintCancel(); vm.paintStylus(false); vm.stylusTipEnd(); throw e
                                }
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                // 0.8.17: удержание кистью взяло пипетку (точка штриха уже отменена) - капля идёт за пальцем,
                                // второй палец отменяет выбор цвета, отпускание берёт цвет
                                if (vm.isCanvasLongPressClaimed()) {
                                    if (ev.changes.count { it.pressed } >= 2) vm.canvasPickEnd(commit = false)
                                    else if (c.pressed) vm.canvasPickMove(c.position.x, c.position.y)
                                    ev.changes.forEach { it.consume() }
                                    if (ev.changes.none { it.pressed }) {
                                        if (stylus) vm.paintStylus(false)
                                        vm.stylusTipEnd(); vm.finishCanvasGesture(); return@awaitEachGesture
                                    }
                                    continue
                                }
                                // спринт 58: перо коснулось во время штриха пальцем (это была ладонь) - след ладони отменяется, рисует перо
                                val takeover = if (stylus) null else penTakeover(vm, ev, gestureByTouch = true)
                                if (takeover != null) {
                                    vm.paintCancel()
                                    penStrokesAfterTakeover(vm, takeover, stylusTracker, screenDensity)
                                    vm.finishCanvasGesture()
                                    return@awaitEachGesture
                                }
                                // 0.8.22: штрих пальцем оказался ладонью (пятно касания выросло) - след отменяется, жест гасится до отпускания
                                if (!stylus && stylusTracker.palmInGesture) {
                                    vm.paintCancel()
                                    ev.changes.forEach { it.consume() }
                                    while (true) {
                                        val rest = awaitPointerEvent()
                                        val p2 = penTakeover(vm, rest, gestureByTouch = true)
                                        if (p2 != null) { penStrokesAfterTakeover(vm, p2, stylusTracker, screenDensity); break }
                                        rest.changes.forEach { it.consume() }
                                        if (rest.changes.none { it.pressed }) break
                                    }
                                    vm.stylusTipEnd(); vm.finishCanvasGesture(); return@awaitEachGesture
                                }
                                if (!stylus && ev.changes.any { it.id != down.id && it.pressed }) { vm.paintCancel(); cancelled = true; break }
                                // спринт 44: ACTION_CANCEL / FLAG_CANCELED (жест «Назад», системная защита от ладони) - штрих отменяется, а не запекается
                                if (!c.pressed && com.vibetoon.domain.input.StylusSample.release(c.isConsumed, c.uptimeMillis, c.previousUptimeMillis,
                                        stylusTracker.canceled(c.uptimeMillis)) == com.vibetoon.domain.input.StylusSample.Release.CANCEL) {
                                    vm.paintCancel(); vm.paintStylus(false); vm.stylusTipEnd(); vm.finishCanvasGesture(); return@awaitEachGesture
                                }
                                if (!c.pressed) {
                                    if (com.vibetoon.domain.input.StylusSample.keepReleasePoint(lastPos.x, lastPos.y, c.position.x, c.position.y, screenDensity))
                                        vm.paintMove(c.position.x, c.position.y, com.vibetoon.domain.input.StylusSample.releasePressure(c.pressure, stylus, lastP))
                                    break
                                }
                                val pm = com.vibetoon.domain.input.StylusSample.pressure(c.pressure, stylus, lastP)
                                if (stylus) vm.paintTilt(stylusTracker.tiltRadians, stylusTracker.orientationRadians)
                                val hp = com.vibetoon.domain.input.StylusSample.historical(stylusTracker.historyFor(c.uptimeMillis), lastP, pm, c.historical.size, stylus)
                                c.historical.forEachIndexed { i, h -> vm.paintMove(h.position.x, h.position.y, hp[i]) }
                                vm.paintMove(c.position.x, c.position.y, pm)
                                lastP = pm; lastPos = c.position
                                ev.changes.forEach { it.consume() }
                            }
                            if (stylus) vm.paintStylus(false)
                            if (!cancelled) { vm.paintUp(); vm.stylusTipEnd(); return@awaitEachGesture }
                            vm.stylusTipEnd()
                            multi = true
                        } else if (stylus) vm.paintStylus(false)
                    }
                    var pivotCapture = if (multi) false else vm.pivotDown(down.position.x, down.position.y)   // пивот: жест забирает пивот
                    // 0.3.9: ручка рамки слоя (угол, сторона, поворот) - после пивота: пивот в центре важнее
                    var handleCapture = if (multi || pivotCapture) false else vm.handleDown(down.position.x, down.position.y,
                        HANDLE_HIT_DP.dp.toPx(), HANDLE_ROTATE_DP.dp.toPx(), HANDLE_MIN_EDGE_DP.dp.toPx())
                    val handleGesture = handleCapture
                    var capture = if (multi || pivotCapture || handleCapture) false else vm.boneDown(down.position.x, down.position.y)   // режим костей: жест забирает кость
                    var total = Offset.Zero
                    var moved = false
                    var lastUptime = down.uptimeMillis
                    do {
                        val event: PointerEvent = awaitPointerEvent()
                        lastUptime = event.changes.maxOfOrNull { it.uptimeMillis } ?: lastUptime
                        val now = event.changes.maxOfOrNull { it.uptimeMillis } ?: android.os.SystemClock.uptimeMillis()
                        // спринт 58: ладонь начала жест (камера, слой, кость), перо коснулось при активной кисти - жест забирает перо
                        // 0.8.0: и в жесте холста после штриха - новое касание пера снова рисует
                        val takeover = if (down.type == PointerType.Touch || handoff) penTakeover(vm, event, gestureByTouch = true) else null
                        if (takeover != null) {
                            if (pivotCapture) { vm.pivotUp(); pivotCapture = false }
                            if (handleCapture) { vm.handleUp(); handleCapture = false }
                            if (capture) { vm.boneCancel(); capture = false }
                            if (multi) vm.snapCameraRotation()
                            penStrokesAfterTakeover(vm, takeover, stylusTracker, density)
                            vm.finishCanvasGesture()
                            tapUp = -1L
                            return@awaitEachGesture
                        }
                        // 0.8.0: защита снята для жеста (StrokeGestureHandoff) - пальцы участвуют, пока перо не коснулось снова
                        val penNow = handoff && event.penPressedNow()
                        val pressed = event.changes.filter { it.pressed && com.vibetoon.domain.input.StrokeGestureHandoff.touchCounts(handoff, penNow,
                            touchFilter.blockTouch(gs?.touchDetection == true, it.type == PointerType.Touch, now)) }
                        // Если перо появилось после пальца, не передаём его координаты захваченному пальцем инструменту.
                        if (!(handoff && !penNow) && touchFilter.blockTouch(gs?.touchDetection == true, down.type == PointerType.Touch, now)) {
                            if (capture) { vm.boneCancel(); capture = false }
                            multi = true
                            event.changes.filter { it.type == PointerType.Touch }.forEach { it.consume() }
                            continue
                        }
                        if (vm.isCanvasLongPressClaimed()) {
                            // 0.5.2: удержание взяло пипетку - капля идёт за пальцем, цвет обновляется на лету
                            // второй палец - отмена выбора цвета (капля исчезает, цвет не меняется)
                            if (event.changes.count { it.pressed } >= 2) vm.canvasPickEnd(commit = false)
                            else event.changes.firstOrNull { it.id == down.id && it.pressed }?.let { vm.canvasPickMove(it.position.x, it.position.y) }
                            event.changes.forEach { it.consume() }; continue
                        }
                        if (pressed.size >= 2) {
                            multi = true
                            if (capture) { vm.boneCancel(); capture = false }
                            if (handleCapture) { vm.handleUp(); handleCapture = false }
                            for (c in pressed) multiStart.putIfAbsent(c.id, c.position)
                            val maxMove = pressed.maxOfOrNull { (it.position - (multiStart[it.id] ?: it.position)).getDistance() } ?: 0f
                            if (!multiTransformStarted) multiTransformStarted = com.vibetoon.domain.input.EditorInputPolicy.transformGestureStarted(maxMove, slop)
                            if (!multiTransformStarted) { event.changes.forEach { it.consume() }; continue }
                            val pan = event.calculatePan()
                            if (vm.hasSelection() && !vm.pathDrawing() && !vm.boneMode.value && !vm.warpTool.value && !vm.meshMode.value && !vm.perspTool.value && !vm.liquifyTool.value && vm.paintTool.value == null && vm.rasterTool.value == null) {
                                // Выделен слой или группа: два пальца вращают, масштабируют и двигают ЕГО.
                                // Цепочка включена: пропорционально; выключена: ScaleX по горизонтали,
                                // ScaleY по вертикали.
                                val zoom = event.calculateZoom()
                                val (zx, zy) = if (vm.uniformScale.value) zoom to zoom
                                else axisRatios(pressed[0], pressed[1])
                                vm.onTransformLayer(zx, zy, event.calculateRotation(), pan.x, pan.y)
                            } else {
                                // Ничего не выделено: двигаем камеру
                                val c = event.calculateCentroid()
                                vm.onTransform(c.x, c.y, event.calculateZoom(), pan.x, pan.y, event.calculateRotation())
                            }
                            event.changes.forEach { it.consume() }
                        } else if (pressed.size == 1 && !multi) {
                            val d = pressed[0].positionChange()
                            total += d
                            if (!moved && total.getDistance() > slop) moved = true
                            if (moved && pivotCapture) {
                                vm.pivotMove(pressed[0].position.x, pressed[0].position.y)
                                pressed[0].consume()
                            } else if (moved && handleCapture) {
                                vm.handleMove(pressed[0].position.x, pressed[0].position.y)
                                pressed[0].consume()
                            } else if (handleCapture) {
                                pressed[0].consume()
                            } else if (moved && capture) {
                                vm.boneMove(pressed[0].position.x, pressed[0].position.y)
                                pressed[0].consume()
                            } else if (moved) {
                                // Выделено -> тащим слой или группу, иначе двигаем камеру
                                if (vm.hasSelection() && !vm.pathDrawing() && !vm.boneMode.value && !vm.warpTool.value && !vm.meshMode.value && !vm.perspTool.value && !vm.liquifyTool.value && vm.paintTool.value == null && vm.rasterTool.value == null) vm.onDragLayer(d.x, d.y) else vm.onPan(d.x, d.y)
                                pressed[0].consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })
                    if (pivotCapture) vm.pivotUp()
                    if (handleCapture) vm.handleUp()
                    if (capture) vm.boneUp()
                    if (multi) vm.snapCameraRotation()
                    val longPressClaimed = vm.finishCanvasGesture()
                    if (!longPressClaimed && !moved && !multi && !handleGesture && !(vm.paintToolActive() && down.type == PointerType.Touch && gs?.fingerDrawing == false)) {
                        vm.onTap(down.position.x, down.position.y, gs?.selectLayersOnCanvas != false)
                        if (maySelect) { tapUp = lastUptime; tapPoint = down.position } else tapUp = -1L
                    } else tapUp = -1L
                }
            }
        ) {}
    }
}

@Composable
private fun MarqueeOverlay(vm: MainViewModel) {
    val rect by vm.marquee.collectAsStateWithLifecycle()
    val r = rect ?: return
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        val topLeft = Offset(minOf(r[0], r[2]), minOf(r[1], r[3]))
        val size = androidx.compose.ui.geometry.Size(kotlin.math.abs(r[2] - r[0]), kotlin.math.abs(r[3] - r[1]))
        drawRect(Color(0xFF26C6DA).copy(alpha = .15f), topLeft, size)
        drawRect(Color(0xFF26C6DA), topLeft, size, style = Stroke(2.dp.toPx()))
    }
}

/** Путь pivot в координатах проекта. Canvas только в редакторе — в экспортную сцену не попадает. */
@Composable
private fun MotionPathLayer(vm: MainViewModel) {
    if (com.vibetoon.ui.theme.LocalAppSettings.current?.showMotionPath != true) return
    val id by vm.selected.collectAsStateWithLifecycle()
    val animation by vm.animation.collectAsStateWithLifecycle()
    val links by vm.links.collectAsStateWithLifecycle()
    val bones by vm.bones.collectAsStateWithLifecycle()
    val clips by vm.clips.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val props by vm.layerPropsState.collectAsStateWithLifecycle()
    val bindPose by vm.bindPose.collectAsStateWithLifecycle()
    val boneMode by vm.boneMode.collectAsStateWithLifecycle()
    val view by vm.gridView.collectAsStateWithLifecycle()
    val path = remember(id, animation, links, bones, clips, rows, props, bindPose, boneMode) { id?.let(vm::motionPathFor) }
        ?: return
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        if (view.width <= 0f || view.height <= 0f || view.canvasWidth <= 0 || view.canvasHeight <= 0) return@Canvas
        fun screen(p: com.vibetoon.domain.anim.PathPoint): Offset {
            val (sx, sy) = view.camera.toScreen(p.x, p.y, view.width, view.height, view.canvasWidth, view.canvasHeight)
            return Offset(sx, sy)
        }
        for (segment in path.segments) for ((a, b) in segment.zipWithNext()) {
            drawLine(Color.Black.copy(alpha = .55f), screen(a), screen(b), 4.dp.toPx())
            drawLine(Color(0xFF26C6DA), screen(a), screen(b), 2.dp.toPx())
        }
        for (p in path.keys) {
            drawCircle(Color.Black, 5.dp.toPx(), screen(p))
            drawCircle(Color(0xFF26C6DA), 3.dp.toPx(), screen(p))
        }
    }
}

/** Сетка только в редакторе: координаты следуют виду и не поступают в SceneBuilder/экспорт. */
@Composable
private fun CanvasGridLayer(vm: MainViewModel) {
    val view by vm.gridView.collectAsStateWithLifecycle()
    val cells = com.vibetoon.ui.theme.LocalAppSettings.current?.gridCells ?: 16
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        val color = Color.Black.copy(alpha = 0.28f)
        val width = 1.dp.toPx()
        val cam = view.camera
        if (cam.rotDeg != 0f || cam.flipX || cam.flipY) {
            // Повёрнутый/отражённый вид: линии строятся в координатах холста и переводятся камерой.
            if (view.width <= 0f || view.height <= 0f || view.canvasWidth <= 0 || view.canvasHeight <= 0) return@Canvas
            val cw = view.canvasWidth.toFloat(); val ch = view.canvasHeight.toFloat()
            val step = cw / com.vibetoon.domain.render.CanvasGrid.density(cells)
            fun pt(x: Float, y: Float): Offset { val (sx, sy) = cam.toScreen(x, y, view.width, view.height, view.canvasWidth, view.canvasHeight); return Offset(sx, sy) }
            var x = step
            while (x < cw - 0.5f) { drawLine(color, pt(x, 0f), pt(x, ch), width); x += step }
            var y = step
            while (y < ch - 0.5f) { drawLine(color, pt(0f, y), pt(cw, y), width); y += step }
            return@Canvas
        }
        val grid = com.vibetoon.domain.render.CanvasGrid.lines(view.width, view.height, view.canvasWidth, view.canvasHeight, view.camera, cells) ?: return@Canvas
        for (x in grid.vertical) drawLine(color, Offset(x, grid.top), Offset(x, grid.bottom), width)
        for (y in grid.horizontal) drawLine(color, Offset(grid.left, y), Offset(grid.right, y), width)
    }
}

/** Спринт 38: путь слоя-пути поверх холста (сплошной - выбран слой-путь, пунктир - путь выбранного слоя) и рисуемый жест. */
@Composable
private fun PathOverlayLayer(vm: MainViewModel) {
    val overlay by vm.pathOverlay.collectAsStateWithLifecycle()
    if (overlay.pts.size < 4 && overlay.draft.size < 4) return
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        val accent = Color(0xFFAB47BC)
        fun poly(p: List<Float>, closed: Boolean, color: Color, width: Float, dashed: Boolean) {
            if (p.size < 4) return
            val path = Path().apply {
                moveTo(p[0], p[1])
                for (i in 1 until p.size / 2) lineTo(p[i * 2], p[i * 2 + 1])
                if (closed) close()
            }
            drawPath(path, Color.Black.copy(alpha = 0.5f), style = Stroke(width + 2.dp.toPx()))
            drawPath(path, color, style = Stroke(width, pathEffect = if (dashed) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 6.dp.toPx())) else null))
        }
        val p = overlay.pts
        poly(p, overlay.closed, if (overlay.own) accent else accent.copy(alpha = 0.7f), (if (overlay.own) 2.5f else 1.5f).dp.toPx(), !overlay.own)
        if (p.size >= 4) {
            // начало пути (0 %) - кружок, конец (100 %) - стрелка-квадрат
            drawCircle(accent, 5.dp.toPx(), Offset(p[0], p[1]))
            drawCircle(Color.Black.copy(alpha = 0.7f), 5.dp.toPx(), Offset(p[0], p[1]), style = Stroke(1.dp.toPx()))
            if (!overlay.closed) {
                val s = 4.dp.toPx()
                drawRect(accent, Offset(p[p.size - 2] - s, p[p.size - 1] - s), androidx.compose.ui.geometry.Size(s * 2, s * 2))
            }
        }
        poly(overlay.draft, false, Color.White, 2.dp.toPx(), false)
    }
}

/** Скелет поверх холста: ромбик в суставе, линия, кружок на конце; выбранная кость оранжевая. */
@Composable
private fun BoneOverlayLayer(vm: MainViewModel) {
    val overlay by vm.boneOverlay.collectAsStateWithLifecycle()
    val colored = com.vibetoon.ui.theme.LocalAppSettings.current?.boneColors == true
    if (overlay.bones.isEmpty() && overlay.draft == null && overlay.lasso.isEmpty()) return
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        val line = 2.dp.toPx()
        val r = 6.dp.toPx()
        fun draw(hx: Float, hy: Float, tx: Float, ty: Float, color: Color) {
            drawLine(Color.Black.copy(alpha = 0.6f), Offset(hx, hy), Offset(tx, ty), strokeWidth = line + 2.dp.toPx())
            drawLine(color, Offset(hx, hy), Offset(tx, ty), strokeWidth = line)
            // ромбик в начале
            val d = Path().apply {
                moveTo(hx, hy - r * 1.3f); lineTo(hx + r * 1.3f, hy); lineTo(hx, hy + r * 1.3f); lineTo(hx - r * 1.3f, hy); close()
            }
            drawPath(d, color)
            drawPath(d, Color.Black.copy(alpha = 0.7f), style = Stroke(1.dp.toPx()))
            // кружок на конце
            drawCircle(color, r, Offset(tx, ty))
            drawCircle(Color.Black.copy(alpha = 0.7f), r, Offset(tx, ty), style = Stroke(1.dp.toPx()))
        }
        for (b in overlay.bones) {
            draw(b.hx, b.hy, b.tx, b.ty, if (b.selected) Color(0xFFFFA726) else if (colored) Color.hsv(((b.id.toLong() * 137L % 360L + 360L) % 360L).toFloat(), 0.7f, 0.95f) else Color(0xFF26C6DA))
        }
        overlay.draft?.let { draw(it[0], it[1], it[2], it[3], Color.White) }
        // лассо: ломаная контура и замыкающая линия
        val l = overlay.lasso
        if (l.size >= 4) {
            for (i in 0 until l.size / 2 - 1) drawLine(Color(0xFF42A5F5), Offset(l[i * 2], l[i * 2 + 1]), Offset(l[i * 2 + 2], l[i * 2 + 3]), strokeWidth = 3.dp.toPx())
            drawLine(Color(0xFF42A5F5).copy(alpha = 0.5f), Offset(l[l.size - 2], l[l.size - 1]), Offset(l[0], l[1]), strokeWidth = 1.5.dp.toPx())
        }
    }
}

/** Контрольные точки Warp: решётка 4x4 линиями и круглые ручки, перетаскиваются пальцем. */
@Composable
private fun WarpOverlayLayer(vm: MainViewModel) {
    val overlay by vm.warpOverlay.collectAsStateWithLifecycle()
    val p = overlay.points
    val w = overlay.width; val h = overlay.height
    if (w !in 2..33 || h !in 2..33 || p.size != w * h * 2) return
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        val line = Color(0xFFFFA726)
        fun pt(k: Int) = Offset(p[k * 2], p[k * 2 + 1])
        for (j in 0 until h) for (i in 0 until w) {
            val k = j * w + i
            if (i < w - 1) drawLine(Color.Black.copy(alpha = 0.5f), pt(k), pt(k + 1), strokeWidth = 4.dp.toPx())
            if (j < h - 1) drawLine(Color.Black.copy(alpha = 0.5f), pt(k), pt(k + w), strokeWidth = 4.dp.toPx())
        }
        for (j in 0 until h) for (i in 0 until w) {
            val k = j * w + i
            if (i < w - 1) drawLine(line, pt(k), pt(k + 1), strokeWidth = 1.5.dp.toPx())
            if (j < h - 1) drawLine(line, pt(k), pt(k + w), strokeWidth = 1.5.dp.toPx())
        }
        for (k in 0 until w * h) {
            drawCircle(Color.White, 8.dp.toPx(), pt(k))
            drawCircle(line, 6.dp.toPx(), pt(k))
            drawCircle(Color.Black.copy(alpha = 0.7f), 8.dp.toPx(), pt(k), style = Stroke(1.dp.toPx()))
        }
    }
}

/** Сетка Mesh: рёбра треугольников и ручки вершин; выбранная вершина подсвечена. */
@Composable
private fun MeshOverlayLayer(vm: MainViewModel) {
    val ov by vm.meshOverlay.collectAsStateWithLifecycle()
    val p = ov.points
    if (p.isEmpty()) return
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        // как в Clip Studio: тонкие тёмные рёбра с белой подложкой (видны на любом фоне), серые контрольные точки,
        // активная точка красная с кольцом
        val e = ov.edges
        for (i in 0 until e.size / 2) {
            val a = Offset(p[e[i * 2] * 2], p[e[i * 2] * 2 + 1])
            val b = Offset(p[e[i * 2 + 1] * 2], p[e[i * 2 + 1] * 2 + 1])
            drawLine(Color.White.copy(alpha = 0.55f), a, b, strokeWidth = 2.6.dp.toPx())
        }
        for (i in 0 until e.size / 2) {
            val a = Offset(p[e[i * 2] * 2], p[e[i * 2] * 2 + 1])
            val b = Offset(p[e[i * 2 + 1] * 2], p[e[i * 2 + 1] * 2 + 1])
            drawLine(Color(0xFF1A1A1A).copy(alpha = 0.9f), a, b, strokeWidth = 1.dp.toPx())
        }
        // точки вершин не рисуются: сеткой управляют пины (Puppet Mesh), на экране только тонкие рёбра.
        // 0.6.1: у ручной сетки («Точки и линии») точки видны: белые с тёмной обводкой, конец текущей линии - оранжевый с кольцом
        if (ov.build) {
            val r = 4.5.dp.toPx()
            for (k in 0 until p.size / 2) {
                val c = Offset(p[k * 2], p[k * 2 + 1])
                drawCircle(Color(0xFF1A1A1A), r + 1.2.dp.toPx(), c)
                drawCircle(if (k == ov.active) Color(0xFFFF8F00) else Color.White, r, c)
            }
            if (ov.active in 0 until p.size / 2) drawCircle(Color(0xFFFF8F00), r + 5.dp.toPx(), Offset(p[ov.active * 2], p[ov.active * 2 + 1]),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6.dp.toPx()))
        }
    }
}

/** 0.6.0: цвета цепочек пинов по порядку: первая зелёная (как до 0.6.0), дальше голубая, розовая, жёлтая, фиолетовая. */
private val PIN_CHAIN_COLORS = listOf(Color(0xFF2ECC71), Color(0xFF29B6F6), Color(0xFFEC407A), Color(0xFFFFCA28), Color(0xFFAB47BC))

/** Пины Puppet Mesh: зелёные точки (жёсткий - квадрат); выбранный окружён радиусом влияния. */
@Composable
private fun PinOverlayLayer(vm: MainViewModel) {
    val ov by vm.pinOverlay.collectAsStateWithLifecycle()
    val p = ov.points
    if (p.isEmpty()) return
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        val green = Color(0xFF2ECC71)
        // с 2 и более пинов прядь гнётся вдоль линии (Deform Path): рисуем сплайн через пины.
        // 0.6.0: у каждой цепочки свой путь и свой цвет (первая - зелёная, как раньше)
        val n = p.size / 2
        val chainOf = IntArray(n) { ov.chain.getOrElse(it) { 0 } }
        val order = LinkedHashMap<Int, ArrayList<Int>>()
        for (i in 0 until n) order.getOrPut(chainOf[i]) { ArrayList() }.add(i)
        val colorOf = HashMap<Int, Color>()
        for ((k, ch) in order.keys.withIndex()) colorOf[ch] = PIN_CHAIN_COLORS[k % PIN_CHAIN_COLORS.size]
        for ((ch, idx) in order) {
            if (idx.size < com.vibetoon.domain.anim.PuppetMath.PATH_MIN_PINS) continue
            val pts = FloatArray(idx.size * 2) { p[idx[it / 2] * 2 + it % 2] }
            com.vibetoon.domain.anim.PathMath.build(pts, 12)?.let { c ->
                val path = androidx.compose.ui.graphics.Path()
                for (k in 0 until c.size) if (k == 0) path.moveTo(c.x[k], c.y[k]) else path.lineTo(c.x[k], c.y[k])
                drawPath(path, Color.Black.copy(alpha = 0.45f), style = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx()))
                drawPath(path, colorOf[ch] ?: green, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            }
        }
        for (i in 0 until n) {
            val green = colorOf[chainOf[i]] ?: green
            val c = Offset(p[i * 2], p[i * 2 + 1])
            val sel = i == ov.selected
            if (sel) {
                // спринт 55: массивы оверлея читаются с проверкой границ (пины удаляются/добавляются между кадрами)
                val rad = ov.radius.getOrElse(i) { 0f }
                drawCircle(green.copy(alpha = 0.10f), rad, c)
                drawCircle(green.copy(alpha = 0.7f), rad, c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
            }
            val r = (if (sel) 11f else 8f).dp.toPx()
            if (ov.stiff.getOrElse(i) { false }) {
                drawRect(Color.White, Offset(c.x - r, c.y - r), androidx.compose.ui.geometry.Size(r * 2, r * 2))
                drawRect(green, Offset(c.x - r * 0.72f, c.y - r * 0.72f), androidx.compose.ui.geometry.Size(r * 1.44f, r * 1.44f))
            } else {
                drawCircle(Color.White, r, c)
                drawCircle(green, r * 0.72f, c)
            }
            if (sel) drawCircle(Color(0xFFFFA726), r * 1.5f, c, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
        }
    }
}

/** Круг кисти рисования под пальцем или пером: радиус в пикселях экрана (учитывает масштаб холста и слоя). */
@Composable
private fun RulerGuideLayer(vm: MainViewModel) {
    val guide by vm.rulerGuide.collectAsStateWithLifecycle()
    val mode by vm.rulerMode.collectAsStateWithLifecycle()
    val gradient by vm.gradientMode.collectAsStateWithLifecycle()
    val radial by vm.gradientRadial.collectAsStateWithLifecycle()
    if (guide.size != 4) return
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        val a = Offset(guide[0], guide[1]); val b = Offset(guide[2], guide[3])
        val radius = (b - a).getDistance()
        val color = Color(0xFFFFA726)
        if (mode == com.vibetoon.domain.paint.RulerPath.Mode.COMPASS) {
            drawCircle(color, radius, a, style = Stroke(2.dp.toPx()))
            drawLine(color.copy(alpha = .7f), a, b, strokeWidth = 1.dp.toPx())
        } else if (gradient && radial) {
            // 0.4.5: радиальный градиент - центр в точке касания, край круга под пальцем
            drawCircle(Color.Black, radius, a, style = Stroke(4.dp.toPx()))
            drawCircle(color, radius, a, style = Stroke(2.dp.toPx()))
            drawLine(color.copy(alpha = .7f), a, b, strokeWidth = 1.dp.toPx())
            drawCircle(color, 4.dp.toPx(), a)
                } else if (gradient || mode == com.vibetoon.domain.paint.RulerPath.Mode.LINE) {
            drawLine(Color.Black, a, b, strokeWidth = 4.dp.toPx())
            drawLine(color, a, b, strokeWidth = 2.dp.toPx())
        }
    }
}

/** Sprint 33: направляющие (изометрия, перспектива, эллипс) и оси симметрии - в координатах холста, только редактор. */
@Composable
private fun DrawingGuideLayer(vm: MainViewModel) {
    val g by vm.guides.collectAsStateWithLifecycle()
    val edit by vm.guideEdit.collectAsStateWithLifecycle()
    val tool by vm.paintTool.collectAsStateWithLifecycle()
    val view by vm.gridView.collectAsStateWithLifecycle()
    if (!g.active || tool == null) return
    val guideLines = remember(g, view.canvasWidth, view.canvasHeight) {
        com.vibetoon.domain.paint.DrawingGuides.overlay(g.copy(symmetry = com.vibetoon.domain.paint.DrawingGuides.Symmetry.OFF), view.canvasWidth, view.canvasHeight)
    }
    val symmetryLines = remember(g, view.canvasWidth, view.canvasHeight) {
        com.vibetoon.domain.paint.DrawingGuides.symmetryLines(g, view.canvasWidth.toFloat(), view.canvasHeight.toFloat())
    }
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        if (view.width <= 0f || view.height <= 0f || view.canvasWidth <= 0 || view.canvasHeight <= 0) return@Canvas
        fun pt(x: Float, y: Float): Offset {
            val (sx, sy) = view.camera.toScreen(x, y, view.width, view.height, view.canvasWidth, view.canvasHeight)
            return Offset(sx, sy)
        }
        fun polyline(line: FloatArray, color: Color, width: Float, effect: androidx.compose.ui.graphics.PathEffect? = null) {
            for (i in 0 until line.size / 2 - 1) drawLine(color, pt(line[i * 2], line[i * 2 + 1]), pt(line[i * 2 + 2], line[i * 2 + 3]), width, pathEffect = effect)
        }
        // 0.3.3: пикселей холста в dp экрана - замок и ручка поворота на постоянном экранном расстоянии от центра оси
        val c0 = view.camera.toCanvas(view.width / 2f, view.height / 2f, view.width, view.height, view.canvasWidth, view.canvasHeight)
        val c1 = view.camera.toCanvas(view.width / 2f + 100.dp.toPx(), view.height / 2f, view.width, view.height, view.canvasWidth, view.canvasHeight)
        val perDp = (kotlin.math.hypot(c1.first - c0.first, c1.second - c0.second) / 100f).takeIf { it.isFinite() && it > 0f } ?: 1f
        val lockR = com.vibetoon.domain.paint.DrawingGuides.LOCK_DP * perDp
        val handles = com.vibetoon.domain.paint.DrawingGuides.handles(g, lockR)
        val guideColor = Color(0xFF7C4DFF).copy(alpha = .55f)
        val symmetryColor = Color(0xFF00B8D4).copy(alpha = .9f)
        for (line in guideLines) polyline(line, guideColor, 1.dp.toPx())
        // 0.3.3: оси симметрии - пунктир (тёмная подложка видна на светлом рисунке)
        val dash = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 6.dp.toPx()))
        for (line in symmetryLines) { polyline(line, Color.Black.copy(alpha = .4f), 3.dp.toPx(), dash); polyline(line, symmetryColor, 1.5f.dp.toPx(), dash) }
        // 0.3.3: замок на оси - касание закрепляет/освобождает ось (векторный значок: дужка и корпус)
        com.vibetoon.domain.paint.DrawingGuides.lockPoint(g, lockR)?.let { lp ->
            val c = pt(lp.x, lp.y)
            val r = 13.dp.toPx()
            drawCircle(Color.Black.copy(alpha = .6f), r + 2.dp.toPx(), c)
            drawCircle(if (g.symLocked) symmetryColor else Color(0xFF37474F), r, c)
            val bw = 11.dp.toPx(); val bh = 8.dp.toPx()
            val bodyTop = c.y - bh / 2f + 2.dp.toPx()
            val sh = 4.dp.toPx()
            val shackle = androidx.compose.ui.graphics.Path().apply {
                val lx = c.x - sh; val rx = c.x + sh
                val top = bodyTop - 7.dp.toPx()
                moveTo(lx, bodyTop)
                lineTo(lx, top + sh)
                arcTo(androidx.compose.ui.geometry.Rect(lx, top, rx, top + 2 * sh), 180f, 180f, false)
                // открытый замок: правая часть дужки не доходит до корпуса
                lineTo(rx, if (g.symLocked) bodyTop else top + sh + 1.dp.toPx())
            }
            drawPath(shackle, Color.White, style = Stroke(2.dp.toPx()))
            drawRoundRect(Color.White, Offset(c.x - bw / 2f, bodyTop), androidx.compose.ui.geometry.Size(bw, bh), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx(), 2.dp.toPx()))
        }
        for ((h, p) in handles) {
            if (h == com.vibetoon.domain.paint.DrawingGuides.Handle.SYM_ROTATE) {
                // ручка поворота: кольцо со стрелкой по кругу (только в режиме правки)
                if (!edit) continue
                val c = pt(p.x, p.y)
                drawCircle(Color.Black.copy(alpha = .6f), 11.dp.toPx(), c)
                drawCircle(Color(0xFFFFB300), 9.dp.toPx(), c, style = Stroke(2.5f.dp.toPx()))
                drawCircle(Color(0xFFFFB300), 3.dp.toPx(), c)
                continue
            }
            val c = pt(p.x, p.y)
            drawCircle(Color.Black.copy(alpha = .6f), (if (edit) 10 else 6).dp.toPx(), c)
            drawCircle(if (edit) Color(0xFFFFB300) else Color.White, (if (edit) 8 else 4).dp.toPx(), c)
        }
    }
}

/**
 * 0.6.2: границы кадра анимации во время подгонки (картинка, фон, фрагмент): пока рамка трансформации [frame] выходит
 * за кадр, кадр обведён (0.8.6: сплошной линией, без пунктира), а всё за ним затемнено - видно, что попадёт в анимацию (CanvasBounds).
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCanvasBounds(view: MainViewModel.GridView, frame: FloatArray, force: Boolean = false, dim: Float = com.vibetoon.domain.render.CanvasBounds.DIM_ALPHA) {
    val q = com.vibetoon.domain.render.CanvasBounds.screenQuad(view.camera, view.width, view.height, view.canvasWidth, view.canvasHeight) ?: return
    if (!force && !com.vibetoon.domain.render.CanvasBounds.exceeds(frame, q)) return
    val border = Path().apply { moveTo(q[0], q[1]); lineTo(q[2], q[3]); lineTo(q[4], q[5]); lineTo(q[6], q[7]); close() }
    val outside = Path().apply {
        fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
        addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
        addPath(border)
    }
    // 0.8.6: без пунктира и штриховки - та же чёткая сплошная рамка и ровный серый, что у рамки камеры (ToonSquid)
    val g = com.vibetoon.domain.render.CanvasBounds.OUTSIDE_GRAY
    drawPath(outside, Color(g, g, g).copy(alpha = dim))
    val w = com.vibetoon.domain.render.CanvasBounds.FRAME_DP.dp.toPx()
    drawPath(border, Color.Black.copy(alpha = 0.55f), style = Stroke(w * 2.2f))
    drawPath(border, Color.White.copy(alpha = 0.95f), style = Stroke(w))
}

/**
 * 0.8.6: рамка камеры как в ToonSquid (CanvasBounds.cameraOverlayShown): чёткая сплошная рамка кадра камеры и равномерное
 * полупрозрачное серое затемнение всего за ней - при любом зуме, сдвиге, повороте и отражении вида. Без пунктира.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCameraFrame(view: MainViewModel.GridView, outsideAlpha: Float) {
    val q = com.vibetoon.domain.render.CanvasBounds.screenQuad(view.camera, view.width, view.height, view.canvasWidth, view.canvasHeight) ?: return
    val border = Path().apply { moveTo(q[0], q[1]); lineTo(q[2], q[3]); lineTo(q[4], q[5]); lineTo(q[6], q[7]); close() }
    if (outsideAlpha > 0f) {
        val outside = Path().apply {
            fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
            addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
            addPath(border)
        }
        val g = com.vibetoon.domain.render.CanvasBounds.OUTSIDE_GRAY
        drawPath(outside, Color(g, g, g).copy(alpha = outsideAlpha))
    }
    val w = com.vibetoon.domain.render.CanvasBounds.FRAME_DP.dp.toPx()
    drawPath(border, Color.Black.copy(alpha = 0.55f), style = Stroke(w * 2.2f))
    drawPath(border, Color.White.copy(alpha = 0.95f), style = Stroke(w))
}

/**
 * 0.8.4 → 0.8.6: постоянная рамка - только рамка камеры. Без слоя «Камера» холст чистый (ни рамки, ни затемнения);
 * с камерой - рамка и затемнение за кадром (настройки «Границы кадра» и «Затемнение за камерой»). Пока видна рамка
 * подгонки слоя или выделения, рамку рисует она (CanvasBounds.cameraOverlayShown) - затемнение не двоится.
 */
@Composable
private fun FrameBoundsLayer(vm: MainViewModel) {
    val on by vm.frameBounds.collectAsStateWithLifecycle()
    val cam by vm.hasCamera.collectAsStateWithLifecycle()
    if (!on || !cam) return
    val dimOn by vm.cameraDim.collectAsStateWithLifecycle()
    val view by vm.gridView.collectAsStateWithLifecycle()
    val box by vm.selTransform.collectAsStateWithLifecycle()
    val vecBox by vm.vecTransform.collectAsStateWithLifecycle()
    if (!com.vibetoon.domain.render.CanvasBounds.cameraOverlayShown(on, cam, box != null || vecBox != null)) return
    if (view.width <= 1f || view.canvasWidth <= 1) return
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        drawCameraFrame(view, com.vibetoon.domain.render.CanvasBounds.outsideAlpha(dimOn))
    }
}

/** Sprint 33: рамка свободной трансформации выделения - углы, середины сторон и опорная точка. */
@Composable
private fun SelectionTransformLayer(vm: MainViewModel) {
    val box by vm.selTransform.collectAsStateWithLifecycle()
    val vecBox by vm.vecTransform.collectAsStateWithLifecycle()   // спринт 36: та же рамка для векторных фигур
    val view by vm.gridView.collectAsStateWithLifecycle()   // 0.6.2: границы кадра следуют виду
    val rotLabel by vm.selRotateLabel.collectAsStateWithLifecycle()   // 0.8.2: угол при повороте за ручку
    // 0.8.4: при постоянных границах кадра рамка выделения рисует их всегда (FrameBoundsLayer на это время скрыт)
    val boundsSetting by vm.frameBounds.collectAsStateWithLifecycle()
    val boundsCam by vm.hasCamera.collectAsStateWithLifecycle()
    val boundsDim by vm.cameraDim.collectAsStateWithLifecycle()
    // 0.8.6: оверлей камеры - только при слое «Камера»; без камеры граница кадра видна лишь при выходе фрагмента за кадр
    val boundsOn = com.vibetoon.domain.render.CanvasBounds.cameraOverlayShown(boundsSetting, boundsCam)
    val p = box ?: vecBox ?: return
    if (p.size < 10) return
    // 0.8.2: ручка поворота на ножке над рамкой - та же раскладка, по которой VM ловит касание
    val knob = vm.rotateKnob(p)
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        if (boundsOn) drawCameraFrame(view, com.vibetoon.domain.render.CanvasBounds.outsideAlpha(boundsDim))
        else drawCanvasBounds(view, p)   // 0.6.2: фрагмент выходит за кадр - видно, где кадр
        val dark = Color.Black.copy(alpha = .7f)
        val accent = Color(0xFFFFB300)
        fun corner(i: Int) = Offset(p[i * 2], p[i * 2 + 1])
        if (knob != null) {
            val base = Offset(knob[0], knob[1]); val k = Offset(knob[2], knob[3])
            drawLine(dark, base, k, 4.dp.toPx()); drawLine(accent, base, k, 2.dp.toPx())
        }
        for (i in 0..3) {
            val a = corner(i); val b = corner((i + 1) % 4)
            drawLine(dark, a, b, 4.dp.toPx()); drawLine(accent, a, b, 2.dp.toPx())
            val m = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
            drawCircle(dark, 7.dp.toPx(), m); drawCircle(Color.White, 5.dp.toPx(), m)
        }
        val half = 7.dp.toPx()
        for (i in 0..3) {
            val c = corner(i)
            drawRect(dark, Offset(c.x - half - 1.dp.toPx(), c.y - half - 1.dp.toPx()), androidx.compose.ui.geometry.Size(2 * half + 2.dp.toPx(), 2 * half + 2.dp.toPx()))
            drawRect(Color.White, Offset(c.x - half, c.y - half), androidx.compose.ui.geometry.Size(2 * half, 2 * half))
        }
        val pivot = corner(4)
        drawCircle(dark, 9.dp.toPx(), pivot, style = Stroke(4.dp.toPx()))
        drawCircle(accent, 9.dp.toPx(), pivot, style = Stroke(2.dp.toPx()))
        drawLine(accent, Offset(pivot.x - 12.dp.toPx(), pivot.y), Offset(pivot.x + 12.dp.toPx(), pivot.y), 1.5f.dp.toPx())
        drawLine(accent, Offset(pivot.x, pivot.y - 12.dp.toPx()), Offset(pivot.x, pivot.y + 12.dp.toPx()), 1.5f.dp.toPx())
        if (knob != null) {
            // кнопка поворота: белый круг с круговой стрелкой (видна на любом фоне), крупнее ручек углов
            val k = Offset(knob[2], knob[3])
            val r = com.vibetoon.domain.raster.SelectionRotateKnob.DRAW_DP.dp.toPx()
            val active = rotLabel != null
            drawCircle(dark, r + 2.dp.toPx(), k)
            drawCircle(if (active) accent else Color.White, r, k)
            val ar = r * 0.55f
            val arrow = if (active) Color.White else Color(0xFF8A5A00)
            drawArc(arrow, startAngle = -60f, sweepAngle = 280f, useCenter = false, topLeft = Offset(k.x - ar, k.y - ar),
                size = androidx.compose.ui.geometry.Size(ar * 2, ar * 2), style = Stroke(2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
            // наконечник стрелки в конце дуги (угол -60° + 280° = 220°)
            val end = Math.toRadians(220.0)
            val ex = k.x + ar * kotlin.math.cos(end).toFloat(); val ey = k.y + ar * kotlin.math.sin(end).toFloat()
            val tip = androidx.compose.ui.graphics.Path().apply {
                val tx = -kotlin.math.sin(end).toFloat(); val ty = kotlin.math.cos(end).toFloat()   // касательная по ходу дуги
                val nx = kotlin.math.cos(end).toFloat(); val ny = kotlin.math.sin(end).toFloat()
                val a = 3.5f.dp.toPx()
                moveTo(ex + tx * a, ey + ty * a)
                lineTo(ex - tx * a * 0.4f + nx * a, ey - ty * a * 0.4f + ny * a)
                lineTo(ex - tx * a * 0.4f - nx * a, ey - ty * a * 0.4f - ny * a)
                close()
            }
            drawPath(tip, arrow)
        }
    }
    val text = rotLabel ?: return
    val k = knob ?: return
    val density = androidx.compose.ui.platform.LocalDensity.current
    // подпись угла рядом с кнопкой (выше неё; у верхнего края - ниже)
    val above = k[3] > with(density) { 56.dp.toPx() }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((k[2] - 28.dp.toPx()).toInt(), (k[3] + (if (above) -48 else 22).dp.toPx()).toInt()) }
            .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp)) {
            Text(text, color = Color.White, fontSize = 13.sp)
        }
    }
}

/** Панель метрик производительности (Настройки -> General): только в редакторе, не попадает в экспорт. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.PerfHudLayer(vm: MainViewModel) {
    val hud by vm.perfHud.collectAsStateWithLifecycle()
    val text = hud ?: return
    Box(
        Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF101418).copy(alpha = 0.78f)).padding(horizontal = 8.dp, vertical = 4.dp)
    ) { Text(text, color = Color(0xFFB2FF59), fontSize = 10.sp, lineHeight = 12.sp) }
}

/** Бейдж угла поворота холста: виден при ненулевом повороте; тап сбрасывает в 0°, долгий тап — поворот на 90°. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun androidx.compose.foundation.layout.BoxScope.CameraAngleBadge(vm: MainViewModel) {
    val view by vm.gridView.collectAsStateWithLifecycle()
    val rot = view.camera.rotDeg
    if (kotlin.math.abs(rot) < 0.5f) return
    val shown = ((rot % 360f) + 360f) % 360f
    // 0.7.2: бейдж встаёт ниже панелей, лежащих поверх верха холста (кнопки режима рисования, строка инструмента)
    val canvasRect = remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val bands = com.vibetoon.ui.shell.CanvasTopBands.bands
    val topDp = canvasRect.value?.let { r ->
        with(density) {
            com.vibetoon.domain.ui.AngleBadgePlacement.topPx(r.left, r.top, r.width, r.height,
                com.vibetoon.domain.ui.AngleBadgePlacement.HALF_WIDTH_DP.dp.toPx(), bands.values,
                com.vibetoon.domain.ui.AngleBadgePlacement.MIN_TOP_DP.dp.toPx(), com.vibetoon.domain.ui.AngleBadgePlacement.GAP_DP.dp.toPx(),
                com.vibetoon.domain.ui.AngleBadgePlacement.HEIGHT_DP.dp.toPx()).toDp()
        }
    } ?: com.vibetoon.domain.ui.AngleBadgePlacement.MIN_TOP_DP.dp
    Box(Modifier.matchParentSize().then(Modifier.onGloballyPositioned { c -> canvasRect.value = c.boundsInRoot() }))
    Box(
        modifier = Modifier.align(Alignment.TopCenter).padding(top = topDp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF20242B).copy(alpha = 0.85f))
            .combinedClickable(onClick = { vm.resetCameraRotation() }, onLongClick = { vm.rotateCamera90() })
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text("${shown.toInt()}°", color = Color.White, fontSize = 13.sp)
    }
}

/** 0.3.9: размеры ручек рамки (dp) - общие для оверлея и попадания пальцем. */
private const val HANDLE_HIT_DP = 24f
private const val HANDLE_ROTATE_DP = 30f
private const val HANDLE_MIN_EDGE_DP = 44f

/**
 * 0.3.9: рамка выделенного слоя с ручками - углы (масштаб; цепочка пропорций - равномерно), середины сторон (одна ось)
 * и круглая ручка поворота над верхней стороной. Перерисовывается при смене вида, кадра и правке слоя (инспектор).
 */
@Composable
private fun LayerHandlesLayer(vm: MainViewModel) {
    val st = com.vibetoon.ui.theme.LocalAppSettings.current
    if (st?.transformHandles == false) return
    val playing by vm.playing.collectAsStateWithLifecycle()
    if (playing) return
    val id by vm.selected.collectAsStateWithLifecycle()
    val inspector by vm.inspector.collectAsStateWithLifecycle()
    val view by vm.gridView.collectAsStateWithLifecycle()
    val frameBoundsSetting by vm.frameBounds.collectAsStateWithLifecycle()
    val frameBoundsCam by vm.hasCamera.collectAsStateWithLifecycle()
    // 0.8.4/0.8.6: постоянная рамка камеры уже затемняет за кадром (без камеры её нет - граница при выходе за кадр)
    val frameBoundsOn = com.vibetoon.domain.render.CanvasBounds.cameraOverlayShown(frameBoundsSetting, frameBoundsCam)
    val frame by vm.frame.collectAsStateWithLifecycle()
    val paintTool by vm.paintTool.collectAsStateWithLifecycle()
    val rasterTool by vm.rasterTool.collectAsStateWithLifecycle()
    val boneMode by vm.boneMode.collectAsStateWithLifecycle()
    val warpTool by vm.warpTool.collectAsStateWithLifecycle()
    val label by vm.handleLabel.collectAsStateWithLifecycle()
    // 0.6.0: рамка по рисунку - перерисовка, когда посчитаны границы нарисованного или переключена настройка
    val boxGen = vm.handleFrameGen.collectAsStateWithLifecycle().value
    val byDrawing = st?.transformFrameByDrawing
    if (id == null || inspector == null || paintTool != null || rasterTool != null || boneMode || warpTool) return
    if (boxGen < 0 || byDrawing == null && st != null) return   // значения прочитаны - рамка подписана на них
    if (view.width <= 0f || frame < 0) return
    val f = vm.layerHandleFrame() ?: return
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        if (!frameBoundsOn) drawCanvasBounds(view, f)   // 0.6.2: картинка или фон больше кадра - граница кадра видна при подгонке
        val corners = f.copyOf(8)
        val hs = com.vibetoon.domain.ui.LayerHandles.handles(corners, HANDLE_ROTATE_DP.dp.toPx(), HANDLE_MIN_EDGE_DP.dp.toPx())
        val shadow = Color.Black.copy(alpha = 0.5f)
        val accent = Color(0xFF3B82F6)
        val frameStroke = 1.dp.toPx()
        for (i in 0..3) {
            val a = Offset(corners[i * 2], corners[i * 2 + 1]); val b = Offset(corners[(i + 1) % 4 * 2], corners[(i + 1) % 4 * 2 + 1])
            drawLine(shadow, a, b, frameStroke + 1.5.dp.toPx())
            drawLine(accent, a, b, frameStroke)
        }
        val rot = hs.firstOrNull { it.kind == com.vibetoon.domain.ui.LayerHandles.Kind.ROTATE }
        if (rot != null) {
            val top = Offset((corners[0] + corners[2]) / 2f, (corners[1] + corners[3]) / 2f)
            drawLine(shadow, top, Offset(rot.x, rot.y), 2.5.dp.toPx())
            drawLine(accent, top, Offset(rot.x, rot.y), 1.dp.toPx())
        }
        val half = 5.dp.toPx()
        for (h in hs) {
            val c = Offset(h.x, h.y)
            when (h.kind) {
                com.vibetoon.domain.ui.LayerHandles.Kind.ROTATE -> {
                    drawCircle(shadow, radius = half + 2.dp.toPx(), center = c)
                    drawCircle(Color.White, radius = half + 0.5.dp.toPx(), center = c)
                    drawCircle(accent, radius = half - 1.dp.toPx(), center = c, style = Stroke(1.5.dp.toPx()))
                }
                com.vibetoon.domain.ui.LayerHandles.Kind.CORNER -> {
                    drawRect(shadow, topLeft = c - Offset(half + 1.dp.toPx(), half + 1.dp.toPx()), size = androidx.compose.ui.geometry.Size((half + 1.dp.toPx()) * 2, (half + 1.dp.toPx()) * 2))
                    drawRect(Color.White, topLeft = c - Offset(half, half), size = androidx.compose.ui.geometry.Size(half * 2, half * 2))
                    drawRect(accent, topLeft = c - Offset(half, half), size = androidx.compose.ui.geometry.Size(half * 2, half * 2), style = Stroke(1.5.dp.toPx()))
                }
                else -> {
                    val r = half * 0.8f
                    drawCircle(shadow, radius = r + 1.5.dp.toPx(), center = c)
                    drawCircle(Color.White, radius = r, center = c)
                    drawCircle(accent, radius = r, center = c, style = Stroke(1.5.dp.toPx()))
                }
            }
        }
    }
    val text = label ?: return
    Box(Modifier.fillMaxSize().padding(top = 12.dp), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.background(Color.Black.copy(alpha = 0.6f), androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 4.dp)) {
            Text(text, color = Color.White, fontSize = 13.sp)
        }
    }
}

/** Маркер пивота выделенного узла: перетаскивается пальцем/пером, снап к центру и углам рамки. */
@Composable
private fun PivotOverlay(vm: MainViewModel) {
    val id by vm.selected.collectAsStateWithLifecycle()
    val inspector by vm.inspector.collectAsStateWithLifecycle()
    val playing by vm.playing.collectAsStateWithLifecycle()
    val view by vm.gridView.collectAsStateWithLifecycle()   // перерисовка при сдвиге/повороте вида
    val frame by vm.frame.collectAsStateWithLifecycle()
    val paintTool by vm.paintTool.collectAsStateWithLifecycle()
    val rasterTool by vm.rasterTool.collectAsStateWithLifecycle()
    val boneMode by vm.boneMode.collectAsStateWithLifecycle()
    val warpTool by vm.warpTool.collectAsStateWithLifecycle()
    // 0.7.0: любая правка сцены (ширина/высота/фигура пути, положение) - прицел сразу на новом месте объекта
    val sceneRev by vm.sceneRev.collectAsStateWithLifecycle()
    // спринт 55: во время Play - выход ДО чтения кадра: иначе оверлей подписан на кадр и перекомпонуется 24-60 раз в секунду впустую
    if (playing) return
    val sel = id ?: return
    if (paintTool != null || rasterTool != null || boneMode || warpTool) return
    val info = inspector ?: return
    if (view.width <= 0f || frame < 0 || sceneRev < 0) return
    val p = vm.pivotScreen(sel) ?: return
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        val c = Offset(p.first, p.second)
        // Центр задаётся явно: без center drawCircle рисует в центре Canvas (то есть экрана), и раньше кольцо с точкой
        // «отрывалось» от крестика пивота и висело посреди холста.
        val shadow = Color.Black.copy(alpha = 0.45f)
        val col = Color(0xFFFFC107)
        val arm = 14.dp.toPx()
        drawCircle(shadow, radius = 9.dp.toPx(), center = c, style = Stroke(3.5.dp.toPx()))
        drawLine(shadow, c + Offset(-arm, 0f), c + Offset(arm, 0f), 3.dp.toPx())
        drawLine(shadow, c + Offset(0f, -arm), c + Offset(0f, arm), 3.dp.toPx())
        drawCircle(col, radius = 9.dp.toPx(), center = c, style = Stroke(2.dp.toPx()))
        drawCircle(col, radius = 2.5.dp.toPx(), center = c)
        drawLine(col, c + Offset(-arm, 0f), c + Offset(arm, 0f), 1.5.dp.toPx())
        drawLine(col, c + Offset(0f, -arm), c + Offset(0f, arm), 1.5.dp.toPx())
    }
}

/** Stylus sprint: индикатор нажима (кривая и точка текущего нажима) в углу холста, пока рисуют пером. */
@Composable
private fun PressureHudLayer(vm: MainViewModel) {
    val st = com.vibetoon.ui.theme.LocalAppSettings.current ?: return
    if (!st.pressureHud) return
    val live by vm.livePressure.collectAsStateWithLifecycle()
    val curve = remember(st.pressureCurve) { com.vibetoon.domain.input.PressureCurve.decode(st.pressureCurve) }
    val v = live ?: return
    // спринт 44: индикатор - в верхнем углу со стороны, противоположной рисующей руке и панели слоёв (у правши
    // правая рука и выдвижная панель закрывали правый угол); режим левши - зеркально
    val atStart = com.vibetoon.domain.input.EditorInputPolicy.hudAtStart(st.leftHanded)
    Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = if (atStart) Alignment.TopStart else Alignment.TopEnd) {
        com.vibetoon.ui.shell.PressureCurveGraph(curve, v[0], Modifier.width(88.dp).heightIn(min = 62.dp, max = 62.dp))
    }
}

@Composable
private fun PaintCursorLayer(vm: MainViewModel) {
    if (!com.vibetoon.domain.input.EditorInputPolicy.showCursor(com.vibetoon.ui.theme.LocalAppSettings.current?.cursorEnabled != false)) return
    // 0.4.8 (плавность линии): положение кружка читается в фазе рисования - во время штриха перерисовывается только
    // Canvas, без перекомпоновки (раньше каждая новая точка перекомпоновывала слой)
    val c = vm.paintCursor.collectAsStateWithLifecycle()
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        val b = c.value ?: return@Canvas
        drawCircle(Color.Black.copy(alpha = 0.5f), b[2], Offset(b[0], b[1]), style = androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx()))
        drawCircle(Color.White, b[2], Offset(b[0], b[1]), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
    }
}

/**
 * 0.4.8: контур векторной фигуры (прямая, прямоугольник, эллипс, «Путь») во время жеста - поверх холста, раз в кадр
 * экрана; чтение в фазе рисования (без перекомпоновки). Концы прямой и углы рамки отмечены точками-ручками.
 */
@Composable
private fun VecRubberLayer(vm: MainViewModel) {
    val r = vm.vecRubber.collectAsStateWithLifecycle()
    val path = remember { androidx.compose.ui.graphics.Path() }
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        val v = r.value ?: return@Canvas
        val n = v.pts.size / 2
        if (n < 2) return@Canvas
        path.reset()
        path.moveTo(v.pts[0], v.pts[1])
        for (i in 1 until n) path.lineTo(v.pts[i * 2], v.pts[i * 2 + 1])
        if (v.closed) path.close()
        val color = Color(v.color.toInt())
        if (v.fill != 0L) drawPath(path, Color(v.fill.toInt()))
        drawPath(path, Color.White.copy(alpha = 0.6f), style = androidx.compose.ui.graphics.drawscope.Stroke(v.widthPx + 2.dp.toPx(),
            cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawPath(path, color, style = androidx.compose.ui.graphics.drawscope.Stroke(v.widthPx,
            cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        if (n <= 4) {
            val hr = 4.dp.toPx()
            for (i in 0 until n) {
                drawCircle(Color.White, hr, Offset(v.pts[i * 2], v.pts[i * 2 + 1]))
                drawCircle(Color(0xFF1E88E5), hr, Offset(v.pts[i * 2], v.pts[i * 2 + 1]), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
            }
        }
    }
}

/** Круг кисти по вершинам: рисуется под пальцем, радиус в экранных пикселях (уже учитывает зум холста). */
@Composable
private fun BrushCircleLayer(vm: MainViewModel) {
    val cursorOn = com.vibetoon.domain.input.EditorInputPolicy.showCursor(com.vibetoon.ui.theme.LocalAppSettings.current?.cursorEnabled != false)
    val c = vm.brushCircle.collectAsStateWithLifecycle()   // 0.4.8: чтение в фазе рисования
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        val b = c.value ?: return@Canvas
        // 0.6.0: показ радиуса при смене размера (4-й элемент = 1) виден всегда, круг под пальцем - по настройке курсора
        if (b.size < 3 || (!cursorOn && b.size < 4)) return@Canvas
        drawCircle(Color.Black.copy(alpha = 0.5f), b[2], Offset(b[0], b[1]), style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
        drawCircle(Color.White, b[2], Offset(b[0], b[1]), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
    }
}

/**
 * Спринт 62: кружок размера кисти в середине видимой области холста, пока меняется размер (поле «Размер», шаги ‹ ›,
 * клавиши [ ]). Контур уже в экранных координатах с учётом зума, поворота/отражения холста и слоя (BrushSizePreview);
 * касаний не принимает и исчезает сразу после отпускания поля - следов на холсте не остаётся.
 */
@Composable
private fun BrushSizePreviewLayer(vm: MainViewModel) {
    val pts by vm.sizePreview.collectAsStateWithLifecycle()
    val p = pts ?: return
    if (p.size < 6) return
    // 0.4.4: под кружком - число: размер кисти/ластика в пикселях рисунка
    val tool by vm.paintTool.collectAsStateWithLifecycle()
    val brushNow by vm.brush.collectAsStateWithLifecycle()
    val eraserNow by vm.eraser.collectAsStateWithLifecycle()
    val sizeNow = if (tool == MainViewModel.PaintTool.ERASER) eraserNow.size else brushNow.size
    val label = com.vibetoon.domain.paint.BrushSizePreview.label(sizeNow)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        com.vibetoon.domain.paint.BrushSizePreview.labelAnchor(p)?.let { (lx, ly) ->
            val layout = measurer.measure(label, androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 13.sp))
            val tl = Offset(lx - layout.size.width / 2f, (ly + 6.dp.toPx()).coerceAtMost(size.height - layout.size.height - 2f))
            drawRoundRect(Color.Black.copy(alpha = 0.55f), tl - Offset(6.dp.toPx(), 2.dp.toPx()),
                androidx.compose.ui.geometry.Size(layout.size.width + 12.dp.toPx(), layout.size.height + 4.dp.toPx()),
                androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()))
            drawText(layout, topLeft = tl)
        }
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(p[0], p[1])
            var i = 2
            while (i + 1 < p.size) { lineTo(p[i], p[i + 1]); i += 2 }
            close()
        }
        drawPath(path, Color.Black.copy(alpha = 0.55f), style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
        drawPath(path, Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
        var cx = 0f; var cy = 0f
        for (k in 0 until p.size / 2) { cx += p[k * 2]; cy += p[k * 2 + 1] }
        val c = Offset(cx / (p.size / 2), cy / (p.size / 2))
        drawCircle(Color.Black.copy(alpha = 0.55f), 2.5.dp.toPx(), c)
        drawCircle(Color.White, 1.5.dp.toPx(), c)
    }
}

/** Perspective: четыре угла и четыре ручки сторон; боковые перемещают оба угла. */
@Composable
private fun PerspOverlayLayer(vm: MainViewModel) {
    val p by vm.perspOverlay.collectAsStateWithLifecycle()
    if (p.size < 8) return
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        val line = Color(0xFFAB47BC)
        for (k in 0 until 4) {
            val a = Offset(p[k * 2], p[k * 2 + 1])
            val n = (k + 1) % 4
            val b = Offset(p[n * 2], p[n * 2 + 1])
            drawLine(Color.Black.copy(alpha = 0.5f), a, b, strokeWidth = 4.dp.toPx())
            drawLine(line, a, b, strokeWidth = 1.5.dp.toPx())
        }
        for (k in 0 until minOf(8, p.size / 2)) {
            val c = Offset(p[k * 2], p[k * 2 + 1])
            drawCircle(Color.White, 10.dp.toPx(), c)
            drawCircle(line, 7.dp.toPx(), c)
        }
    }
}


/**
 * Спринт 63: окно «Проект не сохранён» при выходе. Повторить - ещё одна попытка; Копия .tsproj - последнее удачное
 * сохранение в выбранный файл (окно остаётся открытым); Выйти без последних правок - проект остаётся как на диске.
 */
@Composable
private fun SaveRecoveryDialog(vm: MainViewModel) {
    val cause by vm.closeBlocked.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) vm.exportProjectBackup(uri, ctx)
    }
    val c = cause ?: return
    val options = com.vibetoon.domain.project.SaveRecovery.options(c)
    var confirmDiscard by remember(c) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = vm::dismissCloseBlocked,
        title = { Text(if (confirmDiscard) "Выйти без последних правок?" else "Проект не сохранён") },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (confirmDiscard) Text("Несохранённые правки будут потеряны. Проект откроется таким, каким был при последнем сохранении.", fontSize = 14.sp)
                else {
                    Text(com.vibetoon.domain.project.SaveRecovery.message(c), fontSize = 14.sp)
                    Text("Сохраните копию .tsproj, чтобы не потерять проект. Последние правки, которые не удалось сохранить, в копию не войдут.", fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                if (confirmDiscard) {
                    TextButton(vm::discardAndClose) { Text("Выйти без правок") }
                    TextButton({ confirmDiscard = false }) { Text("Назад") }
                } else {
                    if (com.vibetoon.domain.project.SaveRecovery.Option.RETRY in options) TextButton(vm::retryClose) { Text("Повторить сохранение") }
                    if (com.vibetoon.domain.project.SaveRecovery.Option.BACKUP in options) TextButton({ backup.launch("${vm.projectName.value.ifBlank { "VibeToon" }}.tsproj") }) { Text("Сохранить копию .tsproj") }
                    if (com.vibetoon.domain.project.SaveRecovery.Option.DISCARD in options) TextButton({ confirmDiscard = true }) { Text("Выйти без последних правок") }
                    TextButton(vm::dismissCloseBlocked) { Text("Остаться в проекте") }
                }
            }
        }
    )
}
