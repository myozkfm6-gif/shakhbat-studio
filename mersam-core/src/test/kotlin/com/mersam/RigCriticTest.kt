package com.mersam

import com.shakhbat.rig.*
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** المواصفات §15: العين الناقدة تكتشف الأخطاء الحقيقية وما تشتكي من حركة سليمة. */
class RigCriticTest {
    private val luz = CharacterBuilder.build(Cast.LUZ, View.SIDE)

    @Test fun healthyCharactersHaveNoSeriousRigProblems() {
        for (c in listOf(Cast.BUNDUQ, Cast.LUZ)) for (v in View.entries) {
            val r = RigCritic.rig(CharacterBuilder.build(c, v))
            assertTrue("${c.nameAr} $v\n" + r.summaryAr(), r.ok)
        }
    }

    @Test fun luzJumpPassesAndHasAnticipation() {
        val anim = Motion.jump(count = 3).toAnimation("jump")
        val r = RigCritic.motion(luz, anim)
        println(r.summaryAr())
        assertTrue(r.summaryAr(), r.ok)
        assertFalse(r.summaryAr(), r.findings.any { it.code == "anticipation" || it.code == "stretch" && it.severity == RigCritic.Severity.HIGH })
    }

    @Test fun jumpWithoutAnticipationIsFlagged() {
        val c = Clip()
        c.key("hips", Prop.TRANSLATE, 0f, 0f, 0f, Curve.Linear)
        c.key("hips", Prop.TRANSLATE, 0.25f, 0f, 160f, Curve.Linear)
        c.key("hips", Prop.TRANSLATE, 0.6f, 0f, 0f, Curve.Linear)
        val r = RigCritic.motion(luz, c.toAnimation("bad_jump"))
        assertTrue(r.summaryAr(), r.findings.any { it.code == "anticipation" })
    }

    @Test fun brokenLoopPopAndOverLimitAreFlagged() {
        val c = Clip()
        c.key("hips", Prop.TRANSLATE, 0f, 0f, 0f, Curve.Stepped)
        c.key("hips", Prop.TRANSLATE, 0.5f, 400f, 0f, Curve.Stepped)   // قفزة بإطار واحد
        c.key("head", Prop.ROTATE, 0f, 0f, curve = Curve.Linear)
        c.key("head", Prop.ROTATE, 1f, 170f, curve = Curve.Linear)     // خارج حدود الرقبة، والتكرار ما يرجع
        val r = RigCritic.motion(luz, c.toAnimation("broken"), loop = true)
        println(r.summaryAr())
        assertTrue(r.summaryAr(), r.findings.any { it.code == "pop" })
        assertTrue(r.summaryAr(), r.findings.any { it.code == "loop" })
        assertTrue(r.summaryAr(), r.findings.any { it.code == "limit" && it.autoFixed })
    }

    @Test fun overStretchedWeightsAreSerious() {
        val c = Clip()
        c.key("thighL", Prop.SCALE, 0f, 1f, 1f, Curve.Linear)
        c.key("thighL", Prop.SCALE, 0.5f, 3.2f, 1f, Curve.Linear)
        val r = RigCritic.motion(luz, c.toAnimation("stretch"))
        assertTrue(r.summaryAr(), r.findings.any { it.code == "stretch" && it.severity == RigCritic.Severity.HIGH })
    }
}
