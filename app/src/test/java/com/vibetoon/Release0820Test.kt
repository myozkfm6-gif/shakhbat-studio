package com.vibetoon

import com.vibetoon.domain.paint.BrushExchange
import com.vibetoon.domain.paint.BrushGpu
import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.paint.BrushPreset
import com.vibetoon.domain.paint.BrushPresets
import com.vibetoon.domain.paint.BrushQr
import com.vibetoon.domain.paint.BrushShape
import com.vibetoon.domain.paint.BrushType
import com.vibetoon.domain.paint.DabStroker
import com.vibetoon.domain.paint.GrainGl
import com.vibetoon.domain.paint.HatchMath
import com.vibetoon.domain.paint.PressureOpacity
import com.vibetoon.domain.paint.StrokeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 0.8.20: штриховки - цельная лента вдоль сглаженной траектории (куски между соседними штампами делят сечения, узор - по
 * длине пути), «Нажим → прозрачность» пера, квадратный сухой маркер-лента, мягкая акварель без каймы, «Обводка»
 * капсулами (реже штампы), рассыпчатые уголь и пастель, объёмнее гуашь.
 */
class Release0820Test {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun kt(path: String) = file("src/main/java/com/vibetoon/$path").readText()
    private fun cpp(path: String) = file("src/main/cpp/$path").readText()
    private fun p(id: String) = BrushPresets.byId(id)!!.params
    private val S = DabStroker.STRIDE

    private fun strokeOf(q: BrushParams, pts: List<FloatArray>, pen: Boolean = false): FloatArray {
        val s = DabStroker(q)
        s.seed(7)
        s.pressureInput = pen
        val out = ArrayList<Float>()
        fun put(a: FloatArray) { for (v in a) out += v }
        put(s.begin(pts[0][0], pts[0][1], pts[0][2]))
        for (i in 1 until pts.size) put(s.add(pts[i][0], pts[i][1], pts[i][2]))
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

    // ================================================================ 1. Штриховки - лента вдоль траектории

    @Test fun hatchesAndDryMarkerAreDrawnAsLinkedRibbon() {
        assertEquals(GrainGl.GL_HATCH_ALONG, GrainGl.mode(p("hline")))
        assertEquals(GrainGl.GL_HATCH_ACROSS, GrainGl.mode(p("vline")))
        assertEquals(GrainGl.GL_HATCH_CROSS, GrainGl.mode(p("crosshatch")))
        assertEquals(GrainGl.GL_RIBBON, GrainGl.mode(p("dry_marker")))
        for (id in listOf("hline", "vline", "crosshatch", "dry_marker", "outline")) {
            assertTrue(id, GrainGl.linked(p(id)))
            assertTrue("$id: путь в штампах", GrainGl.usesAux(p(id)))
        }
        for (id in listOf("pencil", "marker", "watercolor", "charcoal", "chalk", "gouache")) assertFalse(id, GrainGl.linked(p(id)))
        // ластик «Обводки» - обычные штампы
        assertFalse(GrainGl.linked(p("outline").copy(mode = StrokeMode.ERASE)))
        // шаг ленты мелкий - изгиб плавный, без изломов линий
        for (id in listOf("hline", "vline", "crosshatch")) assertEquals(id, BrushPresets.HATCH_SPACING, p(id).spacing, 0f)
    }

    @Test fun neighbouringPiecesShareTheirSectionBitExactly() {
        // без перекрытий и щелей: конец куска и начало следующего - одно и то же сечение (выбор, а не mix в шейдере)
        for (id in listOf("hline", "vline", "crosshatch", "dry_marker")) {
            val q = p(id)
            val d = strokeOf(q, arc(150f, 80f, 4.4f), pen = true)
            val pr = HatchMath.pairs(d)
            val n = d.size / S
            assertTrue(n > 20)
            for (i in 1 until n - 1) {
                val a = HatchMath.piece(pr, i * 2 * S, q.spacing, q.roundness, maxBlend = false)
                val b = HatchMath.piece(pr, (i + 1) * 2 * S, q.spacing, q.roundness, maxBlend = false)
                assertFalse("$id: $i не первый", b.solo)
                for ((ea, sb) in listOf(1 to 0, 3 to 2)) {
                    assertEquals("$id x $i", a.x[ea], b.x[sb], 0f)
                    assertEquals("$id y $i", a.y[ea], b.y[sb], 0f)
                    assertEquals("$id u $i", a.attr[ea][0], b.attr[sb][0], 0f)
                    assertEquals("$id v $i", a.attr[ea][1], b.attr[sb][1], 0f)
                }
                assertEquals(a.arc1, b.arc0, 0f)
            }
        }
    }

    @Test fun straightStrokeIsOneContinuousPatternWithoutStampCopies() {
        // на прямом штрихе растр ленты равен узору, посчитанному прямо в координатах штриха: ни одной наложенной копии
        for (id in listOf("hline", "vline", "crosshatch")) {
            val q = p(id)
            val y0 = 100f
            val d = strokeOf(q, line(20f, y0, 5f, 0f, 70))
            val img = raster(q, d, 420, 200)
            val x0 = d[0] - d[DabStroker.ARC]   // путь отсчитывается от первого штампа
            val hw = HatchMath.patternHalf(q.size / 2f, q.roundness)
            var worst = 0f
            for (y in (y0 - hw + 2f).toInt()..(y0 + hw - 2f).toInt()) for (x in 80..300) {
                val u = x + 0.5f - x0; val v = y + 0.5f - y0
                val ref = HatchMath.pattern(GrainGl.mode(q), u, v, hw, 1f, HatchMath.period(q.size / 2f, q.roundness, q.grainScale), q.grainScale)
                worst = max(worst, abs(img[y * 420 + x] - ref * q.flow.coerceAtMost(1f)))
            }
            assertTrue("$id: отличие от цельного узора $worst", worst < 0.03f)
        }
    }

    @Test fun horizontalHatchLinesStayContinuousOnTurns() {
        val q = p("hline")
        val c = 150f; val rr = 95f
        val d = strokeOf(q, arc(c, rr, 4.6f))
        val w = 300
        val img = raster(q, d, w, w)
        val hw = HatchMath.patternHalf(q.size / 2f, q.roundness)
        val n = HatchMath.lineCount(q.grainScale)
        val gap = 2f * hw / n
        assertTrue("линий $n", n in 6..12)   // как в Krita: несколько тонких параллельных линий
        fun at(rho: Float, t: Float): Float {
            val x = (c + (rr + rho) * cos(t)).toInt(); val y = (c + (rr + rho) * sin(t)).toInt()
            return img[y * w + x]
        }
        for (k in 0 until n) {
            val v = (k + 0.5f) * gap - hw
            var min = 1f
            var t = 0.6f
            while (t < 4.2f) { min = minOf(min, at(v, t)); t += 0.004f }
            assertTrue("линия $k (v=$v) рвётся на повороте: $min", min > 0.3f)
        }
        // между линиями - просвет
        for (k in 1 until n) {
            var mx = 0f
            var t = 0.6f
            while (t < 4.2f) { mx = maxOf(mx, at(k * gap - hw, t)); t += 0.004f }
            assertTrue("просвет $k: $mx", mx < 0.15f)
        }
    }

    @Test fun hatchesFollowUpwardStrokes() {
        // штрих снизу вверх: «═» - цельные вертикальные линии, «║» - горизонтальные прямоугольники через равный шаг пути
        val q = p("hline")
        val d = strokeOf(q, line(200f, 380f, 0f, -5f, 66), pen = true)
        val img = raster(q, d, 400, 400)
        val hw = HatchMath.patternHalf(q.size / 2f, q.roundness)
        val n = HatchMath.lineCount(q.grainScale)
        val gap = 2f * hw / n
        for (k in 0 until n) {
            val x = (200f + (k + 0.5f) * gap - hw).toInt()
            var min = 1f
            for (y in 80..340) min = minOf(min, img[y * 400 + x])
            assertTrue("вверх: линия $k рвётся ($min)", min > 0.3f)
        }
        val v = p("vline")
        val dv = strokeOf(v, line(200f, 380f, 0f, -5f, 66), pen = true)
        val iv = raster(v, dv, 400, 400)
        var peaks = 0; var prev = 0f
        for (y in 340 downTo 80) {
            val c = iv[y * 400 + 200]
            if (c >= 0.15f && prev < 0.05f) peaks++
            if (c >= 0.15f || c < 0.05f) prev = c
        }
        val expected = 260f / HatchMath.acrossStep(v.size / 2f, v.roundness, v.grainScale)
        assertTrue("вверх: штрихов $peaks, ожидалось ~$expected", abs(peaks - expected) <= 2f)
        // прямоугольник, а не овал: на оси и у края ленты штрих одной ширины
        for (y in 120..300) {
            val c = iv[y * 400 + 200]; val e = iv[y * 400 + 200 + (0.55f * HatchMath.halfWidth(v.size / 2f, v.roundness)).toInt()]
            // прямые края: где штрих плотный на оси - он есть и у края ленты; где на оси пусто - пусто и у края
            if (c > 0.3f) assertTrue("строка $y: край штриха скруглён ($c / $e)", e > 0.05f)
            if (c < 0.005f) assertTrue("строка $y: лишнее у края ($c / $e)", e < 0.05f)
        }
    }

    @Test fun verticalHatchRectanglesEachDrawnOnceAndBendWithTheArc() {
        val q = p("vline")
        val pu = HatchMath.acrossStep(q.size / 2f, q.roundness, q.grainScale)
        val d = strokeOf(q, line(20f, 200f, 5f, 0f, 160))
        val pr = HatchMath.pairs(d)
        val n = d.size / S
        val total = d[(n - 1) * S + DabStroker.ARC]
        // каждый штрих (центр на пути) лежит ровно в одном куске ленты - без наложения копий и без пропусков
        var m = 1
        while ((m + 0.5f) * pu < total - 10f) {
            val centre = (m + 0.5f) * pu
            var owners = 0
            for (i in 0 until n) {
                val pc = HatchMath.piece(pr, i * 2 * S, q.spacing, q.roundness, maxBlend = false)
                if (centre >= pc.arc0 && centre < pc.arc1) owners++
            }
            assertEquals("штрих $m", 1, owners)
            m++
        }
        // на дуге штрихи идут через равный шаг пути и стоят поперёк пути
        val c = 150f; val rr = 90f
        val ad = strokeOf(q, arc(c, rr, 4.4f))
        val img = raster(q, ad, 300, 300)
        var peaks = 0; var prev = 0f
        var t = 0.8f
        while (t < 4.0f) {
            val v = img[(c + rr * sin(t)).toInt() * 300 + (c + rr * cos(t)).toInt()]
            if (v >= 0.15f && prev < 0.05f) peaks++
            if (v >= 0.15f || v < 0.05f) prev = v
            t += 0.5f / rr
        }
        val expected = (4.0f - 0.8f) * rr / pu
        assertTrue("штрихов $peaks, ожидалось ~$expected", abs(peaks - expected) <= expected * 0.1f + 2f)
        // прямоугольник с карандашной фактурой: ширина одна по всей длине, внутри - неровный тон, но без дыр
        val hw = HatchMath.patternHalf(q.size / 2f, q.roundness)
        fun width(v: Float): Int = (0 until (pu * 10).toInt()).count { HatchMath.pattern(GrainGl.GL_HATCH_ACROSS, 3 * pu + it / 10f, v, hw, 1f, HatchMath.period(q.size / 2f, q.roundness, q.grainScale)) > 0.05f }
        assertEquals(width(0f).toFloat(), width(0.6f * hw).toFloat(), 2f)
        val inside = (0 until 40).map { HatchMath.pattern(GrainGl.GL_HATCH_ACROSS, 3.5f * pu, -0.7f * hw + it * 0.035f * hw, hw, 1f, HatchMath.period(q.size / 2f, q.roundness, q.grainScale)) }
        assertTrue("без дыр", inside.min() > 0.2f)
        // 0.8.21: вместо карандашной фактуры - мягкие светлые пятна (Release0821Test), здесь только «без дыр»
    }

    @Test fun crossHatchGridBendsWithTheStrokeWithoutMush() {
        val q = p("crosshatch")
        val period = HatchMath.period(q.size / 2f, q.roundness, q.grainScale)
        val c = 150f; val rr = 90f
        val d = strokeOf(q, arc(c, rr, 4.4f))
        val img = raster(q, d, 300, 300)
        var peaks = 0; var prev = 0f
        var t = 0.8f
        while (t < 4.0f) {
            val v = img[(c + rr * sin(t)).toInt() * 300 + (c + rr * cos(t)).toInt()]
            if (v >= 0.4f && prev < 0.4f) peaks++
            prev = v; t += 0.4f / rr
        }
        val expected = (4.0f - 0.8f) * rr / (period * 1.41421356f)
        assertTrue("пересечений $peaks, ожидалось ~$expected", abs(peaks - expected) <= expected * 0.12f + 2f)
        // не «каша»: на дуге больше половины ленты - просветы между диагоналями
        val hw = HatchMath.halfWidth(q.size / 2f, q.roundness)
        var dense = 0; var all = 0
        t = 1f
        while (t < 3.8f) {
            var rho = -hw + 3f
            while (rho < hw - 3f) {
                all++
                if (img[(c + (rr + rho) * sin(t)).toInt() * 300 + (c + (rr + rho) * cos(t)).toInt()] > 0.5f) dense++
                rho += 1f
            }
            t += 0.01f
        }
        assertTrue("доля линий $dense / $all", dense < all * 0.5f && dense > all * 0.1f)
    }

    @Test fun lightPressureThinsAndFadesHatches() {
        for (id in listOf("hline", "vline", "crosshatch")) {
            val q = p(id)
            fun ink(pr: Float): Float {
                val d = strokeOf(q, line(20f, 100f, 5f, 0f, 70) { pr }, pen = true)
                return raster(q, d, 400, 200).sum()
            }
            val light = ink(0.15f); val firm = ink(1f)
            assertTrue("$id: нажим $light / $firm", light < firm * 0.75f && light > firm * 0.1f)
        }
        // «═»: число линий постоянно, при слабом нажиме лента уже - линии сходятся, а не пропадают
        val q = p("hline")
        val d = strokeOf(q, line(20f, 100f, 5f, 0f, 70) { 0.2f }, pen = true)
        val img = raster(q, d, 400, 200)
        var lines = 0; var prev = 0f
        for (y in 40..160) { val c = img[y * 400 + 200]; if (c > 0.2f && prev <= 0.2f) lines++; prev = c }
        assertEquals(HatchMath.lineCount(q.grainScale), lines)
    }

    // ================================================================ 2. «Нажим → прозрачность»

    @Test fun pressureOpacitySettingMakesLightStylusStrokesTranslucent() {
        val pencil = p("pencil")
        assertEquals(40, PressureOpacity.DEFAULT)
        assertEquals(0.4f, PressureOpacity.strength(pencil, 40, stylus = true), 1e-6f)
        // палец и мышь - без изменений, тот же объект (штрих бит в бит как раньше)
        assertSame(pencil, PressureOpacity.apply(pencil, 40, stylus = false))
        assertSame(pencil, PressureOpacity.apply(pencil, 0, stylus = true))
        // маркер, «Обводка», ластик - только свои значения
        for (q in listOf(p("marker"), p("outline"), pencil.copy(mode = StrokeMode.ERASE))) assertSame(q, PressureOpacity.apply(q, 100, stylus = true))
        // своё значение кисти сильнее общего - остаётся
        val ch = p("charcoal")
        assertEquals(ch.ext.pressureOpacity, PressureOpacity.strength(ch, 10, true), 0f)
        // мусор из настроек
        assertEquals(100, PressureOpacity.sanitize(5000)); assertEquals(0, PressureOpacity.sanitize(-3))
        assertEquals(1f, PressureOpacity.factor(0.8f, Float.NaN), 0f)
        assertEquals(0.6f, PressureOpacity.factor(0.5f, 0.2f), 1e-6f)
        // в штрихе: лёгкое касание пером заметно прозрачнее
        val tuned = PressureOpacity.apply(pencil, PressureOpacity.DEFAULT, stylus = true)
        fun flow(q: BrushParams, pr: Float) = strokeOf(q, line(20f, 100f, 4f, 0f, 60) { pr }, pen = true).let { d -> (0 until d.size / S).map { d[it * S + DabStroker.FLOW] }.average() }
        assertTrue(flow(tuned, 0.15f) < flow(tuned, 1f) * 0.75)
        assertEquals(flow(p("marker"), 0.15f), flow(PressureOpacity.apply(p("marker"), 100, true), 0.15f), 0.0)
        // кисти, где это важно, прозрачнее при слабом нажиме и сами по себе (как в Krita)
        for (id in listOf("hline", "vline", "crosshatch", "dry_marker", "watercolor", "charcoal", "chalk")) assertTrue(id, p(id).ext.pressureOpacity >= 0.4f)
        assertEquals(0f, p("marker").ext.pressureOpacity, 0f)
    }

    @Test fun pressureOpacityIsWiredIntoStylusSettingsAndStrokes() {
        val theme = kt("ui/theme/AppTheme.kt")
        assertTrue(theme.contains("\"pressure_opacity\""))
        assertTrue(theme.contains("putInt(com.vibetoon.domain.paint.PressureOpacity.PREF"))
        assertTrue("сброс настроек пера", theme.contains("pressureOpacity = com.vibetoon.domain.paint.PressureOpacity.DEFAULT"))
        assertEquals(PressureOpacity.PREF, "pressure_opacity")
        val stylus = kt("ui/shell/StylusSettings.kt")
        assertEquals("вкладка «Стилус» и быстрые настройки", 2, Regex("Нажим → прозрачность: \\$\\{st.pressureOpacity}%").findAll(stylus).count())
        assertTrue(kt("domain/ui/StylusQuick.kt").contains("PRESSURE_OPACITY(\"Нажим → прозрачность\""))
        val vm = kt("ui/MainViewModel.kt")
        assertTrue("холст", vm.contains("com.vibetoon.domain.paint.PressureOpacity.apply(it, pressureOpacitySetting(), strokeStylus)"))
        assertTrue("песочница «Студии кистей»", vm.contains("pressureOpacitySetting(), stylus)   // 0.8.20"))
        val table = kt("ui/i18n/I18nTable.kt")
        assertTrue(table.contains("Нажим → прозрачность"))
    }

    // ================================================================ 3. Кисти

    @Test fun dryMarkerIsSquareRibbonWithSoftStreaks() {
        val q = p("dry_marker")
        assertEquals(BrushShape.SQUARE, q.shape)
        assertTrue(q.flow >= 0.95f && q.grainContrast < 1f)
        val d = strokeOf(q, line(20f, 100f, 5f, 0f, 70))
        val img = raster(q, d, 420, 200)
        val hw = HatchMath.halfWidth(q.size / 2f, q.roundness)
        // квадратный конец: у последнего штампа край ленты такой же плотный, как ось (не скругление)
        val n = d.size / S
        val xe = (d[(n - 1) * S] - 1f).toInt()
        val axis = img[100 * 420 + xe]; val side = img[(100 + (0.8f * hw).toInt()) * 420 + xe]
        assertTrue("квадратный конец: $side / $axis", side > axis * 0.75f)
        // мягкие волокна: тон внутри меняется, но плавно - без резких полос
        var mn = 1f; var mx = 0f; var jump = 0f
        for (y in (100 - hw * 0.7f).toInt()..(100 + hw * 0.7f).toInt()) for (x in 120..300) {
            val c = img[y * 420 + x]
            mn = minOf(mn, c); mx = maxOf(mx, c)
            jump = maxOf(jump, abs(c - img[(y + 1) * 420 + x]), abs(c - img[y * 420 + x + 1]))
        }
        assertTrue("волокна есть: $mn..$mx", mx - mn > 0.04f)
        assertTrue("волокна мягкие: скачок $jump", jump < 0.1f)
        // край - сглаженный (без лесенки): на диагональном штрихе есть полупрозрачные пиксели края
        val dd = strokeOf(q, line(40f, 40f, 4f, 4f, 60))
        val di = raster(q, dd, 320, 320)
        assertTrue(di.count { it > 0.1f && it < 0.6f } > 100)
    }

    @Test fun watercolorIsSoftWithoutHardRim() {
        val w = p("watercolor")
        assertEquals(BrushType.WATERCOLOR, w.ext.type)
        assertTrue(w.hardness <= 0.35f && w.flow <= 0.3f)
        val frag = cpp("render/Paint.cpp").substringAfter("const char* kDabFrag").substringBefore(")\";")
        assertFalse("резкая кайма 0.8.19", frag.contains("a *= 0.45 + 0.55 * rim;"))
        assertTrue(frag.contains("a *= (0.82 + 0.18 * rim) * (0.35 + 0.65 * a);"))
        // модель шейдера: покрытие монотонно растёт от края к середине - кольца у края нет
        fun shaded(a: Float): Float { val rim = 4f * a * (1f - a); return a * (0.82f + 0.18f * rim) * (0.35f + 0.65f * a) }
        var prev = 0f
        for (i in 1..100) { val v = shaded(i / 100f); assertTrue("a=${i / 100f}", v >= prev); prev = v }
        // старая формула давала провал в середине штампа относительно кольца
        fun old(a: Float): Float { val rim = 4f * a * (1f - a); return a * (0.45f + 0.55f * rim) }
        assertTrue(old(1f) < old(0.75f))
    }

    @Test fun charcoalIsCrumblyNotFlatAndPastelSaturatesWithPressure() {
        val ch = p("charcoal")
        assertEquals("максимум: просветы зерна не закрашиваются повторными штампами", StrokeMode.CAP_OPACITY, ch.mode)
        assertTrue(ch.ext.pressureGrain >= 1f && ch.ext.pressureOpacity >= 0.5f && ch.grainContrast >= 1.25f)   // 0.8.21: 1.3, мельче зерно
        val chalk = p("chalk")
        assertTrue(chalk.ext.pressureGrain >= 1f && chalk.ext.pressureOpacity >= 0.4f)
        for (q in listOf(ch, chalk)) {
            val g = BrushGpu.pack(q, emptyMap())!!
            assertEquals(1f, g.ext[BrushGpu.AUX], 0f)
            assertTrue(cpp("render/Paint.cpp").contains("uPressureGrain"))
        }
        val gouache = p("gouache")
        assertTrue(gouache.ext.grainShade >= 0.85f && gouache.grainContrast > 1.2f)
        assertTrue(gouache.opacity >= 0.99f && gouache.flow >= 0.99f)
    }

    @Test fun outlineUsesCapsulesAndFewerDabs() {
        val o = p("outline")
        assertEquals(0.3f, BrushPresets.OUTLINE_SPACING, 0f)
        assertEquals(BrushPresets.OUTLINE_SPACING, o.spacing, 0f)
        val fast = line(10f, 300f, 40f, 0f, 50)
        val now = strokeOf(o, fast).size / S
        val before = strokeOf(o.copy(spacing = 0.06f), fast).size / S
        assertTrue("штампов $now против $before (0.8.18)", now <= before * 0.3f)
        // путь в штампах есть и при разбросе цвета (у «Обводки» он не действует) - капсулы всегда связаны
        val jit = o.copy(ext = o.ext.copy(jitterHue = 0.3f))
        assertTrue(GrainGl.usesAux(jit) && GrainGl.linked(jit))
        assertEquals(0f, BrushGpu.pack(jit, emptyMap())!!.ext[BrushGpu.HSV], 0f)
        val paint = cpp("render/Paint.cpp")
        val frag = paint.substringAfter("const char* kDabFrag").substringBefore(")\";")
        assertTrue(frag.contains("uLink == 2 && uErase == 0"))
        assertTrue("капсулы копятся максимумом", cpp("render/BrushExtPolicy.h").contains("if (type == kTypeOutline && mode != 2) return kLinkCapsule;"))
    }

    // ================================================================ 4. Движок, обмен, сохранность

    @Test fun gpuCarriesBrushRadiusAndShaderLinksDabs() {
        assertEquals(21, BrushGpu.COUNT)
        assertEquals(20, BrushGpu.BRUSH_RADIUS)
        val g = BrushGpu.pack(p("hline"), emptyMap())!!
        assertEquals(p("hline").size / 2f, g.ext[BrushGpu.BRUSH_RADIUS], 0f)
        val policy = cpp("render/BrushExtPolicy.h")
        for (s in listOf("kCount = 21", "kBrushRadius,", "kRibbon = 9", "chainPairs", "dabContinues", "pairBounds", "linkMode")) assertTrue(s, policy.contains(s))
        val paint = cpp("render/Paint.cpp")
        val vert = paint.substringAfter("const char* kDabVert").substringBefore(")\";")
        val frag = paint.substringAfter("const char* kDabFrag").substringBefore(")\";")
        assertTrue(vert.contains("p = end1 ? c1 : c0;"))   // общее сечение - выбор, а не mix
        assertTrue(vert.contains("flat out vec4 vSeg;") && frag.contains("flat in vec4 vSeg;"))
        // одинаковая точность uniform в обоих шейдерах (иначе программа не линкуется на устройстве)
        assertTrue(vert.contains("uniform highp int uLink;") && frag.contains("uniform highp int uLink;"))
        assertTrue(frag.contains("float ribbonPattern(int mode"))
        // запекание и Undo задевают кусок от предыдущего штампа (он мог прийти прошлым пакетом)
        assertTrue(paint.contains("brushext::pairBounds(linkPairs_.data(), count, 4.f, linkBox_);"))
        assertTrue(paint.contains("pbx0_ = std::min(pbx0_, x0)"))
        val reserved = Regex("\\b(?:float|int|vec2|vec3|vec4|bool)\\s+(half|fixed|input|output|filter|sample|common|partition|active|long|short|double|unsigned|cast|namespace|using|external|interface|public|static|extern|inline|class|union|enum|typedef|template|this|goto|sizeof|packed|superp)\\b")
        for (src in listOf(frag, vert)) assertNull(reserved.find(src)?.value, reserved.find(src))
    }

    @Test fun nanPressureDoesNotPoisonTheStroke() {
        for (id in listOf("chalk", "charcoal", "dry_marker", "hline")) {
            val q = p(id)
            val d = strokeOf(q, line(20f, 100f, 5f, 0f, 30) { if (it == 10) Float.NaN else 0.6f }, pen = true)
            assertTrue(id, d.isNotEmpty())
            for (i in 0 until d.size / S) assertTrue("$id: штамп $i", d[i * S + 2].isFinite() && d[i * S + DabStroker.FLOW].isFinite())
        }
    }

    @Test fun changedBrushesSurviveFileQrAndProjectExchange() {
        val ids = listOf("hline", "vline", "crosshatch", "dry_marker", "watercolor", "charcoal", "chalk", "gouache", "outline")
        val list = ids.mapIndexed { i, id -> BrushPreset("user_${i + 1}", BrushPresets.byId(id)!!.title, p(id)) }
        val back = BrushExchange.decodeFull(BrushExchange.encode(list))
        assertNull(back.error)
        for ((a, b) in list.zip(back.items)) assertEquals(a.title, a.params.copy(presetId = "x"), b.params.copy(presetId = "x"))
        for (pr in list) {
            val enc = BrushQr.encode(pr, emptyMap())!!
            val q = BrushQr.decode(enc.text, emptySet(), emptyMap())
            assertTrue("${pr.title}: ${BrushQr.report(q)}", q.ok)
            assertEquals(pr.params.shape, q.result!!.items.single().params.shape)
        }
        // проект (.tsproj) хранит пиксели слоёв, а не штампы: формат штампа (9 чисел) и проекта не меняются
        assertEquals(9, S)
        assertTrue(cpp("render/Renderer.h").contains("kDabStride = 9"))
    }

    @Test fun earlierOptimizationsAreKept() {
        val s = DabStroker(p("hline"))
        assertSame(DabStroker.NO_DABS, s.begin(1f, 1f, 1f))
        val vm = kt("ui/MainViewModel.kt")
        assertEquals(5, Regex("GrainGl\\.mode\\(").findAll(vm).count())
        // таблица переводов разбита на куски (предел метода JVM)
        assertTrue(Regex("private fun ids\\d+\\(").findAll(kt("ui/i18n/I18nTable.kt")).count() >= 2)
        // кисти без связи рисуются штампами как раньше: в Paint.cpp прежний путь instanced-штампов остаётся
        assertTrue(cpp("render/Paint.cpp").contains("glBindVertexArray(dabVao_)"))
        // 13 кистей в меню
        assertEquals(13, BrushPresets.brushes.size)
    }

    // ================================================================ 5. Сборка

    @Test fun docsDescribe0820() {
        fun doc(name: String) = (File("../docs/$name").takeIf { it.exists() } ?: File("docs/$name")).readText()
        for (d in listOf("CHANGELOG_RU.md", "RELEASE_NOTES_RU.md", "SPRINT_SETTINGS_RU.md")) assertTrue(d, doc(d).contains("0.8.20"))
        assertTrue(doc("testing/TESTING_GUIDE_RU.md").contains("## 155. 0.8.20"))
        assertTrue(doc("RELEASE_NOTES_RU.md").contains("Нажим → прозрачность"))
    }

    @Test fun versionIs0820() {
        val g = file("build.gradle.kts").readText()
        val code = Regex("versionCode = (\\d+)").find(g)!!.groupValues[1].toInt()
        assertTrue("versionCode $code", code >= 100)
        assertTrue(Regex("versionName = \"0\\.8\\.(2\\d|[3-9]\\d)\"").containsMatchIn(g) || Regex("versionName = \"0\\.(9|[1-9]\\d)\\.").containsMatchIn(g))
    }
}
