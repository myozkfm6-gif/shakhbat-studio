package com.mersam.makari

import com.mersam.art.Viseme

/**
 * مزامنة الفم: تحويل النص العربي إلى تسلسل أشكال فم (Visemes) موزعة على زمن الجملة،
 * ثم تصحيحها بغلاف شدة الصوت الحقيقي إن وُجد (الفم يُغلق في لحظات الصمت).
 */
object LipSync {
    data class Key(val t: Float, val v: Viseme)

    fun visemeOf(c: Char): Viseme? = when (c) {
        'ا', 'أ', 'إ', 'آ', 'ى', 'ع', 'ح', 'ه', 'ة', 'ء', 'ئ' -> Viseme.A
        'و', 'ؤ' -> Viseme.U
        'ي' -> Viseme.I
        'ب', 'م' -> Viseme.MBP
        'ف', 'ڤ' -> Viseme.FV
        'ل', 'ن', 'ر', 'د', 'ت', 'ط', 'ض', 'ذ', 'ث', 'ظ' -> Viseme.L
        'س', 'ص', 'ز', 'ش', 'ج', 'چ', 'ك', 'گ', 'ق', 'غ', 'خ' -> Viseme.E
        ' ', '،', '.', '!', '؟', '?', ',' -> Viseme.REST
        else -> null
    }

    /** المقاطع الصوتية تقريباً: كل حرف ساكن يتبعه حرف علة يأخذ زمناً، والمسافات وقفات قصيرة. */
    fun track(text: String, start: Float, end: Float): List<Key> {
        val vs = text.mapNotNull(::visemeOf)
        if (vs.isEmpty()) return listOf(Key(start, Viseme.REST), Key(end, Viseme.REST))
        val weights = vs.map { if (it == Viseme.REST) 0.7f else if (it == Viseme.A || it == Viseme.U || it == Viseme.I) 1.2f else 0.9f }
        val total = weights.sum()
        val out = ArrayList<Key>()
        var t = start
        for ((k, v) in vs.withIndex()) {
            if (out.isEmpty() || out.last().v != v) out += Key(t, v)
            t += (end - start) * weights[k] / total
        }
        out += Key(end, Viseme.REST)
        return out
    }

    fun at(keys: List<Key>, t: Float): Viseme {
        if (keys.isEmpty()) return Viseme.REST
        var cur = keys[0].v
        for (k in keys) { if (k.t <= t) cur = k.v else break }
        return cur
    }

    /** يغلق الفم حيث شدة الصوت تحت العتبة (غلاف مأخوذ من ملف الصوت المولد كل [step] ثانية). */
    fun gate(v: Viseme, envelope: FloatArray?, step: Float, t: Float, threshold: Float = 0.06f): Viseme {
        if (envelope == null || envelope.isEmpty()) return v
        val i = (t / step).toInt().coerceIn(0, envelope.size - 1)
        return if (envelope[i] < threshold) Viseme.REST else v
    }
}
