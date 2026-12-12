package com.mersam.makari

import com.mersam.art.Cast
import com.mersam.art.CharacterSpec
import com.mersam.art.FrameRenderer
import com.mersam.art.Level
import com.mersam.art.Picture
import com.mersam.art.Sheets
import com.mersam.art.Viseme
import com.mersam.util.JObj
import com.mersam.util.Json

/** مراحل خط الإنتاج. لكل مرحلة حالة محفوظة، فيمكن الإيقاف والمتابعة وإعادة مرحلة واحدة فقط. */
enum class Stage(val ar: String) {
    ANALYZE("تحليل الفكرة"),
    SCRIPT("السيناريو"),
    STORYBOARD("لوحة القصة"),
    CHARACTERS("تجهيز الشخصيات ومراجعها"),
    BACKGROUNDS("تجهيز الخلفيات"),
    AUDIO("الصوت والحوار"),
    LIPSYNC("مزامنة الفم"),
    FRAMES("رسم الإطارات"),
    VALIDATE("فحص الاستمرارية"),
    ASSEMBLE("تركيب المشروع والطبقات"),
    EXPORT("التصدير"),
}

enum class StageState(val ar: String) { PENDING("بالانتظار"), RUNNING("قيد التنفيذ"), DONE("اكتملت"), FAILED("فشلت"), SKIPPED("غير مطلوبة") }

/** إعدادات الإخراج. */
data class Output(val width: Int = 1280, val height: Int = 720, val fps: Int = 12, val level: Level = Level.FINAL, val audio: Boolean = true, val formats: List<String> = listOf("mp4")) {
    companion object {
        val RESOLUTIONS = listOf("720p" to (1280 to 720), "1080p" to (1920 to 1080), "2K" to (2560 to 1440), "4K" to (3840 to 2160))
        val FPS = listOf(12, 15, 24, 25, 30)
        val FORMATS = listOf("mp4" to "فيديو MP4", "gif" to "صورة متحركة GIF", "png" to "تسلسل صور PNG", "wav" to "صوت WAV", "project" to "مشروع قابل للتعديل")
    }
}

/** إطار في الخطة: أي لقطة، وأي زمن داخلها. */
data class FrameRef(val index: Int, val shot: Int, val t: Float, val cut: Boolean)

/**
 * الإنتاج الكامل: الطلب، الفهم، القصة، الشخصيات المقفلة (بألوانها بعد أي تعديل)، الإعدادات، وحالة كل مرحلة.
 * يحفظ كله في JSON بعد كل خطوة حتى لا يضيع شيء عند الإغلاق أو فشل المزود.
 */
class Production(
    val id: String,
    var request: String,
    var intent: Intent,
    var story: Story,
    var output: Output,
    val locked: MutableMap<String, CharacterSpec> = LinkedHashMap(),
    val stages: MutableMap<Stage, StageState> = LinkedHashMap(),
    val log: MutableList<String> = ArrayList(),
    /** إطارات مرسومة (أرقامها)؛ إطار يُعاد رسمه يُحذف من هنا فقط. */
    val doneFrames: java.util.TreeSet<Int> = java.util.TreeSet(),
    var error: String? = null,
    var errorStage: Stage? = null,
    var projectId: String? = null,
    var videoPath: String? = null,
    var createdAt: Long = System.currentTimeMillis(),
) {
    val isMotion: Boolean get() = intent.mode == Mode.VIDEO || intent.mode == Mode.ANIMATE || (story.shots.size > 1) || story.shots.any { it.seconds >= 1f }
    val isCharacterPack: Boolean get() = intent.mode == Mode.CHARACTER

    /** خطة الإطارات: الصور الثابتة إطار واحد، والمتحركة مدة × عدد الإطارات بالثانية. */
    val frames: List<FrameRef> by lazy { plan() }

    fun plan(): List<FrameRef> {
        val out = ArrayList<FrameRef>()
        if (!isMotion) { out += FrameRef(0, 0, story.shots.first().seconds * 0.5f, true); return out }
        story.shots.forEachIndexed { si, s ->
            val n = maxOf(1, Math.round(s.seconds * output.fps))
            for (k in 0 until n) out += FrameRef(out.size, si, k / output.fps.toFloat(), k == 0)
        }
        return out
    }

    fun stagesFor(): List<Stage> = when {
        isCharacterPack -> listOf(Stage.ANALYZE, Stage.SCRIPT, Stage.CHARACTERS, Stage.FRAMES, Stage.VALIDATE, Stage.ASSEMBLE, Stage.EXPORT)
        !isMotion -> listOf(Stage.ANALYZE, Stage.CHARACTERS, Stage.BACKGROUNDS, Stage.FRAMES, Stage.VALIDATE, Stage.ASSEMBLE, Stage.EXPORT)
        story.shots.any { it.lines.isNotEmpty() } && output.audio -> Stage.entries.toList()
        else -> Stage.entries.filter { it != Stage.AUDIO && it != Stage.LIPSYNC }
    }

    fun nextStage(): Stage? = stagesFor().firstOrNull { stages[it] != StageState.DONE && stages[it] != StageState.SKIPPED }

    fun progress(): Float {
        val st = stagesFor(); if (st.isEmpty()) return 1f
        var p = st.count { stages[it] == StageState.DONE }.toFloat()
        if (stages[Stage.FRAMES] != StageState.DONE && frames.isNotEmpty()) p += doneFrames.size.toFloat() / frames.size
        return (p / st.size).coerceIn(0f, 1f)
    }

    fun note(s: String) { log += s; if (log.size > 400) log.removeAt(0) }

    fun spec(id: String): CharacterSpec = locked[id] ?: Cast.byId(id) ?: error("الشخصية «$id» غير موجودة")

    /** يقفل هوية وألوان كل شخصية في القصة (مرة واحدة، ويبقى ثابتاً لكل الإطارات). */
    fun lockCharacters() { for (c in story.characters) if (c !in locked) locked[c] = Cast.byId(c) ?: continue }

    fun renderer(scale: Float = 1f) = FrameRenderer((output.width * scale).toInt(), (output.height * scale).toInt(), output.level, overrides = locked)

    private val tracks = HashMap<String, List<LipSync.Key>>()
    /** أغلفة شدة الصوت لكل لقطة (تملؤها مرحلة الصوت على أندرويد). */
    val envelopes = HashMap<Int, FloatArray>()
    var envelopeStep = 0.02f

    /** يرسم إطاراً واحداً من الخطة. */
    fun renderFrame(r: FrameRenderer, f: FrameRef): FrameRenderer.Frame {
        val shot = story.shots[f.shot]
        return r.render(shot, f.t) { who, t ->
            val ln = shot.lines.firstOrNull { it.speaker == who && t >= it.start && t < it.end } ?: return@render null
            val key = "${f.shot}/${shot.lines.indexOf(ln)}"
            val v = LipSync.at(tracks.getOrPut(key) { LipSync.track(ln.text, ln.start, ln.end) }, t)
            LipSync.gate(v, envelopes[f.shot], envelopeStep, t).takeIf { it != Viseme.REST } ?: Viseme.REST
        }
    }

    // ------------------------------------------------------------------ التعديلات (الوضع F)

    /** يطبق تعديلاً ويحدد بالضبط ما يجب إعادة رسمه، دون إعادة المشروع كله. يرجع وصفاً عربياً. */
    fun apply(e: Edit): String = when (e) {
        is Edit.Recolor -> {
            val who = if (e.character in story.characters) e.character else story.characters.firstOrNull() ?: e.character
            val sp = spec(who)
            val token = if (e.token in sp.palette) e.token else "shirt"
            locked[who] = sp.recolor(token, e.argb)
            val affected = frames.filter { f -> story.shots.getOrNull(f.shot)?.roles?.any { it.character == who } == true }.map { it.index }
            doneFrames.removeAll(affected.toSet())
            reopen(Stage.FRAMES)
            note("تعديل: ${e.partAr} لـ${Understand.nameAr(who)} صار ${e.colorAr}؛ يعاد رسم ${affected.size} إطاراً فيها ${Understand.nameAr(who)} فقط")
            "غيرت لون ${e.partAr} لـ${Understand.nameAr(who)} إلى ${e.colorAr} في كل المشاهد. سأعيد رسم ${affected.size} إطاراً تظهر فيها ${Understand.nameAr(who)} فقط، والشخصيات الأخرى تبقى كما هي."
        }
        is Edit.RedrawFrame -> {
            val i = e.frame - 1
            if (i !in frames.indices) "المشروع فيه ${frames.size} إطاراً فقط، فلا يوجد إطار رقم ${e.frame}."
            else { doneFrames.remove(i); reopen(Stage.FRAMES); note("إعادة رسم الإطار ${e.frame} فقط"); "سأعيد رسم الإطار ${e.frame} فقط، وباقي الإطارات تبقى كما هي." }
        }
        is Edit.RedrawShot -> {
            val si = if (e.shot < 0) (frames.lastOrNull { it.index in doneFrames }?.shot ?: 0) else e.shot - 1
            if (si !in story.shots.indices) "القصة فيها ${story.shots.size} لقطة فقط."
            else { val fs = frames.filter { it.shot == si }.map { it.index }; doneFrames.removeAll(fs.toSet()); reopen(Stage.FRAMES); note("إعادة رسم اللقطة ${si + 1}"); "سأعيد رسم اللقطة ${si + 1} فقط (${fs.size} إطاراً)." }
        }
        is Edit.ChangeLevel -> { output = output.copy(level = e.level); doneFrames.clear(); reopen(Stage.FRAMES); note("تحويل المستوى إلى ${e.level.ar}"); "حولت المشروع إلى «${e.level.ar}» وسأعيد رسم كل الإطارات بهذا المستوى." }
    }

    /** يعيد فتح مرحلة وكل ما بعدها (ما قبلها يبقى محفوظاً). */
    fun reopen(s: Stage) { for (x in Stage.entries) if (x.ordinal >= s.ordinal && stages[x] != StageState.SKIPPED) stages[x] = StageState.PENDING; error = null; errorStage = null }

    // ------------------------------------------------------------------ الحفظ

    fun toJson(): String = Json.write(mapOf(
        "version" to 1, "id" to id, "request" to request, "createdAt" to createdAt,
        "intent" to mapOf("mode" to intent.mode.name, "level" to intent.level.name, "text" to intent.text),
        "story" to story.toJson(),
        "output" to mapOf("width" to output.width, "height" to output.height, "fps" to output.fps, "level" to output.level.name, "audio" to output.audio, "formats" to output.formats),
        "locked" to locked.mapValues { (_, s) -> mapOf("fingerprint" to s.fingerprint(), "palette" to s.palette.mapValues { "#%08X".format(it.value) }) },
        "stages" to stages.mapKeys { it.key.name }.mapValues { it.value.name },
        "done" to doneFrames.toList(), "log" to log.takeLast(200), "error" to error, "errorStage" to errorStage?.name,
        "projectId" to projectId, "videoPath" to videoPath,
        "envelopeStep" to envelopeStep,
        "envelopes" to envelopes.mapKeys { it.key.toString() }.mapValues { (_, a) -> a.map { Math.round(it * 1000) / 1000.0 } },
    ), 1)

    companion object {
        /** أوراق الشخصية الكاملة (الوضع C): كل ورقة «إطار» في الخطة. */
        val CHARACTER_SHEETS: List<Pair<String, (CharacterSpec) -> Picture>> = listOf(
            "ورقة الدوران (أمام، ثلاثة أرباع، جانب، خلف)" to { s -> Sheets.turnaround(s) },
            "ورقة التعابير" to { s -> Sheets.expressions(s) },
            "ورقة الوضعيات" to { s -> Sheets.poses(s) },
            "ورقة أشكال الفم للكلام" to { s -> Sheets.mouths(s) },
            "ورقة اليدين" to { s -> Sheets.hands(s) },
            "مستويات الرسم الخمسة" to { s -> Sheets.levels(s) },
        )

        fun create(id: String, text: String, intent: Intent, story: Story, output: Output): Production {
            val p = Production(id, text, intent, story, output)
            p.lockCharacters()
            for (s in Stage.entries) p.stages[s] = if (s in p.stagesFor()) StageState.PENDING else StageState.SKIPPED
            return p
        }

        fun fromJson(s: String): Production {
            @Suppress("UNCHECKED_CAST") val o = JObj(Json.parse(s) as Map<String, Any?>)
            val text = o.str("request")
            val intent = Understand.parse(o.obj("intent")?.str("text") ?: text)
            val im = o.obj("intent")
            val fixedIntent = intent.copy(mode = runCatching { Mode.valueOf(im!!.str("mode")) }.getOrDefault(intent.mode), level = runCatching { Level.valueOf(im!!.str("level")) }.getOrDefault(intent.level))
            val story = StoryIO.parse(o.obj("story")!!.m)
            val out = o.obj("output")!!
            val output = Output(out.int("width", 1280), out.int("height", 720), out.int("fps", 12), runCatching { Level.valueOf(out.str("level")) }.getOrDefault(Level.FINAL), out.bool("audio", true), out.strs("formats").ifEmpty { listOf("mp4") })
            val p = Production(o.str("id"), text, fixedIntent, story, output, createdAt = o.num("createdAt", 0.0).toLong())
            o.obj("locked")?.m?.forEach { (id, v) ->
                val base = Cast.byId(id) ?: return@forEach
                @Suppress("UNCHECKED_CAST") val pal = ((v as? Map<String, Any?>)?.get("palette") as? Map<String, Any?>) ?: emptyMap()
                var sp = base
                for ((k, c) in pal) { val argb = (c as? String)?.removePrefix("#")?.toLongOrNull(16)?.toInt() ?: continue; if (base.palette[k] != argb) sp = sp.recolor(k, argb) }
                p.locked[id] = sp
            }
            p.lockCharacters()
            o.obj("stages")?.m?.forEach { (k, v) -> runCatching { p.stages[Stage.valueOf(k)] = StageState.valueOf(v as String) } }
            for (s in Stage.entries) if (s !in p.stages) p.stages[s] = if (s in p.stagesFor()) StageState.PENDING else StageState.SKIPPED
            // مرحلة كانت «قيد التنفيذ» عند الإغلاق تعود للانتظار لتُستأنف
            for ((k, v) in p.stages.toMap()) if (v == StageState.RUNNING) p.stages[k] = StageState.PENDING
            o.list("done").forEach { (it as? Number)?.toInt()?.let(p.doneFrames::add) }
            p.log += o.strs("log")
            p.error = o.strOrNull("error"); p.errorStage = o.strOrNull("errorStage")?.let { runCatching { Stage.valueOf(it) }.getOrNull() }
            p.projectId = o.strOrNull("projectId"); p.videoPath = o.strOrNull("videoPath")
            p.envelopeStep = o.float("envelopeStep", 0.02f)
            o.obj("envelopes")?.m?.forEach { (k, v) -> val i = k.toIntOrNull() ?: return@forEach; p.envelopes[i] = ((v as? List<*>) ?: emptyList<Any>()).map { (it as? Number)?.toFloat() ?: 0f }.toFloatArray() }
            return p
        }
    }
}
