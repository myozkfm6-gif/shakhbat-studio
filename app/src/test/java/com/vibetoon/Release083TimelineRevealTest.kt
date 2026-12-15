package com.vibetoon

import com.vibetoon.domain.anim.AnimationTrack
import com.vibetoon.domain.anim.KeyFollow
import com.vibetoon.domain.anim.KeyMode
import com.vibetoon.domain.anim.Keyframe
import com.vibetoon.domain.anim.TimelineReveal
import com.vibetoon.domain.anim.TrackGroups
import com.vibetoon.domain.input.ClipEdgeGate
import com.vibetoon.domain.model.LayerTree
import com.vibetoon.domain.project.Clip
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.FrameMath
import com.vibetoon.domain.project.FrameRipple
import com.vibetoon.nativebridge.LayerInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.8.3: после проверки 0.8.2 на устройстве - созданные и изменённые слои и рисунки сразу и точно видны на таймлайне
 * ([TimelineReveal]: плашка растёт до нового рисунка, новый слой раскрывает свёрнутые папки, «Режим ключей» не прячет
 * покадровые и выбранные слои, полоски рисунков после сдвига маркеров формы), сквозные сценарии «несколько слоёв +
 * покадровая + ключи», защита плашек от случайного касания ([ClipEdgeGate]) и проводка в UI/ViewModel.
 */
class Release083TimelineRevealTest {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun src(path: String) = file("src/main/$path").readText()
    private fun kt(path: String) = src("java/com/vibetoon/$path")
    private val vm by lazy { kt("ui/MainViewModel.kt") }
    private val tl by lazy { kt("ui/timeline/TimelinePanel.kt") }

    private fun body(text: String, head: String): String {
        val i = text.indexOf(head)
        assertTrue("нет $head", i >= 0)
        var depth = 0
        var j = text.indexOf('{', i)
        val start = j
        while (j < text.length) {
            when (text[j]) { '{' -> depth++; '}' -> { depth--; if (depth == 0) return text.substring(start, j + 1) } }
            j++
        }
        return text.substring(start)
    }

    private fun layer(id: Int, parent: Int = -1, kind: Int = 0) = LayerInfo(id, "L$id", 0, 0, if (kind == 0) 10 else 0, if (kind == 0) 10 else 0, 1f, true, kind, parent, "norm", false)
    private fun key(f: Int, x: Float = 0f) = Keyframe(f, x, 0f, 1f, 1f, 0f)

    // ---------------------------------------------------------------- плашка растёт до нового рисунка

    @Test fun coverClipGrowsEndToNewDrawingBehindPlate() {
        val plate = Clip(10, 30)
        val grown = TimelineReveal.coverClip(plate, 30, 32, 100)
        assertEquals(Clip(10, 32), grown)
        assertTrue(grown!!.visibleAt(30) && grown.visibleAt(31))
    }

    @Test fun coverClipGrowsStartWhenDrawingBeforePlate() {
        assertEquals(Clip(4, 30), TimelineReveal.coverClip(Clip(10, 30), 4, 6, 100))
    }

    @Test fun coverClipLeavesVisibleRangeAndBadInputAlone() {
        val plate = Clip(10, 30)
        assertNull(TimelineReveal.coverClip(plate, 12, 20, 100))
        assertNull(TimelineReveal.coverClip(plate, 10, 30, 100))
        assertNull(TimelineReveal.coverClip(plate, 40, 40, 100))   // пустой отрезок
        assertNull(TimelineReveal.coverClip(plate, 40, 42, 0))     // нет проекта
    }

    @Test fun coverClipSkipsRetimedPlates() {
        // скорость, реверс, стоп-кадр, цикл: кадр проекта не равен кадру рисунка - плашку не трогаем
        assertNull(TimelineReveal.coverClip(Clip(10, 30, speed = 2f), 30, 32, 100))
        assertNull(TimelineReveal.coverClip(Clip(10, 30, reverse = true), 30, 32, 100))
        assertNull(TimelineReveal.coverClip(Clip(10, 30, freeze = true), 30, 32, 100))
        assertNull(TimelineReveal.coverClip(Clip(10, 30, loop = true), 30, 32, 100))
    }

    @Test fun coverClipOnlyIfStartOutsideKeepsDrawingsStartedInside() {
        val plate = Clip(10, 30)
        assertNull(TimelineReveal.coverClip(plate, 28, 40, 100, onlyIfStartOutside = true))
        assertEquals(Clip(10, 40), TimelineReveal.coverClip(plate, 28, 40, 100))
        assertEquals(Clip(10, 37), TimelineReveal.coverClip(plate, 35, 37, 100, onlyIfStartOutside = true))
    }

    @Test fun coverClipStaysInsideProjectAndKeepsFields() {
        val plate = Clip(10, 30, keySpeed = 0.5f, offset = 3)
        val g = TimelineReveal.coverClip(plate, 95, 140, 100)!!
        assertEquals(10, g.start); assertEquals(100, g.end)
        assertEquals(0.5f, g.keySpeed, 0f); assertEquals(3, g.offset)
    }

    @Test fun cellRangeUsesOwnHoldNextDrawingOrFallback() {
        val cells = listOf(FrameCell(0, "a"), FrameCell(10, "b", hold = 3), FrameCell(20, "c"))
        assertEquals(listOf(10, 13), TimelineReveal.cellRange(cells, 11, 100, 2)!!.toList())
        assertEquals(listOf(0, 2), TimelineReveal.cellRange(cells, 1, 100, 2)!!.toList())     // до следующего - не дальше запаса
        assertEquals(listOf(0, 10), TimelineReveal.cellRange(cells, 1, 100, 50)!!.toList())   // до следующего рисунка
        assertEquals(listOf(20, 22), TimelineReveal.cellRange(cells, 25, 100, 2)!!.toList())  // последний без длины - не до конца проекта
        assertNull(TimelineReveal.cellRange(emptyList(), 0, 100, 2))
    }

    // ---------------------------------------------------------------- новый слой и свёрнутые папки

    @Test fun newIdsIgnoreFirstBuildAndFindCreatedLayers() {
        assertTrue(TimelineReveal.newIds(emptySet(), listOf(1, 2, 3)).isEmpty())
        assertEquals(setOf(4), TimelineReveal.newIds(setOf(1, 2, 3), listOf(1, 2, 3, 4)))
        assertTrue(TimelineReveal.newIds(setOf(1, 2, 3), listOf(1, 3)).isEmpty())
    }

    @Test fun expandForOpensEveryCollapsedAncestorOfNewLayer() {
        val layers = listOf(layer(1, kind = 2), layer(2, parent = 1, kind = 2), layer(3, parent = 2), layer(4, kind = 2), layer(5, parent = 4))
        val collapsed = setOf(1, 2, 4)
        assertEquals(setOf(4), TimelineReveal.expandFor(setOf(3), layers, collapsed))
        // строка нового слоя видна в дереве таймлайна (раньше - спрятана в свёрнутой папке)
        assertFalse(LayerTree.flatten(layers, collapsed).any { it.layer.id == 3 })
        assertTrue(LayerTree.flatten(layers, TimelineReveal.expandFor(setOf(3), layers, collapsed)).any { it.layer.id == 3 })
    }

    @Test fun expandForKeepsSameSetWhenNothingToOpenAndSurvivesCycles() {
        val layers = listOf(layer(1, kind = 2), layer(2, parent = 1))
        val collapsed = setOf(9)
        assertSame(collapsed, TimelineReveal.expandFor(setOf(2), layers, collapsed))
        val empty = emptySet<Int>()
        assertSame(empty, TimelineReveal.expandFor(setOf(2), layers, empty))
        val cyc = listOf(layer(1, parent = 2, kind = 2), layer(2, parent = 1, kind = 2), layer(3, parent = 1))
        assertTrue(TimelineReveal.expandFor(setOf(3), cyc, setOf(1, 2)).isEmpty())
    }

    // ---------------------------------------------------------------- «Режим ключей»

    @Test fun keyModeShowsFrameByFrameAndSelectedLayers() {
        val layers = listOf(layer(1, kind = 1), layer(2, parent = 1), layer(3), layer(4), layer(5))
        val rows = LayerTree.flatten(layers, emptySet())
        val keyed = setOf(3)
        assertEquals(setOf(3), KeyMode.rows(rows, keyed).map { it.layer.id }.toSet())   // было: новый и покадровый слой пропадали
        val shown = TimelineReveal.keyModeRows(rows, keyed, cellIds = listOf(2), selection = listOf(5)).map { it.layer.id }.toSet()
        assertEquals(setOf(1, 2, 3, 5), shown)   // папка покадрового слоя - тоже
        assertFalse(4 in shown)
    }

    @Test fun keyModeDoesNotAddSelectedGroupOrUnknownIds() {
        val layers = listOf(layer(1, kind = 1), layer(2, parent = 1), layer(3))
        val rows = LayerTree.flatten(layers, emptySet())
        assertTrue(TimelineReveal.keyModeRows(rows, emptySet(), emptyList(), listOf(1, 99)).isEmpty())
        val keyed = setOf(7)
        assertSame(keyed, TimelineReveal.keyModeIds(keyed, emptyList(), emptyList()))   // без добавок - тот же набор
    }

    // ---------------------------------------------------------------- полоска рисунка за плашкой

    @Test fun cellStripShowsDrawingBehindPlateFullLengthAndMarked() {
        val inside = TimelineReveal.cellStrip(12, 60, 10, 30)
        assertEquals(Triple(12, 30, false), inside)            // как раньше: обрезается краем плашки
        val behind = TimelineReveal.cellStrip(34, 38, 10, 30)
        assertEquals(Triple(34, 38, true), behind)             // было: чёрточка в 1 кадр
        assertEquals(Triple(2, 6, true), TimelineReveal.cellStrip(2, 6, 10, 30))
        assertEquals(Triple(5, 15, false), TimelineReveal.cellStrip(5, 15, 10, 30))
    }

    @Test fun rowScrollTargetRevealsMovedRowOnlyWhenHidden() {
        assertEquals(120, TimelineReveal.rowScrollTarget(120, 160, 0, 200, 400, newSelection = true))
        assertEquals(400, TimelineReveal.rowScrollTarget(500, 540, 0, 200, 400, newSelection = true))
        assertNull(TimelineReveal.rowScrollTarget(40, 80, 0, 200, 400, newSelection = false))      // видна - не трогаем
        assertEquals(140, TimelineReveal.rowScrollTarget(300, 340, 0, 200, 400, newSelection = false))
        assertEquals(20, TimelineReveal.rowScrollTarget(20, 60, 100, 200, 400, newSelection = false))
        assertNull(TimelineReveal.rowScrollTarget(20, 60, 100, 0, 400, newSelection = false))
    }

    // ---------------------------------------------------------------- сквозные сценарии

    /** Голова, волосы, рука - покадровые слои на отрезках между флажками; «+ Кадр» за краем плашки. */
    @Test fun frameByFrameBetweenMarkersNewDrawingBecomesVisible() {
        val duration = 120
        val markers = listOf(24, 48)
        val head = Clip(markers[0], markers[1])
        val cells = listOf(FrameCell(24, "h1", 12), FrameCell(36, "h2", 12))
        // плейхед на последнем рисунке: новый рисунок встаёт сразу за ним - на кадре 48, за краем плашки
        val edit = FrameRipple.insertAfter(cells, 40, "h3", 4, duration, 72000)!!
        assertEquals(48, edit.target)
        assertFalse(head.visibleAt(edit.target))   // так было: рисунок скрыт и на холсте, и на таймлайне
        val r = TimelineReveal.cellRange(edit.cells, edit.target, edit.duration, 4)!!
        val grown = TimelineReveal.coverClip(head, r[0], r[1], maxOf(duration, edit.duration))!!
        for (f in 48 until 52) assertTrue("кадр $f", grown.visibleAt(f))
        assertEquals(24, grown.start)
        // полоски всех рисунков видны внутри плашки, ни одна не помечена «за плашкой»
        for (sp in FrameMath.spans(edit.cells, edit.duration)) {
            val strip = TimelineReveal.cellStrip(sp[0], sp[1], grown.start, grown.end)
            assertFalse("рисунок ${sp[0]}", strip.third)
            assertTrue(strip.second > strip.first)
        }
    }

    /** Покадровая + ключи на участках: перенос рисунка за плашку - ключи едут с рисунком, плашка его показывает. */
    @Test fun movedDrawingKeepsKeysAndIsRevealed() {
        val id = 7
        val cells = listOf(FrameCell(10, "a", 5), FrameCell(15, "b", 5))
        val tracks = mapOf(id to AnimationTrack(id, listOf(key(15, 1f), key(18, 2f), key(30, 9f))))
        val edit = FrameRipple.move(cells, 15, 40, 100, 72000)!!
        val moved = KeyFollow.followCells(tracks, id, cells, 100, edit.cells, edit.duration)
        val frames = moved[id]!!.keys.map { it.frame }.toSet()
        assertTrue("ключи рисунка уехали с ним: $frames", 40 in frames && 43 in frames)
        val plate = Clip(10, 20)
        val r = TimelineReveal.cellRange(edit.cells, edit.target, edit.duration, 2)!!
        val grown = TimelineReveal.coverClip(plate, r[0], r[1], edit.duration, onlyIfStartOutside = true)!!
        assertTrue(grown.visibleAt(40) && grown.visibleAt(44))
        assertTrue(TrackGroups.frames(id, moved).isNotEmpty())
    }

    /** Несколько слоёв (голова, волосы, рука, фон, звук) в «Режиме ключей»: ни один не исчезает из строк. */
    @Test fun heavyProjectRowsStayConsistent() {
        val layers = listOf(layer(100, kind = 1), layer(101, parent = 100), layer(102, parent = 100), layer(103, parent = 100), layer(104), layer(105))
        val tracks = mapOf(102 to AnimationTrack(102, listOf(key(0), key(24, 5f))))
        val cellIds = listOf(101, 103)
        val rows = LayerTree.flatten(layers, emptySet())
        val keyed = KeyMode.keyed(rows.map { it.layer.id }, tracks)
        val shown = TimelineReveal.keyModeRows(rows, keyed, cellIds, selection = listOf(105)).map { it.layer.id }
        assertEquals(listOf(100, 101, 102, 103, 105).toSet(), shown.toSet())
        // порядок строк - как в дереве (не перемешивается)
        assertEquals(rows.map { it.layer.id }.filter { it in shown }, shown)
        // новый слой в свёрнутой папке персонажа после «Undo/Redo» и создания - снова виден
        val collapsed = setOf(100)
        val next = TimelineReveal.expandFor(TimelineReveal.newIds(layers.map { it.id }.toSet(), layers.map { it.id } + 106),
            layers + layer(106, parent = 100), collapsed)
        assertTrue(LayerTree.flatten(layers + layer(106, parent = 100), next).any { it.layer.id == 106 })
    }

    // ---------------------------------------------------------------- защита плашек

    @Test fun clipEdgeGateWithoutGuardNeedsHorizontalMoveBeyondSlop() {
        val slop = 8f
        assertEquals(ClipEdgeGate.Decision.WAIT, ClipEdgeGate.decide(3f, 2f, 30, slop, guard = false))   // дрожание - ничего
        assertEquals(ClipEdgeGate.Decision.DRAG, ClipEdgeGate.decide(12f, 3f, 30, slop, guard = false))
        assertEquals(ClipEdgeGate.Decision.DRAG, ClipEdgeGate.decide(-12f, 3f, 30, slop, guard = false))
        assertEquals(ClipEdgeGate.Decision.SCROLL, ClipEdgeGate.decide(4f, 14f, 30, slop, guard = false))   // вертикаль - прокрутка
        assertEquals(ClipEdgeGate.Decision.SCROLL, ClipEdgeGate.decide(9f, 9f, 30, slop, guard = false))
        assertEquals(ClipEdgeGate.Decision.RELEASED, ClipEdgeGate.decide(0f, 0f, 30, slop, guard = false, pressed = false))
        assertEquals(ClipEdgeGate.Decision.SCROLL, ClipEdgeGate.decide(Float.NaN, 0f, 30, slop, guard = false))
        assertEquals(ClipEdgeGate.Decision.WAIT, ClipEdgeGate.decide(0f, 0f, 5000, slop, guard = false))   // без защиты удержание не тянет
        assertFalse(ClipEdgeGate.waitsForHold(false))
    }

    @Test fun clipEdgeGateWithGuardNeedsHold() {
        val slop = 8f
        assertTrue(ClipEdgeGate.waitsForHold(true))
        assertEquals(ClipEdgeGate.Decision.SCROLL, ClipEdgeGate.decide(20f, 1f, 60, slop, guard = true))    // быстрый свайп - листает
        assertEquals(ClipEdgeGate.Decision.WAIT, ClipEdgeGate.decide(2f, 1f, ClipEdgeGate.HOLD_MS - 1, slop, guard = true))
        assertEquals(ClipEdgeGate.Decision.DRAG, ClipEdgeGate.decide(2f, 1f, ClipEdgeGate.HOLD_MS, slop, guard = true))
        assertEquals(ClipEdgeGate.Decision.SCROLL, ClipEdgeGate.decide(1f, 20f, 400, slop, guard = true))
        assertFalse(ClipEdgeGate.DEFAULT)   // по умолчанию выкл. - прежнее поведение
        assertEquals("timeline_clip_guard", ClipEdgeGate.PREF)
    }

    @Test fun verticalFirstOnlyForClearVerticalMoves() {
        assertTrue(ClipEdgeGate.verticalFirst(2f, 12f, 8f))
        assertFalse(ClipEdgeGate.verticalFirst(12f, 2f, 8f))
        assertFalse(ClipEdgeGate.verticalFirst(1f, 5f, 8f))   // в пределах порога
        assertFalse(ClipEdgeGate.verticalFirst(Float.NaN, 20f, 8f))
    }

    // ---------------------------------------------------------------- проводка

    @Test fun viewModelWiresRevealIntoCellEditsAndRows() {
        val edit = body(vm, "private fun commitCellEdit(")
        assertTrue(edit.contains("TimelineReveal.coverClip(c, reveal[0], reveal[1], duration(), revealIfOutside)"))
        assertTrue(edit.indexOf("storeClip(id, grown)") in edit.indexOf("coverClip") until edit.indexOf("rebuildLayers()"))
        assertTrue(body(vm, "private fun addEmptyFrameAt(").contains("reveal = com.vibetoon.domain.anim.TimelineReveal.cellRange(edit.cells, edit.target, edit.duration, hold)"))
        assertTrue(body(vm, "fun duplicateFrame()").contains("TimelineReveal.cellRange(edit.cells, edit.target, edit.duration, hold)"))
        assertTrue(body(vm, "fun moveFrameCell(").contains("revealIfOutside = true"))
        assertTrue(vm.contains("reveal = intArrayOf(at, at + clip.span)"))
        // удаление и вырезание рисунков плашку не растят
        assertFalse(body(vm, "fun deleteFrame()").contains("reveal"))
        val rebuild = body(vm, "private fun rebuildLayers()")
        assertTrue(rebuild.contains("TimelineReveal.expandFor(fresh, layers, collapsed)"))
        assertTrue(rebuild.indexOf("expandFor") < rebuild.indexOf("rebuildRows()"))
        assertTrue(body(vm, "private fun editMarkers(").contains("if (cellMoves.isNotEmpty()) rebuildLayers()"))
        assertTrue(body(vm, "private fun resetEditor()").contains("knownLayerIds = emptySet()"))
    }

    @Test fun timelineWiresKeyModeScrollAndGuard() {
        assertTrue(tl.contains("TimelineReveal.keyModeRows(rows, keyedIds, cellMap.keys, selection)"))
        assertTrue(tl.contains("TimelineReveal.cellStrip(s, sp[1], clip.start, clip.end)"))
        assertTrue(tl.contains("TimelineReveal.rowScrollTarget("))
        val clipG = tl.substring(tl.indexOf("private fun Modifier.clipGestures("), tl.indexOf("private fun RepeatIcon("))   // у onArm пустая лямбда по умолчанию - body() взял бы её
        assertTrue(clipG.contains("awaitClipGate(down, slop, false)"))
        assertTrue(clipG.contains("withTimeoutOrNull(ClipEdgeGate.HOLD_MS)"))
        assertFalse("край больше не тянется с первого события", clipG.contains("var dragging = mode != 3"))
        assertTrue(tl.contains("guard = clipGuardNow, onArm ="))
        assertTrue(tl.contains("ClipEdgeGate.verticalFirst(c.position.x - down.position.x, c.position.y - down.position.y, slop)"))
        assertTrue(tl.contains("Text(\"Защита плашек от случайного касания\""))
        assertTrue(kt("ui/inspector/InspectorPanel.kt").contains("ClipEdgeGate.verticalFirst(c.position.x - down.position.x"))
    }

    @Test fun newStringsTranslatedInFourLanguages() {
        val pairs = file("../tools/i18n/pairs2.py").readText()
        val zh = file("../tools/i18n/pairs_zh.py").readText()
        val ja = file("../tools/i18n/pairs_ja.py").readText()
        for ((ru, en) in listOf("Защита плашек от случайного касания" to "Protect clips from accidental touches",
                "{} · плашка слоя: кадры {}–{}" to "{} · layer clip: frames {}–{}")) {
            assertTrue(ru, pairs.contains("$ru|$en"))
            assertTrue(en, zh.contains("$en|"))
            assertTrue(en, ja.contains("$en|"))
        }
    }

    @Test fun earlierReleasesStayInPlace() {
        // 0.8.2 / 0.8.1 / 0.7.7: ручка поворота, кисти деформации, круг курсора, ключи с рисунками
        assertTrue(vm.contains("SelectionRotateKnob"))
        assertTrue(vm.contains("followCellKeys(id, oldCells, oldDuration, edit.cells)"))
        assertTrue(file("src/main/java/com/vibetoon/domain/raster/DeformBrush.kt").exists())
        assertTrue(file("../docs/OPTIMIZATION_SUMMARY_RU.md").exists())
    }
}
