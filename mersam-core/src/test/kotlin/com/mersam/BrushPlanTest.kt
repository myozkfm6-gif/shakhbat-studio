package com.mersam

import com.mersam.art.*
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** خطة الفرشاة: الرسمة تتحول لسكتش ثم تلوين بالحبل ثم حبر بضغط متغير، وكلها داخل اللوحة. */
class BrushPlanTest {
    private fun shot(place: String, roles: List<Role>) = Shot("t", "t", place, TimeOfDay.DAY, roles, seconds = 1f)

    private fun plan(place: String, roles: List<Role>): BrushPlan.Plan {
        val s = shot(place, roles)
        val fin = FrameRenderer(1280, 720, Level.FINAL).render(s, 0.3f).picture
        val rough = FrameRenderer(1280, 720, Level.ROUGH).render(s, 0.3f).picture
        return BrushPlan.of(fin, rough)
    }

    /** يحاكي ما تفعله الفرشاة على اللوحة حتى أراجع النتيجة بعيني. */
    private fun replay(p: BrushPlan.Plan, name: String, upto: Int = 3) {
        val dir = System.getProperty("mersam.previews") ?: return
        val img = BufferedImage(p.width, p.height, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = Color(0xFFFFFFFF.toInt(), true); g.fillRect(0, 0, p.width, p.height)
        fun stroke(s: BrushPlan.Stroke) {
            g.color = Color(s.color, true)
            for (i in 1 until s.points) {
                val w = s.size * s.pts[i * 3 + 2]
                g.stroke = BasicStroke(w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                g.drawLine(s.pts[(i - 1) * 3].toInt(), s.pts[(i - 1) * 3 + 1].toInt(), s.pts[i * 3].toInt(), s.pts[i * 3 + 1].toInt())
            }
        }
        if (upto >= 1) p.sketch.forEach { stroke(it) }
        if (upto >= 2) {
            if (upto >= 3) { g.color = Color.WHITE; g.fillRect(0, 0, p.width, p.height) } // السكتش يُخفى بالنهاية
            for (o in p.ops) when (o) {
                is BrushPlan.Fill -> {
                    val path = Path2D.Float(); path.moveTo(o.poly[0], o.poly[1])
                    for (i in 1 until o.poly.size / 2) path.lineTo(o.poly[i * 2], o.poly[i * 2 + 1])
                    path.closePath(); g.color = Color(o.color, true); g.fill(path)
                }
                is BrushPlan.Stroke -> if (upto >= 3) stroke(o)
            }
        }
        g.dispose()
        File(dir).mkdirs(); ImageIO.write(img, "png", File(dir, "$name.png"))
    }

    @Test fun bunduq_becomes_real_brush_strokes() {
        val p = plan("plain", listOf(Role("bunduq", 0.5f, yaw = -20f, motion = "idle", expr = Expr.HAPPY)))
        assertTrue("سكتش", p.sketch.size > 10)
        assertTrue("تلوين", p.fills.size > 10)
        assertTrue("حبر", p.ink.size > 20)
        // كل النقاط داخل اللوحة تقريباً، والضغط بين 0 و1، والخط الخارجي بحجم 8
        for (s in p.ink + p.sketch) for (i in 0 until s.points) {
            val x = s.pts[i * 3]; val y = s.pts[i * 3 + 1]; val pr = s.pts[i * 3 + 2]
            assertTrue(x > -200 && x < 1480 && y > -200 && y < 920)
            assertTrue(pr in 0f..1f)
        }
        assertTrue(p.ink.count { it.size == BrushPlan.INK_SIZE } > p.ink.size / 3)
        // الضربة تبدأ خفيفة وتمتلئ بالوسط
        val s = p.ink.maxByOrNull { it.points }!!
        assertTrue(s.pts[2] < s.pts[(s.points / 2) * 3 + 2])
        replay(p, "brush_bunduq_1_sketch", 1)
        replay(p, "brush_bunduq_2_colour", 2)
        replay(p, "brush_bunduq_3_final", 3)
    }

    @Test fun scene_with_background_and_two_characters() {
        val p = plan("park", listOf(Role("bunduq", 0.32f, yaw = -25f, motion = "idle"), Role("luz", 0.7f, yaw = 25f, motion = "idle")))
        assertTrue(p.fills.size > 30 && p.ink.size > 40)
        replay(p, "brush_park_final", 3)
    }
}
