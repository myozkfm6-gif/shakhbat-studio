package com.shakhbat.ai

import com.mersam.util.JObj
import com.mersam.util.Json
import java.net.HttpURLConnection
import java.net.URL

/**
 * عميل نماذج اللغة (بدون Android حتى يُختبر على JVM): بروتوكولات OpenAI وAnthropic وGemini، جلب قائمة النماذج
 * مع قدراتها (إذا المزود يرجعها)، قياس زمن الرد، التوكنات (إذا رجعت)، والحد المتبقي من ترويسات المزود فقط.
 * ما نخترع أرقام حدود: الي ما يرجعه المزود ينكتب «غير متاح من المزود».
 */
object Llm {
    const val TEST_PROMPT = "Reply exactly: SHAKHBAT_CONNECTION_OK"
    const val TEST_TOKEN = "SHAKHBAT_CONNECTION_OK"

    /**
     * مزود جاهز. [keyless] يشتغل بدون مفتاح (بحدود يفرضها المزود). [trust]: high/medium/low/experimental.
     * [defaultOn] = هل ينضاف للسلسلة المجانية تلقائياً. الأرقام بـ[limitNote] من توثيق المزود وقت الكتابة، مو حقيقة ثابتة.
     */
    data class Preset(
        val id: String, val ar: String, val base: String, val protocol: String, val model: String, val needsKey: Boolean,
        val keyless: Boolean = false, val trust: String = "high", val defaultOn: Boolean = false, val limitNote: String = "", val privacy: String = "", val keyUrl: String = "",
    )

    val PRESETS = listOf(
        Preset("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta", "gemini", "gemini-2.5-flash", true,
            limitNote = "حصة مجانية يومية حسب النموذج (تتغير)", privacy = "بالخطة المجانية Google ممكن تستخدم المحتوى لتحسين خدماتها", keyUrl = "aistudio.google.com"),
        Preset("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "openai", "aion-labs/aion-rp-llama-3.1-8b", true,
            limitNote = "النماذج :free بحد يومي؛ الباقي برصيد", privacy = "يمرر الطلب لمزود النموذج؛ بعض النماذج المجانية تسجل الطلبات", keyUrl = "openrouter.ai/keys"),
        Preset("groq", "Groq", "https://api.groq.com/openai/v1", "openai", "llama-3.3-70b-versatile", true, limitNote = "حدود يومية ودقيقية حسب النموذج", keyUrl = "console.groq.com"),
        Preset("ovh", "OVHcloud AI Endpoints", "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1", "openai", "Meta-Llama-3_3-70B-Instruct", false, keyless = true, defaultOn = true,
            limitNote = "بدون مفتاح: طلبين بالدقيقة لكل IP ولكل نموذج (حسب توثيق OVH)", privacy = "خوادم أوروبية"),
        Preset("kilo", "Kilo Gateway", "https://ai-gateway.kilo.ai/api/v1", "openai", "", false, keyless = true, trust = "medium", defaultOn = true,
            limitNote = "نماذج مجانية بدون تسجيل بحد بالساعة (غير موثق رسمياً)", privacy = "ممكن تُسجل الطلبات"),
        Preset("cloudflare", "Cloudflare Workers AI", "https://api.cloudflare.com/client/v4/accounts/ACCOUNT_ID/ai/v1", "openai", "@cf/meta/llama-3.1-8b-instruct", true,
            limitNote = "حد يومي مجاني (Neurons)", keyUrl = "dash.cloudflare.com (ويحتاج رقم الحساب بالعنوان)"),
        Preset("github", "GitHub Models", "https://models.github.ai/inference", "openai", "openai/gpt-4.1-mini", true, limitNote = "حدود يومية حسب حساب GitHub", keyUrl = "github.com/settings/tokens"),
        Preset("cohere", "Cohere", "https://api.cohere.ai/compatibility/v1", "openai", "command-a-03-2025", true, limitNote = "مفتاح تجريبي بحد شهري", keyUrl = "dashboard.cohere.com"),
        Preset("nvidia", "NVIDIA NIM", "https://integrate.api.nvidia.com/v1", "openai", "meta/llama-3.3-70b-instruct", true, limitNote = "رصيد تجريبي", keyUrl = "build.nvidia.com"),
        Preset("pollinations", "Pollinations", "https://text.pollinations.ai/openai", "openai-direct", "openai", false, keyless = true, trust = "medium",
            limitNote = "بدون مفتاح بحدود غير معلنة", privacy = "خدمة مجتمعية؛ لا ترسل بيانات خاصة"),
        Preset("horde", "AI Horde", "https://aihorde.net/api/v2", "horde", "", false, keyless = true, trust = "experimental",
            limitNote = "طابور تطوعي بطيء؛ للتجارب فقط", privacy = "متطوعون يشغلون النماذج ويشوفون النص"),
        Preset("openai", "OpenAI", "https://api.openai.com/v1", "openai", "gpt-4o-mini", true, keyUrl = "platform.openai.com"),
        Preset("anthropic", "Anthropic", "https://api.anthropic.com/v1", "anthropic", "claude-haiku-4-5", true, keyUrl = "console.anthropic.com"),
        Preset("keylessai", "KeylessAI (مجهول)", "https://keylessai.thryx.workers.dev/v1", "openai", "", false, keyless = true, trust = "low",
            limitNote = "مجهول المصدر", privacy = "معطل افتراضياً: لا ترسل له بيانات خاصة"),
        Preset("compat", "متوافق مع OpenAI (مخصص)", "", "openai", "", true),
    )

    fun preset(id: String) = PRESETS.firstOrNull { it.id == id }

    data class Reply(val text: String, val latencyMs: Long, val inTokens: Int?, val outTokens: Int?, val remaining: String?)
    data class Model(val id: String, val name: String, val caps: Set<String>, val free: Boolean)

    class LlmError(msg: String, val status: Int = 0) : Exception(msg)

    /** نقل HTTP قابل للاستبدال بالاختبارات. يرجع (الرمز، الترويسات بأحرف صغيرة، النص). */
    fun interface Http { fun send(method: String, url: String, headers: Map<String, String>, body: String?, timeoutMs: Int): Triple<Int, Map<String, String>, String> }

    val urlHttp = Http { method, url, headers, body, timeout ->
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method; c.connectTimeout = 15_000; c.readTimeout = timeout
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body.toByteArray()) } }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: ""
            val h = c.headerFields.filterKeys { it != null }.mapKeys { it.key.lowercase() }.mapValues { it.value.joinToString(",") }
            Triple(code, h, text)
        } catch (e: java.io.IOException) { throw LlmError("تعذر الاتصال بالشبكة: ${e.javaClass.simpleName}") } finally { c.disconnect() }
    }

    private fun checkBase(base: String) {
        if (!(base.startsWith("https://") || base.startsWith("http://127.0.0.1") || base.startsWith("http://localhost")))
            throw LlmError("عنوان الخدمة غير صالح (لازم يبدأ بـ https://)")
        if (base.contains("ACCOUNT_ID")) throw LlmError("حط رقم حساب Cloudflare بالعنوان بدل ACCOUNT_ID")
    }

    @Suppress("UNCHECKED_CAST")
    private fun json(code: Int, text: String): JObj {
        if (code !in 200..299) {
            val msg = runCatching { JObj(Json.parse(text) as Map<String, Any?>).let { it.obj("error")?.str("message") ?: it.str("message") } }.getOrNull()?.takeIf { it.isNotBlank() } ?: text.take(160)
            throw LlmError(when (code) { 401, 403 -> "المفتاح مرفوض أو مطلوب ($code)"; 404 -> "النموذج أو العنوان غير موجود (404)"; 429 -> "تجاوزت حد الطلبات (429)"; else -> "خطأ من المزود ($code)" } + ": " + mask(msg), code)
        }
        return runCatching { JObj(Json.parse(text) as Map<String, Any?>) }.getOrElse { throw LlmError("رد غير مفهوم من المزود") }
    }

    /** يخفي أي شي يشبه مفتاح (حتى لو المزود رجعه برسالة الخطأ). */
    fun mask(s: String): String = s.replace(Regex("(sk|pk|gsk|xai|AIza|ghp|github_pat|nvapi)[-_A-Za-z0-9]{8,}"), "••••")

    /** الحد المتبقي من ترويسات المزود (إذا موجودة)؛ وإلا null = «غير متاح من المزود». */
    fun remaining(h: Map<String, String>): String? {
        val req = h["x-ratelimit-remaining-requests"] ?: h["x-ratelimit-remaining"] ?: h["ratelimit-remaining"]
        val tok = h["x-ratelimit-remaining-tokens"]
        val day = h["x-ratelimit-remaining-requests-day"]
        return listOfNotNull(req?.let { "طلبات: $it" }, day?.let { "باليوم: $it" }, tok?.let { "توكنات: $it" }).joinToString(" • ").ifBlank { null }
    }

    fun chat(protocol: String, base0: String, model: String, key: String?, system: String, msgs: List<Pair<String, String>>, maxTokens: Int, http: Http = urlHttp): Reply {
        val base = base0.trim().trimEnd('/'); checkBase(base)
        val t0 = System.currentTimeMillis()
        fun auth() = if (key.isNullOrBlank()) emptyMap() else mapOf("Authorization" to "Bearer $key")
        val jsonH = mapOf("Content-Type" to "application/json; charset=utf-8")
        return when (protocol) {
            "anthropic" -> {
                if (key.isNullOrBlank()) throw LlmError("هذا المزود يحتاج مفتاح")
                val body = mapOf("model" to model, "max_tokens" to maxTokens, "system" to system, "messages" to msgs.map { mapOf("role" to it.first, "content" to it.second) })
                val (c, h, t) = http.send("POST", "$base/messages", jsonH + mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01"), Json.write(body), 90_000)
                val o = json(c, t)
                Reply(o.objs("content").filter { it.str("type") == "text" }.joinToString("") { it.str("text") }, System.currentTimeMillis() - t0,
                    o.obj("usage")?.numOrNull("input_tokens")?.toInt(), o.obj("usage")?.numOrNull("output_tokens")?.toInt(), remaining(h))
            }
            "gemini" -> {
                if (key.isNullOrBlank()) throw LlmError("هذا المزود يحتاج مفتاح")
                val body = mapOf("systemInstruction" to mapOf("parts" to listOf(mapOf("text" to system))),
                    "contents" to msgs.map { mapOf("role" to if (it.first == "assistant") "model" else "user", "parts" to listOf(mapOf("text" to it.second))) },
                    "generationConfig" to mapOf("maxOutputTokens" to maxTokens))
                val (c, h, t) = http.send("POST", "$base/models/$model:generateContent", jsonH + mapOf("x-goog-api-key" to key), Json.write(body), 90_000)
                val o = json(c, t)
                val text = o.objs("candidates").firstOrNull()?.obj("content")?.objs("parts")?.joinToString("") { it.str("text") } ?: throw LlmError("رد فارغ من Gemini")
                Reply(text, System.currentTimeMillis() - t0, o.obj("usageMetadata")?.numOrNull("promptTokenCount")?.toInt(), o.obj("usageMetadata")?.numOrNull("candidatesTokenCount")?.toInt(), remaining(h))
            }
            "openai", "openai-direct" -> {
                val url = if (protocol == "openai-direct") base else "$base/chat/completions"
                val body = mapOf("model" to model, "max_tokens" to maxTokens, "messages" to listOf(mapOf("role" to "system", "content" to system)) + msgs.map { mapOf("role" to it.first, "content" to it.second) })
                val (c, h, t) = http.send("POST", url, jsonH + auth(), Json.write(body), 90_000)
                val o = json(c, t)
                val text = o.objs("choices").firstOrNull()?.obj("message")?.str("content") ?: throw LlmError("رد فارغ من المزود")
                Reply(text, System.currentTimeMillis() - t0, o.obj("usage")?.numOrNull("prompt_tokens")?.toInt(), o.obj("usage")?.numOrNull("completion_tokens")?.toInt(), remaining(h))
            }
            "horde" -> throw LlmError("AI Horde واجهته غير متزامنة (طابور)، وما مدعوم للمحادثة هنا؛ تجريبي فقط")
            else -> throw LlmError("بروتوكول غير معروف: $protocol")
        }
    }

    /** قائمة النماذج مع القدرات الي يرجعها المزود (OpenRouter وKilo يرجعون الأنماط والمعاملات؛ Gemini يرجع الطرق). */
    fun models(protocol: String, base0: String, key: String?, http: Http = urlHttp): List<Model> {
        val base = base0.trim().trimEnd('/'); checkBase(base)
        return when (protocol) {
            "gemini" -> {
                if (key.isNullOrBlank()) throw LlmError("يحتاج مفتاح")
                val (c, _, t) = http.send("GET", "$base/models?pageSize=200", mapOf("x-goog-api-key" to key), null, 30_000)
                json(c, t).objs("models").map { m ->
                    val methods = m.strs("supportedGenerationMethods")
                    Model(m.str("name").removePrefix("models/"), m.str("displayName"), buildSet { add("text"); if ("generateContent" in methods) { add("vision"); add("tools"); add("structured") } }, false)
                }.filter { it.caps.isNotEmpty() }
            }
            "anthropic" -> {
                if (key.isNullOrBlank()) throw LlmError("يحتاج مفتاح")
                val (c, _, t) = http.send("GET", "$base/models", mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01"), null, 30_000)
                json(c, t).objs("data").map { Model(it.str("id"), it.str("display_name"), setOf("text", "vision", "tools"), false) }
            }
            "openai" -> {
                val (c, _, t) = http.send("GET", "$base/models", if (key.isNullOrBlank()) emptyMap() else mapOf("Authorization" to "Bearer $key"), null, 30_000)
                json(c, t).objs("data").map { m ->
                    val inputs = m.obj("architecture")?.strs("input_modalities").orEmpty()
                    val params = m.strs("supported_parameters")
                    val pricing = m.obj("pricing")
                    val free = m.str("id").endsWith(":free") || m.str("id").contains("/free") || (pricing != null && pricing.str("prompt", "1") == "0" && pricing.str("completion", "1") == "0")
                    Model(m.str("id"), m.str("name", m.str("id")), buildSet {
                        add("text")
                        if ("image" in inputs) add("vision"); if ("audio" in inputs) add("audio"); if ("video" in inputs) add("video")
                        if ("tools" in params) add("tools"); if ("structured_outputs" in params || "response_format" in params) add("structured")
                    }, free)
                }
            }
            else -> throw LlmError("هذا المزود ما يوفر قائمة نماذج")
        }
    }

    /** اختبار اتصال محايد: نص ثابت بدون أي بيانات للمستخدم. */
    fun test(protocol: String, base: String, model: String, key: String?, http: Http = urlHttp): Reply =
        chat(protocol, base, model, key, "You are a connection test. Follow the instruction exactly.", listOf("user" to TEST_PROMPT), 20, http)
}
