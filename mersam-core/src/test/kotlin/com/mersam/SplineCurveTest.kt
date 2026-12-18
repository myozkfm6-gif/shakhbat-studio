package com.mersam

import com.shakhbat.rig.BoneTimeline
import com.shakhbat.rig.Curve
import com.shakhbat.rig.Key
import com.shakhbat.rig.Prop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SplineCurveTest {
    private fun tl(c: Curve, vararg kv: Pair<Float, Float>) = BoneTimeline("arm", Prop.ROTATE, kv.map { Key(it.first, it.second, 0f, c) })

    @Test fun clampedPassesThroughKeysAndNeverOvershoots() {
        val t = tl(Curve.Clamped, 0f to 0f, 1f to 90f, 2f to 90f, 3f to 0f)
        listOf(0f to 0f, 1f to 90f, 2f to 90f, 3f to 0f).forEach { (x, v) -> assertEquals(v, t.sample(x)!!.first, 1e-3f) }
        var mx = -1e9f; var mn = 1e9f
        for (i in 0..300) { val v = t.sample(i / 100f)!!.first; mx = maxOf(mx, v); mn = minOf(mn, v) }
        assertTrue("تجاوز $mx", mx <= 90.001f); assertTrue("نزل تحت $mn", mn >= -0.001f)
        // الحركة ناعمة: السرعة متصلة عند المفتاح الوسطي (فرق صغير بين يمين ويسار المفتاح)
        val m = tl(Curve.Clamped, 0f to 0f, 1f to 50f, 2f to 100f)
        val left = (m.sample(1f)!!.first - m.sample(0.99f)!!.first) / 0.01f; val right = (m.sample(1.01f)!!.first - m.sample(1f)!!.first) / 0.01f
        assertEquals(left, right, 2f)
    }

    @Test fun tcbTensionOneIsLinearAndBiasShiftsMotion() {
        val lin = tl(Curve.Tcb(tension = 1f), 0f to 0f, 1f to 100f, 2f to 0f)
        assertEquals(50f, lin.sample(0.5f)!!.first, 15f)
        val loose = tl(Curve.Tcb(), 0f to 0f, 1f to 100f, 2f to 100f, 3f to 0f)
        assertEquals(100f, loose.sample(1f)!!.first, 1e-3f)
        val early = tl(Curve.Tcb(bias = 1f), 0f to 0f, 1f to 50f, 2f to 100f).sample(1.25f)!!.first
        val late = tl(Curve.Tcb(bias = -1f), 0f to 0f, 1f to 50f, 2f to 100f).sample(1.25f)!!.first
        assertTrue("$early vs $late", early != late)
    }
}
