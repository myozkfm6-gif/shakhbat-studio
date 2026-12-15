package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.Effect
import com.vibetoon.domain.anim.EffectMath
import com.vibetoon.domain.anim.EffectRecordCache
import com.vibetoon.domain.anim.EffectTracks
import com.vibetoon.domain.anim.FrameEcho
import com.vibetoon.domain.anim.TimeQuant
import com.vibetoon.domain.project.EffectScope
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import com.vibetoon.domain.render.LayerTransform
import com.vibetoon.domain.ui.EffectPlayGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.7.4 (последний проход перед релизом): «глазик» эффекта (вкл/выкл без потери параметров и ключей, Undo, кэш),
 * единое сообщение при правке эффекта во время Play, кружок цвета у «Заливки» и «Лассо-заливки», проверка
 * оптимизации (без лишних копий цепочек и записей), регрессии, переводы, версия и документы.
 */
class Release074Test {

    private val layer = 100_001

    private fun src(path: String) = File("src/main/java/com/vibetoon/$path").readText()
    private fun body(s: String, head: String): String {
        val i = s.indexOf(head)
        assertTrue("нет: $head", i >= 0)
        var depth = 0; var j = s.indexOf('{', i)
        while (j < s.length) { if (s[j] == '{') depth++ else if (s[j] == '}') { depth--; if (depth == 0) return s.substring(i, j + 1) }; j++ }
        return s.substring(i)
    }

    private fun fx(type: Int, vararg p: Pair<Int, Float>): Effect {
        val e = EffectMath.create(type)!!
        val list = e.p.toMutableList(); for ((i, v) in p) list[i] = v
        return e.copy(p = list)
    }

    private fun chain(vararg e: Effect): List<Effect> = EffectTracks.assignSlots(e.toList())

    // ---------------------------------------------------------------- 1. «Глазик»: данные, запись шейдера, трансформации

    @Test fun effectsAreOnByDefaultAndCopyKeepsTheFlag() {
        val e = fx(EffectMath.BLUR)
        assertTrue("новый эффект включён", e.enabled)
        val off = e.copy(enabled = false)
        assertFalse(off.copy(p = off.p.map { it + 1f }).enabled)          // правка параметра не включает эффект
        assertEquals(e.p, off.copy(enabled = true).p)                      // параметры сохраняются
    }

    @Test fun disabledShaderEffectsGiveNoRecordButKeepTheirPlace() {
        val list = chain(fx(EffectMath.BLUR), fx(EffectMath.GLOW), fx(EffectMath.PIXELATE))
        assertEquals(3, EffectMath.records(list, 0f).size)
        val off = list.toMutableList().also { it[1] = it[1].copy(enabled = false) }
        val r = EffectMath.records(off, 0f)
        assertEquals(listOf(EffectMath.BLUR, EffectMath.PIXELATE), r.map { it[0].toInt() })
        assertEquals(1, off[1].slot)                                        // слот (ключи) остаётся за эффектом
        assertTrue(EffectMath.records(list.map { it.copy(enabled = false) }, 0f).isEmpty())
    }

    @Test fun disabledTransformEffectsDoNotMoveTheObject() {
        val anim = Animation()
        val path = chain(fx(EffectMath.MOVE_PATH, 3 to 10f, 4 to 24f))
        val t0 = LayerTransform(dx = 5f, dy = 7f)
        val moved = EffectTracks.applyTransform(layer, path, anim, 24, 24, t0)
        assertTrue(moved.dx != 5f || moved.dy != 7f)
        assertSame("выключенное «Движение по пути» - на месте", t0, EffectTracks.applyTransform(layer, path.map { it.copy(enabled = false) }, anim, 24, 24, t0))
        val spin = chain(fx(EffectMath.SPIN), fx(EffectMath.BLUR))
        val off = spin.toMutableList().also { it[0] = it[0].copy(enabled = false) }
        assertSame(t0, EffectTracks.applyTransform(layer, off, anim, 24, 24, t0))
        // ось растяжения: выключенная не тянет и не маскирует
        val axis = chain(fx(EffectMath.STRETCH_AXIS, 0 to 2f))
        assertTrue(EffectTracks.stretches(mapOf(layer to axis), anim, 0).isNotEmpty())
        assertTrue(EffectTracks.stretches(mapOf(layer to axis.map { it.copy(enabled = false) }), anim, 0).isEmpty())
        assertTrue(EffectTracks.stretchMasks(mapOf(layer to axis.map { it.copy(enabled = false) }), anim, 0).isEmpty())
    }

    @Test fun disabledFrameEchoAndTimeQuantGiveNoCopiesAndNoSteps() {
        val echo = chain(fx(EffectMath.FRAME_ECHO, 0 to 2f, 1 to 1f, 2 to 0.5f, 3 to 0f, 4 to 0.8f))
        assertEquals(2, FrameEcho.copies(mapOf(layer to echo), Animation(), 5).size)
        assertTrue(FrameEcho.copies(mapOf(layer to echo.map { it.copy(enabled = false) }), Animation(), 5).isEmpty())
        val tq = chain(fx(EffectMath.TIME_QUANT, 0 to 8f, 2 to 0f))
        assertEquals(mapOf(layer to 3), TimeQuant.frames(mapOf(layer to tq), Animation(), 5, 24) { emptyList() })
        assertTrue(TimeQuant.frames(mapOf(layer to tq.map { it.copy(enabled = false) }), Animation(), 5, 24) { emptyList() }.isEmpty())
    }

    @Test fun animatedValuesKeepTheFlag() {
        val list = chain(fx(EffectMath.BLUR, 0 to 4f)).map { it.copy(enabled = false) }
        val anim = Animation().withKey(EffectTracks.id(layer, list[0].slot, 0), 0, LayerTransform(dx = 1f))
            .withKey(EffectTracks.id(layer, list[0].slot, 0), 10, LayerTransform(dx = 9f))
        val at = EffectTracks.at(layer, list, anim, 5f)
        assertEquals(5f, at[0].p[0], 0.01f)                                  // ключи работают и у выключенного
        assertFalse(at[0].enabled)
    }

    // ---------------------------------------------------------------- 2. Кэш: без копий, пока ничего не выключено

    @Test fun enabledFilterReturnsTheSameInstancesWhenNothingIsOff() {
        val a = chain(fx(EffectMath.BLUR), fx(EffectMath.GLOW))
        val b = chain(fx(EffectMath.PIXELATE))
        val map = mapOf(layer to a, layer + 1 to b)
        assertSame(a, EffectScope.enabled(a))
        assertSame("та же карта - кэш записей 0.7.2 узнаёт цепочки по ссылке", map, EffectScope.enabledOnly(map))
        val offA = a.toMutableList().also { it[0] = it[0].copy(enabled = false) }
        val allOff = b.map { it.copy(enabled = false) }
        val f = EffectScope.enabledOnly(mapOf(layer to offA, layer + 1 to allOff, layer + 2 to b))
        assertEquals(listOf(EffectMath.GLOW), f.getValue(layer).map { it.type })
        assertNull("слой без включённых эффектов - без эффектов", f[layer + 1])
        assertSame("нетронутая цепочка - тот же список", b, f[layer + 2])
    }

    @Test fun staticRecordCacheHitsAndDisabledTimeEffectsDoNotBreakIt() {
        val cache = EffectRecordCache()
        val list = chain(fx(EffectMath.BLUR), fx(EffectMath.LINE_BOIL))
        assertFalse("«Кипение линий» - зависит от времени", EffectRecordCache.isStatic(list))
        val off = list.toMutableList().also { it[1] = it[1].copy(enabled = false) }
        val shown = EffectScope.enabled(off)
        assertTrue("выключенное - не мешает кэшу статичных", EffectRecordCache.isStatic(shown))
        var n = 0
        repeat(5) { cache.records(layer, shown, null) { n++; EffectMath.records(shown, 0f) } }
        assertEquals("записи собраны один раз", 1, n)
        assertEquals(4L, cache.hits)
    }

    @Test fun viewModelFiltersOncePerChainChangeAndEverywhereItRenders() {
        val vm = src("ui/MainViewModel.kt")
        val on = body(vm, "private fun fxOn()")
        assertTrue("пересчёт - только при смене fxLayers", on.contains("it.first === src") && on.contains("EffectScope.enabledOnly(src)"))
        assertTrue(body(vm, "private fun fxAt(frame: Int)").contains("active(fxOn(), frame"))
        assertTrue(body(vm, "private fun fxOf(id: Int, frame: Int)").contains("fxOn()[id]"))
        assertTrue("экспорт - без выключенных", vm.contains("val fxl = com.vibetoon.domain.project.EffectScope.enabledOnly(fxlAll)"))
        assertTrue("слой с выключенным путём - на своём месте (экспорт)", vm.contains("MovePath.ownIds(sceneOptions.attachments, com.vibetoon.domain.project.EffectScope.active(fxlAll, pf)"))
        assertTrue("и на холсте", body(vm, "private fun fxPathPlaces(").contains("EffectScope.active(fxLayers, _frame.value, ::cellsOf)"))
        assertTrue("записи эффектов - через кэш 0.7.2", body(vm, "private fun fxNow()").contains("fxAt(_frame.value)") && vm.contains("cache?.records(id, chain, a, compute)"))
    }

    @Test fun projectJsonStoresOnlyTheOffFlagAndOldProjectsStayOn() {
        val e = chain(fx(EffectMath.BLUR), fx(EffectMath.GLOW, 0 to 0.5f))
        val list = listOf(e[0], e[1].copy(enabled = false))
        val json = ProjectJson.encode(ProjectData(ProjectMeta("p", "P", 100, 100), fx = mapOf(layer to list)))
        assertEquals("\"on\" пишется только у выключенных", 1, Regex("\"on\"").findAll(json).count())
        val back = ProjectJson.decode(json).getOrThrow().fx.getValue(layer)
        assertTrue(back[0].enabled); assertFalse(back[1].enabled)
        assertEquals(list[1].p, back[1].p)
        assertEquals(list[1].slot, back[1].slot)
        val pj = src("domain/project/ProjectJson.kt")
        assertTrue(pj.contains("if (!e.enabled) it[\"on\"] = false"))
        assertTrue("старые проекты без \"on\" - эффект включён", pj.contains("enabled = o[\"on\"] != false"))
    }

    @Test fun toggleIsOneUndoStepForLayersGroupsAndSharedChains() {
        val vm = src("ui/MainViewModel.kt")
        val t = body(vm, "fun toggleEffectEnabled(index: Int)")
        assertTrue(t.contains("fxPlayBlocked()"))
        assertTrue("общая цепочка вложенных слоёв группы", t.contains("editGroupFx(\"group-fx-eye\", force = true)"))
        assertTrue("свой эффект слоя или группы - одна запись истории", t.contains("editFx(\"fx-eye\", force = true, target = layer)"))
        assertTrue(t.contains("e.copy(enabled = !e.enabled)") && t.contains("lockedNotice()"))
        assertTrue("checkpoint внутри editFx", body(vm, "private fun editFx(").contains("checkpoint(key, force)"))
        assertTrue("снимок Undo хранит цепочки", body(vm, "private fun snapshot()").contains("fxLayers"))
    }

    @Test fun inspectorShowsAnEyeLikeLayerVisibility() {
        val ui = src("ui/inspector/InspectorPanel.kt")
        val tab = body(ui, "private fun EffectsTab(vm: MainViewModel)")
        assertTrue(tab.contains("vm.toggleEffectEnabled(idx)"))
        assertTrue(tab.contains("Icons.Default.Visibility else androidx.compose.material.icons.Icons.Default.VisibilityOff"))
        assertTrue("выключенный - серый значок и бледная шапка", tab.contains("onSurface.copy(alpha = 0.4f)") && tab.contains("if (e.enabled) 1f else 0.45f"))
        assertTrue(tab.contains("L(\"Видимость эффекта\")"))
        assertTrue("кнопки «Выше/Ниже/Удалить» на месте", tab.contains("vm.moveEffect(idx, -1)") && tab.contains("vm.moveEffect(idx, 1)") && tab.contains("vm.removeEffect(idx)"))
        assertTrue(ui.contains("import androidx.compose.material.icons.filled.VisibilityOff"))
    }

    // ---------------------------------------------------------------- 3. Правка эффекта во время Play

    @Test fun playNoticeIsThrottled() {
        assertTrue(EffectPlayGuard.shouldNotify(1000L, -1L))
        assertFalse("ползунок не заваливает сообщениями", EffectPlayGuard.shouldNotify(1000L + EffectPlayGuard.REPEAT_MS - 1, 1000L))
        assertTrue(EffectPlayGuard.shouldNotify(1000L + EffectPlayGuard.REPEAT_MS, 1000L))
        assertTrue("часы назад - показываем", EffectPlayGuard.shouldNotify(10L, 1000L))
        assertTrue(EffectPlayGuard.MESSAGE.contains("паузу") && EffectPlayGuard.BANNER.contains("паузу"))
    }

    @Test fun everyEffectEditGoesThroughTheSamePlayGuard() {
        val vm = src("ui/MainViewModel.kt")
        val guard = body(vm, "private fun fxPlayBlocked()")
        assertTrue(guard.contains("EffectPlayGuard.shouldNotify") && guard.contains("UiState.Message(com.vibetoon.domain.ui.EffectPlayGuard.MESSAGE)"))
        val entries = listOf(
            "private fun editGroupFx(", "fun keyGroupEffects()", "fun moveGroupEffectKeys(delta: Int)", "fun deleteGroupEffectKeys()",
            "fun applyEffectToPickedFrames(index: Int)", "fun applyEffectToAllFrames(index: Int)", "fun addEffect(type: Int)",
            "fun removeEffect(index: Int)", "fun moveEffect(index: Int, dir: Int)", "fun toggleEffectEnabled(index: Int)",
            "private fun editEffectValues(", "private fun editEffectStyle(", "fun setEffectColor(index: Int, argb: Long)",
            "fun pickEffectColor(index: Int)", "fun pickContourColor(index: Int, slot: Int)", "fun toggleTurb()",
            "fun setTurbParam(which: Int, v: Float)", "fun drawMovePath(on: Boolean = true)", "fun chooseMovePath(pathId: Int)", "fun detachFromPath(id: Int)"
        )
        for (h in entries) {
            val b = body(vm, h)
            assertTrue("проверка Play: $h", b.contains("fxPlayBlocked()"))
            assertFalse("без «тихого» выхода в Play: $h", b.contains("if (_playing.value) return"))
        }
        assertFalse("старое отдельное сообщение групп - заменено единым", vm.contains("Остановите воспроизведение перед редактированием эффектов группы"))
        // все параметры эффектов - через эти входы
        assertTrue(body(vm, "fun setEffectParam(index: Int, param: Int, v: Float)").contains("editEffectValues("))
        for (h in listOf("fun setContourSide(", "fun setContourFlow(", "fun setContourColor(", "fun addContourColor(", "fun removeContourColor("))
            assertTrue(h, vm.substring(vm.indexOf(h)).substringBefore('\n').let { it.contains("editEffectStyle(") } || body(vm, h).contains("editEffectStyle("))
    }

    @Test fun effectsTabShowsAPauseBannerDuringPlay() {
        val tab = body(src("ui/inspector/InspectorPanel.kt"), "private fun EffectsTab(vm: MainViewModel)")
        assertTrue(tab.contains("if (playing)") && tab.contains("EffectPlayGuard.BANNER") && tab.contains("vm.pause()"))
        assertTrue(tab.contains("Text(\"Пауза\""))
    }

    // ---------------------------------------------------------------- 4. Кружок цвета у «Заливки» и «Лассо-заливки»

    @Test fun fillAndLassoFillShowTheColorCircle() {
        val sh = src("ui/shell/EditorShell.kt")
        val row = body(sh, "private fun RasterToolRow(")
        val fill = row.substring(row.indexOf("RasterTool.FILL ->"), row.indexOf("RasterTool.PIPETTE ->"))
        assertTrue("заливка", fill.contains("FillColorDot(color, onColor)"))
        assertTrue("«Слой контура» 0.7.3 на месте", fill.contains("vm.setFillRefLayer(rid)"))
        val lasso = row.substring(row.indexOf("RasterTool.LASSO_FILL ->"), row.indexOf("RasterTool.SELECT ->"))
        assertTrue("лассо-заливка", lasso.contains("FillColorDot(color, onColor)"))
        assertTrue("строка прокручивается - кружок не налезает на соседей", row.contains("Modifier.horizontalScroll(rasterScroll)") && row.contains("val rasterScroll = rememberScrollState()"))
        val dot = body(sh, "private fun FillColorDot(")
        assertTrue("как у кисти: 28 dp в зоне касания 36 dp", dot.contains("Modifier.size(36.dp)") && dot.contains("Modifier.size(28.dp)"))
        assertTrue(dot.contains("CircleShape") && dot.contains("clickable(onClick = onClick)"))
        // оба места панели инструментов (телефон и планшет) открывают одно окно цвета, цвет общий с кистью
        assertEquals(2, Regex("RasterToolRow\\(vm, [a-zA-Z.]+, color\\) \\{ openColor\\(\\) \\}").findAll(sh).count())
        assertTrue("окно цвета", sh.contains("if (showColor) com.vibetoon.ui.inspector.ColorPickerDialog("))
        assertTrue("выбранный цвет - цвет кисти, заливки и лассо", sh.contains("LaunchedEffect(color) { vm.setBrushColor(color.toInt()) }"))
        assertTrue("пипетка обновляет кружок", sh.contains("vm.pickedColor.collect { color = it }"))
    }

    // ---------------------------------------------------------------- 5. Регрессии

    @Test fun earlierFeaturesStayInPlace() {
        val vm = src("ui/MainViewModel.kt")
        assertTrue("кэш записей эффектов 0.7.2", vm.contains("private val fxRecordCache = com.vibetoon.domain.anim.EffectRecordCache()"))
        assertTrue("заливка «Слой контура» 0.7.3", vm.contains("private fun fillRefProblem(target: Int, ref: Int)"))
        assertTrue("клипы за длиной проекта 0.7.3", vm.contains("private fun resizeProjectFollowing(d: Int)"))
        assertTrue("опорная точка", vm.contains("livePivotWorld"))
        assertTrue("смена фигуры пути на всех кадрах 0.7.0", vm.contains("MovePath.shapeEdit("))
        val ui = src("ui/inspector/InspectorPanel.kt")
        assertTrue(ui.contains("MovePathTools(vm, e, selectedId)") && ui.contains("private fun ContourStyleTools("))
        assertTrue(src("ui/shell/CleanBrushPicker.kt").contains("BrushPickerSpec"))
        assertTrue(src("ui/MainScreen.kt").contains("AngleBadgePlacement"))
    }

    // ---------------------------------------------------------------- 6. Переводы, урок, версия и документы

    @Test fun translationsCoverNewStrings() {
        val res = File("src/main/res")
        val ru = File(res, "values/strings.xml").readText()
        for (k in listOf("Видимость эффекта", "Цвет заливки", EffectPlayGuard.MESSAGE, EffectPlayGuard.BANNER)) assertTrue("ru: $k", ru.contains(">$k<"))
        val en = File(res, "values-en/strings.xml").readText()
        for (s in listOf(">Effect visibility<", ">Fill color<")) assertTrue("en: $s", en.contains(s))
        val zh = File(res, "values-zh-rCN/strings.xml").readText()
        for (s in listOf(">效果可见性<", ">填充颜色<")) assertTrue("zh: $s", zh.contains(s))
        val ja = File(res, "values-ja/strings.xml").readText()
        for (s in listOf(">エフェクトの表示<", ">塗りつぶしの色<")) assertTrue("ja: $s", ja.contains(s))
    }

    @Test fun tutorialMentionsTheEye() {
        val t = src("ui/projects/TutorialsScreen.kt")
        assertTrue(t.contains("Видимость эффекта"))
    }

    @Test fun versionAndDocsAre074() {
        val gradle = File("build.gradle.kts").readText()
        val code = Regex("versionCode = (\\d+)").find(gradle)!!.groupValues[1].toInt()
        assertTrue(code >= 74 && Regex("versionName = \"0\\.(7|8|9)\\.\\d+\"").containsMatchIn(gradle))
        val notes = File("../docs/RELEASE_NOTES_RU.md").readText()
        assertTrue(notes.contains("0.7.4") && notes.contains("глазик"))
        val log = File("../docs/CHANGELOG_RU.md").readText()
        assertTrue(log.contains("## 0.7.4") && log.contains("0.6.1–0.7.4"))
        val guide = File("../docs/testing/TESTING_GUIDE_RU.md").readText()
        assertTrue(guide.contains("0.7.4") && guide.contains("глазик") && guide.contains("Лассо-заливк"))
        assertTrue(File("../docs/SPRINT_SETTINGS_RU.md").readText().contains("0.7.4"))
    }
}
