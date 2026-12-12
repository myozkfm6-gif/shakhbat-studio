package com.mersam.android.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import com.mersam.android.ai.Kind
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
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedThumbColor = Mersam.Ink, checkedTrackColor = p.accent))
    }
}

// ───────────────────────── المزودون ─────────────────────────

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
    val list = remember(tick) { store.providers }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card {
                Column {
                    ToggleRow("الاتصال بمزودي الذكاء", "اختياري. بدونه أدومي يشتغل كامل بمعرفته المحلية. لما يتفعل، القصة والمحادثة تنرسل للمزود الي تختاره.", store.enabled) { store.setEnabled(it); tick++ }
                    Text("المفاتيح تنشفر بمفتاح داخل Android Keystore، وما تنعرض كاملة، وما تنكتب بالسجلات.", color = p.text2, fontSize = 12.sp)
                }
            }
        }
        items(list, key = { it.id + tick }) { pr ->
            Card {
                Column {
                    Text(pr.name, color = p.text, fontWeight = FontWeight.Bold)
                    Text("${pr.kind.ar} • ${pr.model} • ${pr.modelType}", color = p.text2, fontSize = 12.sp)
                    Text("المفتاح: ${store.masked(pr)} • الحالة: ${pr.status}", color = p.text2, fontSize = 12.sp)
                    val roles = store.roles.filterValues { it == pr.id }.keys
                    if (roles.isNotEmpty()) Text("الأدوار: " + roles.joinToString("، ") { it.ar }, color = p.accent, fontSize = 12.sp)
                    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip("اختبار الاتصال") {
                            scope.launch {
                                val r = withContext(Dispatchers.IO) { runCatching { store.test(pr) }.getOrElse { "فشل: ${it.message}" } }
                                if (r.startsWith("فشل")) ErrorCenter.report("المزودون", "فشل اختبار الاتصال بـ ${pr.name}", RuntimeException(r), ErrorCenter.Severity.WARNING)
                                tick++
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderEditor(old: Provider?, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { ProviderStore.get(ctx) }
    val p = LocalPal.current
    var kind by remember { mutableStateOf(old?.kind ?: Kind.OPENROUTER) }
    var name by remember { mutableStateOf(old?.name ?: kind.ar) }
    var url by remember { mutableStateOf(old?.baseUrl ?: kind.baseUrl) }
    var model by remember { mutableStateOf(old?.model ?: kind.model) }
    var key by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(old?.modelType ?: "chat") }
    var err by remember { mutableStateOf<String?>(null) }
    androidx.compose.material3.AlertDialog(onDismissRequest = onDone, containerColor = p.surface,
        title = { Text(if (old == null) "مزود جديد" else "تعديل ${old.name}", color = p.text) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Kind.entries.forEach { k -> Chip(k.ar, selected = k == kind) { kind = k; if (old == null) { name = k.ar; url = k.baseUrl; model = k.model } } }
                    }
                }
                item { Field("الاسم", name) { name = it } }
                item { Field("عنوان الخدمة (Base URL)", url) { url = it } }
                item { Field("معرّف النموذج (Model ID)", model) { model = it } }
                item { Field(if (old?.hasKey == true) "مفتاح API (اتركه فارغاً للإبقاء على الحالي)" else "مفتاح API", key, secret = true) { key = it } }
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("chat" to "نصوص", "vision" to "صور ورؤية", "audio" to "صوت", "tools" to "أدوات").forEach { (k, a) -> Chip(a, selected = type == k) { type = k } }
                    }
                }
                err?.let { item { Text(it, color = p.bad) } }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton({
                runCatching {
                    require(url.startsWith("https://") || url.startsWith("http://127.0.0.1") || url.startsWith("http://localhost")) { "العنوان لازم يبدأ بـ https:// (أو 127.0.0.1 للنماذج المحلية)" }
                    require(model.isNotBlank()) { "اكتب معرّف النموذج" }
                    if (kind.needsKey && old?.hasKey != true) require(key.isNotBlank()) { "هذا المزود يحتاج مفتاح API" }
                    val caps = when (type) { "vision" -> setOf("chat", "vision"); "tools" -> setOf("chat", "tools"); "audio" -> setOf("audio"); else -> setOf("chat") }
                    store.upsert(Provider(old?.id ?: ("p" + System.currentTimeMillis()), kind, name.ifBlank { kind.ar }, url.trim().trimEnd('/'), model.trim(), caps, old?.keyEnc, modelType = type), key.trim().ifBlank { null })
                    if (store.roles[Role.DEFAULT] == null) store.providers.lastOrNull()?.let { store.setRole(Role.DEFAULT, it.id) }
                }.onSuccess { onDone() }.onFailure { err = it.message }
            }) { Text("حفظ", color = p.accent) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onDone) { Text("إلغاء", color = p.text) } })
}

// ───────────────────────── الإعدادات ─────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onTheme: (Boolean) -> Unit, onUx: (Ux) -> Unit, onTabs: (List<Page>) -> Unit, tabs: List<Page>) {
    val ctx = LocalContext.current
    val mgr = remember { ProductionManager.get(ctx) }
    val s = mgr.settings
    val p = LocalPal.current
    val ux = LocalUx.current
    var dark by remember { mutableStateOf(s.darkTheme) }
    var confirm by remember { mutableStateOf(false) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card {
                Column {
                    ToggleRow("الوضع الليلي", null, dark) { dark = it; onTheme(it) }
                    ToggleRow("اهتزاز خفيف عند اللمس", null, ux.haptics) { onUx(ux.copy(haptics = it)) }
                    ToggleRow("تخفيف الحركة", "الحركات تبقى، بس أسرع وأهدى (ما تنطفي كلياً).", ux.reduceMotion) { onUx(ux.copy(reduceMotion = it)) }
                }
            }
        }
        item {
            Card {
                Column {
                    Title("شريط التنقل", "اختار لحد 5 أقسام تظهر بالأسفل.")
                    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Page.entries.forEach { pg -> Chip(pg.ar, selected = pg in tabs) { val n = if (pg in tabs) tabs - pg else (tabs + pg).takeLast(5); if (n.isNotEmpty()) onTabs(n) } }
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
        item { Field("ابحث بمعرفة أدومي (مثلاً: الضغط والمط، المنظور، تعابير الوجه)", q) { q = it } }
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
                    Title("استوديو شخبط — SHAKHBAT STUDIO", "واجهة ڤيلرو • محرك الرسم المعرّب (مبني على VibeToon) • الرسام أدومي • $APP_VERSION")
                    Text("أدومي يرسم داخل المحرك بالفرشاة: سكتش، تلوين، حبر، وتحريك.", color = p.text2, fontSize = 13.sp)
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
