package com.vibetoon

import com.vibetoon.domain.project.CellSync
import com.vibetoon.domain.project.FrameCell
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.5.6 (Realme RMX3085, Android 13): рисунки покадрового слоя не видны на холсте (рамка, калька и миниатюры - есть).
 * Запись рисунка в существующую текстуру слоя на этом драйвере молча не доходит до GPU; первые записи теперь сверяются
 * чтением текселей (UploadVerifyPolicy, нативный тест UploadVerifyPolicyTest), неверный путь выключается, рисунок сразу
 * загружается новой текстурой. Плюс: устаревший билет подмены больше не теряет смену кадра (CellSync.retryAfterStale).
 */
class Release056CanvasTest {
    private fun file(rel: String): File = listOf(File(rel), File("app/$rel")).first { it.exists() }
    private fun text(rel: String) = file(rel).readText()
    private fun doc(path: String) = listOf(File(path), File("../$path")).first { it.exists() }.readText()

    // ---- чистая логика повтора подмены

    @Test fun staleTicketRetriesWhenFrameMovedOn() {
        assertTrue(CellSync.retryAfterStale(stale = true, started = 1, now = 2, sameProject = true, background = false))
        assertTrue(CellSync.retryAfterStale(stale = true, started = 2, now = 0, sameProject = true, background = false))
    }

    @Test fun noRetryOnSameFrameOtherProjectBackgroundOrFreshTicket() {
        // тот же кадр: текстуру заменил более новый владелец (проверенная замена) - не перетираем его
        assertFalse(CellSync.retryAfterStale(stale = true, started = 2, now = 2, sameProject = true, background = false))
        assertFalse(CellSync.retryAfterStale(stale = true, started = 1, now = 2, sameProject = false, background = false))
        assertFalse(CellSync.retryAfterStale(stale = true, started = 1, now = 2, sameProject = true, background = true))
        // билет не устарел - сверка идёт прежним путём (needsResync), без второй подмены
        assertFalse(CellSync.retryAfterStale(stale = false, started = 1, now = 2, sameProject = true, background = false))
    }

    @Test fun existingResyncUnchanged() {
        val cells = listOf(FrameCell(0, "a"), FrameCell(1, "b"), FrameCell(2, "c"))
        assertFalse(CellSync.needsResync(cells, 1, "layer.png", "a", "b"))
        assertTrue(CellSync.needsResync(cells, 2, "layer.png", "a", "b"))
        assertEquals(true, CellSync.patchAllowed("b", "b", swapping = false))
    }

    // ---- проводка: рендерер

    @Test fun reuseWriteIsVerifiedAndFallsBackToNewTexture() {
        val r = text("src/main/cpp/render/Renderer.cpp")
        assertTrue(r.contains("if (uploadverify::reuseAllowed(uploadVerify_) &&"))
        assertTrue(r.contains("if (written && uploadverify::shouldVerify(uploadVerify_)) {"))
        assertTrue(r.contains("const int verdict = verifyUpload(t.id, up);"))
        assertTrue(r.contains("uploadVerify_ = uploadverify::after(uploadVerify_, verdict == 1, viaPbo);"))
        assertTrue(r.contains("if (uploadVerify_.pboOff) uploadPboBroken_ = true;"))
        // ошибка записи: тот же рисунок идёт дальше по пути новой текстуры (makeTexture), а не теряется
        val reuse = r.indexOf("if (written) {")
        val make = r.indexOf("if (!makeTexture(up, bytes, t)) continue;")
        assertTrue(reuse in 1 until make)
        assertTrue(r.substring(reuse, make).contains("continue;   // буфер вернётся в пул в начале цикла"))
        // альфа (рамка выделения) меняется только после удачной записи
        assertTrue(r.indexOf("t.alpha.swap(up.alpha);", reuse) in reuse until make)
    }

    @Test fun verifyReadsBackThroughOwnFboAndRestoresState() {
        val r = text("src/main/cpp/render/Renderer.cpp")
        val i = r.indexOf("int Renderer::verifyUpload(GLuint tex, const PendingUpload& up) {")
        assertTrue(i > 0)
        val v = r.substring(i, r.indexOf("void Renderer::uploadPending() {", i))
        assertTrue(v.contains("uploadverify::pickSamples(up.rgba.data(), up.width, up.height)"))
        assertTrue(v.contains("glBindFramebuffer(GL_READ_FRAMEBUFFER, verifyFbo_)"))
        assertTrue(v.contains("glFramebufferTexture2D(GL_READ_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, tex, level)"))
        assertTrue(v.contains("glBindFramebuffer(GL_READ_FRAMEBUFFER, static_cast<GLuint>(prevRead))"))
        assertTrue(v.contains("glBindBuffer(GL_PIXEL_PACK_BUFFER, static_cast<GLuint>(prevPack))"))
        assertTrue(v.contains("glPixelStorei(GL_PACK_ALIGNMENT, prevAlign)"))
        assertTrue(v.contains("if (!checkGl(\"upload check\")) return -1;"))
    }

    @Test fun verifyStateLivesPerContext() {
        val r = text("src/main/cpp/render/Renderer.cpp")
        assertTrue(r.contains("verifyFbo_ = 0; uploadPbo_[0] = uploadPbo_[1] = 0; uploadPboBroken_ = false;"))
        // дополнение 0.5.6: новый контекст начинает с состояния по GL_RENDERER (Mali - сразу новые текстуры)
        assertTrue(r.contains("uploadVerify_ = uploadverify::initial(reinterpret_cast<const char*>(glGetString(GL_RENDERER)));"))
        assertTrue(r.contains("if (verifyFbo_) glDeleteFramebuffers(1, &verifyFbo_);"))
        val h = text("src/main/cpp/render/Renderer.h")
        assertTrue(h.contains("#include \"render/UploadVerifyPolicy.h\""))
        assertTrue(h.contains("uploadverify::State uploadVerify_;"))
        // новый GL-контекст - новый рендерер (проверка начинается заново)
        val view = text("src/main/java/com/vibetoon/render/VtGLSurfaceView.kt")
        assertTrue(view.contains("handle = RenderNative.create()"))
    }

    @Test fun policyConstantsStayConservative() {
        val p = text("src/main/cpp/render/UploadVerifyPolicy.h")
        assertTrue(p.contains("constexpr int kChecksPerPath = 6;"))
        assertTrue(p.contains("constexpr int kMaxSamples = 6;"))
        assertTrue(p.contains("constexpr int kMipUniform = 12;"))
    }

    @Test fun ciRunsNativePolicyTestIn64And32Bit() {
        val ci = text("../.github/workflows/android-build.yml")
        assertTrue(ci.contains("app/src/test/cpp/UploadVerifyPolicyTest.cpp -o /tmp/vibetoon-upload-verify-test"))
        // 32-битный прогон (в середине списка: конец списка проверяет Release040PlaybackTest)
        assertTrue(ci.contains("MeshPackPolicyTest UploadVerifyPolicyTest CropPolicyTest"))
        assertTrue(file("src/test/cpp/UploadVerifyPolicyTest.cpp").exists())
    }

    // ---- проводка: подмена рисунка кадра

    @Test fun updateCellsRetriesAfterStaleTicket() {
        val m = text("src/main/java/com/vibetoon/ui/MainViewModel.kt")
        val i = m.indexOf("private fun updateCells(f: Int) {")
        assertTrue(i > 0)
        val u = m.substring(i, m.indexOf("private suspend fun awaitCellTexture(", i))
        assertTrue(u.contains("if (!up.uploaded) { staleTicket = true; return@launch }"))
        val fin = u.indexOf("} finally {")
        val retry = u.indexOf("CellSync.retryAfterStale(staleTicket, f, _frame.value, projectId == pid, appBackground)")
        assertTrue(retry > fin && fin > 0)
        // повтор - после освобождения слоя (иначе вызов пропустился бы из-за cellBusy)
        assertTrue(u.indexOf("cellBusy -= m.id", fin) in fin until retry)
    }

    @Test fun docsDescribeFix() {
        assertTrue(doc("docs/CHANGELOG_RU.md").contains("RMX3085"))
        assertTrue(doc("docs/SPRINT_SETTINGS_RU.md").contains("UploadVerifyPolicy"))
        assertTrue(doc("docs/testing/TESTING_GUIDE_RU.md").contains("## 105."))
    }
}
