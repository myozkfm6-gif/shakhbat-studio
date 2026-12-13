package com.mersam.makari

import com.mersam.art.Backgrounds
import com.mersam.art.Level
import com.mersam.art.Poses
import com.mersam.util.Json

/** رد مكاري على رسالة: نص، وربما إنتاج جاهز للتنفيذ أو أمر تحكم. */
data class Reply(val text: String, val production: Production? = null, val action: Mode? = null, val edit: Edit? = null)

/**
 * مكاري: يفهم الرسالة، ويقرر هل يناقش أم ينتج، ويبني خطة الإنتاج. يعمل كاملاً بلا مزود؛ المزود (إن فُعّل) يكتب
 * قصة أغنى بصيغة JSON تُفحص بصرامة، وإن فشلت يرجع للكاتب المحلي دون أن يضيع الطلب.
 */
object Makari {
    const val NAME = "شخبط"
    /** أسماء المناداة المقبولة (القديمة بقت حتى الأوامر القديمة تشتغل). */
    val CALL_NAMES = listOf(NAME, "أدومي", "مكاري")

    /** الفكرة المعلقة: فيديو طُلب بلا «ابدأ» فناقشه مكاري، وينتظر كلمة البدء. */
    data class Pending(val text: String, val intent: Intent)

    fun respond(text: String, newId: () -> String, output: Output, pending: Pending?, current: Production?, providerStory: ((Intent) -> String?)? = null): Pair<Reply, Pending?> {
        val i = Understand.parse(text, hasProject = current != null, failedStage = current?.error != null)

        when (i.mode) {
            Mode.STOP -> return Reply(if (current == null) "ما في إنتاج شغال حالياً." else "أوقفت الإنتاج وحفظت المشروع عند «${current.nextStage()?.ar ?: "النهاية"}». اكتب «تابع» حتى أكمل من نفس النقطة.", action = Mode.STOP) to pending
            Mode.RESUME -> {
                if (current == null && pending != null) return startPending(pending, newId, output, providerStory) to null
                return Reply(if (current == null) "ما عندي مشروع متوقف أتابعه." else "أتابع من آخر مرحلة: «${current.nextStage()?.ar ?: "اكتمل"}».", action = Mode.RESUME) to pending
            }
            Mode.EXPLAIN -> {
                val p = current ?: return Reply("ما صار أي خطأ بآخر إنتاج.") to pending
                val e = p.error ?: return Reply("آخر إنتاج ما بيه خطأ. حالته: ${p.nextStage()?.ar ?: "مكتمل"}.") to pending
                return Reply("الخطأ صار بمرحلة «${p.errorStage?.ar}»:\n$e\n\n${fixHint(e)}\nراح أعيد هذي المرحلة بس، وكل الي قبلها محفوظ.", action = Mode.EXPLAIN) to pending
            }
            Mode.EDIT -> {
                val p = current ?: return Reply("حتى أعدل لازم يكون عندي مشروع مفتوح. افتح مشروع من «المشاريع» أو اطلب رسمة أول.") to pending
                return Reply(p.apply(i.edit!!), action = Mode.EDIT, edit = i.edit) to pending
            }
            Mode.CHAT -> {
                if (pending != null && i.start) return startPending(pending, newId, output, providerStory) to null
                return Reply(chat(i)) to pending
            }
            else -> {}
        }

        i.question?.let { return Reply(it) to pending }

        // الفيديو الكامل: يناقش أولاً، وينتج عند «ابدأ»
        if (i.mode == Mode.VIDEO && !i.start) {
            val story = StoryWriter.write(i)
            return Reply("فهمت الفكرة: ${i.summaryAr()}\n\nخطتي المبدئية:\n${story.scriptAr()}\nإذا تمام اكتب «أدومي، ابدأ الإنتاج» وأبدأ أرسم وأحرك وأصدّر الفيديو مباشرة. أو اكتب شنو تريد أغير.") to Pending(text, i)
        }
        return start(text, i, newId, output, providerStory) to null
    }

    private fun startPending(pd: Pending, newId: () -> String, output: Output, providerStory: ((Intent) -> String?)?): Reply =
        start(pd.text, pd.intent.copy(start = true), newId, output, providerStory)

    fun start(text: String, i: Intent, newId: () -> String, output: Output, providerStory: ((Intent) -> String?)? = null): Reply {
        val warns = ArrayList<String>()
        val story = when (i.mode) {
            Mode.CHARACTER -> StoryWriter.rigTest(i.characters.firstOrNull() ?: "makari")
            Mode.VIDEO -> providerStory?.let { gen ->
                runCatching { gen(i)?.let { StoryIO.parse(Json.extractObject(it), warns).copy(source = "provider") } }.getOrNull()?.let { StoryWriter.fit(it, i.seconds ?: it.seconds) }
            } ?: StoryWriter.write(i)
            else -> StoryWriter.single(i)
        }
        val lvl = if (i.mode == Mode.SKETCH && i.level == Level.FINAL) Level.ROUGH else i.level
        val fps = if (i.frameByFrame) minOf(output.fps, 12) else output.fps
        val p = Production.create(newId(), text, i, story, output.copy(level = lvl, fps = fps))
        if (warns.isNotEmpty()) p.note("ملاحظات على خطة النموذج: " + warns.joinToString("؛ "))
        val what = when (i.mode) {
            Mode.SKETCH -> "سكتش فقط (${lvl.ar}) بدون تلوين وبدون فيديو"
            Mode.IMAGE -> "صورة ثابتة واحدة (${lvl.ar})"
            Mode.SCENE -> "مشهد ثابت (${lvl.ar})"
            Mode.CHARACTER -> "تجهيز ${Understand.nameAr(story.characters.first())} للتحريك: ${Production.CHARACTER_SHEETS.size} أوراق مرجعية + طبقات الأجزاء والعظام + فيديو اختبار المفاصل (${p.frames.size} إطار)"
            Mode.ANIMATE -> "تحريك ${story.characters.joinToString("، ") { Understand.nameAr(it) }} (${p.frames.size} إطار، ${p.output.fps} إطار/ثانية)"
            Mode.VIDEO -> "فيديو «${story.title}»: ${story.scenes.size} مشاهد، ${story.shots.size} لقطة، ${"%.0f".format(story.seconds)} ثانية، ${p.frames.size} إطار"
            else -> i.mode.ar
        }
        return Reply("بدأت: $what.\nالمراحل: ${p.stagesFor().joinToString(" ← ") { it.ar }}", production = p)
    }

    private fun fixHint(e: String): String = when {
        e.contains("صوت") || e.contains("TTS", true) -> "السبب غالباً محرك النطق بالجهاز. ثبّت «خدمات النطق من Google» أو أكمل بدون صوت من الإعدادات."
        e.contains("مساحة") || e.contains("ENOSPC", true) || e.contains("space", true) -> "مساحة الجهاز ما تكفي. فرّغ مساحة وأعد المحاولة."
        e.contains("ذاكرة") || e.contains("OutOfMemory", true) -> "الذاكرة ما كفت. راح أرسم بدقة أقل (720p) وأعيد."
        e.contains("ترميز") || e.contains("codec", true) -> "مرمّز الفيديو بالجهاز رفض الإعدادات. راح أجرب دقة 720p."
        else -> "راح أعيد المرحلة."
    }

    /** ردود المحادثة بدون مزود: تعريف، شرح أوضاع العمل، وأسئلة الرسم الشائعة. */
    fun chat(i: Intent): String {
        val t = Understand.norm(i.text)
        return when {
            listOf("شلونك", "مرحبا", "هلو", "السلام", "هلا").any { t.contains(it) } -> "هلا بيك! آني أدومي، رسام استوديو شخبط. اكتبلي شنو أرسم وأرسمه بالفرشاة قدامك داخل الاستوديو: صورة، سكتش، شخصية، مشهد، أو فيديو كامل."
            listOf("منو انت", "شنو انت", "عرفني", "من انت").any { t.contains(it) } -> "آني أدومي: شعري مجعد وقميصي عنابي. أرسم داخل محرك الاستوديو نفسه: سكتش أزرق خفيف، بعدين تلوين بالحبل، بعدين حبر أسود بالفرشاة. وأخطط القصة، أقسمها لمشاهد ولقطات، أحرك، أضيف الصوت وأصدّر MP4."
            listOf("شتكدر", "شنو تكدر", "شنو تسوي", "قدراتك", "مساعده").any { t.contains(it) } -> HELP
            listOf("حركات", "شنو الحركات").any { t.contains(it) } -> "الحركات الي أعرفها: " + Poses.ALL.joinToString("، ") { it.ar }
            listOf("اماكن", "خلفيات").any { t.contains(it) } -> "الأماكن الي أرسمها: " + Backgrounds.ALL.joinToString("، ") { it.ar }
            else -> Knowledge.answer(i.text) ?: "ما فهمت شنو تريد بالضبط. جرب مثلاً: «ارسم سكتش لأدومي يركض»، «ارسم مكاري بالحديقة»، «جهز شخصية مكاري للتحريك»، «حرك أدومي وهو يمشي»، أو «أريد فيديو عن أدومي ومكاري بالمدرسة مدته دقيقة».\n\n$HELP"
        }
    }

    const val HELP = """أنواع الشغل:
• سكتش فقط: «ارسم سكتش لأدومي يركض»
• صورة ملونة: «ارسم أدومي بالحديقة»
• مشهد: «ارسم أدومي يتكلم ويا مكاري بالصف»
• شخصية كاملة: «جهز شخصية مكاري للتحريك»
• تحريك: «حرك أدومي وهو يمشي»
• فيديو: «أريد فيديو عن أدومي ومكاري يروحون للمدرسة مدته دقيقة» ثم «ابدأ الإنتاج»
• تعديل: «غير لون قميص أدومي للأزرق بكل المشاهد»، «أعد رسم الإطار الخامس فقط»
• تحكم: «أوقف الإنتاج»، «تابع من آخر مرحلة»، «اشرح سبب الخطأ وأصلحه»"""
}
