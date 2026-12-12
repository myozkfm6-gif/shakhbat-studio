package com.vibetoon

import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.MediaItem
import com.vibetoon.domain.project.MediaKind
import com.vibetoon.domain.raster.LayerCanvasCover
import com.vibetoon.domain.raster.LayerCanvasCover.Pad
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.3.9: «невидимая стена» - после поворота/уменьшения слоя текстура дополняется полями до краёв холста. */
class LayerCanvasCoverTest {
    private fun quad(x: Float, y: Float, w: Float, h: Float) = floatArrayOf(x, y, x + w, y, x + w, y + h, x, y + h)

    @Test fun coveredCanvasNeedsNoPad() {
        assertNull(LayerCanvasCover.plan(quad(0f, 0f, 100f, 100f), 100, 100, 100, 100))
        assertNull(LayerCanvasCover.plan(quad(-10f, -10f, 120f, 120f), 120, 120, 100, 100))
        // меньше допуска (округления) - тоже без полей
        assertNull(LayerCanvasCover.plan(quad(0.5f, 0f, 99.5f, 100f), 100, 100, 100, 100))
    }

    @Test fun shrunkLayerGetsPadOnAllSides() {
        // слой 100x100 уменьшен вдвое и стоит в центре холста 100x100: в пикселях текстуры холст - от -50 до 150
        val p = LayerCanvasCover.plan(quad(25f, 25f, 50f, 50f), 100, 100, 100, 100)!!
        val m = LayerCanvasCover.MARGIN
        assertEquals(Pad(50 + m, 50 + m, 50 + m, 50 + m), p)
    }

    @Test fun movedLayerPadsOnlyUncoveredSide() {
        val p = LayerCanvasCover.plan(quad(40f, 0f, 100f, 100f), 100, 100, 100, 100)!!
        assertEquals(40 + LayerCanvasCover.MARGIN, p.left)
        assertEquals(0, p.top); assertEquals(0, p.right); assertEquals(0, p.bottom)
    }

    @Test fun rotatedLayerCoversCanvasCorners() {
        // слой 100x100 повёрнут на 45° вокруг центра холста 100x100
        val c = 50f; val r = 50f * Math.sqrt(2.0).toFloat()
        val q = floatArrayOf(c, c - r, c + r, c, c, c + r, c - r, c)
        val p = LayerCanvasCover.plan(q, 100, 100, 100, 100)!!
        assertTrue(p.left > 0 && p.top > 0 && p.right > 0 && p.bottom > 0)
        // все четыре угла холста попадают в расширенную текстуру
        val ex = (q[2] - q[0]); val ey = (q[3] - q[1]); val fx = (q[6] - q[0]); val fy = (q[7] - q[1]); val det = ex * fy - ey * fx
        for ((cx, cy) in listOf(0f to 0f, 100f to 0f, 100f to 100f, 0f to 100f)) {
            val u = ((cx - q[0]) * fy - (cy - q[1]) * fx) / det * 100; val v = (ex * (cy - q[1]) - ey * (cx - q[0])) / det * 100
            assertTrue(u >= -p.left - 0.01f && u <= 100 + p.right + 0.01f && v >= -p.top - 0.01f && v <= 100 + p.bottom + 0.01f)
        }
    }

    @Test fun limitsSideAndArea() {
        val p = LayerCanvasCover.plan(quad(450f, 450f, 100f, 100f), 1000, 1000, 1000, 1000, maxSide = 2048, maxPixels = 4_194_304L)!!
        assertTrue(p.width(1000) <= 2048 && p.height(1000) <= 2048)
        assertTrue(p.width(1000).toLong() * p.height(1000) <= 4_194_304L)
        // текстура уже на пределе площади - расширять нельзя
        assertNull(LayerCanvasCover.plan(quad(450f, 450f, 100f, 100f), 2048, 2048, 1000, 1000))
        assertNull(LayerCanvasCover.plan(floatArrayOf(0f, 0f, 1f, 1f, 2f, 2f, 3f, 3f), 10, 10, 100, 100))   // вырожденный
    }

    @Test fun padRgbaCopiesSourceIntoTransparentField() {
        val src = ByteArray(8 + 2 * 1 * 4) { (it + 1).toByte() }
        val out = LayerCanvasCover.padRgba(src, 8, 2, 1, Pad(1, 1, 0, 2))!!
        assertEquals(3 * 4 * 4, out.size)
        val row1 = out.copyOfRange((1 * 3 + 1) * 4, (1 * 3 + 3) * 4)
        assertArrayEquals(src.copyOfRange(8, 16), row1)
        assertEquals(src.copyOfRange(8, 16).sumOf { it.toInt() }, out.sumOf { it.toInt() })
        assertNull(LayerCanvasCover.padRgba(ByteArray(4), 0, 2, 2, Pad(0, 0, 0, 0)))
    }

    @Test fun grownMediaKeepsPixelDensityAndPosition() {
        val m = MediaItem(100001, MediaKind.IMAGE, "ink", "assets/ink.png", 100, 50, 10f, 20f, 200f, 100f)
        val g = LayerCanvasCover.grownMedia(m, 100, 50, Pad(10, 5, 20, 0))!!
        assertEquals(130, g.srcWidth); assertEquals(55, g.srcHeight)
        assertEquals(-10f, g.x, 1e-4f); assertEquals(10f, g.y, 1e-4f)
        assertEquals(260f, g.w, 1e-4f); assertEquals(110f, g.h, 1e-4f)
        assertEquals(g.w / g.srcWidth, m.w / 100, 1e-5f)
        assertNull(LayerCanvasCover.grownMedia(m.copy(kind = MediaKind.TEXT), 100, 50, Pad(1, 1, 1, 1)))
    }

    @Test fun pivotStaysAtOldCenter() {
        val m = MediaItem(100001, MediaKind.IMAGE, "ink", "assets/ink.png", 100, 50, 10f, 20f, 200f, 100f)
        assertEquals(110f to 70f, LayerCanvasCover.keptPivot(m, null))
        assertEquals(1f to 2f, LayerCanvasCover.keptPivot(m, 1f to 2f))
    }

    @Test fun cellsRenamedOrRejected() {
        val cells = listOf(FrameCell(0, "assets/a.png"), FrameCell(4, "assets/b.png", 2))
        val r = LayerCanvasCover.renamedCells(cells, mapOf("assets/a.png" to "assets/a2.png", "assets/b.png" to "assets/b2.png"))!!
        assertEquals(listOf(FrameCell(0, "assets/a2.png"), FrameCell(4, "assets/b2.png", 2)), r)
        assertNull(LayerCanvasCover.renamedCells(cells, mapOf("assets/a.png" to "x")))
    }

    @Test fun padScalesToOtherCellSize() {
        assertEquals(Pad(5, 10, 0, 2), Pad(10, 20, 0, 4).scaledTo(100, 100, 50, 50))
        val p = Pad(1, 2, 3, 4)
        assertTrue(p === p.scaledTo(10, 10, 10, 10))
    }

    @Test fun rejectionReasons() {
        val m = MediaItem(100001, MediaKind.IMAGE, "ink", "assets/ink.png", 2, 2, 0f, 0f, 2f, 2f)
        assertNull(LayerCanvasCover.rejection(m, false, false))
        assertEquals(LayerCanvasCover.Reason.NOT_RASTER, LayerCanvasCover.rejection(null, false, false))
        assertEquals(LayerCanvasCover.Reason.NOT_RASTER, LayerCanvasCover.rejection(m.copy(vector = true), false, false))
        assertEquals(LayerCanvasCover.Reason.DEFORMED, LayerCanvasCover.rejection(m, true, true))
        assertEquals(LayerCanvasCover.Reason.CROPPED, LayerCanvasCover.rejection(m, false, true))
        assertNotNull(LayerCanvasCover.rejection(m.copy(kind = MediaKind.VIDEO), false, false))
    }
}
