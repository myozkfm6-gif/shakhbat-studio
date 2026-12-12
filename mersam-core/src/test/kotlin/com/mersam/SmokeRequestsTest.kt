package com.mersam

import com.mersam.makari.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** نفس طلبات فحص المحاكي، بالترتيب، مع مشروع مفتوح بعد أول إنتاج: كل طلب يجب أن يذهب لوضعه الصحيح. */
class SmokeRequestsTest {
    @Test fun emulator_requests_go_to_their_modes() {
        val cases = listOf(
            "ارسم أدومي ومكاري بالحديقة" to Mode.SCENE,
            "ارسم سكتش لأدومي يركض" to Mode.SKETCH,
            "حرك أدومي وهو يمشي" to Mode.ANIMATE,
            "جهز شخصية مكاري للتحريك" to Mode.CHARACTER,
            "أريد فيديو كرتوني عن أدومي ومكاري يروحون للمدرسة ويتأخر أدومي مدته 20 ثانية باللهجة العراقية. مكاري ابدأ الإنتاج" to Mode.VIDEO,
        )
        var cur: Production? = null; var n = 0
        for ((m, mode) in cases) {
            val (r, _) = Makari.respond(m, { "t${n++}" }, Output(), null, cur)
            assertNotNull("لم يبدأ إنتاج: $m", r.production)
            assertEquals(m, mode, r.production!!.intent.mode)
            cur = r.production
        }
        val (r, _) = Makari.respond("غير لون قميص أدومي للأزرق بكل المشاهد", { "t${n++}" }, Output(), null, cur)
        assertEquals(Mode.EDIT, r.action)
    }

    @Test fun colors_with_arabic_prefixes() {
        for (w in listOf("للأزرق", "الأزرق", "بالأزرق", "ازرق", "والأزرق", "بأزرق"))
            assertEquals(w, "ازرق", Understand.colorIn("خلي القميص $w")?.key)
        assertEquals(null, Understand.colorIn("ازرقاق"))
        val i = Understand.parse("غير لون قميص أدومي للأحمر", hasProject = true)
        assertEquals(Mode.EDIT, i.mode)
        assertTrue(i.edit is Edit.Recolor)
    }

    @Test fun travelling_characters_face_where_they_go() {
        val r = com.mersam.art.FrameRenderer(320, 180)
        val right = com.mersam.art.Role("adomi", 0.1f, 0.9f, yaw = -72f, motion = "walk")
        val left = com.mersam.art.Role("adomi", 0.9f, 0.1f, yaw = -72f, motion = "walk")
        assertTrue("يمشي لليمين ووجهه لليمين", r.poseFor(right, 0.5f).yaw > 20f)
        assertTrue("يمشي لليسار ووجهه لليسار", r.poseFor(left, 0.5f).yaw < -20f)
    }
}
