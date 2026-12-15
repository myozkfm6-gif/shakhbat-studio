package com.vibetoon

import com.vibetoon.domain.export.ExportPixels
import com.vibetoon.domain.export.GifEncoder
import com.vibetoon.domain.export.GifQuantizer
import com.vibetoon.domain.export.VideoPixels
import com.vibetoon.domain.perf.RefMemo2
import com.vibetoon.domain.project.SafeFiles
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Random

/**
 * 0.7.8: выпуск оптимизации и надёжности без новых функций. Каждая оптимизация проверяется на совпадение результата
 * с прежним кодом (эталон 0.7.7 - [Legacy077Gif] и формулы, скопированные из прежних реализаций), на переиспользование
 * и освобождение буферов, на сброс кэшей при смене входов, плюс проводка в приложении (строки исходников).
 */
class Release078OptimizationTest {
    private fun file(p: String): File = listOf(File(p), File("app/$p"), File(p.removePrefix("../"))).first { it.exists() }
    private fun src(p: String) = file("src/main/$p").readText()
    private val vm by lazy { src("java/com/vibetoon/ui/MainViewModel.kt") }

    private fun image(rnd: Random, w: Int, h: Int, colors: Int, alpha: Boolean): IntArray {
        val pal = IntArray(colors) { rnd.nextInt() or 0xFF000000.toInt() }
        return IntArray(w * h) { i ->
            val base = pal[(i / 3 + rnd.nextInt(2)) % colors]
            if (alpha && rnd.nextInt(5) == 0) base and 0x00FFFFFF or (rnd.nextInt(256) shl 24) else base
        }
    }

    private fun gradient(w: Int, h: Int, f: Int): IntArray = IntArray(w * h) { i ->
        val x = i % w; val y = i / w
        0xFF000000.toInt() or (((x * 255 / w + f) and 0xFF) shl 16) or (((y * 255 / h) and 0xFF) shl 8) or ((x + y + f * 7) and 0xFF)
    }

    // ---- GIF: тот же файл байт в байт, без упаковки и без выделения буферов на каждый кадр ----

    @Test fun lzwMatchesLegacyBitForBitIncludingDictionaryResets() {
        val rnd = Random(78)
        for ((alphabet, n) in listOf(2 to 1, 2 to 50, 4 to 5000, 16 to 40000, 256 to 120000, 256 to 300000)) {
            val bits = maxOf(2, 32 - Integer.numberOfLeadingZeros(alphabet - 1))
            val data = ByteArray(n) { i -> (if (i % 3 == 0) rnd.nextInt(alphabet) else (i / 7) % alphabet).toByte() }
            assertArrayEquals("alphabet $alphabet n $n", Legacy077Gif.lzw(data, bits), GifEncoder.lzw(data, bits))
        }
        assertArrayEquals(Legacy077Gif.lzw(ByteArray(0), 2), GifEncoder.lzw(ByteArray(0), 2))
        // шум - словарь переполняется много раз (Clear посреди потока)
        val noise = ByteArray(200_000) { rnd.nextInt(256).toByte() }
        assertArrayEquals(Legacy077Gif.lzw(noise, 8), GifEncoder.lzw(noise, 8))
    }

    @Test fun quantizerMatchesLegacyWithAndWithoutScratch() {
        val rnd = Random(7)
        val scratch = GifQuantizer.Scratch()
        val cases = listOf(
            image(rnd, 64, 48, 3, false), image(rnd, 64, 48, 300, true), image(rnd, 97, 31, 2000, false),
            gradient(128, 96, 0), gradient(128, 96, 33), IntArray(40) { 0 }, IntArray(10) { 0xFF123456.toInt() }, IntArray(0)
        )
        for ((ci, px) in cases.withIndex()) for (t in listOf(false, true)) {
            val (li, lp, lt) = Legacy077Gif.quantize(px, t)
            for (q in listOf(GifQuantizer.quantize(px, t), GifQuantizer.quantize(px, t, scratch))) {
                assertArrayEquals("индексы, случай $ci t=$t", li, q.indices.copyOf(px.size))
                assertArrayEquals("палитра, случай $ci t=$t", lp, q.palette)
                assertEquals("прозрачность, случай $ci", lt.first, q.transparentIndex)
                assertEquals("бит, случай $ci", lt.second, q.bits)
            }
        }
    }

    @Test fun encoderFileIsIdenticalToLegacy() {
        val rnd = Random(3)
        for ((w, h, t) in listOf(Triple(64, 40, true), Triple(50, 50, false), Triple(1, 1, true))) {
            val frames = List(5) { f -> if (f % 2 == 0) gradient(w, h, f * 11) else image(rnd, w, h, 40 + f * 90, t) }
            val bos = ByteArrayOutputStream()
            GifEncoder(bos, w, h, 24, t).apply { frames.forEach { addFrame(it) }; finish() }
            assertArrayEquals("GIF ${w}x$h t=$t", Legacy077Gif.encode(w, h, 24, t, frames), bos.toByteArray())
        }
    }

    @Test fun scratchIsReusedAcrossFramesAndGrowsOnlyWhenNeeded() {
        val scratch = GifQuantizer.Scratch()
        val a = GifQuantizer.quantize(gradient(32, 32, 0), false, scratch)
        val b = GifQuantizer.quantize(gradient(32, 32, 5), false, scratch)
        assertSame("индексы кадра - из общего буфера", a.indices, b.indices)
        val c = GifQuantizer.quantize(gradient(40, 32, 5), false, scratch)
        assertNotSame("другой размер кадра - новый буфер", a.indices, c.indices)
        // без буферов результат свой и не меняется следующим вызовом
        val own = GifQuantizer.quantize(gradient(32, 32, 0), false)
        val copy = own.indices.copyOf()
        GifQuantizer.quantize(gradient(32, 32, 9), false)
        assertArrayEquals(copy, own.indices)
        val enc = src("java/com/vibetoon/domain/export/GifEncoder.kt")
        assertTrue(enc.contains("private val scratch = GifQuantizer.Scratch()"))
        assertTrue(enc.contains("GifQuantizer.quantize(argb, transparency, scratch)"))
        assertFalse("словарь LZW без HashMap<Int, Int>", enc.contains("HashMap<Int, Int>()"))
        assertFalse("сортировка без списков Integer", enc.contains(".sortedBy { comp(keys[it]) }"))
    }

    // ---- снимок кадра экспорта: таблица вместо деления, общий буфер на экспорт ----

    private fun legacyArgb(b: ByteArray, w: Int, h: Int): IntArray {
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val o = ((h - 1 - y) * w + x) * 4
            val a = b[o + 3].toInt() and 0xFF
            var r = b[o].toInt() and 0xFF; var g = b[o + 1].toInt() and 0xFF; var bl = b[o + 2].toInt() and 0xFF
            if (a in 1..254) { r = minOf(255, r * 255 / a); g = minOf(255, g * 255 / a); bl = minOf(255, bl * 255 / a) }
            out[y * w + x] = (a shl 24) or (r shl 16) or (g shl 8) or bl
        }
        return out
    }

    @Test fun exportPixelsMatchLegacyForEveryAlphaAndChannel() {
        // все 256 x 256 сочетаний альфы и канала
        val w = 256; val h = 256
        val b = ByteArray(w * h * 4)
        for (a in 0..255) for (c in 0..255) {
            val o = (a * 256 + c) * 4
            b[o] = c.toByte(); b[o + 1] = (255 - c).toByte(); b[o + 2] = (c / 2).toByte(); b[o + 3] = a.toByte()
        }
        assertArrayEquals(legacyArgb(b, w, h), ExportPixels.argbFromGl(b, w, h))
        val rnd = Random(11)
        val r = ByteArray(37 * 23 * 4).also { rnd.nextBytes(it) }
        assertArrayEquals(legacyArgb(r, 37, 23), ExportPixels.argbFromGl(r, 37, 23))
    }

    @Test fun exportPixelsReuseCallerBufferOnlyWhenSizeFits() {
        val rnd = Random(5)
        val b1 = ByteArray(8 * 6 * 4).also { rnd.nextBytes(it) }
        val b2 = ByteArray(8 * 6 * 4).also { rnd.nextBytes(it) }
        val first = ExportPixels.argbFromGl(b1, 8, 6)
        val second = ExportPixels.argbFromGl(b2, 8, 6, first)
        assertSame("тот же размер - тот же буфер", first, second)
        assertArrayEquals("буфер полностью перезаписан", legacyArgb(b2, 8, 6), second)
        val other = ExportPixels.argbFromGl(ByteArray(4 * 4 * 4), 4, 4, first)
        assertNotSame(first, other)
        assertEquals(16, other.size)
        // проводка: GIF, PNG-последовательность и MOV держат один буфер на весь экспорт
        assertTrue(vm.contains("com.vibetoon.domain.export.ExportPixels.argbFromGl(b, w, h, reuse)"))
        assertTrue(vm.contains("enc.addFrame(captureArgb(bytes, w, h, argbBuf).also { argbBuf = it })"))
        assertEquals(2, Regex("""createBitmap\(captureArgb\(bytes, w, h, argbBuf\)\.also \{ argbBuf = it \}""").findAll(vm).count())
        assertFalse("старое деление на каждый пиксель ушло из captureArgb", vm.contains("bl = minOf(255, bl * 255 / a)"))
    }

    @Test fun layerSaveUnpremultiplyMatchesLegacy() {
        // прежняя формула writeLayerPng / пикселей «Пластики»: заголовок 8 байт, затем RGBA без переворота
        fun legacy(bytes: ByteArray, n: Int): IntArray = IntArray(n) { k ->
            val o = 8 + k * 4
            val a = bytes[o + 3].toInt() and 0xFF
            var r = bytes[o].toInt() and 0xFF; var g = bytes[o + 1].toInt() and 0xFF; var b = bytes[o + 2].toInt() and 0xFF
            if (a in 1..254) { r = minOf(255, r * 255 / a); g = minOf(255, g * 255 / a); b = minOf(255, b * 255 / a) }
            (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        val n = 256 * 256
        val bytes = ByteArray(8 + n * 4)
        for (a in 0..255) for (c in 0..255) {
            val o = 8 + (a * 256 + c) * 4
            bytes[o] = c.toByte(); bytes[o + 1] = (c xor 0x5A).toByte(); bytes[o + 2] = (255 - c).toByte(); bytes[o + 3] = a.toByte()
        }
        assertArrayEquals(legacy(bytes, n), ExportPixels.argbFromRgba(bytes, 8, n))
        assertEquals(0, ExportPixels.argbFromRgba(ByteArray(8), 8, 0).size)
        assertEquals(2, Regex("""ExportPixels\.argbFromRgba\(bytes, 8, w \* h\)""").findAll(vm).count())
    }

    // ---- MP4 (запасной путь YUV): плоскости переиспользуются, строки пишутся блоками ----

    @Test fun yuvPlanesAreReusedWithIdenticalValues() {
        val rnd = Random(9)
        val rgba1 = ByteArray(6 * 4 * 4).also { rnd.nextBytes(it) }
        val rgba2 = ByteArray(6 * 4 * 4).also { rnd.nextBytes(it) }
        val a = VideoPixels.fromGlRgba(rgba1, 6, 4)
        val fresh2 = VideoPixels.fromGlRgba(rgba2, 6, 4)
        val reused = VideoPixels.fromGlRgba(rgba2, 6, 4, a)
        assertSame(a, reused)
        assertArrayEquals(fresh2.y, reused.y); assertArrayEquals(fresh2.u, reused.u); assertArrayEquals(fresh2.v, reused.v)
        val other = VideoPixels.fromGlRgba(ByteArray(4 * 2 * 4), 4, 2, a)
        assertNotSame("другой размер - новые плоскости", a, other)
    }

    private fun legacyPlane(buffer: java.nio.ByteBuffer, start: Int, src: ByteArray, width: Int, height: Int, rowStride: Int, pixelStride: Int) {
        for (row in 0 until height) for (x in 0 until width) buffer.put(start + row * rowStride + x * pixelStride, src[row * width + x])
    }

    @Test fun writePlaneMatchesPerPixelPathAndKeepsPosition() {
        val rnd = Random(1)
        for ((w, h, rs, ps) in listOf(listOf(8, 4, 8, 1), listOf(8, 4, 16, 1), listOf(4, 3, 8, 2), listOf(5, 2, 12, 2))) {
            val srcPlane = ByteArray(w * h).also { rnd.nextBytes(it) }
            val size = 3 + (h - 1) * rs + (w - 1) * ps + 1
            val a = java.nio.ByteBuffer.allocate(size + 5); val b = java.nio.ByteBuffer.allocate(size + 5)
            a.position(3); b.position(3)
            legacyPlane(a, 3, srcPlane, w, h, rs, ps)
            VideoPixels.writePlane(b, 3, srcPlane, w, h, rs, ps)
            assertArrayEquals("w=$w rs=$rs ps=$ps", a.array(), b.array())
            assertEquals("позиция буфера кодека не сдвинута", 3, b.position())
        }
        val exp = src("java/com/vibetoon/render/VideoExporter.kt")
        assertTrue(exp.contains("VideoPixels.fromGlRgba(rgba, spec.width, spec.height, yuvBuf).also { yuvBuf = it }"))
        assertTrue(exp.contains("VideoPixels.writePlane(buffer, buffer.position(), arrays[p], width, height, plane.rowStride, plane.pixelStride)"))
        assertTrue("буфер отпускается в release (ошибка, отмена, конец)", exp.contains("yuvBuf = null"))
    }

    // ---- импорт: огромный файл не читается в память целиком ----

    @Test fun singleFileImportIsReadWithACap() {
        val small = ByteArray(1000) { it.toByte() }
        assertArrayEquals(small, SafeFiles.readCapped(small.inputStream(), 1000))
        assertNull(SafeFiles.readCapped(ByteArray(1001).inputStream(), 1000))
        // поток, который никогда не кончается: чтение останавливается сразу за пределом
        var served = 0L
        val endless = object : java.io.InputStream() {
            override fun read(): Int { served++; return 1 }
            override fun read(b: ByteArray, off: Int, len: Int): Int { served += len; java.util.Arrays.fill(b, off, off + len, 1); return len }
        }
        assertNull(SafeFiles.readCapped(endless, 1 shl 20))
        assertTrue("прочитано не больше предела + один буфер", served <= (1 shl 20) + 64 * 1024)
        val repo = src("java/com/vibetoon/data/ProjectRepository.kt")
        assertTrue(repo.contains("com.vibetoon.domain.project.SafeFiles.readCapped(s, 64 * 1024 * 1024)"))
        assertTrue(repo.contains("?: throw ProjectArchive.ImportException(ProjectArchive.Reason.TOO_LARGE)"))
        assertFalse("readBytes без предела ушёл", repo.contains("val bytes = s.readBytes()"))
    }

    // ---- кэш одного значения по ссылкам (скрытые слои на каждом кадре Play) ----

    @Test fun refMemoComputesOnceForSameInputsAndResetsOnNewObjects() {
        val memo = RefMemo2<Map<Int, Boolean>, Set<Int>, Set<Int>> { props, sym -> props.filterValues { !it }.keys + sym }
        val props = mapOf(1 to true, 2 to false, 3 to false)
        val sym = setOf(9)
        val v1 = memo.get(props, sym)
        assertEquals(setOf(2, 3, 9), v1)
        assertSame("тот же вход - тот же результат без пересчёта", v1, memo.get(props, sym))
        assertEquals(1, memo.computeCount)
        // правка глаза - новая карта: пересчёт, прежний результат не возвращается
        val props2 = props + (2 to true)
        assertEquals(setOf(3, 9), memo.get(props2, sym))
        assertEquals(2, memo.computeCount)
        // равная по содержимому, но новая карта - тоже пересчёт (сравнение по ссылке безопасно, не «угадывает»)
        assertEquals(setOf(3, 9), memo.get(HashMap(props2), sym))
        assertEquals(3, memo.computeCount)
        memo.clear()
        memo.get(props2, sym)
        assertEquals("clear - пересчёт", 4, memo.computeCount)
    }

    @Test fun refMemoIsConsistentAcrossThreads() {
        val memo = RefMemo2<List<Int>, List<Int>, Int> { a, b -> a.sum() * 1000 + b.sum() }
        val inputs = List(8) { i -> listOf(i) to listOf(i * 2) }
        val errors = java.util.concurrent.atomic.AtomicInteger()
        val threads = List(4) { t ->
            Thread {
                repeat(20_000) { k ->
                    val (a, b) = inputs[(k + t) % inputs.size]
                    if (memo.get(a, b) != a.sum() * 1000 + b.sum()) errors.incrementAndGet()
                }
            }
        }
        threads.forEach { it.start() }; threads.forEach { it.join() }
        assertEquals("результат всегда от своих входов", 0, errors.get())
    }

    // ---- проводка в редакторе, нативный рендер и импорт видео ----

    @Test fun editorHotPathWiring() {
        assertTrue(vm.contains("private fun hiddenIds(): Set<Int> = hiddenIdsMemo.get(layerProps, symbolHidden(_editingSymbol.value))"))
        assertTrue(vm.contains("props.filterValues { !it.visible }.keys + sym"))
        assertTrue("смена проекта сбрасывает кэш", vm.contains("hiddenIdsMemo.clear()"))
        assertTrue(vm.contains("for (g in ghosts) add(g.id)"))
        assertFalse(vm.contains("addAll(ghosts.map { it.id })"))
        // настройки: тот же объект, значения читаются каждый раз заново
        assertTrue(vm.contains("@Volatile private var appPrefsCache: android.content.SharedPreferences? = null"))
        assertTrue(vm.contains("private fun autoKeyEnabled(): Boolean = appPrefs().getBoolean(\"auto_keyframes\", false)"))
        assertTrue(vm.contains("appPrefs().getBoolean(\"symbol_context\", true)"))
    }

    @Test fun nativeAliasTableIsReusedBetweenFrames() {
        val h = src("cpp/render/Renderer.h")
        val cpp = src("cpp/render/Renderer.cpp")
        assertTrue(h.contains("std::unordered_map<int, TexAlias> aliasScratch_;"))
        assertTrue(h.contains("std::vector<int> aliasChanged_;"))
        val i = cpp.indexOf("void Renderer::setTextureAliases(")
        val body = cpp.substring(i, cpp.indexOf("\n}\n", i))
        assertTrue(body.contains("std::unordered_map<int, TexAlias>& next = aliasScratch_;"))
        assertTrue("каждый вызов начинается с чистой таблицы", body.contains("next.clear();") && body.contains("changed.clear();"))
        assertTrue("сброс кэша эффектов только у изменившихся подмен - как раньше", body.contains("if (!changed.empty()) { bumpEpoch(); for (int id : changed) dropFxEntry(id); }"))
        assertTrue(body.contains("aliases_.swap(next);"))
    }

    @Test fun videoImportReleasesConvertedSourceFrame() {
        val imp = src("java/com/vibetoon/data/MediaImporter.kt")
        assertTrue(imp.contains("(frame.copy(Bitmap.Config.ARGB_8888, false) ?: throw IOException(\"Не удалось получить кадр видео\")).also { frame.recycle() }"))
    }

    // ---- выпуск: версия и документы ----

    @Test fun docsAndVersion() {
        val gradle = file("build.gradle.kts").readText()
        // 0.7.9: версия - 0.7.8 или новее, заголовки сводок - по текущему выпуску
        assertTrue(Regex("versionCode = (7[89]|[89]\\d|\\d{3,})").containsMatchIn(gradle))
        assertTrue(Regex("versionName = \"0\\.(7\\.([89]|\\d\\d)|[89]\\.\\d+)\"").containsMatchIn(gradle))
        val log = file("../docs/CHANGELOG_RU.md").readText()
        assertTrue(log.contains("## 0.7.8") && Regex("0\\.6\\.1–0\\.7\\.([89]|\\d\\d)").containsMatchIn(log))
        assertTrue(Regex("## Что нового в 0\\.4\\.8–0\\.(7\\.([89]|\\d\\d)|[89]\\.\\d+)").containsMatchIn(file("../docs/RELEASE_NOTES_RU.md").readText()))
        val guide = file("../docs/testing/TESTING_GUIDE_RU.md").readText()
        assertTrue(guide.contains("## 131.") && guide.contains("Release078OptimizationTest"))
        assertTrue(file("../docs/SPRINT_SETTINGS_RU.md").readText().contains("0.7.8"))
    }
}
