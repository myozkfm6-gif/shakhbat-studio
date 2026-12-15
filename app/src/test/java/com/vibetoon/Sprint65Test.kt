package com.vibetoon

import com.vibetoon.domain.model.LeafNode
import com.vibetoon.domain.paint.PaintCommitOrder
import com.vibetoon.domain.paint.PaintOp
import com.vibetoon.domain.paint.ReadbackFifo
import com.vibetoon.domain.project.CellUploadCheck
import com.vibetoon.domain.project.MEDIA_ID_BASE
import com.vibetoon.domain.project.TextSizing
import com.vibetoon.domain.raster.FreeSelectionTransform
import com.vibetoon.domain.raster.InPlaceSelectionTransform
import com.vibetoon.domain.raster.InPlaceSelectionTransform.Op
import com.vibetoon.domain.raster.SelectionMirror
import com.vibetoon.domain.raster.TextureReplaceResult as TR
import com.vibetoon.domain.render.SceneBuilder
import com.vibetoon.domain.render.SceneData
import com.vibetoon.domain.render.ScenePack
import com.vibetoon.domain.render.SceneSectionTracker
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Спринт 65: сквозная проверка связки Kotlin ↔ C++ / OpenGL ES 3.0 — порядок записей истории для асинхронных ответов
 * GL, связь ответов PBO с штрихами, загрузка рисунка кадра, пакеты сцены (эффекты, сетки, Warp, перспектива), текст,
 * трансформы покадрового слоя у края с Undo/Redo по шагам. Поведение на реальных данных (пиксели, порядок, размеры).
 */
class Sprint65Test {
    private val W = 16
    private val H = 12

    // ---------------------------------------------------------------- 1. порядок записей истории

    /** Слой W x H (RGBA): штрих = прямоугольник цвета [c] поверх; возвращает патч до/после, как его отдаёт GL. */
    private fun stroke(layer: ByteArray, x: Int, y: Int, w: Int, h: Int, c: Int): PaintOp {
        val before = ByteArray(w * h * 4); val after = ByteArray(w * h * 4)
        for (yy in 0 until h) for (xx in 0 until w) {
            val i = ((y + yy) * W + x + xx) * 4; val o = (yy * w + xx) * 4
            for (k in 0..3) before[o + k] = layer[i + k]
            for (k in 0..2) layer[i + k] = c.toByte(); layer[i + 3] = 255.toByte()
            for (k in 0..3) after[o + k] = layer[i + k]
        }
        return PaintOp(1, x, y, w, h, before, after)
    }

    private fun restore(layer: ByteArray, op: PaintOp, useBefore: Boolean) {
        val d = (if (useBefore) op.before() else op.after())!!
        for (yy in 0 until op.h) System.arraycopy(d, yy * op.w * 4, layer, ((op.y + yy) * W + op.x) * 4, op.w * 4)
    }

    @Test fun rootCauseLaterShortStrokeCommittedFirstCorruptsUndo() {
        // Сценарий бага: длинный штрих A, сразу короткая точка B поверх. Разбор B закончился раньше - записи [B, A].
        val layer = ByteArray(W * H * 4); val original = layer.copyOf()
        val a = stroke(layer, 2, 2, 10, 6, 50)
        val b = stroke(layer, 5, 4, 2, 2, 200)
        val naiveHistory = ArrayDeque(listOf(b, a))   // порядок «кто первым разобрался»
        val l1 = layer.copyOf()
        while (naiveHistory.isNotEmpty()) restore(l1, naiveHistory.removeLast(), useBefore = true)
        assertFalse("прежнее поведение: два Undo не возвращают пустой слой", l1.contentEquals(original))
    }

    @Test fun commitOrderFollowsStrokeOrderEvenWhenParseFinishesOutOfOrder() {
        val order = PaintCommitOrder<PaintOp>()
        val layer = ByteArray(W * H * 4); val original = layer.copyOf()
        val ta = order.reserve(); val a = stroke(layer, 2, 2, 10, 6, 50)
        val tb = order.reserve(); val b = stroke(layer, 5, 4, 2, 2, 200)
        val history = ArrayList<PaintOp>()
        // B разобран первым: ждёт A, в историю ничего не идёт, билеты не закрыты (Undo продолжает ждать)
        val first = order.complete(tb, b)
        assertTrue(first.ready.isEmpty()); assertEquals(0, first.closed); assertEquals(2L, order.waiting)
        val second = order.complete(ta, a)
        assertEquals(listOf(a, b), second.ready); assertEquals(2, second.closed); assertEquals(0L, order.waiting)
        history += second.ready
        // Undo по шагам: B, затем A - слой точно как до штрихов; Redo по шагам - точно как после
        val drawn = layer.copyOf()
        restore(layer, history[1], true); restore(layer, history[0], true)
        assertArrayEquals(original, layer)
        restore(layer, history[0], false); restore(layer, history[1], false)
        assertArrayEquals(drawn, layer)
    }

    @Test fun emptyStrokeClosesItsTicketAndDoesNotStallLaterOnes() {
        val order = PaintCommitOrder<String>()
        val t1 = order.reserve(); val t2 = order.reserve(); val t3 = order.reserve()
        assertEquals(0, order.complete(t3, "C").closed)
        assertEquals(0, order.complete(t2, "B").closed)
        val d = order.complete(t1, null)   // пустой штрих / ошибка GL
        assertEquals(listOf("B", "C"), d.ready); assertEquals(3, d.closed)
        // повторное закрытие того же билета ничего не делает (счётчик не уходит в минус)
        val again = order.complete(t1, "X")
        assertTrue(again.ready.isEmpty()); assertEquals(0, again.closed)
    }

    @Test fun projectChangeDropsOldStrokesButClosesTheirTickets() {
        val order = PaintCommitOrder<String>()
        val old1 = order.reserve(); val old2 = order.reserve()
        order.complete(old2, "old B")                 // ждёт old1 в буфере
        assertEquals(1, order.reset())                // одна запись была в буфере - закрыть её счётчик
        val fresh = order.reserve()
        // поздний ответ штриха прежнего проекта: в историю не идёт, но билет закрыт
        val late = order.complete(old1, "old A")
        assertTrue(late.ready.isEmpty()); assertEquals(1, late.closed)
        val d = order.complete(fresh, "new")
        assertEquals(listOf("new"), d.ready); assertEquals(1, d.closed)
        assertEquals(0L, order.waiting)
    }

    @Test fun pendingCounterBalancesOverRandomInterleavings() {
        val rnd = java.util.Random(65)
        repeat(200) {
            val order = PaintCommitOrder<Int>()
            var pending = 0
            val tickets = List(6) { order.reserve().also { pending++ } }
            val committed = ArrayList<Int>()
            for (i in tickets.indices.shuffled(rnd)) {
                val d = order.complete(tickets[i], if (i == 3) null else i)
                committed += d.ready; pending -= d.closed
                assertTrue(pending >= 0)
            }
            assertEquals(0, pending)
            assertEquals(listOf(0, 1, 2, 4, 5), committed)   // строго по порядку штрихов, без пустого
        }
    }

    // ---------------------------------------------------------------- 2. ответы PBO -> штрихи

    @Test fun readbacksArePairedWithStrokesInSubmissionOrder() {
        val fifo = ReadbackFifo<String>()
        val got = ArrayList<String>()
        fifo.enqueueAsync { got += "A=$it" }
        fifo.enqueueAsync { got += "B=$it" }
        assertTrue(fifo.awaitingNative())
        // native-очередь FIFO: первый ответ - пиксели A, второй - B. Раньше «кто первым опросил» мог взять чужие.
        fifo.deliver("pxA").forEach { it() }
        fifo.deliver("pxB").forEach { it() }
        assertEquals(listOf("A=pxA", "B=pxB"), got)
        assertFalse(fifo.awaitingNative()); assertEquals(0, fifo.size)
    }

    @Test fun synchronousFallbackWaitsBehindEarlierAsyncStroke() {
        val fifo = ReadbackFifo<String>()
        val got = ArrayList<String>()
        fifo.enqueueAsync { got += "A=$it" }
        val now = fifo.enqueueReady({ got += "B=$it" }, "syncB")
        assertTrue("B не обгоняет A", now.isEmpty())
        fifo.deliver("pxA").forEach { it() }
        assertEquals(listOf("A=pxA", "B=syncB"), got)
    }

    @Test fun emptyNativeQueueClosesWaitersOneByOneWithNull() {
        // рендерер пересоздан / проект сменён: native-очередь пуста, paintPoll -> null
        val fifo = ReadbackFifo<String>()
        val got = ArrayList<String?>()
        fifo.enqueueAsync { got += it }; fifo.enqueueAsync { got += it }
        while (fifo.awaitingNative()) fifo.deliver(null).forEach { it() }
        assertEquals(listOf<String?>(null, null), got)
    }

    // ---------------------------------------------------------------- 3. рисунок кадра в текстуре

    @Test fun cellIsMarkedShownOnlyAfterTextureReallyHoldsIt() {
        assertEquals(CellUploadCheck.Verdict.APPLIED, CellUploadCheck.verdict(true, intArrayOf(640, 480), 640, 480))
        // загрузка отклонена (бюджет памяти / GL_MAX_TEXTURE_SIZE): в текстуре прежний рисунок другого размера
        assertEquals(CellUploadCheck.Verdict.REJECTED, CellUploadCheck.verdict(true, intArrayOf(320, 240), 640, 480))
        assertEquals(CellUploadCheck.Verdict.REJECTED, CellUploadCheck.verdict(true, null, 640, 480))
        assertEquals(CellUploadCheck.Verdict.REJECTED, CellUploadCheck.verdict(true, intArrayOf(640), 640, 480))
        // нет ответа GL (свёрнуто): прежнее поведение, без вечного ожидания
        assertEquals(CellUploadCheck.Verdict.UNKNOWN, CellUploadCheck.verdict(false, null, 640, 480))
        assertTrue(CellUploadCheck.shouldWait(playing = false))
        assertFalse("в Play смена рисунков не ждёт кадра", CellUploadCheck.shouldWait(playing = true))
        assertTrue(CellUploadCheck.WAIT_MS in 500..4000)
    }

    // ---------------------------------------------------------------- 4. пакеты сцены Kotlin -> C++

    private val leafA = MEDIA_ID_BASE + 1
    private val leafB = MEDIA_ID_BASE + 2
    private fun roots() = listOf(
        LeafNode(leafA, "a", true, 1f, "norm", false, 0, 0, 100, 80),
        LeafNode(leafB, "b", true, 1f, "norm", false, 50, 20, 60, 40))

    private fun fx(type: Float, p: Float) = FloatArray(com.vibetoon.domain.anim.EffectMath.RECORD) {   // 0.7.3: запись 18 чисел (было 10)
         if (it == 0) type else if (it == 1) p else 0f }

    @Test fun sceneBuilderPacksAreConsistentAndKeepEffectOrder() {
        val warp = FloatArray(32) { (it % 5) * 0.01f }
        val persp = floatArrayOf(1f, 0f, 0f, 0.1f, 1f, 0f, 0f, 0f, 1f)
        val stack = listOf(fx(3f, 0.5f), fx(7f, 2f), fx(1f, 0.25f))   // дрожание -> искажение -> цвет (порядок стека)
        val s = SceneBuilder.buildTree(roots(), 200, 200, warps = mapOf(leafA to warp), persp = mapOf(leafB to persp),
            turbs = mapOf(leafB to floatArrayOf(0.3f, 10f, 2f, 7f)), fx = mapOf(leafA to stack, leafB to listOf(fx(9f, 1f))))
        assertEquals(emptyList<String>(), ScenePack.problems(s))
        val readBack = ScenePack.effectsOf(s, leafA)
        assertEquals(3, readBack.size)
        for (i in stack.indices) assertArrayEquals("эффект $i на своём месте", stack[i], readBack[i], 0f)
        assertArrayEquals(fx(9f, 1f), ScenePack.effectsOf(s, leafB).single(), 0f)
        assertTrue(ScenePack.effectsOf(s, 999).isEmpty())
    }

    @Test fun packMismatchesAndNonFiniteValuesAreDetected() {
        val ok = SceneData(10, 10, IntArray(4), FloatArray(8), IntArray(0), warpIds = intArrayOf(1), warpData = FloatArray(32),
            fxIds = intArrayOf(1, 2), fxCounts = intArrayOf(2, 1), fxData = FloatArray(3 * ScenePack.FX_STRIDE))
        assertTrue(ScenePack.problems(ok).isEmpty())
        val cutWarp = SceneData(10, 10, IntArray(4), FloatArray(8), IntArray(0), warpIds = intArrayOf(1, 2), warpData = FloatArray(40))
        assertEquals(listOf("warps"), ScenePack.problems(cutWarp))
        // отрицательный счётчик эффектов (в native раньше - чтение за концом массива)
        val negFx = SceneData(10, 10, IntArray(4), FloatArray(8), IntArray(0), fxIds = intArrayOf(1, 2), fxCounts = intArrayOf(-1, 1), fxData = FloatArray(0))
        assertTrue("fx" in ScenePack.problems(negFx))
        val nanPersp = SceneData(10, 10, IntArray(4), FloatArray(8), IntArray(0), perspIds = intArrayOf(1),
            perspData = floatArrayOf(1f, 0f, 0f, 0f, Float.NaN, 0f, 0f, 0f, 1f))
        assertEquals(listOf("non-finite"), ScenePack.problems(nanPersp))
        assertTrue("дешёвая проверка в GL-потоке не смотрит числа", ScenePack.problems(nanPersp, deep = false).isEmpty())
        val badIndex = SceneData(10, 10, IntArray(4), FloatArray(8), IntArray(0), meshIds = intArrayOf(1), meshCounts = intArrayOf(3, 1),
            meshVerts = FloatArray(12), meshTris = intArrayOf(0, 1, 5))
        assertEquals(listOf("mesh-index"), ScenePack.problems(badIndex))
        val shortVerts = SceneData(10, 10, IntArray(4), FloatArray(8), IntArray(0), meshIds = intArrayOf(1), meshCounts = intArrayOf(3, 1),
            meshVerts = FloatArray(11), meshTris = intArrayOf(0, 1, 2))
        assertEquals(listOf("mesh-data"), ScenePack.problems(shortVerts))
        val badScene = SceneData(10, 10, IntArray(5), FloatArray(8), IntArray(0))
        assertEquals(listOf("scene"), ScenePack.problems(badScene))
    }

    @Test fun deformationsDoNotStickWhenAFrameHasNone() {
        // кадр с Warp/сеткой -> кадр без них: раздел отправляется пустым (native очищает), а не пропускается
        val t = SceneSectionTracker()
        val ids = intArrayOf(leafA); val data = FloatArray(32)
        assertTrue(t.changed(SceneSectionTracker.WARPS, ids, data))
        assertFalse("те же массивы - без повторной отправки", t.changed(SceneSectionTracker.WARPS, ids, data))
        assertTrue("пустой раздел после непустого уходит в native", t.changed(SceneSectionTracker.WARPS, IntArray(0), FloatArray(0)))
        assertFalse(t.changed(SceneSectionTracker.WARPS, IntArray(0), FloatArray(0)))
        // и после пересоздания контекста GL всё отправляется заново
        t.reset()
        assertTrue(t.changed(SceneSectionTracker.WARPS, IntArray(0), FloatArray(0)))
    }

    @Test fun sceneWithAndWithoutWarpOnSuccessiveFramesHasNoLeftover() {
        val withWarp = SceneBuilder.buildTree(roots(), 200, 200, warps = mapOf(leafA to FloatArray(32) { 0.02f }))
        val without = SceneBuilder.buildTree(roots(), 200, 200)
        assertEquals(1, withWarp.warpIds.size + withWarp.meshIds.count { it == leafA })
        assertTrue(without.warpIds.isEmpty() && without.warpData.isEmpty() && without.meshIds.isEmpty())
        assertTrue(ScenePack.problems(withWarp).isEmpty() && ScenePack.problems(without).isEmpty())
        // геометрия слоя без Warp та же, что до Warp: Warp не влияет на матрицу слоя
        assertArrayEquals(withWarp.params, without.params, 0f)
    }

    // ---------------------------------------------------------------- 5. текст

    @Test fun textSizesNeverBecomeNaN() {
        assertEquals(TextSizing.DEFAULT_SIZE, TextSizing.size(Float.NaN, 4f, 1500f), 0f)
        assertEquals(TextSizing.DEFAULT_SIZE, TextSizing.size(Float.POSITIVE_INFINITY, 4f, 1500f), 0f)
        assertEquals(1500f, TextSizing.size(9000f, 4f, 1500f), 0f)
        assertEquals(4f, TextSizing.size(-10f, 4f, 1500f), 0f)
        assertEquals(0f, TextSizing.stroke(Float.NaN, 50f), 0f)
        assertEquals(50f, TextSizing.stroke(80f, 50f), 0f)
        assertEquals(1f, TextSizing.lineSpacing(Float.NaN), 0f)
        assertEquals(3f, TextSizing.lineSpacing(9f), 0f)
        assertEquals(0f, TextSizing.letterSpacing(Float.NaN), 0f)
        assertEquals(0f, TextSizing.angle(Float.NaN), 0f)
        assertEquals(30f, TextSizing.angle(390f), 0f)
    }

    @Test fun textBitmapIsCappedButKeepsAspect() {
        assertArrayEquals(intArrayOf(300, 100), TextSizing.bitmap(300f, 100f, 2048f))
        val big = TextSizing.bitmap(8000f, 2000f, 2048f)
        assertEquals(2048, big[0]); assertEquals(512, big[1])          // длинная сторона = предел, пропорции те же
        assertArrayEquals(intArrayOf(1, 1), TextSizing.bitmap(Float.NaN, 100f, 2048f))
        assertArrayEquals(intArrayOf(1, 1), TextSizing.bitmap(0f, 100f, 2048f))
        assertArrayEquals(intArrayOf(2048, 1), TextSizing.bitmap(100000f, 1f, 2048f))   // тонкая строка не 0 px
    }

    // ---------------------------------------------------------------- 6. разбор ответа GL

    private fun header(x: Int, y: Int, w: Int, h: Int): ByteArray {
        val b = ByteArray(16)
        for ((i, v) in listOf(x, y, w, h).withIndex()) for (k in 0..3) b[i * 4 + k] = ((v shr (8 * k)) and 0xFF).toByte()
        return b
    }

    @Test fun strokeReplyParsingRejectsCorruptHeaders() {
        val ok = header(1, 2, 2, 1) + ByteArray(8) { 1 } + ByteArray(8) { 2 }
        val op = PaintOp.parse(5, ok)!!
        assertEquals(1, op.x); assertEquals(2, op.y); assertEquals(2, op.w)
        assertArrayEquals(ByteArray(8) { 1 }, op.before()); assertArrayEquals(ByteArray(8) { 2 }, op.after())
        assertNull("отрицательная координата", PaintOp.parse(5, header(-1, 0, 2, 1) + ByteArray(16)))
        assertNull("w*h*4 переполняет Int", PaintOp.parse(5, header(0, 0, 50000, 50000) + ByteArray(16)))
        assertNull("данных меньше заявленного", PaintOp.parse(5, header(0, 0, 2, 2) + ByteArray(31)))
        assertNull(PaintOp.parse(5, ByteArray(15)))
    }

    // ---------------------------------------------------------------- 7. покадровый слой: цепочка трансформ у края

    private fun drawing(seed: Int): ByteArray {
        val r = java.util.Random(seed.toLong())
        return ByteArray(W * H * 4).also { px ->
            for (i in 0 until W * H) if (r.nextInt(3) == 0) { px[i * 4] = (30 + r.nextInt(200)).toByte(); px[i * 4 + 1] = 90; px[i * 4 + 2] = 20; px[i * 4 + 3] = 255.toByte() }
        }
    }

    private fun undoPatch(full: ByteArray, p: InPlaceSelectionTransform.Patch): ByteArray {
        val out = full.copyOf(); val r = p.rect
        for (yy in 0 until r.h) System.arraycopy(p.before, yy * r.w * 4, out, ((r.y + yy) * W + r.x) * 4, r.w * 4)
        return out
    }

    @Test fun chainOfEdgeTransformsUndoesAndRedoesStepByStep() {
        val original = drawing(11)
        val mask0 = ByteArray(W * H) { i -> if (i % W in 9 until 15 && i / W in 3 until 9) 1 else 0 }
        // 1) перенос за правый край (часть обрезана), 2) поворот двумя пальцами, 3) отражение - каждый шаг от маски прошлого
        val p1 = InPlaceSelectionTransform.apply(original, 0, W, H, mask0, Op.Move(4, 0), clip = true).patch!!
        assertTrue(p1.clipped)
        val s1 = InPlaceSelectionTransform.applyTo(original, 0, W, p1)
        val g = FreeSelectionTransform.Gesture(FreeSelectionTransform.Point(12f, 6f), FreeSelectionTransform.Point(17f, 6f),
            FreeSelectionTransform.Point(12f, 6f), FreeSelectionTransform.Point(12f, 11f))   // пальцы в 5 px: поворот 90°
        val o2 = InPlaceSelectionTransform.apply(s1, 0, W, H, p1.mask, Op.Gesture(g), clip = true)
        assertNotNull("жест: ${o2.failure}", o2.patch)
        val p2 = o2.patch!!
        val s2 = InPlaceSelectionTransform.applyTo(s1, 0, W, p2)
        val p3 = InPlaceSelectionTransform.apply(s2, 0, W, H, p2.mask, Op.Mirror(SelectionMirror.Operation.FLIP_X), clip = true).patch!!
        val s3 = InPlaceSelectionTransform.applyTo(s2, 0, W, p3)
        assertFalse(s3.contentEquals(original))
        // Undo по шагам: каждый шаг возвращает ровно предыдущее состояние (включая обрезанное у края)
        val u3 = undoPatch(s3, p3); assertArrayEquals(s2, u3)
        val u2 = undoPatch(u3, p2); assertArrayEquals(s1, u2)
        val u1 = undoPatch(u2, p1); assertArrayEquals(original, u1)
        // Redo по шагам - те же состояния, бит в бит
        val r1 = InPlaceSelectionTransform.applyTo(u1, 0, W, p1); assertArrayEquals(s1, r1)
        val r2 = InPlaceSelectionTransform.applyTo(r1, 0, W, p2); assertArrayEquals(s2, r2)
        val r3 = InPlaceSelectionTransform.applyTo(r2, 0, W, p3); assertArrayEquals(s3, r3)
        // патч только в своей рамке: пиксели вне rect каждого шага не меняются
        for (p in listOf(p1, p2, p3)) assertTrue(p.rect.x >= 0 && p.rect.y >= 0 && p.rect.x + p.rect.w <= W && p.rect.y + p.rect.h <= H)
    }

    @Test fun edgeTransformPatchesSurviveCompressionAsHistoryEntries() {
        // запись истории хранит патч сжатым: Undo/Redo после сжатия дают те же пиксели
        val original = drawing(5)
        val mask = ByteArray(W * H) { i -> if (i % W in 0 until 5 && i / W in 0 until 4) 1 else 0 }
        val p = InPlaceSelectionTransform.apply(original, 0, W, H, mask, Op.Move(-3, -2), clip = true).patch!!
        val op = PaintOp(1, p.rect.x, p.rect.y, p.rect.w, p.rect.h, p.before, p.after)
        op.compress()
        assertNotNull(op.before()); assertArrayEquals(p.before, op.before()); assertArrayEquals(p.after, op.after())
        val after = InPlaceSelectionTransform.applyTo(original, 0, W, p)
        val back = after.copyOf()
        for (yy in 0 until op.h) System.arraycopy(op.before()!!, yy * op.w * 4, back, ((op.y + yy) * W + op.x) * 4, op.w * 4)
        assertArrayEquals(original, back)
    }

    @Test fun busyTextureReplaceIsRetriedOnlyWhileTransient() {
        // -3 приходит и когда по слою идёт штрих: временно, повторяем ограниченно
        assertEquals(TR.UPLOADS_PENDING, TR.fromCode(-3))
        assertTrue(com.vibetoon.domain.raster.TextureReplaceRetry.shouldRetry(TR.UPLOADS_PENDING, 1))
        assertFalse(com.vibetoon.domain.raster.TextureReplaceRetry.shouldRetry(TR.UPLOADS_PENDING, com.vibetoon.domain.raster.TextureReplaceRetry.MAX_ATTEMPTS))
        for (r in TR.entries) if (r != TR.UPLOADS_PENDING) assertFalse(r.name, com.vibetoon.domain.raster.TextureReplaceRetry.shouldRetry(r, 1))
        assertFalse(com.vibetoon.domain.raster.TextureReplaceRetry.shouldRetry(null, 1))
        // симуляция: штрих держит слой 3 попытки, затем замена проходит; GL_FAILED не повторяется
        fun run(replies: List<TR>): Pair<Boolean, Int> {
            var attempt = 0
            while (true) {
                val r = replies[minOf(attempt, replies.size - 1)]; attempt++
                if (!com.vibetoon.domain.raster.TextureReplaceRetry.shouldRetry(r, attempt)) return (r == TR.SUCCESS) to attempt
            }
        }
        assertEquals(true to 4, run(listOf(TR.UPLOADS_PENDING, TR.UPLOADS_PENDING, TR.UPLOADS_PENDING, TR.SUCCESS)))
        assertEquals(false to 1, run(listOf(TR.GL_FAILED, TR.SUCCESS)))
        assertEquals(false to com.vibetoon.domain.raster.TextureReplaceRetry.MAX_ATTEMPTS, run(listOf(TR.UPLOADS_PENDING)))
    }

    @Test fun lostGlReplyExpiresWithoutStallingOrDoubleClosing() {
        val order = PaintCommitOrder<String>()
        var pending = 0
        fun begin() = order.reserve().also { pending++ }
        fun close(d: PaintCommitOrder.Drain<String>, log: MutableList<String>) { log += d.ready; pending -= d.closed }
        val log = ArrayList<String>()
        val lost = begin(); val b = begin(); val c = begin()
        close(order.complete(b, "B"), log); close(order.complete(c, "C"), log)
        assertTrue("B и C ждут потерянный A", log.isEmpty())
        close(order.expire(lost), log)                       // сторож
        assertEquals(listOf("B", "C"), log)
        assertEquals(0, pending)
        close(order.complete(lost, "A-late"), log)            // поздний ответ после сторожа - игнор
        close(order.expire(b), log)                           // сторож уже закрытого - игнор
        assertEquals(listOf("B", "C"), log)
        assertEquals("счётчик ожидающих не уходит в минус", 0, pending)
        // прежнее поколение: закрывается ровно один раз и ничего не пишет
        val old = begin()
        pending -= order.reset()
        close(order.complete(old, "OLD"), log); close(order.expire(old), log)
        assertEquals(0, pending)
        assertEquals(listOf("B", "C"), log)
        assertEquals(0L, order.waiting)
    }

    @Test fun clearedNativeQueueAnswersOldWaitersBeforeNewStrokes() {
        val fifo = ReadbackFifo<String>()
        val got = ArrayList<String>()
        fifo.enqueueAsync { got += "old1:$it" }
        fifo.enqueueAsync { got += "old2:$it" }
        fifo.abandon().forEach { it() }                       // clearTextures: смена проекта
        assertEquals(listOf("old1:null", "old2:null"), got)
        assertFalse(fifo.awaitingNative())
        fifo.enqueueAsync { got += "new:$it" }                // штрих нового проекта
        fifo.deliver("NEW").forEach { it() }
        assertEquals("чтение нового штриха - своему получателю", "new:NEW", got.last())
        assertEquals(0, fifo.size)
        // готовый синхронный ответ за прерванными асинхронными тоже уходит
        fifo.enqueueAsync { got += "a:$it" }
        fifo.enqueueReady({ got += "s:$it" }, "S").forEach { it() }
        assertEquals("new:NEW", got.last())
        fifo.abandon().forEach { it() }
        assertEquals(listOf("a:null", "s:S"), got.takeLast(2))
    }
}
