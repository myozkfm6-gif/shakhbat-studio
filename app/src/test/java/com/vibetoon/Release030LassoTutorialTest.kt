package com.vibetoon

import com.vibetoon.domain.raster.LassoFill
import com.vibetoon.domain.tutorial.CoachTargets
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * 0.3.0: инструмент «Лассо-заливка» (растеризация контура со сглаживанием, самопересечения, наложение на слой,
 * откат через before/after) и аудит уроков: подсветка всех кнопок шага, скрытые кнопки, урок «Кости».
 */
class Release030LassoTutorialTest {
    // ------------------------------------------------------------------ helpers
    private fun cov(c: LassoFill.Coverage, x: Int, y: Int): Int =
        if (x < c.x || y < c.y || x >= c.x + c.w || y >= c.y + c.h) 0 else c.a[(y - c.y) * c.w + (x - c.x)].toInt() and 0xFF

    private fun sum(c: LassoFill.Coverage): Double = c.a.sumOf { (it.toInt() and 0xFF).toDouble() } / 255.0

    private fun rect(x0: Float, y0: Float, x1: Float, y1: Float) = floatArrayOf(x0, y0, x1, y0, x1, y1, x0, y1)

    /** Слой w×h RGBA premultiplied со смещением 8 (как readLayer), залитый [rgba]. */
    private fun layer(w: Int, h: Int, rgba: IntArray = intArrayOf(0, 0, 0, 0)): ByteArray {
        val b = ByteArray(8 + w * h * 4)
        for (i in 0 until w * h) for (c in 0..3) b[8 + i * 4 + c] = rgba[c].toByte()
        return b
    }

    private fun px(b: ByteArray, w: Int, x: Int, y: Int) = IntArray(4) { b[8 + (y * w + x) * 4 + it].toInt() and 0xFF }

    /** Результат правки, наложенный на копию слоя (как paintRestore). */
    private fun applied(b: ByteArray, w: Int, r: com.vibetoon.domain.raster.RasterMath.FillResult, useAfter: Boolean = true): ByteArray {
        val out = b.copyOf()
        val src = if (useAfter) r.after else r.before
        for (yy in 0 until r.rect.h) for (xx in 0 until r.rect.w) for (c in 0..3)
            out[8 + ((r.rect.y + yy) * w + r.rect.x + xx) * 4 + c] = src[(yy * r.rect.w + xx) * 4 + c]
        return out
    }

    // ------------------------------------------------------------------ растеризация

    @Test fun squareFillsInsideAndLeavesOutsideEmpty() {
        val c = LassoFill.coverage(rect(2f, 2f, 12f, 12f), 20, 20)!!
        assertEquals(255, cov(c, 5, 5)); assertEquals(255, cov(c, 2, 2)); assertEquals(255, cov(c, 11, 11))
        assertEquals(0, cov(c, 1, 5)); assertEquals(0, cov(c, 12, 5)); assertEquals(0, cov(c, 5, 12))
        assertEquals(100.0, sum(c), 0.5)
        // маска не шире контура: лишняя память и лишний Undo не нужны
        assertTrue(c.x >= 2 && c.y >= 2 && c.x + c.w <= 12 && c.y + c.h <= 12)
    }

    @Test fun halfPixelEdgeIsAntialiased() {
        val c = LassoFill.coverage(rect(2.5f, 2.5f, 12.5f, 12.5f), 20, 20)!!
        assertEquals(128.0, cov(c, 2, 6).toDouble(), 4.0)    // левая кромка - половина пикселя
        assertEquals(64.0, cov(c, 2, 2).toDouble(), 6.0)     // угол - четверть
        assertEquals(255, cov(c, 6, 6))
        assertEquals(100.0, sum(c), 1.0)
    }

    @Test fun diagonalEdgeHasIntermediateCoverageAndCorrectArea() {
        val tri = floatArrayOf(1f, 1f, 41f, 1f, 1f, 31f)
        val c = LassoFill.coverage(tri, 64, 64)!!
        val mid = c.a.count { val v = it.toInt() and 0xFF; v in 20..235 }
        assertTrue("сглаженная кромка: $mid", mid >= 20)
        assertEquals(600.0, sum(c), 600.0 * 0.02)
    }

    @Test fun windingDirectionDoesNotMatter() {
        val cw = LassoFill.coverage(rect(3f, 4f, 17.3f, 15.6f), 32, 32)!!
        val ccw = LassoFill.coverage(floatArrayOf(3f, 4f, 3f, 15.6f, 17.3f, 15.6f, 17.3f, 4f), 32, 32)!!
        assertEquals(cw.x, ccw.x); assertEquals(cw.w, ccw.w)
        assertArrayEquals(cw.a, ccw.a)
    }

    @Test fun selfIntersectionsFillCompletelyWithNonzeroButLeaveHolesWithEvenOdd() {
        // пятиконечная звезда одним росчерком: центр - область с обмоткой 2
        val star = FloatArray(10)
        for (i in 0 until 5) {
            val a = Math.toRadians(-90.0 + i * 144.0)
            star[i * 2] = (50 + 40 * Math.cos(a)).toFloat(); star[i * 2 + 1] = (50 + 40 * Math.sin(a)).toFloat()
        }
        val nz = LassoFill.coverage(star, 100, 100, LassoFill.Rule.NONZERO)!!
        val eo = LassoFill.coverage(star, 100, 100, LassoFill.Rule.EVEN_ODD)!!
        assertEquals(255, cov(nz, 50, 52)); assertEquals(0, cov(eo, 50, 52))
        // кончики лучей закрашены при обоих правилах
        assertEquals(255, cov(nz, 50, 16)); assertEquals(255, cov(eo, 50, 16))
        // контур, обведённый дважды (петля поверх петли), не даёт «дыры» по умолчанию
        val twice = rect(10f, 10f, 30f, 30f) + rect(10f, 10f, 30f, 30f)
        assertEquals(255, cov(LassoFill.coverage(twice, 40, 40)!!, 20, 20))
        // восьмёрка (бантик): обе петли закрашены, точка пересечения - между ними
        val bow = floatArrayOf(0f, 0f, 20f, 20f, 20f, 0f, 0f, 20f)
        val b = LassoFill.coverage(bow, 20, 20)!!
        assertEquals(255, cov(b, 2, 10)); assertEquals(255, cov(b, 17, 10)); assertEquals(0, cov(b, 10, 2))
    }

    @Test fun degenerateContoursAreRejected() {
        assertNull(LassoFill.coverage(floatArrayOf(), 10, 10))
        assertNull(LassoFill.coverage(floatArrayOf(1f, 1f, 5f, 5f), 10, 10))                // две точки
        assertNull(LassoFill.coverage(floatArrayOf(1f, 1f, 5f, 5f, 9f, 9f), 10, 10))        // на одной прямой
        assertNull(LassoFill.coverage(floatArrayOf(1f, 1f, 1.1f, 1f, 1.1f, 1.1f), 10, 10))  // касание, а не контур
        assertNull(LassoFill.coverage(rect(2f, 2f, 8f, 8f), 0, 10))
        assertNull(LassoFill.coverage(rect(2f, 2f, 8f, 8f), 10, -1))
        assertNull(LassoFill.coverage(rect(20f, 20f, 30f, 30f), 10, 10))                    // целиком вне слоя
        // NaN и бесконечности выбрасываются, остальное работает
        val dirty = floatArrayOf(2f, 2f, Float.NaN, 3f, 8f, 2f, Float.POSITIVE_INFINITY, 1f, 8f, 8f, 2f, 8f)
        assertEquals(36.0, sum(LassoFill.coverage(dirty, 10, 10)!!), 0.5)
    }

    @Test fun contourBeyondTheLayerIsClippedToTheLayer() {
        val c = LassoFill.coverage(rect(-50f, -50f, 5f, 1e6f), 10, 10)!!
        assertEquals(0, c.x); assertEquals(0, c.y); assertEquals(5, c.w); assertEquals(10, c.h)
        assertEquals(50.0, sum(c), 0.5)
        val huge = LassoFill.coverage(rect(-1e7f, -1e7f, 1e7f, 1e7f), 16, 8)!!
        assertEquals(128.0, sum(huge), 0.5)
    }

    @Test fun cleanDropsDuplicatesAndCapsPoints() {
        assertEquals(4, LassoFill.clean(floatArrayOf(1f, 1f, 1.1f, 1.1f, 5f, 5f)).size)
        val many = FloatArray(LassoFill.MAX_POINTS * 3) { it.toFloat() }
        assertEquals(LassoFill.MAX_POINTS * 2, LassoFill.clean(many).size)
        assertEquals(0f, LassoFill.area(floatArrayOf(0f, 0f, 1f, 1f)))
        assertEquals(100f, LassoFill.area(rect(0f, 0f, 10f, 10f)), 1e-3f)
    }

    // ------------------------------------------------------------------ наложение на слой

    @Test fun fillPaintsBrushColorAndUndoRestoresOriginal() {
        val w = 16; val h = 16
        val b = layer(w, h)
        val c = LassoFill.coverage(rect(4f, 4f, 12f, 12f), w, h)!!
        val r = LassoFill.apply(b, 8, w, h, c, 0xFF2040C0.toInt(), 1f)!!
        val after = applied(b, w, r)
        assertArrayEquals(intArrayOf(0x20, 0x40, 0xC0, 255), px(after, w, 6, 6))
        assertArrayEquals(intArrayOf(0, 0, 0, 0), px(after, w, 2, 2))
        // правка ограничена контуром, before - точная копия исходных пикселей: Undo вернёт слой байт в байт
        assertTrue(r.rect.x >= 4 && r.rect.y >= 4 && r.rect.x + r.rect.w <= 12 && r.rect.y + r.rect.h <= 12)
        assertArrayEquals(b, applied(after, w, r, useAfter = false))
        // Redo снова даёт тот же результат
        assertArrayEquals(after, applied(applied(after, w, r, useAfter = false), w, r))
    }

    @Test fun opacityAndSourceOverOnTopOfExistingPixels() {
        val w = 8; val h = 8
        val b = layer(w, h, intArrayOf(0, 0, 200, 200))   // premultiplied синий, альфа 200
        val c = LassoFill.coverage(rect(0f, 0f, 8f, 8f), w, h)!!
        val r = LassoFill.apply(b, 8, w, h, c, 0xFFFF0000.toInt(), 0.5f)!!
        val p = px(applied(b, w, r), w, 3, 3)
        assertEquals(128.0, p[0].toDouble(), 1.0)
        assertEquals(100.0, p[2].toDouble(), 1.0)
        assertEquals(128 + 100.0, p[3].toDouble(), 1.0)   // 0.5 + 200/255*0.5
        for (k in 0..2) assertTrue("premultiplied: цвет не больше альфы", p[k] <= p[3])
        // нулевая или NaN непрозрачность - ничего не меняется
        assertNull(LassoFill.apply(b, 8, w, h, c, 0xFFFF0000.toInt(), 0f))
        assertNull(LassoFill.apply(b, 8, w, h, c, 0xFFFF0000.toInt(), Float.NaN))
    }

    @Test fun eraseRemovesPixelsAndIsNoOpOnEmptyLayer() {
        val w = 8; val h = 8
        val full = layer(w, h, intArrayOf(255, 255, 255, 255))
        val c = LassoFill.coverage(rect(2f, 2f, 6f, 6f), w, h)!!
        val r = LassoFill.apply(full, 8, w, h, c, 0xFF000000.toInt(), 1f, erase = true)!!
        val out = applied(full, w, r)
        assertArrayEquals(intArrayOf(0, 0, 0, 0), px(out, w, 3, 3))
        assertArrayEquals(intArrayOf(255, 255, 255, 255), px(out, w, 0, 0))
        assertNull("стирание пустого места - не правка", LassoFill.apply(layer(w, h), 8, w, h, c, 0xFF000000.toInt(), 1f, erase = true))
        assertNull("ластик при замке альфы ничего не делает", LassoFill.apply(full, 8, w, h, c, 0, 1f, erase = true, alphaLock = true))
    }

    @Test fun alphaLockPaintsOnlyExistingPixelsAndKeepsAlpha() {
        val w = 4; val h = 1
        val b = layer(w, h)
        // пиксель 1 - полупрозрачный белый, остальные пустые
        for (c in 0..3) b[8 + 4 + c] = 128.toByte()
        val c = LassoFill.coverage(rect(0f, 0f, 4f, 1f), w, h)!!
        val r = LassoFill.apply(b, 8, w, h, c, 0xFFFF0000.toInt(), 1f, alphaLock = true)!!
        val out = applied(b, w, r)
        assertArrayEquals(intArrayOf(0, 0, 0, 0), px(out, w, 0, 0))
        assertArrayEquals(intArrayOf(128, 0, 0, 128), px(out, w, 1, 0))
    }

    @Test fun selectionMaskLimitsTheFill() {
        val w = 10; val h = 10
        val sel = ByteArray(w * h) { if (it % w < 5) 1 else 0 }
        val c = LassoFill.coverage(rect(0f, 0f, 10f, 10f), w, h)!!
        val out = applied(layer(w, h), w, LassoFill.apply(layer(w, h), 8, w, h, c, 0xFF00FF00.toInt(), 1f, selection = sel)!!)
        assertEquals(255, px(out, w, 2, 5)[3]); assertEquals(0, px(out, w, 7, 5)[3])
        // маска не того размера игнорируется, а не роняет приложение
        assertNotNull(LassoFill.apply(layer(w, h), 8, w, h, c, 0xFF00FF00.toInt(), 1f, selection = ByteArray(3)))
        // выделение вне контура - заливать нечего
        assertNull(LassoFill.apply(layer(w, h), 8, w, h, LassoFill.coverage(rect(6f, 0f, 10f, 10f), w, h)!!, 0xFF00FF00.toInt(), 1f, selection = sel))
    }

    @Test fun shortPixelBufferIsRejected() {
        val c = LassoFill.coverage(rect(0f, 0f, 4f, 4f), 4, 4)!!
        assertNull(LassoFill.apply(ByteArray(10), 8, 4, 4, c, -1, 1f))
    }

    // ------------------------------------------------------------------ подсветка уроков

    private val noTarget = setOf("Создать проект", "Новый слой")

    @Test fun everyButtonOfAStepBecomesATargetInOrderWithoutDuplicates() {
        val plates = listOf(
            CoachTargets.Plate("Лассо", coach = "bones:lasso", where = "чип"),
            CoachTargets.Plate("Новый слой"),
            CoachTargets.Plate("Кости", chip = true),
            CoachTargets.Plate("Кости", chip = false),
            CoachTargets.Plate("FX"),
            CoachTargets.Plate("Привязать (…)", coach = "bones:bind"),
            CoachTargets.Plate("Привязать (…)", coach = "bones:bind")
        )
        assertEquals(listOf("bones:lasso", "chip:Кости", "Кости", "Эффекты (FX)", "bones:bind"), CoachTargets.forStep(plates, noTarget))
        val hints = CoachTargets.hints(plates, noTarget)
        assertEquals("Лассо" to "чип", hints["bones:lasso"])
        assertFalse("кнопки без цели не попадают в подсказки", hints.values.any { it.first == "Новый слой" })
        assertTrue(CoachTargets.forStep(listOf(CoachTargets.Plate("Создать проект")), noTarget).isEmpty())
    }

    @Test fun hiddenTargetsAreReportedSeparatelyAndMenuItemsNeedTheOpenMenu() {
        val targets = listOf("a", "Тестовый PSD", "b")
        val s1 = CoachTargets.status(targets, { it == "a" }, menuVisible = false)
        assertEquals(listOf("a"), s1.shown); assertEquals(listOf("Тестовый PSD", "b"), s1.hidden); assertFalse(s1.allHidden)
        val s2 = CoachTargets.status(targets, { false }, menuVisible = true)
        assertEquals(listOf("Тестовый PSD"), s2.shown)
        // меню открыто, но пункт «на экране» без меню не считается видимым
        val s3 = CoachTargets.status(listOf("Тестовый PSD"), { true }, menuVisible = false)
        assertTrue(s3.allHidden)
        assertFalse("шаг без целей - не «кнопка не видна»", CoachTargets.status(emptyList(), { false }, false).allHidden)
    }

    // ------------------------------------------------------------------ аудит уроков по исходникам

    private fun root(): File = listOf(File("src/main/java/com/vibetoon"), File("app/src/main/java/com/vibetoon")).first { it.isDirectory }
    private val tut by lazy { File(root(), "ui/projects/TutorialsScreen.kt").readText() }
    private val tutorials by lazy { tut.substring(tut.indexOf("val TUTORIALS"), tut.indexOf("/** Ряд карточек")) }
    private val all by lazy { root().walkTopDown().filter { it.isFile && it.extension == "kt" && !it.path.replace('\\', '/').contains("/ui/i18n/") }.joinToString("\n") { it.readText() } }

    private val registered by lazy {
        val ids = HashSet<String>()
        Regex("""coachTarget\("([^"]+)"\)""").findAll(all).forEach { ids += it.groupValues[1] }
        Regex("""(?:TlIcon|RepeatIcon|BarIcon|RailButton|RailItem)\((?:Icons\.Default|(?:com\.vibetoon\.ui\.)?VtIcons)\.\w+, "([^"]+)"""").findAll(all).forEach { ids += it.groupValues[1] }
        Regex("""TlIcon\(Icons\.Default\.\w+, if \([^)]*\) "([^"]+)" else "([^"]+)"""").findAll(all).forEach { ids += it.groupValues[1]; ids += it.groupValues[2] }
        val shell = File(root(), "ui/shell/EditorShell.kt").readText()
        val toolEnum = shell.substring(shell.indexOf("enum class ToolId")).let { it.substring(0, it.indexOf("\n}")) }
        Regex("""[A-Z_]+\("([^"]+)", (?:Icons|com\.vibetoon\.ui\.VtIcons)""").findAll(toolEnum).forEach { ids += it.groupValues[1] }
        ids += "Тестовый PSD"
        Regex("""CoachMenuItem\("([^"]+)"""").findAll(all).forEach { ids += it.groupValues[1] }
        ids
    }

    private val noTargetSrc by lazy {
        Regex("""private val NO_TARGET = setOf\((.*)\)\n""").find(tut)!!.groupValues[1].let { s -> Regex(""""([^"]+)"""").findAll(s).map { it.groupValues[1] }.toSet() }
    }

    /** (шаг, подпись, chip, coach) для КАЖДОЙ плашки каждого шага. */
    private val plates by lazy {
        val steps = Regex("""TutorialStep\("([^"]+)"""").findAll(tutorials).toList()
        steps.flatMapIndexed { i, m ->
            val part = tutorials.substring(m.range.first, steps.getOrNull(i + 1)?.range?.first ?: tutorials.length)
            Regex("""UiButton\((?:null|Icons\.Default\.\w+|(?:com\.vibetoon\.ui\.)?VtIcons\.\w+), "([^"]+)", "([^"]*)"([^)]*)\)""").findAll(part).map { b ->
                val coach = Regex("""coach = "([^"]+)"""").find(b.groupValues[3])?.groupValues?.get(1)
                listOf(m.groupValues[1], b.groupValues[1], b.groupValues[3].contains("chip = true").toString(), coach ?: "", b.groupValues[2])
            }.toList()
        }
    }

    @Test fun everyButtonMentionedInEveryStepIsHighlightable() {
        assertTrue(plates.size > 40)
        val missing = plates.mapNotNull { (step, label, chip, coach) ->
            if (label in noTargetSrc) null
            else CoachTargets.idFor(label, chip == "true", coach.ifEmpty { null }).takeIf { it !in registered }?.let { "$step / $label -> $it" }
        }
        assertTrue("кнопка шага не подсвечивается: $missing", missing.isEmpty())
        // кнопки без цели - только те, которых действительно нет на экране редактора
        assertTrue(noTargetSrc.none { it in setOf("Bind Pose", "Автопривязка") })
        // у каждой плашки есть «где искать» - это текст подсказки, если кнопка скрыта
        assertTrue(plates.filter { it[4].isBlank() }.toString(), plates.none { it[4].isBlank() })
    }

    @Test fun bonesLessonTeachesLassoAndPointSelectionWithLongPress() {
        val b = tutorials.substring(tutorials.indexOf("Привяжите слои"))
        val lasso = b.substring(b.indexOf("\"Выбор лассо\""), b.indexOf("\"Точечный выбор\", \""))
        val point = b.substring(b.indexOf("\"Точечный выбор\", \""), b.indexOf("\"Анимируйте\""))
        assertTrue(lasso.contains("обведите") && lasso.contains("coach = \"bones:lasso\"") && lasso.contains("coach = \"bones:bind\""))
        assertTrue(point.contains("долгое нажатие") && point.contains("только добавляет") && point.contains("coach = \"bones:point\""))
        for (id in listOf("bones:lasso", "bones:point", "bones:bind", "Автопривязка", "Bind Pose")) assertTrue(id, id in registered)
        // долгое нажатие в уроке совпадает с реальным порогом (полсекунды ~ HOLD_MS)
        assertTrue(com.vibetoon.domain.input.BonePointPick.HOLD_MS in 300L..600L)
    }

    @Test fun stepsStayShort() {
        val long = Regex("""TutorialStep\("([^"]+)", "([^"]+)"""").findAll(tutorials).filter { it.groupValues[2].length > 380 }.map { it.groupValues[1] }.toList()
        assertTrue("слишком длинные шаги: $long", long.isEmpty())
    }

    @Test fun overlayHighlightsAllTargetsAndExplainsHiddenOnes() {
        val coach = File(root(), "ui/shell/Coach.kt").readText()
        assertTrue(coach.contains("for (r in rects)"))
        assertTrue(coach.contains("CoachTargets.status(step.targets"))
        assertTrue(coach.contains("Сейчас не видно: «\${L(label)}» - \${L(where)}"))
        assertTrue(tut.contains("CoachTargets.forStep(plates, NO_TARGET)"))
    }

    @Test fun lassoFillIsADrawingToolWiredToUndo() {
        val shell = File(root(), "ui/shell/EditorShell.kt").readText()
        assertTrue(shell.contains("LASSO_FILL(\"Лассо-заливка\""))
        assertTrue(shell.contains("ToolId.LASSO_FILL.name -> RasterTool.LASSO_FILL"))
        val vm = File(root(), "ui/MainViewModel.kt").readText()
        val up = vm.substring(vm.indexOf("private fun lassoFillUp()"), vm.indexOf("// ---- выделение ----"))
        assertTrue("правка идёт через commitRaster (Undo, paintDirty, проверка кадра)", up.contains("commitRaster(id, res.rect, res.before, res.after, readCell)"))
        assertTrue("сменился вид - не заливаем", up.contains("quad.contentEquals(texQuad(id))"))
        assertTrue(vm.contains("9 -> lassoFillReset()"))
    }
}
