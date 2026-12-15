package com.vibetoon

import com.vibetoon.domain.anim.Effect
import com.vibetoon.domain.anim.EffectMath
import com.vibetoon.domain.anim.EffectRecordCache
import com.vibetoon.domain.ui.AngleBadgePlacement
import com.vibetoon.domain.ui.BrushPickerSpec
import com.vibetoon.domain.ui.CleanDrawLayout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.7.2: портрет телефона - окно «Кисти» не перекрывает кнопки угла (кисть, выход из полного экрана) своим «×»,
 * бейдж угла поворота холста встаёт ниже панелей поверх холста; финальная проверка версий и документов.
 */
class Release072Test {

    private fun src(path: String) = File("src/main/java/com/vibetoon/$path").readText()

    private fun intersects(a: FloatArray, b: FloatArray) = a[0] < b[2] && b[0] < a[2] && a[1] < b[3] && b[1] < a[3]

    private val phonesPortrait = listOf(320f to 640f, 360f to 640f, 360f to 780f, 375f to 667f, 393f to 852f, 412f to 915f, 430f to 932f, 480f to 854f)
    private val others = listOf(800f to 360f, 640f to 320f, 915f to 412f, 1280f to 800f, 800f to 1280f, 600f to 960f, 1024f to 768f)

    private fun corner(w: Float) = floatArrayOf(w - CleanDrawLayout.CORNER_W_DP, 0f, w, CleanDrawLayout.CORNER_H_DP)

    // ---------------------------------------------------------------- 1. окно «Кисти» и кнопки угла

    @Test fun brushPickerNeverCoversCornerButtonsOnPortraitPhones() {
        for ((w, h) in phonesPortrait) {
            val l = BrushPickerSpec.layout(w, h, CleanDrawLayout.CORNER_W_DP, CleanDrawLayout.CORNER_H_DP)
            val card = BrushPickerSpec.cardRect(w, h, l)
            assertFalse("$w×$h окно под кнопками угла", intersects(card, corner(w)))
            // «×» окна (44 dp в правом верхнем углу карточки, поля 10 dp) - отдельная зона касания, не под кисть/стрелки
            val close = floatArrayOf(card[2] - 10f - BrushPickerSpec.MIN_TOUCH_DP, card[1] + 10f, card[2] - 10f, card[1] + 10f + BrushPickerSpec.MIN_TOUCH_DP)
            assertFalse("$w×$h «×» под кнопками угла", intersects(close, corner(w)))
            assertTrue("$w×$h «×» ниже кнопок угла с зазором", close[1] >= CleanDrawLayout.EDGE_DP + CleanDrawLayout.CORNER_BUTTON_DP + 4f)
            // окно по-прежнему во всю ширину телефона и достаточно высокое для списка и ползунков
            assertEquals("$w×$h ширина", minOf(w - 2 * BrushPickerSpec.EDGE_DP, BrushPickerSpec.MAX_NARROW_DP), l.widthDp, 0.01f)
            assertTrue("$w×$h высота", l.maxHeightDp >= h - CleanDrawLayout.CORNER_H_DP - 2 * BrushPickerSpec.EDGE_DP - 0.01f && l.maxHeightDp > 400f)
            assertTrue("$w×$h в экране", card[0] >= 0f && card[2] <= w && card[3] <= h - BrushPickerSpec.EDGE_DP + 0.01f)
        }
    }

    @Test fun brushPickerAvoidsCornerOnTabletsAndLandscapeToo() {
        for ((w, h) in others) {
            val l = BrushPickerSpec.layout(w, h, CleanDrawLayout.CORNER_W_DP, CleanDrawLayout.CORNER_H_DP)
            val card = BrushPickerSpec.cardRect(w, h, l)
            assertFalse("$w×$h", intersects(card, corner(w)))
            assertTrue("$w×$h ширина", l.widthDp > 200f && l.widthDp <= w - 2 * BrushPickerSpec.EDGE_DP + 1e-3f)
            assertTrue("$w×$h высота", l.maxHeightDp >= 160f && l.maxHeightDp <= h)
            if (l.sideBySide) assertTrue("$w×$h список", l.listWidthDp < l.widthDp - 160f)
        }
        // низкий ландшафт - две колонки сохраняются
        assertTrue(BrushPickerSpec.layout(800f, 360f, CleanDrawLayout.CORNER_W_DP, CleanDrawLayout.CORNER_H_DP).sideBySide)
        // окно, которое и так кончается левее угла (планшет в портрете), не меняется
        assertEquals(BrushPickerSpec.layout(800f, 1280f), BrushPickerSpec.layout(800f, 1280f, CleanDrawLayout.CORNER_W_DP, CleanDrawLayout.CORNER_H_DP))
        // без зоны угла - прежняя раскладка (обычный режим и старые тесты)
        assertEquals(BrushPickerSpec.layout(360f, 780f), BrushPickerSpec.layout(360f, 780f, 0f, 0f))
        assertEquals(BrushPickerSpec.EDGE_DP, BrushPickerSpec.layout(360f, 780f).topInsetDp, 0f)
    }

    @Test fun brushPickerWiringUsesCornerZone() {
        val picker = src("ui/shell/CleanBrushPicker.kt")
        assertTrue(picker.contains("CleanDrawLayout.CORNER_W_DP") && picker.contains("CleanDrawLayout.CORNER_H_DP"))
        assertTrue(picker.contains("lay.topInsetDp"))
        // кнопки угла и окно в режиме рисования - по-прежнему отдельные цели уроков
        val shell = src("ui/shell/EditorShell.kt")
        assertTrue(shell.contains("coachTarget(\"clean:fullexit\")") && shell.contains("coachTarget(\"clean:draw\")"))
        assertTrue(picker.contains("coachTarget(\"clean:picker\")"))
    }

    // ---------------------------------------------------------------- 2. бейдж угла поворота холста

    private fun badgeTop(cw: Float, ch: Float, bands: List<FloatArray>, left: Float = 0f, top: Float = 0f) =
        AngleBadgePlacement.topPx(left, top, cw, ch, AngleBadgePlacement.HALF_WIDTH_DP, bands,
            AngleBadgePlacement.MIN_TOP_DP, AngleBadgePlacement.GAP_DP, AngleBadgePlacement.HEIGHT_DP)

    @Test fun angleBadgeDropsBelowDrawModeTopRowOnPortraitPhones() {
        for ((w, h) in phonesPortrait) {
            val spec = CleanDrawLayout.of(w, h, false)
            assertFalse(spec.topVertical)
            val e = CleanDrawLayout.EDGE_DP
            val row = floatArrayOf(e, e, e + spec.topRunDp, e + spec.topButtonDp)
            val cornerExit = floatArrayOf(w - e - CleanDrawLayout.CORNER_BUTTON_DP, e, w - e, e + CleanDrawLayout.CORNER_BUTTON_DP)
            val t = badgeTop(w, h, listOf(row, cornerExit))
            val badge = floatArrayOf(w / 2f - AngleBadgePlacement.HALF_WIDTH_DP, t, w / 2f + AngleBadgePlacement.HALF_WIDTH_DP, t + AngleBadgePlacement.HEIGHT_DP)
            assertFalse("$w×$h градусы под кнопками", intersects(badge, row))
            assertFalse("$w×$h градусы под кнопками угла", intersects(badge, cornerExit))
            assertTrue("$w×$h сразу под строкой", t <= row[3] + AngleBadgePlacement.GAP_DP + 0.01f)
        }
    }

    @Test fun angleBadgeIgnoresSidePanelsAndStacksBelowSeveralRows() {
        // ничего сверху - на прежнем месте
        assertEquals(AngleBadgePlacement.MIN_TOP_DP, badgeTop(400f, 700f, emptyList()), 0.001f)
        // колонка кнопок у правого края (низкий ландшафт) и кнопки угла - бейдж по центру остаётся наверху
        val col = floatArrayOf(800f - 50f, 52f, 800f - 6f, 300f)
        assertEquals(AngleBadgePlacement.MIN_TOP_DP, badgeTop(800f, 360f, listOf(col)), 0.001f)
        // строка инструмента и под ней баннер символа - бейдж ниже обоих
        val toolRow = floatArrayOf(6f, 6f, 380f, 62f)
        val banner = floatArrayOf(120f, 60f, 280f, 110f)
        assertEquals(110f + AngleBadgePlacement.GAP_DP, badgeTop(400f, 700f, listOf(banner, toolRow)), 0.001f)
        // рамки в корневых координатах: холст смещён (верхняя панель редактора) - ответ относительно холста
        val shifted = floatArrayOf(6f, 106f, 380f, 162f)
        assertEquals(62f + AngleBadgePlacement.GAP_DP, badgeTop(400f, 700f, listOf(shifted), top = 100f), 0.001f)
        // панель внизу холста (нижняя половина) бейдж не тянет вниз
        assertEquals(AngleBadgePlacement.MIN_TOP_DP, badgeTop(400f, 700f, listOf(floatArrayOf(0f, 600f, 400f, 700f))), 0.001f)
        // мусор не ломает расчёт, бейдж не уходит за холст
        assertEquals(AngleBadgePlacement.MIN_TOP_DP, badgeTop(400f, 700f, listOf(floatArrayOf(Float.NaN, 0f, 1f, 2f), floatArrayOf(1f, 2f))), 0.001f)
        val tall = floatArrayOf(0f, 0f, 400f, 340f)
        val t = badgeTop(400f, 120f, listOf(floatArrayOf(0f, 0f, 400f, 50f), tall))
        assertTrue(t + AngleBadgePlacement.HEIGHT_DP <= 120f + 0.01f && t >= 0f)
    }

    @Test fun angleBadgeWiringReadsPanelBands() {
        val main = src("ui/MainScreen.kt")
        val i = main.indexOf("fun androidx.compose.foundation.layout.BoxScope.CameraAngleBadge")
        assertTrue(i > 0)
        val badge = main.substring(i, main.indexOf("\n}\n", i))
        assertTrue(badge.contains("AngleBadgePlacement.topPx") && badge.contains("CanvasTopBands.bands"))
        assertTrue(badge.contains("resetCameraRotation") && badge.contains("rotateCamera90"))   // тап/долгий тап сохранены
        val overlay = src("ui/shell/CleanDrawOverlay.kt")
        assertEquals("строка и колонка верхних кнопок", 2, Regex("canvasTopBand\\(\"clean:top\"\\)").findAll(overlay).count())
        val shell = src("ui/shell/EditorShell.kt")
        for (k in listOf("corner:exit", "corner:draw", "symbol", "toollabel")) assertTrue(k, shell.contains("canvasTopBand(\"$k\")"))
        // все строки инструментов поверх холста (кисть, перспектива, сетка, кости, растр, Warp, Liquify)
        assertTrue(Regex("canvasTopBand\\(\"toolrow\\d\"\\)").findAll(shell).count() >= 7)
    }


    // ---------------------------------------------------------------- 3. эффекты: записи статичной цепочки без пересборки

    @Test fun staticEffectChainReusesRecordsBetweenFrames() {
        val cache = EffectRecordCache()
        val chain = listOf(EffectMath.create(EffectMath.BLUR)!!, EffectMath.create(EffectMath.GLOW)!!, EffectMath.create(EffectMath.STROKE)!!)
        var calls = 0
        fun at(t: Float, list: List<Effect> = chain, adj: Any? = null) = cache.records(7, list, adj) { calls++; EffectMath.records(list, t) }
        val a = at(0f)
        val b = at(1.5f)   // следующий кадр Play: та же цепочка - те же записи, без сборки
        assertSame(a, b)
        assertEquals(1, calls); assertEquals(1L, cache.hits)
        assertEquals(EffectMath.records(chain, 3f).map { it.toList() }, b.map { it.toList() })
        // правка параметра - новый список (как в fxLayers) - записи пересобираются
        val edited = chain.toMutableList().also { it[0] = it[0].copy(p = it[0].p.mapIndexed { i, v -> if (i == 0) v + 1f else v }) }
        val c = at(2f, edited)
        assertNotSame(b, c); assertEquals(2, calls)
        assertEquals(edited[0].p[0], c[0][1], 0f)
        // цветокоррекция слоя изменилась - тоже пересборка
        at(2f, edited, "adj-1"); assertEquals(3, calls)
        at(2.5f, edited, "adj-1"); assertEquals(3, calls)
        // слой ушёл - запись кэша снимается
        cache.retain(setOf(1, 2)); assertEquals(0, cache.size)
    }

    @Test fun timeDrivenEffectsAreNeverCachedAndKeepTheirClock() {
        val cache = EffectRecordCache()
        for (type in listOf(EffectMath.WAVE, EffectMath.NOISE, EffectMath.SHAKE, EffectMath.RGB_SPLIT, EffectMath.PULSE, EffectMath.DISPLACE, EffectMath.LINE_BOIL)) {
            val chain = listOf(EffectMath.create(EffectMath.BLUR)!!, EffectMath.create(type)!!)
            assertFalse("$type", EffectRecordCache.isStatic(chain))
            val r1 = cache.records(type, chain, null) { EffectMath.records(chain, 0.5f) }
            val r2 = cache.records(type, chain, null) { EffectMath.records(chain, 1.25f) }
            assertNotSame("$type", r1, r2)
        }
        assertEquals(0L, cache.hits)
        // бегущий блик / перелив - со временем только при включённой скорости
        val glow = EffectMath.create(EffectMath.EDGE_GLOW)!!
        val glowRun = glow.copy(p = glow.p.mapIndexed { i, v -> if (i == 5) 1f else v })
        assertEquals(glow.p.getOrElse(5) { 0f } <= 0f, EffectRecordCache.isStatic(listOf(glow)))
        assertFalse(EffectRecordCache.isStatic(listOf(glowRun)))
    }

    @Test fun staticVerdictMatchesShaderRecordsForEveryEffect() {
        // для каждого эффекта (по умолчанию и с каждым параметром на краях): «статичен» - значит запись не зависит от времени
        for (d in EffectMath.DEFS) {
            val base = EffectMath.create(d.type) ?: continue
            val variants = mutableListOf(base)
            d.params.forEachIndexed { i, p ->
                variants += base.copy(p = base.p.mapIndexed { j, v -> if (j == i) p.max else v })
                variants += base.copy(p = base.p.mapIndexed { j, v -> if (j == i) p.min else v })
            }
            for (e in variants) {
                val r1 = EffectMath.records(listOf(e), 0.37f); val r2 = EffectMath.records(listOf(e), 5.91f)
                if (EffectRecordCache.isStatic(listOf(e))) {
                    assertEquals("${d.title} ${e.p}", r1.size, r2.size)
                    for (k in r1.indices) assertArrayEquals("${d.title} ${e.p}", r1[k], r2[k], 0f)
                }
            }
        }
    }

    @Test fun recordCacheIsWiredIntoScreenPathOnly() {
        val vm = src("ui/MainViewModel.kt")
        val fxNow = vm.substring(vm.indexOf("private fun fxNow()"), vm.indexOf("private fun fxRecords("))
        assertTrue(fxNow.contains("fxRecordCache"))
        // экспорт (другой поток) считает записи без кэша экрана
        val exportCall = Regex("fxRecords\\(fxf, adjCopy, anim, pf, st.fps, tqExp\\)").find(vm)
        assertTrue(exportCall != null)
    }

    // ---------------------------------------------------------------- 4. версия и документы

    @Test fun versionAndDocsAre072() {
        val gradle = File("build.gradle.kts").readText()
        // 0.7.3: версия - 0.7.2 или новее (versionCode не меньше 72)
        val code = Regex("versionCode = (\\d+)").find(gradle)!!.groupValues[1].toInt()
        assertTrue(code >= 72)
        val notes = File("../docs/RELEASE_NOTES_RU.md").readText()
        assertTrue(notes.contains("0.7.2"))
        assertTrue(File("../docs/CHANGELOG_RU.md").readText().contains("## 0.7.2"))
        val guide = File("../docs/testing/TESTING_GUIDE_RU.md").readText()
        assertTrue(guide.contains("0.7.2") && guide.contains("бейдж угла"))
        assertTrue(File("../docs/SPRINT_SETTINGS_RU.md").readText().contains("0.7.2"))
    }
}
