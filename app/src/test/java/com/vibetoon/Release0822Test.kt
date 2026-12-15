package com.vibetoon

import com.vibetoon.domain.MultiTap
import com.vibetoon.domain.input.PenPanelResponse
import com.vibetoon.domain.input.TouchPaintPolicy
import com.vibetoon.domain.input.TwoFingerTap
import com.vibetoon.domain.paint.ColorPickerLayout
import com.vibetoon.domain.project.PaintAutosave
import com.vibetoon.domain.raster.LayerCanvasCover
import com.vibetoon.domain.ui.BusyNotice
import com.vibetoon.domain.ui.ColorWindow
import com.vibetoon.domain.ui.ScrubGesture
import com.vibetoon.domain.ui.StudioSliderMath
import com.vibetoon.domain.ui.StylusQuick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.8.22 (Бета): ввод, скорость и интерфейс - кисти не меняются.
 *  1. Щипок и сдвиг холста двумя пальцами больше не делают Undo (TwoFingerTap) и не оставляют штрих.
 *  2. Защита от ладони: «Пальцем не рисовать после пера» (как в Krita) и ладонь по размеру пятна касания.
 *  3. Нет окна «Создаём слой» и подтормаживаний после штриха: порог расширения слоя, окно только при долгом
 *     расширении, автосохранение и миниатюры не попадают на штрих, новый слой рисуется сразу.
 *  4. Перо на верхних панелях листает строку, а не двигает поля (Отклик пера на панелях + полоска-хват).
 *  5. Цвет рядом с выбором кисти и плавающее окно цвета.
 * Проверки на устройстве - в TESTING_GUIDE_RU §157; здесь - чистые правила и проводка.
 */
class Release0822Test {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun kt(rel: String) = file("src/main/java/com/vibetoon/$rel").readText()
    private val screen by lazy { kt("ui/MainScreen.kt") }
    private val vm by lazy { kt("ui/MainViewModel.kt") }
    private val shell by lazy { kt("ui/shell/EditorShell.kt") }
    private fun between(s: String, a: String, b: String): String {
        val i = s.indexOf(a); assertTrue("нет: $a", i >= 0)
        val j = s.indexOf(b, i + a.length); assertTrue("нет: $b", j > i)
        return s.substring(i, j)
    }

    // ---- 1. Касание двумя пальцами ≠ щипок/сдвиг ----

    private fun tap(n: Int = 2, dur: Long = 120, arrival: Long = 20, move: Float = 3f, spread: Float = 2f, transformed: Boolean = false,
                    since: Long = Long.MAX_VALUE, pen: Boolean = false, palm: Boolean = false) =
        TwoFingerTap.decide(n, dur, arrival, move, spread, 18f, transformed, since, pen, palm)

    @Test fun realTwoAndThreeFingerTapsStillWork() {
        assertEquals(2, tap())
        assertEquals(3, tap(n = 3))
        assertEquals(2, tap(since = TwoFingerTap.AFTER_TRANSFORM_MS))
        assertEquals(2, tap(since = -1))
    }

    @Test fun pinchAndPanNeverUndo() {
        assertEquals("щипок: расстояние между пальцами меняется", 0, tap(spread = 40f))
        assertEquals("сдвиг холста", 0, tap(move = 60f))
        assertEquals("камера сдвинулась в жесте", 0, tap(transformed = true))
        assertEquals("повторный захват сразу после щипка", 0, tap(since = 120))
        assertEquals("второй палец лёг позже - начало щипка", 0, tap(arrival = TwoFingerTap.MAX_ARRIVAL_MS + 1))
        assertEquals("долгое удержание", 0, tap(dur = MultiTap.MAX_MS + 1))
        assertEquals(0, tap(n = 1)); assertEquals(0, tap(n = 4))
        assertEquals(0, tap(move = Float.NaN)); assertEquals(0, tap(spread = Float.NaN))
    }

    @Test fun penOrPalmGestureIsNeverATap() {
        assertEquals(0, tap(pen = true))
        assertEquals(0, tap(palm = true))
    }

    @Test fun multiTapObserverUsesStrictDecision() {
        val obs = between(screen, "// касание 2 пальцами (Undo) и 3 пальцами (Redo)", "vm.onViewSize(size.width.toFloat(), size.height.toFloat())")
        assertTrue(obs.contains("com.vibetoon.domain.input.TwoFingerTap.decide(maxN, lastUp - t0, lastArrival - firstArrival, maxMove, maxSpreadChange, slop,"))
        assertTrue(obs.contains("transformedHere, sinceTransform, pen, stylusTracker.palmInGesture)"))
        assertTrue(obs.contains("val transformedHere = vm.lastCanvasTransformAt() >= t0"))
        assertFalse("старое решение по сумме сдвига не используется", obs.contains("MultiTap.decide("))
        // Undo/Redo по-прежнему по настройкам «Касание 2/3 пальцами»
        assertTrue(obs.contains("if (validTouch && n == 2 && gs?.tap2Undo == true) vm.undo() else if (validTouch && n == 3 && gs?.tap3Redo == true) vm.redo()"))
        // время последнего жеста холста ставится в обоих путях трансформации
        assertTrue(vm.contains("fun lastCanvasTransformAt(): Long"))
        assertTrue(Regex("lastCanvasTransformAt = SystemClock.uptimeMillis\\(\\)").findAll(vm).count() >= 2)
    }

    // ---- 2. Ладонь и перо ----

    @Test fun touchPaintAutoBlocksFingersAfterPen() {
        assertTrue(TouchPaintPolicy.autoBlocked(isTouch = true, auto = true, penSeen = true))
        assertFalse(TouchPaintPolicy.autoBlocked(isTouch = true, auto = true, penSeen = false))
        assertFalse(TouchPaintPolicy.autoBlocked(isTouch = true, auto = false, penSeen = true))
        assertFalse("перо и мышь не ограничиваются", TouchPaintPolicy.autoBlocked(isTouch = false, auto = true, penSeen = true))
        assertTrue(TouchPaintPolicy.DEFAULT_AUTO && TouchPaintPolicy.DEFAULT_PALM)
    }

    @Test fun palmContactBySize() {
        val d = 2.75f
        assertFalse("кончик пальца", TouchPaintPolicy.palmContact(14f * d, d))
        assertFalse("широкий палец", TouchPaintPolicy.palmContact(24f * d, d))
        assertTrue("ладонь", TouchPaintPolicy.palmContact(48f * d, d))
        assertFalse("выключено", TouchPaintPolicy.palmContact(48f * d, d, enabled = false))
        assertFalse("нет данных о пятне", TouchPaintPolicy.palmContact(0f, d))
        assertFalse(TouchPaintPolicy.palmContact(Float.NaN, d)); assertFalse(TouchPaintPolicy.palmContact(100f, 0f))
    }

    @Test fun palmWiringOnCanvas() {
        val tracker = kt("ui/StylusTracker.kt")
        assertTrue(tracker.contains("var palmInGesture = false; private set"))
        assertTrue(tracker.contains("TouchPaintPolicy.palmContact(ev.getTouchMajor(i), density)"))
        assertTrue(tracker.contains("if (action == MotionEvent.ACTION_DOWN) palmInGesture = false"))
        assertTrue(screen.contains("stylusTracker.palmFilter = gs?.palmContactFilter != false"))
        // кисть/ластик и растровые инструменты: палец после пера и ладонь не рисуют
        assertTrue(screen.contains("!down.isPen() && (vm.paintPalmBlocked() || vm.touchPaintBlocked(down.type == PointerType.Touch) || stylusTracker.palmInGesture)) {"))
        assertTrue(screen.contains("if (vm.rasterToolActive() && down.type == PointerType.Touch && (vm.paintPalmBlocked() || vm.touchPaintBlocked(true) || stylusTracker.palmInGesture))"))
        // штрих пальцем, ставший ладонью, отменяется; ладонь не уходит в жест «двумя пальцами»
        assertTrue(screen.contains("if (!stylus && stylusTracker.palmInGesture) {\n                                    vm.paintCancel()"))
        assertEquals(3, Regex(Regex.escape("if (!stylusTracker.palmInGesture && com.vibetoon.domain.input.StrokeGestureHandoff.guardEscape(")).findAll(screen).count())
        // VM: перо в сеансе запоминается
        assertTrue(vm.contains("fun touchPaintBlocked(isTouch: Boolean): Boolean = com.vibetoon.domain.input.TouchPaintPolicy.autoBlocked(isTouch,"))
        assertTrue(vm.contains("penSeen = true"))
    }

    @Test fun stylusSettingsExposeNewOptions() {
        val theme = kt("ui/theme/AppTheme.kt")
        for (k in listOf("touch_paint_auto", "palm_contact_filter", "pen_panel_response")) assertTrue(k, Regex(Regex.escape("\"$k\"")).findAll(theme).count() >= 3)
        assertEquals(TouchPaintPolicy.PREF_AUTO, StylusQuick.Item.TOUCH_PAINT_AUTO.pref)
        assertEquals(TouchPaintPolicy.PREF_PALM, StylusQuick.Item.PALM_CONTACT.pref)
        assertEquals(PenPanelResponse.PREF, StylusQuick.Item.PEN_PANEL.pref)
        val st = kt("ui/shell/StylusSettings.kt")
        for (s in listOf("Защита от ладони", "Пальцем не рисовать после пера", "Ладонь по размеру касания", "Отклик пера на панелях")) assertTrue(s, st.contains(s))
    }

    // ---- 3. Без окна «Создаём слой» и подтормаживаний после штриха ----

    @Test fun smallPadsNeverGrowTheLayer() {
        assertFalse(LayerCanvasCover.worthGrowing(LayerCanvasCover.Pad(4, 3, 0, 2)))
        assertTrue(LayerCanvasCover.worthGrowing(LayerCanvasCover.Pad(0, 0, LayerCanvasCover.MIN_GROW_PX, 0)))
        // слой уже покрывает холст с полем - расширения нет
        val q = floatArrayOf(-100f, -100f, 1100f, -100f, 1100f, 1100f, -100f, 1100f)
        assertNull(LayerCanvasCover.plan(q, 1200, 1200, 1000, 1000))
        val grow = between(vm, "    private fun startLayerGrow(", "    /** 0.8.17: запас вокруг точки касания")
        assertTrue(grow.contains("?.takeIf { cover.worthGrowing(it) }"))
        assertTrue(vm.contains("_layerGrowing.value = true"))
    }

    @Test fun growNoticeIsDelayedAndSelectionIsNot() {
        assertEquals(0L, BusyNotice.dialogDelayMs(false))
        assertEquals(BusyNotice.GROW_DIALOG_DELAY_MS, BusyNotice.dialogDelayMs(true))
        assertTrue(BusyNotice.GROW_DIALOG_DELAY_MS >= 500L)
        assertTrue(screen.contains("val wait = com.vibetoon.domain.ui.BusyNotice.dialogDelayMs(growing)"))
        assertTrue(screen.contains("if (growing) \"Расширяем слой\" else \"Подготовка выделения\""))
    }

    @Test fun autosaveAndThumbsWaitForTheStroke() {
        assertTrue(PaintAutosave.shouldWait(strokeActive = true, penDown = false, waitedMs = 0))
        assertTrue(PaintAutosave.shouldWait(false, true, 1000))
        assertFalse(PaintAutosave.shouldWait(false, false, 0))
        assertFalse("долгий штрих не откладывает запись навсегда", PaintAutosave.shouldWait(true, true, PaintAutosave.MAX_WAIT_MS))
        assertTrue(PaintAutosave.thumbShouldWait(true, false, 0))
        assertFalse(PaintAutosave.thumbShouldWait(true, false, PaintAutosave.THUMB_MAX_WAIT_MS))
        assertEquals(1500L, PaintAutosave.IDLE_MS)
        val md = between(vm, "    private fun markDirty() {", "    /** Спринт 63:")
        assertTrue(md.contains("PaintAutosave.shouldWait(stroker != null || vecLayer >= 0, stylusDown, waited)"))
        assertTrue(md.contains("saveNow()"))
        val inv = between(vm, "    private fun invalidateThumb(id: Int) {", "    /** 0.5.9: время последнего шага протяжки")
        assertTrue(inv.contains("thumbJobs.remove(id)?.cancel()"))
    }

    @Test fun newLayerPaintsImmediately() {
        val add = between(vm, "    fun addPaintLayer(above: Int? = null) {", "    // ---------------------------------------------------------------- слои меню")
        assertTrue(add.contains("paintSizes[item.id] = intArrayOf(bw, bh)"))
        assertFalse("нет ожидания 400 мс и запроса размера у GL", add.contains("delay(400)") || add.contains("requestPaintSize(item.id)"))
    }

    // ---- 4. Перо на верхних панелях ----

    @Test fun penScrollsPanelsBeforeAdjusting() {
        assertEquals(0L, PenPanelResponse.settleMs(PenPanelResponse.INSTANT))
        assertTrue(PenPanelResponse.settleMs(PenPanelResponse.NORMAL) in 200L..500L)
        assertTrue(PenPanelResponse.settleMs(PenPanelResponse.CAREFUL) > PenPanelResponse.settleMs(PenPanelResponse.NORMAL))
        assertEquals(PenPanelResponse.DEFAULT, PenPanelResponse.sanitize(99))
        val s = PenPanelResponse.settleMs(PenPanelResponse.NORMAL)
        assertEquals("быстрая протяжка пером - прокрутка строки", PenPanelResponse.Decision.SCROLL, PenPanelResponse.decide(40f, 2f, 80, false, 8f, s, true))
        assertEquals(PenPanelResponse.Decision.PENDING, PenPanelResponse.decide(1f, 0f, 80, false, 8f, s, true))
        assertEquals("удержание - регулировка", PenPanelResponse.Decision.ADJUST, PenPanelResponse.decide(1f, 0f, s, false, 8f, s, true))
        assertEquals(PenPanelResponse.Decision.ADJUST, PenPanelResponse.decide(30f, 1f, s + 50, false, 8f, s, true))
        assertEquals(PenPanelResponse.Decision.SCROLL, PenPanelResponse.decide(2f, 30f, s + 50, false, 8f, s, true))
        assertEquals(PenPanelResponse.Decision.TAP, PenPanelResponse.decide(0f, 0f, 60, true, 8f, s, true))
        assertEquals(PenPanelResponse.Decision.SCROLL, PenPanelResponse.decide(0f, 0f, 900, false, 8f, s, true, parentBusy = true))
    }

    @Test fun fieldsAndSlidersUseThePenSetting() {
        val s = PenPanelResponse.settleMs(PenPanelResponse.NORMAL)
        for (mode in ScrubGesture.Mode.entries)
            assertEquals(mode.name, ScrubGesture.Decision.SCROLL, ScrubGesture.decide(mode, 40f, 2f, 60L, false, 8f, stylus = true, penSettleMs = s))
        assertEquals(ScrubGesture.Decision.SCRUB, ScrubGesture.decide(ScrubGesture.Mode.DIRECT, 40f, 2f, s + 10, false, 8f, stylus = true, penSettleMs = s))
        assertEquals(StudioSliderMath.Decision.SCROLL, StudioSliderMath.decide(40f, 2f, 60L, false, 8f, true, false, s))
        assertEquals(StudioSliderMath.Decision.DRAG, StudioSliderMath.decide(40f, 2f, s + 10, false, 8f, true, false, s))
        // палец - как раньше (настройка только для пера)
        assertEquals(ScrubGesture.decide(ScrubGesture.Mode.DIRECT, 40f, 2f, 60L, false, 8f), ScrubGesture.decide(ScrubGesture.Mode.DIRECT, 40f, 2f, 60L, false, 8f, penSettleMs = s))
        for (f in listOf("ui/inspector/ScrubField.kt", "ui/inspector/SafeSlider.kt", "ui/shell/StudioSlider.kt"))
            assertTrue(f, kt(f).contains("penPanelResponse"))
    }

    @Test fun toolRowsHaveAGrip() {
        assertTrue(shell.contains("internal fun ToolRowGrip(scroll: androidx.compose.foundation.ScrollState)"))
        assertTrue(shell.contains("detectHorizontalDragGestures { change, dx -> change.consume(); scroll.dispatchRawDelta(-dx) }"))
        assertTrue(shell.contains("ToolRowGrip(rowScroll)") && shell.contains("ToolRowGrip(rasterScroll)"))
        assertTrue(PenPanelResponse.GRIP_DP >= 16f)
    }

    // ---- 5. Цвет: рядом с кистью и плавающее окно ----

    @Test fun colorDotSitsNextToBrushPicker() {
        val row = between(shell, "private fun PaintToolRow(vm: MainViewModel, colorOnBar: Boolean = true, onColor: () -> Unit) {", "\n/**\n * 0.8.22: полоска-хват")
        val picker = row.indexOf("OutlinedButton(onClick = vm::toggleBrushMenu")
        val dot = row.indexOf("if (!isEraser && colorOnBar) Box(")
        val size = row.indexOf("ScrubBox(\"Размер\"")
        assertTrue(picker in 0 until dot && dot < size)
        assertEquals("кружок цвета один", 1, Regex(Regex.escape(".clickable(onClick = onColor)")).findAll(row).count())
    }

    @Test fun colorWindowGeometry() {
        val f0 = ColorWindow.initial(1200f, 800f)
        assertFalse(f0.hidden); assertEquals(ColorWindow.Side.RIGHT, f0.side)
        assertTrue(f0.x + ColorWindow.W <= 1200f && f0.x >= 0f)
        assertEquals(ColorWindow.Side.LEFT, ColorWindow.initial(1200f, 800f, leftHanded = true).side)
        val nan = ColorWindow.clamp(ColorWindow.Frame(Float.NaN, Float.NaN), 1200f, 800f)
        assertEquals(0f, nan.x, 0f); assertEquals(0f, nan.y, 0f)
        val moved = ColorWindow.moveBy(f0, -5000f, 5000f, 1200f, 800f)
        assertEquals(0f, moved.x, 0f); assertTrue(moved.y <= 800f - ColorWindow.BAR)
        // отпущено у края - задвигается к нему; посередине - остаётся
        assertTrue(ColorWindow.release(moved, 1200f, 800f).let { it.hidden && it.side == ColorWindow.Side.LEFT })
        val mid = ColorWindow.Frame(400f, 100f)
        assertFalse(ColorWindow.release(mid, 1200f, 800f).hidden)
        val right = ColorWindow.release(ColorWindow.Frame(1200f - ColorWindow.W, 100f), 1200f, 800f)
        assertTrue(right.hidden && right.side == ColorWindow.Side.RIGHT)
        assertEquals(1200f - ColorWindow.TAB_W, ColorWindow.tabX(right, 1200f), 0f)
        val shown = ColorWindow.show(right, 1200f, 800f)
        assertFalse(shown.hidden); assertEquals(1200f - ColorWindow.W - ColorWindow.MARGIN, shown.x, 0.01f); assertEquals(100f, shown.y, 0f)
        assertEquals(ColorWindow.Side.LEFT, ColorWindow.hide(ColorWindow.Frame(100f, 50f), 1200f, 800f).side)
    }

    @Test fun colorWindowStateRoundTrips() {
        val f = ColorWindow.Frame(123.5f, 77f, true, ColorWindow.Side.LEFT)
        assertEquals(f, ColorWindow.decode(ColorWindow.encode(f)))
        for (bad in listOf(null, "", "v2;1;2;0;LEFT", "v1;x;2;0;LEFT", "v1;1;2;0;TOP", "v1;NaN;2;0;LEFT")) assertNull(bad, ColorWindow.decode(bad))
        assertTrue(ColorWindow.showOnTopBar(false)); assertFalse(ColorWindow.showOnTopBar(true))
        // компактная раскладка окна помещается в ширину окна
        assertTrue(ColorPickerLayout.WINDOW_WHEEL_DP + 8f + ColorPickerLayout.RIGHT_MIN_DP <= ColorWindow.W - 16f)
    }

    @Test fun colorWindowWiring() {
        assertTrue(shell.contains("if (colorDetached) com.vibetoon.ui.ColorWindowOverlay("))
        assertTrue(shell.contains("onDetach = { showColor = false; colorDetached = true;"))
        assertTrue(shell.contains("PaintToolRow(vm, com.vibetoon.domain.ui.ColorWindow.showOnTopBar(colorDetached)) { openColor() }"))
        assertTrue(shell.contains("if (colorDetached) colorFrame = colorFrame?.copy(hidden = false) else showColor = true"))
        assertTrue(shell.contains("kotlinx.coroutines.delay(400)   // пока окно тянут"))
        val picker = kt("ui/inspector/ColorPicker.kt")
        assertTrue(picker.contains("asWindow: Boolean = false") && picker.contains("onDetach: (() -> Unit)? = null"))
        assertTrue(picker.contains("Text(\"В окно\")"))
        assertTrue(picker.contains("if (asWindow) androidx.compose.runtime.LaunchedEffect(initial)"))
        val ov = kt("ui/ColorWindowOverlay.kt")
        assertTrue(ov.contains("ColorWindow.release(acc, areaW, areaH)") && ov.contains("ColorWindow.show(current, areaW, areaH)"))
        // окно - только интерфейс: в проект (.tsproj) и сцену не попадает
        for (bad in listOf("RenderHost", "pushScene", "markDirty", "checkpoint")) assertFalse(bad, ov.contains(bad))
    }

    // ---- 6. Отмена/повтор и проект ----

    @Test fun undoRedoAndProjectUntouched() {
        assertTrue(vm.contains("    fun undo() {") || vm.contains("    fun undo()"))
        // окно цвета хранит место в vt_colors, не в проекте
        assertTrue(shell.contains("getSharedPreferences(\"vt_colors\""))
        assertNotNull(ColorWindow.decode("v1;0.0;0.0;0;RIGHT"))
        // кнопки Undo в режиме рисования на месте (Release040CleanDraw)
        assertTrue(kt("ui/shell/CleanDrawOverlay.kt").contains("vm.undo()"))
    }

    @Test fun versionIs0822() {
        val g = file("build.gradle.kts").readText()
        assertTrue(Regex("versionCode = (\\d+)").find(g)!!.groupValues[1].toInt() >= 102)
        assertTrue(Regex("versionName = \"0\\.8\\.(\\d+)\"").find(g)!!.groupValues[1].toInt() >= 22)
    }
}
