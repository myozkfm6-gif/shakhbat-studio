package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.Effect
import com.vibetoon.domain.anim.EffectCategory
import com.vibetoon.domain.anim.EffectMath
import com.vibetoon.domain.anim.EffectTracks
import com.vibetoon.domain.anim.FrameEcho
import com.vibetoon.domain.anim.MovePath
import com.vibetoon.domain.anim.TimeQuant
import com.vibetoon.domain.model.LeafNode
import com.vibetoon.domain.render.LayerTransform
import com.vibetoon.domain.render.TextureAliases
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
import kotlin.math.hypot

/**
 * 0.6.4: новые эффекты (Прогресс рисования, Контурный градиент, Сужение обводки, Свечение краёв, Повтор, Движение по
 * пути, Отголоски кадров, Квантование времени), карточки с миниатюрами и группы эффектов текста, значки режимов
 * выделения и «Копировать» рядом со «Вставить». Плюс проводка в шейдере, охвате, ViewModel, экспорте и переводах.
 */
class Release064Test {
    private val main = File("src/main/java/com/vibetoon")
    private fun src(rel: String) = File(main, rel).readText()
    private val layer = 100_001
    private val eps = 1e-3f

    private fun fx(type: Int, vararg p: Pair<Int, Float>): Effect {
        val e = EffectMath.create(type)!!
        val list = e.p.toMutableList(); for ((i, v) in p) list[i] = v
        return EffectTracks.assignSlots(listOf(e.copy(p = list))).single()
    }

    // ---------------------------------------------------------------- описания эффектов

    @Test fun newEffectsAreDescribedGroupedAndSplitBetweenShaderAndCpu() {
        val shader = listOf(EffectMath.DRAW_PROGRESS, EffectMath.CONTOUR_GRADIENT, EffectMath.STROKE_TAPER, EffectMath.EDGE_GLOW, EffectMath.REPEAT)
        val cpu = listOf(EffectMath.MOVE_PATH, EffectMath.FRAME_ECHO, EffectMath.TIME_QUANT)
        assertEquals(listOf(26, 27, 28, 29, 30), shader)
        assertEquals(listOf(31, 32, 33), cpu)
        for (t in shader + cpu) assertNotNull("def $t", EffectMath.def(t))
        for (t in shader) assertFalse("$t - проход шейдера", EffectMath.isTransform(t))
        for (t in cpu) assertTrue("$t - на CPU", EffectMath.isTransform(t))
        assertEquals(EffectCategory.CONTOUR, EffectMath.def(EffectMath.DRAW_PROGRESS)!!.category)
        assertEquals(EffectCategory.REPEAT, EffectMath.def(EffectMath.REPEAT)!!.category)
        assertEquals(EffectCategory.PATH_TIME, EffectMath.def(EffectMath.MOVE_PATH)!!.category)
        // в цепочке шейдера - только шейдерные: CPU-эффекты не дают записей
        val chain = (shader + cpu).map { EffectMath.create(it)!! }
        assertEquals(shader.size, EffectMath.records(chain, 0f).size)
        // Swing не продублирован
        assertEquals(1, EffectMath.DEFS.count { it.type == EffectMath.SWING })
        assertEquals(EffectMath.DEFS.size, EffectMath.DEFS.map { it.type }.toSet().size)
    }

    @Test fun recordsCarryTimeOnlyForAnimatedGlowAndGradient() {
        val still = EffectMath.records(listOf(fx(EffectMath.EDGE_GLOW, 5 to 0f), fx(EffectMath.CONTOUR_GRADIENT, 2 to 0f)), 3f)
        assertTrue(still.all { it[9] == 0f })   // кадр не меняется - кэш эффектов годен на Play
        val moving = EffectMath.records(listOf(fx(EffectMath.EDGE_GLOW, 5 to 1f), fx(EffectMath.CONTOUR_GRADIENT, 2 to 0.5f)), 3f)
        assertTrue(moving.all { it[9] == 3f })
    }

    // ---------------------------------------------------------------- зеркала шейдера на CPU

    @Test fun drawingProgressRevealsFromNothingToEverything() {
        for (u in listOf(0f, 0.3f, 0.99f)) {
            assertEquals(0f, EffectMath.revealVisible(0f, u + 0.005f, 0.2f), 0.02f)
            assertEquals(1f, EffectMath.revealVisible(1f, u, 0.2f), eps)
        }
        assertTrue(EffectMath.revealVisible(0.5f, 0.2f, 0.1f) > 0.99f && EffectMath.revealVisible(0.5f, 0.8f, 0.1f) < 0.01f)
        // по направлению 0°: слева направо; по кругу - доля оборота по часовой
        assertEquals(0f, EffectMath.revealDirection(0f, 0.5f, 0f), eps)
        assertEquals(1f, EffectMath.revealDirection(1f, 0.5f, 0f), eps)
        assertEquals(0.25f, EffectMath.revealClock(0.5f, 1f, 0.5f, 0.5f, 0f), eps)   // ось y вниз: «6 часов» - четверть
    }

    @Test fun contourGradientRepeatsWholeTimesAndRunsWithSpeed() {
        assertEquals(EffectMath.contourPhase(1f, 2f, 0f, 0f, 0f), EffectMath.contourPhase(1f, 2.2f, 0f, 0f, 0f), eps)   // как шейдер: целое
        assertEquals(0.5f, EffectMath.contourPhase(0f, 1f, 0f, 0.25f, 2f), eps)
        assertEquals(EffectMath.contourPhase(0.5f, 3f, 0.1f, 0f, 0f), EffectMath.contourPhase(0.5f + 2f * PI.toFloat() / 3f, 3f, 0.1f, 0f, 0f), eps)
    }

    @Test fun repeatPlacesCopiesOnCircleLineWaveAndGrid() {
        val out = FloatArray(3)
        EffectMath.repeatPlace(EffectMath.REPEAT_CIRCLE, 3, 6, 0f, 360f, 0f, out)
        assertEquals(PI.toFloat(), out[2], eps)                    // 6 копий по кругу: третья - на 180°
        EffectMath.repeatPlace(EffectMath.REPEAT_CIRCLE, 2, 3, 0f, 90f, 0f, out)
        assertEquals((PI / 2).toFloat(), out[2], eps)              // дуга 90°: последняя копия на краю дуги
        EffectMath.repeatPlace(EffectMath.REPEAT_LINE, 2, 4, 50f, 0f, 0f, out)
        assertEquals(100f, out[0], eps); assertEquals(0f, out[1], eps)
        EffectMath.repeatPlace(EffectMath.REPEAT_WAVE, 0, 4, 50f, 0f, 0f, out)
        assertEquals(0f, out[1], eps)
        EffectMath.repeatPlace(EffectMath.REPEAT_GRID, 4, 9, 10f, 0f, 0f, out)   // 3 x 3: копия 4 - центр сетки
        assertEquals(10f, out[0], eps); assertEquals(10f, out[1], eps)
        assertEquals(25, EffectMath.repeatCount(EffectMath.REPEAT_GRID, 24f))    // не больше 5 x 5 - предел выборок шейдера
        assertEquals(24, EffectMath.repeatCount(EffectMath.REPEAT_CIRCLE, 99f))
        assertEquals(2, EffectMath.repeatGridSide(6))
    }

    // ---------------------------------------------------------------- Движение по пути

    @Test fun moveAlongPathStartsInPlaceAndFollowsTheShape() {
        val out = FloatArray(3)
        val circle = fx(EffectMath.MOVE_PATH, 0 to 0f, 1 to 200f, 2 to 200f)
        assertTrue(MovePath.place(circle.p, 0f, out))
        assertEquals(0f, out[0], eps); assertEquals(0f, out[1], eps); assertEquals(0f, out[2], eps)   // эффект не сдвигает слой
        assertTrue(MovePath.place(circle.p, 50f, out))
        assertEquals(200f, hypot(out[0], out[1]), 2f)                       // половина круга - напротив, через диаметр
        assertTrue(MovePath.place(circle.p, 100f, out))
        assertEquals(0f, hypot(out[0], out[1]), 0.5f)                        // круг замкнут: 100 % - снова на месте
        // открытая прямая - туда и обратно
        assertEquals(0.5f, MovePath.fraction(150f, closed = false), eps)
        assertEquals(0.5f, MovePath.fraction(150f, closed = true), eps)
        assertEquals(0.75f, MovePath.fraction(-25f, closed = true), eps)
        // «По касательной» выключено - без поворота
        val flat = fx(EffectMath.MOVE_PATH, 0 to 0f, 1 to 200f, 2 to 200f, 5 to 0f)
        assertTrue(MovePath.place(flat.p, 25f, out)); assertEquals(0f, out[2], eps)
        assertTrue(MovePath.place(circle.p, 25f, out)); assertEquals(PI.toFloat() / 2f, abs(out[2]) % (2f * PI.toFloat()), 0.05f)
    }

    @Test fun moveAlongPathPositionIsKeyPlusIntegralOfSpeed() {
        val e = fx(EffectMath.MOVE_PATH, 3 to 10f, 4 to 24f)
        val anim = Animation()
        assertEquals(10f, EffectTracks.movePercent(layer, e, e, anim, 0, 24), eps)
        assertEquals(34f, EffectTracks.movePercent(layer, e, e, anim, 24, 24), eps)   // 24 %/с за секунду
        val t0 = LayerTransform(dx = 5f, dy = 7f)
        val moved = EffectTracks.applyTransform(layer, listOf(e), anim, 24, 24, t0)
        assertTrue(moved.dx != 5f || moved.dy != 7f)
        // без CPU-эффектов - тот же объект (никаких копий на каждом кадре Play)
        assertSame(t0, EffectTracks.applyTransform(layer, listOf(fx(EffectMath.BLUR)), anim, 24, 24, t0))
        assertSame(t0, EffectTracks.applyTransform(layer, listOf(fx(EffectMath.MOVE_PATH, 4 to 0f)), anim, 0, 24, t0))
    }

    // ---------------------------------------------------------------- Отголоски кадров

    @Test fun frameEchoPlansFadingCopiesOfPastFrames() {
        val p = listOf(3f, 2f, 0.6f, 0.5f, 0f, 0.4f, 0.6f, 1f)
        val plan = FrameEcho.plan(p, 10)
        assertEquals(listOf(8, 6, 4), plan.map { it.frame })
        assertEquals(listOf(0.6f, 0.3f, 0.15f), plan.map { it.alpha })
        assertEquals(1, FrameEcho.plan(p, 3).size)                       // до начала проекта копий нет
        assertTrue(FrameEcho.plan(p, 0).isEmpty())
        assertTrue(FrameEcho.plan(listOf(4f, 1f, 0f, 0f), 10).isEmpty())  // нулевая непрозрачность - ничего не рисуется
        assertEquals(FrameEcho.MAX, FrameEcho.plan(listOf(99f, 1f, 1f, 0f), 50).size)
    }

    @Test fun frameEchoIdsDoNotCollideAndCopiesSitUnderTheirLayer() {
        val ids = (100_000..100_050).flatMap { o -> (1..FrameEcho.MAX).map { k -> FrameEcho.id(o, k)!! } }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.all { FrameEcho.isId(it) && it >= 900_000 + 50_000 && it < 1_000_000 })
        assertEquals(100_042, FrameEcho.ownerOf(FrameEcho.id(100_042, 5)!!))
        assertNull(FrameEcho.id(5, 1)); assertNull(FrameEcho.id(100_001, 0)); assertNull(FrameEcho.id(FrameEcho.MAX_OWNER + 1, 1))
        // призраки кальки (900 000 + 8 мест на слой) не доходят до диапазона копий
        assertTrue(900_000 + (FrameEcho.MAX_OWNER - 100_000) * 8 + 7 < FrameEcho.ID_BASE)

        val e = fx(EffectMath.FRAME_ECHO, 0 to 2f, 1 to 1f, 2 to 0.5f, 3 to 0f, 4 to 0.8f)
        val copies = FrameEcho.copies(mapOf(layer to listOf(e)), Animation(), 5)
        assertEquals(listOf(3, 4), copies.map { it.frame })               // дальние - первыми (ниже)
        assertTrue(copies.all { it.owner == layer && it.tintRecord()!![0] == FrameEcho.TINT_MODE })
        val roots = listOf(LeafNode(100_000, "a", true, 1f, "norm", false, 0, 0, 10, 10), LeafNode(layer, "b", true, 1f, "norm", false, 5, 6, 20, 30))
        val tree = FrameEcho.insert(roots, FrameEcho.byOwner(copies))
        assertEquals(listOf(100_000) + copies.map { it.id } + layer, tree.map { it.id })
        assertEquals(20, (tree[1] as LeafNode).w)
        // псевдонимы: копия рисует текстуру своего слоя; таблицы слоя - и для копий
        val al = FrameEcho.aliases(TextureAliases.EMPTY, copies.map { it.id to layer })
        assertEquals(copies.map { it.id }, al.ids.toList()); assertTrue(al.primary.all { it == layer })
        assertSame(TextureAliases.EMPTY, FrameEcho.aliases(TextureAliases.EMPTY, emptyList()))
        assertEquals("pivot", FrameEcho.withCopies(mapOf(layer to "pivot"), copies)[copies[0].id])
        assertEquals(2, FrameEcho.withTints(emptyMap(), copies).size)
        assertTrue(FrameEcho.copies(mapOf(layer to listOf(fx(EffectMath.BLUR))), Animation(), 5).isEmpty())
    }

    // ---------------------------------------------------------------- Квантование времени

    @Test fun timeQuantizationStepsATweenOnTwosAndThrees() {
        assertEquals(listOf(0, 0, 2, 2, 4, 4), (0..5).map { TimeQuant.frame(it, 24, 12f, 0f) })
        assertEquals(listOf(0, 0, 0, 3, 3, 3, 6), (0..6).map { TimeQuant.frame(it, 24, 8f, 0f) })
        assertEquals((0..10).toList(), (0..10).map { TimeQuant.frame(it, 24, 24f, 0f) })   // частота проекта - без ступенек
        assertTrue((0..48).all { TimeQuant.frame(it, 24, 6f, 0.5f) <= it })                // ступень никогда не из будущего
        val kids = mapOf(layer to listOf(100_002), 100_002 to listOf(100_003))
        val on = fx(EffectMath.TIME_QUANT, 0 to 8f, 2 to 1f)
        val nested = TimeQuant.frames(mapOf(layer to listOf(on)), Animation(), 5, 24) { kids[it].orEmpty() }
        assertEquals(mapOf(layer to 3, 100_002 to 3, 100_003 to 3), nested)
        val own = TimeQuant.frames(mapOf(layer to listOf(fx(EffectMath.TIME_QUANT, 0 to 8f, 2 to 0f))), Animation(), 5, 24) { kids[it].orEmpty() }
        assertEquals(mapOf(layer to 3), own)
        assertTrue(TimeQuant.frames(mapOf(layer to listOf(on)), Animation(), 3, 24) { kids[it].orEmpty() }.isEmpty())   // кадр на ступени
    }

    // ---------------------------------------------------------------- шейдер, охват, ViewModel, экспорт

    @Test fun shaderHasEveryNewModeAndBoundsKnowTheirReach() {
        val cpp = File("src/main/cpp/render/Renderer.cpp").readText()
        for (m in 26..30) assertTrue("uMode $m", "uMode == $m)" in cpp)
        assertTrue("vec3 fxPalette(float t, int m)" in cpp)
        val lb = File("src/main/cpp/render/LayerBounds.h").readText()
        for (m in 26..29) assertTrue("case $m", "case $m:" in lb)
        assertFalse("Повтор - весь кадр", "case 30:" in lb)
        // Mali: прежняя политика mip и программ не тронута
        assertTrue("glGenerateMipmap(GL_TEXTURE_2D);" in cpp && "glUseProgram(progClip_)" in File("src/main/cpp/render/Paint.cpp").readText())
    }

    @Test fun viewModelAppliesCpuEffectsOnCanvasTweenGhostsAndExport() {
        val vm = src("ui/MainViewModel.kt")
        assertEquals(5, Regex("EffectTracks\\.applyTransform\\(").findAll(vm).count())   // холст, призраки твиннинга, экспорт, копии экспорта, 0.6.9: прицел опорной точки (liveTransform)
        assertTrue("echoById[id]?.let { c -> return@associateWith echoTransform(c) }" in vm)
        assertTrue("val t0 = if (qf != null && override[id] == null) evaluateAt(id, qf) else effective(id)" in vm)   // перетаскивание - живое
        assertTrue("updateEchoes()   // 0.6.4: копии «Отголосков кадров» этого кадра" in vm)
        assertTrue("com.vibetoon.domain.anim.FrameEcho.insertCopies(rs, echoCopies, this.roots)" in vm)
        assertTrue("for (c in echoCopies) c.tintRecord()?.let { out[c.id] = listOf(it) }" in vm)
        assertTrue("com.vibetoon.domain.anim.FrameEcho.withCopies(table0, echoCopies)" in vm)
        // 0.6.7: псевдонимы копий - одно место (pushScene и таблица форм refreshFormAliases)
        assertTrue("if (echoCopies.isEmpty()) base else com.vibetoon.domain.anim.FrameEcho.aliases(base, echoAliasPairs())" in vm)
        assertTrue("sc.aliases = withEchoAliases(sc.aliases)" in vm)
        assertTrue("val fr = quant[id] ?: frame" in vm)
        // экспорт: те же копии, ступени и тонировка
        assertTrue("val echoBase = com.vibetoon.domain.anim.FrameEcho.copies(fxf, anim, pf, roots = r)" in vm)   // 0.6.6: + водители EchoRig
        assertTrue("val tqExp = com.vibetoon.domain.anim.TimeQuant.frames(fxf, anim, pf, st.fps)" in vm)
        assertTrue("fxRecords(fxf, adjCopy, anim, pf, st.fps, tqExp)" in vm)
        // память ступеней: пересчёт только при смене кадра, анимации или эффектов
        assertTrue("if (memo != null && memo.first == f && memo.second === anim && memo.third === fxLayers) return quantMemoValue" in vm)
        // прежние закрепления
        assertTrue("withTweenRoots(this.roots)" in vm && "leafPivots = withTweenGhosts(pivotOverrides)" in vm)
        assertTrue("deformCache = exportDeformCache, crops = cropsExp" in vm)
    }

    // ---------------------------------------------------------------- интерфейс

    @Test fun selectionModesAreIconsAndCopySitsNextToPaste() {
        val icons = src("ui/shell/SelectionIcons.kt")
        assertTrue("SelMode.RECT -> drawRect(ink" in icons && "SelMode.OVAL -> drawOval(ink" in icons)
        assertTrue("PathEffect.dashPathEffect" in icons && "sparkle(" in icons)
        assertTrue("contentDescription = desc" in icons)   // название режима - для TalkBack
        val shell = src("ui/shell/EditorShell.kt")
        assertTrue("for ((m, t) in SEL_MODE_TITLES) SelModeIcon(m, t, mode == m) { vm.setSelMode(m) }" in shell)
        val copy = shell.indexOf("Button(onClick = vm::copyFragment"); val paste = shell.indexOf("if (hasFragment) OutlinedButton(onClick = vm::pasteFragment", copy)
        val cut = shell.indexOf("OutlinedButton(onClick = vm::cutFragment")
        assertTrue(copy in 0 until paste && paste < cut)
        assertEquals(1, shell.substring(copy, paste).count { it == '\n' })   // ничего между ними
        val clean = src("ui/shell/CleanDrawOverlay.kt")
        val c = clean.indexOf("PanelAction(\"Копировать фрагмент\""); val p = clean.indexOf("PanelAction(\"Вставить фрагмент\"")
        assertTrue(c in 0 until p && clean.substring(c, p).count { it == '\n' } == 1)
        assertTrue(clean.indexOf("PanelAction(\"Вырезать фрагмент\"") > p)
        assertFalse("SelMode.RECT to \"Прямоугольник\", SelMode.OVAL" in clean.replace(icons, ""))
    }

    @Test fun effectCardsShowThumbnailsAndTextEffectsAreGrouped() {
        val lib = src("ui/inspector/EffectLibrary.kt")
        assertTrue("fun EffectThumb(type: Int, modifier: Modifier = Modifier)" in lib)
        for (t in listOf("DRAW_PROGRESS", "CONTOUR_GRADIENT", "STROKE_TAPER", "EDGE_GLOW", "REPEAT", "MOVE_PATH", "FRAME_ECHO", "TIME_QUANT"))
            assertTrue(t, "EffectMath.$t ->" in lib)
        val ui = src("ui/inspector/InspectorPanel.kt")
        assertTrue("EffectThumb(def.type, Modifier.size(44.dp)" in ui)   // 0.7.4: + .alpha у выключенного «глазиком»
        val sec = ui.substring(ui.indexOf("private fun TextFxSection("), ui.indexOf("private fun TextFxGroup("))
        val groups = listOf("Появление", "Числа и время", "Движение", "Форма и путь", "Начертание")
        assertEquals(groups.sortedBy { sec.indexOf("TextFxGroup(\"$it\")") }, groups)
        assertTrue(groups.all { "TextFxGroup(\"$it\")" in sec })
        assertEquals(6, Regex("TextFxCard\\(").findAll(sec).count())
        assertTrue("TextKeyRow(t, TextFxTracks.SHAKE_HZ, vm)" in sec && "TextPathSection(t, vm)" in sec)   // ключи и путь 0.6.3 - на месте
    }

    @Test fun translationsCoverEveryNewString() {
        val i18n = File("../tools/i18n")
        val ru = File(i18n, "pairs2.py").readText()
        val zh = File(i18n, "pairs_zh.py").readText()
        val ja = File(i18n, "pairs_ja.py").readText()
        for ((r, en) in listOf("Движение по пути" to "Move Along Path", "Отголоски кадров" to "Frame Echo", "Прогресс рисования" to "Drawing Progress",
            "Контурный градиент" to "Contour Gradient", "Сужение обводки" to "Stroke Taper", "Свечение краёв" to "Edge Glow",
            "Квантование времени" to "Time Quantization", "Числа и время" to "Numbers and time", "Скорость, %/с" to "Speed, %/s")) {
            assertTrue(r, "\n$r|$en\n" in ru)
            assertTrue("zh $en", "\n$en|" in zh)
            assertTrue("ja $en", "\n$en|" in ja)
        }
    }

    @Test fun docsDescribeTheRelease() {
        val docs = File("../docs")
        assertTrue(File(docs, "CHANGELOG_RU.md").readText().contains("## 0.6.4"))
        assertTrue(File(docs, "RELEASE_NOTES_RU.md").readText().contains("(0.6.4)"))
        assertTrue(File(docs, "SPRINT_SETTINGS_RU.md").readText().contains("#### 0.6.4"))
        assertTrue(File(docs, "testing/TESTING_GUIDE_RU.md").readText().contains("## 115. 0.6.4"))
    }
}
