package com.vibetoon.ui.inspector

import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.vibetoon.ui.motion.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import com.vibetoon.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.vibetoon.domain.paint.ColorPalette
import com.vibetoon.domain.paint.ColorModels
import com.vibetoon.domain.paint.ColorMemory
import com.vibetoon.domain.paint.PaletteExchange
import com.vibetoon.domain.paint.UserPalette
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import com.vibetoon.domain.paint.ColorPickerLayout
import androidx.compose.runtime.rememberUpdatedState
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Выбор цвета: круг HSV (угол - оттенок, радиус - насыщенность; яркость затемняет весь круг), палитра с «⋮»,
 * образцы, пипетка, превью [старый | новый], HEX, вкладки HSV / RGB / HSB и три ползунка с полями чисел.
 * 0.3.1: раскладка зависит от ширины окна ([ColorPickerLayout]) - в портрете телефона ничего не обрезается.
 * Каждое изменение сразу уходит в [onColor] (цвет виден на холсте).
 */
@Composable
fun ColorPickerDialog(
    initial: Long,
    onColor: (Long) -> Unit,
    onEyedropper: () -> Unit,
    onDismiss: () -> Unit,
    /** 0.8.22: содержимое без диалога - для плавающего окна цвета ([com.vibetoon.ui.ColorWindowOverlay]). */
    asWindow: Boolean = false,
    /** 0.8.22: кнопка «В окно» - открепить круг цвета в плавающее окно (null - кнопки нет). */
    onDetach: (() -> Unit)? = null
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = ctx.getSharedPreferences("vt_colors", android.content.Context.MODE_PRIVATE)
    // Спринт 62: окно помнит оттенок, насыщенность и яркость до обнуления (ColorMemory) - открытое на чёрном,
    // оно ставит маркер круга туда, где он был, а яркость 0 → 100 % возвращает прежний цвет, а не серый
    val hsv = remember { ColorMemory.open(initial, ColorMemory.decode(prefs.getString(ColorMemory.PREF_KEY, null))) }
    var hue by remember { mutableFloatStateOf(hsv.h) }
    var sat by remember { mutableFloatStateOf(hsv.s) }
    var value by remember { mutableFloatStateOf(hsv.v) }
    var lit by remember { mutableFloatStateOf(hsv.lit) }
    var hex by remember { mutableStateOf(hexOf(initial)) }
    // Спринт 37: режим «Круг / RGB / HSB» запоминается между открытиями окна
    var mode by remember { mutableStateOf(prefs.getInt("mode", ColorModels.MODE_WHEEL).takeIf { it in ColorModels.MODES } ?: ColorModels.MODE_WHEEL) }
    var palette by remember { mutableStateOf(ColorPalette.decode(prefs.getString("recent", null))) }
    fun saveColor(c: Long) {
        palette = ColorPalette.add(palette, c)
        prefs.edit().putString("recent", ColorPalette.encode(palette)).apply()
    }
    // Спринт 39: свои палитры (в «vt_app» - попадают в резервную копию настроек), импорт/экспорт файлом
    val appPrefs = ctx.getSharedPreferences("vt_app", android.content.Context.MODE_PRIVATE)
    var palettes by remember { mutableStateOf(PaletteExchange.load(appPrefs.getString(PaletteExchange.PREF_KEY, null))) }
    var palIndex by remember { mutableStateOf(-1) }   // -1 - последние цвета
    var palMenu by remember { mutableStateOf(false) }
    var palMore by remember { mutableStateOf(false) }
    val appSt = com.vibetoon.ui.theme.LocalAppSettings.current
    fun notify(ru: String) {
        android.widget.Toast.makeText(ctx, com.vibetoon.ui.i18n.translate(ctx, appSt?.effectiveLang, ru), android.widget.Toast.LENGTH_LONG).show()
    }
    fun storePalettes(list: List<UserPalette>) {
        palettes = list
        appPrefs.edit().putString(PaletteExchange.PREF_KEY, PaletteExchange.encode(list)).apply()
    }
    val palOut = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val list = palettes.ifEmpty { listOf(UserPalette(com.vibetoon.ui.i18n.translate(ctx, appSt?.effectiveLang, "Последние цвета"), palette)) }
            val ok = list.any { it.colors.isNotEmpty() } && runCatching { ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(PaletteExchange.encode(list).toByteArray()) } != null }.getOrDefault(false)
            notify(if (ok) "Палитры экспортированы: ${list.size}" else "Не удалось сохранить файл палитры")
        }
    }
    val palIn = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { ctx.contentResolver.openInputStream(uri)?.use { com.vibetoon.domain.paint.BrushExchange.readLimited(it) ?: "\u0000too-big" } }.getOrNull()
            when {
                text == null -> notify("Не удалось открыть файл")
                text == "\u0000too-big" -> notify(com.vibetoon.domain.paint.ExchangeError.TOO_BIG.ru)
                else -> {
                    val r = PaletteExchange.decode(text, com.vibetoon.ui.i18n.translate(ctx, appSt?.effectiveLang, "Палитра"))
                    if (r.ok) {
                        val before = palettes.size
                        val merged = PaletteExchange.merge(palettes, r.items)
                        storePalettes(merged)
                        if (merged.size > before) palIndex = before   // сразу показываем первую импортированную палитру
                        val added = merged.size - before
                        notify(if (added < r.items.size) "Импортировано палитр: $added, не поместилось: ${r.items.size - added} (не больше 50)" else PaletteExchange.report(r))
                    } else notify(PaletteExchange.report(r))
                }
            }
        }
    }
    val shownColors = palettes.getOrNull(palIndex)?.colors ?: palette

    fun current(): Long = ColorModels.argb(hue.coerceIn(0f, 360f), sat.coerceIn(0f, 1f), value.coerceIn(0f, 1f))
    fun memo(): ColorMemory.Memo = ColorMemory.Memo(current(), hue, sat, value, lit)
    fun applyMemo(m: ColorMemory.Memo) { hue = m.h; sat = m.s; value = m.v; lit = m.lit }
    /** Готовый цвет (палитра, HEX, RGB): оттенок серого/чёрного не сбрасывается в 0. */
    fun setArgb(c: Long) = applyMemo(ColorMemory.withArgb(memo(), c))
    /** Яркость (круг: ползунок, HSB: B): оттенок и насыщенность стоят, яркость до обнуления запоминается. */
    fun setValue(v: Float) = applyMemo(ColorMemory.withValue(memo(), v))
    // запись уходит в настройки при любом закрытии окна (Готово, мимо окна, пипетка)
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { prefs.edit().putString(ColorMemory.PREF_KEY, ColorMemory.encode(memo())).apply() }
    }
    fun push() {
        val c = current()
        hex = hexOf(c)
        onColor(c)
    }
    fun close() { saveColor(current()); onDismiss() }
    // 0.8.22: окно открыто долго - цвет, взятый пипеткой или из панели, приходит снаружи; окно встаёт на него
    // (оттенок чёрного/серого сохраняется, как у палитры). Свой же цвет (только что выбранный) ничего не сбрасывает.
    if (asWindow) androidx.compose.runtime.LaunchedEffect(initial) {
        if ((initial and 0xFFFFFFL) != (current() and 0xFFFFFFL)) { setArgb(initial); hex = hexOf(current()) }
    }

    // 0.3.1: раскладка по ширине окна (ColorPickerLayout): в портрете телефона круг и палитра сверху, вкладки
    // HSV / RGB / HSB равными долями на всю ширину (раньше чипы в прокрутке обрезались и наезжали), ниже три ползунка
    @Composable
    fun Wheel(sizeDp: Float) {
        Canvas(
            Modifier
                .size(sizeDp.dp)
                .pointerInput(Unit) {
                    fun pick(o: Offset) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val dx = o.x - c.x
                        val dy = o.y - c.y
                        val r = min(size.width, size.height) / 2f
                        var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                        if (deg < 0) deg += 360f
                        // чёрный нельзя "покрасить" без яркости: возвращается яркость до обнуления (спринт 62)
                        applyMemo(ColorMemory.pickWheel(memo(), deg, (sqrt(dx * dx + dy * dy) / r).coerceIn(0f, 1f)))
                        push()
                    }
                    detectTapGestures { pick(it) }
                }
                .pointerInput(Unit) {
                    fun pick(o: Offset) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val dx = o.x - c.x
                        val dy = o.y - c.y
                        val r = min(size.width, size.height) / 2f
                        var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                        if (deg < 0) deg += 360f
                        applyMemo(ColorMemory.pickWheel(memo(), deg, (sqrt(dx * dx + dy * dy) / r).coerceIn(0f, 1f)))
                        push()
                    }
                    detectDragGestures(onDragStart = { pick(it) }) { change, _ -> change.consume(); pick(change.position) }
                }
        ) {
            val c = center
            val r = size.minDimension / 2f
            val hues = (0..6).map { Color.hsv((it * 60f) % 360f, 1f, 1f) }
            drawCircle(Brush.sweepGradient(hues, c), r, c)
            drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent), c, r), r, c)
            drawCircle(Color.Black.copy(alpha = 1f - value.coerceIn(0f, 1f)), r, c)   // яркость (V) затемняет весь круг
            val rad = Math.toRadians(hue.toDouble())
            val p = Offset(c.x + (cos(rad) * sat * r).toFloat(), c.y + (sin(rad) * sat * r).toFloat())
            drawCircle(Color.White, 9.dp.toPx(), p, style = Stroke(3.dp.toPx()))
            drawCircle(Color.Black, 9.dp.toPx() + 1.5.dp.toPx(), p, style = Stroke(1.dp.toPx()))
        }
    }

    /** Вкладки режима: равные доли ширины, без прокрутки; выбор запоминается (спринт 37). */
    @Composable
    fun ModeTabs() {
        val shape = RoundedCornerShape(10.dp)
        Row(Modifier.fillMaxWidth().clip(shape).border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline), shape)) {
            for (m in ColorModels.MODES) {
                val on = mode == m
                Box(
                    Modifier.weight(1f).height(36.dp)
                        .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .selectable(selected = on, role = Role.Tab, onClick = { mode = m; prefs.edit().putInt("mode", m).apply() }),
                    contentAlignment = Alignment.Center
                ) {
                    Text(ColorModels.modeLabel(m), fontSize = 13.sp, maxLines = 1, softWrap = false,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.Bold else null,
                        color = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }

    /** Три ползунка с полями чисел (% у насыщенности и яркости, ° у оттенка). */
    @Composable
    fun Sliders(fieldDp: Float) {
        val ch = ColorPickerLayout.channels(mode)
        when (mode) {
            ColorModels.MODE_RGB -> {
                val rgb = ColorModels.rgbOf(current())
                ChannelSlider("R", rgb.r, 255, ch[0].suffix, listOf(Color(0, rgb.g, rgb.b), Color(255, rgb.g, rgb.b)), fieldDp) { setArgb(ColorModels.argb(rgb.copy(r = it))); push() }
                ChannelSlider("G", rgb.g, 255, ch[1].suffix, listOf(Color(rgb.r, 0, rgb.b), Color(rgb.r, 255, rgb.b)), fieldDp) { setArgb(ColorModels.argb(rgb.copy(g = it))); push() }
                ChannelSlider("B", rgb.b, 255, ch[2].suffix, listOf(Color(rgb.r, rgb.g, 0), Color(rgb.r, rgb.g, 255)), fieldDp) { setArgb(ColorModels.argb(rgb.copy(b = it))); push() }
            }
            ColorModels.MODE_HSB -> {
                val (hi, si, bi) = ColorModels.hsbInts(ColorModels.Hsb(hue, sat, value))
                ChannelSlider("H", hi, 360, "°", (0..6).map { Color.hsv((it * 60f) % 360f, 1f, 1f) }, fieldDp) { hue = it.toFloat().coerceIn(0f, 360f); if (value < ColorMemory.DARK && sat > 0f) value = lit; push() }
                ChannelSlider("S", si, 100, "%", listOf(Color.hsv(hue % 360f, 0f, value), Color.hsv(hue % 360f, 1f, value)), fieldDp) { sat = it / 100f; push() }
                ChannelSlider("B", bi, 100, "%", listOf(Color.Black, Color.hsv(hue % 360f, sat, 1f)), fieldDp) { setValue(it / 100f); push() }
            }
            else -> {
                // HSV (круг): те же оттенок и насыщенность, что у круга, яркость V - как прежний ползунок «Яркость»
                val (hi, si, vi) = ColorModels.hsbInts(ColorModels.Hsb(hue, sat, value))
                ChannelSlider(ch[0].label, hi, ch[0].max, ch[0].suffix, (0..6).map { Color.hsv((it * 60f) % 360f, 1f, 1f) }, fieldDp) { hue = it.toFloat().coerceIn(0f, 360f); if (value < ColorMemory.DARK && sat > 0f) value = lit; push() }
                ChannelSlider(ch[1].label, si, ch[1].max, ch[1].suffix, listOf(Color.hsv(hue % 360f, 0f, value), Color.hsv(hue % 360f, 1f, value)), fieldDp) { sat = it / 100f; push() }
                ChannelSlider(ch[2].label, vi, ch[2].max, ch[2].suffix, listOf(Color.Black, Color.hsv(hue % 360f, sat, 1f)), fieldDp) { setValue(it / 100f); push() }
            }
        }
    }

    /** Превью [старый | новый]. */
    @Composable
    fun Preview() {
        Row(Modifier.clip(RoundedCornerShape(10.dp)).border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline), RoundedCornerShape(10.dp))) {
            Box(Modifier.size(width = 34.dp, height = 40.dp).background(Color(initial.toInt() or 0xFF000000.toInt())))
            Box(Modifier.size(width = 34.dp, height = 40.dp).background(Color(current().toInt())))
        }
    }

    @Composable
    fun HexField(modifier: Modifier) {
        OutlinedTextField(
            value = hex,
            onValueChange = { v ->
                val clean = v.uppercase().filter { it.isDigit() || it in 'A'..'F' || it == '#' }.take(7)
                hex = clean
                // 6 знаков или короткая запись #RGB (спринт 37)
                val argb = if (clean.removePrefix("#").length == 6 || clean.removePrefix("#").length == 3) ColorModels.parseHex(clean) else null
                if (argb != null) {
                    setArgb(argb)
                    onColor(argb)
                }
            },
            singleLine = true,
            label = { Text("HEX") },
            modifier = modifier
        )
    }

    /** Пипетка: в компактной раскладке - кнопка-значок рядом с текущим цветом, в широкой - кнопка с подписью. */
    @Composable
    fun EyedropperIcon() {
        androidx.compose.material3.OutlinedIconButton(onClick = { onEyedropper(); if (!asWindow) onDismiss() }, modifier = Modifier.size(40.dp)) {
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.Colorize, com.vibetoon.ui.i18n.L("Пипетка"))
        }
    }

    // спринт 39: выбор палитры (последние цвета или своя) и меню «Импорт / Экспорт»
    @Composable
    fun PaletteRow() {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.weight(1f)) {
                OutlinedButton(onClick = { palMenu = true }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp), modifier = Modifier.height(30.dp).fillMaxWidth()) {
                    com.vibetoon.ui.DropText(palettes.getOrNull(palIndex)?.name ?: "Последние цвета", 12.sp)
                }
                androidx.compose.material3.DropdownMenu(expanded = palMenu, onDismissRequest = { palMenu = false }) {
                    androidx.compose.material3.DropdownMenuItem(text = { Text("Последние цвета") }, onClick = { palMenu = false; palIndex = -1 })
                    for ((i, pal) in palettes.withIndex())
                        androidx.compose.material3.DropdownMenuItem(text = { Text("${pal.name} (${pal.colors.size})") }, onClick = { palMenu = false; palIndex = i })
                }
            }
            Box {
                androidx.compose.material3.IconButton(onClick = { palMore = true }, modifier = Modifier.size(30.dp)) {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.MoreVert, com.vibetoon.ui.i18n.L("Палитры"))
                }
                androidx.compose.material3.DropdownMenu(expanded = palMore, onDismissRequest = { palMore = false }) {
                    androidx.compose.material3.DropdownMenuItem(text = { Text("Новая палитра из последних цветов") }, enabled = palette.isNotEmpty() && palettes.size < PaletteExchange.MAX_PALETTES, onClick = {
                        palMore = false
                        val name = com.vibetoon.ui.i18n.translate(ctx, appSt?.effectiveLang, "Палитра") + " ${palettes.size + 1}"
                        storePalettes(PaletteExchange.merge(palettes, listOf(UserPalette(name, palette))))
                        palIndex = palettes.size - 1
                        notify("Палитра сохранена")
                    })
                    androidx.compose.material3.DropdownMenuItem(text = { Text("Импорт палитры…") }, onClick = { palMore = false; palIn.launch(arrayOf("*/*")) })
                    androidx.compose.material3.DropdownMenuItem(text = { Text("Экспорт палитр…") }, onClick = { palMore = false; palOut.launch("vibetoon-palettes.json") })
                    if (palIndex >= 0) androidx.compose.material3.DropdownMenuItem(text = { Text("Удалить палитру") }, onClick = {
                        palMore = false
                        storePalettes(palettes.filterIndexed { i, _ -> i != palIndex })
                        palIndex = -1
                        notify("Палитра удалена")
                    })
                }
            }
        }
    }

    @Composable
    fun Swatches() {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = {
                val pal = palettes.getOrNull(palIndex)
                if (pal == null) saveColor(current())
                else if (pal.colors.size >= PaletteExchange.MAX_COLORS) notify("В палитре уже 64 цвета")
                else storePalettes(palettes.mapIndexed { i, p -> if (i == palIndex) p.copy(colors = (p.colors + (current() and 0xFFFFFFFFL)).distinct()) else p })
            }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(28.dp)) { Text("+") }
            for (c in shownColors) {
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(Color(c.toInt() or 0xFF000000.toInt()))
                        .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline), CircleShape)
                        .pointerInput(c) {
                            detectTapGestures { setArgb(c); push() }
                        }
                )
            }
        }
    }

    if (asWindow) {
        // 0.8.22: плавающее окно - компактно: круг | образцы, пипетка и цвет; ниже три ползунка. Палитры, HEX и
        // вкладки - в полном окне (кнопка цвета на панели, пока окно закрыто)
        // 0.8.23: круг по ширине окна (узкий экран - окно уже, круг меньше, правая колонка не обрезается)
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wheelDp = ColorPickerLayout.windowWheelDp(maxWidth.value - 16f)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding8(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                Wheel(wheelDp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        EyedropperIcon()
                        Preview()
                    }
                    Swatches()
                }
            }
            Sliders(ColorPickerLayout.WINDOW_FIELD_DP)
        }
        }
        return
    }
    AlertDialog(
        onDismissRequest = ::close,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.94f).widthIn(max = 720.dp),
        text = {
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                val spec = ColorPickerLayout.spec(maxWidth.value)
                if (!spec.wide) {
                    // компактная (телефон, портрет): круг | палитра, образцы, пипетка + цвет, HEX; вкладки; ползунки
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ColorPickerLayout.GAP_DP.dp), verticalAlignment = Alignment.Top) {
                            Wheel(spec.wheelDp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                PaletteRow()
                                Swatches()
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    EyedropperIcon()
                                    Preview()
                                }
                                HexField(Modifier.fillMaxWidth())
                            }
                        }
                        ModeTabs()
                        Sliders(spec.fieldDp)
                    }
                } else {
                    // широкая (планшет, ландшафт): круг, превью, HEX и пипетка слева; палитра, вкладки и ползунки справа
                    Row(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(ColorPickerLayout.GAP_DP.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(Modifier.width(spec.wheelDp.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Wheel(spec.wheelDp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                EyedropperIcon()
                                Preview()
                            }
                            HexField(Modifier.fillMaxWidth())
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            PaletteRow()
                            Swatches()
                            ModeTabs()
                            Sliders(spec.fieldDp)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(::close) { Text("Готово") } },
        // 0.8.22: круг цвета - в плавающее окно (пока оно открыто, кружка на верхней панели нет)
        dismissButton = onDetach?.let { detach -> { TextButton({ saveColor(current()); detach() }) { Text("В окно") } } }
    )
}

private fun Modifier.padding8(): Modifier = this.then(Modifier.padding(horizontal = 8.dp, vertical = 6.dp))

private fun hexOf(argb: Long) = ColorModels.hex(argb)

/**
 * Спринт 37: ползунок канала цвета - подпись, полоса-градиент (касание и протяжка ставят значение там, где палец) и
 * поле для точного числа 0..[max]. Ввод больше [max] обрезается, пустое поле значение не меняет.
 */
@Composable
private fun ChannelSlider(label: String, value: Int, max: Int, suffix: String, track: List<Color>, fieldDp: Float = 72f, onValue: (Int) -> Unit) {
    val out by rememberUpdatedState(onValue)
    var text by remember(value) { mutableStateOf(value.toString()) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 13.sp, modifier = Modifier.width(16.dp))
        Canvas(
            Modifier.weight(1f).height(26.dp)
                .pointerInput(max) {
                    detectTapGestures { o -> out(Math.round(o.x / size.width.coerceAtLeast(1) * max).coerceIn(0, max)) }
                }
                .pointerInput(max) {
                    detectDragGestures(onDragStart = { o -> out(Math.round(o.x / size.width.coerceAtLeast(1) * max).coerceIn(0, max)) }) { change, _ ->
                        change.consume(); out(Math.round(change.position.x / size.width.coerceAtLeast(1) * max).coerceIn(0, max))
                    }
                }
        ) {
            val h = size.height
            val r = androidx.compose.ui.geometry.CornerRadius(h / 2f, h / 2f)
            drawRoundRect(Brush.horizontalGradient(track), topLeft = Offset(0f, h * 0.2f), size = androidx.compose.ui.geometry.Size(size.width, h * 0.6f), cornerRadius = r)
            val x = (value.toFloat() / max).coerceIn(0f, 1f) * size.width
            drawCircle(Color.White, h * 0.42f, Offset(x, h / 2f), style = Stroke(3.dp.toPx()))
            drawCircle(Color.Black, h * 0.42f + 1.5.dp.toPx(), Offset(x, h / 2f), style = Stroke(1.dp.toPx()))
        }
        OutlinedTextField(
            value = text,
            onValueChange = { v ->
                val digits = v.filter { it.isDigit() }.take(3)
                text = digits
                ColorModels.parseChannel(digits, max)?.let { out(it) }
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            modifier = Modifier.width(fieldDp.dp)
        )
        Text(suffix, fontSize = 12.sp, modifier = Modifier.width(14.dp))
    }
}
