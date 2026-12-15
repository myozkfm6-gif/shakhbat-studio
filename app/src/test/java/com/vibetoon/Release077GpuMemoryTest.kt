package com.vibetoon

import com.vibetoon.domain.project.Clip
import com.vibetoon.domain.project.SymbolFormCache
import com.vibetoon.domain.render.TextureBudget
import com.vibetoon.domain.render.TextureEvents
import com.vibetoon.domain.render.TextureRelease
import com.vibetoon.domain.render.TextureResidency
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.7.7 (дополнение, без смены версии; Honor Pad 10, ~46 картинок и символов): «Не хватает памяти GPU… Скройте лишние
 * слои - показ восстановится сам» - а после скрытия слоёв новые картинки не загружались до перезапуска.
 * Причины: скрытие ничего не освобождало (вытеснение было только «ленивым»), формы скрытых символов были закреплены,
 * отклонённые загрузки повторялись лишь по таймеру и при новой сборке сцены, а бюджет считался один раз по свободной
 * памяти в момент создания GL-контекста. Теперь: активное освобождение скрытых слоёв/символов и далёких плашек,
 * немедленный повтор ждавших места загрузок, таймер повтора без новой сцены и рост бюджета при свободной памяти.
 */
class Release077GpuMemoryTest {
    private val mib = TextureBudget.MIB
    private val gib = 1024L * mib

    private fun file(p: String): File = listOf(File(p), File("app/$p"), File(p.removePrefix("../"))).first { it.exists() }
    private val vm by lazy { file("src/main/java/com/vibetoon/ui/MainViewModel.kt").readText() }
    private val view by lazy { file("src/main/java/com/vibetoon/render/VtGLSurfaceView.kt").readText() }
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

    // ---- бюджет: рост во время работы, пока у устройства есть свободная память ----

    @Test fun ceilingFitsModernTablets() {
        // 8 ГБ (Honor Pad 10) - четверть памяти (~2 ГБ, не больше ELASTIC_MAX); 6 ГБ - 1.5 ГБ; 12 ГБ - потолок
        assertEquals(TextureBudget.ELASTIC_MAX, TextureBudget.ceiling(8 * gib, false, 16384))
        assertEquals(1536 * mib, TextureBudget.ceiling(6 * gib, false, 16384))
        assertEquals(TextureBudget.ELASTIC_MAX, TextureBudget.ceiling(12 * gib, false, 16384))
        // прежние ограничения слабых устройств сохраняются
        assertEquals(160 * mib, TextureBudget.ceiling(4 * gib, true, 8192))
        assertEquals(256 * mib, TextureBudget.ceiling(8 * gib, false, 2048))
        assertEquals(TextureBudget.MAX_32BIT, TextureBudget.ceiling(8 * gib, false, 8192, is64Bit = false))
        assertEquals(TextureBudget.DEFAULT, TextureBudget.ceiling(0, false, 0))
        assertTrue(TextureBudget.ceiling(512 * mib, false, 4096) >= TextureBudget.MIN)
    }

    @Test fun startBudgetUnchangedSoOldDevicesBehaveTheSame() {
        // стартовый расчёт прежний (TextureMemoryTest): рост - только по факту нехватки и только при свободной памяти
        val b8 = TextureBudget.compute(8 * gib, 6 * gib, false, 16384)
        assertTrue(b8 in 900 * mib..1024 * mib)
        assertEquals(300 * mib, TextureBudget.compute(8 * gib, 600 * mib, false, 8192))
    }

    @Test fun budgetGrowsWhileDeviceHasFreeMemory() {
        // Honor Pad 10: на старте свободно было мало (бюджет 600 МБ), теперь свободно 4 ГБ - бюджет растёт
        val start = 600 * mib
        val grown = TextureBudget.grow(start, 8 * gib, 4 * gib, 256 * mib, false, false, 16384)
        assertTrue(grown > start)
        assertTrue(grown <= TextureBudget.ceiling(8 * gib, false, 16384))
        // половина свободной памяти сверх порога и запаса: 4096 - 256 - 819 = ~3021 МБ -> +1510 МБ, но не выше потолка
        assertEquals(TextureBudget.ELASTIC_MAX, grown)
        // свободно немного - рост небольшой и не съедает запас системы
        val small = TextureBudget.grow(start, 8 * gib, 1400 * mib, 200 * mib, false, false, 16384)
        val reserve = TextureBudget.reserve(8 * gib)
        assertEquals(start + (1400 * mib - 200 * mib - reserve) / 2, small)
    }

    @Test fun budgetNeverGrowsUnderMemoryPressure() {
        val start = 900 * mib
        assertEquals(start, TextureBudget.grow(start, 8 * gib, 4 * gib, 256 * mib, true, false, 16384))       // lowMemory
        assertEquals(start, TextureBudget.grow(start, 8 * gib, 900 * mib, 300 * mib, false, false, 16384))   // нет запаса
        assertEquals(start, TextureBudget.grow(start, 0, 4 * gib, 0, false, false, 16384))                    // неизвестно
        // уже на потолке
        val cap = TextureBudget.ceiling(8 * gib, false, 16384)
        assertEquals(cap, TextureBudget.grow(cap, 8 * gib, 6 * gib, 0, false, false, 16384))
        // слабые устройства - не выше прежних пределов
        assertEquals(160 * mib, TextureBudget.grow(150 * mib, 4 * gib, 3 * gib, 0, false, true, 8192))
        assertEquals(TextureBudget.MAX_32BIT, TextureBudget.grow(300 * mib, 8 * gib, 6 * gib, 0, false, false, 8192, is64Bit = false))
        assertEquals(1024 * mib, TextureBudget.reserve(10 * gib))
        assertEquals(512 * mib, TextureBudget.reserve(2 * gib))
    }

    @Test fun nativeCeilingMatchesKotlin() {
        val h = file("src/main/cpp/render/TextureBudgetPolicy.h").readText()
        assertTrue(h.contains("constexpr size_t kMaxBudget = 2048u * kMiB;"))
        assertEquals(2048 * mib, TextureBudget.ELASTIC_MAX)
        assertTrue(h.contains("inline std::vector<int> releasePlan(const std::vector<Candidate>& cands, const std::vector<int>& requested)"))
        assertTrue(file("src/test/cpp/TextureBudgetPolicyTest.cpp").readText().contains("releasePlan(rc, {13, 10, 10, 11, 12, 99})"))
    }

    // ---- учёт отсутствующих текстур: немедленный повтор и таймер ----

    @Test fun freedMemoryRetriesWaitingUploadsImmediately() {
        val r = TextureResidency(retryMs = 5000, warnEveryMs = 20000)
        r.onEvents(listOf(TextureEvents.Event(TextureEvents.REJECTED_BUDGET, 7), TextureEvents.Event(TextureEvents.REJECTED_SIZE, 9)), 1000)
        assertTrue(r.waitingForRoom)
        assertTrue(r.toReload(intArrayOf(7, 9), 1500).isEmpty())   // раньше - ждать 5 с и новой сборки сцены
        assertTrue(r.freed())
        assertEquals(listOf(7), r.toReload(intArrayOf(7, 9), 1500))   // сразу; слишком большая (9) - нет
        assertFalse(r.waitingForRoom)
        assertFalse(r.freed())   // ждать нечего
        assertTrue(9 in r.nonResident)
    }

    @Test fun freedDoesNotSpamWarnings() {
        val r = TextureResidency(retryMs = 5000, warnEveryMs = 20000)
        assertTrue(r.onEvents(listOf(TextureEvents.Event(TextureEvents.REJECTED_BUDGET, 7)), 0).warning != null)
        r.freed()
        assertNull(r.onEvents(listOf(TextureEvents.Event(TextureEvents.REJECTED_BUDGET, 7)), 100).warning)
    }

    @Test fun retryTimerOnlyForUploadsInScene() {
        val r = TextureResidency(retryMs = 5000)
        assertNull(r.nextRetryAt(intArrayOf(1, 2)))
        r.onEvents(listOf(TextureEvents.Event(TextureEvents.REJECTED_BUDGET, 7)), 1000)
        r.onEvents(listOf(TextureEvents.Event(TextureEvents.REJECTED_BUDGET, 8)), 2000)
        r.onEvents(listOf(TextureEvents.Event(TextureEvents.EVICTED, 3)), 2000)
        assertEquals(6000L, r.nextRetryAt(intArrayOf(7, 8, 3)))
        assertEquals(7000L, r.nextRetryAt(intArrayOf(8)))
        assertNull(r.nextRetryAt(intArrayOf(3)))   // вытесненная грузится при появлении в сцене, таймер не нужен
        assertNull(r.nextRetryAt(intArrayOf(5)))   // скрытый (не в сцене) слой таймер не крутит
        r.forget(7); r.forget(8)
        assertFalse(r.waitingForRoom)
        r.onEvents(listOf(TextureEvents.Event(TextureEvents.REJECTED_BUDGET, 4)), 0)
        r.onEvents(listOf(TextureEvents.Event(TextureEvents.EVICTED, 4)), 1)   // потом вытеснена - уже не ждёт места
        assertFalse(r.waitingForRoom)
        r.onEvents(listOf(TextureEvents.Event(TextureEvents.REJECTED_BUDGET, 4)), 2)
        r.clear()
        assertFalse(r.waitingForRoom)
    }

    // ---- что освобождать ----

    @Test fun plateDistance() {
        val c = Clip(100, 200)
        assertEquals(0, TextureRelease.distance(null, 5000))
        assertEquals(0, TextureRelease.distance(c, 100))
        assertEquals(0, TextureRelease.distance(c, 199))
        assertEquals(1, TextureRelease.distance(c, 200))
        assertEquals(50, TextureRelease.distance(c, 50))
        assertEquals(0, TextureRelease.distance(Clip(100, 200, loop = true), 5000))
        assertEquals(48, TextureRelease.farFrames(24))
        assertEquals(24, TextureRelease.farFrames(8))
        assertEquals(120, TextureRelease.farFrames(60))
        // слой в группе: виден только на плашке группы
        val parents = mapOf(1 to 10)
        val clips = mapOf(1 to Clip(0, 1000), 10 to Clip(0, 100))
        assertEquals(400, TextureRelease.chainDistance(1, 499, { parents[it] }, { clips[it] }))
    }

    @Test fun hiddenIncludesHiddenGroups() {
        val parents = mapOf(1 to 10, 10 to 20)
        val visible = mapOf(20 to false)
        assertTrue(TextureRelease.hidden(1, { parents[it] }, { visible[it] ?: true }))
        assertFalse(TextureRelease.hidden(1, { parents[it] }, { true }))
        assertTrue(TextureRelease.hidden(1, { parents[it] }, { it != 1 }))
        // цикл в данных не зависает
        assertFalse(TextureRelease.hidden(1, { if (it == 1) 2 else 1 }, { true }))
    }

    @Test fun planReleasesHiddenAlwaysAndFarUnderPressure() {
        val hidden = setOf(3)
        val dist = mapOf(4 to 500, 5 to 10)
        fun plan(used: Long, waiting: Boolean = false) = TextureRelease.plan(listOf(5, 4, 3, 2, 1), scene = setOf(1), keep = setOf(2),
            isHidden = { it in hidden }, distanceOf = { dist[it] ?: 0 }, far = 48, used = used, budget = 1000, waiting = waiting)
        // память свободна: только скрытый (3); в сцене (1) и закреплённый (2) - никогда
        assertArrayEquals(intArrayOf(3), plan(100))
        // занято >= 70 %: и далёкая плашка (4); близкая (5) остаётся
        assertArrayEquals(intArrayOf(3, 4), plan(700))
        // загрузка ждёт места - то же, даже при малой занятости
        assertArrayEquals(intArrayOf(3, 4), plan(100, waiting = true))
        assertTrue(TextureRelease.pressure(0, 1000, true))
        assertFalse(TextureRelease.pressure(699, 1000, false))
        assertFalse(TextureRelease.pressure(5000, 0, false))
    }

    @Test fun hiddenSymbolsFreeTheirFormsAndMembers() {
        // экземпляры: 100 и 101 - символ 50 (101 в сцене), 102 - символ 60 (скрыт), 103 - символ 70 (далеко)
        val inst = listOf(100 to 50, 101 to 50, 102 to 60, 103 to 70)
        val hidden = setOf(102)
        val dist = mapOf(103 to 300)
        fun defs(pressure: Boolean) = TextureRelease.releasableDefs(inst, setOf(101), { it in hidden }, { dist[it] ?: 0 }, 48, pressure)
        assertEquals(setOf(60), defs(false))
        assertEquals(setOf(60, 70), defs(true))
        // формы освобождаются только у этих символов и не закреплённые
        val forms = mapOf(9001 to 50, 9002 to 60, 9003 to 60, 9004 to 70)
        assertArrayEquals(intArrayOf(9002, 9003), TextureRelease.formsOf(forms, setOf(60), emptySet()))
        assertArrayEquals(intArrayOf(9003, 9004), TextureRelease.formsOf(forms, setOf(60, 70), setOf(9002)))
        assertArrayEquals(IntArray(0), TextureRelease.formsOf(forms, emptySet(), emptySet()))
    }

    @Test fun formCacheReportsDefinitionOfEachTexture() {
        val c = SymbolFormCache(1000)
        c.put(SymbolFormCache.Key(5, 0, true), SymbolFormCache.Entry(11, floatArrayOf(0f, 0f, 1f, 1f), 10, c.gen), emptySet())
        c.put(SymbolFormCache.Key(6, 2, false), SymbolFormCache.Entry(12, floatArrayOf(0f, 0f, 1f, 1f), 10, c.gen), emptySet())
        assertEquals(mapOf(11 to 5, 12 to 6), c.texDefs())
    }

    // ---- подключение ----

    @Test fun viewModelWiring() {
        val ev = body(vm, "private fun handleTextureEvents(")
        assertTrue(ev.contains("residency.freed()"))
        assertTrue(ev.contains("onTextureBudgetRejected()"))
        assertTrue(ev.contains("scheduleTextureRetry()"))
        assertTrue(ev.indexOf("residency.onEvents(") < ev.indexOf("residency.freed()"))
        val rej = body(vm, "private fun onTextureBudgetRejected()")
        assertTrue(rej.contains("RenderHost.view?.growTextureBudget()"))
        assertTrue(rej.contains("scheduleTextureRelease(urgent = true)"))
        val rel = body(vm, "private fun releaseHiddenTextures()")
        assertTrue(rel.contains("TextureRelease.plan("))
        assertTrue(rel.contains("TextureRelease.releasableDefs("))
        assertTrue(rel.contains("formCache.texDefs()"))
        assertTrue(rel.contains("view.releaseTextures(ids)"))
        assertTrue(rel.contains("val evictable = lastEvictable ?: return"))   // только восстановимые без потерь
        val push = body(vm, "private fun pushScene()")
        assertTrue(push.contains("if (!_playing.value) scheduleTextureRelease()"))
        val pinned = body(vm, "private fun pinnedForms()")
        assertTrue(pinned.contains("if (shown == null || inst.id in shown) out += formKey(inst, def, f)"))
        assertTrue(body(vm, "private fun prewarmForms(").contains("if (hiddenByEye(inst.id, parents)) continue"))
        assertTrue(body(vm, "private fun buildAliases(").contains("if (fresh == null && !hid) requestForm("))
        val retry = body(vm, "private fun scheduleTextureRetry()")
        assertTrue(retry.contains("residency.nextRetryAt(wanted)"))
        // предупреждение то же (переводы есть), снимается, когда место освободилось
        assertTrue(vm.contains("\"Не хватает памяти GPU: часть слоёв временно показана без обновления. Скройте лишние слои - показ восстановится сам\""))
        assertTrue(body(vm, "private fun dismissGpuWarning()").contains("_state.value = UiState.Idle"))
    }

    @Test fun rendererWiring() {
        assertTrue(view.contains("fun growTextureBudget(): Long?"))
        assertTrue(view.contains("TextureBudget.grow(cur, mi.totalMem, mi.availMem, mi.threshold, mi.lowMemory,"))
        assertTrue(view.contains("val budget = maxOf(textureBudget(maxTex), TextureMemoryHost.grownBytes)"))
        assertTrue(view.contains("queueEvent { vtRenderer.releaseTextures(ids) }"))
        assertTrue(file("src/main/java/com/vibetoon/nativebridge/RenderNative.kt").readText().contains("external fun releaseTextures(renderer: Long, ids: IntArray): Int"))
        val jni = file("src/main/cpp/jni/RenderBridge.cpp").readText()
        assertTrue(jni.contains("Java_com_vibetoon_nativebridge_RenderNative_releaseTextures"))
        val cpp = file("src/main/cpp/render/Renderer.cpp").readText()
        val rel = body(cpp, "int Renderer::releaseTextures(")
        assertTrue(rel.contains("texbudget::releasePlan(evictionCandidates(-1), requested)"))
        assertTrue(rel.contains("evictTexture(id)"))   // событие «вытеснена» - Kotlin вернёт текстуру, когда слой снова в сцене
        // проверка закрепления общая с LRU
        val cand = body(cpp, "std::vector<texbudget::Candidate> Renderer::evictionCandidates(")
        assertTrue(cand.contains("c.pinned = id == keepId || live.count(id) || !evictable_.count(id) || modifiedTex_.count(id);"))
        assertTrue(body(cpp, "bool Renderer::ensureRoom(").contains("evictionCandidates(keepId)"))
    }

    @Test fun docsAndVersion() {
        assertTrue(file("../docs/CHANGELOG_RU.md").readText().contains("Память GPU освобождается при скрытии слоёв"))
        assertTrue(file("../docs/testing/TESTING_GUIDE_RU.md").readText().contains("## 130."))
        assertTrue(file("../docs/SPRINT_SETTINGS_RU.md").readText().contains("`TextureRelease`"))
        // 0.7.8: версия - 0.7.7 или новее
        assertTrue(Regex("versionName = \"0\\.(7\\.([7-9]|\\d\\d)|[89]\\.\\d+)\"").containsMatchIn(file("build.gradle.kts").readText()))
    }
}
