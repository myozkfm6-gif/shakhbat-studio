package com.mersam.android.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.mersam.android.diag.ErrorCenter
import com.mersam.android.prod.ChatMsg
import com.mersam.makari.Intent
import com.mersam.makari.Knowledge
import com.mersam.makari.Prompts
import com.mersam.util.JObj
import com.mersam.util.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** أنواع المزودين. الافتراضيات قابلة للتعديل؛ لا يُفترض أن كل مزود يدعم كل القدرات. */
enum class Kind(val ar: String, val baseUrl: String, val model: String, val protocol: String, val needsKey: Boolean = true) {
    OPENAI("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini", "openai"),
    ANTHROPIC("Anthropic", "https://api.anthropic.com/v1", "claude-haiku-4-5", "anthropic"),
    GEMINI("Google Gemini", "https://generativelanguage.googleapis.com/v1beta", "gemini-2.0-flash", "gemini"),
    OPENROUTER("OpenRouter", "https://openrouter.ai/api/v1", "openai/gpt-4o-mini", "openai"),
    GROQ("Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile", "openai"),
    DEEPSEEK("DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat", "openai"),
    COMPAT("متوافق مع OpenAI", "", "", "openai"),
    LOCAL("نموذج محلي (Ollama/LM Studio)", "http://127.0.0.1:11434/v1", "llama3.2", "openai", needsKey = false),
}

/** الأدوار: أي مزود يُستخدم لماذا. */
enum class Role(val ar: String) { DEFAULT("الافتراضي"), FALLBACK("الاحتياطي"), TEXT("النصوص والمحادثة"), PLANNING("التخطيط وكتابة القصص"), VISION("فهم الصور"), TOOLS("تنفيذ الأوامر") }

data class Provider(val id: String, val kind: Kind, val name: String, val baseUrl: String, val model: String, val caps: Set<String>, val keyEnc: String?, val status: String = "لم يُختبر", val modelType: String = "chat") {
    val hasKey get() = keyEnc != null
}

/**
 * إدارة المزودين: المفاتيح مشفرة بمفتاح AES في Android Keystore (لا تخرج من العتاد)، ولا تعرض كاملة في الواجهة،
 * ولا تُكتب في السجلات. الاتصال المباشر اختياري: بلا مزود يعمل شخبط كاملاً بمعرفته المحلية.
 */
class ProviderStore private constructor(private val context: Context) {
    private val file = File(context.filesDir, "mersam/providers.json")
    var providers: List<Provider> = emptyList(); private set
    var roles: Map<Role, String> = emptyMap(); private set
    var enabled: Boolean = false; private set

    init { load() }

    private fun load() = runCatching {
        val o = JObj(Json.parse(file.readText()) as Map<String, Any?>)
        enabled = o.bool("enabled")
        providers = o.objs("providers").mapNotNull { p ->
            Provider(p.str("id"), runCatching { Kind.valueOf(p.str("kind")) }.getOrNull() ?: return@mapNotNull null, p.str("name"), p.str("baseUrl"), p.str("model"), p.strs("caps").toSet(), p.strOrNull("key"), p.str("status", "لم يُختبر"), p.str("type", "chat"))
        }
        roles = o.obj("roles")?.m?.mapNotNull { (k, v) -> runCatching { Role.valueOf(k) to (v as String) }.getOrNull() }?.toMap() ?: emptyMap()
    }

    @Synchronized private fun save() {
        file.parentFile?.mkdirs()
        file.writeText(Json.write(mapOf("enabled" to enabled, "providers" to providers.map { mapOf("id" to it.id, "kind" to it.kind.name, "name" to it.name, "baseUrl" to it.baseUrl, "model" to it.model, "caps" to it.caps.toList(), "key" to it.keyEnc, "status" to it.status, "type" to it.modelType) },
            "roles" to roles.mapKeys { it.key.name })))
    }

    fun setEnabled(v: Boolean) { enabled = v; save() }

    fun upsert(p: Provider, plainKey: String?) {
        val enc = when { plainKey == null -> p.keyEnc; plainKey.isBlank() -> null; else -> encrypt(plainKey.trim()) }
        val np = p.copy(keyEnc = enc)
        providers = providers.filter { it.id != p.id } + np
        if (roles[Role.DEFAULT] == null) roles = roles + (Role.DEFAULT to p.id)
        save()
    }

    /** حذف آمن: المفتاح المشفر يُمسح من الملف، وإذا لم يبقَ مزود يُحذف مفتاح Keystore نفسه. */
    fun delete(id: String) {
        providers = providers.filter { it.id != id }
        roles = roles.filterValues { it != id }
        save()
        if (providers.isEmpty()) runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS) }
    }

    fun setRole(r: Role, id: String?) { roles = if (id == null) roles - r else roles + (r to id); save() }

    fun masked(p: Provider): String = if (!p.hasKey) "بلا مفتاح" else runCatching { val k = decrypt(p.keyEnc!!); if (k.length <= 8) "••••" else k.take(4) + "••••" + k.takeLast(3) }.getOrDefault("•••• (تعذر فك التشفير)")

    fun byRole(r: Role): Provider? = (roles[r] ?: roles[Role.DEFAULT])?.let { id -> providers.firstOrNull { it.id == id } }
    private fun fallback(): Provider? = roles[Role.FALLBACK]?.let { id -> providers.firstOrNull { it.id == id } }

    fun canChat() = enabled && byRole(Role.TEXT) != null
    fun canPlan() = enabled && byRole(Role.PLANNING) != null

    // ------------------------------------------------------------------ التشفير

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        return g.generateKey()
    }

    private fun encrypt(s: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key())
        return Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(c.doFinal(s.toByteArray()), Base64.NO_WRAP)
    }

    private fun decrypt(s: String): String {
        val (iv, data) = s.split(':').let { it[0] to it[1] }
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        return String(c.doFinal(Base64.decode(data, Base64.NO_WRAP)))
    }

    // ------------------------------------------------------------------ الاتصال

    class ApiError(msg: String) : Exception(msg)

    /** اختبار الاتصال: رسالة قصيرة جداً، ويحفظ الحالة. */
    fun test(p: Provider): String {
        val t0 = System.currentTimeMillis()
        val r = runCatching { complete(p, "أجب بكلمة واحدة: تمام", listOf("user" to "اختبار"), 8) }
        val status = r.fold({ "يعمل ✓ (${System.currentTimeMillis() - t0} م.ث)" }, { "فشل: ${ErrorCenter.mask(it.message ?: "")}".take(160) })
        providers = providers.map { if (it.id == p.id) it.copy(status = status) else it }; save()
        return status
    }

    fun chat(text: String, history: List<ChatMsg>): String {
        val sys = Prompts.chatSystem(Knowledge.context(text))
        val msgs = history.dropLast(1).takeLast(10).map { (if (it.fromUser) "user" else "assistant") to it.text } + ("user" to text)
        return withFallback(Role.TEXT) { complete(it, sys, msgs, 700) }
    }

    /** محادثة بشخصية محددة (شخبط). آخر رسالة بالتاريخ هي نفس [text] فتنشال حتى ما تتكرر. */
    fun chatAs(system: String, text: String, history: List<ChatMsg>): String {
        val msgs = history.dropLast(1).takeLast(10).map { (if (it.fromUser) "user" else "assistant") to it.text } + ("user" to text)
        return withFallback(Role.TEXT) { complete(it, system, msgs, 700) }
    }

    fun storyJson(i: Intent): String? = withFallback(Role.PLANNING) { complete(it, Prompts.storySystem(), listOf("user" to Prompts.storyUser(i)), 3500) }

    private fun <T> withFallback(r: Role, f: (Provider) -> T): T {
        val main = byRole(r) ?: throw ApiError("لا يوجد مزود لدور «${r.ar}»")
        return try { f(main) } catch (e: Exception) {
            val fb = fallback()?.takeIf { it.id != main.id } ?: throw e
            ErrorCenter.report("المزودون", "فشل «${main.name}»، جربت الاحتياطي «${fb.name}»", e, ErrorCenter.Severity.WARNING)
            f(fb)
        }
    }

    private fun complete(p: Provider, system: String, msgs: List<Pair<String, String>>, maxTokens: Int): String {
        val key = p.keyEnc?.let { decrypt(it) }
        if (p.kind.needsKey && key.isNullOrBlank()) throw ApiError("ما مدخل مفتاح لـ«${p.name}»")
        val base = p.baseUrl.trimEnd('/')
        require(base.startsWith("https://") || base.startsWith("http://127.0.0.1") || base.startsWith("http://localhost")) { "عنوان الخدمة غير صالح (يجب أن يبدأ بـ https://)" }
        return when (p.kind.protocol) {
            "anthropic" -> {
                val body = mapOf("model" to p.model, "max_tokens" to maxTokens, "system" to system, "messages" to msgs.map { mapOf("role" to it.first, "content" to it.second) })
                val o = post("$base/messages", body, mapOf("x-api-key" to key!!, "anthropic-version" to "2023-06-01"))
                o.objs("content").filter { it.str("type") == "text" }.joinToString("") { it.str("text") }
            }
            "gemini" -> {
                val body = mapOf("systemInstruction" to mapOf("parts" to listOf(mapOf("text" to system))), "contents" to msgs.map { mapOf("role" to if (it.first == "assistant") "model" else "user", "parts" to listOf(mapOf("text" to it.second))) }, "generationConfig" to mapOf("maxOutputTokens" to maxTokens))
                val o = post("$base/models/${p.model}:generateContent", body, mapOf("x-goog-api-key" to key!!))
                o.objs("candidates").firstOrNull()?.obj("content")?.objs("parts")?.joinToString("") { it.str("text") } ?: throw ApiError("رد فارغ من Gemini")
            }
            else -> {
                val body = mapOf("model" to p.model, "max_tokens" to maxTokens, "messages" to listOf(mapOf("role" to "system", "content" to system)) + msgs.map { mapOf("role" to it.first, "content" to it.second) })
                val o = post("$base/chat/completions", body, if (key.isNullOrBlank()) emptyMap() else mapOf("Authorization" to "Bearer $key"))
                o.objs("choices").firstOrNull()?.obj("message")?.str("content") ?: throw ApiError("رد فارغ من المزود")
            }
        }
    }

    private fun post(url: String, body: Any, headers: Map<String, String>): JObj {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.connectTimeout = 15_000; c.readTimeout = 90_000; c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.outputStream.use { it.write(Json.write(body).toByteArray()) }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: ""
            if (code !in 200..299) {
                val msg = runCatching { JObj(Json.parse(text) as Map<String, Any?>).let { it.obj("error")?.str("message") ?: it.str("message") } }.getOrNull()?.takeIf { it.isNotBlank() } ?: text.take(200)
                throw ApiError(when (code) { 401, 403 -> "المفتاح مرفوض ($code)"; 404 -> "النموذج أو العنوان غير موجود (404)"; 429 -> "تجاوزت حد الطلبات أو الرصيد (429)"; else -> "خطأ من المزود ($code)" } + ": " + ErrorCenter.mask(msg))
            }
            @Suppress("UNCHECKED_CAST") return JObj(Json.parse(text) as Map<String, Any?>)
        } catch (e: java.io.IOException) { throw ApiError("تعذر الاتصال بالشبكة: ${e.javaClass.simpleName}") }
        finally { c.disconnect() }
    }

    companion object {
        private const val ALIAS = "mersam_provider_keys"
        @Volatile private var inst: ProviderStore? = null
        fun get(context: Context): ProviderStore = inst ?: synchronized(this) { inst ?: ProviderStore(context.applicationContext).also { inst = it } }
    }
}
