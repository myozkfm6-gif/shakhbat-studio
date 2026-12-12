package com.vibetoon.domain.project

class JsonException(message: String) : Exception(message)

/**
 * Минимальный JSON на чистом Kotlin: без Android и без внешних библиотек, поэтому одинаково
 * работает в приложении и в JVM-тестах. Объекты читаются как Map, массивы как List,
 * числа как Double, остальное: String, Boolean, null.
 */
object MiniJson {
    /**
     * Спринт 61: предел вложенности объектов и массивов. Повреждённый файл вида «[[[[…» (десятки тысяч скобок)
     * раньше переполнял стек разбора (StackOverflowError - не JsonException), и приложение падало при открытии
     * проекта или резервной копии. Настоящие проекты не глубже нескольких десятков уровней.
     */
    const val MAX_DEPTH = 200

    /** 0.4.4: имена полей не длиннее - общие для всего разбора. */
    private const val KEY_INTERN_MAX = 12

    fun parse(text: String): Any? = parse(text, null)

    /**
     * 0.4.4: «оживитель» объектов при разборе. [section] - ключ верхнего уровня, внутри которого объект, [depth] - его
     * глубина (корень - 1). Возвращает то, что встанет вместо объекта (например, готовый ключ анимации): у проекта с
     * сотнями тысяч ключей словари полей больше не держатся до конца разбора всего файла.
     */
    fun interface Reviver { fun revive(section: String, depth: Int, obj: Map<String, Any?>): Any? }

    fun parse(text: String, reviver: Reviver?): Any? {
        val p = Parser(text, reviver)
        p.skipWs()
        val v = p.value()
        p.skipWs()
        if (!p.atEnd()) throw JsonException("Лишние данные в позиции ${p.pos}")
        return v
    }

    /** Спринт 52: член объекта верхнего уровня - ключ и границы значения [valueStart, valueEnd) в исходном тексте. */
    class Member(val key: String, val keyStart: Int, val valueStart: Int, val valueEnd: Int)

    /**
     * Спринт 52: члены объекта верхнего уровня без разбора значений (вложенные объекты и массивы только пропускаются,
     * без выделения памяти) - заголовок проекта читается и правится, не разбирая весь project.json. Структура текста
     * проверяется целиком: обрезанный или битый файл - [JsonException].
     */
    fun topLevel(text: String): List<Member> {
        val p = Parser(text)
        p.skipWs()
        if (p.atEnd() || text[p.pos] != '{') throw JsonException("Ожидался объект")
        val out = p.members()
        p.skipWs()
        if (!p.atEnd()) throw JsonException("Лишние данные в позиции ${p.pos}")
        return out
    }

    fun stringify(v: Any?, pretty: Boolean = true): String {
        val sb = StringBuilder()
        write(sb, null, v, if (pretty) 0 else -1)
        return sb.toString()
    }

    /**
     * 0.4.4: тот же текст, что [stringify], но сразу в [out] (файл) кусками по [CHUNK] символов: большой проект с
     * анимированными сетками больше не собирает в памяти строку в сотни МБ и её копию в байтах.
     */
    fun writeTo(out: Appendable, v: Any?, pretty: Boolean = true) {
        val sb = StringBuilder(CHUNK + 1024)
        write(sb, out, v, if (pretty) 0 else -1)
        if (sb.isNotEmpty()) out.append(sb)
    }

    /** Размер куска потоковой записи (символов). */
    const val CHUNK = 64 * 1024

    /**
     * 0.4.4: значение пишется в одну строку без пробелов даже в «красивом» файле (ключи анимации, трансформации,
     * вершины сеток): у проекта с тысячами анимированных вершин отступы занимали больше половины project.json.
     */
    class Compact(val value: Any?)

    /** Отступ «совсем без пробелов» ([Compact]); -1 - прежний режим pretty = false (переводы строк без отступов). */
    private const val COMPACT = -2

    /** 0.4.4: короткая запись Float (как Float.toString: 0.1, а не 0.10000000149011612); NaN/бесконечность - 0. */
    fun floatText(f: Float): String = if (f.isNaN() || f.isInfinite()) "0" else f.toString()

    private fun write(sb: StringBuilder, sink: Appendable?, v: Any?, indent: Int) {
        if (sink != null && sb.length >= CHUNK) { sink.append(sb); sb.setLength(0) }
        when (v) {
            null -> sb.append("null")
            is Boolean -> sb.append(v)
            is Int, is Long -> sb.append(v.toString())
            is Float -> sb.append(floatText(v))
            is Number -> {
                val d = v.toDouble()
                sb.append(if (d.isNaN() || d.isInfinite()) "0" else d.toString())
            }
            is String -> quote(sb, v)
            is Compact -> write(sb, sink, v.value, COMPACT)   // ни пробелов, ни переводов строки
            is Map<*, *> -> {
                if (v.isEmpty()) { sb.append("{}"); return }
                sb.append('{')
                var first = true
                for ((k, value) in v) {
                    if (!first) sb.append(',')
                    first = false
                    newline(sb, indent + 1)
                    quote(sb, k.toString())
                    sb.append(if (indent >= 0) ": " else ":")
                    write(sb, sink, value, if (indent >= 0) indent + 1 else indent)
                }
                newline(sb, indent)
                sb.append('}')
            }
            is List<*> -> {
                if (v.isEmpty()) { sb.append("[]"); return }
                sb.append('[')
                var first = true
                for (item in v) {
                    if (!first) sb.append(',')
                    first = false
                    newline(sb, indent + 1)
                    write(sb, sink, item, if (indent >= 0) indent + 1 else indent)
                }
                newline(sb, indent)
                sb.append(']')
            }
            else -> quote(sb, v.toString())
        }
    }

    private fun newline(sb: StringBuilder, indent: Int) {
        if (indent < 0) return
        sb.append('\n')
        repeat(indent) { sb.append("  ") }
    }

    private fun quote(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c < ' ') sb.append("\\u%04x".format(c.code)) else sb.append(c)
            }
        }
        sb.append('"')
    }

    private class Parser(private val s: String, private val reviver: Reviver? = null) {
        private var section = ""
        var pos = 0
        /** 0.4.4: короткие имена полей («dx», «f», «ease»…) - один объект String на файл, а не на каждый ключ анимации. */
        private val keys = HashMap<String, String>()
        private var depth = 0

        private inline fun <T> nested(block: () -> T): T {
            if (++depth > MAX_DEPTH) { depth--; fail("Слишком глубокая вложенность") }
            try { return block() } finally { depth-- }
        }

        fun atEnd() = pos >= s.length

        fun skipWs() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }

        private fun fail(msg: String): Nothing = throw JsonException("$msg (позиция $pos)")

        fun value(): Any? {
            if (atEnd()) fail("Неожиданный конец")
            return when (val c = s[pos]) {
                '{' -> nested { obj() }
                '[' -> nested { arr() }
                '"' -> str()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> if (c == '-' || c.isDigit()) num() else fail("Неожиданный символ '$c'")
            }
        }

        /** Члены объекта (pos на «{»), значения пропускаются. */
        fun members(): List<Member> {
            pos++
            val out = ArrayList<Member>()
            skipWs()
            if (!atEnd() && s[pos] == '}') { pos++; return out }
            while (true) {
                skipWs()
                if (atEnd() || s[pos] != '"') fail("Ожидался ключ")
                val keyStart = pos
                val key = str().let { k -> if (k.length <= KEY_INTERN_MAX) keys.getOrPut(k) { k } else k }
                skipWs()
                if (atEnd() || s[pos++] != ':') fail("Ожидалось ':'")
                skipWs()
                val vs = pos
                skipValue()
                out += Member(key, keyStart, vs, pos)
                skipWs()
                if (atEnd()) fail("Объект не закрыт")
                when (s[pos++]) {
                    ',' -> continue
                    '}' -> return out
                    else -> fail("Ожидалась запятая или }")
                }
            }
        }

        /** Пропуск значения без построения объектов (проверка структуры - та же, что у [value]). */
        fun skipValue() {
            if (atEnd()) fail("Неожиданный конец")
            when (val c = s[pos]) {
                '{' -> nested {
                    pos++; skipWs()
                    if (!atEnd() && s[pos] == '}') { pos++; return }
                    while (true) {
                        skipWs()
                        if (atEnd() || s[pos] != '"') fail("Ожидался ключ")
                        skipString(); skipWs()
                        if (atEnd() || s[pos++] != ':') fail("Ожидалось ':'")
                        skipWs(); skipValue(); skipWs()
                        if (atEnd()) fail("Объект не закрыт")
                        when (s[pos++]) { ',' -> continue; '}' -> return; else -> fail("Ожидалась запятая или }") }
                    }
                }
                '[' -> nested {
                    pos++; skipWs()
                    if (!atEnd() && s[pos] == ']') { pos++; return }
                    while (true) {
                        skipWs(); skipValue(); skipWs()
                        if (atEnd()) fail("Массив не закрыт")
                        when (s[pos++]) { ',' -> continue; ']' -> return; else -> fail("Ожидалась запятая или ]") }
                    }
                }
                '"' -> skipString()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> if (c == '-' || c.isDigit()) { while (pos < s.length && (s[pos].isDigit() || s[pos] in "+-.eE")) pos++ } else fail("Неожиданный символ '$c'")
            }
        }

        private fun skipString() {
            pos++
            while (true) {
                if (atEnd()) fail("Строка не закрыта")
                when (s[pos++]) {
                    '"' -> return
                    '\\' -> { if (atEnd()) fail("Обрыв экранирования"); if (s[pos] == 'u') pos += 5 else pos++ }
                }
            }
        }

        private fun lit(word: String, v: Any?): Any? {
            if (!s.startsWith(word, pos)) fail("Ожидалось $word")
            pos += word.length
            return v
        }

        private fun num(): Double {
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] in "+-.eE")) pos++
            return s.substring(start, pos).toDoubleOrNull() ?: fail("Неверное число")
        }

        private fun str(): String {
            pos++ // открывающая кавычка
            // 0.4.4: строка без экранирования - одним substring, без StringBuilder на каждый символ
            var i = pos
            while (i < s.length) {
                val c = s[i]
                if (c == '"') { val out = s.substring(pos, i); pos = i + 1; return out }
                if (c == '\\') break
                i++
            }
            val sb = StringBuilder()

            while (true) {
                if (atEnd()) fail("Строка не закрыта")
                val c = s[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (atEnd()) fail("Обрыв экранирования")
                        when (val e = s[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > s.length) fail("Обрыв последовательности юникода")
                                sb.append(s.substring(pos, pos + 4).toIntOrNull(16)?.toChar() ?: fail("Неверная последовательность юникода"))
                                pos += 4
                            }
                            else -> fail("Неверное экранирование: $e")
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }

        private fun arr(): List<Any?> {
            pos++
            val out = ArrayList<Any?>()
            skipWs()
            if (!atEnd() && s[pos] == ']') { pos++; return out }
            while (true) {
                skipWs()
                out += value()
                skipWs()
                if (atEnd()) fail("Массив не закрыт")
                when (s[pos++]) {
                    ',' -> continue
                    ']' -> return out
                    else -> fail("Ожидалась запятая или ]")
                }
            }
        }

        private fun obj(): Any? {
            pos++
            val out = LinkedHashMap<String, Any?>()
            val top = depth == 1
            skipWs()
            if (!atEnd() && s[pos] == '}') { pos++; return revived(out) }
            while (true) {
                skipWs()
                if (atEnd() || s[pos] != '"') fail("Ожидался ключ")
                val key = str().let { k -> if (k.length <= KEY_INTERN_MAX) keys.getOrPut(k) { k } else k }
                skipWs()
                if (atEnd() || s[pos++] != ':') fail("Ожидалось ':'")
                skipWs()
                if (top) section = key
                out[key] = value()
                skipWs()
                if (atEnd()) fail("Объект не закрыт")
                when (s[pos++]) {
                    ',' -> continue
                    '}' -> return revived(out)
                    else -> fail("Ожидалась запятая или }")
                }
            }
        }

        private fun revived(out: Map<String, Any?>): Any? =
            if (reviver == null || depth <= 1) out else reviver.revive(section, depth, out)
    }
}
