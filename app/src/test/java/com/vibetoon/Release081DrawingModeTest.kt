package com.vibetoon

import com.vibetoon.domain.input.PressureCursor
import com.vibetoon.domain.input.StylusTakeover
import com.vibetoon.domain.raster.DeformBrush
import com.vibetoon.domain.raster.IRect
import com.vibetoon.domain.raster.SelectionAutoFrame
import com.vibetoon.domain.raster.SelectionEdge
import com.vibetoon.domain.raster.TransformBox
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.8.1: режим рисования перед финальной версией - выделение (в т.ч. лассо и мелкие фрагменты) с рамкой сразу по
 * выделенному, кисти деформации прямо по пикселям (Сжатие, Расширение, Толкание, Вихрь), круг курсора по нажиму пера
 * (переключатель в «Стилусе»), новый значок ластика; переводы и документы.
 */
class Release081DrawingModeTest {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun src(path: String) = file("src/main/$path").readText()
    private fun kt(path: String) = src("java/com/vibetoon/$path")
    private val vm by lazy { kt("ui/MainViewModel.kt") }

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

    // ---- слой для кистей деформации: RGBA premultiplied с отступом 8 (как LayerPx) ----

    private val off = 8
    private fun layer(w: Int, h: Int, opaque: (Int, Int) -> Boolean): ByteArray {
        val b = ByteArray(off + w * h * 4)
        for (y in 0 until h) for (x in 0 until w) if (opaque(x, y)) {
            val o = off + (y * w + x) * 4
            b[o] = 200.toByte(); b[o + 1] = 40; b[o + 2] = 10; b[o + 3] = -1
        }
        return b
    }
    private fun alpha(b: ByteArray, w: Int, x: Int, y: Int) = b[off + (y * w + x) * 4 + 3].toInt() and 0xFF
    private fun render(s: DeformBrush.Session, src: ByteArray): ByteArray {
        val out = src.copyOf()
        s.render(out, off, IRect(0, 0, s.w, s.h))
        return out
    }
    /** Центр масс непрозрачности строки [y] в пределах [x0]..[x1]. */
    private fun centroid(b: ByteArray, w: Int, y: Int, x0: Int, x1: Int): Double {
        var m = 0.0; var sx = 0.0
        for (x in x0..x1) { val a = alpha(b, w, x, y).toDouble(); m += a; sx += a * (x + 0.5) }
        return if (m == 0.0) Double.NaN else sx / m
    }
    private fun premultipliedOk(b: ByteArray): Boolean {
        var i = off
        while (i + 3 < b.size) {
            val a = b[i + 3].toInt() and 0xFF
            for (c in 0..2) if ((b[i + c].toInt() and 0xFF) > a) return false
            i += 4
        }
        return true
    }

    // ---- DeformBrush: спад, сила, режимы ----

    @Test fun falloffIsSoftAndBounded() {
        assertEquals(1f, DeformBrush.falloff(0f, 20f), 1e-6f)
        assertEquals(0f, DeformBrush.falloff(20f, 20f), 0f)
        assertEquals(0f, DeformBrush.falloff(30f, 20f), 0f)
        assertEquals(0f, DeformBrush.falloff(Float.NaN, 20f), 0f)
        assertEquals(0f, DeformBrush.falloff(1f, 0f), 0f)
        var prev = 1.01f
        for (d in 0..20) { val f = DeformBrush.falloff(d.toFloat(), 20f); assertTrue(f <= prev); prev = f }
        assertEquals(0.5f, DeformBrush.falloff(10f, 20f), 1e-6f)   // smoothstep: середина - ровно половина
    }

    @Test fun strengthFollowsPressureFingerIsFull() {
        assertEquals(0.6f, DeformBrush.strength(0.6f, 0f), 1e-6f)       // палец / перо без датчика - нажим 1
        assertEquals(0.6f, DeformBrush.strength(0.6f, Float.NaN), 1e-6f)
        assertEquals(0.3f, DeformBrush.strength(0.6f, 0.5f), 1e-6f)
        assertEquals(1f, DeformBrush.strength(3f, 1f), 1e-6f)
        assertTrue(DeformBrush.strength(1f, 0.001f) >= 0.05f - 1e-6f)  // лёгкое касание пера всё равно действует
        assertEquals(0f, DeformBrush.strength(Float.NaN, 1f), 0f)
    }

    @Test fun modesHaveStableIdsAndRuNames() {
        assertEquals(listOf("Сжатие", "Расширение", "Толкание", "Вихрь"), DeformBrush.Mode.entries.map { it.ru })
        for (m in DeformBrush.Mode.entries) assertEquals(m, DeformBrush.Mode.of(m.id))
        assertEquals(DeformBrush.Mode.PINCH, DeformBrush.Mode.of(99))
        assertEquals(1f, DeformBrush.spacing(2f), 0f)
        assertEquals(10f, DeformBrush.spacing(50f), 1e-6f)
    }

    @Test fun stepIsZeroOutsideCircle() {
        val out = FloatArray(2)
        for (m in DeformBrush.Mode.entries) assertFalse(DeformBrush.step(m, 50f, 50f, 0f, 0f, 20f, 1f, 3f, 0f, out))
        assertTrue(DeformBrush.step(DeformBrush.Mode.PINCH, 10f, 0f, 0f, 0f, 20f, 1f, 0f, 0f, out))
        assertTrue(out[0] > 0f)    // точка берёт цвет дальше от центра - содержимое стягивается
        assertTrue(DeformBrush.step(DeformBrush.Mode.EXPAND, 10f, 0f, 0f, 0f, 20f, 1f, 0f, 0f, out))
        assertTrue(out[0] < 0f)
        assertTrue(DeformBrush.step(DeformBrush.Mode.PUSH, 0f, 0f, 0f, 0f, 20f, 1f, 4f, 0f, out))
        assertEquals(-4f, out[0], 1e-5f)  // цвет берётся «сзади» по ходу мазка
    }

    @Test fun rectIsLimitedToBrushAndLayer() {
        fun eq(x: Int, y: Int, w: Int, h: Int, r: IRect?) { assertNotNull(r); assertEquals(listOf(x, y, w, h), listOf(r!!.x, r.y, r.w, r.h)) }
        eq(0, 0, 11, 11, DeformBrush.rect(100, 100, 0f, 0f, 10f))
        eq(40, 40, 21, 21, DeformBrush.rect(100, 100, 50f, 50f, 10f))
        assertNull(DeformBrush.rect(100, 100, -50f, -50f, 10f))
        assertNull(DeformBrush.rect(100, 100, Float.NaN, 5f, 10f))
        assertNull(DeformBrush.rect(0, 100, 5f, 5f, 10f))
    }

    @Test fun pinchPullsContentTowardCenter() {
        val w = 64; val h = 64
        val src = layer(w, h) { x, _ -> x == 40 || x == 41 }
        val s = DeformBrush.Session(src, off, w, h)
        assertEquals(41.0, centroid(render(s, src), w, 32, 33, 50), 1e-9)
        repeat(12) { s.dab(DeformBrush.Mode.PINCH, 32f, 32f, 20f, 1f) }
        val out = render(s, src)
        assertTrue("линия подтянулась к центру", centroid(out, w, 32, 33, 50) < 39.0)
        assertEquals(0, alpha(out, w, 38, 2))   // вне круга кисти - без изменений
        assertTrue(premultipliedOk(out))
    }

    @Test fun expandPushesContentOut() {
        val w = 64; val h = 64
        val src = layer(w, h) { x, _ -> x == 40 || x == 41 }
        val s = DeformBrush.Session(src, off, w, h)
        repeat(12) { s.dab(DeformBrush.Mode.EXPAND, 32f, 32f, 20f, 1f) }
        val out = render(s, src)
        assertTrue("линия отодвинулась от центра", centroid(out, w, 32, 33, 63) > 42.0)
        assertTrue(premultipliedOk(out))
    }

    @Test fun pushDragsAlongStroke() {
        val w = 64; val h = 64
        val src = layer(w, h) { x, _ -> x == 30 || x == 31 }
        val s = DeformBrush.Session(src, off, w, h)
        for (i in 0 until 6) s.dab(DeformBrush.Mode.PUSH, 30f + i, 32f, 16f, 1f, 1f, 0f)
        val out = render(s, src)
        assertTrue("участок поехал за мазком вправо", centroid(out, w, 32, 14, 50) > 32.0)
        assertEquals(31.0, centroid(out, w, 5, 0, 63), 1e-9)   // вне круга кисти - на месте
        assertTrue(premultipliedOk(out))
    }

    @Test fun twirlRotatesInsideCircleOnly() {
        val w = 64; val h = 64
        val src = layer(w, h) { x, _ -> x in 30..33 }
        val s = DeformBrush.Session(src, off, w, h)
        repeat(10) { s.dab(DeformBrush.Mode.TWIRL, 32f, 32f, 20f, 1f) }
        val out = render(s, src)
        var changed = false
        for (y in 0 until h) for (x in 0 until w) {
            val inside = Math.hypot(x + 0.5 - 32, y + 0.5 - 32) < 20
            if (!inside) assertEquals(alpha(src, w, x, y), alpha(out, w, x, y))
            else if (alpha(src, w, x, y) != alpha(out, w, x, y)) changed = true
        }
        assertTrue(changed)
        assertTrue(premultipliedOk(out))
    }

    @Test fun sessionNeverTouchesSourceAndRenderIsRepeatable() {
        // рабочая копия: исходник не меняется, повторный показ - одна выборка из исходника (без накопления размытия)
        val w = 80; val h = 80
        val src = layer(w, h) { x, y -> (x / 4 + y / 4) % 2 == 0 }
        val keep = src.copyOf()
        val s = DeformBrush.Session(src, off, w, h)
        val a = ByteArray(src.size)
        for (i in 0 until 30) {
            s.dab(DeformBrush.Mode.PUSH, 20f + i, 40f, 12f, 0.7f, 1f, 0f)
            s.dab(DeformBrush.Mode.PUSH, 50f - i, 40f, 12f, 0.7f, -1f, 0f)
            s.render(a, off, IRect(0, 0, w, h))   // показ каждые несколько шагов, как в VM
        }
        assertArrayEquals(keep, src)
        val b = ByteArray(src.size)
        s.render(b, off, IRect(0, 0, w, h))
        assertArrayEquals(a, b)
        // сплошная заливка остаётся сплошной (одна билинейная выборка, а не повторная пересборка)
        val solid = layer(w, h) { _, _ -> true }
        val ss = DeformBrush.Session(solid, off, w, h)
        repeat(40) { ss.dab(DeformBrush.Mode.TWIRL, 40f, 40f, 15f, 1f) }
        val out = render(ss, solid)
        assertEquals(255, alpha(out, w, 40, 40))
        assertEquals(200, out[off + (40 * w + 40) * 4].toInt() and 0xFF)
    }

    @Test fun fieldMemoryIsLimitedToStrokeBounds() {
        val w = 1024; val h = 1024
        val s = DeformBrush.Session(ByteArray(off + w * h * 4), off, w, h)
        assertNull(s.dab(DeformBrush.Mode.PINCH, -500f, -500f, 20f, 1f))
        assertNull(s.dab(DeformBrush.Mode.PINCH, 100f, 100f, 20f, 0f))
        assertEquals(0, s.tileCount)
        val rc = s.dab(DeformBrush.Mode.PINCH, 100f, 100f, 20f, 1f)
        assertNotNull(rc)
        assertTrue(rc!!.w <= 41 && rc.h <= 41)
        assertTrue("плитки поля только под кистью", s.tileCount in 1..4)
        val huge = s.dab(DeformBrush.Mode.EXPAND, 512f, 512f, 10_000f, 1f)!!   // радиус ограничен MAX_RADIUS
        assertTrue(huge.w <= (DeformBrush.MAX_RADIUS * 2 + 2).toInt())
    }

    // ---- выделение: рамка сразу по выделенному ----

    @Test fun autoFrameOpensOnlyForNewGestureSelection() {
        assertTrue(SelectionAutoFrame.shouldOpen(byGesture = true, replace = true, transformable = true, empty = false))
        assertFalse(SelectionAutoFrame.shouldOpen(byGesture = false, replace = true, transformable = true, empty = false))
        assertFalse(SelectionAutoFrame.shouldOpen(byGesture = true, replace = false, transformable = true, empty = false))
        assertFalse(SelectionAutoFrame.shouldOpen(byGesture = true, replace = true, transformable = false, empty = false))
        assertFalse(SelectionAutoFrame.shouldOpen(byGesture = true, replace = true, transformable = true, empty = true))
    }

    @Test fun farTouchReleasesOnlyPristineAutoFrame() {
        val box = TransformBox.initial(IRect(100, 100, 20, 20))
        val far = TransformBox.P(300.0, 300.0)
        val near = TransformBox.P(125.0, 110.0)
        assertEquals(0.0, SelectionAutoFrame.outsideDistance(box, TransformBox.P(110.0, 110.0)), 0.0)
        assertEquals(5.0, SelectionAutoFrame.outsideDistance(box, near), 1e-9)
        val d = SelectionAutoFrame.outsideDistance(box, far)
        assertTrue(SelectionAutoFrame.releasesOnTouch(auto = true, pristine = true, rotateHit = true, outsideDistance = d, handleRadius = 24.0))
        assertFalse(SelectionAutoFrame.releasesOnTouch(auto = true, pristine = false, rotateHit = true, outsideDistance = d, handleRadius = 24.0))
        assertFalse(SelectionAutoFrame.releasesOnTouch(auto = false, pristine = true, rotateHit = true, outsideDistance = d, handleRadius = 24.0))
        assertFalse(SelectionAutoFrame.releasesOnTouch(auto = true, pristine = true, rotateHit = true, outsideDistance = 5.0, handleRadius = 24.0))
        assertFalse(SelectionAutoFrame.releasesOnTouch(auto = true, pristine = true, rotateHit = false, outsideDistance = d, handleRadius = 24.0))
    }

    @Test fun leavingAppliesOnlyEditedValidAutoFrame() {
        assertTrue(SelectionAutoFrame.applyOnLeave(auto = true, identity = false, valid = true))
        assertFalse(SelectionAutoFrame.applyOnLeave(auto = true, identity = true, valid = true))
        assertFalse(SelectionAutoFrame.applyOnLeave(auto = true, identity = false, valid = false))
        assertFalse(SelectionAutoFrame.applyOnLeave(auto = false, identity = false, valid = true))
    }

    @Test fun tinyLassoKeepsAnyCoverage() {
        val half = ByteArray(9)
        val soft = byteArrayOf(0, 0, 0, 0, 90, 0, 0, 0, 0)
        assertArrayEquals(byteArrayOf(0, 0, 0, 0, 1, 0, 0, 0, 0), SelectionAutoFrame.binaryOrAny(soft, half))
        val full = byteArrayOf(0, 1, 0, 0, 1, 0, 0, 0, 0)
        assertTrue(SelectionAutoFrame.binaryOrAny(soft, full) === full)
        assertTrue(SelectionAutoFrame.binaryOrAny(ByteArray(4), ByteArray(4)).all { it.toInt() == 0 })
        // крошечная петля (глаз) после усреднения покрытия: SelectionEdge.coverage даёт ненулевое покрытие
        val cov = SelectionEdge.coverage(32, 32, floatArrayOf(10f, 10f, 11.2f, 10f, 11.2f, 11.2f, 10f, 11.2f))
        if (cov != null) assertTrue(SelectionAutoFrame.binaryOrAny(cov, SelectionEdge.binary(cov)).any { it.toInt() != 0 })
    }

    @Test fun lassoKeepsReleasePoint() {
        assertTrue(SelectionAutoFrame.keepLast(10f, 10f, 12f, 10f))
        assertFalse(SelectionAutoFrame.keepLast(10f, 10f, 10.5f, 10f))
        assertFalse(SelectionAutoFrame.keepLast(10f, 10f, Float.NaN, 10f))
    }

    @Test fun frameHistoryUndoRedo() {
        val h = SelectionAutoFrame.History<Int>(limit = 3)
        assertFalse(h.canUndo)
        assertNull(h.undo(0))
        h.push(1); h.push(2); h.push(3); h.push(4)   // глубина 3: самая старая правка уходит
        assertEquals(4, h.undo(5)); assertEquals(3, h.undo(4)); assertEquals(2, h.undo(3)); assertNull(h.undo(2))
        assertTrue(h.canRedo)
        assertEquals(3, h.redo(2))
        h.push(9)                                    // новая правка обнуляет Redo
        assertFalse(h.canRedo)
        h.clear()
        assertFalse(h.canUndo || h.canRedo)
    }

    @Test fun smallFrameMovesInsideInsteadOfGrabbingHandles() {
        val small = TransformBox.initial(IRect(100, 100, 12, 12))
        assertEquals(12.0, TransformBox.smallSide(small), 1e-9)
        assertEquals(TransformBox.Handle.MOVE, TransformBox.hit(small, TransformBox.P(106.0, 106.0), 24.0))
        assertEquals(TransformBox.Handle.MOVE, TransformBox.hit(small, TransformBox.P(104.0, 108.0), 24.0))
        assertEquals(TransformBox.Handle.C0, TransformBox.hit(small, TransformBox.P(99.0, 99.0), 24.0))     // ручка снаружи угла
        assertEquals(TransformBox.Handle.ROTATE, TransformBox.hit(small, TransformBox.P(170.0, 170.0), 24.0))
        // большая рамка - как раньше: угол, опора, перенос
        val big = TransformBox.initial(IRect(0, 0, 400, 300))
        assertEquals(TransformBox.Handle.C0, TransformBox.hit(big, TransformBox.P(3.0, 3.0), 24.0))
        assertEquals(TransformBox.Handle.PIVOT, TransformBox.hit(big, TransformBox.P(200.0, 150.0), 24.0))
        assertEquals(TransformBox.Handle.MOVE, TransformBox.hit(big, TransformBox.P(100.0, 100.0), 24.0))
    }

    @Test fun smallSelectionStaysVisibleOnBigLayer() {
        val w = 2048; val h = 2048
        val mask = ByteArray(w * h)
        for (y in 1001..1003) for (x in 1001..1003) mask[y * w + x] = 1   // «глаз» 3×3 на слое 2048²
        val g = SelectionEdge.grid(mask, null, w, h)!!
        assertTrue(g.step > 1)
        assertTrue("контур мелкого выделения не пропадает", g.v.any { it >= 0.5f })
        assertTrue(SelectionEdge.outline(g).isNotEmpty())
        // крупное выделение - средние значения блоков не меняются
        val big = ByteArray(w * h)
        for (y in 2 until 1500) for (x in 2 until 1500) big[y * w + x] = 1
        val gb = SelectionEdge.grid(big, null, w, h)!!
        assertEquals(0.25f, gb.v[0], 1e-6f)   // блок 4×4 с выделенными 2×2 - четверть, как раньше
        assertEquals(1f, gb.v[gb.w + 1], 1e-6f)
        assertEquals(SelectionEdge.SMALL_LEVEL, 0.6f, 0f)
        assertEquals(96L * 96L, SelectionEdge.smallLimit(8))
    }

    @Test fun penTakesOverRasterGestureOnlyOnFreshPress() {
        assertTrue(StylusTakeover.shouldTakeOverRaster(gestureByTouch = true, penPressed = true, penWasPressed = false, rasterTool = true))
        assertFalse(StylusTakeover.shouldTakeOverRaster(gestureByTouch = true, penPressed = true, penWasPressed = true, rasterTool = true))
        assertFalse(StylusTakeover.shouldTakeOverRaster(gestureByTouch = false, penPressed = true, penWasPressed = false, rasterTool = true))
        assertFalse(StylusTakeover.shouldTakeOverRaster(gestureByTouch = true, penPressed = true, penWasPressed = false, rasterTool = false))
    }

    // ---- круг курсора по нажиму ----

    @Test fun pressureCursorScalesWithinLimits() {
        assertEquals("pressure_cursor", PressureCursor.PREF)
        assertTrue(PressureCursor.DEFAULT)
        assertEquals(1f, PressureCursor.scale(0.2f, enabled = false, stylus = true), 0f)   // выключено - фиксированный круг
        assertEquals(1f, PressureCursor.scale(0.2f, enabled = true, stylus = false), 0f)   // палец - полный круг
        assertEquals(PressureCursor.MIN_SCALE, PressureCursor.scale(0f, enabled = true, stylus = true), 1e-6f)
        assertEquals(1f, PressureCursor.scale(1f, enabled = true, stylus = true), 1e-6f)
        assertEquals(1f, PressureCursor.scale(5f, enabled = true, stylus = true), 1e-6f)
        assertEquals(1f, PressureCursor.scale(Float.NaN, enabled = true, stylus = true), 0f)
        assertTrue(PressureCursor.scale(0.3f, true, true) < PressureCursor.scale(0.7f, true, true))
        assertEquals(PressureCursor.MIN_RADIUS_PX, PressureCursor.radius(1f, 0f, true, true), 0f)
        assertEquals(50f, PressureCursor.radius(50f, 1f, true, true), 1e-5f)
        assertEquals(15f, PressureCursor.radius(50f, 0f, true, true), 1e-5f)
    }

    // ---- связка в коде ----

    @Test fun selectionWiring() {
        assertTrue(body(vm, "private fun requestHistoryStep(").contains("selBoxHistoryStep("))
        assertTrue(vm.contains("private fun autoFrameAfterGesture(id: Int)"))
        assertTrue(Regex("autoFrameAfterGesture\\(id\\)").findAll(vm).count() >= 3)   // лассо/прямоугольник/овал, мягкое, палочка
        assertTrue(vm.contains("SelectionAutoFrame.binaryOrAny("))
        assertTrue(vm.contains("SelectionAutoFrame.keepLast("))
        assertTrue(vm.contains("Выделение пустое: обведите область чуть крупнее или приблизьте холст"))
        val overlay = kt("ui/shell/CleanDrawOverlay.kt")
        assertTrue(overlay.contains("\"Рамка выделения\"") && overlay.contains("clean:selframe"))
        assertTrue(overlay.contains("applySelectionTransform") && overlay.contains("cancelSelectionTransform"))
    }

    @Test fun deformWiring() {
        assertTrue(src("java/com/vibetoon/ui/RasterToolState.kt").contains("DEFORM"))
        assertTrue(vm.contains("RasterTool.DEFORM -> deformDown(id, sx, sy, rasterP, rasterStylus)"))
        assertTrue(vm.contains("if (rasterMode == 11) deformUp(cancel = true)"))
        val down = body(vm, "private fun deformDown(")
        assertTrue(down.contains("DeformBrush.Session(orig, 8, lp.w, lp.h"))     // снимок слоя, исходник не меняется (0.8.2: + шаг сетки поля)
        assertEquals(1, Regex("commitRaster\\(").findAll(down).count())          // один шаг Undo на мазок
        assertTrue(down.contains("pendingEntryBegin()") && down.contains("pendingEntryEnd()"))
        assertTrue(down.contains("selClipFor(id)"))
        assertFalse(down.contains("LiquifyMath"))                                 // не через сетку
        val shell = kt("ui/shell/EditorShell.kt")
        assertTrue(shell.contains("DEFORM(\"Деформация\", com.vibetoon.ui.VtIcons.Deform)"))
        assertTrue(shell.contains("ERASER(\"Ластик\", com.vibetoon.ui.VtIcons.Eraser)"))
    }

    @Test fun pressureCursorAndEraserIconWiring() {
        assertTrue(kt("ui/theme/AppTheme.kt").contains("putBoolean(com.vibetoon.domain.input.PressureCursor.PREF, pressureCursor)"))
        assertTrue(kt("ui/shell/StylusSettings.kt").contains("\"Круг курсора по нажиму\""))
        assertTrue(body(vm, "private fun updatePaintCursor(").contains("PressureCursor.radius("))
        val icons = kt("ui/VtIcons.kt")
        assertTrue(icons.contains("val Eraser: ImageVector") && icons.contains("val Deform: ImageVector"))
        assertFalse(file("src/main/java/com/vibetoon/ui/icons").exists())
    }

    @Test fun translationsPresent() {
        val en = src("res/values-en/strings.xml"); val zh = src("res/values-zh-rCN/strings.xml"); val ja = src("res/values-ja/strings.xml")
        val ru = src("res/values/strings.xml")
        for (t in listOf("Деформация", "Толкание", "Вихрь", "Рамка выделения", "Круг курсора по нажиму")) assertTrue(t, ru.contains(">$t<"))
        for (t in listOf(">Deform<", ">Twirl<", ">Selection frame<", ">Cursor circle follows pressure<")) assertTrue(t, en.contains(t))
        for (t in listOf(">变形<", ">旋转扭曲<", ">选区变换框<", ">光标圆圈随笔压变化<")) assertTrue(t, zh.contains(t))
        for (t in listOf(">変形<", ">渦巻き<", ">選択範囲の枠<", ">カーソルの円を筆圧に合わせる<")) assertTrue(t, ja.contains(t))
    }

    @Test fun docsAndVersion() {
        val gradle = file("build.gradle.kts").readText()
        assertTrue(Regex("versionName = \"0\\.(8\\.([1-9]|\\d\\d)|9\\.\\d+)\"").containsMatchIn(gradle))
        val log = file("../docs/CHANGELOG_RU.md").readText()
        assertTrue(log.contains("## 0.8.1") && log.contains("0.6.1–0.8.1"))
        assertTrue(file("../docs/RELEASE_NOTES_RU.md").readText().contains("Кисти деформации"))
        val guide = file("../docs/testing/TESTING_GUIDE_RU.md").readText()
        assertTrue(guide.contains("## 135.") && guide.contains("Release081DrawingModeTest"))
        assertTrue(file("../docs/SPRINT_SETTINGS_RU.md").readText().contains("#### 0.8.1"))
    }
}
