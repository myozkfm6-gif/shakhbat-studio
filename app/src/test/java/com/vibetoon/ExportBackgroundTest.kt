package com.vibetoon

import com.vibetoon.domain.export.ExportBackground
import com.vibetoon.domain.export.ExportBackground.Format
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.3.9: прозрачный фон в экспорте - MP4/JPEG получают непрозрачную заливку, PNG/GIF/MOV сохраняют альфу. */
class ExportBackgroundTest {
    @Test fun formatsWithoutAlpha() {
        assertFalse(Format.MP4.supportsAlpha)
        assertFalse(Format.JPEG.supportsAlpha)
        assertTrue(Format.MOV.supportsAlpha && Format.GIF.supportsAlpha && Format.PNG.supportsAlpha && Format.PNG_SEQUENCE.supportsAlpha)
    }

    @Test fun opaqueNeverReturnsTransparentColor() {
        assertEquals(ExportBackground.WHITE, ExportBackground.opaque(0))
        assertEquals(ExportBackground.BLACK, ExportBackground.opaque(0, ExportBackground.BLACK))
        assertEquals(ExportBackground.WHITE, ExportBackground.opaque(0, 0x00123456))
        // свой цвет проекта остаётся, альфа принудительно 255
        assertEquals(0xFF336699.toInt(), ExportBackground.opaque(0x80336699.toInt()))
        assertEquals(0xFF112233.toInt(), ExportBackground.opaque(0xFF112233.toInt(), ExportBackground.BLACK))
        for (bg in listOf(0, 0x01000000, 0x7F00FF00, -1)) assertEquals(0xFF, ExportBackground.opaque(bg) ushr 24)
    }

    @Test fun captureKeepsTransparencyOnlyWhenRequested() {
        assertEquals(0, ExportBackground.forCapture(0, transparent = true))
        assertEquals(ExportBackground.CHROMA_GREEN, ExportBackground.forCapture(0, transparent = false, fallback = ExportBackground.CHROMA_GREEN))
        assertEquals(0xFFAABBCC.toInt(), ExportBackground.forCapture(0xFFAABBCC.toInt(), transparent = false))
    }

    @Test fun mp4OfTransparentProjectIsNotGrey() {
        // регресс: прозрачный фон в MP4 становился серым 0.85 (цвет «пустоты» редактора)
        val c = ExportBackground.forCapture(0, transparent = ExportBackground.effectiveAlpha(Format.MP4, true))
        assertEquals(ExportBackground.WHITE, c)
        val grey = (0.85f * 255).toInt()
        assertFalse((c and 0xFF) == grey && (c shr 8 and 0xFF) == grey)
    }

    @Test fun defaultsAndNotes() {
        assertTrue(ExportBackground.defaultAlpha(Format.PNG, 0L))
        assertFalse(ExportBackground.defaultAlpha(Format.PNG, 0xFFFFFFFFL))
        assertFalse(ExportBackground.defaultAlpha(Format.JPEG, 0L))
        assertFalse(ExportBackground.effectiveAlpha(Format.JPEG, true))
        assertTrue(ExportBackground.effectiveAlpha(Format.GIF, true))
        assertTrue(ExportBackground.needsFillNote(Format.MP4, 0L))
        assertFalse(ExportBackground.needsFillNote(Format.MP4, 0xFF000000L))
        assertFalse(ExportBackground.needsFillNote(Format.MOV, 0L))
    }

    @Test fun fillPreferenceRoundTrip() {
        for (f in ExportBackground.Fill.values()) assertEquals(f, ExportBackground.Fill.of(f.name))
        assertEquals(ExportBackground.Fill.WHITE_FILL, ExportBackground.Fill.of(null))
        assertEquals(ExportBackground.Fill.WHITE_FILL, ExportBackground.Fill.of("garbage"))
        for (f in ExportBackground.Fill.values()) assertEquals(0xFF, f.argb ushr 24)
    }
}
