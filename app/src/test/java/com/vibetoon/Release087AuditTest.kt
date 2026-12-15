package com.vibetoon

import com.vibetoon.domain.anim.GroupSpan
import com.vibetoon.domain.model.StackOrder
import com.vibetoon.domain.project.Clip
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.FrameMath
import com.vibetoon.domain.project.FrameStretch
import com.vibetoon.nativebridge.LayerInfo
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Random

/**
 * 0.8.7, финальная контрольная проверка перед публикацией (большие проекты): ускорения без изменения поведения.
 * Каждое ускорение сравнивается с прежним (наивным) расчётом на случайных данных.
 *  - FrameMath.end без промежуточного списка; FrameMath.spans / FrameStretch.rows / setLengths - O(n) через endsSorted;
 *  - GroupSpan.contentAll - один обход дерева групп вместо contentRange на каждого предка; barOf == bar;
 *  - «Разрезать клип» - порядок всех частей на локальном списке и одна пересборка слоёв;
 *  - id групп запоминаются по списку слоёв.
 */
class Release087AuditTest {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun kt(path: String) = file("src/main/java/com/vibetoon/$path").readText()
    private fun doc(path: String): String = (File("../docs/$path").takeIf { it.exists() } ?: File("docs/$path")).readText()
    private val vm by lazy { kt("ui/MainViewModel.kt") }

    private fun between(text: String, a: String, b: String): String {
        val i = text.indexOf(a)
        assertTrue("нет «$a»", i >= 0)
        val j = text.indexOf(b, i + a.length)
        return if (j < 0) text.substring(i) else text.substring(i, j)
    }

    /** Прежний FrameMath.end (до аудита) - эталон. */
    private fun naiveEnd(cells: List<FrameCell>, cell: FrameCell, duration: Int): Int {
        val next = cells.filter { it.start > cell.start }.minOfOrNull { it.start } ?: maxOf(duration, cell.start + 1)
        return if (cell.hold > 0) minOf(next, cell.start + cell.hold) else next
    }

    private fun randomCells(r: Random, n: Int, dup: Boolean): List<FrameCell> = List(n) {
        FrameCell(r.nextInt(if (dup) n + 3 else 10 * n + 5), "f${r.nextInt(5)}.png", if (r.nextInt(3) == 0) 0 else 1 + r.nextInt(12))
    }

    // ================================================================ покадровая: концы рисунков

    @Test fun endAndEndsSortedMatchThePreviousCode() {
        val r = Random(87)
        repeat(400) { round ->
            val cells = randomCells(r, 1 + r.nextInt(30), dup = round % 3 == 0)
            val d = 1 + r.nextInt(400)
            for (c in cells) assertEquals(naiveEnd(cells, c, d), FrameMath.end(cells, c, d))
            val sorted = cells.sortedBy { it.start }
            val ends = FrameMath.endsSorted(sorted, d)
            assertArrayEquals(IntArray(sorted.size) { naiveEnd(sorted, sorted[it], d) }, ends)
            val spans = FrameMath.spans(cells, d)
            assertEquals(sorted.size, spans.size)
            for ((i, s) in spans.withIndex()) assertArrayEquals(intArrayOf(sorted[i].start, naiveEnd(sorted, sorted[i], d)), s)
        }
        assertTrue(FrameMath.endsSorted(emptyList(), 10).isEmpty())
        assertTrue(FrameMath.spans(emptyList(), 10).isEmpty())
    }

    @Test fun endHasNoTemporaryListOnThePlayPath() {
        val body = between(kt("domain/project/FrameCells.kt"), "fun end(cells: List<FrameCell>", "fun endsSorted(")
        assertFalse(body.contains(".filter"))
        assertFalse(body.contains("minOfOrNull"))
        assertTrue(between(kt("domain/project/FrameCells.kt"), "fun spans(", "fun lengthOf(").contains("endsSorted(sorted, duration)"))
    }

    @Test fun longFrameByFrameSpansAreLinear() {
        // 30 000 рисунков: прежний расчёт - 30 000 списков по ~15 000 рисунков на каждую пересборку слоёв
        val cells = List(30_000) { FrameCell(it * 2, "f.png", if (it % 2 == 0) 1 else 0) }
        val t0 = System.nanoTime()
        val spans = FrameMath.spans(cells, 60_000)
        val rows = FrameStretch.rows(cells, 60_000)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("spans + rows: $ms мс", ms < 1500)
        assertArrayEquals(intArrayOf(0, 1), spans[0])
        assertArrayEquals(intArrayOf(2, 4), spans[1])
        assertArrayEquals(intArrayOf(59_998, 60_000), spans.last())
        assertArrayEquals(intArrayOf(2, 2), rows[1])
    }

    @Test fun rowsAndSetLengthsMatchThePreviousCode() {
        val r = Random(7)
        repeat(200) {
            val cells = randomCells(r, 1 + r.nextInt(20), dup = false)
            val d = 1 + (cells.maxOf { it.start }) + r.nextInt(50)
            val sorted = cells.sortedBy { it.start }
            val rows = FrameStretch.rows(cells, d)
            for ((i, row) in rows.withIndex()) assertArrayEquals(intArrayOf(sorted[i].start, FrameMath.lengthOf(sorted, sorted[i], d)), row)
            // setLengths: та же логика, что до аудита (длина каждого рисунка через lengthOf)
            val pick = sorted[r.nextInt(sorted.size)].start
            val want = 1 + r.nextInt(30)
            val e = FrameStretch.setLengths(cells, mapOf(pick to want), d, 100_000) ?: return@repeat
            var shift = 0
            for ((i, c) in sorted.withIndex()) {
                val len0 = FrameMath.lengthOf(sorted, c, d)
                val got = e.cells[i]
                assertEquals(c.file, got.file)
                assertEquals(c.start + shift, got.start)
                if (c.start == pick) { assertEquals(want, got.hold); shift += want - len0 }
            }
        }
    }

    // ================================================================ плашки групп: один обход дерева

    @Test fun contentAllMatchesContentRangeOnRandomTrees() {
        val r = Random(870)
        repeat(150) {
            val groups = (100 until 100 + 1 + r.nextInt(12)).toList()
            val leaves = (1..(1 + r.nextInt(40))).toList()
            val parent = HashMap<Int, Int>()
            // дерево: каждая группа, кроме первой, - в одной из предыдущих; слои - в любой группе или в корне
            for ((i, g) in groups.withIndex()) if (i > 0) parent[g] = groups[r.nextInt(i)]
            for (l in leaves) parent[l] = if (r.nextInt(5) == 0) -1 else groups[r.nextInt(groups.size)]
            val children = parent.entries.groupBy({ it.value }, { it.key })
            val leaf = leaves.associateWith { if (r.nextInt(6) == 0) null else { val s = r.nextInt(200); intArrayOf(s, s + 1 + r.nextInt(100)) } }
            val gates = groups.filter { r.nextInt(3) == 0 }.associateWith { val s = r.nextInt(150); Clip(s, s + 1 + r.nextInt(150), loop = r.nextInt(5) == 0) }
            val d = 400
            val all = GroupSpan.contentAll(groups, { children[it].orEmpty() }, { it >= 100 }, { leaf[it] }, { gates[it] }, d)
            for (g in groups) {
                val one = GroupSpan.contentRange(g, { children[it].orEmpty() }, { it >= 100 }, { leaf[it] }, { gates[it] }, d)
                assertEquals("группа $g", one?.toList(), all[g]?.toList())
                val bar = GroupSpan.bar(g, { children[it].orEmpty() }, { it >= 100 }, { leaf[it] }, { gates[it] }, d, 24)
                assertEquals(bar, GroupSpan.barOf(all[g], gates[g], d, 24))
            }
        }
    }

    @Test fun contentAllSurvivesACycleInADamagedFile() {
        val kids = mapOf(100 to listOf(200, 1), 200 to listOf(100, 2))
        val leaf = mapOf(1 to intArrayOf(0, 10), 2 to intArrayOf(5, 30))
        val all = GroupSpan.contentAll(listOf(100, 200), { kids[it].orEmpty() }, { it >= 100 }, { leaf[it] }, { null }, 50)
        assertEquals(listOf(0, 30), all[100]?.toList())
        assertTrue(all.containsKey(200))
    }

    @Test fun groupBarsAreOneTreeWalkAndGroupIdsAreRemembered() {
        val st = between(vm, "private fun groupBarState()", "fun groupBars()")
        assertTrue(st.contains("GroupSpan.contentAll("))
        assertTrue(st.contains("GroupSpan.barOf("))
        assertFalse(st.contains("GroupSpan.contentRange("))
        assertTrue(st.contains("groupBarMemo?.let"))   // кэш по модели остаётся
        val ids = between(vm, "private fun groupLayerIds()", "\n    }")
        assertTrue(ids.contains("if (k === ls) return v"))
        assertTrue(vm.contains("private fun isGroupLayer(id: Int): Boolean = id in groupLayerIds()"))
        // плашки групп считаются только для таймлайна - не на кадре Play
        val tl = kt("ui/timeline/TimelinePanel.kt")
        assertTrue(tl.contains("val groupBars = remember(rows, clips, cellSpans, duration) { vm.groupBars() }"))
        assertFalse(between(vm, "    private fun pushScene(", "\n    }").contains("groupBar"))
    }

    // ================================================================ «Разрезать клип»: одна пересборка слоёв

    private fun li(id: Int, parent: Int, group: Boolean = false) = LayerInfo(id, "l$id", 0, 0, if (group) 0 else 10, if (group) 0 else 10, 1f, true, if (group) 1 else 0, parent, "norm", false)

    @Test fun batchedStackOrderMatchesRebuildAfterEachPart() {
        val r = Random(5870)
        repeat(200) {
            val groups = listOf(100, 101, 102)
            val base = ArrayList<LayerInfo>()
            for ((i, g) in groups.withIndex()) base += li(g, if (i == 0) -1 else groups[r.nextInt(i)], group = true)
            val srcs = (1..(2 + r.nextInt(10))).map { it }
            for (s in srcs) base += li(s, if (r.nextInt(4) == 0) -1 else groups[r.nextInt(groups.size)])
            // разрезаем часть слоёв: новые части - в конце списка медиа, в группе исходной
            val cut = srcs.filter { r.nextBoolean() }.ifEmpty { listOf(srcs[0]) }
            val pairs = cut.mapIndexed { i, s -> s to 1000 + i }
            for ((s, n) in pairs) base += li(n, base.first { it.id == s }.parentId)
            // явный порядок части групп (как после перетаскиваний)
            var order0: Map<Int, List<Int>> = emptyMap()
            for (p in listOf(-1) + groups) if (r.nextBoolean()) order0 = order0 + (p to StackOrder.children(base, p).shuffled(java.util.Random(r.nextLong())))
            // прежний путь: после каждой части - пересборка (StackOrder.apply от исходного списка)
            var orderA = order0
            var layersA = StackOrder.apply(base, orderA)
            for ((s, n) in pairs) StackOrder.place(layersA, orderA, n, s, above = true)?.let { orderA = it; layersA = StackOrder.apply(base, it) }
            // новый путь: локальный список, одна пересборка в конце
            var orderB = order0
            var lsB = StackOrder.apply(base, orderB)
            for ((s, n) in pairs) StackOrder.place(lsB, orderB, n, s, above = true)?.let { orderB = it; lsB = StackOrder.apply(lsB, it) }
            assertEquals(orderA, orderB)
            assertEquals(layersA, StackOrder.apply(base, orderB))
            // каждая новая часть - сразу над своей исходной
            for ((s, n) in pairs) {
                val kids = StackOrder.children(layersA, layersA.first { it.id == s }.parentId)
                assertTrue(kids.indexOf(n) > kids.indexOf(s))
            }
        }
    }

    @Test fun splitRebuildsLayersOnce() {
        val split = between(vm, "    fun splitSelected() {", "private fun splitCells(")
        val loop = between(split, "for ((src, copyId) in splitPairs)", "pushScene()")
        assertTrue(loop.contains("StackOrder.apply(stackLs, it)"))
        assertTrue(loop.contains("if (order !== stackOrder) { stackOrder = order; rebuildLayers() }"))
        assertEquals(1, Regex("rebuildLayers\\(\\)").findAll(loop).count())
    }

    @Test fun frameDurationsSheetIsLazyForLongFrameByFrame() {
        val tl = kt("ui/timeline/TimelinePanel.kt")
        val dlg = between(tl, "private fun FrameDurationsDialog(", "\n}\n")
        assertTrue(dlg.contains("LazyColumn(Modifier.heightIn(max = 420.dp)"))
        assertTrue(dlg.contains("items(rows.size) { i ->"))
        assertFalse(dlg.contains("for ((i, r) in rows.withIndex())"))
        // строки пересчитываются только при смене рисунков слоя
        assertTrue(dlg.contains("remember(spans[layerId]) { vm.frameDurationRows(layerId) }"))
    }

    // ================================================================ документы

    @Test fun finalAuditDocumented() {
        assertTrue(doc("OPTIMIZATION_SUMMARY_RU.md").contains("Финальный аудит 0.8.7"))
        assertTrue(doc("CYCLE_SUMMARY_RU.md").contains("Финальный аудит 0.8.7"))
        assertTrue(doc("CHANGELOG_RU.md").contains("Финальный аудит 0.8.7"))
        assertTrue(doc("RELEASE_NOTES_RU.md").contains("Финальный аудит 0.8.7"))
        assertTrue(doc("SPRINT_SETTINGS_RU.md").contains("Финальный аудит 0.8.7"))
        assertTrue(doc("testing/TESTING_GUIDE_RU.md").contains("## 142. 0.8.7"))
    }
}
