package com.vibetoon

import com.vibetoon.domain.anim.AnimationTrack
import com.vibetoon.domain.anim.EffectTracks
import com.vibetoon.domain.anim.Keyframe
import com.vibetoon.domain.anim.TrackGroups
import com.vibetoon.domain.perf.CellCachePolicy
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.FrameMath
import com.vibetoon.domain.project.FrameRipple
import com.vibetoon.domain.ui.TimelineRows
import com.vibetoon.domain.ui.VectorGlyphs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * 0.3.3: покадровая дорожка выше обычной (попадание пальцем и перетаскивание по строкам разной высоты), ручки красной
 * рамки рисунка (длина справа, начало слева), предзагрузка рисунков вокруг плейхеда, звезда ключей эффектов и
 * векторный значок кальки.
 */
class Release033TimelineTest {
    private val d = 2f   // плотность экрана
    private fun offs(vararg cell: Boolean) = TimelineRows.offsets(FloatArray(cell.size) { TimelineRows.heightDp(cell[it]) * d })

    @Test fun cellRowIsTallerAndHitTestingFollowsHeights() {
        assertTrue(TimelineRows.CELL_ROW_DP >= TimelineRows.ROW_DP * 2.5f)
        val o = offs(false, true, false)
        assertEquals(4, o.size)
        assertEquals((28f + 84f + 28f) * d, o[3], 1e-3f)
        assertEquals(0, TimelineRows.indexAt(0f, o))
        assertEquals(0, TimelineRows.indexAt(28f * d - 0.1f, o))
        assertEquals(1, TimelineRows.indexAt(28f * d, o))
        assertEquals(1, TimelineRows.indexAt(28f * d + 80f * d, o))    // раньше это была бы строка 3
        assertEquals(2, TimelineRows.indexAt(o[3] - 1f, o))
        assertNull(TimelineRows.indexAt(o[3], o))
        assertNull(TimelineRows.indexAt(-1f, o))
        assertNull(TimelineRows.indexAt(Float.NaN, o))
        assertNull(TimelineRows.indexAt(5f, TimelineRows.offsets(FloatArray(0))))
        assertEquals((28f + 42f) * d, TimelineRows.center(1, o), 1e-3f)
        assertTrue(TimelineRows.center(5, o).isNaN())
        assertEquals(28f * d, TimelineRows.top(1, o), 0f)
        // мусорные высоты не ломают накопление
        val bad = TimelineRows.offsets(floatArrayOf(10f, Float.NaN, -5f, 10f))
        assertEquals(20f, bad[4], 0f)
    }

    @Test fun dragTargetMatchesOldRuleForEqualRowsAndHandlesTallRow() {
        val eq = offs(false, false, false, false, false)
        val row = 28f * d
        for (start in 0..4) for (dy in listOf(-200f, -row * 1.4f, -row * 0.6f, -10f, 0f, 10f, row * 0.6f, row * 1.6f, 500f)) {
            val old = (start + Math.round(dy / row)).coerceIn(0, 4)
            assertEquals("start=$start dy=$dy", old, TimelineRows.targetIndex(start, dy, eq, 5))
        }
        val tall = offs(false, true, false)
        // с первой строки вниз на 60 dp - середина высокой строки
        assertEquals(1, TimelineRows.targetIndex(0, 60f * d, tall, 3))
        // с высокой строки на 30 dp вниз - всё ещё она (её половина - 42 dp)
        assertEquals(1, TimelineRows.targetIndex(1, 30f * d, tall, 3))
        assertEquals(2, TimelineRows.targetIndex(1, 50f * d, tall, 3))
        assertEquals(0, TimelineRows.targetIndex(2, -9999f, tall, 3))
        assertEquals(0, TimelineRows.targetIndex(0, Float.POSITIVE_INFINITY, tall, 3))   // не число - на месте
        assertEquals(0, TimelineRows.targetIndex(0, Float.NaN, tall, 3))
        assertEquals(7, TimelineRows.targetIndex(7, 10f, tall, 3))        // строки нет - без изменений
        assertEquals(28f * d + 5f + 12f, TimelineRows.contentPos(1, tall, 5f, 12f), 1e-3f)
    }

    // ---- ручки рамки рисунка ----

    private val cells = listOf(FrameCell(0, "a.png", 4), FrameCell(6, "b.png", 3), FrameCell(9, "c.png", 0))

    @Test fun edgeHandlePicksNearestEdge() {
        assertEquals(1, FrameRipple.edgeHandle(101f, 100f, 200f, 12f))
        assertEquals(2, FrameRipple.edgeHandle(195f, 100f, 200f, 12f))
        assertNull(FrameRipple.edgeHandle(150f, 100f, 200f, 12f))
        assertEquals(2, FrameRipple.edgeHandle(105f, 100f, 110f, 12f))        // узкий рисунок: при равенстве - правая
        assertNull(FrameRipple.edgeHandle(Float.NaN, 100f, 200f, 12f))
        assertNull(FrameRipple.edgeHandle(100f, 100f, 200f, 0f))
    }

    @Test fun draggedLengthClamps() {
        assertEquals(6, FrameRipple.draggedLength(4, 2, 48))
        assertEquals(1, FrameRipple.draggedLength(4, -10, 48))
        assertEquals(48, FrameRipple.draggedLength(4, 1000, 48))
        assertEquals(1, FrameRipple.draggedLength(Int.MIN_VALUE, Int.MIN_VALUE, 48))
    }

    @Test fun rightHandleLengthensAndShiftsFollowing() {
        // правая ручка идёт через FrameRipple.resize: удлинение сдвигает следующие рисунки
        val e = FrameRipple.resize(cells, 0, 8, 20, 1000)!!
        assertEquals(8, e.cells.first { it.file == "a.png" }.hold)
        assertEquals(8, e.cells.first { it.file == "b.png" }.start)
    }

    @Test fun leftHandleMovesStartKeepsEndAndRespectsNeighbours() {
        // b: [6, 9); слева пустой промежуток [4, 6) после a (длина 4)
        val grown = FrameRipple.resizeStart(cells, 6, 2, 20, 1000)!!
        val b = grown.cells.first { it.file == "b.png" }
        assertEquals(4, b.start)                       // не заходит на a
        assertEquals(5, b.hold)                        // конец 9 на месте
        assertEquals(9, FrameMath.end(grown.cells, b, 20))
        assertEquals(4, grown.target)
        // вправо - не короче 1 кадра
        val shrunk = FrameRipple.resizeStart(cells, 6, 50, 20, 1000)!!
        val b2 = shrunk.cells.first { it.file == "b.png" }
        assertEquals(8, b2.start); assertEquals(1, b2.hold)
        // предел длины
        val capped = FrameRipple.resizeStart(cells, 6, 0, 20, 1000, maxHold = 4)!!
        assertEquals(5, capped.cells.first { it.file == "b.png" }.start)
        // первый рисунок - не раньше кадра 0
        val first = FrameRipple.resizeStart(listOf(FrameCell(3, "x.png", 2)), 3, -5, 20, 1000)!!
        assertEquals(0, first.cells[0].start); assertEquals(5, first.cells[0].hold)
        // нечего менять / нет рисунка / вплотную к предыдущему
        assertNull(FrameRipple.resizeStart(cells, 6, 6, 20, 1000))
        assertNull(FrameRipple.resizeStart(cells, 5, 2, 20, 1000))
        val tight = listOf(FrameCell(0, "a.png"), FrameCell(3, "b.png", 2))
        assertNull(FrameRipple.resizeStart(tight, 3, 1, 20, 1000))
        assertNull(FrameRipple.resizeStart(cells, 6, 2, 0, 1000))
        // рисунок без своей длины (до следующего) получает явную длину, конец тот же
        val c = FrameRipple.resizeStart(cells, 9, 7, 20, 1000)
        assertNull("слева от c вплотную b - некуда", c)
    }

    // ---- предзагрузка ----

    @Test fun prefetchAroundInterleavesNearestFirst() {
        val cs = (0 until 10).map { FrameCell(it * 2, "f$it.png") }
        val around = CellCachePolicy.prefetchAround(cs, 10, 1, 3, 2, false)   // активный f5
        assertEquals(listOf("f6.png", "f4.png", "f7.png", "f3.png", "f8.png"), around)
        val back = CellCachePolicy.prefetchAround(cs, 10, -1, 2, 1, false)
        assertEquals(listOf("f4.png", "f6.png", "f3.png"), back)
        // у края без цикла - только то, что есть; повторов нет
        assertEquals(listOf("f1.png", "f2.png"), CellCachePolicy.prefetchAround(cs, 0, 1, 2, 2, false))
        assertTrue(CellCachePolicy.prefetchAround(cs.take(1), 0, 1, 3, 3, false).isEmpty())
        val rep = listOf(FrameCell(0, "a.png"), FrameCell(1, "b.png"), FrameCell(2, "a.png"), FrameCell(3, "b.png"))
        assertEquals(listOf("b.png"), CellCachePolicy.prefetchAround(rep, 2, 1, 3, 3, true))
        assertTrue(CellCachePolicy.prefetchAround(cs, 10, 1, -1, -1, false).isEmpty())
    }

    @Test fun behindDepthOnlyWhenScrubbing() {
        assertEquals(0, CellCachePolicy.behindDepth(4, playing = true))
        assertEquals(2, CellCachePolicy.behindDepth(4, playing = false))
        assertEquals(1, CellCachePolicy.behindDepth(1, playing = false))
        assertEquals(0, CellCachePolicy.behindDepth(0, playing = false))
    }

    // ---- ключи эффектов и значки ----

    @Test fun effectFramesAreOnlyEffectTrackKeys() {
        val layer = 3
        val k = { f: Int -> Keyframe(f, 0f, 0f, 1f, 1f, 0f) }
        val fx = EffectTracks.id(layer, 1, 2)
        val tracks = mapOf(
            layer to AnimationTrack(layer, listOf(k(0), k(10))),
            fx to AnimationTrack(fx, listOf(k(5), k(10))),
            EffectTracks.id(4, 0, 0) to AnimationTrack(EffectTracks.id(4, 0, 0), listOf(k(7)))   // другой слой
        )
        assertEquals(setOf(5, 10), TrackGroups.effectFrames(layer, tracks))
        assertEquals(setOf(0, 5, 10), TrackGroups.frames(layer, tracks))         // общий список ключей не изменился
        assertTrue(TrackGroups.effectFrames(-1, tracks).isEmpty())
        assertTrue(TrackGroups.effectFrames(9, tracks).isEmpty())
    }

    @Test fun fxStarGeometry() {
        val s = VectorGlyphs.fxStar(10f, 20f, 8f)
        assertEquals(16, s.size)                     // 4 луча: 8 вершин
        assertEquals(10f, s[0], 1e-4f); assertEquals(12f, s[1], 1e-4f)   // первый луч вверх
        for (i in 0 until 8) {
            val r = hypot(s[i * 2] - 10f, s[i * 2 + 1] - 20f)
            assertEquals(if (i % 2 == 0) 8f else 8f * 0.38f, r, 1e-3f)
        }
        assertEquals(24 * 2, VectorGlyphs.fxStar(0f, 0f, 1f, rays = 99).size)   // не больше 12 лучей
        val z = VectorGlyphs.fxStar(1f, 1f, Float.NaN)
        assertTrue(z.all { it == 1f })
    }

    @Test fun onionIconIsThreeSheetsInsideViewport() {
        val lines = VectorGlyphs.onionSkin
        assertTrue(lines.size >= 6)
        for (l in lines) {
            assertTrue(l.size >= 4 && l.size % 2 == 0)
            for (v in l) assertTrue(v.isFinite() && v in 0f..VectorGlyphs.VIEWPORT)
        }
        // верхний лист замкнут
        val top = lines[0]
        assertEquals(top[0], top[top.size - 2], 1e-4f); assertEquals(top[1], top[top.size - 1], 1e-4f)
        // три листа: верх, середина, низ - один под другим
        assertTrue(lines[2].let { l -> (1 until l.size step 2).maxOf { l[it] } } > top.let { l -> (1 until l.size step 2).maxOf { l[it] } })
        assertTrue(lines[7].let { l -> (1 until l.size step 2).maxOf { l[it] } } > lines[2].let { l -> (1 until l.size step 2).maxOf { l[it] } })
    }
}
