package com.vibetoon.ui.inspector

import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Link
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import com.vibetoon.ui.motion.AlertDialog
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import com.vibetoon.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibetoon.data.FontEntry
import com.vibetoon.domain.project.Clip
import com.vibetoon.domain.anim.TextFxTracks
import com.vibetoon.domain.project.TextFx
import com.vibetoon.domain.project.TextPathMath
import com.vibetoon.ui.ColorAdjust
import com.vibetoon.ui.InspectorState
import com.vibetoon.ui.MAX_GRADIENT_STOPS
import com.vibetoon.ui.MainViewModel
import com.vibetoon.ui.Prop
import com.vibetoon.ui.TextState
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import com.vibetoon.ui.shell.coachTarget

private const val TAB_TRANSFORM = "Трансформация"
private const val TAB_TEXT = "Текст"
private const val TAB_CLIP = "Клип"
private const val TAB_COLOR = "Цветокоррекция"
private const val TAB_EFFECTS = "Эффекты"
private const val TAB_TIME = "Время"
private const val TAB_VOLUME = "Громкость"
private const val TAB_CROP = "Обрезка"
// спринт 45: заглушка рисования убрана (рисование - инструменты кисти), «Обрезка» - настоящая вкладка
private val STUB_TABS = listOf(TAB_CROP, TAB_EFFECTS)

private val EFFECTS = listOf(
    "Gaussian Blur", "Adjustments", "Pixelate", "Chroma Key", "Sharpness", "Halftone", "Turbulent Displace", "Bones",
    "Mesh", "Perspective", "Warp", "Stroke", "Drop Shadow", "Noise", "Orient Along Motion Path", "Spin", "Parallax"
)

/** Заготовка вкладки эффектов: список пуст, «+» предлагает эффекты (пока заглушки). */
@Composable
private fun EffectsTab(vm: MainViewModel) {
    val stub = com.vibetoon.ui.shell.LocalStub.current
    var menu by remember { mutableStateOf(false) }
    val turb by vm.turb.collectAsStateWithLifecycle()
    val boneStrength by vm.boneStrength.collectAsStateWithLifecycle()
    val layerFx by vm.layerEffects.collectAsStateWithLifecycle()
    val groupFxInfo by vm.groupFxInfo.collectAsStateWithLifecycle()
    val groupFxBlocked by vm.groupFxBlocked.collectAsStateWithLifecycle()
    val fxLibrary by vm.fxLibrary.collectAsStateWithLifecycle()
    // 0.5.9 (дополнение): выделенные кадры покадрового слоя - эффект можно применить сразу к ним
    val cellPick by vm.cellPick.collectAsStateWithLifecycle()
    val selectedId by vm.selected.collectAsStateWithLifecycle()
    val framePick = cellPick?.takeIf { it.first == selectedId }?.second?.size ?: 0
    val playing by vm.playing.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // 0.7.4: во время Play эффекты не меняются - плашка с кнопкой «Пауза» (правка в Play - то же сообщение внизу)
        if (playing) androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)) {
            Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(com.vibetoon.domain.ui.EffectPlayGuard.BANNER, fontSize = 12.sp, color = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.weight(1f))
                androidx.compose.material3.TextButton(onClick = { vm.pause() }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    Text("Пауза", fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
            }
        }
        boneStrength?.let { s ->
            TurbSlider("Strength кости (вес при скининге)", s, 0f..1f, "%.2f".format(s)) { vm.setBoneStrength(it) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Turbulent Displace", fontSize = 13.sp, modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(checked = turb != null, onCheckedChange = { vm.toggleTurb() })
        }
        turb?.let { t ->
            TurbSlider("Intensity, %", t.intensity, 0f..30f, "%.1f".format(t.intensity)) { vm.setTurbParam(0, it) }
            TurbSlider("Size", t.size, 1f..40f, "%.0f".format(t.size)) { vm.setTurbParam(1, it) }
            TurbSlider("Complexity", t.complexity.toFloat(), 1f..6f, t.complexity.toString()) { vm.setTurbParam(2, it) }
            TurbSlider("Line Boil, кадров (0 - выкл)", t.boil.toFloat(), 0f..24f, t.boil.toString()) { vm.setTurbParam(3, it) }
        }
        if (groupFxInfo.isNotEmpty()) Text(groupFxInfo, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
        if (groupFxInfo.isNotEmpty() && !groupFxBlocked) androidx.compose.material3.OutlinedButton(
            onClick = vm::keyGroupEffects, enabled = !groupFxBlocked && layerFx.isNotEmpty(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp)
        ) { Text("Ключи эффектов на вложенных слоях", fontSize = 12.sp) }
        if (groupFxInfo.isNotEmpty() && !groupFxBlocked) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            androidx.compose.material3.OutlinedButton(onClick = { vm.moveGroupEffectKeys(-1) }, enabled = !groupFxBlocked) { Text("Ключ −1", fontSize = 12.sp) }
            androidx.compose.material3.OutlinedButton(onClick = { vm.moveGroupEffectKeys(1) }, enabled = !groupFxBlocked) { Text("Ключ +1", fontSize = 12.sp) }
            androidx.compose.material3.OutlinedButton(onClick = vm::deleteGroupEffectKeys, enabled = !groupFxBlocked) { Text("Удалить ключи", fontSize = 12.sp) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Эффекты слоя", fontSize = 13.sp, modifier = Modifier.weight(1f))
            androidx.compose.material3.Button(
                onClick = { vm.openFxLibrary(true) },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) { Text("+ Добавить эффект", fontSize = 12.sp, maxLines = 1, softWrap = false) }
        }
        if (framePick > 0) Text(
            "Выделено кадров: $framePick - новый эффект добавится только на них",
            fontSize = 12.sp, color = com.vibetoon.ui.timeline.PICKED_CELL_COLOR
        )
        if (layerFx.isEmpty()) Text(
            "Эффектов нет. Нажмите «+ Добавить эффект»: Хромакей, Размытие, Цветокоррекция, Пикселизация, Свечение, Тень и другие. Цепочка применяется сверху вниз.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
        layerFx.forEachIndexed { idx, e ->
            val def = com.vibetoon.domain.anim.EffectMath.def(e.type) ?: return@forEachIndexed
            androidx.compose.material3.Card(colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                // 0.6.4: карточка эффекта - миниатюра, название и группа; касание шапки сворачивает настройки
                var open by remember(idx, e.type) { mutableStateOf(true) }
                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // 0.7.4: выключенный «глазиком» эффект - бледная шапка; параметры и ключи остаются
                        val dimmed = if (e.enabled) 1f else 0.45f
                        Row(Modifier.weight(1f).clickable { open = !open }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EffectThumb(def.type, Modifier.size(44.dp).alpha(dimmed))
                            Column(Modifier.weight(1f)) {
                                Text("${idx + 1}. ${com.vibetoon.ui.i18n.L(def.title)}", fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 2,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = dimmed))
                                Text((if (open) "▾ " else "▸ ") + com.vibetoon.ui.i18n.L(def.category.title), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f * dimmed), maxLines = 1)
                            }
                        }
                        // 0.7.4: «глазик» - вкл/выкл эффекта (как видимость слоя), одна запись Undo
                        androidx.compose.material3.IconButton(onClick = { vm.toggleEffectEnabled(idx) }, modifier = Modifier.size(32.dp).coachTarget("Видимость эффекта")) {
                            androidx.compose.material3.Icon(
                                if (e.enabled) androidx.compose.material.icons.Icons.Default.Visibility else androidx.compose.material.icons.Icons.Default.VisibilityOff,
                                com.vibetoon.ui.i18n.L("Видимость эффекта"),
                                tint = if (e.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                            )
                        }
                        // 0.7.4: «Выше» / «Ниже» - столбиком (место под «глазик», название на узкой панели телефона не сжимается)
                        Column {
                            androidx.compose.material3.IconButton(onClick = { vm.moveEffect(idx, -1) }, enabled = idx > 0, modifier = Modifier.size(width = 32.dp, height = 24.dp)) {
                                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.KeyboardArrowUp, com.vibetoon.ui.i18n.L("Выше"))
                            }
                            androidx.compose.material3.IconButton(onClick = { vm.moveEffect(idx, 1) }, enabled = idx < layerFx.lastIndex, modifier = Modifier.size(width = 32.dp, height = 24.dp)) {
                                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.KeyboardArrowDown, com.vibetoon.ui.i18n.L("Ниже"))
                            }
                        }
                        androidx.compose.material3.IconButton(onClick = { vm.removeEffect(idx) }, modifier = Modifier.size(32.dp)) {
                            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.Delete, com.vibetoon.ui.i18n.L("Удалить эффект"))
                        }
                    }
                    if (!e.enabled) Text("Эффект выключен: параметры и ключи сохранены - значок глаза включит его снова", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    if (open) {
                    if (def.hint.isNotEmpty()) Text(com.vibetoon.ui.i18n.L(def.hint), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    // 0.5.9 (дополнение): на каких кадрах эффект; применить к выделенным кадрам / ко всем - одной правкой (Undo)
                    val scoped = e.cells
                    if (scoped != null || framePick > 0) Row(
                        Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (scoped != null) "На кадрах: ${scoped.size}" else "На всех кадрах", fontSize = 11.sp,
                            color = if (scoped != null) com.vibetoon.ui.timeline.PICKED_CELL_COLOR else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        if (framePick > 0) OutlinedButton(
                            onClick = { vm.applyEffectToPickedFrames(idx) },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(30.dp)
                        ) { Text("На выделенные кадры ($framePick)", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        if (scoped != null) OutlinedButton(
                            onClick = { vm.applyEffectToAllFrames(idx) },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(30.dp)
                        ) { Text("На все кадры", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    }
                    if (def.colorAt >= 0) {
                        val at = def.colorAt
                        val col = Color(e.p[at], e.p[at + 1], e.p[at + 2])
                        var wheel by remember(idx) { mutableStateOf(false) }
                        if (wheel) ColorPickerDialog(
                            initial = 0xFF000000L or (((e.p[at] * 255f).toInt().toLong() and 0xFF) shl 16) or (((e.p[at + 1] * 255f).toInt().toLong() and 0xFF) shl 8) or ((e.p[at + 2] * 255f).toInt().toLong() and 0xFF),
                            onColor = { c -> vm.setEffectColor(idx, c) },
                            onEyedropper = { wheel = false; vm.pickEffectColor(idx) },
                            onDismiss = { wheel = false }
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(28.dp).background(col, androidx.compose.foundation.shape.CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, androidx.compose.foundation.shape.CircleShape))
                            androidx.compose.material3.OutlinedButton(
                                onClick = { wheel = true },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(30.dp)
                            ) { Text("Круг", fontSize = 12.sp) }
                            androidx.compose.material3.OutlinedButton(
                                onClick = { vm.pickEffectColor(idx) },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(30.dp)
                            ) { Text("Пипетка", fontSize = 12.sp) }
                            for (sw in listOf(0xFF00C853L, 0xFF2962FFL, 0xFFFFFFFFL, 0xFF000000L, 0xFFFF1744L)) {
                                Box(
                                    Modifier.size(24.dp).background(Color(sw.toInt()), androidx.compose.foundation.shape.CircleShape)
                                        .border(1.dp, MaterialTheme.colorScheme.outline, androidx.compose.foundation.shape.CircleShape)
                                        .clickable { vm.setEffectColor(idx, sw) }
                                )
                            }
                        }
                    }
                    def.params.forEachIndexed { pi, p ->
                        val isColor = def.colorAt >= 0 && pi in def.colorAt..def.colorAt + 2
                        if (isColor) Unit
                        else if (p.options.isNotEmpty()) {
                            // дискретный выбор (волна Swing): чипы вместо ползунка
                            val cur = kotlin.math.round(e.p[pi]).toInt()
                            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(p.name, fontSize = 12.sp)
                                p.options.forEachIndexed { oi, label ->
                                    androidx.compose.material3.FilterChip(selected = cur == oi, onClick = { vm.setEffectParam(idx, pi, oi.toFloat()) },
                                        label = { Text(label, fontSize = 12.sp) })
                                }
                            }
                        } else TurbSlider(p.name, e.p[pi], p.min..p.max, if (p.whole) "%.0f".format(e.p[pi]) else if (p.name.contains("°")) "%.1f°".format(e.p[pi]) else "%.2f".format(e.p[pi])) {
                            vm.setEffectParam(idx, pi, if (p.whole) kotlin.math.round(it) else it)   // Спринт 35: целые параметры (октавы, зерно, цикл)
                        }
                    }
                    // 0.6.5: свой путь прямо в эффекте - нарисовать или выбрать слой «Путь»; пунктир фигуры - на холсте
                    if (e.type == com.vibetoon.domain.anim.EffectMath.MOVE_PATH) MovePathTools(vm, e, selectedId)
                    // 0.7.3: сторона контура, течение и свои цвета «Контурного градиента»
                    if (e.type == com.vibetoon.domain.anim.EffectMath.CONTOUR_GRADIENT) ContourStyleTools(vm, idx, e)
                    }
                }
            }
        }
    }
    if (fxLibrary) EffectLibraryDialog(onPick = { vm.addEffect(it) }, onDismiss = { vm.openFxLibrary(false) })
}

/**
 * 0.7.3: «Контурный градиент» - «Сторона» (Внутри / Снаружи / Оба), «Течение» (Волной / По очереди) и, у палитры
 * «Свои цвета», до 5 цветов: касание кружка - круг цветов с пипеткой, «+ Цвет» / «Убрать цвет». Без ключей: одна запись
 * Undo, действует на холсте, в Play, при протяжке и в экспорте.
 */
@Composable
private fun ContourStyleTools(vm: MainViewModel, idx: Int, e: com.vibetoon.domain.anim.Effect) {
    val cs = com.vibetoon.domain.anim.ContourStyle
    val side = cs.side(e)
    val flow = cs.flow(e)
    Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Сторона", fontSize = 12.sp)
        cs.SIDES.forEachIndexed { i, label ->
            androidx.compose.material3.FilterChip(selected = side == i, onClick = { vm.setContourSide(idx, i) }, label = { Text(label, fontSize = 12.sp, maxLines = 1, softWrap = false) })
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Течение", fontSize = 12.sp)
        cs.FLOWS.forEachIndexed { i, label ->
            androidx.compose.material3.FilterChip(selected = flow == i, onClick = { vm.setContourFlow(idx, i) }, label = { Text(label, fontSize = 12.sp, maxLines = 1, softWrap = false) })
        }
    }
    if (!cs.custom(e)) return
    val colors = cs.shownColors(e)
    var slot by remember(idx) { mutableStateOf(-1) }
    var removeAt by remember(idx) { mutableStateOf(colors.lastIndex) }
    if (slot in colors.indices) ColorPickerDialog(
        initial = 0xFF000000L or (colors[slot].toLong() and 0xFFFFFFL),
        onColor = { c -> vm.setContourColor(idx, slot, c) },
        onEyedropper = { val s0 = slot; slot = -1; vm.pickContourColor(idx, s0) },
        onDismiss = { slot = -1 }
    )
    Text("Свои цвета: ${colors.size} из ${cs.MAX_COLORS} - коснитесь кружка, чтобы сменить цвет", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
    Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        colors.forEachIndexed { i, rgb ->
            val picked = i == removeAt.coerceIn(0, colors.lastIndex)
            Box(
                Modifier.size(30.dp).background(Color(0xFF000000.toInt() or rgb), androidx.compose.foundation.shape.CircleShape)
                    .border(if (picked) 3.dp else 1.dp, if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, androidx.compose.foundation.shape.CircleShape)
                    .clickable { removeAt = i; slot = i }
            )
        }
        val pad = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp)
        OutlinedButton(onClick = { vm.addContourColor(idx) }, enabled = colors.size < cs.MAX_COLORS, contentPadding = pad, modifier = Modifier.height(30.dp)) {
            Text("+ Цвет", fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
        OutlinedButton(onClick = { vm.removeContourColor(idx, removeAt.coerceIn(0, colors.lastIndex)); removeAt = (colors.size - 2).coerceAtLeast(0) },
            enabled = colors.size > cs.MIN_COLORS, contentPadding = pad, modifier = Modifier.height(30.dp)) {
            Text("Убрать цвет", fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
    }
}

/** 0.6.5: «Движение по пути» - свой путь: «Нарисовать путь» (жест по холсту), выбор слоя «Путь», связь и «Отцепить». */
@Composable
private fun MovePathTools(vm: MainViewModel, e: com.vibetoon.domain.anim.Effect, selectedId: Int?) {
    val drawing by vm.fxPathDraw.collectAsStateWithLifecycle()
    val revision by vm.pathRevision.collectAsStateWithLifecycle()
    val custom = com.vibetoon.domain.anim.MovePath.custom(e.p)
    val link = remember(selectedId, revision, e) { selectedId?.let { vm.movePathLayer(it) } }
    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    Text(
        when {
            drawing -> "Проведите пальцем по холсту: это будет путь слоя"
            custom && link != null -> "Свой путь: слой «${link.second}» - слой едет по нему"
            custom -> "Свой путь не задан: нарисуйте его или выберите слой «Путь»"
            link != null -> "Слой ещё и прикреплён к пути «${link.second}»: смещения складываются"
            else -> "Пунктир на холсте - фигура и размер пути"
        },
        fontSize = 11.sp, color = if (custom && link == null) MaterialTheme.colorScheme.error else dim
    )
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        val pad = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp)
        if (drawing) androidx.compose.material3.Button(onClick = { vm.drawMovePath(false) }, contentPadding = pad, modifier = Modifier.height(30.dp)) {
            Text("Отменить рисование", fontSize = 12.sp, maxLines = 1, softWrap = false)
        } else androidx.compose.material3.Button(onClick = { vm.drawMovePath(true) }, contentPadding = pad, modifier = Modifier.height(30.dp)) {
            Text(if (link != null && custom) "Перерисовать путь" else "Нарисовать путь", fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
        Box {
            OutlinedButton(onClick = { menu = true }, contentPadding = pad, modifier = Modifier.height(30.dp)) {
                Text("Выбрать слой «Путь»", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
            androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                val paths = remember(revision, menu) { vm.pathLayers() }
                if (paths.isEmpty()) androidx.compose.material3.DropdownMenuItem(text = { Text("Слоёв «Путь» нет - нарисуйте путь", fontSize = 12.sp) }, onClick = { menu = false; vm.drawMovePath(true) })
                for ((pid, name) in paths) androidx.compose.material3.DropdownMenuItem(text = { Text(name, fontSize = 13.sp) }, onClick = { menu = false; vm.chooseMovePath(pid) })
            }
        }
        if (link != null && selectedId != null) OutlinedButton(onClick = { vm.detachFromPath(selectedId) }, contentPadding = pad, modifier = Modifier.height(30.dp)) {
            Text("Отцепить от пути", fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun TurbSlider(title: String, value: Float, range: ClosedFloatingPointRange<Float>, label: String, onValue: (Float) -> Unit) {
    ScrubSlider(title, value, range, label, onValue)
}

/** Цвета текста для быстрого выбора (ARGB). */
private val TEXT_COLORS = listOf(
    0xFF000000L, 0xFFFFFFFFL, 0xFFE53935L, 0xFFFB8C00L, 0xFFFDD835L,
    0xFF43A047L, 0xFF00ACC1L, 0xFF1E88E5L, 0xFF8E24AAL, 0xFFEC407AL
)

/**
 * Панель "Инспектор" под таймлайном. Вкладки: "Трансформация" (X, Y, Scale X/Y с цепочкой, Rotation,
 * Opacity), "Текст" (появляется, когда выделен текстовый слой), "Обрезка" (спринт 45) и "Эффекты". Числа в полях и положение слоя на холсте синхронизированы в обе стороны.
 */
@Composable
fun InspectorPanel(vm: MainViewModel, modifier: Modifier = Modifier) {
    val state by vm.inspector.collectAsStateWithLifecycle()
    val playing by vm.playing.collectAsStateWithLifecycle()
    val uniform by vm.uniformScale.collectAsStateWithLifecycle()
    val textState by vm.textState.collectAsStateWithLifecycle()
    val fontList by vm.fontList.collectAsStateWithLifecycle()
    val selectedId by vm.selected.collectAsStateWithLifecycle()
    val clips by vm.clips.collectAsStateWithLifecycle()
    val colors by vm.colors.collectAsStateWithLifecycle()
    val animation by vm.animation.collectAsStateWithLifecycle()
    var tabName by rememberSaveable { mutableStateOf(TAB_TRANSFORM) }

    val isSymbol = selectedId?.let { vm.isSymbolInstance(it) } == true
    val isAudio = selectedId?.let { vm.hasSound(it) } == true   // пакет 11: и у видео - его звук
    val tabs = buildList {
        add(TAB_TRANSFORM)
        if (isSymbol) add(TAB_TIME)
        if (isAudio) add(TAB_VOLUME)
        if (textState != null) add(TAB_TEXT)
        add(TAB_CLIP)
        add(TAB_COLOR)
        addAll(STUB_TABS)
    }
    // Выделили текст - открываем вкладку "Текст"; сняли выделение - возвращаемся к трансформации
    LaunchedEffect(textState?.id) {
        tabName = if (textState != null) TAB_TEXT else if (tabName == TAB_TEXT) TAB_TRANSFORM else tabName
    }
    // выбрали экземпляр символа - открывается «Время»; ушли с него - обратно к трансформации
    LaunchedEffect(isSymbol) { tabName = if (isSymbol) TAB_TIME else if (tabName == TAB_TIME) TAB_TRANSFORM else tabName }
    // спринт 54: индекс только в границах текущего списка (вкладки «Время»/«Громкость»/«Текст» появляются и пропадают)
    val lastIndex = remember { intArrayOf(0) }
    val selectedIndex = com.vibetoon.domain.ui.TabIndex.indexOf(tabs, tabName, lastIndex[0]).also { lastIndex[0] = it }

    val pickFont = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFont(uri)
    }

    Column(modifier.fillMaxWidth()) {
        // ScrollableTabRow: названия вкладок целиком, даже на узком телефоне
        com.vibetoon.ui.shell.SafeScrollableTabRow(selectedTabIndex = selectedIndex, tabCount = tabs.size, edgePadding = 0.dp) {
            tabs.forEachIndexed { i, title ->
                Tab(
                    // 0.3.6: цели уроков - вкладки свойств (в ряду с прокруткой: урок подскажет, куда листать ряд)
                    modifier = when (title) {
                        TAB_TRANSFORM -> Modifier.coachTarget("props:transform")
                        TAB_EFFECTS -> Modifier.coachTarget("props:effects")
                        TAB_CROP -> Modifier.coachTarget("props:crop")
                        TAB_CLIP -> Modifier.coachTarget("props:clip")   // 0.7.1: урок «Расширение клипа» - скорость клипа
                        else -> Modifier
                    },
                    selected = selectedIndex == i,
                    onClick = { tabName = title },
                    text = { Text(title, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                )
            }
        }
        Box(Modifier.fillMaxWidth().padding(top = 8.dp).coachTarget("props:sliders")) {
            when (tabs.getOrNull(selectedIndex)) {
                TAB_TRANSFORM -> TransformTab(state, playing, uniform, vm)
                TAB_TIME -> selectedId?.let { com.vibetoon.ui.SymbolTimeTab(vm, it) }
                TAB_VOLUME -> selectedId?.let { VolumeTab(vm, it, vm.frame.collectAsStateWithLifecycle().value) }
                TAB_TEXT -> textState?.let { TextTab(it, fontList, vm) { pickFont.launch(arrayOf("*/*")) } }
                TAB_CLIP -> ClipTab(vm, selectedId, clips, animation.settings.durationFrames, !playing)
                TAB_COLOR -> ColorTab(vm, selectedId, colors)
                TAB_EFFECTS -> EffectsTab(vm)
                TAB_CROP -> CropTab(vm, selectedId, !playing)
                else -> Unit
            }
        }
    }
}

/**
 * Спринт 45: вкладка «Обрезка». Рамка видимой части картинки слоя (PNG, рисунок, текст, видео, слой PSD): отступы краёв
 * ползунками, «По содержимому» - рамка по непрозрачным пикселям. Изменения сразу видны на холсте (черновик), в проект
 * попадают кнопкой «Применить» (одна запись Undo). Файл не меняется: «Сбросить» + «Применить» возвращают картинку целиком.
 */
@Composable
private fun CropTab(vm: MainViewModel, selectedId: Int?, enabled: Boolean) {
    val draft by vm.cropDraft.collectAsStateWithLifecycle()
    val lprops by vm.layerPropsState.collectAsStateWithLifecycle()
    val muted = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    if (selectedId == null || !vm.croppable(selectedId)) {
        Text("Выберите слой-картинку: обрезка работает с PNG, рисунками, текстом, видео и слоями PSD",
            fontSize = 13.sp, color = muted, modifier = Modifier.padding(8.dp))
        return
    }
    val id = selectedId
    // ушли со вкладки или со слоя - неприменённая рамка отбрасывается
    androidx.compose.runtime.DisposableEffect(id) { onDispose { vm.cancelCropDraft() } }
    val applied = remember(lprops, id) { vm.cropOf(id) }
    val pending = draft?.takeIf { it.first == id }
    val c = (if (pending != null) pending.second else applied) ?: com.vibetoon.domain.model.LayerCrop.FULL
    val src = remember(lprops, id) { vm.cropSourceSize(id) }
    val (pw, ph) = c.pixelSize(src.first.coerceAtLeast(1), src.second.coerceAtLeast(1))
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(horizontal = 4.dp)) {
        Text(if (src.first > 0) "Видимая часть: $pw×$ph px из ${src.first}×${src.second}" else "Видимая часть картинки",
            fontSize = 12.sp, maxLines = 1)
        // отступы краёв в долях картинки: слева/сверху - сам край, справа/снизу - 1 - край
        val edges = listOf("Слева" to c.l, "Сверху" to c.t, "Справа" to 1f - c.r, "Снизу" to 1f - c.b)
        edges.forEachIndexed { edge, (title, inset) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, fontSize = 12.sp, maxLines = 1, modifier = Modifier.width(60.dp))
                Slider(
                    value = inset.coerceIn(0f, 0.99f), valueRange = 0f..0.99f, enabled = enabled,
                    onValueChange = { v -> vm.setCropEdge(id, edge, if (edge < 2) v else 1f - v) },
                    modifier = Modifier.weight(1f)
                )
                Text("${(inset * 100).toInt()} %", fontSize = 11.sp, color = muted, maxLines = 1)
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { vm.cropToContent(id) }, enabled = enabled) { Text("По содержимому", fontSize = 12.sp, maxLines = 1) }
            OutlinedButton(onClick = { vm.resetCropDraft(id) }, enabled = enabled && (applied != null || pending?.second != null)) { Text("Сбросить", fontSize = 12.sp, maxLines = 1) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = vm::cancelCropDraft, enabled = pending != null) { Text("Отмена", fontSize = 12.sp, maxLines = 1) }
            androidx.compose.material3.Button(onClick = { vm.applyCrop(id) }, enabled = enabled && pending != null) { Text("Применить", fontSize = 12.sp, maxLines = 1) }
        }
        Text(if (pending != null) "Рамка на холсте - предпросмотр: нажмите «Применить», чтобы сохранить обрезку"
            else "Файл картинки не меняется: края скрываются на холсте и в экспорте и едут вместе с поворотом, сеткой и анимацией",
            fontSize = 10.sp, color = muted)
    }
}

@Composable
private fun TransformTab(s: InspectorState?, playing: Boolean, uniform: Boolean, vm: MainViewModel) {
    if (s == null) {
        Text(
            "Выберите слой или группу на холсте или в списке слоёв",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            modifier = Modifier.padding(8.dp)
        )
        return
    }
    val on = !playing
    var showParent by remember { mutableStateOf(false) }
    val links by vm.links.collectAsStateWithLifecycle()
    val parent = links[s.id]
    val bones by vm.bones.collectAsStateWithLifecycle()
    val parentBone = bones.firstOrNull { it.id == parent }
    val parentName = if (parentBone != null) com.vibetoon.ui.i18n.boneDisplayName(parentBone.name)
        else parent?.let { vm.layerName(it) }.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            if (s.count > 1) "Выбрано: ${s.count} (правка применяется ко всем)" else if (s.isGroup) "Группа: ${s.name}" else "Слой: ${s.name}",
            fontSize = 12.sp, maxLines = 1,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
        // 0.4.1: подсказка камеры - сцена в кадре едет в обратную сторону, это логика камеры, а не ошибка
        if (s.count == 1 && !s.isGroup && vm.layerType(s.id) == "Камера") Text(
            "Камера: двигаете камеру вправо - сцена в кадре едет влево, приближаете - всё становится крупнее. Это логика камеры, а не ошибка: сцена стоит, двигается взгляд",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth()
        )
        // спринт 44: кривая только выбранного ключа (тап по ромбу или плейхед на ключе)
        if (s.count == 1) com.vibetoon.ui.timeline.KeyCurveSection(vm, s.id)
        // спринт 46: ключи времени символа - те же пресеты и «График…»
        if (s.count == 1) com.vibetoon.ui.timeline.TimeKeysCurveSection(vm, s.id)
        // спринт 45: несколько ромбов (в том числе на разных слоях) - одна кривая всему набору
        com.vibetoon.ui.timeline.SelectedKeysCurveSection(vm)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            NumberField("X", s.x, "px", on, { vm.setProperty(Prop.X, it) }, Modifier.weight(1f), perPx = 1f)
            NumberField("Y", s.y, "px", on, { vm.setProperty(Prop.Y, it) }, Modifier.weight(1f), perPx = 1f)
            NumberField("Rotation", s.rotationDeg, "°", on, { vm.setProperty(Prop.ROTATION, it) }, Modifier.weight(1f), perPx = 0.5f)
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.fillMaxWidth()
        ) {
            NumberField("Scale X", s.scaleXPct, "%", on, { vm.setProperty(Prop.SCALE_X, it) }, Modifier.weight(1f), perPx = 0.5f, min = 1f)
            // Цепочка: пропорциональный масштаб или ScaleX и ScaleY отдельно
            FilterChip(
                selected = uniform,
                onClick = vm::toggleUniformScale,
                label = { Icon(if (uniform) Icons.Default.Link else Icons.Default.LinkOff, com.vibetoon.ui.i18n.L("Пропорции"), Modifier.size(18.dp)) }
            )
            NumberField("Scale Y", s.scaleYPct, "%", on, { vm.setProperty(Prop.SCALE_Y, it) }, Modifier.weight(1f), perPx = 0.5f, min = 1f)
            NumberField("Opacity", s.opacityPct, "%", on, { vm.setProperty(Prop.OPACITY, it) }, Modifier.weight(1f), perPx = 0.3f, min = 0f, max = 100f)
        }
        // глубина для параллакса слоя-камеры: 0 - на плоскости камеры, больше - дальше
        if (s.count == 1) {
            val depth = vm.layerPropsOf(s.id).depth
            NumberField("Глубина (параллакс)", depth, "", on, { vm.setDepth(s.id, it) }, Modifier.fillMaxWidth().coachTarget("Глубина (параллакс)"), perPx = 0.02f, min = -0.5f, max = 5f)
        }
        // Опорная точка (пивот): перетаскивается на холсте, здесь - координаты и быстрые действия
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            NumberField("Пивот X", s.pivotX, "px", on, { vm.setPivot(s.id, it, s.pivotY) }, Modifier.weight(1f), perPx = 1f)
            NumberField("Пивот Y", s.pivotY, "px", on, { vm.setPivot(s.id, s.pivotX, it) }, Modifier.weight(1f), perPx = 1f)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = vm::pivotToCenter, enabled = on, modifier = Modifier.weight(1f).height(36.dp).coachTarget("Пивот в центр")) {   // 0.4.3: цель урока
                Text("Пивот в центр", fontSize = 12.sp, maxLines = 1)
            }
            OutlinedButton(onClick = vm::pivotReset, enabled = on, modifier = Modifier.weight(1f).height(36.dp)) {
                Text("Пивот по умолчанию", fontSize = 12.sp, maxLines = 1)
            }
        }
        Text(
            "Совет: зажмите число и потяните вправо или влево",
            fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
        )
        if (parent != null && s.count == 1) OutlinedButton(onClick = { vm.setParent(null) }, modifier = Modifier.fillMaxWidth().height(36.dp).coachTarget("Без родителя (Unparent)")) {   // 0.5.3: цель урока иерархии
            Text("Без родителя (Unparent)", fontSize = 13.sp, maxLines = 1)
        }
        OutlinedButton(onClick = { showParent = true }, enabled = on, modifier = Modifier.fillMaxWidth().height(40.dp).coachTarget("Привязать к родителю (Parent)")) {   // 0.5.3: цель урока иерархии
            Text(
                if (parent != null && s.count == 1) "Родитель: $parentName" else "Привязать к родителю (Parent)",
                fontSize = 13.sp, maxLines = 1
            )
        }
    }
    if (showParent) {
        val candidates = remember(s.id, s.count) { vm.parentCandidates() }
        AlertDialog(
            onDismissRequest = { showParent = false },
            title = { Text("Родитель") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        "Слой повторяет сдвиг, поворот и масштаб родителя (глаза двигаются вместе с головой).",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                    if (parent != null) {
                        TextButton({ vm.setParent(null); showParent = false }) { Text("Отвязать") }
                    }
                    for ((id, name) in candidates) {
                        androidx.compose.material3.Text(
                            bones.firstOrNull { it.id == id }?.let { com.vibetoon.ui.i18n.boneDisplayName(it.name) } ?: name,
                            fontSize = 14.sp, maxLines = 1,
                            modifier = Modifier.fillMaxWidth()
                                .clickable { vm.setParent(id); showParent = false }
                                .padding(vertical = 10.dp, horizontal = 4.dp)
                        )
                    }
                }
            },
            confirmButton = { TextButton({ showParent = false }) { Text("Закрыть") } }
        )
    }
}

/**
 * Вкладка "Клип": границы клипа на таймлайне (то же, что перетаскивание краёв полоски) и ретайминг:
 * скорость, реверс, стоп-кадр. Настройки ретайминга сохраняются в проекте и применятся к видео и
 * аудио, когда появится их воспроизведение внутри приложения.
 */
@Composable
private fun ClipTab(vm: MainViewModel, id: Int?, clips: Map<Int, Clip>, duration: Int, enabled: Boolean) {
    if (id == null) {
        Text("Выберите слой или группу", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(8.dp))
        return
    }
    val clip = clips[id] ?: vm.clipOf(id)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            NumberField("Начало (кадр)", clip.start.toFloat(), "fr", enabled, { vm.setClip(id, it.toInt(), clip.end) }, Modifier.weight(1f), perPx = 0.2f, min = 0f, max = (duration - 1).toFloat())
            NumberField("Конец (кадр)", clip.end.toFloat(), "fr", enabled, { vm.setClip(id, clip.start, it.toInt()) }, Modifier.weight(1f), perPx = 0.2f, min = 1f, max = duration.toFloat())
        }
        ClipSpeedControl(vm, id, vm.clipSpeedOf(id), enabled)
        KeyTempoControl(vm, enabled)
        // 0.6.9: векторные значки в одном стиле вместо эмодзи; перенос строки - подписи не обрезаются на узкой панели
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = clip.reverse, onClick = vm::toggleClipReverse, enabled = enabled, label = { com.vibetoon.ui.IconText(Icons.Default.FastRewind, "Реверс", 14.sp) })
            FilterChip(selected = clip.freeze, onClick = vm::toggleClipFreeze, enabled = enabled, label = { com.vibetoon.ui.IconText(Icons.Default.AcUnit, "Стоп-кадр", 14.sp) })
            FilterChip(selected = clip.loop, onClick = vm::toggleClipLoop, enabled = enabled, label = { com.vibetoon.ui.IconText(Icons.Default.Repeat, "Цикл", 14.sp) })
        }
        Text(
            "Края клипа тянутся пальцем на таймлайне, выбранный клип можно перетащить за середину. " +
                "Скорость 0.10x–3.0x: у звука и видео играет источник, у анимированного слоя пересчитывается время всех его ключей, рисунков и ключей времени символа (плашка растягивается, проект при нужде продлевается). " +
                "Реверс работает для звука и видео; Цикл повторяет клип до конца проекта или сцены.",
            fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
        )
    }
}

/**
 * 0.8.17: «Растянуть ×2» и «Сжать ÷2» для выделенных ключей - здесь, рядом со скоростью клипа (раньше - в строке
 * действий с ключами на таймлайне, где они перегружали панель). Нужно 2 и больше выделенных ключей.
 */
@Composable
private fun KeyTempoControl(vm: MainViewModel, enabled: Boolean) {
    val keySel by vm.keySelection.collectAsStateWithLifecycle()
    val ok = enabled && com.vibetoon.domain.anim.KeyTempo.canStretch(keySel.size)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Темп выделенных ключей", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.coachTarget("props:tempo")) {
            OutlinedButton(onClick = { vm.stretchSelectedKeys(com.vibetoon.domain.anim.KeyTempo.STRETCH) }, enabled = ok) { Text("Растянуть ×2", fontSize = 12.sp, maxLines = 1) }
            OutlinedButton(onClick = { vm.stretchSelectedKeys(com.vibetoon.domain.anim.KeyTempo.COMPRESS) }, enabled = ok) { Text("Сжать ÷2", fontSize = 12.sp, maxLines = 1) }
        }
        if (!com.vibetoon.domain.anim.KeyTempo.canStretch(keySel.size)) Text("Выделите на таймлайне 2 и больше ключей", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
    }
}

/**
 * Спринт 54: скорость 0.10x–3.0x как в Alight Motion: плавный ползунок (логарифмическая шкала, значение видно во время
 * перетаскивания, применяется при отпускании - одна запись Undo), точные − / + по 0.05x и быстрые пресеты.
 */
@Composable
private fun ClipSpeedControl(vm: MainViewModel, id: Int, applied: Float, enabled: Boolean) {
    var pos by remember(id, applied) { mutableStateOf(com.vibetoon.domain.anim.ClipSpeed.toSlider(applied)) }
    val shown = com.vibetoon.domain.anim.ClipSpeed.fromSlider(pos)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Скорость", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
            Text(com.vibetoon.domain.anim.ClipSpeed.label(shown), fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { vm.setClipSpeed(com.vibetoon.domain.anim.ClipSpeed.nudge(applied, up = false)) }, enabled = enabled && applied > com.vibetoon.domain.anim.ClipSpeed.MIN,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp), modifier = Modifier.size(36.dp)) { Icon(androidx.compose.material.icons.Icons.Default.Remove, com.vibetoon.ui.i18n.L("Скорость клипа: медленнее"), Modifier.size(18.dp)) }
            androidx.compose.material3.Slider(
                value = pos, onValueChange = { pos = it }, enabled = enabled,
                onValueChangeFinished = { vm.setClipSpeed(com.vibetoon.domain.anim.ClipSpeed.fromSlider(pos)) },
                modifier = Modifier.weight(1f).padding(horizontal = 6.dp)
            )
            OutlinedButton(onClick = { vm.setClipSpeed(com.vibetoon.domain.anim.ClipSpeed.nudge(applied, up = true)) }, enabled = enabled && applied < com.vibetoon.domain.anim.ClipSpeed.MAX,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp), modifier = Modifier.size(36.dp)) { Icon(androidx.compose.material.icons.Icons.Default.Add, com.vibetoon.ui.i18n.L("Скорость клипа: быстрее"), Modifier.size(18.dp)) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (sp in com.vibetoon.domain.anim.ClipSpeed.PRESETS) {
                FilterChip(
                    selected = kotlin.math.abs(applied - sp) < 0.005f, onClick = { vm.setClipSpeed(sp) }, enabled = enabled,
                    label = { Text(com.vibetoon.domain.anim.ClipSpeed.label(sp), fontSize = 12.sp) }
                )
            }
        }
    }
}

/** Вкладка "Цветокоррекция": ползунки экспозиции, контраста и насыщенности (шейдер будет позже). */
@Composable
private fun ColorTab(vm: MainViewModel, id: Int?, colors: Map<Int, ColorAdjust>) {
    if (id == null) {
        Text("Выберите слой или группу", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(8.dp))
        return
    }
    val c = colors[id] ?: ColorAdjust()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ColorSlider("Экспозиция", c.exposure) { vm.setColor(0, it) }
        ColorSlider("Контраст", c.contrast) { vm.setColor(1, it) }
        ColorSlider("Насыщенность", c.saturation) { vm.setColor(2, it) }
        ColorSlider("Тон (Hue)", c.hue) { vm.setColor(3, it) }
        TextButton(onClick = vm::resetColor, enabled = !c.isIdentity) { Text("Сбросить цвет") }
        Text(
            "Применяется шейдером эффектов (как эффект «Цветокоррекция» перед остальными). Сохраняется в проекте.",
            fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
        )
    }
}

@Composable
private fun ColorSlider(title: String, value: Float, onValue: (Float) -> Unit) {
    ScrubSlider(title, value, -100f..100f, value.toInt().toString(), onValue)
}

/**
 * Свойства текстового слоя: сам текст, цвет, шрифт (системные и импортированные TTF/OTF) и размер.
 * Любая правка перерисовывает Bitmap текста (с короткой задержкой) и обновляет текстуру на холсте.
 */
/** Громкость аудио по ключам: на текущем кадре выбирается значение и ставится ключ, между ключами громкость меняется линейно. */
@Composable
private fun VolumeTab(vm: MainViewModel, id: Int, frame: Int) {
    val cur = vm.volumeAt(id)
    val keys = vm.volumeKeyCount(id)
    // 0.3.1: то же состояние, что у кнопки звука на таймлайне (и после Undo/Redo)
    val mutedIds by vm.mutedIds.collectAsStateWithLifecycle()
    val muted = id in mutedIds
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Без звука", fontSize = 14.sp, modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(checked = muted, onCheckedChange = { vm.setMuted(id, it) })
        }
        if (vm.videoWithoutSound(id)) Text("В этом видео нет звуковой дорожки", fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
        NumberField("Громкость", cur * 100f, "%", true, { vm.setVolumeKey(id, it / 100f) }, Modifier.fillMaxWidth(), perPx = 0.4f, min = 0f, max = 100f)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.setVolumeKey(id, cur) }) { Text(if (vm.hasVolumeKeyHere(id)) "Ключ стоит" else "Поставить ключ", fontSize = 13.sp, maxLines = 1) }
            OutlinedButton(onClick = { vm.removeVolumeKey(id) }, enabled = vm.hasVolumeKeyHere(id)) { Text("Убрать ключ", fontSize = 13.sp, maxLines = 1) }
        }
        Text("Ключей: $keys. Громкость меняется линейно между ключами; до первого и после последнего держится. Работает при воспроизведении, прослушивании линейки, в WAV и в звуке MP4 (у видео - его звуковая дорожка).", fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
    }
}

@Composable
private fun TextTab(t: TextState, fonts: List<FontEntry>, vm: MainViewModel, onImportFont: () -> Unit) {
    // Текст в поле хранится локально (а не берётся из модели каждый раз), чтобы курсор не прыгал
    var text by remember(t.id) { mutableStateOf(t.text) }
    var fontMenu by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it; vm.setText(it) },
            label = { Text("Текст") },
            minLines = 2,
            maxLines = 4,
            // спринт 39: курсор, выделение и переносы в поле идут по направлению текста (RTL - справа налево)
            textStyle = androidx.compose.material3.LocalTextStyle.current.copy(textDirection = when (t.dir) {
                com.vibetoon.domain.project.TextBidi.RTL -> androidx.compose.ui.text.style.TextDirection.Rtl
                com.vibetoon.domain.project.TextBidi.LTR -> androidx.compose.ui.text.style.TextDirection.Ltr
                else -> androidx.compose.ui.text.style.TextDirection.Content
            }),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(Modifier.weight(1.4f)) {
                OutlinedButton(onClick = { fontMenu = true }, modifier = Modifier.fillMaxWidth().height(40.dp)) {
                    Text(t.fontTitle, fontSize = 13.sp, maxLines = 1)
                }
                DropdownMenu(expanded = fontMenu, onDismissRequest = { fontMenu = false }) {
                    for (f in fonts) {
                        DropdownMenuItem(
                            text = { Text(if (f.imported) "${f.title}  (свой)" else f.title) },
                            leadingIcon = { if (f.key == t.font) Icon(Icons.Default.Check, null) },
                            onClick = { vm.setFont(f.key); fontMenu = false }
                        )
                    }
                }
            }
            NumberField("Размер", t.size, "px", true, { vm.setTextSize(it) }, Modifier.weight(1f), perPx = 0.5f, min = 8f)
        }
        // выравнивание строк и интервалы (работают без текстовых эффектов)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            for ((a, title) in listOf(0 to "Слева", 1 to "По центру", 2 to "Справа"))
                FilterChip(selected = t.align == a, onClick = { vm.setTextAlign(a) }, label = { Text(title, fontSize = 12.sp, maxLines = 1, softWrap = false) })
        }
        // спринт 39: направление письма (иврит, арабский - справа налево); работает и с текстовыми эффектами
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Text("Направление", fontSize = 12.sp)
            for ((d, title) in listOf(com.vibetoon.domain.project.TextBidi.AUTO to "Авто", com.vibetoon.domain.project.TextBidi.LTR to "Слева направо", com.vibetoon.domain.project.TextBidi.RTL to "Справа налево"))
                FilterChip(selected = t.dir == d, onClick = { vm.setTextDirection(d) }, label = { Text(title, fontSize = 12.sp, maxLines = 1, softWrap = false) })
        }
        if (t.dir == com.vibetoon.domain.project.TextBidi.AUTO && t.rtl) Text("Текст пишется справа налево (определено по первой букве)", fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            NumberField("Межстрочный", t.lineSpacing * 100f, "%", true, { vm.setLineSpacing(it / 100f) }, Modifier.weight(1f), perPx = 0.5f, min = 50f, max = 300f)
            NumberField("Межбуквенный", t.letterSpacing * 100f, "%", true, { vm.setLetterSpacing(it / 100f) }, Modifier.weight(1f), perPx = 0.3f, min = -20f, max = 100f)
        }
        FillSection(t, vm)
        StrokeSection(t, vm)
        TextFxSection(t, vm)
        FontLibrarySection(t, fonts, vm, onImportFont)
    }
}

/**
 * 0.6.3: «Библиотека шрифтов» - сворачиваемый блок. Импортированные шрифты хранятся в приложении (не в проекте):
 * они сразу доступны любому тексту и в других проектах без повторного выбора файла; в .tsproj шрифт едет вместе с проектом.
 */
@Composable
private fun FontLibrarySection(t: TextState, fonts: List<FontEntry>, vm: MainViewModel, onImportFont: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val own = fonts.filter { it.imported }
    Column(
        Modifier.fillMaxWidth().border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)), RoundedCornerShape(10.dp)).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Text("Библиотека шрифтов", fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text("${own.size}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            Icon(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null)
        }
        if (open) {
            Text("Свои шрифты хранятся в приложении: они доступны во всех текстах и проектах без повторного выбора файла.", fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            if (own.isEmpty()) Text("Своих шрифтов пока нет", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            for (f in own) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable { vm.setFont(f.key) }.padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(f.title, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
                    if (f.key == t.font) Icon(Icons.Default.Check, null)
                }
            }
            OutlinedButton(onClick = onImportFont, modifier = Modifier.fillMaxWidth()) {
                Text("Импорт шрифта (TTF, OTF)", fontSize = 13.sp)
            }
        }
    }
}

/** 0.6.3: кнопка ключа параметра текста на текущем кадре (как у «Положения на пути»). */
@Composable
private fun TextKeyRow(t: TextState, k: Int, vm: MainViewModel) {
    val keyed = (t.keyed and (1 shl k)) != 0
    val tracked = (t.tracked and (1 shl k)) != 0
    val pad = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (keyed) OutlinedButton(onClick = { vm.deleteTextKey(k) }, contentPadding = pad, modifier = Modifier.height(30.dp)) { Text("◇ Удалить ключ", fontSize = 11.sp) }
        else OutlinedButton(onClick = { vm.addTextKey(k) }, contentPadding = pad, modifier = Modifier.height(30.dp)) { Text("◆ Добавить ключ", fontSize = 11.sp) }
        if (tracked && !keyed) Text("Правка поставит ключ на этом кадре", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
    }
}

/**
 * 0.6.3: раскладка текста - прямая строка (с дугой «Изгиб») или по пути: круг, овал, прямоугольник со скруглением, прямая,
 * дуга или свой путь, нарисованный «Кистью пути». Положение на пути и изгиб анимируются ключами.
 */
@Composable
private fun TextPathSection(t: TextState, vm: MainViewModel) {
    val fx = t.fx
    val now = t.now
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Раскладка текста", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            FilterChip(selected = !fx.onPath, onClick = { vm.setTextLayout(false) }, label = { Text("Прямая строка") })
            FilterChip(selected = fx.onPath, onClick = { vm.setTextLayout(true) }, label = { Text("По пути") })
        }
        if (!fx.onPath) {
            val bendOn = fx.pathBend != 0f || (t.tracked and (1 shl TextFxTracks.BEND)) != 0
            FilterChip(selected = bendOn, onClick = { vm.setTextBend(!bendOn) }, label = { Text("Текст по контуру") })
            if (bendOn) {
                ScrubSlider("Изгиб дуги", now.pathBend, -100f..100f, "${now.pathBend.toInt()}") { v -> vm.setTextParam(TextFxTracks.BEND, v) }
                TextKeyRow(t, TextFxTracks.BEND, vm)
            }
        } else TextPathControls(t, vm)
    }
}

/** 0.6.3: фигура пути, её размер и поворот, положение (с ключами), скорость, привязка и режимы раскладки. */
@Composable
private fun TextPathControls(t: TextState, vm: MainViewModel) {
    val fx = t.fx
    val now = t.now
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            for ((k, title) in listOf(TextPathMath.KIND_CIRCLE to "Круг", TextPathMath.KIND_OVAL to "Овал", TextPathMath.KIND_RECT to "Прямоугольник",
                TextPathMath.KIND_LINE to "Прямая", TextPathMath.KIND_ARC to "Дуга", TextPathMath.KIND_CUSTOM to "Свой путь"))
                FilterChip(selected = fx.pathKind == k, onClick = { vm.setTextPathKind(k) }, label = { Text(title, fontSize = 12.sp, maxLines = 1, softWrap = false) })
        }
        when (fx.pathKind) {
            TextPathMath.KIND_CIRCLE ->
                ScrubSlider("Диаметр", fx.pathW, 16f..4000f, "${fx.pathW.toInt()} px") { v -> vm.setTextPathValue { it.copy(pathW = v, pathH = v) } }
            TextPathMath.KIND_OVAL, TextPathMath.KIND_RECT -> {
                ScrubSlider("Ширина", fx.pathW, 16f..4000f, "${fx.pathW.toInt()} px") { v -> vm.setTextPathValue { it.copy(pathW = v) } }
                ScrubSlider("Высота", fx.pathH, 16f..4000f, "${fx.pathH.toInt()} px") { v -> vm.setTextPathValue { it.copy(pathH = v) } }
                if (fx.pathKind == TextPathMath.KIND_RECT)
                    ScrubSlider("Скругление углов", fx.pathCorner, 0f..1f, "${(fx.pathCorner * 100).toInt()}%") { v -> vm.setTextPathValue { it.copy(pathCorner = v) } }
            }
            TextPathMath.KIND_LINE ->
                ScrubSlider("Длина", fx.pathW, 16f..4000f, "${fx.pathW.toInt()} px") { v -> vm.setTextPathValue { it.copy(pathW = v) } }
            TextPathMath.KIND_ARC -> {
                ScrubSlider("Ширина", fx.pathW, 16f..4000f, "${fx.pathW.toInt()} px") { v -> vm.setTextPathValue { it.copy(pathW = v) } }
                ScrubSlider("Прогиб", fx.pathH, -2000f..2000f, "${fx.pathH.toInt()} px") { v -> vm.setTextPathValue { it.copy(pathH = v) } }
            }
            else -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    FilterChip(selected = t.drawing, onClick = { vm.setTextPathDraw(!t.drawing) }, label = { Text("Кисть пути") })
                    if (fx.pathPts.size >= 4) FilterChip(selected = fx.pathClosed, onClick = { vm.setTextPathValue { it.copy(pathClosed = !it.pathClosed) } }, label = { Text("Замкнутый") })
                }
                Text(if (fx.pathPts.size >= 4) "Нарисуйте заново, чтобы заменить путь. Конец рядом с началом замыкает путь." else "Включите «Кисть пути» и проведите пальцем или стилусом по холсту",
                    fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
            }
        }
        ScrubSlider("Поворот пути", fx.pathRot, -180f..180f, "${fx.pathRot.toInt()}°") { v -> vm.setTextPathValue { it.copy(pathRot = v) } }
        ScrubSlider("Положение на пути", now.pathOffset, -100f..200f, "${now.pathOffset.toInt()}%") { v -> vm.setTextParam(TextFxTracks.PATH, v) }
        TextKeyRow(t, TextFxTracks.PATH, vm)
        ScrubSlider("Скорость по пути", fx.pathSpeed, -100f..100f, "${fx.pathSpeed.toInt()} %/с") { v -> vm.setTextPathValue { it.copy(pathSpeed = v) } }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Text("Привязка", fontSize = 12.sp)
            for ((a, title) in listOf(TextFx.ANCHOR_START to "Начало", TextFx.ANCHOR_CENTER to "Центр", TextFx.ANCHOR_END to "Конец"))
                FilterChip(selected = fx.pathAnchor == a, onClick = { vm.setTextPathValue { it.copy(pathAnchor = a) } }, label = { Text(title, fontSize = 12.sp, maxLines = 1, softWrap = false) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            FilterChip(selected = fx.pathPerChar, onClick = { vm.setTextPathValue { it.copy(pathPerChar = true) } }, label = { Text("По буквам", fontSize = 12.sp, maxLines = 1, softWrap = false) })
            FilterChip(selected = !fx.pathPerChar, onClick = { vm.setTextPathValue { it.copy(pathPerChar = false) } }, label = { Text("Блоком", fontSize = 12.sp, maxLines = 1, softWrap = false) })
            FilterChip(selected = fx.pathTangent, onClick = { vm.setTextPathValue { it.copy(pathTangent = !it.pathTangent) } }, label = { Text("По касательной", fontSize = 12.sp, maxLines = 1, softWrap = false) })
            FilterChip(selected = fx.pathReverse, onClick = { vm.setTextPathValue { it.copy(pathReverse = !it.pathReverse) } }, label = { Text("Обратное направление", fontSize = 12.sp, maxLines = 1, softWrap = false) })
        }
    }
}

/**
 * Заливка текста: сплошной цвет (круг цвета HSV, быстрая палитра, пипетка) или градиент из 2-5 цветов
 * с углом. Любая правка сразу перерисовывает текст на холсте.
 */
@Composable
private fun FillSection(t: TextState, vm: MainViewModel) {
    val gradient = t.gradient.size >= 2
    var target by remember { mutableStateOf<Int?>(null) }   // -1 основной цвет, иначе номер цвета градиента
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Заливка", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
            FilterChip(selected = !gradient, onClick = { vm.setTextGradient(emptyList()) }, label = { Text("Сплошной") })
            FilterChip(
                selected = gradient,
                onClick = { if (!gradient) vm.setTextGradient(listOf(t.color, 0xFF1E88E5L)) },
                label = { Text("Градиент") }
            )
        }
        if (!gradient) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            ) {
                // большой круг открывает круг цвета; рядом быстрая палитра
                ColorDot(t.color, chosen = true, size = 40) { target = -1 }
                OutlinedButton(onClick = { target = -1 }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(36.dp)) { Text("Круг цвета", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                for (c in TEXT_COLORS) ColorDot(c, chosen = c == t.color, size = 30) { vm.setTextColor(c) }
            }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            ) {
                t.gradient.forEachIndexed { i, c -> ColorDot(c, chosen = false, size = 40) { target = i } }
                OutlinedButton(
                    onClick = { vm.setTextGradient(t.gradient + t.gradient.last()) },
                    enabled = t.gradient.size < MAX_GRADIENT_STOPS
                ) { Text("＋") }
                OutlinedButton(
                    onClick = { vm.setTextGradient(t.gradient.dropLast(1)) },
                    enabled = t.gradient.size > 2
                ) { Text("−") }
            }
            Text("Нажмите на цветной кружок, чтобы выбрать цвет на круге HSV", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
            ScrubSlider("Угол", t.gradientAngle, 0f..360f, "${t.gradientAngle.toInt()}°") { vm.setTextGradientAngle(it) }
        }
    }
    target?.let { tg ->
        val initial = if (tg < 0) t.color else t.gradient.getOrElse(tg) { t.color }
        ColorPickerDialog(
            initial = initial,
            onColor = { c ->
                if (tg < 0) vm.setTextColor(c)
                else if (tg < t.gradient.size) vm.setTextGradient(t.gradient.toMutableList().also { it[tg] = c })
            },
            onEyedropper = { vm.startEyedropper(tg) },
            onDismiss = { target = null }
        )
    }
}

@Composable
private fun ColorDot(color: Long, chosen: Boolean, size: Int, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(Color(color.toInt()))
            .border(
                BorderStroke(if (chosen) 3.dp else 1.dp, if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                CircleShape
            )
            .clickable(onClick = onClick)
    )
}

private val numberFormat = DecimalFormat("0.#", DecimalFormatSymbols(Locale.US))

/**
 * Числовое поле. Каждое корректное число сразу уходит в [onValue] (слой двигается на холсте);
 * пока поле в фокусе, пользовательский текст не перезаписывается; без фокуса поле показывает
 * актуальное значение модели, поэтому жесты и Play обновляют цифры.
 */
@Composable
private fun NumberField(
    label: String,
    value: Float,
    suffix: String,
    enabled: Boolean,
    onValue: (Float) -> Unit,
    modifier: Modifier = Modifier,
    /** Свайп по полю: на сколько меняется значение за один пиксель сдвига пальца. */
    perPx: Float = 1f,
    min: Float = -100000f,
    max: Float = 100000f
) {
    var focused by remember { mutableStateOf(false) }
    val curValue by rememberUpdatedState(value)
    val curOnValue by rememberUpdatedState(onValue)
    val focusManager = LocalFocusManager.current
    var text by remember { mutableStateOf(numberFormat.format(value)) }
    LaunchedEffect(value, focused) {
        if (!focused) text = numberFormat.format(value)
    }
    val border = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Column(modifier) {
        Text(label, fontSize = 10.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
        Row(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .border(BorderStroke(1.dp, border), RoundedCornerShape(8.dp))
                // Drag-to-change: горизонтальный свайп по полю плавно меняет число. Жест перехватывается
                // раньше поля ввода только после выхода за touch slop, поэтому обычный тап по-прежнему
                // открывает клавиатуру.
                .pointerInput(enabled, perPx, min, max) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var total = 0f
                        var scrubbing = false
                        var start = curValue
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            total += c.positionChange().x
                            // 0.8.3: вертикальная прокрутка панели (палец ушёл в основном вверх/вниз) значение не трогает -
                            // раньше считался только сдвиг по X, и диагональ при прокрутке сбивала, например, начало/конец клипа
                            if (!scrubbing && com.vibetoon.domain.input.ClipEdgeGate.verticalFirst(c.position.x - down.position.x,
                                    c.position.y - down.position.y, viewConfiguration.touchSlop)) break
                            if (!scrubbing && abs(total) > viewConfiguration.touchSlop) {
                                scrubbing = true
                                focusManager.clearFocus()
                                start = curValue
                                total = 0f
                            }
                            if (scrubbing) {
                                c.consume()
                                curOnValue((start + total * perPx).coerceIn(min, max))
                            }
                        }
                    }
                }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = text,
                onValueChange = { v ->
                    val clean = v.filter { it.isDigit() || it == '.' || it == '-' || it == ',' }.take(9)
                    text = clean
                    clean.replace(',', '.').toFloatOrNull()?.let(onValue)
                },
                enabled = enabled,
                singleLine = true,
                textStyle = TextStyle(fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused }
            )
            Text(suffix, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        }
    }
}

/**
 * «Эффекты текста»: печать, счётчик, тряска, контур, толщина, рандомизатор. Время считается от начала проекта.
 * 0.6.4: карточки с миниатюрой и переключателем, разложенные по группам (Появление, Числа и время, Движение,
 * Форма и путь, Начертание); настройки - внутри включённой карточки.
 */
@Composable
private fun TextFxSection(t: TextState, vm: MainViewModel) {
    val fx = t.fx
    fun sec(v: Float) = "${"%.1f".format(v)} с"
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Эффекты текста", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
        TextFxGroup("Появление")
        TextFxCard("Ab|", "Печать (по буквам)", "Буквы появляются по одной", fx.progress, { vm.setTextFx { it.copy(progress = !it.progress) } }) {
            ScrubSlider("Время печати", fx.progressDur, 0.2f..10f, sec(fx.progressDur)) { v -> vm.setTextFx { it.copy(progressDur = v) } }
        }
        TextFxCard("A?#", "Рандомизатор символов", "Случайные символы складываются в текст", fx.random, { vm.setTextFx { it.copy(random = !it.random) } }) {
            ScrubSlider("Время проявления", fx.randomDur, 0.2f..10f, sec(fx.randomDur)) { v -> vm.setTextFx { it.copy(randomDur = v) } }
        }
        TextFxGroup("Числа и время")
        TextFxCard(if (fx.timecode) "00:12" else "123", "Счётчик / таймкод", "Число или время бежит от и до", fx.counter, { vm.setTextFx { it.copy(counter = !it.counter) } }) {
            FilterChip(selected = fx.timecode, onClick = { vm.setTextFx { it.copy(timecode = !it.timecode) } }, label = { Text("Таймкод ММ:СС:КК") })
            ScrubSlider("От", fx.countFrom, 0f..100000f, "%,.0f".format(fx.countFrom)) { v -> vm.setTextFx { it.copy(countFrom = v) } }
            ScrubSlider("До", fx.countTo, 0f..100000f, "%,.0f".format(fx.countTo)) { v -> vm.setTextFx { it.copy(countTo = v) } }
            ScrubSlider("Время", fx.countDur, 0.2f..10f, sec(fx.countDur)) { v -> vm.setTextFx { it.copy(countDur = v) } }
            Text("Текст слоя заменяется числом; «#» в тексте - место числа (например «$#»).", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
        }
        TextFxGroup("Движение")
        // 0.6.3: сила и частота тряски анимируются ключами (плавности, кривые, редактор кривых - как у трансформации)
        val now = t.now
        val shakeOn = fx.shake > 0f || (t.tracked and (1 shl TextFxTracks.SHAKE)) != 0
        TextFxCard("≋A≋", "Тряска", "Дрожание букв, сила и частота с ключами", shakeOn, { vm.setTextShake(!shakeOn) }) {
            ScrubSlider("Сила", now.shake, 0f..1f, "${(now.shake * 100).toInt()}%") { v -> vm.setTextParam(TextFxTracks.SHAKE, v) }
            TextKeyRow(t, TextFxTracks.SHAKE, vm)
            ScrubSlider("Частота", now.shakeHz, 1f..30f, "${now.shakeHz.toInt()} Гц") { v -> vm.setTextParam(TextFxTracks.SHAKE_HZ, v) }
            TextKeyRow(t, TextFxTracks.SHAKE_HZ, vm)
        }
        TextFxGroup("Форма и путь")
        TextFxCard("⌒ab", "Текст по пути и контуру", "Строка, дуга или фигура; положение с ключами", null, {}) {
            TextPathSection(t, vm)
        }
        TextFxGroup("Начертание")
        TextFxCard("Aa", "Толщина шрифта", "Начертание меняется от и до", fx.weight, { vm.setTextFx { it.copy(weight = !it.weight) } }) {
            ScrubSlider("От", fx.weightFrom.toFloat(), 300f..800f, "${fx.weightFrom}") { v -> vm.setTextFx { it.copy(weightFrom = v.toInt()) } }
            ScrubSlider("До", fx.weightTo.toFloat(), 300f..800f, "${fx.weightTo}") { v -> vm.setTextFx { it.copy(weightTo = v.toInt()) } }
            ScrubSlider("Время", fx.weightDur, 0.2f..10f, sec(fx.weightDur)) { v -> vm.setTextFx { it.copy(weightDur = v) } }
        }
    }
}

/** 0.6.4: заголовок группы эффектов текста. */
@Composable
private fun TextFxGroup(title: String) {
    Text(title, fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
}

/**
 * 0.6.4: карточка эффекта текста - миниатюра-образец [glyph], название, подсказка и переключатель [on] (null - без
 * переключателя, настройки видны всегда). Настройки [content] - под шапкой включённой карточки.
 */
@Composable
private fun TextFxCard(glyph: String, title: String, hint: String, on: Boolean?, onToggle: () -> Unit, content: @Composable () -> Unit) {
    val active = on ?: true
    // 0.6.5: нейтральный фон карточки и миниатюры (раньше - тёмно-синяя плашка и голубой фон включённой карточки, на
    // светлой теме - «синее пятно»): цвета из темы, включённая карточка - рамкой акцентного цвета
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
    androidx.compose.material3.Card(colors = androidx.compose.material3.CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        border = if (on == true) androidx.compose.foundation.BorderStroke(1.dp, TEXT_FX_ACCENT.copy(alpha = 0.7f)) else null) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth().then(if (on != null) Modifier.clickable { onToggle() } else Modifier),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(44.dp).background(MaterialTheme.colorScheme.surface, shape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.Text(glyph, color = if (active) TEXT_FX_ACCENT else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), fontSize = 14.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1, softWrap = false)
                }
                Column(Modifier.weight(1f)) {
                    Text(title, fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 2)
                    Text(hint, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), maxLines = 2)
                }
                if (on != null) androidx.compose.material3.Switch(checked = on, onCheckedChange = { onToggle() })
            }
            if (active) content()
        }
    }
}

/** 0.6.5: акцент миниатюр эффектов текста - тот же оранжевый, что в превью эффектов слоя (читается на светлой и тёмной теме). */
private val TEXT_FX_ACCENT = Color(0xFFF08A3C)

/** «Обводка»: переключатель, толщина 0..50 px и цвет контура (рисуется под заливкой). */
@Composable
private fun StrokeSection(t: TextState, vm: MainViewModel) {
    var pick by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Обводка", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(checked = t.stroke, onCheckedChange = { vm.setTextStroke(it) })
        }
        if (t.stroke) {
            ScrubSlider("Толщина обводки", t.strokeWidth, 0f..50f, "${t.strokeWidth.toInt()} px") { vm.setTextStrokeWidth(it) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                Text("Цвет", fontSize = 12.sp)
                ColorDot(t.strokeColor, chosen = true, size = 36) { pick = true }
                for (c in listOf(0xFF000000L, 0xFFFFFFFFL, 0xFFE53935L, 0xFFFDD835L, 0xFF1E88E5L)) ColorDot(c, chosen = c == t.strokeColor, size = 28) { vm.setTextStrokeColor(c) }
            }
        }
    }
    if (pick) ColorPickerDialog(initial = t.strokeColor, onColor = { vm.setTextStrokeColor(it) }, onEyedropper = {}, onDismiss = { pick = false })
}
