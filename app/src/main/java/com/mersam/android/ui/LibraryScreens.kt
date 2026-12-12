package com.mersam.android.ui

import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mersam.android.diag.ErrorCenter
import com.mersam.android.media.Audio
import com.mersam.android.media.Speech
import com.mersam.android.prod.ProductionManager
import com.mersam.art.Backgrounds
import com.mersam.art.Cast
import com.mersam.art.CharacterSpec
import com.mersam.art.FrameRenderer
import com.mersam.art.Poses
import com.mersam.art.Role
import com.mersam.art.Shot
import com.mersam.art.TimeOfDay
import com.mersam.makari.Mode
import com.mersam.makari.Production
import com.vibetoon.data.ProjectRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** يرسل طلباً لأدومي وينقل المستخدم لغرفته. */
private fun ask(mgr: ProductionManager, go: (Page) -> Unit, text: String) { mgr.send(text); go(Page.MAKARI) }

@Composable
fun ConfirmDialog(title: String, text: String, onYes: () -> Unit, onDismiss: () -> Unit) {
    val p = LocalPal.current
    AlertDialog(onDismissRequest = onDismiss, containerColor = p.surface, title = { Text(title, color = p.text) }, text = { Text(text, color = p.text2) },
        confirmButton = { TextButton({ onYes(); onDismiss() }) { Text("نعم، احذف", color = p.bad) } }, dismissButton = { TextButton(onDismiss) { Text("إلغاء", color = p.text) } })
}

// ───────────────────────── المشاريع ─────────────────────────

@Composable
fun ProjectsScreen(go: (Page) -> Unit) {
    val ctx = LocalContext.current
    val mgr = remember { ProductionManager.get(ctx) }
    val p = LocalPal.current
    val live by mgr.live.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    val prods = remember(live.version, tick) { mgr.store.list() }
    val repo = remember { ProjectRepository(ctx) }
    val projects = remember(live.version, tick) { runCatching { repo.list() }.getOrDefault(emptyList()) }
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("مشروع رسم جديد", "plus") { MersamActivity.openEditor(ctx) }
                PrimaryButton("اطلب من أدومي", "sparkles", color = p.ok) { go(Page.MAKARI) }
            }
        }
        item { SectionHeader("أعمال أدومي (${prods.size})") }
        if (prods.isEmpty()) item { Text("ماكو أعمال بعد. اكتب فكرة لأدومي.", color = p.text2) }
        items(prods, key = { "p" + it.id }) { pr ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { RecentRow(pr) { mgr.open(pr.id); go(Page.MAKARI) } }
                SpinButton("trash-2", spin = false, tint = p.bad, size = 38.dp) {
                    confirm = "تحذف «${pr.story.title}» وكل إطاراته؟ (المشروع القابل للتعديل يبقى بالمحرر)" to { if (live.production?.id == pr.id) mgr.stop(); mgr.store.delete(pr.id); tick++ }
                }
            }
        }
        if (prods.isNotEmpty()) item { Chip("حذف كل أعمال أدومي") { confirm = "تحذف كل أعمال أدومي (${prods.size})؟" to { mgr.stop(); prods.forEach { mgr.store.delete(it.id) }; tick++ } } }
        item { SectionHeader("مشاريع المحرر (${projects.size})") }
        items(projects, key = { "v" + it.id }) { m ->
            Card(onClick = { MersamActivity.openEditor(ctx, m.id) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val th = File(ctx.filesDir, "projects/${m.id}/thumb.png")
                    Box(Modifier.width(80.dp).clip(RoundedCornerShape(8.dp)).background(p.surface2)) { if (th.exists()) FileImage(th) else Box(Modifier.size(80.dp, 45.dp)) }
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(m.name, color = p.text, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text("${m.width}×${m.height} • ${m.fps} إطار/ث • ${m.durationFrames} إطار", color = p.text2, fontSize = 12.sp)
                    }
                    SpinButton("trash-2", spin = false, tint = p.bad, size = 36.dp) { confirm = "تحذف مشروع «${m.name}» نهائياً؟" to { repo.delete(m.id); tick++ } }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
    confirm?.let { (t, a) -> ConfirmDialog("تأكيد الحذف", t, a) { confirm = null } }
}

// ───────────────────────── استوديو الرسم / التحريك ─────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioScreen(kind: Page, go: (Page) -> Unit) {
    val ctx = LocalContext.current
    val mgr = remember { ProductionManager.get(ctx) }
    val p = LocalPal.current
    if (kind == Page.DRAW) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Card {
                    Column {
                        Title("محرك الرسم", "فرش، طبقات، تحديد، تعبئة، تحويل، نص، فلاتر، عظام، وتصدير — كل أدوات المحرك معرّبة.")
                        Spacer(Modifier.height(10.dp))
                        PrimaryButton("افتح لوحة الرسم", "pen-tool") { MersamActivity.openEditor(ctx) }
                    }
                }
            }
            item { SectionHeader("أدومي يرسم بالفرشاة قدامك") }
            item { Text("يفتح مشروع جديد بالمحرك ويرسم بنفسه: سكتش أزرق خفيف ← تلوين بالحبل ← حبر أسود بضغط متغير (حجم 8). كل ضربة حقيقية تكدر تعدلها أو تتراجع عنها.", color = p.text2, fontSize = 13.sp, lineHeight = 19.sp) }
            items(listOf(
                "ارسم أدومي واقف" to "أدومي نفسه",
                "ارسم أدومي ياكل بالمطبخ" to "وضعية: ياكل",
                "ارسم أدومي ومكاري بالحديقة" to "مشهد بخلفية وشخصيتين",
                "ارسم سكتش لأدومي يركض" to "سكتش بس، بلا تلوين",
                "ارسم بنت وقطة بالغرفة بالليل" to "مشهد ليلي",
            )) { (cmd, d) -> Card(onClick = { ask(mgr, go, cmd) }) { Column { Text(d, color = p.text); Text("«$cmd»", color = p.accent, fontSize = 12.sp) } } }
            item { SectionHeader("مستويات الرسم — اطلب أي مستوى من أدومي") }
            items(listOf(
                "ارسم سكتش أولي لأدومي يركض" to "سكتش أولي: أشكال هندسية وخط الحركة بالأزرق، بلا تلوين",
                "ارسم سكتش نظيف لمكاري واقف" to "سكتش نظيف: خطوط مثبتة بلا ألوان",
                "ارسم خطوط نهائية لأدومي ومكاري بالحديقة" to "خطوط نهائية: حبر أسود متناسق",
                "ارسم مكاري بالمطبخ ألوان مسطحة" to "ألوان مسطحة: كل منطقة بلونها المقفل",
                "ارسم أدومي ومكاري بالشارع وقت الغروب" to "رسم نهائي: ظل، إضاءة، خلفية كاملة",
            )) { (cmd, d) -> Card(onClick = { ask(mgr, go, cmd) }) { Column { Text(d, color = p.text); Text("«$cmd»", color = p.accent, fontSize = 12.sp) } } }
        }
    } else {
        var who by remember { mutableStateOf(Cast.ADOMI) }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Card {
                    Column {
                        Title("استوديو التحريك", "اختار شخصية وحركة: المعاينة هنا حية من المحرك، وزر «حرّك» يخلي مكاري يرسمها إطاراً بإطار ويطلعها فيديو ومشروع بطبقات.")
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Cast.ALL.forEach { c -> Chip(c.nameAr, selected = c.id == who.id) { who = c } }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PrimaryButton("جهزه للعظام", "bone") { ask(mgr, go, "جهز شخصية ${who.nameAr} للتحريك") }
                            PrimaryButton("الخط الزمني", "film", color = p.ok) { MersamActivity.openEditor(ctx) }
                        }
                    }
                }
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Poses.ALL.forEach { m ->
                        Column(Modifier.width(104.dp).clip(RoundedCornerShape(14.dp)).background(p.surface).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            LiveCharacter(who, m.id, modifier = Modifier.size(92.dp, 120.dp))
                            Text(m.ar, color = p.text, fontSize = 12.sp, maxLines = 1)
                            Chip("حرّك") { ask(mgr, go, "حرك ${who.nameAr} ${m.ar} فريم باي فريم") }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

// ───────────────────────── استوديو الفيديو ─────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoScreen(go: (Page) -> Unit) {
    val ctx = LocalContext.current
    val mgr = remember { ProductionManager.get(ctx) }
    val p = LocalPal.current
    val s = mgr.settings
    var res by remember { mutableStateOf("${s.width}x${s.height}") }
    var fps by remember { mutableIntStateOf(s.fps) }
    var formats by remember { mutableStateOf(s.formats) }
    var audio by remember { mutableStateOf(s.audio) }
    val live by mgr.live.collectAsState()
    val videos = remember(live.version) { mgr.store.list().filter { it.isMotion } }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card {
                Column {
                    Title("إعدادات الإخراج", "تنطبق على الإنتاجات الجديدة.")
                    SectionHeader("الدقة")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.mersam.makari.Output.RESOLUTIONS.forEach { (n, wh) -> Chip(n, selected = res == "${wh.first}x${wh.second}") { res = "${wh.first}x${wh.second}"; s.width = wh.first; s.height = wh.second } }
                    }
                    if (s.width >= 2560) Text("تنبيه: 2K و4K ثقيلة على الجهاز (ذاكرة ووقت). جربها على مقاطع قصيرة.", color = p.bad, fontSize = 12.sp)
                    SectionHeader("إطار بالثانية")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (com.mersam.makari.Output.FPS + listOf(6, 8)).distinct().sorted().forEach { f -> Chip("$f", selected = fps == f) { fps = f; s.fps = f } }
                    }
                    SectionHeader("الصيغ")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.mersam.makari.Output.FORMATS.forEach { (k, n) -> Chip(n, selected = k in formats) { formats = if (k in formats) formats - k else formats + k; s.formats = formats } }
                    }
                    SectionHeader("الصوت")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip("فيديو مع صوت", selected = audio) { audio = true; s.audio = true }
                        Chip("بدون صوت", selected = !audio) { audio = false; s.audio = false }
                    }
                }
            }
        }
        item { PrimaryButton("فيديو تجريبي: أدومي يتأخر عن المدرسة", "clapperboard") { ask(mgr, go, "أريد فيديو كرتوني عن أدومي ومكاري يروحون للمدرسة ويتأخر أدومي، مدته دقيقة، باللهجة العراقية. مكاري ابدأ الإنتاج") } }
        item { SectionHeader("الفيديوهات (${videos.size})") }
        items(videos, key = { it.id }) { pr -> Column { ProductionCard(pr, "", live.running && live.production?.id == pr.id, go); pr.videoPath?.let { Text("📁 $it", color = p.text2, fontSize = 11.sp) } } }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

// ───────────────────────── الشخصيات ─────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CharactersScreen(go: (Page) -> Unit) {
    val ctx = LocalContext.current
    val mgr = remember { ProductionManager.get(ctx) }
    val p = LocalPal.current
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("كل شخصية لها ملف هوية مقفل: النسب، شكل الرأس، الشعر، الملابس، وألوان بمعرّفات ثابتة. مكاري يستعملها بكل الإطارات بدون ما يغيرها.", color = p.text2, fontSize = 13.sp) }
        items(Cast.ALL, key = { it.id }) { c -> CharacterCard(c, mgr, go) }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CharacterCard(c: CharacterSpec, mgr: ProductionManager, go: (Page) -> Unit) {
    val p = LocalPal.current
    Card {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LiveCharacter(c, "idle", modifier = Modifier.size(96.dp, 130.dp))
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text(c.nameAr, color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("المعرّف: ${c.id} • بصمة الهوية: ${c.fingerprint().take(10)}", color = p.text2, fontSize = 11.sp)
                    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        c.palette.toSortedMap().forEach { (k, v) -> Box(Modifier.size(18.dp).clip(CircleShape).background(Color(v))) }
                    }
                }
            }
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("ورقة الشخصية كاملة") { ask(mgr, go, "جهز شخصية ${c.nameAr} للتحريك") }
                Chip("سكتش") { ask(mgr, go, "ارسم سكتش ل${c.nameAr} واقف") }
                Chip("صورة ملونة") { ask(mgr, go, "ارسم ${c.nameAr} بالحديقة") }
                Chip("يمشي") { ask(mgr, go, "حرك ${c.nameAr} وهو يمشي") }
            }
        }
    }
}

// ───────────────────────── الخلفيات ─────────────────────────

@Composable
fun BackgroundsScreen(go: (Page) -> Unit) {
    val ctx = LocalContext.current
    val mgr = remember { ProductionManager.get(ctx) }
    val p = LocalPal.current
    var time by remember { mutableStateOf(TimeOfDay.DAY) }
    val r = remember { FrameRenderer(640, 360) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { TimeOfDay.entries.forEach { t -> Chip(t.ar, selected = t == time) { time = t } } } }
        items(Backgrounds.ALL, key = { it.id }) { b ->
            Card(onClick = { ask(mgr, go, "ارسم أدومي ومكاري ب${b.ar}" + if (time == TimeOfDay.NIGHT) " بالليل" else if (time == TimeOfDay.SUNSET) " وقت الغروب" else "") }) {
                Column {
                    Box(Modifier.clip(RoundedCornerShape(10.dp))) {
                        PictureView(b.id + time, scale = 1f) { synchronized(r) { r.render(Shot("bg", b.ar, b.id, time, emptyList(), seconds = 1f), 0f).picture } }
                    }
                    Text(b.ar, color = p.text, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

// ───────────────────────── الأصوات ─────────────────────────

@Composable
fun SoundsScreen() {
    val ctx = LocalContext.current
    val p = LocalPal.current
    val scope = rememberCoroutineScope()
    var playing by remember { mutableStateOf<MediaPlayer?>(null) }
    var status by remember { mutableStateOf("") }
    fun play(f: File) { playing?.release(); playing = MediaPlayer().apply { setDataSource(f.path); setOnCompletionListener { it.release(); if (playing === it) playing = null }; prepare(); start() } }
    val sfx = listOf("alarm" to "منبه", "whoosh" to "هواء سريع", "thud" to "ضربة", "boing" to "قفزة مضحكة", "laugh" to "ضحكة", "rain" to "مطر")
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Title("المؤثرات الصوتية", "تتولد من المحرك وتنضاف للقطات تلقائياً.") }
        items(sfx) { (id, ar) ->
            Card(onClick = {
                scope.launch {
                    val f = File(ctx.cacheDir, "sfx_$id.wav")
                    withContext(Dispatchers.Default) { if (!f.exists()) Audio.writeWav(f, Audio.sfx(id)) }
                    runCatching { play(f) }.onFailure { ErrorCenter.report("الأصوات", "تعذر تشغيل المؤثر", it, ErrorCenter.Severity.WARNING) }
                }
            }) { Row(verticalAlignment = Alignment.CenterVertically) { LIcon("volume-2"); Spacer(Modifier.width(10.dp)); Text(ar, color = p.text) } }
        }
        item { SectionHeader("أصوات الشخصيات (نطق الجهاز)") }
        items(Cast.ALL, key = { it.id }) { c ->
            Card(onClick = {
                scope.launch {
                    status = "يولد صوت ${c.nameAr}…"
                    val f = File(ctx.cacheDir, "voice_${c.id}.wav")
                    val ok = withContext(Dispatchers.IO) {
                        runCatching { Speech(ctx).use { s -> if (!s.open()) error("محرك النطق العربي غير متوفر على الجهاز"); Audio.writeWav(f, s.say("هلا! آني ${c.nameAr}، شلونك؟", c.id, File(ctx.cacheDir, "tts_tmp.wav"))) } }
                    }
                    ok.onSuccess { status = ""; runCatching { play(f) } }.onFailure { status = it.message ?: "تعذر"; ErrorCenter.report("الأصوات", "تعذر توليد صوت الشخصية", it, ErrorCenter.Severity.WARNING) }
                }
            }) { Row(verticalAlignment = Alignment.CenterVertically) { LIcon("mic"); Spacer(Modifier.width(10.dp)); Text("صوت ${c.nameAr}", color = p.text) } }
        }
        if (status.isNotBlank()) item { Text(status, color = p.text2) }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

// ───────────────────────── القوالب ─────────────────────────

@Composable
fun TemplatesScreen(go: (Page) -> Unit) {
    val ctx = LocalContext.current
    val mgr = remember { ProductionManager.get(ctx) }
    val p = LocalPal.current
    val t = listOf(
        Triple("التأخير عن المدرسة", "فيديو دقيقة: أدومي يتأخر ومكاري يحاول يساعده، لهجة عراقية", "أريد فيديو كرتوني عن أدومي ومكاري يروحون للمدرسة ويتأخر أدومي، مدته دقيقة، باللهجة العراقية"),
        Triple("يوم ممطر", "فيديو قصير: المطر يفاجئهم بالشارع", "أريد فيديو كرتوني عن أدومي ومكاري بيوم ممطر مدته 30 ثانية"),
        Triple("السوق", "فيديو: يتسوقون ويصير موقف مضحك", "أريد فيديو كرتوني عن أدومي ومكاري بالسوق مدته 40 ثانية"),
        Triple("البحر", "فيديو عطلة على الساحل", "أريد فيديو كرتوني عن أدومي ومكاري بالبحر مدته 30 ثانية"),
        Triple("العيد", "فيديو تهنئة بالعيد", "أريد فيديو كرتوني عن أدومي ومكاري بالعيد مدته 30 ثانية"),
        Triple("ورقة شخصية", "Model Sheet ودوران وتعابير وعظام لمكاري", "جهز شخصية مكاري للتحريك"),
        Triple("دورة مشي", "أدومي يمشي إطاراً بإطار", "حرك أدومي وهو يمشي فريم باي فريم"),
        Triple("مشهد حوار", "أدومي ومكاري يتكلمون بالصف", "ارسم أدومي يتكلم ويا مكاري بالصف"),
        Triple("سكتش سريع", "خطوط بناء بدون تلوين", "ارسم سكتش لأدومي يركض"),
    )
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(t) { (n, d, cmd) -> Card(onClick = { ask(mgr, go, cmd + if (cmd.startsWith("أريد فيديو")) ". أدومي ابدأ" else "") }) { Column { Text(n, color = p.text, fontWeight = FontWeight.Bold); Text(d, color = p.text2, fontSize = 12.sp) } } }
        item { Spacer(Modifier.height(20.dp)) }
    }
}
