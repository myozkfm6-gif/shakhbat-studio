package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.Effect
import com.vibetoon.domain.anim.EffectMath
import com.vibetoon.domain.anim.EffectTracks
import com.vibetoon.domain.project.EffectScope
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.FramePick
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.5.9 (дополнение): «Выбрать все кадры» и эффект на выделенных кадрах покадрового слоя.
 *  1) Выделено больше двух рисунков - кнопка «Выбрать все кадры» выделяет все рисунки слоя ([FramePick]); выделение
 *     остаётся на тех же рисунках после сдвига, удаления, копирования и Undo/Redo, смена инструмента его не сбрасывает.
 *  2) Эффект (например, Line Boil) применяется ко всем выделенным кадрам одной правкой ([EffectScope]): привязка - к
 *     файлам рисунков, невыделенные соседние рисунки рисуются без эффекта, одна запись Undo.
 */
class Release059FramesFxTest {
    private val a = "assets/a.png"
    private val b = "assets/b.png"
    private val c = "assets/c.png"
    private val d = "assets/d.png"
    private val e = "assets/e.png"
    /** Покадровый слой: A 0-1, B 2-3, C 4-5, D 6-7, E с 8. */
    private val cells = listOf(FrameCell(0, a), FrameCell(2, b), FrameCell(4, c), FrameCell(6, d), FrameCell(8, e))
    private val boil = EffectMath.create(EffectMath.LINE_BOIL)!!
    private val blur = EffectMath.create(EffectMath.BLUR)!!
    private val glow = EffectMath.create(EffectMath.GLOW)!!

    // ================================================================ 1. «Выбрать все кадры»

    @Test fun selectAllIsOfferedOnlyForMoreThanTwoPickedFrames() {
        assertFalse(FramePick.offerSelectAll(0, 5))
        assertFalse(FramePick.offerSelectAll(1, 5))
        assertFalse("2 рисунка - ещё нет", FramePick.offerSelectAll(2, 5))
        assertTrue(FramePick.offerSelectAll(3, 5))
        assertTrue(FramePick.offerSelectAll(4, 5))
        assertFalse("уже выделены все", FramePick.offerSelectAll(5, 5))
    }

    @Test fun selectAllPicksEveryDrawingOfTheLayer() {
        assertEquals(setOf(0, 2, 4, 6, 8), FramePick.all(cells))
        assertEquals(listOf(0, 2, 4, 6, 8), FramePick.all(cells.reversed()).toList())
        assertTrue(FramePick.all(emptyList()).isEmpty())
    }

    @Test fun pickAfterUndoKeepsOnlyExistingDrawings() {
        val pick = 1000 to setOf(0, 4, 8)
        assertSame("все рисунки на месте - тот же объект", pick, FramePick.pruned(pick, { cells }))
        val fewer = cells.filter { it.start != 4 }
        assertEquals(1000 to setOf(0, 8), FramePick.pruned(pick, { fewer }))
        assertNull(FramePick.pruned(1000 to setOf(4), { fewer }))
        assertNull("слой исчез", FramePick.pruned(pick, { null }))
        assertNull(FramePick.pruned(null, { cells }))
    }

    @Test fun pickFollowsDrawingsWhenTheyShift() {
        // удалён рисунок B (2-3): C, D, E сдвинулись на 2 кадра влево - рамка остаётся на C и E
        val after = listOf(FrameCell(0, a), FrameCell(2, c), FrameCell(4, d), FrameCell(6, e))
        assertEquals(setOf(2, 6), FramePick.followed(setOf(4, 8), cells, after))
        // удалён выделенный рисунок - он просто выпадает из выделения
        assertEquals(setOf(0), FramePick.followed(setOf(0, 2), cells, after))
        // «+» соседнего рисунка: A длиннее на 1 - всё сдвинулось вправо
        val longer = cells.map { if (it.start == 0) it else it.copy(start = it.start + 1) }
        assertEquals(setOf(3, 7), FramePick.followed(setOf(2, 6), cells, longer))
        // без изменений - тот же набор (без копий)
        val same = setOf(0, 4)
        assertSame(same, FramePick.followed(same, cells, cells))
    }

    @Test fun pickFollowsRenamedAndRepeatedDrawings() {
        val renamed = cells.map { if (it.file == c) it.copy(file = "assets/c2.png") else it }
        assertEquals(setOf(4), FramePick.followed(setOf(4), cells, renamed, mapOf(c to "assets/c2.png")))
        // один файл дважды на слое: выделен второй повтор - после вставки в начало выделен тот же второй повтор
        val rep = listOf(FrameCell(0, a), FrameCell(2, b), FrameCell(4, a))
        val shifted = listOf(FrameCell(0, d), FrameCell(1, a), FrameCell(3, b), FrameCell(5, a))
        assertEquals(setOf(5), FramePick.followed(setOf(4), rep, shifted))
    }

    // ================================================================ 2. Эффект на выделенных кадрах

    @Test fun lineBoilOnPickedFramesLeavesNeighboursClean() {
        val files = EffectScope.forPicked(cells, setOf(2, 4, 6))
        assertEquals(setOf(b, c, d), files)
        val fx = listOf(EffectScope.scoped(boil, files))
        for (f in 0..10) {
            val on = EffectScope.at(fx, cells, f)
            assertEquals("кадр $f", f in 2..7, on.isNotEmpty())
        }
    }

    @Test fun pickingAllFramesMeansTheWholeLayer() {
        assertNull("все рисунки - эффект на всём слое (и на будущих рисунках)", EffectScope.forPicked(cells, setOf(0, 2, 4, 6, 8)))
        assertNull(EffectScope.forPicked(cells, emptySet()))
        assertNull("начала, которых нет", EffectScope.forPicked(cells, setOf(1, 3)))
        assertSame(boil, EffectScope.scoped(boil, null))
    }

    @Test fun singleFrameAndGroupWithOneAndSeveralEffects() {
        val one = EffectScope.scoped(boil, EffectScope.forPicked(cells, setOf(4)))   // один кадр
        val group = EffectScope.scoped(blur, EffectScope.forPicked(cells, setOf(2, 4, 6)))   // группа
        val all = glow   // на всём слое
        val fx = listOf(one, group, all)
        assertEquals(listOf(all), EffectScope.at(fx, cells, 0))
        assertEquals(listOf(group, all), EffectScope.at(fx, cells, 2))
        assertEquals("порядок цепочки сохраняется", listOf(one, group, all), EffectScope.at(fx, cells, 5))
        assertEquals(listOf(group, all), EffectScope.at(fx, cells, 7))
        assertEquals(listOf(all), EffectScope.at(fx, cells, 9))
        // два эффекта на одном кадре
        val two = listOf(EffectScope.scoped(boil, setOf(c)), EffectScope.scoped(blur, setOf(c)))
        assertEquals(2, EffectScope.at(two, cells, 4).size)
        assertTrue(EffectScope.at(two, cells, 3).isEmpty())
    }

    @Test fun noScopedEffectsMeansNoCopiesOnPlay() {
        val fx = listOf(boil, blur)
        assertSame(fx, EffectScope.at(fx, cells, 3))
        assertSame(fx, EffectScope.at(fx, null, 3))
        val map = mapOf(1000 to fx, 7 to listOf(glow))
        assertFalse(EffectScope.any(map))
        assertSame("без наборов - та же карта", map, EffectScope.active(map, 3) { cells })
        // параметры без ключей - тот же список (раньше копия каждого эффекта на каждом кадре Play)
        assertSame(fx, EffectTracks.at(3, fx, Animation(), 5f))
    }

    @Test fun activeTouchesOnlyScopedLayers() {
        val plain = listOf(glow)
        val scoped = listOf(EffectScope.scoped(boil, setOf(b)))
        val map = mapOf(7 to plain, 1000 to scoped)
        val at0 = EffectScope.active(map, 0) { id -> if (id == 1000) cells else null }
        assertSame(plain, at0[7])
        assertTrue(at0[1000]!!.isEmpty())
        val at2 = EffectScope.active(map, 2) { id -> if (id == 1000) cells else null }
        assertSame("эффект действует - та же карта", map, at2)
    }

    @Test fun effectCountShowsTheScope() {
        assertEquals(-1, EffectScope.count(boil, cells))
        assertEquals(2, EffectScope.count(EffectScope.scoped(boil, setOf(b, d)), cells))
        assertEquals("удалённый рисунок не считается", 1, EffectScope.count(EffectScope.scoped(boil, setOf(b, "assets/gone.png")), cells))
    }

    @Test fun scopeFollowsDuplicatedPastedAndRenamedDrawings() {
        val fx = listOf(EffectScope.scoped(boil, setOf(b)), blur)
        // «Дубль кадра» / вставка: копия рисунка B - тоже с эффектом, B остаётся
        val dup = EffectScope.follow(fx, mapOf(b to listOf("assets/b_2.png")), keepOld = true)
        assertEquals(setOf(b, "assets/b_2.png"), dup[0].cells)
        assertSame(blur, dup[1])
        // рисунок переписан в новый файл - набор заменяется
        val ren = EffectScope.follow(fx, mapOf(b to listOf("assets/b_new.png")), keepOld = false)
        assertEquals(setOf("assets/b_new.png"), ren[0].cells)
        // рисунок вне набора - тот же список
        assertEquals(fx, EffectScope.follow(fx, mapOf(c to listOf("assets/c_2.png")), keepOld = true))
        assertSame(fx, EffectScope.follow(fx, emptyMap(), keepOld = true))
    }

    @Test fun duplicatedLayerGetsTheScopeOnItsOwnDrawings() {
        val copy = cells.map { it.copy(file = it.file.replace(".png", "_c.png")) }
        val fx = listOf(EffectScope.scoped(boil, setOf(b, d)), glow)
        val out = EffectScope.cloned(fx, cells, copy, 0)
        assertEquals(setOf("assets/b_c.png", "assets/d_c.png"), out[0].cells)
        assertSame(glow, out[1])
        // копия без кадров (только видимый рисунок): эффект - если этот рисунок был в наборе
        assertEquals(listOf(boil.copy(cells = null), glow), EffectScope.cloned(fx, cells, emptyList(), 2))
        assertEquals(listOf(glow), EffectScope.cloned(fx, cells, emptyList(), 0))
    }

    @Test fun scopeSurvivesSaveAndLoad() {
        val p = ProjectData(ProjectMeta("p", "t", 100, 100), fx = mapOf(1000 to listOf(EffectScope.scoped(boil, setOf(b, d)), glow)))
        val back = ProjectJson.decode(ProjectJson.encode(p)).getOrThrow()
        val l = back.fx[1000]
        assertNotNull(l)
        assertEquals(setOf(b, d), l!![0].cells)
        assertNull("эффект на всём слое", l[1].cells)
        assertEquals(EffectMath.LINE_BOIL, l[0].type)
        // старый проект без «cells» - эффекты на всём слое, как раньше
        val old = ProjectJson.decode(ProjectJson.encode(p.copy(fx = mapOf(1000 to listOf(boil))))).getOrThrow()
        assertNull(old.fx[1000]!![0].cells)
        assertFalse(ProjectJson.encode(p.copy(fx = mapOf(1000 to listOf(boil)))).contains("\"cells\""))
    }

    @Test fun effectModelDefaultsToTheWholeLayer() {
        assertNull(Effect(EffectMath.BLUR, List(8) { 0f }).cells)
        assertNull(boil.cells)
    }

    // ================================================================ связка в приложении

    @Test fun batchApplyIsOneUndoStep() {
        val vm = kt("ui/MainViewModel.kt")
        val apply = body(vm, "fun applyEffectToPickedFrames(")
        assertTrue(apply.contains("EffectScope.forPicked(cells, picked)"))
        assertTrue("одна запись Undo", apply.contains("editFx(\"fx-cells\", force = true)"))
        assertTrue(body(vm, "fun applyEffectToAllFrames(").contains("editFx(\"fx-cells\", force = true)"))
        assertTrue("новый эффект - на выделенные кадры", body(vm, "fun addEffect(type: Int)").contains("EffectScope.forPicked("))
    }

    @Test fun pickSurvivesEditsUndoAndToolSwitches() {
        val vm = kt("ui/MainViewModel.kt")
        val commit = body(vm, "private fun commitCells(")
        assertTrue(commit.contains("followPick("))
        assertTrue(commit.contains("followFxCells("))
        assertTrue(body(vm, "private fun commitCellEdit(").contains("followPick("))
        val restore = body(vm, "private fun restore(snap: Snapshot)")
        assertTrue(restore.contains("FramePick.followed("))
        assertTrue(restore.contains("FramePick.pruned("))
        val all = body(vm, "fun pickAllCells()")
        assertTrue(all.contains("FramePick.all("))
        assertFalse("выделение не пишется в историю", all.contains("checkpoint("))
        for (tool in listOf("fun setWarpTool(", "fun setPerspTool(", "fun setLiquifyTool(", "fun setPaintTool(", "fun setRasterTool(", "fun setMeshTool(")) {
            val b = body(vm, tool)
            assertFalse(tool, b.contains("_cellPick") || b.contains("clearCellPick"))
        }
        // копирование рисунков и дубль группы - эффекты идут за копиями
        assertTrue(body(vm, "fun duplicateFrame()").contains("followFxCells("))
        assertTrue(body(vm, "fun pasteFrames()").contains("followFxCells("))
    }

    @Test fun canvasAndExportFilterEffectsByDrawing() {
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("EffectScope.active(fxOn(), frame, ::cellsOf)"))   // 0.7.4: без выключенных «глазиком»
        assertTrue("экспорт", vm.contains("EffectScope.active(fxl, pf) { lid -> cellsExp[lid] }"))
        assertTrue("копия слоя", vm.contains("EffectScope.cloned(effects0, item.cells, copy.cells, _frame.value)"))
        // 0.5.9: сетка на рисунке не сломана
        assertTrue(vm.contains("MeshScope.active(ml, mcExp, pf) { lid -> cellsExp[lid] }"))
        assertTrue(vm.contains("meshCells = snap.meshCells"))
    }

    @Test fun buttonsAreOnTheTimelineAndInTheInspector() {
        val tl = kt("ui/timeline/TimelinePanel.kt")
        assertTrue(tl.contains("FramePick.offerSelectAll(picked, totalCells)"))
        assertTrue(tl.contains("vm::pickAllCells"))
        val insp = kt("ui/inspector/InspectorPanel.kt")
        assertTrue(insp.contains("vm.applyEffectToPickedFrames(idx)"))
        assertTrue(insp.contains("vm.applyEffectToAllFrames(idx)"))
    }

    @Test fun earlierFixesStayInPlace() {
        val vm = kt("ui/MainViewModel.kt")
        val set = body(vm, "fun setFrame(frame: Int)")
        assertTrue("0.5.5 Liquify", set.contains("closeLiquifyStroke()"))
        assertTrue("0.5.9 Mesh", set.contains("closeMeshGesture()"))
        assertTrue("0.5.2 калька", set.contains("ghosts = onionGhostsAt(f)"))
        val inv = body(vm, "private fun invalidateThumb(")
        assertTrue(inv.contains("ScrubSettle.active(scrubMoveAt"))
        assertTrue(inv.contains("staleAfterPlay += id"))
        assertTrue(inv.contains("liqGen.merge(id, 1L)"))
        val renderer = File(app(), "cpp/render/Renderer.cpp")
        if (renderer.isFile) assertTrue("Mali: новые текстуры", renderer.readText().contains("glTexSubImage2D"))
    }

    @Test fun newStringsTranslated() {
        val table = kt("ui/i18n/I18nTable.kt")
        val res = File(app(), "res")
        for (ru in listOf("Выбрать все кадры", "На все кадры", "На всех кадрах", "Эффект уже на этих кадрах",
                "Эффект на кадрах - у покадрового слоя, не у группы", "Выделите кадры долгим нажатием на рисунки покадрового слоя")) {
            val name = Regex("\"" + Regex.escape(ru) + "\" to R\\.string\\.(\\w+)").find(table)?.groupValues?.get(1)
            assertNotNull(ru, name)
            for (dir in listOf("values-en", "values-ja", "values-zh-rCN"))
                assertTrue("$dir: $ru", File(res, "$dir/strings.xml").readText().contains("name=\"$name\""))
        }
        for (head in listOf("^Выделены\\\\ все\\\\ кадры\\\\ слоя:", "^На\\\\ кадрах:", "^На\\\\ выделенные\\\\ кадры\\\\ \\\\(",
                "^Выделено\\\\ кадров:", "^Эффект\\\\ «(.+?)»\\\\ \\\\-\\\\ на\\\\ всех\\\\ кадрах\\\\ слоя", "^Эффект\\\\ «(.+?)»\\\\ \\\\-\\\\ на\\\\ выделенных\\\\ кадрах:"))
            assertTrue(head, table.contains(head))
    }

    @Test fun docsDescribeTheAddition() {
        fun doc(path: String) = File(app(), "../../../$path").readText()
        assertTrue(doc("docs/CHANGELOG_RU.md").contains("Выбрать все кадры"))
        assertTrue(doc("docs/testing/TESTING_GUIDE_RU.md").contains("## 110."))
        assertTrue(doc("docs/RELEASE_NOTES_RU.md").contains("Выбрать все кадры"))
        assertTrue(doc("docs/SPRINT_SETTINGS_RU.md").contains("EffectScope"))
    }

    // ---------------------------------------------------------------- исходники

    private fun app(): File = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }
    private fun kt(path: String) = File(app(), "java/com/vibetoon/$path").readText()
    private fun body(src: String, head: String): String {
        val i = src.indexOf(head)
        assertTrue("нет $head", i >= 0)
        var depth = 0
        var j = src.indexOf('{', i)
        val start = j
        while (j < src.length) {
            when (src[j]) { '{' -> depth++; '}' -> { depth--; if (depth == 0) return src.substring(start, j + 1) } }
            j++
        }
        return src.substring(start)
    }
}
