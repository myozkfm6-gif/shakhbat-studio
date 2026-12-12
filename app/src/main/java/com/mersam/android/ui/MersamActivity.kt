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
    HOME("الرئيسية", "house"), MAKARI("غرفة مكاري", "sparkles"), PROJECTS("المشاريع", "folder-open"), DRAW("استوديو الرسم", "pen-tool"),
    ANIMATE("استوديو التحريك", "bone"), VIDEO("استوديو الفيديو", "clapperboard"), CHARACTERS("الشخصيات", "users"), BACKGROUNDS("الخلفيات", "image"),
    SOUNDS("الأصوات", "music"), TEMPLATES("القوالب", "layout-template"), PROVIDERS("مزودو الذكاء", "plug"), SETTINGS("الإعدادات", "settings"),
    HELP("المساعدة", "circle-help"), ERRORS("مركز الأخطاء", "bug"), ABOUT("حول وحقوق", "info")
}

/** الواجهة الرئيسية لاستوديو مرسام: قشرة عربية من اليمين لليسار، وشريط تنقل قابل للتخصيص، وانتقالات سينمائية. */
class MersamActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ErrorCenter.init(this)
        ErrorCenter.trace("فتح التطبيق")
        enableEdgeToEdge()
        val mgr = ProductionManager.get(this)
        if (savedInstanceState == null) smokeHook(intent)
        setContent {
            var dark by remember { mutableStateOf(mgr.settings.darkTheme) }
            var ux by remember { mutableStateOf(Ux(mgr.settings.haptics, mgr.settings.reduceMotion)) }
            MersamTheme(dark, ux) {
                Shell(onTheme = { dark = it; mgr.settings.darkTheme = it }, onUx = { ux = it; mgr.settings.haptics = it.haptics; mgr.settings.reduceMotion = it.reduceMotion })
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); smokeHook(intent) }

    /** اختبار المحاكي فقط (BuildConfig.SMOKE): رسالة لمكاري أو فتح قسم عبر adb. */
    private fun smokeHook(i: Intent?) {
        if (!com.vibetoon.BuildConfig.SMOKE || i == null) return
        android.util.Log.i("MERSAM", "smoke hook page=${i.getStringExtra("mersam.page")} say=${i.getStringExtra("mersam.say")}")
        i.getStringExtra("mersam.page")?.let { n -> runCatching { Page.valueOf(n) }.getOrNull()?.let { pageRequest.value = it } }
        i.getStringExtra("mersam.say")?.let { ProductionManager.get(this).send(it) }
    }

    companion object {
        /** طلب فتح قسم من خارج الواجهة (اختبار المحاكي). */
        val pageRequest = kotlinx.coroutines.flow.MutableStateFlow<Page?>(null)

        /** يفتح محرك الرسم الأصلي (المشاريع، أو مشروعاً محدداً). */
        fun openEditor(c: Context, projectId: String? = null) {
            c.startActivity(Intent(c, com.vibetoon.MainActivity::class.java).apply { projectId?.let { putExtra(com.vibetoon.MainActivity.EXTRA_OPEN, it) }; addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
        }
    }
}

private fun navPrefs(c: Context) = c.getSharedPreferences("mersam_nav", Context.MODE_PRIVATE)
fun navTabs(c: Context): List<Page> = navPrefs(c).getString("tabs", null)?.split(',')?.mapNotNull { runCatching { Page.valueOf(it) }.getOrNull() }?.takeIf { it.isNotEmpty() }
    ?: listOf(Page.HOME, Page.MAKARI, Page.PROJECTS, Page.VIDEO, Page.CHARACTERS)
fun setNavTabs(c: Context, tabs: List<Page>) = navPrefs(c).edit().putString("tabs", tabs.joinToString(",") { it.name }).apply()

@Composable
private fun Shell(onTheme: (Boolean) -> Unit, onUx: (Ux) -> Unit) {
    val ctx = LocalContext.current
    val p = LocalPal.current
    var page by rememberSaveable { mutableStateOf(Page.HOME) }
    var history by remember { mutableStateOf(listOf<Page>()) }
    var tabs by remember { mutableStateOf(navTabs(ctx)) }
    var menu by remember { mutableStateOf(false) }
    val go: (Page) -> Unit = { if (it != page) { history = (history + page).takeLast(20); page = it; ErrorCenter.trace("فتح: ${it.ar}") }; menu = false }
    BackHandler(enabled = history.isNotEmpty() || menu) { if (menu) menu = false else { page = history.last(); history = history.dropLast(1) } }
    val ux = LocalUx.current
    val req by MersamActivity.pageRequest.collectAsState()
    LaunchedEffect(req) { req?.let { go(it); MersamActivity.pageRequest.value = null } }

    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("استوديو مرسام", color = p.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text(page.ar, color = p.accent, fontSize = 12.sp)
            }
            SpinButton("layers", size = 40.dp) { menu = !menu }
        }
        Box(Modifier.weight(1f)) {
            AnimatedContent(page, transitionSpec = {
                (fadeIn(tween(ux.ms(320))) + scaleIn(tween(ux.ms(360)), initialScale = 0.96f) + slideInHorizontally(tween(ux.ms(360))) { -it / 12 }) togetherWith fadeOut(tween(ux.ms(200)))
            }, label = "page") { pg ->
                Box(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
                    when (pg) {
                        Page.HOME -> HomeScreen(go)
                        Page.MAKARI -> MakariScreen(go)
                        Page.PROJECTS -> ProjectsScreen(go)
                        Page.DRAW -> StudioScreen(Page.DRAW, go)
                        Page.ANIMATE -> StudioScreen(Page.ANIMATE, go)
                        Page.VIDEO -> VideoScreen(go)
                        Page.CHARACTERS -> CharactersScreen(go)
                        Page.BACKGROUNDS -> BackgroundsScreen(go)
                        Page.SOUNDS -> SoundsScreen()
                        Page.TEMPLATES -> TemplatesScreen(go)
                        Page.PROVIDERS -> ProvidersScreen()
                        Page.SETTINGS -> SettingsScreen(onTheme, onUx, onTabs = { tabs = it; setNavTabs(ctx, it) }, tabs)
                        Page.HELP -> HelpScreen()
                        Page.ERRORS -> ErrorsScreen()
                        Page.ABOUT -> AboutScreen()
                    }
                }
            }
            if (menu) AllPagesMenu(page, go) { menu = false }
        }
        Row(Modifier.fillMaxWidth().background(p.surface).padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            for (t in tabs) {
                val sel = t == page
                SpinButton(t.icon, t.ar.split(' ').first(), tint = if (sel) Mersam.Ink else p.text2, bg = if (sel) p.accent else p.surface, size = 40.dp) { go(t) }
            }
        }
    }
}

@Composable
private fun AllPagesMenu(current: Page, go: (Page) -> Unit, close: () -> Unit) {
    val p = LocalPal.current
    Box(Modifier.fillMaxSize().background(p.bg.copy(alpha = 0.92f)).clickable { close() }) {
        Column(Modifier.padding(16.dp)) {
            Text("كل الأقسام", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Page.entries.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    row.forEach { pg -> SpinButton(pg.icon, pg.ar, tint = if (pg == current) Mersam.Ink else p.text, bg = if (pg == current) p.accent else p.surface2, size = 52.dp, modifier = Modifier.weight(1f)) { go(pg) } }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable fun SectionHeader(text: String) { Text(text, color = LocalPal.current.text2, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)) }

@Composable fun Pill(text: String, color: androidx.compose.ui.graphics.Color) { Text(text, color = Mersam.Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(color).padding(horizontal = 8.dp, vertical = 3.dp)) }
