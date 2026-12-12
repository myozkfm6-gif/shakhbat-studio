package com.vibetoon

import com.vibetoon.domain.ui.LayerHandles
import com.vibetoon.domain.ui.LayerHandles.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.3.9: ручки рамки слоя - попадание, масштаб вокруг опорной точки, поворот со снапом. */
class LayerHandlesTest {
    private val box = floatArrayOf(100f, 100f, 300f, 100f, 300f, 200f, 100f, 200f)

    @Test fun nineHandlesForLargeBox() {
        val hs = LayerHandles.handles(box, 30f, 44f)
        assertEquals(4, hs.count { it.kind == Kind.CORNER })
        assertEquals(2, hs.count { it.kind == Kind.EDGE_X })
        assertEquals(2, hs.count { it.kind == Kind.EDGE_Y })
        val rot = hs.single { it.kind == Kind.ROTATE }
        assertEquals(200f, rot.x, 1e-3f)
        assertEquals(70f, rot.y, 1e-3f)   // над верхней стороной, наружу от центра
    }

    @Test fun shortEdgesHaveNoMidHandles() {
        val small = floatArrayOf(0f, 0f, 30f, 0f, 30f, 30f, 0f, 30f)
        val hs = LayerHandles.handles(small, 30f, 44f)
        assertTrue(hs.none { it.kind == Kind.EDGE_X || it.kind == Kind.EDGE_Y })
        assertTrue(LayerHandles.handles(FloatArray(8) { Float.NaN }, 30f, 44f).isEmpty())
    }

    @Test fun rotateHandleFollowsRotatedFrame() {
        // рамка повёрнута на 90° (верхняя сторона - справа): ручка поворота правее рамки
        val rotated = floatArrayOf(200f, 100f, 200f, 300f, 100f, 300f, 100f, 100f)
        val rot = LayerHandles.handles(rotated, 30f, 44f).single { it.kind == Kind.ROTATE }
        assertEquals(230f, rot.x, 1e-3f)
        assertEquals(200f, rot.y, 1e-3f)
    }

    @Test fun hitPicksNearestWithinRadius() {
        val hs = LayerHandles.handles(box, 30f, 44f)
        assertEquals(Kind.CORNER, LayerHandles.hit(hs, 104f, 97f, 24f)!!.kind)
        assertEquals(Kind.EDGE_X, LayerHandles.hit(hs, 302f, 150f, 24f)!!.kind)
        assertEquals(Kind.ROTATE, LayerHandles.hit(hs, 200f, 72f, 24f)!!.kind)
        assertNull(LayerHandles.hit(hs, 200f, 150f, 24f))
    }

    @Test fun cornerScalesUniformlyAroundPivot() {
        val h = LayerHandles.handles(box, 30f, 44f).first { it.kind == Kind.CORNER && it.index == 2 }
        val d = LayerHandles.begin(h, box, 200f, 150f, 300f, 200f)!!
        val t = LayerHandles.total(d, 400f, 250f, uniform = true)
        assertEquals(2f, t.sx, 1e-4f); assertEquals(2f, t.sy, 1e-4f); assertEquals(0f, t.rotDeg, 0f)
        val free = LayerHandles.total(d, 400f, 200f, uniform = false)
        assertEquals(2f, free.sx, 1e-4f); assertEquals(1f, free.sy, 1e-4f)
    }

    @Test fun edgeScalesOneAxisInLayerSpace() {
        // рамка повёрнута на 90°: «правая» сторона слоя (EDGE_X) на экране снизу, тянем вниз
        val rotated = floatArrayOf(200f, 100f, 200f, 300f, 100f, 300f, 100f, 100f)
        val h = LayerHandles.handles(rotated, 30f, 44f).first { it.kind == Kind.EDGE_X }
        val d = LayerHandles.begin(h, rotated, 150f, 200f, h.x, h.y)!!
        val t = LayerHandles.total(d, h.x, h.y + 100f, uniform = true)
        assertEquals(1f, t.sy, 0f)
        assertTrue(t.sx > 1.5f)
    }

    @Test fun ratioIsClampedAndStableNearPivot() {
        val h = LayerHandles.handles(box, 30f, 44f).first { it.kind == Kind.CORNER && it.index == 2 }
        val d = LayerHandles.begin(h, box, 200f, 150f, 300f, 200f)!!
        val t = LayerHandles.total(d, 200f, 150f, uniform = true)
        assertTrue(t.sx >= LayerHandles.MIN_RATIO)
        val near = LayerHandles.begin(h, box, 300f, 200f, 301f, 201f)!!   // опорная точка под пальцем
        assertEquals(1f, LayerHandles.total(near, 350f, 250f, uniform = true).sx, 0f)
    }

    @Test fun rotationWithSnap() {
        val h = LayerHandles.handles(box, 30f, 44f).single { it.kind == Kind.ROTATE }
        val d = LayerHandles.begin(h, box, 200f, 150f, 200f, 70f)!!
        assertEquals(90f, LayerHandles.total(d, 280f, 150f, uniform = true).rotDeg, 1e-3f)
        // 44° притягивается к 45°, 40° - нет
        val a44 = Math.toRadians(-90.0 + 44.0); val a40 = Math.toRadians(-90.0 + 40.0)
        assertEquals(45f, LayerHandles.total(d, 200f + 80f * Math.cos(a44).toFloat(), 150f + 80f * Math.sin(a44).toFloat(), true).rotDeg, 1e-3f)
        assertEquals(40f, LayerHandles.total(d, 200f + 80f * Math.cos(a40).toFloat(), 150f + 80f * Math.sin(a40).toFloat(), true).rotDeg, 1e-2f)
        assertEquals(-90f, LayerHandles.total(d, 120f, 150f, true).rotDeg, 1e-3f)
    }

    @Test fun stepsComposeToTotal() {
        var prev = LayerHandles.Total(1f, 1f, 0f)
        var sx = 1f; var rot = 0f
        for (t in listOf(LayerHandles.Total(1.2f, 1.2f, 10f), LayerHandles.Total(1.5f, 1.5f, 30f), LayerHandles.Total(0.8f, 0.8f, -5f))) {
            val s = LayerHandles.step(prev, t); sx *= s.sx; rot += s.rotDeg; prev = t
            assertEquals(t.sx, sx, 1e-5f); assertEquals(t.rotDeg, rot, 1e-5f)
        }
    }

    @Test fun degenerateFrameRejected() {
        val h = LayerHandles.Handle(Kind.CORNER, 0, 0f, 0f)
        assertNull(LayerHandles.begin(h, FloatArray(8), 0f, 0f, 0f, 0f))
        assertNotNull(LayerHandles.begin(h, box, 200f, 150f, 100f, 100f))
    }

    @Test fun labels() {
        assertEquals("120 %", LayerHandles.label(LayerHandles.Total(1.2f, 1.2f, 0f), Kind.CORNER))
        assertEquals("120 % × 80 %", LayerHandles.label(LayerHandles.Total(1.2f, 0.8f, 0f), Kind.CORNER))
        assertEquals("35°", LayerHandles.label(LayerHandles.Total(1f, 1f, 35.2f), Kind.ROTATE))
        assertEquals("↕ 50 %", LayerHandles.label(LayerHandles.Total(1f, 0.5f, 0f), Kind.EDGE_Y))
    }
}
