package com.vibetoon

import com.vibetoon.domain.tutorial.CoachMenuTargets
import com.vibetoon.domain.tutorial.CoachTargets
import com.vibetoon.domain.ui.StudioLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.3.2: урок «Своя кисть». Главное правило: каждая кнопка или элемент, названный в «…» в тексте шага, подсвечивается
 * на этом же шаге - либо своей плашкой, либо подсвеченной областью, в которой он лежит (ряд действий, параметры
 * вкладки). Цели внутри окна конструктора и Popup меню кистей зарегистрированы и рисуются в своих окнах.
 */
class Release032TutorialTest {
    private fun root(): File = listOf(File("src/main/java/com/vibetoon"), File("app/src/main/java/com/vibetoon")).first { it.isDirectory }
    private fun kt(path: String) = File(root(), path).readText()
    private val tut by lazy { kt("ui/projects/TutorialsScreen.kt") }
    private val tutorials by lazy { tut.substring(tut.indexOf("val TUTORIALS"), tut.indexOf("/** Ряд карточек")) }
    private val lesson by lazy { tutorials.substring(tutorials.indexOf("Tutorial(\"Своя кисть\"")).let { it.substring(0, it.indexOf("lesson = true)") + 14) } }
    private val studio by lazy { kt("ui/shell/BrushStudioDialog.kt") }
    private val shell by lazy { kt("ui/shell/EditorShell.kt") }

    private class Plate(val label: String, val coach: String?, val where: String)
    private class Step(val title: String, val text: String, val plates: List<Plate>) {
        val targets: List<String> get() = plates.map { it.coach ?: it.label }
    }

    private val steps by lazy {
        val ms = Regex("""TutorialStep\("([^"]+)", "([^"]+)"""").findAll(lesson).toList()
        ms.mapIndexed { i, m ->
            val part = lesson.substring(m.range.first, ms.getOrNull(i + 1)?.range?.first ?: lesson.length)
            val plates = Regex("""UiButton\((?:null|Icons\.Default\.\w+|(?:com\.vibetoon\.ui\.)?VtIcons\.\w+), "([^"]+)", "([^"]*)"([^)]*)\)""").findAll(part).map { b ->
                Plate(b.groupValues[1], Regex("""coach = "([^"]+)"""").find(b.groupValues[3])?.groupValues?.get(1), b.groupValues[2])
            }.toList()
            Step(m.groupValues[1], m.groupValues[2], plates)
        }
    }

    private val registered by lazy {
        val all = root().walkTopDown().filter { it.isFile && it.extension == "kt" }.joinToString("\n") { it.readText() }
        Regex("""coachTarget\("([^"]+)"\)""").findAll(all).map { it.groupValues[1] }.toSet() +
            Regex("""[A-Z_]+\("([^"]+)", (?:Icons|com\.vibetoon\.ui\.VtIcons)""").findAll(shell.substring(shell.indexOf("enum class ToolId"))).map { it.groupValues[1] }
    }

    private fun section(src: String, from: String, to: String): String = src.substring(src.indexOf(from), src.indexOf(to, src.indexOf(from)))

    @Test fun lessonCoversMenuStudioAllTabsSandboxAndPackage() {
        assertTrue(lesson.contains("lesson = true"))
        assertFalse("тур один", lesson.contains("tour = true"))
        assertEquals(1, Regex("""tour = true""").findAll(tutorials).count())
        val targets = steps.flatMap { it.targets }
        for (id in listOf("Кисть", "brush:menu", "brush:more", "brush:studio", "studio:actions", "studio:sandbox", "studio:save", "studio:reset",
            "studio:clear", "studio:done", "studio:export", "studio:exportall", "studio:import", "studio:params"))
            assertTrue("урок показывает $id", id in targets)
        for (i in 0 until 7) assertTrue("вкладка $i", "studio:tab:$i" in targets)
        // порядок: кисть → меню → ⋮ → конструктор → …
        assertTrue(targets.indexOf("Кисть") < targets.indexOf("brush:menu") && targets.indexOf("brush:menu") < targets.indexOf("brush:more") &&
            targets.indexOf("brush:more") < targets.indexOf("brush:studio") && targets.indexOf("brush:studio") < targets.indexOf("studio:tab:0"))
        assertTrue(steps.all { it.text.length <= 380 && it.plates.isNotEmpty() && it.plates.all { p -> p.where.isNotBlank() } })
    }

    @Test fun everyNamedElementIsHighlightedOnItsStep() {
        val groupParams = section(studio, "@Composable fun GroupParams(", "@Composable fun Actions(")
        // подписи, которые параметры вкладки рисуют через помощники (тип кисти, режим смешивания, строка картинки)
        assertTrue(groupParams.contains("typeTitle(t)") && groupParams.contains("blendTitle(b)") && groupParams.contains("TextureRow("))
        val params = groupParams + section(studio, "private fun typeTitle(", "@Composable\nprivate fun Param(") + section(studio, "private fun TextureRow(", "Текстура не найдена")
        val actions = section(studio, "@Composable fun Actions(", "@Composable fun Sandbox(")
        fun literal(src: String, name: String) = src.contains("\"$name\"")
        val bad = ArrayList<String>()
        for (s in steps) {
            val labels = s.plates.map { it.label }.toSet()
            for (name in Regex("«([^»]+)»").findAll(s.text).map { it.groupValues[1] }) {
                val ok = name in labels ||
                    ("studio:params" in s.targets && literal(params, name)) ||
                    ("studio:actions" in s.targets && literal(actions, name))
                if (!ok) bad += "${s.title}: «$name»"
            }
        }
        assertTrue("названо, но не подсвечено: $bad", bad.isEmpty())
    }

    @Test fun tabStepsPointAtTheirOwnTab() {
        val groups = Regex("""private val GROUPS = listOf\(([^)]*)\)""").find(studio)!!.groupValues[1].let { g -> Regex(""""([^"]+)"""").findAll(g).map { it.groupValues[1] }.toList() }
        assertEquals(7, groups.size)
        for (s in steps) {
            val tab = StudioLayout.tabForCoach(s.targets, groups.size) ?: continue
            assertEquals("шаг «${s.title}» открывает свою вкладку", groups[tab], s.plates.first().label)
        }
    }

    @Test fun everyLessonTargetIsRegisteredInTheRightWindow() {
        val missing = steps.flatMap { it.targets }.filter { it !in registered }
        assertTrue("нет цели: $missing", missing.isEmpty())
        for (i in 0 until 7) assertTrue(studio.contains("coachTarget(\"studio:tab:$i\")"))
        // цели конструктора - только в его окне (своё окно диалога, свой слой подсказок)
        for (id in steps.flatMap { it.targets }.filter { StudioLayout.inStudio(it) }) assertTrue(id, studio.contains("coachTarget(\"$id\")"))
        assertTrue(studio.contains("overlay = { if (Coach.session != null) CoachOverlay(dialog = true) }"))
        assertTrue(kt("ui/shell/AdaptiveDialog.kt").contains("overlay?.invoke()"))
        val coach = kt("ui/shell/Coach.kt")
        assertTrue(coach.contains("if (com.vibetoon.domain.ui.StudioLayout.inStudio(id) != dialog) return false"))
        // цели Popup меню кистей - рамка в самом элементе, видимость по факту показа
        assertTrue(coach.contains("Coach.popupShown[id] == true"))
        assertTrue(shell.contains("coachTarget(\"brush:more\")") && shell.contains("coachTarget(\"brush:studio\")") && shell.contains("coachTarget(\"brush:menu\")"))
    }

    @Test fun lessonOpensMenusAndStudioByItself() {
        assertTrue(CoachMenuTargets.needsBrushMenu(listOf("brush:more")))
        assertTrue(CoachMenuTargets.needsBrushMenu(listOf("brush:studio")) && CoachMenuTargets.needsBrushMore(listOf("brush:studio")))
        assertFalse(CoachMenuTargets.needsBrushMore(listOf("brush:more")))
        assertFalse(CoachMenuTargets.needsBrushMenu(listOf("brush:menu", "Кисть")))
        assertFalse(CoachMenuTargets.needsBrushMenu(null))
        assertTrue(CoachMenuTargets.inPopup("brush:more") && !CoachMenuTargets.inActionsMenu("brush:more"))
        // ни один шаг урока не смешивает цели редактора и конструктора (иначе половина рамок - в чужом окне)
        for (s in steps) {
            val inStudio = s.targets.map { StudioLayout.inStudio(it) }.distinct()
            assertEquals(s.title, 1, inStudio.size)
        }
        assertTrue(shell.contains("if (need && !vm.brushStudio.value) { vm.openBrushStudio(); studioByCoach = true }"))
        assertTrue(shell.contains("if (com.vibetoon.domain.tutorial.CoachMenuTargets.needsBrushMore(coachTargets)) more = true"))
        assertTrue(studio.contains("StudioLayout.tabForCoach(coachTargets, GROUPS.size)?.let { group = it }"))
        // шаг про редактор при открытом конструкторе: урок закрывает окно, которое открыл сам
        assertTrue(shell.contains("if (Coach.session != null && vm.brushStudio.value) vm.closeBrushStudio()"))
        // цели из CoachTargets совпадают с разбором теста (coach главнее подписи)
        assertEquals(listOf("studio:tab:0", "studio:params"), CoachTargets.forStep(listOf(
            CoachTargets.Plate("Основные", true, "studio:tab:0", "x"), CoachTargets.Plate("Параметры вкладки", true, "studio:params", "y")), emptySet()))
    }

    @Test fun studioIsAdaptiveAndSwipeSafe() {
        assertTrue(studio.contains("StudioLayout.mode(wDp, hDp) == com.vibetoon.domain.ui.StudioLayout.Mode.TWO_COLUMNS"))
        assertTrue("кнопки переносятся", Regex("FlowRow\\(").findAll(studio).count() >= 2)
        assertFalse("ряд действий больше не обрезается горизонтальной прокруткой", section(studio, "@Composable fun Actions(", "@Composable fun Sandbox(").contains("FlowRow(Modifier.fillMaxWidth().horizontalScroll"))
        // 0.3.6: у конструктора свой ползунок StudioSlider (крупная дорожка, точные кнопки) с той же защитой от прокрутки
        assertTrue(studio.contains("StudioSlider(label, value, range, shown, step, onChange)"))
        assertTrue(kt("ui/shell/StudioSlider.kt").contains("if (c.isConsumed || ev.changes.count { it.pressed } > 1) return@awaitEachGesture"))
        assertFalse("стандартный Slider ловил свайп списка", studio.contains("import androidx.compose.material3.Slider"))
        assertTrue(studio.contains("filterQuality = androidx.compose.ui.graphics.FilterQuality.High"))
        assertTrue(studio.contains("vm.sandboxResize(it.width, it.height)"))
        assertTrue(studio.contains("BrushStudio.resetAll(it)"))
        val slider = kt("ui/inspector/SafeSlider.kt")
        assertTrue(slider.contains("ScrubGesture.decide(ScrubGesture.Mode.SLIDER"))
        assertTrue(slider.contains("if (c.isConsumed || ev.changes.count { it.pressed } > 1) return@awaitEachGesture"))
        val scrub = kt("ui/inspector/ScrubField.kt")
        assertTrue(scrub.contains("LocalToolRowScrolls.current) com.vibetoon.domain.ui.ScrubGesture.Mode.GUARDED"))
        assertTrue(scrub.contains("ScrubGesture.waitsForHold(mode)) withTimeoutOrNull(wait)"))
        assertTrue(shell.contains("LocalToolRowScrolls provides (rowScroll.maxValue > 0)"))
    }
}
