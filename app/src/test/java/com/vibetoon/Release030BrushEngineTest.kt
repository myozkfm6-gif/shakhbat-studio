package com.vibetoon

import com.vibetoon.domain.paint.BrushBlend
import com.vibetoon.domain.paint.BrushExchange
import com.vibetoon.domain.paint.BrushExtras
import com.vibetoon.domain.paint.BrushMath
import com.vibetoon.domain.paint.BrushPackage
import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.paint.BrushPreset
import com.vibetoon.domain.paint.BrushPresets
import com.vibetoon.domain.paint.BrushTexture
import com.vibetoon.domain.paint.BrushTextures
import com.vibetoon.domain.paint.BrushType
import com.vibetoon.domain.paint.DabStroker
import com.vibetoon.domain.paint.ExchangeError
import com.vibetoon.domain.paint.GrainKind
import com.vibetoon.domain.paint.SpeedThickness
import com.vibetoon.domain.paint.StrokeMode
import com.vibetoon.domain.paint.StrokeSpeed
import com.vibetoon.domain.paint.TextureError
import com.vibetoon.domain.paint.TextureId
import com.vibetoon.domain.project.MiniJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 0.3.0: движок своих кистей - скорость, расширенные параметры, штампы, текстуры, обмен v2 и пакет .vtbrush. */
class Release030BrushEngineTest {
    private val base = BrushParams(size = 20f, spacing = 0.25f, minSizePercent = 0.2f)

    private class Dab(val x: Float, val y: Float, val r: Float, val flow: Float, val rot: Float, val blur: Float, val h: Float, val s: Float, val v: Float)

    private fun split(a: FloatArray): List<Dab> {
        assertEquals(0, a.size % DabStroker.STRIDE)
        return (0 until a.size / DabStroker.STRIDE).map { i -> val o = i * DabStroker.STRIDE; Dab(a[o], a[o + 1], a[o + 2], a[o + 3], a[o + 4], a[o + 5], a[o + 6], a[o + 7], a[o + 8]) }
    }

    /** Прямая линия длиной [len] px, точки через [step] px и [dtMs] мс. */
    private fun stroke(params: BrushParams, len: Float = 600f, step: Float = 4f, dtMs: Long = -1, pressure: Float = 1f, setup: (DabStroker) -> Unit = {}): Pair<List<List<Dab>>, List<Dab>> {
        val s = DabStroker(params).also(setup)
        val batches = ArrayList<List<Dab>>()
        val n = (len / step).toInt()
        fun t(i: Int) = if (dtMs < 0) -1L else 1000L + i * dtMs
        batches += split(s.begin(0f, 0f, pressure, t(0)))
        for (i in 1..n) batches += split(s.add(i * step, 0f, pressure, t(i)))
        batches += split(s.end())
        return batches to batches.flatten()
    }

    private fun ext(e: BrushExtras) = base.copy(ext = e)

    // ------------------------------------------------------------------ скорость

    @Test fun speedFactorIsNeutralAt100AndScalesBothWays() {
        assertEquals(1f, SpeedThickness.factor(100, 1f), 1e-6f)
        assertEquals(1f, SpeedThickness.factor(-100, 0f), 1e-6f)          // стоящий палец - без эффекта
        assertEquals(0.5f, SpeedThickness.factor(50, 1f), 1e-6f)          // меньше 100 - быстрый штрих тоньше
        assertEquals(2f, SpeedThickness.factor(200, 1f), 1e-6f)           // больше 100 - толще
        assertEquals(SpeedThickness.K_MIN, SpeedThickness.factor(-100, 1f), 1e-6f)   // 1 - 2 = -1 -> нижний предел
        assertEquals(SpeedThickness.K_MAX, SpeedThickness.factor(1000, 1f), 1e-6f)    // 1 + 9 = 10
        assertEquals(1f, SpeedThickness.factor(300, Float.NaN), 1e-6f)
        assertEquals(3f, SpeedThickness.factor(300, 5f), 1e-6f)            // скорость за пределом нормы обрезается до 1
    }

    @Test fun speedLimitDependsOnBrushKind() {
        val air = BrushPresets.byId("airbrush")!!.params
        assertTrue(SpeedThickness.isSprayLike(air))
        assertEquals(1000, SpeedThickness.maxFor(air))
        assertTrue(SpeedThickness.isSprayLike(base.copy(grain = GrainKind.SCREENTONE)))
        assertFalse(SpeedThickness.isSprayLike(BrushPresets.byId("pen")!!.params))
        assertEquals(500, SpeedThickness.maxFor(base))
        assertEquals(500, SpeedThickness.clamp(900, base))
        assertEquals(900, SpeedThickness.clamp(900, air))
        assertEquals(-100, SpeedThickness.clamp(-500, air))
    }

    @Test fun strokeSpeedSurvivesZeroDtSpikesAndClockJumps() {
        val s = StrokeSpeed()
        s.reset(0)
        // пачка исторических точек с одним временем: деления на ноль нет, расстояние копится
        repeat(5) { assertEquals(0f, s.sample(10f, 0)) }
        val v = s.sample(0f, 10)                       // 50 dp за 10 мс = 5 dp/мс
        assertTrue(v > 0f && v.isFinite())
        // скачок при отрыве (огромное расстояние за 4 мс) ограничен V_MAX, сглаживание не даёт прыгнуть до него
        val before = s.smoothed
        s.sample(100000f, 14)
        assertTrue(s.smoothed <= StrokeSpeed.V_MAX)
        assertTrue(s.smoothed > before)
        // часы назад: без обновления
        val keep = s.smoothed
        assertEquals(keep, s.sample(10f, 5), 0f)
        // NaN/отрицательное расстояние не портит значение
        s.sample(Float.NaN, 40); s.sample(-5f, 80)
        assertTrue(s.smoothed.isFinite() && s.smoothed >= 0f)
        // долгая пауза: скорость падает, а не растёт
        val slow = StrokeSpeed(); slow.reset(0); slow.sample(30f, 10); val fast = slow.smoothed
        slow.sample(30f, 5000)
        assertTrue(slow.smoothed < fast)
        assertTrue(slow.normalized() in 0f..1f)
    }

    @Test fun strokeSpeedConvergesToSteadyVelocity() {
        val s = StrokeSpeed()
        s.reset(0)
        var t = 0L
        repeat(60) { t += 8; s.sample(16f, t) }      // 2 dp/мс
        assertEquals(2f, s.smoothed, 0.05f)
        assertEquals(2f / 3f, s.normalized(), 0.02f)
    }

    // ------------------------------------------------------------------ BrushExtras

    @Test fun extrasSanitizeReplacesNanClampsAndSwapsMinMax() {
        val bad = BrushExtras(startThickness = Float.NaN, endOpacity = 7f, blur = -1f, jitterVertical = 9f, patternScale = 0f,
            pressureGamma = Float.NaN, minSizePx = 300f, maxSizePx = 20f, speedSize = 5000, speedOpacity = -999, tipId = "../evil", patternId = "t0123456789abcdef")
        val e = BrushExtras.sanitize(bad, SpeedThickness.MAX)
        assertEquals(1f, e.startThickness)
        assertEquals(1f, e.endOpacity)
        assertEquals(0f, e.blur)
        assertEquals(2f, e.jitterVertical)
        assertEquals(0.1f, e.patternScale)
        assertEquals(1f, e.pressureGamma)
        assertEquals(20f, e.minSizePx); assertEquals(300f, e.maxSizePx)
        assertEquals(SpeedThickness.MAX, e.speedSize)
        assertEquals(SpeedThickness.MIN, e.speedOpacity)
        assertNull(e.tipId)
        assertEquals("t0123456789abcdef", e.patternId)
        assertEquals(BrushExtras.DEFAULT, BrushExtras.sanitize(BrushExtras.DEFAULT))
    }

    @Test fun extrasFlagsReflectRealEffect() {
        val d = BrushExtras.DEFAULT
        assertFalse(d.usesSpeed || d.hasJitter || d.hasStartTaper || d.hasEndTaper)
        assertFalse(BrushExtras(endLengthPx = 100f).hasEndTaper)             // длина без сужения - ничего не делает
        assertTrue(BrushExtras(endLengthPx = 100f, endThickness = 0f).hasEndTaper)
        assertFalse(BrushExtras(startThickness = 0f).hasStartTaper)           // сужение без длины
        assertTrue(BrushExtras(speedSize = 101).usesSpeed)
        assertTrue(BrushExtras(jitterHue = 0.1f).hasJitter)
    }

    // ------------------------------------------------------------------ DabStroker

    @Test fun defaultExtrasKeepStrokeIdenticalTo02() {
        val (_, a) = stroke(base)
        assertTrue(a.size > 50)
        for (d in a) { assertEquals(0f, d.blur); assertEquals(0f, d.h); assertEquals(0f, d.s); assertEquals(0f, d.v); assertEquals(0f, d.rot) }
        // время точек без динамики скорости ничего не меняет
        val (_, b) = stroke(base, dtMs = 2)
        assertEquals(a.size, b.size)
        for (i in a.indices) { assertEquals(a[i].x, b[i].x, 0f); assertEquals(a[i].r, b[i].r, 0f); assertEquals(a[i].flow, b[i].flow, 0f) }
    }

    @Test fun startTaperGrowsFromConfiguredThickness() {
        val (_, a) = stroke(ext(BrushExtras(startThickness = 0.2f, startOpacity = 0.5f, startLengthPx = 200f)))
        val full = BrushMath.radiusAt(base, 1f)
        assertEquals(full * 0.2f, a.first().r, 0.01f)
        assertEquals(0.5f, a.first().flow, 0.01f)
        val mid = a.first { it.x >= 100f }
        assertTrue(mid.r > a.first().r && mid.r < full)
        val late = a.first { it.x >= 250f }
        assertEquals(full, late.r, 1e-3f)
        assertEquals(1f, late.flow, 1e-4f)
    }

    @Test fun endTaperHoldsTailUntilEndAndThenFadesIt() {
        val e = BrushExtras(endThickness = 0f, endOpacity = 0.25f, endLengthPx = 100f)
        val (batches, all) = stroke(ext(e))
        val full = BrushMath.radiusAt(base, 1f)
        val streamed = batches.dropLast(1).flatten()
        val last = batches.last()
        // во время штриха отдаются только штампы дальше 100 px от текущего конца - им спад уже не достанется
        assertTrue(streamed.isNotEmpty())
        assertTrue(streamed.maxOf { it.x } <= 600f - 100f + 10f)
        for (d in streamed) assertEquals(full, d.r, 1e-3f)
        // хвост приходит в end() и сужается к нулю (не меньше 0.5 px) и к 25 % flow
        assertTrue(last.size > 5)
        val tip = last.last()
        assertEquals(0.5f, tip.r, 0.6f)
        assertEquals(0.25f, tip.flow, 0.06f)
        assertTrue(last.zipWithNext().all { (p, q) -> q.r <= p.r + 1e-3f })
        // штампы не теряются; 0.3.2: суженный хвост досеивается - без разрывов в точки (шаг по меньшему радиусу)
        val (_, plain) = stroke(base)
        assertTrue(all.size >= plain.size)
        for ((p, q) in last.zipWithNext()) {
            val gap = kotlin.math.hypot(q.x - p.x, q.y - p.y)
            val step = maxOf(1f, 2f * minOf(p.r, q.r) * BrushMath.effectiveSpacing(base.spacing, minOf(p.r, q.r)))
            assertTrue("разрыв хвоста $gap > $step", gap <= step * 1.05f + 1e-3f)
        }
    }

    @Test fun taperAppliesToPenToo() {
        // 0.3.3: у пера концы тоже сужаются (раньше - только с «Принудительным сужением»)
        val e = BrushExtras(endThickness = 0f, endLengthPx = 100f, startThickness = 0f, startLengthPx = 100f)
        val (_, pen) = stroke(ext(e)) { it.pressureInput = true }
        val full = BrushMath.radiusAt(base, 1f)
        assertTrue(pen.first().r < full * 0.1f)
        assertTrue(pen.last().r < full * 0.1f)
        val (_, finger) = stroke(ext(e)) { it.pressureInput = false }
        assertEquals(finger.first().r, pen.first().r, 1e-3f)
    }

    @Test fun jitterIsDeterministicWithSeedAndBounded() {
        val e = BrushExtras(jitterSize = 0.5f, jitterOpacity = 0.5f, jitterVertical = 1f, jitterVerticalLimit = true, jitterHue = 1f, jitterSaturation = 1f, jitterBrightness = 1f)
        val (_, a) = stroke(ext(e)) { it.seed(42) }
        val (_, b) = stroke(ext(e)) { it.seed(42) }
        val (_, c) = stroke(ext(e)) { it.seed(7) }
        assertEquals(a.size, b.size)
        for (i in a.indices) { assertEquals(a[i].r, b[i].r, 0f); assertEquals(a[i].y, b[i].y, 0f); assertEquals(a[i].h, b[i].h, 0f) }
        assertTrue(a.indices.any { a[it].r != c.getOrNull(it)?.r })
        val full = BrushMath.radiusAt(base, 1f)
        for (d in a) {
            assertTrue(d.r <= full + 1e-3f && d.r >= full * 0.5f - 1e-3f)
            assertTrue(d.flow in 0.5f - 1e-4f..1f)
            assertTrue(kotlin.math.abs(d.y) <= d.r / (1f - 0.5f) + 1e-3f)       // предел разброса - радиус до разброса размера
            assertTrue(d.h in -0.5f..0.5f && d.s in -1f..1f && d.v in -1f..1f)
        }
        assertTrue(a.any { it.y != 0f } && a.any { it.h != 0f })
    }

    @Test fun spacingJitterChangesDabCountButKeepsLine() {
        val (_, plain) = stroke(base)
        val (_, j) = stroke(ext(BrushExtras(jitterSpacing = 1f))) { it.seed(3) }
        assertNotEquals(plain.size, j.size)
        assertTrue(j.all { it.y == 0f })
        assertTrue(j.zipWithNext().all { (p, q) -> q.x >= p.x })
    }

    @Test fun minMaxThicknessIsHardClamp() {
        val p = base.copy(size = 100f, ext = BrushExtras(minSizePx = 40f, maxSizePx = 60f))
        val (_, a) = stroke(p, pressure = 1f)
        assertTrue(a.all { it.r <= 30f + 1e-3f })
        val (_, low) = stroke(p, pressure = 0.01f)
        assertTrue(low.all { it.r >= 20f - 1e-3f })
    }

    @Test fun fastStrokeThinsBelow100AndThickensAbove() {
        val full = BrushMath.radiusAt(base, 1f)
        val slow = stroke(ext(BrushExtras(speedSize = 0)), dtMs = 400).second      // 4 px / 400 мс - почти стоит
        val fast = stroke(ext(BrushExtras(speedSize = 0)), dtMs = 1).second         // 4 px/мс - максимум
        val thick = stroke(ext(BrushExtras(speedSize = 200)), dtMs = 1).second
        assertTrue(slow.last().r > full * 0.9f)
        assertTrue(fast.last().r < full * 0.3f)
        assertTrue(thick.last().r > full * 1.7f)
        // без времени точек - без эффекта (мышь/старые вызовы)
        val noTime = stroke(ext(BrushExtras(speedSize = 0))).second
        assertTrue(noTime.all { kotlin.math.abs(it.r - full) < 1e-3f })
        // первый штамп всегда без эффекта: скорость ещё не известна
        assertEquals(full, fast.first().r, 1e-3f)
    }

    @Test fun speedUnitMakesZoomIrrelevant() {
        // один и тот же жест в dp: при зуме 2x пикселей слоя вдвое меньше, speedUnit = 2 dp/px
        val e = ext(BrushExtras(speedSize = 0))
        val a = stroke(e, step = 4f, dtMs = 2) { it.speedUnit = 1f }.second
        val b = stroke(e, step = 2f, len = 300f, dtMs = 2) { it.speedUnit = 2f }.second
        assertEquals(a.last().r, b.last().r, 0.05f)
        val bad = DabStroker(e); bad.speedUnit = Float.NaN; assertEquals(1f, bad.speedUnit)
    }

    @Test fun blurComesFromBaseSpeedAndPressure() {
        val (_, a) = stroke(ext(BrushExtras(blur = 0.3f, pressureBlur = 0.5f)), pressure = 0.5f)
        assertTrue(a.all { kotlin.math.abs(it.blur - 0.55f) < 1e-3f })
        val (_, b) = stroke(ext(BrushExtras(blur = 0.9f, pressureBlur = 1f)), pressure = 0f)
        assertTrue(b.all { it.blur == 1f })
    }

    @Test fun pressureOpacityAndGamma() {
        val (_, a) = stroke(ext(BrushExtras(pressureOpacity = 1f)), pressure = 0.25f)
        assertTrue(a.all { kotlin.math.abs(it.flow - 0.25f) < 1e-3f })
        val lin = stroke(base, pressure = 0.5f).second.last().r
        val gam = stroke(ext(BrushExtras(pressureGamma = 2f)), pressure = 0.5f).second.last().r
        assertTrue(gam < lin)
    }

    @Test fun initialAngleAndRotationFollowDirection() {
        val (_, a) = stroke(ext(BrushExtras(initialAngleDeg = 90f)))
        assertTrue(a.all { kotlin.math.abs(it.rot - (Math.PI / 2).toFloat()) < 1e-4f })
        val s = DabStroker(ext(BrushExtras(rotationFollow = 1f)))
        s.begin(0f, 0f, 1f)
        val out = ArrayList<Dab>()
        for (i in 1..50) out += split(s.add(0f, i * 4f, 1f))     // вниз: угол pi/2
        out += split(s.end())
        assertEquals((Math.PI / 2).toFloat(), out.last().rot, 1e-3f)
    }

    // ------------------------------------------------------------------ текстуры

    private fun disc(side: Int): BrushTexture {
        val g = ByteArray(side * side)
        val c = side / 2f
        for (y in 0 until side) for (x in 0 until side) if (kotlin.math.hypot(x + 0.5f - c, y + 0.5f - c) < c * 0.8f) g[y * side + x] = 255.toByte()
        return BrushTexture(side, side, g)
    }

    @Test fun pngRoundTripIsLosslessAndIdIsContentHash() {
        val t = disc(32)
        val png = BrushTextures.encodePng(t)
        assertTrue(BrushTextures.isPng(png))
        val back = BrushTextures.decodeStored(png).texture
        assertEquals(t, back)
        assertTrue(TextureId.valid(t.id))
        assertEquals(t.id, back!!.id)
        assertNotEquals(t.id, disc(30).id)
        assertEquals(t, BrushTextures.fromBase64(BrushTextures.toBase64(t)).texture)
        assertFalse(TextureId.valid("t0123"))
        assertFalse(TextureId.valid("T0123456789ABCDEF"))
    }

    @Test fun brokenPngsGiveSpecificErrors() {
        assertEquals(TextureError.NOT_PNG, BrushTextures.decodePngRgba(ByteArray(0)).second)
        assertEquals(TextureError.NOT_PNG, BrushTextures.decodePngRgba("not a png at all".toByteArray()).second)
        val good = BrushTextures.encodePng(disc(16))
        assertEquals(TextureError.CORRUPT, BrushTextures.decodePngRgba(good.copyOf(good.size / 2)).second)
        val tiny = BrushTextures.encodePng(BrushTexture(2, 2, ByteArray(4)))
        assertEquals(TextureError.TOO_SMALL, BrushTextures.decodePngRgba(tiny).second)
        // испорченные данные IDAT: inflate падает - ошибка, а не исключение
        val idat = indexOf(good, "IDAT".toByteArray())
        val broken = good.copyOf(); for (i in idat + 4 until minOf(broken.size - 12, idat + 14)) broken[i] = 0x7F
        val r = BrushTextures.decodePngRgba(broken)
        assertNull(r.first); assertEquals(TextureError.CORRUPT, r.second)
        assertEquals(TextureError.NOT_PNG, BrushTextures.fromBase64("%%%").error)
        // хранимая текстура больше 256 px - отказ
        val big = BrushTextures.encodePng(BrushTexture(300, 4, ByteArray(1200)))
        assertEquals(TextureError.TOO_BIG, BrushTextures.decodeStored(big).error)
    }

    private fun indexOf(a: ByteArray, p: ByteArray): Int {
        for (i in 0..a.size - p.size) if ((p.indices).all { a[i + it] == p[it] }) return i
        return -1
    }

    @Test fun maskAutoDetectsAlphaAndBackground() {
        val w = 8; val h = 8
        // RGBA с прозрачностью: форма = альфа, даже если цвет белый
        val rgba = ByteArray(w * h * 4) { if (it % 4 == 3) (if ((it / 4) % w < 4) 255 else 0).toByte() else 255.toByte() }
        val a = BrushTextures.maskFromRgba(w, h, rgba, hasAlpha = true).texture!!
        assertEquals(255, a.gray[0].toInt() and 0xFF); assertEquals(0, a.gray[7].toInt() and 0xFF)
        // белый фон, чёрная точка в центре: краска там, где темно
        val white = ByteArray(w * h * 4) { 255.toByte() }
        for (y in 3..4) for (x in 3..4) for (c in 0..2) white[(y * w + x) * 4 + c] = 0
        val b = BrushTextures.maskFromRgba(w, h, white, hasAlpha = false).texture!!
        assertEquals(255, b.gray[3 * w + 3].toInt() and 0xFF); assertEquals(0, b.gray[0].toInt() and 0xFF)
        // тёмный фон, светлая точка - краска там, где светло; invert переворачивает
        val dark = ByteArray(w * h * 4) { if (it % 4 == 3) 255.toByte() else 0 }
        for (c in 0..2) dark[(3 * w + 3) * 4 + c] = 255.toByte()
        val d = BrushTextures.maskFromRgba(w, h, dark, hasAlpha = false).texture!!
        assertEquals(255, d.gray[3 * w + 3].toInt() and 0xFF)
        val inv = BrushTextures.maskFromRgba(w, h, dark, hasAlpha = false, invert = true).texture!!
        assertEquals(0, inv.gray[3 * w + 3].toInt() and 0xFF)
        // пустая картинка (весь белый фон) - EMPTY; мало байт - CORRUPT; слишком большие стороны
        assertEquals(TextureError.EMPTY, BrushTextures.maskFromRgba(w, h, ByteArray(w * h * 4) { 255.toByte() }, false).error)
        assertEquals(TextureError.CORRUPT, BrushTextures.maskFromRgba(w, h, ByteArray(10), false).error)
        assertEquals(TextureError.TOO_SMALL, BrushTextures.maskFromRgba(3, 8, ByteArray(96), false).error)
        assertEquals(TextureError.TOO_BIG, BrushTextures.maskFromRgba(BrushTextures.MAX_SOURCE_SIDE + 1, 4, ByteArray(0), false).error)
    }

    @Test fun resampleKeepsAspectAndAverages() {
        val t = BrushTexture(512, 128, ByteArray(512 * 128) { if ((it % 512) < 256) 255.toByte() else 0 })
        val r = BrushTextures.resample(t, 256)
        assertEquals(256, r.w); assertEquals(64, r.h)
        assertEquals(255, r.gray[0].toInt() and 0xFF); assertEquals(0, r.gray[255].toInt() and 0xFF)
        val small = disc(16)
        assertTrue(BrushTextures.resample(small, 256) === small)
        val inv = BrushTextures.invert(BrushTexture(4, 4, ByteArray(16) { 10 }))
        assertEquals(245, inv.gray[0].toInt() and 0xFF)
    }

    @Test fun decodesAllPngColorTypes() {
        // серый 8 бит, RGB, палитра с tRNS, серый+альфа, RGBA 16 бит
        for (ct in listOf(0, 2, 3, 4, 6)) {
            val png = synthPng(6, 5, ct, if (ct == 6) 16 else 8)
            val (img, err) = BrushTextures.decodePngRgba(png)
            assertNull("ctype $ct", err)
            assertEquals(6, img!!.w); assertEquals(5, img.h)
            assertEquals(200, img.px[0].toInt() and 0xFF)
            assertEquals(ct == 3 || ct == 4 || ct == 6, img.hasAlpha)
        }
        assertEquals(TextureError.UNSUPPORTED, BrushTextures.decodePngRgba(synthPng(6, 5, 0, 8, interlace = 1)).second)
        assertEquals(TextureError.UNSUPPORTED, BrushTextures.decodePngRgba(synthPng(6, 5, 5, 8)).second)
    }

    /** Минимальный PNG: все пиксели «200» по каналам цвета, альфа 128 (если есть), фильтр Up. */
    private fun synthPng(w: Int, h: Int, ct: Int, depth: Int, interlace: Int = 0): ByteArray {
        val ch = when (ct) { 0 -> 1; 2 -> 3; 3 -> 1; 4 -> 2; 6 -> 4; else -> 1 }
        val bps = depth / 8
        val raw = ByteArrayOutputStream()
        for (y in 0 until h) {
            raw.write(if (y == 0) 0 else 2)
            for (x in 0 until w) for (c in 0 until ch) {
                val v = when { ct == 3 -> 0; (ct == 4 && c == 1) || (ct == 6 && c == 3) -> 128; else -> 200 }
                for (k in 0 until bps) raw.write(if (y == 0) v else 0)
            }
        }
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10))
        fun chunk(type: String, d: ByteArray) {
            val len = ByteArray(4); for (i in 0..3) len[i] = (d.size ushr (24 - 8 * i)).toByte(); out.write(len)
            val td = type.toByteArray() + d
            out.write(td)
            val crc = java.util.zip.CRC32(); crc.update(td); val c = crc.value.toInt()
            for (i in 0..3) out.write(c ushr (24 - 8 * i))
        }
        val ihdr = ByteArray(13)
        for (i in 0..3) { ihdr[i] = (w ushr (24 - 8 * i)).toByte(); ihdr[4 + i] = (h ushr (24 - 8 * i)).toByte() }
        ihdr[8] = depth.toByte(); ihdr[9] = ct.toByte(); ihdr[12] = interlace.toByte()
        chunk("IHDR", ihdr)
        if (ct == 3) { chunk("PLTE", byteArrayOf(200.toByte(), 200.toByte(), 200.toByte())); chunk("tRNS", byteArrayOf(128.toByte())) }
        val def = java.util.zip.Deflater(); def.setInput(raw.toByteArray()); def.finish()
        val buf = ByteArray(65536); val k = def.deflate(buf); def.end()
        chunk("IDAT", buf.copyOf(k))
        chunk("IEND", ByteArray(0))
        return out.toByteArray()
    }

    // ------------------------------------------------------------------ обмен версии 2

    private fun custom(id: String, e: BrushExtras = BrushExtras.DEFAULT) = BrushPreset(id, "Кисть $id", base.copy(presetId = id, ext = e))

    @Test fun v2RoundTripKeepsExtrasAndTextures() {
        val tip = disc(24); val pat = disc(40)
        val e = BrushExtras(tipId = tip.id, patternId = pat.id, type = BrushType.DUAL, blend = BrushBlend.SCREEN, speedSize = 350,
            jitterHue = 0.2f, endThickness = 0.1f, endLengthPx = 80f, patternScale = 2.5f)
        val text = BrushExchange.encode(listOf(custom("user_1", e), custom("user_2")), mapOf(tip.id to tip, pat.id to pat, "tffffffffffffffff" to disc(8)))
        val root = MiniJson.parse(text) as Map<*, *>
        assertEquals(2, (root["version"] as Number).toInt())
        assertEquals(setOf(tip.id, pat.id), (root["textures"] as Map<*, *>).keys)     // лишняя текстура не пишется
        val plainParams = ((root["brushes"] as List<*>)[1] as Map<*, *>)["params"] as Map<*, *>
        assertFalse(plainParams.containsKey("ext"))                                       // обычная кисть - как в версии 1
        val r = BrushExchange.decodeFull(text)
        assertNull(r.error)
        assertEquals(2, r.items.size)
        assertEquals(e, r.items[0].params.ext)
        assertEquals(BrushExtras.DEFAULT, r.items[1].params.ext)
        assertEquals(tip, r.textures[tip.id]); assertEquals(pat, r.textures[pat.id])
    }

    @Test fun v1FileMigratesToDefaults() {
        val v1 = """{"format":"vibetoon-brushes","version":1,"brushes":[{"id":"user_5","title":"Old","params":{"size":33,"hardness":0.4}}]}"""
        val r = BrushExchange.decodeFull(v1)
        assertNull(r.error)
        assertEquals(33f, r.items[0].params.size)
        assertEquals(BrushExtras.DEFAULT, r.items[0].params.ext)
        assertTrue(r.textures.isEmpty())
    }

    @Test fun missingOrBrokenTextureSkipsOnlyThatBrush() {
        val tip = disc(24)
        val good = custom("user_1", BrushExtras(tipId = tip.id))
        val lost = custom("user_2", BrushExtras(patternId = "t00000000000000aa"))
        val text = BrushExchange.encode(listOf(good, lost, custom("user_3")), mapOf(tip.id to tip))
        val r = BrushExchange.decodeFull(text)
        assertNull(r.error)
        assertEquals(listOf("user_1", "user_3"), r.items.map { it.id })
        assertEquals(1, r.skipped); assertEquals(1, r.badTextures)
        assertTrue(BrushExchange.report(r).contains("1"))
        // повреждённый base64 текстуры
        val broken = text.replace(BrushTextures.toBase64(tip), "AAAA")
        val r2 = BrushExchange.decodeFull(broken)
        assertEquals(listOf("user_3"), r2.items.map { it.id })
        assertEquals(2, r2.badTextures)
        // все кисти без текстур - ошибка «нет кистей», сохранённое не трогается
        val only = BrushExchange.encode(listOf(lost))
        assertEquals(ExchangeError.NO_BRUSHES, BrushExchange.decodeFull(only).error)
    }

    @Test fun textureIdIsRemappedByContent() {
        val tip = disc(24)
        val e = BrushExtras(tipId = "t1111111111111111")
        val text = BrushExchange.encode(listOf(custom("user_1", e))).dropLast(1) + ",\"textures\":{\"t1111111111111111\":\"${BrushTextures.toBase64(tip)}\"}}"
        val r = BrushExchange.decodeFull(text)
        assertNull(r.error)
        assertEquals(tip.id, r.items[0].params.ext.tipId)          // чужой id заменён хэшем содержимого
        assertEquals(setOf(tip.id), r.textures.keys)
    }

    @Test fun corruptExtOrNewerVersionIsRejected() {
        val badExt = """{"format":"vibetoon-brushes","version":2,"brushes":[{"id":"user_1","params":{"ext":{"type":"LASER"}}},{"id":"user_2","params":{"ext":{"blur":"x"}}},{"id":"user_3","params":{"ext":{"tip":"../a.png"}}},{"id":"user_4","params":{"ext":5}},{"id":"user_6","params":{"ext":{"blur":0.5}}}]}"""
        val r = BrushExchange.decodeFull(badExt)
        assertEquals(listOf("user_6"), r.items.map { it.id })
        assertEquals(4, r.skipped)
        assertEquals(0.5f, r.items[0].params.ext.blur)
        val newer = """{"format":"vibetoon-brushes","version":3,"brushes":[]}"""
        assertEquals(ExchangeError.NEWER_VERSION, BrushExchange.decodeFull(newer).error)
        // скорость выше предела кисти обрезается (обычная - 500, аэрограф - 1000)
        val fast = """{"format":"vibetoon-brushes","version":2,"brushes":[{"id":"user_1","params":{"ext":{"speedSize":1000}}},{"id":"user_2","params":{"mode":"ACCUMULATE","hardness":0,"ext":{"speedSize":1000}}}]}"""
        val f = BrushExchange.decodeFull(fast)
        assertEquals(500, f.items[0].params.ext.speedSize)
        assertEquals(1000, f.items[1].params.ext.speedSize)
    }

    @Test fun storedLoadKeepsIdsAndTextures() {
        val tip = disc(24)
        val list = listOf(custom("user_1", BrushExtras(tipId = tip.id)), custom("user_7"))
        val r = BrushExchange.loadFull(BrushExchange.encode(list, mapOf(tip.id to tip)))
        assertEquals(listOf("user_1", "user_7"), r.items.map { it.id })
        assertEquals(tip, r.textures[tip.id])
        assertTrue(BrushExchange.loadFull(null).items.isEmpty())
        assertNull(BrushExchange.loadFull("garbage{").items.firstOrNull())
        assertEquals(list.map { it.id }, BrushExchange.load(BrushExchange.encode(list, mapOf(tip.id to tip))).map { it.id })
    }

    // ------------------------------------------------------------------ пакет .vtbrush

    @Test fun packageRoundTripStoresPngFiles() {
        val tip = disc(24)
        val list = listOf(custom("user_1", BrushExtras(tipId = tip.id, type = BrushType.WATERCOLOR)), custom("user_2", BrushExtras(blend = BrushBlend.BEHIND)))
        val zip = BrushPackage.export(list, mapOf(tip.id to tip))
        assertTrue(BrushPackage.isZip(zip))
        val names = ArrayList<String>()
        java.util.zip.ZipInputStream(zip.inputStream()).use { z -> while (true) { val e = z.nextEntry ?: break; names += e.name } }
        assertEquals(listOf("brushes.json", "textures/${tip.id}.png"), names)
        val r = BrushPackage.read(zip, setOf("user_1"))
        assertNull(r.error)
        assertEquals(2, r.items.size)
        assertNotEquals("user_1", r.items[0].id)                     // занятый id переименован - импорт не затирает
        assertEquals(BrushType.WATERCOLOR, r.items[0].params.ext.type)
        assertEquals(tip, r.textures[tip.id])
        // JSON без пакета тоже читается
        val json = BrushExchange.encode(list, mapOf(tip.id to tip)).toByteArray()
        assertEquals(2, BrushPackage.read(json).items.size)
    }

    @Test fun packageAcceptsRecoloredPngFromEditor() {
        val tip = disc(24)
        val list = listOf(custom("user_1", BrushExtras(tipId = tip.id)))
        // пользователь заменил PNG на цветной (RGBA): маска строится по альфе, id меняется на новый хэш
        val rgba = synthPng(8, 8, 6, 8)
        val zip = zipOf("brushes.json" to BrushExchange.encode(list).toByteArray(), "textures/${tip.id}.png" to rgba)
        val r = BrushPackage.read(zip)
        assertNull(r.error)
        val newId = r.items[0].params.ext.tipId!!
        assertNotEquals(tip.id, newId)
        assertNotNull(r.textures[newId])
    }

    @Test fun hostilePackagesFailSafely() {
        assertEquals(ExchangeError.EMPTY, BrushPackage.read(ByteArray(0)).error)
        assertEquals(ExchangeError.NOT_BRUSHES, BrushPackage.read(zipOf("readme.txt" to "hi".toByteArray())).error)
        assertEquals(ExchangeError.NOT_JSON, BrushPackage.read(zipOf("brushes.json" to "{oops".toByteArray())).error)
        // обрезанный ZIP
        val zip = BrushPackage.export(listOf(custom("user_1")), emptyMap())
        val cut = BrushPackage.read(zip.copyOf(zip.size / 2))
        assertNotNull(cut.error)
        // ZIP-бомба: запись больше предела не распаковывается целиком
        val bomb = zipOf("textures/t0000000000000001.png" to ByteArray(BrushPackage.MAX_ENTRY_BYTES + 10), "brushes.json" to BrushExchange.encode(listOf(custom("user_1"))).toByteArray())
        assertEquals(ExchangeError.TOO_BIG, BrushPackage.read(bomb).error)
        // путь с «..» и не-PNG игнорируются, кисть без нужной текстуры пропускается
        val e = BrushExtras(tipId = "t0000000000000002")
        val evil = zipOf("brushes.json" to BrushExchange.encode(listOf(custom("user_1", e), custom("user_2"))).toByteArray(),
            "textures/../t0000000000000002.png" to BrushTextures.encodePng(disc(8)), "textures/t0000000000000002.png" to "junk".toByteArray())
        val r = BrushPackage.read(evil)
        assertEquals(listOf("user_2"), r.items.map { it.id })
        assertEquals(1, r.badTextures)
    }

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z -> for ((n, d) in entries) { z.putNextEntry(ZipEntry(n)); z.write(d); z.closeEntry() } }
        return bos.toByteArray()
    }

    @Test fun eraserTitleFallbackAndModePreserved() {
        val er = BrushPreset("user_1", "", base.copy(mode = StrokeMode.ERASE, ext = BrushExtras(blur = 0.2f)))
        val r = BrushExchange.decodeFull(BrushExchange.encode(listOf(er)))
        assertEquals(StrokeMode.ERASE, r.items[0].params.mode)
        assertEquals("Свой ластик", r.items[0].title)
    }
}
