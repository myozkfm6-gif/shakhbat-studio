package com.shakhbat.rig

import kotlin.math.abs

/** منحنى الانتقال من مفتاح إلى التالي. */
sealed interface Curve {
    data object Linear : Curve
    data object Stepped : Curve
    /** بيزييه مُطبَّع (0..1): x للزمن، y للقيمة. */
    data class Bezier(val x1: Float, val y1: Float, val x2: Float, val y2: Float) : Curve

    /**
     * منحنى ناعم يمر بالمفاتيح ويعتمد على المفاتيح المجاورة (مو بس الزوج الحالي):
     * Clamped ما يتجاوز القيم (ما يطلع فوق أو تحت المفتاح)، وTCB يتحكم بالشد والاستمرارية والانحياز.
     * مفهوم مدروس من برامج التحريك (مثل Synfig) ومكتوب من الصفر بمعادلات هيرمت القياسية — بدون نسخ كود.
     */
    data object Clamped : Curve
    data class Tcb(val tension: Float = 0f, val continuity: Float = 0f, val bias: Float = 0f) : Curve

    fun ease(t: Float): Float = when (this) {
        Linear -> t
        Stepped -> 0f
        is Bezier -> solve(t)
        Clamped, is Tcb -> t * t * (3 - 2 * t)   // بدون جيران (زوج وحيد): انسيابية بسيطة
    }
    val spline get() = this is Clamped || this is Tcb

    companion object {
        val EASE_IN_OUT = Bezier(0.42f, 0f, 0.58f, 1f)
        val EASE_OUT = Bezier(0f, 0f, 0.58f, 1f)
        val EASE_IN = Bezier(0.42f, 0f, 1f, 1f)
        /** تجاوز بسيط ثم عودة (Follow-through). */
        val OVERSHOOT = Bezier(0.3f, 0f, 0.4f, 1.35f)
    }
}

private fun Curve.Bezier.solve(x: Float): Float {
    if (x <= 0f) return 0f; if (x >= 1f) return 1f
    fun bx(t: Float) = 3 * (1 - t) * (1 - t) * t * x1 + 3 * (1 - t) * t * t * x2 + t * t * t
    fun by(t: Float) = 3 * (1 - t) * (1 - t) * t * y1 + 3 * (1 - t) * t * t * y2 + t * t * t
    var lo = 0f; var hi = 1f; var t = x
    repeat(30) { val v = bx(t); if (abs(v - x) < 1e-5f) return by(t); if (v < x) lo = t else hi = t; t = (lo + hi) / 2 }
    return by(t)
}

/** مفتاح بقيمة أو قيمتين (x,y). */
data class Key(val time: Float, val a: Float, val b: Float = 0f, val curve: Curve = Curve.Linear)

enum class Prop { ROTATE, TRANSLATE, SCALE, SHEAR }

/** مسار تحريك لعظمة: دوران أو إزاحة أو تحجيم. القيم نسبية لوضعية الإعداد كما في الصيغة. */
data class BoneTimeline(val bone: String, val prop: Prop, val keys: List<Key>) {
    init { require(keys.zipWithNext().all { (p, n) -> n.time >= p.time }) { "مفاتيح غير مرتبة زمنياً في $bone/$prop" } }

    /** القيمة عند [t]، أو null قبل أول مفتاح (لا تأثير). */
    fun sample(t: Float): Pair<Float, Float>? {
        if (keys.isEmpty() || t < keys[0].time) return null
        val last = keys.last()
        if (t >= last.time) return last.a to last.b
        val i = keys.indexOfLast { it.time <= t }
        val k0 = keys[i]; val k1 = keys[i + 1]
        val span = k1.time - k0.time
        if (span > 0f && k0.curve.spline) {
            val u = (t - k0.time) / span
            return Spline.hermite(keys, i, u, Key::a) to Spline.hermite(keys, i, u, Key::b)
        }
        val f = if (span <= 0f) 1f else k0.curve.ease((t - k0.time) / span)
        return (k0.a + (k1.a - k0.a) * f) to (k0.b + (k1.b - k0.b) * f)
    }
}

/** استيفاء هيرمت بين المفتاح i وi+1 بمماسات من الجيران (Clamped أو TCB). */
internal object Spline {
    fun hermite(keys: List<Key>, i: Int, u: Float, v: (Key) -> Float): Float {
        val k0 = keys[i]; val k1 = keys[i + 1]
        val p0 = v(k0); val p1 = v(k1)
        val pm = keys.getOrNull(i - 1)?.let(v) ?: p0; val p2 = keys.getOrNull(i + 2)?.let(v) ?: p1
        // تصحيح فرق المدد بين المقاطع حتى السرعة تبقى متصلة عند المفتاح
        val dt = k1.time - k0.time
        val dPrev = keys.getOrNull(i - 1)?.let { k0.time - it.time } ?: dt
        val dNext = keys.getOrNull(i + 2)?.let { it.time - k1.time } ?: dt
        val m0 = outTangent(k0.curve, pm, p0, p1) * (2 * dt / (dPrev + dt))
        val m1 = inTangent(k1.curve.takeIf { it.spline } ?: k0.curve, p0, p1, p2) * (2 * dt / (dt + dNext))
        val u2 = u * u; val u3 = u2 * u
        return (2 * u3 - 3 * u2 + 1) * p0 + (u3 - 2 * u2 + u) * m0 + (-2 * u3 + 3 * u2) * p1 + (u3 - u2) * m1
    }

    /** مماس الخروج من مفتاح قيمته b بين a (قبله) وc (بعده). */
    private fun outTangent(c: Curve, a: Float, b: Float, cc: Float): Float = when (c) {
        is Curve.Tcb -> (1 - c.tension) * (1 + c.continuity) * (1 + c.bias) / 2 * (b - a) + (1 - c.tension) * (1 - c.continuity) * (1 - c.bias) / 2 * (cc - b)
        else -> clamped(a, b, cc)
    }
    private fun inTangent(c: Curve, a: Float, b: Float, cc: Float): Float = when (c) {
        is Curve.Tcb -> (1 - c.tension) * (1 - c.continuity) * (1 + c.bias) / 2 * (b - a) + (1 - c.tension) * (1 + c.continuity) * (1 - c.bias) / 2 * (cc - b)
        else -> clamped(a, b, cc)
    }
    /** مماس كاتمول-روم بس يصير صفر عند القمم ومحدود حتى المنحنى ما يتجاوز المفاتيح. */
    private fun clamped(a: Float, b: Float, c: Float): Float {
        val d0 = b - a; val d1 = c - b
        if (d0 * d1 <= 0f) return 0f
        val m = (d0 + d1) / 2
        val lim = 3 * minOf(abs(d0), abs(d1))
        return if (abs(m) > lim) kotlin.math.sign(m) * lim else m
    }
}

data class AttachmentKey(val time: Float, val name: String?)
data class ColorKey(val time: Float, val color: Int, val curve: Curve = Curve.Linear)
data class SlotTimeline(val slot: String, val attachments: List<AttachmentKey> = emptyList(), val colors: List<ColorKey> = emptyList())
data class DrawOrderKey(val time: Float, val order: List<String>?)
data class IkKey(val time: Float, val mix: Float, val bendPositive: Boolean)
data class EventKey(val time: Float, val name: String, val text: String = "")

/** حركة كاملة: مسارات عظام وخانات وترتيب رسم. كل شيء قابل للتحرير (لا شيء مسطح). */
data class Animation(
    val name: String,
    val bones: List<BoneTimeline> = emptyList(),
    val slots: List<SlotTimeline> = emptyList(),
    val drawOrder: List<DrawOrderKey> = emptyList(),
    val events: List<EventKey> = emptyList(),
    /** مدة صريحة؛ إن لم تُعطَ = زمن آخر مفتاح. */
    val explicitDuration: Float? = null,
) {
    val duration: Float get() = explicitDuration ?: maxOf(
        bones.maxOfOrNull { it.keys.lastOrNull()?.time ?: 0f } ?: 0f,
        slots.maxOfOrNull { s -> maxOf(s.attachments.lastOrNull()?.time ?: 0f, s.colors.lastOrNull()?.time ?: 0f) } ?: 0f,
        drawOrder.lastOrNull()?.time ?: 0f,
    )

    /**
     * يطبق الحركة على الهيكل بوزن [alpha] (1 = استبدال، أقل = مزج). [additive] يضيف فوق القيم الحالية
     * بدل الاستبدال: هكذا تتركب السلوكيات (رمش + تنفس + مشي).
     */
    fun apply(sk: Skeleton, time: Float, loop: Boolean, alpha: Float = 1f, additive: Boolean = false) {
        val d = duration
        val t = if (loop && d > 0f) ((time % d) + d) % d else time.coerceAtMost(if (d > 0f) d else time)
        for (tl in bones) {
            val b = sk.findBone(tl.bone) ?: continue
            val (va, vb) = tl.sample(t) ?: continue
            when (tl.prop) {
                Prop.ROTATE -> b.rotation = mix(b.rotation, if (additive) b.rotation + va else b.data.rotation + va, alpha)
                Prop.TRANSLATE -> {
                    b.x = mix(b.x, if (additive) b.x + va else b.data.x + va, alpha)
                    b.y = mix(b.y, if (additive) b.y + vb else b.data.y + vb, alpha)
                }
                Prop.SCALE -> {
                    b.scaleX = mix(b.scaleX, if (additive) b.scaleX * va else b.data.scaleX * va, alpha)
                    b.scaleY = mix(b.scaleY, if (additive) b.scaleY * vb else b.data.scaleY * vb, alpha)
                }
                Prop.SHEAR -> {
                    b.shearX = mix(b.shearX, if (additive) b.shearX + va else b.data.shearX + va, alpha)
                    b.shearY = mix(b.shearY, if (additive) b.shearY + vb else b.data.shearY + vb, alpha)
                }
            }
        }
        for (st in slots) {
            val idx = sk.data.slotIndex[st.slot] ?: continue
            val s = sk.slots[idx]
            if (alpha >= 0.5f) st.attachments.lastOrNull { it.time <= t }?.let { s.attachment = it.name }
            colorAt(st.colors, t)?.let { s.color = if (alpha >= 1f) it else lerpColor(s.color, it, alpha) }
        }
        if (alpha >= 0.5f) drawOrder.lastOrNull { it.time <= t }?.let { k ->
            sk.drawOrder = if (k.order == null) sk.slots.toMutableList() else k.order.mapNotNull { n -> sk.data.slotIndex[n]?.let { sk.slots[it] } }.toMutableList()
        }
    }

    companion object {
        fun mix(a: Float, b: Float, alpha: Float) = if (alpha >= 1f) b else a + (b - a) * alpha

        fun colorAt(keys: List<ColorKey>, t: Float): Int? {
            if (keys.isEmpty() || t < keys[0].time) return null
            if (t >= keys.last().time) return keys.last().color
            val i = keys.indexOfLast { it.time <= t }
            val k0 = keys[i]; val k1 = keys[i + 1]
            val f = k0.curve.ease((t - k0.time) / (k1.time - k0.time).coerceAtLeast(1e-6f))
            return lerpColor(k0.color, k1.color, f)
        }

        fun lerpColor(a: Int, b: Int, f: Float): Int {
            fun ch(s: Int) = (((a ushr s) and 255) + ((((b ushr s) and 255) - ((a ushr s) and 255)) * f)).toInt().coerceIn(0, 255) shl s
            return ch(24) or ch(16) or ch(8) or ch(0)
        }
    }
}

/** طبقة تشغيل: حركة على مسار، مع تكرار ومزج انتقالي (Crossfade). */
class Track(val animation: Animation, val loop: Boolean, val additive: Boolean = false, val speed: Float = 1f, val start: Float = 0f)

/** مُشغّل بعدة مسارات تتركب بالترتيب، مع انتقال ناعم بين حركتين. */
class Player(val skeleton: Skeleton) {
    val tracks = mutableListOf<Track>()
    private var fadeFrom: Track? = null
    private var fadeStart = 0f
    private var fadeLen = 0f

    fun set(index: Int, track: Track, mix: Float = 0f, now: Float = 0f) {
        while (tracks.size <= index) tracks += Track(Animation("فارغ"), false)
        if (mix > 0f && index == 0) { fadeFrom = tracks[0]; fadeStart = now; fadeLen = mix }
        tracks[index] = track
    }

    /** يضع الهيكل على الوضعية عند الزمن [t] (ثوانٍ) ويحسب العالم. */
    fun pose(t: Float) {
        skeleton.setupPose()
        val from = fadeFrom
        val fadeAlpha = if (from != null && fadeLen > 0f) ((t - fadeStart) / fadeLen).coerceIn(0f, 1f) else 1f
        if (from != null && fadeAlpha < 1f) from.animation.apply(skeleton, (t - from.start) * from.speed, from.loop)
        for ((i, tr) in tracks.withIndex()) {
            val local = (t - tr.start) * tr.speed
            if (local < 0f) continue
            tr.animation.apply(skeleton, local, tr.loop, if (i == 0) fadeAlpha else 1f, tr.additive)
        }
        skeleton.updateWorld()
    }
}
