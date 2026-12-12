package com.vibetoon

import com.vibetoon.domain.raster.LassoFill
import com.vibetoon.domain.raster.SelectionEdge
import com.vibetoon.domain.raster.SelectionExtract
import com.vibetoon.domain.raster.SelectionOps
import com.vibetoon.domain.raster.SelectionOutlineMap
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** 0.3.9: мягкий край лассо/овала - покрытие вместо ступенек, плавная заливка и векторный контур на экране. */
class SelectionEdgeTest {
    private fun u(b: Byte) = b.toInt() and 0xFF

    @Test fun rectangleCoverageIsFullInsideAndEmptyOutside() {
        val cov = SelectionEdge.coverage(20, 20, floatArrayOf(5f, 5f, 15f, 5f, 15f, 15f, 5f, 15f))!!
        assertEquals(255, u(cov[10 * 20 + 10]))
        assertEquals(0, u(cov[2 * 20 + 2]))
        assertEquals(0, u(cov[10 * 20 + 16]))
        val bin = SelectionEdge.binary(cov)
        assertEquals(100, bin.count { it.toInt() == 1 })
    }

    @Test fun halfPixelEdgeIsPartial() {
        val cov = SelectionEdge.coverage(10, 10, floatArrayOf(2f, 2f, 6.5f, 2f, 6.5f, 8f, 2f, 8f))!!
        val edge = u(cov[5 * 10 + 6])
        assertTrue("edge $edge", edge in 96..160)
        assertEquals(255, u(cov[5 * 10 + 5]))
    }

    @Test fun ovalEdgeIsSmooth() {
        val cov = SelectionEdge.ovalCoverage(64, 64, 4f, 4f, 60f, 60f)!!
        val partial = cov.count { u(it) in 1..254 }
        assertTrue("мягкий край: $partial", partial > 50)
        assertEquals(255, u(cov[32 * 64 + 32]))
        assertEquals(0, u(cov[0]))
        assertNull(SelectionEdge.ovalCoverage(64, 64, 4f, 4f, 4.2f, 30f))
    }

    @Test fun binaryThresholdIsHalf() {
        val b = SelectionEdge.binary(byteArrayOf(0, 127, 128.toByte(), 255.toByte()))
        assertArrayEquals(byteArrayOf(0, 0, 1, 1), b)
        assertArrayEquals(byteArrayOf(0, 255.toByte()), SelectionEdge.fromBinary(byteArrayOf(0, 1)))
    }

    @Test fun combineOps() {
        val a = byteArrayOf(0, 100, 255.toByte(), 200.toByte())
        val b = byteArrayOf(255.toByte(), 50, 128.toByte(), 0)
        assertArrayEquals(b, SelectionEdge.combine(a, b, SelectionOps.Combine.REPLACE))
        assertEquals(listOf(255, 100, 255, 200), SelectionEdge.combine(a, b, SelectionOps.Combine.ADD).map(::u))
        assertEquals(listOf(0, 50, 128, 0), SelectionEdge.combine(a, b, SelectionOps.Combine.INTERSECT).map(::u))
        val sub = SelectionEdge.combine(a, b, SelectionOps.Combine.SUBTRACT).map(::u)
        assertEquals(0, sub[0]); assertEquals(200, sub[3]); assertTrue(sub[2] in 126..128); assertTrue(sub[1] in 79..81)
        assertTrue(SelectionEdge.combine(null, b, SelectionOps.Combine.SUBTRACT).all { it.toInt() == 0 })
        assertEquals(listOf(255, 155, 0), SelectionEdge.invert(byteArrayOf(0, 100, 255.toByte())).map(::u))
    }

    @Test fun clearSoftScalesPremultipliedPixel() {
        val px = ByteArray(2 * 4) { 200.toByte() }
        val cov = byteArrayOf(255.toByte(), 128.toByte())
        val r = SelectionEdge.clearSoft(px, 0, 2, 1, cov)!!
        assertEquals(0, u(r.after[0])); assertEquals(0, u(r.after[3]))
        for (c in 4..7) assertTrue(u(r.after[c]) in 98..102)
        assertEquals(200, u(r.before[7]))
        assertNull(SelectionEdge.clearSoft(px, 0, 2, 1, ByteArray(2)))
    }

    @Test fun gridAveragesBlocksAndOverlayAlphaFollowsCoverage() {
        val w = 1024; val h = 4
        val mask = ByteArray(w * h) { if (it % w < 512) 1 else 0 }
        val g = SelectionEdge.grid(mask, null, w, h)!!
        assertEquals(2, g.step); assertEquals(512, g.w); assertEquals(2, g.h)
        assertEquals(1f, g.v[0], 0f); assertEquals(0f, g.v[511], 0f)
        val px = SelectionEdge.overlayPixels(g, 0x443B82F6)
        assertEquals(0x44, px[0] ushr 24); assertEquals(0, px[511])
        val soft = ByteArray(4) { 128.toByte() }
        val gs = SelectionEdge.grid(ByteArray(4), soft, 2, 2)!!
        assertEquals(128f / 255f, gs.v[0], 1e-4f)
    }

    @Test fun outlineOfDiscIsOneClosedLoopOnTheEdge() {
        val w = 64; val h = 64
        val cov = SelectionEdge.ovalCoverage(w, h, 12f, 12f, 52f, 52f)!!
        val g = SelectionEdge.grid(SelectionEdge.binary(cov), cov, w, h)!!
        val lines = SelectionEdge.outline(g)
        assertEquals(1, lines.size)
        val l = lines[0]
        assertEquals(l[0], l[l.size - 2], 1e-4f); assertEquals(l[1], l[l.size - 1], 1e-4f)   // замкнут
        var i = 0
        while (i < l.size) { val r = hypot(l[i] - 32f, l[i + 1] - 32f); assertTrue("r=$r", r in 19f..21f); i += 2 }
        assertTrue(SelectionEdge.pointCount(lines) > 40)
    }

    @Test fun outlineClosesAtLayerBorder() {
        val mask = ByteArray(10 * 10) { 1 }
        val lines = SelectionEdge.outline(SelectionEdge.grid(mask, null, 10, 10)!!)
        assertEquals(1, lines.size)
        val l = lines[0]
        assertEquals(l[0], l[l.size - 2], 1e-4f)
        assertTrue(SelectionEdge.outline(SelectionEdge.grid(ByteArray(100), null, 10, 10)!!).isEmpty())
    }

    @Test fun twoRegionsGiveTwoLoops() {
        val w = 30; val h = 10
        val mask = ByteArray(w * h) { val x = it % w; val y = it / w; if (y in 2..7 && (x in 2..8 || x in 20..27)) 1 else 0 }
        assertEquals(2, SelectionEdge.outline(SelectionEdge.grid(mask, null, w, h)!!).size)
    }

    @Test fun outlineMapsAffinelyToScreen() {
        val lines = listOf(floatArrayOf(0f, 0f, 100f, 0f, 0f, 50f))
        // слой 100x50 на экране: сдвиг (10, 20), масштаб 2
        val s = SelectionOutlineMap.toScreen(lines, 100, 50, floatArrayOf(10f, 20f, 210f, 20f, 10f, 120f))[0]
        assertArrayEquals(floatArrayOf(10f, 20f, 210f, 20f, 10f, 120f), s, 1e-4f)
        assertTrue(SelectionOutlineMap.toScreen(lines, 0, 50, FloatArray(6)).isEmpty())
    }

    @Test fun lassoFillRespectsSoftSelection() {
        val w = 4; val h = 1
        val px = ByteArray(w * h * 4)
        val cov = LassoFill.coverage(floatArrayOf(-1f, -1f, 5f, -1f, 5f, 2f, -1f, 2f), w, h)!!
        val sel = byteArrayOf(0, 64, 128.toByte(), 255.toByte())
        val r = LassoFill.apply(px, 0, w, h, cov, 0xFFFF0000.toInt(), 1f, selectionCoverage = sel)
        assertNotNull(r)
        val out = px.copyOf()
        val rr = r!!
        for (yy in 0 until rr.rect.h) for (xx in 0 until rr.rect.w) for (c in 0..3)
            out[((rr.rect.y + yy) * w + rr.rect.x + xx) * 4 + c] = rr.after[(yy * rr.rect.w + xx) * 4 + c]
        val alphas = (0 until w).map { u(out[it * 4 + 3]) }
        assertEquals(0, alphas[0]); assertEquals(255, alphas[3])
        assertTrue(alphas[1] in 60..68); assertTrue(alphas[2] in 124..132)
    }

    @Test fun softExtractSplitsPixelBetweenPartAndRest() {
        val rgba = byteArrayOf(200.toByte(), 100, 0, 200.toByte())
        val r = SelectionExtract.extract(rgba, 0, 1, 1, byteArrayOf(1), byteArrayOf(128.toByte()))!!
        val a = r.argb[0] ushr 24
        assertTrue("part alpha $a", a in 98..102)
        assertEquals(255, r.argb[0] shr 16 and 0xFF)   // прямой цвет не темнеет
        assertTrue(u(r.cut.after[3]) in 98..102)          // в слое осталась вторая половина
        // без покрытия - как раньше: пиксель целиком
        val hard = SelectionExtract.extract(rgba, 0, 1, 1, byteArrayOf(1))!!
        assertEquals(200, hard.argb[0] ushr 24)
        assertEquals(0, u(hard.cut.after[3]))
    }
}
