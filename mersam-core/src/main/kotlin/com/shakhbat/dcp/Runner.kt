package com.shakhbat.dcp

import com.mersam.util.JObj
import com.mersam.util.Json

/**
 * منفّذ أوامر الرسم كآلة حالات خالصة: يحدد الأمر التالي ويسجل نتيجته، والمحرك الحقيقي (أندرويد) ينفذه بتحريكه.
 *
 *  - Pause يمنع صرف أوامر جديدة فوراً (الأمر الجاري يكمل حتى لا تبقى ضربة نصفية).
 *  - Resume يكمل من بعد آخر أمر نجح.
 *  - Undo يرجع آخر ضربة أو تلوين (خطوة تراجع واحدة بالمحرك) ويعيد المؤشر عليها.
 *  - Undo للمجموعة يمسح طبقة المجموعة ويعيد المؤشر لبدايتها.
 *  - Cancel يوقف نهائياً بأمان؛ ما رُسم يبقى قابلاً للتعديل.
 *  - لا يُنفذ أمر نجح مرتين: [done] لأمر سبق نجاحه يُتجاهل، والمؤشر لا يرجع إلا بتراجع صريح.
 *  - نقطة الحفظ [snapshot] تُكتب بعد كل مجموعة، و[restore] يستكمل منها بعد إغلاق التطبيق.
 */
class Runner(val doc: Doc) {
    enum class State { READY, RUNNING, PAUSED, CANCELLED, DONE, FAILED }

    var state = State.READY; private set
    /** فهرس الأمر التالي في [Doc.ops]. */
    var cursor = 0; private set
    /** معرفات طبقات المحرك لكل مفتاح طبقة بالمستند. */
    val layerIds = LinkedHashMap<String, Int>()
    var failed = 0; private set
    var lastError: String? = null; private set
    /** أوامر نجحت (رقم التسلسل) — لمنع التكرار. */
    private val okSeqs = HashSet<Int>()
    /** عدد خطوات التراجع بالمحرك لكل أمر نجح (لتراجع دقيق). */
    private val undoSteps = HashMap<Int, Int>()
    private var inFlight: Op? = null
    val log = ArrayList<String>()

    val total get() = doc.ops.size
    val progress get() = if (total == 0) 1f else cursor / total.toFloat()
    val currentGroup: Group? get() = doc.ops.getOrNull(cursor.coerceAtMost(total - 1))?.let { doc.group(it.group) }

    fun start() { if (state == State.READY || state == State.PAUSED) state = State.RUNNING }
    fun pause() { if (state == State.RUNNING) { state = State.PAUSED; log += "إيقاف مؤقت عند ${cursor + 1}/$total" } }
    fun resume() { if (state == State.PAUSED || state == State.READY) { state = State.RUNNING; log += "استكمال من ${cursor + 1}/$total" } }
    fun cancel() { if (state != State.DONE) { state = State.CANCELLED; log += "إلغاء عند ${cursor + 1}/$total" } }

    /** الأمر التالي الواجب تنفيذه، أو null (متوقف، ملغى، منتهٍ، أو أمر جارٍ لم يُبلَّغ عن نتيجته). */
    fun next(): Op? {
        if (state != State.RUNNING || inFlight != null) return null
        while (cursor < total && doc.ops[cursor].seq in okSeqs) cursor++
        if (cursor >= total) { state = State.DONE; return null }
        return doc.ops[cursor].also { inFlight = it }
    }

    /**
     * نتيجة الأمر [op]: [ok] نجح أم لا، و[layerId] معرف طبقة المحرك لأمر طبقة جديدة، و[steps] كم خطوة تراجع
     * أضاف للمحرك. أمر فاشل يُحسب ويُتخطى (لا تتوقف الرسمة كلها لضربة واحدة)، إلا أوامر الطبقات فتُفشل المهمة.
     */
    fun done(op: Op, ok: Boolean, layerId: Int? = null, steps: Int = 1, error: String? = null) {
        if (inFlight?.seq == op.seq) inFlight = null
        if (op.seq in okSeqs) return // منع التكرار
        if (ok) {
            okSeqs += op.seq; undoSteps[op.seq] = steps
            if (op is Op.NewLayer && layerId != null) layerIds[op.key] = layerId
        } else {
            failed++; lastError = error
            log += "فشل ${op.code} #${op.seq}: ${error ?: "رفضه المحرك"}"
            if (op is Op.NewLayer || op is Op.UseLayer) { state = State.FAILED; return }
        }
        if (doc.ops.getOrNull(cursor)?.seq == op.seq) cursor++
        if (cursor >= total && state == State.RUNNING) state = State.DONE
    }

    /** خطوة التراجع الأخيرة: الضربة/التلوين الأخير الذي نجح. ترجع الأمر وعدد خطوات المحرك، أو null. */
    fun undoLast(): Pair<Op, Int>? {
        if (inFlight != null) return null
        for (i in (cursor - 1) downTo 0) {
            val o = doc.ops[i]
            if (o.seq !in okSeqs) continue
            if (o !is Op.Stroke && o !is Op.Lasso) return null // لا تراجع عبر حدود الطبقة
            okSeqs -= o.seq; cursor = i
            if (state == State.DONE) state = State.PAUSED
            log += "تراجع عن ${o.code} #${o.seq}"
            return o to (undoSteps.remove(o.seq) ?: 1)
        }
        return null
    }

    /** تراجع المجموعة الحالية (أو الأخيرة): ترجع مفتاح طبقتها ليُمسح، ويرجع المؤشر لأول أمر رسم فيها. */
    fun undoGroup(): String? {
        if (inFlight != null) return null
        val idx = (cursor - 1).coerceAtLeast(0)
        val g = doc.ops.getOrNull(idx)?.group ?: return null
        val first = doc.ops.indexOfFirst { it.group == g && (it is Op.Brush || it is Op.Stroke || it is Op.Lasso) }
        val key = doc.ops.firstOrNull { it.group == g && it is Op.NewLayer }?.let { (it as Op.NewLayer).key } ?: return null
        // طبقة مشتركة ويا مجموعات ثانية (ميزانية الطبقات): مسحها يضيّع غيرها، فالتراجع يكون ضربة ضربة
        if (doc.ops.any { it is Op.UseLayer && it.key == key && it.group != g }) return null
        if (first < 0) return null
        for (i in first until doc.ops.size) { val o = doc.ops[i]; if (o.group == g) { okSeqs -= o.seq; undoSteps.remove(o.seq) } }
        cursor = first
        if (state == State.DONE) state = State.PAUSED
        log += "تراجع عن مجموعة ${doc.group(g)?.label ?: g}"
        return key
    }

    /** حالة قابلة للحفظ: تُكتب بملف المشروع حتى يُستكمل الرسم بعد إعادة فتح التطبيق. */
    fun snapshot(): String = Json.write(mapOf(
        "task" to doc.taskId, "revision" to doc.revision, "cursor" to cursor, "state" to state.name, "failed" to failed,
        "layers" to layerIds.mapValues { it.value }, "ok" to okSeqs.sorted(),
    ))

    companion object {
        /** يستعيد منفذاً من نقطة حفظ. حالة جارية تُستعاد «متوقفة» حتى يضغط المستخدم استكمال. */
        fun restore(doc: Doc, snap: String): Runner {
            @Suppress("UNCHECKED_CAST")
            val o = JObj(Json.parse(snap) as Map<String, Any?>)
            require(o.str("task") == doc.taskId) { "نقطة الحفظ لمهمة أخرى" }
            return Runner(doc).apply {
                o.obj("layers")?.m?.forEach { (k, v) -> (v as? Number)?.let { layerIds[k] = it.toInt() } }
                o.list("ok").forEach { (it as? Number)?.let { n -> okSeqs += n.toInt() } }
                cursor = o.int("cursor").coerceIn(0, doc.ops.size)
                failed = o.int("failed")
                state = when (val s = State.valueOf(o.str("state", "PAUSED"))) { State.RUNNING, State.READY -> State.PAUSED; else -> s }
            }
        }
    }
}
