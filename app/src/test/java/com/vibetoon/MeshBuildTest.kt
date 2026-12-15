package com.vibetoon

import com.vibetoon.domain.anim.Mesh
import com.vibetoon.domain.anim.MeshBuild
import com.vibetoon.domain.anim.MeshDraft
import com.vibetoon.domain.anim.MeshMath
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

/**
 * 0.6.1: ручная сетка по точкам и линиям (как в Live2D) и «Автозаполнение»: последовательные точки соединяются рёбрами,
 * контур замыкается тапом по первой точке, рёбра не пересекаются, заполнение даёт только треугольники внутри контура -
 * без перевёрнутых, нулевых и перекрывающихся, все линии художника остаются рёбрами сетки.
 */
class MeshBuildTest {
    private val w = 400f
    private val h = 800f

    /** Контур по точкам (u, v) подряд и замыкание тапом по первой точке. */
    private fun contour(vararg uv: Float, close: Boolean = true): MeshDraft {
        var d = MeshBuild.empty()
        for (i in 0 until uv.size / 2) {
            val st = MeshBuild.tap(d, uv[i * 2], uv[i * 2 + 1], w, h)
            assertEquals(MeshBuild.Code.ADDED, st.code)
            d = st.draft
        }
        if (close) {
            val st = MeshBuild.tap(d, 0f, 0f, w, h, hitPoint = 0)
            assertEquals(MeshBuild.Code.CONNECTED, st.code)
            d = st.draft
        }
        return d
    }

    /** Локон волос: 12 точек по вогнутому контуру (изгиб в форме полумесяца). */
    private fun hairLock(): MeshDraft {
        val pts = ArrayList<Float>()
        for (i in 0 until 6) { val a = Math.PI * i / 5; pts += (0.5 + 0.35 * Math.cos(a)).toFloat(); pts += (0.2 + 0.6 * Math.sin(a)).toFloat() }
        for (i in 5 downTo 0) { val a = Math.PI * i / 5; pts += (0.5 + 0.18 * Math.cos(a)).toFloat(); pts += (0.2 + 0.3 * Math.sin(a)).toFloat() }
        return contour(*pts.toFloatArray())
    }

    private fun area2(m: Mesh, t: Int): Double {
        val a = m.tris[t * 3]; val b = m.tris[t * 3 + 1]; val c = m.tris[t * 3 + 2]
        return ((m.u(b) - m.u(a)).toDouble() * w * (m.v(c) - m.v(a)) * h - (m.v(b) - m.v(a)).toDouble() * h * (m.u(c) - m.u(a)) * w)
    }

    private fun polyArea(d: MeshDraft, order: List<Int>): Double {
        var s = 0.0
        for (i in order.indices) {
            val p = order[i]; val q = order[(i + 1) % order.size]
            s += d.u(p).toDouble() * w * d.v(q) * h - d.u(q).toDouble() * w * d.v(p) * h
        }
        return Math.abs(s) / 2
    }

    private fun inPoly(d: MeshDraft, order: List<Int>, x: Double, y: Double): Boolean {
        var c = false
        var j = order.size - 1
        for (i in order.indices) {
            val xi = d.u(order[i]).toDouble(); val yi = d.v(order[i]).toDouble()
            val xj = d.u(order[j]).toDouble(); val yj = d.v(order[j]).toDouble()
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) c = !c
            j = i
        }
        return c
    }

    /** Проверки качества: одна ориентация, без нулевых, сумма площадей = площадь контура, все рёбра черновика - рёбра сетки. */
    private fun assertClean(d: MeshDraft, f: MeshBuild.Filled, order: List<Int>) {
        val m = f.mesh
        assertTrue(m.tris.isNotEmpty())
        var sign = 0
        var sum = 0.0
        for (t in 0 until m.tris.size / 3) {
            val a = area2(m, t)
            assertTrue("треугольник $t нулевой площади", Math.abs(a) > 1e-6)
            val s = if (a > 0) 1 else -1
            if (sign == 0) sign = s
            assertEquals("треугольник $t перевёрнут", sign, s)
            sum += Math.abs(a) / 2
            val cu = (m.u(m.tris[t * 3]) + m.u(m.tris[t * 3 + 1]) + m.u(m.tris[t * 3 + 2])) / 3.0
            val cv = (m.v(m.tris[t * 3]) + m.v(m.tris[t * 3 + 1]) + m.v(m.tris[t * 3 + 2])) / 3.0
            assertTrue("треугольник $t вне контура", inPoly(d, order, cu, cv))
        }
        // треугольники без перекрытий и без дыр: суммарная площадь = площадь контура
        assertEquals(polyArea(d, order), sum, polyArea(d, order) * 1e-4)
        val edges = HashSet<Long>()
        for (t in 0 until m.tris.size / 3) for (i in 0 until 3) {
            val a = m.tris[t * 3 + i]; val b = m.tris[t * 3 + (i + 1) % 3]
            edges += minOf(a, b).toLong() * 100000 + maxOf(a, b)
        }
        val toMesh = IntArray(d.count) { -1 }
        for (j in f.fromDraft.indices) if (f.fromDraft[j] >= 0) toMesh[f.fromDraft[j]] = j
        for (e in 0 until d.edgeCount) {
            val a = toMesh[d.edges[e * 2]]; val b = toMesh[d.edges[e * 2 + 1]]
            if (a < 0 || b < 0) continue
            assertTrue("ребро $e черновика потеряно", minOf(a, b).toLong() * 100000 + maxOf(a, b) in edges)
        }
        // каждая вершина в каком-то треугольнике (сетка без висячих точек)
        val used = BooleanArray(m.count)
        for (i in m.tris) used[i] = true
        assertTrue(used.all { it })
    }

    @Test fun sequentialTapsChainPointsAndTheFirstPointClosesTheContour() {
        var d = MeshBuild.empty()
        d = MeshBuild.tap(d, 0.2f, 0.2f, w, h).draft
        assertEquals(1, d.count); assertEquals(0, d.edgeCount); assertEquals(0, d.last)
        d = MeshBuild.tap(d, 0.8f, 0.2f, w, h).draft
        assertEquals(1, d.edgeCount); assertTrue(d.hasEdge(0, 1)); assertEquals(1, d.last)
        d = MeshBuild.tap(d, 0.5f, 0.7f, w, h).draft
        assertTrue(d.hasEdge(1, 2))
        assertFalse(MeshBuild.closed(d))
        val c = MeshBuild.tap(d, 0f, 0f, w, h, hitPoint = 0)
        assertEquals(MeshBuild.Code.CONNECTED, c.code)
        assertTrue(c.draft.hasEdge(2, 0))
        assertTrue(MeshBuild.closed(c.draft))
        assertTrue(c.draft.changed)
    }

    @Test fun separatePointsAndManualEdgesBetweenExistingPoints() {
        var d = MeshBuild.empty()
        d = MeshBuild.tap(d, 0.2f, 0.2f, w, h).draft
        d = MeshBuild.endLine(d).draft
        assertEquals(-1, d.last)
        d = MeshBuild.tap(d, 0.8f, 0.8f, w, h).draft   // отдельная точка: без ребра
        assertEquals(0, d.edgeCount)
        d = MeshBuild.endLine(d).draft
        // соединить две существующие точки: тап по первой (начало линии), тап по второй
        val s1 = MeshBuild.tap(d, 0f, 0f, w, h, hitPoint = 0)
        assertEquals(MeshBuild.Code.SELECTED, s1.code)
        assertEquals(MeshBuild.Code.DESELECTED, MeshBuild.tap(s1.draft, 0f, 0f, w, h, hitPoint = 0).code)
        val st = MeshBuild.tap(s1.draft, 0f, 0f, w, h, hitPoint = 1)
        assertEquals(MeshBuild.Code.CONNECTED, st.code)
        assertTrue(st.draft.hasEdge(0, 1))
        assertEquals(1, st.draft.last)
    }

    @Test fun selectingDoesNotCountAsAnEdit() {
        val d = contour(0.2f, 0.2f, 0.8f, 0.2f, 0.5f, 0.8f)
        val sel = MeshBuild.tap(d.copy(last = -1), 0f, 0f, w, h, hitPoint = 1)
        assertEquals(MeshBuild.Code.SELECTED, sel.code)
        assertFalse(sel.edited)
        assertEquals(1, sel.draft.last)
        assertTrue(MeshBuild.tap(d, 0.5f, 0.5f, w, h).edited)
    }

    @Test fun crossingEdgesAreRefused() {
        // квадрат, затем диагональ 0-2 и попытка диагонали 1-3 (пересекает 0-2)
        var d = contour(0.2f, 0.2f, 0.8f, 0.2f, 0.8f, 0.8f, 0.2f, 0.8f)
        d = MeshBuild.tap(d.copy(last = 0), 0f, 0f, w, h, hitPoint = 2).draft
        assertTrue(d.hasEdge(0, 2))
        val bad = MeshBuild.tap(d.copy(last = 1), 0f, 0f, w, h, hitPoint = 3)
        assertEquals(MeshBuild.Code.CROSSES, bad.code)
        assertSame(d.edges, bad.draft.edges)
        // новая точка, ребро к которой пересекло бы контур
        val out = MeshBuild.tap(d.copy(last = 0), 0.9f, 0.5f, w, h)
        assertEquals(MeshBuild.Code.CROSSES, out.code)
        assertEquals(0, MeshBuild.problems(d, w, h))
    }

    @Test fun tooClosePointsAreOne() {
        val d = MeshBuild.tap(MeshBuild.empty(), 0.5f, 0.5f, w, h).draft
        assertEquals(MeshBuild.Code.TOO_CLOSE, MeshBuild.tap(d.copy(last = -1), 0.5f + 1f / w, 0.5f, w, h).code)
    }

    @Test fun tapOnAnEdgeSplitsIt() {
        val d = contour(0.2f, 0.2f, 0.8f, 0.2f, 0.5f, 0.8f).copy(last = -1)
        val e = d.edgeIndex(0, 1)
        val st = MeshBuild.tap(d, 0.5f, 0.21f, w, h, hitEdge = e)
        assertEquals(MeshBuild.Code.SPLIT, st.code)
        val nd = st.draft
        assertEquals(4, nd.count)
        assertFalse(nd.hasEdge(0, 1))
        assertTrue(nd.hasEdge(0, 3) && nd.hasEdge(1, 3))
        assertEquals(0.2f, nd.v(3), 1e-4f)   // точка встала на ребро, а не рядом
        assertTrue(MeshBuild.closed(nd))
    }

    @Test fun deletingAPointRemovesItsEdgesAndShiftsIndices() {
        val d = contour(0.2f, 0.2f, 0.8f, 0.2f, 0.8f, 0.8f, 0.2f, 0.8f)
        val st = MeshBuild.removeAt(d, 1, -1)
        assertEquals(MeshBuild.Code.REMOVED_POINT, st.code)
        val nd = st.draft
        assertEquals(3, nd.count)
        assertEquals(2, nd.edgeCount)   // 0-1 и 1-2 ушли, 2-3 -> 1-2, 3-0 -> 2-0
        assertTrue(nd.hasEdge(1, 2) && nd.hasEdge(2, 0))
        for (i in nd.edges) assertTrue(i in 0 until nd.count)
        val noEdge = MeshBuild.removeAt(d, -1, d.edgeIndex(0, 1))
        assertEquals(MeshBuild.Code.REMOVED_EDGE, noEdge.code)
        assertEquals(4, noEdge.draft.count)
        assertFalse(noEdge.draft.hasEdge(0, 1))
        assertFalse(MeshBuild.closed(noEdge.draft))
    }

    @Test fun movingAPointKeepsTheDraftValid() {
        val d = contour(0.2f, 0.2f, 0.8f, 0.2f, 0.8f, 0.8f, 0.2f, 0.8f)
        val ok = MeshBuild.move(d, 2, 0.7f, 0.9f, w, h)
        assertEquals(MeshBuild.Code.MOVED, ok.code)
        assertEquals(0.7f, ok.draft.u(2), 1e-6f)
        // через противоположное ребро - контур перекрутился бы: отказ, точка на месте
        val bad = MeshBuild.move(d, 2, 0.5f, 0.1f, w, h)
        assertEquals(MeshBuild.Code.CROSSES, bad.code)
        assertEquals(0.8f, bad.draft.u(2), 1e-6f)
        assertEquals(MeshBuild.Code.TOO_CLOSE, MeshBuild.move(d, 2, 0.8f, 0.2f + 1f / h, w, h).code)
        assertEquals(0, MeshBuild.problems(ok.draft, w, h))
    }

    @Test fun autoFillOfATwelvePointHairLockIsClean() {
        val d = hairLock()
        assertEquals(12, d.count)
        assertEquals(12, d.edgeCount)
        val order = (0 until 12).toList()
        val f = MeshBuild.fill(d, w, h, false).filled!!
        assertEquals(12, f.mesh.count)
        assertEquals(10, f.mesh.tris.size / 3)   // n - 2 треугольника у простого многоугольника
        assertClean(d, f, order)
        // узкий локон: внутренние точки не втискиваются ближе половины шага к контуру - сетка та же
        val g = MeshBuild.fill(d, w, h, true).filled!!
        assertEquals(12 + g.added, g.mesh.count)
        assertClean(d, g, order)
        // точки черновика сохраняют порядок и положение
        for (i in 0 until 12) { assertEquals(i, g.fromDraft[i]); assertEquals(d.u(i), g.mesh.u(i), 0f); assertEquals(d.v(i), g.mesh.v(i), 0f) }
    }

    @Test fun interiorPointsSplitAWideContourIntoEvenTriangles() {
        val pts = ArrayList<Float>()
        for (i in 0 until 12) { val a = Math.PI * 2 * i / 12; pts += (0.5 + 0.4 * Math.cos(a)).toFloat(); pts += (0.5 + 0.4 * Math.sin(a)).toFloat() }
        val d = contour(*pts.toFloatArray())
        val plain = MeshBuild.fill(d, w, h, false).filled!!
        val g = MeshBuild.fill(d, w, h, true).filled!!
        assertTrue(g.added > 0)
        assertEquals(12 + g.added, g.mesh.count)
        assertTrue(g.mesh.tris.size > plain.mesh.tris.size)
        assertClean(d, g, (0 until 12).toList())
        for (j in 12 until g.mesh.count) assertEquals(-1, g.fromDraft[j])
    }

    @Test fun concaveContourIsFilledOnlyInside() {
        // буква «С»: внутренняя выемка не заполняется
        val d = contour(0.2f, 0.1f, 0.8f, 0.1f, 0.8f, 0.3f, 0.4f, 0.3f, 0.4f, 0.7f, 0.8f, 0.7f, 0.8f, 0.9f, 0.2f, 0.9f)
        for (interior in listOf(false, true)) assertClean(d, MeshBuild.fill(d, w, h, interior).filled!!, (0 until 8).toList())
    }

    @Test fun innerEdgesDrawnByHandStayInTheMesh() {
        var d = contour(0.2f, 0.2f, 0.8f, 0.2f, 0.8f, 0.8f, 0.2f, 0.8f)
        // ручная внутренняя линия с точкой посередине: 0 -> центр -> 2
        d = MeshBuild.tap(d.copy(last = 0), 0.5f, 0.45f, w, h).draft
        d = MeshBuild.tap(d, 0f, 0f, w, h, hitPoint = 2).draft
        assertTrue(d.hasEdge(0, 4) && d.hasEdge(4, 2))
        val f = MeshBuild.fill(d, w, h, true).filled!!
        assertClean(d, f, listOf(0, 1, 2, 3))
    }

    @Test fun pointsAndLinesOutsideTheContourAreDropped() {
        var d = contour(0.2f, 0.2f, 0.6f, 0.2f, 0.4f, 0.6f)
        d = MeshBuild.endLine(d).draft
        d = MeshBuild.tap(d, 0.9f, 0.9f, w, h).draft
        d = MeshBuild.tap(d, 0.9f, 0.7f, w, h).draft   // висячая линия снаружи
        val f = MeshBuild.fill(d, w, h, false).filled!!
        assertEquals(2, f.dropped)
        assertEquals(3, f.mesh.count)
        assertEquals(1, f.mesh.tris.size / 3)
    }

    @Test fun fillExplainsWhyItCannotWork() {
        assertEquals(MeshBuild.FillError.TOO_FEW, MeshBuild.fill(contour(0.2f, 0.2f, 0.6f, 0.2f, close = false), w, h, true).error)
        assertEquals(MeshBuild.FillError.NOT_CLOSED, MeshBuild.fill(contour(0.2f, 0.2f, 0.6f, 0.2f, 0.4f, 0.6f, 0.2f, 0.6f, close = false), w, h, true).error)
        // повреждённый черновик (пересечение, например из чужого файла) - отказ, а не кривые треугольники
        val bad = MeshDraft(floatArrayOf(0.1f, 0.1f, 0.9f, 0.9f, 0.9f, 0.1f, 0.1f, 0.9f), intArrayOf(0, 1, 1, 2, 2, 3, 0, 3), IntArray(4) { -1 }, FloatArray(8) { Float.NaN })
        assertTrue(MeshBuild.problems(bad, w, h) > 0)
        assertEquals(MeshBuild.FillError.BAD_SHAPE, MeshBuild.fill(bad, w, h, true).error)
    }

    @Test fun existingMeshRoundTripsThroughTheDraft() {
        val m = MeshMath.generate(400, 800, 6)
        val d = MeshBuild.fromMesh(m)
        assertFalse(d.changed)
        assertTrue(MeshBuild.closed(d))
        val f = MeshBuild.fill(d, w, h, false).filled!!
        assertEquals(m.count, f.mesh.count)
        assertEquals(m.tris.size, f.mesh.tris.size)
        // все вершины переносятся на те же индексы - ключи и смещения сохраняются
        val map = MeshBuild.carryMap(d, f, m)
        for (k in 0 until m.count) assertEquals(k, map[k])
    }

    @Test fun carryMapSkipsVerticesChangedByOtherToolsAndKeepsMovedOnes() {
        val m = MeshMath.generate(400, 800, 4)
        var d = MeshBuild.fromMesh(m)
        // художник сдвинул точку 6 (внутреннюю) - это та же вершина, ключи остаются
        val k = (0 until m.count).first { m.u(it) in 0.3f..0.7f && m.v(it) in 0.3f..0.7f }
        d = MeshBuild.move(d, k, m.u(k) + 0.02f, m.v(k) + 0.01f, w, h).draft
        val f = MeshBuild.fill(d, w, h, false).filled!!
        assertEquals(k, MeshBuild.carryMap(d, f, m)[k])
        // сетку тем временем перестроили другим инструментом: вершина k теперь в другом месте - не та же
        val other = Mesh(m.verts.copyOf().also { it[k * 2] += 0.1f }, m.tris)
        assertEquals(-1, MeshBuild.carryMap(d, f, other)[k])
        assertEquals(0, MeshBuild.carryMap(MeshBuild.empty(), MeshBuild.fill(contour(0.2f, 0.2f, 0.6f, 0.2f, 0.4f, 0.6f), w, h, false).filled!!, m).count { it >= 0 })
    }

    @Test fun newVerticesTakeTheBindShapeOfNeighbours() {
        val m = MeshMath.generate(400, 800, 2)
        val values = FloatArray(m.count * 2) { if (it % 2 == 0) 0.1f else -0.2f }
        val o = MeshBuild.interpolate(m, values, 0.37f, 0.61f)!!
        assertEquals(0.1f, o[0], 1e-5f); assertEquals(-0.2f, o[1], 1e-5f)
        assertNull(MeshBuild.interpolate(m, values, 1.5f, 0.5f))
    }

    @Test fun pointLimitIsKept() {
        var d = MeshBuild.empty()
        val n = 33
        loop@ for (i in 0 until n) for (j in 0 until n) {
            val st = MeshBuild.tap(d.copy(last = -1), (i + 0.5f) / n, (j + 0.5f) / n, w, h)
            if (st.code == MeshBuild.Code.LIMIT) break@loop
            d = st.draft
        }
        assertEquals(MeshBuild.MAX_POINTS, d.count)
        assertEquals(MeshBuild.Code.LIMIT, MeshBuild.tap(d.copy(last = -1), 0.001f, 0.999f, w, h).code)
        // «Внутренние точки» тоже не выходят за предел
        val big = hairLock()
        val g = MeshBuild.fill(big, 40000f, 80000f, true).filled!!
        assertTrue(g.mesh.count <= MeshMath.MAX_VERTS)
    }

    @Test fun draftJsonRoundTripAndBrokenDraftsAreSkipped() {
        var d = hairLock()
        d = MeshBuild.tap(d.copy(last = 3), 0.5f, 0.5f, w, h).draft
        val back = MeshBuild.fromJson(MeshBuild.toJson(d.copy(cell = "c1.png")))!!
        assertTrue(back.pts.contentEquals(d.pts))
        assertTrue(back.edges.contentEquals(d.edges))
        assertEquals(d.last, back.last)
        assertEquals("c1.png", back.cell)
        assertTrue(back.changed)
        assertNull(MeshBuild.fromJson(mapOf("p" to listOf(0.1, 0.2, 0.3, 0.4), "e" to listOf(0, 5))))
        assertNull(MeshBuild.fromJson(mapOf("p" to listOf(0.1, 0.2, 0.3), "e" to listOf<Int>())))
        assertNull(MeshBuild.fromJson(mapOf("p" to listOf(0.1, 0.2, 0.3, 0.4), "e" to listOf(1, 1))))
    }

    @Test fun draftSurvivesProjectSaveAndOldFilesLoadWithoutIt() {
        val d = hairLock()
        val p = ProjectData(ProjectMeta("p", "t", 100, 100), meshDrafts = mapOf(7 to d.copy(cell = "a.png")))
        val text = ProjectJson.encode(p)
        assertTrue(text.contains("\"meshDrafts\""))
        val back = ProjectJson.decode(text).getOrThrow().meshDrafts[7]
        assertNotNull(back)
        assertTrue(back!!.pts.contentEquals(d.pts))
        assertEquals("a.png", back.cell)
        // проект без черновиков пишется как раньше
        val old = ProjectJson.encode(ProjectData(ProjectMeta("p", "t", 100, 100)))
        assertFalse(old.contains("meshDrafts"))
        assertTrue(ProjectJson.decode(old).getOrThrow().meshDrafts.isEmpty())
        // повреждённый черновик не мешает открыть проект
        val broken = text.replace(Regex("\"e\":\\s*\\[[^\\]]*\\]"), "\"e\": [0,999]")
        assertTrue(broken != text)
        assertTrue(ProjectJson.decode(broken).getOrThrow().meshDrafts.isEmpty())
    }

    @Test fun randomDraftsStayValidAndFillIntoAManifold() {
        for (seed in 1..40) {
            val rnd = java.util.Random(seed.toLong())
            var d = MeshBuild.empty()
            repeat(60) {
                val r = rnd.nextInt(10)
                val st = when {
                    r == 0 -> MeshBuild.endLine(d)
                    r == 1 && d.count > 0 -> MeshBuild.tap(d, 0f, 0f, w, h, hitPoint = rnd.nextInt(d.count))
                    r == 2 && d.count > 0 -> MeshBuild.move(d, rnd.nextInt(d.count), rnd.nextFloat(), rnd.nextFloat(), w, h)
                    r == 3 && d.edgeCount > 0 && rnd.nextInt(4) == 0 -> MeshBuild.removeAt(d, -1, rnd.nextInt(d.edgeCount))
                    else -> MeshBuild.tap(d, rnd.nextFloat(), rnd.nextFloat(), w, h)
                }
                d = st.draft
                assertEquals("seed $seed", 0, MeshBuild.problems(d, w, h))
            }
            val res = MeshBuild.fill(d, w, h, seed % 2 == 0)
            if (!MeshBuild.closed(d)) { assertNull(res.filled); continue }
            val m = res.filled!!.mesh
            // одна ориентация, без нулевых; каждое ребро - у 1 (край) или 2 треугольников с разным направлением
            val dir = HashMap<Long, Int>()
            var sign = 0
            for (t in 0 until m.tris.size / 3) {
                val a = area2(m, t)
                assertTrue("seed $seed: нулевой треугольник", Math.abs(a) > 1e-6)
                val sg = if (a > 0) 1 else -1
                if (sign == 0) sign = sg
                assertEquals("seed $seed: перевёрнутый треугольник", sign, sg)
                for (i in 0 until 3) {
                    val p = m.tris[t * 3 + i]; val q = m.tris[t * 3 + (i + 1) % 3]
                    val k = p.toLong() * 100000 + q
                    assertNull("seed $seed: ребро $p-$q дважды в одну сторону - треугольники перекрываются", dir.put(k, t))
                }
            }
            assertTrue(m.count <= MeshMath.MAX_VERTS)
        }
    }

    @Test fun largeMeshFillStaysFast() {
        val m = MeshMath.generate(1000, 1000, 30)
        val t0 = System.nanoTime()
        val f = MeshBuild.fill(MeshBuild.fromMesh(m), 1000f, 1000f, false).filled!!
        val ms = (System.nanoTime() - t0) / 1e6
        assertEquals(m.count, f.mesh.count)
        assertTrue("заполнение $ms мс", ms < 5000)
    }
}
