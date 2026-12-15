package com.vibetoon

import com.vibetoon.domain.HotkeyAction
import com.vibetoon.domain.Hotkeys
import com.vibetoon.domain.raster.FragmentClipboard
import com.vibetoon.domain.raster.GapPolicy
import com.vibetoon.domain.raster.RasterMath
import com.vibetoon.domain.render.Camera
import com.vibetoon.domain.render.CanvasBounds
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.6.2: буфер выделенного фрагмента между кадрами и слоями, пустой промежуток кадра, границы кадра, Ctrl+C/X/V. */
class FragmentClipboardTest {
    private val W = 32
    private val H = 24

    private fun layer(): ByteArray = ByteArray(W * H * 4)
    private fun set(px: ByteArray, x: Int, y: Int, r: Int, g: Int, b: Int, a: Int, w: Int = W) {
        val i = (y * w + x) * 4
        px[i] = r.toByte(); px[i + 1] = g.toByte(); px[i + 2] = b.toByte(); px[i + 3] = a.toByte()
    }
    private fun at(px: ByteArray, x: Int, y: Int, c: Int, w: Int = W, off: Int = 0) = px[off + (y * w + x) * 4 + c].toInt() and 0xFF
    private fun full(): ByteArray = ByteArray(W * H) { 255.toByte() }

    /** Квадрат 4x3 в (10, 8): красный непрозрачный, в углу (10, 8) - полупрозрачный (premultiplied 64, a=128). */
    private fun drawing(): ByteArray {
        val px = layer()
        for (y in 8 until 11) for (x in 10 until 14) set(px, x, y, 255, 0, 0, 255)
        set(px, 10, 8, 64, 0, 0, 128)
        return px
    }

    @Test fun copyKeepsAlphaAndTightBounds() {
        val f = FragmentClipboard.copy(drawing(), 0, W, H, full(), layerId = 7)!!
        assertEquals(4, f.w); assertEquals(3, f.h)
        assertEquals(10, f.x); assertEquals(8, f.y)
        assertEquals(7, f.layerId); assertEquals(W, f.layerW); assertEquals(H, f.layerH)
        // полупрозрачный пиксель - как был (premultiplied, альфа сохранена)
        assertEquals(64, at(f.px, 0, 0, 0, f.w)); assertEquals(128, at(f.px, 0, 0, 3, f.w))
        assertEquals(255, at(f.px, 1, 0, 3, f.w))
    }

    @Test fun copyRespectsSoftSelectionEdge() {
        val cov = ByteArray(W * H)
        for (y in 0 until H) for (x in 0 until W) if (x >= 12) cov[y * W + x] = 255.toByte() else if (x == 11) cov[y * W + x] = 128.toByte()
        val f = FragmentClipboard.copy(drawing(), 0, W, H, cov)!!
        assertEquals(11, f.x); assertEquals(3, f.w)
        // мягкий край: все каналы умножены на покрытие (цвет не темнеет относительно альфы)
        assertEquals(128, at(f.px, 0, 1, 3, f.w)); assertEquals(128, at(f.px, 0, 1, 0, f.w))
    }

    @Test fun emptyOrTransparentSelectionGivesNothing() {
        assertNull(FragmentClipboard.copy(layer(), 0, W, H, full()))
        assertNull(FragmentClipboard.copy(drawing(), 0, W, H, ByteArray(W * H)))
        assertNull(FragmentClipboard.copy(drawing(), 0, W, H, ByteArray(3)))   // неверный размер маски
    }

    @Test fun pasteInPlaceOnAnotherFrameIsPixelExact() {
        val f = FragmentClipboard.copy(drawing(), 0, W, H, full(), layerId = 1)!!
        val o = FragmentClipboard.origin(f, W, H, sameSpace = true)
        assertArrayEquals(intArrayOf(10, 8), o)
        // другой кадр: пустой рисунок той же системы пикселей - вставка пиксель в пиксель, альфа как в источнике
        val target = ByteArray(8 + W * H * 4)
        val p = FragmentClipboard.paste(target, 8, W, H, f, o[0], o[1])!!
        assertFalse(p.clipped)
        assertEquals(10, p.change.rect.x); assertEquals(8, p.change.rect.y); assertEquals(4, p.change.rect.w); assertEquals(3, p.change.rect.h)
        fun after(x: Int, y: Int, c: Int) = at(p.change.after, x - 10, y - 8, c, 4)
        assertEquals(128, after(10, 8, 3)); assertEquals(64, after(10, 8, 0))
        assertEquals(255, after(13, 10, 3))
        // маска нового выделения - ровно вставленные пиксели
        assertEquals(12, RasterMath.count(p.mask))
        assertEquals(1, p.mask[8 * W + 10].toInt())
        // «до» - пустой рисунок (Undo вернёт пустоту)
        assertTrue(p.change.before.all { it.toInt() == 0 })
    }

    @Test fun pasteBlendsOverExistingPixels() {
        val f = FragmentClipboard.copy(drawing(), 0, W, H, full())!!
        val target = layer()
        for (y in 0 until H) for (x in 0 until W) set(target, x, y, 0, 0, 255, 255)   // синий фон
        val p = FragmentClipboard.paste(target, 0, W, H, f, 10, 8)!!
        val a = p.change.after
        // полупрозрачный красный поверх синего: r = 64, b = 255 * (1 - 128/255) ~ 127, альфа 255
        assertEquals(64, at(a, 0, 0, 0, 4)); assertEquals(127, at(a, 0, 0, 2, 4)); assertEquals(255, at(a, 0, 0, 3, 4))
        // непрозрачный - заменяет
        assertEquals(255, at(a, 1, 0, 0, 4)); assertEquals(0, at(a, 1, 0, 2, 4))
    }

    @Test fun pasteIsClippedToTheFrameAndRefusedWhenFullyOutside() {
        val f = FragmentClipboard.copy(drawing(), 0, W, H, full())!!
        val p = FragmentClipboard.paste(layer(), 0, W, H, f, W - 2, H - 1)!!
        assertTrue(p.clipped)
        assertEquals(2, p.change.rect.w); assertEquals(1, p.change.rect.h)
        assertTrue(FragmentClipboard.overlaps(f, W, H, -3, -2))
        assertFalse(FragmentClipboard.overlaps(f, W, H, -4, 0))
        assertFalse(FragmentClipboard.overlaps(f, W, H, W, 0))
        assertNull(FragmentClipboard.paste(layer(), 0, W, H, f, -100, 5))
        assertNull(FragmentClipboard.paste(layer(), 0, W, H, f, Int.MAX_VALUE - 1, 5))   // без переполнения
    }

    @Test fun pasteOverIdenticalOpaquePixelsChangesNothing() {
        val px = drawing()
        set(px, 10, 8, 255, 0, 0, 255)   // всё непрозрачное: вставка на себя ничего не меняет
        val f = FragmentClipboard.copy(px, 0, W, H, full())!!
        assertNull(FragmentClipboard.paste(px, 0, W, H, f, f.x, f.y))
        // полупрозрачное поверх себя честно накладывается (source-over), как у любой вставки
        val soft = drawing()
        val g = FragmentClipboard.copy(soft, 0, W, H, full())!!
        val p = FragmentClipboard.paste(soft, 0, W, H, g, g.x, g.y)!!
        assertEquals(64 + (64 * 127 + 127) / 255, at(p.change.after, 0, 0, 0, 4))
    }

    @Test fun otherLayerSystemPastesAtTheSameCanvasPoint() {
        // источник: слой во весь холст 320x240 при W x H пикселей (масштаб 10)
        val q = floatArrayOf(0f, 0f, 320f, 0f, 320f, 240f, 0f, 240f)
        val f = FragmentClipboard.copy(drawing(), 0, W, H, full(), layerId = 1, quad = q)!!
        assertTrue(f.hasCanvasCenter)
        assertEquals(120f, f.canvasX, 1e-3f); assertEquals(95f, f.canvasY, 1e-3f)
        // другой слой 64x48: центр на холсте -> (24, 19) в его пикселях; вставка центром туда
        val o = FragmentClipboard.origin(f, 64, 48, sameSpace = false, cx = 24f, cy = 19f)
        assertArrayEquals(intArrayOf(22, 18), o)
        // без точки - в центр слоя
        assertArrayEquals(intArrayOf(30, 23), FragmentClipboard.origin(f, 64, 48, sameSpace = false))
        // «та же система», но другой размер - не пиксель в пиксель
        assertArrayEquals(intArrayOf(30, 23), FragmentClipboard.origin(f, 64, 48, sameSpace = true))
    }

    @Test fun quadComparisonUsesTolerance() {
        val a = floatArrayOf(0f, 0f, 100f, 0f, 100f, 50f, 0f, 50f)
        assertTrue(FragmentClipboard.sameQuad(a, a.copyOf()))
        assertTrue(FragmentClipboard.sameQuad(a, floatArrayOf(0.3f, 0f, 100f, 0f, 100f, 50f, 0f, 50.2f)))
        assertFalse(FragmentClipboard.sameQuad(a, floatArrayOf(2f, 0f, 102f, 0f, 102f, 50f, 2f, 50f)))
        assertFalse(FragmentClipboard.sameQuad(a, null))
        assertFalse(FragmentClipboard.sameQuad(a, floatArrayOf(Float.NaN, 0f, 100f, 0f, 100f, 50f, 0f, 50f)))
    }

    @Test fun cutThenPasteRoundTripsThePixels() {
        // «Вырезать фрагмент» = копия + очистка под выделением; вставка на прежнее место возвращает рисунок
        val px = drawing()
        val f = FragmentClipboard.copy(px, 0, W, H, full())!!
        val cleared = RasterMath.clearResult(px, 0, W, H, ByteArray(W * H) { 1 })!!
        val after = px.copyOf()
        for (y in 0 until cleared.rect.h) System.arraycopy(cleared.after, y * cleared.rect.w * 4, after, ((cleared.rect.y + y) * W + cleared.rect.x) * 4, cleared.rect.w * 4)
        assertTrue(after.all { it.toInt() == 0 })
        val p = FragmentClipboard.paste(after, 0, W, H, f, f.x, f.y)!!
        for (y in 0 until p.change.rect.h) System.arraycopy(p.change.after, y * p.change.rect.w * 4, after, ((p.change.rect.y + y) * W + p.change.rect.x) * 4, p.change.rect.w * 4)
        assertArrayEquals(px, after)
    }

    @Test fun bigLayerCopyStaysFastAndBounded() {
        val w = 2048; val h = 2048
        val px = ByteArray(w * h * 4)
        for (y in 100 until 1900) for (x in 200 until 1800) px[(y * w + x) * 4 + 3] = 255.toByte()
        val cov = ByteArray(w * h) { 255.toByte() }
        val t0 = System.nanoTime()
        val f = FragmentClipboard.copy(px, 0, w, h, cov)!!
        val p = FragmentClipboard.paste(ByteArray(w * h * 4), 0, w, h, f, f.x, f.y)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertNotNull(p)
        assertEquals(1600, f.w); assertEquals(1800, f.h)
        assertTrue("копия и вставка 2048² за $ms мс", ms < 6000)
    }

    // ---------------------------------------------------------------- пустой промежуток покадрового слоя

    @Test fun gapCreatesANewDrawingInsteadOfEditingTheHiddenOne() {
        for (op in listOf(GapPolicy.Op.FILL, GapPolicy.Op.LASSO_FILL, GapPolicy.Op.PASTE)) {
            assertEquals(op.name, GapPolicy.Action.NEW_DRAWING, GapPolicy.action(op, gap = true))
            assertEquals(op.name, GapPolicy.Action.PROCEED, GapPolicy.action(op, gap = false))
        }
        assertEquals(GapPolicy.Action.REFUSE, GapPolicy.action(GapPolicy.Op.SMUDGE, true))
        assertEquals(GapPolicy.Action.REFUSE, GapPolicy.action(GapPolicy.Op.COPY, true))
        assertEquals(GapPolicy.Action.PROCEED, GapPolicy.action(GapPolicy.Op.SMUDGE, false))
    }

    @Test fun newDrawingIsReadyOnlyWhenTheTextureShowsIt() {
        assertTrue(GapPolicy.drawingReady("assets/c2.png", "assets/c2.png", busy = false, sized = true))
        assertFalse("текстура ещё показывает прошлый рисунок", GapPolicy.drawingReady("assets/c2.png", "assets/c1.png", false, true))
        assertFalse("идёт подмена", GapPolicy.drawingReady("assets/c2.png", "assets/c2.png", true, true))
        assertFalse("размер неизвестен", GapPolicy.drawingReady("assets/c2.png", "assets/c2.png", false, false))
        assertFalse("кадр всё ещё пустой", GapPolicy.drawingReady(null, "assets/c1.png", false, true))
    }

    // ---------------------------------------------------------------- границы кадра при подгонке

    @Test fun canvasQuadFollowsZoomPanAndRotation() {
        val q = CanvasBounds.screenQuad(Camera(), 1000f, 800f, 1000, 800)!!
        // вид 0.95 от окна по центру
        assertEquals(25f, q[0], 0.01f); assertEquals(20f, q[1], 0.01f)
        assertEquals(975f, q[4], 0.01f); assertEquals(780f, q[5], 0.01f)
        val z = CanvasBounds.screenQuad(Camera(zoom = 2f, panX = 30f), 1000f, 800f, 1000, 800)!!
        assertEquals((25f - 500f) * 2f + 500f + 30f, z[0], 0.01f)
        val r = CanvasBounds.screenQuad(Camera(rotDeg = 90f), 1000f, 800f, 1000, 800)!!
        // поворот 90°: углы другие, центр кадра тот же
        assertTrue(kotlin.math.abs(r[0] - q[0]) > 100f)
        assertEquals(500f, (r[0] + r[4]) / 2f, 0.05f); assertEquals(400f, (r[1] + r[5]) / 2f, 0.05f)
        assertNull(CanvasBounds.screenQuad(Camera(), 0f, 800f, 1000, 800))
        assertNull(CanvasBounds.screenQuad(Camera(), 1000f, 800f, 0, 800))
    }

    @Test fun boundsAppearWhenTheFrameExceedsTheCanvas() {
        val q = floatArrayOf(25f, 20f, 975f, 20f, 975f, 780f, 25f, 780f)
        assertFalse(CanvasBounds.exceeds(floatArrayOf(100f, 100f, 300f, 100f, 300f, 300f, 100f, 300f), q))
        assertTrue(CanvasBounds.exceeds(floatArrayOf(0f, 0f, 1200f, 0f, 1200f, 900f, 0f, 900f), q))
        assertTrue(CanvasBounds.exceeds(floatArrayOf(900f, 700f, 1000f, 700f, 1000f, 790f, 900f, 790f), q))
        assertFalse("ровно по краю - внутри", CanvasBounds.exceeds(q.copyOf(), q))
        assertTrue(CanvasBounds.shown(layerFrame = true, selectionFrame = false, placing = false, playing = false))
        assertTrue(CanvasBounds.shown(false, false, placing = true, playing = false))
        assertFalse(CanvasBounds.shown(true, true, true, playing = true))
        assertFalse(CanvasBounds.shown(false, false, false, false))
        assertTrue(CanvasBounds.DIM_ALPHA in 0.2f..0.6f)
    }

    // ---------------------------------------------------------------- Ctrl+C / Ctrl+X / Ctrl+V

    @Test fun clipboardHotkeysWorkWithCtrlOnly() {
        assertEquals(HotkeyAction.COPY, Hotkeys.mapCustom(Hotkeys.KEY_C, true, false, emptyMap()))
        assertEquals(HotkeyAction.CUT, Hotkeys.mapCustom(Hotkeys.KEY_X, true, false, emptyMap()))
        assertEquals(HotkeyAction.PASTE, Hotkeys.mapCustom(Hotkeys.KEY_V, true, false, emptyMap()))
        // без Ctrl V - по-прежнему «Снять инструмент», C и X - ничего
        assertEquals(HotkeyAction.SELECT, Hotkeys.mapCustom(Hotkeys.KEY_V, false, false, emptyMap()))
        assertNull(Hotkeys.mapCustom(Hotkeys.KEY_C, false, false, emptyMap()))
        assertNull(Hotkeys.mapCustom(Hotkeys.KEY_X, false, false, emptyMap()))
        // Undo/Redo не изменились
        assertEquals(HotkeyAction.UNDO, Hotkeys.mapCustom(Hotkeys.KEY_Z, true, false, emptyMap()))
        assertEquals(HotkeyAction.REDO, Hotkeys.mapCustom(Hotkeys.KEY_Z, true, true, emptyMap()))
        assertNull(Hotkeys.mapCustom(Hotkeys.KEY_C, true, true, emptyMap()))
        // своя клавиша для вставки
        assertEquals(HotkeyAction.PASTE, Hotkeys.mapCustom(44, true, false, mapOf(HotkeyAction.PASTE to 44)))
        assertNull(Hotkeys.mapCustom(Hotkeys.KEY_V, true, false, mapOf(HotkeyAction.PASTE to 44)))
        // старая раскладка
        assertEquals(HotkeyAction.COPY, Hotkeys.map(Hotkeys.KEY_C, true, false))
        assertEquals(HotkeyAction.PASTE, Hotkeys.map(Hotkeys.KEY_V, true, false))
        assertEquals(HotkeyAction.SELECT, Hotkeys.map(Hotkeys.KEY_V, false, false))
        // у каждого действия есть клавиша по умолчанию
        for (a in HotkeyAction.values()) assertTrue(a.name, Hotkeys.DEFAULTS.containsKey(a))
        assertTrue(Hotkeys.CTRL_ACTIONS.containsAll(listOf(HotkeyAction.UNDO, HotkeyAction.REDO, HotkeyAction.COPY, HotkeyAction.CUT, HotkeyAction.PASTE)))
    }
}
