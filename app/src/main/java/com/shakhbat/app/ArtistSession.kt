package com.shakhbat.app

import android.content.Context
import com.mersam.util.JObj
import com.mersam.util.Json
import com.shakhbat.agent.AgentProtocol
import com.shakhbat.agent.ArtistAgent
import com.shakhbat.agent.Brain
import com.shakhbat.agent.Sketchbook
import com.mersam.android.ai.ProviderStore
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
import com.shakhbat.team.TeamClient
import com.shakhbat.team.TeamPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * جلسة محادثة ويا شخبط (الفنان الوكيل). «الاستوديو» و«حَرِّكها» كل واحد إله جلسة ودفتر مستقل.
 * كل رسالة تروح لعقل الفنان ([ArtistAgent]) ويا حالة اللوحة: هو يقرر يحچي، يسأل، يرسم، يعدل جزء، يرجّع، أو يحرك.
 * ماكو رسومات جاهزة ولا تسلسل ثابت: أوامر الرسم يكتبها النموذج، ويتحقق منها البروتوكول، وينفذها المحرك ضربة ضربة.
 * إذا ماكو نموذج متصل، شخبط يكول بصراحة إنه يحتاج اتصال، وما يرسم رسمة محفوظة بداله.
 */
class ArtistSession private constructor(private val c: Context, val key: String) {
    data class Msg(val fromUser: Boolean, val text: String, val time: Long = System.currentTimeMillis(), val workId: String? = null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    /** العقل القديم: بس لكلمات التحكم السريعة بالرسم الجاري (وكف/كمل/تراجع/الغي). */
    private val artist = Artist()
    private val agent = ArtistAgent(Brain { system, msgs, image ->
        // فريق الوكلاء جهّز أوامر هذا الدور مسبقاً (المخطط ← المخرج الفني ← ... ← الرسام ← الناقد)
        teamPreloaded?.let { teamPreloaded = null; return@Brain it }
        // باقي أدوار نفس الطلب (تكملة، تصحيح رفض المحرك) تروح لرسام الفريق نفسه
        if (teamActive && image == null) teamContinue(system, msgs)?.let { return@Brain it }
        _live.value = ""
        val (text, sent) = ProviderStore.get(c).agentTurn(system, msgs, image, drawing = drawingTurn, onDelta = { partial ->
            // الرد دا ينكتب: نعرض كلام شخبط أول بأول، وكم ضربة جهزت لحد هسه
            val (say, acts) = com.shakhbat.agent.AgentProtocol.preview(partial)
            _live.value = buildString {
                append(say.ifBlank { "…" })
                if (acts > 0) append("\n✏️ جهزت $acts ضربة لحد هسه…")
            }
        })
        _live.value = ""
        if (image != null) imageSent = sent
        text
    }, if (key == "harrikha") ArtistAgent.Mode.ANIMATE else ArtistAgent.Mode.STUDIO)
    @Volatile private var imageSent = false
    /** أوامر رسم جاهزة من فريق الوكلاء للدور الجاي (تمر بنفس التحقق والتنفيذ بالمحرك). */
    @Volatile private var teamPreloaded: String? = null
    /** الطلب الحالي يشتغل عليه فريق الوكلاء. */
    @Volatile private var teamActive = false
    @Volatile private var teamCancel = false
    @Volatile private var teamRunning = false
    /** الدور الحالي رسم؟ (يروح للمزود السريع إذا موجود، والسوالف لسيرفرك) */
    @Volatile private var drawingTurn = false
    private val file = File(c.filesDir, "shakhbat/chat_$key.json").also { it.parentFile?.mkdirs() }
    private val bookFile = File(c.filesDir, "shakhbat/agent_$key.json")

    private val _chat = MutableStateFlow<List<Msg>>(emptyList())
    val chat: StateFlow<List<Msg>> = _chat
    private val _thinking = MutableStateFlow(false)
    val thinking: StateFlow<Boolean> = _thinking
    /** رد شخبط وهو دا ينكتب (من سيرفرك المتدفق)؛ فارغ إذا ماكو. */
    private val _live = MutableStateFlow("")
    val live: StateFlow<String> = _live
    /** سجل تنفيذ مختصر (شنو رسم فعلاً بكل دور). */
    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log: StateFlow<List<String>> = _log
    /** صورة مرجعية رفعها المستخدم للرسالة الجاية (تنرسل للنموذج ويا الرسالة فقط). */
    private val _ref = MutableStateFlow<ByteArray?>(null)
    val ref: StateFlow<ByteArray?> = _ref

    /** دفتر اللوحة الحالية ومشروعها. */
    private var book = Sketchbook()
    @Volatile var lastProject: String? = null
        private set

    private val queue = kotlinx.coroutines.sync.Mutex()

    init { load() }

    val pendingSpec: ArtSpec? get() = null
    val draftBible: Bible? get() = null

    fun attach(png: ByteArray?) { _ref.value = png }

    fun send(text: String) {
        val t = text.trim(); if (t.isEmpty()) return
        add(Msg(true, t))
        // إلغاء مهمة فريق الوكلاء وهي شغالة على السيرفر
        if (teamRunning && Regex("^(الغي|إلغ|الغ|بطل|وكف|كافي|stop|cancel)").containsMatchIn(t)) {
            teamCancel = true; add(Msg(false, "دا ألغي مهمة الفريق على السيرفر…")); save(); return
        }
        // تحكم سريع بالرسم الجاري بدون ما ننتظر النموذج
        if (LivePainter.active) {
            val a = artist.respond(t, emptyList(), hasDrawing = true, newId = { "x" }).action
            if (a is Action.Ctl) {
                when (a.control) { Control.PAUSE -> LivePainter.pause(); Control.RESUME -> LivePainter.resume(); Control.UNDO -> LivePainter.undo(); Control.CANCEL -> LivePainter.cancel() }
                add(Msg(false, when (a.control) { Control.PAUSE -> "وكفت. كلي «كمل» وأكمل من نفس الضربة."; Control.RESUME -> "رجعت أرسم."; Control.UNDO -> "رجعت آخر ضربة."; Control.CANCEL -> "لغيت. الي انرسم محفوظ." }))
                save(); return
            }
        }
        // أوامر التحريك بالعظام/إطار بإطار للشخصيات المعروفة (بندق، لوز) أو القطرات: نعرض الخطة ونفتح استوديو العظام
        val plan = com.shakhbat.rig.MotionCommand.plan(t)
        if (plan != null && (com.shakhbat.rig.Cast.byName(t) != null || plan.method == com.shakhbat.rig.Method.FBF)) {
            com.shakhbat.rigui.RigInbox.pending = t
            add(Msg(false, plan.summaryAr() + "\n\nجهزت الخطة باستوديو العظام. افتحه، راجع الخطة، ووافق حتى أنفذها.", workId = "rig"))
            save(); return
        }
        val image = _ref.value; _ref.value = null
        launchTurn(t, image)
    }

    /**
     * رسم جاهز من مهمة فريق انطلبت من بوت تيليجرام (/team): الأوامر تنجلب من السيرفر وتمر بنفس التحقق
     * والتنفيذ بالمحرك ضربة ضربة، وتكملات نفس الطلب تروح لرسام الفريق.
     */
    fun sendTeamJob(jobId: String, text: String) {
        val tc = ProviderStore.get(c).teamClient() ?: return
        scope.launch {
            val r = runCatching { TeamClient.parse(tc.status(jobId)) }.getOrElse {
                add(Msg(false, "ما گدرت أجيب مهمة الفريق من السيرفر (${it.message})")); save(); return@launch
            }
            val dj = r.drawingJson ?: run { add(Msg(false, "مهمة الفريق ما بيها رسم.")); save(); return@launch }
            add(Msg(true, "🤝 من تيليجرام: $text"))
            add(Msg(false, "🤝 الفريق: " + r.steps.joinToString(" · ") { (if (it.ok) "✓" else "✗") + TeamPrefs.ar(it.agent) }, workId = "team"))
            launchTurn(text, null, dj)
        }
    }

    private fun launchTurn(t: String, image: ByteArray?, pre: String? = null) {
        scope.launch {
            queue.lock()
            _thinking.value = true
            AgentWork.begin(c, "شخبط يفكر بطلبك…")
            try { handle(t, image, pre) } catch (e: Throwable) {
                com.mersam.android.diag.ErrorCenter.report("شخبط", "فشل تنفيذ الطلب", e)
                val m = com.mersam.android.diag.ErrorCenter.mask(e.message ?: e.javaClass.simpleName)
                add(Msg(false, if ("429" in m) "المزود وصل حد الطلبات (المزودات المجانية البلا مفتاح حدها قليل كلش). انتظر شوية وعيد، أو أضف مفتاحك من «النماذج والاتصال» (OpenRouter عنده نماذج مجانية بحد أعلى). الرسمة والمحادثة محفوظة."
                    else "صار خطأ: $m. الرسمة والمحادثة محفوظة؛ عيد الطلب أو كلي «كمل»."))
            } finally { teamActive = false; teamPreloaded = null; _thinking.value = false; _live.value = ""; save(); queue.unlock()
                AgentWork.end(c, _chat.value.lastOrNull { !it.fromUser }?.text)
                android.util.Log.i("MERSAM", "agent idle key=$key") }
        }
    }

    /** [pre]: أوامر رسم جاهزة من مهمة فريق (من البوت)؛ تمر بنفس التحقق والتنفيذ. */
    private suspend fun handle(text: String, image: ByteArray?, pre: String? = null) {
        val ps = com.mersam.android.ai.ProviderStore.get(c)
        if (pre == null && !ps.canAgent()) {
            add(Msg(false, "حتى أفكر وأرسم أحتاج اتصال بنموذج ذكاء اصطناعي، وهسه ماكو اتصال مفعّل. فعّله من «النماذج والاتصال» (أكو مزود مجاني بدون مفتاح). ما راح أرسم رسمة جاهزة بداله."))
            return
        }
        // الموجّه: السوالف والأسئلة العامة تروح لوكيل السوالف السريع؛ الرسم والتعديل والصور لوكيل الرسام
        if (pre == null && Router.route(text, image != null, key) == Router.Route.CHAT) {
            val hist = _chat.value.takeLast(7).dropLast(1).map { (if (it.fromUser) "user" else "assistant") to it.text.take(600) }
            val reply = ps.quickChat(Persona.quick(), hist + ("user" to text)) { partial -> _live.value = partial }
            add(Msg(false, reply.trim().ifBlank { "…" }))
            return
        }
        // إذا الرسم الي قبله بعده شغال، ننتظره يخلص حتى ما يتضاربون على اللوحة
        kotlinx.coroutines.withTimeoutOrNull(600_000) { while (LivePainter.active || LivePainter.pending != null) kotlinx.coroutines.delay(300) }
        val knowledge = buildString {
            append(com.shakhbat.data.StyleBibles.get(c).promptAr())
            Bibles.get(c).all().filter { b -> b.name.length > 1 && text.contains(b.name) }.take(2).forEach { append("ملف الشخصية «${it.name}» (التزم بيه):\n").append(it.summaryAr()).append('\n') }
            com.shakhbat.knowledge.ArtKnowledge.search(text, 2).forEach { append(it.ar()).append('\n') }
        }
        // فريق الوكلاء على سيرفرك: المشرف يختار الوكلاء المناسبين ويرجع أوامر رسم بنفس بروتوكول المحرك
        teamActive = false; teamPreloaded = null
        if (pre != null) { teamPreloaded = pre; teamActive = true }
        else if (image == null && TeamPrefs.enabled(c)) {
            val done = runTeam(text, knowledge)
            if (done) return
        }
        var userMsg = text
        var img = image
        if (image != null) imageSent = false
        for (round in 0 until 7) {
            val history = _chat.value.dropLast(if (round == 0) 1 else 0).takeLast(12).map { (if (it.fromUser) "user" else "assistant") to it.text }
            // الموجّه قرر إنه شغل رسم (السوالف راحت لوكيل السوالف)، فيروح للرسام الذكي (بندق) أول وسيرفرك احتياط
            drawingTurn = true
            val res = agent.respond(book, history, userMsg, img, knowledge)
            if (image != null && round == 0) android.util.Log.i("MERSAM", "agent image sent=$imageSent")
            if (img != null && round == 0 && image != null && !imageSent) add(Msg(false, "(الصورة ما انرسلت: النموذج المتصل ما يدعم الصور. فعّل نموذج «فهم الصور» إذا تريدني أشوفها.)"))
            val t = res.turn
            android.util.Log.i("MERSAM", "agent round=$round acts=${t.acts.size} rejected=${t.rejected.size} next=${t.next} new=${t.newCanvas} doc=${res.doc?.ops?.size} problems=${res.problems.size}")
            if (t.acts.isEmpty() && t.rejected.isNotEmpty()) android.util.Log.i("MERSAM", "agent unreadable why=${t.rejected.first().take(100)} raw=${com.mersam.android.diag.ErrorCenter.mask(res.raw).replace('\n', ' ').take(400)}")
            val src = ProviderStore.get(c).lastSources.also { ProviderStore.get(c).lastSources = "" }
            if (t.say.isNotBlank()) add(Msg(false, if (src.isNotBlank()) t.say + "\n\n" + src else t.say))
            if (t.rejected.isNotEmpty()) addLog("انرفض ${t.rejected.size} فعل: ${t.rejected.first()}")
            val doc = res.doc
            if (doc == null) {
                if (res.problems.isNotEmpty()) add(Msg(false, "المحرك رفض أوامر الرسم (${res.problems.first().ar}). ما رسمت شي حتى ما أخرب اللوحة."))
                save(); return
            }
            if (t.newCanvas) lastProject = null
            saveBook()
            val r = execute(doc, text) ?: run { add(Msg(false, "الرسم ما خلص بالوقت المتوقع. الي انرسم محفوظ؛ كلي «كمل» أكمل.")); return }
            saveBook()
            val sum = "نُفذ ${r.done - r.failed} من ${r.total} أمر" + (if (r.failed > 0) "، المحرك رفض ${r.failed}" else "") + " (${r.state})"
            addLog(sum)
            if (r.state != "DONE") { add(Msg(false, if (r.state == "CANCELLED") "وكفت الرسم. الي انرسم محفوظ." else "الرسم ما كمل: $sum")); return }
            if (t.next == "wait" || round == 6) return
            // دور تلقائي: الوكيل يكمل أو يراجع
            val canLook = t.next == "look" && snapshotAllowed(c)
            img = if (canLook) LivePainter.lastPng else null
            userMsg = "(رسالة من التطبيق، مو من المستخدم) خلص تنفيذ دورك: $sum." +
                (if (t.truncated) " ردك انقطع بسبب حد الطول؛ نفذت الأفعال الكاملة لحد آخر واحد (${t.acts.lastOrNull()?.let { AgentProtocol.actJson(it)["t"] } ?: "-"}). كمل الباقي من بعده: use للجزء الي انقطع، ورد أقصر." else "") +
                (r.review?.let { " فحص تلقائي للرسمة: $it." } ?: "") +
                if (t.next == "look") (if (canLook) " هاي لقطة اللوحة الحالية: راجعها ويا الطلب وصحح بس الي يحتاج." else " اللقطة ما انرسلت لأن المستخدم ما فعّل إرسال لقطة اللوحة؛ اعتمد على وصف اللوحة.") else " كمل الخطوة الجاية."
        }
    }

    private fun teamRequest(text: String, history: List<Pair<String, String>>, taskType: String, knowledge: String): Map<String, Any?> {
        val mode = if (key == "harrikha") ArtistAgent.Mode.ANIMATE else ArtistAgent.Mode.STUDIO
        val bible = Bibles.get(c).all().firstOrNull { b -> b.name.length > 1 && text.contains(b.name) }
        return mapOf(
            "message" to text.take(11000), "task_type" to taskType, "mode" to if (mode == ArtistAgent.Mode.ANIMATE) "animate" else "studio",
            "history" to history.takeLast(10).map { listOf(it.first, it.second.take(1800)) },
            "project_context" to mapOf("canvas" to book.describe().take(4000), "project" to lastProject),
            "knowledge" to knowledge.take(3500), "drawing_system" to ArtistAgent.systemPrompt(mode),
            "character_bible" to (bible?.let { mapOf("name" to it.name, "summary" to it.summaryAr()) } ?: emptyMap<String, Any?>()),
            "source" to "app",
            // ذاكرة المشروع ودليل الأسلوب من مختبر المتخصصين (الوكلاء يقرون ملخصهم بس)
            "project_id" to com.shakhbat.team.TeamPrefs.project(c), "style" to com.shakhbat.team.TeamPrefs.style(c),
        )
    }

    /**
     * يشغّل فريق الوكلاء. يرجع true إذا الطلب خلص (رد بدون رسم: قصة، بحث، كود...)، وfalse إذا لازم نكمل بالرسم
     * (أوامر الفريق تنتظر بـteamPreloaded وتمر بنفس التحقق والتنفيذ ضربة ضربة) أو إذا الفريق ما اشتغل (نكمل بالعقل المباشر).
     */
    private fun runTeam(text: String, knowledge: String): Boolean {
        val tc = ProviderStore.get(c).teamClient() ?: return false
        val hist = _chat.value.dropLast(1).takeLast(10).map { (if (it.fromUser) "user" else "assistant") to it.text }
        val lines = LinkedHashMap<String, String>()
        fun show(extra: String = "") {
            _live.value = "🤝 فريق الوكلاء يشتغل:\n" + lines.values.joinToString("\n") + (if (extra.isNotBlank()) "\n$extra" else "")
            AgentWork.update(c, lines.values.lastOrNull() ?: "فريق الوكلاء يشتغل…")
        }
        teamRunning = true; teamCancel = false
        try {
            show("…المشرف يقرأ الطلب")
            TeamPrefs.meetingStart(text)
            val r = tc.run(teamRequest(text, hist, "auto", knowledge), cancelled = { teamCancel }) { e ->
                val a = e.agent
                when (e.type) {
                    "plan" -> lines["_plan"] = "📋 الخطة: " + e.o.list("stages").joinToString(" ← ") { st -> (st as? List<*>)?.joinToString("+") { TeamPrefs.ar(it.toString()) } ?: "" }
                    "agent_start" -> if (a != null) lines[a] = "⏳ ${TeamPrefs.ar(a)}…"
                    "agent_done" -> if (a != null) lines[a] = (if (e.o.bool("ok")) "✓ " else "✗ ") + TeamPrefs.ar(a) + " (${e.o.num("ms").toLong() / 1000} ث)" +
                        e.o.str("summary").take(70).let { if (it.isBlank()) "" else ": $it" }
                    "revise" -> lines["_rev"] = "↺ الرسام يعيد: " + e.o.str("reason").take(90)
                    "character_saved" -> lines["_ch"] = "💾 انحفظ ملف الشخصية «${e.o.str("name")}» (نسخة ${e.o.int("version")})"
                    "agent_progress" -> lines["drawing"] = "✏️ الرسام جهز ${e.o.int("acts")} ضربة…"
                    "chat" -> TeamPrefs.meetingSay(e.o.str("agent"), e.o.str("name_ar", TeamPrefs.ar(e.o.str("agent"))), e.o.str("text"))
                }
                show()
            }
            val names = r.steps.joinToString(" · ") { (if (it.ok) "✓" else "✗") + TeamPrefs.ar(it.agent) }
            addLog("فريق الوكلاء (${r.kind}، ${r.ms / 1000} ث): $names")
            android.util.Log.i("MERSAM", "team result key=$key kind=${r.kind} status=${r.status} ms=${r.ms} agents=${r.steps.joinToString(",") { it.agent + (if (it.ok) "+" else "-") }} drawing=${r.drawingJson != null}")
            TeamPrefs.remember(c, r)
            TeamPrefs.meetingEnd(c, r.meeting)
            val dj = r.drawingJson
            if (dj != null) {
                // الكلام يطلع من دور الرسم نفسه؛ هنا نعرض شغل الفريق والملاحظات
                val say = runCatching { com.shakhbat.agent.AgentProtocol.parse(dj).say }.getOrDefault("")
                val extra = r.reply.removePrefix(say).trim()
                add(Msg(false, "🤝 الفريق: $names" + (if (extra.isNotBlank()) "\n\n$extra" else ""), workId = "team"))
                teamPreloaded = dj; teamActive = true
                return false
            }
            add(Msg(false, r.reply.ifBlank { "الفريق خلص بدون رد." } + "\n\n🤝 $names", workId = "team"))
            return true
        } catch (e: TeamClient.TeamError) {
            if (teamCancel) { add(Msg(false, "انلغت مهمة الفريق.")); return true }
            com.mersam.android.diag.ErrorCenter.report("فريق الوكلاء", "الفريق ما اشتغل، كملت بالعقل المباشر", e, com.mersam.android.diag.ErrorCenter.Severity.WARNING)
            addLog("فريق الوكلاء ما اشتغل: ${e.message}")
            android.util.Log.i("MERSAM", "team failed key=$key why=${e.message?.take(120)}")
            return false
        } finally { teamRunning = false; _live.value = ""; if (TeamPrefs.meetingLive.value) TeamPrefs.meetingEnd(c, null) }
    }

    /** تكملة أو تصحيح بنفس الطلب: رسام الفريق بس (المشرف يشغّل «continue»)، ويا رسائل الدور كاملة. */
    private fun teamContinue(system: String, msgs: List<Pair<String, String>>): String? {
        val tc = ProviderStore.get(c).teamClient() ?: return null
        return runCatching {
            _live.value = "🤝 رسام الفريق يكمل…"
            val req = teamRequest(msgs.last().second, msgs.dropLast(1), "continue", "") + mapOf("drawing_system" to system)
            tc.run(req, cancelled = { teamCancel }) { e -> if (e.type == "agent_progress") _live.value = "🤝 رسام الفريق جهز ${e.o.int("acts")} ضربة…" }.drawingJson
        }.onFailure { addLog("رسام الفريق ما رد بالتكملة (${it.message}); كملت بالعقل المباشر") }.getOrNull().also { _live.value = "" }
    }

    /** ينفذ مستند الدور باللوحة (نفس المشروع أو مشروع جديد) وينتظر النتيجة الحقيقية. */
    private suspend fun execute(doc: com.shakhbat.dcp.Doc, request: String): LivePainter.Result? {
        val before = LivePainter.runs
        val pid = lastProject
        val layers = pid?.let { LivePainter.loadSide(c, it) }?.let { LivePainter.layersOf(it) } ?: emptyMap()
        val title = request.lineSequence().first().take(28).ifBlank { "رسمة" }
        val kind = if (key == "harrikha") "animation" else "drawing"
        android.util.Log.i("MERSAM", "agent exec key=$key project=$pid knownLayers=${layers.size} ops=${doc.ops.size} newLayers=${doc.ops.count { it is com.shakhbat.dcp.Op.NewLayer }} clears=${doc.ops.count { it is com.shakhbat.dcp.Op.ClearLayer }} frames=${doc.ops.count { it is com.shakhbat.dcp.Op.Frame }} parts=${book.parts.keys}")
        if (!AgentWork.appVisible) {
            android.util.Log.i("MERSAM", "agent exec waits: app in background")
            AgentWork.readyToDraw(c, title)
            kotlinx.coroutines.withTimeoutOrNull(3 * 3_600_000L) { while (!AgentWork.appVisible) kotlinx.coroutines.delay(500) } ?: return null
            kotlinx.coroutines.delay(800)
            AgentWork.update(c, "شخبط يرسم «$title»…")
        }
        LivePaintStarter.start(c, LivePainter.Pending(doc, title, kind, if (key == "harrikha") "harrikha" else "studio", pid, layers = layers, agent = true))
        kotlinx.coroutines.withTimeoutOrNull(900_000) { while (LivePainter.runs == before) kotlinx.coroutines.delay(250) } ?: return null
        val r = LivePainter.lastResult
        r?.projectId?.let { lastProject = it }
        android.util.Log.i("MERSAM", "agent result key=$key project=${r?.projectId} state=${r?.state} done=${r?.done}/${r?.total} failed=${r?.failed}")
        return r
    }

    fun clear() { _chat.value = emptyList(); _log.value = emptyList(); book = Sketchbook(); lastProject = null; save(); saveBook() }

    private fun add(m: Msg) { _chat.value = (_chat.value + m).takeLast(200) }
    private fun addLog(s: String) { _log.value = (_log.value + s).takeLast(30) }

    @Synchronized private fun saveBook() = runCatching {
        val tmp = File(bookFile.path + ".tmp")
        tmp.writeText(Json.write(mapOf("project" to lastProject, "book" to book.toJson())))
        tmp.renameTo(bookFile)
    }

    @Synchronized private fun save() = runCatching {
        val tmp = File(file.path + ".tmp")
        tmp.writeText(Json.write(mapOf(
            "chat" to _chat.value.map { mapOf("u" to it.fromUser, "t" to it.text, "at" to it.time) },
            "log" to _log.value,
        )))
        tmp.renameTo(file)
    }

    @Suppress("UNCHECKED_CAST")
    private fun load() {
        runCatching {
            if (!file.isFile) return@runCatching
            val o = JObj(Json.parse(file.readText()) as Map<String, Any?>)
            _chat.value = o.objs("chat").map { Msg(it.bool("u"), it.str("t"), it.num("at").toLong()) }
            _log.value = o.list("log").map { it.toString() }
        }
        runCatching {
            if (!bookFile.isFile) return@runCatching
            val o = JObj(Json.parse(bookFile.readText()) as Map<String, Any?>)
            book = Sketchbook.parse(o.str("book"))
            // المشروع لازم يكون بعده موجود (ممكن المستخدم مسحه)، وإلا نبدأ لوحة جديدة
            lastProject = o.strOrNull("project")?.takeIf { LivePainter.sideFile(c, it).isFile }
            if (lastProject == null) book = Sketchbook()
        }
    }

    companion object {
        private val all = HashMap<String, ArtistSession>()
        fun get(c: Context, key: String = "studio"): ArtistSession = synchronized(all) { AgentWork.init(c); all.getOrPut(key) { ArtistSession(c.applicationContext, key) } }
        /** الجلسة الي ترسم على هذا المشروع (لشريط المحادثة داخل اللوحة). */
        fun forProject(pid: String): ArtistSession? = synchronized(all) { all.values.firstOrNull { it.lastProject == pid } }

        private fun prefs(c: Context) = c.getSharedPreferences("shakhbat_agent", Context.MODE_PRIVATE)
        /** إرسال لقطة اللوحة للنموذج حتى يراجع رسمه: مطفي افتراضياً، والمستخدم يقرر. */
        fun snapshotAllowed(c: Context) = prefs(c).getBoolean("send_snapshot", false)
        fun setSnapshotAllowed(c: Context, v: Boolean) = prefs(c).edit().putBoolean("send_snapshot", v).apply()
    }
}

/** ملفات هوية الشخصيات (Character Bible): كل ملف JSON ببصمة تكشف التلف. */
class Bibles private constructor(c: Context) {
    private val dir = File(c.filesDir, "shakhbat/bibles").also { it.mkdirs() }

    init {
        // بطلب المستخدم: شخصيات أدومي ومكاري تنشال من الاستوديو. ما نحذفها نهائياً (ملفات المستخدم): تنتقل لمجلد نسخة احتياطية مخفي.
        val gone = Regex("أدومي|ادومي|آدومي|مكاري|adomi|makari", RegexOption.IGNORE_CASE)
        val bak = File(c.filesDir, "shakhbat/bibles_removed")
        dir.listFiles { f -> f.extension == "json" }.orEmpty().forEach { f ->
            val name = runCatching { Bible.parse(f.readText()).spec.let { it.nameAr + " " + it.nameEn + " " + it.id } }.getOrNull() ?: ""
            if (gone.containsMatchIn(name) || gone.containsMatchIn(f.nameWithoutExtension)) { bak.mkdirs(); f.renameTo(File(bak, f.name)) }
        }
    }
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
/**
 * الموجّه بين الوكلاء: سريع وبالجهاز (بلا نموذج). الافتراضي هو الرسام؛ وكيل السوالف ياخذ بس
 * الكلام الواضح إنه سوالف (تحية، شكر، سؤال عام قصير) وما بيه أي طلب أو شي للوحة.
 */
object Router {
    enum class Route { CHAT, ARTIST }
    /** بدايات كلمات الطلب (تنطابق ويا بداية الكلمة، بعد ما نشيل و/ف/ب/ال، حتى «شلونك» ما تنحسب «لون»). */
    private val request = listOf("أريد", "اريد", "أبي", "ابي", "ابغى", "بدي", "عايز", "حاب", "سوي", "سوّ", "سوو", "اعمل", "إعمل", "خلي", "خلّي",
        "ممكن", "تكدر", "تگدر", "ارسم", "أرسم", "ارسملي", "لوّن", "ضيف", "زيد", "كبّر", "كبر", "صغّر", "صغر", "غيّر", "امسح",
        "شيل", "حرك", "حرّك", "ابدأ", "ابدا", "بلش", "كمل", "كمّل", "وكف", "تراجع", "الغي", "لوحة", "لوحت", "رسمة", "رسمت", "طبقة", "فريم",
        "اسكتش", "سكتش")
    /** كلمات عامة: طلب إذا الجملة مو سؤال («لون أزرق للسما» طلب، «شنو أحسن لون؟» سؤال). */
    private val weak = listOf("رسم", "لون", "غير", "حركة", "حلقة", "مشهد", "قصة", "خطة", "شخصية", "صورة")
    private val question = Regex("^(شنو|شلون|ليش|منو|وين|شكد|متى|هل|كيف|ما هو|ما هي|ماذا|لماذا)|[؟?]\\s*$")
    private fun words(t: String) = t.split(Regex("[^\\p{L}\\p{M}]+")).filter { it.isNotBlank() }.map { w ->
        var x = w; if (x.length > 3 && (x[0] == 'و' || x[0] == 'ف')) x = x.drop(1); if (x.length > 4 && x.startsWith("ال")) x = x.drop(2); x }
    private fun hasRequest(t: String): Boolean {
        val ws = words(t)
        if (ws.any { w -> request.any { r -> w.startsWith(r) } }) return true
        return !question.containsMatchIn(t.trim()) && ws.any { w -> weak.any { r -> w.startsWith(r) } }
    }
    private val smallTalk = Regex("^(هلا|هلو|هاي|مرحبا|مرحباً|السلام|سلام|شلونك|شلونكم|شخبارك|كيفك|صباح|مساء|شكرا|شكراً|مشكور|تسلم|يسلمو|منو انت|منو أنت|شنو اسمك|شسمك|باي|تصبح|اوك|أوك|تمام|زين|شنو|شلون|ليش|منو|وين|شكد|متى|هل)")
    fun route(text: String, hasImage: Boolean, sessionKey: String): Route {
        val t = text.trim()
        if (hasImage || sessionKey == "harrikha") return Route.ARTIST
        if (hasRequest(t)) return Route.ARTIST
        return if (t.length <= 160 && smallTalk.containsMatchIn(t)) Route.CHAT else Route.ARTIST
    }
}

object Persona {
    fun quick() = "أنت «شخبط»، فنان رقمي مرح داخل تطبيق رسم وتحريك. تحچي عراقي طبيعي وباختصار (جملة لثلاث جمل). " +
        "لا تدّعي إنك رسمت شي بهذا الرد؛ إذا المستخدم يريد رسم، كله يكتب «ارسم …» وأنت ترسمها باللوحة."
    fun system(knowledge: String) = """أنت «شخبط»: شخصية فنان رقمي افتراضية عمرها 20 سنة داخل تطبيق رسم وتحريك. تحچي باللهجة العراقية الطبيعية، مرح بالسوالف وجدي ودقيق بالشغل.
لست إنساناً حقيقياً ولا تدعي خبرة بشرية. جاوب باختصار. لا تخترع أدوات غير موجودة. إذا المستخدم طلب رسم، كله يكتب «ارسم ...» حتى ينفذ محرك الرسم؛ أنت لا ترسم بالنص.
معرفة من الكتب (استشهد بالصفحة إذا استعملتها):
$knowledge"""
}
