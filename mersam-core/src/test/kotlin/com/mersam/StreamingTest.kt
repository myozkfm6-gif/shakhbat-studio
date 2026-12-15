package com.mersam

import com.shakhbat.agent.AgentProtocol
import com.shakhbat.ai.Llm
import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress

/** الرد المتدفق من سيرفر شخبط: الكلمات توصل قطعة قطعة، والتطبيق يعرض الكلام قبل ما يكمل الرد. */
class StreamingTest {
    private fun sse(chunks: List<String>, sources: String = ""): Pair<HttpServer, String> {
        val srv = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        srv.createContext("/v1/chat/completions") { ex ->
            val body = ex.requestBody.bufferedReader().readText()
            assertTrue("stream requested", "\"stream\":true" in body.replace(" ", ""))
            ex.responseHeaders.add("Content-Type", "text/event-stream")
            if (sources.isNotEmpty()) ex.responseHeaders.add("X-Shakhbat-Sources", String(sources.toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1))
            ex.sendResponseHeaders(200, 0)
            ex.responseBody.use { out ->
                for (c in chunks) {
                    val js = com.mersam.util.Json.write(mapOf("choices" to listOf(mapOf("delta" to mapOf("content" to c)))))
                    out.write("data: $js\n\n".toByteArray()); out.flush(); Thread.sleep(300)
                }
                out.write("data: [DONE]\n\n".toByteArray())
            }
        }
        srv.start()
        return srv to "http://127.0.0.1:${srv.address.port}/v1"
    }

    @Test fun wordsArriveBeforeTheEnd() {
        val parts = listOf("{\"say\":\"هلو، ", "هسه أرسم ", "قطة\",\"actions\":[{\"t\":\"line\"", "},{\"t\":\"fill\"}],\"next\":\"wait\"}")
        val (srv, base) = sse(parts, "Drawing for Dummies p109")
        try {
            val seen = ArrayList<String>()
            val t0 = System.currentTimeMillis(); var firstAt = -1L
            val r = Llm.chat("openai", base, "shakhbat", "k", "sys", listOf("user" to "ارسم قطة"), 300) { p ->
                if (firstAt < 0) firstAt = System.currentTimeMillis() - t0
                seen += p
            }
            assertEquals(parts.joinToString(""), r.text)
            assertTrue("first words before the whole reply (${firstAt}ms)", firstAt in 0..900)
            assertTrue("several updates", seen.size >= 3)
            assertEquals("📚 من الكتب: Drawing for Dummies ص109", r.sources)
            // المعاينة: الكلام الناقص يبين، وعدد الضربات يزيد
            val early = AgentProtocol.preview(seen.first { "هسه" in it })
            assertTrue(early.first, early.first.startsWith("هلو، هسه"))
            assertEquals(2, AgentProtocol.preview(r.text).second)
            assertEquals(2, AgentProtocol.parse(r.text).acts.size + AgentProtocol.parse(r.text).rejected.size)
        } finally { srv.stop(0) }
    }

    @Test fun previewHandlesEscapes() {
        val (say, acts) = AgentProtocol.preview("{\"say\":\"كال \\\"هلو\\\"\\nوكمل")
        assertEquals("كال \"هلو\"\nوكمل", say)
        assertEquals(0, acts)
    }
}
