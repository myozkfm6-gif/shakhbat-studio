package com.vibetoon

import com.vibetoon.domain.tutorial.CoachScroll
import com.vibetoon.domain.tutorial.CoachScroll.Box
import com.vibetoon.domain.tutorial.CoachScroll.Dir
import com.vibetoon.domain.tutorial.CoachScroll.Kind
import com.vibetoon.domain.ui.StudioSliderMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.3.6: геометрия уроков (где кнопка: видна, за краем прокрутки и в какой стороне, панель скрыта, нет в интерфейсе),
 * стрелки у края панели, подсказки с направлением пальца; свои ползунки конструктора кистей.
 */
class Release036CoachTest {
    private val vp = Box(0f, 0f, 1000f, 800f)
    // строка рисунков: видимая часть 100..600 по x, 700..740 по y
    private val row = Box(100f, 700f, 600f, 740f)

    @Test fun visibleTargetIsVisible() {
        assertEquals(Kind.VISIBLE, CoachScroll.classify(Box(200f, 704f, 240f, 736f), row, vp).kind)
        // без обрезающего контейнера - по области редактора
        assertEquals(Kind.VISIBLE, CoachScroll.classify(Box(10f, 10f, 50f, 50f), null, vp).kind)
    }

    @Test fun targetBeyondRightEdgeOfScrolledRowSaysRight() {
        val p = CoachScroll.classify(Box(640f, 704f, 680f, 736f), row, vp)
        assertEquals(Kind.SCROLL, p.kind)
        assertEquals(Dir.RIGHT, p.dir)
        // наполовину за краем (видно меньше 60 %) - всё ещё «листайте»
        assertEquals(Dir.RIGHT, CoachScroll.classify(Box(590f, 704f, 630f, 736f), row, vp).dir)
    }

    @Test fun targetBeyondLeftAndVerticalEdges() {
        assertEquals(Dir.LEFT, CoachScroll.classify(Box(20f, 704f, 60f, 736f), row, vp).dir)
        val list = Box(700f, 100f, 1000f, 500f)
        assertEquals(Dir.DOWN, CoachScroll.classify(Box(720f, 560f, 980f, 600f), list, vp).dir)
        assertEquals(Dir.UP, CoachScroll.classify(Box(720f, 20f, 980f, 60f), list, vp).dir)
        // за краем экрана без контейнера - тоже направление
        assertEquals(Dir.RIGHT, CoachScroll.classify(Box(990f, 10f, 1100f, 50f), null, vp).dir)
    }

    @Test fun hiddenPanelAndUnmountedTarget() {
        assertEquals(Kind.NOT_MOUNTED, CoachScroll.classify(null, null, vp).kind)
        assertEquals(Kind.NOT_MOUNTED, CoachScroll.classify(Box(5f, 5f, 5f, 5f), null, vp).kind)
        assertEquals(Kind.NOT_MOUNTED, CoachScroll.classify(Box(Float.NaN, 0f, 1f, 1f), null, vp).kind)
        // контейнер целиком за пределами области (свёрнутая панель)
        assertEquals(Kind.PANEL_HIDDEN, CoachScroll.classify(Box(1200f, 10f, 1240f, 50f), Box(1100f, 0f, 1400f, 800f), vp).kind)
    }

    @Test fun bigContentTargetCountsAsVisibleWhenItFillsThePanel() {
        val panel = Box(600f, 100f, 1000f, 800f)
        // содержимое вкладки выше панели - видна большая часть панели, это «видно», а не «листайте вниз»
        assertEquals(Kind.VISIBLE, CoachScroll.classify(Box(600f, 120f, 1000f, 2400f), panel, vp).kind)
    }

    @Test fun hintNamesWhereTheButtonIsAndTheFingerDirection() {
        // кнопка правее -> палец справа налево; формулировка называет и место, и движение пальца
        val r = CoachScroll.hint(Dir.RIGHT)
        assertTrue(r.contains("правее") && r.contains("справа налево"))
        assertTrue(CoachScroll.hint(Dir.LEFT).let { it.contains("левее") && it.contains("слева направо") })
        assertTrue(CoachScroll.hint(Dir.DOWN).let { it.contains("ниже") && it.contains("снизу вверх") })
        assertTrue(CoachScroll.hint(Dir.UP).let { it.contains("выше") && it.contains("сверху вниз") })
        assertEquals("«Копировать рисунки» правее, за краем панели «строка рисунков»: проведите по панели пальцем справа налево - кнопки уедут влево, и она появится",
            CoachScroll.fill(r, "Копировать рисунки", "строка рисунков"))
        // у каждой подсказки есть перевод (два места {} - подпись и панель)
        val pairs = File(root(), "../../../../../../tools/i18n/pairs2.py").absoluteFile.readText()
        for (d in Dir.values()) assertTrue(d.name, pairs.contains(CoachScroll.hint(d) + "|"))
    }

    @Test fun panelNamesComeFromTheLessonPlaceAndAreTranslated() {
        assertEquals("строка рисунков", CoachScroll.panelOf("строка рисунков, после «Удалить кадр»"))
        assertEquals("строка рисунков", CoachScroll.panelOf("строка рисунков под панелью воспроизведения (у выбранного слоя)"))
        assertEquals("панель инструментов таймлайна", CoachScroll.panelOf("панель инструментов таймлайна (на телефоне - «Ещё» ⋮)"))
        assertEquals("панель воспроизведения", CoachScroll.panelOf("панель воспроизведения; долгое нажатие - настройки"))
        assertEquals("панель над холстом", CoachScroll.panelOf("над холстом, когда выбраны слои"))
        val tut = File(root(), "ui/projects/TutorialsScreen.kt").readText()
        val wheres = Regex("""UiButton\([^"]*"[^"]+", "([^"]+)"""").findAll(tut).map { it.groupValues[1] }.toSet()
        val missing = wheres.map { CoachScroll.panelOf(it) }.distinct().filterNot { I18n.has(it) }
        assertTrue("нет перевода панели: $missing", missing.isEmpty())
    }

    @Test fun arrowSitsAtTheContainerEdgeTowardsTheTarget() {
        val full = Box(640f, 704f, 680f, 736f)
        val p = CoachScroll.classify(full, row, vp)
        val (x, y, deg) = CoachScroll.arrow(p, full, row, vp, 12f)!!
        assertEquals(588f, x, 0.01f); assertEquals(720f, y, 0.01f); assertEquals(0f, deg, 0f)
        val list = Box(700f, 100f, 1000f, 500f)
        val below = Box(720f, 560f, 980f, 600f)
        val (_, ay, ad) = CoachScroll.arrow(CoachScroll.classify(below, list, vp), below, list, vp, 10f)!!
        assertEquals(490f, ay, 0.01f); assertEquals(90f, ad, 0f)
        // видимая цель - без стрелки
        assertNull(CoachScroll.arrow(CoachScroll.classify(Box(200f, 704f, 240f, 736f), row, vp), Box(200f, 704f, 240f, 736f), row, vp, 12f))
    }

    @Test fun routesGiveAConcreteWayToOtherModesAndTabs() {
        assertTrue(CoachScroll.route("левая панель в режиме «Кости»")!!.contains("«Кости»"))
        assertTrue(CoachScroll.route("левая панель в режиме «Сетка»")!!.contains("«Сетка»"))
        assertTrue(CoachScroll.route("строка рисунков, после «Удалить кадр»")!!.contains("выберите слой"))
        assertTrue(CoachScroll.route("ряд вкладок свойств, правая панель")!!.contains("правую панель"))
        assertTrue(CoachScroll.route("меню «Направляющие» на панели кисти")!!.contains("«Кисть»"))
        assertNull(CoachScroll.route("верхняя панель"))
        // все маршруты переведены
        val pairs = File(root(), "../../../../../../tools/i18n/pairs2.py").absoluteFile.readText()
        val tut = File(root(), "ui/projects/TutorialsScreen.kt").readText()
        val wheres = Regex("""UiButton\([^"]*"[^"]+", "([^"]+)"""").findAll(tut).map { it.groupValues[1] }.toSet()
        for (w in wheres) CoachScroll.route(w)?.let { assertTrue("перевод маршрута: $it", pairs.contains("\n$it|") || I18n.has(it)) }
    }

    @Test fun overlayUsesGeometryAndArrowsWithoutTouchHandling() {
        val coach = File(root(), "ui/shell/Coach.kt").readText()
        assertTrue(coach.contains("coachGeometryOf(it).let { g -> if (Coach.geometry[id] != g) Coach.geometry[id] = g }"))
        assertTrue(coach.contains("up.parentLayoutCoordinates"))
        assertTrue(coach.contains("CoachScroll.classify("))
        assertTrue(coach.contains("CoachScroll.arrow(pl"))
        assertTrue("стрелка рисуется в dp (масштаб интерфейса)", coach.contains("val arm = 12.dp.toPx()"))
        assertTrue("стрелки отключаются", coach.contains("LocalAppSettings.current?.coachArrows != false"))
        // слой стрелок и рамок - Canvas без обработчика касаний
        // 0.4.2: рисунок подсветки - общая функция drawLayer (окно редактора в диалогах и верхнее окно урока)
        val canvas = coach.substring(coach.indexOf("val drawLayer: androidx.compose.ui.graphics.drawscope.DrawScope.(Offset) -> Unit"), coach.indexOf("val hasDrawing"))
        assertFalse(canvas.contains("pointerInput"))
        // геометрия очищается вместе с целью; сессия закончилась - стрелок нет (CoachOverlay не рисуется без шага)
        assertTrue(coach.contains("Coach.geometry.remove(id)"))
        assertTrue(coach.contains("val s = Coach.session ?: return"))
        val settings = File(root(), "ui/theme/AppTheme.kt").readText()
        assertTrue(settings.contains("p.getBoolean(\"coach_arrows\", true)"))
    }

    @Test fun introTourExplainsPropertiesAndHighlightsEveryNamedTab() {
        val tut = File(root(), "ui/projects/TutorialsScreen.kt").readText()
        val step = tut.substring(tut.indexOf("TutorialStep(\"Свойства: ползунки и числа\""), tut.indexOf("TutorialStep(\"Анимация ключами\""))
        for (id in listOf("props:transform", "props:crop", "props:effects", "props:sliders")) assertTrue(id, step.contains("coach = \"$id\""))
        for (n in listOf("Свойства", "Трансформация", "Обрезка", "Эффекты")) assertTrue(n, step.contains("«$n»") && step.contains("\"$n\""))
        val insp = File(root(), "ui/inspector/InspectorPanel.kt").readText()
        for (id in listOf("props:transform", "props:crop", "props:effects", "props:sliders")) assertTrue(id, insp.contains("coachTarget(\"$id\")"))
        val frames = tut.substring(tut.indexOf("TutorialStep(\"Копировать и вставить рисунки\""), tut.indexOf("TutorialStep(\"Длина рисунка"))
        for (n in listOf("Копировать рисунки", "Вырезать рисунки", "Вставить рисунки")) assertTrue(n, frames.contains("«$n»") && frames.contains("UiButton(Icons.Default.Content"))
    }

    // ---- ползунки конструктора кистей ----

    @Test fun autoStepIsANiceHundredth() {
        assertEquals(0.01f, StudioSliderMath.autoStep(0f, 1f), 1e-6f)
        assertEquals(0.02f, StudioSliderMath.autoStep(0.2f, 5f), 1e-6f)
        assertEquals(2f, StudioSliderMath.autoStep(-180f, 180f), 1e-6f)
        assertEquals(10f, StudioSliderMath.autoStep(-512f, 512f), 1e-6f)
        assertEquals(0.05f, StudioSliderMath.autoStep(0.1f, 10f), 1e-6f)
        assertEquals(0f, StudioSliderMath.autoStep(1f, 1f), 0f)
    }

    @Test fun nudgeSnapsToTheGridAndClamps() {
        assertEquals(0.51f, StudioSliderMath.nudge(0.50f, 1, 0.01f, 0f, 1f), 1e-5f)
        assertEquals(0.49f, StudioSliderMath.nudge(0.50f, -1, 0.01f, 0f, 1f), 1e-5f)
        // между делениями - на ближайшее в сторону нажатия
        assertEquals(0.51f, StudioSliderMath.nudge(0.5037f, 1, 0.01f, 0f, 1f), 1e-5f)
        assertEquals(0.50f, StudioSliderMath.nudge(0.5037f, -1, 0.01f, 0f, 1f), 1e-5f)
        assertEquals(1f, StudioSliderMath.nudge(0.999f, 1, 0.01f, 0f, 1f), 1e-6f)
        assertEquals(0f, StudioSliderMath.nudge(0f, -1, 0.01f, 0f, 1f), 0f)
        assertEquals(-179f, StudioSliderMath.nudge(-180f, 1, 1f, -180f, 180f), 1e-5f)
        assertEquals(0.3f, StudioSliderMath.nudge(Float.NaN, 1, 0.1f, 0.2f, 5f), 1e-5f)
    }

    @Test fun fineDragAndRepeat() {
        assertEquals(1f, StudioSliderMath.dragScale(10f, 44f), 0f)
        assertEquals(StudioSliderMath.FINE_SCALE, StudioSliderMath.dragScale(-60f, 44f), 0f)
        // 100 px на дорожке 400 px: обычная - четверть диапазона, точная - в 4 раза меньше
        assertEquals(0.75f, StudioSliderMath.drag(0.5f, 100f, 400f, 1f, 0f, 1f), 1e-5f)
        assertEquals(0.5625f, StudioSliderMath.drag(0.5f, 100f, 400f, 0.25f, 0f, 1f), 1e-5f)
        assertTrue(StudioSliderMath.repeatDelayMs(0) > StudioSliderMath.repeatDelayMs(5))
        assertTrue(StudioSliderMath.repeatDelayMs(50) >= 30L)
    }

    @Test fun gestureDecisionProtectsListScrolling() {
        assertEquals(StudioSliderMath.Decision.SCROLL, StudioSliderMath.decide(2f, 30f, 200, false, 8f, false, false))   // вертикально - список
        assertEquals(StudioSliderMath.Decision.SCROLL, StudioSliderMath.decide(30f, 2f, 40, false, 8f, false, false))    // быстрый мах
        assertEquals(StudioSliderMath.Decision.DRAG, StudioSliderMath.decide(30f, 2f, 200, false, 8f, false, false))     // осознанная протяжка
        assertEquals(StudioSliderMath.Decision.DRAG, StudioSliderMath.decide(30f, 2f, 10, false, 8f, true, false))       // перо - сразу
        assertEquals(StudioSliderMath.Decision.TAP, StudioSliderMath.decide(1f, 1f, 90, true, 8f, false, false))         // касание - значение в точку
        assertEquals(StudioSliderMath.Decision.DRAG, StudioSliderMath.decide(1f, 1f, StudioSliderMath.HOLD_MS, false, 8f, false, false))   // удержание - захват
        assertEquals(StudioSliderMath.Decision.PENDING, StudioSliderMath.decide(1f, 1f, 100, false, 8f, false, false))
        assertEquals(StudioSliderMath.Decision.SCROLL, StudioSliderMath.decide(1f, 1f, 100, true, 8f, false, true))      // список ещё ехал
    }

    @Test fun studioUsesItsOwnSliderNotTheQuickPanelOne() {
        val studio = File(root(), "ui/shell/BrushStudioDialog.kt").readText()
        val param = studio.substring(studio.indexOf("private fun Param("), studio.indexOf("private fun Toggle("))
        assertTrue(param.contains("StudioSlider(label, value, range, shown, step, onChange)"))
        assertFalse(param.contains("SafeSlider") || param.contains("ScrubBox"))
        val slider = File(root(), "ui/shell/StudioSlider.kt").readText()
        assertTrue(slider.contains("StudioSliderMath.decide("))
        assertTrue(slider.contains("StudioSliderMath.nudge(cur, -1, fine, min, max)") && slider.contains("StudioSliderMath.nudge(cur, +1, fine, min, max)"))
        assertTrue(slider.contains("StudioSliderMath.repeatDelayMs(i)"))
        assertTrue("подпись в две строки - без обрезки на узком экране", slider.contains("maxLines = 2"))
        assertTrue(slider.contains("LocalSliderScrollBusy.current"))
        assertTrue(StudioSliderMath.TRACK_DP >= 44f && StudioSliderMath.BUTTON_DP >= 40f)
        // точный шаг 1° / 1 px у углов и смещений
        assertTrue(studio.contains("\"${'$'}{e.initialAngleDeg.roundToInt()}°\", 1f)"))
        assertTrue(studio.contains("\"${'$'}{e.patternOffsetX.roundToInt()} px\", 1f)"))
    }

    private fun root(): File {
        val c = listOf("src/main/java/com/vibetoon", "app/src/main/java/com/vibetoon").map { File(it).absoluteFile }
        return c.first { it.isDirectory }
    }

    /** Строка есть в таблице переводов (pairs*.py). */
    private object I18n {
        private val all by lazy {
            val dir = listOf("tools/i18n", "../tools/i18n").map { File(it).absoluteFile }.first { it.isDirectory }
            dir.listFiles()!!.filter { it.name.startsWith("pairs") }.joinToString("\n") { it.readText() }
        }
        fun has(ru: String) = all.contains("\n$ru|")
    }
}
