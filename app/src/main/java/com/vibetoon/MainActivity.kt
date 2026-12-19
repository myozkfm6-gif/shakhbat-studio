package com.vibetoon

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.vibetoon.ui.projects.coachSession
import com.vibetoon.ui.motion.AlertDialog
import androidx.compose.material3.MaterialTheme
import com.vibetoon.ui.i18n.Text
import com.vibetoon.ui.theme.AppSettings
import com.vibetoon.ui.theme.LocalAppSettings
import com.vibetoon.ui.theme.VibeTheme
import com.vibetoon.ui.theme.WelcomeDialog
import com.vibetoon.ui.theme.isDarkNow
import com.vibetoon.ui.i18n.localizedContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibetoon.ui.AppViewModel
import com.vibetoon.ui.MainScreen
import com.vibetoon.ui.MainViewModel
import com.vibetoon.ui.Screen
import com.vibetoon.ui.projects.ProjectsScreen

class MainActivity : ComponentActivity() {
    private val app: AppViewModel by viewModels()
    private val editor: MainViewModel by viewModels()
    private lateinit var settings: AppSettings
    /** Спринт 41: разрешение на уведомление о фоновом импорте/экспорте (Android 13+); без него работа всё равно идёт. */
    private val notifPermission = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }

    /** Физическая клавиатура: срабатывает, только если клавишу не взял сам экран (поле ввода, кнопка). */
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (app.screen.value is Screen.Editor && event.repeatCount == 0) {
            val a = com.vibetoon.domain.Hotkeys.mapCustom(keyCode, event.isCtrlPressed, event.isShiftPressed, if (::settings.isInitialized) settings.hotkeys.toMap() else emptyMap())
            if (a != null) { editor.onHotkey(a); return true }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun hideSystemBars() {
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
    }

    override fun onPause() {
        super.onPause()
        // Пакет 27: экспорт идёт по задаче GL-потока на кадр - пауза поверхности ждёт не дольше одного кадра,
        // экспорт останавливается на текущем кадре и продолжается после возврата (раньше он отменялся).
        com.vibetoon.render.RenderHost.view?.onPause()
    }

    override fun onStart() {
        super.onStart()
        com.vibetoon.work.BackgroundWork.setAppVisible(this, true)   // спринт 56: итог в шторке снимается, «ждёт» - тоже
    }

    override fun onStop() {
        com.vibetoon.work.BackgroundWork.setAppVisible(this, false)
        super.onStop()
    }

    /**
     * Спринт 56: нажатие на уведомление экспорта приходит сюда (singleTask) - в то же окно с тем же редактором, а не во
     * второй экземпляр приложения с экраном проектов.
     */
    companion object {
        /** مرسام: معرّف مشروع يفتح مباشرة بالمحرر. */
        const val EXTRA_OPEN = "mersam.open"
        /** شخبط: مشروع جديد يرسم بيه شخبط الخطة المنتظرة في [com.shakhbat.paint.LivePainter.pending]. */
        const val EXTRA_PAINT = "shakhbat.paint"
        /** شخبط: ملف (PSD شخصية من مكتبة الشخصيات) يُستورد كمشروع جديد بطبقاته، بنفس مسار «استيراد» بشاشة المشاريع. */
        const val EXTRA_IMPORT = "shakhbat.import"
    }

    /** شخبط: مهمة رسم جديدة على المشروع المفتوح نفسه (تصحيح موضعي وهو فاتح المحرر). */
    private val paintTick = kotlinx.coroutines.flow.MutableStateFlow(0)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWorkIntent(intent)
    }

    /** Спринт 56: из уведомления: если редактор этого проекта уже закрыт, открыть проект (там же окно итога). */
    private fun handleWorkIntent(intent: android.content.Intent?) {
        // مرسام: فتح مشروع محدد من غرفة شخبط
        intent?.getStringExtra(EXTRA_OPEN)?.let { pid -> intent.removeExtra(EXTRA_OPEN); app.openIfExists(pid); return }
        intent?.getStringExtra(EXTRA_IMPORT)?.let { u ->
            intent.removeExtra(EXTRA_IMPORT)
            val uri = android.net.Uri.parse(u)
            if (app.screen.value is Screen.Editor) editor.closeProject { app.goProjects(); app.importBackup(uri) } else app.importBackup(uri)
            return
        }
        if (intent?.getBooleanExtra(EXTRA_PAINT, false) == true) {
            intent.removeExtra(EXTRA_PAINT)
            val job = com.shakhbat.paint.LivePainter.pending ?: return
            val pid = job.projectId
            if (pid != null) {
                // تصحيح أو استكمال: نفس المشروع بطبقاته
                val cur = app.screen.value
                if (cur is Screen.Editor && cur.id == pid) { paintTick.value++; return }
                if (cur is Screen.Editor) editor.closeProject { app.goProjects(); app.openIfExists(pid) } else app.openIfExists(pid)
                return
            }
            val spec = com.vibetoon.domain.project.NewProjectSpec(job.title, job.doc.width, job.doc.height, 12, (job.background.toLong() and 0xFFFFFFFFL))
            if (app.screen.value is Screen.Editor) editor.closeProject { app.goProjects(); app.create(spec) } else app.create(spec)
            return
        }
        if (intent?.action != com.vibetoon.work.BackgroundWorkService.ACTION_OPEN) return
        com.vibetoon.work.BackgroundWork.clearResult(this)
        val pid = intent.getStringExtra(com.vibetoon.work.BackgroundWorkService.EXTRA_PROJECT) ?: return
        if (app.screen.value is Screen.Projects) app.openIfExists(pid)
    }

    /** Спринт 56: смена размера окна, темы, клавиатуры больше не пересоздаёт экран (и не обрывает экспорт). */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        hideSystemBars()
    }

    override fun onDestroy() {
        com.vibetoon.work.BackgroundWork.requestNotificationPermission = null   // спринт 41: без утечки Activity
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        editor.onTrimMemory(level)   // спринт 31: кэш рисунков покадровых слоёв отдаёт память
        app.onTrimMemory(level)      // спринт 52: и превью экрана проектов
    }

    override fun onResume() {
        super.onResume()
        com.vibetoon.render.RenderHost.view?.onResume()
        editor.restoreCaches()
        app.restoreCaches()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    /** Спринт 66: версия OpenGL ES, которую сообщает устройство (0x00030000 = 3.0; 0 - неизвестно). */
    private fun glEsVersion(): Int = runCatching {
        (getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).deviceConfigurationInfo.reqGlEsVersion
    }.getOrDefault(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Edge-to-Edge: окно занимает весь физический экран (в том числе область вывыреза камеры), системные панели прозрачные
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (android.os.Build.VERSION.SDK_INT >= 30) android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    else android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true; isAppearanceLightNavigationBars = true
            // Immersive Sticky: системные панели скрыты, по свайпу от края появляются поверх интерфейса и сами прячутся
            systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        hideSystemBars()
        @Suppress("DEPRECATION")
        window.decorView.setOnSystemUiVisibilityChangeListener { vis ->
            // панель показалась (свайп): через ~1.5 с прячем снова
            if (vis and android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION == 0) window.decorView.postDelayed({ hideSystemBars() }, 1500)
        }
        if (android.os.Build.VERSION.SDK_INT >= 33)
            com.vibetoon.work.BackgroundWork.requestNotificationPermission = { runCatching { notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS) } }
        CrashReporter.install(applicationContext)
        val lastCrash = CrashReporter.take(applicationContext)
        settings = AppSettings(this)
        // شخبط: المحرر جزء من التطبيق العربي: بلا نافذة ترحيب VibeToon وبلا مشروع تجريبي، وواجهته عربية
        if (!settings.onboarded) { settings.lang = "ar"; settings.onboarded = true; settings.save() }
        // спринт 56: прошлый запуск закончился посреди экспорта (процесс убит) - сказать об этом; уведомление - открыть проект
        com.vibetoon.work.ExportNotices.recoverAfterRestart(applicationContext)
        if (savedInstanceState == null) handleWorkIntent(intent)
        setContent {
            // спринт 56: экран больше не пересоздаётся при смене конфигурации - контекст языка пересобирается с ней
            val sysConfig = LocalConfiguration.current
            val locCtx = remember(settings.effectiveLang, sysConfig) { localizedContext(this@MainActivity, settings.effectiveLang) }
            // Спринт 31: анимации панелей и окон - настройка приложения + системный масштаб анимаций
            val motion = com.vibetoon.ui.motion.rememberMotion(settings.uiAnimations)
            // 0.3.0: масштаб интерфейса - плотность и размер окна в dp пересчитываются вместе (раскладки видят меньше места),
            // минимальная область касания растёт обратно масштабу (на экране не меньше 48 dp)
            val realCfg = locCtx.resources.configuration
            val uiScale = com.vibetoon.domain.ui.UiScale.effective(settings.uiScalePercent, realCfg.screenWidthDp, realCfg.screenHeightDp)
            val scaledCfg = remember(realCfg, uiScale) {
                if (uiScale == 1f) realCfg else android.content.res.Configuration(realCfg).apply {
                    screenWidthDp = com.vibetoon.domain.ui.UiScale.scaledDp(realCfg.screenWidthDp, uiScale)
                    screenHeightDp = com.vibetoon.domain.ui.UiScale.scaledDp(realCfg.screenHeightDp, uiScale)
                    smallestScreenWidthDp = com.vibetoon.domain.ui.UiScale.scaledDp(realCfg.smallestScreenWidthDp, uiScale)
                    densityDpi = (realCfg.densityDpi * uiScale).toInt().coerceAtLeast(1)
                }
            }
            val baseDensity = androidx.compose.ui.platform.LocalDensity.current
            val scaledDensity = remember(baseDensity, uiScale) { androidx.compose.ui.unit.Density(baseDensity.density * uiScale, baseDensity.fontScale) }
            CompositionLocalProvider(LocalContext provides locCtx, LocalConfiguration provides scaledCfg, LocalAppSettings provides settings, com.vibetoon.ui.motion.LocalMotion provides motion,
                androidx.compose.ui.platform.LocalDensity provides scaledDensity,
                com.vibetoon.ui.theme.LocalRealScreenDp provides (realCfg.screenWidthDp to realCfg.screenHeightDp),
                androidx.compose.material3.LocalMinimumInteractiveComponentSize provides com.vibetoon.domain.ui.UiScale.minTouchDp(uiScale).dp) {
            VibeTheme(settings) {
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    if (!settings.onboarded || app.needsStarterRecovery) app.ensureStarterProject()
                }
                val dark = isDarkNow(settings)
                SideEffect {
                    androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
                }
                // фон тянется на весь экран, а кнопки отступают от выреза камеры и системных панелей
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                // спринт 66: редактор рисует только через OpenGL ES 3.0. На устройстве, сообщающем более старую версию,
                // вместо падения при создании холста - объяснение; «Открыть всё равно» (эмуляторы иногда занижают версию)
                var glesAccepted by remember { mutableStateOf(com.vibetoon.domain.perf.DeviceSupport.glesSupported(glEsVersion())) }
                if (!glesAccepted) {
                    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
                        Text("Устройство не поддерживает OpenGL ES 3.0: холст VibeToon на нём не работает. Нужен Android 8.0+ с графикой OpenGL ES 3.0 (большинство устройств с 2014 года)", color = MaterialTheme.colorScheme.onBackground)
                        TextButton({ glesAccepted = true }) { Text("Открыть всё равно") }
                    }
                    return@Box
                }
                val screen by app.screen.collectAsStateWithLifecycle()
                when (val s = screen) {
                    // Сначала список проектов; рабочий экран открывается для выбранного проекта
                    Screen.Projects -> ProjectsScreen(app)
                    is Screen.Editor -> {
                        MainScreen(editor, s.id, s.psd) {
                            // выход: сохранить проект, снять миниатюру, вернуться к списку
                            com.shakhbat.paint.LivePainter.requestStop()
                            // شخبط: مشروع فتحه شخبط للرسم: الخروج يرجعك لمحادثة شخبط مباشرة (بعد الحفظ)
                            if (s.id == com.shakhbat.paint.LivePainter.lastProject) editor.closeProject { app.goProjects(); finish() }
                            else editor.closeProject { app.goProjects() }
                        }
                        // شخبط: شخبط يرسم بالمحرك على المشروع الجديد
                        val tick by paintTick.collectAsStateWithLifecycle()
                        androidx.compose.runtime.LaunchedEffect(s.id, tick) {
                            val job = com.shakhbat.paint.LivePainter.pending
                            // المهمة لمشروع محدد ما تنفذ إلا عليه (ما نرسم تصحيح على مشروع ثاني بالغلط)
                            if (job != null && (job.projectId == null || job.projectId == s.id)) {
                                com.shakhbat.paint.LivePainter.pending = null
                                com.shakhbat.paint.LivePainter.run(this@MainActivity, editor, job, s.id)
                            }
                        }
                        com.shakhbat.paint.PaintProgressChip()
                        com.shakhbat.paint.AgentDock(s.id)
                    }
                }
                }
                if (!settings.onboarded) WelcomeDialog(settings, onTour = {
                    app.startLesson(com.vibetoon.ui.projects.WELCOME_TOUR.coachSession())   // спринт 45: вводный тур
                })
                // спринт 56: экспорт прерван, а окна экспорта уже нет (экран был закрыт) - итог окном поверх любого экрана
                val screenNow by app.screen.collectAsStateWithLifecycle()
                com.vibetoon.ui.ExportNoticeDialog(onOpenProject = { id -> app.openIfExists(id) }, canOpen = screenNow is Screen.Projects)
                // Прошлый запуск закончился падением: показываем причину
                var report by remember { mutableStateOf(lastCrash) }
                report?.let { text ->
                    AlertDialog(
                        onDismissRequest = { report = null },
                        title = { Text("Прошлый запуск завершился ошибкой") },
                        text = {
                            Text(
                                text.take(2500),
                                fontFamily = FontFamily.Monospace, fontSize = 10.sp,
                                modifier = Modifier.verticalScroll(rememberScrollState())
                            )
                        },
                        confirmButton = {
                            TextButton({
                                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("VibeToon crash", text))
                            }) { Text("Копировать") }
                        },
                        dismissButton = { TextButton({ report = null }) { Text("Закрыть") } }
                    )
                }
            }
            }
        }
    }
}
