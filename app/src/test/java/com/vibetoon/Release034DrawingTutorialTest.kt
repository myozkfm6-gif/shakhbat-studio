package com.vibetoon

import com.vibetoon.domain.tutorial.CoachMenuTargets
import com.vibetoon.domain.tutorial.CoachTargets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.3.4: базовый урок «Рисование» - вторым в списке, сразу после тура. Обязательное правило: каждая кнопка или элемент,
 * названный в «…» в тексте шага, - плашка этого же шага, и цель плашки действительно подсвечивается в редакторе
 * (зарегистрирована coachTarget / заголовком инструмента). Свои кисти - только ссылкой на урок „Своя кисть“.
 */
class Release034DrawingTutorialTest {
    private fun root(): File = listOf(File("src/main/java/com/vibetoon"), File("app/src/main/java/com/vibetoon")).first { it.isDirectory }
    private fun kt(path: String) = File(root(), path).readText()
    private val tut by lazy { kt("ui/projects/TutorialsScreen.kt") }
    private val tutorials by lazy { tut.substring(tut.indexOf("val TUTORIALS"), tut.indexOf("/** Ряд карточек")) }
    private val shell by lazy { kt("ui/shell/EditorShell.kt") }
    private val lesson by lazy {
        val i = tutorials.indexOf("\"Рисование\", \"Кисть, ластик, заливка и симметрия\"")
        assertTrue("урок «Рисование» есть", i >= 0)
        tutorials.substring(i).let { it.substring(0, it.indexOf("lesson = true\n    ),") + 13) }
    }

    private class Plate(val label: String, val chip: Boolean, val coach: String?, val where: String)
    private class Step(val title: String, val text: String, val plates: List<Plate>) {
        val targets: List<String> get() = plates.map { CoachTargets.idFor(it.label, it.chip, it.coach) }
    }

    private val steps by lazy {
        val ms = Regex("""TutorialStep\("([^"]+)", "([^"]+)"""").findAll(lesson).toList()
        ms.mapIndexed { i, m ->
            val part = lesson.substring(m.range.first, ms.getOrNull(i + 1)?.range?.first ?: lesson.length)
            val plates = Regex("""UiButton\((?:null|Icons\.Default\.\w+|(?:com\.vibetoon\.ui\.)?VtIcons\.\w+), "([^"]+)", "([^"]*)"([^)]*)\)""").findAll(part).map { b ->
                Plate(b.groupValues[1], b.groupValues[3].contains("chip = true"), Regex("""coach = "([^"]+)"""").find(b.groupValues[3])?.groupValues?.get(1), b.groupValues[2])
            }.toList()
            Step(m.groupValues[1], m.groupValues[2], plates)
        }
    }

    private val registered by lazy {
        val all = root().walkTopDown().filter { it.isFile && it.extension == "kt" && !it.path.replace('\\', '/').contains("/ui/i18n/") }.joinToString("\n") { it.readText() }
        val ids = HashSet<String>()
        Regex("""coachTarget\("([^"]+)"\)""").findAll(all).forEach { ids += it.groupValues[1] }
        Regex("""(?:TlIcon|RepeatIcon|BarIcon|RailButton|RailItem)\((?:Icons\.Default|(?:com\.vibetoon\.ui\.)?VtIcons)\.\w+, "([^"]+)"""").findAll(all).forEach { ids += it.groupValues[1] }
        Regex("""[A-Z_]+\("([^"]+)", (?:Icons|com\.vibetoon\.ui\.VtIcons)""").findAll(shell.substring(shell.indexOf("enum class ToolId")).let { it.substring(0, it.indexOf("\n}")) }).forEach { ids += it.groupValues[1] }
        ids
    }

    @Test fun drawingLessonIsSecondRightAfterTheTour() {
        val titles = Regex("""Tutorial\(\s*"([^"]+)", "([^"]+)"""").findAll(tutorials).map { it.groupValues[1] }.toList()
        assertEquals("Обзор приложения", titles[0])
        assertEquals("Рисование", titles[1])
        assertTrue(lesson.contains("lesson = true") && !lesson.contains("tour = true"))
        assertEquals(1, Regex("""tour = true""").findAll(tutorials).count())
        assertEquals("урок один", 1, titles.count { it == "Рисование" })
    }

    @Test fun everyNamedElementIsAPlateOfThatStepAndIsHighlightable() {
        assertTrue(steps.size >= 8)
        for (s in steps) {
            val labels = s.plates.map { it.label }.toSet()
            val named = Regex("«([^»]+)»").findAll(s.text).map { it.groupValues[1] }.toList()
            for (n in named) assertTrue("шаг «${s.title}»: «$n» не подсвечивается на этом шаге", n in labels)
            assertTrue("шаг «${s.title}»: есть плашки", s.plates.isNotEmpty())
            // каждая плашка шага названа в тексте - подсвечивается ровно то, о чём говорит шаг
            for (p in s.plates) assertTrue("шаг «${s.title}»: плашка «${p.label}» не упомянута", "«${p.label}»" in s.text)
            for ((p, id) in s.plates.zip(s.targets)) {
                assertTrue("шаг «${s.title}»: цель $id («${p.label}») не зарегистрирована в редакторе", id in registered)
                assertTrue("шаг «${s.title}»: у «${p.label}» нет «где искать»", p.where.isNotBlank())
            }
            assertTrue("шаг «${s.title}» короткий", s.text.length <= 380)
        }
    }

    @Test fun lessonCoversMainToolsAndAllSymmetryModes() {
        val targets = steps.flatMap { it.targets }
        for (t in listOf("Кисть", "Ластик", "Заливка", "Лассо-заливка", "Смазка", "Пипетка", "paint:row", "brush:menu"))
            assertTrue("инструмент $t", t in targets)
        for (t in listOf("paint:guides", "guides:sym:v", "guides:sym:h", "guides:sym:both", "paint:symlock", "paint:symangle", "guides:sym:radial", "paint:rays", "paint:mirror", "paint:guidesreset"))
            assertTrue("симметрия: $t", t in targets)
        // порядок: инструменты, затем симметрия; оси - до замка, радиальная - до зеркала слоя
        assertTrue(targets.indexOf("Пипетка") < targets.indexOf("paint:guides"))
        assertTrue(targets.indexOf("guides:sym:v") < targets.indexOf("paint:symlock"))
        assertTrue(targets.indexOf("guides:sym:radial") < targets.indexOf("paint:mirror"))
        // число лучей в тексте совпадает с реальными пределами
        val radial = steps.first { "paint:rays" in it.targets }.text
        assertTrue(radial.contains("от ${com.vibetoon.domain.paint.DrawingGuides.MIN_RADIAL} до ${com.vibetoon.domain.paint.DrawingGuides.MAX_RADIAL}"))
    }

    @Test fun customBrushesAreOnlyReferencedNotDuplicated() {
        assertTrue(lesson.contains("урок „Своя кисть“") || lesson.contains("уроке „Своя кисть“"))
        assertFalse("шаги конструктора не повторяются", lesson.contains("studio:") || lesson.contains("brush:more") || lesson.contains("brush:studio"))
        assertTrue("урок „Своя кисть“ существует", tutorials.contains("Tutorial(\"Своя кисть\""))
    }

    @Test fun symmetryTargetsAreRegisteredInBrushPanelAndMenu() {
        val row = shell.substring(shell.indexOf("private fun PaintToolRow("), shell.indexOf("private fun LiquifyToolRow("))
        for (id in CoachMenuTargets.PAINT_ROW + CoachMenuTargets.GUIDES_POPUP) assertTrue("цель $id на панели кисти", row.contains("coachTarget(\"$id\")"))
        // урок сам раскрывает меню «Направляющие», включает симметрию и кисть
        assertTrue(row.contains("CoachMenuTargets.symmetryFor(coachTargets, guidesNow.symmetry.name)"))
        assertTrue(row.contains("guideMenu = com.vibetoon.domain.tutorial.CoachMenuTargets.needsGuidesMenu(coachTargets)"))
        assertTrue(shell.contains("CoachMenuTargets.needsPaintRow(brushCoach) && paintOn == null"))
    }

    @Test fun coachMenuLogicForDrawingSteps() {
        // пункты симметрии - Popup, но меню кистей из-за них не открывается
        for (id in CoachMenuTargets.GUIDES_POPUP) { assertTrue(CoachMenuTargets.inPopup(id)); assertFalse(CoachMenuTargets.needsBrushMenu(listOf(id))) }
        assertTrue(CoachMenuTargets.needsBrushMenu(listOf("brush:studio")))
        assertTrue(CoachMenuTargets.needsGuidesMenu(listOf("paint:guides", "guides:sym:v")))
        assertFalse(CoachMenuTargets.needsGuidesMenu(listOf("paint:guides")))
        assertFalse(CoachMenuTargets.needsGuidesMenu(null))
        assertTrue(CoachMenuTargets.needsPaintRow(listOf("paint:mirror")) && CoachMenuTargets.needsPaintRow(listOf("guides:sym:h")))
        assertFalse(CoachMenuTargets.needsPaintRow(listOf("Ластик", "Кисть")))
        // какая симметрия нужна шагу
        assertEquals("RADIAL", CoachMenuTargets.symmetryFor(listOf("guides:sym:radial", "paint:rays"), "VERTICAL"))
        assertNull(CoachMenuTargets.symmetryFor(listOf("paint:rays"), "RADIAL"))
        assertEquals("VERTICAL", CoachMenuTargets.symmetryFor(listOf("paint:symlock"), "OFF"))
        assertNull("включённая симметрия пользователя не меняется", CoachMenuTargets.symmetryFor(listOf("paint:mirror"), "BOTH"))
        assertNull(CoachMenuTargets.symmetryFor(listOf("Кисть"), "OFF"))
        assertNull(CoachMenuTargets.symmetryFor(null, "OFF"))
        // имена совпадают с настоящими значениями симметрии
        for (n in listOf("OFF", "VERTICAL", "RADIAL")) com.vibetoon.domain.paint.DrawingGuides.Symmetry.valueOf(n)
        // каждая цель, требующая симметрии, - элемент панели
        assertTrue(CoachMenuTargets.PAINT_ROW.containsAll(CoachMenuTargets.NEEDS_SYMMETRY))
    }

    @Test fun lessonTextHasEnglishTranslation() {
        val translations = listOf("../tools/i18n/pairs.py", "../tools/i18n/pairs2.py").map { p -> listOf(File(p), File(p.removePrefix("../"))).first { it.exists() } }
            .flatMap { it.readLines() }.filter { '|' in it }.associate { it.substringBefore('|') to it.substringAfter('|') }
        val lits = Regex("\"([^\"\\n]*)\"").findAll(lesson).map { it.groupValues[1] }.filter { Regex("[А-Яа-яЁё]").containsMatchIn(it) }.toSet()
        assertTrue(lits.size > 20)
        for (t in lits) {
            val en = translations[t]
            assertTrue("нет перевода: $t", en != null && !Regex("[А-Яа-яЁё]").containsMatchIn(en))
        }
        // в английском тексте шага те же кнопки, что и в плашках (кавычки “…”)
        for (s in steps) {
            val en = translations[s.text]!!
            for (p in s.plates) {
                val pe = translations[p.label] ?: continue
                assertTrue("EN «${s.title}»: “$pe”", en.contains("“$pe”"))
            }
        }
    }
}
