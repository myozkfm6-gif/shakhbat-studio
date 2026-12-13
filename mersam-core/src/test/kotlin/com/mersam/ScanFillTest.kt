package com.mersam

import com.shakhbat.dcp.scanlines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanFillTest {
    @Test fun tiny_piece_is_covered_inside_its_outline() {
        // قطعة صغيرة 6×13 مثل الأذن الي رفضها المحرك
        val poly = floatArrayOf(100f, 200f, 106f, 202f, 106f, 211f, 100f, 213f)
        val lines = scanlines(poly)
        assertTrue(lines.size >= 3)
        for ((y, xs, size) in lines) {
            assertTrue(y in 200f..213f)
            assertEquals(0, xs.size % 2)
            xs.forEach { assertTrue(it in 99.9f..106.1f) }
            assertTrue(size in 1.5f..6f)
        }
    }

    @Test fun degenerate_shapes_give_nothing() {
        assertTrue(scanlines(floatArrayOf(1f, 1f, 2f, 2f)).isEmpty())
        assertTrue(scanlines(floatArrayOf(0f, 5f, 10f, 5f, 20f, 5f)).isEmpty())
    }
}
