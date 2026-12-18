package com.shakhbat.pixel

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater

/**
 * تصدير البكسل بدون أي مكتبة خارجية (يشتغل بالأندرويد وبالاختبارات):
 * PNG بتكبير nearest-neighbour وشبكة اختيارية، GIF متحرك (LZW)، وورقة سبرايت مع بيانات الإطارات.
 */
object PixelExport {

    /** تكبير nearest-neighbour: كل خلية تصير مربع scale×scale بالضبط، وبدون أي تنعيم. */
    fun scale(src: IntArray, w: Int, h: Int, s: Int, grid: Boolean = false, bg: Int? = null): IntArray {
        val ow = w * s; val oh = h * s; val out = IntArray(ow * oh)
        for (y in 0 until oh) for (x in 0 until ow) {
            var v = src[(y / s) * w + x / s]
            if (v ushr 24 == 0 && bg != null) v = (0xFF shl 24) or bg
            if (grid && s >= 4 && (x % s == 0 || y % s == 0)) v = if (v ushr 24 == 0) 0x40808080 else blend(v, 0x000000, 0.25)
            out[y * ow + x] = v
        }
        return out
    }
    private fun blend(a: Int, rgb: Int, t: Double): Int {
        fun ch(sh: Int) = ((a shr sh and 255) * (1 - t) + (rgb shr sh and 255) * t).toInt()
        return (a and -0x1000000) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    fun autoScale(doc: PixelDoc, target: Int = 512) = (target / maxOf(doc.w, doc.h)).coerceIn(1, 32)

    fun png(doc: PixelDoc, frame: Int = 0, scale: Int = autoScale(doc), grid: Boolean = false, bg: Int? = null): ByteArray =
        encodePng(scale(doc.flat(frame), doc.w, doc.h, scale, grid, bg), doc.w * scale, doc.h * scale)

    // ───────── PNG ─────────
    fun encodePng(argb: IntArray, w: Int, h: Int): ByteArray {
        val raw = ByteArray(h * (1 + w * 4)); var k = 0
        for (y in 0 until h) { raw[k++] = 0; for (x in 0 until w) { val v = argb[y * w + x]; raw[k++] = (v shr 16).toByte(); raw[k++] = (v shr 8).toByte(); raw[k++] = v.toByte(); raw[k++] = (v ushr 24).toByte() } }
        val def = Deflater(9); def.setInput(raw); def.finish()
        val z = ByteArrayOutputStream(); val buf = ByteArray(8192); while (!def.finished()) { val n = def.deflate(buf); z.write(buf, 0, n) }; def.end()
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10))
        fun chunk(type: String, data: ByteArray) {
            out.write(int32(data.size)); val t = type.toByteArray(Charsets.US_ASCII); out.write(t); out.write(data)
            val crc = CRC32(); crc.update(t); crc.update(data); out.write(int32(crc.value.toInt()))
        }
        chunk("IHDR", int32(w) + int32(h) + byteArrayOf(8, 6, 0, 0, 0))
        chunk("IDAT", z.toByteArray()); chunk("IEND", ByteArray(0))
        return out.toByteArray()
    }
    private fun int32(v: Int) = byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())

    // ───────── GIF ─────────
    /** GIF متحرك: لوحة الألوان نفسها مال المشروع (≤62 لون) + لون شفاف، ومدة كل إطار من ms. */
    fun gif(doc: PixelDoc, scale: Int = autoScale(doc, 256), bg: Int? = null): ByteArray {
        val w = doc.w * scale; val h = doc.h * scale
        val pal = doc.palette.toMutableList()
        val bgIdx = bg?.let { pal.add(it and 0xFFFFFF); pal.size - 1 }
        val transparent = pal.size; pal.add(0)
        var bits = 1; while ((1 shl bits) < pal.size) bits++
        bits = bits.coerceAtLeast(2)
        val out = ByteArrayOutputStream()
        out.write("GIF89a".toByteArray(Charsets.US_ASCII)); le16(out, w); le16(out, h)
        out.write(0x80 or ((bits - 1) shl 4) or (bits - 1)); out.write(0); out.write(0)
        for (i in 0 until (1 shl bits)) { val c = pal.getOrElse(i) { 0 }; out.write(c shr 16 and 255); out.write(c shr 8 and 255); out.write(c and 255) }
        if (doc.loop) { out.write(byteArrayOf(0x21, 0xFF.toByte(), 11)); out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII)); out.write(byteArrayOf(3, 1, 0, 0, 0)) }
        for (f in doc.frames.indices) {
            val idx = ByteArray(w * h)
            val fl = indexed(doc, f)
            for (y in 0 until h) for (x in 0 until w) { val v = fl[(y / scale) * doc.w + x / scale]; idx[y * w + x] = (if (v >= 0) v else bgIdx ?: transparent).toByte() }
            out.write(byteArrayOf(0x21, 0xF9.toByte(), 4, (2 shl 2 or 1).toByte())); le16(out, (doc.frames[f].ms / 10).coerceAtLeast(2)); out.write(transparent); out.write(0)
            out.write(0x2C); le16(out, 0); le16(out, 0); le16(out, w); le16(out, h); out.write(0)
            out.write(bits); lzw(out, idx, bits)
        }
        out.write(0x3B)
        return out.toByteArray()
    }

    /** فهارس الإطار المدموج (أعلى طبقة مرئية تغلب)، ‎-1 = شفاف. */
    fun indexed(doc: PixelDoc, frame: Int): IntArray {
        val out = IntArray(doc.w * doc.h) { -1 }
        val f = doc.frames.getOrNull(frame) ?: return out
        for (l in doc.layers) if (l.visible) f.cels[l.name]?.let { g -> for (i in out.indices) if (g.c[i] >= 0) out[i] = g.c[i] }
        return out
    }

    private fun le16(o: ByteArrayOutputStream, v: Int) { o.write(v and 255); o.write(v shr 8 and 255) }

    private fun lzw(o: ByteArrayOutputStream, px: ByteArray, minBits: Int) {
        val clear = 1 shl minBits; val eoi = clear + 1
        val sub = ByteArrayOutputStream(); var acc = 0; var nacc = 0
        var size = minBits + 1
        fun emit(code: Int) { acc = acc or (code shl nacc); nacc += size; while (nacc >= 8) { sub.write(acc and 255); acc = acc ushr 8; nacc -= 8 } }
        val dict = HashMap<Int, Int>(); var next = eoi + 1
        emit(clear)
        var cur = px[0].toInt() and 255
        for (i in 1 until px.size) {
            val k = px[i].toInt() and 255
            val key = (cur shl 8) or k
            val hit = dict[key]
            if (hit != null) { cur = hit; continue }
            emit(cur)
            if (next < 4096) { dict[key] = next++; if (next > (1 shl size) && size < 12) size++ }
            else { emit(clear); dict.clear(); next = eoi + 1; size = minBits + 1 }
            cur = k
        }
        emit(cur); emit(eoi)
        if (nacc > 0) sub.write(acc and 255)
        val b = sub.toByteArray(); var p = 0
        while (p < b.size) { val n = minOf(255, b.size - p); o.write(n); o.write(b, p, n); p += n }
        o.write(0)
    }

    // ───────── ورقة السبرايت ─────────
    data class SheetFrame(val x: Int, val y: Int, val w: Int, val h: Int, val ms: Int)
    data class Sheet(val png: ByteArray, val cols: Int, val frames: List<SheetFrame>) {
        fun metaJson() = com.mersam.util.Json.write(mapOf("cols" to cols, "frames" to frames.map { mapOf("x" to it.x, "y" to it.y, "w" to it.w, "h" to it.h, "duration" to it.ms) }))
    }

    fun spriteSheet(doc: PixelDoc, scale: Int = 1, cols: Int = minOf(doc.frames.size, 8)): Sheet {
        val fw = doc.w * scale; val fh = doc.h * scale; val rows = (doc.frames.size + cols - 1) / cols
        val sw = fw * cols; val sh = fh * rows; val img = IntArray(sw * sh); val meta = mutableListOf<SheetFrame>()
        doc.frames.indices.forEach { f ->
            val ox = (f % cols) * fw; val oy = (f / cols) * fh
            val s = scale(doc.flat(f), doc.w, doc.h, scale)
            for (y in 0 until fh) System.arraycopy(s, y * fw, img, (oy + y) * sw + ox, fw)
            meta.add(SheetFrame(ox, oy, fw, fh, doc.frames[f].ms))
        }
        return Sheet(encodePng(img, sw, sh), cols, meta)
    }
}
