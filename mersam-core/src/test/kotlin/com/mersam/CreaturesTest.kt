package com.mersam

import com.mersam.art.*
import com.shakhbat.dcp.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** الحيوانات والأشياء: الموضوع وحده بلا خلفية، كل المستويات، وتحويل صالح لأوامر رسم حي. */
class CreaturesTest {
    private fun save(img: BufferedImage, name: String) { val dir = System.getProperty("mersam.previews") ?: return; File(dir).mkdirs(); ImageIO.write(img, "png", File(dir, "$name.png")) }
    private fun onPaper(p: Picture): BufferedImage {
        val img = AwtInk.render(p); val out = BufferedImage(img.width, img.height, BufferedImage.TYPE_INT_ARGB)
        val g = out.createGraphics(); g.color = Color.WHITE; g.fillRect(0, 0, img.width, img.height); g.drawImage(img, 0, 0, null); g.dispose(); return out
    }

    @Test fun words_find_subject() {
        assertEquals(Creatures.Id.DOG, Creatures.find("ارسم كلب"))
        assertEquals(Creatures.Id.DOG, Creatures.find("ارسملي كلباً صغير"))
        assertEquals(Creatures.Id.CAT, Creatures.find("ارسم بزونه"))
        assertEquals(Creatures.Id.CAR, Creatures.find("سيارة حمرة"))
        assertEquals(null, Creatures.find("ارسم شخصية تركض"))
    }

    @Test fun every_subject_all_levels_and_valid_dcp() {
        val sheet = BufferedImage(5 * 320, 4 * 320, BufferedImage.TYPE_INT_ARGB)
        val g = sheet.createGraphics(); g.color = Color.WHITE; g.fillRect(0, 0, sheet.width, sheet.height)
        Creatures.Id.entries.forEachIndexed { i, id ->
            for (lv in Level.entries) {
                val p = Creatures.picture(id, 640, 640, lv)
                assertTrue("${id.ar} ${lv.ar} فارغ", p.inks.isNotEmpty())
                assertEquals("لا خلفية", null, p.background)
            }
            val fin = Creatures.picture(id, 640, 640, Level.FINAL); val rough = Creatures.picture(id, 640, 640, Level.ROUGH)
            val d = FromPlan.build(BrushPlan.of(fin, rough), "t", "d", false)
            assertEquals("${id.ar}: مستند سليم", emptyList<Problem>(), Validator.check(d))
            assertTrue("${id.ar}: لا منطقة خلفية", d.groups.none { it.region == "background" })
            g.drawImage(onPaper(fin), (i % 5) * 320, (i / 5) * 640, 320, 320, null)
            g.drawImage(onPaper(rough), (i % 5) * 320, (i / 5) * 640 + 320, 320, 320, null)
            save(onPaper(fin), "creature_${id.name.lowercase()}")
        }
        g.dispose(); save(sheet, "creatures_sheet")
        val sit = Creatures.picture(Creatures.Id.DOG, 640, 640, Level.FINAL, Expr.SAD, Creatures.Pose.SIT)
        save(onPaper(sit), "creature_dog_sit_sad")
        val black = Creatures.picture(Creatures.Id.DOG, 640, 640, Level.FINAL, colors = mapOf("fur" to 0xFF2B2B2B.toInt(), "fur2" to Creatures.darker(0xFF2B2B2B.toInt())))
        save(onPaper(black), "creature_dog_black")
    }
}
