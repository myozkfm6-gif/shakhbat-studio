package com.vibetoon

import com.vibetoon.domain.paint.HistoryGate
import com.vibetoon.domain.paint.HistoryStepQueue
import com.vibetoon.domain.paint.PaintOp
import com.vibetoon.domain.project.CellSync
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.FrameMath
import com.vibetoon.domain.project.MediaItem
import com.vibetoon.domain.project.MediaKind
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import com.vibetoon.domain.raster.FreeSelectionTransform
import com.vibetoon.domain.raster.InPlaceSelectionTransform
import com.vibetoon.domain.raster.InPlaceSelectionTransform.Failure
import com.vibetoon.domain.raster.InPlaceSelectionTransform.Op
import com.vibetoon.domain.raster.RasterMath
import com.vibetoon.domain.raster.SelectionMirror
import com.vibetoon.domain.raster.SelectionRoute
import com.vibetoon.domain.raster.SelectionSourcePolicy
import com.vibetoon.domain.raster.SelectionWarp
import com.vibetoon.domain.raster.TransformBox
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Спринт 64: выделение и трансформы на покадровом (анимационном) слое, очередь Undo/Redo, согласование рисунка кадра.
 * Поведенческие проверки: реальные пиксели до/после, Undo/Redo патчами, маски, порядок шагов истории.
 */
class Sprint64Test {
    private val W = 32
    private val H = 24

    /** Рисунок кадра: непрозрачные «штрихи» разного цвета (premultiplied, альфа 255) и прозрачный фон. */
    private fun drawing(seed: Int = 7, w: Int = W, h: Int = H): ByteArray {
        val px = ByteArray(w * h * 4)
        val r = java.util.Random(seed.toLong())
        for (y in 0 until h) for (x in 0 until w) {
            if ((x * 7 + y * 3 + seed) % 5 == 0 || r.nextInt(4) == 0) {
                val i = (y * w + x) * 4
                px[i] = (40 + r.nextInt(200)).toByte(); px[i + 1] = (40 + r.nextInt(200)).toByte(); px[i + 2] = (40 + r.nextInt(200)).toByte(); px[i + 3] = 255.toByte()
            }
        }
        return px
    }

    private fun withHeader(px: ByteArray) = ByteArray(8) + px

    private fun rectMask(x0: Int, y0: Int, x1: Int, y1: Int, w: Int = W, h: Int = H) = ByteArray(w * h) { i -> val x = i % w; val y = i / w; if (x in x0 until x1 && y in y0 until y1) 1 else 0 }

    /** Лассо - многоугольник в пикселях слоя. */
    private fun lasso(w: Int = W, h: Int = H) = RasterMath.polygonMask(w, h, floatArrayOf(8f, 6f, 20f, 5f, 22f, 14f, 15f, 18f, 9f, 15f))

    private fun frameLayer(file: String = "assets/m100001_c1.png") = MediaItem(100_001, MediaKind.IMAGE, "Анимация 1", file, W, H, 0f, 0f, W.toFloat(), H.toFloat(),
        cells = listOf(FrameCell(0, file, 2), FrameCell(2, "assets/m100001_c2.png", 2)))

    private fun plainLayer() = MediaItem(100_002, MediaKind.IMAGE, "Слой 1", "assets/m100002.png", W, H, 0f, 0f, W.toFloat(), H.toFloat())

    private fun pixel(px: ByteArray, x: Int, y: Int, w: Int = W) = (0..3).map { px[(y * w + x) * 4 + it] }

    private fun undo(full: ByteArray, p: InPlaceSelectionTransform.Patch, w: Int = W): ByteArray {
        val out = full.copyOf(); val r = p.rect
        for (yy in 0 until r.h) System.arraycopy(p.before, yy * r.w * 4, out, ((r.y + yy) * w + r.x) * 4, r.w * 4)
        return out
    }

    private fun redo(full: ByteArray, p: InPlaceSelectionTransform.Patch, w: Int = W) = InPlaceSelectionTransform.applyTo(full, 0, w, p)

    // ---------------------------------------------------------------- 1. причина отказа и маршрут

    @Test fun rootCauseOldPathsRejectFrameByFrameLayer() {
        val px = drawing(); val mask = lasso(); val m = frameLayer()
        // прежние функции отклоняли покадровый слой целиком -> «Этот тип слоя пока не поддерживается»
        assertNull(SelectionMirror.prepare(m, px, 0, W, H, mask, SelectionMirror.Operation.FLIP_X, Long.MAX_VALUE))
        assertNull(SelectionWarp.prepare(m, px, 0, W, H, mask, TransformBox.initial(RasterMath.bounds(mask, W, H)!!), Long.MAX_VALUE))
        val facts = SelectionSourcePolicy.Facts(raster = false, rootAndVisible = true, defaultProperties = true, linked = false, clip = false,
            animated = false, transformed = false, deformed = false, effects = false, sceneClipping = false)
        assertEquals(SelectionSourcePolicy.Reason.UNSUPPORTED_TYPE, SelectionSourcePolicy.rejection(facts))
        // новый путь работает на том же слое
        val out = InPlaceSelectionTransform.apply(px, 0, W, H, mask, Op.Mirror(SelectionMirror.Operation.FLIP_X), clip = true)
        assertTrue(out.ok)
    }

    @Test fun routeSendsFrameLayersInPlaceWithClipping() {
        fun r(raster: Boolean = true, cells: Boolean = false, psd: Boolean = false, safe: Boolean = false, png: Boolean = true, locked: Boolean = false, gap: Boolean = false) =
            SelectionRoute.route(SelectionRoute.Facts(raster, cells, psd, safe, png, locked, gap))
        assertEquals(SelectionRoute.Route.IN_PLACE_CLIPPED, r(cells = true))
        assertEquals("даже если старая политика разрешила бы", SelectionRoute.Route.IN_PLACE_CLIPPED, r(cells = true, safe = true))
        assertEquals(SelectionRoute.Route.EMPTY_FRAME, r(cells = true, gap = true))
        assertEquals(SelectionRoute.Route.LOCKED, r(cells = true, locked = true))
        assertEquals(SelectionRoute.Route.EXPANDED, r(safe = true))
        assertEquals("слой с ключами", SelectionRoute.Route.IN_PLACE, r(safe = false))
        assertEquals("GIF/JPEG", SelectionRoute.Route.IN_PLACE, r(safe = true, png = false))
        assertEquals("слой PSD", SelectionRoute.Route.IN_PLACE, r(raster = false, psd = true))
        assertEquals("вектор, текст", SelectionRoute.Route.UNSUPPORTED, r(raster = false))
        assertTrue(SelectionRoute.transformable(SelectionRoute.Route.IN_PLACE_CLIPPED))
        assertTrue(SelectionRoute.transformable(SelectionRoute.Route.IN_PLACE))
        assertFalse(SelectionRoute.transformable(SelectionRoute.Route.EMPTY_FRAME))
        assertFalse(SelectionRoute.transformable(SelectionRoute.Route.UNSUPPORTED))
    }

    // ---------------------------------------------------------------- 2. совпадение с проверенной математикой

    @Test fun moveInsideLayerMatchesRasterMoveResult() {
        val px = drawing(); val mask = lasso()
        val ref = RasterMath.moveResult(withHeader(px), 8, W, H, mask, 3, -2)!!
        val expected = px.copyOf()
        for (yy in 0 until ref.rect.h) System.arraycopy(ref.after, yy * ref.rect.w * 4, expected, ((ref.rect.y + yy) * W + ref.rect.x) * 4, ref.rect.w * 4)
        val p = InPlaceSelectionTransform.apply(withHeader(px), 8, W, H, mask, Op.Move(3, -2), clip = true).patch!!
        assertArrayEquals(expected, redo(px, p))
        assertFalse(p.clipped)
        // маска уехала вместе с пикселями
        for (y in 0 until H) for (x in 0 until W) {
            val sx = x - 3; val sy = y + 2
            val was = sx in 0 until W && sy in 0 until H && mask[sy * W + sx].toInt() != 0
            assertEquals("маска $x,$y", was, p.mask[y * W + x].toInt() != 0)
        }
    }

    @Test fun mirrorRotateScaleMatchSelectionMirrorBytes() {
        val px = drawing(11); val mask = rectMask(10, 8, 18, 14); val plain = plainLayer()
        for (o in SelectionMirror.Operation.values()) {
            val ref = SelectionMirror.prepare(plain, px, 0, W, H, mask, o, Long.MAX_VALUE)!!
            val p = InPlaceSelectionTransform.apply(px, 0, W, H, mask, Op.Mirror(o), clip = false).patch!!
            assertArrayEquals("$o пиксели", ref.after.rgba, redo(px, p))
            assertArrayEquals("$o маска", ref.selection, p.mask)
        }
    }

    @Test fun twoFingerGestureMatchesFreeSelectionTransform() {
        val px = drawing(3); val mask = lasso(); val plain = plainLayer()
        val g = FreeSelectionTransform.Gesture(FreeSelectionTransform.Point(10f, 10f), FreeSelectionTransform.Point(18f, 10f),
            FreeSelectionTransform.Point(11f, 9f), FreeSelectionTransform.Point(17f, 13f))   // поворот + масштаб + сдвиг
        val ref = FreeSelectionTransform.prepare(plain, px, 0, W, H, mask, g, Long.MAX_VALUE)!!
        val p = InPlaceSelectionTransform.apply(px, 0, W, H, mask, Op.Gesture(g), clip = false).patch!!
        assertArrayEquals(ref.after.rgba, redo(px, p))
        assertArrayEquals(ref.selection, p.mask)
    }

    @Test fun distortSkewFreeAndProportionalMatchSelectionWarp() {
        val px = drawing(5); val mask = lasso(); val plain = plainLayer()
        val start = TransformBox.initial(RasterMath.bounds(mask, W, H)!!)
        val c = start.corners
        val boxes = listOf(
            "Искажение" to TransformBox.drag(start, TransformBox.Handle.C2, TransformBox.Mode.DISTORT, c[2], c[2] + TransformBox.P(3.0, 2.0), false),
            "Наклон" to TransformBox.drag(start, TransformBox.Handle.E0, TransformBox.Mode.SKEW, TransformBox.edgeMid(start, 0), TransformBox.edgeMid(start, 0) + TransformBox.P(4.0, 0.0), false),
            "Свободно" to TransformBox.drag(start, TransformBox.Handle.C1, TransformBox.Mode.FREE, c[1], c[1] + TransformBox.P(2.0, -1.0), false),
            "Пропорционально" to TransformBox.drag(start, TransformBox.Handle.C2, TransformBox.Mode.FREE, c[2], c[2] + TransformBox.P(2.0, 2.0), true),
            "Поворот" to TransformBox.rotate(start, Math.toRadians(20.0)))
        for ((name, box) in boxes) {
            assertTrue("$name: рамка годится", TransformBox.valid(box))
            val ref = SelectionWarp.prepare(plain, px, 0, W, H, mask, box, Long.MAX_VALUE)
            assertNotNull("$name: эталон", ref)
            val p = InPlaceSelectionTransform.apply(px, 0, W, H, mask, Op.Warp(box), clip = false).patch
            assertNotNull("$name: результат", p)
            assertArrayEquals("$name пиксели", ref!!.after.rgba, redo(px, p!!))
            assertArrayEquals("$name маска", ref.selection, p.mask)
        }
    }

    @Test fun distortReallyMovesOnlyOneCornerOfTheFragment() {
        // «Искажение» - свободное перемещение одного угла (перспективная гомография), остальные углы на месте
        val start = TransformBox.initial(com.vibetoon.domain.raster.IRect(4, 4, 10, 8))
        val d = TransformBox.drag(start, TransformBox.Handle.C2, TransformBox.Mode.DISTORT, start.corners[2], start.corners[2] + TransformBox.P(5.0, 3.0), false)
        assertEquals(start.corners[0], d.corners[0]); assertEquals(start.corners[1], d.corners[1]); assertEquals(start.corners[3], d.corners[3])
        assertEquals(TransformBox.P(19.0, 15.0), d.corners[2])
        val h = TransformBox.homography(d)!!
        assertTrue("перспектива, а не аффинное", kotlin.math.abs(h[6]) + kotlin.math.abs(h[7]) > 1e-6)
    }

    // ---------------------------------------------------------------- 3. только выделенный фрагмент текущего рисунка

    @Test fun unselectedPixelsNeverChange() {
        val px = drawing(9); val mask = lasso()
        val ops = listOf(Op.Move(2, 1), Op.Mirror(SelectionMirror.Operation.FLIP_Y), Op.Mirror(SelectionMirror.Operation.ROTATE_CW),
            Op.Warp(TransformBox.drag(TransformBox.initial(RasterMath.bounds(mask, W, H)!!), TransformBox.Handle.C0, TransformBox.Mode.DISTORT,
                TransformBox.P(8.0, 5.0), TransformBox.P(6.0, 4.0), false)))
        for (op in ops) {
            val p = InPlaceSelectionTransform.apply(px, 0, W, H, mask, op, clip = true).patch!!
            val after = redo(px, p)
            for (y in 0 until H) for (x in 0 until W) {
                val k = y * W + x
                if (mask[k].toInt() == 0 && p.mask[k].toInt() == 0) assertEquals("$op $x,$y", pixel(px, x, y), pixel(after, x, y))
                if (mask[k].toInt() != 0 && p.mask[k].toInt() == 0) assertEquals("$op вырезано $x,$y", listOf<Byte>(0, 0, 0, 0), pixel(after, x, y))
            }
        }
    }

    @Test fun frameLayerClipsAtDrawingEdgeAndStrictModeRejects() {
        val px = drawing(2); val mask = rectMask(24, 4, 30, 10)
        val strict = InPlaceSelectionTransform.apply(px, 0, W, H, mask, Op.Move(5, 0), clip = false)
        assertNull(strict.patch); assertEquals(Failure.OUT_OF_LAYER, strict.failure)
        val p = InPlaceSelectionTransform.apply(px, 0, W, H, mask, Op.Move(5, 0), clip = true).patch!!
        assertTrue(p.clipped)
        val after = redo(px, p)
        // x = 24 -> 29 перенесён; x = 27..29 ушли за край (32) и обрезаны; на старом месте пусто
        for (y in 4 until 10) {
            for (x in 29 until 32) {
                // source-over: непрозрачный перенесённый пиксель закрывает, прозрачный оставляет то, что под ним
                // (x = 29 сам был в выделении и вырезан, 30..31 - нетронутый рисунок)
                val src = pixel(px, x - 5, y)
                val under = if (x < 30) listOf<Byte>(0, 0, 0, 0) else pixel(px, x, y)
                assertEquals("$x,$y", if (src[3] == 255.toByte()) src else under, pixel(after, x, y))
            }
            for (x in 24 until 29) assertEquals(listOf<Byte>(0, 0, 0, 0), pixel(after, x, y))
        }
        assertEquals(RasterMath.count(rectMask(29, 4, 32, 10)), RasterMath.count(p.mask))
        // Undo возвращает всё, включая обрезанное
        assertArrayEquals(px, undo(after, p))
    }

    @Test fun movingFragmentEntirelyOffDrawingIsRefused() {
        val px = drawing(); val mask = rectMask(2, 2, 6, 6)
        val out = InPlaceSelectionTransform.apply(px, 0, W, H, mask, Op.Move(-40, 0), clip = true)
        assertEquals(Failure.OFF_LAYER, out.failure)
    }

    @Test fun distortBeyondEdgeOnFrameLayerClipsInsteadOfFailing() {
        val px = drawing(4); val mask = rectMask(20, 10, 30, 20)
        val start = TransformBox.initial(RasterMath.bounds(mask, W, H)!!)
        val box = TransformBox.drag(start, TransformBox.Handle.C2, TransformBox.Mode.DISTORT, start.corners[2], start.corners[2] + TransformBox.P(6.0, 6.0), false)
        assertNull("прежний путь отказывал", SelectionWarp.prepare(plainLayer(), px, 0, W, H, mask, box, Long.MAX_VALUE))
        val p = InPlaceSelectionTransform.apply(px, 0, W, H, mask, Op.Warp(box), clip = true).patch!!
        assertTrue(p.clipped)
        assertEquals(p.rect.x + p.rect.w, W); assertEquals(p.rect.y + p.rect.h, H)
    }

    @Test fun failuresLeavePixelsAlone() {
        val px = drawing()
        assertEquals(Failure.EMPTY_SELECTION, InPlaceSelectionTransform.apply(px, 0, W, H, ByteArray(W * H), Op.Move(1, 1), true).failure)
        assertEquals(Failure.NO_MOVE, InPlaceSelectionTransform.apply(px, 0, W, H, lasso(), Op.Move(0, 0), true).failure)
        assertEquals(Failure.BAD_INPUT, InPlaceSelectionTransform.apply(px, 0, W, H, ByteArray(5), Op.Move(1, 1), true).failure)
        assertEquals(Failure.BAD_INPUT, InPlaceSelectionTransform.apply(px.copyOf(10), 0, W, H, lasso(), Op.Move(1, 1), true).failure)
        assertEquals(Failure.MEMORY, InPlaceSelectionTransform.apply(px, 0, W, H, lasso(), Op.Move(1, 1), true, budget = 1000).failure)
        val start = TransformBox.initial(RasterMath.bounds(lasso(), W, H)!!)
        val collapsed = start.copy(corners = List(4) { start.corners[0] })
        assertEquals(Failure.DEGENERATE, InPlaceSelectionTransform.apply(px, 0, W, H, lasso(), Op.Warp(collapsed), true).failure)
        val tooSmall = FreeSelectionTransform.Gesture(FreeSelectionTransform.Point(0f, 0f), FreeSelectionTransform.Point(20f, 0f),
            FreeSelectionTransform.Point(0f, 0f), FreeSelectionTransform.Point(1f, 0f))
        assertEquals(Failure.DEGENERATE, InPlaceSelectionTransform.apply(px, 0, W, H, lasso(), Op.Gesture(tooSmall), true).failure)
        assertArrayEquals(drawing(), px)
    }

    @Test fun transparentSelectionMovesMaskWithoutHistoryNoise() {
        val px = ByteArray(W * H * 4); val mask = rectMask(4, 4, 8, 8)
        val p = InPlaceSelectionTransform.apply(px, 0, W, H, mask, Op.Move(3, 3), true).patch!!
        assertFalse("пиксели не изменились - записи Undo не нужно", p.changed)
        assertEquals(1, p.mask[10 * W + 10].toInt())
        assertEquals(0, p.mask[4 * W + 4].toInt())
    }

    // ---------------------------------------------------------------- 4. Undo/Redo трансформов: точное состояние

    @Test fun chainOfTransformsUndoesAndRedoesExactly() {
        val original = drawing(21)
        var cur = original; var mask = lasso()
        val patches = ArrayList<InPlaceSelectionTransform.Patch>()
        val states = arrayListOf(original)
        val start = { m: ByteArray -> TransformBox.initial(RasterMath.bounds(m, W, H)!!) }
        val ops: List<(ByteArray) -> Op> = listOf(
            { _ -> Op.Move(2, 1) },
            { m -> val s = start(m); Op.Warp(TransformBox.drag(s, TransformBox.Handle.C2, TransformBox.Mode.DISTORT, s.corners[2], s.corners[2] + TransformBox.P(2.0, 1.0), false)) },
            { m -> val s = start(m); Op.Warp(TransformBox.drag(s, TransformBox.Handle.E2, TransformBox.Mode.SKEW, TransformBox.edgeMid(s, 2), TransformBox.edgeMid(s, 2) + TransformBox.P(3.0, 0.0), false)) },
            { _ -> Op.Mirror(SelectionMirror.Operation.FLIP_X) },
            { _ -> Op.Mirror(SelectionMirror.Operation.ROTATE_CCW) },
            { m -> val s = start(m); Op.Warp(TransformBox.rotate(s, Math.toRadians(-15.0))) })
        for (make in ops) {
            val p = InPlaceSelectionTransform.apply(cur, 0, W, H, mask, make(mask), clip = true).patch!!
            patches += p; cur = redo(cur, p); mask = p.mask; states += cur
        }
        // быстрые Undo до начала: строго в обратном порядке - исходный рисунок побайтно
        var u = cur
        for (i in patches.indices.reversed()) { u = undo(u, patches[i]); assertArrayEquals("после Undo $i", states[i], u) }
        assertArrayEquals(original, u)
        // Redo до конца - побайтно тот же результат, без искажений
        var r = u
        for (i in patches.indices) { r = redo(r, patches[i]); assertArrayEquals("после Redo $i", states[i + 1], r) }
    }

    @Test fun outOfOrderPixelRestoreCorruptsThatIsWhyHistoryIsSerial() {
        // два перекрывающихся изменения: восстановление патчей не по порядку даёт чужой результат
        val original = drawing(31)
        val p1 = InPlaceSelectionTransform.apply(original, 0, W, H, rectMask(4, 4, 12, 12), Op.Move(4, 0), true).patch!!
        val s1 = redo(original, p1)
        val p2 = InPlaceSelectionTransform.apply(s1, 0, W, H, p1.mask, Op.Move(0, 4), true).patch!!
        val s2 = redo(s1, p2)
        val correct = undo(undo(s2, p2), p1)
        val wrong = undo(undo(s2, p1), p2)
        assertArrayEquals(original, correct)
        assertFalse("неверный порядок портит рисунок", original.contentEquals(wrong))
    }

    @Test fun paintOpPatchRoundTripsThroughCompression() {
        val original = drawing(41)
        val p = InPlaceSelectionTransform.apply(original, 0, W, H, lasso(), Op.Mirror(SelectionMirror.Operation.FLIP_X), true).patch!!
        val op = PaintOp(100_001, p.rect.x, p.rect.y, p.rect.w, p.rect.h, p.before, p.after)
        op.cellFile = "assets/m100001_c2.png"
        op.compress()   // как в фоне после commitRaster
        assertArrayEquals(p.before, op.before()); assertArrayEquals(p.after, op.after())
        assertEquals("Undo вернёт именно этот рисунок кадра", "assets/m100001_c2.png", op.cellFile)
    }

    // ---------------------------------------------------------------- 5. очередь Undo/Redo

    @Test fun historyQueueKeepsPressOrderAndCapacity() {
        val q = HistoryStepQueue(capacity = 3)
        assertTrue(q.offer(HistoryStepQueue.Step.UNDO)); assertTrue(q.offer(HistoryStepQueue.Step.UNDO)); assertTrue(q.offer(HistoryStepQueue.Step.REDO))
        assertFalse("переполнение не копится бесконечно", q.offer(HistoryStepQueue.Step.UNDO))
        assertEquals(HistoryStepQueue.Step.UNDO, q.poll()); assertEquals(HistoryStepQueue.Step.UNDO, q.poll())
        assertEquals(HistoryStepQueue.Step.REDO, q.peek()); assertEquals(1, q.size)
        q.clear(); assertTrue(q.isEmpty()); assertNull(q.poll())
    }

    @Test fun historyGateWaitsForPendingWorkAndNeverHangsForever() {
        val idle = HistoryGate.Busy()
        assertEquals(HistoryGate.Decision.RUN, HistoryGate.decide(idle, 0))
        for (b in listOf(HistoryGate.Busy(pendingEntries = 1), HistoryGate.Busy(stroke = true), HistoryGate.Busy(rasterTransaction = true),
                HistoryGate.Busy(cellSwap = true), HistoryGate.Busy(pixelRestore = true)))
            assertEquals("$b", HistoryGate.Decision.WAIT, HistoryGate.decide(b, 100))
        val limit = HistoryGate.WAIT_LIMIT_MS
        assertEquals("зависший счётчик не блокирует Undo навсегда", HistoryGate.Decision.RUN, HistoryGate.decide(HistoryGate.Busy(pendingEntries = 1), limit))
        assertEquals(HistoryGate.Decision.RUN, HistoryGate.decide(HistoryGate.Busy(cellSwap = true), limit))
        assertEquals("поверх штриха пальцем Undo не выполняется", HistoryGate.Decision.DROP, HistoryGate.decide(HistoryGate.Busy(stroke = true), limit))
        assertEquals(HistoryGate.Decision.DROP, HistoryGate.decide(HistoryGate.Busy(rasterTransaction = true), limit))
    }

    /** Модель истории VM: штрих записывается асинхронно; Undo через очередь и шлюз (как requestHistoryStep). */
    private class HistoryModel {
        val undo = ArrayList<String>(); val redo = ArrayList<String>()
        var pending = 0
        val q = HistoryStepQueue()
        fun commit(entry: String) { undo += entry; redo.clear(); pending-- }
        fun press(step: HistoryStepQueue.Step) { q.offer(step) }
        /** Один такт насоса: выполняет шаг, только если шлюз разрешает. */
        fun pump(waited: Long = 0): Boolean {
            val step = q.peek() ?: return false
            if (HistoryGate.decide(HistoryGate.Busy(pendingEntries = pending), waited) != HistoryGate.Decision.RUN) return false
            q.poll()
            if (step == HistoryStepQueue.Step.UNDO) undo.removeLastOrNull()?.let { redo += it } else redo.removeLastOrNull()?.let { undo += it }
            return true
        }
    }

    @Test fun rapidUndoRightAfterStrokeUndoesThatStrokeNotThePreviousOne() {
        val m = HistoryModel()
        m.undo += "add-layer"; m.undo += "stroke A"
        m.pending++            // палец отпущен, GL ещё не вернул «до/после» штриха B
        m.press(HistoryStepQueue.Step.UNDO)
        assertFalse("ждём записи штриха", m.pump())
        assertEquals(listOf("add-layer", "stroke A"), m.undo)
        m.commit("stroke B")
        assertTrue(m.pump())
        assertEquals("снят именно штрих B", listOf("add-layer", "stroke A"), m.undo)
        assertEquals(listOf("stroke B"), m.redo)
    }

    @Test fun burstOfUndoRedoAfterCreatingLayerAppliesEveryPressInOrder() {
        val m = HistoryModel()
        m.pending++   // слой создаётся (файл, текстура)
        repeat(3) { m.press(HistoryStepQueue.Step.UNDO) }
        repeat(2) { m.press(HistoryStepQueue.Step.REDO) }
        assertFalse(m.pump())
        m.commit("add-layer")
        m.undo += "stroke 1"; m.undo += "stroke 2"   // штрихи, записанные до нажатий, в той же истории
        m.undo.remove("add-layer"); m.undo.add(0, "add-layer")
        while (m.pump()) Unit
        // 3 Undo: снимают stroke 2, stroke 1, add-layer; 2 Redo: возвращают add-layer, stroke 1
        assertEquals(listOf("add-layer", "stroke 1"), m.undo)
        assertEquals(listOf("stroke 2"), m.redo)
    }

    // ---------------------------------------------------------------- 6. рисунок кадра и текстура

    @Test fun cellResyncWhenUndoChangedDrawingDuringUpload() {
        val cells = listOf(FrameCell(0, "a.png"), FrameCell(2, "b.png"))
        // загружали b.png, а Undo «+ Кадр» убрал b: на кадре 2 теперь a.png - нужна ещё одна подмена
        assertTrue(CellSync.needsResync(listOf(FrameCell(0, "a.png")), 2, "a.png", "b.png", "b.png"))
        assertFalse("тот же рисунок - без петли", CellSync.needsResync(cells, 2, "a.png", "b.png", "b.png"))
        assertFalse("неудачная загрузка того же файла не крутится бесконечно", CellSync.needsResync(cells, 2, "a.png", "a.png", "b.png"))
        assertFalse("обычный слой без показанного рисунка", CellSync.needsResync(emptyList(), 0, "m.png", null, "m.png"))
    }

    @Test fun patchesGoOnlyIntoTheirOwnDrawing() {
        assertTrue(CellSync.patchAllowed("a.png", "a.png", swapping = false))
        assertFalse("в текстуре другой рисунок", CellSync.patchAllowed("a.png", "b.png", swapping = false))
        assertFalse("идёт подмена рисунка", CellSync.patchAllowed("a.png", "a.png", swapping = true))
        assertTrue("обычный слой", CellSync.patchAllowed(null, null, swapping = false))
        assertTrue(CellSync.commitAllowed("a.png", "a.png", false))
        assertFalse("кадр сменился за время заливки/переноса", CellSync.commitAllowed("a.png", "b.png", false))
        assertFalse(CellSync.commitAllowed(null, "b.png", false))
    }

    // ---------------------------------------------------------------- 7. кадры, длина 1–48, сохранение

    @Test fun frameOperationsKeepDrawingsAndLengths() {
        var cells = listOf(FrameCell(0, "assets/c1.png", 2))
        val at = FrameMath.insertAt(cells, 0, 24)!!
        assertEquals(2, at)
        cells = FrameMath.insert(cells, FrameCell(at, "assets/c2.png", 2))
        cells = FrameMath.insert(cells, FrameCell(FrameMath.insertAt(cells, 2, 24)!!, "assets/c3.png", 2))
        assertEquals(listOf(0, 2, 4), cells.map { it.start })
        assertEquals("assets/c2.png", FrameMath.active(cells, 3)!!.file)
        // длина: «+» не выше 48, «−» не ниже 1
        assertEquals(48, FrameMath.nudgedLength(47, 5, 48)); assertNull(FrameMath.nudgedLength(48, 1, 48)); assertEquals(1, FrameMath.nudgedLength(2, -5, 48))
        val longer = FrameMath.withLength(cells, 4, 48)
        assertEquals(48, longer.last().hold)
        assertEquals("длина не наезжает на следующий рисунок", 2, FrameMath.withLength(cells, 0, 10).first().hold)
        val deleted = FrameMath.without(cells, 2)
        assertEquals(listOf("assets/c1.png", "assets/c3.png"), deleted.map { it.file })
        assertEquals("последний рисунок не удаляется", 1, FrameMath.without(listOf(FrameCell(0, "x")), 0).size)
    }

    @Test fun inPlaceTransformDoesNotTouchLayerGeometryAndProjectRoundTrips() {
        val layer = frameLayer()
        val px = drawing(); val p = InPlaceSelectionTransform.apply(px, 0, W, H, lasso(), Op.Mirror(SelectionMirror.Operation.ROTATE_CW), true).patch!!
        // трансформ меняет только пиксели рисунка: рамка слоя и список рисунков те же (все кадры делят рамку)
        assertTrue(p.rect.x >= 0 && p.rect.y >= 0 && p.rect.x + p.rect.w <= W && p.rect.y + p.rect.h <= H)
        val data = ProjectData(ProjectMeta("p64", "Walk", 640, 480, durationFrames = 24), media = listOf(layer))
        val back = ProjectJson.decode(ProjectJson.encode(data)).getOrThrow()
        val m = back.media.single()
        assertEquals(layer.cells, m.cells)
        assertEquals(layer.w, m.w, 0f); assertEquals(layer.h, m.h, 0f); assertEquals(layer.srcWidth, m.srcWidth)
    }
}
