package com.vibetoon

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Спринт 66: проводка исправлений (текстом исходников). Поведение проверяют Sprint66Test (Kotlin: FrameRipple,
 * StrokeCurve/DabStroker, ImageBatchImport, PaintOp.fitsTexture, DeviceSupport) и нативный UploadQueueTest (popExcept).
 */
class Sprint66WiringTest {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun text(path: String) = file(path).readText()
    private val vm by lazy { text("src/main/java/com/vibetoon/ui/MainViewModel.kt") }
    private val renderer by lazy { text("src/main/cpp/render/Renderer.cpp") }
    private val paint by lazy { text("src/main/cpp/render/Paint.cpp") }

    private fun body(src: String, start: String, end: String = "\n    }\n"): String {
        val i = src.indexOf(start)
        assertTrue("нет: $start", i >= 0)
        val s = src.substring(i)
        return s.substring(0, s.indexOf(end).let { if (it < 0) s.length else it })
    }

    /** Белая полоса после Undo: рисунок кадра не подменяется посреди штриха его слоя. */
    @Test fun cellUploadWaitsForActiveStroke() {
        val up = body(renderer, "void Renderer::uploadPending()", "\n}\n")
        assertTrue(up.contains("uploadQueue::popExcept(up, paintActive_ ? paintLayer_ : uploadQueue::kNoSkip)"))
        assertFalse("прежний pop без исключения слоя штриха", up.contains("uploadQueue::pop(up)"))
        val down = body(vm, "private fun paintDownCore(", "\n    }\n")
        assertTrue("штрих не начинается во время подмены рисунка", down.contains("if (id in cellBusy) {"))
        val smudge = body(vm, "private fun pxSmudgeDown(", "\n    }\n")
        assertTrue(smudge.contains("if (id in cellBusy)"))
    }

    @Test fun restoreDuringStrokeUpdatesBackupAndBakeResetsCrop() {
        val restore = body(paint, "bool Renderer::paintRestore(", "\n}\n")
        assertTrue(restore.contains("glBindTexture(GL_TEXTURE_2D, backupTex_)"))
        val bake = body(paint, "void Renderer::paintBake(", "\n}\n")
        assertTrue(bake.contains("glUniform4f(uTexCrop_, 0.f, 0.f, 0.f, 0.f)"))
        assertTrue(bake.contains("glUniform1f(uTexLod_, 0.f)"))
    }

    @Test fun undoPatchChecksTextureSize() {
        val apply = body(vm, "private fun applyPaint(", "\n    }\n")
        assertTrue(apply.contains("op.fitsTexture(sz[0], sz[1])"))
        assertTrue("отказ GL не считается успехом", apply.contains("if (ok == false)"))
    }

    @Test fun interpolationAndMultiImportWired() {
        assertTrue(vm.contains("st.curve = curve"))
        assertTrue("зеркала симметрии - той же кривой", vm.contains("DabStroker(params).also { it.curve = curve; prepStroker(it) }"))
        assertTrue(vm.contains("fun importImages(uris: List<Uri>, asSymbol: Boolean)"))
        val screen = text("src/main/java/com/vibetoon/ui/MainScreen.kt")
        assertTrue(screen.contains("vm.importImages(uris, importSettings?.importImagesAsSymbols == true)"))
        val theme = text("src/main/java/com/vibetoon/ui/theme/AppTheme.kt")
        assertTrue("ключ попадает в Manual Backup", theme.contains("init { if (!p.contains(com.vibetoon.domain.paint.StrokeCurve.PREF)) saveStylus() }"))
    }

    @Test fun oldDeviceRequirementsDeclared() {
        val manifest = text("src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("android:glEsVersion=\"0x00030000\""))
        val gradle = text("build.gradle.kts")
        assertTrue(gradle.contains("\"armeabi-v7a\""))
        assertTrue(gradle.contains("minSdk = 26"))
        val psd = text("src/main/cpp/psd/AndroidFile.cpp")
        assertTrue("32-битный off_t не обрезает смещение PSD", psd.contains("::pread64("))
    }
}
