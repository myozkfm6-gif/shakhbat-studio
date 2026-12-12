package com.vibetoon

import com.vibetoon.domain.perf.EditorTrimPolicy
import com.vibetoon.domain.render.PlaySceneCache
import com.vibetoon.domain.render.PlaybackProxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.5.5 (технический аудит под массовые устройства):
 *  1) кэш сцен Play на слабых устройствах (isLowRamDevice / куча до 192 МБ) - 24 МБ вместо 48 МБ, остальным как было;
 *  2) мазок Liquify закрывается до смены рисунка слоя: смена кадра (вторым пальцем по таймлайну, клавишами), старт Play,
 *     сворачивание - раньше мазок дописывал пиксели прежнего рисунка в рисунок другого кадра;
 *  3) подсказка о тяжёлом Play один раз за проект, когда «Авто» дошло до 50%;
 *  4) рекомендации по классам устройств в документации.
 */
class Release055AuditTest {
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

    private val hint = "Play тяжёлый для этого устройства: показ снижен до 50%, пауза и экспорт - в полном качестве. Быстрее: «Play только в текущей сцене» (окно «Сцены»), меньше слоёв с эффектами, «Облегчённо при Play» у кальки"

    // ---------- 1. кэш сцен Play по классу устройства ----------

    @Test fun sceneCacheBudgetIsHalvedOnlyOnWeakDevices() {
        assertEquals(PlaySceneCache.LOW_BUDGET, PlaySceneCache.budgetFor(512, lowRam = true))
        assertEquals(PlaySceneCache.LOW_BUDGET, PlaySceneCache.budgetFor(128, lowRam = false))
        assertEquals(PlaySceneCache.LOW_BUDGET, PlaySceneCache.budgetFor(192, lowRam = false))
        // обычные и сильные устройства - прежние 48 МБ
        for (mc in listOf(193, 256, 384, 512, 1024)) assertEquals("memoryClass $mc", PlaySceneCache.DEFAULT_BUDGET, PlaySceneCache.budgetFor(mc, lowRam = false))
        // неизвестный класс - как раньше
        assertEquals(PlaySceneCache.DEFAULT_BUDGET, PlaySceneCache.budgetFor(0, lowRam = false))
        assertEquals(PlaySceneCache.DEFAULT_BUDGET, PlaySceneCache.budgetFor(-1, lowRam = false))
        assertEquals(48L * 1024 * 1024, PlaySceneCache.DEFAULT_BUDGET)
        assertTrue(PlaySceneCache.LOW_BUDGET in 1 until PlaySceneCache.DEFAULT_BUDGET)
    }

    @Test fun smallBudgetEvictsOldScenesButKeepsTheNewest() {
        val c = PlaySceneCache<String>(10) { it.length.toLong() }
        c.put(0, "aaaa"); c.put(1, "bbbb"); c.put(2, "cccc")
        assertTrue(c.bytes <= 10)
        assertEquals("cccc", c.get(2))
        assertEquals(null, c.get(0))
        // сцена больше бюджета не кладётся и не выталкивает остальные
        c.put(3, "x".repeat(11))
        assertEquals(null, c.get(3)); assertEquals("cccc", c.get(2))
    }

    @Test fun viewModelUsesDeviceClassBudgetWithFallback() {
        assertTrue(vm.contains("private val playScenes = com.vibetoon.domain.render.PlaySceneCache<SceneData>(\n        playSceneBudget(),"))
        val b = body(vm, "private fun playSceneBudget(): Long")
        assertTrue(b.contains("PlaySceneCache.budgetFor(am?.memoryClass ?: 0, am?.isLowRamDevice == true)"))
        // body() обрывается на скобке runCatching: запасной путь - сразу за ней
        val tail = vm.substring(vm.indexOf("private fun playSceneBudget(): Long") + b.length).trimStart()
        assertTrue("ошибка запроса - прежний бюджет", tail.startsWith(".getOrDefault(com.vibetoon.domain.render.PlaySceneCache.DEFAULT_BUDGET)"))
    }

    @Test fun trimLevelsDeliveredOnAndroid14StillFreePlayCaches() {
        // Android 14+ присылает приложению только UI_HIDDEN (20) и BACKGROUND (40): оба уровня отдают кэш сцен и сетки
        for (level in listOf(20, 40, 60, 80)) {
            assertTrue(EditorTrimPolicy.dropPlayScenes(level))
            assertTrue(EditorTrimPolicy.dropDeformCaches(level))
        }
        assertFalse(EditorTrimPolicy.dropPlayScenes(5))
        val trim = body(vm, "fun onTrimMemory(level: Int)")
        assertTrue(trim.contains("if (trim.dropPlayScenes(level)) playScenes.clear()"))
        assertTrue("рисунки Play посреди Play не сбрасываются", trim.contains("trim.dropPlayScenes(level) && !_playing.value) resetPlayCells(drop = true)"))
        assertTrue("формы не трогаются посреди экспорта", trim.contains("EditorLeave.trimFormsAllowed(_export.value is ExportUi.Running)"))
    }

    // ---------- 2. Liquify: стык со сменой кадра, Play и сворачиванием ----------

    @Test fun liquifyStrokeIsClosedBeforeTheLayerDrawingCanChange() {
        val close = body(vm, "private fun closeLiquifyStroke()")
        assertTrue(close.contains("if (grab != LIQ_GRAB) return"))
        assertTrue(close.indexOf("finishLiquify()") < close.indexOf("grab = 0"))

        val sf = body(vm, "fun setFrame(frame: Int) {")
        assertTrue("тот же кадр - мазок не прерывается", sf.indexOf("if (f == _frame.value) return") < sf.indexOf("closeLiquifyStroke()"))
        assertTrue("до смены кадра и подмены рисунков", sf.indexOf("closeLiquifyStroke()") < sf.indexOf("_frame.value = f"))
        assertTrue(sf.indexOf("closeLiquifyStroke()") < sf.indexOf("updateCells(f)"))

        val play = body(vm, "    fun play() {")
        assertTrue(play.indexOf("closeLiquifyStroke()") in 0 until play.indexOf("_playing.value = true"))

        val paused = body(vm, "fun onAppPaused()")
        assertTrue(paused.contains("closeLiquifyStroke()"))
        assertTrue("история и сохранение - до снимка пикселей", paused.indexOf("closeLiquifyStroke()") < paused.indexOf("capturePaintBeforePause()"))
        assertTrue(paused.indexOf("closeLiquifyStroke()") < paused.indexOf("delay(250)"))
    }

    @Test fun restOfTheGestureAfterClosingDoesNothing() {
        // движения и отмена того же жеста при grab = 0 ничего не делают - второй мазок не начинается сам
        val move = body(vm, "fun boneMove(sx: Float, sy: Float)")
        assertTrue(move.indexOf("if (grab == 0) return") < move.indexOf("liquifyMove(sx, sy)"))
        val cancel = body(vm, "fun boneCancel()")
        assertTrue(cancel.contains("if (grab == LIQ_GRAB) finishLiquify()"))
        // finishLiquify без открытого мазка: before = null -> только запись файла при изменениях
        val fin = body(vm, "private fun finishLiquify()")
        assertTrue(fin.contains("liqLast = null"))
        assertTrue(fin.contains("liqSave()"))
        // мазок не начинается во время Play, Undo ждёт закрытия мазка
        assertTrue(body(vm, "private fun liquifyDown(sx: Float, sy: Float): Boolean").contains("if (_playing.value) return false"))
        assertTrue(vm.contains("stroke = stroker != null || vecLayer >= 0 || smudgeCh != null || liqLast != null"))
    }

    @Test fun liquifyCommitStillNamesTheShownDrawing() {
        // запись истории берёт рисунок, показанный СЕЙЧАС: поэтому мазок закрывается до смены кадра
        val commit = body(vm, "private fun commitLiquifyStroke(before: IntArray): Boolean")
        assertTrue(commit.contains("op.cellFile = cellShown[id]"))
        assertTrue(commit.contains("op.fromLiquify = true"))
    }

    // ---------- 3. подсказка о тяжёлом Play ----------

    @Test fun loadHintRuleOncePerProjectAtTheLastStep() {
        assertFalse(PlaybackProxy.loadHintDue(1f, "p1", null))
        assertFalse(PlaybackProxy.loadHintDue(0.75f, "p1", null))
        assertTrue(PlaybackProxy.loadHintDue(0.5f, "p1", null))
        assertFalse("уже была в этом проекте", PlaybackProxy.loadHintDue(0.5f, "p1", "p1"))
        assertTrue("другой проект - снова", PlaybackProxy.loadHintDue(0.5f, "p2", "p1"))
        assertFalse("без проекта - нет", PlaybackProxy.loadHintDue(0.5f, null, null))
        assertEquals(PlaybackProxy.MIN_SCALE, PlaybackProxy.AUTO_STEPS.last())
    }

    @Test fun autoReachesHintAfterTwoStepsOnAnyRefreshRate() {
        for (hz in listOf(60f, 90f, 120f, 144f)) {
            val a = PlaybackProxy.AutoScale(1f, hz)
            var shownFor: String? = null
            var hints = 0
            repeat(20_000) {
                if (a.onTick(5) && PlaybackProxy.loadHintDue(a.scale, "p", shownFor)) { shownFor = "p"; hints++ }
            }
            assertEquals("$hz Гц", 0.5f, a.scale, 1e-4f)
            assertEquals("$hz Гц: подсказка ровно один раз", 1, hints)
        }
        // без отставания - ни ступеней, ни подсказки
        val calm = PlaybackProxy.AutoScale(1f, 144f)
        repeat(5_000) { assertFalse(calm.onTick(0)) }
        assertEquals(1f, calm.scale, 0f)
    }

    @Test fun hintIsWiredOnlyIntoAutoStep() {
        val play = body(vm, "    fun play() {")
        // прежняя проводка «Авто» не изменилась
        assertTrue(play.contains("Mode.AUTO && ready && playAuto.onTick(if (target >= f) target - f else 0)"))
        val step = play.indexOf("RenderHost.view?.setPlaybackScale(playAuto.scale)")
        val due = play.indexOf("PlaybackProxy.loadHintDue(playAuto.scale, projectId, playLoadHintFor)")
        assertTrue(step in 0 until due)
        assertTrue(play.contains("playLoadHintFor = projectId"))
        assertTrue(play.contains("UiState.Message(\"$hint\")"))
        assertTrue(vm.contains("private var playLoadHintFor: String? = null"))
    }

    @Test fun hintTranslatedAndNamesRealLabels() {
        val tools = listOf(File("tools/i18n"), File("../tools/i18n")).first { it.exists() }
        val ru = File(tools, "pairs2.py").readText()
        val line = ru.lines().firstOrNull { it.startsWith("$hint|") }
        assertTrue("нет EN", line != null)
        val en = line!!.substringAfter('|')
        assertTrue(en.contains("“Play only the current scene”") && en.contains("“Light during Play”"))
        assertTrue(File(tools, "pairs_zh.py").readText().lines().any { it.startsWith("$en|") })
        assertTrue(File(tools, "pairs_ja.py").readText().lines().any { it.startsWith("$en|") })
        // подписи в подсказке - настоящие
        assertTrue(kt("ui/timeline/ScenesUi.kt").contains("Text(\"Play только в текущей сцене\""))
        assertTrue(ru.contains("\nОблегчённо при Play: по 1 рисунку до и после|"))
        assertTrue(file("src/main/res/values-ja/strings.xml").readText().contains("この端末では再生が重いため"))
        assertTrue(file("src/main/res/values-zh-rCN/strings.xml").readText().contains("播放对此设备负担较重"))
        assertTrue(file("src/main/res/values-en/strings.xml").readText().contains("Play is heavy for this device"))
    }

    // ---------- 4. документация ----------

    @Test fun docsDescribeTheAuditAndDeviceClasses() {
        val guide = doc("docs/DEVICE_CLASSES_RU.md")
        for (s in listOf("Бюджетный планшет", "Средний класс", "120/144 Гц", "Разрешение при Play", ".tsproj"))
            assertTrue("в памятке нет: $s", guide.contains(s))
        assertTrue(doc("docs/CHANGELOG_RU.md").contains("## 0.5.5"))
        assertTrue(doc("docs/SPRINT_SETTINGS_RU.md").contains("### 0.5.5"))
        assertTrue(doc("docs/testing/TESTING_GUIDE_RU.md").contains("## 102. 0.5.5"))
    }
}
