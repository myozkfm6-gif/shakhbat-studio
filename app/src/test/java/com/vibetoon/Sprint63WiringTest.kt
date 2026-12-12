package com.vibetoon

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Спринт 63: проводка аудита сохранения в редактор, экран проектов и репозиторий - текстом исходников. Поведение
 * очереди рисунка, окна выхода, записи без полукопий и импорта битых данных проверяет Sprint63Test.
 */
class Sprint63WiringTest {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun kt(path: String) = file("src/main/java/com/vibetoon/$path").readText()
    private val vm by lazy { kt("ui/MainViewModel.kt") }
    private val screen by lazy { kt("ui/MainScreen.kt") }
    private val app by lazy { kt("ui/AppViewModel.kt") }
    private val repo by lazy { kt("data/ProjectRepository.kt") }
    private val settings by lazy { kt("ui/shell/SettingsDialog.kt") }

    private fun body(text: String, sig: String): String {
        val i = text.indexOf(sig)
        assertTrue("нет $sig", i >= 0)
        var depth = 0; var started = false; var j = text.indexOf('{', i)
        val start = j
        while (j < text.length) {
            val c = text[j]
            if (c == '{') { depth++; started = true } else if (c == '}') { depth--; if (started && depth == 0) break }
            j++
        }
        return text.substring(start, j + 1)
    }

    @Test fun paintQueueIsReconciledAfterDeleteAndHistory() {
        assertTrue(vm.contains("private val paintDirty = com.vibetoon.domain.project.PaintDirtyQueue()"))
        assertTrue("корзина (и слияние через неё)", body(vm, "fun deleteSelected(cp: Boolean = true)").contains("reconcilePaintQueue(\"delete\")"))
        val restore = body(vm, "private fun restore(snap: Snapshot)")
        assertTrue("Undo/Redo", restore.indexOf("reconcilePaintQueue(\"history\")") in 0 until restore.indexOf("updateCells(_frame.value)"))
        assertTrue("замена PSD", vm.contains("paintDirty.dropIf { it < MEDIA_ID_BASE }"))
    }

    @Test fun flushUsesDomainPassAndLogsContext() {
        val flush = body(vm, "private suspend fun flushPaintSaves(): Boolean")
        assertTrue(flush.contains("PaintFlush.run(paintDirty"))
        assertFalse("нет «вечного» постоянного отказа за отсутствующий файл", flush.contains("permanent = true"))
        val write = body(vm, "private suspend fun writePaintedLayer(")
        assertTrue(write.contains("project=\$pid layer=\$id reason="))
    }

    @Test fun closeNeverFailsSilently() {
        val close = body(vm, "fun closeProject(done: () -> Unit)")
        assertFalse(close.contains("if (!saveNow()) { closing = false; return@launch }"))
        assertTrue(close.contains("blockClose(lastSaveCause, done)"))
        assertTrue(close.contains("blockClose(com.vibetoon.domain.project.SaveRecovery.Cause.RECOVERY, done)"))
        assertTrue(screen.contains("SaveRecoveryDialog(vm)"))
        val dialog = body(screen, "private fun SaveRecoveryDialog(vm: MainViewModel)")
        for (call in listOf("vm::retryClose", "vm.exportProjectBackup(uri, ctx)", "vm::discardAndClose", "vm::dismissCloseBlocked")) assertTrue(call, dialog.contains(call))
    }

    @Test fun backupDoesNotSilentlyReturn() {
        val backup = body(vm, "fun exportProjectBackup(uri: Uri, ctx: android.content.Context)")
        assertFalse(backup.contains("if (!saveNow()) return@launch"))
        assertTrue(backup.contains("SaveRecovery.backupNote("))
        assertTrue(backup.contains("DocumentOut.discard"))
        assertTrue(body(app, "fun exportBackup(id: String, uri: android.net.Uri)").contains("DocumentOut.discard"))
    }

    @Test fun repositoryLeavesNoHalfCopies() {
        assertTrue(body(repo, "private fun writeJson(id: String, text: String)").contains("SafeFiles.writeAtomically"))
        val imp = body(repo, "fun importProject(")
        assertTrue(imp.contains("SafeFiles.moveDir(root, target)"))
        assertFalse(imp.contains("root.copyRecursively(target, overwrite = false)"))
        assertTrue(imp.contains("catch (e: StackOverflowError)"))
    }

    @Test fun settingsImportIsSizeCapped() {
        assertTrue(settings.contains("SafeFiles.readCapped(it, com.vibetoon.domain.settings.SettingsBackup.MAX_BYTES)"))
        assertTrue(settings.contains("DocumentOut.discard(ctx.contentResolver, uri)"))
    }

    @Test fun savedProjectErrorBannerClearsOnNextSuccess() {
        assertTrue(vm.contains("it == paintSaveError || it == projectSaveError"))
    }
}
