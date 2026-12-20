package com.mersam.android.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shakhbat.ai.Llm
import com.mersam.android.ai.Provider
import com.mersam.android.ai.ProviderStore
import com.mersam.android.ai.Role
import com.mersam.android.diag.ErrorCenter
import com.mersam.android.prod.ProductionManager
import com.mersam.makari.Knowledge
import com.mersam.makari.Makari
import com.vibetoon.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val APP_VERSION: String get() = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${BuildConfig.BUILD_ID}"

@Composable
fun Field(label: String, value: String, secret: Boolean = false, onChange: (String) -> Unit) {
    val p = LocalPal.current
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = p.text, unfocusedTextColor = p.text, focusedBorderColor = p.accent, unfocusedBorderColor = p.line, focusedLabelColor = p.accent, unfocusedLabelColor = p.text2, cursorColor = p.accent),
        shape = RoundedCornerShape(12.dp))
}

@Composable
fun ToggleRow(title: String, sub: String? = null, value: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, color = p.text); sub?.let { Text(it, color = p.text2, fontSize = 12.sp) } }
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedThumbColor = LocalPal.current.onAccent, checkedTrackColor = p.accent))
    }
}

// ───────────────────────── النماذج والاتصال ─────────────────────────

private fun ago(t: Long): String = if (t == 0L) "ما انختبر" else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(t))

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProvidersScreen() {
    val ctx = LocalContext.current
    val store = remember { ProviderStore.get(ctx) }
    val p = LocalPal.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Provider?>(null) }
    var adding by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Provider?>(null) }
    var testing by remember { mutableStateOf<String?>(null) }
    val capResults = remember { androidx.compose.runtime.mutableStateMapOf<String, String>() }
    val list = remember(tick) { store.providers }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { PairCard { tick++ } }
        item {
            Card {
                Column {
                    ToggleRow("الاتصال بالنماذج", "اختياري. بدونه شخبط يرسم ويشتغل كامل بمعرفته المحلية. لما يتفعل، المحادثة والقصص تنرسل للمزود الي تختاره.", store.enabled) { store.setEnabled(it); tick++ }
                    ToggleRow("السلسلة المجانية بدون مفتاح", "تضيف تلقائياً المزود المجاني (Kilo؛ Pollinations معطّل لأنه يرفض الطلبات حالياً). إذا فشل مزودك يجربهم بالترتيب.", store.keylessChain) { store.setKeylessChain(it); tick++ }
                    run {
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        var pub by remember { mutableStateOf(com.shakhbat.app.BotLink.publishOn(ctx)) }
                        ToggleRow("انشر أعمالي بقناة «بهاء» بتيليجرام", "كل رسمة أو فيديو يكمل ينرسل للقناة عن طريق سيرفرك (يحتاج «عقل شخبط» مفعّل). أوامر البوت (/draw والصور) يرسمها شخبط هنا.", pub) { pub = it; com.shakhbat.app.BotLink.setPublish(ctx, it) }
                    }
                    if (store.keylessChain) Text("تنبيه خصوصية: الرسائل تنرسل لخوادم مجانية خارجية وبعضها ممكن يسجلها. صورك وذاكرتك ما تنرسل إلا بموافقتك.", color = p.bad, fontSize = 12.sp)
                    Text("المفاتيح تنشفر داخل Android Keystore، ما تنعرض كاملة، وما تنكتب بالسجلات ولا تطلع وية التطبيق.", color = p.text2, fontSize = 12.sp)
                }
            }
        }
        items(list, key = { it.id + tick }) { pr ->
            val s = pr.stats
            Card {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(pr.name, color = p.text, fontWeight = FontWeight.Bold)
                            Text(pr.info.ar + " • " + pr.model.ifBlank { "(يختار أول نموذج مجاني)" }, color = p.text2, fontSize = 12.sp)
                        }
                        Switch(pr.enabled, { store.setProviderEnabled(pr.id, it); tick++ }, colors = SwitchDefaults.colors(checkedThumbColor = LocalPal.current.onAccent, checkedTrackColor = p.accent))
                    }
                    Text("المفتاح: ${store.masked(pr)}", color = p.text2, fontSize = 12.sp)
                    Text("الحالة: ${if (testing == pr.id) "يختبر…" else pr.status}", color = if (s.lastTestOk == false) p.bad else if (s.lastTestOk == true) p.ok else p.text2, fontSize = 12.sp)
                    Text("القدرات: " + pr.caps.joinToString("، ") { capAr(it) }.ifBlank { "غير معروفة" }, color = p.text2, fontSize = 12.sp)
                    Text("آخر اختبار: ${ago(s.lastTestAt)} • زمن الرد: ${if (s.lastLatencyMs > 0) "${s.lastLatencyMs} م.ث" else "—"}", color = p.text2, fontSize = 12.sp)
                    Text("طلبات محلية: ${s.requests} • فشل: ${s.failures} • التوكنات: ${if (s.tokensKnown) "${s.inTokens} دخول / ${s.outTokens} خروج" else "غير متاح من المزود"}", color = p.text2, fontSize = 12.sp)
                    Text("الحد المتبقي: ${s.remaining ?: "غير متاح من المزود"}", color = p.text2, fontSize = 12.sp)
                    listOf("vision", "tools", "structured").mapNotNull { capResults[pr.id + it] }.forEach { Text(it, color = p.text2, fontSize = 11.sp) }
                    if (pr.info.limitNote.isNotBlank()) Text("ملاحظة الحد (من توثيق المزود، ممكن تتغير): ${pr.info.limitNote}", color = p.text2, fontSize = 11.sp)
                    if (pr.info.privacy.isNotBlank()) Text("الخصوصية: ${pr.info.privacy}", color = p.text2, fontSize = 11.sp)
                    val roles = store.roles.filterValues { it == pr.id }.keys
                    if (roles.isNotEmpty()) Text("الأدوار: " + roles.joinToString("، ") { it.ar }, color = p.accent, fontSize = 12.sp)
                    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip("اختبار الاتصال") {
                            if (testing == null) { testing = pr.id; scope.launch { withContext(Dispatchers.IO) { runCatching { store.test(pr) } }; testing = null; tick++ } }
                        }
                        listOf("vision" to "اختبار الصور", "tools" to "اختبار الأدوات", "structured" to "اختبار JSON").forEach { (k, label) ->
                            Chip(label) {
                                if (testing == null) { testing = pr.id; scope.launch { val res = withContext(Dispatchers.IO) { runCatching { store.capTest(pr, k) }.getOrElse { "فشل" } }; capResults[pr.id + k] = "$label: $res"; testing = null; tick++ } }
                            }
                        }
                        Chip("تعديل") { editing = pr }
                        Chip("حذف") { confirm = pr }
                    }
                    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Role.entries.forEach { r -> Chip(r.ar, selected = store.roles[r] == pr.id) { store.setRole(r, if (store.roles[r] == pr.id) null else pr.id); tick++ } }
                    }
                }
            }
        }
        item { PrimaryButton("إضافة مزود", "plus") { adding = true } }
        item { Spacer(Modifier.height(20.dp)) }
    }
    if (adding || editing != null) ProviderEditor(editing, onDone = { adding = false; editing = null; tick++ })
    confirm?.let { c -> ConfirmDialog("حذف المزود", "تحذف «${c.name}» ومفتاحه المشفر؟", { store.delete(c.id); tick++ }) { confirm = null } }
}

private fun capAr(c: String) = when (c) { "text", "chat" -> "نص"; "vision", "image" -> "صور"; "audio" -> "صوت"; "video" -> "فيديو"; "tools" -> "أدوات"; "structured" -> "مخرجات منظمة"; else -> c }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderEditor(old: Provider?, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { ProviderStore.get(ctx) }
    val p = LocalPal.current
    val scope = rememberCoroutineScope()
    var preset by remember { mutableStateOf(old?.info ?: Llm.preset("gemini")!!) }
    var name by remember { mutableStateOf(old?.name ?: preset.ar) }
    var url by remember { mutableStateOf(old?.baseUrl ?: preset.base) }
    var model by remember { mutableStateOf(old?.model ?: preset.model) }
    var caps by remember { mutableStateOf(old?.caps ?: setOf("text")) }
    var key by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var models by remember { mutableStateOf<List<Llm.Model>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("") }
    var freeOnly by remember { mutableStateOf(false) }
    fun draft() = Provider(old?.id ?: ("p" + System.currentTimeMillis()), preset.id, name.ifBlank { preset.ar }, url.trim().trimEnd('/'), model.trim(), caps, old?.keyEnc)
    androidx.compose.material3.AlertDialog(onDismissRequest = onDone, containerColor = p.surface,
        title = { Text(if (old == null) "مزود جديد" else "تعديل ${old.name}", color = p.text) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Llm.PRESETS.forEach { k -> Chip(k.ar + if (k.keyless) " (بدون مفتاح)" else "", selected = k.id == preset.id) { preset = k; models = null; if (old == null) { name = k.ar; url = k.base; model = k.model } } }
                    }
                }
                if (preset.trust == "low" || preset.trust == "experimental") item { Text("هذا المزود ${if (preset.trust == "low") "مجهول المصدر" else "تجريبي"}: ما ينضاف للسلسلة التلقائية، ولا ترسل له بيانات خاصة.", color = p.bad, fontSize = 12.sp) }
                if (preset.keyUrl.isNotBlank()) item {
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    val site = preset.keyUrl.takeIf { ' ' !in it && '.' in it }
                    Column {
                        Text("المفتاح تجيبه من: ${preset.keyUrl}", color = p.text2, fontSize = 12.sp)
                        if (site != null) androidx.compose.material3.TextButton({
                            runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://$site")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }) { Text("افتح موقع المفتاح", color = p.accent) }
                    }
                }
                item { Field("الاسم", name) { name = it } }
                item { Field("عنوان الخدمة (Base URL)", url) { url = it } }
                item { Field("معرّف النموذج (Model ID)", model) { model = it } }
                item { Field(if (old?.hasKey == true) "مفتاح API (اتركه فارغاً للإبقاء على الحالي)" else if (preset.needsKey) "مفتاح API" else "مفتاح API (اختياري)", key, secret = true) { key = it } }
                item {
                    Chip(if (loading) "يجلب النماذج…" else "جلب النماذج") {
                        if (!loading) { loading = true; err = null
                            scope.launch {
                                // المفتاح الجديد (إذا انكتب) ينحفظ أول حتى ينستخدم بالجلب، وما ينعرض أبداً
                                val r = withContext(Dispatchers.IO) { runCatching { val d = draft(); if (key.isNotBlank()) store.upsert(d, key.trim()); store.models(store.providers.firstOrNull { it.id == d.id } ?: d) } }
                                r.onSuccess { models = it; if (it.isEmpty()) err = "المزود ما رجّع قائمة نماذج" }.onFailure { err = "تعذر الجلب: " + ErrorCenter.mask(it.message ?: "") }
                                loading = false
                            }
                        }
                    }
                }
                models?.takeIf { it.isNotEmpty() }?.let { ms ->
                    item {
                        Field("بحث بالنماذج (${ms.size})", filter) { filter = it }
                        ToggleRow("المجانية بس", null, freeOnly) { freeOnly = it }
                    }
                    items(ms.filter { (!freeOnly || it.free) && (filter.isBlank() || it.id.contains(filter, true) || it.name.contains(filter, true)) }.take(80), key = { it.id }) { m ->
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (m.id == model) p.surface2 else p.surface)
                            .clickable { model = m.id; if (m.caps.isNotEmpty()) caps = m.caps }.padding(8.dp)) {
                            Text(m.id + if (m.free) "  • مجاني" else "", color = if (m.id == model) p.accent else p.text, fontSize = 13.sp)
                            if (m.caps.isNotEmpty()) Text(m.caps.joinToString("، ") { capAr(it) }, color = p.text2, fontSize = 11.sp)
                        }
                    }
                }
                item {
                    Text("القدرات (عدلها إذا المزود ما يرجعها):", color = p.text2, fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("text", "vision", "audio", "video", "tools", "structured").forEach { c -> Chip(capAr(c), selected = c in caps) { caps = if (c in caps) caps - c else caps + c } }
                    }
                }
                err?.let { item { Text(it, color = p.bad) } }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton({
                runCatching {
                    require(url.startsWith("https://") || url.startsWith("http://127.0.0.1") || url.startsWith("http://localhost")) { "العنوان لازم يبدأ بـ https:// (أو 127.0.0.1 للنماذج المحلية)" }
                    require(!url.contains("ACCOUNT_ID")) { "بدّل ACCOUNT_ID برقم حسابك بـCloudflare" }
                    require(runCatching { Llm.cleanBase(url) }.isSuccess) { "بصمة الشهادة بآخر العنوان ناقصة أو غلط؛ انسخ العنوان كامل من رسالة تيليجرام" }
                    val hadKey = store.providers.firstOrNull { it.id == old?.id }?.hasKey == true || (old == null && store.providers.any { it.id == draft().id && it.hasKey })
                    if (preset.needsKey && !hadKey) require(key.isNotBlank()) { "هذا المزود يحتاج مفتاح API" }
                    val d = draft()
                    store.upsert(d.copy(keyEnc = store.providers.firstOrNull { it.id == d.id }?.keyEnc), key.trim().ifBlank { null })
                }.onSuccess { onDone() }.onFailure { err = it.message }
            }) { Text("حفظ", color = p.accent) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onDone) { Text("إلغاء", color = p.text) } })
}

// ───────────────────────── الإعدادات ─────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onTheme: (Look) -> Unit, onUx: (Ux) -> Unit, onTabs: (List<Page>) -> Unit, tabs: List<Page>) {
    val ctx = LocalContext.current
    val mgr = remember { ProductionManager.get(ctx) }
    val s = mgr.settings
    val p = LocalPal.current
    val ux = LocalUx.current
    var look by remember { mutableStateOf(runCatching { Look.valueOf(s.look) }.getOrDefault(Look.L)) }
    var confirm by remember { mutableStateOf(false) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card {
                Column {
                    Text("الهوية", color = p.text)
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Look.entries.forEach { l -> LookSample(l, l == look, Modifier.weight(1f)) { look = l; onTheme(l) } }
                    }
                    ToggleRow("اهتزاز خفيف عند اللمس", null, ux.haptics) { onUx(ux.copy(haptics = it)) }
                    ToggleRow("تخفيف الحركة", "الحركات تبقى، بس أسرع وأهدى (ما تنطفي كلياً).", ux.reduceMotion) { onUx(ux.copy(reduceMotion = it)) }
                    var decor by remember { mutableStateOf(com.shakhbat.ui.decorOn(ctx)) }
                    ToggleRow("زخارف الواجهة (الدمية والسيف)", "مطفية افتراضياً حتى تبقى الواجهة استوديو هادئ.", decor) { decor = it; com.shakhbat.ui.setDecor(ctx, it) }
                    var snap by remember { mutableStateOf(com.shakhbat.app.ArtistSession.snapshotAllowed(ctx)) }
                    ToggleRow("إرسال لقطة اللوحة للنموذج", "حتى شخبط يشوف رسمته ويراجعها. اللقطة تطلع للمزود المتصل؛ مطفي افتراضياً.", snap) { snap = it; com.shakhbat.app.ArtistSession.setSnapshotAllowed(ctx, it) }
                }
            }
        }
        item {
            Card {
                Column {
                    Title("شريط التنقل", "اختار لحد 5 أقسام تظهر بالأسفل.")
                    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Page.entries.forEach { pg -> Chip(pg.ar, selected = pg in tabs) { val n = if (pg in tabs) tabs - pg else (tabs + pg).takeLast(6); if (n.isNotEmpty()) onTabs(n) } }
                    }
                }
            }
        }
        item {
            Card {
                Column {
                    Title("البيانات", "المحادثة والأعمال محفوظة على الجهاز فقط.")
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip("مسح المحادثة") { mgr.clearChat() }
                        Chip("حذف كل المزودين والمفاتيح") { confirm = true }
                    }
                }
            }
        }
        item { Text("الإصدار: $APP_VERSION", color = p.text2, fontSize = 12.sp) }
        item { Spacer(Modifier.height(20.dp)) }
    }
    if (confirm) ConfirmDialog("حذف آمن", "يحذف كل المزودين ومفاتيحهم المشفرة ومفتاح التشفير من Keystore.", {
        val st = ProviderStore.get(ctx); st.providers.toList().forEach { st.delete(it.id) }
    }) { confirm = false }
}

// ───────────────────────── المساعدة ─────────────────────────

@Composable
fun HelpScreen() {
    val p = LocalPal.current
    var q by remember { mutableStateOf("") }
    val hits = remember(q) { if (q.length < 3) emptyList() else Knowledge.search(q, 5) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Field("ابحث بمعرفة شخبط (مثلاً: الضغط والمط، المنظور، تعابير الوجه)", q) { q = it } }
        items(hits) { (d, _) ->
            Card { SelectionContainer { Column { Text(d.title, color = p.accent, fontWeight = FontWeight.Bold); Text("📚 ${d.folder}", color = p.text2, fontSize = 11.sp); Text(d.body.take(1500), color = p.text, fontSize = 13.sp, lineHeight = 20.sp) } } }
        }
        if (q.length < 3) item { Card { SelectionContainer { Text(Makari.HELP, color = p.text, fontSize = 13.sp, lineHeight = 21.sp) } } }
        if (q.length < 3) item {
            Card {
                Column {
                    Title("أقسام المعرفة", "${Knowledge.all().size} درس")
                    Text(Knowledge.all().groupBy { it.folder }.entries.joinToString("\n") { (f, l) -> "• $f: " + l.joinToString("، ") { it.title } }, color = p.text2, fontSize = 12.sp, lineHeight = 19.sp)
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

// ───────────────────────── مركز الأخطاء ─────────────────────────

@Composable
fun ErrorsScreen() {
    val ctx = LocalContext.current
    val mgr = remember { ProductionManager.get(ctx) }
    val p = LocalPal.current
    val list by ErrorCenter.entries.collectAsState()
    var open by remember { mutableStateOf<String?>(null) }
    var pendingJson by remember { mutableStateOf(false) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri != null) runCatching {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write((if (pendingJson) ErrorCenter.toJson(list, APP_VERSION) else ErrorCenter.toText(list, APP_VERSION)).toByteArray()) }
        }.onFailure { ErrorCenter.report("مركز الأخطاء", "تعذر حفظ التقرير", it, ErrorCenter.Severity.WARNING) }
    }
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Card {
                Column {
                    Text("${list.size} سجل • ${ErrorCenter.memory()}", color = p.text2, fontSize = 12.sp)
                    Text(ErrorCenter.device(), color = p.text2, fontSize = 12.sp)
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip("نسخ الكل") { copy(ctx, ErrorCenter.toText(list, APP_VERSION)) }
                        Chip("تنزيل TXT") { pendingJson = false; saver.launch("mersam-errors.txt") }
                        Chip("تنزيل JSON") { pendingJson = true; saver.launch("mersam-errors.json") }
                        Chip("مسح") { ErrorCenter.clear() }
                    }
                }
            }
        }
        if (list.isEmpty()) item { Text("ماكو أخطاء مسجلة.", color = p.text2) }
        items(list.asReversed(), key = { it.id }) { e ->
            Card(onClick = { open = if (open == e.id) null else e.id }) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Pill(e.severity.ar, when (e.severity) { ErrorCenter.Severity.INFO -> p.ok; ErrorCenter.Severity.WARNING -> p.accent; else -> p.bad })
                        Spacer(Modifier.padding(4.dp))
                        Text(e.id, color = p.text2, fontSize = 11.sp)
                    }
                    Text(e.descAr, color = p.text, fontWeight = FontWeight.Bold)
                    Text("${e.section} • ${fmt.format(Date(e.time))}", color = p.text2, fontSize = 11.sp)
                    if (open == e.id) {
                        SelectionContainer { Text(e.details + "\n\nآخر العمليات:\n" + e.trail.joinToString("\n") + "\n\n" + e.memory, color = p.text2, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(8.dp)).background(p.surface2).padding(8.dp)) }
                        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Chip("نسخ") { copy(ctx, ErrorCenter.toText(listOf(e), APP_VERSION)) }
                            e.retry?.let { id -> Chip("إعادة المحاولة") { mgr.retry(id) } }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

private fun copy(ctx: Context, s: String) {
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("mersam", s))
}

// ───────────────────────── حول وحقوق ─────────────────────────

@Composable
fun AboutScreen() {
    val p = LocalPal.current
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card {
                Column {
                    Title("استوديو شخبط — SHAKHBAT STUDIO", "محرك الرسم المعرّب (مبني على VibeToon) • الرسام شخبط • $APP_VERSION")
                    Text("شخبط يرسم داخل المحرك بالفرشاة: سكتش، تلوين، حبر، وتحريك.", color = p.text2, fontSize = 13.sp)
                }
            }
        }
        item {
            Card {
                SelectionContainer {
                    Column {
                        Title("مبني على VibeToon (نسخة معدلة)")
                        Text("Based on VibeToon by hochykvasik (https://github.com/hochykvasik) and wsplrt (https://github.com/wsplrt).\nhttps://github.com/hochykvasik/VibeToon_app\nhttps://github.com/wsplrt/VibeToonPcPort\n\nهذه نسخة معدلة للاستخدام الشخصي غير التجاري حسب رخصة VibeToon Joint License 1.0. الرخصة الأصلية محفوظة بدون تغيير داخل المشروع (LICENSE)، والأجزاء المعدلة موثقة بملف MODIFICATIONS.md.",
                            color = p.text, fontSize = 13.sp, lineHeight = 20.sp)
                    }
                }
            }
        }
        item {
            Card {
                Column {
                    Title("مكتبات وتراخيص")
                    Text("• psd_sdk (Molecular Matters) — BSD 2-Clause\n• أيقونات Lucide — ISC\n• Jetpack Compose وAndroidX — Apache 2.0\n• ZXing — Apache 2.0\n• Kotlin وkotlinx.coroutines — Apache 2.0\n• LLVM libc++ — Apache 2.0 مع استثناءات LLVM\n\nالنصوص الكاملة داخل التطبيق: assets/licenses/THIRD_PARTY_NOTICES.txt", color = p.text2, fontSize = 13.sp, lineHeight = 20.sp)
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

/** معاينة حقيقية مصغرة لكل هوية: خلفية، سطح، نص، وزر بلون التأكيد. */
@Composable
private fun LookSample(l: Look, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val q = paletteOf(l)
    val p = LocalPal.current
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(q.bg).border(if (selected) 2.dp else 1.dp, if (selected) p.accent else p.line, RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(8.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(q.surface).padding(6.dp)) {
            Text(l.name, color = q.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text("نص ثانوي", color = q.text2, fontSize = 10.sp)
            Spacer(Modifier.height(4.dp))
            Spacer(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(q.accent))
        }
        Text(l.ar, color = q.text, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    }
}


/**
 * ربط تلقائي بلمسة: المستخدم يكتب /app ببوت تيليجرام، ينسخ الرمز، والتطبيق يلگاه بالحافظة ويربط
 * سيرفره (سوالف)، وبندق (رسم وتخطيط)، والمجاني (احتياط) بدون ما يكتب عنوان أو مفتاح.
 */
@Composable
fun PairCard(done: () -> Unit) {
    val ctx = LocalContext.current
    val p = LocalPal.current
    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
    val store = remember { ProviderStore.get(ctx) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var ok by remember { mutableStateOf(false) }
    val inClip = remember(busy) { runCatching { clip.getText()?.text.orEmpty() }.getOrDefault("").takeIf { "shakhbat-pair:" in it } }
    fun pair(text: String) {
        busy = true; msg = "يربط…"
        Thread {
            val r = runCatching { store.pairFrom(text) }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                busy = false; ok = r.isSuccess
                msg = r.getOrElse { it.message ?: "فشل الربط" }
                if (r.isSuccess) { runCatching { clip.setText(androidx.compose.ui.text.AnnotatedString("")) }; done() }
            }
        }.start()
    }
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("🔗 اربط تلقائياً", color = p.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("اكتب /app ببوت تيليجرام، المس الرمز حتى ينسخ، وارجع هنا. يربط سيرفرك للسوالف، وبندق للرسم والتخطيط، والمجاني كاحتياط.", color = p.text2, fontSize = 12.sp)
            if (inClip != null && !busy && !ok) Text("لگيت رمز ربط بالحافظة ✅", color = p.ok, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(if (busy) "يربط…" else if (inClip != null) "اربط هسه" else "الصق الرمز واربط", "plug") {
                    if (busy) return@PrimaryButton
                    val t = inClip ?: runCatching { clip.getText()?.text.orEmpty() }.getOrDefault("")
                    if ("shakhbat-pair:" !in t) msg = "ما لگيت رمز بالحافظة. اكتب /app بالبوت وانسخ الرمز" else pair(t)
                }
            }
            if (msg.isNotBlank()) Text(msg, color = if (ok) p.ok else if (busy) p.text2 else p.bad, fontSize = 13.sp)
        }
    }
}
