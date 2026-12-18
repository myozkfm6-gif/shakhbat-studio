package com.shakhbat.physics

import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.viewinterop.AndroidView
import com.mersam.android.ai.ProviderStore
import com.mersam.android.diag.ErrorCenter
import com.mersam.android.ui.Card
import com.mersam.android.ui.Chip
import com.mersam.android.ui.LIcon
import com.mersam.android.ui.LocalPal
import com.mersam.android.ui.PrimaryButton
import com.mersam.util.JObj
import com.mersam.util.Json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** نظام فيزياء بالغرفة (نفس معرفات السيرفر). */
data class PhysSystem(val id: String, val ar: String, val en: String, val icon: String, val what: String, val status: String)

/** قائمة احتياطية لو السيرفر ما رد بعد؛ السيرفر هو المرجع (الحالة الصادقة لكل نظام). */
val PHYS_FALLBACK = listOf(
    PhysSystem("skeletal", "فيزياء العظام", "Skeletal", "bone", "", ""), PhysSystem("cloth", "القماش", "Cloth", "flag", "", ""),
    PhysSystem("hair", "الشعر", "Hair", "wind", "", ""), PhysSystem("softbody", "الأجسام الطرية", "Soft Body", "circle", "", ""),
    PhysSystem("muscle", "العضلات", "Muscle", "activity", "", ""), PhysSystem("rigid", "الأجسام الصلبة", "Rigid Body", "square", "", ""),
    PhysSystem("fluid", "السوائل", "Fluid", "droplets", "", ""), PhysSystem("wind", "الرياح", "Wind", "wind", "", ""),
    PhysSystem("fire", "النار والدخان", "Fire & Smoke", "flame", "", ""), PhysSystem("particles", "الجسيمات", "Particles", "sparkles", "", ""),
    PhysSystem("cartoon", "الفيزياء الكرتونية", "Cartoon", "circle-play", "", ""), PhysSystem("secondary", "الحركة الثانوية", "Secondary", "refresh-cw", "", ""),
    PhysSystem("ground", "التلامس الأرضي", "Ground Contact", "footprints", "", ""), PhysSystem("multi", "تعدد الشخصيات", "Multi-Character", "users", "", ""),
)

private val ICON_OK = setOf("bone", "wind", "circle", "activity", "square", "droplets", "flame", "sparkles", "circle-play", "refresh-cw", "footprints", "users")
private fun iconFor(id: String, server: String): String = when {
    server in ICON_OK -> server
    else -> PHYS_FALLBACK.firstOrNull { it.id == id }?.icon ?: "atom"
}

/** يقرا قائمة الأنظمة من رد /v1/physics/systems. */
fun parseSystems(o: JObj): List<PhysSystem> = o.objs("systems").map {
    PhysSystem(it.str("id"), it.str("ar"), it.str("en"), iconFor(it.str("id"), it.str("icon")), it.str("what"), it.str("status"))
}

/** المواد اللي تنعرض كشرائح (معرف ← اسم عربي). */
val PHYS_MATERIALS = listOf("silk" to "حرير", "cotton" to "قطن", "denim" to "جينز", "leather" to "جلد", "jelly" to "جلي", "rubber" to "مطاط",
    "wood" to "خشب", "metal" to "حديد", "stone" to "حجر", "water" to "ماي", "honey" to "عسل", "oil" to "زيت")

private data class Msg(val me: Boolean, val text: String)

/**
 * غرفة الفيزياء: المحاكاة تشتغل على السيرفر (محرك XPBD/PBF بالمعالج)، والتطبيق يعرض الفيديو ويعدل المشهد:
 * بالكلام («خلي الهوا أقوى»)، أو بالأدوات (منزلق الهوا والجاذبية، المواد، الكرتوني، عرض التصحيح، الجودة)، ويا تراجع واستكمال من الكاش،
 * وتصدير: فيديو للمعرض، إطارات بطبقات للاستوديو (تنعدل)، عظام وحركة JSON.
 */
@Composable
fun PhysicsRoom(onOpenStudio: () -> Unit = {}) {
    val ctx = LocalContext.current
    val p = LocalPal.current
    val scope = rememberCoroutineScope()
    val client = remember { ProviderStore.get(ctx).teamClient() }
    val session = remember { "app-" + (ctx.packageName.hashCode() and 0xffff) }
    var systems by remember { mutableStateOf(PHYS_FALLBACK) }
    val chat = remember { mutableStateListOf<Msg>() }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf<String?>(null) }
    var video by remember { mutableStateOf<File?>(null) }
    var simId by remember { mutableStateOf<String?>(null) }
    var stats by remember { mutableStateOf("") }
    var wind by remember { mutableStateOf(0f) }
    var gravity by remember { mutableStateOf(1f) }
    var quality by remember { mutableStateOf("preview") }
    var debug by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val tc = client ?: return@LaunchedEffect
        runCatching { withContext(Dispatchers.IO) { parseSystems(tc.physicsSystems()) } }.onSuccess { if (it.isNotEmpty()) systems = it }
    }

    /** يطبق نتيجة الغرفة: الرد، الفيديو، ومزامنة المنزلقات ويا المشهد الحقيقي. */
    fun apply(r: JObj) {
        if (!r.bool("ok", true)) { chat += Msg(false, "⚠️ " + r.str("say")); return }
        chat += Msg(false, r.str("say") + if (r.str("by") == "model") " (بالنموذج)" else "")
        r.obj("scene")?.let { sc ->
            wind = (sc.obj("wind")?.num("strength") ?: 0.0).toFloat()
            gravity = (sc.obj("gravity")?.num("scale") ?: 1.0).toFloat()
        }
        r.strOrNull("sim_id")?.let { simId = it }
        if (r.numOrNull("frames") != null) stats = "${r.num("seconds")} ث · ${r.int("frames")} إطار · محاكاة ${"%.1f".format(r.num("ms") / 1000)} ث"
        r.strOrNull("mp4_b64")?.let { b ->
            val f = File(ctx.cacheDir, "physics_${System.currentTimeMillis()}.mp4")
            f.writeBytes(java.util.Base64.getDecoder().decode(b))
            ctx.cacheDir.listFiles { x -> x.name.startsWith("physics_") && x != f }?.forEach { it.delete() }
            video = f
        }
    }

    fun call(label: String, mine: String?, block: (com.shakhbat.team.TeamClient) -> JObj) {
        val tc = client ?: run { chat += Msg(false, "⚠️ الغرفة تحتاج سيرفر شخبط. اربطه من «النماذج والاتصال» أو /app بالبوت."); return }
        if (busy != null) return
        mine?.let { chat += Msg(true, it) }
        scope.launch {
            busy = label
            runCatching { withContext(Dispatchers.IO) { block(tc) } }
                .onSuccess { apply(it) }
                .onFailure { e -> ErrorCenter.report("غرفة الفيزياء", label, e, ErrorCenter.Severity.WARNING); chat += Msg(false, "⚠️ " + ErrorCenter.mask(e.message ?: e.javaClass.simpleName)) }
            busy = null
        }
    }

    fun ops(list: List<Map<String, Any?>>, label: String) =
        call(label, null) { it.physicsChat(session, ops = list, quality = quality, debug = debug) }

    fun export(kind: String) {
        val tc = client ?: return
        val id = simId ?: run { chat += Msg(false, "شغّل محاكاة أول."); return }
        if (busy != null) return
        scope.launch {
            busy = "دا أصدّر…"
            runCatching {
                withContext(Dispatchers.IO) {
                    val out = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "physics_export").apply { mkdirs() }
                    val base = "physics_${id}"
                    when (kind) {
                        "video" -> {
                            val r = tc.physicsExport(id, listOf("mp4"), debug = debug)
                            val f = File(out, "$base.mp4").apply { writeBytes(java.util.Base64.getDecoder().decode(r.str("mp4_b64"))) }
                            com.shakhbat.data.Works.get(ctx).addFile("فيزياء ${selected ?: ""}".trim(), "video", "غرفة الفيزياء", f,
                                durationMs = (r.num("seconds") * 1000).toLong(), frames = r.int("frames"))
                            val phone = com.shakhbat.sceneui.publishToPhoneGallery(ctx, f, "video/mp4")
                            "✓ انحفظ الفيديو بمعرض الشخابيط" + if (phone) " وبمعرض الهاتف." else "."
                        }
                        "frames" -> {
                            val r = tc.physicsExport(id, listOf("frames"), asJob = true)
                            com.shakhbat.app.ArtistSession.get(ctx, "studio").sendTeamJob(r.str("job_id"), "فيزياء ← إطارات")
                            "✓ انضافت إطارات المحاكاة للوحة شخبط بطبقة لكل جسم؛ كل إطار ينعدل."
                        }
                        "bones" -> {
                            val r = tc.physicsExport(id, listOf("bones"))
                            val f = File(out, "$base.rig.json").apply { writeText(Json.write(r.obj("bones")?.m ?: emptyMap<String, Any?>())) }
                            com.shakhbat.ui.shareFile(ctx, f, "application/json")
                            "✓ العظام (shakhbat-rig) انحفظت: ${f.name}"
                        }
                        else -> {
                            val r = tc.physicsExport(id, listOf("motion"))
                            val f = File(out, "$base.motion.json").apply { writeText(Json.write(r.obj("motion")?.m ?: emptyMap<String, Any?>())) }
                            com.shakhbat.ui.shareFile(ctx, f, "application/json")
                            "✓ بيانات الحركة انحفظت: ${f.name}"
                        }
                    }
                }
            }.onSuccess { chat += Msg(false, it) }
                .onFailure { e -> ErrorCenter.report("غرفة الفيزياء", "تصدير $kind", e, ErrorCenter.Severity.WARNING); chat += Msg(false, "⚠️ " + (e.message ?: "تعذر التصدير")) }
            busy = null
        }
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LIcon("atom", Color(0xFF14B8A6), 26.dp); Spacer(Modifier.width(8.dp))
                    Text("غرفة الفيزياء · Physics Room", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                Text("محاكاة حقيقية على سيرفرك (قيود XPBD، سوائل PBF، جسيمات)، مو مؤثرات جاهزة. اطلب بالكلام أو بالأدوات، والنتيجة تنعدل وتنصدر للاستوديو.",
                    color = p.text2, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
        item {
            Card {
                Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(Color(0xFFF6F1E7)), contentAlignment = Alignment.Center) {
                    val v = video
                    if (v != null) {
                        AndroidView(factory = { c -> VideoView(c).apply { setOnPreparedListener { mp -> mp.isLooping = true; start() } } },
                            update = { vv -> if (vv.tag != v.path) { vv.tag = v.path; vv.setVideoURI(Uri.fromFile(v)) } }, modifier = Modifier.fillMaxWidth().aspectRatio(1f))
                    } else Text(if (client == null) "اربط سيرفر شخبط حتى تشتغل الغرفة" else "اختار نظام أو اكتب طلبك", color = Color(0xFF6B6B6B), fontSize = 13.sp)
                    busy?.let { b ->
                        Box(Modifier.align(Alignment.BottomCenter).padding(8.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xCC1F1F1F)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Text("⏳ $b", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
                if (stats.isNotBlank()) Text(stats, color = p.text2, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item {
            Text("الأنظمة (${systems.size})", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            systems.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                    row.forEach { s ->
                        val on = selected == s.id
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) Color(0x3314B8A6) else p.surface2).clickable(enabled = busy == null) {
                            selected = s.id
                            call("دا أحاكي ${s.ar}…", "▶ ${s.ar}") { it.physicsChat(session, preset = s.id, quality = quality, debug = debug) }
                        }.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LIcon(s.icon, Color(0xFF14B8A6), 20.dp); Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(s.ar, color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    Text(s.en, color = p.text2, fontSize = 10.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        item {
            Card {
                Text("أدوات المشهد", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("الهوا: ${wind.toInt()}", color = p.text2, fontSize = 12.sp)
                Slider(value = wind, onValueChange = { wind = it }, valueRange = 0f..900f,
                    onValueChangeFinished = { ops(listOf(mapOf("op" to "set", "path" to "wind.strength", "value" to wind.toDouble())), "دا أغير الهوا…") })
                Text("الجاذبية: ×${"%.2f".format(gravity)}", color = p.text2, fontSize = 12.sp)
                Slider(value = gravity, onValueChange = { gravity = it }, valueRange = 0f..3f,
                    onValueChangeFinished = { ops(listOf(mapOf("op" to "set", "path" to "gravity.scale", "value" to gravity.toDouble())), "دا أغير الجاذبية…") })
                Text("المادة", color = p.text2, fontSize = 12.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PHYS_MATERIALS.forEach { (k, v) -> Chip(v) { ops(listOf(mapOf("op" to "material", "material" to k)), "دا أغير المادة…") } }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("كرتوني") { ops(listOf("squash" to 1.0, "stretch" to 1.0, "hang" to 0.6, "anticipation" to 0.5, "smear" to 0.5).map { (k, v) -> mapOf("op" to "set", "path" to "cartoon.$k", "value" to v) }, "دا أخليه كرتوني…") }
                    Chip("واقعي") { ops(listOf("squash", "stretch", "hang", "anticipation", "smear").map { mapOf("op" to "set", "path" to "cartoon.$it", "value" to 0) }, "دا أخليه واقعي…") }
                    Chip("عرض التصحيح", debug) { debug = !debug; ops(listOf(mapOf("op" to "set", "path" to "debug", "value" to debug)), "دا أبدل عرض التصحيح…") }
                    Chip("معاينة خفيفة", quality == "preview") { quality = "preview" }
                    Chip("جودة كاملة", quality == "full") { quality = "full" }
                }
            }
        }
        item {
            Card {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    Chip("↶ تراجع") { call("دا أرجع خطوة…", "↶ تراجع") { it.physicsChat(session, undo = true, quality = quality, debug = debug) } }
                    Chip("⏩ كمّل ثانيتين") { val id = simId; if (id != null) call("دا أكمل من الكاش…", "⏩ كمّل") { it.physicsResume(id, 2.0) } }
                    Chip("🎬 فيديو للمعرض") { export("video") }
                    Chip("✏️ إطارات للاستوديو") { export("frames") }
                    Chip("🦴 عظام") { export("bones") }
                    Chip("📈 بيانات الحركة") { export("motion") }
                }
                if (chat.lastOrNull()?.text?.contains("للوحة شخبط") == true) PrimaryButton("افتح اللوحة", "pen-tool", Modifier.padding(top = 8.dp)) { onOpenStudio() }
            }
        }
        item {
            Card {
                Text("كلم وكيل الفيزياء", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                chat.takeLast(12).forEach { m ->
                    Text((if (m.me) "إنت: " else "🏀 ") + m.text, color = if (m.me) p.text else Color(0xFF0F766E), fontSize = 13.sp, lineHeight = 18.sp,
                        modifier = Modifier.padding(vertical = 3.dp))
                }
                OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(), placeholder = { Text("مثال: ستارة بالهوا، ماي عسل ينكب، خلي الهوا أقوى") }, maxLines = 3)
                PrimaryButton("أرسل", "send", Modifier.padding(top = 6.dp), enabled = busy == null && input.isNotBlank()) {
                    val q = input.trim(); input = ""
                    call("دا أفهم وأحاكي…", q) { it.physicsChat(session, q, quality = quality, debug = debug) }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ستارة بالهوا", "ماي ينكب", "جلي يطيح", "شخصية تمشي", "نار مخيم ويا ثلج", "خليه كرتوني", "جاذبية القمر").forEach { s ->
                        Chip(s) { call("دا أفهم وأحاكي…", s) { it.physicsChat(session, s, quality = quality, debug = debug) } }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(90.dp)) }
    }
}
