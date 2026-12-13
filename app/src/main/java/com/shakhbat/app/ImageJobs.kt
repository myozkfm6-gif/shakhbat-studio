package com.shakhbat.app

import android.content.Context
import com.mersam.util.JObj
import com.mersam.util.Json
import com.shakhbat.net.FreeImgGen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/**
 * طابور توليد الصور المرجعية (خدمة FreeImgGen) داخل «حَرِّكها». مهمة وحدة بالوقت (الخدمة نفسها تقبل وحدة)، وتكمل
 * إذا طلعت من الشاشة (ما دام التطبيق مفتوح بالخلفية). كل نتيجة تنحفظ بمجلد التطبيق وتنسجل بمعرض الشخابيط كـ
 * «صورة مرجعية»: مو رسم شخبط، وما تنعرض كأنها انرسمت باليد. الذي ينرسل للخدمة: نص الوصف والمقاس فقط.
 */
class ImageJobs private constructor(private val c: Context) {
    data class Item(
        val id: String, val prompt: String, val ratio: String, val status: String, val state: String, // queued/running/done/failed/cancelled
        val file: String? = null, val link: String? = null, val bytes: Int = 0, val taskId: String? = null,
        val created: Long = System.currentTimeMillis(), val finished: Long = 0, val error: String? = null, val workId: String? = null,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dir = File(c.filesDir, "shakhbat/images").also { it.mkdirs() }
    private val hist = File(dir, "history.json")
    private val _items = MutableStateFlow<List<Item>>(emptyList())
    val items: StateFlow<List<Item>> = _items
    @Volatile private var running: Job? = null
    @Volatile private var cancelId: String? = null

    private val prefs = c.getSharedPreferences("shakhbat_imggen", Context.MODE_PRIVATE)
    var apiBase: String
        get() = prefs.getString("api", "https://api.freeimggen.com")!!
        set(v) { prefs.edit().putString("api", v.trim().trimEnd('/')).apply() }
    var site: String
        get() = prefs.getString("site", "https://freeimggen.com")!!
        set(v) { prefs.edit().putString("site", v.trim().trimEnd('/')).apply() }
    var tries: Int
        get() = prefs.getInt("tries", 6)
        set(v) { prefs.edit().putInt("tries", v.coerceIn(1, 10)).apply() }
    var maxWaitS: Int
        get() = prefs.getInt("wait", 120)
        set(v) { prefs.edit().putInt("wait", v.coerceIn(10, 600)).apply() }
    /** معرف زائر ثابت لكل تثبيت (ما نبدله كل محاولة حتى ما نتحايل على الحد اليومي). */
    private val visitor: String get() = prefs.getString("visitor", null) ?: ("a_" + UUID.randomUUID().toString().replace("-", "")).also { prefs.edit().putString("visitor", it).apply() }

    init { load() }

    private fun client() = FreeImgGen(FreeImgGen.Config(apiBase = apiBase, site = site, visitorId = visitor, tries = tries, maxWaitS = maxWaitS.toFloat()))

    fun submit(prompt: String, ratio: String): Item {
        val it = Item("i" + System.currentTimeMillis().toString(36), prompt.trim(), ratio, "بالطابور", "queued")
        _items.value = listOf(it) + _items.value
        save(); pump()
        return it
    }

    fun cancel(id: String) {
        val cur = _items.value.firstOrNull { it.id == id } ?: return
        if (cur.state == "queued") update(id) { it.copy(state = "cancelled", status = "أُلغيت") }
        else if (cur.state == "running") cancelId = id
    }

    fun retry(id: String) { update(id) { it.copy(state = "queued", status = "بالطابور", error = null) }; pump() }

    fun remove(id: String) {
        val cur = _items.value.firstOrNull { it.id == id } ?: return
        if (cur.state == "running") return
        _items.value = _items.value.filterNot { it.id == id }; save()
    }

    @Synchronized private fun pump() {
        if (running?.isActive == true) return
        val next = _items.value.lastOrNull { it.state == "queued" } ?: return
        running = scope.launch {
            update(next.id) { it.copy(state = "running", status = "بدأت") }
            try {
                val r = client().generate(next.prompt, next.ratio, dir, onStatus = { s -> update(next.id) { it.copy(status = s) } }, cancelled = { cancelId == next.id })
                val w = runCatching { com.shakhbat.data.Works.get(c).addFile(next.prompt.take(40), "reference", "freeimggen", r.file) }.getOrNull()
                android.util.Log.i("MERSAM", "imgjob done bytes=${r.bytes} work=${w?.id}")
                update(next.id) { it.copy(state = "done", status = "جاهزة", file = r.file.path, link = r.link, bytes = r.bytes, taskId = r.taskId, finished = System.currentTimeMillis(), workId = w?.id) }
            } catch (e: FreeImgGen.ApiError) {
                android.util.Log.i("MERSAM", "imgjob failed code=${e.code}")
                update(next.id) { it.copy(state = if (e.code == "cancelled") "cancelled" else "failed", status = e.ar(), error = e.code, finished = System.currentTimeMillis()) }
                if (e.code != "cancelled") com.mersam.android.diag.ErrorCenter.report("حَرِّكها", "فشل توليد صورة مرجعية: ${e.ar()}", e, com.mersam.android.diag.ErrorCenter.Severity.WARNING)
            } catch (e: Throwable) {
                android.util.Log.i("MERSAM", "imgjob failed code=${e.javaClass.simpleName}")
                update(next.id) { it.copy(state = "failed", status = "فشل: ${e.javaClass.simpleName}", error = e.javaClass.simpleName, finished = System.currentTimeMillis()) }
            } finally {
                cancelId = null
                running = null
                pump()
            }
        }
    }

    /** فحص صحة الخدمة (بدون إرسال أي وصف). */
    fun health(): Pair<Boolean, String> = client().health()

    private fun update(id: String, f: (Item) -> Item) {
        synchronized(this) { _items.value = _items.value.map { if (it.id == id) f(it) else it } }
        save()
    }

    @Synchronized private fun save() = runCatching {
        val tmp = File(hist.path + ".tmp")
        tmp.writeText(Json.write(_items.value.take(200).map {
            mapOf("id" to it.id, "prompt" to it.prompt, "ratio" to it.ratio, "status" to it.status, "state" to it.state, "file" to it.file, "link" to it.link,
                "bytes" to it.bytes, "task" to it.taskId, "created" to it.created, "finished" to it.finished, "error" to it.error, "work" to it.workId)
        }))
        tmp.renameTo(hist)
    }

    @Suppress("UNCHECKED_CAST")
    private fun load() = runCatching {
        if (!hist.isFile) return@runCatching
        _items.value = (Json.parse(hist.readText()) as List<Any?>).mapNotNull { m -> (m as? Map<String, Any?>)?.let(::JObj) }.map { o ->
            // مهمة كانت شغالة لما انغلق التطبيق: ترجع للطابور (ما تضيع)
            val st = o.str("state").let { if (it == "running") "queued" else it }
            Item(o.str("id"), o.str("prompt"), o.str("ratio", "1:1"), if (st == "queued") "بالطابور (بعد إعادة الفتح)" else o.str("status"), st,
                o.strOrNull("file"), o.strOrNull("link"), o.int("bytes"), o.strOrNull("task"), o.num("created").toLong(), o.num("finished").toLong(), o.strOrNull("error"), o.strOrNull("work"))
        }
        if (_items.value.any { it.state == "queued" }) pump()
    }

    companion object {
        @Volatile private var inst: ImageJobs? = null
        fun get(c: Context) = inst ?: synchronized(this) { inst ?: ImageJobs(c.applicationContext).also { inst = it } }
    }
}
