package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.BrushMath
import com.vibetoon.domain.anim.DeformLimit
import com.vibetoon.domain.anim.Mesh
import com.vibetoon.domain.anim.MeshGraph
import com.vibetoon.domain.anim.MeshMath
import com.vibetoon.domain.anim.PadEditRef
import com.vibetoon.domain.anim.PadEditSet
import com.vibetoon.domain.anim.PadLayerCtx
import com.vibetoon.domain.anim.PadPins
import com.vibetoon.domain.anim.PadPreset
import com.vibetoon.domain.anim.PadStudio
import com.vibetoon.domain.anim.PadXf
import com.vibetoon.domain.anim.ParamPad
import com.vibetoon.domain.anim.ParamPadMath
import com.vibetoon.domain.anim.ParamPadRig
import com.vibetoon.domain.anim.Pin
import com.vibetoon.domain.anim.PuppetMath
import com.vibetoon.domain.model.LeafNode
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import com.vibetoon.domain.render.LayerTransform
import com.vibetoon.domain.render.SceneBuilder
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
 * 0.8.14 (Бета): по тесту 0.8.13 на устройстве («Рот», слои рот_низ, кожаниз, рот_верх, зубыНиз; image-244…248).
 * 1. Щель/«убегание» куска губы за пинами при открытии рта и между узлами - пины решаются на своей сетке слоя,
 *    формы складываются сверху (V = PIN(V0) + Σ w·ΔV, как в Live2D).
 * 2. «Двигается только точка опоры» у нижних зубов - слой с незаписанной трансформацией теперь в сцене.
 * 3. Сетка и пины упирались в жёлтую рамку тонкого слоя - предел только от «улёта», в пикселях от большей стороны.
 * 4. Правка кистью поверх пинов откатывалась после ADD KEY - форма ключа больше не обрезается у рамки.
 */
class Release0814Test {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun kt(path: String) = file("src/main/java/com/vibetoon/$path").readText()
    private fun doc(path: String): String = (File("../docs/$path").takeIf { it.exists() } ?: File("docs/$path")).readText()

    // линия верхней губы со скриншота: 510 x 18 px (жёлтая рамка), сетка ~6 px
    private val LIP = 41
    private val SKIN = 42
    private val TEETH = 43
    private val W = 510f; private val H = 18f
    private val mesh: Mesh = MeshMath.generate(510, 18, 85)
    private val adj = MeshGraph.adjacency(mesh.count, mesh.tris)
    /** 3 пина по губе (уголки и центр), R 77 px - как «Пин 3/3», «R 77» на скриншоте. */
    private val pins = listOf(Pin(.04f, .5f, radius = 77f), Pin(.5f, .5f, radius = 77f), Pin(.96f, .5f, radius = 77f))
    private val ctxLip = PadLayerCtx(LIP, mesh, pins, W, H)
    private class World { val base = HashMap<Int, LayerTransform>(); var anim = Animation() }

    private fun near(u: Float, v: Float): Int = (0 until mesh.count).minByOrNull { abs(mesh.u(it) - u) * W + abs(mesh.v(it) - v) * H }!!
    private fun at(p: ParamPad, u: Float, v: Float) = p.copy(x = p.x.copy(value = u), y = p.y.copy(value = v))
    private fun capture(w: World, layers: List<Pair<Int, Mesh>> = listOf(LIP to mesh)) = PadEditSet.capture(layers, w.base, w.anim)
    private fun seen(p: ParamPad, w: World, c: PadLayerCtx = ctxLip) = PadStudio.visible(listOf(p), c, w.base, w.anim, 0, false)
    private fun key(p: ParamPad, w: World, set: PadEditSet?, ctx: List<PadLayerCtx> = listOf(ctxLip), pend: Map<Int, FloatArray> = emptyMap()): ParamPad {
        val b = PadStudio.bake(p, set, ctx, w.base, w.anim, 0, false, xfPending = pend)
        assertNotNull("ADD KEY должен записать ключ", b)
        w.anim = PadStudio.restore(b!!, w.base, w.anim)
        return b.pad
    }
    private fun px(a: FloatArray, b: FloatArray, k: Int) = hypot((a[k * 2] - b[k * 2]) * W, (a[k * 2 + 1] - b[k * 2 + 1]) * H)
    private fun pinTo(w: World, i: Int, dxPx: Float, dyPx: Float) { w.base[PuppetMath.pinId(LIP, i)] = LayerTransform(dx = dxPx / W, dy = dyPx / H) }
    /** Мазок «Сдвиг» кистью R [rPx] от точки (u, v) на [dyPx] вверх/вниз - как commitBrush: свои смещения вершин в базу. */
    private fun brush(w: World, u: Float, v: Float, dyPx: Float, rPx: Float, bias: FloatArray?) {
        val own = MeshMath.offsets(LIP, mesh, 0, w.base, w.anim, false)
        val steps = 8
        val touched = HashSet<Int>()
        for (i in 0 until steps) {
            val a = v + dyPx / H * i / steps; val b = v + dyPx / H * (i + 1) / steps
            touched += BrushMath.stroke(mesh, adj, own, W, H, u, a, u, b, rPx, 1f, BrushMath.Mode.GRAB, bias)
        }
        for (k in touched) w.base[MeshMath.vertexId(LIP, k)] = LayerTransform(dx = DeformLimit.clamp(own[k * 2], W, H), dy = DeformLimit.clamp(own[k * 2 + 1], H, W))
    }

    // ================================================================ 3. без упора в жёлтую рамку

    @Test fun deformLimitIsInPixelsOfTheLongerSideNotTheFrame() {
        // тонкая губа: по вертикали тот же предел в пикселях, что и по горизонтали (раньше ±1.5 доли = 27 px)
        assertEquals(DeformLimit.SPAN * W / H, DeformLimit.frac(H, W), 1e-3f)
        assertEquals(DeformLimit.frac(W, H) * W, DeformLimit.frac(H, W) * H, 1e-2f)
        assertTrue("по вертикали > 2000 px", DeformLimit.frac(H, W) * H >= 2000f)
        assertEquals(DeformLimit.SPAN, DeformLimit.frac(100f, 100f), 0f)
        // уголок поднят на 60 px (3.3 высоты слоя) - не обрезается; NaN/Inf - 0; настоящий «улёт» - к пределу
        assertEquals(-60f / H, DeformLimit.clamp(-60f / H, H, W), 0f)
        assertEquals(0f, DeformLimit.clamp(Float.NaN, H, W), 0f)
        assertEquals(0f, DeformLimit.clamp(Float.POSITIVE_INFINITY, H, W), 0f)
        assertEquals(DeformLimit.frac(H, W), DeformLimit.clamp(1e9f, H, W), 0f)
        // плохие размеры - как квадрат, без деления на 0
        assertEquals(DeformLimit.SPAN, DeformLimit.frac(0f, Float.NaN), 0f)
        // сцена: те же пределы по отношению сторон
        assertEquals(DeformLimit.RENDER_SPAN * W / H, DeformLimit.fracV(W / H), 1e-2f)
        assertEquals(DeformLimit.RENDER_SPAN, DeformLimit.fracU(W / H), 1e-5f)
        assertEquals(DeformLimit.RENDER_SPAN, DeformLimit.fracV(Float.NaN), 0f)
    }

    /** Сцена больше не обрезает сдвиг вершины тонкого слоя на ±3 его высоты (54 px): губа уходит за рамку свободно. */
    @Test fun sceneDoesNotClipAThinLayerAtItsFrame() {
        val leaf = LeafNode(LIP, "рот_верх", true, 1f, "norm", false, 0, 0, W.toInt(), H.toInt())
        val m = MeshMath.generate(510, 18, 2)
        val off = FloatArray(m.count * 2) { if (it % 2 == 1) -5f else 0f }   // 90 px вверх
        val sc = SceneBuilder.buildTree(listOf(leaf), 600, 200, meshes = mapOf(LIP to (m to off)))
        val vs = sc.meshVerts
        var minV = 0f; var i = 3
        while (i < vs.size) { minV = minOf(minV, vs[i]); i += 4 }
        assertEquals("90 px вверх - без упора в ±3 высоты", -5f, minV, 1e-3f)
        // «улёт» и NaN по-прежнему не рисуются
        val bad = FloatArray(m.count * 2) { if (it == 1) Float.NaN else if (it == 3) 1e9f else 0f }
        val sb = SceneBuilder.buildTree(listOf(leaf), 600, 200, meshes = mapOf(LIP to (m to bad)))
        assertTrue(sb.meshVerts.all { it.isFinite() && abs(it) <= DeformLimit.RENDER_SPAN * W / H + 1f })
    }

    // ================================================================ 4. кисть поверх пинов не откатывается после ADD KEY

    /**
     * image-246/247: пины подняли уголки губы, кисть добавила улыбки (уголки ещё выше, далеко за рамку). Раньше форма
     * ключа обрезалась ±1.5 высоты слоя (27 px) - после ADD KEY уголки падали назад к форме пинов. Теперь ключ = ровно
     * видимая сетка до записи (пины + кисть), база и пины возвращаются к началу.
     */
    @Test fun brushOverPinsSurvivesAddKeyOnAThinLip() {
        val w = World()
        var p = key(PadPreset.MOUTH.create(1, "Рот", listOf(LIP)), w, capture(w))   // нейтраль
        p = at(p, 1f, 0f)                                                          // Mouth Form 1 (улыбка)
        val s = capture(w)
        // пины: уголки вверх на 25 px
        pinTo(w, 0, 0f, -25f); pinTo(w, 2, 0f, -25f)
        val pinsOnly = seen(p, w)
        // кисть по видимой форме (bias = видимое - своё) - уголки ещё на 40 px вверх
        val own = MeshMath.offsets(LIP, mesh, 0, w.base, w.anim, false)
        val bias = FloatArray(own.size) { pinsOnly[it] - own[it] }
        val corner = near(.97f, .5f)
        val vy = mesh.v(corner) + pinsOnly[corner * 2 + 1]   // мазок начинается на ВИДИМОМ уголке (над рамкой)
        brush(w, .97f, vy, -40f, 60f, bias)
        brush(w, .03f, vy, -40f, 60f, bias)
        val before = seen(p, w)
        assertTrue("кисть подняла уголок над формой пинов: ${px(before, pinsOnly, corner)} px", px(before, pinsOnly, corner) > 20f)
        assertTrue("уголок далеко за рамкой (> 1.5 высоты)", -before[corner * 2 + 1] * H > 1.5f * H + 10f)
        p = key(p, w, s)
        assertTrue("пины и вершины вернулись к началу", w.base.isEmpty())
        val after = seen(p, w)
        var worst = 0f
        for (k in 0 until mesh.count) worst = maxOf(worst, px(after, before, k))
        assertTrue("после ADD KEY форма та же (кисть не потеряна): $worst px", worst < .05f)
        // и форма не «прилипла» к узлу: в нейтрали (точка внизу посередине) губа ровная, на полпути - ровно половина
        val half = seen(at(p, .75f, 0f), w)
        val n0 = seen(at(p, .5f, 0f), w)
        assertArrayEquals(FloatArray(mesh.count * 2), n0, 1e-5f)
        for (k in 0 until mesh.count) assertEquals(before[k * 2 + 1] * .5f, half[k * 2 + 1], 1e-4f)
    }

    /** Перетаскивание пина далеко за рамку тонкого слоя: пин и губа идут за пальцем, ADD KEY сохраняет как есть. */
    @Test fun pinsAndVerticesMoveFreelyBeyondTheFrame() {
        val w = World()
        var p = key(PadPreset.MOUTH.create(1, "Рот", listOf(LIP)), w, capture(w))
        p = at(p, .5f, 1f)
        val s = capture(w)
        pinTo(w, 1, 0f, 70f)   // центр губы на 70 px вниз (3.9 высоты слоя)
        val c = near(.5f, .5f)
        val before = seen(p, w)
        assertEquals("центр губы под пином", 70f, before[c * 2 + 1] * H, 1.5f)
        // точка сетки на 80 px вверх - ровно туда, без упора
        val k = near(.25f, 0f)
        w.base[MeshMath.vertexId(LIP, k)] = LayerTransform(dy = DeformLimit.clamp(-80f / H, H, W))
        val shown = seen(p, w)
        assertTrue("вершина ушла на ~80 px вверх: ${shown[k * 2 + 1] * H}", shown[k * 2 + 1] * H < -60f)
        p = key(p, w, s)
        val after = seen(p, w)
        for (j in 0 until mesh.count) assertTrue("вершина $j", px(after, shown, j) < .05f)
        // форма ключа хранит больше 1.5 высоты слоя (раньше SHAPE_LIMIT обрезал её здесь)
        val shape = p.target(LIP)!!.shape(ParamPadMath.nodeAt(p, .5f, 1f))!!
        assertTrue(shape.any { abs(it) > 1.5f })
    }

    // ================================================================ 1. без щели и «убегания» между узлами

    /**
     * Пины губы смещены в базе (уголки подняты до 2D-контроллера), открытый рот записан в узел (0.5, 1), кожа под
     * губой - отдельный слой без пинов с той же формой у края. Точка идёт от «закрыт» к «открыт»: губа - ровно смесь
     * записанной формы, поле пинов одно и то же (не «уезжает»), щели с кожей нет ни в одном промежуточном положении.
     */
    @Test fun noGapOrSlidingPieceWhileInterpolatingNodes() {
        val w = World()
        val skin = MeshMath.generate(510, 18, 85)
        val ctxSkin = PadLayerCtx(SKIN, skin, emptyList(), W, H)
        val ctx = listOf(ctxLip, ctxSkin)
        val both = listOf(LIP to mesh, SKIN to skin)
        // пины уже стоят смещёнными (сделано до контроллера) - база слоя, не ключ
        pinTo(w, 0, 0f, -10f); pinTo(w, 2, 0f, -10f)
        var p = key(PadPreset.MOUTH.create(1, "Рот", listOf(LIP, SKIN)), w, capture(w, both), ctx)
        assertTrue("смещения пинов остались в базе", w.base.containsKey(PuppetMath.pinId(LIP, 0)))
        p = at(p, .5f, 1f)
        val s = capture(w, both)
        // открытие: нижний край губы и верх кожи - вниз одной дугой (до 50 px), губа целиком тоже уходит вниз
        fun arc(u: Float) = 50f / H * (1f - (2f * u - 1f) * (2f * u - 1f))
        for (k in 0 until mesh.count) w.base[MeshMath.vertexId(LIP, k)] = LayerTransform(dy = arc(mesh.u(k)))
        for (k in 0 until skin.count) w.base[MeshMath.vertexId(SKIN, k)] = LayerTransform(dy = arc(skin.u(k)))
        val lip1 = seen(p, w); val skin1 = seen(p, w, ctxSkin)
        p = key(p, w, s, ctx)
        val lip0 = seen(at(p, .5f, 0f), w)
        val skin0 = seen(at(p, .5f, 0f), w, ctxSkin)
        for (k in 0 until mesh.count) assertTrue(px(seen(p, w), lip1, k) < .05f)
        for (k in 0 until skin.count) assertTrue(px(seen(p, w, ctxSkin), skin1, k) < .05f)
        val pin0 = PuppetMath.addTo(mesh, FloatArray(mesh.count * 2), pins, PuppetMath.offsets(LIP, 3, 0, w.base, w.anim, false), W, H)
        val bottom = (0 until mesh.count).filter { mesh.v(it) > .99f }
        for (i in 0..20) {
            val v = i / 20f
            val lip = seen(at(p, .5f, v), w)
            val sk = seen(at(p, .5f, v), w, ctxSkin)
            for (k in 0 until mesh.count) {
                // губа = поле пинов (одно на все узлы) + смесь формы: ровно линейно, ничего не «уезжает»
                val want = lip0[k * 2 + 1] + (lip1[k * 2 + 1] - lip0[k * 2 + 1]) * v
                assertEquals("губа v=$v вершина $k", want, lip[k * 2 + 1], 1e-4f)
                assertEquals(pin0[k * 2] + (lip1[k * 2] - lip0[k * 2]) * v, lip[k * 2], 1e-4f)
            }
            // нижний край губы и та же точка кожи: расстояние между ними - ровно смесь записанных (без выброса и щели)
            for (k in bottom) {
                val gap0 = (lip0[k * 2 + 1] - skin0[k * 2 + 1]) * H
                val gap1 = (lip1[k * 2 + 1] - skin1[k * 2 + 1]) * H
                assertTrue("в ключах губа и кожа сходятся у u=${mesh.u(k)}: $gap0 / $gap1", abs(gap1 - gap0) < 3f)   // ключ - ровно то, что было видно
                val gap = (lip[k * 2 + 1] - sk[k * 2 + 1]) * H
                assertEquals("щель у u=${mesh.u(k)} при v=$v", gap0 + (gap1 - gap0) * v, gap, .01f)
            }
        }
    }

    /** Пин по-прежнему рисуется на видимой губе: ближайшая к пину вершина = своё + смещение пина + ΔV в ней. */
    @Test fun pinStaysOnTheVisibleLipOfAKeyShape() {
        val w = World()
        var p = key(PadPreset.MOUTH.create(1, "Рот", listOf(LIP)), w, capture(w))
        p = at(p, .5f, 1f)
        val s = capture(w)
        for (k in 0 until mesh.count) w.base[MeshMath.vertexId(LIP, k)] = LayerTransform(dy = 30f / H)
        p = key(p, w, s)
        pinTo(w, 1, 0f, -12f)
        val vis = seen(p, w)
        val k = PadPins.anchors(mesh, pins)[1]
        val d = ParamPadRig.deltaOf(p, LIP, .5f, 1f, mesh.count)
        val sh = FloatArray(2); PadPins.shiftAt(mesh, pins, d, 1, sh)
        assertEquals((30f - 12f), vis[k * 2 + 1] * H, .3f)
        assertEquals(30f / H, sh[1], 1e-4f)
        // compose без форм и без пинов - тот же массив (без лишних аллокаций в покое)
        val own = FloatArray(mesh.count * 2)
        assertTrue(own === PadPins.compose(mesh, own, null, emptyList(), FloatArray(0), W, H))
        assertTrue(own === PadPins.compose(mesh, own, FloatArray(3), emptyList(), FloatArray(0), W, H))
    }

    // ================================================================ 2. трансформация слоя (нижние зубы) при открытом контроллере

    /**
     * image-248: при открытом контроллере тянули зубыНиз вниз - ехала только точка опоры. Слой без своих ключей и базы
     * не попадал в сцену (запись незаписанной трансформации - под служебным id). Теперь слой в сцене; сдвиг, масштаб
     * и поворот записываются в узел ADD KEY и плавно смешиваются между узлами.
     */
    @Test fun teethMoveScaleRotateWithThePadOpenAndAreKeyed() {
        val w = World()
        var p = PadPreset.MOUTH.create(1, "Рот", listOf(LIP))
        p = key(p, w, capture(w))
        // слой зубов попадает в сцену: незаписанная трансформация и трансформации ключей
        PadXf.store(w.base, TEETH, LayerTransform(), LayerTransform(dy = 40f, scaleX = 1.2f, scaleY = .9f, rotation = .15f))
        assertTrue(TEETH in PadXf.sceneLayers(w.base.keys, listOf(p)))
        val shown = PadXf.withPads(LayerTransform(), listOf(p), w.base, TEETH, 0f)
        assertEquals(40f, shown.dy, 1e-3f); assertEquals(1.2f, shown.scaleX, 1e-4f); assertEquals(.9f, shown.scaleY, 1e-4f); assertEquals(.15f, shown.rotation, 1e-5f)
        // ADD KEY в узел «открыт»
        p = at(p, .5f, 1f)
        val pend = PadXf.pendingLayers(w.base, listOf(TEETH)).associateWith { PadXf.pending(w.base, it)!! }
        p = key(p, w, capture(w), listOf(ctxLip), pend)
        assertFalse("незаписанная трансформация ушла в ключ", w.base.containsKey(PadXf.id(TEETH)))
        assertTrue("слой с трансформацией в ключе - в сцене", TEETH in PadXf.sceneLayers(w.base.keys, listOf(p)))
        val open = PadXf.withPads(LayerTransform(), listOf(p), w.base, TEETH, 0f)
        assertEquals(40f, open.dy, 1e-3f); assertEquals(1.2f, open.scaleX, 1e-3f); assertEquals(.15f, open.rotation, 1e-4f)
        // между узлами - ровно смесь (сдвиг и поворот линейно, масштаб - в логарифмах)
        val half = PadXf.withPads(LayerTransform(), listOf(at(p, .5f, .5f)), w.base, TEETH, 0f)
        assertEquals(20f, half.dy, 1e-3f); assertEquals(.075f, half.rotation, 1e-4f)
        assertEquals(kotlin.math.sqrt(1.2f), half.scaleX, 1e-3f)
        val closed = PadXf.withPads(LayerTransform(), listOf(at(p, .5f, 0f)), w.base, TEETH, 0f)
        assertEquals(LayerTransform().dy, closed.dy, 1e-4f); assertEquals(1f, closed.scaleX, 1e-4f)
        // .tsproj
        val meta = ProjectMeta("p", "mouth", 100, 100, durationFrames = 48)
        val back = ProjectJson.decode(ProjectJson.encode(ProjectData(meta, paramPads = listOf(p)))).getOrThrow().paramPads.single()
        assertEquals(p, back)
        // без контроллеров и правок - пусто (сцена не получает лишних узлов)
        assertTrue(PadXf.sceneLayers(emptyList(), emptyList()).isEmpty())
    }

    // ================================================================ проводка, версия, документы

    @Test fun wiringInEditorAndExport() {
        val vm = kt("ui/MainViewModel.kt")
        // 2: слой с незаписанной трансформацией и с трансформациями ключей - в сцене редактора и экспорта
        assertTrue(vm.contains("else if (padOn && com.vibetoon.domain.anim.PadXf.isId(id)) add(com.vibetoon.domain.anim.PadXf.layerOf(id))"))
        assertTrue(vm.contains("if (padOn && _pads.value.isNotEmpty()) addAll(padXfLayers(_pads.value))"))
        assertTrue(vm.contains("com.vibetoon.domain.anim.PadXf.sceneLayers(baseCopy.keys, _pads.value)"))
        assertTrue(vm.contains("if (padHoldXf(id)) { com.vibetoon.domain.anim.PadXf.store(base, id, effectiveRaw(id), t); return }"))
        // 1: пины на своей сетке, формы сверху - в редакторе и экспорте
        assertTrue(vm.contains("val out = PuppetMath.addTo(m, v0, pins, poff, w, h, sx, sy)"))
        assertTrue(vm.contains("return if (pad) withPadDelta(id, m, frame, pinned) else pinned"))
        assertTrue(vm.contains("com.vibetoon.domain.anim.PadPins.compose(m, v, dExp, ps,"))
        assertTrue(kt("domain/anim/PadStudio.kt").contains("return PadPins.compose(c.mesh, v0, d, c.pins, poff, c.w, c.h, c.scaleX, c.scaleY)"))
        // 3/4: никаких ±1.5/±2 у сетки и пинов, на сцене - предел по отношению сторон
        assertFalse(vm.contains("o.first.coerceIn(-2f, 2f)"))
        assertFalse(vm.contains("ox = ox.coerceIn(-1.5f, 1.5f)"))
        assertFalse(vm.contains("(sh?.get(0) ?: 0f)).coerceIn(-1.5f, 1.5f)"))
        assertTrue(vm.contains("com.vibetoon.domain.anim.DeformLimit.clamp(o.first, lw, lh)"))
        val sb = kt("domain/render/SceneBuilder.kt")
        assertFalse(sb.contains("x.coerceIn(-3f, 3f)"))
        assertTrue(sb.contains("com.vibetoon.domain.anim.DeformLimit.fracU(asp)"))
        assertFalse(kt("domain/anim/PadStudio.kt").contains("x.coerceIn(-SHAPE_LIMIT, SHAPE_LIMIT)"))
        // сохранено: 0.8.13 (без MeshFold), 0.8.12 (без ключей таймлайна при открытом контроллере)
        assertFalse(file("src/main/java/com/vibetoon/domain/anim/MeshFold.kt").exists())
        assertFalse(vm.contains("MeshFold"))
        assertTrue(vm.contains("private fun padHoldMesh(): Boolean = _padBeta.value && _padPanel.value && padActiveNow() != null"))
        // правка формы с пинами: форма контроллера в разнице сокращается (пины на своей сетке)
        assertFalse(kt("domain/anim/ParamPad.kt").contains("val ps = PadPins.shift(mesh, pins, pad)"))
    }

    /** visibleEdit: пины не двигались - ровно правка вершин; форма контроллера не влияет на разницу. */
    @Test fun visibleEditIsIndependentOfTheControllerShape() {
        val e = FloatArray(mesh.count * 2) { if (it % 2 == 1) .1f else 0f }
        val z = FloatArray(mesh.count * 2)
        val po = floatArrayOf(0f, -.5f, 0f, 0f, 0f, 0f)
        val pe = floatArrayOf(0f, -.5f, 0f, 0f, 0f, 0f)
        val a = PadEditRef.visibleEdit(mesh, e, e, z, pins, po, pe, W, H)
        val d = FloatArray(mesh.count * 2) { if (it % 2 == 1) 2f * mesh.u(it / 2) else 0f }
        val b = PadEditRef.visibleEdit(mesh, e, e, d, pins, po, pe, W, H)
        assertArrayEquals(a, b, 0f)
    }

    @Test fun versionAndDocs() {
        val gradle = file("build.gradle.kts").readText()
        assertTrue(Regex("versionName\\s*=\\s*\"0\\.(8\\.(1[4-9]|[2-9]\\d)|9\\.\\d+)\"").containsMatchIn(gradle))
        assertTrue(Regex("versionCode\\s*=\\s*(9[4-9]|1\\d\\d)").containsMatchIn(gradle))
        for (d in listOf("CHANGELOG_RU.md", "RELEASE_NOTES_RU.md", "SPRINT_SETTINGS_RU.md")) {
            val t = doc(d); assertTrue(d, t.contains("0.8.14") && t.contains("рамк") && t.contains("2D-контроллер"))
        }
        assertTrue(doc("testing/TESTING_GUIDE_RU.md").contains("## 149. 0.8.14"))
        assertTrue(doc("OPTIMIZATION_SUMMARY_RU.md").contains("0.6.1–0.8.14"))
    }
}
