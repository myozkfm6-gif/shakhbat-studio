package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.EasingType
import com.vibetoon.domain.anim.LayerClone
import com.vibetoon.domain.anim.LayerKeyFlow
import com.vibetoon.domain.anim.PathLayerMath
import com.vibetoon.domain.anim.PuppetMath
import com.vibetoon.domain.anim.SelectedKeyCurves
import com.vibetoon.domain.anim.TextFxTracks
import com.vibetoon.domain.anim.TrackGroups
import com.vibetoon.domain.project.MediaItem
import com.vibetoon.domain.project.MediaKind
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import com.vibetoon.domain.project.TextFx
import com.vibetoon.domain.project.TextPathMath
import com.vibetoon.domain.render.LayerTransform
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
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * 0.6.3: текст по пути (единая модель TextPath с нормировкой по длине дуги, фигуры и «Кисть пути»), ключи параметров
 * текстовых эффектов (тряска, частота, изгиб, положение на пути) на общих дорожках анимации, библиотека шрифтов,
 * кэш геометрии пути. Плюс проводка в ViewModel, рендере, экспорте, переводах и документах.
 */
class Release063Test {
    private val main = File("src/main/java/com/vibetoon")
    private fun src(rel: String) = File(main, rel).readText()
    private val layer = 100_005

    private fun circle(d: Float = 200f) = TextFx(layout = TextFx.LAYOUT_PATH, pathKind = TextPathMath.KIND_CIRCLE, pathW = d, pathH = d)

    // ---------------------------------------------------------------- модель пути

    @Test fun circleIsClosedStartsOnTopAndHasArcLengthOfItsCircumference() {
        val p = TextPathMath.build(circle(200f), 0f, 48f)!!
        assertTrue(p.closed)
        assertEquals(PI.toFloat() * 200f, p.length, 2f)   // 96 вершин: ломаная короче окружности меньше чем на 0.1 %
        assertEquals(0f, p.pts[0], 1e-3f)
        assertEquals(-100f, p.pts[1], 1e-3f)              // старт сверху, по часовой
        assertTrue("второй шаг идёт вправо (по часовой)", p.pts[2] > 0f)
    }

    @Test fun ovalRectLineAndArcKeepTheirParameters() {
        val oval = TextPathMath.build(TextFx(layout = 1, pathKind = TextPathMath.KIND_OVAL, pathW = 300f, pathH = 100f), 0f, 48f)!!
        val e = TextPathMath.extent(oval)
        assertEquals(150f, e[0], 0.5f); assertEquals(50f, e[1], 0.5f)

        val sharp = TextPathMath.build(TextFx(layout = 1, pathKind = TextPathMath.KIND_RECT, pathW = 200f, pathH = 100f, pathCorner = 0f), 0f, 48f)!!
        assertEquals(600f, sharp.length, 0.01f)
        val round = TextPathMath.build(TextFx(layout = 1, pathKind = TextPathMath.KIND_RECT, pathW = 200f, pathH = 100f, pathCorner = 1f), 0f, 48f)!!
        val r = 50f   // скругление 1 = половина короткой стороны
        assertEquals(600f - 8 * r + 2 * PI.toFloat() * r, round.length, 1f)

        val line = TextPathMath.build(TextFx(layout = 1, pathKind = TextPathMath.KIND_LINE, pathW = 400f), 0f, 48f)!!
        assertFalse(line.closed); assertEquals(400f, line.length, 1e-3f)

        val arc = TextPathMath.build(TextFx(layout = 1, pathKind = TextPathMath.KIND_ARC, pathW = 400f, pathH = 100f), 0f, 48f)!!
        assertFalse(arc.closed)
        assertEquals(-200f, arc.pts[0], 0.01f); assertEquals(0f, arc.pts[1], 0.01f)
        assertEquals(200f, arc.pts[arc.pts.size - 2], 0.01f)
        val mid = arc.count / 2
        assertEquals(0f, arc.pts[mid * 2], 0.5f); assertEquals(-100f, arc.pts[mid * 2 + 1], 0.5f)   // прогиб вверх
        val down = TextPathMath.build(TextFx(layout = 1, pathKind = TextPathMath.KIND_ARC, pathW = 400f, pathH = -100f), 0f, 48f)!!
        assertEquals(100f, down.pts[mid * 2 + 1], 0.5f)
        assertTrue("слева направо и вниз", down.pts[0] < down.pts[down.pts.size - 2])
    }

    @Test fun rotationAndReverseAreApplied() {
        val p = TextPathMath.build(TextFx(layout = 1, pathKind = TextPathMath.KIND_LINE, pathW = 200f, pathRot = 90f), 0f, 48f)!!
        assertEquals(0f, p.pts[0], 1e-3f); assertEquals(-100f, p.pts[1], 1e-3f)   // повёрнута вертикально
        val rev = TextPathMath.build(circle().copy(pathReverse = true), 0f, 48f)!!
        val fwd = TextPathMath.build(circle(), 0f, 48f)!!
        assertEquals(fwd.pts[0], rev.pts[0], 1e-4f); assertEquals(fwd.pts[1], rev.pts[1], 1e-4f)   // начало то же
        assertTrue("против часовой", rev.pts[2] < 0f)
    }

    @Test fun autoDimsFollowTheLineWidthAndCustomPathNeedsPoints() {
        val d = TextPathMath.dims(TextFx(layout = 1, pathKind = TextPathMath.KIND_CIRCLE), 1000f, 48f)
        assertEquals(1000f / (0.8f * PI.toFloat()), d[0], 0.5f)   // текст ~80 % окружности
        assertNull(TextPathMath.build(TextFx(layout = 1, pathKind = TextPathMath.KIND_CUSTOM), 100f, 48f))
        assertNotNull(TextPathMath.build(TextFx(layout = 1, pathKind = TextPathMath.KIND_CUSTOM, pathPts = listOf(-50f, 0f, 50f, 10f)), 100f, 48f))
    }

    @Test fun geometryIsCachedUntilItsParametersChange() {
        val fx = circle(321f)
        val a = TextPathMath.cached(fx, 500f, 48f)
        val builds = TextPathMath.builds
        repeat(100) { f -> assertSame(a, TextPathMath.cached(fx.copy(pathOffset = f.toFloat(), shake = 0.2f), 500f, 48f)) }   // Play: только положение
        assertEquals(builds, TextPathMath.builds)
        val b = TextPathMath.cached(fx.copy(pathW = 322f, pathH = 322f), 500f, 48f)
        assertTrue(a !== b)
        assertEquals(builds + 1, TextPathMath.builds)
    }

    // ---------------------------------------------------------------- раскладка букв

    @Test fun pointAtWrapsClosedPathsAndHidesBeyondOpenEnds() {
        val c = TextPathMath.build(circle(), 0f, 48f)!!
        val out = FloatArray(2); val again = FloatArray(2)
        assertTrue(TextPathMath.pointAt(c, 10f, out))
        assertTrue(TextPathMath.pointAt(c, 10f + c.length * 3, again))
        assertEquals(out[0], again[0], 1e-2f); assertEquals(out[1], again[1], 1e-2f)
        val line = TextPathMath.build(TextFx(layout = 1, pathKind = TextPathMath.KIND_LINE, pathW = 100f), 0f, 48f)!!
        assertFalse(TextPathMath.pointAt(line, -5f, out))
        assertFalse(TextPathMath.pointAt(line, 105f, out))
        assertTrue(TextPathMath.pointAt(line, 50f, out)); assertEquals(0f, out[0], 1e-3f)
    }

    @Test fun perCharLettersKeepTheirAdvancesAlongTheArc() {
        val p = TextPathMath.build(circle(400f), 0f, 48f)!!
        val fx = circle(400f).copy(pathAnchor = TextFx.ANCHOR_START, pathOffset = 0f)
        val out = FloatArray(3); val tmp = FloatArray(2)
        val advances = floatArrayOf(10f, 30f, 50f, 70f)   // центры букв по 20 px
        val angles = advances.map { a -> assertTrue(TextPathMath.placeGlyph(p, fx, 0f, a, 80f, 0f, 10f, out, tmp)); atan2(out[1], out[0]) }
        // на окружности радиуса 200 расстояние вдоль дуги = радиус * угол: 20 px -> 0.1 рад
        for (i in 1 until angles.size) assertEquals(0.1f, angles[i] - angles[i - 1], 2e-3f)
    }

    @Test fun anchorShiftsTheLineAndBlockModeKeepsItStraight() {
        val line = TextPathMath.build(TextFx(layout = 1, pathKind = TextPathMath.KIND_LINE, pathW = 400f), 0f, 48f)!!
        val base = TextFx(layout = 1, pathKind = TextPathMath.KIND_LINE, pathW = 400f, pathOffset = 50f)
        assertEquals(200f, TextPathMath.lineStart(base.copy(pathAnchor = TextFx.ANCHOR_START), line.length, 100f, 0f), 1e-3f)
        assertEquals(150f, TextPathMath.lineStart(base.copy(pathAnchor = TextFx.ANCHOR_CENTER), line.length, 100f, 0f), 1e-3f)
        assertEquals(100f, TextPathMath.lineStart(base.copy(pathAnchor = TextFx.ANCHOR_END), line.length, 100f, 0f), 1e-3f)
        // скорость: 10 %/с за 2 секунды = +20 %
        assertEquals(70f, TextPathMath.positionPercent(base.copy(pathSpeed = 10f), 2f), 1e-4f)

        val c = TextPathMath.build(circle(400f), 0f, 48f)!!
        val block = circle(400f).copy(pathPerChar = false, pathAnchor = TextFx.ANCHOR_START)
        val out = FloatArray(3); val tmp = FloatArray(2)
        val pts = listOf(0f, 40f, 80f).map { a -> TextPathMath.placeGlyph(c, block, 0f, a, 80f, 0f, 10f, out, tmp); Triple(out[0], out[1], out[2]) }
        assertEquals(pts[0].third, pts[2].third, 1e-5f)   // один угол у всей строки
        assertEquals(40f, hypot(pts[1].first - pts[0].first, pts[1].second - pts[0].second), 1e-2f)   // по прямой, без изгиба
        assertEquals(80f, hypot(pts[2].first - pts[0].first, pts[2].second - pts[0].second), 1e-2f)

        val upright = circle(400f).copy(pathTangent = false, pathAnchor = TextFx.ANCHOR_START)
        TextPathMath.placeGlyph(c, upright, 300f, 0f, 10f, 0f, 5f, out, tmp)
        assertEquals(0f, out[2], 0f)   // без «По касательной» буквы не поворачиваются
    }

    @Test fun rectCornerTurnsGlyphsSmoothly() {
        val r = TextPathMath.build(TextFx(layout = 1, pathKind = TextPathMath.KIND_RECT, pathW = 200f, pathH = 200f, pathCorner = 0f), 0f, 48f)!!
        val tmp = FloatArray(2)
        // правый верхний угол на расстоянии 100 px от старта (середина верха)
        val before = TextPathMath.angleAt(r, 90f, 20f, tmp)
        val at = TextPathMath.angleAt(r, 100f, 20f, tmp)
        val after = TextPathMath.angleAt(r, 110f, 20f, tmp)
        assertTrue(before > 0f && before < (PI / 2).toFloat())
        assertEquals((PI / 4).toFloat(), at, 1e-3f)   // на углу - середина поворота, а не скачок на 90°
        assertTrue(after > at && after < (PI / 2).toFloat())
    }

    @Test fun pathBrushFiltersJitterClosesLoopsAndRejectsTaps() {
        val jitter = ArrayList<Float>()
        for (i in 0..200) { jitter += i * 2f; jitter += if (i % 2 == 0) 0.6f else -0.6f }   // дрожание пальца ±0.6 px
        val (pts, closed) = TextPathMath.smoothStroke(jitter)!!
        assertFalse(closed)
        assertTrue("дрожание сглажено", (0 until pts.size / 2).all { abs(pts[it * 2 + 1]) <= 0.61f })
        assertTrue("точек не больше предела", pts.size / 2 <= 400)

        val loop = ArrayList<Float>()
        for (i in 0..60) { val a = i * 2 * PI / 60; loop += (100 * kotlin.math.cos(a)).toFloat(); loop += (100 * kotlin.math.sin(a)).toFloat() }
        assertTrue("конец у начала замыкает путь", TextPathMath.smoothStroke(loop)!!.second)
        assertNull(TextPathMath.smoothStroke(listOf(0f, 0f, 3f, 2f)))
        val big = ArrayList<Float>(); for (i in 0..5000) { big += i * 5f; big += (i % 7) * 9f }
        assertTrue(TextPathMath.smoothStroke(big)!!.first.size / 2 <= 400)
    }

    // ---------------------------------------------------------------- ключи параметров текста

    @Test fun textTrackIdsHaveTheirOwnRangeRegisteredInTrackGroups() {
        val ids = TextFxTracks.ids(layer)
        for (id in ids) {
            assertTrue(TextFxTracks.isId(id))
            assertFalse(PathLayerMath.isProgressId(id)); assertFalse(PuppetMath.isPinId(id))
            assertEquals(layer, TrackGroups.ownerOf(id))
            assertFalse(LayerKeyFlow.isShapeDelta(id))        // последнее значение ключа становится значением, а не смещением
            assertFalse(LayerClone.isDeformerId(id, layer))
        }
        assertTrue(TextFxTracks.id(200_000, TextFxTracks.PARAMS - 1) in 0 until Int.MAX_VALUE)
        var anim = Animation()
        anim = anim.withKey(TextFxTracks.id(layer, TextFxTracks.SHAKE), 0, LayerTransform(dx = 0.1f))
        anim = anim.withKey(TextFxTracks.id(layer, TextFxTracks.PATH), 12, LayerTransform(dx = 75f))
        val got = TrackGroups.ids(layer, anim.tracks)
        assertEquals(TrackGroups.idsFull(layer, anim.tracks), got)
        assertTrue(TextFxTracks.id(layer, TextFxTracks.SHAKE) in got && TextFxTracks.id(layer, TextFxTracks.PATH) in got)
        assertEquals(setOf(0, 12), TrackGroups.frames(layer, anim.tracks))
        assertTrue(TrackGroups.ids(layer + 1, anim.tracks).isEmpty())
        assertEquals(TextFxTracks.id(layer + 7, TextFxTracks.PATH), TrackGroups.remap(TextFxTracks.id(layer, TextFxTracks.PATH), layer, layer + 7))
        // редактор кривых (и шарик предпросмотра) берёт ключи через TrackGroups - ключ текста в нём есть
        assertEquals(listOf(TextFxTracks.id(layer, TextFxTracks.PATH) to 12), SelectedKeyCurves.targets(anim, setOf(layer to 12)))
    }

    @Test fun valuesUseTimelineInterpolationWithEasingAndCustomCurve() {
        val id = TextFxTracks.id(layer, TextFxTracks.SHAKE)
        var anim = Animation().withKey(id, 0, LayerTransform(dx = 0f)).withKey(id, 10, LayerTransform(dx = 1f))
        anim = anim.withEasing(id, 0, EasingType.EASE_IN_OUT)
        val fx = TextFx(shake = 0.5f)
        for (f in 0..10) assertEquals(anim.tracks.getValue(id).evaluate(f)!!.dx, TextFxTracks.value(layer, fx, TextFxTracks.SHAKE, f.toFloat(), anim.tracks, emptyMap()), 1e-6f)
        assertTrue(TextFxTracks.value(layer, fx, TextFxTracks.SHAKE, 2f, anim.tracks, emptyMap()) < 0.2f)   // плавный старт
        val curved = anim.withCurve(id, 0, listOf(0.9f, 0f, 1f, 0.1f))
        assertEquals(curved.tracks.getValue(id).evaluate(5)!!.dx, TextFxTracks.at(layer, fx, 5f, curved.tracks, emptyMap()).shake, 1e-6f)
        assertTrue(abs(TextFxTracks.at(layer, fx, 5f, curved.tracks, emptyMap()).shake - TextFxTracks.at(layer, fx, 5f, anim.tracks, emptyMap()).shake) > 0.05f)
        // за ключами - удержание значения, как у всех дорожек
        assertEquals(1f, TextFxTracks.at(layer, fx, 40f, anim.tracks, emptyMap()).shake, 0f)
    }

    @Test fun valueOrderIsTrackThenBaseThenTheEffectItself() {
        val fx = TextFx(shake = 0.4f, pathOffset = 10f)
        assertSame(fx, TextFxTracks.at(layer, fx, 3f, emptyMap(), emptyMap()))   // без ключей - тот же объект, без выделений
        val pid = TextFxTracks.id(layer, TextFxTracks.PATH)
        val base = mapOf(pid to LayerTransform(dx = 33f))   // осталось после удаления последнего ключа
        assertEquals(33f, TextFxTracks.at(layer, fx, 3f, emptyMap(), base).pathOffset, 0f)
        val anim = Animation().withKey(pid, 0, LayerTransform(dx = 90f))
        assertEquals(90f, TextFxTracks.at(layer, fx, 3f, anim.tracks, base).pathOffset, 0f)
        assertEquals(0.4f, TextFxTracks.at(layer, fx, 3f, anim.tracks, base).shake, 0f)
        assertEquals(1f, TextFxTracks.clamp(TextFxTracks.SHAKE, 7f), 0f)
        assertEquals(1f, TextFxTracks.clamp(TextFxTracks.SHAKE_HZ, -3f), 0f)
    }

    @Test fun blockSizeUsesTheLargestKeyAndStateKeyFollowsValues() {
        val id = TextFxTracks.id(layer, TextFxTracks.SHAKE)
        val anim = Animation().withKey(id, 0, LayerTransform(dx = 0f)).withKey(id, 20, LayerTransform(dx = 0.6f))
        val fx = TextFx(shake = 0f)
        val box = TextFxTracks.box(layer, fx, anim.tracks, emptyMap())
        assertTrue(box.shake >= 0.6f)                         // запас под самый сильный ключ: блок не «дышит»
        assertTrue(box.active)
        assertEquals(box, TextFxTracks.box(layer, fx.copy(pathOffset = 50f), anim.tracks, emptyMap()).copy(pathOffset = 0f))
        val a = TextFxTracks.stateKey(TextFxTracks.at(layer, fx, 5f, anim.tracks, emptyMap()), true, 5f / 24, 24)
        val b = TextFxTracks.stateKey(TextFxTracks.at(layer, fx, 15f, anim.tracks, emptyMap()), true, 15f / 24, 24)
        assertTrue(a != b)
        assertEquals("static", TextFxTracks.stateKey(TextFx(), false, 1f, 24))
        // после последнего ключа картинка не меняется - текст не перерисовывается на каждом кадре
        val still = TextFx(layout = 1)
        assertEquals(TextFxTracks.stateKey(still, true, 1f, 24), TextFxTracks.stateKey(still, true, 2f, 24))
    }

    // ---------------------------------------------------------------- модель и сохранение

    @Test fun pathLayoutIsActiveAndAnimatedOnlyWithSpeed() {
        val fx = circle()
        assertTrue(fx.onPath); assertTrue(fx.active); assertFalse(fx.animated)
        assertTrue(fx.copy(pathSpeed = 5f).animated)
        assertFalse(TextFx().onPath); assertFalse(TextFx().active)
        assertFalse(TextFx(pathBend = 30f).animated)
    }

    @Test fun pathFieldsSurviveJsonAndOldProjectsLoadWithDefaults() {
        val meta = ProjectMeta("p", "n", 100, 100)
        val fx = TextFx(layout = TextFx.LAYOUT_PATH, pathKind = TextPathMath.KIND_CUSTOM, pathW = 120f, pathH = -40f, pathCorner = 0.7f, pathRot = 33f,
            pathPts = listOf(-50f, 0f, 0f, -20f, 50f, 0f), pathClosed = true, pathOffset = 25f, pathSpeed = -12f, pathAnchor = TextFx.ANCHOR_END,
            pathTangent = false, pathPerChar = false, pathReverse = true, shake = 0.3f)
        val text = MediaItem(layer, MediaKind.TEXT, "t", "", text = "Hello", fx = fx)
        val pid = TextFxTracks.id(layer, TextFxTracks.PATH)
        val anim = Animation().withKey(pid, 3, LayerTransform(dx = 10f)).withKey(pid, 30, LayerTransform(dx = 110f)).withEasing(pid, 3, EasingType.EASE_OUT)
        val back = ProjectJson.decode(ProjectJson.encode(ProjectData(meta, media = listOf(text), tracks = anim.tracks))).getOrThrow()
        assertEquals(fx, back.media.single().fx)
        assertEquals(anim.tracks.getValue(pid).keys, back.tracks.getValue(pid).keys)

        val plain = ProjectJson.encode(ProjectData(meta, media = listOf(text.copy(fx = TextFx(shake = 0.2f)))))
        for (k in listOf("\"lay\"", "\"pk\"", "\"ppts\"", "\"poff\"", "\"panc\"")) assertFalse("$k пишется только для текста по пути", k in plain)
        assertEquals(TextFx(shake = 0.2f), ProjectJson.decode(plain).getOrThrow().media.single().fx)
    }

    // ---------------------------------------------------------------- проводка

    @Test fun rendererPlacesGlyphsOnTheCachedPathWithAFrameIndependentBox() {
        val r = src("data/TextRenderer.kt")
        assertTrue("box: TextFx = fx" in r)
        assertTrue("TextPathMath.cached(fx, layoutW, size)" in r)
        assertTrue("TextPathMath.placeGlyph(" in r)
        assertTrue("if (!fx.active && !box.active) return render(" in r)
    }

    @Test fun viewModelEvaluatesKeysForCanvasExportRasterAndUndo() {
        val vm = src("ui/MainViewModel.kt")
        assertTrue("textFxNow(m, frame)" in vm && "textFxBox(m))" in vm)                               // холст
        assertTrue("TextFxTracks.at(tm.id, tm.fx, pf.toFloat(), anim.tracks, baseCopy)" in vm)          // экспорт
        assertTrue("it.isText && textAnimated(it) && (symMembers == null" in vm)
        assertTrue("if (!m.isText || !textAnimated(m)) continue" in vm)                                  // Play/скраббинг
        assertTrue("for (tid in TextFxTracks.ids(id)) if (tracks[tid]?.keyAt(f) != null) out += tid" in vm)   // кривые
        assertTrue("oldTextKeys[m.id] != newTextKeys[m.id]" in vm)                                       // Undo/Redo
        assertTrue("TextFxTracks.ids(id).forEach { all += it }" in vm)                                   // удаление слоя
        assertTrue("if (_textPathDraw.value) { textPathUp(pts); return }" in vm)                         // «Кисть пути»
        assertTrue("if (_textPathDraw.value && !_boneMode.value) return pathDown(sx, sy)" in vm)
        for (f in listOf("fun setTextParam(", "fun addTextKey(", "fun deleteTextKey(", "fun setTextLayout(", "fun setTextPathKind(", "fun setTextPathDraw("))
            assertTrue(f, f in vm)
    }

    @Test fun inspectorHasPathControlsKeyButtonsAndACollapsibleFontLibrary() {
        val ui = src("ui/inspector/InspectorPanel.kt")
        assertTrue("private fun FontLibrarySection(" in ui)
        val lib = ui.substring(ui.indexOf("private fun FontLibrarySection("), ui.indexOf("private fun TextKeyRow("))
        assertTrue("rememberSaveable { mutableStateOf(false) }" in lib)   // свёрнута по умолчанию
        assertTrue("Импорт шрифта (TTF, OTF)" in lib)                      // импорт - внутри блока
        assertTrue("vm.setTextParam(TextFxTracks.SHAKE, v)" in ui && "vm.setTextParam(TextFxTracks.PATH, v)" in ui)
        assertTrue("TextKeyRow(t, TextFxTracks.SHAKE_HZ, vm)" in ui)
        assertTrue("vm.setTextPathDraw(!t.drawing)" in ui)
    }

    @Test fun translationsCoverEveryNewString() {
        val i18n = File("../tools/i18n")
        val ru = File(i18n, "pairs2.py").readText()
        val zh = File(i18n, "pairs_zh.py").readText()
        val ja = File(i18n, "pairs_ja.py").readText()
        for ((r, en) in listOf("Библиотека шрифтов" to "Font library", "Кисть пути" to "Path brush", "По пути" to "Along a path",
            "Раскладка текста" to "Text layout", "Скорость по пути" to "Speed along path", "Обратное направление" to "Reverse direction")) {
            assertTrue(r, "\n$r|$en\n" in ru)
            assertTrue("zh $en", "\n$en|" in zh)
            assertTrue("ja $en", "\n$en|" in ja)
        }
        for (dir in listOf("values", "values-en", "values-zh-rCN", "values-ja"))
            assertTrue(dir, File("src/main/res/$dir/strings.xml").readText().contains("ui_font_library"))
    }

    @Test fun docsDescribeTheRelease() {
        val docs = File("../docs")
        assertTrue(File(docs, "CHANGELOG_RU.md").readText().contains("## 0.6.3"))
        assertTrue(File(docs, "RELEASE_NOTES_RU.md").readText().contains("(0.6.3)"))
        assertTrue(File(docs, "SPRINT_SETTINGS_RU.md").readText().contains("#### 0.6.3"))
        assertTrue(File(docs, "testing/TESTING_GUIDE_RU.md").readText().contains("## 114. 0.6.3"))
    }
}
