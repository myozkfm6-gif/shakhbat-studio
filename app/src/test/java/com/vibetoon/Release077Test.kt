package com.vibetoon

import com.vibetoon.domain.anim.ContourStyle
import com.vibetoon.domain.export.AudioMix
import com.vibetoon.domain.project.Clip
import com.vibetoon.domain.project.ScrubAudio
import com.vibetoon.domain.project.VolKey
import com.vibetoon.domain.project.VolumeMath
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.sqrt

/**
 * 0.7.7: финальный контрольный проход цикла 0.6.1–0.7.7.
 *  1. «Контурный градиент», свои цвета: каждый цвет держится чистым первые [ContourStyle.HOLD] своей доли, переход к
 *     следующему - в остатке, оттенок быстро проходит середину. Ни один из 2–5 цветов не «проглатывается» соседом
 *     (фиолетовый + зелёный, жёлтый + синий, красный + зелёный, близкие оттенки); «Волной» и «По очереди»; шейдер = Kotlin.
 *  2. Аудит: звук без объекта на каждый сэмпл (воспроизведение, скраббинг, сведение экспорта) с тем же результатом;
 *     извлекатели и кодеки освобождаются при битых файлах; буфер кадров видео при экспорте общий.
 */
class Release077Test {

    private fun src(path: String) = File("src/main/java/com/vibetoon/$path").readText()
    private val shader by lazy {
        val r = File("src/main/cpp/render/Renderer.cpp").readText()
        r.substring(r.indexOf("const char* kFragFx"), r.indexOf(")\";", r.indexOf("const char* kFragFx")))
    }
    private fun lab(c: FloatArray) = ContourStyle.Ok.lab(c)
    private fun dist(a: FloatArray, b: FloatArray): Float { val x = lab(a); val y = lab(b); return sqrt((0..2).sumOf { ((x[it] - y[it]) * (x[it] - y[it])).toDouble() }).toFloat() }
    private fun hex(c: Int) = ContourStyle.rgbOf(c)

    private val palettes = listOf(
        listOf(0x8000FF, 0x00FF00), listOf(0xDDFF00, 0x4433FF), listOf(0xFF0000, 0x00FF00), listOf(0xFF00FF, 0x00FF00),
        listOf(0xFF0000, 0xFF6600), listOf(0x7F00FF, 0x5500FF),   // близкие оттенки
        listOf(0xFF0000, 0x00FF00, 0x8000FF), listOf(0xFFFF00, 0x0000FF, 0xFF00FF, 0x00FFFF),
        listOf(0xFF0000, 0x00FF00, 0x8000FF, 0xFFFF00, 0x00FFFF))

    // ---------------------------------------------------------------- 1. Каждый цвет читается

    @Test fun everyColourHoldsItsOwnShare() {
        val steps = 2000
        for (pal in palettes) {
            val n = pal.size
            val samples = (0 until steps).map { ContourStyle.mixCustom(pal, it / steps.toFloat()) }
            for (i in 0 until n) {
                val c = hex(pal[i])
                val pure = samples.count { dist(it, c) < 0.01f } / steps.toFloat()
                assertTrue("${pal.map { "%06X".format(it) }} цвет ${i + 1}: чистый ${"%.2f".format(pure)}", pure >= ContourStyle.HOLD / n - 0.01f)
                // ближайший из своих цветов - этот: не меньше 70 % доли (раньше у фиолетового рядом с зелёным - ~25 %)
                val nearest = samples.count { s -> (0 until n).minByOrNull { dist(s, hex(pal[it])) } == i } / steps.toFloat()
                assertTrue("${pal.map { "%06X".format(it) }} цвет ${i + 1}: ближайший ${"%.2f".format(nearest)}", nearest >= 0.7f / n)
            }
            // «чужие» оттенки (далеко от всех своих цветов) - коротко, не больше 20 % контура (в 0.7.6 - больше половины)
            val foreign = samples.count { s -> pal.all { dist(s, hex(it)) > 0.12f } } / steps.toFloat()
            assertTrue("${pal.map { "%06X".format(it) }}: чужой оттенок ${"%.2f".format(foreign)}", foreign <= 0.2f)
        }
    }

    @Test fun purpleNextToGreenIsVisibleAgain() {
        // жалоба: фиолетовый рядом с зелёным почти не виден - весь первый отрезок доли теперь чистый фиолетовый
        val pal = listOf(0x8000FF, 0x00FF00)
        for (k in 0..30) assertArrayEquals(hex(0x8000FF), ContourStyle.mixCustom(pal, k / 100f), 1e-5f)
        for (k in 50..80) assertArrayEquals(hex(0x00FF00), ContourStyle.mixCustom(pal, k / 100f), 1e-5f)
        assertEquals(0f..0.3f, ContourStyle.pureRange(0, 2))
        assertEquals(0.5f, ContourStyle.pureRange(1, 2).start, 1e-6f)
        assertEquals(0.8f, ContourStyle.pureRange(1, 2).endInclusive, 1e-6f)
    }

    @Test fun sequenceWithZeroSpeedShowsTheChosenColour() {
        // скриншот 0.7.6: «Снаружи», «По очереди», скорость 0, сдвиг 0.10, жёлтый + синий - весь контур был зелёно-бирюзовым
        val pal = listOf(0xDDFF00, 0x4433FF)
        val t = ContourStyle.paletteT(ContourStyle.FLOW_SEQUENCE, 0.3f, 1f, 0.10f, 0f, 5f)
        assertArrayEquals("жёлтый, а не зелёный", hex(0xDDFF00), ContourStyle.mixCustom(pal, t), 1e-5f)
        assertArrayEquals("сдвиг 0.55 - синий", hex(0x4433FF), ContourStyle.mixCustom(pal, ContourStyle.paletteT(ContourStyle.FLOW_SEQUENCE, 0f, 1f, 0.55f, 0f, 0f)), 1e-5f)
        // с движением каждый цвет держится 60 % своего времени
        var yellow = 0; var blue = 0
        for (k in 0 until 1000) {
            val c = ContourStyle.mixCustom(pal, ContourStyle.paletteT(ContourStyle.FLOW_SEQUENCE, 0f, 1f, 0f, 0.5f, k / 500f))
            if (dist(c, hex(0xDDFF00)) < 0.01f) yellow++
            if (dist(c, hex(0x4433FF)) < 0.01f) blue++
        }
        assertTrue(yellow >= 290 && blue >= 290)
    }

    @Test fun waveSplitsTheContourIntoReadableBands() {
        for (n in 2..5) {
            val pal = listOf(0xFF0000, 0x00FF00, 0x8000FF, 0xFFFF00, 0x00FFFF).take(n)
            for (rep in listOf(1f, 3f)) {
                val counts = IntArray(n)
                for (k in 0 until 3600) {
                    val c = ContourStyle.mixCustom(pal, ContourStyle.paletteT(ContourStyle.FLOW_WAVE, k / 3600f, rep, 0.07f, 0f, 0f))
                    for (i in 0 until n) if (dist(c, hex(pal[i])) < 0.01f) counts[i]++
                }
                for (i in 0 until n) assertTrue("волной $n цветов x$rep: цвет ${i + 1} ${counts[i]}", counts[i] >= (3600 * ContourStyle.HOLD / n).toInt() - 40)
            }
        }
    }

    @Test fun plateauEdgesAreContinuousAndHueEasesThroughTheMiddle() {
        val pal = listOf(0xDDFF00, 0x4433FF)
        val h = ContourStyle.HOLD / 2f
        assertTrue("край плато без скачка", dist(ContourStyle.mixCustom(pal, h), ContourStyle.mixCustom(pal, h + 1e-4f)) < 0.005f)
        assertTrue("конец перехода без скачка", dist(ContourStyle.mixCustom(pal, 0.5f - 1e-4f), hex(0x4433FF)) < 0.005f)
        // в первой четверти перехода оттенок ещё у жёлтого (зелёный не появляется сразу)
        val early = ContourStyle.mixCustom(pal, (1f + 3f * ContourStyle.HOLD) / 8f)
        assertTrue("ещё жёлтый: ${early.toList()}", early[0] > 0.5f && early[1] > 0.8f)
    }

    @Test fun shaderUsesTheSameHoldAndHueEasing() {
        assertTrue(shader.contains("const float FX_HOLD = 0.6;"))
        assertEquals(0.6f, ContourStyle.HOLD, 0f)
        assertTrue(shader.contains("if (a <= FX_HOLD) return fxCustomColor(i);"))
        assertTrue(shader.contains("float u = clamp((a - FX_HOLD) / (1.0 - FX_HOLD), 0.0, 1.0);"))
        assertTrue(shader.contains("float wh = w * w * (3.0 - 2.0 * w);") && shader.contains("float h = ha + dh * wh;"))
        val kt = src("domain/anim/ContourStyle.kt")
        assertTrue(kt.contains("if (a <= HOLD) return c0") && kt.contains("val wh = w * w * (3f - 2f * w)") && kt.contains("val h = ha + dh * wh"))
        // 0.7.6 сохранено: OKLab, охват без потери яркости, «Внутри» через okMix, сторона и течение
        val m27 = shader.substring(shader.indexOf("} else if (uMode == 27)"), shader.indexOf("} else if (uMode == 28)"))
        assertTrue(m27.contains("okMix(unpre(c), pal, edge * str)") && m27.contains("(pm == 5 && cn >= 2) ? fxCustom(t, cn)"))
        assertTrue(m27.contains("inner = inner + vec4(pal * wo, wo) * (1.0 - inner.a);") && m27.contains("float t = uP2.y > 0.5 ? spin :"))
        assertTrue(shader.contains("float g = lab.x * lab.x * lab.x;"))
    }

    // ---------------------------------------------------------------- 2. Аудит: звук, импорт, экспорт

    private val clips = listOf(Clip(10, 40), Clip(0, 30, speed = 2f, offset = 4), Clip(5, 25, reverse = true), Clip(0, 12, loop = true, offset = 3),
        Clip(0, 20, freeze = true), Clip(8, 8), Clip(0, 18, speed = 0.5f, reverse = true, loop = true))

    @Test fun sourceAtOrNaNMatchesSourceAt() {
        for (c in clips) {
            var t = -5.0
            while (t < 80.0) {
                val a = c.sourceAt(t); val b = c.sourceAtOrNaN(t)
                if (a == null) assertTrue("$c @ $t", b.isNaN()) else assertEquals("$c @ $t", a, b, 0.0)
                t += 0.37
            }
        }
        assertNull(Clip(0, 10).sourceAt(Double.NaN))
    }

    private fun source(clip: Clip, ch: Int, vol: List<VolKey> = emptyList()): ScrubAudio.Source {
        val sr = 8000
        val data = ShortArray(sr * 4 * ch) { ((it * 37 % 2000) - 1000).toShort() }
        return ScrubAudio.Source(data, sr, ch, clip, vol)
    }

    /** Прежнее сведение (до 0.7.7) - эталон: результат не изменился. */
    private fun referenceMix(sources: List<ScrubAudio.Source>, startFrame: Int, fps: Int, rate: Int, from: Int, count: Int, total: Int): ShortArray {
        val out = ShortArray(count * 2)
        val fade = (rate * AudioMix.EDGE_FADE_MS / 1000).coerceAtLeast(1)
        for (j in 0 until count) {
            val k = from + j
            val time = startFrame + k.toDouble() * fps / rate
            var left = 0f; var right = 0f
            for (s in sources) {
                val srcFrame = s.clip.sourceAt(time) ?: continue
                val pos = srcFrame / fps * s.sampleRate
                val i = kotlin.math.floor(pos).toInt()
                if (pos < 0 || i + 1 >= s.data.size / s.channels) continue
                val frac = (pos - i).toFloat()
                val gain = if (s.volume.isEmpty()) 1f else VolumeMath.at(s.volume, time)
                if (gain <= 0f) continue
                fun sample(ch: Int): Float { val a = s.data[i * s.channels + ch].toFloat(); return a + (s.data[(i + 1) * s.channels + ch] - a) * frac }
                val l = sample(0) * gain
                left += l
                right += if (s.channels > 1) sample(1) * gain else l
            }
            val g = if (total <= 0) 1f else kotlin.math.min(1f, kotlin.math.min((k + 1f) / fade, (total - k).toFloat() / fade)).coerceAtLeast(0f)
            out[j * 2] = (left * g).toInt().coerceIn(-32768, 32767).toShort()
            out[j * 2 + 1] = (right * g).toInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    @Test fun exportMixIsUnchanged() {
        val srcs = listOf(source(Clip(2, 50, speed = 1.5f, loop = true), 2), source(Clip(0, 30, reverse = true, offset = 2), 1, listOf(VolKey(0, 1f), VolKey(30, 0.2f))),
            source(Clip(0, 40, freeze = true), 2))
        val rate = 22050; val total = AudioMix.sampleCount(48, 24, rate)
        val got = AudioMix.render(srcs, 3, 24, rate, 0, total, total)
        assertArrayEquals(referenceMix(srcs, 3, 24, rate, 0, total, total), got)
        assertTrue("звук есть", got.any { it.toInt() != 0 })
        // кусками - то же, что целиком
        val part = AudioMix.render(srcs, 3, 24, rate, 1000, 777, total)
        assertArrayEquals(got.copyOfRange(2000, 2000 + 777 * 2), part)
    }

    @Test fun scrubAudioStillSoundsAndSkipsSilentClips() {
        val loud = source(Clip(0, 40), 2)
        val a = ScrubAudio.render(listOf(loud), 5, 24, 22050)
        assertTrue(a.any { it.toInt() != 0 })
        // стоп-кадр и клип до начала молчат (раньше - null, теперь NaN: тот же результат)
        val silent = ScrubAudio.render(listOf(source(Clip(0, 40, freeze = true), 2), source(Clip(30, 40), 1)), 5, 24, 22050)
        assertTrue(silent.all { it.toInt() == 0 })
    }

    @Test fun hotAudioLoopsDoNotAllocatePerSample() {
        val mix = src("domain/export/AudioMix.kt")
        val render = mix.substring(mix.indexOf("fun render("), mix.indexOf("fun renderAll("))
        assertFalse("без итератора на сэмпл", render.contains("for (s in sources)"))
        assertFalse("без упаковки Double", render.contains("sourceAt(time) ?:"))
        assertTrue(render.contains("val srcFrame = s.clip.sourceAtOrNaN(time)"))
        val scrub = src("domain/project/ScrubAudio.kt")
        assertFalse(scrub.contains("for (s in sources)") || scrub.contains("sourceAt(time) ?:"))
        val engine = src("data/AudioEngine.kt")
        assertTrue(engine.contains("val srcFrame = clip.sourceAtOrNaN(tStart + (i + k).toDouble() * fps / sr)"))
    }

    @Test fun mediaHandlesAreReleasedOnBrokenFiles() {
        val engine = src("data/AudioEngine.kt")
        val decode = engine.substring(engine.indexOf("private fun decode(file: File): Pcm {"))
        assertTrue("setDataSource внутри try", decode.indexOf("try {") < decode.indexOf("ex.setDataSource(file.absolutePath)"))
        assertTrue("configure внутри try", decode.indexOf("val codec = MediaCodec.createDecoderByType(mime)\n                try {") >= 0)
        for (f in listOf("data/VideoFrames.kt", "data/VideoThumbs.kt", "data/ExportVideoFrames.kt"))
            assertTrue(f, src(f).contains("catch (e: ") && src(f).contains("runCatching { m.release() }"))
        val exp = src("data/ExportVideoFrames.kt")
        assertTrue("буфер кадра общий", exp.contains("if (pxBuf.size < w * h) pxBuf = IntArray(w * h)") && !exp.contains("val px = IntArray(w * h)"))
        assertTrue("битый файл не пробуем на каждом кадре", exp.contains("if (file.absolutePath in badFiles) { failed++; return null }"))
    }

    // ---------------------------------------------------------------- 3. Версия и документы

    @Test fun versionAndDocsAre077() {
        val gradle = File("build.gradle.kts").readText()
        val code = Regex("versionCode = (\\d+)").find(gradle)!!.groupValues[1].toInt()
        assertTrue(code >= 77 && Regex("versionName = \"0\\.(7|8|9)\\.\\d+\"").containsMatchIn(gradle))
        assertTrue(File("../docs/RELEASE_NOTES_RU.md").readText().contains("0.7.7"))
        val log = File("../docs/CHANGELOG_RU.md").readText()
        assertTrue(log.contains("## 0.7.7") && log.contains("0.6.1–0.7.7"))
        assertTrue(File("../docs/testing/TESTING_GUIDE_RU.md").readText().contains("0.7.7"))
        assertTrue(File("../docs/SPRINT_SETTINGS_RU.md").readText().contains("0.7.7"))
    }
}
