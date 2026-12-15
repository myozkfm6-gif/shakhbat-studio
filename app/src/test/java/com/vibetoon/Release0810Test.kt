package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.Mesh
import com.vibetoon.domain.anim.MeshMath
import com.vibetoon.domain.anim.PadEditRef
import com.vibetoon.domain.anim.PadEditSet
import com.vibetoon.domain.anim.PadLayerCtx
import com.vibetoon.domain.anim.PadPreset
import com.vibetoon.domain.anim.PadStudio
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
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * 0.8.10 (Бета): 2D-контроллер «от правки до кадра» на сложном рте из шести слоёв (верхняя и нижняя губа, полость рта,
 * кожа, верхние и нижние зубы). Каждый тест проходит путь редактора целиком через [PadStudio]: начало правки, правка
 * вершин и пинов, ADD KEY (в узел, в промежуточное положение, для одного слоя), возврат вершин/пинов, кадр V = V0 + ΔV
 * при движении точки, ползунков и таймлайна, Undo/Redo и .tsproj.
 */
class Release0810Test {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun kt(path: String) = file("src/main/java/com/vibetoon/$path").readText()
    private fun doc(path: String): String = (File("../docs/$path").takeIf { it.exists() } ?: File("docs/$path")).readText()

    // ---------------------------------------------------------------- рот из шести слоёв
    private val UP = 11; private val LOW = 12; private val INNER = 13; private val SKIN = 14; private val TUP = 15; private val TLOW = 16
    private val lowPins = listOf(Pin(.1f, .5f), Pin(.9f, .5f), Pin(.5f, .5f))   // уголки, затем центр
    private val meshes: Map<Int, Mesh> = mapOf(
        UP to MeshMath.generate(400, 80, 16), LOW to MeshMath.generate(400, 80, 20), INNER to MeshMath.generate(300, 120, 10),
        SKIN to MeshMath.generate(600, 300, 8), TUP to MeshMath.generate(280, 40, 8), TLOW to MeshMath.generate(280, 40, 8))
    private val sizes = mapOf(UP to (400f to 80f), LOW to (400f to 80f), INNER to (300f to 120f), SKIN to (600f to 300f), TUP to (280f to 40f), TLOW to (280f to 40f))
    private val ctx: List<PadLayerCtx> = listOf(UP, LOW, INNER, SKIN, TUP, TLOW).map { l ->
        PadLayerCtx(l, meshes.getValue(l), if (l == LOW) lowPins else emptyList(), sizes.getValue(l).first, sizes.getValue(l).second)
    }
    private fun c(l: Int) = ctx.first { it.layer == l }
    private fun m(l: Int) = meshes.getValue(l)
    private fun capture(base: Map<Int, LayerTransform>, anim: Animation) = PadEditSet.capture(ctx.map { it.layer to it.mesh }, base, anim)
    private fun near(l: Int, u: Float, v: Float): Int { val mm = m(l); return (0 until mm.count).minByOrNull { abs(mm.u(it) - u) + abs(mm.v(it) - v) }!! }
    private fun at(p: ParamPad, u: Float, v: Float) = p.copy(x = p.x.copy(value = u), y = p.y.copy(value = v))

    /** Сцена редактора: base (ручные смещения), анимация, кадр. Правки - как у инструментов Mesh и пинов. */
    private class World { val base = HashMap<Int, LayerTransform>(); var anim = Animation() }
    private fun moveVertices(w: World, l: Int, dy: (u: Float, v: Float) -> Float) {
        val mm = m(l)
        for (k in 0 until mm.count) { val d = dy(mm.u(k), mm.v(k)); if (d != 0f) w.base[MeshMath.vertexId(l, k)] = LayerTransform(dy = d) }
    }
    private fun pullLowerLipCenter(w: World, dy: Float) { w.base[PuppetMath.pinId(LOW, 2)] = LayerTransform(dy = dy) }
    private fun openEdits(w: World) {
        pullLowerLipCenter(w, .35f)                                   // нижняя губа - дугой вниз (пины)
        moveVertices(w, UP) { u, _ -> -.08f * (1f - abs(u - .5f) * 2f) }   // верхняя губа чуть вверх
        moveVertices(w, INNER) { _, v -> .25f * v }                   // полость растягивается вниз
        moveVertices(w, SKIN) { u, v -> if (v > .5f) .05f * (1f - abs(u - .5f) * 2f) else 0f }   // кожа подбородка
        moveVertices(w, TLOW) { _, _ -> .4f }                         // нижние зубы уходят вниз
        moveVertices(w, TUP) { _, _ -> -.05f }                        // верхние - чуть вверх
    }

    private fun key(p: ParamPad, w: World, set: PadEditSet?, only: Int? = null, frame: Int = 0, fx: Boolean = false): Pair<ParamPad, com.vibetoon.domain.anim.PadBake> {
        val b = PadStudio.bake(p, set, ctx, w.base, w.anim, frame, fx, only)
        assertNotNull("ADD KEY должен записать ключ", b)
        w.anim = PadStudio.restore(b!!, w.base, w.anim)
        return b.pad to b
    }
    private fun seen(p: ParamPad, w: World, l: Int, frame: Int = 0, fx: Boolean = false) = PadStudio.visible(listOf(p), c(l), w.base, w.anim, frame, fx)
    private fun maxAbs(a: FloatArray) = a.maxOf { abs(it) }

    // ================================================================ сбой с устройства: правка не того слоя

    /**
     * Ровно сценарий со скриншотов: контроллер «Рот» привязан к верхней губе, а пользователь гнёт пинами НИЖНЮЮ губу.
     * 0.8.9: ключ записывался нулевым (у верхней губы правки нет), пины нижней губы оставались согнутыми - кадры 0 и 10
     * одинаковые, точка ничего не анимирует. 0.8.10: слой с правкой привязывается сам, форма записывается, пины
     * возвращаются - точка открывает и закрывает рот.
     */
    @Test fun editOnUnboundLayerIsAutoBoundKeyedAndAnimates() {
        val w = World()
        var p = PadPreset.MOUTH.create(1, "Рот", listOf(UP))
        assertEquals(.5f, p.x.value, 0f); assertEquals(0f, p.y.value, 0f)
        // закрытый рот - ADD KEY сразу (нейтраль)
        p = key(p, w, capture(w.base, w.anim)).first
        assertTrue(p.isKeyed(ParamPadMath.nodeAt(p, .5f, 0f)))
        // точка вверх; новое начало правки (как после отпускания пальца), нижняя губа - пинами вниз
        p = at(p, .5f, 1f)
        val set = capture(w.base, w.anim)
        pullLowerLipCenter(w, .35f)
        assertEquals(listOf(LOW), PadStudio.pendingLayers(set, ctx, w.base, w.anim, 0, false))
        val (p2, b) = key(p, w, set)
        p = p2
        assertEquals(listOf(LOW), b.bound)
        assertNotNull("нижняя губа привязана", p.target(LOW))
        assertTrue(b.keyed.containsAll(listOf(UP, LOW)))
        // пины вернулись: изгиб живёт только в ключе
        assertFalse(w.base.containsKey(PuppetMath.pinId(LOW, 2)))
        assertTrue(PadStudio.pendingLayers(set, ctx, w.base, w.anim, 0, false).isEmpty())
        val k = near(LOW, .5f, .5f)
        assertEquals(.35f, seen(p, w, LOW)[k * 2 + 1], .04f)            // точка вверху - рот открыт
        assertEquals(0f, seen(at(p, .5f, 0f), w, LOW)[k * 2 + 1], 1e-5f) // внизу - закрыт
        assertEquals(.175f, seen(at(p, .5f, .5f), w, LOW)[k * 2 + 1], .03f) // на полпути - наполовину
    }

    /** Слой, привязанный к контроллеру с ключами («Слои с сеткой…» / автопривязка), в старых ключах - исходный вид. */
    @Test fun layerBoundLaterRestsAtEarlierKeysSoTheMouthCloses() {
        var p = PadPreset.MOUTH.create(1, "Рот", listOf(UP))
        val bottom = ParamPadMath.nodeAt(p, .5f, 0f); val top = ParamPadMath.nodeAt(p, .5f, 1f)
        p = p.withShape(UP, bottom, FloatArray(m(UP).count * 2), m(UP).count)
        val q = p.withRestLayer(LOW, m(LOW).count)
        assertTrue(q.target(LOW)!!.isKeyed(bottom)); assertFalse(q.target(LOW)!!.isKeyed(top))
        assertTrue(q.target(LOW)!!.shape(bottom)!!.all { it == 0f })
        assertTrue(q.target(LOW)!!.fits(m(LOW).count))
        // уже привязан / пустой контроллер - без лишних форм
        assertSame(q, q.withRestLayer(LOW, m(LOW).count))
        val empty = PadPreset.MOUTH.create(2, "Рот", listOf(UP))
        assertEquals(0, empty.withRestLayer(LOW, m(LOW).count).target(LOW)!!.keyedCount)
        // открытая форма записана после привязки: внизу рот закрыт, вверху открыт
        val open = FloatArray(m(LOW).count * 2) { if (it % 2 == 1) .3f else 0f }
        val r = q.withShape(LOW, top, open, m(LOW).count)
        assertEquals(0f, ParamPadRig.deltaOf(at(r, .5f, 0f), LOW, .5f, 0f, m(LOW).count)[1], 0f)
        assertEquals(.15f, ParamPadRig.deltaOf(r, LOW, .5f, .5f, m(LOW).count)[1], 1e-5f)
    }

    // ================================================================ весь рот: закрыт -> полуоткрыт -> открыт

    @Test fun sixLayerMouthOpensSmoothlyAndContinuouslyWhenThePointIsDragged() {
        val w = World()
        var p = PadPreset.MOUTH.create(1, "Рот", ctx.map { it.layer })
        p = key(p, w, capture(w.base, w.anim)).first                 // закрыт
        p = at(p, .5f, 1f)
        val set = capture(w.base, w.anim)
        openEdits(w)
        val (p2, b) = key(p, w, set)
        p = p2
        assertEquals(6, b.keyed.size); assertTrue(b.bound.isEmpty())
        assertTrue("все правки ушли в ключ", w.base.isEmpty())
        // точку тянут снизу вверх мелкими шагами: каждый слой меняется монотонно и без скачков (рывок ≤ 2 шагов)
        val rig = ParamPadRig()
        for (l in ctx.map { it.layer }) {
            val open = seen(p, w, l)
            val peak = maxAbs(open)
            assertTrue("у слоя $l есть форма открытия", peak > .01f)
            val idx = open.indices.maxByOrNull { abs(open[it]) }!!
            var prev = 0f
            for (i in 0..40) {
                val v = i / 40f
                val now = seen(at(p, .5f, v), w, l)[idx]
                assertTrue("слой $l, v=$v: монотонно", abs(now) + 1e-5f >= abs(prev))
                assertTrue("слой $l, v=$v: без скачка", abs(now - prev) <= abs(open[idx]) / 40f * 2f + 1e-5f)
                prev = now
                // горячий путь редактора (общий буфер) даёт то же, что расчёт с нуля
                val d = rig.delta(listOf(at(p, .5f, v)), l, m(l).count, 0f)
                val ref = ParamPadRig.sumOf(listOf(at(p, .5f, v)), l, m(l).count, 0f)
                if (ref == null) assertNull(d) else assertArrayEquals(ref, d, 1e-6f)
            }
            assertEquals(open[idx], prev, 1e-4f)
            // полуоткрыт - ровно половина формы (линейно между двумя ключами по оси)
            assertEquals(open[idx] / 2f, seen(at(p, .5f, .5f), w, l)[idx], abs(open[idx]) * .05f + 1e-5f)
        }
    }

    // ================================================================ ключ между узлами: «полуоткрыт»

    @Test fun addKeyBetweenNodesAddsTheNodeAndKeepsExistingKeys() {
        val w = World()
        var p = PadPreset.MOUTH.create(1, "Рот", listOf(LOW, TLOW))
        assertEquals(1, p.y.divisions)                                 // у набора «Рот»: Open 0 / 1
        p = key(p, w, capture(w.base, w.anim)).first
        p = at(p, .5f, 1f)
        var set = capture(w.base, w.anim)
        pullLowerLipCenter(w, .4f); moveVertices(w, TLOW) { _, _ -> .4f }
        p = key(p, w, set).first
        val k = near(LOW, .5f, .5f)
        val topBefore = p.target(LOW)!!.shape(ParamPadMath.nodeAt(p, .5f, 1f))!!.copyOf()
        // точка на Mouth Open 0.52 (между узлами), полуоткрытая губа - не половина, а «округлённая» форма
        p = at(p, .5f, .52f)
        set = capture(w.base, w.anim)
        val spot = PadStudio.keySpot(p, 0)!!
        assertTrue(spot.refined); assertFalse(spot.snapped)
        assertEquals(2, spot.pad.y.divisions)
        assertEquals(.5f, spot.v, 0f)
        pullLowerLipCenter(w, .05f)                                    // правка поверх видимой полуформы
        val (p2, b) = key(p, w, set)
        p = p2
        assertTrue(b.refined)
        assertEquals(.5f, p.y.value, 0f)                               // точка встала на новый узел
        val mid = ParamPadMath.nodeAt(p, .5f, .5f)
        assertEquals(b.node, mid)
        // прежние ключи - на своих местах
        assertTrue(p.isKeyed(ParamPadMath.nodeAt(p, .5f, 0f)))
        assertArrayEquals(topBefore, p.target(LOW)!!.shape(ParamPadMath.nodeAt(p, .5f, 1f))!!, 0f)
        // в новом узле - видимое (≈ 0.52 открытия + своя правка), между узлами - кусочно-линейно через него
        val midY = seen(p, w, LOW)[k * 2 + 1]
        assertTrue("полуоткрыт сильнее половины", midY > .4f * .52f)
        assertEquals((midY + 0f) / 2f, seen(at(p, .5f, .25f), w, LOW)[k * 2 + 1], .02f)
        assertEquals((midY + topBefore[k * 2 + 1]) / 2f, seen(at(p, .5f, .75f), w, LOW)[k * 2 + 1], .02f)
        // нижние зубы: в новом узле - ровно то, что было видно (их не правили)
        val tk = near(TLOW, .5f, .5f)
        assertEquals(.4f * .52f, seen(p, w, TLOW)[tk * 2 + 1], 1e-3f)
    }

    @Test fun keySpotFindsFinerNodeOrNearestNode() {
        val p = ParamPad.create(1, "2D", listOf(1), xDiv = 2, yDiv = 1)
        // 1/3 -> 3 деления нельзя (не кратно 2), 6 делений: узел 2/6
        PadStudio.keySpot(at(p, 1f / 3f, 0f), 0)!!.let { assertTrue(it.refined); assertEquals(6, it.pad.x.divisions); assertEquals(1f / 3f, it.u, 1e-6f) }
        // 0.25 -> 4 деления
        PadStudio.keySpot(at(p, .25f, 1f), 0)!!.let { assertEquals(4, it.pad.x.divisions); assertEquals(.25f, it.u, 0f); assertEquals(1f, it.v, 0f) }
        // 0.07 - ближе к 0, чем к любому узлу до 8 делений -> ближайший узел, сетка та же
        PadStudio.keySpot(at(p, .07f, 0f), 0)!!.let { assertTrue(it.snapped); assertFalse(it.refined); assertEquals(2, it.pad.x.divisions); assertEquals(0f, it.u, 0f) }
        // на узле - без изменений (тот же объект)
        PadStudio.keySpot(at(p, .5f, 0f), 0)!!.let { assertFalse(it.refined || it.snapped) }
        val onNode = at(p, .5f, 0f)
        assertSame(onNode, PadStudio.keySpot(onNode, 0)!!.pad)
        // ось с ключами таймлайна: ключ кадра встаёт ровно на узел (точка не прыгает при Play)
        val keyed = p.copy(y = p.y.withKey(0, 0f).withKey(20, .48f))
        val s = PadStudio.keySpot(keyed, 20)!!
        assertEquals(.5f, s.pad.y.valueAt(20f), 0f)
        assertEquals(0f, s.pad.y.valueAt(0f), 0f)
    }

    // ================================================================ форма рта: грусть ↔ нейтраль ↔ улыбка × открытие

    @Test fun formAndOpenKeysBlendEverywhereOnTheGridWithoutJumps() {
        val w = World()
        var p = PadPreset.MOUTH.create(1, "Рот", listOf(UP, LOW))
        fun keyAt(u: Float, v: Float, edit: () -> Unit) { p = at(p, u, v); val s = capture(w.base, w.anim); edit(); p = key(p, w, s).first }
        keyAt(.5f, 0f) {}                                                                          // нейтраль
        keyAt(1f, 0f) { moveVertices(w, UP) { u, _ -> -.1f * abs(u - .5f) * 2f } }                // улыбка: уголки вверх
        keyAt(0f, 0f) { moveVertices(w, UP) { u, _ -> .1f * abs(u - .5f) * 2f } }                 // грусть: уголки вниз
        keyAt(.5f, 1f) { pullLowerLipCenter(w, .3f) }                                              // открыт
        assertTrue(w.base.isEmpty())
        val corner = near(UP, .05f, .5f)
        // вдоль линии формы: грусть -> нейтраль -> улыбка - линейно по отрезкам, без нулей посередине
        assertEquals(.09f, seen(at(p, 0f, 0f), w, UP)[corner * 2 + 1], .01f)
        assertEquals(.045f, seen(at(p, .25f, 0f), w, UP)[corner * 2 + 1], .006f)
        assertEquals(0f, seen(at(p, .5f, 0f), w, UP)[corner * 2 + 1], 1e-5f)
        assertEquals(-.045f, seen(at(p, .75f, 0f), w, UP)[corner * 2 + 1], .006f)
        // плотный обход всей площадки: соседние точки дают близкие сетки (нет скачков и «залипаний»)
        val n = 24
        for (l in listOf(UP, LOW)) {
            val grid = Array(n + 1) { i -> Array(n + 1) { j -> seen(at(p, i / n.toFloat(), j / n.toFloat()), w, l) } }
            val peak = grid.maxOf { r -> r.maxOf { maxAbs(it) } }
            for (i in 0..n) for (j in 0..n) {
                if (i < n) { val d = grid[i][j].indices.maxOf { abs(grid[i][j][it] - grid[i + 1][j][it]) }; assertTrue("слой $l ($i,$j)->x: $d", d <= peak * 2.5f / n + 1e-4f) }
                if (j < n) { val d = grid[i][j].indices.maxOf { abs(grid[i][j][it] - grid[i][j + 1][it]) }; assertTrue("слой $l ($i,$j)->y: $d", d <= peak * 2.5f / n + 1e-4f) }
            }
        }
        // веса в сумме 1 в любой точке; 0.8.15: в ячейке с тремя ключами четвёртый угол достраивается параллелограммом
        // (улыбка + открыт = улыбка + открыт − нейтраль), поэтому вес противоположного угла может быть отрицательным,
        // но не меньше −1, а на узлах с ключами и в ячейках со всеми ключами веса неотрицательны
        val keyed = BooleanArray(6) { p.isKeyed(it) }
        val wts = FloatArray(6)
        for (i in 0..20) for (j in 0..20) {
            assertTrue(ParamPadMath.weights(3, 2, keyed, i / 20f, j / 20f, wts))
            assertEquals(1f, wts.sum(), 1e-5f); assertTrue(wts.all { it >= -1f - 1e-5f && it <= 2f + 1e-5f })
            if (j == 0) assertTrue(wts.all { it >= 0f })
        }
    }

    // ================================================================ слой без формы в узле, ключ для одного слоя

    @Test fun layerWithoutShapeAtNodeInterpolatesFromItsOwnKeys() {
        val w = World()
        var p = PadPreset.MOUTH.create(1, "Рот", listOf(LOW, SKIN))
        p = ParamPadMath.regrid(p, 2, 2)!!
        p = key(p, w, capture(w.base, w.anim)).first
        p = at(p, .5f, 1f); var s = capture(w.base, w.anim)
        pullLowerLipCenter(w, .3f); moveVertices(w, SKIN) { _, _ -> .1f }
        p = key(p, w, s).first
        // полуоткрыт: правим ТОЛЬКО губу («ADD KEY только для слоя») - у кожи в среднем узле формы нет
        p = at(p, .5f, .5f); s = capture(w.base, w.anim)
        pullLowerLipCenter(w, .1f)
        moveVertices(w, SKIN) { _, _ -> .5f }                          // правка кожи остаётся незаписанной
        val (p2, b) = key(p, w, s, only = LOW)
        p = p2
        assertEquals(listOf(LOW), b.keyed)
        val mid = ParamPadMath.nodeAt(p, .5f, .5f)
        assertTrue(p.target(LOW)!!.isKeyed(mid)); assertFalse(p.target(SKIN)!!.isKeyed(mid))
        assertTrue("правка кожи не потеряна", w.base.containsKey(MeshMath.vertexId(SKIN, 0)))
        assertEquals(listOf(SKIN), PadStudio.pendingLayers(s, ctx, w.base, w.anim, 0, false))
        // кожа в среднем узле - между своими ключами (0 и 0.1) = 0.05 (+ незаписанная правка 0.5)
        val sk = near(SKIN, .5f, .5f)
        assertEquals(.05f + .5f, seen(p, w, SKIN)[sk * 2 + 1], 1e-4f)
        // губа - своя форма узла, другие слои не сломаны
        val lk = near(LOW, .5f, .5f)
        assertTrue(seen(p, w, LOW)[lk * 2 + 1] > .15f)
    }

    // ================================================================ незаписанная правка и смена узла

    @Test fun pendingEditSurvivesNodeChangeAndGoesIntoTheNewNode() {
        val w = World()
        var p = PadPreset.MOUTH.create(1, "Рот", listOf(LOW))
        val s = capture(w.base, w.anim)
        pullLowerLipCenter(w, .3f)                                     // согнули губу, ещё стоя внизу
        p = at(p, .5f, 1f)                                             // передумали: точка вверх, потом ADD KEY
        val (p2, _) = key(p, w, s)
        p = p2
        val top = ParamPadMath.nodeAt(p, .5f, 1f); val bottom = ParamPadMath.nodeAt(p, .5f, 0f)
        assertTrue(p.isKeyed(top)); assertFalse(p.isKeyed(bottom))
        assertTrue(w.base.isEmpty())
    }

    // ================================================================ сетки меняются во время правки

    @Test fun editSetSyncKeepsPendingEditsAcrossMeshChanges() {
        val w = World()
        val list = ctx.map { it.layer to it.mesh }
        val s0 = PadEditSet.capture(list, w.base, w.anim)
        assertSame(s0, s0.sync(list, w.base, w.anim))                 // ничего не изменилось - тот же объект
        // правка нижних зубов, затем у них «удалили треугольники» (новая сетка, то же число вершин)
        moveVertices(w, TLOW) { _, _ -> .2f }
        val tl = m(TLOW)
        val same = Mesh(tl.verts.copyOf(), tl.tris.copyOf())
        val list2 = list.map { if (it.first == TLOW) TLOW to same else it }
        val s1 = s0.sync(list2, w.base, w.anim)
        assertNotSame(s0, s1)
        assertSame(same, s1.ref(TLOW)!!.mesh)
        assertTrue("правка сохранилась", s1.ref(TLOW)!!.hasEdit(0, 0, false, w.base, w.anim))
        // новый слой с сеткой появился посреди правки - его начало = сейчас; удалённый слой уходит
        val extra = MeshMath.generate(100, 100, 4)
        w.base[MeshMath.vertexId(99, 0)] = LayerTransform(dx = .1f)
        val s2 = s1.sync(list2.filter { it.first != SKIN } + (99 to extra), w.base, w.anim)
        assertNull(s2.ref(SKIN))
        assertFalse(s2.ref(99)!!.hasEdit(0, 0, false, w.base, w.anim))
        // другое число вершин (новая «Авто-сетка») - начало правки заново
        val dense = MeshMath.generate(280, 40, 16)
        assertTrue(dense.count != tl.count)
        assertNull(s1.ref(TLOW)!!.rebind(dense))
        // «только слой»: новое начало только у него
        val s3 = s1.recaptured(setOf(TLOW), w.base, w.anim)
        assertFalse(s3.ref(TLOW)!!.hasEdit(0, 0, false, w.base, w.anim))
        assertSame(s1.ref(UP), s3.ref(UP))
    }

    @Test fun hasEditMatchesTheFullEditIncludingFxTracks() {
        val w = World()
        val ref = PadEditRef.capture(LOW, m(LOW), w.base, w.anim)
        assertFalse(ref.hasEdit(3, 5, true, w.base, w.anim))
        // новый объект с тем же значением - не правка
        w.base[MeshMath.vertexId(LOW, 3)] = LayerTransform()
        assertFalse(ref.hasEdit(3, 5, true, w.base, w.anim))
        // ключ пина на кадре (FX) - правка; без FX дорожки не считаются
        w.anim = w.anim.withKey(PuppetMath.pinId(LOW, 1), 5, LayerTransform(dx = .05f))
        assertTrue(ref.hasEdit(3, 5, true, w.base, w.anim))
        assertFalse(ref.hasEdit(3, 5, false, w.base, w.anim))
        assertEquals(ref.pinEdit(3, 5, true, w.base, w.anim).any { abs(it) > PadEditRef.EDIT_EPS }, ref.hasEdit(3, 5, true, w.base, w.anim))
        // пин сверх [pinCount] не учитывается
        val r2 = PadEditRef.capture(LOW, m(LOW), HashMap(), Animation())
        val b2 = hashMapOf(PuppetMath.pinId(LOW, 5) to LayerTransform(dy = .2f))
        assertFalse(r2.hasEdit(3, 0, false, b2, Animation())); assertTrue(r2.hasEdit(6, 0, false, b2, Animation()))
    }

    // ================================================================ правка пинами под FX и ключи пинов на кадре 0

    @Test fun pinEditsRecordedAsTimelineKeysAreBakedAndTheirKeysRemoved() {
        val w = World()
        var p = PadPreset.MOUTH.create(1, "Рот", listOf(UP))      // привязана верхняя губа, правят нижнюю
        p = key(p, w, capture(w.base, w.anim), frame = 10, fx = true).first
        p = at(p, .5f, 1f)
        val s = capture(w.base, w.anim)
        // FX вкл: перетаскивание пина пишет ключи (исходное положение на кадре 0 и правка на кадре 10)
        val ids = (0 until 3).map { PuppetMath.pinId(LOW, it) }
        w.anim = com.vibetoon.domain.anim.DeformAutoKey.key(w.anim, ids, 10, mapOf(ids[2] to LayerTransform(dy = .3f)))
        assertTrue(w.anim.tracks.keys.any { it in ids })
        val (p2, b) = key(p, w, s, frame = 10, fx = true)
        p = p2
        assertEquals(listOf(LOW), b.bound)
        assertTrue("ключи пинов, ставшие формой, убраны с таймлайна", w.anim.tracks.keys.none { it in ids })
        val k = near(LOW, .5f, .5f)
        assertEquals(.3f, PadStudio.visible(listOf(p), c(LOW), w.base, w.anim, 10, true)[k * 2 + 1], .04f)
        assertEquals(0f, PadStudio.visible(listOf(at(p, .5f, 0f)), c(LOW), w.base, w.anim, 0, true)[k * 2 + 1], 1e-5f)
    }

    // ================================================================ таймлайн, Play, скраб

    @Test fun timelineKeysDriveAllLayersSmoothlyAndTheRigReusesBuffers() {
        val w = World()
        var p = PadPreset.MOUTH.create(1, "Рот", ctx.map { it.layer })
        p = key(p, w, capture(w.base, w.anim)).first
        p = at(p, .5f, 1f); val s = capture(w.base, w.anim); openEdits(w); p = key(p, w, s).first
        // ключи оси Open: кадр 0 - закрыт, 12 - открыт, 24 - полуоткрыт
        p = p.copy(y = p.y.withKey(0, 0f).withKey(12, 1f).withKey(24, .5f))
        val rig = ParamPadRig()
        val tk = near(TLOW, .5f, .5f)
        var prev = 0f
        for (f in 0..12) {
            val y = PadStudio.visible(listOf(p), c(TLOW), w.base, w.anim, f, false)[tk * 2 + 1]
            assertTrue("кадр $f: монотонно", y + 1e-6f >= prev)
            prev = y
            for (l in ctx.map { it.layer }) {
                val a = rig.delta(listOf(p), l, m(l).count, f.toFloat())
                val b = ParamPadRig.sumOf(listOf(p), l, m(l).count, f.toFloat())
                if (b == null) assertNull(a) else assertArrayEquals(b, a, 1e-6f)
            }
        }
        assertEquals(.4f, prev, 1e-3f)
        assertEquals(.2f, PadStudio.visible(listOf(p), c(TLOW), w.base, w.anim, 24, false)[tk * 2 + 1], 1e-3f)
        // повтор кадра (Play по кругу, разогрев) - без пересчёта, тот же буфер
        val a1 = rig.delta(listOf(p), TLOW, m(TLOW).count, 7f)
        val n1 = rig.computeCount
        val a2 = rig.delta(listOf(p), TLOW, m(TLOW).count, 7f)
        assertSame(a1, a2); assertEquals(n1, rig.computeCount)
        // номер пересчёта никогда не повторяется, даже после clear() (открытие проекта)
        val st = rig.stamp(TLOW)
        rig.clear()
        rig.delta(listOf(p), TLOW, m(TLOW).count, 3f)
        assertTrue(rig.stamp(TLOW) > st)
    }

    // ================================================================ Undo/Redo и .tsproj

    @Test fun undoRedoAndProjectFileKeepEveryShape() {
        val w = World()
        var p = PadPreset.MOUTH.create(1, "Рот", listOf(UP, LOW, TLOW))
        p = key(p, w, capture(w.base, w.anim)).first
        // Undo: снимок до ADD KEY (контроллер + смещения) - как checkpoint("pad-key") в редакторе
        p = at(p, .5f, .5f); val s = capture(w.base, w.anim)
        pullLowerLipCenter(w, .2f); moveVertices(w, TLOW) { _, _ -> .2f }
        val undoPad = p; val undoBase = HashMap(w.base); val undoAnim = w.anim
        val (p2, b) = key(p, w, s)
        p = p2
        assertTrue(b.refined)
        val redoPad = p
        // Undo возвращает правку на вершины/пины и прежний контроллер; Redo - ключ без правки
        w.base.clear(); w.base.putAll(undoBase); w.anim = undoAnim
        val k = near(LOW, .5f, .5f)
        val beforeUndo = seen(undoPad, w, LOW)[k * 2 + 1]
        assertEquals(.2f, beforeUndo, .04f)
        w.base.clear()
        assertEquals(beforeUndo, seen(redoPad, w, LOW)[k * 2 + 1], 1e-4f)
        // .tsproj: формы всех слоёв, добавленный узел, подписи и значения осей - те же; кадр тот же
        val meta = ProjectMeta("p", "mouth", 100, 100, durationFrames = 48)
        val back = ProjectJson.decode(ProjectJson.encode(ProjectData(meta, paramPads = listOf(redoPad)))).getOrThrow().paramPads.single()
        assertEquals(redoPad, back)
        assertEquals(2, back.y.divisions)
        for (l in listOf(UP, LOW, TLOW)) for (v in listOf(0f, .25f, .5f, .75f, 1f))
            assertArrayEquals(seen(at(redoPad, .5f, v), w, l), seen(at(back, .5f, v), w, l), 1e-6f)
    }

    // ================================================================ проводка в редакторе

    @Test fun editorUsesThePipelineEverywhere() {
        val vm = kt("ui/MainViewModel.kt")
        // ADD KEY - через PadStudio: все слои с сеткой, автопривязка, промежуточный узел, возврат после Undo-снимка
        val add = vm.substring(vm.indexOf("    fun padAddKey(only: Int? = null) {"), vm.indexOf("    /** «Удалить ключ»: форма узла"))
        assertTrue(add.contains("com.vibetoon.domain.anim.PadStudio.bake(p, set, ctx, base, _animation.value, f, _fx.value, only)"))
        assertTrue(add.indexOf("checkpoint(\"pad-key\", force = true)") < add.indexOf("PadStudio.restore(b, base, _animation.value)"))
        // начало правки - у всех слоёв с сеткой на рисунке и синхронно со сменой сеток (дешёвая проверка ссылки)
        assertTrue(vm.contains("private fun padEditMeshes(): List<Pair<Int, Mesh>>"))
        assertTrue(vm.contains("if (padEditRef != null && meshLayers !== padSyncMeshes) padSyncEdit()"))
        assertTrue(vm.contains("fun padPendingUnbound(): List<Int>"))
        // ΔV - в каждом кадре редактора и экспорта (как в 0.8.8), без выделений в покое
        // 0.8.14: ΔV складывается поверх пинов (PadPins.compose); выключенная «Бета» или нет контроллеров - как в 0.8.7
        assertTrue(vm.contains("val pad = _padBeta.value && _pads.value.isNotEmpty()"))
        assertTrue(vm.contains("return if (pad) withPadDelta(id, m, frame, pinned) else pinned"))
        val ov = kt("ui/ParamPadOverlay.kt")
        assertTrue(ov.contains("Button(onClick = { vm.padAddKey() }, enabled = ready,"))
        assertFalse(kt("domain/anim/PadStudio.kt").contains("import android"))
    }

    @Test fun versionStringsAndDocs() {
        val gradle = file("build.gradle.kts").readText()
        assertTrue(Regex("versionName\\s*=\\s*\"0\\.(8\\.[12]\\d|9\\.\\d+)\"").containsMatchIn(gradle))
        assertTrue(Regex("versionCode\\s*=\\s*(9\\d|1\\d\\d)").containsMatchIn(gradle))
        val table = kt("ui/i18n/I18nTable.kt")
        for (s in listOf("Ключ записан в новый узел между узлами: ", "Ключ записан в ближайший узел: ", "Слои с правкой привязаны к контроллеру: ",
                "Правка у слоёв без привязки: ")) assertTrue(s, table.contains(s.replace(" ", "\\\\ ")))
        for (s in listOf("ADD KEY добавит узел", "между узлами")) assertTrue(s, table.contains("\"$s\""))
        for (d in listOf("CHANGELOG_RU.md", "RELEASE_NOTES_RU.md", "SPRINT_SETTINGS_RU.md")) {
            val t = doc(d); assertTrue(d, t.contains("0.8.10") && t.contains("2D-контроллер"))
        }
        assertTrue(doc("testing/TESTING_GUIDE_RU.md").contains("## 145. 0.8.10"))
        assertTrue(doc("OPTIMIZATION_SUMMARY_RU.md").contains("0.6.1–0.8.10"))
    }
}
