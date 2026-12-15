package com.vibetoon

import com.vibetoon.domain.paint.BrushExchange
import com.vibetoon.domain.paint.BrushGpu
import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.paint.BrushPreset
import com.vibetoon.domain.paint.BrushPresets
import com.vibetoon.domain.paint.BrushQr
import com.vibetoon.domain.paint.BrushShape
import com.vibetoon.domain.paint.DabStroker
import com.vibetoon.domain.paint.GrainGl
import com.vibetoon.domain.paint.GrainKind
import com.vibetoon.domain.paint.GrainMath
import com.vibetoon.domain.paint.GrainMode
import com.vibetoon.domain.paint.HatchMath
import com.vibetoon.domain.paint.SpeedThickness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 0.8.21 (по образцу Krita): уголь и пастель - зерно «вычитается» из формы штампа, повторные штрихи наслаиваются (зерно
 * бумаги сдвинуто на каждый штрих), у угля плотная середина и «пылинки» по краю, у пастели фактура остаётся при сильном
 * нажиме; штриховки - узор от размера кисти без фактуры на линиях, 6 плотных линий «═», прямоугольники «║» с мягкими
 * светлыми пятнами, линии сходятся внутри крутого поворота, быстрый штрих - тоньше. Сухой маркер не меняется.
 *
 * Модель «Нажим → зерно» здесь - копия формулы kDabFrag / brushext::grainPressure (проверка совпадения - по исходникам).
 */
class Release0821Test {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun kt(path: String) = file("src/main/java/com/vibetoon/$path").readText()
    private fun cpp(path: String) = file("src/main/cpp/$path").readText()
    private fun p(id: String) = BrushPresets.byId(id)!!.params
    private val S = DabStroker.STRIDE

    private fun c01(v: Float) = v.coerceIn(0f, 1f)

    /** brushext::grainPressure (0.8.21). */
    private fun grainPressure(g: Float, pressure: Float, k: Float, shape: Float, shade: Float): Float {
        val pr = c01(pressure); val kk = c01(k); val sh = c01(shade)
        val depth = 1f + 0.2f * kk - kk * pr * (0.95f - 0.35f * sh)
        val gain = 1f + kk * pr * (0.6f - 0.45f * sh)
        return c01((c01(shape) - (1f - c01(g)) * depth) * gain)
    }

    /** brushext::grainOffset (0.8.21). */
    private fun grainOffset(serial: Int): Pair<Float, Float> {
        if (serial == 0) return 0f to 0f
        var h = serial * -1640531535   // 2654435761u
        h = h xor (h ushr 16); h *= -2048144777; h = h xor (h ushr 13)   // 2246822519u
        return (h and 1023) * 0.5f to ((h ushr 10) and 1023) * 0.5f
    }

    /** Зерно кисти [q] в пикселе холста (x, y) со сдвигом штриха: текстура 256 px, масштаб и контраст - как в шейдере. */
    private fun grainAt(q: BrushParams, x: Float, y: Float): Float {
        val tex = GrainMath.texture(q.grain)!!
        val s = max(q.grainScale, 0.05f)
        val ix = Math.floorMod(floor(x / s).toInt(), 256); val iy = Math.floorMod(floor(y / s).toInt(), 256)
        val g = (tex[iy * 256 + ix].toInt() and 0xFF) / 255f
        return c01((g - 0.5f) * q.grainContrast + 0.5f)
    }

    /** Покрытие штриха кисти [q] в квадрате 160 x 160 при нажиме [pr], форме [shape] и сдвиге зерна [off]. */
    private fun cover(q: BrushParams, pr: Float, shape: Float, off: Pair<Float, Float>): FloatArray =
        FloatArray(160 * 160) { i ->
            val x = (i % 160).toFloat(); val y = (i / 160).toFloat()
            grainPressure(grainAt(q, x + off.first, y + off.second), pr, q.ext.pressureGrain, shape, q.ext.grainShade)
        }

    private fun strokeOf(q: BrushParams, pts: List<FloatArray>, pen: Boolean = false, dtMs: Long = -1L): FloatArray {
        val s = DabStroker(q)
        s.seed(7)
        s.pressureInput = pen
        val out = ArrayList<Float>()
        fun put(a: FloatArray) { for (v in a) out += v }
        fun t(i: Int) = if (dtMs < 0) -1L else i * dtMs
        put(s.begin(pts[0][0], pts[0][1], pts[0][2], t(0)))
        for (i in 1 until pts.size) put(s.add(pts[i][0], pts[i][1], pts[i][2], t(i)))
        put(s.end())
        return out.toFloatArray()
    }

    private fun line(x0: Float, y0: Float, dx: Float, dy: Float, n: Int, pr: (Int) -> Float = { 1f }) =
        (0..n).map { floatArrayOf(x0 + dx * it, y0 + dy * it, pr(it)) }

    private fun arc(c: Float, r: Float, sweep: Float, pr: Float = 1f): List<FloatArray> {
        val n = (sweep * r / 4f).roundToInt()
        return (0..n).map { val t = sweep * it / n; floatArrayOf(c + r * cos(t), c + r * sin(t), pr) }
    }

    private fun raster(q: BrushParams, d: FloatArray, w: Int, h: Int) =
        HatchMath.raster(GrainGl.mode(q), d, w, h, q.grainScale, q.spacing, q.size / 2f, q.roundness, q.grainContrast)

    // ================================================================ 1. Уголь

    @Test fun charcoalPresetUsesSubtractedPaperGrain() {
        val q = p("charcoal")
        assertEquals(GrainMode.CANVAS, q.grainMode)
        assertEquals(GrainKind.PENCIL, q.grain)
        assertEquals(1f, q.ext.pressureGrain, 0f)
        assertEquals("без «Объёма»: сильный нажим - плотная середина", 0f, q.ext.grainShade, 0f)
        assertTrue("крошка, а не пятна", q.grainScale <= 0.5f)
        assertTrue(q.ext.pressureOpacity >= 0.5f)
        // путь и нажим в штампах - формула видит нажим
        assertTrue(GrainGl.usesAux(q))
        val gpu = BrushGpu.pack(q, emptyMap())!!
        assertEquals(1f, gpu.ext[BrushGpu.PRESSURE_GRAIN], 0f)
        assertEquals(0f, gpu.ext[BrushGpu.GRAIN_SHADE], 0f)
    }

    @Test fun repeatedCharcoalStrokesLayerInsteadOfErasing() {
        val q = p("charcoal")
        // два штриха лёгким нажимом поверх друг друга: запекание «поверх» (альфа не убывает никогда)
        fun twoStrokes(off1: Pair<Float, Float>, off2: Pair<Float, Float>): FloatArray {
            val a = cover(q, 0.35f, 0.85f, off1); val b = cover(q, 0.35f, 0.85f, off2)
            return FloatArray(a.size) { b[it] + a[it] * (1f - b[it]) }
        }
        // форма 0.85 - мягкая часть штампа (жёсткость угля 0.6), где при лёгком нажиме есть просветы
        val one = cover(q, 0.35f, 0.85f, grainOffset(1))
        val layered = twoStrokes(grainOffset(1), grainOffset(2))
        val sameHoles = twoStrokes(grainOffset(1), grainOffset(1))   // как 0.8.20: зерно на месте
        for (i in one.indices) assertTrue("второй штрих не светлит", layered[i] >= one[i] - 1e-6f)
        fun holes(a: FloatArray) = a.count { it < 0.3f }.toFloat() / a.size
        fun mean(a: FloatArray) = a.average().toFloat()
        assertTrue("наслаивается: ${mean(one)} -> ${mean(layered)}", mean(layered) > mean(one) * 1.25f)
        assertTrue("просветы закрываются: ${holes(one)} -> ${holes(layered)} (без сдвига ${holes(sameHoles)})",
            holes(layered) < holes(sameHoles) * 0.75f)
        // три штриха - ещё плотнее (копится пигмент)
        val c = cover(q, 0.35f, 0.85f, grainOffset(3))
        val three = FloatArray(c.size) { c[it] + layered[it] * (1f - c[it]) }
        assertTrue(mean(three) > mean(layered))
        // сдвиги разных штрихов разные и детерминированы
        assertTrue(grainOffset(1) != grainOffset(2))
        assertEquals(grainOffset(5), grainOffset(5))
        assertEquals(0f to 0f, grainOffset(0))
    }

    @Test fun charcoalLightPressureIsCrumblyFirmPressureIsDenseWithDustAtTheEdge() {
        val q = p("charcoal")
        val off = grainOffset(1)
        val light = cover(q, 0.2f, 1f, off); val firm = cover(q, 1f, 1f, off)
        val edgeFirm = cover(q, 1f, 0.3f, off)
        fun frac(a: FloatArray, f: (Float) -> Boolean) = a.count(f).toFloat() / a.size
        // сильный нажим: середина плотная (как чёрное ядро у Krita)
        assertTrue("плотная середина ${frac(firm) { it > 0.95f }}", frac(firm) { it > 0.95f } > 0.9f)
        // слабый: рассыпчато - заметная доля впадин закрыта меньше чем наполовину, у мягкой части штампа - пустые впадины
        assertTrue("рассыпчато ${frac(light) { it < 0.5f }}", frac(light) { it < 0.5f } > 0.3f)
        assertTrue(frac(cover(q, 0.2f, 0.85f, off)) { it < 0.05f } > 0.15f)
        assertTrue(light.average() < firm.average() * 0.7)
        // край штампа при сильном нажиме - отдельные крупинки («пылинки»), а не ровная кромка и не пусто
        val dust = frac(edgeFirm) { it > 0.3f }
        assertTrue("пылинки по краю: $dust", dust > 0.03f && dust < 0.7f)
        // нажим меняет покрытие плавно (без скачков) и не убывая
        for (g in listOf(0.1f, 0.4f, 0.7f)) {
            var prev = grainPressure(g, 0f, 1f, 1f, 0f)
            for (k in 1..20) {
                val v = grainPressure(g, k / 20f, 1f, 1f, 0f)
                assertTrue(v >= prev - 1e-6f && v - prev < 0.2f); prev = v
            }
        }
        // и прозрачность штриха от нажима («Нажим → непрозрачность» кисти)
        fun flow(pr: Float) = strokeOf(q, line(20f, 100f, 4f, 0f, 40) { pr }, pen = true).let { d -> (0 until d.size / S).map { d[it * S + DabStroker.FLOW] }.average() }
        assertTrue(flow(0.15f) < flow(1f) * 0.7)
    }

    // ================================================================ 2. Пастель

    @Test fun pastelKeepsFineGrainAtFirmPressureAndIsTranslucentWhenLight() {
        val q = p("chalk")
        assertEquals(GrainMode.CANVAS, q.grainMode)
        assertEquals(1f, q.ext.pressureGrain, 0f)
        assertEquals(0.7f, q.ext.grainShade, 1e-6f)
        val off = grainOffset(1)
        val light = cover(q, 0.2f, 1f, off); val firm = cover(q, 1f, 1f, off)
        fun sd(a: FloatArray): Double { val m = a.average(); return sqrt(a.sumOf { (it - m) * (it - m) } / a.size) }
        // сильный нажим: насыщеннее, но фактура видна (не плоская заливка)
        assertTrue("фактура при сильном нажиме ${sd(firm)}", sd(firm) > 0.04)
        assertTrue("светлые крапинки остаются", firm.count { it < 0.8f } > firm.size / 100)
        assertTrue(firm.average() > light.average() * 1.1)
        // слабый нажим: зерно заметнее (больше разброс), прозрачнее
        assertTrue("слабый нажим - зерно заметнее", sd(light) > sd(firm))
        fun flow(pr: Float) = strokeOf(q, line(20f, 100f, 4f, 0f, 40) { pr }, pen = true).let { d -> (0 until d.size / S).map { d[it * S + DabStroker.FLOW] }.average() }
        assertTrue(flow(0.15f) < flow(1f) * 0.8)
        // зерно мелкое, как рельеф кожи: соседние пиксели часто различаются
        var diffs = 0
        for (i in 0 until 160 * 159) if (abs(light[i] - light[i + 160]) > 0.2f) diffs++
        assertTrue("мелкое зерно: $diffs", diffs > 160 * 159 / 50)
    }

    @Test fun grainPressureFormulaIsTheSameInShaderAndPolicy() {
        val paint = cpp("render/Paint.cpp")
        val policy = cpp("render/BrushExtPolicy.h")
        assertTrue(paint.contains("float depth = 1.0 + 0.2 * kg - kg * prs * (0.95 - 0.35 * sh);"))
        assertTrue(paint.contains("float gain = 1.0 + kg * prs * (0.6 - 0.45 * sh);"))
        assertTrue(paint.contains("a = clamp((clamp(a, 0.0, 1.0) - (1.0 - g) * depth) * gain, 0.0, 1.0);"))
        assertTrue(policy.contains("const float depth = 1.f + 0.2f * kk - kk * pr * (0.95f - 0.35f * sh);"))
        assertTrue(policy.contains("const float gain = 1.f + kk * pr * (0.6f - 0.45f * sh);"))
        // с «Нажим → зерно» цвет во впадинах не светлеет (0.8.20: светлый тон поверх чёрного выглядел как ластик)
        val branch = paint.substring(paint.indexOf("if (uPressureGrain > 0.0) {\n            // 0.8.21"))
        assertTrue(branch.substring(0, 600).contains("tone = 1.0;"))
        // сдвиг зерна на штрих: холст - новый номер в начале штриха; превью - без сдвига; песочница - свой номер мазка
        assertTrue(paint.contains("brushext::grainOffset(++strokeSerial_, grainOff_);"))
        assertTrue(paint.contains("if (uPressureGrain > 0.0 && (uGrainMode == 2 || uGrainMode == 3)) guv += uGrainOff;"))
        assertTrue(paint.contains("brushext::grainOffset(sandSerial_, grainOff_);"))
        assertTrue(paint.contains("grainOff_[0] = grainOff_[1] = 0.f;"))
        assertTrue(cpp("render/Renderer.h").contains("uint32_t strokeSerial_ = 0, sandSerial_ = 0;"))
    }

    // ================================================================ 3. Штриховки

    @Test fun hatchPatternScalesWithBrushSizeLikeKrita() {
        // у кисти 497 px (размер с планшета) линии толстые, а не «волоски» через 8 px, как в 0.8.20
        val q = p("hline").copy(size = 497f)
        assertEquals(6, HatchMath.lineCount(q.grainScale))
        val d = strokeOf(q, line(-200f, 350f, 20f, 0f, 70))
        val img = raster(q, d, 1000, 700)
        val hw = HatchMath.patternHalf(q.size / 2f, q.roundness)
        var lines = 0; var prev = 0f; var widest = 0; var run = 0
        for (y in 0 until 700) {
            val c = img[y * 1000 + 500]
            if (c > 0.5f) { run++; widest = max(widest, run) } else run = 0
            if (c > 0.5f && prev <= 0.5f) lines++
            prev = c
        }
        assertEquals("6 линий", 6, lines)
        assertTrue("линия толстая: $widest px при полуширине $hw", widest > 0.12f * hw)
        // промежуток между линиями - около ширины линии (как у Krita)
        val gap = 2f * hw / 6f
        assertTrue(widest < gap * 0.8f && widest > gap * 0.35f)
        // период «║» и сетки тоже от размера кисти
        assertTrue(HatchMath.period(248f, 1f, 1f) > 8f * HatchMath.period(30f, 1f, 1f) * 0.9f)
        assertTrue(cpp("render/Paint.cpp").contains("float base = uBrushR > 0.0 ? uBrushR * max(uRoundness, 0.05) : hw;"))
    }

    @Test fun hatchLinesHaveNoTextureOnThemselves() {
        for (id in listOf("hline", "crosshatch")) {
            val q = p(id)
            val hw = HatchMath.patternHalf(q.size / 2f, q.roundness)
            val per = HatchMath.period(q.size / 2f, q.roundness, q.grainScale)
            // по оси линии покрытие ровное (без шума): «═» - центр линии, сетка - точка на диагонали
            val values = (0 until 400).map { k ->
                val u = 60f + k * 0.5f
                if (id == "hline") {
                    val n = HatchMath.lineCount(q.grainScale); val gap = 2f * hw / n
                    HatchMath.pattern(GrainGl.GL_HATCH_ALONG, u, 2 * gap - hw + gap * 0.5f, hw, 1f, per, q.grainScale)
                } else {
                    // диагональ u + v = период * √2 * m: точка на ней с v в пределах ленты
                    val m = floor(u / (per * 1.41421356f)); val v = (m + 0.5f) * per * 1.41421356f - u
                    if (abs(v) < hw * 0.8f) HatchMath.pattern(GrainGl.GL_HATCH_CROSS, u, v, hw, 1f, per, q.grainScale) else 1f
                }
            }
            assertTrue("$id: ${values.min()}..${values.max()}", values.min() > 0.99f)
        }
        // в шейдере у линий больше нет vnoise
        val paint = cpp("render/Paint.cpp")
        val fn = paint.substring(paint.indexOf("float ribbonPattern("), paint.indexOf("void main()", paint.indexOf("float ribbonPattern(")))
        val along = fn.substring(fn.indexOf("if (mode == 6)"), fn.indexOf("if (mode == 7)"))
        val cross = fn.substring(fn.indexOf("if (mode == 8)"))
        assertTrue(!along.contains("vnoise") && !cross.substring(0, cross.indexOf("return max")).contains("vnoise"))
    }

    @Test fun hatchesGetThinnerWithLightPressureAndFastStrokes() {
        // нажим: «═» - линии тоньше, «║» и сетка - прозрачнее и короче
        val q = p("hline")
        val hw = HatchMath.patternHalf(q.size / 2f, q.roundness)
        val per = HatchMath.period(q.size / 2f, q.roundness, q.grainScale)
        fun lineWidth(prs: Float, half: Float): Int {
            val gap = 2f * half / 6f
            return (0 until 400).count { HatchMath.pattern(GrainGl.GL_HATCH_ALONG, 200f, -half + gap * 2f + it * gap / 400f, half, prs, per, q.grainScale) > 0.5f }
        }
        assertTrue(lineWidth(0.2f, hw * 0.6f) < lineWidth(1f, hw) * 0.6f)
        // скорость: у штриховок «Скорость → толщина» 60 - быстрый штрих уже
        for (id in listOf("hline", "vline", "crosshatch")) {
            val b = p(id)
            assertEquals(BrushPresets.HATCH_SPEED_SIZE, b.ext.speedSize)
            assertTrue(SpeedThickness.factor(b.ext.speedSize, 1f) < 0.65f)
            fun meanR(dt: Long) = strokeOf(b, line(20f, 100f, 6f, 0f, 60), dtMs = dt).let { d -> (0 until d.size / S).map { d[it * S + 2] }.average() }
            val slow = meanR(60L); val fast = meanR(1L)
            assertTrue("$id: быстро $fast / медленно $slow", fast < slow * 0.85)
        }
        // сухой маркер не тронут
        assertEquals(SpeedThickness.NEUTRAL, p("dry_marker").ext.speedSize)
    }

    @Test fun verticalHatchRectanglesRotateWithTheStrokeIncludingUpward() {
        val q = p("vline")
        val hw = HatchMath.patternHalf(q.size / 2f, q.roundness)
        // штрих по диагонали вверх-вправо: прямоугольники стоят поперёк пути (вдоль нормали), а не вдоль осей холста
        val ang = -0.9f
        val tx = cos(ang); val ty = sin(ang); val nx = -ty; val ny = tx
        val d = strokeOf(q, (0..90).map { floatArrayOf(60f + tx * it * 4f, 360f + ty * it * 4f, 1f) })
        val w = 420
        val img = raster(q, d, w, w)
        val x0 = d[0] - tx * d[DabStroker.ARC]; val y0 = d[1] - ty * d[DabStroker.ARC]
        val pu = HatchMath.acrossStep(q.size / 2f, q.roundness, q.grainScale)
        var checked = 0
        for (m in 3..8) {
            val u = (m + 0.5f) * pu
            val cx = x0 + tx * u; val cy = y0 + ty * u
            fun at(along: Float, across: Float): Float {
                val x = (cx + tx * along + nx * across).toInt(); val y = (cy + ty * along + ny * across).toInt()
                return if (x in 0 until w && y in 0 until w) img[y * w + x] else 0f
            }
            // поперёк пути - плотно на всю длину (кроме мягких пятен), вдоль пути - узкий
            val acrossMin = (-6..6).map { at(0f, it * 0.1f * hw) }.max()
            val alongFar = at(pu * 0.45f, 0f)
            assertTrue("прямоугольник $m поперёк пути: $acrossMin / $alongFar", acrossMin > 0.3f && alongFar < 0.05f)
            checked++
        }
        assertEquals(6, checked)
        // вверх: та же формула на прямом штрихе снизу вверх (Release0820Test) - здесь шаг и ширина от размера кисти
        assertTrue(pu > 2f * HatchMath.period(q.size / 2f, q.roundness, q.grainScale))
    }

    @Test fun verticalHatchRectanglesAreSolidWithSoftLightBlotches() {
        val q = p("vline")
        val hw = HatchMath.patternHalf(q.size / 2f, q.roundness)
        val per = HatchMath.period(q.size / 2f, q.roundness, q.grainScale)
        val pu = HatchMath.acrossStep(q.size / 2f, q.roundness, q.grainScale)
        var lightest = 1f; var darkest = 0f; var jump = 0f
        for (m in 0 until 30) {
            var prev = Float.NaN
            for (k in 0..80) {
                val v = -0.9f * hw + k * 0.0225f * hw
                val c = HatchMath.pattern(GrainGl.GL_HATCH_ACROSS, (m + 0.5f) * pu, v, hw, 1f, per, q.grainScale)
                lightest = minOf(lightest, c); darkest = maxOf(darkest, c)
                if (!prev.isNaN()) jump = maxOf(jump, abs(c - prev))
                prev = c
            }
        }
        assertTrue("плотные", darkest > 0.99f)
        assertTrue("светлые пятна есть: $lightest", lightest < 0.6f)
        assertTrue("без дыр: $lightest", lightest >= 0.29f)
        assertTrue("пятна мягкие: скачок $jump", jump < 0.25f)
        // на изгибе - прямоугольник, а не клин: пересчёт пути у края ленты по радиусу поворота
        val r = 60f
        fun width(v: Float) = (0 until (pu * 20).toInt()).count {
            val u = 3 * pu + it / 20f
            val du = (u - 3.5f * pu) * max(1f - v / r, 0f)   // настоящее расстояние вдоль касательной
            HatchMath.pattern(GrainGl.GL_HATCH_ACROSS, u, v, hw, 1f, per, q.grainScale, r, 1f) > 0.05f && abs(du) < pu
        } / 20f * max(1f - v / r, 0f)
        assertEquals(width(0f), width(0.5f * hw), 1.5f)
        assertEquals(width(0f), width(-0.5f * hw), 1.5f)
    }

    @Test fun tightTurnsDoNotFoldTheRibbonIntoMush() {
        // на дуге радиуса меньше полуширины ленты внутренняя часть не заходит за центр поворота (линии сходятся)
        val q = p("hline")
        val hw = HatchMath.patternHalf(q.size / 2f, q.roundness)
        val rr = hw * 0.6f
        val d = strokeOf(q, arc(150f, rr, 4.5f))
        val pr = HatchMath.pairs(d)
        val n = d.size / S
        var turning = 0
        for (i in 3 until n - 3) {
            val pc = HatchMath.piece(pr, i * 2 * S, q.spacing, q.roundness)
            if (pc.turnSide == 0f) continue
            turning++
            assertEquals("радиус поворота куска $i", rr, pc.turnR, rr * 0.3f)
            // за центром поворота - пусто
            val a = floatArrayOf((pc.arc0 + pc.arc1) / 2f, pc.turnSide * (pc.turnR + 2f), hw, 1f, q.size / 2f, 1f)
            assertEquals(0f, HatchMath.fragment(GrainGl.GL_HATCH_ALONG, a, pc, q.grainScale, q.grainContrast, q.size / 2f, true, q.roundness), 0f)
        }
        assertTrue(turning > n / 2)
        // в шейдере: отрезка внутри поворота у штриховок, сухой маркер (9) - без изменений
        val paint = cpp("render/Paint.cpp")
        assertTrue(paint.contains("if (uGrainMode != 9 && vTurn.y * v > vTurn.x) discard;"))
        assertTrue(paint.contains("vTurn = abs(dth) > 1e-4 ? vec2(max(aExt.y - arc0, 0.0) / abs(dth), sign(dth)) : vec2(1.0e6, 0.0);"))
    }

    @Test fun crossHatchIntersectionsAreClean() {
        val q = p("crosshatch")
        val hw = HatchMath.patternHalf(q.size / 2f, q.roundness)
        val per = HatchMath.period(q.size / 2f, q.roundness, q.grainScale)
        val p2 = per * 1.41421356f
        // пересечение диагоналей (линии - на половине периода): u ± v = (m + 0.5)·p2 - покрытие 1; середина ячейки - 0
        for (m in 2..8) {
            val u = (m + 0.5f) * p2; val v = 0f
            assertEquals(1f, HatchMath.pattern(GrainGl.GL_HATCH_CROSS, u, v, hw, 1f, per, q.grainScale), 1e-4f)
            assertEquals(0f, HatchMath.pattern(GrainGl.GL_HATCH_CROSS, u + p2 / 2f, v, hw, 1f, per, q.grainScale), 1e-4f)
        }
        // нажим - тоньше
        fun ink(prs: Float) = (0 until 2000).sumOf { HatchMath.pattern(GrainGl.GL_HATCH_CROSS, 40f + it * 0.37f, (it % 50 - 25) / 25f * hw * 0.8f, hw, prs, per, q.grainScale).toDouble() }
        assertTrue(ink(0.1f) < ink(1f) * 0.8)
        // на прямом штрихе растр равен узору (без наложенных копий и «каши»)
        val d = strokeOf(q, line(20f, 100f, 5f, 0f, 70))
        val img = raster(q, d, 420, 200)
        val x0 = d[0] - d[DabStroker.ARC]
        var worst = 0f
        for (y in (100 - hw + 2f).toInt()..(100 + hw - 2f).toInt()) for (x in 80..300) {
            val ref = HatchMath.pattern(GrainGl.GL_HATCH_CROSS, x + 0.5f - x0, y + 0.5f - 100f, hw, 1f, per, q.grainScale)
            worst = max(worst, abs(img[y * 420 + x] - ref * q.flow.coerceAtMost(1f)))
        }
        assertTrue("отличие $worst", worst < 0.03f)
    }

    // ================================================================ 4. Не тронуто

    @Test fun dryMarkerIsUnchanged() {
        val q = p("dry_marker")
        assertEquals(BrushShape.SQUARE, q.shape)
        assertEquals(52f, q.size, 0f)
        assertEquals(0.08f, q.spacing, 1e-6f)
        assertEquals(0.55f, q.ext.pressureOpacity, 1e-6f)
        assertEquals(GrainGl.GL_RIBBON, GrainGl.mode(q))
        assertTrue(q.roundness < 0.6f && q.flow >= 0.95f)
        val paint = cpp("render/Paint.cpp")
        // ветка сухого маркера в шейдере - как в 0.8.20
        assertTrue(paint.contains("float st = 0.7 * vnoise(vec2(u / (34.0 * S), v / (2.6 * S))) + 0.3 * vnoise(vec2(u / (11.0 * S) + 5.0, v / (2.0 * S)));"))
        assertTrue(paint.contains("tone = 1.0 - uGrainShade * 0.35 * (1.0 - st);"))
    }

    @Test fun undoRedoAndProjectsStoreLayerPixels() {
        // Undo/Redo пишут прямоугольники пикселей слоя (paintEnd/paintRestore), а не штрихи: сдвиг зерна штриха и новые
        // формулы в Undo не участвуют, отмена/повтор возвращают ровно те же пиксели
        val paint = cpp("render/Paint.cpp")
        assertTrue(paint.contains("bool Renderer::paintRestore(int layerId, int x, int y, int w, int h, const uint8_t* rgba)"))
        assertTrue(paint.contains("bool Renderer::paintEnd(bool commit, std::vector<uint8_t>& out)"))
        val restore = paint.substring(paint.indexOf("bool Renderer::paintRestore("))
        assertTrue(!restore.substring(0, restore.indexOf("\n}\n")).contains("grainOff"))
        // формат штампа и проекта (.tsproj) не меняются
        assertEquals(9, S)
        assertTrue(cpp("render/Renderer.h").contains("kDabStride = 9"))
        assertEquals(21, BrushGpu.COUNT)
        // изменённые кисти проходят файл .vtbrush и QR
        val ids = listOf("hline", "vline", "crosshatch", "charcoal", "chalk")
        val list = ids.mapIndexed { i, id -> BrushPreset("user_${i + 1}", BrushPresets.byId(id)!!.title, p(id)) }
        val back = BrushExchange.decodeFull(BrushExchange.encode(list))
        assertNull(back.error)
        for ((a, b) in list.zip(back.items)) assertEquals(a.title, a.params.copy(presetId = "x"), b.params.copy(presetId = "x"))
        for (pr in list) {
            val q = BrushQr.decode(BrushQr.encode(pr, emptyMap())!!.text, emptySet(), emptyMap())
            assertTrue("${pr.title}: ${BrushQr.report(q)}", q.ok)
            assertEquals(pr.params.ext.speedSize, q.result!!.items.single().params.ext.speedSize)
            assertEquals(pr.params.ext.grainShade, q.result!!.items.single().params.ext.grainShade, 1e-3f)
        }
    }

    @Test fun earlierOptimizationsAreKept() {
        assertSame(DabStroker.NO_DABS, DabStroker(p("hline")).begin(1f, 1f, 1f))
        val vm = kt("ui/MainViewModel.kt")
        assertEquals(5, Regex("GrainGl\\.mode\\(").findAll(vm).count())
        assertTrue(Regex("private fun ids\\d+\\(").findAll(kt("ui/i18n/I18nTable.kt")).count() >= 2)
        val paint = cpp("render/Paint.cpp")
        assertTrue(paint.contains("glBindVertexArray(dabVao_)"))
        assertTrue(paint.contains("strokeChain_.reset();"))
        assertEquals(13, BrushPresets.brushes.size)
        // кисти без связи - прежние штампы
        for (id in listOf("pencil", "marker", "charcoal", "chalk", "gouache", "watercolor")) assertTrue(id, !GrainGl.linked(p(id)))
    }

    // ================================================================ 5. Сборка

    @Test fun docsDescribe0821() {
        fun doc(name: String) = (File("../docs/$name").takeIf { it.exists() } ?: File("docs/$name")).readText()
        for (d in listOf("CHANGELOG_RU.md", "RELEASE_NOTES_RU.md", "SPRINT_SETTINGS_RU.md")) assertTrue(d, doc(d).contains("0.8.21"))
        assertTrue(doc("testing/TESTING_GUIDE_RU.md").contains("## 156. 0.8.21"))
    }

    @Test fun versionIs0821() {
        val g = file("build.gradle.kts").readText()
        val code = Regex("versionCode = (\\d+)").find(g)!!.groupValues[1].toInt()
        assertTrue("versionCode $code", code >= 101)
        assertTrue(Regex("versionName = \"0\\.8\\.(2[1-9]|[3-9]\\d)\"").containsMatchIn(g) || Regex("versionName = \"0\\.(9|[1-9]\\d)\\.").containsMatchIn(g))
    }
}
