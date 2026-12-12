package com.vibetoon.ui.projects

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibetoon.domain.project.BackgroundPresets
import com.vibetoon.domain.project.NewProjectSpec
import com.vibetoon.domain.project.ProjectMath
import com.vibetoon.ui.i18n.Text

/** Локальное состояние листа. Чтения происходят только в соответствующих секциях. */
@Stable
private class NewProjectState(val defaultName: String) {
    var name by mutableStateOf(defaultName)
    var aspectIndex by mutableIntStateOf(0) // -1: пользовательский размер
    var width by mutableStateOf("1920")
    var height by mutableStateOf("1080")
    var fps by mutableIntStateOf(24)
    /** Спринт 32: своя частота 1–120 (пусто - выбран пресет). */
    var customFps by mutableStateOf("")
    var background by mutableLongStateOf(0L)

    val fpsValid by derivedStateOf { customFps.isEmpty() || com.vibetoon.domain.anim.FrameRates.parse(customFps) != null }

    val sizeValid by derivedStateOf {
        val w = width.toIntOrNull()
        val h = height.toIntOrNull()
        w != null && h != null && w in ProjectMath.MIN_SIZE..ProjectMath.MAX_SIZE &&
            h in ProjectMath.MIN_SIZE..ProjectMath.MAX_SIZE
    }

    fun selectAspect(index: Int) {
        aspectIndex = index
        if (index >= 0) {
            val aspect = ProjectMath.ASPECTS[index]
            val (w, h) = ProjectMath.sizeFor(aspect.w, aspect.h)
            width = w.toString()
            height = h.toString()
        }
    }

    fun spec() = NewProjectSpec(
        name = name.trim().ifBlank { defaultName },
        width = ProjectMath.clampSize(width.toIntOrNull() ?: 1920),
        height = ProjectMath.clampSize(height.toIntOrNull() ?: 1080),
        fps = fps,
        background = background
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewProjectSheet(defaultName: String, onDismiss: () -> Unit, onCreate: (NewProjectSpec) -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val form = remember(defaultName) { NewProjectState(defaultName) }
    // 0.5.6: один одноразовый путь закрытия - лист не остаётся невидимым окном, перехватывающим касания
    val closer = remember { com.vibetoon.domain.project.NewProjectClose() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val dismissNow by androidx.compose.runtime.rememberUpdatedState(onDismiss)
    val createNow by androidx.compose.runtime.rememberUpdatedState(onCreate)
    // «Отмена» / «Создать»: спрятать лист (не дольше HIDE_TIMEOUT_MS), затем убрать его из композиции в любом случае
    val closeThen: (() -> Unit) -> Unit = { then ->
        if (closer.request()) scope.launch {
            try {
                kotlinx.coroutines.withTimeoutOrNull(com.vibetoon.domain.project.NewProjectClose.HIDE_TIMEOUT_MS) { sheetState.hide() }
            } catch (e: Throwable) {
                // прятание прервано (отмена, жест) - лист всё равно убирается ниже
            } finally {
                then()
            }
        }
    }
    // сторож: лист начал открываться, а потом сам встал в «скрыт» (отмена посреди анимации) - убрать его
    androidx.compose.runtime.LaunchedEffect(sheetState) {
        snapshotFlow { sheetState.targetValue != SheetValue.Hidden }.first { it }
        snapshotFlow {
            com.vibetoon.domain.project.NewProjectClose.stuckHidden(true,
                sheetState.currentValue == SheetValue.Hidden, sheetState.targetValue == SheetValue.Hidden)
        }.first { it }
        if (closer.request()) dismissNow()
    }
    // «Назад», жест вниз, тап по затемнению: библиотека уже спрятала лист - убрать его (повтор ничего не делает)
    ModalBottomSheet(onDismissRequest = { if (closer.request()) dismissNow() }, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ProjectName(form)
            AspectPicker(form)
            ResolutionFields(form)
            CanvasPreviewBox(form)
            FpsPicker(form)
            BackgroundPicker(form)
            CreateButton(form, onCancel = { closeThen { dismissNow() } }, onCreate = { spec -> closeThen { createNow(spec) } })
        }
    }
}

@Composable
private fun ProjectName(form: NewProjectState) {
    OutlinedTextField(
        form.name, { form.name = it.take(60) }, label = { Text("Название") }, singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AspectPicker(form: NewProjectState) {
    SectionLabel("Пропорции")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ProjectMath.ASPECTS.forEachIndexed { i, aspect ->
            FilterChip(selected = form.aspectIndex == i, onClick = { form.selectAspect(i) }, label = { Text(aspect.label) })
        }
        FilterChip(selected = form.aspectIndex == -1, onClick = { form.selectAspect(-1) }, label = { Text("Своё") })
    }
}

@Composable
private fun ResolutionFields(form: NewProjectState) {
    val width = form.width
    val height = form.height
    val valid = form.sizeValid
    val ratio = remember(width, height, valid) {
        if (valid) ProjectMath.ratioLabel(width.toInt(), height.toInt()) else null
    }
    SectionLabel("Разрешение (px)")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            width, { form.width = it.filter(Char::isDigit).take(4); form.aspectIndex = -1 },
            label = { Text("Ширина") }, singleLine = true, isError = !valid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
        )
        Text("×")
        OutlinedTextField(
            height, { form.height = it.filter(Char::isDigit).take(4); form.aspectIndex = -1 },
            label = { Text("Высота") }, singleLine = true, isError = !valid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
        )
    }
    if (ratio == null) {
        Text("Допустимо от ${ProjectMath.MIN_SIZE} до ${ProjectMath.MAX_SIZE} px", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
    } else {
        Text("Пропорции $ratio", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FpsPicker(form: NewProjectState) {
    SectionLabel("Частота кадров")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        for (fps in ProjectMath.FPS_OPTIONS) {
            FilterChip(selected = form.fps == fps && form.customFps.isEmpty(), onClick = { form.fps = fps; form.customFps = "" }, label = { Text("$fps fps", maxLines = 1, softWrap = false) })
        }
    }
    val custom = com.vibetoon.domain.anim.FrameRates.parse(form.customFps)
    OutlinedTextField(
        value = form.customFps,
        onValueChange = { v ->
            form.customFps = v.filter { it.isDigit() }.take(3)
            com.vibetoon.domain.anim.FrameRates.parse(form.customFps)?.let { form.fps = it }
        },
        label = { Text("Своя частота (1-120 fps)") },
        isError = form.customFps.isNotEmpty() && custom == null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BackgroundPicker(form: NewProjectState) {
    SectionLabel("Фон")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((label, argb) in BackgroundPresets.ALL) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .background(if (argb == 0L) Color(0xFFE0E0E0) else Color(argb.toInt()))
                        .border(
                            BorderStroke(if (form.background == argb) 3.dp else 1.dp, if (form.background == argb) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                            CircleShape
                        )
                        .clickable { form.background = argb },
                    contentAlignment = Alignment.Center
                ) {
                    if (argb == 0L) Text("∅", fontSize = 16.sp, color = Color(0xFF616161))
                }
                Text(label, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun CreateButton(form: NewProjectState, onCancel: () -> Unit, onCreate: (NewProjectSpec) -> Unit) {
    // 0.5.6: явная «Отмена» рядом с «Создать» - закрывает лист тем же надёжным путём, что и «Назад»
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.material3.OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Отмена") }
        Button(
            onClick = { onCreate(form.spec()) },
            enabled = form.sizeValid && form.fpsValid,
            modifier = Modifier.weight(1f)
        ) { Text("Создать") }
    }
}

/** 0.3.0: живое превью пропорций холста - меняется при вводе размеров и выборе пресета; цвет - выбранный фон. */
@Composable
private fun CanvasPreviewBox(form: NewProjectState) {
    val w = com.vibetoon.domain.project.CanvasPreview.parse(form.width)
    val h = com.vibetoon.domain.project.CanvasPreview.parse(form.height)
    val outline = MaterialTheme.colorScheme.primary
    val fill = if (form.background == 0L) Color(0xFFF2F2F2) else Color(form.background.toInt())
    val muted = MaterialTheme.colorScheme.outline
    val desc = com.vibetoon.ui.i18n.L("Превью холста")
    Box(Modifier.fillMaxWidth().height(120.dp).semantics { contentDescription = desc }) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val r = com.vibetoon.domain.project.CanvasPreview.rect(w, h, size.width, size.height)
            if (r.w <= 0f) return@Canvas
            val tl = androidx.compose.ui.geometry.Offset(r.x, r.y)
            val sz = androidx.compose.ui.geometry.Size(r.w, r.h)
            if (r.valid) drawRect(fill, tl, sz)
            drawRect(if (r.valid) outline else muted, tl, sz,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx(),
                    pathEffect = if (r.valid) null else androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 8f))))
        }
    }
    val o = com.vibetoon.domain.project.CanvasPreview.orientation(w, h)
    if (o != null) Text(o, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
}
