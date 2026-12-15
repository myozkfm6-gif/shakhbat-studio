package com.shakhbat.scene

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * مؤثرات صوتية تتولّد بالحساب (بدون أي ملف صوت جاهز): أجواء طويلة (مطر، عصافير، شارع، أمواج...)
 * وضربات قصيرة (قفزة «بوينغ»، ضربة، سقوط، صفارة انزلاق...) وموسيقى نتف خفيفة بلا كلام.
 * الناتج صوت أحادي 16 بت جاهز لمسجّل MP4 أو لمشغّل الصوت.
 */
object Sfx {
    data class Bed(val name: String, val from: Float, val to: Float)
    data class Plan(val seconds: Float, val beds: List<Bed>, val hits: List<Pair<Float, String>>)

    val BEDS_AR = linkedMapOf(
        "rain" to "مطر", "heavy_rain" to "مطر قوي", "wind" to "هواء", "birds" to "عصافير الصبح", "crickets" to "صراصير الليل", "night" to "ليل هادئ",
        "city" to "شارع ومدينة", "cafe" to "مقهى", "market" to "سوق", "waves" to "أمواج البحر", "snore" to "شخير", "park" to "حديقة",
        "music_happy" to "لحن مرح", "music_sneaky" to "لحن تسلل", "music_chase" to "لحن مطاردة", "music_calm" to "لحن هادئ", "music_silly" to "لحن سخيف",
    )
    val HITS_AR = linkedMapOf(
        "step" to "خطوة", "boing" to "بوينغ", "bonk" to "ضربة راس", "thud" to "سقطة", "zip" to "انطلاق", "whoosh" to "هواء سريع", "pop" to "فقعة",
        "splat" to "طشّة", "crash" to "تكسير", "squeak" to "صرير", "whistle_up" to "صفارة صاعدة", "whistle_down" to "صفارة نازلة", "honk" to "زمور",
        "chime" to "رنة", "bell" to "جرس", "thunder" to "رعد", "splash" to "طرطشة ماي", "claps" to "تصفيق", "gulp" to "بلعة", "rattle" to "خشخشة",
        "badum" to "طبل نكتة", "tick" to "تك", "ding" to "دنغ", "sparkle" to "لمعة", "wobble" to "تمايل", "rip" to "شق", "kaboom" to "انفجار",
        "drip" to "قطرة", "buzz" to "زنين", "creak" to "صرير باب", "drum_roll" to "دحرجة طبل", "tada" to "تادا", "wahwah" to "فشل واه واه",
        "scramble" to "ركض بالمكان", "crunch" to "قرمشة", "tweet" to "زقزقة", "blub" to "بقبقة", "snap" to "طقة", "slurp" to "شفطة", "spring" to "زنبرك",
    )

    private class Noise(seed: Long) { private var s = seed or 1L; fun w(): Float { s = s xor (s shl 13); s = s xor (s ushr 7); s = s xor (s shl 17); return ((s ushr 40).toInt() and 0xFFFFFF) / 8388608f - 1f } }
    private class Lp(fc: Float, rate: Int) { val a = (1 - exp(-2 * PI * fc / rate)).toFloat(); var y = 0f; fun f(x: Float): Float { y += a * (x - y); return y } }

    fun render(plan: Plan, rate: Int = 22050): ShortArray {
        val n = (plan.seconds * rate).toInt().coerceAtLeast(1)
        val buf = FloatArray(n)
        val r = R(buf, rate)
        for ((i, b) in plan.beds.withIndex()) r.bed(b.name, b.from, b.to, 1000L + i * 77L)
        for ((i, h) in plan.hits.withIndex()) r.hit(h.second, h.first, 5000L + i * 31L)
        var peak = 0f; for (v in buf) if (abs(v) > peak) peak = abs(v)
        val g = if (peak > 0.95f) 0.95f / peak else 1f
        return ShortArray(n) { i -> (tanh(buf[i] * g * 1.1f) * 30000f).toInt().toShort() }
    }

    private class R(val buf: FloatArray, val rate: Int) {
        val n = buf.size
        fun idx(t: Float) = (t * rate).toInt()
        fun add(i: Int, v: Float) { if (i in 0 until n) buf[i] += v }

        /** نغمة بتردد يتغير من f0 إلى f1، بشكل موجة وغلاف. */
        fun tone(t0: Float, dur: Float, f0: Float, f1: Float, amp: Float, wave: String = "sine", att: Float = 0.005f, vib: Float = 0f, vibHz: Float = 0f, curve: Float = 1f) {
            val s = idx(t0); val len = idx(dur); var ph = 0.0
            for (k in 0 until len) {
                val u = k / len.toFloat(); val tt = k / rate.toFloat()
                var f = f0 + (f1 - f0) * u.pow(curve)
                if (vib > 0f) f *= 1f + vib * sin(2 * PI * vibHz * tt).toFloat()
                ph += f / rate
                val x = when (wave) { "saw" -> ((ph % 1.0) * 2 - 1).toFloat(); "square" -> if (ph % 1.0 < 0.5) 0.7f else -0.7f; "tri" -> (4 * abs((ph % 1.0) - 0.5) - 1).toFloat(); else -> sin(2 * PI * ph).toFloat() }
                val env = (tt / att).coerceAtMost(1f) * (1 - u).pow(1.6f)
                add(s + k, x * env * amp)
            }
        }

        /** دفقة ضوضاء بمرشح وغلاف. */
        fun noise(t0: Float, dur: Float, amp: Float, fc: Float, seed: Long, hp: Float = 0f, att: Float = 0.003f, decay: Float = 1.6f) {
            val s = idx(t0); val len = idx(dur); val nz = Noise(seed); val lp = Lp(fc, rate); val lp2 = Lp(hp.coerceAtLeast(1f), rate)
            for (k in 0 until len) {
                val u = k / len.toFloat(); val tt = k / rate.toFloat()
                var x = lp.f(nz.w()); if (hp > 0f) x -= lp2.f(x)
                add(s + k, x * amp * (tt / att).coerceAtMost(1f) * (1 - u).pow(decay))
            }
        }

        /** نتف وتر (كاربلس-سترونغ) للموسيقى الخفيفة. */
        fun pluck(t0: Float, f: Float, dur: Float, amp: Float, seed: Long, bright: Float = 0.5f) {
            val p = (rate / f).toInt().coerceAtLeast(2); val ring = FloatArray(p); val nz = Noise(seed)
            for (k in 0 until p) ring[k] = nz.w()
            val s = idx(t0); val len = idx(dur); var j = 0; val keep = 0.996f
            for (k in 0 until len) {
                val a = ring[j]; val b = ring[(j + 1) % p]
                ring[j] = (a + b) * 0.5f * keep * (1 - (1 - bright) * 0.004f)
                val fade = if (k > len - 400) (len - k) / 400f else 1f
                add(s + k, a * amp * fade); j = (j + 1) % p
            }
        }

        fun envBed(t: Float, a: Float, b: Float) = ((t - a) / 0.8f).coerceIn(0f, 1f) * ((b - t) / 0.8f).coerceIn(0f, 1f)

        fun bed(name: String, from: Float, to: Float, seed: Long) {
            val a = from.coerceAtLeast(0f); val b = to.coerceAtMost(n / rate.toFloat()); if (b <= a) return
            val s = idx(a); val e = idx(b); val nz = Noise(seed); val rng = Sets.Rng(seed)
            fun each(fn: (k: Int, t: Float) -> Float) { for (k in s until e) { val t = k / rate.toFloat(); buf[k] += fn(k, t) * envBed(t, a, b) } }
            when (name) {
                "rain", "heavy_rain" -> {
                    val heavy = name == "heavy_rain"; val lp = Lp(if (heavy) 3800f else 5200f, rate); val hp = Lp(400f, rate)
                    each { _, t -> val x = lp.f(nz.w()); (x - hp.f(x)) * (if (heavy) 0.42f else 0.22f) * (0.85f + 0.15f * sin(t * 0.7f)) }
                    var t = a; while (t < b) { tone(t, 0.03f, 2600f + rng.r(0f, 2400f), 1400f, if (heavy) 0.05f else 0.04f); t += rng.r(0.01f, if (heavy) 0.06f else 0.12f) }
                }
                "wind" -> { val lp = Lp(500f, rate); each { _, t -> lp.f(nz.w()) * 0.5f * (0.45f + 0.55f * sin(t * 0.5f + sin(t * 0.13f) * 2f).let { it * it }) } }
                "waves" -> { val lp = Lp(1400f, rate); each { _, t -> val sw = ((sin(2 * PI * t / 6.5).toFloat() + 1f) / 2f).pow(2.5f); lp.f(nz.w()) * (0.08f + 0.5f * sw) } }
                "birds", "park" -> {
                    if (name == "park") { val lp = Lp(600f, rate); each { _, _ -> lp.f(nz.w()) * 0.06f } }
                    var t = a + rng.r(0.2f, 1f); while (t < b) { val f = rng.r(2600f, 4800f); val cnt = 1 + rng.i(4); for (c in 0 until cnt) tone(t + c * 0.11f, 0.07f, f, f * rng.r(1.15f, 1.5f), 0.07f, vib = 0.03f, vibHz = 30f); t += rng.r(0.4f, 1.8f) }
                }
                "crickets", "night" -> {
                    var t = a; while (t < b) { val f = rng.r(4200f, 4800f); for (c in 0 until 3 + rng.i(3)) tone(t + c * 0.045f, 0.03f, f, f, 0.035f); t += rng.r(0.35f, 0.9f) }
                    if (name == "night") { val lp = Lp(350f, rate); each { _, t2 -> lp.f(nz.w()) * 0.16f * (0.6f + 0.4f * sin(t2 * 0.3f)) } }
                }
                "city" -> {
                    val lp = Lp(260f, rate); each { _, t -> lp.f(nz.w()) * 0.45f * (0.75f + 0.25f * sin(t * 0.21f)) }
                    var t = a + 1.5f; while (t < b) { if (rng.f() < 0.5f) noise(t, 1.8f, 0.18f, 900f, seed + t.toLong(), att = 0.8f, decay = 1.2f) else { tone(t, 0.22f, 370f, 370f, 0.025f, "square"); tone(t, 0.22f, 466f, 466f, 0.02f, "square") }; t += rng.r(2.5f, 6f) }
                }
                "cafe", "market" -> {
                    val lp = Lp(900f, rate); val hp = Lp(180f, rate); val loud = if (name == "market") 0.4f else 0.26f
                    each { _, t -> val x = lp.f(nz.w()); (x - hp.f(x)) * loud * (0.7f + 0.3f * sin(t * 3.1f + sin(t * 1.7f) * 2f)) }
                    var t = a + 0.7f; while (t < b) { val f = rng.r(2200f, 3400f); tone(t, 0.35f, f, f, 0.03f); tone(t, 0.3f, f * 2.7f, f * 2.7f, 0.012f); t += rng.r(1.2f, 4f) }
                }
                "snore" -> { var t = a; while (t < b) { noise(t, 1.3f, 0.3f, 300f, seed + (t * 10).toLong(), att = 0.5f, decay = 1.2f); tone(t, 1.3f, 70f, 55f, 0.05f, "saw", att = 0.5f); t += 3.2f } }
                "music_happy", "music_calm", "music_sneaky", "music_chase", "music_silly" -> music(name, a, b, seed)
            }
        }

        private fun music(name: String, a: Float, b: Float, seed: Long) {
            fun hz(m: Int) = 440f * 2f.pow((m - 69) / 12f)
            val rng = Sets.Rng(seed)
            when (name) {
                "music_happy", "music_silly" -> {
                    val silly = name == "music_silly"; val beat = 60f / (if (silly) 128f else 112f)
                    val chords = listOf(listOf(48, 52, 55), listOf(43, 47, 50), listOf(45, 48, 52), listOf(41, 45, 48)); val scale = listOf(60, 62, 64, 67, 69, 72, 74, 76)
                    var t = a; var bar = 0; var note = 3
                    while (t < b - 0.3f) {
                        val ch = chords[bar % 4]
                        for (q in 0 until 4) {
                            val tq = t + q * beat; if (tq >= b - 0.3f) break
                            pluck(tq, hz(if (q % 2 == 0) ch[0] else ch[0] + 7), beat * 1.4f, 0.16f, seed + bar * 17L + q)
                            if (q == 1 || q == 3) for (c in ch) pluck(tq, hz(c + 12), beat * 0.6f, 0.05f, seed + c)
                            for (e in 0 until 2) {
                                if (rng.f() < (if (silly) 0.65f else 0.5f)) { note = (note + rng.i(5) - 2).coerceIn(0, scale.size - 1); pluck(tq + e * beat / 2, hz(scale[note] + if (silly) 12 else 0), beat, if (silly) 0.07f else 0.09f, seed + (tq * 100).toLong()) }
                            }
                            if (silly && q == 3 && bar % 2 == 1) tone(tq, beat * 0.5f, 300f, 600f, 0.04f, vib = 0.05f, vibHz = 8f)
                        }
                        t += beat * 4; bar++
                    }
                }
                "music_sneaky" -> {
                    val beat = 60f / 96f; val walk = listOf(45, 48, 50, 51, 52, 50, 48, 47)
                    var t = a; var k = 0
                    while (t < b - 0.3f) { pluck(t, hz(walk[k % walk.size]), beat * 0.45f, 0.2f, seed + k); if (k % 4 == 3) pluck(t + beat / 2, hz(walk[k % walk.size] + 24), beat * 0.3f, 0.06f, seed + k * 3); if (k % 8 == 7) tone(t, 0.05f, 2000f, 1800f, 0.02f); t += beat; k++ }
                }
                "music_chase" -> {
                    val beat = 60f / 152f; val ost = listOf(45, 45, 57, 45, 48, 45, 55, 47)
                    var t = a; var k = 0
                    while (t < b - 0.3f) { pluck(t, hz(ost[k % 8]), beat * 0.4f, 0.17f, seed + k); if (k % 2 == 0) noise(t, 0.04f, 0.08f, 6000f, seed + k, hp = 3000f); if (k % 4 == 0) tone(t, 0.12f, 120f, 50f, 0.2f); t += beat / 2; k++ }
                }
                "music_calm" -> {
                    val beat = 60f / 70f; val arp = listOf(listOf(48, 55, 60, 64), listOf(45, 52, 57, 60), listOf(41, 48, 53, 57), listOf(43, 50, 55, 59))
                    var t = a; var bar = 0
                    while (t < b - 0.3f) { val ch = arp[bar % 4]; for (q in 0 until 4) { val tq = t + q * beat; if (tq >= b - 0.3f) break; pluck(tq, hz(ch[q]), beat * 2.2f, 0.11f, seed + bar * 5L + q, bright = 0.2f) }; t += beat * 4; bar++ }
                }
            }
        }

        fun hit(name: String, t: Float, seed: Long) {
            when (name) {
                "step" -> noise(t, 0.06f, 0.22f, 700f, seed, decay = 3f)
                "boing", "spring" -> tone(t, 0.5f, 140f, 420f, 0.38f, vib = 0.35f, vibHz = 14f, curve = 0.6f)
                "bonk" -> { tone(t, 0.18f, 620f, 300f, 0.4f); noise(t, 0.03f, 0.3f, 5000f, seed) }
                "thud" -> { tone(t, 0.35f, 95f, 45f, 0.6f); noise(t, 0.12f, 0.35f, 400f, seed, decay = 2.5f) }
                "zip" -> tone(t, 0.2f, 300f, 2400f, 0.16f, "square", curve = 0.5f)
                "whoosh" -> { noise(t, 0.45f, 0.45f, 2200f, seed, hp = 300f, att = 0.18f, decay = 1.3f) }
                "pop" -> { tone(t, 0.07f, 1000f, 300f, 0.38f); noise(t, 0.01f, 0.25f, 8000f, seed) }
                "splat" -> { noise(t, 0.32f, 0.5f, 1400f, seed, decay = 2.2f); tone(t, 0.25f, 180f, 70f, 0.25f, vib = 0.2f, vibHz = 25f) }
                "crash" -> { noise(t, 1.1f, 0.45f, 7000f, seed, hp = 900f, decay = 2.4f); for ((i, f) in listOf(1730f, 2390f, 3170f, 4410f).withIndex()) tone(t + i * 0.04f, 0.6f, f, f * 0.98f, 0.06f); tone(t, 0.3f, 90f, 50f, 0.4f) }
                "squeak" -> { tone(t, 0.08f, 1700f, 2500f, 0.18f); tone(t + 0.08f, 0.08f, 2500f, 1800f, 0.16f) }
                "whistle_up" -> tone(t, 0.75f, 450f, 1800f, 0.22f, vib = 0.012f, vibHz = 6f, att = 0.03f)
                "whistle_down" -> tone(t, 0.75f, 1800f, 380f, 0.22f, vib = 0.012f, vibHz = 6f, att = 0.03f)
                "honk" -> { tone(t, 0.32f, 380f, 360f, 0.17f, "saw", vib = 0.03f, vibHz = 20f, att = 0.01f); tone(t, 0.32f, 452f, 430f, 0.12f, "saw", att = 0.01f) }
                "chime" -> { tone(t, 1.3f, 1320f, 1320f, 0.15f); tone(t, 1.0f, 1980f, 1980f, 0.08f); tone(t + 0.12f, 1.2f, 1760f, 1760f, 0.1f) }
                "bell" -> { tone(t, 1.6f, 880f, 880f, 0.2f); tone(t, 1.2f, 2430f, 2430f, 0.07f) }
                "ding" -> tone(t, 0.7f, 1560f, 1560f, 0.2f)
                "thunder" -> { noise(t, 2.8f, 0.85f, 180f, seed, att = 0.06f, decay = 1.1f); noise(t, 0.4f, 0.3f, 2500f, seed + 1, decay = 3f) }
                "kaboom" -> { noise(t, 1.4f, 0.9f, 300f, seed, decay = 1.4f); tone(t, 0.6f, 80f, 30f, 0.6f); noise(t, 0.3f, 0.4f, 4000f, seed + 2) }
                "splash" -> { noise(t, 0.6f, 0.45f, 4000f, seed, hp = 600f, decay = 1.8f); val r = Sets.Rng(seed); for (k in 0 until 6) tone(t + 0.1f + r.r(0f, 0.4f), 0.06f, r.r(900f, 1600f), r.r(1800f, 2600f), 0.06f) }
                "drip" -> tone(t, 0.12f, 1100f, 1900f, 0.18f, curve = 0.5f)
                "blub" -> for (k in 0 until 3) tone(t + k * 0.09f, 0.08f, 280f + k * 60f, 760f + k * 90f, 0.15f)
                "claps" -> { val r = Sets.Rng(seed); for (k in 0 until 14) noise(t + k * 0.09f + r.r(0f, 0.04f), 0.05f, 0.25f, 3500f, seed + k, hp = 700f, decay = 3f) }
                "gulp" -> { tone(t, 0.12f, 260f, 140f, 0.3f); tone(t + 0.16f, 0.12f, 230f, 120f, 0.25f) }
                "slurp" -> noise(t, 0.5f, 0.3f, 2500f, seed, hp = 500f, att = 0.2f, decay = 0.8f)
                "rattle" -> { for (k in 0 until 12) noise(t + k * 0.04f, 0.02f, 0.2f, 5000f, seed + k, hp = 1500f) }
                "badum" -> { tone(t, 0.2f, 170f, 130f, 0.4f); tone(t + 0.22f, 0.25f, 130f, 95f, 0.42f); noise(t + 0.5f, 0.9f, 0.25f, 9000f, seed, hp = 4000f, decay = 1.6f) }
                "drum_roll" -> { for (k in 0 until 30) noise(t + k * 0.05f, 0.05f, 0.12f + k * 0.004f, 2500f, seed + k, decay = 3f); tone(t + 1.5f, 0.3f, 150f, 80f, 0.4f); noise(t + 1.5f, 1f, 0.25f, 9000f, seed, hp = 4000f, decay = 1.6f) }
                "tick", "snap" -> noise(t, 0.015f, 0.35f, 7000f, seed, hp = 1500f)
                "sparkle" -> { val r = Sets.Rng(seed); for (k in 0 until 7) tone(t + k * 0.06f, 0.3f, r.r(2500f, 4200f), r.r(2500f, 4200f), 0.06f) }
                "wobble" -> tone(t, 0.9f, 260f, 240f, 0.22f, "tri", vib = 0.22f, vibHz = 7f)
                "rip" -> { val r = Sets.Rng(seed); for (k in 0 until 18) noise(t + k * 0.022f + r.r(0f, 0.01f), 0.02f, 0.22f, 6000f, seed + k, hp = 1200f) }
                "buzz" -> tone(t, 0.7f, 150f, 160f, 0.12f, "saw", vib = 0.05f, vibHz = 40f, att = 0.05f)
                "creak" -> tone(t, 0.7f, 85f, 120f, 0.14f, "saw", vib = 0.15f, vibHz = 23f, att = 0.05f)
                "tada" -> { pluck(t, 523f, 0.8f, 0.2f, seed); pluck(t + 0.1f, 659f, 0.8f, 0.2f, seed + 1); pluck(t + 0.2f, 784f, 1.2f, 0.22f, seed + 2); tone(t + 0.2f, 1.1f, 1568f, 1568f, 0.08f) }
                "wahwah" -> { val fs = listOf(311f, 294f, 277f, 262f); for ((i, f) in fs.withIndex()) tone(t + i * 0.42f, if (i == 3) 1.0f else 0.4f, f, if (i == 3) f * 0.97f else f, 0.15f, "saw", vib = if (i == 3) 0.03f else 0.01f, vibHz = 5f, att = 0.04f) }
                "scramble" -> for (k in 0 until 14) noise(t + k * 0.045f, 0.035f, 0.2f, 900f, seed + k, decay = 3f)
                "crunch" -> { val r = Sets.Rng(seed); for (k in 0 until 8) noise(t + k * 0.03f + r.r(0f, 0.02f), 0.04f, 0.28f, 3000f, seed + k, hp = 400f) }
                "tweet" -> { tone(t, 0.08f, 3200f, 4200f, 0.1f); tone(t + 0.1f, 0.08f, 3400f, 4600f, 0.09f) }
                else -> tone(t, 0.1f, 800f, 600f, 0.1f)
            }
        }
    }
}
