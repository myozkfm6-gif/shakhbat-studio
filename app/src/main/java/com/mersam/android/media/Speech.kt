package com.mersam.android.media

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/** صوت أحادي 16-بت بمعدل [RATE]. */
object Audio {
    const val RATE = 24_000

    fun readWav(f: File): ShortArray {
        RandomAccessFile(f, "r").use { r ->
            val bytes = ByteArray(r.length().toInt()); r.readFully(bytes)
            fun le32(o: Int) = (bytes[o].toInt() and 255) or ((bytes[o + 1].toInt() and 255) shl 8) or ((bytes[o + 2].toInt() and 255) shl 16) or ((bytes[o + 3].toInt() and 255) shl 24)
            fun le16(o: Int) = (bytes[o].toInt() and 255) or ((bytes[o + 1].toInt() and 255) shl 8)
            require(bytes.size > 44 && String(bytes, 0, 4) == "RIFF") { "ملف الصوت ليس WAV" }
            var o = 12; var rate = RATE; var ch = 1; var bits = 16; var dataOff = -1; var dataLen = 0
            while (o + 8 <= bytes.size) {
                val id = String(bytes, o, 4); val len = le32(o + 4)
                if (id == "fmt ") { ch = le16(o + 10); rate = le32(o + 12); bits = le16(o + 22) }
                if (id == "data") { dataOff = o + 8; dataLen = minOf(len, bytes.size - dataOff); break }
                o += 8 + len + (len and 1)
            }
            require(dataOff > 0 && bits == 16) { "صيغة صوت غير مدعومة ($bits بت)" }
            val n = dataLen / 2 / ch
            val mono = ShortArray(n) { i -> var s = 0; for (c in 0 until ch) s += le16(dataOff + (i * ch + c) * 2).toShort().toInt(); (s / ch).toShort() }
            return resample(mono, rate, RATE)
        }
    }

    fun resample(x: ShortArray, from: Int, to: Int): ShortArray {
        if (from == to || x.isEmpty()) return x
        val n = (x.size.toLong() * to / from).toInt()
        return ShortArray(n) { i -> val p = i.toDouble() * from / to; val a = p.toInt().coerceAtMost(x.size - 1); val b = (a + 1).coerceAtMost(x.size - 1); val t = p - a; (x[a] * (1 - t) + x[b] * t).toInt().toShort() }
    }

    fun writeWav(f: File, pcm: ShortArray, rate: Int = RATE) {
        f.parentFile?.mkdirs()
        DataOutputStream(FileOutputStream(f).buffered()).use { o ->
            fun i32(v: Int) { o.write(v and 255); o.write((v shr 8) and 255); o.write((v shr 16) and 255); o.write((v shr 24) and 255) }
            fun i16(v: Int) { o.write(v and 255); o.write((v shr 8) and 255) }
            o.writeBytes("RIFF"); i32(36 + pcm.size * 2); o.writeBytes("WAVEfmt "); i32(16); i16(1); i16(1); i32(rate); i32(rate * 2); i16(2); i16(16)
            o.writeBytes("data"); i32(pcm.size * 2)
            val buf = ByteArray(pcm.size * 2); for (i in pcm.indices) { buf[2 * i] = (pcm[i].toInt() and 255).toByte(); buf[2 * i + 1] = ((pcm[i].toInt() shr 8) and 255).toByte() }
            o.write(buf)
        }
    }

    fun mix(into: FloatArray, src: ShortArray, at: Int, gain: Float = 1f) { for (i in src.indices) { val j = at + i; if (j in into.indices) into[j] += src[i] / 32768f * gain } }

    fun toPcm(x: FloatArray): ShortArray { var peak = 0f; for (v in x) peak = maxOf(peak, abs(v)); val k = if (peak > 0.98f) 0.98f / peak else 1f; return ShortArray(x.size) { (x[it] * k * 32767f).toInt().toShort() } }

    /** غلاف الشدة (RMS) كل [step] ثانية، مطبع إلى 0..1. */
    fun envelope(x: FloatArray, step: Float): FloatArray {
        val n = (RATE * step).toInt().coerceAtLeast(1)
        val out = FloatArray((x.size + n - 1) / n)
        for (k in out.indices) { var s = 0.0; val a = k * n; val b = minOf(x.size, a + n); for (i in a until b) s += x[i] * x[i]; out[k] = sqrt(s / maxOf(1, b - a)).toFloat() }
        val m = out.maxOrNull()?.takeIf { it > 1e-6f } ?: return out
        for (i in out.indices) out[i] /= m
        return out
    }

    /** مؤثرات صوتية مولدة (بلا ملفات خارجية): منبه، صفير حركة، ارتطام، نطّة، ضحكة، مطر. */
    fun sfx(name: String): ShortArray {
        val dur = when (name) { "alarm" -> 1.6f; "whoosh" -> 0.6f; "thud" -> 0.35f; "boing" -> 0.5f; "laugh" -> 1.2f; "rain" -> 3f; else -> 0.3f }
        val n = (RATE * dur).toInt(); val rng = java.util.Random(name.hashCode().toLong())
        val x = FloatArray(n) { i ->
            val t = i / RATE.toFloat()
            when (name) {
                "alarm" -> if (((t * 8).toInt() % 2) == 0) (0.35f * sin(2 * PI * 1760 * t).toFloat()) else 0f
                "whoosh" -> (rng.nextFloat() * 2 - 1) * 0.4f * sin(PI * t / dur).toFloat()
                "thud" -> 0.8f * sin(2 * PI * (90 - 60 * t) * t).toFloat() * exp(-t * 12).toFloat()
                "boing" -> 0.5f * sin(2 * PI * (220 + 180 * sin(2 * PI * 6 * t)) * t).toFloat() * exp(-t * 4).toFloat()
                "laugh" -> { val syl = (t * 6).toInt(); val ph = t * 6 - syl; 0.35f * sin(2 * PI * (300 + 40 * (syl % 3)) * t).toFloat() * sin(PI * ph).toFloat() }
                "rain" -> (rng.nextFloat() * 2 - 1) * 0.12f
                else -> 0f
            }
        }
        return ShortArray(n) { (x[it] * 32767).toInt().toShort() }
    }
}

/**
 * النطق العربي بمحرك TextToSpeech الموجود بالجهاز. لكل شخصية طبقة صوت وسرعة مختلفة حتى تتميز الأصوات.
 * إن لم يتوفر نطق عربي بالجهاز يرجع null (الفيديو يكمل بلا حوار مسموع، ويُذكر ذلك في السجل).
 */
class Speech(private val context: Context) : AutoCloseable {
    private var tts: TextToSpeech? = null
    private var ready = false
    var unavailableReason: String? = null; private set

    fun open(): Boolean {
        if (ready) return true
        val latch = CountDownLatch(1); var status = TextToSpeech.ERROR
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        main.post { tts = TextToSpeech(context.applicationContext) { s -> status = s; latch.countDown() } }
        if (!latch.await(15, TimeUnit.SECONDS) || status != TextToSpeech.SUCCESS) { unavailableReason = "محرك النطق بالجهاز ما اشتغل"; return false }
        val t = tts!!
        val ar = Locale("ar")
        val lang = t.isLanguageAvailable(ar)
        if (lang < TextToSpeech.LANG_AVAILABLE) { unavailableReason = "ما في صوت عربي مثبت بمحرك النطق (ثبّت «خدمات النطق من Google» وحمّل العربية)"; return false }
        t.language = ar
        ready = true
        return true
    }

    fun voice(character: String): Pair<Float, Float> = when (character) {
        "adomi" -> 0.92f to 1.05f; "makari" -> 1.18f to 1.1f; "teacher" -> 0.72f to 0.92f; "girl" -> 1.45f to 1.08f
        "boy" -> 1.3f to 1.1f; "mom" -> 1.25f to 0.98f; "dad" -> 0.78f to 0.95f; else -> 1f to 1f
    }

    /** ينطق جملة إلى PCM بمعدل [Audio.RATE]. */
    fun say(text: String, character: String, tmp: File): ShortArray {
        val t = tts ?: error("محرك النطق غير مفتوح")
        val (pitch, rate) = voice(character)
        val latch = CountDownLatch(1); var failed: String? = null
        val id = "u" + System.nanoTime()
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { if (utteranceId == id) latch.countDown() }
            @Deprecated("Deprecated in Java") override fun onError(utteranceId: String?) { failed = "فشل النطق"; latch.countDown() }
            override fun onError(utteranceId: String?, errorCode: Int) { failed = "فشل النطق (رمز $errorCode)"; latch.countDown() }
        })
        t.setPitch(pitch); t.setSpeechRate(rate)
        tmp.delete()
        val r = t.synthesizeToFile(text, null, tmp, id)
        check(r == TextToSpeech.SUCCESS) { "محرك النطق رفض الجملة" }
        check(latch.await(30, TimeUnit.SECONDS)) { "محرك النطق تأخر أكثر من 30 ثانية" }
        failed?.let { error(it) }
        return Audio.readWav(tmp)
    }

    override fun close() { runCatching { tts?.shutdown() }; tts = null; ready = false }
}
