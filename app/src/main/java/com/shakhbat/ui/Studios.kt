package com.shakhbat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.mersam.android.ui.FileImage
import com.mersam.android.ui.LIcon
import com.mersam.android.ui.LocalPal
import com.mersam.android.ui.Mersam
import com.mersam.android.ui.Page
import com.mersam.android.ui.PictureView
import com.mersam.android.ui.PrimaryButton
import com.mersam.android.ui.SectionHeader
import com.mersam.android.ui.SpinButton
import com.mersam.art.Level
import com.shakhbat.app.Bibles
import com.shakhbat.app.ImageJobs
import com.shakhbat.artist.ArtSpec
import com.shakhbat.artist.Bible
import com.shakhbat.artist.BibleBuilder
import com.shakhbat.artist.Consistency
import com.shakhbat.artist.Solo
import com.shakhbat.artist.Style
import com.shakhbat.artist.Subject
import com.shakhbat.knowledge.ArtKnowledge
import com.shakhbat.net.FreeImgGen
import com.shakhbat.paint.LivePaintStarter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val fieldColors @Composable get() = LocalPal.current.let { p ->
    OutlinedTextFieldDefaults.colors(focusedTextColor = p.text, unfocusedTextColor = p.text, focusedBorderColor = p.accent, unfocusedBorderColor = p.line, cursorColor = p.accent)
}

// ============================================================== رسم شخصية + مكتبة الشخصيات

/**
 * زر «رسم شخصية»: نقاش ← وصف ← ملف هوية (Character Bible) ← فحص الثبات ← اعتماد ← رسم فعلي باللوحة
 * (ورقة زوايا، تعابير، أو وضعية) ← يتحفظ بالمكتبة والمعرض. الشخصية ما تنرسم قبل الاعتماد.
 */
@Composable
fun CharacterStudioScreen(go: (Page) -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Bibles.get(ctx) }
    val p = LocalPal.current
    val scope = rememberCoroutineScope()
    val ver by store.version.collectAsState()
    val all = remember(ver) { store.all() }
    var desc by rememberSaveable { mutableStateOf("") }
    var current by remember { mutableStateOf<Bible?>(null) }
    var report by remember { mutableStateOf<Consistency.Report?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<Bible?>(null) }

    fun check(b: Bible) { busy = true; scope.launch { report = withContext(Dispatchers.Default) { runCatching { Consistency.evaluate(b.spec) }.getOrNull() }; busy = false } }
    // الرسم يروح لشخبط الوكيل (هو يخطط ويرسم من ملف الهوية)، مو لمولد رسومات ثابت
    fun draw(b: Bible, style: Style) {
        val how = when (style) {
            Style.SHEET -> "ورقة زوايا (أمام، جانب، خلف)"; Style.EXPRESSIONS -> "ورقة تعابير (فرحان، حزين، معصب، مستغرب)"
            Style.SKETCH -> "سكتش بس بدون تلوين"; Style.LINE_ART -> "خطوط نظيفة بس بدون تلوين"; Style.SHADED -> "رسمة ملونة ومظللة"
            else -> "رسمة ملونة"
        }
        com.shakhbat.app.ArtistSession.get(ctx, "studio").send("ارسم الشخصية «${b.name}» حسب ملف هويتها: $how. ابدأ.")
        go(Page.MAKARI)
    }

    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card {
                Column {
                    Text("صمم شخصية", color = p.text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("اوصفها بكلامك: ولد/بنت/رجل، الشعر، ألوان الملابس، نظارة… والاسم. أسوي ملف هوية ثابت قبل أي رسم.", color = p.text2, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(desc, { desc = it }, Modifier.fillMaxWidth().heightIn(min = 80.dp), placeholder = { Text("مثلاً: بنت شعرها طويل بني، قميصها أخضر وتنورة زرقة، اسمها ليلى", color = p.text2) },
                        colors = fieldColors, shape = RoundedCornerShape(14.dp))
                    Spacer(Modifier.height(8.dp))
                    PrimaryButton(if (current == null) "سوّي ملف الهوية" else "حدّث الملف من الوصف", "user-round-pen", enabled = desc.isNotBlank()) {
                        val now = System.currentTimeMillis()
                        val prev = current
                        val b = if (prev == null) BibleBuilder.fromText(desc, "c_" + now.toString(36), now)
                                else prev.revise(BibleBuilder.fromText(prev.description + " " + desc, prev.id, now, prev.name).spec, "تعديل: ${desc.trim()}", now).copy(description = prev.description + " " + desc.trim())
                        current = b; report = null; store.put(b); check(b); desc = ""
                    }
                }
            }
        }
        current?.let { b ->
            item {
                Card {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("«${b.name}» • إصدار ${b.version}", color = p.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text(if (b.approved) "معتمد" else "ينتظر الاعتماد", color = if (b.approved) p.ok else p.accent, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        PictureView("bible-${b.id}-${b.version}", Modifier.heightIn(max = 260.dp), scale = 0.5f) { Solo.picture(b.spec, 600, 800, Level.FLAT) }
                        Text(b.summaryAr(), color = p.text2, fontSize = 12.sp, lineHeight = 18.sp)
                        Spacer(Modifier.height(6.dp))
                        if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = p.accent)
                        report?.let { Text(it.ar(), color = if (it.ok) p.ok else p.bad, fontSize = 12.sp) }
                        Spacer(Modifier.height(8.dp))
                        if (!b.approved) PrimaryButton("اعتمد الملف", "check") { val a = b.approve(System.currentTimeMillis()); store.put(a); current = a }
                        else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Chip("ارسم ورقة الزوايا", selected = true) { draw(b, Style.SHEET) }
                            Chip("ورقة التعابير") { draw(b, Style.EXPRESSIONS) }
                            Chip("رسمة ملونة") { draw(b, Style.FLAT) }
                            Chip("مظللة") { draw(b, Style.SHADED) }
                            Chip("سكتش") { draw(b, Style.SKETCH) }
                            Chip("خطوط بس") { draw(b, Style.LINE_ART) }
                        }
                    }
                }
            }
        }
        item { SectionHeader("مكتبة الشخصيات (${all.size})") }
        if (all.isEmpty()) item { Text("ماكو شخصيات بعد. الشخصيات الي تصممها هنا تنحفظ بملف هوية ثابت.", color = p.text2, fontSize = 13.sp) }
        items(all, key = { it.id }) { b ->
            Card(onClick = { current = b; report = null; check(b) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(64.dp, 84.dp).clip(RoundedCornerShape(12.dp)).background(p.surface2)) {
                        PictureView("lib-${b.id}-${b.version}", scale = 0.25f) { Solo.picture(b.spec, 300, 400, Level.FLAT) }
                    }
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(b.name, color = p.text, fontWeight = FontWeight.Bold)
                        Text("إصدار ${b.version} • ${if (b.approved) "معتمد" else "مسودة"}", color = p.text2, fontSize = 12.sp)
                    }
                    SpinButton("trash-2", spin = false, size = 34.dp, tint = p.bad) { confirmDelete = b }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
    confirmDelete?.let { b ->
        AlertDialog(onDismissRequest = { confirmDelete = null }, title = { Text("حذف ملف «${b.name}»؟") },
            text = { Text("الرسمات الي انرسمت بيه تبقى بالمعرض. بس الملف ينحذف وما أكدر أرسمه بنفس الهوية بعدين.") },
            confirmButton = { TextButton({ store.delete(b.id); if (current?.id == b.id) current = null; confirmDelete = null }) { Text("احذف", color = p.bad) } },
            dismissButton = { TextButton({ confirmDelete = null }) { Text("لا") } })
    }
}

// ============================================================== حَرِّكها

/** «حَرِّكها»: استوديو مصغر للتحريك: دردشة خاصة، دروس وتمارين بتقدم محفوظ، وصور مرجعية (FreeImgGen). */
@Composable
fun HarrikhaScreen(go: (Page) -> Unit) {
    val p = LocalPal.current
    var tab by rememberSaveable { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("الدردشة", "الدروس", "صور مرجعية").forEachIndexed { i, t -> Chip(t, selected = tab == i) { tab = i } }
        }
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> ArtistChatScreen("harrikha", HARRIKHA_IDEAS, go)
                1 -> LessonsPanel()
                else -> ReferenceImagesPanel()
            }
        }
    }
}

@Composable
private fun LessonsPanel() {
    val ctx = LocalContext.current
    val p = LocalPal.current
    val prefs = remember { ctx.getSharedPreferences("shakhbat_lessons", android.content.Context.MODE_PRIVATE) }
    var done by remember { mutableStateOf(prefs.getStringSet("done", emptySet())!!.toSet()) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val lessons = remember { ArtKnowledge.lessons }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("التقدم: ${done.size}/${lessons.size} درس", color = p.text2, fontSize = 13.sp) }
        items(lessons, key = { it.id }) { l ->
            val ok = l.id in done
            Card(onClick = { open = if (open == l.id) null else l.id }) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LIcon(if (ok) "check" else "graduation-cap", if (ok) p.ok else p.text2, 18.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(l.title, color = p.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(l.entry.cite(), color = p.text2, fontSize = 10.sp)
                    }
                    if (open == l.id) {
                        Spacer(Modifier.height(6.dp))
                        Text(l.entry.principle, color = p.text, fontSize = 13.sp, lineHeight = 19.sp)
                        l.entry.steps.forEach { Text("• $it", color = p.text2, fontSize = 12.sp) }
                        Spacer(Modifier.height(6.dp))
                        Text("التمرين: ${l.exercise}", color = p.accent, fontSize = 13.sp)
                        Text("الاختبار: ${l.check}", color = p.text2, fontSize = 12.sp)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Chip(if (ok) "رجّعه غير مكتمل" else "خلصت التمرين ✓", selected = !ok) {
                                done = if (ok) done - l.id else done + l.id; prefs.edit().putStringSet("done", done).apply()
                            }
                            Chip("افتح لوحة فارغة") { com.mersam.android.ui.MersamActivity.openEditor(ctx) }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun ReferenceImagesPanel() {
    val ctx = LocalContext.current
    val jobs = remember { ImageJobs.get(ctx) }
    val p = LocalPal.current
    val items by jobs.items.collectAsState()
    val scope = rememberCoroutineScope()
    var prompt by rememberSaveable { mutableStateOf("") }
    var ratio by rememberSaveable { mutableStateOf("1:1") }
    var health by remember { mutableStateOf<String?>(null) }
    var settings by remember { mutableStateOf(false) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Card {
                Column {
                    Text("صورة مرجعية (خدمة FreeImgGen)", color = p.text, fontWeight = FontWeight.Bold)
                    Text("تولد صورة جاهزة كمرجع للفكرة، مو رسم شخبط ولا تحريك. ينرسل للخدمة الوصف والمقاس بس.", color = p.text2, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(prompt, { prompt = it }, Modifier.fillMaxWidth(), placeholder = { Text("الوصف (الإنجليزي يعطي نتائج أدق)", color = p.text2) }, colors = fieldColors, shape = RoundedCornerShape(14.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FreeImgGen.SIZES.forEach { r -> Chip("$r ${FreeImgGen.SIZE_AR[r]}", selected = ratio == r) { ratio = r } }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PrimaryButton("ولّد", "wand-sparkles", Modifier.weight(1f), enabled = prompt.isNotBlank()) { jobs.submit(prompt, ratio); prompt = "" }
                        Spacer(Modifier.width(6.dp))
                        SpinButton("activity", spin = false, size = 44.dp) { health = "أفحص…"; scope.launch { health = withContext(Dispatchers.IO) { jobs.health().second } } }
                        Spacer(Modifier.width(6.dp))
                        SpinButton("settings", size = 44.dp) { settings = true }
                    }
                    health?.let { Text(it, color = p.text2, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
                }
            }
        }
        item { SectionHeader("سجل المهام") }
        if (items.isEmpty()) item { Text("ماكو مهام بعد.", color = p.text2, fontSize = 13.sp) }
        items(items, key = { it.id }) { it ->
            Card {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(it.prompt, color = p.text, maxLines = 2, fontSize = 13.sp)
                            Text("${it.ratio} • ${it.status}" + (if (it.bytes > 0) " • ${it.bytes / 1024} ك.ب" else ""), color = when (it.state) { "done" -> p.ok; "failed" -> p.bad; else -> p.text2 }, fontSize = 11.sp)
                        }
                        when (it.state) {
                            "queued", "running" -> SpinButton("x", spin = false, size = 32.dp) { jobs.cancel(it.id) }
                            "failed", "cancelled" -> { SpinButton("refresh-cw", size = 32.dp) { jobs.retry(it.id) }; Spacer(Modifier.width(4.dp)); SpinButton("trash-2", spin = false, size = 32.dp) { jobs.remove(it.id) } }
                            else -> SpinButton("trash-2", spin = false, size = 32.dp) { jobs.remove(it.id) }
                        }
                    }
                    it.file?.let { f -> File(f).takeIf { x -> x.isFile }?.let { x -> Spacer(Modifier.height(6.dp)); FileImage(x, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))) } }
                    if (it.state == "running") androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp), color = p.accent, trackColor = p.surface2)
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
    if (settings) {
        var api by remember { mutableStateOf(jobs.apiBase) }
        var site by remember { mutableStateOf(jobs.site) }
        var tries by remember { mutableStateOf(jobs.tries.toString()) }
        var wait by remember { mutableStateOf(jobs.maxWaitS.toString()) }
        AlertDialog(onDismissRequest = { settings = false }, title = { Text("إعدادات الخدمة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(api, { api = it }, label = { Text("عنوان API") }, singleLine = true)
                    OutlinedTextField(site, { site = it }, label = { Text("عنوان الموقع") }, singleLine = true)
                    OutlinedTextField(tries, { tries = it.filter(Char::isDigit) }, label = { Text("عدد المحاولات (1–10)") }, singleLine = true)
                    OutlinedTextField(wait, { wait = it.filter(Char::isDigit) }, label = { Text("أقصى انتظار للتبريد بالثواني") }, singleLine = true)
                }
            },
            confirmButton = { TextButton({
                if (api.startsWith("https://")) jobs.apiBase = api
                if (site.startsWith("https://")) jobs.site = site
                tries.toIntOrNull()?.let { jobs.tries = it }; wait.toIntOrNull()?.let { jobs.maxWaitS = it }
                settings = false
            }) { Text("حفظ") } },
            dismissButton = { TextButton({ settings = false }) { Text("إلغاء") } })
    }
}

// ============================================================== المعرفة الفنية

/** قاعدة المعرفة: مبادئ من الكتابين بصياغة أصلية مع أرقام الصفحات. بحث محلي بلا إنترنت. */
@Composable
fun KnowledgeScreen() {
    val p = LocalPal.current
    var q by rememberSaveable { mutableStateOf("") }
    val results = remember(q) { if (q.isBlank()) ArtKnowledge.entries else ArtKnowledge.search(q, 12) }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("ابحث: الوجه، المشي، التوقيت، الظل…", color = p.text2) },
                leadingIcon = { LIcon("search", p.text2, 18.dp) }, colors = fieldColors, shape = RoundedCornerShape(14.dp))
            Text("${ArtKnowledge.entries.size} مبدأ من: " + ArtKnowledge.sources.joinToString("، ") { "${it.title} (${it.pages} ص)" }, color = p.text2, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        }
        items(results, key = { it.id }) { e ->
            Card {
                Column {
                    Row { Text(e.title, color = p.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); Text(e.cite(), color = p.accent, fontSize = 11.sp) }
                    Text(e.principle, color = p.text, fontSize = 13.sp, lineHeight = 19.sp)
                    e.steps.forEach { Text("• $it", color = p.text2, fontSize = 12.sp) }
                    if (e.test.isNotBlank()) Text("اختبار: ${e.test}", color = p.text2, fontSize = 11.sp)
                }
            }
        }
        item {
            Text(ArtKnowledge.sources.joinToString("\n") { "${it.title}: ${it.rights}" }, color = p.text2, fontSize = 11.sp, modifier = Modifier.padding(vertical = 12.dp))
        }
    }
}
