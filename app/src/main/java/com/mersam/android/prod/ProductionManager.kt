package com.mersam.android.prod

import android.content.Context
import com.mersam.android.ai.ProviderStore
import com.mersam.android.diag.ErrorCenter
import com.mersam.makari.Director
import com.mersam.makari.Makari
import com.mersam.makari.Mode
import com.mersam.makari.Output
import com.mersam.makari.Production
import com.mersam.makari.Stage
import com.mersam.makari.ToolCtx
import com.mersam.makari.Tools
import com.mersam.makari.Understand
import com.mersam.util.Json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/** حفظ الإنتاجات على القرص (كتابة ذرية) مع نسخة احتياطية سابقة. */
class ProductionStore(context: Context) {
    val root = File(context.filesDir, "mersam/productions").apply { mkdirs() }
    fun dir(id: String) = File(root, id).apply { mkdirs() }

    @Synchronized fun save(p: Production) {
        val d = dir(p.id); val f = File(d, "production.json"); val tmp = File(d, "production.json.tmp")
        tmp.writeText(p.toJson())
        if (f.exists()) f.copyTo(File(d, "production.bak.json"), overwrite = true)
        check(tmp.renameTo(f)) { "تعذر حفظ حالة الإنتاج" }
    }

    fun load(id: String): Production? {
        val d = File(root, id)
        for (name in listOf("production.json", "production.bak.json")) runCatching { return Production.fromJson(File(d, name).readText()) }
        return null
    }

    fun list(): List<Production> = root.listFiles { f -> f.isDirectory }.orEmpty().mapNotNull { load(it.name) }.sortedByDescending { it.createdAt }

    fun delete(id: String) { File(root, id).deleteRecursively() }
}

/** رسالة في محادثة شخبط. */
data class ChatMsg(val fromUser: Boolean, val text: String, val time: Long = System.currentTimeMillis(), val productionId: String? = null)

data class Live(val production: Production? = null, val stage: Stage? = null, val detail: String = "", val running: Boolean = false, val version: Long = 0)

/**
 * مدير الإنتاج: كائن واحد بعمر التطبيق (لا يرتبط بشاشة)، فالمحادثة والإنتاج يستمران عند التنقل بين الأقسام.
 * إنتاج واحد فقط يعمل في كل لحظة (قفل) حتى لا تتضارب عمليتان على المشروع نفسه. المحادثة تُحفظ على القرص.
 */
class ProductionManager private constructor(private val context: Context) {
    val store = ProductionStore(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val stop = AtomicBoolean(false)
    private var job: Job? = null
    private var pending: Makari.Pending? = null
    private val chatFile = File(context.filesDir, "mersam/chat.json")

    private val _chat = MutableStateFlow(loadChat())
    val chat: StateFlow<List<ChatMsg>> = _chat.asStateFlow()
    private val _live = MutableStateFlow(Live())
    val live: StateFlow<Live> = _live.asStateFlow()
    private val _thinking = MutableStateFlow(false)
    val thinking: StateFlow<Boolean> = _thinking.asStateFlow()

    val settings = Settings(context)

    init {
        // متابعة آخر إنتاج غير مكتمل بعد إعادة فتح التطبيق (يبقى متوقفاً حتى يطلب المستخدم «تابع»)
        store.list().firstOrNull { it.nextStage() != null }?.let { _live.value = Live(it, it.nextStage(), "متوقف — اكتب «تابع» لإكماله") }
    }

    fun current(): Production? = _live.value.production

    private fun post(m: ChatMsg) { _chat.value = (_chat.value + m).takeLast(300); saveChat() }

    fun send(text: String) {
        val t = text.trim(); if (t.isEmpty()) return
        post(ChatMsg(true, t))
        ErrorCenter.trace("رسالة إلى شخبط")
        _thinking.value = true
        scope.launch {
            try {
                // أمر أداة مباشر: ينفذ على المحرك ويرد بالنتيجة الحقيقية
                if (Understand.norm(t).trim().let { it == "ادواتك" || it == "الادوات" || it == "شنو ادواتك" }) { post(ChatMsg(false, Tools.listAr())); return@launch }
                Tools.parseCommand(t)?.let { (name, args) -> runTool(name, args); return@launch }
                val provider = ProviderStore.get(context)
                val storyGen: ((com.mersam.makari.Intent) -> String?)? = if (provider.canPlan()) { i -> provider.storyJson(i) } else null
                val snap = current()?.let { it.id to it.toJson() }
                val (reply, nextPending) = Makari.respond(t, { newId() }, settings.output(), pending, current(), storyGen)
                pending = nextPending
                android.util.Log.i("MERSAM", "reply production=${reply.production?.id} mode=${reply.production?.intent?.mode} action=${reply.action} pending=${nextPending != null}")
                var text2 = reply.text
                // محادثة حرة بمزود (إن وُجد) عندما لا يكون الطلب إنتاجاً ولا تحكماً
                if (reply.production == null && reply.action == null && nextPending == null && provider.canChat()) {
                    runCatching { provider.chat(t, _chat.value.takeLast(12)) }.onSuccess { if (it.isNotBlank()) text2 = it }.onFailure { ErrorCenter.report("شخبط", "تعذر الاتصال بالمزود، رددت من معرفتي المحلية", it, ErrorCenter.Severity.WARNING) }
                }
                post(ChatMsg(false, text2, productionId = reply.production?.id))
                when (reply.action) {
                    Mode.STOP -> stop()
                    Mode.EDIT -> current()?.let { p ->
                        if (snap != null && snap.first == p.id) java.io.File(store.dir(p.id), "undo.json").writeText(snap.second)
                        store.save(p); run(p)
                    }
                    Mode.RESUME, Mode.EXPLAIN -> current()?.let { p ->
                        if (reply.action == Mode.EXPLAIN) p.errorStage?.let { p.reopen(it) }
                        store.save(p); run(p)
                    }
                    else -> {}
                }
                reply.production?.let { store.save(it); run(it) }
            } catch (e: Throwable) {
                android.util.Log.e("MERSAM", "send failed", e)
                ErrorCenter.report("شخبط", "تعذر فهم الرسالة أو بدء العمل", e)
                post(ChatMsg(false, "صار خطأ: ${e.message}. سجلته بمركز الأخطاء."))
            } finally { _thinking.value = false }
        }
    }

    private val toolCtx by lazy { ToolCtx(output = settings.output(), studio = AndroidStudio(context, store) { pp, st, d -> _live.value = Live(pp, st, d, true, System.nanoTime()) }, newId = { newId() }) }

    /** ينفذ أداة على المشروع الحالي، ويحفظ المشروع إذا تغير، ويرد بنتيجتها (نجاح/فشل وسبب). */
    private fun runTool(name: String, args: Map<String, Any?>) {
        val ctx = toolCtx; ctx.production = current() ?: ctx.production
        val heavy = name == "render_video" || name == "add_audio" || name == "export_video"
        if (heavy && _live.value.running) { post(ChatMsg(false, "أكو إنتاج شغال هسه. أوقفه أول أو انتظره يخلص.")); return }
        ErrorCenter.trace("أداة: $name")
        val r = Tools.run(name, args, ctx)
        ctx.production?.let { p -> store.save(p); _live.value = Live(p, p.nextStage(), r.ar, false, System.nanoTime()) }
        if (!r.ok) ErrorCenter.report("أدوات شخبط", "فشلت الأداة $name", RuntimeException(r.ar), ErrorCenter.Severity.WARNING)
        post(ChatMsg(false, (if (r.ok) "✅ " else "❌ ") + "$name: ${r.ar}", productionId = ctx.production?.id))
    }

    private fun newId() = java.text.SimpleDateFormat("yyMMdd-HHmmss", java.util.Locale.US).format(java.util.Date()) + "-" + (100..999).random()

    /** يشغل الإنتاج (أو يتابعه). إن كان إنتاج آخر يعمل، يُوقف بأمان أولاً ثم يبدأ هذا. */
    @Synchronized fun run(p: Production) {
        val prev = job
        stop.set(true)
        job = scope.launch {
            prev?.join()
            stop.set(false)
            _live.value = Live(p, p.nextStage(), "بدأ", true, System.nanoTime())
            ErrorCenter.trace("بدأ إنتاج: ${p.story.title}")
            var lastStage: Stage? = null
            val studio = AndroidStudio(context, store) { pp, st, d -> if (st != lastStage) { lastStage = st; android.util.Log.i("MERSAM", "stage ${st?.name} ${pp.id}") }; _live.value = Live(pp, st, d, true, System.nanoTime()) }
            val wl = (context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "mersam:production")
            wl.acquire(3 * 60 * 60 * 1000L)
            val r = try { Director(studio).run(p) { stop.get() } } finally { if (wl.isHeld) wl.release() }
            android.util.Log.i("MERSAM", "production ${p.id} result=$r frames=${p.doneFrames.size}/${p.frames.size} video=${p.videoPath} error=${p.error}")
            _live.value = Live(p, p.nextStage(), when (r) { Director.Result.DONE -> "اكتمل"; Director.Result.STOPPED -> "متوقف"; Director.Result.FAILED -> "فشل: ${p.error}" }, false, System.nanoTime())
            when (r) {
                Director.Result.DONE -> {
                    post(ChatMsg(false, doneText(p), productionId = p.id))
                    // شخبط: الصورة الثابتة يرسمها شخبط بنفسه داخل المحرك ضربة ضربة
                    if (!p.isMotion && livePaint) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        runCatching { com.shakhbat.paint.LivePaintStarter.forProduction(context, p) }
                            .onSuccess { post(ChatMsg(false, "✏️ فتحت الاستوديو وهسه أرسمها بالفرشاة قدامك: سكتش، بعدين تلوين، بعدين حبر.", productionId = p.id)) }
                            .onFailure { ErrorCenter.report("الرسم الحي", "تعذر بدء الرسم بالمحرك", it) }
                    }
                }
                Director.Result.FAILED -> {
                    ErrorCenter.report("الإنتاج", "فشلت مرحلة «${p.errorStage?.ar}» في «${p.story.title}»", RuntimeException(p.error), retry = p.id)
                    post(ChatMsg(false, "توقفت عند «${p.errorStage?.ar}»: ${p.error}\nاكتب «اشرح لي سبب الخطأ وأصلحه» وأعيد هذي المرحلة بس.", productionId = p.id))
                }
                Director.Result.STOPPED -> {}
            }
        }
    }

    private fun doneText(p: Production): String = buildString {
        append("خلصت ✅ «${p.story.title}»\n")
        append(if (p.isMotion) "${p.frames.size} إطار، ${"%.0f".format(p.story.seconds)} ثانية، ${p.output.fps} إطار/ثانية.\n" else "صورة واحدة (${p.output.level.ar}).\n")
        p.log.lastOrNull { it.startsWith("فحص الاستمرارية") }?.let { append(it.lineSequence().first()).append('\n') }
        p.videoPath?.let { append("الملف محفوظ بالمعرض بمجلد ShakhbatStudio.\n") }
        append("المشروع القابل للتعديل موجود بالمشاريع، تكدر تفتحه بالاستوديو وتعدل كل طبقة.")
    }

    /** شخبط: الرسم الحي داخل المحرك بعد الصور الثابتة (يمكن إطفاؤه من الإعدادات). */
    var livePaint: Boolean
        get() = context.getSharedPreferences("shakhbat", Context.MODE_PRIVATE).getBoolean("live_paint", true)
        set(v) { context.getSharedPreferences("shakhbat", Context.MODE_PRIVATE).edit().putBoolean("live_paint", v).apply() }

    fun stop() { stop.set(true) }

    /** يتراجع عن آخر تعديل (لون/إعادة رسم): يرجع حالة الإنتاج المحفوظة قبل التعديل ويعيد رسم الإطارات. */
    fun undo(id: String): Boolean {
        val f = java.io.File(store.dir(id), "undo.json"); if (!f.exists()) { post(ChatMsg(false, "ماكو تعديل أتراجع عنه.")); return false }
        val p = runCatching { Production.fromJson(f.readText()) }.getOrElse { ErrorCenter.report("شخبط", "تعذرت قراءة نسخة التراجع", it); return false }
        f.delete()
        p.doneFrames.clear(); p.reopen(com.mersam.makari.Stage.FRAMES)
        p.note("تراجع عن آخر تعديل")
        store.save(p); post(ChatMsg(false, "رجعت المشروع لحالته قبل آخر تعديل، وراح أعيد رسم الإطارات.", productionId = id)); run(p)
        return true
    }

    fun retry(id: String) { val p = store.load(id) ?: return; p.errorStage?.let { p.reopen(it) }; store.save(p); run(p) }

    fun open(id: String) { store.load(id)?.let { _live.value = Live(it, it.nextStage(), "", false, System.nanoTime()) } }

    fun clearChat() { _chat.value = emptyList(); saveChat(); pending = null }

    private fun saveChat() = runCatching {
        chatFile.parentFile?.mkdirs()
        chatFile.writeText(Json.write(_chat.value.map { mapOf("u" to it.fromUser, "t" to it.text, "time" to it.time, "p" to it.productionId) }))
    }

    private fun loadChat(): List<ChatMsg> = runCatching {
        @Suppress("UNCHECKED_CAST")
        (Json.parse(chatFile.readText()) as List<Map<String, Any?>>).map { ChatMsg(it["u"] == true, it["t"] as String, (it["time"] as Number).toLong(), it["p"] as? String) }
    }.getOrDefault(emptyList())

    companion object {
        @Volatile private var inst: ProductionManager? = null
        fun get(context: Context): ProductionManager = inst ?: synchronized(this) { inst ?: ProductionManager(context.applicationContext).also { inst = it } }
    }
}

/** إعدادات مرسام (الإخراج، الاهتزاز، الحركة، اللغة). */
class Settings(context: Context) {
    private val sp = context.getSharedPreferences("mersam_settings", Context.MODE_PRIVATE)
    var width: Int get() = sp.getInt("w", 1280); set(v) = sp.edit().putInt("w", v).apply()
    var height: Int get() = sp.getInt("h", 720); set(v) = sp.edit().putInt("h", v).apply()
    var fps: Int get() = sp.getInt("fps", 12); set(v) = sp.edit().putInt("fps", v.coerceIn(6, 60)).apply()
    var audio: Boolean get() = sp.getBoolean("audio", true); set(v) = sp.edit().putBoolean("audio", v).apply()
    var formats: Set<String> get() = sp.getStringSet("formats", setOf("mp4")) ?: setOf("mp4"); set(v) = sp.edit().putStringSet("formats", v).apply()
    var haptics: Boolean get() = sp.getBoolean("haptics", true); set(v) = sp.edit().putBoolean("haptics", v).apply()
    var reduceMotion: Boolean get() = sp.getBoolean("reduceMotion", false); set(v) = sp.edit().putBoolean("reduceMotion", v).apply()
    var darkTheme: Boolean get() = sp.getBoolean("dark", true); set(v) = sp.edit().putBoolean("dark", v).apply()
    /** الهوية المختارة: A ورق، B ليل، C محايد. الافتراضي يتبع إعداد الوضع الليلي القديم. */
    /** الهوية الفاتحة الجديدة «L» هي الافتراضي (مفتاح جديد حتى الكل ينتقل لها مرة وحدة، ويكدر يرجع للقديمة من الإعدادات). */
    var look: String get() = sp.getString("look2", null) ?: "L"; set(v) = sp.edit().putString("look2", v).apply()
    var useProvider: Boolean get() = sp.getBoolean("useProvider", false); set(v) = sp.edit().putBoolean("useProvider", v).apply()

    fun output() = Output(width, height, fps, audio = audio, formats = formats.toList().ifEmpty { listOf("mp4") })
}
