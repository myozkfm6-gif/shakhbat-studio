package com.vibetoon

import com.vibetoon.domain.render.PlaybackProxy
import com.vibetoon.domain.render.PlaybackProxy.AutoScale
import com.vibetoon.domain.render.PlaybackProxy.FixedLagMeter
import com.vibetoon.domain.render.PlaybackProxy.Mode
import com.vibetoon.domain.render.PlaybackProxy.RefreshRateWatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.5.5 (дополнение по ответам на вопросы аудита):
 *  п. 2 - частота экрана во время Play отслеживается легковесно (не чаще раза в полсекунды, по времени vsync):
 *         телефон сам переключил 144 <-> 60 Гц - окна «Авто» снова той же длительности по времени;
 *  п. 6 - при фиксированных «75%»/«50%» и устойчивом сильном отставании - одна ненавязчивая подсказка за проект.
 * Остальные пункты (mip-уровни во время штриха, setFrameRate, сброс рисунков посреди Play, слияние шагов Liquify)
 * по решению владельца не делаются - тест проверяет, что их нет.
 */
class Release055PlayPacingTest {
    private fun file(p: String): File = listOf(File(p), File("app/$p"), File("../$p")).first { it.exists() }
    private fun kt(path: String) = file("src/main/java/com/vibetoon/$path").readText()
    private fun doc(path: String) = listOf(File(path), File("../$path")).first { it.exists() }.readText()
    private val vm by lazy { kt("ui/MainViewModel.kt") }
    private fun body(src: String, head: String): String {
        val i = src.indexOf(head)
        assertTrue("нет $head", i >= 0)
        val open = src.indexOf('{', i)
        var depth = 0
        for (k in open until src.length) {
            if (src[k] == '{') depth++
            if (src[k] == '}') { depth--; if (depth == 0) return src.substring(i, k + 1) }
        }
        return src.substring(i)
    }

    private val hint = "Play отстаёт даже при уменьшенном «Разрешении при Play»: пауза и экспорт - в полном качестве. Быстрее: «Play только в текущей сцене» (окно «Сцены»), меньше слоёв с эффектами, «Облегчённо при Play» у кальки"
    private val ms = 1_000_000L

    // ---------- п. 2: слежение за частотой экрана ----------

    @Test fun refreshIsReadAtMostTwicePerSecond() {
        val w = RefreshRateWatch(144f)
        assertFalse("первый кадр только запоминает время", w.due(0L))
        assertFalse(w.due(7 * ms)); assertFalse(w.due(499 * ms))
        assertTrue(w.due(500 * ms))
        assertFalse(w.due(600 * ms))
        assertTrue(w.due(1000 * ms))
        // 144 Гц, 10 с Play = 1440 кадров -> не больше 20 чтений частоты
        val v = RefreshRateWatch(144f)
        var reads = 0
        for (i in 0 until 1440) if (v.due(i * 1_000_000_000L / 144)) reads++
        assertTrue("чтений $reads", reads in 18..20)
        // часы назад (новый отсчёт) - без чтения
        assertFalse(v.due(0L))
    }

    @Test fun onlySaneAndRealChangesAreAccepted() {
        val w = RefreshRateWatch(144f)
        assertFalse(w.accept(null)); assertFalse(w.accept(Float.NaN)); assertFalse(w.accept(Float.POSITIVE_INFINITY))
        assertFalse(w.accept(10f)); assertFalse(w.accept(1000f))
        assertFalse("дрожание", w.accept(143.5f))
        assertEquals(144f, w.hz, 0f)
        assertTrue(w.accept(60f)); assertEquals(60f, w.hz, 0f)
        assertFalse("59.94 ~ 60", w.accept(59.94f))
        assertEquals(16_666_666L, w.vsyncNanos())
        assertTrue(w.accept(120f)); assertEquals(8_333_333L, w.vsyncNanos())
        // странная стартовая частота - как 60 Гц
        assertEquals(60f, RefreshRateWatch(0f).hz, 0f)
        assertEquals(60f, RefreshRateWatch(Float.NaN).hz, 0f)
    }

    @Test fun rescaleKeepsTheShareOfTheWindow() {
        assertEquals(0, AutoScale.rescale(0, 108, 45))
        assertEquals(0, AutoScale.rescale(5, 0, 45))
        assertEquals(45, AutoScale.rescale(108, 108, 45))
        assertEquals(23, AutoScale.rescale(54, 108, 45))
        assertEquals(108, AutoScale.rescale(45, 45, 108))
        assertEquals(45, AutoScale.rescale(500, 108, 45))
    }

    /** Время (с) до первой ступени «Авто» при постоянном отставании; частота меняется на [switchAt] секунде. */
    private fun firstStepSeconds(startHz: Float, endHz: Float, switchAt: Double, update: Boolean): Double {
        val a = AutoScale(1f, startHz)
        var t = 0.0
        var hz = startHz
        var switched = false
        while (t < 10.0) {
            if (!switched && t >= switchAt) { hz = endHz; switched = true; if (update) a.setRefreshHz(endHz) }
            t += 1.0 / hz
            if (a.onTick(5)) return t
        }
        return Double.MAX_VALUE
    }

    @Test fun autoKeepsItsTimingWhenThePhoneSwitchesRefreshMidPlay() {
        val pure60 = firstStepSeconds(60f, 60f, 99.0, update = true)
        val pure144 = firstStepSeconds(144f, 144f, 99.0, update = true)
        assertEquals(1.25, pure60, 0.02)
        assertEquals(1.25, pure144, 0.02)
        // 144 -> 60 Гц в разогреве: с отслеживанием - те же 1.25 с, без него ступень опоздала бы больше чем вдвое
        val tracked = firstStepSeconds(144f, 60f, 0.25, update = true)
        val stale = firstStepSeconds(144f, 60f, 0.25, update = false)
        assertEquals(1.25, tracked, 0.05)
        assertTrue("без слежения $stale", stale > 2.4)
        // 60 -> 144 Гц посреди окна - тоже по времени, а не раньше
        assertEquals(1.25, firstStepSeconds(60f, 144f, 0.8, update = true), 0.05)
    }

    @Test fun setRefreshHzDoesNotChangeQualityOrSameRate() {
        val a = AutoScale(0.75f, 60f)
        assertFalse(a.setRefreshHz(60f))
        assertFalse("до 60 Гц окна те же", a.setRefreshHz(48f))
        assertTrue(a.setRefreshHz(144f))
        assertEquals(AutoScale.ticksFor(AutoScale.WINDOW, 144f), a.window)
        assertEquals(0.75f, a.scale, 0f)
        assertTrue(a.setRefreshHz(Float.NaN))   // непонятная частота - как 60 Гц
        assertEquals(AutoScale.WINDOW, a.window)
    }

    // ---------- п. 6: подсказка при фиксированных 75%/50% ----------

    @Test fun fixedHintOnlyForFixedReducedModesOncePerProject() {
        assertTrue(PlaybackProxy.fixedLagHintDue(Mode.P75, "p", null))
        assertTrue(PlaybackProxy.fixedLagHintDue(Mode.P50, "p", null))
        assertFalse("«Выкл.» - пользователь хочет 100%", PlaybackProxy.fixedLagHintDue(Mode.OFF, "p", null))
        assertFalse("у «Авто» своя подсказка", PlaybackProxy.fixedLagHintDue(Mode.AUTO, "p", null))
        assertFalse(PlaybackProxy.fixedLagHintDue(Mode.P50, "p", "p"))
        assertTrue(PlaybackProxy.fixedLagHintDue(Mode.P50, "q", "p"))
        assertFalse(PlaybackProxy.fixedLagHintDue(Mode.P75, null, null))
    }

    @Test fun lagMeterFiresOnceOnlyOnSustainedStrongLag() {
        // без отставания и при небольшом - никогда
        val calm = FixedLagMeter(60f)
        repeat(10_000) { assertFalse(calm.onTick(if (it % 3 == 0) 1 else 0)) }
        // постоянное отставание: разогрев 60 + два окна по 90 вызовов
        val heavy = FixedLagMeter(60f)
        var firedAt = -1
        var fires = 0
        for (i in 1..2000) if (heavy.onTick(4)) { fires++; if (firedAt < 0) firedAt = i }
        assertEquals(1, fires)
        assertEquals(FixedLagMeter.GRACE_TICKS + FixedLagMeter.WINDOW * FixedLagMeter.STRONG_WINDOWS, firedAt)
        assertTrue(heavy.fired)
        // отставание в 30% вызовов - для «Авто» повод снизить, для подсказки при 75%/50% - нет (не «сильно»)
        val mild = FixedLagMeter(60f)
        repeat(10_000) { assertFalse(mild.onTick(if (it % 10 < 3) 3 else 0)) }
        // одно плохое окно, потом хорошее - счёт заново
        val burst = FixedLagMeter(60f)
        repeat(FixedLagMeter.GRACE_TICKS) { burst.onTick(9) }
        repeat(FixedLagMeter.WINDOW) { assertFalse(burst.onTick(9)) }
        repeat(FixedLagMeter.WINDOW) { assertFalse(burst.onTick(0)) }
        repeat(FixedLagMeter.WINDOW - 1) { assertFalse(burst.onTick(9)) }
        assertFalse(burst.onTick(9))   // только одно плохое окно подряд
    }

    @Test fun lagMeterUsesTimeNotVsyncCount() {
        fun seconds(hz: Float, switchTo: Float? = null): Double {
            val m = FixedLagMeter(hz)
            var t = 0.0; var cur = hz
            while (t < 20.0) {
                if (switchTo != null && cur != switchTo && t >= 0.5) { cur = switchTo; m.setRefreshHz(switchTo) }
                t += 1.0 / cur
                if (m.onTick(4)) return t
            }
            return Double.MAX_VALUE
        }
        val at60 = seconds(60f)
        assertEquals(4.0, at60, 0.03)
        assertEquals(at60, seconds(144f), 0.05)
        assertEquals(at60, seconds(120f), 0.05)
        assertEquals(at60, seconds(144f, switchTo = 60f), 0.08)
    }

    // ---------- проводка ----------

    @Test fun playLoopTracksRefreshCheaplyAndSafely() {
        val play = body(vm, "    fun play() {")
        // прежняя проводка не тронута
        assertTrue(play.contains("val autoHz = runCatching { RenderHost.view?.display?.refreshRate }.getOrNull()?.takeIf { it >= 20f } ?: 60f"))
        assertTrue(play.contains("PlaybackSync.elapsedFrames(frameTimeNanos - startNanos, settings.fps, vsyncNanos)"))
        assertTrue(play.contains("Mode.AUTO && ready && playAuto.onTick(if (target >= f) target - f else 0)"))
        assertTrue(play.contains("val refreshWatch = com.vibetoon.domain.render.PlaybackProxy.RefreshRateWatch(autoHz)"))
        val frame = body(play, "override fun doFrame(frameTimeNanos: Long)")
        val check = frame.indexOf("refreshWatch.due(frameTimeNanos) && refreshWatch.accept(")
        assertTrue("частота читается только когда пора", check in 0 until frame.indexOf("PlaybackSync.elapsedFrames("))
        assertEquals("одно чтение частоты в кадре", 1, Regex("display\\?\\.refreshRate").findAll(frame).count())
        assertTrue("запас vsync только растёт - кадр часов не идёт назад", frame.contains("vsyncNanos = maxOf(vsyncNanos, refreshWatch.vsyncNanos())"))
        assertTrue(frame.contains("playAuto.setRefreshHz(refreshWatch.hz)"))
        assertTrue(frame.contains("lagMeter?.setRefreshHz(refreshWatch.hz)"))
    }

    @Test fun fixedHintIsWiredGentlyAndOnlyForFixedModes() {
        val play = body(vm, "    fun play() {")
        assertTrue("счётчик создаётся только для 75%/50% и если подсказки ещё не было",
            play.contains("val lagMeter = if (com.vibetoon.domain.render.PlaybackProxy.fixedLagHintDue(playProxyMode, projectId, playFixedHintFor))"))
        val frame = body(play, "override fun doFrame(frameTimeNanos: Long)")
        assertTrue("такты ожидания рисунков не считаются", frame.contains("lagMeter != null && ready && lagMeter.onTick(if (target >= f) target - f else 0)"))
        assertTrue(frame.contains("playFixedHintFor = projectId"))
        assertTrue(frame.contains("UiState.Message(\"$hint\")"))
        assertFalse("Play не останавливается из-за подсказки", frame.substring(frame.indexOf("lagMeter != null && ready")).substringBefore("heldSince =").contains("pause()"))
        assertTrue(vm.contains("private var playFixedHintFor: String? = null"))
    }

    @Test fun declinedItemsStayUntouched() {
        // п. 1, 3, 4, 5 - по решению владельца не делаются
        assertFalse("п. 3: setFrameRate", vm.contains("setFrameRate("))
        assertFalse(kt("render/VtGLSurfaceView.kt").contains("setFrameRate("))
        val trim = body(vm, "fun onTrimMemory(level: Int)")
        assertTrue("п. 4: рисунки Play посреди Play не сбрасываются", trim.contains("trim.dropPlayScenes(level) && !_playing.value) resetPlayCells(drop = true)"))
        val liq = body(vm, "private fun liquifyMove(sx: Float, sy: Float)")
        assertTrue("п. 5: каждый шаг мазка - свой push", liq.contains("LiquifyMath.push(liqPx, liqW, liqH,"))
        val paint = listOf(File("app/src/main/cpp/render/Paint.cpp"), File("src/main/cpp/render/Paint.cpp"), File("../app/src/main/cpp/render/Paint.cpp")).first { it.exists() }.readText()
        val bake = body(paint, "void Renderer::paintBake(int x, int y, int w, int h)")
        assertTrue("п. 1: mip-уровни во время штриха как раньше", bake.trimEnd().removeSuffix("}").trimEnd().endsWith("glGenerateMipmap(GL_TEXTURE_2D);"))
    }

    @Test fun translationsAndDocs() {
        val tools = listOf(File("tools/i18n"), File("../tools/i18n")).first { it.exists() }
        val line = File(tools, "pairs2.py").readText().lines().firstOrNull { it.startsWith("$hint|") }
        assertTrue("нет EN", line != null)
        val en = line!!.substringAfter('|')
        assertTrue(en.contains("“Playback resolution”") && en.contains("“Play only the current scene”"))
        assertTrue(File(tools, "pairs_zh.py").readText().lines().any { it.startsWith("$en|") })
        assertTrue(File(tools, "pairs_ja.py").readText().lines().any { it.startsWith("$en|") })
        assertTrue(file("src/main/res/values-en/strings.xml").readText().contains("Play still lags even with a reduced"))
        assertTrue(file("src/main/res/values-zh-rCN/strings.xml").readText().contains("即使降低了"))
        assertTrue(file("src/main/res/values-ja/strings.xml").readText().contains("「再生時の解像度」を下げても"))
        assertTrue(doc("docs/CHANGELOG_RU.md").contains("Частота экрана во время Play"))
        assertTrue(doc("docs/SPRINT_SETTINGS_RU.md").contains("RefreshRateWatch"))
        assertTrue(doc("docs/testing/TESTING_GUIDE_RU.md").contains("## 103. 0.5.5"))
        assertTrue(doc("docs/DEVICE_CLASSES_RU.md").contains("Play отстаёт даже при уменьшенном"))
    }
}
