package com.vibetoon.domain.export

import java.io.ByteArrayOutputStream
import java.io.OutputStream

/**
 * Анимированный GIF89a без внешних библиотек: локальная палитра на каждый кадр (медианное сечение по
 * 15-битной гистограмме), LZW, расширение NETSCAPE2.0 (бесконечный цикл) и прозрачность одним индексом.
 */
class GifEncoder(private val out: OutputStream, private val width: Int, private val height: Int, fps: Int, private val transparency: Boolean) {
    /** Спринт 32: частота GIF 1–50 (FrameRates.GIF_MAX), задержки без накопления ошибки округления (24 fps = 4,4,5,4...). */
    private val fps = fps.coerceIn(com.vibetoon.domain.anim.FrameRates.MIN, com.vibetoon.domain.anim.FrameRates.GIF_MAX)
    private var frameIndex = 0
    private var started = false

    private fun u16(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF) }

    private fun header() {
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        u16(width); u16(height)
        out.write(0x00)   // без глобальной палитры
        out.write(0); out.write(0)
        // бесконечный цикл
        out.write(0x21); out.write(0xFF); out.write(11)
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(3); out.write(1); u16(0); out.write(0)
        started = true
    }

    /**
     * 0.7.8: рабочие буферы квантования (гистограмма, таблица индексов, ключи, индексы пикселей) живут столько же,
     * сколько кодировщик, и переиспользуются каждым кадром: раньше на кадр выделялось ~260 КБ + w*h байт. Кэш
     * не влияет на результат - перед каждым кадром буферы сбрасываются; освобождается вместе с кодировщиком.
     */
    private val scratch = GifQuantizer.Scratch()

    /** Добавляет кадр: [argb] - width*height пикселей (прямой, не premultiplied ARGB). */
    fun addFrame(argb: IntArray) {
        require(argb.size == width * height)
        if (!started) header()
        val q = GifQuantizer.quantize(argb, transparency, scratch)
        // Graphic Control Extension
        out.write(0x21); out.write(0xF9); out.write(4)
        val hasT = q.transparentIndex >= 0
        out.write(((if (hasT) 2 else 1) shl 2) or (if (hasT) 1 else 0))   // disposal: 2 для прозрачных кадров, 1 иначе
        u16(com.vibetoon.domain.anim.FrameRates.gifDelayCs(frameIndex++, fps))
        out.write(if (hasT) q.transparentIndex else 0)
        out.write(0)
        // Image Descriptor с локальной палитрой
        out.write(0x2C); u16(0); u16(0); u16(width); u16(height)
        val bits = q.bits
        out.write(0x80 or (bits - 1))
        val size = 1 shl bits
        for (i in 0 until size) {
            val c = if (i < q.palette.size) q.palette[i] else 0
            out.write((c shr 16) and 0xFF); out.write((c shr 8) and 0xFF); out.write(c and 0xFF)
        }
        val minCode = maxOf(2, bits)
        out.write(minCode)
        val data = lzw(q.indices, minCode)
        var p = 0
        while (p < data.size) {
            val n = minOf(255, data.size - p)
            out.write(n); out.write(data, p, n); p += n
        }
        out.write(0)
    }

    fun finish() {
        if (!started) header()
        out.write(0x3B)
        out.flush()
    }

    companion object {
        /** Слотов таблицы словаря LZW: степень двойки, вдвое больше 4096 кодов (заполнение не выше половины). */
        internal const val LZW_SLOTS = 8192

        /**
         * GIF-LZW: коды растут до 12 бит, при заполнении словаря посылается Clear.
         * 0.7.8: словарь - открытая адресация на примитивных массивах вместо HashMap<Int, Int> (без упаковки Int на
         * каждый пиксель). Коды и порядок выдачи прежние - поток байт совпадает бит в бит.
         */
        fun lzw(indices: ByteArray, minCode: Int): ByteArray {
            val clear = 1 shl minCode
            val eoi = clear + 1
            val bos = ByteArrayOutputStream(indices.size / 2 + 16)
            var cur = 0; var nbits = 0
            fun emit(code: Int, width: Int) {
                cur = cur or (code shl nbits); nbits += width
                while (nbits >= 8) { bos.write(cur and 0xFF); cur = cur ushr 8; nbits -= 8 }
            }
            var width = minCode + 1
            var next = eoi + 1
            val dictKeys = IntArray(LZW_SLOTS); java.util.Arrays.fill(dictKeys, -1)
            val dictCodes = IntArray(LZW_SLOTS)
            val mask = LZW_SLOTS - 1
            emit(clear, width)
            if (indices.isEmpty()) { emit(eoi, width); if (nbits > 0) bos.write(cur and 0xFF); return bos.toByteArray() }
            var prefix = indices[0].toInt() and 0xFF
            for (i in 1 until indices.size) {
                val k = indices[i].toInt() and 0xFF
                val key = (prefix shl 8) or k
                var slot = (key * -0x61c88647) ushr 19   // 13 бит хэша (Фибоначчи)
                var hit = -1
                while (true) {
                    val sk = dictKeys[slot]
                    if (sk == -1) break
                    if (sk == key) { hit = dictCodes[slot]; break }
                    slot = (slot + 1) and mask
                }
                if (hit >= 0) { prefix = hit; continue }
                emit(prefix, width)
                if (next < 4096) {
                    dictKeys[slot] = key; dictCodes[slot] = next++   // slot - первая пустая ячейка цепочки
                    if (next - 1 == (1 shl width) && width < 12) width++   // код next-1 уже требует больше бит
                } else {
                    emit(clear, width); java.util.Arrays.fill(dictKeys, -1); width = minCode + 1; next = eoi + 1
                }
                prefix = k
            }
            emit(prefix, width)
            emit(eoi, width)
            if (nbits > 0) bos.write(cur and 0xFF)
            return bos.toByteArray()
        }
    }
}

class GifFrameData(val indices: ByteArray, val palette: IntArray, val transparentIndex: Int, val bits: Int)

object GifQuantizer {
    private class Box(var lo: Int, var hi: Int, val keys: IntArray, val counts: IntArray) {
        var rmin = 31; var rmax = 0; var gmin = 31; var gmax = 0; var bmin = 31; var bmax = 0; var total = 0L
        fun fit() {
            rmin = 31; rmax = 0; gmin = 31; gmax = 0; bmin = 31; bmax = 0; total = 0
            for (i in lo until hi) {
                val k = keys[i]; val r = k shr 10; val g = (k shr 5) and 31; val b = k and 31
                if (r < rmin) rmin = r; if (r > rmax) rmax = r
                if (g < gmin) gmin = g; if (g > gmax) gmax = g
                if (b < bmin) bmin = b; if (b > bmax) bmax = b
                total += counts[i]
            }
        }
        val span get() = maxOf(rmax - rmin, gmax - gmin, bmax - bmin)
    }

    /**
     * 0.7.8: рабочие буферы одного кодировщика. Переиспользуются кадр за кадром одним потоком (кодировщик GIF
     * однопоточный). Что кэшируется: только память под массивы, не данные - каждый кадр сбрасывает гистограмму
     * и таблицу индексов. [GifFrameData.indices] из буфера действителен до следующего кадра этого же Scratch.
     */
    class Scratch {
        internal val hist = IntArray(32768)
        internal val lut = IntArray(32768)
        internal var keys = IntArray(0)
        internal var counts = IntArray(0)
        internal var tmpKeys = IntArray(0)
        internal var tmpCounts = IntArray(0)
        internal var indices = ByteArray(0)
        internal val bucket = IntArray(33)
    }

    /** Квантование с новыми буферами (результат можно хранить сколько угодно). */
    fun quantize(argb: IntArray, transparency: Boolean): GifFrameData = quantize(argb, transparency, null)

    /**
     * Медианное сечение по 15-битной гистограмме. С [scratch] массивы берутся из него (без выделения на кадр);
     * результат совпадает с вызовом без буферов байт в байт.
     */
    fun quantize(argb: IntArray, transparency: Boolean, scratch: Scratch?): GifFrameData {
        val hist = scratch?.hist?.also { java.util.Arrays.fill(it, 0) } ?: IntArray(32768)
        var hasT = false
        for (p in argb) {
            if (transparency && (p ushr 24) < 128) { hasT = true; continue }
            hist[((p shr 19) and 31 shl 10) or ((p shr 11) and 31 shl 5) or ((p shr 3) and 31)]++
        }
        var n = 0
        for (c in hist) if (c > 0) n++
        val keys: IntArray; val counts: IntArray; val tmpK: IntArray; val tmpC: IntArray
        if (scratch != null) {
            if (scratch.keys.size < n) { scratch.keys = IntArray(n); scratch.counts = IntArray(n); scratch.tmpKeys = IntArray(n); scratch.tmpCounts = IntArray(n) }
            keys = scratch.keys; counts = scratch.counts; tmpK = scratch.tmpKeys; tmpC = scratch.tmpCounts
        } else { keys = IntArray(n); counts = IntArray(n); tmpK = IntArray(n); tmpC = IntArray(n) }
        val bucket = scratch?.bucket ?: IntArray(33)
        var j = 0
        for (k in hist.indices) if (hist[k] > 0) { keys[j] = k; counts[j] = hist[k]; j++ }
        val maxColors = if (hasT) 255 else 256
        val boxes = ArrayList<Box>()
        if (n > 0) boxes += Box(0, n, keys, counts).also { it.fit() }
        // медианное сечение: делим самый «широкий» ящик по самому длинному каналу, пока не наберётся палитра
        while (boxes.size < maxColors) {
            var best: Box? = null
            for (b in boxes) if (b.hi - b.lo > 1 && (best == null || b.span * b.total.coerceAtMost(1L shl 20) > best.span * best.total.coerceAtMost(1L shl 20))) best = b
            val b = best ?: break
            val dr = b.rmax - b.rmin; val dg = b.gmax - b.gmin; val db = b.bmax - b.bmin
            val ch = if (dr >= dg && dr >= db) 0 else if (dg >= db) 1 else 2
            // 0.7.8: устойчивая сортировка подсчётом по каналу (0..31) вместо sortedBy со списками Integer -
            // тот же порядок (равные значения канала сохраняют прежний порядок), без упаковки и временных списков
            java.util.Arrays.fill(bucket, 0)
            for (i in b.lo until b.hi) bucket[comp(keys[i], ch) + 1]++
            for (v in 1..32) bucket[v] += bucket[v - 1]
            for (i in b.lo until b.hi) { val o = b.lo + bucket[comp(keys[i], ch)]++; tmpK[o] = keys[i]; tmpC[o] = counts[i] }
            System.arraycopy(tmpK, b.lo, keys, b.lo, b.hi - b.lo); System.arraycopy(tmpC, b.lo, counts, b.lo, b.hi - b.lo)
            var acc = 0L; var mid = b.lo
            val half = b.total / 2
            for (i in b.lo until b.hi) { acc += counts[i]; mid = i + 1; if (acc >= half) break }
            if (mid >= b.hi) mid = b.hi - 1
            if (mid <= b.lo) mid = b.lo + 1
            val nb = Box(mid, b.hi, keys, counts)
            b.hi = mid
            b.fit(); nb.fit()
            boxes += nb
        }
        val hasSlotT = if (hasT) 1 else 0
        val palSize = maxOf(1, boxes.size + hasSlotT)
        val palette = IntArray(palSize)
        val lut = scratch?.lut ?: IntArray(32768)
        java.util.Arrays.fill(lut, -1)
        for ((bi, b) in boxes.withIndex()) {
            var r = 0L; var g = 0L; var bl = 0L; var t = 0L
            for (i in b.lo until b.hi) {
                val k = keys[i]; val c = counts[i].toLong()
                r += (k shr 10) * c; g += ((k shr 5) and 31) * c; bl += (k and 31) * c; t += c
                lut[k] = bi
            }
            val tt = t.coerceAtLeast(1)
            fun e(v: Long) = ((v / tt) * 255 / 31).toInt().coerceIn(0, 255)
            palette[bi] = (e(r) shl 16) or (e(g) shl 8) or e(bl)
        }
        var tIndex = -1
        if (hasT) tIndex = boxes.size   // ячейка прозрачности (цвет 0) - последняя
        var bits = 1
        while ((1 shl bits) < palette.size) bits++
        bits = bits.coerceIn(1, 8)
        val out = if (scratch != null) { if (scratch.indices.size != argb.size) scratch.indices = ByteArray(argb.size); scratch.indices } else ByteArray(argb.size)
        val tByte = tIndex.toByte()
        for (i in argb.indices) {
            val p = argb[i]
            out[i] = if (transparency && (p ushr 24) < 128) tByte else {
                val k = ((p shr 19) and 31 shl 10) or ((p shr 11) and 31 shl 5) or ((p shr 3) and 31)
                (if (lut[k] >= 0) lut[k] else 0).toByte()
            }
        }
        return GifFrameData(out, palette, tIndex, bits)
    }

    private fun comp(k: Int, ch: Int): Int = when (ch) { 0 -> k shr 10; 1 -> (k shr 5) and 31; else -> k and 31 }
}
