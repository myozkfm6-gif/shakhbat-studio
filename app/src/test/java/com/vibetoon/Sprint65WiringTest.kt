package com.vibetoon

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Спринт 65: проводка исправлений связки Kotlin ↔ C++ / OpenGL ES 3.0 (текстом исходников). Поведение проверяют
 * Sprint65Test (Kotlin) и нативные тесты PackPolicyTest / UploadQueueTest (g++ в CI).
 */
class Sprint65WiringTest {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun text(path: String) = file(path).readText()
    private val vm by lazy { text("src/main/java/com/vibetoon/ui/MainViewModel.kt") }
    private val view by lazy { text("src/main/java/com/vibetoon/render/VtGLSurfaceView.kt") }
    private val renderer by lazy { text("src/main/cpp/render/Renderer.cpp") }
    private val paint by lazy { text("src/main/cpp/render/Paint.cpp") }
    private val bridge by lazy { text("src/main/cpp/jni/RenderBridge.cpp") }

    private fun body(src: String, start: String, end: String = "\n    }\n"): String {
        val i = src.indexOf(start)
        assertTrue("нет: $start", i >= 0)
        val s = src.substring(i)
        return s.substring(0, s.indexOf(end).let { if (it < 0) s.length else it })
    }

    @Test fun nativeReadsFailInsteadOfReturningZeros() {
        val r = body(renderer, "bool Renderer::readLayerPixels(", "\n}\n")
        assertTrue(r.contains("ok = checkGl(\"readLayerPixels\")"))
        assertTrue(r.contains("catch (const std::bad_alloc&)"))
        assertTrue(body(renderer, "void Renderer::clearTextures()", "\n}\n").contains("dropPaintWork();"))
        assertTrue(body(renderer, "void Renderer::release()", "\n}\n").contains("dropPaintWork();"))
        assertTrue(body(renderer, "int Renderer::replaceTextureChecked(", "\n}\n").contains("if (paintActive_ && paintLayer_ == layerId) return -3;"))
        val async = body(paint, "bool Renderer::paintEndAsync(", "\n}\n")
        assertTrue("поставленное чтение = true", async.trimEnd().endsWith("return true;"))
        assertTrue(body(paint, "bool Renderer::paintRestore(", "\n}\n").contains("pack::rectInside(x, y, w, h, tex.w, tex.h)"))
        assertTrue(body(paint, "bool Renderer::paintEnd(", "\n}\n").contains("pack::rectInside(x, y, w, h, tex.w, tex.h)"))
    }

    @Test fun jniPacksApplyWholePrefixInsteadOfKeepingStaleState() {
        for (f in listOf("RenderNative_setWarps", "RenderNative_setPerspectives", "RenderNative_setTurbulence", "RenderNative_setScene"))
            assertTrue(f, body(bridge, f, "\n}\n").contains("vt::pack::fixedPrefix("))
        val fx = body(bridge, "RenderNative_setEffects", "\n}\n")
        assertTrue(fx.contains("vt::pack::effectPrefix(c, declared, env->GetArrayLength(data))"))
        assertFalse("старый подсчёт с отрицательными счётчиками", fx.contains("need += 10LL * c[k]"))
        assertTrue(body(bridge, "RenderNative_paintRestore", "\n}\n").contains("vt::pack::rgbaBytes(w, hh)"))
        assertTrue(bridge.contains("Java_com_vibetoon_nativebridge_RenderNative_uploadPendingFor"))
        assertTrue(text("src/main/java/com/vibetoon/nativebridge/RenderNative.kt").contains("external fun uploadPendingFor(layerId: Int): Boolean"))
        assertTrue(text("../.github/workflows/android-build.yml").contains("app/src/test/cpp/PackPolicyTest.cpp"))
    }

    @Test fun strokeRepliesArePairedAndCommittedInOrder() {
        assertFalse("свой цикл опроса на штрих", view.contains("private fun pollPaint("))
        assertTrue(view.contains("com.vibetoon.domain.paint.ReadbackFifo<ByteArray>()"))
        val soft = body(view, "fun paintEndSoft(")
        assertTrue(soft.contains("paintReads.enqueueAsync(callback)") && soft.contains("paintReady(callback, vtRenderer.paintEnd(true))"))
        assertTrue(body(view, "private fun pumpPaintReads()").contains("paintReads.deliver(r).forEach { it() }"))
        assertTrue("смена проекта отвечает прежним получателям", body(view, "    fun clearTextures() {\n        queueEvent").contains("paintReads.abandon()"))
        assertTrue(body(view, "suspend fun clearTexturesAndWait()").contains("paintReads.abandon()"))
        assertTrue("сторож билета", body(vm, "private fun reservePaintEntry()").contains("paintOrder.expire(ticket)"))
        val d = body(vm, "private fun deliverPaint(")
        assertTrue(d.contains("finishPaintEntry(ticket, null)") && d.contains("finishPaintEntry(ticket, op)"))
        assertFalse(d.contains("commitPaintOp(op)"))
        assertTrue(body(vm, "private fun commitRaster(").contains("finishPaintEntry(reservePaintEntry(), op)"))
        assertTrue(body(vm, "private fun clearHistory()").contains("repeat(paintOrder.reset()) { pendingEntryEnd() }"))
        val up = body(vm, "private fun paintUpCore()")
        assertTrue(up.indexOf("markStrokeDirty(layer)") in 0 until up.indexOf("endView.paintEndSoft(layer)"))
    }

    @Test fun frameDrawingCountsAsShownOnlyAfterUpload() {
        val u = body(vm, "private fun updateCells(")
        val wait = u.indexOf("awaitCellTexture(m.id, cellW, cellH)")
        assertTrue(wait in 0 until u.indexOf("if (plain) cellShown.remove(m.id) else cellShown[m.id] = actFile"))
        assertTrue(u.contains("CellUploadCheck.Verdict.REJECTED"))
        assertTrue(body(vm, "private suspend fun awaitCellTexture(").contains("view.textureAfterUploads(id)"))
        assertTrue(body(view, "fun textureAfterUploads(").contains("RenderNative.uploadPendingFor(layerId)"))
        assertTrue(view.contains("ScenePack.problems(s, deep = false)"))
        val t = text("src/main/java/com/vibetoon/data/TextRenderer.kt")
        assertTrue(t.contains("TextSizing.size(sizePx, MIN_SIZE, MAX_SIZE)") && t.contains("TextSizing.bitmap(totalW, totalH, MAX_SIDE)"))
    }
}
