package com.vibetoon.domain.qr

/**
 * 0.4.0: генератор QR-кодов (ISO/IEC 18004) на чистом Kotlin - без библиотек и Android. Режимы «байты» и
 * «буквенно-цифровой» (0-9, A-Z, пробел, $%*+-./:), уровни коррекции L/M/Q/H, версии 1–40, выбор маски по штрафам.
 * Результат - матрица модулей ([size] x [size], true - тёмный); картинку рисует слой Android (без тихой зоны).
 *
 * Проверка в тестах - декодером ZXing (тот же, что читает QR при импорте кисти).
 */
class QrCode private constructor(val version: Int, val ecl: Ecc, val mask: Int, private val modules: Array<BooleanArray>) {
    val size: Int get() = modules.size

    /** Тёмный ли модуль в столбце [x], строке [y] (вне матрицы - светлый: тихая зона). */
    fun get(x: Int, y: Int): Boolean = x in 0 until size && y in 0 until size && modules[y][x]

    enum class Ecc(val formatBits: Int) { L(1), M(0), Q(3), H(2) }

    enum class Mode(val bits: Int, private val countBits: IntArray) {
        NUMERIC(0x1, intArrayOf(10, 12, 14)), ALPHANUMERIC(0x2, intArrayOf(9, 11, 13)), BYTE(0x4, intArrayOf(8, 16, 16));
        fun charCountBits(ver: Int): Int = countBits[if (ver <= 9) 0 else if (ver <= 26) 1 else 2]
    }

    /** Не помещается даже в версию 40 выбранного уровня. */
    class TooLong(message: String) : IllegalArgumentException(message)

    companion object {
        const val MIN_VERSION = 1
        const val MAX_VERSION = 40
        const val ALPHANUMERIC_CHARSET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:"

        fun isAlphanumeric(s: String): Boolean = s.all { ALPHANUMERIC_CHARSET.indexOf(it) >= 0 }

        /** Текст: буквенно-цифровой режим, если подходит (плотнее), иначе байты UTF-8. */
        fun encodeText(text: String, ecl: Ecc, minVersion: Int = 1, maxVersion: Int = MAX_VERSION, boostEcl: Boolean = false): QrCode =
            if (isAlphanumeric(text)) encodeSegment(Mode.ALPHANUMERIC, text.length, alnumBits(text), ecl, minVersion, maxVersion, boostEcl)
            else encodeBytes(text.encodeToByteArray(), ecl, minVersion, maxVersion, boostEcl)

        fun encodeBytes(data: ByteArray, ecl: Ecc, minVersion: Int = 1, maxVersion: Int = MAX_VERSION, boostEcl: Boolean = false): QrCode {
            val bb = BitBuf()
            for (b in data) bb.append(b.toInt() and 0xFF, 8)
            return encodeSegment(Mode.BYTE, data.size, bb, ecl, minVersion, maxVersion, boostEcl)
        }

        /** Наименьшая версия, в которую помещается текст (null - не помещается в [maxVersion]). */
        fun versionFor(text: String, ecl: Ecc, maxVersion: Int = MAX_VERSION): Int? {
            val alnum = isAlphanumeric(text)
            val mode = if (alnum) Mode.ALPHANUMERIC else Mode.BYTE
            val count = if (alnum) text.length else text.encodeToByteArray().size
            val bits = if (alnum) alnumBitLength(text.length) else count * 8
            for (v in MIN_VERSION..maxVersion.coerceIn(MIN_VERSION, MAX_VERSION)) if (fits(mode, count, bits, v, ecl)) return v
            return null
        }

        /** Сколько символов буквенно-цифрового режима помещается в версию [ver] уровня [ecl]. */
        fun alphanumericCapacity(ver: Int, ecl: Ecc): Int {
            val avail = dataCodewords(ver, ecl) * 8 - 4 - Mode.ALPHANUMERIC.charCountBits(ver)
            if (avail <= 0) return 0
            var n = (avail / 11) * 2
            if (avail % 11 >= 6) n++
            return n.coerceAtMost((1 shl Mode.ALPHANUMERIC.charCountBits(ver)) - 1)
        }

        /** Сколько байт помещается в версию [ver] уровня [ecl]. */
        fun byteCapacity(ver: Int, ecl: Ecc): Int =
            ((dataCodewords(ver, ecl) * 8 - 4 - Mode.BYTE.charCountBits(ver)) / 8).coerceAtLeast(0)

        private fun alnumBitLength(n: Int) = (n / 2) * 11 + (n % 2) * 6

        private fun alnumBits(s: String): BitBuf {
            val bb = BitBuf()
            var i = 0
            while (i + 1 < s.length) {
                bb.append(ALPHANUMERIC_CHARSET.indexOf(s[i]) * 45 + ALPHANUMERIC_CHARSET.indexOf(s[i + 1]), 11); i += 2
            }
            if (i < s.length) bb.append(ALPHANUMERIC_CHARSET.indexOf(s[i]), 6)
            return bb
        }

        private fun fits(mode: Mode, count: Int, dataBits: Int, ver: Int, ecl: Ecc): Boolean {
            val ccBits = mode.charCountBits(ver)
            if (count >= (1 shl ccBits)) return false
            return 4 + ccBits + dataBits <= dataCodewords(ver, ecl) * 8
        }

        private fun encodeSegment(mode: Mode, count: Int, data: BitBuf, ecl0: Ecc, minVersion: Int, maxVersion: Int, boostEcl: Boolean): QrCode {
            require(minVersion in MIN_VERSION..MAX_VERSION && maxVersion in minVersion..MAX_VERSION) { "bad version range" }
            var ver = minVersion
            while (true) {
                if (fits(mode, count, data.size, ver, ecl0)) break
                if (ver >= maxVersion) throw TooLong("QR: ${data.size} bits do not fit version $maxVersion-$ecl0")
                ver++
            }
            var ecl = ecl0
            // более сильная коррекция, если она помещается в ту же версию
            if (boostEcl) for (e in listOf(Ecc.M, Ecc.Q, Ecc.H)) if (strength(e) > strength(ecl) && fits(mode, count, data.size, ver, e)) ecl = e
            val bb = BitBuf()
            bb.append(mode.bits, 4)
            bb.append(count, mode.charCountBits(ver))
            bb.appendAll(data)
            val capacityBits = dataCodewords(ver, ecl) * 8
            bb.append(0, minOf(4, capacityBits - bb.size))
            bb.append(0, (8 - bb.size % 8) % 8)
            var pad = 0xEC
            while (bb.size < capacityBits) { bb.append(pad, 8); pad = pad xor (0xEC xor 0x11) }
            val codewords = ByteArray(bb.size / 8)
            for (i in 0 until bb.size) if (bb.get(i)) codewords[i ushr 3] = (codewords[i ushr 3].toInt() or (1 shl (7 - (i and 7)))).toByte()
            return build(ver, ecl, codewords)
        }

        private fun strength(e: Ecc) = when (e) { Ecc.L -> 0; Ecc.M -> 1; Ecc.Q -> 2; Ecc.H -> 3 }

        private fun build(ver: Int, ecl: Ecc, dataCodewords: ByteArray): QrCode {
            val size = ver * 4 + 17
            val modules = Array(size) { BooleanArray(size) }
            val isFunction = Array(size) { BooleanArray(size) }
            val m = Matrix(size, modules, isFunction)
            m.drawFunctionPatterns(ver, ecl)
            val all = addEccAndInterleave(dataCodewords, ver, ecl)
            m.drawCodewords(all)
            // лучшая маска - с наименьшим штрафом
            var best = 0
            var bestPenalty = Int.MAX_VALUE
            for (mask in 0 until 8) {
                m.applyMask(mask)
                m.drawFormatBits(ecl, mask)
                val p = m.penalty()
                if (p < bestPenalty) { bestPenalty = p; best = mask }
                m.applyMask(mask)   // XOR - повторное наложение снимает маску
            }
            m.applyMask(best)
            m.drawFormatBits(ecl, best)
            return QrCode(ver, ecl, best, modules)
        }

        // ---- таблицы ISO/IEC 18004 (индекс 0 не используется)
        private val ECC_CODEWORDS_PER_BLOCK = arrayOf(
            intArrayOf(-1, 7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28, 28, 28, 30, 30, 26, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30),  // L
            intArrayOf(-1, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26, 26, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28), // M
            intArrayOf(-1, 13, 22, 18, 26, 18, 24, 18, 22, 20, 24, 28, 26, 24, 20, 30, 24, 28, 28, 26, 30, 28, 30, 30, 30, 30, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30), // Q
            intArrayOf(-1, 17, 28, 22, 16, 22, 28, 26, 26, 24, 28, 24, 28, 22, 24, 24, 30, 28, 28, 26, 28, 30, 24, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30)  // H
        )
        private val NUM_ERROR_CORRECTION_BLOCKS = arrayOf(
            intArrayOf(-1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7, 8, 8, 9, 9, 10, 12, 12, 12, 13, 14, 15, 16, 17, 18, 19, 19, 20, 21, 22, 24, 25),
            intArrayOf(-1, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10, 10, 11, 13, 14, 16, 17, 17, 18, 20, 21, 23, 25, 26, 28, 29, 31, 33, 35, 37, 38, 40, 43, 45, 47, 49),
            intArrayOf(-1, 1, 1, 2, 2, 4, 4, 6, 6, 8, 8, 8, 10, 12, 16, 12, 17, 16, 18, 21, 20, 23, 23, 25, 27, 29, 34, 34, 35, 38, 40, 43, 45, 48, 51, 53, 56, 59, 62, 65, 68),
            intArrayOf(-1, 1, 1, 2, 4, 4, 4, 5, 6, 8, 8, 11, 11, 16, 16, 18, 16, 19, 21, 25, 25, 25, 34, 30, 32, 35, 37, 40, 42, 45, 48, 51, 54, 57, 60, 63, 66, 70, 74, 77, 81)
        )
        private fun row(e: Ecc) = when (e) { Ecc.L -> 0; Ecc.M -> 1; Ecc.Q -> 2; Ecc.H -> 3 }

        internal fun rawDataModules(ver: Int): Int {
            var result = (16 * ver + 128) * ver + 64
            if (ver >= 2) {
                val numAlign = ver / 7 + 2
                result -= (25 * numAlign - 10) * numAlign - 55
                if (ver >= 7) result -= 36
            }
            return result
        }

        internal fun dataCodewords(ver: Int, ecl: Ecc): Int =
            rawDataModules(ver) / 8 - ECC_CODEWORDS_PER_BLOCK[row(ecl)][ver] * NUM_ERROR_CORRECTION_BLOCKS[row(ecl)][ver]

        internal fun alignmentPositions(ver: Int): IntArray {
            if (ver == 1) return IntArray(0)
            val numAlign = ver / 7 + 2
            val step = (ver * 8 + numAlign * 3 + 5) / (numAlign * 4 - 4) * 2
            val result = IntArray(numAlign)
            result[0] = 6
            var pos = ver * 4 + 17 - 7
            for (i in numAlign - 1 downTo 1) { result[i] = pos; pos -= step }
            return result
        }

        private fun addEccAndInterleave(data: ByteArray, ver: Int, ecl: Ecc): ByteArray {
            val numBlocks = NUM_ERROR_CORRECTION_BLOCKS[row(ecl)][ver]
            val blockEccLen = ECC_CODEWORDS_PER_BLOCK[row(ecl)][ver]
            val rawCodewords = rawDataModules(ver) / 8
            val numShortBlocks = numBlocks - rawCodewords % numBlocks
            val shortBlockLen = rawCodewords / numBlocks
            val divisor = ReedSolomon.divisor(blockEccLen)
            val blocks = ArrayList<ByteArray>(numBlocks)
            var k = 0
            for (i in 0 until numBlocks) {
                val datLen = shortBlockLen - blockEccLen + (if (i < numShortBlocks) 0 else 1)
                val dat = data.copyOfRange(k, k + datLen)
                k += datLen
                val ecc = ReedSolomon.remainder(dat, divisor)
                // у коротких блоков - пустой байт, чтобы все блоки были одной длины при чередовании
                val block = ByteArray(shortBlockLen + 1)
                System.arraycopy(dat, 0, block, 0, dat.size)
                System.arraycopy(ecc, 0, block, block.size - blockEccLen, blockEccLen)
                blocks += block
            }
            val out = ByteArray(rawCodewords)
            var n = 0
            for (i in 0 until shortBlockLen + 1) for (j in 0 until numBlocks) {
                if (i != shortBlockLen - blockEccLen || j >= numShortBlocks) out[n++] = blocks[j][i]
            }
            check(n == rawCodewords)
            return out
        }
    }

    private class Matrix(val size: Int, val modules: Array<BooleanArray>, val isFunction: Array<BooleanArray>) {
        fun setFunction(x: Int, y: Int, dark: Boolean) { modules[y][x] = dark; isFunction[y][x] = true }

        fun drawFunctionPatterns(ver: Int, ecl: Ecc) {
            for (i in 0 until size) { setFunction(6, i, i % 2 == 0); setFunction(i, 6, i % 2 == 0) }
            drawFinder(3, 3); drawFinder(size - 4, 3); drawFinder(3, size - 4)
            val pos = alignmentPositions(ver)
            val n = pos.size
            for (i in 0 until n) for (j in 0 until n) {
                if ((i == 0 && j == 0) || (i == 0 && j == n - 1) || (i == n - 1 && j == 0)) continue
                drawAlignment(pos[i], pos[j])
            }
            drawFormatBits(ecl, 0)   // место под формат (перезаписывается после выбора маски)
            drawVersion(ver)
        }

        private fun drawFinder(x: Int, y: Int) {
            for (dy in -4..4) for (dx in -4..4) {
                val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                val xx = x + dx; val yy = y + dy
                if (xx in 0 until size && yy in 0 until size) setFunction(xx, yy, dist != 2 && dist != 4)
            }
        }

        private fun drawAlignment(x: Int, y: Int) {
            for (dy in -2..2) for (dx in -2..2) setFunction(x + dx, y + dy, maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != 1)
        }

        fun drawFormatBits(ecl: Ecc, mask: Int) {
            val data = (ecl.formatBits shl 3) or mask
            var rem = data
            repeat(10) { rem = (rem shl 1) xor ((rem ushr 9) * 0x537) }
            val bits = ((data shl 10) or rem) xor 0x5412
            fun bit(i: Int) = ((bits ushr i) and 1) != 0
            for (i in 0..5) setFunction(8, i, bit(i))
            setFunction(8, 7, bit(6)); setFunction(8, 8, bit(7)); setFunction(7, 8, bit(8))
            for (i in 9 until 15) setFunction(14 - i, 8, bit(i))
            for (i in 0 until 8) setFunction(size - 1 - i, 8, bit(i))
            for (i in 8 until 15) setFunction(8, size - 15 + i, bit(i))
            setFunction(8, size - 8, true)   // всегда тёмный модуль
        }

        private fun drawVersion(ver: Int) {
            if (ver < 7) return
            var rem = ver
            repeat(12) { rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25) }
            val bits = (ver shl 12) or rem
            for (i in 0 until 18) {
                val bit = ((bits ushr i) and 1) != 0
                val a = size - 11 + i % 3; val b = i / 3
                setFunction(a, b, bit); setFunction(b, a, bit)
            }
        }

        fun drawCodewords(data: ByteArray) {
            var i = 0
            var right = size - 1
            while (right >= 1) {
                if (right == 6) right = 5
                for (vert in 0 until size) for (j in 0..1) {
                    val x = right - j
                    val upward = ((right + 1) and 2) == 0
                    val y = if (upward) size - 1 - vert else vert
                    if (!isFunction[y][x] && i < data.size * 8) {
                        modules[y][x] = ((data[i ushr 3].toInt() ushr (7 - (i and 7))) and 1) != 0
                        i++
                    }
                }
                right -= 2
            }
        }

        fun applyMask(mask: Int) {
            for (y in 0 until size) for (x in 0 until size) {
                if (isFunction[y][x]) continue
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> (x / 3 + y / 2) % 2 == 0
                    5 -> x * y % 2 + x * y % 3 == 0
                    6 -> (x * y % 2 + x * y % 3) % 2 == 0
                    else -> ((x + y) % 2 + x * y % 3) % 2 == 0
                }
                if (invert) modules[y][x] = !modules[y][x]
            }
        }

        /** Штраф маски (правила N1–N4 стандарта): длинные ряды, блоки 2x2, ложные искатели, баланс тёмного. */
        fun penalty(): Int {
            var result = 0
            fun line(get: (Int) -> Boolean) {
                var run = 1
                var prev = get(0)
                for (i in 1 until size) {
                    val c = get(i)
                    if (c == prev) { run++; if (run == 5) result += 3 else if (run > 5) result++ }
                    else { run = 1; prev = c }
                }
                // 1:1:3:1:1 с четырьмя светлыми с одной стороны
                for (i in 0..size - 7) {
                    if (get(i) && !get(i + 1) && get(i + 2) && get(i + 3) && get(i + 4) && !get(i + 5) && get(i + 6)) {
                        val before = (1..4).all { k -> i - k < 0 || !get(i - k) }
                        val after = (1..4).all { k -> i + 6 + k >= size || !get(i + 6 + k) }
                        if (before || after) result += 40
                    }
                }
            }
            for (y in 0 until size) line { x -> modules[y][x] }
            for (x in 0 until size) line { y -> modules[y][x] }
            for (y in 0 until size - 1) for (x in 0 until size - 1) {
                val c = modules[y][x]
                if (c == modules[y][x + 1] && c == modules[y + 1][x] && c == modules[y + 1][x + 1]) result += 3
            }
            var dark = 0
            for (r in modules) for (c in r) if (c) dark++
            val total = size * size
            val k = ((kotlin.math.abs(dark * 20L - total * 10L) + total - 1) / total).toInt() - 1
            result += k * 10
            return result
        }
    }

    private class BitBuf {
        private var bits = BooleanArray(256)
        var size = 0; private set
        fun append(value: Int, len: Int) {
            require(len in 0..31 && (len == 31 || value ushr len == 0)) { "bad bits" }
            ensure(size + len)
            for (i in len - 1 downTo 0) bits[size++] = ((value ushr i) and 1) != 0
        }
        fun appendAll(o: BitBuf) { ensure(size + o.size); for (i in 0 until o.size) bits[size++] = o.bits[i] }
        fun get(i: Int) = bits[i]
        private fun ensure(n: Int) { if (n > bits.size) bits = bits.copyOf(maxOf(n, bits.size * 2)) }
    }

    private object ReedSolomon {
        fun multiply(x: Int, y: Int): Int {
            var z = 0
            for (i in 7 downTo 0) {
                z = (z shl 1) xor ((z ushr 7) * 0x11D)
                z = z xor (((y ushr i) and 1) * x)
            }
            return z and 0xFF
        }

        fun divisor(degree: Int): IntArray {
            val result = IntArray(degree)
            result[degree - 1] = 1
            var root = 1
            for (i in 0 until degree) {
                for (j in 0 until degree) {
                    result[j] = multiply(result[j], root)
                    if (j + 1 < degree) result[j] = result[j] xor result[j + 1]
                }
                root = multiply(root, 0x02)
            }
            return result
        }

        fun remainder(data: ByteArray, divisor: IntArray): ByteArray {
            val result = IntArray(divisor.size)
            for (b in data) {
                val factor = (b.toInt() and 0xFF) xor result[0]
                System.arraycopy(result, 1, result, 0, result.size - 1)
                result[result.size - 1] = 0
                for (i in result.indices) result[i] = result[i] xor multiply(divisor[i], factor)
            }
            return ByteArray(result.size) { result[it].toByte() }
        }
    }
}
