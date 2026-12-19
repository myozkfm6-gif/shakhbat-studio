package com.shakhbat.pixel

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mersam.android.ai.ProviderStore
import com.mersam.android.diag.ErrorCenter
import com.mersam.android.ui.Card
import com.mersam.android.ui.Chip
import com.mersam.android.ui.LIcon
import com.mersam.android.ui.LocalPal
import com.mersam.android.ui.PrimaryButton
import com.mersam.util.Json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** لوحة البداية: ألوان PICO-8 (ملكية عامة CC0) — مناسبة للبكسل ومتباينة. */
val PICO8 = listOf(0x000000, 0x1D2B53, 0x7E2553, 0x008751, 0xAB5236, 0x5F574F, 0xC2C3C7, 0xFFF1E8, 0xFF004D, 0xFFA300, 0xFFEC27, 0x00E436, 0x29ADFF, 0x83769C, 0xFF77A8, 0xFFCCAA)

private val TOOL_ICON = mapOf(
    PixelTool.PENCIL to "pencil", PixelTool.ERASER to "eraser", PixelTool.BUCKET to "paint-bucket", PixelTool.PICKER to "pipette",
    PixelTool.LINE to "slash", PixelTool.RECT to "square", PixelTool.CIRCLE to "circle", PixelTool.SELECT to "square-dashed",
    PixelTool.MOVE to "move", PixelTool.MIRROR to "flip-horizontal-2", PixelTool.PALETTE to "palette", PixelTool.GRID to "grid-3x3",
    PixelTool.ZOOM to "zoom-in", PixelTool.ONION to "layers", PixelTool.PREVIEW to "play",
)
private val LAYER_AR = mapOf("background" to "الخلفية", "color" to "اللون", "shade" to "الظل", "outline" to "الحدود", "line" to "الخطوط", "detail" to "التفاصيل", "motion" to "الحركة")

/** حفظ مشاريع البكسل محلياً (JSON بنفس صيغة الخادم). */
object PixelProjects {
    fun dir(c: android.content.Context) = File(c.filesDir, "pixel").apply { mkdirs() }
    fun current(c: android.content.Context) = File(dir(c), "_current.json")
    fun list(c: android.content.Context) = dir(c).listFiles { f -> f.name.endsWith(".json") && !f.name.startsWith("_") }?.sortedByDescending { it.lastModified() }.orEmpty()
    fun save(c: android.content.Context, doc: PixelDoc, f: File = current(c)) { val t = File(f.path + ".tmp"); t.writeText(doc.toJsonString()); t.renameTo(f) }
    fun load(f: File): PixelDoc? = runCatching { PixelDoc.fromJson(f.readText()) }.getOrNull()
    fun safe(s: String) = s.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").take(40).ifBlank { "pixel" }
}

private fun newDoc(size: Int, name: String = "بكسل") = PixelDoc.blank(size, size, name).also { d -> d.palette.clear(); d.palette.addAll(PICO8) }

/**
 * استوديو البكسل: لوحة خلايا حقيقية (كل خلية بكسل)، 15 أداة، طبقات، إطارات وقشر البصل، تصدير PNG/GIF/ورقة/MP4،
 * ودردشة ويا رسام البكسل (وكيل على السيرفر يرسم خلية خلية ويفحص شغله)، ومرجع صورة أو فيديو.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PixelStudioScreen() {
    val ctx = LocalContext.current
    val p = LocalPal.current
    val scope = rememberCoroutineScope()
    val client = remember { ProviderStore.get(ctx).teamClient() }
    var editor by remember { mutableStateOf(PixelEditor(PixelProjects.load(PixelProjects.current(ctx)) ?: newDoc(32))) }
    val doc = editor.doc
    var rev by remember { mutableIntStateOf(0) }          // يتغير بعد كل تعديل حتى الرسم يتحدث
    var tool by remember { mutableStateOf(PixelTool.PENCIL) }
    var zoom by remember { mutableStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var showGrid by remember { mutableStateOf(true) }
    var onion by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var playFrame by remember { mutableIntStateOf(0) }
    var fill by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<List<Pair<Int, Int>>>(emptyList()) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var chat by remember { mutableStateOf("") }
    val history = remember { mutableListOf<Pair<String, String>>() }
    var lastReply by remember { mutableStateOf<String?>(null) }
    var jobCancel by remember { mutableStateOf(false) }

    fun changed() { rev++ }
    fun load(d: PixelDoc) { editor = PixelEditor(d).also { it.color = it.color.coerceAtMost(d.palette.size - 1); it.layer = if (d.layers.any { l -> l.name == "color" }) "color" else d.layers.last().name }; zoom = 1f; pan = Offset.Zero; changed() }

    // حفظ تلقائي بعد ثانية من آخر تعديل (بالخلفية حتى ما يعلق الرسم)
    LaunchedEffect(rev) { delay(1000); val snap = withContext(Dispatchers.Default) { doc.toJsonString() }; withContext(Dispatchers.IO) { runCatching { PixelProjects.current(ctx).writeText(snap) } } }
    // معاينة الحركة بالـ FPS الحقيقي
    LaunchedEffect(playing) {
        while (playing && isActive) { delay((doc.frames.getOrNull(playFrame)?.ms ?: (1000 / doc.fps)).toLong()); playFrame = if (playFrame + 1 >= doc.frames.size) (if (doc.loop) 0 else { playing = false; playFrame }) else playFrame + 1 }
    }

    // صورة اللوحة: Bitmap بحجم الشبكة بالضبط ينرسم مكبّر بدون تنعيم
    val bmp = remember(doc, doc.w, doc.h) { Bitmap.createBitmap(doc.w, doc.h, Bitmap.Config.ARGB_8888) }
    val image = remember(bmp, rev, playing, playFrame, onion, editor.frame) {
        val px = if (playing) doc.flat(playFrame) else if (onion) editor.renderWithOnion(1, 1) else doc.flat(editor.frame)
        bmp.setPixels(px, 0, doc.w, 0, 0, doc.w, doc.h); bmp.asImageBitmap()
    }

    fun runAgent(text: String) {
        val tc = client ?: run { note = "اربط خادم الوكلاء من «النماذج والاتصال» أول."; return }
        if (text.isBlank()) return
        jobCancel = false
        scope.launch {
            busy = "🎨 رسام البكسل يرسم…"; note = null
            val size = Regex("(\\d{2,3})\\s*(?:x|×|\\*)?\\s*(\\d{2,3})?").find(text)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 8..PIXEL_MAX_SIDE }
            val editing = doc.frames.any { f -> f.cels.values.any { it.count() > 0 } } && Regex("عدل|غير|ضيف|اضف|أضف|شيل|كبر|صغر|لون|خلي|حرك").containsMatchIn(text)
            val req = mapOf("message" to text.take(4000), "task_type" to "pixel", "source" to "app", "size" to (size ?: doc.w),
                "history" to history.takeLast(6).map { listOf(it.first, it.second) }, "doc" to if (editing) doc.toJson() else null)
            runCatching {
                withContext(Dispatchers.IO) {
                    tc.run(req, timeoutMs = 600_000, cancelled = { jobCancel }) { e ->
                        when (e.type) { "agent_start" -> busy = "🎨 ${e.o.str("name_ar", "رسام البكسل")} يشتغل…"; "revise" -> busy = "🔍 المفتش لكى مشاكل؛ الرسام يصلح…" }
                    }
                }
            }.onSuccess { r ->
                val px = r.raw.obj("pixel")
                if (px != null) { load(PixelDoc.fromJson(Json.write(px.m))) }
                val ins = r.raw.obj("inspect")
                lastReply = r.reply + (ins?.let { "\nدرجة الدقة: ${(it.num("score") * 100).toInt()}٪" + it.objs("issues").take(3).joinToString("") { i -> "\n• " + i.str("why") } } ?: "")
                history.add("user" to text); history.add("assistant" to r.reply.take(600)); chat = ""
            }.onFailure { note = it.message ?: "تعذر"; ErrorCenter.report("استوديو البكسل", "فشل طلب رسام البكسل", it, ErrorCenter.Severity.WARNING) }
            busy = null
        }
    }

    fun upload(kind: String, uri: Uri?) {
        val tc = client ?: run { note = "اربط خادم الوكلاء أول."; return }
        if (uri == null) return
        scope.launch {
            busy = if (kind == "image") "دا أقرا المرجع خلية خلية…" else "دا أحلل الفيديو وأحوله لإطارات بكسل…"; note = null
            runCatching {
                withContext(Dispatchers.IO) {
                    val limit = if (kind == "image") 15L shl 20 else 25L shl 20
                    val bytes = ctx.contentResolver.openInputStream(uri)?.use { s -> s.readBytesLimited(limit) } ?: error("ما انقرى الملف")
                    if (kind == "image") tc.pixelReference(bytes, doc.w.coerceAtLeast(16), 16) else tc.pixelVideo(bytes, doc.w.coerceIn(16, 128), 16, 10, 8, inPlace = kind == "sprite")
                }
            }.onSuccess { r ->
                r.obj("pixel")?.let { load(PixelDoc.fromJson(Json.write(it.m))) }
                lastReply = r.str("reply") + (r.obj("inspect")?.let { "\nدرجة الدقة: ${(it.num("score") * 100).toInt()}٪" } ?: "")
            }.onFailure { note = it.message ?: "تعذر"; ErrorCenter.report("استوديو البكسل", "فشل تحويل المرجع", it, ErrorCenter.Severity.WARNING) }
            busy = null
        }
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { upload("image", it) }
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { upload("video", it) }
    val pickSprite = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { upload("sprite", it) }

    fun export(fmt: String, gallery: Boolean = false) {
        scope.launch {
            busy = if (gallery) "دا أحفظ بالمعرض…" else "دا أصدّر…"
            runCatching {
                withContext(Dispatchers.IO) {
                    val out = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "pixel_export").apply { mkdirs() }
                    val base = PixelProjects.safe(doc.name) + "_" + System.currentTimeMillis() / 1000
                    when (fmt) {
                        "png" -> File(out, "$base.png").apply { writeBytes(PixelExport.png(doc, editor.frame)) } to "image/png"
                        "gif" -> File(out, "$base.gif").apply { writeBytes(PixelExport.gif(doc, bg = null)) } to "image/gif"
                        "sheet" -> { val s = PixelExport.spriteSheet(doc, PixelExport.autoScale(doc, 128)); File(out, "$base.json").writeText(s.metaJson()); File(out, "${base}_sheet.png").apply { writeBytes(s.png) } to "image/png" }
                        "json" -> File(out, "$base.pixel.json").apply { writeText(doc.toJsonString(2)) } to "application/json"
                        "engine" -> {
                            val tc = client ?: error("تصدير محركات الألعاب يحتاج خادم الوكلاء")
                            val r = tc.assetsPixelExport(doc.toJsonString())
                            val n = r.str("name").ifBlank { base }
                            File(out, "$n.json").writeText(com.mersam.util.Json.write(r.obj("aseprite")?.m ?: emptyMap<String, Any?>()))
                            File(out, "$n.tres").writeText(r.str("godot_tres"))
                            File(out, "$n.png").apply { writeBytes(java.util.Base64.getDecoder().decode(r.str("sheet_png_b64"))) } to "image/png"
                        }
                        "title" -> { val tc = client ?: error("فيديو العنوان يحتاج خادم الوكلاء"); File(out, "${base}_title.mp4").apply { writeBytes(tc.motionTitle(doc.name, "استوديو شخبط", doc.toJsonString())) } to "video/mp4" }
                        else -> { val tc = client ?: error("التصدير فيديو يحتاج خادم الوكلاء"); File(out, "$base.mp4").apply { writeBytes(tc.pixelMp4(doc.toJsonString(), (doc.frames.sumOf { it.ms } / 1000.0).coerceIn(2.0, 20.0))) } to "video/mp4" }
                    }
                }
            }.onSuccess { (f, mime) ->
                if (gallery) {
                    val phone = withContext(Dispatchers.IO) {
                        val kind = if (mime.startsWith("video")) "video" else if (fmt == "gif") "animation" else "drawing"
                        com.shakhbat.data.Works.get(ctx).addFile("بكسل: ${doc.name}", kind, "استوديو البكسل", f,
                            durationMs = doc.frames.sumOf { it.ms }.toLong(), frames = doc.frames.size)
                        com.shakhbat.sceneui.publishToPhoneGallery(ctx, f, mime)
                    }
                    note = "✓ انحفظ بمعرض الشخابيط" + if (phone) " وبمعرض الهاتف (ShakhbatStudio)." else " (معرض الهاتف ما قبل)."
                } else { note = "انحفظ: ${f.name}"; com.shakhbat.ui.shareFile(ctx, f, mime) }
            }
                .onFailure { note = it.message ?: "تعذر التصدير"; ErrorCenter.report("استوديو البكسل", "فشل التصدير $fmt", it, ErrorCenter.Severity.WARNING) }
            busy = null
        }
    }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // ── العنوان والأوامر العامة ──
        Row(verticalAlignment = Alignment.CenterVertically) {
            LIcon("grid-3x3", p.accent); Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("استوديو البكسل · Pixel Studio", color = p.text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("${doc.name} • ${doc.w}×${doc.h} • ${doc.frames.size} إطار • ${doc.fps} FPS", color = p.text2, fontSize = 12.sp)
            }
            SmallIcon("undo-2", editor.canUndo) { if (editor.undo()) changed() }
            SmallIcon("redo-2", editor.canRedo) { if (editor.redo()) changed() }
            SmallIcon("folder-open") { dialog = "projects" }
            SmallIcon("folder-plus") { dialog = "new" }
        }

        // ── اللوحة ──
        val cfg = androidx.compose.ui.platform.LocalConfiguration.current
        val side = minOf(cfg.screenWidthDp - 32, (cfg.screenHeightDp * 0.46f).toInt()).coerceAtLeast(200).dp
        var pinching by remember { mutableStateOf(false) }
        Box(Modifier.align(Alignment.CenterHorizontally).size(side).clip(RoundedCornerShape(14.dp)).background(Color(0xFFE9E9EE)).border(1.dp, p.line, RoundedCornerShape(14.dp))) {
            var boxSize by remember { mutableStateOf(IntSize.Zero) }
            fun geo(): Triple<Float, Float, Float> {   // حجم الخلية وأصل الرسم
                val base = minOf(boxSize.width.toFloat() / doc.w, boxSize.height.toFloat() / doc.h)
                val cell = base * zoom
                return Triple(cell, (boxSize.width - cell * doc.w) / 2f + pan.x, (boxSize.height - cell * doc.h) / 2f + pan.y)
            }
            fun cellAt(o: Offset): Pair<Int, Int> { val (c, ox, oy) = geo(); return kotlin.math.floor((o.x - ox) / c).toInt() to kotlin.math.floor((o.y - oy) / c).toInt() }
            var start by remember { mutableStateOf<Pair<Int, Int>?>(null) }
            var last by remember { mutableStateOf<Pair<Int, Int>?>(null) }
            Canvas(Modifier.fillMaxSize()
                .pointerInput(Unit) {   // إصبعين: تكبير وتحريك اللوحة بدون ما يرسم
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            if (ev.changes.count { it.pressed } >= 2) {
                                pinching = true
                                val z = ev.calculateZoom(); val pn = ev.calculatePan()
                                zoom = (zoom * z).coerceIn(1f, 16f); pan = if (zoom == 1f) Offset.Zero else pan + pn
                                ev.changes.forEach { it.consume() }
                            }
                        } while (ev.changes.any { it.pressed })
                        pinching = false
                    }
                }
                .pointerInput(tool, editor, fill) {
                    detectTapGestures { o ->
                        if (playing || pinching) return@detectTapGestures
                        val (x, y) = cellAt(o)
                        when (tool) {
                            PixelTool.PENCIL -> editor.pencil(x, y); PixelTool.ERASER -> editor.erase(x, y)
                            PixelTool.BUCKET -> editor.bucket(x, y); PixelTool.PICKER -> { editor.pick(x, y); tool = PixelTool.PENCIL }
                            PixelTool.SELECT -> editor.selection = null
                            else -> {}
                        }
                        changed()
                    }
                }
                .pointerInput(tool, editor, fill) {
                    detectDragGestures(
                        onDragStart = { o ->
                            val c = cellAt(o); start = c; last = c
                            if (tool == PixelTool.PENCIL || tool == PixelTool.ERASER) { editor.begin(); editor.strokeTo(c.first, c.second, tool == PixelTool.ERASER); changed() }
                        },
                        onDrag = { ch, d ->
                            ch.consume()
                            if (tool == PixelTool.ZOOM) { pan += d; return@detectDragGestures }
                            val c = cellAt(ch.position); val s = start ?: c
                            if (c == last) return@detectDragGestures
                            last = c
                            when (tool) {
                                PixelTool.PENCIL, PixelTool.ERASER -> { editor.strokeTo(c.first, c.second, tool == PixelTool.ERASER); changed() }
                                PixelTool.LINE -> preview = PixelGeom.line(s.first, s.second, c.first, c.second)
                                PixelTool.RECT -> preview = PixelGeom.rect(s.first, s.second, c.first, c.second, fill)
                                PixelTool.CIRCLE -> preview = PixelGeom.ellipse(s.first, s.second, c.first, c.second, fill)
                                PixelTool.SELECT -> editor.selection = Dirty(minOf(s.first, c.first), minOf(s.second, c.second), maxOf(s.first, c.first), maxOf(s.second, c.second)).also { changed() }
                                PixelTool.MOVE -> preview = listOf(c.first - s.first to c.second - s.second)
                                else -> {}
                            }
                        },
                        onDragEnd = {
                            val s = start; val c = last
                            if (s != null && c != null) when (tool) {
                                PixelTool.PENCIL, PixelTool.ERASER -> editor.commit()
                                PixelTool.LINE -> editor.line(s.first, s.second, c.first, c.second)
                                PixelTool.RECT -> editor.rect(s.first, s.second, c.first, c.second, fill)
                                PixelTool.CIRCLE -> editor.ellipse(s.first, s.second, c.first, c.second, fill)
                                PixelTool.MOVE -> editor.move(c.first - s.first, c.second - s.second)
                                else -> {}
                            }
                            preview = emptyList(); start = null; changed()
                        },
                        onDragCancel = {   // إذا انلغى بسبب الإصبعين نرجّع النقطة الي انرسمت بالغلط
                            if (tool == PixelTool.PENCIL || tool == PixelTool.ERASER) { if (editor.commit() && pinching) editor.undo() }
                            preview = emptyList(); start = null; changed()
                        },
                    )
                }
            ) {
                boxSize = IntSize(size.width.toInt(), size.height.toInt())
                val (c, ox, oy) = geo()
                // رقعة شطرنج تحت الشفاف
                val chk = (c * maxOf(1, doc.w / 16)).coerceAtLeast(6f)
                drawRect(Color.White, Offset(ox, oy), Size(c * doc.w, c * doc.h))
                var yy = 0; while (yy * chk < c * doc.h) { var xx = 0; while (xx * chk < c * doc.w) { if ((xx + yy) % 2 == 0) drawRect(Color(0xFFEDEDF2), Offset(ox + xx * chk, oy + yy * chk), Size(minOf(chk, c * doc.w - xx * chk), minOf(chk, c * doc.h - yy * chk))); xx++ }; yy++ }
                drawImage(image, dstOffset = IntOffset(ox.toInt(), oy.toInt()), dstSize = IntSize((c * doc.w).toInt(), (c * doc.h).toInt()), filterQuality = FilterQuality.None)
                if (showGrid && c >= 6f) {
                    val gc = Color(0x33000000)
                    for (i in 0..doc.w) drawLine(gc, Offset(ox + i * c, oy), Offset(ox + i * c, oy + c * doc.h), 1f)
                    for (i in 0..doc.h) drawLine(gc, Offset(ox, oy + i * c), Offset(ox + c * doc.w, oy + i * c), 1f)
                }
                val col = Color(0xFF000000.toInt() or doc.palette.getOrElse(editor.color) { 0 })
                if (tool == PixelTool.MOVE) preview.firstOrNull()?.let { (dx, dy) -> val s = editor.selection ?: Dirty(0, 0, doc.w - 1, doc.h - 1); drawRect(Color(0xFF2563EB), Offset(ox + (s.x0 + dx) * c, oy + (s.y0 + dy) * c), Size((s.x1 - s.x0 + 1) * c, (s.y1 - s.y0 + 1) * c), style = Stroke(2f)) }
                else preview.forEach { (x, y) -> if (x in 0 until doc.w && y in 0 until doc.h) drawRect(col.copy(alpha = 0.75f), Offset(ox + x * c, oy + y * c), Size(c, c)) }
                editor.selection?.let { s -> drawRect(Color(0xFF2563EB), Offset(ox + s.x0 * c, oy + s.y0 * c), Size((s.x1 - s.x0 + 1) * c, (s.y1 - s.y0 + 1) * c), style = Stroke(2f)) }
                if (editor.mirrorX) drawLine(Color(0x88E11D48), Offset(ox + c * doc.w / 2, oy), Offset(ox + c * doc.w / 2, oy + c * doc.h), 2f)
            }
            if (busy != null) Text(busy!!, color = Color.White, fontSize = 13.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp).background(Color(0xAA000000), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 6.dp))
        }

        // ── الأدوات الـ15 ──
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PixelTool.entries.forEach { t ->
                val on = when (t) { PixelTool.MIRROR -> editor.mirrorX; PixelTool.GRID -> showGrid; PixelTool.ONION -> onion; PixelTool.PREVIEW -> playing; else -> tool == t }
                Column(Modifier.clip(RoundedCornerShape(12.dp)).background(if (on) p.accent.copy(alpha = 0.22f) else p.surface2).clickable {
                    when (t) {
                        PixelTool.MIRROR -> { editor.mirrorX = !editor.mirrorX; changed() }
                        PixelTool.GRID -> showGrid = !showGrid
                        PixelTool.ONION -> onion = !onion
                        PixelTool.PREVIEW -> { playFrame = editor.frame; playing = !playing }
                        PixelTool.PALETTE -> dialog = "palette"
                        else -> tool = t
                    }
                }.padding(horizontal = 8.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    LIcon(TOOL_ICON.getValue(t), if (on) p.accent else p.text, 20.dp)
                    Text(t.ar, color = p.text2, fontSize = 10.sp)
                }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(if (fill) "تعبئة: نعم" else "تعبئة: حدود", fill) { fill = !fill }
            Chip(if (editor.pixelPerfect) "قلم دقيق" else "قلم عادي", editor.pixelPerfect) { editor.pixelPerfect = !editor.pixelPerfect; changed() }
            SmallIcon("zoom-out") { zoom = (zoom / 1.5f).coerceAtLeast(1f); if (zoom == 1f) pan = Offset.Zero }
            Text("${(zoom * 100).toInt()}٪", color = p.text2, fontSize = 12.sp)
            SmallIcon("zoom-in") { zoom = (zoom * 1.5f).coerceAtMost(16f) }
            if (editor.selection != null) SmallIcon("flip-horizontal-2") { editor.flip(true); changed() }
        }

        // ── اللوحة اللونية (ضغطة مطولة = قفل) ──
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            doc.palette.forEachIndexed { i, rgb ->
                Box(Modifier.size(30.dp).clip(RoundedCornerShape(7.dp)).background(Color(0xFF000000.toInt() or rgb))
                    .border(if (editor.color == i) 3.dp else 1.dp, if (editor.color == i) p.accent else p.line, RoundedCornerShape(7.dp))
                    .combinedClickable(onClick = { editor.color = i; if (tool == PixelTool.ERASER || tool == PixelTool.PICKER) tool = PixelTool.PENCIL; changed() },
                        onLongClick = { editor.lockColor(i, i !in doc.lockedColors); changed() }), contentAlignment = Alignment.Center) {
                    if (i in doc.lockedColors) LIcon("lock", if (rgb and 0xFF > 128) Color.Black else Color.White, 14.dp)
                }
            }
            SmallIcon("plus") { dialog = "palette" }
        }

        // ── الطبقات ──
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            doc.layers.asReversed().forEach { l ->
                Row(Modifier.clip(RoundedCornerShape(10.dp)).background(if (editor.layer == l.name) p.accent.copy(alpha = 0.2f) else p.surface2).clickable { editor.layer = l.name; changed() }.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(LAYER_AR[l.name] ?: l.name, color = p.text, fontSize = 12.sp)
                    Spacer(Modifier.width(4.dp))
                    LIcon(if (l.visible) "eye" else "eye-off", p.text2, 16.dp, Modifier.clickable { l.visible = !l.visible; changed() })
                    LIcon(if (l.locked) "lock" else "pencil", if (l.locked) p.bad else p.text2, 16.dp, Modifier.clickable { l.locked = !l.locked; changed() })
                }
            }
            SmallIcon("plus") { dialog = "layer" }
        }

        // ── الخط الزمني ──
        Card {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("الإطارات", color = p.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    SmallIcon("copy") { editor.newFrame(true); changed() }
                    SmallIcon("plus") { editor.newFrame(false); changed() }
                    SmallIcon("chevron-right", editor.frame > 0) { editor.moveFrame(editor.frame - 1); changed() }
                    SmallIcon("chevron-left", editor.frame < doc.frames.size - 1) { editor.moveFrame(editor.frame + 1); changed() }
                    SmallIcon("trash-2", doc.frames.size > 1) { editor.deleteFrame(); changed() }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    doc.frames.indices.forEach { f ->
                        val thumb = remember(rev, f, doc) { Bitmap.createBitmap(doc.flat(f).let { a -> IntArray(a.size) { i -> if (a[i] ushr 24 == 0) -1 else a[i] } }, doc.w, doc.h, Bitmap.Config.ARGB_8888).asImageBitmap() }
                        val sel = (if (playing) playFrame else editor.frame) == f
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { playing = false; editor.frame = f; editor.selection = null; changed() }) {
                            Canvas(Modifier.size(48.dp).border(if (sel) 2.dp else 1.dp, if (sel) p.accent else p.line, RoundedCornerShape(6.dp))) {
                                drawImage(thumb, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.None)
                            }
                            Text("${f + 1}", color = p.text2, fontSize = 10.sp)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("FPS", color = p.text2, fontSize = 12.sp)
                    SmallIcon("chevron-right") { doc.fps = (doc.fps - 1).coerceAtLeast(1); doc.frames.forEach { it.ms = 1000 / doc.fps }; changed() }
                    Text("${doc.fps}", color = p.text, fontSize = 13.sp)
                    SmallIcon("chevron-left") { doc.fps = (doc.fps + 1).coerceAtMost(30); doc.frames.forEach { it.ms = 1000 / doc.fps }; changed() }
                    Chip(if (doc.loop) "تكرار" else "مرة وحدة", doc.loop) { doc.loop = !doc.loop; changed() }
                }
            }
        }

        // ── رسام البكسل (دردشة الغرفة) ──
        Card {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("رسام البكسل · Pixel Artist", color = p.text, fontWeight = FontWeight.Bold)
                Text("اطلب رسمة أو تعديل أو حركة: «ارسم قطة برتقالية 32»، «خلي الكلب يمشي 4 إطارات»، «غير لون الطوق أزرق». يرسم خلية خلية ويفحص شغله.", color = p.text2, fontSize = 12.sp)
                lastReply?.let { Text(it, color = p.text, fontSize = 13.sp) }
                OutlinedTextField(chat, { chat = it }, Modifier.fillMaxWidth(), placeholder = { Text("شنو ترسم؟") }, maxLines = 4)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (busy == null) PrimaryButton("ارسم", "wand-sparkles", Modifier.weight(1f)) { runAgent(chat) }
                    else PrimaryButton("إيقاف", "circle-stop", Modifier.weight(1f), color = p.bad) { jobCancel = true }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("مرجع صورة ← بكسل") { pickImage.launch("image/*") }
                    Chip("فيديو ← سبرايت بمكانه") { pickSprite.launch("video/*") }
                    Chip("فيديو ← مشهد بكسل") { pickVideo.launch("video/*") }
                    Chip("فحص الدقة") {
                        val tc = client ?: return@Chip
                        scope.launch { runCatching { withContext(Dispatchers.IO) { tc.pixelInspect(doc.toJsonString()) } }.onSuccess { r -> lastReply = "درجة الدقة: ${(r.num("score") * 100).toInt()}٪" + r.objs("issues").take(5).joinToString("") { "\n• " + it.str("why") } }.onFailure { note = it.message } }
                    }
                }
            }
        }

        // ── الحفظ بالمعرض ──
        Text("الحفظ بالمعرض", color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("🖼 صورة للمعرض") { export("png", true) }
            Chip("🎞 GIF متحرك للمعرض") { export("gif", true) }
            Chip("🎬 فيديو للمعرض") { export("mp4", true) }
        }
        // ── التصدير والمشاركة ──
        Text("تصدير ومشاركة", color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("PNG") { export("png") }; Chip("GIF متحرك") { export("gif") }; Chip("ورقة سبرايت") { export("sheet") }
            Chip("فيديو MP4") { export("mp4") }; Chip("فيديو عنوان متحرك") { export("title") }; Chip("Aseprite + Godot") { export("engine") }; Chip("ملف المشروع") { export("json") }
            Chip("حفظ باسم") { dialog = "saveas" }
        }
        note?.let { Text(it, color = p.text2, fontSize = 12.sp) }
        Spacer(Modifier.height(140.dp))
    }

    when (dialog) {
        "new" -> NewPixelDialog({ dialog = null }) { s, n -> load(newDoc(s, n)); dialog = null }
        "palette" -> ColorDialog({ dialog = null }) { rgb -> editor.addColor(rgb); changed(); dialog = null }
        "layer" -> TextDialog("طبقة جديدة", "motion", { dialog = null }) { n -> editor.doc.layer(n.trim().ifBlank { "motion" }); editor.layer = n.trim().ifBlank { "motion" }; changed(); dialog = null }
        "saveas" -> TextDialog("اسم المشروع", doc.name, { dialog = null }) { n -> doc.name = n.ifBlank { doc.name }; PixelProjects.save(ctx, doc, File(PixelProjects.dir(ctx), PixelProjects.safe(doc.name) + ".json")); note = "انحفظ «${doc.name}»"; dialog = null }
        "projects" -> ProjectsDialog({ dialog = null }) { d -> load(d); dialog = null }
    }
}

@Composable
private fun SmallIcon(icon: String, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(p.surface2).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        LIcon(icon, if (enabled) p.text else p.text2.copy(alpha = 0.4f), 18.dp)
    }
}

@Composable
private fun NewPixelDialog(close: () -> Unit, ok: (Int, String) -> Unit) {
    val p = LocalPal.current
    var size by remember { mutableIntStateOf(32) }
    var custom by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("بكسل") }
    AlertDialog(onDismissRequest = close, title = { Text("مشروع بكسل جديد", color = p.text) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("الاسم") }, singleLine = true)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { PIXEL_SIZES.forEach { s -> Chip("$s", size == s && custom.isBlank()) { size = s; custom = "" } } }
            OutlinedTextField(custom, { custom = it.filter(Char::isDigit).take(3) }, label = { Text("حجم مخصص (8–512)") }, singleLine = true)
        }
    }, confirmButton = { TextButton({ ok((custom.toIntOrNull() ?: size).coerceIn(8, PIXEL_MAX_SIDE), name.ifBlank { "بكسل" }) }) { Text("إنشاء") } }, dismissButton = { TextButton(close) { Text("إلغاء") } })
}

@Composable
private fun ColorDialog(close: () -> Unit, ok: (Int) -> Unit) {
    val p = LocalPal.current
    var hex by remember { mutableStateOf("#") }
    AlertDialog(onDismissRequest = close, title = { Text("إضافة لون", color = p.text) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (PICO8 + listOf(0x8B5A2B, 0xF4C27A, 0x3B7D3A, 0x6FA8DC, 0xB45F06, 0x999999)).forEach { c -> Box(Modifier.size(28.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF000000.toInt() or c)).clickable { ok(c) }) }
            }
            OutlinedTextField(hex, { hex = it.take(7) }, label = { Text("لون HEX مثل #DA3023") }, singleLine = true)
        }
    }, confirmButton = { TextButton({ runCatching { PixelDoc.parseHex(hex) }.getOrNull()?.let(ok) }) { Text("إضافة") } }, dismissButton = { TextButton(close) { Text("إلغاء") } })
}

@Composable
private fun TextDialog(title: String, initial: String, close: () -> Unit, ok: (String) -> Unit) {
    var t by remember { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = close, title = { Text(title) }, text = { OutlinedTextField(t, { t = it }, singleLine = true) },
        confirmButton = { TextButton({ ok(t) }) { Text("موافق") } }, dismissButton = { TextButton(close) { Text("إلغاء") } })
}

@Composable
private fun ProjectsDialog(close: () -> Unit, open: (PixelDoc) -> Unit) {
    val ctx = LocalContext.current
    val p = LocalPal.current
    var files by remember { mutableStateOf(PixelProjects.list(ctx)) }
    AlertDialog(onDismissRequest = close, title = { Text("مشاريع البكسل", color = p.text) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (files.isEmpty()) Text("ماكو مشاريع محفوظة بعد. استعمل «حفظ باسم».", color = p.text2)
            files.forEach { f ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(f.nameWithoutExtension, color = p.text, modifier = Modifier.weight(1f).clickable { PixelProjects.load(f)?.let(open) })
                    LIcon("trash-2", p.bad, 18.dp, Modifier.clickable { f.delete(); files = PixelProjects.list(ctx) })
                }
            }
        }
    }, confirmButton = { TextButton(close) { Text("إغلاق") } })
}

private fun java.io.InputStream.readBytesLimited(max: Long): ByteArray {
    val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(64 shl 10); var total = 0L
    while (true) { val n = read(buf); if (n < 0) break; total += n; require(total <= max) { "الملف أكبر من ${max shr 20} م.ب" }; out.write(buf, 0, n) }
    return out.toByteArray()
}
