package com.mersam

import com.mersam.art.Label
import com.mersam.art.Picture
import com.shakhbat.rig.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MascotTest {
    @Test fun allMascotsAreValidRigs() {
        assertEquals(20, Mascots.ALL.size)
        assertEquals(Mascots.ALL.size, Mascots.ALL.map { it.id }.toSet().size)
        for (m in Mascots.ALL) {
            val d = MascotBuilder.build(m)
            assertTrue("${m.id}: ${d.validate()}", d.validate().isEmpty())
            for (b in listOf("head", "face", "jaw", "eyeL", "browL", "mouth", "body", "upperArmL", "foreArmL", "handL", "thighL", "shinL", "footL", "hair"))
                assertTrue("${m.id}: missing bone $b", b in d.boneIndex)
            val sk = Skeleton(d); sk.updateWorld()
            assertTrue(m.id, RigRender.items(sk, Camera(800, 600)).size >= 10)
            // كل الأيدي فيها وضعيات مفتوحة وقبضة وإشارة
            val hands = d.skins[0].attachments.getValue("handL").keys
            assertTrue(m.id, hands.containsAll(listOf("open", "fist", "point")))
            // الحفظ والفتح بدون فقدان
            val r = ImportReport(); val back = RigJson.read(RigJson.write(d), r)
            assertTrue(r.lost.toString(), r.lost.isEmpty()); assertEquals(d.bones, back.bones)
        }
    }

    @Test fun motionLibraryWorksOnMascots() {
        for (m in Mascots.ALL) {
            val d = MascotBuilder.build(m)
            for (c in listOf(Motion.wave("R"), Motion.walk(0f, 200f), Motion.jump(), Motion.expression("happy"), Motion.blink())) {
                val sk = Skeleton(d); val a = c.toAnimation("t")
                a.apply(sk, a.duration * 0.4f, loop = false); sk.updateWorld()
                for (b in sk.bones) assertTrue("${m.id}/${b.data.name}", b.world.tx.isFinite() && b.world.ty.isFinite())
            }
        }
    }

    @Test fun mascotSheetPreview() {
        val perRow = 5; val cw = 300; val ch = 330
        val rows = (Mascots.ALL.size + perRow - 1) / perRow
        val w = perRow * cw; val h = rows * ch
        val inks = ArrayList<com.mersam.art.Ink>(); val labels = ArrayList<Label>()
        Mascots.ALL.forEachIndexed { i, m ->
            val cx = (i % perRow) * cw + cw / 2f; val by = (i / perRow) * ch + ch - 60f
            val sk = Skeleton(MascotBuilder.build(m))
            // وضعية لطيفة: تلويح باليمين ونص ابتسامة
            val wave = Motion.wave("R").toAnimation("w"); wave.apply(sk, 0.35f, loop = false)
            sk.updateWorld()
            inks += RigRender.items(sk, Camera(w, h, originX = cx, originY = by, zoom = 1.25f)).filterIsInstance<DrawItem.Vec>().map { it.ink }
            labels += Label(m.nameAr, cx, by + 40f, 26f, 0xFF333333.toInt())
        }
        AwtInk.save(Picture(w, h, 0xFFF4EFE6.toInt(), inks, labels), "mascots_sheet")
        // لقطة قريبة للأيدي
        val hw = 900; val hh = 300
        val hinks = ArrayList<com.mersam.art.Ink>()
        listOf("open", "fist", "point").forEachIndexed { i, pose ->
            val ox = 150f + i * 300f - 60f; val oy = 150f
            fun P(x: Float, y: Float) = com.mersam.art.P(ox + x * 2.6f, oy - y * 2.6f)
            val cmds = MascotBuilder.hand(30f, pose, true).map { c -> when (c) {
                is PathCmd.M -> com.mersam.art.Cmd.Move(P(c.x, c.y)); is PathCmd.L -> com.mersam.art.Cmd.Line(P(c.x, c.y))
                is PathCmd.C -> com.mersam.art.Cmd.Cubic(P(c.x1, c.y1), P(c.x2, c.y2), P(c.x, c.y)); PathCmd.Z -> com.mersam.art.Cmd.Close } }
            hinks += com.mersam.art.Ink(cmds, 0xFFFFFFFF.toInt(), 0xFF1B1B1F.toInt(), 6f, "hand")
        }
        AwtInk.save(Picture(hw, hh, 0xFFF4EFE6.toInt(), hinks, emptyList()), "mascot_hands")
    }

    /** ثلاثة أرباع وهو يمشي: الذراع البعيدة ورا الجسم، والوجه والإيدين ويا الاتجاه (يمين وقلب لليسار). */
    @Test fun threeQuarterWalkPreview() {
        val ids = listOf("barq", "waheed", "shabhoon", "laymoon", "qunfud", "ziryab").mapNotNull { Mascots.byId(it) }.ifEmpty { Mascots.ALL.take(6) }
        val cw = 260; val ch = 300; val w = cw * ids.size; val h = ch * 2
        val inks = ArrayList<com.mersam.art.Ink>()
        ids.forEachIndexed { i, m ->
            for (row in 0..1) {
                val d = MascotBuilder.build(m, 1f)
                assertTrue(d.validate().toString(), d.validate().isEmpty())
                val sk = Skeleton(d)
                val walk = Motion.walk(0f, 200f).toAnimation("w"); walk.apply(sk, walk.duration * 0.3f, loop = true)
                sk.bone("root").scaleX = if (row == 0) 1f else -1f
                sk.updateWorld()
                inks += RigRender.items(sk, Camera(w, h, originX = i * cw + cw / 2f, originY = row * ch + ch - 50f, zoom = 1.15f)).filterIsInstance<DrawItem.Vec>().map { it.ink }
            }
        }
        AwtInk.save(Picture(w, h, 0xFFF4EFE6.toInt(), inks, emptyList()), "mascots_threeq_walk")
    }
}
