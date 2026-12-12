package com.vibetoon

import com.vibetoon.domain.paint.DrawingGuides
import com.vibetoon.domain.paint.DrawingGuides.Point
import com.vibetoon.domain.paint.DrawingGuides.Symmetry
import com.vibetoon.domain.paint.SymmetryMirror
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot

/**
 * 0.3.3: симметрия - повёрнутая ось X/Y, замок оси, радиальная до 12 лучей, сохранение g2 (g1 читается), и
 * «Отзеркалить существующий слой» на реальных пикселях (в том числе слой, сдвинутый и растянутый на холсте).
 */
class Release033SymmetryTest {
    private val base = DrawingGuides.State(symmetry = Symmetry.VERTICAL, symCenter = Point(50f, 50f))
    private fun near(a: Float, b: Float, eps: Float = 1e-3f) = assertEquals(a, b, eps)

    @Test fun rotatedAxisReflectsAcrossTiltedLine() {
        val s = base.copy(symAngle = (PI / 4).toFloat())   // ось X повёрнута на 45°: линия через (50,50) вдоль (sin, -cos)
        val img = DrawingGuides.mirrorImages(s, Point(60f, 50f))
        assertEquals(2, img.size)
        // точка на 10 вправо отражается на 10 вверх: середина отрезка на оси, отрезок перпендикулярен оси
        near(50f, img[1].x); near(40f, img[1].y)
        val m = Point((img[0].x + img[1].x) / 2f, (img[0].y + img[1].y) / 2f)
        val d = DrawingGuides.axisDir(s, false)
        val cross = (m.x - 50f) * d.y - (m.y - 50f) * d.x
        near(0f, cross)
        near(0f, (img[1].x - img[0].x) * d.x + (img[1].y - img[0].y) * d.y)
        near(hypot(10f, 0f), hypot(img[1].x - 50f, img[1].y - 50f))
        // угол 0 - прежний точный результат
        assertEquals(listOf(Point(10f, 20f), Point(90f, 20f)), DrawingGuides.mirrorImages(base, Point(10f, 20f)))
        // обе оси с поворотом: 4 разные точки, последняя - центральная симметрия
        val both = DrawingGuides.mirrorImages(s.copy(symmetry = Symmetry.BOTH), Point(70f, 55f))
        assertEquals(4, both.toSet().size)
        near(30f, both[3].x); near(45f, both[3].y)
    }

    @Test fun radialMaxTwelveAndRaysRotate() {
        assertEquals(12, DrawingGuides.MAX_RADIAL)
        val r = DrawingGuides.withRadial(base.copy(symmetry = Symmetry.RADIAL), 40)
        assertEquals(12, DrawingGuides.mirrorCount(r))
        assertEquals(12, DrawingGuides.mirrorImages(r, Point(60f, 50f)).size)
        val lines0 = DrawingGuides.symmetryLines(r, 100f, 100f)
        val lines1 = DrawingGuides.symmetryLines(r.copy(symAngle = 0.2f), 100f, 100f)
        assertEquals(12, lines0.size); assertEquals(12, lines1.size)
        assertFalse(abs(lines0[0][2] - lines1[0][2]) < 1e-3f && abs(lines0[0][3] - lines1[0][3]) < 1e-3f)
        assertEquals(2, DrawingGuides.mirrorCount(DrawingGuides.withRadial(r, 1)))
    }

    @Test fun lockFreezesAxis() {
        val locked = DrawingGuides.withLock(base, true)
        assertEquals(locked, DrawingGuides.moveHandle(locked, DrawingGuides.Handle.SYM_CENTER, Point(10f, 10f)))
        assertEquals(locked, DrawingGuides.moveHandle(locked, DrawingGuides.Handle.SYM_ROTATE, Point(80f, 10f)))
        assertEquals(locked, DrawingGuides.withAngle(locked, 1f))
        assertTrue(DrawingGuides.handles(locked, 30f).none { it.first == DrawingGuides.Handle.SYM_CENTER || it.first == DrawingGuides.Handle.SYM_ROTATE })
        assertNull(DrawingGuides.hit(locked, Point(50f, 50f), 10f, 30f))
        // замок не тянется и сам по себе ничего не меняет
        assertEquals(base, DrawingGuides.moveHandle(base, DrawingGuides.Handle.SYM_LOCK, Point(0f, 0f)))
        // без замка - центр двигается, ручка поворота есть
        val free = DrawingGuides.withLock(locked, false)
        assertEquals(Point(10f, 10f), DrawingGuides.moveHandle(free, DrawingGuides.Handle.SYM_CENTER, Point(10f, 10f)).symCenter)
        assertTrue(DrawingGuides.handles(free, 30f).any { it.first == DrawingGuides.Handle.SYM_ROTATE })
        // без радиуса - прежний список ручек (совместимость)
        assertTrue(DrawingGuides.handles(free).none { it.first == DrawingGuides.Handle.SYM_ROTATE })
    }

    @Test fun rotateHandleAndLockPointSitOnAxis() {
        val lp = DrawingGuides.lockPoint(base, 30f)!!
        near(50f, lp.x); near(20f, lp.y)                    // ось X: замок сверху
        val rp = DrawingGuides.rotatePoint(base, 30f)!!
        near(50f, rp.x); near(80f, rp.y)                    // ручка поворота снизу
        val h = base.copy(symmetry = Symmetry.HORIZONTAL)
        near(80f, DrawingGuides.lockPoint(h, 30f)!!.x)       // ось Y: замок справа
        assertNull(DrawingGuides.lockPoint(base.copy(symmetry = Symmetry.OFF), 30f))
        // тянем ручку поворота: ось поворачивается так, что ручка оказывается под пальцем
        val turned = DrawingGuides.moveHandle(base, DrawingGuides.Handle.SYM_ROTATE, Point(80f, 80f))
        near((-PI / 4).toFloat(), turned.symAngle)       // ручка снизу-справа: верх оси уходит влево
        val back = DrawingGuides.rotatePoint(turned, hypot(30f, 30f))!!
        near(80f, back.x, 1e-2f); near(80f, back.y, 1e-2f)
        val ht = DrawingGuides.moveHandle(h, DrawingGuides.Handle.SYM_ROTATE, Point(50f, 80f))   // ось Y: ручка слева -> вниз
        val hb = DrawingGuides.rotatePoint(ht, 30f)!!
        near(50f, hb.x, 1e-2f); near(80f, hb.y, 1e-2f)
        // слишком близко к центру - без изменений
        assertEquals(base, DrawingGuides.moveHandle(base, DrawingGuides.Handle.SYM_ROTATE, Point(51f, 51f)))
    }

    @Test fun angleSnapsAndWraps() {
        near((PI / 12).toFloat(), DrawingGuides.snapAngle((PI / 12 + 0.02).toFloat()))
        val free = (PI / 12 + 0.2).toFloat()
        near(free, DrawingGuides.snapAngle(free))
        near(0f, DrawingGuides.snapAngle(Float.NaN))
        val w = DrawingGuides.withAngle(base, (3 * PI).toFloat()).symAngle
        assertTrue(w > -PI.toFloat() - 1e-4f && w <= PI.toFloat() + 1e-4f)
        near(PI.toFloat(), abs(w), 1e-3f)
        assertEquals(base, DrawingGuides.withAngle(base, Float.POSITIVE_INFINITY))
    }

    @Test fun encodeG2RoundTripAndReadsG1() {
        val s = base.copy(symmetry = Symmetry.RADIAL, radial = 9, symAngle = 0.7f, symLocked = true)
        val text = DrawingGuides.encode(s, 1000, 800)
        assertTrue(text.startsWith("g2;"))
        val d = DrawingGuides.decode(text)!!
        assertEquals(s, d.state)
        // старая запись g1 (без поворота и замка)
        val g1 = text.replaceFirst("g2;", "g1;").split(';').dropLast(2).joinToString(";")
        val old = DrawingGuides.decode(g1)!!
        assertEquals(0f, old.state.symAngle, 0f); assertFalse(old.state.symLocked); assertEquals(9, old.state.radial)
        // повреждения
        assertNull(DrawingGuides.decode(text.replaceFirst("g2;", "g1;")))                    // лишние поля в g1
        assertNull(DrawingGuides.decode(text.split(';').dropLast(1).joinToString(";")))       // g2 без замка
        assertNull(DrawingGuides.decode(text.replace(";0.7;", ";NaN;")))
        assertNull(DrawingGuides.decode("g3;" + text.substringAfter(";")))
        // радиальная из старой записи с 16 лучами ограничивается 12
        val r16 = g1.split(';').toMutableList().also { it[5] = "16" }.joinToString(";")
        assertEquals(12, DrawingGuides.decode(r16)!!.state.radial)
    }

    // ---- отзеркалить существующий слой ----

    private fun layer(w: Int, h: Int, vararg px: Pair<Int, Int>): ByteArray {
        val b = ByteArray(8 + w * h * 4)
        for ((x, y) in px) { val i = 8 + (y * w + x) * 4; b[i] = 200.toByte(); b[i + 1] = 10; b[i + 2] = 20; b[i + 3] = 255.toByte() }
        return b
    }
    private fun alphaAt(r: SymmetryMirror.Result, x: Int, y: Int): Int {
        val lx = x - r.rect.x; val ly = y - r.rect.y
        if (lx < 0 || ly < 0 || lx >= r.rect.w || ly >= r.rect.h) return -1
        return r.after[(ly * r.rect.w + lx) * 4 + 3].toInt() and 0xFF
    }
    private val identityQuad = { w: Int, h: Int -> floatArrayOf(0f, 0f, w.toFloat(), 0f, w.toFloat(), h.toFloat(), 0f, h.toFloat()) }

    @Test fun mirrorVerticalDuplicatesAcrossAxis() {
        val w = 10; val h = 4
        val px = layer(w, h, 1 to 1, 2 to 2)
        val s = DrawingGuides.State(symmetry = Symmetry.VERTICAL, symCenter = Point(5f, 2f))
        val maps = SymmetryMirror.toTexture(SymmetryMirror.canvasMaps(s), identityQuad(w, h), w, h)!!
        val r = SymmetryMirror.apply(px, 8, w, h, maps)!!
        assertEquals(255, alphaAt(r, 8, 1))   // 1 -> 10 - 1 - 1 = 8
        assertEquals(255, alphaAt(r, 7, 2))
        // исходное на месте, before - снимок до
        assertEquals("исходный пиксель вне правки - не меняется", -1, alphaAt(r, 1, 1))
        val li = ((1 - r.rect.y) * r.rect.w + (8 - r.rect.x)) * 4 + 3
        assertEquals(0, r.before[li].toInt())
        assertEquals(200, r.after[li - 3].toInt() and 0xFF)
        // прямоугольник правки в пределах слоя
        assertTrue(r.rect.x >= 0 && r.rect.y >= 0 && r.rect.x + r.rect.w <= w && r.rect.y + r.rect.h <= h)
    }

    @Test fun mirrorKeepsOriginalOnTopAndHandlesEmptyAndOutside() {
        val w = 8; val h = 8
        // пиксель на оси отражается сам в себя - ничего не меняется
        val onAxis = layer(w, h, 4 to 3)
        val s = DrawingGuides.State(symmetry = Symmetry.VERTICAL, symCenter = Point(4.5f, 4f))
        val maps = SymmetryMirror.toTexture(SymmetryMirror.canvasMaps(s), identityQuad(w, h), w, h)!!
        assertNull(SymmetryMirror.apply(onAxis, 8, w, h, maps))
        // пустой слой
        assertNull(SymmetryMirror.apply(ByteArray(8 + w * h * 4), 8, w, h, maps))
        // ось далеко за слоем - копия вне текстуры
        val far = DrawingGuides.State(symmetry = Symmetry.VERTICAL, symCenter = Point(500f, 4f))
        val farMaps = SymmetryMirror.toTexture(SymmetryMirror.canvasMaps(far), identityQuad(w, h), w, h)!!
        assertNull(SymmetryMirror.apply(layer(w, h, 1 to 1), 8, w, h, farMaps))
        // симметрия выключена / слой вырожден / мало данных
        assertTrue(SymmetryMirror.canvasMaps(s.copy(symmetry = Symmetry.OFF)).isEmpty())
        assertNull(SymmetryMirror.toTexture(SymmetryMirror.canvasMaps(s), FloatArray(8), w, h))
        assertNull(SymmetryMirror.apply(ByteArray(10), 8, w, h, maps))
        // непрозрачный исходный пиксель не перекрывается копией
        val two = layer(w, h, 1 to 1, 6 to 1)
        val s2 = DrawingGuides.State(symmetry = Symmetry.VERTICAL, symCenter = Point(4f, 4f))
        val m2 = SymmetryMirror.toTexture(SymmetryMirror.canvasMaps(s2), identityQuad(w, h), w, h)!!
        assertNull("копии совпали с исходными - изменений нет", SymmetryMirror.apply(two, 8, w, h, m2))
    }

    @Test fun mirrorRadialAndBothCounts() {
        val w = 21; val h = 21
        val px = layer(w, h, 15 to 10)
        val radial = DrawingGuides.State(symmetry = Symmetry.RADIAL, symCenter = Point(10.5f, 10.5f), radial = 4)
        val m = SymmetryMirror.toTexture(SymmetryMirror.canvasMaps(radial), identityQuad(w, h), w, h)!!
        assertEquals(3, m.size)
        val r = SymmetryMirror.apply(px, 8, w, h, m)!!
        assertEquals(255, alphaAt(r, 10, 15)); assertEquals(255, alphaAt(r, 5, 10)); assertEquals(255, alphaAt(r, 10, 5))
        var count = 0
        for (y in 0 until r.rect.h) for (x in 0 until r.rect.w) if (r.after[(y * r.rect.w + x) * 4 + 3].toInt() != 0) count++
        assertEquals(3, count)   // прямоугольник правки - только копии (исходный пиксель в нём не лежит и не меняется)
        val both = radial.copy(symmetry = Symmetry.BOTH)
        assertEquals(3, SymmetryMirror.canvasMaps(both).size)
    }

    @Test fun mirrorFollowsLayerPlacedOnCanvas() {
        // слой 10x4 лежит на холсте со сдвигом (100, 50) и растянут вдвое по X: ось холста x = 110 - середина слоя
        val w = 10; val h = 4
        val quad = floatArrayOf(100f, 50f, 120f, 50f, 120f, 54f, 100f, 54f)
        val s = DrawingGuides.State(symmetry = Symmetry.VERTICAL, symCenter = Point(110f, 0f))
        val maps = SymmetryMirror.toTexture(SymmetryMirror.canvasMaps(s), quad, w, h)!!
        val r = SymmetryMirror.apply(layer(w, h, 1 to 2), 8, w, h, maps)!!
        assertEquals(255, alphaAt(r, 8, 2))
        // поворот оси на 90° у оси X = горизонтальная линия через y = 52 (середина слоя по высоте)
        val turned = s.copy(symCenter = Point(110f, 52f), symAngle = (PI / 2).toFloat())
        val tm = SymmetryMirror.toTexture(SymmetryMirror.canvasMaps(turned), quad, w, h)!!
        val tr = SymmetryMirror.apply(layer(w, h, 3 to 0), 8, w, h, tm)!!
        assertEquals(255, alphaAt(tr, 3, 3))
    }

    @Test fun affineInverseAndCompose() {
        val a = SymmetryMirror.Affine(2f, 0.5f, -1f, 3f, 4f, -2f)
        val inv = a.inverse()!!
        val id = a.compose(inv)
        assertArrayEquals(floatArrayOf(1f, 0f, 0f, 1f, 0f, 0f), floatArrayOf(id.a, id.b, id.c, id.d, id.tx, id.ty), 1e-4f)
        assertNull(SymmetryMirror.Affine(1f, 2f, 2f, 4f, 0f, 0f).inverse())
        assertNotNull(SymmetryMirror.contentBounds(layer(3, 3, 1 to 1), 8, 3, 3))
        assertArrayEquals(intArrayOf(1, 1, 2, 2), SymmetryMirror.contentBounds(layer(3, 3, 1 to 1), 8, 3, 3))
        assertNull(SymmetryMirror.contentBounds(ByteArray(8 + 36), 8, 3, 3))
    }
}
