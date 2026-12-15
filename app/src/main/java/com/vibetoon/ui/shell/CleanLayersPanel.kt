package com.vibetoon.ui.shell

import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.FormatColorReset
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Polyline
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibetoon.domain.ui.CleanLayersSpec
import com.vibetoon.ui.MainViewModel
import com.vibetoon.ui.i18n.L
import com.vibetoon.ui.i18n.Text
import com.vibetoon.ui.thumbnailChecker

/**
 * 0.4.1: «Слои» в рисовании поверх чистого холста ([CleanLayersSpec]) - как в ibisPaint: крупные строки с миниатюрой,
 * именем и типом простыми словами, глазом и непрозрачностью; внизу - непрозрачность выбранного слоя (ползунок, «−/+»)
 * и крупные действия с подписями. Сверху одна большая кнопка «Слой для рисования» и «Ещё» (покадровая анимация, папка).
 * Список ленивый (LazyColumn): в проектах на десятки слоёв строятся только видимые строки; миниатюры - общий кэш
 * [MainViewModel.thumbs] (48 px), запрос - только для показанных строк.
 *
 * 0.4.3: строка перетаскивается за ручку ≡ (как в обычной панели слоёв: бросок на слой - на его место, на папку - внутрь,
 * через [MainViewModel.dropLayer] с Undo); палец у верхнего или нижнего края списка - список прокручивается сам
 * ([com.vibetoon.domain.input.EdgeAutoScroll]), строка остаётся под пальцем. Новый слой (рисунок, вектор, покадровый,
 * папка) встаёт прямо над выбранным ([CleanLayersSpec.addAbove]), список доезжает до него - он не теряется вне экрана.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun CleanLayersPanel(vm: MainViewModel, tablet: Boolean) {
    val rows by vm.rows.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()
    val lprops by vm.layerPropsState.collectAsStateWithLifecycle()
    val cellMap by vm.cellMap.collectAsStateWithLifecycle()
    val playing by vm.playing.collectAsStateWithLifecycle()
    // 0.4.8: звуковые дорожки в этой же панели (начало - из плашек, кадр - для «Начать с текущего кадра»)
    val audio by vm.audioTracks.collectAsStateWithLifecycle()
    val clips by vm.clips.collectAsStateWithLifecycle()
    val anim by vm.animation.collectAsStateWithLifecycle()
    val fps = anim.settings.fps
    var more by remember { mutableStateOf(false) }
    // 0.4.7: вставка PNG/JPEG в режиме рисования - новый слой над выбранным или референс под ним
    // 0.4.7: переживают пересоздание Activity, пока открыт системный выбор файла
    var pendingImage by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<CleanLayersSpec.Add?>(null) }
    var pendingNear by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Int?>(null) }
    val pickImage = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        val place = pendingImage?.let { CleanLayersSpec.placement(it) }
        if (uri != null && place != null) vm.insertImageLayer(uri, pendingNear, place.below, place.opacity)
        pendingImage = null
    }
    // 0.4.5: переименование слоя долгим нажатием на строку
    var renameFor by remember { mutableStateOf<Int?>(null) }
    val rowTaps = remember { com.vibetoon.domain.ui.RowTapGate() }
    val renameLabel = L("Переименовать слой")
    renameFor?.let { rid ->
        // 0.5.3: поле в фокусе, имя выделено целиком (TextRange(0, len)) - новое имя набирается сразу поверх старого
        val current = vm.layerNameOrNull(rid)
        var nm by remember(rid) {
            val (text, sel) = CleanLayersSpec.renameStart(current)
            mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(text, androidx.compose.ui.text.TextRange(sel.first, sel.last + 1)))
        }
        val focus = remember(rid) { androidx.compose.ui.focus.FocusRequester() }
        val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
        LaunchedEffect(rid) {
            androidx.compose.runtime.withFrameNanos { }   // окно диалога уже на экране
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
        val ok = CleanLayersSpec.renamed(nm.text, current) != null
        com.vibetoon.ui.motion.AlertDialog(
            onDismissRequest = { renameFor = null },
            title = { Text("Имя слоя") },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = nm, onValueChange = { nm = if (it.text.length <= CleanLayersSpec.MAX_NAME) it else it.copy(text = it.text.take(CleanLayersSpec.MAX_NAME)) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).coachTarget("clean:rename"),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { if (ok) vm.renameLayer(rid, nm.text); renameFor = null })
                )
            },
            confirmButton = { androidx.compose.material3.TextButton({ vm.renameLayer(rid, nm.text); renameFor = null }, enabled = ok) { Text("Готово") } },
            dismissButton = { androidx.compose.material3.TextButton({ renameFor = null }) { Text("Отмена") } }
        )
    }
    val rowDp = CleanLayersSpec.rowDp(tablet)
    val thumbDp = CleanLayersSpec.thumbDp(tablet)
    val selected = selection.singleOrNull() ?: selection.firstOrNull()
    val listState = rememberLazyListState()
    // 0.4.3: перетаскивание за ≡ - состояние жеста (строка едет за пальцем через graphicsLayer, без пересборки списка)
    var dragId by remember { mutableStateOf<Int?>(null) }
    var dragDy by remember { mutableFloatStateOf(0f) }
    var dragStart by remember { mutableIntStateOf(-1) }
    val dragScope = rememberCoroutineScope()
    val rowsNow = rememberUpdatedState(rows)
    val density = LocalDensity.current
    val stepPx = with(density) { (rowDp + CleanLayersSpec.ROW_GAP_DP).dp.toPx() }
    val edgePx = with(density) { CleanLayersSpec.DRAG_EDGE_DP.dp.toPx() }
    val maxStepPx = with(density) { CleanLayersSpec.DRAG_STEP_DP.dp.toPx() }
    val dropIndex by remember { derivedStateOf {
        if (dragId == null) -1 else com.vibetoon.domain.input.EdgeAutoScroll.targetIndex(dragStart, dragDy, stepPx, rowsNow.value.size)
    } }
    // 0.4.3: выбранный слой (в том числе только что добавленный) всегда в видимой части списка
    LaunchedEffect(selected, rows.size) {
        val idx = rows.indexOfFirst { it.layer.id == selected }
        if (idx < 0 || dragId != null) return@LaunchedEffect
        val info = listState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == idx }
        if (CleanLayersSpec.needsScroll(item?.offset, item?.size ?: 0, info.viewportStartOffset, info.viewportEndOffset)) listState.animateScrollToItem(idx)
    }
    Column(Modifier.fillMaxSize()) {
        // ---- заголовок: «Слои», большая кнопка добавления и «Ещё»
        Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 2.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Слои", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Button(
                onClick = { vm.addPaintLayer(CleanLayersSpec.addAbove(selected, rows.map { it.layer.id })) }, enabled = !playing,
                modifier = Modifier.height(CleanLayersSpec.BUTTON_DP.dp).coachTarget("clean:addlayer")
            ) {
                Icon(Icons.Default.Add, null, Modifier.size(20.dp))
                Text(CleanLayersSpec.addTitle(CleanLayersSpec.Add.DRAWING), fontSize = 14.sp, maxLines = 1, softWrap = false,
                    modifier = Modifier.padding(start = 4.dp))
            }
            Box {
                IconButton(onClick = { more = true }, enabled = !playing, modifier = Modifier.size(CleanLayersSpec.BUTTON_DP.dp).coachTarget("clean:layersmore")) {
                    Icon(Icons.Default.MoreVert, L("Ещё"))
                }
                DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                    for (a in CleanLayersSpec.ADD) DropdownMenuItem(
                        leadingIcon = { Icon(addIcon(a), null) },
                        text = {
                            Column {
                                Text(CleanLayersSpec.addTitle(a), fontSize = 14.sp)
                                Text(CleanLayersSpec.addHint(a), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                            }
                        },
                        onClick = {
                            more = false
                            val above = CleanLayersSpec.addAbove(selected, rows.map { it.layer.id })
                            when (a) {
                                CleanLayersSpec.Add.DRAWING -> vm.addPaintLayer(above)
                                CleanLayersSpec.Add.VECTOR -> vm.addVectorLayer(above)
                                CleanLayersSpec.Add.FRAMES -> vm.addAnimationLayer(above)
                                CleanLayersSpec.Add.FOLDER -> vm.addEmptyGroup(above)
                                CleanLayersSpec.Add.IMAGE, CleanLayersSpec.Add.REFERENCE -> {
                                    pendingImage = a; pendingNear = above
                                    pickImage.launch(CleanLayersSpec.IMAGE_TYPES)
                                }
                            }
                        }
                    )
                }
            }
        }
        // 0.4.1: в низком окне (телефон в альбомной) управление выбранным слоем - справа от списка, иначе под ним
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val side = CleanLayersSpec.sideBySide(maxHeight.value + CleanLayersSpec.HEADER_DP, tablet)
            val list: @Composable (Modifier) -> Unit = { listModifier ->
            // ---- список: большие строки-карточки
            if (rows.isEmpty()) Text("Слоёв пока нет: нажмите «Слой для рисования»", fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(12.dp))
            LazyColumn(listModifier, state = listState, verticalArrangement = Arrangement.spacedBy(CleanLayersSpec.ROW_GAP_DP.dp)) {
                itemsIndexed(rows, key = { _, it -> it.layer.id }) { index, r ->
                    val l = r.layer
                    val sel = l.id in selection
                    val isDrag = dragId == l.id
                    val isDrop = dragId != null && !isDrag && index == dropIndex
                    val p = lprops[l.id]
                    val visible = p?.visible != false
                    val locked = p?.locked == true
                    val badges = CleanLayersSpec.badges(p?.alphaLock == true, p?.clip == true, p?.blend ?: "norm")
                    val type = CleanLayersSpec.friendlyType(vm.layerType(l.id), cellMap.containsKey(l.id))
                    Row(
                        Modifier.zIndex(if (isDrag) 1f else 0f)
                            .graphicsLayer { translationY = if (isDrag) dragDy else 0f; alpha = if (isDrag) 0.8f else 1f }
                            .fillMaxWidth().height(rowDp.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .then(if (sel || isDrop) Modifier.border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = if (isDrop) 0.6f else 1f), RoundedCornerShape(10.dp)) else Modifier)
                            // 0.4.5: долгое нажатие на строку - окно «Имя слоя» (переименование с Undo/Redo)
                            .combinedClickable(
                                onClick = {
                                    // 0.8.5: двойной тап по строке - «Имя слоя», как на таймлайне (RowTapGate); обычный тап - сразу
                                    val t = if (playing) null else rowTaps.onTap(l.id, android.os.SystemClock.uptimeMillis(), willToggle = r.isGroup && sel)
                                    if (t != null && t.double) { if (t.revertToggle) vm.toggleGroup(l.id); renameFor = l.id }
                                    else if (r.isGroup && sel) vm.toggleGroup(l.id) else vm.selectLayer(l.id)
                                },
                                onLongClick = { rowTaps.reset(); if (!playing) renameFor = l.id },
                                onLongClickLabel = renameLabel
                            )
                            .padding(start = (6 + 12 * r.depth).dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 0.4.2: слой с обтравкой - стрелка «↳» к слою под ним (как в ibisPaint)
                        if (p?.clip == true) Icon(Icons.Default.SubdirectoryArrowRight, L("Обтравочная маска"), Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary)
                        Box(
                            Modifier.size(thumbDp.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surface)
                                .thumbnailChecker(true),
                            contentAlignment = Alignment.Center
                        ) {
                            val thumb = vm.thumbs[l.id]
                            if (!r.isGroup && thumb == null) LaunchedEffect(l.id) {
                                var tries = 0
                                while (vm.thumbs[l.id] == null && tries < 20) { vm.requestThumb(l.id); kotlinx.coroutines.delay(800); tries++ }
                            }
                            if (thumb != null) Image(thumb, L(type), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                            else Icon(if (r.isGroup) Icons.Default.Folder else Icons.Default.Layers, L(type), Modifier.size(22.dp))
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                            Text(l.name, fontSize = 14.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            // тип и значки (α - замок прозрачности, ◐ - режим наложения) + название режима, если он не «Обычный»
                            val blendKey = p?.blend ?: "norm"
                            val sub = (if (blendKey != "norm") L(type) + " · " + L(CleanLayersSpec.blendTitle(blendKey)) else L(type)) + (if (badges.isNotEmpty()) "  $badges" else "")
                            androidx.compose.material3.Text(sub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                        Text(CleanLayersSpec.percent(p?.opacity ?: 1f), fontSize = 13.sp, maxLines = 1, softWrap = false)
                        // 0.4.2: замок слоя прямо на строке (закрытый слой не рисуется и не двигается)
                        IconButton(onClick = { vm.toggleLocked(l.id) }, modifier = Modifier.size(CleanLayersSpec.BUTTON_DP.dp)) {
                            Icon(if (locked) Icons.Default.Lock else Icons.Default.LockOpen, L("Замок слоя"), Modifier.size(20.dp),
                                tint = if (locked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                        }
                        IconButton(onClick = { vm.toggleVisible(l.id) }, modifier = Modifier.size(CleanLayersSpec.BUTTON_DP.dp)) {
                            Icon(if (visible) Icons.Default.Visibility else Icons.Default.VisibilityOff, L("Видимость"),
                                tint = if (visible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                        }
                        // 0.4.3: ручка ≡ - перетаскивание слоя вверх/вниз (касание забирается сразу: строка не выделяется)
                        val dragDesc = L("Перетащить слой")
                        if (!playing) Box(
                            Modifier.width(CleanLayersSpec.HANDLE_DP.dp).fillMaxHeight().semantics { contentDescription = dragDesc }
                                .then(if (index == 0) Modifier.coachTarget("clean:drag") else Modifier)
                                .pointerInput(l.id) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        down.consume()
                                        val list = rowsNow.value
                                        val start = list.indexOfFirst { it.layer.id == l.id }
                                        if (start < 0) return@awaitEachGesture
                                        dragId = l.id; dragDy = 0f; dragStart = start
                                        val rowTop = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == start }?.offset?.toFloat() ?: 0f
                                        val downY = down.position.y
                                        var scrolled = 0f
                                        // палец у края окна списка - список едет сам, строка остаётся под пальцем
                                        val auto = dragScope.launch {
                                            while (true) {
                                                kotlinx.coroutines.delay(16)
                                                val pos = rowTop + downY + dragDy - scrolled
                                                val v = com.vibetoon.domain.input.EdgeAutoScroll.velocity(pos, listState.layoutInfo.viewportSize.height, edgePx, maxStepPx,
                                                    listState.canScrollBackward, listState.canScrollForward)
                                                if (v != 0f) {
                                                    val used = listState.scrollBy(v)
                                                    if (used != 0f) { scrolled += used; dragDy += used }
                                                }
                                            }
                                        }
                                        val lifted = try { drag(down.id) { ch -> dragDy += ch.positionChange().y; ch.consume() } } finally { auto.cancel() }
                                        val t = com.vibetoon.domain.input.EdgeAutoScroll.targetIndex(start, dragDy, stepPx, list.size)
                                        val target = list.getOrNull(t)?.layer?.id
                                        dragId = null; dragDy = 0f; dragStart = -1
                                        if (lifted && t != start && target != null && target != l.id) vm.dropLayer(l.id, target)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) { androidx.compose.material3.Text("≡", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)) }
                    }
                }
                // 0.4.8: звуковые дорожки - под слоями, раздел «Звук» (нота, имя, начало и длина, «Без звука», меню ⋮)
                if (audio.isNotEmpty()) item(key = "audio-header") {
                    Text("Звук", fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
                }
                itemsIndexed(audio, key = { _, a -> "audio-${a.id}" }) { index, a ->
                    AudioRow(vm, a, index, audio.size, a.id in selection, clips[a.id]?.start ?: 0, fps, -1, rowDp, thumbDp, !playing)   // 0.4.9: кадр - в меню ⋮ (панель не перестраивается каждый кадр Play)
                }
            }
            }
            val controls: @Composable (Modifier) -> Unit = { controlsModifier ->
                Column(controlsModifier) {
                // ---- выбранный слой: непрозрачность и действия
                val selRow = rows.firstOrNull { it.layer.id == selected }
                if (selected != null && selRow != null) {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    val op = lprops[selected]?.opacity ?: 1f
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(CleanLayersSpec.percent(op), fontSize = 13.sp, modifier = Modifier.width(44.dp), maxLines = 1, softWrap = false)
                        RoundStep(Icons.Default.Remove, "Меньше") { vm.updateLayerProps(selected) { it.copy(opacity = CleanLayersSpec.opacityStep(it.opacity, -1)) } }
                        Slider(value = op.coerceIn(0f, 1f), onValueChange = { v -> vm.updateLayerProps(selected) { it.copy(opacity = v) } },
                            modifier = Modifier.weight(1f).padding(horizontal = 4.dp))
                        RoundStep(Icons.Default.Add, "Больше") { vm.updateLayerProps(selected) { it.copy(opacity = CleanLayersSpec.opacityStep(it.opacity, 1)) } }
                    }
                    // 0.4.2: режим наложения (список как в ibisPaint), замок прозрачности и обтравочная маска
                    BlendAndProps(vm, selected, selRow.isGroup, lprops[selected], side, !playing)
                    // рядом со списком - по 3 действия в ряд, под списком - все в один ряд
                    val perRow = if (side) 3 else CleanLayersSpec.ACTIONS.size
                    for (chunk in CleanLayersSpec.actionsFor(selRow.isGroup).chunked(perRow)) Row(Modifier.fillMaxWidth()) {
                        for (a in chunk) LabeledAction(actionIcon(a), CleanLayersSpec.actionTitle(a), enabled = !playing, modifier = Modifier.weight(1f)) {
                            when (a) {
                                CleanLayersSpec.Action.UP -> vm.moveLayerStep(selected, up = true)
                                CleanLayersSpec.Action.DOWN -> vm.moveLayerStep(selected, up = false)
                                CleanLayersSpec.Action.DUPLICATE -> vm.requestDuplicate(selected, selected)
                                CleanLayersSpec.Action.MERGE_DOWN -> vm.mergeDown(selected)
                                CleanLayersSpec.Action.CLEAR -> vm.clearLayer(selected)
                                CleanLayersSpec.Action.DELETE -> vm.deleteSelected()
                            }
                        }
                        repeat(perRow - chunk.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                }
            }
            if (side) Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxHeight()) { list(Modifier.weight(1f).fillMaxWidth()) }
                controls(Modifier.width(CleanLayersSpec.SIDE_CONTROLS_DP.dp).fillMaxHeight().padding(start = 8.dp).verticalScroll(rememberScrollState()))
            } else Column(Modifier.fillMaxSize()) {
                list(Modifier.weight(1f).fillMaxWidth())
                controls(Modifier.fillMaxWidth())
            }
        }
    }
}

/**
 * 0.4.8: строка звуковой дорожки ([com.vibetoon.domain.ui.CleanAudioSpec]): тап - выбрать, ⋮ - сдвиг, порядок, удаление.
 * 0.4.9: та же строка и в обычной панели «Слои» справа ([coach] - цель урока, [onSelect] - тап с учётом мультивыбора).
 */
@Composable
internal fun AudioRow(vm: MainViewModel, a: com.vibetoon.ui.AudioTrackInfo, index: Int, count: Int, sel: Boolean, start: Int, fps: Int, frame: Int,
                      rowDp: Float, thumbDp: Float, enabled: Boolean, coach: String = "clean:audio", onSelect: () -> Unit = { vm.selectLayer(a.id) }) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(rowDp.dp).clip(RoundedCornerShape(10.dp))
            .background(if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .then(if (sel) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp)) else Modifier)
            .clickable { onSelect() }
            .then(if (index != 0) Modifier else if (coach == com.vibetoon.domain.ui.LayerPanelAudio.COACH) Modifier.coachTarget("layers:audio") else Modifier.coachTarget("clean:audio"))
            .padding(start = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(thumbDp.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.MusicNote, L("Звуковая дорожка"), Modifier.size(26.dp),
                tint = if (a.muted) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f) else MaterialTheme.colorScheme.primary)
        }
        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            androidx.compose.material3.Text(a.name, fontSize = 14.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (a.muted) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f) else androidx.compose.ui.graphics.Color.Unspecified)
            Text(com.vibetoon.domain.ui.CleanAudioSpec.subtitle(start, a.lengthFrames, fps), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        }
        IconButton(onClick = { vm.toggleMuted(a.id) }, modifier = Modifier.size(CleanLayersSpec.BUTTON_DP.dp)) {
            Icon(if (a.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, L(com.vibetoon.domain.project.AudioMute.actionLabel(a.muted)), Modifier.size(20.dp),
                tint = if (a.muted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        }
        Box {
            IconButton(onClick = { menu = true }, enabled = enabled, modifier = Modifier.size(CleanLayersSpec.BUTTON_DP.dp)) {
                Icon(Icons.Default.MoreVert, L("Действия со звуком"))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                // 0.4.9: текущий кадр читается только в открытом меню ([frame] < 0 - строка его не получает): раздел
                // звука в правой панели не перестраивается на каждом кадре Play и протяжки
                val liveFrame = if (frame >= 0) frame else vm.frame.collectAsStateWithLifecycle().value
                for (act in com.vibetoon.domain.ui.CleanAudioSpec.ACTIONS) {
                    if (act == com.vibetoon.domain.ui.CleanAudioSpec.Action.DELETE) HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(com.vibetoon.domain.ui.CleanAudioSpec.title(act), fontSize = 14.sp,
                            color = if (act == com.vibetoon.domain.ui.CleanAudioSpec.Action.DELETE) MaterialTheme.colorScheme.error else androidx.compose.ui.graphics.Color.Unspecified) },
                        enabled = com.vibetoon.domain.ui.CleanAudioSpec.enabled(act, start, index, count, liveFrame),
                        onClick = {
                            // сдвиги можно жать подряд - меню остаётся открытым, остальное его закрывает
                            if (com.vibetoon.domain.ui.CleanAudioSpec.shiftFrames(act, fps) == 0) menu = false
                            vm.audioRowAction(a.id, act)
                        }
                    )
                }
            }
        }
    }
}

private fun addIcon(a: CleanLayersSpec.Add): ImageVector = when (a) {
    CleanLayersSpec.Add.DRAWING -> Icons.Default.Add
    CleanLayersSpec.Add.VECTOR -> Icons.Default.Polyline
    CleanLayersSpec.Add.FRAMES -> Icons.Default.Movie
    CleanLayersSpec.Add.FOLDER -> Icons.Default.Folder
    CleanLayersSpec.Add.IMAGE -> Icons.Default.Image
    CleanLayersSpec.Add.REFERENCE -> Icons.Default.Wallpaper
}

private fun actionIcon(a: CleanLayersSpec.Action): ImageVector = when (a) {
    CleanLayersSpec.Action.UP -> Icons.Default.ArrowUpward
    CleanLayersSpec.Action.DOWN -> Icons.Default.ArrowDownward
    CleanLayersSpec.Action.DUPLICATE -> Icons.Default.ContentCopy
    CleanLayersSpec.Action.MERGE_DOWN -> Icons.Default.MergeType
    CleanLayersSpec.Action.CLEAR -> Icons.Default.FormatColorReset
    CleanLayersSpec.Action.DELETE -> Icons.Default.Delete
}

@Composable
private fun RoundStep(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(
        Modifier.size(CleanLayersSpec.BUTTON_DP.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, L(desc), Modifier.size(20.dp)) }
}

@Composable
private fun LabeledAction(icon: ImageVector, title: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.height(CleanLayersSpec.BUTTON_DP.dp + 8.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = enabled, onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f))
        Text(title, fontSize = 10.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * 0.4.2: строка свойств выбранного слоя - выпадающий список режимов наложения (порядок и названия как в ibisPaint) и
 * переключатели «Замок прозрачности» / «Обтравочная маска». Рядом со списком (низкий ландшафт) режим - отдельной строкой,
 * переключатели - строкой ниже; под списком - всё в одну строку. Подписи в одну строку с многоточием - длинный перевод
 * не наезжает на соседние кнопки.
 */
@Composable
private fun BlendAndProps(vm: MainViewModel, id: Int, isGroup: Boolean, p: com.vibetoon.domain.model.LayerProps?, side: Boolean, enabled: Boolean) {
    var open by remember { mutableStateOf(false) }
    val blend = p?.blend ?: "norm"
    val blendBox: @Composable (Modifier) -> Unit = { m ->
        Box(m) {
            OutlinedButton(
                onClick = { open = true }, enabled = enabled, contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.fillMaxWidth().height(CleanLayersSpec.BUTTON_DP.dp).coachTarget("clean:blend")
            ) {
                Text(CleanLayersSpec.blendTitle(blend), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Icon(Icons.Default.ArrowDropDown, L("Режим наложения"), Modifier.size(18.dp))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                for ((key, title) in CleanLayersSpec.BLEND_MODES) DropdownMenuItem(
                    text = { Text(title, fontSize = 14.sp, fontWeight = if (key == blend) FontWeight.Bold else FontWeight.Normal) },
                    onClick = { open = false; vm.updateLayerProps(id) { it.copy(blend = key) } }
                )
            }
        }
    }
    val chips: @Composable (Modifier) -> Unit = { m ->
        for (pr in CleanLayersSpec.propsFor(isGroup)) {
            val on = when (pr) { CleanLayersSpec.Prop.ALPHA_LOCK -> p?.alphaLock == true; CleanLayersSpec.Prop.CLIP -> p?.clip == true }
            FilterChip(
                selected = on, enabled = enabled,
                onClick = {
                    when (pr) {
                        CleanLayersSpec.Prop.ALPHA_LOCK -> vm.updateLayerProps(id) { it.copy(alphaLock = !it.alphaLock) }
                        CleanLayersSpec.Prop.CLIP -> vm.updateLayerProps(id) { it.copy(clip = !it.clip) }
                    }
                },
                label = { Text(CleanLayersSpec.propTitle(pr), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(if (pr == CleanLayersSpec.Prop.ALPHA_LOCK) Icons.Default.GridOn else Icons.Default.SubdirectoryArrowRight, null, Modifier.size(16.dp)) },
                modifier = m.height(CleanLayersSpec.BUTTON_DP.dp).padding(horizontal = 2.dp)
                    .then(if (pr == CleanLayersSpec.Prop.ALPHA_LOCK) Modifier.coachTarget("clean:alphalock") else Modifier.coachTarget("clean:clip"))
            )
        }
    }
    if (side) {
        blendBox(Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth()) { chips(Modifier.weight(1f)) }
    } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        blendBox(Modifier.weight(1f))
        chips(Modifier.weight(1f))
        if (isGroup) Spacer(Modifier.weight(2f))
    }
}
