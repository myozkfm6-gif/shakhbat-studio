package com.vibetoon.ui.shell

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibetoon.domain.ui.BrushPickerSpec
import com.vibetoon.ui.MainViewModel
import com.vibetoon.ui.i18n.L
import com.vibetoon.ui.i18n.Text

/**
 * 0.4.2: окно «Кисти» поверх холста (как в ibisPaint). Открывается кнопкой кисти на нижней панели режима рисования:
 * вкладки «Кисть / Ластик», список кистей с превью мазка (то же GPU-превью, что в меню кистей; пока оно строится -
 * векторный эскиз), ползунки размера, непрозрачности, жёсткости, сглаживания и «скорость → толщина» с кнопками
 * «−»/«+» для точной подстройки, «Сброс» к пресету и «Тонкая настройка…» (конструктор кистей).
 * Ползунки меняют ту же кисть, что и обычный режим ([MainViewModel.updatePaint]) - холст и превью не пересчитываются
 * лишний раз: превью строятся один раз по ключу параметров.
 */
@Composable
internal fun CleanBrushPicker(vm: MainViewModel, tool: String, onTool: (ToolId) -> Unit, onClose: () -> Unit) {
    val paintTool by vm.paintTool.collectAsStateWithLifecycle()
    val brush by vm.brush.collectAsStateWithLifecycle()
    val eraser by vm.eraser.collectAsStateWithLifecycle()
    val own by vm.customBrushes.collectAsStateWithLifecycle()
    val isEraser = tool == ToolId.ERASER.name
    val current = if (isEraser) eraser else brush
    // список - пресеты активного инструмента; пересобирается только при смене инструмента или своих кистей
    val presetList = remember(paintTool, own) { vm.presetsForTool() }
    // 0.8.17: «Недавние» и группы - как в обычном меню кистей
    val recent by vm.brushRecent.collectAsStateWithLifecycle()
    val groups by vm.brushGroups.collectAsStateWithLifecycle()
    var groupFilter by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(com.vibetoon.domain.paint.BrushLibrary.ALL) }
    val rows = remember(presetList, recent, groups, groupFilter) { com.vibetoon.domain.paint.BrushLibrary.menu(presetList, recent, groups, groupFilter) }
    LaunchedEffect(paintTool, own) { vm.requestBrushPreviews() }
    val settings = com.vibetoon.ui.theme.LocalAppSettings.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // 0.7.2: окно обходит кнопки правого верхнего угла (выход из полного экрана, кисть) - «×» не под ними
        val lay = remember(maxWidth, maxHeight) {
            BrushPickerSpec.layout(maxWidth.value, maxHeight.value, com.vibetoon.domain.ui.CleanDrawLayout.CORNER_W_DP, com.vibetoon.domain.ui.CleanDrawLayout.CORNER_H_DP)
        }
        // затемнение: тап мимо окна закрывает его и не рисует на холсте
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).pointerInput(Unit) { detectTapGestures { onClose() } })
        Surface(
            color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp), tonalElevation = 6.dp, shadowElevation = 12.dp,
            modifier = Modifier.align(Alignment.Center)
                .padding(top = (lay.topInsetDp - BrushPickerSpec.EDGE_DP).coerceAtLeast(0f).dp)
                .width(lay.widthDp.dp).heightIn(max = lay.maxHeightDp.dp)
                .pointerInput(Unit) { detectTapGestures { } }.coachTarget("clean:picker")
        ) {
            Column(Modifier.padding(10.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = BrushPickerSpec.MIN_TOUCH_DP.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Кисти", fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(end = 8.dp))
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = !isEraser, onClick = { onTool(ToolId.BRUSH) }, label = { Text(ToolId.BRUSH.title, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) })
                        FilterChip(selected = isEraser, onClick = { onTool(ToolId.ERASER) }, label = { Text(ToolId.ERASER.title, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) })
                    }
                    Box(Modifier.size(BrushPickerSpec.MIN_TOUCH_DP.dp).clip(CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Close, L("Закрыть"), Modifier.size(22.dp))
                    }
                }
                val list: @Composable (Modifier) -> Unit = { m ->
                    Column(m) {
                        BrushGroupChips(vm, groupFilter, { groupFilter = it }, Modifier.fillMaxWidth())
                        PresetList(vm, rows, current.presetId, Modifier.fillMaxWidth())
                    }
                }
                val controls: @Composable (Modifier) -> Unit = { m ->
                    Column(m.verticalScroll(rememberScrollState())) {
                        for (p in BrushPickerSpec.paramsFor(isEraser)) ParamRow(p, BrushPickerSpec.value(p, current, settings?.stabilization ?: 5)) { v ->
                            if (p == BrushPickerSpec.Param.SMOOTHING) {
                                val level = Math.round(v).coerceIn(1, 10)
                                if (settings != null && level != settings.stabilization) { settings.stabilization = level; settings.saveStylus() }
                            } else vm.updatePaint { BrushPickerSpec.apply(p, it, v) }
                        }
                        val preset = remember(current.presetId, own) { vm.presetById(current.presetId)?.params }
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { vm.updatePaint { BrushPickerSpec.reset(it, preset) } }, enabled = BrushPickerSpec.modified(current, preset),
                                modifier = Modifier.weight(1f).heightIn(min = BrushPickerSpec.MIN_TOUCH_DP.dp).coachTarget("clean:picker:reset")
                            ) {
                                Icon(Icons.Default.RestartAlt, null, Modifier.size(18.dp))
                                Text("Сброс", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp))
                            }
                            OutlinedButton(
                                onClick = { onClose(); vm.openBrushStudio() },
                                modifier = Modifier.weight(1f).heightIn(min = BrushPickerSpec.MIN_TOUCH_DP.dp)
                            ) {
                                Icon(Icons.Default.Tune, null, Modifier.size(18.dp))
                                Text("Тонкая настройка…", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp))
                            }
                        }
                    }
                }
                if (lay.sideBySide) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    list(Modifier.width(lay.listWidthDp.dp))
                    controls(Modifier.weight(1f))
                } else Column {
                    // одна колонка: список сверху (до половины высоты окна), ползунки под ним
                    list(Modifier.fillMaxWidth().heightIn(max = (lay.maxHeightDp * 0.42f).dp))
                    controls(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun PresetList(vm: MainViewModel, rows: List<com.vibetoon.domain.paint.BrushLibrary.Entry>, current: String, modifier: Modifier) {
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        items(rows, key = { it.key }) { row ->
            val pr = row.preset
            if (pr == null) { BrushSectionHeader(row.header ?: ""); return@items }
            val on = pr.id == current
            Row(
                Modifier.fillMaxWidth().heightIn(min = BrushPickerSpec.ROW_DP.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .clickable { vm.selectPreset(pr) }.padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.width(BrushPickerSpec.PREVIEW_W_DP.dp).height(40.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFFF2F2F2)),
                    contentAlignment = Alignment.Center
                ) {
                    val prev = vm.brushPreviews[pr.id]
                    if (prev != null) Image(prev, L(pr.title), modifier = Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                    else BrushStrokeSketch(pr.params, Modifier.fillMaxSize())
                }
                Text(pr.title, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp).weight(1f))
                BrushGroupButton(vm, pr.id)
            }
        }
    }
}

/** Ползунок с подписью, кнопками «−»/«+» (точная подстройка) и числом. */
@Composable
private fun ParamRow(p: BrushPickerSpec.Param, value: Float, onValue: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(p.title, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
        Row(Modifier.fillMaxWidth().height(BrushPickerSpec.SLIDER_ROW_DP.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onValue(BrushPickerSpec.nudge(p, value, -1)) }, modifier = Modifier.size(BrushPickerSpec.MIN_TOUCH_DP.dp)) {
                Icon(Icons.Default.Remove, L("Меньше"), Modifier.size(18.dp))
            }
            Slider(
                value = BrushPickerSpec.toSlider(p, value),
                onValueChange = { t -> onValue(BrushPickerSpec.fromSlider(p, t)) },
                modifier = Modifier.weight(1f).then(if (p == BrushPickerSpec.Param.SIZE) Modifier.coachTarget("clean:picker:size") else Modifier)
            )
            TextButton(onClick = { onValue(BrushPickerSpec.nudge(p, value, 1)) }, modifier = Modifier.size(BrushPickerSpec.MIN_TOUCH_DP.dp)) {
                Icon(Icons.Default.Add, L("Больше"), Modifier.size(18.dp))
            }
            Text(BrushPickerSpec.label(p, value), fontSize = 12.sp, maxLines = 1, softWrap = false, modifier = Modifier.width(44.dp))
        }
    }
}
