package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.AnimationTrack
import com.vibetoon.domain.anim.Channels
import com.vibetoon.domain.anim.EasingType
import com.vibetoon.domain.anim.GroupSpan
import com.vibetoon.domain.anim.KeyFollow
import com.vibetoon.domain.anim.Keyframe
import com.vibetoon.domain.anim.LayerKeyFlow
import com.vibetoon.domain.anim.ProjectSettings
import com.vibetoon.domain.anim.TimelineReveal
import com.vibetoon.domain.project.Clip
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.FrameCycle
import com.vibetoon.domain.project.FrameMath
import com.vibetoon.domain.project.FrameRipple
import com.vibetoon.domain.project.FrameStretch
import com.vibetoon.domain.project.MediaItem
import com.vibetoon.domain.project.MediaKind
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import com.vibetoon.domain.project.TimelineSplit
import com.vibetoon.domain.render.LayerTransform
import com.vibetoon.domain.render.SceneBuilder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.8.7: плашка группы = самый длинный вложенный слой; растяжение покадрового слоя за красную ручку и длительность
 * каждого кадра; изоляция правки трансформации на ключе; ножницы в группе; итоговая сводка цикла 0.6.1–0.8.7.
 */
class Release087Test {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun src(path: String) = file("src/main/$path").readText()
    private fun kt(path: String) = src("java/com/vibetoon/$path")
    private fun doc(path: String): String = (File("../docs/$path").takeIf { it.exists() } ?: File("docs/$path")).readText()
    private val vm by lazy { kt("ui/MainViewModel.kt") }
    private val tl by lazy { kt("ui/timeline/TimelinePanel.kt") }

    private fun between(text: String, a: String, b: String): String {
        val i = text.indexOf(a)
        assertTrue("нет «$a»", i >= 0)
        val j = text.indexOf(b, i + a.length)
        return if (j < 0) text.substring(i) else text.substring(i, j)
    }

    // ================================================================ 1. плашка группы

    /** Дерево: группа 100 -> слои 1, 2 и группа 200 -> слой 3; группа 300 пустая. */
    private val children = mapOf(100 to listOf(1, 2, 200), 200 to listOf(3), 300 to emptyList<Int>())
    private val groups = setOf(100, 200, 300)

    private fun bar(id: Int, clips: Map<Int, Clip>, d: Int = 240, cells: Map<Int, List<FrameCell>> = emptyMap()): Clip =
        GroupSpan.bar(id, { children[it].orEmpty() }, { it in groups },
            { c -> GroupSpan.leafRange(clips[c] ?: Clip(0, d), cells[c].orEmpty(), d) }, { clips[it] }, d, 24)

    @Test fun groupBarIsLongestNestedLayer() {
        val clips = mapOf(1 to Clip(10, 40), 2 to Clip(30, 90), 3 to Clip(5, 20))
        val b = bar(100, clips)
        // начало - самое раннее (вложенная группа 200 со слоем 3 с кадра 5), конец - самый поздний (слой 2 до 90)
        assertEquals(5, b.start)
        assertEquals(90, b.end)
        assertEquals(85, b.length)
        // не весь таймлайн
        assertTrue(b.end < 240)
        // вложенная группа - по своему слою
        assertEquals(Clip(5, 20), bar(200, clips).let { Clip(it.start, it.end) })
    }

    @Test fun emptyGroupHasSafeShortBar() {
        val b = bar(300, emptyMap())
        assertEquals(0, b.start)
        assertEquals(24, b.end)   // 1 секунда, не весь проект
        // короткий проект - не длиннее проекта и не короче кадра
        assertEquals(Clip(0, 10), bar(300, emptyMap(), d = 10).let { Clip(it.start, it.end) })
        assertEquals(1, GroupSpan.fallback(0, 0).length)
    }

    @Test fun groupBarFollowsNestedChanges() {
        val before = mapOf(1 to Clip(10, 40), 2 to Clip(30, 90), 3 to Clip(5, 20))
        // слой 2 растянули до 150, слой 3 перенесли на 50..70 - плашка группы следует
        val after = before + (2 to Clip(30, 150)) + (3 to Clip(50, 70))
        val b = bar(100, after)
        assertEquals(10, b.start)
        assertEquals(150, b.end)
        // Undo - снова старая модель, старая плашка (плашка не хранится, а считается)
        assertEquals(90, bar(100, before).end)
    }

    @Test fun frameByFrameLeafEndsWithLastDrawing() {
        // покадровый слой без своей плашки, рисунки со своей длиной: конец - конец последнего рисунка
        val cells = mapOf(1 to listOf(FrameCell(0, "a", 4), FrameCell(4, "b", 4), FrameCell(8, "c", 6)))
        val clips = mapOf(2 to Clip(0, 5), 3 to Clip(0, 3))
        assertEquals(14, bar(100, clips, cells = cells).end)
        // цикл плашки - до конца проекта
        assertEquals(240, GroupSpan.leafRange(Clip(0, 10, loop = true), emptyList(), 240)[1])
    }

    @Test fun groupGateIntersectsAndTrims() {
        val clips = mapOf(1 to Clip(10, 40), 2 to Clip(30, 90), 3 to Clip(5, 20))
        // ворота группы (обрезка края) - показывается пересечение
        val gated = bar(100, clips + (100 to Clip(0, 60)))
        assertEquals(5, gated.start)
        assertEquals(60, gated.end)
        // протяжка правого края за содержимое ворот справа не ставит; обе стороны открыты - ворота снимаются
        val content = intArrayOf(5, 90)
        assertNull(GroupSpan.trimGate(null, content, 2, 120, 240))
        val trimmed = GroupSpan.trimGate(null, content, 2, 60, 240)!!
        assertEquals(0, trimmed.start)
        assertEquals(60, trimmed.end)
        val left = GroupSpan.trimGate(trimmed, content, 1, 20, 240)!!
        assertEquals(20, left.start)
        assertEquals(60, left.end)
        assertNull(GroupSpan.trimGate(Clip(0, 60), content, 2, 95, 240))
        // начало нельзя увести за конец содержимого
        assertTrue(GroupSpan.trimGate(null, content, 1, 500, 240)!!.start < 90)
    }

    @Test fun groupCycleInTreeDoesNotLoop() {
        val bad = mapOf(100 to listOf(200), 200 to listOf(100, 1))
        val r = GroupSpan.contentRange(100, { bad[it].orEmpty() }, { it == 100 || it == 200 }, { intArrayOf(3, 9) }, { null }, 50)
        assertArrayEquals(intArrayOf(3, 9), r)
    }

    @Test fun groupBarWiredInTimelineAndVm() {
        assertTrue(tl.contains("val clip = if (r.isGroup) groupBars[l.id] ?: vm.rowClip(l.id) else clips[l.id] ?: vm.clipOf(l.id)"))
        assertTrue(tl.contains("val groupBars = remember(rows, clips, cellSpans, duration) { vm.groupBars() }"))
        assertTrue(tl.contains("movable = !r.isGroup"))
        assertTrue(tl.contains("movable && selected.value && down.position.x in sx..ex -> 3"))
        val drag = between(vm, "fun dragClipEdge(id: Int, start: Int, end: Int) {", "private fun editClip")
        assertTrue(drag.contains("if (isGroupLayer(id)) { dragGroupEdge(id, start, end); return }"))
        assertTrue(drag.contains("!isGroupLayer(it)"))
        val move = between(vm, "fun moveClipTo(id: Int, newStart: Int) {", "followClipKeys(before.keys, delta)")
        assertTrue(move.contains("!isGroupLayer(it) || _clips.value.containsKey(it)"))
        assertTrue(move.indexOf("if (group.isEmpty()) return") < move.indexOf("checkpoint(\"clipmove\$id\")"))
        // полное дерево (свёрнутые папки тоже) - сворачивание только вид
        val st = between(vm, "private fun groupBarState()", "fun groupBars()")
        assertTrue(st.contains("layers.filter"))
        assertFalse(st.contains("collapsed"))
        assertTrue(st.contains("GroupSpan.contentAll(") && st.contains("GroupSpan.barOf("))   // финальный аудит: один обход дерева
    }

    @Test fun groupBarNeedsNoNewFileFields() {
        // .tsproj: плашка группы не сохраняется (считается), ворота группы - обычная запись clips
        val meta = ProjectMeta("p", "n", 100, 100, durationFrames = 240)
        val clips = mapOf(1 to Clip(10, 40), 100 to Clip(0, 60))
        val back = ProjectJson.decode(ProjectJson.encode(ProjectData(meta, clips = clips))).getOrThrow()
        assertEquals(clips, back.clips)
        assertEquals(60, bar(100, back.clips + (2 to Clip(30, 90)) + (3 to Clip(5, 20))).end)
    }

    // ================================================================ 2. покадровый слой: ручка и длины кадров

    @Test fun handleHitMatchesVisibleStrip() {
        // последний рисунок без длины тянется до конца проекта (240), плашка слоя (умная длина) - до 48
        val sel = intArrayOf(40, 240)
        val vis = FrameStretch.visibleSel(sel, 0, 48)!!
        assertArrayEquals(intArrayOf(40, 48), vis)
        assertEquals(TimelineReveal.cellStrip(40, 240, 0, 48).second, vis[1])
        val fw = 10f
        val spans = listOf(intArrayOf(0, 40), sel)
        // палец на нарисованной правой ручке (x = 48 кадров) - это ручка длины (mode 2), а не перенос и не край плашки
        val hit = FrameRipple.cellHit(spans, vis, 48 * fw - 2f, fw, 18f, 10f, 0f, 48 * fw, 24f)
        assertNotNull(hit)
        assertEquals(2, hit!!.mode)
        // со старой (полной) рамкой то же касание ручкой не было
        val old = FrameRipple.cellHit(spans, sel, 48 * fw - 2f, fw, 18f, 10f, 0f, 48 * fw, 24f)
        assertTrue(old == null || old.mode != 2)
        // рисунок внутри плашки - рамка как раньше
        assertArrayEquals(intArrayOf(0, 40), FrameStretch.visibleSel(intArrayOf(0, 40), 0, 48))
        assertNull(FrameStretch.visibleSel(null, 0, 48))
    }

    @Test fun longDrawingDoesNotJumpTo48() {
        assertEquals(600, FrameStretch.dragLimit(600))
        assertTrue(FrameStretch.dragLimit(120) >= 120)
        assertEquals(FrameStretch.DRAG_MAX, FrameStretch.dragLimit(10))
        // протяжка на +3 кадра от 100 - 103, а не 48
        assertEquals(103, FrameRipple.draggedLength(100, 3, FrameStretch.dragLimit(100)))
        assertEquals(97, FrameRipple.draggedLength(100, -3, FrameStretch.dragLimit(100)))
        // старый предел давал 48 от первого движения
        assertEquals(48, FrameRipple.draggedLength(100, 3, 48))
    }

    @Test fun layerClipFollowsStretchedLastDrawing() {
        val cells = listOf(FrameCell(0, "a", 4), FrameCell(4, "b", 4))
        val clip = Clip(0, 8, auto = true)
        // рисунок «b» стоял на краю плашки (конец 8 = край) - край едет за ним: растяжение и сжатие слоя
        val grown = FrameStretch.followClip(clip, 8, 12, listOf(FrameCell(0, "a", 4), FrameCell(4, "b", 8)), 240)!!
        assertEquals(12, grown.end)
        assertTrue(grown.auto)   // остальные поля плашки сохраняются
        val shrunk = FrameStretch.followClip(clip, 8, 6, listOf(FrameCell(0, "a", 4), FrameCell(4, "b", 2)), 240)!!
        assertEquals(6, shrunk.end)
        // рисунок внутри плашки, плашка длиннее - не трогаем при сжатии
        assertNull(FrameStretch.followClip(Clip(0, 30), 8, 6, cells, 240))
        // вышел за край - плашка растёт
        assertEquals(40, FrameStretch.followClip(Clip(0, 30), 8, 40, cells, 240)!!.end)
        // за новым концом внутри плашки начинается другой рисунок - не сжимаем
        assertNull(FrameStretch.followClip(Clip(0, 8), 8, 4, listOf(FrameCell(0, "a", 4), FrameCell(6, "b", 2)), 240))
        // «кривая» плашка (скорость, цикл) и слой без своей плашки - не трогаем
        assertNull(FrameStretch.followClip(Clip(0, 8, speed = 2f), 8, 12, cells, 240))
        assertNull(FrameStretch.followClip(Clip(0, 8, loop = true), 8, 12, cells, 240))
        assertNull(FrameStretch.followClip(null, 8, 12, cells, 240))
    }

    @Test fun perFrameLengthRipplesFollowingDrawings() {
        val cells = listOf(FrameCell(0, "a", 2), FrameCell(2, "b", 3), FrameCell(8, "c", 2), FrameCell(10, "d"))
        val e = FrameStretch.setLengths(cells, mapOf(2 to 5), 20, 10_000)!!
        // «b» 3 -> 5: «c» и «d» сдвинуты на +2, промежуток 5..8 сохранён (теперь 7..10), длины и файлы те же
        assertEquals(listOf(0, 2, 10, 12), e.cells.map { it.start })
        assertEquals(listOf("a", "b", "c", "d"), e.cells.map { it.file })
        assertEquals(5, FrameMath.lengthOf(e.cells, e.cells[1], e.duration))
        assertEquals(2, FrameMath.lengthOf(e.cells, e.cells[2], e.duration))
        // последний рисунок без длины сохранил свою длину (10 кадров), проект вырос на 2
        assertEquals(10, FrameMath.lengthOf(e.cells, e.cells[3], e.duration))
        assertEquals(22, e.duration)
        assertEquals(2, e.target)
        // укорочение - следующие подтягиваются на разницу
        val s = FrameStretch.setLengths(cells, mapOf(2 to 1), 20, 10_000)!!
        assertEquals(listOf(0, 2, 6, 8), s.cells.map { it.start })
        assertEquals(10, FrameMath.lengthOf(s.cells, s.cells[3], 20))
        // длина не меньше 1, менять нечего - null
        assertEquals(1, FrameStretch.setLengths(cells, mapOf(0 to 0), 20, 10_000)!!.cells[0].hold)
        assertNull(FrameStretch.setLengths(cells, mapOf(0 to 2), 20, 10_000))
        assertNull(FrameStretch.setLengths(cells, emptyMap(), 20, 10_000))
        // предел проекта
        assertNull(FrameStretch.setLengths(cells, mapOf(2 to 400), 20, 100))
    }

    @Test fun uniformLengthsKeepOrderAndFiles() {
        val cells = listOf(FrameCell(0, "a", 1), FrameCell(1, "b", 3), FrameCell(4, "c", 2))
        val e = FrameStretch.uniform(cells, 2, 6, 10_000)!!
        assertEquals(listOf(0, 2, 4), e.cells.map { it.start })
        assertEquals(listOf("a", "b", "c"), e.cells.map { it.file })
        assertTrue(e.cells.all { it.hold == 2 })
        assertEquals(listOf(intArrayOf(0, 2), intArrayOf(2, 2), intArrayOf(4, 2)).map { it.toList() },
            FrameStretch.rows(e.cells, e.duration).map { it.toList() })
    }

    @Test fun perFrameLengthKeysFollowDrawings() {
        // ключ на рисунке «c» (кадр 8) едет вместе с ним при удлинении «b»
        val cells = listOf(FrameCell(0, "a", 2), FrameCell(2, "b", 3), FrameCell(8, "c", 2))
        val e = FrameStretch.setLengths(cells, mapOf(2 to 6), 10, 10_000)!!
        val tracks = mapOf(5 to AnimationTrack(5, listOf(Keyframe.of(0, LayerTransform()), Keyframe.of(8, LayerTransform(dx = 3f)))))
        val moved = KeyFollow.followCells(tracks, 5, cells, 10, e.cells, e.duration)
        assertEquals(listOf(0, 11), moved[5]!!.keys.map { it.frame })
    }

    @Test fun perFrameLengthSurvivesTsproj() {
        val cells = listOf(FrameCell(0, "a", 2), FrameCell(2, "b", 3), FrameCell(8, "c", 2))
        val e = FrameStretch.setLengths(cells, mapOf(2 to 6), 10, 10_000)!!
        val meta = ProjectMeta("p", "n", 100, 100, durationFrames = e.duration)
        val m = MediaItem(7, MediaKind.IMAGE, "fbf", "assets/a.png", cells = e.cells)
        val back = ProjectJson.decode(ProjectJson.encode(ProjectData(meta, media = listOf(m)))).getOrThrow()
        assertEquals(e.cells, back.media.first().cells)
    }

    @Test fun cycleRepeatsRetimeIndependently() {
        // «Зациклить» + длина одного повтора: связанные файлы остаются, длины других повторов не меняются
        val cells = listOf(FrameCell(0, "a", 2), FrameCell(2, "b", 2))
        val r = FrameCycle.make(cells, setOf(0, 2), 1, 4, 1000)!!
        val e = FrameStretch.setLengths(r.edit.cells, mapOf(4 to 4), r.edit.duration, 1000)!!
        assertEquals(listOf("a", "b", "a", "b"), e.cells.map { it.file })
        assertEquals(listOf(2, 2, 4, 2), e.cells.map { FrameMath.lengthOf(e.cells, it, e.duration) })
        assertEquals(setOf(0, 2, 4, 8), FrameCycle.linked(e.cells))
        val back = ProjectJson.decode(ProjectJson.encode(ProjectData(ProjectMeta("p", "n", 1, 1, durationFrames = e.duration),
            media = listOf(MediaItem(1, MediaKind.IMAGE, "c", "assets/a.png", cells = e.cells))))).getOrThrow()
        assertEquals(e.cells, back.media.first().cells)
    }

    @Test fun fbfStretchWiredInUiAndVm() {
        val g = between(tl, "private fun Modifier.cellDragGestures(", "private suspend fun")
        assertTrue(g.contains("FrameStretch.visibleSel("))
        assertTrue(g.contains("FrameRipple.cellHit(all, sel,"))
        assertTrue(g.contains("FrameStretch.dragLimit(e0 - s0)"))
        assertFalse(g.contains("draggedLength(e0 - s0, frames, com.vibetoon.ui.MAX_FRAME_HOLD)"))
        val rs = between(vm, "fun resizeFrameCell(layerId: Int, start: Int, edge: Int, value: Int) {", "fun frameDurationRows(")
        assertTrue(rs.contains("FrameStretch.dragLimit(len0)"))
        assertTrue(rs.contains("FrameStretch.followClip("))
        assertTrue(rs.contains("clipAfter = follow"))
        assertFalse(rs.contains("value.coerceIn(1, MAX_FRAME_HOLD)"))
        val commit = between(vm, "private fun commitCellEdit(", "private fun followCellKeys(")
        assertTrue(commit.contains("clipAfter: Clip? = null"))
        assertTrue(commit.indexOf("checkpoint(") < commit.indexOf("storeClip(id, c)"))   // та же запись Undo
        // лист «Длительность кадров»
        assertTrue(tl.contains("FrameDurationsDialog(vm, sid)"))
        assertTrue(tl.contains("Text(\"Длительность кадров\""))
        assertTrue(tl.contains("vm.setFrameCellLength(layerId, null, n)"))
        val set = between(vm, "fun setFrameCellLength(layerId: Int, start: Int?, length: Int) {", "\n    }\n")
        assertTrue(set.contains("FrameStretch"))
        assertTrue(set.contains("commitCellEdit("))
        assertTrue(set.contains("undoKey = \"celllen"))
        assertTrue(set.contains("isLockedId"))
    }

    // ================================================================ 3. трансформация на ключах и стыки

    private val keys = listOf(
        Keyframe.of(0, LayerTransform(dx = 0f), EasingType.EASE_IN_OUT),
        Keyframe.of(10, LayerTransform(dx = 10f, rotation = 0.5f), EasingType.EASE_OUT).copy(mask = Channels.bit(Channels.ROTATION)),
        Keyframe.of(20, LayerTransform(dx = 40f), EasingType.EASE_IN)
    )
    private fun anim() = Animation(ProjectSettings(24, 40), mapOf(1 to AnimationTrack(1, keys)))

    @Test fun editOnOneKeyKeepsOtherKeys() {
        val a = anim()
        val before = a.tracks[1]!!.evaluate(20)!!
        val out = LayerKeyFlow.transformEdit(a, 1, 20, before, before.copy(dx = 55f, scaleX = 2f), emptyList(), auto = false, canKey = true)!!
        val k = out.tracks[1]!!.keys
        assertEquals(keys[0], k.first { it.frame == 0 })
        assertEquals(keys[1], k.first { it.frame == 10 })
        assertEquals(55f, k.first { it.frame == 20 }.dx)
        assertEquals(EasingType.EASE_IN, k.first { it.frame == 20 }.easing)   // плавность ключа сохранена
        // поворот (ключи 0 и 10) на кадрах 0..10 не изменился; X ключа 10 не задан (раздельный ключ) - сегмент X идёт 0 -> 20
        for (f in 0..10) assertEquals(a.tracks[1]!!.evaluate(f)!!.rotation, out.tracks[1]!!.evaluate(f)!!.rotation, 1e-6f)
        assertEquals(a.tracks[1]!!.evaluate(0), out.tracks[1]!!.evaluate(0))
    }

    @Test fun splitKeyStaysSplitAfterEdit() {
        val a = anim()
        val before = a.tracks[1]!!.evaluate(10)!!
        // правка поворота на ключе «только поворот»: ключ остаётся раздельным, положение X не становится ключом
        val out = LayerKeyFlow.transformEdit(a, 1, 10, before, before.copy(rotation = 1f), emptyList(), auto = false, canKey = true)!!
        val k10 = out.tracks[1]!!.keys.first { it.frame == 10 }
        assertEquals(Channels.bit(Channels.ROTATION), k10.mask)
        assertEquals(1f, k10.rotation)
        assertEquals(keys[0], out.tracks[1]!!.keys.first { it.frame == 0 })
        assertEquals(keys[2], out.tracks[1]!!.keys.first { it.frame == 20 })
        // промежуточные кадры X (0..20) не изменились - сегменты соседних ключей те же
        for (f in 0..20) assertEquals(a.tracks[1]!!.evaluate(f)!!.dx, out.tracks[1]!!.evaluate(f)!!.dx, 1e-5f)
        // правка X на том же ключе добавляет в него только X
        val out2 = LayerKeyFlow.transformEdit(out, 1, 10, out.tracks[1]!!.evaluate(10)!!, out.tracks[1]!!.evaluate(10)!!.copy(dx = 3f), emptyList(), false, true)!!
        assertEquals(Channels.bit(Channels.ROTATION) or Channels.bit(Channels.X), out2.tracks[1]!!.keys.first { it.frame == 10 }.mask)
        assertNull(LayerKeyFlow.keepSplitKey(a, 1, 0, before, before))   // «все свойства» - обычный путь
        assertEquals(a, LayerKeyFlow.keepSplitKey(a, 1, 10, before, before))   // без изменений - без правки
    }

    @Test fun autoKeyEditOnSplitKeyKeepsNeighbours() {
        val a = anim()
        val before = a.tracks[1]!!.evaluate(10)!!
        val out = LayerKeyFlow.transformEdit(a, 1, 10, before, before.copy(rotation = 2f), emptyList(), auto = true, canKey = true)!!
        assertEquals(Channels.bit(Channels.ROTATION), out.tracks[1]!!.keys.first { it.frame == 10 }.mask)
        assertEquals(keys[0], out.tracks[1]!!.keys.first { it.frame == 0 })
        assertEquals(keys[2], out.tracks[1]!!.keys.first { it.frame == 20 })
    }

    @Test fun cameraKeyEditIsIsolatedAndMatchesExportView() {
        // слой «Камера» - обычная дорожка: правка ключа камеры на кадре 10 не трогает ключи 0 и 20
        val camKeys = listOf(Keyframe.of(0, LayerTransform()), Keyframe.of(10, LayerTransform(dx = 5f)), Keyframe.of(20, LayerTransform(dx = 9f)))
        val a = Animation(ProjectSettings(24, 40), mapOf(9 to AnimationTrack(9, camKeys)))
        val b = a.tracks[9]!!.evaluate(10)!!
        val out = LayerKeyFlow.transformEdit(a, 9, 10, b, b.copy(dx = 50f, scaleX = 2f, scaleY = 2f), emptyList(), false, true)!!
        assertEquals(camKeys[0], out.tracks[9]!!.keys[0])
        assertEquals(camKeys[2], out.tracks[9]!!.keys[2])
        // стык камеры и экспорта: вид камеры (SceneBuilder.cameraView) зависит только от трансформации камеры на кадре
        val v0 = SceneBuilder.cameraView(out.tracks[9]!!.evaluate(0), 100, 80)
        assertEquals(SceneBuilder.cameraView(LayerTransform(), 100, 80), v0)
        assertEquals(SceneBuilder.cameraView(null, 100, 80), v0)
    }

    @Test fun splitInsideGroupKeepsParentAndStack() {
        val parts = TimelineSplit.clipsInside(listOf(Clip(0, 20)), 8)
        assertEquals(Clip(0, 8), parts[0]!!.first.let { Clip(it.start, it.end) })
        assertEquals(Clip(8, 20), parts[0]!!.second.let { Clip(it.start, it.end) })
        val split = between(vm, "    fun splitSelected() {", "private fun splitCells(")
        assertTrue(split.contains("if (parent != -1) regroup = regroup.filter { it.first != newId } + (newId to parent)"))
        assertTrue(split.contains("splitPairs += id to newId"))
        assertTrue(split.contains("StackOrder.place(stackLs, order, copyId, src, above = true)"))   // финальный аудит: одна пересборка
        assertTrue(split.contains("checkpoint(\"split\", force = true)"))
        // плашка группы после разреза - те же края: части 0..8 и 8..20 вместе покрывают 0..20
        val clips = mapOf(1 to Clip(0, 8), 4 to Clip(8, 20))
        val b = GroupSpan.bar(100, { if (it == 100) listOf(1, 4) else emptyList() }, { it == 100 },
            { c -> GroupSpan.leafRange(clips[c]!!, emptyList(), 50) }, { null }, 50, 24)
        assertEquals(0, b.start)
        assertEquals(20, b.end)
    }

    @Test fun groupEdgeDragIsSingleUndoAndCollapseIsViewOnly() {
        val g = between(vm, "private fun dragGroupEdge(id: Int, start: Int, end: Int) {", "\n    }\n")
        assertTrue(g.contains("checkpoint(\"clip\$id\")"))
        assertTrue(g.contains("GroupSpan.trimGate("))
        // сворачивание папки не трогает плашки, ключи и выгрузку
        val toggle = between(vm, "fun toggleGroup(", "\n    }\n")
        assertFalse(toggle.contains("_clips.value ="))
        assertFalse(toggle.contains("_animation.value ="))
        assertFalse(toggle.contains("scheduleTextureRelease"))
    }

    // ================================================================ 4–5. сводка цикла, переводы, документы

    @Test fun newStringsTranslated() {
        val table = kt("ui/i18n/I18nTable.kt")
        for (s in listOf("Длительность кадров", "Всем кадрам:", "Следующие кадры сдвигаются, рисунки и остальные длины сохраняются",
                "У слоя нет своих рисунков", "Длительность каждого кадра")) {
            assertTrue(s, table.contains("\"$s\""))
        }
        val ru = src("res/values/strings.xml")
        for (s in listOf("Кадр {} · с {}", "Длина всех кадров: {}")) assertTrue(s, ru.contains(">$s<"))
        val zh = src("res/values-zh-rCN/strings.xml")
        val ja = src("res/values-ja/strings.xml")
        val en = src("res/values-en/strings.xml")
        for (x in listOf(zh, ja, en)) assertTrue(x.contains("ui_frame_durations"))
    }

    @Test fun cycleSummaryDocumented() {
        val notes = doc("RELEASE_NOTES_RU.md")
        assertTrue(notes.contains("# VibeToon 0.8.7"))
        val sum = doc("CYCLE_SUMMARY_RU.md")
        for (s in listOf("0.6.1–0.8.7", "Новые функции", "Важные исправления", "Ключевые оптимизации",
                "Рисование", "Выделение и трансформация", "Деформация", "Ластик", "нажим", "Флажки", "Ножницы", "Группы",
                "Камера", "Умная длина", "Зациклить", "QR", "Графики", "Уроки",
                "GPU", "Скрытые слои", "GIF", "YUV", "Звук", "Импорт", "Кривые", "Undo/Redo", "Сетки", "Стилус")) {
            assertTrue("сводка: $s", sum.contains(s))
        }
        assertTrue(notes.contains("CYCLE_SUMMARY_RU.md"))
    }

    @Test fun versionAndDocsUpdated() {
        val gradle = file("build.gradle.kts").takeIf { it.exists() }?.readText() ?: File("app/build.gradle.kts").readText()
        assertTrue(Regex("versionCode = (8[7-9]|9\\d|\\d{3,})").containsMatchIn(gradle))
        assertTrue(doc("CHANGELOG_RU.md").contains("## 0.8.7"))
        assertTrue(doc("CHANGELOG_RU.md").contains("0.6.1–0.8.7"))
        assertTrue(doc("testing/TESTING_GUIDE_RU.md").contains("## 141. 0.8.7"))
        assertTrue(doc("SPRINT_SETTINGS_RU.md").contains("#### 0.8.7"))
        assertTrue(doc("OPTIMIZATION_SUMMARY_RU.md").contains("0.6.1–0.8.7"))
        assertTrue(doc("CHANGELOG_RU.md").contains("Резервная копия вручную"))
    }
}
