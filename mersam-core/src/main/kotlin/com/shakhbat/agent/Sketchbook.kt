package com.shakhbat.agent

import com.mersam.util.JObj
import com.mersam.util.Json
import com.shakhbat.dcp.Doc
import com.shakhbat.dcp.Group
import com.shakhbat.dcp.Op
import com.shakhbat.dcp.Pt
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * فعل واحد يصدره الوكيل (نموذج اللغة). ليس كود: بيانات منظمة يتحقق منها [AgentProtocol] ثم يحولها [Sketchbook]
 * لأوامر DCP. الإحداثيات بفضاء ثابت 0..1000 على عرض اللوحة وطولها (مستقل عن مقاسها الحقيقي).
 */
sealed class Act {
    /** يبدأ (أو يعيد رسم) جزء مسمى: كل جزء بطبقته، وهو وحدة التعديل والتراجع. */
    data class Part(val name: String, val label: String) : Act()
    data class Brush(val tool: String, val color: Int, val size: Float, val opacity: Float, val hardness: Float? = null, val preset: String? = null) : Act()
    /** خط حر يمر بالنقاط (ينعّم بمنحنى)، مع تدرج ضغط إذا [taper]. */
    data class Line(val pts: List<Pair<Float, Float>>, val closed: Boolean, val taper: Boolean) : Act()
    data class Ellipse(val cx: Float, val cy: Float, val rx: Float, val ry: Float, val rot: Float) : Act()
    /** تعبئة شكل مغلق بلون. */
    data class Fill(val pts: List<Pair<Float, Float>>, val color: Int, val opacity: Float) : Act()
    data class FillEllipse(val cx: Float, val cy: Float, val rx: Float, val ry: Float, val rot: Float, val color: Int, val opacity: Float) : Act()
    /** يكمل على جزء موجود بدون ما يمسحه (مثلاً إطارات تحريك جديدة بدور لاحق). */
    data class Use(val name: String) : Act()
    /** يرجع الجزء لإصداره السابق. */
    data class Revert(val name: String) : Act()
    /** يمسح الجزء. */
    data class Remove(val name: String) : Act()
    /** إطار تحريك جديد (بعد الحالي) على طبقة الجزء الحالي. */
    object NewFrame : Act()
    data class GoFrame(val index: Int) : Act()
}

/**
 * دفتر الرسم: ذاكرة اللوحة الي يشتغل عليها الوكيل. يحفظ لكل جزء طبقته وكل إصداراته (حتى «رجّع الفم مثل قبل»
 * يرجع الإصدار السابق للفم وحده). يترجم أفعال كل دور لمستند DCP يعيد استخدام الطبقات الموجودة.
 */
class Sketchbook(val width: Int = 1080, val height: Int = 1080) {
    class Part(val name: String, var label: String, val key: String, val versions: MutableList<List<Act>> = ArrayList())

    val parts = LinkedHashMap<String, Part>()
    private var layerSeq = 0
    var frames = 1; private set
    var turn = 0; private set

    /** لوحة جديدة: ينسى الأجزاء (الرسمة القديمة تبقى بمشروعها ودفترها المحفوظ). */
    fun reset() { parts.clear(); layerSeq = 0; frames = 1; turn = 0 }

    private fun sx(x: Float) = (x.coerceIn(0f, 1000f) / 1000f) * width
    private fun sy(y: Float) = (y.coerceIn(0f, 1000f) / 1000f) * height

    /** ينتج مستند الدور، أو null إذا ماكو أي فعل رسم. [knownLayers] = مفاتيح الطبقات الموجودة أصلاً. */
    fun compile(acts: List<Act>, taskId: String): Doc? {
        if (acts.isEmpty()) return null
        turn++
        val ops = ArrayList<Op>(); val groups = LinkedHashMap<String, Group>()
        var seq = 0
        var cur: Part? = null
        var curActs: MutableList<Act>? = null
        val touched = HashSet<String>()
        var brushSet = false

        fun group(p: Part) = groups.getOrPut(p.key) { Group(p.key, p.name, p.label) }
        fun begin(p: Part, clear: Boolean) {
            group(p)
            ops += Op.UseLayer(++seq, p.key, p.key); if (clear) ops += Op.ClearLayer(++seq, p.key, p.key)
            brushSet = false
        }
        fun emit(p: Part, a: Act) {
            val g = p.key
            when (a) {
                is Act.Brush -> { ops += brushOp(++seq, g, a); brushSet = true }
                is Act.Line, is Act.Ellipse -> {
                    if (!brushSet) { ops += brushOp(++seq, g, DEFAULT_BRUSH); brushSet = true }
                    val pts = if (a is Act.Line) lineStroke(a) else ellipseStroke(a as Act.Ellipse)
                    if (pts.size >= 2) ops += Op.Stroke(++seq, g, pts)
                }
                is Act.Fill -> polyOf(a.pts)?.let { ops += Op.Lasso(++seq, g, it, a.color, a.opacity) }
                is Act.FillEllipse -> ops += Op.Lasso(++seq, g, ellipsePoly(a.cx, a.cy, a.rx, a.ry, a.rot), a.color, a.opacity)
                is Act.NewFrame -> { ops += Op.Frame(++seq, g, "new"); frames++ }
                is Act.GoFrame -> ops += Op.Frame(++seq, g, "go", a.index.coerceIn(0, 2000))
                else -> Unit
            }
        }
        fun replay(p: Part, v: List<Act>) { for (a in v) emit(p, a) }

        for (a in acts) when (a) {
            is Act.Part -> {
                val existing = parts[a.name]
                val p = existing ?: Part(a.name, a.label.ifBlank { a.name }, "p${++layerSeq}").also { parts[a.name] = it }
                if (a.label.isNotBlank()) p.label = a.label
                // أول مرة بهذا الدور: جزء موجود ينمسح ويبدأ إصدار جديد؛ جزء جديد ياخذ طبقة جديدة
                if (touched.add(a.name)) {
                    val isNew = existing == null || p.versions.isEmpty()
                    if (isNew) { group(p); ops += Op.NewLayer(++seq, p.key, p.key, p.label); brushSet = false }
                    else begin(p, clear = true)
                    curActs = ArrayList<Act>().also { p.versions += it }
                } else { begin(p, clear = false); curActs = p.versions.lastOrNull() as? MutableList<Act> }
                cur = p
            }
            is Act.Use -> {
                val p = parts[a.name] ?: continue
                begin(p, clear = false); touched += p.name
                curActs = p.versions.lastOrNull() as? MutableList<Act> ?: ArrayList<Act>().also { p.versions += it }
                cur = p
            }
            is Act.Revert -> {
                val p = parts[a.name] ?: continue
                if (p.versions.size < 2) continue
                p.versions.removeAt(p.versions.size - 1)
                begin(p, clear = true); replay(p, p.versions.last())
                touched += p.name; cur = null; curActs = null
            }
            is Act.Remove -> {
                val p = parts[a.name] ?: continue
                begin(p, clear = true); p.versions += ArrayList<Act>()
                touched += p.name; cur = null; curActs = null
            }
            else -> {
                val p = cur ?: run {
                    // رسم بدون جزء مسمى: جزء عام
                    val q = parts.getOrPut("رسم") { Part("رسم", "رسم", "p${++layerSeq}") }
                    if (touched.add(q.name)) {
                        if (q.versions.isEmpty()) { group(q); ops += Op.NewLayer(++seq, q.key, q.key, q.label) } else begin(q, clear = true)
                        curActs = ArrayList<Act>().also { q.versions += it }
                    } else { begin(q, clear = false); curActs = q.versions.lastOrNull() as? MutableList<Act> }
                    cur = q; q
                }
                (curActs ?: ArrayList<Act>().also { curActs = it; p.versions += it }).add(a)
                emit(p, a)
            }
        }
        if (ops.isEmpty()) return null
        ops += Op.Checkpoint(++seq, ops.last().group, "دور $turn")
        return Doc(taskId, "sketch", width, height, groups.values.toList(), ops)
    }

    /** مفاتيح الطبقات الي أنشأتها أدوار سابقة (للمتحقق). */
    fun layerKeys(): Set<String> = parts.values.filter { it.versions.isNotEmpty() }.map { it.key }.toSet()

    /** وصف مختصر لحالة اللوحة يُرسل للنموذج حتى يعرف شنو مرسوم ووين. */
    fun describe(): String {
        if (parts.isEmpty()) return "اللوحة فارغة تماماً."
        return buildString {
            append("الأجزاء المرسومة (الإحداثيات 0..1000):\n")
            for (p in parts.values) {
                val v = p.versions.lastOrNull().orEmpty()
                if (v.isEmpty()) { append("- ${p.name} «${p.label}»: ممسوح\n"); continue }
                val b = bbox(v)
                val colors = v.mapNotNull { when (it) { is Act.Fill -> it.color; is Act.FillEllipse -> it.color; is Act.Brush -> it.color; else -> null } }
                    .distinct().take(4).joinToString(" ") { "#%06X".format(it and 0xFFFFFF) }
                append("- ${p.name} «${p.label}»: إصدار ${p.versions.size}")
                if (b != null) append("، المكان [${b[0].toInt()},${b[1].toInt()} → ${b[2].toInt()},${b[3].toInt()}]")
                if (colors.isNotBlank()) append("، ألوان $colors")
                append("، ${v.count { it is Act.Line || it is Act.Ellipse }} خط و${v.count { it is Act.Fill || it is Act.FillEllipse }} تعبئة\n")
            }
            if (frames > 1) append("إطارات التحريك: $frames\n")
        }
    }

    private fun bbox(v: List<Act>): FloatArray? {
        var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
        fun add(x: Float, y: Float) { x0 = min(x0, x); y0 = min(y0, y); x1 = max(x1, x); y1 = max(y1, y) }
        for (a in v) when (a) {
            is Act.Line -> a.pts.forEach { add(it.first, it.second) }
            is Act.Fill -> a.pts.forEach { add(it.first, it.second) }
            is Act.Ellipse -> { add(a.cx - a.rx, a.cy - a.ry); add(a.cx + a.rx, a.cy + a.ry) }
            is Act.FillEllipse -> { add(a.cx - a.rx, a.cy - a.ry); add(a.cx + a.rx, a.cy + a.ry) }
            else -> Unit
        }
        return if (x0 > x1) null else floatArrayOf(x0, y0, x1, y1)
    }

    // ------------------------------------------------------------ تحويل الأشكال لضربات حرة

    private fun brushOp(seq: Int, g: String, b: Act.Brush): Op.Brush {
        val k = width / 1000f
        return when (b.tool) {
            "eraser" -> Op.Brush(seq, g, "eraser", 0xFF000000.toInt(), b.size * k, 1f, b.hardness ?: 0.9f)
            // السكتش: خط القلم الرصاص ما يتجاوز 5 بكسل على اللوحة الحقيقية مهما كان حجمها
            "pencil" -> Op.Brush(seq, g, "brush", b.color, (b.size * k).coerceAtMost(BrushLibrary.SKETCH_MAX_PX), (b.opacity * 0.85f).coerceIn(0.05f, 1f), b.hardness ?: 0.45f)
            "marker" -> Op.Brush(seq, g, "brush", b.color, b.size * k, (b.opacity * 0.9f).coerceIn(0.05f, 1f), b.hardness ?: 0.7f)
            else -> Op.Brush(seq, g, "brush", b.color, b.size * k, b.opacity.coerceIn(0.05f, 1f), b.hardness ?: 0.9f)
        }
    }

    /** منحنى Catmull-Rom يمر بالنقاط، بعينات كل ~5 بكسل، وضغط يدق بالأطراف إذا [Act.Line.taper]. */
    private fun lineStroke(a: Act.Line): List<Pt> {
        val src = a.pts.map { sx(it.first) to sy(it.second) }
        if (src.size < 2) return emptyList()
        val pts = if (a.closed) src + src.first() else src
        val out = ArrayList<Pair<Float, Float>>()
        for (i in 0 until pts.size - 1) {
            val p0 = pts[if (i == 0) (if (a.closed) pts.size - 2 else 0) else i - 1]
            val p1 = pts[i]; val p2 = pts[i + 1]
            val p3 = pts[if (i + 2 < pts.size) i + 2 else (if (a.closed) 1 else pts.size - 1)]
            val n = (hypot(p2.first - p1.first, p2.second - p1.second) / 5f).toInt().coerceIn(1, 60)
            for (s in 0 until n) {
                val t = s / n.toFloat(); val t2 = t * t; val t3 = t2 * t
                fun cr(a0: Float, a1: Float, a2: Float, a3: Float) = 0.5f * (2 * a1 + (-a0 + a2) * t + (2 * a0 - 5 * a1 + 4 * a2 - a3) * t2 + (-a0 + 3 * a1 - 3 * a2 + a3) * t3)
                out += cr(p0.first, p1.first, p2.first, p3.first) to cr(p0.second, p1.second, p2.second, p3.second)
            }
        }
        out += pts.last()
        val m = out.size
        return out.take(com.shakhbat.dcp.Validator.MAX_POINTS).mapIndexed { i, (x, y) ->
            val u = if (m > 1) i / (m - 1f) else 0f
            val p = if (a.taper && !a.closed) (0.35f + 0.65f * sin(PI * u).toFloat()) else 0.85f + 0.1f * sin(u * 6f)
            Pt(x, y, p.coerceIn(0.05f, 1f), i * 8)
        }
    }

    /** بيضوي مرسوم باليد: لفة كاملة ويا تداخل بسيط بالنهاية، وضغط يدق ببداية ونهاية اللفة. */
    private fun ellipseStroke(e: Act.Ellipse): List<Pt> {
        val n = ((e.rx + e.ry) / 6f).toInt().coerceIn(24, 120)
        val total = 2 * PI + 0.25
        val a0 = -PI / 2 + 0.2
        val cr = cos(e.rot * PI / 180); val sr = sin(e.rot * PI / 180)
        return (0..n).map { i ->
            val t = a0 + total * i / n
            val x = e.rx * cos(t); val y = e.ry * sin(t)
            val u = i / n.toFloat()
            Pt(sx((e.cx + x * cr - y * sr).toFloat()), sy((e.cy + x * sr + y * cr).toFloat()), (0.4f + 0.6f * sin(PI * u).toFloat()).coerceIn(0.05f, 1f), i * 8)
        }
    }

    private fun ellipsePoly(cx: Float, cy: Float, rx: Float, ry: Float, rot: Float): FloatArray {
        val n = 40; val cr = cos(rot * PI / 180); val sr = sin(rot * PI / 180)
        val out = FloatArray(n * 2)
        for (i in 0 until n) {
            val t = 2 * PI * i / n; val x = rx * cos(t); val y = ry * sin(t)
            out[i * 2] = sx((cx + x * cr - y * sr).toFloat()); out[i * 2 + 1] = sy((cy + x * sr + y * cr).toFloat())
        }
        return out
    }

    private fun polyOf(pts: List<Pair<Float, Float>>): FloatArray? {
        if (pts.size < 3) return null
        val out = FloatArray(pts.size * 2)
        pts.forEachIndexed { i, (x, y) -> out[i * 2] = sx(x); out[i * 2 + 1] = sy(y) }
        return out
    }

    // ------------------------------------------------------------ الحفظ

    fun toJson(): String = Json.write(mapOf(
        "w" to width, "h" to height, "seq" to layerSeq, "frames" to frames, "turn" to turn,
        "parts" to parts.values.map { p -> mapOf("name" to p.name, "label" to p.label, "key" to p.key, "versions" to p.versions.map { v -> v.map(AgentProtocol::actJson) }) },
    ))

    companion object {
        val DEFAULT_BRUSH = Act.Brush("pen", 0xFF1A1A1A.toInt(), 8f, 1f)

        @Suppress("UNCHECKED_CAST")
        fun parse(json: String): Sketchbook {
            val o = JObj(Json.parse(json) as Map<String, Any?>)
            val s = Sketchbook(o.int("w", 1080), o.int("h", 1080))
            s.layerSeq = o.int("seq"); s.frames = o.int("frames", 1); s.turn = o.int("turn")
            for (p in o.objs("parts")) {
                val part = Part(p.str("name"), p.str("label"), p.str("key"))
                for (v in p.list("versions")) part.versions += ((v as? List<Any?>) ?: emptyList()).mapNotNull { (it as? Map<String, Any?>)?.let { m -> AgentProtocol.act(JObj(m)) } }
                s.parts[part.name] = part
            }
            return s
        }
    }
}
