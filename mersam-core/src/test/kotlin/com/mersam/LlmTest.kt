package com.mersam

import com.shakhbat.ai.Llm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** مزود وهمي محلي: يتأكد من شكل الطلبات وتحليل الردود بدون شبكة. */
class LlmTest {
    private fun fails(f: () -> Unit): Llm.LlmError = try { f(); throw AssertionError("expected LlmError") } catch (e: Llm.LlmError) { e }

    private class Fake(val code: Int, val body: String, val headers: Map<String, String> = emptyMap()) : Llm.Http {
        var url = ""; var sent: Map<String, String> = emptyMap(); var payload: String? = null
        override fun send(method: String, url: String, headers: Map<String, String>, body: String?, timeoutMs: Int): Triple<Int, Map<String, String>, String> {
            this.url = url; sent = headers; payload = body; return Triple(code, this.headers, this.body)
        }
    }

    @Test fun openai_parse_tokens_and_remaining() {
        val f = Fake(200, """{"choices":[{"message":{"content":"SHAKHBAT_CONNECTION_OK"}}],"usage":{"prompt_tokens":12,"completion_tokens":5}}""",
            mapOf("x-ratelimit-remaining-requests" to "49"))
        val r = Llm.test("openai", "https://openrouter.ai/api/v1/", "aion-labs/aion-rp-llama-3.1-8b", "sk-or-v1-abcdefghijklmnop", f)
        assertEquals("https://openrouter.ai/api/v1/chat/completions", f.url)
        assertEquals("Bearer sk-or-v1-abcdefghijklmnop", f.sent["Authorization"])
        assertTrue(r.text.contains(Llm.TEST_TOKEN)); assertEquals(12, r.inTokens); assertEquals(5, r.outTokens)
        assertEquals("طلبات: 49", r.remaining)
        // نص الاختبار محايد: ما بيه غير التعليمة الثابتة
        assertTrue(f.payload!!.contains(Llm.TEST_PROMPT))
    }

    @Test fun keyless_sends_no_auth_and_no_remaining() {
        val f = Fake(200, """{"choices":[{"message":{"content":"hi"}}]}""")
        val r = Llm.chat("openai", "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1", "Meta-Llama-3_3-70B-Instruct", null, "s", listOf("user" to "x"), 10, f)
        assertTrue("Authorization" !in f.sent); assertNull(r.remaining); assertNull(r.inTokens)
    }

    @Test fun gemini_and_anthropic() {
        val g = Fake(200, """{"candidates":[{"content":{"parts":[{"text":"أهلا"}]}}],"usageMetadata":{"promptTokenCount":3,"candidatesTokenCount":2}}""")
        val r = Llm.chat("gemini", "https://generativelanguage.googleapis.com/v1beta", "gemini-2.5-flash", "AIzaXXXXXXXXXXXXXXXX", "s", listOf("user" to "x"), 10, g)
        assertEquals("أهلا", r.text); assertTrue(g.url.endsWith("/models/gemini-2.5-flash:generateContent")); assertTrue("x-goog-api-key" in g.sent)
        val a = Fake(200, """{"content":[{"type":"text","text":"ok"}],"usage":{"input_tokens":1,"output_tokens":1}}""")
        assertEquals("ok", Llm.chat("anthropic", "https://api.anthropic.com/v1", "m", "k", "s", listOf("user" to "x"), 10, a).text)
        fails { Llm.chat("gemini", "https://x.y", "m", null, "s", emptyList(), 10, g) }
    }

    @Test fun errors_are_masked_and_urls_checked() {
        val f = Fake(401, """{"error":{"message":"bad key sk-or-v1-0123456789abcdef"}}""")
        val e = fails { Llm.chat("openai", "https://openrouter.ai/api/v1", "m", "k", "s", emptyList(), 10, f) }
        assertTrue(e.message!!.contains("401")); assertTrue(!e.message!!.contains("0123456789abcdef"))
        fails { Llm.chat("openai", "http://evil.example", "m", null, "s", emptyList(), 10, f) }
        fails { Llm.chat("openai", "https://api.cloudflare.com/client/v4/accounts/ACCOUNT_ID/ai/v1", "m", "k", "s", emptyList(), 10, f) }
    }

    @Test fun models_caps_and_free() {
        val f = Fake(200, """{"data":[
            {"id":"meta/llama:free","name":"Llama","architecture":{"input_modalities":["text","image"]},"supported_parameters":["tools","response_format"],"pricing":{"prompt":"0","completion":"0"}},
            {"id":"paid/model","pricing":{"prompt":"0.001","completion":"0.002"}}]}""")
        val ms = Llm.models("openai", "https://openrouter.ai/api/v1", null, f)
        assertEquals(2, ms.size)
        assertEquals(setOf("text", "vision", "tools", "structured"), ms[0].caps); assertTrue(ms[0].free)
        assertEquals(setOf("text"), ms[1].caps); assertTrue(!ms[1].free)
    }

    @Test fun presets_sane() {
        val ids = Llm.PRESETS.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(Llm.PRESETS.filter { it.defaultOn }.all { it.keyless && it.trust != "low" })
        // المزودات المجهولة أو الي ما تشتغل انشالت من القائمة
        for (gone in listOf("keylessai", "visco", "horde", "ovh")) assertTrue(gone, Llm.preset(gone) == null)
        assertTrue(Llm.preset("groq")!!.keyUrl.contains("console.groq.com"))
        assertEquals("aion-labs/aion-rp-llama-3.1-8b", Llm.preset("openrouter")!!.model)
    }

    @Test fun visco_posts_one_text_with_instructions_and_history_and_reads_reply() {
        var url = ""; var sent = ""; var method = ""
        val http = Llm.Http { m, u, _, b, _ -> method = m; url = u; sent = b ?: ""; Triple(200, emptyMap(), "{\"success\":true,\"model\":\"gen-ai\",\"reply\":\"تمام\"}") }
        val r = Llm.chat("visco", "https://viscodev.x10.mx/F-v4/", "gen-ai", null, "كن فناناً", listOf("user" to "ارسم قطة", "assistant" to "حاضر", "user" to "ابدأ"), 500, http)
        assertEquals("تمام", r.text)
        assertEquals("POST", method)
        assertEquals("https://viscodev.x10.mx/F-v4/", url)
        assertTrue(sent.contains("كن فناناً") && sent.contains("ارسم قطة") && sent.contains("ابدأ") && sent.contains("\"model\":\"gen-ai\""))
    }

    @Test fun visco_empty_reply_is_an_error() {
        val http = Llm.Http { _, _, _, _, _ -> Triple(200, emptyMap(), "{}") }
        val e = runCatching { Llm.chat("visco", "https://viscodev.x10.mx/F-v4", "gen-ai", null, "s", listOf("user" to "hi"), 50, http) }.exceptionOrNull()
        assertTrue(e is Llm.LlmError)
    }
}
