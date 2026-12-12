package com.vibetoon

import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.SymbolFormCache
import com.vibetoon.domain.render.PlayCellTextures
import com.vibetoon.domain.render.PlaybackProxy
import com.vibetoon.domain.render.TextureBudget
import com.vibetoon.domain.render.UniqueQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.5.0: плавность Play (рисунки покадровых слоёв на GPU один раз за Play, черновые формы символов, очередь форм без
 * повторов, кэши рендерера не сбрасываются снимками) и «Разрешение при Play» (уменьшенный буфер сцены только в Play).
 */
class Release050Test {

    private fun file(p: String): File = listOf(File(p), File("app/$p")).first { it.exists() }
    private fun kt(p: String) = file("src/main/java/com/vibetoon/$p").readText()
    private fun cpp(p: String) = file("src/main/cpp/$p").readText()
    private val vm by lazy { kt("ui/MainViewModel.kt") }
    private val renderer by lazy { cpp("render/Renderer.cpp") }

    /** Тело функции: от первой «{» после [start] до парной «}». */
    private fun body(text: String, start: String): String {
        val i = text.indexOf(start)
        assertTrue("нет $start", i >= 0)
        var depth = 0; var j = text.indexOf('{', i); val from = j
        while (j < text.length) {
            if (text[j] == '{') depth++ else if (text[j] == '}') { depth--; if (depth == 0) break }
            j++
        }
        return text.substring(from, j + 1)
    }

    private val MIB = TextureBudget.MIB

    // ---------- «Разрешение при Play»: режимы и правила ----------

    @Test fun modeCodesRoundTripAndDefaultIsAuto() {
        for (m in PlaybackProxy.Mode.entries) assertEquals(m, PlaybackProxy.Mode.of(m.code))
        assertEquals(PlaybackProxy.Mode.AUTO, PlaybackProxy.Mode.of(null))
        assertEquals(PlaybackProxy.Mode.AUTO, PlaybackProxy.Mode.of("мусор"))
        assertEquals(PlaybackProxy.Mode.AUTO, PlaybackProxy.DEFAULT)
        assertEquals("play_proxy", PlaybackProxy.PREF)
        assertEquals(listOf("off", "auto", "75", "50"), PlaybackProxy.Mode.entries.map { it.code })
    }

    @Test fun fullQualityOutsidePlay() {
        assertTrue(PlaybackProxy.active(playing = true, painting = false, exporting = false))
        assertFalse("пауза", PlaybackProxy.active(playing = false, painting = false, exporting = false))
        assertFalse("штрих", PlaybackProxy.active(playing = true, painting = true, exporting = false))
        assertFalse("экспорт", PlaybackProxy.active(playing = true, painting = false, exporting = true))
    }

    @Test fun sceneScaleFollowsModeAndClamps() {
        assertEquals(1f, PlaybackProxy.sceneScale(PlaybackProxy.Mode.OFF, 0.5f), 1e-6f)
        assertEquals(0.75f, PlaybackProxy.sceneScale(PlaybackProxy.Mode.P75, 1f), 1e-6f)
        assertEquals(0.5f, PlaybackProxy.sceneScale(PlaybackProxy.Mode.P50, 1f), 1e-6f)
        assertEquals(0.75f, PlaybackProxy.sceneScale(PlaybackProxy.Mode.AUTO, 0.75f), 1e-6f)
        assertEquals("не ниже 50%", 0.5f, PlaybackProxy.sceneScale(PlaybackProxy.Mode.AUTO, 0.1f), 1e-6f)
        assertEquals(1f, PlaybackProxy.sceneScale(PlaybackProxy.Mode.AUTO, 3f), 1e-6f)
    }

    @Test fun autoStartsLowerOnlyOnHugeScreens() {
        assertEquals(1f, PlaybackProxy.autoStart(1080, 2400), 1e-6f)      // телефон 2.6 Мп
        assertEquals(0.75f, PlaybackProxy.autoStart(2560, 1600), 1e-6f)   // планшет 4.1 Мп
        assertEquals(1f, PlaybackProxy.autoStart(0, 0), 1e-6f)
        assertEquals(1f, PlaybackProxy.autoStart(-5, 100), 1e-6f)
    }

    @Test fun autoStepsDownOnlyWhenPlayFallsBehindAndNeverBackUp() {
        val a = PlaybackProxy.AutoScale()
        // разогрев не считается: даже большое отставание не снижает масштаб
        repeat(PlaybackProxy.AutoScale.GRACE_TICKS) { assertFalse(a.onTick(10)) }
        assertEquals(1f, a.scale, 1e-6f)
        // окно без отставания - масштаб тот же
        repeat(PlaybackProxy.AutoScale.WINDOW) { assertFalse(a.onTick(0)) }
        assertEquals(1f, a.scale, 1e-6f)
        // отстаёт треть окна - ступень вниз
        var stepped = false
        repeat(PlaybackProxy.AutoScale.WINDOW) { i -> if (a.onTick(if (i % 3 == 0) 3 else 0)) stepped = true }
        assertTrue(stepped)
        assertEquals(0.75f, a.scale, 1e-6f)
        // после ступени - снова разогрев, затем следующая ступень и предел 50%
        repeat(PlaybackProxy.AutoScale.GRACE_TICKS + PlaybackProxy.AutoScale.WINDOW) { a.onTick(5) }
        assertEquals(0.5f, a.scale, 1e-6f)
        repeat(5 * (PlaybackProxy.AutoScale.GRACE_TICKS + PlaybackProxy.AutoScale.WINDOW)) { assertFalse(a.onTick(9)) }
        assertEquals(0.5f, a.scale, 1e-6f)
        // хорошие кадры не поднимают обратно в пределах одного Play
        repeat(500) { a.onTick(0) }
        assertEquals(0.5f, a.scale, 1e-6f)
    }

    @Test fun autoIgnoresSingleFrameJitter() {
        val a = PlaybackProxy.AutoScale()
        repeat(PlaybackProxy.AutoScale.GRACE_TICKS + 10 * PlaybackProxy.AutoScale.WINDOW) { assertFalse(a.onTick(1)) }
        assertEquals(1f, a.scale, 1e-6f)
    }

    // ---------- рисунки покадровых слоёв на GPU ----------

    @Test fun cellBytesAndScaledSides() {
        assertEquals(2048L * 2048L * 4L * 4L / 3L, PlaybackProxy.cellBytes(2048, 2048, 1f))
        assertEquals(1024L * 1024L * 4L * 4L / 3L, PlaybackProxy.cellBytes(2048, 2048, 0.5f))
        assertEquals(1, PlaybackProxy.scaledSide(1, 0.5f))
        assertEquals(1, PlaybackProxy.scaledSide(0, 0.5f))
        assertEquals(1536, PlaybackProxy.scaledSide(2048, 0.75f))
    }

    @Test fun cellScaleFitsWholeRangeOrRefuses() {
        val cells = List(16) { 2048 to 2048 }   // 16 рисунков 2048²: 100% - 21.3 МБ каждый с mip (341 МБ), 75% - 12 МБ (192 МБ)
        // «Авто»: 100% не влезает в 256 МБ, 75% - влезает
        assertEquals(0.75f, PlaybackProxy.cellScale(PlaybackProxy.Mode.AUTO, cells, 256L * MIB)!!, 1e-6f)
        assertEquals(1f, PlaybackProxy.cellScale(PlaybackProxy.Mode.AUTO, cells, 1024L * MIB)!!, 1e-6f)
        // «Выкл»: только 100%, иначе прежний путь (не уменьшает рисунки молча)
        assertNull(PlaybackProxy.cellScale(PlaybackProxy.Mode.OFF, cells, 256L * MIB))
        assertEquals(1f, PlaybackProxy.cellScale(PlaybackProxy.Mode.OFF, cells, 1024L * MIB)!!, 1e-6f)
        assertEquals(0.5f, PlaybackProxy.cellScale(PlaybackProxy.Mode.P50, cells, 256L * MIB)!!, 1e-6f)
        // частичный кэш не берётся: в цикле LRU выбрасывал бы ровно следующий рисунок
        assertNull(PlaybackProxy.cellScale(PlaybackProxy.Mode.AUTO, List(400) { 2048 to 2048 }, 256L * MIB))
        assertNull(PlaybackProxy.cellScale(PlaybackProxy.Mode.AUTO, emptyList(), 256L * MIB))
    }

    @Test fun cellsInRangeListsEachDrawingOnce() {
        val cells = listOf(FrameCell(0, "a.png"), FrameCell(4, "b.png"), FrameCell(8, "a.png"), FrameCell(12, "c.png"))
        assertEquals(listOf("a.png", "b.png", "c.png"), PlaybackProxy.cellsInRange(cells, 0, 20))
        assertEquals(listOf("b.png", "a.png"), PlaybackProxy.cellsInRange(cells, 5, 9))
        assertEquals("до первого начала держится первый рисунок", listOf("a.png"), PlaybackProxy.cellsInRange(listOf(FrameCell(3, "a.png"), FrameCell(6, "b.png")), 0, 2))
        assertEquals(listOf("c.png"), PlaybackProxy.cellsInRange(cells, 30, 40))
        assertTrue(PlaybackProxy.cellsInRange(cells, 5, 4).isEmpty())
        assertTrue(PlaybackProxy.cellsInRange(emptyList(), 0, 10).isEmpty())
    }

    @Test fun playCellsUploadOncePerDrawing() {
        val pc = PlayCellTextures(100L * MIB)
        val k = pc.key(7, "f1.png", 0.75f)
        assertEquals(75, k.scalePercent)
        val e = pc.begin(k)
        assertNotNull(e)
        assertTrue(pc.owns(e!!.texId))
        assertNull("второй заказ того же рисунка не грузит заново", pc.begin(k))
        assertNotNull("грузится - уже можно ссылаться", pc.usable(k))
        assertFalse(pc.isReady(k))
        assertTrue(pc.ready(k, 10L * MIB, "/p/f1.png", 111L, 222L).isEmpty())
        assertTrue(pc.isReady(k))
        assertEquals(10L * MIB, pc.bytes)
        // другой масштаб - другая текстура
        val k50 = pc.key(7, "f1.png", 0.5f)
        val e50 = pc.begin(k50)!!
        assertTrue(e50.texId != e.texId)
        assertFalse(pc.owns(5)); assertFalse(pc.owns(PlayCellTextures.ID_BASE + PlayCellTextures.ID_SPAN))
    }

    @Test fun playCellsEvictLeastRecentlyUsedOverBudget() {
        val pc = PlayCellTextures(32L * MIB)   // минимум бюджета
        val keys = (0 until 4).map { pc.key(1, "f$it.png", 1f) }
        val ids = keys.map { pc.begin(it)!!.texId }
        assertTrue(pc.ready(keys[0], 10L * MIB, "/f0", 1, 1).isEmpty())
        assertTrue(pc.ready(keys[1], 10L * MIB, "/f1", 1, 1).isEmpty())
        assertTrue(pc.ready(keys[2], 10L * MIB, "/f2", 1, 1).isEmpty())
        pc.get(keys[0])   // свежий доступ: первым уходит f1
        assertEquals(listOf(ids[1]), pc.ready(keys[3], 10L * MIB, "/f3", 1, 1))
        assertNull(pc.get(keys[1]))
        assertEquals(30L * MIB, pc.bytes)
    }

    @Test fun playCellsInvalidateOnSaveAndFileChange() {
        val pc = PlayCellTextures(100L * MIB)
        val a = pc.key(1, "a.png", 1f); val b = pc.key(2, "b.png", 1f); val c = pc.key(3, "c.png", 1f)
        val ia = pc.begin(a)!!.texId; val ib = pc.begin(b)!!.texId; val ic = pc.begin(c)!!.texId
        pc.ready(a, 5, "/p/a.png", 10, 100); pc.ready(b, 5, "/p/b.png", 10, 100); pc.ready(c, 5, "/p/c.png", 10, 100)
        // сохранение кисти перезаписало a.png
        assertEquals(listOf(ia), pc.invalidatePath("/p/a.png"))
        assertNull(pc.get(a))
        // перед следующим Play: b.png изменился (Undo), c.png - нет
        val stale = pc.stale { p -> when (p) { "/p/b.png" -> 11L to 100L; "/p/c.png" -> 10L to 100L; else -> null } }
        assertEquals(listOf(ib), stale)
        assertTrue(pc.isReady(c))
        assertEquals(listOf("/p/c.png"), pc.paths())
        // файла больше нет - тоже устарел
        assertEquals(listOf(ic), pc.stale { null })
        assertEquals(0L, pc.bytes)
    }

    @Test fun playCellsFailuresAndEvictionEvents() {
        val pc = PlayCellTextures(100L * MIB)
        val a = pc.key(1, "a.png", 1f); val b = pc.key(1, "b.png", 1f)
        val ia = pc.begin(a)!!.texId; val ib = pc.begin(b)!!.texId
        pc.ready(a, 5, "/a", 1, 1); pc.ready(b, 5, "/b", 1, 1)
        // рендерер отклонил b: до конца Play - прежний путь, повтор не заказывается
        assertEquals(b, pc.failTex(ib))
        assertNull(pc.usable(b))
        assertNull(pc.begin(b))
        assertEquals(5L, pc.bytes)
        assertFalse(ib in pc.texIds())
        // новый Play забывает неудачи
        assertEquals(listOf(ib), pc.clearFailed())
        assertNotNull(pc.begin(b))
        // вытеснение: запись уходит, при нужде загрузится с новым id
        assertEquals(a, pc.removeTex(ia))
        assertNull(pc.get(a))
        val again = pc.begin(a)!!
        assertTrue(again.texId != ia)
        assertEquals(2, pc.clear().size)
        assertEquals(0, pc.size); assertEquals(0L, pc.bytes)
    }

    @Test fun playCellBudgetIsAQuarterWithinLimits() {
        assertEquals(32L * MIB, PlayCellTextures.budget(64L * MIB))
        assertEquals(128L * MIB, PlayCellTextures.budget(512L * MIB))
        assertEquals(256L * MIB, PlayCellTextures.budget(4096L * MIB))
        assertEquals(32L * MIB, PlayCellTextures.budget(0L))
    }

    // ---------- формы символов ----------

    @Test fun draftFormsAreSmallerAndSeparate() {
        assertNull("«Выкл» - формы как раньше", PlaybackProxy.formFactor(PlaybackProxy.Mode.OFF))
        assertEquals(1f, PlaybackProxy.formFactor(PlaybackProxy.Mode.AUTO)!!, 1e-6f)
        assertEquals(0.5f, PlaybackProxy.formFactor(PlaybackProxy.Mode.P50)!!, 1e-6f)
        assertEquals(1920 to 1080, PlaybackProxy.formDims(1920, 1080, 1f))
        assertEquals(960 to 540, PlaybackProxy.formDims(1920, 1080, 0.5f))
        val big = PlaybackProxy.formDims(10000, 5000, 1f)
        assertTrue(big.first <= 8192 && big.second <= 8192)
        val k = SymbolFormCache.Key(3, 5, true)
        assertFalse(k.draft)
        val d = k.asDraft()
        assertTrue(d.draft)
        assertTrue("черновая форма - другой ключ: не подменяет форму полного качества", d != k)
        assertEquals(k, d.asFull())
        assertEquals(d, d.asDraft())
    }

    @Test fun fullFormWinsOverDraftAsFallback() {
        val c = SymbolFormCache(100L * MIB)
        val full = SymbolFormCache.Key(1, 0, false)
        c.put(full.asDraft(), SymbolFormCache.Entry(1, floatArrayOf(0f, 0f, 1f, 1f), 10, c.gen), emptySet())
        assertEquals(full.asDraft(), c.anyOf(1, false)!!.first)
        c.put(full, SymbolFormCache.Entry(2, floatArrayOf(0f, 0f, 1f, 1f), 40, c.gen), emptySet())
        assertEquals(full, c.anyOf(1, false)!!.first)
        assertNull(c.fresh(SymbolFormCache.Key(1, 1, false).asDraft()))
    }

    @Test fun uniqueQueueKeepsOrderWithoutDuplicates() {
        val q = UniqueQueue<Int>()
        assertTrue(q.addLast(1)); assertTrue(q.addLast(2)); assertFalse(q.addLast(1))
        assertEquals(listOf(1, 2), q.toList())
        q.addFirst(2)
        assertEquals("срочный заказ - в начало без повтора", listOf(2, 1), q.toList())
        q.addFirst(2)
        assertEquals(listOf(2, 1), q.toList())
        assertTrue(2 in q); assertTrue(q.remove(2)); assertFalse(2 in q); assertFalse(q.remove(2))
        assertEquals(1, q.removeFirstOrNull()); assertNull(q.removeFirstOrNull())
        assertTrue(q.isEmpty())
        // большие очереди: проверка «уже в очереди» не перебирает очередь
        repeat(20000) { q.addLast(it) }
        repeat(20000) { assertFalse(q.addLast(it)) }
        assertEquals(20000, q.size)
        q.clear(); assertFalse(q.isNotEmpty())
    }

    // ---------- проводка: Kotlin ----------

    @Test fun playUsesGpuCellsInsteadOfPerFrameUploads() {
        val cells = body(vm, "private fun updateCells(")
        assertTrue(cells.contains("if (!plain && playCellCovers(m, file)) continue"))
        assertTrue(cells.indexOf("playCellCovers(m, file)") < cells.indexOf("RenderNative.textureUploadTicket(m.id)"))
        val aliases = body(vm, "private fun buildAliases(")
        assertTrue(aliases.contains("val cells = playCellAliases(f, sceneIds)"))
        assertTrue(vm.contains("sc.aliases = buildAliases(_frame.value, sc.textureIds)"))
        val ensure = body(vm, "private fun ensurePlayCell(")
        assertTrue(ensure.contains("playCells.usable(key)?.let { return it }"))
        assertTrue("мазок сначала в файл", ensure.indexOf("flushPaintWithRetry()") < ensure.indexOf("cellCache.load(src)"))
        assertTrue("уменьшение на пуле, не на UI-потоке", ensure.indexOf("withContext(cellCache.dispatcher)") < ensure.indexOf("createScaledBitmap"))
        assertTrue(ensure.contains("RenderHost.presentFence.hold()"))
        val play = body(vm, "fun play() {")
        assertTrue(play.contains("playCellScale = planPlayCells(firstFrame, lastFrame)"))
        assertTrue(play.indexOf("planPlayCells(") < play.indexOf("PlayWarmup.ready("))
        assertTrue(body(vm, "private suspend fun planPlayCells(").contains("PlaybackProxy.cellScale(playProxyMode, sizes, playCells.budgetBytes)"))
    }

    @Test fun playCellCachesAreInvalidatedEverywhere() {
        assertTrue(vm.contains("dropPlayCellTexturesLater(playCells.invalidatePath(destination.absolutePath))"))
        assertTrue(body(vm, "private suspend fun planPlayCells(").contains("playCells.stale {"))
        assertTrue(body(vm, "private suspend fun planPlayCells(").contains("playCells.clearFailed()"))
        assertTrue(vm.contains("resetPlayCells(drop = false)   // 0.5.0: текстуры рисунков Play прошлого проекта удаляет clearTextures"))
        assertTrue(vm.contains("resetPlayCells(drop = false)   // 0.5.0: и текстуры рисунков Play"))
        assertTrue(vm.contains("if (trim.dropPlayScenes(level) && !_playing.value) resetPlayCells(drop = true)"))
        val ev = body(vm, "private fun handleTextureEvents(")
        assertTrue(ev.contains("playCells.removeTex(e.id) else playCells.failTex(e.id)"))
        assertTrue(ev.indexOf("playCells.owns(") < ev.indexOf("residency.onEvents("))
        assertTrue(vm.contains("playCells.texIds().toIntArray()"))
    }

    @Test fun pauseRestoresFullQuality() {
        val pause = body(vm, "fun pause() {")
        assertTrue(pause.contains("RenderHost.view?.setPlaybackScale(1f)"))
        assertTrue(pause.indexOf("setPlayback(false)") < pause.indexOf("setPlaybackScale(1f)"))
        assertTrue(pause.contains("restoreFullQualityAfterPlay()"))
        val restore = body(vm, "private fun restoreFullQualityAfterPlay()")
        assertTrue(restore.contains("updateCells(f)"))
        assertTrue(restore.contains("for (k in later) requestForm(k, urgent = false)"))
        assertTrue(restore.contains("delay(PLAY_HOLD_LIMIT_MS)"))
        // штрих не начинается, пока полный рисунок не лёг в текстуру слоя
        assertTrue(vm.contains("if (id in playCellHold) {   // 0.5.0"))
        // на паузе рисунок Play остаётся только у слоёв, чья текстура ещё не догнала кадр
        assertTrue(body(vm, "private fun playCellAliases(").contains("if (!playing && m.id !in playCellHold) continue"))
    }

    @Test fun playStartsProxyFromSettings() {
        val play = body(vm, "fun play() {")
        assertTrue(play.contains("getString(com.vibetoon.domain.render.PlaybackProxy.PREF, null)"))
        assertTrue(play.contains("RenderHost.view?.setPlaybackScale(com.vibetoon.domain.render.PlaybackProxy.sceneScale(playProxyMode, playAuto.scale))"))
        assertTrue(play.indexOf("setPlaybackScale(") < play.indexOf("RenderHost.view?.setPlayback(true)"))
        assertTrue(play.contains("playAuto.onTick(if (target >= f) target - f else 0)"))
        val view = kt("render/VtGLSurfaceView.kt")
        assertTrue(view.contains("RenderNative.setPlaybackScale(handle, p.playbackScale)"))
        assertTrue(kt("nativebridge/RenderNative.kt").contains("external fun setPlaybackScale(renderer: Long, scale: Float)"))
        assertTrue(cpp("jni/RenderBridge.cpp").contains("Java_com_vibetoon_nativebridge_RenderNative_setPlaybackScale"))
    }

    @Test fun symbolFormsDuringPlayAreDraftAndRequestedOncePerFrame() {
        assertTrue(vm.contains("private val formQueue = com.vibetoon.domain.render.UniqueQueue<SymbolFormCache.Key>()"))
        val aliases = body(vm, "private fun buildAliases(")
        assertTrue(aliases.contains("if (_playing.value && f != lookaheadFrame) {"))
        assertTrue(aliases.contains("if (_playing.value) lookaheadFrame = f"))
        assertTrue(aliases.contains("formCache.fresh(key.asDraft())"))
        assertTrue(aliases.contains("formKey(inst, def, f)"))
        val worker = body(vm, "private fun kickFormWorker()")
        assertTrue(worker.contains("if (_playing.value && playFormFactor != null && !key.draft) { deferredFullForms += key; continue }"))
        assertTrue(worker.contains("symbolBitmap(def.id, key.local, 0, strict, key.draft)"))
        assertTrue(body(vm, "private fun symbolDims(").contains("if (draft) return com.vibetoon.domain.render.PlaybackProxy.formDims("))
        val forms = body(vm, "private fun formInstances()")
        assertTrue(forms.contains("if (_playing.value) formInstancesMemo?.let { return it }"))
        assertTrue(body(vm, "private fun pushScene()").contains("if (!pushForFrame) formInstancesMemo = null"))
    }

    @Test fun settingsChipsAndBackup() {
        val dlg = kt("ui/shell/SettingsDialog.kt")
        assertTrue(dlg.contains("if (TABS[tab].first == \"General\" && gridSettings != null) PlayProxyChips(gridSettings)"))
        assertTrue(dlg.contains("com.vibetoon.domain.render.PlaybackProxy.Mode.entries.forEach"))
        val theme = kt("ui/theme/AppTheme.kt")
        assertTrue(theme.contains("fun savePlayProxy() { p.edit().putString(com.vibetoon.domain.render.PlaybackProxy.PREF, playProxy).apply() }"))
        assertTrue("импорт копии перечитывает режим", body(theme, "private fun reload()").contains("playProxy = "))
    }

    // ---------- проводка: рендерер ----------

    @Test fun rendererKeepsEditorCachesAcrossSnapshots() {
        val cap = body(renderer, "bool Renderer::captureFrame(")
        assertTrue(cap.contains("auto editorGroups = std::move(groupCache_);"))
        assertTrue(cap.contains("auto editorFx = std::move(fxCache_);"))
        assertTrue(cap.indexOf("std::move(groupCache_)") < cap.indexOf("beginExport(w, h)"))
        assertTrue(cap.indexOf("releaseTargets();\n    dropFxCache();") < cap.indexOf("groupCache_ = std::move(editorGroups);"))
        val al = body(renderer, "void Renderer::setTextureAliases(")
        assertTrue(al.contains("for (int id : changed) dropFxEntry(id);"))
        assertFalse(al.contains("for (int i = 0; i < n; ++i) dropFxEntry(ids[i]);"))
    }

    @Test fun rendererProxyPassIsGpuOnlyAndGated() {
        val draw = body(renderer, "bool Renderer::drawFrame()")
        assertTrue(draw.contains("playscale::active(playback_, playScale_, exportMode_, screenFbo_, paintActive_)"))
        assertTrue(draw.contains("glBlitFramebuffer(0, 0, proxyW_, proxyH_, 0, 0, fullW, fullH, GL_COLOR_BUFFER_BIT, GL_LINEAR)"))
        assertFalse("без чтения пикселей в память", draw.contains("glReadPixels"))
        assertTrue(draw.indexOf("endProxyPass();") < draw.indexOf("drawSelection();"))
        val begin = body(renderer, "void Renderer::beginProxyPass(")
        assertTrue(begin.contains("std::swap(groupCache_, proxyGroupCache_);"))
        assertTrue(begin.contains("std::swap(fboPool_, proxyPool_);"))
        assertFalse("размер меняется без setViewport (он сбрасывает кэши)", begin.contains("setViewport("))
        val policy = cpp("render/PlaybackScalePolicy.h")
        assertTrue(policy.contains("screenFbo == 0u && !paintActive"))
        val ci = file("../.github/workflows/android-build.yml").readText()
        assertTrue(ci.contains("PlaybackScalePolicyTest"))
    }

    // ---------- переводы и урок ----------

    @Test fun translationsAndTutorial() {
        val values = listOf("values", "values-en", "values-zh-rCN", "values-ja").associateWith { file("src/main/res/$it/strings.xml").readText() }
        assertTrue(values.getValue("values").contains("Разрешение при Play"))
        assertTrue(values.getValue("values-en").contains("Playback resolution"))
        assertTrue(values.getValue("values-zh-rCN").contains("播放分辨率"))
        assertTrue(values.getValue("values-ja").contains("再生時の解像度"))
        val tut = kt("ui/projects/TutorialsScreen.kt")
        assertTrue(tut.contains("TutorialStep(\"Плавный Play: разрешение при Play\""))
        val step = tut.substringAfter("TutorialStep(\"Плавный Play: разрешение при Play\", \"").substringBefore("\"")
        assertTrue(step.length <= 380)
    }
}
