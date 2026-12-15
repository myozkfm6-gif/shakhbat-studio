package com.vibetoon

import com.vibetoon.domain.anim.TimelineAutoLength
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.FrameGroup
import com.vibetoon.domain.project.FrameMath
import com.vibetoon.domain.project.FrameRipple
import com.vibetoon.domain.project.NewProjectClose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.5.6: (1) укорочение рисунка в середине цепочки покадрового слоя подтягивает следующие рисунки (настройка
 * [FrameRipple.PREF_PULL], выкл. - прежний пустой промежуток), в том числе для группы; (2) лист «Новый проект»
 * закрывается одним надёжным путём ([NewProjectClose]) - невидимое окно листа больше не перехватывает касания.
 */
class Release056Test {
    private fun root(): File = listOf(File("src/main/java/com/vibetoon"), File("app/src/main/java/com/vibetoon")).first { it.isDirectory }
    private fun kt(path: String) = File(root(), path).readText()
    private fun res(path: String) = listOf(File("src/main/res/$path"), File("app/src/main/res/$path")).first { it.exists() }.readText()
    private fun doc(path: String) = listOf(File(path), File("../$path")).first { it.exists() }.readText()
    /** Тело функции [head]: от [opener] после подписи (для «= {}» и «\${m.id}» в значениях по умолчанию - «) {»). */
    private fun body(src: String, head: String, opener: String = "{"): String {
        val i = src.indexOf(head)
        assertTrue("нет $head", i >= 0)
        val open = src.indexOf(opener, i) + opener.length - 1
        var depth = 0
        for (k in open until src.length) {
            if (src[k] == '{') depth++
            if (src[k] == '}') { depth--; if (depth == 0) return src.substring(i, k + 1) }
        }
        return src.substring(i)
    }

    /** a[0..2) b[2..4) c[4..6) d[6..8) - на двойках. */
    private val cells = listOf(FrameCell(0, "a", 2), FrameCell(2, "b", 2), FrameCell(4, "c", 2), FrameCell(6, "d", 2))
    private fun layout(l: List<FrameCell>) = l.sortedBy { it.start }.map { "${it.file}${it.start}+${it.hold}" }
    private val max = 100_000

    // ---------------------------------------------------------------- 1. один рисунок

    @Test fun pullIsOnByDefaultAndStoredUnderItsOwnKey() {
        assertTrue(FrameRipple.PULL_DEFAULT)
        assertEquals("frame_pull_on_shrink", FrameRipple.PREF_PULL)
    }

    @Test fun shrinkingAMidChainDrawingPullsTheFollowingOnes() {
        val e = FrameRipple.resize(cells, 2, 1, 8, max, pull = true)!!
        assertEquals(listOf("a0+2", "b2+1", "c3+2", "d5+2"), layout(e.cells))
        assertEquals(2, e.target)
        // без своей длины последний рисунок не тянет проект: длину решает авто-длина у вызывающего
        assertEquals(8, e.duration)
    }

    @Test fun pullOffKeepsTheOldGap() {
        val e = FrameRipple.resize(cells, 2, 1, 8, max)!!
        assertEquals(listOf("a0+2", "b2+1", "c4+2", "d6+2"), layout(e.cells))
        assertEquals(layout(e.cells), layout(FrameRipple.resize(cells, 2, 1, 8, max, pull = false)!!.cells))
    }

    @Test fun manualGapsBetweenLaterDrawingsArePreserved() {
        val gappy = listOf(FrameCell(0, "a", 2), FrameCell(4, "b", 2), FrameCell(8, "c", 2))
        val e = FrameRipple.resize(gappy, 0, 1, 10, max, pull = true)!!
        // свободный промежуток сразу за «a» (2 кадра) и между b и c (2 кадра) - сохранены
        assertEquals(listOf("a0+1", "b3+2", "c7+2"), layout(e.cells))
    }

    @Test fun shrinkByManyFramesPullsByTheSameAmount() {
        val e = FrameRipple.resize(listOf(FrameCell(0, "a", 10), FrameCell(10, "b", 3)), 0, 4, 13, max, pull = true)!!
        assertEquals(listOf("a0+4", "b4+3"), layout(e.cells))
    }

    @Test fun drawingWithoutOwnLengthIsShortenedAndNextPulled() {
        // a тянется до b (4 кадра), b - последний, тянется до конца проекта (10)
        val open = listOf(FrameCell(0, "a"), FrameCell(4, "b"))
        val e = FrameRipple.resize(open, 0, 2, 10, max, pull = true)!!
        assertEquals(listOf("a0+2", "b2+0"), layout(e.cells))
        assertEquals("без авто-длины последний по-прежнему до конца", 8, FrameMath.lengthOf(e.cells, e.cells[1], e.duration))
    }

    @Test fun keepTailGivesTheLastOpenDrawingAnExplicitLengthSoAutoLengthCanShrink() {
        val open = listOf(FrameCell(0, "a"), FrameCell(4, "b"))
        val e = FrameRipple.resize(open, 0, 2, 10, max, pull = true, keepTail = true)!!
        assertEquals(listOf("a0+2", "b2+6"), layout(e.cells))
        val d = TimelineAutoLength.resolve(10, TimelineAutoLength.cellsEnd(open, 10), TimelineAutoLength.cellsEnd(e.cells, 10), 0, max)
        assertEquals("проект укоротился на освободившиеся кадры", 8, d)
    }

    @Test fun manualEmptyTailOfTheProjectStays() {
        // последний рисунок кончается на 8, проект 12 - пустой хвост задан вручную: авто-длина его не трогает
        val e = FrameRipple.resize(cells, 2, 1, 12, max, pull = true, keepTail = true)!!
        assertEquals(listOf("a0+2", "b2+1", "c3+2", "d5+2"), layout(e.cells))
        assertEquals(12, TimelineAutoLength.resolve(12, TimelineAutoLength.cellsEnd(cells, 12), TimelineAutoLength.cellsEnd(e.cells, 12), 0, max))
    }

    @Test fun shrinkingTheLastDrawingIsUnchangedByPull() {
        assertEquals(layout(FrameRipple.resize(cells, 6, 1, 8, max)!!.cells), layout(FrameRipple.resize(cells, 6, 1, 8, max, pull = true)!!.cells))
    }

    @Test fun extendingIsTheSameWithOrWithoutPull() {
        for (len in 3..6) assertEquals(layout(FrameRipple.resize(cells, 2, len, 8, max)!!.cells),
            layout(FrameRipple.resize(cells, 2, len, 8, max, pull = true)!!.cells))
    }

    @Test fun minusThenPlusRestoresTheChain() {
        val shrunk = FrameRipple.resize(cells, 2, 1, 8, max, pull = true)!!
        val back = FrameRipple.resize(shrunk.cells, 2, 2, shrunk.duration, max, pull = true)!!
        assertEquals(layout(cells), layout(back.cells))
    }

    @Test fun repeatedMinusStopsAtOneFrame() {
        val l = FrameRipple.resize(cells, 2, 1, 8, max, pull = true)!!.cells
        assertNull("короче 1 кадра нельзя", FrameRipple.resize(l, 2, 0, 8, max, pull = true))
        assertEquals(listOf("a0+2", "b2+1", "c3+2", "d5+2"), layout(l))
    }

    @Test fun resizeFromAGapUsesTheActiveDrawing() {
        val gappy = listOf(FrameCell(0, "a", 2), FrameCell(4, "b", 2))
        // плейхед в промежутке (кадр 3) - активный рисунок «a», его длина 2 → 1, «b» едет на кадр
        val e = FrameRipple.resize(gappy, 3, 1, 6, max, pull = true)!!
        assertEquals(listOf("a0+1", "b3+2"), layout(e.cells))
    }

    @Test fun pulledHelperShiftsOnlyTheMatchingCells() {
        val out = FrameRipple.pulled(cells, { it.start > 2 }, 1, 8, keepTail = false)
        assertEquals(listOf("a0+2", "b2+2", "c3+2", "d5+2"), layout(out))
        assertEquals(cells, FrameRipple.pulled(cells, { true }, 0, 8, keepTail = true))
    }

    // ---------------------------------------------------------------- 1b. группа

    @Test fun groupShrinkPullsTheTail() {
        val r = FrameGroup.resize(cells, setOf(2, 4), -1, 8, max, pull = true)!!
        assertEquals(listOf("a0+2", "b2+1", "c3+1", "d4+2"), layout(r.edit.cells))
        assertEquals(setOf(2, 3), r.starts)
    }

    @Test fun groupShrinkWithoutPullKeepsTheGapAsBefore() {
        val r = FrameGroup.resize(cells, setOf(2, 4), -1, 8, max)!!
        assertEquals(listOf("a0+2", "b2+1", "c3+1", "d6+2"), layout(r.edit.cells))
    }

    @Test fun groupWithAnUnpickedDrawingInsideStillPullsTheTail() {
        val r = FrameGroup.resize(cells, setOf(0, 4), -1, 8, max, pull = true)!!
        assertEquals(listOf("a0+1", "b1+2", "c3+1", "d4+2"), layout(r.edit.cells))
    }

    @Test fun groupPullKeepsGapsBehindTheGroup() {
        val gappy = listOf(FrameCell(0, "a", 2), FrameCell(2, "b", 2), FrameCell(8, "d", 2))
        val r = FrameGroup.resize(gappy, setOf(0, 2), -1, 10, max, pull = true)!!
        assertEquals(listOf("a0+1", "b1+1", "d6+2"), layout(r.edit.cells))
    }

    @Test fun groupKeepTailGivesTheLastOpenDrawingAnExplicitLength() {
        val open = listOf(FrameCell(0, "a", 2), FrameCell(2, "b", 2), FrameCell(4, "c"))
        assertEquals(listOf("a0+1", "b1+1", "c2+4"), layout(FrameGroup.resize(open, setOf(0, 2), -1, 8, max, pull = true, keepTail = true)!!.edit.cells))
        assertEquals(listOf("a0+1", "b1+1", "c2+0"), layout(FrameGroup.resize(open, setOf(0, 2), -1, 8, max, pull = true)!!.edit.cells))
    }

    @Test fun groupGrowIsTheSameWithOrWithoutPull() {
        assertEquals(layout(FrameGroup.resize(cells, setOf(2, 4), 1, 8, max)!!.edit.cells),
            layout(FrameGroup.resize(cells, setOf(2, 4), 1, 8, max, pull = true)!!.edit.cells))
    }

    @Test fun groupMinusThenPlusRestoresTheChain() {
        val shrunk = FrameGroup.resize(cells, setOf(2, 4), -1, 8, max, pull = true)!!
        val back = FrameGroup.resize(shrunk.edit.cells, shrunk.starts, 1, shrunk.edit.duration, max, pull = true)!!
        assertEquals(layout(cells), layout(back.edit.cells))
    }

    @Test fun groupAtOneFrameDoesNotMove() {
        val ones = listOf(FrameCell(0, "a", 1), FrameCell(1, "b", 1), FrameCell(2, "c", 2))
        assertNull(FrameGroup.resize(ones, setOf(0, 1), -1, 4, max, pull = true))
    }

    // ---------------------------------------------------------------- 1c. подключение, Undo, настройка

    @Test fun everyShrinkPathPassesThePullSetting() {
        val vm = kt("ui/MainViewModel.kt")
        val helper = body(vm, "private fun pullOnShrink(")
        assertTrue(helper.contains("getBoolean(com.vibetoon.domain.project.FrameRipple.PREF_PULL, com.vibetoon.domain.project.FrameRipple.PULL_DEFAULT)"))
        assertTrue(helper.contains("\"vt_app\""))
        for (f in listOf("fun nudgeFrameLength(", "fun resizeFrameCell(", "private fun planCellResize(", "private fun resizeFrameGroup(", "fun previewCellResizeDuration("))
            assertTrue("подтяжка в $f", body(vm, f, if (f.contains("resizeFrameGroup")) ") {" else "{").contains("pull = pullOnShrink(), keepTail = autoLengthOn()"))
        // левая ручка (начало рисунка) не подтягивает: конец рисунка стоит на месте
        assertFalse(body(vm, "fun resizeFrameCell(").contains("resizeStart(m.cells, start, value, duration(), TimeFormat.MAX_DURATION_FRAMES, MAX_FRAME_HOLD, pull"))
    }

    @Test fun undoIsOneStepThroughTheUsualCheckpoint() {
        val vm = kt("ui/MainViewModel.kt")
        val nudge = body(vm, "fun nudgeFrameLength(")
        // удержание «−» - одна запись Undo (как раньше), подтяжка входит в тот же снимок рисунков и длины проекта
        assertTrue(nudge.contains("commitCellEdit(m.id, edit.copy(target = _frame.value), note, undoKey = \"framelen\${m.id}\", allowShrink = true)"))
        assertTrue(body(vm, "fun resizeFrameCell(").contains("undoKey = null, allowShrink = true)"))
        assertTrue(body(vm, "private fun resizeFrameGroup(", ") {").contains("undoKey = undoKey, allowShrink = true)"))
        assertTrue(body(vm, "private fun durationAfterCells(").contains("TimelineAutoLength.resolve(d0, oldEnd, newEnd, contentEndExcept(id), TimeFormat.MAX_DURATION_FRAMES)"))
    }

    @Test fun messagesTellWhetherDrawingsWerePulledOrShifted() {
        val note = body(kt("ui/MainViewModel.kt"), "private fun cellLengthNote(")
        assertTrue(note.contains("\"Длина рисунка: \$len · следующие рисунки подтянуты (\$moved)\""))
        assertTrue(note.contains("\"Длина рисунка: \$len · следующие рисунки сдвинуты (\$moved)\""))
        assertTrue(note.contains("\"Длина рисунка: \$len\""))
    }

    @Test fun timelineSettingsHaveThePullSwitch() {
        val tl = kt("ui/timeline/TimelinePanel.kt")
        val dlg = body(tl, "private fun TimelineSettingsDialog(", ") {")
        assertTrue(dlg.contains("Text(\"Подтягивать следующие рисунки при укорочении\""))
        assertTrue(dlg.contains("onCheckedChange = { pull = it; onPull(it) }"))
        assertTrue(tl.contains("pull0: Boolean = framePullPref()"))
        assertTrue(body(tl, "private fun framePullWriter(").contains("putBoolean(com.vibetoon.domain.project.FrameRipple.PREF_PULL, on)"))
        assertTrue(body(tl, "private fun framePullPref(").contains("FrameRipple.PULL_DEFAULT"))
        // прежний вызов диалога не менялся (Release041)
        assertTrue(tl.contains("TimelineSettingsDialog(duration, fps, vm::setTimeline, vm.autoTimelineLength(), vm::setAutoTimelineLength"))   // 0.8.3: + guard0/onGuard после прежних аргументов
    }

    // ---------------------------------------------------------------- 2. лист «Новый проект»

    @Test fun closeIsRequestedOnlyOnce() {
        val c = NewProjectClose()
        assertFalse(c.closed)
        assertTrue(c.request())
        assertTrue(c.closed)
        // двойной тап «Отмена», «Назад» вслед за жестом, сторож после «Создать» - ничего не делают
        repeat(3) { assertFalse(c.request()) }
    }

    @Test fun watchdogFiresOnlyForAnOpenedSheetThatSettledHidden() {
        assertFalse("ещё не открывался - стартовое «скрыт» не считается", NewProjectClose.stuckHidden(false, true, true))
        assertFalse("открыт", NewProjectClose.stuckHidden(true, false, false))
        assertFalse("прячется (анимация идёт)", NewProjectClose.stuckHidden(true, false, true))
        assertFalse("открывается снова", NewProjectClose.stuckHidden(true, true, false))
        assertTrue("встал в «скрыт» - убрать окно", NewProjectClose.stuckHidden(true, true, true))
        assertTrue(NewProjectClose.HIDE_TIMEOUT_MS in 200L..2000L)
    }

    @Test fun sheetClosesThroughOneBoundedPath() {
        val s = kt("ui/projects/NewProjectSheet.kt")
        val sheet = body(s, "fun NewProjectSheet(")
        assertTrue(sheet.contains("val closer = remember { com.vibetoon.domain.project.NewProjectClose() }"))
        assertTrue(sheet.contains("kotlinx.coroutines.withTimeoutOrNull(com.vibetoon.domain.project.NewProjectClose.HIDE_TIMEOUT_MS) { sheetState.hide() }"))
        // после прятания (или его прерывания) лист убирается из композиции всегда
        assertTrue(sheet.contains("} finally {\n                then()"))
        assertTrue(sheet.contains("ModalBottomSheet(onDismissRequest = { if (closer.request()) dismissNow() }, sheetState = sheetState)"))
        assertFalse("прямой onDismiss без одноразового пути", sheet.contains("ModalBottomSheet(onDismissRequest = onDismiss"))
        assertTrue(sheet.contains("NewProjectClose.stuckHidden(true,"))
        assertTrue(sheet.contains("if (closer.request()) dismissNow()\n    }"))
        assertTrue(sheet.contains("CreateButton(form, onCancel = { closeThen { dismissNow() } }, onCreate = { spec -> closeThen { createNow(spec) } })"))
        val btn = body(s, "private fun CreateButton(")
        assertTrue(btn.contains("OutlinedButton(onClick = onCancel"))
        assertTrue(btn.contains("Text(\"Отмена\")"))
        assertTrue("проверки формы как раньше", btn.contains("form.sizeValid && form.fpsValid"))
    }

    @Test fun createIsGuardedAndAlwaysReleasesItsFlag() {
        val create = body(kt("ui/AppViewModel.kt"), "fun create(spec: NewProjectSpec)")
        assertTrue(create.contains("if (!creating.compareAndSet(false, true)) return"))
        assertTrue(create.contains("} finally {\n                creating.set(false)"))
        assertTrue(create.contains("catch (e: kotlinx.coroutines.CancellationException) {\n                throw e"))
        assertTrue(create.contains("_note.tryEmit(\"Не удалось создать проект\")"))
    }

    // ---------------------------------------------------------------- переводы и документы

    @Test fun newStringsAreTranslated() {
        for ((dir, word) in listOf("values" to "Подтягивать следующие рисунки при укорочении", "values-en" to "Pull up following drawings when shortening",
                "values-zh-rCN" to "缩短时前移后续绘画", "values-ja" to "短くしたら後ろの絵を詰める")) assertTrue(dir, res("$dir/strings.xml").contains(word))
        for (dir in listOf("values-en", "values-zh-rCN", "values-ja")) {
            val x = res("$dir/strings.xml")
            assertTrue(dir, x.contains("name=\"ui_drawing_length_following_drawings_pu\""))
            assertTrue(dir, x.contains("name=\"ui_could_not_create_the_project\""))
            assertTrue(dir, x.contains("name=\"ui_when_a_drawing_of_a_frame_by_frame_l\""))
        }
    }

    @Test fun docsDescribeTheRelease() {
        assertTrue(doc("docs/CHANGELOG_RU.md").contains("0.5.6"))
        assertTrue(doc("docs/SPRINT_SETTINGS_RU.md").contains("Подтягивать следующие рисунки при укорочении"))
        assertTrue(doc("docs/testing/TESTING_GUIDE_RU.md").contains("0.5.6"))
    }

    // ---------------------------------------------------------------- финальная проверка перед релизом

    @Test fun liquifyStrokeIsClosedBeforeAnyCellLayoutEdit() {
        val vm = kt("ui/MainViewModel.kt")
        for (f in listOf("private fun commitCellEdit(", "private fun commitCells(")) {
            val b = body(vm, f)
            val close = b.indexOf("closeLiquifyStroke()")
            assertTrue("мазок закрывается в $f", close >= 0)
            assertTrue("до записи истории в $f", close < b.indexOf("checkpoint("))
            assertTrue("до подмены рисунка в $f", close < b.indexOf("updateCells("))
        }
    }

    @Test fun mergeDialogDoesNotLeakIntoTheNextProject() {
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(body(vm, "private fun resetEditor(").contains("_mergeGuard.value = null"))
        assertTrue(body(vm, "fun resolveMergeGuard(").contains("_mergeGuard.value = null"))
        assertTrue(vm.contains("fun dismissMergeGuard() { _mergeGuard.value = null }"))
    }

    @Test fun dialogsCloseOnEveryPath() {
        val shell = kt("ui/shell/EditorShell.kt")
        val merge = body(shell, "internal fun MergeGuardDialog(")
        assertTrue(merge.contains("onDismissRequest = onDismiss"))
        assertTrue(merge.contains("dismissButton = { TextButton(onClick = onDismiss) { Text(\"Отмена\") } }"))
        assertTrue(shell.contains("MergeGuardDialog(g, onPick = { vm.resolveMergeGuard(it) }, onDismiss = { vm.dismissMergeGuard() })"))
        // «Имя слоя» в обеих панелях: фон/«Назад», «Отмена», «Готово» и Enter снимают окно
        for (src in listOf(shell, kt("ui/shell/CleanLayersPanel.kt"))) {
            val i = src.indexOf("title = { Text(\"Имя слоя\") }")
            assertTrue(i > 0)
            val dlg = src.substring(src.lastIndexOf("AlertDialog(", i), src.indexOf("Text(\"Отмена\")", i))
            assertTrue(dlg.contains("onDismissRequest = { renameFor = null }"))
            assertTrue(dlg.contains("renameFor = null })"))
        }
        // общий AlertDialog - обычное окно Dialog (снимается сразу, без анимации листа)
        val alert = kt("ui/motion/AlertDialog.kt")
        assertTrue(alert.contains("androidx.compose.material3.AlertDialog("))
        assertFalse(alert.contains("ModalBottomSheet"))
    }

    @Test fun overlaysDoNotSwallowTouchesOutsideThemselves() {
        val loupe = kt("ui/EyedropperLoupe.kt")
        assertFalse("капля только рисуется", loupe.contains("pointerInput") || loupe.contains("clickable"))
        val ref = kt("ui/ReferenceWindowOverlay.kt")
        val outer = ref.substring(ref.indexOf("BoxWithConstraints(Modifier.fillMaxSize())"), ref.indexOf("Surface(", ref.indexOf("BoxWithConstraints(Modifier.fillMaxSize())")))
        assertFalse("внешняя рамка окна референса касания не берёт", outer.contains("pointerInput"))
        assertTrue(body(kt("ui/MainViewModel.kt"), "fun closeReference(").contains("referencePick(3, 0f, 0f, null)"))
    }

    @Test fun releaseNotesDescribeTheWholeRelease() {
        val notes = doc("docs/RELEASE_NOTES_RU.md")
        assertTrue(Regex("## Что нового в 0\\.4\\.8–0\\.8\\.([6-9])").containsMatchIn(notes))   // 0.8.7: диапазон растёт с выпусками   // 0.8.1: выделение и рамка, кисти деформации, круг по нажиму, значок ластика
        for (v in listOf("(0.5.4)", "(0.5.5)", "(0.5.6)")) assertTrue(v, notes.contains(v))
        assertTrue(notes.contains("Подтягивать следующие рисунки при укорочении"))
        assertTrue(notes.contains("Новый проект"))
        assertTrue(notes.contains("New in 0.5.6"))
        val log = doc("docs/CHANGELOG_RU.md")
        assertTrue(log.indexOf("## 0.5.6") in 0 until log.indexOf("## 0.5.5"))
    }
}
