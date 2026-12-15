package com.vibetoon

import com.vibetoon.domain.anim.PadColors
import com.vibetoon.domain.anim.PadPreset
import com.vibetoon.domain.anim.PadSlider
import com.vibetoon.domain.anim.PadTlRow
import com.vibetoon.domain.anim.PadTlRows
import com.vibetoon.domain.anim.PadWin
import com.vibetoon.domain.anim.ParamFolder
import com.vibetoon.domain.anim.ParamPad
import com.vibetoon.domain.raster.FillTap
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.8.16 (Бета): быстрые кнопки пресетов перехода убраны (переход - «График…» и меню ▾), «Снять выделение» для ключей
 * 2D, яркое кольцо выделенного ключа, цвета контроллеров на общей полосе «2D», тап по строке контроллера
 * сворачивает/разворачивает, тап по ползунку переносит точку, масштаб окна 2D, ползунок с центром, защита заливки
 * от сдвига/зума двумя пальцами и смазанных касаний.
 */
class Release0816Test {

    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun kt(path: String) = file("src/main/java/com/vibetoon/$path").readText()
    private fun doc(path: String): String = (File("../docs/$path").takeIf { it.exists() } ?: File("docs/$path")).readText()

    private fun pad(id: Int, color: Int, folder: Int, xFrames: List<Int>, yFrames: List<Int> = emptyList()): ParamPad {
        var p = PadPreset.MOUTH.create(id, "P$id", listOf(id)).copy(color = color, folder = folder)
        var x = p.x; for (f in xFrames) x = x.withKey(f, 0.5f)
        var y = p.y; for (f in yFrames) y = y.withKey(f, 1f)
        p = p.copy(x = x, y = y)
        return p
    }

    // ================================================================ 2. цвета меток на полосе «2D»

    @Test fun groupRowKeysUseTheirControllersLabelColours() {
        val mouth = pad(1, PadColors.PURPLE, -1, listOf(0, 10))
        val eye = pad(2, PadColors.BLUE, -1, listOf(10, 20))
        val pads = listOf(mouth, eye)
        val rows = PadTlRows.rows(pads, emptyList(), emptySet(), emptySet())
        val group = rows.first { it.kind == PadTlRow.GROUP }
        assertArrayEquals(intArrayOf(0, 10, 20), group.frames)
        val c = PadTlRows.frameColors(group, pads)
        assertEquals(3, c.size)
        assertArrayEquals("кадр 0 - только рот", intArrayOf(PadColors.PURPLE), c[0])
        assertArrayEquals("кадр 10 - рот и глаз (метка делится на доли)", intArrayOf(PadColors.PURPLE, PadColors.BLUE), c[1])
        assertArrayEquals("кадр 20 - только глаз", intArrayOf(PadColors.BLUE), c[2])
        // раньше вся полоса была бирюзовой (цвет заголовка)
        assertFalse(c.any { it.contentEquals(intArrayOf(PadColors.TEAL)) })
    }

    @Test fun folderRowColoursOnlyItsControllersAndPadRowsKeepTheirColour() {
        val mouth = pad(1, PadColors.PURPLE, 7, listOf(0), listOf(5))
        val eye = pad(2, PadColors.BLUE, -1, listOf(0, 5))
        val pads = listOf(mouth, eye)
        val rows = PadTlRows.rows(pads, listOf(ParamFolder(7, "Лицо", PadColors.GREEN)), emptySet(), setOf(1))
        val folder = rows.first { it.kind == PadTlRow.FOLDER }
        val fc = PadTlRows.frameColors(folder, pads)
        assertArrayEquals(intArrayOf(0, 5), folder.frames)
        assertTrue("в папке нет глаза", fc.all { it.contentEquals(intArrayOf(PadColors.PURPLE)) })
        val padRow = rows.first { it.kind == PadTlRow.PAD && it.pad == 2 }
        val pc = PadTlRows.frameColors(padRow, pads)
        assertEquals(padRow.frames.size, pc.size)
        assertTrue(pc.all { it.contentEquals(intArrayOf(PadColors.BLUE)) })
        // строки осей - цвет контроллера; один массив на всю строку (без выделений на каждый кадр)
        val axis = rows.first { it.kind == PadTlRow.AXIS && it.pad == 1 }
        val ac = PadTlRows.frameColors(axis, pads)
        assertTrue(ac.all { it === ac[0] } || ac.isEmpty())
        // пустой список контроллеров - без падений
        val empty = PadTlRow(PadTlRow.GROUP, -1, -1, -1, "2D", PadColors.TEAL, IntArray(0))
        assertEquals(0, PadTlRows.frameColors(empty, emptyList()).size)
    }

    // ================================================================ 3. окно, ползунки, набор с центром

    @Test fun windowScaleStaysInReasonableLimits() {
        assertEquals(1f, PadWin.scale(1f), 0f)
        assertEquals(PadWin.MIN, PadWin.scale(0.1f), 0f)
        assertEquals(PadWin.MAX, PadWin.scale(9f), 0f)
        assertEquals(1f, PadWin.scale(Float.NaN), 0f)
        assertEquals(PadWin.MAX, PadWin.scale(Float.POSITIVE_INFINITY), 0f)
        // шаги ±10 % не копят погрешность
        var s = 1f
        repeat(3) { s = PadWin.scale(s + 0.1f) }
        assertEquals(1.3f, s, 1e-6f)
        repeat(5) { s = PadWin.scale(s - 0.1f) }
        assertEquals(0.8f, s, 1e-6f)
        assertTrue(PadWin.MIN >= 0.75f && PadWin.MAX <= 1.35f)
    }

    @Test fun centredSliderPresetHasNeutralInTheMiddle() {
        val p = PadPreset.SLIDER_CENTER.create(5, PadPreset.SLIDER_CENTER.shortName, listOf(3))
        assertEquals("Ползунок с центром", p.name)
        assertEquals(2, p.x.divisions)
        assertEquals(0, p.y.divisions)
        assertEquals(1, PadSlider.centerNode(p.x.divisions))
        assertEquals("старт в центре (0)", 0f, PadSlider.shown(p.x.value, p.x.divisions), 1e-6f)
        assertEquals(-1f, PadSlider.shown(0f, 2), 0f); assertEquals(1f, PadSlider.shown(1f, 2), 0f)
        assertEquals(listOf("-1", "0", "1"), (0..2).map { p.x.label(it) })
        assertEquals(PadColors.ORANGE, PadColors.forPreset(PadPreset.SLIDER_CENTER))
        // есть в окне «Новый контроллер» (диалог перебирает все наборы)
        assertTrue(PadPreset.values().contains(PadPreset.SLIDER_CENTER))
        assertTrue(kt("ui/ParamPadOverlay.kt").contains("for (pr in PadPreset.values())"))
    }

    @Test fun sliderTapJumpsToTheTappedPosition() {
        // значение под пальцем - сразу при касании (раньше полоска реагировала только на перетаскивание)
        assertEquals(0.75f, PadSlider.valueAt(12f + 0.75f * 200f, 224f, 12f), 1e-5f)
        assertEquals(0f, PadSlider.valueAt(-50f, 224f, 12f), 0f)
        assertEquals(1f, PadSlider.valueAt(999f, 224f, 12f), 0f)
        val ov = kt("ui/ParamPadOverlay.kt")
        val slider = ov.substring(ov.indexOf("private fun AxisSlider("))
        assertTrue(slider.contains("val down = awaitFirstDown(requireUnconsumed = false)"))
        assertTrue(slider.contains("var nv = PadSlider.valueAt(down.position.x, w, padX)\n                        set(nv, false)"))
        assertTrue(slider.contains("set(nv, true)"))
        assertFalse(ov.contains("detectHorizontalDragGestures"))
    }

    // ================================================================ 4. заливка - только осознанный тап

    @Test fun fillAppliesOnlyOnACleanSingleTap() {
        val t = FillTap(12f)
        t.down(100f, 100f); t.move(105f, 103f)
        assertTrue("дрожь пальца в пределах допуска - тап", t.up())
        assertEquals(100f, t.x, 0f); assertEquals(100f, t.y, 0f)
        t.down(100f, 100f); t.move(130f, 100f); t.move(101f, 100f)
        assertFalse("смазанное касание (палец уехал) - без заливки, даже если вернулся", t.up())
        t.down(50f, 50f); t.cancel()
        assertFalse("второй палец (сдвиг/зум) - без заливки", t.up())
        assertFalse("отпускание без касания - ничего", t.up())
        t.down(10f, 10f); t.move(Float.NaN, 10f)
        assertFalse(t.up())
        assertFalse(t.armed)
    }

    @Test fun fillIsWiredToReleaseNotToTouch() {
        val vm = kt("ui/MainViewModel.kt")
        val down = vm.substring(vm.indexOf("fun rasterDown(sx: Float, sy: Float): Boolean {"), vm.indexOf("fun rasterMove(sx: Float, sy: Float) {"))
        assertTrue(down.contains("fillTap.down(sx, sy); fillTapLayer = id; rasterMode = 12"))
        // заливка больше не выполняется в момент касания
        assertFalse(down.contains("RasterTool.FILL -> { fillAt(id, sx, sy); true }"))
        assertTrue(vm.contains("if (rasterMode == 12) { fillTap.move(sx, sy); return }"))
        assertTrue(vm.contains("if (rasterMode == 12) fillTapUp()"))
        assertTrue(vm.contains("if (rasterMode == 12) { fillTap.cancel(); fillTapLayer = -1 }"))
        val up = vm.substring(vm.indexOf("private fun fillTapUp() {"), vm.indexOf("fun rasterMove(sx: Float, sy: Float) {"))
        assertTrue(up.contains("if (!fillTap.up() || id < 0 || _rasterTool.value != RasterTool.FILL || _playing.value) return"))
        assertTrue(up.contains("GapPolicy.Action.NEW_DRAWING -> fillInNewDrawing(id, sx, sy)"))
        assertTrue(up.contains("GapPolicy.Action.PROCEED -> fillAt(id, sx, sy)"))
        // жест холста: второй палец отменяет растровый инструмент (заливка не срабатывает при сдвиге/зуме)
        assertTrue(kt("ui/MainScreen.kt").contains("vm.rasterCancel(); cancelled = true; break"))
    }

    // ================================================================ 1. переходы и снятие выделения

    @Test fun easePresetButtonsReplacedByGraphAndMenu() {
        val tl = kt("ui/timeline/TimelinePanel.kt")
        // ряд кнопок пресетов убран у ключей 2D и у ключей времени символа
        assertFalse(tl.contains("for ((e, t) in listOf(com.vibetoon.domain.anim.PadEase"))
        assertFalse(tl.contains("Text(\"Переход:\", fontSize"))
        assertTrue(tl.contains("private fun EaseMenu("))
        assertTrue(tl.contains("EaseMenu(enabled = !playing, current = curEase, options = PAD_EASES) { vm.padSetSelectedEase(it) }"))
        assertTrue(tl.contains("EaseMenu(enabled = !playing, current = -1, options = TIME_EASES) { vm.setTimeKeyEase(tkInst, it) }"))
        assertTrue(tl.contains("onClick = vm::padOpenCurveEditor"))
        assertTrue(tl.contains("Text(\"Переход: График…\""))
        assertTrue(tl.contains("vm.openTimeKeysCurveEditor(tkInst)"))
    }

    @Test fun deselectIsFirstAndEmptyTapDeselects() {
        val tl = kt("ui/timeline/TimelinePanel.kt")
        val bar = tl.substring(tl.indexOf("if (!collapsed && padBeta && padKeySel.isNotEmpty()) Row("))
        val first = bar.indexOf("OutlinedButton(")
        assertEquals("«Снять выделение» - первая кнопка", bar.indexOf("OutlinedButton(onClick = vm::padClearKeySel"), first)
        // тап по пустому месту строки контроллера и общей полосы снимает выделение
        assertTrue(tl.contains("else { vm.padClearKeySel(); vm.scrubTo("))
        assertTrue(tl.contains("if (hit != null && groupRow != null) vm.padTapKey(groupRow, hit) else vm.padClearKeySel()"))
        // общая кнопка «✕ Снять выделение» ключей снимает и ключи 2D
        val vm = kt("ui/MainViewModel.kt")
        val clear = vm.substring(vm.indexOf("fun clearKeySelection() {"))
        assertTrue(clear.substring(0, clear.indexOf("\n    }\n")).contains("_padKeySel.value = emptySet()"))
    }

    @Test fun selectedKeyRingIsBrightAndKeysUseControllerColours() {
        val tl = kt("ui/timeline/TimelinePanel.kt")
        assertTrue(tl.contains("private val PAD_SEL_COLOR = Color(0xFFFFC400)"))
        val draw = tl.substring(tl.indexOf("private fun DrawScope.drawPadKey("), tl.indexOf("private fun DrawScope.drawDiamond("))
        assertTrue(draw.contains("drawCircle(Color.Black.copy(alpha = 0.6f), rs, c, style = selOut)"))
        assertTrue(draw.contains("drawCircle(PAD_SEL_COLOR, rs, c, style = selIn)"))
        assertTrue(draw.contains("drawArc(Color(colors[k])"))
        // штрихи - один раз на отрисовку строки, цвета - remember по данным
        assertFalse(draw.contains("Stroke("))
        assertTrue(tl.contains("val groupColors = remember(padList, groupRow)"))
        assertTrue(tl.contains("val colors = remember(row, pads) { com.vibetoon.domain.anim.PadTlRows.frameColors(row, pads) }"))
    }

    @Test fun rowTapTogglesAndWindowScales() {
        val ov = kt("ui/ParamPadOverlay.kt")
        assertTrue(ov.contains(".combinedClickable(onClick = { vm.padToggleFold(q.id) }, onDoubleClick = onEdit, onLongClick = onEdit)"))
        // 0.8.23: ширина 252 dp x масштаб, ограниченный шириной экрана (PadWin.fit) - Release0823Test
        assertTrue(ov.contains("val w = com.vibetoon.domain.anim.PadWin.BASE_W * fitScale"))
        assertTrue(ov.contains("androidx.compose.ui.unit.Density(outerDensity.density * fitScale, outerDensity.fontScale)"))
        assertTrue(ov.contains("CompositionLocalProvider(LocalDensity provides scaled)"))
        assertTrue(ov.contains("vm.padSetWinScale(winScale - 0.1f)") && ov.contains("vm.padSetWinScale(winScale + 0.1f)"))
        val vm = kt("ui/MainViewModel.kt")
        val f = vm.substring(vm.indexOf("fun padSetWinScale(v: Float) {"))
        val body = f.substring(0, f.indexOf("\n    }\n"))
        assertTrue(body.contains("PadWin.scale(v)"))
        assertFalse("только вид: без Undo и «.tsproj»", body.contains("checkpoint(") || body.contains("markDirty()"))
        val tl = kt("ui/timeline/TimelinePanel.kt")
        assertTrue(tl.contains("Text(\"2D\", modifier = Modifier.padding(start = 4.dp).weight(1f).clickable { vm.padTlToggle(com.vibetoon.domain.anim.PadTlRows.GROUP_ID) }"))
    }

    // ================================================================ 6. переводы и документы

    @Test fun translationsAndDocs() {
        val table = kt("ui/i18n/I18nTable.kt")
        for (s in listOf("Размер окна", "Пресеты перехода", "Переход: График…", "Ползунок с центром: −1..0..1", "Ползунок с центром",
                "Нейтраль в центре, формы влево (−1) и вправо (+1) - как HEART_EYES или брови в Live2D")) assertTrue(s, table.contains("\"$s\""))
        val zh = file("src/main/res/values-zh-rCN/strings.xml").readText()
        val ja = file("src/main/res/values-ja/strings.xml").readText()
        val en = file("src/main/res/values-en/strings.xml").readText()
        assertTrue(en.contains("Transition presets") && en.contains("Window size"))
        assertTrue(zh.contains("过渡预设") && zh.contains("窗口大小"))
        assertTrue(ja.contains("遷移プリセット") && ja.contains("ウィンドウサイズ"))
        for (d in listOf("CHANGELOG_RU.md", "RELEASE_NOTES_RU.md", "SPRINT_SETTINGS_RU.md")) assertTrue(d, doc(d).contains("0.8.16"))
        assertTrue(doc("testing/TESTING_GUIDE_RU.md").contains("## 151. 0.8.16"))
        assertTrue(doc("CHANGELOG_RU.md").contains("Резервная копия вручную"))
    }
}
