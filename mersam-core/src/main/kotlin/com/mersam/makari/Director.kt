package com.mersam.makari

import com.mersam.art.Backgrounds
import com.mersam.art.FrameRenderer
import com.mersam.art.Picture
import com.mersam.art.Sheets

/**
 * ما يحتاجه المخرج من المنصة (أندرويد في التطبيق، وJava2D في الاختبارات). كل دالة تنفذ عملاً حقيقياً
 * وترمي استثناءً برسالة عربية عند الفشل.
 */
interface Studio {
    /** صور لوحة القصة (لقطة واحدة لكل مشهد مصغرة). */
    fun storyboard(p: Production, boards: List<Pair<String, Picture>>)
    /** مراجع الشخصيات المقفلة (ورقة دوران لكل شخصية). */
    fun references(p: Production, refs: List<Pair<String, Picture>>)
    /** يولد صوت جمل لقطة، ويرجع غلاف شدة الصوت (قيمة كل [step] ثانية) أو null إن لم يتوفر صوت. */
    fun speech(p: Production, shot: Int, step: Float): FloatArray?
    /** يحفظ إطاراً مرسوماً (الصورة المركبة وطبقاته المنفصلة للمشروع القابل للتعديل). */
    fun frame(p: Production, f: FrameRef, frame: FrameRenderer.Frame)
    /** يجمع الإطارات والصوت في مشروع قابل للتعديل (طبقات، لقطات، أصوات). */
    fun assemble(p: Production)
    /** يصدر الصيغ المطلوبة، ويرجع مسار الملف الرئيسي. */
    fun export(p: Production): String
    /** يحفظ حالة الإنتاج. */
    fun save(p: Production)
    /** إشعار تقدم للواجهة. */
    fun progress(p: Production, stage: Stage, detail: String) {}
}

/**
 * المخرج: ينفذ مراحل الإنتاج بالترتيب، ويحفظ بعد كل مرحلة وكل عدد من الإطارات. يتوقف بأمان عند طلب الإيقاف
 * ويتابع من آخر نقطة. عند فشل مرحلة يسجل السبب بالعربية ويتوقف عندها فقط، فإعادة المحاولة لا تعيد ما اكتمل.
 */
class Director(private val studio: Studio) {
    enum class Result { DONE, STOPPED, FAILED }

    fun run(p: Production, shouldStop: () -> Boolean): Result {
        while (true) {
            val st = p.nextStage() ?: return Result.DONE
            if (shouldStop()) { studio.save(p); return Result.STOPPED }
            p.stages[st] = StageState.RUNNING
            studio.progress(p, st, st.ar)
            studio.save(p)
            try {
                val stopped = runStage(p, st, shouldStop)
                if (stopped) { p.stages[st] = StageState.PENDING; p.note("أوقفت الإنتاج أثناء: ${st.ar}"); studio.save(p); return Result.STOPPED }
                p.stages[st] = StageState.DONE
                p.note("اكتملت: ${st.ar}")
            } catch (e: Throwable) {
                p.stages[st] = StageState.FAILED
                p.error = (e.message ?: e.javaClass.simpleName).take(400)
                p.errorStage = st
                p.note("فشلت: ${st.ar} — ${p.error}")
                studio.save(p)
                return Result.FAILED
            }
            studio.save(p)
        }
    }

    /** يرجع true إن طُلب الإيقاف في منتصف المرحلة. */
    private fun runStage(p: Production, st: Stage, shouldStop: () -> Boolean): Boolean {
        when (st) {
            Stage.ANALYZE -> p.note("فهمت الطلب: ${p.intent.summaryAr()}")
            Stage.SCRIPT -> {
                if (p.story.shots.isEmpty()) error("القصة بلا لقطات")
                p.note("السيناريو: ${p.story.scenes.size} مشهد، ${p.story.shots.size} لقطة، ${"%.0f".format(p.story.seconds)} ثانية (${p.story.source})")
            }
            Stage.STORYBOARD -> {
                val r = p.renderer(0.25f)
                val boards = p.story.shots.mapIndexed { i, s -> "لقطة ${i + 1}: ${s.title}" to r.render(s, s.seconds * 0.5f).picture }
                studio.storyboard(p, boards)
                p.note("لوحة القصة: ${boards.size} لوحة")
            }
            Stage.CHARACTERS -> {
                p.lockCharacters()
                val refs = if (p.isCharacterPack) Production.CHARACTER_SHEETS.map { (n, f) -> "${Understand.nameAr(p.story.characters.first())}: $n" to f(p.spec(p.story.characters.first())) }
                else p.story.characters.map { id -> Understand.nameAr(id) to Sheets.turnaround(p.spec(id)) }
                studio.references(p, refs)
                p.note("الشخصيات المقفلة: " + p.story.characters.joinToString("، ") { "${Understand.nameAr(it)} (بصمة ${p.spec(it).fingerprint().take(8)})" })
            }
            Stage.BACKGROUNDS -> {
                val places = p.story.shots.map { it.place to it.time }.distinct()
                p.note("الخلفيات: " + places.joinToString("، ") { "${Backgrounds.info(it.first).ar} (${it.second.ar})" })
            }
            Stage.AUDIO -> {
                var voiced = 0
                p.story.shots.forEachIndexed { i, s ->
                    if (shouldStop()) return true
                    if ((s.lines.isEmpty() && s.sfx.isEmpty()) || p.envelopes.containsKey(i)) return@forEachIndexed
                    studio.progress(p, st, "صوت اللقطة ${i + 1}")
                    val env = studio.speech(p, i, p.envelopeStep)
                    if (env != null) { p.envelopes[i] = env; voiced++ }
                    studio.save(p)
                }
                p.note(if (p.envelopes.isEmpty()) "لا يوجد محرك نطق على الجهاز: الفيديو بلا حوار مسموع، والفم يتحرك من النص فقط" else "الصوت: ${p.envelopes.size} لقطة بحوار مسموع")
            }
            Stage.LIPSYNC -> {
                var n = 0
                for (s in p.story.shots) for (l in s.lines) n += LipSync.track(l.text, l.start, l.end).size
                p.note("مزامنة الفم: $n شكل فم على ${p.story.shots.sumOf { it.lines.size }} جملة" + if (p.envelopes.isNotEmpty()) " (مضبوطة على شدة الصوت الحقيقي)" else "")
            }
            Stage.FRAMES -> {
                val r = p.renderer()
                val todo = p.frames.filter { it.index !in p.doneFrames }
                var k = 0
                for (f in todo) {
                    if (shouldStop()) return true
                    studio.frame(p, f, p.renderFrame(r, f))
                    p.doneFrames += f.index
                    k++
                    if (k % 6 == 0 || k == todo.size) { studio.progress(p, st, "الإطار ${f.index + 1} من ${p.frames.size}"); studio.save(p) }
                }
                p.note("رسمت ${todo.size} إطاراً (المجموع ${p.frames.size})")
            }
            Stage.VALIDATE -> {
                val c = Continuity(p.locked)
                val r = p.renderer(0.25f)
                for (f in p.frames) { if (shouldStop()) return true; c.check(f.index, p.renderFrame(r, f), p.output.level, f.cut) }
                p.note(c.reportAr())
                if (c.issues.any { it.kind == "identity" || it.kind == "color" }) error("فحص الاستمرارية وجد تغيراً في هوية أو ألوان شخصية:\n" + c.reportAr())
            }
            Stage.ASSEMBLE -> { studio.assemble(p); p.note("ركبت المشروع القابل للتعديل") }
            Stage.EXPORT -> { p.videoPath = studio.export(p); p.note("التصدير: ${p.videoPath}") }
        }
        return false
    }
}
