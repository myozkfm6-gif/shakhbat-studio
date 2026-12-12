package com.mersam.art

import kotlin.math.PI
import kotlin.math.sin

/**
 * زوايا الذراع بالدرجات: [swing] أمام (+) وخلف (−) في المستوى الجانبي، [abd] إبعاد للخارج، [bend] ثني الكوع،
 * [foreAbd] ميل الساعد نحو الداخل (−) أو الخارج (+) (التقاطع على الصدر يحتاجه).
 */
data class Limb(val swing: Float = 0f, val abd: Float = 8f, val bend: Float = 8f, val foreAbd: Float = 0f)

/** زوايا الساق: [swing] الفخذ للأمام (+)، [knee] ثني الركبة (الساق للخلف)، [foot] ميل القدم. */
data class Leg(val swing: Float = 0f, val abd: Float = 3f, val knee: Float = 0f, val foot: Float = 0f)

/**
 * وضعية كاملة. الاتجاه [yaw]: 0 مواجه للكاميرا، 90 ينظر لليمين، −90 لليسار، 180 ظهره للكاميرا.
 * [support]: إن وُجد فالحوض على هذا الارتفاع (جلوس)، وإلا فالقدم الأدنى على الأرض و[air] ارتفاع القفز.
 * [squash] يمط الجسم عمودياً حول القدمين (الضغط والمط)، و[roll] يدير الجسم كله (نوم، سقوط).
 */
data class Pose(
    val yaw: Float = 0f,
    val headYaw: Float = 0f,
    val headPitch: Float = 0f,
    val headRoll: Float = 0f,
    val lean: Float = 0f,
    val sideLean: Float = 0f,
    val roll: Float = 0f,
    val air: Float = 0f,
    val support: Float? = null,
    val squash: Float = 1f,
    val shiftX: Float = 0f,
    val armR: Limb = Limb(),
    val armL: Limb = Limb(),
    val legR: Leg = Leg(),
    val legL: Leg = Leg(),
    val handR: HandShape = HandShape.RELAX,
    val handL: HandShape = HandShape.RELAX,
    /** ساعدا الذراعين متقاطعان أمام الصدر (رسم خاص يحافظ على تداخل صحيح). */
    val crossed: Boolean = false,
    /** شيء في يد الشخصية (أكل، كتاب، مايك، قلم). */
    val prop: String? = null
) {
    companion object {
        fun lerp(a: Pose, b: Pose, t: Float): Pose {
            fun f(x: Float, y: Float) = x + (y - x) * t
            fun l(x: Limb, y: Limb) = Limb(f(x.swing, y.swing), f(x.abd, y.abd), f(x.bend, y.bend), f(x.foreAbd, y.foreAbd))
            fun g(x: Leg, y: Leg) = Leg(f(x.swing, y.swing), f(x.abd, y.abd), f(x.knee, y.knee), f(x.foot, y.foot))
            val sup = when {
                a.support != null && b.support != null -> f(a.support, b.support)
                t < 0.5f -> a.support
                else -> b.support
            }
            return Pose(
                yaw = f(a.yaw, b.yaw), headYaw = f(a.headYaw, b.headYaw), headPitch = f(a.headPitch, b.headPitch), headRoll = f(a.headRoll, b.headRoll),
                lean = f(a.lean, b.lean), sideLean = f(a.sideLean, b.sideLean), roll = f(a.roll, b.roll), air = f(a.air, b.air), support = sup,
                squash = f(a.squash, b.squash), shiftX = f(a.shiftX, b.shiftX),
                armR = l(a.armR, b.armR), armL = l(a.armL, b.armL), legR = g(a.legR, b.legR), legL = g(a.legL, b.legL),
                handR = if (t < 0.5f) a.handR else b.handR, handL = if (t < 0.5f) a.handL else b.handL,
                crossed = if (t < 0.5f) a.crossed else b.crossed, prop = if (t < 0.5f) a.prop else b.prop
            )
        }
    }
}

/** إطار مفتاحي: وضعية عند زمن نسبي 0..1 من الدورة أو اللقطة، مع تنعيم الدخول إليها. */
data class PoseKey(val t: Float, val pose: Pose, val ease: (Float) -> Float = Ease::inOut)

/**
 * حركة: مفاتيح (Key poses وBreakdowns) يولّد بينها الإطارات البينية (In-betweens) بتنعيم.
 * [cycle] حركة دورية (مشي، رقص)، وإلا فهي حركة تتقدم مرة واحدة (قفزة، جلوس).
 * [travel] المسافة التي يقطعها الجسم في الدورة الواحدة (بوحدات الشخصية) لمنع انزلاق القدمين.
 */
class Motion(val id: String, val ar: String, val keys: List<PoseKey>, val cycle: Boolean, val beats: Float, val travel: Float = 0f) {
    /** الوضعية عند تقدم [u] (عدد الدورات منذ البداية للحركة الدورية، أو 0..1 لغيرها). */
    fun at(u: Float): Pose {
        val t = if (cycle) (u - kotlin.math.floor(u)) else u.coerceIn(0f, 1f)
        if (keys.size == 1) return keys[0].pose
        val next = keys.indexOfFirst { it.t > t }
        if (next == -1) return if (cycle) between(keys.last(), PoseKey(1f, keys[0].pose, keys[0].ease), t) else keys.last().pose
        if (next == 0) return keys[0].pose
        return between(keys[next - 1], keys[next], t)
    }

    private fun between(a: PoseKey, b: PoseKey, t: Float): Pose {
        val span = (b.t - a.t).coerceAtLeast(1e-4f)
        val local = ((t - a.t) / span).coerceIn(0f, 1f)
        return Pose.lerp(a.pose, b.pose, b.ease(local))
    }
}

/**
 * مكتبة الوضعيات والحركات. مبنية على مبادئ التحريك الاثني عشر: التحضير قبل القفز، الضغط والمط،
 * المتابعة، التنعيم، الأقواس (تأتي طبيعياً من الهيكل العظمي)، والتوقيت.
 */
object Poses {
    val STAND = Pose(armR = Limb(2f, 9f, 10f), armL = Limb(-2f, 9f, 10f), legR = Leg(0f, 4f), legL = Leg(0f, 4f))
    val CROSSED = Pose(
        armR = Limb(swing = 18f, abd = 2f, bend = 100f, foreAbd = -62f), armL = Limb(swing = 18f, abd = 2f, bend = 96f, foreAbd = -58f),
        legR = Leg(-3f, 5f), legL = Leg(6f, 2f, 8f), crossed = true, handR = HandShape.RELAX, handL = HandShape.RELAX, sideLean = 3f
    )
    val THINK = Pose(
        armR = Limb(swing = 48f, abd = -8f, bend = 112f, foreAbd = -18f), armL = Limb(swing = 16f, abd = 4f, bend = 92f, foreAbd = -55f),
        handR = HandShape.FIST, headPitch = -6f, headRoll = 5f, legR = Leg(0f, 4f), legL = Leg(5f, 3f, 6f)
    )
    val WAVE_UP = Pose(armR = Limb(swing = 20f, abd = 120f, bend = 35f), handR = HandShape.WAVE, armL = Limb(0f, 9f, 10f))
    val POINT = Pose(armR = Limb(swing = 80f, abd = 10f, bend = 4f), handR = HandShape.POINT, armL = Limb(-4f, 10f, 14f))
    val SAD = Pose(lean = 12f, headPitch = 16f, armR = Limb(4f, 4f, 6f), armL = Limb(4f, 4f, 6f), legR = Leg(0f, 2f), legL = Leg(0f, 2f), squash = 0.97f)
    val SIT = Pose(support = 330f, legR = Leg(88f, 6f, 92f), legL = Leg(88f, 6f, 92f), armR = Limb(22f, 8f, 60f), armL = Limb(22f, 8f, 60f))
    val SLEEP = Pose(roll = -90f, support = 140f, headPitch = 0f, armR = Limb(10f, 20f, 30f), armL = Limb(-10f, 14f, 20f), legR = Leg(8f, 4f, 14f), legL = Leg(-4f, 4f, 6f))
    val SURPRISED = Pose(armR = Limb(10f, 50f, 70f), armL = Limb(10f, 50f, 70f), handR = HandShape.OPEN, handL = HandShape.OPEN, lean = -6f, squash = 1.03f)
    val SCARED = Pose(lean = -8f, armR = Limb(40f, -10f, 120f, -20f), armL = Limb(40f, -10f, 120f, -20f), handR = HandShape.OPEN, handL = HandShape.OPEN, squash = 0.95f)
    val ANGRY = Pose(lean = 8f, armR = Limb(-6f, 16f, 30f), armL = Limb(-6f, 16f, 30f), handR = HandShape.FIST, handL = HandShape.FIST)
    val TALK_A = Pose(armR = Limb(30f, 18f, 70f), handR = HandShape.OPEN, armL = Limb(2f, 10f, 12f))
    val TALK_B = Pose(armR = Limb(12f, 12f, 40f), handR = HandShape.OPEN, armL = Limb(26f, 16f, 66f), handL = HandShape.OPEN, headRoll = -3f)

    /** وضعية بالاسم (الأسماء نفسها التي يرجعها محلل الأفكار). */
    fun named(name: String): Pose = when (name) {
        "crossed_arms" -> CROSSED
        "think" -> THINK
        "wave" -> WAVE_UP
        "point" -> POINT
        "sad" -> SAD
        "sit" -> SIT
        "sleep" -> SLEEP
        "surprised" -> SURPRISED
        "scared" -> SCARED
        "angry" -> ANGRY
        "talk" -> TALK_A
        else -> STAND
    }

    // ---------------------------------------------------------------- الحركات

    /** المشي: 8 إطارات للخطوتين (تماس، هبوط، عبور، صعود) مع أقواس الذراعين المعاكسة للساقين. */
    val WALK: Motion = run {
        val contactR = Pose(legR = Leg(26f, 3f, 4f, -10f), legL = Leg(-22f, 3f, 8f, 18f), armR = Limb(-20f, 8f, 14f), armL = Limb(22f, 8f, 24f), lean = 3f)
        val downR = Pose(legR = Leg(16f, 3f, 22f, 0f), legL = Leg(-26f, 3f, 34f, 22f), armR = Limb(-12f, 8f, 18f), armL = Limb(14f, 8f, 22f), lean = 5f, squash = 0.975f)
        val passR = Pose(legR = Leg(-2f, 3f, 4f), legL = Leg(16f, 3f, 62f, 0f), armR = Limb(0f, 8f, 12f), armL = Limb(0f, 8f, 12f), lean = 3f)
        val upR = Pose(legR = Leg(-16f, 3f, 2f, 10f), legL = Leg(26f, 3f, 24f, -6f), armR = Limb(12f, 8f, 18f), armL = Limb(-12f, 8f, 14f), lean = 3f, squash = 1.02f)
        Motion("walk", "يمشي", listOf(
            PoseKey(0f, contactR), PoseKey(0.125f, downR), PoseKey(0.25f, passR), PoseKey(0.375f, upR),
            PoseKey(0.5f, mirror(contactR)), PoseKey(0.625f, mirror(downR)), PoseKey(0.75f, mirror(passR)), PoseKey(0.875f, mirror(upR))
        ), cycle = true, beats = 1f, travel = 520f)
    }

    /** الركض: 6 مفاتيح، ميلان أكبر، لحظة طيران (الضغط والمط) وثني ذراعين قوي. */
    val RUN: Motion = run {
        val contact = Pose(legR = Leg(34f, 3f, 14f, -8f), legL = Leg(-34f, 3f, 50f, 30f), armR = Limb(-40f, 10f, 80f), armL = Limb(46f, 10f, 92f), lean = 14f, handR = HandShape.FIST, handL = HandShape.FIST)
        val down = Pose(legR = Leg(14f, 3f, 46f), legL = Leg(-30f, 3f, 92f, 30f), armR = Limb(-20f, 10f, 86f), armL = Limb(28f, 10f, 90f), lean = 16f, squash = 0.95f, handR = HandShape.FIST, handL = HandShape.FIST)
        val flight = Pose(legR = Leg(-30f, 3f, 40f, 20f), legL = Leg(48f, 3f, 72f, -10f), armR = Limb(40f, 10f, 90f), armL = Limb(-40f, 10f, 80f), lean = 14f, air = 40f, squash = 1.05f, handR = HandShape.FIST, handL = HandShape.FIST)
        Motion("run", "يركض", listOf(
            PoseKey(0f, contact), PoseKey(0.16f, down), PoseKey(0.33f, flight),
            PoseKey(0.5f, mirror(contact)), PoseKey(0.66f, mirror(down)), PoseKey(0.83f, mirror(flight))
        ), cycle = true, beats = 0.6f, travel = 900f)
    }

    /** القفز: تحضير (انضغاط) ثم انطلاق (مط) ثم قمة ثم هبوط (ضغط) ثم استقرار بتجاوز خفيف. */
    val JUMP: Motion = run {
        val antic = Pose(legR = Leg(30f, 4f, 70f, 0f), legL = Leg(30f, 4f, 70f, 0f), lean = 22f, armR = Limb(-50f, 10f, 20f), armL = Limb(-50f, 10f, 20f), squash = 0.86f)
        val launch = Pose(legR = Leg(-6f, 3f, 4f, 30f), legL = Leg(-6f, 3f, 4f, 30f), lean = -4f, armR = Limb(150f, 20f, 10f), armL = Limb(150f, 20f, 10f), air = 120f, squash = 1.12f, handR = HandShape.OPEN, handL = HandShape.OPEN)
        val apex = Pose(legR = Leg(30f, 6f, 60f), legL = Leg(20f, 6f, 40f), armR = Limb(120f, 40f, 30f), armL = Limb(120f, 40f, 30f), air = 260f, handR = HandShape.OPEN, handL = HandShape.OPEN)
        val land = Pose(legR = Leg(34f, 5f, 76f), legL = Leg(34f, 5f, 76f), lean = 18f, armR = Limb(30f, 40f, 30f), armL = Limb(30f, 40f, 30f), squash = 0.84f)
        Motion("jump", "يقفز", listOf(
            PoseKey(0f, STAND), PoseKey(0.18f, antic, Ease::out), PoseKey(0.3f, launch, Ease::inn), PoseKey(0.5f, apex, Ease::out),
            PoseKey(0.68f, launch.copy(air = 60f, squash = 1.05f), Ease::inn), PoseKey(0.78f, land, Ease::linear), PoseKey(1f, STAND, Ease::overshoot)
        ), cycle = false, beats = 1.4f)
    }

    /** الرقص: تمايل الجسم وتبادل رفع الذراعين بإيقاع (دورة 8 إطارات). */
    val DANCE: Motion = run {
        val a = Pose(sideLean = 10f, armR = Limb(20f, 140f, 40f), armL = Limb(10f, 40f, 90f), legR = Leg(10f, 10f, 20f), legL = Leg(-4f, 6f, 0f), handR = HandShape.OPEN, handL = HandShape.FIST, headRoll = 8f, squash = 0.97f)
        val b = Pose(sideLean = 0f, armR = Limb(30f, 90f, 60f), armL = Limb(30f, 90f, 60f), legR = Leg(0f, 6f, 30f), legL = Leg(0f, 6f, 30f), handR = HandShape.OPEN, handL = HandShape.OPEN, air = 30f, squash = 1.04f)
        Motion("dance", "يرقص", listOf(PoseKey(0f, a), PoseKey(0.25f, b), PoseKey(0.5f, mirror(a)), PoseKey(0.75f, b)), cycle = true, beats = 1f)
    }

    /** الأكل وهو جالس: اليد ترفع اللقمة للفم وتنزل (المتابعة في الرأس). */
    val EAT: Motion = run {
        val down = SIT.copy(armR = Limb(30f, 4f, 70f), handR = HandShape.HOLD, prop = "food")
        val up = SIT.copy(armR = Limb(40f, -10f, 140f, -12f), handR = HandShape.HOLD, headPitch = -4f, prop = "food")
        Motion("eat", "ياكل", listOf(PoseKey(0f, down), PoseKey(0.45f, up), PoseKey(0.6f, up.copy(headPitch = 4f)), PoseKey(1f, down)), cycle = true, beats = 1.6f)
    }

    /** النوم: تنفس بطيء (ارتفاع الصدر) دون تغيير الوضعية. */
    val SLEEP_BREATH: Motion = Motion("sleep", "نايم", listOf(PoseKey(0f, SLEEP), PoseKey(0.5f, SLEEP.copy(squash = 1.03f)), PoseKey(1f, SLEEP)), cycle = true, beats = 2.5f)

    /** وقوف حي: تنفس خفيف حتى لا تتجمد الشخصية. */
    val IDLE: Motion = Motion("idle", "واقف", listOf(PoseKey(0f, STAND), PoseKey(0.5f, STAND.copy(squash = 1.012f, armR = Limb(3f, 10f, 12f), armL = Limb(-3f, 10f, 12f))), PoseKey(1f, STAND)), cycle = true, beats = 2.2f)

    /** التلويح: الذراع يتأرجح في قوس (المتابعة في اليد). */
    val WAVE: Motion = Motion("wave", "يلوّح", listOf(PoseKey(0f, WAVE_UP), PoseKey(0.5f, WAVE_UP.copy(armR = Limb(20f, 140f, 10f))), PoseKey(1f, WAVE_UP)), cycle = true, beats = 0.7f)

    /** الكلام بإيماءات يد متبادلة. */
    val TALK: Motion = Motion("talk", "يتكلم", listOf(PoseKey(0f, TALK_A), PoseKey(0.5f, TALK_B), PoseKey(1f, TALK_A)), cycle = true, beats = 1.8f)

    /** الحزن: كتفان ساقطان وتنهيدة بطيئة. */
    val SAD_IDLE: Motion = Motion("sad", "حزين", listOf(PoseKey(0f, SAD), PoseKey(0.5f, SAD.copy(lean = 16f, headPitch = 22f, squash = 0.95f)), PoseKey(1f, SAD)), cycle = true, beats = 3f)

    /** التفكير: اليد على الذقن وميل الرأس. */
    val THINKING: Motion = Motion("think", "يفكر", listOf(PoseKey(0f, THINK), PoseKey(0.5f, THINK.copy(headRoll = -4f, headPitch = -10f)), PoseKey(1f, THINK)), cycle = true, beats = 2.4f)

    /** الضحك: اهتزاز الجسم للخلف. */
    val LAUGH: Motion = Motion("laugh", "يضحك", listOf(
        PoseKey(0f, STAND.copy(lean = -10f, armR = Limb(10f, 20f, 100f, -40f), armL = Limb(10f, 20f, 100f, -40f))),
        PoseKey(0.5f, STAND.copy(lean = -16f, squash = 1.03f, armR = Limb(10f, 20f, 110f, -40f), armL = Limb(10f, 20f, 110f, -40f)))
    ), cycle = true, beats = 0.5f)

    /** السقوط: يتعثر ويقع على ظهره (حركة واحدة). */
    val FALL: Motion = Motion("fall", "يطيح", listOf(
        PoseKey(0f, STAND), PoseKey(0.25f, SURPRISED.copy(lean = -20f, air = 30f)), PoseKey(0.6f, SURPRISED.copy(roll = 60f, air = 60f), Ease::inn),
        PoseKey(1f, SLEEP.copy(roll = 90f, support = 120f), Ease::out)
    ), cycle = false, beats = 1.2f)

    /** الجلوس من الوقوف. */
    val SIT_DOWN: Motion = Motion("sit_down", "يجلس", listOf(PoseKey(0f, STAND), PoseKey(0.4f, STAND.copy(lean = 25f, legR = Leg(40f, 5f, 50f), legL = Leg(40f, 5f, 50f), squash = 0.95f)), PoseKey(1f, SIT)), cycle = false, beats = 1f)

    val ALL: List<Motion> = listOf(IDLE, WALK, RUN, JUMP, DANCE, EAT, SLEEP_BREATH, WAVE, TALK, SAD_IDLE, THINKING, LAUGH, FALL, SIT_DOWN)

    fun motion(id: String): Motion? = ALL.firstOrNull { it.id == id }

    /** مرآة الوضعية (يمين ↔ يسار) لنصف الدورة الثاني. */
    fun mirror(p: Pose) = p.copy(armR = p.armL, armL = p.armR, legR = p.legL, legL = p.legR, handR = p.handL, handL = p.handR, sideLean = -p.sideLean, headRoll = -p.headRoll)

    /** تذبذب بسيط للاستخدام في الحركات الثانوية. */
    fun wobble(t: Float, amp: Float) = (sin(t * 2 * PI) * amp).toFloat()
}
