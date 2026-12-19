package com.shakhbat.openbone

import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.mersam.android.ui.Card
import com.mersam.android.ui.Chip
import com.mersam.android.ui.LIcon
import com.mersam.android.ui.LocalPal
import com.mersam.android.ui.Page
import com.mersam.android.ui.SpinButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/** تسليم مشروع من الغرفة للمحرر الكامل (أو العكس). */
object OpenBoneHandoff {
    @Volatile var pending: Pair<String, ByteArray>? = null
    @Volatile var pendingExample: String? = null
}

/** مجموعات العظام حسب أسمائها (إنكليزي وعربي) — للتحكمات المجمعة. */
internal fun boneGroup(name: String): String {
    val n = name.lowercase()
    fun has(vararg k: String) = k.any { n.contains(it) }
    return when {
        has("eye", "pupil", "brow", "lid", "عين") -> "العيون"
        has("mouth", "jaw", "lip", "teeth", "tongue", "فم") -> "الفم"
        has("head", "neck", "skull", "face", "رأس", "راس") -> "الرأس"
        has("hair", "tail", "ear", "ponytail", "cape", "scarf", "شعر", "ذيل") -> "الشعر والذيل"
        has("arm", "hand", "shoulder", "elbow", "wrist", "finger", "thumb", "sword", "weapon", "يد", "ذراع") -> "الأذرع"
        has("leg", "foot", "thigh", "knee", "shin", "toe", "calf", "ankle", "رجل", "قدم") -> "الأرجل"
        else -> "الجسم"
    }
}
internal val GROUP_ORDER = listOf("الرأس", "العيون", "الفم", "الأذرع", "الأرجل", "الشعر والذيل", "الجسم")

/** حفظ وقراءة إعدادات التحكمات (ملف .controls.json جنب المشروع). */
internal object ControlsIO {
    fun toJson(o: Map<String, BoneStageView.Offset>): String = JSONObject().apply {
        o.forEach { (k, v) -> if (!v.isZero) put(k, JSONObject().put("rotation", v.rotation).put("x", v.x).put("y", v.y).put("scale", v.scale)) }
    }.toString(2)
    fun fromJson(s: String): LinkedHashMap<String, BoneStageView.Offset> {
        val j = JSONObject(s); val out = LinkedHashMap<String, BoneStageView.Offset>()
        j.keys().forEach { k -> val v = j.getJSONObject(k); out[k] = BoneStageView.Offset(v.optDouble("rotation", 0.0), v.optDouble("x", 0.0), v.optDouble("y", 0.0), v.optDouble("scale", 1.0)) }
        return out
    }
}

/**
 * غرفة العظام والتحريك — OpenBone Studio.
 * المشغل الأصلي (Java runtime + OpenBoneView) يرسم المشروع نفسه. هنا: مكتبة الأمثلة، مشاريعك، لوحة لمس
 * (تكبير وتحريك ولف بإصبعين)، الحركات والخط الزمني، مدخلات آلة الحالة، الجلود، تحكمات العظام الحقيقية
 * (جويستك 360 ومنزلقات)، والتصدير للمعرض. التحرير الكامل (مفاتيح، أوزان، شبكات) بالمحرر الأصلي.
 */
@Composable
fun OpenBoneRoom(go: (Page) -> Unit) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val stage = remember { BoneStageView(ctx).apply { rotateEnabled = false } }
    DisposableEffect(Unit) { onDispose { stage.release() } }

    var src by remember { mutableStateOf<OpenBoneLibrary.Source?>(null) }
    var projectFile by remember { mutableStateOf<File?>(null) }
    var anim by remember { mutableStateOf<String?>(null) }
    var useSm by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(true) }
    var speed by remember { mutableFloatStateOf(1f) }
    var time by remember { mutableFloatStateOf(0f) }
    var zoomPct by remember { mutableIntStateOf(100) }
    var rot by remember { mutableFloatStateOf(0f) }
    var full by remember { mutableStateOf(false) }
    var selBone by remember { mutableStateOf<String?>(null) }
    var group by remember { mutableStateOf("الرأس") }
    var joyMode by remember { mutableStateOf("لف 360") }
    var tick by remember { mutableIntStateOf(0) } // يعيد رسم واجهة التحكمات
    var busy by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var askName by remember { mutableStateOf(false) }
    var projects by remember { mutableStateOf(OpenBoneLibrary.projects(ctx)) }
    var confirmDelete by remember { mutableStateOf<File?>(null) }

    stage.onViewChanged = { z, d -> zoomPct = (z * 100).roundToInt(); rot = d }

    fun open(s: OpenBoneLibrary.Source, file: File?) {
        runCatching {
            stage.offsets.clear()
            stage.load(s.bytes, s.images, s.sounds, s.fonts)
            val doc = stage.document!!
            src = s; projectFile = file; selBone = null; time = 0f
            file?.let { f -> File(f.parentFile, f.nameWithoutExtension + ".controls.json").takeIf { it.exists() }?.let { stage.offsets.putAll(ControlsIO.fromJson(it.readText())) } }
            if (doc.stateMachines.isNotEmpty()) { stage.useStateMachine(null); useSm = true; anim = null }
            else { useSm = false; anim = doc.animations.firstOrNull()?.name; anim?.let { stage.play(it, true) } }
            stage.isPlaying = true; playing = true; stage.speed = speed.toDouble()
            stage.resetView(); note = "انفتح: ${s.name}"; tick++
            android.util.Log.i("MERSAM", "openbone open ${s.exampleFile ?: s.name} bones=${stage.instance?.skeleton?.bones?.size} anims=${doc.animations.size} sm=${doc.stateMachines.size}")
        }.onFailure { note = "تعذر الفتح: ${it.message}" }
    }

    LaunchedEffect(Unit) {
        val first = OpenBoneHandoff.pending
        if (first != null) {
            OpenBoneHandoff.pending = null
            val f = OpenBoneLibrary.save(ctx, first.first, first.second); projects = OpenBoneLibrary.projects(ctx)
            open(OpenBoneLibrary.project(ctx, f), f)
        } else if (src == null) open(OpenBoneLibrary.example(ctx, OpenBoneLibrary.examples.first()), null)
    }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val bytes = withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }
                require(bytes.size < 64 shl 20) { "الملف أكبر من 64 م.ب" }
                com.openbone.runtime.data.DocumentLoader.load(bytes) // فحص الصيغة قبل الحفظ
                val name = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "مستورد"
                val f = withContext(Dispatchers.IO) { OpenBoneLibrary.save(ctx, name, bytes) }
                projects = OpenBoneLibrary.projects(ctx); open(OpenBoneLibrary.project(ctx, f), f)
                note = "✓ استوردت ${f.name} (انحفظت نسخة احتياطية لو كان موجود)"
            }.onFailure { note = "الملف مو مشروع OpenBone صالح: ${it.message}" }
        }
    }

    fun saveAs(name: String) {
        val s = src ?: return
        scope.launch {
            runCatching {
                val f = withContext(Dispatchers.IO) {
                    val out = OpenBoneLibrary.saveProject(ctx, name, s.bytes, s.exampleFile)
                    File(out.parentFile, out.nameWithoutExtension + ".controls.json").writeText(ControlsIO.toJson(stage.offsets))
                    out
                }
                projectFile = f; projects = OpenBoneLibrary.projects(ctx); note = "✓ انحفظ المشروع ${f.name} مع التحكمات"
            }.onFailure { note = "تعذر الحفظ: ${it.message}" }
        }
    }

    fun export(fmt: String) {
        val s = src ?: return
        val doc = stage.document ?: return
        val secs = anim?.let { a -> doc.animations.firstOrNull { it.name == a }?.duration() }?.takeIf { it > 0.05 }?.coerceAtMost(20.0) ?: 4.0
        val spec = OpenBoneExport.Spec(anim, useSm, secs, offsets = stage.offsets.mapValues { BoneStageView.Offset(it.value.rotation, it.value.x, it.value.y, it.value.scale) })
        scope.launch {
            busy = "دا أصدّر $fmt…"; note = null
            runCatching {
                val f = withContext(Dispatchers.Default) {
                    val dir = File(ctx.cacheDir, "openbone-export").apply { mkdirs() }
                    val base = (s.name + (anim?.let { "-$it" } ?: "")).replace(Regex("[\\\\/:*?\"<>| ]+"), "_")
                    when (fmt) {
                        "png" -> OpenBoneExport.png(ctx, s, spec, File(dir, "$base.png"))
                        "gif" -> OpenBoneExport.gif(ctx, s, spec, File(dir, "$base.gif"))
                        else -> OpenBoneExport.mp4(ctx, s, spec, File(dir, "$base.mp4"))
                    }
                }
                val mime = when (fmt) { "png" -> "image/png"; "gif" -> "image/gif"; else -> "video/mp4" }
                val kind = when (fmt) { "png" -> "drawing"; "gif" -> "animation"; else -> "video" }
                val phone = withContext(Dispatchers.IO) {
                    com.shakhbat.data.Works.get(ctx).addFile("عظام: ${s.name}", kind, "غرفة العظام والتحريك", f, durationMs = (secs * 1000).toLong(), frames = (secs * 24).toInt())
                    com.shakhbat.sceneui.publishToPhoneGallery(ctx, f, mime)
                }
                note = "✓ انحفظ ${f.name} بمعرض الشخابيط" + if (phone) " وبمعرض الهاتف." else " (معرض الهاتف ما قبل)."
            }.onFailure { note = "فشل التصدير: ${it.message}" }
            busy = null
        }
    }

    fun openInEditor() {
        val s = src ?: return
        if (s.exampleFile != null && projectFile == null) OpenBoneHandoff.pendingExample = s.exampleFile
        else OpenBoneHandoff.pending = s.name to s.bytes
        go(Page.OPENBONE_EDITOR)
    }

    @Composable
    fun StageBox(modifier: Modifier) {
        Box(modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xFF1B1D24)).border(1.dp, p.line, RoundedCornerShape(18.dp))) {
            AndroidView(factory = { (stage.parent as? ViewGroup)?.removeView(stage); stage }, modifier = Modifier.fillMaxSize())
            Row(Modifier.align(Alignment.TopStart).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("$zoomPct٪" + if (rot != 0f) " · ${rot.roundToInt()}°" else "", color = Color.White, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x99000000)).padding(horizontal = 8.dp, vertical = 4.dp))
            }
            Column(Modifier.align(Alignment.TopEnd).padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SpinButton("zoom-in", size = 36.dp, spin = false) { stage.setZoom(stage.zoom * 1.25f) }
                SpinButton("zoom-out", size = 36.dp, spin = false) { stage.setZoom(stage.zoom / 1.25f) }
                SpinButton("scan", size = 36.dp, spin = false) { stage.resetView() }
                SpinButton("crosshair", size = 36.dp, spin = false) { selBone?.let { stage.centerBone(it) } ?: stage.centerCharacter() }
                SpinButton(if (stage.rotateEnabled) "rotate-cw" else "lock", size = 36.dp, spin = false) { stage.rotateEnabled = !stage.rotateEnabled; if (!stage.rotateEnabled) stage.resetRotation(); tick++ }
                SpinButton(if (full) "minimize" else "maximize", size = 36.dp, spin = false) { full = !full }
            }
        }
    }

    if (full) {
        Box(Modifier.fillMaxSize().padding(vertical = 8.dp)) { StageBox(Modifier.fillMaxSize()) }
        return
    }

    val conf = LocalConfiguration.current
    val stageH = (conf.screenHeightDp * 0.42f).coerceIn(240f, 520f).dp
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x3322C55E)), contentAlignment = Alignment.Center) { LIcon("bone", Color(0xFF22C55E), 24.dp) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("غرفة العظام والتحريك", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("OpenBone Studio · ${src?.name ?: "…"}", color = p.text2, fontSize = 12.sp)
            }
        }
        StageBox(Modifier.fillMaxWidth().height(stageH))
        Text("إصبعين: تكبير وتحريك" + (if (stage.rotateEnabled) " ولف (يلتصق كل 15°)" else " · اللف مقفول") + ". إصبع واحد يروح للشخصية (الضغط والسحب يشغّل تفاعلاتها).", color = p.text2, fontSize = 11.sp)
        busy?.let { Text(it, color = p.accent, fontSize = 13.sp) }
        note?.let { Text(it, color = p.text, fontSize = 13.sp) }

        // ───── التشغيل والخط الزمني ─────
        val doc = stage.document
        Card {
            Text("الحركات", color = p.text, fontWeight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (doc != null && doc.stateMachines.isNotEmpty()) Chip("آلة الحالة (تفاعلي)", useSm) { stage.useStateMachine(null); useSm = true; anim = null; tick++ }
                doc?.animations?.forEach { a -> Chip(a.name, !useSm && anim == a.name) { stage.play(a.name, true); anim = a.name; useSm = false; time = 0f; stage.isPlaying = playing } }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpinButton(if (playing) "pause" else "play", size = 40.dp, spin = false) { playing = !playing; stage.isPlaying = playing }
                Text("السرعة ${"%.2f".format(speed)}×", color = p.text2, fontSize = 12.sp)
                Slider(speed, { speed = it; stage.speed = it.toDouble() }, valueRange = 0.1f..2f, modifier = Modifier.weight(1f))
            }
            val dur = anim?.let { a -> doc?.animations?.firstOrNull { it.name == a }?.duration() }?.toFloat() ?: 0f
            if (!useSm && dur > 0f) {
                Text("الخط الزمني ${"%.2f".format(time)} / ${"%.2f".format(dur)} ث (يوقف التشغيل ويروح للحظة)", color = p.text2, fontSize = 12.sp)
                Slider(time, { t -> time = t; playing = false; stage.isPlaying = false; anim?.let { stage.play(it, true) }; stage.advance(t.toDouble()) }, valueRange = 0f..dur)
            }
        }

        // ───── مدخلات آلة الحالة ─────
        val sm = stage.stateMachine
        if (useSm && sm != null && sm.data.inputs.isNotEmpty()) Card {
            Text("مدخلات التفاعل", color = p.text, fontWeight = FontWeight.Bold)
            sm.data.inputs.forEach { inp ->
                val name = inp.name ?: inp.id
                when (inp.type) {
                    "bool" -> Row(verticalAlignment = Alignment.CenterVertically) {
                        var v by remember(name, tick) { mutableStateOf(sm.getInput(name) as? Boolean ?: false) }
                        Text(name, color = p.text, modifier = Modifier.weight(1f)); Switch(v, { v = it; sm.setBool(name, it); stage.invalidate() })
                    }
                    "number" -> {
                        val b = sm.data.bindings.firstOrNull { it.input == inp.id || it.input == name }
                        val lo = (b?.inMin ?: 0.0).toFloat(); val hi = (b?.inMax ?: 100.0).toFloat().let { if (it <= lo) lo + 100f else it }
                        var v by remember(name, tick) { mutableFloatStateOf(((sm.getInput(name) as? Number)?.toFloat() ?: lo).coerceIn(lo, hi)) }
                        Text("$name: ${"%.1f".format(v)}", color = p.text, fontSize = 13.sp)
                        Slider(v, { v = it; sm.setNumber(name, it.toDouble()); stage.invalidate() }, valueRange = lo..hi)
                    }
                    "trigger" -> Chip("⚡ $name") { stage.fire(name) }
                    else -> {
                        var v by remember(name, tick) { mutableStateOf(sm.getInput(name)?.toString() ?: "") }
                        OutlinedTextField(v, { v = it; sm.setString(name, it) }, label = { Text(name) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        // ───── الجلود ─────
        val skins = doc?.skeleton?.skins?.mapNotNull { it.name }?.filter { it != "default" }.orEmpty()
        if (skins.isNotEmpty()) Card {
            Text("الأزياء (Skins)", color = p.text, fontWeight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                skins.forEach { s -> Chip(s) { stage.setSkin(s) } }
            }
        }

        // ───── تحكمات العظام ─────
        val bones = stage.instance?.skeleton?.bones?.map { it.name() }.orEmpty()
        if (bones.isNotEmpty()) Card {
            Text("تحكمات العظام", color = p.text, fontWeight = FontWeight.Bold)
            Text("تنطبق فوق الحركة على العظمة الحقيقية، وتنحفظ ويا المشروع وتطلع بالتصدير.", color = p.text2, fontSize = 11.sp)
            val grouped = bones.groupBy { boneGroup(it) }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GROUP_ORDER.filter { grouped.containsKey(it) }.forEach { g -> Chip("$g (${grouped[g]!!.size})", group == g) { group = g } }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (grouped[group] ?: grouped.values.first()).forEach { b -> Chip(b, selBone == b) { selBone = b } }
            }
            val b = selBone
            if (b != null) {
                    val o = stage.offsets.getOrPut(b) { BoneStageView.Offset() }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Joystick(joyMode, o, onChange = { stage.invalidate(); tick++ })
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("لف 360", "تحريك").forEach { m -> Chip(m, joyMode == m) { joyMode = m } } }
                        Text("دوران ${o.rotation.roundToInt()}°", color = p.text2, fontSize = 12.sp)
                        Slider(o.rotation.toFloat(), { o.rotation = it.toDouble(); stage.invalidate(); tick++ }, valueRange = -180f..180f)
                        Text("حجم ${"%.2f".format(o.scale)}×", color = p.text2, fontSize = 12.sp)
                        Slider(o.scale.toFloat(), { o.scale = it.toDouble(); stage.invalidate(); tick++ }, valueRange = 0.3f..2.5f)
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("↺ صفّر العظمة") { stage.offsets.remove(b); stage.invalidate(); tick++ }
                    Chip("↺ صفّر الكل") { stage.offsets.clear(); stage.invalidate(); tick++ }
                    Chip("⌖ ركّز عليها") { stage.centerBone(b) }
                }
            }
        }

        // ───── المشروع والتصدير ─────
        Card {
            Text("المشروع", color = p.text, fontWeight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("💾 حفظ كمشروع") { askName = true }
                Chip("📂 استيراد .obone") { importer.launch("*/*") }
                Chip("✏️ افتح بالمحرر الكامل") { openInEditor() }
                Chip("↗ مشاركة الملف") {
                    src?.let { s -> runCatching { val f = File(ctx.cacheDir, "${s.name}.obone").apply { writeBytes(s.bytes) }; com.shakhbat.ui.shareFile(ctx, f, "application/json") } }
                }
            }
            Text("الحفظ بالمعرض", color = p.text, fontWeight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("🖼 صورة PNG") { if (busy == null) export("png") }
                Chip("🎞 GIF متحرك") { if (busy == null) export("gif") }
                Chip("🎬 فيديو MP4") { if (busy == null) export("mp4") }
            }
        }

        // ───── المكتبة ─────
        Card {
            Text("أمثلة OpenBone (${OpenBoneLibrary.examples.size})", color = p.text, fontWeight = FontWeight.Bold)
            OpenBoneLibrary.examples.forEach { e ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { open(OpenBoneLibrary.example(ctx, e), null) }.padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    LIcon("bone", if (src?.exampleFile == e.file && projectFile == null) p.accent else p.text2, 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${e.ar} · ${e.en}", color = p.text, fontSize = 14.sp)
                        Text(e.about, color = p.text2, fontSize = 11.sp)
                    }
                }
            }
        }
        if (projects.isNotEmpty()) Card {
            Text("مشاريعي (${projects.size})", color = p.text, fontWeight = FontWeight.Bold)
            projects.forEach { f ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(f.name, color = if (projectFile == f) p.accent else p.text, fontSize = 14.sp, modifier = Modifier.weight(1f).clickable { open(OpenBoneLibrary.project(ctx, f), f) }.padding(vertical = 6.dp))
                    SpinButton("trash-2", size = 34.dp, spin = false) { confirmDelete = f }
                }
            }
        }
        Spacer(Modifier.height(140.dp))
    }

    if (askName) {
        var name by remember { mutableStateOf(projectFile?.nameWithoutExtension ?: (src?.name ?: "مشروعي")) }
        AlertDialog(onDismissRequest = { askName = false }, title = { Text("اسم المشروع") },
            text = { Column { OutlinedTextField(name, { name = it }, singleLine = true); if (OpenBoneLibrary.projects(ctx).any { it.nameWithoutExtension == name.trim() }) Text("موجود مشروع بنفس الاسم: راح ينكتب فوقه بعد ما تنحفظ نسخة احتياطية منه.", fontSize = 12.sp, color = Color(0xFFF59E0B)) } },
            confirmButton = { TextButton({ askName = false; saveAs(name) }) { Text("حفظ") } },
            dismissButton = { TextButton({ askName = false }) { Text("إلغاء") } })
    }
    confirmDelete?.let { f ->
        AlertDialog(onDismissRequest = { confirmDelete = null }, title = { Text("حذف ${f.name}؟") },
            text = { Text("تنحفظ نسخة احتياطية بمجلد النسخ قبل الحذف.") },
            confirmButton = { TextButton({ OpenBoneLibrary.delete(ctx, f); projects = OpenBoneLibrary.projects(ctx); if (projectFile == f) projectFile = null; confirmDelete = null }) { Text("حذف") } },
            dismissButton = { TextButton({ confirmDelete = null }) { Text("إلغاء") } })
    }
}

/** جويستك 360: «لف 360» = اتجاه المقبض يصير دوران العظمة، «تحريك» = المقبض يزيح العظمة (±80 وحدة). */
@Composable
private fun Joystick(mode: String, o: BoneStageView.Offset, onChange: () -> Unit) {
    val p = LocalPal.current
    var knob by remember(mode) { mutableStateOf(Offset.Zero) }
    Box(Modifier.size(120.dp).clip(CircleShape).background(p.surface2)) {
        Canvas(Modifier.fillMaxSize().pointerJoy { pos, size ->
            val c = Offset(size / 2f, size / 2f); val d = pos - c
            val r = size / 2f; val len = hypot(d.x, d.y)
            val k = if (len > r) d * (r / len) else d
            knob = k
            if (mode == "تحريك") { o.x = (k.x / r * 80f).toDouble(); o.y = (-k.y / r * 80f).toDouble() }
            else if (len > r * 0.2f) o.rotation = Math.toDegrees(atan2(-k.y, k.x).toDouble())
            onChange()
        }) {
            val r = size.minDimension / 2f
            drawCircle(p.line, r - 2f, style = Stroke(2f))
            drawLine(p.line, Offset(center.x, 4f), Offset(center.x, size.height - 4f), 1f)
            drawLine(p.line, Offset(4f, center.y), Offset(size.width - 4f, center.y), 1f)
            val k = if (knob == Offset.Zero && mode == "لف 360" && o.rotation != 0.0) {
                val a = Math.toRadians(o.rotation); Offset((kotlin.math.cos(a) * r * 0.7).toFloat(), (-kotlin.math.sin(a) * r * 0.7).toFloat())
            } else knob
            drawCircle(p.accent, 18f, center + k)
        }
    }
}

private fun Modifier.pointerJoy(onMove: (Offset, Float) -> Unit): Modifier = this.then(
    Modifier.pointerInput(Unit) {
        detectDragGestures(onDragStart = { onMove(it, size.width.toFloat()) }) { ch, _ -> ch.consume(); onMove(ch.position, size.width.toFloat()) }
    }
)
