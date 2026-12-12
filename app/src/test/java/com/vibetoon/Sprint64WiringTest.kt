package com.vibetoon

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Спринт 64: проводка в редактор - текстом исходника. Поведение (пиксели, маски, Undo/Redo патчами, очередь истории,
 * согласование рисунка кадра) проверяет Sprint64Test.
 */
class Sprint64WiringTest {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private val vm by lazy { file("src/main/java/com/vibetoon/ui/MainViewModel.kt").readText() }

    private fun body(start: String): String {
        val i = vm.indexOf(start)
        assertTrue("нет: $start", i >= 0)
        val s = vm.substring(i)
        return s.substring(0, s.indexOf("\n    }\n").let { if (it < 0) s.length else it })
    }

    @Test fun transformsOnFrameLayersGoInPlaceBeforeOldPolicy() {
        val m = body("private fun moveSelectionExpanded(")
        val route = m.indexOf("if (route != com.vibetoon.domain.raster.SelectionRoute.Route.EXPANDED)")
        val policy = m.indexOf("safeSelectionSource(src, separating = false)")
        assertTrue(route in 0 until policy)
        assertTrue(m.contains("SelectionRoute.Route.IN_PLACE_CLIPPED -> transformSelectionInPlace(s, op, clip = true)"))
        assertTrue(m.contains("InPlaceSelectionTransform.Op.Warp(warp)"))
        val g = body("fun beginSelectionGesture(")
        assertTrue(g.contains("SelectionRoute.transformable(selectionRoute(s.id))"))
        assertFalse(g.contains("safeSelectionSource"))
        val up = body("private fun selMoveRoute(")   // 0.3.9: маршрут вынесен из selMoveUp (живой перенос)
        assertTrue(up.contains("InPlaceSelectionTransform.Op.Move(dx, dy), clip = true"))
        val t = body("private fun transformSelectionInPlace(")
        assertTrue(t.contains("commitRaster(s.id, patch.rect, patch.before, patch.after, readCell)"))
        assertTrue(t.contains("_selectionExtractBusy.value = true") && t.contains("finally { _selectionExtractBusy.value = false }"))
        assertTrue(body("private fun selectionRoute(").contains("FrameMath.visible(m.cells, _frame.value, duration()) == null"))
    }

    @Test fun undoRedoAreSerialisedThroughTheQueue() {
        assertTrue(vm.contains("fun undo() = requestHistoryStep(com.vibetoon.domain.paint.HistoryStepQueue.Step.UNDO)"))
        assertTrue(vm.contains("fun redo() = requestHistoryStep(com.vibetoon.domain.paint.HistoryStepQueue.Step.REDO)"))
        val r = body("private fun requestHistoryStep(")
        assertTrue(r.contains("HistoryGate.decide(historyBusy(), waited)"))
        assertTrue(r.contains("pixels?.join()"))
        val busy = body("private fun historyBusy()")
        for (s in listOf("pendingHistoryEntries.get()", "stroker != null", "_selectionExtractBusy.value", "cellBusy.isNotEmpty()", "historyPixelBusy")) assertTrue(s, busy.contains(s))
        val a = body("private fun applyPaint(")
        assertTrue("ждём GL", a.contains("done.await()"))
        assertTrue(body("private suspend fun showCellOf(").contains("CellSync.patchAllowed(file, cellShown[op.layerId], op.layerId in cellBusy)"))
    }

    @Test fun asyncHistoryEntriesAreCounted() {
        val up = body("private fun paintUpCore()")
        // спринт 65: счётчик ведут билеты PaintCommitOrder (reservePaintEntry = pendingEntryBegin + билет)
        assertTrue(up.contains("reservePaintEntry()") && up.contains("deliverPaint(layer, cellAtStroke, bytes, ticket)"))
        assertTrue(body("private fun reservePaintEntry(").contains("pendingEntryBegin()"))
        assertTrue(body("private fun finishPaintEntry(").contains("repeat(drain.closed) { pendingEntryEnd() }"))
        assertTrue(body("private fun deliverPaint(").contains("finishPaintEntry(ticket, op)"))
        for (f in listOf("private fun addBlankLayer(", "private fun addEmptyFrameAt(", "fun duplicateFrame()"))
            assertTrue(f, body(f).contains("pendingEntryBegin()"))
        assertTrue(body("fun clearLayer(id: Int, done: String").contains("reservePaintEntry()"))
        assertTrue(body("fun clearLayer(id: Int, done: String").contains("op.cellFile = readCell"))
    }

    @Test fun frameDrawingStaysInSync() {
        val c = body("private fun commitRaster(")
        assertTrue(c.contains("CellSync.commitAllowed(readCell, cellShown[id], id in cellBusy)"))
        val u = body("private fun updateCells(")
        assertTrue(u.contains("paintSizes[m.id] = intArrayOf(cellW, cellH)"))
        assertTrue(u.contains("CellSync.needsResync(now.cells, _frame.value, now.file, cellShown[m.id], actFile)"))
    }
}
