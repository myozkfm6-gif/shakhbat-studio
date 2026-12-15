package com.mersam

import com.mersam.makari.Makari
import com.mersam.makari.Mode
import com.mersam.makari.Understand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** شخبط: المساعد اسمه شخبط. مناداته لا تجعله يرسم شخصية، وطلب رسم بندق يرسمه. */
class ShakhbatPersonaTest {
    @Test fun calling_name_is_not_drawing() {
        val a = Understand.parse("شخبط، ارسم قطة بالحديقة")
        assertFalse("bunduq" in a.characters)
        val b = Understand.parse("شخبط ارسم سكتش لولد يركض")
        assertFalse("bunduq" in b.characters)
        assertEquals(Mode.SKETCH, b.mode)
    }
    @Test fun drawing_bunduq_still_draws_him() {
        assertTrue("bunduq" in Understand.parse("ارسم بندق بالحديقة").characters)
        assertTrue("bunduq" in Understand.parse("بندق يرقص بالغرفة").characters)
    }
    @Test fun persona_is_shakhbat() {
        assertEquals("شخبط", Makari.NAME); assertFalse("أدومي" in Makari.CALL_NAMES); assertFalse("مكاري" in Makari.CALL_NAMES)
    }
}

class ShakhbatKnowledgeTest {
    @Test fun shakhbat_knows_his_brush() {
        val hits = com.mersam.makari.Knowledge.search("شلون ترسم بالفرشاة داخل المحرك")
        assertEquals("vibetoon_tools_reference/live_brush.md", hits[0].first.path)
    }
}
