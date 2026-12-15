package com.vibetoon

import com.vibetoon.domain.anim.ContourStyle
import com.vibetoon.domain.anim.Effect
import com.vibetoon.domain.anim.EffectMath
import com.vibetoon.domain.anim.EffectRecordCache
import com.vibetoon.domain.anim.TimelineAutoLength
import com.vibetoon.domain.model.LeafNode
import com.vibetoon.domain.project.Clip
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import com.vibetoon.domain.raster.FillReference
import com.vibetoon.domain.raster.RasterMath
import com.vibetoon.domain.render.SceneBuilder
import com.vibetoon.domain.render.ScenePack
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.7.3 (финальный проход цикла): «Контурный градиент» - сторона (внутри / снаружи / оба), свои цвета (до 5) волной
 * или по очереди; заливка по контуру другого слоя («Слой контура»); плашки слоёв при смене длины проекта не остаются
 * прежней длины; запись эффекта 18 чисел; регрессии 0.7.2 (окно «Кисти», бейдж угла), версия и документы.
 */
class Release073Test {

    private fun src(path: String) = File("src/main/java/com/vibetoon/$path").readText()
    private fun cpp(path: String) = File("src/main/cpp/$path").readText()
    private fun body(s: String, head: String): String {
        val i = s.indexOf(head)
        assertTrue("нет: $head", i >= 0)
        var depth = 0; var j = s.indexOf('{', i)
        while (j < s.length) { if (s[j] == '{') depth++ else if (s[j] == '}') { depth--; if (depth == 0) return s.substring(i, j + 1) }; j++ }
        return s.substring(i)
    }

    private fun contour(): Effect = EffectMath.create(EffectMath.CONTOUR_GRADIENT)!!

    // ---------------------------------------------------------------- 1. «Контурный градиент»: данные и запись шейдера

    @Test fun contourRecordCarriesSideFlowAndCustomColorsExactly() {
        var e = contour()
        assertTrue("старый эффект - без расширения", e.x.isEmpty())
        assertEquals(ContourStyle.SIDE_INSIDE, ContourStyle.side(e))
        assertEquals(ContourStyle.FLOW_WAVE, ContourStyle.flow(e))
        e = e.copy(p = e.p.toMutableList().also { it[4] = ContourStyle.PALETTE_CUSTOM.toFloat() })
        e = ContourStyle.withSide(ContourStyle.ensureColors(e), ContourStyle.SIDE_OUTSIDE)
        e = ContourStyle.setColor(e, 1, 0x12ABEF)
        e = ContourStyle.withFlow(e, ContourStyle.FLOW_SEQUENCE)
        assertEquals(listOf(0xFF5252, 0x12ABEF, 0x18FFFF), ContourStyle.colors(e))
        val r = EffectMath.records(listOf(e), 2f).single()
        assertEquals(EffectMath.RECORD, r.size)
        assertEquals(18, EffectMath.RECORD)
        assertEquals(ScenePack.FX_STRIDE, EffectMath.RECORD)
        assertEquals(EffectMath.CONTOUR_GRADIENT.toFloat(), r[0], 0f)
        assertEquals("палитра «Свои цвета»", 5f, r[5], 0f)
        assertEquals("сторона", 1f, r[10], 0f)
        assertEquals("течение", 1f, r[11], 0f)
        assertEquals("число цветов", 3f, r[12], 0f)
        // 24 бита цвета во float - точно (шейдер раскладывает побитово)
        assertEquals(0x12ABEF, ContourStyle.unpack(r[14]))
        assertEquals(0x12ABEF.toFloat(), r[14], 0f)
        assertEquals(0xFFFFFF, ContourStyle.unpack(ContourStyle.pack(0xFFFFFF)))
        assertEquals("неиспользуемые слоты - ноль", 0f, r[16], 0f)
        // copy(p = ...) (ключи, ретайм, «Скорость клипа») расширение сохраняет
        assertEquals(e.x, e.copy(p = e.p.map { it * 2f }).x)
    }

    @Test fun otherEffectsKeepTheirLayoutWithZeroExtras() {
        for (d in EffectMath.DEFS) {
            val r = EffectMath.records(listOf(EffectMath.create(d.type)!!), 1f).singleOrNull() ?: continue
            assertEquals(EffectMath.RECORD, r.size)
            for (i in 10 until 18) assertEquals("${d.title}: x$i", 0f, r[i], 0f)
        }
        assertEquals("палитры: 5 готовых + «Свои цвета»", "Свои цвета", EffectMath.PALETTES[ContourStyle.PALETTE_CUSTOM])
        assertEquals(5f, EffectMath.def(EffectMath.CONTOUR_GRADIENT)!!.params[4].max, 0f)
    }

    @Test fun customColorsAreLimitedToTwoToFive() {
        var e = ContourStyle.ensureColors(contour())
        assertEquals(3, ContourStyle.colors(e).size)
        repeat(5) { e = ContourStyle.addColor(e) }
        assertEquals(ContourStyle.MAX_COLORS, ContourStyle.colors(e).size)
        assertEquals("все цвета разные", 5, ContourStyle.colors(e).toSet().size)
        repeat(6) { e = ContourStyle.removeColor(e, 0) }
        assertEquals(ContourStyle.MIN_COLORS, ContourStyle.colors(e).size)
        // не «Контурный градиент» - без изменений
        val blur = EffectMath.create(EffectMath.BLUR)!!
        assertEquals(blur, ContourStyle.withSide(blur, 2))
    }

    @Test fun customPaletteMathMatchesShaderAndHasNoSeam() {
        val colors = listOf(0xFF0000, 0x00FF00, 0x0000FF)
        assertArrayEquals(floatArrayOf(1f, 0f, 0f), ContourStyle.mixCustom(colors, 0f), 1e-5f)
        assertArrayEquals("начало доли второго цвета", floatArrayOf(0f, 1f, 0f), ContourStyle.mixCustom(colors, 1f / 3f), 1e-4f)
        assertArrayEquals("круг без шва", ContourStyle.mixCustom(colors, 0f), ContourStyle.mixCustom(colors, 1f), 1e-5f)
        assertArrayEquals(ContourStyle.mixCustom(colors, 0.25f), ContourStyle.mixCustom(colors, 1.25f), 1e-5f)
        // 0.7.7: середина доли - ещё чистый цвет (ContourStyle.HOLD), середина перехода - на 0.8 доли
        assertArrayEquals("середина доли - чистый цвет", floatArrayOf(1f, 0f, 0f), ContourStyle.mixCustom(colors, 0.5f / 3f), 1e-5f)
        val mid = ContourStyle.mixCustom(colors, 0.8f / 3f)
        // 0.7.6: переход в OKLCh - середина красный -> зелёный тёплая и не темнее концов (раньше sRGB 0.5/0.5 - оливковый)
        assertTrue("середина перехода", mid[0] > 0.6f && mid[1] > 0.45f && mid[2] < 0.2f)
        assertTrue(ContourStyle.Ok.lab(mid)[0] >= ContourStyle.Ok.lab(floatArrayOf(1f, 0f, 0f))[0] - 1e-3f)
        // «Волной» зависит от угла (цвета вдоль контура), «По очереди» - нет (весь контур одного цвета)
        assertTrue(ContourStyle.paletteT(ContourStyle.FLOW_WAVE, 0.1f, 1f, 0f, 0f, 0f) != ContourStyle.paletteT(ContourStyle.FLOW_WAVE, 0.4f, 1f, 0f, 0f, 0f))
        assertEquals(ContourStyle.paletteT(ContourStyle.FLOW_SEQUENCE, 0.1f, 3f, 0.2f, 0.5f, 2f), ContourStyle.paletteT(ContourStyle.FLOW_SEQUENCE, 0.9f, 3f, 0.2f, 0.5f, 2f), 0f)
        assertEquals("по очереди: сдвиг + скорость x время", 1.2f, ContourStyle.paletteT(ContourStyle.FLOW_SEQUENCE, 0.1f, 3f, 0.2f, 0.5f, 2f), 1e-5f)
    }

    @Test fun sidesInsideOutsideBoth() {
        // внутри: у края 1, глубоко внутри 0, снаружи не пишет
        assertEquals(1f, ContourStyle.insideWeight(1f, 0.5f, false), 1e-5f)
        assertEquals(0f, ContourStyle.insideWeight(1f, 1f, false), 1e-5f)
        assertEquals(0f, ContourStyle.insideWeight(0f, 0.4f, false), 0f)
        // снаружи: у края 1, дальше ширины 0
        assertEquals(1f, ContourStyle.outsideWeight(0.5f), 0f)
        assertEquals(0f, ContourStyle.outsideWeight(0f), 0f)
        assertEquals(0.5f, ContourStyle.outsideWeight(0.25f), 1e-5f)
        // полоса снаружи ложится под рисунок: непрозрачный рисунок её закрывает, на пустом месте она видна
        val glow = floatArrayOf(0.2f, 0.4f, 0.6f, 1f)
        assertArrayEquals(floatArrayOf(1f, 1f, 1f, 1f), ContourStyle.under(floatArrayOf(1f, 1f, 1f, 1f), glow), 0f)
        assertArrayEquals(glow, ContourStyle.under(floatArrayOf(0f, 0f, 0f, 0f), glow), 0f)
        assertEquals(listOf("Внутри", "Снаружи", "Оба"), ContourStyle.SIDES)
        assertEquals(listOf("Волной", "По очереди"), ContourStyle.FLOWS)
    }

    @Test fun staticCacheRuleStillMatchesTimeInRecords() {
        val seq = ContourStyle.withFlow(ContourStyle.ensureColors(contour()), ContourStyle.FLOW_SEQUENCE)
        assertTrue("без скорости - статично (кэш 0.7.2)", EffectRecordCache.isStatic(listOf(seq)))
        assertEquals(0f, EffectMath.records(listOf(seq), 3f).single()[9], 0f)
        val running = seq.copy(p = seq.p.toMutableList().also { it[2] = 0.5f })
        assertFalse(EffectRecordCache.isStatic(listOf(running)))
        assertEquals(3f, EffectMath.records(listOf(running), 3f).single()[9], 0f)
    }

    @Test fun projectJsonRoundTripsAndSanitizesExtras() {
        val layer = 100001
        val e = ContourStyle.withSide(ContourStyle.setColor(ContourStyle.ensureColors(contour()), 0, 0x010203), ContourStyle.SIDE_BOTH)
        val data = ProjectData(ProjectMeta("p", "P", 100, 100), fx = mapOf(layer to listOf(e, EffectMath.create(EffectMath.BLUR)!!)))
        val json = ProjectJson.encode(data)
        val back = ProjectJson.decode(json).getOrThrow().fx.getValue(layer)
        assertEquals(e.x, back[0].x)
        assertEquals(ContourStyle.SIDE_BOTH, ContourStyle.side(back[0]))
        assertEquals(0x010203, ContourStyle.colors(back[0])[0])
        assertTrue("у других эффектов \"x\" не пишется", back[1].x.isEmpty())
        // мусор и NaN - в пределах; у не-контурных эффектов расширение отбрасывается
        val bad = ContourStyle.sanitize(EffectMath.CONTOUR_GRADIENT, listOf(7f, Float.NaN, 9f, -5f, 2e9f))
        assertEquals(EffectMath.EXTRA, bad.size)
        assertEquals(2f, bad[0], 0f); assertEquals(0f, bad[1], 0f); assertEquals(5f, bad[2], 0f)
        assertEquals(0f, bad[3], 0f); assertEquals(0xFFFFFF.toFloat(), bad[4], 0f)
        assertTrue(ContourStyle.sanitize(EffectMath.BLUR, listOf(1f, 1f)).isEmpty())
        // старый проект без "x" - как раньше
        assertTrue(ContourStyle.sanitize(EffectMath.CONTOUR_GRADIENT, emptyList()).isEmpty())
        val pj = src("domain/project/ProjectJson.kt")
        assertTrue(pj.contains("if (e.x.isNotEmpty()) it[\"x\"] = e.x.map { v -> v.toDouble() }"))
        assertTrue(pj.contains("ContourStyle.sanitize(t, (o[\"x\"] as? List<*>)"))
    }

    @Test fun shortSceneRecordsArePaddedToTheNativeStride() {
        val a = 100_001; val b = 100_002
        val roots = listOf(LeafNode(a, "a", true, 1f, "norm", false, 0, 0, 100, 80), LeafNode(b, "b", true, 1f, "norm", false, 10, 10, 50, 50))
        val legacy10 = FloatArray(10) { if (it == 0) 1f else it.toFloat() }        // запись 10 чисел (Turbulent группы, калька)
        val full = EffectMath.records(listOf(ContourStyle.withSide(contour(), 1)), 0f).single()
        val s = SceneBuilder.buildTree(roots, 200, 200, fx = mapOf(a to listOf(legacy10, full), b to listOf(legacy10)))
        assertEquals(emptyList<String>(), ScenePack.problems(s))
        assertEquals(3 * EffectMath.RECORD, s.fxData.size)
        val back = ScenePack.effectsOf(s, a)
        assertArrayEquals(legacy10, back[0].copyOf(10), 0f)
        for (i in 10 until 18) assertEquals(0f, back[0][i], 0f)
        assertArrayEquals(full, back[1], 0f)
    }

    @Test fun nativeSideReadsEighteenFloatsAndTheShaderUsesThem() {
        val pack = cpp("render/PackPolicy.h")
        assertTrue(pack.contains("constexpr int kFxStride = 18;"))
        assertTrue(pack.contains("inline int effectPrefix(const int* counts, int n, long long len, int stride = kFxStride)"))
        val h = cpp("render/Renderer.h")
        assertTrue(h.contains("std::unordered_map<int, std::vector<std::array<float, pack::kFxStride>>> effects_;"))
        val r = cpp("render/Renderer.cpp")
        assertFalse("нигде не осталось записи из 10 чисел", r.contains("std::array<float, 10>") || h.contains("std::array<float, 10>"))
        val set = body(r, "void Renderer::setEffects(")
        assertTrue(set.contains("o += pack::kFxStride;") && set.contains("pack::allFinite(e.data(), pack::kFxStride)"))
        val run = body(r, "void Renderer::runEffect(")
        assertTrue(run.contains("glUniform4f(uFxP2_, e[10], e[11], e[12], e[13]);") && run.contains("glUniform4f(uFxP3_, e[14], e[15], e[16], e[17]);"))
        assertTrue(r.contains("uFxP2_ = glGetUniformLocation(progFx_, \"uP2\");") && r.contains("uFxP3_ = glGetUniformLocation(progFx_, \"uP3\");"))
        val shader = r.substring(r.indexOf("const char* kFragFx"), r.indexOf(")\";", r.indexOf("const char* kFragFx")))
        assertTrue(shader.contains("uniform vec4 uP2;") && shader.contains("uniform vec4 uP3;"))
        assertTrue(shader.contains("vec3 fxCustom(float t, int n)") && shader.contains("vec3 fxRgb(float v)"))
        val m27 = shader.substring(shader.indexOf("} else if (uMode == 27)"), shader.indexOf("} else if (uMode == 28)"))
        assertTrue("сторона", m27.contains("int side = int(clamp(floor(uP2.x + 0.5), 0.0, 2.0));"))
        assertTrue("снаружи - под рисунком", m27.contains("inner = inner + vec4(pal * wo, wo) * (1.0 - inner.a);"))
        assertTrue("по очереди - без угла", m27.contains("float t = uP2.y > 0.5 ? spin :"))
        assertTrue("свои цвета", m27.contains("(pm == 5 && cn >= 2) ? fxCustom(t, cn)"))
        // 0.6.4: готовые палитры прежние
        assertTrue(shader.contains("vec3 fxPalette(float t, int m)"))
        // охват эффекта = ширина: полоса снаружи не обрезается рамкой слоя (scissor, кэш эффекта)
        assertTrue(cpp("render/LayerBounds.h").contains("case 27: return f(1);"))
        // JNI - тот же шаг по умолчанию
        assertTrue(cpp("jni/RenderBridge.cpp").contains("vt::pack::effectPrefix(c, declared, env->GetArrayLength(data))"))
    }

    @Test fun inspectorAndViewModelWireContourStyleWithUndo() {
        val ui = src("ui/inspector/InspectorPanel.kt")
        assertTrue(ui.contains("if (e.type == com.vibetoon.domain.anim.EffectMath.CONTOUR_GRADIENT) ContourStyleTools(vm, idx, e)"))
        val tools = body(ui, "private fun ContourStyleTools(")
        for (s in listOf("Text(\"Сторона\"", "Text(\"Течение\"", "vm.setContourSide(idx, i)", "vm.setContourFlow(idx, i)", "vm.setContourColor(idx, slot, c)",
            "vm.pickContourColor(idx, s0)", "vm.addContourColor(idx)", "Text(\"+ Цвет\"", "Text(\"Убрать цвет\"", "if (!cs.custom(e)) return"))
            assertTrue(s, tools.contains(s))
        val vm = src("ui/MainViewModel.kt")
        val style = body(vm, "private fun editEffectStyle(")
        assertTrue("общая цепочка группы", style.contains("editGroupFx(\"group-\$tag\", force)"))
        assertTrue("свой эффект слоя / группы - одна запись Undo", style.contains("editFx(layerKey, force, target = layer)"))
        assertTrue(style.contains("if (fxPlayBlocked()) return") && style.contains("lockedNotice()"))   // 0.7.4: единое сообщение в Play
        val param = body(vm, "fun setEffectParam(index: Int, param: Int, v: Float)")
        assertTrue("палитра «Свои цвета» сразу с цветами", param.contains("ContourStyle.ensureColors(it)"))
        assertTrue(vm.contains("if (pickTarget <= -1000) { val v = -(pickTarget + 1000); setContourColor(v / 8, v % 8, color)"))
        assertTrue("пипетка контура проверяется раньше пипетки эффекта", vm.indexOf("if (pickTarget <= -1000)") < vm.indexOf("if (pickTarget <= -100) { setEffectColor"))
    }

    // ---------------------------------------------------------------- 2. заливка по контуру другого слоя

    /** Слой w x h: прозрачный, с чёрной окружностью радиуса [r] вокруг (cx, cy) и щелью [gapPx] справа. */
    private fun ring(w: Int, h: Int, cx: Int, cy: Int, r: Int, gapPx: Int = 0): ByteArray {
        val px = ByteArray(w * h * 4)
        for (y in 0 until h) for (x in 0 until w) {
            val d = kotlin.math.hypot((x - cx).toDouble(), (y - cy).toDouble())
            val inGap = gapPx > 0 && x > cx && kotlin.math.abs(y - cy) < gapPx
            if (kotlin.math.abs(d - r) < 1.5 && !inGap) { val i = (y * w + x) * 4; px[i + 3] = 255.toByte() }
        }
        return px
    }

    @Test fun referenceLayerContourBoundsTheFillAndGapsClose() {
        val w = 80; val h = 80
        val lines = ring(w, h, 40, 40, 20, gapPx = 2)
        // активный слой уже залит другим цветом наполовину - барьером он не служит (перекраска заливки)
        val barrier = FillReference.barrier(lines, 0, w, h, 40, 40, 32)
        val region = RasterMath.floodPlan(barrier, w, h, 40, 40, 3)
        assertFalse("щель 3 px закрыта «Зазором»", RasterMath.touchesAllEdges(region, w, h))
        assertTrue(region[40 * w + 40].toInt() != 0)
        assertTrue("снаружи окружности не залито", region[5 * w + 5].toInt() == 0)
        // без зазора заливка уходит через щель - сообщение «контур не замкнут»
        assertTrue(RasterMath.touchesAllEdges(RasterMath.floodPlan(barrier, w, h, 40, 40, 0), w, h))
        // слой контура только читается
        assertArrayEquals(ring(w, h, 40, 40, 20, gapPx = 2), lines)
    }

    @Test fun referenceLayerWithOtherFrameIsMappedThroughTheCanvas() {
        // активный слой 100x100 на холсте (0,0)-(100,100); слой контура 50x50, растянут x2 и сдвинут на (10, 0)
        val tq = floatArrayOf(0f, 0f, 100f, 0f, 100f, 100f, 0f, 100f)
        val rq = floatArrayOf(10f, 0f, 110f, 0f, 110f, 100f, 10f, 100f)
        assertTrue(FillReference.sameSpace(100, 100, tq, 100, 100, tq.copyOf()))
        assertFalse(FillReference.sameSpace(100, 100, tq, 50, 50, rq))
        val m = FillReference.mapping(100, 100, tq, 50, 50, rq)
        assertNotNull(m); m!!
        // пиксель активного слоя (60, 40) -> холст (60.5, 40.5) -> слой контура ((60.5-10)/2, 40.5/2)
        assertEquals(25.25f, m[0] * 60.5f + m[1] * 40.5f + m[2], 1e-3f)
        assertEquals(20.25f, m[3] * 60.5f + m[4] * 40.5f + m[5], 1e-3f)
        assertFalse("левее слоя контура - вне его", FillReference.inside(5, 50, 50, 50, m))
        assertTrue(FillReference.inside(60, 50, 50, 50, m))
        val ref = ring(50, 50, 25, 25, 10)
        val moved = FillReference.resample(ref, 0, 50, 50, 100, 100, m)
        assertEquals(100 * 100 * 4, moved.size)
        // окружность радиуса 10 у (25,25) слоя контура -> у (60,50) активного слоя, радиус 20
        val region = RasterMath.floodPlan(FillReference.barrier(moved, 0, 100, 100, 60, 50, 32), 100, 100, 60, 50, 1)
        assertTrue(region[50 * 100 + 60].toInt() != 0)
        assertTrue("за окружностью не залито", region[50 * 100 + 85].toInt() == 0 && region[50 * 100 + 35].toInt() == 0)
        // поворот рамки (90°) тоже переводится; вырожденная рамка - null
        val rot = floatArrayOf(100f, 0f, 100f, 100f, 0f, 100f, 0f, 0f)
        val mr = FillReference.mapping(100, 100, tq, 100, 100, rot)!!
        // повёрнутый слой: холст = (100 - t, s) -> пиксель (0, 99) активного слоя (холст 0.5, 99.5) = (s 99.5, t 99.5)
        assertEquals(99.5f, mr[0] * 0.5f + mr[1] * 99.5f + mr[2], 1e-3f)
        assertEquals(99.5f, mr[3] * 0.5f + mr[4] * 99.5f + mr[5], 1e-3f)
        assertEquals("холст (99.5, 0.5) -> (s 0.5, t 0.5)", 0.5f, mr[0] * 99.5f + mr[1] * 0.5f + mr[2], 1e-3f)
        assertNull(FillReference.mapping(100, 100, tq, 50, 50, floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)))
        assertNull(FillReference.mapping(100, 100, tq, 50, 50, floatArrayOf(Float.NaN, 0f, 1f, 0f, 1f, 1f, 0f, 1f)))
    }

    @Test fun fillWiringUsesOnlyTheContourLayerAndKeepsUndo() {
        val vm = src("ui/MainViewModel.kt")
        val fill = body(vm, "private fun fillAt(id: Int, sx: Float, sy: Float)")
        assertTrue(fill.contains("val ref = fp.refLayer.takeIf { it >= 0 && it != id }"))
        assertTrue(fill.contains("fillRefProblem(id, ref)"))
        assertTrue("пиксели активного слоя - барьер только без слоя контура",
            fill.contains("if (ref == null) withContext(Dispatchers.Default) { com.vibetoon.domain.raster.RasterMath.addBarrier(lines, lp.bytes, 8, lp.w, lp.h, px, py, fp.threshold) }"))
        assertTrue(fill.contains("val rp = readLayer(ref)") && fill.contains("FillReference.sameSpace(") && fill.contains("FillReference.resample("))
        assertTrue("образцы «Все слои» не смешиваются со слоем контура", fill.contains("val refs = if (ref != null) emptyList<Int>() else fillReferenceIds(id)"))
        assertTrue("Undo: одна правка активного слоя", fill.contains("commitRaster(id, fill.rect, fill.before, fill.after, readCell)"))
        assertFalse("слой контура не пишется", fill.contains("commitRaster(ref"))
        val problem = body(vm, "private fun fillRefProblem(target: Int, ref: Int)")
        for (s in listOf("layers.none { it.id == ref }", "ref in cellBusy", "inFrameGap(ref)", "paintSizes[ref] == null")) assertTrue(s, problem.contains(s))
        assertTrue(src("ui/RasterToolState.kt").contains("val allLayers: Boolean = true, val refLayer: Int = -1"))
        val shell = src("ui/shell/EditorShell.kt")
        assertTrue(shell.contains("Modifier.coachTarget(\"Слой контура\")") && shell.contains("vm.setFillRefLayer(rid)") && shell.contains("vm.setFillRefLayer(null)"))
        assertTrue("«Все слои» / «Этот слой» снимают слой контура", shell.contains("it.copy(allLayers = true, refLayer = -1)") && shell.contains("it.copy(allLayers = false, refLayer = -1)"))
        assertTrue(src("ui/projects/TutorialsScreen.kt").contains("«Слой контура» - только с выбранного слоя линий"))
    }

    // ---------------------------------------------------------------- 3. таймлайн: длина проекта и плашки

    @Test fun clipsReachingTheEndFollowAnyProjectResize() {
        val atEnd = Clip(12, 48)          // плашка до конца проекта 2 с при 24 fps
        val early = Clip(0, 30)
        assertEquals("удлинение: плашка тянется за концом, а не остаётся 2 с", Clip(12, 240), TimelineAutoLength.resize(atEnd, 48, 240))
        assertEquals("плашка, кончавшаяся раньше, держит длину", early, TimelineAutoLength.resize(early, 48, 240))
        assertEquals("укорочение: плашка за концом обрезается", Clip(0, 24), TimelineAutoLength.resize(early, 48, 24))
        assertEquals("звук при удлинении проекта остаётся своей длины", atEnd, TimelineAutoLength.resize(atEnd, 48, 240, grow = false))
        assertEquals("звук при укорочении обрезается", Clip(12, 24), TimelineAutoLength.resize(atEnd, 48, 24, grow = false))
        // свойства плашки (скорость, цикл, смещение) сохраняются
        val speedy = Clip(0, 48, speed = 2f, loop = true, offset = 3, keySpeed = 0.5f)
        val grown = TimelineAutoLength.resize(speedy, 48, 96)
        assertEquals(96, grown.end); assertEquals(2f, grown.speed, 0f); assertTrue(grown.loop); assertEquals(3, grown.offset); assertEquals(0.5f, grown.keySpeed, 0f)
        // туда и обратно - без «залипания» на короткой длине
        assertEquals(atEnd, TimelineAutoLength.resize(TimelineAutoLength.resize(atEnd, 48, 240), 240, 48))
    }

    @Test fun everyNonClipResizePathFollowsClips() {
        val vm = src("ui/MainViewModel.kt")
        val resize = body(vm, "private fun resizeProjectFollowing(d: Int)")
        assertTrue(resize.contains("TimelineAutoLength.resize(c, old, d, grow = !sound)"))
        assertTrue(resize.contains("if (f != defaultClip(cid)) next[cid] = f"))
        assertTrue(resize.contains("FrameMath.spans(it.cells, d)"))
        assertTrue("диалог «Длительность»", body(vm, "fun setTimeline(durationFrames: Int, fps: Int)").contains("resizeProjectFollowing(d)"))
        // импорт секвенции / GIF / PSD-кадров / видео и звука, новая сцена: длина проекта больше не меняется в обход плашек
        assertEquals("ProjectSettings(st.fps, …) - только в setDurationInPlace", 1, Regex("ProjectSettings\\(st\\.fps, ").findAll(vm).count())
        assertTrue(Regex("resizeProjectFollowing\\(").findAll(vm).count() >= 8)
        // правка плашки и рисунков - прежняя авто-длина (0.4.1), скорость клипа - прежний путь (1x - точно исходное)
        assertTrue(body(vm, "private fun applyContentDuration(d: Int)").contains("TimelineAutoLength.follow(c, old, d)"))
        assertTrue(vm.contains("setDurationInPlace(dur)"))
    }

    // ---------------------------------------------------------------- 4. регрессии 0.7.2 и прежних версий

    @Test fun portraitFixesAndEarlierFeaturesStayInPlace() {
        assertTrue(src("ui/shell/CleanBrushPicker.kt").contains("BrushPickerSpec"))
        assertTrue(src("ui/MainScreen.kt").contains("AngleBadgePlacement"))
        val vm = src("ui/MainViewModel.kt")
        assertTrue("кэш записей эффектов 0.7.2", vm.contains("fxRecordCache"))
        assertTrue("заливка «Все слои» 0.6.2", vm.contains("private fun fillReferenceIds(target: Int)"))
        assertTrue("опорная точка не двигается эффектами", vm.contains("livePivotWorld"))
        val ui = src("ui/inspector/InspectorPanel.kt")
        assertTrue("«Движение по пути» - свой путь", ui.contains("MovePathTools(vm, e, selectedId)"))
    }

    // ---------------------------------------------------------------- 5. переводы, версия и документы

    @Test fun translationsCoverNewStrings() {
        val res = File("src/main/res")
        val keys = listOf("Свои цвета", "Сторона", "Течение", "Снаружи", "Слой контура", "Без слоя контура", "Убрать цвет")
        val ru = File(res, "values/strings.xml").readText()
        for (k in keys) assertTrue("ru: $k", ru.contains(">$k<"))
        val en = File(res, "values-en/strings.xml").readText()
        for (s in listOf(">Custom colors<", ">Color flow<", ">Contour layer<", ">Outside<")) assertTrue("en: $s", en.contains(s))
        val zh = File(res, "values-zh-rCN/strings.xml").readText()
        for (s in listOf(">自定义颜色<", ">轮廓图层<", ">颜色流动<")) assertTrue("zh: $s", zh.contains(s))
        val ja = File(res, "values-ja/strings.xml").readText()
        for (s in listOf(">カスタムカラー<", ">輪郭レイヤー<", ">色の流れ<")) assertTrue("ja: $s", ja.contains(s))
    }

    @Test fun versionAndDocsAre073() {
        val gradle = File("build.gradle.kts").readText()
        val code = Regex("versionCode = (\\d+)").find(gradle)!!.groupValues[1].toInt()
        assertTrue(code >= 73 && Regex("versionName = \"0\\.(7|8|9)\\.\\d+\"").containsMatchIn(gradle))
        val notes = File("../docs/RELEASE_NOTES_RU.md").readText()
        assertTrue(notes.contains("0.7.3") && notes.contains("Слой контура"))
        val log = File("../docs/CHANGELOG_RU.md").readText()
        assertTrue(log.contains("## 0.7.3") && log.contains("0.6.1–0.7.3"))
        val guide = File("../docs/testing/TESTING_GUIDE_RU.md").readText()
        assertTrue(guide.contains("0.7.3") && guide.contains("Слой контура") && guide.contains("Снаружи"))
        assertTrue(File("../docs/SPRINT_SETTINGS_RU.md").readText().contains("0.7.3"))
    }
}
