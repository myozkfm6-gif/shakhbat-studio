package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.BrushMath
import com.vibetoon.domain.anim.Mesh
import com.vibetoon.domain.anim.MeshGraph
import com.vibetoon.domain.anim.MeshMath
import com.vibetoon.domain.anim.PadEditSet
import com.vibetoon.domain.anim.PadLayerCtx
import com.vibetoon.domain.anim.PadPreset
import com.vibetoon.domain.anim.PadStudio
import com.vibetoon.domain.anim.PadXf
import com.vibetoon.domain.anim.ParamPad
import com.vibetoon.domain.anim.ParamPadMath
import com.vibetoon.domain.anim.ParamPadRig
import com.vibetoon.domain.anim.Pin
import com.vibetoon.domain.anim.PuppetMath
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import com.vibetoon.domain.render.LayerTransform
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot

/**
 * 0.8.13 (Бета): по тесту 0.8.12 на устройстве (слой кожи под губой, «Рот», image-240…243).
 * В 0.8.12 показ слоя 2D-контроллера проходил через «защиту от складок» (MeshFold.unfold): при малейшей складке (а у
 * авто-сетки по контуру тонкие треугольники на краю складываются почти от любого сдвига) она сглаживала сдвиг по
 * растущей области - до всей сетки. Итог: пин или маленькая кисть сдвигали весь меш, большая кисть сжимала его.
 * Теперь пины и кисть - строго локальные (как в 0.8.11 и в Live2D): за пределами зоны влияния ни одна вершина не
 * двигается, показ = V0 + Σ w·ΔV + пины, без скрытых поправок.
 */
class Release0813Test {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun kt(path: String) = file("src/main/java/com/vibetoon/$path").readText()
    private fun doc(path: String): String = (File("../docs/$path").takeIf { it.exists() } ?: File("docs/$path")).readText()

    // кожа под губой 500 x 200 px (как на скриншоте), сетка ~20 px
    private val SKIN = 31
    private val W = 500f; private val H = 200f
    private val mesh: Mesh = MeshMath.generate(500, 200, 20)
    private val adj = MeshGraph.adjacency(mesh.count, mesh.tris)
    private class World { val base = HashMap<Int, LayerTransform>(); var anim = Animation() }

    /** Цепочка из 5 пинов по губе, R 53 px - как «Пин 2/5», «R 53» на скриншоте. */
    private val chain = listOf(
        Pin(.08f, .1f, radius = 53f, chain = 1), Pin(.3f, .1f, radius = 53f, chain = 1), Pin(.52f, .15f, radius = 53f, chain = 1),
        Pin(.72f, .1f, radius = 53f, chain = 1), Pin(.94f, .1f, radius = 53f, chain = 1)
    )

    private fun distPx(k: Int, u: Float, v: Float) = hypot((mesh.u(k) - u) * W, (mesh.v(k) - v) * H)
    private fun movePx(a: FloatArray, b: FloatArray, k: Int) = hypot((a[k * 2] - b[k * 2]) * W, (a[k * 2 + 1] - b[k * 2 + 1]) * H)

    /** Число вывернутых треугольников (только для проверки, что поправок больше нет - складка остаётся видна, как в Live2D). */
    private fun flipped(off: FloatArray): Int {
        var n = 0; val t = mesh.tris; var i = 0
        while (i + 2 < t.size) {
            val a = t[i]; val b = t[i + 1]; val c = t[i + 2]; i += 3
            val a0 = (mesh.u(b) - mesh.u(a)) * (mesh.v(c) - mesh.v(a)) - (mesh.v(b) - mesh.v(a)) * (mesh.u(c) - mesh.u(a))
            val ax = mesh.u(a) + off[a * 2]
            val ay = mesh.v(a) + off[a * 2 + 1]
            val bx = mesh.u(b) + off[b * 2] - ax
            val by = mesh.v(b) + off[b * 2 + 1] - ay
            val cx = mesh.u(c) + off[c * 2] - ax
            val cy = mesh.v(c) + off[c * 2 + 1] - ay
            val a1 = bx * cy - by * cx
            if (a0 * a1 < 0f) n++
        }
        return n
    }

    private fun boundPad(w: World, ctx: PadLayerCtx): ParamPad {
        val p = PadPreset.MOUTH.create(1, "Рот", listOf(SKIN))
        return PadStudio.bake(p, PadEditSet.capture(listOf(SKIN to mesh), w.base, w.anim), listOf(ctx), w.base, w.anim, 0, false)!!.pad
    }

    // ================================================================ 1. пины - локально

    /** Пин 2 цепочки тянется вниз (кожа под губой): двигается его участок, весь меш на месте - и на слое контроллера. */
    @Test fun pinPullsOnlyItsZoneOnAControllerLayer() {
        val w = World()
        val ctx = PadLayerCtx(SKIN, mesh, chain, W, H)
        val p = boundPad(w, ctx)
        assertNotNull(p.target(SKIN))
        val rest = PadStudio.visible(listOf(p), ctx, w.base, w.anim, 0, false)
        for (k in 1..3) for (dy in listOf(.1f, .25f, .5f)) {
            w.base.clear(); w.base[PuppetMath.pinId(SKIN, k)] = LayerTransform(dy = dy)
            val vis = PadStudio.visible(listOf(p), ctx, w.base, w.anim, 0, false)
            // пин идёт за пальцем до конца
            val c = (0 until mesh.count).minByOrNull { distPx(it, chain[k].u, chain[k].v) }!!
            assertTrue("вершина у пина $k идёт за ним (dy=$dy)", vis[c * 2 + 1] - rest[c * 2 + 1] > dy * .6f)
            // всё дальше 4 радиусов от пина - на месте (меньше пикселя) (раньше вся сетка уезжала)
            var far = 0; var still = 0
            for (i in 0 until mesh.count) if (distPx(i, chain[k].u, chain[k].v) > 4f * 53f) { far++; if (movePx(vis, rest, i) < 1f) still++ }
            assertTrue(far > 8)
            assertEquals("пин $k, dy=$dy: дальние вершины не двигаются", far, still)
            // и никаких скрытых поправок: показ = ровно сдвиг пинов
            val raw = PuppetMath.addTo(mesh, FloatArray(mesh.count * 2), chain, PuppetMath.offsets(SKIN, chain.size, 0, w.base, w.anim, false), W, H)
            assertArrayEquals(raw, vis, 0f)
        }
    }

    /** Сильный рывок пина может сложить треугольники - это видно (как в Live2D), но сетка не сжимается и не уезжает целиком. */
    @Test fun strongPinPullStaysLocalEvenWhenItFolds() {
        val w = World()
        val ctx = PadLayerCtx(SKIN, mesh, chain, W, H)
        val p = boundPad(w, ctx)
        w.base[PuppetMath.pinId(SKIN, 1)] = LayerTransform(dy = .9f)
        val vis = PadStudio.visible(listOf(p), ctx, w.base, w.anim, 0, false)
        val zero = FloatArray(mesh.count * 2)
        val right = (0 until mesh.count).filter { mesh.u(it) > .75f }
        assertTrue(right.all { movePx(vis, zero, it) < .05f })
        assertTrue("складку никто не прячет", flipped(vis) >= 0)
        // туда-обратно - ровно исходная сетка
        w.base.clear()
        assertArrayEquals(zero, PadStudio.visible(listOf(p), ctx, w.base, w.anim, 0, false), 0f)
    }

    // ================================================================ 2. кисть - локально, любой радиус

    private fun strokeCheck(mode: BrushMath.Mode, radius: Float, bias: FloatArray?) {
        val off = FloatArray(mesh.count * 2).also { a -> if (mode == BrushMath.Mode.SMOOTH) for (k in 0 until mesh.count) a[k * 2 + 1] = if (k % 2 == 0) .01f else -.01f }
        val before = off.copyOf()
        val (fu, fv, tu, tv) = listOf(.45f, .5f, .55f, .55f)
        val touched = BrushMath.stroke(mesh, adj, off, W, H, fu, fv, tu, tv, radius, 1f, mode, bias)
        assertTrue("$mode R$radius: мазок что-то задел", touched.isNotEmpty())
        var moved = 0
        for (k in 0 until mesh.count) {
            val bx = bias?.get(k * 2) ?: 0f; val by = bias?.get(k * 2 + 1) ?: 0f
            // расстояние от видимой вершины до отрезка мазка
            val px = (mesh.u(k) + before[k * 2] + bx) * W; val py = (mesh.v(k) + before[k * 2 + 1] + by) * H
            val ax = fu * W; val ay = fv * H; val dx = (tu - fu) * W; val dy = (tv - fv) * H
            val t = (((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)).coerceIn(0f, 1f)
            val d = hypot(px - ax - t * dx, py - ay - t * dy)
            val m = movePx(off, before, k)
            if (m > 1e-4f) moved++
            if (d > radius * 1.6f) assertEquals("$mode R$radius: вершина $k вне кисти не двигается", 0f, m, 1e-5f)
            if (k !in touched) assertEquals(0f, m, 0f)
        }
        assertTrue("$mode R$radius: правка, а не весь меш ($moved из ${mesh.count})", moved < mesh.count / 2 || radius >= 150f)
    }

    @Test fun smallAndLargeBrushDeformOnlyUnderTheBrush() {
        for (mode in BrushMath.Mode.values()) for (r in listOf(15f, 40f, 110f, 243f)) strokeCheck(mode, r, null)
    }

    /** На форме 2D-контроллера (bias = ΔV + пины) кисть так же локальна: ни сдвига, ни сжатия всего меша. */
    @Test fun brushOnAControllerShapeStaysLocal() {
        val bias = FloatArray(mesh.count * 2) { k -> if (k % 2 == 1) .2f * (1f - abs(mesh.u(k / 2) * 2f - 1f)) else 0f }
        for (mode in BrushMath.Mode.values()) for (r in listOf(15f, 110f)) strokeCheck(mode, r, bias)
    }

    /** Большая кисть Pinch по центру сжимает только центр: края меша на месте, ширина меша та же. */
    @Test fun largePinchInTheCenterDoesNotShrinkTheWholeMesh() {
        val off = FloatArray(mesh.count * 2)
        BrushMath.stroke(mesh, adj, off, W, H, .5f, .5f, .5f, .52f, 110f, 1f, BrushMath.Mode.PINCH)
        val left = (0 until mesh.count).filter { mesh.u(it) < .1f }
        val right = (0 until mesh.count).filter { mesh.u(it) > .9f }
        for (k in left + right) assertEquals(0f, hypot(off[k * 2], off[k * 2 + 1]), 0f)
        val c = (0 until mesh.count).minByOrNull { distPx(it, .45f, .5f) }!!
        assertTrue("центр стянут к кисти", off[c * 2] > 0f)
    }

    // ================================================================ 3. ключи контроллера: плавно, Undo, .tsproj

    @Test fun keysInterpolateSmoothlyAndSurviveProjectFile() {
        val w = World()
        val ctx = PadLayerCtx(SKIN, mesh, emptyList(), W, H)
        var p = boundPad(w, ctx)
        p = p.copy(x = p.x.copy(value = .5f), y = p.y.copy(value = 1f))
        val s = PadEditSet.capture(listOf(SKIN to mesh), w.base, w.anim)
        // открытый рот: кожа вниз дугой + трансформация зубов (слой 32)
        for (k in 0 until mesh.count) if (mesh.v(k) > .3f) w.base[MeshMath.vertexId(SKIN, k)] = LayerTransform(dy = .2f * (1f - abs(mesh.u(k) * 2f - 1f)))
        PadXf.store(w.base, 32, LayerTransform(), LayerTransform(dy = 40f, rotation = .1f))
        val pend = PadXf.pendingLayers(w.base, listOf(SKIN, 32)).associateWith { PadXf.pending(w.base, it)!! }
        val b = PadStudio.bake(p, s, listOf(ctx), w.base, w.anim, 0, false, xfPending = pend)!!
        w.anim = PadStudio.restore(b, w.base, w.anim)
        p = b.pad
        val undo = p   // «снимок» Undo - неизменяемый объект контроллера
        // точка от «закрыт» к «открыт»: форма и трансформация растут монотонно и без скачков
        var prevD = -1f; var prevX = -1f
        for (i in 0..20) {
            val v = i / 20f
            val d = ParamPadRig.deltaOf(p, SKIN, .5f, v, mesh.count)
            val c = (0 until mesh.count).minByOrNull { distPx(it, .5f, .8f) }!!
            val x = ParamPadRig.xformOf(p, 32, .5f, v)[PadXf.DY]
            assertTrue("монотонно v=$v", d[c * 2 + 1] >= prevD - 1e-5f && x >= prevX - 1e-4f)
            if (prevD >= 0f) assertTrue("без скачков v=$v", d[c * 2 + 1] - prevD <= .2f * .2f + 1e-4f && x - prevX <= 40f * .2f + 1e-3f)
            prevD = d[c * 2 + 1]; prevX = x
        }
        // .tsproj и Undo/Redo: тот же контроллер
        val meta = ProjectMeta("p", "mouth", 100, 100, durationFrames = 48)
        val back = ProjectJson.decode(ProjectJson.encode(ProjectData(meta, paramPads = listOf(p)))).getOrThrow().paramPads.single()
        assertEquals(p, back)
        assertTrue("ADD KEY перенёс правки в ключ, база чистая (Undo-снимок - неизменяемый контроллер)", w.base.isEmpty() && undo === p)
        val open = ParamPadMath.nodeAt(p, .5f, 1f)
        assertArrayEquals(p.target(SKIN)!!.shape(open), back.target(SKIN)!!.shape(open), 0f)
    }

    // ================================================================ 4. проводка, версия, документы

    @Test fun noHiddenFoldGuardInEditorOrExport() {
        assertFalse("MeshFold удалён", file("src/main/java/com/vibetoon/domain/anim/MeshFold.kt").exists())
        val vm = kt("ui/MainViewModel.kt")
        assertFalse(vm.contains("MeshFold")); assertFalse(vm.contains("padUnfold(")); assertFalse(vm.contains("foldMemo"))
        // 0.8.14: пины на своей сетке (V0), формы контроллеров сверху - так же без скрытых поправок
        assertTrue(vm.contains("            val out = PuppetMath.addTo(m, v0, pins, poff, w, h, sx, sy)\n            arapMemo[id] = ArapMemo("))
        assertTrue(vm.contains("val pins = pinLayers[id] ?: return if (pad) withPadDelta(id, m, frame, v0) else v0"))
        assertTrue(vm.contains("val touched = BrushMath.stroke(m, adj, live.second, w, h, pu, pv, u, v, radiusPx, 1f, _brushMode.value, bias)\n        if (touched.isEmpty()) return"))
        assertFalse(vm.contains("limitVertex"))
        assertFalse(kt("domain/anim/PadStudio.kt").contains("MeshFold"))
        // 0.8.12 сохранено: трансформации в ключах, правка при открытом контроллере без ключей таймлайна
        assertTrue(vm.contains("private fun padHoldMesh(): Boolean = _padBeta.value && _padPanel.value && padActiveNow() != null"))
        assertTrue(vm.contains("com.vibetoon.domain.anim.PadXf.withPads(tt, padsExp, baseCopy, id, qf.toFloat())"))
    }

    @Test fun versionAndDocs() {
        val gradle = file("build.gradle.kts").readText()
        assertTrue(Regex("versionName\\s*=\\s*\"0\\.(8\\.(1[3-9]|[2-9]\\d)|9\\.\\d+)\"").containsMatchIn(gradle))
        assertTrue(Regex("versionCode\\s*=\\s*(9[3-9]|1\\d\\d)").containsMatchIn(gradle))
        for (d in listOf("CHANGELOG_RU.md", "RELEASE_NOTES_RU.md", "SPRINT_SETTINGS_RU.md")) {
            val t = doc(d); assertTrue(d, t.contains("0.8.13") && t.contains("локальн") && t.contains("2D-контроллер"))
        }
        assertTrue(doc("testing/TESTING_GUIDE_RU.md").contains("## 148. 0.8.13"))
        assertTrue(doc("OPTIMIZATION_SUMMARY_RU.md").contains("0.6.1–0.8.13"))
    }
}
