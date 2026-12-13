package com.shakhbat.net

import com.mersam.util.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * عميل خدمة FreeImgGen لتوليد صورة مرجعية (ليس رسماً حياً ولا تحريكاً).
 *
 * منقول من كود Python المرفق بعد مراجعته: الإرسال إلى `/api/generate`، استخراج taskId، المتابعة عبر
 * `/api/tasks/{id}` حتى done/failed/expired، استخراج الرابط من الحقول المختلفة، التنزيل والحفظ، ومعالجة الأخطاء
 * (daily_limit، one_at_a_time، cooldown، rate_limited، queue_full، content_blocked، network، timeout) مع إعدادات
 * قابلة للتعديل.
 *
 * ما لم يُنقل عمداً:
 *  - تبديل معرّف الزائر عند كل محاولة (كان يتجاوز الحد اليومي للخدمة): هنا معرّف ثابت لكل تثبيت، و daily_limit
 *    يوقف المحاولة ويُبلغ المستخدم.
 *  - انتحال متصفح كروم في User-Agent: يُرسل اسم التطبيق.
 *  - خادم HTTP محلي على الهاتف (يستطيع أي تطبيق آخر استدعاءه): البديل فحص صحة داخل التطبيق.
 */
class FreeImgGen(
    val cfg: Config,
    private val http: Http = UrlHttp(),
    private val sleep: (Long) -> Unit = { Thread.sleep(it) },
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    data class Config(
        val apiBase: String = "https://api.freeimggen.com",
        val site: String = "https://freeimggen.com",
        val visitorId: String,
        val maxWaitS: Float = 120f,
        val tries: Int = 6,
        val pollS: Float = 1.4f,
        val taskTimeoutS: Float = 240f,
        val sendOrigin: Boolean = true,
        val userAgent: String = "ShakhbatStudio/2.0 (Android; personal)",
    )

    class ApiError(val code: String, val status: Int = 0, val retryAfter: Float = 0f, val payload: Map<String, Any?> = emptyMap()) : Exception(code) {
        /** شرح الخطأ للمستخدم بالعربي. */
        fun ar(): String = when (code) {
            "daily_limit" -> "انتهى الحد اليومي لهذه الخدمة. جرّب غداً."
            "cooldown", "ip_cooldown" -> "الخدمة طلبت الانتظار قرابة ${((retryAfter.takeIf { it > 0 } ?: 60f) / 60).toInt() + 1} دقيقة."
            "content_blocked" -> "الخدمة رفضت هذا الوصف."
            "network" -> "تعذر الاتصال بالخدمة: ${payload["detail"] ?: "لا شبكة"}."
            "timeout" -> "انتهت مهلة انتظار الصورة."
            "empty_prompt" -> "اكتب وصفاً للصورة."
            "rate_limited" -> "طلبات كثيرة بوقت قصير."
            "queue_full" -> "طابور الخدمة ممتلئ."
            "one_at_a_time" -> "الخدمة تقبل مهمة واحدة بالوقت."
            "no_task" -> "الخدمة لم ترجع رقم مهمة."
            "no_url" -> "المهمة انتهت بلا رابط صورة."
            "cancelled" -> "أُلغيت المهمة."
            "failed", "expired" -> "الخدمة فشلت بتوليد الصورة."
            else -> "خطأ من الخدمة ($code${if (status > 0) "، $status" else ""})."
        }
    }

    data class Result(val link: String, val file: File, val bytes: Int, val visitor: String, val taskId: String, val prompt: String, val ratio: String, val createdAt: Long)

    /** واجهة النقل (حتى تُختبر بخادم محلي). ترجع الرمز والرأس Retry-After والجسم. */
    interface Http { fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?, timeoutMs: Int): Triple<Int, String?, ByteArray> }

    class UrlHttp : Http {
        override fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?, timeoutMs: Int): Triple<Int, String?, ByteArray> {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.requestMethod = method; c.connectTimeout = 15_000; c.readTimeout = timeoutMs; c.instanceFollowRedirects = true
                headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
                if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body) } }
                val code = c.responseCode
                val data = (if (code in 200..299) c.inputStream else c.errorStream)?.use { it.readBytes() } ?: ByteArray(0)
                return Triple(code, c.getHeaderField("Retry-After"), data)
            } finally { c.disconnect() }
        }
    }

    private fun headers(json: Boolean, image: Boolean = false) = buildMap {
        put("User-Agent", cfg.userAgent)
        put("Accept", if (image) "image/avif,image/webp,image/*,*/*;q=0.8" else "*/*")
        put("Accept-Language", "ar,en;q=0.8")
        if (cfg.sendOrigin) { put("Origin", cfg.site.trimEnd('/')); put("Referer", cfg.site.trimEnd('/') + if (image) "/" else "/ar/") }
        if (!image) put("X-Anon-Id", cfg.visitorId)
        if (json) put("Content-Type", "application/json")
    }

    private fun request(path: String, payload: Map<String, Any?>? = null, timeoutMs: Int = 60_000): Map<String, Any?> {
        val (code, retry, data) = try {
            http.send(if (payload == null) "GET" else "POST", cfg.apiBase.trimEnd('/') + path, headers(payload != null), payload?.let { Json.write(it).toByteArray() }, timeoutMs)
        } catch (e: java.io.IOException) { throw ApiError("network", 0, 0f, mapOf("detail" to e.javaClass.simpleName)) }
        val text = String(data)
        @Suppress("UNCHECKED_CAST")
        val obj = runCatching { Json.parse(text.ifBlank { "{}" }) as? Map<String, Any?> }.getOrNull() ?: mapOf("raw" to text.take(300))
        if (code !in 200..299) throw ApiError((obj["error"] as? String) ?: "http_$code", code, retry?.toFloatOrNull() ?: 0f, obj)
        return obj
    }

    fun submit(prompt: String, ratio: String): Map<String, Any?> = request("/api/generate", mapOf("prompt" to prompt, "aspectRatio" to ratio))
    fun taskState(id: String): Map<String, Any?> = request("/api/tasks/$id")

    private fun waitTask(id: String, cancelled: () -> Boolean, onStatus: (String) -> Unit): Map<String, Any?> {
        val end = clock() + (cfg.taskTimeoutS * 1000).toLong()
        var data: Map<String, Any?> = emptyMap()
        while (clock() < end) {
            if (cancelled()) throw ApiError("cancelled")
            data = taskState(id)
            val st = data["status"] as? String
            if (st in setOf("done", "failed", "expired")) return data
            onStatus("المهمة $id: ${st ?: "قيد التنفيذ"}")
            sleep((cfg.pollS * 1000).toLong())
        }
        throw ApiError("timeout", 0, 0f, mapOf("task" to id))
    }

    /** إرسال، متابعة، تنزيل، حفظ في [outDir]. */
    fun generate(promptIn: String, ratioIn: String, outDir: File, onStatus: (String) -> Unit = {}, cancelled: () -> Boolean = { false }): Result {
        val prompt = promptIn.trim()
        if (prompt.isEmpty()) throw ApiError("empty_prompt")
        val ratio = if (ratioIn in SIZES) ratioIn else "1:1"
        var last: ApiError? = null
        for (attempt in 1..cfg.tries) {
            if (cancelled()) throw ApiError("cancelled")
            val data = try { onStatus("إرسال الطلب (محاولة $attempt)"); submit(prompt, ratio) } catch (e: ApiError) {
                last = e
                when {
                    e.code == "daily_limit" -> throw e // لا تحايل على الحد اليومي
                    e.code == "one_at_a_time" || e.code == "rate_limited" -> { onStatus("الخدمة مشغولة، انتظار"); sleep(minOf(5000L, (1500L * attempt))); continue }
                    e.code == "queue_full" -> { onStatus("الطابور ممتلئ، انتظار"); sleep(4000); continue }
                    e.retryAfter >= 5f || e.code == "cooldown" || e.payload["reason"] == "cooldown" -> {
                        if (e.retryAfter <= cfg.maxWaitS) { onStatus("انتظار ${e.retryAfter.toInt()} ثانية حسب طلب الخدمة"); sleep(((e.retryAfter + 1) * 1000).toLong()); continue }
                        throw ApiError("ip_cooldown", e.status, if (e.retryAfter > 0) e.retryAfter else 60f, e.payload)
                    }
                    else -> throw e
                }
            }
            val taskId = (data["taskId"] ?: data["task_id"] ?: data["id"])?.toString()?.takeIf { it.isNotBlank() } ?: throw ApiError("no_task", 0, 0f, data)
            onStatus("المهمة $taskId: بالطابور")
            val state = waitTask(taskId, cancelled, onStatus)
            when (val st = state["status"] as? String) {
                "done" -> {
                    val url = resultUrl(state).ifBlank { throw ApiError("no_url", 0, 0f, state) }
                    val link = if (url.startsWith("http")) url else cfg.apiBase.trimEnd('/') + url
                    onStatus("تنزيل الصورة")
                    val (code, _, blob) = try { http.send("GET", link, headers(false, image = true), null, 60_000) } catch (e: java.io.IOException) { throw ApiError("network", 0, 0f, mapOf("detail" to e.javaClass.simpleName)) }
                    if (code !in 200..299 || blob.isEmpty()) throw ApiError("download_$code")
                    outDir.mkdirs()
                    val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(clock()))
                    val file = File(outDir, "img_${stamp}_${taskId.takeLast(6).filter { it.isLetterOrDigit() }}.jpg")
                    file.writeBytes(blob)
                    return Result(link, file, blob.size, cfg.visitorId, taskId, prompt, ratio, clock())
                }
                "failed" -> { last = ApiError("failed", 0, 0f, state); sleep(2000); continue }
                else -> throw ApiError(st ?: "failed", 0, 0f, state)
            }
        }
        throw last ?: ApiError("failed")
    }

    /** فحص صحة الخدمة: هل الموقع يرد، وكم يأخذ. */
    fun health(): Pair<Boolean, String> {
        val t0 = clock()
        return try {
            val (code, _, _) = http.send("GET", cfg.site, mapOf("User-Agent" to cfg.userAgent), null, 10_000)
            (code in 200..399) to "الخدمة ترد ($code) خلال ${clock() - t0} م.ث"
        } catch (e: Exception) { false to "لا رد: ${e.javaClass.simpleName}" }
    }

    companion object {
        val SIZES = listOf("1:1", "16:9", "4:3", "3:4", "9:16")
        val SIZE_AR = mapOf("1:1" to "مربع", "16:9" to "أفقي عريض", "4:3" to "أفقي", "3:4" to "عمودي", "9:16" to "طولي / ستوري")

        @Suppress("UNCHECKED_CAST")
        fun resultUrl(d: Map<String, Any?>): String {
            for (k in listOf("resultUrl", "result_url", "imageUrl", "image_url", "url", "image", "result")) {
                when (val v = d[k]) {
                    is String -> if (v.isNotBlank()) return v
                    is Map<*, *> -> for (inner in listOf("url", "resultUrl", "imageUrl")) (v[inner] as? String)?.takeIf { it.isNotBlank() }?.let { return it }
                }
            }
            return ""
        }
    }
}
