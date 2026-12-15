package com.vibetoon

import com.vibetoon.domain.anim.DeformLimit
import com.vibetoon.domain.anim.Mesh
import com.vibetoon.domain.anim.PadPins
import com.vibetoon.domain.export.ExportTextures
import com.vibetoon.domain.project.MediaItem
import com.vibetoon.domain.project.MediaKind
import com.vibetoon.domain.project.BackupMath
import com.vibetoon.domain.raster.LayerCanvasCover
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.8.24: итоговая проверка перед публикацией (без новых функций). Экспорт и холст считают сцену одинаково: формы и
 * трансформации 2D-контроллеров, пины, ступенчатый кадр; слои за краем холста; маски; GL-программы после потери
 * контекста; .tsproj. Закрепляет то, что проверено чтением кода, чтобы следующие правки не разошлись.
 */
class Release0824Test {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private val vm by lazy { file("src/main/java/com/vibetoon/ui/MainViewModel.kt").readText() }
    private val paint by lazy { file("src/main/cpp/render/Paint.cpp").readText() }
    private val renderer by lazy { file("src/main/cpp/render/Renderer.cpp").readText() }

    private fun exportBlock(): String {
        val a = vm.indexOf("private fun buildSceneAt(")
        assertTrue(a > 0)
        return vm.substring(a, vm.indexOf("deformCache = exportDeformCache", a))
    }

    // ---------------------------------------------------------------- экспорт = холст

    @Test fun exportPadTransformsUseSteppedFrameLikeCanvas() {
        val e = exportBlock()
        // трансформации ключей контроллеров - на ступенчатом кадре qf (как padXfNow(id, ..., fr) на холсте)
        assertTrue(e.contains("PadXf.withPads(tt, padsExp, baseCopy, id, qf.toFloat())"))
        assertTrue(vm.contains("val fr = qf ?: _frame.value"))
        assertTrue(vm.contains("val t = padXfNow(id, fxOf(id, fr)"))
        // формы сетки - на кадре деформации (TimeQuant.deformFrame), как fullMeshOffsets на холсте
        assertTrue(e.contains("val mf = com.vibetoon.domain.anim.TimeQuant.deformFrame(lid, pf, tqExp)"))
        assertTrue(e.contains("ParamPadRig.sumOf(padsExp, lid, m.count, mf.toFloat())"))
    }

    @Test fun exportComposesPinsThenShapesLikeCanvas() {
        val e = exportBlock()
        assertTrue(e.contains("PadPins.compose(m, v, dExp, ps, PuppetMath.offsets(lid, ps.size, mf, baseCopy, anim, true)"))
        // Бета выключена - экспорт без контроллеров (как в 0.8.7)
        assertTrue(e.contains("val padsExp = if (_padBeta.value) _pads.value else emptyList()"))
        assertTrue(e.contains("val padXfExp = _padBeta.value"))
    }

    @Test fun composeIsPinsPlusShapeAndIgnoresBrokenShape() {
        val mesh = Mesh(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f), intArrayOf(0, 1, 2))
        val own = floatArrayOf(0.1f, 0f, 0f, 0.2f, 0f, 0f)
        // без пинов: V = own + ΔV
        val d = floatArrayOf(0.05f, 0.05f, 0f, 0f, -0.1f, 0f)
        assertArrayEquals(floatArrayOf(0.15f, 0.05f, 0f, 0.2f, -0.1f, 0f), PadPins.compose(mesh, own, d, emptyList(), FloatArray(0), 100f, 100f), 1e-6f)
        // форма другой длины (сетку перестроили) - только свои смещения, тот же массив
        assertSame(own, PadPins.compose(mesh, own, FloatArray(4), emptyList(), FloatArray(0), 100f, 100f))
        assertSame(own, PadPins.compose(mesh, own, null, emptyList(), FloatArray(0), 100f, 100f))
        // нечисловая форма вершины не рисует артефакт - вершина остаётся на своём месте
        val bad = floatArrayOf(Float.NaN, 0f, 0f, Float.POSITIVE_INFINITY, 0f, 0f)
        val out = PadPins.compose(mesh, own, bad, emptyList(), FloatArray(0), 100f, 100f)
        assertEquals(0.1f, out[0], 0f); assertEquals(0.2f, out[3], 0f)
    }

    @Test fun renderLimitKeepsThinLayersFreeAndKillsNaN() {
        // губа 510x18: предел на сцене одинаков в пикселях по обеим осям (не упирается в рамку выделения)
        val asp = 510f / 18f
        assertEquals(DeformLimit.fracU(asp) * 510f, DeformLimit.fracV(asp) * 18f, 0.5f)
        assertEquals(0f, DeformLimit.clamp(Float.NaN, 18f, 510f), 0f)
    }

    // ---------------------------------------------------------------- слои за краем холста

    @Test fun deformedOrCroppedLayersNeverGrow() {
        // сетка, пины, деформеры: UV сетки привязаны к размеру текстуры - такие слои не расширяются за край
        val m = MediaItem(100001, MediaKind.IMAGE, "ink", "assets/ink.png", 100, 50, 0f, 0f, 100f, 50f)
        assertEquals(LayerCanvasCover.Reason.DEFORMED, LayerCanvasCover.rejection(m, true, false))
        assertEquals(LayerCanvasCover.Reason.CROPPED, LayerCanvasCover.rejection(m, false, true))
        assertNull(LayerCanvasCover.rejection(m, false, false))
        assertTrue(vm.contains("val deformed = id in warpLayers || id in meshLayers || id in perspLayers || id in pinLayers || denseWarps.containsKey(id) || layerDeforms(id)"))
    }

    @Test fun cycleCellsSharingFilesGrowOnce() {
        // «Зациклить» повторяет те же файлы рисунков: расширение готовит каждый файл один раз, ссылки остаются общими
        assertTrue(vm.contains("val files = (m.cells.map { it.file } + m.file).distinct()"))
        assertTrue(vm.contains("LayerCanvasCover.renamedCells(m.cells, names)"))
        // опорные точки слоя и предков не сдвигаются: ключи, контроллеры и маски остаются на месте
        assertTrue(vm.contains("val nextPivots = growPivots(m.id)"))
    }

    // ---------------------------------------------------------------- кадры экспорта

    @Test fun exportFrameKeepsItsOwnDrawingAfterRestart() {
        val uploaded = ArrayList<Pair<Int, String>>()
        val tx = ExportTextures<String>({ id, b, _ -> uploaded += id to b; true }, {})
        val a = tx.batch(listOf(tx.plan(1, "cell:a", 0L) { "A" }))
        val b = tx.batch(listOf(tx.plan(1, "cell:a", 0L) { "A" }))   // тот же рисунок - не декодируется заново
        assertEquals(1, tx.commit(a)); assertEquals(0, tx.commit(b))
        assertEquals(0, tx.commit(a))                                  // повтор применённого кадра - ничего
        val c = tx.batch(listOf(tx.plan(1, "cell:b", 0L) { "B" }))
        tx.discard(c)                                                  // кадр отменён: картинка освобождена, не загружена
        assertEquals("cell:a", tx.committedKey(1))
        assertEquals(listOf(1 to "A"), uploaded)
    }

    // ---------------------------------------------------------------- GL после потери контекста

    @Test fun lazyGlProgramsResetWithContext() {
        // «Обводка» и маска выделения строятся лениво: freeClip сбрасывает их id и в initGL (контекст потерян),
        // и в release (удаляет) - иначе после сворачивания приложения кисть рисовала бы чужой программой
        val fc = paint.substring(paint.indexOf("void Renderer::freeClip(bool deleteGl)")).let { it.substring(0, it.indexOf("\n}\n")) }
        assertTrue(fc.contains("if (progOutline_) glDeleteProgram(progOutline_);"))
        assertTrue(fc.contains("progOutline_ = 0;"))
        assertTrue(fc.contains("clipTex_ = progClip_ = 0;"))
        assertTrue(renderer.contains("freeClip(false);"))
        assertTrue(renderer.contains("freeClip(true);"))
        assertTrue(renderer.contains("progDab_ = dabVao_ = dabVbo_ = dabLinkVao_ ="))
        assertTrue(renderer.contains("for (GLuint& gt : grainTex_) gt = 0;"))
    }

    @Test fun gradientProgramIsNotLeaked() {
        val g = paint.indexOf("const GLuint program = buildProgram(kGradientVert, kGradientFrag);")
        assertTrue(g > 0)
        assertTrue(paint.indexOf("glDeleteProgram(program);", g) in g..(g + 3000))
    }

    // ---------------------------------------------------------------- .tsproj

    @Test fun projectArchiveSkipsExportsAndTemp() {
        assertTrue(BackupMath.included("project.json"))
        assertTrue(BackupMath.included("assets/cell_12.png"))
        assertTrue(!BackupMath.included("exports/film.mp4"))
        assertTrue(!BackupMath.included("assets/x.tmp"))
        assertTrue(!BackupMath.included("assets/voice.wave"))
    }

    @Test fun versionIs0824() {
        val g = file("build.gradle.kts").readText()
        assertTrue(Regex("versionCode\\s*=\\s*(\\d+)").find(g)!!.groupValues[1].toInt() >= 104)
        assertTrue(Regex("versionName\\s*=\\s*\"0\\.8\\.(\\d+)\"").find(g)!!.groupValues[1].toInt() >= 24)
    }
}
