package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.AnimationTrack
import com.vibetoon.domain.anim.Keyframe
import com.vibetoon.domain.anim.Mesh
import com.vibetoon.domain.anim.MeshMath
import com.vibetoon.domain.anim.PadEditSet
import com.vibetoon.domain.anim.PadFold
import com.vibetoon.domain.anim.PadHold
import com.vibetoon.domain.anim.PadKey
import com.vibetoon.domain.anim.PadLayerCtx
import com.vibetoon.domain.anim.PadPreset
import com.vibetoon.domain.anim.PadStudio
import com.vibetoon.domain.anim.PadTimeline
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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * 0.8.12 (Бета): по тесту 0.8.11 на устройстве (рот: губы с сеткой, зубы двигаются «Трансформацией»).
 *  1. Ключ узла хранит сложное состояние: ΔV сеток одних слоёв + трансформации (Δx, Δy, ln sx, ln sy, Δθ) других;
 *     обе части смешиваются одними весами w_k(u, v) - плавно, без скачков, всегда заново от нейтрали.
 *  2. Пока контроллер открыт, правка сетки/пинов/кисти и «Трансформация» не пишут ключи на таймлайн (нет ромбов).
 *  3. Туда-обратно - ровно назад: кадр всегда заново из исходной сетки по весам (0.8.13: без скрытой «защиты от складок»,
 *     она двигала и сжимала всю сетку - см. Release0813Test).
 *  4. Круглые метки и свёртка контроллеров (0.8.11) работают как прежде.
 */
class Release0812Test {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun kt(path: String) = file("src/main/java/com/vibetoon/$path").readText()
    private fun doc(path: String): String = (File("../docs/$path").takeIf { it.exists() } ?: File("docs/$path")).readText()

    // ---------------------------------------------------------------- рот: губы 400 x 200 (сетка), зубы - слой без сетки
    private val LIP = 21
    private val TEETH = 22
    private val W = 400f; private val H = 200f
    private val mesh: Mesh = MeshMath.generate(400, 200, 24)
    private val ctxLip = PadLayerCtx(LIP, mesh, emptyList(), W, H)
    private val ctx = listOf(ctxLip)
    private class World { val base = HashMap<Int, LayerTransform>(); var anim = Animation() }
    private fun capture(w: World) = PadEditSet.capture(ctx.map { it.layer to it.mesh }, w.base, w.anim)
    private fun at(p: ParamPad, u: Float, v: Float) = p.copy(x = p.x.copy(value = u), y = p.y.copy(value = v))
    private fun near(u: Float, v: Float): Int = (0 until mesh.count).minByOrNull { abs(mesh.u(it) - u) + abs(mesh.v(it) - v) }!!
    private fun openArc(u: Float, v: Float): Float = if (v < .3f) 0f else .3f * (1f - (2f * u - 1f) * (2f * u - 1f)) * ((v - .3f) / .7f * .5f + .5f)
    private fun pending(w: World): Map<Int, FloatArray> = PadXf.pendingLayers(w.base, listOf(LIP, TEETH)).associateWith { PadXf.pending(w.base, it)!! }

    private fun key(p: ParamPad, w: World, set: PadEditSet?, only: Int? = null): Pair<ParamPad, com.vibetoon.domain.anim.PadBake> {
        val b = PadStudio.bake(p, set, ctx, w.base, w.anim, 0, false, only, xfPending = pending(w))
        assertNotNull("ADD KEY должен записать ключ", b)
        w.anim = PadStudio.restore(b!!, w.base, w.anim)
        return b.pad to b
    }

    /** Нейтраль (закрыт) + открытый рот: губа - дуга сеткой, зубы - вниз на 40 px, шире на 10 %, поворот 0.2 рад. */
    private fun mouth(w: World): ParamPad {
        var p = PadPreset.MOUTH.create(1, "Рот", listOf(LIP))
        p = key(p, w, capture(w)).first
        p = at(p, .5f, 1f)
        val s = capture(w)
        for (k in 0 until mesh.count) openArc(mesh.u(k), mesh.v(k)).let { if (it != 0f) w.base[MeshMath.vertexId(LIP, k)] = LayerTransform(dy = it) }
        // «Трансформация» зубов при открытом контроллере (как storeEdit -> PadXf.store)
        val raw = LayerTransform(dx = 10f, dy = 5f)
        PadXf.store(w.base, TEETH, raw, raw.copy(dy = 45f, scaleX = 1.1f, rotation = .2f))
        val (p2, b) = key(p, w, s)
        assertEquals(listOf(TEETH), b.xfKeyed)
        assertEquals(listOf(TEETH), b.xfCleared)
        assertEquals("зубы привязались сами", listOf(TEETH), b.bound)
        assertTrue("правки ушли в ключ, слои у нейтрали", w.base.isEmpty())
        return p2
    }

    private fun xfAt(p: ParamPad, u: Float, v: Float): FloatArray = ParamPadRig.xformOf(p, TEETH, u, v)

    // ================================================================ 1. трансформации в ключах

    @Test fun keyStoresMeshShapesAndTransformsTogether() {
        val w = World()
        val p = mouth(w)
        val closed = ParamPadMath.nodeAt(p, .5f, 0f); val open = ParamPadMath.nodeAt(p, .5f, 1f)
        val t = p.target(TEETH)!!
        assertEquals("у зубов нет сетки", 0, t.vertexCount)
        assertArrayEquals("в старом узле - нейтраль", FloatArray(PadXf.SIZE), t.xform(closed), 0f)
        val x = t.xform(open)!!
        assertEquals(40f, x[PadXf.DY], 1e-4f); assertEquals(0f, x[PadXf.DX], 1e-4f)
        assertEquals(ln(1.1f), x[PadXf.LSX], 1e-5f); assertEquals(0f, x[PadXf.LSY], 1e-6f)
        assertEquals(.2f, x[PadXf.ROT], 1e-5f)
        assertTrue(p.isKeyed(open) && p.isKeyed(closed))
        assertEquals(2, p.layersKeyedAt(open))
        assertNotNull(p.target(LIP)!!.shape(open))
        assertEquals(mapOf(TEETH to x).keys, p.keyXforms(open).keys)
    }

    @Test fun transformsBlendWithTheSameWeightsSmoothly() {
        val w = World()
        val p = mouth(w)
        val half = xfAt(p, .5f, .5f)
        assertEquals(20f, half[PadXf.DY], 1e-3f)
        assertEquals(.1f, half[PadXf.ROT], 1e-4f)
        val t0 = LayerTransform(dx = 10f, dy = 5f)
        val mid = PadXf.apply(t0, half)
        assertEquals("масштаб смешивается в логарифме - геометрическое среднее", sqrt(1.1f), mid.scaleX, 1e-4f)
        assertEquals(25f, mid.dy, 1e-3f); assertEquals(10f, mid.dx, 1e-4f)
        // та же доля, что у формы губы: ΔV(0.5) = 0.5·ΔV(1)
        val c = near(.5f, .8f)
        val dHalf = ParamPadRig.deltaOf(p, LIP, .5f, .5f, mesh.count)[c * 2 + 1]
        val dOpen = ParamPadRig.deltaOf(p, LIP, .5f, 1f, mesh.count)[c * 2 + 1]
        assertEquals(dHalf / dOpen, half[PadXf.DY] / 40f, 1e-3f)
        // плавно, без скачков: шаг 0.01 по оси - малые приращения
        var prev = xfAt(p, .5f, 0f)
        var v = .01f
        while (v <= 1.0001f) {
            val cur = xfAt(p, .5f, v)
            assertTrue(abs(cur[PadXf.DY] - prev[PadXf.DY]) < .41f)
            assertTrue(abs(cur[PadXf.ROT] - prev[PadXf.ROT]) < .0021f)
            prev = cur; v += .01f
        }
        // туда-обратно - ровно назад (всегда от нейтрали, без накопления)
        assertArrayEquals(FloatArray(PadXf.SIZE), xfAt(p, .5f, 0f), 0f)
        assertArrayEquals(xfAt(p, .5f, .37f), xfAt(at(p, .5f, .9f), .5f, .37f), 0f)
    }

    @Test fun rigTransformBufferIsReusedAndAbsentWithoutTransforms() {
        val w = World()
        val p = mouth(w)
        val rig = ParamPadRig()
        val a = rig.xform(listOf(at(p, .5f, .5f)), TEETH, 0f)
        val b = rig.xform(listOf(at(p, .5f, .5f)), TEETH, 0f)
        assertNotNull(a); assertSame("общий буфер - без выделений на кадр", a, b)
        assertNull("у губ нет трансформаций", rig.xform(listOf(p), LIP, 0f))
        assertNull(rig.xform(emptyList(), TEETH, 0f))
        val sum = ParamPadRig.xformSum(listOf(at(p, .5f, .5f)), TEETH, 0f)!!
        assertArrayEquals(sum, a, 1e-6f)
        // экспорт: T0 ⊕ ключи контроллера (незаписанной правки нет)
        val e = PadXf.withPads(LayerTransform(), listOf(at(p, .5f, 1f)), emptyMap(), TEETH, 0f)
        assertEquals(40f, e.dy, 1e-3f); assertEquals(1.1f, e.scaleX, 1e-4f); assertEquals(.2f, e.rotation, 1e-5f)
    }

    @Test fun pendingTransformIsADeltaThatSurvivesScrubAndUndo() {
        val base = HashMap<Int, LayerTransform>()
        val raw = LayerTransform(dx = 3f, scaleX = 2f, rotation = 3.1f)
        PadXf.store(base, TEETH, raw, raw.copy(dx = 13f, scaleX = 3f, rotation = -3.1f))
        val d = PadXf.pending(base, TEETH)!!
        assertEquals(10f, d[PadXf.DX], 1e-4f); assertEquals(ln(1.5f), d[PadXf.LSX], 1e-5f)
        assertEquals("поворот - коротким путём", (2 * Math.PI - 6.2).toFloat(), d[PadXf.ROT], 1e-4f)
        assertTrue(PadXf.isId(PadXf.id(TEETH)) && PadXf.layerOf(PadXf.id(TEETH)) == TEETH)
        assertFalse(com.vibetoon.domain.render.SceneHotPath.isNodeId(PadXf.id(TEETH)))
        // вид = ключи кадра ⊕ правка: перемотка меняет ключи, правка остаётся
        val v = PadXf.applyPending(LayerTransform(dx = 100f, scaleX = 1f), base[PadXf.id(TEETH)])
        assertEquals(110f, v.dx, 1e-3f); assertEquals(1.5f, v.scaleX, 1e-4f)
        // Undo: снимок base возвращает всё; нулевая правка убирает запись
        val snap = HashMap(base)
        PadXf.store(base, TEETH, raw, raw)
        assertNull(base[PadXf.id(TEETH)])
        base.putAll(snap)
        assertNotNull(PadXf.pending(base, TEETH))
        // .tsproj: запись в base переживает сохранение
        val meta = ProjectMeta("p", "mouth", 100, 100, durationFrames = 48)
        val back = ProjectJson.decode(ProjectJson.encode(ProjectData(meta, base = base))).getOrThrow()
        assertArrayEquals(d, PadXf.pending(back.base, TEETH), 1e-5f)
        // повреждённые числа не ломают слой
        val bad = PadXf.apply(LayerTransform(), floatArrayOf(Float.NaN, 1e9f, 99f, Float.POSITIVE_INFINITY, 1f))
        assertTrue(bad.dx == 0f && bad.dy == PadXf.MOVE_MAX && bad.scaleX.isFinite() && bad.scaleX <= 20.0001f && bad.scaleY == 1f)
    }

    @Test fun transformsSurviveRegridDeleteAndProjectFile() {
        val w = World()
        var p = mouth(w)
        val open = ParamPadMath.nodeAt(p, .5f, 1f)
        val x = p.target(TEETH)!!.xform(open)!!
        // полуоткрытый ключ: узел добавляется между узлами - трансформации переезжают вместе с формами
        p = at(p, .5f, .5f)
        val (p2, b) = key(p, w, capture(w))
        assertTrue(b.refined)
        assertEquals("в новом узле - видимое сейчас", 20f, p2.target(TEETH)!!.xform(b.node)!![PadXf.DY], 1e-3f)
        val open2 = ParamPadMath.nodeAt(p2, .5f, 1f)
        assertArrayEquals(x, p2.target(TEETH)!!.xform(open2), 0f)
        // .tsproj: формы и трансформации те же
        val meta = ProjectMeta("p", "mouth", 100, 100, durationFrames = 48)
        val back = ProjectJson.decode(ProjectJson.encode(ProjectData(meta, paramPads = listOf(p2)))).getOrThrow().paramPads.single()
        assertEquals(p2, back)
        assertArrayEquals(x, back.target(TEETH)!!.xform(open2), 0f)
        assertTrue(ProjectJson.encode(ProjectData(meta, paramPads = listOf(p2))).contains("\"tr\""))
        // другие трансформации - другой контроллер (equals видит их)
        assertNotEquals(p2, p2.withXform(TEETH, open2, floatArrayOf(1f, 0f, 0f, 0f, 0f)))
        // удаление ключа узла убирает и трансформации
        val gone = p2.withoutNode(open2)
        assertNull(gone.target(TEETH)!!.xform(open2))
        assertFalse(gone.isKeyed(open2))
        // старый файл без «tr» и повреждённый «tr»
        val json = com.vibetoon.domain.project.ParamPadJson.toJson(listOf(p2))
        @Suppress("UNCHECKED_CAST") val t = (json[0]["t"] as List<Map<String, Any?>>).map { m -> LinkedHashMap(m).also { it.remove("tr") } }
        val old = com.vibetoon.domain.project.ParamPadJson.fromJson(listOf(LinkedHashMap(json[0]).also { it["t"] = t }))
        assertEquals(0, old.single().target(TEETH)!!.xfCount)
        val broken = t.map { m -> LinkedHashMap(m).also { it["tr"] = mapOf("0" to listOf(1, 2), "1" to listOf(Double.NaN, 1, 1, 1, 1), "99" to listOf(1, 1, 1, 1, 1)) } }
        val rb = com.vibetoon.domain.project.ParamPadJson.fromJson(listOf(LinkedHashMap(json[0]).also { it["t"] = broken })).single()
        assertNull(rb.target(TEETH)!!.xform(0))
        assertArrayEquals(floatArrayOf(0f, 1f, 1f, 1f, 1f), rb.target(TEETH)!!.xform(1), 0f)
    }

    @Test fun onlyForLayerAndRestNeutralForLaterLayers() {
        val w = World()
        var p = PadPreset.MOUTH.create(1, "Рот", listOf(LIP))
        p = key(p, w, capture(w)).first
        p = at(p, .5f, 1f)
        val s = capture(w)
        w.base[MeshMath.vertexId(LIP, near(.5f, .8f))] = LayerTransform(dy = .1f)
        PadXf.store(w.base, TEETH, LayerTransform(), LayerTransform(dy = 30f))
        // «ADD KEY только для слоя» зубов: губа остаётся незаписанной
        val (p2, b) = key(p, w, s, only = TEETH)
        assertEquals(listOf(TEETH), b.xfKeyed); assertTrue(b.keyed.isEmpty())
        assertTrue("правка губы не тронута", w.base.containsKey(MeshMath.vertexId(LIP, near(.5f, .8f))))
        assertNull(PadXf.pending(w.base, TEETH))
        val closed = ParamPadMath.nodeAt(p2, .5f, 0f)
        assertArrayEquals("нейтраль в узле, записанном до зубов", FloatArray(PadXf.SIZE), p2.target(TEETH)!!.xform(closed), 0f)
        assertEquals(0f, xfAt(p2, .5f, 0f)[PadXf.DY], 0f)
        assertEquals(30f, xfAt(p2, .5f, 1f)[PadXf.DY], 1e-4f)
    }

    // ================================================================ 2. нет ромбов на таймлайне при открытом контроллере

    @Test fun editsWhileControllerOpenDoNotCreateTimelineKeys() {
        val w = World()
        val k = near(.5f, .8f)
        val vid = MeshMath.vertexId(LIP, k)
        // FX вкл., у вершины уже есть дорожка с ключом на кадре 0
        w.anim = Animation(tracks = mapOf(vid to AnimationTrack(vid, listOf(Keyframe(0, 0f, .05f, 1f, 1f, 0f)))))
        val tracks0 = w.anim.tracks
        var p = PadPreset.MOUTH.create(1, "Рот", listOf(LIP))
        p = PadStudio.bake(p, capture(w), ctx, w.base, w.anim, 0, true)!!.pad
        p = at(p, .5f, 1f)
        val s = capture(w)
        // правка при открытом контроллере: только база (цель 0.25 = база + ключ кадра)
        w.base[vid] = PadHold.bind(0f, .25f, w.anim.tracks[vid], 0, true)
        assertEquals(.2f, w.base[vid]!!.dy, 1e-6f)
        assertSame("дорожки не тронуты - нет ромба", tracks0, w.anim.tracks)
        assertEquals(.25f, MeshMath.offsets(LIP, mesh, 0, w.base, w.anim, true)[k * 2 + 1], 1e-6f)
        val b = PadStudio.bake(p, s, ctx, w.base, w.anim, 0, true)!!
        w.anim = PadStudio.restore(b, w.base, w.anim)
        assertSame(tracks0, w.anim.tracks)
        assertTrue("база вернулась", w.base.isEmpty())
        assertEquals(.2f, b.pad.target(LIP)!!.shape(b.node)!![k * 2 + 1], 1e-5f)
        // FX выкл.: та же цель
        assertEquals(.25f, PadHold.bind(0f, .25f, w.anim.tracks[vid], 0, false).dy, 0f)
        // проводка: вершины, пины и «Трансформация» при открытом контроллере - мимо автоключа
        val vm = kt("ui/MainViewModel.kt")
        assertEquals(2, Regex(Regex.escape("if (padHoldMesh()) { base[id] = com.vibetoon.domain.anim.PadHold.bind(")).findAll(vm).count())
        assertTrue(vm.contains("private fun padHoldMesh(): Boolean = _padBeta.value && _padPanel.value && padActiveNow() != null"))
        assertTrue(vm.contains("if (padHoldXf(id)) { com.vibetoon.domain.anim.PadXf.store(base, id, effectiveRaw(id), t); return }"))
        assertTrue(vm.indexOf("if (padHoldXf(id))") < vm.indexOf("LayerKeyFlow.transformEdit(anim, id"))
        assertTrue(kt("ui/shell/EditorShell.kt").contains("\"2D-контроллер: правка ждёт ADD KEY, ключи таймлайна не пишутся\""))
    }

    // ================================================================ 3. без складок, ровно назад

    @Test fun downAndBackReturnsExactly() {
        val w = World()
        var p = PadPreset.MOUTH.create(1, "Рот", listOf(LIP))
        p = key(p, w, capture(w)).first
        p = at(p, .5f, 1f)
        val s = capture(w)
        // губа вниз дугой (как открытый рот)
        for (k in 0 until mesh.count) openArc(mesh.u(k), mesh.v(k)).let { if (it != 0f) w.base[MeshMath.vertexId(LIP, k)] = LayerTransform(dy = it) }
        val k = near(.5f, .6f)
        val want = openArc(mesh.u(k), mesh.v(k))
        p = key(p, w, s).first
        val shape = p.target(LIP)!!.shape(ParamPadMath.nodeAt(p, .5f, 1f))!!
        assertEquals("форма хранится как есть", want, shape[k * 2 + 1], 1e-5f)
        val open = PadStudio.visible(listOf(at(p, .5f, 1f)), ctxLip, w.base, w.anim, 0, false)
        assertEquals("показ - ровно форма, без поправок", want, open[k * 2 + 1], 1e-5f)
        val start = PadStudio.visible(listOf(at(p, .5f, 0f)), ctxLip, w.base, w.anim, 0, false)
        // вниз и обратно вверх по шагам: плавно (без скачков), в конце - ровно исходная сетка
        val path = (0..20).map { it / 20f } + (19 downTo 0).map { it / 20f }
        var prev = start
        for (v in path) {
            val vis = PadStudio.visible(listOf(at(p, .5f, v)), ctxLip, w.base, w.anim, 0, false)
            for (i in vis.indices) assertTrue("скачок при v=$v", abs(vis[i] - prev[i]) <= .3f * .2f + 1e-4f)
            prev = vis
        }
        assertArrayEquals(start, PadStudio.visible(listOf(at(p, .5f, 0f)), ctxLip, w.base, w.anim, 0, false), 0f)
        // смена узлов туда-сюда - одно и то же
        val a = PadStudio.visible(listOf(at(p, .5f, .65f)), ctxLip, w.base, w.anim, 0, false)
        PadStudio.visible(listOf(at(p, 0f, 1f)), ctxLip, w.base, w.anim, 0, false)
        assertArrayEquals(a, PadStudio.visible(listOf(at(p, .5f, .65f)), ctxLip, w.base, w.anim, 0, false), 0f)
    }

    @Test fun pinsDownAndBackReturnExactlyOnControllerLayers() {
        val w = World()
        val pins = listOf(Pin(.1f, .3f, radius = 60f), Pin(.9f, .3f, radius = 60f), Pin(.5f, .3f, radius = 60f))
        val c = PadLayerCtx(LIP, mesh, pins, W, H)
        var p = PadPreset.MOUTH.create(1, "Рот", listOf(LIP))
        p = PadStudio.bake(p, PadEditSet.capture(listOf(LIP to mesh), w.base, w.anim), listOf(c), w.base, w.anim, 0, false)!!.pad
        val start = PadStudio.visible(listOf(p), c, w.base, w.anim, 0, false)
        for (dy in listOf(.1f, .3f, .6f, .9f, .6f, .3f, .1f, 0f)) {
            w.base[PuppetMath.pinId(LIP, 2)] = LayerTransform(dy = dy)
            val vis = PadStudio.visible(listOf(p), c, w.base, w.anim, 0, false)
            assertArrayEquals("показ - ровно сдвиг пинов, без поправок", PuppetMath.addTo(mesh, FloatArray(mesh.count * 2), pins, PuppetMath.offsets(LIP, pins.size, 0, w.base, w.anim, false), W, H), vis, 0f)
        }
        assertArrayEquals("пин вернулся - сетка ровно та же", start, PadStudio.visible(listOf(p), c, w.base, w.anim, 0, false), 0f)
    }

    @Test fun transformsAreWiredInEditorAndExport() {
        val vm = kt("ui/MainViewModel.kt")
        assertFalse("0.8.13: без скрытой защиты от складок", vm.contains("MeshFold"))
        assertTrue(vm.contains("val t = padXfNow(id, fxOf(id, fr)"))
        assertTrue(vm.contains("com.vibetoon.domain.anim.PadXf.withPads(tt, padsExp, baseCopy, id, qf.toFloat())"))
        assertTrue(vm.contains("com.vibetoon.domain.anim.PadXf.applyPending(r, base[com.vibetoon.domain.anim.PadXf.id(id)])"))
        // выключенная «Бета» - как в 0.8.7: без трансформаций контроллера
        assertTrue(vm.contains("if (!_padBeta.value) return t"))
        assertFalse(kt("domain/anim/PadXform.kt").contains("import android"))
        val ov = kt("ui/ParamPadOverlay.kt")
        assertTrue(ov.contains("L(\"только трансформация\")"))
        assertTrue(ov.contains("val keyedHere = node >= 0 && t.isKeyed(node)"))
    }

    // ================================================================ 4. круги и свёртка (0.8.11) - как прежде

    @Test fun circlesAndCollapseStillWork() {
        val p = PadPreset.MOUTH.create(1, "Рот", listOf(LIP)).let { it.copy(x = it.x.copy(keys = listOf(PadKey(0, .5f), PadKey(24, .5f)))) }
        val q = PadPreset.EYEBALL.create(2, "Глаз", listOf(LIP)).let { it.copy(y = it.y.copy(keys = listOf(PadKey(12, .5f)))) }
        assertArrayEquals(intArrayOf(0, 12, 24), PadTimeline.frames(listOf(p, q)))
        assertEquals(24, PadTimeline.next(PadTimeline.frames(listOf(p, q)), 12, true))
        val f = PadFold.toggle(emptySet(), 1)
        assertFalse(PadFold.expanded(f, 1)); assertTrue(PadFold.expanded(f, 2))
        assertEquals("▸", PadFold.chevron(f, 1))
        assertSame(f, PadFold.prune(f, listOf(p, q)))
    }

    @Test fun stringsTranslatedVersionAndDocs() {
        val table = kt("ui/i18n/I18nTable.kt")
        for (s in listOf("2D-контроллер: правка ждёт ADD KEY, ключи таймлайна не пишутся", "только трансформация"))
            assertTrue(s, table.contains("\"$s\""))
        val gradle = file("build.gradle.kts").readText()
        assertTrue(Regex("versionName\\s*=\\s*\"0\\.(8\\.(1[2-9]|[2-9]\\d)|9\\.\\d+)\"").containsMatchIn(gradle))
        assertTrue(Regex("versionCode\\s*=\\s*(9[2-9]|1\\d\\d)").containsMatchIn(gradle))
        for (d in listOf("CHANGELOG_RU.md", "RELEASE_NOTES_RU.md", "SPRINT_SETTINGS_RU.md")) {
            val t = doc(d); assertTrue(d, t.contains("0.8.12") && t.contains("2D-контроллер") && t.contains("Трансформац"))
        }
        assertTrue(doc("testing/TESTING_GUIDE_RU.md").contains("## 147. 0.8.12"))
        assertTrue(doc("OPTIMIZATION_SUMMARY_RU.md").contains("0.6.1–0.8.12"))
    }
}
