package com.mersam.android.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.verticalScroll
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
import com.mersam.android.prod.ProductionManager
import com.mersam.art.Cast
import com.mersam.art.Expr
import com.mersam.makari.Production
import com.mersam.makari.StageState
import java.io.File

val SUGGESTIONS = listOf(
    "ارسم سكتش لشخبط يركض", "ارسم شخبط بالحديقة", "ارسم شخبط يتكلم ويا شخبط بالصف", "جهز شخصية شخبط للتحريك",
    "حرك شخبط وهو يمشي", "حرك شخبط يرقص فريم باي فريم", "أريد فيديو عن شخبط وشخبط يروحون للمدرسة ويتأخر شخبط مدته دقيقة",
    "ارسم شخبط نايم بغرفته بالليل", "ارسم شخبط ياكل بالمطبخ لا تلون", "شلون أرسم الوجه من دائرة؟", "شنو مبادئ التحريك؟",
)

@Composable
fun HomeScreen(go: (Page) -> Unit) {
    val ctx = LocalContext.current
    val mgr = remember { ProductionManager.get(ctx) }
    val p = LocalPal.current
    val live by mgr.live.collectAsState()
    val recent = remember(live.version) { mgr.store.list().take(6) }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiveCharacter(Cast.BUNDUQ, "wave", modifier = Modifier.size(110.dp, 150.dp))
                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                        Text("هلا! آني شخبط", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("من الفكرة للشخصية، ومن أول إطار للفيديو النهائي. اكتبلي فكرتك وأنفذها.", color = p.text2, fontSize = 13.sp)
                        Spacer(Modifier.height(10.dp))
                        PrimaryButton("كلّم شخبط", "message-circle") { go(Page.LUZ) }
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                SpinButton("pen-tool", "رسم") { go(Page.DRAW) }
                SpinButton("bone", "تحريك") { go(Page.ANIMATE) }
                SpinButton("clapperboard", "فيديو") { go(Page.VIDEO) }
                SpinButton("users", "شخصيات") { go(Page.CHARACTERS) }
                SpinButton("image", "خلفيات") { go(Page.BACKGROUNDS) }
            }
        }
        live.production?.let { pr -> item { SectionHeader("المهمة الحالية"); ProductionCard(pr, live.detail, live.running, go) } }
        if (recent.isNotEmpty()) {
            item { SectionHeader("آخر الأعمال") }
            items(recent, key = { it.id }) { pr -> RecentRow(pr) { mgr.open(pr.id); go(Page.LUZ) } }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
fun RecentRow(pr: Production, onClick: () -> Unit) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    val mgr = remember { ProductionManager.get(ctx) }
    Card(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val thumb = File(mgr.store.dir(pr.id), "frames/f%05d.jpg".format(pr.frames.size / 2))
            Box(Modifier.width(96.dp).clip(RoundedCornerShape(10.dp)).background(p.surface2)) { if (thumb.exists()) FileImage(thumb) else Box(Modifier.size(96.dp, 54.dp)) }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(pr.story.title, color = p.text, fontWeight = FontWeight.Bold, maxLines = 1)
                Text("${pr.intent.mode.ar} • ${if (pr.nextStage() == null) "مكتمل" else "متوقف عند: ${pr.nextStage()?.ar}"}", color = p.text2, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun ProductionCard(pr: Production, detail: String, running: Boolean, go: ((Page) -> Unit)? = null) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    val mgr = remember { ProductionManager.get(ctx) }
    val prog by animateFloatAsState(pr.progress(), tween(400), label = "prog")
    Card(onClick = go?.let { { it(Page.LUZ) } }) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(pr.story.title, color = p.text, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(pr.intent.mode.ar + " • " + (if (pr.isMotion) "${pr.frames.size} إطار" else "صورة"), color = p.text2, fontSize = 12.sp)
                }
                if (running) SpinButton("square", "إيقاف", spin = false, tint = p.bad) { mgr.stop() }
                else if (pr.nextStage() != null) SpinButton("play", "متابعة") { mgr.run(pr) }
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { prog }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)), color = p.accent, trackColor = p.surface2)
            Spacer(Modifier.height(6.dp))
            Text(if (running) "⏳ $detail" else detail.ifBlank { pr.nextStage()?.let { "التالي: ${it.ar}" } ?: "مكتمل ✓" }, color = p.text2, fontSize = 12.sp)
        }
    }
}

@Composable
fun MakariScreen(go: (Page) -> Unit) {
    val ctx = LocalContext.current
    val mgr = remember { ProductionManager.get(ctx) }
    val p = LocalPal.current
    val chat by mgr.chat.collectAsState()
    val live by mgr.live.collectAsState()
    val thinking by mgr.thinking.collectAsState()
    var input by rememberSaveable { mutableStateOf("") }
    var showPanel by rememberSaveable { mutableStateOf(true) }
    val list = rememberLazyListState()
    // الإدخال الصوتي بخدمة التعرف على الكلام بالجهاز (عربي)؛ لا يطلب صلاحية الميكروفون من التطبيق نفسه
    val voice = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { input = if (input.isBlank()) it else "$input $it" }
    }
    LaunchedEffect(chat.size) { if (chat.isNotEmpty()) list.animateScrollToItem(chat.size - 1) }

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LiveCharacter(Cast.BUNDUQ, if (thinking) "think" else if (live.running) "talk" else "idle", talking = thinking || live.running, expr = if (live.production?.error != null) Expr.WORRIED else Expr.HAPPY, modifier = Modifier.size(64.dp, 88.dp))
            Column(Modifier.weight(1f)) {
                Text("شخبط", color = p.text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(when { thinking -> "يفكر…"; live.running -> "يشتغل: ${live.stage?.ar ?: ""}"; else -> "جاهز" }, color = if (live.running) p.accent else p.text2, fontSize = 12.sp)
            }
            SpinButton("activity", spin = false, bg = if (showPanel) p.accent else p.surface2, tint = if (showPanel) LocalPal.current.onAccent else p.text, size = 38.dp) { showPanel = !showPanel }
            Spacer(Modifier.width(6.dp))
            SpinButton("refresh-cw", size = 38.dp) { mgr.clearChat() }
        }
        AnimatedVisibility(showPanel && live.production != null) { live.production?.let { ProductionPanel(it, live.detail, live.running) } }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (chat.isEmpty()) item {
                Text("اكتب فكرتك. مثلاً:", color = p.text2, modifier = Modifier.padding(top = 10.dp))
            }
            items(chat) { m -> Bubble(m.fromUser, m.text) }
            if (thinking) item { Bubble(false, "…") }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SUGGESTIONS.forEach { s -> Chip(s) { input = s } }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(input, { input = it }, Modifier.weight(1f).heightIn(max = 140.dp), placeholder = { Text("اكتب لشخبط… (ابدأ، أوقف، تابع، غيّر لون…)", color = p.text2) },
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = p.text, unfocusedTextColor = p.text, focusedBorderColor = p.accent, unfocusedBorderColor = p.line, cursorColor = p.accent), shape = RoundedCornerShape(16.dp))
            Spacer(Modifier.width(6.dp))
            SpinButton("mic", size = 44.dp) {
                runCatching {
                    voice.launch(android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "ar-IQ").putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "احچي لشخبط"))
                }.onFailure { com.mersam.android.diag.ErrorCenter.report("شخبط", "الإدخال الصوتي غير متوفر على هذا الجهاز", it, com.mersam.android.diag.ErrorCenter.Severity.WARNING) }
            }
            Spacer(Modifier.width(6.dp))
            SpinButton("send", tint = LocalPal.current.onAccent, bg = p.accent, size = 48.dp) { if (input.isNotBlank()) { mgr.send(input); input = "" } }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun Bubble(user: Boolean, text: String) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (user) Arrangement.Start else Arrangement.End) {
        SelectionContainer {
            Text(text, color = if (user) LocalPal.current.onAccent else p.text, fontSize = 14.sp, lineHeight = 21.sp,
                modifier = Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(16.dp)).background(if (user) p.accent else p.surface).padding(12.dp))
        }
    }
}

/** لوحة الإنتاج: كل مرحلة وحالتها، التقدم، آخر إطار مرسوم، والسجل. */
@Composable
fun ProductionPanel(pr: Production, detail: String, running: Boolean) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    val mgr = remember { ProductionManager.get(ctx) }
    var showLog by remember { mutableStateOf(false) }
    Column(Modifier.padding(vertical = 6.dp)) {
        ProductionCard(pr, detail, running)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (s in pr.stagesFor()) {
                val st = pr.stages[s] ?: StageState.PENDING
                Pill((when (st) { StageState.DONE -> "✓ "; StageState.RUNNING -> "⏳ "; StageState.FAILED -> "✗ "; else -> "" }) + s.ar,
                    when (st) { StageState.DONE -> p.ok; StageState.RUNNING -> p.accent; StageState.FAILED -> p.bad; else -> p.line })
            }
        }
        val last = pr.doneFrames.lastOrNull()
        if (last != null) {
            val f = File(mgr.store.dir(pr.id), "frames/f%05d.jpg".format(last))
            if (f.exists()) Box(Modifier.padding(top = 6.dp).fillMaxWidth().heightIn(max = 190.dp).clip(RoundedCornerShape(12.dp))) { FileImage(f, stamp = last) }
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(if (showLog) "إخفاء السجل" else "سجل العمليات") { showLog = !showLog }
            if (pr.error != null && !running) Chip("إعادة المرحلة الفاشلة") { mgr.retry(pr.id) }
            if (pr.projectId != null) Chip("افتح المشروع بالاستوديو") { MersamActivity.openEditor(ctx, pr.projectId) }
            Chip("تراجع عن آخر تعديل") { mgr.undo(pr.id) }
        }
        if (showLog) Text(pr.log.takeLast(30).joinToString("\n"), color = p.text2, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp).heightIn(max = 180.dp).verticalScroll(rememberScrollState()))
    }
}
