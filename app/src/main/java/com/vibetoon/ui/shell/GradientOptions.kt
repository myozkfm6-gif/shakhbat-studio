package com.vibetoon.ui.shell

import androidx.compose.material3.FilterChip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibetoon.ui.MainViewModel
import com.vibetoon.ui.i18n.Text

/**
 * 0.4.5: настройки градиента - на панели кисти и в рисовании поверх чистого холста. «Линейный» / «Радиальный» (центр -
 * первое касание, радиус - протяжка), «Стирающий» (стирает альфу слоя от 100 % у начала до 0 % у края - мягкий переход)
 * и «По альфе рисунка» (только цветной). Любой градиент не выходит за выделение (лассо, палочка, прямоугольник).
 * Чипы выводятся в строку вызывающего (Row/FlowRow).
 */
@Composable
internal fun GradientOptions(vm: MainViewModel) {
    val radial by vm.gradientRadial.collectAsStateWithLifecycle()
    val erase by vm.gradientErase.collectAsStateWithLifecycle()
    val alpha by vm.gradientAlpha.collectAsStateWithLifecycle()
    FilterChip(selected = !radial, onClick = { vm.setGradientRadial(false) },
        label = { Text("Линейный", fontSize = 12.sp, maxLines = 1, softWrap = false) })
    FilterChip(selected = radial, onClick = { vm.setGradientRadial(true) },
        label = { Text("Радиальный", fontSize = 12.sp, maxLines = 1, softWrap = false) })
    FilterChip(selected = erase, onClick = { vm.setGradientErase(!erase) },
        label = { Text("Стирающий", fontSize = 12.sp, maxLines = 1, softWrap = false) })
    if (!erase) FilterChip(selected = alpha, onClick = vm::toggleGradientAlpha,
        label = { Text("По альфе рисунка", fontSize = 12.sp, maxLines = 1, softWrap = false) })
}
