package com.vibetoon

import com.vibetoon.domain.anim.ContourStyle
import com.vibetoon.domain.tutorial.CoachScroll
import com.vibetoon.domain.tutorial.CurveCoach
import com.vibetoon.domain.ui.CurveEditorLayout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.7.6: финальный проход цикла 0.6.1–0.7.6.
 *  1. «Контурный градиент»: переходы своих цветов (2–5, «Волной» и «По очереди») и смешение с рисунком - в OKLab /
 *     OKLCh: без потемнения, грязи, серого и чёрного на стыках (красный↔зелёный, фиолетовый↔зелёный); шейдер и Kotlin
 *     считают одинаково (холст, Play, скраббинг и экспорт - один шейдер).
 *  2. Окно графика: смена свойства и вкладки не пересоздаёт окно и не меняет его высоту - экран не прыгает.
 *  3. Уроки: связанные усики и форма узла, настройка цикла, кривые отдельных свойств; переводы, версия и документы.
 */
class Release076Test {

    private fun src(path: String) = File("src/main/java/com/vibetoon/$path").readText()
    private fun cpp(path: String) = File("src/main/cpp/$path").readText()
    private val shader by lazy { cpp("render/Renderer.cpp").let { r -> r.substring(r.indexOf("const char* kFragFx"), r.indexOf(")\";", r.indexOf("const char* kFragFx"))) } }

    private fun lab(rgb: FloatArray) = ContourStyle.Ok.lab(rgb)
    private fun light(rgb: FloatArray) = lab(rgb)[0]
    private fun chroma(rgb: FloatArray) = lab(rgb).let { kotlin.math.hypot(it[1], it[2]) }
    private fun hex(c: Int) = ContourStyle.rgbOf(c)

    /** Все цвета перехода [a] -> [b] (доля своего цвета 0..1 из [n] цветов палитры). */
    private fun transition(colors: List<Int>, from: Int, steps: Int = 64): List<FloatArray> {
        val n = colors.size
        return (0..steps).map { ContourStyle.mixCustom(colors, (from + it / steps.toFloat()) / n) }
    }

    // ---------------------------------------------------------------- 1. Контурный градиент: смешение цветов

    @Test fun redGreenAndPurpleGreenStayBrightAndColourful() {
        // пары из жалобы (скриншоты 0.7.5) и другие «трудные» пары - дополнительные и далёкие по кругу цвета
        val pairs = listOf(0xFF0000 to 0x00FF00, 0xFF00FF to 0x00FF00, 0x8000FF to 0x00FF00, 0x7F00FF to 0x00C000,
            0xFF0000 to 0x0000FF, 0xFFFF00 to 0x0000FF, 0x00FFFF to 0xFF0000, 0xFF8000 to 0x0080FF)
        for ((a, b) in pairs) {
            val A = hex(a); val B = hex(b)
            val minL = minOf(light(A), light(B)); val minC = minOf(chroma(A), chroma(B))
            for (c in transition(listOf(a, b), 0)) {
                val tag = "%06X->%06X %s".format(a, b, c.joinToString { "%.2f".format(it) })
                assertTrue("не темнее концов: $tag", light(c) >= minL - 2e-3f)
                assertTrue("не чёрный: $tag", c.max() > 0.5f)
                assertTrue("не серый и не грязный: $tag", ContourStyle.Ok.saturation(c) > 0.45f && chroma(c) > minC * 0.3f)
            }
        }
        // прежнее смешение в sRGB давало на середине именно это: оливковый 0.5/0.5/0 и серый 0.5/0.5/0.5
        assertTrue(light(floatArrayOf(0.5f, 0.5f, 0f)) < light(hex(0xFF0000)))
        assertEquals(0f, ContourStyle.Ok.saturation(floatArrayOf(0.5f, 0.5f, 0.5f)), 1e-6f)
    }

    @Test fun hueTravelsTheShortArcAndEndsExactly() {
        // красный -> зелёный: через оранжевый и жёлтый (красный и зелёный каналы, без синего), а не через оливковый
        // 0.7.7: середина перехода - 0.8 доли (первые ContourStyle.HOLD доли цвет чистый)
        val mid = ContourStyle.mixCustom(listOf(0xFF0000, 0x00FF00), 0.4f)
        assertTrue(mid[0] > 0.6f && mid[1] > 0.45f && mid[2] < 0.2f)
        // фиолетовый -> зелёный: через синий и бирюзовый (зелёный и синий каналы), без серого
        val pg = ContourStyle.mixCustom(listOf(0x8000FF, 0x00FF00), 0.4f)
        assertTrue(pg[1] > 0.4f && pg[2] > 0.4f && pg[0] < 0.3f)
        // каждый цвет в начале своей доли - ровно он сам (палитра читается)
        val cs = listOf(0xFF0000, 0x00FF00, 0x8000FF, 0xFFFF00, 0x00FFFF)
        for (n in 2..5) {
            val pal = cs.take(n)
            for (i in 0 until n) assertArrayEquals("цвет ${i + 1} из $n", hex(pal[i]), ContourStyle.mixCustom(pal, i / n.toFloat()), 1e-4f)
            // круг без шва: последний цвет переходит в первый
            assertArrayEquals(ContourStyle.mixCustom(pal, 0f), ContourStyle.mixCustom(pal, 1f), 1e-5f)
        }
    }

    @Test fun transitionsAreSmoothForTwoToFiveColours() {
        val cs = listOf(0xFF0000, 0x00FF00, 0xFF00FF, 0x0000FF, 0xFFFF00)
        for (n in 2..5) {
            val pal = cs.take(n)
            var prev = ContourStyle.mixCustom(pal, 0f)
            for (k in 1..4000) {
                val c = ContourStyle.mixCustom(pal, k / 4000f)
                // разница на глаз (расстояние OKLab): у канала около нуля sRGB-кривая крутая, сравнивать каналы нечестно
                val la = lab(c); val lp = lab(prev)
                val d = kotlin.math.sqrt((0..2).sumOf { ((la[it] - lp[it]) * (la[it] - lp[it])).toDouble() }).toFloat()
                assertTrue("без скачков ($n цветов, t=${k / 4000f}): $d", d < 0.02f)
                prev = c
            }
        }
    }

    @Test fun waveAndSequenceFlowsUseTheSameCleanMix() {
        val pal = listOf(0xFF0000, 0x00FF00)
        // «Волной» - цвет зависит от угла, «По очереди» - весь контур одного цвета; оба берут цвет из mixCustom
        for (flow in listOf(ContourStyle.FLOW_WAVE, ContourStyle.FLOW_SEQUENCE)) for (k in 0..40) {
            val t = ContourStyle.paletteT(flow, k / 40f, 1f, 0.1f, 0.5f, k * 0.07f)
            val c = ContourStyle.mixCustom(pal, t)
            assertTrue("flow $flow: не темнее красного", light(c) >= light(hex(0xFF0000)) - 2e-3f)
        }
    }

    @Test fun edgeMixWithDrawingHasNoDarkRing() {
        // «Внутри»: цвет рисунка смешивается с цветом палитры у края - без провала яркости между ними
        val pairs = listOf(floatArrayOf(1f, 0f, 0f) to floatArrayOf(0f, 1f, 0f), floatArrayOf(1f, 1f, 1f) to floatArrayOf(0.5f, 0f, 1f),
            floatArrayOf(0.1f, 0.6f, 0.3f) to floatArrayOf(1f, 0f, 1f))
        for ((a, b) in pairs) {
            assertArrayEquals(a, ContourStyle.mixEdge(a, b, 0f), 1e-6f)
            assertArrayEquals(b, ContourStyle.mixEdge(a, b, 1f), 1e-6f)
            for (k in 1..19) {
                val c = ContourStyle.mixEdge(a, b, k / 20f)
                val la = light(a); val lb = light(b)
                val want = la + (lb - la) * k / 20f
                assertEquals("яркость идёт ровно", want, light(c), 0.02f)
            }
        }
        // чёрно-белый и тёмные цвета не уходят в чёрный раньше времени
        val g = ContourStyle.mixEdge(floatArrayOf(0f, 0f, 0f), floatArrayOf(1f, 1f, 1f), 0.5f)
        assertEquals(0.5f, light(g), 0.01f)
    }

    @Test fun outOfGamutKeepsLightnessInsteadOfClipping() {
        // яркий оттенок вне охвата экрана: уменьшается насыщенность, яркость та же (обрезка каналов темнила)
        val l = floatArrayOf(0.75f, 0.2f, 0.2f)
        val c = ContourStyle.Ok.rgb(l)
        assertTrue(c.all { it in 0f..1f })
        assertEquals(0.75f, light(c), 0.01f)
        // цвет в охвате возвращается без изменений
        for (h in listOf(0xFF0000, 0x00FF00, 0x0000FF, 0xFFFFFF, 0x123456)) assertArrayEquals(hex(h), ContourStyle.Ok.rgb(lab(hex(h))), 5e-3f)
    }

    @Test fun shaderMirrorsKotlinMath() {
        for (s in listOf("vec3 okLab(vec3 rgb)", "vec3 okRgb(vec3 lab)", "vec3 okLinRgb(vec3 lab)", "vec3 okMixHue(vec3 c0, vec3 c1, float w)",
            "vec3 okMix(vec3 c0, vec3 c1, float w)", "return okMixHue(fxCustomColor(i), fxCustomColor(j), w);"))
            assertTrue("шейдер: $s", shader.contains(s))
        assertFalse("прежний sRGB mix своих цветов убран", shader.contains("mix(fxCustomColor(i), fxCustomColor(j)"))
        val m27 = shader.substring(shader.indexOf("} else if (uMode == 27)"), shader.indexOf("} else if (uMode == 28)"))
        assertTrue("внутри: смешение с рисунком в OKLab", m27.contains("okMix(unpre(c), pal, edge * str)"))
        // 0.7.3 / 0.6.4: сторона, «По очереди», «Снаружи» под рисунком и готовые палитры не тронуты
        assertTrue(m27.contains("int side = int(clamp(floor(uP2.x + 0.5), 0.0, 2.0));") && m27.contains("float t = uP2.y > 0.5 ? spin :"))
        assertTrue(m27.contains("inner = inner + vec4(pal * wo, wo) * (1.0 - inner.a);") && m27.contains("(pm == 5 && cn >= 2) ? fxCustom(t, cn)"))
        assertTrue(shader.contains("vec3 fxPalette(float t, int m)"))
        // одни и те же коэффициенты OKLab в шейдере и в Kotlin
        val kt = src("domain/anim/ContourStyle.kt")
        for (k in listOf("0.4122214708", "0.2104542553", "1.9779984951", "0.3963377774", "4.0767416621", "0.7034186147", "1.7076147010"))
            assertTrue("коэффициент $k", shader.contains(k) && kt.contains(k))
        assertTrue(shader.contains("1.0 / 2.2") && kt.contains("1.0 / 2.2"))
        // охват: к серому той же яркости, без итераций (бинарный поиск по насыщенности давал скачки у синего угла)
        assertTrue(shader.contains("float g = lab.x * lab.x * lab.x;") && kt.contains("val g = L * L * L"))
    }

    // ---------------------------------------------------------------- 2. Окно графика без прыжков

    @Test fun channelSwitchKeepsTheSameDialog() {
        val main = src("ui/MainScreen.kt")
        assertFalse("окно графика не пересоздаётся по свойству", main.contains("key(curveChannel)"))
        assertTrue(main.contains("if (curveOpen) com.vibetoon.ui.timeline.CurveEditorDialog("))
        assertTrue(main.contains("channel = curveChannel, onChannel = if (vm.curveHasTransform()) vm::setCurveChannel else null"))
        val ed = src("ui/timeline/CurveEditor.kt")
        assertTrue(ed.contains("androidx.compose.runtime.LaunchedEffect(channel) {"))
        assertTrue(ed.contains("curve = b; loop = initial.loop; sel = 0; readout = null; dragging = false"))
        assertTrue(ed.contains("tab = CurveTab.values()[CurveEditorLayout.tabAfterChannel(tab.ordinal, initial.proc != null)]"))
        // обработчик жестов живёт всё окно и читает те же состояния (не remember(channel) - новые состояния он бы не видел)
        assertTrue(ed.contains(".pointerInput(Unit) {") && ed.contains("var curve by remember { mutableStateOf(initial.base()) }"))
        assertFalse(ed.contains("animateContentSize"))
    }

    @Test fun tabAfterChannelKeepsTheUsersTab() {
        for (t in 0..3) assertEquals(t, CurveEditorLayout.tabAfterChannel(t, false))
        for (t in 0..3) assertEquals("у физической кривой нет узлов - «Физика»", CurveCoach.PHYSICS, CurveEditorLayout.tabAfterChannel(t, true))
        assertEquals(0, CurveEditorLayout.tabAfterChannel(9, false))
        assertEquals(CurveCoach.LOOP, CurveEditorLayout.TAB_LOOP)
        assertEquals(CurveCoach.PHYSICS, CurveEditorLayout.TAB_PHYSICS)
    }

    @Test fun tabContentNeverShrinksSoTheColumnDoesNotJump() {
        var h = 0
        // Безье (высокая) -> Цикл без цикла (низкая) -> Физика -> снова Безье: нижняя граница только растёт
        for (m in listOf(900, 300, 520, 880, 0)) {
            val n = CurveEditorLayout.stableMinHeight(h, m)
            assertTrue(n >= h && n >= m)
            h = n
        }
        assertEquals(900, h)
        assertEquals(0, CurveEditorLayout.stableMinHeight(0, -5))
        val ed = src("ui/timeline/CurveEditor.kt")
        assertTrue(ed.contains("else CurveEditorLayout.stableMinHeight(tabsMinPx, sz.height)"))
        assertTrue("поворот / размер окна - мерить заново", ed.contains("if (sz.width != tabsWidthPx) { tabsWidthPx = sz.width; sz.height }"))
        // граница высоты - на Box, содержимое меряется без неё (иначе высота не уменьшилась бы и после поворота)
        assertTrue(ed.contains("Box(Modifier.fillMaxWidth().heightIn(min = with(androidx.compose.ui.platform.LocalDensity.current) { tabsMinPx.toDp() })) {"))
        // колонка параметров - постоянной высоты (0.3.7) в обоих режимах
        assertTrue(ed.contains("Modifier.width(plan.panelWidthDp.dp).height(plan.graphHeightDp.dp).verticalScroll(rememberScrollState())"))
        assertTrue(ed.contains("Modifier.fillMaxWidth().height(plan.panelHeightDp.dp).verticalScroll(rememberScrollState())"))
    }

    @Test fun layoutDependsOnlyOnWindowSizeOnPhoneAndTablet() {
        // телефон и планшет, портрет и ландшафт: размеры графика и колонки - только от размера окна, не от вкладки и свойства
        val sizes = listOf(360f to 640f, 640f to 360f, 800f to 1180f, 1180f to 760f, 1024f to 600f)
        for ((w, h) in sizes) {
            val a = CurveEditorLayout.plan(w, h); val b = CurveEditorLayout.plan(w, h)
            assertEquals(a, b)
            assertTrue(a.graphHeightDp >= CurveEditorLayout.MIN_GRAPH_DP && a.panelHeightDp > 0f)
        }
        assertEquals(CurveEditorLayout.Mode.SIDE, CurveEditorLayout.plan(1180f, 600f).mode)
        assertEquals(CurveEditorLayout.Mode.STACK, CurveEditorLayout.plan(360f, 640f).mode)
    }

    // ---------------------------------------------------------------- 3. Уроки

    private val lesson by lazy {
        val tut = src("ui/projects/TutorialsScreen.kt")
        val from = tut.indexOf("Tutorial(\n        \"Ключи и графики\"")
        tut.substring(from).let { it.substring(0, it.indexOf("lesson = true")) }
    }
    private fun stepText(title: String): String = Regex("""TutorialStep\("${Regex.escape(title)}", "([^"]+)"""").find(lesson)!!.groupValues[1]

    @Test fun lessonExplainsLinkedHandlesLoopTweaksAndPropertyCurves() {
        val link = stepText("Связанные усики и форма узла")
        for (s in listOf("«Связанные усики»", "«Сгладить»", "«Острый угол»", "«Ровно»", "«Безье»")) assertTrue("усики: $s", link.contains(s))
        val loop = stepText("Настройка цикла")
        for (s in listOf("«Сдвиг фазы»", "«Баланс»", "«Обратный ход»", "«Отразить форму»", "«Сбросить настройки цикла»")) assertTrue("цикл: $s", loop.contains(s))
        val ch = stepText("Кривая каждого свойства")
        for (s in listOf("«Все свойства»", "«Положение X»", "«Положение Y»", "«Поворот»", "«Масштаб»", "«Прозрачность»", "f(x)")) assertTrue("свойства: $s", ch.contains(s))
        assertTrue(lesson.contains("«Раздельные ключи»") && lesson.contains("«Сбросить кривые свойств»"))
        for (t in listOf(link, loop, ch)) assertTrue(t.length <= 380)
        // порядок: узлы -> связанные усики -> перелёт ... число циклов -> настройка цикла -> свойства -> перенос кривой
        val order = listOf("Узлы и усики на графике", "Связанные усики и форма узла", "Перелёт и замах", "Число циклов", "Настройка цикла",
            "Кривая каждого свойства", "Перенести кривую на другие ключи").map { lesson.indexOf("TutorialStep(\"$it\"") }
        assertTrue(order.all { it >= 0 }); assertEquals(order.sorted(), order)
    }

    @Test fun newLessonTargetsLiveInTheGraphWindowAndOpenTheRightTab() {
        val ed = src("ui/timeline/CurveEditor.kt")
        for (id in listOf("curve:node:link", "curve:loop:phase", "curve:loop:skew", "curve:channels")) {
            assertTrue("цель $id в уроке", lesson.contains("coach = \"$id\""))
            assertTrue("цель $id в окне графика", ed.contains("coachTarget(\"$id\")"))
        }
        assertEquals(CurveCoach.BEZIER, CurveCoach.tabFor(listOf("curve:node:link")))
        assertEquals(CurveCoach.LOOP, CurveCoach.tabFor(listOf("curve:loop:phase", "curve:loop:skew")))
        assertNull("чипы свойств - над вкладками, вкладку не меняют", CurveCoach.tabFor(listOf("curve:channels")))
        assertNotNull(CoachScroll.route("окно графика, над строкой перелёта"))
        assertNotNull(CoachScroll.route("окно графика, вкладка «Цикл», под режимами"))
    }

    @Test fun lessonAndTranslationsCoverFourLanguages() {
        val res = File("src/main/res")
        val ru = File(res, "values/strings.xml").readText()
        val en = File(res, "values-en/strings.xml").readText()
        val zh = File(res, "values-zh-rCN/strings.xml").readText()
        val ja = File(res, "values-ja/strings.xml").readText()
        for (s in listOf(">Связанные усики и форма узла<", ">Настройка цикла<", ">Кривая каждого свойства<", ">окно графика, над строкой перелёта<")) assertTrue("ru $s", ru.contains(s))
        for (s in listOf(">Linked handles and node shape<", ">Cycle settings<", ">A curve for each property<", "“Linked handles”", "“Phase shift”", "“All properties”")) assertTrue("en $s", en.contains(s))
        for (s in listOf(">联动手柄与节点形状<", ">循环设置<", ">每个属性的曲线<", "“相位偏移”")) assertTrue("zh $s", zh.contains(s))
        for (s in listOf(">連動ハンドルと節点の形<", ">サイクルの設定<", ">プロパティごとのカーブ<", "「位相のずれ」", "「連動ハンドル」", "「すべてのプロパティ」")) assertTrue("ja $s", ja.contains(s))
    }

    // ---------------------------------------------------------------- 4. Сохранено из 0.6.1–0.7.5, версия и документы

    @Test fun earlierFeaturesStayWired() {
        // 0.7.4: глаз эффекта, единая подсказка паузы Play, цветной кружок заливки
        assertTrue(File("src/main/java/com/vibetoon/domain/ui/EffectPlayGuard.kt").exists())
        // 0.7.3: свои цвета и сторона контурного градиента
        assertTrue(src("domain/anim/ContourStyle.kt").contains("fun paletteT(") && src("domain/anim/ContourStyle.kt").contains("fun insideWeight("))
        // 0.7.5: графики - связанные усики, цикл, кривые свойств
        val ed = src("ui/timeline/CurveEditor.kt")
        for (s in listOf("Связанные усики", "Сдвиг фазы", "Баланс", "Обратный ход", "Отразить форму", "CurveHit.drag(mine, hit, gx(p.x), gy(p.y), linkHandles)"))
            assertTrue(ed.contains(s))
        assertTrue(src("ui/timeline/KeyCurveUi.kt").contains("Раздельные ключи"))
    }

    @Test fun versionAndDocsAre076() {
        val gradle = File("build.gradle.kts").readText()
        val code = Regex("versionCode = (\\d+)").find(gradle)!!.groupValues[1].toInt()
        assertTrue(code >= 76 && Regex("versionName = \"0\\.(7|8|9)\\.\\d+\"").containsMatchIn(gradle))
        assertTrue(File("../docs/RELEASE_NOTES_RU.md").readText().contains("0.7.6"))
        val log = File("../docs/CHANGELOG_RU.md").readText()
        assertTrue(log.contains("## 0.7.6") && log.contains("0.6.1–0.7.6"))
        assertTrue(File("../docs/testing/TESTING_GUIDE_RU.md").readText().contains("0.7.6"))
        assertTrue(File("../docs/SPRINT_SETTINGS_RU.md").readText().contains("0.7.6"))
    }
}
