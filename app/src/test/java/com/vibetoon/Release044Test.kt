package com.vibetoon

import com.vibetoon.domain.anim.AnimationTrack
import com.vibetoon.domain.anim.EasingType
import com.vibetoon.domain.anim.Keyframe
import com.vibetoon.domain.anim.MeshMath
import com.vibetoon.domain.paint.BrushSizePreview
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.MediaItem
import com.vibetoon.domain.project.MediaKind
import com.vibetoon.domain.project.MiniJson
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import com.vibetoon.domain.raster.IRect
import com.vibetoon.domain.raster.RasterMath
import com.vibetoon.domain.raster.SelectionClip
import com.vibetoon.domain.render.LayerTransform
import com.vibetoon.domain.tutorial.CoachMenuTargets
import com.vibetoon.domain.ui.StylusQuick
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.4.4: выделение как маска рисования (кисть, ластик, градиент - на GPU, заливка и смазка - на CPU), кружок размера
 * с числом, быстрые настройки стилуса у стабилизатора, тяжёлые проекты (потоковая запись project.json, компактные
 * ключи анимации, разбор без дерева словарей, дорожки без O(n²)).
 */
class Release044Test {
    private fun root(): File = listOf(File("src/main/java/com/vibetoon"), File("app/src/main/java/com/vibetoon")).first { it.isDirectory }
    private fun kt(path: String) = File(root(), path).readText()
    private fun cpp(path: String) = File(root().parentFile.parentFile.parentFile, "cpp/$path").readText()
    private fun body(src: String, head: String): String {
        val i = src.indexOf(head)
        assertTrue("нет $head", i >= 0)
        var depth = 0
        var j = src.indexOf('{', i)
        while (j < src.length) {
            when (src[j]) { '{' -> depth++; '}' -> { depth--; if (depth == 0) return src.substring(i, j + 1) } }
            j++
        }
        return src.substring(i)
    }
    private val vm by lazy { kt("ui/MainViewModel.kt") }
    private val shell by lazy { kt("ui/shell/EditorShell.kt") }
    private val clean by lazy { kt("ui/shell/CleanDrawOverlay.kt") }
    private val tutorials by lazy { kt("ui/projects/TutorialsScreen.kt") }

    // ------------------------------------------------------------------ выделение как маска: чистые правила

    private fun rgba(w: Int, h: Int, v: Int) = ByteArray(w * h * 4) { v.toByte() }

    @Test fun coverageKeepsSoftEdgeAndMakesBinaryOpaque() {
        val mask = byteArrayOf(0, 1, 1, 0)
        assertArrayEquals(byteArrayOf(0, -1, -1, 0), SelectionClip.coverage(mask, null))
        val soft = byteArrayOf(0, 64, -1, 10)
        assertArrayEquals("мягкий край лассо - как есть", soft, SelectionClip.coverage(mask, soft))
        assertArrayEquals("мягкий край другого размера не берётся", byteArrayOf(0, -1, -1, 0), SelectionClip.coverage(mask, byteArrayOf(1, 2)))
    }

    @Test fun boundsAreTightAndExclusive() {
        val w = 6; val h = 5
        val cov = ByteArray(w * h)
        cov[1 * w + 2] = 1; cov[3 * w + 4] = -1
        assertArrayEquals(intArrayOf(2, 1, 5, 4), SelectionClip.bounds(cov, w, h))
        assertNull("пустое выделение - без маски", SelectionClip.bounds(ByteArray(w * h), w, h))
        assertNull(SelectionClip.bounds(ByteArray(3), w, h))
    }

    @Test fun maskAppliesOnlyToSameLayerAndSize() {
        assertTrue(SelectionClip.applies(5, 100, 80, 5, 100, 80))
        assertFalse("другой слой", SelectionClip.applies(5, 100, 80, 6, 100, 80))
        assertFalse("слой расширился", SelectionClip.applies(5, 100, 80, 5, 120, 80))
        assertFalse(SelectionClip.applies(5, 0, 0, 5, 0, 0))
        assertFalse("с маской слой не расширяется под штрих", SelectionClip.growNeeded(true))
        assertTrue(SelectionClip.growNeeded(false))
    }

    @Test fun blendKeepsOutsideMixesSoftEdge() {
        val w = 3; val h = 1
        val before = rgba(w, h, 0)
        val after = rgba(w, h, 200)
        val cov = byteArrayOf(0, 128.toByte(), -1)
        val out = SelectionClip.blend(before, after, IRect(0, 0, w, h), cov, w)
        for (k in 0 until 4) {
            assertEquals("снаружи - пиксель до", 0, out[k].toInt() and 0xFF)
            assertEquals("внутри - пиксель после", 200, out[8 + k].toInt() and 0xFF)
            val mid = out[4 + k].toInt() and 0xFF
            assertTrue("мягкий край - частично ($mid)", mid in 99..102)
        }
        assertArrayEquals("входы не меняются", rgba(w, h, 200), after)
    }

    @Test fun blendUsesLayerCoordinatesOfThePatch() {
        // патч 2x1 в точке (1, 1) слоя 4x2: покрытие берётся из строки 1 слоя
        val layerW = 4
        val cov = ByteArray(8); cov[1 * layerW + 2] = -1
        val out = SelectionClip.blend(rgba(2, 1, 10), rgba(2, 1, 90), IRect(1, 1, 2, 1), cov, layerW)
        assertEquals(10, out[0].toInt() and 0xFF)
        assertEquals(90, out[4].toInt() and 0xFF)
    }

    @Test fun fillOutsideSelectionGivesNothingAndInsideIsTrimmed() {
        val w = 4; val h = 4
        val res = RasterMath.FillResult(IRect(0, 0, w, h), rgba(w, h, 0), rgba(w, h, 255))
        assertNull("вся заливка за выделением - в Undo пусто", SelectionClip.clipResult(res, ByteArray(w * h), w))
        val cov = ByteArray(w * h); cov[1 * w + 1] = -1; cov[2 * w + 2] = -1
        val clipped = SelectionClip.clipResult(res, cov, w)
        assertNotNull(clipped)
        val r = clipped!!.rect
        assertEquals(listOf(1, 1, 2, 2), listOf(r.x, r.y, r.w, r.h))
        assertEquals(2 * 2 * 4, clipped.before.size)
        assertEquals(255, clipped.after[0].toInt() and 0xFF)
        assertEquals("(2, 1) за выделением", 0, clipped.after[4].toInt() and 0xFF)
    }

    @Test fun trimReturnsSameObjectsWhenWholeRectChanged() {
        val b = rgba(2, 2, 0); val a = rgba(2, 2, 7)
        val t = SelectionClip.trim(IRect(3, 4, 2, 2), b, a)!!
        assertTrue(t.before === b && t.after === a)
        assertNull(SelectionClip.trim(IRect(0, 0, 2, 2), b, b.copyOf()))
    }

    @Test fun selectionFillOverlayOnlyWithSelectTool() {
        assertTrue(SelectionClip.showFill(true))
        assertFalse("при рисовании - только контур, цвет штриха не искажается", SelectionClip.showFill(false))
    }

    // ------------------------------------------------------------------ выделение как маска: связка

    @Test fun nativeClipIsWiredIntoStrokePipeline() {
        val paint = cpp("render/Paint.cpp")
        assertTrue(paint.contains("bool Renderer::paintSetClip("))
        assertTrue(body(paint, "bool Renderer::paintBegin(").contains("paintclip::applies(clip_, layerId, w, h)"))
        assertTrue(body(paint, "void Renderer::paintDabs(").contains("paintclip::clampRect(clip_, x0, y0, x1, y1)"))
        assertTrue(body(paint, "bool Renderer::paintGradient(").contains("paintclip::clampRect(clip_, pbx0_, pby0_, pbx1_, pby1_)"))
        assertTrue(body(paint, "void Renderer::paintBake(").contains("glUseProgram(progClip_)"))
        assertTrue(paint.contains("texelFetch(uClip, p, 0).r"))
        val r = cpp("render/Renderer.cpp")
        assertTrue("маска прошлого контекста забывается", r.contains("freeClip(false);"))
        assertTrue(r.contains("freeClip(true);"))
        val bridge = cpp("jni/RenderBridge.cpp")
        assertTrue(bridge.contains("Java_com_vibetoon_nativebridge_RenderNative_paintClip"))
        assertTrue("покрытие не копируется повторно", bridge.contains("paintClipNeedsData(k)"))
        assertTrue(kt("nativebridge/RenderNative.kt").contains("external fun paintClip("))
        val ci = listOf(File("../.github/workflows/android-build.yml"), File(".github/workflows/android-build.yml")).first { it.exists() }.readText()
        assertTrue(ci.contains("PaintClipPolicyTest.cpp"))
        assertTrue("и в 32-битном прогоне", ci.contains("LayerBoundsTest PaintClipPolicyTest BrushExtPolicyTest"))
    }

    @Test fun everyPaintPathRespectsSelection() {
        assertTrue("кисть/ластик/градиент", vm.contains("sendPaintClip(view, id)   // 0.4.4"))
        assertTrue("прямая линия", vm.contains("sendPaintClip(view, layer)"))
        assertTrue("маска до paintBegin", body(vm, "private fun sendPaintClip(").contains("view.paintClip(id, selClipFor(id)?.clip())"))
        assertTrue("заливка", vm.contains("SelectionClip.clipResult(full, cov, lp.w)"))
        assertTrue(vm.contains("Заливка вне выделения: коснитесь внутри выделенной области"))
        assertTrue("лассо-заливка", vm.contains("val selNow = selClipFor(id)?.takeIf { it.w == size[0] && it.h == size[1] }"))
        assertTrue("смазка", vm.contains("SelectionClip.blend(rectBytes(orig, rc), raw, rc, smudgeCov, lp.w)"))
        assertTrue("слой с маской не расширяется", vm.contains("if (sel?.id == id || selClipFor(id) != null) return false"))
        assertTrue("маска готова до первого штриха", vm.contains("s.clip(); selBitmap(s)"))
        assertTrue("кэш маски не устаревает", vm.contains("val mask: ByteArray, val soft: ByteArray? = null) {   // 0.4.4"))
    }

    @Test fun selectionSurvivesToolSwitchButDraftsAreCancelled() {
        val set = body(vm, "fun setRasterTool(t: RasterTool?)")
        assertTrue(set.contains("if (_rasterTool.value == RasterTool.SELECT) leaveSelectTool()"))
        assertFalse("уход с «Выделения» больше не снимает его", set.contains("RasterTool.SELECT) clearSelection()"))
        val leave = body(vm, "private fun leaveSelectTool()")
        assertTrue(leave.contains("cancelPendingLasso()") && leave.contains("cancelSelectionTransform()"))
        val refresh = body(vm, "private fun refreshSelOverlay()")
        assertFalse("контур виден с любым инструментом", refresh.contains("_rasterTool.value != RasterTool.SELECT"))
        assertTrue(kt("ui/MainScreen.kt").contains("SelectionClip.showFill(selTool == RasterTool.SELECT)"))
    }

    @Test fun deselectAndStylusButtonsOnBrushPanel() {
        val row = body(shell, "private fun PaintToolRow(")
        assertTrue(row.contains("onClick = vm::clearSelection") && row.contains("coachTarget(\"paint:deselect\")"))
        assertTrue(row.contains("coachTarget(\"paint:pen\")") && row.contains("StylusQuickSettings(st, showStabilizer = true)"))
        assertTrue(row.contains("coachTarget(\"paint:size\")") && row.contains("coachTarget(\"paint:stab\")"))
        for (id in listOf("paint:size", "paint:stab", "paint:pen", "paint:deselect")) assertTrue(id, id in CoachMenuTargets.PAINT_ROW)
    }

    // ------------------------------------------------------------------ размер кисти и стилус

    @Test fun sizeLabelUnderCircle() {
        assertEquals("12 px", BrushSizePreview.label(12.4f))
        assertEquals("2.5 px", BrushSizePreview.label(2.5f))
        assertEquals("0 px", BrushSizePreview.label(Float.NaN))
        val anchor = BrushSizePreview.labelAnchor(floatArrayOf(10f, 0f, 30f, 20f, 20f, 40f))!!
        assertEquals(20f, anchor.first, 0f)
        assertEquals(40f, anchor.second, 0f)
        assertNull(BrushSizePreview.labelAnchor(floatArrayOf(1f, 2f)))
        assertNull(BrushSizePreview.labelAnchor(floatArrayOf(1f, Float.NaN, 2f, 3f, 4f, 5f)))
        assertTrue(kt("ui/MainScreen.kt").contains("BrushSizePreview.labelAnchor(p)"))
    }

    @Test fun cleanCanvasSizeSliderHoldsPreviewWhileDragging() {
        val sliders = body(clean, "private fun BrushSliders(")
        assertTrue(sliders.contains("vm.holdSizePreview(true)"))
        assertTrue(sliders.contains("onValueChangeFinished = { sizeDrag = false; vm.holdSizePreview(false); vm.pulseSizePreview() }"))
        assertTrue("уход с экрана посреди жеста не оставляет кружок", sliders.contains("onDispose { if (sizeDrag) vm.holdSizePreview(false) }"))
    }

    @Test fun quickStylusSettingsReuseExistingPrefs() {
        val all = StylusQuick.items(false)
        assertEquals(StylusQuick.Item.STABILIZATION, all.first())
        assertFalse("в панели стабилизатора ползунок не дублируется", StylusQuick.Item.STABILIZATION in StylusQuick.items(true))
        assertEquals(all.size - 1, StylusQuick.items(true).size)
        val settings = kt("ui/theme/AppTheme.kt")
        for (it in StylusQuick.Item.entries) {
            val known = when (it.pref) {
                com.vibetoon.domain.paint.StrokeCurve.PREF -> settings.contains("StrokeCurve.PREF")
                com.vibetoon.domain.paint.SpeedThickness.PREF -> settings.contains("SpeedThickness.PREF")
                else -> settings.contains("\"${it.pref}\"")
            }
            assertTrue("ключ ${it.pref} уже есть в AppSettings (и в резервной копии)", known)
        }
        assertEquals(3, StylusQuick.INTERPOLATION.size)
        val panel = body(clean, "private fun StabilizerPanel()")
        assertTrue(panel.contains("StylusQuickSettings(st, showStabilizer = false)"))
        assertTrue(clean.contains("coachTarget(\"clean:stab\")") && clean.contains("coachTarget(\"clean:selection\")"))
    }

    @Test fun drawingLessonDescribesNewFeatures() {
        for (step in listOf("Выделение как маска", "Размер кисти и стилус", "Стабилизатор, стилус и выделение"))
            assertTrue(step, tutorials.contains("TutorialStep(\"$step\""))
        assertTrue(tutorials.contains("coach = \"paint:deselect\""))
        assertTrue(tutorials.contains("coach = \"paint:pen\""))
        assertTrue(tutorials.contains("coach = \"clean:stab\""))
    }

    // ------------------------------------------------------------------ тяжёлые проекты: project.json

    private fun bigProject(meshes: Int, keys: Int): ProjectData {
        val rnd = java.util.Random(3)
        val m = (1..meshes).associateWith { MeshMath.generate(512, 512, 12) }
        val tracks = HashMap<Int, AnimationTrack>()
        val base = HashMap<Int, LayerTransform>()
        for ((id, mesh) in m) for (k in 0 until mesh.count) {
            val vid = MeshMath.vertexId(id, k)
            tracks[vid] = AnimationTrack(vid, (0 until keys).map { Keyframe(it * 5, rnd.nextFloat() * 300f - 150f, rnd.nextFloat(), 1f, 1f, 0f,
                easing = if (it % 3 == 0) EasingType.EASE_IN_OUT else EasingType.LINEAR, curve = if (it == 1) listOf(0.25f, 0.1f, 0.25f, 1f) else null) })
            base[vid] = LayerTransform(dx = rnd.nextFloat() * 10f, dy = -rnd.nextFloat())
        }
        val media = (1..20).map { id -> MediaItem(id + 1000, MediaKind.IMAGE, "L$id", "f$id.png", 640, 480, cells = (0 until 50).map { FrameCell(it * 2, "c${id}_$it.png") }) }
        return ProjectData(ProjectMeta("big", "Big", 1920, 1080, 24, 600), media = media, tracks = tracks, base = base, meshes = m)
    }

    @Test fun bigMeshProjectRoundTripsExactly() {
        val d = bigProject(4, 12)
        val back = ProjectJson.decode(ProjectJson.encode(d)).getOrThrow()
        assertEquals(d.tracks.size, back.tracks.size)
        for ((id, t) in d.tracks) {
            val b = back.tracks.getValue(id)
            assertEquals(t.keys.size, b.keys.size)
            for (i in t.keys.indices) assertEquals("ключ $id/$i восстанавливается бит в бит", t.keys[i], b.keys[i])
        }
        for ((id, t) in d.base) assertEquals(t, back.base[id])
        for ((id, m) in d.meshes) {
            assertArrayEquals(m.verts, back.meshes.getValue(id).verts, 0f)
            assertArrayEquals(m.tris, back.meshes.getValue(id).tris)
        }
        assertEquals(d.media, back.media)
    }

    @Test fun streamingWriteIsIdenticalToString() {
        val d = bigProject(2, 6)
        val sb = StringBuilder()
        ProjectJson.encodeTo(d, sb)
        assertEquals(ProjectJson.encode(d), sb.toString())
        // кусками через Writer - тот же текст
        val w = java.io.StringWriter()
        MiniJson.writeTo(w, mapOf("a" to (0 until 50_000).toList()))
        assertEquals(MiniJson.stringify(mapOf("a" to (0 until 50_000).toList())), w.toString())
    }

    @Test fun keysAreCompactAndShort() {
        val d = bigProject(1, 4)
        val json = ProjectJson.encode(d)
        assertTrue("файл остаётся «красивым» на верхнем уровне", json.contains("\"version\": 1"))
        assertTrue("ключ анимации - одна строка", Regex("\\{\"f\":5,\"dx\":[-0-9.E]+,\"dy\":").containsMatchIn(json))
        assertFalse("у ключа без своей кривой нет \"curve\": null", json.contains("\"curve\":null") || json.contains("\"curve\": null"))
        assertTrue(json.contains("\"curve\":[0.25,0.1,0.25,1.0]"))
        assertFalse("Float без хвоста 0.10000000149011612", json.contains("0.10000000149011612"))
        // на ключ - не больше ~130 символов (раньше ~250 с отступами и 17 знаками на число)
        val keys = d.tracks.values.sumOf { it.keys.size }
        val tracksPart = json.substringAfter("\"tracks\"")
        assertTrue("${tracksPart.length / keys} символов на ключ", tracksPart.length / keys < 140)
    }

    @Test fun oldPrettyFilesStillOpen() {
        val old = """
            {
              "format": "vibetoon-project",
              "version": 1,
              "id": "o", "name": "Old", "width": 100, "height": 100,
              "media": [],
              "base": { "7": { "dx": 1.5, "dy": 0.10000000149011612, "sx": 1.0, "sy": 1.0, "rot": 0.0, "op": 1.0 } },
              "tracks": {
                "7": [
                  { "f": 10, "dx": 2.0, "dy": 0.0, "sx": 1.0, "sy": 1.0, "rot": 0.0, "op": 1.0, "ease": "LINEAR", "curve": null },
                  { "f": 0, "dx": 1.0, "dy": 0.0, "sx": 1.0, "sy": 1.0, "rot": 0.0, "op": 1.0, "ease": "NO_SUCH", "curve": null },
                  { "f": 10, "dx": 3.0, "dy": 0.0, "sx": 1.0, "sy": 1.0, "rot": 0.0, "op": 1.0, "ease": "EASE_IN", "curve": null }
                ]
              }
            }
        """.trimIndent()
        val d = ProjectJson.decode(old).getOrThrow()
        assertEquals(0.1f, d.base.getValue(7).dy, 0f)
        val keys = d.tracks.getValue(7).keys
        assertEquals("по кадрам, один ключ на кадр", listOf(0, 10), keys.map { it.frame })
        assertEquals("последний в файле - главнее (как прежний upsert)", 3f, keys[1].dx, 0f)
        assertEquals(EasingType.EASE_IN, keys[1].easing)
        assertEquals("неизвестная плавность - линейная", EasingType.LINEAR, keys[0].easing)
    }

    @Test fun denseLongTrackDecodesWithoutQuadraticCost() {
        // ключ на каждом кадре 6000-кадрового проекта: раньше каждый ключ пересобирал и сортировал всю дорожку
        val n = 6000
        val track = AnimationTrack(1, (0 until n).map { Keyframe(it, it.toFloat(), 0f, 1f, 1f, 0f) })
        val d = ProjectData(ProjectMeta("d", "Dense", 100, 100, 24, n), tracks = mapOf(1 to track))
        val json = ProjectJson.encode(d)
        val t0 = System.nanoTime()
        val back = ProjectJson.decode(json).getOrThrow()
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertEquals(n, back.tracks.getValue(1).keys.size)
        assertEquals((n - 1).toFloat(), back.tracks.getValue(1).keys.last().dx, 0f)
        assertTrue("разбор $ms мс", ms < 3000)
    }

    @Test fun reviverReplacesObjectsDuringParse() {
        val text = """{"a": {"x": [{"k": 1}, {"k": 2}]}, "b": {"k": 3}}"""
        val seen = ArrayList<String>()
        @Suppress("UNCHECKED_CAST")
        val root = MiniJson.parse(text) { section, depth, obj -> seen += "$section/$depth"; if (section == "a" && depth == 4) (obj["k"] as Double).toInt() else obj } as Map<String, Any?>
        assertEquals(listOf(1, 2), (root["a"] as Map<*, *>)["x"])
        assertTrue(seen.containsAll(listOf("a/4", "a/2", "b/2")))
        assertEquals("без оживителя - прежние словари", mapOf("k" to 3.0), (MiniJson.parse(text) as Map<*, *>)["b"])
        // строки с экранированием и без - как прежде
        assertEquals(listOf("a\"b", "plain", "т\\n"), MiniJson.parse("""["a\"b", "plain", "т\\n"]"""))
    }

    @Test fun floatsAreShortAndRoundTrip() {
        val r = java.util.Random(11)
        repeat(20_000) {
            val f = r.nextFloat() * 4000f - 2000f
            assertEquals(f, MiniJson.floatText(f).toDouble().toFloat(), 0f)
        }
        assertEquals("0.1", MiniJson.floatText(0.1f))
        assertEquals("0", MiniJson.floatText(Float.NaN))
        assertEquals("[0.5,{\"a\":1}]", MiniJson.stringify(MiniJson.Compact(listOf(0.5f, mapOf("a" to 1)))))
    }

    @Test fun saveStreamsToFile() {
        val repo = kt("data/ProjectRepository.kt")
        assertTrue(repo.contains("fun save(data: ProjectData) = writeJsonStream(data.meta.id) { w -> ProjectJson.encodeTo(data, w) }"))
        val safe = kt("domain/project/SafeFiles.kt")
        assertTrue(body(safe, "fun writeAtomicallyStreaming(").contains("runCatching { tmp.delete() }"))
    }

    @Test fun streamingWriteIsAtomic() {
        val dir = java.nio.file.Files.createTempDirectory("vt044").toFile()
        try {
            val target = File(dir, "project.json"); val tmp = File(dir, "project.json.tmp")
            target.writeText("old")
            try {
                com.vibetoon.domain.project.SafeFiles.writeAtomicallyStreaming(target, tmp, sync = false) { w -> w.write("half"); throw java.io.IOException("нет места") }
            } catch (_: java.io.IOException) { }
            assertEquals("прежний файл цел", "old", target.readText())
            assertFalse("недописанный tmp удалён", tmp.exists())
            com.vibetoon.domain.project.SafeFiles.writeAtomicallyStreaming(target, tmp, sync = false) { w -> ProjectJson.encodeTo(bigProject(1, 3), w) }
            assertEquals(ProjectJson.encode(bigProject(1, 3)), target.readText())
        } finally { dir.deleteRecursively() }
    }
}
