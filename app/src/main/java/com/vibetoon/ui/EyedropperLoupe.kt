package com.vibetoon.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibetoon.domain.ui.EyedropperSession

/**
 * 0.5.2: капля пипетки (как в ibisPaint): круг с цветом под остриём в белом ободке и острие снизу, указывающее точку
 * взятия цвета. Рисуется над точкой касания, идёт за пальцем; у верхнего края - под точкой (острие вверх).
 * Только интерфейс: в сцену и кадр не попадает, касаний не забирает.
 */
@Composable
fun EyedropperLoupeLayer(vm: MainViewModel, source: EyedropperSession.Source) {
    val loupe by vm.loupe.collectAsStateWithLifecycle()
    val l = loupe ?: return
    if (l.source != source) return
    EyedropperDroplet(l.x, l.y, l.color)
}

/** Капля с острием в точке ([tipX], [tipY]) (пиксели слоя); [color] - ARGB или null (под остриём нет цвета). */
@Composable
fun EyedropperDroplet(tipX: Float, tipY: Float, color: Int?) {
    Canvas(Modifier.fillMaxSize()) { drawDroplet(Offset(tipX, tipY), color) }
}

private fun DrawScope.drawDroplet(tip: Offset, color: Int?) {
    val r = EyedropperSession.RADIUS_DP.dp.toPx()
    val ring = 5.dp.toPx()
    val outer = r + ring
    val lift = EyedropperSession.LIFT_DP.dp.toPx()
    // у верхнего края капля переворачивается под точку, чтобы круг не уходил за экран
    val below = tip.y - lift - outer < 0f
    val dir = if (below) 1f else -1f
    val center = Offset(tip.x, tip.y + dir * lift)
    val tri = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(center.x - outer * 0.62f, center.y - dir * outer * 0.78f)
        lineTo(center.x + outer * 0.62f, center.y - dir * outer * 0.78f)
        close()
    }
    val shadow = Color.Black.copy(alpha = 0.22f)
    translate(0f, 1.5.dp.toPx()) {
        drawCircle(shadow, outer + 1.dp.toPx(), center)
        drawPath(tri, shadow)
    }
    val shell = Color(0xFFF4F4F4)
    drawCircle(shell, outer, center)
    drawPath(tri, shell)
    drawCircle(Color.Black.copy(alpha = 0.18f), outer, center, style = Stroke(1.dp.toPx()))
    if (color != null) {
        drawCircle(Color(color or (0xFF shl 24)), r, center)
    } else {
        // нет цвета (мимо холста или прозрачный пиксель): пустой круг с косой чертой
        drawCircle(Color(0xFFDDDDDD), r, center)
        val d = r * 0.6f
        drawLine(Color(0xFF999999), Offset(center.x - d, center.y + d), Offset(center.x + d, center.y - d), 2.dp.toPx())
    }
    drawCircle(Color.Black.copy(alpha = 0.25f), r, center, style = Stroke(1.dp.toPx()))
    // точка взятия цвета - маленькое перекрестие у острия
    drawCircle(Color.White, 2.5.dp.toPx(), tip)
    drawCircle(Color.Black.copy(alpha = 0.7f), 2.5.dp.toPx(), tip, style = Stroke(1.dp.toPx()))
}
