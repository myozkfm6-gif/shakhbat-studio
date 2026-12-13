package com.mersam.android.diag

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import com.mersam.util.Json
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * مركز الأخطاء العربي: كل خطأ برقم فريد، ووقت، وقسم، ووصف عربي، وتفاصيل تقنية، وخطورة، وآخر العمليات قبله،
 * وحالة الذاكرة. كل نص يمر على [mask] قبل الحفظ حتى لا تظهر مفاتيح أو كلمات مرور أبداً.
 */
object ErrorCenter {
    enum class Severity(val ar: String) { INFO("معلومة"), WARNING("تحذير"), ERROR("خطأ"), CRITICAL("حرج") }

    data class Entry(val id: String, val time: Long, val section: String, val descAr: String, val details: String, val severity: Severity, val trail: List<String>, val memory: String, val retry: String? = null)

    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries.asStateFlow()
    private val trail = ArrayDeque<String>()
    private var file: File? = null
    private var app: Context? = null
    private var counter = 0

    fun init(context: Context) {
        if (app != null) return
        app = context.applicationContext
        file = File(context.filesDir, "mersam/errors.json")
        _entries.value = runCatching { load(file!!.readText()) }.getOrDefault(emptyList())
        counter = _entries.value.size
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e -> runCatching { report("التطبيق", "انهيار غير متوقع في ${t.name}", e, Severity.CRITICAL) }; prev?.uncaughtException(t, e) }
    }

    private val TIME = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val FULL = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    @Synchronized fun trace(op: String) { trail.addLast("${TIME.format(Date())} ${mask(op)}"); while (trail.size > 40) trail.removeFirst() }

    /** يحجب المفاتيح وكلمات المرور والرموز من أي نص. */
    fun mask(s: String): String = s
        .replace(Regex("(?i)(sk-[A-Za-z0-9_\\-]{6})[A-Za-z0-9_\\-]{8,}"), "$1••••")
        .replace(Regex("(?i)(AIza[0-9A-Za-z_\\-]{4})[0-9A-Za-z_\\-]{10,}"), "$1••••")
        .replace(Regex("(?i)(gsk_|sk-ant-|sk-or-v1-|xai-)[A-Za-z0-9_\\-]{6,}"), "$1••••")
        .replace(Regex("(?i)(bearer\\s+)[A-Za-z0-9._\\-]{8,}"), "$1••••")
        .replace(Regex("(?i)((api[_-]?key|x-api-key|authorization|password|passwd|token|secret)\\s*[=:\"']+\\s*)[^\\s\"'&,}]{4,}"), "$1••••")
        .replace(Regex("([?&](key|api_key|token)=)[^&\\s]+"), "$1••••")

    @Synchronized
    fun report(section: String, descAr: String, e: Throwable? = null, severity: Severity = Severity.ERROR, retry: String? = null): Entry {
        counter++
        val id = "MRS-" + SimpleDateFormat("yyMMdd", Locale.US).format(Date()) + "-" + "%04d".format(counter)
        val details = mask(buildString {
            e?.let { append(it.javaClass.name).append(": ").append(it.message ?: "").append('\n'); it.stackTrace.take(14).forEach { s -> append("  at ").append(s).append('\n') }; it.cause?.let { c -> append("سببه: ").append(c.javaClass.name).append(": ").append(c.message ?: "") } }
        })
        val entry = Entry(id, System.currentTimeMillis(), section, mask(descAr), details, severity, trail.toList(), memory(), retry)
        _entries.value = (listOf(entry) + _entries.value).take(200)
        persist()
        trace("خطأ $id: $descAr")
        return entry
    }

    fun clear() { _entries.value = emptyList(); persist() }

    fun memory(): String {
        val rt = Runtime.getRuntime()
        val used = (rt.totalMemory() - rt.freeMemory()) / 1048576; val max = rt.maxMemory() / 1048576
        val sys = app?.let { c -> val am = c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager; val mi = ActivityManager.MemoryInfo().also(am::getMemoryInfo); "النظام: متاح ${mi.availMem / 1048576} من ${mi.totalMem / 1048576} م.ب${if (mi.lowMemory) " (ذاكرة منخفضة)" else ""}" } ?: ""
        return "التطبيق: $used من $max م.ب • $sys • المعالجات: ${rt.availableProcessors()}"
    }

    fun device(): String = "أندرويد ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) • ${Build.MANUFACTURER} ${Build.MODEL}"

    fun toText(list: List<Entry>, version: String): String = buildString {
        append("تقرير أخطاء استوديو شخبط — SHAKHBAT STUDIO\nالإصدار: $version\n${device()}\n${memory()}\nوقت التقرير: ${FULL.format(Date())}\nعدد الأخطاء: ${list.size}\n")
        for (e in list) {
            append("\n================================\n[${e.severity.ar}] ${e.id}\nالقسم: ${e.section}\nالوقت: ${FULL.format(Date(e.time))}\nالوصف: ${e.descAr}\n")
            if (e.details.isNotBlank()) append("التفاصيل التقنية:\n${e.details}\n")
            append("الذاكرة: ${e.memory}\nآخر العمليات:\n"); e.trail.takeLast(15).forEach { append("  $it\n") }
        }
    }

    fun toJson(list: List<Entry>, version: String): String = Json.write(mapOf("app" to "SHAKHBAT STUDIO", "version" to version, "device" to device(), "memory" to memory(),
        "errors" to list.map { mapOf("id" to it.id, "time" to FULL.format(Date(it.time)), "section" to it.section, "severity" to it.severity.name, "description" to it.descAr, "details" to it.details, "trail" to it.trail, "memory" to it.memory, "retry" to it.retry) }), 1)

    private fun persist() = runCatching {
        val f = file ?: return@runCatching
        f.parentFile?.mkdirs()
        f.writeText(Json.write(_entries.value.map { mapOf("id" to it.id, "time" to it.time, "section" to it.section, "desc" to it.descAr, "details" to it.details, "sev" to it.severity.name, "trail" to it.trail, "mem" to it.memory, "retry" to it.retry) }))
    }

    @Suppress("UNCHECKED_CAST")
    private fun load(s: String): List<Entry> = (Json.parse(s) as List<Map<String, Any?>>).map {
        Entry(it["id"] as String, (it["time"] as Number).toLong(), it["section"] as String, it["desc"] as String, it["details"] as String, Severity.valueOf(it["sev"] as String), (it["trail"] as List<String>), it["mem"] as String, it["retry"] as? String)
    }
}
