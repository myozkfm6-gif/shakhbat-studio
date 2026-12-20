package com.shakhbat.synfig

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mersam.android.ui.Card
import com.mersam.android.ui.Chip
import com.mersam.android.ui.LocalPal
import com.mersam.android.ui.Page
import com.mersam.android.ui.Title
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** مشاهد أمثلة Synfig المضمّنة (synfig-core/examples، GPL-3.0). */
data class SynfigSample(val asset: String, val title: String)

val SYNFIG_SAMPLES = listOf(
    SynfigSample("characters/synfig/walk.sifz", "مشي بسيط"),
    SynfigSample("characters/synfig/stickman.sifz", "رجل العصا"),
    SynfigSample("characters/synfig/prologue_kid.sifz", "الطفل"),
    SynfigSample("characters/synfig/prologue_kid_dance.sifz", "الطفل يرقص"),
    SynfigSample("characters/synfig/eye.sifz", "العين"),
    SynfigSample("characters/synfig/eyes.sifz", "العيون"),
    SynfigSample("characters/synfig/headmo.sifz", "الرأس"),
    SynfigSample("characters/synfig/star.sifz", "النجمة"),
    SynfigSample("characters/synfig/candy.sifz", "الحلوى"),
    SynfigSample("characters/synfig/preambletaffy.sifz", "حلوى التافي"),
    SynfigSample("characters/synfig/macwolfen.sifz", "ماك وولفن"),
    SynfigSample("characters/synfig/japan.sifz", "اليابان"),
    SynfigSample("characters/synfig/pirates.sifz", "القراصنة"),
)

private const val PREVIEW_W = 480

/**
 * غرفة سينفيغ: نواة Synfig الأصلية ووحداتها على الهاتف. تفتح ملفات .sif/.sifz/.sfg، ترسم أي إطار بمحرك Synfig،
 * تشغّل الحركة، تعرض الطبقات (تشغيل/إطفاء) وتعدّل خصائصها الثابتة، تحفظ بصيغة Synfig وتصدّر بأهدافه (GIF، PNG، ورقة رسوم، SVG...).
 * محرر Synfig Studio (واجهة GTK) ما ينبني للأندرويد؛ هاي الغرفة واجهة لمس جديدة فوق نفس النواة.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SynfigRoom(go: (Page) -> Unit) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val lock = remember { Mutex() }
    var status by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var doc by remember { mutableStateOf<SynfigDoc?>(null) }
    var title by remember { mutableStateOf("") }
    var time by remember { mutableDoubleStateOf(0.0) }
    var playing by remember { mutableStateOf(false) }
    var frame by remember { mutableStateOf<Bitmap?>(null) }
    var renderMs by remember { mutableIntStateOf(0) }
    var version by remember { mutableIntStateOf(0) } // يتغير كل ما تعدّلت طبقة أو خاصية
    var openLayer by remember { mutableIntStateOf(-1) }
    var busy by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val e = withContext(Dispatchers.IO) { SynfigNative.start(ctx) }
        status = if (e.isEmpty()) "سينفيغ جاهز: ${SynfigNative.moduleCount()} وحدة، أهداف الإخراج: ${SynfigNative.targets().split(',').size}" else null
        if (e.isNotEmpty()) error = e
    }
    // الإغلاق بخيط خلفي وبعد ما يخلص أي رسم شغال (ما نحرر مشهد والمحرك يرسمه، وما نعلّك الواجهة)
    fun closeLater(d: SynfigDoc?) { if (d != null) kotlin.concurrent.thread(name = "synfig-close") { kotlinx.coroutines.runBlocking { lock.withLock { d.close() } } } }
    DisposableEffect(Unit) { onDispose { closeLater(doc) } }

    fun openFile(f: File, name: String) {
        scope.launch {
            busy = "أفتح «$name»…"
            val r = withContext(Dispatchers.IO) {
                lock.withLock { runCatching { SynfigNative.start(ctx).takeIf { it.isNotEmpty() }?.let { error(it) }; SynfigDoc.open(f) } }
            }
            busy = null
            r.onSuccess { d -> closeLater(doc); doc = d; title = name; time = d.begin; openLayer = -1; playing = false; version++; error = null }
                .onFailure { error = "تعذّر الفتح: ${it.message}" }
        }
    }
    fun openAsset(s: SynfigSample) {
        val dir = File(ctx.filesDir, "synfig/samples").apply { mkdirs() }
        val f = File(dir, s.asset.substringAfterLast('/'))
        runCatching { if (!f.exists()) ctx.assets.open(s.asset).use { i -> f.outputStream().use { i.copyTo(it) } } }
            .onSuccess { openFile(f, s.title) }.onFailure { error = "ما لگيت ${s.asset}" }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "مشهد.sifz"
        val dir = File(ctx.filesDir, "synfig/projects").apply { mkdirs() }
        val ext = name.substringAfterLast('.', "sifz").lowercase().let { if (it in setOf("sif", "sifz", "sfg")) it else "sifz" }
        val f = File(dir, name.substringBeforeLast('.').replace(Regex("[^\\p{L}\\p{N}_-]"), "_") + ".$ext")
        runCatching { ctx.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } } }
            .onSuccess { openFile(f, name) }.onFailure { error = it.message }
    }

    // الرسم: خيط رسم واحد لكل مستند. يرسم آخر زمن مطلوب فقط (conflate) فما تتكدس الإطارات حتى لو المحرك أبطأ من التشغيل،
    // ونفس الذاكرة المباشرة تنعاد كل إطار، والواجهة ما تنتظر المحرك أبداً.
    LaunchedEffect(doc, version) {
        val d = doc ?: return@LaunchedEffect
        val w = PREVIEW_W
        val h = (w * d.height.toDouble() / d.width.coerceAtLeast(1)).toInt().coerceIn(120, 960)
        val buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        snapshotFlow { time }.conflate().collect { t ->
            val bmp = withContext(Dispatchers.Default) {
                lock.withLock {
                    if (d.closed) return@withLock null
                    val t0 = System.nanoTime()
                    buf.clear()
                    val ok = SynfigNative.render(d.handle, t, buf, w, h)
                    renderMs = ((System.nanoTime() - t0) / 1_000_000).toInt()
                    if (!ok) null else Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { buf.rewind(); it.copyPixelsFromBuffer(buf) }
                }
            }
            if (bmp != null) frame = bmp else if (!d.closed) { playing = false; error = "فشل الرسم: ${SynfigNative.lastError()}" }
        }
    }
    // التشغيل: الزمن يتقدم بسرعة المشهد الحقيقية، والرسم ياخذ آخر زمن متوفر (يقفز إطارات إذا الجهاز أبطأ بدل ما يعلّك)
    LaunchedEffect(playing, doc) {
        val d = doc ?: return@LaunchedEffect
        var last = System.nanoTime()
        while (playing) {
            delay((1000.0 / d.fps).toLong().coerceAtLeast(16))
            val now = System.nanoTime(); val dt = (now - last) / 1e9; last = now
            time = if (time + dt > d.end) d.begin else time + dt
        }
    }

    fun export(target: String, ext: String, single: Boolean, mime: String) {
        val d = doc ?: return
        scope.launch {
            busy = "أصدّر بهدف «$target» من محرك سينفيغ…"
            val out = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "synfig_export").apply { mkdirs() }
            val f = File(out, d.file.nameWithoutExtension + "_" + System.currentTimeMillis() / 1000 + ".$ext")
            val ok = withContext(Dispatchers.IO) {
                lock.withLock { SynfigNative.exportTo(d.handle, target, f.absolutePath, d.width.coerceAtMost(960), (d.height * d.width.coerceAtMost(960) / d.width.coerceAtLeast(1)), single, time) }
            }
            busy = null
            if (ok && f.exists() && f.length() > 0) {
                val kind = if (ext == "gif") "animation" else "drawing"
                withContext(Dispatchers.IO) {
                    com.shakhbat.data.Works.get(ctx).addFile("سينفيغ: $title", kind, "غرفة سينفيغ", f, durationMs = (d.duration * 1000).toLong(), frames = (d.duration * d.fps).toInt())
                    publishImage(ctx, f, mime)
                }
                status = "انحفظ ${f.name} (${f.length() / 1024} ك.ب) بمعرض الشخابيط ومعرض الهاتف."
            } else error = "فشل التصدير: ${SynfigNative.lastError()}"
        }
    }
    fun saveDoc() {
        val d = doc ?: return
        scope.launch {
            val dir = File(ctx.filesDir, "synfig/projects").apply { mkdirs() }
            val f = File(dir, d.file.nameWithoutExtension + ".sifz")
            val ok = withContext(Dispatchers.IO) { lock.withLock { SynfigNative.save(d.handle, f.absolutePath) } }
            if (ok) status = "انحفظ المشروع بصيغة سينفيغ: ${f.name}" else error = "فشل الحفظ: ${SynfigNative.lastError()}"
        }
    }

    // بعد فتح مشهد ننزل لبطاقته حتى تبين المعاينة وأزرار التشغيل والتصدير بدون سحب
    val scroll = rememberScrollState()
    var docY by remember { mutableIntStateOf(-1) }
    LaunchedEffect(doc, docY) { if (doc != null && docY > 0) scroll.animateScrollTo(docY) }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title("غرفة سينفيغ", "نواة Synfig الأصلية: رسوم متجهة متحركة")
        Card {
            Text(status ?: if (SynfigNative.loaded) "أشغّل سينفيغ…" else "مكتبة سينفيغ ما انحملت على هذا الجهاز", color = p.text2, fontSize = 12.sp)
            Text("المشاهد الجاهزة", color = p.text, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SYNFIG_SAMPLES.forEach { s -> Chip("🎬 ${s.title}") { openAsset(s) } }
                Chip("📂 افتح ملف سينفيغ") { picker.launch(arrayOf("*/*")) }
                Chip("👥 شخصيات المحركات") { go(Page.ENGINE_CHARS) }
            }
            busy?.let { Text("⏳ $it", color = p.text2, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
            error?.let { Text("⚠️ $it", color = Color(0xFFEF4444), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
        }
        val d = doc
        if (d != null) {
            Box(Modifier.fillMaxWidth().onGloballyPositioned { docY = it.positionInParent().y.toInt() }) { Card {
                Text(title, color = p.text, fontSize = 15.sp)
                Text("${d.width}×${d.height} · ${"%.0f".format(d.fps)} إطار/ث · ${"%.2f".format(d.duration)} ث · ${d.layers.size} طبقة", color = p.text2, fontSize = 11.sp)
                // أزرار التشغيل والتصدير فوق المعاينة حتى تبين بدون سحب، حتى لو المشهد طولي
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (d.duration > 0) Chip(if (playing) "⏸ إيقاف" else "▶ تشغيل") { playing = !playing }
                    if (d.duration > 0) Chip("⏮ البداية") { playing = false; time = d.begin }
                    Chip("💾 حفظ المشروع") { saveDoc() }
                    if (d.duration > 0) Chip("🎞 تصدير GIF") { export("gif", "gif", false, "image/gif") }
                    Chip("🖼 تصدير الإطار PNG") { export("png", "png", true, "image/png") }
                    if (d.duration > 0) Chip("🧩 ورقة رسوم PNG") { export("png-spritesheet", "png", false, "image/png") }
                }
                // المعاينة: عرضها كامل بس طولها ما يعبر 340dp، فالمشاهد الطولية ما تدفع الأزرار برّه الشاشة
                Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.heightIn(max = 340.dp).aspectRatio(d.width.toFloat() / d.height.coerceAtLeast(1), matchHeightConstraintsFirst = true).clip(RoundedCornerShape(12.dp)).background(Color(0xFFE2E8F0))) {
                        frame?.let { Image(it.asImageBitmap(), contentDescription = title, modifier = Modifier.fillMaxSize()) }
                    }
                }
                Text("الزمن ${"%.2f".format(time)} ث · رسم الإطار $renderMs ملي ثانية", color = p.text2, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                if (d.duration > 0) Slider(value = time.toFloat(), valueRange = d.begin.toFloat()..d.end.toFloat(), onValueChange = { playing = false; time = it.toDouble() })
            } }
            Card {
                Text("الطبقات (${d.layers.size})", color = p.text, fontSize = 15.sp)
                Text("فعّل أو أطفِ أي طبقة، ودوس على اسمها حتى تعدّل خصائصها.", color = p.text2, fontSize = 11.sp)
                d.layers.forEach { l ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Checkbox(checked = l.active, onCheckedChange = { on ->
                            scope.launch { withContext(Dispatchers.IO) { lock.withLock { SynfigNative.setLayerActive(d.handle, l.index, on) } }; l.active = on; version++ }
                        })
                        Chip((if (openLayer == l.index) "▾ " else "▸ ") + l.name + " · " + SynfigAr.layer(l.type)) { openLayer = if (openLayer == l.index) -1 else l.index }
                    }
                    if (openLayer == l.index) LayerParams(d, l.index, version) { version++ }
                }
            }
        }
        Card {
            Text("المصدر والترخيص", color = p.text, fontSize = 15.sp)
            Text("Synfig (synfig-core ووحداته) — GPL-3.0، مبني من المصدر الأصلي للأندرويد بموافقة أصحابه، ويا مكتباته (glib/glibmm، libxml2/libxml++، fftw، libpng، libjpeg-turbo، freetype، fribidi، harfbuzz، OpenEXR، libltdl). محرر Synfig Studio نفسه واجهة GTK لسطح المكتب وما ينبني للأندرويد، فهاي الغرفة واجهة لمس فوق نفس النواة. التصدير لفيديو MP4 بسينفيغ يحتاج برنامج ffmpeg الخارجي فما يشتغل بالهاتف؛ صدّر GIF أو PNG.", color = p.text2, fontSize = 12.sp)
        }
    }
}

@Composable
private fun LayerParams(d: SynfigDoc, layer: Int, version: Int, changed: () -> Unit) {
    val p = LocalPal.current
    // قراءة وكتابة الخصائص بخيط خلفي: المحرك ممكن يكون مشغول يرسم إطار، والواجهة ما لازم تنتظره
    val params by androidx.compose.runtime.produceState(emptyList<SynfigDoc.Param>(), d, layer, version) {
        value = withContext(Dispatchers.IO) { runCatching { if (d.closed) emptyList() else d.params(layer) }.getOrDefault(emptyList()) }
    }
    val pscope = rememberCoroutineScope()
    Column(Modifier.padding(start = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (params.isEmpty()) Text("ما بيها خصائص قابلة للعرض.", color = p.text2, fontSize = 11.sp)
        params.forEach { pr ->
            val label = SynfigAr.param(pr.name, pr.label)
            if (pr.animated) {
                Text("$label: متحركة بمفاتيح زمنية (تتعدل بمحرر سينفيغ)", color = p.text2, fontSize = 11.sp)
                return@forEach
            }
            fun set(v: DoubleArray) { pscope.launch { if (withContext(Dispatchers.IO) { !d.closed && SynfigNative.paramSet(d.handle, layer, pr.index, v) }) changed() } }
            when (pr.kind) {
                1 -> NumberRow(label, pr.values[0], if (pr.name == "amount") 0.0..1.0 else rangeAround(pr.values[0])) { set(doubleArrayOf(it)) }
                3 -> NumberRow(label, pr.values[0], rangeAround(pr.values[0]), whole = true) { set(doubleArrayOf(Math.round(it).toDouble())) }
                5 -> NumberRow("$label (درجة)", pr.values[0], -360.0..360.0) { set(doubleArrayOf(it)) }
                2 -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, color = p.text, fontSize = 12.sp, modifier = Modifier.padding(end = 8.dp))
                    Switch(checked = pr.values[0] != 0.0, onCheckedChange = { set(doubleArrayOf(if (it) 1.0 else 0.0)) })
                }
                6 -> {
                    NumberRow("$label س", pr.values[0], rangeAround(pr.values[0])) { set(doubleArrayOf(it, pr.values[1])) }
                    NumberRow("$label ص", pr.values[1], rangeAround(pr.values[1])) { set(doubleArrayOf(pr.values[0], it)) }
                }
                4 -> {
                    val c = pr.values
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, color = p.text, fontSize = 12.sp, modifier = Modifier.padding(end = 8.dp))
                        Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(Color(c[0].toFloat().coerceIn(0f, 1f), c[1].toFloat().coerceIn(0f, 1f), c[2].toFloat().coerceIn(0f, 1f), c[3].toFloat().coerceIn(0f, 1f))))
                    }
                    listOf("أحمر", "أخضر", "أزرق", "شفافية").forEachIndexed { k, n ->
                        NumberRow("  $n", c[k], 0.0..1.0) { v -> set(c.copyOf().also { it[k] = v }) }
                    }
                }
                else -> Text("$label: نوع ما يتعدّل هنا (${pr.name})", color = p.text2, fontSize = 11.sp)
            }
        }
    }
}

private fun rangeAround(v: Double): ClosedFloatingPointRange<Double> {
    val span = maxOf(1.0, kotlin.math.abs(v) * 2)
    return (v - span)..(v + span)
}

@Composable
private fun NumberRow(label: String, value: Double, range: ClosedFloatingPointRange<Double>, whole: Boolean = false, onDone: (Double) -> Unit) {
    val p = LocalPal.current
    var v by remember(value) { mutableDoubleStateOf(value) }
    val r = remember(label, value) { range }
    Text("$label: ${if (whole) v.toLong().toString() else "%.3f".format(v)}", color = p.text, fontSize = 12.sp)
    Slider(value = v.toFloat(), valueRange = r.start.toFloat()..r.endInclusive.toFloat(), onValueChange = { v = it.toDouble() }, onValueChangeFinished = { onDone(v) })
}

/** نسخة بمعرض الهاتف (Pictures/ShakhbatStudio). */
private fun publishImage(ctx: android.content.Context, f: File, mime: String): Boolean {
    if (android.os.Build.VERSION.SDK_INT < 29) return false
    return runCatching {
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, f.name); put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
            put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_PICTURES + "/ShakhbatStudio"); put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = ctx.contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        ctx.contentResolver.openOutputStream(uri)?.use { o -> f.inputStream().use { it.copyTo(o) } }
        values.clear(); values.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0); ctx.contentResolver.update(uri, values, null, null)
        true
    }.getOrDefault(false)
}
