package com.vibetoon

import com.vibetoon.domain.anim.Curve
import com.vibetoon.domain.anim.CurveLoop
import com.vibetoon.domain.anim.PlaybackMath
import com.vibetoon.domain.anim.PlaybackSync
import com.vibetoon.domain.input.StrokeStabilizer
import com.vibetoon.domain.paint.BrushExtras
import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.paint.DabStroker
import com.vibetoon.domain.paint.ForcedTaper
import com.vibetoon.domain.paint.SpeedThickness
import com.vibetoon.domain.paint.StrokeMode
import com.vibetoon.domain.ui.CleanAudioSpec
import com.vibetoon.domain.vector.VecKind
import com.vibetoon.domain.vector.VectorRubber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.4.8: принудительное ослабление (ForcedTaper), циклы кривой до 99, стабилизатор 6–10 без задержки старта, Play
 * на 24 FPS без пропуска коротких рисунков, резиновая линия вектора без растра, звук в панели слоёв.
 */
class Release048Test {
    private val sec = 1_000_000_000L
    private fun root(): File = listOf(File("src/main/java/com/vibetoon"), File("app/src/main/java/com/vibetoon")).first { it.isDirectory }
    private fun kt(path: String) = File(root(), path).readText()
    private fun body(s: String, head: String): String {
        val i = s.indexOf(head); assertTrue("нет $head", i >= 0)
        var depth = 0; var j = s.indexOf('{', i)
        while (j < s.length) { if (s[j] == '{') depth++ else if (s[j] == '}') { depth--; if (depth == 0) return s.substring(i, j + 1) }; j++ }
        return s.substring(i)
    }

    // ------------------------------------------------------------------ 1. принудительное ослабление

    private val on = ForcedTaper.Settings(ForcedTaper.Mode.NO_PRESSURE)
    private val brush = BrushParams(size = 20f)

    @Test fun offOrStylusKeepsTheBrushObject() {
        assertSame(brush, ForcedTaper.apply(brush, ForcedTaper.Settings(), stylus = false, dpPerPx = 1f))
        assertSame("стилус с нажимом рисует как раньше", brush, ForcedTaper.apply(brush, on, stylus = true, dpPerPx = 1f))
        assertFalse(ForcedTaper.active(on, stylus = true))
        assertTrue(ForcedTaper.active(on.copy(mode = ForcedTaper.Mode.ALWAYS), stylus = true))
        // ластик и пиксельная кисть не меняются
        val eraser = brush.copy(mode = StrokeMode.ERASE)
        assertSame(eraser, ForcedTaper.apply(eraser, on, false, 1f))
        val px = brush.copy(pixelSnap = true)
        assertSame(px, ForcedTaper.apply(px, on, false, 1f))
    }

    @Test fun fingerGetsTaperedEndsInLayerPixels() {
        val p = ForcedTaper.apply(brush, on, stylus = false, dpPerPx = 2f)
        assertTrue(p.ext.hasStartTaper && p.ext.hasEndTaper)
        assertEquals(0.10f, p.ext.startThickness, 1e-4f)
        assertEquals(ForcedTaper.DEFAULT_START_DP / 2f, p.ext.startLengthPx, 1e-3f)   // dp -> px слоя
        assertEquals(ForcedTaper.DEFAULT_END_DP / 2f, p.ext.endLengthPx, 1e-3f)
        assertEquals("скорость - когда у кисти и в общей настройке она выключена", ForcedTaper.DEFAULT_SPEED, p.ext.speedSize)
        // общая «Скорость → толщина» включена - принудительная скорость не добавляется
        assertEquals(SpeedThickness.NEUTRAL, ForcedTaper.apply(brush, on, false, 2f, globalSpeed = 50).ext.speedSize)
    }

    @Test fun ownBrushTaperWinsPerEnd() {
        val own = brush.copy(ext = BrushExtras.DEFAULT.copy(startThickness = 0.5f, startLengthPx = 80f))
        val p = ForcedTaper.apply(own, on, false, 1f)
        assertEquals("своё начало кисти не трогается", 0.5f, p.ext.startThickness, 1e-4f)
        assertEquals(80f, p.ext.startLengthPx, 1e-3f)
        assertTrue("конец без своего сужения - дополняется", p.ext.hasEndTaper)
        val ink = brush.copy(taperPx = 30f)
        assertFalse(ForcedTaper.apply(ink, on, false, 1f).ext.hasStartTaper)
    }

    @Test fun brushFlagForcesTaperEvenWhenGlobalIsOff() {
        val flagged = brush.copy(ext = BrushExtras.DEFAULT.copy(forcedTaper = true))
        val p = ForcedTaper.apply(flagged, ForcedTaper.Settings(), stylus = true, dpPerPx = 1f)
        assertTrue(p.ext.hasStartTaper && p.ext.hasEndTaper)
    }

    @Test fun taperedStrokeStartsThinAndReachesFullSize() {
        val p = ForcedTaper.apply(brush.copy(ext = brush.ext.copy(speedSize = SpeedThickness.NEUTRAL)), on.copy(speed = SpeedThickness.NEUTRAL), false, 1f)
        val s = DabStroker(p)
        val dabs = ArrayList<Float>()
        fun take(a: FloatArray) { var i = 0; while (i + DabStroker.STRIDE <= a.size) { dabs += a[i + DabStroker.R]; i += DabStroker.STRIDE } }
        take(s.begin(0f, 0f, 1f, 0L))
        for (k in 1..60) take(s.add(k * 4f, 0f, 1f, k * 8L))
        take(s.end())
        assertTrue(dabs.size > 10)
        val max = dabs.max()
        assertTrue("начало тоньше: ${dabs.first()} из $max", dabs.first() < max * 0.5f)
        assertTrue("конец тоньше: ${dabs.last()} из $max", dabs.last() < max * 0.5f)
    }

    @Test fun settingsAreSavedAndInTheUi() {
        val theme = kt("ui/theme/AppTheme.kt")
        assertTrue(theme.contains("ForcedTaper.PREF_START") && theme.contains("fun saveForcedTaper()"))
        assertEquals(ForcedTaper.Settings(ForcedTaper.Mode.ALWAYS, 300, 0, 100, 0, 200), ForcedTaper.Settings(ForcedTaper.Mode.ALWAYS, 900, -5, 140, -1, 999).sanitized())
        val vm = kt("ui/MainViewModel.kt")
        assertTrue("холст и песочница - одна функция", vm.split("ForcedTaper.apply(").size - 1 >= 2)
        val stylus = kt("ui/shell/StylusSettings.kt")
        assertTrue(stylus.contains("ForcedTaperSettings(st, compact = true)") && stylus.contains("ForcedTaperSettings(st, compact = false)"))
        assertTrue(kt("ui/shell/BrushStudioDialog.kt").contains("Принудительное ослабление у этой кисти"))
        assertTrue(kt("ui/projects/TutorialsScreen.kt").contains("TutorialStep(\"Принудительное ослабление\""))
    }

    // ------------------------------------------------------------------ 3. циклы кривой до 99

    @Test fun curveLoopGoesUpTo99() {
        assertEquals(99, CurveLoop.MAX_CYCLES)
        for (mode in CurveLoop.Mode.entries) for (n in listOf(2, 16, 17, 64, 99)) {
            val l = CurveLoop.parsePrefix(CurveLoop(mode, n).prefix() + listOf(0f))
            assertEquals("$mode ×$n сохраняется", CurveLoop(mode, n), l)
        }
        assertNull(CurveLoop.parsePrefix(listOf(-2f, 1f, 100f, 0f)))
        assertNull(CurveLoop.parsePrefix(listOf(-2f, 1f, 1f, 0f)))
        assertEquals(99, CurveLoop(CurveLoop.Mode.REPEAT, 500).clamped().cycles)
        // кривая ключа с ×64 переживает сохранение (toList -> parse)
        val c = Curve.LINEAR.looped(CurveLoop(CurveLoop.Mode.OFFSET, 64))
        val back = Curve.parse(c.toList())!!
        assertEquals(64, back.loop!!.cycles)
        // «Со смещением» ×64: ступени ровно по 1/64, конец = 1
        assertEquals(1f, back.eval(1f), 1e-4f)
        assertEquals(32f / 64f, back.eval(0.5f), 1e-3f)
        // «Повтор» ×99: середина каждого цикла - середина формы
        val rep = CurveLoop(CurveLoop.Mode.REPEAT, 99)
        for (k in listOf(0, 50, 98)) assertEquals(0.5f, rep.map((k + 0.5f) / 99f) { it }, 1e-3f)
        // «Туда-обратно» ×64 (чётное) - возвращается к началу
        assertEquals(0f, CurveLoop(CurveLoop.Mode.PING_PONG, 64).endValue(), 0f)
        assertTrue(CurveLoop(CurveLoop.Mode.PING_PONG, 64).jumpsAtEnd())
    }

    @Test fun graphStaysLightAt99Cycles() {
        assertEquals(200, CurveLoop(CurveLoop.Mode.REPEAT, 2).graphSamples())
        assertEquals(24 * 64, CurveLoop(CurveLoop.Mode.REPEAT, 64).graphSamples())
        assertEquals(99 * 24, CurveLoop(CurveLoop.Mode.REPEAT, 99).graphSamples())
        assertTrue(CurveLoop(CurveLoop.Mode.REPEAT, 99).graphSamples() <= CurveLoop.MAX_GRAPH_SAMPLES)
        // при ×99 на узком графике пунктир стыков не рисуется (сплошная штриховка), при ×8 - рисуется
        assertFalse(CurveLoop(CurveLoop.Mode.REPEAT, 99).showBoundaries(300f, 4f))
        assertTrue(CurveLoop(CurveLoop.Mode.REPEAT, 8).showBoundaries(300f, 4f))
        assertEquals(98, CurveLoop(CurveLoop.Mode.REPEAT, 99).boundaries().size)
        val editor = kt("ui/timeline/CurveEditor.kt")
        assertTrue(editor.contains("graphSamples()") && editor.contains("showBoundaries("))
    }

    // ------------------------------------------------------------------ 6. стабилизатор 6–10

    @Test fun strongStabilizerShowsTheLineRightAway() {
        for (level in listOf(6, 8, 10)) {
            val s = StrokeStabilizer(level, 2f)
            s.begin(0f, 0f, 1f)
            // короткий штрих 12 dp: раньше на уровне 10 линия стояла, пока перо не отойдёт на всю нить (~22 px)
            val out = ArrayList<StrokeStabilizer.Sample>()
            for (k in 1..6) out += s.add(k * 4f, 0f, 1f)
            assertTrue("уровень $level: линия появилась", out.isNotEmpty())
            assertTrue("уровень $level: линия ушла от точки касания: ${out.last().x}", out.last().x > 6f)
            val end = s.finish()
            assertEquals(24f, end.last().x, 1e-4f)   // конец - ровно точка отпускания
        }
    }

    @Test fun fullStrengthAfterTheRampAndFewerPoints() {
        val s = StrokeStabilizer(10, 2f)
        assertTrue(s.rampLength >= StrokeStabilizer.RAMP_MIN_DP * 2f)
        s.begin(0f, 0f, 1f)
        var points = 0
        var events = 0
        var maxLag = 0f
        for (k in 1..200) { points += s.add(k * 3f, (k % 3).toFloat(), 1f).size; events++; maxLag = maxOf(maxLag, s.lag()) }
        assertTrue("после разгона нить работает: задержка $maxLag", maxLag > s.ropeRadius * 0.5f)
        assertTrue("точек на событие немного: ${points.toFloat() / events}", points <= events * 3)
    }

    // ------------------------------------------------------------------ 6. Play на 24 FPS

    /** Play: vsync [hz], [cost] - сколько UI-поток занят после смены кадра; [paced] - новое мягкое догоняние. */
    private fun simulate(fps: Int, hz: Int, frames: Int, cost: (Int) -> Long, paced: Boolean, seconds: Double = 3.0): List<Int> {
        val vsync = sec / hz
        val shown = arrayListOf(0)
        var cur = 0; var busyUntil = 0L; var t: Long; var k = 0; var shownAt = 0L
        while (true) {
            k++; t = k * vsync
            if (t >= (seconds * sec).toLong()) break
            if (t < busyUntil) continue
            val target = PlaybackMath.frameAfter(PlaybackSync.elapsedFrames(t, fps, vsync), 0, frames, true)
            val f = if (paced) PlaybackSync.nextPaced(target, cur, true, 0L, t - shownAt, fps, 0, frames - 1, true)
                else PlaybackSync.next(target, cur, true, 0L, fps, 0, frames - 1, true)
            if (f != cur) { cur = f; shown += f; shownAt = t; busyUntil = t + cost(f) }
        }
        return shown
    }

    private fun skipped(seq: List<Int>, frames: Int): Int = seq.zipWithNext().sumOf { (a, b) -> ((b - a + frames) % frames - 1).coerceAtLeast(0) }

    @Test fun shortCellsAreNotSkippedAt24Fps() {
        // рисунки по 1–3 кадра, каждый новый рисунок грузится 60–90 мс (тяжёлые кадры на слабом планшете)
        val cost: (Int) -> Long = { f -> if (f % 3 == 0) 90_000_000L else if (f % 3 == 1) 60_000_000L else 5_000_000L }
        val old = simulate(24, 60, 48, cost, paced = false)
        val now = simulate(24, 60, 48, cost, paced = true)
        assertTrue("раньше рисунки пропускались: ${skipped(old, 48)}", skipped(old, 48) > 0)
        assertTrue("теперь не пропускаются: ${skipped(now, 48)}", skipped(now, 48) < skipped(old, 48))
        // лёгкие кадры: ровно один кадр анимации за раз, без пропусков
        val light = simulate(24, 60, 48, { 2_000_000L }, paced = true)
        assertEquals(0, skipped(light, 48))
        assertTrue(light.size >= 24 * 3 - 2)
    }

    @Test fun pacingValues() {
        assertEquals(24, PlaybackSync.PACED_MAX_FPS)
        assertEquals(6, PlaybackSync.pacedLag(24)); assertEquals(3, PlaybackSync.pacedLag(12)); assertEquals(3, PlaybackSync.pacedLag(1))
        assertEquals(20_833_333L, PlaybackSync.minShowNanos(24))
        // догоняние: кадр, показанный меньше полукадра, держится; отставание больше pacedLag - прыжок к часам
        assertEquals(5, PlaybackSync.nextPaced(8, 5, true, 0L, 5_000_000L, 24, 0, 47, true))
        assertEquals(6, PlaybackSync.nextPaced(8, 5, true, 0L, 30_000_000L, 24, 0, 47, true))
        assertEquals(20, PlaybackSync.nextPaced(20, 5, true, 0L, 30_000_000L, 24, 0, 47, true))
        assertEquals("кольцо: с последнего - на первый", 0, PlaybackSync.nextPaced(1, 47, true, 0L, 30_000_000L, 24, 0, 47, true))
        // выше 24 FPS - прежний шаг
        for (target in listOf(6, 9, 30)) assertEquals(PlaybackSync.next(target, 5, true, 0L, 60, 0, 119, true),
            PlaybackSync.nextPaced(target, 5, true, 0L, 0L, 60, 0, 119, true))
        val play = body(kt("ui/MainViewModel.kt"), "fun play() {")
        assertTrue(play.contains("PlaybackSync.nextPaced(") && play.contains("shownAt = frameTimeNanos"))
    }

    // ------------------------------------------------------------------ 6. векторы: резиновая линия

    @Test fun rubberOutlineFollowsTheGestureWithoutRaster() {
        val g = listOf(10f, 20f, 15f, 22f, 40f, 60f)
        assertEquals(listOf(10f, 20f, 40f, 60f), VectorRubber.outline(VecKind.LINE, g)!!.pts.toList())
        val r = VectorRubber.outline(VecKind.RECT, g)!!
        assertTrue(r.closed); assertEquals(4, r.size)
        assertEquals(listOf(10f, 20f, 40f, 20f, 40f, 60f, 10f, 60f), r.pts.toList())
        val e = VectorRubber.outline(VecKind.ELLIPSE, g)!!
        assertEquals(VectorRubber.ELLIPSE_SEGMENTS, e.size)
        for (i in 0 until e.size) {
            val nx = (e.pts[i * 2] - 25f) / 15f; val ny = (e.pts[i * 2 + 1] - 40f) / 20f
            assertEquals(1f, nx * nx + ny * ny, 1e-3f)
        }
        assertNull(VectorRubber.outline(VecKind.LINE, listOf(1f, 2f)))
        assertNull(VectorRubber.outline(VecKind.PRESET, g))
        // длинный «Путь» прорежается, концы сохраняются
        val long = (0 until 3000).flatMap { listOf(it.toFloat(), (it % 7).toFloat()) }
        val p = VectorRubber.outline(VecKind.PATH, long)!!
        assertEquals(VectorRubber.MAX_PATH_POINTS, p.size)
        assertEquals(0f, p.pts[0], 0f); assertEquals(2999f, p.pts[p.pts.size - 2], 0f)
        assertTrue(VectorRubber.outlineOnly(VecKind.LINE) && VectorRubber.outlineOnly(VecKind.RECT) && VectorRubber.outlineOnly(VecKind.ELLIPSE))
        assertFalse(VectorRubber.outlineOnly(VecKind.PATH))
    }

    @Test fun vectorGestureNoLongerRasterisesTheLayerPerMove() {
        val vm = kt("ui/MainViewModel.kt")
        val move = body(vm, "private fun vectorMove(")
        assertTrue(move.contains("postVecRubber(q)"))
        // для прямой и фигур растр слоя - только на отпускании
        assertTrue(move.indexOf("VectorRubber.outlineOnly(kind)) return") in 0 until move.indexOf("renderVector("))
        assertTrue(body(vm, "private fun vectorUp()").contains("onDrawn = {"))
        assertTrue(body(vm, "private fun vectorCancel()").contains("_vecRubber.value = null"))
        val screen = kt("ui/MainScreen.kt")
        assertTrue(screen.contains("VecRubberLayer(vm)"))
        // контур читается в фазе рисования Canvas (без перекомпоновки экрана на каждое движение)
        assertTrue(body(screen, "private fun VecRubberLayer(").let { it.indexOf("Canvas(") < it.indexOf("r.value") })
    }

    // ------------------------------------------------------------------ 6. звук в панели слоёв

    @Test fun audioRowActions() {
        assertEquals(8, CleanAudioSpec.ACTIONS.size)
        assertEquals(-1, CleanAudioSpec.shiftFrames(CleanAudioSpec.Action.EARLIER_FRAME, 24))
        assertEquals(24, CleanAudioSpec.shiftFrames(CleanAudioSpec.Action.LATER_SECOND, 24))
        assertEquals(-12, CleanAudioSpec.shiftFrames(CleanAudioSpec.Action.EARLIER_SECOND, 12))
        assertEquals(0, CleanAudioSpec.shiftFrames(CleanAudioSpec.Action.DELETE, 24))
        assertEquals("не раньше кадра 0", 0, CleanAudioSpec.shiftedStart(5, -24))
        assertEquals(29, CleanAudioSpec.shiftedStart(5, 24))
        assertFalse(CleanAudioSpec.enabled(CleanAudioSpec.Action.EARLIER_FRAME, 0, 0, 2, 10))
        assertFalse(CleanAudioSpec.enabled(CleanAudioSpec.Action.UP, 3, 0, 2, 10))
        assertFalse(CleanAudioSpec.enabled(CleanAudioSpec.Action.DOWN, 3, 1, 2, 10))
        assertFalse(CleanAudioSpec.enabled(CleanAudioSpec.Action.TO_PLAYHEAD, 10, 0, 1, 10))
        assertTrue(CleanAudioSpec.enabled(CleanAudioSpec.Action.DELETE, 0, 0, 1, 0))
        // порядок: дорожка меняется местами с соседней звуковой, остальные медиа на месте
        assertEquals(listOf(1, 4, 3, 2), CleanAudioSpec.reordered(listOf(1, 2, 3, 4), setOf(2, 4), 2, up = false))
        assertEquals(listOf(1, 4, 3, 2), CleanAudioSpec.reordered(listOf(1, 2, 3, 4), setOf(2, 4), 4, up = true))
        assertNull(CleanAudioSpec.reordered(listOf(1, 2, 3, 4), setOf(2, 4), 2, up = true))
        assertNull(CleanAudioSpec.reordered(listOf(1, 2, 3), setOf(2), 1, up = false))
        assertEquals("с 0:02 · 1:05", CleanAudioSpec.subtitle(48, 65 * 24, 24))
    }

    @Test fun audioRowsAreWiredIntoTheCleanLayersPanel() {
        val panel = kt("ui/shell/CleanLayersPanel.kt")
        assertTrue(panel.contains("vm.audioTracks.collectAsStateWithLifecycle()"))
        assertTrue(panel.contains("fun AudioRow(") && panel.contains("Icons.Default.MusicNote") && panel.contains("vm.toggleMuted(a.id)"))
        assertTrue(panel.contains("vm.audioRowAction(a.id, act)") && panel.contains("coachTarget(\"clean:audio\")"))
        val vm = body(kt("ui/MainViewModel.kt"), "fun audioRowAction(")
        assertTrue(vm.contains("moveClipTo(id, target)") && vm.contains("deleteSelected()") && vm.contains("checkpoint(\"audioorder\", force = true)"))
        assertTrue(kt("ui/projects/TutorialsScreen.kt").contains("TutorialStep(\"Звук в панели слоёв\""))
        assertTrue("clean:audio" in com.vibetoon.domain.tutorial.CoachMenuTargets.CLEAN_DRAW)
    }
}
