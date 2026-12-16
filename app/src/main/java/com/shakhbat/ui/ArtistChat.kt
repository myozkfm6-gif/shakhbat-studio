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
import androidx.compose.material3.TextButton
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
import kotlinx.coroutines.launch

/** توافق مع الشاشات القديمة: ماكو أوامر جاهزة، المستخدم يكتب بكلامه. */
val STUDIO_IDEAS = emptyList<String>()
val HARRIKHA_IDEAS = emptyList<String>()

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
    val live by s.live.collectAsState()
    val paint by LivePainter.progress.collectAsState()
    var input by rememberSaveable(key) { mutableStateOf("") }
    var showIdeas by rememberSaveable(key) { mutableStateOf(false) }   // هنا: سجل التنفيذ
    var snap by remember { mutableStateOf(ArtistSession.snapshotAllowed(ctx)) }
    val log by s.log.collectAsState()
    val ref by s.ref.collectAsState()
    val connected = remember(chat.size, thinking) { com.mersam.android.ai.ProviderStore.get(ctx).canAgent() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch(kotlinx.coroutines.Dispatchers.IO) { s.attach(refPng(ctx, uri)) }
    }
    val list = rememberLazyListState()
    val voice = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { input = if (input.isBlank()) it else "$input $it" }
    }
    LaunchedEffect(chat.size, thinking, live.length / 40) { if (chat.isNotEmpty()) list.animateScrollToItem(chat.size - 1 + if (thinking) 1 else 0) }

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mascot(Modifier.size(52.dp))
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text(if (key == "harrikha") "شخبط • حَرِّكها" else "شخبط", color = p.text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(when {
                    thinking -> "يفكر…"
                    paint != null && paint?.finished == false -> if (paint?.paused == true) "موقف بالنص" else "يرسم: ${paint?.stage}"
                    !connected -> "يحتاج اتصال بنموذج حتى يفكر ويرسم"
                    else -> "فنان رقمي افتراضي • جاهز" + if (snap) " • يشوف لقطة اللوحة" else ""
                }, color = if (paint?.finished == false) p.accent else p.text2, fontSize = 12.sp)
            }
            // إرسال لقطة اللوحة للنموذج حتى يراجع رسمه: قرار المستخدم (مطفي افتراضياً)
            SpinButton(if (snap) "eye" else "eye-off", spin = false, bg = if (snap) p.accent else p.surface2, tint = if (snap) LocalPal.current.onAccent else p.text, size = 38.dp) {
                snap = !snap; ArtistSession.setSnapshotAllowed(ctx, snap)
            }
            Spacer(Modifier.width(6.dp))
            SpinButton("list", spin = false, bg = if (showIdeas) p.accent else p.surface2, tint = if (showIdeas) LocalPal.current.onAccent else p.text, size = 38.dp) { showIdeas = !showIdeas }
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
                Column(Modifier.padding(top = 10.dp)) {
                    Text(if (key == "harrikha") "احچيلي شنو تريد يتحرك وشلون. أرسم الإطارات بنفسي على لوحة فارغة، إطار إطار، وتكدر تعدل أي إطار بالكلام."
                         else "احچيلي شتريد بكلامك. أفهم، أسأل إذا ناقص شي، وأرسم باللوحة خط خط. بعدين كلي شنو تغيّر وأعدل الجزء نفسه بس.",
                        color = p.text2, fontSize = 13.sp)
                    if (!connected) {
                        Spacer(Modifier.height(8.dp))
                        Text("ماكو اتصال بنموذج. شخبط ما يرسم رسومات جاهزة؛ يحتاج نموذج يفكر.", color = p.bad, fontSize = 12.sp)
                        Text("المزود المجاني (Pollinations ثم OVH) بدون مفتاح: نص طلبك يروح له، وحده رد كل 45 ثانية تقريباً. لنتيجة أسرع وأقوى أضف مفتاحك.", color = p.text2, fontSize = 11.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Chip("فعّل المزود المجاني (بدون مفتاح)", selected = true) { com.mersam.android.ai.ProviderStore.get(ctx).setKeylessChain(true); input = input }
                            Chip("النماذج والاتصال") { go(Page.PROVIDERS) }
                        }
                    }
                }
            }
            items(chat) { m ->
                Bubble(m.fromUser, m.text)
                // أمر تحريك بالعظام أو إطار بإطار: الخطة جاهزة باستوديو العظام
                if (m.workId == "rig") TextButton({ go(Page.RIG) }) { Text("افتح استوديو العظام ونفّذ الخطة", color = LocalPal.current.accent) }
            }
            if (thinking) item { Bubble(false, live.ifBlank { "…" }) }
        }
        AnimatedVisibility(showIdeas) {
            Card(Modifier.padding(vertical = 4.dp)) {
                Column {
                    Text("سجل التنفيذ", color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    if (log.isEmpty()) Text("بعد ما رسمت شي.", color = p.text2, fontSize = 12.sp)
                    log.takeLast(8).forEach { Text("• $it", color = p.text2, fontSize = 12.sp) }
                }
            }
        }
        if (ref != null) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
            LIcon("image", p.accent, 18.dp)
            Text(" صورة مرجعية مرفقة؛ تنرسل للنموذج ويا رسالتك الجاية بس.", color = p.text2, fontSize = 12.sp, modifier = Modifier.weight(1f))
            SpinButton("x", spin = false, size = 30.dp) { s.attach(null) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(input, { input = it }, Modifier.weight(1f).heightIn(max = 140.dp), placeholder = { Text("اكتب لشخبط…", color = p.text2) },
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = p.text, unfocusedTextColor = p.text, focusedBorderColor = p.accent, unfocusedBorderColor = p.line, cursorColor = p.accent), shape = RoundedCornerShape(16.dp))
            Spacer(Modifier.width(6.dp))
            SpinButton("image-plus", spin = false, size = 44.dp) { runCatching { pick.launch("image/*") } }
            Spacer(Modifier.width(6.dp))
            SpinButton("mic", spin = false, size = 44.dp) {
                runCatching {
                    voice.launch(android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "ar-IQ").putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "احچي لشخبط"))
                }.onFailure { com.mersam.android.diag.ErrorCenter.report("شخبط", "الإدخال الصوتي غير متوفر على هذا الجهاز", it, com.mersam.android.diag.ErrorCenter.Severity.WARNING) }
            }
            Spacer(Modifier.width(6.dp))
            SpinButton("send", spin = false, tint = LocalPal.current.onAccent, bg = p.accent, size = 48.dp) { if (input.isNotBlank()) { s.send(input); input = "" } }
        }
        Spacer(Modifier.height(6.dp))
    }
}

/** يصغّر الصورة المرجعية (أطول ضلع 768) ويحولها PNG. الأصل ما يطلع من الجهاز. */
fun refPng(c: android.content.Context, uri: android.net.Uri): ByteArray? = runCatching {
    val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    c.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, o) }
    var sample = 1; while (maxOf(o.outWidth, o.outHeight) / sample > 1536) sample *= 2
    val bmp = c.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
    val k = 768f / maxOf(bmp.width, bmp.height)
    val small = if (k < 1f) android.graphics.Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt(), (bmp.height * k).toInt(), true) else bmp
    java.io.ByteArrayOutputStream().also { small.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        .also { if (small !== bmp) small.recycle(); bmp.recycle() }
}.getOrNull()

@Composable
fun Bubble(user: Boolean, text: String) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (user) Arrangement.Start else Arrangement.End) {
        SelectionContainer {
            Text(text, color = if (user) LocalPal.current.onAccent else p.text, fontSize = 14.sp, lineHeight = 21.sp,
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
