package com.mersam.art

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** نقطة ثلاثية الأبعاد في فضاء جسم الشخصية: x يمين الشخصية، y للأسفل، z للأمام (حيث تنظر). */
data class V3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: V3) = V3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: V3) = V3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Float) = V3(x * k, y * k, z * k)
}

/** دوران ثلاثي: ميل أمامي (حول x) ثم ميل جانبي (حول z). */
private fun lean(v: V3, fwdDeg: Float, sideDeg: Float): V3 {
    val a = fwdDeg * DEG; val ca = cos(a); val sa = sin(a)
    val y1 = v.y * ca + v.z * sa
    val z1 = -v.y * sa + v.z * ca
    val b = sideDeg * DEG; val cb = cos(b); val sb = sin(b)
    return V3(v.x * cb - y1 * sb, v.x * sb + y1 * cb, z1)
}

/** اتجاه طرف من زاوية التأرجح (أمام/خلف) وزاوية الإبعاد (خارج/داخل) لجهة [side] (+1 يمين، −1 يسار). */
private fun dir(swingDeg: Float, abdDeg: Float, side: Float): V3 {
    val t = swingDeg * DEG; val f = abdDeg * DEG
    return V3(side * sin(f), cos(f) * cos(t), cos(f) * sin(t))
}

/**
 * هيكل الشخصية محلولاً: مواضع المفاصل ثلاثية الأبعاد ثم إسقاطها على الشاشة حسب اتجاه الجسم.
 * لأن الهيكل واحد، تخرج الشخصية من الأمام والجانب والخلف بنفس النسب (ورقة الدوران Turnaround) وبأطوال أطراف ثابتة.
 */
class Rig(val spec: CharacterSpec, val pose: Pose) {
    val j3 = HashMap<String, V3>()
    val p2 = HashMap<String, P>()
    val depth = HashMap<String, Float>()
    val yaw = pose.yaw
    val cosY = cos(yaw * DEG)
    val sinY = sin(yaw * DEG)

    init { solve() }

    private fun solve() {
        val s = spec
        val ankleY0 = -s.footH
        val hipY0 = ankleY0 - s.legLen
        val pelvis = V3(0f, hipY0, 0f)
        fun up(v: V3) = lean(v, pose.lean, pose.sideLean)
        val chest = pelvis + up(V3(0f, -s.torsoLen, 0f))
        val neckTop = chest + up(V3(0f, -s.neckLen, 0f))
        val headC = neckTop + lean(lean(V3(0f, -s.headH / 2f, 0f), pose.headPitch, pose.headRoll), pose.lean, pose.sideLean)
        j3["pelvis"] = pelvis; j3["chest"] = chest; j3["neck"] = neckTop; j3["head"] = headC
        for ((side, key, limb) in listOf(Triple(1f, "R", pose.armR), Triple(-1f, "L", pose.armL))) {
            val sh = chest + up(V3(side * s.shoulderHalfW, s.armR * 0.7f, 0f))
            val d1 = up(dir(limb.swing, limb.abd, side))
            val el = sh + d1 * s.upperArm
            val d2 = up(dir(limb.swing + limb.bend, limb.abd * 0.5f + limb.foreAbd, side))
            val wr = el + d2 * s.foreArm
            val hd = wr + d2 * s.handLen
            j3["shoulder$key"] = sh; j3["elbow$key"] = el; j3["wrist$key"] = wr; j3["hand$key"] = hd
        }
        val half = s.legLen / 2f
        for ((side, key, leg) in listOf(Triple(1f, "R", pose.legR), Triple(-1f, "L", pose.legL))) {
            val hip = pelvis + lean(V3(side * s.hipHalfW, 0f, 0f), 0f, pose.sideLean * 0.3f)
            val d1 = dir(leg.swing, leg.abd, side)
            val knee = hip + d1 * half
            val d2 = dir(leg.swing - leg.knee, leg.abd, side)
            val ankle = knee + d2 * half
            val fp = (leg.foot) * DEG
            val toeDir = V3(0f, sin(fp), cos(fp))
            val toe = ankle + toeDir * (s.footLen * 0.72f) + V3(0f, s.footH * 0.5f, 0f)
            val heel = ankle - toeDir * (s.footLen * 0.28f) + V3(0f, s.footH * 0.5f, 0f)
            j3["hip$key"] = hip; j3["knee$key"] = knee; j3["ankle$key"] = ankle; j3["toe$key"] = toe; j3["heel$key"] = heel
        }
        // الأرض: القدم الأدنى على y = 0 (أو الحوض على ارتفاع الجلوس)، ثم القفز
        val dy = if (pose.support != null) -pose.support - pelvis.y else {
            val lowest = listOf("ankleR", "ankleL", "toeR", "toeL", "heelR", "heelL").maxOf { k ->
                val v = j3[k]!!; if (k.startsWith("ankle")) v.y + s.footH else v.y + s.footH * 0.5f
            }
            -lowest - pose.air
        }
        // الضغط والمط حول نقطة التماس مع الأرض، مع حفظ الحجم تقريباً
        val sy = pose.squash
        val sx = 1f / sqrt(sy)
        val groundY = if (pose.support != null) 0f else -pose.air
        for ((k, v) in j3.entries.toList()) {
            val y = v.y + dy
            j3[k] = V3(v.x * sx, groundY + (y - groundY) * sy, v.z * sx)
        }
        for ((k, v) in j3) {
            p2[k] = P(-v.x * cosY + v.z * sinY + pose.shiftX, v.y)
            depth[k] = v.x * sinY + v.z * cosY
        }
        if (pose.roll != 0f) {
            val pivot = p2["pelvis"]!!
            val x = Xf.rAt(pose.roll, pivot)
            for (k in p2.keys.toList()) p2[k] = x.map(p2[k]!!)
        }
    }

    /** نصف عرض جزء يُرى من زاوية الدوران: يمزج العرض الأمامي والعمق الجانبي. */
    fun seenHalf(halfW: Float, halfD: Float): Float = sqrt((halfW * cosY) * (halfW * cosY) + (halfD * sinY) * (halfD * sinY))

    /** هل الوجه ظاهر (ليس من الخلف). */
    val faceVisible get() = cos((yaw + pose.headYaw) * DEG) > -0.3f

    /** إزاحة الوجه الأفقية نسبةً لنصف عرض الرأس (−1..1). */
    val faceU get() = sin((yaw + pose.headYaw) * DEG)
    val faceC get() = cos((yaw + pose.headYaw) * DEG)

    /** عرض الكتفين الظاهر، لاختبار ثبات النسب. */
    fun boneLen(a: String, b: String): Float {
        val u = j3[a]!!; val v = j3[b]!!
        return sqrt((u.x - v.x) * (u.x - v.x) + (u.y - v.y) * (u.y - v.y) + (u.z - v.z) * (u.z - v.z))
    }

    fun d(k: String) = depth[k] ?: 0f
    fun avgDepth(vararg k: String) = k.map { d(it) }.average().toFloat()
    fun maxAbs(a: Float, b: Float) = max(abs(a), abs(b))
}
