package com.vibetoon

import com.vibetoon.domain.paint.ActiveBrush
import com.vibetoon.domain.paint.BrushExtras
import com.vibetoon.domain.paint.BrushMath
import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.paint.BrushPreset
import com.vibetoon.domain.paint.BrushPresets
import com.vibetoon.domain.paint.BrushPreviewPlan
import com.vibetoon.domain.paint.BrushTexture
import com.vibetoon.domain.paint.DabStroker
import com.vibetoon.domain.paint.SandboxLive
import com.vibetoon.domain.paint.StrokeMode
import com.vibetoon.domain.ui.ScrubGesture
import com.vibetoon.domain.ui.TutorialLayout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.3.3: свои кисти на холсте (активная кисть переживает перезапуск, своя кисть берётся по id в актуальной версии,
 * перо тоже сужает концы), мини-превью мазка в списке кистей, живой мазок песочницы без полного пересчёта, ползунки
 * конструктора, которые не меняются от быстрого свайпа, и схема туториала сверху на планшете в портрете.
 */
class Release033BrushTest {
    private val tipTex = BrushTexture(2, 2, byteArrayOf(1, 2, 3, 4))
    private val patTex = BrushTexture(1, 1, byteArrayOf(9))
    private val custom = BrushParams(size = 40f, presetId = "user_ink", color = 0xFF112233.toInt(),
        ext = BrushExtras(startThickness = 0f, startLengthPx = 120f, endThickness = 0.1f, endLengthPx = 80f, tipId = tipTex.id, patternId = patTex.id))

    // ---- ActiveBrush ----

    @Test fun activeBrushRoundTripKeepsExtendedProfile() {
        val back = ActiveBrush.decode(ActiveBrush.encode(custom), eraser = false)
        assertNotNull(back)
        assertEquals("user_ink", back!!.presetId)
        assertEquals(custom.size, back.size, 1e-4f)
        assertEquals(custom.color, back.color)
        assertEquals(120f, back.ext.startLengthPx, 1e-3f)
        assertEquals(80f, back.ext.endLengthPx, 1e-3f)
        assertEquals(0f, back.ext.startThickness, 1e-4f)
        assertEquals(tipTex.id, back.ext.tipId)
        assertEquals(patTex.id, back.ext.patternId)
    }

    @Test fun activeBrushRejectsGarbageMismatchAndOversized() {
        assertNull(ActiveBrush.decode(null, false))
        assertNull(ActiveBrush.decode("", false))
        assertNull(ActiveBrush.decode("{not json", false))
        assertNull(ActiveBrush.decode("{\"format\":\"other\",\"id\":\"marker\",\"params\":{}}", false))
        assertNull(ActiveBrush.decode("[1,2,3]", false))
        // кисть не восстанавливается в ластик и наоборот
        assertNull(ActiveBrush.decode(ActiveBrush.encode(custom), eraser = true))
        val eraser = BrushPresets.erasers.first().params
        assertNull(ActiveBrush.decode(ActiveBrush.encode(eraser), eraser = false))
        assertNotNull(ActiveBrush.decode(ActiveBrush.encode(eraser), eraser = true))
        // запись больше предела не разбирается вовсе
        val huge = ActiveBrush.encode(custom).dropLast(1) + ",\"pad\":\"" + "x".repeat(ActiveBrush.MAX_CHARS) + "\"}"
        assertNull(ActiveBrush.decode(huge, false))
        // повреждённая ссылка на текстуру - запись не принимается (а не кисть без кончика молча)
        assertNull(ActiveBrush.decode(ActiveBrush.encode(custom).replace(tipTex.id, "../evil"), false))
    }

    @Test fun resolveTakesFreshCustomKeepsBuiltinTweaksAndFallsBackForDeleted() {
        val fallback = BrushParams()
        val edited = custom.copy(size = 77f, color = 0xFF000000.toInt())
        val list = listOf(BrushPreset("user_ink", "Ink", edited))
        // своя кисть: свежие параметры из списка, цвет - сохранённый
        val r = ActiveBrush.resolve(custom, list, BrushPresets.brushes, fallback)
        assertEquals(77f, r.size, 0f)
        assertEquals(custom.color, r.color)
        assertEquals("user_ink", r.presetId)
        // удалённая своя кисть: сохранённые настройки, но без ссылки на удалённую
        val gone = ActiveBrush.resolve(custom, emptyList(), BrushPresets.brushes, fallback)
        assertEquals(custom.ext.startLengthPx, gone.ext.startLengthPx, 0f)
        assertEquals(fallback.presetId, gone.presetId)
        // встроенная: подстроенный размер остаётся
        val builtin = BrushPresets.brushes.first().params.copy(size = 333f)
        assertEquals(333f, ActiveBrush.resolve(builtin, list, BrushPresets.brushes, fallback).size, 0f)
        // неизвестный встроенный id - под id по умолчанию
        assertEquals(fallback.presetId, ActiveBrush.resolve(builtin.copy(presetId = "nope"), list, BrushPresets.brushes, fallback).presetId)
        // ничего не сохранено
        assertEquals(fallback, ActiveBrush.resolve(null, list, BrushPresets.brushes, fallback))
        // своя кисть-ластик не подставляется вместо кисти
        val eraserCustom = listOf(BrushPreset("user_ink", "E", edited.copy(mode = StrokeMode.ERASE)))
        assertEquals(fallback.presetId, ActiveBrush.resolve(custom, eraserCustom, BrushPresets.brushes, fallback).presetId)
    }

    // ---- мини-превью ----

    @Test fun previewFitScalesTapersIntoStripAndKeepsMiddleVisible() {
        val big = custom.copy(size = 600f, ext = custom.ext.copy(startLengthPx = 5000f, endLengthPx = 5000f, minSizePx = 300f))
        val f = BrushPreviewPlan.fit(big, 256, 64)
        assertTrue(f.size <= 64 * BrushPreviewPlan.SIZE_FRACTION + 1e-3f)
        val budget = BrushPreviewPlan.pathLength(256, 64) * BrushPreviewPlan.MAX_TAPER_SHARE
        assertTrue(f.ext.startLengthPx + f.ext.endLengthPx <= budget + 1e-2f)
        assertEquals(f.ext.startLengthPx, f.ext.endLengthPx, 1e-2f)                    // пропорция сохранена
        assertTrue(f.ext.minSizePx <= f.size)                                           // мин. толщина масштабируется вместе с кистью
        assertEquals(big.color, f.color); assertEquals(big.ext.tipId, f.ext.tipId)
        // тонкая кисть увеличивается до видимой
        assertTrue(BrushPreviewPlan.fit(BrushParams(size = 1f), 256, 64).size >= BrushPreviewPlan.MIN_PREVIEW_SIZE - 1e-4f)
        // кисть без расширенных параметров не получает их
        assertEquals(BrushExtras.DEFAULT, BrushPreviewPlan.fit(BrushParams(size = 10f), 256, 64).ext)
    }

    @Test fun previewDabsAreDeterministicAndShowTapers() {
        val a = BrushPreviewPlan.dabs(custom, 256, 64)
        val b = BrushPreviewPlan.dabs(custom, 256, 64)
        assertArrayEquals(a, b, 0f)
        assertTrue(a.size >= DabStroker.STRIDE * 10)
        val n = a.size / DabStroker.STRIDE
        val rs = (0 until n).map { a[it * DabStroker.STRIDE + 2] }
        val mid = rs.max()
        assertTrue("начало сужено", rs.first() < mid * 0.5f)
        for (i in 0 until n) {
            val x = a[i * DabStroker.STRIDE]; val y = a[i * DabStroker.STRIDE + 1]
            assertTrue(x in 0f..256f && y in 0f..64f)
        }
    }

    @Test fun previewKeyChangesWithVisibleParamsNotColor() {
        val tex = mapOf(tipTex.id to tipTex, patTex.id to patTex)
        val k = BrushPreviewPlan.key(custom, tex)
        assertEquals(k, BrushPreviewPlan.key(custom.copy(color = 0xFFFF0000.toInt()), tex))
        assertNotEquals(k, BrushPreviewPlan.key(custom.copy(size = 41f), tex))
        assertNotEquals(k, BrushPreviewPlan.key(custom.copy(ext = custom.ext.copy(endLengthPx = 81f)), tex))
        // текстура ещё не загружена - другой ключ (превью перестроится, когда она появится)
        assertNotEquals(k, BrushPreviewPlan.key(custom, emptyMap()))
    }

    // ---- тапер у пера ----

    @Test fun penStrokeTapersByLengthAndPressure() {
        val p = BrushParams(size = 40f, spacing = 0.1f, ext = BrushExtras(startThickness = 0f, startLengthPx = 60f))
        fun firstRadii(pressure: Float): List<Float> {
            val s = DabStroker(p); s.pressureInput = true; s.seed(1)
            val out = ArrayList<Float>()
            fun take(d: FloatArray) { for (i in 0 until d.size / DabStroker.STRIDE) out += d[i * DabStroker.STRIDE + 2] }
            take(s.begin(0f, 0f, pressure, 0L))
            for (i in 1..40) take(s.add(i * 5f, 0f, pressure, i * 16L))
            take(s.end())
            return out
        }
        val full = firstRadii(1f)
        assertTrue("перо: начало сужено", full.first() < full.max() * 0.2f)
        val soft = firstRadii(0.5f)
        assertTrue("нажим тоже уменьшает", soft.max() < full.max())
        assertTrue(soft.first() <= full.first() + 1e-4f)
    }

    // ---- живой мазок песочницы ----

    private fun dab(x: Float) = FloatArray(DabStroker.STRIDE).also { it[0] = x; it[2] = 3f }

    @Test fun liveQueueMergesWhileInFlightAndSeparatesStrokeBoundaries() {
        val q = SandboxLive()
        assertNull(q.next())
        q.queue(dab(1f)); assertFalse("без begin штампы не принимаются", q.hasWork)
        q.begin(reset = true)
        q.queue(dab(1f))
        val r1 = q.next()!!
        assertEquals(SandboxLive.BEGIN or SandboxLive.RESET, r1.flags)
        assertEquals(1, r1.count)
        // пока запрос в пути, новые штампы копятся и уходят одним запросом
        q.queue(dab(2f)); q.queue(dab(3f))
        assertNull(q.next())
        assertTrue(q.inFlight)
        q.done()
        val r2 = q.next()!!
        assertEquals(0, r2.flags); assertEquals(2, r2.count); assertEquals(3f, r2.dabs[DabStroker.STRIDE], 0f)
        q.done()
        // конец мазка и начало следующего - в разных запросах
        q.queue(dab(4f)); q.end()
        q.begin(reset = false); q.queue(dab(5f))
        val r3 = q.next()!!
        assertEquals(SandboxLive.END, r3.flags); assertEquals(1, r3.count)
        q.done()
        val r4 = q.next()!!
        assertEquals(SandboxLive.BEGIN, r4.flags and (SandboxLive.BEGIN or SandboxLive.END))
        assertEquals(0, r4.flags and SandboxLive.RESET)
        q.done()
        assertFalse(q.hasWork)
        // штампы после end без нового begin игнорируются
        q.end(); q.done(); q.next()?.let { q.done() }
        q.queue(dab(6f)); assertFalse(q.hasWork)
    }

    @Test fun liveClearAndDropQueued() {
        val q = SandboxLive()
        q.begin(true); q.queue(dab(1f)); q.next()
        q.queue(dab(2f))
        q.dropQueued()
        assertTrue("идущий запрос остаётся в пути", q.inFlight)
        assertFalse(q.hasWork)
        q.setFull(ByteArray(4 * 4 * 4), 4, 4)
        q.clear()
        assertFalse(q.inFlight); assertNull(q.mirror); assertEquals(0, q.width)
    }

    @Test fun livePatchCopiesRowsAndRejectsBadRects() {
        val q = SandboxLive()
        assertFalse(q.setFull(ByteArray(10), 4, 4))
        assertFalse(q.setFull(null, 4, 4))
        assertTrue(q.setFull(ByteArray(4 * 3 * 4), 4, 3))
        val px = ByteArray(2 * 2 * 4) { (it + 1).toByte() }
        assertTrue(q.patch(intArrayOf(1, 1, 2, 2), px, 4, 3))
        val m = q.mirror!!
        // строка 1, столбцы 1..2 и строка 2, столбцы 1..2
        assertEquals(1.toByte(), m[(1 * 4 + 1) * 4]); assertEquals(8.toByte(), m[(1 * 4 + 2) * 4 + 3])
        assertEquals(9.toByte(), m[(2 * 4 + 1) * 4]); assertEquals(0.toByte(), m[(2 * 4 + 3) * 4])
        assertEquals(0.toByte(), m[0])
        val before = m.copyOf()
        assertFalse(q.patch(intArrayOf(3, 2, 2, 2), px, 4, 3))      // выходит за край
        assertFalse(q.patch(intArrayOf(-1, 0, 1, 1), px, 4, 3))
        assertFalse(q.patch(intArrayOf(0, 0, 0, 1), px, 4, 3))
        assertFalse(q.patch(intArrayOf(0, 0, 2, 2), ByteArray(3), 4, 3))
        assertFalse(q.patch(intArrayOf(0, 0, 1), px, 4, 3))
        assertArrayEquals(before, q.mirror)
        // копии ещё нет - создаётся пустая под размер
        val fresh = SandboxLive()
        assertTrue(fresh.patch(intArrayOf(0, 0, 1, 1), byteArrayOf(5, 6, 7, 8), 2, 2))
        assertEquals(16, fresh.mirror!!.size); assertEquals(5.toByte(), fresh.mirror!![0])
    }

    // ---- ползунки конструктора: быстрый свайп не регулирует ----

    @Test fun sliderNeedsSettleBeforeScrubAndIgnoresParentScroll() {
        val m = ScrubGesture.Mode.SLIDER
        // быстрый горизонтальный и диагональный свайп - прокрутка, не регулировка
        assertEquals(ScrubGesture.Decision.SCROLL, ScrubGesture.decide(m, 30f, 2f, 40, false, 8f))
        assertEquals(ScrubGesture.Decision.SCROLL, ScrubGesture.decide(m, 20f, 18f, 400, false, 8f))
        assertEquals(ScrubGesture.Decision.SCROLL, ScrubGesture.decide(m, 2f, 30f, 400, false, 8f))
        // палец лёг и повёл вбок - регулировка; перо регулирует сразу
        assertEquals(ScrubGesture.Decision.SCRUB, ScrubGesture.decide(m, 30f, 2f, ScrubGesture.SLIDER_SETTLE_MS + 20, false, 8f))
        assertEquals(ScrubGesture.Decision.SCRUB, ScrubGesture.decide(m, 30f, 2f, 10, false, 8f, stylus = true))
        // панель ещё прокручивается или только что остановилась - касание её останавливает, ползунок не трогает
        assertEquals(ScrubGesture.Decision.SCROLL, ScrubGesture.decide(m, 0f, 0f, 50, true, 8f, parentBusy = true))
        assertEquals(ScrubGesture.Decision.SCROLL, ScrubGesture.decide(m, 30f, 0f, 500, false, 8f, stylus = true, parentBusy = true))
        // обычный тап и ожидание
        assertEquals(ScrubGesture.Decision.TAP, ScrubGesture.decide(m, 1f, 1f, 80, true, 8f))
        assertEquals(ScrubGesture.Decision.PENDING, ScrubGesture.decide(m, 1f, 1f, 80, false, 8f))
        // NaN - не регулировка
        assertEquals(ScrubGesture.Decision.SCROLL, ScrubGesture.decide(m, Float.NaN, 0f, 500, false, 8f))
    }

    @Test fun parentBusyCooldown() {
        assertTrue(ScrubGesture.parentBusy(true, 0L, 1000L))
        assertFalse(ScrubGesture.parentBusy(false, 0L, 1000L))
        assertTrue(ScrubGesture.parentBusy(false, 900L, 1000L))
        assertFalse(ScrubGesture.parentBusy(false, 1000L - ScrubGesture.SCROLL_COOLDOWN_MS, 1000L))
        assertFalse("часы назад - не занято", ScrubGesture.parentBusy(false, 2000L, 1000L))
    }

    // ---- туториалы: планшет в портрете - схема сверху ----

    @Test fun tutorialStacksOnTabletPortrait() {
        val portrait = TutorialLayout.plan(800f, 1280f, false)
        assertTrue(portrait.stacked)
        assertTrue(portrait.diagramHeightDp > TutorialLayout.MAX_DIAGRAM_DP)        // на планшете схема крупнее, чем на телефоне
        assertTrue(portrait.diagramHeightDp <= TutorialLayout.MAX_TABLET_DIAGRAM_DP)
        assertFalse(TutorialLayout.plan(1280f, 800f, false).stacked)             // альбом - как раньше, схема слева
        assertFalse(TutorialLayout.plan(800f, 820f, false).stacked)              // почти квадрат - альбомная раскладка
        assertTrue(TutorialLayout.plan(360f, 780f, false).stacked)
        assertEquals(171.6f, TutorialLayout.plan(360f, 780f, false).diagramHeightDp, 0.1f)
    }
}
