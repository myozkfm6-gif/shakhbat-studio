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
        Preset("brain", "عقل شخبط (سيرفرك)", "https://SERVER/v1", "openai", "shakhbat", true,
            limitNote = "سيرفرك الخاص: بلا حد يومي، السرعة حسب المعالج (نموذج صغير على 2 نواة). الاتصال مشفّر وبشهادة السيرفر نفسه (البصمة بآخر العنوان)",
            privacy = "طلباتك تروح لسيرفرك بس. يضيف مقاطع من كتب الرسم (استرجاع RAG، مو تدريب) ويذكر مصدرها",
            keyUrl = "العنوان (ويا البصمة) والمفتاح يوصلوك برسالة تيليجرام من بوت السيرفر"),
        Preset("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta", "gemini", "gemini-2.5-flash", true,
            limitNote = "حصة مجانية يومية حسب النموذج (تتغير)", privacy = "بالخطة المجانية Google ممكن تستخدم المحتوى لتحسين خدماتها", keyUrl = "aistudio.google.com"),
        Preset("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "openai", "aion-labs/aion-rp-llama-3.1-8b", true,
            limitNote = "النماذج :free بحد يومي؛ الباقي برصيد", privacy = "يمرر الطلب لمزود النموذج؛ بعض النماذج المجانية تسجل الطلبات", keyUrl = "openrouter.ai/keys"),
        Preset("pollinations", "Pollinations (نص)", "https://text.pollinations.ai/openai", "openai-direct", "openai-fast", false, keyless = true, trust = "medium", defaultOn = false,
            limitNote = "معطّل افتراضياً: من 16-12 المزود يرفض كل أسماء النماذج المجانية (مقاس). بدون مفتاح: رد واحد كل 45 ثانية", privacy = "خدمة مجتمعية: نص طلبك يروح لها؛ لا ترسل بيانات خاصة", keyUrl = "enter.pollinations.ai"),
        Preset("kilo", "Kilo Gateway", "https://ai-gateway.kilo.ai/api/v1", "openai", "nvidia/nemotron-3-ultra-550b-a55b:free", false, keyless = true, trust = "medium", defaultOn = true,
            limitNote = "نماذج مجانية بدون تسجيل بحد بالساعة (غير موثق رسمياً)", privacy = "ممكن تُسجل الطلبات"),
        Preset("cloudflare", "Cloudflare Workers AI", "https://api.cloudflare.com/client/v4/accounts/ACCOUNT_ID/ai/v1", "openai", "@cf/meta/llama-3.1-8b-instruct", true,
            limitNote = "حد يومي مجاني (Neurons)", keyUrl = "dash.cloudflare.com (ويحتاج رقم الحساب بالعنوان)"),
        Preset("github", "GitHub Models", "https://models.github.ai/inference", "openai", "openai/gpt-4.1-mini", true, limitNote = "حدود يومية حسب حساب GitHub", keyUrl = "github.com/settings/tokens"),
        Preset("cohere", "Cohere", "https://api.cohere.ai/compatibility/v1", "openai", "command-a-03-2025", true, limitNote = "مفتاح تجريبي بحد شهري", keyUrl = "dashboard.cohere.com"),
        Preset("nvidia", "NVIDIA NIM", "https://integrate.api.nvidia.com/v1", "openai", "meta/llama-3.3-70b-instruct", true, limitNote = "رصيد تجريبي", keyUrl = "build.nvidia.com"),
        Preset("openai", "OpenAI", "https://api.openai.com/v1", "openai", "gpt-4o-mini", true, keyUrl = "platform.openai.com"),
        Preset("anthropic", "Anthropic", "https://api.anthropic.com/v1", "anthropic", "claude-haiku-4-5", true, keyUrl = "console.anthropic.com"),
        Preset("bunduq", "بندق (jarvisai)", "https://jarvisai.to/v1", "responses", "gpt-6.1-sol", true, trust = "experimental",
            limitNote = "واجهة Responses بالتدفق فقط. بطيء (أول كلمة بعد 40 إلى 100 ثانية، مقاس فعلياً)، فينفع للتخطيط الثقيل مو للسوالف",
            privacy = "وسيط طرف ثالث: نص طلبك يمر عليه؛ لا ترسل صورك أو بيانات خاصة", keyUrl = "jarvisai.to/keys"),
        Preset("genspark", "Genspark", "https://www.genspark.ai/api/llm_proxy/v1", "openai", "", true, trust = "experimental",
            limitNote = "يحتاج مفتاح gsk_ من حسابك؛ الحدود حسب اشتراكك", privacy = "طلباتك تروح لـGenspark", keyUrl = "genspark.ai"),
        Preset("compat", "متوافق مع OpenAI (مخصص)", "", "openai", "", true),
    )

    fun preset(id: String) = PRESETS.firstOrNull { it.id == id }

    /** أقل فاصل بين طلبين للمزودات البلا مفتاح (حتى ما ننرفض)، بالملي ثانية. */
    fun minGapMs(presetId: String): Long = when (presetId) { "pollinations" -> 46_000; "ovh" -> 31_000; else -> 0 }

    /** «Retry after 30s» أو ترويسة Retry-After: كم ننتظر قبل نعيد (أو null). */
    fun retryAfterSec(message: String): Int? = Regex("(?i)retry after (\\d+)").find(message)?.groupValues?.get(1)?.toIntOrNull()

    data class Reply(val text: String, val latencyMs: Long, val inTokens: Int?, val outTokens: Int?, val remaining: String?, val sources: String = "")
    data class Model(val id: String, val name: String, val caps: Set<String>, val free: Boolean)

    class LlmError(msg: String, val status: Int = 0) : Exception(msg)

    /** نقل HTTP قابل للاستبدال بالاختبارات. يرجع (الرمز، الترويسات بأحرف صغيرة، النص). */
    fun interface Http { fun send(method: String, url: String, headers: Map<String, String>, body: String?, timeoutMs: Int): Triple<Int, Map<String, String>, String> }

    /** بصمات شهادات السيرفرات الخاصة (host:port → SHA-256 بالهيكس). تنسجل من العنوان «…#sha256=…». */
    val pins = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * يرجع العنوان بدون البصمة ويسجلها. سيرفر شخبط ورا NAT وعلى منفذ غير قياسي، فما ينطيه شهادة عامة؛
     * شهادته خاصة والتطبيق يثق بيها بس إذا بصمتها تطابق بالضبط (أقوى من الثقة العامة لهذا السيرفر).
     */
    fun cleanBase(base0: String): String {
        val s = base0.trim(); val i = s.indexOf("#sha256=")
        if (i < 0) return s.trimEnd('/')
        val b = s.substring(0, i).trim().trimEnd('/')
        val pin = s.substring(i + 8).trim().lowercase().replace(":", "")
        if (!Regex("[0-9a-f]{64}").matches(pin)) throw LlmError("بصمة الشهادة بالعنوان ناقصة أو غلط؛ انسخ العنوان كامل من رسالة تيليجرام")
        val u = runCatching { URL(b) }.getOrElse { throw LlmError("عنوان الخدمة غير صالح") }
        if (u.protocol != "https") throw LlmError("البصمة تنفع بس ويا https://")
        pins[pinKey(u)] = pin
        return b
    }

    private fun pinKey(u: URL) = u.host.lowercase() + ":" + (if (u.port < 0) u.defaultPort else u.port)

    private fun pinned(pin: String): javax.net.ssl.SSLSocketFactory {
        val tm = object : javax.net.ssl.X509TrustManager {
            override fun checkClientTrusted(chain: Array<java.security.cert.X509Certificate>?, authType: String?) = throw java.security.cert.CertificateException("client")
            override fun checkServerTrusted(chain: Array<java.security.cert.X509Certificate>?, authType: String?) {
                val leaf = chain?.firstOrNull() ?: throw java.security.cert.CertificateException("no certificate")
                val got = java.security.MessageDigest.getInstance("SHA-256").digest(leaf.encoded).joinToString("") { "%02x".format(it) }
                if (got != pin) throw java.security.cert.CertificateException("pin mismatch")
            }
            override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
        }
        return javax.net.ssl.SSLContext.getInstance("TLS").apply { init(null, arrayOf(tm), java.security.SecureRandom()) }.socketFactory
    }

    /** يفتح اتصال، ويطبّق بصمة الشهادة إذا العنوان إله بصمة مسجلة. يرجع (الاتصال، البصمة أو null). */
    private fun open(url: String): Pair<HttpURLConnection, String?> {
        val u = URL(url)
        val c = u.openConnection() as HttpURLConnection
        val pin = if (c is javax.net.ssl.HttpsURLConnection) pins[pinKey(u)] else null
        if (pin != null) {
            c as javax.net.ssl.HttpsURLConnection
            c.sslSocketFactory = pinned(pin)
            c.hostnameVerifier = javax.net.ssl.HostnameVerifier { _, _ -> true }   // الهوية مثبتة بالبصمة نفسها
        }
        return c to pin
    }

    private fun netError(e: java.io.IOException, pin: String?): LlmError = when (e) {
        is javax.net.ssl.SSLException -> LlmError(if (pin != null) "شهادة السيرفر ما تطابق البصمة المحفوظة؛ لا تكمل، وتأكد من العنوان برسالة تيليجرام" else "فشل الاتصال الآمن: ${e.javaClass.simpleName}")
        is java.net.SocketTimeoutException -> LlmError("السيرفر ما رد بالوقت المحدد (SocketTimeoutException)")
        else -> LlmError("تعذر الاتصال بالشبكة: ${e.javaClass.simpleName}")
    }

    /**
     * رد متدفق (OpenAI SSE): الكلمات توصل أول بأول وتنعرض للمستخدم بدل ما ينتظر الرد كله.
     * [onDelta] ينادى بالنص المتجمع لحد هسه (على الأكثر كل ربع ثانية).
     */
    /** يطلع قطعة النص من حدث بث واحد. OpenAI: choices[0].delta.content. Responses: response.output_text.delta. */
    internal fun deltaOf(o: JObj): String? = when (val t = o.str("type")) {
        "response.output_text.delta" -> o.str("delta")
        "error", "response.failed" -> throw LlmError("خطأ من المزود: " + mask(o.obj("error")?.str("message") ?: o.obj("response")?.obj("error")?.str("message") ?: o.str("message", t)))
        "" -> o.objs("choices").firstOrNull()?.obj("delta")?.str("content")
        else -> null
    }

    /** يجمع رد Responses المتدفق من نص SSE كامل (للمسار البلا عرض حي، وللاختبارات). */
    @Suppress("UNCHECKED_CAST")
    internal fun collectSse(text: String): String {
        val sb = StringBuilder()
        for (line in text.lineSequence()) {
            if (!line.startsWith("data:")) continue
            val d = line.removePrefix("data:").trim()
            if (d == "[DONE]") break
            val o = runCatching { JObj(Json.parse(d) as Map<String, Any?>) }.getOrNull() ?: continue
            deltaOf(o)?.let { sb.append(it) }
        }
        return sb.toString()
    }

    /**
     * بث أحداث عام (SSE) بنفس بصمة الشهادة: ينادي [onData] بكل سطر data. يرجّع false من onData حتى يوقف.
     * يستخدمه عميل فريق الوكلاء لمتابعة تقدم المهمة أول بأول.
     */
    fun sse(url: String, headers: Map<String, String>, timeoutMs: Int, onData: (String) -> Boolean) {
        val (c, pin) = open(url)
        try {
            c.requestMethod = "GET"; c.connectTimeout = 15_000; c.readTimeout = timeoutMs
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.setRequestProperty("Accept", "text/event-stream")
            val code = c.responseCode
            if (code !in 200..299) throw LlmError(mask("خطأ من الخادم ($code): " + (c.errorStream?.bufferedReader()?.readText() ?: "").take(200)), code)
            c.inputStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (line in lines) {
                    if (!line.startsWith("data:")) continue
                    if (!onData(line.removePrefix("data:").trim())) break
                }
            }
        } catch (e: java.io.IOException) { throw netError(e, pin) } finally { c.disconnect() }
    }

    private fun stream(url: String, headers: Map<String, String>, body: String, timeout: Int, onDelta: (String) -> Unit): Triple<String, Int?, String> {
        val (c, pin) = open(url)
        try {
            c.requestMethod = "POST"; c.connectTimeout = 15_000; c.readTimeout = timeout
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.setRequestProperty("Accept", "text/event-stream")
            c.doOutput = true; c.outputStream.use { it.write(body.toByteArray()) }
            val code = c.responseCode
            if (code !in 200..299) json(code, c.errorStream?.bufferedReader()?.readText() ?: "")
            val src = c.getHeaderField("X-Shakhbat-Sources")?.let { String(it.toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8) }.orEmpty()
            val sb = StringBuilder(); var out: Int? = null; var last = 0L
            c.inputStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (line in lines) {
                    if (!line.startsWith("data:")) continue
                    val d = line.removePrefix("data:").trim()
                    if (d == "[DONE]") break
                    @Suppress("UNCHECKED_CAST")
                    val o = runCatching { JObj(Json.parse(d) as Map<String, Any?>) }.getOrNull() ?: continue
                    deltaOf(o)?.let { sb.append(it) }
                    o.obj("usage")?.numOrNull("completion_tokens")?.let { out = it.toInt() }
                    val now = System.currentTimeMillis()
                    if (now - last > 250) { last = now; runCatching { onDelta(sb.toString()) } }
                }
            }
            if (sb.isEmpty()) throw LlmError("رد فارغ من المزود")
            runCatching { onDelta(sb.toString()) }
            val note = src.split(";").map { it.trim() }.filter { it.isNotBlank() }.take(3)
                .joinToString("، ") { it.replace(Regex(" p(\\d+)$"), " ص$1") }.let { if (it.isBlank()) "" else "📚 من الكتب: $it" }
            return Triple(sb.toString(), out, note)
        } catch (e: java.io.IOException) { throw netError(e, pin) } finally { c.disconnect() }
    }

    val urlHttp = Http { method, url, headers, body, timeout ->
        val (c, pin) = open(url)
        try {
            c.requestMethod = method; c.connectTimeout = 15_000; c.readTimeout = timeout
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body.toByteArray()) } }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: ""
            val h = c.headerFields.filterKeys { it != null }.mapKeys { it.key.lowercase() }.mapValues { it.value.joinToString(",") }
            Triple(code, h, text)
        } catch (e: java.io.IOException) { throw netError(e, pin) } finally { c.disconnect() }
    }

    /** عقل شخبط يرجع المصادر التي استرجعها من الكتب؛ نعرضها تحت الرد حتى يعرف المستخدم من وين جت المعلومة. */
    internal fun sourcesNote(o: JObj): String {
        val src = runCatching { o.objs("shakhbat_sources") }.getOrNull().orEmpty()
        if (src.isEmpty()) return ""
        return "📚 من الكتب: " + src.take(3).joinToString("، ") { s ->
            val pg = s.numOrNull("page")?.toInt()
            s.str("book") + (if (pg != null) " ص$pg" else "")
        }
    }

    private fun checkBase(base: String) {
        if (!(base.startsWith("https://") || base.startsWith("http://127.0.0.1") || base.startsWith("http://localhost")))
            throw LlmError("عنوان الخدمة غير صالح (لازم يبدأ بـ https://)")
        if (base.contains("ACCOUNT_ID")) throw LlmError("حط رقم حساب Cloudflare بالعنوان بدل ACCOUNT_ID")
        if (base.contains("://SERVER/") || base.endsWith("://SERVER")) throw LlmError("الصق عنوان سيرفرك كامل من رسالة تيليجرام (يبدأ بـ https:// وبآخره #sha256=…) بدل SERVER")
    }

    @Suppress("UNCHECKED_CAST")
    private fun json(code: Int, text: String): JObj {
        if (code !in 200..299) {
            val msg = runCatching { JObj(Json.parse(text) as Map<String, Any?>).let { it.obj("error")?.str("message") ?: it.str("message") } }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: text.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim().take(160)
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

    /**
     * محادثة. [image] (PNG) إذا موجودة تنلصك بآخر رسالة مستخدم فقط، وتنرسل بس إذا المستخدم وافق (القرار بالتطبيق).
     */
    fun chat(protocol: String, base0: String, model: String, key: String?, system: String, msgs: List<Pair<String, String>>, maxTokens: Int,
             http: Http = urlHttp, image: ByteArray? = null, readTimeoutMs: Int = 90_000, extra: Map<String, Any?> = emptyMap(),
             onDelta: ((String) -> Unit)? = null): Reply {
        val base = cleanBase(base0); checkBase(base)
        val b64 = image?.let { java.util.Base64.getEncoder().encodeToString(it) }
        val lastUser = msgs.indexOfLast { it.first == "user" }
        val t0 = System.currentTimeMillis()
        fun auth() = if (key.isNullOrBlank()) emptyMap() else mapOf("Authorization" to "Bearer $key")
        val jsonH = mapOf("Content-Type" to "application/json; charset=utf-8")
        return when (protocol) {
            "anthropic" -> {
                if (key.isNullOrBlank()) throw LlmError("هذا المزود يحتاج مفتاح")
                val body = mapOf("model" to model, "max_tokens" to maxTokens, "system" to system, "messages" to msgs.mapIndexed { i, m ->
                    mapOf("role" to m.first, "content" to if (b64 != null && i == lastUser) listOf(
                        mapOf("type" to "image", "source" to mapOf("type" to "base64", "media_type" to "image/png", "data" to b64)),
                        mapOf("type" to "text", "text" to m.second)) else m.second) })
                val (c, h, t) = http.send("POST", "$base/messages", jsonH + mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01"), Json.write(body), readTimeoutMs)
                val o = json(c, t)
                Reply(o.objs("content").filter { it.str("type") == "text" }.joinToString("") { it.str("text") }, System.currentTimeMillis() - t0,
                    o.obj("usage")?.numOrNull("input_tokens")?.toInt(), o.obj("usage")?.numOrNull("output_tokens")?.toInt(), remaining(h))
            }
            "gemini" -> {
                if (key.isNullOrBlank()) throw LlmError("هذا المزود يحتاج مفتاح")
                val body = mapOf("systemInstruction" to mapOf("parts" to listOf(mapOf("text" to system))),
                    "contents" to msgs.mapIndexed { i, m -> mapOf("role" to if (m.first == "assistant") "model" else "user",
                        "parts" to (if (b64 != null && i == lastUser) listOf(mapOf("inline_data" to mapOf("mime_type" to "image/png", "data" to b64))) else emptyList()) + listOf(mapOf("text" to m.second))) },
                    "generationConfig" to mapOf("maxOutputTokens" to maxTokens))
                val (c, h, t) = http.send("POST", "$base/models/$model:generateContent", jsonH + mapOf("x-goog-api-key" to key), Json.write(body), readTimeoutMs)
                val o = json(c, t)
                val text = o.objs("candidates").firstOrNull()?.obj("content")?.objs("parts")?.joinToString("") { it.str("text") } ?: throw LlmError("رد فارغ من Gemini")
                Reply(text, System.currentTimeMillis() - t0, o.obj("usageMetadata")?.numOrNull("promptTokenCount")?.toInt(), o.obj("usageMetadata")?.numOrNull("candidatesTokenCount")?.toInt(), remaining(h))
            }
            "openai", "openai-direct" -> {
                val url = if (protocol == "openai-direct") base else "$base/chat/completions"
                val body = mapOf("model" to model, "max_tokens" to maxTokens, "messages" to listOf(mapOf("role" to "system", "content" to system)) + msgs.mapIndexed { i, m ->
                    mapOf("role" to m.first, "content" to if (b64 != null && i == lastUser) listOf(
                        mapOf("type" to "text", "text" to m.second),
                        mapOf("type" to "image_url", "image_url" to mapOf("url" to "data:image/png;base64,$b64"))) else m.second) }) + extra
                if (onDelta != null && protocol == "openai") {
                    val (txt, out, note) = stream(url, jsonH + auth(), Json.write(body + ("stream" to true)), readTimeoutMs, onDelta)
                    return Reply(txt, System.currentTimeMillis() - t0, null, out, null, note)
                }
                val (c, h, t) = http.send("POST", url, jsonH + auth(), Json.write(body), readTimeoutMs)
                val o = json(c, t)
                val text = o.objs("choices").firstOrNull()?.obj("message")?.str("content")
                // نماذج التفكير ممكن تصرف كل الكلمات بالتفكير وترجع جواب فارغ: هذا فشل، مو نجاح، حتى ننتقل للي بعده
                if (text.isNullOrBlank()) throw LlmError("رد فارغ من المزود (النموذج صرف الرد بالتفكير)")
                Reply(text, System.currentTimeMillis() - t0, o.obj("usage")?.numOrNull("prompt_tokens")?.toInt(), o.obj("usage")?.numOrNull("completion_tokens")?.toInt(), remaining(h), sourcesNote(o))
            }
            "responses" -> {
                if (key.isNullOrBlank()) throw LlmError("هذا المزود يحتاج مفتاح")
                val body = mapOf("model" to model, "instructions" to system, "max_output_tokens" to maxTokens, "stream" to true,
                    "input" to msgs.mapIndexed { i, m ->
                        mapOf("role" to m.first, "content" to if (b64 != null && i == lastUser) listOf(
                            mapOf("type" to "input_text", "text" to m.second),
                            mapOf("type" to "input_image", "image_url" to "data:image/png;base64,$b64")) else m.second) })
                val timeout = maxOf(readTimeoutMs, 180_000)
                if (onDelta != null) {
                    val (txt, out, _) = stream("$base/responses", jsonH + auth(), Json.write(body), timeout, onDelta)
                    return Reply(txt, System.currentTimeMillis() - t0, null, out, null)
                }
                val (c, h, t) = http.send("POST", "$base/responses", jsonH + auth() + mapOf("Accept" to "text/event-stream"), Json.write(body), timeout)
                if (c !in 200..299) json(c, t)
                val txt = collectSse(t)
                if (txt.isBlank()) throw LlmError("رد فارغ من المزود")
                Reply(txt, System.currentTimeMillis() - t0, null, null, remaining(h))
            }
            "visco" -> {
                // واجهة بسيطة: نص واحد ونموذج، بلا أدوار. نجمع التعليمات والمحادثة بنص واحد (POST حتى النص الطويل ما ينقطع)
                val text = buildString {
                    append("### Instructions\n").append(system).append("\n\n")
                    for (m in msgs) append(if (m.first == "assistant") "### Assistant\n" else "### User\n").append(m.second).append("\n\n")
                    append("### Assistant\n")
                }
                val (c, h, t) = http.send("POST", "$base/", jsonH, Json.write(mapOf("text" to text, "model" to model)), 120_000)
                val o = json(c, t)
                val reply = o.str("reply")
                if (reply.isBlank()) throw LlmError("رد فارغ من المزود" + (o.str("error").takeIf { it.isNotBlank() }?.let { ": $it" } ?: ""))
                Reply(reply, System.currentTimeMillis() - t0, null, null, remaining(h))
            }
            "horde" -> throw LlmError("AI Horde واجهته غير متزامنة (طابور)، وما مدعوم للمحادثة هنا؛ تجريبي فقط")
            else -> throw LlmError("بروتوكول غير معروف: $protocol")
        }
    }

    /** قائمة النماذج مع القدرات الي يرجعها المزود (OpenRouter وKilo يرجعون الأنماط والمعاملات؛ Gemini يرجع الطرق). */
    fun models(protocol: String, base0: String, key: String?, http: Http = urlHttp): List<Model> {
        val base = cleanBase(base0); checkBase(base)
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
            "openai", "responses" -> {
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
            "visco" -> VISCO_MODELS.map { Model(it, it, setOf("text"), true) }
            else -> throw LlmError("هذا المزود ما يوفر قائمة نماذج")
        }
    }

    /** نتيجة اختبار قدرة واحدة (صور، أدوات، مخرجات منظمة). */
    data class CapResult(val ok: Boolean, val text: String, val latencyMs: Long)

    /**
     * اختبار قدرة منفصل. الصورة مربع أحمر صناعي يُولّد هنا (مو صورة للمستخدم)، والأداة «ping» وهمية بلا أثر.
     * يدعم بروتوكول OpenAI (و Gemini للصور)؛ غيرها يرجع «غير مدعوم بهذا الاختبار».
     */
    @Suppress("UNCHECKED_CAST")
    fun capTest(kind: String, protocol: String, base0: String, model: String, key: String?, http: Http = urlHttp): CapResult {
        val base = cleanBase(base0); checkBase(base)
        val t0 = System.currentTimeMillis()
        val jsonH = mapOf("Content-Type" to "application/json; charset=utf-8")
        fun auth() = if (key.isNullOrBlank()) emptyMap() else mapOf("Authorization" to "Bearer $key")
        val img = "data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(redSquarePng())
        fun done(ok: Boolean, t: String) = CapResult(ok, t, System.currentTimeMillis() - t0)
        if (protocol == "gemini" && kind == "vision") {
            if (key.isNullOrBlank()) throw LlmError("هذا المزود يحتاج مفتاح")
            val body = mapOf("contents" to listOf(mapOf("role" to "user", "parts" to listOf(
                mapOf("inline_data" to mapOf("mime_type" to "image/png", "data" to img.substringAfter(","))),
                mapOf("text" to VISION_PROMPT)))), "generationConfig" to mapOf("maxOutputTokens" to 10))
            val (c, _, t) = http.send("POST", "$base/models/$model:generateContent", jsonH + mapOf("x-goog-api-key" to key), Json.write(body), 60_000)
            val text = json(c, t).objs("candidates").firstOrNull()?.obj("content")?.objs("parts")?.joinToString("") { it.str("text") }.orEmpty()
            return done(text.contains("red", true), text.take(40))
        }
        if (protocol != "openai") return done(false, "غير مدعوم بهذا الاختبار")
        val body: Map<String, Any?> = when (kind) {
            "vision" -> mapOf("model" to model, "max_tokens" to 10, "messages" to listOf(mapOf("role" to "user", "content" to listOf(
                mapOf("type" to "text", "text" to VISION_PROMPT), mapOf("type" to "image_url", "image_url" to mapOf("url" to img))))))
            "tools" -> mapOf("model" to model, "max_tokens" to 60, "messages" to listOf(mapOf("role" to "user", "content" to "Call the ping tool with ok=true.")),
                "tools" to listOf(mapOf("type" to "function", "function" to mapOf("name" to "ping", "description" to "Connection test tool.",
                    "parameters" to mapOf("type" to "object", "properties" to mapOf("ok" to mapOf("type" to "boolean")), "required" to listOf("ok"))))))
            "structured" -> mapOf("model" to model, "max_tokens" to 30, "response_format" to mapOf("type" to "json_object"),
                "messages" to listOf(mapOf("role" to "user", "content" to "Return only this JSON object: {\"ok\": true}")))
            else -> throw LlmError("اختبار غير معروف: $kind")
        }
        val (c, _, t) = http.send("POST", "$base/chat/completions", jsonH + auth(), Json.write(body), 60_000)
        val msg = json(c, t).objs("choices").firstOrNull()?.obj("message") ?: return done(false, "رد فارغ")
        return when (kind) {
            "vision" -> msg.str("content").let { done(it.contains("red", true), it.take(40)) }
            "tools" -> msg.objs("tool_calls").firstOrNull()?.obj("function")?.str("name").let { done(it == "ping", it ?: "ما استدعى الأداة") }
            else -> msg.str("content").let { txt ->
                val ok = runCatching { (Json.parse(txt.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()) as Map<String, Any?>)["ok"] == true }.getOrDefault(false)
                done(ok, txt.take(40))
            }
        }
    }

    /** نماذج Viscodev كما أعلنها الموقع (ما عنده رابط قائمة). كلها جاوبت بفحص الاتصال. */
    val VISCO_MODELS = listOf("google/gemma-4-26b-a4b-it", "gen-ai", "nvidia/nemotron-3.5-super-vl", "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning",
        "openrouter", "meta/muse-ember-1.1", "nvidia/nemotron-3.5-lightning", "nvidia/nemotron-3-ultra-550b-a55b")

    const val VISION_PROMPT = "What is the main color of this image? Reply with one English word."

    /** PNG صغير 16×16 أحمر بالكامل، يُبنى بالذاكرة. */
    fun redSquarePng(): ByteArray {
        val w = 16; val h = 16
        val raw = java.io.ByteArrayOutputStream()
        repeat(h) { raw.write(0); repeat(w) { raw.write(220); raw.write(30); raw.write(30) } }
        val out = java.io.ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        fun chunk(type: String, data: ByteArray) {
            val len = data.size
            out.write(byteArrayOf((len ushr 24).toByte(), (len ushr 16).toByte(), (len ushr 8).toByte(), len.toByte()))
            val td = type.toByteArray() + data
            out.write(td)
            val crc = java.util.zip.CRC32().apply { update(td) }.value
            out.write(byteArrayOf((crc ushr 24).toByte(), (crc ushr 16).toByte(), (crc ushr 8).toByte(), crc.toByte()))
        }
        chunk("IHDR", byteArrayOf(0, 0, 0, w.toByte(), 0, 0, 0, h.toByte(), 8, 2, 0, 0, 0))
        val def = java.io.ByteArrayOutputStream()
        java.util.zip.DeflaterOutputStream(def).use { it.write(raw.toByteArray()) }
        chunk("IDAT", def.toByteArray())
        chunk("IEND", ByteArray(0))
        return out.toByteArray()
    }

    /** اختبار اتصال محايد: نص ثابت بدون أي بيانات للمستخدم. */
    fun test(protocol: String, base: String, model: String, key: String?, http: Http = urlHttp): Reply =
        chat(protocol, base, model, key, "You are a connection test. Follow the instruction exactly.", listOf("user" to TEST_PROMPT), 20, http)
}
