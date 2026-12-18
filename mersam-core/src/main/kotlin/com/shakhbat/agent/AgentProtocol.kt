package com.shakhbat.agent

import com.mersam.util.JObj
import com.mersam.util.Json
import com.shakhbat.dcp.Op

/** رد الوكيل بدور واحد: كلامه للمستخدم، وأفعال الرسم (إن وجدت)، وشنو يسوي بعدها. */
data class AgentTurn(
    val say: String,
    val acts: List<Act>,
    /** wait: ينتظر المستخدم. continue: يكمل بدور ثاني بعد التنفيذ. look: يريد يشوف لقطة اللوحة قبل ما يكمل. */
    val next: String,
    /** أفعال انرفضت (مع السبب) حتى يتعلم منها بالدور الجاي. */
    val rejected: List<String> = emptyList(),
    /** true: فكرة جديدة على لوحة فارغة جديدة (الرسمة القديمة تبقى محفوظة بمشروعها). */
    val newCanvas: Boolean = false,
    /** الرد انقطع (حد طول المزود): انقرت الأفعال الكاملة بس، والباقي بدور ثاني. */
    val truncated: Boolean = false,
)

class AgentError(msg: String) : Exception(msg)

/**
 * يقرأ رد النموذج (JSON) ويتحقق من كل فعل: النوع معروف، الأرقام محدودة، الألوان صالحة، النقاط معقولة.
 * أي شي غريب ينرفض ويرجع كسبب، وما يوصل للمحرك أبداً. ماكو تنفيذ كود.
 */
object AgentProtocol {
    const val MAX_ACTS = 260
    const val MAX_LINE_POINTS = 160
    val TYPES = listOf("part", "brush", "line", "ellipse", "fill", "fill_ellipse", "use", "revert", "remove", "frame_new", "frame_go")
    val BRUSHES = setOf("pen", "pencil", "marker", "eraser")

    /** يطلع أول كائن JSON كامل من النص (النماذج ساعات تحط كلام أو ``` حوله). */
    fun extractJson(text: String): String? {
        val start = text.indexOf('{'); if (start < 0) return null
        var depth = 0; var inStr = false; var esc = false
        for (i in start until text.length) {
            val c = text[i]
            if (inStr) { if (esc) esc = false else if (c == '\\') esc = true else if (c == '"') inStr = false; continue }
            when (c) { '"' -> inStr = true; '{' -> depth++; '}' -> { depth--; if (depth == 0) return text.substring(start, i + 1) } }
        }
        return null
    }

    /**
     * معاينة رد لسه دا ينكتب (تدفق): الكلام لحد هسه (حتى لو ناقص)، وعدد أفعال الرسم الي بدت.
     * للعرض بس؛ التنفيذ يصير على الرد الكامل بعد التحقق.
     */
    fun preview(partial: String): Pair<String, Int> {
        val m = Regex("\"say\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)").find(partial)
        val say = m?.groupValues?.get(1).orEmpty()
            .replace("\\n", "\n").replace("\\\"", "\"").replace("\\\\", "\\").removeSuffix("\\")
        val a = partial.indexOf("\"actions\"")
        val acts = if (a < 0) 0 else Regex("\"t\"\\s*:").findAll(partial, a).count()
        return say to acts
    }

    @Suppress("UNCHECKED_CAST")
    fun parse(text: String): AgentTurn {
        val js = extractJson(text) ?: return salvage(text) ?: throw AgentError("ماكو JSON بالرد")
        val o = runCatching { JObj(Json.parse(js) as Map<String, Any?>) }.getOrElse { throw AgentError("JSON مكسور: ${it.message?.take(80)}") }
        val raw = o.list("actions")
        if (raw.size > MAX_ACTS) throw AgentError("أفعال هواية (${raw.size}) بدور واحد؛ الحد $MAX_ACTS. قسّم الرسم على أدوار.")
        val acts = ArrayList<Act>(); val rejected = ArrayList<String>()
        raw.forEachIndexed { i, a ->
            val m = (a as? Map<String, Any?>)?.let(::JObj)
            if (m == null) { rejected += "الفعل ${i + 1}: مو كائن"; return@forEachIndexed }
            runCatching { act(m) }.fold({ if (it != null) acts += it else rejected += "الفعل ${i + 1}: نوع «${m.str("t")}» غير معروف" },
                { rejected += "الفعل ${i + 1} (${m.str("t")}): ${it.message}" })
        }
        val next = o.str("next", "wait").takeIf { it in setOf("wait", "continue", "look") } ?: "wait"
        return AgentTurn(o.str("say").trim(), acts, next, rejected, newCanvas = o.str("canvas") == "new")
    }

    /**
     * رد مقطوع (المزودات المجانية تقص الرد عند حد توكنات): ناخذ الكلام والأفعال الكاملة لحد القطع،
     * والدور ينعلم «مقطوع» حتى الوكيل يكمل الباقي بدور ثاني. ما نخمن أي فعل ناقص.
     */
    @Suppress("UNCHECKED_CAST")
    fun salvage(text: String): AgentTurn? {
        val start = text.indexOf('{').takeIf { it >= 0 } ?: return null
        val say = Regex("\"say\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(text, start)?.groupValues?.get(1)
            ?.let { runCatching { Json.parse("\"$it\"") as String }.getOrNull() } ?: ""
        val a = text.indexOf("\"actions\"", start).takeIf { it >= 0 } ?: return if (say.isNotBlank()) AgentTurn(say, emptyList(), "wait", truncated = true) else null
        val open = text.indexOf('[', a).takeIf { it >= 0 } ?: return null
        val acts = ArrayList<Act>(); val rejected = ArrayList<String>()
        var i = open + 1; var depth = 0; var inStr = false; var esc = false; var objStart = -1
        while (i < text.length) {
            val c = text[i]
            if (inStr) { if (esc) esc = false else if (c == '\\') esc = true else if (c == '"') inStr = false }
            else when (c) {
                '"' -> inStr = true
                '{' -> { if (depth == 0) objStart = i; depth++ }
                '}' -> { depth--; if (depth == 0 && objStart >= 0) {
                    val m = runCatching { JObj(Json.parse(text.substring(objStart, i + 1)) as Map<String, Any?>) }.getOrNull()
                    if (m != null) runCatching { act(m) }.fold({ if (it != null) acts += it }, { rejected += "${m.str("t")}: ${it.message}" })
                    objStart = -1 } }
                ']' -> if (depth == 0) break
            }
            i++
            if (acts.size >= MAX_ACTS) break
        }
        if (say.isBlank() && acts.isEmpty()) return null
        return AgentTurn(say, acts, "continue", rejected, newCanvas = Regex("\"canvas\"\\s*:\\s*\"new\"").containsMatchIn(text), truncated = true)
    }

    private fun num(m: JObj, k: String): Float {
        val v = m.numOrNull(k)?.toFloat() ?: throw AgentError("ينقص «$k»")
        if (!v.isFinite()) throw AgentError("«$k» مو رقم")
        return v
    }
    private fun coord(m: JObj, k: String) = num(m, k).also { if (it < -50f || it > 1050f) throw AgentError("«$k»=$it خارج 0..1000") }.coerceIn(0f, 1000f)
    private fun radius(m: JObj, k: String) = num(m, k).also { if (it <= 0f || it > 1000f) throw AgentError("«$k»=$it خارج 1..1000") }
    private fun color(m: JObj, k: String, d: String? = null): Int {
        val s = m.strOrNull(k) ?: d ?: throw AgentError("ينقص اللون «$k»")
        return runCatching { com.shakhbat.dcp.Doc.parseColor(s) }.getOrElse { throw AgentError("لون غير صالح «$s»") }
    }
    private fun points(m: JObj, k: String, min: Int): List<Pair<Float, Float>> {
        val l = m.list(k)
        if (l.size < min) throw AgentError("«$k» يحتاج $min نقاط على الأقل")
        if (l.size > MAX_LINE_POINTS) throw AgentError("«$k» بيه ${l.size} نقطة؛ الحد $MAX_LINE_POINTS")
        return l.map { p ->
            val a = (p as? List<*>)?.map { (it as? Number)?.toFloat() } ?: throw AgentError("نقطة مو [x,y]")
            val x = a.getOrNull(0); val y = a.getOrNull(1)
            if (x == null || y == null || !x.isFinite() || !y.isFinite() || x < -50 || x > 1050 || y < -50 || y > 1050) throw AgentError("نقطة خارج 0..1000")
            x.coerceIn(0f, 1000f) to y.coerceIn(0f, 1000f)
        }
    }
    private fun name(m: JObj): String = m.str("name").trim().take(40).ifBlank { throw AgentError("ينقص اسم الجزء") }

    /** فعل واحد من كائن، أو null إذا النوع غير معروف. */
    fun act(m: JObj): Act? = when (m.str("t")) {
        "part" -> Act.Part(name(m), m.str("label").trim().take(40))
        "brush" -> {
            // فرشاة جاهزة من مكتبة ڤيلرو بالاسم (preset) تعطي الأداة والحجم والشفافية والصلابة؛ أي قيمة صريحة تغلبها
            val pre = m.strOrNull("preset")?.let { id -> BrushLibrary.get(id) ?: throw AgentError("فرشاة «$id» مو بالمكتبة") }
            if (pre != null && pre.tool !in BRUSHES) throw AgentError("«${pre.nameAr}» فرشاة ${pre.setAr}؛ استعملها باستوديو البكسل أو بأمر fill")
            val tool = (m.strOrNull("tool") ?: pre?.tool ?: "pen").takeIf { it in BRUSHES } ?: throw AgentError("فرشاة «${m.str("tool")}» غير موجودة (${BRUSHES.joinToString()})")
            val size = m.numOrNull("size")?.toFloat() ?: pre?.size ?: 8f; if (size !in 1f..80f) throw AgentError("الحجم $size خارج 1..80")
            val op = m.numOrNull("opacity")?.toFloat() ?: pre?.opacity ?: 1f; if (op !in 0.05f..1f) throw AgentError("الشفافية خارج 0.05..1")
            Act.Brush(tool, if (tool == "eraser") 0xFF000000.toInt() else color(m, "color", "#1A1A1A"), BrushLibrary.clampSketch(tool, size), op, pre?.hardness, pre?.id)
        }
        "line" -> Act.Line(points(m, "pts", 2), m.bool("closed"), m.bool("taper", true))
        "ellipse" -> Act.Ellipse(coord(m, "cx"), coord(m, "cy"), radius(m, "rx"), radius(m, "ry"), m.float("rot", 0f))
        "fill" -> Act.Fill(points(m, "pts", 3), color(m, "color"), m.float("opacity", 1f).coerceIn(0.05f, 1f))
        "fill_ellipse" -> Act.FillEllipse(coord(m, "cx"), coord(m, "cy"), radius(m, "rx"), radius(m, "ry"), m.float("rot", 0f), color(m, "color"), m.float("opacity", 1f).coerceIn(0.05f, 1f))
        "use" -> Act.Use(name(m))
        "revert" -> Act.Revert(name(m))
        "remove" -> Act.Remove(name(m))
        "frame_new" -> Act.NewFrame
        "frame_go" -> Act.GoFrame(m.int("index", 0).also { if (it !in 0..2000) throw AgentError("رقم الإطار خارج 0..2000") })
        else -> null
    }

    fun actJson(a: Act): Map<String, Any?> = when (a) {
        is Act.Part -> mapOf("t" to "part", "name" to a.name, "label" to a.label)
        is Act.Brush -> mapOf("t" to "brush", "tool" to a.tool, "color" to hex(a.color), "size" to a.size.toDouble(), "opacity" to a.opacity.toDouble()) + (a.preset?.let { mapOf("preset" to it) } ?: emptyMap())
        is Act.Line -> mapOf("t" to "line", "pts" to a.pts.map { listOf(it.first.toDouble(), it.second.toDouble()) }, "closed" to a.closed, "taper" to a.taper)
        is Act.Ellipse -> mapOf("t" to "ellipse", "cx" to a.cx.toDouble(), "cy" to a.cy.toDouble(), "rx" to a.rx.toDouble(), "ry" to a.ry.toDouble(), "rot" to a.rot.toDouble())
        is Act.Fill -> mapOf("t" to "fill", "pts" to a.pts.map { listOf(it.first.toDouble(), it.second.toDouble()) }, "color" to hex(a.color), "opacity" to a.opacity.toDouble())
        is Act.FillEllipse -> mapOf("t" to "fill_ellipse", "cx" to a.cx.toDouble(), "cy" to a.cy.toDouble(), "rx" to a.rx.toDouble(), "ry" to a.ry.toDouble(), "rot" to a.rot.toDouble(), "color" to hex(a.color), "opacity" to a.opacity.toDouble())
        is Act.Use -> mapOf("t" to "use", "name" to a.name)
        is Act.Revert -> mapOf("t" to "revert", "name" to a.name)
        is Act.Remove -> mapOf("t" to "remove", "name" to a.name)
        Act.NewFrame -> mapOf("t" to "frame_new")
        is Act.GoFrame -> mapOf("t" to "frame_go", "index" to a.index)
    }

    private fun hex(c: Int) = "#%08X".format(c)
}
