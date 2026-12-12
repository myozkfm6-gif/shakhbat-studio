package com.vibetoon.ui.shell

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibetoon.domain.paint.BrushQr
import com.vibetoon.ui.MainViewModel
import com.vibetoon.ui.i18n.L
import com.vibetoon.ui.i18n.Text

/**
 * 0.4.0: QR-код кисти (как в ibisPaint). Показ на экране - второй телефон сканирует его прямо с экрана; «Поделиться»
 * и «Сохранить PNG» отдают картинку. Если текстура не поместилась, подсказка объясняет: получатель увидит кисть без
 * неё, полную кисть переносит пакет .vtbrush.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrushQrDialog(vm: MainViewModel, title: String, enc: BrushQr.Encoded?, onDismiss: () -> Unit) {
    var bmp by remember(enc) { mutableStateOf<android.graphics.Bitmap?>(null) }
    androidx.compose.runtime.LaunchedEffect(enc) { if (enc != null) bmp = vm.brushQrBitmap(enc, 1080) }
    DisposableEffect(enc) { onDispose { bmp = null } }
    val pngOut = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri != null && enc != null) vm.saveBrushQrTo(uri, enc)
    }
    val qrDesc = L("QR-код кисти")
    com.vibetoon.ui.motion.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("QR-код кисти") },
        text = {
            BoxWithConstraints {
                // квадрат QR - не выше половины экрана и не шире окна (ландшафт телефона)
                val side = minOf(maxWidth, 360.dp)
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(title, fontSize = 14.sp, maxLines = 1)
                    if (enc == null) {
                        Text("Кисть не помещается в QR-код: перенесите её пакетом .vtbrush", fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                    } else {
                        Box(
                            Modifier.widthIn(max = side).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(8.dp)).background(Color.White).align(Alignment.CenterHorizontally),
                            contentAlignment = Alignment.Center
                        ) {
                            val b = bmp
                            if (b == null) CircularProgressIndicator()
                            else Image(b.asImageBitmap(), contentDescription = qrDesc, contentScale = ContentScale.Fit,
                                filterQuality = FilterQuality.None, modifier = Modifier.fillMaxWidth().aspectRatio(1f))
                        }
                        Text("Отсканируйте в VibeToon на другом устройстве: «Конструктор кистей…» → «Импорт…» → «Из QR-кода (Картинка)»", fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        // 0.4.8: крупные текстуры уменьшаются и всё равно едут внутри QR - узор и форма штампа сохраняются
                        if (enc.reducedSide > 0) Text(
                            "Текстуры уменьшены до ${enc.reducedSide} px, чтобы поместиться в QR-код: форма штампа и узор сохранятся, но станут мягче. Полное качество - пакет .vtbrush",
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val missing = enc.referencedOnly
                        if (missing.isNotEmpty()) Text(
                            "Текстура не поместилась в QR-код (${missing.joinToString { "${it.w}×${it.h}" }}): получатель увидит кисть без неё. Чтобы передать кисть с текстурой, отправьте пакет .vtbrush",
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.tertiary
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton({ vm.shareBrushQr(enc, title) }) { Text("Поделиться…", fontSize = 12.sp) }
                            OutlinedButton({ pngOut.launch("$title-qr.png") }) { Text("Сохранить PNG…", fontSize = 12.sp) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Закрыть") } }
    )
}

/** 0.4.0: откуда взять QR кисти - снимок системной камерой или картинка (скриншот, фото, присланный PNG). */
@Composable
fun BrushQrImportDialog(onCamera: () -> Unit, onImage: () -> Unit, onDismiss: () -> Unit) {
    com.vibetoon.ui.motion.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Кисть из QR-кода") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Снимите QR-код камерой крупно и ровно или выберите картинку с ним (скриншот, присланный PNG)", fontSize = 13.sp)
                OutlinedButton(onCamera, Modifier.fillMaxWidth()) { Text("Снять камерой", fontSize = 13.sp) }
                OutlinedButton(onImage, Modifier.fillMaxWidth()) { Text("Выбрать картинку", fontSize = 13.sp) }
                Text("Кисть добавляется к своим, существующие не меняются", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp))
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Отмена") } }
    )
}
