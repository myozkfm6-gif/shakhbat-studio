package com.vibetoon

import com.vibetoon.domain.anim.AnimationTrack
import com.vibetoon.domain.anim.Channels
import com.vibetoon.domain.anim.EasingType
import com.vibetoon.domain.anim.EffectTracks
import com.vibetoon.domain.anim.KeyFollow
import com.vibetoon.domain.anim.Keyframe
import com.vibetoon.domain.anim.MeshMath
import com.vibetoon.domain.anim.PuppetMath
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.FrameGroup
import com.vibetoon.domain.project.FrameRipple
import com.vibetoon.domain.project.TimeKey
import com.vibetoon.domain.project.VolKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.7.7 (дополнение, без смены версии): ключи привязаны к своему рисунку / плашке, а не висят на кадрах таймлайна.
 * Перенос рисунка (одного, обмен местами, группы), сдвиг следующих («+ Кадр», «−/+» длины, ручки рамки, подтяжка) и
 * перенос плашки слоя везут ключи всех дорожек слоя - трансформации, эффектов, сетки, пинов - с сохранением
 * относительных позиций, плавности, кривых, циклов и раздельных ключей; остальные ключи и другие слои не трогаются.
 */
class Release077KeyFollowTest {
    private val layer = 7
    private val other = 8
    private val maxDur = 100_000
    private val fxId = EffectTracks.id(layer, 1, 2)
    private val meshId = MeshMath.vertexId(layer, 3)
    private val pinId = PuppetMath.pinId(layer, 0)
    private val loopCurve = listOf(-3f, 1f, 4f, 0.25f, 0.7f, 1f, 2f, 0f, 0f, 1f, 1f)

    private fun key(f: Int, v: Float = f.toFloat(), mask: Int = Channels.ALL, easing: EasingType = EasingType.LINEAR,
                    curve: List<Float>? = null, cc: Map<Int, List<Float>>? = null) =
        Keyframe(f, v, -v, 1f, 1f, 0f, 1f, easing, curve, mask, cc)

    private fun tracks(vararg pairs: Pair<Int, List<Keyframe>>) = pairs.associate { (id, k) -> id to AnimationTrack(id, k) }
    private fun frames(t: Map<Int, AnimationTrack>, id: Int) = t[id]!!.keys.map { it.frame }

    // A [0,4) B [4,8) C [8,12) D [12, конец 20) - у рисунков своя длина, кроме последнего
    private val cells = listOf(FrameCell(0, "a", 4), FrameCell(4, "b", 4), FrameCell(8, "c", 4), FrameCell(12, "d"))
    private val dur = 20

    // ---------------------------------------------------------------- перенос рисунка

    @Test fun movedDrawingCarriesItsKeysOnEveryTrack() {
        val t0 = tracks(layer to listOf(key(0), key(4), key(6), key(12)), fxId to listOf(key(5), key(9)),
            meshId to listOf(key(4), key(7)), pinId to listOf(key(6)), other to listOf(key(4), key(6)))
        val edit = FrameRipple.move(cells, 4, 15, dur, maxDur)!!   // B -> кадр 15
        val t = KeyFollow.followCells(t0, layer, cells, dur, edit.cells, edit.duration)
        // ключи B (4, 6 / 5 / 4, 7 / 6) - на 15, 17 / 16 / 15, 18 / 17: та же разница 11, относительные позиции целы
        assertEquals(listOf(0, 12, 15, 17), frames(t, layer).sorted())
        assertEquals(listOf(9, 16), frames(t, fxId))
        assertEquals(listOf(15, 18), frames(t, meshId))
        assertEquals(listOf(17), frames(t, pinId))
        // другой слой не тронут (тот же объект дорожки)
        assertSame(t0[other], t[other])
    }

    @Test fun keyKeepsEasingCurveLoopMaskAndChannelCurves() {
        val k = key(5, 3f, mask = Channels.bit(Channels.ROTATION), easing = EasingType.EASE_IN_OUT, curve = loopCurve,
            cc = mapOf(Channels.X to listOf(2f, 0f, 0f, 0f, 0f, 0.3f, 0f, 1f, 1f, 0f, 0f, 0f, 0f)))
        val t0 = tracks(layer to listOf(key(0), k))
        val edit = FrameRipple.move(cells, 4, 15, dur, maxDur)!!
        val moved = KeyFollow.followCells(t0, layer, cells, dur, edit.cells, edit.duration)[layer]!!.keys.first { it.frame == 16 }
        assertEquals(k.copy(frame = 16), moved)
        assertTrue(moved.split)
    }

    @Test fun swapMovesBothDrawingsKeys() {
        val t0 = tracks(layer to listOf(key(1, 10f), key(5, 50f), key(6, 60f)))
        val edit = FrameRipple.move(cells, 0, 4, dur, maxDur)!!   // A на начало B - меняются местами
        val t = KeyFollow.followCells(t0, layer, cells, dur, edit.cells, edit.duration)
        val byFrame = t[layer]!!.keys.associate { it.frame to it.dx }
        assertEquals(mapOf(5 to 10f, 1 to 50f, 2 to 60f), byFrame)
    }

    @Test fun groupMoveCarriesKeysOfAllPickedDrawings() {
        val t0 = tracks(layer to listOf(key(0), key(5), key(9), key(13)), fxId to listOf(key(8)))
        val r = FrameGroup.move(cells, setOf(4, 8), 3, dur, maxDur)!!
        val t = KeyFollow.followCells(t0, layer, cells, dur, r.edit.cells, r.edit.duration)
        val starts = r.edit.cells.associate { it.file to it.start }
        val shiftB = starts.getValue("b") - 4
        assertEquals(3, shiftB)
        assertTrue(frames(t, layer).containsAll(listOf(0, 5 + shiftB, 9 + (starts.getValue("c") - 8))))
        assertEquals(listOf(8 + (starts.getValue("c") - 8)), frames(t, fxId))
        // D сдвинулся, если группа на него встала - его ключ вместе с ним
        assertTrue(13 + (starts.getValue("d") - 12) in frames(t, layer))
    }

    @Test fun movingBackRestoresKeysExactly() {
        val t0 = tracks(layer to listOf(key(0), key(4), key(6, easing = EasingType.STEP), key(13)), fxId to listOf(key(5)))
        val e1 = FrameRipple.move(cells, 4, 16, dur, maxDur)!!
        val t1 = KeyFollow.followCells(t0, layer, cells, dur, e1.cells, e1.duration)
        val e2 = FrameRipple.move(e1.cells, 16, 4, e1.duration, maxDur)!!
        val t2 = KeyFollow.followCells(t1, layer, e1.cells, e1.duration, e2.cells, e2.duration)
        assertEquals(t0.mapValues { it.value.keys }, t2.mapValues { it.value.keys })
    }

    @Test fun keysOutsideMovedDrawingStayPut() {
        val gap = listOf(FrameCell(2, "a", 3), FrameCell(10, "b", 2))   // ключи до первого рисунка и в промежутке
        val t0 = tracks(layer to listOf(key(0), key(3), key(7), key(10), key(11)))
        val edit = FrameRipple.move(gap, 10, 14, 20, maxDur)!!
        val t = KeyFollow.followCells(t0, layer, gap, 20, edit.cells, edit.duration)
        assertEquals(listOf(0, 3, 7, 14, 15), frames(t, layer))
        // ничего не переехало - дорожки те же объекты
        assertSame(t0, KeyFollow.followCells(t0, layer, gap, 20, gap, 20))
    }

    // ---------------------------------------------------------------- сдвиг следующих и длина

    @Test fun insertAfterShiftsKeysOfFollowingDrawings() {
        val t0 = tracks(layer to listOf(key(1), key(5), key(9), key(14)))
        val edit = FrameRipple.insertAfter(cells, 4, "new", 2, dur, maxDur)!!   // новый рисунок за B, C и D едут на 2
        val t = KeyFollow.followCells(t0, layer, cells, dur, edit.cells, edit.duration)
        assertEquals(listOf(1, 5, 11, 16), frames(t, layer))
    }

    @Test fun lengtheningStretchesOwnKeysAndShiftsFollowing() {
        val t0 = tracks(layer to listOf(key(4), key(6), key(9), key(12)))
        val edit = FrameRipple.resize(cells, 4, 8, dur, maxDur)!!   // B: 4 -> 8 кадров
        val t = KeyFollow.followCells(t0, layer, cells, dur, edit.cells, edit.duration)
        // первый кадр B остаётся первым, середина - на середине; C и D - на 4 кадра дальше
        assertEquals(listOf(4, 8, 13, 16), frames(t, layer))
    }

    @Test fun shorteningWithPullKeepsKeysInsideTheirDrawing() {
        val t0 = tracks(layer to listOf(key(4), key(5), key(7), key(8), key(10)))
        val edit = FrameRipple.resize(cells, 4, 2, dur, maxDur, pull = true)!!   // B: 4 -> 2, C и D подтягиваются
        val t = KeyFollow.followCells(t0, layer, cells, dur, edit.cells, edit.duration)
        val f = frames(t, layer)
        val c = edit.cells.first { it.file == "c" }.start
        assertEquals(6, c)
        // ключи B сжаты в [4, 6), ключи C - с ним на 6 и 8; ни один ключ B не зашёл в C
        assertTrue(f.filter { it < c }.all { it in 4 until 6 })
        assertTrue(f.containsAll(listOf(6, 8)))
        assertEquals(f.distinct(), f)
    }

    @Test fun leftHandleKeepsStartKeyOnTheDrawingStart() {
        val t0 = tracks(layer to listOf(key(4), key(7)))
        val edit = FrameRipple.resizeStart(cells, 4, 6, dur, maxDur)!!   // B начинается с 6, конец 8 на месте
        val t = KeyFollow.followCells(t0, layer, cells, dur, edit.cells, edit.duration)
        assertEquals(listOf(6, 7), frames(t, layer))
    }

    @Test fun movedDrawingDoesNotOverwriteNeighbourKeys() {
        // рисунки без своей длины: B [5,10) переносим на 12 - до C (15) только 3 кадра; ключи C не тронуты
        val open = listOf(FrameCell(0, "a"), FrameCell(5, "b"), FrameCell(15, "c"))
        val t0 = tracks(layer to listOf(key(5, 1f), key(9, 2f), key(15, 3f), key(16, 4f)))
        val edit = FrameRipple.move(open, 5, 12, 30, maxDur)!!
        val t = KeyFollow.followCells(t0, layer, open, 30, edit.cells, edit.duration)
        val by = t[layer]!!.keys.associate { it.frame to it.dx }
        assertEquals(3f, by[15]); assertEquals(4f, by[16])
        assertEquals(1f, by[12])
        assertTrue(by.filterValues { it == 2f }.keys.single() in 12 until 15)
    }

    // ---------------------------------------------------------------- плашка слоя

    @Test fun clipMoveShiftsEveryKeyOfTheLayer() {
        val t0 = tracks(layer to listOf(key(2), key(10, curve = loopCurve)), fxId to listOf(key(3)), meshId to listOf(key(10)),
            other to listOf(key(2)))
        val t = KeyFollow.shiftLayers(t0, listOf(layer), 5)
        assertEquals(listOf(7, 15), frames(t, layer))
        assertEquals(listOf(8), frames(t, fxId))
        assertEquals(listOf(15), frames(t, meshId))
        assertEquals(loopCurve, t[layer]!!.keys[1].curve)
        assertSame(t0[other], t[other])
        // обратно - в точности
        assertEquals(t0.mapValues { it.value.keys }, KeyFollow.shiftLayers(t, listOf(layer), -5).mapValues { it.value.keys })
        assertSame(t0, KeyFollow.shiftLayers(t0, listOf(layer), 0))
    }

    @Test fun clipMoveShiftsVolumeAndSymbolTimeKeys() {
        assertEquals(listOf(VolKey(8, 1f), VolKey(13, 0.2f)), KeyFollow.shiftVolume(listOf(VolKey(5, 1f), VolKey(10, 0.2f)), 3))
        assertEquals(listOf(TimeKey(1, 4)), KeyFollow.shiftTime(listOf(TimeKey(4, 4)), -3))
    }

    // ---------------------------------------------------------------- проводка в редакторе

    private val vm by lazy { File("src/main/java/com/vibetoon/ui/MainViewModel.kt").readText() }
    private fun body(sig: String): String { val i = vm.indexOf(sig); assertTrue(sig, i >= 0); return vm.substring(i, vm.indexOf("\n    }\n", i)) }

    @Test fun editorWiresKeysToDrawingsAndClipsInTheSameUndoStep() {
        val edit = body("private fun commitCellEdit(")
        assertTrue("после записи Undo", edit.indexOf("checkpoint(") < edit.indexOf("followCellKeys(id, oldCells, oldDuration, edit.cells)"))
        val cellsBody = body("private fun commitCells(")
        assertTrue(cellsBody.indexOf("checkpoint(") < cellsBody.indexOf("followCellKeys(id, oldCells, duration(), cells)"))
        val follow = body("private fun followCellKeys(")
        assertTrue(follow.contains("KeyFollow.followCells(anim.tracks, id, old, oldDuration, new, duration())"))
        val move = body("fun moveClipTo(id: Int, newStart: Int)")
        assertTrue(move.indexOf("checkpoint(\"clipmove\$id\")") < move.indexOf("followClipKeys(before.keys, delta)"))
        val clip = body("private fun followClipKeys(")
        assertTrue("покадровый слой - ключи у рисунков", clip.contains("cells.isNullOrEmpty()"))
        assertTrue(clip.contains("KeyFollow.shiftLayers(anim.tracks, layers, delta)") && clip.contains("shiftVolume") && clip.contains("shiftTime"))
        // перенос рисунка, группа, длина и вставка идут через commitCellEdit - ключи едут во всех этих правках
        for (s in listOf("fun moveFrameCell(", "private fun moveFrameGroup(", "fun resizeFrameCell(")) {
            val b = body(s)
            assertTrue(s, b.contains("commitCellEdit(") || b.contains("commitGroup(") || b.contains("moveFrameGroup("))
        }
        assertFalse(body("fun moveFrameCell(").contains("_animation.value ="))
    }

    @Test fun docsMentionKeysFollowing() {
        val log = File("../docs/CHANGELOG_RU.md").readText()
        assertTrue(log.contains("Ключи едут вместе с рисунком"))
        assertTrue(File("../docs/testing/TESTING_GUIDE_RU.md").readText().contains("## 129."))
        // 0.7.8: версия - 0.7.7 или новее
        assertTrue(Regex("versionName = \"0\\.(7\\.([7-9]|\\d\\d)|[89]\\.\\d+)\"").containsMatchIn(File("build.gradle.kts").readText()))
    }
}
