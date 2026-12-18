package com.mersam

import com.mersam.util.JObj
import com.mersam.util.Json
import com.shakhbat.agent.Act
import com.shakhbat.agent.AgentError
import com.shakhbat.agent.AgentProtocol
import com.shakhbat.agent.BrushLibrary
import com.shakhbat.agent.Sketchbook
import com.shakhbat.dcp.Op
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrushLibraryTest {
    @Suppress("UNCHECKED_CAST")
    private fun act(s: String) = AgentProtocol.act(JObj(Json.parse(s) as Map<String, Any?>))

    @Test fun all48VelroBrushesLoadWithArabicNames() {
        assertEquals(48, BrushLibrary.presets.size)
        assertEquals(8, BrushLibrary.presets.map { it.set }.distinct().size)
        assertTrue(BrushLibrary.presets.all { it.nameAr.isNotBlank() && it.nameAr != it.name })
        assertTrue(BrushLibrary.presets.filter { it.set == "sketch" }.all { it.tool == "pencil" && it.size <= 5f && it.maxSize <= 5f })
        assertNotNull(BrushLibrary.get("HB Pencil")); assertNotNull(BrushLibrary.get("قلم HB"))
        assertTrue(BrushLibrary.forPrompt().contains("hb_pencil"))
    }

    @Test fun presetGivesToolAndSketchIsCappedAt5px() {
        val b = act("""{"t":"brush","preset":"hb_pencil","color":"#444444"}""") as Act.Brush
        assertEquals("pencil", b.tool); assertTrue(b.size <= 5f); assertEquals("hb_pencil", b.preset)
        val big = act("""{"t":"brush","tool":"pencil","size":40}""") as Act.Brush
        assertEquals(5f, big.size)
        val ink = act("""{"t":"brush","preset":"steady_ink","size":12}""") as Act.Brush
        assertEquals("pen", ink.tool); assertEquals(12f, ink.size)
        val err = runCatching { act("""{"t":"brush","preset":"single_pixel"}""") }.exceptionOrNull()
        assertTrue(err?.message.orEmpty().contains("البكسل"))
        assertTrue(runCatching { act("""{"t":"brush","preset":"nope"}""") }.exceptionOrNull() is AgentError)
    }

    @Test fun sketchStrokeOnRealCanvasNeverExceeds5px() {
        // لوحة 3000 بكسل: حجم 5 بإحداثيات 1000 يصير 15 بكسل لولا السقف
        val doc = Sketchbook(3000, 3000).compile(listOf(Act.Part("sketch", "سكتش"), Act.Brush("pencil", 0xFF555555.toInt(), 5f, 0.4f),
            Act.Line(listOf(100f to 100f, 900f to 900f), false, true)), "t1")!!
        val br = doc.ops.filterIsInstance<Op.Brush>().first()
        assertTrue("حجم ${br.size}", br.size <= 5f)
    }
}
