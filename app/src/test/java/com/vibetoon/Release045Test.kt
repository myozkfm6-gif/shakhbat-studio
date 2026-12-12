package com.vibetoon

import com.vibetoon.domain.paint.BrushBlend
import com.vibetoon.domain.paint.BrushExchange
import com.vibetoon.domain.paint.BrushExtras
import com.vibetoon.domain.paint.BrushPackage
import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.paint.BrushPreset
import com.vibetoon.domain.paint.BrushPresets
import com.vibetoon.domain.paint.BrushQr
import com.vibetoon.domain.paint.BrushShape
import com.vibetoon.domain.paint.BrushStudio
import com.vibetoon.domain.paint.BrushTexture
import com.vibetoon.domain.paint.BrushType
import com.vibetoon.domain.paint.DabBatch
import com.vibetoon.domain.paint.DabRotation
import com.vibetoon.domain.paint.DabStroker
import com.vibetoon.domain.paint.GradientGeometry
import com.vibetoon.domain.paint.PatternMode
import com.vibetoon.domain.paint.StrokeMode
import com.vibetoon.domain.paint.StudioDraft
import com.vibetoon.domain.tutorial.CoachMenuTargets
import com.vibetoon.domain.ui.CleanLayersSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.4.5: свои кисти не теряют настройки (черновик конструктора, автосохранение, превью меню), радиальный и стирающий
 * градиент в пределах выделения, переименование слоя долгим нажатием, пакетная отправка штампов пера.
 */
class Release045Test {
    private fun root(): File = listOf(File("src/main/java/com/vibetoon"), File("app/src/main/java/com/vibetoon")).first { it.isDirectory }
    private fun kt(path: String) = File(root(), path).readText()
    private fun cpp(path: String) = File(root().parentFile.parentFile.parentFile, "cpp/$path").readText()
    private fun body(src: String, head: String): String {
        val i = src.indexOf(head)
        assertTrue("нет $head", i >= 0)
        var depth = 0
        var j = src.indexOf('{', i)
        while (j < src.length) {
            when (src[j]) { '{' -> depth++; '}' -> { depth--; if (depth == 0) return src.substring(i, j + 1) } }
            j++
        }
        return src.substring(i)
    }
    private val vm by lazy { kt("ui/MainViewModel.kt") }
    private val studio by lazy { kt("ui/shell/BrushStudioDialog.kt") }

    private fun tex(seed: Int, side: Int) = BrushTexture(side, side, ByteArray(side * side) { ((it * 37 + seed * 101) and 0xFF).toByte() })

    /** Штриховка как на скриншоте тестировщицы: разброс поперёк 181 %, кончик-текстура, узор, динамика, сужения. */
    private fun hatch(tip: String?, pattern: String?) = BrushParams(
        size = 38f, spacing = 0.35f, minSizePercent = 0.4f, flow = 0.8f, opacity = 0.9f, hardness = 0.6f,
        shape = BrushShape.SQUARE, roundness = 0.5f, curve = 1, rotation = DabRotation.TRAJECTORY, taperPx = 12f, presetId = "user_7",
        ext = BrushExtras(
            startThickness = 0.3f, endThickness = 0.2f, startOpacity = 0.5f, endOpacity = 0.4f, startLengthPx = 60f, endLengthPx = 80f,
            forcedTaper = true, blur = 0.25f, tipId = tip, tipStrength = 0.7f, initialAngleDeg = 45f, rotationFollow = 0.6f,
            shapeSmoothing = 0.4f, jitterVertical = 1.81f, jitterVerticalLimit = true, jitterSize = 0.3f, jitterOpacity = 0.2f,
            jitterSpacing = 0.15f, jitterAngle = 0.5f, jitterHue = 0.1f, jitterSaturation = 0.2f, jitterBrightness = 0.3f,
            type = BrushType.DUAL, patternId = pattern, patternMode = PatternMode.DAB, patternStrength = 0.6f, patternLower = 0.1f,
            patternScale = 2.5f, patternAngleDeg = -30f, patternOffsetX = 12f, patternOffsetY = -8f, patternSmoothing = 0.5f,
            speedSize = 150, speedOpacity = 60, speedBlur = 0.2f, pressureOpacity = 0.5f, pressureBlur = 0.3f, pressureGamma = 1.6f,
            minSizePx = 4f, maxSizePx = 300f, blend = BrushBlend.SCREEN
        )
    )

    private fun same(what: String, a: BrushParams, b: BrushParams) {
        val x = StudioDraft.normalized(a).toString().split(", "); val y = StudioDraft.normalized(b).toString().split(", ")
        assertEquals(what + ": " + x.zip(y).filter { it.first != it.second }, StudioDraft.normalized(a), StudioDraft.normalized(b))
    }

    // ---------------------------------------------------------------- 1. свои кисти

    @Test fun studioOpensOnTheActiveBrushNotTheFirstOwn() {
        val own = listOf(BrushPreset("user_1", "Своя кисть 1", BrushParams(size = 5f, presetId = "user_1")),
            BrushPreset("user_2", "Штриховка", hatch(null, null).copy(presetId = "user_2")))
        val s = StudioDraft.initial(own[1].params.copy(color = 0xFFFF0000.toInt()), own)
        assertEquals("user_2", s.draft.id)
        assertFalse(StudioDraft.dirty(s.draft, s.base))
        // встроенная кисть - несохранённая копия с её настройками и именем «Своя кисть N»
        val pencil = BrushPresets.brushes.first().params
        val c = StudioDraft.initial(pencil, own)
        assertTrue(StudioDraft.isUnsaved(c.draft))
        assertEquals("Своя кисть 3", c.draft.title)
        same("копия встроенной", pencil, c.draft.params)
        assertFalse("нетронутая копия не сохраняется сама", StudioDraft.dirty(c.draft, c.base))
    }

    @Test fun eraserDoesNotOpenAsBrushWithTheSameId() {
        val own = listOf(BrushPreset("user_1", "Своя кисть 1", BrushParams(presetId = "user_1")))
        val s = StudioDraft.initial(BrushParams(mode = StrokeMode.ERASE, presetId = "user_1"), own)
        assertTrue(StudioDraft.isUnsaved(s.draft))
        assertEquals("Свой ластик 1", s.draft.title)
    }

    @Test fun anyEditOrRenameIsDirtyButColorIsNot() {
        val base = BrushPreset("user_3", "Штрих", hatch(null, null))
        assertFalse(StudioDraft.dirty(base, base))
        assertFalse(StudioDraft.dirty(base.copy(params = base.params.copy(color = 0xFF00FF00.toInt())), base))
        assertTrue(StudioDraft.dirty(base.copy(title = "Штрих 2"), base))
        assertTrue(StudioDraft.dirty(base.copy(params = base.params.copy(ext = base.params.ext.copy(jitterVertical = 0.5f))), base))
        assertTrue(StudioDraft.dirty(base.copy(params = base.params.copy(spacing = 0.5f)), base))
        assertTrue("другая кисть в списке - новый черновик", StudioDraft.dirty(base.copy(id = "user_4"), base))
        assertFalse(StudioDraft.dirty(null, base))
    }

    @Test fun savingAnUnsavedCopyKeepsEverySettingAndTextures() {
        val tip = tex(1, 24); val pat = tex(2, 32)
        val draft = BrushPreset(BrushExchange.ID_PREFIX, "Штриховка", hatch(tip.id, pat.id))
        val r = BrushStudio.save(emptyList(), emptyMap(), draft, mapOf(tip.id to tip, pat.id to pat))
        assertNull(r.error)
        val id = r.selected!!
        assertTrue(id.startsWith(BrushExchange.ID_PREFIX) && id != BrushExchange.ID_PREFIX)
        val saved = r.list.single()
        assertEquals(id, saved.params.presetId)
        same("сохранение", draft.params, saved.params)
        assertEquals(setOf(tip.id, pat.id), r.textures.keys)
        // повторное сохранение той же кисти - тот же id, без дубликата
        val r2 = BrushStudio.save(r.list, r.textures, saved.copy(params = saved.params.copy(size = 50f)), emptyMap())
        assertEquals(id, r2.selected); assertEquals(1, r2.list.size); assertEquals(50f, r2.list.single().params.size)
    }

    @Test fun everyParameterSurvivesLocalListVtbrushAndQr() {
        val tip = tex(3, 16); val pat = tex(4, 16)
        val p = BrushPreset("user_7", "Штриховка", hatch(tip.id, pat.id))
        val textures = mapOf(tip.id to tip, pat.id to pat)
        // локальный список (настройки приложения) - JSON v2
        val local = BrushExchange.decodeFull(BrushExchange.encode(listOf(p), textures))
        assertTrue(local.ok)
        same("JSON", p.params, local.items.single().params)
        assertEquals(textures.keys, local.textures.keys)
        // пакет .vtbrush
        val pkg = BrushPackage.read(BrushPackage.export(listOf(p), textures))
        assertTrue(pkg.ok)
        same(".vtbrush", p.params, pkg.items.single().params)
        // QR (числа короче, но в пределах шага ползунков)
        val enc = BrushQr.encode(p, textures)
        assertNotNull(enc)
        val q = BrushQr.decode(enc!!.text, emptySet(), emptyMap())
        assertTrue(q.ok)
        val a = StudioDraft.normalized(p.params); val b = StudioDraft.normalized(q.result!!.items.single().params)
        assertEquals(a.ext.jitterVertical, b.ext.jitterVertical, 0.01f)
        assertEquals(a.ext.jitterVerticalLimit, b.ext.jitterVerticalLimit)
        assertEquals(a.ext.type, b.ext.type); assertEquals(a.ext.patternMode, b.ext.patternMode); assertEquals(a.ext.blend, b.ext.blend)
        assertEquals(a.ext.tipId, b.ext.tipId); assertEquals(a.ext.patternId, b.ext.patternId)
        assertEquals(a.ext.speedSize, b.ext.speedSize); assertEquals(a.rotation, b.rotation); assertEquals(a.shape, b.shape)
        assertEquals(a.spacing, b.spacing, 0.01f); assertEquals(a.size, b.size, 0.5f)
        assertEquals(a.ext.patternScale, b.ext.patternScale, 0.01f); assertEquals(a.ext.pressureGamma, b.ext.pressureGamma, 0.01f)
    }

    @Test fun everyBuiltInBrushCanBeEditedAndSavedWithoutResets() {
        var list = emptyList<BrushPreset>()
        for (preset in BrushPresets.all().take(BrushExchange.MAX_BRUSHES)) {
            val s = StudioDraft.initial(preset.params, list)
            val edited = s.draft.copy(params = s.draft.params.copy(ext = s.draft.params.ext.copy(jitterVertical = 1.2f, jitterAngle = 0.4f)))
            assertTrue(preset.id, StudioDraft.dirty(edited, s.base))
            val r = BrushStudio.save(list, emptyMap(), edited, emptyMap())
            assertNull(preset.id + ": " + r.error, r.error)
            val saved = r.list.first { it.id == r.selected }
            same(preset.id, edited.params, saved.params)
            val back = BrushExchange.decodeFull(BrushExchange.encode(r.list, r.textures)).items.first { it.id == saved.id }
            same(preset.id + " после перечитывания", saved.params, back.params)
            list = r.list
        }
    }

    @Test fun menuPreviewShowsScatterAndChangesKeyWhenTheBrushIsSaved() {
        val plain = hatch(null, null).copy(ext = hatch(null, null).ext.copy(jitterVertical = 0f, jitterSize = 0f, jitterSpacing = 0f, jitterAngle = 0f))
        val scatter = hatch(null, null)
        fun spreadY(p: BrushParams): Float {
            val d = com.vibetoon.domain.paint.BrushPreviewPlan.dabs(p, 256, 64)
            val ys = (d.indices step DabStroker.STRIDE).map { d[it + DabStroker.Y] }
            val xs = (d.indices step DabStroker.STRIDE).map { d[it + DabStroker.X] }
            // отклонение от плавной линии: разница соседних штампов по Y
            return ys.zipWithNext { a, b -> kotlin.math.abs(a - b) }.sum() / maxOf(1, xs.size)
        }
        assertTrue("разброс виден в превью меню", spreadY(scatter) > spreadY(plain) * 2f)
        val k1 = com.vibetoon.domain.paint.BrushPreviewPlan.key(plain, emptyMap())
        val k2 = com.vibetoon.domain.paint.BrushPreviewPlan.key(scatter, emptyMap())
        assertTrue("новые настройки - новое превью", k1 != k2)
        assertEquals("цвет превью не меняет", k2, com.vibetoon.domain.paint.BrushPreviewPlan.key(scatter.copy(color = 0xFFFF0000.toInt()), emptyMap()))
    }

    @Test fun studioAutoSavesBeforeDoneCloseSwitchAndExport() {
        assertTrue(studio.contains("vm.studioStartDraft()"))
        val flush = body(studio, "fun flush()")
        assertTrue(flush, "StudioDraft.dirty(" in flush && "vm.studioSave(" in flush)
        assertTrue(body(studio, "fun finish()").contains("flush()"))
        assertTrue(studio.contains("onDismissRequest = { finish() }") || studio.contains("onDismissRequest = ::finish"))
        assertTrue("Готово - через finish()", studio.contains("TextButton({ finish() }"))
        assertTrue(studio.contains("Копия текущей кисти: правки сохранятся как своя кисть"))
        assertTrue(studio.contains("Есть несохранённые правки: «Готово» сохранит их"))
        // превью меню перезапрашивается, если кисть изменилась, пока шёл прежний расчёт
        assertTrue(body(vm, "fun requestBrushPreviews(").contains("previewKeys"))
    }

    // ---------------------------------------------------------------- 2. градиент, имя слоя

    @Test fun radialGradientAddsAFlagAndLinearStaysTenFloats() {
        val quad = floatArrayOf(0f, 0f, 100f, 0f, 100f, 100f, 0f, 100f)
        assertEquals(10, GradientGeometry.create(quad, 10f, 10f, 60f, 10f)!!.size)
        val r = GradientGeometry.create(quad, 50f, 50f, 80f, 50f, radial = true)!!
        assertEquals(11, r.size); assertEquals(1f, r[10])
        assertNull("касание без протяжки - не градиент", GradientGeometry.create(quad, 50f, 50f, 51f, 50f, radial = true))
    }

    @Test fun radialAlphaFallsFromCentreToRadius() {
        val s = GradientGeometry.Shape.RADIAL
        assertEquals(1f, GradientGeometry.alpha(s, 50f, 50f, 50f, 50f, 80f, 50f), 1e-5f)
        assertEquals(0.5f, GradientGeometry.alpha(s, 50f, 65f, 50f, 50f, 80f, 50f), 1e-5f)   // любое направление
        assertEquals(0f, GradientGeometry.alpha(s, 0f, 0f, 50f, 50f, 80f, 50f), 1e-5f)
        val l = GradientGeometry.Shape.LINEAR
        assertEquals(0.5f, GradientGeometry.alpha(l, 35f, 99f, 20f, 0f, 50f, 0f), 1e-5f)   // поперёк - то же значение
        assertEquals(1f, GradientGeometry.alpha(l, 0f, 0f, 20f, 0f, 50f, 0f), 1e-5f)
    }

    @Test fun eraserGradientIsAnEraseStrokeWithoutAlphaByDrawing() {
        assertEquals(StrokeMode.ERASE.gl, GradientGeometry.paintMode(true))
        assertEquals(0, GradientGeometry.paintMode(false))
        assertFalse(GradientGeometry.alphaLock(layerLock = false, byAlpha = true, erase = true))
        assertTrue(GradientGeometry.alphaLock(layerLock = false, byAlpha = true, erase = false))
        assertTrue(GradientGeometry.alphaLock(layerLock = true, byAlpha = false, erase = true))
    }

    @Test fun gradientWiringIsClippedBySelectionAndRadialReachesTheShader() {
        val begin = body(vm, "private fun paintDownCore(")
        assertTrue(begin.contains("GradientGeometry.paintMode(_gradientErase.value)"))
        assertTrue(begin.indexOf("sendPaintClip(view, id)") in 0 until begin.indexOf("view.paintBegin("))
        assertTrue(vm.contains("radial = _gradientRadial.value"))
        val paint = cpp("render/Paint.cpp")
        val grad = body(paint, "bool Renderer::paintGradient(")
        assertTrue(grad.contains("paintclip::clampRect(clip_, pbx0_, pby0_, pbx1_, pby1_)"))
        assertTrue(grad.contains("\"radial\""))
        assertFalse("стирающий градиент больше не отклоняется", grad.contains("paintMode_ == 2) return false"))
        assertTrue(paint.contains("uniform int radial;"))
        assertTrue(cpp("render/GradientMath.h").contains("gradientRadial"))
        val opts = kt("ui/shell/GradientOptions.kt")
        for (s in listOf("Линейный", "Радиальный", "Стирающий", "vm.setGradientRadial(", "vm.setGradientErase(")) assertTrue(s, s in opts)
        assertTrue(kt("ui/shell/EditorShell.kt").contains("GradientOptions(vm)"))
        val clean = kt("ui/shell/CleanDrawOverlay.kt")
        assertTrue(clean.contains("GradientOptions(vm)") && clean.contains("coachTarget(\"clean:gradientopts\")"))
    }

    @Test fun renamedNameIsTrimmedCappedAndSkipsNoOps() {
        assertEquals("Тени", CleanLayersSpec.renamed("  Тени \n", "Слой 1"))
        assertNull(CleanLayersSpec.renamed("   ", "Слой 1"))
        assertNull(CleanLayersSpec.renamed("Слой 1", "Слой 1"))
        assertEquals("a b", CleanLayersSpec.renamed("a\nb", null))
        assertEquals(CleanLayersSpec.MAX_NAME, CleanLayersSpec.renamed("x".repeat(200), null)!!.length)
    }

    @Test fun longPressRenamesTheLayerWithOneUndoStep() {
        val panel = kt("ui/shell/CleanLayersPanel.kt")
        assertTrue(panel.contains("combinedClickable("))
        assertTrue(panel.contains("onLongClick"))
        assertTrue(panel.contains("CleanLayersSpec.renamed("))
        assertTrue(panel.contains("vm.renameLayer("))
        assertTrue(panel.contains("coachTarget(\"clean:rename\")"))
        assertTrue(body(vm, "fun renameLayer(").contains("checkpoint("))
        assertTrue("clean:rename" in CoachMenuTargets.CLEAN_DRAW)
        assertEquals(CoachMenuTargets.CleanPanel.LAYERS, CoachMenuTargets.cleanPanelFor(listOf("clean:layers", "clean:rename")))
        assertTrue(CoachMenuTargets.needsGradient(listOf("clean:gradientopts")))
        assertFalse(CoachMenuTargets.needsGradient(listOf("clean:gradient")))
    }

    @Test fun tutorialsDescribeTheNewFeatures() {
        val tut = kt("ui/projects/TutorialsScreen.kt")
        for (s in listOf("Радиальный и стирающий градиент", "Имя слоя", "\"clean:gradientopts\"", "\"clean:rename\"", "coach = \"studio:done\""))
            assertTrue(s, s in tut)
    }

    // ---------------------------------------------------------------- 3. отклик пера

    @Test fun dabBatchSchedulesOneTaskPerFrameAndKeepsOrder() {
        val b = DabBatch(DabStroker.STRIDE)
        val s = DabStroker.STRIDE
        assertTrue(b.add(FloatArray(s) { 1f }, 1))
        assertFalse("задача уже в очереди", b.add(FloatArray(2 * s) { 2f }, 2))
        assertFalse(b.add(FloatArray(s) { 3f }, 1))
        assertEquals(4, b.pendingDabs)
        val out = b.take()!!
        assertEquals(4 * s, out.size)
        assertEquals(1f, out[0]); assertEquals(2f, out[s]); assertEquals(2f, out[2 * s]); assertEquals(3f, out[3 * s])
        assertNull(b.take())
        assertTrue("после take - снова нужна задача", b.add(FloatArray(s), 1))
        assertEquals(1L, b.batches); assertEquals(4L, b.adds)
        assertFalse("пустой пакет не ставит задачу", DabBatch().add(FloatArray(0), 0))
    }

    @Test fun dabBatchDoesNotHoldMemoryAfterALongStroke() {
        val b = DabBatch()
        val big = FloatArray(DabBatch.KEEP_FLOATS + DabStroker.STRIDE * 10)
        b.add(big, big.size / DabStroker.STRIDE)
        assertEquals(big.size / DabStroker.STRIDE * DabStroker.STRIDE, b.take()!!.size)
        // count больше массива - берётся только то, что есть
        b.add(FloatArray(DabStroker.STRIDE * 2), 99)
        assertEquals(2, b.pendingDabs)
    }

    @Test fun glViewFlushesPendingDabsBeforeEveryStrokeOperation() {
        val gl = kt("render/VtGLSurfaceView.kt")
        assertTrue(gl.contains("dabBatch.add(dabs, count)"))
        for (head in listOf("fun paintEnd(commit: Boolean, callback", "fun paintEndSoft(", "fun paintGradientEnd(", "fun paintBegin(\n"))
            assertTrue(head, body(gl, head).contains("flushDabs()"))
    }
}
