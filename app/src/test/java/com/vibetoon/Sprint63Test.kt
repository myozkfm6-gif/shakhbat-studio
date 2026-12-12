package com.vibetoon

import com.vibetoon.domain.project.MEDIA_ID_BASE
import com.vibetoon.domain.project.PaintDirtyQueue
import com.vibetoon.domain.project.PaintFlush
import com.vibetoon.domain.project.PaintSaveBarrier
import com.vibetoon.domain.project.PaintTargets
import com.vibetoon.domain.project.ProjectArchive
import com.vibetoon.domain.project.SafeFiles
import com.vibetoon.domain.project.SaveRecovery
import com.vibetoon.domain.settings.SettingsBackup
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

/**
 * Спринт 63: аудит сохранения. Поведение очереди рисунка (удаление, слияние, Undo/Redo не оставляют «вечную» ошибку),
 * повтор после временного и постоянного отказа, окно выхода без сохранения, запись без полукопий, импорт битых данных,
 * резервная копия настроек.
 */
class Sprint63Test {
    /** Запуск suspend-кода без библиотеки корутин: в тестах ничего не приостанавливается. */
    private fun <T> runSuspend(block: suspend () -> T): T {
        var out: Result<T>? = null
        block.startCoroutine(Continuation(EmptyCoroutineContext) { out = it })
        return out!!.getOrThrow()
    }

    /**
     * Модель проекта для очереди: медиа-слои (id -> картинка ли), удалённые слои PSD и «диск» - что записано.
     * Писатель возвращает заданные исходы по очереди, затем WRITTEN.
     */
    private class Model {
        val media = HashMap<Int, Boolean>()
        val deletedPsd = HashSet<Int>()
        val disk = ArrayList<Int>()
        val script = HashMap<Int, ArrayDeque<PaintFlush.Outcome>>()
        var metadataWrites = 0
        val log = ArrayList<String>()
        fun classify(id: Int) = PaintTargets.classify(id, id in media, media[id] == true, id in deletedPsd)
        fun write(id: Int): PaintFlush.Outcome {
            val o = script[id]?.removeFirstOrNull() ?: PaintFlush.Outcome.WRITTEN
            if (o == PaintFlush.Outcome.WRITTEN) disk += id
            return o
        }
    }

    private fun flush(q: PaintDirtyQueue, m: Model) = runSuspend { PaintFlush.run(q, m::classify, { m.log += it }) { m.write(it) } }

    /** Как saveNow: project.json пишется, только если рисунок сохранён. */
    private fun save(q: PaintDirtyQueue, m: Model): Boolean = runSuspend {
        PaintSaveBarrier.save(paint = { PaintFlush.run(q, m::classify, { m.log += it }) { m.write(it) }.ok }, metadata = { m.metadataWrites++ })
    }

    private val layer = MEDIA_ID_BASE + 1
    private val other = MEDIA_ID_BASE + 2

    // ---- 1. очередь рисунка: удаление, слияние, Undo/Redo ----

    @Test fun drawThenDeleteLayerStillSaves() {
        val m = Model().apply { media[layer] = true }
        val q = PaintDirtyQueue()
        q += layer                      // штрих
        m.media.remove(layer)           // корзина
        assertTrue("сохранение после удаления нарисованного слоя проходит", save(q, m))
        assertEquals(1, m.metadataWrites)
        assertTrue(q.isEmpty())
        assertEquals(setOf(layer), q.parkedIds())
        assertTrue("файл удалённого слоя не пишется", m.disk.isEmpty())
        assertTrue("второе сохранение тоже проходит", save(q, m))
        assertEquals(2, m.metadataWrites)
    }

    @Test fun undoAddLayerThenRedoWritesDrawingBack() {
        val m = Model().apply { media[layer] = true }
        val q = PaintDirtyQueue()
        q += layer
        m.media.remove(layer)                             // Undo «Добавить слой»
        q.reconcile { m.classify(it) == PaintTargets.Kind.WRITE }
        assertTrue(save(q, m))
        assertTrue(m.disk.isEmpty())
        m.media[layer] = true                             // Redo
        val change = q.reconcile { m.classify(it) == PaintTargets.Kind.WRITE }
        assertEquals(listOf(layer), change.revived)
        assertTrue(save(q, m))
        assertEquals("рисунок вернувшегося слоя записан", listOf(layer), m.disk)
        assertTrue(q.parkedIds().isEmpty())
    }

    @Test fun lateUndoOfStrokeOnDeletedLayerDoesNotBlockSaving() {
        // Undo штриха помечает слой из фонового потока уже после удаления слоя
        val m = Model()
        val q = PaintDirtyQueue()
        q += layer
        val r = flush(q, m)
        assertTrue(r.ok)
        assertEquals(listOf(layer), r.parked)
        assertTrue(m.log.single().contains("layer=$layer"))
    }

    @Test fun mergeDownWritesTargetAndParksRemovedTop() {
        val m = Model().apply { media[layer] = true; media[other] = true }
        val q = PaintDirtyQueue()
        q += other; q += layer           // нарисовали на верхнем, слили в нижний
        m.media.remove(other)
        val r = flush(q, m)
        assertTrue(r.ok)
        assertEquals(listOf(layer), r.written)
        assertEquals(listOf(other), r.parked)
    }

    @Test fun deletedPsdLayerParksAndUndoDeleteRevives() {
        val psd = 7
        val m = Model()
        val q = PaintDirtyQueue()
        q += psd
        m.deletedPsd += psd
        assertTrue(save(q, m))
        assertTrue(m.disk.isEmpty())
        m.deletedPsd -= psd               // Undo удаления
        q.reconcile { m.classify(it) == PaintTargets.Kind.WRITE }
        assertTrue(save(q, m))
        assertEquals(listOf(psd), m.disk)
    }

    @Test fun layerThatIsNoLongerRasterIsParkedNotFailed() {
        val m = Model().apply { media[layer] = false }   // Undo «Растеризовать»: снова текст
        val q = PaintDirtyQueue()
        q += layer
        assertEquals(PaintTargets.Kind.NOT_RASTER, m.classify(layer))
        assertTrue(save(q, m))
        assertEquals(setOf(layer), q.parkedIds())
    }

    @Test fun classifyCoversAllIdRanges() {
        assertEquals(PaintTargets.Kind.WRITE, PaintTargets.classify(3, false, false, false))
        assertEquals(PaintTargets.Kind.GONE, PaintTargets.classify(3, false, false, true))
        assertEquals(PaintTargets.Kind.GONE, PaintTargets.classify(layer, false, false, false))
        assertEquals(PaintTargets.Kind.GONE, PaintTargets.classify(-5, false, false, false))
        assertEquals(PaintTargets.Kind.WRITE, PaintTargets.classify(layer, true, true, false))
    }

    @Test fun markingParkedLayerAgainRequeuesIt() {
        val q = PaintDirtyQueue()
        q.park(layer)
        q += layer
        assertTrue(layer in q)
        assertTrue(q.parkedIds().isEmpty())
    }

    @Test fun newPsdDropsOldPsdIdsButKeepsMediaLayers() {
        val q = PaintDirtyQueue()
        q += 3; q += layer; q.park(4)
        q.dropIf { it < MEDIA_ID_BASE }
        assertEquals(listOf(layer), q.pending())
        assertTrue(q.parkedIds().isEmpty())
    }

    @Test fun clearForgetsEverything() {
        val q = PaintDirtyQueue()
        q += layer; q.park(other)
        q.clear()
        assertTrue(q.isEmpty()); assertTrue(q.parkedIds().isEmpty())
    }

    // ---- 2. повтор после временного и постоянного отказа ----

    @Test fun transientFailureRetriesAndThenSaves() {
        val m = Model().apply { media[layer] = true; script[layer] = ArrayDeque(listOf(PaintFlush.Outcome.TRANSIENT)) }
        val q = PaintDirtyQueue()
        q += layer
        val first = flush(q, m)
        assertFalse(first.ok)
        assertTrue("временный отказ - повтор имеет смысл", first.transient)
        assertTrue("слой остался в очереди", layer in q)
        val second = flush(q, m)
        assertTrue(second.ok)
        assertEquals(listOf(layer), m.disk)
        assertTrue(q.isEmpty())
    }

    @Test fun permanentFailureIsReportedButNotSticky() {
        // нет места: первый раз запись не удалась, после освобождения места - удалась
        val m = Model().apply { media[layer] = true; media[other] = true; script[layer] = ArrayDeque(listOf(PaintFlush.Outcome.PERMANENT)) }
        val q = PaintDirtyQueue()
        q += layer; q += other
        assertFalse(save(q, m))
        assertEquals("project.json не пишется при несохранённом рисунке", 0, m.metadataWrites)
        assertEquals("другой слой при этом записан", listOf(other), m.disk)
        val r = flush(q, m)
        assertTrue("после устранения причины сохранение проходит", r.ok)
        assertTrue(save(q, m))
        assertEquals(1, m.metadataWrites)
    }

    @Test fun mixedFailuresAreNotTransient() {
        val m = Model().apply {
            media[layer] = true; media[other] = true
            script[layer] = ArrayDeque(listOf(PaintFlush.Outcome.TRANSIENT)); script[other] = ArrayDeque(listOf(PaintFlush.Outcome.PERMANENT))
        }
        val q = PaintDirtyQueue()
        q += layer; q += other
        val r = flush(q, m)
        assertFalse(r.ok); assertFalse(r.transient)
        assertEquals(setOf(layer, other), r.failed.keys)
    }

    @Test fun interruptedFlushKeepsUnwrittenLayersQueued() {
        val third = MEDIA_ID_BASE + 3
        val q = PaintDirtyQueue()
        q += layer; q += other; q += third
        try {
            runSuspend { PaintFlush.run(q, { PaintTargets.Kind.WRITE }) { id -> if (id == other) throw IllegalStateException("cancel") else PaintFlush.Outcome.WRITTEN } }
            fail("исключение должно пройти наружу")
        } catch (e: IllegalStateException) { }
        assertEquals("записанный слой не возвращается, прерванный и следующий - в очереди", listOf(other, third), q.pending())
    }

    @Test fun emptyQueueSavesImmediately() {
        val r = flush(PaintDirtyQueue(), Model())
        assertTrue(r.ok); assertTrue(r.written.isEmpty())
    }

    // ---- 3. окно выхода без сохранения ----

    @Test fun recoveryCauseMapping() {
        assertEquals(SaveRecovery.Cause.RECOVERY, SaveRecovery.causeOf(true, true, true))
        assertEquals(SaveRecovery.Cause.METADATA, SaveRecovery.causeOf(false, false, true))
        assertEquals(SaveRecovery.Cause.PAINT_TRANSIENT, SaveRecovery.causeOf(false, true, true))
        assertEquals(SaveRecovery.Cause.PAINT_PERMANENT, SaveRecovery.causeOf(false, true, false))
    }

    @Test fun everyCauseOffersBackupAndExit() {
        for (c in SaveRecovery.Cause.values()) {
            val o = SaveRecovery.options(c)
            assertTrue(SaveRecovery.Option.BACKUP in o)
            assertTrue(SaveRecovery.Option.DISCARD in o)
            assertEquals(c != SaveRecovery.Cause.RECOVERY, SaveRecovery.Option.RETRY in o)
            assertTrue(SaveRecovery.message(c).isNotBlank())
        }
        assertEquals(SaveRecovery.Cause.values().size, SaveRecovery.Cause.values().map { SaveRecovery.message(it) }.toSet().size)
    }

    @Test fun backupNoteTellsWhetherLatestEditsAreIncluded() {
        assertEquals("Резервная копия .tsproj сохранена", SaveRecovery.backupNote(written = true, saved = true))
        assertTrue(SaveRecovery.backupNote(written = true, saved = false).contains("не вошли"))
        assertTrue(SaveRecovery.backupNote(written = false, saved = true, noSpace = true).contains("нет места"))
        assertTrue(SaveRecovery.backupNote(written = false, saved = false).startsWith("Не удалось"))
    }

    // ---- 4. запись без полукопий ----

    private fun tmpDir(): File = kotlin.io.path.createTempDirectory("s63").toFile()

    @Test fun atomicWriteReplacesAndLeavesNoTmp() {
        val d = tmpDir()
        val target = File(d, "project.json").apply { writeText("old") }
        val tmp = File(d, "project.json.tmp")
        SafeFiles.writeAtomically(target, tmp, "new".toByteArray())
        assertEquals("new", target.readText())
        assertFalse(tmp.exists())
        d.deleteRecursively()
    }

    @Test fun failedAtomicWriteKeepsOldFileAndRemovesTmp() {
        val d = tmpDir()
        // цель - непустая папка: переименование не удаётся (как отказ файловой системы)
        val target = File(d, "project.json").apply { mkdirs(); File(this, "x").writeText("keep") }
        val tmp = File(d, "project.json.tmp")
        try { SafeFiles.writeAtomically(target, tmp, "new".toByteArray()); fail() } catch (e: IOException) { }
        assertFalse("недописанный tmp удалён", tmp.exists())
        assertEquals("keep", File(target, "x").readText())
        d.deleteRecursively()
    }

    @Test fun moveDirByRename() {
        val d = tmpDir()
        val src = File(d, "src").apply { mkdirs(); File(this, "project.json").writeText("{}") }
        val dst = File(d, "dst")
        SafeFiles.moveDir(src, dst)
        assertTrue(File(dst, "project.json").isFile)
        assertFalse(src.exists())
        d.deleteRecursively()
    }

    @Test fun brokenCopyLeavesNoHalfProject() {
        val d = tmpDir()
        val src = File(d, "src").apply { mkdirs(); File(this, "project.json").writeText("{}"); File(this, "assets").mkdirs(); File(this, "assets/a.png").writeText("png") }
        val dst = File(d, "dst")
        try {
            SafeFiles.moveDir(src, dst, rename = { _, _ -> false }) { _, b ->
                b.mkdirs(); File(b, "project.json").writeText("{}")      // часть скопирована...
                throw IOException("ENOSPC (No space left on device)")    // ...и место кончилось
            }
            fail()
        } catch (e: IOException) { assertTrue(ProjectArchive.isNoSpace(e)) }
        assertFalse("полукопия удалена", dst.exists())
        assertTrue("исходник цел", File(src, "assets/a.png").isFile)
        d.deleteRecursively()
    }

    @Test fun copyFallbackMovesEverything() {
        val d = tmpDir()
        val src = File(d, "src").apply { mkdirs(); File(this, "assets").mkdirs(); File(this, "assets/a.png").writeText("png"); File(this, "project.json").writeText("{}") }
        val dst = File(d, "dst")
        SafeFiles.moveDir(src, dst, rename = { _, _ -> false })
        assertEquals("png", File(dst, "assets/a.png").readText())
        assertFalse(src.exists())
        d.deleteRecursively()
    }

    @Test fun moveDirRefusesExistingTarget() {
        val d = tmpDir()
        val src = File(d, "src").apply { mkdirs() }
        val dst = File(d, "dst").apply { mkdirs(); File(this, "mine").writeText("1") }
        try { SafeFiles.moveDir(src, dst); fail() } catch (e: IOException) { }
        assertEquals("1", File(dst, "mine").readText())
        d.deleteRecursively()
    }

    @Test fun documentWriteOutcomes() {
        var cleaned = 0
        val out = ByteArrayOutputStream()
        assertEquals(SafeFiles.Outcome.OK, SafeFiles.writeDocument({ out }, { cleaned++ }) { it.write(1) })
        assertEquals(0, cleaned)
        assertEquals(SafeFiles.Outcome.NO_SPACE, SafeFiles.writeDocument({ ByteArrayOutputStream() }, { cleaned++ }) { throw IOException("write failed: ENOSPC") })
        assertEquals(1, cleaned)
        assertEquals(SafeFiles.Outcome.FAILED, SafeFiles.writeDocument({ null }, { cleaned++ }) { })
        assertEquals(2, cleaned)
        assertEquals(SafeFiles.Outcome.FAILED, SafeFiles.writeDocument({ throw SecurityException("no permission") }, { cleaned++ }) { })
        assertEquals(3, cleaned)
        // ошибка самой очистки не роняет запись
        assertEquals(SafeFiles.Outcome.FAILED, SafeFiles.writeDocument({ ByteArrayOutputStream() }, { error("provider gone") }) { throw IOException("x") })
    }

    @Test fun cancelledDocumentWriteCleansAndRethrows() {
        var cleaned = false
        try {
            SafeFiles.writeDocument({ ByteArrayOutputStream() }, { cleaned = true }) { throw java.util.concurrent.CancellationException("left") }
            fail()
        } catch (e: java.util.concurrent.CancellationException) { }
        assertTrue(cleaned)
    }

    @Test fun readCappedStopsOnHugeFiles() {
        assertArrayEquals(byteArrayOf(1, 2, 3), SafeFiles.readCapped(ByteArrayInputStream(byteArrayOf(1, 2, 3)), 3))
        assertNull(SafeFiles.readCapped(ByteArrayInputStream(ByteArray(100_000)), 50_000))
        assertEquals(0, SafeFiles.readCapped(ByteArrayInputStream(ByteArray(0)), 10)!!.size)
    }

    // ---- 5. импорт битых, обрезанных и глубоких данных ----

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val bo = ByteArrayOutputStream()
        ZipOutputStream(bo).use { z -> for ((n, b) in entries) { z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
        return bo.toByteArray()
    }

    @Test fun truncatedArchiveIsDamagedNotCrash() {
        val big = ByteArray(200_000) { (it * 31).toByte() }
        val zip = zipOf("project.json" to "{}".toByteArray(), "assets/a.png" to big)
        val cut = zip.copyOf(zip.size / 2)
        val d = tmpDir()
        try { ProjectArchive.unzip(ByteArrayInputStream(cut), d); fail() } catch (e: ProjectArchive.ImportException) {
            assertEquals(ProjectArchive.Reason.DAMAGED, e.reason)
        }
        d.deleteRecursively()
    }

    @Test fun zipBombLimitsHold() {
        val zip = zipOf("a" to ByteArray(10), "b" to ByteArray(10), "c" to ByteArray(10))
        val d = tmpDir()
        try { ProjectArchive.unzip(ByteArrayInputStream(zip), d, maxEntries = 2); fail() } catch (e: ProjectArchive.ImportException) { assertEquals(ProjectArchive.Reason.TOO_LARGE, e.reason) }
        try { ProjectArchive.unzip(ByteArrayInputStream(zip), tmpDir(), maxBytes = 15); fail() } catch (e: ProjectArchive.ImportException) { assertEquals(ProjectArchive.Reason.TOO_LARGE, e.reason) }
        d.deleteRecursively()
    }

    @Test fun pathTraversalEntriesAreSkipped() {
        val d = tmpDir()
        val inner = File(d, "inner").apply { mkdirs() }
        val n = ProjectArchive.unzip(ByteArrayInputStream(zipOf("../evil.txt" to "x".toByteArray(), "/abs.txt" to "y".toByteArray(), "ok.txt" to "z".toByteArray())), inner)
        assertEquals("../ пропущен, абсолютный путь лёг внутрь папки", 2, n)
        assertFalse(File(d, "evil.txt").exists())
        assertTrue(File(inner, "abs.txt").isFile)
        d.deleteRecursively()
    }

    private fun prepare(text: String) = ProjectArchive.prepareJson(text, "new", 1L, emptyList()) { true }

    @Test fun brokenProjectJsonVariantsAreDamaged() {
        val deep = "[".repeat(5000) + "]".repeat(5000)
        val deepObj = "{\"version\":1,\"base\":" + "{\"a\":".repeat(3000) + "1" + "}".repeat(3000) + "}"
        for (text in listOf("", "   ", "{", "{\"version\":1,\"name\":\"x\"", deep, "null", "[]", "\"str\"", deepObj)) {
            try { prepare(text); fail("должен быть отказ: ${text.take(20)}") }
            catch (e: ProjectArchive.ImportException) { assertTrue(e.reason == ProjectArchive.Reason.DAMAGED || e.reason == ProjectArchive.Reason.NOT_PROJECT) }
        }
    }

    @Test fun newerProjectVersionIsRefusedClearly() {
        try { prepare("{\"format\":\"vibetoon-project\",\"version\":999,\"name\":\"x\"}"); fail() }
        catch (e: ProjectArchive.ImportException) { assertEquals(ProjectArchive.Reason.NEWER_VERSION, e.reason) }
    }

    @Test fun emptyOrForeignFileIsNotProject() {
        assertEquals(ProjectArchive.Kind.UNKNOWN, ProjectArchive.detect(ByteArray(32), 0))
        assertEquals(ProjectArchive.Kind.UNKNOWN, ProjectArchive.detect("GIF89a....".toByteArray().copyOf(32), 10))
    }

    // ---- 6. резервная копия настроек ----

    @Test fun settingsRoundTripKeepsTypes() {
        val text = SettingsBackup.encode(mapOf("show_grid" to true, "grid_cells" to 24, "lang" to "en", "zoom" to 1.5f, "stamp" to 1234567890123L, "onboarded" to true))
        val v = SettingsBackup.decode(text)!!
        assertEquals(true, SettingsBackup.restorable(false, v.getValue("show_grid")))
        assertEquals(24, SettingsBackup.restorable(16, v.getValue("grid_cells")))
        assertEquals("en", SettingsBackup.restorable("", v.getValue("lang")))
        assertEquals(1.5f, SettingsBackup.restorable(1f, v.getValue("zoom")))
        assertEquals(1234567890123L, SettingsBackup.restorable(0L, v.getValue("stamp")))
        assertFalse("служебный ключ не переносится", "onboarded" in v)
    }

    @Test fun settingsWrongTypesAreSkippedNotCast() {
        assertNull(SettingsBackup.restorable(16, "big"))
        assertNull(SettingsBackup.restorable(16, 2.5f))
        assertNull(SettingsBackup.restorable(true, 1))
        assertNull(SettingsBackup.restorable("ru", 5))
        assertNull("набор строк не перезаписывается строкой", SettingsBackup.restorable(setOf("a"), "a"))
        assertNull("дробное для ещё не существующего ключа не пишется", SettingsBackup.restorable(null, 2.5f))
        assertEquals(3, SettingsBackup.restorable(null, 3))
    }

    @Test fun brokenSettingsFilesAreRejected() {
        for (text in listOf("", "{", "[]", "{\"format\":\"other\",\"prefs\":{}}", "{\"format\":\"vibetoon-settings\",\"version\":99,\"prefs\":{}}",
            "{\"format\":\"vibetoon-settings\",\"version\":1}", "[".repeat(10_000))) assertNull(SettingsBackup.decode(text))
        assertTrue(SettingsBackup.decodeColors("{").isEmpty())
        assertNotNull(SettingsBackup.decode("{\"format\":\"vibetoon-settings\",\"prefs\":{}}"))
        assertTrue(SettingsBackup.MAX_BYTES >= 1024 * 1024)
    }
}
