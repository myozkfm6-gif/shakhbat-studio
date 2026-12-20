package com.shakhbat.openbone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** منطق غرفة العظام الي ما يحتاج جهاز: تجميع العظام، تطبيع المسارات، أنواع الملفات، وقائمة الأمثلة. */
class OpenBoneRoomTest {
    @Test fun bone_groups() {
        assertEquals("الرأس", boneGroup("head"))
        assertEquals("العيون", boneGroup("eye-l"))
        assertEquals("الفم", boneGroup("jaw"))
        assertEquals("الأذرع", boneGroup("upper-arm-r"))
        assertEquals("الأرجل", boneGroup("thigh_l"))
        assertEquals("الشعر والذيل", boneGroup("tail3"))
        assertEquals("الجسم", boneGroup("root"))
        assertTrue(GROUP_ORDER.containsAll(listOf("الرأس", "الجسم")))
    }

    @Test fun normalize_handles_parent_dirs() {
        assertEquals("openbone/editor/examples/assets/eleven/a.png", OpenBoneLibrary.normalize("openbone/editor/examples/aster", "../assets/eleven/a.png"))
        assertEquals("openbone/editor/examples/assets/x.png", OpenBoneLibrary.normalize("openbone/editor/examples", "./assets/x.png"))
        assertEquals("a.png", OpenBoneLibrary.normalize("", "a.png"))
    }

    @Test fun editor_mime_types() {
        assertEquals("text/javascript", EditorAssets.mime("assets/index-abc.js"))
        assertEquals("application/wasm", EditorAssets.mime("q.wasm"))
        assertEquals("application/json", EditorAssets.mime("examples/walker.obone"))
        assertEquals("image/png", EditorAssets.mime("x.PNG"))
    }

    @Test fun every_example_exists_in_the_original_repo() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "openbone/upstream").isDirectory }
        OpenBoneLibrary.examples.forEach { e -> assertTrue("${e.file} مفقود", (File(root, "openbone/upstream/examples/${e.file}").isFile || File(root, "app/src/main/assets/openbone/editor/examples/${e.file}").isFile)) }
        assertEquals(15, OpenBoneLibrary.examples.size)
    }

    @Test fun reset_page_keeps_a_backup_and_goes_on() {
        val h = EditorAssets.resetPage("/?example=walker")
        assertTrue(h.contains("shakhbat.autosave.backup"))
        assertTrue(h.contains("\"/?example=walker\""))
    }
}

class EditorJsEscapeTest {
    @Test fun escapes() {
        assertEquals("\"a\\\"b\"", EditorAssets.js("a\"b"))
        assertEquals("\"\\u003c/script>\"", EditorAssets.js("</script>"))
        assertEquals("\"x\\\\y\\n\"", EditorAssets.js("x\\y\n"))
    }
}

/** مشغل OpenBone الأصلي (Java) يحمّل كل مثال بالمكتبة ويشغّل كل حركة بيه بدون خطأ ويطلع قائمة رسم. */
class OpenBoneExamplesLoadTest {
    @Test fun every_example_loads_and_plays() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "openbone/upstream").isDirectory }
        OpenBoneLibrary.examples.forEach { e ->
            val f = File(root, "openbone/upstream/examples/${e.file}").takeIf { it.isFile } ?: File(root, "app/src/main/assets/openbone/editor/examples/${e.file}")
            val doc = com.openbone.runtime.data.DocumentLoader.load(f.readBytes())
            assertTrue("${e.file}: ما بيه حركات ولا آلة حالة", doc.animations.isNotEmpty() || doc.stateMachines.isNotEmpty())
            doc.animations.forEach { a ->
                val inst = com.openbone.runtime.OpenBoneInstance(doc)
                inst.play(a.name, true); repeat(30) { inst.advance(1.0 / 30) }
                assertTrue("${e.file}/${a.name}: قائمة الرسم فارغة", inst.drawList().isNotEmpty())
                inst.dispose()
            }
        }
    }

    /** عين سينفيغ: 7 عظام والقزحية تتحرك وياها، والجفن يبدّل حالاته الخمسة بالرمش. */
    @Test fun synfig_eye_rig_moves_its_iris_and_blinks() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "openbone/upstream").isDirectory }
        val doc = com.openbone.runtime.data.DocumentLoader.load(File(root, "app/src/main/assets/openbone/editor/examples/synfig-eye-rig.obone").readBytes())
        val inst = com.openbone.runtime.OpenBoneInstance(doc)
        assertEquals(7, inst.skeleton.bones.size)
        inst.play("look around (تدور)", true); inst.advance(0.01)
        val iris = inst.skeleton.findBone("iris (اسحبها)")!!
        val x0 = iris.x; inst.advance(1.0); val x1 = iris.x
        assertTrue("القزحية ما تحركت: $x0 → $x1", kotlin.math.abs(x1 - x0) > 10)
        val lid = inst.skeleton.slots.first { it.name() == "eyelid" }
        inst.play("blink (ترمش)", false); inst.advance(0.13)
        assertEquals("synfig-eye-skin-closed", lid.attachmentName)
        inst.dispose()
    }

    @Test fun purple_cat_has_its_four_new_moves() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "openbone/upstream").isDirectory }
        val doc = com.openbone.runtime.data.DocumentLoader.load(File(root, "app/src/main/assets/openbone/editor/examples/tail-expressive.obone").readBytes())
        val names = doc.animations.map { it.name }
        listOf("smile", "sad", "blink", "walk").forEach { assertTrue("$it مفقودة", it in names) }
        doc.animations.filter { it.name in setOf("smile", "sad", "blink", "walk") }.forEach { assertEquals(4.0, it.duration(), 0.01) }
        // المشي يعبر اللوحة كلها
        val inst = com.openbone.runtime.OpenBoneInstance(doc); inst.play("walk", false)
        val rootBone = inst.skeleton.findBone("root")!!
        inst.advance(0.01); val x0 = rootBone.x; inst.advance(3.95); val x1 = rootBone.x
        assertTrue("ما مشت عرض اللوحة: $x0 → $x1", x0 < -doc.width / 2.0 && x1 > doc.width / 2.0)
    }

    /** المراجعة الثانية للتعريب: الجرد الكامل لنصوص المحرر لازم يكون بالملف، وكل ترجمة نصية فيها عربي. */
    @Test fun editor_arabic_inventory() {
        val f = listOf(File("src/main/assets/shakhbat/openbone-ar.js"), File("app/src/main/assets/shakhbat/openbone-ar.js")).first { it.exists() }
        val pairs = Regex("\"((?:[^\"\\\\]|\\\\.)*)\": \"((?:[^\"\\\\]|\\\\.)*)\"").findAll(f.readText()).map { it.groupValues[1] to it.groupValues[2] }.toList()
        assertTrue("entries=${pairs.size}", pairs.size >= 1000)
        val keys = pairs.toMap()
        for (k in listOf("Animate from video…", "Auto-rig character…", "Lip sync…", "Command palette", "Export format", "Weight paint tool"))
            assertTrue("missing $k", keys.containsKey(k))
        val arabic = Regex("[\\u0600-\\u06FF]")
        val noArabic = pairs.filter { (k, v) -> Regex("[a-z]{4} [a-z]{3}").containsMatchIn(k) && !arabic.containsMatchIn(v) }
        assertTrue("untranslated: ${noArabic.take(5)}", noArabic.isEmpty())
        val bridge = f.resolveSibling("openbone-bridge.js").readText()
        assertTrue(bridge.contains("window.__OB_AR"))
    }
}
