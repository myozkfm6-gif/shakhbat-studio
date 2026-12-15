package com.vibetoon

import com.vibetoon.domain.anim.KeyTempo
import com.vibetoon.domain.input.LongPressPicker
import com.vibetoon.domain.paint.BrushExchange
import com.vibetoon.domain.paint.BrushGpu
import com.vibetoon.domain.paint.BrushLibrary
import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.paint.BrushPreset
import com.vibetoon.domain.paint.BrushPresets
import com.vibetoon.domain.paint.BrushType
import com.vibetoon.domain.paint.GrainKind
import com.vibetoon.domain.paint.GrainMath
import com.vibetoon.domain.paint.StrokeMode
import com.vibetoon.domain.raster.LayerCanvasCover
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.8.17: рисование за краем холста (как в ToonSquid), значки строки ключей и перенос «Растянуть/Сжать» в «Свойства» →
 * «Клип», пипетка долгим нажатием в полном рисовании, 11 новых кистей (Обводка без самопересечений и др.), «Недавние» и
 * группы кистей, урок 2D-контроллера на примере глаза и подсветка кнопок во всех уроках.
 */
class Release0817Test {

    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun kt(path: String) = file("src/main/java/com/vibetoon/$path").readText()
    private fun cpp(path: String) = file("src/main/cpp/$path").readText()
    private fun doc(path: String): String = (File("../docs/$path").takeIf { it.exists() } ?: File("docs/$path")).readText()
    private fun tools(path: String): String = (File("../tools/$path").takeIf { it.exists() } ?: File("tools/$path")).readText()

    // ================================================================ 5. новые кисти

    private val newIds = listOf("outline", "watercolor", "dry_marker", "gpen", "chalk", "gouache", "charcoal", "splatter", "crosshatch", "soft_glow", "ribbon")

    @Test fun elevenNewBrushesWithUniqueIdsAndTitles() {
        val added = BrushPresets.added0817
        assertEquals(11, added.size)
        assertEquals(newIds, added.map { it.id })
        val all = BrushPresets.all()
        assertEquals("id не повторяются", all.size, all.map { it.id }.toSet().size)
        assertEquals("имена не повторяются", all.size, all.map { it.title }.toSet().size)
        for (p in added) {
            assertEquals(p.id, p.params.presetId)
            assertTrue(p.id, p.params.mode != StrokeMode.ERASE)
        }
        // меню кистей и восстановление активной кисти видят новые пресеты, прежний список встроенных не меняется
        assertEquals(BrushPresets.brushes + added + BrushPresets.added0818, BrushPresets.allBrushes())   // 0.8.18: + хайлайтер
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("BrushPresets.allBrushes()"))
    }

    @Test fun eachNewBrushHasItsCharacter() {
        fun p(id: String) = BrushPresets.added0817.first { it.id == id }.params
        assertEquals(BrushType.OUTLINE, p("outline").ext.type)
        assertEquals(BrushType.WATERCOLOR, p("watercolor").ext.type)
        assertTrue(p("watercolor").grain != GrainKind.NONE)
        assertTrue("сухой маркер - сплюснутый штамп", p("dry_marker").roundness < 0.6f)
        assertTrue(p("dry_marker").grain != GrainKind.NONE)
        assertTrue("G-Pen сужается к концам", p("gpen").ext.startThickness < 1f && p("gpen").ext.endThickness < 1f)
        assertTrue(p("chalk").grain != GrainKind.NONE)
        assertTrue(p("charcoal").grain != GrainKind.NONE)
        assertTrue("брызги - разброс", p("splatter").ext.jitterVertical > 0f && p("splatter").ext.jitterSize > 0f)
        assertEquals(GrainKind.CROSSHATCH, p("crosshatch").grain)
        assertTrue("мягкое свечение - мягкий край", p("soft_glow").hardness <= 0.1f)
        assertTrue("лента - плоское перо", p("ribbon").roundness < 0.3f)
    }

    @Test fun outlinePacksForGpuAndEraserFallsBack() {
        val outline = BrushPresets.added0817.first { it.id == "outline" }.params
        val g = BrushGpu.pack(outline, emptyMap())
        assertNotNull("обводке нужен свой проход - pack не null", g)
        assertEquals(BrushType.OUTLINE.gl.toFloat(), g!!.ext[BrushGpu.TYPE], 0f)
        assertEquals(3f, g.ext[BrushGpu.TYPE], 0f)
        assertEquals(BrushGpu.DEFAULT_OUTLINE_RING, g.ext[BrushGpu.OUTLINE_RING], 0f)
        assertEquals(BrushGpu.DEFAULT_OUTLINE_DARK, g.ext[BrushGpu.OUTLINE_DARK], 0f)
        assertTrue(BrushGpu.OUTLINE_DARK < BrushGpu.COUNT)
        // ластик с типом «Обводка» стирает обычным штампом
        val eraser = outline.copy(mode = StrokeMode.ERASE)
        val ge = BrushGpu.pack(eraser, emptyMap())
        assertTrue(ge == null || ge.ext[BrushGpu.TYPE] == BrushType.MONO.gl.toFloat())
    }

    @Test fun outlineNativeHasNoSelfOverlapLines() {
        val policy = cpp("render/BrushExtPolicy.h")
        assertTrue(policy.contains("kOutlineRing"))
        assertTrue(policy.contains("kOutlineDark"))
        assertTrue(policy.contains("outlineUsesMax"))
        assertTrue(policy.contains("outlinePixel"))
        val paint = cpp("render/Paint.cpp")
        // штампы - конусы расстояния, объединение через GL_MAX: перекрытие мазка самим собой не даёт внутренних линий
        assertTrue(paint.contains("kOutlineFrag"))
        assertTrue(paint.contains("outlineUsesMax"))
        assertTrue(paint.contains("useOutline("))
        val test = file("src/test/cpp/BrushExtPolicyTest.cpp").readText()
        assertTrue("нативный тест круга одним мазком", test.contains("outlinePixel") && test.contains("400"))
        val ci = (File("../.github/workflows/android-build.yml").takeIf { it.exists() } ?: File(".github/workflows/android-build.yml")).readText()
        assertTrue(ci.contains("BrushExtPolicyTest"))
    }

    @Test fun crosshatchGrainIsSeamlessAndBalanced() {
        val n = GrainMath.SIZE
        val t = GrainMath.generate(GrainKind.CROSSHATCH)
        assertEquals(n * n, t.size)
        // бесшовно: первая строка продолжает последнюю, первый столбец - последний (период 8 делит 256)
        fun at(x: Int, y: Int) = t[Math.floorMod(y, n) * n + Math.floorMod(x, n)].toInt() and 0xFF
        for (i in 0 until n) {
            assertEquals("шов по Y", at(i, n - 1), at(i, 7))
            assertEquals("шов по X", at(n - 1, i), at(7, i))
            assertEquals("период 8 по X", at(i, 5), at(i + 8, 5))
        }
        val cov = GrainMath.coverage(t)
        assertTrue("штриховка, а не заливка: $cov", cov in 0.2f..0.8f)
        assertEquals(255, GrainMath.max(t))
        assertEquals(7, GrainKind.CROSSHATCH.ordinal)   // 0.8.18: после неё - волокна и мел; номер для GPU не сдвигается
    }

    // ================================================================ 5. «Недавние» и группы кистей

    private fun preset(id: String, title: String = id) = BrushPreset(id, title, BrushParams(presetId = id))

    @Test fun recentBrushesAreUniqueOrderedAndLimited() {
        var r = emptyList<String>()
        for (id in listOf("pen", "marker", "pen", "ink")) r = BrushLibrary.pushRecent(r, id)
        assertEquals(listOf("ink", "pen", "marker"), r)
        for (i in 0 until 20) r = BrushLibrary.pushRecent(r, "b$i")
        assertEquals(BrushLibrary.MAX_RECENT, r.size)
        assertEquals("b19", r.first())
        assertEquals(r, BrushLibrary.decodeRecent(BrushLibrary.encodeRecent(r)))
        assertEquals(emptyList<String>(), BrushLibrary.decodeRecent("not json"))
        assertEquals(emptyList<String>(), BrushLibrary.decodeRecent(null))
        // удалённая кисть пропадает из «Недавних», порядок сохраняется
        val presets = listOf(preset("pen"), preset("ink"))
        assertEquals(listOf("ink", "pen"), BrushLibrary.recentIn(listOf("gone", "ink", "pen"), presets).map { it.id })
    }

    @Test fun brushMenuShowsRecentSectionThenAll() {
        val presets = listOf(preset("pen"), preset("ink"), preset("chalk"))
        val rows = BrushLibrary.menu(presets, listOf("chalk"), BrushLibrary.Groups(), BrushLibrary.ALL)
        assertEquals(BrushLibrary.RECENT, rows[0].header)
        assertEquals("chalk", rows[1].preset?.id)
        assertEquals(BrushLibrary.ALL_BRUSHES, rows[2].header)
        assertEquals(listOf("pen", "ink", "chalk"), rows.drop(3).map { it.preset?.id })
        assertEquals("ключи строк уникальны (LazyColumn)", rows.size, rows.map { it.key }.toSet().size)
        // без недавних - просто список
        assertEquals(3, BrushLibrary.menu(presets, emptyList(), BrushLibrary.Groups(), BrushLibrary.ALL).size)
    }

    @Test fun brushGroupsCreateRenameAssignDelete() {
        var g = BrushLibrary.Groups()
        val (g1, a) = BrushLibrary.addGroup(g)!!
        val (g2, b) = BrushLibrary.addGroup(g1, "  Лайн  ")!!
        g = g2
        assertEquals("Группа 1", a.name)
        assertEquals("Лайн", b.name)
        assertTrue(a.id != b.id)
        g = BrushLibrary.assign(g, "pen", b.id)
        g = BrushLibrary.assign(g, "ink", b.id)
        g = BrushLibrary.assign(g, "chalk", a.id)
        g = BrushLibrary.assign(g, "x", "missing")   // несуществующая группа - без изменений
        assertNull(g.assign["x"])
        assertEquals(2, g.count(b.id))
        assertEquals(b, g.groupOf("pen"))
        val presets = listOf(preset("pen"), preset("ink"), preset("chalk"))
        assertEquals(listOf("pen", "ink"), BrushLibrary.menu(presets, listOf("chalk"), g, b.id).mapNotNull { it.preset?.id })
        assertEquals(listOf("pen", "ink"), BrushLibrary.inGroup(presets, g, b.id).map { it.id })
        g = BrushLibrary.rename(g, b.id, "Линии")
        assertEquals("Линии", g.groups.first { it.id == b.id }.name)
        g = BrushLibrary.rename(g, b.id, "   ")   // пустое имя - прежнее
        assertEquals("Линии", g.groups.first { it.id == b.id }.name)
        // кисть - не больше чем в одной группе
        g = BrushLibrary.assign(g, "pen", a.id)
        assertEquals(a.id, g.assign["pen"])
        assertEquals(g, BrushLibrary.decodeGroups(BrushLibrary.encodeGroups(g)))
        // удаление группы: кисти остаются, назначения снимаются
        g = BrushLibrary.removeGroup(g, a.id)
        assertNull(g.assign["pen"]); assertNull(g.assign["chalk"])
        assertEquals("ink" to b.id, g.assign.entries.single().toPair())
        // пустая группа - подсказка вместо пустого списка
        val (g3, empty) = BrushLibrary.addGroup(g)!!
        assertEquals(BrushLibrary.EMPTY_GROUP, BrushLibrary.menu(presets, emptyList(), g3, empty.id).single().header)
        assertEquals(BrushLibrary.Groups(), BrushLibrary.decodeGroups("{broken"))
        assertEquals(mapOf("ink" to b.id), BrushLibrary.prune(g, setOf("ink")).assign)
    }

    @Test fun brushGroupsAreLimitedForHundredsOfBrushes() {
        var g = BrushLibrary.Groups()
        repeat(BrushLibrary.MAX_GROUPS) { g = BrushLibrary.addGroup(g)!!.first }
        assertNull(BrushLibrary.addGroup(g))
        assertEquals(BrushLibrary.MAX_GROUPS, g.groups.map { it.name }.toSet().size)
        // 300 кистей распределяются по группам без потерь
        val presets = (0 until 300).map { preset("custom_$it") }
        for ((i, p) in presets.withIndex()) g = BrushLibrary.assign(g, p.id, g.groups[i % 10].id)
        assertEquals(300, g.groups.take(10).sumOf { BrushLibrary.inGroup(presets, g, it.id).size })
    }

    @Test fun customBrushNamesNoLongerRepeat() {
        // было: «Своя кисть 1» дважды после удаления первой кисти (имя считалось по количеству кистей)
        val p = BrushParams()
        val list = listOf(preset("custom_2", "Своя кисть 2"))
        assertEquals("Своя кисть 3", BrushExchange.suggestName(p, list))
        val list2 = listOf(preset("custom_1", "Своя кисть 1"), preset("custom_3", "Custom brush 2"))
        assertEquals("Своя кисть 3", BrushExchange.suggestName(p, list2))
        // старые повторы исправляются при загрузке: вторая копия получает свободный номер
        val fixed = BrushLibrary.uniqueTitles(listOf(preset("custom_a", "Своя кисть 1"), preset("custom_b", "Своя кисть 1"), preset("custom_c", "Своя кисть 3")))
        assertEquals(3, fixed.map { it.title.lowercase() }.toSet().size)
        assertEquals("Своя кисть 1", fixed[0].title)
        val named = BrushLibrary.uniqueTitles(listOf(preset("a", "Лайн"), preset("b", "Лайн")))
        assertEquals(listOf("Лайн", "Лайн (2)"), named.map { it.title })
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("BrushLibrary.uniqueTitles(list)"))
    }

    @Test fun brushMenusWireRecentAndGroups() {
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("noteBrushUsed(p.id)"))
        assertTrue(vm.contains("fun addBrushGroup("))
        assertTrue(vm.contains("fun renameBrushGroup("))
        assertTrue(vm.contains("fun assignBrushGroup("))
        assertTrue("группы из резервной копии", vm.contains("BrushLibrary.PREF_GROUPS"))
        for (f in listOf("ui/shell/EditorShell.kt", "ui/shell/CleanBrushPicker.kt")) {
            val s = kt(f)
            assertTrue(f, s.contains("BrushLibrary.menu("))
            assertTrue(f, s.contains("BrushGroupChips("))
            assertTrue(f, s.contains("BrushGroupButton(vm, pr.id)"))
            assertTrue(f, s.contains("BrushSectionHeader("))
        }
        val ui = kt("ui/shell/BrushLibraryUi.kt")
        assertTrue("переименование - долгим нажатием", ui.contains("onLongClick = onLong"))
        assertTrue(ui.contains("vm.renameBrushGroup("))
        assertTrue(ui.contains("vm.assignBrushGroup(brushId, g.id)"))
        // группы и недавние - не проект: в .tsproj их нет
        assertFalse(kt("domain/project/ProjectJson.kt").contains("brush_groups"))
    }

    // ================================================================ 2. рисование за краем холста

    private val square = floatArrayOf(0f, 0f, 100f, 0f, 100f, 100f, 0f, 100f)

    @Test fun overscanRegionAndBlankPad() {
        val o = LayerCanvasCover.overscanRegion(1000, 800)
        assertEquals(-250.0, o[0], 1e-9); assertEquals(-200.0, o[1], 1e-9)
        assertEquals(1250.0, o[2], 1e-9); assertEquals(1000.0, o[3], 1e-9)
        val pad = LayerCanvasCover.blankPad(1000, 800)
        assertEquals(pad.left, pad.right); assertEquals(pad.top, pad.bottom)
        assertEquals(250, pad.left); assertEquals(200, pad.top)
        // пределы 2048 по стороне и 4 Мп по площади
        val big = LayerCanvasCover.blankPad(1920, 1080)
        assertTrue(big.width(1920) <= LayerCanvasCover.MAX_SIDE)
        assertTrue(big.width(1920).toLong() * big.height(1080) <= LayerCanvasCover.MAX_PIXELS)
        assertTrue(LayerCanvasCover.blankPad(2048, 2048).isZero)
        assertTrue(LayerCanvasCover.blankPad(0, 10).isZero)
    }

    @Test fun planRegionGrowsTextureBeyondCanvas() {
        // слой 100x100 ровно на холсте 100x100: холст покрыт, но область с полем - нет
        assertNull(LayerCanvasCover.plan(square, 100, 100, 100, 100))
        val o = LayerCanvasCover.overscanRegion(100, 100)
        val pad = LayerCanvasCover.planRegion(square, 100, 100, o[0], o[1], o[2], o[3])!!
        assertTrue(pad.left >= 25 && pad.top >= 25 && pad.right >= 25 && pad.bottom >= 25)
        assertTrue(LayerCanvasCover.worthGrowing(pad))
        // уже с полем - расширять нечего
        val grown = floatArrayOf(-30f, -30f, 130f, -30f, 130f, 130f, -30f, 130f)
        assertNull(LayerCanvasCover.planRegion(grown, 160, 160, o[0], o[1], o[2], o[3]))
        // вырожденная область
        assertNull(LayerCanvasCover.planRegion(square, 100, 100, 10.0, 10.0, 10.0, 20.0))
        // предел стороны
        val capped = LayerCanvasCover.planRegion(square, 100, 100, -10000.0, 0.0, 100.0, 100.0, maxSide = 300)!!
        assertTrue(capped.width(100) <= 300)
    }

    @Test fun coversAndEdgeZoneDecideWhenToGrow() {
        assertTrue(LayerCanvasCover.covers(square, 100, 100, 50f, 50f))
        assertFalse(LayerCanvasCover.covers(square, 100, 100, 120f, 50f))
        assertFalse("запас кисти выходит за край", LayerCanvasCover.covers(square, 100, 100, 95f, 50f, 10f))
        assertTrue("вырожденный слой - расширять нечего", LayerCanvasCover.covers(FloatArray(8), 100, 100, 500f, 500f))
        assertTrue(LayerCanvasCover.nearEdge(5f, 500f, 1000, 1000))
        assertTrue(LayerCanvasCover.nearEdge(-50f, 500f, 1000, 1000))
        assertTrue(LayerCanvasCover.nearEdge(500f, 990f, 1000, 1000))
        assertFalse("середина холста - без расширения", LayerCanvasCover.nearEdge(500f, 500f, 1000, 1000))
        assertFalse(LayerCanvasCover.worthGrowing(LayerCanvasCover.Pad(3, 0, 2, 0)))
    }

    @Test fun outsideCanvasIsWiredThroughUndoablePaths() {
        val vm = kt("ui/MainViewModel.kt")
        val grow = vm.substring(vm.indexOf("private fun startLayerGrow("), vm.indexOf("private fun outsideReachRadius("))
        assertTrue(grow.contains("LayerCanvasCover.plan("))
        assertTrue(grow.contains("cover.overscanRegion(canvasW, canvasH)"))
        assertTrue(grow.contains("cover.nearEdge("))
        assertTrue("ластику расширение не нужно", grow.contains("StrokeMode.ERASE) return false"))
        // расширение идёт тем же путём, что и в 0.3.9: шаг истории и запись в проект
        assertTrue(grow.contains("growPlainLayer(") && grow.contains("growCellLayer("))
        assertTrue(vm.contains("checkpoint(\"grow-layer\", force = true)"))
        assertTrue(vm.contains("LayerCanvasCover.blankPad(cw, ch)"))
    }

    // ================================================================ 3. значки и «Растянуть/Сжать»

    @Test fun keyRowUsesNewIconsAndTempoMovedToClip() {
        val tl = kt("ui/timeline/TimelinePanel.kt")
        assertTrue(tl.contains("TlIcon(com.vibetoon.ui.VtIcons.Reverse, \"Реверс\""))
        assertTrue(tl.contains("TlIcon(com.vibetoon.ui.VtIcons.Duplicate, \"Дублировать\""))
        assertTrue(tl.contains("TlIcon(com.vibetoon.ui.VtIcons.Trash, \"Удалить ключи\""))
        assertTrue(tl.contains("com.vibetoon.ui.VtIcons.SharedCurve"))
        assertFalse("«Растянуть ×2» ушла со строки ключей", tl.contains("Text(\"Растянуть ×2\""))
        assertFalse(tl.contains("Text(\"Сжать ÷2\""))
        // Копировать / Вырезать / Вставить - без изменений
        for (t in listOf("Копировать", "Вырезать", "Вставить")) assertTrue(t, tl.contains("Text(\"$t\", fontSize = 12.sp"))
        val insp = kt("ui/inspector/InspectorPanel.kt")
        assertTrue(insp.contains("KeyTempoControl(vm, enabled)"))
        assertTrue(insp.contains("coachTarget(\"props:tempo\")"))
        assertTrue(insp.contains("KeyTempo.STRETCH") && insp.contains("KeyTempo.COMPRESS"))
        assertEquals(2f, KeyTempo.STRETCH, 0f)
        assertEquals(0.5f, KeyTempo.COMPRESS, 0f)
        assertFalse(KeyTempo.canStretch(1)); assertTrue(KeyTempo.canStretch(2))
        val icons = kt("ui/VtIcons.kt")
        for (n in listOf("Reverse", "Duplicate", "Trash", "SharedCurve")) assertTrue(n, icons.contains("val $n"))
    }

    // ================================================================ 4. пипетка долгим нажатием

    @Test fun longPressPickerWorksWithPaintTools() {
        assertTrue("кисть и ластик", LongPressPicker.toolAllows(paintTool = true, draggingGuide = false, rasterTool = false))
        assertTrue("трансформация", LongPressPicker.toolAllows(paintTool = false, draggingGuide = false, rasterTool = false))
        assertFalse("тянется линейка", LongPressPicker.toolAllows(paintTool = true, draggingGuide = true, rasterTool = false))
        assertFalse("выделение/деформация", LongPressPicker.toolAllows(paintTool = false, draggingGuide = false, rasterTool = true))
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("LongPressPicker.toolAllows("))
        val screen = kt("ui/MainScreen.kt")
        assertTrue("цикл рисования отдаёт касание пипетке", screen.contains("vm.isCanvasLongPressClaimed()"))
    }

    // ================================================================ 6. урок 2D-контроллера и подсветка

    @Test fun eyeLessonForTwoDController() {
        val t = kt("ui/projects/TutorialsScreen.kt")
        val i = t.indexOf("\"2D-контроллер: живой глаз\"")
        assertTrue(i > 0)
        val lesson = t.substring(i, t.indexOf("Tutorial(", i))
        for (w in listOf("белок", "радужк", "нижнее веко", "верхнее веко", "Авто-сетка", "ADD KEY", "моргани", "взгляд",
            "Попробуйте прямо здесь в приложении", "наложите на каждый слой Mesh"))
            assertTrue(w, lesson.contains(w))
        for (id in listOf("pad:open", "pad:menu", "pad:area", "pad:addkey", "pad:keyframe")) assertTrue(id, lesson.contains("coach = \"$id\""))
        val overlay = kt("ui/ParamPadOverlay.kt")
        for (id in listOf("pad:menu", "pad:area", "pad:addkey", "pad:keyframe")) assertTrue(id, overlay.contains("coachTarget(\"$id\")"))
        assertTrue(kt("ui/shell/EditorShell.kt").contains("coachTarget(\"pad:open\")"))
    }

    @Test fun lessonsReferToCurrentIcons() {
        val t = kt("ui/projects/TutorialsScreen.kt")
        assertTrue(t.contains("UiButton(com.vibetoon.ui.VtIcons.Reverse, \"Реверс\""))
        assertTrue(t.contains("UiButton(com.vibetoon.ui.VtIcons.Duplicate, \"Дублировать\""))
        assertTrue(t.contains("UiButton(com.vibetoon.ui.VtIcons.Trash, \"Удалить ключи\""))
        assertTrue(t.contains("UiButton(com.vibetoon.ui.VtIcons.SharedCurve, \"Общая кривая\""))
        assertTrue("темп - в «Свойства» → «Клип»", t.contains("coach = \"props:tempo\""))
        assertFalse("старый текст про «Растянуть ×2» в строке действий", t.contains("«Удалить», «Растянуть ×2», «Реверс», общая кривая"))
    }

    // ================================================================ 7. переводы и документы

    @Test fun translationsCoverNewStrings() {
        val zh = tools("i18n/pairs_zh.py"); val ja = tools("i18n/pairs_ja.py"); val ru = tools("i18n/pairs2.py")
        for (s in listOf("Recently used", "New brush group", "Rename group", "Cross-Hatching", "Dry Marker", "Soft Glow", "2D controller: a living eye", "Tempo of selected keys")) {
            assertTrue(s, zh.contains("\n$s|"))
            assertTrue(s, ja.contains("\n$s|"))
        }
        for (s in listOf("Недавние|", "Перекрёстная штриховка|", "Обводка: внутри цвет кисти")) assertTrue(s, ru.contains(s))
    }

    @Test fun docsAndVersion() {
        for (d in listOf("CHANGELOG_RU.md", "RELEASE_NOTES_RU.md", "SPRINT_SETTINGS_RU.md")) assertTrue(d, doc(d).contains("0.8.17"))
        assertTrue(doc("testing/TESTING_GUIDE_RU.md").contains("## 152. 0.8.17"))
        val gradle = file("build.gradle.kts").readText()
        assertTrue(Regex("versionName = \"0\\.8\\.(1[7-9]|[2-9]\\d)\"").containsMatchIn(gradle))   // 0.8.17 и новее
        assertTrue(Regex("versionCode\\s*=\\s*(9[7-9]|1\\d\\d)").containsMatchIn(gradle))
    }
}
