package com.vibetoon

import com.vibetoon.domain.raster.DeformBrush
import com.vibetoon.domain.raster.IRect
import com.vibetoon.domain.raster.SelectionAutoFrame
import com.vibetoon.domain.raster.SelectionClip
import com.vibetoon.domain.raster.SelectionRotateKnob
import com.vibetoon.domain.raster.TransformBox
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/**
 * 0.8.2: после проверки 0.8.1 на планшете - явная ручка поворота рамки выделения (кружок на ножке, крупная зона касания,
 * прилипание к 15°, подпись угла, один шаг Undo рамки на протяжку) и плавные кисти деформации: быстрый шаг (спад без
 * hypot, поле через узел у большой кисти), «Толкание» с накоплением хода и силой-долей хода пера, показ участка плотно
 * в буфер выгрузки раз в кадр без пересборки mip-уровней (LivePatchPolicy), выделение - смешением на месте.
 */
class Release082DeformRotateTest {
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

    private val off = 8
    private fun noise(w: Int, h: Int, seed: Int): ByteArray {
        val r = Random(seed)
        val b = ByteArray(off + w * h * 4)
        for (i in 0 until w * h) {
            val a = r.nextInt(256)
            val o = off + i * 4
            b[o] = r.nextInt(a + 1).toByte(); b[o + 1] = r.nextInt(a + 1).toByte(); b[o + 2] = r.nextInt(a + 1).toByte(); b[o + 3] = a.toByte()
        }
        return b
    }
    private fun lines(w: Int, h: Int, cols: Set<Int>): ByteArray {
        val b = ByteArray(off + w * h * 4)
        for (y in 0 until h) for (x in cols) { val o = off + (y * w + x) * 4; b[o] = 200.toByte(); b[o + 1] = 40; b[o + 2] = 10; b[o + 3] = -1 }
        return b
    }
    private fun alpha(b: ByteArray, w: Int, x: Int, y: Int) = b[off + (y * w + x) * 4 + 3].toInt() and 0xFF
    private fun centroid(b: ByteArray, w: Int, y: Int, x0: Int, x1: Int): Double {
        var m = 0.0; var sx = 0.0
        for (x in x0..x1) { val a = alpha(b, w, x, y).toDouble(); m += a; sx += a * (x + 0.5) }
        return if (m == 0.0) Double.NaN else sx / m
    }
    private fun full(s: DeformBrush.Session, src: ByteArray): ByteArray { val o = src.copyOf(); s.render(o, off, IRect(0, 0, s.w, s.h)); return o }

    // ---- DeformBrush: быстрый спад, запас копии поля, «Толкание» ----

    @Test fun falloffSqEqualsFalloff() {
        var t = 0f
        while (t < 1f) {
            assertEquals("t=$t", DeformBrush.falloff(kotlin.math.sqrt(t), 1f), DeformBrush.falloffSq(t), 1e-6f)
            t += 0.0137f
        }
        assertEquals(1f, DeformBrush.falloffSq(0f), 0f)
        assertEquals(0f, DeformBrush.falloffSq(1f), 0f)
        assertEquals(0f, DeformBrush.falloffSq(2f), 0f)
        assertEquals(0f, DeformBrush.falloffSq(-0.1f), 0f)
        assertEquals(0f, DeformBrush.falloffSq(Float.NaN), 0f)
    }

    @Test fun maxShiftBoundsEveryStep() {
        val out = FloatArray(2)
        for (m in DeformBrush.Mode.entries) for (r in floatArrayOf(5f, 30f, 120f)) {
            val k = 0.8f; val dx = 3f; val dy = -4f
            val lim = DeformBrush.maxShift(m, r, k, dx, dy)
            var worst = 0.0
            var y = -r
            while (y <= r) { var x = -r; while (x <= r) {
                if (DeformBrush.step(m, x, y, 0f, 0f, r, k, dx, dy, out)) worst = maxOf(worst, Math.hypot(out[0].toDouble(), out[1].toDouble()))
                x += r / 25f }; y += r / 25f }
            assertTrue("$m r=$r: $worst > $lim", worst <= lim + 1e-4)
        }
    }

    @Test fun pushStepsAndFraction() {
        assertEquals(10f, DeformBrush.pushMinStep(100f), 1e-6f)
        assertEquals(25f, DeformBrush.pushMaxStep(100f), 1e-6f)
        assertEquals(1f, DeformBrush.pushMinStep(2f), 0f)
        assertEquals(1f, DeformBrush.pushMaxStep(2f), 0f)
        assertEquals(1f, DeformBrush.pushFraction(1f, 1f), 1e-6f)          // полная сила - рисунок едет ровно за пером
        assertEquals(0.5f, DeformBrush.pushFraction(0.25f, 1f), 1e-6f)
        assertTrue(DeformBrush.pushFraction(0.5f, 0.3f) > DeformBrush.strength(0.5f, 0.3f))   // лёгкий нажим не гасит
        assertEquals(0f, DeformBrush.pushFraction(0f, 1f), 0f)
    }

    @Test fun cellGrowsWithRadiusOnly() {
        assertEquals(1, DeformBrush.cellFor(2f))
        assertEquals(1, DeformBrush.cellFor(95f))
        assertEquals(2, DeformBrush.cellFor(96f))
        assertEquals(2, DeformBrush.cellFor(191f))
        assertEquals(4, DeformBrush.cellFor(192f))
        assertEquals(DeformBrush.MAX_CELL, DeformBrush.cellFor(DeformBrush.MAX_RADIUS))
        assertEquals(1, DeformBrush.cellFor(Float.NaN))
    }

    // ---- Stroke: точки пера -> шаги кисти ----

    private class Rec : DeformBrush.Dab {
        val xs = ArrayList<Float>(); val ys = ArrayList<Float>(); val ks = ArrayList<Float>(); val dxs = ArrayList<Float>(); val dys = ArrayList<Float>()
        override fun at(x: Float, y: Float, k: Float, dirX: Float, dirY: Float) { xs += x; ys += y; ks += k; dxs += dirX; dys += dirY }
    }

    @Test fun pushAccumulatesSmallMovesAndFlushesOnRelease() {
        val st = DeformBrush.Stroke(DeformBrush.Mode.PUSH, 40f, 1f)   // минимальный шаг 4 px, длинный - 10 px
        val rec = Rec()
        st.add(100f, 100f, 1f, rec)
        assertEquals(0, rec.xs.size)   // касание без хода - толкать нечего
        // перо 240 Гц по 0,5 px: шаг кисти не на каждое событие, а раз в 4 px
        for (i in 1..7) st.add(100f + i * 0.5f, 100f, 1f, rec)
        assertEquals(0, rec.xs.size)
        st.add(104f, 100f, 1f, rec)
        assertEquals(1, rec.xs.size)
        assertEquals(104f, rec.xs[0], 1e-4f)
        // длинный рывок режется на шаги не длиннее четверти радиуса
        st.add(134f, 100f, 1f, rec)
        assertEquals(4, rec.xs.size)
        for (i in 1 until rec.xs.size) assertTrue(rec.dxs[i] <= 10f + 1e-4f)
        // хвост короче минимального шага доводится при отпускании - путь до точки, где отпущено перо
        st.add(136.5f, 101f, 1f, rec)
        val before = rec.xs.size
        st.finish(rec)
        assertEquals(before + 1, rec.xs.size)
        assertEquals(136.5f, rec.xs.last(), 1e-4f)
        assertEquals(101f, rec.ys.last(), 1e-4f)
        assertEquals(36.5f, rec.dxs.sum(), 1e-3f)   // сумма шагов = весь ход пера, без потерь и рывков
        assertEquals(1f, rec.dys.sum(), 1e-3f)
        assertTrue(rec.ks.all { kotlin.math.abs(it - 1f) < 1e-6f })
    }

    @Test fun pinchSpacingDoesNotDependOnEventRate() {
        fun run(step: Float): Rec {
            val st = DeformBrush.Stroke(DeformBrush.Mode.PINCH, 25f, 0.6f)   // шаг вдоль мазка 5 px
            val rec = Rec()
            var x = 0f
            while (x <= 100f + 1e-3f) { st.add(x, 0f, 1f, rec); x += step }
            st.finish(rec)
            return rec
        }
        val dense = run(0.5f); val sparse = run(10f)
        assertEquals(21, dense.xs.size)     // касание + каждые 5 px
        assertEquals(dense.xs.size, sparse.xs.size)
        for (i in dense.xs.indices) assertEquals(dense.xs[i], sparse.xs[i], 1e-3f)
        assertTrue(dense.ks.all { kotlin.math.abs(it - 0.6f) < 1e-6f })
        assertTrue(dense.dxs.all { it == 0f })
    }

    @Test fun pushMovesContentWithThePen() {
        val w = 96; val h = 64
        val src = lines(w, h, setOf(30, 31))
        val s = DeformBrush.Session(src, off, w, h)
        val st = DeformBrush.Stroke(DeformBrush.Mode.PUSH, 20f, 1f)
        val dab = DeformBrush.Dab { x, y, k, dx, dy -> s.dab(DeformBrush.Mode.PUSH, x, y, 20f, k, dx, dy) }
        var x = 31f
        while (x <= 43f) { st.add(x, 32f, 1f, dab); x += 0.25f }
        st.finish(dab)
        val out = full(s, src)
        // центр кисти прошёл 12 px - линия под ним уехала почти на весь ход (сила = доля хода пера)
        assertTrue("центр: ${centroid(out, w, 32, 20, 70)}", centroid(out, w, 32, 20, 70) > 40.0)
        assertEquals(31.0, centroid(out, w, 2, 0, w - 1), 1e-9)   // вне круга кисти - на месте
    }

    // ---- поле через узел, показ участка плотно, выделение на месте ----

    @Test fun coarseFieldStaysCloseToFineField() {
        val w = 512; val h = 512
        val src = noise(w, h, 3)
        for (m in listOf(DeformBrush.Mode.PINCH, DeformBrush.Mode.TWIRL, DeformBrush.Mode.EXPAND)) {
            val fine = DeformBrush.Session(src, off, w, h, 1); val coarse = DeformBrush.Session(src, off, w, h, DeformBrush.cellFor(200f))
            assertEquals(4, coarse.cell)
            for (i in 0 until 20) {
                val cx = 180f + i * 8f; val cy = 250f + i * 2f
                val a = fine.dab(m, cx, cy, 200f, 0.7f); val b = coarse.dab(m, cx, cy, 200f, 0.7f)
                assertNotNull(a); assertNotNull(b)
                // участок грубого поля накрывает участок точного (ничего не остаётся непоказанным)
                assertTrue(b!!.x <= a!!.x && b.y <= a.y && b.x + b.w >= a.x + a.w - 1 && b.y + b.h >= a.y + a.h - 1)
            }
            val p = FloatArray(2); val q = FloatArray(2)
            var worst = 0f; var biggest = 0f
            for (y in 0 until h step 5) for (x in 0 until w step 5) {
                fine.shiftAt(x, y, p); coarse.shiftAt(x, y, q)
                worst = maxOf(worst, kotlin.math.abs(p[0] - q[0]), kotlin.math.abs(p[1] - q[1]))
                biggest = maxOf(biggest, kotlin.math.abs(p[0]), kotlin.math.abs(p[1]))
            }
            // 20 сильных шагов r = 200 сдвигают рисунок на десятки px; узел 4 px расходится с попиксельным меньше 1 px
            assertTrue("$m: поле разошлось на $worst px из $biggest", worst < 1f && worst < biggest * 0.03f)
            assertTrue(biggest > 20f)
            assertTrue(coarse.tileCount < fine.tileCount)   // и памяти меньше
        }
    }

    @Test fun renderToEqualsRenderForEveryCell() {
        val w = 150; val h = 120
        val src = noise(w, h, 7)
        for (cell in intArrayOf(1, 2, 4)) {
            val s = DeformBrush.Session(src, off, w, h, cell)
            s.dab(DeformBrush.Mode.PINCH, 60f, 60f, 30f, 1f)
            s.dab(DeformBrush.Mode.TWIRL, 90f, 50f, 25f, 1f)
            s.dab(DeformBrush.Mode.PUSH, 40f, 80f, 20f, 1f, 5f, 2f)
            val all = full(s, src)
            for (rc in listOf(IRect(0, 0, w, h), IRect(17, 23, 61, 40), IRect(149, 119, 1, 1), IRect(0, 50, w, 1))) {
                val packed = ByteArray(rc.w * rc.h * 4 + 13)   // буфер больше участка (переиспользуемый) - хвост не трогается
                assertTrue(s.renderTo(packed, rc))
                for (yy in 0 until rc.h) for (xx in 0 until rc.w * 4)
                    assertEquals("cell=$cell", all[off + ((rc.y + yy) * w + rc.x) * 4 + xx], packed[yy * rc.w * 4 + xx])
                for (i in rc.w * rc.h * 4 until packed.size) assertEquals(0.toByte(), packed[i])
            }
            assertFalse(s.renderTo(ByteArray(100 * 100 * 4), IRect(-1, 0, 10, 10)))   // вне слоя
            assertFalse(s.renderTo(ByteArray(10 * 10 * 4), IRect(140, 0, 11, 10)))
            assertFalse(s.renderTo(ByteArray(10), IRect(0, 0, 10, 10)))                // буфер мал
        }
    }

    @Test fun blendInPlaceEqualsSelectionClipBlend() {
        val w = 70; val h = 50
        val orig = noise(w, h, 11)
        val r = Random(5)
        val cov = ByteArray(w * h) { when (r.nextInt(4)) { 0 -> 0; 1 -> -1; else -> r.nextInt(256).toByte() } }
        val rc = IRect(9, 7, 33, 21)
        val after = ByteArray(rc.w * rc.h * 4).also { r.nextBytes(it) }
        val before = ByteArray(rc.w * rc.h * 4)
        for (yy in 0 until rc.h) System.arraycopy(orig, off + ((rc.y + yy) * w + rc.x) * 4, before, yy * rc.w * 4, rc.w * 4)
        val expect = SelectionClip.blend(before, after, rc, cov, w)
        val inPlace = after.copyOf()
        DeformBrush.blendInPlace(inPlace, rc, orig, off, w, cov)
        assertArrayEquals(expect, inPlace)
    }

    @Test fun defaultSessionKeepsPixelExactField() {
        // шаг 1 (по умолчанию, кисть r < 96) - поле в каждом пикселе: показ сплошной заливки остаётся сплошным
        val w = 80; val h = 80
        val solid = ByteArray(off + w * h * 4).also { for (i in 0 until w * h) { val o = off + i * 4; it[o] = 200.toByte(); it[o + 1] = 40; it[o + 2] = 10; it[o + 3] = -1 } }
        val s = DeformBrush.Session(solid, off, w, h)
        assertEquals(1, s.cell)
        repeat(40) { s.dab(DeformBrush.Mode.TWIRL, 40f, 40f, 15f, 1f) }
        val out = full(s, solid)
        assertEquals(255, alpha(out, w, 40, 40))
        assertEquals(200, out[off + (40 * w + 40) * 4].toInt() and 0xFF)
    }

    // ---- ручка поворота рамки ----

    private fun rect(x0: Float, y0: Float, x1: Float, y1: Float) = floatArrayOf(x0, y0, x1, y0, x1, y1, x0, y1, (x0 + x1) / 2, (y0 + y1) / 2)

    @Test fun knobSitsAboveTopEdgeAndFollowsRotation() {
        val k = SelectionRotateKnob.place(rect(100f, 200f, 300f, 400f), 40f, 1000f, 1000f, 20f)
        assertNotNull(k)
        assertArrayEquals(floatArrayOf(200f, 200f, 200f, 160f, 0f), k, 1e-4f)
        // рамка повёрнута на 90° по часовой: верхняя сторона рамки смотрит вправо - ножка тоже
        val rot = floatArrayOf(300f, 200f, 300f, 400f, 100f, 400f, 100f, 200f)
        val kr = SelectionRotateKnob.place(rot, 40f, 1000f, 1000f, 20f)!!
        assertEquals(340f, kr[2], 1e-4f); assertEquals(300f, kr[3], 1e-4f)
        // отражённая рамка (углы против часовой) - кнопка всё равно снаружи
        val mirrored = floatArrayOf(300f, 200f, 100f, 200f, 100f, 400f, 300f, 400f)
        val km = SelectionRotateKnob.place(mirrored, 40f, 1000f, 1000f, 20f)!!
        assertEquals(160f, km[3], 1e-4f)
        val box = TransformBox.Box(IRect(100, 200, 200, 200), listOf(TransformBox.P(100.0, 200.0), TransformBox.P(300.0, 200.0), TransformBox.P(300.0, 400.0), TransformBox.P(100.0, 400.0)), TransformBox.P(200.0, 300.0))
        assertFalse(TransformBox.inside(box, TransformBox.P(k!![2].toDouble(), k[3].toDouble())))
    }

    @Test fun knobMovesToVisibleSideNearScreenEdge() {
        val top = SelectionRotateKnob.place(rect(100f, 10f, 300f, 200f), 40f, 1000f, 1000f, 20f)!!
        assertEquals(2f, top[4], 0f)                 // над верхом не помещается - у нижней стороны
        assertEquals(240f, top[3], 1e-4f)
        val tall = SelectionRotateKnob.place(rect(10f, 10f, 300f, 990f), 40f, 1000f, 1000f, 20f)!!
        assertEquals(1f, tall[4], 0f)                // ни верх, ни низ, ни лево - справа
        val huge = SelectionRotateKnob.place(rect(-50f, -50f, 1050f, 1050f), 40f, 1000f, 1000f, 20f)!!
        assertEquals(0f, huge[4], 0f)                // нигде не видно - как обычно, над верхом
        assertNull(SelectionRotateKnob.place(floatArrayOf(5f, 5f, 5f, 5f, 5f, 5f, 5f, 5f), 40f, 1000f, 1000f, 20f))
        assertNull(SelectionRotateKnob.place(null, 40f, 1000f, 1000f, 20f))
        assertNull(SelectionRotateKnob.place(FloatArray(8) { Float.NaN }, 40f, 1000f, 1000f, 20f))
    }

    @Test fun knobHitIsLargeButYieldsToCloserHandles() {
        val q = rect(100f, 200f, 300f, 400f)
        val k = SelectionRotateKnob.place(q, 40f, 1000f, 1000f, 20f)
        assertTrue(SelectionRotateKnob.hit(k, q, 200f, 160f, 30f))
        assertTrue(SelectionRotateKnob.hit(k, q, 222f, 150f, 30f))     // мимо центра кнопки - всё равно она
        assertFalse(SelectionRotateKnob.hit(k, q, 200f, 125f, 30f))     // дальше зоны
        assertFalse(SelectionRotateKnob.hit(k, q, 200f, 195f, 30f))     // у середины стороны - ручка стороны
        // маленькая рамка: угол ближе кнопки - угол остаётся своим
        val small = rect(100f, 200f, 120f, 220f)
        val ks = SelectionRotateKnob.place(small, 40f, 1000f, 1000f, 20f)
        assertFalse(SelectionRotateKnob.hit(ks, small, 104f, 185f, 30f))
        assertTrue(SelectionRotateKnob.hit(ks, small, 110f, 165f, 30f))
        assertFalse(SelectionRotateKnob.hit(null, q, 200f, 160f, 30f))
    }

    private fun box100() = TransformBox.initial(IRect(0, 0, 100, 100))

    @Test fun rotationIsSmoothWithSnapToFifteenDegrees() {
        val b = box100()
        val pv = b.pivot
        fun at(deg: Double) = TransformBox.P(pv.x + 60 * Math.cos(Math.toRadians(deg - 90)), pv.y + 60 * Math.sin(Math.toRadians(deg - 90)))
        val from = at(0.0)
        assertEquals(44.0 + 1.0, SelectionRotateKnob.angleDeg(SelectionRotateKnob.rotate(b, from, at(44.0))), 1e-6)   // прилипло к 45°
        assertEquals(40.0, SelectionRotateKnob.angleDeg(SelectionRotateKnob.rotate(b, from, at(40.0))), 1e-6)         // между - плавно
        assertEquals(3.0, SelectionRotateKnob.angleDeg(SelectionRotateKnob.rotate(b, from, at(3.0))), 1e-6)
        assertEquals(0.0, SelectionRotateKnob.angleDeg(SelectionRotateKnob.rotate(b, from, at(1.5))), 1e-6)
        assertEquals(-90.0, SelectionRotateKnob.angleDeg(SelectionRotateKnob.rotate(b, from, at(-91.0))), 1e-6)
        // переход через ±180° без скачка
        assertEquals(170.0, SelectionRotateKnob.angleDeg(SelectionRotateKnob.rotate(b, from, at(170.0))), 1e-6)
        assertEquals(-170.0, SelectionRotateKnob.angleDeg(SelectionRotateKnob.rotate(b, from, at(190.0))), 1e-6)
        // форма и опора не меняются, рамка годна
        val r = SelectionRotateKnob.rotate(b, from, at(33.0))
        for (i in 0..3) {
            val a = r.corners[i]; val c = r.corners[(i + 1) % 4]
            assertEquals(100.0, Math.hypot(c.x - a.x, c.y - a.y), 1e-6)
        }
        assertEquals(pv, r.pivot)
        assertTrue(TransformBox.valid(r))
        // касание в самой опоре - угол не определён, рамка как была
        assertEquals(b, SelectionRotateKnob.rotate(b, pv, at(30.0)))
    }

    @Test fun rotateLabelAndOneUndoStepPerDrag() {
        val b = box100()
        assertEquals("0°", SelectionRotateKnob.label(b))
        assertEquals("45°", SelectionRotateKnob.label(TransformBox.rotate(b, Math.toRadians(45.0))))
        assertEquals("-12.5°", SelectionRotateKnob.label(TransformBox.rotate(b, Math.toRadians(-12.5))))
        // протяжка пересчитывается от рамки на начало жеста: 30 движений - одна запись в Undo рамки
        val hist = SelectionAutoFrame.History<TransformBox.Box>()
        val start = b
        var cur = b
        val pv = b.pivot
        val from = TransformBox.P(pv.x, pv.y - 60)
        for (i in 1..30) cur = SelectionRotateKnob.rotate(start, from, TransformBox.P(pv.x + i * 2.0, pv.y - 60))
        if (cur != start) hist.push(start)
        assertEquals(start, hist.undo(cur))
        assertEquals(cur, hist.redo(start))
        assertNull(hist.redo(cur))
    }

    // ---- подключение ----

    @Test fun rotateKnobWiring() {
        val down = body(vm, "private fun selDown(")
        assertTrue(down.contains("rotateKnobHit(_selTransform.value, sx, sy)"))
        assertTrue(down.contains("if (!knob && com.vibetoon.domain.raster.SelectionAutoFrame.releasesOnTouch("))   // кнопка не закрывает авто-рамку
        assertTrue(body(vm, "private fun selBoxMove(").contains("SelectionRotateKnob.rotate(start, from, to)"))
        assertTrue(vm.contains("7 -> { selBoxEdited(selBoxStart); selBoxStart = null; selBoxHandle = null; endKnobDrag() }"))   // один шаг Undo рамки
        assertTrue(body(vm, "private fun vecBoxDown(").contains("rotateKnobHit(_vecTransform.value, sx, sy)"))
        assertTrue(body(vm, "fun cancelSelectionTransform(").contains("endKnobDrag()"))
        val screen = kt("ui/MainScreen.kt")
        val layer = body(screen, "private fun SelectionTransformLayer(")
        assertTrue(layer.contains("vm.rotateKnob(p)") && layer.contains("SelectionRotateKnob.DRAW_DP") && layer.contains("selRotateLabel"))
    }

    @Test fun deformWiringIsFramePacedWithoutMips() {
        val down = body(vm, "private fun deformDown(")
        assertTrue(down.contains("DeformBrush.Stroke(dp.mode, r, dp.strength)"))
        assertTrue(down.contains("DeformBrush.cellFor(r)"))
        assertTrue(down.contains("stroke.finish(onDab)"))
        assertTrue(down.contains("view.livePatchBegin(id)") && down.contains("view.livePatch(id, p.x, p.y, p.w, p.h, shownBuf)"))
        assertTrue(down.contains("inFlight.compareAndSet(false, true)") && down.contains("ch.trySend(DEFORM_TICK)"))
        assertTrue(down.contains("DeformBrush.blendInPlace(") && down.contains("session.renderTo("))
        assertFalse(down.contains("lastPush"))          // без таймера 30 Гц
        assertFalse(down.contains("lp.bytes.copyOf()")) // без копии всего слоя в начале мазка
        assertFalse(down.contains("session.render(lp.bytes"))
        assertEquals(1, Regex("commitRaster\\(").findAll(down).count())
        assertTrue(down.contains("livePatchEnd(id, !writes)") && down.contains("livePatchEnd(id, true)"))
        val paint = src("cpp/render/Paint.cpp")
        assertTrue(paint.contains("bool Renderer::livePatch(") && paint.contains("livepatch::mipsAfterLivePatch()"))
        assertTrue(paint.contains("void Renderer::livePatchEnd(int layerId, bool rebuild)"))
        assertTrue(src("cpp/render/Renderer.cpp").contains("liveLayer_ = -1; liveTex_ = 0;"))
        assertTrue(src("cpp/jni/RenderBridge.cpp").contains("Java_com_vibetoon_nativebridge_RenderNative_livePatch("))
        assertTrue(kt("nativebridge/RenderNative.kt").contains("external fun livePatch(renderer: Long"))
        val ci = file("../.github/workflows/android-build.yml").readText()
        assertTrue(ci.contains("app/src/test/cpp/LivePatchPolicyTest.cpp"))
        assertTrue(ci.contains("UploadBufferPolicyTest LivePatchPolicyTest PackPolicyTest"))   // и в 32-битном прогоне
    }

    @Test fun translationsAndDocs() {
        val res = { p: String -> src("res/$p/strings.xml") }
        assertTrue(res("values").contains("кружок над рамкой - поворот"))
        assertTrue(res("values-en").contains("the circle above the frame rotates"))
        assertTrue(res("values-zh-rCN").contains("拖动框上方的圆圈旋转"))
        assertTrue(res("values-ja").contains("枠の上の丸で回転"))
        val gradle = file("build.gradle.kts").readText()
        assertTrue(Regex("versionCode = (8[2-9]|9\\d|\\d{3,})").containsMatchIn(gradle))   // 0.8.3: 0.8.2 или новее
        val log = file("../docs/CHANGELOG_RU.md").readText()
        assertTrue(log.contains("## 0.8.2") && log.contains("0.6.1–0.8.2"))
        assertTrue(file("../docs/RELEASE_NOTES_RU.md").readText().contains("Ручка поворота"))
        val guide = file("../docs/testing/TESTING_GUIDE_RU.md").readText()
        assertTrue(guide.contains("## 136.") && guide.contains("Release082DeformRotateTest"))
        assertTrue(file("../docs/SPRINT_SETTINGS_RU.md").readText().contains("#### 0.8.2"))
        assertTrue(file("../docs/OPTIMIZATION_SUMMARY_RU.md").readText().contains("0.8.2"))
    }
}
