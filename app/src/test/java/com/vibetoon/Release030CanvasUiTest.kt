package com.vibetoon

import com.vibetoon.domain.project.CanvasPreview
import com.vibetoon.domain.project.DrawingInsert
import com.vibetoon.domain.project.ProjectMath
import com.vibetoon.domain.ui.SelectionFrameVisibility
import com.vibetoon.domain.ui.UiScale
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.3.0: автоподгонка импорта под холст (одна функция для картинок и видео), рамка выделения при рисовании,
 * масштаб интерфейса (пределы по устройству и ориентации, области касания), превью холста нового проекта.
 */
class Release030CanvasUiTest {
    // ---------------------------------------------------------------- автоподгонка

    @Test fun portraitMediaInLandscapeCanvasIsPillarboxed() {
        val r = ProjectMath.fitInside(1080, 1920, 1920, 1080)
        assertEquals(1080f, r[3], 1e-3f)
        assertEquals(607.5f, r[2], 1e-3f)
        assertEquals((1920f - 607.5f) / 2f, r[0], 1e-3f)
        assertEquals(0f, r[1], 0f)
    }

    @Test fun landscapeMediaInPortraitCanvasIsLetterboxed() {
        val r = ProjectMath.fitInside(1920, 1080, 1080, 1920)
        assertEquals(1080f, r[2], 0f)
        assertEquals(607.5f, r[3], 1e-3f)
        assertEquals(0f, r[0], 0f)
        assertEquals((1920f - 607.5f) / 2f, r[1], 1e-3f)
    }

    @Test fun sameAspectFillsCanvasExactly() {
        assertArrayEquals(floatArrayOf(0f, 0f, 1920f, 1080f), ProjectMath.fitInside(1280, 720, 1920, 1080), 0f)
        assertArrayEquals(floatArrayOf(0f, 0f, 1920f, 1080f), ProjectMath.fitInside(3840, 2160, 1920, 1080), 0f)
    }

    @Test fun fitAlwaysStaysInsideCanvasAndKeepsAspect() {
        val sizes = listOf(1, 3, 7, 64, 99, 640, 1081, 1920, 4095, 8192)
        val canvases = listOf(16 to 16, 1920 to 1080, 1080 to 1920, 4096 to 64, 64 to 4096, 333 to 777)
        for (sw in sizes) for (sh in sizes) for ((cw, ch) in canvases) {
            val r = ProjectMath.fitInside(sw, sh, cw, ch)
            val tag = "$sw×$sh в $cw×$ch"
            assertTrue(tag, r[0] >= -1e-3f && r[1] >= -1e-3f)
            assertTrue(tag, r[0] + r[2] <= cw + 1e-2f && r[1] + r[3] <= ch + 1e-2f)
            assertTrue("$tag: упирается хотя бы в одну сторону", kotlin.math.abs(r[2] - cw) < 1e-2f || kotlin.math.abs(r[3] - ch) < 1e-2f)
            assertEquals(tag, sw.toDouble() / sh, r[2].toDouble() / r[3], sw.toDouble() / sh * 1e-3)
            assertEquals("$tag: по центру X", cw / 2f, r[0] + r[2] / 2f, 1e-2f)
            assertEquals("$tag: по центру Y", ch / 2f, r[1] + r[3] / 2f, 1e-2f)
        }
    }

    @Test fun brokenSizesGiveEmptyRectInsteadOfNaN() {
        for ((sw, sh, cw, ch) in listOf(listOf(0, 10, 100, 100), listOf(10, -1, 100, 100), listOf(10, 10, 0, 100), listOf(10, 10, 100, -5))) {
            val r = ProjectMath.fitInside(sw, sh, cw, ch)
            assertArrayEquals(floatArrayOf(0f, 0f, 0f, 0f), r, 0f)
        }
    }

    @Test fun drawingInsertUsesTheSameFit() {
        for ((sw, sh) in listOf(400 to 100, 100 to 400, 10 to 10, 1920 to 1080)) {
            val a = ProjectMath.fitInside(sw, sh, 300, 200)
            val b = DrawingInsert.fitRect(sw, sh, 300, 200)
            assertArrayEquals(floatArrayOf(a[0], a[1], a[0] + a[2], a[1] + a[3]), b, 0f)
        }
    }

    @Test fun importPathsUseOneFitFunction() {
        val vm = File("src/main/java/com/vibetoon/ui/MainViewModel.kt").readText()
        // картинка, видео, вставка из библиотеки - ProjectMath.fitInside без своего коэффициента
        assertTrue(Regex("ProjectMath\\.fitInside\\([^)]*\\)").findAll(vm).count() >= 3)
        assertFalse(Regex("ProjectMath\\.fitInside\\([^)]*0\\.8f").containsMatchIn(vm))
    }

    // ---------------------------------------------------------------- рамка выделения

    @Test fun frameHiddenOnlyWhilePaintingWithSettingOn() {
        val q = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
        assertTrue(SelectionFrameVisibility.quads(q, hideWhilePainting = false, paintToolActive = true) === q)
        assertTrue(SelectionFrameVisibility.quads(q, hideWhilePainting = true, paintToolActive = false) === q)
        assertNull(SelectionFrameVisibility.quads(q, hideWhilePainting = true, paintToolActive = true))
        assertNull(SelectionFrameVisibility.quads(FloatArray(0), false, false))
        assertNull(SelectionFrameVisibility.quads(null, false, false))
    }

    @Test fun frameSettingIsVisualOnlyAndPersisted() {
        val vm = File("src/main/java/com/vibetoon/ui/MainViewModel.kt").readText()
        // рамка уходит в GPU только через фильтр; само выделение (frameQuads) не теряется и возвращается при смене инструмента
        assertTrue(vm.contains("SelectionFrameVisibility.quads(frameQuads, hideFramePainting, _paintTool.value != null)"))
        assertTrue(vm.contains("_paintTool.collect { applySelectionFrame() }"))
        val theme = File("src/main/java/com/vibetoon/ui/theme/AppTheme.kt").readText()
        assertTrue(theme.contains("putBoolean(com.vibetoon.domain.ui.SelectionFrameVisibility.PREF, hideFramePainting)"))
        assertTrue("сброс отображения", theme.contains("hideFramePainting = false"))
        assertTrue("reload после импорта копии", theme.contains("hideFramePainting = p.getBoolean(com.vibetoon.domain.ui.SelectionFrameVisibility.PREF, false)"))
    }

    // ---------------------------------------------------------------- масштаб интерфейса

    @Test fun scaleLimitsDependOnDeviceAndOrientation() {
        assertEquals(85..120, UiScale.range(tablet = false, landscape = false))
        assertEquals(80..110, UiScale.range(tablet = false, landscape = true))
        assertEquals(90..125, UiScale.range(tablet = true, landscape = true))
        assertEquals(1.2f, UiScale.effective(125, 411, 891), 1e-6f)    // телефон, портрет: потолок 120
        assertEquals(1.1f, UiScale.effective(125, 891, 411), 1e-6f)    // тот же телефон боком: 110
        assertEquals(0.85f, UiScale.effective(80, 411, 891), 1e-6f)
        assertEquals(0.8f, UiScale.effective(80, 891, 411), 1e-6f)
        assertEquals(1.25f, UiScale.effective(125, 1280, 800), 1e-6f)  // планшет
        assertEquals(0.9f, UiScale.effective(80, 800, 1280), 1e-6f)
    }

    @Test fun smallScreensCannotBeUpscaledIntoOverlap() {
        // 360 dp: после 1.2 осталось бы 300 dp < 320 - масштаб ограничен 110 % (360/320 = 1.125 -> шаг 5)
        assertEquals(1.1f, UiScale.effective(120, 360, 740), 1e-6f)
        // совсем узкое окно (разделённый экран): увеличение запрещено, 100 % остаётся
        assertEquals(1f, UiScale.effective(120, 300, 600), 1e-6f)
        // а уменьшение разрешено всегда
        assertEquals(0.85f, UiScale.effective(85, 300, 600), 1e-6f)
        for (w in 200..2000 step 37) for (h in 200..2000 step 53) for (pct in listOf(80, 100, 125)) {
            val s = UiScale.effective(pct, w, h)
            val smallest = minOf(w, h)
            if (s > 1f) assertTrue("$w×$h $pct", smallest / s >= UiScale.MIN_LAYOUT_DP - 1e-3f)
        }
    }

    @Test fun storedScaleIsSanitized() {
        assertEquals(100, UiScale.sanitize(0))
        assertEquals(100, UiScale.sanitize(-50))
        assertEquals(100, UiScale.sanitize(100000))
        assertEquals(125, UiScale.sanitize(190))
        assertEquals(80, UiScale.sanitize(55))
        assertEquals(105, UiScale.sanitize(103))
        assertEquals(1f, UiScale.effective(110, 0, 900), 0f)
        assertEquals(1f, UiScale.effective(110, 400, -1), 0f)
    }

    @Test fun touchTargetsStayAtLeast48RealDp() {
        assertEquals(48f, UiScale.minTouchDp(1f), 0f)
        assertEquals(48f, UiScale.minTouchDp(1.25f), 0f)
        assertEquals(60f, UiScale.minTouchDp(0.8f), 0f)
        assertTrue(UiScale.minTouchDp(0.85f) * 0.85f >= 48f)
        assertEquals(48f, UiScale.minTouchDp(Float.NaN), 0f)
        assertEquals(48f, UiScale.minTouchDp(0f), 0f)
        assertEquals(500, UiScale.scaledDp(600, 1.2f))
        assertEquals(600, UiScale.scaledDp(600, 0f))
    }

    @Test fun scaleIsAppliedConsistentlyAndPersisted() {
        val act = File("src/main/java/com/vibetoon/MainActivity.kt").readText()
        // плотность и размер окна в dp меняются вместе, иначе раскладки по ширине окна наезжали бы друг на друга
        assertTrue(act.contains("LocalDensity provides scaledDensity"))
        assertTrue(act.contains("LocalConfiguration provides scaledCfg"))
        assertTrue(act.contains("LocalMinimumInteractiveComponentSize provides com.vibetoon.domain.ui.UiScale.minTouchDp(uiScale).dp"))
        val theme = File("src/main/java/com/vibetoon/ui/theme/AppTheme.kt").readText()
        assertTrue(theme.contains("putInt(com.vibetoon.domain.ui.UiScale.PREF, com.vibetoon.domain.ui.UiScale.sanitize(uiScalePercent))"))
        assertTrue("ключ в Manual Backup с первого запуска", theme.contains("init { if (!p.contains(com.vibetoon.domain.ui.UiScale.PREF)) saveRelease030() }"))
    }

    // ---------------------------------------------------------------- превью холста

    @Test fun previewKeepsAspectAndCenters() {
        val r = CanvasPreview.rect(1920, 1080, 300f, 120f)
        assertTrue(r.valid); assertFalse(r.clamped)
        assertEquals(1920.0 / 1080, (r.w / r.h).toDouble(), 1e-3)
        assertEquals(150f, r.x + r.w / 2f, 1e-3f); assertEquals(60f, r.y + r.h / 2f, 1e-3f)
        assertTrue(r.w <= 300f && r.h <= 120f)
        val p = CanvasPreview.rect(1080, 1920, 300f, 120f)
        assertTrue("портрет упирается в высоту", p.h > p.w)
        assertEquals(1080.0 / 1920, (p.w / p.h).toDouble(), 1e-3)
    }

    @Test fun previewUpdatesWithPresetsAndInput() {
        val a = CanvasPreview.rect(1920, 1080, 300f, 120f)
        val b = CanvasPreview.rect(1080, 1080, 300f, 120f)
        val c = CanvasPreview.rect(1080, 1350, 300f, 120f)
        assertTrue(a.w > b.w && b.w > c.w)
        assertEquals(b.w, b.h, 1e-3f)
    }

    @Test fun previewSurvivesBadInput() {
        for ((w, h) in listOf(null to 1080, 1920 to null, 0 to 100, 100 to 0, -5 to 100, null to null)) {
            val r = CanvasPreview.rect(w, h, 300f, 120f)
            assertFalse(r.valid)
            assertEquals("нейтральный квадрат", r.w, r.h, 1e-3f)
            assertTrue(r.w > 0f && r.x >= 0f && r.y >= 0f)
        }
        assertFalse(CanvasPreview.rect(100, 100, 0f, 100f).valid)
        assertFalse(CanvasPreview.rect(100, 100, Float.NaN, 100f).valid)
        assertNull(CanvasPreview.parse(""))
        assertNull(CanvasPreview.parse("abc"))
        assertNull(CanvasPreview.parse("0"))
        assertNull(CanvasPreview.parse("-1"))
        assertNull(CanvasPreview.parse("99999999999999"))
        assertEquals(1920, CanvasPreview.parse(" 1920 "))
    }

    @Test fun extremeAspectsStayVisible() {
        val thin = CanvasPreview.rect(1, 4096, 300f, 120f)
        assertTrue(thin.valid); assertTrue(thin.clamped)
        assertTrue(thin.w >= CanvasPreview.MIN_SIDE_PX * 0.92f - 1e-3f)
        val flat = CanvasPreview.rect(Int.MAX_VALUE, 1, 300f, 120f)
        assertTrue(flat.h > 0f && flat.w <= 300f && flat.x >= 0f)
        assertTrue(flat.w.isFinite() && flat.h.isFinite())
    }

    @Test fun orientationLabel() {
        assertEquals("Ландшафт", CanvasPreview.orientation(1920, 1080))
        assertEquals("Портрет", CanvasPreview.orientation(1080, 1920))
        assertEquals("Квадрат", CanvasPreview.orientation(512, 512))
        assertNull(CanvasPreview.orientation(null, 5))
    }
}
