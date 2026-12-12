package com.vibetoon

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 0.3.9: проводка экспорта с прозрачностью, фона проекта, расширения слоя, мягкого края выделения и ручек рамки. */
class Sprint75WiringTest {
    private fun src(p: String) = File("src/main/java/com/vibetoon/$p").readText()
    private val vm by lazy { src("ui/MainViewModel.kt") }
    private val screen by lazy { src("ui/MainScreen.kt") }

    @Test fun exportNeverUsesEditorGreyForOpaqueFormats() {
        val gl = src("render/VtGLSurfaceView.kt")
        assertTrue(gl.contains("ExportBackground.forCapture("))
        assertTrue(gl.contains("ExportBackground.opaque("))
        assertTrue(vm.contains("ExportBackground.effectiveAlpha("))
        assertTrue(vm.contains("\"mp4_fill\""))
        val dlg = src("ui/ExportDialog.kt")
        assertTrue(dlg.contains("ExportBackground.Fill.values()"))
        assertFalse("плейсхолдеры правок не должны попасть в код", Regex("\\$[A-Z]{2,4}\\.").containsMatchIn(vm + dlg))
    }

    @Test fun projectBackgroundIsEditableUndoableAndReset() {
        assertTrue(vm.contains("fun setProjectBackground("))
        assertTrue(vm.contains("ProjectBackground.restored("))
        assertTrue(vm.contains("ProjectBackground.afterSave("))
        assertTrue(vm.contains("background = meta?.background"))   // снимок Undo несёт фон
        assertTrue(vm.contains("_projectBg.value = 0L"))            // закрытие проекта
        assertTrue(src("ui/shell/SettingsDialog.kt").contains("ProjectBackgroundSection(vm)"))
    }

    @Test fun strokeOutsideLayerGrowsTextureFirst() {
        assertTrue(vm.contains("LayerCanvasCover.plan("))
        assertTrue(vm.contains("startLayerGrow("))
        assertTrue(vm.contains("rasterTransactionGate.run grow@{"))
        assertFalse(vm.substringAfter("private fun growPlainLayer(").substringBefore("private fun growCellLayer(").contains("return@run"))
        assertTrue(vm.contains("ExpandedLayerHistory(change)"))
        assertTrue(vm.contains("checkpoint(\"grow-layer\", force = true)"))
    }

    @Test fun selectionUsesSoftCoverageAndVectorOutline() {
        assertTrue(vm.contains("SelectionEdge.ovalCoverage("))
        assertTrue(vm.contains("SelectionEdge.coverage("))
        assertTrue(vm.contains("SelectionEdge.clearSoft("))
        assertTrue(vm.contains("SelectionOutlineMap.toScreen("))
        assertTrue(vm.contains("erase, alphaLock, selMask, selSoft)"))
        assertTrue(screen.contains("so.outline"))
        assertTrue(screen.contains("PathEffect.dashPathEffect"))
    }

    @Test fun layerHandlesWiredIntoGesture() {
        assertTrue(screen.contains("LayerHandlesLayer(vm)"))
        assertTrue(screen.contains("vm.handleDown("))
        assertTrue(screen.contains("vm.handleMove("))
        assertTrue(screen.contains("if (handleCapture) vm.handleUp()"))
        assertTrue(screen.contains("!handleGesture"))   // тап по ручке не выбирает другой слой
        assertTrue(vm.contains("onTransformLayer(st.sx, st.sy, st.rotDeg * handleRotSign, 0f, 0f)"))
        assertTrue(src("ui/theme/AppTheme.kt").contains("\"transform_handles\""))
        assertTrue(src("ui/shell/SettingsDialog.kt").contains("\"Transform Handles\""))
    }

    /** Перенос выделения: фрагмент едет за пальцем, без пересчёта всего оверлея на каждое событие и без «телепорта». */
    @Test fun selectionMoveIsLiveAndStaysVisible() {
        val move = vm.substringAfter("private fun selMoveMove(").substringBefore("private fun selMoveUp(")
        assertTrue(move.contains("SelectionFloat.moved("))
        assertTrue(move.contains("publishLive(s)"))
        assertFalse("на каждое движение не пересчитывается весь оверлей", move.contains("refreshSelOverlay()"))
        val up = vm.substringAfter("private fun selMoveUp(").substringBefore("private fun selMoveRoute(")
        assertTrue(up.contains("movePending = s"))
        assertTrue(up.contains("awaitMoveResult(s)"))
        assertTrue(vm.contains("fun updateSelectionGesture("))
        assertTrue(screen.contains("vm.updateSelectionGesture("))
        assertTrue(vm.contains("SelectionFloat.build(lp.bytes, 8, lp.w, lp.h, s.mask)"))
        // протяжка рамки «Трансформ» - лёгкое обновление
        assertTrue(vm.substringAfter("private fun selBoxMove(").substringBefore("fun selectAllPixels(").contains("refreshSelBox()"))
        // мягкий край не теряется после переноса
        assertTrue(vm.contains("SelectionFloat.shiftSoft(soft, s.w, s.h, patch.mask"))
        assertTrue(vm.contains("change.selection, movedSoft)"))
        // выделение не снимается, пока слой просто не виден; рамка текстуры как у layerPoint
        val refresh = vm.substringAfter("private fun refreshSelOverlay()").substringBefore("fun clearSelection()")
        assertTrue(refresh.contains("texQuad(s.id)"))
        assertFalse(refresh.contains("selectionQuads?.get(s.id) ?: run { clearSelection()"))
        // экран: фрагмент, «дыра», рамка, матрица следования
        assertTrue(screen.contains("vm.selLive.collectAsStateWithLifecycle()"))
        assertTrue(screen.contains("setPolyToPoly(frame, 0, live, 0, 4)"))
        assertTrue(screen.contains("SelectionFloat.holeColor("))
        assertTrue(screen.contains("SelectionFloat.FRAME"))
    }

    /** Экспорт больших проектов: вытесненные текстуры возвращаются до первого кадра, во время экспорта не вытесняются. */
    @Test fun exportKeepsAllLayerTexturesResident() {
        val pre = vm.substringAfter("private suspend fun prerenderSymbols(").substringBefore("val inside = HashSet<Int>()")
        assertTrue(pre.contains("exportPinTextures = true"))
        assertTrue(pre.contains("reloadEvictedForExport()"))
        assertTrue(vm.contains("if (exportPinTextures) IntArray(0) else com.vibetoon.domain.render.TextureEviction.evictable("))
        val release = vm.substringAfter("private fun releaseExportResources()").substringBefore("@Volatile private var exportPinTextures")
        assertTrue(release.contains("exportPinTextures = false"))
        assertTrue(vm.substringAfter("private suspend fun reloadEvictedForExport()").substringBefore("\n    }\n").contains("uploadTextureFor(pid, m)"))
    }
}
