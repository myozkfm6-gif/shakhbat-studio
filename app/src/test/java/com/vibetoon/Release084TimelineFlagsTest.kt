package com.vibetoon

import com.vibetoon.domain.anim.ClipGroupEdge
import com.vibetoon.domain.anim.TimelineFlags
import com.vibetoon.domain.model.LayerTree
import com.vibetoon.domain.perf.LiveCellThumbs
import com.vibetoon.domain.project.Clip
import com.vibetoon.domain.project.ClipSplit
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.FrameMath
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import com.vibetoon.domain.project.TimelineSplit
import com.vibetoon.domain.render.Camera
import com.vibetoon.domain.render.CanvasBounds
import com.vibetoon.nativebridge.LayerInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.8.4: новый слой и нарисованный кадр сразу видны на таймлайне (живые миниатюры, [LiveCellThumbs]), флажки с подписями,
 * переносом и Undo ([TimelineFlags]), ножницы по выделению ([TimelineSplit]), края всех выделенных плашек
 * ([ClipGroupEdge]), свёртка групп и переименование на таймлайне, постоянные границы кадра ([CanvasBounds]), подсказки
 * кнопок таймлайна и подробный урок камеры.
 */
class Release084TimelineFlagsTest {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun src(path: String) = file("src/main/$path").readText()
    private fun kt(path: String) = src("java/com/vibetoon/$path")
    private val vm by lazy { kt("ui/MainViewModel.kt") }
    private val tl by lazy { kt("ui/timeline/TimelinePanel.kt") }
    private val tut by lazy { kt("ui/projects/TutorialsScreen.kt") }

    private fun between(text: String, a: String, b: String): String {
        val i = text.indexOf(a)
        assertTrue("нет $a", i >= 0)
        val j = text.indexOf(b, i + a.length)
        assertTrue("нет $b после $a", j > i)
        return text.substring(i, j)
    }

    private fun layer(id: Int, parent: Int = -1, kind: Int = 0) = LayerInfo(id, "L$id", 0, 0, if (kind == 0) 10 else 0, if (kind == 0) 10 else 0, 1f, true, kind, parent, "norm", false)

    // ================================================================ 1. новый слой / кадр сразу виден

    @Test fun liveThumbOfUnsavedCellWinsOverDisk() {
        val t = LiveCellThumbs<String>()
        assertNull(t.get("/p/assets/c1.png"))
        assertEquals("disk", t.pick(t.get("/p/assets/c1.png"), "disk"))
        t.put("/p/assets/c1.png", "live")
        assertEquals("live", t.pick(t.get("/p/assets/c1.png"), "disk"))
        // файл записан из текстуры (тот же рисунок показан) - живая миниатюра остаётся, старая версия не мигает
        t.diskChanged("/p/assets/c1.png", shownNow = true)
        assertEquals("live", t.get("/p/assets/c1.png"))
        // файл перезаписан другим путём - живая сброшена, плитка читает диск
        t.diskChanged("/p/assets/c1.png", shownNow = false)
        assertNull(t.get("/p/assets/c1.png"))
    }

    @Test fun liveThumbsAreBounded() {
        val t = LiveCellThumbs<Int>(cap = 3)
        for (i in 0 until 5) t.put("f$i", i)
        assertEquals(3, t.size)
        assertNull("самые давние вытеснены", t.get("f0"))
        assertEquals(4, t.get("f4"))
        t.clear()
        assertEquals(0, t.size)
        assertTrue(LiveCellThumbs.shouldRetry(0, 1, hasThumb = false))
        assertFalse(LiveCellThumbs.shouldRetry(1, 1, hasThumb = false))
        assertFalse(LiveCellThumbs.shouldRetry(0, 1, hasThumb = true))
    }

    @Test fun thumbnailPathIsWiredEndToEnd() {
        val req = between(vm, "    fun requestThumb(id: Int) {", "    /** 0.8.4: живые миниатюры показанных рисунков")
        assertTrue(req.contains("val shownRel = if (_playing.value) null else cellShown[id]"))
        assertTrue(req.contains("thumbRetry(id); return@layerThumb"))
        assertTrue(req.contains("if (cellPath != null && cellShown[id] == shownRel) { liveCellThumbs.put(cellPath, img); postFrameThumbRedraw() }"))
        val inv = between(vm, "    private fun invalidateThumb(id: Int) {", "    /** 0.5.9: время последнего шага протяжки")
        // 0.8.22: заказ сразу, но заказы одного слоя сливаются и ждут конца идущего штриха (не дольше 3 с)
        assertTrue("миниатюра заказывается сразу, строка могла прекратить попытки", inv.contains("thumbJobs[id] = viewModelScope.launch {") &&
            inv.contains("PaintAutosave.thumbShouldWait(stroker != null, stylusDown, waited)") && inv.contains("thumbRetries.remove(id)"))
        // Play и протяжка по-прежнему откладывают GL-чтения (0.5.9 / спринт 54)
        assertTrue(inv.indexOf("if (_playing.value) { dropBox(id); staleAfterPlay += id; return }") in 0 until inv.indexOf("requestThumb(id)"))
        val ft = between(vm, "    fun frameThumb(layerId: Int, start: Int, decode: Boolean)", "    /** Ширина / высота рисунков")
        assertTrue(ft.contains("val live = liveCellThumbs.get(file.absolutePath)"))
        assertTrue(ft.contains("liveCellThumbs.pick(live, if (live != null) null else frameThumbs.get("))
        assertTrue(between(vm, "    private fun resetEditor()", "        cellCache.clear()").contains("liveCellThumbs.clear()"))
        // файл рисунка переписан (сохранение мазка, Liquify): живая миниатюра непоказанного рисунка уступает дисковой
        val disk = between(vm, "    private fun liveThumbDiskChanged(file: java.io.File) {", "\n    }\n")
        assertTrue(disk.contains("liveCellThumbs.diskChanged(path, shownNow)"))
        assertTrue(vm.contains("liveThumbDiskChanged(destination)") && vm.contains("frameThumbs.invalidate(file); liveThumbDiskChanged(file)"))
        val retry = between(vm, "    private fun thumbRetry(id: Int) {", "\n    }\n")
        assertTrue(retry.contains("if (n > THUMB_RETRY_MAX) { thumbRetries.remove(id); return }"))
    }

    // ================================================================ 2/3. свёртка групп - только вид

    @Test fun collapsedGroupHidesNestedRowsButNotVisibility() {
        // группа 1 (корень) -> группа 2 -> слой 3; слой 4 в корне
        val ls = listOf(layer(3, 2), layer(2, 1, kind = 1), layer(1, -1, kind = 1), layer(4))
        val open = LayerTree.flatten(ls, emptySet()).map { it.layer.id }
        assertEquals(listOf(4, 1, 2, 3), open)
        val shut = LayerTree.flatten(ls, setOf(1)).map { it.layer.id }
        assertEquals("вложенные строки скрыты", listOf(4, 1), shut)
        val inner = LayerTree.flatten(ls, setOf(2)).map { it.layer.id }
        assertEquals(listOf(4, 1, 2), inner)
        // свёрнутость не влияет на видимость на холсте
        val byId = ls.associateBy { it.id }
        assertTrue(LayerTree.isEffectivelyVisible(3, byId))
        // развернули - всё на месте, в том же порядке
        assertEquals(open, LayerTree.flatten(ls, emptySet()).map { it.layer.id })
        // строки собираются на правку (rebuildRows), не на кадр Play
        assertTrue(vm.contains("_rows.value = LayerTree.flatten(shownLayers(), collapsed)"))
    }

    @Test fun renameFromTimelineUsesStableIdAndHistory() {
        // 0.8.5: двойной тап ловит RowTapGate (обычный тап без задержки ~300 мс), переименование - то же окно
        assertTrue(tl.contains("if (t != null && t.double) { if (t.revertToggle) vm.toggleGroup(l.id); renameRow = l.id }"))
        val dlg = between(tl, "private fun TimelineRenameDialog(", "\n}\n")
        assertTrue(dlg.contains("com.vibetoon.domain.ui.CleanLayersSpec.renamed(nm.text, current) != null"))
        assertTrue(dlg.contains("vm.renameLayer(id, nm.text)"))
        val ren = between(vm, "    fun renameLayer(id: Int, name: String) {", "    fun layerNameOrNull(")
        assertTrue(ren.contains("checkpoint(\"rename\$id\", force = true)") && ren.contains("setProps(layerProps + (id to next))"))
    }

    // ================================================================ 4. флажки

    @Test fun flagsAddRemoveMoveRename() {
        var l = TimelineFlags.add(emptyList(), 24)
        l = TimelineFlags.add(l, 12)
        assertEquals(listOf(12, 24), l)
        assertEquals(l, TimelineFlags.add(l, 12))
        assertEquals(l, TimelineFlags.add(l, -1))
        var n = TimelineFlags.rename(l, emptyMap(), 24, "  припев\n ")!!
        assertEquals(mapOf(24 to "припев"), n)
        assertNull("та же подпись", TimelineFlags.rename(l, n, 24, "припев"))
        assertNull("нет флажка", TimelineFlags.rename(l, n, 5, "x"))
        // перенос: подпись едет с флажком
        val (l2, n2) = TimelineFlags.move(l, n, 24, 30, 100)!!
        assertEquals(listOf(12, 30), l2)
        assertEquals(mapOf(30 to "припев"), n2)
        // перенос на другой флажок - слияние, подпись переносимого
        val (l3, n3) = TimelineFlags.move(l2, n2, 30, 12, 100)!!
        assertEquals(listOf(12), l3)
        assertEquals(mapOf(12 to "припев"), n3)
        // за пределы проекта - к краю
        assertEquals(listOf(12, 99), TimelineFlags.move(l, emptyMap(), 24, 500, 100)!!.first)
        assertNull(TimelineFlags.move(l, n, 24, 24, 100))
        assertNull(TimelineFlags.move(l, n, 7, 9, 100))
        // удаление - вместе с подписью; пустая подпись убирает подпись
        val (l4, n4) = TimelineFlags.remove(l, n, 24)
        assertEquals(listOf(12), l4); assertTrue(n4.isEmpty())
        n = TimelineFlags.rename(l, n, 24, "   ")!!
        assertTrue(n.isEmpty())
        assertEquals(TimelineFlags.MAX_NAME, TimelineFlags.cleanName("x".repeat(100))!!.length)
        assertEquals("Флажок 2", TimelineFlags.title(l, emptyMap(), 24))
    }

    @Test fun flagHitAndDrag() {
        val l = listOf(10, 20)
        assertEquals(10, TimelineFlags.hit(l, 102f, 10f, 14f))
        assertEquals(20, TimelineFlags.hit(l, 190f, 10f, 14f))
        assertNull(TimelineFlags.hit(l, 150f, 10f, 14f))
        assertNull(TimelineFlags.hit(emptyList(), 0f, 10f, 14f))
        assertEquals(13, TimelineFlags.dragTarget(10, 31f, 10f, 100))
        assertEquals(0, TimelineFlags.dragTarget(10, -500f, 10f, 100))
        assertEquals(99, TimelineFlags.dragTarget(10, 5000f, 10f, 100))
        val (nl, nn) = TimelineFlags.normalize(listOf(5, -2, 5, 3), mapOf(5 to "a", 9 to "lost"))
        assertEquals(listOf(3, 5), nl); assertEquals(mapOf(5 to "a"), nn)
    }

    @Test fun flagNamesRoundTripInTsproj() {
        val meta = ProjectMeta("p", "n", 100, 100)
        val back = ProjectJson.decode(ProjectJson.encode(ProjectData(meta, markers = listOf(6, 30), markerNames = mapOf(30 to "припев")))).getOrThrow()
        assertEquals(listOf(6, 30), back.markers)
        assertEquals(mapOf(30 to "припев"), back.markerNames)
        // старый проект без подписей
        val old = ProjectJson.decode(ProjectJson.encode(ProjectData(meta, markers = listOf(6)))).getOrThrow()
        assertTrue(old.markerNames.isEmpty())
        assertFalse(ProjectJson.encode(ProjectData(meta, markers = listOf(6))).contains("markerNames"))
        // подпись флажка, которого нет, не загружается
        val text = ProjectJson.encode(ProjectData(meta, markers = listOf(6))).replace("\"markers\"", "\"markerNames\":{\"40\":\"x\"},\"markers\"")
        assertTrue(ProjectJson.decode(text).getOrThrow().markerNames.isEmpty())
    }

    @Test fun flagsAreUndoableAndSaved() {
        assertTrue(vm.contains("val markers: List<Int>? = null,\n        val markerNames: Map<Int, String>? = null"))
        assertTrue(vm.contains("markers = _markers.value, markerNames = _markerNames.value, meshCells = meshCells, drafts = meshDrafts)"))
        assertTrue(vm.contains("snap.markers?.let { _markers.value = it }"))
        assertTrue(vm.contains("snap.markerNames?.let { _markerNames.value = it }"))
        // позиционные копии снимка не теряют флажки
        assertEquals(2, Regex("""meshCells, drafts, markers, markerNames\)""").findAll(vm).count())
        val set = between(vm, "    private fun setFlags(", "    /** 0.8.4: поставить флажок")
        assertTrue(set.contains("checkpoint(\"flags\", force = true)") && set.contains("markDirty()"))
        assertTrue(between(vm, "    fun toggleMarker() {", "    private fun setFlags(").contains("setFlags("))
        assertTrue(vm.contains("_markerNames.value = data.markerNames"))
        assertTrue(vm.contains("markerNames = _markerNames.value)"))
        // линейка: перенос долгим нажатием, меню флажка, подписи
        assertTrue(tl.contains("awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture"))
        assertTrue(tl.contains("if (d[1] != d[0]) vm.moveFlag(d[0], d[1]) else flagMenu = d[0]"))
        assertTrue(tl.contains("if (snap != null && snap == frameS.value) flagMenu = snap"))
        assertTrue(tl.contains("TlIcon(Icons.Default.Flag, \"Маркер кадра\", active = markerHere, onLong = { showFlags = true }) { vm.toggleMarker() }"))
        val dlg = between(tl, "private fun FlagDialog(", "\n}\n")
        for (s in listOf("vm.goToFlag(frame)", "vm.moveFlag(frame, now)", "vm.deleteFlag(frame)", "vm.renameFlag(frame, text)")) assertTrue(s, dlg.contains(s))
    }

    // ================================================================ 5. ножницы и края по выделению

    @Test fun batchScissorsSkipsClipsOutsidePlayhead() {
        val clips = listOf(Clip(0, 20), Clip(30, 50), Clip(5, 15, reverse = true, speed = 2f))
        val r = TimelineSplit.clipsInside(clips, 10)
        assertEquals(setOf(0, 2), r.keys)
        assertEquals(ClipSplit.split(listOf(clips[0]), 10)!!.first(), r[0])
        assertEquals(10, r[0]!!.first.end); assertEquals(10, r[0]!!.second.start)
        // реверс - как у ClipSplit
        assertEquals(ClipSplit.split(listOf(clips[2]), 10)!!.first(), r[2])
        // плейхед на краю - не режется; ничего внутри - пусто
        assertTrue(TimelineSplit.clipsInside(clips, 0).isEmpty())
        assertTrue(TimelineSplit.clipsInside(listOf(Clip(0, 20)), 20).isEmpty())
        // старый ClipSplit по-прежнему «всё или ничего»
        assertNull(ClipSplit.split(clips, 10))
    }

    @Test fun scissorsSplitPickedCells() {
        val cells = listOf(FrameCell(0, "a.png"), FrameCell(6, "b.png", hold = 6), FrameCell(20, "c.png"))
        var n = 0
        val r = TimelineSplit.cells(cells, setOf(0, 6), 8, 30) { c -> "cut${n++}_${c.file}" }!!
        // рисунок 0 тянется до 6 - плейхед 8 вне его; рисунок 6 (длина 6) режется на 2 + 4
        assertEquals(listOf(FrameCell(0, "a.png"), FrameCell(6, "b.png", hold = 2), FrameCell(8, "cut0_b.png", hold = 4), FrameCell(20, "c.png")), r.cells)
        assertEquals(listOf("b.png" to "cut0_b.png"), r.copies)
        assertEquals(1, TimelineSplit.cellsToCut(cells, setOf(0, 6), 8, 30))
        // экспозиция без своей длины: обе части тянутся до следующего
        val r2 = TimelineSplit.cells(cells, setOf(0), 3, 30) { "x.png" }!!
        assertEquals(listOf(FrameCell(0, "a.png"), FrameCell(3, "x.png"), FrameCell(6, "b.png", hold = 6), FrameCell(20, "c.png")), r2.cells)
        assertEquals(2, FrameMath.lengthOf(r2.cells, r2.cells[1], 30) - 1)
        // плейхед в пустом промежутке после своей длины / на начале рисунка - нечего резать
        assertNull(TimelineSplit.cells(cells, setOf(6), 15, 30) { "y" })
        assertNull(TimelineSplit.cells(cells, setOf(6), 6, 30) { "y" })
        assertNull(TimelineSplit.cells(cells, emptySet(), 3, 30) { "y" })
    }

    @Test fun groupEdgeMovesAllSelectedInSync() {
        val clips = mapOf(1 to Clip(0, 20), 2 to Clip(10, 14), 3 to Clip(5, 40))
        // конец: +5 для всех, но 3 упирается в конец проекта 42 -> +2
        assertEquals(2, ClipGroupEdge.clampDelta(clips.values, ClipGroupEdge.END, 5, 42))
        // конец: -10 - плашка 2 (длина 4) не короче 1 кадра -> -3
        assertEquals(-3, ClipGroupEdge.clampDelta(clips.values, ClipGroupEdge.END, -10, 100))
        // начало: -10 - плашка 1 уже на 0 -> 0; +4 - плашка 2 -> не дальше end-1 = 13 -> +3
        assertEquals(0, ClipGroupEdge.clampDelta(clips.values, ClipGroupEdge.START, -10, 100))
        assertEquals(3, ClipGroupEdge.clampDelta(clips.values, ClipGroupEdge.START, 4, 100))
        val moved = ClipGroupEdge.apply(clips, ClipGroupEdge.START, 3)
        assertEquals(Clip(3, 20), moved[1]); assertEquals(Clip(13, 14), moved[2]); assertEquals(Clip(8, 40), moved[3])
        for (c in moved.values) assertTrue("нет нулевой/отрицательной длины", c.length >= Clip.MIN_LENGTH)
        // остальные поля плашки (скорость, реверс) не меняются
        assertEquals(2f, ClipGroupEdge.apply(mapOf(1 to Clip(0, 10, speed = 2f)), ClipGroupEdge.END, 1)[1]!!.speed)
        assertEquals(ClipGroupEdge.START, ClipGroupEdge.edgeOf(Clip(0, 10), 2, 10))
        assertEquals(ClipGroupEdge.END, ClipGroupEdge.edgeOf(Clip(0, 10), 0, 12))
        assertEquals(0, ClipGroupEdge.edgeOf(Clip(0, 10), 2, 12))
        assertEquals(0, ClipGroupEdge.clampDelta(emptyList(), ClipGroupEdge.END, 3, 10))
    }

    @Test fun batchOpsAreWiredAsOneUndo() {
        val split = between(vm, "    fun splitSelected() {", "    private fun splitCells(")
        assertTrue(split.contains("com.vibetoon.domain.project.TimelineSplit.clipsInside(items.map { clipOf(it.id) }, frame)"))
        assertEquals("одна запись Undo", 1, Regex("""checkpoint\("split", force = true\)""").findAll(split).count())
        assertTrue(split.contains("splitCells(pid, m, picked); return"))
        val cells = between(vm, "    private fun splitCells(", "    /**\n     * Дублировать")
        assertTrue(cells.contains("if (!flushPaintWithRetry()) { paintFlushFailed(); return@launch }"))
        assertTrue(cells.contains("commitCellEdit(m.id, com.vibetoon.domain.project.FrameRipple.Edit(r.cells, r.target, duration())"))
        val edge = between(vm, "    fun dragClipEdge(id: Int, start: Int, end: Int) {", "    private fun editClip(")
        assertTrue(edge.contains("if (others.isEmpty()) { setClip(id, start, end); return }"))
        assertTrue(edge.contains("checkpoint(\"clipgroup\")"))
        assertTrue(edge.contains("ClipGroupEdge.clampDelta(all.values, edge, want, duration())"))
        assertTrue(tl.contains("1 -> vm.dragClipEdge(id, vm.snapClipDrag(id, 1, f, clip.value.end, th), clip.value.end)"))
        assertTrue(tl.contains("2 -> vm.dragClipEdge(id, clip.value.start, vm.snapClipDrag(id, 2, clip.value.start, f, th))"))
    }

    @Test fun timelineButtonsHaveTooltipsAndGroups() {
        val icon = between(tl, "private fun TlIcon(", "private fun TlDivider()")
        assertTrue(icon.contains("tooltip = { PlainTooltip { androidx.compose.material3.Text(label) } }"))
        assertTrue(icon.contains("onLongClick = onLong ?: { tipScope.launch { tip.show() }; Unit }"))
        assertTrue("цель подсветки уроков сохранена", icon.contains(".coachTarget(desc)"))
        assertTrue(Regex("TlDivider\\(\\)").findAll(tl).count() >= 4)
        // все прежние кнопки на месте
        for (b in listOf("\"Магнит\"", "\"Разрезать клип\"", "\"Лесенка\"", "\"Предыдущий маркер\"", "\"Следующий маркер\"", "\"Сцены\"", "\"Длительность и FPS\""))
            assertTrue(b, tl.contains(b))
    }

    // ================================================================ 6. камера и уроки

    @Test fun frameBoundsFollowTheView() {
        assertTrue(CanvasBounds.persistentShown(true, false))
        assertFalse(CanvasBounds.persistentShown(true, true))
        assertFalse(CanvasBounds.persistentShown(false, false))
        assertTrue(CanvasBounds.persistentDim(true) > CanvasBounds.persistentDim(false))
        // поворот, зум и сдвиг вида: углы рамки - те же точки, что Camera.toScreen (рендер)
        val cam = Camera(zoom = 1.7f, panX = 30f, panY = -12f, rotDeg = 33f, flipX = true)
        val q = CanvasBounds.screenQuad(cam, 1080f, 1920f, 1280, 720)!!
        val (x, y) = cam.toScreen(1280f, 720f, 1080f, 1920f, 1280, 720)
        assertEquals(x, q[4], 1e-3f); assertEquals(y, q[5], 1e-3f)
        // поворот экрана (другой вид) - рамка пересчитывается
        val q2 = CanvasBounds.screenQuad(cam, 1920f, 1080f, 1280, 720)!!
        assertFalse(q2.contentEquals(q))
        // центр холста внутри рамки
        val (cx, cy) = cam.toScreen(640f, 360f, 1080f, 1920f, 1280, 720)
        assertTrue(CanvasBounds.inside(q, cx, cy))
        assertNull(CanvasBounds.screenQuad(cam, 0f, 100f, 10, 10))
        val screen = kt("ui/MainScreen.kt")
        assertTrue(screen.contains("FrameBoundsLayer(vm)   // 0.8.4"))
        assertTrue(screen.contains("if (!frameBoundsOn) drawCanvasBounds(view, f)"))
        assertTrue(kt("ui/shell/EditorShell.kt").contains("CoachMenuItem(\"Границы кадра\""))
        assertTrue(vm.contains("appPrefs().getBoolean(com.vibetoon.domain.render.CanvasBounds.PREF, true)"))
    }

    @Test fun cameraLessonIsDetailedAndPointsAtRealControls() {
        val cam = tut.substring(tut.indexOf("Tutorial(\"Камера: Pan и Zoom\"")).let { it.substring(0, it.indexOf("\n    , Tutorial(")) }
        val steps = Regex("""TutorialStep\("([^"]+)"""").findAll(cam).map { it.groupValues[1] }.toList()
        assertTrue("шагов: ${steps.size}", steps.size >= 8)
        for (s in listOf("Добавьте камеру", "Кадр и его границы", "Положение камеры", "Приближение и поворот", "Ключи движения", "Плавность движения", "Параллакс"))
            assertTrue(s, s in steps)
        for (b in listOf("\"Границы кадра\"", "\"Кривые (Easing)\"", "\"Глубина (параллакс)\"", "\"Маркер кадра\"", "\"Играть\""))
            assertTrue(b, cam.contains(b))
        val flags = tut.substring(tut.indexOf("Tutorial(\"Флажки, ножницы и плашки\"")).let { it.substring(0, it.indexOf("\n    , Tutorial(")) }
        for (b in listOf("\"Маркер кадра\"", "\"Разрезать клип\"", "«Перейти»", "«На плейхед»", "«Удалить флажок»", "«Имя слоя»"))
            assertTrue(b, flags.contains(b))
        // названные в уроке подписи существуют в интерфейсе
        for (s in listOf("\"Перейти\"", "\"На плейхед\"", "\"Удалить флажок\"", "\"Имя слоя\"")) assertTrue(s, tl.contains(s))
    }

    // ================================================================ сквозной сценарий

    @Test fun heavyScenarioStaysConsistent() {
        // части персонажа на отрезках между флажками, разрез по плейхеду, синхронное удлинение и Undo-снимки флажков
        var flags = listOf(0, 24, 48, 72)
        val names = mapOf(24 to "куплет", 48 to "припев")
        val parts = (1..6).associateWith { Clip(flags[it % 3], flags[it % 3 + 1]) }
        val cut = TimelineSplit.clipsInside(parts.values.toList(), 30)
        assertTrue(cut.isNotEmpty())
        for ((i, p) in cut) { assertEquals(parts.values.toList()[i].start, p.first.start); assertEquals(30, p.second.start); assertEquals(parts.values.toList()[i].end, p.second.end) }
        val grown = ClipGroupEdge.apply(parts, ClipGroupEdge.END, ClipGroupEdge.clampDelta(parts.values, ClipGroupEdge.END, 10, 80))
        for ((k, c) in grown) { assertTrue(c.end <= 80); assertEquals(parts[k]!!.start, c.start) }
        val undo = flags to names
        val moved = TimelineFlags.move(flags, names, 48, 50, 80)!!
        flags = moved.first
        assertEquals(mapOf(24 to "куплет", 50 to "припев"), moved.second)
        // «Undo» - возвращаем снимок
        assertEquals(listOf(0, 24, 48, 72), undo.first)
        assertNotNull(TimelineFlags.move(flags, moved.second, 50, 48, 80))
    }
}
