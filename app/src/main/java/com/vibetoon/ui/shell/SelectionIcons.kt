package com.vibetoon.ui.shell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.vibetoon.ui.SelMode
import com.vibetoon.ui.i18n.L

/**
 * 0.6.4: режимы выделения - компактные значки вместо текстовых кнопок: пунктирный прямоугольник, пунктирный овал,
 * пунктирная замкнутая петля (лассо) и волшебная палочка с искрами. Название режима - в описании для TalkBack.
 */
val SEL_MODE_TITLES = listOf(SelMode.RECT to "Прямоугольник", SelMode.OVAL to "Овал", SelMode.LASSO to "Лассо", SelMode.WAND to "Палочка")

/** Один значок режима выделения [m]: выбранный - с заливкой и рамкой акцентного цвета. */
@Composable
fun SelModeIcon(m: SelMode, title: String, selected: Boolean, onClick: () -> Unit) {
    val desc = L(title)
    val scheme = MaterialTheme.colorScheme
    val ink = if (selected) scheme.onPrimaryContainer else scheme.onSurface
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(8.dp))
            .background(if (selected) scheme.primaryContainer else Color.Transparent)
            .border(1.dp, if (selected) scheme.primary else scheme.outline.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
            .semantics { contentDescription = desc; role = Role.RadioButton; this.selected = selected }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(22.dp)) { drawSelMode(m, ink) }
    }
}

/** Значок режима: пунктирные контуры (прямоугольник, овал, петля) или палочка с искрами. */
fun DrawScope.drawSelMode(m: SelMode, ink: Color) {
    val w = size.width; val h = size.height
    val sw = w * 0.085f
    val dash = Stroke(sw, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * 0.16f, w * 0.12f)))
    when (m) {
        SelMode.RECT -> drawRect(ink, Offset(w * 0.1f, h * 0.18f), Size(w * 0.8f, h * 0.64f), style = dash)
        SelMode.OVAL -> drawOval(ink, Offset(w * 0.06f, h * 0.2f), Size(w * 0.88f, h * 0.6f), style = dash)
        SelMode.LASSO -> {
            // неровная замкнутая петля «от руки»
            val p = Path().apply {
                moveTo(w * 0.22f, h * 0.30f)
                cubicTo(w * 0.40f, h * 0.02f, w * 0.88f, h * 0.10f, w * 0.88f, h * 0.40f)
                cubicTo(w * 0.88f, h * 0.66f, w * 0.62f, h * 0.62f, w * 0.52f, h * 0.80f)
                cubicTo(w * 0.40f, h * 0.98f, w * 0.06f, h * 0.84f, w * 0.10f, h * 0.58f)
                cubicTo(w * 0.12f, h * 0.44f, w * 0.16f, h * 0.36f, w * 0.22f, h * 0.30f)
                close()
            }
            drawPath(p, ink, style = dash)
        }
        SelMode.WAND -> {
            // палочка: стержень с белым кончиком и три искры у кончика
            drawLine(ink, Offset(w * 0.12f, h * 0.88f), Offset(w * 0.62f, h * 0.38f), strokeWidth = w * 0.13f, cap = StrokeCap.Round)
            drawLine(Color(0xFFFFD54F), Offset(w * 0.56f, h * 0.44f), Offset(w * 0.64f, h * 0.36f), strokeWidth = w * 0.13f, cap = StrokeCap.Round)
            sparkle(Offset(w * 0.80f, h * 0.18f), w * 0.16f, ink)
            sparkle(Offset(w * 0.40f, h * 0.14f), w * 0.09f, ink)
            sparkle(Offset(w * 0.86f, h * 0.58f), w * 0.09f, ink)
        }
    }
}

/** Искра: четырёхлучевая звёздочка радиуса [r]. */
private fun DrawScope.sparkle(c: Offset, r: Float, ink: Color) {
    val k = r * 0.28f
    val p = Path().apply {
        moveTo(c.x, c.y - r); lineTo(c.x + k, c.y - k); lineTo(c.x + r, c.y); lineTo(c.x + k, c.y + k)
        lineTo(c.x, c.y + r); lineTo(c.x - k, c.y + k); lineTo(c.x - r, c.y); lineTo(c.x - k, c.y - k); close()
    }
    drawPath(p, ink)
}
