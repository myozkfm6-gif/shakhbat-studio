package com.vibetoon

import com.vibetoon.data.QrDecoder
import com.vibetoon.domain.paint.BrushQr
import com.vibetoon.domain.qr.QrCode
import com.vibetoon.domain.qr.QrPrep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.5.7 по тестам на Realme RMX3085 и Redmi Note 15 Pro 4G: кисть из QR-картинки «не находилась» даже на чистом QR,
 * сохранённом самим приложением, и ошибка уходила на холст.
 *  1) QrImages.readUri: decodeStream с inJustDecodeBounds всегда возвращает null - его проверка на null обрывала чтение
 *     ДО ZXing (любая картинка и любой снимок - «QR-код не найден»). Теперь размеры читаются отдельно;
 *  2) запасные варианты картинки (QrPrep): прозрачный PNG, обрезка без тихой зоны, маленький QR на тёмном скриншоте,
 *     шум снимка, инверсия, бледный QR;
 *  3) ошибка импорта (QR и файл .vtbrush) - в окне импорта (BrushImportStatusDialog), а не строкой на холсте;
 *  4) конструктор: значки в обеих ориентациях, пояснение о копии кисти - под песочницей, песочница в портрете
 *     сворачивается.
 */
class Release057QrImportTest {
    /** Строка QR-картинки, присланной пользователем (сохранена из приложения; кисть «Своя кисть 1»). */
    private val USER_QR = "VTB1:WZ8VJO0WGEP2-CVZ0PL*L-JKSH84:8RN7UWGSVE4YKL+JH0P:R9%.4FWE-QS4GV:2M\$L1FB0PHP194-WLM1KY5C:SNZ.1VA4.+JES6X7TL 1XMGVX8 \$FA9K9DQE4OR4O4BMH\$C5/JR/A3GF.49.Z38ST*MK9DCZH1QHH5/1%RE3UEEHD+3H/CUB%29:0K0LN.LBXOEFLLR66QC0IPMMK0ARQFBP04XWF/CEOUU0*NPYG8VU3-3V%L \$G6JAF1FWE2J52.74*47\$H3G1SX639TMBHKA.8E%A\$H9GKNN.T-JRLH9.6PCCW-YJGW7QG4S5KU2BZCSPKULVDX%QI\$EA:QEYLX%C*S6WIC*2I21"

    // ---------------------------------------------------------------- картинки QR для проверок

    private class Img(val w: Int, val h: Int, val px: IntArray)

    private fun matrix(text: String = USER_QR): QrCode = QrCode.encodeText(text, BrushQr.ECC)

    /** Как QrImages.render: модуль - [m] x [m] пикселей, тихая зона [quiet] модулей. */
    private fun render(q: QrCode, m: Int = 8, quiet: Int = 4, dark: Int = 0xFF000000.toInt(), light: Int = -1): Img {
        val side = (q.size + 2 * quiet) * m
        val px = IntArray(side * side) { light }
        for (y in 0 until side) for (x in 0 until side) if (q.get(x / m - quiet, y / m - quiet)) px[y * side + x] = dark
        return Img(side, side, px)
    }

    private fun gray(v: Int): Int = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    /** Скриншот окна в тёмной теме: QR на белой карточке посередине, строки «текста» и шапка. */
    private fun darkScreenshot(): Img {
        val qr = render(matrix(), m = 6)
        val w = 1080; val h = 2000
        val px = IntArray(w * h) { gray(40) }
        for (y in 0 until 110) for (x in 0 until w) px[y * w + x] = gray(28)
        val ox = (w - qr.w) / 2; val oy = 520
        for (y in 0 until qr.h) System.arraycopy(qr.px, y * qr.w, px, (oy + y) * w + ox, qr.w)
        for (y in oy + qr.h + 80 until oy + qr.h + 110) for (x in 100 until 800) if ((x / 9) % 2 == 0) px[y * w + x] = gray(220)
        return Img(w, h, px)
    }

    /** Снимок/пересжатие: нецелый масштаб 1.37, контраст ниже, шум ±45 (воспроизводимый). */
    private fun noisy(): Img {
        val src = render(matrix(), m = 7)
        val w = (src.w * 1.37).toInt(); val h = w
        val rnd = java.util.Random(7)
        val px = IntArray(w * h) {
            val x = (it % w) * src.w / w; val y = (it / w) * src.h / h
            val l = src.px[y * src.w + x] and 0xFF
            gray(((l * 0.8 + 30) + (rnd.nextDouble() - 0.5) * 90).toInt().coerceIn(0, 255))
        }
        return Img(w, h, px)
    }

    // ---------------------------------------------------------------- 1. чтение картинки

    @Test fun userQrIsAValidBrush() {
        val q = BrushQr.decode(USER_QR, emptySet(), emptyMap())
        assertTrue(q.ok)
        assertEquals(1, q.result!!.items.size)
    }

    @Test fun readUriNoLongerStopsOnTheBoundsPass() {
        val src = kt("data/QrImages.kt")
        val read = body(src, "fun readUri(ctx: Context, uri: Uri, keep: Boolean = false): UriRead")
        assertFalse("decodeStream с inJustDecodeBounds всегда null - проверка обрывала чтение",
            read.contains("BitmapFactory.decodeStream(it, null, bounds) } ?: return"))
        assertTrue(read.contains("inJustDecodeBounds = true"))
        assertTrue(read.contains("val longest = maxOf(bounds.outWidth, bounds.outHeight)"))
        // форматы, которые BitmapFactory не открывает (HEIF/AVIF), - ImageDecoder в программную память
        assertTrue(read.contains("ImageDecoder.ALLOCATOR_SOFTWARE"))
        assertTrue(read.contains("return UriRead(null, opened)"))
        assertTrue(src.contains("fun decodePixels(w: Int, h: Int, argb: IntArray): String? = QrDecoder.decodePixels(w, h, argb)"))
        // ZXing - отдельно от Android: тесты ниже читают те же пиксели, что приложение
        assertFalse(kt("data/QrDecoder.kt").contains("import android"))
    }

    // ---------------------------------------------------------------- 2. подготовка картинки (без ZXing)

    @Test fun transparentPngBecomesWhitePaper() {
        val g = QrPrep.luminance(3, 1, intArrayOf(0x00000000, 0xFF000000.toInt(), 0x80000000.toInt()))
        assertEquals(255, g.at(0, 0))
        assertEquals(0, g.at(1, 0))
        assertEquals(127f, g.at(2, 0).toFloat(), 2f)
    }

    @Test fun codeIsFoundOnADarkScreenshot() {
        val s = darkScreenshot()
        val g = QrPrep.luminance(s.w, s.h, s.px)
        val box = QrPrep.codeBounds(g, QrPrep.threshold(g)!!)
        assertNotNull(box); box!!
        val qrSide = (matrix().size + 8) * 6; val ox = (1080 - qrSide) / 2
        // рамка - модули кода (внутри карточки), строка «текста» под ним и шапка не захвачены
        assertTrue(box.joinToString(), box[0] >= ox && box[2] < ox + qrSide && box[1] >= 520 && box[3] < 520 + qrSide)
        assertTrue(box[2] - box[0] > matrix().size * 6 - 12)
        // поля вырезки - цвета фона кода (белая карточка), а не тёмного окна
        assertEquals(255, QrPrep.cropWithMargin(g, box).at(0, 0))
    }

    @Test fun marginOfALightOnDarkCodeIsDark() {
        val inv = render(matrix(), dark = -1, light = 0xFF000000.toInt())
        val big = Img(inv.w + 200, inv.h + 200, IntArray((inv.w + 200) * (inv.h + 200)) { 0xFF000000.toInt() })
        for (y in 0 until inv.h) System.arraycopy(inv.px, y * inv.w, big.px, (y + 100) * big.w + 100, inv.w)
        val g = QrPrep.luminance(big.w, big.h, big.px)
        val box = QrPrep.codeBounds(g, QrPrep.threshold(g)!!)!!
        assertEquals(0, QrPrep.cropWithMargin(g, box).at(0, 0))
    }

    @Test fun noisyPhotoGetsACleanBlackAndWhiteCandidate() {
        val n = noisy()
        val bw = QrPrep.candidates(n.w, n.h, n.px).last()
        assertTrue(bw.label, bw.label.endsWith("/bw"))
        assertTrue(bw.px.all { it.toInt() == 0 || it.toInt() == -1 })
        assertTrue("крупная картинка уменьшается", maxOf(bw.w, bw.h) <= QrPrep.SMALL_SIDE + 2 * (QrPrep.SMALL_SIDE * 0.12f).toInt() + 2)
    }

    @Test fun plainImageNeedsNoExtraWork() {
        // чистый QR читается первым вариантом - запасные строятся лениво, только при неудаче
        val r = render(matrix())
        val first = QrPrep.candidates(r.w, r.h, r.px).first()
        assertEquals("source", first.label)
        assertEquals(r.w, first.w)
    }

    // ---------------------------------------------------------------- 3. ZXing по тем же пикселям (как в приложении)

    private fun decodes(name: String, img: Img) = assertEquals(name, USER_QR, QrDecoder.decodePixels(img.w, img.h, img.px))

    @Test fun cleanAppQrDecodes() = decodes("QR из приложения", render(matrix()))

    @Test fun tightCropWithoutQuietZoneDecodes() = decodes("обрезан вплотную", render(matrix(), quiet = 0))

    @Test fun transparentPngDecodes() = decodes("прозрачный PNG", render(matrix(), light = 0x00000000))

    @Test fun smallQrOnDarkScreenshotDecodes() = decodes("скриншот в тёмной теме", darkScreenshot())

    @Test fun invertedQrDecodes() = decodes("светлый на тёмном", render(matrix(), dark = -1, light = 0xFF000000.toInt()))

    @Test fun noisyResizedPhotoDecodes() = decodes("шум и нецелый масштаб", noisy())

    @Test fun lowContrastQrDecodes() = decodes("бледный", render(matrix(), dark = gray(150), light = gray(205)))

    @Test fun pictureWithoutQrGivesNull() {
        val w = 300; val h = 200
        assertEquals(null, QrDecoder.decodePixels(w, h, IntArray(w * h) { if ((it / w) % 40 < 20) -1 else gray(30) }))
    }

    // ---------------------------------------------------------------- 4. ошибка - в окне импорта, не на холсте

    @Test fun importErrorsGoToTheImportWindow() {
        val vm = kt("ui/MainViewModel.kt")
        val from = body(vm, "fun importBrushQrFrom(uri: Uri)")
        assertTrue(from.contains("_brushImportStatus.value = BrushImportStatus(qr = true, reading = true)"))
        assertTrue(from.contains("com.vibetoon.data.QrImages.readUri(getApplication(), uri, keep = true)"))
        assertTrue(from.contains("brushImportFailed(true, if (read?.opened == true) com.vibetoon.domain.paint.BrushQr.QrError.NO_CODE.ru"))
        assertTrue(from.contains("if (err != null) brushImportFailed(true, err) else _brushImportStatus.value = null"))
        assertFalse(from.contains("UiState.Message(") || from.contains("brushStudioMessage("))
        // строка QR: ошибка возвращается окну, успех - сообщением (в конструкторе или на холсте)
        val text = body(vm, "fun importBrushQrText(text: String): String?")
        assertFalse(text.contains("UiState.Message("))
        assertEquals(1, Regex("""brushStudioMessage\(""").findAll(text).count())
        // файл .vtbrush - так же
        val file = body(vm, "fun importBrushesFrom(uri: Uri)")
        assertTrue(file.contains("_brushImportStatus.value = BrushImportStatus(qr = false, reading = true)"))
        assertFalse(file.contains("UiState.Message("))
        assertTrue(Regex("""brushImportFailed\(false, """).findAll(file).count() >= 5)
        assertTrue(vm.contains("data class BrushImportStatus(val qr: Boolean, val reading: Boolean, val error: String? = null, val frame: QrFrame? = null)"))
        // окно: в конструкторе - поверх него; без конструктора - в редакторе (из меню ⋮)
        val studio = kt("ui/shell/BrushStudioDialog.kt")
        assertTrue(studio.contains("val importStatus by vm.brushImportStatus.collectAsState()"))
        assertTrue(studio.contains("BrushImportStatusDialog(st,"))
        val shell = kt("ui/shell/EditorShell.kt")
        assertTrue(shell.contains("if (!studioOpenNow) brushImportStatus?.let { st ->"))
        assertTrue(shell.contains("if (!studioOpenNow) brushQrNotice?.let { msg ->"))
        val dlg = kt("ui/shell/BrushTransferChoice.kt")
        assertTrue(dlg.contains("status: com.vibetoon.ui.MainViewModel.BrushImportStatus,\n    onRetry: () -> Unit,\n    onDismiss: () -> Unit,"))
        assertTrue(dlg.contains("CircularProgressIndicator(") && dlg.contains("MaterialTheme.colorScheme.errorContainer"))
    }

    // ---------------------------------------------------------------- 5. конструктор

    @Test fun studioIconsInBothOrientationsAndCollapsibleSandbox() {
        val studio = kt("ui/shell/BrushStudioDialog.kt")
        val actions = studio.substring(studio.indexOf("@Composable fun Actions("), studio.indexOf("@Composable fun Sandbox("))
        assertTrue(actions.contains("@Composable fun Actions() {"))
        assertFalse("текстовых кнопок больше нет", actions.contains("Экспорт всех…") || actions.contains("compact"))
        assertTrue(actions.contains("FlowRow(Modifier.fillMaxWidth().coachTarget(\"studio:actions\"), horizontalArrangement = Arrangement.SpaceBetween"))
        assertTrue(studio.contains("if (d == null) Column(Modifier.fillMaxWidth()) { Actions() }"))
        // пояснение о копии кисти - под песочницей, фишка копии - в ряду своих кистей
        val bar = studio.substring(studio.indexOf("@Composable fun SandboxBar("), studio.indexOf("@Composable fun Tabs("))
        assertTrue(bar.contains("Hint(\"Копия текущей кисти: правки сохранятся как своя кисть\")"))
        assertFalse(actions.contains("Копия текущей кисти"))
        assertTrue(actions.contains("if (unsaved && dNow != null) FilterChip(selected = true"))
        // песочница портрета сворачивается; урок на шагах про неё разворачивает
        assertTrue(bar.contains("Modifier.coachTarget(\"studio:collapse\")) { vm.setStudioSandboxOpen(!sandboxOpen) }"))
        assertTrue(studio.contains("if (sandboxOpen) Sandbox(Modifier.fillMaxWidth().height(sbH.dp), d)"))
        assertTrue(studio.contains("SandboxBar(d, collapsible = true)"))
        assertTrue(studio.contains("if (coachTargets?.any { it == \"studio:sandbox\" || it == \"studio:clear\" } == true) vm.setStudioSandboxOpen(true)"))
        assertTrue(kt("ui/MainViewModel.kt").contains("fun setStudioSandboxOpen(open: Boolean) { _studioSandboxOpen.value = open }"))
        val tut = kt("ui/projects/TutorialsScreen.kt")
        assertTrue(tut.contains("coach = \"studio:collapse\""))
        assertFalse(tut.contains("В альбомной ориентации это отдельные кнопки"))
    }

    @Test fun newStringsTranslated() {
        val table = kt("ui/i18n/I18nTable.kt")
        val res = File(app(), "res")
        for (ru in listOf("Читаю QR-код с картинки…", "Читаю файл кистей…", "Другая картинка…", "Другой файл…", "Скрыть",
                "Свернуть песочницу", "Развернуть песочницу", "Не удалось открыть картинку: выберите PNG или JPEG с QR-кодом",
                "Подойдёт QR-код кисти из VibeToon: сохранённая картинка, скриншот или снимок, код целиком в кадре")) {
            val name = Regex("\"" + Regex.escape(ru) + "\" to R\\.string\\.(\\w+)").find(table)?.groupValues?.get(1)
            assertNotNull(ru, name)
            for (dir in listOf("values-en", "values-ja", "values-zh-rCN"))
                assertTrue("$dir: $ru", File(res, "$dir/strings.xml").readText().contains("name=\"$name\""))
        }
    }

    @Test fun docsDescribeTheRelease() {
        fun doc(path: String) = File(app(), "../../../$path").readText()
        assertTrue(doc("docs/CHANGELOG_RU.md").contains("## 0.5.7"))
        assertTrue(doc("docs/testing/TESTING_GUIDE_RU.md").contains("## 107."))
        assertTrue(doc("docs/RELEASE_NOTES_RU.md").contains("inJustDecodeBounds") || doc("docs/RELEASE_NOTES_RU.md").contains("(0.5.7)"))
    }

    // ---------------------------------------------------------------- исходники

    private fun app(): File = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }
    private fun kt(path: String) = File(app(), "java/com/vibetoon/$path").readText()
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
}
