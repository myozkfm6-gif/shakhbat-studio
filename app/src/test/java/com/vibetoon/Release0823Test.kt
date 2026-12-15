package com.vibetoon

import com.vibetoon.domain.anim.PadAxis
import com.vibetoon.domain.anim.PadColors
import com.vibetoon.domain.anim.PadEase
import com.vibetoon.domain.anim.PadKey
import com.vibetoon.domain.anim.PadKeyEdit
import com.vibetoon.domain.anim.PadKeyRef
import com.vibetoon.domain.anim.PadOpen
import com.vibetoon.domain.anim.PadWin
import com.vibetoon.domain.anim.ParamFolder
import com.vibetoon.domain.anim.ParamPad
import com.vibetoon.domain.anim.ParamPadMath
import com.vibetoon.domain.paint.BrushBlend
import com.vibetoon.domain.paint.BrushExchange
import com.vibetoon.domain.paint.BrushExtras
import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.paint.BrushPreset
import com.vibetoon.domain.paint.BrushPresets
import com.vibetoon.domain.paint.BrushQr
import com.vibetoon.domain.paint.BrushStudio
import com.vibetoon.domain.paint.BrushTexture
import com.vibetoon.domain.paint.BrushType
import com.vibetoon.domain.paint.ColorPickerLayout
import com.vibetoon.domain.paint.PatternMode
import com.vibetoon.domain.paint.PressureOpacity
import com.vibetoon.domain.paint.SpeedThickness
import com.vibetoon.domain.paint.StudioDraft
import com.vibetoon.domain.project.MiniJson
import com.vibetoon.domain.project.ParamPadJson
import com.vibetoon.domain.ui.ColorWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.8.23: итоговая проверка перед публикацией. Узкие экраны и поворот (окно цвета, окно 2D-контроллера), QR всех
 * кистей (встроенные, изменённые, своя кисть со всеми параметрами и текстурами, совместимость), 2D-контроллеры
 * (веса по углам и диагонали, ключи на таймлайне, переходы, цвета, лимит окон, сохранение) и прежние оптимизации.
 */
class Release0823Test {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun kt(rel: String) = file("src/main/java/com/vibetoon/$rel").readText()

    // ------------------------------------------------------------------ окно цвета: телефон, портрет/альбом

    @Test fun colorWindowStaysInsideNarrowAndRotatedScreens() {
        assertEquals(ColorWindow.W, ColorWindow.width(1200f), 0f)
        for (aw in listOf(240f, 280f, 320f, 360f, 393f, 411f, 600f, 800f, 1280f)) for (ah in listOf(320f, 560f, 780f)) {
            val w = ColorWindow.width(aw)
            assertTrue("ширина $w в области $aw", w <= ColorWindow.W && w >= ColorWindow.MIN_W)
            if (aw >= ColorWindow.MIN_W + 2 * ColorWindow.MARGIN) assertTrue("окно $w не шире области $aw", w + 2 * ColorWindow.MARGIN <= aw + 0.01f)
            val f = ColorWindow.initial(aw, ah)
            assertTrue("x ${f.x} в $aw", f.x >= 0f && (aw < w || f.x + w <= aw + 0.01f))
            assertTrue(f.y >= 0f && f.y <= maxOf(0f, ah - ColorWindow.BAR))
        }
        // альбом -> портрет: окно у правого края в альбоме после поворота целиком в узкой области
        val land = ColorWindow.initial(1280f, 720f)
        val port = ColorWindow.clamp(land, 360f, 740f)
        assertTrue(port.x >= 0f && port.x + ColorWindow.width(360f) <= 360f)
        // круг окна по ширине: правая колонка не уже RIGHT_MIN_DP, круг не меньше 88 dp
        for (aw in listOf(240f, 320f, 360f, 1200f)) {
            val content = ColorWindow.width(aw) - 16f
            val wheel = ColorPickerLayout.windowWheelDp(content)
            assertTrue(wheel in 88f..ColorPickerLayout.WINDOW_WHEEL_DP)
            if (content >= 88f + 8f + ColorPickerLayout.RIGHT_MIN_DP) assertTrue(wheel + 8f + ColorPickerLayout.RIGHT_MIN_DP <= content + 0.01f)
        }
        assertEquals(ColorPickerLayout.WINDOW_WHEEL_DP, ColorPickerLayout.windowWheelDp(Float.NaN), 0f)
    }

    @Test fun narrowColorWindowDoesNotHideItselfOnEveryRelease() {
        // узкий экран: окно почти во всю ширину - отпускание шапки не прячет окно (только кнопка)
        val f = ColorWindow.release(ColorWindow.Frame(0f, 100f), 320f, 640f)
        assertFalse(f.hidden)
        assertTrue(ColorWindow.hide(f, 320f, 640f).hidden)
        // широкий экран - как в 0.8.22: у края прячется
        assertTrue(ColorWindow.release(ColorWindow.Frame(0f, 100f), 1200f, 800f).hidden)
        assertFalse(ColorWindow.release(ColorWindow.Frame(400f, 100f), 1200f, 800f).hidden)
    }

    // ------------------------------------------------------------------ окно 2D-контроллера на телефоне

    @Test fun padWindowFitsPhoneAndRefitsOnRotation() {
        assertEquals(1.3f, PadWin.fit(1.3f, 1280f), 1e-4f)
        assertEquals(1f, PadWin.fit(1f, 800f), 1e-4f)
        for (aw in listOf(300f, 320f, 360f, 411f)) {
            val s = PadWin.fit(1.3f, aw)
            assertTrue("масштаб $s в $aw", PadWin.BASE_W * s <= aw - 2 * PadWin.MARGIN + 0.01f || s == PadWin.MIN)
            assertTrue(s >= PadWin.MIN)
        }
        assertEquals(PadWin.MIN, PadWin.fit(1.3f, 120f), 1e-4f)
        assertEquals(1f, PadWin.fit(Float.NaN, Float.NaN), 1e-4f)
        // поворот: окно у правого края альбома -> в портрете целиком видно
        val (x, y) = PadWin.refit(1000f, 600f, 252f, 360f, 500f)
        assertTrue(x >= 0f && x + 252f <= 360f && y in 0f..460f)
        val (nx, ny) = PadWin.refit(Float.NaN, Float.NaN, 252f, 360f, 500f)
        assertTrue(nx.isFinite() && ny.isFinite())
        // лимит открытых контроллеров: телефон 2, планшет 3; поворот/смена лимита обрезает самые давние
        assertEquals(PadOpen.PHONE, PadOpen.limit(360)); assertEquals(PadOpen.TABLET, PadOpen.limit(800))
        val pads = (1..4).map { ParamPad.create(it, "P$it", -1) }
        var open = emptyList<Int>()
        for (id in 1..4) open = PadOpen.open(open, id, PadOpen.TABLET)
        assertEquals(listOf(2, 3, 4), open)
        assertEquals(listOf(3, 4), PadOpen.prune(open, pads, PadOpen.PHONE))
        val ui = kt("ui/ParamPadOverlay.kt")
        assertTrue(ui.contains("PadWin.fit(winScale, areaW)") && ui.contains("PadWin.refit("))
    }

    // ------------------------------------------------------------------ QR: все кисти без потерь

    private fun same(a: BrushParams, b: BrushParams, why: String) {
        val na = a.copy(presetId = "x", color = 0, ext = a.ext.copy(flatPressure = false))
        val nb = b.copy(presetId = "x", color = 0, ext = b.ext.copy(flatPressure = false))
        assertEquals(why, na, nb)
    }

    private fun qr(p: BrushPreset, tex: Map<String, BrushTexture> = emptyMap()): BrushExchange.BrushImport {
        val enc = BrushQr.encode(p, tex)
        assertNotNull("${p.title}: не помещается в QR", enc)
        val q = BrushQr.decode(enc!!.text, emptySet(), emptyMap())
        assertTrue("${p.title}: ${BrushQr.report(q)}", q.ok)
        assertTrue("${p.title}: потеряны текстуры ${q.missingTextures}", q.missingTextures.isEmpty())
        return q.result!!
    }

    @Test fun everyBuiltinBrushSurvivesQrAndDrawsTheSame() {
        val all = BrushPresets.all()
        for (id in listOf("outline", "dry_marker", "highlighter", "gouache", "watercolor", "charcoal", "chalk", "crosshatch", "hline", "vline", "marker", "pen", "pencil", "airbrush"))
            assertTrue("нет кисти $id", all.any { it.id == id })
        for (pr in all) {
            val got = qr(pr).items.single()
            same(pr.params, got.params, pr.title)
            // поведение, зависящее от кисти, а не только от чисел: общий «Нажим -> прозрачность», предел скорости
            assertEquals("${pr.title}: нажим -> прозрачность", PressureOpacity.strength(pr.params, 40, true), PressureOpacity.strength(got.params, 40, true), 0f)
            assertEquals("${pr.title}: предел скорости", SpeedThickness.maxFor(pr.params), SpeedThickness.maxFor(got.params))
            // текстуры встроенных кистей (кончик/узор) - на месте
            assertEquals(pr.title, pr.params.ext.tipId != null, got.params.ext.tipId != null)
            assertEquals(pr.title, pr.params.ext.patternId != null, got.params.ext.patternId != null)
        }
    }

    @Test fun editedBuiltinBrushesSurviveQr() {
        for (pr in BrushPresets.allBrushes()) {
            val e = pr.params.ext
            val edited = pr.copy(title = pr.title + " *", params = pr.params.copy(size = pr.params.size * 0.5f + 3f, opacity = 0.625f, spacing = 0.3125f,
                ext = e.copy(jitterSize = 0.25f, pressureGamma = 1.5f, grainShade = 0.375f, endLengthPx = 120f, endThickness = 0.25f)))
            val got = qr(edited).items.single()
            same(edited.params, got.params, edited.title)
        }
    }

    private fun tex(seed: Int, side: Int) = BrushTexture(side, side, ByteArray(side * side) { ((it * 37 + seed * 101) and 0xFF).toByte() })

    @Test fun customBrushWithEveryParameterAndTexturesSurvivesQrAndFile() {
        val tip = tex(1, 16); val pattern = tex(2, 16)
        val p = BrushParams(size = 37.5f, spacing = 0.375f, minSizePercent = 0.25f, flow = 0.625f, opacity = 0.75f, hardness = 0.5f,
            presetId = "user_full", ext = BrushExtras(
                startThickness = 0.25f, endThickness = 0.5f, startOpacity = 0.125f, endOpacity = 0.375f, startLengthPx = 300f, endLengthPx = 150f,
                forcedTaper = true, blur = 0.25f, tipId = tip.id, tipStrength = 0.5f, initialAngleDeg = 45f, rotationFollow = 0.75f,
                shapeSmoothing = 0.5f, jitterVertical = 1.5f, jitterVerticalLimit = true, jitterSize = 0.25f, jitterOpacity = 0.5f,
                jitterSpacing = 0.125f, jitterAngle = 0.625f, jitterHue = 0.0625f, jitterSaturation = 0.25f, jitterBrightness = 0.375f,
                type = BrushType.DUAL, patternId = pattern.id, patternMode = PatternMode.DAB, patternStrength = 0.75f, patternLower = 0.25f,
                patternScale = 3.5f, patternAngleDeg = -30f, patternOffsetX = 12f, patternOffsetY = -40f, patternSmoothing = 0.25f,
                speedSize = 300, speedOpacity = 40, speedBlur = 0.5f, pressureOpacity = 0.75f, pressureBlur = 0.25f, pressureGamma = 2.5f,
                pressureGrain = 0.625f, grainShade = 0.375f, minSizePx = 3f, maxSizePx = 900f, blend = BrushBlend.SCREEN, flatPressure = true))
        val preset = BrushPreset("user_full", "Полная", p)
        val texs = mapOf(tip.id to tip, pattern.id to pattern)
        val r = qr(preset, texs)
        val got = r.items.single()
        assertEquals(p.copy(presetId = "x"), got.params.copy(presetId = "x"))
        assertTrue(got.params.ext.flatPressure)
        assertTrue(r.textures.containsKey(tip.id) && r.textures.containsKey(pattern.id))
        // файл кистей - то же самое
        val f = BrushExchange.decodeFull(BrushExchange.encode(listOf(preset), texs))
        assertEquals(p.copy(presetId = "x"), f.items.single().params.copy(presetId = "x"))
    }

    @Test fun markerCopyKeepsMarkerBehaviour() {
        val marker = BrushPresets.all().first { it.id == "marker" }.params
        assertTrue(PressureOpacity.exempt(marker))
        // своя кисть из маркера, черновик «Студии кистей», файл - копия не получает общий нажим -> прозрачность
        val own = BrushExchange.fromCurrent(marker, "Мой маркер", emptySet())
        assertTrue(PressureOpacity.exempt(own.params))
        assertTrue(PressureOpacity.exempt(StudioDraft.initial(marker, emptyList()).draft.params))
        val file = BrushExchange.decodeFull(BrushExchange.encode(listOf(BrushPresets.all().first { it.id == "marker" })))
        assertTrue(PressureOpacity.exempt(file.items.single().params))
        // «Сбросить кисть» не снимает флаг; флаг не меняет штрих (путь без расширенных параметров)
        assertTrue(BrushStudio.reset(own.params).ext.flatPressure)
        assertTrue(BrushStudio.resetAll(own.params).ext.flatPressure)
        assertTrue(BrushExtras.isPlain(BrushExtras.FLAT) && BrushExtras.isPlain(BrushExtras.DEFAULT))
        assertFalse(BrushExtras.isPlain(BrushExtras(jitterSize = 0.1f)))
        // другие кисти флаг не получают
        val pen = BrushPresets.all().first { it.id == "pen" }.params
        assertFalse(PressureOpacity.carry(pen).ext.flatPressure)
        assertFalse(PressureOpacity.exempt(BrushExchange.fromCurrent(pen, "Перо", emptySet()).params))
    }

    @Test fun qrCompatibilityWithOlderAndNewerVersions() {
        // QR старой версии (без флага, без новых полей) читается: значения по умолчанию
        val old = BrushQr.pack("""{"f":"vtqr","v":1,"t":"Старая","p":{"size":30,"ext":{"jitterSize":0.25}}}""")
        val q = BrushQr.decode(old, emptySet(), emptyMap())
        assertTrue(q.ok)
        val e = q.result!!.items.single().params.ext
        assertEquals(0.25f, e.jitterSize, 0f); assertFalse(e.flatPressure)
        // неизвестный ключ из будущей версии не ломает импорт
        val future = BrushQr.pack("""{"f":"vtqr","v":1,"t":"Новая","p":{"size":30,"ext":{"someFutureKey":3,"grainShade":0.5}}}""")
        assertTrue(BrushQr.decode(future, emptySet(), emptyMap()).ok)
        // QR следующего формата - понятное сообщение, а не порча
        val newer = BrushQr.pack("""{"f":"vtqr","v":2,"t":"X","p":{}}""")
        assertEquals(BrushQr.QrError.NEWER_VERSION, BrushQr.decode(newer, emptySet(), emptyMap()).error)
        // повреждённый флаг - кисть не применяется частично
        val bad = BrushQr.pack("""{"f":"vtqr","v":1,"t":"X","p":{"ext":{"flatPressure":"yes"}}}""")
        assertFalse(BrushQr.decode(bad, emptySet(), emptyMap()).ok)
    }

    // ------------------------------------------------------------------ 2D-контроллеры: веса, ключи, сохранение

    @Test fun padWeightsAreStableForEveryKeyLayout() {
        val rnd = java.util.Random(823)
        val w = FloatArray(ParamPad.MAX_NODES)
        for (nx in 1..4) for (ny in 1..4) repeat(60) {
            val keyed = BooleanArray(ParamPad.MAX_NODES) { i -> i < nx * ny && rnd.nextInt(3) == 0 }
            val any = (0 until nx * ny).any { keyed[it] }
            for (uv in listOf(0f to 0f, 1f to 1f, 0.5f to 0.5f, 1f to 0f, rnd.nextFloat() to rnd.nextFloat(), Float.NaN to 2f, -1f to 0.3f)) {
                val ok = ParamPadMath.weights(nx, ny, keyed, uv.first, uv.second, w)
                assertEquals(any, ok)
                if (!ok) continue
                var s = 0f
                for (i in 0 until nx * ny) {
                    assertTrue("NaN вес", !w[i].isNaN())
                    assertTrue("вес ${w[i]} < -1", w[i] >= -1f - 1e-4f)
                    if (!keyed[i]) assertEquals("вес у узла без ключа", 0f, w[i], 1e-6f)
                    s += w[i]
                }
                assertEquals("сумма весов", 1f, s, 1e-4f)
            }
        }
        // диагональ у креста ключей (центр, вверх, вправо): угол «вверх+вправо» - полный сдвиг по обеим осям
        val keyed = BooleanArray(9); keyed[4] = true; keyed[7] = true; keyed[5] = true
        assertTrue(ParamPadMath.weights(3, 3, keyed, 1f, 1f, w))
        assertEquals(1f, w[7], 1e-5f); assertEquals(1f, w[5], 1e-5f); assertEquals(-1f, w[4], 1e-5f)
    }

    @Test fun padTimelineKeysEditCorrectly() {
        var a = PadAxis("X", 2, value = 0.5f)
        a = a.withKey(0, 0f).withKey(10, 1f).withKey(20, 0.5f)
        val pad = ParamPad(1, "Глаз", emptyList(), a, PadAxis("Y", 2, value = 0.5f).withKey(10, 0.25f), color = PadColors.BLUE)
        val pads = listOf(pad, ParamPad.create(2, "Рот", -1))
        // перенос: зажат в 0..maxFrame, ключ на занятом кадре заменяется, выделение едет за ключами
        val sel = setOf(PadKeyRef(1, 0, 10), PadKeyRef(1, 1, 10))
        val (moved, sel2) = PadKeyEdit.move(pads, sel, 10, 24)!!
        assertEquals(listOf(0, 20), moved[0].x.keys.map { it.frame })
        assertEquals(1f, moved[0].x.keyAt(20)!!.value, 0f)
        assertEquals(setOf(PadKeyRef(1, 0, 20), PadKeyRef(1, 1, 20)), sel2)
        val (m2, _) = PadKeyEdit.move(pads, setOf(PadKeyRef(1, 0, 20)), 100, 24)!!
        assertEquals(24, m2[0].x.keys.last().frame)
        assertEquals(null, PadKeyEdit.move(pads, setOf(PadKeyRef(1, 0, 0)), -5, 24))
        // интерполяция: монотонно, в 0..1, Hold держит значение
        for (f in 0..200) { val v = ParamPadMath.keyValue(a.keys, f / 10f); assertTrue(v in 0f..1f) }
        val held = PadKeyEdit.setEase(pads, setOf(PadKeyRef(1, 0, 0)), PadEase.HOLD)
        assertEquals(0f, held[0].x.valueAt(9.5f), 0f)
        assertEquals(PadEase.HOLD, PadKeyEdit.commonEase(held, setOf(PadKeyRef(1, 0, 0))))
        assertEquals(-1, PadKeyEdit.commonEase(held, setOf(PadKeyRef(1, 0, 0), PadKeyRef(1, 0, 10))))
        // удаление последнего ключа оси - значение на плейхеде остаётся
        val only = listOf(ParamPad(3, "S", emptyList(), PadAxis("X", 2).withKey(5, 0.75f), PadAxis("Y", 0)))
        val del = PadKeyEdit.delete(only, setOf(PadKeyRef(3, 0, 5)), 5)
        assertTrue(del[0].x.keys.isEmpty()); assertEquals(0.75f, del[0].x.value, 0f)
        assertTrue(PadKeyEdit.delete(only, emptySet(), 5) === only)
        // цвета меток: свой цвет, у старых - из палитры, прозрачных не бывает
        assertEquals(PadColors.BLUE, PadColors.of(pad))
        assertTrue(PadColors.of(pads[1]) in PadColors.PALETTE.toList())
        assertEquals(0xFF123456.toInt(), PadColors.clean(0x00123456))
    }

    @Test fun padsFoldersKeysAndCurvesSurviveProjectSave() {
        val curve = listOf(0.25f, 0.1f, 0.75f, 0.9f)
        val x = PadAxis("Рот", 4, listOf("A", "", "O"), 0.5f, listOf(PadKey(0, 0f, PadEase.LINEAR), PadKey(12, 1f, PadEase.CUSTOM, curve), PadKey(24, 0.5f)))
        val pads = listOf(ParamPad(7, "Гласные", emptyList(), x, PadAxis("Y", 0), linked = false, color = PadColors.PURPLE, folder = 2))
        val back = ParamPadJson.fromJson(MiniJson.parse(MiniJson.stringify(ParamPadJson.toJson(pads))))
        assertEquals(1, back.size)
        val b = back[0]
        assertEquals("Гласные", b.name); assertEquals(PadColors.PURPLE, b.color); assertEquals(2, b.folder); assertFalse(b.linked)
        assertEquals(x.keys.map { it.frame to it.ease }, b.x.keys.map { it.frame to it.ease })
        assertEquals(curve, b.x.keys[1].curve)
        val folders = listOf(ParamFolder(2, "Рот", PadColors.PURPLE))
        assertEquals(folders, ParamPadJson.foldersFromJson(MiniJson.parse(MiniJson.stringify(ParamPadJson.foldersToJson(folders)))))
    }

    // ------------------------------------------------------------------ версия и прежние оптимизации

    @Test fun versionAndEarlierOptimizationsAreKept() {
        val g = file("build.gradle.kts").readText()
        assertTrue(Regex("versionCode\\s*=\\s*(\\d+)").find(g)!!.groupValues[1].toInt() >= 103)
        assertTrue(Regex("versionName\\s*=\\s*\"0\\.8\\.(\\d+)\"").find(g)!!.groupValues[1].toInt() >= 23)
        val vm = kt("ui/MainViewModel.kt")
        assertEquals(5, Regex("GrainGl\\.mode\\(").findAll(vm).count())
        assertTrue(kt("domain/paint/BrushMath.kt").contains("private val plain = BrushExtras.isPlain(ext)"))
        assertTrue(kt("ui/ColorWindowOverlay.kt").contains("ColorWindow.width(areaW)"))
        assertTrue(kt("ui/inspector/ColorPicker.kt").contains("ColorPickerLayout.windowWheelDp("))
    }
}
