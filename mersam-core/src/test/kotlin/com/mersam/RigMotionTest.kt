package com.mersam

import com.mersam.art.Picture
import com.shakhbat.rig.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO

/** اختبارات القبول §12.3 و§12.4 والمكتبة الحركية. */
class RigMotionTest {
    private val framesDir: File? = System.getenv("SHAKHBAT_FRAMES")?.let { File(it) }

    private fun dump(name: String, n: Int, pic: (Int) -> Picture) {
        val dir = framesDir?.let { File(it, name) } ?: return
        dir.mkdirs()
        for (f in 0 until n) ImageIO.write(AwtInk.render(pic(f)), "png", File(dir, "f%04d.png".format(f)))
    }

    @Test fun bloodDropCommand() {
        val plan = MotionCommand.plan("ارسم قطرة دم حمراء تسقط من الأعلى باستمرار، مدة الفيديو 15 ثانية، بنسبة 16:9، Frame-by-Frame، وتكرر بلا توقف")
        assertNotNull(plan); plan!!
        assertEquals(Method.FBF, plan.method)
        assertEquals("blood", plan.params["liquid"])
        assertEquals("false", plan.params["bounce"])
        assertEquals(1920, plan.width); assertEquals(1080, plan.height)
        assertEquals(360, plan.frames)
        val seq = BloodDrop.sequence(BloodDrop.Spec(seconds = plan.seconds, fps = plan.fps))
        assertEquals(360, seq.frameCount)
        assertEquals(15f, seq.duration, 1e-4f)
        // كل إطار رسم مستقل قابل للتحرير
        assertEquals(360, seq.drawings.size)
        // الحلقة بلا قفزة: الإطار التالي بعد الأخير = الأول
        assertTrue(seq.seamlessWith(BloodDrop.frame(BloodDrop.Spec(), 1f)))
        // دم وليس ماء
        assertTrue(seq.drawings.flatMap { it.inks }.filter { it.part == "قطرة" }.all { BloodDrop.looksLikeBlood(it.fill!!) })
        // القطرة تسقط فعلاً: في نصف الدورة الثاني تنزل للأسفل إطاراً بعد إطار
        val ys = (22..29).map { f -> seq.drawings[f].inks.filter { it.part == "قطرة" }.maxOf { ink -> ink.cmds.mapNotNull { (it as? com.mersam.art.Cmd.Cubic)?.p?.y }.maxOrNull() ?: 0f } }
        assertTrue("القطرة لا تسقط: $ys", ys.zipWithNext().all { (a, b) -> b >= a })
        AwtInk.save(seq.onion(20, 2, 1), "blood_onion")
        for (f in listOf(0, 8, 12, 16, 22, 26)) AwtInk.save(seq.picture(f), "blood_f$f")
        dump("blood", seq.frameCount) { seq.picture(it) }
        println(seq.timingChart().take(3))
    }

    @Test fun luzJumpsThreeTimesThenMovesToTheEnd() {
        val plan = MotionCommand.plan("خلي لوز يقفز ثلاث مرات، ثم يتحرك من مكانه إلى نهاية الصفحة، بنسبة 16:9")
        assertNotNull(plan); plan!!
        assertEquals(Method.BONES, plan.method)
        assertEquals("3", plan.params["jumps"]); assertEquals("true", plan.params["toEnd"])
        println(plan.summaryAr())
        val shot = BoneShot.fromPlan(plan)
        val s = shot.samples()
        assertEquals((shot.plan.seconds * shot.plan.fps).toInt(), s.size)
        // عدد القفزات = عدد فترات الطيران
        var airborne = 0; var inAir = false
        val liftoffs = mutableListOf<Int>()
        for (x in s) { val up = x.rootY > 2f; if (up && !inAir) { airborne++; liftoffs += x.frame }; inAir = up }
        assertEquals("عدد القفزات", 3, airborne)
        // تحضير قبل كل إقلاع: الحوض ينزل والجذع ينضغط
        for (lf in liftoffs) {
            val before = s.subList(maxOf(0, lf - 8), lf)
            assertTrue("لا تحضير قبل الإطار $lf", before.any { it.hipsDy < -8f && it.bodySy < 0.95f })
        }
        assertTrue("لا تمدد عند الإقلاع", s.any { it.bodySy > 1.1f })
        assertTrue("لا ضغط عند الهبوط", s.count { it.bodySy < 0.9f } >= 6)
        // بعد القفزات يتحرك إلى نهاية الصفحة
        val lastJumpEnd = liftoffs.last() + 30
        assertTrue(s.drop(lastJumpEnd).first().rootX < s.last().rootX - 500f)
        val halfWorld = shot.plan.width / 2f / shot.cam.zoom
        assertTrue("لم يصل لنهاية الصفحة: ${s.last().rootX}", s.last().rootX > halfWorld * 0.8f)
        // أثناء القفزات لا يتحرك أفقياً (يقفز في مكانه أولاً)
        assertEquals(s.first().rootX, s[lastJumpEnd - 25].rootX, 0.5f)
        // يبقى داخل الإطار
        assertTrue(s.all { shot.cam.sx(it.rootX) in 0f..shot.plan.width.toFloat() })
        for (f in listOf(0, liftoffs[0] - 3, liftoffs[0] + 4, liftoffs[0] + 9, liftoffs[0] + 18, s.size - 40, s.size - 1)) AwtInk.save(shot.picture(f), "luz_f$f")
        dump("luz", s.size) { shot.picture(it) }
    }

    @Test fun naturalCommandsWithoutMeaningAreNotGuessed() {
        assertNull(MotionCommand.plan("شلونك اليوم؟"))
        assertEquals("2", MotionCommand.plan("خلي بندق ينط مرتين")!!.params["jumps"])
        assertEquals(30f, MotionCommand.seconds("فيديو ٣٠ ثانية")!!, 0.01f)
    }

    @Test fun motionLibraryComposes() {
        val clip = (Motion.wave("L", 3) with Motion.blink(0.2f, double = true)) then Motion.expression("laugh") then Motion.nod(2)
        val a = clip.toAnimation("compose")
        assertTrue(a.duration > 1.5f)
        val sk = Skeleton(CharacterBuilder.build(Cast.BUNDUQ))
        val p = Player(sk).apply { set(0, Track(a, false)) }
        p.pose(0.3f)
        assertTrue("اليد لم ترتفع", sk.bone("upperArmL").rotation - sk.bone("upperArmL").data.rotation > 100f)
        p.pose(a.duration - 0.01f)
        assertEquals("laugh", sk.slot("mouth").attachment)
        // كل السلوكيات في الكتالوج تبني مفاتيح حقيقية
        val all = listOf(Motion.blink(), Motion.gaze(1f, 0f), Motion.breathe(), Motion.expression("angry"), Motion.wave(), Motion.jump(1), Motion.walk(0f, 200f),
            Motion.nod(), Motion.shake(), Motion.bounce(), Motion.sit(), Motion.stand(), Motion.fall())
        assertTrue(all.all { it.length > 0f && (it.bones.isNotEmpty() || it.slots.isNotEmpty()) })
        // ورقة تعابير
        val pics = ArrayList<com.mersam.art.Ink>()
        listOf("rest", "smile", "laugh", "angry", "sad", "fear", "surprise").forEachIndexed { i, e ->
            val s2 = Skeleton(CharacterBuilder.build(Cast.LUZ)); val pl = Player(s2).apply { set(0, Track(Motion.expression(e).toAnimation(e), false)) }
            pl.pose(1f)
            pics += RigRender.items(s2, Camera(1400, 360, originX = 100f + i * 200f, originY = 330f, zoom = 1.05f)).filterIsInstance<DrawItem.Vec>().map { it.ink }
        }
        AwtInk.save(Picture(1400, 360, -1, pics), "luz_expressions")
    }
}
