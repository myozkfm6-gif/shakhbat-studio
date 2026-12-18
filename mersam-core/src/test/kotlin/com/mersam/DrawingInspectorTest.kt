package com.mersam

import com.shakhbat.agent.Act
import com.shakhbat.agent.ArtistAgent
import com.shakhbat.agent.Brain
import com.shakhbat.agent.DrawingInspector
import com.shakhbat.agent.Sketchbook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingInspectorTest {
    private val pen = Act.Brush("pen", 0xFF111111.toInt(), 6f, 1f)
    private fun smooth(y: Float) = Act.Line((0..10).map { i -> 100f + i * 60f to y + 30f * kotlin.math.sin(i / 3.0).toFloat() }, false, true)
    private fun zigzag(y: Float) = Act.Line((0..14).map { i -> 100f + i * 10f to y + if (i % 2 == 0) 0f else 40f }, false, true)

    @Test fun cleanLineArtScoresHigh() {
        val r = DrawingInspector.inspect(listOf(Act.Part("head", "الرأس"), pen, smooth(300f), smooth(500f), Act.Ellipse(500f, 500f, 100f, 80f, 0f)), "ارسم قطة")
        assertTrue(r.summaryAr(), r.ok); assertEquals(1f, r.score)
    }

    @Test fun catchesShakyLinesUnrequestedColorAndBrokenStrokes() {
        val shaky = DrawingInspector.inspect(listOf(pen, zigzag(300f), smooth(600f)), "ارسم شجرة")
        assertTrue(shaky.issues.any { it.kind == "shaky" })
        val color = DrawingInspector.inspect(listOf(pen, smooth(300f), smooth(400f), Act.Fill(listOf(100f to 100f, 300f to 100f, 200f to 300f), 0xFFE53935.toInt(), 1f)), "ارسم بيت")
        assertTrue(color.issues.any { it.kind == "unrequested_color" }); assertFalse(color.ok)
        val asked = DrawingInspector.inspect(listOf(pen, smooth(300f), smooth(400f), Act.Fill(listOf(100f to 100f, 300f to 100f, 200f to 300f), 0xFFE53935.toInt(), 1f)), "ارسم بيت ملوّن")
        assertTrue(asked.issues.none { it.kind == "unrequested_color" })
        val broken = DrawingInspector.inspect(listOf(pen) + (0 until 10).map { Act.Line(listOf(100f + it * 20 to 100f, 105f + it * 20 to 102f), false, true) }, "ارسم")
        assertTrue(broken.issues.any { it.kind == "broken" })
        val thick = DrawingInspector.inspect(listOf(Act.Brush("pencil", 0xFF555555.toInt(), 9f, 0.4f), smooth(300f), smooth(500f)), "سكتش")
        assertTrue(thick.issues.any { it.kind == "sketch_width" })
    }

    private class Fake(vararg val replies: String) : Brain {
        var i = 0; val seen = ArrayList<String>()
        override fun complete(system: String, msgs: List<Pair<String, String>>, imagePng: ByteArray?): String { seen += msgs.last().second; return replies[minOf(i++, replies.size - 1)] }
    }

    @Test fun agentFixesBadDrawingOnceWhenInspectorComplains() {
        val bad = """{"say":"رسمت البيت","actions":[{"t":"part","name":"house","label":"البيت"},{"t":"brush","tool":"pen","color":"#111111","size":6},
            {"t":"line","pts":[[100,300],[140,340],[180,300],[220,340],[260,300],[300,340],[340,300],[380,340],[420,300]]},
            {"t":"fill","pts":[[100,300],[420,300],[260,500]],"color":"#E53935"}]}"""
        val good = """{"say":"رسمت البيت بخطوط نظيفة","actions":[{"t":"part","name":"house","label":"البيت"},{"t":"brush","tool":"pen","color":"#111111","size":6},
            {"t":"line","pts":[[100,300],[260,200],[420,300]]},{"t":"line","pts":[[120,300],[120,600],[400,600],[400,300]]}]}"""
        val brain = Fake(bad, good)
        val r = ArtistAgent(brain).respond(Sketchbook(), emptyList(), "ارسم بيت")
        assertEquals(2, brain.i)
        assertTrue(brain.seen.last().contains("مفتش جودة الرسم"))
        assertTrue(r.quality!!.ok)
        assertTrue(r.turn.acts.none { it is Act.Fill })
    }
}
