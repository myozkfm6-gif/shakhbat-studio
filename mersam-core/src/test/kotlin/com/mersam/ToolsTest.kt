package com.mersam

import com.mersam.art.Ik
import com.mersam.art.P
import com.mersam.art.Picture
import com.mersam.makari.Knowledge
import com.mersam.makari.Output
import com.mersam.makari.ToolCtx
import com.mersam.makari.Tools
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Test

private fun assertTrue(c: Boolean, m: String = "") = org.junit.Assert.assertTrue(m, c)
private fun assertFalse(c: Boolean, m: String = "") = org.junit.Assert.assertFalse(m, c)
private fun assertEquals(e: Any?, a: Any?) = org.junit.Assert.assertEquals(e, a)

class ToolsTest {
    private val SECTIONS = listOf("الشرح الفني", "الشرح الهندسي", "متى تستخدم", "الأدوات", "الخطوات", "مثال صحيح", "مثال خاطئ", "سبب الخطأ", "الإصلاح", "اختبار الإتقان")
    private val FOLDERS = listOf("personality", "art_fundamentals", "geometric_shapes", "cartoon_drawing", "sketching", "line_art", "coloring", "shading", "character_design",
        "character_consistency", "expressions", "poses", "anatomy", "perspective", "backgrounds", "storyboard", "cinematography", "animation", "frame_by_frame", "rigging", "bones",
        "inverse_kinematics", "mesh_deformation", "lip_sync", "sound", "editing", "exporting", "mersam_tools", "vibetoon_tools_reference", "troubleshooting", "examples", "quality_control")

    @Test fun knowledge_covers_every_folder_with_full_lessons() {
        val docs = Knowledge.all()
        for (f in FOLDERS) assertTrue(docs.any { it.folder == f }, "لا يوجد درس في $f")
        for (d in docs.filter { !it.path.startsWith("mersam_tools/") || it.path.endsWith(".md") }) {
            val missing = SECTIONS.filter { it !in d.sections.keys }
            assertTrue(missing.isEmpty(), "${d.path} ينقصه: $missing")
            assertTrue(d.keys.isNotEmpty(), "${d.path} بلا كلمات بحث")
        }
        // درس لكل أداة
        for (t in Tools.ALL) assertTrue(docs.any { it.path == "mersam_tools/${t.name}" })
        // البحث يجد الدرس الصحيح
        assertEquals("animation", Knowledge.search("شنو الضغط والمط")[0].first.folder)
        assertEquals("inverse_kinematics", Knowledge.search("شلون الحركة العكسية")[0].first.folder)
        assertEquals("lip_sync", Knowledge.search("مزامنة الفم مع الصوت")[0].first.folder)
        assertTrue(Knowledge.search("أداة draw_sketch").any { it.first.path == "mersam_tools/draw_sketch" })
    }

    @Test fun every_spec_tool_exists_and_is_documented() {
        val spec = listOf("analyze_idea", "create_project", "create_story", "create_scene", "create_shot", "create_storyboard", "create_character", "create_model_sheet",
            "create_background", "create_canvas", "create_layer", "draw_sketch", "draw_line_art", "apply_color", "lock_palette", "create_bone", "bind_bone", "create_rig",
            "create_pose", "create_keyframe", "generate_inbetween", "create_animation", "add_audio", "generate_lipsync", "control_camera", "render_frame", "validate_frame",
            "render_video", "export_video")
        for (n in spec) assertTrue(Tools.get(n) != null, "الأداة $n مفقودة")
        assertEquals(spec.size, Tools.schema().size)
    }

    @Test fun tools_really_run_and_validate_inputs() {
        val ctx = ToolCtx(output = Output(640, 360, 6))
        fun ok(n: String, vararg a: Pair<String, Any?>) = Tools.run(n, mapOf(*a), ctx).also { assertTrue(it.ok, "$n فشل: ${it.ar}") }
        fun bad(n: String, vararg a: Pair<String, Any?>) = Tools.run(n, mapOf(*a), ctx).also { assertFalse(it.ok, "$n كان لازم يفشل"); assertTrue(it.ar.isNotBlank()) }

        assertEquals("A", ok("analyze_idea", "text" to "ارسم سكتش لأدومي يركض").data["mode"])
        bad("analyze_idea")
        bad("no_such_tool")

        // السكتش بلا أي تلوين، والخطوط بلا تلوين، والأداة ترفض حركة غير موجودة
        assertEquals(0, ok("draw_sketch", "character" to "adomi", "motion" to "run").data["fills"])
        assertEquals(0, ok("draw_line_art", "character" to "makari", "place" to "park").data["fills"])
        bad("draw_sketch", "motion" to "fly_to_moon")
        bad("draw_sketch", "character" to "nobody")

        // القصة والمشاهد واللقطات والكاميرا ولوحة القصة على مسودة
        bad("create_scene", "title" to "س", "place" to "park")          // قبل القصة
        val st = ok("create_story", "text" to "فيديو عن أدومي ومكاري يروحون للمدرسة ويتأخر أدومي", "seconds" to 20)
        val shots = st.data["shots"] as Int
        ok("create_scene", "title" to "بالسوق", "place" to "market")
        bad("create_scene", "title" to "بالقمر", "place" to "moon")
        ok("create_shot", "character" to "makari", "motion" to "laugh", "line" to "هههه شبيك")
        assertEquals(shots + 2, ctx.story!!.shots.size)
        ok("control_camera", "shot" to 1, "zoom0" to 1, "zoom1" to 1.4)
        bad("control_camera", "shot" to 999)
        assertEquals(ctx.story!!.shots.size, (ok("create_storyboard").data["boards"] as List<*>).size)
        assertTrue((ok("create_layer", "shot" to 1).data["layers"] as List<*>).contains("bg"))

        // شخصية جديدة مشتقة بألوان مقفلة، وأوراقها
        ok("create_character", "base" to "girl", "id" to "sara", "name" to "سارة", "colors" to mapOf("shirt" to "أخضر"))
        bad("create_character", "base" to "girl", "id" to "adomi")
        bad("create_character", "base" to "girl", "id" to "x2", "colors" to mapOf("wings" to "أحمر"))
        assertEquals(6, (ok("create_model_sheet", "character" to "sara").data["sheets"] as List<*>).size)
        bad("create_model_sheet", "character" to "sara", "sheet" to "nope")
        ok("create_background", "place" to "bedroom", "time" to "NIGHT")
        ok("create_canvas", "width" to 320, "height" to 320, "level" to "FLAT")
        bad("create_canvas", "width" to 10, "height" to 10)

        // العظام والوضعيات والحركة العكسية والمفاتيح والبينيات
        val rig = ok("create_rig", "character" to "makari")
        assertEquals(6, (rig.data["bones"] as List<*>).size)
        ok("create_bone", "id" to "tail", "hx" to 300, "hy" to 500, "tx" to 360, "ty" to 560, "parent" to "spine")
        bad("create_bone", "id" to "t2", "hx" to 1, "hy" to 1, "tx" to 1, "ty" to 1)
        bad("create_bone", "id" to "t3", "hx" to 1, "hy" to 1, "tx" to 50, "ty" to 1, "parent" to "ghost")
        ok("bind_bone", "layer" to "tail", "bone" to "tail")
        bad("bind_bone", "layer" to "x", "bone" to "ghost")
        ok("create_pose", "character" to "adomi", "pose" to "wave")
        ok("create_pose", "character" to "adomi", "ik_target_x" to 40, "ik_target_y" to -110)
        assertTrue((ok("create_keyframe", "motion" to "walk").data["keys"] as List<*>).size >= 2)
        assertEquals(12, (ok("generate_inbetween", "motion" to "walk", "count" to 12).data["frames"] as List<*>).size)
        bad("generate_inbetween", "motion" to "walk", "count" to 0)
        assertTrue((ok("generate_lipsync", "text" to "شلونك يا بابا", "start" to 0, "end" to 1.5).data["keys"] as List<*>).isNotEmpty())
        bad("generate_lipsync", "text" to "...", "start" to 1, "end" to 0.5)

        // مشروع حقيقي: إنشاء، قفل، رسم إطار، فحص، تغيير لون
        bad("render_frame", "index" to 1)                                  // بلا مشروع (المسودة لا تكفي)
        ctx.story = null
        ok("create_animation", "character" to "adomi", "motion" to "walk", "seconds" to 2)
        val p = ctx.production!!
        ok("lock_palette")
        ok("render_frame", "index" to 5)
        assertTrue(p.frames[4].index in p.doneFrames)
        bad("render_frame", "index" to 100000)
        assertTrue(ok("validate_frame", "from" to 1, "to" to 6).data["checked"] == 6)
        ok("apply_color", "character" to "adomi", "part" to "shirt", "color" to "أزرق")
        assertFalse(p.frames[4].index in p.doneFrames, "إطار أدومي لازم ينعاد بعد تغيير اللون")
        bad("apply_color", "character" to "adomi", "part" to "wings", "color" to "أزرق")
        bad("apply_color", "character" to "adomi", "part" to "shirt", "color" to "لون القمر")

        // أدوات الجهاز ترفض بوضوح بدون ستوديو، والتصدير يرفض قبل اكتمال الإطارات
        bad("add_audio"); bad("render_video"); bad("export_video")
        assertTrue(ctx.log.size > 40)
    }

    @Test fun chat_tool_commands_parse_and_run() {
        val (n, a) = Tools.parseCommand("أداة draw_sketch character=adomi motion=run")!!
        assertEquals("draw_sketch", n); assertEquals("adomi", a["character"])
        val (_, b) = Tools.parseCommand("أداة generate_lipsync text=«شلونك يا بابا» start=0 end=1.5")!!
        assertEquals("شلونك يا بابا", b["text"]); assertEquals(1.5, b["end"])
        assertEquals(null, Tools.parseCommand("ارسم أدومي"))
        assertTrue(Tools.run(n, a, ToolCtx(output = Output(320, 180, 6))).ok)
        assertTrue(Tools.listAr().contains("render_video"))
    }

    @Test fun storyboard_pictures_are_real() {
        val ctx = ToolCtx(output = Output(320, 180, 6))
        Tools.run("create_story", mapOf("text" to "فيديو عن يوم ممطر", "seconds" to 10), ctx)
        val boards = Tools.run("create_storyboard", emptyMap(), ctx).data["boards"] as List<Pair<String, Picture>>
        assertTrue(boards.all { it.second.inks.size > 20 })
    }

    @Test fun ik_two_bone_reaches_and_keeps_lengths() {
        val root = P(0f, 0f)
        for ((tx, ty) in listOf(80f to 30f, -40f to 90f, 10f to -120f, 60f to 0f)) {
            for (bend in listOf(1, -1)) {
                val s = Ik.twoBone(root, 70f, 60f, P(tx, ty), bend)
                assertTrue(s.reached)
                assertTrue(hypot(s.end.x - tx, s.end.y - ty) < 0.5f, "النهاية بعيدة عن الهدف")
                assertTrue(abs(root.dist(s.joint) - 70f) < 0.01f); assertTrue(abs(s.joint.dist(s.end) - 60f) < 0.01f)
            }
        }
        val far = Ik.twoBone(root, 70f, 60f, P(500f, 0f))
        assertFalse(far.reached); assertTrue(abs(root.dist(far.end) - 130f) < 0.1f)        // ممدودة بدون تمطيط
        // الانثناء بجهتين مختلفتين يعطي مفصلين على جانبي خط الهدف
        val a = Ik.twoBone(root, 70f, 60f, P(90f, 0f), 1); val b = Ik.twoBone(root, 70f, 60f, P(90f, 0f), -1)
        assertTrue(a.joint.y * b.joint.y < 0)
    }
}
