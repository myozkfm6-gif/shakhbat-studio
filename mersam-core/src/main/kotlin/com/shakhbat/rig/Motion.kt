package com.shakhbat.rig

import kotlin.math.PI
import kotlin.math.sin

/**
 * مكتبة حركة شخبط (Shakhbat Motion Library): سلوكيات بارامترية تولّد مفاتيح حقيقية قابلة للتحرير على عظام الشخصية،
 * وليست صور GIF أو تسلسلات محفوظة. كل سلوك يقبل: السرعة، المدة، الاتجاه، الشدة، التكرار. السلوكيات تتركب
 * (تسلسل [then] أو توازٍ [with]).
 */
class Clip(val bones: MutableMap<Pair<String, Prop>, MutableList<Key>> = linkedMapOf(), val slots: MutableMap<String, Pair<MutableList<AttachmentKey>, MutableList<ColorKey>>> = linkedMapOf(), var length: Float = 0f) {
    fun key(bone: String, prop: Prop, t: Float, a: Float, b: Float = if (prop == Prop.SCALE) 1f else 0f, curve: Curve = Curve.EASE_IN_OUT) {
        val l = bones.getOrPut(bone to prop) { mutableListOf() }
        l.removeAll { kotlin.math.abs(it.time - t) < 1e-4f }
        l += Key(t, a, b, curve); l.sortBy { it.time }
        if (t > length) length = t
    }
    fun att(slot: String, t: Float, name: String?) { slots.getOrPut(slot) { mutableListOf<AttachmentKey>() to mutableListOf() }.first.apply { removeAll { kotlin.math.abs(it.time - t) < 1e-4f }; add(AttachmentKey(t, name)); sortBy { it.time } }; if (t > length) length = t }
    fun color(slot: String, t: Float, c: Int) { slots.getOrPut(slot) { mutableListOf<AttachmentKey>() to mutableListOf() }.second.apply { add(ColorKey(t, c, Curve.Stepped)); sortBy { it.time } }; if (t > length) length = t }

    /** تسلسل: يضع [o] بعد نهاية هذا المقطع. القيمة الأخيرة لكل مسار تبقى (لا قفز للوضع الأصلي). */
    infix fun then(o: Clip): Clip {
        val off = length
        val out = copy()
        for ((k, keys) in o.bones) {
            val l = out.bones.getOrPut(k) { mutableListOf() }
            // نثبت القيمة الحالية عند بداية المقطع الجديد حتى لا يبدأ من قيمة قديمة
            l.lastOrNull()?.let { last -> if (keys.first().time > 0f) l += last.copy(time = off) } ?: run { if (keys.first().time > 0f) l += Key(off, if (k.second == Prop.SCALE) 1f else 0f, if (k.second == Prop.SCALE) 1f else 0f) }
            keys.forEach { l += it.copy(time = it.time + off) }
            l.sortBy { it.time }
        }
        for ((s, p) in o.slots) {
            val q = out.slots.getOrPut(s) { mutableListOf<AttachmentKey>() to mutableListOf() }
            p.first.forEach { q.first += it.copy(time = it.time + off) }; p.second.forEach { q.second += it.copy(time = it.time + off) }
        }
        out.length = off + o.length
        // المسارات التي لا تكمل في المقطع الجديد تبقى ثابتة حتى النهاية
        for ((_, l) in out.bones) l.lastOrNull()?.let { if (it.time < out.length) l += it.copy(time = out.length, curve = Curve.Linear) }
        return out
    }

    /** توازٍ: يدمج مسارات [o] مع هذا المقطع (عند التعارض على نفس العظمة والخاصية تفوز [o]). */
    infix fun with(o: Clip): Clip {
        val out = copy()
        for ((k, keys) in o.bones) out.bones[k] = keys.toMutableList()
        // الخانات تُدمج (رمشة فوق تعبير مثلاً): كل المفاتيح تبقى مرتبة زمنياً
        for ((s, p) in o.slots) {
            val q = out.slots.getOrPut(s) { mutableListOf<AttachmentKey>() to mutableListOf() }
            q.first += p.first; q.first.sortBy { it.time }; q.second += p.second; q.second.sortBy { it.time }
        }
        out.length = maxOf(length, o.length)
        return out
    }

    fun copy() = Clip(bones.mapValuesTo(linkedMapOf()) { it.value.toMutableList() }, slots.mapValuesTo(linkedMapOf()) { it.value.first.toMutableList() to it.value.second.toMutableList() }, length)

    fun toAnimation(name: String, duration: Float? = null) = Animation(
        name,
        bones.map { (k, v) -> BoneTimeline(k.first, k.second, v.sortedBy { it.time }) },
        slots.map { (s, p) -> SlotTimeline(s, p.first.sortedBy { it.time }, p.second.sortedBy { it.time }) },
        explicitDuration = duration ?: length,
    )
}

object Motion {
    /** رمشة (أو رمشتان) عند [at]. */
    fun blink(at: Float = 0f, double: Boolean = false, speed: Float = 1f): Clip = Clip().apply {
        val d = 0.07f / speed
        fun one(t0: Float) {
            for (s in listOf("L", "R")) {
                att("eye$s", t0, "open"); att("eye$s", t0 + d, "half"); att("eye$s", t0 + 2 * d, "closed"); att("eye$s", t0 + 3.2f * d, "half"); att("eye$s", t0 + 4.2f * d, "open")
                att("pupil$s", t0 + d * 1.5f, null); att("pupil$s", t0 + 3.2f * d, "pupil"); att("glint$s", t0 + d * 1.5f, null); att("glint$s", t0 + 3.2f * d, "glint")
            }
        }
        one(at); if (double) one(at + 5.5f * d)
        length = at + (if (double) 10f else 4.5f) * d
    }

    /** نظرة: تحريك البؤبؤين باتجاه ([dx],[dy]) من -1 إلى 1. */
    fun gaze(dx: Float, dy: Float, at: Float = 0f, dur: Float = 0.25f, eyeR: Float = 6f): Clip = Clip().apply {
        for (s in listOf("L", "R")) { key("pupil$s", Prop.TRANSLATE, at, 0f, 0f); key("pupil$s", Prop.TRANSLATE, at + dur, dx * eyeR, dy * eyeR, Curve.EASE_OUT) }
    }

    /** تنفس هادئ متكرر: الجذع يتمدد قليلاً ويعود (حلقة بلا قفزة). */
    fun breathe(duration: Float = 4f, period: Float = 2f, intensity: Float = 1f): Clip = Clip().apply {
        val n = (duration / period).toInt().coerceAtLeast(1)
        for (i in 0..n) { val t = i * period; key("body", Prop.SCALE, t, 1f, 1f); if (i < n) key("body", Prop.SCALE, t + period / 2, 1f - 0.01f * intensity, 1f + 0.03f * intensity) }
        for (i in 0..n) { val t = i * period; key("head", Prop.ROTATE, t, 0f); if (i < n) key("head", Prop.ROTATE, t + period / 2, 1.5f * intensity) }
    }

    /** تعبير وجه: يغير العينين والفم ويحرك الحاجبين. */
    fun expression(name: String, at: Float = 0f, intensity: Float = 1f): Clip = Clip().apply {
        val (eyes, mouth, brow) = when (name) {
            "smile", "ابتسامة", "سعيد" -> Triple("open", "smile", Triple(0f, 3f, 0f))
            "laugh", "ضحك" -> Triple("happy", "laugh", Triple(0f, 5f, 0f))
            "angry", "غاضب", "زعلان" -> Triple("angry", "angry", Triple(-22f, -4f, 0f))
            "sad", "حزين" -> Triple("half", "sad", Triple(20f, 2f, 0f))
            "fear", "خائف" -> Triple("wide", "E", Triple(15f, 7f, 0f))
            "surprise", "متفاجئ" -> Triple("wide", "surprise", Triple(0f, 9f, 0f))
            "sleepy", "نعسان", "نعسانة" -> Triple("half", "M", Triple(12f, -3f, 0f))
            "sleep", "نايم", "نايمة" -> Triple("closed", "M", Triple(0f, -2f, 0f))
            else -> Triple("open", "rest", Triple(0f, 0f, 0f))
        }
        for (s in listOf("L", "R")) {
            att("eye$s", at, eyes)
            val hide = eyes == "happy"
            att("pupil$s", at, if (hide) null else "pupil"); att("glint$s", at, if (hide) null else "glint")
            val sg = if (s == "L") 1f else -1f
            // الحاجب: الغاضب ينزل للداخل، الحزين يرتفع للداخل
            key("brow$s", Prop.ROTATE, at, 0f); key("brow$s", Prop.ROTATE, at + 0.15f, brow.first * sg * intensity, curve = Curve.EASE_OUT)
            key("brow$s", Prop.TRANSLATE, at, 0f, 0f); key("brow$s", Prop.TRANSLATE, at + 0.15f, 0f, brow.second * intensity, Curve.EASE_OUT)
        }
        att("mouth", at, mouth)
        if (length < at + 0.15f) length = at + 0.15f
    }

    /** تلويح باليد: [repeats] مرات. */
    fun wave(side: String = "L", repeats: Int = 3, speed: Float = 1f): Clip = Clip().apply {
        val sg = if (side == "L") 1f else -1f
        val up = 0.3f / speed; val w = 0.22f / speed
        key("upperArm$side", Prop.ROTATE, 0f, 0f); key("upperArm$side", Prop.ROTATE, up, 150f * sg, curve = Curve.OVERSHOOT)
        key("foreArm$side", Prop.ROTATE, 0f, 0f); key("foreArm$side", Prop.ROTATE, up, 20f * sg)
        att("hand$side", up * 0.5f, "open")
        var t = up
        repeat(repeats) { key("foreArm$side", Prop.ROTATE, t + w, 45f * sg); key("foreArm$side", Prop.ROTATE, t + 2 * w, 5f * sg); t += 2 * w }
        key("upperArm$side", Prop.ROTATE, t, 150f * sg); key("upperArm$side", Prop.ROTATE, t + up, 0f, curve = Curve.EASE_IN_OUT)
        key("foreArm$side", Prop.ROTATE, t + up, 0f)
    }

    /**
     * قفزة كاملة بمبادئ التحريك: تحضير (ضغط ونزول)، انطلاق (تمدد)، صعود، هبوط، تلامس (ضغط ثم استقرار).
     * [height] ارتفاع القفزة، [travel] مسافة أفقية خلال القفزة، [crouch] عمق التحضير.
     */
    fun jump(count: Int = 1, height: Float = 90f, travel: Float = 0f, crouch: Float = 16f, speed: Float = 1f, startX: Float = 0f): Clip {
        var c = Clip()
        var x = startX
        repeat(count) { c = c then oneJump(height, travel, crouch, speed, x); x += travel }
        return c
    }

    private fun oneJump(height: Float, travel: Float, crouch: Float, speed: Float, x0: Float): Clip = Clip().apply {
        val k = 1f / speed
        val tA = 0.18f * k   // نهاية التحضير
        val tL = 0.26f * k   // الإقلاع
        val tP = 0.55f * k   // القمة
        val tH = 0.84f * k   // ملامسة الأرض
        val tS = 0.94f * k   // أقصى ضغط بعد الهبوط
        val tE = 1.14f * k   // استقرار
        // الحوض ينزل في التحضير (القدمان ثابتتان بالـIK) ثم يرتفع
        key("hips", Prop.TRANSLATE, 0f, 0f, 0f); key("hips", Prop.TRANSLATE, tA, 0f, -crouch, Curve.EASE_OUT)
        key("hips", Prop.TRANSLATE, tL, 0f, 4f, Curve.EASE_IN); key("hips", Prop.TRANSLATE, tH, 0f, 0f)
        key("hips", Prop.TRANSLATE, tS, 0f, -crouch * 0.7f, Curve.EASE_OUT); key("hips", Prop.TRANSLATE, tE, 0f, 0f, Curve.OVERSHOOT)
        // الجذر يطير بقوس (قطع مكافئ تقريبي عبر بيزييه): صعود يبطؤ عند القمة وهبوط يتسارع
        key("root", Prop.TRANSLATE, 0f, x0, 0f); key("root", Prop.TRANSLATE, tL, x0, 0f, Curve.EASE_OUT)
        key("root", Prop.TRANSLATE, tP, x0 + travel / 2, height, Curve.EASE_IN); key("root", Prop.TRANSLATE, tH, x0 + travel, 0f, Curve.Linear)
        key("root", Prop.TRANSLATE, tE, x0 + travel, 0f)
        // ضغط وتمدد (Squash & Stretch) مع حفظ الحجم تقريباً
        key("body", Prop.SCALE, 0f, 1f, 1f); key("body", Prop.SCALE, tA, 1.12f, 0.86f, Curve.EASE_OUT)
        key("body", Prop.SCALE, tL, 0.88f, 1.16f); key("body", Prop.SCALE, tP, 1f, 1f)
        key("body", Prop.SCALE, tH - 0.04f * k, 0.92f, 1.1f); key("body", Prop.SCALE, tS, 1.16f, 0.84f, Curve.EASE_OUT); key("body", Prop.SCALE, tE, 1f, 1f, Curve.OVERSHOOT)
        // الذراعان: للخلف في التحضير، للأعلى في الإقلاع، تتأخر في الهبوط (Follow-through)
        for ((s, sg) in listOf("L" to 1f, "R" to -1f)) {
            key("upperArm$s", Prop.ROTATE, 0f, 0f); key("upperArm$s", Prop.ROTATE, tA, -25f * sg); key("upperArm$s", Prop.ROTATE, tL, 120f * sg, curve = Curve.EASE_OUT)
            key("upperArm$s", Prop.ROTATE, tP, 95f * sg); key("upperArm$s", Prop.ROTATE, tS, 30f * sg); key("upperArm$s", Prop.ROTATE, tE, 0f, curve = Curve.OVERSHOOT)
            // القدمان ترتفعان قليلاً عن الجذر في الهواء (الركبتان تنثنيان)
            key("footTarget$s", Prop.TRANSLATE, 0f, 0f, 0f); key("footTarget$s", Prop.TRANSLATE, tL, 0f, 0f); key("footTarget$s", Prop.TRANSLATE, tP, 0f, 14f); key("footTarget$s", Prop.TRANSLATE, tH - 0.04f * k, 0f, 0f, Curve.EASE_IN)
        }
        // الشعر يتأخر عن الرأس (تراكب الحركة)
        key("hair", Prop.ROTATE, 0f, 0f); key("hair", Prop.ROTATE, tL, -14f); key("hair", Prop.ROTATE, tP, 6f); key("hair", Prop.ROTATE, tS, -18f); key("hair", Prop.ROTATE, tE, 0f, curve = Curve.OVERSHOOT)
        key("head", Prop.ROTATE, 0f, 0f); key("head", Prop.ROTATE, tA, -6f); key("head", Prop.ROTATE, tP, 4f); key("head", Prop.ROTATE, tS, -5f); key("head", Prop.ROTATE, tE, 0f)
        length = tE
    }

    /**
     * مشي إلى [toX] بخطوات (وزن، توازن، أقواس): القدم تُرفع بقوس وتنزل، الحوض يهبط عند التلامس ويرتفع عند المرور،
     * والذراعان تتأرجحان عكس الساقين.
     */
    fun walk(fromX: Float, toX: Float, stride: Float = 46f, speed: Float = 1f, bob: Float = 4f): Clip = Clip().apply {
        val dist = toX - fromX
        val dir = if (dist >= 0) 1f else -1f
        val steps = kotlin.math.max(1, kotlin.math.ceil(kotlin.math.abs(dist) / stride).toInt())
        val sl = dist / steps
        val stepT = 0.42f / speed
        key("root", Prop.TRANSLATE, 0f, fromX, 0f, Curve.Linear)
        var planted = mapOf("L" to fromX, "R" to fromX)
        for (i in 0 until steps) {
            val t0 = i * stepT; val t1 = t0 + stepT
            val moving = if (i % 2 == 0) "L" else "R"; val other = if (moving == "L") "R" else "L"
            val rootX = fromX + sl * (i + 1)
            key("root", Prop.TRANSLATE, t1, rootX, 0f, Curve.Linear)
            // أهداف القدمين بالنسبة للجذر: القدم المتحركة تذهب للأمام بقوس؛ المزروعة تبقى في مكانها بالعالم
            val newX = rootX + sl * 0.5f
            fun rel(worldX: Float, rx: Float) = worldX - rx
            key("footTarget$moving", Prop.TRANSLATE, t0, rel(planted.getValue(moving), fromX + sl * i), 0f, Curve.Linear)
            key("footTarget$moving", Prop.TRANSLATE, t0 + stepT / 2, rel((planted.getValue(moving) + newX) / 2, fromX + sl * (i + 0.5f)), 12f, Curve.EASE_OUT)
            key("footTarget$moving", Prop.TRANSLATE, t1, rel(newX, rootX), 0f, Curve.EASE_IN)
            key("footTarget$other", Prop.TRANSLATE, t0, rel(planted.getValue(other), fromX + sl * i), 0f, Curve.Linear)
            key("footTarget$other", Prop.TRANSLATE, t1, rel(planted.getValue(other), rootX), 0f, Curve.Linear)
            planted = planted + (moving to newX)
            key("hips", Prop.TRANSLATE, t0, 0f, -bob); key("hips", Prop.TRANSLATE, t0 + stepT / 2, 0f, bob * 0.6f); key("hips", Prop.TRANSLATE, t1, 0f, -bob)
            val sw = 22f * dir
            key("upperArm$moving", Prop.ROTATE, t1, -sw * (if (moving == "L") 1f else -1f) * 0f - sw); key("upperArm$other", Prop.ROTATE, t1, sw)
            key("body", Prop.ROTATE, t1, -3f * dir)
        }
        val tEnd = steps * stepT
        key("hips", Prop.TRANSLATE, tEnd + 0.15f, 0f, 0f, Curve.OVERSHOOT)
        for (s in listOf("L", "R")) { key("upperArm$s", Prop.ROTATE, tEnd + 0.2f, 0f); key("footTarget$s", Prop.TRANSLATE, tEnd + 0.2f, 0f, 0f) }
        key("body", Prop.ROTATE, tEnd + 0.2f, 0f)
        key("root", Prop.TRANSLATE, tEnd + 0.2f, toX, 0f, Curve.Linear)
    }

    /** إيماءة بالرأس (نعم) أو هز (لا). */
    fun nod(repeats: Int = 2, yes: Boolean = true, speed: Float = 1f): Clip = Clip().apply {
        val d = 0.18f / speed; var t = 0f
        key("head", Prop.ROTATE, 0f, 0f)
        repeat(repeats) {
            if (yes) { key("head", Prop.ROTATE, t + d, -10f); key("head", Prop.ROTATE, t + 2 * d, 3f) }
            else { key("head", Prop.SHEAR, t + d, 0f, 10f); key("head", Prop.SHEAR, t + 2 * d, 0f, -10f) }
            t += 2 * d
        }
        key("head", Prop.ROTATE, t + d, 0f); if (!yes) key("head", Prop.SHEAR, t + d, 0f, 0f)
    }

    /** اهتزاز (رجفة أو ارتطام) بشدة [intensity] بكسل. */
    fun shake(duration: Float = 0.5f, intensity: Float = 6f, freq: Float = 18f): Clip = Clip().apply {
        val n = (duration * freq).toInt().coerceAtLeast(2)
        for (i in 0..n) { val t = i / freq; val f = 1f - i / n.toFloat(); key("hips", Prop.TRANSLATE, t, (if (i % 2 == 0) 1 else -1) * intensity * f, 0f, Curve.Linear) }
        key("hips", Prop.TRANSLATE, n / freq + 0.02f, 0f, 0f)
    }

    /** ارتداد مطاطي في المكان. */
    fun bounce(repeats: Int = 3, height: Float = 20f, period: Float = 0.5f): Clip = Clip().apply {
        for (i in 0 until repeats) {
            val t = i * period
            key("root", Prop.TRANSLATE, t, 0f, 0f, Curve.EASE_OUT); key("root", Prop.TRANSLATE, t + period / 2, 0f, height, Curve.EASE_IN)
            key("body", Prop.SCALE, t, 1.1f, 0.9f, Curve.EASE_OUT); key("body", Prop.SCALE, t + period * 0.2f, 0.95f, 1.06f); key("body", Prop.SCALE, t + period * 0.8f, 1f, 1f)
        }
        key("root", Prop.TRANSLATE, repeats * period, 0f, 0f); key("body", Prop.SCALE, repeats * period + 0.1f, 1f, 1f)
    }

    /** جلوس: الحوض ينزل والركبتان تنثنيان للأمام (القدمان ثابتتان). */
    fun sit(drop: Float = 30f, dur: Float = 0.6f): Clip = Clip().apply {
        key("hips", Prop.TRANSLATE, 0f, 0f, 0f); key("hips", Prop.TRANSLATE, dur, -6f, -drop, Curve.EASE_OUT)
        key("body", Prop.ROTATE, 0f, 0f); key("body", Prop.ROTATE, dur * 0.5f, -12f); key("body", Prop.ROTATE, dur, -3f, curve = Curve.OVERSHOOT)
        for (s in listOf("L", "R")) { key("footTarget$s", Prop.TRANSLATE, 0f, 0f, 0f); key("footTarget$s", Prop.TRANSLATE, dur, 14f, 0f) }
    }

    /** وقوف من الجلوس (عكس [sit]). */
    fun stand(dur: Float = 0.5f): Clip = Clip().apply {
        key("hips", Prop.TRANSLATE, dur, 0f, 0f, Curve.OVERSHOOT); key("body", Prop.ROTATE, dur, 0f)
        for (s in listOf("L", "R")) key("footTarget$s", Prop.TRANSLATE, dur, 0f, 0f)
    }

    /** سقوط على الأرض بتسارع ثم ارتداد بسيط. */
    fun fall(dur: Float = 0.7f): Clip = Clip().apply {
        key("root", Prop.ROTATE, 0f, 0f); key("root", Prop.ROTATE, dur * 0.8f, -85f, curve = Curve.EASE_IN); key("root", Prop.ROTATE, dur, -80f, curve = Curve.EASE_OUT)
        key("root", Prop.TRANSLATE, 0f, 0f, 0f); key("root", Prop.TRANSLATE, dur * 0.8f, 20f, 8f, Curve.EASE_IN); key("root", Prop.TRANSLATE, dur, 20f, 14f)
        for (s in listOf("L", "R")) { key("upperArm$s", Prop.ROTATE, dur * 0.5f, if (s == "L") 130f else -130f) }
    }

    /** يتولد اسم السلوك العربي → دالة؛ يستخدمها الوكيل ومحلل الأوامر الطبيعية. */
    val catalogAr = linkedMapOf(
        "رمش" to "blink", "رمشتين" to "double_blink", "نظرة" to "gaze", "تنفس" to "breathe", "ابتسامة" to "smile", "غضب" to "angry", "خوف" to "fear",
        "تفاجؤ" to "surprise", "حزن" to "sad", "ضحك" to "laugh", "تلويح" to "wave", "قفز" to "jump", "مشي" to "walk", "ركض" to "run",
        "جلوس" to "sit", "وقوف" to "stand", "سقوط" to "fall", "إيماءة" to "nod", "هز الرأس" to "shake_head", "اهتزاز" to "shake", "ارتداد" to "bounce",
    )

    /** أداة: موجة جيبية للمتغيرات الدورية (مثل تأرجح الأشجار في المشهد). */
    fun sine(t: Float, period: Float, amp: Float) = sin(2 * PI.toFloat() * t / period) * amp
}
