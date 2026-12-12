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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.CompositionLocalProvider
import kotlinx.coroutines.delay

/** شريط صغير فوق المحرر: أدومي شنو ديرسم هسه، وزر إيقاف. لا يغطي اللوحة. */
@Composable
fun PaintProgressChip() {
    val p by LivePainter.progress.collectAsState()
    if (p?.finished == true) LaunchedEffect(p) { delay(4000); LivePainter.dismiss() }
    Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(p != null, enter = fadeIn() + slideInVertically { -it / 2 }, exit = fadeOut() + slideOutVertically { -it / 2 }) {
            val x = p ?: return@AnimatedVisibility
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(
                    Modifier.widthIn(max = 360.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xEE1F2430)).padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("✏️ أدومي: ${x.stage}", color = Color(0xFFF4EDE2), fontSize = 14.sp)
                        val label = if (x.finished) "إغلاق" else "إيقاف"
                        Text(label, color = Color(0xFFFFB27A), fontSize = 14.sp,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { if (x.finished) LivePainter.dismiss() else LivePainter.requestStop() }.padding(horizontal = 10.dp, vertical = 4.dp))
                    }
                    if (x.error != null) Text(x.error, color = Color(0xFFFF8A80), fontSize = 12.sp)
                    else if (x.finished) Text("خلصت ${x.done} خطوة. تكدر تتراجع أو تعدل بأدوات المحرك.", color = Color(0xFFB9B2A8), fontSize = 12.sp)
                    if (x.total > 0 && !x.finished) LinearProgressIndicator(
                        progress = { x.done / x.total.toFloat() },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(4.dp).clip(RoundedCornerShape(2.dp)),
                        color = Color(0xFFFF9A52), trackColor = Color(0x33FFFFFF)
                    )
                }
            }
        }
    }
}
