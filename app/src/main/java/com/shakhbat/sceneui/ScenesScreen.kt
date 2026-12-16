package com.shakhbat.sceneui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mersam.android.PrimCanvas
import com.mersam.android.diag.ErrorCenter
import com.mersam.android.ui.Card
import com.mersam.android.ui.Chip
import com.mersam.android.ui.LIcon
import com.mersam.android.ui.LocalPal
import com.mersam.android.ui.Page
import com.mersam.android.ui.PrimaryButton
import com.mersam.android.ui.SectionHeader
import com.shakhbat.data.Works
import com.shakhbat.rig.Mascots
import com.shakhbat.rigui.AndroidRig
import com.shakhbat.rigui.VideoFormat
import com.shakhbat.scene.Episodes
import com.shakhbat.scene.IKey
import com.shakhbat.scene.Items
import com.shakhbat.scene.Layer
import com.shakhbat.scene.Projects
import com.shakhbat.scene.SAction
import com.shakhbat.scene.SActor
import com.shakhbat.scene.SItem
import com.shakhbat.scene.SceneProject
import com.shakhbat.scene.ScenePlayer
import com.shakhbat.scene.Sfx
import com.shakhbat.scene.SkyKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File

/**
 * مخزن المشاريع الجاهزة: أول مرة تنكتب نسخ المشاريع الأصلية كملفات JSON بمجلد التطبيق،
 * والمستخدم يعدّل عليها أو ينسخها؛ والأصلية تقدر ترجعها بأي وقت.
 */
class SceneStore(ctx: android.content.Context) {
    val dir = File(ctx.filesDir, "scenes").apply { mkdirs() }
    private val builtins: List<SceneProject> get() = Projects.ALL + Episodes.ALL
    val builtinIds: Set<String> by lazy { builtins.map { it.id }.toSet() }

    fun seed() {
        val mark = File(dir, ".seeded_v1")
        if (mark.exists()) return
        for (p in builtins) { val f = File(dir, "${p.id}.json"); if (!f.exists()) f.writeText(p.toJson()) }
        mark.writeText("1")
    }
    fun list(): List<SceneProject> = (dir.listFiles { f -> f.extension == "json" } ?: emptyArray()).mapNotNull { f ->
        try { SceneProject.fromJson(f.readText()) } catch (e: Throwable) { ErrorCenter.report("المشاريع الجاهزة", "ملف مشروع تالف: ${f.name}", e); null }
    }.sortedWith(compareBy({ if (it.id.startsWith("ep")) 1 else 0 }, { it.id }))
    fun save(p: SceneProject) = File(dir, "${p.id}.json").writeText(p.toJson())
    fun delete(id: String) = File(dir, "$id.json").delete()
    fun restore(id: String) { builtins.firstOrNull { it.id == id }?.let { save(it) } }
    fun restoreAll() { for (p in builtins) save(p) }
    fun duplicate(p: SceneProject): SceneProject { val c = p.copy(id = "my_${System.currentTimeMillis()}", title = p.title + " (نسختي)"); save(c); return c }
}

private val WHO: List<Pair<String, String>> by lazy { listOf("bunduq" to "بندق", "luz" to "لوز") + Mascots.ALL.map { it.id to it.nameAr } + Mascots.SKY.map { it.id to it.nameAr } }
private fun whoAr(id: String) = WHO.firstOrNull { it.first == id }?.second ?: id
private val EXTRA_ACTIONS_AR = linkedMapOf("run" to "يركض", "sneak" to "يتسلل", "fall" to "يوگع", "slip" to "يزلگ", "spin" to "يدور", "flat" to "ينفلط", "stretch" to "يتمطّى",
    "tremble" to "يرجف", "hide" to "يختفي", "appear" to "يطلع", "fly" to "يطير", "dizzy" to "يدوخ", "shiver" to "يرتعش", "talk" to "يحچي (فم)", "look" to "يباوع")
private val ALL_ACTIONS_AR: Map<String, String> by lazy { SceneProject.ACTIONS_AR + EXTRA_ACTIONS_AR }

@Composable
fun ScenesScreen(go: (Page) -> Unit) {
    val ctx = LocalContext.current
    val p = LocalPal.current
    val store = remember { SceneStore(ctx) }
    var list by remember { mutableStateOf<List<SceneProject>?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf<SceneProject?>(null) }
    var editing by remember { mutableStateOf<SceneProject?>(null) }
    var confirmDelete by remember { mutableStateOf<SceneProject?>(null) }
    var toStudio by remember { mutableStateOf<SceneProject?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var filter by remember { mutableIntStateOf(0) }
    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_LONG).show()
    LaunchedEffect(refresh) { list = withContext(Dispatchers.IO) { store.seed(); store.list() } }

    editing?.let { e -> SceneEditor(e, onCancel = { editing = null }) { saved -> store.save(saved); editing = null; refresh++; toast("انحفظ «${saved.title}»") }; return }
    playing?.let { pl -> ScenePlayerView(pl, onClose = { playing = null }, onEdit = { playing = null; editing = pl }); return }

    toStudio?.let { d ->
        var fps by remember { mutableIntStateOf(12) }
        AlertDialog(onDismissRequest = { toStudio = null },
            title = { Text("افتح «${d.title}» بالاستوديو") },
            text = { Column {
                Text("يتحول لمشروع بمحرك الرسم: كل شخصية بطبقة، والخلفية والسماء والأشياء والطقس طبقات منفصلة، إطار بإطار، ويا الصوت. بعدها تعدل أي إطار، تمسح أو ترسم فوقه، تحذف حركة أو تخفي شخصية.", fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (f in listOf(8, 12, 24)) Chip("$f إطار/ث", fps == f) { fps = f } }
                Spacer(Modifier.height(6.dp))
                Text(SceneToProject.estimate(d, fps), color = p.text2, fontSize = 12.sp)
            } },
            confirmButton = { TextButton({
                val sp = d; val f = fps; toStudio = null
                busy = "أحوّل «${sp.title}» لمشروع بطبقات…"
                Thread {
                    val res = runCatching { SceneToProject.convert(ctx, sp, f) { v -> onProgressPost({ progress = it }, v) } }
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        busy = null; progress = 0
                        res.onSuccess { r -> toast("صار مشروع: ${r.layers} طبقة، ${r.frames} إطار (${r.files} رسمة، ${r.bytes / 1048576} م.ب)"); com.mersam.android.ui.MersamActivity.openEditor(ctx, r.projectId) }
                            .onFailure { e -> ErrorCenter.report("المشاريع الجاهزة", "تحويل مشهد لمشروع", e); toast("⚠ ما تحول: ${e.message}") }
                    }
                }.start()
            }) { Text("حوّل وافتح") } },
            dismissButton = { TextButton({ toStudio = null }) { Text("إلغاء") } })
    }
    confirmDelete?.let { d ->
        AlertDialog(onDismissRequest = { confirmDelete = null }, confirmButton = { TextButton({ store.delete(d.id); confirmDelete = null; refresh++ }) { Text("احذف") } },
            dismissButton = { TextButton({ confirmDelete = null }) { Text("لا") } }, title = { Text("حذف «${d.title}»؟") },
            text = { Text(if (d.id in store.builtinIds) "تكدر ترجعه بعدين من «رجّع الأصلية»." else "هذي نسختك، تنحذف نهائياً.") })
    }

    Box(Modifier.fillMaxSize()) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column {
                Text("المشاريع الجاهزة", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("مشاهد بالعظام تتحرك وتنرسم إطار بإطار، ويا مؤثرات صوتية. كلها تتعدل: المكان، الوقت، الطقس، الشخصيات وحركاتها، والأصوات.", color = p.text2, fontSize = 13.sp)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Chip("الكل", filter == 0) { filter = 0 }; Chip("مشاهد بندق ولوز", filter == 1) { filter = 1 }; Chip("حلقات الأغبياء (3 دقائق)", filter == 2) { filter = 2 }; Chip("نسخي", filter == 3) { filter = 3 }
                Chip("رجّع الأصلية") { store.restoreAll(); refresh++; toast("رجعت كل المشاريع الأصلية (نسخك باقية)") }
            }
        }
        val l = list
        if (l == null) item { Text("أجهّز المشاريع…", color = p.text2) }
        else {
            val shown = l.filter { when (filter) { 1 -> !it.id.startsWith("ep") && it.id in store.builtinIds; 2 -> it.id.startsWith("ep"); 3 -> it.id !in store.builtinIds; else -> true } }
            items(shown, key = { it.id }) { sp ->
                Card(onClick = { playing = sp }) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LIcon(if (sp.id.startsWith("ep")) "clapperboard" else "film", p.accent, 20.dp); Spacer(Modifier.width(8.dp))
                            Text(sp.title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text(fmtSec(sp.seconds), color = p.text2, fontSize = 12.sp)
                        }
                        Text(sp.description, color = p.text2, fontSize = 12.sp, maxLines = 3)
                        Text(sp.actors.joinToString("، ") { whoAr(it.who) } + " • " + (SceneProject.SETS_AR[sp.set] ?: sp.set), color = p.text2, fontSize = 11.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            Chip("▶ تشغيل") { playing = sp }
                            Chip("افتح بالاستوديو") { if (busy != null) toast("فد عملية شغالة، انتظر تخلص") else toStudio = sp }
                            Chip("تعديل") { editing = sp }
                            Chip("تصدير MP4") {
                                if (busy != null) toast("فد تصدير شغال، انتظر يخلص") else
                                exportScene(ctx, sp, { busy = it }, { progress = it }) { msg -> toast(msg) }
                            }
                            Chip("نسخة") { store.duplicate(sp); refresh++ }
                            if (sp.id in store.builtinIds) Chip("رجّع الأصل") { store.restore(sp.id); refresh++ }
                            Chip("حذف") { confirmDelete = sp }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(90.dp)) }
    }
    // العداد عائم بأسفل الشاشة، يبين وين ما كنت بالقائمة
    busy?.let { b -> Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)) { ExportProgressCard(b, progress) } }
    }
}

private fun fmtSec(s: Float): String { val t = s.toInt(); return "%d:%02d".format(t / 60, t % 60) }

/** يرسم طبقات الإطار على لوحة أندرويد بمقاس [w]. */
private fun drawLayers(c: android.graphics.Canvas, layers: List<Layer>, scale: Float) {
    c.save(); c.scale(scale, scale)
    for (l in layers) { if (l.dx != 0f) { c.save(); c.translate(l.dx, 0f) }; PrimCanvas.draw(c, l.inks, l.labels); if (l.dx != 0f) c.restore() }
    c.restore()
}

/** مشغّل المشهد: الإطارات تنحسب بالخلفية وتتزامن ويا الصوت. */
@Composable
private fun ScenePlayerView(sp: SceneProject, onClose: () -> Unit, onEdit: () -> Unit) {
    val p = LocalPal.current
    var player by remember { mutableStateOf<ScenePlayer?>(null) }
    var pcm by remember { mutableStateOf<ShortArray?>(null) }
    var layers by remember { mutableStateOf<List<Layer>>(emptyList()) }
    var t by remember { mutableFloatStateOf(0f) }
    var play by remember { mutableStateOf(true) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(sp) {
        try {
            val pl = withContext(Dispatchers.Default) { ScenePlayer(sp) }
            player = pl; layers = withContext(Dispatchers.Default) { pl.frame(0) }
            pcm = withContext(Dispatchers.Default) { Sfx.render(pl.soundPlan()) }
        } catch (e: Throwable) { ErrorCenter.report("المشاريع الجاهزة", "تحضير المشهد", e); err = e.message ?: e.toString() }
    }
    // حلقة التشغيل: الصوت هو الساعة إذا موجود
    LaunchedEffect(play, player, pcm) {
        val pl = player ?: return@LaunchedEffect
        if (!play) return@LaunchedEffect
        val audio = pcm
        var track: AudioTrack? = null
        val startT = if (t >= sp.seconds - 0.05f) 0f else t
        val t0 = System.nanoTime()
        try {
            if (audio != null) {
                val rate = 22050
                val min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
                track = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(maxOf(min * 4, 16384)).setTransferMode(AudioTrack.MODE_STREAM).build()
                track.play()
                val tr = track
                val from = (startT * rate).toInt().coerceIn(0, audio.size)
                Thread {
                    var pos = from
                    try { while (pos < audio.size && tr.playState == AudioTrack.PLAYSTATE_PLAYING) { val n = minOf(4096, audio.size - pos); val w = tr.write(audio, pos, n); if (w <= 0) break; pos += w } } catch (_: Throwable) {}
                }.start()
            }
            while (isActive) {
                val now = startT + (System.nanoTime() - t0) / 1e9f
                if (now >= sp.seconds) { t = sp.seconds; play = false; break }
                t = now
                val i = (now * sp.fps).toInt()
                layers = withContext(Dispatchers.Default) { pl.frame(i) }
                delay(8)
            }
        } finally { try { track?.pause(); track?.flush(); track?.release() } catch (_: Throwable) {} }
    }
    DisposableEffect(Unit) { onDispose { } }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(sp.title, color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Chip("تعديل") { onEdit() }; Spacer(Modifier.width(6.dp)); Chip("رجوع") { onClose() }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)).background(androidx.compose.ui.graphics.Color.White)) {
            Canvas(Modifier.fillMaxSize()) { val ls = layers; drawIntoCanvas { c -> drawLayers(c.nativeCanvas, ls, size.width / sp.width) } }
            if (player == null) Text(err?.let { "ما گدرت أحضّر المشهد: $it" } ?: "أحضّر المشهد…", color = p.text2, modifier = Modifier.align(Alignment.Center))
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PrimaryButton(if (play) "إيقاف" else "تشغيل", if (play) "pause" else "play") { play = !play }
            Spacer(Modifier.width(10.dp))
            Text("${fmtSec(t)} / ${fmtSec(sp.seconds)}" + if (pcm == null && player != null) "  (أجهّز الصوت…)" else "", color = p.text2, fontSize = 13.sp)
        }
        Slider(value = (t / sp.seconds).coerceIn(0f, 1f), onValueChange = { v -> play = false; t = v * sp.seconds; player?.let { pl -> layers = pl.frame((t * sp.fps).toInt()) } })
        Text(sp.description, color = p.text2, fontSize = 12.sp)
    }
}

/** تصدير مشهد لملف MP4 ويا الصوت وحفظه بالمعرض (يشتغل على خيط خلفي). */
fun exportSceneBlocking(ctx: android.content.Context, sp: SceneProject, progress: (Int) -> Unit = {}): String {
    val pl = ScenePlayer(sp)
    val pcm = Sfx.render(pl.soundPlan())
    val out = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "scene_${sp.id}_${System.currentTimeMillis()}.mp4")
    // تسريع: خيط ثاني يحسب الإطارات الجاية (العظام والطبقات) بينما المشفّر يشتغل على الحالي. نفس المشغّل يستخدمه خيط واحد بس.
    val pool = java.util.concurrent.Executors.newSingleThreadExecutor()
    val ahead = java.util.ArrayDeque<java.util.concurrent.Future<List<Layer>>>()
    var next = 0
    fun fill() { while (ahead.size < 4 && next < sp.frames) { val k = next++; ahead.add(pool.submit<List<Layer>> { pl.frame(k) }) } }
    val rep = try {
        AndroidRig.exportVideo(out, VideoFormat.MP4, sp.width, sp.height, sp.fps, sp.frames, progress, audio = pcm) { _, c, _ ->
            fill(); val layers = ahead.poll()!!.get(); fill()
            c.drawColor(android.graphics.Color.WHITE); drawLayers(c, layers, c.width / sp.width.toFloat())
        }
    } finally { pool.shutdownNow() }
    Works.get(ctx).addFile(sp.title, "video", "المشاريع الجاهزة", out, durationMs = (sp.seconds * 1000).toLong(), frames = sp.frames)
    val phone = publishToPhoneGallery(ctx, out)
    return "$rep\nانحفظ «${sp.title}» بمعرض الشخابيط" + if (phone) " وبمعرض الهاتف (Movies/ShakhbatStudio)." else "."
}

/** نسخة بمعرض الهاتف (Movies/ShakhbatStudio) عبر MediaStore: ما تحتاج صلاحية تخزين على أندرويد 10 وأحدث. */
fun publishToPhoneGallery(ctx: android.content.Context, f: File, mime: String = "video/mp4"): Boolean {
    if (android.os.Build.VERSION.SDK_INT < 29) return false
    return runCatching {
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, f.name); put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
            put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_MOVIES + "/ShakhbatStudio"); put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = ctx.contentResolver.insert(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        ctx.contentResolver.openOutputStream(uri)?.use { o -> f.inputStream().use { it.copyTo(o) } }
        values.clear(); values.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0); ctx.contentResolver.update(uri, values, null, null)
        true
    }.getOrElse { ErrorCenter.report("المشاريع الجاهزة", "الحفظ بمعرض الهاتف", it, ErrorCenter.Severity.WARNING); false }
}

private fun exportScene(ctx: android.content.Context, sp: SceneProject, onBusy: (String?) -> Unit, onProgress: (Int) -> Unit, done: (String) -> Unit) {
    onBusy("أصدّر «${sp.title}» (${sp.frames} إطار ويا الصوت)…")
    Thread {
        val msg = try {
            exportSceneBlocking(ctx, sp) { onProgressPost(onProgress, it) }
        } catch (e: Throwable) { ErrorCenter.report("المشاريع الجاهزة", "تصدير مشهد", e); "⚠ فشل التصدير: ${e.message}" }
        android.os.Handler(android.os.Looper.getMainLooper()).post { onBusy(null); onProgress(0); done(msg) }
    }.start()
}
private fun onProgressPost(f: (Int) -> Unit, v: Int) { android.os.Handler(android.os.Looper.getMainLooper()).post { f(v) } }

// ============================================================== المحرر

@Composable
private fun SceneEditor(start: SceneProject, onCancel: () -> Unit, onSave: (SceneProject) -> Unit) {
    val p = LocalPal.current
    var sp by remember { mutableStateOf(start) }
    var openActor by remember { mutableIntStateOf(-1) }
    var newHit by remember { mutableStateOf("boing") }
    var newHitAt by remember { mutableFloatStateOf(1f) }
    var preview by remember { mutableStateOf<List<Layer>>(emptyList()) }
    var previewT by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(sp, previewT) { preview = try { withContext(Dispatchers.Default) { ScenePlayer(sp).frame((previewT * sp.fps).toInt()) } } catch (e: Throwable) { emptyList() } }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("تعديل المشروع", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Chip("إلغاء") { onCancel() }; Spacer(Modifier.width(6.dp)); Chip("حفظ", true) { onSave(sp.copy(version = sp.version + 1)) }
            }
        }
        item {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(androidx.compose.ui.graphics.Color.White)) {
                Canvas(Modifier.fillMaxSize()) { val ls = preview; drawIntoCanvas { c -> drawLayers(c.nativeCanvas, ls, size.width / sp.width) } }
            }
            Text("معاينة عند ${fmtSec(previewT)}", color = p.text2, fontSize = 12.sp)
            Slider(value = (previewT / sp.seconds).coerceIn(0f, 1f), onValueChange = { previewT = it * sp.seconds })
        }
        item { OutlinedTextField(sp.title, { sp = sp.copy(title = it) }, label = { Text("العنوان") }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(sp.description, { sp = sp.copy(description = it) }, label = { Text("الوصف") }, modifier = Modifier.fillMaxWidth()) }
        item {
            Text("المدة: ${fmtSec(sp.seconds)}", color = p.text, fontSize = 13.sp)
            Slider(value = sp.seconds, onValueChange = { sp = sp.copy(seconds = (it).toInt().toFloat()) }, valueRange = 5f..240f)
        }
        item { SectionHeader("المكان") ; ChipRow(SceneProject.SETS_AR, sp.set) { sp = sp.copy(set = it) } }
        item {
            Text("طول المكان: ${sp.length.toInt()} بكسل (أطول = الكاميرا تمشي)", color = p.text2, fontSize = 12.sp)
            Slider(value = sp.length, onValueChange = { sp = sp.copy(length = it) }, valueRange = 1280f..16000f)
            Text("الكاميرا", color = p.text2, fontSize = 12.sp)
            ChipRow(linkedMapOf("fixed:0" to "ثابتة", "follow:" + sp.actors.joinToString(",") { it.id } to "تتبع الشخصيات", "pan:0:${(sp.length - 1280).toInt()}" to "تمشي على المكان"), sp.camera) { sp = sp.copy(camera = it) }
        }
        item {
            SectionHeader("الوقت (يتغير ويا الزمن)")
            for ((k, key) in sp.sky.withIndex()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("من ${fmtSec(key.at)}", color = p.text, fontSize = 12.sp, modifier = Modifier.width(64.dp))
                    ChipRow(SceneProject.SKY_AR, key.mode) { m -> sp = sp.copy(sky = sp.sky.toMutableList().also { it[k] = key.copy(mode = m) }) }
                }
                if (k > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                    Slider(value = key.at, onValueChange = { v -> sp = sp.copy(sky = sp.sky.toMutableList().also { it[k] = key.copy(at = v) }.sortedBy { it.at }) }, valueRange = 0f..sp.seconds, modifier = Modifier.weight(1f))
                    Chip("حذف") { sp = sp.copy(sky = sp.sky.filterIndexed { i, _ -> i != k }) }
                }
            }
            Chip("+ تغيير وقت") { sp = sp.copy(sky = sp.sky + SkyKey(sp.seconds / 2, "night")) }
        }
        item { SectionHeader("الطقس"); ChipRow(SceneProject.WEATHER_AR, sp.weather) { sp = sp.copy(weather = it) } }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) { Chip(if (sp.noText) "✓ بلا كتابة" else "بلا كتابة", sp.noText) { sp = sp.copy(noText = !sp.noText) }; Spacer(Modifier.width(6.dp)); Text("يخفي لوحات المحلات", color = p.text2, fontSize = 12.sp) }
        }
        item {
            SectionHeader("أصوات الجو (طول المشهد)")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                for ((id, ar) in Sfx.BEDS_AR) { val on = sp.sounds.any { it == id || it.startsWith("$id@") }; Chip(ar, on) { sp = sp.copy(sounds = if (on) sp.sounds.filterNot { it == id || it.startsWith("$id@") } else sp.sounds + id) } }
                val steps = "footsteps" in sp.sounds; Chip("خطوات تلقائية", steps) { sp = sp.copy(sounds = if (steps) sp.sounds - "footsteps" else sp.sounds + "footsteps") }
            }
            SectionHeader("مؤثرات بلحظة")
            val hits = sp.sounds.filter { s -> s.contains('@') && !s.substringAfter('@').contains('-') }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                for (h in hits.take(60)) Chip("✕ ${Sfx.HITS_AR[h.substringBefore('@')] ?: h.substringBefore('@')} ${h.substringAfter('@')}ث") { sp = sp.copy(sounds = sp.sounds - h) }
                if (hits.size > 60) Text("+${hits.size - 60}", color = p.text2)
            }
            ChipRow(Sfx.HITS_AR, newHit) { newHit = it }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Slider(value = newHitAt, onValueChange = { newHitAt = it }, valueRange = 0f..sp.seconds, modifier = Modifier.weight(1f))
                Chip("+ ${fmtSec(newHitAt)}") { sp = sp.copy(sounds = sp.sounds + "$newHit@${"%.2f".format(java.util.Locale.US, newHitAt)}") }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionHeader("الشخصيات (${sp.actors.size})"); Spacer(Modifier.weight(1f))
                Chip("+ شخصية") { sp = sp.copy(actors = sp.actors + SActor("a${System.currentTimeMillis() % 100000}", "bunduq", 400f, actions = listOf(SAction("wave", 1f, n = 2)))); openActor = sp.actors.size - 1 }
            }
        }
        items(sp.actors.size) { idx ->
            val a = sp.actors[idx]
            fun upd(na: SActor) { sp = sp.copy(actors = sp.actors.toMutableList().also { it[idx] = na }) }
            Card(onClick = { openActor = if (openActor == idx) -1 else idx }) {
                Column {
                    Text("${whoAr(a.who)} — ${a.actions.size} حركة", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    if (openActor == idx) {
                        ChipRow(LinkedHashMap(WHO.toMap()), a.who) { upd(a.copy(who = it)) }
                        Text("المكان: ${a.x.toInt()}", color = p.text2, fontSize = 12.sp)
                        Slider(value = a.x, onValueChange = { upd(a.copy(x = it)) }, valueRange = 0f..maxOf(sp.length, 1280f))
                        Text("الحجم: ${(a.size * 100).toInt()}%", color = p.text2, fontSize = 12.sp)
                        Slider(value = a.size, onValueChange = { upd(a.copy(size = it)) }, valueRange = 0.12f..0.6f)
                        if (a.sky) { Text("الارتفاع بالسما: ${a.y.toInt()}", color = p.text2, fontSize = 12.sp); Slider(value = a.y, onValueChange = { upd(a.copy(y = it)) }, valueRange = 0f..600f) }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            Chip(if (a.facing > 0) "يباوع يمين" else "يباوع يسار") { upd(a.copy(facing = -a.facing)) }
                            Chip("شمسية", "umbrella" in a.props) { upd(a.copy(props = if ("umbrella" in a.props) a.props - "umbrella" else a.props + "umbrella")) }
                            Chip("استكان", "cup" in a.props) { upd(a.copy(props = if ("cup" in a.props) a.props - "cup" else a.props + "cup")) }
                            Chip("بالسما", a.sky) { upd(a.copy(sky = !a.sky)) }
                            Chip("حذف الشخصية") { sp = sp.copy(actors = sp.actors.filterIndexed { i, _ -> i != idx }); openActor = -1 }
                        }
                        SectionHeader("الحركات")
                        for ((k, c) in a.actions.withIndex()) ActionRow(c, sp.seconds, maxOf(sp.length, 1280f),
                            onChange = { nc -> upd(a.copy(actions = a.actions.toMutableList().also { it[k] = nc }.sortedBy { it.at })) },
                            onDelete = { upd(a.copy(actions = a.actions.filterIndexed { i, _ -> i != k })) })
                        Chip("+ حركة") { val last = a.actions.maxOfOrNull { it.at + maxOf(it.dur, 1f) } ?: 0f; upd(a.copy(actions = a.actions + SAction("walk", minOf(last, sp.seconds - 1f), 0f, a.x + 300f))) }
                    }
                }
            }
        }
        item {
            SectionHeader("الأغراض (${sp.items.size})")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                for ((k, it) in sp.items.withIndex().toList().take(40)) Chip("✕ ${Items.KINDS_AR[it.kind] ?: it.kind}") { sp = sp.copy(items = sp.items.filterIndexed { i, _ -> i != k }) }
            }
            Text("أضف غرض ثابت بنص الشاشة:", color = p.text2, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                for ((kind, ar) in Items.KINDS_AR) Chip(ar) { sp = sp.copy(items = sp.items + SItem("u${System.currentTimeMillis() % 100000}", kind, 0xFFE8504A.toInt(), 44f, listOf(IKey(0f, 640f)))) }
            }
        }
        item { Spacer(Modifier.height(90.dp)) }
    }
}

@Composable
private fun ActionRow(c: SAction, seconds: Float, length: Float, onChange: (SAction) -> Unit, onDelete: () -> Unit) {
    val p = LocalPal.current
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(p.surface2).clickable { open = !open }.padding(8.dp)) {
        Text("${fmtSec(c.at)} • ${ALL_ACTIONS_AR[c.type] ?: c.type}" + (if (c.name.isNotBlank()) " (${SceneProject.EXPR_AR[c.name] ?: c.name})" else "") + (if (c.type in setOf("walk", "run", "sneak", "move", "fly")) " ← ${c.x.toInt()}" else ""), color = p.text, fontSize = 12.sp)
        if (open) {
            ChipRow(LinkedHashMap(ALL_ACTIONS_AR), c.type) { onChange(c.copy(type = it)) }
            Text("يبدي: ${"%.1f".format(c.at)}ث", color = p.text2, fontSize = 11.sp)
            Slider(value = c.at, onValueChange = { onChange(c.copy(at = it)) }, valueRange = 0f..seconds)
            Text("المدة: ${"%.1f".format(c.dur)}ث (0 = تلقائي)", color = p.text2, fontSize = 11.sp)
            Slider(value = c.dur, onValueChange = { onChange(c.copy(dur = it)) }, valueRange = 0f..20f)
            if (c.type in setOf("walk", "run", "sneak", "move", "fly", "jump")) { Text("لوين: ${c.x.toInt()}", color = p.text2, fontSize = 11.sp); Slider(value = c.x, onValueChange = { onChange(c.copy(x = it)) }, valueRange = 0f..length) }
            if (c.type in setOf("move", "fly")) { Text("الارتفاع: ${c.y.toInt()}", color = p.text2, fontSize = 11.sp); Slider(value = c.y, onValueChange = { onChange(c.copy(y = it)) }, valueRange = 0f..600f) }
            if (c.type in setOf("jump", "wave", "bounce", "nod", "shake_head", "drink", "spin")) Row(verticalAlignment = Alignment.CenterVertically) {
                Text("العدد: ${c.n}", color = p.text2, fontSize = 11.sp); Spacer(Modifier.width(8.dp)); Chip("−") { onChange(c.copy(n = (c.n - 1).coerceAtLeast(1))) }; Spacer(Modifier.width(4.dp)); Chip("+") { onChange(c.copy(n = c.n + 1)) }
            }
            if (c.type == "expr") ChipRow(SceneProject.EXPR_AR, c.name) { onChange(c.copy(name = it)) }
            Chip("حذف الحركة") { onDelete() }
        }
    }
}

@Composable
private fun ChipRow(options: Map<String, String>, selected: String, onPick: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 2.dp)) {
        for ((id, ar) in options) Chip(ar, id == selected) { onPick(id) }
    }
}

/** عداد التصدير: نسبة كبيرة واضحة + شريط يتحرك بنعومة. */
@Composable
fun ExportProgressCard(title: String, percent: Int) {
    val p = LocalPal.current
    val k by androidx.compose.animation.core.animateFloatAsState(percent / 100f, androidx.compose.animation.core.tween(250), label = "exp")
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$percent%", color = p.accent, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = p.text, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress = { k }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), color = p.accent, trackColor = p.soft)
            }
        }
    }
}
