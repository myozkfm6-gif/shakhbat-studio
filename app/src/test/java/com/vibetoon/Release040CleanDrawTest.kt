package com.vibetoon

import com.vibetoon.domain.tutorial.CoachMenuTargets
import com.vibetoon.domain.ui.CleanDrawLayout
import com.vibetoon.domain.ui.CleanDrawSliders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.4.0: рисование поверх чистого холста. Раскладка на телефонах и планшетах в портрете и ландшафте (ничего не наезжает,
 * не обрезается, касания не меньше 44 dp), порядок нижней панели как в ibisPaint, логарифмический ползунок размера,
 * вход/выход из режима (прежний инструмент возвращается) и проводка: тот же движок, что в обычном режиме.
 */
class Release040CleanDrawTest {
    /** Телефоны и планшеты в портрете и ландшафте (dp), в том числе Tab A7 Lite (~601 dp по короткой стороне). */
    private val sizes = listOf(320f to 640f, 360f to 800f, 800f to 360f, 640f to 320f, 412f to 915f, 915f to 412f,
        600f to 960f, 960f to 600f, 601f to 962f, 768f to 1024f, 1024f to 768f, 1280f to 800f, 800f to 1280f)

    @Test fun nothingOverlapsOrIsClippedOnPhonesAndTablets() {
        for ((w, h) in sizes) for (simple in listOf(false, true)) {
            val s = CleanDrawLayout.of(w, h, simple)
            val boxes = CleanDrawLayout.boxes(s)
            for ((name, b) in boxes) assertTrue("$w×$h simple=$simple: $name за краем $b", b.inside(w, h))
            val list = boxes.entries.toList()
            for (i in list.indices) for (j in i + 1 until list.size)
                assertFalse("$w×$h simple=$simple: ${list[i].key} наезжает на ${list[j].key}", list[i].value.overlaps(list[j].value))
        }
    }

    @Test fun touchTargetsStayFingerSized() {
        for ((w, h) in sizes) for (simple in listOf(false, true)) {
            val s = CleanDrawLayout.of(w, h, simple)
            assertTrue("$w×$h slot ${s.slotDp}", s.slotDp >= CleanDrawLayout.MIN_TOUCH_DP)
            assertTrue(s.topButtonDp >= CleanDrawLayout.MIN_TOUCH_DP)
            assertTrue(s.colorDp >= 56f)
            assertTrue(s.panelWidthDp >= 200f && s.panelWidthDp <= w)
            assertTrue("$w×$h: всплывающая панель не меньше 120 dp", CleanDrawLayout.bottomPanelMaxHeight(s) >= 120f)
            assertTrue(CleanDrawLayout.wideCardWidth(s) <= w - 2 * CleanDrawLayout.EDGE_DP + 0.01f)
        }
    }

    @Test fun everyTopButtonIsReachableShownOrInOverflow() {
        for ((w, h) in sizes) {
            val s = CleanDrawLayout.of(w, h, false)
            assertEquals("$w×$h", CleanDrawLayout.Top.values().toSet(), (s.topShown + s.topOverflow).toSet())
            assertTrue((s.topShown intersect s.topOverflow.toSet()).isEmpty())
            if (s.topOverflow.isNotEmpty()) assertTrue("«⋯» есть - видна хотя бы отмена", s.topShown.firstOrNull() == CleanDrawLayout.Top.UNDO || s.topShown.isEmpty())
        }
        // планшет - все кнопки сразу
        assertTrue(CleanDrawLayout.of(1280f, 800f, false).topOverflow.isEmpty())
        assertTrue(CleanDrawLayout.of(768f, 1024f, false).topOverflow.isEmpty())
    }

    @Test fun lowLandscapePutsTopButtonsInAColumnRight() {
        assertTrue(CleanDrawLayout.of(800f, 360f, false).topVertical)
        assertTrue(CleanDrawLayout.of(915f, 412f, false).topVertical)
        assertFalse(CleanDrawLayout.of(360f, 800f, false).topVertical)
        assertFalse(CleanDrawLayout.of(1280f, 800f, false).topVertical)
        // колонка - у правого края под угловыми кнопками, нижние панели сдвинуты левее неё
        val s = CleanDrawLayout.of(800f, 360f, false)
        val b = CleanDrawLayout.boxes(s)
        assertTrue(b.getValue("top:UNDO").t >= b.getValue("corner:exit").b)
        assertTrue(CleanDrawLayout.bottomPanelEndInset(s) > CleanDrawLayout.EDGE_DP + s.topButtonDp)
    }

    @Test fun barOrderFollowsTheReference() {
        val full = CleanDrawLayout.FULL_BAR
        // цвет по центру, настройки кисти слева от него, меню инструментов ещё левее, слои и выход справа
        assertTrue(full.indexOf(CleanDrawLayout.Slot.TOOLS) < full.indexOf(CleanDrawLayout.Slot.BRUSH))
        assertTrue(full.indexOf(CleanDrawLayout.Slot.BRUSH) < full.indexOf(CleanDrawLayout.Slot.COLOR))
        assertTrue(full.indexOf(CleanDrawLayout.Slot.COLOR) < full.indexOf(CleanDrawLayout.Slot.LAYERS))
        assertEquals(CleanDrawLayout.Slot.EXIT, full.last())
        // упрощённая панель - без меню и слоёв, но со стрелкой (вернуть полную) и выходом; без ползунков
        val simple = CleanDrawLayout.of(360f, 800f, true)
        assertEquals(CleanDrawLayout.SIMPLE_BAR, simple.bar)
        assertTrue(CleanDrawLayout.Slot.COLLAPSE in simple.bar && CleanDrawLayout.Slot.EXIT in simple.bar && CleanDrawLayout.Slot.COLOR in simple.bar)
        assertFalse(simple.showSliders)
        assertTrue(CleanDrawLayout.of(360f, 800f, false).showSliders)
        assertTrue("упрощённая панель занимает меньше высоты", simple.bottomReserveDp < CleanDrawLayout.of(360f, 800f, false).bottomReserveDp)
    }

    @Test fun slidersAreLogarithmicAndRoundTrip() {
        assertEquals(1f, CleanDrawSliders.sliderToSize(0f))
        assertEquals(1500f, CleanDrawSliders.sliderToSize(1f))
        // мелкие размеры занимают заметную часть хода: 20 px - дальше 35 % ползунка
        assertTrue(CleanDrawSliders.sizeToSlider(20f) > 0.35f)
        for (size in listOf(1f, 2.5f, 7f, 12f, 40f, 300f, 1500f)) {
            val back = CleanDrawSliders.sliderToSize(CleanDrawSliders.sizeToSlider(size))
            assertTrue("$size -> $back", kotlin.math.abs(back - size) <= maxOf(0.05f, size * 0.01f))
        }
        assertEquals(0f, CleanDrawSliders.sizeToSlider(Float.NaN))
        assertEquals(1f, CleanDrawSliders.sliderToSize(Float.NaN))
        assertEquals(com.vibetoon.domain.paint.BrushMath.MAX_SIZE, CleanDrawSliders.MAX_SIZE)
    }

    @Test fun enteringAndLeavingKeepsTheUsersTool() {
        assertEquals("BRUSH", CleanDrawLayout.toolOnEnter("TRANSFORM"))
        assertEquals("BRUSH", CleanDrawLayout.toolOnEnter("WARP"))
        assertEquals("ERASER", CleanDrawLayout.toolOnEnter("ERASER"))
        assertEquals("LASSO_FILL", CleanDrawLayout.toolOnEnter("LASSO_FILL"))
        assertEquals("TRANSFORM", CleanDrawLayout.restore("TRANSFORM", "BRUSH"))
        assertEquals("BRUSH", CleanDrawLayout.restore(null, "BRUSH"))
        assertFalse("без полного экрана рисование выключено", CleanDrawLayout.drawOn(full = false, requested = true))
        assertTrue(CleanDrawLayout.drawOn(full = true, requested = true))
    }

    @Test fun tutorialOpensCleanCanvasAndDrawingByStep() {
        assertEquals(CoachMenuTargets.CleanMode.VIEW, CoachMenuTargets.cleanModeFor(listOf("clean:draw", "clean:fullexit")))
        assertEquals(CoachMenuTargets.CleanMode.DRAW, CoachMenuTargets.cleanModeFor(listOf("clean:tools")))
        assertNull(CoachMenuTargets.cleanModeFor(listOf("Кисть")))
        assertEquals(true to true, CoachMenuTargets.cleanAction(listOf("clean:exit"), false, false))
        assertEquals("шаг о чистом холсте не выключает рисование пользователя", true to true, CoachMenuTargets.cleanAction(listOf("clean:draw"), false, true))
        assertEquals(false to false, CoachMenuTargets.cleanAction(listOf("Кисть"), true, true))
        assertNull("режим включил пользователь - урок его не трогает", CoachMenuTargets.cleanAction(listOf("Кисть"), false, true))
    }

    // ---------------------------------------------------------------- проводка

    private fun src(path: String) = File("src/main/java/com/vibetoon/$path").readText()

    @Test fun wiringSameEngineRoundButtonAndExit() {
        val shell = src("ui/shell/EditorShell.kt")
        val overlay = src("ui/shell/CleanDrawOverlay.kt")
        // круглая кнопка кисти рядом с выходом из полного экрана, тот же стиль (RoundButton) и размер угла
        assertTrue(shell.contains("coachTarget(\"clean:draw\")") && shell.contains("coachTarget(\"clean:fullexit\")"))
        assertTrue(shell.contains("CleanDrawLayout.CORNER_BUTTON_DP"))
        assertTrue(shell.contains("{ if (drawOn) exitDraw() else enterDraw() }"))
        assertTrue("выход из полного экрана выключает рисование", shell.contains("fun toggleFullscreen() { if (full) exitDraw(); full = !full }"))
        // тот же движок: настройки кисти и растровых инструментов - те же строки, слои - та же вкладка
        assertTrue(shell.contains("paintOn != null -> PaintToolRow(vm, com.vibetoon.domain.ui.ColorWindow.showOnTopBar(colorDetached)) { openColor() }"))
        assertTrue(shell.contains("layers = { tablet -> CleanLayersPanel(vm, tablet) }"))   // 0.4.1: крупная панель слоёв
        assertTrue("меню кистей работает и при рисовании поверх холста", shell.contains("(!full || drawOn)"))
        for (call in listOf("vm.undo()", "vm.redo()", "vm.setSymmetry(", "vm.setRulerMode(", "vm.setGuideKind(", "vm.selectAllPixels()", "vm.invertSelection()", "vm.addShape(", "ToolId.LASSO_FILL", "ToolId.SMUDGE", "ToolId.PIPETTE", "ToolId.TRANSFORM", "ToolId.FILL"))
            assertTrue(call, overlay.contains(call))
        for (id in listOf("clean:tools", "clean:brush", "clean:color", "clean:collapse", "clean:layers", "clean:exit", "clean:undo", "clean:ruler"))
            assertTrue(id, overlay.contains("coachTarget(\"$id\")"))
        // панели не пропускают касания на холст
        assertTrue(overlay.contains("private fun Modifier.opaque(): Modifier = pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }"))
        assertTrue(overlay.contains("CleanDrawLayout.of(maxWidth.value, maxHeight.value, simplified)"))
        // новые значки - векторные, в стиле остальных (линии VectorGlyphs)
        val icons = src("ui/VtIcons.kt")
        for (n in listOf("Stabilizer", "RulerSymmetry", "ToolsMenu")) assertTrue(n, icons.contains("val $n: ImageVector by lazy { lines("))
    }
}
