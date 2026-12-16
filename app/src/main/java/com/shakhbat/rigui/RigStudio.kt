package com.shakhbat.rigui

import android.graphics.Bitmap
import android.graphics.Canvas as ACanvas
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.pointerInput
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
import com.mersam.android.ui.SpinButton
import com.shakhbat.data.Works
import com.shakhbat.rig.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.hypot

/** أمر تحريك وصل من المحادثة ينتظر فتح الاستوديو. */
object RigInbox { @Volatile var pending: String? = null }

/** ما يُعرض في الاستوديو الآن. */
private sealed interface Stage {
    /** هيكل قابل للتحرير (شخصية جاهزة أو مشروع مستورد). */
    class Rig(val title: String, val doc: RigDocument, val design: CharacterDesign?, val atlas: Atlas?, val pages: Map<String, Bitmap>, val entryId: String?, val preview: RigProjects.Preview?) : Stage
    /** لقطة منفذة من أمر طبيعي (بالعظام). */
    class Shot(val shot: BoneShot) : Stage
    /** تسلسل إطار بإطار. */
    class Fbf(val title: String, val seq: FrameSequence) : Stage
    /** فيديو مستورد على خط زمني. */
    class Video(val v: RigProjects.VideoPreview) : Stage
}

/**
 * استوديو العظام والتحريك: الشخصيات بعظامها وأجزائها المنفصلة، مكتبة الحركة، الأوامر الطبيعية مع عرض الخطة قبل التنفيذ،
 * إطار بإطار مع قشرة البصل، استيراد مشروع بمعاينة وتقرير، تصدير فيديو مع تحقق، وتراجع/إعادة لكل عملية.
 */
@Composable
fun RigStudioScreen(go: (Page) -> Unit) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var stage by remember { mutableStateOf<Stage>(builtIn(Cast.LUZ, View.FRONT)) }
    var rev by remember { mutableIntStateOf(0) }          // يزيد مع كل تعديل لإعادة الرسم
    var playing by remember { mutableStateOf(false) }
    var time by remember { mutableFloatStateOf(0f) }
    var anim by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<String?>(null) }
    var showBones by remember { mutableStateOf(true) }
    var onion by remember { mutableStateOf(false) }
    var dragDelta by remember { mutableFloatStateOf(0f) }
    var command by remember { mutableStateOf("") }
    var pendingPlan by remember { mutableStateOf<ShotPlan?>(null) }
    var importPreview by remember { mutableStateOf<RigProjects.Preview?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var projects by remember { mutableStateOf(RigProjects.list(ctx)) }
    var videoIndex by remember { mutableIntStateOf(0) }
    var videoThumb by remember { mutableStateOf<Bitmap?>(null) }

    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_LONG).show()
    // أمر جاي من محادثة شخبط: نعرض خطته مباشرة
    LaunchedEffect(Unit) { RigInbox.pending?.let { t -> RigInbox.pending = null; command = t; pendingPlan = MotionCommand.plan(t) } }
    fun fail(where: String, e: Throwable) { ErrorCenter.report("استوديو العظام", where, e); message = "⚠ ${e.message ?: e.javaClass.simpleName}" }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        busy = "أقرأ الملفات وأجهز المعاينة…"
        scope.launch {
            try {
                when (val r = withContext(Dispatchers.IO) { RigProjects.preview(ctx, uris) }) {
                    is RigProjects.Preview -> importPreview = r
                    is RigProjects.VideoPreview -> { stage = Stage.Video(r); videoIndex = 0; playing = false }
                }
            } catch (e: Throwable) { fail("استيراد مشروع", e) } finally { busy = null }
        }
    }

    // تشغيل الزمن
    LaunchedEffect(playing, stage) {
        if (!playing) return@LaunchedEffect
        var last = 0L
        while (playing) withFrameNanos { n -> if (last != 0L) time += (n - last) / 1e9f; last = n }
    }
    // إطار الفيديو المستورد
    LaunchedEffect(stage, videoIndex) {
        val st = stage as? Stage.Video ?: return@LaunchedEffect
        videoThumb = withContext(Dispatchers.IO) { RigProjects.videoFrame(ctx, st.v, videoIndex, 640) }
    }

    LazyColumn(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("استوديو العظام والتحريك", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("أجزاء منفصلة وعظام قابلة للتحرير، وكل حركة مفاتيح حقيقية تقدر تعدلها.", color = p.text2, fontSize = 12.sp)
                }
                SpinButton("folder-input", "استيراد مشروع") { picker.launch(arrayOf("*/*")) }
            }
        }
        // ---------------- اختيار المصدر
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (d in Cast.ALL) Chip(d.nameAr, (stage as? Stage.Rig)?.design?.id == d.id) { stage = builtIn(d, View.FRONT); anim = null; time = 0f; playing = false; selected = null }
                for (m in Mascots.ALL) Chip(m.nameAr, (stage as? Stage.Rig)?.let { it.design == null && it.entryId == null && it.title == m.nameAr } == true) {
                    stage = Stage.Rig(m.nameAr, RigDocument(MascotBuilder.build(m)), null, null, emptyMap(), null, null); anim = null; time = 0f; playing = false; selected = null
                }
                for (e in projects) Chip(e.name, (stage as? Stage.Rig)?.entryId == e.id) {
                    scope.launch {
                        try {
                            val pv = withContext(Dispatchers.IO) { RigProjects.load(e) }
                            stage = Stage.Rig(e.name, RigDocument(pv.data), null, pv.atlas, pv.bitmaps(), e.id, pv)
                            anim = pv.data.animations.keys.firstOrNull(); time = 0f; playing = false; selected = null
                        } catch (t: Throwable) { fail("فتح مشروع عظام", t) }
                    }
                }
            }
        }
        // ---------------- اللوحة
        item {
            val st = stage
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp)).background(Color(0xFFF4EFE6))) {
                when (st) {
                    is Stage.Video -> videoThumb?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().aspectRatio(16f / 9f)) }
                    else -> RigCanvas(st, rev, time, anim, selected, showBones, onion, dragDelta,
                        onTap = { name -> selected = name },
                        onDrag = { d -> dragDelta += d },
                        onDragEnd = {
                            val r = st as? Stage.Rig
                            val b = selected
                            if (r != null && b != null && kotlin.math.abs(dragDelta) > 0.5f) {
                                val name = anim ?: "حركتي".also { anim = it }
                                val sk = Skeleton(r.doc.data); r.doc.data.animations[name]?.apply(sk, time, true)
                                val res = r.doc.run("add_key", mapOf("animation" to name, "bone" to b, "prop" to "rotate", "time" to time.toDouble(),
                                    "a" to (sk.bone(b).rotation - sk.bone(b).data.rotation + dragDelta).toDouble(), "curve" to "ease"))
                                message = if (res.status == "ok") "مفتاح دوران على «${r.doc.data.bone(b).label.ifBlank { b }}» عند ${"%.2f".format(time)} ث" else res.error
                                rev++
                            }
                            dragDelta = 0f
                        })
                }
                busy?.let { b ->
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp)) { com.shakhbat.sceneui.ExportProgressCard(b, progress) }
                }
            }
        }
        // ---------------- التشغيل والخط الزمني
        item {
            val dur = duration(stage, anim)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SpinButton(if (playing) "pause" else "play", size = 40.dp) {
                    if (stage is Stage.Video) { videoIndex = (videoIndex + 1) % maxOf(1, (stage as Stage.Video).v.frames) } else playing = !playing
                }
                SpinButton("rotate-ccw", size = 40.dp) { time = 0f; videoIndex = 0 }
                val st = stage
                if (st is Stage.Video) {
                    Slider(value = videoIndex.toFloat(), onValueChange = { videoIndex = it.toInt() }, valueRange = 0f..maxOf(1f, st.v.frames - 1f), modifier = Modifier.weight(1f))
                    Text("${videoIndex + 1}/${st.v.frames}", color = p.text2, fontSize = 11.sp)
                } else {
                    val shown = if (dur > 0f) (time % dur) else 0f
                    Slider(value = shown, onValueChange = { time = it; playing = false }, valueRange = 0f..maxOf(0.01f, dur), modifier = Modifier.weight(1f))
                    val fps = fpsOf(stage)
                    Text("${(shown * fps).toInt() + 1}/${maxOf(1, (dur * fps).toInt())}", color = p.text2, fontSize = 11.sp)
                }
            }
        }
        // ---------------- الأمر الطبيعي
        item {
            Card {
                Column(Modifier.padding(10.dp)) {
                    Text("اكتب لشخبط شنو يتحرك وشلون", color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    OutlinedTextField(command, { command = it }, Modifier.fillMaxWidth(), placeholder = { Text("مثلاً: خلي لوز يقفز ثلاث مرات ثم يتحرك لنهاية الصفحة", fontSize = 12.sp) },
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = p.text, unfocusedTextColor = p.text, focusedBorderColor = p.accent, unfocusedBorderColor = p.line))
                    Spacer(Modifier.height(6.dp))
                    PrimaryButton("جهّز الخطة", "list-checks") {
                        val plan = MotionCommand.plan(command)
                        if (plan == null) message = "ما فهمت شنو تريد يتحرك. اذكر الشخصية (بندق أو لوز) والحركة (يقفز، يمشي…) أو قطرة وشنو نوعها."
                        else pendingPlan = plan
                    }
                }
            }
        }
        // ---------------- الشخصية: الزوايا والتعابير والحركات
        (stage as? Stage.Rig)?.let { r ->
            if (r.design != null) item {
                SectionHeader("الزاوية (دوران حقيقي للملامح، مو قلب صورة)")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (v in View.entries) Chip(v.ar, r.doc.data.meta["view"] == v.name) { stage = builtIn(r.design, v); rev++; selected = null }
                }
            }
            item {
                SectionHeader("مكتبة الحركة (تتركب فوق بعض)")
                val motions = listOf("blink" to "رمشة", "wave" to "تلويح", "jump" to "قفزة", "walk" to "مشي", "nod" to "إيماءة", "breathe" to "تنفس", "bounce" to "ارتداد",
                    "shake" to "اهتزاز", "sit" to "جلوس", "stand" to "وقوف", "fall" to "سقوط")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((m, ar) in motions) Chip(ar) {
                        val name = anim ?: "حركتي".also { anim = it }
                        val res = r.doc.run("apply_motion", mapOf("animation" to name, "motion" to m, "params" to emptyMap<String, Any?>()))
                        message = if (res.status == "ok") "أضفت «$ar» إلى «$name» (${res.operationId})" else res.error
                        rev++; playing = true
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((e, ar) in listOf("smile" to "ابتسامة", "laugh" to "ضحك", "angry" to "غضب", "sad" to "حزن", "fear" to "خوف", "surprise" to "تفاجؤ")) Chip(ar) {
                        val name = anim ?: "حركتي".also { anim = it }
                        val res = r.doc.run("apply_motion", mapOf("animation" to name, "motion" to "expression", "params" to mapOf("name" to e)))
                        message = res.error ?: "تعبير «$ar» أُضيف"; rev++
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SpinButton("undo-2", size = 40.dp) { val u = r.doc.undo(); message = u.error ?: "تراجعت"; rev++ }
                    SpinButton("redo-2", size = 40.dp) { val u = r.doc.redo(); message = u.error ?: "أعدت"; rev++ }
                    Chip("العظام", showBones) { showBones = !showBones }
                    Chip("قشرة البصل", onion) { onion = !onion }
                    Chip("العين الناقدة") {
                        val rep = RigCritic.rig(r.doc.data)
                        val mot = anim?.let { r.doc.data.animations[it] }?.let { RigCritic.motion(r.doc.data, it) }
                        message = rep.summaryAr() + (mot?.let { "\n\n" + it.summaryAr() } ?: "")
                    }
                    if (r.doc.data.animations.isNotEmpty()) Chip("مسح الحركة") { anim?.let { r.doc.run("delete_animation", mapOf("animation" to it)) }; anim = null; rev++ }
                }
                if (r.doc.data.animations.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (n in r.doc.data.animations.keys) Chip(n, n == anim) { anim = n; time = 0f }
                }
            }
            item {
                SectionHeader("العظام (اضغط عظمة باللوحة أو هنا، واسحب يمين/يسار حتى تلفها وتنحط مفتاح)")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (b in r.doc.data.bones.filter { !it.name.startsWith("footTarget") }) Chip(b.label.ifBlank { b.name }, b.name == selected) { selected = b.name }
                }
                Text("${r.doc.data.bones.size} عظمة، ${r.doc.data.slots.size} جزء، ${r.doc.data.ik.size} قيد IK", color = p.text2, fontSize = 11.sp)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("حفظ كمشروع", "folder-plus", Modifier.weight(1f)) {
                        scope.launch {
                            try {
                                val pv = r.preview ?: RigProjects.Preview(r.title, r.doc.data, null, emptyMap(), ImportReport(), "شخصية شخبط الأصلية")
                                val e = withContext(Dispatchers.IO) { RigProjects.save(ctx, pv, r.doc.data, r.entryId) }
                                projects = RigProjects.list(ctx); message = "حُفظ «${e.name}» بكل عظامه وأجزائه وحركاته (قابل للتحرير)"
                            } catch (t: Throwable) { fail("حفظ مشروع عظام", t) }
                        }
                    }
                    PrimaryButton("تصدير فيديو", "film", Modifier.weight(1f)) {
                        if (busy != null) return@PrimaryButton
                        val a = anim?.let { r.doc.data.animations[it] }
                        if (a == null || a.duration <= 0f) { message = "ماكو حركة بعد. أضف حركة من المكتبة أو اكتب أمراً."; return@PrimaryButton }
                        exportRig(ctx, r, a, onBusy = { busy = it }, onProgress = { progress = it }, done = { message = it })
                    }
                }
                FormatPicker()
                if (r.design != null) TextButton({ scope.launch { message = withContext(Dispatchers.Default) { saveSheet(ctx, r.design) } } }) { Text("حفظ ورقة الشخصية (كل الزوايا والتعابير) للمعرض", color = p.accent, fontSize = 13.sp) }
            }
        }
        // ---------------- لقطة منفذة / إطار بإطار
        (stage as? Stage.Shot)?.let { s ->
            item {
                Card { Text(s.shot.plan.summaryAr(), color = p.text, fontSize = 12.sp, modifier = Modifier.padding(10.dp)) }
                TextButton({
                    scope.launch {
                        message = withContext(Dispatchers.Default) {
                            val d = CharacterBuilder.build(s.shot.design, s.shot.view)
                            RigCritic.motion(d, s.shot.clip.toAnimation("shot"), s.shot.plan.fps.toFloat(), s.shot.plan.loop).summaryAr()
                        }
                    }
                }) { Text("افحص الحركة بالعين الناقدة", color = p.accent, fontSize = 13.sp) }
                Spacer(Modifier.height(6.dp))
                FormatPicker()
                PrimaryButton("تصدير الفيديو والتحقق منه", "film") {
                    if (busy != null) return@PrimaryButton
                    exportShot(ctx, s.shot, onBusy = { busy = it }, onProgress = { progress = it }, done = { message = it })
                }
            }
        }
        (stage as? Stage.Fbf)?.let { f ->
            item {
                Card {
                    Column(Modifier.padding(10.dp)) {
                        Text("${f.title}: ${f.seq.drawings.size} رسم مستقل، ${f.seq.frameCount} إطار، ${"%.1f".format(f.seq.duration)} ث، ${f.seq.width}×${f.seq.height}${if (f.seq.loop) "، حلقة" else ""}", color = p.text, fontSize = 12.sp)
                        f.seq.timingChart().take(4).forEach { Text(it, color = p.text2, fontSize = 11.sp) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Chip("قشرة البصل", onion) { onion = !onion } }
                FormatPicker()
                PrimaryButton("تصدير الفيديو والتحقق منه", "film") {
                    if (busy != null) return@PrimaryButton
                    exportFbf(ctx, f, onBusy = { busy = it }, onProgress = { progress = it }, done = { message = it })
                }
            }
        }
        (stage as? Stage.Video)?.let { v ->
            item {
                Card {
                    Column(Modifier.padding(10.dp)) {
                        Text("فيديو «${v.v.name}»: ${v.v.frames} إطار، ${"%.1f".format(v.v.fps)} إطار/ث، ${v.v.width}×${v.v.height}، ${"%.1f".format(v.v.durationMs / 1000f)} ث", color = p.text, fontSize = 12.sp)
                        Text("كل الإطارات على الخط الزمني. استخرج الإطار الحالي أو تسلسلاً كصور PNG.", color = p.text2, fontSize = 11.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("استخراج هذا الإطار", "image", Modifier.weight(1f)) {
                        scope.launch { message = withContext(Dispatchers.IO) { extractFrames(ctx, v.v, videoIndex, 1) } }
                    }
                    PrimaryButton("استخراج 24 إطاراً من هنا", "images", Modifier.weight(1f)) {
                        scope.launch { busy = "أستخرج الإطارات…"; message = withContext(Dispatchers.IO) { extractFrames(ctx, v.v, videoIndex, 24) }; busy = null }
                    }
                }
            }
        }
        message?.let { m -> item { Card { Text(m, color = p.text, fontSize = 12.sp, modifier = Modifier.padding(10.dp)) } } }
        if (projects.isNotEmpty()) item {
            SectionHeader("مشاريع العظام المحفوظة")
            for (e in projects) Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(e.name, color = p.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                TextButton({ RigProjects.delete(e); projects = RigProjects.list(ctx); message = "حُذف المشروع «${e.name}»" }) { Text("حذف", color = Color(0xFFE05555), fontSize = 12.sp) }
            }
        }
        item { Spacer(Modifier.height(30.dp)) }
    }

    // ---------------- نافذة الخطة (§16): لا تنفيذ كبير قبل الموافقة
    pendingPlan?.let { plan ->
        AlertDialog(onDismissRequest = { pendingPlan = null },
            title = { Text("الخطة قبل التنفيذ", fontWeight = FontWeight.Bold) },
            text = { Text(plan.summaryAr(), fontSize = 13.sp) },
            confirmButton = {
                TextButton({
                    pendingPlan = null; busy = "أنفذ الخطة…"
                    scope.launch {
                        try {
                            stage = withContext(Dispatchers.Default) {
                                if (plan.method == Method.FBF) Stage.Fbf(plan.title, BloodDrop.sequence(BloodDrop.Spec(width = plan.width, height = plan.height, fps = plan.fps,
                                    seconds = plan.seconds.let { s -> (kotlin.math.round(s / 1.25f) * 1.25f).coerceAtLeast(1.25f) }, bounce = plan.params["bounce"] == "true")))
                                else Stage.Shot(BoneShot.fromPlan(plan))
                            }
                            time = 0f; playing = true
                            message = if (plan.method == Method.FBF && plan.params["liquid"] != "blood") "رسمت القطرة بأسلوب الدم الكثيف؛ إذا تريدها ماي قلّي حتى أغير اللون والشفافية" else "نُفذت الخطة. شغّل وشوف، وإذا عجبتك صدّرها."
                        } catch (t: Throwable) { fail("تنفيذ خطة تحريك", t) } finally { busy = null }
                    }
                }) { Text("موافق، نفّذ") }
            },
            dismissButton = { TextButton({ pendingPlan = null }) { Text("عدّل الأمر") } })
    }

    // ---------------- معاينة الاستيراد (§8)
    importPreview?.let { pv ->
        AlertDialog(onDismissRequest = { importPreview = null },
            title = { Text("معاينة «${pv.name}» قبل الإدراج", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(pv.report.summaryAr(), fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("الطبقات والأجزاء والأسماء والمواقع والألوان تبقى كما هي، ولا يُسطّح شيء. إذا الاسم موجود ينضاف رقم بدل الكتابة فوقه.", fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton({
                    importPreview = null
                    scope.launch {
                        try {
                            val e = withContext(Dispatchers.IO) { RigProjects.save(ctx, pv) }
                            projects = RigProjects.list(ctx)
                            stage = Stage.Rig(e.name, RigDocument(pv.data), null, pv.atlas, pv.bitmaps(), e.id, pv)
                            anim = pv.data.animations.keys.firstOrNull(); time = 0f; playing = anim != null
                            message = "استوردت «${e.name}».\n" + pv.report.summaryAr()
                        } catch (t: Throwable) { fail("حفظ مشروع مستورد", t) }
                    }
                }) { Text("أدرج") }
            },
            dismissButton = { TextButton({ importPreview = null }) { Text("إلغاء") } })
    }
}

private fun builtIn(d: CharacterDesign, v: View) = Stage.Rig(d.nameAr, RigDocument(CharacterBuilder.build(d, v)), d, null, emptyMap(), null, null)

private fun fpsOf(s: Stage) = when (s) { is Stage.Shot -> s.shot.plan.fps; is Stage.Fbf -> s.seq.fps; is Stage.Rig -> s.doc.data.fps.toInt().coerceAtLeast(1); is Stage.Video -> s.v.fps.toInt() }

private fun duration(s: Stage, anim: String?): Float = when (s) {
    is Stage.Rig -> anim?.let { s.doc.data.animations[it]?.duration } ?: 0f
    is Stage.Shot -> s.shot.plan.seconds
    is Stage.Fbf -> s.seq.duration
    is Stage.Video -> s.v.durationMs / 1000f
}

/** كاميرا تملأ اللوحة: للشخصيات الأصلية حسب طولها، وللمستورد حسب حدود وضعية الإعداد. */
private fun fitCamera(r: Stage.Rig, w: Int, h: Int): Camera {
    r.design?.let { return Camera(w, h, zoom = h * 0.78f / it.height, originY = h * 0.93f) }
    val sk = Skeleton(r.doc.data).apply { updateWorld() }
    val unit = Camera(w, h, originX = 0f, originY = 0f, zoom = 1f)
    var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
    for (it in RigRender.items(sk, unit)) {
        val xy = when (it) { is DrawItem.Tex -> it.xy; is DrawItem.Vec -> it.ink.cmds.mapNotNull { c -> (c as? com.mersam.art.Cmd.Move)?.p ?: (c as? com.mersam.art.Cmd.Line)?.p ?: (c as? com.mersam.art.Cmd.Cubic)?.p }.flatMap { listOf(it.x, it.y) }.toFloatArray(); else -> FloatArray(0) }
        for (k in xy.indices step 2) { minX = minOf(minX, xy[k]); maxX = maxOf(maxX, xy[k]); minY = minOf(minY, xy[k + 1]); maxY = maxOf(maxY, xy[k + 1]) }
    }
    if (minX > maxX) return Camera(w, h)
    val z = minOf(w * 0.9f / (maxX - minX).coerceAtLeast(1f), h * 0.9f / (maxY - minY).coerceAtLeast(1f))
    // مركز الحدود (بإحداثيات شاشة الكاميرا الواحدية: x = عالم، y = -عالم)
    val cx = (minX + maxX) / 2; val cyWorld = -(minY + maxY) / 2
    return Camera(w, h, cx = cx, cy = cyWorld, zoom = z, originX = w / 2f, originY = h / 2f)
}

@Composable
private fun RigCanvas(st: Stage, rev: Int, time: Float, anim: String?, selected: String?, showBones: Boolean, onion: Boolean, drag: Float,
                      onTap: (String?) -> Unit, onDrag: (Float) -> Unit, onDragEnd: () -> Unit) {
    val rigDraw = remember(st) { (st as? Stage.Rig)?.let { AndroidRig(it.atlas, it.pages) } ?: AndroidRig() }
    var lastCam by remember { mutableStateOf<Camera?>(null) }
    var lastSk by remember { mutableStateOf<Skeleton?>(null) }
    Canvas(Modifier.fillMaxWidth().aspectRatio(16f / 9f)
        .pointerInput(st, rev) {
            detectTapGestures { pos ->
                val sk = lastSk ?: return@detectTapGestures; val cam = lastCam ?: return@detectTapGestures
                val hit = sk.bones.filter { !it.data.name.startsWith("footTarget") }.minByOrNull { b -> hypot(cam.sx(b.world.tx) - pos.x, cam.sy(b.world.ty) - pos.y) }
                onTap(hit?.takeIf { hypot(cam.sx(it.world.tx) - pos.x, cam.sy(it.world.ty) - pos.y) < 60f }?.data?.name)
            }
        }
        .pointerInput(st, rev, selected) { detectDragGestures(onDragEnd = onDragEnd) { ch, d -> ch.consume(); onDrag(-d.x / 3f) } }
    ) {
        val w = size.width.toInt().coerceAtLeast(2); val h = size.height.toInt().coerceAtLeast(2)
        drawIntoCanvas { c ->
            val nc = c.nativeCanvas
            when (st) {
                is Stage.Rig -> {
                    val cam = fitCamera(st, w, h)
                    val sk = Skeleton(st.doc.data)
                    val a = anim?.let { st.doc.data.animations[it] }
                    fun poseAt(t: Float) { sk.setupPose(); a?.apply(sk, t, true); selected?.let { s -> if (drag != 0f) sk.findBone(s)?.let { it.rotation += drag } }; sk.updateWorld() }
                    if (onion && a != null) {
                        val fps = st.doc.data.fps
                        for (k in listOf(-2, -1, 1)) {
                            poseAt(time + k / fps * 3)
                            val tint = if (k < 0) 0x40E04040 else 0x4030A050
                            nc.saveLayerAlpha(0f, 0f, w.toFloat(), h.toFloat(), 90)
                            PrimCanvas.draw(nc, RigRender.items(sk, cam).filterIsInstance<DrawItem.Vec>().map { it.ink.copy(fill = it.ink.fill?.let { tint }, stroke = tint or 0x60000000) }, emptyList())
                            nc.restore()
                        }
                    }
                    poseAt(time)
                    rigDraw.draw(nc, RigRender.items(sk, cam))
                    lastCam = cam; lastSk = sk
                }
                is Stage.Shot -> {
                    val f = (time * st.shot.plan.fps).toInt() % maxOf(1, st.shot.plan.frames)
                    nc.save(); nc.scale(w / st.shot.cam.width.toFloat(), h / st.shot.cam.height.toFloat())
                    val pic = st.shot.picture(f); PrimCanvas.draw(nc, pic.inks, pic.labels)
                    nc.restore(); lastSk = null
                }
                is Stage.Fbf -> {
                    val f = (time * st.seq.fps).toInt()
                    nc.save(); nc.scale(w / st.seq.width.toFloat(), h / st.seq.height.toFloat())
                    st.seq.background?.let { nc.drawColor(it) }
                    val pic = if (onion) st.seq.onion(st.seq.drawingAt(f)) else st.seq.picture(f)
                    PrimCanvas.draw(nc, pic.inks, emptyList())
                    nc.restore(); lastSk = null
                }
                is Stage.Video -> {}
            }
        }
        // طبقة العظام فوق الرسم
        val sk = lastSk; val cam = lastCam
        if (showBones && sk != null && cam != null && st is Stage.Rig) {
            for (b in sk.bones) {
                if (b.data.name.startsWith("footTarget")) continue
                val o = Offset(cam.sx(b.world.tx), cam.sy(b.world.ty))
                val sel = b.data.name == selected
                if (b.data.length > 0f) drawLine(if (sel) Color(0xFFFF7A00) else Color(0xAA2B6CFF), o, Offset(cam.sx(b.tipX()), cam.sy(b.tipY())), strokeWidth = if (sel) 6f else 3f)
                drawCircle(if (sel) Color(0xFFFF7A00) else Color(0xCC2B6CFF), if (sel) 9f else 5f, o)
                drawCircle(Color.White, if (sel) 9f else 5f, o, style = Stroke(1.5f))
            }
        }
    }
}

// ---------------- التصدير

/** الصيغة المختارة للتصدير (تبقى طوال الجلسة). */
private var exportFormat by mutableStateOf(VideoFormat.MP4)

@Composable
private fun FormatPicker() {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("صيغة التصدير:", fontSize = 12.sp)
        VideoFormat.entries.forEach { f -> Chip(f.ar, exportFormat == f) { exportFormat = f } }
    }
}

private fun saveVideo(ctx: android.content.Context, f: File, name: String, seconds: Float, frames: Int, report: String): String {
    Works.get(ctx).addFile(name, if (f.extension == "zip") "frames" else "video", "استوديو العظام", f, durationMs = (seconds * 1000).toLong(), frames = frames)
    val phone = f.extension in setOf("mp4", "webm") && com.shakhbat.sceneui.publishToPhoneGallery(ctx, f, if (f.extension == "mp4") "video/mp4" else "video/webm")
    return "$report\nحُفظ «$name» في معرض الشخابيط" + if (phone) " وبمعرض الهاتف (Movies/ShakhbatStudio)." else "."
}

private fun exportRig(ctx: android.content.Context, r: Stage.Rig, a: Animation, onBusy: (String?) -> Unit, onProgress: (Int) -> Unit, done: (String) -> Unit) {
    val fps = r.doc.data.fps.toInt().coerceIn(6, 60)
    val frames = kotlin.math.ceil(a.duration * fps).toInt().coerceAtLeast(1)
    val w = 1280; val h = 720
    val fmt = exportFormat
    onBusy("أصدّر ${frames} إطار (${fmt.ar})…")
    Thread {
        val msg = try {
            val out = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "rig_${System.currentTimeMillis()}.${fmt.ext}")
            val sk = Skeleton(r.doc.data); val cam = fitCamera(r, w, h); val draw = AndroidRig(r.atlas, r.pages)
            val rep = AndroidRig.exportVideo(out, fmt, w, h, fps, frames, onProgress) { i, c, clear ->
                if (!clear) c.drawColor(0xFFF4EFE6.toInt()); sk.setupPose(); a.apply(sk, i / fps.toFloat(), false); sk.updateWorld(); draw.draw(c, RigRender.items(sk, cam))
            }
            saveVideo(ctx, out, "${r.title} - ${a.name}", frames / fps.toFloat(), frames, rep)
        } catch (e: Throwable) { ErrorCenter.report("استوديو العظام", "تصدير حركة عظام", e); "⚠ فشل التصدير: ${e.message}" }
        android.os.Handler(android.os.Looper.getMainLooper()).post { onBusy(null); onProgress(0); done(msg) }
    }.start()
}

private fun exportShot(ctx: android.content.Context, s: BoneShot, onBusy: (String?) -> Unit, onProgress: (Int) -> Unit, done: (String) -> Unit) {
    val plan = s.plan
    val fmt = exportFormat
    onBusy("أصدّر ${plan.frames} إطار ${plan.width}×${plan.height} (${fmt.ar})…")
    Thread {
        val msg = try {
            val out = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "shot_${System.currentTimeMillis()}.${fmt.ext}")
            // نصدّر بنصف الدقة إذا كانت 1080p حتى يبقى التصدير سريعاً على الهاتف، مع الحفاظ على النسبة
            val k = if (plan.width > 1280) 1280f / plan.width else 1f
            val w = (plan.width * k).toInt(); val h = (plan.height * k).toInt()
            val rep = AndroidRig.exportVideo(out, fmt, w, h, plan.fps, plan.frames, onProgress) { i, c, clear ->
                c.save(); c.scale(w / plan.width.toFloat(), h / plan.height.toFloat()); val pic = s.picture(i); if (!clear) pic.background?.let { c.drawColor(it) }; PrimCanvas.draw(c, pic.inks, pic.labels); c.restore()
            }
            saveVideo(ctx, out, plan.title, plan.seconds, plan.frames, rep)
        } catch (e: Throwable) { ErrorCenter.report("استوديو العظام", "تصدير لقطة", e); "⚠ فشل التصدير: ${e.message}" }
        android.os.Handler(android.os.Looper.getMainLooper()).post { onBusy(null); onProgress(0); done(msg) }
    }.start()
}

private fun exportFbf(ctx: android.content.Context, f: Stage.Fbf, onBusy: (String?) -> Unit, onProgress: (Int) -> Unit, done: (String) -> Unit) {
    val seq = f.seq
    val fmt = exportFormat
    onBusy("أصدّر ${seq.frameCount} إطار (${fmt.ar})…")
    Thread {
        val msg = try {
            val out = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "fbf_${System.currentTimeMillis()}.${fmt.ext}")
            val k = if (seq.width > 1280) 1280f / seq.width else 1f
            val w = (seq.width * k).toInt(); val h = (seq.height * k).toInt()
            val rep = AndroidRig.exportVideo(out, fmt, w, h, seq.fps, seq.frameCount, onProgress) { i, c, clear ->
                c.save(); c.scale(k, k); if (!clear) seq.background?.let { c.drawColor(it) }; PrimCanvas.draw(c, seq.picture(i).inks, emptyList()); c.restore()
            }
            saveVideo(ctx, out, f.title, seq.duration, seq.frameCount, rep + if (seq.loop) "\nالحلقة: آخر إطار يتصل بالأول (مفحوصة بالاختبارات)." else "")
        } catch (e: Throwable) { ErrorCenter.report("استوديو العظام", "تصدير إطار بإطار", e); "⚠ فشل التصدير: ${e.message}" }
        android.os.Handler(android.os.Looper.getMainLooper()).post { onBusy(null); onProgress(0); done(msg) }
    }.start()
}

/** ورقة الشخصية: كل الزوايا + التعابير + أشكال الفم، تُحفظ صورة PNG في المعرض. */
private fun saveSheet(ctx: android.content.Context, d: CharacterDesign): String = try {
    val W = 2400; val H = 1500
    val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val c = ACanvas(bmp); c.drawColor(0xFFF4EFE6.toInt())
    val draw = AndroidRig()
    View.entries.forEachIndexed { i, v ->
        val sk = Skeleton(CharacterBuilder.build(d, v)).apply { updateWorld() }
        draw.draw(c, RigRender.items(sk, Camera(W, H, originX = 170f + i * 330f, originY = 640f, zoom = 1.6f)))
        PrimCanvas.draw(c, emptyList(), listOf(com.mersam.art.Label(v.ar, 170f + i * 330f, 700f, 30f, 0xFF333333.toInt())))
    }
    listOf("rest", "smile", "laugh", "angry", "sad", "fear", "surprise").forEachIndexed { i, e ->
        val sk = Skeleton(CharacterBuilder.build(d, View.FRONT)); val pl = Player(sk).apply { set(0, Track(Motion.expression(e).toAnimation(e), false)) }; pl.pose(1f)
        draw.draw(c, RigRender.items(sk, Camera(W, H, originX = 180f + i * 330f, originY = 1420f, zoom = 1.45f)))
    }
    PrimCanvas.draw(c, emptyList(), listOf(com.mersam.art.Label("ورقة شخصية «${d.nameAr}» — ${d.personalityAr}", W / 2f, 60f, 34f, 0xFF222222.toInt(), bold = true)))
    val f = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "sheet_${d.id}_${System.currentTimeMillis()}.png")
    f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    Works.get(ctx).addFile("ورقة ${d.nameAr}", "image", "استوديو العظام", f, thumb = Bitmap.createScaledBitmap(bmp, 480, 300, true))
    bmp.recycle()
    "حفظت ورقة «${d.nameAr}» في المعرض (7 زوايا + 7 تعابير)."
} catch (e: Throwable) { ErrorCenter.report("استوديو العظام", "ورقة شخصية", e); "⚠ ${e.message}" }

private fun extractFrames(ctx: android.content.Context, v: RigProjects.VideoPreview, from: Int, count: Int): String {
    var saved = 0
    val dir = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "video_frames_${System.currentTimeMillis()}").apply { mkdirs() }
    for (i in from until minOf(v.frames, from + count)) {
        val b = RigProjects.videoFrame(ctx, v, i, 4096) ?: continue
        val f = File(dir, "%05d.png".format(i + 1)); f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (count == 1) Works.get(ctx).addFile("${v.name} إطار ${i + 1}", "image", "استيراد فيديو", f, thumb = Bitmap.createScaledBitmap(b, 320, (320f * b.height / b.width).toInt().coerceAtLeast(1), true))
        b.recycle(); saved++
    }
    return if (saved == 0) "⚠ تعذر استخراج الإطارات من هذا الفيديو" else "استخرجت $saved إطار PNG إلى: ${dir.absolutePath}"
}
