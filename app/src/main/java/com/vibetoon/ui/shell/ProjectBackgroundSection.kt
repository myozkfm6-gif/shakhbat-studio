package com.vibetoon.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibetoon.domain.project.ProjectBackground
import com.vibetoon.ui.MainViewModel
import com.vibetoon.ui.i18n.L
import com.vibetoon.ui.i18n.Text

/**
 * 0.3.9: «Фон проекта» в окне «Настройки → О проекте»: прозрачный, варианты цвета, свой цвет и слой «Фон».
 * Каждое нажатие - шаг Undo; холст и экспорт берут фон сразу.
 */
@Composable
fun ProjectBackgroundSection(vm: MainViewModel) {
    val bg by vm.projectBg.collectAsStateWithLifecycle()
    var picker by remember { mutableStateOf(false) }
    val sub = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 10.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text("Фон проекта", fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text(L(ProjectBackground.label(bg)), fontSize = 14.sp, color = sub)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.horizontalScroll(rememberScrollState())) {
            for ((name, argb) in ProjectBackground.OPTIONS) {
                val selected = ProjectBackground.normalize(bg) == ProjectBackground.normalize(argb)
                val desc = L(name)
                Box(
                    Modifier.size(34.dp).clip(CircleShape)
                        .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                        .semantics { contentDescription = desc }
                        .clickable { vm.setProjectBackground(argb) },
                    contentAlignment = Alignment.Center
                ) {
                    if (ProjectBackground.isTransparent(argb)) TransparentSwatch() else Box(Modifier.size(28.dp).clip(CircleShape).background(Color(argb.toInt())))
                }
            }
        }
        OutlinedButton(onClick = { picker = true }, modifier = Modifier.fillMaxWidth()) { Text("Свой цвет фона…", fontSize = 13.sp) }
        OutlinedButton(onClick = { vm.addBackgroundLayer() }, modifier = Modifier.fillMaxWidth()) { Text("Добавить слой «Фон» (можно рисовать текстуру)", fontSize = 13.sp) }
        Text("Фон меняется сразу на холсте и в экспорте и сохраняется в проекте (.tsproj). Прозрачный фон: PNG, GIF и MOV сохраняют прозрачность, MP4 и JPEG заливают его выбранным цветом. Изменение можно отменить через Undo.",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
    }
    if (picker) com.vibetoon.ui.inspector.ColorPickerDialog(
        initial = if (ProjectBackground.isTransparent(bg)) 0xFFFFFFFFL else bg,
        onColor = { vm.setProjectBackground(it, live = true) },
        onEyedropper = { picker = false },
        onDismiss = { picker = false }
    )
}

/** Шахматка - знак прозрачного фона. */
@Composable
private fun TransparentSwatch() {
    androidx.compose.foundation.Canvas(Modifier.size(28.dp).clip(CircleShape)) {
        val n = 4
        val cell = size.width / n
        for (y in 0 until n) for (x in 0 until n) drawRect(
            if ((x + y) % 2 == 0) Color(0xFFFFFFFF) else Color(0xFFBDBDBD),
            topLeft = androidx.compose.ui.geometry.Offset(x * cell, y * cell),
            size = androidx.compose.ui.geometry.Size(cell, cell)
        )
    }
}
