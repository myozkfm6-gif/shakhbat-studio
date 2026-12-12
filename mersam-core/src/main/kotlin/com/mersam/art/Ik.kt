package com.mersam.art

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * الحركة العكسية (Inverse Kinematics) لسلسلة عظمين (كتف-كوع-رسغ أو ورك-ركبة-كاحل) بحل تحليلي (قانون جيب التمام).
 * يعطي زاوية العظم الأول (من محور x) وزاوية الانثناء النسبية للثاني، بحيث تصل نهاية السلسلة إلى الهدف.
 * إذا كان الهدف أبعد من مجموع الطولين تتمدد السلسلة نحوه مستقيمة، وإذا كان أقرب من الفرق تنثني لأقصى حد؛
 * الأطوال لا تتغير أبداً. [bend] = +1 أو −1 يحدد جهة الانثناء (الركبة للأمام، الكوع للخلف).
 */
object Ik {
    data class Solution(val a1: Float, val a2: Float, val joint: P, val end: P, val reached: Boolean)

    fun twoBone(root: P, l1: Float, l2: Float, target: P, bend: Int = 1): Solution {
        require(l1 > 0f && l2 > 0f) { "طول العظم لازم يكون أكبر من صفر" }
        val dx = target.x - root.x; val dy = target.y - root.y
        val dRaw = hypot(dx, dy)
        val maxD = l1 + l2; val minD = abs(l1 - l2)
        val d = dRaw.coerceIn(minD + 1e-4f, maxD - 1e-4f)
        val base = atan2(dy, dx)
        // زاوية الكتف عن خط الهدف، وزاوية المفصل الداخلية
        val cosA = ((l1 * l1 + d * d - l2 * l2) / (2 * l1 * d)).coerceIn(-1f, 1f)
        val cosB = ((l1 * l1 + l2 * l2 - d * d) / (2 * l1 * l2)).coerceIn(-1f, 1f)
        val s = if (bend >= 0) 1f else -1f
        val a1 = base - s * acos(cosA)
        val a2 = s * (Math.PI.toFloat() - acos(cosB))
        val joint = P(root.x + l1 * cos(a1), root.y + l1 * sin(a1))
        val end = P(joint.x + l2 * cos(a1 + a2), joint.y + l2 * sin(a1 + a2))
        return Solution(a1, a2, joint, end, dRaw in minD..maxD)
    }
}
