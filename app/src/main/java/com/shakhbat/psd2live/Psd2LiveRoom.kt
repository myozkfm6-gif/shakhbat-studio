package com.shakhbat.psd2live

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mersam.android.ui.Card
import com.mersam.android.ui.Chip
import com.mersam.android.ui.LocalPal
import com.mersam.android.ui.Page
import com.mersam.android.ui.Title
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** دمى جاهزة: ملفات .p2lrt صدّرها PSD2Live نفسه من مشاريع أمثلته (CC0) — tools/psd2live/export-rigs.sh. */
data class P2lSample(val asset: String, val title: String, val note: String)

val P2L_SAMPLES = listOf(
    P2lSample("psd2live/rigs/tml.p2lrt", "تي إم إل", "رمش وخمول وإيماء وهز رأس وفيزياء"),
    P2lSample("psd2live/rigs/ds.p2lrt", "السمكة السمينة", "مثال الحركات والفيزياء"),
    P2lSample("psd2live/rigs/star_lan.p2lrt", "ستار لان", "هيكل عظمي كامل: ذراعين وساعدين ورجلين وجذع"),
    P2lSample("psd2live/rigs/kirishima-mio.p2lrt", "كيريشيما ميو", "جسم كامل بطبقات"),
    P2lSample("psd2live/rigs/hiakari-inori.p2lrt", "هياكاري إينوري", "محاكاة معقدة: ذيل وشعر وملابس"),
    P2lSample("psd2live/rigs/ds-girl.p2lrt", "فتاة الحوت", "شخصية كاملة (CC-BY-NC: غير تجاري)"),
)

/** رقصات جاهزة داخل التطبيق (assets/psd2live/dances) ويا الدمية الي تناسبها. */
data class P2lDance(val asset: String, val title: String, val rig: String)
/** صفحة ثانية (شخصيات المحركات) تطلب فتح دمية معيّنة أول ما تنفتح الغرفة. */
object P2lOpen { @Volatile var asset: String? = null }

val P2L_DANCES = listOf(
    P2lDance("psd2live/dances/video-dance.p2ldance", "رقصة الفيديو", "psd2live/rigs/ds.p2lrt"),
    P2lDance("psd2live/dances/star_lan-video-dance.p2ldance", "رقصة ستار لان", "psd2live/rigs/star_lan.p2lrt"),
)

/**
 * غرفة PSD2Live: مشغّل PSD2Live الأصلي (p2l_runtime) يشغّل دمى .p2lrt على الهاتف: مقاطع الحركة، الفيزياء،
 * الرمش والتنفس والنظر، وكل المعاملات بمنزلقات. الرسم بالراسم البرمجي الأصلي للمشغل (نفس قواعد محرر PSD2Live).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Psd2LiveRoom(go: (Page) -> Unit) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    var rig by remember { mutableStateOf<P2lRig?>(null) }
    var title by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var clip by remember { mutableIntStateOf(-1) }
    var flags by remember { mutableIntStateOf(1 or 2 or 4) }
    var frame by remember { mutableStateOf<Bitmap?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    var showParams by remember { mutableStateOf(false) }
    val values = remember { mutableStateMapOf<Int, Float>() }
    var lookX by remember { mutableFloatStateOf(0f) }
    var lookY by remember { mutableFloatStateOf(0f) }
    var dance by remember { mutableLongStateOf(0L) }
    var danceTitle by remember { mutableStateOf("") }
    var danceAt by remember { mutableIntStateOf(0) }
    var orange by remember { mutableStateOf(true) }
    fun stopDance() { val d = dance; dance = 0L; if (d != 0L) P2lNative.danceFree(d); rig?.let { P2lNative.behaviors(it.handle, flags) } }

    fun open(bytes: ByteArray, name: String) {
        stopDance()
        rig?.close(); rig = null; error = null; values.clear()
        runCatching { P2lRig.load(bytes) }.onSuccess { r ->
            rig = r; title = name; clip = -1
            P2lNative.behaviors(r.handle, flags)
            if (r.clips.isNotEmpty()) { P2lNative.play(r.handle, 0); clip = 0 }
        }.onFailure { error = it.message }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }
            .onSuccess { open(it, uri.lastPathSegment?.substringAfterLast('/') ?: "دمية") }.onFailure { error = it.message }
    }
    fun startDance(dn: P2lDance) {
        if (rig == null || title != P2L_SAMPLES.firstOrNull { it.asset == dn.rig }?.title) {
            runCatching { ctx.assets.open(dn.rig).use { it.readBytes() } }.onSuccess { open(it, P2L_SAMPLES.firstOrNull { s -> s.asset == dn.rig }?.title ?: "دمية") }
        }
        val r = rig ?: return
        stopDance()
        val text = runCatching { ctx.assets.open(dn.asset).bufferedReader().use { it.readText() } }.getOrElse { error = "ما لگيت ${dn.asset}"; return }
        val d = P2lNative.danceLoad(r.handle, text)
        if (d == 0L) { error = P2lNative.lastError().ifBlank { "الرقصة ما تناسب هالدمية" }; return }
        error = null; danceTitle = dn.title; danceAt = 0; dance = d
    }
    DisposableEffect(Unit) { onDispose { stopDance(); rig?.close() } }

    // حلقة الرسم: تحديث المشغل بالزمن الحقيقي ورسمه ببفر واحد
    LaunchedEffect(rig, dance) {
        val r = rig ?: return@LaunchedEffect
        val d = dance
        val c = r.canvas
        val w = 720; val h = (w * (c[1] / c[0].coerceAtLeast(1f))).toInt().coerceIn(240, 1280)
        val buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        val bmps = arrayOf(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888), Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888))
        var last = 0L; var k = 0
        if (d != 0L) {
            // الرقصة: فريماتها بتوقيتها الأصلي (fps الملف)، وكل فريم ينطبق بالتسلسل حتى الفيزياء تبقى صح
            val n = P2lNative.danceFrames(d); val fps = P2lNative.danceFps(d)
            var start = 0L; var done = -1
            while (dance == d) {
                withFrameNanos { now ->
                    if (start == 0L) start = now
                    val target = (((now - start) / 1e9f) * fps).toInt()
                    var drew = false
                    while (done < target && dance == d) {
                        done++
                        val f = done % n
                        drew = P2lNative.danceStep(d, r.handle, f, buf, w, h)
                        danceAt = f
                    }
                    if (drew) { buf.rewind(); val b = bmps[k]; b.copyPixelsFromBuffer(buf); buf.rewind(); frame = b; k = 1 - k; tick++ }
                }
            }
            return@LaunchedEffect
        }
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 1f / 60 else ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
                P2lNative.lookAt(r.handle, lookX, lookY)
                P2lNative.update(r.handle, dt)
                if (P2lNative.render(r.handle, buf, w, h)) {
                    buf.rewind(); val b = bmps[k]; b.copyPixelsFromBuffer(buf); buf.rewind()
                    frame = b; k = 1 - k; tick++
                }
            }
        }
    }

    // دمية مطلوبة من صفحة ثانية (شخصيات المحركات): تنفتح أول ما تنفتح الغرفة
    LaunchedEffect(Unit) {
        val a = P2lOpen.asset ?: return@LaunchedEffect
        P2lOpen.asset = null
        val bytes = withContext(Dispatchers.IO) { runCatching { ctx.assets.open(a).use { it.readBytes() } }.getOrNull() }
        if (bytes == null) error = "ما لگيت $a" else open(bytes, P2L_SAMPLES.firstOrNull { it.asset == a }?.title ?: "دمية")
    }
    // بعد فتح دمية ننزل لبطاقتها حتى تبين الدمية والحركة بدون سحب (الأزرار فوك صارت صفوف أكثر)
    val scroll = rememberScrollState()
    var rigY by remember { mutableIntStateOf(-1) }
    LaunchedEffect(rig, rigY) { if (rig != null && rigY > 0) scroll.animateScrollTo(rigY) }
    // الرقصات الجاهزة: قبل فتح دمية تبين بالبطاقة الأولى، وبعد الفتح فوك معاينة الدمية حتى تبين وياها بدون سحب
    val dances: @Composable () -> Unit = {
            Text("رقصات جاهزة", color = p.text, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                P2L_DANCES.forEach { dn -> Chip((if (dance != 0L && danceTitle == dn.title) "▶ " else "💃 ") + dn.title) { startDance(dn) } }
                if (dance != 0L) Chip("⏹ وقّف الرقصة") { stopDance() }
                Chip(if (orange) "✓ خلفية برتقالية" else "خلفية برتقالية") { orange = !orange }
            }
    }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title("غرفة PSD2Live", "مشغّل PSD2Live الأصلي: دمى حية بالفيزياء والحركات")
        Card {
            Text(if (P2lNative.loaded) "المشغل ${runCatching { P2lNative.version() }.getOrDefault("")} جاهز" else "مكتبة المشغل ما انحملت على هذا الجهاز", color = p.text2, fontSize = 12.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                P2L_SAMPLES.forEach { s ->
                    Chip("🎭 ${s.title}") {
                        runCatching { ctx.assets.open(s.asset).use { it.readBytes() } }.onSuccess { open(it, s.title) }.onFailure { error = "ما لگيت ${s.asset}" }
                    }
                }
                Chip("📂 افتح ملف .p2lrt") { picker.launch(arrayOf("*/*")) }
                Chip("👥 شخصيات المحركات") { go(Page.ENGINE_CHARS) }
            }
            if (rig == null) dances()
            error?.let { Text("⚠️ $it", color = Color(0xFFEF4444), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
        }
        val r = rig
        if (r != null) {
            Box(Modifier.fillMaxWidth().onGloballyPositioned { rigY = it.positionInParent().y.toInt() }) { Card {
                Text(title, color = p.text, fontSize = 15.sp)
                dances()
                Box(
                    Modifier.fillMaxWidth().aspectRatio(r.canvas[0] / r.canvas[1].coerceAtLeast(1f)).clip(RoundedCornerShape(12.dp)).background(if (orange) Color(0xFFFF8C1A) else Color(0xFFF1F5F9))
                        .pointerInput(r) {
                            detectDragGestures(onDragEnd = { lookX = 0f; lookY = 0f }) { ch, _ ->
                                lookX = (ch.position.x / size.width * 2 - 1).coerceIn(-1f, 1f)
                                lookY = (1 - ch.position.y / size.height * 2).coerceIn(-1f, 1f)
                            }
                        }
                ) {
                    @Suppress("UNUSED_EXPRESSION") tick
                    frame?.let { Image(it.asImageBitmap(), contentDescription = title, modifier = Modifier.fillMaxSize()) }
                }
                if (dance != 0L) Text("💃 $danceTitle — فريم ${danceAt + 1}", color = p.text2, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                Text("اسحب على الدمية حتى تخليها تباوع وين إصبعك.", color = p.text2, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                if (r.clips.isNotEmpty()) {
                    Text("الحركات", color = p.text, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        r.clips.forEachIndexed { i, n -> Chip((if (clip == i) "▶ " else "") + n) { P2lNative.play(r.handle, i); clip = i } }
                        Chip("⏹ إيقاف") { P2lNative.play(r.handle, -1); clip = -1 }
                    }
                }
                Text("السلوكيات", color = p.text, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1 to "رمش", 2 to "تنفس", 4 to "نظر").forEach { (f, n) ->
                        Chip((if (flags and f != 0) "✓ " else "") + n) { flags = flags xor f; P2lNative.behaviors(r.handle, flags) }
                    }
                    Chip("↺ صفّر الفيزياء") { P2lNative.resetPhysics(r.handle) }
                    Chip(if (showParams) "إخفاء المعاملات" else "المعاملات (${r.params.size})") { showParams = !showParams }
                }
                if (showParams) r.params.forEach { pr ->
                    val v = values[pr.index] ?: pr.default
                    Text("${pr.name}: ${"%.2f".format(v)}", color = p.text2, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                    Slider(value = v.coerceIn(pr.min, pr.max), valueRange = pr.min..maxOf(pr.max, pr.min + 0.001f), onValueChange = {
                        values[pr.index] = it; P2lNative.setParameter(r.handle, pr.index, it)
                    })
                }
            } }
        }
        Card {
            Text("المصدر والترخيص", color = p.text, fontSize = 15.sp)
            Text("PSD2Live — المحرر GPL-3.0 والمشغل p2l_runtime ‏MIT، مبني من المصدر الأصلي بموافقة أصحابه. الدمى الجاهزة مصدّرة بأداة PSD2Live نفسها من أمثلته (CC0). ملفات .moc3 تحتاج مكتبة Cubism المغلقة، فما تنشغل هنا؛ افتحها بغرفة أياتسوري أو أومامو.", color = p.text2, fontSize = 12.sp)
        }
    }
}
