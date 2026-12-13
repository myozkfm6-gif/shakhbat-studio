package com.shakhbat.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mersam.android.ui.Card
import com.mersam.android.ui.Chip
import com.mersam.android.ui.LIcon
import com.mersam.android.ui.LocalPal
import com.mersam.android.ui.Mersam
import com.mersam.android.ui.Page
import com.mersam.android.ui.SpinButton
import com.shakhbat.app.ArtistSession
import com.shakhbat.paint.LivePainter

/** اقتراحات اختيارية: ما تنرسل إلا إذا المستخدم ضغطها، وتبين بس من يضغط زر الاقتراحات. */
val STUDIO_IDEAS = listOf(
    "ارسم كلب", "ارسم قطة قاعدة سكتش بس", "ارسم بطة حمرة", "ارسم سمكة زرقة خط بس", "ارسم شجرة ملونة ومظللة", "ارسم بيت",
    "ارسم سيارة حمرة", "ارسم وردة", "رسم شخصية ولد شعره أسود قميصه أزرق اسمه سامي", "ارسم سامي حزين", "ارسم ورقة زوايا لسامي",
    "ارسم خلفية غرفة", "شلون أرسم الوجه؟", "شنو الـ squash and stretch؟",
)
val HARRIKHA_IDEAS = listOf(
    "حرك سامي يمشي", "دورة مشي 8 فريمات", "ارسم كلب قاعد سكتش بس", "شلون أسوي anticipation؟", "شنو الفرق بين keyframe و in-between؟",
    "حرك الكلب يركض", "ارسم ورقة تعابير لسامي", "شلون أفصل أجزاء الشخصية للعظام؟",
)

/**
 * محادثة شخبط: نفس الشاشة للاستوديو و«حَرِّكها» بس كل وحدة بجلسة وذاكرة مستقلة. الرسم يصير باللوحة (المحرر)،
 * وهنا بس الحوار والاتفاق والتحكم. ما أكو بطاقات إجبارية: الاتفاق والاعتماد يظهرون بس إذا شخبط فعلاً ينتظرهم.
 */
@Composable
fun ArtistChatScreen(key: String, ideas: List<String>, go: (Page) -> Unit) {
    val ctx = LocalContext.current
    val s = remember(key) { ArtistSession.get(ctx, key) }
    val p = LocalPal.current
    val chat by s.chat.collectAsState()
    val thinking by s.thinking.collectAsState()
    val paint by LivePainter.progress.collectAsState()
    var input by rememberSaveable(key) { mutableStateOf("") }
    var showIdeas by rememberSaveable(key) { mutableStateOf(false) }
    val list = rememberLazyListState()
    val voice = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { input = if (input.isBlank()) it else "$input $it" }
    }
    LaunchedEffect(chat.size, thinking) { if (chat.isNotEmpty()) list.animateScrollToItem(chat.size - 1 + if (thinking) 1 else 0) }

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mascot(Modifier.size(52.dp))
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text(if (key == "harrikha") "شخبط • حَرِّكها" else "شخبط", color = p.text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(when {
                    thinking -> "يفكر…"
                    paint != null && paint?.finished == false -> if (paint?.paused == true) "موقف بالنص" else "يرسم: ${paint?.stage}"
                    else -> "فنان رقمي افتراضي • جاهز"
                }, color = if (paint?.finished == false) p.accent else p.text2, fontSize = 12.sp)
            }
            SpinButton("sparkles", spin = false, bg = if (showIdeas) p.accent else p.surface2, tint = if (showIdeas) Mersam.Ink else p.text, size = 38.dp) { showIdeas = !showIdeas }
            Spacer(Modifier.width(6.dp))
            SpinButton("refresh-cw", size = 38.dp) { s.clear() }
        }
        // الرسم الجاري: تحكم حقيقي من المحادثة نفسها
        paint?.takeIf { !it.finished }?.let { x ->
            Card(Modifier.padding(top = 6.dp)) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("«${x.title}»: ${x.stage}", color = p.text, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1)
                        SpinButton(if (x.paused) "play" else "pause", spin = false, size = 34.dp) { if (x.paused) LivePainter.resume() else LivePainter.pause() }
                        Spacer(Modifier.width(4.dp))
                        SpinButton("undo-2", spin = false, size = 34.dp) { LivePainter.undo() }
                        Spacer(Modifier.width(4.dp))
                        SpinButton("x", spin = false, size = 34.dp, tint = p.bad) { LivePainter.cancel() }
                    }
                    if (x.total > 0) LinearProgressIndicator(progress = { x.done / x.total.toFloat() }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(4.dp).clip(RoundedCornerShape(2.dp)), color = p.accent, trackColor = p.surface2)
                }
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (chat.isEmpty()) item {
                Text(if (key == "harrikha") "هنا نشتغل على التحريك: دروس، فريمات، وصور مرجعية. اكتب شتريد."
                     else "اكتب شتريد أرسم. أفهم الطلب، أعيد صياغته، وإذا يحتاج تثبيت أنتظر «ابدأ الرسم». أرسم بس الي تطلبه.",
                    color = p.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
            }
            items(chat) { m -> Bubble(m.fromUser, m.text) }
            if (thinking) item { Bubble(false, "…") }
        }
        // الإجراء المنتظر يظهر بس إذا موجود فعلاً
        val pending = s.pendingSpec; val draft = s.draftBible
        if (!thinking && (pending != null || draft != null)) Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (draft != null) Chip("اعتمد ملف «${draft.name}»") { s.send("اعتمد") }
            Chip("ابدأ الرسم", selected = true) { s.send("ابدأ الرسم") }
        }
        AnimatedVisibility(showIdeas) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ideas.forEach { idea -> Chip(idea) { input = idea; showIdeas = false } }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(input, { input = it }, Modifier.weight(1f).heightIn(max = 140.dp), placeholder = { Text("اكتب لشخبط…", color = p.text2) },
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = p.text, unfocusedTextColor = p.text, focusedBorderColor = p.accent, unfocusedBorderColor = p.line, cursorColor = p.accent), shape = RoundedCornerShape(16.dp))
            Spacer(Modifier.width(6.dp))
            SpinButton("mic", spin = false, size = 44.dp) {
                runCatching {
                    voice.launch(android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "ar-IQ").putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "احچي لشخبط"))
                }.onFailure { com.mersam.android.diag.ErrorCenter.report("شخبط", "الإدخال الصوتي غير متوفر على هذا الجهاز", it, com.mersam.android.diag.ErrorCenter.Severity.WARNING) }
            }
            Spacer(Modifier.width(6.dp))
            SpinButton("send", spin = false, tint = Mersam.Ink, bg = p.accent, size = 48.dp) { if (input.isNotBlank()) { s.send(input); input = "" } }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
fun Bubble(user: Boolean, text: String) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (user) Arrangement.Start else Arrangement.End) {
        SelectionContainer {
            Text(text, color = if (user) Mersam.Ink else p.text, fontSize = 14.sp, lineHeight = 21.sp,
                modifier = Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(16.dp)).background(if (user) p.accent else p.surface).padding(horizontal = 12.dp, vertical = 9.dp))
        }
    }
}

/** أيقونة شخبط الصغيرة (رمز أداة، مو شخصية مرسومة جاهزة). */
@Composable
fun Mascot(modifier: Modifier = Modifier) {
    val p = LocalPal.current
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(p.surface2), contentAlignment = Alignment.Center) { LIcon("brush", p.accent, 26.dp) }
}
