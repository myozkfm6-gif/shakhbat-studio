package com.vibetoon

import com.vibetoon.domain.anim.Curve
import com.vibetoon.domain.anim.EasingType
import com.vibetoon.domain.anim.Mesh
import com.vibetoon.domain.anim.MeshMath
import com.vibetoon.domain.anim.MeshPaint
import com.vibetoon.domain.anim.Pin
import com.vibetoon.domain.anim.PinChains
import com.vibetoon.domain.anim.PuppetMath
import com.vibetoon.domain.paint.PaintRefusal
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import com.vibetoon.domain.render.OpenRenderKick
import com.vibetoon.domain.ui.CurveEditorLayout
import com.vibetoon.domain.ui.CurvePreviewBall
import com.vibetoon.domain.ui.HandleFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 0.6.0:
 *  1) шарик-предпросмотр в «Кривой выбранных ключей» ([CurvePreviewBall]);
 *  2) точная причина отказа штриха/градиента ([PaintRefusal]), mip-уровни на Mali цепочкой blit, догрузка видимых
 *     рисунков после открытия проекта ([OpenRenderKick]);
 *  3) рамка трансформации по нарисованному, а не по холсту ([HandleFrame]);
 *  4) несколько цепочек пинов на одном рисунке ([PinChains]) и ручная кисть/ластик сетки ([MeshPaint]).
 */
class Release060Test {

    // ================================================================ 1. Шарик кривой

    @Test fun ballTrackFollowsTheLayout() {
        assertEquals(CurvePreviewBall.Axis.HORIZONTAL, CurvePreviewBall.axis(CurveEditorLayout.Mode.SIDE))
        assertEquals(CurvePreviewBall.Axis.VERTICAL, CurvePreviewBall.axis(CurveEditorLayout.Mode.STACK))
    }

    @Test fun landscapeTrackSitsUnderTheGraph() {
        val plan = CurveEditorLayout.Plan(CurveEditorLayout.Mode.SIDE, 400f, 360f, 300f, 360f)
        val s = CurvePreviewBall.split(plan)
        assertEquals(CurvePreviewBall.Axis.HORIZONTAL, s.axis)
        assertEquals(400f, s.graphWidthDp, 0.01f)
        assertEquals(400f, s.trackWidthDp, 0.01f)
        assertEquals(CurvePreviewBall.TRACK_DP, s.trackHeightDp, 0.01f)
        // график + зазор + дорожка = прежняя высота графика
        assertEquals(360f, s.graphHeightDp + CurvePreviewBall.TRACK_GAP_DP + s.trackHeightDp, 0.01f)
    }

    @Test fun portraitTrackIsVerticalOnTheRight() {
        val plan = CurveEditorLayout.Plan(CurveEditorLayout.Mode.STACK, 340f, 340f, 340f, 300f)
        val s = CurvePreviewBall.split(plan)
        assertEquals(CurvePreviewBall.Axis.VERTICAL, s.axis)
        assertEquals(340f, s.graphHeightDp, 0.01f)
        assertEquals(340f, s.trackHeightDp, 0.01f)
        assertEquals(CurvePreviewBall.TRACK_DP, s.trackWidthDp, 0.01f)
        assertEquals(340f, s.graphWidthDp + CurvePreviewBall.TRACK_GAP_DP + s.trackWidthDp, 0.01f)
    }

    @Test fun smallGraphKeepsItsMinimumAndDropsTheTrack() {
        val min = CurveEditorLayout.MIN_GRAPH_DP
        val s = CurvePreviewBall.split(CurveEditorLayout.Plan(CurveEditorLayout.Mode.STACK, min, min, min, 200f))
        assertEquals(0f, s.trackWidthDp, 0.01f)
        assertEquals(min, s.graphWidthDp, 0.01f)
        // чуть больше минимума - дорожка уже, но график не меньше минимума
        val s2 = CurvePreviewBall.split(CurveEditorLayout.Plan(CurveEditorLayout.Mode.STACK, min + 20f, min + 20f, min, 200f))
        assertTrue(s2.graphWidthDp >= min - 0.01f)
        assertTrue(s2.trackWidthDp in 0f..CurvePreviewBall.TRACK_DP)
    }

    @Test fun ballLoopsInPeriodAndHoldsAtTheEnd() {
        assertEquals(0f, CurvePreviewBall.timeAt(0L), 1e-6f)
        assertEquals(0.5f, CurvePreviewBall.timeAt(CurvePreviewBall.PERIOD_MS / 2L), 1e-4f)
        assertEquals(1f, CurvePreviewBall.timeAt(CurvePreviewBall.PERIOD_MS.toLong()), 1e-6f)
        assertEquals(1f, CurvePreviewBall.timeAt(CurvePreviewBall.PERIOD_MS + CurvePreviewBall.HOLD_MS - 1L), 1e-6f)
        assertEquals(0f, CurvePreviewBall.timeAt((CurvePreviewBall.PERIOD_MS + CurvePreviewBall.HOLD_MS).toLong()), 1e-6f)
        assertEquals(1200, CurvePreviewBall.PERIOD_MS)   // 1.2 с, как просили
        assertTrue(CurvePreviewBall.timeAt(-100L) in 0f..1f)
    }

    @Test fun ballValueIsTheCurveValue() {
        assertEquals(0.5f, CurvePreviewBall.value(Curve.LINEAR, 0.5f), 1e-3f)
        val easeIn = Curve.of(EasingType.EASE_IN)
        assertTrue("плавное начало отстаёт от линейной", CurvePreviewBall.value(easeIn, 0.3f) < 0.3f)
        assertEquals(0f, CurvePreviewBall.value(Curve.LINEAR, Float.NaN), 1e-6f)
    }

    @Test fun ballPositionMapsTheVisibleRange() {
        assertEquals(0.5f, CurvePreviewBall.position(0.5f, 0f, 1f), 1e-6f)
        // перелёт 120% при видимом диапазоне -0.2..1.2
        assertEquals((1.2f + 0.2f) / 1.4f, CurvePreviewBall.position(1.2f, -0.2f, 1.2f), 1e-5f)
        assertEquals(1f, CurvePreviewBall.position(5f, 0f, 1f), 1e-6f)
        assertEquals(0f, CurvePreviewBall.position(Float.NaN, 0f, 1f), 1e-6f)
        assertEquals(0f, CurvePreviewBall.position(0.5f, 1f, 1f), 1e-6f)
    }

    @Test fun ballIsWiredIntoTheDialogOnly() {
        val ed = kt("ui/timeline/CurveEditor.kt")
        assertTrue(ed.contains("rememberInfiniteTransition"))
        assertTrue(ed.contains("CurvePreviewBall.split("))
        assertTrue(ed.contains("private fun CurveBallTrack("))
        // без GL и без обновления сцены
        val track = ed.substringAfter("private fun CurveBallTrack(")
        assertFalse(track.substringBefore("\n}\n").contains("RenderHost"))
        assertFalse(track.substringBefore("\n}\n").contains("pushScene"))
    }

    // ================================================================ 2. Ошибки

    @Test fun refusalCodesMatchNative() {
        val h = File(app(), "cpp/render/PaintRefusal.h").readText()
        for ((name, v) in listOf("kNone" to PaintRefusal.NONE, "kNoTexture" to PaintRefusal.NO_TEXTURE, "kNoContext" to PaintRefusal.NO_CONTEXT,
            "kNoMemory" to PaintRefusal.NO_MEMORY, "kNotRenderable" to PaintRefusal.NOT_RENDERABLE, "kBackupFailed" to PaintRefusal.BACKUP_FAILED,
            "kGlError" to PaintRefusal.GL_ERROR, "kReplaced" to PaintRefusal.REPLACED)) {
            assertTrue("$name = $v", Regex("""$name\s*=\s*$v\b""").containsMatchIn(h))
        }
    }

    @Test fun everyRefusalHasItsOwnExactMessage() {
        val msgs = (PaintRefusal.NO_TEXTURE..PaintRefusal.REPLACED).map { PaintRefusal.message(it) }
        assertEquals(msgs.size, msgs.toSet().size)
        for (m in msgs) {
            assertTrue(m, m.startsWith("Слой не готов к рисованию: "))
            assertTrue("не общее сообщение: $m", m != PaintRefusal.GENERIC)
        }
        assertEquals(PaintRefusal.GENERIC, PaintRefusal.message(PaintRefusal.NONE))
        assertEquals(PaintRefusal.GENERIC, PaintRefusal.message(99))
        assertTrue(PaintRefusal.message(PaintRefusal.NOT_RENDERABLE, true) != PaintRefusal.message(PaintRefusal.NOT_RENDERABLE, false))
    }

    @Test fun refusalFixReloadsOnlyWhatCanBeReloaded() {
        assertEquals(PaintRefusal.Fix.RELOAD_LAYER, PaintRefusal.fix(PaintRefusal.NO_TEXTURE, false))
        assertEquals(PaintRefusal.Fix.RELOAD_LAYER, PaintRefusal.fix(PaintRefusal.NOT_RENDERABLE, true))
        assertEquals(PaintRefusal.Fix.RETRY, PaintRefusal.fix(PaintRefusal.NOT_RENDERABLE, false))
        assertEquals(PaintRefusal.Fix.RETRY, PaintRefusal.fix(PaintRefusal.BACKUP_FAILED, true))
        assertEquals(PaintRefusal.Fix.NONE, PaintRefusal.fix(PaintRefusal.NONE, true))
        assertTrue(PaintRefusal.reloadFromFile(PaintRefusal.NO_TEXTURE, false))
        assertFalse(PaintRefusal.reloadFromFile(PaintRefusal.GL_ERROR, true))
    }

    @Test fun gradientRefusalNamesTheReason() {
        assertEquals(PaintRefusal.message(PaintRefusal.REPLACED), PaintRefusal.gradientMessage(PaintRefusal.REPLACED))
        assertEquals("Не удалось применить градиент", PaintRefusal.gradientMessage(PaintRefusal.NONE))
    }

    @Test fun staleHoldIsReleasedOnlyWhenSafe() {
        assertTrue(PaintRefusal.staleHold(true, false, false, "a.png", "a.png"))
        assertFalse(PaintRefusal.staleHold(true, true, false, "a.png", "a.png"))   // Play
        assertFalse(PaintRefusal.staleHold(true, false, true, "a.png", "a.png"))   // рисунок грузится
        assertFalse(PaintRefusal.staleHold(true, false, false, "a.png", "b.png"))  // показан другой рисунок
        assertFalse(PaintRefusal.staleHold(false, false, false, "a.png", "a.png"))
        assertFalse(PaintRefusal.staleHold(true, false, false, null, null))
    }

    @Test fun refusalReasonIsWiredFromNativeToTheArtist() {
        val paint = File(app(), "cpp/render/Paint.cpp").readText()
        assertTrue(paint.contains("paintRefusal_ = paintrefusal::kNoTexture"))
        assertTrue(paint.contains("paintRefusal_ = paintrefusal::kBackupFailed"))
        assertTrue(paint.contains("paintRefusal_ = paintrefusal::kReplaced"))
        assertTrue(File(app(), "cpp/jni/RenderBridge.cpp").readText().contains("paintRefusal"))
        assertTrue(kt("nativebridge/RenderNative.kt").contains("external fun paintRefusal(renderer: Long): Int"))
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("private fun recoverPaintLayer("))
        assertTrue(vm.contains("recoverPaintLayer(layer, why, gradient = true)"))
        assertTrue(vm.contains("PaintRefusal.staleHold("))
    }

    @Test fun maliBuildsMipsByBlit() {
        val pol = File(app(), "cpp/render/UploadVerifyPolicy.h").readText()
        assertTrue(pol.contains("23090RA98G"))
        assertTrue(pol.contains("inline bool mipsByBlit(const State& s)"))
        val r = File(app(), "cpp/render/Renderer.cpp").readText()
        assertTrue(r.contains("void Renderer::refreshMips(GLuint tex, int w, int h)"))
        assertTrue(r.contains("glBlitFramebuffer"))
        val paint = File(app(), "cpp/render/Paint.cpp").readText()
        assertTrue(paint.contains("if (uploadverify::mipsByBlit(uploadVerify_)) { refreshMips("))
    }

    @Test fun openKickRunsWhileUploadsArePending() {
        assertTrue(OpenRenderKick.keepKicking(0L, true, 0))
        assertTrue(OpenRenderKick.keepKicking(500L, false, 2))
        assertFalse(OpenRenderKick.keepKicking(500L, false, 0))
        assertFalse("не дольше MAX_MS", OpenRenderKick.keepKicking(OpenRenderKick.MAX_MS, true, 4))
        assertEquals(OpenRenderKick.EXTRA_FRAMES, OpenRenderKick.nextExtra(true, 0))
        assertEquals(1, OpenRenderKick.nextExtra(false, 2))
        assertEquals(0, OpenRenderKick.nextExtra(false, 0))
    }

    @Test fun openKickReloadsVisibleDrawingsWithoutTexture() {
        assertTrue(OpenRenderKick.needsResync(true, null))
        assertTrue(OpenRenderKick.needsResync(true, intArrayOf(0, 0)))
        assertFalse(OpenRenderKick.needsResync(true, intArrayOf(512, 512)))
        assertFalse(OpenRenderKick.needsResync(false, null))
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("pushScene(); kickRenderAfterOpen(id)"))
        assertTrue(vm.contains("private fun kickRenderAfterOpen("))
    }

    // ================================================================ 3. Рамка трансформации по рисунку

    private val canvasQuad = floatArrayOf(0f, 0f, 1000f, 0f, 1000f, 800f, 0f, 800f)

    @Test fun frameFitsTheDrawingInsideACanvasSizedLayer() {
        val drawing = floatArrayOf(400f, 300f, 500f, 300f, 500f, 380f, 400f, 380f)
        val f = HandleFrame.fit(canvasQuad, listOf(drawing))!!
        for (i in 0 until 8) assertEquals(drawing[i], f[i], 1e-3f)
    }

    @Test fun frameKeepsTheLayerRotation() {
        // слой повёрнут на 30°: рамка по рисунку - тот же поворот, а не осевой bbox
        val a = Math.toRadians(30.0); val c = cos(a).toFloat(); val s = sin(a).toFloat()
        fun p(u: Float, v: Float) = floatArrayOf(100f + u * 1000f * c - v * 800f * s, 50f + u * 1000f * s + v * 800f * c)
        val q = p(0f, 0f) + p(1f, 0f) + p(1f, 1f) + p(0f, 1f)
        val part = p(0.4f, 0.4f) + p(0.6f, 0.4f) + p(0.6f, 0.5f) + p(0.4f, 0.5f)
        val f = HandleFrame.fit(q, listOf(part))!!
        for (i in 0 until 8) assertEquals(part[i], f[i], 1e-2f)
        val uv = HandleFrame.local(q, f[0], f[1])!!
        assertEquals(0.4f, uv[0], 1e-4f); assertEquals(0.4f, uv[1], 1e-4f)
    }

    @Test fun groupFrameCoversEveryDrawing() {
        val a = floatArrayOf(100f, 100f, 200f, 100f, 200f, 200f, 100f, 200f)
        val b = floatArrayOf(600f, 500f, 700f, 500f, 700f, 650f, 600f, 650f)
        val f = HandleFrame.fit(canvasQuad, listOf(a, b))!!
        assertEquals(100f, f[0], 1e-3f); assertEquals(100f, f[1], 1e-3f)
        assertEquals(700f, f[4], 1e-3f); assertEquals(650f, f[5], 1e-3f)
    }

    @Test fun emptyOrBrokenContentKeepsTheLayerFrame() {
        assertNull(HandleFrame.fit(canvasQuad, emptyList()))
        assertNull(HandleFrame.fit(canvasQuad, listOf(floatArrayOf(5f, 5f, 5f, 5f, 5f, 5f, 5f, 5f))))
        assertNull(HandleFrame.local(floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f), 1f, 1f))
        val content = floatArrayOf(1f, 1f, 2f, 1f, 2f, 2f, 1f, 2f)
        assertSame(canvasQuad, HandleFrame.choose(true, canvasQuad, null))
        assertSame(canvasQuad, HandleFrame.choose(false, canvasQuad, content))
        assertSame(content, HandleFrame.choose(true, canvasQuad, content))
        assertSame(canvasQuad, HandleFrame.choose(true, canvasQuad, floatArrayOf(Float.NaN, 0f, 0f, 0f, 0f, 0f, 0f, 0f)))
    }

    @Test fun frameByDrawingIsASettingOnByDefault() {
        assertTrue(HandleFrame.DEFAULT)
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("HandleFrame.choose(appSettings()?.frameByDrawing != false, layerQ, handleContentQuad(id, layerQ))"))
        assertTrue(vm.contains("p.getBoolean(com.vibetoon.domain.ui.HandleFrame.PREF, com.vibetoon.domain.ui.HandleFrame.DEFAULT)"))
        val theme = kt("ui/theme/AppTheme.kt")
        assertTrue(theme.contains("var transformFrameByDrawing by mutableStateOf("))
        assertTrue(theme.contains("putBoolean(com.vibetoon.domain.ui.HandleFrame.PREF, transformFrameByDrawing)"))
        val dlg = kt("ui/shell/SettingsDialog.kt")
        assertTrue(dlg.contains("\"Transform Frame by Drawing\" to \"Рамка трансформации по рисунку\""))
        assertTrue(dlg.contains("item.title == \"Transform Frame by Drawing\" && st != null) Switch("))
        // ручка поворота и опорная точка не тронуты
        assertTrue(kt("domain/ui/LayerHandles.kt").contains("ROTATE"))
    }

    // ================================================================ 4. Цепочки пинов

    @Test fun pinsGroupByChainInAddOrder() {
        val pins = listOf(Pin(0.1f, 0.1f), Pin(0.2f, 0.2f, chain = 1), Pin(0.3f, 0.3f), Pin(0.4f, 0.4f, chain = 1), Pin(0.5f, 0.5f, chain = 3))
        val g = PinChains.groups(pins)
        assertEquals(3, g.size)
        assertTrue(g[0].contentEquals(intArrayOf(0, 2)))
        assertTrue(g[1].contentEquals(intArrayOf(1, 3)))
        assertTrue(g[2].contentEquals(intArrayOf(4)))
        assertEquals(3, PinChains.count(pins))
        assertEquals(4, PinChains.next(pins))
        assertEquals(0, PinChains.next(emptyList()))
        assertEquals(2, PinChains.ordinal(pins, 1))
        assertEquals(-1, PinChains.ordinal(pins, 7))
        assertTrue(PinChains.links(pins).contentEquals(intArrayOf(0, 2, 1, 3)))
    }

    @Test fun newPinGoesIntoTheCurrentChain() {
        val pins = listOf(Pin(0.1f, 0.1f), Pin(0.2f, 0.2f, chain = 2))
        assertEquals(5, PinChains.target(pins, 5, 0))   // «Новая цепочка»
        assertEquals(2, PinChains.target(pins, null, 1))   // цепочка выбранного пина
        assertEquals(0, PinChains.target(pins, null, -1))
        assertEquals(PinChains.MAX_CHAIN, PinChains.clampChain(10_000))
    }

    private fun grid(): Mesh = MeshMath.generate(400, 400, 16)

    @Test fun twoChainsDeformIndependently() {
        val m = grid()
        val zero = FloatArray(m.count * 2)
        // левая прядь (x = 0.2) и правая прядь (x = 0.8), каждая из трёх пинов сверху вниз
        val left = listOf(Pin(0.2f, 0.1f, radius = 50f), Pin(0.2f, 0.5f, radius = 50f), Pin(0.2f, 0.9f, radius = 50f))
        val right = listOf(Pin(0.8f, 0.1f, radius = 50f, chain = 1), Pin(0.8f, 0.5f, radius = 50f, chain = 1), Pin(0.8f, 0.9f, radius = 50f, chain = 1))
        val pins = left + right
        // двигаем только кончик правой пряди
        val po = FloatArray(pins.size * 2); po[5 * 2] = 0.1f
        val out = PuppetMath.addTo(m, zero, pins, po, 400f, 400f)
        var leftMoved = 0f; var rightMoved = 0f
        for (k in 0 until m.count) {
            val d = abs(out[k * 2]) + abs(out[k * 2 + 1])
            if (m.u(k) < 0.35f) leftMoved = maxOf(leftMoved, d)
            if (m.u(k) > 0.7f && m.v(k) > 0.8f) rightMoved = maxOf(rightMoved, d)
        }
        assertTrue("правая прядь гнётся: $rightMoved", rightMoved > 0.02f)
        assertEquals("левая прядь не тронута", 0f, leftMoved, 1e-4f)
        // то же, что одна правая цепочка сама по себе (вклад левой - ноль)
        val alone = PuppetMath.addTo(m, zero, right, floatArrayOf(0f, 0f, 0f, 0f, 0.1f, 0f), 400f, 400f)
        for (i in out.indices) assertEquals(alone[i], out[i], 1e-4f)
    }

    @Test fun oldProjectsKeepOneChain() {
        val m = grid()
        val zero = FloatArray(m.count * 2)
        val pins = listOf(Pin(0.5f, 0.1f, radius = 120f), Pin(0.5f, 0.5f, radius = 120f), Pin(0.5f, 0.9f, radius = 120f))
        assertEquals(1, PinChains.groups(pins).size)
        val po = floatArrayOf(0f, 0f, 0f, 0f, 0.1f, 0f)
        val a = PuppetMath.addTo(m, zero, pins, po, 400f, 400f)
        val b = PuppetMath.addTo(m, zero, pins.map { it.copy() }, po, 400f, 400f)
        for (i in a.indices) assertEquals(a[i], b[i], 1e-6f)
    }

    @Test fun pinChainSurvivesSaveAndOldFilesLoad() {
        val p = ProjectData(ProjectMeta("p", "t", 100, 100), pins = mapOf(3 to listOf(Pin(0.1f, 0.2f), Pin(0.3f, 0.4f, true, 200f, chain = 2))))
        val text = ProjectJson.encode(p)
        val back = ProjectJson.decode(text).getOrThrow()
        assertEquals(0, back.pins[3]!![0].chain)
        assertEquals(2, back.pins[3]!![1].chain)
        // цепочка 0 не пишется - файл как у 0.5.9
        val old = ProjectJson.encode(p.copy(pins = mapOf(3 to listOf(Pin(0.1f, 0.2f)))))
        assertFalse(old.contains("\"c\""))
        assertEquals(0, ProjectJson.decode(old).getOrThrow().pins[3]!![0].chain)
    }

    @Test fun newChainIsWiredIntoThePanel() {
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("fun pinNewChain()"))
        assertTrue(vm.contains("PinChains.target(cur, pinChainCur, pinSel)"))
        val shell = kt("ui/shell/EditorShell.kt")
        assertTrue(shell.contains("onClick = vm::pinNewChain"))
        assertTrue(kt("ui/MainScreen.kt").contains("PIN_CHAIN_COLORS"))
    }

    // ================================================================ 4. Кисть и ластик сетки

    @Test fun meshBrushBuildsAMeshFromNothing() {
        val stroke = floatArrayOf(0.2f, 0.5f, 0.8f, 0.5f)
        val r = MeshPaint.paint(null, stroke, 60f, 400f, 400f)
        assertNotNull(r)
        r!!
        assertTrue(r.mesh.count >= 3)
        assertTrue(r.mesh.tris.isNotEmpty())
        assertEquals(r.mesh.count, r.added)
        // все вершины - в радиусе мазка и внутри слоя
        for (k in 0 until r.mesh.count) {
            assertTrue(MeshPaint.distToStroke(r.mesh.u(k) * 400f, r.mesh.v(k) * 400f, stroke, 400f, 400f) <= 60.01f)
            assertTrue(r.mesh.u(k) in 0f..1f && r.mesh.v(k) in 0f..1f)
        }
    }

    @Test fun meshBrushExtendsAndKeepsOldVertexIndices() {
        val small = MeshPaint.paint(null, floatArrayOf(0.25f, 0.25f), 50f, 400f, 400f)!!.mesh
        val r = MeshPaint.paint(small, floatArrayOf(0.7f, 0.7f, 0.75f, 0.75f), 50f, 400f, 400f)!!
        assertTrue(r.added > 0)
        assertEquals(small.count + r.added, r.mesh.count)
        for (k in 0 until small.count) {
            assertEquals(small.u(k), r.mesh.u(k), 0f)
            assertEquals(small.v(k), r.mesh.v(k), 0f)
        }
        // новая область действительно покрыта сеткой
        assertTrue(MeshPaint.insideMesh(r.mesh, 0.72f, 0.72f))
        // старая тоже
        assertTrue(MeshPaint.insideMesh(r.mesh, 0.25f, 0.25f))
        // и между ними - нет перемычки через пустое место
        assertFalse(MeshPaint.insideMesh(r.mesh, 0.5f, 0.5f))
    }

    @Test fun meshBrushOverACoveredAreaAddsNothing() {
        val m = grid()
        assertNull(MeshPaint.paint(m, floatArrayOf(0.5f, 0.5f), 40f, 400f, 400f))
    }

    @Test fun meshBrushRespectsTheVertexLimit() {
        val c = MeshPaint.candidates(null, floatArrayOf(0f, 0f, 1f, 1f), 600f, 4000f, 4000f, 10)
        assertEquals(20, c.size)
        assertEquals(MeshPaint.MIN_STEP_PX, MeshPaint.step(1f), 0f)
        assertEquals(50f, MeshPaint.step(100f), 0f)
    }

    @Test fun meshEraserRemovesOnlyTrianglesUnderTheCircle() {
        val m = grid()
        val off = FloatArray(m.count * 2)
        val hit = MeshPaint.eraseHits(m, off, 0.5f, 0.5f, 0.5f, 0.5f, 40f, 400f, 400f)
        assertTrue(hit.isNotEmpty())
        assertTrue(hit.size < m.tris.size / 3)
        for (t in hit) {
            val a = m.tris[t * 3]
            val cu = (m.u(a) + m.u(m.tris[t * 3 + 1]) + m.u(m.tris[t * 3 + 2])) / 3f
            val cv = (m.v(a) + m.v(m.tris[t * 3 + 1]) + m.v(m.tris[t * 3 + 2])) / 3f
            assertTrue("далёкий треугольник не стирается", abs(cu - 0.5f) < 0.25f && abs(cv - 0.5f) < 0.25f)
        }
        // по деформированным позициям: сдвинутая сетка стирается там, где она видна
        val moved = FloatArray(m.count * 2) { if (it % 2 == 0) 0.3f else 0f }
        val far = MeshPaint.eraseHits(m, moved, 0.1f, 0.5f, 0.1f, 0.5f, 20f, 400f, 400f)
        assertTrue(far.isEmpty())
    }

    @Test fun meshBrushAndEraserAreWired() {
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("PIN_ADD, PIN_MOVE, /** 0.6.0 */ PAINT, /** 0.6.0 */ ERASE"))
        assertTrue(vm.contains("return meshPaintDown(t, sx, sy)"))
        assertTrue(vm.contains("private fun finishMeshPaint()"))
        assertTrue(vm.contains("fun meshRadiusPreview(on: Boolean)"))
        val shell = kt("ui/shell/EditorShell.kt")
        assertTrue(shell.contains("\"Кисть сетки\", meshTool == MeshTool.PAINT"))
        assertTrue(shell.contains("\"Ластик сетки\", meshTool == MeshTool.ERASE"))
        assertTrue(shell.contains("onHold = { vm.meshRadiusPreview(it) }"))
        // показ радиуса виден и при выключенном курсоре
        assertTrue(kt("ui/MainScreen.kt").contains("(!cursorOn && b.size < 4)"))
    }

    // ================================================================ переводы и документы

    @Test fun newStringsAreTranslatedIntoFourLanguages() {
        val table = kt("ui/i18n/I18nTable.kt")
        for (ru in listOf("Новая цепочка", "Кисть сетки", "Ластик сетки", "Рамка трансформации по рисунку", "Предпросмотр кривой: шарик движется по ней",
            PaintRefusal.message(PaintRefusal.NO_TEXTURE), PaintRefusal.message(PaintRefusal.BACKUP_FAILED), PaintRefusal.message(PaintRefusal.REPLACED))) {
            assertTrue(ru, table.contains("\"$ru\" to R.string."))
        }
        val res = File(app(), "res")
        assertTrue(File(res, "values-en/strings.xml").readText().contains("Mesh eraser"))
        assertTrue(File(res, "values-zh-rCN/strings.xml").readText().contains("网格橡皮擦"))
        assertTrue(File(res, "values-ja/strings.xml").readText().contains("メッシュ消しゴム"))
        assertTrue(File(res, "values-ja/strings.xml").readText().contains("絵に合わせた変形枠"))
    }

    @Test fun docsDescribeTheRelease() {
        fun doc(path: String) = File(app(), "../../../$path").readText()
        assertTrue(doc("docs/CHANGELOG_RU.md").contains("## 0.6.0"))
        assertTrue(doc("docs/RELEASE_NOTES_RU.md").contains("(0.6.0)"))
        assertTrue(doc("docs/testing/TESTING_GUIDE_RU.md").contains("## 111. 0.6.0"))
        assertTrue(doc("docs/SPRINT_SETTINGS_RU.md").contains("#### 0.6.0"))
    }

    // ================================================================ сохранность

    @Test fun earlierFeaturesStayIntact() {
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("MeshScope"))
        assertTrue(vm.contains("staleAfterPlay += id"))
        assertTrue(File(app(), "java/com/vibetoon/domain/qr/QrPrep.kt").exists())
    }

    private fun app(): File = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }
    private fun kt(path: String) = File(app(), "java/com/vibetoon/$path").readText()
}
