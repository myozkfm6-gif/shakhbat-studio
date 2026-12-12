package com.mersam

import com.mersam.art.*
import com.mersam.makari.*
import org.junit.Assert.*
import org.junit.Test

class MakariTest {
    private fun mode(s: String, proj: Boolean = false) = Understand.parse(s, hasProject = proj).mode

    @Test fun ten_commands_are_distinguished() {
        assertEquals(Mode.SKETCH, mode("ارسم سكتش فقط لأدومي"))
        assertEquals(Mode.IMAGE, mode("أنشئ صورة كاملة ملونة لمكاري"))
        assertEquals(Mode.CHARACTER, mode("جهز شخصية للتحريك"))
        assertEquals(Mode.VIDEO, mode("أنشئ فيديو كرتوني عن أدومي"))
        val rc = Understand.parse("غير لون ملابس الشخصية في جميع المشاهد إلى الأزرق", hasProject = true)
        assertEquals(Mode.EDIT, rc.mode); assertTrue(rc.edit is Edit.Recolor)
        assertEquals(Mode.ANIMATE, mode("حرك الشخصية وهي تمشي"))
        val rf = Understand.parse("أعد رسم الإطار الخامس فقط", hasProject = true)
        assertEquals(Edit.RedrawFrame(5), rf.edit)
        assertEquals(Mode.STOP, mode("أوقف الإنتاج واحفظ المشروع"))
        assertEquals(Mode.RESUME, mode("تابع من آخر مرحلة"))
        assertEquals(Mode.EXPLAIN, mode("اشرح لي سبب الخطأ وأصلحه"))
        assertEquals(Mode.SKETCH, mode("مكاري ارسم لي سكتش لشخصية طفل يركض"))
        assertEquals(Mode.IMAGE, mode("ارسم لي شخصية كرتونية واقفة أمام منزل"))
        assertEquals(Mode.SCENE, mode("ارسم أدومي وهو يتحدث مع مكاري"))
        assertEquals(Mode.EDIT, mode("غير لون قميص أدومي إلى الأزرق في كل المشاهد"))
        assertEquals(Level.LINE_ART, Understand.parse("مكاري، لا تلون، ارسم أدومي").level)
        assertEquals(Level.ROUGH, Understand.parse("مكاري، أريد السكتش فقط").level)
        assertEquals(60f, Understand.parse("فيديو مدته دقيقة").seconds)
    }

    @Test fun school_video_end_to_end_with_edit_and_resume() {
        val idea = "أريد فيديو كرتوني عن أدومي ومكاري، يذهبون إلى المدرسة، ويتأخر أدومي، ثم تحدث مواقف كوميدية، مدة الفيديو دقيقة، باللهجة العراقية"
        val out = Output(640, 360, 6)
        var id = 0
        val (r1, pend) = Makari.respond(idea, { "p${id++}" }, out, null, null)
        assertNull(r1.production); assertNotNull(pend)
        val (r2, _) = Makari.respond("مكاري، ابدأ الإنتاج", { "p${id++}" }, out, pend, null)
        val p = r2.production!!
        assertEquals(Mode.VIDEO, p.intent.mode)
        assertTrue(p.story.seconds in 50f..70f)
        assertTrue(p.story.characters.containsAll(listOf("adomi", "makari")))
        val studio = TestStudio()
        var stopAt = 30
        assertEquals(Director.Result.STOPPED, Director(studio).run(p) { studio.frames >= stopAt })
        val saved = Production.fromJson(p.toJson())
        assertEquals(p.doneFrames, saved.doneFrames)
        stopAt = Int.MAX_VALUE
        assertEquals(Director.Result.DONE, Director(studio).run(saved) { false })
        assertEquals(saved.frames.size, saved.doneFrames.size)
        assertTrue(saved.log.joinToString("\n"), saved.log.any { it.contains("بلا أي مشكلة") })
        println(saved.story.scriptAr()); println(saved.log.joinToString("\n"))
        // تعديل اللون: يعاد رسم إطارات أدومي فقط
        val msg = saved.apply(Understand.parse("غير لون قميص أدومي إلى الأزرق في كل المشاهد", true).edit!!)
        println(msg)
        val before = studio.frames
        assertEquals(Director.Result.DONE, Director(studio).run(saved) { false })
        val redrawn = studio.frames - before
        assertEquals(saved.frames.count { f -> saved.story.shots[f.shot].roles.any { it.character == "adomi" } }, redrawn)
        assertEquals(0xFF3F6FD1.toInt(), saved.spec("adomi").color("shirt"))
        assertEquals(Cast.MAKARI.fingerprint(), saved.spec("makari").fingerprint())
        val rf = saved.apply(Edit.RedrawFrame(5)); println(rf)
        val b2 = studio.frames; Director(studio).run(saved) { false }; assertEquals(1, studio.frames - b2)
    }

    @Test fun hundred_frames_color_lock() {
        val shot = Shot("1", "مشي", "street", roles = listOf(Role("adomi", 0.1f, 0.9f, -72f, motion = "walk"), Role("makari", 0.6f, yaw = 30f, motion = "dance")), seconds = 100 / 12f)
        val p = Production.create("c", "", Understand.parse("حرك ادومي يمشي"), Story("t", "", listOf(SceneSpec("1", "", listOf(shot))), "test"), Output(320, 180, 12))
        val c = Continuity(p.locked); val r = p.renderer()
        for (f in p.frames) c.check(f.index, p.renderFrame(r, f), Level.FINAL, f.cut)
        println(c.reportAr())
        assertEquals(100, c.checkedFrames)
        assertTrue(c.reportAr(), c.issues.isEmpty())
    }

    @Test fun modes_single_shots_render() {
        val reqs = listOf("ارسم سكتش لأدومي يركض", "ارسم مكاري بالحديقة", "ارسم أدومي يتكلم ويا مكاري بالصف", "ارسم ادومي نايم بغرفته بالليل", "ارسم مكاري ياكل بالمطبخ", "ارسم أدومي يقفز بالشارع لا تلون")
        reqs.forEachIndexed { k, q ->
            val (rep, _) = Makari.respond(q, { "s$k" }, Output(960, 540, 12), null, null)
            val p = rep.production ?: error("لا إنتاج: $q → ${rep.text}")
            val f = p.renderFrame(p.renderer(), p.frames[0])
            AwtInk.save(f.picture, "mode_$k")
            println("$q → ${p.intent.summaryAr()} / frames=${p.frames.size}")
        }
        val (ch, _) = Makari.respond("جهز شخصية مكاري للتحريك", { "c" }, Output(), null, null)
        assertTrue(ch.production!!.isCharacterPack && ch.production!!.frames.size > 50)
        val rig = Rigging.build(Cast.MAKARI, 1280, 720); assertEquals(6, rig.layers.size); assertEquals(6, rig.bones.size)
        AwtInk.save(Picture(1280, 720, 0xFFFFFFFF.toInt(), rig.layers.filter { it.id != "armR" }.flatMap { it.inks }), "rig_without_armR")
    }
}

class TestStudio : Studio {
    var frames = 0
    override fun storyboard(p: Production, boards: List<Pair<String, Picture>>) { boards.take(12).forEachIndexed { i, b -> AwtInk.save(b.second, "board_$i") } }
    override fun references(p: Production, refs: List<Pair<String, Picture>>) {}
    override fun speech(p: Production, shot: Int, step: Float): FloatArray? = null
    override fun frame(p: Production, f: FrameRef, frame: FrameRenderer.Frame) { if (f.cut) AwtInk.save(frame.picture, "vid_${f.shot}"); frames++ }
    override fun assemble(p: Production) {}
    override fun export(p: Production) = "test.mp4"
    override fun save(p: Production) { Production.fromJson(p.toJson()) }
}
