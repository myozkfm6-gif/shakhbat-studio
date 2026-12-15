package com.shakhbat.paint

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mersam.android.ui.lucide
import com.shakhbat.app.ArtistSession

/**
 * محادثة شخبط داخل اللوحة: زر صغير بالزاوية يفتح آخر كلام شخبط وحقل كتابة، حتى تطلب تعديل وانت تشوف الرسمة.
 * يظهر بس على مشروع يرسم بيه شخبط، وما يغطي اللوحة إلا إذا فتحته.
 */
@Composable
fun AgentDock(projectId: String) {
    val session = remember(projectId, LivePainter.runs) { ArtistSession.forProject(projectId) } ?: return
    val chat by session.chat.collectAsState()
    val thinking by session.thinking.collectAsState()
    val live by session.live.collectAsState()
    var open by rememberSaveable(projectId) { mutableStateOf(false) }
    var input by rememberSaveable(projectId) { mutableStateOf("") }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(Modifier.fillMaxSize().navigationBarsPadding().imePadding().padding(start = 10.dp, end = 10.dp, bottom = 150.dp), contentAlignment = Alignment.BottomStart) {
            Column(horizontalAlignment = Alignment.Start) {
                AnimatedVisibility(open) {
                    Column(Modifier.widthIn(max = 340.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xF0202226)).padding(10.dp)) {
                        chat.takeLast(3).forEach { m ->
                            Text((if (m.fromUser) "انت: " else "شخبط: ") + m.text, color = if (m.fromUser) Color(0xFFB9B2A8) else Color(0xFFF1ECE4),
                                fontSize = 12.sp, maxLines = 4, modifier = Modifier.padding(bottom = 4.dp))
                        }
                        if (thinking) Text(live.lineSequence().lastOrNull { it.isNotBlank() }?.take(60) ?: "شخبط يفكر…", color = Color(0xFFE7A65A), fontSize = 12.sp, maxLines = 1)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            BasicTextField(input, { input = it }, Modifier.weight(1f).heightIn(min = 36.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x22FFFFFF)).padding(8.dp),
                                textStyle = TextStyle(color = Color(0xFFF1ECE4), fontSize = 13.sp), cursorBrush = SolidColor(Color(0xFFE7A65A)),
                                decorationBox = { inner -> if (input.isEmpty()) Text("كلي شنو أغيّر…", color = Color(0xFF8F887F), fontSize = 13.sp); inner() })
                            Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFFE7A65A)).semantics { contentDescription = "إرسال لشخبط" }
                                .clickable { if (input.isNotBlank()) { session.send(input); input = "" } }, contentAlignment = Alignment.Center) {
                                Icon(lucide("send"), null, Modifier.size(18.dp), tint = Color(0xFF1A1A1A))
                            }
                        }
                    }
                }
                Box(Modifier.padding(top = 6.dp).size(44.dp).clip(RoundedCornerShape(14.dp)).background(if (open) Color(0xFFE7A65A) else Color(0xE0202226))
                    .semantics { contentDescription = "محادثة شخبط" }.clickable { open = !open }, contentAlignment = Alignment.Center) {
                    Icon(lucide(if (open) "x" else "message-circle"), null, Modifier.size(20.dp), tint = if (open) Color(0xFF1A1A1A) else Color(0xFFF1ECE4))
                }
            }
        }
    }
}
