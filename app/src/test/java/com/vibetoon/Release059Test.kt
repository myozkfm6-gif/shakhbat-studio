package com.vibetoon

import com.vibetoon.domain.anim.Mesh
import com.vibetoon.domain.perf.ScrubSettle
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.MeshScope
import com.vibetoon.domain.project.OnionPlayback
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
 * 0.5.9: аудит покадровой анимации.
 *  1) Mesh на одном кадре покадрового слоя деформировал ВСЕ рисунки слоя: сетка, пины и скининг хранились на слой, а
 *     сетка «по контуру» строится по альфе одного рисунка - соседние рисунки «плыли» и обрезались, удаление сетки
 *     возвращало их. Теперь сетка принадлежит рисунку (файлу), на котором её создали ([MeshScope]).
 *  2) Протяжка плейхеда: миниатюры слоёв не пересоздаются на каждом шаге ([ScrubSettle]), устаревшие призраки кальки не
 *     декодируются ([OnionPlayback.stale]).
 */
class Release059Test {
    private val a = "assets/a.png"
    private val b = "assets/b.png"
    private val c = "assets/c.png"
    /** Покадровый слой: рисунок A на кадрах 0-2, B (с сеткой) на 3-5, C с 6. */
    private val cells = listOf(FrameCell(0, a), FrameCell(3, b), FrameCell(6, c))

    // ================================================================ 1. Mesh принадлежит рисунку

    @Test fun meshOnTheMiddleDrawingDoesNotTouchItsNeighbours() {
        for (f in 0..9) assertEquals("кадр $f", f in 3..5, MeshScope.applies(b, cells, f))
    }

    @Test fun firstAndLastDrawingsOwnTheirFramesOnly() {
        for (f in 0..9) assertEquals("кадр $f", f <= 2, MeshScope.applies(a, cells, f))
        for (f in 0..9) assertEquals("кадр $f", f >= 6, MeshScope.applies(c, cells, f))
    }

    @Test fun plainLayerAndLegacyMeshApplyEverywhere() {
        // обычный слой - один рисунок; сетка из проекта прошлой версии (без привязки) - как раньше, до первой правки
        for (f in 0..9) {
            assertTrue(MeshScope.applies(b, emptyList(), f))
            assertTrue(MeshScope.applies(null, cells, f))
        }
    }

    @Test fun scenesOfOtherFramesGetNoMesh() {
        val m = Mesh(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f), intArrayOf(0, 1, 2))
        val other = Mesh(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f), intArrayOf(0, 1, 2))
        val meshes = mapOf(1000 to m, 7 to other)
        val bound = mapOf(1000 to b)
        val cellsOf: (Int) -> List<FrameCell>? = { if (it == 1000) cells else null }
        for (f in 0..9) {
            val act = MeshScope.active(meshes, bound, f, cellsOf)
            assertEquals("кадр $f", f in 3..5, 1000 in act)
            assertTrue("сетка обычного слоя не зависит от кадра", 7 in act)
        }
        // без привязок - тот же объект (никаких копий на каждом кадре Play)
        assertSame(meshes, MeshScope.active(meshes, emptyMap(), 4, cellsOf))
        assertSame(meshes, MeshScope.active(meshes, bound, 4, cellsOf))
    }

    @Test fun bindingFollowsTheDrawingNotTheFrameNumber() {
        // подтяжка/укорочение: B переехал на кадры 1-2 - сетка едет вместе с ним
        val pulled = listOf(FrameCell(0, a), FrameCell(1, b), FrameCell(3, c))
        assertEquals(b, MeshScope.afterCells(b, cells, pulled, a))
        for (f in 0..5) assertEquals(f in 1..2, MeshScope.applies(b, pulled, f))
        assertEquals(1, MeshScope.ownerFrame(b, pulled))
    }

    @Test fun renamedDrawingKeepsItsMesh() {
        // вставка картинки в рисунок пишет новый файл
        val renamed = listOf(FrameCell(0, a), FrameCell(3, "assets/b2.png"), FrameCell(6, c))
        assertEquals("assets/b2.png", MeshScope.afterCells(b, cells, renamed, a, mapOf(b to "assets/b2.png")))
        assertEquals(b, MeshScope.afterCells(b, cells, renamed, a, mapOf(a to "assets/a2.png")))
    }

    @Test fun firstNewFrameKeepsTheMeshOnTheOriginalDrawing() {
        val now = listOf(FrameCell(0, "assets/layer.png"), FrameCell(1, "assets/new.png"))
        assertEquals("assets/layer.png", MeshScope.afterCells("assets/layer.png", emptyList(), now, "assets/layer.png"))
        // сетка обычного слоя из прошлой версии (без привязки) тоже остаётся на исходном рисунке, а не на всех новых
        assertEquals("assets/layer.png", MeshScope.afterCells(null, emptyList(), now, "assets/layer.png"))
        assertFalse(MeshScope.applies("assets/layer.png", now, 1))
        // уже покадровый слой без привязки - без изменений (привяжется при первой правке)
        assertNull(MeshScope.afterCells(null, cells, cells, a))
    }

    @Test fun deletedOwnerMeansNoMeshAnywhere() {
        val noB = listOf(FrameCell(0, a), FrameCell(3, c))
        assertTrue(MeshScope.orphan(b, noB))
        assertNull(MeshScope.ownerFrame(b, noB))
        for (f in 0..6) assertFalse(MeshScope.applies(b, noB, f))
        assertFalse(MeshScope.orphan(b, cells))
        assertFalse(MeshScope.orphan(null, noB))
    }

    @Test fun cloneMapsTheBindingToTheCopiedDrawing() {
        val copy = listOf(FrameCell(0, "assets/a_c.png"), FrameCell(3, "assets/b_c.png"), FrameCell(6, "assets/c_c.png"))
        assertEquals(true to "assets/b_c.png", MeshScope.cloned(b, cells, a, copy, "assets/a_c.png", 0))
        // выделение в новый слой без кадров: сетка копируется, только если копируется рисунок с сеткой
        assertEquals(true to "assets/x.png", MeshScope.cloned(b, cells, a, emptyList(), "assets/x.png", 4))
        assertFalse(MeshScope.cloned(b, cells, a, emptyList(), "assets/x.png", 0).first)
        assertEquals(true to null, MeshScope.cloned(null, cells, a, copy, "assets/a_c.png", 0))
    }

    @Test fun bindingSurvivesSaveAndLoad() {
        val m = Mesh(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f), intArrayOf(0, 1, 2))
        val p = ProjectData(ProjectMeta("p", "t", 100, 100), meshes = mapOf(1000 to m, 7 to m), meshCells = mapOf(1000 to b))
        val back = ProjectJson.decode(ProjectJson.encode(p)).getOrThrow()
        assertEquals(mapOf(1000 to b), back.meshCells)
        assertEquals(setOf(1000, 7), back.meshes.keys)
        // старый проект без «cell» читается как раньше
        val old = ProjectJson.decode(ProjectJson.encode(p.copy(meshCells = emptyMap()))).getOrThrow()
        assertTrue(old.meshCells.isEmpty())
    }

    // ================================================================ 2. Протяжка и калька

    @Test fun scrubSettlesAfterAPause() {
        assertFalse(ScrubSettle.active(0L, 5_000L))
        assertTrue(ScrubSettle.active(1_000L, 1_000L))
        assertTrue(ScrubSettle.active(1_000L, 1_000L + ScrubSettle.SETTLE_MS - 1))
        assertFalse(ScrubSettle.active(1_000L, 1_000L + ScrubSettle.SETTLE_MS))
        assertFalse("часы назад - не протяжка", ScrubSettle.active(2_000L, 1_000L))
        assertTrue(ScrubSettle.POLL_MS < ScrubSettle.SETTLE_MS)
    }

    @Test fun staleOnionGhostsAreSkipped() {
        val now = listOf(-1 to a, -2 to c)
        assertFalse(OnionPlayback.stale(now, -1, a))
        assertTrue("на месте уже другой рисунок", OnionPlayback.stale(now, -1, b))
        assertTrue("места больше нет", OnionPlayback.stale(now, -3, a))
        assertTrue(OnionPlayback.stale(emptyList(), -1, a))
    }

    // ================================================================ исходники: проводка

    @Test fun editorAndExportUseOnlyTheMeshOfTheShownDrawing() {
        val vm = kt("ui/MainViewModel.kt")
        val now = body(vm, "private fun meshesNow()")
        assertTrue(now.contains("MeshScope.active(meshLayers, meshCells"))
        assertTrue("калька - соседи в своём виде", now.contains("withOnionMeshes("))
        assertTrue("экспорт", vm.contains("MeshScope.active(ml, mcExp, pf)"))
        assertTrue(body(vm, "private fun refreshPinOverlay()").contains("meshApplies(t)"))
        assertTrue(body(vm, "private fun refreshPinInfo()").contains("meshApplies(t)"))
    }

    @Test fun editsOfAnotherDrawingsMeshAreRefused() {
        val vm = kt("ui/MainViewModel.kt")
        val down = body(vm, "private fun meshDown(")
        assertTrue(down.contains("meshElsewhereNotice(t)"))
        assertTrue(down.indexOf("meshElsewhereNotice(t)") < down.indexOf("adoptLegacyMesh(t)"))
        assertTrue(body(vm, "fun toggleSkin()").contains("meshElsewhereNotice(t)"))
        assertTrue(body(vm, "private fun pinAddAt(").contains("meshElsewhereNotice(t)"))
        for (f in listOf("private fun pinDown(", "private fun pinMove(", "fun pinDeleteSelected()", "fun pinDuplicate()",
                "fun pinResetAll()", "fun pinAddKey()", "fun setPinStiff(", "fun setPinRadius(", "fun changePinRadius("))
            assertTrue(f, body(vm, f).contains("pinsHere(t)"))
    }

    @Test fun newMeshesAreBoundToTheShownDrawing() {
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(body(vm, "fun generateMesh()").contains("bindMeshHere(l.id)"))
        assertTrue(body(vm, "fun generateMeshContour()").contains("bindMeshTo(l.id, owner)"))
        assertTrue(body(vm, "fun generateMeshFromAlpha()").contains("bindMeshTo(l.id, owner)"))
        assertTrue(body(vm, "fun resetMesh()").contains("meshCells = meshCells - t"))
        assertTrue(body(vm, "private fun dropMeshData(").contains("meshCells = meshCells - gone"))
    }

    @Test fun gesturesCloseBeforeTheDrawingChanges() {
        val vm = kt("ui/MainViewModel.kt")
        val set = body(vm, "fun setFrame(frame: Int)")
        assertTrue(set.indexOf("closeMeshGesture()") in 0 until set.indexOf("_frame.value = f"))
        val commit = body(vm, "private fun commitCells(")
        assertTrue(commit.contains("closeMeshGesture()"))
        assertTrue(commit.contains("followMeshOwner("))
    }

    @Test fun bindingIsInUndoAndInTheProjectFile() {
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("meshCells = snap.meshCells"))
        assertTrue(kt("domain/project/ProjectJson.kt").contains("o[\"cell\"]"))
    }

    @Test fun scrubDefersThumbnailsButKeepsOldPins() {
        val vm = kt("ui/MainViewModel.kt")
        val inv = body(vm, "private fun invalidateThumb(")
        assertTrue(inv.contains("ScrubSettle.active(scrubMoveAt"))
        assertTrue("спринт 54", inv.contains("staleAfterPlay += id"))
        assertTrue("0.5.3", inv.contains("liqGen.merge(id, 1L)"))
        assertTrue(body(vm, "fun scrubTo(").contains("scrubMoveAt = SystemClock.uptimeMillis()"))
        assertTrue(vm.contains("OnionPlayback.stale(ghosts.map"))
    }

    @Test fun meshToolRowExplainsWhereTheMeshIs() {
        val shell = kt("ui/shell/EditorShell.kt")
        assertTrue(shell.contains("vm.meshElsewhere"))
        assertTrue(shell.contains("vm::goToMeshDrawing"))
    }

    // ================================================================ прежние исправления не сломаны

    @Test fun earlierFixesStayInPlace() {
        val vm = kt("ui/MainViewModel.kt")
        val set = body(vm, "fun setFrame(frame: Int)")
        assertTrue("0.5.5 Liquify", set.contains("closeLiquifyStroke()"))
        assertTrue("0.5.2 калька", set.contains("ghosts = onionGhostsAt(f)"))
        assertTrue("0.4.0 present fence", set.contains("presentFence.arm("))
        val renderer = File(app(), "cpp/render/Renderer.cpp")
        if (renderer.isFile) assertTrue("Mali: новые текстуры", renderer.readText().contains("glTexSubImage2D"))
    }

    @Test fun newStringsTranslated() {
        val table = kt("ui/i18n/I18nTable.kt")
        val res = File(app(), "res")
        for (ru in listOf("Сетка привязана к рисунку на этом кадре: другие рисунки слоя она больше не деформирует",
                "Рисунок с сеткой удалён: создайте сетку заново («Авто-сетка»)", "Рисунок с сеткой удалён", "К рисунку с сеткой")) {
            val name = Regex("\"" + Regex.escape(ru) + "\" to R\\.string\\.(\\w+)").find(table)?.groupValues?.get(1)
            assertNotNull(ru, name)
            for (dir in listOf("values-en", "values-ja", "values-zh-rCN"))
                assertTrue("$dir: $ru", File(res, "$dir/strings.xml").readText().contains("name=\"$name\""))
        }
        // шаблоны с {} хранятся как регулярные выражения
        for (head in listOf("^Сетка\\\\ этого\\\\ слоя", "^Сетка:\\\\ (.+?)\\\\ вершин\\\\ ·\\\\ сетка\\\\ перенесена",
                "^Сетка\\\\ по\\\\ контуру:\\\\ (.+?)\\\\ вершин\\\\ ·\\\\ сетка\\\\ перенесена", "^Сетка\\\\ \\\\-\\\\ на\\\\ рисунке\\\\ кадра"))
            assertTrue(head, table.contains(head))
    }

    @Test fun docsDescribeTheRelease() {
        fun doc(path: String) = File(app(), "../../../$path").readText()
        assertTrue(doc("docs/CHANGELOG_RU.md").contains("## 0.5.9"))
        assertTrue(doc("docs/testing/TESTING_GUIDE_RU.md").contains("## 109."))
        assertTrue(doc("docs/RELEASE_NOTES_RU.md").contains("(0.5.9)"))
        assertTrue(doc("docs/SPRINT_SETTINGS_RU.md").contains("#### 0.5.9"))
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
