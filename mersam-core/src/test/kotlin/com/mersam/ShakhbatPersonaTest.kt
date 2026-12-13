package com.mersam

import com.mersam.makari.Makari
import com.mersam.makari.Mode
import com.mersam.makari.Understand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** شخبط: المساعد اسمه أدومي. مناداته لا تجعله يرسم نفسه، وطلب رسمه يرسمه. */
class ShakhbatPersonaTest {
    @Test fun calling_adomi_is_not_drawing_him() {
        val a = Understand.parse("أدومي، ارسم قطة بالحديقة")
        assertFalse("adomi" in a.characters)
        val b = Understand.parse("ادومي ارسم سكتش لولد يركض")
        assertFalse("adomi" in b.characters)
        assertEquals(Mode.SKETCH, b.mode)
    }
    @Test fun drawing_adomi_still_draws_him() {
        assertTrue("adomi" in Understand.parse("ارسم أدومي بالحديقة").characters)
        assertTrue("adomi" in Understand.parse("أدومي يرقص بالغرفة").characters)
    }
    @Test fun persona_is_shakhbat() {
        assertEquals("شخبط", Makari.NAME); assertTrue("أدومي" in Makari.CALL_NAMES)
    }
}

class ShakhbatKnowledgeTest {
    @Test fun adomi_knows_his_brush() {
        val hits = com.mersam.makari.Knowledge.search("شلون ترسم بالفرشاة داخل المحرك")
        assertEquals("vibetoon_tools_reference/live_brush.md", hits[0].first.path)
        assertTrue(com.mersam.makari.Knowledge.search("منو أدومي").any { it.first.path == "personality/adomi.md" })
    }
}
