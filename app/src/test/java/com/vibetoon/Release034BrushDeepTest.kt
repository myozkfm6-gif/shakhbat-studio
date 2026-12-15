package com.vibetoon

import com.vibetoon.domain.paint.ActiveBrush
import com.vibetoon.domain.paint.BrushBlend
import com.vibetoon.domain.paint.BrushExchange
import com.vibetoon.domain.paint.BrushExtras
import com.vibetoon.domain.paint.BrushPackage
import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.paint.BrushPreset
import com.vibetoon.domain.paint.BrushPresets
import com.vibetoon.domain.paint.BrushShape
import com.vibetoon.domain.paint.BrushStudio
import com.vibetoon.domain.paint.BrushTexture
import com.vibetoon.domain.paint.BrushType
import com.vibetoon.domain.paint.DabRotation
import com.vibetoon.domain.paint.ExchangeError
import com.vibetoon.domain.paint.GrainKind
import com.vibetoon.domain.paint.GrainMode
import com.vibetoon.domain.paint.PatternMode
import com.vibetoon.domain.paint.StrokeMode
import com.vibetoon.domain.project.MiniJson
import com.vibetoon.domain.settings.SettingsBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.3.4: глубокая перепроверка кистей. Каждый параметр (основа, форма, разброс, тип, узор, динамика, мин./макс.
 * размер, смешивание) выставляется в значение, отличное от умолчания, и проходит все пути хранения: JSON-файл,
 * пакет .vtbrush с текстурами, активная кисть в настройках, резервная копия настроек - и возвращается без потерь.
 * Плюс повреждённые и несовместимые файлы: ничего не применяется частично, существующие кисти не затираются.
 */
class Release034BrushDeepTest {
    private fun tex(seed: Int, side: Int = 16) = BrushTexture(side, side, ByteArray(side * side) { ((it * 37 + seed * 101) and 0xFF).toByte() })
    private val tip = tex(1)
    private val pattern = tex(2, 24)
    private val textures = mapOf(tip.id to tip, pattern.id to pattern)

    /** Все поля не по умолчанию (значения точно представимы во float/double). */
    private fun everything(id: String = "user_full", mode: StrokeMode = StrokeMode.ACCUMULATE) = BrushParams(
        size = 37.5f, spacing = 0.375f, minSizePercent = 0.25f, flow = 0.625f, opacity = 0.75f, hardness = 0.5f,
        mode = mode, shape = BrushShape.SQUARE, color = 0xFF336699.toInt(),
        grain = GrainKind.values().last { it != GrainKind.NONE }, grainMode = GrainMode.CANVAS, grainScale = 2.5f, grainContrast = 1.5f,
        roundness = 0.5f, curve = 1, rotation = DabRotation.TRAJECTORY, taperPx = 120f, pixelSnap = true, presetId = id,
        ext = BrushExtras(
            startThickness = 0.25f, endThickness = 0.5f, startOpacity = 0.125f, endOpacity = 0.375f, startLengthPx = 300f, endLengthPx = 150f,
            forcedTaper = true, blur = 0.25f, tipId = tip.id, tipStrength = 0.5f, initialAngleDeg = 45f, rotationFollow = 0.75f,
            shapeSmoothing = 0.5f, jitterVertical = 1.5f, jitterVerticalLimit = true, jitterSize = 0.25f, jitterOpacity = 0.5f,
            jitterSpacing = 0.125f, jitterAngle = 0.625f, jitterHue = 0.0625f, jitterSaturation = 0.25f, jitterBrightness = 0.375f,
            type = BrushType.DUAL, patternId = pattern.id, patternMode = PatternMode.DAB, patternStrength = 0.75f, patternLower = 0.25f,
            patternScale = 3.5f, patternAngleDeg = -30f, patternOffsetX = 12f, patternOffsetY = -40f, patternSmoothing = 0.25f,
            speedSize = 300, speedOpacity = 40, speedBlur = 0.5f, pressureOpacity = 0.75f, pressureBlur = 0.25f, pressureGamma = 2.5f,
            pressureGrain = 0.625f, grainShade = 0.375f,   // 0.8.19
            minSizePx = 3f, maxSizePx = 900f, blend = BrushBlend.SCREEN, flatPressure = true   // 0.8.23
        )
    )

    @Test fun premiseEveryFieldDiffersFromDefault() {
        val p = everything(); val d = BrushParams(); val e = p.ext; val de = BrushExtras.DEFAULT
        // если появится новое поле, этот список и everything() нужно дополнить - иначе тест не проверит его хранение
        val diffs = listOf(p.size != d.size, p.spacing != d.spacing, p.minSizePercent != d.minSizePercent, p.flow != d.flow, p.opacity != d.opacity,
            p.hardness != d.hardness, p.mode != d.mode, p.shape != d.shape, p.grain != d.grain, p.grainMode != d.grainMode, p.grainScale != d.grainScale,
            p.grainContrast != d.grainContrast, p.roundness != d.roundness, p.curve != d.curve, p.rotation != d.rotation, p.taperPx != d.taperPx,
            p.pixelSnap != d.pixelSnap,
            e.startThickness != de.startThickness, e.endThickness != de.endThickness, e.startOpacity != de.startOpacity, e.endOpacity != de.endOpacity,
            e.startLengthPx != de.startLengthPx, e.endLengthPx != de.endLengthPx, e.forcedTaper != de.forcedTaper, e.blur != de.blur, e.tipId != de.tipId,
            e.tipStrength != de.tipStrength, e.initialAngleDeg != de.initialAngleDeg, e.rotationFollow != de.rotationFollow, e.shapeSmoothing != de.shapeSmoothing,
            e.jitterVertical != de.jitterVertical, e.jitterVerticalLimit != de.jitterVerticalLimit, e.jitterSize != de.jitterSize, e.jitterOpacity != de.jitterOpacity,
            e.jitterSpacing != de.jitterSpacing, e.jitterAngle != de.jitterAngle, e.jitterHue != de.jitterHue, e.jitterSaturation != de.jitterSaturation,
            e.jitterBrightness != de.jitterBrightness, e.type != de.type, e.patternId != de.patternId, e.patternMode != de.patternMode,
            e.patternStrength != de.patternStrength, e.patternLower != de.patternLower, e.patternScale != de.patternScale, e.patternAngleDeg != de.patternAngleDeg,
            e.patternOffsetX != de.patternOffsetX, e.patternOffsetY != de.patternOffsetY, e.patternSmoothing != de.patternSmoothing, e.speedSize != de.speedSize,
            e.speedOpacity != de.speedOpacity, e.speedBlur != de.speedBlur, e.pressureOpacity != de.pressureOpacity, e.pressureBlur != de.pressureBlur,
            e.pressureGamma != de.pressureGamma, e.pressureGrain != de.pressureGrain, e.grainShade != de.grainShade, e.minSizePx != de.minSizePx, e.maxSizePx != de.maxSizePx, e.blend != de.blend,
            e.flatPressure != de.flatPressure)
        assertEquals(17 + 44, diffs.size)
        diffs.forEachIndexed { i, ok -> assertTrue("поле №$i совпадает с умолчанием", ok) }
        // число полей data class: если добавят поле, а сюда не впишут - тест упадёт (componentN)
        assertEquals("BrushExtras: 44 поля (0.8.23: флаг копии маркера)", 44, BrushExtras::class.java.declaredMethods.count { Regex("component\\d+").matches(it.name) })
        assertEquals("BrushParams: 20 полей (вкл. цвет, пресет, ext)", 20, BrushParams::class.java.declaredMethods.count { Regex("component\\d+").matches(it.name) })
        assertEquals("предпосылка: sanitize не меняет значения", e, BrushExtras.sanitize(e, 1000))
    }

    @Test fun everyParameterSurvivesJsonFile() {
        val p = everything()
        val text = BrushExchange.encode(listOf(BrushPreset("user_full", "Полная", p)), textures)
        val r = BrushExchange.decodeFull(text)
        assertTrue(r.ok); assertEquals(0, r.skipped)
        val back = r.items.single()
        assertEquals("Полная", back.title)
        assertEquals("цвет в файл кисти не переносится", p.copy(color = BrushParams().color, presetId = back.id), back.params)
        assertEquals(setOf(tip.id, pattern.id), r.textures.keys)
        assertTrue(r.textures.getValue(tip.id).gray.contentEquals(tip.gray))
    }

    @Test fun everyParameterSurvivesVtbrushPackageWithTextures() {
        val list = listOf(BrushPreset("user_full", "Полная", everything()), BrushPreset("user_er", "Ластик-узор", everything("user_er", StrokeMode.ERASE)))
        val bytes = BrushPackage.export(list, textures)
        assertTrue(BrushPackage.isZip(bytes))
        val r = BrushPackage.read(bytes)
        assertTrue(r.ok)
        assertEquals(2, r.items.size)
        for ((src, got) in list.zip(r.items)) assertEquals(src.params.copy(color = BrushParams().color, presetId = got.id), got.params)
        assertEquals(StrokeMode.ERASE, r.items[1].params.mode)
        assertTrue(r.textures.getValue(pattern.id).gray.contentEquals(pattern.gray))
        // повторный импорт того же файла не затирает уже импортированные: новые id
        val again = BrushPackage.read(bytes, r.items.map { it.id }.toSet())
        assertTrue(again.ok)
        assertTrue(again.items.none { a -> r.items.any { it.id == a.id } })
        val merged = BrushExchange.merge(r.items, again.items)
        assertEquals(4, merged.size)
        assertEquals("первые - нетронуты", r.items, merged.take(2))
    }

    @Test fun activeBrushAndEraserSurviveRestartWithColor() {
        val brush = everything()
        val stored = ActiveBrush.decode(ActiveBrush.encode(brush), eraser = false)
        assertEquals(brush, stored)
        val er = everything("e_hard", StrokeMode.ERASE)
        assertEquals("у ластика нет цвета", er.copy(color = BrushParams().color), ActiveBrush.decode(ActiveBrush.encode(er), eraser = true))
        assertNull("ластик не встаёт кистью", ActiveBrush.decode(ActiveBrush.encode(er), eraser = false))
        // своя кисть, изменённая в конструкторе: берутся её свежие параметры, цвет - сохранённый
        val edited = BrushPreset("user_full", "Полная", brush.copy(size = 80f, ext = brush.ext.copy(blend = BrushBlend.ADD)))
        val resolved = ActiveBrush.resolve(stored, listOf(edited), BrushPresets.brushes, BrushParams())
        assertEquals(80f, resolved.size, 0f); assertEquals(BrushBlend.ADD, resolved.ext.blend); assertEquals(brush.color, resolved.color)
        // удалённая своя - сохранённые настройки под встроенным id
        val gone = ActiveBrush.resolve(stored, emptyList(), BrushPresets.brushes, BrushParams())
        assertEquals(BrushParams().presetId, gone.presetId); assertEquals(brush.size, gone.size, 0f)
    }

    @Test fun manualSettingsBackupRestoresBrushesAndActiveBrushExactly() {
        val list = listOf(BrushPreset("user_full", "Полная", everything()))
        val brushesJson = BrushExchange.encode(list, textures)
        val active = ActiveBrush.encode(everything())
        val eraser = ActiveBrush.encode(everything("e_hard", StrokeMode.ERASE))
        val backup = SettingsBackup.encode(mapOf(BrushExchange.PREF_KEY to brushesJson, ActiveBrush.PREF_BRUSH to active, ActiveBrush.PREF_ERASER to eraser, "accent" to 3))
        val back = SettingsBackup.decode(backup)!!
        // запись в настройки при восстановлении (строка к строке; на чистой установке ключа ещё нет)
        val restoredBrushes = SettingsBackup.restorable(null, back.getValue(BrushExchange.PREF_KEY)) as String
        val restoredActive = SettingsBackup.restorable("старое", back.getValue(ActiveBrush.PREF_BRUSH)) as String
        assertEquals(brushesJson, restoredBrushes)
        val custom = BrushExchange.loadFull(restoredBrushes)
        assertEquals(list.single().params.copy(color = BrushParams().color), custom.items.single().params)
        assertEquals(2, custom.textures.size)
        val a = ActiveBrush.resolve(ActiveBrush.decode(restoredActive, eraser = false), custom.items, BrushPresets.brushes, BrushParams())
        assertEquals(everything().ext, a.ext); assertEquals(everything().color, a.color)
        assertNotNull(ActiveBrush.decode(back.getValue(ActiveBrush.PREF_ERASER) as String, eraser = true))
    }

    @Test fun resetReturnsStudioParametersButKeepsModeColorShapeAndBase() {
        val p = everything()
        val r = BrushStudio.resetAll(p)
        val d = BrushParams()
        // 0.8.23: сброс оставляет только флаг копии маркера (flatPressure) - он не параметр «Студии кистей»
        assertEquals(BrushExtras.resetOf(p.ext), r.ext)
        assertEquals(BrushExtras.DEFAULT, BrushStudio.resetAll(p.copy(ext = p.ext.copy(flatPressure = false))).ext)
        assertEquals(listOf(d.size, d.spacing, d.minSizePercent, d.flow, d.opacity, d.hardness, d.roundness, d.taperPx),
            listOf(r.size, r.spacing, r.minSizePercent, r.flow, r.opacity, r.hardness, r.roundness, r.taperPx))
        assertEquals(listOf<Any>(p.mode, p.color, p.shape, p.grain, p.presetId), listOf<Any>(r.mode, r.color, r.shape, r.grain, r.presetId))
        // сброшенная кисть и в файле - без раздела ext (как кисть 0.2); 0.8.23: у копии маркера в ext только флаг
        assertFalse(BrushExchange.paramsToMap(r.copy(ext = BrushExtras.DEFAULT)).containsKey("ext"))
        assertEquals(mapOf("flatPressure" to true), BrushExchange.paramsToMap(r)["ext"])
    }

    // ------------------------------------------------------------ повреждённые и несовместимые файлы

    private fun withBrush(params: Map<String, Any?>): String = MiniJson.stringify(linkedMapOf<String, Any?>(
        "format" to BrushExchange.FORMAT, "version" to BrushExchange.VERSION,
        "brushes" to listOf(
            linkedMapOf("id" to "u_a", "title" to "A", "params" to BrushExchange.paramsToMap(BrushParams(size = 10f))),
            linkedMapOf("id" to "u_b", "title" to "B", "params" to params),
            linkedMapOf("id" to "u_c", "title" to "C", "params" to BrushExchange.paramsToMap(BrushParams(size = 30f)))
        )))

    @Test fun brokenBrushIsSkippedOthersImported() {
        val good = BrushExchange.paramsToMap(everything().copy(ext = everything().ext.copy(tipId = null, patternId = null)))
        val cases = listOf(
            good + ("opacity" to "много"),
            good + ("mode" to "LASER"),
            good + ("ext" to (good["ext"] as Map<*, *> + ("type" to "HOLOGRAM"))),
            good + ("ext" to (good["ext"] as Map<*, *> + ("blend" to 5))),
            good + ("ext" to (good["ext"] as Map<*, *> + ("jitterSize" to true))),
            good + ("ext" to (good["ext"] as Map<*, *> + ("tip" to "../../etc"))),
            good + ("ext" to "не объект")
        )
        for ((i, bad) in cases.withIndex()) {
            val r = BrushExchange.decodeFull(withBrush(bad))
            assertTrue("случай $i: файл открывается", r.ok)
            assertEquals("случай $i: пропущена одна", 1, r.skipped)
            assertEquals(listOf("A", "C"), r.items.map { it.title })
        }
        // числа вне пределов - зажимаются, а не ломают кисть
        val clamp = BrushExchange.decodeFull(withBrush(good + ("size" to 1e9) + ("ext" to (good["ext"] as Map<*, *> + ("minSize" to 2000.0) + ("maxSize" to 1.0)))))
        val b = clamp.items[1].params
        assertEquals(1500f, b.size, 0f)
        assertTrue("мин ≤ макс после зажима", b.ext.minSizePx <= b.ext.maxSizePx)
    }

    @Test fun incompatibleFilesAreRefusedWithReason() {
        assertEquals(ExchangeError.EMPTY, BrushPackage.read(ByteArray(0)).error)
        assertEquals(ExchangeError.NOT_JSON, BrushExchange.decodeFull("{не json").error)
        assertEquals(ExchangeError.NOT_BRUSHES, BrushExchange.decodeFull("{\"format\":\"something\",\"brushes\":[]}").error)
        assertEquals(ExchangeError.NEWER_VERSION, BrushExchange.decodeFull("{\"format\":\"${BrushExchange.FORMAT}\",\"version\":${BrushExchange.VERSION + 1},\"brushes\":[]}").error)
        assertEquals(ExchangeError.NO_BRUSHES, BrushExchange.decodeFull("{\"format\":\"${BrushExchange.FORMAT}\",\"version\":1,\"brushes\":[1,\"x\"]}").error)
        assertEquals(ExchangeError.PALETTE_IN_BRUSHES, BrushExchange.decodeFull("GIMP Palette\nName: x\n255 0 0 red\n").error)
        // кисть версии 1 (без ext) - открывается как раньше
        val v1 = BrushExchange.decodeFull("{\"format\":\"${BrushExchange.FORMAT}\",\"version\":1,\"brushes\":[{\"id\":\"u_1\",\"title\":\"Старая\",\"params\":{\"size\":12}}]}")
        assertTrue(v1.ok); assertEquals(BrushExtras.DEFAULT, v1.items.single().params.ext)
    }

    @Test fun corruptOrTruncatedPackageAppliesNothing() {
        val bytes = BrushPackage.export(listOf(BrushPreset("user_full", "Полная", everything())), textures)
        // обрезка внутри данных записей (до центрального каталога): последняя текстура неполная
        val central = (0 until bytes.size - 3).first { bytes[it] == 'P'.code.toByte() && bytes[it + 1] == 'K'.code.toByte() && bytes[it + 2].toInt() == 1 && bytes[it + 3].toInt() == 2 }
        for (cut in listOf(central - 20, bytes.size / 2, 30, 5)) {
            val r = BrushPackage.read(bytes.copyOf(cut))
            assertFalse("обрезан до $cut: не применяется", r.ok)
            assertTrue("ничего частично: $cut", r.items.isEmpty() && r.textures.isEmpty())
        }
        val garbage = byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4) + ByteArray(200) { (it * 7).toByte() }
        assertFalse(BrushPackage.read(garbage).ok)
    }

    @Test fun brushWhoseTextureIsMissingIsSkippedNotDrawnWithoutIt() {
        val list = listOf(BrushPreset("user_full", "С текстурой", everything()), BrushPreset("user_plain", "Простая", BrushParams(size = 9f, presetId = "user_plain")))
        val r = BrushPackage.read(BrushPackage.export(list, mapOf(tip.id to tip)))   // узора в пакете нет
        assertTrue(r.ok)
        assertEquals(listOf("Простая"), r.items.map { it.title })
        assertEquals(1, r.badTextures)
        assertTrue("лишняя текстура не сохраняется", r.textures.isEmpty())
    }

    // ------------------------------------------------------------ подключение (по исходникам)

    private fun vm() = listOf(File("src/main/java/com/vibetoon/ui/MainViewModel.kt"), File("app/src/main/java/com/vibetoon/ui/MainViewModel.kt")).first { it.exists() }.readText()

    @Test fun importIsAllOrNothingAndBackupRestoreAppliesActiveBrushAtOnce() {
        val s = vm()
        val imp = s.substring(s.indexOf("fun importBrushesFrom("), s.indexOf("// ---- 0.3.0: конструктор кистей"))
        // ошибка разбора или превышение бюджета текстур - сообщение и выход ДО записи в настройки
        assertTrue(imp.indexOf("if (!r.ok)") < imp.indexOf("storeCustomBrushes(merged, tex)"))
        assertTrue(imp.indexOf("TextureError.BUDGET") < imp.indexOf("storeCustomBrushes(merged, tex)"))
        // 0.3.4: после восстановления копии активная кисть применяется сразу; собственная запись не перечитывается
        val pref = s.substring(s.indexOf("private fun onAppPrefChanged("))
        assertTrue(pref.contains("if (foreignActive || brushesChanged) restoreActiveBrush()"))
        assertTrue(pref.contains("it != ownActiveBrush") && pref.contains("it != ownActiveEraser"))
        assertTrue(s.contains("ownActiveBrush = json") && s.contains("ownActiveEraser = json"))
    }
}
