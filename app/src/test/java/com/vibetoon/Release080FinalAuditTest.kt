package com.vibetoon

import com.vibetoon.domain.anim.CurveCache
import com.vibetoon.domain.input.StylusSample
import com.vibetoon.domain.perf.FirstIndex
import com.vibetoon.domain.perf.RefMemo2
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.8.0, финальная контрольная проверка перед публикацией: каждый раздел сводки оптимизаций цикла 0.6.1–0.8.0
 * (docs/OPTIMIZATION_SUMMARY_RU.md) связан с кодом, который его обеспечивает; инварианты общих кэшей и освобождение
 * ресурсов; единственная правка проверки - StylusSample.historical без нового пустого массива - против прежней версии.
 */
class Release080FinalAuditTest {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun src(path: String) = file("src/main/$path").readText()
    private fun kt(path: String) = src("java/com/vibetoon/$path")
    private val vm by lazy { kt("ui/MainViewModel.kt") }

    // ---- StylusSample.historical: та же выдача, без нового пустого массива ----

    /** Копия StylusSample.historical из 0.7.9 (до финальной проверки). */
    private fun legacyHistorical(real: FloatArray?, previous: Float, current: Float, count: Int, stylus: Boolean): FloatArray {
        if (!stylus) return FloatArray(count.coerceAtLeast(0)) { 1f }
        if (real != null && real.size == count) {
            var last = previous
            return FloatArray(count) { i -> StylusSample.pressure(real[i], true, last).also { last = it } }
        }
        return StylusSample.interpolate(previous, current, count)
    }

    @Test fun historicalMatchesTheOldVersion() {
        val r = java.util.Random(80)
        val specials = floatArrayOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY, 1.7f, 0.001f)
        for (iter in 0 until 4000) {
            val count = r.nextInt(7) - 1                       // -1..5, включая «нет точек»
            val stylus = r.nextBoolean()
            val real: FloatArray? = when (r.nextInt(4)) {
                0 -> null
                1 -> FloatArray(maxOf(0, count)) { if (r.nextInt(6) == 0) specials[r.nextInt(specials.size)] else r.nextFloat() }
                2 -> FloatArray(r.nextInt(5)) { r.nextFloat() }  // не совпадает по числу - интерполяция
                else -> FloatArray(0)
            }
            val prev = if (r.nextInt(8) == 0) Float.NaN else r.nextFloat()
            val cur = r.nextFloat()
            assertArrayEquals("итерация $iter", legacyHistorical(real, prev, cur, count, stylus),
                StylusSample.historical(real, prev, cur, count, stylus), 0f)
        }
    }

    @Test fun noHistoryIsOneSharedEmptyArray() {
        assertSame(StylusSample.NO_HISTORY, StylusSample.historical(null, 0.5f, 0.6f, 0, true))
        assertSame(StylusSample.NO_HISTORY, StylusSample.historical(FloatArray(0), 0.5f, 0.6f, 0, true))
        assertSame(StylusSample.NO_HISTORY, StylusSample.historical(null, 0.5f, 0.6f, 0, false))
        assertSame(StylusSample.NO_HISTORY, StylusSample.historical(null, 0.5f, 0.6f, -3, false))
        assertEquals(0, StylusSample.NO_HISTORY.size)
        // непустая выдача - по-прежнему свой массив на событие
        val a = StylusSample.historical(null, 0.2f, 0.8f, 2, true)
        val b = StylusSample.historical(null, 0.2f, 0.8f, 2, true)
        assertTrue(a !== b && a.contentEquals(b))
        // вызывающие только читают hp[i] для i < count (числа исторических точек события)
        val screen = kt("ui/MainScreen.kt")
        assertEquals(2, Regex("""StylusSample\.historical\([^\n]*c\.historical\.size""").findAll(screen).count())
        assertTrue(screen.contains("c.historical.forEachIndexed { i, h -> vm.paintMove(h.position.x, h.position.y, hp[i]) }"))
    }

    // ---- инварианты общих кэшей ----

    @Test fun sharedCachesKeepTheirInvariants() {
        // кривые: одна таблица на одинаковые кривые, предел 512, доступ под замком (GL-поток, экспорт, UI)
        val cc = kt("domain/anim/CurveCache.kt")
        assertTrue(cc.contains("const val MAX = 512") && cc.contains("synchronized(map) { map[list]"))
        assertTrue(cc.contains("override fun removeEldestEntry") && cc.contains("size > MAX"))
        val pts = listOf(0f, 0f, 0.42f, 0f, 0.58f, 1f, 1f, 1f)
        val c1 = CurveCache.parse(pts); val c2 = CurveCache.parse(ArrayList(pts))
        if (c1 != null) assertSame("одинаковая кривая - один разбор", c1, c2)
        assertTrue(CurveCache.size() <= CurveCache.MAX)
        // скрытые слои: пересчёт только при новых (по ссылке) входах
        var n = 0
        val memo = RefMemo2<List<Int>, Set<Int>, Int> { a, b -> n++; a.size + b.size }
        val a = listOf(1, 2); val s = setOf(3)
        memo.get(a, s); memo.get(a, s)
        assertEquals(1, n)
        memo.get(listOf(1, 2), s)
        assertEquals("новый объект - пересчёт, даже с тем же содержимым", 2, n)
        assertTrue(vm.contains("private val hiddenIdsMemo = com.vibetoon.domain.perf.RefMemo2<Map<Int, LayerProps>, Set<Int>, Set<Int>>"))
        // таблица прямого цвета строится один раз и потокобезопасно
        assertTrue(kt("domain/export/ExportPixels.kt").contains("private val UNPREMUL: ByteArray by lazy {"))
        // индекс Undo/Redo: первый элемент с ключом, как firstOrNull
        data class L(val id: Int, val tag: String)
        val list = listOf(L(1, "a"), L(2, "b"), L(1, "c"))
        val idx = FirstIndex.of(list) { it.id }
        for (k in 0..3) assertEquals(list.firstOrNull { it.id == k }, idx[k])
    }

    @Test fun mediaResourcesAreReleasedOnEveryPath() {
        assertTrue(kt("data/ExportVideoFrames.kt").contains("retrievers.values.forEach { runCatching { it.release() } }"))
        val audio = kt("data/AudioEngine.kt")
        assertTrue(audio.contains("runCatching { codec.release() }") && audio.contains("ex.release()"))
        assertTrue(audio.contains("if (ch > 2) error("))
        val stream = kt("data/VideoStream.kt")
        assertTrue(stream.contains("codec?.let { runCatching { it.stop() }; runCatching { it.release() } }"))
        val importer = kt("data/MediaImporter.kt")
        assertEquals("каждый MediaMetadataRetriever импорта освобождается в finally",
            Regex("""val r = MediaMetadataRetriever\(\)""").findAll(importer).count(), Regex("""finally \{\s*r\.release\(\)""").findAll(importer).count())
    }

    // ---- каждый раздел сводки связан с кодом ----

    @Test fun everySummarySectionIsBackedByCode() {
        // 1. Рисование и жесты
        assertTrue(kt("domain/input/StrokeGestureHandoff.kt").contains("fun guardEscape("))
        assertTrue(kt("domain/input/StrokeStabilizer.kt").contains("fun addTo(x: Float, y: Float, pressure: Float, out: ArrayList<Sample>)"))
        assertTrue(kt("domain/paint/BrushMath.kt").contains("@JvmField val NO_DABS = FloatArray(0)"))
        assertTrue(kt("domain/input/StylusSample.kt").contains("if (count <= 0) return NO_HISTORY"))
        assertTrue(vm.contains("rotateCanvasEnabled()"))
        assertTrue(kt("render/VtGLSurfaceView.kt").contains("if (dabBatch.add(dabs, count)) {"))
        // 2. Память GPU, скрытые и далёкие слои и символы
        assertTrue(kt("domain/render/TextureRelease.kt").contains("object TextureRelease"))
        assertTrue(src("cpp/render/TextureBudgetPolicy.h").contains("releasePlan("))
        assertTrue(src("cpp/render/MeshUploadPolicy.h").contains("inline bool needsUpload(Slot& s, const void* mesh, uint64_t gen)"))
        // 3. Экспорт
        val gif = kt("domain/export/GifEncoder.kt")
        assertTrue(gif.contains("LZW_SLOTS = 8192") && gif.contains("class Scratch"))
        assertTrue(kt("render/VideoExporter.kt").contains("VideoPixels.writePlane("))
        assertTrue(kt("domain/export/ExportFiles.kt").contains("fun replace(tmp: File, target: File)"))
        // 4. Звук и импорт - mediaResourcesAreReleasedOnEveryPath; 5. Графики и эффекты
        assertTrue(kt("domain/anim/CurveMath.kt").contains("fun evalFast"))
        assertTrue(kt("domain/anim/EffectRecordCache.kt").contains("class EffectRecordCache"))
        assertTrue(kt("domain/render/SceneSectionTracker.kt").contains("class SceneSectionTracker("))
        // 6. Undo/Redo и большие проекты
        assertTrue(vm.contains("com.vibetoon.domain.perf.FirstIndex.of(oldMedia) { it.id }"))
        // эталоны «байт в байт» и тесты выпусков на месте
        for (t in listOf("Legacy077Gif", "Legacy079Dab", "Release077GpuMemoryTest", "Release077KeyFollowTest", "Release078OptimizationTest",
                "Release079OptimizationTest", "Release080StrokeGestureTest"))
            assertTrue(t, file("src/test/java/com/vibetoon/$t.kt").exists())
        assertTrue(file("src/test/cpp/MeshUploadPolicyTest.cpp").exists() && file("src/test/cpp/TextureBudgetPolicyTest.cpp").exists())
    }

    @Test fun summaryAndDocs() {
        val sum = file("../docs/OPTIMIZATION_SUMMARY_RU.md").readText()
        for (h in listOf("## 1. Рисование и жесты", "## 2. Память GPU", "## 3. Экспорт: GIF, YUV, снимки кадров, видео", "## 4. Звук и импорт",
                "## 5. Графики, кривые и эффекты", "## 6. Undo/Redo, большие проекты, Play и сетки"))
            assertTrue(h, sum.contains(h))
        assertTrue(sum.contains(".tsproj") && sum.contains("Резервная копия вручную"))
        assertTrue(file("../docs/RELEASE_NOTES_RU.md").readText().contains("OPTIMIZATION_SUMMARY_RU.md"))
        assertTrue(file("../docs/CHANGELOG_RU.md").readText().contains("Финальная контрольная проверка перед публикацией"))
        assertTrue(file("../docs/SPRINT_SETTINGS_RU.md").readText().contains("StylusSample.NO_HISTORY"))
        val guide = file("../docs/testing/TESTING_GUIDE_RU.md").readText()
        assertTrue(guide.contains("## 134.") && guide.contains("Release080FinalAuditTest"))
        assertTrue(Regex("versionName = \"0\\.(8\\.\\d+|9\\.\\d+)\"").containsMatchIn(file("build.gradle.kts").readText()))   // 0.8.1
    }
}
