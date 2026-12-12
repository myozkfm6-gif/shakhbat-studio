package com.vibetoon

import com.vibetoon.domain.model.MergePlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.5.4 (финальная проверка перед релизом):
 *  1) слияние слоёв с символом: раньше снимок кадра молча уничтожал внутреннюю анимацию символа (а сам символ в снимке
 *     пропадал - формы символа не снимались) и все рисунки покадрового слоя, кроме текущего. Теперь MergePlan.Result.Guard
 *     и окно выбора: группа, общий символ, копия кадра (исходные слои целы) или слияние с потерей анимации;
 *  2) подсказка в уроках: группа слоёв или иерархия привязок вместо плоского слияния;
 *  3) единый журнал изменений 0.4.8-0.5.3 на четырёх языках и тело релиза.
 */
class Release054Test {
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

    private val hint = "Для объединения частей с символами без потери анимации используйте Группу слоёв или Иерархию привязок, а не плоское слияние слоёв"

    // ---------- MergePlan: символ и покадровые слои ----------

    @Test fun symbolInSelectionAsksInsteadOfSilentSnapshot() {
        // покадровое тело + символ «лицо»: раньше - Snapshot без предупреждения (анимации у символа «нет» по ключам)
        val plan = MergePlan.plan(listOf(MergePlan.Node(1, pixel = false, frames = true), MergePlan.Node(2, pixel = false, symbol = true)))
        assertEquals(MergePlan.Result.Guard(listOf(1, 2), symbols = listOf(2), frames = listOf(1)), plan)
    }

    @Test fun symbolAloneWithPlainLayerAlsoAsks() {
        val up = MergePlan.plan(listOf(MergePlan.Node(1), MergePlan.Node(2, pixel = false, symbol = true)))
        assertEquals(MergePlan.Result.Guard(listOf(1, 2), listOf(2), emptyList()), up)
        val down = MergePlan.plan(listOf(MergePlan.Node(5, pixel = false, symbol = true), MergePlan.Node(6)))
        assertEquals(MergePlan.Result.Guard(listOf(5, 6), listOf(5), emptyList()), down)
    }

    @Test fun frameByFrameLayersAskToo() {
        val plan = MergePlan.plan(listOf(MergePlan.Node(1, pixel = false, frames = true), MergePlan.Node(2)))
        assertEquals(MergePlan.Result.Guard(listOf(1, 2), emptyList(), listOf(1)), plan)
    }

    @Test fun guardWinsOverPixelPathEvenIfFlagsLookPlain() {
        // защита от ошибок флагов: символ никогда не уходит в пиксели нижнего слоя
        val plan = MergePlan.plan(listOf(MergePlan.Node(1), MergePlan.Node(2, symbol = true)))
        assertTrue(plan is MergePlan.Result.Guard)
    }

    @Test fun refusalsStillComeFirst() {
        val sym = MergePlan.Node(2, pixel = false, symbol = true)
        assertEquals(MergePlan.Result.Refuse(MergePlan.TOO_FEW), MergePlan.plan(listOf(sym)))
        assertEquals(MergePlan.Result.Refuse(MergePlan.GROUP), MergePlan.plan(listOf(MergePlan.Node(1, isGroup = true), sym)))
        assertEquals(MergePlan.Result.Refuse(MergePlan.LOCKED), MergePlan.plan(listOf(MergePlan.Node(1, locked = true), sym)))
        assertEquals(MergePlan.Result.Refuse(MergePlan.HIDDEN), MergePlan.plan(listOf(MergePlan.Node(1), sym.copy(visible = false))))
    }

    @Test fun oldPathsUnchangedWithoutSymbols() {
        assertTrue(MergePlan.plan(listOf(MergePlan.Node(1), MergePlan.Node(2))) is MergePlan.Result.Pixels)
        assertEquals(MergePlan.Result.Snapshot(listOf(1, 2), false), MergePlan.plan(listOf(MergePlan.Node(1, pixel = false), MergePlan.Node(2))))
        assertEquals(MergePlan.Result.Snapshot(listOf(1, 2), true), MergePlan.plan(listOf(MergePlan.Node(1, animated = true), MergePlan.Node(2, plainTop = false))))
    }

    @Test fun choicesKeepAnimationFirstAndLossLast() {
        val c = MergePlan.choices()
        assertEquals(listOf(MergePlan.Choice.GROUP, MergePlan.Choice.SYMBOL, MergePlan.Choice.BAKE_COPY, MergePlan.Choice.FLATTEN), c)
        assertTrue(MergePlan.keepsAnimation(MergePlan.Choice.GROUP))
        assertTrue(MergePlan.keepsAnimation(MergePlan.Choice.SYMBOL))
        assertTrue(MergePlan.keepsAnimation(MergePlan.Choice.BAKE_COPY))
        assertFalse(MergePlan.keepsAnimation(MergePlan.Choice.FLATTEN))
    }

    @Test fun sharedSymbolKeepsTheTiming() {
        // новый экземпляр по умолчанию - Hold (первая форма на всех кадрах): анимация лица и тела замерла бы
        val t = MergePlan.keepTiming(symDur = 12, projectFrames = 96, clipStart = 0)
        assertEquals(96, t.duration)
        assertEquals(com.vibetoon.domain.project.SymbolPlayback.ONCE, t.mode)
        // внутренний кадр = кадр сцены на всём проекте
        for (f in listOf(0, 1, 11, 12, 50, 95))
            assertEquals(f, com.vibetoon.domain.project.SymbolPlayback.localFrame(t.mode, f, t.duration, 0, animated = true))
        assertEquals(200, MergePlan.keepTiming(200, 96, 0).duration)   // длинное содержимое не обрезается
        assertEquals(86, MergePlan.keepTiming(5, 96, 10).duration)     // плашка с 10-го кадра
        assertEquals(1, MergePlan.keepTiming(0, 0, 0).duration)
    }

    @Test fun bakedCopyGoesRightAboveTheTopLayer() {
        assertEquals(listOf(10, 11, 99, 12), MergePlan.bakeOrder(listOf(10, 11, 12), 11, 99))
        assertEquals(listOf(10, 11, 12, 99), MergePlan.bakeOrder(listOf(10, 11, 12), 12, 99))
        assertEquals(listOf(10, 11, 99), MergePlan.bakeOrder(listOf(10, 11), 77, 99))   // якоря нет в корне - наверх
        assertEquals(listOf(10, 99), MergePlan.bakeOrder(listOf(10), null, 99))
    }

    // ---------- проводка VM и окна ----------

    @Test fun mergeLayersMarksSymbolsAndFramesAndAsks() {
        val ml = body(vm, "fun mergeLayers(ids: Set<Int>)")
        assertTrue(ml.contains("symbol = mediaKindOf(id) == MediaKind.SYMBOL, frames = mergeFramesLayer(id)"))
        assertTrue(ml.contains("is com.vibetoon.domain.model.MergePlan.Result.Guard ->"))
        assertTrue(ml.contains("_mergeGuard.value = MergeGuard(plan.leaves.toSet(), plan.symbols.size, plan.frames.size)"))
        assertFalse(ml.contains("groupSelected("))   // спринт 54: само слияние группу не создаёт
        assertTrue(vm.lines().first { it.contains("private fun mergeFramesLayer(") }.contains("it.kind == MediaKind.IMAGE && it.cells.size >= 2"))
        // «Слить вниз» идёт тем же планом - символ под слоем тоже спрашивает
        assertTrue(body(vm, "fun mergeDown(").contains("mergeLayers(setOf(id, below.id))"))
    }

    @Test fun eachChoiceIsWired() {
        val r = body(vm, "fun resolveMergeGuard(")
        assertTrue(r.contains("Choice.GROUP -> { applySelection(ids, ids.last()); groupSelected() }"))
        assertTrue(r.contains("Choice.SYMBOL -> { applySelection(ids, ids.last()); createSymbol(null, asFrames = false); keepSymbolTiming(ids) }"))
        val kt = body(vm, "private fun keepSymbolTiming(")
        assertTrue(kt.contains("MergePlan.keepTiming(media[gi].symDur, duration(), _clips.value[iid]?.start ?: 0)"))
        assertTrue(kt.contains("SymbolPlayback.flags(p.mode)"))
        assertFalse(kt.contains("checkpoint("))   // часть создания символа: Undo убирает символ целиком
        assertTrue(r.contains("Choice.BAKE_COPY -> mergeSnapshot(ids, losesAnimation = false, keepSources = true)"))
        assertTrue(r.contains("Choice.FLATTEN -> mergeSnapshot(ids, losesAnimation = true)"))
        assertTrue(r.contains("Слои изменились: повторите слияние"))   // слои удалили, пока окно было открыто
        assertTrue(r.indexOf("_mergeGuard.value = null") < r.indexOf("when (choice)"))
        assertTrue(vm.contains("fun dismissMergeGuard() { _mergeGuard.value = null }"))
    }

    @Test fun snapshotRendersSymbolFormOfThisFrame() {
        val snap = body(vm, "private fun mergeSnapshot(")
        assertTrue(snap.contains("val symC = if (hasSymbols) prerenderSymbols(frame0) else com.vibetoon.domain.project.ExportSymbolForms.Set.EMPTY"))
        assertTrue(snap.contains("buildSceneAt(st.fps, leaf, symCache = symC)(frame0)"))
        assertTrue(snap.contains("if (hasSymbols) withContext(kotlinx.coroutines.NonCancellable) { runCatching { restoreAfterExport() } }"))
        assertTrue(snap.contains("catch (t: kotlinx.coroutines.CancellationException) { throw t }"))
        // одна запись Undo и проверка «слои изменились» до неё - как в спринте 54
        assertTrue(snap.indexOf("Слои изменились") < snap.indexOf("checkpoint(\"merge\", force = true)"))
    }

    @Test fun bakeCopyKeepsSourcesHiddenAndUntouched() {
        val snap = body(vm, "private fun mergeSnapshot(")
        val keep = snap.substring(snap.indexOf("if (keepSources) {"), snap.indexOf("} else {", snap.indexOf("if (keepSources) {")))
        assertTrue(keep.contains("copy(visible = false)"))
        assertTrue(keep.contains("MergePlan.bakeOrder(rootBefore, top, newId)"))
        assertFalse(keep.contains("deleteSelected("))   // исходные слои не удаляются
        assertTrue(snap.indexOf("checkpoint(\"merge\", force = true)") < snap.indexOf("if (keepSources) {"))
        assertTrue(snap.contains("Кадр запечён в новый слой «\${item.name}»"))
    }

    @Test fun dialogOffersChoicesAndHint() {
        val shell = kt("ui/shell/EditorShell.kt")
        assertTrue(shell.contains("val mergeGuard by vm.mergeGuard.collectAsStateWithLifecycle()"))
        assertTrue(shell.contains("MergeGuardDialog(g, onPick = { vm.resolveMergeGuard(it) }, onDismiss = { vm.dismissMergeGuard() })"))
        val dlg = body(shell, "internal fun MergeGuardDialog(")
        assertTrue(dlg.contains("MergePlan.choices()"))
        assertTrue(dlg.contains(hint))
        for (s in listOf("Слияние с символом", "Объединить в группу (анимация сохранится)", "Создать общий символ (анимация сохранится)",
                "Запечь кадр в новый слой (исходные слои скроются)", "Слить с потерей анимации (Undo вернёт)", "Отмена"))
            assertTrue(s, dlg.contains("\"$s\""))
        assertTrue(dlg.contains("MaterialTheme.colorScheme.error"))   // вариант с потерей - красным
    }

    @Test fun tutorialsCarryTheHint() {
        val tut = kt("ui/projects/TutorialsScreen.kt")
        assertEquals(2, Regex(Regex.escape("tip = \"$hint.\"")).findAll(tut).count())
        assertTrue(tut.indexOf("tip = \"$hint.\"") > tut.indexOf("TutorialStep(\"Группы и символы\""))
        assertTrue(tut.lastIndexOf("tip = \"$hint.\"") > tut.indexOf("Tutorial(\"Иерархия трансформаций\""))
    }

    @Test fun newStringsTranslatedToAllLanguages() {
        val tools = listOf(File("tools/i18n"), File("../tools/i18n")).first { it.exists() }
        val ru = File(tools, "pairs2.py").readText()
        val zh = File(tools, "pairs_zh.py").readText()
        val ja = File(tools, "pairs_ja.py").readText()
        val keys = listOf("Слияние с символом", "Слияние покадрового слоя", hint, "$hint.", "Объединить в группу (анимация сохранится)",
            "Создать общий символ (анимация сохранится)", "Запечь кадр в новый слой (исходные слои скроются)", "Слить с потерей анимации (Undo вернёт)",
            "Кадр запечён в новый слой «{}». Исходные слои скрыты, но не изменены: анимация и остальные кадры сохранены (Undo уберёт копию)")
        for (k in keys) {
            val line = ru.lines().firstOrNull { it.startsWith("$k|") }
            assertTrue("нет EN: $k", line != null)
            val en = line!!.substringAfter('|')
            assertTrue("нет zh: $en", zh.lines().any { it.startsWith("$en|") })
            assertTrue("нет ja: $en", ja.lines().any { it.startsWith("$en|") })
        }
        for (res in listOf("values", "values-en", "values-ja", "values-zh-rCN")) {
            val xml = file("src/main/res/$res/strings.xml").readText()
            assertTrue(res, xml.length > 1000)
        }
        assertTrue(file("src/main/res/values-ja/strings.xml").readText().contains("シンボルとの結合"))
        assertTrue(file("src/main/res/values-zh-rCN/strings.xml").readText().contains("与元件合并"))
    }

    // ---------- журнал изменений и тело релиза ----------

    @Test fun unifiedChangelogInFourLanguages() {
        for (lang in listOf("RU", "EN", "ZH", "JA")) {
            val t = doc("docs/release/CHANGELOG_0.4.8-0.5.3_$lang.md")
            assertTrue(lang, t.contains("0.4.8") && t.contains("0.5.3"))
            assertTrue(lang, t.contains("VibeToon Joint License 1.0") && t.contains("THIRD_PARTY_NOTICES.txt"))
            assertTrue(lang, t.contains(".tsproj"))
            assertTrue(lang, t.contains("2250"))
        }
    }

    @Test fun releaseNotesAndChangelogUpdated() {
        val notes = doc("docs/RELEASE_NOTES_RU.md")
        assertTrue(notes.contains("Слияние с символом"))
        assertTrue(notes.contains("0.4.8") && notes.contains("0.5.3"))
        assertTrue(notes.contains("Требования к устройству"))
        val log = doc("docs/CHANGELOG_RU.md")
        assertTrue(log.indexOf("0.5.4") in 0 until log.indexOf("0.5.3"))
        assertTrue(doc("docs/testing/TESTING_GUIDE_RU.md").contains("Слияние с символом"))
        assertTrue(doc("docs/SPRINT_SETTINGS_RU.md").contains("Слияние с символом"))
    }
}
