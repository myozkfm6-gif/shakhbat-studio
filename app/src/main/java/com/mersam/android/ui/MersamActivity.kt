package com.mersam.android.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mersam.android.diag.ErrorCenter
import com.mersam.android.prod.ProductionManager

/** أقسام التطبيق. */
enum class Page(val ar: String, val icon: String) {
    ROOMS_MAX("غرف max", "crown"), HOME("الرئيسية", "house"), LUZ("شخبط", "message-circle"), HARRIKHA("حَرِّكها", "circle-play"), CALL("مكالمة صوتية", "mic"), GALLERY("المعرض", "images"),
    CHAR_STUDIO("رسم شخصية", "user-round-pen"), KNOWLEDGE("المعرفة الفنية", "book-open"), DRAW("الاستوديو", "pen-tool"), PRODUCTION("الإنتاج", "film"), CENTER("المركز", "layers"),
    PROJECTS("المشاريع", "folder-open"), SCENES("المشاريع الجاهزة", "clapperboard"), ANIMATE("استوديو التحريك", "bone"), RIG("استوديو العظام", "bone"), VIDEO("استوديو الفيديو", "clapperboard"), CHARACTERS("الشخصيات", "users"), BACKGROUNDS("الخلفيات", "image"),
    SOUNDS("الأصوات", "music"), TEMPLATES("القوالب", "layout-template"), PROVIDERS("النماذج والاتصال", "plug"), TEAM("فريق الوكلاء", "users"), MEETING("غرفة الاجتماعات", "message-circle"), LAB("مختبر المتخصصين", "scan-eye"), PIXEL("استوديو البكسل", "grid-3x3"), PHYSICS("غرفة الفيزياء", "atom"), OPENBONE("غرفة العظام والتحريك", "bone"), OPENBONE_EDITOR("محرر OpenBone الكامل", "pen-tool"), HAYKAL("غرفة هيكل للعظام والأفلام", "bone"), HAYKAL_EDITOR("محرر هيكل", "pen-tool"), UMAMO("غرفة أومامو", "sparkles"), AYATSURI("غرفة أياتسوري", "drama"), PSD2LIVE("غرفة PSD2Live", "layers"), SYNFIG("غرفة سينفيغ", "spline"), ENGINE_CHARS("شخصيات المحركات", "users"), GAME_ASSETS("أصول الألعاب", "grid-3x3"), ENGINES("مركز المحركات", "cpu"), SETTINGS("الإعدادات", "settings"),
    HELP("المساعدة", "circle-help"), ERRORS("مركز الأخطاء", "bug"), ABOUT("حول وحقوق", "info");

    /** القسم الأب بشريط التنقل . */
    val section: Page get() = when (this) {
        HOME, LUZ, DRAW, PRODUCTION, CENTER, HARRIKHA, GALLERY, PROJECTS, ROOMS_MAX -> this
        CHAR_STUDIO, CALL -> LUZ
        RIG -> HARRIKHA
        KNOWLEDGE -> HARRIKHA
        OPENBONE, OPENBONE_EDITOR, HAYKAL, HAYKAL_EDITOR, UMAMO, AYATSURI, PSD2LIVE, SYNFIG, ENGINE_CHARS, ENGINES -> ROOMS_MAX
        ANIMATE, PIXEL, PHYSICS, GAME_ASSETS -> DRAW
        VIDEO, CHARACTERS, BACKGROUNDS, SOUNDS, TEMPLATES, SCENES -> PRODUCTION
        PROVIDERS, TEAM, MEETING, LAB, SETTINGS, HELP, ERRORS, ABOUT -> CENTER
    }
}

/** الواجهة الرئيسية لاستوديو مرسام: قشرة عربية من اليمين لليسار، وشريط تنقل قابل للتخصيص، وانتقالات سينمائية. */
class MersamActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ErrorCenter.init(this)
        ErrorCenter.trace("فتح التطبيق")
        enableEdgeToEdge()
        val mgr = ProductionManager.get(this)
        com.shakhbat.app.BotLink.start(this)
        com.shakhbat.app.AgentWork.init(this)   // قبل onStart حتى يحسب هاي الشاشة ظاهرة
        // مرة وحدة: صلاحية الإشعارات حتى يوصلك رد شخبط إذا طلعت من التطبيق وهو يفكر أو يرسم
        val np = getSharedPreferences("shakhbat_ui", MODE_PRIVATE)
        if (android.os.Build.VERSION.SDK_INT >= 33 && !np.getBoolean("asked_notif", false) &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            np.edit().putBoolean("asked_notif", true).apply()
            runCatching { requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 41) }
        }
        if (savedInstanceState == null) smokeHook(intent)
        if (com.vibetoon.BuildConfig.SMOKE && !smokeRx) {
            // اختبار المحاكي: بث يوصل حتى لو المحرر فوق الدردشة (am start ما يوصل لنشاط تحت نشاط singleTask)
            smokeRx = true
            val app = applicationContext
            androidx.core.content.ContextCompat.registerReceiver(app, object : android.content.BroadcastReceiver() {
                override fun onReceive(ctx: android.content.Context, i: Intent) { smokeExtras(app, i) }
            }, android.content.IntentFilter("com.shakhbat.SMOKE"), androidx.core.content.ContextCompat.RECEIVER_EXPORTED)
        }
        setContent {
            var look by remember { mutableStateOf(runCatching { Look.valueOf(mgr.settings.look) }.getOrDefault(Look.L)) }
            var ux by remember { mutableStateOf(Ux(mgr.settings.haptics, mgr.settings.reduceMotion)) }
            MersamTheme(look, ux) {
                Shell(onTheme = { look = it; mgr.settings.look = it.name; mgr.settings.darkTheme = it.dark }, onUx = { ux = it; mgr.settings.haptics = it.haptics; mgr.settings.reduceMotion = it.reduceMotion })
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); smokeHook(intent) }

    /** اختبار المحاكي فقط (BuildConfig.SMOKE): رسالة لشخبط أو فتح قسم عبر adb. */
    private fun smokeHook(i: Intent?) {
        if (!com.vibetoon.BuildConfig.SMOKE || i == null) return
        android.util.Log.i("MERSAM", "smoke hook page=${i.getStringExtra("mersam.page")} say=${i.getStringExtra("mersam.say")}")
        i.getStringExtra("mersam.page")?.let { n -> runCatching { Page.valueOf(n) }.getOrNull()?.let { pageRequest.value = it } }
        smokeExtras(applicationContext, i)
    }

    companion object {
        @Volatile private var smokeRx = false

        /** أوامر الفحص (نسخة SMOKE بس): رسالة لشخبط، صورة FreeImgGen، عدّ المعرض، فحص المزودين. */
        fun smokeExtras(c: android.content.Context, i: Intent) {
            if (!com.vibetoon.BuildConfig.SMOKE) return
            android.util.Log.i("MERSAM", "smoke extras say=${i.getStringExtra("mersam.say")}")
        i.getStringExtra("mersam.say")?.let { com.shakhbat.app.ArtistSession.get(c, i.getStringExtra("mersam.session") ?: "studio").send(it) }
        // ربط السيرفر برمز لمرة وحدة (نفس رمز /app بالبوت) حتى نفحص فريق الوكلاء الحقيقي
        i.getStringExtra("mersam.pair")?.let { blob -> Thread { android.util.Log.i("MERSAM", "pair " + runCatching { com.mersam.android.ai.ProviderStore.get(c).pairFrom("shakhbat-pair:$blob") }.fold({ "ok $it" }, { "fail ${it.message?.take(120)}" })) }.start() }
        if (i.getBooleanExtra("mersam.keyless", false)) com.mersam.android.ai.ProviderStore.get(c).setKeylessChain(true)
        if (i.hasExtra("mersam.snap")) com.shakhbat.app.ArtistSession.setSnapshotAllowed(c, i.getBooleanExtra("mersam.snap", false))
        // صورة مرجعية صناعية (دائرة حمرة على أبيض) حتى نفحص مسار رفع الصور بدون صور المستخدم
        if (i.getBooleanExtra("mersam.ref", false)) com.shakhbat.app.ArtistSession.get(c, i.getStringExtra("mersam.session") ?: "studio").attach(run {
            val b = android.graphics.Bitmap.createBitmap(256, 256, android.graphics.Bitmap.Config.ARGB_8888)
            val cv = android.graphics.Canvas(b); cv.drawColor(android.graphics.Color.WHITE)
            cv.drawCircle(128f, 128f, 80f, android.graphics.Paint().apply { color = android.graphics.Color.RED; isAntiAlias = true })
            java.io.ByteArrayOutputStream().also { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray() })
        i.getStringExtra("mersam.produce")?.let { com.mersam.android.prod.ProductionManager.get(c).send(it) }
        i.getStringExtra("mersam.img")?.let { com.shakhbat.app.ImageJobs.get(c).submit(it, "1:1") }
        if (i.hasExtra("mersam.works")) Thread {
            val w = com.shakhbat.data.Works.get(c); w.sync()
            val all = w.list(null, "", com.shakhbat.data.Works.Sort.NEWEST, null)
            android.util.Log.i("MERSAM", "works n=${all.size} kinds=${all.groupingBy { it.kind }.eachCount()} editable=${all.count { w.projectExists(it.projectId) }}")
        }.start()
        i.getStringExtra("mersam.scene")?.let { id -> Thread {
            val t0 = System.currentTimeMillis()
            val rep = runCatching { val sp = (com.shakhbat.scene.Projects.ALL + com.shakhbat.scene.Episodes.ALL).first { it.id == id }; com.shakhbat.sceneui.exportSceneBlocking(c, sp) }.getOrElse { "ERR " + it }
            android.util.Log.i("MERSAM", "scene export $id in ${(System.currentTimeMillis() - t0) / 1000}s -> ${rep.replace('\n', ' ')}")
        }.start() }
        i.getStringExtra("mersam.sceneproj")?.let { id -> Thread {
            val t0 = System.currentTimeMillis()
            val rep = runCatching {
                val sp = (com.shakhbat.scene.Projects.ALL + com.shakhbat.scene.Episodes.ALL).first { it.id == id }
                val r = com.shakhbat.sceneui.SceneToProject.convert(c, sp, 8)
                val d = com.vibetoon.data.ProjectRepository(c).load(r.projectId).getOrThrow()
                val img = d.media.filter { it.kind == com.vibetoon.domain.project.MediaKind.IMAGE }
                "OK layers=${img.size} names=${img.joinToString("|") { it.name }} cells=${img.sumOf { it.cells.size }} files=${r.files} mb=${r.bytes / 1048576} frames=${d.meta.durationFrames} audio=${d.media.any { it.kind == com.vibetoon.domain.project.MediaKind.AUDIO }}"
            }.getOrElse { "ERR " + it }
            android.util.Log.i("MERSAM", "sceneproj $id in ${(System.currentTimeMillis() - t0) / 1000}s -> $rep")
        }.start() }
        if (i.hasExtra("mersam.exportfmt")) Thread {
            // تصدير صناعي (دائرة تتحرك) بكل صيغة، ثم فحص الملف الناتج فعلياً
            for (f in com.shakhbat.rigui.VideoFormat.entries) {
                val out = java.io.File(c.cacheDir, "smoke_export.${f.ext}")
                val rep = runCatching {
                    com.shakhbat.rigui.AndroidRig.exportVideo(out, f, 320, 240, 12, 24) { k, cv, clear ->
                        if (!clear) cv.drawColor(android.graphics.Color.WHITE)
                        cv.drawCircle(40f + k * 10f, 120f, 30f, android.graphics.Paint().apply { color = android.graphics.Color.RED; isAntiAlias = true })
                    }
                }.getOrElse { "ERR " + it.message }
                android.util.Log.i("MERSAM", "export ${f.name} bytes=${out.length()} -> ${rep.replace('\n', ' ')}")
                out.delete()
            }
        }.start()
        if (i.hasExtra("mersam.probe")) Thread {
            // فحص المزودين البلا مفتاح فقط بنص الاختبار الثابت؛ ما ينرسل أي شي من بيانات المستخدم
            val st = com.mersam.android.ai.ProviderStore.get(c); st.setKeylessChain(true)
            for (pr in st.providers.filter { it.keyless }) android.util.Log.i("MERSAM", "probe ${pr.preset} -> ${runCatching { st.test(pr) }.getOrElse { "ERR " + it.message }}")
            android.util.Log.i("MERSAM", "probe end")
        }.start()
        }

        /** طلب فتح قسم من خارج الواجهة (اختبار المحاكي). */
        val pageRequest = kotlinx.coroutines.flow.MutableStateFlow<Page?>(null)
        /** وضع ملء الشاشة: يخفي العنوان والشريط السفلي (يستعمله محرر OpenBone). يرجع طبيعي عند تغيير الصفحة. */
        val immersive = kotlinx.coroutines.flow.MutableStateFlow(false)

        /** يفتح محرك الرسم الأصلي (المشاريع، أو مشروعاً محدداً). */
        fun openEditor(c: Context, projectId: String? = null) {
            c.startActivity(Intent(c, com.vibetoon.MainActivity::class.java).apply { projectId?.let { putExtra(com.vibetoon.MainActivity.EXTRA_OPEN, it) }; addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
        }
    }
}

private fun navPrefs(c: Context) = c.getSharedPreferences("shakhbat_nav", Context.MODE_PRIVATE)
/** التنقل الهجين: 5 أزرار سفلية ثابتة (الرئيسية، المشاريع، الاستوديو، شخبط، المعرض) + قائمة جانبية لكل الأقسام. */
fun navTabs(c: Context): List<Page> {
    fun read(k: String) = navPrefs(c).getString(k, null)?.split(',')?.mapNotNull { runCatching { Page.valueOf(it) }.getOrNull() }?.takeIf { it.isNotEmpty() }
    read("tabs3")?.let { return it }
    // ترقية: «غرف max» أول زر (يمين الشريط) وتنحفظ اختيارات المستخدم القديمة وراه
    val old = read("tabs2") ?: listOf(Page.HOME, Page.PROJECTS, Page.DRAW, Page.LUZ, Page.GALLERY)
    return (listOf(Page.ROOMS_MAX) + (old - Page.ROOMS_MAX)).take(6)
}
fun setNavTabs(c: Context, tabs: List<Page>) = navPrefs(c).edit().putString("tabs3", tabs.joinToString(",") { it.name }).apply()

@Composable
private fun Shell(onTheme: (Look) -> Unit, onUx: (Ux) -> Unit) {
    val ctx = LocalContext.current
    val p = LocalPal.current
    var page by rememberSaveable { mutableStateOf(Page.HOME) }
    var history by remember { mutableStateOf(listOf<Page>()) }
    var tabs by remember { mutableStateOf(navTabs(ctx)) }
    var menu by remember { mutableStateOf(false) }
    val go: (Page) -> Unit = { if (it != page) { MersamActivity.immersive.value = false; history = (history + page).takeLast(20); page = it; ErrorCenter.trace("فتح: ${it.ar}") }; menu = false }
    val full by MersamActivity.immersive.collectAsState()
    BackHandler(enabled = history.isNotEmpty() || menu || full) { if (menu) menu = false else if (MersamActivity.immersive.value) MersamActivity.immersive.value = false else { page = history.last(); history = history.dropLast(1) } }
    val ux = LocalUx.current
    val req by MersamActivity.pageRequest.collectAsState()
    LaunchedEffect(req) { req?.let { go(it); MersamActivity.pageRequest.value = null } }
    // كل قسم يحتفظ بحالته (التمرير، الحقول) عند التنقل: الرجوع إليه فوري بدون إعادة تحميل
    val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()

    Box(Modifier.fillMaxSize().background(p.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            if (!full) Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (page != page.section) { SpinButton("chevron-right", spin = false, size = 36.dp) { go(page.section) }; Spacer(Modifier.padding(start = 10.dp)) }
                Column(Modifier.weight(1f)) {
                    Text(if (page == Page.HOME) "شخبط" else page.ar, color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(if (page == Page.HOME) "فنان رقمي يرسم وياك ضربة ضربة" else "شخبط • ${page.section.ar}", color = p.text2, fontSize = 12.sp)
                }
                if (page == Page.HOME && com.shakhbat.ui.decorOn(androidx.compose.ui.platform.LocalContext.current)) { com.shakhbat.ui.SwordMark(Modifier.size(34.dp)); Spacer(Modifier.padding(start = 6.dp)) }
                SpinButton("menu", spin = false, size = 38.dp) { menu = !menu }
            }
            Box(Modifier.weight(1f)) {
                AnimatedContent(page, transitionSpec = {
                    (fadeIn(tween(ux.ms(180))) + slideInHorizontally(tween(ux.ms(200))) { -it / 28 }) togetherWith fadeOut(tween(ux.ms(110)))
                }, label = "page") { pg ->
                    holder.SaveableStateProvider(pg.name) {
                        Box(Modifier.fillMaxSize().padding(horizontal = if (full) 0.dp else 16.dp)) {
                            when (pg) {
                                Page.HOME -> com.shakhbat.ui.ShakhbatHome(go)
                                Page.LUZ -> com.shakhbat.ui.ArtistChatScreen("studio", com.shakhbat.ui.STUDIO_IDEAS, go)
                                Page.HARRIKHA -> com.shakhbat.ui.HarrikhaScreen(go)
                                Page.CALL -> com.shakhbat.ui.VoiceCallScreen()
                                Page.RIG -> com.shakhbat.rigui.RigStudioScreen(go)
                                Page.GALLERY -> com.shakhbat.ui.GalleryScreen(go)
                                Page.CHAR_STUDIO -> com.shakhbat.ui.CharacterStudioScreen(go)
                                Page.KNOWLEDGE -> com.shakhbat.ui.KnowledgeScreen()
                                Page.DRAW -> StudioScreen(Page.DRAW, go)
                                Page.PRODUCTION -> com.shakhbat.ui.ProductionHub(go)
                                Page.CENTER -> com.shakhbat.ui.CenterHub(go)
                                Page.PROJECTS -> ProjectsScreen(go)
                                Page.SCENES -> com.shakhbat.sceneui.ScenesScreen(go)
                                Page.ANIMATE -> StudioScreen(Page.ANIMATE, go)
                                Page.VIDEO -> VideoScreen(go)
                                Page.CHARACTERS -> com.shakhbat.ui.CharacterStudioScreen(go)
                                Page.BACKGROUNDS -> BackgroundsScreen(go)
                                Page.SOUNDS -> SoundsScreen()
                                Page.TEMPLATES -> TemplatesScreen(go)
                                Page.PROVIDERS -> ProvidersScreen()
                                Page.TEAM -> com.shakhbat.team.TeamScreen()
                                Page.MEETING -> com.shakhbat.team.MeetingScreen()
                                Page.LAB -> com.shakhbat.team.LabScreen(onOpenStudio = { go(Page.LUZ) })
                                Page.PIXEL -> com.shakhbat.pixel.PixelStudioScreen()
                                Page.PHYSICS -> com.shakhbat.physics.PhysicsRoom(onOpenStudio = { go(Page.LUZ) })
                                Page.OPENBONE -> com.shakhbat.openbone.OpenBoneRoom(go)
                                Page.OPENBONE_EDITOR -> com.shakhbat.openbone.OpenBoneEditorScreen(go)
                                Page.HAYKAL -> com.shakhbat.haykal.HaykalRoom(go)
                                Page.UMAMO -> com.shakhbat.umamo.UmamoRoom(go)
                                Page.AYATSURI -> com.shakhbat.ayatsuri.AyatsuriRoom(go)
                                Page.PSD2LIVE -> com.shakhbat.psd2live.Psd2LiveRoom(go)
                                Page.SYNFIG -> com.shakhbat.synfig.SynfigRoom(go)
                                Page.HAYKAL_EDITOR -> com.shakhbat.haykal.HaykalEditorScreen(go)
                                Page.ENGINE_CHARS -> com.shakhbat.characters.CharactersRoom(go)
                                Page.GAME_ASSETS -> com.shakhbat.physics.GameAssetsRoom()
                                Page.ENGINES -> com.shakhbat.pixel.EnginesHub(go)
                                Page.ROOMS_MAX -> com.shakhbat.pixel.RoomsMax(go)
                                Page.SETTINGS -> SettingsScreen(onTheme, onUx, onTabs = { tabs = it; setNavTabs(ctx, it) }, tabs)
                                Page.HELP -> HelpScreen()
                                Page.ERRORS -> ErrorsScreen()
                                Page.ABOUT -> AboutScreen()
                            }
                        }
                    }
                }
                if (menu) AllPagesMenu(page, go) { menu = false }
            }
            if (!full) com.shakhbat.ui.FloatingNav(tabs, page.section, go)
        }
    }
}

/** مجموعات القائمة الجانبية (كل الأقسام بدون استثناء، حتى ما تضيع أي ميزة). */
private val DRAWER_GROUPS: List<Pair<String, List<Page>>> = listOf(
    "الإبداع" to listOf(Page.ROOMS_MAX, Page.HOME, Page.LUZ, Page.CALL, Page.DRAW, Page.PIXEL, Page.PHYSICS, Page.OPENBONE, Page.OPENBONE_EDITOR, Page.HAYKAL, Page.UMAMO, Page.AYATSURI, Page.PSD2LIVE, Page.SYNFIG, Page.ENGINE_CHARS, Page.GAME_ASSETS, Page.ENGINES, Page.CHAR_STUDIO, Page.HARRIKHA),
    "التحريك والإنتاج" to listOf(Page.ANIMATE, Page.RIG, Page.VIDEO, Page.SCENES, Page.PRODUCTION),
    "الأصول" to listOf(Page.PROJECTS, Page.GALLERY, Page.CHARACTERS, Page.BACKGROUNDS, Page.SOUNDS, Page.TEMPLATES, Page.KNOWLEDGE),
    "النظام" to listOf(Page.CENTER, Page.PROVIDERS, Page.TEAM, Page.MEETING, Page.LAB, Page.SETTINGS, Page.ERRORS, Page.HELP, Page.ABOUT),
)

/** القائمة الجانبية: تنزلق من جهة البداية (اليمين بالعربي) وتغطي 82% من العرض، والباقي ظل يسدها عند اللمس. */
@Composable
private fun AllPagesMenu(current: Page, go: (Page) -> Unit, close: () -> Unit) {
    val p = LocalPal.current
    val ux = LocalUx.current
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val k by androidx.compose.animation.core.animateFloatAsState(if (shown) 1f else 0f, tween(ux.ms(220)), label = "drawer")
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.28f * k)).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { close() }) {
        Column(
            Modifier.fillMaxHeight().fillMaxWidth(0.82f)
                .graphicsLayer { translationX = (1f - k) * size.width * 1.05f; alpha = 0.4f + 0.6f * k }
                .clip(RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp)).background(p.surface)
                .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { }
                .verticalScroll(rememberScrollState()).padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(p.accent), contentAlignment = Alignment.Center) { LIcon("pen-tool", p.onAccent, 20.dp) }
                Spacer(Modifier.width(10.dp))
                Column { Text("شخبط", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold); Text("كل الأقسام", color = p.text2, fontSize = 12.sp) }
            }
            for ((title, pages) in DRAWER_GROUPS) {
                Text(title, color = p.text2, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                for (pg in pages) {
                    val sel = pg == current
                    val tint = if (pg == Page.LUZ) p.ai else p.accent
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (sel) tint.copy(alpha = 0.14f) else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { go(pg) }.padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        LIcon(pg.icon, if (sel) tint else p.text2, 20.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(pg.ar, color = if (sel) tint else p.text, fontSize = 15.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}

@Composable fun SectionHeader(text: String) { Text(text, color = LocalPal.current.text2, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)) }

@Composable fun Pill(text: String, color: androidx.compose.ui.graphics.Color) { Text(text, color = LocalPal.current.onAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(color).padding(horizontal = 8.dp, vertical = 3.dp)) }
