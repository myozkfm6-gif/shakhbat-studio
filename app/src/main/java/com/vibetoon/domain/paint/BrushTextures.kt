package com.vibetoon.domain.paint

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * 0.3.0: текстура кисти - кончик (форма штампа) или узор. Хранится как маска яркости 8 бит: 255 - полная краска,
 * 0 - пусто. В файле кисти и в настройках - PNG (оттенки серого) в base64; одинаковые картинки - одна запись
 * (id = хэш содержимого, [TextureId]).
 */
class BrushTexture(val w: Int, val h: Int, val gray: ByteArray) {
    val id: String by lazy { TextureId.of(w, h, gray) }
    // 0.4.6: тот же объект - без сравнения пикселей (Compose сравнивает ключи remember на каждой перерисовке окна кисти),
    // хэш считается один раз
    override fun equals(other: Any?): Boolean = this === other ||
        (other is BrushTexture && other.w == w && other.h == h && other.hash == hash && other.gray.contentEquals(gray))
    private val hash: Int by lazy(LazyThreadSafetyMode.PUBLICATION) { (w * 31 + h) * 31 + gray.contentHashCode() }
    override fun hashCode(): Int = hash
}

/** Ошибки текстуры (ru - сообщение; перевод - таблица i18n). */
enum class TextureError(val ru: String) {
    NOT_PNG("Текстура кисти повреждена: это не PNG"),
    UNSUPPORTED("Текстура кисти: неподдерживаемый PNG (нужен 8-битный, без чересстрочности)"),
    TOO_SMALL("Текстура кисти слишком маленькая (нужно не меньше 4×4 px)"),
    TOO_BIG("Текстура кисти слишком большая (больше 2048×2048 px)"),
    CORRUPT("Текстура кисти повреждена: данные PNG не читаются"),
    EMPTY("Текстура кисти пустая: на картинке нет формы"),
    BUDGET("Не хватает места для текстур кистей: удалите ненужные кисти или возьмите картинку меньше")
}

class TextureResult(val texture: BrushTexture?, val error: TextureError?)

object BrushTextures {
    /** Кончики и узоры хранятся не больше 256×256: настройки (и резервная копия) не раздуваются. */
    const val MAX_SIDE = 256
    const val MIN_SIDE = 4
    const val MAX_SOURCE_SIDE = 2048
    /** Все текстуры своих кистей вместе (base64) - не больше 1 МБ: резервная копия настроек (до 8 МБ) должна открываться обратно. */
    const val BUDGET_BYTES = 1 shl 20
    private val SIG = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 0x0D, 0x0A, 0x1A, 0x0A)

    fun isPng(b: ByteArray): Boolean = b.size >= 8 && (0 until 8).all { b[it] == SIG[it] }

    // ---------------------------------------------------------------- PNG: запись (оттенки серого, 8 бит)

    fun encodePng(t: BrushTexture): ByteArray {
        val raw = ByteArray((t.w + 1) * t.h)
        for (y in 0 until t.h) {
            val o = y * (t.w + 1)
            raw[o] = 1   // фильтр Sub: маски с плавными краями сжимаются заметно лучше
            for (x in 0 until t.w) {
                val cur = t.gray[y * t.w + x].toInt() and 0xFF
                val left = if (x > 0) t.gray[y * t.w + x - 1].toInt() and 0xFF else 0
                raw[o + 1 + x] = (cur - left).toByte()
            }
        }
        val def = Deflater(9)
        def.setInput(raw); def.finish()
        val z = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (!def.finished()) { val k = def.deflate(buf); z.write(buf, 0, k) }
        def.end()
        val out = ByteArrayOutputStream()
        out.write(SIG)
        val ihdr = ByteArray(13)
        putInt(ihdr, 0, t.w); putInt(ihdr, 4, t.h)
        ihdr[8] = 8; ihdr[9] = 0; ihdr[10] = 0; ihdr[11] = 0; ihdr[12] = 0
        chunk(out, "IHDR", ihdr)
        chunk(out, "IDAT", z.toByteArray())
        chunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun putInt(b: ByteArray, o: Int, v: Int) { b[o] = (v ushr 24).toByte(); b[o + 1] = (v ushr 16).toByte(); b[o + 2] = (v ushr 8).toByte(); b[o + 3] = v.toByte() }
    private fun getInt(b: ByteArray, o: Int): Int = ((b[o].toInt() and 0xFF) shl 24) or ((b[o + 1].toInt() and 0xFF) shl 16) or ((b[o + 2].toInt() and 0xFF) shl 8) or (b[o + 3].toInt() and 0xFF)

    private fun chunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val len = ByteArray(4); putInt(len, 0, data.size); out.write(len)
        val tb = type.toByteArray(Charsets.US_ASCII)
        out.write(tb); out.write(data)
        val crc = CRC32(); crc.update(tb); crc.update(data)
        val c = ByteArray(4); putInt(c, 0, crc.value.toInt()); out.write(c)
    }

    // ---------------------------------------------------------------- PNG: чтение (8/16 бит, все типы цвета)

    /** Пиксели PNG как RGBA 8 бит; null + ошибка - файл не читается. */
    class Rgba(val w: Int, val h: Int, val px: ByteArray, val hasAlpha: Boolean)

    fun decodePngRgba(b: ByteArray): Pair<Rgba?, TextureError?> {
        if (!isPng(b)) return null to TextureError.NOT_PNG
        var o = 8
        var w = 0; var h = 0; var depth = 0; var ctype = -1; var interlace = 0
        var palette: ByteArray? = null; var trns: ByteArray? = null
        val idat = ByteArrayOutputStream()
        var sawEnd = false
        while (o + 8 <= b.size) {
            val len = getInt(b, o)
            if (len < 0 || o + 12 + len > b.size) return null to TextureError.CORRUPT
            val type = String(b, o + 4, 4, Charsets.US_ASCII)
            val d = o + 8
            when (type) {
                "IHDR" -> {
                    if (len < 13) return null to TextureError.CORRUPT
                    w = getInt(b, d); h = getInt(b, d + 4); depth = b[d + 8].toInt() and 0xFF; ctype = b[d + 9].toInt() and 0xFF
                    interlace = b[d + 12].toInt() and 0xFF
                }
                "PLTE" -> palette = b.copyOfRange(d, d + len)
                "tRNS" -> trns = b.copyOfRange(d, d + len)
                "IDAT" -> idat.write(b, d, len)
                "IEND" -> { sawEnd = true }
            }
            o += 12 + len
            if (sawEnd) break
        }
        if (ctype < 0) return null to TextureError.CORRUPT
        if (w < MIN_SIDE || h < MIN_SIDE) return null to TextureError.TOO_SMALL
        if (w > MAX_SOURCE_SIDE || h > MAX_SOURCE_SIDE) return null to TextureError.TOO_BIG
        val channels = when (ctype) { 0 -> 1; 2 -> 3; 3 -> 1; 4 -> 2; 6 -> 4; else -> return null to TextureError.UNSUPPORTED }
        if (interlace != 0 || !(depth == 8 || (depth == 16 && ctype != 3))) return null to TextureError.UNSUPPORTED
        if (ctype == 3 && palette == null) return null to TextureError.CORRUPT
        val bpp = channels * depth / 8
        val stride = w * bpp
        val raw = ByteArray((stride + 1) * h)
        val inf = Inflater()
        try {
            inf.setInput(idat.toByteArray())
            var got = 0
            while (got < raw.size) {
                val k = inf.inflate(raw, got, raw.size - got)
                if (k == 0) { if (inf.finished() || inf.needsInput() || inf.needsDictionary()) break }
                got += k
            }
            if (got < raw.size) return null to TextureError.CORRUPT
        } catch (t: java.util.zip.DataFormatException) {
            return null to TextureError.CORRUPT
        } finally { inf.end() }
        // фильтры строк
        val cur = ByteArray(stride); val prev = ByteArray(stride)
        val px = ByteArray(w * h * 4)
        var hasAlpha = false
        for (y in 0 until h) {
            val ro = y * (stride + 1)
            val ft = raw[ro].toInt() and 0xFF
            for (i in 0 until stride) {
                val x = raw[ro + 1 + i].toInt() and 0xFF
                val a = if (i >= bpp) cur[i - bpp].toInt() and 0xFF else 0
                val up = prev[i].toInt() and 0xFF
                val c = if (i >= bpp) prev[i - bpp].toInt() and 0xFF else 0
                val v = when (ft) {
                    0 -> x
                    1 -> x + a
                    2 -> x + up
                    3 -> x + ((a + up) ushr 1)
                    4 -> { val p = a + up - c; val pa = kotlin.math.abs(p - a); val pb = kotlin.math.abs(p - up); val pc = kotlin.math.abs(p - c)
                        x + if (pa <= pb && pa <= pc) a else if (pb <= pc) up else c }
                    else -> return null to TextureError.CORRUPT
                }
                cur[i] = v.toByte()
            }
            for (x in 0 until w) {
                fun s(ch: Int): Int = cur[x * bpp + ch * (depth / 8)].toInt() and 0xFF   // 16 бит - старший байт
                val q = (y * w + x) * 4
                var r: Int; var g: Int; var bl: Int; var al = 255
                when (ctype) {
                    0 -> { r = s(0); g = r; bl = r; if (trns != null && trns.size >= 2 && depth == 8 && r == (trns[1].toInt() and 0xFF)) al = 0 }
                    2 -> { r = s(0); g = s(1); bl = s(2) }
                    3 -> { val idx = s(0); val pal = palette!!
                        if (idx * 3 + 2 >= pal.size) return null to TextureError.CORRUPT
                        r = pal[idx * 3].toInt() and 0xFF; g = pal[idx * 3 + 1].toInt() and 0xFF; bl = pal[idx * 3 + 2].toInt() and 0xFF
                        if (trns != null && idx < trns.size) al = trns[idx].toInt() and 0xFF }
                    4 -> { r = s(0); g = r; bl = r; al = s(1) }
                    else -> { r = s(0); g = s(1); bl = s(2); al = s(3) }
                }
                if (al < 250) hasAlpha = true
                px[q] = r.toByte(); px[q + 1] = g.toByte(); px[q + 2] = bl.toByte(); px[q + 3] = al.toByte()
            }
            System.arraycopy(cur, 0, prev, 0, stride)
        }
        return Rgba(w, h, px, hasAlpha) to null
    }

    /** Маска из PNG, записанного самим приложением (оттенки серого): без автоопределения - как есть. */
    fun decodeStored(b: ByteArray): TextureResult {
        val (img, err) = decodePngRgba(b)
        if (img == null) return TextureResult(null, err)
        if (img.w > MAX_SIDE || img.h > MAX_SIDE) return TextureResult(null, TextureError.TOO_BIG)
        val g = ByteArray(img.w * img.h) { img.px[it * 4] }
        return TextureResult(BrushTexture(img.w, img.h, g), null)
    }

    // ---------------------------------------------------------------- картинка пользователя -> маска

    /**
     * Маска формы из RGBA-картинки: есть прозрачность - форма = непрозрачные пиксели; нет - по рамке картинки:
     * светлый фон - краска там, где темно (как в Photoshop), тёмный фон - где светло. [invert] переворачивает итог.
     * Картинка уменьшается до [MAX_SIDE] (площадным усреднением, пропорции сохраняются).
     */
    fun maskFromRgba(w: Int, h: Int, rgba: ByteArray, hasAlpha: Boolean, invert: Boolean = false, maxSide: Int = MAX_SIDE): TextureResult {
        if (w < MIN_SIDE || h < MIN_SIDE) return TextureResult(null, TextureError.TOO_SMALL)
        if (w > MAX_SOURCE_SIDE || h > MAX_SOURCE_SIDE) return TextureResult(null, TextureError.TOO_BIG)
        if (rgba.size < w * h * 4) return TextureResult(null, TextureError.CORRUPT)
        fun lum(i: Int): Int = ((rgba[i * 4].toInt() and 0xFF) * 77 + (rgba[i * 4 + 1].toInt() and 0xFF) * 150 + (rgba[i * 4 + 2].toInt() and 0xFF) * 29) shr 8
        val darkPaints: Boolean = if (hasAlpha) false else {
            var sum = 0L; var cnt = 0
            for (x in 0 until w) { sum += lum(x) + lum((h - 1) * w + x); cnt += 2 }
            for (y in 0 until h) { sum += lum(y * w) + lum(y * w + w - 1); cnt += 2 }
            sum / cnt.coerceAtLeast(1) >= 128
        }
        val full = ByteArray(w * h)
        for (i in 0 until w * h) {
            var v = if (hasAlpha) {
                // прозрачность главная; цвет внутри формы (тёмный/светлый) не делает дыр
                rgba[i * 4 + 3].toInt() and 0xFF
            } else if (darkPaints) 255 - lum(i) else lum(i)
            if (invert) v = 255 - v
            full[i] = v.toByte()
        }
        val t = resample(BrushTexture(w, h, full), maxSide)
        if (t.gray.all { (it.toInt() and 0xFF) < 8 }) return TextureResult(null, TextureError.EMPTY)
        return TextureResult(t, null)
    }

    /** Уменьшение площадным усреднением до [maxSide] по длинной стороне (меньшие - без изменений). */
    fun resample(t: BrushTexture, maxSide: Int): BrushTexture {
        val m = maxOf(t.w, t.h)
        if (m <= maxSide) return t
        val k = maxSide.toDouble() / m
        val nw = maxOf(1, Math.round(t.w * k).toInt()); val nh = maxOf(1, Math.round(t.h * k).toInt())
        val out = ByteArray(nw * nh)
        for (y in 0 until nh) {
            val y0 = y * t.h / nh; val y1 = maxOf(y0 + 1, (y + 1) * t.h / nh)
            for (x in 0 until nw) {
                val x0 = x * t.w / nw; val x1 = maxOf(x0 + 1, (x + 1) * t.w / nw)
                var s = 0L
                for (yy in y0 until y1) for (xx in x0 until x1) s += t.gray[yy * t.w + xx].toInt() and 0xFF
                out[y * nw + x] = (s / ((y1 - y0) * (x1 - x0))).toByte()
            }
        }
        return BrushTexture(nw, nh, out)
    }

    fun invert(t: BrushTexture): BrushTexture = BrushTexture(t.w, t.h, ByteArray(t.gray.size) { (255 - (t.gray[it].toInt() and 0xFF)).toByte() })

    fun toBase64(t: BrushTexture): String = java.util.Base64.getEncoder().encodeToString(encodePng(t))

    fun fromBase64(s: String): TextureResult {
        val bytes = runCatching { java.util.Base64.getDecoder().decode(s.trim()) }.getOrNull() ?: return TextureResult(null, TextureError.NOT_PNG)
        return decodeStored(bytes)
    }

    /** Сколько места займут текстуры в настройках (base64). */
    fun encodedSize(textures: Collection<BrushTexture>): Long = textures.sumOf { ((encodePng(it).size + 2) / 3 * 4).toLong() }
}
