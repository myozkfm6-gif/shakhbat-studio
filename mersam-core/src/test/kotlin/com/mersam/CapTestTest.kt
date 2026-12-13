package com.mersam

import com.shakhbat.ai.Llm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapTestTest {
    private fun fake(reply: String, seen: MutableList<String>) = Llm.Http { _, _, _, body, _ -> seen += body.orEmpty(); Triple(200, emptyMap(), reply) }

    @Test fun vision_sends_synthetic_image_only() {
        val seen = mutableListOf<String>()
        val r = Llm.capTest("vision", "openai", "https://x.test/v1", "m", null, fake("""{"choices":[{"message":{"content":"Red"}}]}""", seen))
        assertTrue(r.ok)
        assertTrue(seen.single().contains("data:image/png;base64,"))
    }

    @Test fun tools_and_structured() {
        val seen = mutableListOf<String>()
        assertTrue(Llm.capTest("tools", "openai", "https://x.test/v1", "m", null,
            fake("""{"choices":[{"message":{"tool_calls":[{"function":{"name":"ping","arguments":"{\"ok\":true}"}}]}}]}""", seen)).ok)
        assertFalse(Llm.capTest("tools", "openai", "https://x.test/v1", "m", null, fake("""{"choices":[{"message":{"content":"hi"}}]}""", seen)).ok)
        assertTrue(Llm.capTest("structured", "openai", "https://x.test/v1", "m", null, fake("""{"choices":[{"message":{"content":"{\"ok\": true}"}}]}""", seen)).ok)
    }

    @Test fun png_is_valid() {
        val png = Llm.redSquarePng()
        assertEquals(0x89.toByte(), png[0])
        val img = javax.imageio.ImageIO.read(png.inputStream())
        assertEquals(16, img.width)
        assertEquals(0xDC1E1E, img.getRGB(5, 5) and 0xFFFFFF)
    }
}
