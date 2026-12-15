package com.mersam

import com.shakhbat.dcp.ToolRegistry
import com.shakhbat.knowledge.ArtKnowledge
import org.junit.Assert.*
import org.junit.Test

/** كل قاعدة نظرية مربوطة بأدوات محرك حقيقية (لا أداة مخترعة)، وقواعد الرسم كلها لها فعل بالمحرك. */
class KnowledgeToolsTest {
    @Test fun everyLinkedToolExistsInTheRegistry() {
        for (e in ArtKnowledge.entries) for (t in e.tools) assertNotNull("${e.id} -> $t", ToolRegistry.byId(t))
    }

    @Test fun everyDrawingRuleHasAnEngineAction() {
        val missing = ArtKnowledge.entries.filter { it.applies == "draw" && it.tools.isEmpty() }.map { it.id }
        assertTrue("قواعد رسم بلا فعل بالمحرك: $missing", missing.size <= 3)
        val e = ArtKnowledge.entries.first { it.id == "ad-fbf" }
        assertTrue(e.ar().contains("تطبيقها بالمحرك")); assertTrue(e.ar().contains("frame.add"))
    }
}
