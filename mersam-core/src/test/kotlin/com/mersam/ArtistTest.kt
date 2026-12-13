package com.mersam

import com.mersam.art.*
import com.shakhbat.artist.*
import com.shakhbat.dcp.*
import com.shakhbat.knowledge.ArtKnowledge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** حوار شخبط: فهم الطلب، الاتفاق قبل الرسم، ملف الهوية، التصحيح الموضعي، التحكم، والمعرفة بالاستشهاد. */
class ArtistTest {
    private var n = 0
    private val id = { "t${++n}" }
    private fun save(p: Picture, name: String) {
        val dir = System.getProperty("mersam.previews") ?: return; File(dir).mkdirs()
        val img = AwtInk.render(p); val out = BufferedImage(img.width, img.height, BufferedImage.TYPE_INT_ARGB)
        val g = out.createGraphics(); g.color = Color.WHITE; g.fillRect(0, 0, img.width, img.height); g.drawImage(img, 0, 0, null); g.dispose()
        ImageIO.write(out, "png", File(dir, "$name.png"))
    }

    @Test fun dog_means_dog_only() {
        val a = Artist()
        val r = a.respond("ارسم كلب", emptyList(), false, id)
        val d = r.action as? Action.Draw ?: fail("لازم يرسم مباشرة: ${r.text}") as Nothing
        assertEquals(Subject.Creature(Creatures.Id.DOG), d.spec.subject)
        assertEquals(Style.SHADED, d.spec.style)
        val doc = Painter.doc(d.spec, 960, 720, "t", "p")
        assertEquals(emptyList<Problem>(), Validator.check(doc))
        assertTrue("بلا خلفية", doc.groups.none { it.region == "background" })
        assertTrue(r.text.contains("بدون خلفية"))
    }

    @Test fun styles_stay_separate() {
        val a = Artist()
        fun styleOf(s: String) = ((a.respond(s, emptyList(), false, id).action as Action.Draw).spec.style)
        assertEquals(Style.SKETCH, styleOf("ارسم سكتش قطة"))
        assertEquals(Style.LINE_ART, styleOf("ارسم ارنب لاين ارت"))
        assertEquals(Style.FLAT, styleOf("ارسم سمكة تلوين مسطح"))
        val sk = Painter.doc((a.respond("ارسم سكتش قطة", emptyList(), false, id).action as Action.Draw).spec, 800, 800, "t", "p")
        assertEquals("السكتش بلا تلوين", 0, sk.fills)
        val bg = a.respond("ارسم خلفية بحر", emptyList(), false, id).action as Action.Draw
        assertEquals(Subject.Place("beach"), bg.spec.subject)
    }

    @Test fun propose_then_start_with_colour_pose_and_mood() {
        val a = Artist()
        val r1 = a.respond("كلب اسود قاعد حزين", emptyList(), false, id)
        assertTrue("يقترح وينتظر: ${r1.text}", r1.action is Action.Propose)
        val r2 = a.respond("ابدأ الرسم", emptyList(), false, id)
        val s = (r2.action as Action.Draw).spec
        assertEquals(Creatures.Pose.SIT, (s.subject as Subject.Creature).pose)
        assertEquals(Expr.SAD, s.expr)
        assertEquals(0xFF222222.toInt(), s.colors["fur"])
        save(Painter.pictures(s, 640, 640).first, "artist_black_dog_sit_sad")
    }

    @Test fun character_bible_flow() {
        val a = Artist()
        val q = a.respond("رسم شخصية", emptyList(), false, id)
        assertTrue("سؤال واحد بس", q.action is Action.None && q.text.count { it == '؟' } == 1)
        val r = a.respond("ولد اسمه سامي شعره مجعد اسود وقميص احمر وبنطلون ازرق ونظارة", emptyList(), false, id)
        val b = (r.action as? Action.NewCharacter)?.bible ?: fail("ملف هوية: ${r.text}") as Nothing
        assertEquals("سامي", b.name); assertTrue(!b.approved)
        assertEquals(HairStyle.CURLY_SCRIBBLE, b.spec.hair)
        assertEquals("نظارة بس، بلا إضافات", setOf(Accessory.ROUND_GLASSES), b.spec.accessories)
        assertEquals(0xFFD9473F.toInt(), b.spec.palette["shirt"]); assertEquals(0xFF3F6FD1.toInt(), b.spec.palette["pants"])
        // تعديل قبل الاعتماد = إصدار جديد
        val r2 = a.respond("خلي القميص اخضر", emptyList(), false, id)
        val b2 = (r2.action as Action.NewCharacter).bible
        assertEquals(2, b2.version); assertEquals(0xFF3E9B5B.toInt(), b2.spec.palette["shirt"])
        val ok = a.respond("اعتمد", emptyList(), false, id).action as Action.Approve
        assertTrue(ok.bible.approved); assertNull(ok.drawNow)
        // حفظ واسترجاع ببصمة
        val back = Bible.parse(ok.bible.toJson())
        assertEquals(ok.bible.spec.fingerprint(), back.spec.fingerprint()); assertTrue(back.approved)
        try { Bible.parse(ok.bible.toJson().replace("\"#FF3E9B5B\"", "\"#FF000000\"")); fail("لازم يرفض الملف المعدل") } catch (e: IllegalStateException) {}
        // يرسمه بالاسم، بنفس الهوية
        val d = a.respond("ارسم سامي حزين", listOf(back), false, id).action as Action.Draw
        val p = d.spec.subject as Subject.Person
        assertEquals(back.spec.fingerprint(), p.spec.fingerprint()); assertEquals(Expr.SAD, d.spec.expr)
        save(Painter.pictures(d.spec, 640, 800).first, "artist_sami_sad")
        save(Sheets.turnaround(back.spec), "artist_sami_turnaround")
        // ثبات بين الزوايا والتعابير
        val rep = Consistency.evaluate(back.spec)
        assertTrue(rep.ar(), rep.score >= 80)
        val mk = Consistency.evaluate(Cast.MAKARI); assertTrue(mk.ar(), mk.score >= 80)
    }

    @Test fun unapproved_character_is_not_drawn() {
        val a = Artist()
        val b = BibleBuilder.fromText("بنت اسمها ليلى شعرها ذيل حصان", "c1")
        val r = a.respond("ارسم ليلى", listOf(b), false, id)
        assertTrue(r.text, r.action is Action.Propose)
    }

    @Test fun local_correction_and_controls() {
        val a = Artist()
        a.respond("ارسم كلب", emptyList(), false, id)
        val c = a.respond("صلح العين", emptyList(), true, id).action as Action.Correct
        assertEquals(setOf("eyes"), c.regions); assertNull(c.recolor)
        val c2 = a.respond("خلي الذيل اسود", emptyList(), true, id).action as Action.Correct
        assertEquals(setOf("tail"), c2.regions); assertEquals("fur" to 0xFF222222.toInt(), c2.recolor)
        assertEquals(Control.PAUSE, (a.respond("وقف", emptyList(), true, id).action as Action.Ctl).control)
        assertEquals(Control.RESUME, (a.respond("كمل", emptyList(), true, id).action as Action.Ctl).control)
        assertEquals(Control.UNDO, (a.respond("تراجع", emptyList(), true, id).action as Action.Ctl).control)
        assertEquals(Control.CANCEL, (a.respond("الغي", emptyList(), true, id).action as Action.Ctl).control)
    }

    @Test fun unknown_subject_is_honest_and_draws_nothing() {
        val r = Artist().respond("ارسم ديناصور", emptyList(), false, id)
        assertTrue(r.action is Action.None); assertTrue(r.text.contains("ما راح أرسم شي ثاني"))
        val v = Artist().respond("اريد فيديو عن ولد يروح للمدرسة", emptyList(), false, id)
        assertTrue(v.action is Action.Produce)
    }

    @Test fun knowledge_cites_pages() {
        assertTrue(ArtKnowledge.entries.size >= 60)
        val hands = ArtKnowledge.search("شلون ارسم يد واصابع")
        assertEquals("ad-hands", hands.first().id)
        assertTrue(hands.first().cite().contains("ص9"))
        val face = ArtKnowledge.search("خطوط الوجه وخط العين على الراس")
        assertTrue(face.any { it.source == "loomis" && 18 in it.pages })
        assertNotNull(ArtKnowledge.answer("شنو دورة المشي"))
        assertTrue(ArtKnowledge.answer("شنو الكتب الي قريتها")!!.contains("Loomis"))
        assertTrue(ArtKnowledge.forTask("SHEET", "سامي").any { it.id == "ad-turnaround" })
        assertTrue(ArtKnowledge.lessons.size >= 10)
        // ما أكو نص منسوخ من لوميس (فحص جمل إنجليزية طويلة)
        assertTrue(ArtKnowledge.entries.none { Regex("[A-Za-z]{4,}( [A-Za-z]{3,}){5,}").containsMatchIn(it.principle) })
    }
}
