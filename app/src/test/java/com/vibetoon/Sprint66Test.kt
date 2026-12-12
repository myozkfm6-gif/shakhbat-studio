package com.vibetoon

import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.paint.DabStroker
import com.vibetoon.domain.paint.StrokeCurve
import com.vibetoon.domain.paint.PaintOp
import com.vibetoon.domain.perf.DeviceSupport
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.ImageBatchImport
import com.vibetoon.domain.project.FrameMath
import com.vibetoon.domain.project.FrameRipple
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Спринт 66: поведение (не наличие имён) - вставка кадра, удлинение со сдвигом, перенос рисунков. */
class Sprint66Test {
    private val max = 10_000
    private fun starts(e: FrameRipple.Edit?) = e!!.cells.map { it.start }
    private fun files(e: FrameRipple.Edit?) = e!!.cells.map { it.file }

    // ---- баг 2: «+ Кадр» на кадре 1 при рисунках 1, 2, 3 - между 1 и 2, а не между 2 и 3 ----

    private val three = listOf(FrameCell(0, "a", 2), FrameCell(2, "b", 2), FrameCell(4, "c", 2))

    @Test fun insertAfterFirstGoesBetweenFirstAndSecond() {
        val e = FrameRipple.insertAfter(three, 0, "n", 2, 6, max)
        assertEquals(listOf("a", "n", "b", "c"), files(e))
        assertEquals(listOf(0, 2, 4, 6), starts(e))
        assertEquals(2, e!!.target)
        assertEquals("проект удлиняется, последний рисунок не обрезан", 8, e.duration)
    }

    @Test fun oldInsertAtReproducesTheBug() {
        // старый расчёт искал первый свободный кадр: 3 - внутри второго рисунка, т.е. после «b», а не после «a»
        val old = FrameMath.insertAt(three, 0, 6)
        assertTrue(old == null || old > 2)
    }

    @Test fun insertFromMiddleOfExposureStillAfterCurrent() {
        val e = FrameRipple.insertAfter(three, 1, "n", 2, 6, max)
        assertEquals(listOf("a", "n", "b", "c"), files(e))
    }

    @Test fun insertUsesGapBeforeShifting() {
        // a: 0..2, промежуток 2..5, b на 5 - новый рисунок длиной 2 влезает в промежуток, b не двигается
        val cells = listOf(FrameCell(0, "a", 2), FrameCell(5, "b", 2))
        val e = FrameRipple.insertAfter(cells, 0, "n", 2, 10, max)
        assertEquals(listOf(0, 2, 5), starts(e))
        assertEquals(10, e!!.duration)
        // длина 4 - заходит на b на 1 кадр, b сдвигается ровно на 1
        val e2 = FrameRipple.insertAfter(cells, 0, "n", 4, 10, max)
        assertEquals(listOf(0, 2, 6), starts(e2))
    }

    @Test fun insertOnLastFrameExtendsProject() {
        val cells = listOf(FrameCell(0, "a"))   // без длины - до конца проекта (10)
        val e = FrameRipple.insertAfter(cells, 9, "n", 3, 10, max)
        assertEquals(listOf(0, 10), starts(e))
        assertEquals(13, e!!.duration)
    }

    @Test fun insertAfterHoldlessDrawingGoesToNextFrameAndKeepsLastLength() {
        // a без длины тянется до b (на 6); плейхед на 2 - новый рисунок на 3, b сдвигается на 1, длина b (до конца) сохраняется
        val cells = listOf(FrameCell(0, "a"), FrameCell(6, "b"))
        val e = FrameRipple.insertAfter(cells, 2, "n", 4, 10, max)
        assertEquals(listOf(0, 3, 7), starts(e))
        assertEquals(11, e!!.duration)
        assertEquals(4, FrameMath.lengthOf(e.cells, e.cells[2], e.duration))
    }

    @Test fun insertInGapUsesPlayhead() {
        val cells = listOf(FrameCell(0, "a", 2), FrameCell(8, "b", 2))
        val e = FrameRipple.insertAfter(cells, 4, "n", 2, 10, max)
        assertEquals(listOf(0, 4, 8), starts(e))
    }

    @Test fun insertRefusedPastMaxDuration() {
        assertNull(FrameRipple.insertAfter(three, 0, "n", 2, 6, 7))
        assertNull(FrameRipple.insertAfter(three, 0, "n", 0, 6, max))
    }

    @Test fun insertDoesNotMutateInput() {
        val copy = three.toList()
        FrameRipple.insertAfter(three, 0, "n", 2, 6, max)
        assertEquals(copy, three)
    }

    // ---- баг 3: удлинение заднего рисунка, когда впереди уже есть рисунки ----

    @Test fun lengthenShiftsFollowingDrawings() {
        val e = FrameRipple.resize(three, 0, 3, 6, max)
        assertNotNull("раньше: упор в соседний рисунок, ничего не происходило", e)
        assertEquals(listOf(0, 3, 5), starts(e))
        assertEquals(3, e!!.cells[0].hold)
        assertEquals(7, e.duration)
    }

    @Test fun oldWithLengthWasStuck() {
        val stuck = FrameMath.withLength(three, 0, 3)
        assertEquals(2, FrameMath.lengthOf(stuck, stuck[0], 6))
    }

    @Test fun lengthenConsumesGapFirst() {
        val cells = listOf(FrameCell(0, "a", 2), FrameCell(4, "b", 2))
        assertEquals(listOf(0, 4), starts(FrameRipple.resize(cells, 0, 4, 10, max)))
        assertEquals(listOf(0, 5), starts(FrameRipple.resize(cells, 0, 5, 10, max)))
    }

    @Test fun shortenLeavesGapAndKeepsFollowing() {
        val e = FrameRipple.resize(three, 2, 1, 6, max)
        assertEquals(listOf(0, 2, 4), starts(e))
        assertEquals(1, e!!.cells[1].hold)
        assertEquals(6, e.duration)
    }

    @Test fun lengthenLastDrawingExtendsProject() {
        val e = FrameRipple.resize(three, 4, 5, 6, max)
        assertEquals(9, e!!.duration)
        assertNull(FrameRipple.resize(three, 4, 5, 6, 8))
        assertNull(FrameRipple.resize(three, 4, 0, 6, max))
    }

    @Test fun repeatedLengthenIsConsistent() {
        var cells: List<FrameCell> = three
        var dur = 6
        repeat(5) { i ->
            val len = FrameMath.lengthOf(cells, cells[0], dur) + 1
            val e = FrameRipple.resize(cells, 0, len, dur, max)!!
            cells = e.cells; dur = e.duration
            assertEquals(3 + i, cells[0].hold)
        }
        assertEquals(listOf(0, 7, 9), cells.map { it.start })
        assertEquals(11, dur)
        assertEquals(cells.map { it.start }.distinct().size, cells.size)
    }

    // ---- баг 3: перенос рисунка на таймлайне ----

    @Test fun moveToFreeFrame() {
        val cells = listOf(FrameCell(0, "a", 2), FrameCell(4, "b", 2))
        val e = FrameRipple.move(cells, 4, 7, 10, max)
        assertEquals(listOf(0, 7), starts(e))
        assertEquals(7, e!!.target)
    }

    @Test fun moveOntoAnotherDrawingSwaps() {
        val e = FrameRipple.move(three, 4, 0, 6, max)
        assertEquals(listOf("c", "b", "a"), files(e))
        assertEquals(listOf(0, 2, 4), starts(e))
    }

    @Test fun moveBeforeFirstAndPastEnd() {
        val cells = listOf(FrameCell(3, "a", 2), FrameCell(6, "b", 2))
        assertEquals(listOf(0, 6), starts(FrameRipple.move(cells, 3, 0, 10, max)))
        val far = FrameRipple.move(cells, 6, 20, 10, max)
        assertEquals(22, far!!.duration)
    }

    @Test fun moveRejectsNoopsAndBadInput() {
        assertNull(FrameRipple.move(three, 2, 2, 6, max))
        assertNull(FrameRipple.move(three, 3, 5, 6, max))   // на 3 рисунок не начинается
        assertNull(FrameRipple.move(three, 2, -1, 6, max))
        assertNull(FrameRipple.move(three, 2, 50, 6, 20))
    }

    @Test fun hitCellPrefersDrawingCenterButYieldsToClipEdge() {
        val fw = 20f
        // рисунки на 0, 3, 6; плашка 0..10 кадров (0..200 px)
        val st = listOf(0, 3, 6)
        assertEquals(3, FrameRipple.hitCell(st, 70f, fw, 10f, 0f, 200f))
        assertNull(FrameRipple.hitCell(st, 100f, fw, 10f, 0f, 200f))   // далеко от квадратов
        // квадрат первого рисунка (центр 10 px): палец на 2 px ближе к краю плашки - край
        assertNull(FrameRipple.hitCell(st, 2f, fw, 10f, 0f, 200f))
        assertEquals(0, FrameRipple.hitCell(st, 12f, fw, 10f, 0f, 200f))
        assertNull(FrameRipple.hitCell(st, Float.NaN, fw, 10f, 0f, 200f))
        assertNull(FrameRipple.hitCell(emptyList(), 10f, fw, 10f, 0f, 200f))
    }

    // ---- баг 1: Undo-патч не кладётся в рисунок другого размера ----

    @Test fun paintOpFitsOnlySameSizedTexture() {
        val op = PaintOp(1, 10, 0, 20, 7, ByteArray(20 * 7 * 4), ByteArray(20 * 7 * 4))
        assertTrue("размер неизвестен (старые записи) - только проверка прямоугольника", op.fitsTexture(30, 7))
        assertFalse(op.fitsTexture(29, 7))
        op.texW = 400; op.texH = 300
        assertTrue(op.fitsTexture(400, 300))
        assertFalse("прямоугольник влезает, но рисунок другого размера - патч лёг бы не на свои пиксели", op.fitsTexture(400, 310))
        assertFalse(op.fitsTexture(0, 300))
    }

    @Test fun paintOpRectOverflowIsRejected() {
        val op = PaintOp(1, Int.MAX_VALUE - 5, 0, 10, 1, ByteArray(40), ByteArray(40))
        assertFalse(op.fitsTexture(Int.MAX_VALUE, 10))
    }

    // ---- интерполяция штриха (DabStroker.curve) ----

    private fun dabs(curve: Int?, pts: List<Pair<Float, Float>>, params: BrushParams = BrushParams(size = 4f, spacing = 0.05f, minSizePercent = 1f)): List<Pair<Float, Float>> {
        val s = DabStroker(params)
        if (curve != null) s.curve = curve
        val out = ArrayList<Float>()
        out += s.begin(pts[0].first, pts[0].second, 1f).toList()
        for ((x, y) in pts.drop(1)) out += s.add(x, y, 1f).toList()
        out += s.end().toList()
        return out.chunked(DabStroker.STRIDE).map { it[0] to it[1] }
    }

    private val arc = (0..6).map { k -> val a = Math.toRadians(k * 30.0); (100 * Math.cos(a)).toFloat() to (100 * Math.sin(a)).toFloat() }
    private fun dev(p: Pair<Float, Float>) = kotlin.math.abs(kotlin.math.hypot(p.first, p.second) - 100f)
    private fun near(list: List<Pair<Float, Float>>, x: Float, y: Float, tol: Float) = list.any { kotlin.math.hypot(it.first - x, it.second - y) < tol }

    @Test fun defaultCurveIsTheSameSplineAsBefore() {
        assertEquals(StrokeCurve.SOFT, StrokeCurve.DEFAULT)
        assertEquals(StrokeCurve.DEFAULT, DabStroker(BrushParams()).curve)
        // по умолчанию штампы побайтно те же, что у явной «Мягкой» (обновление не меняет рисование)
        assertEquals(dabs(null, arc), dabs(StrokeCurve.SOFT, arc))
    }

    @Test fun softFollowsTheRealArcAndPassesThroughTouchPoints() {
        val d = dabs(StrokeCurve.SOFT, arc)
        val sag = 100f * (1f - kotlin.math.cos(Math.toRadians(15.0)).toFloat())   // прогиб хорды 30°, ~3.4 px
        assertTrue(d.filter { Math.toDegrees(kotlin.math.atan2(it.second, it.first).toDouble()) in 31.0..149.0 }.maxOf { dev(it) } < sag * 0.3f)
        for ((x, y) in arc.drop(1).dropLast(1)) assertTrue("через ($x, $y)", near(d, x, y, 0.6f))
    }

    @Test fun offDrawsStraightChords() {
        val d = dabs(StrokeCurve.OFF, arc)
        val sag = 100f * (1f - kotlin.math.cos(Math.toRadians(15.0)).toFloat())
        // штампы на хордах: середина каждой хорды проседает внутрь окружности на прогиб
        assertTrue(d.maxOf { dev(it) } > sag * 0.8f)
        for (i in 0 until arc.size - 1) {
            val mx = (arc[i].first + arc[i + 1].first) / 2; val my = (arc[i].second + arc[i + 1].second) / 2
            assertTrue("середина хорды $i", near(d, mx, my, 0.6f))
        }
    }

    @Test fun strongSmoothsJitterButKeepsEnds() {
        // прямая с дрожанием руки ±3 px: сильная кривая отклоняется от оси меньше, чем мягкая
        val jitter = (0..20).map { k -> k * 10f to if (k % 2 == 0) 3f else -3f }
        val soft = dabs(StrokeCurve.SOFT, jitter)
        val strong = dabs(StrokeCurve.STRONG, jitter)
        val softDev = soft.maxOf { kotlin.math.abs(it.second) }
        val strongDev = strong.filter { it.first in 15f..185f }.maxOf { kotlin.math.abs(it.second) }
        assertTrue("сильная $strongDev < мягкая $softDev", strongDev < softDev * 0.5f)
        // начало и конец штриха - точно в точках касания
        assertEquals(0f, strong.first().first, 1e-3f); assertEquals(3f, strong.first().second, 1e-3f)
        assertTrue(near(strong, 200f, 3f, 1.5f))
        assertTrue(strong.all { it.first.isFinite() && it.second.isFinite() })
    }

    @Test fun strongIsContinuousWithoutGaps() {
        val zig = listOf(0f to 0f, 40f to 30f, 80f to 0f, 120f to 30f, 160f to 0f)
        val d = dabs(StrokeCurve.STRONG, zig)
        d.zipWithNext().forEach { (a, b) -> assertTrue("разрыв ${a} -> ${b}", kotlin.math.hypot(b.first - a.first, b.second - a.second) < 2f) }
        assertFalse("B-сплайн срезает вершину", near(d, 40f, 30f, 1f))
    }

    @Test fun curveSettingSanitized() {
        assertEquals(StrokeCurve.DEFAULT, StrokeCurve.sanitize(7))
        assertEquals(StrokeCurve.DEFAULT, StrokeCurve.sanitize(-1))
        assertEquals(StrokeCurve.OFF, StrokeCurve.sanitize(0))
        val s = DabStroker(BrushParams()); s.curve = 99
        assertEquals("повреждённое значение - по умолчанию", StrokeCurve.DEFAULT, s.curve)
        // равномерный B-сплайн: вес точек в сумме 1
        assertEquals(5f, StrokeCurve.bspline(5f, 5f, 5f, 5f, 0.37f), 1e-5f)
    }

    // ---- мультиимпорт PNG/JPEG ----

    @Test fun classifyByMimeThenExtension() {
        assertEquals(ImageBatchImport.Format.PNG, ImageBatchImport.classify("image/png", "x.jpg"))
        assertEquals(ImageBatchImport.Format.JPEG, ImageBatchImport.classify("IMAGE/JPEG; charset=binary", null))
        assertEquals(ImageBatchImport.Format.JPEG, ImageBatchImport.classify(null, "Photo.JPEG"))
        assertEquals(ImageBatchImport.Format.PNG, ImageBatchImport.classify("application/octet-stream", "a.png"))
        assertEquals(ImageBatchImport.Format.UNSUPPORTED, ImageBatchImport.classify("image/bmp", "a.png"))
        assertEquals(ImageBatchImport.Format.UNSUPPORTED, ImageBatchImport.classify(null, "noext"))
        assertEquals(ImageBatchImport.Format.GIF, ImageBatchImport.classify(null, "anim.gif"))
    }

    @Test fun planKeepsOrderRejectsPerFileAndLimitsCount() {
        val files = listOf("image/png" to "a.png", "image/bmp" to "b.bmp", null to "c.jpg", "image/gif" to "d.gif", "image/jpeg" to "e.jpg", null to null)
        val plan = ImageBatchImport.plan(files, maxFiles = 2)
        assertEquals(listOf(0, 2), plan.accepted.map { it.index })
        assertEquals(listOf(1, 3, 4, 5), plan.rejected.map { it.index })
        assertEquals(ImageBatchImport.REASON_FORMAT, plan.rejected[0].reason)
        assertEquals(ImageBatchImport.REASON_GIF, plan.rejected[1].reason)
        assertEquals(ImageBatchImport.REASON_LIMIT, plan.rejected[2].reason)
        assertEquals("#6", plan.rejected[3].name)
    }

    @Test fun summaryAndErrorList() {
        val f = listOf(ImageBatchImport.Failure(3, "z.bmp", ImageBatchImport.REASON_FORMAT), ImageBatchImport.Failure(1, "y.png", ImageBatchImport.REASON_DECODE))
        val list = ImageBatchImport.failureList(f) { it.uppercase() }
        assertEquals("y.png: ${ImageBatchImport.REASON_DECODE.uppercase()}; z.bmp: ${ImageBatchImport.REASON_FORMAT.uppercase()}", list)
        assertEquals("Импортировано картинок: 3", ImageBatchImport.summary(3, 3, ""))
        assertEquals("Импортировано картинок: 2 из 4. Ошибки: $list", ImageBatchImport.summary(2, 4, list))
        assertEquals("Картинки не импортированы. Ошибки: $list", ImageBatchImport.summary(0, 2, list))
        assertNull(ImageBatchImport.summary(0, 0, ""))
        assertEquals(ImageBatchImport.REASON_MEMORY, ImageBatchImport.reasonOf(OutOfMemoryError()))
        assertEquals(ImageBatchImport.REASON_DECODE, ImageBatchImport.reasonOf(IllegalStateException("bad header")))
    }

    // ---- старые устройства ----

    @Test fun glesGateRequiresEs3ButNeverBlocksUnknown() {
        assertFalse("ES 2.0 - холст не запустится", DeviceSupport.glesSupported(0x00020000))
        assertTrue(DeviceSupport.glesSupported(0x00030000))
        assertTrue(DeviceSupport.glesSupported(0x00030002))
        assertTrue("версия неизвестна - не блокируем", DeviceSupport.glesSupported(0))
        assertEquals("3.2", DeviceSupport.glesLabel(0x00030002))
    }
}
