package com.mersam

import com.mersam.art.Label
import com.mersam.art.Picture
import com.shakhbat.rig.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class RigCoreTest {
    @Test fun charactersAreValidAndEditable() {
        for (d in Cast.ALL) for (v in View.entries) {
            val data = CharacterBuilder.build(d, v)
            assertTrue("${d.id}/$v: ${data.validate()}", data.validate().isEmpty())
            val needed = listOf("head", "face", "jaw", "eyeL", "browL", "mouth", "body", "upperArmL", "foreArmL", "handL", "thighL", "shinL", "footL", "hair")
            for (b in needed) assertTrue("${d.id}: missing bone $b", b in data.boneIndex)
            val sk = Skeleton(data); sk.updateWorld()
            val items = RigRender.items(sk, Camera(800, 600))
            assertTrue("${d.id}/$v: نوع الرسم مسطح؟", items.size >= 10)
        }
    }

    @Test fun jsonRoundTripKeepsEverything() {
        val d = CharacterBuilder.build(Cast.LUZ, View.THREE_Q)
        val text = RigJson.write(d)
        val r = ImportReport()
        val back = RigJson.read(text, r)
        assertEquals(d.bones, back.bones)
        assertEquals(d.slots.map { it.name }, back.slots.map { it.name })
        assertEquals(d.skins[0].attachments.keys, back.skins[0].attachments.keys)
        assertTrue(r.lost.toString(), r.lost.isEmpty())
        // نفس الوضعية بعد الحفظ والفتح
        val a = Skeleton(d).apply { updateWorld() }; val b = Skeleton(back).apply { updateWorld() }
        for ((x, y) in a.bones.zip(b.bones)) { assertEquals(x.world.tx, y.world.tx, 0.01f); assertEquals(x.world.ty, y.world.ty, 0.01f) }
    }

    @Test fun twoBoneIkReachesGoalAndRespectsBend() {
        val (u, l) = Skeleton.twoBone(0f, 0f, 30f, -40f, 30f, 30f, 1)!!
        val kx = 30 * kotlin.math.cos(u * DEG); val ky = 30 * kotlin.math.sin(u * DEG)
        val ex = kx + 30 * kotlin.math.cos(l * DEG); val ey = ky + 30 * kotlin.math.sin(l * DEG)
        assertEquals(30f, ex, 0.05f); assertEquals(-40f, ey, 0.05f)
        // على الهيكل: رفع هدف القدم يثني الركبة والقدم تصل للهدف
        val sk = Skeleton(CharacterBuilder.build(Cast.BUNDUQ, View.SIDE))
        sk.bone("footTargetL").y += 15f
        sk.updateWorld()
        val foot = sk.bone("footL"); val tgt = sk.bone("footTargetL")
        assertTrue(hypot(foot.world.tx - tgt.world.tx, foot.world.ty - tgt.world.ty) < 1f)
    }

    @Test fun jointLimitsClamp() {
        val sk = Skeleton(CharacterBuilder.build(Cast.BUNDUQ))
        sk.bone("head").rotation = 170f
        sk.updateWorld()
        assertEquals(40f, sk.bone("head").rotation, 0.01f)
    }

    @Test fun modelSheetPreview() {
        for (d in Cast.ALL) {
            val w = 1700; val h = 520
            val inks = ArrayList<com.mersam.art.Ink>(); val labels = ArrayList<Label>()
            View.entries.forEachIndexed { i, v ->
                val sk = Skeleton(CharacterBuilder.build(d, v)); sk.updateWorld()
                val cam = Camera(w, h, originX = 120f + i * 240f, originY = 440f, zoom = 1.25f)
                inks += RigRender.items(sk, cam).filterIsInstance<DrawItem.Vec>().map { it.ink }
                labels += Label(v.ar, 120f + i * 240f, 500f, 22f, 0xFF333333.toInt())
            }
            AwtInk.save(Picture(w, h, 0xFFF4EFE6.toInt(), inks, labels), "rig_sheet_${d.id}")
        }
    }
}
