package com.vibetoon

import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.FrameClipboard
import com.vibetoon.domain.project.FrameRipple
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.3.6: покадровый слой - перенос рисунка (раньше ручки красной рамки накрывали квадрат начала, и рисунок под
 * плейхедом не переносился), выделение рисунков долгим нажатием и буфер «Копировать / Вырезать / Вставить».
 */
class Release036FramesTest {
    private val fw = 20f          // ширина кадра, px
    private val hr = 18f          // ручка
    private val reach = 10f
    // рисунки: 0..3, 3..4 (узкий, 1 кадр), 6..10 (после промежутка)
    private val spans = listOf(intArrayOf(0, 3), intArrayOf(3, 4), intArrayOf(6, 10))

    private fun hit(x: Float, sel: IntArray?) = FrameRipple.cellHit(spans, sel, x, fw, hr, reach, 0f, 400f, 24f)

    @Test fun selectedDrawingMovesFromItsMiddle() {
        val sel = spans[2]   // под плейхедом: 120..200 px
        assertEquals(FrameRipple.CellHit(3, 6, true), hit(160f, sel))     // середина - перенос (раньше - нельзя)
        assertEquals(1, hit(125f, sel)!!.mode)                            // у левого края - ручка начала
        assertEquals(2, hit(195f, sel)!!.mode)                            // у правого - длина
        assertEquals(2, hit(205f, sel)!!.mode)                            // чуть снаружи справа - тоже длина
        assertEquals(6, hit(160f, sel)!!.start)
    }

    @Test fun narrowSelectedDrawingKeepsBothHandlesAndAMiddle() {
        val sel = spans[1]   // 60..80 px - один кадр
        assertEquals(1, hit(61f, sel)!!.mode)
        assertEquals(2, hit(79f, sel)!!.mode)
        assertEquals(3, hit(70f, sel)!!.mode)   // середина узкого - перенос (и долгое нажатие на ручке - тоже перенос)
    }

    @Test fun otherDrawingsMoveByBodyStartSquareInstantly() {
        val sel = spans[2]
        val h = hit(10f, sel)!!   // квадрат начала первого рисунка
        assertEquals(3, h.mode); assertEquals(0, h.start); assertTrue(h.instant)
        val body = hit(50f, sel)!!   // тело первого рисунка, далеко от квадрата: перенос после долгого нажатия
        assertEquals(0, body.start); assertFalse(body.instant)
        assertNull(hit(100f, sel))    // пустой промежуток 4..6
        assertNull(hit(3f, sel))      // у края плашки (ближе центра квадрата) - касание плашке
        assertNull(FrameRipple.cellHit(spans, null, Float.NaN, fw, hr, reach, 0f, 400f, 24f))
        assertNull(FrameRipple.cellHit(spans, null, 10f, 0f, hr, reach, 0f, 400f, 24f))
    }

    private val cells = listOf(FrameCell(0, "a", 3), FrameCell(3, "b", 1), FrameCell(6, "c", 4))

    @Test fun pastePointRespectsPlayhead() {
        assertEquals(3, FrameRipple.pastePoint(cells, 3, 20))   // на начале рисунка - на плейхед
        assertEquals(5, FrameRipple.pastePoint(cells, 5, 20))   // пустой промежуток - на плейхед
        assertEquals(10, FrameRipple.pastePoint(cells, 8, 20))  // внутри рисунка - сразу за ним
        assertEquals(3, FrameRipple.pastePoint(cells, 1, 20))
    }

    @Test fun insertBlockShiftsFollowingAndKeepsGaps() {
        val block = listOf(FrameCell(0, "x", 2), FrameCell(3, "y", 1))   // промежуток 1 кадр внутри блока, длина 4
        val e = FrameRipple.insertBlock(cells, 3, block, 20, 1000)!!
        assertEquals(listOf(0 to "a", 3 to "x", 6 to "y", 7 to "b", 10 to "c"), e.cells.map { it.start to it.file })
        assertEquals(3, e.target)
        assertEquals(2, e.cells.first { it.file == "x" }.hold)
        // в промежуток 4..6 блок из одного кадра встаёт без сдвига
        val g = FrameRipple.insertBlock(cells, 4, listOf(FrameCell(0, "z", 1)), 20, 1000)!!
        assertEquals(listOf(0, 3, 4, 6), g.cells.map { it.start })
        // за концом проекта - проект удлиняется, за пределом - null
        assertEquals(14, FrameRipple.insertBlock(cells, 10, listOf(FrameCell(0, "w", 4)), 10, 1000)!!.duration)
        assertNull(FrameRipple.insertBlock(cells, 10, listOf(FrameCell(0, "w", 4)), 10, 12))
        assertNull(FrameRipple.insertBlock(cells, 3, emptyList(), 20, 1000))
    }

    @Test fun clipboardTakesRelativeOffsetsAndLengths() {
        val e = FrameClipboard.take(cells, setOf(3, 6), 20)
        assertEquals(listOf(FrameClipboard.Entry(0, "b", 1), FrameClipboard.Entry(3, "c", 4)), e)
        assertEquals(7, FrameClipboard.Clip("p", e).span)
        assertTrue(FrameClipboard.take(cells, setOf(99), 20).isEmpty())
        // рисунок без своей длины - до следующего
        val open = listOf(FrameCell(0, "a"), FrameCell(5, "b"))
        assertEquals(5, FrameClipboard.take(open, setOf(0), 20).single().length)
        assertEquals(listOf(FrameCell(0, "n1", 1), FrameCell(3, "n2", 4)), FrameClipboard.block(e, listOf("n1", "n2")))
    }

    @Test fun cutKeepsAtLeastOneDrawingAndOthersInPlace() {
        assertEquals(listOf(FrameCell(0, "a", 3), FrameCell(6, "c", 4)), FrameClipboard.remove(cells, setOf(3)))
        assertNull(FrameClipboard.remove(cells, setOf(0, 3, 6)))
        assertNull(FrameClipboard.remove(cells, setOf(42)))
    }

    @Test fun pickToggleAndValidation() {
        val s = FrameClipboard.toggle(emptySet(), 3)
        assertEquals(setOf(3), s)
        assertEquals(emptySet<Int>(), FrameClipboard.toggle(s, 3))
        assertEquals(setOf(0), FrameClipboard.valid(setOf(0, 5), cells))
    }

    @Test fun uiWiring() {
        val root = listOf(File("src/main/java/com/vibetoon"), File("app/src/main/java/com/vibetoon")).first { it.isDirectory }
        val tl = File(root, "ui/timeline/TimelinePanel.kt").readText()
        for (s in listOf("FrameRipple.cellHit(all, sel,", "vm.toggleCellPick(id, from)", "vm.copyFrames()", "vm.cutFrames()", "vm.pasteFrames()",
                "\"Копировать рисунки\"", "\"Вырезать рисунки\"", "\"Вставить рисунки\"", "cellLongAt[0]", "?.instant == true"))
            assertTrue(s, tl.contains(s))
        val vm = File(root, "ui/MainViewModel.kt").readText()
        for (s in listOf("fun copyFrames()", "fun cutFrames()", "fun pasteFrames()", "FrameRipple.pastePoint(cells0, _frame.value, duration())",
                "commitCells(m.id, rest, _frame.value,", "commitCellEdit(m.id, edit, \"Вставлено рисунков:"))
            assertTrue(s, vm.contains(s))
    }
}
