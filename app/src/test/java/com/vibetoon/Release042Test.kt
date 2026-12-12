package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.MeshMath
import com.vibetoon.domain.model.LayerBlend
import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.render.LayerTransform
import com.vibetoon.domain.settings.AppLanguage
import com.vibetoon.domain.tutorial.CoachLayer
import com.vibetoon.domain.tutorial.CoachMenuTargets
import com.vibetoon.domain.ui.BrushPickerSpec
import com.vibetoon.domain.ui.CleanDrawLayout
import com.vibetoon.domain.ui.CleanLayersSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.4.2: упрощённый китайский, панель слоёв чистого холста (режимы наложения, Alpha Lock, Clip), окно «Кисти»,
 * кнопка «Кисть ↔ Ластик», градиент, исправление Mesh (новая сетка не искажает картинку), верхний слой урока и
 * стрелка к «⋮/⋯».
 */
class Release042Test {
    private fun src(path: String): String = listOf(File(path), File("app/$path")).first { it.exists() }.readText()
    private fun kt(rel: String) = src("src/main/java/com/vibetoon/$rel")
    private fun res(path: String): Map<String, String> =
        Regex("<string name=\"([a-z0-9_]+)\">(.*?)</string>").findAll(src("src/main/res/$path/strings.xml")).associate { it.groupValues[1] to it.groupValues[2] }

    // ------------------------------------------------------------------ Mesh: новая сетка = нетронутая текстура

    private fun alphaMap(w: Int, h: Int, a: (Int, Int) -> Int) = ByteArray(w * h) { i -> a(i % w, i / w).toByte() }

    @Test fun freshMeshIsAtRestEvenWithStaleOffsetsOfOldVertexIds() {
        val layer = 7
        val old = MeshMath.generate(100, 100, 4)
        val fresh = MeshMath.generate(100, 100, 12)
        assertTrue(fresh.count > old.count)
        // «осиротевшее» смещение вершины, которой не было в прежней сетке (раньше оставалось и сразу гнуло новую)
        val staleId = MeshMath.vertexId(layer, fresh.count - 1)
        assertFalse(staleId in MeshMath.ids(layer, old))
        assertTrue(staleId in MeshMath.allIds(layer))
        assertEquals(MeshMath.MAX_VERTS, MeshMath.allIds(layer).size)
        assertTrue(MeshMath.allIds(layer).none { it in MeshMath.allIds(layer + 1) })
        val base = HashMap<Int, LayerTransform>()
        base[staleId] = LayerTransform(dx = 0.2f, dy = -0.1f)
        assertFalse(MeshMath.isRest(MeshMath.offsets(layer, fresh, 0, base, Animation(), true)))
        // то, что делает prepareFreshMesh: чистит все возможные id слоя
        for (id in MeshMath.allIds(layer)) base.remove(id)
        val off = MeshMath.offsets(layer, fresh, 0, base, Animation(), true)
        assertTrue(MeshMath.isRest(off))
        assertEquals(fresh.count * 2, off.size)
    }

    @Test fun contourMeshReachesLayerEdgesAndCorners() {
        val aw = 64; val ah = 64
        val full = alphaMap(aw, ah) { _, _ -> 255 }
        val m = MeshMath.fromContourAuto(640, 640, full, aw, ah)!!
        val us = (0 until m.count).map { m.u(it) }; val vs = (0 until m.count).map { m.v(it) }
        assertEquals(0f, us.min(), 1e-6f); assertEquals(1f, us.max(), 1e-6f)
        assertEquals(0f, vs.min(), 1e-6f); assertEquals(1f, vs.max(), 1e-6f)
        // все четыре угла слоя - вершины сетки: край рисунка не «съедается»
        for ((cu, cv) in listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f))
            assertTrue("угол $cu,$cv", (0 until m.count).any { Math.abs(m.u(it) - cu) < 1e-6f && Math.abs(m.v(it) - cv) < 1e-6f })
        // площадь сетки - весь слой
        var area = 0.0
        for (t in 0 until m.tris.size / 3) {
            val a = m.tris[t * 3]; val b = m.tris[t * 3 + 1]; val c = m.tris[t * 3 + 2]
            area += Math.abs((m.u(b) - m.u(a)) * (m.v(c) - m.v(a)) - (m.v(b) - m.v(a)) * (m.u(c) - m.u(a))) / 2.0
        }
        assertEquals(1.0, area, 0.01)
    }

    @Test fun contourTouchingOnlyLeftEdgeSnapsToZero() {
        val aw = 80; val ah = 80
        val m = MeshMath.fromContourAuto(800, 800, alphaMap(aw, ah) { x, y -> if (x < 40 && y in 20..60) 255 else 0 }, aw, ah)!!
        val us = (0 until m.count).map { m.u(it) }
        assertEquals(0f, us.min(), 1e-6f)
        assertTrue(us.max() < 0.6f)
    }

    @Test fun softAlphaCellsAreKeptByAlphaMesh() {
        assertTrue(MeshMath.ALPHA_CELL_MIN < 20)
        val aw = 40; val ah = 40
        // только мягкое свечение (альфа 10) - раньше порог 20 давал «слой полностью прозрачен»
        val soft = alphaMap(aw, ah) { x, y -> if (x in 10..30 && y in 10..30) 10 else 0 }
        assertNotNull(MeshMath.fromAlpha(400, 400, soft, aw, ah, 8))
        assertNull(MeshMath.fromAlpha(400, 400, alphaMap(aw, ah) { _, _ -> 1 }, aw, ah, 8))
    }

    @Test fun everyMeshCreationPathStartsFromACleanSlate() {
        val vm = kt("ui/MainViewModel.kt")
        assertEquals(3, Regex("prepareFreshMesh\\(l\\.id\\)").findAll(vm).count())
        val body = vm.substringAfter("private fun prepareFreshMesh(id: Int) {").substringBefore("\n    }")
        for (s in listOf("clearMeshOffsets(MeshMath.allIds(id))", "dropPinData(setOf(id))", "arapMemo.remove(id)", "brushLive = null", "_skinned.value = false"))
            assertTrue("prepareFreshMesh: $s", s in body)
    }

    @Test fun vertexShaderInterpolatesTexturePerspectiveCorrect() {
        val cpp = src("src/main/cpp/render/Renderer.cpp")
        assertTrue(cpp.contains("gl_Position = vec4(p.xy * pw, 0.0, pw);"))
        assertTrue(cpp.contains("pw = max(abs(q.z), 1e-6);"))
        assertFalse(cpp.contains("gl_Position = vec4(p.xy, 0.0, 1.0);\n}\n)\";\n\n"))
    }

    // ------------------------------------------------------------------ панель слоёв чистого холста

    @Test fun blendModesAreRealRendererModesInIbisPaintOrder() {
        val keys = CleanLayersSpec.BLEND_MODES.map { it.first }
        assertEquals(LayerBlend.keys, keys.toSet())
        assertEquals(keys.size, keys.toSet().size)
        assertEquals(listOf("norm", "mul ", "lddg", "over", "dark", "lite"), keys.take(6))
        assertEquals(listOf("Обычный", "Умножение", "Сложение", "Перекрытие", "Затенение", "Осветление"), CleanLayersSpec.BLEND_MODES.take(6).map { it.second })
        assertEquals("Обычный", CleanLayersSpec.blendTitle("????"))
        assertEquals("Умножение", CleanLayersSpec.blendTitle("mul "))
    }

    @Test fun alphaLockAndClipForLayersNotForFolders() {
        assertTrue(CleanLayersSpec.propsFor(true).isEmpty())
        assertEquals(listOf(CleanLayersSpec.Prop.ALPHA_LOCK, CleanLayersSpec.Prop.CLIP), CleanLayersSpec.propsFor(false))
        assertEquals("Замок прозрачности", CleanLayersSpec.propTitle(CleanLayersSpec.Prop.ALPHA_LOCK))
        assertEquals("Обтравочная маска", CleanLayersSpec.propTitle(CleanLayersSpec.Prop.CLIP))
        assertEquals("", CleanLayersSpec.badges(false, false, "norm"))
        assertEquals("↳ α ◐", CleanLayersSpec.badges(true, true, "mul "))
        assertEquals("", CleanLayersSpec.badges(false, false, "zzzz"))
    }

    @Test fun addMenuHasDrawingVectorFramesAndFolder() {
        assertEquals(CleanLayersSpec.Add.DRAWING, CleanLayersSpec.ADD.first())
        assertTrue(CleanLayersSpec.Add.VECTOR in CleanLayersSpec.ADD)
        assertTrue(CleanLayersSpec.Add.FOLDER in CleanLayersSpec.ADD)
        val panel = kt("ui/shell/CleanLayersPanel.kt")
        for (s in listOf("vm.addVectorLayer(", "vm.toggleLocked(l.id)", "coachTarget(\"clean:blend\")", "coachTarget(\"clean:alphalock\")",
            "coachTarget(\"clean:clip\")", "it.copy(alphaLock = !it.alphaLock)", "it.copy(clip = !it.clip)", "it.copy(blend = key)", "CleanLayersSpec.BLEND_MODES"))
            assertTrue("CleanLayersPanel: $s", s in panel)
        // обычная вкладка «Слои» показывает те же режимы и переводимые названия
        val shell = kt("ui/shell/EditorShell.kt")
        assertTrue(shell.contains("for ((key, title) in com.vibetoon.domain.ui.CleanLayersSpec.BLEND_MODES)"))
        assertFalse(shell.contains("LayerBlend.title("))
    }

    // ------------------------------------------------------------------ окно «Кисти», кисть ↔ ластик, градиент

    @Test fun pickerSlidersClampNudgeAndRoundTrip() {
        val b = BrushParams()
        assertEquals(BrushPickerSpec.range(BrushPickerSpec.Param.SIZE).endInclusive, BrushPickerSpec.apply(BrushPickerSpec.Param.SIZE, b, 1e9f).size, 0f)
        assertEquals(0.01f, BrushPickerSpec.apply(BrushPickerSpec.Param.OPACITY, b, -50f).opacity, 1e-6f)
        assertEquals(1f, BrushPickerSpec.apply(BrushPickerSpec.Param.HARDNESS, b, 500f).hardness, 1e-6f)
        assertEquals(b, BrushPickerSpec.apply(BrushPickerSpec.Param.SIZE, b, Float.NaN))
        // «−/+»: 1 px выше 10, 0,1 px ниже; на краю диапазона не выходит за него
        assertEquals(21f, BrushPickerSpec.nudge(BrushPickerSpec.Param.SIZE, 20f, 1), 1e-4f)
        assertEquals(5.1f, BrushPickerSpec.nudge(BrushPickerSpec.Param.SIZE, 5f, 1), 1e-4f)
        assertEquals(9.9f, BrushPickerSpec.nudge(BrushPickerSpec.Param.SIZE, 10f, -1), 1e-4f)
        assertEquals(100f, BrushPickerSpec.nudge(BrushPickerSpec.Param.OPACITY, 100f, 1), 0f)
        assertEquals(1f, BrushPickerSpec.nudge(BrushPickerSpec.Param.SMOOTHING, 1f, -1), 0f)
        for (p in BrushPickerSpec.Param.values()) {
            val r = BrushPickerSpec.range(p)
            for (t in listOf(0f, 0.25f, 0.5f, 1f)) {
                val v = BrushPickerSpec.fromSlider(p, t)
                assertTrue("$p $t -> $v", v >= r.start - 1e-3f && v <= r.endInclusive + 1e-3f)
                if (p != BrushPickerSpec.Param.SIZE) assertEquals("$p round trip", v, BrushPickerSpec.fromSlider(p, BrushPickerSpec.toSlider(p, v)), 1e-3f)
            }
        }
    }

    @Test fun resetRestoresPresetButKeepsColor() {
        val preset = BrushParams(size = 12f, opacity = 0.8f, hardness = 0.5f)
        val cur = preset.copy(size = 40f, opacity = 0.3f, color = 0xFF00FF00.toInt())
        assertTrue(BrushPickerSpec.modified(cur, preset))
        val r = BrushPickerSpec.reset(cur, preset)
        assertEquals(12f, r.size, 0f); assertEquals(0.8f, r.opacity, 0f); assertEquals(cur.color, r.color)
        assertFalse(BrushPickerSpec.modified(r, preset))
        assertEquals(cur, BrushPickerSpec.reset(cur, null))
        assertFalse(BrushPickerSpec.modified(cur, null))
    }

    @Test fun swapButtonAndPickerTools() {
        assertEquals("ERASER", BrushPickerSpec.swapTarget("BRUSH"))
        assertEquals("BRUSH", BrushPickerSpec.swapTarget("ERASER"))
        assertEquals("ERASER", BrushPickerSpec.swapTarget("FILL"))
        assertTrue(BrushPickerSpec.opensPicker("BRUSH") && BrushPickerSpec.opensPicker("ERASER"))
        assertFalse(BrushPickerSpec.opensPicker("FILL") || BrushPickerSpec.opensPicker("SMUDGE"))
        assertFalse(BrushPickerSpec.Param.SPEED in BrushPickerSpec.paramsFor(true))
        assertTrue(BrushPickerSpec.Param.SPEED in BrushPickerSpec.paramsFor(false))
        assertEquals(BrushPickerSpec.Param.SIZE, BrushPickerSpec.paramsFor(true).first())
    }

    @Test fun pickerFitsEveryScreenWithTouchSizedControls() {
        for ((w, h) in listOf(320f to 640f, 360f to 800f, 412f to 915f, 800f to 360f, 640f to 320f, 1280f to 800f, 800f to 1280f)) {
            val l = BrushPickerSpec.layout(w, h)
            assertTrue("$w×$h width", l.widthDp <= w - 2 * BrushPickerSpec.EDGE_DP + 1e-3f && l.widthDp > 200f)
            assertTrue("$w×$h height", l.maxHeightDp <= h)
            if (l.sideBySide) assertTrue("$w×$h list", l.listWidthDp < l.widthDp - 160f)
        }
        assertTrue(BrushPickerSpec.layout(800f, 360f).sideBySide)
        assertFalse(BrushPickerSpec.layout(360f, 800f).sideBySide)
        assertTrue(BrushPickerSpec.MIN_TOUCH_DP >= 44f && BrushPickerSpec.ROW_DP >= 44f && BrushPickerSpec.SLIDER_ROW_DP >= 44f)
    }

    @Test fun swapSlotSitsRightAfterBrushAndBarStillFits() {
        val sizes = listOf(320f to 640f, 360f to 640f, 360f to 800f, 412f to 915f, 640f to 320f, 800f to 360f, 915f to 412f, 768f to 1024f, 1280f to 800f)
        for ((w, h) in sizes) for (simple in listOf(false, true)) {
            val s = CleanDrawLayout.of(w, h, simple)
            if (w >= 360f) assertTrue("$w×$h simple=$simple: ${s.bar}", CleanDrawLayout.Slot.SWAP in s.bar)
            if (CleanDrawLayout.Slot.SWAP in s.bar) assertEquals(s.bar.indexOf(CleanDrawLayout.Slot.BRUSH) + 1, s.bar.indexOf(CleanDrawLayout.Slot.SWAP))
            assertTrue("$w×$h slot ${s.slotDp}", s.slotDp >= 44f)
            val bar = CleanDrawLayout.boxes(s).getValue("bar")
            assertTrue("$w×$h bar inside", bar.inside(w, h))
        }
        val overlay = kt("ui/shell/CleanDrawOverlay.kt")
        for (s in listOf("CleanDrawLayout.Slot.SWAP ->", "coachTarget(\"clean:swap\")", "BrushPickerSpec.swapTarget(tool)", "CleanBrushPicker(",
            "coachTarget(\"clean:gradient\")", "vm.toggleGradient()", "vm.setPaintTool(MainViewModel.PaintTool.BRUSH)"))
            assertTrue("CleanDrawOverlay: $s", s in overlay)
        // градиент включается после смены инструмента (смена инструмента его выключает)
        val grad = overlay.substringAfter("Triple(Icons.Default.Gradient, GRADIENT)").substringBefore("\n")
        assertTrue(grad.indexOf("setPaintTool") in 0 until grad.indexOf("toggleGradient"))
        val picker = kt("ui/shell/CleanBrushPicker.kt")
        for (s in listOf("coachTarget(\"clean:picker\")", "coachTarget(\"clean:picker:size\")", "coachTarget(\"clean:picker:reset\")", "vm.openBrushStudio()", "settings.saveStylus()", "vm.selectPreset(pr)"))
            assertTrue("CleanBrushPicker: $s", s in picker)
    }

    // ------------------------------------------------------------------ урок: верхний слой и стрелка к «⋮/⋯»

    @Test fun coachWindowsAreAbovePopupsAndDoNotStealTouches() {
        assertEquals(1005, CoachLayer.WINDOW_TYPE)
        assertTrue(CoachLayer.WINDOW_TYPE > CoachLayer.TYPE_APPLICATION_PANEL)
        assertTrue(CoachLayer.flags(false) and CoachLayer.FLAG_NOT_TOUCHABLE != 0)
        assertEquals(0, CoachLayer.flags(true) and CoachLayer.FLAG_NOT_TOUCHABLE)
        for (t in listOf(true, false)) assertTrue(CoachLayer.flags(t) and CoachLayer.FLAG_NOT_FOCUSABLE != 0)
        val top = kt("ui/shell/CoachTopLayer.kt")
        assertTrue(top.contains("CoachLayer.WINDOW_TYPE"))
    }

    @Test fun moreArrowTargetsFollowTheHintText() {
        assertEquals(CoachLayer.MORE_TOP, CoachLayer.moreFor("верхняя панель, справа (на телефоне - в меню ⋮)"))
        assertEquals(CoachLayer.MORE_TIMELINE, CoachLayer.moreFor("панель инструментов таймлайна (на телефоне - «Ещё» ⋮)"))
        assertEquals(CoachLayer.MORE_CLEAN, CoachLayer.moreFor("верхние круглые кнопки, за «⋯»"))
        assertNull(CoachLayer.moreFor("окно графика, ⋮ в заголовке"))
        assertNull(CoachLayer.moreFor("меню кистей, значок ⋮ справа вверху"))
        assertNull(CoachLayer.moreFor("левая панель"))
        assertEquals(listOf(CoachLayer.MORE_TOP), CoachLayer.moreTargets(listOf("верхняя панель, справа (на телефоне - в меню ⋮)", "левая панель", "верхняя панель (⋮)")))
        // все три кнопки «Ещё» зарегистрированы как цели
        assertTrue(kt("ui/shell/EditorShell.kt").contains("coachTarget(com.vibetoon.domain.tutorial.CoachLayer.MORE_TOP)"))
        assertTrue(kt("ui/timeline/TimelinePanel.kt").contains("coachTarget(com.vibetoon.domain.tutorial.CoachLayer.MORE_TIMELINE)"))
        assertTrue(kt("ui/shell/CleanDrawOverlay.kt").contains("coachTarget(com.vibetoon.domain.tutorial.CoachLayer.MORE_CLEAN)"))
    }

    @Test fun arrowPointsAtButtonFromScreenCenter() {
        // кнопка вверху справа: кончик под кнопкой, хвост ниже и левее
        val a = CoachLayer.arrowTo(1000f, 10f, 1044f, 54f, 1080f, 2000f, 120f, 16f, 1f)
        assertTrue(a[1] >= 54f && a[3] > a[1] && a[2] < a[0])
        // кнопка внизу по центру: кончик над кнопкой, хвост выше
        val b = CoachLayer.arrowTo(500f, 1900f, 560f, 1960f, 1080f, 2000f, 120f, 16f, 1f)
        assertTrue(b[1] <= 1900f && b[3] < b[1])
        assertEquals(b[0], b[2], 1e-3f)
        // пульс: при k = 0 стрелка дальше от кнопки, чем при k = 1
        val far = CoachLayer.arrowTo(500f, 1900f, 560f, 1960f, 1080f, 2000f, 120f, 16f, 0f)
        assertTrue(far[1] < b[1])
        val len = Math.hypot((a[2] - a[0]).toDouble(), (a[3] - a[1]).toDouble())
        assertEquals(120.0, len, 0.01)
    }

    @Test fun cleanTutorialOpensTheRightPanel() {
        assertEquals(CoachMenuTargets.CleanPanel.BRUSH, CoachMenuTargets.cleanPanelFor(listOf("clean:picker", "clean:picker:size")))
        assertEquals(CoachMenuTargets.CleanPanel.BRUSH, CoachMenuTargets.cleanPanelFor(listOf("clean:picker:reset")))
        for (t in listOf("clean:blend", "clean:alphalock", "clean:clip", "clean:addlayer"))
            assertEquals(t, CoachMenuTargets.CleanPanel.LAYERS, CoachMenuTargets.cleanPanelFor(listOf(t)))
        assertEquals(CoachMenuTargets.CleanPanel.TOOLS, CoachMenuTargets.cleanPanelFor(listOf("clean:swap", "clean:gradient")))
        assertNull(CoachMenuTargets.cleanPanelFor(listOf("clean:swap")))
        assertNull(CoachMenuTargets.cleanPanelFor(null))
        for (id in listOf("clean:blend", "clean:alphalock", "clean:clip", "clean:picker", "clean:picker:size", "clean:picker:reset", "clean:swap", "clean:gradient", "clean:more"))
            assertTrue(id, id in CoachMenuTargets.CLEAN_DRAW)
    }

    @Test fun drawingLessonDescribesNewFeaturesInEveryLanguage() {
        val tut = kt("ui/projects/TutorialsScreen.kt")
        for (s in listOf("Наложение, Alpha Lock и Clip", "Окно кистей", "Ластик и градиент")) assertTrue(s, s in tut)
        val zh = src("src/main/res/values-zh-rCN/strings.xml")
        for (s in listOf("混合模式、锁定透明度和剪贴蒙版", "画笔窗口", "橡皮擦和渐变", "画笔 ↔ 橡皮擦")) assertTrue(s, s in zh)
    }

    // ------------------------------------------------------------------ zh-CN

    @Test fun chineseIsASupportedLanguageWithRegionLocale() {
        assertTrue(AppLanguage.SUPPORTED.any { it.first == "zh" && it.second == "简体中文" })
        assertEquals("zh", AppLanguage.effective("", "zh"))
        assertEquals("zh", AppLanguage.effective(null, "zh"))
        assertEquals("zh", AppLanguage.effective("zh", "ru"))
        assertEquals("ar", AppLanguage.effective("", "de"))  // مرسام
        assertEquals("ru" to "", AppLanguage.localeParts("ru"))
        assertEquals("zh" to "CN", AppLanguage.localeParts("zh"))
        assertTrue(kt("ui/i18n/I18n.kt").contains("cfg.setLocale(localeFor(lang))"))
    }

    @Test fun chineseResourcesUseAnimationTerminology() {
        val en = res("values-en"); val zh = res("values-zh-rCN")
        assertEquals(en.keys, zh.keys)
        val terms = mapOf(
            "Onion skin" to "洋葱皮", "Keys" to "关键帧", "Frame-by-frame animation" to "逐帧动画", "Drawing layer" to "绘画图层",
            "Alpha lock" to "锁定透明度", "Clipping mask" to "剪贴蒙版", "Blend mode" to "混合模式", "Vector layer" to "矢量图层",
            "Stabilizer" to "防抖", "Tweening (key animation)" to "补间动画", "Color Picker" to "取色器"
        )
        for ((e, z) in terms) {
            val keys = en.filterValues { it == e }.keys
            assertTrue("нет EN «$e»", keys.isNotEmpty())
            for (k in keys) assertTrue("$k: «${zh[k]}» должно содержать $z", zh.getValue(k).contains(z))
        }
        // термины проходят через все строки: где в EN есть термин, в zh-CN - его китайский вариант
        for ((rx, z) in listOf(Regex("onion skin", RegexOption.IGNORE_CASE) to "洋葱皮", Regex("frame-by-frame", RegexOption.IGNORE_CASE) to "逐帧",
                Regex("vector layer", RegexOption.IGNORE_CASE) to "矢量图层", Regex("\\bwarp\\b", RegexOption.IGNORE_CASE) to "网格变形",
                Regex("drawing layer", RegexOption.IGNORE_CASE) to "绘画图层", Regex("clipping mask", RegexOption.IGNORE_CASE) to "剪贴蒙版"))
            for ((k, v) in en) if (rx.containsMatchIn(v)) assertTrue("$k: «${zh[k]}» без $z", zh.getValue(k).contains(z))
    }

    @Test fun chineseButtonLabelsAreNotWiderThanRussianOrEnglish() {
        val ru = res("values"); val en = res("values-en"); val zh = res("values-zh-rCN")
        // ширина строки в «em»: иероглиф ~1, латиница/кириллица ~0.56 (узкие знаки ~0.3)
        fun w(s: String) = s.sumOf { c ->
            when {
                Character.UnicodeScript.of(c.code) == Character.UnicodeScript.HAN || c in '\u3000'..'\u303F' || c in '\uFF00'..'\uFFEF' -> 1.0
                c in "il.,:;|!' " -> 0.3
                else -> 0.56
            }
        }
        // короткие подписи (кнопки, чипы, вкладки): китайская не шире самой длинной из RU/EN больше чем на 2.5 em
        val wide = ru.keys.filter { ru.getValue(it).length <= 24 }.filter { k -> w(zh.getValue(k)) > maxOf(w(ru.getValue(k)), w(en.getValue(k))) + 2.5 }
        assertTrue("слишком длинные zh-подписи: ${wide.map { zh[it] }}", wide.isEmpty())
        // подписи чипов Alpha/Clip в строке слоя - короткие
        val alpha = en.filterValues { it == "Alpha" }.keys.single(); val clip = en.filterValues { it == "Clip" }.keys
        assertTrue(zh.getValue(alpha).length <= 3)
        assertTrue(clip.any { zh.getValue(it) == "剪贴" })
    }

    @Test fun i18nGeneratorWritesChineseAndFailsOnMissingTranslations() {
        val gen = src("../tools/i18n/gen.py")
        assertTrue(gen.contains("values-zh-rCN"))
        assertTrue(gen.contains("sys.exit(1)"))
        assertTrue(src("../tools/i18n/pairs_zh.py").contains("ZH_BY_RU"))
    }
}
