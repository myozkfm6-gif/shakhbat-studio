package com.mersam.android.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.mersam.android.diag.ErrorCenter
import com.mersam.android.prod.ChatMsg
import com.mersam.makari.Intent
import com.mersam.makari.Prompts
import com.mersam.util.JObj
import com.mersam.util.Json
import com.shakhbat.ai.Llm
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** الأدوار: أي مزود يُستخدم لماذا. */
enum class Role(val ar: String) { DEFAULT("الافتراضي"), FALLBACK("الاحتياطي"), TEXT("النصوص والمحادثة"), PLANNING("التخطيط وكتابة القصص"), VISION("فهم الصور"), TOOLS("تنفيذ الأوامر") }

/** إحصاءات محلية لكل مزود: تنحسب بالتطبيق نفسه، مو أرقام من المزود (إلا الحد المتبقي إذا رجعته ترويساته). */
data class Stats(
    val requests: Int = 0, val failures: Int = 0, val lastLatencyMs: Long = 0, val lastTestAt: Long = 0, val lastTestOk: Boolean? = null,
    val inTokens: Long = 0, val outTokens: Long = 0, val remaining: String? = null, val tokensKnown: Boolean = false,
)

data class Provider(
    val id: String, val preset: String, val name: String, val baseUrl: String, val model: String, val caps: Set<String>, val keyEnc: String?,
    val status: String = "لم يُختبر", val enabled: Boolean = true, val stats: Stats = Stats(),
) {
    val hasKey get() = keyEnc != null
    val info get() = Llm.preset(preset) ?: Llm.preset("compat")!!
    val protocol get() = info.protocol
    /** يشتغل بدون مفتاح؟ (المزودين المجانيين المفتوحين) */
    val keyless get() = info.keyless && !info.needsKey
}

/**
 * «النماذج والاتصال»: المفاتيح مشفرة بمفتاح AES داخل Android Keystore (ما يطلع من العتاد)، ما تنعرض كاملة، وما
 * تنكتب بالسجلات ولا بـGit ولا بالـAPK. الاتصال اختياري؛ بدونه شخبط يشتغل كامل بمعرفته المحلية. السلسلة المجانية
 * (مزودين بلا مفتاح) مطفية لحد ما المستخدم يفعلها ويقرأ تنبيه الخصوصية.
 */
class ProviderStore private constructor(private val context: Context) {
    private val file = File(context.filesDir, "mersam/providers.json")
    var providers: List<Provider> = emptyList(); private set
    var roles: Map<Role, String> = emptyMap(); private set
    var enabled: Boolean = false; private set
    /** السلسلة المجانية: إذا المزود الأساسي فشل أو ماكو، يجرب المزودين البلا مفتاح بالترتيب. */
    var keylessChain: Boolean = false; private set

    init { load() }

    @Suppress("UNCHECKED_CAST")
    private fun load() = runCatching {
        if (!file.isFile) return@runCatching
        val o = JObj(Json.parse(file.readText()) as Map<String, Any?>)
        enabled = o.bool("enabled"); keylessChain = o.bool("keyless")
        providers = o.objs("providers").map { p ->
            // ملفات الإصدار السابق كانت تحفظ «kind» بأحرف كبيرة
            val preset = p.strOrNull("preset") ?: p.str("kind").lowercase().let { if (it == "local" || it == "deepseek") "compat" else it }
            val s = p.obj("stats")
            Provider(p.str("id"), preset, p.str("name"), p.str("baseUrl"), p.str("model"), p.strs("caps").toSet(), p.strOrNull("key"), p.str("status", "لم يُختبر"), p.bool("enabled", true),
                if (s == null) Stats() else Stats(s.int("req"), s.int("fail"), s.num("lat").toLong(), s.num("at").toLong(), (s.m["ok"] as? Boolean), s.num("in").toLong(), s.num("out").toLong(), s.strOrNull("rem"), s.bool("tk")))
        }
        // مزودات انشالت لأنها ما تشتغل أو مجهولة المصدر
        providers = providers.filter { it.preset !in REMOVED }
        // أسماء النماذج المجانية الي خربت عند المزودين (مقاسة): Pollinations «openai» صار مرفوض، وبعض نماذج Kilo ترجع رد فارغ
        providers = providers.map { pr -> when {
            pr.preset == "pollinations" && pr.model in setOf("", "openai") -> pr.copy(model = Llm.preset("pollinations")!!.model)
            pr.preset == "kilo" && pr.model !in KILO_OK -> pr.copy(model = Llm.preset("kilo")!!.model)
            else -> pr } }
        // نسخة 3: Pollinations صار يرفض كل الأسماء عند المزود (مقاس 16-12): نطفيه مرة وحدة، والمستخدم يكدر يرجعه
        if (o.int("v") < 3) providers = providers.map { if (it.preset == "pollinations") it.copy(enabled = false, status = "معطّل: المزود يرفض الطلبات حالياً") else it }
        roles = o.obj("roles")?.m?.mapNotNull { (k, v) -> runCatching { Role.valueOf(k) to (v as String) }.getOrNull() }?.toMap() ?: emptyMap()
    }

    @Synchronized private fun save() {
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(Json.write(mapOf("v" to 3, "enabled" to enabled, "keyless" to keylessChain,
            "providers" to providers.map {
                mapOf("id" to it.id, "preset" to it.preset, "name" to it.name, "baseUrl" to it.baseUrl, "model" to it.model, "caps" to it.caps.toList(), "key" to it.keyEnc,
                    "status" to it.status, "enabled" to it.enabled,
                    "stats" to it.stats.let { s -> mapOf("req" to s.requests, "fail" to s.failures, "lat" to s.lastLatencyMs, "at" to s.lastTestAt, "ok" to s.lastTestOk, "in" to s.inTokens, "out" to s.outTokens, "rem" to s.remaining, "tk" to s.tokensKnown) })
            },
            "roles" to roles.mapKeys { it.key.name })))
        tmp.renameTo(file)
    }

    fun setEnabled(v: Boolean) { enabled = v; save() }

    /** تفعيل السلسلة المجانية: يضيف تلقائياً المزودين الموثوقين البلا مفتاح (OVH ثم Kilo) إذا مو موجودين. */
    fun setKeylessChain(v: Boolean) {
        keylessChain = v
        if (v) for (pr in Llm.PRESETS.filter { it.keyless && it.defaultOn }) if (providers.none { it.preset == pr.id })
            providers = providers + Provider("p" + System.nanoTime().toString(36), pr.id, pr.ar, pr.base, pr.model, setOf("text"), null)
        if (v) enabled = true
        save()
    }

    fun upsert(p: Provider, plainKey: String?) {
        val enc = when { plainKey == null -> p.keyEnc; plainKey.isBlank() -> null; else -> encrypt(plainKey.trim()) }
        val np = p.copy(keyEnc = enc)
        providers = providers.filter { it.id != p.id } + np
        // بندق بطيء: ينحط للتخطيط بس، وما يصير الافتراضي للسوالف
        if (p.preset == "bunduq") { if (roles[Role.PLANNING] == null) roles = roles + (Role.PLANNING to p.id) }
        else if (roles[Role.DEFAULT] == null) roles = roles + (Role.DEFAULT to p.id)
        save()
    }

    fun setModel(id: String, model: String, caps: Set<String>) { providers = providers.map { if (it.id == id) it.copy(model = model, caps = caps) else it }; save() }
    fun setProviderEnabled(id: String, v: Boolean) { providers = providers.map { if (it.id == id) it.copy(enabled = v) else it }; save() }

    /** حذف آمن: المفتاح المشفر ينمسح من الملف، وإذا ما بقى مزود بمفتاح ينحذف مفتاح Keystore نفسه. */
    fun delete(id: String) {
        providers = providers.filter { it.id != id }
        roles = roles.filterValues { it != id }
        save()
        if (providers.none { it.hasKey }) runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS) }
    }

    fun setRole(r: Role, id: String?) { roles = if (id == null) roles - r else roles + (r to id); save() }

    fun masked(p: Provider): String = if (!p.hasKey) (if (p.keyless) "بدون مفتاح (مجاني بحدود)" else "ما مدخل مفتاح")
        else runCatching { val k = decrypt(p.keyEnc!!); if (k.length <= 10) "••••" else k.take(5) + "••••" + k.takeLast(3) }.getOrDefault("•••• (تعذر فك التشفير)")

    fun byRole(r: Role): Provider? = (roles[r] ?: roles[Role.DEFAULT])?.let { id -> providers.firstOrNull { it.id == id && it.enabled } }
    private fun fallback(): Provider? = roles[Role.FALLBACK]?.let { id -> providers.firstOrNull { it.id == id && it.enabled } }
    private val lastCallAt = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val benched = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** السلسلة المجانية بترتيب الجودة المقاسة (Pollinations أول، بعدين OVH، بعدين Kilo). */
    private fun chain(): List<Provider> = if (!keylessChain) emptyList() else
        providers.filter { it.enabled && it.keyless && it.info.trust != "low" && it.info.trust != "experimental" }
            .sortedBy { Llm.PRESETS.indexOfFirst { pr -> pr.id == it.preset }.let { i -> if (i < 0) 99 else i } }

    fun canChat() = enabled && (byRole(Role.TEXT) != null || chain().isNotEmpty())
    fun canPlan() = enabled && (byRole(Role.PLANNING) != null || chain().isNotEmpty())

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

    private fun keyOf(p: Provider): String? = p.keyEnc?.let { runCatching { decrypt(it) }.getOrNull() }

    // ------------------------------------------------------------------ الاتصال

    class ApiError(msg: String) : Exception(msg)

    private fun record(p: Provider, ok: Boolean, r: Llm.Reply?, test: Boolean, status: String? = null) {
        synchronized(this) {
            providers = providers.map {
                if (it.id != p.id) it else {
                    val s = it.stats
                    it.copy(status = status ?: it.status, stats = s.copy(
                        requests = s.requests + 1, failures = s.failures + if (ok) 0 else 1, lastLatencyMs = r?.latencyMs ?: s.lastLatencyMs,
                        lastTestAt = if (test) System.currentTimeMillis() else s.lastTestAt, lastTestOk = if (test) ok else s.lastTestOk,
                        inTokens = s.inTokens + (r?.inTokens ?: 0), outTokens = s.outTokens + (r?.outTokens ?: 0),
                        tokensKnown = s.tokensKnown || r?.inTokens != null, remaining = r?.remaining ?: s.remaining))
                }
            }
            save()
        }
    }

    private fun model(p: Provider): String = p.model.ifBlank {
        // Kilo وأمثاله: إذا ما محدد نموذج، ناخذ أول نموذج مجاني من القائمة
        runCatching { Llm.models(p.protocol, p.baseUrl, keyOf(p)).firstOrNull { it.free }?.id }.getOrNull()
            ?.also { m -> providers = providers.map { if (it.id == p.id) it.copy(model = m) else it }; save() }
            ?: throw ApiError("حدد معرّف النموذج لـ«${p.name}»")
    }

    /**
     * يبلّغ عقل شخبط (سيرفرك) إن رسمة أو فيديو خلص أو مهمة فشلت، حتى تقرير تيليجرام اليومي يحسبها.
     * يرسل بيانات وصفية فقط (النوع، الاسم، المدة، الإطارات) ولا يرسل أي صورة. يشتغل بس إذا مزود «عقل شخبط» مفعّل.
     */
    fun reportEvent(type: String, title: String, extra: Map<String, Any?> = emptyMap()) {
        val p = providers.firstOrNull { it.preset == "brain" && it.enabled } ?: return
        val key = keyOf(p) ?: return
        val url = (runCatching { Llm.cleanBase(p.baseUrl) }.getOrNull() ?: return).removeSuffix("/v1") + "/events"
        if (!url.startsWith("https://") || "://SERVER/" in url) return
        Thread {
            runCatching {
                Llm.urlHttp.send("POST", url, mapOf("Content-Type" to "application/json; charset=utf-8", "Authorization" to "Bearer $key"),
                    Json.write(mapOf("type" to type, "title" to title.take(80)) + extra), 15_000)
            }.onFailure { android.util.Log.i("MERSAM", "event not sent: ${it.javaClass.simpleName}") }
        }.start()
    }

    /** عنوان بوابة سيرفرك (بدون /v1) ومفتاحها، إذا مزود «عقل شخبط» مفعّل. */
    fun brainGateway(): Pair<String, String>? {
        val p = providers.firstOrNull { it.preset == "brain" && it.enabled } ?: return null
        val key = keyOf(p) ?: return null
        val url = (runCatching { Llm.cleanBase(p.baseUrl) }.getOrNull() ?: return null).removeSuffix("/v1")
        if (!url.startsWith("https://") || "://SERVER" in url) return null
        return url to key
    }

    /** مصادر الكتب لآخر رد (من عقل شخبط فقط؛ فارغة لباقي المزودين). */
    @Volatile var lastSources: String = ""

    private fun complete(p: Provider, system: String, msgs: List<Pair<String, String>>, maxTokens: Int, image: ByteArray? = null,
                         onDelta: ((String) -> Unit)? = null, extra: Map<String, Any?> = emptyMap()): String {
        val key = keyOf(p)
        if (p.info.needsKey && key.isNullOrBlank()) throw ApiError("ما مدخل مفتاح لـ«${p.name}»")
        var tries = 0
        // Kilo المجاني: إذا نموذج تفكير صرف الرد كله بالتفكير (رد فارغ) أو انرفض، نجرب النموذج المجاني الي بعده بنفس المزود
        val kiloNext = if (p.preset == "kilo") KILO_FALLBACK.filter { it != model(p) }.toMutableList() else mutableListOf()
        var useModel = model(p)
        while (true) {
            // المزودات المجانية: نحترم الفاصل الأدنى بين طلبين بدل ما ننرفض
            val gap = Llm.minGapMs(p.preset) - (System.currentTimeMillis() - (lastCallAt[p.id] ?: 0L))
            if (gap > 0) Thread.sleep(gap)
            lastCallAt[p.id] = System.currentTimeMillis()
            try {
                // سيرفرك الخاص معالجه بطيء (نواتين مشتركتين): ننطيه وقت أطول بدل ما نقطع الرد بنصه
                val r = Llm.chat(p.protocol, p.baseUrl, useModel, key, system, msgs, maxTokens, image = image,
                    readTimeoutMs = when (p.preset) { "brain" -> 600_000; "bunduq" -> 300_000; else -> 90_000 },
                    // سيرفرك وبندق: الرد يتدفق ويبين أول بأول
                    onDelta = if (p.preset == "brain" || p.preset == "bunduq") onDelta else null,
                    extra = if (p.preset == "brain") extra else emptyMap())
                android.util.Log.i("MERSAM", "llm ok provider=${p.preset} ms=${r.latencyMs} chars=${r.text.length} out=${r.outTokens}")
                lastSources = r.sources
                record(p, true, r, false); return r.text
            } catch (e: Llm.LlmError) {
                android.util.Log.i("MERSAM", "llm fail provider=${p.preset} status=${e.status} ${ErrorCenter.mask(e.message ?: "").take(120)}")
                record(p, false, null, false)
                // المزودات المجانية بدون مفتاح حدها طلبين بالدقيقة تقريباً: ننتظر مرة وحدة ونعيد بدل ما نفشل فوراً
                if ((e.status == 429 || e.status == 402) && tries++ < 1) {
                    val wait = Llm.retryAfterSec(e.message ?: "")?.let { (it + 2).coerceAtMost(60) * 1000L } ?: if (e.status == 429) 22_000L else null
                    if (wait != null) { Thread.sleep(wait); continue }
                }
                if (kiloNext.isNotEmpty() && (e.status in setOf(0, 400, 404, 503) || "فارغ" in (e.message ?: ""))) {
                    useModel = kiloNext.removeAt(0)
                    android.util.Log.i("MERSAM", "llm retry provider=kilo model=$useModel")
                    continue
                }
                throw ApiError(e.message ?: "فشل")
            }
        }
    }

    /**
     * وكيل السوالف السريع: تعليمات قصيرة، رد قصير، وبدون مقاطع الكتب، فأول كلمة توصل بثانيتين تقريباً على سيرفرك
     * (مقاس: البوت 1.9 ث لأول كلمة و3.8 ث للرد كامل). الرسم والتعديل يروحون لوكيل الرسام الكامل.
     */
    fun quickChat(system: String, msgs: List<Pair<String, String>>, onDelta: ((String) -> Unit)?): String {
        val fast = mapOf("rag" to false, "temperature" to 0.6, "chat_template_kwargs" to mapOf("enable_thinking" to false))
        return withFallback(Role.TEXT, listOfNotNull(ownBrain())) { complete(it, system, msgs, 260, onDelta = onDelta, extra = fast) }
    }

    /** هل أكو نموذج يكدر يشغّل عقل الفنان (التخطيط وأوامر الرسم). */
    fun canAgent() = enabled && (byRole(Role.TOOLS) != null || byRole(Role.TEXT) != null || chain().isNotEmpty())

    /**
     * دور عقل الفنان. إذا أكو صورة (مرجع رفعه المستخدم، أو لقطة لوحة بموافقته) نجرب نموذج «فهم الصور» أول؛
     * إذا ماكو نموذج يقبل صور، نرسل بدون الصورة ونكول للنموذج بصراحة إنه ما شافها. يرجع (الرد، هل انرسلت الصورة).
     */
    /** مكان مزود سريع للرسم (فارغ حالياً: كروك انشال بطلب المستخدم؛ المزود الجديد «لوز» ينضاف لما يتقرر). */
    fun fastDrawer(): Provider? = providers.firstOrNull { it.enabled && it.preset == "bunduq" && it.hasKey }

    /**
     * ربط تلقائي من رمز البوت (/app): «shakhbat-pair:» + base64 لـ{u: رابط السيرفر ويا البصمة، c: رمز لمرة وحدة}.
     * التطبيق يبدل الرمز بالمفاتيح عبر اتصال مثبّت بالبصمة، ويضيف: سيرفرك (سوالف)، بندق (رسم وتخطيط)، والمجاني (احتياط).
     * يرجع وصف عربي للي انضاف.
     */
    fun pairFrom(text: String): String {
        val blob = Regex("shakhbat-pair:([A-Za-z0-9_-]+)").find(text)?.groupValues?.get(1) ?: throw ApiError("ما لگيت رمز ربط. اكتب /app بالبوت وانسخ الرمز كامل")
        val json = String(android.util.Base64.decode(blob, android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP))
        @Suppress("UNCHECKED_CAST") val o = com.mersam.util.JObj(com.mersam.util.Json.parse(json) as Map<String, Any?>)
        val link = o.str("u"); val code = o.str("c")
        if (!link.startsWith("https://") || code.isBlank()) throw ApiError("رمز الربط ناقص")
        val base = try { Llm.cleanBase(link) } catch (e: Llm.LlmError) { throw ApiError(e.message ?: "رابط غلط") }
        val root = base.removeSuffix("/v1")
        val (c, _, t) = try { Llm.urlHttp.send("POST", "$root/pair", mapOf("Content-Type" to "application/json"), com.mersam.util.Json.write(mapOf("code" to code)), 30_000) }
            catch (e: Llm.LlmError) { throw ApiError(e.message ?: "ما وصلت للسيرفر") }
        @Suppress("UNCHECKED_CAST") val r = runCatching { com.mersam.util.JObj(com.mersam.util.Json.parse(t) as Map<String, Any?>) }.getOrNull()
        if (c != 200 || r == null) throw ApiError(r?.str("error")?.takeIf { it.isNotBlank() } ?: "السيرفر رفض الرمز ($c)")
        val added = mutableListOf<String>()
        val brainKey = r.str("brain_key")
        if (brainKey.isNotBlank()) {
            val old = providers.firstOrNull { it.preset == "brain" }
            upsert((old ?: Provider("brain", "brain", "عقل شخبط (سيرفرك)", link, "shakhbat", setOf("text", "vision"), null)).copy(baseUrl = link, enabled = true), brainKey)
            val id = providers.first { it.preset == "brain" }.id
            roles = roles + (Role.DEFAULT to id) + (Role.TEXT to id); added += "سيرفرك للسوالف"
        }
        val bk = r.str("bunduq_key")
        if (bk.isNotBlank()) {
            val pr = Llm.preset("bunduq")!!
            val old = providers.firstOrNull { it.preset == "bunduq" }
            upsert((old ?: Provider("bunduq", "bunduq", pr.ar, pr.base, pr.model, setOf("text"), null)).copy(enabled = true), bk)
            val id = providers.first { it.preset == "bunduq" }.id
            roles = roles + (Role.PLANNING to id) + (Role.TOOLS to id); added += "بندق للرسم والتخطيط"
        }
        setKeylessChain(true); added += "المجاني كاحتياط"
        enabled = true; save()
        return "انربط: " + added.joinToString("، ")
    }
    /** سيرفر المستخدم (عقل شخبط) إذا مفعّل. */
    fun ownBrain(): Provider? = providers.firstOrNull { it.enabled && it.preset == "brain" && it.hasKey }

    /** عميل فريق الوكلاء على سيرفرك (نفس عنوان ومفتاح وبصمة «عقل شخبط»). null إذا السيرفر مو مربوط. */
    fun teamClient(): com.shakhbat.team.TeamClient? {
        val b = ownBrain() ?: return null
        val k = keyOf(b) ?: return null
        return runCatching { com.shakhbat.team.TeamClient(b.baseUrl, k) }.getOrNull()
    }

    /**
     * دور عقل الفنان. [drawing]: الطلب رسم (أوامر ضربات طويلة) فيروح للمزود السريع إذا موجود؛
     * السوالف والأسئلة تروح لسيرفرك. إذا واحد فشل نجرب الثاني.
     */
    fun agentTurn(system: String, msgs: List<Pair<String, String>>, image: ByteArray?, onDelta: ((String) -> Unit)? = null, drawing: Boolean = false): Pair<String, Boolean> {
        val prefer = if (drawing) listOfNotNull(fastDrawer(), ownBrain()) else listOfNotNull(ownBrain(), fastDrawer())
        if (image != null) {
            val vision = byRole(Role.VISION) ?: providers.firstOrNull { it.enabled && "vision" in it.caps }
            if (vision != null) runCatching { return complete(vision, system, msgs, 4000, image, onDelta) to true }
                .onFailure { ErrorCenter.report("المزودون", "نموذج الصور «${vision.name}» ما قبل الصورة؛ أكمل بدونها", it, ErrorCenter.Severity.WARNING) }
            val note = msgs.dropLast(1) + (msgs.last().first to msgs.last().second + "\n\n(ملاحظة من التطبيق: أكو صورة بس النموذج الحالي ما يدعم الصور، فما انرسلت. لا تدّعي إنك شفتها.)")
            return withFallback(Role.TOOLS, prefer) { complete(it, system, note, 4000, onDelta = onDelta) } to false
        }
        val role = if (byRole(Role.TOOLS) != null) Role.TOOLS else Role.TEXT
        return withFallback(role, prefer) { complete(it, system, msgs, 4000, onDelta = onDelta) } to false
    }

    /** اختبار الاتصال: «Reply exactly: SHAKHBAT_CONNECTION_OK» وبس. ما ينرسل أي شي من بيانات المستخدم. */
    fun test(p: Provider): String {
        val r = runCatching {
            val key = keyOf(p)
            if (p.info.needsKey && key.isNullOrBlank()) throw ApiError("ما مدخل مفتاح")
            Llm.test(p.protocol, p.baseUrl, model(p), key)
        }
        val ok = r.getOrNull()?.text?.contains(Llm.TEST_TOKEN) == true
        val status = r.fold(
            { if (ok) "يعمل ✓ (${it.latencyMs} م.ث)" else "يرد بس ما التزم بالنص (${it.latencyMs} م.ث): «${it.text.take(40)}»" },
            { "فشل: ${ErrorCenter.mask(it.message ?: "")}".take(160) })
        record(p, ok, r.getOrNull(), true, status)
        return status
    }

    /** اختبار قدرة منفصل (صور / أدوات / مخرجات منظمة) ببيانات صناعية فقط. */
    fun capTest(p: Provider, kind: String): String {
        val r = runCatching {
            val key = keyOf(p)
            if (p.info.needsKey && key.isNullOrBlank()) throw ApiError("ما مدخل مفتاح")
            Llm.capTest(kind, p.protocol, p.baseUrl, model(p), key)
        }
        record(p, r.getOrNull()?.ok == true, null, false)
        return r.fold({ (if (it.ok) "يعمل ✓" else "ما نجح") + " (${it.latencyMs} م.ث): «${ErrorCenter.mask(it.text)}»" },
            { "فشل: ${ErrorCenter.mask(it.message ?: "")}".take(140) })
    }

    /** جلب نماذج المزود مع قدراتها (إذا يرجعها). */
    fun models(p: Provider): List<Llm.Model> = Llm.models(p.protocol, p.baseUrl, keyOf(p))

    fun chat(text: String, history: List<ChatMsg>): String = chatAs(com.shakhbat.app.Persona.system(""), text, history)

    /** محادثة بشخصية محددة (شخبط). آخر رسالة بالتاريخ هي نفس [text] فتنشال حتى ما تتكرر. */
    fun chatAs(system: String, text: String, history: List<ChatMsg>): String {
        val msgs = history.dropLast(1).takeLast(10).map { (if (it.fromUser) "user" else "assistant") to it.text } + ("user" to text)
        return withFallback(Role.TEXT) { complete(it, system, msgs, 700) }
    }

    fun storyJson(i: Intent): String? = withFallback(Role.PLANNING) { complete(it, Prompts.storySystem(), listOf("user" to Prompts.storyUser(i)), 3500) }

    /** الأساسي، بعدين الاحتياطي، بعدين السلسلة المجانية (إذا مفعلة). كل فشل ينسجل بمركز الأخطاء بدون المفتاح. */
    private fun <T> withFallback(r: Role, prefer: List<Provider> = emptyList(), f: (Provider) -> T): T {
        val all = (prefer + listOfNotNull(byRole(r), fallback()) + chain()).distinctBy { it.id }
        if (all.isEmpty()) throw ApiError("لا يوجد مزود لدور «${r.ar}»")
        // المزود الي رجع خطأ دائم (اسم نموذج مرفوض، مفتاح غلط) نتخطاه 10 دقايق حتى ما يضيع وقت كل طلب
        val now = System.currentTimeMillis()
        val order = all.filter { (benched[it.id] ?: 0L) < now }.ifEmpty { all }
        var last: Exception? = null
        for ((i, p) in order.withIndex()) {
            try { return f(p) } catch (e: Exception) {
                last = e
                if (e is Llm.LlmError && e.status in PERMANENT) benched[p.id] = System.currentTimeMillis() + 10 * 60_000L
                if (i < order.size - 1) ErrorCenter.report("المزودون", "فشل «${p.name}»، أجرب «${order[i + 1].name}»", e, ErrorCenter.Severity.WARNING)
            }
        }
        throw last!!
    }

    companion object {
        private const val ALIAS = "mersam_provider_keys"
        /** أخطاء ما تنحل بالإعادة: طلب مرفوض، مفتاح، صلاحية، نموذج غير موجود. */
        private val PERMANENT = setOf(400, 401, 403, 404)
        /** نماذج Kilo المجانية الي ترد بنص فعلي (مقاسة)؛ غيرها ينرجع للافتراضي. */
        /** ترتيب البدائل المجانية بـ Kilo لما النموذج الأول يرجع فارغ: غير المفكرة أول. */
        val KILO_FALLBACK = listOf("kilo-auto/free", "upstage/solar-mini-4-5-free", "nvidia/nemotron-3.5-super-vl:free", "openrouter/free")
        val KILO_OK = setOf("nvidia/nemotron-3.5-super-vl:free", "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning:free", "upstage/solar-mini-4-5-free", "kilo-auto/free", "openrouter/free")
        val REMOVED = setOf("horde", "keylessai", "visco", "ovh", "groq")
        @Volatile private var inst: ProviderStore? = null
        fun get(context: Context): ProviderStore = inst ?: synchronized(this) { inst ?: ProviderStore(context.applicationContext).also { inst = it } }
    }
}
