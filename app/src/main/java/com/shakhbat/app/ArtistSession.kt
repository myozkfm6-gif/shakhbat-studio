package com.shakhbat.app

import android.content.Context
import com.mersam.util.JObj
import com.mersam.util.Json
import com.shakhbat.artist.Action
import com.shakhbat.artist.ArtSpec
import com.shakhbat.artist.ArtSpecJson
import com.shakhbat.artist.Artist
import com.shakhbat.artist.Bible
import com.shakhbat.artist.Control
import com.shakhbat.artist.Painter
import com.shakhbat.dcp.Correction
import com.shakhbat.paint.LivePaintStarter
import com.shakhbat.paint.LivePainter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * جلسة محادثة ويا شخبط. «الاستوديو» و«حَرِّكها» كل واحد إله جلسة مستقلة (ذاكرة ومحادثة منفصلة).
 * العقل المحلي ([Artist]) يقرر نوع الطلب وينفذه فعلاً (رسم حي، تصحيح موضعي، ملف شخصية، إنتاج)، والمزود
 * الخارجي (إذا مفعل) بس للسوالف والأسئلة العامة: ما يرسم ولا يقرر أوامر الرسم.
 */
class ArtistSession private constructor(private val c: Context, val key: String) {
    data class Msg(val fromUser: Boolean, val text: String, val time: Long = System.currentTimeMillis(), val workId: String? = null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val artist = Artist()
    private val file = File(c.filesDir, "shakhbat/chat_$key.json").also { it.parentFile?.mkdirs() }

    private val _chat = MutableStateFlow<List<Msg>>(emptyList())
    val chat: StateFlow<List<Msg>> = _chat
    private val _thinking = MutableStateFlow(false)
    val thinking: StateFlow<Boolean> = _thinking

    /** آخر مشروع رسم بيه شخبط بهذه الجلسة (للتصحيح الموضعي). */
    @Volatile var lastProject: String? = null
        private set

    init { load() }

    val pendingSpec: ArtSpec? get() = artist.pending
    val draftBible: Bible? get() = artist.draft

    fun send(text: String) {
        val t = text.trim(); if (t.isEmpty()) return
        add(Msg(true, t))
        _thinking.value = true
        scope.launch {
            try { handle(t) } catch (e: Throwable) {
                com.mersam.android.diag.ErrorCenter.report("شخبط", "فشل تنفيذ الطلب", e)
                add(Msg(false, "صار خطأ وأني أنفذ: ${com.mersam.android.diag.ErrorCenter.mask(e.message ?: e.javaClass.simpleName)}. الطلب ما ضاع؛ جرب مرة ثانية."))
            } finally { _thinking.value = false; save() }
        }
    }

    private fun handle(text: String) {
        val bibles = Bibles.get(c).all()
        val side = lastProject?.let { LivePainter.loadSide(c, it) }
        val turn = artist.respond(text, bibles, hasDrawing = side != null, newId = { System.currentTimeMillis().toString(36) })
        android.util.Log.i("MERSAM", "artist action=${turn.action::class.simpleName} " + when (val a = turn.action) {
            is Action.Draw -> "title=${a.spec.title} style=${a.spec.style} subject=${a.spec.subject::class.simpleName}"
            is Action.Correct -> "regions=${a.regions}"
            is Action.Approve -> "bible=${a.bible.name} v${a.bible.version}"
            is Action.NewCharacter -> "draft=${a.bible.name}"
            else -> ""
        })
        when (val a = turn.action) {
            is Action.Draw -> { add(Msg(false, turn.text)); draw(a.spec) }
            is Action.Correct -> { add(Msg(false, turn.text)); correct(a.regions, side) }
            is Action.NewCharacter -> { Bibles.get(c).put(a.bible.copy(projectId = a.bible.projectId ?: lastProject)); add(Msg(false, turn.text)) }
            is Action.Approve -> { Bibles.get(c).put(a.bible.copy(projectId = a.bible.projectId ?: lastProject)); add(Msg(false, turn.text)); a.drawNow?.let { draw(it) } }
            is Action.Ctl -> {
                if (!LivePainter.active && a.control != Control.CANCEL) {
                    // ماكو رسم شغال: «كمل» يعني استكمال رسمة توقفت بالنص (إذا موجودة)
                    val job = if (a.control == Control.RESUME) lastProject?.let { LivePainter.resumeJob(c, it) } else null
                    if (job != null) { add(Msg(false, "ألكى رسمة «${job.title}» واكفة بالنص. أفتحها وأكمل من آخر ضربة (اضغط استكمال بالشريط).")); LivePaintStarter.start(c, job) }
                    else add(Msg(false, "هسه ماكو رسم شغال."))
                } else {
                    when (a.control) { Control.PAUSE -> LivePainter.pause(); Control.RESUME -> LivePainter.resume(); Control.UNDO -> LivePainter.undo(); Control.CANCEL -> LivePainter.cancel() }
                    add(Msg(false, turn.text))
                }
            }
            is Action.Produce -> {
                add(Msg(false, turn.text))
                com.mersam.android.prod.ProductionManager.get(c).send(a.text)
            }
            is Action.Propose -> add(Msg(false, turn.text))
            Action.None -> add(Msg(false, smallTalk(text, turn.text)))
        }
    }

    /** سوالف: إذا المستخدم شغل مزود خارجي نسأله، وإلا جواب شخبط المحلي (المعرفة من الكتب). */
    private fun smallTalk(text: String, local: String): String {
        val ps = com.mersam.android.ai.ProviderStore.get(c)
        if (!ps.canChat()) return local
        return runCatching {
            val hist = _chat.value.takeLast(10).map { com.mersam.android.prod.ChatMsg(it.fromUser, it.text) }
            ps.chatAs(Persona.system(com.shakhbat.knowledge.ArtKnowledge.search(text, 3).joinToString("\n") { it.ar() }), text, hist)
        }.getOrElse { local + "\n(المزود ما جاوب، فجاوبتك من معرفتي المحلية.)" }
    }

    fun draw(spec: ArtSpec) {
        val origin = if (key == "harrikha") "harrikha" else "studio"
        LivePaintStarter.forArt(c, spec, origin)
        LivePainter.pending?.let { _ -> watchProject() }
    }

    /** نعرف المشروع الجديد من الرسام لما يبدأ (حتى «صلح العين» بعدين يروح لنفس المشروع). */
    private fun watchProject() {
        scope.launch {
            val before = LivePainter.lastProject
            repeat(300) {
                val now = LivePainter.lastProject
                if (now != null && now != before) { lastProject = now; save(); return@launch }
                kotlinx.coroutines.delay(200)
            }
        }
    }

    private fun correct(regions: Set<String>, side: LivePainter.Side?) {
        val s = side ?: run { add(Msg(false, "ما لكيت الرسمة السابقة محفوظة؛ ارسمها من جديد.")); return }
        val pid = lastProject ?: return
        val newSpec = artist.last ?: s.specJson?.let { runCatching { ArtSpecJson.parse(it) }.getOrNull() }
            ?: run { add(Msg(false, "ما أعرف مواصفات الرسمة السابقة، فما أكدر أصحح جزء بس.")); return }
        val newDoc = Painter.doc(newSpec, s.doc.width, s.doc.height, s.doc.taskId, s.doc.documentId)
        val fix = Correction.fromNew(s.doc, newDoc, regions) ?: Correction.ops(s.doc, regions)
        if (fix.ops.isEmpty()) { add(Msg(false, "الجزء الي طلبته مو موجود بهاي الرسمة.")); return }
        val full = Correction.merged(s.doc, newDoc, regions)
        LivePaintStarter.start(c, LivePainter.Pending(fix, s.title, s.kind, "correction", pid, specJson = ArtSpecJson.write(newSpec),
            workId = s.workId, layers = LivePainter.layersOf(s), fullDoc = full))
    }

    fun clear() { _chat.value = emptyList(); artist.restore(null, null, null); save() }

    private fun add(m: Msg) { _chat.value = (_chat.value + m).takeLast(200) }

    @Synchronized private fun save() = runCatching {
        val tmp = File(file.path + ".tmp")
        tmp.writeText(Json.write(mapOf(
            "chat" to _chat.value.map { mapOf("u" to it.fromUser, "t" to it.text, "at" to it.time) },
            "last" to artist.last?.let { ArtSpecJson.write(it) }, "pending" to artist.pending?.let { ArtSpecJson.write(it) },
            "draft" to artist.draft?.toJson(), "project" to lastProject,
        )))
        tmp.renameTo(file)
    }

    @Suppress("UNCHECKED_CAST")
    private fun load() = runCatching {
        if (!file.isFile) return@runCatching
        val o = JObj(Json.parse(file.readText()) as Map<String, Any?>)
        _chat.value = o.objs("chat").map { Msg(it.bool("u"), it.str("t"), it.num("at").toLong()) }
        fun spec(k: String) = o.strOrNull(k)?.let { runCatching { ArtSpecJson.parse(it) }.getOrNull() }
        artist.restore(spec("pending"), o.strOrNull("draft")?.let { runCatching { Bible.parse(it) }.getOrNull() }, spec("last"))
        lastProject = o.strOrNull("project")
    }

    companion object {
        private val all = HashMap<String, ArtistSession>()
        fun get(c: Context, key: String = "studio"): ArtistSession = synchronized(all) { all.getOrPut(key) { ArtistSession(c.applicationContext, key) } }
    }
}

/** ملفات هوية الشخصيات (Character Bible): كل ملف JSON ببصمة تكشف التلف. */
class Bibles private constructor(c: Context) {
    private val dir = File(c.filesDir, "shakhbat/bibles").also { it.mkdirs() }
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    fun all(): List<Bible> = dir.listFiles { f -> f.extension == "json" }.orEmpty()
        .mapNotNull { runCatching { Bible.parse(it.readText()) }.getOrNull() }.sortedByDescending { it.updatedAt }

    fun get(id: String): Bible? = File(dir, "$id.json").takeIf { it.isFile }?.let { runCatching { Bible.parse(it.readText()) }.getOrNull() }

    @Synchronized fun put(b: Bible) {
        val f = File(dir, "${b.id}.json"); val tmp = File(dir, "${b.id}.tmp")
        tmp.writeText(b.toJson()); tmp.renameTo(f); _version.value++
    }

    @Synchronized fun delete(id: String) { File(dir, "$id.json").delete(); _version.value++ }

    companion object {
        @Volatile private var inst: Bibles? = null
        fun get(c: Context) = inst ?: synchronized(this) { inst ?: Bibles(c.applicationContext).also { inst = it } }
    }
}

/** شخصية شخبط للمزود الخارجي (للسوالف فقط). */
object Persona {
    fun system(knowledge: String) = """أنت «شخبط»: شخصية فنان رقمي افتراضية عمرها 20 سنة داخل تطبيق رسم وتحريك. تحچي باللهجة العراقية الطبيعية، مرح بالسوالف وجدي ودقيق بالشغل.
لست إنساناً حقيقياً ولا تدعي خبرة بشرية. جاوب باختصار. لا تخترع أدوات غير موجودة. إذا المستخدم طلب رسم، كله يكتب «ارسم ...» حتى ينفذ محرك الرسم؛ أنت لا ترسم بالنص.
معرفة من الكتب (استشهد بالصفحة إذا استعملتها):
$knowledge"""
}
