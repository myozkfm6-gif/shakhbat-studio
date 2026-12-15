package com.vibetoon

import com.vibetoon.domain.raster.RasterMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.6.2: заливка на рисованных и покадровых слоях - порог, «Расшир.», «Зазор», образец «Все слои»: не вытекает за
 * замкнутый контур и не заливает весь кадр, когда контур на другом слое.
 */
class FillLeakTest {
    private val W = 48
    private val H = 48

    /** Прозрачный слой с чёрным квадратным контуром 10..37 толщиной [t]; [gap] - щель в верхней стороне. */
    private fun ring(t: Int = 1, gap: Int = 0, alpha: Int = 255): ByteArray {
        val px = ByteArray(W * H * 4)
        for (y in 10..37) for (x in 10..37) {
            val edge = x < 10 + t || x > 37 - t || y < 10 + t || y > 37 - t
            if (edge) px[(y * W + x) * 4 + 3] = alpha.toByte()
        }
        if (gap > 0) for (x in 22 until 22 + gap) for (y in 10 until 10 + t) px[(y * W + x) * 4 + 3] = 0
        return px
    }

    private fun lines(vararg layers: ByteArray, sx: Int = 24, sy: Int = 24, threshold: Int = 32): ByteArray {
        val b = ByteArray(W * H)
        for (l in layers) RasterMath.addBarrier(b, l, 0, W, H, sx, sy, threshold)
        return b
    }

    /** Заливка красным по плану 0.6.2: возвращает «после» во весь слой (для проверки любого пикселя). */
    private fun fill(target: ByteArray, lines: ByteArray, expand: Int, gap: Int, sx: Int = 24, sy: Int = 24): ByteArray {
        val region = RasterMath.floodPlan(lines, W, H, sx, sy, gap)
        val res = RasterMath.fillResult(target, 0, W, H, region, 0xFFFF0000.toInt(), expand, gap, lines)!!
        val out = target.copyOf()
        for (y in 0 until res.rect.h) System.arraycopy(res.after, y * res.rect.w * 4, out, ((res.rect.y + y) * W + res.rect.x) * 4, res.rect.w * 4)
        return out
    }

    private fun red(px: ByteArray, x: Int, y: Int) = px[(y * W + x) * 4].toInt() and 0xFF
    private fun alpha(px: ByteArray, x: Int, y: Int) = px[(y * W + x) * 4 + 3].toInt() and 0xFF

    @Test fun expandNeverCrossesAThinClosedLine() {
        // линия 1 px, «Расшир.» 6: раньше цвет выходил на 1-6 px наружу контура
        val px = ring(t = 1)
        for (e in 0..6) {
            val out = fill(px, lines(px), expand = e, gap = 0)
            assertEquals("внутри залито, e=$e", 255, red(out, 24, 24))
            assertEquals("снаружи у линии чисто, e=$e", 0, alpha(out, 9, 24))
            assertEquals("снаружи сверху чисто, e=$e", 0, alpha(out, 24, 9))
            assertEquals("линия осталась чёрной, e=$e", 0, red(out, 10, 24))
        }
    }

    @Test fun closedGapDoesNotLeakEvenWithMaxExpand() {
        val px = ring(t = 1, gap = 3)
        for (g in 2..8) for (e in listOf(0, 3, 6)) {
            val out = fill(px, lines(px), expand = e, gap = g)
            assertEquals("внутри, g=$g e=$e", 255, red(out, 24, 24))
            for (x in 18..30) assertEquals("над щелью снаружи, g=$g e=$e x=$x", 0, alpha(out, x, 8))
            assertEquals(0, alpha(out, 5, 5))
        }
    }

    @Test fun gapFillStillReachesTheLine() {
        // кайма у контура после закрытия щелей закрашена (нет белого ободка между цветом и линией)
        val px = ring(t = 2)
        val out = fill(px, lines(px), expand = 1, gap = 3)
        for (x in 12..35) assertEquals("x=$x", 255, alpha(out, x, 12))
        assertEquals(255, red(out, 12, 24)); assertEquals(255, red(out, 35, 35))
    }

    @Test fun lineOnAnotherLayerStopsTheFillWithAllLayers() {
        // покадровый слой цвета пуст, контур - на слое линий над ним
        val color = ByteArray(W * H * 4)
        val ink = ring(t = 1)
        // «Этот слой»: барьера нет - вся заливка до краёв (весь кадр)
        val only = RasterMath.floodPlan(lines(color), W, H, 24, 24, 2)
        assertEquals(W * H, RasterMath.count(only))
        assertTrue(RasterMath.touchesAllEdges(only, W, H))
        // «Все слои»: контур со слоя линий - залито только внутри
        val both = lines(color, ink)
        val region = RasterMath.floodPlan(both, W, H, 24, 24, 2)
        assertFalse(RasterMath.touchesAllEdges(region, W, H))
        val out = fill(color, both, expand = 1, gap = 2)
        assertEquals(255, red(out, 24, 24))
        assertEquals(0, alpha(out, 5, 5))
        // цвет подведён под линию другого слоя (без просвета), но не дальше
        assertEquals(255, alpha(out, 10, 24))
        assertEquals(0, alpha(out, 9, 24))
    }

    @Test fun refillOnColourLayerKeepsNeighbourAreas() {
        // слой цвета: левая половина контура уже залита синим, правая - пуста; линия - на другом слое
        val ink = ring(t = 1)
        val color = ByteArray(W * H * 4)
        for (y in 11..36) for (x in 11..23) { val i = (y * W + x) * 4; color[i + 2] = 255.toByte(); color[i + 3] = 255.toByte() }
        val out = fill(color, lines(color, ink, sx = 30, sy = 24), expand = 0, gap = 0, sx = 30, sy = 24)
        assertEquals(255, red(out, 30, 24))
        assertEquals("синяя половина не тронута", 0, red(out, 15, 24))
    }

    @Test fun thresholdControlsSoftLines() {
        // слабая линия (альфа 20): при пороге 32 её нет - заливка вытекает, при пороге 8 держит
        val px = ring(t = 1, alpha = 20)
        assertTrue(RasterMath.touchesAllEdges(RasterMath.floodPlan(lines(px, threshold = 32), W, H, 24, 24, 0), W, H))
        assertFalse(RasterMath.touchesAllEdges(RasterMath.floodPlan(lines(px, threshold = 8), W, H, 24, 24, 0), W, H))
    }

    @Test fun seedOnTheLineRecoloursOnlyTheLineAndOutsideFillsNothing() {
        val px = ring(t = 1)
        // касание по самой линии перекрашивает только линию (108 пикселей контура), внутрь и наружу не идёт
        val onLine = RasterMath.floodPlan(lines(px, sx = 10, sy = 24), W, H, 10, 24, 0)
        assertEquals(108, RasterMath.count(onLine))
        assertEquals(0, onLine[24 * W + 24].toInt())
        assertEquals(0, RasterMath.count(RasterMath.floodPlan(lines(px), W, H, -1, 24, 0)))
        assertEquals(0, RasterMath.count(RasterMath.floodPlan(lines(px), W, H, 24, H, 0)))
    }

    @Test fun legacyFloodRegionIsUnchanged() {
        val px = ring(t = 2)
        val old = RasterMath.floodRegion(px, 0, W, H, 24, 24, 16, 0)
        val plan = RasterMath.floodPlan(lines(px, threshold = 16), W, H, 24, 24, 0)
        assertTrue(old.contentEquals(plan))
        assertEquals(24 * 24, RasterMath.count(old))
    }

    @Test fun bigLayerFillIsFastWithoutAHugeStack() {
        val w = 2048; val h = 2048
        // лабиринт вертикальных полос с проходами: много строк в стеке
        val px = ByteArray(w * h * 4)
        for (x in 8 until w step 16) for (y in 0 until h) if ((x / 16) % 2 == 0 && y < h - 8 || (x / 16) % 2 == 1 && y > 8) px[(y * w + x) * 4 + 3] = 255.toByte()
        val t0 = System.nanoTime()
        val b = ByteArray(w * h)
        RasterMath.addBarrier(b, px, 0, w, h, 1, 1, 32)
        val region = RasterMath.floodPlan(b, w, h, 1, 1, 0)
        val res = RasterMath.fillResult(px, 0, w, h, region, 0xFF00FF00.toInt(), 1, 0, b)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertNotNull(res)
        assertTrue("заливка прошла весь лабиринт", RasterMath.count(region) > w * h / 2)
        assertTrue("заливка 2048² за $ms мс", ms < 8000)
    }
}
