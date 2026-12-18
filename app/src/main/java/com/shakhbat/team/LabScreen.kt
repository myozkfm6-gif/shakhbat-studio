package com.shakhbat.team

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mersam.android.ai.ProviderStore
import com.mersam.android.diag.ErrorCenter
import com.mersam.android.ui.Card
import com.mersam.android.ui.Chip
import com.mersam.android.ui.LIcon
import com.mersam.android.ui.LocalPal
import com.mersam.android.ui.PrimaryButton
import com.mersam.util.JObj
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** متخصص أو أداة بسجل السيرفر. status: active / substitute / blocked / reference. */
data class LabItem(val id: String, val name: String, val status: String, val cls: String, val why: String, val group: String, val ref: String, val lastRun: String = "")

/** دليل أسلوب مختصر للعرض. */
data class LabStyle(val id: String, val name: String, val lineColor: String, val lineSize: Int, val palette: List<String>)

private fun hex(s: String): Color = runCatching { Color(android.graphics.Color.parseColor(if (s.startsWith("#")) s else "#$s")) }.getOrDefault(Color.Gray)

private val STATUS = mapOf(
    "active" to (0xFF16A34A to "شغال"), "substitute" to (0xFFCA8A04 to "بديل خفيف شغال"),
    "blocked" to (0xFFDC2626 to "متوقف"), "reference" to (0xFF6B7280 to "مرجع بس"),
)
/** أساليب تحويل الصورة/الفيديو (نفس أسماء السيرفر studio.PHOTO_MODES). */
val LAB_MODES = linkedMapOf("cartoon" to "كرتون ملون", "lineart" to "خطوط حبر", "sketch" to "سكتش رصاص")
private val GROUPS = listOf("studio" to "أدوات الاستوديو", "vision" to "الرؤية", "memory" to "الذاكرة", "audio" to "الصوت", "engineering" to "الهندسة")

fun parseLab(o: JObj): Pair<List<LabItem>, String> {
    val items = o.objs("specialists").map {
        val lr = it.obj("last_run")
        LabItem(it.str("id"), it.str("name"), it.str("status"), it.str("class"), it.str("why"), it.str("group"), it.str("ref"),
            lr?.let { r -> (if (r.bool("ok")) "آخر تشغيل نجح" else "آخر تشغيل فشل") + " • ${r.int("ms")} م.ث" + " • ${r.int("count")} مرة" } ?: "")
    }
    val r = o.obj("resources")
    val res = r?.let { "رام متاحة ${it.int("mem_available_mb")} من ${it.int("mem_total_mb")} م.ب • معالجات ${it.int("cpus")} • الحمل ${it.list("load").firstOrNull() ?: "?"}" } ?: ""
    return items to res
}

fun parseStyle(o: JObj): LabStyle {
    val ln = o.obj("line")
    return LabStyle(o.str("id"), o.str("name"), ln?.str("color") ?: "#1A1A1A", ln?.int("size") ?: 4, o.objs("palette").map { it.str("hex") })
}

/**
 * مختبر المتخصصين: شنو يشتغل فعلاً على سيرفرك وشنو متوقف وليش (بدون ادعاء)، وأدوات الاستوديو:
 * صورة ← كرتون بطبقات، فيديو حركة ← هيكل، ودليل أسلوب الحلقة المرجعية. نتيجة الصورة والفيديو تنفتح باللوحة كطبقات تنعدل.
 */
@Composable
fun LabScreen(onOpenStudio: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val client = remember { ProviderStore.get(ctx).teamClient() }
    var items by remember { mutableStateOf<List<LabItem>>(emptyList()) }
    var res by remember { mutableStateOf("") }
    var style by remember { mutableStateOf<LabStyle?>(null) }
    var useStyle by remember { mutableStateOf(TeamPrefs.style(ctx).isNotBlank()) }
    var busy by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val tests = remember { mutableStateMapOf<String, String>() }
    var mode by remember { mutableStateOf("cartoon") }

    fun reload() {
        val tc = client ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { parseLab(tc.specialists()) to parseStyle(tc.style("episode_ref")) } }
                .onSuccess { (lab, st) -> items = lab.first; res = lab.second; style = st; error = null }
                .onFailure { error = it.message ?: "تعذر الاتصال بخادم الوكلاء" }
        }
    }
    LaunchedEffect(Unit) { reload() }

    fun upload(kind: String, uri: android.net.Uri?) {
        val tc = client ?: return
        if (uri == null) return
        scope.launch {
            busy = when (kind) { "photo" -> "دا أحول الصورة (${LAB_MODES[mode]})…"; "anim" -> "دا أحول الفيديو لتحريك إطار بإطار (${LAB_MODES[mode]})… ياخذ دقيقة أو دقيقتين"; else -> "دا أطلع هيكل الحركة من الفيديو…" }; note = null
            runCatching {
                withContext(Dispatchers.IO) {
                    val limit = if (kind == "photo") 15L shl 20 else 17L shl 20
                    val bytes = ctx.contentResolver.openInputStream(uri)?.use { s -> s.readNBytesCompat(limit + 1) } ?: error("ما انقرى الملف")
                    require(bytes.size <= limit) { "الملف أكبر من ${limit shr 20} م.ب" }
                    when (kind) { "photo" -> tc.photoCartoon(bytes, mode = mode); "anim" -> tc.videoCartoon(bytes, mode = mode); else -> tc.pose(bytes) }
                }
            }.onSuccess { r ->
                val job = r.str("job_id")
                val title = when (kind) { "photo" -> "صورة ← ${LAB_MODES[mode]}"; "anim" -> "فيديو ← تحريك (${LAB_MODES[mode]})"; else -> "فيديو ← هيكل حركة" }
                com.shakhbat.app.ArtistSession.get(ctx, "studio").sendTeamJob(job, title)
                note = if (kind == "anim") "✓ ${r.int("frames")} إطار بطبقات (${r.list("layers").joinToString("، ")}). انضافت للوحة شخبط؛ كل إطار ينعدل."
                else if (kind == "photo") {
                    val st = r.obj("stats")
                    "✓ تحولت: ${r.list("actions").size} أمر رسم على ${st?.list("layers")?.size ?: 0} طبقات، بنفس أبعاد الصورة. انضافت للوحة شخبط."
                } else "✓ ${r.list("frames").size} وضعية من ${r.int("frames_checked")} إطار انفحص. انضاف الهيكل للوحة كطبقات لكل عضو."
            }.onFailure { e ->
                ErrorCenter.report("مختبر المتخصصين", kind, e, ErrorCenter.Severity.WARNING)
                note = "⚠️ " + ErrorCenter.mask(e.message ?: e.javaClass.simpleName)
            }
            busy = null
        }
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { upload("photo", it) }
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { upload("video", it) }
    val pickAnim = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { upload("anim", it) }

    LabContent(
        connected = client != null, items = items, resources = res, style = style, useStyle = useStyle, busy = busy, note = note, error = error, tests = tests,
        onPhoto = { pickPhoto.launch("image/*") }, onVideo = { pickVideo.launch("video/*") }, onOpenStudio = onOpenStudio, onReload = { reload() },
        onUseStyle = { on -> useStyle = on; TeamPrefs.setStyle(ctx, if (on) "episode_ref" else "")
            client?.let { tc -> scope.launch { runCatching { withContext(Dispatchers.IO) { tc.setStyle(TeamPrefs.project(ctx), if (on) "episode_ref" else null) } } } } },
        onTest = { id ->
            val tc = client
            if (tc != null) scope.launch {
                tests[id] = "…"
                tests[id] = runCatching { withContext(Dispatchers.IO) { tc.testSpecialist(id) } }
                    .map { "${it.str("result")}: ${it.str("detail")}" + (it.numOrNull("ms")?.let { ms -> " (${ms.toInt()} م.ث)" } ?: "") }
                    .getOrElse { "تعذر: ${it.message}" }
                reload()
            }
        },
        mode = mode, onMode = { mode = it }, onVideoAnim = { pickAnim.launch("video/*") },
    )
}

private fun java.io.InputStream.readNBytesCompat(max: Long): ByteArray {
    val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(64 * 1024); var total = 0L
    while (true) { val n = read(buf); if (n < 0) break; out.write(buf, 0, n); total += n; if (total >= max) break }
    return out.toByteArray()
}

/** محتوى الصفحة بدون اتصال (حتى ينفحص بلقطة شاشة). */
@Composable
fun LabContent(
    connected: Boolean, items: List<LabItem>, resources: String, style: LabStyle?, useStyle: Boolean, busy: String?, note: String?, error: String?,
    tests: Map<String, String>, onPhoto: () -> Unit, onVideo: () -> Unit, onOpenStudio: () -> Unit, onReload: () -> Unit,
    onUseStyle: (Boolean) -> Unit, onTest: (String) -> Unit,
    mode: String = "cartoon", onMode: (String) -> Unit = {}, onVideoAnim: () -> Unit = {},
) {
    val p = LocalPal.current
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card {
                Column {
                    Text("مختبر المتخصصين", color = p.text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("شنو يشتغل فعلاً على سيرفرك وشنو متوقف وليش. النتائج تنفتح باللوحة كطبقات تكدر تعدلها.", color = p.text2, fontSize = 12.sp)
                    if (resources.isNotBlank()) Text(resources, color = p.text2, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                    if (!connected) Text("سيرفرك مو مربوط. اربطه من «النماذج والاتصال» أو من البوت بأمر /app.", color = p.bad, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                    error?.let { Text("⚠️ $it", color = p.bad, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                ToolTile("image-plus", "صورة ← كرتون", "نفس الشكل والأبعاد، طبقات تنعدل", connected && busy == null, Modifier.weight(1f), onPhoto)
                ToolTile("video", "فيديو ← هيكل حركة", "مفاصل لكل إطار، عظام تنعدل", connected && busy == null, Modifier.weight(1f), onVideo)
            }
        }
        item {
            Card {
                Column {
                    Text("فيديو مرجعي ← تحريك", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("فيديو مصور أو منزل من النت: ينقرا ويتحلل ويترسم مثله إطار بإطار بالأسلوب الي تختاره (للبكسل استعمل استوديو البكسل).", color = p.text2, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                        LAB_MODES.forEach { (k, v) -> Chip(v, selected = mode == k) { onMode(k) } }
                    }
                    PrimaryButton("اختار فيديو وحوله", "video", enabled = connected && busy == null) { onVideoAnim() }
                }
            }
        }
        if (busy != null || note != null) item {
            Card {
                Column {
                    Text(busy ?: note.orEmpty(), color = if (note?.startsWith("⚠️") == true) p.bad else p.text, fontSize = 13.sp)
                    if (busy == null && note?.startsWith("✓") == true) PrimaryButton("افتح اللوحة", "pen-tool", Modifier.padding(top = 8.dp)) { onOpenStudio() }
                }
            }
        }
        style?.let { st ->
            item {
                Card {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LIcon("palette", p.accent, 20.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("دليل الأسلوب: ${st.name}", color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        }
                        Text("مقاس من الحلقة نفسها: الخط \u2066${st.lineColor}\u2069 بحجم ${st.lineSize}، ألوان مطفية، ظل مسطح.", color = p.text2, fontSize = 12.sp)
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.size(22.dp).clip(CircleShape).background(hex(st.lineColor)))
                            st.palette.take(12).forEach { Box(Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)).background(hex(it)).border(1.dp, p.line, RoundedCornerShape(5.dp))) }
                        }
                        Row(Modifier.padding(top = 10.dp).clip(RoundedCornerShape(10.dp)).clickable { onUseStyle(!useStyle) }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(20.dp).clip(RoundedCornerShape(5.dp)).background(if (useStyle) p.accent else p.surface2), contentAlignment = Alignment.Center) {
                                if (useStyle) LIcon("check", Color.White, 14.dp)
                            }
                            Spacer(Modifier.width(8.dp))
                            Text("ارسم بهذا الأسلوب (الفريق يلتزم بيه)", color = p.text, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
        GROUPS.forEach { (g, title) ->
            val rows = items.filter { it.group == g }
            if (rows.isNotEmpty()) {
                item { Text(title, color = p.text2, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, start = 4.dp)) }
                items(rows, key = { it.id }) { s -> SpecialistRow(s, tests[s.id], onTest) }
            }
        }
        item { Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) { Text("تحديث", color = p.accent, fontSize = 13.sp, modifier = Modifier.clickable { onReload() }.padding(8.dp)) } }
    }
}

@Composable
private fun ToolTile(icon: String, title: String, sub: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPal.current
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(16.dp))
            .clickable(enabled = enabled) { onClick() }.padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(p.accent.copy(alpha = if (enabled) 0.18f else 0.06f)), contentAlignment = Alignment.Center) {
            LIcon(icon, if (enabled) p.accent else p.text2, 24.dp)
        }
        Spacer(Modifier.height(8.dp))
        Text(title, color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Text(sub, color = p.text2, fontSize = 11.sp)
    }
}

@Composable
private fun SpecialistRow(s: LabItem, test: String?, onTest: (String) -> Unit) {
    val p = LocalPal.current
    val (col, label) = STATUS[s.status] ?: (0xFF6B7280 to s.status)
    var open by remember { mutableStateOf(false) }
    Card(onClick = { open = !open }) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(Color(col)))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.name, color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(listOf(label, s.cls, s.ref).filter { it.isNotBlank() }.joinToString(" • "), color = p.text2, fontSize = 11.sp)
                }
                if (s.status == "active" || s.status == "substitute") {
                    Text("فحص", color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onTest(s.id) }.padding(horizontal = 10.dp, vertical = 6.dp))
                }
            }
            if (open && s.why.isNotBlank()) Text(s.why, color = p.text2, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            if (s.lastRun.isNotBlank()) Text(s.lastRun, color = p.text2, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            test?.let { Text(it, color = if (it.startsWith("PASS")) p.ok else if (it == "…") p.text2 else p.bad, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
        }
    }
}
