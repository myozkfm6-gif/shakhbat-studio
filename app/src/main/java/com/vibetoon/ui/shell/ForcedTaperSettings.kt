package com.vibetoon.ui.shell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibetoon.domain.paint.ForcedTaper
import com.vibetoon.ui.i18n.L
import com.vibetoon.ui.i18n.Text
import com.vibetoon.ui.theme.AppSettings

/**
 * 0.4.8: «Принудительное ослабление» ([ForcedTaper]) - быстрые настройки пера (панель «Стабилизатор» чистого холста,
 * «Стилус ▾» на панели кисти) и вкладка «Стилус». Общие настройки AppSettings: правка в одном месте сразу видна в другом.
 * Схема сверху - форма штриха с текущими длинами и толщиной концов.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ForcedTaperSettings(st: AppSettings, compact: Boolean) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val s = st.forcedTaper()
    fun save() = st.saveForcedTaper()
    Column(Modifier.coachTarget("stylus:forcedtaper"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Принудительное ослабление", fontSize = if (compact) 13.sp else 14.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ForcedTaper.Mode.entries.forEach { m ->
                FilterChip(selected = s.mode == m, onClick = { st.forcedTaperMode = m.id; save() },
                    label = { Text(m.ru, fontSize = if (compact) 11.sp else 12.sp, maxLines = 1, softWrap = false) })
            }
        }
        if (s.mode != ForcedTaper.Mode.OFF) {
            TaperPreview(s, Modifier.fillMaxWidth().height(28.dp))
            StudioSlider("Начало", s.startDp.toFloat(), 0f..ForcedTaper.MAX_DP.toFloat(), "${s.startDp} dp", 5f) { st.forcedTaperStart = Math.round(it); save() }
            StudioSlider("Конец", s.endDp.toFloat(), 0f..ForcedTaper.MAX_DP.toFloat(), "${s.endDp} dp", 5f) { st.forcedTaperEnd = Math.round(it); save() }
            StudioSlider("Толщина на концах", s.tip.toFloat(), 0f..100f, "${s.tip} %", 1f) { st.forcedTaperTip = Math.round(it); save() }
            StudioSlider("Непрозрачность на концах", s.fade.toFloat(), 0f..100f, "${s.fade} %", 1f) { st.forcedTaperFade = Math.round(it); save() }
            StudioSlider("Скорость → толщина без нажима", s.speed.toFloat(),
                com.vibetoon.domain.paint.SpeedThickness.MIN.toFloat()..com.vibetoon.domain.paint.SpeedThickness.SLIDER_MAX.toFloat(), "${s.speed}", 10f) {
                st.forcedTaperSpeed = Math.round(it); save()
            }
        }
        Text("Концы штриха сами сужаются, когда рисуете пальцем, мышью или пером без датчика нажима. «Всегда» - и для стилуса (вместе с нажимом). Скорость: меньше 100 - быстрый штрих тоньше. Своё сужение кисти важнее; ластик и пиксельная кисть не меняются",
            fontSize = 11.sp, color = muted)
    }
}

/** Схема штриха: толщина от начала к концу по текущим настройкам (длины в масштабе 1 dp = 1 dp). */
@Composable
private fun TaperPreview(s: ForcedTaper.Settings, modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    val desc = L("Схема штриха")
    Canvas(modifier.clip(RoundedCornerShape(6.dp)).background(bg).semantics { contentDescription = desc }) {
        val w = size.width; val h = size.height
        val half = h * 0.32f
        val pad = h * 0.3f
        val len = (w - 2 * pad).coerceAtLeast(1f)
        val dp = density
        val tip = s.tip / 100f
        fun k(x: Float): Float {
            val fromStart = x / dp; val fromEnd = (len - x) / dp
            val a = if (s.startDp > 0) tip + (1f - tip) * (fromStart / s.startDp).coerceIn(0f, 1f) else 1f
            val b = if (s.endDp > 0) tip + (1f - tip) * (fromEnd / s.endDp).coerceIn(0f, 1f) else 1f
            return minOf(a, b)
        }
        val top = Path(); val n = 48
        for (i in 0..n) { val x = len * i / n; val o = Offset(pad + x, h / 2f - half * k(x)); if (i == 0) top.moveTo(o.x, o.y) else top.lineTo(o.x, o.y) }
        for (i in n downTo 0) { val x = len * i / n; top.lineTo(pad + x, h / 2f + half * k(x)) }
        top.close()
        drawPath(top, ink.copy(alpha = 0.35f + 0.65f * (s.fade / 100f).coerceIn(0f, 1f)))
    }
}
