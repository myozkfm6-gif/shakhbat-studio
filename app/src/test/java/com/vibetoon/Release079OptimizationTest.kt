package com.vibetoon

import com.vibetoon.domain.export.ExportFiles
import com.vibetoon.domain.perf.FirstIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Random

/**
 * 0.7.9: точечный аудит без новых функций - большие проекты и Undo/Redo, отмена и сбои импорта/экспорта, тяжёлые
 * сочетания рендера. Каждая правка сравнивается с прежним кодом (формулы и последовательности скопированы из 0.7.8)
 * или проверяется на инвариант, на котором держится; плюс проводка в приложении (строки исходников).
 */
class Release079OptimizationTest {
    private fun file(p: String): File = listOf(File(p), File("app/$p"), File(p.removePrefix("../"))).first { it.exists() }
    private fun src(p: String) = file("src/main/$p").readText()
    private val vm by lazy { src("java/com/vibetoon/ui/MainViewModel.kt") }

    private data class Item(val id: Int, val tag: String)

    // ---- Undo/Redo: прежний слой по id - индекс вместо firstOrNull на каждый слой ----

    @Test fun firstIndexAnswersExactlyLikeFirstOrNullIncludingDuplicatesAndMissing() {
        val rnd = Random(79)
        repeat(300) { round ->
            val n = rnd.nextInt(400)
            // id с повторами (испорченный проект) и разрывами
            val items = List(n) { Item(rnd.nextInt(maxOf(1, n / 2 + 1)) - 2, "t$round-$it") }
            val idx = FirstIndex.of(items) { it.id }
            for (k in -5..n + 5) {
                val legacy = items.firstOrNull { it.id == k }   // 0.7.8: restore()
                val now = idx[k]
                assertSame("round $round key $k", legacy, now)
            }
        }
        assertNull(FirstIndex.of(emptyList<Item>()) { it.id }[0])
    }

    @Test fun firstIndexKeepsFirstWhereAssociateByWouldKeepLast() {
        val a = Item(7, "first"); val b = Item(7, "second")
        val list = listOf(a, Item(1, "x"), b)
        assertSame(a, FirstIndex.of(list) { it.id }[7])
        assertSame(b, list.associateBy { it.id }[7])   // поэтому associateBy не годится как замена
        assertEquals(2, FirstIndex.of(list) { it.id }.size)
    }

    @Test fun firstIndexIsLinearOnHeavyScene() {
        // 20 000 слоёв: прежний поиск - 2·10⁸ сравнений на шаг истории, индекс - один проход
        val items = List(20_000) { Item(it, "") }
        val t0 = System.nanoTime()
        val idx = FirstIndex.of(items) { it.id }
        var found = 0
        for (m in items) if (idx[m.id] === m) found++
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertEquals(items.size, found)
        assertTrue("index took $ms ms", ms < 2_000)
    }

    @Test fun restoreUsesTheIndexEverywhere() {
        val restore = vm.substringAfter("private fun restore(snap: Snapshot) {").substringBefore("/** 0.6.3: ключи и значения параметров текста")
        assertTrue(restore.contains("val oldFirst = com.vibetoon.domain.perf.FirstIndex.of(oldMedia) { it.id }"))
        assertFalse(restore.contains("oldMedia.firstOrNull"))
        assertTrue(restore.contains("val current = oldFirst[item.id]"))
        assertTrue(restore.contains("val was = oldFirst[p.first]?.cells"))
        assertTrue(restore.contains("m.isText && oldFirst[m.id].let { o ->"))
        assertTrue(restore.contains("oldFirst[m.id]?.vectors != m.vectors"))
        // индекс строится из копии ДО media.clear() - прежние слои, а не новые
        assertTrue(restore.indexOf("val oldFirst") < restore.indexOf("media.clear()"))
        assertTrue(restore.indexOf("val oldMedia = media.toList()") < restore.indexOf("val oldFirst"))
    }

    // ---- снимки истории и автосохранение: неизменяемые карты по ссылке ----

    private val deformVars = listOf("groupDeformationAnchors", "warpGridSizes", "denseWarps", "pivotOverrides")

    @Test fun deformationMapsAreOnlyEverReplacedNeverMutated() {
        // на этом держится отказ от toMap(): любая правка - новая карта (+, -, emptyMap, копия при загрузке)
        for (v in deformVars) {
            assertTrue(vm.contains("private var $v: Map<"))
            val assigns = Regex("""(?m)^\s*(?:[^/\n]*[;{]\s*)?$v\s*=\s*([^\n]+)""").findAll(vm).map { it.groupValues[1] }.toList()
            assertTrue("$v assignments found", assigns.isNotEmpty())
            for (rhs in assigns) {
                assertFalse("$v = $rhs", rhs.contains("mutableMapOf") || rhs.contains("HashMap(") || rhs.contains("toMutableMap"))
            }
            assertFalse(vm.contains("$v as Mutable") || vm.contains("($v as java.util"))
            assertFalse(Regex("""\b$v\s*(\[[^\]]+\]\s*=|\.put\(|\.remove\(|\.clear\(\)|\+=|-=)""").containsMatchIn(vm))
        }
    }

    @Test fun historyByReferenceRestoresTheSameStatesAsHistoryByCopy() {
        // модель 0.7.8 (toMap на записи и при восстановлении) против 0.7.9 (ссылка) при правках только заменой карты
        val rnd = Random(709)
        var current: Map<Int, Pair<Float, Float>> = emptyMap()
        val legacyStack = ArrayDeque<Map<Int, Pair<Float, Float>>>()
        val newStack = ArrayDeque<Map<Int, Pair<Float, Float>>>()
        val expected = ArrayDeque<Map<Int, Pair<Float, Float>>>()
        repeat(5000) {
            when (rnd.nextInt(4)) {
                0, 1 -> {   // checkpoint + правка
                    legacyStack.addLast(current.toMap()); newStack.addLast(current); expected.addLast(HashMap(current))
                    if (legacyStack.size > 50) { legacyStack.removeFirst(); newStack.removeFirst(); expected.removeFirst() }
                    val id = rnd.nextInt(30)
                    current = if (rnd.nextBoolean()) current + (id to (rnd.nextFloat() to rnd.nextFloat())) else current - id
                }
                2 -> if (newStack.isNotEmpty()) {   // undo
                    val l = legacyStack.removeLast().toMap(); val n = newStack.removeLast(); val e = expected.removeLast()
                    assertEquals(e, l); assertEquals(e, n); assertEquals(l, n)
                    current = n
                }
                else -> current = current + (rnd.nextInt(30) to (0f to 0f))
            }
        }
    }

    @Test fun snapshotRestoreAndSaveNoLongerCopyDeformationMaps() {
        val snap = vm.substringAfter("private fun snapshot() = Snapshot(").substringBefore("\n")
        assertTrue(snap.contains("HashMap(base)") && snap.contains("media.toList()"))   // изменяемые - копируются, как раньше
        assertTrue(snap.contains("groupAnchors = groupDeformationAnchors, warpSizes = warpGridSizes, denseWarps = denseWarps, pivots = pivotOverrides,"))
        assertFalse(snap.contains(".toMap()"))
        for ((v, f) in deformVars.zip(listOf("groupAnchors", "warpSizes", "denseWarps", "pivots")))
            assertTrue(vm.contains("        $v = snap.$f\n"))
        val save = vm.substringAfter("private suspend fun saveNow(): Boolean").substringBefore("withContext(Dispatchers.IO) { projects.save(data) }")
        assertTrue(save.contains("layerProps, groupDeformationAnchors, warpGridSizes, denseWarps, pivotOverrides, (if (liveIds == null)"))
        assertFalse(save.contains("pivotOverrides.toMap()"))
        // множество id слоёв - одно на сохранение
        assertEquals(1, Regex("""layers\.mapTo\(HashSet\(\)\)""").findAll(save).count())
        assertTrue(save.contains("SceneCanvas.prune(_scenes.value, liveIds)") && save.contains("StackOrder.prune(stackOrder, liveIds)"))
        // загрузка проекта по-прежнему копирует (карты из разбора JSON)
        assertTrue(vm.contains("pivotOverrides = data.pivots.toMap()"))
    }

    @Test fun pruneWithOneSharedSetEqualsPruneWithTwoFreshSets() {
        val rnd = Random(11)
        repeat(200) {
            val ids = List(rnd.nextInt(60)) { rnd.nextInt(80) }
            val order = (0 until rnd.nextInt(10)).associate { g -> g to List(rnd.nextInt(8)) { rnd.nextInt(80) } }
            val shared = ids.toHashSet()
            val a = com.vibetoon.domain.model.StackOrder.prune(order, ids.toHashSet())
            val b = com.vibetoon.domain.model.StackOrder.prune(order, shared)
            assertEquals(a, b)
            assertEquals(ids.toHashSet(), shared)   // prune не меняет переданное множество
        }
    }

    // ---- импорт: отмена секвенции не оставляет файлов ----

    @Test fun cancelledSequenceImportDeletesCopiedFramesAndStopsEarly() {
        val seq = vm.substringAfter("fun importImageSequence(uris: List<Uri>, asSymbol: Boolean) {").substringBefore("/** Пакет 15: выбранный файл - GIF")
        assertTrue(seq.contains("ensureActive()"))
        assertTrue(seq.indexOf("ensureActive()") < seq.indexOf("importer.copy(uris[picked[k]], dest)"))
        assertTrue(seq.contains("withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { if (!inserted) copied.forEach { it.delete() } }"))
        assertFalse(seq.contains("catch (t: kotlinx.coroutines.CancellationException) { throw t }"))
        assertTrue(seq.contains("if (projectId != pid || closing) { withContext(Dispatchers.IO) { copied.forEach { it.delete() } }; return@launchImport }"))
        assertTrue(vm.contains("import kotlinx.coroutines.ensureActive"))
        // пакет картинок и GIF - как и раньше
        assertTrue(vm.contains("withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { items.forEach { runCatching { projects.fileOf(pid, it.file).delete() } } }"))
        assertTrue(vm.contains("withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { if (!inserted) written.forEach { it.delete() } }"))
    }

    // ---- замена файла: цель не пропадает до замены ----

    private fun tmpDir(): File = Files.createTempDirectory("vt079").toFile()

    /** 0.7.8: Mp4Audio.addTrack / MediaImporter.downscaleFile. */
    private fun legacyReplace(tmp: File, target: File) {
        if (!target.delete() || !tmp.renameTo(target)) { tmp.copyTo(target, overwrite = true); tmp.delete() }
    }

    @Test fun replaceEndsInTheSameStateAsLegacy() {
        val d = tmpDir()
        try {
            for (targetExists in listOf(true, false)) for (size in listOf(0, 1, 70_000)) {
                val bytes = ByteArray(size) { (it * 31).toByte() }
                val t1 = File(d, "a.mp4"); val s1 = File(d, "a.mp4.audio.tmp")
                val t2 = File(d, "b.mp4"); val s2 = File(d, "b.mp4.audio.tmp")
                if (targetExists) { t1.writeBytes(byteArrayOf(1, 2, 3)); t2.writeBytes(byteArrayOf(1, 2, 3)) }
                s1.writeBytes(bytes); s2.writeBytes(bytes)
                legacyReplace(s1, t1)
                ExportFiles.replace(s2, t2)
                assertTrue(t1.readBytes().contentEquals(t2.readBytes()))
                assertTrue(t2.readBytes().contentEquals(bytes))
                assertFalse(s1.exists()); assertFalse(s2.exists())
                t1.delete(); t2.delete()
            }
        } finally { d.deleteRecursively() }
    }

    @Test fun replaceNeverLeavesTheTargetMissingOnTheRenamePath() {
        val d = tmpDir()
        try {
            val target = File(d, "v.mp4").apply { writeText("silent video") }
            val tmp = File(d, "v.mp4.audio.tmp").apply { writeText("video with sound") }
            val inode = Files.readAttributes(tmp.toPath(), java.nio.file.attribute.BasicFileAttributes::class.java).fileKey()
            ExportFiles.replace(tmp, target)
            assertEquals("video with sound", target.readText())
            // тот же файл переименован поверх цели (без копии и без промежуточного удаления цели)
            val after = Files.readAttributes(target.toPath(), java.nio.file.attribute.BasicFileAttributes::class.java).fileKey()
            if (inode != null) assertEquals(inode, after)
        } finally { d.deleteRecursively() }
    }

    @Test fun mp4AudioAndResolutionLimitUseTheSafeReplace() {
        val mp4 = src("java/com/vibetoon/data/Mp4Audio.kt")
        assertTrue(mp4.contains("com.vibetoon.domain.export.ExportFiles.replace(tmp, video)"))
        assertFalse(mp4.contains("video.delete()"))
        assertTrue(mp4.contains("tmp.delete()\n            Result.failure(t)"))   // сбой - временный файл удаляется, как раньше
        val imp = src("java/com/vibetoon/data/MediaImporter.kt")
        assertTrue(imp.contains("com.vibetoon.domain.export.ExportFiles.replace(tmp, file)"))
        assertFalse(imp.contains("if (!file.delete() || !tmp.renameTo(file))"))
    }

    // ---- звук: отказ по числу каналов до второго буфера ----

    @Test fun audioDecodeRejectsMultichannelBeforeAllocatingTheJoinedBuffer() {
        val eng = src("java/com/vibetoon/data/AudioEngine.kt")
        val dec = eng.substringAfter("private fun decode(file: File): Pcm {").substringBefore("private companion object")
        val check = dec.indexOf("if (ch > 2) error(\"каналов больше двух\")")
        val alloc = dec.indexOf("val all = ShortArray(count.toInt())")
        assertTrue(check in 0 until alloc)
        assertEquals(1, Regex("""каналов больше двух""").findAll(dec).count())
    }

    // ---- нативный рендер: сетка не перезаливается без изменений ----

    @Test fun meshUploadIsSkippedOnlyForTheSameMeshOfTheSameGeneration() {
        val cpp = src("cpp/render/Renderer.cpp")
        val h = src("cpp/render/Renderer.h")
        val pol = src("cpp/render/MeshUploadPolicy.h")
        assertTrue(pol.contains("inline bool needsUpload(Slot& s, const void* mesh, uint64_t gen)"))
        assertTrue(h.contains("#include \"render/MeshUploadPolicy.h\""))
        assertTrue(h.contains("meshupload::Slot meshUploaded_;") && h.contains("uint64_t meshGen_ = 0;"))
        val draw = cpp.substringAfter("void Renderer::drawQuadOrGrid(const float* warp) {").substringBefore("void Renderer::drawTexture(")
        assertTrue(draw.contains("const bool upload = meshupload::needsUpload(meshUploaded_, curMesh_, meshGen_);"))
        // привязки как раньше, пропускается только заливка
        assertTrue(draw.contains("glBindBuffer(GL_ARRAY_BUFFER, meshVbo_);\n        if (upload) glBufferData(GL_ARRAY_BUFFER"))
        assertTrue(draw.contains("glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, meshIbo_);\n        if (upload) glBufferData(GL_ELEMENT_ARRAY_BUFFER"))
        val set = cpp.substringAfter("void Renderer::setMeshes(").substringBefore("void Renderer::setScene(")
        assertTrue(set.contains("++meshGen_;") && set.contains("meshupload::invalidate(meshUploaded_);"))
        assertTrue(set.indexOf("meshes_.clear();") < set.indexOf("++meshGen_;"))
        assertTrue(cpp.contains("glGenBuffers(1, &meshIbo_);\n    meshupload::invalidate(meshUploaded_);"))
        assertTrue(cpp.substringAfter("void Renderer::release() {").substringBefore("}\n").contains("meshupload::invalidate(meshUploaded_);"))
        // curMesh_ берётся только из meshes_ (адрес + поколение - надёжный ключ)
        assertEquals(1, Regex("""curMesh_ = [^n]""").findAll(cpp).count())
        val wf = file("../.github/workflows/android-build.yml").readText()
        assertTrue(wf.contains("app/src/test/cpp/MeshUploadPolicyTest.cpp"))
        assertTrue(wf.contains("CropPolicyTest MeshUploadPolicyTest LayerBoundsTest"))   // и 32-битная сборка
    }

    // ---- выпуск: версия и документы ----

    @Test fun docsAndVersion() {
        val gradle = file("build.gradle.kts").readText()
        // 0.8.0: версия - 0.7.9 или новее, заголовок сводки - по текущему выпуску
        assertTrue(Regex("versionCode = (79|[89]\\d|\\d{3,})").containsMatchIn(gradle))
        assertTrue(Regex("versionName = \"0\\.(7\\.9|[89]\\.\\d+)\"").containsMatchIn(gradle))
        val log = file("../docs/CHANGELOG_RU.md").readText()
        assertTrue(log.contains("## 0.7.9") && log.contains("0.6.1–0.7.9"))
        assertTrue(file("../docs/RELEASE_NOTES_RU.md").readText().contains("## Что нового в 0.4.8–0.7.9") ||
            Regex("## Что нового в 0\\.4\\.8–0\\.[89]\\.\\d+").containsMatchIn(file("../docs/RELEASE_NOTES_RU.md").readText()))
        val guide = file("../docs/testing/TESTING_GUIDE_RU.md").readText()
        assertTrue(guide.contains("## 132.") && guide.contains("Release079OptimizationTest"))
        assertNotNull(Regex("#### 0\\.7\\.9").find(file("../docs/SPRINT_SETTINGS_RU.md").readText()))
    }
}
