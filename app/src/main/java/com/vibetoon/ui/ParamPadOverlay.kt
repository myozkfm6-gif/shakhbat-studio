@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.vibetoon.ui

import com.vibetoon.ui.shell.coachTarget
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibetoon.domain.anim.PadAxis
import com.vibetoon.domain.anim.PadColors
import com.vibetoon.domain.anim.PadDock
import com.vibetoon.domain.anim.PadOpen
import com.vibetoon.domain.anim.PadPreset
import com.vibetoon.domain.anim.PadSlider
import com.vibetoon.domain.anim.ParamFolder
import com.vibetoon.domain.anim.ParamPad
import com.vibetoon.domain.anim.ParamPadMath
import com.vibetoon.ui.i18n.L
import com.vibetoon.ui.i18n.Text

/**
 * 0.8.8 (Бета): плавающая панель 2D-контроллера параметров (как в Live2D / Keyflow). Видна, только когда в настройках
 * включена «Бета» и панель открыта кнопкой «2D-контроллер» в режиме Mesh. Касания по панели не доходят до холста.
 *  - связанные оси (цепочка): 2D-площадка с узлами; развязанные - ползунки, каждый двигает только свою ось;
 *  - узлы с ключом формы залиты, узел под точкой обведён, промежуточное положение - свободная красная точка;
 *  - ADD KEY записывает форму узла (правка сетки инструментами Mesh переносится в ключ), повтор - обновляет её;
 *  - ◆ - ключ таймлайна значения оси на текущем кадре (полоска под осью показывает ключи, тап - к ключу).
 * 0.8.15:
 *  - открыто сразу несколько контроллеров (3 на планшете, 2 на телефоне) - выбор другого не закрывает прежний;
 *  - папки контроллеров (как в Live2D), долгое нажатие на папку - имя и цветная метка;
 *  - двойной тап или долгое нажатие на имя контроллера/оси - переименовать (и цвет/папка контроллера);
 *  - окно сворачивается в шапку и прячется у края экрана (перетащите шапку за край, вкладка возвращает окно);
 *  - ползунок одной оси - как в Live2D: главная точка в центре, деления и ключи по обе стороны.
 */
@Composable
fun ParamPadOverlay(vm: MainViewModel) {
    val beta by vm.padBeta.collectAsStateWithLifecycle()
    val open by vm.padPanel.collectAsStateWithLifecycle()
    if (!beta || !open) return
    val pads by vm.pads.collectAsStateWithLifecycle()
    val activeId by vm.padActive.collectAsStateWithLifecycle()
    val frame by vm.frame.collectAsStateWithLifecycle()
    val anim by vm.animation.collectAsStateWithLifecycle()
    // подсказка зависит от слоёв и сеток: перечитывается после любой сборки сцены и смены сетки
    val rev by vm.sceneRev.collectAsStateWithLifecycle()
    val meshOv by vm.meshOverlay.collectAsStateWithLifecycle()
    val selLayer by vm.selected.collectAsStateWithLifecycle()   // 0.8.9: какой привязанный слой сейчас правится
    val openIds by vm.padOpen.collectAsStateWithLifecycle()
    val folders by vm.padFolders.collectAsStateWithLifecycle()
    val folderFolded by vm.padFolderFolded.collectAsStateWithLifecycle()
    val winCollapsed by vm.padWinCollapsed.collectAsStateWithLifecycle()
    val dock by vm.padDock.collectAsStateWithLifecycle()
    val winScale by vm.padWinScale.collectAsStateWithLifecycle()   // 0.8.16: размер окна (только вид)
    // 0.8.15: лимит открытых контроллеров по экрану (поворот экрана пересчитывает)
    val sw = LocalConfiguration.current.smallestScreenWidthDp
    LaunchedEffect(sw) { vm.padSetOpenLimit(PadOpen.limit(sw)) }
    val p = pads.firstOrNull { it.id == activeId }
    val status = remember(p, rev, meshOv, pads.size, selLayer) { vm.padStatus(p) }
    var pos by remember { mutableStateOf(Offset(12f, 120f)) }
    // 1 имя, 2 оси, 3 слой, 4 удалить контроллер, 5 новый (набор), 6 подпись узла, 7 контроллер (имя, цвет, папка),
    // 8 папка (имя, цвет), 9 имя оси, 10 новая папка
    var dialog by remember { mutableStateOf(0) }
    var dlgPad by remember { mutableStateOf(-1) }
    var dlgFolder by remember { mutableStateOf(-1) }
    var dlgAxis by remember { mutableStateOf(0) }
    val onDialog: (Int, Int, Int) -> Unit = { d, id, axis ->
        if (id >= 0) { dlgPad = id; vm.padSelect(id) }
        dlgAxis = axis; dialog = d
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val areaW = maxWidth.value; val areaH = maxHeight.value
        // 0.8.16: окно слегка масштабируется (0.8..1.3): ширина снаружи, всё содержимое - через плотность (текст, сетка
        // площадки и касания масштабируются одинаково, раскладка внутри не меняется - текст не переносится иначе)
        // 0.8.23: на узком экране окно не шире области (масштаб ограничивается, сохранённый не меняется)
        val fitScale = com.vibetoon.domain.anim.PadWin.fit(winScale, areaW)
        val w = com.vibetoon.domain.anim.PadWin.BASE_W * fitScale
        // 0.8.23: поворот экрана - окно возвращается в область целиком (раньше оставалось на старых координатах)
        LaunchedEffect(areaW, areaH) {
            val (rx, ry) = com.vibetoon.domain.anim.PadWin.refit(pos.x, pos.y, w, areaW, areaH)
            if (rx != pos.x || ry != pos.y) pos = Offset(rx, ry)
        }
        val outerDensity = LocalDensity.current
        val density = outerDensity.density
        if (dock != PadDock.NONE) {
            // 0.8.15: окно спрятано у края - узкая вкладка; тап возвращает окно к этому краю
            val left = dock == PadDock.LEFT
            val tabDesc = L("Показать окно 2D-контроллера")
            Surface(
                modifier = Modifier.align(if (left) Alignment.CenterStart else Alignment.CenterEnd).width(26.dp).height(84.dp)
                    .clickable { pos = Offset(PadDock.restoreX(dock, w, areaW, 8f), pos.y); vm.padSetDock(PadDock.NONE) }
                    .semantics { contentDescription = tabDesc },
                shape = if (left) RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp) else RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp),
                tonalElevation = 6.dp, shadowElevation = 8.dp, color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) { Text(if (left) "2D\n▸" else "2D\n◂", fontSize = 11.sp, textAlign = TextAlign.Center) }
            }
        } else {
        // окно можно утянуть за край (до 60 % ширины) - отпущенное за краем прячется во вкладку
        val x = pos.x.coerceIn(-w * 0.6f, (areaW - w * 0.4f).coerceAtLeast(0f)); val y = pos.y.coerceIn(0f, (areaH - 40f).coerceAtLeast(0f))
        val cur by rememberUpdatedState(Offset(x, y))
        Surface(
            modifier = Modifier.offset(x.dp, y.dp).width(w.dp).heightIn(max = (areaH - y).coerceAtLeast(60f).dp),
            shape = RoundedCornerShape(10.dp), tonalElevation = 6.dp, shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface
        ) {
            val scaled = remember(outerDensity, fitScale) { androidx.compose.ui.unit.Density(outerDensity.density * fitScale, outerDensity.fontScale) }
            androidx.compose.runtime.CompositionLocalProvider(LocalDensity provides scaled) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = if (winCollapsed) 0.dp else 6.dp)) {
                // шапка: ×, перетаскивание, имя (выбор контроллера), цепочка, свернуть, меню
                Row(
                    Modifier.fillMaxWidth().height(34.dp).background(MaterialTheme.colorScheme.surfaceVariant)
                        .pointerInput(areaW, areaH) {
                            var o = cur
                            detectDragGestures(onDragStart = { o = cur }, onDragEnd = {
                                // 0.8.15: отпущено за краем - окно прячется у этого края; иначе - целиком в области
                                val e = PadDock.edge(o.x, w, areaW)
                                if (e != PadDock.NONE) vm.padSetDock(e)
                                else pos = Offset(o.x.coerceIn(0f, (areaW - w).coerceAtLeast(0f)), o.y)
                            }) { ch, d ->
                                ch.consume()
                                o = Offset(o.x + d.x / density, o.y + d.y / density); pos = o
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton({ vm.setPadPanel(false) }, Modifier.size(30.dp)) { Icon(Icons.Default.Close, L("Закрыть 2D-контроллер"), Modifier.size(18.dp)) }
                    Icon(Icons.Default.DragIndicator, L("Перетащите, чтобы передвинуть окно"), modifier = Modifier.size(16.dp))
                    var pick by remember { mutableStateOf(false) }
                    Box(Modifier.weight(1f)) {
                        Text(p?.name ?: "2D-контроллер", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().combinedClickable(onClick = { pick = true },
                                onDoubleClick = { if (p != null) onDialog(7, p.id, 0) }, onLongClick = { if (p != null) onDialog(7, p.id, 0) })
                                .padding(horizontal = 4.dp, vertical = 6.dp))
                        DropdownMenu(pick, { pick = false }) {
                            for (q in pads) DropdownMenuItem(text = { Text((if (q.id == activeId) "● " else "") + q.name, fontSize = 13.sp) }, onClick = { pick = false; vm.padSelect(q.id) })
                            DropdownMenuItem(text = { Text("Новый контроллер…", fontSize = 13.sp) }, onClick = { pick = false; dialog = 5 })
                        }
                    }
                    if (p != null) IconButton({ vm.padToggleLink(p.id) }, Modifier.size(30.dp)) {
                        Icon(if (p.linked) Icons.Default.Link else Icons.Default.LinkOff, L(if (p.linked) "Оси связаны: 2D-площадка" else "Оси развязаны: два ползунка"),
                            Modifier.size(18.dp), tint = if (p.linked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    // 0.8.15: свернуть окно в шапку и обратно
                    IconButton({ vm.padToggleWinCollapsed() }, Modifier.size(30.dp)) {
                        Icon(if (winCollapsed) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                            L(if (winCollapsed) "Развернуть окно 2D-контроллера" else "Свернуть окно 2D-контроллера в шапку"), Modifier.size(18.dp))
                    }
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        IconButton({ menu = true }, Modifier.size(30.dp).coachTarget("pad:menu")) { Icon(Icons.Default.Menu, L("Меню контроллера"), Modifier.size(18.dp)) }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text("Новый контроллер…", fontSize = 13.sp) }, onClick = { menu = false; dialog = 5 })
                            DropdownMenuItem(text = { Text("Новая папка…", fontSize = 13.sp) }, onClick = { menu = false; dialog = 10 })
                            // 0.8.11: порядок в длинном списке (рот, глаза, гласные): свернуть остальные / развернуть все
                            if (pads.size > 1) {
                                DropdownMenuItem(text = { Text("Свернуть остальные", fontSize = 13.sp) }, onClick = { menu = false; vm.padFoldOthers() })
                                DropdownMenuItem(text = { Text("Развернуть все", fontSize = 13.sp) }, onClick = { menu = false; vm.padUnfoldAll() })
                            }
                            // 0.8.16: размер окна - шаг 10 %, 80..130 %
                            DropdownMenuItem(text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Размер окна", fontSize = 13.sp, modifier = Modifier.weight(1f))
                                    TextButton({ vm.padSetWinScale(winScale - 0.1f) }, enabled = winScale > 0.85f) { Text("−", fontSize = 16.sp) }
                                    Text("${kotlin.math.round(winScale * 100f).toInt()} %", fontSize = 12.sp)
                                    TextButton({ vm.padSetWinScale(winScale + 0.1f) }, enabled = winScale < 1.25f) { Text("+", fontSize = 16.sp) }
                                }
                            }, onClick = { })
                            DropdownMenuItem(text = { Text("Спрятать у края", fontSize = 13.sp) }, onClick = { menu = false; vm.padSetDock(if (x + w / 2 < areaW / 2) PadDock.LEFT else PadDock.RIGHT) })
                            if (p != null) {
                                DropdownMenuItem(text = { Text("Переименовать…", fontSize = 13.sp) }, onClick = { menu = false; dialog = 1 })
                                DropdownMenuItem(text = { Text("Цвет и папка…", fontSize = 13.sp) }, onClick = { menu = false; onDialog(7, p.id, 0) })
                                DropdownMenuItem(text = { Text("Оси и деления…", fontSize = 13.sp) }, onClick = { menu = false; dialog = 2 })
                                val node = vm.padNodeNow(p)
                                DropdownMenuItem(text = { Text("Подпись узла…", fontSize = 13.sp) }, enabled = node >= 0, onClick = { menu = false; dialog = 6 })
                                DropdownMenuItem(text = { Text("Слои с сеткой…", fontSize = 13.sp) }, onClick = { menu = false; dialog = 3 })
                                // 0.8.9: ключ только для выбранного слоя - поправить одну сетку, не трогая формы остальных
                                val only = selLayer?.takeIf { p.targets.size > 1 && p.target(it) != null }
                                val readyOnly = remember(p, rev, meshOv) { vm.padReady(p) }
                                if (only != null) DropdownMenuItem(text = { Text(L("ADD KEY только для слоя") + " «" + vm.layerName(only) + "»", fontSize = 13.sp) },
                                    enabled = readyOnly, onClick = { menu = false; vm.padAddKey(only) })
                                DropdownMenuItem(text = { Text("Удалить ключ", fontSize = 13.sp) }, enabled = node >= 0 && p.isKeyed(node), onClick = { menu = false; vm.padDeleteShape() })
                                DropdownMenuItem(text = { Text("Удалить контроллер", fontSize = 13.sp) }, onClick = { menu = false; dialog = 4 })
                            }
                        }
                    }
                }
                if (!winCollapsed) {
                    Text(status, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                    // 0.8.11: список контроллеров со стрелками ▸/▾ (как группы параметров в Live2D). 0.8.15: папки и несколько
                    // открытых контроллеров сразу; открытие - только вид (не Undo, не кадр)
                    val dur = anim.settings.durationFrames.coerceAtLeast(1)
                    val known = remember(folders) { folders.mapTo(HashSet()) { it.id } }
                    for (f in folders) {
                        val inside = pads.filter { it.folder == f.id }
                        val fFolded = f.id in folderFolded
                        FolderRow(vm, f, inside.size, fFolded) { dlgFolder = f.id; dialog = 8 }
                        if (!fFolded) for (q in inside) PadEntry(vm, q, q.id == activeId, q.id in openIds, frame, dur, selLayer, onDialog, indent = 10)
                    }
                    for (q in pads) if (q.folder !in known) PadEntry(vm, q, q.id == activeId, q.id in openIds, frame, dur, selLayer, onDialog, indent = 0)
                }
            }
            }
        }
        }
    }
    val dlgId = if (dialog == 7 || dialog == 9) dlgPad else activeId
    val p0 = pads.firstOrNull { it.id == dlgId }
    if (p0 != null) when (dialog) {
        1 -> RenameDialog(p0.name, { dialog = 0 }) { vm.padRename(p0.id, it); dialog = 0 }
        2 -> AxesDialog(vm, p0) { dialog = 0 }
        3 -> LayerDialog(vm, p0) { dialog = 0 }
        6 -> NodeLabelDialog(vm, p0) { dialog = 0 }
        7 -> PadEditDialog(p0, folders, { dialog = 0 }) { name, color, folder -> vm.padEdit(p0.id, name, color, folder); dialog = 0 }
        9 -> AxisNameDialog(if (dlgAxis == 0) p0.x.name else p0.y.name, { dialog = 0 }) { vm.padRenameAxis(p0.id, dlgAxis, it); dialog = 0 }
        4 -> com.vibetoon.ui.motion.AlertDialog(
            onDismissRequest = { dialog = 0 },
            title = { Text("Удалить контроллер?") },
            text = { Text("Ключи форм и ключи таймлайна контроллера будут удалены. Отменить можно через Undo.", fontSize = 13.sp) },
            confirmButton = { TextButton({ vm.padDelete(p0.id); dialog = 0 }) { Text("Удалить") } },
            dismissButton = { TextButton({ dialog = 0 }) { Text("Отмена") } }
        )
        else -> Unit
    }
    if (dialog == 5) PresetDialog({ dialog = 0 }) { vm.padCreate(it); dialog = 0 }
    if (dialog == 8) folders.firstOrNull { it.id == dlgFolder }?.let { f ->
        FolderDialog(f, { dialog = 0 }, onDelete = { vm.padFolderDelete(f.id); dialog = 0 }) { name, color -> vm.padFolderEdit(f.id, name, color); dialog = 0 }
    }
    if (dialog == 10) AxisNameDialog("", { dialog = 0 }, title = "Новая папка") { vm.padFolderCreate(it, withPad = p?.id); dialog = 0 }
}

/**
 * 0.8.15: контроллер в списке окна - строка (имя, цвет метки, значения) и, если контроллер открыт, его тело. Любое
 * касание тела сначала делает контроллер активным (ADD KEY, ◆ и ползунки действуют на тот контроллер, которого коснулись).
 */
@Composable
private fun PadEntry(vm: MainViewModel, q: ParamPad, active: Boolean, open: Boolean, frame: Int, dur: Int, selLayer: Int?,
                     onDialog: (Int, Int, Int) -> Unit, indent: Int) {
    PadRow(vm, q, active, open, frame, indent) { onDialog(7, q.id, 0) }
    if (!open) return
    Column(Modifier.fillMaxWidth().pointerInput(q.id) {
        awaitEachGesture { awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); vm.padSelect(q.id) }
    }) { PadBody(vm, q, frame, dur, selLayer, onDialog) }
}

/** Тело контроллера: площадка или ползунки, подпись узла, «Править слой», ◆ Кадр и ADD KEY. */
@Composable
private fun PadBody(vm: MainViewModel, p: ParamPad, frame: Int, dur: Int, selLayer: Int?, onDialog: (Int, Int, Int) -> Unit) {
    val rev by vm.sceneRev.collectAsStateWithLifecycle()
    val meshOv by vm.meshOverlay.collectAsStateWithLifecycle()
    val ready = remember(p, rev, meshOv, selLayer) { vm.padReady(p) }
    val ff = frame.toFloat()
    val u = p.x.valueAt(ff); val v = p.y.valueAt(ff)
    val node = ParamPadMath.nodeAt(p, u, v)
    val color = Color(PadColors.of(p))
    if (p.linked && p.y.divisions > 0) {
        // 0.8.9: тап по имени оси - оси и узлы; 0.8.15: двойной тап или долгое нажатие - переименовать ось
        Text(p.y.name + " ↑", fontSize = 11.sp, modifier = Modifier.padding(start = 10.dp)
            .combinedClickable(onClick = { onDialog(2, p.id, 1) }, onDoubleClick = { onDialog(9, p.id, 1) }, onLongClick = { onDialog(9, p.id, 1) }))
        PadArea(vm, p, u, v, node)
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            Text("→ " + p.x.name, fontSize = 11.sp, modifier = Modifier.padding(end = 10.dp)
                .combinedClickable(onClick = { onDialog(2, p.id, 0) }, onDoubleClick = { onDialog(9, p.id, 0) }, onLongClick = { onDialog(9, p.id, 0) }))
        }
        KeyStrip(vm, p.x, frame, dur, color)
        KeyStrip(vm, p.y, frame, dur, color)
    } else {
        AxisSlider(vm, p, 0, u, frame, dur) { onDialog(9, p.id, 0) }
        if (p.y.divisions > 0) AxisSlider(vm, p, 1, v, frame, dur) { onDialog(9, p.id, 1) }
    }
    // подпись узла под точкой
    // 0.8.10: между узлами ADD KEY добавит узел на оси (полуоткрыт = 0.5) или запишет в ближайший
    val nodeText = if (node < 0) L("между узлами") + " · " + L("ADD KEY добавит узел") else {
        val ix = node % p.x.nodes; val iy = node / p.x.nodes
        listOfNotNull(p.x.name + ": " + p.x.label(ix).ifEmpty { (ix + 1).toString() },
            if (p.y.divisions > 0) p.y.name + ": " + p.y.label(iy).ifEmpty { (iy + 1).toString() } else null).joinToString(" · ")
    }
    Text(nodeText + if (node >= 0 && p.isKeyed(node)) "  ● " + p.layersKeyedAt(node) + "/" + p.targets.size else "", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp))
    // 0.8.9: «Править слой» - привязанные слои; тап выбирает слой для инструментов Mesh и пинов
    if (p.targets.size > 1) LayerChips(vm, p, selLayer, node)
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (p.linked && p.y.divisions > 0) {
            val keyed = p.x.keyAt(frame) != null && p.y.keyAt(frame) != null
            // 0.8.15: «◆ Кадр» ставит или обновляет ключ с текущим положением точки (не снимает); ✕ - снять ключ кадра
            OutlinedButton(onClick = { vm.padKeyFrame(2) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).coachTarget("pad:keyframe")) {
                Text(if (keyed) "◆ Кадр" else "◇ Кадр", fontSize = 12.sp, maxLines = 1)
            }
            if (keyed) IconButton({ vm.padUnkeyFrame(2) }, Modifier.size(30.dp)) { Icon(Icons.Default.Close, L("Снять ключ кадра"), Modifier.size(16.dp)) }
        }
        Spacer(Modifier.weight(1f))
        Button(onClick = { vm.padAddKey() }, enabled = ready, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp), modifier = Modifier.height(32.dp).coachTarget("pad:addkey")) {
            Text("ADD KEY", fontSize = 12.sp, maxLines = 1)
        }
    }
}

/**
 * 0.8.11: строка контроллера в списке: стрелка ▸/▾ открывает и закрывает тело (0.8.15: открыто сразу несколько). 0.8.16:
 * тап по всей строке тоже открывает/сворачивает (не нужно целиться в стрелку), открытый становится активным; двойной тап или долгое нажатие - имя, цвет метки и папка. Точка -
 * цвет метки (ключи этого контроллера на таймлайне - того же цвета). ● n - узлов с ключами; у закрытого - значения осей.
 */
@Composable
private fun PadRow(vm: MainViewModel, q: ParamPad, active: Boolean, open: Boolean, frame: Int, indent: Int, onEdit: () -> Unit) {
    val desc = L(if (open) "Свернуть контроллер" else "Развернуть контроллер")
    val primary = MaterialTheme.colorScheme.primary
    val color = Color(PadColors.of(q))
    Row(
        Modifier.fillMaxWidth()
            .background(if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else Color.Transparent)
            .combinedClickable(onClick = { vm.padToggleFold(q.id) }, onDoubleClick = onEdit, onLongClick = onEdit)   // 0.8.16: тап по строке - открыть/свернуть
            .padding(start = indent.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(30.dp).clickable { vm.padToggleFold(q.id) }.semantics { contentDescription = desc }, contentAlignment = Alignment.Center) {
            Text(if (open) "▾" else "▸", fontSize = 15.sp, color = if (active) primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Canvas(Modifier.size(10.dp)) { drawCircle(color) }
        Text(q.name, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 6.dp))
        if (!open) {
            val ff = frame.toFloat()
            fun r2(x: Float) = (kotlin.math.round(x * 100f) / 100f).toString()
            Text(if (q.y.divisions > 0) r2(q.x.valueAt(ff)) + " · " + r2(q.y.valueAt(ff)) else r2(q.x.valueAt(ff)), fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.padding(end = 6.dp))
        }
        if (q.keyedCount > 0) Text("● " + q.keyedCount, fontSize = 11.sp, color = color, maxLines = 1)
    }
}

/** 0.8.15: папка контроллеров (как в Live2D): тап - свернуть/развернуть, двойной тап или долгое нажатие - имя и цвет. */
@Composable
private fun FolderRow(vm: MainViewModel, f: ParamFolder, count: Int, folded: Boolean, onEdit: () -> Unit) {
    val tint = if (f.color != 0) Color(f.color) else MaterialTheme.colorScheme.onSurfaceVariant
    val desc = L(if (folded) "Развернуть папку" else "Свернуть папку")
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .combinedClickable(onClick = { vm.padToggleFolder(f.id) }, onDoubleClick = onEdit, onLongClick = onEdit)
            .semantics { contentDescription = desc }
            .padding(end = 8.dp).height(30.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) { Text(if (folded) "▸" else "▾", fontSize = 15.sp) }
        Icon(Icons.Default.Folder, null, Modifier.size(16.dp), tint = tint)
        Text(f.name, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 6.dp))
        Text(count.toString(), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 0.8.15: цветные метки палитры; выбранная обведена. 0 - цвет по умолчанию. */
@Composable
private fun ColorSwatches(selected: Int, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (c in PadColors.PALETTE) {
            val on = c == selected
            val desc = L("Цвет метки")
            Box(Modifier.size(28.dp).background(Color(c), CircleShape)
                .then(if (on) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                .clickable { onPick(c) }.semantics { contentDescription = desc })
        }
    }
}

/** 0.8.15: контроллер - имя, цвет метки (ключи на таймлайне) и папка; одна запись Undo. */
@Composable
private fun PadEditDialog(p: ParamPad, folders: List<ParamFolder>, onDismiss: () -> Unit, onOk: (String, Int, Int) -> Unit) {
    var text by remember { mutableStateOf(p.name) }
    var color by remember { mutableStateOf(PadColors.of(p)) }
    var folder by remember { mutableStateOf(p.folder) }
    com.vibetoon.ui.motion.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Контроллер") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(text, { text = it.take(40) }, singleLine = true, label = { Text("Имя контроллера") }, modifier = Modifier.fillMaxWidth())
                Text("Цвет метки: ключи контроллера на таймлайне", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ColorSwatches(color) { color = it }
                Text("Папка", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FolderChip(L("Без папки"), folder < 0) { folder = -1 }
                    for (f in folders) FolderChip(f.name, folder == f.id) { folder = f.id }
                }
            }
        },
        confirmButton = { TextButton({ onOk(text, color, folder) }) { Text("Готово") } },
        dismissButton = { TextButton(onDismiss) { Text("Отмена") } }
    )
}

@Composable
private fun FolderChip(name: String, on: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.clickable(onClick = onClick)
    ) { Text(name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp).padding(horizontal = 10.dp, vertical = 5.dp)) }
}

/** 0.8.15: папка - имя и цветная метка; «Удалить папку» оставляет её контроллеры без папки. */
@Composable
private fun FolderDialog(f: ParamFolder, onDismiss: () -> Unit, onDelete: () -> Unit, onOk: (String, Int) -> Unit) {
    var text by remember { mutableStateOf(f.name) }
    var color by remember { mutableStateOf(f.color) }
    com.vibetoon.ui.motion.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Папка") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(text, { text = it.take(40) }, singleLine = true, label = { Text("Имя папки") }, modifier = Modifier.fillMaxWidth())
                Text("Цветная метка", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ColorSwatches(color) { color = it }
                TextButton(onDelete) { Text("Удалить папку (контроллеры останутся)") }
            }
        },
        confirmButton = { TextButton({ onOk(text, color) }) { Text("Готово") } },
        dismissButton = { TextButton(onDismiss) { Text("Отмена") } }
    )
}

/** 0.8.15: имя оси (или новой папки) - одно поле. */
@Composable
private fun AxisNameDialog(name: String, onDismiss: () -> Unit, title: String = "Имя оси", onOk: (String) -> Unit) {
    var text by remember { mutableStateOf(name) }
    com.vibetoon.ui.motion.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(text, { text = it.take(40) }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton({ onOk(text) }) { Text("Готово") } },
        dismissButton = { TextButton(onDismiss) { Text("Отмена") } }
    )
}

/** 2D-площадка: узлы сетки, ключи форм, узел под точкой и сама точка; тап и перетаскивание двигают обе оси. */
@Composable
private fun PadArea(vm: MainViewModel, p: ParamPad, u: Float, v: Float, node: Int) {
    val primary = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outline
    val ring = MaterialTheme.colorScheme.tertiary
    val bg = MaterialTheme.colorScheme.surfaceVariant
    val nx = p.x.divisions; val ny = p.y.divisions
    val desc = L("2D-площадка контроллера")
    Canvas(
        Modifier.padding(horizontal = 10.dp, vertical = 2.dp).fillMaxWidth().height(180.dp).coachTarget("pad:area")
            .pointerInput(p.id, nx, ny) {
                val pad = 14.dp.toPx()
                fun uv(o: Offset): Pair<Float, Float> {
                    val ww = (size.width - 2 * pad).coerceAtLeast(1f); val hh = (size.height - 2 * pad).coerceAtLeast(1f)
                    return ParamPadMath.clamp01((o.x - pad) / ww) to ParamPadMath.clamp01(1f - (o.y - pad) / hh)
                }
                detectTapGestures { o -> val (a, b) = uv(o); vm.padDrag(a, b, true) }
            }
            .pointerInput(p.id, nx, ny) {
                val pad = 14.dp.toPx()
                fun uv(o: Offset): Pair<Float, Float> {
                    val ww = (size.width - 2 * pad).coerceAtLeast(1f); val hh = (size.height - 2 * pad).coerceAtLeast(1f)
                    return ParamPadMath.clamp01((o.x - pad) / ww) to ParamPadMath.clamp01(1f - (o.y - pad) / hh)
                }
                var last = Offset.Zero
                detectDragGestures(
                    onDragStart = { o -> last = o; val (a, b) = uv(o); vm.padDrag(a, b, false) },
                    onDragEnd = { val (a, b) = uv(last); vm.padDrag(a, b, true) },
                    onDragCancel = { val (a, b) = uv(last); vm.padDrag(a, b, true) }
                ) { ch, _ -> ch.consume(); last = ch.position; val (a, b) = uv(last); vm.padDrag(a, b, false) }
            }
            .semantics { contentDescription = desc }
    ) {
        val pad = 14.dp.toPx()
        val ww = size.width - 2 * pad; val hh = size.height - 2 * pad
        drawRect(bg, topLeft = Offset(pad, pad), size = androidx.compose.ui.geometry.Size(ww, hh))
        fun px(ix: Int) = pad + ww * ix / nx
        fun py(iy: Int) = pad + hh - hh * iy / ny
        for (i in 0..nx) drawLine(outline.copy(alpha = 0.5f), Offset(px(i), pad), Offset(px(i), pad + hh), 1.dp.toPx())
        for (j in 0..ny) drawLine(outline.copy(alpha = 0.5f), Offset(pad, py(j)), Offset(pad + ww, py(j)), 1.dp.toPx())
        // 0.8.9: узлы с ключом хорошо видны: крупный залитый круг с белой каймой; ключ не у всех слоёв - половина
        // заливки; пустой узел - маленькое кольцо. Узел под точкой - толстое кольцо, сама точка - красная с перекрестьем.
        val r = 7.dp.toPx()
        val border = 2.dp.toPx()
        for (j in 0..ny) for (i in 0..nx) {
            val c = Offset(px(i), py(j))
            val n = p.node(i, j)
            val k = p.layersKeyedAt(n)
            when {
                k == 0 -> drawCircle(outline, 4.dp.toPx(), c, style = Stroke(1.5.dp.toPx()))
                k < p.targets.size -> {
                    drawCircle(Color.White, r + border, c)
                    drawCircle(primary, r, c, style = Stroke(2.dp.toPx()))
                    drawArc(primary, 90f, 180f, true, Offset(c.x - r, c.y - r), androidx.compose.ui.geometry.Size(r * 2, r * 2))
                }
                else -> { drawCircle(Color.White, r + border, c); drawCircle(primary, r, c) }
            }
        }
        if (node >= 0) {
            val i = node % p.x.nodes; val j = node / p.x.nodes
            drawCircle(ring, 12.dp.toPx(), Offset(px(i), py(j)), style = Stroke(3.dp.toPx()))
        }
        val m = Offset(pad + ww * u, pad + hh - hh * v)
        val red = Color(0xFFE53935)
        drawLine(red.copy(alpha = 0.45f), Offset(pad, m.y), Offset(pad + ww, m.y), 1.dp.toPx())
        drawLine(red.copy(alpha = 0.45f), Offset(m.x, pad), Offset(m.x, pad + hh), 1.dp.toPx())
        drawCircle(Color.White, 8.dp.toPx(), m)
        drawCircle(red, 6.dp.toPx(), m)
    }
}

/** 0.8.9: «Править слой»: привязанные слои контроллера; выбранный подсвечен, ● - у слоя есть форма в узле под точкой. */
@Composable
private fun LayerChips(vm: MainViewModel, p: ParamPad, sel: Int?, node: Int) {
    Text("Править слой:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 10.dp))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (t in p.targets) {
            val on = t.layer == sel
            val keyedHere = node >= 0 && t.isKeyed(node)   // 0.8.12: форма сетки или трансформация слоя в узле
            val name = vm.layerNameOrNull(t.layer) ?: L("Слой удалён")
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable { vm.padEditLayer(t.layer) }
            ) {
                Text((if (keyedHere) "● " else "") + (if (t.xfCount > 0) "⤢ " else "") + name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 120.dp).padding(horizontal = 8.dp, vertical = 4.dp))
            }
        }
    }
}

/** 0.8.9: новый контроллер - готовый набор параметров (как в Live2D) или свой 2D. Имена потом свободно меняются. */
@Composable
private fun PresetDialog(onDismiss: () -> Unit, onPick: (PadPreset) -> Unit) {
    com.vibetoon.ui.motion.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый контроллер") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text("Выделенные слои с сеткой привяжутся к контроллеру. Имена осей и узлов можно поменять позже.", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                for (pr in PadPreset.values()) {
                    Column(Modifier.fillMaxWidth().clickable { onPick(pr) }.padding(vertical = 10.dp)) {
                        Text(pr.title, fontSize = 14.sp)
                        // 0.8.16: ползунок с центром - пояснение, чем он отличается от обычного (как параметры Live2D)
                        if (pr == PadPreset.SLIDER_CENTER) Text("Нейтраль в центре, формы влево (−1) и вправо (+1) - как HEART_EYES или брови в Live2D",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Отмена") } }
    )
}

/** 0.8.9: подпись узла под точкой (имя формы): по X и по Y, например «0» и «open». Пусто - номер узла. */
@Composable
private fun NodeLabelDialog(vm: MainViewModel, p: ParamPad, onDismiss: () -> Unit) {
    val node = vm.padNodeNow(p)
    if (node < 0) { androidx.compose.runtime.SideEffect { onDismiss() }; return }
    val ix = node % p.x.nodes; val iy = node / p.x.nodes
    var xl by remember { mutableStateOf(p.x.label(ix)) }
    var yl by remember { mutableStateOf(p.y.label(iy)) }
    com.vibetoon.ui.motion.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Подпись узла") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(xl, { xl = it.take(40) }, singleLine = true, label = { Text(p.x.name) }, modifier = Modifier.fillMaxWidth())
                if (p.y.divisions > 0) OutlinedTextField(yl, { yl = it.take(40) }, singleLine = true, label = { Text(p.y.name) }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton({ if (vm.padRenameNode(p.id, node, xl, yl)) onDismiss() }) { Text("Готово") } },
        dismissButton = { TextButton(onDismiss) { Text("Отмена") } }
    )
}


/**
 * Ползунок одной оси (развязанный вид): двигает только свою ось. 0.8.15 - как в Live2D: главная точка - текущее
 * значение, у оси с серединой (чётное число делений) - центральная засечка-нейтраль и заливка от центра в обе стороны;
 * засечки - узлы оси, цветные точки - узлы с ключом формы (при текущем положении другой оси). Двойной тап - к центру.
 * ◆ - ключ таймлайна этой оси на текущем кадре: тап ставит/обновляет, долгое нажатие снимает. Имя оси: двойной тап или
 * долгое нажатие - переименовать.
 */
@Composable
private fun AxisSlider(vm: MainViewModel, p: ParamPad, axis: Int, value: Float, frame: Int, dur: Int, onRename: () -> Unit) {
    val a = if (axis == 0) p.x else p.y
    val other = if (axis == 0) p.y else p.x
    val otherNode = ParamPadMath.nodeOnAxis(other.valueAt(frame.toFloat()), other.divisions)
    val div = a.divisions
    // узлы с ключом формы - один раз на изменение контроллера и положения другой оси (не в каждом кадре отрисовки)
    val keyedNodes = remember(p, otherNode, axis) {
        BooleanArray(div + 1) { i ->
            if (otherNode >= 0) p.isKeyed(if (axis == 0) p.node(i, otherNode) else p.node(otherNode, i))
            else (0 until other.nodes).any { j -> p.isKeyed(if (axis == 0) p.node(i, j) else p.node(j, i)) }
        }
    }
    val color = Color(PadColors.of(p))
    val outline = MaterialTheme.colorScheme.outline
    val track = MaterialTheme.colorScheme.surfaceVariant
    val cur by rememberUpdatedState(value)
    val desc = L("Ползунок оси") + " " + a.name
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(58.dp).combinedClickable(onClick = {}, onDoubleClick = onRename, onLongClick = onRename)) {
            Text(a.name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val shown = PadSlider.shown(value, div)
            Text((if (shown > 0f && PadSlider.centerNode(div) >= 0) "+" else "") + (kotlin.math.round(shown * 100f) / 100f).toString(), fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Canvas(
            Modifier.weight(1f).height(34.dp)
                .pointerInput(p.id, axis, div) {
                    // 0.8.16: тап по полоске сразу переносит точку в место касания (раньше ждал проверки двойного тапа и
                    // не срабатывал, если палец чуть сдвинулся); перенос пальцем - плавно; отпускание - примагничивание к
                    // узлу (гласные A I U E O переключаются одним тапом). Двойной тап - к центру (у оси с центром).
                    val padX = 12.dp.toPx()
                    var lastUp = 0L; var lastX = -1f
                    fun set(nv: Float, end: Boolean) {
                        if (end) { if (axis == 0) vm.padDrag(nv, null, true) else vm.padDrag(null, nv, true) }
                        else if (axis == 0) vm.padDrag(nv, null, false) else vm.padDrag(null, nv, false)
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val w = size.width.toFloat()
                        val dbl = down.uptimeMillis - lastUp < viewConfiguration.doubleTapTimeoutMillis && kotlin.math.abs(down.position.x - lastX) < 48.dp.toPx()
                        val c = PadSlider.centerNode(div)
                        if (dbl && c >= 0) {
                            set(c.toFloat() / div, true)
                            lastUp = 0L
                            do { val ev = awaitPointerEvent(); ev.changes.forEach { it.consume() } } while (ev.changes.any { it.pressed })
                            return@awaitEachGesture
                        }
                        var nv = PadSlider.valueAt(down.position.x, w, padX)
                        set(nv, false)
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) { lastUp = ch.uptimeMillis; lastX = ch.position.x; ch.consume(); break }
                            if (ch.positionChanged()) { ch.consume(); nv = PadSlider.valueAt(ch.position.x, w, padX); set(nv, false) }
                        }
                        set(nv, true)
                    }
                }
                .semantics { contentDescription = desc }
        ) {
            val padX = 12.dp.toPx()
            val cy = size.height * 0.5f
            val x0 = padX; val x1 = size.width - padX
            drawLine(track, Offset(x0, cy), Offset(x1, cy), 6.dp.toPx(), cap = StrokeCap.Round)
            val cN = PadSlider.centerNode(div)
            val vx = x0 + (x1 - x0) * cur
            // заливка от нейтрали (центра или начала оси) до точки - видно, в какую сторону ушёл параметр
            val from = if (cN >= 0) PadSlider.nodeX(cN, div, size.width, padX) else x0
            drawLine(color.copy(alpha = 0.5f), Offset(from, cy), Offset(vx, cy), 6.dp.toPx(), cap = StrokeCap.Round)
            for (i in 0..div) {
                val nx = PadSlider.nodeX(i, div, size.width, padX)
                val big = i == cN
                val hh = (if (big) 10f else 5f) * density
                drawLine(outline, Offset(nx, cy - hh), Offset(nx, cy + hh), (if (big) 2f else 1f) * density)
                if (keyedNodes.getOrElse(i) { false }) {
                    drawCircle(Color.White, 5.5f * density, Offset(nx, cy))
                    drawCircle(color, 4f * density, Offset(nx, cy))
                }
            }
            // главная точка
            drawCircle(Color.White, 9.dp.toPx(), Offset(vx, cy))
            drawCircle(Color(0xFFE53935), 7.dp.toPx(), Offset(vx, cy))
        }
        val keyed = a.keyAt(frame) != null
        val kdesc = L(if (keyed) "Ключ оси на кадре: тап - обновить, долгое нажатие - снять" else "Поставить ключ оси на кадре")
        Box(Modifier.size(30.dp).combinedClickable(onClick = { vm.padKeyFrame(axis) }, onLongClick = { vm.padUnkeyFrame(axis) })
            .semantics { contentDescription = kdesc }, contentAlignment = Alignment.Center) {
            Text(if (keyed) "◆" else "◇", fontSize = 15.sp, color = if (keyed) color else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    KeyStrip(vm, a, frame, dur, color)
}

/**
 * Полоска ключей таймлайна оси: ромбы на кадрах ключей (0.8.15: цвета метки контроллера), линия - текущий кадр; тап
 * рядом с ромбом - перейти к ключу.
 */
@Composable
private fun KeyStrip(vm: MainViewModel, a: PadAxis, frame: Int, dur: Int, color: Color) {
    if (a.keys.isEmpty()) return
    val cursor = MaterialTheme.colorScheme.tertiary
    val line = MaterialTheme.colorScheme.outline
    val keys by rememberUpdatedState(a.keys)
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(a.name, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(54.dp))
        Canvas(
            Modifier.weight(1f).height(16.dp).pointerInput(dur) {
                detectTapGestures { o ->
                    val ww = size.width.toFloat().coerceAtLeast(1f)
                    val best = keys.minByOrNull { kotlin.math.abs(ww * it.frame / dur - o.x) } ?: return@detectTapGestures
                    if (kotlin.math.abs(ww * best.frame / dur - o.x) < 24.dp.toPx()) vm.setFrame(best.frame)
                }
            }
        ) {
            val cy = size.height / 2
            drawLine(line, Offset(0f, cy), Offset(size.width, cy), 1.dp.toPx())
            val r = 4.dp.toPx()
            val path = Path()
            for (k in a.keys) {
                val cx = size.width * k.frame / dur
                path.reset()
                path.moveTo(cx, cy - r); path.lineTo(cx + r, cy); path.lineTo(cx, cy + r); path.lineTo(cx - r, cy); path.close()
                drawPath(path, color)
            }
            val fx = size.width * frame / dur
            drawLine(cursor, Offset(fx, 0f), Offset(fx, size.height), 1.5.dp.toPx())
        }
    }
}

@Composable
private fun RenameDialog(name: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var text by remember { mutableStateOf(name) }
    com.vibetoon.ui.motion.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Имя контроллера") },
        text = { OutlinedTextField(text, { text = it.take(40) }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton({ onOk(text) }) { Text("Готово") } },
        dismissButton = { TextButton(onDismiss) { Text("Отмена") } }
    )
}

/** Имена осей, число делений (узлов = делений + 1) и подписи узлов; у оси Y 0 делений - одна ось (ползунок). */
@Composable
private fun AxesDialog(vm: MainViewModel, p: ParamPad, onDismiss: () -> Unit) {
    var xName by remember { mutableStateOf(p.x.name) }
    var yName by remember { mutableStateOf(p.y.name) }
    var xDiv by remember { mutableStateOf(p.x.divisions) }
    var yDiv by remember { mutableStateOf(p.y.divisions) }
    val xl = remember { mutableStateListOf<String>().apply { repeat(ParamPad.MAX_DIV + 1) { add(p.x.label(it)) } } }
    val yl = remember { mutableStateListOf<String>().apply { repeat(ParamPad.MAX_DIV + 1) { add(p.y.label(it)) } } }
    com.vibetoon.ui.motion.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Оси и деления") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AxisFields("Ось X (по горизонтали)", xName, { xName = it }, xDiv, 1, { xDiv = it }, xl)
                AxisFields("Ось Y (по вертикали)", yName, { yName = it }, yDiv, 0, { yDiv = it }, yl)
                Text("Ключи форм остаются в узлах с тем же положением. Подписи узлов - например «закрыт», «полуоткрыт», «открыт».", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton({ if (vm.padSetAxes(p.id, xName, xDiv, xl.take(xDiv + 1), yName, yDiv, yl.take(yDiv + 1))) onDismiss() }) { Text("Готово") } },
        dismissButton = { TextButton(onDismiss) { Text("Отмена") } }
    )
}

@Composable
private fun AxisFields(title: String, name: String, onName: (String) -> Unit, div: Int, minDiv: Int, onDiv: (Int) -> Unit, labels: MutableList<String>) {
    Text(title, fontSize = 13.sp)
    OutlinedTextField(name, { onName(it.take(40)) }, singleLine = true, label = { Text("Имя оси") }, modifier = Modifier.fillMaxWidth())
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Деления", fontSize = 12.sp)
        OutlinedButton({ onDiv((div - 1).coerceAtLeast(minDiv)) }, enabled = div > minDiv, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(32.dp)) { Text("−") }
        Text(if (div == 0) "—" else div.toString(), fontSize = 13.sp)
        OutlinedButton({ onDiv((div + 1).coerceAtMost(ParamPad.MAX_DIV)) }, enabled = div < ParamPad.MAX_DIV, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(32.dp)) { Text("+") }
        if (div == 0) Text("одна ось", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (div > 0) for (i in 0..div) OutlinedTextField(labels[i], { labels[i] = it.take(40) }, singleLine = true,
        label = { Text(L("Узел") + " " + (i + 1)) }, modifier = Modifier.fillMaxWidth())
}

/**
 * «Слои с сеткой»: какие слои меняет контроллер (рот: губы, зубы, кожа, внутренняя часть...). Один ключ узла хранит
 * формы всех отмеченных слоёв. Снятие отметки удаляет формы слоя (Undo вернёт). Удалённые слои и слои без сетки
 * показаны отдельно - их можно отвязать.
 */
@Composable
private fun LayerDialog(vm: MainViewModel, p0: ParamPad, onDismiss: () -> Unit) {
    val pads by vm.pads.collectAsStateWithLifecycle()
    val p = pads.firstOrNull { it.id == p0.id } ?: p0
    val list = remember { vm.padMeshLayers() }
    val bound = vm.padBoundLayers(p)
    val meshIds = remember(list) { list.mapTo(HashSet()) { it.first } }
    com.vibetoon.ui.motion.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Слои с сеткой") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text("Отметьте слои, которые меняет этот контроллер: один ключ узла записывает формы всех отмеченных слоёв.", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Сдвиг, масштаб и поворот слоя инструментом «Трансформация» при открытом контроллере тоже записываются в ключ (слой привяжется сам, сетка не нужна).", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (list.isEmpty()) Text("В проекте нет слоёв с сеткой: выберите слой, включите режим Mesh и нажмите «Авто-сетка» (или «Кисть сетки», «Точки и линии»).", fontSize = 13.sp)
                for ((id, name) in list) {
                    val on = p.target(id) != null
                    Row(Modifier.fillMaxWidth().clickable { vm.padToggleLayer(p.id, id) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(checked = on, onCheckedChange = { vm.padToggleLayer(p.id, id) })
                        Text(name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    }
                }
                // привязанные слои, которых нет среди слоёв с сеткой: удалены или без сетки - не действуют
                for ((id, name, _) in bound) if (id !in meshIds) {
                    // 0.8.12: слой без сетки с трансформациями в ключах действует (сдвиг, масштаб, поворот)
                    val xfOnly = name != null && (p.target(id)?.xfCount ?: 0) > 0
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text((name ?: L("Слой удалён")) + " — " + (if (xfOnly) L("только трансформация") else L("не действует")), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (xfOnly) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                        TextButton({ vm.padToggleLayer(p.id, id) }) { Text("Отвязать") }
                    }
                }
                if (p.keyedCount > 0) Text("Снятие отметки удаляет формы этого слоя (Undo вернёт). Новый слой получает формы при следующем ADD KEY.", fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Готово") } },
        dismissButton = { TextButton({ vm.padBindSelection(p.id) }) { Text("Привязать выделенные") } }
    )
}
