package com.vibetoon.ui.timeline

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibetoon.domain.project.OnionSettings
import com.vibetoon.domain.project.OnionSkin
import com.vibetoon.domain.project.OnionTween
import com.vibetoon.ui.MainViewModel
import com.vibetoon.ui.i18n.Text
import com.vibetoon.ui.motion.AlertDialog

/**
 * Спринт 37: настройки кальки (долгое нажатие на кнопку «Калька» в таймлайне). Рисунки ДО и ПОСЛЕ текущего - свои
 * глубина (0-4), непрозрачность и цвет тонировки; общие флажки «Затухание», «Тонировать цветом» и «Out of Pegs».
 * Спринт 51: шаг (каждый N-й рисунок), калька во время Play и по соседним слоям-рисункам.
 * 0.3.5: калька твиннинга - анимированный по ключам слой или группа на соседних кадрах (через N кадров или на соседних
 * ключах) с теми же глубиной, цветами и прозрачностью; переключатель траектории движения с точками ключей.
 * 0.5.3: «Призраки: Цветные / Без цвета (полупрозрачные)» первым пунктом вместо переключателя «Тонировать цветом».
 */
@Composable
fun OnionSkinDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val s by vm.onionSettings.collectAsStateWithLifecycle()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Калька (Onion Skin)") },
        text = {
            Column(Modifier.widthIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // 0.5.3: режим цвета призраков - первым пунктом (раньше переключатель «Тонировать цветом» терялся внизу)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Призраки:", fontSize = 12.sp)
                    FilterChip(selected = s.tint, onClick = { vm.setOnionSettings(s.copy(tint = true)) }, label = { Text("Цветные") })
                    FilterChip(selected = !s.tint, onClick = { vm.setOnionSettings(s.copy(tint = false)) }, label = { Text("Без цвета (полупрозрачные)") })
                }
                if (!s.tint) Text("Без цвета: соседние рисунки видны в своих настоящих цветах, только полупрозрачно - насколько, задаёт «Прозрачность» каждой стороны. Так же на паузе, при рисовании, при Play (и облегчённо) и на зацикленных рисунках-слоях.",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                OnionSide("Рисунки до (предыдущие)", s.before, s.beforeAlpha, s.beforeColor, s.tint,
                    onDepth = { vm.setOnionSettings(s.copy(before = it)) },
                    onAlpha = { vm.setOnionSettings(s.copy(beforeAlpha = it)) },
                    onColor = { vm.setOnionSettings(s.copy(beforeColor = it)) })
                OnionSide("Рисунки после (следующие)", s.after, s.afterAlpha, s.afterColor, s.tint,
                    onDepth = { vm.setOnionSettings(s.copy(after = it)) },
                    onAlpha = { vm.setOnionSettings(s.copy(afterAlpha = it)) },
                    onColor = { vm.setOnionSettings(s.copy(afterColor = it)) })
                // спринт 51: шаг, калька при Play и по отдельным слоям-рисункам
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Шаг:", fontSize = 12.sp)
                    for (st in 1..OnionSkin.MAX_STEP) FilterChip(selected = s.step == st, onClick = { vm.setOnionSettings(s.copy(step = st)) }, label = { Text(if (st == 1) "каждый" else "через ${st - 1}") })
                }
                OnionSwitch("Калька во время воспроизведения", s.playback) { vm.setOnionSettings(s.copy(playback = it)) }
                // 0.5.2: облегчённая калька при Play (на паузе - снова все рисунки по настройкам)
                OnionSwitch("Облегчённо при Play: по 1 рисунку до и после", s.playLight, enabled = s.playback) { vm.setOnionSettings(s.copy(playLight = it)) }
                OnionSwitch("Соседние слои-рисунки (Рисунок 1, Рисунок 2…) тоже", s.layers) { vm.setOnionSettings(s.copy(layers = it)) }
                OnionSwitch("Затухание: дальние рисунки бледнее", s.falloff) { vm.setOnionSettings(s.copy(falloff = it)) }
                OnionSwitch("Out of Pegs: призраки на своих местах", s.outOfPegs) { vm.setOnionSettings(s.copy(outOfPegs = it)) }
                // 0.3.5: калька твиннинга (анимация по ключам)
                Text("Твиннинг (анимация по ключам)", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                OnionSwitch("Калька для анимации по ключам", s.tween) { vm.setOnionSettings(s.copy(tween = it)) }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Призраки:", fontSize = 12.sp)
                    FilterChip(selected = !s.tweenByKeys, enabled = s.tween, onClick = { vm.setOnionSettings(s.copy(tweenByKeys = false)) }, label = { Text("Через N кадров") })
                    FilterChip(selected = s.tweenByKeys, enabled = s.tween, onClick = { vm.setOnionSettings(s.copy(tweenByKeys = true)) }, label = { Text("На соседних ключах") })
                }
                if (!s.tweenByKeys) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Кадров между призраками:", fontSize = 12.sp)
                    for (g in OnionTween.GAP_CHOICES) FilterChip(selected = s.tweenGap == g, enabled = s.tween, onClick = { vm.setOnionSettings(s.copy(tweenGap = g)) }, label = { Text("$g") })
                }
                val app = com.vibetoon.ui.theme.LocalAppSettings.current
                if (app != null) OnionSwitch("Траектория движения и точки ключей", app.showMotionPath) { app.showMotionPath = it; app.saveSprint68() }
                Text("Твиннинг: выберите слой или группу с ключами - призраки покажут, где объект будет через N кадров и где был N кадров назад (или на соседних ключах), с кривыми Безье, перелётом и физикой. Призрак - лёгкая копия без эффектов и деформаций: при Play и скраббинге FPS не падает. Касание призрака выбирает сам слой.",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                Text("Out of Pegs: соседние рисунки стоят там, где слой был на их кадрах (с ключами трансформации), и не едут вместе с текущим рисунком, пока его двигают или трансформируют. Выкл. - призраки повторяют текущее положение слоя.",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                Text("Работает на слое с кадрами (кнопка «+ Кадр»), на рисунках-слоях лесенкой (призраки - соседние слои той же группы со своими плашками) и на анимации по ключам. Настройки сохраняются в настройках приложения и в резервной копии настроек.",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
            }
        },
        dismissButton = { TextButton({ vm.resetOnionSettings() }) { Text("Сбросить") } },
        confirmButton = { TextButton(onDismiss) { Text("Готово") } }
    )
}

@Composable
private fun OnionSide(title: String, depth: Int, alpha: Float, color: Int, tint: Boolean, onDepth: (Int) -> Unit, onAlpha: (Float) -> Unit, onColor: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Глубина:", fontSize = 12.sp)
            for (d in 0..OnionSkin.MAX_DEPTH) FilterChip(selected = depth == d, onClick = { onDepth(d) }, label = { Text("$d") })
        }
        Text("Прозрачность: ${Math.round(alpha * 100)}%", fontSize = 12.sp)
        Slider(value = alpha, onValueChange = onAlpha, valueRange = OnionSkin.MIN_ALPHA..OnionSkin.MAX_ALPHA, enabled = depth > 0)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Цвет:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (tint) 1f else 0.4f))
            for (c in OnionSkin.PALETTE) {
                val picked = (c and 0xFFFFFF) == (color and 0xFFFFFF)
                Box(Modifier.size(26.dp).clip(CircleShape).background(Color(c).copy(alpha = if (tint) 1f else 0.4f))
                    .border(if (picked) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else BorderStroke(1.dp, MaterialTheme.colorScheme.outline), CircleShape)
                    .clickable(enabled = tint) { onColor(c) })   // 0.5.3: без цвета оттенок не применяется - выбор цвета выключен
            }
        }
    }
}

@Composable
private fun OnionSwitch(label: String, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Switch(checked = on, onCheckedChange = onChange, enabled = enabled)
        Text(label, fontSize = 12.sp, modifier = Modifier.weight(1f))
    }
}
