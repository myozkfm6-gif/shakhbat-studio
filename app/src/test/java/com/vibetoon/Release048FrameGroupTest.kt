package com.vibetoon

import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.FrameGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.4.8: групповые действия над несколькими выделенными рисунками покадрового слоя ([FrameGroup]): дубль группы,
 * перенос группы пальцем, длина всей группы «−/+» и ручкой рамки - одной записью Undo, выделение едет с рисунками.
 */
class Release048FrameGroupTest {
    private fun root(): File = listOf(File("src/main/java/com/vibetoon"), File("app/src/main/java/com/vibetoon")).first { it.isDirectory }
    private fun kt(path: String) = File(root(), path).readText()

    /** a[0..2) b[2..4) c[4..6) d[6..8) - по два кадра (на двойках). */
    private val cells = listOf(FrameCell(0, "a", 2), FrameCell(2, "b", 2), FrameCell(4, "c", 2), FrameCell(6, "d", 2))
    private fun layout(r: FrameGroup.Result) = r.edit.cells.sortedBy { it.start }.map { "${it.file}${it.start}+${it.hold}" }

    @Test fun groupNeedsTwoPickedCells() {
        assertFalse(FrameGroup.isGroup(null, cells))
        assertFalse(FrameGroup.isGroup(setOf(2), cells))
        assertFalse("выделение без рисунков не группа", FrameGroup.isGroup(setOf(1, 3), cells))
        assertTrue(FrameGroup.isGroup(setOf(2, 4), cells))
        assertEquals(listOf(2, 6), FrameGroup.span(cells, setOf(2, 4), 8)!!.toList())
        assertNull(FrameGroup.span(cells, setOf(2), 8))
        // один рисунок - обычные действия: групповые возвращают null
        assertNull(FrameGroup.duplicate(cells, setOf(2), listOf("x"), 8, 1000))
        assertNull(FrameGroup.move(cells, setOf(2), 2, 8, 1000))
        assertNull(FrameGroup.resize(cells, setOf(2), 1, 8, 1000))
    }

    @Test fun duplicatePutsCopiesRightAfterTheGroupAndShiftsTheRest() {
        val r = FrameGroup.duplicate(cells, setOf(2, 4), listOf("b2", "c2"), 8, 1000)!!
        assertEquals(listOf("a0+2", "b2+2", "c4+2", "b26+2", "c28+2", "d10+2"), layout(r))
        assertEquals(setOf(6, 8), r.starts)   // выделение - на копиях
        assertEquals(12, r.edit.duration)      // проект удлинился на группу
        // файлов не столько, сколько рисунков, - ничего не делается
        assertNull(FrameGroup.duplicate(cells, setOf(2, 4), listOf("b2"), 8, 1000))
        // нет места до наибольшей длительности
        assertNull(FrameGroup.duplicate(cells, setOf(2, 4), listOf("b2", "c2"), 8, 10))
        assertEquals(2, FrameGroup.count(cells, setOf(2, 4)))
    }

    @Test fun moveKeepsGapsAndClampsAtZero() {
        // группа a + c (с промежутком b между ними) переносится на 4 кадра вправо
        val r = FrameGroup.move(cells, setOf(0, 4), 4, 8, 1000)!!
        val l = layout(r)
        assertTrue(l.toString(), "a4+2" in l && "c8+2" in l)   // промежуток 2 кадра внутри группы сохранился
        assertEquals(setOf(4, 8), r.starts)
        // невыделенные не теряются и не наезжают друг на друга
        val sorted = r.edit.cells.sortedBy { it.start }
        assertEquals(4, sorted.size)
        for (i in 1 until sorted.size) assertTrue(sorted.toString(), sorted[i].start >= sorted[i - 1].start + maxOf(1, sorted[i - 1].hold))
        // влево дальше кадра 0 нельзя: сдвиг ограничивается
        val left = FrameGroup.move(cells, setOf(2, 4), -10, 8, 1000)!!
        assertEquals(setOf(0, 2), left.starts)
        assertNull("уже у кадра 0", FrameGroup.move(cells, setOf(0, 2), -3, 8, 1000))
    }

    @Test fun moveFreezesTheHoldOfACellThatStretchedToTheGroup() {
        // a без своей длины тянулся до b; группа b+c уезжает вправо - a держит прежние 2 кадра, а не растягивается
        val loose = listOf(FrameCell(0, "a", 0), FrameCell(2, "b", 2), FrameCell(4, "c", 2))
        val r = FrameGroup.move(loose, setOf(2, 4), 3, 6, 1000)!!
        val a = r.edit.cells.first { it.file == "a" }
        assertEquals(2, a.hold)
        assertEquals(setOf(5, 7), r.starts)
    }

    @Test fun resizeChangesEveryPickedHoldAndRipplesInsideTheGroup() {
        val r = FrameGroup.resize(cells, setOf(2, 4), 1, 8, 1000)!!
        assertEquals(listOf("a0+2", "b2+3", "c5+3", "d8+2"), layout(r))
        assertEquals(setOf(2, 5), r.starts)
        assertEquals(10, r.edit.duration)
        // укорочение: хвост за группой остаётся на месте (пустой промежуток), длина проекта не уменьшается здесь
        val s = FrameGroup.resize(cells, setOf(2, 4), -1, 8, 1000)!!
        assertEquals(listOf("a0+2", "b2+1", "c3+1", "d6+2"), layout(s))
        assertEquals(8, s.edit.duration)
        // все уже по 1 кадру - ничего не меняется
        val ones = listOf(FrameCell(0, "a", 1), FrameCell(1, "b", 1), FrameCell(2, "c", 1))
        assertNull(FrameGroup.resize(ones, setOf(0, 1), -1, 3, 1000))
        // не длиннее наибольшей экспозиции
        val max = FrameGroup.resize(cells, setOf(0, 2), 100, 8, 1000, maxHold = 48)!!
        assertTrue(max.edit.cells.filter { it.file in setOf("a", "b") }.all { it.hold == 48 })
        // удлинение сначала расходует свободный промежуток за группой
        val gap = listOf(FrameCell(0, "a", 2), FrameCell(2, "b", 2), FrameCell(10, "z", 2))
        val g = FrameGroup.resize(gap, setOf(0, 2), 2, 12, 1000)!!
        assertEquals(10, g.edit.cells.first { it.file == "z" }.start)
    }

    @Test fun unpickedCellInsideTheGroupFollowsWithItsOwnHold() {
        val r = FrameGroup.resize(cells, setOf(0, 4), 2, 8, 1000)!!
        assertEquals(listOf("a0+4", "b4+2", "c6+4", "d10+2"), layout(r))
    }

    @Test fun ghostsMatchTheRealEdit() {
        val spans = listOf(intArrayOf(0, 2), intArrayOf(2, 4), intArrayOf(4, 6), intArrayOf(6, 8))
        val moved = FrameGroup.movedSpans(spans, setOf(2, 4), 3)
        assertEquals(listOf(listOf(5, 7), listOf(7, 9)), moved.map { it.toList() })
        assertEquals("призрак не уходит левее 0", 0, FrameGroup.movedSpans(spans, setOf(2, 4), -9).first()[0])
        val span = FrameGroup.resizedSpan(spans, setOf(2, 4), 1)!!
        val real = FrameGroup.resize(cells, setOf(2, 4), 1, 8, 1000)!!
        val lastPicked = real.edit.cells.filter { it.start in real.starts }.maxBy { it.start }
        assertEquals(listOf(2, lastPicked.start + lastPicked.hold), span.toList())
        assertNull(FrameGroup.resizedSpan(spans, setOf(2), 1))
    }

    @Test fun viewModelAndTimelineAreWired() {
        val vm = kt("ui/MainViewModel.kt")
        for (s in listOf("fun moveFrameGroup(", "fun resizeFrameGroup(", "private fun duplicateFrameGroup(", "FrameGroup.duplicate(", "FrameGroup.move(", "FrameGroup.resize("))
            assertTrue(s, vm.contains(s))
        assertTrue("«−/+» группы сливаются в одну запись Undo", vm.contains("grouplen"))
        val tl = kt("ui/timeline/TimelinePanel.kt")
        assertTrue(tl.contains("FrameGroup.movedSpans(") && tl.contains("FrameGroup.resizedSpan("))
        assertTrue(tl.contains("\"Дубль группы\"") && tl.contains("Длина группы:"))
        val pairs = listOf(File("tools/i18n/pairs2.py"), File("../tools/i18n/pairs2.py")).first { it.isFile }.readText()
        assertTrue(pairs.contains("\nДубль группы|"))
        assertNotNull(Regex("TutorialStep\\(\"Группа рисунков\"").find(kt("ui/projects/TutorialsScreen.kt")))
    }
}
