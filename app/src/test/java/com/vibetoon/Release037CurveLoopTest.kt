package com.vibetoon

import com.vibetoon.domain.anim.AnimationTrack
import com.vibetoon.domain.anim.Curve
import com.vibetoon.domain.anim.CurveClipboard
import com.vibetoon.domain.anim.CurveLoop
import com.vibetoon.domain.anim.CurveProc
import com.vibetoon.domain.anim.CurveView
import com.vibetoon.domain.anim.Keyframe
import com.vibetoon.domain.anim.UserCurves
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import com.vibetoon.domain.project.TimeEase
import com.vibetoon.domain.project.TimeKey
import com.vibetoon.domain.project.TimelineItemOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** 0.3.7: зацикленные кривые твиннинга (CurveLoop) и окно графика без тряски (CurveView.snapped / settle). */
class Release037CurveLoopTest {
    private fun loop(m: CurveLoop.Mode, n: Int, base: Curve = Curve.LINEAR) = base.looped(CurveLoop(m, n))
    private fun kt(rel: String) = File("src/main/java/com/vibetoon/$rel").readText()

    // ---- формат и разбор ----

    @Test fun loopSurvivesListRoundTripForNodesAndPhysics() {
        val a = loop(CurveLoop.Mode.PING_PONG, 3, Curve.bezier(0.34f, 1.56f, 0.64f, 1f))
        val list = a.toList()
        assertEquals(listOf(-2f, 2f, 3f), list.take(3))
        val back = Curve.parse(list)!!
        assertEquals(CurveLoop(CurveLoop.Mode.PING_PONG, 3), back.loop)
        for (i in 0..40) assertEquals(a.eval(i / 40f), back.eval(i / 40f), 1e-5f)
        val phys = loop(CurveLoop.Mode.OFFSET, 4, Curve(CurveProc.defaults(CurveProc.Kind.BOUNCE)))
        val pb = Curve.parse(phys.toList())!!
        assertNotNull(pb.proc); assertEquals(4, pb.loop!!.cycles)
        assertEquals(phys.eval(0.3f), pb.eval(0.3f), 1e-5f)
    }

    @Test fun oldFormatsAreUntouchedAndBrokenLoopsRejected() {
        assertNull(Curve.parse(Curve.LINEAR.toList())!!.loop)
        assertNull(Curve.parse(listOf(0.42f, 0f, 0.58f, 1f))!!.loop)
        assertNull(Curve.parse(CurveProc.defaults(CurveProc.Kind.SPRING).toList())!!.loop)
        val body = Curve.LINEAR.toList()
        assertNull("1 цикл - не цикл", Curve.parse(listOf(-2f, 1f, 1f) + body))
        assertNull("слишком много", Curve.parse(listOf(-2f, 1f, 100f) + body))   // 0.4.8: предел 99 (было 32)
        assertNull("дробное число циклов", Curve.parse(listOf(-2f, 1f, 2.5f) + body))
        assertNull("неизвестный режим", Curve.parse(listOf(-2f, 9f, 3f) + body))
        assertNull("цикл в цикле", Curve.parse(listOf(-2f, 1f, 3f, -2f, 1f, 3f) + body))
        assertNull("нет формы", Curve.parse(listOf(-2f, 1f, 3f)))
        assertNull("повреждённая форма", Curve.parse(listOf(-2f, 1f, 3f, 5f, 0f)))
        assertTrue(CurveLoop.isLooped(listOf(-2f, 1f, 3f) + body))
        assertFalse(CurveLoop.isLooped(body)); assertFalse(CurveLoop.isLooped(null))
    }

    // ---- значения ----

    @Test fun repeatRestartsEachCycleAndEndsOnTheNextKey() {
        val c = loop(CurveLoop.Mode.REPEAT, 3)
        assertEquals(0.5f, c.eval(1f / 6f), 1e-4f)
        assertEquals(0.5f, c.eval(0.5f), 1e-4f)
        assertTrue("стык - скачок назад", c.eval(1f / 3f - 0.002f) > 0.95f && c.eval(1f / 3f + 0.002f) < 0.05f)
        assertEquals(0f, c.eval(0f), 1e-6f); assertEquals(1f, c.eval(1f), 1e-6f)
        assertFalse(c.loop!!.jumpsAtEnd())
    }

    @Test fun pingPongRunsBackWithoutSeamJumps() {
        val c = loop(CurveLoop.Mode.PING_PONG, 3, Curve.of(com.vibetoon.domain.anim.EasingType.EASE_IN_OUT))
        for (b in c.loop!!.boundaries()) assertTrue(abs(c.eval(b - 0.001f) - c.eval(b + 0.001f)) < 0.01f)
        assertTrue("второй цикл идёт обратно", c.eval(0.4f) > c.eval(0.6f))
        assertEquals(1f, c.eval(1f), 1e-5f)
        val even = loop(CurveLoop.Mode.PING_PONG, 2)
        assertEquals(0.5f, even.eval(0.75f), 1e-4f)
        assertEquals(0f, even.eval(1f), 1e-5f)
        assertTrue(even.loop!!.jumpsAtEnd())
    }

    @Test fun offsetClimbsInStepsWithoutJumps() {
        val c = loop(CurveLoop.Mode.OFFSET, 4, Curve.of(com.vibetoon.domain.anim.EasingType.EASE_IN_OUT))
        var prev = -1f
        for (i in 0..400) { val v = c.eval(i / 400f); assertTrue(v >= prev - 1e-4f); prev = v }
        for (k in 1..3) assertEquals(k / 4f, c.eval(k / 4f), 1e-3f)
        assertEquals(1f, c.eval(1f), 1e-6f)
        assertEquals(0.125f, loop(CurveLoop.Mode.OFFSET, 4).eval(0.125f), 1e-4f)
    }

    @Test fun trackBetweenTwoKeysLoopsWithoutExtraKeys() {
        val data = loop(CurveLoop.Mode.REPEAT, 3).toList()
        val track = AnimationTrack(1, listOf(Keyframe(0, 0f, 0f, 1f, 1f, 0f, curve = data), Keyframe(30, 90f, 0f, 1f, 1f, 0f)))
        assertEquals(2, track.keys.size)
        assertEquals(45f, track.evaluate(5)!!.dx, 1e-3f)
        assertEquals(0f, track.evaluate(10)!!.dx, 1e-3f)
        assertEquals(45f, track.evaluate(15)!!.dx, 1e-3f)
        assertEquals(90f, track.evaluate(30)!!.dx, 1e-3f)
        assertEquals(90f, track.evaluate(40)!!.dx, 1e-3f)
    }

    // ---- сохранение, буфер, свои кривые, ключи времени ----

    @Test fun loopIsSavedInProjectClipboardUserCurvesAndTimeKeys() {
        val data = loop(CurveLoop.Mode.OFFSET, 5).toList()
        val tracks = mapOf(7 to AnimationTrack(7, listOf(Keyframe(0, 0f, 0f, 1f, 1f, 0f, curve = data), Keyframe(10, 50f, 0f, 1f, 1f, 0f))))
        val back = ProjectJson.decode(ProjectJson.encode(ProjectData(ProjectMeta("p", "loop", 100, 100), tracks = tracks))).getOrThrow()
        assertEquals(data, back.tracks.getValue(7).keys.first().curve)
        assertEquals(tracks.getValue(7).evaluate(3)!!.dx, back.tracks.getValue(7).evaluate(3)!!.dx, 1e-4f)
        assertEquals(5, CurveClipboard.valid(data)!!.loop!!.cycles)
        val saved = UserCurves.decode(UserCurves.encode(UserCurves.save(emptyList(), "Шаги", Curve.parse(data)!!)))
        assertEquals(CurveLoop(CurveLoop.Mode.OFFSET, 5), saved.single().curve!!.loop)
        val tk = TimelineItemOps.withCurve(listOf(TimeKey(0, 0), TimeKey(10, 9)), setOf(0), data)
        assertEquals(data, tk.first().curve)
        assertEquals(Curve.parse(data)!!.eval(0.3f), TimeEase.value(tk.first(), 0.3f), 1e-5f)
    }

    @Test fun editingKeepsLoopAndBaseStripsIt() {
        val c = loop(CurveLoop.Mode.PING_PONG, 5)
        assertEquals(c.loop, c.insertAt(0.5f).loop)
        val three = c.insertAt(0.5f)
        assertEquals(3, three.nodes.size)
        assertEquals("узел на форме цикла, а не на зацикленном значении", 0.5f, three.nodes[1].y, 1e-3f)
        assertEquals(c.loop, three.without(1).loop)
        assertEquals(c.loop, three.withNode(1, three.nodes[1].copy(y = 0.7f)).loop)
        assertNull(c.base().loop)
        assertNull(c.looped(null).loop)
        assertNull("1 цикл - без цикла", Curve.LINEAR.looped(CurveLoop(CurveLoop.Mode.REPEAT, 1)).loop)
        assertEquals(99, Curve.LINEAR.looped(CurveLoop(CurveLoop.Mode.REPEAT, 500)).loop!!.cycles)   // 0.4.8: предел 99 (было 32)
        assertEquals(0.5f, c.evalBase(0.5f), 1e-4f)
    }

    @Test fun parsedCurveIsMemoizedButKeyEqualityIsUnchanged() {
        val data = loop(CurveLoop.Mode.REPEAT, 2).toList()
        val a = Keyframe(0, 0f, 0f, 1f, 1f, 0f, curve = data)
        val b = Keyframe(0, 0f, 0f, 1f, 1f, 0f, curve = data)
        assertEquals(a.ease(0.25f), a.ease(0.25f), 0f)
        assertEquals(0.5f, a.ease(0.25f), 1e-4f)
        assertEquals(a, b); assertEquals(a.hashCode(), b.hashCode())
        val broken = Keyframe(0, 0f, 0f, 1f, 1f, 0f, curve = listOf(1f, 2f))
        assertEquals("повреждённая кривая - плавность пресета", 0.3f, broken.ease(0.3f), 1e-5f)
        assertEquals(0.3f, broken.ease(0.3f), 1e-5f)
        assertTrue(kt("domain/anim/Keyframe.kt").contains("val c = parsedCurve ?: return easing.apply(t)"))
    }

    // ---- окно графика без тряски ----

    @Test fun graphWindowSnapsToGridSoSmallEditsDoNotMoveIt() {
        val (lo, hi) = CurveView.snapped(Curve.LINEAR)
        assertEquals(-0.25f, lo, 1e-6f); assertEquals(1.25f, hi, 1e-6f)
        val a = CurveView.snapped(Curve.bezier(0.34f, 1.50f, 0.64f, 1f))
        val b = CurveView.snapped(Curve.bezier(0.34f, 1.56f, 0.64f, 1f))
        assertEquals("перелёт +11 % и +13 % - одно окно", a, b)
        for (c in listOf(Curve.bezier(0.68f, -0.6f, 0.32f, 1.6f), Curve(CurveProc.defaults(CurveProc.Kind.ELASTIC)))) {
            val (l, h) = CurveView.snapped(c); val (rl, rh) = CurveView.range(c)
            assertTrue(l <= rl + 1e-6f && h >= rh - 1e-6f)
            assertEquals(0f, (l / CurveView.STEP) - Math.round(l / CurveView.STEP), 1e-4f)
            assertEquals(0f, (h / CurveView.STEP) - Math.round(h / CurveView.STEP), 1e-4f)
        }
    }

    @Test fun graphWindowExpandsAtOnceAndShrinksWithHysteresis() {
        val cur = -0.25f to 1.5f
        assertEquals("кривая не помещается - сразу шире", -0.25f to 1.75f, CurveView.settle(cur, -0.25f to 1.75f))
        assertEquals("на шаг меньше - окно держится", cur, CurveView.settle(cur, -0.25f to 1.25f))
        assertEquals("на два шага меньше - сжимается", -0.25f to 1.25f, CurveView.settle(-0.25f to 1.75f, -0.25f to 1.25f))
        assertEquals("пресет: сразу по кривой", -0.25f to 1.25f, CurveView.settle(cur, -0.25f to 1.25f, 0f))
        assertEquals(-0.5f to 1.5f, CurveView.settle(cur, -0.5f to 1.25f))
        assertEquals(-0.25f to 1.25f, CurveView.settle(Float.NaN to 1f, -0.25f to 1.25f))
        // колебание перелёта у границы: окно не прыгает туда-обратно
        var v = CurveView.snapped(Curve.LINEAR)
        val seen = HashSet<Pair<Float, Float>>()
        for (y in listOf(1.2f, 1.3f, 1.2f, 1.3f, 1.2f, 1.3f)) { v = CurveView.settle(v, CurveView.snapped(Curve.bezier(0.3f, y, 0.6f, 1f))); seen += v }
        assertTrue("окно меняется не больше одного раза: $seen", seen.size <= 2)
    }

    // ---- связки UI ----

    @Test fun editorKeepsStableGeometryAndAppliesLoop() {
        val ed = kt("ui/timeline/CurveEditor.kt")
        assertTrue("строка «Перелёт» всегда на месте", ed.contains("Box(Modifier.fillMaxWidth().height(18.dp), contentAlignment = Alignment.CenterStart)"))
        assertFalse("строка больше не появляется по условию", ed.contains("if (up > 0f || down > 0f) Text("))
        // 0.4.1: окно графика без анимации границ (стрелки и узлы не «догоняют»), гистерезис settle остаётся
        assertFalse(ed.contains("animateFloatAsState(view.first") || ed.contains("animateFloatAsState(view.second"))
        assertTrue(ed.contains("view = CurveView.settle(view, CurveView.snapped(c))"))
        assertFalse("окно больше не пересчитывается без сетки", ed.contains("view = CurveView.range("))
        assertTrue("высота параметров постоянная", ed.contains(".height(plan.panelHeightDp.dp).verticalScroll") && ed.contains(".height(plan.graphHeightDp.dp).verticalScroll"))
        assertTrue(ed.contains("fun emit(c: Curve, first: Boolean) = onChange(c.looped(loop), first)"))
        assertTrue(ed.contains("LOOP(\"Цикл\")"))
        assertTrue(ed.contains("onCopy(curve.looped(loop))") && ed.contains("onSaveUser(name, curve.looped(loop))"))
        assertTrue(ed.contains("pasted?.let { choose(it, exact = true)"))
        assertFalse("перетаскивание отдаёт кривую с циклом", ed.contains("onChange(updated, false)"))
        assertTrue(kt("ui/timeline/TimelinePanel.kt").contains("CurveLoop.isLooped(k.curve)"))
    }

    @Test fun loopTextsAreTranslated() {
        val pairs = File("../tools/i18n/pairs2.py").readText()
        for (ru in listOf("Цикл ×{}", "Без цикла", "Повтор", "Туда-обратно", "Со смещением", "Циклов", "Без перелёта и замаха"))
            assertTrue(ru, pairs.contains("\n$ru|"))
        val en = File("src/main/res/values-en/strings.xml").readText()
        assertTrue(en.contains("Ping-pong") && en.contains("No overshoot or anticipation"))
    }
}
