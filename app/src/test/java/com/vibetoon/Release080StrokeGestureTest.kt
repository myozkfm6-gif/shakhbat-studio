package com.vibetoon

import com.vibetoon.domain.input.EditorInputPolicy
import com.vibetoon.domain.input.StrokeGestureHandoff
import com.vibetoon.domain.input.StrokeStabilizer
import com.vibetoon.domain.input.StylusTouchFilter
import com.vibetoon.domain.paint.BrushExtras
import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.paint.DabRotation
import com.vibetoon.domain.paint.DabStroker
import com.vibetoon.domain.paint.StrokeCurve
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max

/**
 * 0.8.0: переход от штриха к жесту пальцами (щипок/сдвиг холста сразу после мазка пером) и финальная проверка
 * рисования без изменения поведения: стабилизатор без нового списка на событие, общий пустой массив штампов,
 * поворот холста без снимка настроек на каждое событие щипка. Сохранность 0.6.1–0.7.9, версия и документы.
 */
class Release080StrokeGestureTest {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun kt(path: String) = file("src/main/java/com/vibetoon/$path").readText()
    private val screen by lazy { kt("ui/MainScreen.kt") }
    private val vm by lazy { kt("ui/MainViewModel.kt") }

    // ---- 1. Переход штрих → жест пальцами: чистые правила ----

    @Test fun twoFingersAfterPenUpEscapeThePalmGuard() {
        // перо поднято (и в событии, и по наблюдателю контакта), пальцев два и больше - жест холста
        assertTrue(StrokeGestureHandoff.guardEscape(penPressedNow = false, penDownTracked = false, touchPressed = 2))
        assertTrue(StrokeGestureHandoff.guardEscape(false, false, 3))
        assertTrue(StrokeGestureHandoff.guardEscape(false, false, 5))
        assertEquals(2, StrokeGestureHandoff.MIN_FINGERS)
    }

    @Test fun singleContactStaysPalmRejected() {
        // одно касание в защитном интервале - по-прежнему ладонь: не рисует, не двигает холст
        assertFalse(StrokeGestureHandoff.guardEscape(false, false, 1))
        assertFalse(StrokeGestureHandoff.guardEscape(false, false, 0))
    }

    @Test fun penOnScreenKeepsEveryFingerBlocked() {
        // пока перо касается экрана, пальцы (ладонь) в жест не попадают при любом их числе
        for (n in 0..5) {
            assertFalse(StrokeGestureHandoff.guardEscape(penPressedNow = true, penDownTracked = false, touchPressed = n))
            assertFalse(StrokeGestureHandoff.guardEscape(penPressedNow = false, penDownTracked = true, touchPressed = n))
            assertFalse(StrokeGestureHandoff.guardEscape(true, true, n))
        }
    }

    @Test fun touchFilterRuleAfterHandoff() {
        // защита снята для жеста и перо поднято - палец участвует, даже если старое правило его гасит
        assertTrue(StrokeGestureHandoff.touchCounts(handoff = true, penPressedNow = false, blocked = true))
        assertTrue(StrokeGestureHandoff.touchCounts(true, false, false))
        // перо снова коснулось - прежнее правило (ладонь гасится)
        assertFalse(StrokeGestureHandoff.touchCounts(handoff = true, penPressedNow = true, blocked = true))
        assertTrue(StrokeGestureHandoff.touchCounts(true, true, false))
        // без перехода - ровно прежнее правило StylusTouchFilter.blockTouch
        for (pen in listOf(false, true)) {
            assertFalse(StrokeGestureHandoff.touchCounts(false, pen, blocked = true))
            assertTrue(StrokeGestureHandoff.touchCounts(false, pen, blocked = false))
        }
    }

    @Test fun guardTimingIsUnchanged() {
        // окно защиты от ладони то же (1,2 с), и без двух пальцев оно гасит касания, как раньше
        val f = StylusTouchFilter()
        assertFalse(f.penPressed)
        f.observePen(true, 1000L)
        assertTrue(f.penPressed)
        assertTrue(f.blockTouch(true, true, 1001L))
        f.observePen(false, 2000L)
        assertFalse("подъём пера сбрасывает прижатие сразу", f.penPressed)
        assertTrue(f.blockTouch(true, true, 2000L + StylusTouchFilter.GUARD_MS - 1))
        assertFalse(f.blockTouch(true, true, 2000L + StylusTouchFilter.GUARD_MS))
        assertFalse("перо и выключенная настройка не фильтруются", f.blockTouch(true, false, 2001L) || f.blockTouch(false, true, 2001L))
        assertEquals(1200L, StylusTouchFilter.GUARD_MS)
        // и палец по-прежнему ладонь в интервале после кисти (EditorInputPolicy.palmBlocked)
        assertTrue(EditorInputPolicy.palmBlocked(false, 5000L, 5000L + 100L))
        assertTrue(EditorInputPolicy.palmBlocked(true, 0L, 5000L))
    }

    @Test fun handoffPlusGuardScenario() {
        // сценарий из жалобы: мазок пером, перо поднято, через 300 мс - два пальца. Раньше: весь жест гасился
        // (blockTouch == true), теперь: guardEscape == true и пальцы участвуют в щипке
        val f = StylusTouchFilter()
        f.observePen(true, 10_000L); f.observePen(false, 10_500L)
        val now = 10_800L
        val blocked = f.blockTouch(true, true, now)
        assertTrue("старое правило гасило бы пальцы", blocked)
        val escape = StrokeGestureHandoff.guardEscape(false, f.penPressed, 2)
        assertTrue(escape)
        assertTrue(StrokeGestureHandoff.touchCounts(escape, false, blocked))
        // а одна ладонь в тот же момент - нет
        assertFalse(StrokeGestureHandoff.guardEscape(false, f.penPressed, 1))
    }

    // ---- 2. Проводка в редакторе ----

    @Test fun everyPalmGuardLoopHandsTwoFingersToTheCamera() {
        val guard = "com.vibetoon.domain.input.StrokeGestureHandoff.guardEscape("
        // 1) «Определение касаний» (touchDetection), 2) растровый инструмент, 3) кисть и ластик
        assertEquals(3, Regex(Regex.escape(guard) + """(ev|e)\.penPressedNow\(\), touchFilter\.penPressed \|\| vm\.stylusIsDown\(\), (ev|e)\.touchPressedCount\(\)\)\) \{ handoff = true; break \}""")
            .findAll(screen).count())
        // после выхода из защиты жест сразу многопальцевый: pinch/pan холста через прежний onTransform
        assertTrue(screen.contains("var multi = interruptedMulti || handoff"))
        assertTrue(screen.contains("if (!handoff && vm.rasterToolActive()) {"))
        assertTrue(screen.contains("if (!handoff && vm.paintToolActive() && com.vibetoon.domain.input.EditorInputPolicy.canStartStroke("))
        assertTrue(screen.contains("vm.onTransform(c.x, c.y, event.calculateZoom(), pan.x, pan.y, event.calculateRotation())"))
        assertTrue(screen.contains("if (multi) vm.snapCameraRotation()"))
    }

    @Test fun penTakeoverStaysFirstAndSingleContactIsConsumed() {
        // в защитной петле кисти сначала перехват пером (новый штрих), затем два пальца, затем - ладонь гасится
        // 0.8.22: условие защитной петли дополнено («Пальцем не рисовать после пера», ладонь по пятну касания)
        val start = screen.indexOf("!down.isPen() && (vm.paintPalmBlocked() || vm.touchPaintBlocked(down.type == PointerType.Touch) || stylusTracker.palmInGesture)) {")
        assertTrue(start > 0)
        val loop = screen.substring(start, screen.indexOf("multi = true", start))
        val take = loop.indexOf("penTakeover(vm, e, gestureByTouch = true)")
        val esc = loop.indexOf("StrokeGestureHandoff.guardEscape(")
        val eat = loop.indexOf("e.changes.forEach { it.consume() }")
        assertTrue(take in 0 until esc && esc < eat)
        assertTrue(loop.contains("if (!handoff) {\n                            vm.finishCanvasGesture()\n                            return@awaitEachGesture"))
        // в жесте холста после перехода перо снова рисует (перехват) и пальцы не гасятся старым правилом
        assertTrue(screen.contains("val takeover = if (down.type == PointerType.Touch || handoff) penTakeover(vm, event, gestureByTouch = true) else null"))
        assertTrue(screen.contains("StrokeGestureHandoff.touchCounts(handoff, penNow,"))
        assertTrue(screen.contains("if (!(handoff && !penNow) && touchFilter.blockTouch(gs?.touchDetection == true, down.type == PointerType.Touch, now)) {"))
    }

    @Test fun strokeEndStillResetsPenState() {
        // конец и отмена штриха: перо, ладонь и обратный конец не «залипают» (прежняя проводка сохранена)
        assertTrue(screen.contains("if (!cancelled) { vm.paintUp(); vm.stylusTipEnd(); return@awaitEachGesture }"))
        assertTrue(screen.contains("vm.paintCancel(); vm.paintStylus(false); vm.stylusTipEnd(); throw e"))
        assertTrue(screen.contains("if (!cancelled) { vm.rasterUp(); return@awaitEachGesture }"))
        assertTrue(screen.contains("if (pens.isNotEmpty()) touchFilter.observePen(pens.any { it.pressed }, pens.maxOf { it.uptimeMillis })"))
        assertTrue(vm.contains("fun stylusIsDown(): Boolean = stylusDown"))
        assertTrue(kt("domain/input/StylusTouchFilter.kt").contains("val penPressed: Boolean get() = penDown"))
        // палец рядом с пером без двух пальцев - по-прежнему ладонь (Sprint44)
        assertTrue(screen.contains("if (vm.rasterToolActive() && down.type == PointerType.Touch && (vm.paintPalmBlocked() || vm.touchPaintBlocked(true) || stylusTracker.palmInGesture))"))
    }

    @Test fun pinchReadsRotateSettingWithoutSnapshot() {
        val body = vm.substring(vm.indexOf("fun onTransform(gx: Float"), vm.indexOf("fun rotateCameraBy("))
        assertTrue(body.contains("rotateCanvasEnabled()"))
        assertFalse("без снимка восьми настроек на каждое событие щипка", body.contains("appSettings()"))
        assertTrue(vm.contains("private fun rotateCanvasEnabled(): Boolean = runCatching { appPrefs().getBoolean(\"rotate_canvas_2f\", true) }.getOrDefault(true)"))
        // ключ и значение по умолчанию - те же, что у переключателя в настройках
        val theme = kt("ui/theme/AppTheme.kt")
        assertTrue(theme.contains("var rotateCanvas by mutableStateOf(p.getBoolean(\"rotate_canvas_2f\", true))"))
        assertTrue(vm.contains("p.getBoolean(\"rotate_canvas_2f\", true)"))
    }

    // ---- 3. Рисование: стабилизатор ----

    /** Копия StrokeStabilizer.add из 0.7.9 (новый список на каждое событие) - эталон для addTo. */
    private class Legacy079Stabilizer(level: Int, density: Float) {
        val level = level.coerceIn(StrokeStabilizer.MIN_LEVEL, StrokeStabilizer.MAX_LEVEL)
        private val unit = if (density.isFinite() && density > 0f) density else 1f
        val ropeRadius = (this.level - 1) * StrokeStabilizer.ROPE_DP_PER_LEVEL * unit
        val alpha = 1f - (this.level - 1) / 9f * (1f - StrokeStabilizer.MIN_ALPHA)
        private val step = StrokeStabilizer.STEP_DP * unit
        private val pressureAlpha = max(alpha, 0.5f)
        val rampLength = max(StrokeStabilizer.RAMP_MIN_DP * unit, ropeRadius * StrokeStabilizer.RAMP_ROPES)
        private val emitStep = StrokeStabilizer.EMIT_DP * unit
        private var travel = 0f; private var lastX = 0f; private var lastY = 0f
        private var started = false
        private var rawX = 0f; private var rawY = 0f; private var rawP = 1f
        private var anchorX = 0f; private var anchorY = 0f
        private var outX = 0f; private var outY = 0f; private var outP = 1f
        val passthrough get() = level == StrokeStabilizer.MIN_LEVEL
        fun begin(x: Float, y: Float, p: Float): StrokeStabilizer.Sample {
            started = true; rawX = x; rawY = y; rawP = p; anchorX = x; anchorY = y; outX = x; outY = y; outP = p
            travel = 0f; lastX = x; lastY = y
            return StrokeStabilizer.Sample(x, y, p)
        }
        fun add(x: Float, y: Float, pressure: Float): List<StrokeStabilizer.Sample> {
            if (!started) return listOf(begin(x, y, pressure))
            if (!x.isFinite() || !y.isFinite()) return emptyList()
            val px = rawX; val py = rawY; val pp = rawP
            rawX = x; rawY = y; rawP = pressure
            if (passthrough) { outX = x; outY = y; outP = pressure; anchorX = x; anchorY = y; return listOf(StrokeStabilizer.Sample(x, y, pressure)) }
            val dist = hypot(x - px, y - py)
            val parts = ceil(dist / step).toInt().coerceIn(1, StrokeStabilizer.MAX_SUBSTEPS)
            val out = ArrayList<StrokeStabilizer.Sample>(minOf(parts, 8))
            val subLen = dist / parts
            for (k in 1..parts) {
                val t = k / parts.toFloat()
                val ix = px + (x - px) * t; val iy = py + (y - py) * t; val ip = pp + (pressure - pp) * t
                travel += subLen
                val ramp = if (travel >= rampLength) 1f else travel / rampLength
                val rope = ropeRadius * ramp
                val a = 1f - ramp * (1f - alpha)
                val dx = ix - anchorX; val dy = iy - anchorY
                val d = hypot(dx, dy)
                if (d > rope) { val pull = (d - rope) / d; anchorX += dx * pull; anchorY += dy * pull }
                outX += (anchorX - outX) * a; outY += (anchorY - outY) * a; outP += (ip - outP) * pressureAlpha
                if (k < parts && hypot(outX - lastX, outY - lastY) < emitStep) continue
                if (k == parts && out.isNotEmpty() && hypot(outX - lastX, outY - lastY) < 0.05f && outP == out.last().pressure) continue
                lastX = outX; lastY = outY
                out += StrokeStabilizer.Sample(outX, outY, outP)
            }
            return out
        }
    }

    private fun strokePoints(seed: Long, n: Int): List<FloatArray> {
        val r = java.util.Random(seed)
        var x = 300f; var y = 400f; var p = 0.5f
        return List(n) {
            // быстрые и медленные участки, повторы точки, редкие скачки и NaN (сбой сенсора)
            val fast = r.nextInt(5) == 0
            x += (r.nextFloat() - 0.5f) * (if (fast) 90f else 6f); y += (r.nextFloat() - 0.5f) * (if (fast) 90f else 6f)
            p = (p + (r.nextFloat() - 0.5f) * 0.2f).coerceIn(0.05f, 1f)
            if (r.nextInt(40) == 0) floatArrayOf(Float.NaN, y, p) else floatArrayOf(x, y, p)
        }
    }

    @Test fun stabilizerAddToMatchesTheOldAddExactly() {
        for (level in 1..10) for (density in floatArrayOf(1f, 2.625f, 3.5f)) for (seed in 1L..4L) {
            val old = Legacy079Stabilizer(level, density)
            val add = StrokeStabilizer(level, density)
            val into = StrokeStabilizer(level, density)
            val reused = ArrayList<StrokeStabilizer.Sample>()
            old.begin(300f, 400f, 0.5f); add.begin(300f, 400f, 0.5f); into.begin(300f, 400f, 0.5f)
            for (pt in strokePoints(seed * 31 + level, 400)) {
                val expected = old.add(pt[0], pt[1], pt[2])
                assertEquals("add, уровень $level", expected, add.add(pt[0], pt[1], pt[2]))
                into.addTo(pt[0], pt[1], pt[2], reused)
                assertEquals("addTo, уровень $level", expected, reused)
            }
            assertEquals("хвост на отпускании тот же", add.finish(), into.finish())
        }
    }

    @Test fun stabilizerAddToClearsTheReusedListAndStartsStrokes() {
        val s = StrokeStabilizer(6, 2f)
        val out = arrayListOf(StrokeStabilizer.Sample(-1f, -1f, -1f))
        s.addTo(10f, 10f, 0.5f, out)   // не начат - первая точка, как add
        assertEquals(listOf(StrokeStabilizer.Sample(10f, 10f, 0.5f)), out)
        s.addTo(Float.NaN, 0f, 1f, out)
        assertTrue("сбой сенсора - пустой список, старые точки не остаются", out.isEmpty())
        s.addTo(40f, 10f, 0.5f, out)
        assertTrue(out.isNotEmpty())
        val passthrough = StrokeStabilizer(1)
        passthrough.begin(0f, 0f, 1f)
        passthrough.addTo(5f, 6f, 0.7f, out)
        assertEquals(listOf(StrokeStabilizer.Sample(5f, 6f, 0.7f)), out)
    }

    @Test fun paintMoveReusesOneListPerSession() {
        val body = vm.substring(vm.indexOf("fun paintMove(sx: Float, sy: Float, pressure: Float) {"), vm.indexOf("fun paintUp() {"))
        assertTrue(body.contains("st.addTo(sx, sy, p, pts)"))
        assertTrue(body.contains("for (i in 0 until pts.size) { val s = pts[i]; paintMoveCore(s.x, s.y, s.pressure) }"))
        assertFalse("без нового списка на каждое событие", body.contains("st.add(sx, sy, p)"))
        assertTrue(vm.contains("private val stabilizedPoints = ArrayList<com.vibetoon.domain.input.StrokeStabilizer.Sample>(8)"))
        // отпускание и отмена - как раньше: хвост догоняет точку отпускания, стабилизатор сбрасывается
        assertTrue(vm.contains("stabilizer?.let { st -> for (s in st.finish()) paintMoveCore(s.x, s.y, s.pressure) }"))
        assertTrue(vm.contains("fun paintCancel() {\n        stabilizer = null; _livePressure.value = null"))
    }

    // ---- 4. Рисование: штампы кисти, ластика и сужения концов ----

    private fun brushes(): List<Pair<String, BrushParams>> = listOf(
        "простая" to BrushParams(),
        "сужение конца" to BrushParams(size = 30f, ext = BrushExtras(endThickness = 0.1f, endOpacity = 0.4f, endLengthPx = 60f)),
        "сужение начала и конца" to BrushParams(size = 18f, ext = BrushExtras(startThickness = 0.2f, startLengthPx = 40f, endThickness = 0.2f, endLengthPx = 40f)),
        "taperPx" to BrushParams(size = 12f, taperPx = 25f),
        "разброс" to BrushParams(size = 40f, rotation = DabRotation.RANDOM, ext = BrushExtras(jitterSize = 0.4f, jitterOpacity = 0.3f, jitterAngle = 0.5f, jitterSpacing = 0.3f, jitterVertical = 0.2f)),
        "скорость" to BrushParams(size = 22f, ext = BrushExtras(speedSize = 60, speedOpacity = 40, speedBlur = 0.3f, pressureOpacity = 0.5f, pressureGamma = 1.6f)),
        "пиксель" to BrushParams(size = 3f, spacing = 0.1f, pixelSnap = true),
        "огромная" to BrushParams(size = 400f, spacing = 0.05f, rotation = DabRotation.TRAJECTORY)
    )

    private fun feed(a: (Float, Float, Float, Long) -> FloatArray, b: (Float, Float, Float, Long) -> FloatArray, pts: List<FloatArray>, onEach: (FloatArray, FloatArray) -> Unit) {
        var t = 0L
        for (pt in pts) { if (!pt[0].isFinite()) continue; t += 4; onEach(a(pt[0], pt[1], pt[2], t), b(pt[0], pt[1], pt[2], t)) }
    }

    /**
     * 0.8.19: кисти, зависящие от направления штриха, изменились сознательно: первый штамп кисти «по траектории» ждёт
     * направления первого отрезка (раньше был повёрнут на 0), на сглаженной кривой направление - касательная, а не
     * хорда (поворот и «Положение поперёк»). Для них сравнивается весь поток штампов (Release0819Test).
     */
    private fun directional(p: BrushParams, curve: Int) =
        p.rotation == DabRotation.TRAJECTORY || (curve != StrokeCurve.OFF && (p.ext.jitterVertical > 0f || p.ext.rotationFollow > 0f))

    @Test fun dabsMatchTheOldStrokerByteForByte() {
        for ((name, params) in brushes()) for (curve in listOf(StrokeCurve.OFF, StrokeCurve.SOFT, StrokeCurve.STRONG)) for (seed in 1L..3L) {
            val old = Legacy079DabStroker(params).apply { this.curve = curve; seed(77); pressureInput = true; speedUnit = 1.5f }
            val now = DabStroker(params).apply { this.curve = curve; seed(77); pressureInput = true; speedUnit = 1.5f }
            if (directional(params, curve)) { sameStream(name, curve, params, old, now, seed); continue }
            assertArrayEquals("$name: начало", old.begin(300f, 400f, 0.5f, 0L), now.begin(300f, 400f, 0.5f, 0L), 0f)
            var dabs = 0
            feed({ x, y, p, t -> old.add(x, y, p, t) }, { x, y, p, t -> now.add(x, y, p, t) }, strokePoints(seed, 300)) { o, n ->
                assertArrayEquals("$name, кривая $curve", o, n, 0f); dabs += n.size
            }
            // наклон пера в середине штриха
            old.setTilt(0.6f, 0.8f, 1.1f); now.setTilt(0.6f, 0.8f, 1.1f)
            assertArrayEquals(old.add(520f, 380f, 0.9f, 5000L), now.add(520f, 380f, 0.9f, 5000L), 0f)
            val tailOld = old.end(); val tailNow = now.end()
            assertArrayEquals("$name: конец штриха (сужение)", tailOld, tailNow, 0f)
            assertTrue("$name: штрих рисует", dabs + tailNow.size > 0)
        }
    }

    /** Весь поток штампов: то же число, размер и непрозрачность; положение - то же (без «Положения поперёк») или в полосе разброса. */
    private fun sameStream(name: String, curve: Int, params: BrushParams, old: Legacy079DabStroker, now: DabStroker, seed: Long) {
        val a = ArrayList<Float>(); val b = ArrayList<Float>()
        fun put(l: ArrayList<Float>, v: FloatArray) { for (x in v) l += x }
        put(a, old.begin(300f, 400f, 0.5f, 0L)); put(b, now.begin(300f, 400f, 0.5f, 0L))
        feed({ x, y, p, t -> old.add(x, y, p, t) }, { x, y, p, t -> now.add(x, y, p, t) }, strokePoints(seed, 300)) { o, n -> put(a, o); put(b, n) }
        old.setTilt(0.6f, 0.8f, 1.1f); now.setTilt(0.6f, 0.8f, 1.1f)
        put(a, old.add(520f, 380f, 0.9f, 5000L)); put(b, now.add(520f, 380f, 0.9f, 5000L))
        put(a, old.end()); put(b, now.end())
        val s = DabStroker.STRIDE
        assertEquals("$name, кривая $curve: число штампов", a.size, b.size)
        assertTrue("$name: штрих рисует", b.isNotEmpty())
        val band = 4f * params.ext.jitterVertical * params.size / 2f + 1e-3f
        for (i in 0 until a.size / s) {
            val o = i * s
            for (f in listOf(DabStroker.R, DabStroker.FLOW, DabStroker.BLUR)) assertEquals("$name, кривая $curve, штамп $i, поле $f", a[o + f], b[o + f], 0f)
            assertEquals("$name: x штампа $i", a[o], b[o], band)
            assertEquals("$name: y штампа $i", a[o + 1], b[o + 1], band)
            assertTrue(b[o + DabStroker.ROT].isFinite())
        }
    }

    @Test fun emptyResultIsOneSharedArray() {
        val st = DabStroker(BrushParams(size = 200f, spacing = 0.5f))
        st.begin(0f, 0f, 1f)
        assertSame("дребезг сенсора", DabStroker.NO_DABS, st.add(0.1f, 0f, 1f))
        assertSame("сдвиг меньше шага", DabStroker.NO_DABS, st.add(1f, 0f, 1f))
        assertEquals(0, DabStroker.NO_DABS.size)
        // сужение конца: штампы удерживаются до конца штриха - пустые ответы без новых массивов
        val tap = DabStroker(BrushParams(size = 30f, ext = BrushExtras(endThickness = 0.1f, endLengthPx = 500f)))
        tap.begin(0f, 0f, 1f)
        for (i in 1..20) assertSame(DabStroker.NO_DABS, tap.add(i * 3f, 0f, 1f))
        assertTrue("удержанные штампы отдаются в конце", tap.end().isNotEmpty())
        assertSame("пустой конец", DabStroker.NO_DABS, DabStroker(BrushParams()).end())
    }

    @Test fun nonEmptyDabsAreFreshArrays() {
        // вызывающий (DabBatch) может хранить отданный массив: следующий вызов его не меняет
        val st = DabStroker(BrushParams(size = 8f))
        st.begin(0f, 0f, 1f)
        // сегмент кривой считается с третьей точки: собираем два непустых ответа подряд
        val got = ArrayList<FloatArray>()
        var x = 0f
        while (got.size < 2 && x < 2000f) { x += 40f; st.add(x, x * 0.25f, 1f).let { if (it.isNotEmpty()) got += it } }
        assertEquals(2, got.size)
        val a = got[0]; val copy = a.copyOf()
        st.add(x + 40f, 0f, 1f)
        val b = got[1]
        assertTrue(a.isNotEmpty() && b.isNotEmpty())
        assertNotSame(a, b)
        assertArrayEquals(copy, a, 0f)
        assertFalse(a === DabStroker.NO_DABS || b === DabStroker.NO_DABS)
    }

    @Test fun brushHotPathKeepsItsCaches() {
        // уже оптимизированное в 0.4.x-0.7.x не потеряно: кружок кисти раз в кадр, обратная деформация - по сцене и слою,
        // пакет штампов в GL один на кадр, пустые штампы не уходят в рендер
        assertTrue(vm.contains("updatePaintCursor(sx, sy, q, paintParams(), defer = true)   // 0.4.8: кружок - раз в кадр"))
        assertTrue(vm.contains("if (deformInvScene !== sc || deformInvId != id) {"))
        assertTrue(vm.contains("private fun sendDabs(d: FloatArray) {\n        if (d.isEmpty()) return"))
        assertTrue(kt("render/VtGLSurfaceView.kt").contains("if (dabBatch.add(dabs, count)) {\n            queueEvent { flushDabs() }"))
        assertTrue(kt("ui/StylusTracker.kt").contains("val buf = historicalPressure?.takeIf { it.size == n } ?: FloatArray(n)"))
    }

    // ---- 5. Сохранность 0.6.1–0.7.9, версия и документы ----

    @Test fun earlierReleasesAreKept() {
        for (p in listOf("domain/perf/FirstIndex.kt", "domain/export/ExportFiles.kt", "domain/anim/KeyFollow.kt",
                "domain/render/TextureRelease.kt", "domain/perf/RefMemo.kt", "domain/export/ExportPixels.kt"))
            assertTrue(p, file("src/main/java/com/vibetoon/$p").exists())
        assertTrue(file("src/main/cpp/render/MeshUploadPolicy.h").exists())
        for (t in listOf("Release079OptimizationTest", "Release078OptimizationTest", "Release077KeyFollowTest", "Release077GpuMemoryTest", "Release077Test", "Release076Test", "Release075Test", "Release074Test"))
            assertTrue(t, file("src/test/java/com/vibetoon/$t.kt").exists())
    }

    @Test fun docsAndVersion() {
        val gradle = file("build.gradle.kts").readText()
        assertTrue(Regex("versionCode = (8\\d|9\\d|\\d{3})").containsMatchIn(gradle))   // 0.8.1: проверка не мешает следующим версиям
        assertTrue(Regex("versionName = \"0\\.(8\\.\\d+|9\\.\\d+)\"").containsMatchIn(gradle))
        val log = file("../docs/CHANGELOG_RU.md").readText()
        assertTrue(log.contains("## 0.8.0") && log.contains("0.6.1–0.8.0"))
        assertTrue(Regex("## Что нового в 0\\.4\\.8–0\\.(8\\.\\d+|9\\.\\d+)").containsMatchIn(file("../docs/RELEASE_NOTES_RU.md").readText()))
        val guide = file("../docs/testing/TESTING_GUIDE_RU.md").readText()
        assertTrue(guide.contains("## 133.") && guide.contains("Release080StrokeGestureTest"))
        assertTrue(file("../docs/SPRINT_SETTINGS_RU.md").readText().contains("#### 0.8.0"))
    }
}
