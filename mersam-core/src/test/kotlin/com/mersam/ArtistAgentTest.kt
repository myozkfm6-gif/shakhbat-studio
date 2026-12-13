package com.mersam

import com.shakhbat.agent.AgentProtocol
import com.shakhbat.agent.ArtistAgent
import com.shakhbat.agent.Brain
import com.shakhbat.agent.Sketchbook
import com.shakhbat.dcp.Op
import com.shakhbat.dcp.Validator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistAgentTest {
    /** نموذج وهمي يرجع ردود محددة بالترتيب، ويسجل الي وصله. */
    private class Fake(vararg val replies: String) : Brain {
        val seen = ArrayList<List<Pair<String, String>>>(); var i = 0
        override fun complete(system: String, msgs: List<Pair<String, String>>, imagePng: ByteArray?): String { seen += msgs; return replies[minOf(i++, replies.size - 1)] }
    }

    private val penguin = """```json
{"say":"هسه أرسم البطريق","actions":[
 {"t":"part","name":"body","label":"الجسم"},
 {"t":"fill_ellipse","cx":500,"cy":560,"rx":170,"ry":230,"color":"#222831"},
 {"t":"brush","tool":"pen","color":"#111111","size":8},
 {"t":"ellipse","cx":500,"cy":560,"rx":170,"ry":230},
 {"t":"part","name":"eyes","label":"العيون"},
 {"t":"fill_ellipse","cx":450,"cy":420,"rx":25,"ry":30,"color":"#FFFFFF"},
 {"t":"line","pts":[[430,400],[450,390],[470,400]]}
],"next":"wait"}
```"""

    @Test fun drawing_turn_becomes_valid_dcp_with_layer_per_part() {
        val book = Sketchbook()
        val r = ArtistAgent(Fake(penguin)).respond(book, emptyList(), "ارسم بطريق")
        assertEquals("هسه أرسم البطريق", r.turn.say)
        val doc = assertNotNull(r.doc).let { r.doc!! }
        assertTrue(r.problems.isEmpty())
        assertEquals(2, doc.ops.count { it is Op.NewLayer })
        assertTrue(Validator.check(doc).isEmpty())
        assertTrue(doc.ops.filterIsInstance<Op.Stroke>().all { s -> s.pts.size >= 2 && s.pts.any { it.p < 0.6f } })
        assertTrue(book.describe().contains("eyes"))
    }

    @Test fun edit_redraws_only_named_part_and_revert_restores_it() {
        val book = Sketchbook()
        ArtistAgent(Fake(penguin)).respond(book, emptyList(), "ارسم بطريق")
        val bigger = """{"say":"كبرت العيون","actions":[{"t":"part","name":"eyes","label":"العيون"},{"t":"fill_ellipse","cx":450,"cy":420,"rx":45,"ry":50,"color":"#FFFFFF"}],"next":"wait"}"""
        val r2 = ArtistAgent(Fake(bigger)).respond(book, emptyList(), "كبّر عيونه")
        val ops = r2.doc!!.ops
        // العيون بس: طبقتها تنمسح وترتسم، والجسم ما ينلمس
        assertEquals(setOf("p2"), ops.map { it.group }.toSet())
        assertTrue(ops.any { it is Op.ClearLayer && it.key == "p2" })
        assertTrue(ops.none { it is Op.NewLayer })
        assertTrue(Validator.check(r2.doc!!, setOf("p1", "p2")).isEmpty())
        assertEquals(2, book.parts["eyes"]!!.versions.size)
        val back = ArtistAgent(Fake("""{"say":"رجعتها","actions":[{"t":"revert","name":"eyes"}],"next":"wait"}""")).respond(book, emptyList(), "رجّع العيون مثل قبل")
        assertEquals(1, book.parts["eyes"]!!.versions.size)
        val lasso = back.doc!!.ops.filterIsInstance<Op.Lasso>().single()
        // رجع للبيضوي الصغير (نصف قطر 25 من 1000 = ~27 بكسل)
        val w = lasso.poly.filterIndexed { i, _ -> i % 2 == 0 }.let { it.max() - it.min() }
        assertTrue("عرض $w", w in 45f..60f)
    }

    @Test fun chat_only_reply_draws_nothing() {
        val r = ArtistAgent(Fake("""{"say":"شنو لون الشعر تريده؟","actions":[],"next":"wait"}""")).respond(Sketchbook(), emptyList(), "ارسم بنت")
        assertNull(r.doc)
        assertEquals("شنو لون الشعر تريده؟", r.turn.say)
    }

    @Test fun promise_without_actions_is_sent_back_to_draw() {
        val fake = Fake("""{"say":"تمام، راح أرسم هسه","actions":[],"next":"wait"}""",
            """{"say":"رسمتها","actions":[{"t":"part","name":"ball","label":"كرة"},{"t":"fill_ellipse","cx":500,"cy":500,"rx":100,"ry":100,"color":"#E33"}],"next":"wait"}""")
        val r = ArtistAgent(fake).respond(Sketchbook(), emptyList(), "ارسم كرة")
        assertNotNull("رسم بعد التذكير", r.doc)
        assertEquals(2, fake.i)
        // سالفة عادية ما ترجع
        val chat = Fake("""{"say":"هلا بيك، راح أكون وياك","actions":[],"next":"wait"}""")
        assertNull(ArtistAgent(chat).respond(Sketchbook(), emptyList(), "شلونك؟").doc); assertEquals(1, chat.i)
    }

    @Test fun declared_new_idea_starts_a_new_canvas_even_if_model_forgets() {
        val book = Sketchbook()
        ArtistAgent(Fake("""{"say":"بطريق","actions":[{"t":"part","name":"body","label":"الجسم"},{"t":"fill_ellipse","cx":500,"cy":500,"rx":100,"ry":100,"color":"#222"}],"next":"wait"}"""))
            .respond(book, emptyList(), "ارسم بطريق")
        val r = ArtistAgent(Fake("""{"say":"صاروخ","actions":[{"t":"part","name":"rocket","label":"صاروخ"},{"t":"fill_ellipse","cx":500,"cy":500,"rx":60,"ry":200,"color":"#DDD"}],"next":"wait"}"""))
            .respond(book, emptyList(), "هسه فكرة ثانية تماماً: ارسم صاروخ")
        assertTrue(r.turn.newCanvas)
        assertEquals(setOf("rocket"), book.parts.keys)
        // إضافة على نفس الرسمة تبقى بنفس اللوحة
        val add = ArtistAgent(Fake("""{"say":"نجوم","actions":[{"t":"part","name":"stars","label":"نجوم"},{"t":"fill_ellipse","cx":100,"cy":100,"rx":10,"ry":10,"color":"#FC0"}],"next":"wait"}"""))
            .respond(book, emptyList(), "زيد نجوم")
        assertTrue(!add.turn.newCanvas); assertEquals(setOf("rocket", "stars"), book.parts.keys)
    }

    @Test fun persona_has_no_human_years_of_experience() {
        val p = ArtistAgent.systemPrompt(ArtistAgent.Mode.STUDIO)
        assertTrue(!p.contains("عمرك الفني") && p.contains("ذكاء اصطناعي") && p.contains("ما تذكر أي رقم سنين"))
    }

    @Test fun truncated_reply_keeps_complete_actions_and_continues() {
        val cut = """{"say":"هلا! أرسم \"بطريق\" هسه","plan":"x","actions":[{"t":"part","name":"body","label":"الجسم"},{"t":"fill_ellipse","cx":500,"cy":535,"rx":205,"ry":280,"color":"#242A30"},{"t":"line","pts":[[300,400],[320,""" 
        val t = AgentProtocol.parse(cut)
        assertTrue(t.truncated); assertEquals("continue", t.next); assertEquals(2, t.acts.size)
        assertEquals("هلا! أرسم \"بطريق\" هسه", t.say)
        val r = ArtistAgent(Fake(cut)).respond(Sketchbook(), emptyList(), "ارسم بطريق")
        assertNotNull("الأفعال الكاملة تنرسم", r.doc)
    }

    @Test fun broken_reply_is_retried_once_with_reason() {
        val fake = Fake("ما أعرف", """{"say":"تمام","actions":[],"next":"wait"}""")
        val r = ArtistAgent(fake).respond(Sketchbook(), emptyList(), "هلو")
        assertEquals("تمام", r.turn.say)
        assertEquals(2, fake.seen.size)
        assertTrue(fake.seen[1].last().second.contains("ما انقرى"))
    }

    @Test fun bad_actions_are_rejected_not_executed() {
        val t = AgentProtocol.parse("""{"say":"x","actions":[{"t":"exec","code":"rm -rf"},{"t":"brush","tool":"laser"},{"t":"line","pts":[[1,1],[5000,2]]},{"t":"line","pts":[[10,10],[20,20]]}]}""")
        assertEquals(1, t.acts.size)
        assertEquals(3, t.rejected.size)
    }

    @Test fun state_survives_save_and_new_idea_uses_new_parts() {
        val book = Sketchbook()
        ArtistAgent(Fake(penguin)).respond(book, emptyList(), "ارسم بطريق")
        val back = Sketchbook.parse(book.toJson())
        assertEquals(book.describe(), back.describe())
        val car = """{"say":"سيارة","actions":[{"t":"remove","name":"body"},{"t":"remove","name":"eyes"},{"t":"part","name":"car","label":"السيارة"},{"t":"line","pts":[[200,600],[800,600],[800,500],[200,500]],"closed":true}],"next":"wait"}"""
        val r = ArtistAgent(Fake(car)).respond(back, emptyList(), "هسه ارسم سيارة بدالها")
        assertTrue(Validator.check(r.doc!!, setOf("p1", "p2")).isEmpty())
        assertEquals(1, r.doc!!.ops.count { it is Op.NewLayer })
        assertTrue(back.describe().contains("body «الجسم»: ممسوح"))
    }

    @Test fun animation_frames_and_use_continue_on_same_part() {
        val book = Sketchbook()
        val a = ArtistAgent(Fake("""{"say":"إطارين","actions":[{"t":"part","name":"ball","label":"الكرة"},{"t":"ellipse","cx":300,"cy":300,"rx":50,"ry":50},{"t":"frame_new"},{"t":"ellipse","cx":400,"cy":350,"rx":55,"ry":45}],"next":"continue"}"""), ArtistAgent.Mode.ANIMATE)
        val r = a.respond(book, emptyList(), "حرك كرة تنط")
        assertEquals("continue", r.turn.next)
        assertEquals(1, r.doc!!.ops.count { it is Op.Frame })
        val r2 = ArtistAgent(Fake("""{"say":"كملت","actions":[{"t":"use","name":"ball"},{"t":"frame_new"},{"t":"ellipse","cx":500,"cy":420,"rx":60,"ry":40}],"next":"wait"}""")).respond(book, emptyList(), "كمل")
        assertTrue(r2.doc!!.ops.none { it is Op.ClearLayer })
        assertEquals(3, book.frames)
        assertTrue(Validator.check(r2.doc!!, book.layerKeys()).isEmpty())
    }

    @Test fun engine_rejection_goes_back_to_model() {
        // تعبئة منهارة (كل النقاط على خط) يرفضها المتحقق، فيرجع للنموذج ويا السبب
        val bad = """{"say":"x","actions":[{"t":"part","name":"a","label":"أ"},{"t":"fill","pts":[[10,10],[20,20],[30,30]],"color":"#FF0000"}],"next":"wait"}"""
        val good = """{"say":"صلحتها","actions":[{"t":"part","name":"a","label":"أ"},{"t":"fill","pts":[[10,10],[200,20],[30,300]],"color":"#FF0000"}],"next":"wait"}"""
        val fake = Fake(bad, good)
        val book = Sketchbook()
        val r = ArtistAgent(fake).respond(book, emptyList(), "ارسم")
        assertEquals("صلحتها", r.turn.say)
        assertTrue(r.problems.isEmpty())
        assertTrue(fake.seen[1].last().second.contains("المحرك رفض"))
        assertEquals(1, book.parts["a"]!!.versions.size)
    }
}
