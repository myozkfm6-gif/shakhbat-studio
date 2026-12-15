package com.vibetoon.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibetoon.domain.paint.BrushBlend
import com.vibetoon.domain.paint.BrushExtras
import com.vibetoon.domain.paint.BrushMath
import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.paint.BrushPreset
import com.vibetoon.domain.paint.BrushStudio
import com.vibetoon.domain.paint.BrushTexture
import com.vibetoon.domain.paint.BrushType
import com.vibetoon.domain.paint.PatternMode
import com.vibetoon.domain.paint.SpeedThickness
import com.vibetoon.ui.MainViewModel
import com.vibetoon.ui.i18n.L
import com.vibetoon.ui.i18n.Text
import kotlin.math.roundToInt

/**
 * 0.3.0: конструктор своих кистей (как в ibisPaint): список своих кистей (создать, дублировать, удалить, импорт и
 * экспорт пакета .vtbrush), редактор черновика по группам параметров и песочница - пробный холст во временной
 * цели GPU. Черновик сохраняется только кнопкой «Сохранить»; песочница не трогает проект и очищается кнопкой.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrushStudioDialog(vm: MainViewModel) {
    val own by vm.customBrushes.collectAsState()
    val stored by vm.customTextures.collectAsState()
    val image by vm.sandboxImage.collectAsState()
    // 0.4.5: открывается активная кисть (своя - как есть, встроенная - несохранённой копией), см. StudioDraft
    val start = remember { vm.studioStartDraft() }
    var selectedId by remember { mutableStateOf(start.draft.id.takeIf { id -> own.any { it.id == id } }) }
    var draft by remember { mutableStateOf<BrushPreset?>(start.draft) }
    var base by remember { mutableStateOf<BrushPreset?>(start.base) }
    var draftTex by remember { mutableStateOf<Map<String, BrushTexture>>(emptyMap()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var pickTarget by remember { mutableStateOf(0) }   // 1 - кончик, 2 - узор
    var invert by remember { mutableStateOf(false) }
    var group by remember { mutableStateOf(0) }

    /**
     * 0.4.5: несохранённые правки черновика сохраняются сами (раньше «Готово», закрытие окна, смена кисти и экспорт
     * молча выбрасывали их - на холсте и в меню оставалась прежняя кисть). false - сохранить не удалось (сообщение уже
     * показано), окно не закрывается.
     */
    fun flush(): Boolean {
        val d = draft ?: return true
        if (!com.vibetoon.domain.paint.StudioDraft.dirty(d, base)) return true
        val id = vm.studioSave(d, draftTex) ?: return false
        val saved = vm.customBrushes.value.firstOrNull { it.id == id } ?: d
        selectedId = id; draft = saved; base = saved; draftTex = emptyMap()
        return true
    }
    fun finish() { if (flush()) vm.closeBrushStudio() }

    fun select(id: String?) {
        selectedId = id
        draft = own.firstOrNull { it.id == id } ?: vm.customBrushes.value.firstOrNull { it.id == id }
        base = draft
        draftTex = emptyMap()
        // 0.3.2: пробные мазки остаются - они перерисуются выбранной кистью (удобно сравнивать кисти)
    }
    // 0.3.2: правка, которая сама ничего бы не изменила, включает парный параметр (BrushParamLinks.link)
    fun edit(f: (BrushParams) -> BrushParams) { draft = draft?.let { it.copy(params = com.vibetoon.domain.paint.BrushParamLinks.link(it.params, f(it.params))) } }
    fun ext(f: (BrushExtras) -> BrushExtras) = edit { it.copy(ext = f(it.ext)) }
    val textures = stored + draftTex

    val texIn = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        val target = pickTarget
        if (uri != null && target != 0) vm.studioLoadTexture(uri, invert) { r ->
            val t = r.texture ?: return@studioLoadTexture
            draftTex = draftTex + (t.id to t)
            if (target == 1) ext { it.copy(tipId = t.id) } else ext { it.copy(patternId = t.id) }
        }
    }
    val pkgOut = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.exportBrushPackageTo(uri, setOfNotNull(selectedId))
    }
    val allOut = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.exportBrushPackageTo(uri)
    }
    val pkgIn = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importBrushesFrom(uri)
    }

    // 0.4.0: кисть через QR-код - показ/отправка QR черновика и чтение QR с фото камеры или картинки
    var qrShown by remember { mutableStateOf<BrushPreset?>(null) }
    var qrImport by remember { mutableStateOf(false) }
    var qrShot by remember { mutableStateOf<android.net.Uri?>(null) }
    val qrImageIn = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importBrushQrFrom(uri)
    }
    val qrCamera = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicture()) { ok ->
        val shot = qrShot
        if (ok && shot != null) vm.importBrushQrFrom(shot)
    }
    qrShown?.let { p ->
        val enc = remember(p, draftTex) { vm.brushQrFor(p, draftTex) }
        BrushQrDialog(vm, p.title, enc, onDismiss = { qrShown = null })
    }
    // 0.4.8: кисть из QR пришла без текстуры - не тихое сообщение, а окно с объяснением (почему штамп простой и что делать)
    val qrNotice by vm.brushQrNotice.collectAsState()
    qrNotice?.let { msg ->
        com.vibetoon.ui.motion.AlertDialog(
            onDismissRequest = vm::dismissBrushQrNotice,
            title = { Text("Кисть без текстуры") },
            text = { Text(msg, fontSize = 13.sp) },
            confirmButton = { TextButton(vm::dismissBrushQrNotice) { Text("Понятно") } }
        )
    }
    // 0.5.6 (дополнение): «Импорт»/«Экспорт» спрашивают способ - файл .vtbrush или QR-код (BrushTransferChoice)
    var importChoice by remember { mutableStateOf(false) }
    var exportChoice by remember { mutableStateOf(false) }
    if (importChoice) BrushImportChoiceDialog(
        onFile = { pkgIn.launch(arrayOf("application/zip", "application/json", "application/octet-stream", "text/plain")) },
        onQr = { qrImport = true },
        onDismiss = { importChoice = false }
    )
    if (exportChoice) BrushExportChoiceDialog(
        onFile = if (selectedId != null || com.vibetoon.domain.paint.StudioDraft.dirty(draft, base)) ({ if (flush()) pkgOut.launch("${draft?.title ?: "brush"}.vtbrush") }) else null,
        onAll = if (own.isNotEmpty()) ({ if (flush()) allOut.launch("vibetoon-brushes.vtbrush") }) else null,
        onQr = if (draft != null) ({ qrShown = draft }) else null,
        onDismiss = { exportChoice = false },
        disabledHint = "Копию встроенной кисти сначала сохраните («Сохранить»), затем её можно экспортировать файлом"
    )
    // 0.5.6 (дополнение): кисть, только что импортированная из QR, открывается в конструкторе (раньше оставался
    // прежний черновик - песочница рисовала простой кистью)
    val imported by vm.brushImported.collectAsState()
    androidx.compose.runtime.LaunchedEffect(imported, own) {
        val id = imported ?: return@LaunchedEffect
        if (own.none { it.id == id }) return@LaunchedEffect
        if (id != selectedId && flush()) select(id)
        vm.consumeBrushImported()
    }
    // 0.5.6 (дополнение): сообщения импорта/экспорта при открытом конструкторе - в его окне (не на холсте под ним)
    val studioMsg by vm.studioMessage.collectAsState()
    androidx.compose.runtime.LaunchedEffect(studioMsg) {
        if (studioMsg != null) { kotlinx.coroutines.delay(6000); vm.dismissStudioMessage() }
    }

    if (qrImport) BrushQrImportDialog(
        onCamera = {
            qrImport = false
            runCatching { vm.qrCaptureUri().also { qrShot = it; qrCamera.launch(it) } }
                .onFailure { qrImageIn.launch(arrayOf("image/*")) }   // камеры нет - выбор картинки
        },
        onImage = { qrImport = false; qrImageIn.launch(arrayOf("image/*")) },
        onDismiss = { qrImport = false }
    )
    // 0.5.7: импорт идёт или не удался - окно импорта поверх конструктора: «Читаю…», затем ошибка здесь же (не на холсте)
    val importStatus by vm.brushImportStatus.collectAsState()
    importStatus?.let { st ->
        BrushImportStatusDialog(st,
            onRetry = { vm.dismissBrushImportStatus(); if (st.qr) qrImport = true else pkgIn.launch(arrayOf("application/zip", "application/json", "application/octet-stream", "text/plain")) },
            onDismiss = vm::dismissBrushImportStatus,
            onRegion = vm::decodeBrushQrRegion)
    }

    if (confirmDelete) com.vibetoon.ui.motion.AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Удалить кисть?") },
        text = { Text(draft?.title ?: "") },
        confirmButton = { TextButton({ confirmDelete = false; selectedId?.let { select(vm.studioDelete(it)) } }) { Text("Удалить") } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text("Отмена") } }
    )

    // параметры вкладки (Основные … Настройки) - общие для обеих раскладок
    @Composable fun GroupParams(d: BrushPreset) {
        val p = d.params
        val e = p.ext
        val penNow by vm.sandboxPen.collectAsState()
        // почему параметр сейчас не меняет штрих (нет картинки, круглый штамп, палец без нажима)
        @Composable fun Why(k: com.vibetoon.domain.paint.BrushParamLinks.Key) {
            com.vibetoon.domain.paint.BrushParamLinks.inactive(k, p, textures.keys, penNow)?.let {
                Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.tertiary)
            }
        }
        when (group) {
            0 -> {
                OutlinedTextField(d.title, { t -> draft = d.copy(title = t.take(com.vibetoon.domain.paint.BrushExchange.MAX_TITLE)) },
                    label = { Text("Название") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Param("Толщина", BrushMath.sliderFromSize(p.size), 0f..1f, "${p.size.roundToInt()} px", 0.005f) { v -> edit { it.copy(size = BrushMath.sizeFromSlider(v)) } }
                Param("Непрозрачность", p.opacity, 0.01f..1f, pct(p.opacity)) { v -> edit { it.copy(opacity = v) } }
                Param("Толщина в начале", e.startThickness, 0f..1f, pct(e.startThickness)) { v -> ext { it.copy(startThickness = v) } }
                Param("Толщина в конце", e.endThickness, 0f..1f, pct(e.endThickness)) { v -> ext { it.copy(endThickness = v) } }
                Param("Непрозрачность в начале", e.startOpacity, 0f..1f, pct(e.startOpacity)) { v -> ext { it.copy(startOpacity = v) } }
                Param("Непрозрачность в конце", e.endOpacity, 0f..1f, pct(e.endOpacity)) { v -> ext { it.copy(endOpacity = v) } }
                Param("Длина начала", e.startLengthPx, 0f..BrushExtras.MAX_TAPER_PX, "${e.startLengthPx.roundToInt()} px", 1f) { v -> ext { it.copy(startLengthPx = v) } }
                Why(com.vibetoon.domain.paint.BrushParamLinks.Key.START_TAPER)
                Param("Длина конца", e.endLengthPx, 0f..BrushExtras.MAX_END_TAPER_PX, "${e.endLengthPx.roundToInt()} px", 1f) { v -> ext { it.copy(endLengthPx = v) } }
                Why(com.vibetoon.domain.paint.BrushParamLinks.Key.END_TAPER)
                Hint("Концы сужаются и у пальца, и у пера: у пера сужение умножается на нажим")
                // 0.4.8: принудительное ослабление, сохранённое в самой кисти (длины и толщина - из настроек «Стилус»)
                Toggle("Принудительное ослабление у этой кисти", e.forcedTaper) { v -> ext { it.copy(forcedTaper = v) } }
                Hint("Даже если в «Стилус» оно выключено: концы этой кисти сужаются всегда, и у пера тоже. Длины - из настроек «Стилус»")
                Param("Размытие", e.blur, 0f..1f, pct(e.blur)) { v -> ext { it.copy(blur = v) } }
            }
            1 -> {
                TextureRow("Кончик", e.tipId, textures, onPick = { pickTarget = 1; texIn.launch(arrayOf("image/png", "image/jpeg", "image/webp")) }, onClear = { ext { it.copy(tipId = null) } })
                Toggle("Инвертировать картинку", invert) { invert = it }
                Param("Сила кончика", e.tipStrength, 0f..1f, pct(e.tipStrength)) { v -> ext { it.copy(tipStrength = v) } }
                Why(com.vibetoon.domain.paint.BrushParamLinks.Key.TIP_STRENGTH)
                Param("Начальный угол", e.initialAngleDeg, -180f..180f, "${e.initialAngleDeg.roundToInt()}°", 1f) { v -> ext { it.copy(initialAngleDeg = v) } }
                Param("Поворот по штриху", e.rotationFollow, 0f..1f, pct(e.rotationFollow)) { v -> ext { it.copy(rotationFollow = v) } }
                Why(com.vibetoon.domain.paint.BrushParamLinks.Key.ANGLE)
                Param("Соотношение сторон", p.roundness, 0.05f..1f, pct(p.roundness)) { v -> edit { it.copy(roundness = v) } }
                Param("Сглаживание формы", e.shapeSmoothing, 0f..1f, pct(e.shapeSmoothing)) { v -> ext { it.copy(shapeSmoothing = v) } }
                Param("Жёсткость", p.hardness, 0f..1f, pct(p.hardness)) { v -> edit { it.copy(hardness = v) } }
                Param("Интервал", p.spacing, 0.02f..2f, pct(p.spacing)) { v -> edit { it.copy(spacing = v) } }
            }
            2 -> {
                Param("Положение поперёк", e.jitterVertical, 0f..2f, pct(e.jitterVertical)) { v -> ext { it.copy(jitterVertical = v) } }
                Toggle("Не дальше толщины кисти", e.jitterVerticalLimit) { v -> ext { it.copy(jitterVerticalLimit = v) } }
                Why(com.vibetoon.domain.paint.BrushParamLinks.Key.JITTER_VERTICAL_LIMIT)
                Param("Толщина", e.jitterSize, 0f..1f, pct(e.jitterSize)) { v -> ext { it.copy(jitterSize = v) } }
                Param("Непрозрачность", e.jitterOpacity, 0f..1f, pct(e.jitterOpacity)) { v -> ext { it.copy(jitterOpacity = v) } }
                Param("Интервал", e.jitterSpacing, 0f..1f, pct(e.jitterSpacing)) { v -> ext { it.copy(jitterSpacing = v) } }
                Param("Угол", e.jitterAngle, 0f..1f, pct(e.jitterAngle)) { v -> ext { it.copy(jitterAngle = v) } }
                Param("Оттенок", e.jitterHue, 0f..1f, pct(e.jitterHue)) { v -> ext { it.copy(jitterHue = v) } }
                Param("Насыщенность", e.jitterSaturation, 0f..1f, pct(e.jitterSaturation)) { v -> ext { it.copy(jitterSaturation = v) } }
                Param("Яркость", e.jitterBrightness, 0f..1f, pct(e.jitterBrightness)) { v -> ext { it.copy(jitterBrightness = v) } }
            }
            3 -> {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (t in BrushType.values()) FilterChip(selected = e.type == t, onClick = { ext { it.copy(type = t) } }, label = { Text(typeTitle(t), fontSize = 12.sp) })
                }
                Hint(when (e.type) {
                    BrushType.MONO -> "Обычный штамп одним цветом"
                    BrushType.WATERCOLOR -> "Края темнее середины, мазки накапливаются, как акварель"
                    BrushType.DUAL -> "Вторая кисть: текстура узора проступает внутри каждого штампа (нужен узор)"
                    BrushType.OUTLINE -> "Обводка: внутри цвет кисти, по краю кайма темнее того же оттенка; мазок, перекрывший сам себя, остаётся одним контуром"
                })
                Why(com.vibetoon.domain.paint.BrushParamLinks.Key.DUAL)
            }
            4 -> {
                TextureRow("Узор", e.patternId, textures, onPick = { pickTarget = 2; texIn.launch(arrayOf("image/png", "image/jpeg", "image/webp")) }, onClear = { ext { it.copy(patternId = null) } })
                Toggle("Инвертировать картинку", invert) { invert = it }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = e.patternMode == PatternMode.CANVAS, onClick = { ext { it.copy(patternMode = PatternMode.CANVAS) } }, label = { Text("По холсту", fontSize = 12.sp) })
                    FilterChip(selected = e.patternMode == PatternMode.DAB, onClick = { ext { it.copy(patternMode = PatternMode.DAB) } }, label = { Text("По штампу", fontSize = 12.sp) })
                }
                Param("Непрозрачность узора", e.patternStrength, 0f..1f, pct(e.patternStrength)) { v -> ext { it.copy(patternStrength = v) } }
                Param("Нижний предел", e.patternLower, 0f..1f, pct(e.patternLower)) { v -> ext { it.copy(patternLower = v) } }
                Param("Масштаб", e.patternScale, 0.1f..10f, pct(e.patternScale)) { v -> ext { it.copy(patternScale = v) } }
                Param("Угол", e.patternAngleDeg, -180f..180f, "${e.patternAngleDeg.roundToInt()}°", 1f) { v -> ext { it.copy(patternAngleDeg = v) } }
                Param("Смещение X", e.patternOffsetX, -512f..512f, "${e.patternOffsetX.roundToInt()} px", 1f) { v -> ext { it.copy(patternOffsetX = v) } }
                Param("Смещение Y", e.patternOffsetY, -512f..512f, "${e.patternOffsetY.roundToInt()} px", 1f) { v -> ext { it.copy(patternOffsetY = v) } }
                Param("Сглаживание узора", e.patternSmoothing, 0f..1f, pct(e.patternSmoothing)) { v -> ext { it.copy(patternSmoothing = v) } }
                Why(com.vibetoon.domain.paint.BrushParamLinks.Key.PATTERN)
                // 0.8.19: объём зерна - впадины текстуры темнее цвета кисти (фактура гуаши)
                Param("Объём текстуры", e.grainShade, 0f..1f, pct(e.grainShade)) { v -> ext { it.copy(grainShade = v) } }
                // 0.8.21: у кистей с «Нажим → зерно» объём - доля фактуры при сильном нажиме (brushext::grainPressure)
                Hint("С «Нажим → зерно»: сколько фактуры остаётся при сильном нажиме («Пастель»). Без него: впадины текстуры темнее цвета кисти («Гуашь»)")
                Why(com.vibetoon.domain.paint.BrushParamLinks.Key.GRAIN)
            }
            5 -> {
                val speedMax = SpeedThickness.maxFor(p).toFloat()
                Param("Скорость → толщина", e.speedSize.toFloat(), SpeedThickness.MIN.toFloat()..speedMax, "${e.speedSize}", 1f) { v -> ext { it.copy(speedSize = v.roundToInt()) } }
                Hint("100 - как в общей настройке пера. Меньше 100 - быстрый штрих тоньше, больше - толще")
                Param("Скорость → непрозрачность", e.speedOpacity.toFloat(), SpeedThickness.MIN.toFloat()..SpeedThickness.SLIDER_MAX.toFloat(), "${e.speedOpacity}", 1f) { v -> ext { it.copy(speedOpacity = v.roundToInt()) } }
                Param("Скорость → размытие", e.speedBlur, 0f..1f, pct(e.speedBlur)) { v -> ext { it.copy(speedBlur = v) } }
                Param("Нажим → толщина", 1f - p.minSizePercent, 0f..1f, pct(1f - p.minSizePercent)) { v -> edit { it.copy(minSizePercent = 1f - v) } }
                Param("Нажим → непрозрачность", e.pressureOpacity, 0f..1f, pct(e.pressureOpacity)) { v -> ext { it.copy(pressureOpacity = v) } }
                Param("Нажим → размытие", e.pressureBlur, 0f..1f, pct(e.pressureBlur)) { v -> ext { it.copy(pressureBlur = v) } }
                // 0.8.19: слабый нажим - рассыпчатое зерно, сильный - насыщенное (уголь, пастель)
                Param("Нажим → зерно", e.pressureGrain, 0f..1f, pct(e.pressureGrain)) { v -> ext { it.copy(pressureGrain = v) } }
                Why(com.vibetoon.domain.paint.BrushParamLinks.Key.GRAIN)
                Param("Подстройка нажима", e.pressureGamma, 0.2f..5f, "%.2f".format(java.util.Locale.ROOT, e.pressureGamma)) { v -> ext { it.copy(pressureGamma = v) } }
                Why(com.vibetoon.domain.paint.BrushParamLinks.Key.PRESSURE)
            }
            else -> {
                Param("Мин. толщина", BrushMath.sliderFromSize(e.minSizePx), 0f..1f, "${e.minSizePx.roundToInt()} px", 0.005f) { v -> ext { it.copy(minSizePx = BrushMath.sizeFromSlider(v)) } }
                Param("Макс. толщина", BrushMath.sliderFromSize(e.maxSizePx), 0f..1f, "${e.maxSizePx.roundToInt()} px", 0.005f) { v -> ext { it.copy(maxSizePx = BrushMath.sizeFromSlider(v)) } }
                Text("Режим смешивания", fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (b in BrushBlend.values()) FilterChip(selected = e.blend == b, onClick = { ext { it.copy(blend = b) } }, label = { Text(blendTitle(b), fontSize = 12.sp) })
                }
                Hint("Ластик всегда стирает обычным способом")
            }
        }
    }

    val pen by vm.sandboxPen.collectAsState()
    // 0.3.2: урок «Своя кисть» переключает вкладку на ту, о которой шаг
    val coachTargets = Coach.session?.steps?.getOrNull(Coach.index)?.targets
    // 0.5.7: песочница портрета свёрнута/развёрнута (помнится, пока приложение открыто); урок на шагах про неё разворачивает
    val sandboxOpen by vm.studioSandboxOpen.collectAsState()
    androidx.compose.runtime.LaunchedEffect(coachTargets) {
        if (coachTargets?.any { it == "studio:sandbox" || it == "studio:clear" } == true) vm.setStudioSandboxOpen(true)
    }
    androidx.compose.runtime.LaunchedEffect(coachTargets) {
        com.vibetoon.domain.ui.StudioLayout.tabForCoach(coachTargets, GROUPS.size)?.let { group = it }
    }
    // 0.3.2: любой ползунок/тумблер - пробные мазки пересчитываются новой кистью (видно, что меняет параметр)
    androidx.compose.runtime.LaunchedEffect(draft, draftTex, stored) {
        val dd = draft ?: return@LaunchedEffect
        kotlinx.coroutines.delay(60)
        vm.sandboxRestyle(dd.params, stored + draftTex)
    }

    @Composable fun Actions() {
        // 0.5.7: ряд значков в обеих ориентациях (раньше в альбомной - восемь текстовых кнопок): «Новая»,
        // «Дублировать», «Удалить» слева, «Импорт…»/«Экспорт…» справа - они спрашивают способ (файл .vtbrush или
        // QR-код). FlowRow: в узкой правой колонке альбомной раскладки группы переносятся, а не обрезаются.
        FlowRow(Modifier.fillMaxWidth().coachTarget("studio:actions"), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                StudioIcon(androidx.compose.material.icons.Icons.Default.Add, "Новая") { if (flush()) select(vm.studioCreate()) }
                StudioIcon(androidx.compose.material.icons.Icons.Default.ContentCopy, "Дублировать", enabled = selectedId != null) { if (flush()) selectedId?.let { select(vm.studioDuplicate(it)) } }
                StudioIcon(androidx.compose.material.icons.Icons.Default.Delete, "Удалить", enabled = selectedId != null) { confirmDelete = true }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                StudioIcon(androidx.compose.material.icons.Icons.Default.Download, "Импорт…",
                    Modifier.coachTarget("studio:import").coachTarget("studio:qrin")) { importChoice = true }
                StudioIcon(androidx.compose.material.icons.Icons.Default.Upload, "Экспорт…",
                    Modifier.coachTarget("studio:export").coachTarget("studio:exportall").coachTarget("studio:qr")) { exportChoice = true }
            }
        }
        // 0.5.6 (дополнение): итог импорта/экспорта (в т.ч. «QR-код не найден») - здесь, в окне конструктора
        studioMsg?.let { msg ->
            Row(Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.secondaryContainer)
                .semantics { contentDescription = msg }.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(msg, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.weight(1f).padding(vertical = 6.dp))
                StudioIcon(androidx.compose.material.icons.Icons.Default.Close, "Закрыть") { vm.dismissStudioMessage() }
            }
        }
        // 0.4.5: черновик из встроенной кисти - ещё не в списке; «Сохранить» или «Готово» добавит его как свою кисть.
        // 0.5.7: его фишка - в том же ряду, что и свои кисти (пояснение - под песочницей, у «Сохранить»), ползункам
        // остаётся больше места
        val dNow = draft
        val unsaved = dNow != null && com.vibetoon.domain.paint.StudioDraft.isUnsaved(dNow)
        if (own.isEmpty() && !unsaved) Text("Своих кистей пока нет: «Новая» создаёт кисть из текущих настроек", fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 4.dp))
        else Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (unsaved && dNow != null) FilterChip(selected = true, onClick = {}, label = { Text(dNow.title, fontSize = 12.sp, maxLines = 1) })
            for (b in own) FilterChip(selected = b.id == selectedId, onClick = { if (b.id != selectedId && flush()) select(b.id) }, label = { Text(b.title, fontSize = 12.sp, maxLines = 1) })
        }
    }

    @Composable fun Sandbox(mod: Modifier, dd: BrushPreset) {
        val sandboxDesc = L("Песочница: пробный холст")
        val cur by androidx.compose.runtime.rememberUpdatedState(dd)
        val curTex by androidx.compose.runtime.rememberUpdatedState(textures)
        Box(
            mod.clip(RoundedCornerShape(8.dp)).background(Color.White).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                .coachTarget("studio:sandbox")
                // 0.3.2: цель GPU - под размер поля в пикселях экрана (не 640x360 с растяжкой)
                .onSizeChanged { if (it.width > 0 && it.height > 0) vm.sandboxResize(it.width, it.height) }
                .semantics { contentDescription = sandboxDesc }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val stylus = down.type == PointerType.Stylus || down.type == PointerType.Eraser
                        vm.sandboxDown(down.position.x, down.position.y, size.width.toFloat(), size.height.toFloat(), down.pressure, stylus, cur.params, curTex)
                        down.consume()
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            vm.sandboxMove(ch.position.x, ch.position.y, size.width.toFloat(), size.height.toFloat(), ch.pressure, stylus)
                            ch.consume()
                        }
                        vm.sandboxUp()
                    }
                }
        ) {
            val img = image
            if (img != null) androidx.compose.foundation.Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit,
                filterQuality = androidx.compose.ui.graphics.FilterQuality.High)
            else Text("Проведите здесь, чтобы попробовать кисть", fontSize = 12.sp, color = Color(0xFF888888), modifier = Modifier.align(Alignment.Center).padding(8.dp))
        }
    }

    @Composable fun SandboxBar(dd: BrushPreset, collapsible: Boolean = false) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // 0.5.7: портрет - песочницу можно свернуть (ползункам вся высота) и развернуть снова
            if (collapsible) StudioIcon(
                if (sandboxOpen) androidx.compose.material.icons.Icons.Default.ExpandLess else androidx.compose.material.icons.Icons.Default.ExpandMore,
                if (sandboxOpen) "Свернуть песочницу" else "Развернуть песочницу",
                Modifier.coachTarget("studio:collapse")) { vm.setStudioSandboxOpen(!sandboxOpen) }
            if (!collapsible || sandboxOpen) TextButton({ vm.sandboxClear() }, contentPadding = CHIP_PAD, modifier = Modifier.coachTarget("studio:clear")) { Text("Очистить", fontSize = 12.sp) }
            TextButton({ edit { BrushStudio.resetAll(it) } }, contentPadding = CHIP_PAD, modifier = Modifier.coachTarget("studio:reset")) { Text("Сбросить кисть", fontSize = 12.sp) }
            OutlinedButton({ vm.studioSave(dd, draftTex)?.let { id -> selectedId = id; draft = vm.customBrushes.value.firstOrNull { it.id == id } ?: dd; base = draft; draftTex = emptyMap() } },
                contentPadding = CHIP_PAD, modifier = Modifier.coachTarget("studio:save")) { Text("Сохранить", fontSize = 12.sp) }
        }
        if (com.vibetoon.domain.paint.StudioDraft.isUnsaved(dd)) Hint("Копия текущей кисти: правки сохранятся как своя кисть")
        else if (com.vibetoon.domain.paint.StudioDraft.dirty(dd, base)) Hint("Есть несохранённые правки: «Готово» сохранит их")
        if (!collapsible || sandboxOpen) Hint(if (pen) "Перо: толщину и непрозрачность задаёт нажим, концы штриха сужаются по «Длина начала» и «Длина конца»"
             else "Палец: нажима нет - «Нажим → …» не действуют, концы штриха сужаются по «Длина начала» и «Длина конца»")
    }

    @Composable fun Tabs(mod: Modifier) {
        Column(mod) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                GROUPS.forEachIndexed { i, g ->
                    FilterChip(selected = group == i, onClick = { group = i }, label = { Text(g, fontSize = 12.sp) }, modifier = tabCoach(i))
                }
            }
            val dd = draft
            // 0.3.3: панель параметров сообщает ползункам, что прокручивается (свайп по ней не меняет значения)
            val paramScroll = rememberScrollState()
            var lastScrollEnd by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
            androidx.compose.runtime.LaunchedEffect(paramScroll) {
                var was = false
                androidx.compose.runtime.snapshotFlow { paramScroll.isScrollInProgress }.collect { now ->
                    if (was && !now) lastScrollEnd = android.os.SystemClock.uptimeMillis()
                    was = now
                }
            }
            val scrollBusy: () -> Boolean = {
                com.vibetoon.domain.ui.ScrubGesture.parentBusy(paramScroll.isScrollInProgress, lastScrollEnd, android.os.SystemClock.uptimeMillis())
            }
            if (dd != null) Column(Modifier.weight(1f, fill = false).fillMaxWidth().coachTarget("studio:params").verticalScroll(paramScroll).padding(top = 4.dp)) {
                androidx.compose.runtime.CompositionLocalProvider(com.vibetoon.ui.inspector.LocalSliderScrollBusy provides scrollBusy) {
                    GroupParams(dd)
                }
            }
        }
    }

    AdaptiveDialog(
        onDismissRequest = { finish() }, title = "Конструктор кистей", maxWidth = 1000.dp, scrollable = false,
        headerActions = { TextButton({ finish() }, modifier = Modifier.coachTarget("studio:done")) { Text("Готово") } },
        overlay = { if (Coach.session != null) CoachOverlay(dialog = true) }
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f, fill = false)) {
            val wDp = maxWidth.value
            val hDp = if (constraints.hasBoundedHeight) maxHeight.value else 640f
            val boxH = if (constraints.hasBoundedHeight) maxHeight else 640.dp
            val two = com.vibetoon.domain.ui.StudioLayout.mode(wDp, hDp) == com.vibetoon.domain.ui.StudioLayout.Mode.TWO_COLUMNS
            val d = draft
            if (d == null) Column(Modifier.fillMaxWidth()) { Actions() }
            else if (two) Row(Modifier.fillMaxWidth().height(boxH), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // альбомная/широкая: слева песочница на всю высоту, справа список, вкладки и параметры
                Column(Modifier.weight(com.vibetoon.domain.ui.StudioLayout.LEFT_FRACTION).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Sandbox(Modifier.fillMaxWidth().weight(1f), d)
                    SandboxBar(d)
                }
                Column(Modifier.weight(1f - com.vibetoon.domain.ui.StudioLayout.LEFT_FRACTION).fillMaxHeight()) {
                    Actions()
                    Tabs(Modifier.weight(1f).fillMaxWidth())
                }
            } else Column(Modifier.fillMaxWidth().height(boxH)) {
                // портрет: песочница сверху (не выше трети окна), параметрам всегда остаётся место; 0.5.7: свёрнутая
                // песочница отдаёт свою высоту ползункам
                Actions()
                val sbH = com.vibetoon.domain.ui.StudioLayout.sandboxHeightDp(wDp, hDp, chromeDp = 150f)
                if (sandboxOpen) Sandbox(Modifier.fillMaxWidth().height(sbH.dp), d)
                SandboxBar(d, collapsible = true)
                Tabs(Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

/** 0.5.6 (дополнение): значок ряда действий конструктора (0.5.7 - в обеих ориентациях); подпись - для диктора и долгого нажатия. */
@Composable
private fun StudioIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    androidx.compose.material3.IconButton(onClick = onClick, enabled = enabled, modifier = modifier.size(44.dp)) {
        androidx.compose.material3.Icon(icon, L(desc), modifier = Modifier.size(24.dp))
    }
}

/** Цели урока «Своя кисть» для вкладок (StudioLayout.TAB_PREFIX + номер); литералы - их проверяет тест уроков. */
private fun tabCoach(i: Int): Modifier = when (i) {
    0 -> Modifier.coachTarget("studio:tab:0")
    1 -> Modifier.coachTarget("studio:tab:1")
    2 -> Modifier.coachTarget("studio:tab:2")
    3 -> Modifier.coachTarget("studio:tab:3")
    4 -> Modifier.coachTarget("studio:tab:4")
    5 -> Modifier.coachTarget("studio:tab:5")
    6 -> Modifier.coachTarget("studio:tab:6")
    else -> Modifier
}

private val GROUPS = listOf("Основные", "Форма", "Разброс", "Тип кисти", "Текстура узора", "Динамика", "Настройки")

private val CHIP_PAD = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp)

private fun pct(v: Float) = "${(v * 100).roundToInt()}%"

private fun typeTitle(t: BrushType) = when (t) { BrushType.MONO -> "Моно"; BrushType.WATERCOLOR -> "Акварель"; BrushType.DUAL -> "Двойная"; BrushType.OUTLINE -> "Обводка" }

private fun blendTitle(b: BrushBlend) = when (b) { BrushBlend.NORMAL -> "Обычный"; BrushBlend.ADD -> "Сложение"; BrushBlend.SCREEN -> "Экран (смешивание)"; BrushBlend.BEHIND -> "Позади" }

/**
 * 0.3.6: параметр конструктора - свой ползунок StudioSlider (крупная дорожка, касание в любом месте, точные кнопки
 * − / +, защита от прокрутки списка); с быстрой панелью кисти ползунок не связан. [step] - шаг кнопок (0 - авто).
 */
@Composable
private fun Param(label: String, value: Float, range: ClosedFloatingPointRange<Float>, shown: String, step: Float = 0f, onChange: (Float) -> Unit) =
    StudioSlider(label, value, range, shown, step, onChange)

@Composable
private fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange)
    }
}

@Composable
private fun Hint(text: String) = Text(text, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** Текстура кончика/узора: миниатюра, «Выбрать картинку…» и «Убрать». */
@Composable
private fun TextureRow(label: String, id: String?, textures: Map<String, BrushTexture>, onPick: () -> Unit, onClear: () -> Unit) {
    val t = id?.let { textures[it] }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, fontSize = 13.sp, modifier = Modifier.widthIn(min = 64.dp))
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)).background(Color.White).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp))) {
            if (t != null) {
                // 0.4.6: уменьшенная миниатюра вместо картинки во весь размер текстуры (TextureThumb)
                val bmp = remember(t) {
                    com.vibetoon.domain.paint.TextureThumb.alpha(t.gray, t.w, t.h)?.let { th ->
                        android.graphics.Bitmap.createBitmap(th.argb, th.w, th.h, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
                    }
                }
                if (bmp != null) androidx.compose.foundation.Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        }
        OutlinedButton(onPick) { Text("Выбрать картинку…", fontSize = 12.sp) }
        if (id != null) TextButton(onClear) { Text("Убрать", fontSize = 12.sp) }
    }
    if (id != null && t == null) Hint("Текстура не найдена: кисть рисует без неё")
}
