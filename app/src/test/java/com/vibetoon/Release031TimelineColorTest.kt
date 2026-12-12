package com.vibetoon

import com.vibetoon.domain.paint.ColorModels
import com.vibetoon.domain.paint.ColorPickerLayout
import com.vibetoon.domain.perf.CellCacheKey
import com.vibetoon.domain.perf.FrameThumbPolicy
import com.vibetoon.domain.perf.FrameThumbStore
import com.vibetoon.domain.project.AudioMute
import com.vibetoon.domain.project.MediaItem
import com.vibetoon.domain.project.MediaKind
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.3.1: миниатюры рисунков на таймлайне (кэш, ключи, заказ декода, видимость), рамка выбранного рисунка,
 * кнопка звука у дорожек (Undo-семантика, сохранение в проекте), раскладка окна цвета в портрете.
 */
class Release031TimelineColorTest {
    // ---------------------------------------------------------------- политика миниатюр

    @Test fun sampleSizeDecodesFullHdCellNoSmallerThanThumb() {
        val s = FrameThumbPolicy.sampleSize(1920, 1080)
        assertEquals(16, s)
        assertTrue(1920 / s >= FrameThumbPolicy.THUMB_PX)
        assertTrue(1920 / (s * 2) < FrameThumbPolicy.THUMB_PX)
        assertEquals(1, FrameThumbPolicy.sampleSize(50, 40))
        assertEquals(1, FrameThumbPolicy.sampleSize(0, 0))
        assertEquals(1, FrameThumbPolicy.sampleSize(-5, 100, 0))
        // огромная сторона не зацикливает и не переполняет степень двойки
        assertTrue(FrameThumbPolicy.sampleSize(Int.MAX_VALUE, 1) > 1)
    }

    @Test fun scaledSizeKeepsAspectAndNeverUpscales() {
        assertArrayEquals(intArrayOf(64, 36), FrameThumbPolicy.scaledSize(120, 68))
        assertArrayEquals(intArrayOf(36, 64), FrameThumbPolicy.scaledSize(68, 120))
        assertArrayEquals(intArrayOf(40, 20), FrameThumbPolicy.scaledSize(40, 20))
        assertArrayEquals(intArrayOf(1, 1), FrameThumbPolicy.scaledSize(0, 10))
        assertArrayEquals(intArrayOf(64, 1), FrameThumbPolicy.scaledSize(4000, 2))   // тонкая полоска не схлопывается в 0
    }

    @Test fun fitCentersThumbInsideTile() {
        val f = FrameThumbPolicy.fit(64, 36, 30f, 21f)
        assertEquals(30f, f[2], 1e-3f)
        assertEquals(30f * 36f / 64f, f[3], 1e-3f)
        assertEquals(0f, f[0], 1e-3f)
        assertEquals((21f - f[3]) / 2f, f[1], 1e-3f)
        assertArrayEquals(floatArrayOf(0f, 0f, 0f, 0f), FrameThumbPolicy.fit(0, 10, 30f, 20f), 0f)
    }

    @Test fun tileWidthFollowsCanvasAspectButNotWiderThanExposure() {
        assertEquals(21f * 16f / 9f, FrameThumbPolicy.tileWidth(100f, 21f, 16f / 9f, 2f), 1e-3f)
        assertEquals(18f, FrameThumbPolicy.tileWidth(20f, 21f, 16f / 9f, 2f), 1e-3f)
        assertEquals(21f, FrameThumbPolicy.tileWidth(100f, 21f, Float.NaN, 2f), 1e-3f)   // неизвестные пропорции - квадрат
        assertEquals(0f, FrameThumbPolicy.tileWidth(1f, 21f, 1f, 2f), 0f)
        assertEquals(0f, FrameThumbPolicy.tileWidth(Float.NaN, 21f, 1f, 2f), 0f)
        assertEquals(21f * 4f, FrameThumbPolicy.tileWidth(1000f, 21f, 50f, 2f), 1e-3f)   // пропорции ограничены 1:4..4:1
    }

    @Test fun onlyVisibleWideEnoughTilesAreDrawnAndDecoded() {
        val min = 25f
        assertTrue(FrameThumbPolicy.drawable(100f, 30f, min, 0f, 400f))
        assertFalse("слишком узкая - остаётся прежний квадрат", FrameThumbPolicy.drawable(100f, 20f, min, 0f, 400f))
        assertFalse("правее видимой части", FrameThumbPolicy.drawable(401f, 30f, min, 0f, 400f))
        assertFalse("левее видимой части", FrameThumbPolicy.drawable(-50f, 30f, min, 0f, 400f))
        assertTrue("частично видна", FrameThumbPolicy.drawable(-20f, 30f, min, 0f, 400f))
        val spans = listOf(intArrayOf(0, 5), intArrayOf(5, 10), intArrayOf(10, 40), intArrayOf(40, 41))
        val vis = FrameThumbPolicy.visibleSpans(spans, 10f, 60f, 120f).map { it[0] }
        assertEquals(listOf(5, 10), vis)
        assertTrue(FrameThumbPolicy.visibleSpans(spans, 0f, 0f, 100f).isEmpty())
        assertTrue(FrameThumbPolicy.visibleSpans(spans, 10f, 100f, 50f).isEmpty())
    }

    @Test fun decodeIsNeverRequestedDuringPlay() {
        assertFalse(FrameThumbPolicy.mayDecode(playing = true))
        assertTrue(FrameThumbPolicy.mayDecode(playing = false))
    }

    @Test fun selectedCellIsTheExposureUnderPlayhead() {
        val spans = listOf(intArrayOf(4, 8), intArrayOf(8, 10), intArrayOf(14, 20))
        assertEquals(4, FrameThumbPolicy.spanAt(spans, 0))      // до первого рисунка виден первый (удержание назад)
        assertEquals(4, FrameThumbPolicy.spanAt(spans, 7))
        assertEquals(8, FrameThumbPolicy.spanAt(spans, 8))      // граница - уже следующий рисунок
        assertNull("в пустом промежутке рамки нет", FrameThumbPolicy.spanAt(spans, 11))
        assertEquals(14, FrameThumbPolicy.spanAt(spans, 19))
        assertNull(FrameThumbPolicy.spanAt(spans, 20))
        assertNull(FrameThumbPolicy.spanAt(emptyList(), 3))
    }

    @Test fun budgetDependsOnDeviceAndTrimDropsThumbs() {
        assertEquals(2L shl 20, FrameThumbPolicy.budgetBytes(512, lowRam = true))
        assertEquals(2L shl 20, FrameThumbPolicy.budgetBytes(96, lowRam = false))
        assertEquals(4L shl 20, FrameThumbPolicy.budgetBytes(192, lowRam = false))
        assertEquals(4L shl 20, FrameThumbPolicy.budgetBytes(0, lowRam = false))   // неизвестно - средний
        assertEquals(8L shl 20, FrameThumbPolicy.budgetBytes(512, lowRam = false))
        assertFalse(FrameThumbPolicy.dropOnTrim(10))
        assertTrue(FrameThumbPolicy.dropOnTrim(15))
        assertTrue(FrameThumbPolicy.dropOnTrim(80))
    }

    // ---------------------------------------------------------------- кэш миниатюр

    private class Fs {
        val files = HashMap<String, LongArray>()
        var statCalls = 0
        fun stat(p: String): LongArray? { statCalls++; return files[p] }
        fun write(p: String, t: Long, len: Long) { files[p] = longArrayOf(t, len) }
    }

    private fun store(budget: Long = 1L shl 20, inFlight: Int = 4) =
        FrameThumbStore<String>(budget, { 16L * 1024 }, inFlight, 2000L)

    @Test fun statIsCachedWhileScrollingAndRefreshedAfterTtl() {
        val fs = Fs(); fs.write("/p/a.png", 1, 100)
        val st = store()
        val k = st.keyOf("/p/a.png", 0L, fs::stat)
        assertEquals(CellCacheKey("/p/a.png", 1, 100), k)
        repeat(60) { st.keyOf("/p/a.png", 1999L, fs::stat) }   // 60 кадров прокрутки - ни одного stat
        assertEquals(1, fs.statCalls)
        fs.write("/p/a.png", 2, 120)
        assertEquals(CellCacheKey("/p/a.png", 2, 120), st.keyOf("/p/a.png", 2000L, fs::stat))
        assertEquals(2, fs.statCalls)
        assertNull(st.keyOf("/p/missing.png", 0L, fs::stat))
    }

    @Test fun decodeIsRequestedOnceAndScrollReusesCachedThumb() {
        val st = store()
        val k = CellCacheKey("/p/a.png", 1, 100)
        val gen = st.begin(k)
        assertNotNull(gen)
        assertNull("повторный заказ, пока декод идёт", st.begin(k))
        assertTrue(st.finish(k, gen!!, "thumbA", k))
        assertEquals("thumbA", st.get(k))
        assertNull("готовая миниатюра не декодируется заново", st.begin(k))
        assertEquals(0, st.inFlightCount)
    }

    @Test fun inFlightLimitPostponesExtraRequests() {
        val st = store(inFlight = 2)
        val a = CellCacheKey("/a", 1, 1); val b = CellCacheKey("/b", 1, 1); val c = CellCacheKey("/c", 1, 1)
        val ga = st.begin(a)!!
        assertNotNull(st.begin(b))
        assertNull("третий ждёт свободного слота", st.begin(c))
        st.finish(a, ga, "A", a)
        assertNotNull("слот освободился", st.begin(c))
    }

    @Test fun failedDecodeIsNotRetriedUntilFileChanges() {
        val st = store()
        val k1 = CellCacheKey("/p/bad.png", 1, 10)
        val g = st.begin(k1)!!
        assertFalse(st.finish(k1, g, null, k1))
        assertNull("битый файл не декодируется на каждом кадре", st.begin(k1))
        assertNotNull("новая версия файла - новая попытка", st.begin(CellCacheKey("/p/bad.png", 2, 12)))
        st.invalidate("/p/bad.png")
        assertNotNull("после перезаписи (invalidate) - тоже", st.begin(k1))
    }

    @Test fun fileRewrittenDuringDecodeIsNotCached() {
        val fs = Fs(); fs.write("/p/a.png", 1, 100)
        val st = store()
        val k1 = st.keyOf("/p/a.png", 0L, fs::stat)!!
        val g = st.begin(k1)!!
        fs.write("/p/a.png", 2, 130)   // кисть сохранила кадр, пока шёл декод
        assertFalse(st.finish(k1, g, "half", CellCacheKey("/p/a.png", 2, 130)))
        assertNull(st.get(k1))
        // запомненный stat сброшен - следующий кадр отрисовки сразу видит новую версию
        assertEquals(CellCacheKey("/p/a.png", 2, 130), st.keyOf("/p/a.png", 10L, fs::stat))
    }

    @Test fun previousThumbStaysVisibleUntilNewVersionIsDecoded() {
        val st = store()
        val k1 = CellCacheKey("/p/a.png", 1, 100)
        st.finish(k1, st.begin(k1)!!, "v1", k1)
        val k2 = CellCacheKey("/p/a.png", 2, 140)
        st.invalidate("/p/a.png")
        assertNull("точной версии ещё нет", st.get(k2))
        assertEquals("без мигания пустой плиткой", "v1", st.show(k2))
        assertTrue(st.finish(k2, st.begin(k2)!!, "v2", k2))
        assertEquals("v2", st.show(k2))
        assertNull("старая версия выброшена из кэша", st.get(k1))
        assertNull("чужой файл не подставляется", st.show(CellCacheKey("/p/other.png", 1, 1)))
    }

    @Test fun lruBudgetEvictsLeastRecentlyUsedThumbs() {
        val st = store(budget = 64L * 1024)   // 4 миниатюры по 16 КБ
        val keys = (0 until 5).map { CellCacheKey("/p/$it.png", 1, 1) }
        for (k in keys.take(4)) st.finish(k, st.begin(k)!!, k.path, k)
        assertEquals(64L * 1024, st.sizeBytes)
        assertEquals("/p/0.png", st.get(keys[0]))   // 0 только что показан - самый свежий
        st.finish(keys[4], st.begin(keys[4])!!, "/p/4.png", keys[4])
        assertTrue(st.sizeBytes <= st.budgetBytes)
        assertNull("вытеснен давно не показанный", st.get(keys[1]))
        assertEquals("/p/0.png", st.get(keys[0]))
        assertEquals("/p/4.png", st.get(keys[4]))
    }

    @Test fun projectSwitchDropsLateDecodes() {
        val st = store()
        val k = CellCacheKey("/old/a.png", 1, 1)
        val g = st.begin(k)!!
        st.clear()
        assertFalse("декод прежнего проекта не попадает в кэш", st.finish(k, g, "late", k))
        assertNull(st.get(k))
        assertEquals(0, st.inFlightCount)
        assertEquals(0L, st.sizeBytes)
    }

    @Test fun forgetRemovesEveryVersion() {
        val st = store()
        val k = CellCacheKey("/p/a.png", 1, 1)
        st.finish(k, st.begin(k)!!, "v", k)
        st.forget("/p/a.png")
        assertNull(st.get(k))
        assertNull(st.show(CellCacheKey("/p/a.png", 5, 5)))
    }

    // ---------------------------------------------------------------- звук

    private val media = listOf(
        MediaItem(1, MediaKind.AUDIO, "music.mp3", "assets/music.mp3"),
        MediaItem(2, MediaKind.VIDEO, "clip.mp4", "assets/clip.mp4"),
        MediaItem(3, MediaKind.IMAGE, "ink", "assets/ink.png")
    )

    @Test fun muteButtonExistsForAudioAndVideoOnly() {
        assertEquals(setOf(1, 2), AudioMute.soundIds(media))
        assertTrue(AudioMute.mutedIds(media).isEmpty())
        assertNull("у картинки нет звука", AudioMute.toggle(media, 3))
        assertNull("нет такого слоя", AudioMute.set(media, 99, true))
    }

    @Test fun toggleIsReversibleAndDoesNotMutateUndoSnapshot() {
        val snapshot = media.toList()
        val muted = AudioMute.toggle(media, 2)!!
        assertEquals(setOf(2), AudioMute.mutedIds(muted))
        assertEquals("снимок для Undo не изменился", snapshot, media)
        assertFalse(media[1].muted)
        val back = AudioMute.toggle(muted, 2)!!
        assertEquals(media, back)
    }

    @Test fun sameStateCreatesNoUndoEntry() {
        assertNull(AudioMute.set(media, 1, false))
        val m = AudioMute.set(media, 1, true)!!
        assertNull(AudioMute.set(m, 1, true))
    }

    @Test fun muteSurvivesProjectSaveAndLoad() {
        val m = AudioMute.set(AudioMute.set(media, 1, true)!!, 2, true)!!
        val back = ProjectJson.decode(ProjectJson.encode(ProjectData(ProjectMeta("p", "t", 100, 100), media = m))).getOrThrow()
        assertEquals(setOf(1, 2), AudioMute.mutedIds(back.media))
        val un = AudioMute.set(back.media, 1, false)!!
        val back2 = ProjectJson.decode(ProjectJson.encode(ProjectData(ProjectMeta("p", "t", 100, 100), media = un))).getOrThrow()
        assertEquals(setOf(2), AudioMute.mutedIds(back2.media))
    }

    @Test fun buttonLabelDescribesTheAction() {
        assertEquals("Выключить звук", AudioMute.actionLabel(muted = false))
        assertEquals("Включить звук", AudioMute.actionLabel(muted = true))
    }

    // ---------------------------------------------------------------- окно цвета

    @Test fun phonePortraitUsesCompactLayoutTabletUsesWide() {
        assertFalse(ColorPickerLayout.spec(300f).wide)
        assertFalse(ColorPickerLayout.spec(559f).wide)
        assertTrue(ColorPickerLayout.spec(560f).wide)
        assertTrue(ColorPickerLayout.spec(700f).wide)
        assertFalse("неизвестная ширина - компактная", ColorPickerLayout.spec(Float.NaN).wide)
        assertEquals(60f, ColorPickerLayout.spec(300f).fieldDp, 0f)
        assertEquals(72f, ColorPickerLayout.spec(400f).fieldDp, 0f)
    }

    @Test fun nothingIsClippedAtAnyPhoneOrTabletWidth() {
        var w = 240f
        while (w <= 1000f) {
            val s = ColorPickerLayout.spec(w)
            assertTrue("круг $w", s.wheelDp >= 88f)
            assertTrue("колонка справа от круга $w: ${s.rightDp(w)}", s.rightDp(w) >= ColorPickerLayout.RIGHT_MIN_DP)
            assertTrue("полоса ползунка $w: ${s.trackDp(w)}", s.trackDp(w) >= 100f)
            // три вкладки равными долями: на каждую не меньше 64 dp - подписи в 3 буквы помещаются с запасом
            val tabsW = if (s.wide) s.rightDp(w) else w
            assertTrue("вкладки $w", tabsW / ColorModels.MODES.size >= 64f)
            w += 10f
        }
    }

    @Test fun tabsAreShortAndLanguageNeutral() {
        val labels = ColorPickerLayout.tabLabels()
        assertEquals(listOf("HSV", "RGB", "HSB"), labels)
        for (l in labels) assertFalse(l, Regex("[А-Яа-яЁё]").containsMatchIn(l))
    }

    @Test fun eachModeHasThreeSlidersWithUnits() {
        for (m in ColorModels.MODES) assertEquals(3, ColorPickerLayout.channels(m).size)
        assertEquals(listOf(255, 255, 255), ColorPickerLayout.channels(ColorModels.MODE_RGB).map { it.max })
        assertEquals(listOf("", "", ""), ColorPickerLayout.channels(ColorModels.MODE_RGB).map { it.suffix })
        assertEquals(listOf("°", "%", "%"), ColorPickerLayout.channels(ColorModels.MODE_HSB).map { it.suffix })
        assertEquals(listOf("H", "S", "V"), ColorPickerLayout.channels(ColorModels.MODE_WHEEL).map { it.label })
        assertEquals(listOf(360, 100, 100), ColorPickerLayout.channels(ColorModels.MODE_WHEEL).map { it.max })
    }
}
