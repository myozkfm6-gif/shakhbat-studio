package com.vibetoon

import com.vibetoon.domain.anim.SceneRange
import com.vibetoon.domain.anim.TimeFormat
import com.vibetoon.domain.anim.TimelineAutoLength
import com.vibetoon.domain.project.Clip
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.FrameRipple
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.4.1: динамическая длина таймлайна (как в Alight Motion). Элемент у конца проекта удлиняют - проект растёт,
 * укорачивают - сжимается до самого длинного остального содержимого; плашки и сцены, доходившие до конца, тянутся
 * за ним в обе стороны; «лесенка» рисунков, ключи и Undo. Чистая логика + проводка в MainViewModel и таймлайне.
 */
class Release041TimelineTest {
    private val max = TimeFormat.MAX_DURATION_FRAMES
    private fun root(): File = listOf(File("src/main/java/com/vibetoon"), File("app/src/main/java/com/vibetoon")).first { it.isDirectory }
    private fun kt(path: String) = File(root(), path).readText()
    private fun body(src: String, head: String): String {
        val i = src.indexOf(head)
        assertTrue("нет $head", i >= 0)
        val rest = src.substring(i)
        val end = rest.indexOf("\n    }\n")
        return if (end > 0) rest.substring(0, end) else rest
    }

    // ---- resolve: обе стороны

    @Test fun lengtheningPastTheEndGrowsTheProject() {
        assertEquals(30, TimelineAutoLength.resolve(24, 24, 30, 0, max))
        // элемент не у конца, но ушёл дальше - тоже растёт
        assertEquals(26, TimelineAutoLength.resolve(24, 10, 26, 0, max))
        // рост упирается в наибольшую длительность
        assertEquals(max, TimelineAutoLength.resolve(max - 2, max - 2, max + 50, 0, max))
    }

    @Test fun shorteningTheEndItemShrinksTheProjectToTheOtherContent() {
        // последний рисунок 24 → 18, остальное кончается на 12: проект 18 (не короче самого элемента)
        assertEquals(18, TimelineAutoLength.resolve(24, 24, 18, 12, max))
        // остальное длиннее нового конца: проект сжимается только до него, ничего не обрезается
        assertEquals(20, TimelineAutoLength.resolve(24, 24, 10, 20, max))
        // не короче 1 кадра
        assertEquals(1, TimelineAutoLength.resolve(24, 24, 0, 0, max))
    }

    @Test fun itemNotAtTheEndOrAutoOffKeepsTheLength() {
        // укоротили рисунок в середине - длина та же (пустой хвост, заданный вручную, остаётся)
        assertEquals(48, TimelineAutoLength.resolve(48, 30, 20, 0, max))
        // авто-длина выключена - прежнее поведение
        assertEquals(24, TimelineAutoLength.resolve(24, 24, 40, 0, max, auto = false))
        assertEquals(24, TimelineAutoLength.resolve(24, 24, 10, 0, max, auto = false))
    }

    @Test fun growThenShrinkReturnsToTheSameLength() {
        // туда и обратно: удлинили последний рисунок на 6 и укоротили на 6 - длина вернулась
        val grown = TimelineAutoLength.resolve(24, 24, 30, 12, max)
        assertEquals(30, grown)
        assertEquals(24, TimelineAutoLength.resolve(grown, 30, 24, 12, max))
    }

    // ---- рисунки покадрового слоя («лесенка»)

    @Test fun cellsEndAndHold() {
        val cells = listOf(FrameCell(0, "a", 4), FrameCell(4, "b", 4), FrameCell(8, "c", 6))
        assertEquals(14, TimelineAutoLength.cellsEnd(cells, 24))
        assertEquals(14, TimelineAutoLength.cellsHold(cells))
        // последний рисунок без своей длины тянется до конца проекта, а держит только кадр после начала
        val open = listOf(FrameCell(0, "a", 4), FrameCell(4, "b"))
        assertEquals(24, TimelineAutoLength.cellsEnd(open, 24))
        assertEquals(5, TimelineAutoLength.cellsHold(open))
        assertEquals(0, TimelineAutoLength.cellsEnd(emptyList(), 24))
    }

    @Test fun steppedLayerLastDrawingResizeGrowsAndShrinks() {
        // лесенка 0..4, 4..8, 8..12 при проекте 12: последний рисунок 4 → 8 кадров
        val cells = listOf(FrameCell(0, "a", 4), FrameCell(4, "b", 4), FrameCell(8, "c", 4))
        val grow = FrameRipple.resize(cells, 8, 8, 12, max)!!
        val d1 = TimelineAutoLength.resolve(12, TimelineAutoLength.cellsEnd(cells, 12), TimelineAutoLength.cellsEnd(grow.cells, 12), 0, max)
        assertEquals(16, d1)
        // и обратно 8 → 2: проект 10
        val shrink = FrameRipple.resize(grow.cells, 8, 2, d1, max)!!
        val d2 = TimelineAutoLength.resolve(d1, TimelineAutoLength.cellsEnd(grow.cells, d1), TimelineAutoLength.cellsEnd(shrink.cells, d1), 0, max)
        assertEquals(10, d2)
    }

    // ---- плашки и сцены за концом

    @Test fun clipsThatReachedTheEndFollowBothWays() {
        val full = Clip(0, 24)
        assertEquals(Clip(0, 30), TimelineAutoLength.follow(full, 24, 30))
        assertEquals(Clip(0, 18), TimelineAutoLength.follow(full, 24, 18))
        // кончалась раньше - не трогается при росте; при сжатии - обрезается до нового конца
        assertEquals(Clip(2, 10), TimelineAutoLength.follow(Clip(2, 10), 24, 30))
        assertEquals(Clip(2, 8), TimelineAutoLength.follow(Clip(2, 10), 24, 8))
        // ретайминг и прочие настройки сохраняются
        assertEquals(1.5f, TimelineAutoLength.follow(Clip(0, 24, speed = 1.5f), 24, 40).speed)
    }

    @Test fun clipHoldAndOthersEnd() {
        assertEquals(5, TimelineAutoLength.clipHold(Clip(4, 24), 24))   // до конца - держит только начало
        assertEquals(10, TimelineAutoLength.clipHold(Clip(4, 10), 24))
        val scenes = listOf(SceneRange(1, "A", 0, 10), SceneRange(2, "B", 10, 24))
        assertEquals(11, TimelineAutoLength.sceneHold(scenes))
        assertEquals(11, TimelineAutoLength.othersEnd(24, emptyList(), emptyList(), -1, scenes))
        assertEquals(16, TimelineAutoLength.othersEnd(24, listOf(Clip(0, 16)), emptyList(), -1, emptyList()))
        assertEquals(21, TimelineAutoLength.othersEnd(24, emptyList(), emptyList(), 20, emptyList()))   // ключ на кадре 20
        assertEquals(14, TimelineAutoLength.othersEnd(24, emptyList(), listOf(listOf(FrameCell(8, "c", 6))), -1, emptyList()))
        assertEquals(0, TimelineAutoLength.othersEnd(24, emptyList(), emptyList(), -1, emptyList()))
    }

    @Test fun lastSceneFollowsTheEnd() {
        val scenes = listOf(SceneRange(1, "A", 0, 10), SceneRange(2, "B", 10, 24))
        val grown = TimelineAutoLength.followScenes(scenes, 24, 36)
        assertEquals(36, grown.last().end); assertEquals(10, grown.first().end)
        val shrunk = TimelineAutoLength.followScenes(scenes, 24, 16)
        assertEquals(16, shrunk.last().end); assertEquals(2, shrunk.size)
        assertTrue(TimelineAutoLength.followScenes(emptyList(), 24, 30).isEmpty())
    }

    // ---- проводка

    @Test fun viewModelAppliesAutoLengthWithOneUndoRecord() {
        val vm = kt("ui/MainViewModel.kt")
        val commit = body(vm, "private fun commitCellEdit(")
        // checkpoint ДО правки длины: длина, плашки и сцены - в одном снимке Undo
        assertTrue(commit.indexOf("checkpoint(") in 0 until commit.indexOf("durationAfterCells("))
        assertTrue(commit.contains("applyContentDuration(target)") && commit.contains("проект укорочен до \$target кадров"))
        assertTrue(body(vm, "private fun durationAfterCells(").contains("TimelineAutoLength.resolve(d0, oldEnd, newEnd, contentEndExcept(id)"))
        assertTrue(body(vm, "fun nudgeFrameLength(").contains("allowShrink = true"))
        assertTrue(body(vm, "fun resizeFrameCell(").contains("allowShrink = true"))
        // «+ Кадр» не укорачивает проект (allowShrink по умолчанию выкл.)
        assertTrue(vm.contains("allowShrink: Boolean = false"))
        val apply = body(vm, "private fun applyContentDuration(")
        assertTrue(apply.contains("TimelineAutoLength.follow(c, old, d)") && apply.contains("TimelineAutoLength.followScenes("))
        assertTrue("плейхед остаётся в проекте", apply.contains("if (_frame.value >= d) setFrame(d - 1)"))
        assertTrue(vm.contains("getBoolean(com.vibetoon.domain.anim.TimelineAutoLength.PREF, true)"))
    }

    @Test fun timelineShowsTheFutureLengthWhileDragging() {
        val tl = kt("ui/timeline/TimelinePanel.kt")
        assertTrue(tl.contains("val shownDuration = liveDuration ?: duration"))
        assertTrue(tl.contains("val contentW = frameW * shownDuration"))
        assertTrue(tl.contains("TimeFormat.format(activeSc?.length ?: shownDuration, fps)"))
        assertTrue(tl.contains("vm.previewCellResizeDuration(it[0], it[1], it[4], it[5])"))
        // будущая длина пересчитывается только при смене кадра под пальцем, не на каждое событие касания
        assertTrue(tl.contains("if (value != shown) {"))
        assertTrue(tl.contains("TimelineSettingsDialog(duration, fps, vm::setTimeline, vm.autoTimelineLength(), vm::setAutoTimelineLength"))   // 0.8.3: + guard0/onGuard после прежних аргументов
        // превью и отпускание считают одинаково
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(body(vm, "fun previewCellResizeDuration(").contains("durationAfterCells(m.id, m.cells, edit, allowShrink = true)"))
    }
}
