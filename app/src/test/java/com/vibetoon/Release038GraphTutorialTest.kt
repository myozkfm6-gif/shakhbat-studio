package com.vibetoon

import com.vibetoon.domain.tutorial.CoachScroll
import com.vibetoon.domain.tutorial.CurveCoach
import com.vibetoon.domain.ui.StudioLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.3.8: урок «Ключи и графики» по окну графика - узлы и усики, перелёт и замах, физика, пресеты и свои кривые,
 * цикл между ключами (режимы и число циклов). Цели шагов (`curve:*`) зарегистрированы в самом окне графика, подсказки
 * рисуются слоем этого окна, урок сам открывает окно и нужную вкладку; окно закрыто - подсказка, как его открыть.
 */
class Release038GraphTutorialTest {
    private fun root(): File = listOf(File("src/main/java/com/vibetoon"), File("app/src/main/java/com/vibetoon")).first { it.isDirectory }
    private fun kt(path: String) = File(root(), path).readText()
    private val tut by lazy { kt("ui/projects/TutorialsScreen.kt") }
    private val editor by lazy { kt("ui/timeline/CurveEditor.kt") }
    private val lesson by lazy {
        val from = tut.indexOf("Tutorial(\n        \"Ключи и графики\"")
        assertTrue("урок найден", from >= 0)
        tut.substring(from).let { it.substring(0, it.indexOf("lesson = true")) }
    }

    private class Plate(val label: String, val coach: String?, val where: String)
    private class Step(val title: String, val text: String, val plates: List<Plate>, val tip: String?) {
        val targets: List<String> get() = plates.map { it.coach ?: it.label }
    }

    private val steps by lazy {
        val ms = Regex("""TutorialStep\("([^"]+)", "([^"]+)"""").findAll(lesson).toList()
        ms.mapIndexed { i, m ->
            val part = lesson.substring(m.range.first, ms.getOrNull(i + 1)?.range?.first ?: lesson.length)
            val plates = Regex("""UiButton\((?:null|Icons\.Default\.\w+|(?:com\.vibetoon\.ui\.)?VtIcons\.\w+), "([^"]+)", "([^"]*)"([^)]*)\)""").findAll(part).map { b ->
                Plate(b.groupValues[1], Regex("""coach = "([^"]+)"""").find(b.groupValues[3])?.groupValues?.get(1), b.groupValues[2])
            }.toList()
            Step(m.groupValues[1], m.groupValues[2], plates, Regex("""tip = "([^"]+)"""").find(part)?.groupValues?.get(1))
        }
    }
    private fun step(title: String) = steps.first { it.title == title }

    @Test fun tabForMapsEveryWindowTargetToItsTab() {
        assertEquals(CurveCoach.BEZIER, CurveCoach.tabFor(listOf("curve:tab:bezier")))
        assertEquals(CurveCoach.BEZIER, CurveCoach.tabFor(listOf("curve:nodexy")))
        assertEquals(CurveCoach.PRESETS, CurveCoach.tabFor(listOf("curve:tab:presets", "curve:menu")))
        assertEquals(CurveCoach.PHYSICS, CurveCoach.tabFor(listOf("curve:tab:physics")))
        assertEquals(CurveCoach.PHYSICS, CurveCoach.tabFor(listOf("curve:physics")))
        assertEquals(CurveCoach.LOOP, CurveCoach.tabFor(listOf("curve:tab:loop", "curve:graph")))
        assertEquals(CurveCoach.LOOP, CurveCoach.tabFor(listOf("curve:loop:modes")))
        assertEquals(CurveCoach.LOOP, CurveCoach.tabFor(listOf("curve:loop:cycles")))
        // шаги не про вкладку - вкладку выбирает пользователь
        assertNull(CurveCoach.tabFor(listOf("curve:graph", "curve:quick", "curve:done")))
        assertNull(CurveCoach.tabFor(listOf("curve:overshoot")))
        assertNull(CurveCoach.tabFor(listOf("keys:curve")))
        assertNull(CurveCoach.tabFor(emptyList())); assertNull(CurveCoach.tabFor(null))
        assertTrue(CurveCoach.inDialog("curve:graph") && !CurveCoach.inDialog("keys:curve") && !CurveCoach.inDialog("Кривые (Easing)"))
        assertFalse("цели окна графика - не цели конструктора кистей", StudioLayout.inStudio("curve:graph"))
    }

    @Test fun tabIndicesMatchTheEditorTabOrder() {
        val enumLine = editor.lines().first { it.contains("enum class CurveTab") }
        val order = Regex("""(\w+)\("""").findAll(enumLine).map { it.groupValues[1] }.toList()
        assertEquals(listOf("BEZIER", "PRESETS", "PHYSICS", "LOOP"), order)
        assertEquals(listOf(0, 1, 2, 3), listOf(CurveCoach.BEZIER, CurveCoach.PRESETS, CurveCoach.PHYSICS, CurveCoach.LOOP))
        assertTrue(editor.contains("com.vibetoon.domain.tutorial.CurveCoach.tabFor(coachTargets)?.let { tab = CurveTab.values()[it] }"))
    }

    @Test fun lessonCoversGraphNodesOvershootPhysicsPresetsAndLoop() {
        val titles = steps.map { it.title }
        val graph = listOf("Окно графика", "Узлы и усики на графике", "Перелёт и замах", "Физика", "Пресеты и свои кривые",
            "Цикл между ключами", "Режимы цикла", "Число циклов")
        for (t in graph) assertTrue("шаг «$t»", t in titles)
        // порядок: открыть окно (общая кривая) → окно → … → цикл → перенос кривой → калька → проверка
        val idx = graph.map { titles.indexOf(it) }
        assertEquals(idx.sorted(), idx)
        assertTrue(titles.indexOf("Кривая одного ключа и «График…»") < idx.first())
        assertTrue(idx.last() < titles.indexOf("Перенести кривую на другие ключи"))
        val targets = steps.flatMap { it.targets }
        for (id in listOf("curve:graph", "curve:quick", "curve:done", "curve:tab:bezier", "curve:nodexy", "curve:overshoot", "curve:tab:physics",
            "curve:physics", "curve:tab:presets", "curve:menu", "curve:tab:loop", "curve:loop:modes", "curve:loop:cycles"))
            assertTrue("урок показывает $id", id in targets)
        assertTrue(steps.all { it.text.length <= 380 })
        assertTrue(steps.filter { it.title in graph }.all { it.plates.isNotEmpty() && it.plates.all { p -> p.where.isNotBlank() } })
    }

    @Test fun loopStepsExplainModesAndCycles() {
        val loop = step("Цикл между ключами")
        assertTrue(loop.text.contains("до следующего ключа") && loop.text.contains("новые ключи не нужны") && loop.text.contains("голубое кольцо"))
        assertTrue(loop.tip!!.contains("второй ключ в её конец"))
        val modes = step("Режимы цикла").text
        for (m in listOf("«Повтор»", "«Туда-обратно»", "«Со смещением»", "«Без цикла»")) assertTrue(m, modes.contains(m))
        assertTrue(modes.contains("пила") && modes.contains("без скачков") && modes.contains("ступенями"))
        val cycles = step("Число циклов").text
        // 0.4.8: предел поднят с 16 до 99
        assertTrue(cycles.contains("от 2 до 99") && cycles.contains("нечётное") && cycles.contains("чётное") && cycles.contains("«Отменить»"))
        // те же режимы и пределы - в самом окне
        for (m in listOf("\"Без цикла\"", "\"Циклов\"", "CurveLoop.MIN_CYCLES.toFloat()..CurveLoop.MAX_CYCLES.toFloat()")) assertTrue(m, editor.contains(m))
        val physics = step("Физика").text
        for (k in listOf("«Отскок»", "«Упругость»", "«Пружина»", "«Колебания»", "«Превратить в узлы»")) assertTrue(k, physics.contains(k))
        val over = step("Перелёт и замах").text
        assertTrue(over.contains("выше 100 %") && over.contains("ниже 0 %") && over.contains("окно стоит"))
    }

    @Test fun everyWindowTargetIsRegisteredInTheGraphWindowOnly() {
        val ids = steps.flatMap { it.targets }.filter { CurveCoach.inDialog(it) }.toSet()
        assertTrue(ids.size >= 13)
        for (id in ids) assertTrue("цель $id в окне графика", editor.contains("coachTarget(\"$id\")"))
        val others = root().walkTopDown().filter { it.isFile && it.extension == "kt" && it.name != "CurveEditor.kt" }.joinToString("\n") { it.readText() }
        for (id in ids) assertFalse("цель $id - только в окне графика", others.contains("coachTarget(\"$id\")"))
        // шаги не смешивают цели окна графика и редактора (у диалога своё окно и свой слой подсказок)
        for (s in steps.filter { it.plates.isNotEmpty() }) assertEquals(s.title, 1, s.targets.map { CurveCoach.inDialog(it) }.distinct().size)
    }

    @Test fun graphWindowDrawsLessonHintsAndLessonOpensIt() {
        assertTrue(editor.contains("overlay = { if (com.vibetoon.ui.shell.Coach.session != null) com.vibetoon.ui.shell.CoachOverlay(dialog = true) }"))
        val coach = kt("ui/shell/Coach.kt")
        assertTrue(coach.contains("if (com.vibetoon.domain.tutorial.CurveCoach.inDialog(id)) return dialog &&"))
        // правило конструктора кистей не тронуто
        assertTrue(coach.contains("if (com.vibetoon.domain.ui.StudioLayout.inStudio(id) != dialog) return false"))
        assertTrue(coach.indexOf("CurveCoach.inDialog(id)") < coach.indexOf("StudioLayout.inStudio(id) != dialog"))
        val main = kt("ui/MainScreen.kt")
        assertTrue(main.contains("if (need && !vm.curveEditor.value) { vm.openCurveEditor(true); curveByCoach = vm.curveEditor.value }"))
        assertTrue("урок закрывает окно, которое открыл сам", main.contains("if (com.vibetoon.ui.shell.Coach.session != null && vm.curveEditor.value) vm.openCurveEditor(false)"))
        assertTrue(main.indexOf("curveByCoach") < main.indexOf("if (curveOpen) com.vibetoon.ui.timeline.CurveEditorDialog("))   // 0.7.5: окно по свойству
    }

    @Test fun hiddenTargetsSayHowToReachThem() {
        val open = CoachScroll.route("окно графика, внизу")!!
        assertTrue(open.contains("«Кривые (Easing)»") && open.contains("ключ"))
        assertEquals(open, CoachScroll.route("окно графика: слева или сверху"))
        assertTrue(CoachScroll.route("окно графика, вкладка «Безье»")!!.contains("«Превратить в узлы»"))
        assertTrue(CoachScroll.route("окно графика, вкладка «Цикл», под режимами")!!.contains("режим цикла"))
        // старые маршруты не перехвачены
        assertTrue(CoachScroll.route("строка действий с ключами")!!.contains("выберите слой с ключами"))
        assertTrue(CoachScroll.route("в режиме «Кости»")!!.contains("«Кости»"))
        // каждое место шага окна графика получает маршрут
        for (s in steps) for (p in s.plates) if (p.coach != null && CurveCoach.inDialog(p.coach)) assertTrue(p.where, CoachScroll.route(p.where) != null)
    }

    @Test fun everyNamedElementIsShownOrLivesInTheWindow() {
        // каждое «…» шага окна графика - подпись в самом окне (оно подсвечено целиком через свои части) или плашка шага
        val math = kt("domain/anim/CurveMath.kt")
        // 0.7.6: чипы свойств окна («Положение X», «Поворот» …) - подписи Channels.GROUPS (Keyframe.kt)
        val channels = kt("domain/anim/Keyframe.kt").let { it.substring(it.indexOf("val GROUPS"), it.indexOf("fun title(group: Int)")) }
        val bad = ArrayList<String>()
        for (s in steps.filter { st -> st.targets.any { CurveCoach.inDialog(it) } }) {
            val labels = s.plates.map { it.label }.toSet()
            for (name in Regex("«([^»]+)»").findAll(s.text).map { it.groupValues[1] }) {
                val ok = name in labels || editor.contains("\"$name\"") || math.contains("\"$name\"") || channels.contains("\"$name\"") || name in setOf("Отменить", "Играть")
                if (!ok) bad += "${s.title}: «$name»"
            }
        }
        assertTrue("не найдено в окне: $bad", bad.isEmpty())
    }

    @Test fun englishTranslationsExistForTheNewLesson() {
        val pairs = listOf(File("tools/i18n/pairs2.py"), File("../tools/i18n/pairs2.py")).first { it.isFile }.readText()
        for (s in steps.filter { st -> st.targets.any { CurveCoach.inDialog(it) } }) {
            assertTrue(s.title, pairs.contains("\n${s.title}|"))
            assertTrue(s.title, pairs.contains("\n${s.text}|"))
            s.tip?.let { assertTrue(it, pairs.contains("\n$it|")) }
            for (p in s.plates) assertTrue(p.where, pairs.contains("\n${p.where}|"))
        }
    }
}
