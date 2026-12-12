package com.vibetoon

import com.vibetoon.domain.paint.BrushPackage
import com.vibetoon.domain.paint.DrawingGuides
import com.vibetoon.domain.paint.SpeedThickness
import com.vibetoon.domain.project.TimeEase
import com.vibetoon.domain.project.TimeKey
import com.vibetoon.domain.ui.TimelineRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.3.7: сквозная сверка списка функций 0.3.0-0.3.7 перед финальным обновлением - пределы, связки UI и VM, которые
 * легко потерять при рефакторинге. Поведение каждой функции проверяют свои тесты (Release030-036); здесь - что всё
 * на месте одновременно.
 */
class Release037FeatureAuditTest {
    private fun kt(rel: String) = File("src/main/java/com/vibetoon/$rel").readText()
    private val vm by lazy { kt("ui/MainViewModel.kt") }

    @Test fun brushesSpeedAndPackages() {
        assertEquals("vtbrush", BrushPackage.EXT)
        assertEquals(-100, SpeedThickness.MIN); assertEquals(200, SpeedThickness.SLIDER_MAX)
        assertEquals(500, SpeedThickness.MAX); assertEquals(1000, SpeedThickness.MAX_SPRAY)
        val studio = kt("ui/shell/BrushStudioDialog.kt")
        assertTrue("слайдеры конструктора - свои", studio.contains("StudioSlider(label, value, range, shown, step, onChange)"))
        assertTrue(studio.contains("SpeedThickness.maxFor(p)"))
        assertTrue("кисти и текстуры - в настройках vt_app (Backup)", kt("domain/settings/SettingsBackup.kt").contains("vt_app"))
    }

    @Test fun canvasDisplayAndSymmetry() {
        assertEquals(12, DrawingGuides.MAX_RADIAL); assertEquals(2, DrawingGuides.MIN_RADIAL)
        assertEquals(Math.PI / 60, DrawingGuides.ANGLE_SNAP.toDouble(), 1e-6)
        assertTrue(vm.contains("fun mirrorLayerBySymmetry()"))
        assertTrue("замок прозрачности", vm.contains("layerProps[id]?.alphaLock == true) { _state.value = UiState.Message(\"Включён «Замок прозрачности»"))
        assertTrue(kt("ui/shell/SettingsDialog.kt").contains("Toggle(\"Hide Selection Frame While Drawing\")"))
    }

    @Test fun frameByFrameLayer() {
        assertEquals(84f, TimelineRows.CELL_ROW_DP)
        val tl = kt("ui/timeline/TimelinePanel.kt")
        for (s in listOf("\"Копировать рисунки\"", "\"Вырезать рисунки\"", "\"Вставить рисунки\"", "Выделено: \$picked ✕", "FrameRipple.cellHit(")) assertTrue(s, tl.contains(s))
        for (s in listOf("fun copyFrames()", "fun cutFrames()", "fun pasteFrames()", "fun moveFrameCell(", "fun resizeFrameCell(")) assertTrue(s, vm.contains(s))
    }

    @Test fun keysOnionCurvesAndHistory() {
        val tl = kt("ui/timeline/TimelinePanel.kt")
        assertTrue("звёздочка FX", tl.contains("drawFxStar("))
        assertTrue("значок цикла", tl.contains("CurveLoop.isLooped(k.curve)"))
        assertTrue("калька твиннинга", vm.contains("updateTweenGhosts()") && vm.contains("virtualNodes = tweenVirtualNodes()"))
        assertTrue("Liquify в общей истории", File("src/main/java/com/vibetoon/domain/anim/LiquifyHistory.kt").isFile)
        val ed = kt("ui/timeline/CurveEditor.kt")
        for (t in listOf("BEZIER(\"Безье\")", "PRESETS(\"Пресеты\")", "PHYSICS(\"Физика\")", "LOOP(\"Цикл\")")) assertTrue(t, ed.contains(t))
    }

    @Test fun tutorialsWithGeometryAndArrows() {
        val coach = kt("ui/shell/Coach.kt")
        assertTrue(coach.contains("CoachScroll.classify(") && coach.contains("CoachScroll.arrow("))
        assertTrue(kt("ui/theme/AppTheme.kt").contains("\"coach_arrows\""))
    }

    @Test fun timeKeyCurveIsMemoizedAndEqualityUnchanged() {
        val data = com.vibetoon.domain.anim.Curve.bezier(0.42f, 0f, 0.58f, 1f).toList()
        val a = TimeKey(0, 0, TimeEase.CUSTOM, data); val b = TimeKey(0, 0, TimeEase.CUSTOM, data)
        assertEquals(TimeEase.value(a, 0.3f), TimeEase.value(a, 0.3f), 0f)
        assertEquals(TimeEase.value(a, 0.3f), TimeEase.value(b, 0.3f), 0f)
        assertEquals(a, b); assertEquals(a.hashCode(), b.hashCode())
        assertEquals("битая кривая CUSTOM - линейно", 0.4f, TimeEase.value(TimeKey(0, 0, TimeEase.CUSTOM, listOf(9f)), 0.4f), 1e-6f)
    }
}
