package com.shakhbat.dcp

import com.mersam.util.JObj
import com.mersam.util.Json
import kotlin.math.abs

/**
 * بروتوكول أوامر الرسم (Drawing Command Protocol) — الإصدار 1.
 *
 * النموذج أو المخطِّط المحلي يصدر بيانات منظمة فقط، والتطبيق يتحقق منها ثم ينفذها بأدوات المحرك الحقيقية.
 * لا يوجد أمر لتنفيذ كود حر: كل أمر واحد من الأنواع المعرّفة هنا، وغيره يُرفض.
 * الإحداثيات بإحداثيات المستند (بكسل اللوحة)، لا الشاشة.
 */
const val DCP_VERSION = 1

/** نقطة مسار: الموضع والضغط (0..1) والزمن منذ بداية الضربة بالمللي ثانية، والميل إن عُرف. */
data class Pt(val x: Float, val y: Float, val p: Float = 1f, val t: Int = 0, val tilt: Float? = null)

/** مجموعة: وحدة التراجع والتصحيح الموضعي (منطقة من الرسمة على طبقتها). */
data class Group(val id: String, val region: String, val label: String)

sealed class Op {
    abstract val seq: Int
    abstract val group: String
    abstract val code: String

    /** طبقة جديدة يُشار إليها بالمفتاح [key] بعدها. */
    data class NewLayer(override val seq: Int, override val group: String, val key: String, val label: String) : Op() { override val code get() = "layer.new" }
    /** اختيار طبقة سبق إنشاؤها للرسم عليها. */
    data class UseLayer(override val seq: Int, override val group: String, val key: String) : Op() { override val code get() = "layer.use" }
    data class SetVisible(override val seq: Int, override val group: String, val key: String, val visible: Boolean) : Op() { override val code get() = "layer.visible" }
    data class ClearLayer(override val seq: Int, override val group: String, val key: String) : Op() { override val code get() = "layer.clear" }
    /** الأداة: "brush" أو "eraser"، واللون ARGB والحجم والشفافية والصلابة. */
    data class Brush(override val seq: Int, override val group: String, val tool: String, val color: Int, val size: Float, val opacity: Float, val hardness: Float) : Op() { override val code get() = "tool.brush" }
    data class Stroke(override val seq: Int, override val group: String, val pts: List<Pt>) : Op() { override val code get() = "stroke" }
    /** تلوين شكل مغلق بالحبل: [poly] أزواج x,y. */
    data class Lasso(override val seq: Int, override val group: String, val poly: FloatArray, val color: Int, val opacity: Float) : Op() {
        override val code get() = "fill.lasso"
        override fun equals(other: Any?) = other is Lasso && other.seq == seq && other.group == group && other.poly.contentEquals(poly) && other.color == color && other.opacity == opacity
        override fun hashCode() = seq * 31 + poly.contentHashCode()
    }
    /** نقطة حفظ: يُحفظ عندها تقدم المهمة حتى تُستكمل لاحقاً. */
    data class Checkpoint(override val seq: Int, override val group: String, val label: String) : Op() { override val code get() = "checkpoint" }

    /** إطار تحريك على الطبقة المختارة: «new» إطار فارغ بعد الحالي، أو «go» الانتقال للإطار [index] (من 0). */
    data class Frame(override val seq: Int, override val group: String, val action: String, val index: Int = 0) : Op() { override val code get() = "frame" }

    companion object { val CODES = listOf("layer.new", "layer.use", "layer.visible", "layer.clear", "tool.brush", "stroke", "fill.lasso", "frame", "checkpoint") }
}

/** مستند أوامر: مهمة واحدة على لوحة واحدة. [revision] إصدار المستند (يزيد مع كل تصحيح). */
class Doc(
    val taskId: String,
    val documentId: String,
    val width: Int,
    val height: Int,
    val groups: List<Group>,
    val ops: List<Op>,
    val revision: Int = 1,
    val version: Int = DCP_VERSION,
) {
    fun group(id: String) = groups.firstOrNull { it.id == id }
    fun opsOf(groupId: String) = ops.filter { it.group == groupId }
    val strokes get() = ops.count { it is Op.Stroke }
    val fills get() = ops.count { it is Op.Lasso }

    fun toJson(): String = Json.write(mapOf(
        "dcp" to version, "task" to taskId, "document" to documentId, "revision" to revision,
        "canvas" to mapOf("w" to width, "h" to height),
        "groups" to groups.map { mapOf("id" to it.id, "region" to it.region, "label" to it.label) },
        "ops" to ops.map { opJson(it) },
    ))

    companion object {
        /** يقرأ مستنداً من JSON. أي أمر بنوع غير معروف يجعل القراءة تفشل برسالة واضحة (لا يُتجاهل بصمت). */
        fun parse(text: String): Doc {
            @Suppress("UNCHECKED_CAST")
            val o = JObj(Json.parse(text) as? Map<String, Any?> ?: throw DcpError("المستند ليس كائن JSON"))
            val canvas = o.obj("canvas") ?: throw DcpError("ينقص حقل canvas")
            val ops = o.objs("ops").mapIndexed { i, j -> parseOp(j, i) }
            return Doc(o.str("task"), o.str("document"), canvas.int("w"), canvas.int("h"),
                o.objs("groups").map { Group(it.str("id"), it.str("region", "other"), it.str("label")) }, ops,
                o.int("revision", 1), o.int("dcp", -1))
        }

        private fun parseOp(j: JObj, i: Int): Op {
            val seq = j.int("seq", -1); val g = j.str("group")
            return when (val code = j.str("op")) {
                "layer.new" -> Op.NewLayer(seq, g, j.str("layer"), j.str("name"))
                "layer.use" -> Op.UseLayer(seq, g, j.str("layer"))
                "layer.visible" -> Op.SetVisible(seq, g, j.str("layer"), j.bool("visible", true))
                "layer.clear" -> Op.ClearLayer(seq, g, j.str("layer"))
                "tool.brush" -> Op.Brush(seq, g, j.str("tool", "brush"), parseColor(j.str("color", "#FF000000")), j.float("size", 8f), j.float("opacity", 1f), j.float("hardness", 0.9f))
                "stroke" -> Op.Stroke(seq, g, j.list("pts").map { p ->
                    val a = (p as? List<*>)?.map { (it as? Number)?.toFloat() } ?: throw DcpError("نقطة غير صالحة بالأمر $seq")
                    Pt(a.getOrNull(0) ?: Float.NaN, a.getOrNull(1) ?: Float.NaN, a.getOrNull(2) ?: 1f, a.getOrNull(3)?.toInt() ?: 0, a.getOrNull(4))
                })
                "fill.lasso" -> Op.Lasso(seq, g, j.list("poly").map { (it as? Number)?.toFloat() ?: Float.NaN }.toFloatArray(), parseColor(j.str("color", "#FF000000")), j.float("opacity", 1f))
                "checkpoint" -> Op.Checkpoint(seq, g, j.str("label"))
                "frame" -> Op.Frame(seq, g, j.str("action", "new"), j.int("index", 0))
                else -> throw DcpError("أمر غير معروف «$code» في الموضع ${i + 1}: البروتوكول لا يقبل إلا ${Op.CODES.joinToString("، ")}")
            }
        }

        fun opJson(o: Op): Map<String, Any?> {
            val base = linkedMapOf<String, Any?>("seq" to o.seq, "op" to o.code, "group" to o.group)
            when (o) {
                is Op.NewLayer -> { base["layer"] = o.key; base["name"] = o.label }
                is Op.UseLayer -> base["layer"] = o.key
                is Op.SetVisible -> { base["layer"] = o.key; base["visible"] = o.visible }
                is Op.ClearLayer -> base["layer"] = o.key
                is Op.Brush -> { base["tool"] = o.tool; base["color"] = colorHex(o.color); base["size"] = r2(o.size); base["opacity"] = r2(o.opacity); base["hardness"] = r2(o.hardness) }
                is Op.Stroke -> base["pts"] = o.pts.map { listOf(r2(it.x), r2(it.y), r2(it.p), it.t) }
                is Op.Lasso -> { base["poly"] = o.poly.map { r2(it) }; base["color"] = colorHex(o.color); base["opacity"] = r2(o.opacity) }
                is Op.Checkpoint -> base["label"] = o.label
                is Op.Frame -> { base["action"] = o.action; base["index"] = o.index }
            }
            return base
        }

        private fun r2(f: Float) = Math.round(f * 100.0) / 100.0
        fun colorHex(c: Int) = "#%08X".format(c)
        fun parseColor(s: String): Int {
            val h = s.trim().removePrefix("#")
            val v = h.toLongOrNull(16) ?: throw DcpError("لون غير صالح «$s»")
            return when (h.length) { 6 -> (0xFF000000L or v).toInt(); 8 -> v.toInt(); else -> throw DcpError("لون غير صالح «$s»") }
        }
    }
}

class DcpError(msg: String) : Exception(msg)

/** مشكلة تحقق: رقم الأمر والسبب بالعربي. */
data class Problem(val seq: Int, val ar: String)

/**
 * المتحقق: لا يصل للمحرك إلا مستند سليم. يفحص الإصدار والمقاس وتسلسل الأرقام (منع التكرار) ووجود الطبقة قبل
 * استخدامها واختيار الأداة قبل الرسم وحدود اللوحة وقيم الحجم والشفافية والضغط وحدود عدد النقاط.
 */
object Validator {
    const val MAX_OPS = 30000
    const val MAX_POINTS = 4000
    val TOOLS = setOf("brush", "eraser")

    /** [knownLayers] طبقات أنشأها مستند سابق (للتصحيح الموضعي الذي يعيد استخدام طبقات موجودة). */
    fun check(d: Doc, knownLayers: Set<String> = emptySet()): List<Problem> {
        val out = ArrayList<Problem>()
        fun bad(seq: Int, ar: String) { if (out.size < 50) out += Problem(seq, ar) }
        if (d.version != DCP_VERSION) bad(0, "إصدار البروتوكول ${d.version} غير مدعوم (المدعوم $DCP_VERSION)")
        if (d.width !in 16..8192 || d.height !in 16..8192) bad(0, "مقاس اللوحة ${d.width}×${d.height} خارج الحدود")
        if (d.ops.size > MAX_OPS) bad(0, "عدد الأوامر ${d.ops.size} أكبر من الحد $MAX_OPS")
        val mx = d.width * 0.02f; val my = d.height * 0.02f
        fun inside(x: Float, y: Float) = x.isFinite() && y.isFinite() && x >= -mx && y >= -my && x <= d.width + mx && y <= d.height + my
        val groups = d.groups.map { it.id }.toSet()
        val layers = HashSet<String>(knownLayers)
        var layerSelected = false
        var brush: Op.Brush? = null
        var last = 0
        for (o in d.ops) {
            if (o.seq <= last) bad(o.seq, "رقم التسلسل ${o.seq} مكرر أو غير متزايد (بعد $last)")
            last = maxOf(last, o.seq)
            if (o.group !in groups) bad(o.seq, "المجموعة «${o.group}» غير معرّفة")
            when (o) {
                is Op.NewLayer -> { if (o.key.isBlank()) bad(o.seq, "مفتاح الطبقة فارغ"); if (!layers.add(o.key)) bad(o.seq, "الطبقة «${o.key}» معرّفة مرتين"); layerSelected = true }
                is Op.UseLayer -> { if (o.key !in layers) bad(o.seq, "الطبقة «${o.key}» تُستخدم قبل إنشائها"); layerSelected = true }
                is Op.SetVisible -> if (o.key !in layers) bad(o.seq, "الطبقة «${o.key}» غير موجودة")
                is Op.ClearLayer -> if (o.key !in layers) bad(o.seq, "الطبقة «${o.key}» غير موجودة")
                is Op.Brush -> {
                    if (o.tool !in TOOLS) bad(o.seq, "الأداة «${o.tool}» غير موجودة بالمحرك")
                    if (!(o.size in 0.5f..400f)) bad(o.seq, "حجم الفرشاة ${o.size} خارج 0.5..400")
                    if (!(o.opacity in 0.05f..1f)) bad(o.seq, "الشفافية ${o.opacity} خارج 0.05..1")
                    if (!(o.hardness in 0f..1f)) bad(o.seq, "الصلابة ${o.hardness} خارج 0..1")
                    if (o.tool == "brush" && (o.color ushr 24) == 0) bad(o.seq, "لون الفرشاة شفاف تماماً")
                    brush = o
                }
                is Op.Stroke -> {
                    if (!layerSelected) bad(o.seq, "ضربة قبل اختيار طبقة")
                    if (brush == null) bad(o.seq, "ضربة قبل اختيار الأداة")
                    if (o.pts.size !in 2..MAX_POINTS) bad(o.seq, "عدد نقاط الضربة ${o.pts.size} خارج 2..$MAX_POINTS")
                    o.pts.firstOrNull { !inside(it.x, it.y) }?.let { bad(o.seq, "نقطة (${it.x}, ${it.y}) خارج اللوحة") }
                    o.pts.firstOrNull { !(it.p in 0f..1f) }?.let { bad(o.seq, "ضغط ${it.p} خارج 0..1") }
                }
                is Op.Lasso -> {
                    if (!layerSelected) bad(o.seq, "تلوين قبل اختيار طبقة")
                    val n = o.poly.size / 2
                    if (o.poly.size % 2 != 0 || n !in 3..MAX_POINTS) bad(o.seq, "شكل التلوين يحتاج 3..$MAX_POINTS نقطة")
                    for (i in 0 until n) if (!inside(o.poly[i * 2], o.poly[i * 2 + 1])) { bad(o.seq, "حد التلوين خارج اللوحة"); break }
                    if (!(o.opacity in 0.05f..1f)) bad(o.seq, "شفافية التلوين ${o.opacity} خارج 0.05..1")
                    if (n >= 3 && area(o.poly) < 1f) bad(o.seq, "شكل التلوين منهار (مساحته صفر)")
                }
                is Op.Checkpoint -> Unit
                is Op.Frame -> {
                    if (o.action !in setOf("new", "go")) bad(o.seq, "أمر الإطار «${o.action}» غير معروف (new أو go)")
                    if (o.index !in 0..2000) bad(o.seq, "رقم الإطار ${o.index} خارج 0..2000")
                    if (!layerSelected) bad(o.seq, "إطار قبل اختيار طبقة")
                }
            }
        }
        return out
    }

    fun area(xy: FloatArray): Float {
        var a = 0f; val n = xy.size / 2
        for (i in 0 until n) { val j = (i + 1) % n; a += xy[i * 2] * xy[j * 2 + 1] - xy[j * 2] * xy[i * 2 + 1] }
        return abs(a) / 2f
    }
}
