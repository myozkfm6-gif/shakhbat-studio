package com.vibetoon

import com.vibetoon.domain.paint.BrushExtras
import com.vibetoon.domain.paint.BrushPackage
import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.paint.BrushPreset
import com.vibetoon.domain.paint.BrushQr
import com.vibetoon.domain.paint.BrushType
import com.vibetoon.domain.paint.GrainKind
import com.vibetoon.domain.paint.GrainMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.5.6 (дополнение) по тестам на Realme RMX3085 (Mali-G76) и Redmi Note 15 Pro 4G:
 *  1) Mali: рисунок кадра никогда не перезаписывает существующую текстуру - всегда новая (glGenTextures); то же после
 *     ошибки GL при перезаписи на любом GPU;
 *  2) кисть со скринтоном из QR: зерно/тип/угол доходят без потерь, импортированная кисть сразу активна и открывается
 *     в конструкторе (раньше оставался прежний черновик - «простой маркер»);
 *  3) ошибки импорта/экспорта при открытом конструкторе - в его окне, а не на холсте;
 *  4) портрет конструктора: значки вместо текстовых кнопок, «Импорт»/«Экспорт» спрашивают способ (файл или QR) - и в
 *     конструкторе, и в меню ⋮ кистей.
 */
class Release056AddendumTest {
    private fun app(): File = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }
    private fun text(path: String) = File(app(), path).readText()
    private fun kt(path: String) = text("java/com/vibetoon/$path")
    private fun body(src: String, head: String): String {
        val i = src.indexOf(head)
        assertTrue("нет $head", i >= 0)
        var depth = 0
        var j = src.indexOf('{', i)
        val start = j
        while (j < src.length) {
            when (src[j]) { '{' -> depth++; '}' -> { depth--; if (depth == 0) return src.substring(start, j + 1) } }
            j++
        }
        return src.substring(start)
    }

    // ---------------------------------------------------------------- 1. Mali: всегда новая текстура

    @Test fun maliStartsWithNewTexturePerDrawing() {
        val h = text("cpp/render/UploadVerifyPolicy.h")
        assertTrue(h.contains("inline bool rewriteUnsafeGpu(const char* renderer)"))
        assertTrue(h.contains("containsNoCase(renderer, \"mali\") || containsNoCase(renderer, \"immortalis\")"))
        assertTrue(h.contains("inline State initial(const char* renderer)"))
        assertTrue(h.contains("if (rewriteUnsafeGpu(renderer)) { s.reuseOff = true; s.byGpu = true; }"))
        assertTrue(h.contains("inline State afterWriteError(State s)"))
        // reuseOff выключает и перезапись, и PBO, и проверку (их больше нечем проверять)
        assertTrue(h.contains("inline bool reuseAllowed(const State& s) { return !s.reuseOff; }"))
        assertTrue(h.contains("inline bool pboAllowed(const State& s) { return !s.reuseOff && !s.pboOff; }"))
        assertTrue(h.contains("inline bool shouldVerify(const State& s) { return !s.reuseOff && s.checked < kChecksPerPath; }"))
    }

    @Test fun rendererAppliesGpuPolicyPerContextAndOnWriteError() {
        val r = text("cpp/render/Renderer.cpp")
        val init = r.indexOf("uploadVerify_ = uploadverify::initial(reinterpret_cast<const char*>(glGetString(GL_RENDERER)));")
        assertTrue("состояние по GL_RENDERER в initGL", init > 0)
        // в том же блоке «новый контекст», где сбрасываются id текстур прошлого контекста
        assertTrue(init > r.indexOf("textures_.clear();") && init < r.indexOf("return checkGl(\"initGL\") ? maxTex : -1;"))
        val up = body(r, "void Renderer::uploadPending()")
        assertTrue(up.contains("if (uploadverify::reuseAllowed(uploadVerify_) &&"))
        assertTrue(up.contains("uploadVerify_ = uploadverify::afterWriteError(uploadVerify_);"))
        // запрет перезаписи ведёт в makeTexture (glGenTextures), старая текстура удаляется только после новой
        assertTrue(up.contains("if (!makeTexture(up, bytes, t)) continue;"))
        assertTrue(up.indexOf("if (!makeTexture(up, bytes, t)) continue;") < up.indexOf("glDeleteTextures(1, &old->second.id);"))
        val mk = body(r, "bool Renderer::makeTexture(")
        assertTrue(mk.contains("glGenTextures(1, &t.id);") && mk.contains("glTexStorage2D(GL_TEXTURE_2D, levels, GL_RGBA8, up.width, up.height);"))
        // нативный тест политики остаётся в списке CI
        assertTrue(File(app(), "../test/cpp/UploadVerifyPolicyTest.cpp").readText().contains("assert(rewriteUnsafeGpu(\"Mali-G76 MC4\"));"))
    }

    // ---------------------------------------------------------------- 2. скринтон из QR

    private val screentone = BrushPreset("user_7", "Своя кисть 1", BrushParams(
        size = 194.42116f, spacing = 0.2f, minSizePercent = 1f, hardness = 1f, grain = GrainKind.SCREENTONE, grainMode = GrainMode.CANVAS,
        ext = BrushExtras.DEFAULT.copy(tipStrength = 0.30272108f, initialAngleDeg = 13.469387f, jitterOpacity = 0.9332488f,
            jitterSpacing = 0.50680274f, type = BrushType.WATERCOLOR, speedSize = 674)
    ))

    @Test fun screentoneWatercolorSurvivesQrRoundTrip() {
        val enc = BrushQr.encode(screentone, emptyMap())!!
        assertTrue(enc.textures.isEmpty())   // скринтон - процедурное зерно, картинка не нужна
        val q = BrushQr.decode(enc.text, setOf("user_7"), emptyMap())
        assertTrue(BrushQr.report(q), q.ok)
        val got = q.result!!.items.single()
        assertEquals(GrainKind.SCREENTONE, got.params.grain)
        assertEquals(GrainMode.CANVAS, got.params.grainMode)
        assertEquals(screentone.params.grainScale, got.params.grainScale, 1e-4f)
        assertEquals(screentone.params.grainContrast, got.params.grainContrast, 1e-4f)
        assertEquals(BrushType.WATERCOLOR, got.params.ext.type)
        assertEquals(screentone.params.ext, got.params.ext)
        assertEquals(screentone.params.size, got.params.size, 1e-3f)
        // новая запись (существующая не затирается), id совпадает с presetId - по нему кисть выбирается
        assertTrue(got.id != "user_7")
        assertEquals(got.id, got.params.presetId)
        assertTrue(q.missingTextures.isEmpty())
    }

    @Test fun realPayloadFromTheDeviceKeepsGrain() {
        // строка с картинки QR из отчёта (Redmi -> Realme), без VTB1-упаковки - открытый JSON
        val json = """{"f":"vtqr","v":1,"t":"Своя кисть 1","p":{"size":194.42116,"spacing":0.2,"minSize":1,"hardness":1,"grain":"SCREENTONE","grainMode":"CANVAS","ext":{"tipStrength":0.30272108,"angle":13.469387,"jitterOpacity":0.9332488,"jitterSpacing":0.50680274,"type":"WATERCOLOR","speedSize":674}}}"""
        val q = BrushQr.decode(json, emptySet(), emptyMap())
        assertTrue(BrushQr.report(q), q.ok)
        val p = q.result!!.items.single().params
        assertEquals(GrainKind.SCREENTONE, p.grain)
        assertEquals(GrainMode.CANVAS, p.grainMode)
        assertEquals(BrushType.WATERCOLOR, p.ext.type)
        assertEquals(13.469387f, p.ext.initialAngleDeg, 1e-4f)
        assertEquals(null, p.ext.tipId)   // своей картинки кончика нет - штамп круглый, точки даёт зерно
    }

    @Test fun screentoneSurvivesVtbrushPackage() {
        val r = BrushPackage.read(BrushPackage.export(listOf(screentone), emptyMap()), emptySet())
        assertTrue(r.ok)
        val p = r.items.single().params
        assertEquals(GrainKind.SCREENTONE, p.grain)
        assertEquals(GrainMode.CANVAS, p.grainMode)
        assertEquals(screentone.params.ext, p.ext)
    }

    @Test fun importedQrBrushBecomesActiveAndOpensInStudio() {
        val vm = kt("ui/MainViewModel.kt")
        val imp = body(vm, "fun importBrushQrText(")
        assertTrue(imp.contains("storeCustomBrushes(merged, tex)"))
        assertTrue(imp.contains("merged.firstOrNull { b -> b.id == r.items.firstOrNull()?.id }?.let { b ->"))
        assertTrue(imp.contains("if (b.params.mode == StrokeMode.ERASE) _eraser.value = b.params"))
        assertTrue(imp.contains("else _brush.value = b.params.copy(color = _brush.value.color)"))
        assertTrue(imp.contains("_brushImported.value = b.id"))
        // выбор - только после успешной записи (ошибки выходят раньше)
        assertTrue(imp.indexOf("storeCustomBrushes(merged, tex)") < imp.indexOf("_brushImported.value = b.id"))
        assertTrue(vm.contains("val brushImported: StateFlow<String?> = _brushImported.asStateFlow()"))
        assertTrue(vm.contains("fun consumeBrushImported() { _brushImported.value = null }"))
        val studio = kt("ui/shell/BrushStudioDialog.kt")
        assertTrue(studio.contains("val imported by vm.brushImported.collectAsState()"))
        assertTrue(studio.contains("if (id != selectedId && flush()) select(id)"))
        assertTrue(studio.contains("vm.consumeBrushImported()"))
    }

    // ---------------------------------------------------------------- 3. сообщения - в окне конструктора

    @Test fun qrErrorsShowInsideStudioWhenItIsOpen() {
        val vm = kt("ui/MainViewModel.kt")
        val msg = body(vm, "private fun brushStudioMessage(text: String)")
        assertTrue(msg.contains("if (_brushStudio.value) _studioMessage.value = text else _state.value = UiState.Message(text)"))
        val from = body(vm, "fun importBrushQrFrom(uri: Uri)")
        // 0.5.7: ошибка чтения картинки - в окне импорта (brushImportFailed), см. Release057QrImportTest
        assertTrue(from.contains("brushImportFailed(true, "))
        assertFalse("ошибка QR больше не уходит на холст напрямую", from.contains("_state.value = UiState.Message("))
        val imp = body(vm, "fun importBrushQrText(")
        assertFalse(imp.contains("_state.value = UiState.Message("))
        assertTrue(Regex("""brushStudioMessage\(""").findAll(imp).count() >= 1)
        assertTrue(body(vm, "fun saveBrushQrTo(").contains("brushStudioMessage(if (ok) \"QR-код кисти сохранён\" else \"Не удалось сохранить QR-код\")"))
        // закрытие конструктора убирает его сообщение и отложенный выбор
        assertTrue(vm.contains("fun closeBrushStudio() { _brushStudio.value = false; _studioMessage.value = null; _brushImported.value = null;"))
        val studio = kt("ui/shell/BrushStudioDialog.kt")
        assertTrue(studio.contains("val studioMsg by vm.studioMessage.collectAsState()"))
        assertTrue(studio.contains("kotlinx.coroutines.delay(6000); vm.dismissStudioMessage()"))
        // строка сообщения - в ряду действий (над песочницей), видна в обеих раскладках
        val actions = studio.substring(studio.indexOf("@Composable fun Actions("), studio.indexOf("@Composable fun Sandbox("))
        assertTrue(actions.contains("studioMsg?.let { msg ->"))
    }

    // ---------------------------------------------------------------- 4. значки и выбор способа

    @Test fun portraitStudioUsesIconsAndChoiceMenus() {
        val studio = kt("ui/shell/BrushStudioDialog.kt")
        val actions = studio.substring(studio.indexOf("@Composable fun Actions("), studio.indexOf("@Composable fun Sandbox("))
        assertTrue(actions.contains("@Composable fun Actions() {"))   // 0.5.7: значки в обеих ориентациях
        for (icon in listOf("Icons.Default.Add, \"Новая\"", "Icons.Default.ContentCopy, \"Дублировать\"", "Icons.Default.Delete, \"Удалить\"",
                "Icons.Default.Download, \"Импорт…\"", "Icons.Default.Upload, \"Экспорт…\""))
            assertTrue(icon, actions.contains(icon))
        assertTrue(actions.contains("{ importChoice = true }") && actions.contains("{ exportChoice = true }"))
        // цели урока про файл и QR в портрете - на стрелках
        assertTrue(actions.contains("Modifier.coachTarget(\"studio:import\").coachTarget(\"studio:qrin\")"))
        assertTrue(actions.contains("Modifier.coachTarget(\"studio:export\").coachTarget(\"studio:exportall\").coachTarget(\"studio:qr\")"))
        assertTrue(studio.contains("if (d == null) Column(Modifier.fillMaxWidth()) { Actions() }"))
        // подписи значков переводятся для диктора
        assertTrue(studio.contains("androidx.compose.material3.Icon(icon, L(desc), modifier = Modifier.size(24.dp))"))
        // выбор способа
        assertTrue(studio.contains("if (importChoice) BrushImportChoiceDialog("))
        assertTrue(studio.contains("onQr = { qrImport = true },"))
        assertTrue(studio.contains("if (exportChoice) BrushExportChoiceDialog("))
        assertTrue(studio.contains("onQr = if (draft != null) ({ qrShown = draft }) else null,"))
        assertTrue(studio.contains("allOut.launch(\"vibetoon-brushes.vtbrush\")"))
    }

    @Test fun choiceDialogsOfferFileAndQr() {
        val c = kt("ui/shell/BrushTransferChoice.kt")
        assertTrue(c.contains("fun BrushImportChoiceDialog(onFile: () -> Unit, onQr: () -> Unit, onDismiss: () -> Unit)"))
        assertTrue(c.contains("\"Из файла (.vtbrush)\"") && c.contains("\"Из QR-кода (Картинка)\""))
        assertTrue(c.contains("\"В файл (.vtbrush)\"") && c.contains("\"В QR-код\"") && c.contains("\"Все свои кисти в файл (.vtbrush)\""))
        // окно закрывается до запуска выбора файла/камеры
        assertTrue(c.contains("{ onDismiss(); onFile() }") && c.contains("{ onDismiss(); onQr() }"))
    }

    @Test fun brushMenuImportExportAskTheWay() {
        val shell = kt("ui/shell/EditorShell.kt")
        assertTrue(shell.contains("BrushMenu(vm, onImport = { vm.closeBrushMenu(); brushImportChoice = true }, onExport = { vm.closeBrushMenu(); brushExportChoice = true })"))
        assertTrue(shell.contains("if (brushImportChoice) BrushImportChoiceDialog("))
        assertTrue(shell.contains("if (brushExportChoice) BrushExportChoiceDialog("))
        assertTrue(shell.contains("BrushQrDialog(vm, vm.currentBrushTitle(), enc, onDismiss = { brushQrOut = false })"))
        assertTrue(shell.contains("if (ok && shot != null) vm.importBrushQrFrom(shot)"))
        assertTrue(shell.contains("brushesOut.launch(\"vibetoon-brushes.vtbrush\")"))
        // лаунчеры и окна - вне Popup меню кистей (результат выбора файла/камеры не теряется при его закрытии)
        assertTrue(shell.indexOf("val brushQrCamera = ") < shell.indexOf("androidx.compose.ui.window.Popup(\n                                        alignment = Alignment.TopStart, offset = off,"))
        // файл из меню - пакет .vtbrush, как из конструктора (JSON по-прежнему читается импортом)
        val exp = body(kt("ui/MainViewModel.kt"), "fun exportBrushesTo(uri: Uri)")
        assertTrue(exp.contains("com.vibetoon.domain.paint.BrushPackage.export(list, tex)"))
        assertTrue(kt("ui/MainViewModel.kt").contains("fun currentBrushTitle(): String"))
    }

    @Test fun docsDescribeTheAddendum() {
        fun doc(path: String) = File(app(), "../../../$path").readText()
        val log = doc("docs/CHANGELOG_RU.md")
        assertTrue(log.indexOf("## 0.5.6 (дополнение)") in 0 until log.indexOf("## 0.5.6 (исправление)"))
        assertTrue(log.contains("Mali") && log.contains("Из QR-кода (Картинка)"))
        assertTrue(doc("docs/testing/TESTING_GUIDE_RU.md").contains("## 106."))
        assertTrue(doc("docs/SPRINT_SETTINGS_RU.md").contains("rewriteUnsafeGpu"))
        assertTrue(doc("docs/RELEASE_NOTES_RU.md").contains("Рисунки кадров на видеокартах Mali (0.5.6)"))
    }

    @Test fun newStringsTranslatedInAllLanguages() {
        val ru = File(app(), "res/values/strings.xml").readText()
        for (dir in listOf("values-en", "values-zh-rCN", "values-ja")) {
            val other = File(app(), "res/$dir/strings.xml").readText()
            for (key in Regex("""name="(ui_[a-z0-9_]+)"""").findAll(ru).map { it.groupValues[1] }.filter { k ->
                    Regex("""name="$k">([^<]*)<""").find(ru)?.groupValues?.get(1)?.let { v -> "vtbrush" in v || "QR-код" in v } == true })
                assertTrue("$dir: $key", other.contains("name=\"$key\""))
        }
        val zh = File(app(), "res/values-zh-rCN/strings.xml").readText()
        val ja = File(app(), "res/values-ja/strings.xml").readText()
        for (s in listOf("从文件（.vtbrush）", "从二维码（图片）", "到文件（.vtbrush）", "到二维码")) assertTrue(s, zh.contains(s))
        for (s in listOf("ファイルから（.vtbrush）", "QR コードから（画像）", "ファイルへ（.vtbrush）", "QR コードへ")) assertTrue(s, ja.contains(s))
    }
}
