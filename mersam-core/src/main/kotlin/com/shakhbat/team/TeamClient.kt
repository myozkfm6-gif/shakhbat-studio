package com.shakhbat.team

import com.mersam.util.JObj
import com.mersam.util.Json
import com.shakhbat.ai.Llm

/**
 * عميل فريق الوكلاء على سيرفر شخبط (server/agents، عبر البوابة /team/...).
 * نقطة الاتصال الوحيدة بين التطبيق والفريق: تشغيل مهمة، متابعة تقدمها مباشرة (SSE)، استرجاع حالتها، إلغاؤها،
 * قائمة الوكلاء، وذاكرة الشخصيات. العنوان والمفتاح وبصمة الشهادة نفسها مال «عقل شخبط (سيرفرك)»؛ ماكو مفاتيح بالكود.
 */
class TeamClient(baseUrl: String, private val key: String, private val transport: Transport = Transport.Default) {
    /** النقل قابل للاستبدال بالاختبارات. */
    interface Transport {
        fun send(method: String, url: String, headers: Map<String, String>, body: String?, timeoutMs: Int): Pair<Int, String>
        fun sse(url: String, headers: Map<String, String>, timeoutMs: Int, onData: (String) -> Boolean)
        object Default : Transport {
            override fun send(method: String, url: String, headers: Map<String, String>, body: String?, timeoutMs: Int): Pair<Int, String> =
                Llm.urlHttp.send(method, url, headers, body, timeoutMs).let { it.first to it.third }
            override fun sse(url: String, headers: Map<String, String>, timeoutMs: Int, onData: (String) -> Boolean) = Llm.sse(url, headers, timeoutMs, onData)
        }
    }

    class TeamError(msg: String, val code: Int = 0) : Exception(msg)

    /** حدث تقدم: نوعه، الوكيل، والكائن كامل. */
    data class Event(val type: String, val agent: String?, val o: JObj)

    data class Step(val agent: String, val nameAr: String, val ok: Boolean, val ms: Long, val provider: String, val error: String?)

    /** سطر من غرفة اجتماعات الوكلاء: منو حجى وشنو گال. */
    data class Line(val agent: String, val nameAr: String, val text: String)

    /** نتيجة مهمة مكتملة. [drawingJson]: أوامر الرسم بنفس بروتوكول التطبيق (أو null إذا المهمة مو رسم). */
    data class Result(
        val jobId: String, val status: String, val kind: String, val reply: String, val steps: List<Step>,
        val drawingJson: String?, val drawingOk: Boolean, val problems: List<String>, val characterSaved: String?, val ms: Long, val raw: JObj,
        val meeting: List<Line> = emptyList(),
    )

    private val root = Llm.cleanBase(baseUrl).removeSuffix("/v1").trimEnd('/') + "/team"
    private fun h() = mapOf("Authorization" to "Bearer $key", "Content-Type" to "application/json")

    @Suppress("UNCHECKED_CAST")
    private fun obj(t: String): JObj = runCatching { JObj(Json.parse(t) as Map<String, Any?>) }.getOrElse { throw TeamError("رد غير مقروء من خادم الوكلاء") }

    private fun call(method: String, path: String, body: Any? = null, timeoutMs: Int = 30_000): JObj {
        val (code, text) = try { transport.send(method, root + path, h(), body?.let { Json.write(it) }, timeoutMs) }
            catch (e: Llm.LlmError) { throw TeamError(e.message ?: "تعذر الاتصال", e.status) }
        if (code == 401) throw TeamError("المفتاح مرفوض من خادم الوكلاء؛ عيد الربط من البوت (/app)", 401)
        if (code == 503) throw TeamError("خادم الوكلاء مو شغال على السيرفر", 503)
        if (code !in 200..299) throw TeamError(runCatching { obj(text).str("detail") }.getOrNull()?.takeIf { it.isNotBlank() } ?: "خطأ من خادم الوكلاء ($code)", code)
        return obj(text)
    }

    fun health(): JObj = call("GET", "/health")
    fun agents(): List<JObj> = call("GET", "/v1/agents").objs("agents")
    fun characters(): List<JObj> = call("GET", "/v1/characters").objs("characters")
    fun usage(): JObj = call("GET", "/v1/usage")
    fun status(jobId: String): JObj = call("GET", "/v1/jobs/$jobId")
    fun cancel(jobId: String): Boolean = runCatching { call("DELETE", "/v1/jobs/$jobId") }.isSuccess
    fun start(request: Map<String, Any?>): String = call("POST", "/v1/jobs", request).str("job_id").ifBlank { throw TeamError("ما رجع رقم مهمة") }

    // ===== مختبر المتخصصين وأدوات الاستوديو (م7) =====
    /** سجل المتخصصين الـ15 + أدوات الاستوديو، ويا موارد السيرفر. */
    fun specialists(): JObj = call("GET", "/v1/specialists")
    /** فحص حقيقي لمتخصص/أداة على السيرفر: PASS / FAIL / BLOCKED / REFERENCE. */
    fun testSpecialist(id: String): JObj = call("POST", "/v1/specialists/$id/test", emptyMap<String, Any?>(), 120_000)
    fun styles(): List<JObj> = call("GET", "/v1/styles").objs("styles")
    fun style(id: String): JObj = call("GET", "/v1/styles/$id")
    /** صورة ← رسمة كرتونية بطبقات؛ ترجع مهمة جاهزة تنفتح بالاستوديو مثل أي مهمة فريق. */
    fun photoCartoon(image: ByteArray, colors: Int = 10, style: String = "episode_ref", mode: String = "cartoon"): JObj =
        call("POST", "/v1/media/photo-cartoon?as_job=true&colors=$colors&style=$style&mode=$mode", mapOf("data_b64" to java.util.Base64.getEncoder().encodeToString(image)), 120_000)
    /** فيديو حركة بشرية ← هيكل حركة (مفاصل لكل إطار) كمهمة رسم جاهزة. */
    fun pose(video: ByteArray, frames: Int = 24): JObj =
        call("POST", "/v1/media/pose?as_job=true&frames=$frames", mapOf("data_b64" to java.util.Base64.getEncoder().encodeToString(video)), 300_000)
    // ===== استوديو البكسل (م8) =====
    private fun b64(b: ByteArray) = java.util.Base64.getEncoder().encodeToString(b)
    /** صورة مرجعية ← مستند بكسل (يقرا ورق المربعات خلية خلية، أو يبكسل الصورة العادية). */
    fun pixelReference(image: ByteArray, size: Int = 32, colors: Int = 12): JObj =
        call("POST", "/v1/pixel/reference?size=$size&colors=$colors", mapOf("data_b64" to b64(image)), 120_000)
    /** فيديو حقيقي ← إطارات بكسل متحركة (in_place: الشخصية بمكانها كسبرايت). */
    fun pixelVideo(video: ByteArray, size: Int = 48, colors: Int = 12, frames: Int = 10, fps: Int = 8, inPlace: Boolean = true): JObj =
        call("POST", "/v1/pixel/video?size=$size&colors=$colors&frames=$frames&fps=$fps&in_place=$inPlace", mapOf("data_b64" to b64(video)), 300_000)
    /** فيديو ← إطارات كرتون مسطح بطبقات (مو بكسل) كمهمة تنفتح بالاستوديو. */
    fun videoCartoon(video: ByteArray, frames: Int = 8, colors: Int = 10, style: String = "episode_ref", mode: String = "cartoon"): JObj =
        call("POST", "/v1/media/video-cartoon?as_job=true&frames=$frames&colors=$colors&style=$style&mode=$mode", mapOf("data_b64" to b64(video)), 300_000)
    /** مفتش دقة البكسل على السيرفر (ref اختياري للمقارنة بالمرجع). */
    fun pixelInspect(docJson: String, refJson: String? = null): JObj =
        call("POST", "/v1/pixel/inspect", mapOf("doc" to Json.parse(docJson), "ref" to refJson?.let(Json::parse)), 60_000)
    /** فيديو MP4 من مستند البكسل (يتكرر لحد المدة). */
    fun pixelMp4(docJson: String, seconds: Double = 4.0, size: Int = 720): ByteArray =
        java.util.Base64.getDecoder().decode(call("POST", "/v1/pixel/render", mapOf("doc" to Json.parse(docJson), "format" to "mp4", "seconds" to seconds, "size" to size, "b64" to true), 300_000).str("data_b64"))
    /** فيديو عنوان متحرك (موشن غرافيك): عنوان + سطر + رسمة البكسل تنط. يرجع MP4. */
    fun motionTitle(title: String, subtitle: String = "", pixelJson: String? = null, seconds: Double = 4.0): ByteArray {
        val comp = call("POST", "/v1/motion/title", mapOf("title" to title, "subtitle" to subtitle, "pixel" to pixelJson?.let(Json::parse), "seconds" to seconds), 30_000)
        return java.util.Base64.getDecoder().decode(call("POST", "/v1/motion/render", mapOf("comp" to comp.m, "b64" to true), 300_000).str("data_b64"))
    }
    // ===== غرفة الفيزياء (م9): المحاكاة على السيرفر، والنتيجة فيديو/حركة/عظام/إطارات رسم =====
    /** الأنظمة الـ14 بحالتها الصادقة، والمواد، والمخرجات المسموحة. */
    fun physicsSystems(): JObj = call("GET", "/v1/physics/systems")
    /** دردشة الغرفة: الوكيل يفهم الطلب بالعربي ويعدل مشهد الجلسة ويحاكيه. undo=true يرجع خطوة. */
    fun physicsChat(session: String, text: String = "", undo: Boolean = false, output: List<String> = listOf("mp4"), quality: String = "preview",
                    debug: Boolean? = null, run: Boolean = true, preset: String? = null, ops: List<Map<String, Any?>>? = null): JObj =
        call("POST", "/v1/physics/chat", mapOf("session" to session, "text" to text, "undo" to undo, "output" to output, "quality" to quality,
            "debug" to debug, "run" to run, "preset" to preset, "ops" to ops), 330_000)
    /** محاكاة مشهد كامل (JSON) أو مشهد جاهز بالاسم. */
    fun physicsSimulate(sceneJson: String? = null, preset: String? = null, output: List<String> = listOf("mp4"), quality: String = "preview", debug: Boolean? = null): JObj =
        call("POST", "/v1/physics/simulate", mapOf("scene" to sceneJson?.let(Json::parse), "preset" to preset, "output" to output, "quality" to quality, "debug" to debug), 330_000)
    /** يكمل محاكاة محفوظة بالكاش بدل ما يعيدها من الصفر. */
    fun physicsResume(simId: String, extraSeconds: Double = 2.0, output: List<String> = listOf("mp4")): JObj =
        call("POST", "/v1/physics/resume", mapOf("sim_id" to simId, "extra_seconds" to extraSeconds, "output" to output), 330_000)
    /** تصدير محاكاة محفوظة: frames (asJob ← تنفتح بالاستوديو كإطارات بطبقات)، bones، motion، png، mp4، gif. */
    fun physicsExport(simId: String, output: List<String>, asJob: Boolean = false, debug: Boolean? = null): JObj =
        call("POST", "/v1/physics/export", mapOf("sim_id" to simId, "output" to output, "as_job" to asJob, "debug" to debug), 300_000)

    // ===== غرفة أصول الألعاب (م9) =====
    /** بلاطة مادة ← أطلس 47 بلاطة + خريطة القناع. */
    fun assetsAutotile(image: ByteArray, ts: Int = 32): JObj = call("POST", "/v1/assets/autotile?ts=$ts", mapOf("data_b64" to b64(image)), 120_000)
    /** رسمة ← خريطة عمودية + ارتفاع + معاينة مضاءة. */
    fun assetsNormal(image: ByteArray, strength: Double = 1.0, tile: Boolean = false): JObj =
        call("POST", "/v1/assets/normal?strength=$strength&tile=$tile", mapOf("data_b64" to b64(image)), 120_000)
    /** صور ← أطلس واحد + JSON (TexturePacker). */
    fun assetsAtlas(images: List<Pair<String, ByteArray>>): JObj =
        call("POST", "/v1/assets/atlas", mapOf("images" to images.map { (n, b) -> mapOf("name" to n, "data_b64" to b64(b)) }), 180_000)
    /** مستند بكسل ← ورقة + Aseprite JSON + Godot SpriteFrames. */
    fun assetsPixelExport(docJson: String): JObj = call("POST", "/v1/assets/pixel-export", mapOf("doc" to Json.parse(docJson)), 120_000)

    fun memory(project: String): JObj = call("GET", "/v1/projects/${enc(project)}/memory")
    fun setStyle(project: String, style: String?): JObj = call("PUT", "/v1/projects/${enc(project)}/style", mapOf("style" to style))
    fun approve(jobId: String, start: Boolean = true): JObj = call("POST", "/v1/jobs/$jobId/approve", mapOf("start" to start), 60_000)
    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /**
     * يشغّل مهمة ويتابعها لحد ما تخلص. [onEvent] ينادى بكل حدث (بدأ وكيل، خلص وكيل، تقدم الرسام...).
     * [cancelled] إذا رجّع true المهمة تنلغى على السيرفر. إذا البث انقطع، يسأل عن الحالة لحد ما تخلص.
     */
    fun run(request: Map<String, Any?>, timeoutMs: Long = 720_000, cancelled: () -> Boolean = { false }, onEvent: (Event) -> Unit = {}): Result {
        val id = start(request)
        val t0 = System.currentTimeMillis()
        var seen = 0; var final: JObj? = null
        while (final == null) {
            if (cancelled()) { cancel(id); throw TeamError("انلغت") }
            if (System.currentTimeMillis() - t0 > timeoutMs) { cancel(id); throw TeamError("الفريق ما خلص بالوقت") }
            runCatching {
                transport.sse("$root/v1/jobs/$id/events?start=$seen", h(), 60_000) { data ->
                    @Suppress("UNCHECKED_CAST") val o = runCatching { JObj(Json.parse(data) as Map<String, Any?>) }.getOrNull() ?: return@sse true
                    val type = o.str("type")
                    if (type == "result") { final = o; return@sse false }
                    if (type != "ping") { if (type != "agent_progress") seen++; runCatching { onEvent(Event(type, o.strOrNull("agent"), o)) } }
                    !cancelled()
                }
            }
            if (final == null) {
                if (cancelled()) continue
                val st = runCatching { status(id) }.getOrNull()
                if (st != null && st.str("status") !in setOf("queued", "running")) final = st else Thread.sleep(1500)
            }
        }
        return parse(final!!)
    }

    companion object {
        fun parse(v: JObj): Result {
            val status = v.str("status")
            val r = v.obj("result")
            if (r == null) throw TeamError(v.strOrNull("error")?.let { "الفريق ما كمل: $it" } ?: "الفريق ما كمل ($status)")
            val steps = r.objs("steps").map { Step(it.str("agent"), it.str("name_ar", it.str("agent")), it.bool("ok"), it.num("ms").toLong(), it.str("provider"), it.strOrNull("error")) }
            val drawing = r.obj("drawing")
            val rep = r.obj("drawing_report")
            return Result(v.str("job_id"), status, r.str("kind"), r.str("reply"), steps, drawing?.let { Json.write(it.m) },
                rep?.bool("ok") ?: false, rep?.strs("problems").orEmpty(), r.obj("character_saved")?.str("name"), r.num("ms").toLong(), r,
                r.objs("meeting").map { Line(it.str("agent"), it.str("name_ar", it.str("agent")), it.str("text")) }.filter { it.text.isNotBlank() })
        }
    }
}
