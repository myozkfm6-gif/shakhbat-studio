package com.vibetoon

import com.vibetoon.domain.paint.BrushExchange
import com.vibetoon.domain.paint.BrushExtras
import com.vibetoon.domain.paint.BrushGpu
import com.vibetoon.domain.paint.BrushMath
import com.vibetoon.domain.paint.BrushPackage
import com.vibetoon.domain.paint.BrushParamLinks
import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.paint.BrushPreset
import com.vibetoon.domain.paint.BrushPresets
import com.vibetoon.domain.paint.BrushPreviewPlan
import com.vibetoon.domain.paint.BrushQr
import com.vibetoon.domain.paint.BrushStudio
import com.vibetoon.domain.paint.DabRotation
import com.vibetoon.domain.paint.DabStroker
import com.vibetoon.domain.paint.GrainGl
import com.vibetoon.domain.paint.GrainKind
import com.vibetoon.domain.paint.GrainMode
import com.vibetoon.domain.paint.HatchMath
import com.vibetoon.domain.paint.StrokeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 0.8.19: динамика штриха как в Krita - штриховки по пути штриха (изгибаются и поворачиваются за пером, без разрывов и
 * наложений на поворотах), путь и нажим в штампах, поворот первого штампа по направлению, нажим меняет зерно и
 * непрозрачность (уголь, пастель), объём текстуры (гуашь, сухой маркер), чёрно-белый значок и облегчённый штрих
 * «Обводки», обмен кистями с новыми полями, пробелы в текстах уроков.
 */
class Release0819Test {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun kt(path: String) = file("src/main/java/com/vibetoon/$path").readText()
    private fun cpp(path: String) = file("src/main/cpp/$path").readText()
    private fun p(id: String) = BrushPresets.byId(id)!!.params
    private val S = DabStroker.STRIDE

    private fun strokeOf(q: BrushParams, pts: List<FloatArray>, pen: Boolean = false): FloatArray {
        val s = DabStroker(q)
        s.seed(7)
        s.pressureInput = pen
        val out = ArrayList<Float>()
        fun put(a: FloatArray) { for (v in a) out += v }
        put(s.begin(pts[0][0], pts[0][1], pts[0][2]))
        for (i in 1 until pts.size) put(s.add(pts[i][0], pts[i][1], pts[i][2]))
        put(s.end())
        return out.toFloatArray()
    }

    private fun line(x0: Float, y0: Float, dx: Float, dy: Float, n: Int, pr: (Int) -> Float = { 1f }) =
        (0..n).map { floatArrayOf(x0 + dx * it, y0 + dy * it, pr(it)) }

    /** Дуга окружности (центр [c], радиус [r]) от угла 0 до [sweep] точками пера через ~4 px. */
    private fun arc(c: Float, r: Float, sweep: Float, pr: Float = 1f): List<FloatArray> {
        val n = (sweep * r / 4f).roundToInt()
        return (0..n).map { val t = sweep * it / n; floatArrayOf(c + r * cos(t), c + r * sin(t), pr) }
    }

    private fun wrap(a: Float): Float { var v = a; while (v > PI) v -= (2 * PI).toFloat(); while (v < -PI) v += (2 * PI).toFloat(); return v }

    // ================================================================ 1. Штриховки и волокна - по пути штриха

    @Test fun hatchesAndStreaksUseStrokeSpaceModes() {
        assertEquals(GrainGl.GL_HATCH_ALONG, GrainGl.mode(p("hline")))
        assertEquals(GrainGl.GL_HATCH_ACROSS, GrainGl.mode(p("vline")))
        assertEquals(GrainGl.GL_HATCH_CROSS, GrainGl.mode(p("crosshatch")))
        assertEquals(GrainGl.GL_RIBBON, GrainGl.mode(p("dry_marker")))   // 0.8.20: квадратный маркер - лента
        assertEquals(GrainGl.GL_STROKE, GrainGl.mode(p("gouache")))
        for (id in listOf("hline", "vline", "crosshatch")) {
            assertTrue(id, GrainGl.isHatch(p(id)))
            assertTrue(id, GrainGl.usesAux(p(id)))
            // штриховка - по траектории, а не неподвижной текстурой под штрихом
            assertEquals(id, DabRotation.TRAJECTORY, p(id).rotation)
            assertEquals(id, GrainMode.MOVING, p(id).grainMode)
            val g = BrushGpu.pack(p(id), emptyMap())!!
            assertEquals(1f, g.ext[BrushGpu.AUX], 0f)
            assertEquals(p(id).spacing, g.ext[BrushGpu.HATCH_SPACING], 0f)
        }
        // карандаш, скринтон и кисти без зерна - как раньше, без пути в штампах
        assertFalse(GrainGl.usesAux(p("pencil")))
        assertFalse(GrainGl.isHatch(p("pencil")))
        assertFalse(GrainGl.usesAux(BrushParams()))
        // разброс цвета занимает поля штампа - режимы 0.8.18
        val jit = p("crosshatch").let { it.copy(ext = it.ext.copy(jitterBrightness = 0.2f)) }
        assertEquals(GrainGl.GL_FIXED, GrainGl.mode(jit))
        assertFalse(GrainGl.usesAux(jit))
    }

    @Test fun dabsCarryPathLengthAndPressure() {
        val q = p("hline")
        val d = strokeOf(q, line(20f, 200f, 5f, 0f, 120) { 0.2f + 0.8f * it / 120f }, pen = true)
        val n = d.size / S
        assertTrue(n > 20)
        assertEquals(0f, d[DabStroker.ARC], 1e-3f)
        for (i in 1 until n) {
            val dist = hypot(d[i * S] - d[(i - 1) * S], d[i * S + 1] - d[(i - 1) * S + 1])
            val da = d[i * S + DabStroker.ARC] - d[(i - 1) * S + DabStroker.ARC]
            assertEquals("путь штриха = расстояние между штампами ($i)", dist, da, 0.05f)
        }
        val p0 = d[DabStroker.PRESSURE]; val p1 = d[(n - 1) * S + DabStroker.PRESSURE]
        assertTrue("нажим в штампе: $p0 -> $p1", p0 < 0.35f && p1 > 0.85f)
        // разброс цвета - поля HUE/SAT по-прежнему сдвиги цвета
        val hsv = q.copy(ext = q.ext.copy(jitterHue = 0.5f))
        val h = strokeOf(hsv, line(20f, 200f, 5f, 0f, 60))
        assertTrue((0 until h.size / S).any { h[it * S + DabStroker.HUE] < 0f })
        // кисть без зерна - поля нулевые (штрих как в прежних версиях)
        val pen = strokeOf(p("pen"), line(20f, 200f, 5f, 0f, 60))
        for (i in 0 until pen.size / S) assertEquals(0f, pen[i * S + DabStroker.HUE], 0f)
    }

    @Test fun firstDabFacesTheStrokeDirection() {
        // штрих вниз: раньше первый штамп был повёрнут на 0 (поперечный «кусок» в начале штриховки и маркера)
        for (id in listOf("hline", "vline", "crosshatch", "dry_marker", "gouache")) {
            val d = strokeOf(p(id), line(100f, 10f, 0f, 6f, 40))
            assertEquals(id, (PI / 2).toFloat(), d[DabStroker.ROT], 0.03f)
        }
        // первый штамп ждёт направления, но тап по-прежнему рисует точку
        val s = DabStroker(p("hline"))
        assertEquals(0, s.begin(50f, 50f, 1f).size)
        assertEquals(S, s.end().size)
        // кисть без поворота по траектории - штамп сразу (тап без задержки)
        assertEquals(S, DabStroker(p("pen")).begin(50f, 50f, 1f).size)
    }

    @Test fun rotationFollowsTheCurveSmoothly() {
        val q = p("hline")
        val r = 100f
        val d = strokeOf(q, arc(150f, r, 4.5f))
        val n = d.size / S
        val step = HatchMath.step(q.size / 2f, q.spacing)
        var worst = 0f
        for (i in 2 until n - 1) worst = maxOf(worst, abs(wrap(d[i * S + DabStroker.ROT] - d[(i - 1) * S + DabStroker.ROT])))
        // поворот меняется на угол дуги между штампами, без скачков на событиях пера (лесенка у сплющенных кистей)
        assertTrue("скачок поворота $worst при ${step / r}", worst <= 1.6f * step / r + 0.02f)
    }

    // 0.8.20: геометрия штриховок 0.8.19 (свой кусок узора на каждый штамп) заменена лентой связанных штампов -
    // непрерывность «═» на поворотах, «║» ровно по разу, изгиб сетки и нажим проверяет Release0820Test (HatchMath 0.8.20)

    // ================================================================ 2. Нажим и объём: уголь, пастель, гуашь, сухой маркер

    @Test fun charcoalAndPastelReactToPressure() {
        for (id in listOf("charcoal", "chalk")) {
            val q = p(id)
            assertTrue(id, q.ext.pressureGrain >= 0.8f)
            assertTrue(id, q.ext.pressureOpacity > 0f)
            assertTrue("$id: штампы несут нажим", GrainGl.usesAux(q))
            val g = BrushGpu.pack(q, emptyMap())!!
            assertEquals(q.ext.pressureGrain, g.ext[BrushGpu.PRESSURE_GRAIN], 0f)
            fun flow(pr: Float) = strokeOf(q, line(20f, 100f, 4f, 0f, 60) { pr }, pen = true).let { d -> (0 until d.size / S).map { d[it * S + DabStroker.FLOW] }.average() }
            assertTrue("$id: слабый нажим - прозрачнее", flow(0.15f) < flow(1f) * 0.8)
            // ластик той же кисти: нажим -> зерно выключен
            assertEquals(0f, BrushGpu.pack(q.copy(mode = StrokeMode.ERASE), emptyMap())!!.ext[BrushGpu.PRESSURE_GRAIN], 0f)
        }
        // 0.8.20: уголь больше не копит краску «поверх» (повторные штампы закрашивали просветы зерна - «акрил»): максимум,
        // плотность - от нажима; см. Release0820Test.charcoalIsCrumblyNotFlat
    }

    @Test fun gouacheAndDryMarkerHaveTextureVolume() {
        for (id in listOf("gouache", "dry_marker")) {
            val q = p(id)
            assertTrue(id, q.ext.grainShade > 0.4f)
            assertEquals(id, GrainKind.STREAKS, q.grain)
            val g = BrushGpu.pack(q, emptyMap())!!
            assertEquals(q.ext.grainShade, g.ext[BrushGpu.GRAIN_SHADE], 0f)
            assertEquals(0f, BrushGpu.pack(q.copy(mode = StrokeMode.ERASE), emptyMap())!!.ext[BrushGpu.GRAIN_SHADE], 0f)
        }
        // гуашь - плотная (основа прежняя)
        assertTrue(p("gouache").opacity >= 0.99f && p("gouache").flow >= 0.99f)
        // сухой маркер - мягкие волокна без контрастных полос и сглаженный край
        assertTrue(p("dry_marker").grainContrast < 1f)
        assertTrue(p("dry_marker").hardness < 0.9f)
        assertTrue(p("dry_marker").roundness < 0.6f)
        // объём включён только у кисти с зерном: у кисти без зерна ничего не уходит в GPU
        assertNull(BrushGpu.pack(BrushParams(ext = BrushExtras(grainShade = 0.8f)), emptyMap()))
    }

    @Test fun shaderImplementsStrokeSpaceHatchesAndVolume() {
        val paint = cpp("render/Paint.cpp")
        val frag = paint.substringAfter("const char* kDabFrag").substringBefore(")\";")
        val vert = paint.substringAfter("const char* kDabVert").substringBefore(")\";")
        assertTrue(frag.contains("ribbonPattern"))   // 0.8.20: штриховки - лента (было uGrainMode >= 6 на штамп)
        assertTrue(frag.contains("uGrainMode == 5"))
        assertTrue(frag.contains("mix(g, 1.0, uGrainShade)"))
        assertTrue(frag.contains("uPressureGrain"))
        // 0.8.20: квад штриховки по своему отрезку (uHatchQuad) заменён куском ленты между соседними штампами
        assertTrue(vert.contains("uLink") && !vert.contains("uHatchQuad"))
        // зарезервированные слова GLSL ES не используются как имена (шейдер не собрался бы на устройстве)
        val reserved = Regex("\\b(?:float|int|vec2|vec3|vec4|bool)\\s+(half|fixed|input|output|filter|sample|common|partition|active|long|short|double|unsigned|cast|namespace|using|external|interface|public|static|extern|inline|class|union|enum|typedef|template|this|goto|sizeof|packed|superp)\\b")
        for (src in listOf(frag, vert)) assertNull(reserved.find(src)?.value, reserved.find(src))
        val policy = cpp("render/BrushExtPolicy.h")
        for (s in listOf("kAux", "kPressureGrain", "kGrainShade", "kHatchSpacing", "effectiveGrainMode", "grainAlpha", "grainTone"))
            assertTrue(s, policy.contains(s))
        assertTrue(BrushGpu.COUNT >= 20)   // 0.8.20: + BRUSH_RADIUS
    }

    // ================================================================ 3. «Обводка»: чёрно-белый значок, легче штрих

    @Test fun outlineMenuPreviewIsBlackAndWhite() {
        val o = p("outline")
        val c = BrushPreviewPlan.previewRgb(o)
        assertEquals(c[0], c[1], 0f); assertEquals(c[1], c[2], 0f)
        assertTrue("заливка светло-серая: ${c[0]}", c[0] in 0.8f..0.95f)
        val g = BrushGpu.pack(o, emptyMap())!!
        val pg = BrushPreviewPlan.previewGpu(o, g)!!
        assertEquals("кайма значка чёрная", 1f, pg.ext[BrushGpu.OUTLINE_DARK], 0f)
        assertEquals("кайма на холсте не меняется", BrushGpu.DEFAULT_OUTLINE_DARK, g.ext[BrushGpu.OUTLINE_DARK], 0f)
        // остальные кисти - чёрный мазок, те же параметры GPU
        assertEquals(0f, BrushPreviewPlan.previewRgb(p("pencil")).sum(), 0f)
        val gg = BrushGpu.pack(p("gouache"), emptyMap())
        assertSame(gg, BrushPreviewPlan.previewGpu(p("gouache"), gg))
        assertEquals(0f, BrushPreviewPlan.previewRgb(o.copy(mode = StrokeMode.ERASE)).sum(), 0f)
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("BrushPreviewPlan.previewGpu(p, gpuFor(p))"))
    }

    @Test fun outlineStrokeIsLighterButEdgeStaysSmooth() {
        val o = p("outline")
        assertEquals(BrushPresets.OUTLINE_SPACING, o.spacing, 0f)
        val fast = line(10f, 300f, 40f, 0f, 50)   // быстрый штрих пером: 40 px между событиями
        val now = strokeOf(o, fast).size / S
        val before = strokeOf(o.copy(spacing = 0.06f), fast).size / S
        assertTrue("штампов $now против $before (0.8.18)", now <= before * 0.65f)
        // 0.8.20: край гладкий при любом шаге - штампы соединены капсулами (поле расстояния до отрезка, без волн
        // объединения кругов); проверка волны s^2/(8r) больше не нужна, шаг 0.3 - Release0820Test
        assertTrue(GrainGl.linked(o))
    }

    // ================================================================ 4. Обмен кистями: QR, файл, конструктор

    private fun tuned(pr: BrushPreset) = pr.params.copy(ext = pr.params.ext.copy(pressureGrain = 0.35f, grainShade = 0.6f))

    private fun assertSameBrush(msg: String, a: BrushParams, b: BrushParams) {
        assertEquals(msg, a.copy(presetId = "x"), b.copy(presetId = "x"))
    }

    @Test fun allBrushesSurviveFileAndPrefsExchangeWithNewFields() {
        val list = BrushPresets.allBrushes().mapIndexed { i, pr -> BrushPreset("user_${i + 1}", pr.title, tuned(pr)) }
        for (text in listOf(BrushExchange.encode(list), BrushExchange.encode(list, emptyMap(), embedBuiltins = false))) {
            val back = BrushExchange.decodeFull(text)
            assertNull(back.error)
            assertEquals(list.size, back.items.size)
            for ((a, b) in list.zip(back.items)) assertSameBrush(a.title, a.params, b.params)
        }
        val pkg = BrushPackage.read(BrushPackage.export(list, emptyMap()))
        assertNull(pkg.error)
        for ((a, b) in list.zip(pkg.items)) assertSameBrush("vtbrush ${a.title}", a.params, b.params)
        // пресеты без правок - тоже (новые поля по умолчанию не пишутся, старые файлы читаются как раньше)
        val plain = BrushPresets.allBrushes().mapIndexed { i, pr -> BrushPreset("user_${i + 1}", pr.title, pr.params) }
        for ((a, b) in plain.zip(BrushExchange.decodeFull(BrushExchange.encode(plain)).items)) assertSameBrush(a.title, a.params, b.params)
        assertFalse(BrushExchange.encode(listOf(BrushPreset("user_1", "a", BrushParams()))).contains("pressureGrain"))
    }

    @Test fun everyBrushSurvivesQrWithNewFields() {
        for (pr in BrushPresets.allBrushes()) {
            val src = BrushPreset("user_1", pr.title, tuned(pr))
            val enc = BrushQr.encode(src, emptyMap())
            assertNotNull(pr.id, enc)
            val q = BrushQr.decode(enc!!.text, emptySet(), emptyMap())
            assertTrue("${pr.id}: ${BrushQr.report(q)}", q.ok)
            assertSameBrush("QR ${pr.id}", src.params, q.result!!.items.single().params)
        }
    }

    @Test fun qrKeepsBuiltinTipAndStaysReadableByOlderVersions() {
        for (id in listOf("gouache", "charcoal", "highlighter")) {
            val src = BrushPresets.byId(id)!!
            val tip = src.params.ext.tipId!!
            val enc = BrushQr.encode(BrushPreset("user_1", src.title, src.params), emptyMap())!!
            val root = com.vibetoon.domain.project.MiniJson.parse(BrushQr.unpack(enc.text)!!) as Map<*, *>
            val ext = ((root["p"] as Map<*, *>)["ext"] as Map<*, *>)
            val sentTip = ext["tip"] as String
            val tx = (root["tx"] as? Map<*, *>).orEmpty()
            // старая версия: картинка кончика в QR под тем id, на который ссылается кисть
            assertTrue("$id: картинка кончика в QR", sentTip in tx.keys)
            if (sentTip != tip) assertEquals("$id: ключ встроенного кончика", tip, (root[BrushQr.BUILTIN_KEY] as Map<*, *>)[sentTip])
            // новая версия: встроенный кончик в полном размере, лишняя текстура не сохраняется
            val q = BrushQr.decode(enc.text, emptySet(), emptyMap())
            assertTrue(BrushQr.report(q), q.ok)
            assertEquals(id, tip, q.result!!.items.single().params.ext.tipId)
            assertTrue(id, q.result!!.textures.isEmpty())
            assertTrue(id, q.missingTextures.isEmpty())
        }
    }

    @Test fun studioSavesVariantsWithNewFieldsAndSanitizesGarbage() {
        val src = BrushPresets.byId("charcoal")!!
        val draft = BrushPreset(BrushExchange.ID_PREFIX, "Мой уголь", tuned(src))
        val r = BrushStudio.save(emptyList(), emptyMap(), draft, emptyMap())
        assertNull(r.error)
        val saved = r.list.first { it.id == r.selected }
        assertEquals(0.35f, saved.params.ext.pressureGrain, 0f)
        assertEquals(0.6f, saved.params.ext.grainShade, 0f)
        // вариант той же кисти - отдельная запись, исходная не меняется
        val variant = BrushPreset(BrushExchange.ID_PREFIX, "Мой уголь 2", saved.params.copy(ext = saved.params.ext.copy(pressureGrain = 1f)))
        val r2 = BrushStudio.save(r.list, r.textures, variant, emptyMap())
        assertNull(r2.error)
        assertEquals(2, r2.list.size)
        assertEquals(0.35f, r2.list.first { it.id == saved.id }.params.ext.pressureGrain, 0f)
        // мусор из файла не ломает кисть
        val s = BrushExtras.sanitize(BrushExtras(pressureGrain = Float.NaN, grainShade = 7f))
        assertEquals(0f, s.pressureGrain, 0f)
        assertEquals(1f, s.grainShade, 0f)
        val bad = BrushExchange.encode(listOf(saved)).replace("\"pressureGrain\":0.35", "\"pressureGrain\":\"abc\"")
        val back = BrushExchange.decodeFull(bad).items.single()
        assertTrue(back.params.ext.pressureGrain in 0f..1f)
        // конструктор: ползунки есть и объясняют, когда не действуют
        val dlg = kt("ui/shell/BrushStudioDialog.kt")
        assertTrue(dlg.contains("Param(\"Нажим → зерно\""))
        assertTrue(dlg.contains("Param(\"Объём текстуры\""))
        assertEquals(BrushParamLinks.NEED_GRAIN, BrushParamLinks.inactive(BrushParamLinks.Key.GRAIN, BrushParams(), emptySet(), true))
        assertNull(BrushParamLinks.inactive(BrushParamLinks.Key.GRAIN, p("charcoal"), emptySet(), true))
    }

    // ================================================================ 5. Тексты уроков: пробелы и знаки

    private val lit = Regex("\"((?:[^\"\\\\\\n]|\\\\.)*)\"")

    /** Строковые литералы с кириллицей (склеенные через + - одной строкой) и части склейки. */
    private fun ruLiterals(src: String): List<Pair<String, List<String>>> =
        Regex("\"(?:[^\"\\\\\\n]|\\\\.)*\"(?:\\s*\\+\\s*\"(?:[^\"\\\\\\n]|\\\\.)*\")*").findAll(src).map { m ->
            val parts = lit.findAll(m.value).map { it.groupValues[1] }.toList()
            parts.joinToString("") to parts
        }.filter { Regex("[А-Яа-яЁё]").containsMatchIn(it.first) }.toList()

    @Test fun tutorialRussianTextsHaveCleanSpacing() {
        val src = kt("ui/projects/TutorialsScreen.kt")
        val rules = listOf(
            "двойной пробел" to Regex("\\S  +\\S"),
            "пробел перед знаком" to Regex("\\s[,;:!?»)]|\\s\\.(?![a-z])"),
            "нет пробела после знака" to Regex("[а-яёa-z)»][,;:!?][А-Яа-яЁёA-Za-z«(]"),
            "нет пробела после точки" to Regex("[а-яё»)]\\.[А-ЯЁ«]"),
            "пробел после «" to Regex("«\\s"),
            "нет пробела перед «" to Regex("[А-Яа-яЁёA-Za-z0-9]«"),
            "нет пробела после »" to Regex("»[А-Яа-яЁёA-Za-z0-9]"),
            "склейка слов" to Regex("[а-яё][А-ЯЁ][а-яё]"),
            "дефис вместо тире" to Regex("[а-яё] -[а-яё]|[а-яё]- [а-яё]"),
            "пробел в начале или конце" to Regex("^\\s|\\s$"),
            "стрелка без пробелов" to Regex("\\S→|→\\S"),
        )
        val bad = ArrayList<String>()
        for ((s, parts) in ruLiterals(src)) {
            for ((name, rx) in rules) rx.find(s)?.let { bad += "$name: …${s.substring(maxOf(0, it.range.first - 20), minOf(s.length, it.range.last + 20))}…" }
            for ((a, b) in parts.zipWithNext()) {
                if (a.isNotEmpty() && b.isNotEmpty() && a.last().isLetterOrDigit() && b.first().isLetterOrDigit()) bad += "склейка частей: ${a.takeLast(20)}|${b.take(20)}"
                if (a.isNotEmpty() && b.isNotEmpty() && a.last() in ".,;:!?" && b.first().isLetter()) bad += "нет пробела на стыке: ${a.takeLast(20)}|${b.take(20)}"
            }
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    private fun res(dir: String): Map<String, String> {
        val s = file("src/main/res/$dir/strings.xml").readText()
        return Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL).findAll(s).associate { m ->
            m.groupValues[1] to m.groupValues[2].replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&")
                .replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n")
        }
    }

    @Test fun tutorialTranslationsHaveCleanSpacing() {
        val tut = ruLiterals(kt("ui/projects/TutorialsScreen.kt")).map { it.first }.toSet()
        val ru = res("values")
        val keys = ru.filter { it.value in tut }.keys
        assertTrue("тексты уроков в ресурсах: ${keys.size}", keys.size > 500)
        val en = listOf(
            "double space" to Regex("\\S  +\\S"),
            "space before punctuation" to Regex("\\s[,;:!?)](?!\\w)|\\s\\.(?![a-z.])"),
            "no space after punctuation" to Regex("[a-z)][,;!?][A-Za-z(]"),
            "no space after period" to Regex("[a-z)]\\.[A-Z]"),
            "edge space" to Regex("^\\s|\\s$"),
            "arrow" to Regex("\\S→|→\\S"),
            "cyrillic" to Regex("[А-Яа-яЁё]"),
        )
        val cjk = listOf(
            "double space" to Regex("\\S  +\\S"),
            "space around full-width punctuation" to Regex(" [，。；：！？、」）]|[，。；：！？、「（] "),
            "edge space" to Regex("^\\s|\\s$"),
            "cyrillic" to Regex("[А-Яа-яЁё]"),
        )
        val bad = ArrayList<String>()
        for ((dir, rules) in listOf("values-en" to en, "values-zh-rCN" to cjk, "values-ja" to cjk)) {
            val t = res(dir)
            for (k in keys) {
                val v = t[k] ?: run { bad += "$dir: нет перевода $k"; null } ?: continue
                for ((name, rx) in rules) rx.find(v)?.let { bad += "$dir $k: $name: …${v.substring(maxOf(0, it.range.first - 20), minOf(v.length, it.range.last + 20))}…" }
            }
        }
        assertTrue(bad.take(30).joinToString("\n"), bad.isEmpty())
    }

    @Test fun i18nTableIsSplitBelowTheJvmMethodLimit() {
        // один mapOf(...) на 3873 строки не собирался: предел JVM 64 КБ на метод (MethodTooLargeException в <clinit>)
        val table = kt("ui/i18n/I18nTable.kt")
        val blocks = Regex("arrayOf\\(\\n((?:    .*\\n)*?)\\)").findAll(table).map { it.groupValues[1].lines().count { l -> l.contains(" to R.string.") } }.toList()
        assertTrue("кусков: ${blocks.size}", blocks.size >= 2)
        assertTrue("самый большой кусок: ${blocks.max()}", blocks.max() <= 500)
        assertFalse("нет одного огромного mapOf", table.contains("= mapOf(\n"))
        val rows = Regex("\" to R\\.string\\.").findAll(table).count()
        assertEquals("все строки и шаблоны в кусках", rows, blocks.sum())
        assertTrue(rows > 3800)
        val gen = file("../tools/i18n/gen.py").takeIf { it.exists() } ?: File("tools/i18n/gen.py")
        assertTrue(gen.readText().contains("CHUNK = 400"))
    }

    // ================================================================ 6. Оптимизации прежних версий на месте

    @Test fun earlierOptimizationsAreKept() {
        // формат штампа не меняется (9 чисел): JNI, буферы и тесты прежних версий
        assertEquals(9, DabStroker.STRIDE)
        assertTrue(cpp("render/Renderer.h").contains("kDabStride = 9"))
        // «нет штампов» - общий пустой массив (0.8.0)
        val s = DabStroker(p("hline"))
        assertSame(DabStroker.NO_DABS, s.begin(1f, 1f, 1f))
        assertSame(DabStroker.NO_DABS, s.add(1.1f, 1f, 1f))
        // кэш текстур зерна (0.8.18), шаг по длине пути, полоса штампов у зерна с разбросом цвета
        val vm = kt("ui/MainViewModel.kt")
        assertEquals(5, Regex("GrainGl\\.mode\\(").findAll(vm).count())
        // процедурная штриховка не берёт текстуру зерна и рисует только свой отрезок пути (меньше фрагментов)
        assertTrue(HatchMath.halfWidth(35f, 1f) < 35f + 2f)   // 0.8.20: полуширина ленты вместо квада штампа
    }

    // ================================================================ 7. Сборка

    @Test fun docsDescribe0819() {
        fun doc(name: String) = (File("../docs/$name").takeIf { it.exists() } ?: File("docs/$name")).readText()
        for (d in listOf("CHANGELOG_RU.md", "RELEASE_NOTES_RU.md", "SPRINT_SETTINGS_RU.md")) assertTrue(d, doc(d).contains("0.8.19"))
        assertTrue(doc("testing/TESTING_GUIDE_RU.md").contains("## 154. 0.8.19"))
        assertTrue(doc("RELEASE_NOTES_RU.md").contains("Резервная копия вручную"))
    }

    @Test fun versionIs0819() {
        val g = file("build.gradle.kts").readText()
        val code = Regex("versionCode = (\\d+)").find(g)!!.groupValues[1].toInt()
        assertTrue("versionCode $code", code >= 99)
        assertTrue(Regex("versionName = \"0\\.8\\.(19|[2-9]\\d)\"").containsMatchIn(g) || Regex("versionName = \"0\\.(9|[1-9]\\d)\\.").containsMatchIn(g))
    }
}
