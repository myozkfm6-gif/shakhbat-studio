package com.vibetoon

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.6.2:
 *  1) буфер выделенного фрагмента между кадрами и слоями (математика - [FragmentClipboardTest]): подключение к
 *     выделению, истории (одна запись Undo на операцию), покадровым рисункам и пустому промежутку, кнопки и Ctrl+C/X/V;
 *  2) заливка (математика - [FillLeakTest]): образец «Все слои», расширение без выхода за контур, пустой промежуток
 *     покадрового слоя больше не пишет в невидимый прошлый рисунок, подсказка «дошла до краёв кадра»;
 *  3) границы кадра при вставке и подгонке картинки/фона/фрагмента;
 *  4) подсказки и уроки сетки: автоматически, кистью, ластиком или вручную «Точки и линии» → «Автозаполнение»;
 *  5) переводы, документы и сохранность прежних исправлений.
 */
class Release062Test {

    // ================================================================ буфер фрагмента

    @Test fun clipboardIsWiredThroughSelectionAndHistory() {
        val vm = kt("ui/MainViewModel.kt")
        val copy = body(vm, "private fun fragmentCopy(cut: Boolean)")
        assertTrue("копия - по маске выделения с мягким краем", copy.contains("s.clip()?.coverage"))
        assertTrue(copy.contains("FragmentClipboard.copy(lp.bytes, 8, lp.w, lp.h, cov, s.id, quad)"))
        assertTrue("рисунок кадра не сменился", copy.contains("CellSync.commitAllowed(readCell, cellShown[s.id], s.id in cellBusy)"))
        assertTrue("вырезание - одна запись Undo, как «Очистить»", copy.contains("commitRaster(s.id, res.rect, res.before, res.after, readCell)"))
        assertTrue("в пустом промежутке копировать нечего", copy.contains("SelectionRoute.Route.EMPTY_FRAME"))
        assertTrue("буфер заполняется после записи вырезания", copy.indexOf("fragmentClip = frag") > copy.indexOf("commitRaster("))
        val paste = body(vm, "fun pasteFragment()")
        assertTrue("пустой промежуток - сначала новый рисунок", paste.contains("addEmptyFrameAt(\"Пустой кадр: создан новый рисунок для вставки\")"))
        assertTrue(paste.contains("awaitDrawingShown(id, frame)"))
        assertTrue("та же система пикселей - на то же место", paste.contains("FragmentClipboard.sameQuad(f.quad, tq, 0.5f)"))
        assertTrue("другой слой - через точку холста (и деформацию)", paste.contains("paintUnit(id, tq, f.canvasX to f.canvasY)"))
        assertTrue(paste.contains("FragmentClipboard.paste(lp.bytes, 8, lp.w, lp.h, f, o[0], o[1])"))
        assertTrue("вставка - одна запись Undo", paste.contains("commitRaster(id, res.change.rect, res.change.before, res.change.after, readCell)"))
        assertTrue("вставленное сразу выделено", paste.contains("setSelection(Sel(id, lp.w, lp.h, res.mask))"))
        assertTrue("кадр сменился - не пишем", paste.contains("_frame.value != frame"))
        assertTrue(paste.contains("lockedNotice()"))
        val wait = body(vm, "private suspend fun awaitDrawingShown(")
        assertTrue(wait.contains("GapPolicy.drawingReady(vis, cellShown[id], id in cellBusy, paintSizes[id] != null)"))
        // горячие клавиши
        val hk = body(vm, "fun onHotkey(a: com.vibetoon.domain.HotkeyAction)")
        assertTrue(hk.contains("HotkeyAction.COPY -> copyFragment()") && hk.contains("HotkeyAction.CUT -> cutFragment()") && hk.contains("HotkeyAction.PASTE -> pasteFragment()"))
        assertTrue(kt("ui/shell/HotkeyEditor.kt").contains("HotkeyAction.PASTE to \"Вставить фрагмент (с Ctrl)\""))
    }

    @Test fun clipboardButtonsAreInBothSelectionPanels() {
        val shell = kt("ui/shell/EditorShell.kt")
        for (s in listOf("vm::copyFragment", "vm::cutFragment", "vm::pasteFragment", "\"Копировать фрагмент\"", "\"Вырезать фрагмент\"", "\"Вставить фрагмент\""))
            assertTrue(s, shell.contains(s))
        assertTrue("вставка видна и без выделения", shell.contains("if (hasFragment) OutlinedButton(onClick = vm::pasteFragment"))
        val clean = kt("ui/shell/CleanDrawOverlay.kt")
        assertTrue(clean.contains("PanelAction(\"Копировать фрагмент\", enabled = has) { vm.copyFragment(); close() }"))
        assertTrue(clean.contains("PanelAction(\"Вырезать фрагмент\", enabled = has) { vm.cutFragment(); close() }"))
        assertTrue(clean.contains("PanelAction(\"Вставить фрагмент\", enabled = hasFragment) { vm.pasteFragment(); close() }"))
        // прежнее копирование в новый слой и кадров - на месте
        assertTrue(shell.contains("vm.copySelectionToNewLayer(partName)") && clean.contains("vm.copySelectionToNewLayer(partName)"))
        assertTrue(kt("ui/MainViewModel.kt").contains("private fun extractSelection(cut: Boolean, partName: String, moveCanvas: Pair<Float, Float>? = null)"))
    }

    // ================================================================ заливка

    @Test fun fillUsesReferenceLayersAndSafeExpand() {
        val vm = kt("ui/MainViewModel.kt")
        val fill = body(vm, "private fun fillAt(id: Int, sx: Float, sy: Float)")
        assertTrue(fill.contains("RasterMath.addBarrier(lines, lp.bytes, 8, lp.w, lp.h, px, py, fp.threshold)"))
        assertTrue("образцы - по очереди, без общего составного рисунка", fill.contains("for (rid in refs)") && fill.contains("readLayer(rid)"))
        assertTrue(fill.contains("RasterMath.floodPlan(lines, lp.w, lp.h, px, py, fp.gap)"))
        assertTrue("расширение - только под линии", fill.contains("fillResult(lp.bytes, 8, lp.w, lp.h, region, color, fp.expand, fp.gap, lines)"))
        assertTrue("выделение по-прежнему ограничивает заливку", fill.contains("SelectionClip.clipResult(full, cov, lp.w)"))
        assertTrue("подсказка о вытекании", fill.contains("RasterMath.touchesAllEdges(region, lp.w, lp.h)"))
        assertTrue("рисунок кадра проверяется при записи", fill.contains("commitRaster(id, fill.rect, fill.before, fill.after, readCell)"))
        val refs = body(vm, "private fun fillReferenceIds(target: Int)")
        for (s in listOf("_fillParams.value.allLayers", "FrameMath.visible(m.cells, f, duration()) == null", "FragmentClipboard.sameQuad(q, texQuad(id), 0.5f)",
            "m.background", "id in hidden", "FILL_REFS")) assertTrue(s, refs.contains(s))
        val down = body(vm, "fun rasterDown(sx: Float, sy: Float): Boolean")
        // 0.8.16: заливка - при отпускании тапа ([fillTapUp]): GapPolicy проверяется до записи и там
        val tapUp = body(vm, "private fun fillTapUp()")
        assertTrue("пустой промежуток - GapPolicy до записи", tapUp.indexOf("GapPolicy.action(com.vibetoon.domain.raster.GapPolicy.Op.FILL, inFrameGap(id))") in 0 until tapUp.indexOf("fillAt(id, sx, sy)"))
        assertTrue(tapUp.contains("fillInNewDrawing(id, sx, sy)"))
        assertTrue(down.indexOf("GapPolicy.action(gapOp, inFrameGap(id))") >= 0)
        assertTrue(kt("ui/RasterToolState.kt").contains("val allLayers: Boolean = true"))
        val shell = kt("ui/shell/EditorShell.kt")
        assertTrue(shell.contains("label = { Text(\"Все слои\"") && shell.contains("label = { Text(\"Этот слой\""))
        // волшебная палочка - прежний алгоритм
        assertTrue(kt("domain/raster/RasterMath.kt").contains("fun wandMask(px: ByteArray, off: Int, w: Int, h: Int, sx: Int, sy: Int, threshold: Int): ByteArray = floodRegion(px, off, w, h, sx, sy, threshold, 0)"))
    }

    // ================================================================ границы кадра

    @Test fun canvasBoundsShowDuringFittingOnly() {
        val screen = kt("ui/MainScreen.kt")
        val draw = body(screen, "private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCanvasBounds(")
        assertTrue(draw.contains("CanvasBounds.screenQuad(view.camera, view.width, view.height, view.canvasWidth, view.canvasHeight)"))
        assertTrue(draw.contains("CanvasBounds.exceeds(frame, q)"))
        assertTrue(draw.contains("PathFillType.EvenOdd"))
        assertTrue("рамка слоя (вставленная картинка, фон)", body(screen, "private fun LayerHandlesLayer(vm: MainViewModel)").contains("drawCanvasBounds(view, f)"))
        assertTrue("рамка выделения (фрагмент)", body(screen, "private fun SelectionTransformLayer(vm: MainViewModel)").contains("drawCanvasBounds(view, p)"))
        // рамка трансформации по-прежнему следует рисунку (0.6.0)
        assertTrue(kt("ui/MainViewModel.kt").contains("HandleFrame.choose(appSettings()?.frameByDrawing != false, layerQ, handleContentQuad(id, layerQ))"))
    }

    // ================================================================ подсказки и уроки сетки

    @Test fun meshHintsListEveryWayToCreateAMesh() {
        val tut = kt("ui/projects/TutorialsScreen.kt")
        val i = tut.indexOf("TutorialStep(\"Четыре способа создать сетку\"")
        assertTrue(i >= 0)
        val step = tut.substring(i, tut.indexOf("TutorialStep(", i + 10))
        for (s in listOf("Автоматически", "«Авто-сетка»", "«Кисть сетки»", "«Ластик сетки»", "«Точки и линии»", "«Автозаполнение»", "«Внутренние точки»"))
            assertTrue(s, step.contains(s))
        for (b in listOf("\"Точки и линии\"", "\"Кисть сетки\"", "\"Ластик сетки\"")) assertTrue(b, step.contains("UiButton(Icons.Default.") && step.contains(b))
        val overview = tut.substring(tut.indexOf("TutorialStep(\"Сетка (Mesh)\""), tut.indexOf("TutorialStep(", tut.indexOf("TutorialStep(\"Сетка (Mesh)\"") + 10))
        assertTrue(overview.contains("вручную: «Точки и линии»") && overview.contains("«Автозаполнение»"))
        val shell = kt("ui/shell/EditorShell.kt")
        assertTrue(shell.contains("\"Сетки нет: «Авто-сетка», «Кисть сетки» или «Точки и линии» → «Автозаполнение»\""))
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("\"Сетки нет: «Авто-сетка», «Кисть сетки» (ластик стирает лишнее) или вручную «Точки и линии» → «Автозаполнение»\""))
        // урок рисования: буфер фрагмента и заливка
        assertTrue(tut.contains("TutorialStep(\"Фрагмент на другой кадр\"") && tut.contains("UiButton(null, \"Вставить фрагмент\""))
        assertTrue(tut.contains("«Все слои» берёт контур и с видимых слоёв того же места"))
    }

    // ================================================================ переводы и документы

    @Test fun newStringsAreTranslatedIntoFourLanguages() {
        val table = kt("ui/i18n/I18nTable.kt")
        for (ru in listOf("Копировать фрагмент", "Вырезать фрагмент", "Вставить фрагмент", "Все слои", "Этот слой", "Четыре способа создать сетку",
            "Фрагмент на другой кадр", "Буфер пуст: сначала скопируйте или вырежьте фрагмент", "Пустой кадр: создан новый рисунок для заливки",
            "Пустой кадр: создан новый рисунок для вставки", "Фрагмент целиком за краем кадра: вставка не выполнена",
            "Сетки нет: «Авто-сетка», «Кисть сетки» или «Точки и линии» → «Автозаполнение»", "Вставить фрагмент (с Ctrl)",
            "над холстом, когда включено «Выделение»"))
            assertTrue(ru, table.contains("\"$ru\" to R.string."))
        val res = File(app(), "res")
        assertTrue(File(res, "values-en/strings.xml").readText().contains(">Paste fragment<"))
        assertTrue(File(res, "values-zh-rCN/strings.xml").readText().contains(">粘贴片段<"))
        assertTrue(File(res, "values-ja/strings.xml").readText().contains(">断片を貼り付け<"))
        assertTrue(File(res, "values-ja/strings.xml").readText().contains(">メッシュを作る4つの方法<"))
    }

    @Test fun docsDescribeTheRelease() {
        fun doc(path: String) = File(app(), "../../../$path").readText()
        val log = doc("docs/CHANGELOG_RU.md")
        assertTrue(log.indexOf("## 0.6.2") in 0 until log.indexOf("## 0.6.1"))
        assertTrue(doc("docs/RELEASE_NOTES_RU.md").contains("(0.6.2)"))
        assertTrue(doc("docs/testing/TESTING_GUIDE_RU.md").contains("## 113. 0.6.2"))
        assertTrue(doc("docs/SPRINT_SETTINGS_RU.md").contains("#### 0.6.2"))
    }

    // ================================================================ сохранность

    @Test fun earlierFixesStayIntact() {
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("MeshScope"))
        assertTrue(vm.contains("staleAfterPlay += id"))
        assertTrue(vm.contains("return meshPaintDown(t, sx, sy)"))
        assertTrue("кисть в промежутке по-прежнему создаёт рисунок", vm.contains("addEmptyFrameAt(\"Пустой кадр: создан новый рисунок на кадре \${_frame.value + 1} - рисуйте\")"))
        assertTrue(vm.contains("fun meshBuildFill()"))
        assertTrue(File(app(), "java/com/vibetoon/domain/qr/QrPrep.kt").exists())
        assertTrue(cpp("render/StrokeMipPolicy.h").contains("namespace vt::strokemip"))
        assertTrue(cpp("render/UploadVerifyPolicy.h").contains("if (rewriteUnsafeGpu(renderer)) { s.reuseOff = true; s.byGpu = true; }"))
        val ci = File(app(), "../../../.github/workflows/android-build.yml").readText()
        assertTrue("прямая ссылка на APK без ZIP", ci.contains("archive: false"))
    }

    private fun body(src: String, head: String): String {
        val i = src.indexOf(head)
        assertTrue("нет $head", i >= 0)
        val open = src.indexOf('{', i + head.length - 1)
        var depth = 0
        for (k in open until src.length) {
            if (src[k] == '{') depth++
            if (src[k] == '}') { depth--; if (depth == 0) return src.substring(open, k + 1) }
        }
        return src.substring(open)
    }

    private fun app(): File = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }
    private fun kt(path: String) = File(app(), "java/com/vibetoon/$path").readText()
    private fun cpp(path: String) = File(app(), "cpp/$path").readText()
}
