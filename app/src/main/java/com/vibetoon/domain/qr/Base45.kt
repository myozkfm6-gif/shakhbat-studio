package com.vibetoon.domain.qr

/**
 * 0.4.0: Base45 (RFC 9285) - байты в символы буквенно-цифрового режима QR (0-9, A-Z, пробел, $%*+-./:). Так сжатые
 * данные кисти занимают в QR меньше места, чем байтовый режим или base64: 2 байта -> 3 символа по 5,5 бит.
 */
object Base45 {
    private const val CHARSET = QrCode.ALPHANUMERIC_CHARSET
    private val INDEX = IntArray(128) { -1 }.also { t -> for ((i, c) in CHARSET.withIndex()) t[c.code] = i }

    fun encode(data: ByteArray): String {
        val sb = StringBuilder((data.size + 1) / 2 * 3)
        var i = 0
        while (i + 1 < data.size) {
            val n = ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            sb.append(CHARSET[n % 45]).append(CHARSET[(n / 45) % 45]).append(CHARSET[n / 2025])
            i += 2
        }
        if (i < data.size) {
            val n = data[i].toInt() and 0xFF
            sb.append(CHARSET[n % 45]).append(CHARSET[n / 45])
        }
        return sb.toString()
    }

    /** null - строка не Base45 (чужой символ, неполная тройка, значение больше 0xFFFF / 0xFF). */
    fun decode(s: String): ByteArray? {
        if (s.length % 3 == 1) return null
        val out = ByteArray(s.length / 3 * 2 + (if (s.length % 3 == 2) 1 else 0))
        fun v(c: Char): Int = if (c.code < 128) INDEX[c.code] else -1
        var o = 0
        var i = 0
        while (i + 2 < s.length) {
            val c = v(s[i]); val d = v(s[i + 1]); val e = v(s[i + 2])
            if (c < 0 || d < 0 || e < 0) return null
            val n = c + d * 45 + e * 2025
            if (n > 0xFFFF) return null
            out[o++] = (n shr 8).toByte(); out[o++] = n.toByte()
            i += 3
        }
        if (i < s.length) {
            val c = v(s[i]); val d = v(s[i + 1])
            if (c < 0 || d < 0) return null
            val n = c + d * 45
            if (n > 0xFF) return null
            out[o++] = n.toByte()
        }
        return out
    }
}
