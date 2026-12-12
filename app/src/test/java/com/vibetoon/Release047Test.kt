package com.vibetoon

import com.vibetoon.domain.project.MediaItem
import com.vibetoon.domain.raster.AreaDownscale
import com.vibetoon.domain.project.MediaKind
import com.vibetoon.domain.raster.FreeSelectionTransform
import com.vibetoon.domain.raster.IRect
import com.vibetoon.domain.raster.InPlaceSelectionTransform
import com.vibetoon.domain.raster.RasterSampler
import com.vibetoon.domain.raster.SelectionMirror
import com.vibetoon.domain.raster.SelectionWarp
import com.vibetoon.domain.raster.TransformBox
import com.vibetoon.domain.tutorial.CoachMenuTargets
import com.vibetoon.domain.ui.CleanLayersSpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.4.7: качество трансформации PNG/JPEG (уменьшение, поворот, наклон без «мыла» и «лесенок», прозрачный край PNG
 * без каймы, анизотропная выборка слоёв на GPU) и вставка картинки/референса в режиме рисования поверх чистого холста.
 */
class Release047Test {
    private fun root(): File = listOf(File("src/main/java/com/vibetoon"), File("app/src/main/java/com/vibetoon")).first { it.isDirectory }
    private fun kt(path: String) = File(root(), path).readText()
    private fun cpp(path: String): String = listOf(File("src/main/cpp/$path"), File("app/src/main/cpp/$path")).first { it.isFile }.readText()
    private fun repo(path: String): File = listOf(File("../$path"), File(path)).first { it.exists() }
    private fun pairs(vararg names: String): Map<String, String> {
        val out = HashMap<String, String>()
        for (n in names) for (l in repo("tools/i18n/$n").readLines()) if ('|' in l) out.putIfAbsent(l.substringBefore('|'), l.substringAfter('|'))
        return out
    }

    private val media = MediaItem(100001, MediaKind.IMAGE, "photo", "assets/photo.png", 32, 32, 0f, 0f, 32f, 32f)
    private val W = 32
    private val H = 32

    /** Полосы: каждая 4-я строка чёрная, остальные белые (непрозрачные) в квадрате 16x16 у левого верхнего угла. */
    private fun stripes(): ByteArray = ByteArray(W * H * 4).also { px ->
        for (y in 0 until 16) for (x in 0 until 16) {
            val k = (y * W + x) * 4
            val v = if (y % 4 == 0) 0 else 255
            px[k] = v.toByte(); px[k + 1] = v.toByte(); px[k + 2] = v.toByte(); px[k + 3] = 255.toByte()
        }
    }
    private fun square16(): ByteArray = ByteArray(W * H) { i -> if (i % W < 16 && i / W < 16) 1 else 0 }
    private fun u(b: Byte) = b.toInt() and 255

    @Test fun shrinkingFrameAveragesInsteadOfSkippingRows() {
        // рамка «Трансформ» сжимает 16x16 в 4x4: каждая выходная строка должна учесть и чёрную строку (75 % белого = ~191),
        // а не пропустить её (раньше одна билинейная выборка давала чистый белый - тонкие линии пропадали, «лесенки»)
        val box = TransformBox.Box(IRect(0, 0, 16, 16),
            listOf(TransformBox.P(20.0, 20.0), TransformBox.P(24.0, 20.0), TransformBox.P(24.0, 24.0), TransformBox.P(20.0, 24.0)), TransformBox.P(22.0, 22.0))
        assertTrue(TransformBox.valid(box))
        val ch = SelectionWarp.prepare(media, stripes(), 0, W, H, square16(), box, Long.MAX_VALUE)!!
        for (y in 20 until 24) for (x in 20 until 24) {
            val v = u(ch.after.rgba[(y * W + x) * 4])
            assertTrue("($x,$y) = $v", v in 180..200)
            assertEquals(255, u(ch.after.rgba[(y * W + x) * 4 + 3]))
        }
        // то же в слое с ключами/PSD (InPlace) - бит в бит
        val p = InPlaceSelectionTransform.apply(stripes(), 0, W, H, square16(), InPlaceSelectionTransform.Op.Warp(box), clip = false).patch!!
        assertArrayEquals(ch.after.rgba, InPlaceSelectionTransform.applyTo(stripes(), 0, W, p))
    }

    @Test fun twoFingerShrinkAndEnlargeAreFilteredNotNearest() {
        // жест уменьшает в 4 раза: раньше ближайший пиксель - чистый белый (линии пропадали)
        val g = FreeSelectionTransform.Gesture(FreeSelectionTransform.Point(0f, 0f), FreeSelectionTransform.Point(16f, 0f),
            FreeSelectionTransform.Point(20f, 20f), FreeSelectionTransform.Point(24f, 20f))
        val ch = FreeSelectionTransform.prepare(media, stripes(), 0, W, H, square16(), g, Long.MAX_VALUE)!!
        val v = u(ch.after.rgba[(21 * W + 21) * 4])
        assertTrue("сжатие: $v", v in 180..200)
        val p = InPlaceSelectionTransform.apply(stripes(), 0, W, H, square16(), InPlaceSelectionTransform.Op.Gesture(g), clip = false).patch!!
        assertArrayEquals(ch.after.rgba, InPlaceSelectionTransform.applyTo(stripes(), 0, W, p))
        // увеличение в 2 раза перехода 0 -> 200: появляются промежуточные тона (раньше - только 0 и 200, «кубики»)
        val px = ByteArray(W * H * 4); val mask = ByteArray(W * H)
        for (y in 4 until 8) for (x in 4 until 8) {
            val k = (y * W + x) * 4; val c = if (x < 6) 0 else 200
            px[k] = c.toByte(); px[k + 3] = 255.toByte(); mask[y * W + x] = 1
        }
        val up = FreeSelectionTransform.Gesture(FreeSelectionTransform.Point(4f, 4f), FreeSelectionTransform.Point(8f, 4f),
            FreeSelectionTransform.Point(10f, 10f), FreeSelectionTransform.Point(18f, 10f))
        val big = FreeSelectionTransform.prepare(media, px, 0, W, H, mask, up, Long.MAX_VALUE)!!
        val row = (10 until 18).map { x -> u(big.after.rgba[(13 * W + x) * 4]) }
        assertTrue("плавный переход: $row", row.distinct().size >= 4)
        assertTrue(row.first() == 0 && row.last() == 200)
        assertEquals(64, (0 until W * H).count { big.selection[it].toInt() != 0 })   // форма выделения - 8x8, как раньше
    }

    @Test fun transparentPngEdgeHasNoDarkFringe() {
        // красный непрозрачный квадрат в прозрачном PNG (premultiplied 0,0,0,0 вокруг): при уменьшении край
        // полупрозрачный, но остаётся чисто красным (r == a, g = b = 0) - без тёмной/серой каймы
        val px = ByteArray(W * H * 4); val mask = square16()
        for (y in 4 until 12) for (x in 5 until 11) { val k = (y * W + x) * 4; px[k] = 255.toByte(); px[k + 3] = 255.toByte() }
        val box = TransformBox.Box(IRect(0, 0, 16, 16),
            listOf(TransformBox.P(16.0, 16.0), TransformBox.P(21.0, 16.0), TransformBox.P(21.0, 21.0), TransformBox.P(16.0, 21.0)), TransformBox.P(18.5, 18.5))
        val ch = SelectionWarp.prepare(media, px, 0, W, H, mask, box, Long.MAX_VALUE)!!
        var partial = 0
        for (y in 16 until 21) for (x in 16 until 21) {
            val k = (y * W + x) * 4
            val r = u(ch.after.rgba[k]); val a = u(ch.after.rgba[k + 3])
            assertEquals(0, u(ch.after.rgba[k + 1])); assertEquals(0, u(ch.after.rgba[k + 2]))
            assertTrue("($x,$y) r=$r a=$a", kotlin.math.abs(r - a) <= 1)
            if (a in 1..254) partial++
        }
        assertTrue("край сглажен", partial > 0)
    }

    @Test fun halfAndDoubleScaleButtonsAreSmooth() {
        val m = MediaItem(100001, MediaKind.IMAGE, "ink", "assets/ink.png", 8, 8, 0f, 0f, 8f, 8f)
        val px = ByteArray(8 * 8 * 4); val mask = ByteArray(64)
        val vals = intArrayOf(0, 100, 100, 200)
        for (y in 2..3) for (x in 2..3) { val i = y * 8 + x; mask[i] = 1; px[i * 4] = vals[(y - 2) * 2 + (x - 2)].toByte(); px[i * 4 + 3] = 255.toByte() }
        val half = SelectionMirror.prepare(m, px, 0, 8, 8, mask, SelectionMirror.Operation.SCALE_HALF, Long.MAX_VALUE)!!
        val at = (0 until 64).first { half.selection[it].toInt() != 0 }
        assertEquals("½ - среднее 2x2", 100, u(half.after.rgba[at * 4]))
        val p = InPlaceSelectionTransform.apply(px, 0, 8, 8, mask, InPlaceSelectionTransform.Op.Mirror(SelectionMirror.Operation.SCALE_HALF), clip = false).patch!!
        assertArrayEquals(half.after.rgba, InPlaceSelectionTransform.applyTo(px, 0, 8, p))
        val dbl = SelectionMirror.prepare(m, px, 0, 8, 8, mask, SelectionMirror.Operation.SCALE_DOUBLE, Long.MAX_VALUE)!!
        assertEquals(16, (0 until 64).count { dbl.selection[it].toInt() != 0 })
        assertTrue("2× - промежуточные тона", (0 until 64).filter { dbl.selection[it].toInt() != 0 }.map { u(dbl.after.rgba[it * 4]) }.distinct().size > 3)
    }

    @Test fun samplerTapsAreBoundedAndIdentityIsExact() {
        assertEquals(1, RasterSampler.taps(0.5)); assertEquals(1, RasterSampler.taps(1.0))
        assertEquals(2, RasterSampler.taps(2.0)); assertEquals(4, RasterSampler.taps(3.2))
        assertEquals(RasterSampler.MAX_TAPS, RasterSampler.taps(100.0)); assertEquals(1, RasterSampler.taps(Double.NaN))
        // тождественная рамка не меняет ни одного байта (повторное «Применить» без изменений не портит картинку)
        val px = stripes()
        val same = SelectionWarp.prepare(media, px, 0, W, H, square16(), TransformBox.initial(IRect(0, 0, 16, 16)), Long.MAX_VALUE)!!
        assertArrayEquals(px, same.after.rgba)
    }

    @Test fun gpuLayersUseAnisotropicFilteringAndSharperMip() {
        val r = cpp("render/Renderer.cpp"); val h = cpp("render/Renderer.h"); val paint = cpp("render/Paint.cpp")
        val policy = cpp("render/SamplingPolicy.h")
        // каждая mip-текстура слоя получает анизотропию
        val mips = Regex("""GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR\);\n\s*applyAnisotropy\(\);""").findAll(r).count()
        assertEquals(Regex("""GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR\);""").findAll(r).count(), mips)
        assertTrue(mips >= 3)
        assertTrue(r.contains("GL_EXT_texture_filter_anisotropic") && r.contains("sampling::anisotropyLevel(has, drvMax)"))
        assertTrue(h.contains("void applyAnisotropy() const") && h.contains("0x84FE"))
        // шейдерный запасной путь - в обоих шейдерах слоёв
        assertEquals(2, Regex("""vec4 sampleLayer\(vec2 uv, float bias\)""").findAll(r).count())
        assertTrue(r.contains("outColor = sampleLayer(uv, uLodBias) * uOpacity;") && r.contains("vec4 s = sampleLayer(uv, uLodBias) * uOpacity;"))
        assertEquals(2, Regex("""sampling::layerLodBias\(exportMode_\)""").findAll(r).count())
        // запекание штриха 1:1 - одна выборка
        assertEquals(2, Regex("""glUniform1i\(uTexAniso_, 1\);""").findAll(paint).count())
        assertTrue(policy.contains("kMaxAnisotropy = 8.f") && policy.contains("exportMode ? -0.5f : -0.25f"))
        val ci = repo(".github/workflows/android-build.yml").readText()
        assertTrue(ci.contains("SamplingPolicyTest.cpp") && ci.contains("for t in SamplingPolicyTest TextureBudgetPolicyTest"))
    }

    @Test fun cleanCanvasInsertsImageAsLayerOrReferenceBelow() {
        assertEquals(CleanLayersSpec.Add.DRAWING, CleanLayersSpec.ADD.first())
        assertTrue(CleanLayersSpec.Add.IMAGE in CleanLayersSpec.ADD && CleanLayersSpec.Add.REFERENCE in CleanLayersSpec.ADD)
        assertEquals(CleanLayersSpec.ImagePlacement(below = false, opacity = 1f), CleanLayersSpec.placement(CleanLayersSpec.Add.IMAGE))
        val ref = CleanLayersSpec.placement(CleanLayersSpec.Add.REFERENCE)!!
        assertTrue(ref.below && ref.opacity == 0.5f)
        assertEquals(null, CleanLayersSpec.placement(CleanLayersSpec.Add.DRAWING))
        assertArrayEquals(arrayOf("image/png", "image/jpeg"), CleanLayersSpec.IMAGE_TYPES)
        assertTrue(CleanLayersSpec.isImage(CleanLayersSpec.Add.REFERENCE) && !CleanLayersSpec.isImage(CleanLayersSpec.Add.VECTOR))
        // панель: выбор файла и вставка новым слоем; урок подсвечивает ⋮ и сам открывает панель
        val panel = kt("ui/shell/CleanLayersPanel.kt")
        assertTrue(panel.contains("pickImage.launch(CleanLayersSpec.IMAGE_TYPES)"))
        assertTrue(panel.contains("vm.insertImageLayer(uri, pendingNear, place.below, place.opacity)"))
        assertTrue(panel.contains("coachTarget(\"clean:layersmore\")"))
        assertEquals(CoachMenuTargets.CleanPanel.LAYERS, CoachMenuTargets.cleanPanelFor(listOf("clean:layers", "clean:layersmore")))
        assertTrue("clean:layersmore" in CoachMenuTargets.CLEAN_DRAW)
    }

    @Test fun insertIsOneUndoStepAndOpensTransform() {
        val vm = kt("ui/MainViewModel.kt")
        val f = vm.substring(vm.indexOf("fun insertImageLayer("), vm.indexOf("private fun placeNear("))
        // новый слой (не вставка в рисунок), одна запись Undo: слой, место и прозрачность после одного checkpoint
        assertFalse(f.contains("insertImageIntoDrawing"))
        assertTrue(f.contains("importMediaBlocking(pid, id, MediaKind.IMAGE, uri)"))
        val cp = f.indexOf("checkpoint(\"add\", force = true)")
        assertTrue(cp > 0 && cp < f.indexOf("placeNear(item.id, near, below)") && cp < f.indexOf("setProps(") && f.indexOf("checkpoint(") == f.lastIndexOf("checkpoint("))
        assertTrue(f.contains("pendingEntryBegin()") && f.contains("pendingEntryEnd()"))
        assertTrue(f.contains("_placeImage.value = item.id"))
        assertTrue(vm.contains("StackOrder.place(layers, stackOrder, id, near, above = false)"))
        val shell = kt("ui/shell/EditorShell.kt")
        assertTrue(shell.contains("if (placeImage != null) { if (drawOn) tool = ToolId.TRANSFORM.name; vm.consumePlaceImage() }"))
    }

    @Test fun newStringsAreTranslatedAndLessonExplainsInsert() {
        val en = pairs("pairs.py", "pairs2.py")
        val zh = pairs("pairs_zh.py")
        val ru = listOf(CleanLayersSpec.addTitle(CleanLayersSpec.Add.IMAGE), CleanLayersSpec.addTitle(CleanLayersSpec.Add.REFERENCE),
            CleanLayersSpec.addHint(CleanLayersSpec.Add.IMAGE), CleanLayersSpec.addHint(CleanLayersSpec.Add.REFERENCE),
            "Референс «{}» под слоем: разместите рамкой «Трансформ», рисуйте на слое выше",
            "Картинка «{}» вписана в холст: разместите её рамкой «Трансформ»", "Картинка и референс", "панель «Слои» на чистом холсте, меню ⋮")
        for (s in ru) {
            val e = en[s]
            assertNotNull("EN: $s", e)
            assertFalse("EN без кириллицы: $e", e!!.any { it in 'а'..'я' || it in 'А'..'Я' })
            val z = zh[e]
            assertNotNull("zh: $e", z)
            assertTrue("zh иероглифы: $z", z!!.any { it.code in 0x4E00..0x9FFF })
        }
        val tut = kt("ui/projects/TutorialsScreen.kt")
        val step = tut.substring(tut.indexOf("TutorialStep(\"Картинка и референс\""), tut.indexOf("TutorialStep(\"Наложение, Alpha Lock и Clip\""))
        for (label in listOf("Картинка (PNG/JPEG)", "Референс под слоем", "Трансформ", "Отменить")) assertTrue(label, step.contains("UiButton(") && step.contains("\"$label\""))
        assertTrue(step.contains("coach = \"clean:layersmore\""))
        // шаг стоит в уроке «Рисование» (раздел о чистом холсте)
        assertTrue(tut.indexOf("TutorialStep(\"Картинка и референс\"") in tut.indexOf("\"Рисование\", \"Кисть, ластик")..tut.indexOf("\"Сброс и что дальше\""))
    }

    @Test fun importDownscaleAveragesAreaWithoutRippleOrFringe() {
        // однопиксельные полосы (текст и линии скриншота): 300 -> 200 px. Билинейный createScaledBitmap давал бы чистые
        // 0 и 255 (рябь); усреднение по площади - каждая колонка между 1/3 и 2/3
        val sw = 300; val sh = 4
        val stripes = IntArray(sw * sh) { if ((it % sw) % 2 == 0) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        val small = AreaDownscale.resample(stripes, sw, sh, 200, 2)
        assertEquals(400, small.size)
        for (c in small) { val v = c and 0xFF; assertTrue("column $v", v in 80..175); assertEquals(0xFF, c ushr 24) }
        // ровно вдвое - ровно середина
        val half = AreaDownscale.resample(stripes, sw, sh, 150, 2)
        for (c in half) assertTrue((c and 0xFF) in 127..128)
        // прозрачный край PNG: красный рядом с прозрачным (чёрным) - цвет остаётся красным, прозрачность 50 %
        val edge = intArrayOf(0xFFFF0000.toInt(), 0x00000000, 0xFFFF0000.toInt(), 0x00000000)
        val e = AreaDownscale.resample(edge, 2, 2, 1, 1)[0]
        assertEquals(0xFF, (e shr 16) and 0xFF); assertEquals(0, (e shr 8) and 0xFF); assertTrue((e ushr 24) in 127..128)
        // тот же размер - без изменений; ровный цвет остаётся ровным
        val same = AreaDownscale.resample(stripes, sw, sh, sw, sh)
        assertArrayEquals(stripes, same)
        val flat = AreaDownscale.resample(IntArray(97 * 61) { 0xFF336699.toInt() }, 97, 61, 40, 23)
        assertTrue(flat.all { it == 0xFF336699.toInt() })
        // доли каждой оси дают 1 и покрывают исходник без пропусков
        val ax = AreaDownscale.axis(4093, 2048)
        for (o in 0 until 2048) assertEquals(1f, ax.weights[o].sum(), 1e-4f)
        assertEquals(0, ax.start[0]); assertEquals(4093, ax.start[2047] + ax.count[2047])
        // построчно: исходная строка читается не больше двух раз (соседние выходные строки делят граничную)
        val reads = IntArray(sh)
        AreaDownscale.resample(sw, sh, 200, 3, { y, buf -> reads[y]++; System.arraycopy(stripes, y * sw, buf, 0, sw) }, { _, _ -> })
        assertTrue(reads.all { it in 1..2 })
        // импорт идёт через этот путь (и при обычном уменьшении до 2048, и при Resolution Limit)
        val imp = kt("data/MediaImporter.kt")
        assertEquals(2, Regex("areaScaled\\(bmp, ").findAll(imp).count())
        assertTrue(imp.contains("AreaDownscale.resample(sw, bmp.height, w, h,"))
    }
}
