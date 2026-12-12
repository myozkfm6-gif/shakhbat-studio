package com.vibetoon

import com.vibetoon.domain.anim.Curve
import com.vibetoon.domain.anim.CurveHit
import com.vibetoon.domain.anim.CurveNode
import com.vibetoon.domain.anim.SceneMath
import com.vibetoon.domain.anim.SceneRange
import com.vibetoon.domain.project.CellNames
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.render.TextureBudget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Спринт 67 (финальная проверка): поведение, а не наличие имён.
 *  - точный захват точек графика плавности пальцем (узел / усик In / усик Out), соседние точки не двигаются;
 *  - имена новых рисунков не затирают файл, который держит история Undo;
 *  - проигрывание сцены с плейхедом вне сцены, сцена за концом проекта;
 *  - бюджет текстур 32-битного процесса.
 */
class Sprint67HardeningTest {
    private val reach = 26f * 2.5f   // 26 dp при плотности 2.5
    private val core = 12f * 2.5f

    private fun p(x: Float, y: Float) = CurveHit.P(x, y)

    // ---------------------------------------------------------------- захват на графике

    /** Старый алгоритм захвата (до спринта 67): усики выбранного узла первыми, полный радиус. */
    private fun oldPick(nodes: List<CurveHit.P>, s: Int, hIn: CurveHit.P?, hOut: CurveHit.P?, t: CurveHit.P): CurveHit.Target? {
        fun d(a: CurveHit.P) = kotlin.math.hypot(a.x - t.x, a.y - t.y)
        if (s > 0 && hIn != null && d(hIn) < reach) return CurveHit.Target(CurveHit.Kind.HANDLE_IN, s)
        if (s < nodes.size - 1 && hOut != null && d(hOut) < reach) return CurveHit.Target(CurveHit.Kind.HANDLE_OUT, s)
        var best: CurveHit.Target? = null; var bd = reach
        for ((i, n) in nodes.withIndex()) if (d(n) < bd) { bd = d(n); best = CurveHit.Target(CurveHit.Kind.NODE, i) }
        return best
    }

    private val nodes = listOf(p(0f, 300f), p(400f, 150f), p(800f, 0f))
    // короткие усики выбранного узла 1: 15 px влево (In, красный) и вправо (Out, синий)
    private val hIn = p(385f, 150f)
    private val hOut = p(415f, 150f)

    @Test fun touchOnYellowNodeGrabsTheNodeNotItsShortHandle() {
        val touch = p(406f, 152f)   // по жёлтому кругу, чуть ближе к синему усику
        assertNotEquals("баг воспроизводится старым алгоритмом: хватался усик", CurveHit.Kind.NODE, oldPick(nodes, 1, hIn, hOut, touch)!!.kind)
        assertEquals(CurveHit.Target(CurveHit.Kind.NODE, 1), CurveHit.pick(nodes, 1, hIn, hOut, touch, reach, core))
    }

    @Test fun nearestPointWinsOutsideTheNodeCore() {
        assertEquals(CurveHit.Target(CurveHit.Kind.HANDLE_OUT, 1), CurveHit.pick(nodes, 1, hIn, hOut, p(448f, 150f), reach, core))
        assertEquals(CurveHit.Target(CurveHit.Kind.HANDLE_IN, 1), CurveHit.pick(nodes, 1, hIn, hOut, p(352f, 152f), reach, core))
    }

    @Test fun longHandleNearNeighbourNodeDoesNotStealTheNeighbour() {
        // длинный синий усик заканчивается рядом с последним узлом: касание по последнему узлу берёт узел
        val longOut = p(760f, 20f)
        val t = CurveHit.pick(nodes, 1, hIn, longOut, p(798f, 3f), reach, core)
        assertEquals(CurveHit.Target(CurveHit.Kind.NODE, 2), t)
        assertEquals("старый алгоритм хватал усик", CurveHit.Kind.HANDLE_OUT, oldPick(nodes, 1, hIn, longOut, p(798f, 3f))!!.kind)
        // а касание ближе к концу усика - усик
        assertEquals(CurveHit.Target(CurveHit.Kind.HANDLE_OUT, 1), CurveHit.pick(nodes, 1, hIn, longOut, p(764f, 22f), reach, core))
    }

    @Test fun tieBetweenNodeAndHandleGoesToNode() {
        val ns = listOf(p(0f, 0f), p(100f, 0f), p(200f, 0f), p(300f, 0f))
        // узел 2 не выбран, усик Out выбранного узла 1 - на таком же расстоянии от пальца
        val t = CurveHit.pick(ns, 1, null, p(160f, 0f), p(180f, 0f), 30f, 5f)
        assertEquals(CurveHit.Target(CurveHit.Kind.NODE, 2), t)
    }

    @Test fun missesAndBrokenInputGiveNoTarget() {
        assertNull(CurveHit.pick(nodes, 1, hIn, hOut, p(600f, 300f), reach, core))
        assertNull(CurveHit.pick(nodes, 1, hIn, hOut, p(Float.NaN, 0f), reach, core))
        assertNull(CurveHit.pick(emptyList(), 0, null, null, p(0f, 0f), reach, core))
        // у первого узла нет усика In: даже переданная точка не выбирается
        val t = CurveHit.pick(nodes, 0, p(40f, 300f), null, p(40f, 300f), reach, core)
        assertEquals(CurveHit.Target(CurveHit.Kind.NODE, 0), t)
        // выбор за пределами списка не падает
        assertEquals(CurveHit.Target(CurveHit.Kind.NODE, 2), CurveHit.pick(nodes, 99, null, null, p(800f, 2f), reach, core))
    }

    private val curve = Curve(listOf(
        CurveNode(0f, 0f, 0f, 0f, 0.1f, 0f),
        CurveNode(0.3f, 0.2f, -0.05f, 0f, 0.05f, 0f),
        CurveNode(0.6f, 0.8f, -0.05f, 0f, 0.05f, 0f),
        CurveNode(1f, 1f, -0.1f, 0f, 0f, 0f)
    ))

    @Test fun draggingANodeNeverMovesNeighbours() {
        val t = CurveHit.Target(CurveHit.Kind.NODE, 1)
        var c = curve
        // палец ведёт узел 1 далеко вправо, через узел 2 и дальше: узел упирается в соседа, сосед стоит
        for (x in listOf(0.35f, 0.5f, 0.59f, 0.7f, 0.95f)) c = CurveHit.drag(c, t, x, 0.5f)
        assertEquals(curve.nodes[0], c.nodes[0])
        assertEquals(curve.nodes[2], c.nodes[2])
        assertEquals(curve.nodes[3], c.nodes[3])
        assertEquals(0.59f, c.nodes[1].x, 1e-4f)
        assertEquals(0.5f, c.nodes[1].y, 1e-6f)
        // усики узла едут вместе с ним (не меняются относительно узла)
        assertEquals(curve.nodes[1].outX, c.nodes[1].outX, 0f)
    }

    @Test fun draggingAHandleChangesOnlyThatHandle() {
        val n = curve.nodes[2]
        val out = CurveHit.drag(curve, CurveHit.Target(CurveHit.Kind.HANDLE_OUT, 2), 0.75f, 1.1f)
        val m = out.nodes[2]
        assertEquals(n.x, m.x, 0f); assertEquals(n.y, m.y, 0f)
        assertEquals(n.inX, m.inX, 0f); assertEquals(n.inY, m.inY, 0f)
        assertEquals(0.15f, m.outX, 1e-5f); assertEquals(0.3f, m.outY, 1e-5f)
        for (i in listOf(0, 1, 3)) assertEquals(curve.nodes[i], out.nodes[i])
        // усик In не уходит левее соседнего узла по времени
        val inn = CurveHit.drag(curve, CurveHit.Target(CurveHit.Kind.HANDLE_IN, 2), 0.0f, 0.5f).nodes[2]
        assertEquals(-(0.6f - 0.3f), inn.inX, 1e-5f)
    }

    @Test fun endNodesStayPinnedAndBadInputIsIgnored() {
        assertSame(curve, CurveHit.drag(curve, CurveHit.Target(CurveHit.Kind.NODE, 0), 0.5f, 0.5f))
        assertSame(curve, CurveHit.drag(curve, CurveHit.Target(CurveHit.Kind.NODE, 3), 0.5f, 0.5f))
        assertSame(curve, CurveHit.drag(curve, CurveHit.Target(CurveHit.Kind.HANDLE_IN, 0), 0.5f, 0.5f))
        assertSame(curve, CurveHit.drag(curve, CurveHit.Target(CurveHit.Kind.HANDLE_OUT, 3), 0.5f, 0.5f))
        assertSame(curve, CurveHit.drag(curve, CurveHit.Target(CurveHit.Kind.NODE, 9), 0.5f, 0.5f))
        assertSame(curve, CurveHit.drag(curve, CurveHit.Target(CurveHit.Kind.NODE, 1), Float.NaN, 0.5f))
        // значение ограничено -1..2
        assertEquals(2f, CurveHit.drag(curve, CurveHit.Target(CurveHit.Kind.NODE, 1), 0.3f, 50f).nodes[1].y, 0f)
    }

    @Test fun grabOffsetKeepsThePointFromJumpingUnderTheFinger() {
        // палец взял узел на 0.02 правее центра: после сдвига пальца на +0.1 узел сдвинут ровно на +0.1
        val t = CurveHit.Target(CurveHit.Kind.NODE, 1)
        val at = CurveHit.positionOf(curve, t)!!
        val grabDx = 0.02f
        val fingerX = at.first + grabDx + 0.1f
        val moved = CurveHit.drag(curve, t, fingerX - grabDx, at.second)
        assertEquals(at.first + 0.1f, moved.nodes[1].x, 1e-5f)
        assertEquals(at.second, moved.nodes[1].y, 1e-6f)
        assertEquals(0.6f + 0.05f to 0.8f, CurveHit.positionOf(curve, CurveHit.Target(CurveHit.Kind.HANDLE_OUT, 2)))
        assertNull(CurveHit.positionOf(curve, CurveHit.Target(CurveHit.Kind.NODE, 7)))
    }

    @Test fun nodeAtForTapAndDelete() {
        assertEquals(1, CurveHit.nodeAt(nodes, p(410f, 160f), reach))
        assertEquals(-1, CurveHit.nodeAt(nodes, p(600f, 300f), reach))
    }

    // ---------------------------------------------------------------- имена рисунков

    @Test fun newDrawingDoesNotOverwriteFileKeptByUndo() {
        // было 3 рисунка, последний удалён «Удалить кадр»: файл m5_c3.png ещё на диске (его вернёт «Отменить»)
        val cells = listOf(FrameCell(0, "assets/m5_c1.png", 2), FrameCell(2, "assets/m5_c2.png", 2))
        val onDisk = setOf("m5_c1.png", "m5_c2.png", "m5_c3.png")
        val old = "m5_c${cells.size + 1}.png"
        assertTrue("старое имя совпадало с удалённым рисунком", old in onDisk)
        val name = CellNames.next(5, cells, { it in onDisk })
        assertEquals("m5_c4.png", name)
    }

    @Test fun twoQuickTapsGetDifferentNames() {
        val cells = listOf(FrameCell(0, "assets/m7_c1.png", 2))
        val inFlight = HashSet<String>()
        val a = CellNames.next(7, cells, { it in inFlight }).also { inFlight += it }
        val b = CellNames.next(7, cells, { it in inFlight }).also { inFlight += it }
        assertNotEquals(a, b)
    }

    @Test fun exactFileNameMatchDoesNotConfuseLayers() {
        // у слоя 5 рисунок слоя 15 (после дубля): имя сравнивается целиком, путь не важен
        val cells = listOf(FrameCell(0, "assets/m15_c1.png", 2))
        assertEquals("m5_c2.png", CellNames.next(5, cells, { false }))
        assertEquals("m5_c3.png", CellNames.next(5, listOf(FrameCell(0, "m5_c2.png", 2)), { false }))
        val own = listOf(FrameCell(0, "assets/m5_c2.png", 2))
        assertEquals("m5_c3.png", CellNames.next(5, own, { false }))
    }

    @Test fun exhaustedNumbersFallBackToUniqueSaltedName() {
        var k = 0
        val name = CellNames.next(3, emptyList(), { it.matches(Regex("m3_c\\d+\\.png")) }, salt = { "s${k++}" })
        assertEquals("m3_cs0.png", name)
    }

    // ---------------------------------------------------------------- проигрывание сцены

    private val scene = SceneRange(1, "A", 10, 20)

    @Test fun playheadOutsideSceneStartsFromSceneStart() {
        assertEquals(10, SceneMath.playStart(3, scene, loop = true))
        assertEquals(10, SceneMath.playStart(25, scene, loop = true))
        assertEquals(10, SceneMath.playStart(25, scene, loop = false))
        assertEquals(14, SceneMath.playStart(14, scene, loop = false))
        assertEquals(19, SceneMath.playStart(19, scene, loop = true))
        assertEquals(10, SceneMath.playStart(19, scene, loop = false))
        // раньше старт с плейхеда за сценой без цикла сразу давал последний кадр (и остановку)
        assertEquals(19, SceneMath.playFrame(0, 25, scene, false))
        assertEquals(10, SceneMath.playFrame(0, SceneMath.playStart(25, scene, false), scene, false))
        assertEquals(10, SceneMath.playStart(5, SceneRange(2, "B", 10, 10), true))
    }

    @Test fun sceneIsClampedToProjectLength() {
        assertSame(scene, SceneMath.clampTo(scene, 100))
        assertEquals(15, SceneMath.clampTo(scene, 15)!!.end)
        assertNull(SceneMath.clampTo(scene, 10))
        assertNull(SceneMath.clampTo(scene, 0))
        val clamped = SceneMath.clampTo(scene, 15)!!
        for (e in 0L..40L) assertTrue(SceneMath.playFrame(e, 12, clamped, true) in 10..14)
    }

    // ---------------------------------------------------------------- 32-битные устройства

    @Test fun textureBudgetIsCappedFor32BitProcess() {
        val gb = 1024L * 1024L * 1024L
        val b64 = TextureBudget.compute(8 * gb, 6 * gb, false, 8192)
        val b32 = TextureBudget.compute(8 * gb, 6 * gb, false, 8192, is64Bit = false)
        assertTrue(b64 > TextureBudget.MAX_32BIT)
        assertEquals(TextureBudget.MAX_32BIT, b32)
        // маленькое устройство: 32 бита ничего не меняют, нижний предел сохраняется
        assertEquals(TextureBudget.compute(2 * gb, gb, true, 4096), TextureBudget.compute(2 * gb, gb, true, 4096, is64Bit = false))
        assertTrue(TextureBudget.compute(gb, 100L * 1024 * 1024, true, 2048, is64Bit = false) >= TextureBudget.MIN)
        assertNotNull(b32)
    }
}
