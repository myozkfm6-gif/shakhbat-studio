package com.shakhbat.paint

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mersam.android.ui.lucide
import kotlinx.coroutines.delay

/**
 * شريط صغير فوق المحرر (ما يغطي اللوحة): شخبط شنو ديرسم هسه، مع تحكم حقيقي:
 * إيقاف مؤقت / استكمال / تراجع ضربة / إلغاء، وسرعة (بطيء/متوسط/سريع)، ونتيجة المراجعة بالنهاية.
 */
@Composable
fun PaintProgressChip() {
    val p by LivePainter.progress.collectAsState()
    var expanded by remember { mutableStateOf(false) }
    if (p?.finished == true && p?.review == null && p?.error == null) LaunchedEffect(p) { delay(5000); LivePainter.dismiss() }
    Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(p != null, enter = fadeIn() + slideInVertically { -it / 2 }, exit = fadeOut() + slideOutVertically { -it / 2 }) {
            val x = p ?: return@AnimatedVisibility
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(Modifier.widthIn(max = 380.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xF0202226)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(lucide("brush"), null, Modifier.size(16.dp), tint = Color(0xFFE7A65A))
                        Text("شخبط: ${x.stage}" + if (x.paused) " (موقف)" else "", color = Color(0xFFF1ECE4), fontSize = 13.sp, maxLines = 1,
                            modifier = Modifier.weight(1f).clickable { expanded = !expanded })
                        if (!x.finished) {
                            Ctl(if (x.paused) "play" else "pause", if (x.paused) "استكمال" else "إيقاف مؤقت") { if (x.paused) LivePainter.resume() else LivePainter.pause() }
                            Ctl("undo-2", "تراجع ضربة") { LivePainter.undo() }
                            Ctl("x", "إلغاء") { LivePainter.cancel() }
                        } else Ctl("x", "إغلاق") { LivePainter.dismiss() }
                    }
                    if (x.total > 0 && !x.finished) LinearProgressIndicator(
                        progress = { x.done / x.total.toFloat() },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(3.dp).clip(RoundedCornerShape(2.dp)),
                        color = Color(0xFFE7A65A), trackColor = Color(0x33FFFFFF)
                    )
                    if (x.error != null) Text(x.error, color = Color(0xFFFF8A80), fontSize = 12.sp)
                    x.review?.let { Text(it, color = Color(0xFFCFC6BA), fontSize = 12.sp) }
                    if (x.finished && x.error == null && x.review == null) Text("خلصت ${x.done} خطوة. تكدر تعدل بأدوات المحرك.", color = Color(0xFFB9B2A8), fontSize = 12.sp)
                    if (expanded && !x.finished) {
                        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("السرعة:", color = Color(0xFFB9B2A8), fontSize = 12.sp)
                            for ((v, label) in listOf(0.5f to "بطيء", 1f to "متوسط", 2f to "سريع")) {
                                val on = LivePainter.speed == v
                                Text(label, color = if (on) Color(0xFF1A1A1A) else Color(0xFFF1ECE4), fontSize = 12.sp,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (on) Color(0xFFE7A65A) else Color(0x22FFFFFF))
                                        .clickable { LivePainter.speed = v; expanded = false }.padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                            Text("تراجع المرحلة", color = Color(0xFFF1ECE4), fontSize = 12.sp,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0x22FFFFFF)).clickable { LivePainter.undoGroup() }.padding(horizontal = 8.dp, vertical = 3.dp))
                        }
                        x.log.takeLast(3).forEach { Text(it, color = Color(0xFF8F887F), fontSize = 11.sp, maxLines = 1) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Ctl(icon: String, label: String, onClick: () -> Unit) {
    Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(Color(0x22FFFFFF)).clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center) { Icon(lucide(icon), label, Modifier.size(16.dp), tint = Color(0xFFF1ECE4)) }
}
