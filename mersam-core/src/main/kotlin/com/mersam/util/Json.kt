package com.mersam.util

/**
 * قارئ وكاتب JSON صغير بلا اعتماديات، لملفات الإنتاج ولقراءة خطط النماذج بصرامة.
 * القيم: null، Boolean، Double، String، List<Any?>، Map<String, Any?>.
 */
object Json {
    class Error(msg: String) : Exception(msg)

    fun parse(s: String): Any? { val p = Parser(s); p.ws(); val v = p.value(); p.ws(); if (p.i != s.length) throw Error("نص زائد بعد نهاية JSON عند ${p.i}"); return v }

    /** يستخرج أول كائن JSON من رد نموذج قد يحيطه بكلام أو بعلامات ```json. */
    fun extractObject(text: String): Map<String, Any?> {
        val start = text.indexOf('{')
        if (start < 0) throw Error("لا يوجد كائن JSON في الرد")
        var depth = 0; var inStr = false; var esc = false
        for (i in start until text.length) {
            val c = text[i]
            if (inStr) { if (esc) esc = false else if (c == '\\') esc = true else if (c == '"') inStr = false; continue }
            when (c) { '"' -> inStr = true; '{' -> depth++; '}' -> { depth--; if (depth == 0) { @Suppress("UNCHECKED_CAST") return parse(text.substring(start, i + 1)) as Map<String, Any?> } } }
        }
        throw Error("كائن JSON غير مكتمل في الرد")
    }

    fun write(v: Any?, indent: Int = -1): String = StringBuilder().also { w(it, v, indent, 0) }.toString()

    private fun w(sb: StringBuilder, v: Any?, ind: Int, lvl: Int) {
        fun nl(l: Int) { if (ind >= 0) { sb.append('\n'); repeat(l * ind) { sb.append(' ') } } }
        when (v) {
            null -> sb.append("null")
            is Boolean -> sb.append(v)
            is Int, is Long -> sb.append(v)
            is Float -> sb.append(if (v.isFinite()) trim(v.toDouble()) else "0")
            is Double -> sb.append(if (v.isFinite()) trim(v) else "0")
            is Number -> sb.append(v.toDouble().let(::trim))
            is String -> str(sb, v)
            is Enum<*> -> str(sb, v.name)
            is Map<*, *> -> {
                sb.append('{'); var first = true
                for ((k, x) in v) { if (!first) sb.append(','); first = false; nl(lvl + 1); str(sb, k.toString()); sb.append(if (ind >= 0) ": " else ":"); w(sb, x, ind, lvl + 1) }
                if (!first) nl(lvl); sb.append('}')
            }
            is Iterable<*> -> {
                sb.append('['); var first = true
                for (x in v) { if (!first) sb.append(','); first = false; nl(lvl + 1); w(sb, x, ind, lvl + 1) }
                if (!first) nl(lvl); sb.append(']')
            }
            else -> str(sb, v.toString())
        }
    }

    private fun trim(d: Double): String = if (d == Math.floor(d) && kotlin.math.abs(d) < 1e15) d.toLong().toString() else d.toString()

    private fun str(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) when (c) {
            '"' -> sb.append("\\\""); '\\' -> sb.append("\\\\"); '\n' -> sb.append("\\n"); '\r' -> sb.append("\\r"); '\t' -> sb.append("\\t")
            else -> if (c < ' ') sb.append(String.format("\\u%04x", c.code)) else sb.append(c)
        }
        sb.append('"')
    }

    private class Parser(val s: String) {
        var i = 0
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun value(): Any? {
            if (i >= s.length) throw Error("نهاية غير متوقعة")
            return when (s[i]) {
                '{' -> obj(); '[' -> arr(); '"' -> string()
                't' -> lit("true", true); 'f' -> lit("false", false); 'n' -> lit("null", null)
                else -> num()
            }
        }
        fun lit(w: String, v: Any?): Any? { if (!s.startsWith(w, i)) throw Error("قيمة غير صالحة عند $i"); i += w.length; return v }
        fun num(): Double {
            val st = i
            while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
            return s.substring(st, i).toDoubleOrNull() ?: throw Error("رقم غير صالح عند $st")
        }
        fun string(): String {
            i++; val sb = StringBuilder()
            while (true) {
                if (i >= s.length) throw Error("نص غير مغلق")
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> { val e = s[i++]; when (e) { 'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> sb.append('\r'); 'b' -> sb.append('\b'); 'f' -> sb.append('\u000c'); 'u' -> { sb.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }; else -> sb.append(e) } }
                    else -> sb.append(c)
                }
            }
        }
        fun arr(): List<Any?> {
            i++; val out = ArrayList<Any?>(); ws()
            if (s[i] == ']') { i++; return out }
            while (true) { ws(); out += value(); ws(); when (s.getOrNull(i)) { ',' -> i++; ']' -> { i++; return out }; else -> throw Error("متوقع , أو ] عند $i") } }
        }
        fun obj(): Map<String, Any?> {
            i++; val out = LinkedHashMap<String, Any?>(); ws()
            if (s[i] == '}') { i++; return out }
            while (true) {
                ws(); if (s.getOrNull(i) != '"') throw Error("متوقع اسم حقل عند $i")
                val k = string(); ws(); if (s.getOrNull(i) != ':') throw Error("متوقع : عند $i"); i++; ws()
                out[k] = value(); ws()
                when (s.getOrNull(i)) { ',' -> i++; '}' -> { i++; return out }; else -> throw Error("متوقع , أو } عند $i") }
            }
        }
    }
}

/** قراءة آمنة لحقول خريطة JSON. */
@Suppress("UNCHECKED_CAST")
class JObj(val m: Map<String, Any?>) {
    fun str(k: String, d: String = "") = (m[k] as? String) ?: d
    fun strOrNull(k: String) = m[k] as? String
    fun num(k: String, d: Double = 0.0) = (m[k] as? Number)?.toDouble() ?: (m[k] as? String)?.toDoubleOrNull() ?: d
    fun numOrNull(k: String): Double? = (m[k] as? Number)?.toDouble() ?: (m[k] as? String)?.toDoubleOrNull()
    fun float(k: String, d: Float = 0f) = num(k, d.toDouble()).toFloat()
    fun int(k: String, d: Int = 0) = num(k, d.toDouble()).toInt()
    fun bool(k: String, d: Boolean = false) = (m[k] as? Boolean) ?: d
    fun obj(k: String) = (m[k] as? Map<String, Any?>)?.let(::JObj)
    fun list(k: String): List<Any?> = (m[k] as? List<Any?>) ?: emptyList()
    fun objs(k: String): List<JObj> = list(k).mapNotNull { (it as? Map<String, Any?>)?.let(::JObj) }
    fun strs(k: String): List<String> = list(k).mapNotNull { it as? String }
}
