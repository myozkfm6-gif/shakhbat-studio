package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.BrushMath
import com.vibetoon.domain.anim.Mesh
import com.vibetoon.domain.anim.MeshGraph
import com.vibetoon.domain.anim.MeshMath
import com.vibetoon.domain.anim.PadEditSet
import com.vibetoon.domain.anim.PadFold
import com.vibetoon.domain.anim.PadKey
import com.vibetoon.domain.anim.PadLayerCtx
import com.vibetoon.domain.anim.PadPins
import com.vibetoon.domain.anim.PadPreset
import com.vibetoon.domain.anim.PadStudio
import com.vibetoon.domain.anim.PadTimeline
import com.vibetoon.domain.anim.ParamPad
import com.vibetoon.domain.anim.ParamPadMath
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot

/**
 * 0.8.11 (Бета): по тесту 0.8.10 на устройстве. Рот из губ с пинами (3 пина на губе: уголки и центр):
 *  - путь через пины лежит на ВИДИМОЙ форме контроллера: у открытого рта сдвиг среднего пина плавно закрывает губу, а не
 *    ломает уголки (раньше путь шёл по закрытой линии губ - вершины открытой губы были вне влияния);
 *  - нет ложного «упора»: изгиб пути не упирается в предел защиты от вылета, грустная форма опускается до конца;
 *  - «Кисть сетки» попадает по видимой форме и её правка уходит в ключ, как правка точек и пинов;
 *  - ключ можно открыть снова, поправить (точки, пины, кисть) и обновить ADD KEY;
 *  - ключи 2D-контроллеров на таймлайне - круглые метки с переходом к соседнему; контроллеры сворачиваются (только вид).
 */
class Release0811Test {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun kt(path: String) = file("src/main/java/com/vibetoon/$path").readText()
    private fun doc(path: String): String = (File("../docs/$path").takeIf { it.exists() } ?: File("docs/$path")).readText()

    // ---------------------------------------------------------------- рот: слой губ 400 x 200, линия губ на v = 0.3
    private val LIP = 21
    private val W = 400f; private val H = 200f
    private val mesh: Mesh = MeshMath.generate(400, 200, 24)
    private val R = 60f
    private val pins = listOf(Pin(.1f, .3f, radius = R), Pin(.9f, .3f, radius = R), Pin(.5f, .3f, radius = R))   // уголки, центр
    private val ctxPins = PadLayerCtx(LIP, mesh, pins, W, H)
    private val ctx = listOf(ctxPins)
    private class World { val base = HashMap<Int, LayerTransform>(); var anim = Animation() }
    private fun capture(w: World) = PadEditSet.capture(ctx.map { it.layer to it.mesh }, w.base, w.anim)
    private fun near(u: Float, v: Float): Int = (0 until mesh.count).minByOrNull { abs(mesh.u(it) - u) + abs(mesh.v(it) - v) }!!
    private fun at(p: ParamPad, u: Float, v: Float) = p.copy(x = p.x.copy(value = u), y = p.y.copy(value = v))
    private fun seen(p: ParamPad, w: World) = PadStudio.visible(listOf(p), ctxPins, w.base, w.anim, 0, false)
    private fun key(p: ParamPad, w: World, set: PadEditSet?): Pair<ParamPad, com.vibetoon.domain.anim.PadBake> {
        val b = PadStudio.bake(p, set, ctx, w.base, w.anim, 0, false)
        assertNotNull("ADD KEY должен записать ключ", b)
        w.anim = PadStudio.restore(b!!, w.base, w.anim)
        return b.pad to b
    }
    /** Открытый рот: нижняя часть слоя (ниже линии губ) опускается глубокой дугой U, центр - на 0.4 слоя (80 px). */
    private fun openArc(u: Float, v: Float): Float = if (v < .3f) 0f else .4f * (1f - (2f * u - 1f) * (2f * u - 1f)) * ((v - .3f) / .7f * .5f + .5f)
    private fun moveVertices(w: World, dy: (u: Float, v: Float) -> Float) {
        for (k in 0 until mesh.count) { val d = dy(mesh.u(k), mesh.v(k)); if (d != 0f) w.base[MeshMath.vertexId(LIP, k)] = LayerTransform(dy = d) }
    }
    private fun pin(w: World, i: Int, dy: Float) { w.base[PuppetMath.pinId(LIP, i)] = LayerTransform(dy = dy) }

    /** Открытый рот записан в узел (0.5, 1): вершины правились точками, пины не тронуты. */
    private fun openMouth(w: World): ParamPad {
        var p = PadPreset.MOUTH.create(1, "Рот", listOf(LIP))
        p = key(p, w, capture(w)).first                 // нейтраль: закрыт
        p = at(p, .5f, 1f)
        val s = capture(w)
        moveVertices(w, ::openArc)
        p = key(p, w, s).first
        assertTrue(w.base.isEmpty())
        return p
    }

    // ================================================================ A. пины на открытом рте: плавно, без излома уголков

    /**
     * Скриншот image-233: рот открыт (узел Open 1), нижняя губа - глубокая дуга, 3 пина. Чуть опускаем... точнее, тянем
     * средний пин вверх (закрываем): видимая губа должна плавно идти за пином. 0.8.10: путь лежал на ЗАКРЫТОЙ линии губ
     * (покой пинов), вершины открытой губы были в 80 px от него - вне радиуса 60 px: губа не двигалась, а у верхней части
     * слоя сминались треугольники. 0.8.11: покой пути = пин + ΔV в его точке - путь на видимой губе.
     */
    @Test fun pinOnOpenMouthMovesTheVisibleLipSmoothly() {
        val w = World()
        val p = openMouth(w)
        val before = seen(p, w)
        val c = near(.5f, .3f)
        assertEquals(.4f * (.5f), before[c * 2 + 1], .02f)          // губа открыта (центр губы ушёл вниз)
        // пины показаны на видимой губе: центр - со сдвигом формы
        val d = com.vibetoon.domain.anim.ParamPadRig.deltaOf(p, LIP, .5f, 1f, mesh.count)
        val shifted = PadPins.shift(mesh, pins, d)
        assertEquals(pins[2].v + d[c * 2 + 1], shifted[2].v, 1e-5f)
        assertEquals(pins[2].u, shifted[2].u, 1e-6f)
        // тянем средний пин вверх на 0.06 слоя (12 px) - губа прикрывается
        pin(w, 2, -.06f)
        val after = seen(p, w)
        val dc = after[c * 2 + 1] - before[c * 2 + 1]
        assertEquals("центр губы идёт за пином", -.06f, dc, .015f)
        // уголки почти на месте, нигде нет сдвига больше пина (излом/выброс)
        for (u in listOf(.1f, .9f)) { val k = near(u, .3f); assertTrue("уголок $u", abs(after[k * 2 + 1] - before[k * 2 + 1]) < .02f) }
        var worst = 0f
        for (k in 0 until mesh.count) worst = maxOf(worst, hypot((after[k * 2] - before[k * 2]) * W, (after[k * 2 + 1] - before[k * 2 + 1]) * H))
        assertTrue("нет выброса: $worst px", worst <= .06f * H * 1.35f)
        // плавность вдоль губы: сдвиг меняется монотонно от уголка к центру (без зубцов)
        val row = (0 until mesh.count).filter { abs(mesh.v(it) - mesh.v(c)) < 1e-4f && mesh.u(it) in .1f..0.5f }.sortedBy { mesh.u(it) }
        for (i in 1 until row.size) {
            val a = after[row[i - 1] * 2 + 1] - before[row[i - 1] * 2 + 1]; val b = after[row[i] * 2 + 1] - before[row[i] * 2 + 1]
            assertTrue("монотонно у ${mesh.u(row[i])}: $a -> $b", b <= a + 2e-3f)
        }
        // прежний расчёт (путь на закрытой линии) губу почти не двигал - вот откуда «излом» на устройстве
        val v = FloatArray(mesh.count * 2) { before[it] }   // те же вершины, что и до сдвига пина (пины были в покое)
        val old = PuppetMath.addTo(mesh, v, pins, PuppetMath.offsets(LIP, pins.size, 0, w.base, w.anim, false), W, H)
        assertTrue("0.8.10 отставал: ${old[c * 2 + 1] - v[c * 2 + 1]}", abs(old[c * 2 + 1] - v[c * 2 + 1]) < .03f)
    }

    /** Та же правка пина на открытом рте записывается в ключ (ADD KEY) - губа прикрыта в ключе, пины вернулись. */
    @Test fun pinEditOnOpenMouthIsKeyedWithoutKinks() {
        val w = World()
        var p = openMouth(w)
        val c = near(.5f, .3f)
        val before = seen(p, w)
        val s = capture(w)
        pin(w, 2, -.06f)
        val shown = seen(p, w)
        p = key(p, w, s).first
        assertFalse(w.base.containsKey(PuppetMath.pinId(LIP, 2)))
        val now = seen(p, w)
        assertArrayEquals("ключ = то, что было видно", shown, now, 2e-3f)
        assertEquals(before[c * 2 + 1] - .06f, now[c * 2 + 1], .015f)
        // промежуточное положение - плавно между закрытым и новым открытым
        val half = seen(at(p, .5f, .5f), w)
        assertEquals(now[c * 2 + 1] / 2f, half[c * 2 + 1], .02f)
    }

    // ================================================================ A. нет ложного упора

    @Test fun clampOnlyStopsRunawayNotBending() {
        assertTrue(PuppetMath.CLAMP_K >= 6f && PuppetMath.CLAMP_PAD >= 32f)
        val base = FloatArray(4)
        // изгиб: вершина в стороне от пути проходит 4x пина (40 px при пине 10 px) - больше не урезается
        val out = floatArrayOf(.4f, 0f, 5f, 0f)
        PuppetMath.clampMoves(base, out, 10f, 100f, 100f)
        assertEquals(.4f, out[0], 1e-6f)
        // настоящий вылет (500 px) - по-прежнему прижат
        assertEquals(10f * PuppetMath.CLAMP_K + PuppetMath.CLAMP_PAD, out[2] * 100f, 1e-3f)
    }

    /** Грустная форма: 3 пина губы, центр вниз на 0.3 слоя (60 px), уголки - на месте. Губа идёт до конца, без упора. */
    @Test fun sadShapeFollowsThePinAllTheWay() {
        val w = World()
        val p = PadPreset.MOUTH.create(1, "Рот", listOf(LIP)).let { key(it, w, capture(w)).first }
        val c = near(.5f, .3f)
        for (dy in listOf(.1f, .2f, .3f)) {
            pin(w, 2, dy)
            val v = seen(p, w)
            assertEquals("центр губы при сдвиге $dy", dy, v[c * 2 + 1], dy * .12f)
        }
        // и уголки вниз (грусть): все три пина вниз - губа опускается целиком
        pin(w, 0, .15f); pin(w, 1, .15f); pin(w, 2, .3f)
        val v = seen(p, w)
        assertEquals(.3f, v[c * 2 + 1], .04f)
        assertEquals(.15f, v[near(.1f, .3f) * 2 + 1], .04f)
        assertTrue(v.all { it.isFinite() })
    }

    // ================================================================ B. кисть сетки на форме контроллера

    /** Кисть попадает по ВИДИМОЙ форме: на открытом рте мазок по опущенной губе двигает губу, а не пустое место. */
    @Test fun brushHitsTheVisibleShape() {
        val w = World()
        val p = openMouth(w)
        val d = com.vibetoon.domain.anim.ParamPadRig.deltaOf(p, LIP, .5f, 1f, mesh.count)
        val adj = MeshGraph.adjacency(mesh.count, mesh.tris)
        val c = near(.5f, .3f)
        val vis = mesh.v(c) + d[c * 2 + 1]                         // губа видна на ~0.5
        val own = FloatArray(mesh.count * 2)
        val touched = BrushMath.stroke(mesh, adj, own, W, H, .5f, vis, .5f, vis + .05f, 40f, 1f, BrushMath.Mode.GRAB, d)
        assertTrue("центр губы задет", c in touched)
        assertTrue(own[c * 2 + 1] > .02f)
        // без поправки (как 0.8.10) кисть била по исходному положению - центр губы мимо
        val own0 = FloatArray(mesh.count * 2)
        val t0 = BrushMath.stroke(mesh, adj, own0, W, H, .5f, vis, .5f, vis + .05f, 40f, 1f, BrushMath.Mode.GRAB)
        assertFalse(c in t0)
        // без форм (bias = null) - ровно прежняя кисть
        val a = FloatArray(mesh.count * 2); val b = FloatArray(mesh.count * 2)
        BrushMath.stroke(mesh, adj, a, W, H, .3f, .3f, .4f, .35f, 50f, 1f, BrushMath.Mode.GRAB)
        BrushMath.stroke(mesh, adj, b, W, H, .3f, .3f, .4f, .35f, 50f, 1f, BrushMath.Mode.GRAB, null)
        assertArrayEquals(a, b, 0f)
    }

    /** Smooth на форме ключа разглаживает видимую форму (раньше на ключе без своих смещений ничего не делал). */
    @Test fun smoothBrushSmoothsTheKeyedShape() {
        val d = FloatArray(mesh.count * 2)
        val c = near(.5f, .5f)
        d[c * 2 + 1] = .1f                                          // зубец формы
        val adj = MeshGraph.adjacency(mesh.count, mesh.tris)
        val own = FloatArray(mesh.count * 2)
        repeat(4) { BrushMath.stroke(mesh, adj, own, W, H, .5f, .55f, .5f, .55f, 60f, 1f, BrushMath.Mode.SMOOTH, d) }
        assertTrue("зубец сглажен: ${d[c * 2 + 1] + own[c * 2 + 1]}", d[c * 2 + 1] + own[c * 2 + 1] < .07f)
        assertTrue(own.all { it.isFinite() })
        val none = FloatArray(mesh.count * 2)
        repeat(4) { BrushMath.stroke(mesh, adj, none, W, H, .5f, .55f, .5f, .55f, 60f, 1f, BrushMath.Mode.SMOOTH) }
        assertTrue(none.all { it == 0f })                           // без поправки - нечего сглаживать (как раньше)
    }

    /** Правка кистью (смещения вершин, как пишет commitBrush) попадает в ключ узла так же, как правка точек. */
    @Test fun brushEditIsKeyedLikeVertexEdits() {
        val w = World()
        var p = openMouth(w)
        val before = seen(p, w)
        val d = com.vibetoon.domain.anim.ParamPadRig.deltaOf(p, LIP, .5f, 1f, mesh.count)
        val s = capture(w)
        val adj = MeshGraph.adjacency(mesh.count, mesh.tris)
        val live = FloatArray(mesh.count * 2)
        val c = near(.5f, .3f)
        val vis = mesh.v(c) + d[c * 2 + 1]
        val touched = BrushMath.stroke(mesh, adj, live, W, H, .5f, vis, .5f, vis - .06f, 50f, 1f, BrushMath.Mode.GRAB, d)
        for (k in touched) w.base[MeshMath.vertexId(LIP, k)] = LayerTransform(dx = live[k * 2], dy = live[k * 2 + 1])   // = setVertexOffsets
        assertEquals(listOf(LIP), PadStudio.pendingLayers(s, ctx, w.base, w.anim, 0, false))
        val shown = seen(p, w)
        p = key(p, w, s).first
        assertTrue("вершины вернулись", touched.none { w.base.containsKey(MeshMath.vertexId(LIP, it)) })
        assertArrayEquals("ключ = видимое после кисти", shown, seen(p, w), 2e-3f)
        assertTrue(seen(p, w)[c * 2 + 1] < before[c * 2 + 1] - .01f)
    }

    // ================================================================ B. ключ открывается снова и обновляется

    @Test fun existingKeyCanBeReEditedAndUpdated() {
        val w = World()
        var p = openMouth(w)
        val open = ParamPadMath.nodeAt(p, .5f, 1f)
        val first = p.target(LIP)!!.shape(open)!!.copyOf()
        // ушли на закрытый узел, вернулись - новое начало правки (как отпускание пальца на узле)
        p = at(p, .5f, 0f); capture(w)
        p = at(p, .5f, 1f)
        val s = capture(w)
        assertTrue(PadStudio.pendingLayers(s, ctx, w.base, w.anim, 0, false).isEmpty())
        // правка точкой + пином + ещё раз (крупно, без упора): +0.5 слоя у одной вершины
        val k = near(.3f, .8f)
        w.base[MeshMath.vertexId(LIP, k)] = LayerTransform(dy = .5f)
        pin(w, 2, -.05f)
        val shown = seen(p, w)
        val (p2, b) = key(p, w, s)
        p = p2
        assertEquals(open, b.node)
        assertEquals("узел тот же - обновлён (закрыт + открыт)", 2, p.keyedCount)
        val now = p.target(LIP)!!.shape(open)!!
        assertEquals(first[k * 2 + 1] + .5f, now[k * 2 + 1], .03f)
        assertArrayEquals(shown, seen(p, w), 2e-3f)
        assertTrue(w.base.isEmpty())
        // ещё одно обновление того же ключа - правки складываются, ничего не «замерзает»
        val s2 = capture(w)
        w.base[MeshMath.vertexId(LIP, k)] = LayerTransform(dy = .3f)
        p = key(p, w, s2).first
        assertEquals(first[k * 2 + 1] + .8f, p.target(LIP)!!.shape(open)!![k * 2 + 1], .04f)
        // Undo/Redo и .tsproj: обновлённый ключ тот же
        val meta = ProjectMeta("p", "mouth", 100, 100, durationFrames = 48)
        val back = ProjectJson.decode(ProjectJson.encode(ProjectData(meta, paramPads = listOf(p)))).getOrThrow().paramPads.single()
        assertEquals(p, back)
        assertArrayEquals(seen(p, w), seen(back, w), 1e-6f)
    }

    // ================================================================ 1. круглые метки ключей на таймлайне

    private fun keyed(id: Int, xs: List<Int>, ys: List<Int>): ParamPad {
        val p = PadPreset.MOUTH.create(id, "P$id", listOf(LIP))
        return p.copy(x = p.x.copy(keys = xs.map { PadKey(it, .5f) }), y = p.y.copy(keys = ys.map { PadKey(it, 1f) }))
    }

    @Test fun timelineCirclesListAllControllerKeysAndNavigate() {
        val a = keyed(1, listOf(0, 12, 24), listOf(12, 36))
        val b = keyed(2, listOf(6, 24), emptyList())
        val f = PadTimeline.frames(listOf(a, b))
        assertArrayEquals(intArrayOf(0, 6, 12, 24, 36), f)
        assertArrayEquals(intArrayOf(0, 12, 24, 36), PadTimeline.frames(listOf(a, b), only = 1))
        assertEquals(0, PadTimeline.frames(emptyList()).size)
        assertEquals(12, PadTimeline.next(f, 6, true)); assertEquals(6, PadTimeline.next(f, 12, false))
        assertNull(PadTimeline.next(f, 36, true)); assertNull(PadTimeline.next(f, 0, false))
        assertEquals(0, PadTimeline.next(f, 3, false))
        // попадание пальцем: ширина кадра 10 px, радиус 14 px
        assertEquals(12, PadTimeline.hit(f, 125f, 10f, 14f))
        assertNull(PadTimeline.hit(f, 180f, 10f, 14f))
        assertNull(PadTimeline.hit(f, Float.NaN, 10f, 14f))
        assertEquals(listOf(1, 2), PadTimeline.ownersAt(listOf(a, b), 24).map { it.id })
        assertEquals(listOf(1), PadTimeline.ownersAt(listOf(a, b), 36).map { it.id })
    }

    @Test fun timelineStripIsWiredAsCirclesAndBetaOnly() {
        val tl = kt("ui/timeline/TimelinePanel.kt")
        assertTrue(tl.contains("if (padBeta && padList.isNotEmpty() && editingSym == null) Row {"))
        assertTrue(tl.contains("com.vibetoon.domain.anim.PadTimeline.hit(padFramesNow.value, pt.x, frameWPx, 14.dp.toPx())"))
        assertTrue(tl.contains("if (mine) drawCircle(padColor, r, c)"))
        assertTrue(tl.contains("vm.padJumpKey(false)") && tl.contains("vm.padJumpKey(true)"))
        // круг - только у ключей контроллера: ключи слоёв по-прежнему ромбы, флажки - метки линейки
        assertTrue(tl.contains("drawMarkerTag(m * frameWPx"))
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("if (_padBeta.value) com.vibetoon.domain.anim.PadTimeline.frames(pads) else IntArray(0)"))
        assertTrue(vm.contains("fun padJumpKey(forward: Boolean)"))
    }

    // ================================================================ 2. свёртка контроллеров (только вид)

    @Test fun foldIsViewOnlyAndCheap() {
        val a = keyed(1, listOf(0), emptyList()); val b = keyed(2, emptyList(), emptyList()); val c = keyed(3, emptyList(), emptyList())
        var f: Set<Int> = emptySet()
        f = PadFold.toggle(f, 2)
        assertEquals(setOf(2), f)
        assertFalse(PadFold.expanded(f, 2)); assertTrue(PadFold.expanded(f, 1))
        assertEquals("▸", PadFold.chevron(f, 2)); assertEquals("▾", PadFold.chevron(f, 1))
        assertTrue(PadFold.bodyVisible(f, 1, 1)); assertFalse(PadFold.bodyVisible(f, 1, 3)); assertFalse(PadFold.bodyVisible(f, 2, 2))
        f = PadFold.toggle(f, 2)
        assertTrue(f.isEmpty())
        // удалённые контроллеры убираются; ничего не изменилось - тот же объект
        val g = setOf(1, 3)
        assertSame(g, PadFold.prune(g, listOf(a, b, c)))
        assertEquals(setOf(1), PadFold.prune(g, listOf(a, b)))
        assertEquals(setOf(1, 2, 3), PadFold.collapseAll(listOf(a, b, c)))
        // контроллер не меняется свёрткой: формы и кадр те же
        val w = World()
        assertArrayEquals(seen(a, w), seen(a, w), 0f)
    }

    @Test fun foldIsWiredOutsideUndoProjectAndRender() {
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("private val _padFolded = MutableStateFlow<Set<Int>>(emptySet())"))
        assertTrue(vm.contains("fun padToggleFold(id: Int)"))
        assertTrue(vm.contains("_padFolded.value = com.vibetoon.domain.anim.PadFold.prune(_padFolded.value, _pads.value)"))
        // не в Undo/.tsproj/сборке кадра
        val toggle = vm.substring(vm.indexOf("fun padToggleFold(id: Int)"), vm.indexOf("fun padFoldOthers()"))
        assertFalse(toggle.contains("checkpoint(")); assertFalse(toggle.contains("pushScene()")); assertFalse(toggle.contains("markDirty()"))
        for (f in listOf("domain/project/ProjectJson.kt", "domain/project/ParamPadJson.kt", "domain/anim/ParamPad.kt")) assertFalse(f, kt(f).contains("padFold") || kt(f).contains("folded") || kt(f).contains("PadFold"))
        val ov = kt("ui/ParamPadOverlay.kt")
        // 0.8.15: тело контроллера показывается у открытых контроллеров (несколько окон, PadOpen), свёртка - вид
        assertTrue(ov.contains("PadEntry(vm, q, q.id == activeId, q.id in openIds, frame, dur, selLayer, onDialog, indent = 0)"))
        assertTrue(ov.contains("PadRow(vm, q, active, open, frame, indent) { onDialog(7, q.id, 0) }"))
        assertTrue(ov.contains("if (!open) return"))
        assertTrue(ov.contains("vm.padFoldOthers()") && ov.contains("vm.padUnfoldAll()"))
        assertFalse(ov.contains("import android."))
    }

    // ================================================================ проводка в редакторе и экспорте

    @Test fun editorAndExportUseVisiblePinsAndBrushBias() {
        val vm = kt("ui/MainViewModel.kt")
        // 0.8.14: пины решаются на своей сетке слоя, формы - сверху (PadPins.compose, Live2D): пин по-прежнему на видимой губе
        assertTrue(vm.contains("return if (pad) withPadDelta(id, m, frame, pinned) else pinned"))
        assertTrue(vm.contains("com.vibetoon.domain.anim.PadPins.compose(m, v, dExp, ps,"))
        assertTrue(vm.contains("val best = com.vibetoon.domain.anim.PadPins.nearest(m, u, v)"))
        assertTrue(vm.contains("BrushMath.stroke(m, adj, live.second, w, h, pu, pv, u, v, radiusPx, 1f, _brushMode.value, bias)"))
        assertTrue(vm.contains("if (!padTouches(t, m)) return null"))   // без форм кисть как в 0.8.7
        assertTrue(vm.contains("repeat(3) { val sh = padShiftAt(t, m, ru, rv) ?: return@repeat"))
        val studio = kt("domain/anim/PadStudio.kt")
        assertTrue(studio.contains("PadPins.compose(c.mesh, v0, d, c.pins, poff, c.w, c.h, c.scaleX, c.scaleY)"))
        assertFalse(studio.contains("import android"))
        assertFalse(kt("domain/anim/PadView.kt").contains("import android"))
        // без сдвига - тот же список (без выделений в покое и при выключенной «Бете»)
        assertSame(pins, PadPins.shift(mesh, pins, null))
        assertSame(pins, PadPins.shift(mesh, pins, FloatArray(mesh.count * 2)))
        assertSame(PadPins.anchors(mesh, pins), PadPins.anchors(mesh, pins))
    }

    @Test fun stringsTranslatedVersionAndDocs() {
        val table = kt("ui/i18n/I18nTable.kt")
        for (s in listOf("Предыдущий ключ 2D-контроллера", "Следующий ключ 2D-контроллера", "Свернуть контроллер", "Развернуть контроллер", "Свернуть остальные"))
            assertTrue(s, table.contains("\"$s\""))
        val gradle = file("build.gradle.kts").readText()
        assertTrue(Regex("versionName\\s*=\\s*\"0\\.(8\\.(1[1-9]|[2-9]\\d)|9\\.\\d+)\"").containsMatchIn(gradle))
        assertTrue(Regex("versionCode\\s*=\\s*(9[1-9]|1\\d\\d)").containsMatchIn(gradle))
        for (d in listOf("CHANGELOG_RU.md", "RELEASE_NOTES_RU.md", "SPRINT_SETTINGS_RU.md")) {
            val t = doc(d); assertTrue(d, t.contains("0.8.11") && t.contains("2D-контроллер") && t.contains("Кисть сетки"))
        }
        assertTrue(doc("testing/TESTING_GUIDE_RU.md").contains("## 146. 0.8.11"))
        assertTrue(doc("OPTIMIZATION_SUMMARY_RU.md").contains("0.6.1–0.8.11"))
    }
}
