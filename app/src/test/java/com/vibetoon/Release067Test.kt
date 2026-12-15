package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.AnimationTrack
import com.vibetoon.domain.anim.Effect
import com.vibetoon.domain.anim.EffectMath
import com.vibetoon.domain.anim.EffectTracks
import com.vibetoon.domain.anim.FrameEcho
import com.vibetoon.domain.anim.Keyframe
import com.vibetoon.domain.anim.MovePath
import com.vibetoon.domain.anim.PathFollow
import com.vibetoon.domain.anim.PathLayerMath
import com.vibetoon.domain.model.GroupNode
import com.vibetoon.domain.model.LeafNode
import com.vibetoon.domain.render.LayerTransform
import com.vibetoon.domain.render.SceneBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.6.7: «Отголоски кадров» видны всегда (пауза, скраббинг, Play, экспорт) и повторяют полную позу детей (кости,
 * сетка с пинами); свой путь «Движения по пути» - сдвиг от места объекта ΔP = M_parent⁻¹·(C(s) - C(0)).
 */
class Release067Test {

    private fun src(path: String) = File("src/main/java/com/vibetoon/$path").readText()

    private fun fx(type: Int, vararg p: Pair<Int, Float>): Effect {
        val e = EffectMath.create(type)!!
        val list = e.p.toMutableList(); for ((i, v) in p) list[i] = v
        return EffectTracks.assignSlots(listOf(e.copy(p = list))).single()
    }

    private val layer = 100_011
    private val group = 100_010
    private val pathId = 100_500
    /** Прямая из (200, 300) в (300, 300): длина 100, 1 % = 1 px. */
    private val line = PathLayerMath.Path(floatArrayOf(200f, 300f, 300f, 300f), false)
    private val attach = mapOf(layer to PathFollow.Attach(pathId, false))
    private fun custom(pos: Float, orient: Float = 0f) = listOf(fx(EffectMath.MOVE_PATH, 0 to MovePath.SHAPE_CUSTOM.toFloat(), 3 to pos, 4 to 0f, 5 to orient))

    // ---------------------------------------------------------------- 1. свой путь: сдвиг от C(0)

    @Test fun customPathShiftIsRelativeToPathStart() {
        val out = FloatArray(3)
        // s = 0: объект на своём месте (раньше опорная точка прыгала в начало пути - (200, 300))
        assertTrue(MovePath.shiftAt(layer, custom(0f), line, Animation(), 0, 24, 0f, out))
        assertEquals(0f, out[0], 1e-4f); assertEquals(0f, out[1], 1e-4f)
        // 40 % эффекта + 10 % собственного «Положения на пути» = 50 px вдоль пути
        assertTrue(MovePath.shiftAt(layer, custom(40f), line, Animation(), 0, 24, 10f, out))
        assertEquals(50f, out[0], 1e-3f); assertEquals(0f, out[1], 1e-4f)
        // без своего пути (встроенная фигура) и на вырожденном пути - сдвига нет
        assertFalse(MovePath.shiftAt(layer, listOf(fx(EffectMath.MOVE_PATH, 0 to 0f)), line, Animation(), 0, 24, 0f, out))
        // 0.6.8: вырожденный путь - нулевой сдвиг (слой стоит на месте, точка пути спринта 38 его не перехватывает)
        assertTrue(MovePath.shiftAt(layer, custom(10f), PathLayerMath.Path(floatArrayOf(5f, 5f), false), Animation(), 0, 24, 0f, out))
        assertEquals(0f, out[0], 0f); assertEquals(0f, out[1], 0f)
    }

    @Test fun customPathPositionIsKeyedAndOrientIsATangentDelta() {
        // «Положение» с ключами 0 -> 100 % за 10 кадров: s(t) из ключей
        val e = custom(0f, orient = 1f).single()
        val anim = Animation(tracks = mapOf(EffectTracks.id(layer, e.slot, 3) to AnimationTrack(EffectTracks.id(layer, e.slot, 3),
            listOf(Keyframe.of(0, LayerTransform(dx = 0f)), Keyframe.of(10, LayerTransform(dx = 100f))))))
        val out = FloatArray(3)
        assertTrue(MovePath.shiftAt(layer, listOf(e), line, anim, 5, 24, 0f, out))
        assertEquals(50f, out[0], 1.5f)
        // «По касательной» по прямой - поворота нет (разница касательных, а не абсолютный угол пути)
        val bent = PathLayerMath.Path(floatArrayOf(0f, 0f, 100f, 0f, 100f, 100f), false)
        assertTrue(MovePath.shiftAt(layer, listOf(e), bent, Animation(), 0, 24, 0f, out))
        assertEquals(0f, out[2], 1e-4f)
        assertTrue(MovePath.shiftAt(layer, custom(75f, orient = 1f), bent, Animation(), 0, 24, 0f, out))
        assertEquals((Math.PI / 2).toFloat(), out[2], 1e-3f)
        assertEquals(100f, out[0], 1e-3f); assertEquals(50f, out[1], 1e-3f)
    }

    @Test fun customIdsAndShiftsOnlyForCustomMovePath() {
        val anim = Animation()
        val fxMap = mapOf(layer to custom(30f), 100_012 to listOf(fx(EffectMath.MOVE_PATH, 0 to 0f)))
        val att = attach + (100_012 to PathFollow.Attach(pathId, false)) + (100_013 to PathFollow.Attach(pathId, false))
        assertEquals(setOf(layer), MovePath.customIds(att, fxMap, anim, 0))
        val sh = MovePath.customShifts(att, mapOf(pathId to line), fxMap, anim, 0, 24) { 0f }
        assertEquals(setOf(layer), sh.keys)
        assertEquals(30f, sh.getValue(layer)[0], 1e-3f)
        assertTrue(MovePath.customShifts(emptyMap(), mapOf(pathId to line), fxMap, anim, 0, 24) { 0f }.isEmpty())
        assertTrue(MovePath.customIds(att, emptyMap(), anim, 0).isEmpty())
    }

    // ---------------------------------------------------------------- 2. SceneBuilder: сдвиг в осях родителя

    private fun leafQuad(groupT: LayerTransform, shifts: Map<Int, FloatArray>, places: Map<Int, FloatArray> = emptyMap()): FloatArray {
        val roots = listOf(GroupNode(group, "g", true, 1f, "norm", listOf(LeafNode(layer, "ball", true, 1f, "norm", false, 0, 0, 10, 10)), 0f, 0f))
        val sc = SceneBuilder.buildTree(roots, 1000, 1000, mapOf(group to groupT), pathPlaces = places, pathShifts = shifts)
        return sc.selectionQuads.getValue(layer)
    }

    @Test fun shiftInsideTransformedGroupFollowsTheCurveOnCanvas() {
        val sh = mapOf(layer to floatArrayOf(40f, 0f, 0f))
        // группа сдвинута и увеличена в 2 раза: сдвиг на холсте - ровно 40 px (M_parent⁻¹ снимает масштаб группы)
        val g = LayerTransform(dx = 30f, dy = 50f, scaleX = 2f, scaleY = 2f)
        val q0 = leafQuad(g, emptyMap()); val q1 = leafQuad(g, sh)
        assertEquals(40f, q1[0] - q0[0], 1e-3f); assertEquals(0f, q1[1] - q0[1], 1e-3f)
        assertEquals(q0[2] - q0[0], q1[2] - q1[0], 1e-3f)   // размер слоя не меняется
        // повёрнутая на 90° группа: сдвиг вдоль пути на холсте - всё равно +40 по x
        val r = LayerTransform(rotation = (Math.PI / 2).toFloat())
        val r0 = leafQuad(r, emptyMap()); val r1 = leafQuad(r, sh)
        assertEquals(40f, r1[0] - r0[0], 1e-3f); assertEquals(0f, r1[1] - r0[1], 1e-3f)
        // абсолютное прикрепление спринта 38 (точка пути) - как раньше, и оно главнее сдвига
        val p = leafQuad(LayerTransform(), sh, mapOf(layer to floatArrayOf(500f, 500f, 0f)))
        assertEquals(495f, p[0], 1e-3f); assertEquals(495f, p[1], 1e-3f)
    }

    // ---------------------------------------------------------------- 3. «Нарисовать путь»: s = 0 в опорной точке

    @Test fun drawnStrokeStartsAtObjectAnchorAndGuidePassesThroughIt() {
        val stroke = listOf(10f, 20f, 60f, 20f, 60f, 70f)
        assertEquals(listOf(100f, 200f, 150f, 200f, 150f, 250f), MovePath.anchorStroke(stroke, 100f to 200f))
        assertSame(stroke, MovePath.anchorStroke(stroke, null))
        assertSame(stroke, MovePath.anchorStroke(stroke, 10f to 20f))
        // 0.6.8: пунктир неподвижен - начало пути в опорной точке покоя (0, 0), не зависит от сдвига кадра
        val g = MovePath.customGuide(line)
        assertNotNull(g); g!!
        assertEquals(0f, g[0], 1e-4f); assertEquals(0f, g[1], 1e-4f)
        assertEquals(100f, g[2], 1e-4f)
    }

    // ---------------------------------------------------------------- 4. «Отголоски»: копии не пропадают

    @Test fun echoCopyIdsAreStableAcrossFrames() {
        val e = fx(EffectMath.FRAME_ECHO, 0 to 3f, 1 to 2f, 2 to 0.6f)
        val a = FrameEcho.copies(mapOf(layer to listOf(e)), Animation(), 10)
        val b = FrameEcho.copies(mapOf(layer to listOf(e)), Animation(), 11)
        assertEquals(a.map { it.id }, b.map { it.id })          // пул - те же id (псевдонимы и узлы не рвутся)
        assertEquals(listOf(4, 6, 8), a.map { it.frame })
        assertEquals(listOf(5, 7, 9), b.map { it.frame })        // кадр копии - t - k·шаг от текущего
    }

    @Test fun formAliasTableKeepsEchoAliases() {
        val vm = src("ui/MainViewModel.kt")
        val body = vm.substringAfter("private fun refreshFormAliases() {").substringBefore("\n    }\n")
        assertTrue(body, "val a = withEchoAliases(buildAliases(_frame.value))" in body)
        assertTrue("sc.aliases = withEchoAliases(sc.aliases)" in vm)
        // разогрев Play собирает чужие кадры - копии текущего кадра восстанавливаются
        val pre = vm.substringAfter("private fun prebuildPlayScene(f: Int) {").substringBefore("\n    }\n")
        assertTrue(pre, "updateEchoes()" in pre)
    }

    @Test fun echoMeshCopiesSolvePinsOnTheirFrameOnCanvasAndExport() {
        val vm = src("ui/MainViewModel.kt")
        assertTrue("echoMeshOffsets(c.src, m, c.frame, base, _animation.value, _fx.value, echoArap)" in vm)
        assertTrue("PuppetMath.addTo(m, v, ps, PuppetMath.offsets(c.src, ps.size, c.frame, baseCopy, anim, true), sz.first, sz.second, lt.scaleX, lt.scaleY)" in vm)
        assertTrue("if (memo.size >= ECHO_ARAP_LIMIT) memo.clear()" in vm)
    }

    @Test fun customPathIsWiredOnCanvasExportAndDrawFlow() {
        val vm = src("ui/MainViewModel.kt")
        assertTrue("val shifts = fxPathShifts(options)" in vm && "pathShifts = shifts," in vm)   // 0.6.8: один расчёт на сборку
        assertTrue("pathShifts = com.vibetoon.domain.anim.MovePath.customShifts(sceneOptions.attachments, sceneOptions.paths, fxf, anim, pf, st.fps)" in vm)
        assertTrue("attachToPath(id, pid, keepOffset = true)" in vm)
        assertTrue("attachToPath(id, pathId, keepOffset = true)" in vm)
        assertTrue("if (!keepOffset && !_animation.value.hasTrack(id))" in vm)
        assertTrue("com.vibetoon.domain.anim.MovePath.anchorStroke(pts, restPivot(id))" in vm)
        assertTrue("customPathGuide(sel, pm, p)?.let" in vm)
        val sb = src("domain/render/SceneBuilder.kt")
        assertTrue("pathShifts: Map<Int, FloatArray> = emptyMap()" in sb)
        assertTrue("pw0[n.id] = parentWorld   // 0.6.7" in sb)
    }

    @Test fun docsDescribeTheRelease() {
        fun doc(rel: String) = File("../$rel").readText()
        val log = doc("docs/CHANGELOG_RU.md")
        assertTrue(log.indexOf("## 0.6.7") in 0 until log.indexOf("## 0.6.6"))
        assertTrue(doc("docs/RELEASE_NOTES_RU.md").contains("(0.6.7)"))
        assertTrue(doc("docs/SPRINT_SETTINGS_RU.md").contains("#### 0.6.7"))
        assertTrue(doc("docs/testing/TESTING_GUIDE_RU.md").contains("## 118. 0.6.7"))
    }
}
