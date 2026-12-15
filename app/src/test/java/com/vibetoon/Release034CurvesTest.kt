package com.vibetoon

import com.vibetoon.domain.anim.Curve
import com.vibetoon.domain.anim.CurveClipboard
import com.vibetoon.domain.anim.CurveHit
import com.vibetoon.domain.anim.CurveProc
import com.vibetoon.domain.anim.CurveView
import com.vibetoon.domain.anim.Keyframe
import com.vibetoon.domain.anim.UserCurves
import com.vibetoon.domain.render.LayerTransform
import com.vibetoon.domain.ui.CurveEditorLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.3.4: редактор кривых как в Alight Motion - процедурные (физические) кривые между двумя ключами, группы пресетов,
 * перелёт по Y, масштаб графика и адаптивная раскладка окна. Проверяется поведение формул и форматов, а не названия.
 */
class Release034CurvesTest {
    private fun samples(c: Curve, n: Int = 400) = FloatArray(n + 1) { c.eval(it / n.toFloat()) }
    private fun proc(k: CurveProc.Kind, a: Float, f: Float, d: Float) = Curve(CurveProc(k, a, f, d))

    // ------------------------------------------------------------ физика: концы, пределы, параметры

    @Test fun everyPhysicsCurveStartsAtZeroAndEndsExactlyAtOne() {
        for (k in CurveProc.Kind.values()) for (a in listOf(0f, 0.3f, 1f, 2f, 5f)) for (f in listOf(0.1f, 1f, 3f, 10f, 40f)) for (d in listOf(-1f, 0f, 0.5f, 1f, 3f)) {
            val c = proc(k, a, f, d)
            assertEquals("$k a=$a f=$f d=$d start", 0f, c.eval(0f), 0f)
            assertEquals("$k a=$a f=$f d=$d end", 1f, c.eval(1f), 0f)
            // формула непрерывна у концов: последние сэмплы подходят к 1 (нет скачка в последнем кадре)
            assertEquals("$k a=$a f=$f d=$d near end", 1f, c.eval(0.999f), 0.08f)
            for (v in samples(c, 200)) assertTrue("$k a=$a f=$f d=$d: $v", v.isFinite() && v >= -1f && v <= 2f)
        }
    }

    @Test fun bounceHitsTargetAndReboundsBelowItCountTimes() {
        for (n in 1..6) {
            val c = proc(CurveProc.Kind.BOUNCE, 0.4f, n.toFloat(), 0.4f)
            val s = samples(c, 2000)
            assertTrue("отскок не перелетает цель", s.all { it <= 1f + 1e-5f })
            // число отскоков = число локальных минимумов внутри (0, 1), отскоки - ниже цели
            var minima = 0
            for (i in 1 until s.size - 1) if (s[i] < s[i - 1] && s[i] <= s[i + 1] && s[i] < 0.999f && i > 10) minima++
            assertEquals("отскоков: $n", n, minima)
        }
    }

    @Test fun bounceAmplitudeIsFirstReboundHeightAndDampingShrinksTheNext() {
        fun dips(c: Curve): List<Float> {
            val s = samples(c, 4000)
            val out = ArrayList<Float>()
            for (i in 1 until s.size - 1) if (s[i] < s[i - 1] && s[i] <= s[i + 1] && i > 10) out += 1f - s[i]
            return out
        }
        val low = dips(proc(CurveProc.Kind.BOUNCE, 0.2f, 3f, 0.5f))
        val high = dips(proc(CurveProc.Kind.BOUNCE, 0.6f, 3f, 0.5f))
        assertEquals(0.2f, low[0], 0.01f)
        assertEquals(0.6f, high[0], 0.01f)
        // затухание 0.5: каждый следующий отскок вдвое ниже
        assertEquals(low[0] * 0.5f, low[1], 0.01f)
        val strong = dips(proc(CurveProc.Kind.BOUNCE, 0.6f, 3f, 0.9f))
        assertTrue("сильное затухание - второй отскок ниже", strong[1] < high[1])
        // число отскоков округляется: 2.6 -> 3
        assertEquals(3, dips(proc(CurveProc.Kind.BOUNCE, 0.4f, 2.6f, 0.3f)).size)
    }

    @Test fun elasticOvershootsAndAmplitudeZeroRemovesWobble() {
        val c = proc(CurveProc.Kind.ELASTIC, 1f, 3f, 0.4f)
        val s = samples(c)
        assertTrue("упругость перелетает цель", s.any { it > 1.1f })
        // старт резкий: к 10 % времени уже больше половины пути
        assertTrue(c.eval(0.1f) > 0.5f)
        val flat = samples(proc(CurveProc.Kind.ELASTIC, 0f, 3f, 0.4f))
        assertTrue("амплитуда 0 - без перелёта", flat.all { it <= 1f + 1e-4f })
        val strong = samples(proc(CurveProc.Kind.ELASTIC, 2f, 3f, 0.4f))
        assertTrue("амплитуда 2 - перелёт сильнее", strong.max() > s.max() + 0.1f)
    }

    @Test fun springStartsFromRestAndElasticDoesNot() {
        val spring = proc(CurveProc.Kind.SPRING, 1f, 2f, 0.45f)
        val elastic = proc(CurveProc.Kind.ELASTIC, 1f, 2f, 0.45f)
        val vs = spring.eval(0.01f) / 0.01f
        val ve = elastic.eval(0.01f) / 0.01f
        assertTrue("пружина трогается плавно ($vs)", vs < 1.5f)
        assertTrue("упругость стартует резко ($ve)", ve > 3f)
        assertTrue("пружина тоже перелетает", samples(spring).any { it > 1.05f })
    }

    @Test fun higherFrequencyGivesMoreOscillationsAndDampingCalmsThem() {
        fun crossings(c: Curve): Int { val s = samples(c, 3000); var n = 0; for (i in 1 until s.size) if ((s[i - 1] - 1f) * (s[i] - 1f) < 0f) n++; return n }
        val slow = crossings(proc(CurveProc.Kind.ELASTIC, 1f, 2f, 0.1f))
        val fast = crossings(proc(CurveProc.Kind.ELASTIC, 1f, 6f, 0.1f))
        assertTrue("частота 6 даёт больше колебаний ($fast > $slow)", fast > slow)
        // колебания вокруг прямой: значение пересекает линию t примерно 2 раза за период
        fun aroundLine(c: Curve): Int { var n = 0; var prev = 0f; for (i in 1..2999) { val t = (i + 0.37f) / 3001f;   // не попадать точно в нули синуса
            val d = c.eval(t) - t; if (i > 1 && prev * d < 0f) n++; prev = d }; return n }
        val osc = aroundLine(proc(CurveProc.Kind.OSCILLATE, 0.3f, 4f, 0f))
        assertTrue("4 колебания -> ~7 пересечений, получено $osc", osc in 6..8)
        fun late(c: Curve) = (60..95).maxOf { kotlin.math.abs(c.eval(it / 100f) - it / 100f) }
        assertTrue("затухание гасит колебания к концу",
            late(proc(CurveProc.Kind.OSCILLATE, 0.3f, 4f, 0.8f)) < late(proc(CurveProc.Kind.OSCILLATE, 0.3f, 4f, 0f)))
    }

    // ------------------------------------------------------------ формат: хранение, повреждения, буфер обмена

    @Test fun physicsCurveRoundTripsThroughKeyStorage() {
        val c = proc(CurveProc.Kind.SPRING, 1.3f, 2.5f, 0.35f)
        val data = c.toList()
        assertEquals("5 чисел, а не 48 узлов", CurveProc.SIZE, data.size)
        val back = Curve.parse(data)!!
        assertEquals(c.proc, back.proc)
        for (i in 0..50) assertEquals(c.eval(i / 50f), back.eval(i / 50f), 0f)
        // ключ с такой кривой двигается по формуле
        val k = Keyframe.of(0, LayerTransform()).copy(curve = data)
        assertEquals(c.eval(0.3f), k.ease(0.3f), 0f)
    }

    @Test fun corruptOrUnknownPhysicsDataIsRejectedOrClamped() {
        assertNull(Curve.parse(listOf(-1f, 9f, 1f, 2f, 0.5f)))            // неизвестный вид
        assertNull(Curve.parse(listOf(-1f, 2f, Float.NaN, 2f, 0.5f)))    // не число
        assertNull(Curve.parse(listOf(-1f, 2f, 1f, Float.POSITIVE_INFINITY, 0.5f)))
        assertNull(CurveProc.parse(listOf(-1f, 2f, 1f, 2f)))             // не хватает чисел
        assertNull(CurveProc.parse(listOf(0f, 2f, 1f, 2f, 0.5f)))        // нет маркера
        val clamped = CurveProc.parse(listOf(-1f, 1f, 50f, 99f, -3f))!!
        assertEquals(CurveProc.ampRange(CurveProc.Kind.BOUNCE).endInclusive, clamped.amplitude, 0f)
        assertEquals(CurveProc.freqRange(CurveProc.Kind.BOUNCE).endInclusive, clamped.frequency, 0f)
        assertEquals(0f, clamped.damping, 0f)
        // старые форматы читаются как прежде: 4 числа и узлы
        assertEquals(2, Curve.parse(listOf(0.4f, 0f, 0.2f, 1f))!!.nodes.size)
        assertNull(Curve.parse(listOf(-1f, 1f, 0.5f)))
    }

    @Test fun physicsCurvesCopyPasteAndUserLibrarySurviveBackupText() {
        val c = proc(CurveProc.Kind.BOUNCE, 0.5f, 4f, 0.3f)
        assertEquals(c.proc, CurveClipboard.valid(c.toList())!!.proc)
        val list = UserCurves.save(emptyList(), "Мяч", c)
        val decoded = UserCurves.decode(UserCurves.encode(list))
        assertEquals(1, decoded.size)
        assertEquals(c.proc, decoded[0].curve!!.proc)
        // повреждённая строка пропускается, соседняя - читается
        val text = UserCurves.encode(list) + "\nСломанная\t-1,7,1,1,1"
        assertEquals(listOf("Мяч"), UserCurves.decode(text).map { it.name })
    }

    @Test fun bakedPhysicsCurveFollowsFormulaAndCanBeEditedByHand() {
        for (k in CurveProc.Kind.values()) {
            val c = Curve(CurveProc.defaults(k))
            val b = c.baked()
            assertNull(b.proc)
            assertEquals(Curve.BAKE_SAMPLES + 1, b.nodes.size)
            val err = (0..200).maxOf { kotlin.math.abs(b.eval(it / 200f) - c.eval(it / 200f)) }
            assertTrue("$k: узлы повторяют формулу (ошибка $err)", err < 0.06f)
            // правка узла - уже обычная кривая из узлов, сохраняется в формате узлов
            val moved = CurveHit.drag(b, CurveHit.Target(CurveHit.Kind.NODE, 10), b.nodes[10].x, b.nodes[10].y + 0.2f)
            assertNull(moved.proc)
            assertEquals(1 + 6 * b.nodes.size, moved.toList().size)
        }
        val plain = Curve.LINEAR
        assertTrue("обычная кривая не пересобирается", plain.baked() === plain)
    }

    // ------------------------------------------------------------ пресеты

    @Test fun presetGroupsAreValidAndOvershootPresetsLeaveZeroToOne() {
        val names = Curve.PRESET_GROUPS.flatMap { g -> g.second.map { it.first } }
        assertEquals("названия пресетов не повторяются", names.size, names.toSet().size)
        assertEquals(listOf("Базовые", "Плавность", "Перелёт", "Циклы", "Физика"), Curve.PRESET_GROUPS.map { it.first })
        for ((group, items) in Curve.PRESET_GROUPS) for ((name, make) in items) {
            val c = make()
            assertEquals("$group/$name", 0f, c.eval(0f), 1e-5f)
            assertEquals("$group/$name", 1f, c.eval(1f), 1e-5f)
            val back = Curve.parse(c.toList())!!
            assertEquals("$group/$name: хранение обратимо", c.eval(0.41f), back.eval(0.41f), 1e-5f)
        }
        fun preset(n: String) = Curve.PRESETS.first { it.first == n }.second()
        assertTrue(samples(preset("Перелёт в конце")).any { it > 1.05f })
        assertTrue(samples(preset("Замах в начале")).any { it < -0.05f })
        val both = samples(preset("Замах и перелёт"))
        assertTrue(both.any { it > 1.05f } && both.any { it < -0.05f })
        // плавность: разгон медленнее линии в начале, торможение - быстрее
        assertTrue(preset("Куб: разгон").eval(0.25f) < 0.1f)
        assertTrue(preset("Куб: торможение").eval(0.25f) > 0.5f)
        assertTrue(Curve.PRESET_GROUPS.last().second.all { it.second().proc != null })
    }

    // ------------------------------------------------------------ масштаб графика и раскладка окна

    @Test fun graphRangeGrowsToShowOvershootButStaysWithinEditLimits() {
        assertEquals(CurveView.BASE_MIN to CurveView.BASE_MAX, CurveView.range(Curve.LINEAR))
        val over = Curve.bezier(0.34f, 1.9f, 0.64f, 1f)
        val (lo, hi) = CurveView.range(over)
        val peak = samples(over).max()
        assertTrue("верх окна выше пика ($hi > $peak)", hi > peak)
        assertTrue(lo <= CurveView.BASE_MIN)
        val wild = proc(CurveProc.Kind.ELASTIC, 2f, 2f, 0f)
        val (wlo, whi) = CurveView.range(wild)
        assertTrue(wlo >= CurveView.LIMIT_MIN && whi <= CurveView.LIMIT_MAX)
        // усики учитываются: узел с длинным усиком вверх виден целиком
        val handle = Curve.parse(listOf(0.3f, 1.8f, 0.7f, 1f))!!
        assertTrue(CurveView.range(handle).second >= 1.8f)
    }

    @Test fun gridLinesAndPercentLabels() {
        assertEquals(listOf(-0.25f, 0f, 0.25f, 0.5f, 0.75f, 1f, 1.25f), CurveView.gridLines(-0.25f, 1.25f))
        val g = CurveView.gridLines(-0.6f, 1.9f)
        assertTrue(g.first() == -0.5f && g.last() == 1.75f && 0f in g && 1f in g)
        assertEquals(listOf(0f, 1f), CurveView.gridLines(Float.NaN, 1f))
        assertEquals(listOf(0f, 1f), CurveView.gridLines(2f, 1f))
        assertTrue(CurveView.gridLines(-1000f, 1000f).size <= 42)
        assertEquals("118%", CurveView.percent(1.18f))
        assertEquals("-25%", CurveView.percent(-0.25f))
        assertEquals("0%", CurveView.overshoot(Curve.LINEAR).let { CurveView.percent(it) })
        // CSS cubic-bezier(0.34, 1.56, 0.64, 1) (easeOutBack) поднимается до ~110%
        assertEquals(0.10f, CurveView.overshoot(Curve.parse(listOf(0.34f, 1.56f, 0.64f, 1f))!!), 0.015f)
        assertTrue(CurveView.undershoot(Curve.bezier(0.36f, 0f, 0.66f, -0.56f)) > 0.05f)
    }

    @Test fun editorLayoutFitsPhonesAndTabletsInBothOrientations() {
        data class Screen(val name: String, val w: Float, val h: Float)
        val screens = listOf(
            Screen("телефон портрет", 360f, 600f), Screen("маленький телефон", 300f, 420f), Screen("телефон ландшафт", 740f, 300f),
            Screen("планшет портрет", 760f, 1000f), Screen("планшет ландшафт", 1180f, 700f), Screen("складной", 600f, 640f)
        )
        for (s in screens) {
            val p = CurveEditorLayout.plan(s.w, s.h)
            assertTrue("${s.name}: график не меньше минимума", p.graphWidthDp >= CurveEditorLayout.MIN_GRAPH_DP - 0.01f && p.graphHeightDp >= CurveEditorLayout.MIN_GRAPH_DP - 0.01f)
            when (p.mode) {
                CurveEditorLayout.Mode.SIDE -> {
                    assertTrue("${s.name}: по ширине помещается", p.graphWidthDp + CurveEditorLayout.GAP_DP + p.panelWidthDp <= s.w + 0.01f)
                    assertTrue("${s.name}: график не выше окна", p.graphHeightDp <= s.h + 0.01f)
                    assertTrue(p.panelWidthDp >= 250f)
                }
                CurveEditorLayout.Mode.STACK -> {
                    assertTrue("${s.name}: график и параметры по высоте", p.graphHeightDp + CurveEditorLayout.GAP_DP + p.panelHeightDp <= s.h + 0.01f || p.graphHeightDp == CurveEditorLayout.MIN_GRAPH_DP)
                    assertTrue("${s.name}: график не выше 3/4 ширины", p.graphHeightDp <= s.w * 0.75f + 0.01f || p.graphHeightDp == CurveEditorLayout.MIN_GRAPH_DP)
                }
            }
        }
        assertEquals(CurveEditorLayout.Mode.STACK, CurveEditorLayout.plan(360f, 600f).mode)
        assertEquals(CurveEditorLayout.Mode.SIDE, CurveEditorLayout.plan(740f, 300f).mode)
        assertEquals(CurveEditorLayout.Mode.SIDE, CurveEditorLayout.plan(1180f, 700f).mode)
        assertEquals(CurveEditorLayout.Mode.STACK, CurveEditorLayout.plan(760f, 1000f).mode)
        // на портрете телефона параметрам остаётся место
        assertTrue(CurveEditorLayout.plan(360f, 600f).panelHeightDp >= CurveEditorLayout.MIN_PANEL_DP)
        // неверные размеры не ломают раскладку
        val bad = CurveEditorLayout.plan(Float.NaN, -5f)
        assertTrue(bad.graphWidthDp.isFinite() && bad.graphHeightDp >= CurveEditorLayout.MIN_GRAPH_DP)
    }

    @Test fun timeHandlesNeverLeaveSegmentWhileValueMayOvershoot() {
        val c = Curve.LINEAR
        val out = CurveHit.drag(c, CurveHit.Target(CurveHit.Kind.HANDLE_OUT, 0), 1.7f, 1.8f)
        val n = out.nodes[0]
        assertTrue("усик не уходит за правый край по времени", n.x + n.outX <= 1f + 1e-6f)
        assertEquals(1.8f, n.y + n.outY, 1e-5f)
        assertTrue(samples(out).any { it > 1f })
        val inH = CurveHit.drag(c, CurveHit.Target(CurveHit.Kind.HANDLE_IN, 1), -0.5f, -0.9f)
        assertTrue(inH.nodes[1].x + inH.nodes[1].inX >= -1e-6f)
        assertFalse(samples(inH).any { !it.isFinite() })
        assertNotNull(Curve.parse(inH.toList()))
    }
}
