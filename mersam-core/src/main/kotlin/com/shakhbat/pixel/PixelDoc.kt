package com.shakhbat.pixel

import com.mersam.util.JObj
import com.mersam.util.Json

/**
 * محرك البكسل الحقيقي: كل خلية = بكسل واحد بلون من لوحة ألوان مفهرسة، بدون تنعيم.
 * الصيغة نفسها مال الخادم (shakhbat.pixel.v1) حتى رسم الوكيل ينفتح ويتعدل هنا خلية خلية.
 */
const val PIXEL_FORMAT = "shakhbat.pixel.v1"
const val PIXEL_CHARS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
val PIXEL_SIZES = listOf(16, 24, 32, 48, 64, 128, 256, 512)
const val PIXEL_MAX_SIDE = 512
val PIXEL_LAYERS = listOf("background", "color", "shade", "outline", "line", "detail")

/** شبكة فهارس ألوان؛ ‎-1 = فارغ (شفاف). */
class Grid(val w: Int, val h: Int, val c: IntArray = IntArray(w * h) { -1 }) {
    fun inside(x: Int, y: Int) = x in 0 until w && y in 0 until h
    operator fun get(x: Int, y: Int): Int = if (inside(x, y)) c[y * w + x] else -1
    operator fun set(x: Int, y: Int, v: Int) { if (inside(x, y)) c[y * w + x] = v }
    fun copy() = Grid(w, h, c.copyOf())
    fun count() = c.count { it >= 0 }
    fun clear() = c.fill(-1)
    fun rows(): List<String> = (0 until h).map { y ->
        buildString { for (x in 0 until w) { val v = c[y * w + x]; append(if (v < 0) '.' else PIXEL_CHARS[v]) } }
    }
    companion object {
        fun fromRows(w: Int, h: Int, rows: List<String>): Grid {
            val g = Grid(w, h)
            rows.take(h).forEachIndexed { y, r -> r.take(w).forEachIndexed { x, ch -> val i = PIXEL_CHARS.indexOf(ch); if (i >= 0) g[x, y] = i } }
            return g
        }
    }
}

data class PixelLayer(var name: String, var visible: Boolean = true, var locked: Boolean = false)
class PixelFrame(var ms: Int, val cels: MutableMap<String, Grid>)

class PixelDoc(val w: Int, val h: Int, palette: List<Int>? = null, var name: String = "بكسل") {
    init { require(w in 1..PIXEL_MAX_SIDE && h in 1..PIXEL_MAX_SIDE) { "حجم غير مسموح: ${w}x$h" } }
    /** ألوان RGB (بدون ألفا). */
    val palette: MutableList<Int> = (palette ?: listOf(0x000000, 0xFFFFFF)).toMutableList()
    val lockedColors = sortedSetOf<Int>()
    val layers = mutableListOf<PixelLayer>()
    val frames = mutableListOf<PixelFrame>()
    var fps = 8
    var loop = true

    fun layer(name: String): PixelLayer {
        layers.firstOrNull { it.name == name }?.let { return it }
        val l = PixelLayer(name)
        val order = PIXEL_LAYERS.indexOf(name)
        // الطبقات المعروفة تنحط بترتيبها؛ الجديدة فوق الكل
        val at = if (order < 0) layers.size else layers.indexOfFirst { PIXEL_LAYERS.indexOf(it.name).let { o -> o < 0 || o > order } }.let { if (it < 0) layers.size else it }
        layers.add(at, l)
        frames.forEach { it.cels.getOrPut(name) { Grid(w, h) } }
        return l
    }

    fun newFrame(copyFrom: Int? = null, ms: Int = 1000 / fps): Int {
        val cels = layers.associate { l -> l.name to (copyFrom?.let { frames.getOrNull(it)?.cels?.get(l.name)?.copy() } ?: Grid(w, h)) }.toMutableMap()
        frames.add(PixelFrame(ms, cels)); return frames.size - 1
    }
    fun duplicateFrame(i: Int): Int { val n = newFrame(i, frames[i].ms); val f = frames.removeAt(n); frames.add(i + 1, f); return i + 1 }
    fun deleteFrame(i: Int) { if (frames.size > 1) frames.removeAt(i) }
    fun moveFrame(from: Int, to: Int) { val f = frames.removeAt(from); frames.add(to.coerceIn(0, frames.size), f) }

    fun cel(frame: Int, layer: String): Grid { layer(layer); while (frames.size <= frame) newFrame(); return frames[frame].cels.getOrPut(layer) { Grid(w, h) } }

    /** يرجع فهرس اللون؛ إذا مو موجود يضيفه، وإذا اللوحة مقفولة أو ممتلئة ياخذ الأقرب. */
    fun colorIndex(rgb: Int, allowAdd: Boolean = true): Int {
        val c = rgb and 0xFFFFFF
        palette.indexOf(c).let { if (it >= 0) return it }
        if (allowAdd && palette.size < PIXEL_CHARS.length) { palette.add(c); return palette.size - 1 }
        return palette.indices.minByOrNull { dist2(palette[it], c) } ?: 0
    }

    /** الصورة المدموجة لإطار: ARGB، الطبقات المخفية ما تنرسم. */
    fun flat(frame: Int): IntArray {
        val out = IntArray(w * h)
        val f = frames.getOrNull(frame) ?: return out
        for (l in layers) {
            if (!l.visible) continue
            val g = f.cels[l.name] ?: continue
            for (i in out.indices) { val v = g.c[i]; if (v >= 0) out[i] = (0xFF shl 24) or palette.getOrElse(v) { 0 } }
        }
        return out
    }

    fun copy(): PixelDoc = fromJson(Json.write(toJson()))

    fun toJson(): Map<String, Any?> = linkedMapOf(
        "format" to PIXEL_FORMAT, "name" to name, "w" to w, "h" to h, "fps" to fps, "loop" to loop,
        "palette" to palette.map { hex(it) }, "locked" to lockedColors.toList(),
        "layers" to layers.map { linkedMapOf("name" to it.name, "visible" to it.visible, "locked" to it.locked) },
        "frames" to frames.map { f -> linkedMapOf("ms" to f.ms, "cels" to f.cels.filterValues { it.count() > 0 }.mapValues { it.value.rows() }) },
    )
    fun toJsonString(indent: Int = -1) = Json.write(toJson(), indent)

    companion object {
        fun hex(rgb: Int) = "#%06X".format(rgb and 0xFFFFFF)
        fun parseHex(s: String): Int = s.trim().removePrefix("#").let { if (it.length == 3) it.map { ch -> "$ch$ch" }.joinToString("") else it }.toInt(16)
        fun dist2(a: Int, b: Int): Int {
            val dr = (a shr 16 and 255) - (b shr 16 and 255); val dg = (a shr 8 and 255) - (b shr 8 and 255); val db = (a and 255) - (b and 255)
            return 2 * dr * dr + 4 * dg * dg + 3 * db * db
        }

        /** مشروع جديد بطبقات البكسل القياسية وإطار واحد. */
        fun blank(w: Int, h: Int = w, name: String = "بكسل"): PixelDoc = PixelDoc(w, h, null, name).apply {
            PIXEL_LAYERS.forEach { layers.add(PixelLayer(it)) }; newFrame()
        }

        fun fromJson(text: String): PixelDoc {
            @Suppress("UNCHECKED_CAST")
            val o = JObj(Json.parse(text) as Map<String, Any?>)
            val f = o.str("format", PIXEL_FORMAT)
            require(f == PIXEL_FORMAT) { "صيغة مو بكسل: $f" }
            val doc = PixelDoc(o.int("w", 32), o.int("h", 32), o.strs("palette").map(::parseHex).ifEmpty { null }, o.str("name", "بكسل"))
            doc.fps = o.int("fps", 8).coerceIn(1, 60); doc.loop = o.bool("loop", true)
            o.list("locked").forEach { (it as? Number)?.toInt()?.let(doc.lockedColors::add) }
            o.objs("layers").forEach { doc.layers.add(PixelLayer(it.str("name"), it.bool("visible", true), it.bool("locked", false))) }
            o.objs("frames").forEach { fr ->
                val cels = fr.obj("cels")
                doc.frames.add(PixelFrame(fr.int("ms", 125), doc.layers.associate { l -> l.name to Grid.fromRows(doc.w, doc.h, cels?.strs(l.name) ?: emptyList()) }.toMutableMap()))
            }
            if (doc.layers.isEmpty()) PIXEL_LAYERS.forEach { doc.layers.add(PixelLayer(it)) }
            if (doc.frames.isEmpty()) doc.newFrame()
            return doc
        }
    }
}
