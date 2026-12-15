package com.vibetoon.ui.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import com.vibetoon.ui.i18n.Text

/**
 * 0.5.6 (дополнение): «Импорт» и «Экспорт» кистей - и в конструкторе, и в меню ⋮ кистей - сначала спрашивают способ:
 * файл .vtbrush или QR-код. [onFile]/[onAll]/[onQr] = null - способ сейчас недоступен (кнопка серая, [disabledHint]).
 */
@Composable
fun BrushImportChoiceDialog(onFile: () -> Unit, onQr: () -> Unit, onDismiss: () -> Unit) {
    com.vibetoon.ui.motion.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Импорт кистей") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceButton(Icons.Default.FileOpen, "Из файла (.vtbrush)") { onDismiss(); onFile() }
                ChoiceButton(Icons.Default.QrCodeScanner, "Из QR-кода (Картинка)") { onDismiss(); onQr() }
                Text("Кисти добавляются к своим, существующие не меняются", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Отмена") } }
    )
}

@Composable
fun BrushExportChoiceDialog(onFile: (() -> Unit)?, onAll: (() -> Unit)?, onQr: (() -> Unit)?, onDismiss: () -> Unit, disabledHint: String? = null) {
    com.vibetoon.ui.motion.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Экспорт кистей") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceButton(Icons.Default.Save, "В файл (.vtbrush)", enabled = onFile != null) { onDismiss(); onFile?.invoke() }
                if (onAll != null) ChoiceButton(Icons.Default.Folder, "Все свои кисти в файл (.vtbrush)") { onDismiss(); onAll() }
                ChoiceButton(Icons.Default.QrCode2, "В QR-код", enabled = onQr != null) { onDismiss(); onQr?.invoke() }
                if (disabledHint != null && (onFile == null || onQr == null)) Text(disabledHint, fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Отмена") } }
    )
}

/**
 * 0.5.7: окно импорта кистей, пока импорт идёт или закончился ошибкой ([com.vibetoon.ui.MainViewModel.brushImportStatus]):
 * «Читаю…» с индикатором, затем текст ошибки здесь же - а не строкой на холсте позади окон. [onRetry] - выбрать
 * другую картинку (снова окно «Кисть из QR-кода») или другой файл.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun BrushImportStatusDialog(
    status: com.vibetoon.ui.MainViewModel.BrushImportStatus,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onRegion: (Float, Float, Float, Float) -> Unit = { _, _, _, _ -> }
) {
    val err = status.error
    val frame = status.frame
    // 0.5.8: рамка в долях картинки (l, t, r, b); новая картинка - рамка заново (поля 10%);
    // rememberSaveable: рамка переживает поворот экрана (картинка - в модели)
    // 0.8.5: несколько кодов на фото - рамка сразу вокруг первого кода кисти (QrScan.initial / cropRegion)
    val spots = frame?.spots.orEmpty()
    var picked by androidx.compose.runtime.saveable.rememberSaveable(frame?.preview) { mutableStateOf(com.vibetoon.domain.qr.QrScan.initial(spots)) }
    var region by androidx.compose.runtime.saveable.rememberSaveable(frame?.preview) {
        mutableStateOf(com.vibetoon.domain.qr.QrScan.cropRegion(spots, picked) ?: floatArrayOf(0.1f, 0.1f, 0.9f, 0.9f))
    }
    fun pick(i: Int) { com.vibetoon.domain.qr.QrScan.cropRegion(spots, i)?.let { picked = i; region = it } }
    com.vibetoon.ui.motion.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (status.qr) "Кисть из QR-кода" else "Импорт кистей") },
        text = {
            // 0.5.8: прокрутка - в альбомной ориентации телефона картинка с рамкой, ход чтения и ошибка не обрезаются
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (status.reading) androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    androidx.compose.material3.CircularProgressIndicator(Modifier.padding(end = 12.dp).size(22.dp), strokeWidth = 2.dp)
                    Text(if (status.qr) "Читаю QR-код с картинки…" else "Читаю файл кистей…", fontSize = 13.sp)
                }
                if (frame != null) {
                    if (frame.multi) {
                        // 0.8.5: на фото несколько QR-кодов - окно обрезки: какой код импортировать, решает пользователь
                        Text("На фото несколько QR-кодов: ${spots.size}. Коснитесь нужного кода или обведите его рамкой и нажмите «Распознать»", fontSize = 13.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for ((i, spot) in spots.withIndex()) {
                                val label = when {
                                    spot.isBrush -> "Код ${i + 1} · кисть"
                                    spot.text != null -> "Код ${i + 1} · другой QR"
                                    else -> "Код ${i + 1} · не прочитан"
                                }
                                if (i == picked) androidx.compose.material3.FilledTonalButton({ pick(i) }, enabled = !frame.busy) { Text(label, fontSize = 12.sp) }
                                else OutlinedButton({ pick(i) }, enabled = !frame.busy) { Text(label, fontSize = 12.sp) }
                            }
                        }
                        if (spots.all { it.text != null && !it.isBrush }) Text("Ни один из найденных кодов не похож на код кисти VibeToon", fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.tertiary)
                    } else {
                        // 2) автопоиск не нашёл код - ручной режим: рамка на картинке, читается только она
                        Text("Автопоиск не нашёл QR-код. Обведите код рамкой и нажмите «Распознать»", fontSize = 13.sp)
                    }
                    QrFrameEditor(frame.preview, region, enabled = !frame.busy, spots = spots, picked = picked, onPick = ::pick) { region = it; picked = -1 }
                    TextButton({ region = floatArrayOf(0f, 0f, 1f, 1f); picked = -1 }, enabled = !frame.busy) { Text("Весь кадр") }
                    if (frame.busy) androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        androidx.compose.material3.CircularProgressIndicator(Modifier.padding(end = 12.dp).size(22.dp), strokeWidth = 2.dp)
                        Text("Читаю выбранную область…", fontSize = 13.sp)
                    }
                }
                if (err != null) {
                    Text(err, fontSize = 13.sp, color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer, androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).padding(10.dp))
                    if (status.qr) Text("Подойдёт QR-код кисти из VibeToon: сохранённая картинка, скриншот или снимок, код целиком в кадре", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            if (frame != null) TextButton({ onRegion(region[0], region[1], region[2], region[3]) }, enabled = !frame.busy) { Text("Распознать") }
            else if (err != null) TextButton(onRetry) { Text(if (status.qr) "Другая картинка…" else "Другой файл…") }
        },
        dismissButton = {
            // FlowRow: длинные подписи (EN/ja) переносятся на вторую строку, а не сжимаются и не обрезаются
            FlowRow(horizontalArrangement = Arrangement.End) {
                if (frame != null) TextButton(onRetry) { Text("Другая картинка…") }
                TextButton(onDismiss) { Text(if (status.reading) "Скрыть" else "Закрыть") }
            }
        }
    )
}

/**
 * 0.5.8: картинка с рамкой выбора QR. Перетаскивание угла меняет размер, внутри рамки - сдвигает её, вне рамки - рисует
 * новую рамку от точки касания. [region] и результат [onChange] - доли картинки (l, t, r, b).
 */
@Composable
private fun QrFrameEditor(
    image: android.graphics.Bitmap, region: FloatArray, enabled: Boolean,
    spots: List<com.vibetoon.domain.qr.QrScan.Spot> = emptyList(), picked: Int = -1, onPick: (Int) -> Unit = {},
    onChange: (FloatArray) -> Unit
) {
    val bmp = remember(image) { image.asImageBitmap() }
    val ratio = (image.width.toFloat() / image.height.coerceAtLeast(1)).coerceIn(0.3f, 3f)
    val cur by androidx.compose.runtime.rememberUpdatedState(region)
    val change by androidx.compose.runtime.rememberUpdatedState(onChange)
    val accent = MaterialTheme.colorScheme.primary
    val spotColor = MaterialTheme.colorScheme.tertiary
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val curSpots by androidx.compose.runtime.rememberUpdatedState(spots)
    val pickNow by androidx.compose.runtime.rememberUpdatedState(onPick)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val grabPx = with(density) { 28.dp.toPx() }
    // высота - не больше 38% экрана (альбомная ориентация телефона), но 140..340 dp
    val maxH = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.38f).coerceIn(140f, 340f).dp
    androidx.compose.foundation.layout.Box(
        Modifier.fillMaxWidth().heightIn(max = maxH).aspectRatio(ratio, matchHeightConstraintsFirst = true)
    ) {
        androidx.compose.foundation.Image(bmp, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
            filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium)
        androidx.compose.foundation.Canvas(
            Modifier.fillMaxSize()
                // 0.8.5: касание найденного кода (окно обрезки нескольких кодов) - рамка встаёт вокруг него
                .pointerInput(enabled, spots.size) {
                    if (!enabled || spots.isEmpty()) return@pointerInput
                    detectTapGestures { p ->
                        val i = com.vibetoon.domain.qr.QrScan.hit(curSpots, p.x / size.width.coerceAtLeast(1), p.y / size.height.coerceAtLeast(1))
                        if (i >= 0) pickNow(i)
                    }
                }
                .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                // 0 - сдвиг рамки, 1..4 - угол (l,t / r,t / r,b / l,b), 5 - новая рамка от точки касания
                var mode = 0
                var anchor = Offset.Zero
                var startRegion = cur
                var pos = Offset.Zero
                detectDragGestures(
                    onDragStart = { p ->
                        val w = size.width.toFloat(); val h = size.height.toFloat()
                        val r = cur
                        val corners = listOf(Offset(r[0] * w, r[1] * h), Offset(r[2] * w, r[1] * h), Offset(r[2] * w, r[3] * h), Offset(r[0] * w, r[3] * h))
                        val near = corners.indices.minByOrNull { (corners[it] - p).getDistance() }!!
                        mode = when {
                            (corners[near] - p).getDistance() <= grabPx -> near + 1
                            p.x in r[0] * w..r[2] * w && p.y in r[1] * h..r[3] * h -> 0
                            else -> 5
                        }
                        anchor = p; pos = p; startRegion = r.copyOf()
                    },
                    onDrag = { ch, d ->
                        ch.consume()
                        pos += d
                        val w = size.width.toFloat().coerceAtLeast(1f); val h = size.height.toFloat().coerceAtLeast(1f)
                        val u = (pos.x / w).coerceIn(0f, 1f); val v = (pos.y / h).coerceIn(0f, 1f)
                        val s = startRegion
                        val next = when (mode) {
                            0 -> {
                                val dx = ((pos.x - anchor.x) / w).coerceIn(-s[0], 1f - s[2])
                                val dy = ((pos.y - anchor.y) / h).coerceIn(-s[1], 1f - s[3])
                                floatArrayOf(s[0] + dx, s[1] + dy, s[2] + dx, s[3] + dy)
                            }
                            1 -> floatArrayOf(u, v, s[2], s[3])
                            2 -> floatArrayOf(s[0], v, u, s[3])
                            3 -> floatArrayOf(s[0], s[1], u, v)
                            4 -> floatArrayOf(u, s[1], s[2], v)
                            else -> floatArrayOf((anchor.x / w).coerceIn(0f, 1f), (anchor.y / h).coerceIn(0f, 1f), u, v)
                        }
                        // концы по порядку (угол можно протащить через противоположный)
                        change(floatArrayOf(minOf(next[0], next[2]), minOf(next[1], next[3]), maxOf(next[0], next[2]), maxOf(next[1], next[3])))
                    }
                )
            }
        ) {
            val w = size.width; val h = size.height
            val l = region[0] * w; val t = region[1] * h; val r = region[2] * w; val b = region[3] * h
            val shade = Color.Black.copy(alpha = 0.45f)
            // 0.8.5: найденные коды - пунктирная обводка с номером (как в списке кнопок «Код N»); выбранный - цветом рамки
            for ((i, spot) in spots.withIndex()) {
                val sl = spot.box[0] * w; val st = spot.box[1] * h; val sr = spot.box[2] * w; val sb = spot.box[3] * h
                val c = if (i == picked) accent else spotColor
                drawRect(Color.White, Offset(sl, st), Size(sr - sl, sb - st), style = Stroke(width = 3.dp.toPx()))
                drawRect(c, Offset(sl, st), Size(sr - sl, sb - st), style = Stroke(width = 1.5.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))))
                val badge = 9.dp.toPx()
                val center = Offset(sl + badge, st + badge)
                drawCircle(c, badge, center)
                val lay = measurer.measure("${i + 1}", androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 11.sp))
                drawText(lay, topLeft = Offset(center.x - lay.size.width / 2f, center.y - lay.size.height / 2f))
            }
            // затемнение вне рамки: то, что не будет прочитано
            drawRect(shade, Offset.Zero, Size(w, t))
            drawRect(shade, Offset(0f, b), Size(w, h - b))
            drawRect(shade, Offset(0f, t), Size(l, b - t))
            drawRect(shade, Offset(r, t), Size(w - r, b - t))
            drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(width = 4.dp.toPx()))
            drawRect(accent, Offset(l, t), Size(r - l, b - t), style = Stroke(width = 2.dp.toPx()))
            val hs = 7.dp.toPx()
            for (c in listOf(Offset(l, t), Offset(r, t), Offset(r, b), Offset(l, b))) {
                drawCircle(Color.White, hs + 1.5.dp.toPx(), c)
                drawCircle(accent, hs, c)
            }
        }
    }
}

@Composable
private fun ChoiceButton(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.fillMaxWidth(), enabled = enabled) {
        Icon(icon, null, modifier = Modifier.padding(end = 8.dp))
        Text(label, fontSize = 13.sp, modifier = Modifier.weight(1f))
    }
}
