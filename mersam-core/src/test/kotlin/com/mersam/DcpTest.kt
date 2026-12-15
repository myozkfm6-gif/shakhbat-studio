package com.mersam

import com.mersam.art.*
import com.shakhbat.dcp.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** بروتوكول أوامر الرسم: التحويل، التحقق، التنفيذ بإيقاف واستكمال وتراجع وإلغاء، الناقد، والتصحيح الموضعي. */
class DcpTest {
    private fun doc(sketchOnly: Boolean = false): Doc {
        val s = Shot("t", "t", "plain", TimeOfDay.DAY, listOf(Role("bunduq", 0.5f, yaw = -15f, motion = "idle", expr = Expr.HAPPY)), seconds = 1f)
        val fin = FrameRenderer(960, 720, Level.FINAL).render(s, 0.3f).picture
        val rough = FrameRenderer(960, 720, Level.ROUGH).render(s, 0.3f).picture
        return FromPlan.build(BrushPlan.of(fin, rough), "task1", "proj1", sketchOnly)
    }

    /** محرك وهمي يسجل ما يُنفذ (بديل اللوحة في الاختبار). */
    private class FakeEngine {
        var nextId = 100; val executed = ArrayList<Int>(); var undos = 0; val cleared = ArrayList<Int>()
        fun run(r: Runner, limit: Int = Int.MAX_VALUE): Int {
            var n = 0
            while (n < limit) {
                val op = r.next() ?: break
                executed += op.seq
                r.done(op, true, layerId = if (op is Op.NewLayer) nextId++ else null)
                n++
            }
            return n
        }
    }

    /** يرسم المستند بالترتيب على طبقات منفصلة ثم يركّبها (مثل المحرك) — للمراجعة بالعين وللناقد. */
    private fun render(d: Doc, skipGroups: Set<String> = emptySet(), scale: Float = 1f): BufferedImage {
        val w = (d.width * scale).toInt(); val h = (d.height * scale).toInt()
        val layers = LinkedHashMap<String, BufferedImage>(); val visible = HashMap<String, Boolean>()
        var cur: String? = null; var color = 0; var size = 1f
        for (o in d.ops) {
            if (o.group in skipGroups && o !is Op.NewLayer) continue
            when (o) {
                is Op.NewLayer -> { layers[o.key] = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB); visible[o.key] = true; cur = o.key }
                is Op.UseLayer -> cur = o.key
                is Op.SetVisible -> visible[o.key] = o.visible
                is Op.ClearLayer -> layers[o.key] = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
                is Op.Brush -> { color = o.color; size = o.size }
                is Op.Stroke -> { val g = layers.getValue(cur!!).createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.color = Color(color, true)
                    for (i in 1 until o.pts.size) { g.stroke = BasicStroke(size * o.pts[i].p * scale, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                        g.drawLine((o.pts[i - 1].x * scale).toInt(), (o.pts[i - 1].y * scale).toInt(), (o.pts[i].x * scale).toInt(), (o.pts[i].y * scale).toInt()) }
                    g.dispose() }
                is Op.Lasso -> { val g = layers.getValue(cur!!).createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                    val p = Path2D.Float(); p.moveTo(o.poly[0] * scale, o.poly[1] * scale); for (i in 1 until o.poly.size / 2) p.lineTo(o.poly[i * 2] * scale, o.poly[i * 2 + 1] * scale); p.closePath()
                    g.color = Color(o.color, true); g.fill(p); g.dispose() }
                is Op.Checkpoint, is Op.Frame -> Unit
            }
        }
        val out = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB); val g = out.createGraphics()
        g.color = Color.WHITE; g.fillRect(0, 0, w, h)
        for ((k, img) in layers) if (visible[k] == true) g.drawImage(img, 0, 0, null)
        g.dispose(); return out
    }

    private fun raster(img: BufferedImage) = Raster(img.width, img.height, img.getRGB(0, 0, img.width, img.height, null, 0, img.width))
    private fun save(img: BufferedImage, name: String) { val dir = System.getProperty("mersam.previews") ?: return; File(dir).mkdirs(); ImageIO.write(img, "png", File(dir, "$name.png")) }

    @Test fun plan_becomes_valid_layered_document() {
        val d = doc()
        assertEquals("مستند سليم", emptyList<Problem>(), Validator.check(d))
        val regions = d.groups.map { it.region }.toSet()
        assertTrue("طبقة لكل منطقة: $regions", regions.containsAll(setOf("construct", "eyes", "head", "body")))
        assertTrue("السكتش يُخفى بالنهاية", (d.ops.last() as? Op.SetVisible)?.visible == false)
        assertTrue("نقاط حفظ", d.ops.count { it is Op.Checkpoint } >= d.groups.size)
        assertTrue("حبر بحجم 8", d.ops.filterIsInstance<Op.Brush>().any { it.size == 8f && it.color == 0xFF000000.toInt() || it.size == 8f })
        // JSON ذهاباً وإياباً بلا فقد
        val back = Doc.parse(d.toJson())
        assertEquals(d.ops.size, back.ops.size); assertEquals(d.strokes, back.strokes); assertEquals(d.fills, back.fills)
        assertEquals(emptyList<Problem>(), Validator.check(back))
        save(render(d), "dcp_full")
    }

    @Test fun sketch_only_has_no_colour() {
        val d = doc(sketchOnly = true)
        assertEquals(0, d.fills); assertTrue(d.strokes > 10)
        assertTrue(d.groups.all { it.region == "construct" })
    }

    @Test fun validator_rejects_bad_or_free_commands() {
        val ok = """{"dcp":1,"task":"t","document":"d","canvas":{"w":100,"h":100},"groups":[{"id":"g","region":"body","label":"x"}],
            "ops":[{"seq":1,"op":"layer.new","group":"g","layer":"L","name":"x"},{"seq":2,"op":"tool.brush","group":"g","tool":"brush","color":"#FF000000","size":8},
            {"seq":3,"op":"stroke","group":"g","pts":[[10,10,0.5],[20,20,1]]}]}"""
        assertEquals(emptyList<Problem>(), Validator.check(Doc.parse(ok)))
        // كود حر أو أمر غير معروف يُرفض بالقراءة نفسها
        try { Doc.parse(ok.replace("\"op\":\"stroke\"", "\"op\":\"exec\",\"code\":\"rm -rf\"")); fail("أمر غير معروف قُبل") } catch (e: DcpError) { assertTrue(e.message!!.contains("غير معروف")) }
        fun problems(t: String) = Validator.check(Doc.parse(t)).map { it.ar }
        assertTrue("خارج اللوحة", problems(ok.replace("[20,20,1]", "[500,20,1]")).any { it.contains("خارج اللوحة") })
        assertTrue("تسلسل مكرر", problems(ok.replace("\"seq\":3", "\"seq\":2")).any { it.contains("مكرر") })
        assertTrue("أداة وهمية", problems(ok.replace("\"tool\":\"brush\"", "\"tool\":\"magic_wand\"")).any { it.contains("غير موجودة") })
        assertTrue("حجم خاطئ", problems(ok.replace("\"size\":8", "\"size\":900")).any { it.contains("حجم") })
        assertTrue("ضغط خاطئ", problems(ok.replace("[10,10,0.5]", "[10,10,3]")).any { it.contains("ضغط") })
        assertTrue("طبقة قبل إنشائها", problems(ok.replace("\"op\":\"layer.new\",\"group\":\"g\",\"layer\":\"L\"", "\"op\":\"layer.use\",\"group\":\"g\",\"layer\":\"L\"")).any { it.contains("قبل إنشائها") })
        assertTrue("إصدار", problems(ok.replace("\"dcp\":1", "\"dcp\":9")).any { it.contains("إصدار") })
    }

    @Test fun runner_pause_resume_undo_cancel_and_restore() {
        val d = doc(); val eng = FakeEngine(); val r = Runner(d)
        assertNull("لا يبدأ قبل التشغيل", r.next())
        r.start(); eng.run(r, 40)
        r.pause(); assertNull("Pause يمنع أوامر جديدة فوراً", r.next())
        val at = r.cursor
        r.resume(); eng.run(r, 10); assertEquals(at + 10, r.cursor)
        // Undo: آخر ضربة/تلوين يرجع والمؤشر عليها، والاستكمال يعيد رسمها مرة واحدة فقط
        val before = r.cursor
        val (undone, steps) = r.undoLast()!!
        assertTrue(undone is Op.Stroke || undone is Op.Lasso); assertEquals(1, steps)
        assertTrue(r.cursor < before)
        // نقطة حفظ واستعادة (كأن التطبيق أُغلق)
        val snap = r.snapshot()
        val r2 = Runner.restore(d, snap)
        assertEquals(Runner.State.PAUSED, r2.state); assertEquals(r.cursor, r2.cursor); assertEquals(r.layerIds, r2.layerIds)
        r2.resume(); eng.run(r2)
        assertEquals(Runner.State.DONE, r2.state)
        // كل أمر نُفذ، وما نجح لا يتكرر إلا الذي تراجعنا عنه صراحة
        val dup = eng.executed.groupingBy { it }.eachCount().filter { it.value > 1 }.keys
        assertEquals(setOf(undone.seq), dup)
        assertEquals(d.ops.map { it.seq }.toSet(), eng.executed.toSet())
        // نتيجة مكررة لأمر نجح تُتجاهل
        val n = r2.failed; r2.done(d.ops.first(), true); assertEquals(n, r2.failed)
        // الإلغاء نهائي
        val r3 = Runner(d); r3.start(); eng.run(r3, 5); r3.cancel(); assertNull(r3.next()); r3.resume(); assertNull(r3.next())
        assertEquals(Runner.State.CANCELLED, r3.state)
    }

    @Test fun group_undo_returns_layer_to_clear() {
        val d = doc(); val r = Runner(d); r.start(); FakeEngine().run(r, 120)
        val g = d.ops[r.cursor - 1].group
        val key = r.undoGroup()!!
        assertEquals(d.ops.first { it is Op.NewLayer && it.group == g }.let { (it as Op.NewLayer).key }, key)
        assertTrue("المؤشر رجع لبداية المجموعة", d.ops[r.cursor].group == g)
    }

    @Test fun critic_sees_complete_drawing_then_flags_only_missing_eyes_and_extras() {
        val d = doc()
        val full = render(d, scale = 0.5f)
        val ok = Critic.review(d, raster(full), 0xFFFFFFFF.toInt())
        assertTrue("الرسمة الكاملة مطابقة: ${ok.summaryAr()}", ok.ok)
        // نحذف مجموعات العيون كأن الرسام نسيها
        val eyes = d.groups.filter { it.region == "eyes" }.map { it.id }.toSet()
        val noEyes = render(d, skipGroups = eyes, scale = 0.5f)
        val r = Critic.review(d, raster(noEyes), 0xFFFFFFFF.toInt())
        assertEquals("الناقد يحدد العيون فقط: ${r.summaryAr()}", setOf("eyes"), r.regions)
        // عنصر غير مطلوب (بقعة كبيرة بالزاوية) على رسمة بلا خلفية، كأن المستخدم طلب الشخصية وحدها
        val bgIds = d.groups.filter { it.region == "background" }.map { it.id }.toSet()
        val solo = Doc(d.taskId, d.documentId, d.width, d.height, d.groups.filter { it.id !in bgIds }, d.ops.filter { it.group !in bgIds })
        assertTrue("الشخصية وحدها مطابقة", Critic.review(solo, raster(render(solo, scale = 0.5f)), 0xFFFFFFFF.toInt()).ok)
        val extra = render(solo, scale = 0.5f).also { val g = it.createGraphics(); g.color = Color(30, 120, 40); g.fillOval(5, 5, 120, 90); g.dispose() }
        val r2 = Critic.review(solo, raster(extra), 0xFFFFFFFF.toInt())
        assertTrue("يكتشف الرسم الزائد: ${r2.summaryAr()}", r2.issues.any { it.kind == "extra" })
        // التصحيح الموضعي: يمسح ويعيد طبقات العيون فقط
        val fix = Correction.ops(d, r.regions)
        val touched = fix.ops.map { it.group }.toSet()
        assertEquals(eyes, touched)
        val known = d.ops.filterIsInstance<Op.NewLayer>().map { it.key }.toSet()
        assertEquals(emptyList<Problem>(), Validator.check(fix, known))
        assertTrue(fix.ops.first() is Op.ClearLayer)
        assertEquals(d.revision + 1, fix.revision)
    }

    @Test fun region_words_from_user_text() {
        assertEquals(setOf("eyes"), Regions.fromText("صلح العين اليسرى"))
        assertEquals(setOf("hair"), Regions.fromText("غير لون الشعر"))
        assertEquals(setOf("tail"), Regions.fromText("طول الذيل شوية"))
        assertTrue(Regions.fromText("عدل الوجه").containsAll(setOf("eyes", "mouth", "face")))
        assertTrue(Regions.fromText("ارسم قطة").isEmpty())
    }

    @Test fun tool_registry_matches_real_engine_source() {
        val vm = File("../app/src/main/java/com/vibetoon/ui/MainViewModel.kt").readText()
        val core = File("src/main/kotlin").walkTopDown().filter { it.isFile && it.extension == "kt" }.joinToString("\n") { it.readText() }
        assertTrue(ToolRegistry.tools.size >= 40)
        for (t in ToolRegistry.tools) for (api in t.api) {
            val name = api.substringAfter('.')
            assertTrue("«${t.id}»: الدالة $api غير موجودة بالمصدر", Regex("fun $name\\(").containsMatchIn(vm) || Regex("fun $name\\(").containsMatchIn(core))
        }
        for (code in Op.CODES - "checkpoint") {
            val tool = ToolRegistry.forOp(code)
            assertTrue("أمر $code بلا أداة", tool != null && tool.status == "supported")
        }
        assertFalse(ToolRegistry.promptAr().isBlank())
        assertTrue(ToolRegistry.unsupported.any { it.id == "format.webp" })
    }
}
