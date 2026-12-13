package com.mersam

import com.shakhbat.artist.Bible
import com.shakhbat.artist.BibleBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BibleProvenanceTest {
    @Test fun detailed_description_is_more_confident_and_survives_save() {
        val vague = BibleBuilder.fromText("ولد", "c_v", 10)
        val rich = BibleBuilder.fromText("ولد شعره مجعد عيون كبيره قميص احمر شورت نظارة", "c_r", 10)
        assertTrue(rich.confidence > vague.confidence)
        assertEquals("user_text", rich.source)
        val back = Bible.parse(rich.copy(projectId = "p1").toJson())
        assertEquals("p1", back.projectId)
        assertEquals(rich.confidence, back.confidence, 0.001f)
        val ok = back.approve(20)
        assertEquals(1f, ok.confidence, 0f)
        assertEquals("user_approved", ok.source)
        assertTrue(ok.summaryAr().contains("الثقة 100٪"))
    }
}
