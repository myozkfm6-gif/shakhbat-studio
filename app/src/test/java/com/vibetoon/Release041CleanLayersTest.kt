package com.vibetoon

import com.vibetoon.domain.anim.CurveHit
import com.vibetoon.domain.render.LayerTransform
import com.vibetoon.domain.render.SceneBuilder
import com.vibetoon.domain.tutorial.CoachMenuTargets
import com.vibetoon.domain.ui.CleanDrawLayout
import com.vibetoon.domain.ui.CleanLayersSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.4.1: рисование поверх чистого холста - ползунки в одной строке с панелью на телефоне в альбомной ориентации,
 * понятная кнопка «Слой для рисования», крупная панель слоёв как в ibisPaint; стрелки графика без задержки;
 * урок «Типы слоёв и слой Камера» (сцена в кадре едет в обратную сторону - логика камеры).
 */
class Release041CleanLayersTest {
    private fun root(): File = listOf(File("src/main/java/com/vibetoon"), File("app/src/main/java/com/vibetoon")).first { it.isDirectory }
    private fun kt(path: String) = File(root(), path).readText()

    // ---- ползунки в строке с панелью

    @Test fun phoneLandscapePutsSlidersInTheBarRow() {
        for ((w, h) in listOf(800f to 360f, 640f to 320f, 915f to 412f, 780f to 360f)) {
            val s = CleanDrawLayout.of(w, h, false)
            assertTrue("$w×$h: ползунки в строке с панелью", s.slidersInline)
            assertTrue("$w×$h: ширина ${s.inlineSliderDp}", s.inlineSliderDp >= CleanDrawLayout.INLINE_MIN_DP && s.inlineSliderDp <= CleanDrawLayout.INLINE_MAX_DP)
            val b = CleanDrawLayout.boxes(s)
            val bar = b["bar"]!!; val size = b["sliders:size"]!!; val op = b["sliders:opacity"]!!
            assertFalse(b.containsKey("sliders"))
            assertTrue("размер слева от панели", size.r <= bar.l && op.l >= bar.r)
            assertTrue("по высоте - внутри строки панели", size.t >= bar.t && size.b <= bar.b && op.t >= bar.t && op.b <= bar.b)
            for (x in listOf(size, op, bar)) assertTrue("$w×$h: $x за краем", x.inside(w, h))
            assertTrue("касание не меньше 44 dp", size.b - size.t >= CleanDrawLayout.MIN_TOUCH_DP)
            assertEquals(s.inlineSliderDp, CleanDrawLayout.slidersWidth(s))
            // холсту больше места: снизу занята только строка панели
            val stacked = s.copy(slidersInline = false, inlineSliderDp = 0f)
            assertEquals(CleanDrawLayout.SLIDERS_H_DP + CleanDrawLayout.GAP_DP, stacked.bottomReserveDp - s.bottomReserveDp, 0.01f)
        }
    }

    @Test fun portraitTabletAndSimplifiedKeepTheOldRow() {
        for ((w, h) in listOf(360f to 800f, 412f to 915f, 320f to 640f, 1024f to 768f, 1280f to 800f, 768f to 1024f)) {
            val s = CleanDrawLayout.of(w, h, false)
            assertFalse("$w×$h", s.slidersInline)
            assertTrue(CleanDrawLayout.boxes(s).containsKey("sliders"))
        }
        val simple = CleanDrawLayout.of(800f, 360f, true)
        assertFalse(simple.slidersInline || simple.showSliders)
    }

    @Test fun overlayDrawsInlineSlidersAndRegistersTargets() {
        val o = kt("ui/shell/CleanDrawOverlay.kt")
        assertTrue(o.contains("spec.slidersInline"))
        assertTrue(o.contains("coachTarget(\"clean:sliders:opacity\")") || o.contains("\"clean:sliders:opacity\""))
        assertTrue(CoachMenuTargets.CLEAN_DRAW.containsAll(listOf("clean:sliders:opacity", "clean:addlayer")))
    }

    // ---- панель слоёв

    @Test fun rowsAndButtonsAreBigEnough() {
        for (t in listOf(false, true)) {
            assertTrue(CleanLayersSpec.rowDp(t) >= 56f)
            assertTrue(CleanLayersSpec.thumbDp(t) >= 44f && CleanLayersSpec.thumbDp(t) < CleanLayersSpec.rowDp(t))
        }
        assertTrue(CleanLayersSpec.rowDp(true) > CleanLayersSpec.rowDp(false))
        assertTrue(CleanLayersSpec.BUTTON_DP >= CleanDrawLayout.MIN_TOUCH_DP)
    }

    @Test fun addDrawingLayerIsFirstAndNamedPlainly() {
        assertEquals(CleanLayersSpec.Add.DRAWING, CleanLayersSpec.ADD.first())
        assertEquals("Слой для рисования", CleanLayersSpec.addTitle(CleanLayersSpec.Add.DRAWING))
        for (a in CleanLayersSpec.ADD) {
            val t = CleanLayersSpec.addTitle(a) + " " + CleanLayersSpec.addHint(a)
            assertFalse("без «пиксельного»: $t", t.contains("иксел"))
        }
        // и в быстром меню ⊕ обычной вкладки «Слои»
        val shell = kt("ui/shell/EditorShell.kt")
        assertFalse(shell.contains("Text(\"Пиксельный\")"))
        val menu = shell.indexOf("Text(\"Слой для рисования\") }, onClick = { addMenu = false; vm.addPaintLayer() }")
        assertTrue(menu > 0 && menu < shell.indexOf("Text(\"Покадровая анимация (лесенка)\")"))
    }

    @Test fun groupsHaveNoMergeOrClear() {
        assertEquals(CleanLayersSpec.ACTIONS, CleanLayersSpec.actionsFor(false))
        val g = CleanLayersSpec.actionsFor(true)
        assertFalse(CleanLayersSpec.Action.MERGE_DOWN in g || CleanLayersSpec.Action.CLEAR in g)
        assertTrue(CleanLayersSpec.Action.DELETE in g && CleanLayersSpec.Action.UP in g)
    }

    @Test fun opacityStepClampsAndSurvivesNaN() {
        assertEquals(0.51f, CleanLayersSpec.opacityStep(0.5f, 1), 1e-6f)
        assertEquals(0.49f, CleanLayersSpec.opacityStep(0.5f, -1), 1e-6f)
        assertEquals(1f, CleanLayersSpec.opacityStep(1f, 1), 0f)
        assertEquals(0f, CleanLayersSpec.opacityStep(0f, -1), 0f)
        assertEquals(0.99f, CleanLayersSpec.opacityStep(Float.NaN, -1), 1e-6f)
        assertEquals(1f, CleanLayersSpec.opacityStep(7f, 0), 0f)
        assertEquals("50%", CleanLayersSpec.percent(0.5f))
        assertEquals("100%", CleanLayersSpec.percent(Float.NaN))
    }

    @Test fun friendlyTypes() {
        assertEquals("Покадровый", CleanLayersSpec.friendlyType("Картинка", true))
        assertEquals("Рисунок", CleanLayersSpec.friendlyType("Картинка", false))
        assertEquals("Рисунок", CleanLayersSpec.friendlyType("Пиксели", false))
        assertEquals("Папка", CleanLayersSpec.friendlyType("Группа", false))
        assertEquals("Камера", CleanLayersSpec.friendlyType("Камера", false))
    }

    @Test fun panelFitsTheScreen() {
        for ((w, h) in listOf(320f to 640f, 360f to 800f, 800f to 360f, 640f to 320f, 1024f to 768f, 1280f to 800f)) {
            val s = CleanDrawLayout.of(w, h, false)
            val pw = CleanLayersSpec.panelWidth(s)
            assertTrue("$w×$h: $pw", pw > 0f && CleanDrawLayout.EDGE_DP + pw + CleanDrawLayout.bottomPanelEndInset(s) <= w + 0.01f)
            assertTrue(pw <= CleanLayersSpec.SIDE_PANEL_MAX_DP)
        }
        assertTrue("планшет - не шире 480 dp", CleanLayersSpec.panelWidth(CleanDrawLayout.of(1280f, 800f, false)) <= 480f)
        assertTrue("телефон в портрете - не шире 420 dp", CleanLayersSpec.panelWidth(CleanDrawLayout.of(412f, 915f, false)) <= 420f)
    }

    @Test fun lowLandscapePutsControlsBesideTheList() {
        for ((w, h) in listOf(800f to 360f, 640f to 320f, 915f to 412f)) {
            val s = CleanDrawLayout.of(w, h, false)
            val ph = CleanDrawLayout.layersHeight(s)
            assertTrue("$w×$h: высота $ph - управление рядом", CleanLayersSpec.sideBySide(ph, false))
            assertTrue("$w×$h: видно строк ${CleanLayersSpec.visibleRows(ph, false)} при высоте $ph", CleanLayersSpec.visibleRows(ph, false) >= 1)
            // список и колонка управления помещаются в ширину карточки
            assertTrue(CleanLayersSpec.panelWidth(s) - CleanLayersSpec.SIDE_CONTROLS_DP >= 200f)
        }
        for ((w, h, t) in listOf(Triple(360f, 800f, false), Triple(412f, 915f, false), Triple(768f, 1024f, true), Triple(1280f, 800f, true))) {
            val s = CleanDrawLayout.of(w, h, false)
            val ph = CleanDrawLayout.layersHeight(s)
            assertFalse("$w×$h: управление под списком", CleanLayersSpec.sideBySide(ph, t))
            assertTrue("$w×$h: видно строк ${CleanLayersSpec.visibleRows(ph, t)}", CleanLayersSpec.visibleRows(ph, t) >= 2)
        }
    }

    @Test fun panelIsWiredToRealLayerActions() {
        val p = kt("ui/shell/CleanLayersPanel.kt")
        for (s in listOf("vm.addPaintLayer(", "vm.addAnimationLayer(", "vm.addEmptyGroup(", "vm.toggleVisible(l.id)", "vm.selectLayer(l.id)",
            "vm.moveLayerStep(selected, up = true)", "vm.mergeDown(selected)", "vm.clearLayer(selected)", "vm.deleteSelected()",
            "CleanLayersSpec.opacityStep(it.opacity, -1)", "vm.requestThumb(l.id)", "LazyColumn(", "itemsIndexed(rows, key = { _, it -> it.layer.id })",
            "CleanLayersSpec.sideBySide(maxHeight.value + CleanLayersSpec.HEADER_DP, tablet)"))
            assertTrue(s, p.contains(s))
        assertTrue(kt("ui/shell/EditorShell.kt").contains("layers = { tablet -> CleanLayersPanel(vm, tablet) }"))
        assertTrue(kt("ui/shell/CleanDrawOverlay.kt").contains("CleanLayersSpec.panelWidth(spec)"))
    }

    // ---- стрелки графика

    @Test fun curveNodeIsSelectedOnTouchDown() {
        assertEquals(3, CurveHit.selectedOnDown(1, CurveHit.Target(CurveHit.Kind.NODE, 3)))
        assertEquals(2, CurveHit.selectedOnDown(2, CurveHit.Target(CurveHit.Kind.HANDLE_OUT, 2)))
        assertEquals(1, CurveHit.selectedOnDown(1, null))
        val nodes = listOf(CurveHit.P(0f, 100f), CurveHit.P(50f, 50f), CurveHit.P(100f, 0f))
        val hit = CurveHit.pick(nodes, 0, null, null, CurveHit.P(52f, 49f), 26f, 10f)
        assertEquals(1, CurveHit.selectedOnDown(0, hit))
        val ed = kt("ui/timeline/CurveEditor.kt")
        val down = ed.indexOf("sel = CurveHit.selectedOnDown(sel, hit)")
        assertTrue("выбор при касании - до ожидания сдвига/долгого нажатия", down > 0 && down < ed.indexOf("val slop = viewConfiguration.touchSlop"))
        assertFalse(ed.contains("animateFloatAsState"))
    }

    // ---- камера и урок

    @Test fun movingTheCameraRightShiftsTheSceneLeft() {
        val w = 1000; val h = 600
        val still = SceneBuilder.cameraView(LayerTransform(), w, h)
        assertEquals(500f, still.applyX(500f, 300f), 0.01f)
        val right = SceneBuilder.cameraView(LayerTransform(dx = 100f), w, h)
        assertEquals("центр сцены уехал влево", 400f, right.applyX(500f, 300f), 0.01f)
        val up = SceneBuilder.cameraView(LayerTransform(dy = -50f), w, h)
        assertEquals("камера вверх - сцена вниз", 350f, up.applyY(500f, 300f), 0.01f)
        val zoom = SceneBuilder.cameraView(LayerTransform(scaleX = 2f, scaleY = 2f), w, h)
        assertEquals("приближение - крупнее от центра", 700f, zoom.applyX(600f, 300f), 0.01f)
    }

    @Test fun layerTypesLessonSitsRightAfterDrawing() {
        val tut = kt("ui/projects/TutorialsScreen.kt")
        val titles = Regex("""Tutorial\(\s*"([^"]+)", "([^"]+)"""").findAll(tut).map { it.groupValues[1] }.toList()
        assertEquals("Рисование", titles[1])
        assertEquals("Типы слоёв и слой Камера", titles[2])
        val from = tut.indexOf("\"Типы слоёв и слой Камера\"")
        val block = tut.substring(from, tut.indexOf("Tutorial(\n        \"Ключи и графики\""))
        for (s in listOf("«Слой для рисования»", "«Покадровая анимация (лесенка)»", "«Векторный»", "«Группа»", "«Создать символ»", "«Добавить маску слоя»",
            "«Clip»", "«Слой-путь (Path)»", "«Слой костей (Bones)»", "«Transform Layer (null)»", "«Камера (Pan & Zoom)»",
            "сцена в кадре едет влево", "не ошибка и не инверсия", "«◆ Add Key»"))
            assertTrue("урок: $s", block.contains(s))
        // подсказка камеры в «Свойствах» и в сообщении при добавлении
        assertTrue(kt("ui/inspector/InspectorPanel.kt").contains("vm.layerType(s.id) == \"Камера\""))
        assertTrue(kt("ui/MainViewModel.kt").contains("Сцена в кадре едет в обратную сторону - так работает камера"))
        // уроки о новом: панель слоёв на чистом холсте и авто-длина таймлайна
        assertTrue(tut.contains("coach = \"clean:addlayer\""))
        assertTrue(tut.contains("«Длительность и FPS» → «Авто-длина таймлайна»"))
    }
}
