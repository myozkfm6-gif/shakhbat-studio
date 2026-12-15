package com.vibetoon

import com.vibetoon.domain.paint.BrushExchange
import com.vibetoon.domain.paint.BrushGpu
import com.vibetoon.domain.paint.BrushMath
import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.paint.BrushPreset
import com.vibetoon.domain.paint.BrushPresets
import com.vibetoon.domain.paint.BrushPreviewPlan
import com.vibetoon.domain.paint.BrushStudio
import com.vibetoon.domain.paint.BrushType
import com.vibetoon.domain.paint.BuiltinBrushTextures
import com.vibetoon.domain.paint.DabRotation
import com.vibetoon.domain.paint.DabStroker
import com.vibetoon.domain.paint.GrainGl
import com.vibetoon.domain.paint.GrainKind
import com.vibetoon.domain.paint.GrainMath
import com.vibetoon.domain.paint.GrainMode
import com.vibetoon.domain.paint.StrokeMode
import com.vibetoon.domain.paint.TextureId
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.FrameCycle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.hypot

/**
 * 0.8.18: качество и скорость кистей (обводка без лесенки, штриховки без «каши» и дыр, сухой маркер, хайлайтер, гуашь,
 * акварель, уголь, пастель), своя длина цикла и подсветка зоны цикла на таймлайне, урок 2D-контроллера - какие
 * инструменты пишут ключи, а какие нет.
 */
class Release0818Test {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun kt(path: String) = file("src/main/java/com/vibetoon/$path").readText()
    private fun cpp(path: String) = file("src/main/cpp/$path").readText()
    private fun p(id: String) = BrushPresets.byId(id)!!.params
    private fun px(t: ByteArray, x: Int, y: Int, side: Int) = t[y * side + x].toInt() and 0xFF

    // ================================================================ 1. Зерно: новые виды и режимы GPU

    @Test fun newGrainKindsKeepGpuNumbersAndAreSeamless() {
        // номера для шейдера не сдвигаются: старые виды на своих местах, новые - в конце
        assertEquals(7, GrainKind.CROSSHATCH.ordinal)
        assertEquals(8, GrainKind.STREAKS.ordinal)
        assertEquals(9, GrainKind.CHALK.ordinal)
        val n = GrainMath.SIZE
        for (k in listOf(GrainKind.STREAKS, GrainKind.CHALK)) {
            val t = GrainMath.generate(k)
            assertEquals(n * n, t.size)
            val cov = GrainMath.coverage(t)
            // плотная основа с просветами: не заливка и не решето (дыры кусками)
            assertTrue("$k: $cov", cov in 0.55f..0.98f)
            assertTrue(k.name, GrainMath.max(t) >= 230)
            // бесшовно: соседние пиксели через шов отличаются не больше, чем внутри текстуры
            var seam = 0; var inner = 0
            for (i in 0 until n) {
                seam += kotlin.math.abs(px(t, i, 0, n) - px(t, i, n - 1, n)) + kotlin.math.abs(px(t, 0, i, n) - px(t, n - 1, i, n))
                inner += kotlin.math.abs(px(t, i, 100, n) - px(t, i, 101, n)) + kotlin.math.abs(px(t, 100, i, n) - px(t, 101, i, n))
            }
            assertTrue("$k шов $seam / $inner", seam <= inner * 2 + n)
        }
        // волокна идут вдоль X: вдоль строки текстура меняется медленнее, чем поперёк
        val s = GrainMath.generate(GrainKind.STREAKS)
        var along = 0; var across = 0
        for (y in 0 until n - 1) for (x in 0 until n - 1) {
            along += kotlin.math.abs(px(s, x, y, n) - px(s, x + 1, y, n))
            across += kotlin.math.abs(px(s, x, y, n) - px(s, x, y + 1, n))
        }
        assertTrue("волокна вдоль штриха: $along < $across", along * 2 < across)
        // кэш: текстура считается один раз (не на каждый мазок)
        assertSame(GrainMath.texture(GrainKind.STREAKS), GrainMath.texture(GrainKind.STREAKS))
    }

    /** 0.8.19: с разбросом цвета поля HUE/SAT штампа заняты - штриховки и волокна идут по пути 0.8.18 (режимы 4/3). */
    private fun jit(id: String) = p(id).let { it.copy(ext = it.ext.copy(jitterHue = 0.1f)) }

    @Test fun grainGpuModeFollowsTheStroke() {
        // 0.8.19: без разброса цвета - процедурные штриховки и волокна по пути штриха (Release0819Test)
        assertEquals(GrainGl.GL_HATCH_ALONG, GrainGl.mode(p("hline")))
        assertEquals(GrainGl.GL_RIBBON, GrainGl.mode(p("dry_marker")))   // 0.8.20: квадратный маркер - лента (Release0820Test)
        assertEquals(GrainGl.GL_HATCH_ACROSS, GrainGl.mode(p("vline")))
        // с разбросом цвета - режимы 0.8.18: «═» и волокна вдоль штриха с полосой ближайших штампов, «║» на холсте
        assertEquals(GrainGl.GL_ALONG, GrainGl.mode(jit("hline")))
        assertEquals(GrainGl.GL_ALONG, GrainGl.mode(jit("dry_marker")))
        assertEquals(GrainGl.GL_FIXED, GrainGl.mode(jit("vline")))
        // карандаш и бумага - как раньше
        assertEquals(GrainMode.CANVAS.gl, GrainGl.mode(p("pencil")))
        assertEquals(0, GrainGl.mode(BrushParams()))
        // случайный поворот штампа больше не рвёт зерно на холсте кусками
        assertEquals(GrainGl.GL_FIXED, GrainGl.mode(BrushParams(grain = GrainKind.PENCIL, grainMode = GrainMode.CANVAS, rotation = DabRotation.RANDOM)))
        // у пресетов поле grainMode прежнее (совместимость файлов кистей и GrainPresetTest)
        assertEquals(GrainMode.MOVING, p("hline").grainMode)
        assertEquals(GrainMode.MOVING, p("vline").grainMode)
    }

    @Test fun grainSlabCoversTheGapBetweenDabs() {
        for (id in listOf("hline", "dry_marker")) {
            val q = jit(id)
            val slab = GrainGl.slab(q)
            val r = q.size / 2f
            val step = 2f * r * BrushMath.effectiveSpacing(q.spacing, r)
            // полоса каждого штампа шире половины шага - между соседями нет щели, но и не «каша» из многих копий
            assertTrue("$id: ${slab * r} vs $step", slab * r >= step * 0.5f && slab * r <= step * 1.5f)
            val g = BrushGpu.pack(q, emptyMap())
            assertNotNull(id, g)
            assertEquals(slab, g!!.ext[BrushGpu.GRAIN_SLAB], 1e-6f)
        }
        // 0.8.19: штриховки и волокна по пути штриха полосы не используют
        assertEquals(0f, GrainGl.slab(p("hline")), 0f)
        assertEquals(0f, GrainGl.slab(p("vline")), 0f)
        assertEquals(0f, GrainGl.slab(p("pencil")), 0f)
    }

    // ================================================================ 2. Кисти: характер каждой

    @Test fun highlighterIsNewWithDenseTopAndSoftBottom() {
        val h = BrushPresets.byId("highlighter")
        assertNotNull(h)
        assertEquals(listOf("highlighter"), BrushPresets.added0818.map { it.id })
        assertTrue(BrushPresets.allBrushes().any { it.id == "highlighter" })
        assertEquals(13, BrushPresets.brushes.size)   // базовый список не меняется (GrainPresetTest)
        val t = BuiltinBrushTextures.HIGHLIGHTER
        val n = BuiltinBrushTextures.SIDE
        fun row(y: Int) = (0 until n).sumOf { px(t.gray, it, y, n) } / n
        fun col(x: Int) = (0 until n).sumOf { px(t.gray, x, it, n) } / n
        val top = row(n * 3 / 10); val bottom = row(n * 7 / 10)
        assertTrue("верх плотнее низа: $top > $bottom", top > bottom * 1.3)
        // верхний край чёткий, нижний - размытый (ширина спада)
        fun ramp(range: IntProgression) = range.count { val v = px(t.gray, n / 2, it, n); v in 20..200 }
        assertTrue("низ мягче верха", ramp(n / 2 until n) > ramp(0 until n / 2) * 2)
        assertTrue("бока мягкие", col(n / 2) > col(3) * 3)
        assertEquals(t.id, h!!.params.ext.tipId)
        val g = BrushGpu.pack(h.params, emptyMap())
        assertSame("встроенный кончик находится без своих текстур", t, g!!.tip)
    }

    @Test fun eachReworkedBrushHasItsLook() {
        // сухой маркер - сплюснутый, плотный, волокна вдоль движения
        assertEquals(GrainKind.STREAKS, p("dry_marker").grain)
        assertTrue(p("dry_marker").roundness < 0.6f && p("dry_marker").flow >= 0.95f)
        // гуашь - плотная и укрывистая, фактурный край щетины
        assertTrue(p("gouache").opacity >= 0.99f && p("gouache").flow >= 0.99f)
        assertEquals(BuiltinBrushTextures.BRISTLE.id, p("gouache").ext.tipId)
        val b = BuiltinBrushTextures.BRISTLE
        val inside = (0 until b.w * b.h).count { (b.gray[it].toInt() and 0xFF) > 150 }.toFloat() / (b.w * b.h)
        assertTrue("гуашь - не полупрозрачный круг: $inside", inside > 0.45f)
        // акварель - мягкие полупрозрачные наплывы
        assertEquals(BrushType.WATERCOLOR, p("watercolor").ext.type)
        assertEquals(StrokeMode.ACCUMULATE, p("watercolor").mode)
        assertTrue(p("watercolor").flow < 0.5f)
        // уголь - зерно на холсте и крошащийся край
        assertEquals(BuiltinBrushTextures.CHARCOAL.id, p("charcoal").ext.tipId)
        assertEquals(GrainMode.CANVAS, p("charcoal").grainMode)
        assertTrue(p("charcoal").grain != GrainKind.NONE)
        // пастель - меловые крапинки на холсте
        assertEquals(GrainKind.CHALK, p("chalk").grain)
        assertEquals(GrainMode.CANVAS, p("chalk").grainMode)
        // перекрёстная штриховка - чёткие линии
        assertEquals(GrainKind.CROSSHATCH, p("crosshatch").grain)
        assertTrue(p("crosshatch").grainContrast > 1.2f)
        // встроенные кончики детерминированы, id - хэш содержимого
        for (t in BuiltinBrushTextures.all()) {
            assertTrue(TextureId.valid(t.id))
            assertTrue(BuiltinBrushTextures.isBuiltin(t.id))
            assertSame(t, BuiltinBrushTextures.byId(t.id))
        }
        assertFalse(BuiltinBrushTextures.isBuiltin(null))
    }

    @Test fun builtinTipSurvivesStudioSaveAndExchange() {
        val src = BrushPresets.byId("gouache")!!
        val draft = BrushPreset(BrushExchange.ID_PREFIX, "Моя гуашь", src.params)
        val r = BrushStudio.save(emptyList(), emptyMap(), draft, emptyMap())
        assertNull(r.error)
        val saved = r.list.first { it.id == r.selected }
        assertEquals("кончик не выключается при сохранении", BuiltinBrushTextures.BRISTLE.id, saved.params.ext.tipId)
        assertTrue("встроенный кончик не хранится в настройках", r.textures.isEmpty())
        // файл для другого устройства - с картинкой кончика; строка настроек - без неё, и обе читаются
        val file = BrushExchange.encode(r.list, r.textures)
        val prefs = BrushExchange.encode(r.list, r.textures, embedBuiltins = false)
        assertTrue(file.length > prefs.length)
        for (text in listOf(file, prefs)) {
            val back = BrushExchange.decodeFull(text).items.first { it.id == saved.id }
            assertEquals(BuiltinBrushTextures.BRISTLE.id, back.params.ext.tipId)
        }
        // превью меню видит кончик (ключ без «?» - не «текстура не найдена»)
        assertFalse(BrushPreviewPlan.key(saved.params, emptyMap()).contains("?"))
    }

    @Test fun outlineMenuPreviewIsNotABlackBlob() {
        val o = p("outline")
        val c = BrushPreviewPlan.previewRgb(o)
        assertTrue("заливка обводки в меню светлая - тёмная кайма видна", c.sum() > 1.5f)
        assertEquals(0f, BrushPreviewPlan.previewRgb(p("pencil")).sum(), 0f)
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("BrushPreviewPlan.previewRgb(p)"))
    }

    // ================================================================ 3. Шаг штампов: без дыр на быстрых и без «каши» на обычных

    private fun stroke(q: BrushParams, step: Float, n: Int): FloatArray {
        val s = DabStroker(q)
        val out = ArrayList<Float>()
        fun put(a: FloatArray) { for (v in a) out += v }
        put(s.begin(10f, 300f, 1f))
        for (i in 1..n) put(s.add(10f + i * step, 300f, 1f))
        put(s.end())
        return out.toFloatArray()
    }

    @Test fun dabSpacingIsTiedToPathLengthAtAnySpeed() {
        for (id in listOf("hline", "vline", "crosshatch", "dry_marker", "highlighter", "gouache", "watercolor")) {
            val q = p(id)
            val r = BrushMath.radiusAt(q, 1f)
            val step = 2f * r * BrushMath.effectiveSpacing(q.spacing, r)
            for ((move, count) in listOf(3f to 400, 220f to 6)) {   // обычный штрих и очень быстрый (220 px между точками пера)
                val d = stroke(q, move, count)
                val k = d.size / DabStroker.STRIDE
                val length = move * count
                var maxGap = 0f; var minGap = Float.MAX_VALUE
                for (i in 1 until k) {
                    val g = hypot(d[i * DabStroker.STRIDE] - d[(i - 1) * DabStroker.STRIDE], d[i * DabStroker.STRIDE + 1] - d[(i - 1) * DabStroker.STRIDE + 1])
                    maxGap = maxOf(maxGap, g); if (i < k - 1) minGap = minOf(minGap, g)
                }
                assertTrue("$id/$move: дыра $maxGap при шаге $step", maxGap <= step * 1.15f + 0.5f)
                assertTrue("$id/$move: каша $minGap при шаге $step", minGap >= step * 0.5f)
                assertTrue("$id/$move: штампов $k на $length px", kotlin.math.abs(k - length / step) <= length / step * 0.1f + 3f)
            }
        }
    }

    // ================================================================ 4. Обводка и шейдер штампа (нативный код)

    @Test fun outlineEdgeIsSmoothAndNativeModesExist() {
        val policy = cpp("render/BrushExtPolicy.h")
        assertTrue(policy.contains("kGrainSlab"))
        assertTrue(policy.contains("outlineDabField"))
        assertTrue(policy.contains("kOutlineRampPx"))
        val paint = cpp("render/Paint.cpp")
        val bake = paint.substringAfter("const char* kOutlineFrag").substringBefore(")\";")
        assertFalse("край не через fwidth (лесенка на 8 битах)", bake.contains("fwidth"))
        assertTrue(bake.contains("f.r * 4.0"))
        assertFalse("квадрат - со сглаживанием, не step()", paint.contains("step(m, vRadius)"))
        assertTrue(paint.contains("uGrainMode == 4"))
        assertTrue(paint.contains("uGrainSlab"))
        assertTrue(paint.contains("uOutlineRing"))
        val renderer = cpp("render/Renderer.h")
        val kinds = Regex("kGrainKinds = (\\d+)").find(renderer)!!.groupValues[1].toInt()
        assertTrue("виды зерна до мела включительно", kinds > GrainKind.values().last().ordinal)
        val test = file("src/test/cpp/BrushExtPolicyTest.cpp").readText()
        assertTrue("восьмёрка и сглаженный край в нативном тесте", test.contains("f8") && test.contains("edgePx"))
        // все вызовы кисти передают режим зерна для GPU через GrainGl
        val vm = kt("ui/MainViewModel.kt")
        assertFalse(vm.contains("grainMode.gl"))
        assertEquals(5, Regex("GrainGl\\.mode\\(").findAll(vm).count())
    }

    // ================================================================ 5. Своя длина цикла и подсветка зоны

    @Test fun customCycleLengthInFramesOrSeconds() {
        val cells = listOf(FrameCell(0, "a", 2), FrameCell(2, "b", 2), FrameCell(4, "c", 3))
        val c = FrameCycle.cycleOf(cells, setOf(0, 2), 10)!!
        assertEquals(4, c[0]); assertEquals(0, c[1])
        assertNull(FrameCycle.cycleOf(cells, emptySet(), 10))
        // 18 кадров при цикле 4: 5 циклов (20 кадров) - последний не обрывается
        assertEquals(4, FrameCycle.repeatsForLength(4, 18))
        assertEquals(20, FrameCycle.totalLength(4, 4))
        assertEquals(1, FrameCycle.repeatsForLength(4, 3))
        assertEquals(FrameCycle.MAX_REPEATS, FrameCycle.repeatsForLength(1, 10_000))
        // «До конца проекта»: целые циклы до конца
        assertEquals(5, FrameCycle.repeatsToFill(4, 0, 24))
        assertEquals(0, FrameCycle.repeatsToFill(4, 20, 24))
        // поле окна: кадры или секунды (точка и запятая)
        assertEquals(36, FrameCycle.parseLength("36", false, 24))
        assertEquals(36, FrameCycle.parseLength("1,5", true, 24))
        assertEquals(36, FrameCycle.parseLength(" 1.5 ", true, 24))
        assertNull(FrameCycle.parseLength("0", false, 24))
        assertNull(FrameCycle.parseLength("abc", true, 24))
        assertNull(FrameCycle.parseLength("999", false, 24, maxFrames = 100))
        assertEquals("1.50", FrameCycle.secondsText(36, 24))
    }

    @Test fun cycleZonesAreFoundFromLinkedRepeats() {
        val cells = listOf(FrameCell(0, "a", 2), FrameCell(2, "b", 2), FrameCell(4, "c", 3))
        val made = FrameCycle.make(cells, setOf(0, 2), 2, 10, 1000)!!.edit
        val z = FrameCycle.zones(made.cells, made.duration)
        assertEquals(1, z.size)
        assertEquals(FrameCycle.Zone(0, 12, 4, 3, 2), z[0])
        assertEquals(listOf(4, 8), z[0].boundaries())
        // один рисунок, повторённый 3 раза
        val one = FrameCycle.make(listOf(FrameCell(0, "a", 3), FrameCell(3, "b", 0)), setOf(0), 3, 12, 1000)!!.edit
        assertEquals(listOf(FrameCycle.Zone(0, 12, 3, 4, 1)), FrameCycle.zones(one.cells, one.duration))
        // разные рисунки - зоны нет; повтор не подряд - тоже
        assertTrue(FrameCycle.zones(listOf(FrameCell(0, "a"), FrameCell(2, "b"), FrameCell(4, "c")), 8).isEmpty())
        assertTrue(FrameCycle.zones(listOf(FrameCell(0, "a"), FrameCell(2, "b"), FrameCell(5, "a")), 8).isEmpty())
        // зона считается по рисункам слоя - ничего не хранится в проекте (Undo/Redo и .tsproj показывают её сами)
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("_cycleZones.value = cycleZonesNow("))
        assertFalse(kt("domain/project/ProjectJson.kt").contains("cycleZone"))
    }

    @Test fun timelineShowsCycleZoneAndCustomLengthDialog() {
        val tl = kt("ui/timeline/TimelinePanel.kt")
        assertTrue(tl.contains("vm.cycleZones.collectAsStateWithLifecycle()"))
        assertTrue(tl.contains("CYCLE_ZONE_COLOR"))
        assertTrue(tl.contains("z.boundaries()"))
        assertTrue(tl.contains("\"Своя длина цикла…\""))
        assertTrue(tl.contains("vm.fillFrameCycleToEnd()"))
        assertTrue(tl.contains("vm.makeFrameCycleLength("))
        assertTrue(tl.contains("private fun FrameCycleDialog("))
        // прежние пункты 1/2/3 повтора на месте
        assertTrue(tl.contains("for ((n, title) in CYCLE_REPEATS)"))
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("fun frameCycleInfo(): IntArray?"))
        assertTrue(vm.contains("FrameCycle.repeatsForLength(info[0], totalFrames)"))
    }

    // ================================================================ 6. Урок 2D-контроллера: какие инструменты пишут ключи

    @Test fun eyeLessonListsTheToolsThatWorkWithThePad() {
        val t = kt("ui/projects/TutorialsScreen.kt")
        val lesson = t.substringAfter("\"2D-контроллер: живой глаз\"").substringBefore("    Tutorial(")
        assertTrue(lesson.contains("TutorialStep(\"Что работает с 2D-контроллером\""))
        for (name in listOf("«Кисть»", "«Пин»", "«Warp»", "«Перспектива»", "«Трансформ»", "«Деформация»")) assertTrue(name, lesson.contains(name))
        assertTrue("деформация рисунка - другой инструмент", lesson.contains("ключи 2D-контроллера ею не создать"))
        // каждая упомянутая кнопка подсвечивается; кисть сетки - своя цель (подпись «Кисть» есть и у кисти рисования)
        assertTrue(lesson.contains("coach = \"mesh:deform\""))
        for (label in listOf("\"Пин\"", "\"Warp\"", "\"Перспектива\"", "\"Трансформ\"", "\"Деформация\"")) assertTrue(label, lesson.contains("UiButton(") && lesson.contains(label))
        val shell = kt("ui/shell/EditorShell.kt")
        assertTrue(shell.contains("coach = Modifier.coachTarget(\"mesh:deform\")"))
        assertTrue(shell.contains(".then(coach ?: Modifier.coachTarget(title))"))
        // прежнее: 4 слоя глаза, сетка на каждый, приглашение попробовать
        assertTrue(lesson.contains("Четыре слоя глаза"))
        assertTrue(lesson.contains("Попробуйте сами"))
    }

    // ================================================================ 7. Сборка

    @Test fun docsDescribe0818() {
        fun doc(name: String) = (File("../docs/$name").takeIf { it.exists() } ?: File("docs/$name")).readText()
        for (d in listOf("CHANGELOG_RU.md", "RELEASE_NOTES_RU.md", "SPRINT_SETTINGS_RU.md")) assertTrue(d, doc(d).contains("0.8.18"))
        assertTrue(doc("testing/TESTING_GUIDE_RU.md").contains("## 153. 0.8.18"))
        assertTrue(doc("RELEASE_NOTES_RU.md").contains("Резервная копия вручную"))
    }

    @Test fun versionIs0818() {
        val g = file("build.gradle.kts").readText()
        // 0.8.19: версия растёт - проверка «не ниже 0.8.18»
        val code = Regex("versionCode = (\\d+)").find(g)!!.groupValues[1].toInt()
        assertTrue("versionCode $code", code >= 98)
        assertTrue(Regex("versionName = \"0\\.8\\.(1[89]|[2-9]\\d)\"").containsMatchIn(g) || Regex("versionName = \"0\\.(9|[1-9]\\d)\\.").containsMatchIn(g))
    }
}
