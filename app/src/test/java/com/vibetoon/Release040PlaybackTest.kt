package com.vibetoon

import com.vibetoon.domain.anim.PlaybackMath
import com.vibetoon.domain.anim.PlaybackSync
import com.vibetoon.domain.render.ScenePresentFence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.4.0: покадровая анимация на любых FPS - кадр Play не перепрыгивает короткие рисунки, сцена кадра и его рисунки
 * появляются вместе, загрузки рисунков кадра - за один кадр GL. Симуляция часов Choreographer и проводка в коде.
 */
class Release040PlaybackTest {
    private val sec = 1_000_000_000L
    private fun root(): File = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }
    private fun src(path: String) = File(root(), path).readText()
    private fun body(s: String, head: String): String {
        val i = s.indexOf(head); assertTrue("нет $head", i >= 0)
        var depth = 0; var j = s.indexOf('{', i)
        while (j < s.length) { if (s[j] == '{') depth++ else if (s[j] == '}') { depth--; if (depth == 0) return s.substring(i, j + 1) }; j++ }
        return s.substring(i)
    }

    /**
     * Симуляция Play: vsync с частотой [hz], кадр анимации [fps], [renderCostNanos] - сколько UI-поток занят кадром после
     * смены (пока занят - следующий vsync пропускается, как у Choreographer). Возвращает показанные кадры по порядку.
     */
    private fun simulate(fps: Int, hz: Int, frames: Int, renderCostNanos: (Int) -> Long, sync: Boolean, seconds: Double = 2.0, jitter: Long = 0L): List<Int> {
        val vsync = sec / hz
        val shown = ArrayList<Int>()
        var cur = 0
        shown += cur
        var busyUntil = 0L
        var t = 0L
        var k = 0
        while (t < (seconds * sec).toLong()) {
            k++
            t = k * vsync + (if (k % 2 == 0) jitter else -jitter)
            if (t < busyUntil) continue
            val target = if (sync) PlaybackMath.frameAfter(PlaybackSync.elapsedFrames(t, fps, vsync), 0, frames, true)
                else PlaybackMath.frameAt(t, fps, 0, frames, true)
            val f = if (sync) PlaybackSync.next(target, cur, true, 0L, fps, 0, frames - 1, true) else target
            if (f != cur) { cur = f; shown += f; busyUntil = t + renderCostNanos(f) }
        }
        return shown
    }

    private fun skipped(seq: List<Int>, frames: Int): Int = seq.zipWithNext().sumOf { (a, b) -> ((b - a + frames) % frames - 1).coerceAtLeast(0) }

    @Test fun slowFramesNoLongerSkipShortDrawings() {
        // 24 FPS, экран 60 Гц, каждый четвёртый кадр собирается 90 мс (тяжёлый рисунок): раньше часы перепрыгивали кадры
        val cost: (Int) -> Long = { f -> if (f % 4 == 0) 90_000_000L else 4_000_000L }
        val old = simulate(24, 60, 48, cost, sync = false)
        val now = simulate(24, 60, 48, cost, sync = true)
        assertTrue("раньше были пропуски", skipped(old, 48) > 0)
        assertEquals("кадры подряд, без пропусков", 0, skipped(now, 48))
        // показ не отстаёт сильно: за 2 секунды показано почти столько же кадров, сколько прошло по часам
        assertTrue("показано ${now.size}", now.size >= 44)
    }

    @Test fun everyFpsPlaysEveryFrameWhenRenderIsFast() {
        for (fps in listOf(12, 24, 25, 30, 48, 60)) for (hz in listOf(60, 90, 120)) {
            if (fps > hz) continue
            val seq = simulate(fps, hz, 240, { 2_000_000L }, sync = true, jitter = 1_500_000L)
            assertEquals("fps $fps на $hz Гц: без пропусков", 0, skipped(seq, 240))
            assertEquals("fps $fps на $hz Гц: без повторов", seq.size, seq.zipWithNext().count { (a, b) -> a != b } + 1)
            val expected = (2.0 * fps).toInt()
            assertTrue("fps $fps на $hz Гц: темп ${seq.size} ≈ $expected", seq.size in expected - 2..expected + 1)
        }
    }

    @Test fun vsyncJitterAtEqualRatesNoLongerRepeatsAndSkips() {
        // 60 FPS на 60 Гц: floor ровно на границе кадра давал «повтор + пропуск» при дрожании вызова
        val vsync = sec / 60
        var prev = -1L
        for (k in 1..600) {
            val t = k * vsync + (if (k % 2 == 0) 900_000L else -900_000L)
            val n = PlaybackSync.elapsedFrames(t, 60, vsync)
            assertEquals("vsync $k", k.toLong(), n)
            assertTrue(n > prev); prev = n
        }
        // запас не больше полукадра: на 24 FPS кадр 0 держится почти весь свой срок
        assertEquals(0L, PlaybackSync.elapsedFrames(sec / 24 - sec / 120 - 1, 24, sec / 60))
        assertEquals(0L, PlaybackSync.elapsedFrames(0, 24, sec / 60))
        assertEquals(24L, PlaybackSync.elapsedFrames(sec, 24, 0))
    }

    @Test fun stepperRules() {
        val fps = 24
        // догоняет кадрами подряд
        assertEquals(6, PlaybackSync.next(7, 5, true, 0, fps, 0, 47, true))
        // большое отставание - сразу к часам (звук и картинка не расходятся)
        assertEquals(20, PlaybackSync.next(20, 5, true, 0, fps, 0, 47, true))
        assertEquals(2, PlaybackSync.maxLag(24)); assertEquals(6, PlaybackSync.maxLag(60)); assertEquals(2, PlaybackSync.maxLag(12))
        // рисунки кадра ещё грузятся - кадр держится, но не дольше полутора кадров
        assertEquals(5, PlaybackSync.next(6, 5, false, 10_000_000L, fps, 0, 47, true))
        assertEquals(6, PlaybackSync.next(6, 5, false, PlaybackSync.maxHoldNanos(fps), fps, 0, 47, true))
        assertEquals(62_500_000L, PlaybackSync.maxHoldNanos(24))
        assertEquals(20_000_000L, PlaybackSync.maxHoldNanos(120))
        assertEquals(100_000_000L, PlaybackSync.maxHoldNanos(1))
        // цикл: после последнего - первый кадр диапазона сцены
        assertEquals(10, PlaybackSync.next(11, 19, true, 0, fps, 10, 19, true))
        assertEquals(2, PlaybackSync.ahead(11, 19, 10, 19, true))
        // без цикла часы на последнем кадре - показ дойдёт до него подряд
        assertEquals(18, PlaybackSync.next(19, 17, true, 0, fps, 10, 19, false))
        assertEquals(0, PlaybackSync.ahead(5, 9, 0, 9, false))
        // показ вне диапазона (сцена сменилась) - сразу кадр часов
        assertEquals(12, PlaybackSync.next(12, 30, true, 0, fps, 10, 19, true))
        assertEquals(7, PlaybackSync.next(7, 7, false, 0, fps, 0, 47, true))
        // пустая длительность не падает
        assertEquals(0, PlaybackMath.frameAfter(5, 0, 0, true))
    }

    @Test fun presentFenceWaitsForDrawingsOfTheFrame() {
        var now = 0L
        val fence = ScenePresentFence { now }
        var settledCalls = 0
        fence.onSettled = { settledCalls++ }
        assertTrue("не взведён - сцена сразу", fence.settled())
        val build = fence.arm(60_000_000L)
        val a = fence.hold(); val b = fence.hold()
        assertNotNull(a); assertNotNull(b)
        build.release()
        assertFalse("два рисунка ещё грузятся", fence.settled())
        a!!.release(); a.release()   // повтор не считается дважды
        assertFalse(fence.settled())
        assertEquals(1, fence.pendingCount())
        b!!.release()
        assertTrue(fence.settled())
        assertEquals(1, settledCalls)
        // таймаут: медленный диск не держит сцену дольше
        val build2 = fence.arm(50_000_000L)
        fence.hold()
        build2.release()
        assertFalse(fence.settled())
        assertEquals(50_000_000L, fence.remainingNanos())
        now += 50_000_000L
        assertTrue(fence.settled())
        assertNull("после таймаута новые подмены барьер не держат", fence.hold())
        // новый кадр: удержания прошлого кадра больше не считаются
        val build3 = fence.arm(50_000_000L)
        val stale = fence.hold()
        val build4 = fence.arm(50_000_000L)
        stale!!.release(); build3.release()
        assertEquals(1, fence.pendingCount())
        build4.release()
        assertTrue(fence.settled())
    }

    @Test fun presentFenceIsThreadSafe() {
        val fence = ScenePresentFence()
        repeat(50) {
            val build = fence.arm(5 * sec)
            val holds = (0 until 8).map { fence.hold()!! }
            val threads = holds.map { h -> Thread { h.release(); h.release() } }
            threads.forEach { it.start() }
            build.release()
            threads.forEach { it.join() }
            assertTrue(fence.settled())
            assertEquals(0, fence.pendingCount())
        }
    }

    @Test fun viewModelWiring() {
        val vm = src("java/com/vibetoon/ui/MainViewModel.kt")
        val set = body(vm, "fun setFrame(frame: Int) {")
        // барьер взводится до сцены, отпускается после запуска подмен рисунков
        assertTrue(set.indexOf("RenderHost.presentFence.arm(") in 0 until set.indexOf("pushScene()"))
        assertTrue(set.indexOf("updateCells(f)") < set.indexOf("build.release()"))
        val cells = body(vm, "private fun updateCells(")
        assertTrue(cells.contains("val presentHold = RenderHost.presentFence.hold()"))
        // загрузка в очередь GL - на пуле, барьер отпускается сразу после неё и в finally
        val pool = cells.substring(cells.indexOf("withContext(cellCache.dispatcher) {"))
        assertTrue(pool.indexOf("RenderNative.uploadBitmapIfCurrent(m.id, d.bitmap, ticket)") < pool.indexOf("presentHold?.release()"))
        assertTrue(cells.contains("} finally {\n                    presentHold?.release()"))
        assertFalse("промежуточный FrameCell на каждый кадр", cells.contains("FrameCell(0, file)"))
        val play = body(vm, "fun play() {")
        assertTrue(play.contains("PlaybackSync.elapsedFrames(frameTimeNanos - startNanos, settings.fps, vsyncNanos)"))
        assertTrue(play.contains("PlaybackSync.next(target, shown, ready, held, settings.fps, firstPlay, lastFrame, looping)"))
        assertTrue(play.contains("val ready = RenderHost.presentFence.settled()"))
        assertTrue("звук - по часам", play.contains("if (target < lastTarget) audioEngine.play("))
        assertTrue(play.contains("RenderHost.view?.setPlayback(true)"))
        assertTrue(body(vm, "fun pause() {").contains("RenderHost.view?.setPlayback(false)"))
        val video = body(vm, "private fun updateVideoFrames(")
        assertFalse("список видео на каждом кадре", video.contains("media.filter"))
    }

    @Test fun glAndNativeWiring() {
        val view = src("java/com/vibetoon/render/VtGLSurfaceView.kt")
        assertTrue(view.contains("VtRenderer({ takePresentableScene() }"))
        val take = body(view, "private fun takePresentableScene()")
        assertTrue(take.indexOf("fence.settled()") < take.indexOf("pendingScene.getAndSet(null)"))
        assertTrue(take.contains("postDelayed({ requestRender() }, waitMs)"))
        assertTrue(view.contains("RenderNative.setPlayback(handle, p.playback)"))
        assertTrue(view.contains("val presentFence = com.vibetoon.domain.render.ScenePresentFence().apply { onSettled = { view?.requestRender() } }"))
        val r = src("cpp/render/Renderer.cpp")
        assertTrue(r.contains("while (uploadbudget::mayTakeMore(uploaded, playback_))"))
        assertTrue(r.contains("t.alpha.swap(up.alpha)"))
        assertFalse(r.contains("kUploadBytesPerFrame"))
        val bridge = src("cpp/jni/RenderBridge.cpp")
        assertTrue(bridge.contains("Java_com_vibetoon_nativebridge_RenderNative_setPlayback"))
        assertTrue(bridge.contains("for (size_t i = 0; i < px; ++i) a[i] = rgba[i * 4 + 3];"))
        val q = src("cpp/render/UploadQueue.cpp")
        assertTrue(q.contains("uploadbuf::bestFitIn(g_pool, bytes)"))
        assertFalse("вектор ёмкостей под mutex", q.contains("std::vector<size_t> caps"))
        val ci = listOf(File("../.github/workflows/android-build.yml"), File(".github/workflows/android-build.yml")).first { it.exists() }.readText()
        assertTrue(ci.contains("UploadBudgetPolicyTest.cpp"))
        assertTrue(ci.contains("BrushExtPolicyTest UploadBudgetPolicyTest; do"))
        val cache = src("java/com/vibetoon/data/CellFrameCache.kt")
        val pre = body(cache, "fun prefetch(files: List<File>) {")
        assertFalse("проверка файлов на UI-потоке", pre.contains("has(f)") || pre.contains("keyOf("))
        assertTrue(cache.contains("if (gen != generation || nextBatch.get() != null || decoded >= MAX_QUEUED) break"))
    }
}
