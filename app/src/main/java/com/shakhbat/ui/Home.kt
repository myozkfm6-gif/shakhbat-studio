package com.shakhbat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mersam.android.ui.Card
import com.mersam.android.ui.FileImage
import com.mersam.android.ui.LIcon
import com.mersam.android.ui.LocalPal
import com.mersam.android.ui.Mersam
import com.mersam.android.ui.MersamActivity
import com.mersam.android.ui.Page
import androidx.compose.foundation.border
import androidx.compose.runtime.collectAsState
import com.mersam.android.ui.PrimaryButton
import com.mersam.android.ui.SectionHeader
import com.shakhbat.data.Works
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * الرئيسية: هادئة وبدون رسومات جاهزة. ترحيب قصير (الدمية بالترحيب فقط)، أزرار الأقسام، وآخر الأعمال الحقيقية.
 */
@Composable
fun ShakhbatHome(go: (Page) -> Unit) {
    val ctx = LocalContext.current
    val p = LocalPal.current
    val recent by produceState(emptyList<Works.Work>()) { value = withContext(Dispatchers.IO) { runCatching { Works.get(ctx).sync(); Works.get(ctx).list().take(10) }.getOrDefault(emptyList()) } }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // الزخارف (الدمية) مطفية افتراضياً: الواجهة استوديو هادئ بدون شخصيات زخرفية
                    if (com.shakhbat.ui.decorOn(ctx)) WelcomeMascot(Modifier.size(110.dp))
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(greeting(), color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("فنان ذكاء اصطناعي: احچيلي فكرتك، وأرسمها قدامك باللوحة خط خط، وبعدين عدّلها وياي بالكلام.", color = p.text2, fontSize = 13.sp, lineHeight = 19.sp)
                        Spacer(Modifier.height(10.dp))
                        PrimaryButton("كلّم شخبط", "message-circle") { go(Page.LUZ) }
                    }
                }
            }
        }
        item { StatusBoard(recent.firstOrNull(), go) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Action("mic", "مكالمة صوتية ويا شخبط", "احچي ويرد عليك بصوت، ويرسم بأوامرك", Modifier.fillMaxWidth()) { go(Page.CALL) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Action("user-round-pen", "رسم شخصية", "ملف هوية ثابت وزوايا وتعابير", Modifier.weight(1f)) { go(Page.CHAR_STUDIO) }
                    Action("circle-play", "حَرِّكها", "تحريك، دروس، صور مرجعية", Modifier.weight(1f)) { go(Page.HARRIKHA) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Action("images", "معرض الشخابيط", "كل أعمالك ومجلداتك", Modifier.weight(1f)) { go(Page.GALLERY) }
                    Action("pen-tool", "لوحة فارغة", "المحرر بكل أدواته", Modifier.weight(1f)) { MersamActivity.openEditor(ctx) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Action("bone", "استوديو العظام", "بندق ولوز، حركات، استيراد مشروع", Modifier.weight(1f)) { go(Page.RIG) }
                    Action("timer", "إطار بإطار", "اكتب الأمر وشوف الخطة", Modifier.weight(1f)) { go(Page.RIG) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Action("book-open", "المعرفة الفنية", "مبادئ الكتب بأرقام الصفحات", Modifier.weight(1f)) { go(Page.KNOWLEDGE) }
                    Action("film", "الإنتاج", "فيديو، مشاهد، صوت", Modifier.weight(1f)) { go(Page.PRODUCTION) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Action("clapperboard", "المشاريع الجاهزة", "35 مشهد وحلقة ويا الصوت، تتعدل", Modifier.weight(1f)) { go(Page.SCENES) }
                }
            }
        }
        if (recent.isNotEmpty()) {
            item { SectionHeader("آخر الأعمال") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(recent, key = { it.id }) { w ->
                        Column(Modifier.width(120.dp).clip(RoundedCornerShape(14.dp)).background(p.surface).clickable { go(Page.GALLERY) }) {
                            Box(Modifier.fillMaxWidth().aspectRatio(1f).background(p.surface2), contentAlignment = Alignment.Center) {
                                val f = w.thumb?.let { File(it) }?.takeIf { it.isFile }
                                if (f != null) FileImage(f, Modifier.fillMaxSize()) else LIcon("image", p.text2, 24.dp)
                            }
                            Text(w.name, color = p.text, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(8.dp))
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun Action(icon: String, title: String, sub: String, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPal.current
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(p.surface).clickable(onClick = onClick).padding(14.dp)) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(p.accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { LIcon(icon, p.accent, 20.dp) }
        Spacer(Modifier.height(8.dp))
        Text(title, color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(sub, color = p.text2, fontSize = 11.sp, maxLines = 2)
    }
}

/** تحية حسب وقت الجهاز. */
private fun greeting(): String = when (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "صباح الخير، آني شخبط"
    in 12..17 -> "مساء النور، آني شخبط"
    else -> "مساء الخير، آني شخبط"
}

/**
 * لوحة الحالة: كلها بيانات حقيقية من التطبيق — آخر عمل (يكمل عليه)، المهام الشغالة، حالة المساعد، وحالة السيرفر
 * حسب آخر طلب فعلي (ما نسوي طلب شبكة بس حتى نعرض الحالة).
 */
@Composable
private fun StatusBoard(last: Works.Work?, go: (Page) -> Unit) {
    val ctx = LocalContext.current
    val p = LocalPal.current
    val session = remember { com.shakhbat.app.ArtistSession.get(ctx) }
    val thinking by session.thinking.collectAsState()
    val jobs by com.shakhbat.app.ImageJobs.get(ctx).items.collectAsState()
    val running = jobs.count { it.state == "running" || it.state == "queued" }
    val store = remember { com.mersam.android.ai.ProviderStore.get(ctx) }
    val brain = store.ownBrain()
    val brainOk = brain?.stats?.let { st -> if (st.requests == 0 && st.lastTestOk == null) null else (st.lastTestOk ?: (st.failures < st.requests)) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(20.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusChip("sparkles", if (thinking) "شخبط يشتغل هسه" else if (store.canAgent()) "شخبط جاهز" else "ماكو نموذج مفعّل", if (store.canAgent()) p.ai else p.warn, Modifier.weight(1f)) { go(Page.LUZ) }
            StatusChip("wifi", when { brain == null -> "اربط سيرفرك بلمسة"; brainOk == null -> "السيرفر: ما انفحص بعد"; brainOk -> "السيرفر شغال (${brain.stats.lastLatencyMs / 1000} ث)"; else -> "السيرفر: آخر طلب فشل" },
                when { brain == null || brainOk == null -> p.text2; brainOk -> p.ok; else -> p.warn }, Modifier.weight(1f)) { go(Page.PROVIDERS) }
        }
        if (running > 0) StatusChip("activity", "$running مهمة رسم شغالة", p.accent, Modifier.fillMaxWidth()) { go(Page.GALLERY) }
        if (last != null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.soft).clickable {
            if (last.projectId != null && Works.get(ctx).projectExists(last.projectId)) MersamActivity.openEditor(ctx, last.projectId) else go(Page.GALLERY)
        }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(p.surface2), contentAlignment = Alignment.Center) {
                val f = last.thumb?.let { File(it) }?.takeIf { it.isFile }
                if (f != null) FileImage(f, Modifier.fillMaxSize()) else LIcon("image", p.text2, 20.dp)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("كمّل آخر عمل", color = p.text2, fontSize = 11.sp)
                Text(last.name, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            LIcon("chevron-left", p.text2, 18.dp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { PrimaryButton("مشروع جديد", "plus") { MersamActivity.openEditor(ctx) } }
        }
    }
}

@Composable
private fun StatusChip(icon: String, text: String, tint: androidx.compose.ui.graphics.Color, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(modifier.clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.12f)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        LIcon(icon, tint, 16.dp); Spacer(Modifier.width(6.dp))
        Text(text, color = p.text, fontSize = 12.sp, maxLines = 1)
    }
}
