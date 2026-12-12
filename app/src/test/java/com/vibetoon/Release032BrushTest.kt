package com.vibetoon

import com.vibetoon.domain.paint.BrushExtras
import com.vibetoon.domain.paint.BrushMath
import com.vibetoon.domain.paint.BrushParamLinks
import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.paint.BrushSandbox
import com.vibetoon.domain.paint.BrushShape
import com.vibetoon.domain.paint.BrushStudio
import com.vibetoon.domain.paint.BrushType
import com.vibetoon.domain.paint.DabStroker
import com.vibetoon.domain.paint.StrokeMode
import com.vibetoon.domain.ui.ScrubGesture
import com.vibetoon.domain.ui.SliderMath
import com.vibetoon.domain.ui.StudioLayout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * 0.3.2: проверка своих кистей на реальном штрихе (шаг штампов в суженном начале/конце и при «Макс. толщина»,
 * связи параметров, полный сброс), песочница высокого разрешения (размер под экран, мазки, пересчёт касаний после
 * ползунка и поворота), раскладка конструктора, ползунки и поля «потяни», которые не сбиваются прокруткой.
 */
class Release032BrushTest {
    private val base = BrushParams(size = 40f, spacing = 0.25f, minSizePercent = 0.2f)

    private class Dab(val x: Float, val y: Float, val r: Float, val flow: Float)

    private fun split(a: FloatArray): List<Dab> =
        (0 until a.size / DabStroker.STRIDE).map { i -> val o = i * DabStroker.STRIDE; Dab(a[o], a[o + 1], a[o + 2], a[o + 3]) }

    private fun stroke(p: BrushParams, len: Float = 600f, step: Float = 3f, pen: Boolean = false, pressure: (Int) -> Float = { 1f }): List<Dab> {
        val s = DabStroker(p).also { it.pressureInput = pen; it.seed(5) }
        val out = ArrayList<Dab>()
        out += split(s.begin(0f, 0f, pressure(0)))
        val n = (len / step).toInt()
        for (i in 1..n) out += split(s.add(i * step, 0f, pressure(i)))
        out += split(s.end())
        return out
    }

    /** Наибольший разрыв между соседними штампами относительно их меньшего радиуса (1 = края касаются). */
    private fun worstGap(d: List<Dab>): Float = d.zipWithNext().maxOf { (a, b) -> hypot(b.x - a.x, b.y - a.y) / (2f * minOf(a.r, b.r)).coerceAtLeast(1f) }

    // ------------------------------------------------------------------ штрих: начало точками, конец, пределы

    @Test fun widenedStartIsContinuousNotDotted() {
        // «Толщина в начале» 5 %, длина 300 px: раньше шаг считался по полной кисти (40 px) - начало шло точками
        val p = base.copy(ext = BrushExtras(startThickness = 0.05f, startLengthPx = 300f))
        val d = stroke(p)
        val head = d.filter { it.x < 300f }
        assertTrue("штампы в суженном начале есть", head.size > 20)
        // соседние штампы перекрываются: шаг ≤ диаметра меньшего (с запасом на интервал 25 % и рост радиуса)
        assertTrue("разрыв в начале: ${worstGap(head)}", worstGap(head) <= 0.6f)
        // радиус растёт монотонно от 5 % к полному
        assertTrue(head.zipWithNext().all { (a, b) -> b.r >= a.r - 1e-3f })
        assertEquals(BrushMath.radiusAt(base, 1f) * 0.05f, d.first().r, 0.6f)
    }

    @Test fun inkPenTaperPxStartIsContinuous() {
        val p = base.copy(taperPx = 200f)
        val head = stroke(p).filter { it.x < 200f }
        assertTrue(worstGap(head) <= 0.6f)
    }

    @Test fun maxSizeBelowBrushSizeKeepsLineSolid() {
        // «Макс. толщина» 6 px при кисти 40 px: шаг - по фактическому радиусу 3 px, а не по 20 px (раньше - точки)
        val p = base.copy(ext = BrushExtras(maxSizePx = 6f))
        val d = stroke(p)
        assertTrue(d.all { it.r <= 3f + 1e-3f })
        assertTrue("разрыв ${worstGap(d)}", worstGap(d) <= 0.6f)
        assertTrue("штампов больше, чем у полной кисти", d.size > stroke(base).size * 3)
    }

    @Test fun endTaperTailHasNoGaps() {
        val p = base.copy(ext = BrushExtras(endThickness = 0f, endLengthPx = 150f))
        val d = stroke(p)
        val tail = d.filter { it.x > 600f - 150f }
        assertTrue(tail.size > 10)
        for ((a, b) in tail.zipWithNext()) {
            val gap = hypot(b.x - a.x, b.y - a.y)
            val r = minOf(a.r, b.r)
            assertTrue("хвост: $gap при r=$r", gap <= maxOf(1f, 2f * r * BrushMath.effectiveSpacing(base.spacing, r)) * 1.05f + 1e-3f)
        }
    }

    @Test fun pressureDropDoesNotLeaveHoles() {
        // перо: нажим падает с 1 до 0.05 и обратно - шаг следует за радиусом, без дыр
        val p = base.copy(minSizePercent = 0.05f)
        val d = stroke(p, pen = true) { i -> if (i % 80 < 40) 1f - (i % 40) / 42f else 0.05f + (i % 40) / 42f }
        assertTrue("разрыв ${worstGap(d)}", worstGap(d) <= 0.6f)
    }

    @Test fun seededStrokesAreReproducible() {
        val p = base.copy(ext = BrushExtras(jitterSpacing = 0.8f, jitterSize = 0.5f, jitterVertical = 0.5f))
        val a = stroke(p); val b = stroke(p)
        assertEquals(a.size, b.size)
        for ((x, y) in a.zip(b)) { assertEquals(x.x, y.x, 0f); assertEquals(x.y, y.y, 0f); assertEquals(x.r, y.r, 0f) }
    }

    // ------------------------------------------------------------------ связи параметров и сброс

    @Test fun startThicknessWithoutLengthGetsAutoLength() {
        val old = base
        val new = old.copy(ext = old.ext.copy(startThickness = 0.3f))
        val linked = BrushParamLinks.link(old, new)
        assertEquals(BrushParamLinks.AUTO_TAPER_PX, linked.ext.startLengthPx, 0f)
        // и штрих реально меняется: первый штамп тоньше полного
        assertTrue(stroke(linked).first().r < stroke(base).first().r * 0.5f)
        // длина уже задана - не трогаем
        val set = old.copy(ext = old.ext.copy(startLengthPx = 20f, startThickness = 0.5f))
        assertEquals(20f, BrushParamLinks.link(set, set.copy(ext = set.ext.copy(startThickness = 0.3f))).ext.startLengthPx, 0f)
    }

    @Test fun lengthWithoutShapeGetsAutoThicknessAndEndToo() {
        val l1 = BrushParamLinks.link(base, base.copy(ext = base.ext.copy(startLengthPx = 120f)))
        assertEquals(BrushParamLinks.AUTO_TAPER_THICKNESS, l1.ext.startThickness, 0f)
        assertTrue(l1.ext.hasStartTaper)
        val l2 = BrushParamLinks.link(base, base.copy(ext = base.ext.copy(endOpacity = 0.4f)))
        assertEquals(BrushParamLinks.AUTO_TAPER_PX, l2.ext.endLengthPx, 0f)
        assertTrue(l2.ext.hasEndTaper)
        // ничего не менялось по сужению - параметры как есть (тот же объект)
        val same = base.copy(ext = base.ext.copy(blur = 0.3f))
        assertTrue(BrushParamLinks.link(base, same) === same)
    }

    @Test fun minMaxThicknessFollowEachOther() {
        val old = base.copy(ext = BrushExtras(minSizePx = 4f, maxSizePx = 30f))
        val up = BrushParamLinks.link(old, old.copy(ext = old.ext.copy(minSizePx = 50f)))
        assertEquals(50f, up.ext.maxSizePx, 0f)
        val down = BrushParamLinks.link(old, old.copy(ext = old.ext.copy(maxSizePx = 2f)))
        assertEquals(2f, down.ext.minSizePx, 0f)
    }

    @Test fun inactiveReasonsMatchRealEffect() {
        val tex = setOf("t0000000000000001")
        val round = base
        assertEquals(BrushParamLinks.NEED_TIP, BrushParamLinks.inactive(BrushParamLinks.Key.TIP_STRENGTH, round, tex, false))
        assertNull(BrushParamLinks.inactive(BrushParamLinks.Key.TIP_STRENGTH, round.copy(ext = BrushExtras(tipId = "t0000000000000001")), tex, false))
        // кончик указан, но картинки нет (удалена) - снова «нужна картинка»
        assertNotNull(BrushParamLinks.inactive(BrushParamLinks.Key.TIP_STRENGTH, round.copy(ext = BrushExtras(tipId = "t00000000000000ff")), tex, false))
        assertEquals(BrushParamLinks.NEED_ASYMMETRY, BrushParamLinks.inactive(BrushParamLinks.Key.ANGLE, round, tex, false))
        assertNull(BrushParamLinks.inactive(BrushParamLinks.Key.ANGLE, round.copy(roundness = 0.4f), tex, false))
        assertNull(BrushParamLinks.inactive(BrushParamLinks.Key.ANGLE, round.copy(shape = BrushShape.SQUARE), tex, false))
        assertEquals(BrushParamLinks.NEED_PEN, BrushParamLinks.inactive(BrushParamLinks.Key.PRESSURE, round, tex, false))
        assertNull(BrushParamLinks.inactive(BrushParamLinks.Key.PRESSURE, round, tex, true))
        assertEquals(BrushParamLinks.NEED_VERTICAL, BrushParamLinks.inactive(BrushParamLinks.Key.JITTER_VERTICAL_LIMIT, round, tex, false))
        assertEquals(BrushParamLinks.NEED_WATER_PATTERN, BrushParamLinks.inactive(BrushParamLinks.Key.DUAL, round.copy(ext = BrushExtras(type = BrushType.DUAL)), tex, false))
        // 0.3.3: сужение у пера действует всегда (умножается на нажим) - подсказки «не действует» нет
        val taper = round.copy(ext = BrushExtras(startThickness = 0.1f, startLengthPx = 200f))
        assertNull(BrushParamLinks.inactive(BrushParamLinks.Key.START_TAPER, taper, tex, true))
        assertTrue(stroke(taper, pen = true).first().r < stroke(round, pen = true).first().r * 0.5f)
    }

    @Test fun fullResetRestoresEveryStudioParameterButKeepsIdentity() {
        val p = BrushParams(size = 300f, spacing = 1.5f, opacity = 0.3f, hardness = 0.1f, roundness = 0.2f, minSizePercent = 0.9f, taperPx = 120f,
            mode = StrokeMode.ERASE, color = 0xFF112233.toInt(), shape = BrushShape.SQUARE, presetId = "c1", ext = BrushExtras(blur = 0.7f, type = BrushType.WATERCOLOR))
        val r = BrushStudio.resetAll(p)
        val d = BrushParams()
        assertEquals(d.size, r.size, 0f); assertEquals(d.spacing, r.spacing, 0f); assertEquals(d.opacity, r.opacity, 0f)
        assertEquals(d.hardness, r.hardness, 0f); assertEquals(d.roundness, r.roundness, 0f); assertEquals(d.minSizePercent, r.minSizePercent, 0f)
        assertEquals(0f, r.taperPx, 0f)
        assertEquals(BrushExtras.DEFAULT, r.ext)
        assertEquals(StrokeMode.ERASE, r.mode); assertEquals(0xFF112233.toInt(), r.color); assertEquals(BrushShape.SQUARE, r.shape); assertEquals("c1", r.presetId)
        // прежний частичный сброс остаётся (только расширенные)
        assertEquals(300f, BrushStudio.reset(p).size, 0f)
    }

    // ------------------------------------------------------------------ песочница

    @Test fun fitSizeMatchesScreenPixelsWithinBudget() {
        assertArrayEquals(intArrayOf(900, 500), BrushSandbox.fitSize(900f, 500f))
        val big = BrushSandbox.fitSize(2400f, 1600f)!!
        assertTrue(big[0].toLong() * big[1] <= BrushSandbox.MAX_PIXELS)
        assertEquals(2400f / 1600f, big[0].toFloat() / big[1], 0.01f)
        val wide = BrushSandbox.fitSize(5000f, 100f)!!
        assertTrue(wide[0] <= BrushSandbox.MAX_SIDE && wide[1] >= BrushSandbox.MIN_SIDE)
        assertNull(BrushSandbox.fitSize(0f, 300f)); assertNull(BrushSandbox.fitSize(Float.NaN, 300f)); assertNull(BrushSandbox.fitSize(300f, Float.POSITIVE_INFINITY))
    }

    @Test fun strokesAreTrackedSeparatelyAndCapped() {
        val s = BrushSandbox(200, 100)
        val dab = FloatArray(DabStroker.STRIDE * 3)
        s.beginStroke(); s.add(dab)
        s.beginStroke(); s.beginStroke()   // пустой мазок не копится
        s.add(dab)
        assertArrayEquals(intArrayOf(0, 3), s.strokeStarts())
        s.clear()
        assertEquals(0, s.strokeStarts().size)
        // без beginStroke - один мазок с нуля
        s.add(dab); assertArrayEquals(intArrayOf(0), s.strokeStarts())
    }

    @Test fun replayRedrawsSameStrokesWithNewBrush() {
        val s = BrushSandbox(400, 200)
        fun draw(p: BrushParams) {
            val st = DabStroker(p).also { it.seed(BrushSandbox.seedFor(s.strokeCount)) }
            s.beginStroke(); s.record(true, false, 10f, 100f, 1f, 1000L); s.add(st.begin(10f, 100f, 1f, 1000L))
            for (i in 1..60) { s.record(false, false, 10f + i * 5f, 100f, 1f, 1000L + i * 8); s.add(st.add(10f + i * 5f, 100f, 1f, 1000L + i * 8)) }
            s.add(st.end())
        }
        draw(base)
        val firstCount = s.count
        val firstR = s.snapshot()[DabStroker.R]
        assertTrue(s.replayable)
        // ползунок «Толщина» вдвое меньше - пробный мазок пересчитан тоньше и с большим числом штампов
        val thin = base.copy(size = 10f)
        assertTrue(s.replay { pen, i -> DabStroker(thin).also { it.pressureInput = pen; it.seed(BrushSandbox.seedFor(i)) } })
        assertTrue(s.count > firstCount)
        assertTrue(s.snapshot()[DabStroker.R] < firstR)
        assertArrayEquals(intArrayOf(0), s.strokeStarts())
        // тот же параметр обратно - ровно исходные штампы (зерно мазка то же)
        s.replay { pen, i -> DabStroker(base).also { it.pressureInput = pen; it.seed(BrushSandbox.seedFor(i)) } }
        assertEquals(firstCount, s.count)
    }

    @Test fun resizeScalesRecordedStrokesAndReplayFollows() {
        val s = BrushSandbox(400, 200)
        val st = DabStroker(base)
        s.beginStroke(); s.record(true, false, 100f, 100f, 1f, 0L); s.add(st.begin(100f, 100f, 1f, 0L))
        s.record(false, false, 200f, 100f, 1f, 16L); s.add(st.add(200f, 100f, 1f, 16L)); s.add(st.end())
        assertTrue(s.resize(800, 400))
        assertEquals(0, s.count)                    // штампы старого размера сброшены
        assertFalse(s.resize(800, 400))             // тот же размер - ничего
        assertFalse(s.resize(0, 10))
        assertTrue(s.replay { _, _ -> DabStroker(base) })
        val snap = s.snapshot()
        assertEquals(200f, snap[DabStroker.X], 0.01f)   // 100 px при ширине 400 -> 200 px при 800
        assertEquals(200f, snap[DabStroker.Y], 0.01f)
    }

    @Test fun recordingOverflowDisablesReplayButKeepsDabs() {
        val s = BrushSandbox(100, 100)
        s.beginStroke()
        s.record(true, false, 1f, 1f, 1f, 0L)
        for (i in 1..BrushSandbox.MAX_POINTS + 5) s.record(false, false, (i % 90).toFloat(), 5f, 1f, i.toLong())
        assertFalse(s.replayable)
        assertFalse(s.replay { _, _ -> DabStroker(base) })
        s.clear()
        s.record(true, true, 1f, 1f, 0.5f, 0L)
        assertTrue("очистка снова разрешает пересчёт", s.replayable)
    }

    // ------------------------------------------------------------------ раскладка конструктора

    @Test fun studioLayoutAdaptsToOrientation() {
        // телефон, портрет 360x700 dp: одна колонка, песочнице не больше трети, параметрам ≥ MIN_PARAMS_DP
        assertEquals(StudioLayout.Mode.ONE_COLUMN, StudioLayout.mode(336f, 640f))
        val h = StudioLayout.sandboxHeightDp(336f, 640f, chromeDp = 150f)
        assertTrue(h <= 640f * 0.34f + 0.01f && h >= StudioLayout.MIN_SANDBOX_DP)
        assertTrue(640f - 150f - h >= StudioLayout.MIN_PARAMS_DP)
        // телефон, альбом 760x320 dp (image-99): две колонки - вкладкам и параметрам своя колонка во всю высоту
        assertEquals(StudioLayout.Mode.TWO_COLUMNS, StudioLayout.mode(760f, 320f))
        // планшет: портрет 800x1200 - одна колонка, альбом 1000x700 - две, широкий портрет 960x1100 - две
        assertEquals(StudioLayout.Mode.ONE_COLUMN, StudioLayout.mode(800f, 1200f))
        assertEquals(StudioLayout.Mode.TWO_COLUMNS, StudioLayout.mode(1000f, 700f))
        assertEquals(StudioLayout.Mode.TWO_COLUMNS, StudioLayout.mode(960f, 1100f))
        // очень низкое окно (клавиатура) - одна колонка с прокруткой; мусор - одна колонка
        assertEquals(StudioLayout.Mode.ONE_COLUMN, StudioLayout.mode(700f, 150f))
        assertEquals(StudioLayout.Mode.ONE_COLUMN, StudioLayout.mode(Float.NaN, 300f))
        assertEquals(StudioLayout.MIN_SANDBOX_DP, StudioLayout.sandboxHeightDp(300f, 200f, 150f), 0f)
        assertTrue(StudioLayout.sandboxHeightDp(900f, 2000f) <= StudioLayout.MAX_SANDBOX_DP)
    }

    @Test fun coachTabTargetsSelectStudioTab() {
        assertEquals(3, StudioLayout.tabForCoach(listOf("studio:tab:3"), 7))
        assertNull(StudioLayout.tabForCoach(listOf("studio:tab:9"), 7))
        assertNull(StudioLayout.tabForCoach(listOf("studio:sandbox"), 7))
        assertNull(StudioLayout.tabForCoach(null, 7))
        assertTrue(StudioLayout.inStudio("studio:save") && !StudioLayout.inStudio("brush:more"))
    }

    // ------------------------------------------------------------------ ползунки и поля «потяни»

    @Test fun sliderIgnoresVerticalAndDiagonalScroll() {
        val m = ScrubGesture.Mode.SLIDER
        assertEquals(ScrubGesture.Decision.PENDING, ScrubGesture.decide(m, 2f, 1f, 30, false, 8f))
        assertEquals(ScrubGesture.Decision.SCROLL, ScrubGesture.decide(m, 3f, 20f, 30, false, 8f))
        assertEquals(ScrubGesture.Decision.SCROLL, ScrubGesture.decide(m, 12f, 10f, 30, false, 8f))   // диагональ
        // 0.3.3: быстрый горизонтальный свайп тоже не регулирует - палец должен лечь на ползунок (SLIDER_SETTLE_MS)
        assertEquals(ScrubGesture.Decision.SCROLL, ScrubGesture.decide(m, 20f, 4f, 30, false, 8f))
        assertEquals(ScrubGesture.Decision.SCRUB, ScrubGesture.decide(m, 20f, 4f, ScrubGesture.SLIDER_SETTLE_MS, false, 8f))
        assertEquals(ScrubGesture.Decision.TAP, ScrubGesture.decide(m, 1f, 1f, 90, true, 8f))
        // ползунок не регулирует удержанием (иначе долгое касание при прокрутке тоже сдвигало бы)
        assertEquals(ScrubGesture.Decision.PENDING, ScrubGesture.decide(m, 0f, 0f, 2000, false, 8f))
        assertEquals(ScrubGesture.Decision.SCROLL, ScrubGesture.decide(m, Float.NaN, 0f, 30, false, 8f))
    }

    @Test fun guardedPanelFlickScrollsSlowDragAdjusts() {
        val m = ScrubGesture.modeFor(phone = false, rowScrolls = true)
        assertEquals(ScrubGesture.Mode.GUARDED, m)
        assertTrue(ScrubGesture.waitsForHold(m))
        // быстрый свайп пальцем по верхней панели - листает её
        assertEquals(ScrubGesture.Decision.SCROLL, ScrubGesture.decide(m, 30f, 2f, 60, false, 8f))
        // палец лёг и повёл не сразу - регулировка
        assertEquals(ScrubGesture.Decision.SCRUB, ScrubGesture.decide(m, 30f, 2f, ScrubGesture.FLICK_MS, false, 8f))
        // перо регулирует сразу
        assertEquals(ScrubGesture.Decision.SCRUB, ScrubGesture.decide(m, 30f, 2f, 20, false, 8f, stylus = true))
        // удержание без движения - регулировка
        assertEquals(ScrubGesture.Decision.SCRUB, ScrubGesture.decide(m, 0f, 0f, ScrubGesture.HOLD_MS, false, 8f))
        assertEquals(ScrubGesture.Decision.TAP, ScrubGesture.decide(m, 0f, 0f, 60, true, 8f))
        // строка помещается - как раньше (DIRECT), телефон - HOLD
        assertEquals(ScrubGesture.Mode.DIRECT, ScrubGesture.modeFor(phone = false, rowScrolls = false))
        assertEquals(ScrubGesture.Mode.HOLD, ScrubGesture.modeFor(phone = true, rowScrolls = true))
        assertFalse(ScrubGesture.waitsForHold(ScrubGesture.Mode.DIRECT))
    }

    @Test fun sliderMathTapAndRelativeDrag() {
        assertEquals(0.5f, SliderMath.fraction(5f, 0f, 10f), 1e-6f)
        assertEquals(0f, SliderMath.fraction(Float.NaN, 0f, 10f), 0f)
        assertEquals(0f, SliderMath.fraction(3f, 2f, 2f), 0f)
        assertEquals(7.5f, SliderMath.valueAt(75f, 100f, 0f, 10f), 1e-5f)
        assertEquals(10f, SliderMath.valueAt(500f, 100f, 0f, 10f), 0f)
        assertEquals(0f, SliderMath.valueAt(-5f, 100f, 0f, 10f), 0f)
        assertEquals(0f, SliderMath.valueAt(50f, 0f, 0f, 10f), 0f)
        // протяжка от текущего значения, без скачка под палец
        assertEquals(6f, SliderMath.dragValue(5f, 10f, 100f, 0f, 10f), 1e-5f)
        assertEquals(0f, SliderMath.dragValue(5f, -1000f, 100f, 0f, 10f), 0f)
        assertEquals(5f, SliderMath.dragValue(5f, Float.NaN, 100f, 0f, 10f), 0f)
        assertEquals(-180f, SliderMath.dragValue(Float.NaN, 0f, 100f, -180f, 180f), 0f)
    }
}
