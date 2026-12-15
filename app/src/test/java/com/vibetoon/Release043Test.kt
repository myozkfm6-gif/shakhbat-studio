package com.vibetoon

import com.vibetoon.domain.anim.TimelineAutoLength
import com.vibetoon.domain.project.Clip
import com.vibetoon.domain.tutorial.CoachMenuTargets
import com.vibetoon.domain.tutorial.CurveCoach
import com.vibetoon.domain.ui.CleanLayersSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.4.3: перетаскивание слоёв в панели чистого холста (ручка ≡, автопрокрутка у края), новый слой над выбранным,
 * перенос плашки вправо за конец проекта с «Авто-длиной», подсветка каждой названной в уроках кнопки (в том числе
 * «Камера: Pan и Zoom» и холст), оптимизация штриха.
 */
class Release043Test {
    private fun root(): File = listOf(File("src/main/java/com/vibetoon"), File("app/src/main/java/com/vibetoon")).first { it.isDirectory }
    private fun kt(path: String) = File(root(), path).readText()
    private fun body(src: String, head: String): String {
        val i = src.indexOf(head)
        assertTrue("нет $head", i >= 0)
        var depth = 0
        var j = src.indexOf('{', i)
        while (j < src.length) {
            when (src[j]) { '{' -> depth++; '}' -> { depth--; if (depth == 0) return src.substring(i, j + 1) } }
            j++
        }
        return src.substring(i)
    }
    private val vm by lazy { kt("ui/MainViewModel.kt") }
    private val timeline by lazy { kt("ui/timeline/TimelinePanel.kt") }
    private val clean by lazy { kt("ui/shell/CleanLayersPanel.kt") }
    private val shell by lazy { kt("ui/shell/EditorShell.kt") }

    // ------------------------------------------------------------------ таймлайн: перенос плашки вправо

    @Test fun clipAtProjectEndMovesRightWithAutoLength() {
        val atEnd = Clip(start = 30, end = 120)
        // раньше сдвиг упирался в конец проекта: плашка, растянутая до конца (≈4 с), не двигалась вправо совсем
        assertEquals(0, TimelineAutoLength.clampMove(listOf(atEnd), 24, 120, 72_000, auto = false))
        assertEquals(24, TimelineAutoLength.clampMove(listOf(atEnd), 24, 120, 72_000, auto = true))
        // проект растёт до нового конца плашки
        assertEquals(144, TimelineAutoLength.resolve(120, 120, 144, 60, 72_000))
        // влево - не раньше нулевого кадра
        assertEquals(-30, TimelineAutoLength.clampMove(listOf(atEnd), -100, 120, 72_000, auto = true))
        // не дальше предела длины проекта
        assertEquals(72_000 - 120, TimelineAutoLength.clampMove(listOf(atEnd), 1_000_000, 120, 72_000, auto = true))
    }

    @Test fun groupMoveIsLimitedByTheEarliestAndLatestClip() {
        val a = Clip(start = 5, end = 50); val b = Clip(start = 40, end = 100)
        assertEquals(-5, TimelineAutoLength.clampMove(listOf(a, b), -20, 100, 72_000, auto = true))
        assertEquals(0, TimelineAutoLength.clampMove(listOf(a, b), 10, 100, 72_000, auto = false))
        assertEquals(10, TimelineAutoLength.clampMove(listOf(a, b), 10, 100, 72_000, auto = true))
    }

    @Test fun clipLeavingTheEndShrinksProjectToOtherContentOnly() {
        // плашка у конца уехала влево: проект короче, но не короче остального содержимого и самой плашки
        assertEquals(100, TimelineAutoLength.resolve(120, 120, 100, 80, 72_000))
        assertEquals(110, TimelineAutoLength.resolve(120, 120, 100, 110, 72_000))
        // плашка не у конца двигается внутри проекта - длина не меняется
        assertEquals(120, TimelineAutoLength.resolve(120, 90, 100, 120, 72_000))
    }

    @Test fun moveClipToGrowsProjectInTheSameUndoEntry() {
        val b = body(vm, "fun moveClipTo(id: Int, newStart: Int)")
        assertTrue(b.contains("checkpoint(\"clipmove\$id\")"))
        assertTrue(b.indexOf("checkpoint(") < b.indexOf("applyContentDuration"))
        assertTrue(b.contains("TimelineAutoLength.clampMove(before.values, newStart - c.start, duration(), TimeFormat.MAX_DURATION_FRAMES, auto)"))
        assertTrue(b.contains("TimelineAutoLength.resolve(d0, oldEnd, oldEnd + delta, contentEndExcept(group), TimeFormat.MAX_DURATION_FRAMES)"))
        assertTrue("тот же кадр - без пересборки сцены", b.contains("if (delta == 0) return"))
        assertTrue("двигаемые плашки ставятся из снимка до смены длины", b.contains("for ((g, gc) in before) storeClip(g, gc.copy(start = gc.start + delta, end = gc.end + delta))"))
        assertFalse("старый предел - конец проекта", b.contains("(duration() - gc.end)"))
        assertTrue(vm.contains("private fun contentEndExcept(ids: Set<Int>): Int"))
    }

    @Test fun clipDragAutoScrollsTimelineAtTheEdge() {
        val g = timeline.substring(timeline.indexOf("private fun Modifier.clipGestures("), timeline.indexOf("private fun RepeatIcon("))
        for (s in listOf("scope.edgeScroll(hScroll, viewportPx, edge, maxStep, { fingerX }) { used -> fingerX += used; apply() }",
                "fingerX = c.position.x", "if (f == lastF) return", "finally { job?.cancel() }"))
            assertTrue(s, g.contains(s))
        assertEquals(2, Regex("""\.clipGestures\([^\n]*scope = keyScope, hScroll = hScroll, viewportPx = \{ viewportPx \}\)""").findAll(timeline).count())
    }

    // ------------------------------------------------------------------ панель слоёв чистого холста

    @Test fun newLayerGoesAboveTheSelectedOne() {
        assertEquals(7, CleanLayersSpec.addAbove(7, listOf(3, 7, 9)))
        assertNull("выбранного нет в списке - наверх", CleanLayersSpec.addAbove(11, listOf(3, 7, 9)))
        assertNull(CleanLayersSpec.addAbove(null, listOf(3)))
        assertTrue(CleanLayersSpec.needsScroll(null, 64, 0, 400))
        assertTrue(CleanLayersSpec.needsScroll(-10, 64, 0, 400))
        assertTrue(CleanLayersSpec.needsScroll(360, 64, 0, 400))
        assertFalse(CleanLayersSpec.needsScroll(100, 64, 0, 400))
        for (a in listOf("addPaintLayer(above)", "addVectorLayer(above)", "addAnimationLayer(above)", "addEmptyGroup(above)"))
            assertTrue(a, clean.contains("vm.$a"))
        assertTrue(clean.contains("vm.addPaintLayer(CleanLayersSpec.addAbove(selected, rows.map { it.layer.id }))"))
        assertTrue("список доезжает до выбранного/нового слоя", clean.contains("listState.animateScrollToItem(idx)"))
    }

    @Test fun viewModelPlacesNewLayersNextToTheTarget() {
        val place = body(vm, "private fun placeNewAbove(id: Int, above: Int?)")
        assertTrue(place.contains("StackOrder.place(layers, stackOrder, id, above, above = true)"))
        assertTrue(place.contains("regroup = regroup.filter { it.first != id } + (id to target.parentId)"))
        assertTrue(body(vm, "fun addPaintLayer(above: Int? = null)").contains("placeNewAbove(item.id, above)"))
        assertTrue(body(vm, "fun addEmptyGroup(above: Int? = null)").contains("placeNewAbove(id, above)"))
        assertTrue(vm.contains("fun addAnimationLayer(above: Int? = null) = addBlankLayer(\"Анимация\", animated = true, above = above)"))
        assertTrue(vm.contains("fun addVectorLayer(above: Int? = null) = addBlankLayer(\"Вектор\", vector = true, above = above)"))
    }

    @Test fun cleanLayerRowsDragWithEdgeAutoScroll() {
        assertTrue(clean.contains("coachTarget(\"clean:drag\")"))
        assertTrue(clean.contains("EdgeAutoScroll.velocity(pos, listState.layoutInfo.viewportSize.height, edgePx, maxStepPx,"))
        assertTrue(clean.contains("listState.scrollBy(v)"))
        assertTrue(clean.contains("vm.dropLayer(l.id, target)"))
        assertTrue("строка едет за пальцем без пересборки списка", clean.contains("graphicsLayer { translationY = if (isDrag) dragDy else 0f"))
        assertTrue(clean.contains("finally { auto.cancel() }"))
        assertTrue(CleanLayersSpec.HANDLE_DP >= 32f && CleanLayersSpec.DRAG_EDGE_DP > 0f && CleanLayersSpec.DRAG_STEP_DP > 0f)
        assertEquals(CoachMenuTargets.CleanPanel.LAYERS, CoachMenuTargets.cleanPanelFor(listOf("clean:drag")))
        assertEquals(CoachMenuTargets.CleanMode.DRAW, CoachMenuTargets.cleanModeFor(listOf("clean:drag")))
    }

    // ------------------------------------------------------------------ уроки: каждая названная кнопка подсвечивается

    @Test fun coachOpensSidePanelTabAndTimelineToolsItself() {
        assertTrue(CoachMenuTargets.needsSidePanel(listOf("Свойства")))
        assertTrue(CoachMenuTargets.needsSidePanel(listOf("layer:opacity")))
        assertTrue(CoachMenuTargets.needsSidePanel(listOf("props:effects")))
        assertFalse(CoachMenuTargets.needsSidePanel(listOf("Играть")))
        assertFalse(CoachMenuTargets.needsSidePanel(null))
        assertEquals(0, CoachMenuTargets.sideTabFor(listOf("Добавить слой")))
        assertEquals(0, CoachMenuTargets.sideTabFor(listOf("layer:clip")))
        assertEquals(1, CoachMenuTargets.sideTabFor(listOf("Пивот в центр")))
        assertEquals(1, CoachMenuTargets.sideTabFor(listOf("props:effects")))
        assertNull(CoachMenuTargets.sideTabFor(listOf("Свойства")))
        assertTrue(CoachMenuTargets.needsTimelineTools(listOf("Магнит")))
        assertTrue(CoachMenuTargets.needsTimelineTools(listOf("Список ключей")))
        assertFalse(CoachMenuTargets.needsTimelineTools(listOf("◆ Add Key")))
        assertEquals(true, CoachMenuTargets.openAction(true, false))
        assertEquals(false, CoachMenuTargets.openAction(false, true))
        assertNull("открыл пользователь - урок не трогает", CoachMenuTargets.openAction(false, false))
        for (id in listOf("Камера (Pan & Zoom)", "Сбросить вид холста", "Настройки")) {
            assertTrue(id, CoachMenuTargets.inActionsMenu(id))
            assertTrue(id, shell.contains("CoachMenuItem(\"$id\", highlight = coachTarget == \"$id\")"))
        }
        assertTrue(shell.contains("CoachMenuTargets.needsSidePanel(Coach.session?.steps?.getOrNull(Coach.index)?.targets)"))
        assertTrue(shell.contains("CoachMenuTargets.sideTabFor(Coach.session?.steps?.getOrNull(Coach.index)?.targets)"))
        assertTrue(timeline.contains("CoachMenuTargets.needsTimelineTools("))
        for (id in listOf("layer:opacity", "layer:blend", "layer:alpha", "layer:clip", "mesh:bones", "Авто-сетка"))
            assertTrue(id, shell.contains("coachTarget(\"$id\")"))
        assertTrue(kt("ui/inspector/InspectorPanel.kt").contains("coachTarget(\"Пивот в центр\")"))
    }

    private val tutorials by lazy { kt("ui/projects/TutorialsScreen.kt").let { it.substring(it.indexOf("val TUTORIALS"), it.indexOf("/** Ряд карточек")) } }

    private val registered by lazy {
        val all = root().walkTopDown().filter { it.isFile && it.extension == "kt" && !it.path.replace('\\', '/').contains("/ui/i18n/") }.joinToString("\n") { it.readText() }
        val ids = HashSet<String>()
        Regex("""coachTarget\("([^"]+)"\)""").findAll(all).forEach { ids += it.groupValues[1] }
        Regex("""(?:TlIcon|RepeatIcon|BarIcon|RailButton|RailItem)\((?:Icons\.Default|(?:com\.vibetoon\.ui\.)?VtIcons)\.\w+, "([^"]+)"""").findAll(all).forEach { ids += it.groupValues[1] }
        Regex("""CoachMenuItem\("([^"]+)"""").findAll(all).forEach { ids += it.groupValues[1] }
        Regex("""[A-Z_]+\("([^"]+)", (?:Icons|com\.vibetoon\.ui\.VtIcons)""").findAll(shell.substring(shell.indexOf("enum class ToolId")).let { it.substring(0, it.indexOf("\n}")) }).forEach { ids += it.groupValues[1] }
        ids
    }

    /**
     * Во всех уроках (RU-текст - источник; EN и zh-CN - переводы тех же шагов): кнопка, названная в «…» и существующая
     * в редакторе как цель подсветки, - плашка этого же шага (по подписи или coach-цели): урок её подсвечивает или
     * показывает подсказку и стрелку, если она в другом режиме, панели или за прокруткой.
     */
    @Test fun everyNamedControlInEveryLessonIsHighlightedOnItsStep() {
        val lessons = Regex("""Tutorial\(\s*"([^"]+)"""").findAll(tutorials).toList()
        assertTrue("уроков: ${lessons.size}", lessons.size >= 15)
        val missing = ArrayList<String>()
        var checked = 0
        for ((li, lm) in lessons.withIndex()) {
            val blk = tutorials.substring(lm.range.first, lessons.getOrNull(li + 1)?.range?.first ?: tutorials.length)
            val steps = Regex("""TutorialStep\("([^"]+)",\s*"((?:[^"\\]|\\.)*)"""").findAll(blk).toList()
            for ((si, sm) in steps.withIndex()) {
                val part = blk.substring(sm.range.first, steps.getOrNull(si + 1)?.range?.first ?: blk.length)
                val ids = HashSet<String>()
                var dialog = false
                Regex("""UiButton\([^,]+, "([^"]+)", "([^"]*)"([^)]*)\)""").findAll(part).forEach { b ->
                    ids += b.groupValues[1]
                    val coach = Regex("""coach = "([^"]+)"""").find(b.groupValues[3])?.groupValues?.get(1)
                    if (coach != null) ids += coach
                    if (CurveCoach.inDialog(coach ?: b.groupValues[1])) dialog = true
                }
                for (q in Regex("«([^»]+)»").findAll(sm.groupValues[2]).map { it.groupValues[1] }) {
                    if (q !in registered) continue
                    // шаг в окне графика: кнопки редактора за окном не подсвечиваются (у окна свой слой подсказок)
                    if (dialog && !CurveCoach.inDialog(q)) continue
                    checked++
                    if (q !in ids) missing += "${lm.groupValues[1]} / ${sm.groupValues[1]}: «$q»"
                }
            }
        }
        assertTrue("проверено много кнопок: $checked", checked >= 100)
        assertTrue("не подсвечиваются: $missing", missing.isEmpty())
    }

    @Test fun cameraAndCanvasLessonsPointAtTheRealMenuItems() {
        val cam = tutorials.substring(tutorials.indexOf("Tutorial(\"Камера: Pan и Zoom\"")).let { it.substring(0, it.indexOf("\n    , Tutorial(")) }
        assertTrue(cam.contains("UiButton(null, \"Камера (Pan & Zoom)\", \"меню «Действия»\", chip = true)"))
        assertTrue(cam.contains("UiButton(null, \"◆ Add Key\", \"первая строка таймлайна\", chip = true)"))
        assertTrue(tutorials.contains("UiButton(null, \"Сбросить вид холста\", \"меню «Действия»\", chip = true)"))
        assertTrue(tutorials.contains("UiButton(null, \"Пивот в центр\", \"вкладка «Свойства» у выбранного слоя\", chip = true, coach = \"Пивот в центр\")"))
    }

    // ------------------------------------------------------------------ оптимизация штриха

    @Test fun strokeCursorAndStylusHistoryDoNotAllocatePerPoint() {
        val cur = body(vm, "private fun updatePaintCursor(")
        assertTrue(cur.contains("if (q !== cursorQ || camera !== cursorKey || w != cursorW || view != cursorView)"))
        assertEquals("toScreen только при смене вида", 2, Regex("toScreen\\(").findAll(cur).count())
        val tr = kt("ui/StylusTracker.kt")
        assertTrue(tr.contains("historicalPressure?.takeIf { it.size == n } ?: FloatArray(n)"))
        assertFalse(tr.contains("FloatArray(n) { h -> ev.getHistoricalPressure(idx, h) }"))
    }
}
