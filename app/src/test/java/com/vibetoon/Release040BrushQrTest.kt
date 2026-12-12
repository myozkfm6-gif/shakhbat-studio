package com.vibetoon

import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.decoder.Decoder
import com.vibetoon.domain.paint.BrushBlend
import com.vibetoon.domain.paint.BrushExchange
import com.vibetoon.domain.paint.BrushExtras
import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.paint.BrushPreset
import com.vibetoon.domain.paint.BrushQr
import com.vibetoon.domain.paint.BrushShape
import com.vibetoon.domain.paint.BrushTexture
import com.vibetoon.domain.paint.BrushType
import com.vibetoon.domain.paint.DabRotation
import com.vibetoon.domain.paint.GrainKind
import com.vibetoon.domain.paint.GrainMode
import com.vibetoon.domain.paint.PatternMode
import com.vibetoon.domain.paint.StrokeMode
import com.vibetoon.domain.qr.Base45
import com.vibetoon.domain.qr.QrCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.4.0: кисть через QR-код. Генератор QR проверяется независимым декодером (ZXing - тем же, что читает QR в
 * приложении): все версии 1–40 и уровни L/M/Q/H, режимы байтов и буквенно-цифровой. Полезная нагрузка: кисть со
 * всеми параметрами возвращается без потерь, текстуры кладутся в QR, когда помещаются, иначе - ссылкой; без текстуры
 * кисть импортируется без неё с подсказкой про .vtbrush; повреждённые и чужие QR не применяются.
 */
class Release040BrushQrTest {
    private fun tex(seed: Int, side: Int) = BrushTexture(side, side, ByteArray(side * side) { ((it * 37 + seed * 101) and 0xFF).toByte() })
    /** Шумная текстура - PNG почти не сжимается (как фото-кончик). */
    private fun noisy(seed: Long, side: Int): BrushTexture { val r = java.util.Random(seed); return BrushTexture(side, side, ByteArray(side * side) { r.nextInt(256).toByte() }) }

    private fun everything(tipId: String? = null, patternId: String? = null) = BrushParams(
        size = 37.5f, spacing = 0.375f, minSizePercent = 0.25f, flow = 0.625f, opacity = 0.75f, hardness = 0.5f,
        mode = StrokeMode.ACCUMULATE, shape = BrushShape.SQUARE, color = 0xFF336699.toInt(),
        grain = GrainKind.values().last { it != GrainKind.NONE }, grainMode = GrainMode.CANVAS, grainScale = 2.5f, grainContrast = 1.5f,
        roundness = 0.5f, curve = 1, rotation = DabRotation.TRAJECTORY, taperPx = 120f, pixelSnap = true, presetId = "user_full",
        ext = BrushExtras(
            startThickness = 0.25f, endThickness = 0.5f, startOpacity = 0.125f, endOpacity = 0.375f, startLengthPx = 300f, endLengthPx = 150f,
            forcedTaper = true, blur = 0.25f, tipId = tipId, tipStrength = 0.5f, initialAngleDeg = 45f, rotationFollow = 0.75f,
            shapeSmoothing = 0.5f, jitterVertical = 1.5f, jitterVerticalLimit = true, jitterSize = 0.25f, jitterOpacity = 0.5f,
            jitterSpacing = 0.125f, jitterAngle = 0.625f, jitterHue = 0.0625f, jitterSaturation = 0.25f, jitterBrightness = 0.375f,
            type = if (patternId != null) BrushType.DUAL else BrushType.WATERCOLOR, patternId = patternId, patternMode = PatternMode.DAB,
            patternStrength = 0.75f, patternLower = 0.25f, patternScale = 3.5f, patternAngleDeg = -30f, patternOffsetX = 12f, patternOffsetY = -40f,
            patternSmoothing = 0.25f, speedSize = 300, speedOpacity = 40, speedBlur = 0.5f, pressureOpacity = 0.75f, pressureBlur = 0.25f,
            pressureGamma = 2.5f, minSizePx = 3f, maxSizePx = 900f, blend = BrushBlend.SCREEN
        )
    )

    /** Матрица QR -> текст независимым декодером (как при чтении картинки). */
    private fun scan(q: QrCode): String {
        val m = BitMatrix(q.size)
        for (y in 0 until q.size) for (x in 0 until q.size) if (q.get(x, y)) m.set(x, y)
        return Decoder().decode(m).text
    }

    /** Без цвета и id: то, что переносит обмен кистями. */
    private fun same(a: BrushParams, b: BrushParams) = a.copy(color = 0, presetId = "") == b.copy(color = 0, presetId = "")

    // ---------------------------------------------------------------- генератор QR

    @Test fun qrEncoderMatchesIndependentDecoderAtEveryVersionAndLevel() {
        val rnd = java.util.Random(7)
        for (ecl in QrCode.Ecc.values()) for (v in QrCode.MIN_VERSION..QrCode.MAX_VERSION) {
            val n = QrCode.alphanumericCapacity(v, ecl)
            val text = String(CharArray(n) { QrCode.ALPHANUMERIC_CHARSET[rnd.nextInt(45)] })
            val q = QrCode.encodeText(text, ecl)
            assertEquals("ровно по ёмкости - версия $v-$ecl", v, q.version)
            assertEquals(v * 4 + 17, q.size)
            assertEquals("$ecl v$v", text, scan(q))
        }
    }

    @Test fun byteModeRoundTripsUtf8() {
        val s = "Кисть «Акварель» ✓ brush"
        val q = QrCode.encodeText(s, QrCode.Ecc.M)
        assertEquals(s, scan(q))
        for (ecl in QrCode.Ecc.values()) for (v in listOf(1, 9, 10, 26, 27, 40)) {
            val bytes = ByteArray(QrCode.byteCapacity(v, ecl)) { ('a' + it % 26).code.toByte() }
            assertEquals(v, QrCode.encodeBytes(bytes, ecl).version)
        }
    }

    @Test fun capacitiesMatchTheStandard() {
        // ISO/IEC 18004, таблица 7: версия 40
        assertEquals(4296, QrCode.alphanumericCapacity(40, QrCode.Ecc.L))
        assertEquals(3391, QrCode.alphanumericCapacity(40, QrCode.Ecc.M))
        assertEquals(2953, QrCode.byteCapacity(40, QrCode.Ecc.L))
        assertEquals(2331, QrCode.byteCapacity(40, QrCode.Ecc.M))
        assertEquals(25, QrCode.alphanumericCapacity(1, QrCode.Ecc.L))
        assertEquals(3391, BrushQr.CAPACITY)
    }

    @Test fun tooLongTextIsReportedNotCrashed() {
        val text = "A".repeat(QrCode.alphanumericCapacity(40, QrCode.Ecc.M) + 1)
        assertNull(QrCode.versionFor(text, QrCode.Ecc.M))
        var thrown = false
        try { QrCode.encodeText(text, QrCode.Ecc.M) } catch (e: QrCode.TooLong) { thrown = true }
        assertTrue(thrown)
    }

    @Test fun maskIsChosenAndFormatIsReadable() {
        // разные данные - разные маски (выбор по штрафам, а не одна фиксированная)
        val masks = (0 until 40).map { QrCode.encodeText("VTB1:" + "X".repeat(it * 7), QrCode.Ecc.M).mask }.toSet()
        assertTrue("масок: $masks", masks.size >= 3)
    }

    // ---------------------------------------------------------------- Base45

    @Test fun base45RoundTripAndRfcVectors() {
        assertEquals("BB8", Base45.encode("AB".toByteArray()))
        assertEquals("%69 VD92EX0", Base45.encode("Hello!!".toByteArray()))
        assertEquals("UJCLQE7W581", Base45.encode("base-45".toByteArray()))
        assertEquals("ietf!", String(Base45.decode("QED8WEX0")!!))
        val r = java.util.Random(3)
        for (n in 0..200) { val b = ByteArray(n) { r.nextInt(256).toByte() }; assertTrue(b.contentEquals(Base45.decode(Base45.encode(b)))) }
        assertNull(Base45.decode("GGW"))      // 65535 + 1
        assertNull(Base45.decode("ZZZZ"))     // неполная тройка
        assertNull(Base45.decode("ab"))       // строчные - не алфавит QR
        assertTrue(QrCode.isAlphanumeric(Base45.encode(ByteArray(256) { it.toByte() })))
    }

    // ---------------------------------------------------------------- полезная нагрузка кисти

    @Test fun fullBrushRoundTripsThroughARealQr() {
        val p = BrushPreset("user_7", "Моя «акварель»", everything())
        val enc = BrushQr.encode(p, emptyMap())!!
        assertTrue(enc.text.startsWith(BrushQr.PREFIX))
        assertTrue("буквенно-цифровой режим", QrCode.isAlphanumeric(enc.text))
        // все ~60 параметров не по умолчанию - всё равно далеко от предела (версия 40); обычная кисть - маленький QR
        assertTrue("кисть без текстур (версия ${enc.version}, ${enc.chars} символов)", enc.version <= 22 && enc.chars < BrushQr.CAPACITY / 2)
        val typical = BrushQr.encode(BrushPreset("user_2", "Карандаш", BrushParams(size = 6f, opacity = 0.8f, hardness = 0.9f, spacing = 0.1f)), emptyMap())!!
        assertTrue("обычная кисть - версия ${typical.version}", typical.version <= 8)
        val scanned = scan(enc.qr())
        assertEquals(enc.text, scanned)
        val q = BrushQr.decode(scanned, setOf("user_1"), emptyMap())
        assertTrue(BrushQr.report(q), q.ok)
        val got = q.result!!.items.single()
        assertEquals("Моя «акварель»", got.title)
        assertTrue("все параметры без потерь", same(p.params, got.params))
        assertTrue(BrushExchange.isCustom(got.id))
        assertEquals("цвет не переносится", BrushParams().color, got.params.color)
        assertTrue(q.missingTextures.isEmpty())
        assertEquals("Кисть из QR-кода добавлена: Моя «акварель»", BrushQr.report(q))
    }

    @Test fun defaultsAreOmittedAndNumbersAreShort() {
        val json = BrushQr.unpack(BrushQr.encode(BrushPreset("user_1", "a", BrushParams(size = 40f)), emptyMap())!!.text)!!
        assertTrue(json, json.contains("\"size\":40") && !json.contains("40.0"))
        assertFalse("значения по умолчанию не пишутся", json.contains("spacing"))
        val j2 = BrushQr.unpack(BrushQr.encode(BrushPreset("user_1", "a", BrushParams(spacing = 0.3f)), emptyMap())!!.text)!!
        assertTrue(j2, j2.contains("0.3") && !j2.contains("0.30000"))
    }

    @Test fun existingBrushIsNeverOverwritten() {
        val p = BrushPreset("user_1", "A", everything())
        val q = BrushQr.decode(BrushQr.encode(p, emptyMap())!!.text, setOf("user_1", "user_2", "user_qr"), emptyMap())
        val id = q.result!!.items.single().id
        assertFalse(id in setOf("user_1", "user_2", "user_qr"))
    }

    @Test fun smallTexturesTravelInsideTheQr() {
        val tip = tex(1, 16); val pat = tex(2, 24)
        val p = BrushPreset("user_1", "Текстурная", everything(tip.id, pat.id))
        val enc = BrushQr.encode(p, mapOf(tip.id to tip, pat.id to pat))!!
        assertTrue(enc.textures.all { it.embedded })
        assertTrue(enc.referencedOnly.isEmpty())
        val q = BrushQr.decode(scan(enc.qr()), emptySet(), emptyMap())   // на телефоне получателя текстур нет
        assertTrue(BrushQr.report(q), q.ok)
        val got = q.result!!.items.single()
        assertEquals(tip.id, got.params.ext.tipId); assertEquals(pat.id, got.params.ext.patternId)
        assertTrue(q.result!!.textures[tip.id]!!.gray.contentEquals(tip.gray))
        assertTrue(q.missingTextures.isEmpty())
        assertTrue(same(p.params, got.params))
    }

    @Test fun heavyTextureGoesByReferenceAndImportKeepsTheBrush() {
        val big = noisy(5, 128)   // ~16 КБ шума - в QR (~2,2 КБ) не помещается даже уменьшенной до 16 px при малой ёмкости
        val p = BrushPreset("user_1", "Тяжёлая", everything(big.id, null))
        // 0.4.8: ёмкость, в которую помещается только кисть без текстур, - текстура идёт ссылкой (последний вариант)
        val bare = BrushQr.encode(p, emptyMap())!!.text.length
        val enc = BrushQr.encode(p, mapOf(big.id to big), capacity = bare + 40)!!
        assertTrue(enc.text.length <= bare + 40)
        assertEquals(0, enc.reducedSide)
        assertEquals(listOf(big.id), enc.referencedOnly.map { it.id })
        assertEquals(128, enc.referencedOnly.single().w)
        // у получателя текстуры нет: кисть импортируется без неё, со всеми остальными параметрами, и с подсказкой
        val q = BrushQr.decode(enc.text, emptySet(), emptyMap())
        assertTrue(q.ok)
        val got = q.result!!.items.single()
        assertNull(got.params.ext.tipId)
        assertEquals(p.params.ext.tipStrength, got.params.ext.tipStrength)
        assertEquals(p.params.size, got.params.size)
        assertEquals(listOf(big.id), q.missingTextures.map { it.id })
        val msg = BrushQr.report(q)
        assertTrue(msg, msg.contains(".vtbrush") && msg.contains("Тяжёлая"))
        // у получателя текстура уже есть (та же картинка из пакета) - находится по id-хешу
        val q2 = BrushQr.decode(enc.text, emptySet(), mapOf(big.id to big))
        assertEquals(big.id, q2.result!!.items.single().params.ext.tipId)
        assertTrue(q2.missingTextures.isEmpty())
        assertTrue(same(p.params, q2.result!!.items.single().params))
    }

    @Test fun smallerTextureIsEmbeddedWhenOnlyOneFits() {
        val small = tex(3, 16); val big = noisy(9, 128)
        val p = BrushPreset("user_1", "Две", everything(big.id, small.id))
        // 0.4.8: обе текстуры внутри - крупная уменьшена (раньше она шла ссылкой, и у получателя штамп был круглым)
        val enc = BrushQr.encode(p, mapOf(small.id to small, big.id to big))!!
        assertTrue(enc.reducedSide in BrushQr.REDUCED_SIDES.toList())
        assertTrue(enc.textures.all { it.embedded })
        val q = BrushQr.decode(enc.text, emptySet(), emptyMap())
        val got = q.result!!.items.single()
        assertEquals("маленькая текстура не меняется", small.id, got.params.ext.patternId)
        val tip = got.params.ext.tipId
        assertNotNull(tip); assertTrue(tip != big.id)
        assertTrue(maxOf(q.result!!.textures[tip]!!.w, q.result!!.textures[tip]!!.h) <= enc.reducedSide)
        assertTrue(q.missingTextures.isEmpty())
    }

    @Test fun tamperedEmbeddedTextureIsRejectedByChecksum() {
        val tip = tex(1, 16)
        val p = BrushPreset("user_1", "A", everything(tip.id, null))
        val json = BrushQr.unpack(BrushQr.encode(p, mapOf(tip.id to tip))!!.text)!!
        // другая картинка под тем же id - контрольная сумма (id = хеш содержимого) не совпадает
        val other = com.vibetoon.domain.paint.BrushTextures.toBase64(tex(2, 16))
        val forged = json.replace(Regex("\"${tip.id}\":\"[^\"]+\""), "\"${tip.id}\":\"$other\"")
        val q = BrushQr.decode(BrushQr.pack(forged), emptySet(), emptyMap())
        assertTrue(q.ok)
        assertNull("подменённая текстура не принимается", q.result!!.items.single().params.ext.tipId)
        assertEquals(1, q.missingTextures.size)
    }

    @Test fun damagedForeignAndNewerCodesAreRejectedCleanly() {
        val text = BrushQr.encode(BrushPreset("user_1", "A", everything()), emptyMap())!!.text
        assertEquals(BrushQr.QrError.NOT_BRUSH, BrushQr.decode("https://example.com", emptySet(), emptyMap()).error)
        assertEquals(BrushQr.QrError.NO_CODE, BrushQr.decode("  ", emptySet(), emptyMap()).error)
        assertEquals(BrushQr.QrError.DAMAGED, BrushQr.decode(text.dropLast(7), emptySet(), emptyMap()).error)
        assertEquals(BrushQr.QrError.DAMAGED, BrushQr.decode(BrushQr.PREFIX + "abc", emptySet(), emptyMap()).error)
        assertEquals(BrushQr.QrError.NEWER_VERSION, BrushQr.decode(BrushQr.pack("""{"f":"vtqr","v":99,"p":{}}"""), emptySet(), emptyMap()).error)
        assertEquals(BrushQr.QrError.NOT_BRUSH, BrushQr.decode(BrushQr.pack("""{"f":"other"}"""), emptySet(), emptyMap()).error)
        val corrupt = BrushQr.decode(BrushQr.pack("""{"f":"vtqr","v":1,"t":"x","p":{"size":"big"}}"""), emptySet(), emptyMap())
        assertFalse(corrupt.ok)
        assertNotNull(corrupt.result?.error)
        for (q in listOf(BrushQr.decode("https://example.com", emptySet(), emptyMap()), corrupt)) assertTrue(BrushQr.report(q).isNotBlank())
    }

    @Test fun compressionBombIsRefused() {
        val bomb = "{\"f\":\"vtqr\",\"v\":1,\"t\":\"" + "A".repeat(BrushQr.MAX_INFLATED + 10) + "\",\"p\":{}}"
        assertNull(BrushQr.unpack(BrushQr.pack(bomb)))
    }

    @Test fun plainBrushFileJsonInAQrIsAccepted() {
        // QR, в который положили обычный файл кистей текстом (формат vibetoon-brushes)
        val file = BrushExchange.encode(listOf(BrushPreset("user_1", "Файл", BrushParams(size = 12f))))
        val q = BrushQr.decode(file, emptySet(), emptyMap())
        assertTrue(BrushQr.report(q), q.ok)
        assertEquals(12f, q.result!!.items.single().params.size)
    }

    @Test fun longTitleIsCutLikeFileImport() {
        val q = BrushQr.decode(BrushQr.encode(BrushPreset("user_1", "Ж".repeat(200), BrushParams()), emptyMap())!!.text, emptySet(), emptyMap())
        assertTrue(q.result!!.items.single().title.length <= BrushExchange.MAX_TITLE)
    }

    // ---------------------------------------------------------------- проводка

    private fun src(path: String) = File("src/main/java/com/vibetoon/$path").readText()

    @Test fun wiringExportShowsQrAndImportReadsAnImage() {
        val vm = src("ui/MainViewModel.kt")
        for (f in listOf("fun brushQrFor(", "fun currentBrushQr(", "fun shareBrushQr(", "fun saveBrushQrTo(", "fun importBrushQrFrom(", "fun importBrushQrText(", "fun qrCaptureUri("))
            assertTrue(f, vm.contains(f))
        val imp = vm.substringAfter("fun importBrushQrText(").substringBefore("\n    }\n")
        assertTrue("лимит текстур как у файлов", imp.contains("BUDGET_BYTES") && imp.contains("BrushExchange.merge"))
        val studio = src("ui/shell/BrushStudioDialog.kt")
        assertTrue(studio.contains("BrushQrDialog(") && studio.contains("vm.importBrushQrFrom("))
        assertTrue("снимок системной камерой", studio.contains("TakePicture()"))
        val dlg = src("ui/shell/BrushQrDialog.kt")
        assertTrue(dlg.contains("referencedOnly") && dlg.contains(".vtbrush"))
        assertTrue(File("src/main/res/xml/file_paths.xml").readText().contains("cache-path"))
        assertFalse("камера - системная, разрешение не нужно", File("src/main/AndroidManifest.xml").readText().contains("android.permission.CAMERA"))
        assertTrue(File("build.gradle.kts").readText().contains("com.google.zxing:core"))
    }
}
