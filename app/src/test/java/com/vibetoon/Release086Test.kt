package com.vibetoon

import com.vibetoon.domain.anim.NewLayerLength
import com.vibetoon.domain.project.Clip
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.FrameCycle
import com.vibetoon.domain.project.FrameMath
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import com.vibetoon.domain.raster.DeformBrush
import com.vibetoon.domain.raster.SelectionExitSync
import com.vibetoon.domain.raster.SelectionSourcePolicy
import com.vibetoon.domain.render.CanvasBounds
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.8.6: рамка камеры как в ToonSquid (без камеры холст чистый), чёткая кисть деформации (Catmull-Rom с зажимом),
 * умная длина новых слоёв, перо точно под стилусом после «выделить → переместить → снять выделение», «Зациклить».
 */
class Release086Test {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun src(path: String) = file("src/main/$path").readText()
    private fun kt(path: String) = src("java/com/vibetoon/$path")
    private val vm by lazy { kt("ui/MainViewModel.kt") }
    private val screen by lazy { kt("ui/MainScreen.kt") }
    private val tl by lazy { kt("ui/timeline/TimelinePanel.kt") }
    private val shell by lazy { kt("ui/shell/EditorShell.kt") }
    private val tut by lazy { kt("ui/projects/TutorialsScreen.kt") }

    private fun between(text: String, a: String, b: String): String {
        val i = text.indexOf(a)
        assertTrue("нет «$a»", i >= 0)
        val j = text.indexOf(b, i + a.length)
        return if (j < 0) text.substring(i) else text.substring(i, j)
    }

    // ================================================================ 1. рамка камеры

    @Test fun noCameraMeansCleanCanvas() {
        // без слоя «Камера» оверлея нет при любых настройках
        assertFalse(CanvasBounds.cameraOverlayShown(true, false))
        assertFalse(CanvasBounds.cameraOverlayShown(false, false))
        assertFalse(CanvasBounds.cameraPresent(-1, hiddenByEye = false, inScene = true))
        // с камерой - рамка; пока идёт подгонка (рамка трансформации), её рисует рамка подгонки
        assertTrue(CanvasBounds.cameraOverlayShown(true, true))
        assertFalse(CanvasBounds.cameraOverlayShown(true, true, fittingNow = true))
        assertFalse(CanvasBounds.cameraOverlayShown(false, true))
    }

    @Test fun cameraVisibilityAndSceneControlOverlay() {
        assertTrue(CanvasBounds.cameraPresent(7, hiddenByEye = false, inScene = true))
        assertFalse(CanvasBounds.cameraPresent(7, hiddenByEye = true, inScene = true))
        assertFalse(CanvasBounds.cameraPresent(7, hiddenByEye = false, inScene = false))
        // VM: глаз камеры и сцена кадра, пересчёт и при пересборке слоёв, и после каждой сцены
        val f = between(vm, "private fun refreshCameraOverlay()", "\n    }")
        assertTrue(f.contains("hiddenByEye(cam)"))
        assertTrue(f.contains("SceneCanvas.visibleIn(_scenes.value, cam"))
        assertTrue(f.contains("SceneMath.at(_scenes.value, _frame.value)"))
        assertTrue(vm.contains("refreshCameraOverlay()   // 0.8.4; 0.8.6"))
        assertTrue(vm.contains("refreshCameraOverlay()   // 0.8.6: глаз камеры"))
    }

    @Test fun uniformGrayDimmingAndCrispFrame() {
        assertEquals(0f, CanvasBounds.outsideAlpha(false), 0f)
        val a = CanvasBounds.outsideAlpha(true)
        assertTrue("содержимое видно сквозь затемнение", a in 0.3f..0.7f)
        assertTrue(CanvasBounds.OUTSIDE_GRAY in 0x20..0x80)
        assertTrue(CanvasBounds.FRAME_DP in 1f..2f)
        // рамка камеры - сплошная, по формулам вида (зум/сдвиг/поворот), с затемнением EvenOdd
        val draw = between(screen, "DrawScope.drawCameraFrame(", "\n}\n")
        assertTrue(draw.contains("CanvasBounds.screenQuad(view.camera"))
        assertTrue(draw.contains("PathFillType.EvenOdd"))
        assertFalse(draw.contains("dashPathEffect"))
        // граница кадра при подгонке тоже без пунктира
        val bounds = between(screen, "DrawScope.drawCanvasBounds(", "\n}\n")
        assertFalse(bounds.contains("dashPathEffect"))
        // постоянный слой рамки требует камеру
        val layer = between(screen, "private fun FrameBoundsLayer(", "\n}\n")
        assertTrue(layer.contains("if (!on || !cam) return"))
        assertTrue(layer.contains("drawCameraFrame(view, com.vibetoon.domain.render.CanvasBounds.outsideAlpha(dimOn))"))
        assertTrue(screen.contains("if (boundsOn) drawCameraFrame(view"))
    }

    @Test fun dimToggleIsAPersistentSettingNextToFrameBounds() {
        assertEquals("camera_outside_dim", CanvasBounds.PREF_DIM)
        assertTrue(shell.contains("CoachMenuItem(\"Затемнение за камерой\""))
        assertTrue(shell.indexOf("CoachMenuItem(\"Затемнение за камерой\"") > shell.indexOf("CoachMenuItem(\"Границы кадра\""))
        assertTrue(vm.contains("appPrefs().getBoolean(com.vibetoon.domain.render.CanvasBounds.PREF_DIM, true)"))
        assertTrue(vm.contains("putBoolean(com.vibetoon.domain.render.CanvasBounds.PREF_DIM, on)"))
    }

    @Test fun cameraLessonDescribesNewOverlay() {
        val cam = tut.substring(tut.indexOf("Tutorial(\"Камера: Pan и Zoom\"")).let { it.substring(0, it.indexOf("\n    , Tutorial(")) }
        assertTrue(cam.contains("Без камеры холст чистый"))
        assertTrue(cam.contains("\"Затемнение за камерой\""))
        assertTrue(cam.contains("Приближение камеры остаётся резким"))
    }

    // ================================================================ 2. кисть деформации

    private fun img(w: Int, h: Int, f: (Int, Int) -> IntArray): ByteArray {
        val b = ByteArray(w * h * 4)
        for (y in 0 until h) for (x in 0 until w) { val p = f(x, y); for (c in 0..3) b[(y * w + x) * 4 + c] = p[c].toByte() }
        return b
    }

    private fun push(src: ByteArray, w: Int, h: Int, bicubic: Boolean): ByteArray {
        val s = DeformBrush.Session(src, 0, w, h).also { it.bicubic = bicubic }
        val out = src.copyOf()
        // несколько коротких толчков вбок: дробные сдвиги поля
        var cx = 20f
        repeat(6) {
            val rc = s.dab(DeformBrush.Mode.PUSH, cx, 32f, 14f, 0.37f, 1f, 0f)
            if (rc != null) s.render(out, 0, rc)
            cx += 0.7f
        }
        s.render(out, 0, com.vibetoon.domain.raster.IRect(0, 0, w, h))
        return out
    }

    @Test fun bicubicKeepsThinLinesSharperThanBilinear() {
        val w = 64; val h = 64
        // тонкая (1 px) чёрная линия на прозрачном
        val src = img(w, h) { x, _ -> if (x == 20) intArrayOf(0, 0, 0, 255) else intArrayOf(0, 0, 0, 0) }
        val cub = push(src, w, h, true)
        val lin = push(src, w, h, false)
        var eCub = 0L; var eLin = 0L
        var changed = false
        for (i in 0 until w * h) {
            val a = cub[i * 4 + 3].toInt() and 0xFF; val b = lin[i * 4 + 3].toInt() and 0xFF
            eCub += a.toLong() * a; eLin += b.toLong() * b
            if (a != b) changed = true
        }
        assertTrue("выборки должны различаться", changed)
        // энергия альфы - мера чёткости: размытие растекает линию и снижает пик
        assertTrue("Catmull-Rom чётче: $eCub > $eLin", eCub > eLin)
    }

    @Test fun clampPreventsRingingAndDarkHalos() {
        val w = 64; val h = 64
        // край: слева непрозрачный красный (premultiplied), справа полупрозрачный синий
        val src = img(w, h) { x, y -> if (x < 22) intArrayOf(200, 10, 10, 255) else if ((x + y) % 7 == 0) intArrayOf(0, 0, 60, 60) else intArrayOf(0, 0, 0, 0) }
        val out = push(src, w, h, true)
        for (y in 0 until h) for (x in 0 until w) {
            val o = (y * w + x) * 4
            val a = out[o + 3].toInt() and 0xFF
            // premultiplied: цвет не ярче альфы (иначе - светлый/тёмный ореол)
            for (c in 0..2) assertTrue("цвет > альфы в ($x,$y)", (out[o + c].toInt() and 0xFF) <= a)
        }
        // сплошная заливка точна: внутри однородной области значения не меняются
        val flat = img(w, h) { _, _ -> intArrayOf(90, 120, 30, 255) }
        val f2 = push(flat, w, h, true)
        assertArrayEquals(flat, f2)
    }

    @Test fun deformRenderStaysAllocationFreeAndDirtyRectOnly() {
        val d = kt("domain/raster/DeformBrush.kt")
        val body = between(d, "private fun sampleQ(", "/** Прежняя (0.8.2) билинейная выборка")
        assertFalse("без выделения памяти на пиксель", body.contains("IntArray(") || body.contains("FloatArray(") || body.contains("ByteArray("))
        assertTrue(body.contains("CR[wx"))
        assertTrue(d.contains("var bicubic: Boolean = true"))
        // таблица весов: каждая строка суммируется в 256 (точная заливка)
        for (f in 0..32) assertEquals(256, (0..3).sumOf { DeformBrush.CR[f * 4 + it] })
    }

    // ================================================================ 3. умная длина нового слоя

    private val win = NewLayerLength.Window(firstFrame = 0f, visibleFrames = 100f, framePx = 10f, density = 2f)

    @Test fun fullModeKeepsOldBehaviour() {
        assertNull(NewLayerLength.range(NewLayerLength.Mode.FULL, 10, 1000, win))
    }

    @Test fun smartLengthFitsVisibleWindowWithMargin() {
        val r = NewLayerLength.range(NewLayerLength.Mode.SMART, 10, 1000, win)!!
        assertEquals(10, r.first)
        val margin = win.framesFor(NewLayerLength.EDGE_MARGIN_DP)   // 16 dp × 2 / 10 px = 4 кадра
        assertEquals(4, margin)
        assertEquals(100 - margin, r.last + 1)   // правый край виден, с полем
        // плейхед правее окна (прокручено) - длина по ширине окна
        val r2 = NewLayerLength.range(NewLayerLength.Mode.SMART, 500, 1000, win)!!
        assertEquals(500, r2.first); assertEquals(100 - margin, r2.last - r2.first + 1)
    }

    @Test fun smartLengthHasMinimumGrabWidth() {
        // плейхед у правого края окна - плашка не короче MIN_GRAB_DP
        val r = NewLayerLength.range(NewLayerLength.Mode.SMART, 98, 1000, win)!!
        val min = win.framesFor(NewLayerLength.MIN_GRAB_DP)
        assertEquals(min, r.last - r.first + 1)
    }

    @Test fun smartLengthClampedByFreeSpaceAndLimit() {
        // до конца проекта осталось 5 кадров
        val r = NewLayerLength.range(NewLayerLength.Mode.SMART, 95, 100, win)!!
        assertEquals(95, r.first); assertEquals(99, r.last)
        // конец сцены - предел
        val s = NewLayerLength.range(NewLayerLength.Mode.SMART, 10, 1000, win, limit = 30)!!
        assertEquals(10, s.first); assertEquals(29, s.last)
    }

    @Test fun invalidWindowFallsBackAndWholeProjectIsNull() {
        val bad = NewLayerLength.Window(0f, 0.5f, 10f, 2f)
        assertFalse(bad.valid)
        val r = NewLayerLength.range(NewLayerLength.Mode.SMART, 0, 1000, bad)!!
        assertEquals(NewLayerLength.FALLBACK_FRAMES, r.last + 1)
        assertEquals(0 until NewLayerLength.FALLBACK_FRAMES, NewLayerLength.range(NewLayerLength.Mode.SMART, 0, 1000, null))
        // плашка на весь проект - «без плашки»
        assertNull(NewLayerLength.range(NewLayerLength.Mode.SMART, 0, 40, win))
        assertNull(NewLayerLength.range(NewLayerLength.Mode.SMART, 0, 1, win))
    }

    @Test fun modeIsStoredInProjectAndDefaults() {
        assertEquals(NewLayerLength.Mode.SMART, NewLayerLength.DEFAULT)
        assertEquals(NewLayerLength.Mode.FULL, NewLayerLength.Mode.of("full"))
        assertEquals(NewLayerLength.DEFAULT, NewLayerLength.Mode.of("??"))
        val meta = ProjectMeta("p", "n", 100, 100, layerLength = "full")
        val back = ProjectJson.decode(ProjectJson.encode(ProjectData(meta))).getOrThrow()
        assertEquals("full", back.meta.layerLength)
        val none = ProjectJson.decode(ProjectJson.encode(ProjectData(ProjectMeta("p", "n", 100, 100)))).getOrThrow()
        assertEquals("", none.meta.layerLength)
        assertTrue(NewLayerLength.JSON_KEY in ProjectJson.META_KEYS)
        // неизвестное значение не попадает в проект
        val text = ProjectJson.encode(ProjectData(meta)).replace(Regex("\"layerLength\"\\s*:\\s*\"full\""), "\"layerLength\": \"weird\"")
        assertTrue(text.contains("weird"))
        assertEquals("", ProjectJson.decode(text).getOrThrow().meta.layerLength)
    }

    @Test fun autoClipRoundtripsAndDoesNotTurnLayerIntoDrawingLayer() {
        val meta = ProjectMeta("p", "n", 100, 100)
        val clips = hashMapOf(5 to Clip(3, 40, auto = true), 6 to Clip(0, 10))
        val back = ProjectJson.decode(ProjectJson.encode(ProjectData(meta, clips = clips))).getOrThrow()
        assertTrue(back.clips[5]!!.auto)
        assertFalse(back.clips[6]!!.auto)
        assertEquals(Clip(3, 40, auto = true), back.clips[5])
        // VM: плашка умной длины не делает слой слоем-рисунком
        assertTrue(vm.contains("FrameMath.layerMode(m.cells.size, _clips.value[m.id]?.let { !it.auto } == true)"))
        assertTrue(vm.contains("return Clip(r.first, r.last + 1, auto = true)"))
        // обычная плашка (без смены времени) не мешает переносу выделения за край
        assertTrue(SelectionSourcePolicy.moveSafeClip(null))
        assertTrue(SelectionSourcePolicy.moveSafeClip(Clip(3, 40, auto = true)))
        assertFalse(SelectionSourcePolicy.moveSafeClip(Clip(3, 40, speed = 2f)))
        assertFalse(SelectionSourcePolicy.moveSafeClip(Clip(3, 40, loop = true)))
    }

    @Test fun smartLengthIsWiredIntoLayerCreationAndTimeline() {
        assertTrue(vm.contains("SceneMath.at(_scenes.value, f)?.end"))
        assertTrue(vm.contains("smartLayerClip()"))
        assertTrue(tl.contains("vm.reportTimelineWindow("))
        assertTrue(tl.contains("Новый слой: умная длина (по окну)"))
        assertTrue(tl.contains("Новый слой: на весь таймлайн"))
    }

    // ================================================================ 4. перо после переноса выделения

    @Test fun exitResetsMoveModesOnly() {
        assertEquals(0, SelectionExitSync.modeAfterExit(2))
        assertEquals(0, SelectionExitSync.modeAfterExit(7))
        assertEquals(1, SelectionExitSync.modeAfterExit(1))
        assertEquals(11, SelectionExitSync.modeAfterExit(11))
        assertEquals(0, SelectionExitSync.modeAfterExit(0))
    }

    @Test fun sizeMismatchDetection() {
        assertFalse(SelectionExitSync.sizeMismatch(intArrayOf(100, 80), intArrayOf(100, 80)))
        assertTrue(SelectionExitSync.sizeMismatch(intArrayOf(100, 80), intArrayOf(140, 80)))
        assertTrue(SelectionExitSync.sizeMismatch(null, intArrayOf(140, 80)))
        assertFalse(SelectionExitSync.sizeMismatch(intArrayOf(100, 80), null))
        assertFalse(SelectionExitSync.sizeMismatch(intArrayOf(100, 80), intArrayOf(0, 0)))
    }

    @Test fun penLandsExactlyUnderStylusAfterExpandedMove() {
        // слой 100×80 на холсте 1:1; перенос выделения расширил текстуру влево и вверх на 40×20 (рамка слоя тоже)
        val before = floatArrayOf(0f, 0f, 100f, 0f, 100f, 80f, 0f, 80f)
        val after = floatArrayOf(-40f, -20f, 100f, -20f, 100f, 80f, -40f, 80f)
        val pen = 37.5f to 61.25f
        // верная геометрия (VM сверила размер с GL): штамп - ровно под пером
        val px = SelectionExitSync.layerPixel(after, 140, 100, pen.first, pen.second)!!
        val back = SelectionExitSync.canvasPoint(after, 140, 100, px[0], px[1])!!
        assertEquals(pen.first, back[0], 1e-3f); assertEquals(pen.second, back[1], 1e-3f)
        assertEquals(77.5f, px[0], 1e-3f); assertEquals(81.25f, px[1], 1e-3f)
        // устаревший размер (до переноса) - именно тот «мимо», что видел тестер
        val stale = SelectionExitSync.layerPixel(after, 100, 80, pen.first, pen.second)!!
        val wrong = SelectionExitSync.canvasPoint(after, 140, 100, stale[0], stale[1])!!
        assertTrue(kotlin.math.hypot(wrong[0] - pen.first, wrong[1] - pen.second) > 5f)
        // без переноса - тождество
        val id = SelectionExitSync.layerPixel(before, 100, 80, pen.first, pen.second)!!
        assertEquals(pen.first, id[0], 1e-4f); assertEquals(pen.second, id[1], 1e-4f)
        assertNull(SelectionExitSync.layerPixel(floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f), 10, 10, 1f, 1f))
    }

    @Test fun penSyncIsWiredOnDeselectAndAfterMove() {
        val clear = between(vm, "fun clearSelection() {", "\n    }")
        assertTrue(clear.contains("syncPaintGeometry(had, exit = true)"))
        val sync = between(vm, "private fun syncPaintGeometry(", "\n    fun invertSelection()")
        assertTrue(sync.contains("SelectionExitSync.modeAfterExit(rasterMode)"))
        assertTrue(sync.contains("deformInvScene = null"))
        assertTrue(sync.contains("textureAfterUploads(id)"))
        assertTrue(sync.contains("SelectionExitSync.sizeMismatch(paintSizes[id], gl)"))
        assertTrue(sync.contains("id in cellBusy || id in playCellHold"))
        assertTrue(vm.contains("syncPaintGeometry(s.id, exit = false)"))
    }

    // ================================================================ 5. «Зациклить»

    @Test fun cycleRepeatsLinkedDrawings() {
        val cells = listOf(FrameCell(0, "a", 2), FrameCell(2, "b", 2), FrameCell(4, "c", 3))
        val r = FrameCycle.make(cells, setOf(0, 2), 2, 10, 1000)!!
        val out = r.edit.cells
        // a b | a b a b | c (сдвинут на 8)
        assertEquals(listOf(0, 2, 4, 6, 8, 10, 12), out.map { it.start })
        assertEquals(listOf("a", "b", "a", "b", "a", "b", "c"), out.map { it.file })
        assertEquals(setOf(4, 6, 8, 10), r.starts)
        // повторы - те же файлы (правка исходника видна в повторах), новых файлов нет
        assertEquals(setOf("a", "b", "c"), out.map { it.file }.toSet())
        assertEquals(setOf(0, 2, 4, 6, 8, 10), FrameCycle.linked(out))
        assertEquals(listOf("a", "b"), FrameCycle.distinctFiles(out, r.starts))
        // длина проекта выросла на повторы
        assertTrue(r.edit.duration >= 15)
        assertEquals(3, FrameMath.lengthOf(out, out.last(), r.edit.duration))
    }

    @Test fun cycleOfSingleDrawingAndLimits() {
        val cells = listOf(FrameCell(0, "a", 3), FrameCell(3, "b", 0))
        val r = FrameCycle.make(cells, setOf(0), 3, 12, 1000)!!
        assertEquals(listOf(0, 3, 6, 9, 12), r.edit.cells.map { it.start })
        assertEquals(listOf("a", "a", "a", "a", "b"), r.edit.cells.map { it.file })
        assertNull(FrameCycle.make(cells, setOf(0), 0, 12, 1000))
        assertNull(FrameCycle.make(cells, setOf(0), FrameCycle.MAX_REPEATS + 1, 12, 1000))
        assertNull(FrameCycle.make(cells, emptySet(), 1, 12, 1000))
        assertNull("нет места", FrameCycle.make(cells, setOf(0), 3, 12, 14))
    }

    @Test fun cycleIsOneUndoStepInTimeline() {
        val f = between(vm, "fun makeFrameCycle(repeats: Int) {", "\n    }")
        assertTrue(f.contains("FrameCycle.make(m.cells, starts, repeats"))
        assertTrue(f.contains("commitGroup(m, r,"))
        assertTrue(tl.contains("vm.makeFrameCycle(n)"))
        assertTrue(tl.contains("coachTarget(\"Зациклить\")"))
        val fbf = tut.substring(tut.indexOf("\"Покадровая анимация\", \"Рисунки, длина кадра и калька\"")).let { it.substring(0, it.indexOf("\n    , Tutorial(")) }
        assertTrue(fbf.contains("TutorialStep(\"Зациклить рисунки\""))
    }

    // ================================================================ 6. версия, документы

    private fun doc(name: String) = file("../docs/$name").takeIf { it.exists() }?.readText() ?: File("docs/$name").readText()

    @Test fun versionAndDocsUpdated() {
        val gradle = file("build.gradle.kts").takeIf { it.exists() }?.readText() ?: File("app/build.gradle.kts").readText()
        assertTrue(Regex("versionCode = (8[6-9]|9\\d|\\d{3,})").containsMatchIn(gradle))
        assertTrue(doc("CHANGELOG_RU.md").contains("## 0.8.6"))
        assertTrue(doc("CHANGELOG_RU.md").contains("0.6.1–0.8.6"))
        assertTrue(doc("RELEASE_NOTES_RU.md").contains("# VibeToon 0.8."))   // 0.8.7+: заголовок нового выпуска
        assertTrue(doc("testing/TESTING_GUIDE_RU.md").contains("## 140. 0.8.6"))
        assertTrue(doc("SPRINT_SETTINGS_RU.md").contains("#### 0.8.6"))
        assertTrue(Regex("0\\.6\\.1–0\\.8\\.([6-9])").containsMatchIn(doc("OPTIMIZATION_SUMMARY_RU.md")))   // сводка растёт с выпусками
        assertTrue(doc("CHANGELOG_RU.md").contains("Резервная копия вручную"))
    }
}
