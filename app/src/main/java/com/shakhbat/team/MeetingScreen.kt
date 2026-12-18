package com.shakhbat.team

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mersam.android.ui.Card
import com.mersam.android.ui.LocalPal

/** لون ورمز لكل وكيل حتى تتميز أصواتهم بالدردشة. */
private val LOOK = mapOf(
    "supervisor" to (0xFF6B7280 to "🧭"), "planner" to (0xFF2563EB to "📋"), "art_director" to (0xFFDB2777 to "🎨"),
    "drawing" to (0xFFEA580C to "✏️"), "character_bible" to (0xFF7C3AED to "📒"), "animator" to (0xFF059669 to "🎞️"),
    "storyboard" to (0xFF0891B2 to "🎬"), "background" to (0xFF65A30D to "🏞️"), "dialogue" to (0xFFCA8A04 to "💬"),
    "critic" to (0xFFDC2626 to "🧐"), "researcher" to (0xFF4F46E5 to "📚"), "production" to (0xFF0F766E to "🎛️"),
    "code_engineer" to (0xFF475569 to "🛠️"), "qa" to (0xFF16A34A to "✅"),
    "comedy_director" to (0xFFF59E0B to "🤡"), "scene_breakdown" to (0xFF0EA5E9 to "🗂️"), "camera_director" to (0xFF9333EA to "🎥"),
    "hands" to (0xFFE11D48 to "✋"), "physics" to (0xFF14B8A6 to "🏀"), "geometry" to (0xFF3B82F6 to "📐"), "turnaround" to (0xFF8B5CF6 to "🔄"),
    "world_keeper" to (0xFF84CC16 to "🗺️"), "continuity" to (0xFFF97316 to "🧩"),
)

/**
 * غرفة اجتماعات الوكلاء: دردشة الفريق على طلبك وهي تصير (المشرف يوزع، المخرج يقترح، الرسام ينفذ، الناقد يراجع
 * والرسام يرد عليه). الكلام جاي من الوكلاء نفسهم على السيرفر، مو نص جاهز.
 */
@Composable
fun MeetingScreen() {
    val ctx = LocalContext.current
    val p = LocalPal.current
    LaunchedEffect(Unit) { TeamPrefs.loadMeeting(ctx) }
    val lines by TeamPrefs.meeting.collectAsState()
    val live by TeamPrefs.meetingLive.collectAsState()
    val topic by TeamPrefs.meetingTopic.collectAsState()
    val list = rememberLazyListState()
    LaunchedEffect(lines.size) { if (lines.isNotEmpty()) list.animateScrollToItem(lines.size) }
    LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Card {
                Column {
                    Text("غرفة اجتماعات الوكلاء", color = p.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        when {
                            live -> "🔴 الاجتماع شغال هسه على: «${topic.take(80)}»"
                            lines.isNotEmpty() -> "آخر اجتماع: «${topic.take(80)}»"
                            else -> "ماكو اجتماع بعد. اطلب من شخبط رسمة أو شخصية أو مشهد، وتابع الفريق هنا يتناقش عليها."
                        }, color = p.text2, fontSize = 12.sp)
                }
            }
        }
        itemsIndexed(lines, key = { i, _ -> i }) { _, l ->
            val (col, emo) = LOOK[l.agent] ?: (0xFF6B7280 to "🤖")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(Color(col).copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                    Text(emo, fontSize = 16.sp)
                }
                Column(Modifier.padding(start = 8.dp).widthIn(max = 520.dp)) {
                    Text(l.nameAr, color = Color(col), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Box(Modifier.clip(RoundedCornerShape(14.dp)).background(p.surface2).padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(l.text, color = p.text, fontSize = 14.sp)
                    }
                }
            }
        }
        if (live) item { Text("… الفريق يكمل النقاش", color = p.text2, fontSize = 12.sp, modifier = Modifier.padding(8.dp)) }
    }
}
