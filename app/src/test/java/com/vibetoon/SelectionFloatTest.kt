package com.vibetoon

import com.vibetoon.domain.project.MediaItem
import com.vibetoon.domain.project.MediaKind
import com.vibetoon.domain.raster.ExpandedLayerSnapshot
import com.vibetoon.domain.raster.SelectionEdge
import com.vibetoon.domain.raster.SelectionFloat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.3.9: живой перенос выделения - фрагмент, его рамка на экране, мягкий край после переноса, быстрый расчёт переноса. */
class SelectionFloatTest {
    private fun layer(w: Int, h: Int, fill: (Int, Int) -> IntArray?): ByteArray {
        val b = ByteArray(8 + w * h * 4)
        for (y in 0 until h) for (x in 0 until w) fill(x, y)?.let { c -> for (i in 0..3) b[8 + (y * w + x) * 4 + i] = c[i].toByte() }
        return b
    }

    @Test fun pieceIsCroppedToMaskBoundsAndUnpremultiplied() {
        val w = 8; val h = 6
        val rgba = layer(w, h) { _, _ -> intArrayOf(100, 50, 0, 128) }   // premultiplied, альфа 128
        val mask = ByteArray(w * h); for (y in 2..3) for (x in 1..4) mask[y * w + x] = 1
        val p = SelectionFloat.build(rgba, 8, w, h, mask)!!
        assertEquals(1, p.x); assertEquals(2, p.y); assertEquals(4, p.w); assertEquals(2, p.h)
        assertEquals(1, p.step); assertEquals(4, p.bw); assertEquals(2, p.bh)
        val c = p.argb[0]
        assertEquals(128, c ushr 24)
        assertEquals(199, (c shr 16) and 0xFF)   // 100 * 255 / 128
        assertEquals(100, (c shr 8) and 0xFF)
    }

    @Test fun pixelsOutsideMaskStayTransparentInsideBounds() {
        val w = 5; val h = 5
        val rgba = layer(w, h) { _, _ -> intArrayOf(255, 0, 0, 255) }
        val mask = ByteArray(w * h); mask[0] = 1; mask[2 * w + 2] = 1   // диагональ: рамка 3x3, внутри не всё выделено
        val p = SelectionFloat.build(rgba, 8, w, h, mask)!!
        assertEquals(3, p.bw); assertEquals(3, p.bh)
        assertEquals(0xFFFF0000.toInt(), p.argb[0])
        assertEquals(0, p.argb[1])
        assertEquals(0xFFFF0000.toInt(), p.argb[2 * 3 + 2])
    }

    @Test fun bigPieceIsDownsampledWithinMaxSide() {
        val w = 300; val h = 100
        val rgba = layer(w, h) { _, _ -> intArrayOf(0, 0, 255, 255) }
        val mask = ByteArray(w * h) { 1 }
        val p = SelectionFloat.build(rgba, 8, w, h, mask, maxSide = 64)!!
        assertTrue(p.bw <= 64 && p.bh <= 64)
        assertEquals(5, p.step)
        assertEquals(0xFF0000FF.toInt(), p.argb[0])
        assertEquals(300, p.w); assertEquals(100, p.h)
    }

    @Test fun emptyOrBrokenInputGivesNoPiece() {
        assertNull(SelectionFloat.build(ByteArray(8 + 16), 8, 2, 2, ByteArray(4)))
        assertNull(SelectionFloat.build(ByteArray(8), 8, 2, 2, ByteArray(4) { 1 }))
        assertNull(SelectionFloat.build(ByteArray(8 + 16), 8, 2, 2, ByteArray(3) { 1 }))
    }

    @Test fun unpremultiplyEdges() {
        assertEquals(0, SelectionFloat.unpremultiplied(10, 10, 10, 0))
        assertEquals(0xFF0A141E.toInt(), SelectionFloat.unpremultiplied(10, 20, 30, 255))
        val c = SelectionFloat.unpremultiplied(255, 255, 255, 10)   // переполнение не выходит за 255
        assertEquals(255, (c shr 16) and 0xFF)
    }

    @Test fun movedAndSimilarCorners() {
        val r = SelectionFloat.rectCorners(10.0, 20.0, 30.0, 40.0)
        assertArrayEquals(doubleArrayOf(10.0, 20.0, 40.0, 20.0, 40.0, 60.0, 10.0, 60.0), r, 1e-9)
        assertArrayEquals(doubleArrayOf(15.0, 17.0, 45.0, 17.0, 45.0, 57.0, 15.0, 57.0), SelectionFloat.moved(r, 5.0, -3.0), 1e-9)
        // поворот на 90° (a = 0, b = 1): (x, y) -> (-y, x)
        val rot = SelectionFloat.similar(r, 0.0, 1.0, 0.0, 0.0)
        assertEquals(-20.0, rot[0], 1e-9); assertEquals(10.0, rot[1], 1e-9)
        // тождество
        assertArrayEquals(r, SelectionFloat.similar(r, 1.0, 0.0, 0.0, 0.0), 1e-9)
    }

    @Test fun screenMappingFollowsLayerCorners() {
        // слой 100x50 на экране: левый верхний (10, 20), правый верхний (210, 20), левый нижний (10, 120) - масштаб 2
        val c = floatArrayOf(10f, 20f, 210f, 20f, 10f, 120f)
        val q = SelectionFloat.toScreen(SelectionFloat.rectCorners(25.0, 10.0, 50.0, 20.0), 100, 50, c)!!
        assertArrayEquals(floatArrayOf(60f, 40f, 160f, 40f, 160f, 80f, 60f, 80f), q, 1e-4f)
        assertNull(SelectionFloat.toScreen(doubleArrayOf(0.0, 0.0), 0, 50, c))
        assertNull(SelectionFloat.toScreen(doubleArrayOf(Double.NaN, 0.0), 100, 50, c))
    }

    @Test fun softEdgeTravelsWithPixels() {
        val w = 6; val h = 4
        val soft = ByteArray(w * h); soft[1 * w + 1] = -1; soft[1 * w + 2] = 100   // 255 внутри, 100 - кайма
        val mask = ByteArray(w * h); mask[2 * w + 3] = 1                       // новая маска: сдвиг (2, 1)
        val out = SelectionFloat.shiftSoft(soft, w, h, mask, w, h, 2, 1)!!
        assertEquals(255, out[2 * w + 3].toInt() and 0xFF)
        assertEquals(100, out[2 * w + 4].toInt() and 0xFF)
        assertEquals(0, out[1 * w + 1].toInt())
        // согласовано с двоичной маской
        assertArrayEquals(mask, SelectionEdge.binary(out))
    }

    @Test fun clippedSoftPixelsDropAndMaskWins() {
        val soft = byteArrayOf(-1, -1, 0, 0)
        val mask = byteArrayOf(0, 1, 1, 0)   // первый пиксель обрезан, третий выделен без покрытия
        val out = SelectionFloat.shiftSoft(soft, 4, 1, mask, 4, 1, 0, 0)!!
        assertEquals(0, out[0].toInt())
        assertEquals(255, out[1].toInt() and 0xFF)
        assertEquals(255, out[2].toInt() and 0xFF)
        assertNull(SelectionFloat.shiftSoft(soft, 4, 1, ByteArray(2), 4, 1, 0, 0))
    }

    @Test fun offsetBetweenMasksOfDifferentSizes() {
        val before = ByteArray(16); before[1 * 4 + 1] = 1; before[1 * 4 + 2] = 1
        val after = ByteArray(6 * 3); after[2 * 6 + 3] = 1; after[2 * 6 + 4] = 1
        assertEquals(2 to 1, SelectionFloat.offset(before, 4, 4, after, 6, 3))
        assertNull(SelectionFloat.offset(before, 4, 4, ByteArray(18), 6, 3))
    }

    @Test fun colorsAreVisible() {
        assertTrue((SelectionFloat.FILL ushr 24) > 0x44)
        assertEquals(0xFF, SelectionFloat.FRAME ushr 24)
        assertEquals(-1, SelectionFloat.holeColor(0L))
        assertEquals(0xFF112233.toInt(), SelectionFloat.holeColor(0xFF112233L))
        assertEquals(0xFF112233.toInt(), SelectionFloat.holeColor(0x00112233L.or(0x01000000L)))
    }

    /** Оптимизированный prepareTrimmed даёт тот же результат, что и попиксельный расчёт (сверка с эталоном). */
    @Test fun trimmedMoveMatchesReference() {
        val rnd = java.util.Random(11)
        repeat(400) {
            val w = 1 + rnd.nextInt(16); val h = 1 + rnd.nextInt(16)
            val rgba = ByteArray(8 + w * h * 4); val mask = ByteArray(w * h)
            for (i in 0 until w * h) {
                if (rnd.nextInt(3) == 0) for (c in 0..3) rgba[8 + i * 4 + c] = rnd.nextInt(256).toByte()
                if (rnd.nextInt(3) == 0) mask[i] = 1
            }
            val dx = rnd.nextInt(21) - 10; val dy = rnd.nextInt(21) - 10
            val m = MediaItem(1, MediaKind.IMAGE, "a", "assets/a.png", w, h, 0f, 0f, w.toFloat(), h.toFloat())
            val got = ExpandedLayerSnapshot.prepareTrimmed(m, rgba, 8, w, h, mask, dx, dy, Long.MAX_VALUE)
            val ref = reference(rgba, w, h, mask, dx, dy)
            if (ref == null) { assertNull(got); return@repeat }
            assertNotNull(got)
            assertEquals(ref.first, got!!.after.width); assertEquals(ref.second, got.after.height)
            assertArrayEquals(ref.third, got.after.rgba)
        }
    }

    private fun reference(rgba: ByteArray, w: Int, h: Int, mask: ByteArray, dx: Int, dy: Int): Triple<Int, Int, ByteArray>? {
        if (dx == 0 && dy == 0) return null
        var l = Int.MAX_VALUE; var t = Int.MAX_VALUE; var r = Int.MIN_VALUE; var b = Int.MIN_VALUE; var any = false
        for (y in 0 until h) for (x in 0 until w) {
            val k = y * w + x; val sel = mask[k].toInt() != 0
            val keep = !sel && (0..3).any { rgba[8 + k * 4 + it].toInt() != 0 }
            if (sel) any = true
            if (sel || keep) { val nx = x + if (sel) dx else 0; val ny = y + if (sel) dy else 0; l = minOf(l, nx); t = minOf(t, ny); r = maxOf(r, nx); b = maxOf(b, ny) }
        }
        if (!any) return null
        val ow = r - l + 1; val oh = b - t + 1
        val out = ByteArray(ow * oh * 4)
        for (y in 0 until h) for (x in 0 until w) {
            val k = y * w + x
            if (mask[k].toInt() == 0 && (0..3).any { rgba[8 + k * 4 + it].toInt() != 0 }) System.arraycopy(rgba, 8 + k * 4, out, ((y - t) * ow + (x - l)) * 4, 4)
        }
        for (y in 0 until h) for (x in 0 until w) {
            val k = y * w + x; if (mask[k].toInt() == 0) continue
            val d = ((y + dy - t) * ow + (x + dx - l)) * 4; val p = 8 + k * 4
            val inv = 255 - (rgba[p + 3].toInt() and 255)
            for (c in 0..3) out[d + c] = minOf(255, (rgba[p + c].toInt() and 255) + (out[d + c].toInt() and 255) * inv / 255).toByte()
        }
        return Triple(ow, oh, out)
    }
}
