package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.AnimationTrack
import com.vibetoon.domain.anim.ClipRetime
import com.vibetoon.domain.anim.ClipSpeed
import com.vibetoon.domain.anim.Effect
import com.vibetoon.domain.anim.EffectMath
import com.vibetoon.domain.anim.EffectTracks
import com.vibetoon.domain.anim.Keyframe
import com.vibetoon.domain.anim.MovePath
import com.vibetoon.domain.anim.PathFollow
import com.vibetoon.domain.anim.PathLayerMath
import com.vibetoon.domain.model.Affine2D
import com.vibetoon.domain.model.LeafNode
import com.vibetoon.domain.project.Clip
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.TimeKey
import com.vibetoon.domain.project.VolKey
import com.vibetoon.domain.render.LayerTransform
import com.vibetoon.domain.render.PivotMath
import com.vibetoon.domain.render.SceneBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.7.0: «Движение по пути» - опорная точка при изменении размера пути, мгновенная и полная смена фигуры; скорость
 * клипа - точный возврат к исходному 1x (вместе с длиной проекта).
 */
class Release070Test {

    private fun src(path: String) = File("src/main/java/com/vibetoon/$path").readText()

    private fun body(text: String, start: String): String {
        val i = text.indexOf(start)
        assertTrue("нет $start", i >= 0)
        var depth = 0; var j = text.indexOf('{', i)
        while (j < text.length) {
            if (text[j] == '{') depth++ else if (text[j] == '}') { depth--; if (depth == 0) break }
            j++
        }
        return text.substring(i, j + 1)
    }

    private fun fx(type: Int, vararg p: Pair<Int, Float>): Effect {
        val e = EffectMath.create(type)!!
        val list = e.p.toMutableList(); for ((i, v) in p) list[i] = v
        return e.copy(p = list)
    }

    private val layer = 100_011
    private val pathLayer = 100_040

    private fun key(f: Int, v: Float = f.toFloat()) = Keyframe(f, v, 0f, 1f, 1f, 0f)

    private fun near(msg: String, a: Pair<Float, Float>, b: Pair<Float, Float>, eps: Float = 1e-2f) {
        assertTrue("$msg: $a vs $b", Math.hypot((a.first - b.first).toDouble(), (a.second - b.second).toDouble()) < eps)
    }

    private fun drawn(q: FloatArray, lx: Float, ly: Float): Pair<Float, Float> {
        val u = lx / 100f; val v = ly / 100f
        return (q[0] + u * (q[2] - q[0]) + v * (q[6] - q[0])) to (q[1] + u * (q[3] - q[1]) + v * (q[7] - q[1]))
    }

    /**
     * Слой с ключами «Движения по пути» на кадрах 0 и 48 (ромб хранит ВСЕ параметры - как делает VM через snapshot):
     * Круг 400×260, положение 0 -> 100 %.
     */
    private fun keyed(): Pair<List<Effect>, Animation> {
        val list = EffectTracks.assignSlots(listOf(fx(EffectMath.MOVE_PATH, 0 to 0f, 1 to 400f, 2 to 260f, 3 to 0f, 4 to 0f, 5 to 0f)))
        var a = EffectTracks.snapshot(layer, list, Animation(), 0)
        a = EffectTracks.snapshot(layer, list, a, 48)
        a = a.withKey(EffectTracks.id(layer, list[0].slot, 3), 48, LayerTransform(dx = 100f))
        return list to a
    }

    private fun offset(list: List<Effect>, a: Animation, f: Int): Pair<Float, Float> {
        val t = EffectTracks.applyTransform(layer, list, a, f, 24, LayerTransform())
        return t.dx to t.dy
    }

    private fun expected(p: List<Float>, percent: Float): Pair<Float, Float> {
        val out = FloatArray(3)
        assertTrue(MovePath.place(p, percent, out))
        return out[0] to out[1]
    }

    // ---------------------------------------------------------------- 1. опорная точка и размер пути

    @Test fun pathSizeChangeAppliesOnEveryFrameSoThePivotFollowsTheResizedPath() {
        val (list, anim) = keyed()
        val slot = list[0].slot
        // до 0.7.0: правка ширины на кадре 0 писала ключ только туда - на кадрах 24 и 48 оставалась старая ширина
        val old = anim.withKey(EffectTracks.id(layer, slot, 1), 0, LayerTransform(dx = 900f))
        assertEquals(400f, EffectTracks.at(layer, list, old, 48f)[0].p[1], 0f)
        // 0.7.0: ширина и высота - сразу на всех кадрах
        val se = MovePath.shapeEdit(anim, layer, list, 0, mapOf(1 to 900f, 2 to 600f), autoKey = false)
        assertNotNull(se)
        se!!
        assertTrue(se.rest.isEmpty())
        assertFalse(se.flattened)   // ключи ширины были одинаковые (снимок ромба) - анимации не было
        assertNull(se.anim.tracks[EffectTracks.id(layer, slot, 1)])
        assertNull(se.anim.tracks[EffectTracks.id(layer, slot, 2)])
        assertNotNull(se.anim.tracks[EffectTracks.id(layer, slot, 3)])   // ключи «Положения» на месте
        for (f in listOf(0, 12, 24, 36, 48, 60)) {
            val cur = EffectTracks.at(layer, se.effects, se.anim, f.toFloat())[0]
            assertEquals("кадр $f: ширина", 900f, cur.p[1], 0f)
            assertEquals("кадр $f: высота", 600f, cur.p[2], 0f)
            // объект (его опорная точка) - на точке УВЕЛИЧЕННОГО пути на своём положении
            near("кадр $f", offset(se.effects, se.anim, f), expected(cur.p, cur.p[3]))
        }
        // на 50 % объект на большом пути дальше, чем на исходном: размер реально пересчитан
        val big = offset(se.effects, se.anim, 24); val small = offset(list, anim, 24)
        assertTrue(Math.hypot(big.first.toDouble(), big.second.toDouble()) > Math.hypot(small.first.toDouble(), small.second.toDouble()) * 1.8)
        // пунктир (неподвижный) - той же фигуры на всех кадрах
        val g0 = MovePath.restGuide(EffectTracks.at(layer, se.effects, se.anim, 0f)[0].p)!!.first
        val g48 = MovePath.restGuide(EffectTracks.at(layer, se.effects, se.anim, 48f)[0].p)!!.first
        assertTrue(g0.contentEquals(g48))
    }

    @Test fun livePivotOnACustomPathFollowsTheScaledPathLayer() {
        // слой «Путь» увеличен ×2 вокруг центра; шарик привязан к нему (как attachToPath) и едет по своему пути
        val ball = LeafNode(layer, "ball", true, 1f, "norm", false, 0, 0, 100, 100)
        val pathNode = LeafNode(pathLayer, "path", true, 1f, "norm", false, 0, 0, 100, 100)
        val transforms = mapOf(pathLayer to LayerTransform(scaleX = 2f, scaleY = 2f), layer to LayerTransform())
        val path = PathLayerMath.Path(floatArrayOf(50f, 50f, 150f, 50f, 150f, 150f), false)
        val list = EffectTracks.assignSlots(listOf(fx(EffectMath.MOVE_PATH, 0 to MovePath.SHAPE_CUSTOM.toFloat(), 4 to 0f, 5 to 0f)))
        // мир слоя «Путь»: точка пути без трансформации -> холст (как pathWorld в VM)
        val pathWorld = Affine2D.translate(50f, 50f) * Affine2D.scale(2f, 2f) * Affine2D.translate(-50f, -50f)
        for (pos in listOf(20f, 50f, 100f)) {
            val l = list.map { it.copy(p = it.p.toMutableList().also { p -> p[3] = pos }) }
            val sh = FloatArray(3)
            assertTrue(MovePath.shiftAt(layer, l, path, Animation(), 0, 24, 0f, sh))
            val sc = SceneBuilder.buildTree(listOf(pathNode, ball), 1000, 1000, transforms, links = mapOf(layer to pathLayer),
                leafPivots = mapOf(layer to (50f to 50f)), pathShifts = mapOf(layer to sh.copyOf()))
            val q = sc.selectionQuads.getValue(layer)
            val pw = sc.parentWorlds.getValue(layer)
            val obj = drawn(q, 50f, 50f)
            // 0.7.0: прицел = сдвиг в осях увеличенного слоя «Путь» - ровно в центре нарисованного шарика
            val live = MovePath.withShift(LayerTransform(), pw, MovePath.scaledShift(sh.copyOf(), pathWorld))
            near("положение $pos: прицел", PivotMath.world(pw, live, 50f, 50f), obj)
            // и центр шарика - на увеличенном пути: начало пути (50, 50) + 2 · (C(s) - C(0))
            near("положение $pos: на пути", obj, (50f + 2f * sh[0]) to (50f + 2f * sh[1]))
            // до 0.7.0 прицел шёл по пути исходного размера и «прилипал» в стороне от объекта
            val old = PivotMath.world(pw, MovePath.withShift(LayerTransform(), pw, sh), 50f, 50f)
            assertTrue("положение $pos: старый прицел совпал", Math.hypot((old.first - obj.first).toDouble(), (old.second - obj.second).toDouble()) > 5.0)
        }
    }

    @Test fun pivotOverlayAndGuideFollowEveryEditWiring() {
        val vm = src("ui/MainViewModel.kt")
        val push = body(vm, "private fun pushScene()")
        assertTrue(push.contains("_sceneRev.value = _sceneRev.value + 1"))
        assertTrue(push.contains("movePathIndex(it) >= 0 } == true) refreshPathOverlay()"))
        val overlay = body(src("ui/MainScreen.kt"), "private fun PivotOverlay(vm: MainViewModel)")
        assertTrue(overlay.contains("vm.sceneRev.collectAsStateWithLifecycle()"))
        assertTrue(body(vm, "private fun liveTransform(").contains("MovePath.scaledShift(sh, w)"))
        val edit = body(vm, "private fun editEffectValues(")
        assertTrue(edit.contains("MovePath.shapeEdit(_animation.value, layer, list, idx, changes, auto)"))
        assertTrue(edit.contains("anim.copy(tracks = anim.tracks - shapeIds)"))
        // опорная точка по-прежнему не переносится сама (0.6.9)
        assertFalse(vm.contains("pivotToContent"))
    }

    // ---------------------------------------------------------------- 2. смена фигуры пути

    @Test fun shapeSwitchCircleToRectangleIsImmediateOnEveryFrame() {
        val (list, anim) = keyed()
        val slot = list[0].slot
        // до 0.7.0: ключ «Фигуры» только на текущем кадре - между ключами Прямоугольник -> Круг шёл через Овал, с 48 - Круг
        val old = anim.withKey(EffectTracks.id(layer, slot, 0), 0, LayerTransform(dx = 2f))
        assertEquals(0f, EffectTracks.at(layer, list, old, 48f)[0].p[0], 0f)
        // и даже так вариант теперь не интерполируется: держится до следующего ключа
        assertEquals(2f, EffectTracks.at(layer, list, old, 24f)[0].p[0], 0f)
        for (shape in listOf(2, 1, 4, 3, MovePath.SHAPE_CUSTOM, 0)) {
            val se = MovePath.shapeEdit(anim, layer, list, 0, mapOf(0 to shape.toFloat()), autoKey = true)!!   // и с автоключом
            assertNull(se.anim.tracks[EffectTracks.id(layer, slot, 0)])
            for (f in listOf(0, 10, 24, 47, 48, 90)) {
                val cur = EffectTracks.at(layer, se.effects, se.anim, f.toFloat())[0]
                assertEquals("фигура $shape, кадр $f", shape.toFloat(), cur.p[0], 0f)
                if (shape != MovePath.SHAPE_CUSTOM) near("фигура $shape, кадр $f: движение", offset(se.effects, se.anim, f), expected(cur.p, cur.p[3]))
            }
        }
        // прямоугольник после круга: на 25 % объект в углу прямоугольника, а не на дуге круга
        val rect = MovePath.shapeEdit(anim, layer, list, 0, mapOf(0 to 2f), false)!!
        val circle = offset(list, anim, 12); val r = offset(rect.effects, rect.anim, 12)
        assertTrue("прямоугольник совпал с кругом: $r", Math.hypot((r.first - circle.first).toDouble(), (r.second - circle.second).toDouble()) > 20.0)
    }

    @Test fun shapeGeometryCacheGivesTheNewShapeAtOnce() {
        val circle = MovePath.path(fx(EffectMath.MOVE_PATH, 0 to 0f).p)!!
        val rect = MovePath.path(fx(EffectMath.MOVE_PATH, 0 to 2f).p)!!
        val line = MovePath.path(fx(EffectMath.MOVE_PATH, 0 to 3f).p)!!
        assertFalse(circle.pts.contentEquals(rect.pts))
        assertFalse(line.closed)
        assertTrue(rect.closed)
        // снова круг - из кэша тот же круг (кэш различает фигуры)
        assertTrue(MovePath.path(fx(EffectMath.MOVE_PATH, 0 to 0f).p)!!.pts.contentEquals(circle.pts))
        assertNull(MovePath.path(fx(EffectMath.MOVE_PATH, 0 to MovePath.SHAPE_CUSTOM.toFloat()).p))
        // пунктир новой фигуры - другой
        assertFalse(MovePath.restGuide(fx(EffectMath.MOVE_PATH, 0 to 0f).p)!!.first.contentEquals(MovePath.restGuide(fx(EffectMath.MOVE_PATH, 0 to 2f).p)!!.first))
    }

    @Test fun builtInShapeReleasesTheOldCustomPathAttachment() {
        val att = mapOf(layer to PathFollow.Attach(pathLayer, false))
        val custom = EffectTracks.assignSlots(listOf(fx(EffectMath.MOVE_PATH, 0 to MovePath.SHAPE_CUSTOM.toFloat())))
        val rect = custom.map { it.copy(p = it.p.toMutableList().also { p -> p[0] = 2f }) }
        assertEquals(setOf(layer), MovePath.ownIds(att, mapOf(layer to custom)))
        assertEquals(setOf(layer), MovePath.ownIds(att, mapOf(layer to rect)))     // Прямоугольник: точка старого пути не ставит слой
        assertTrue(MovePath.customIds(att, mapOf(layer to rect), Animation(), 0).isEmpty())
        assertTrue(MovePath.ownIds(att, mapOf(layer to listOf(fx(EffectMath.SPIN)))).isEmpty())   // обычное прикрепление - как было
        assertTrue(MovePath.ownIds(emptyMap(), mapOf(layer to rect)).isEmpty())
        val vm = src("ui/MainViewModel.kt")
        assertTrue(body(vm, "private fun fxPathPlaces(").contains("MovePath.ownIds(options.attachments, com.vibetoon.domain.project.EffectScope.active(fxLayers, _frame.value, ::cellsOf))"))   // 0.7.4: и выключенные «глазиком»
        assertTrue(vm.contains("MovePath.ownIds(sceneOptions.attachments, com.vibetoon.domain.project.EffectScope.active(fxlAll, pf) { lid -> cellsExp[lid] }).let { ids -> if (ids.isEmpty()) pl else pl - ids }"))   // экспорт
        // пунктир встроенной фигуры важнее пунктира прежнего слоя «Путь»
        val ov = body(vm, "private fun refreshPathOverlay()")
        assertTrue(ov.contains("if (sel != null && fxGuide && fxLayers[sel] != null && pm?.id != sel) {"))
        assertFalse(ov.contains("if (p == null && sel != null && fxGuide"))
    }

    @Test fun movePathOptionParamsHoldBetweenKeys() {
        val tr = AnimationTrack(1, listOf(key(0, 0f), key(48, 2f)))
        assertEquals(0f, EffectTracks.held(tr, 0f)!!, 0f)
        assertEquals(0f, EffectTracks.held(tr, 47.5f)!!, 0f)
        assertEquals(2f, EffectTracks.held(tr, 48f)!!, 0f)
        assertEquals(0f, EffectTracks.held(tr, -3f)!!, 0f)
        // «Фигура» и «По касательной» - варианты, «Ширина» - нет
        val mask = EffectMath.optionMask(EffectMath.MOVE_PATH)
        assertTrue(mask and 1 != 0); assertTrue(mask and (1 shl 5) != 0); assertTrue(mask and (1 shl 1) == 0)
        assertEquals(0, EffectMath.optionMask(-12345))
        // у прочих эффектов варианты по-прежнему ключуются со всеми плавностями (Package35FxTest)
        val glow = EffectTracks.assignSlots(listOf(fx(EffectMath.INNER_GLOW)))
        val opt = EffectMath.def(EffectMath.INNER_GLOW)!!.params.indexOfFirst { it.options.isNotEmpty() }
        if (opt >= 0) {
            val gid = EffectTracks.id(layer, glow[0].slot, opt)
            val ga = Animation().withKey(gid, 0, LayerTransform(dx = 0f)).withKey(gid, 10, LayerTransform(dx = 2f))
            assertEquals(1f, EffectTracks.at(layer, glow, ga, 5f)[0].p[opt], 1e-3f)
        }
        // числовые параметры по-прежнему плавно между ключами
        val list = EffectTracks.assignSlots(listOf(fx(EffectMath.MOVE_PATH)))
        val a = Animation().withKey(EffectTracks.id(layer, list[0].slot, 1), 0, LayerTransform(dx = 100f))
            .withKey(EffectTracks.id(layer, list[0].slot, 1), 10, LayerTransform(dx = 200f))
        assertEquals(150f, EffectTracks.at(layer, list, a, 5f)[0].p[1], 1e-3f)
        // с автоключом ширина анимируется по-прежнему (правка - ключом), фигура - всегда на всех кадрах
        assertFalse(MovePath.shapeParam(1, autoKey = true)); assertTrue(MovePath.shapeParam(1, autoKey = false))
        assertTrue(MovePath.shapeParam(0, autoKey = true)); assertFalse(MovePath.shapeParam(3, autoKey = false)); assertFalse(MovePath.shapeParam(4, autoKey = false))
        assertNull(MovePath.shapeEdit(a, layer, list, 0, mapOf(3 to 10f), false))
        assertNull(MovePath.shapeEdit(a, layer, listOf(fx(EffectMath.SPIN)), 0, mapOf(0 to 10f), false))
        // настоящая анимация ширины, снятая правкой без автоключа, отмечается (сообщение, Undo вернёт)
        assertTrue(MovePath.shapeEdit(a, layer, list, 0, mapOf(1 to 300f), false)!!.flattened)
    }

    // ---------------------------------------------------------------- 3. скорость клипа: точный 1x

    private val child = 100_030
    private val cellLayer = 100_031
    private val symbol = 100_032
    private val audio = 100_033

    private fun baseTiming(): ClipRetime.Timing {
        val move = EffectTracks.assignSlots(listOf(fx(EffectMath.MOVE_PATH, 3 to 0f, 4 to 25f), fx(EffectMath.SPIN, 0 to 90f), fx(EffectMath.SWING, 0 to 1.5f)))
        return ClipRetime.Timing(
            Clip(10, 131),
            tracks = mapOf(layer to listOf(key(10), key(11), key(12), key(13), key(20), key(57), key(130)),
                EffectTracks.id(layer, move[0].slot, 4) to listOf(key(10, 25f), key(70, 50f)),
                EffectTracks.id(layer, move[0].slot, 3) to listOf(key(10, 0f), key(11, 3f), key(90, 60f)),
                child to listOf(key(20), key(21), key(99))),
            clips = mapOf(child to Clip(20, 100)),
            cells = mapOf(cellLayer to listOf(FrameCell(10, "a"), FrameCell(11, "b", 2), FrameCell(13, "c"), FrameCell(14, "d"))),
            timeKeys = mapOf(symbol to listOf(TimeKey(10, 0), TimeKey(11, 3), TimeKey(40, 12))),
            volKeys = mapOf(audio to listOf(VolKey(10, 1f), VolKey(11, 0.5f), VolKey(12, 0.2f))),
            fx = mapOf(layer to move))
    }

    /** Как VM: длина проекта - projectFrames от исходной, скорость - из базы, 1x - сама база. */
    private fun apply(org: ClipRetime.Origin, project: Int, target: Float): Pair<ClipRetime.Timing, Int> {
        val base = org.base
        val anchor = base.clip.start
        val len = ClipRetime.lengthAt(base.clip.length, target)
        val (dur, _) = ClipRetime.projectFrames(org, project, anchor, len, 0, 72_000)
        org.lastDur = dur
        val end = anchor + minOf(len, dur - anchor)
        val t = if (target == 1f) base.copy(clip = base.clip.copy(end = end))
            else ClipRetime.retime(base, anchor, 1f / target, target, dur - 1, dur, emptySet(), base.clip.copy(end = end, keySpeed = target, rateSpeed = target), 24)
        return t to dur
    }

    @Test fun anyChainOfSpeedsReturnsExactlyToTheOriginal1xIncludingProjectLength() {
        val base = baseTiming()
        val org = ClipRetime.Origin(base, 140)
        var cur = base; var project = 140
        val undo = ArrayList<Pair<ClipRetime.Timing, Int>>()
        // кнопки − / +, пресеты и ползунок: 0.1x-3x
        var sp = 1f
        val chain = ArrayList<Float>()
        chain += listOf(0.5f, 0.1f, 3f, 1.5f)
        repeat(5) { sp = ClipSpeed.nudge(if (it == 0) 1.5f else sp, up = false); chain += sp }
        chain += listOf(ClipSpeed.fromSlider(0.83f), 2f, 0.25f, ClipSpeed.fromSlider(0.12f), 1f)
        for (s in chain) {
            assertTrue("до $s: состояние из базы", org.matches(cur))
            undo += cur to project
            val (t, d) = apply(org, project, s)
            cur = t; project = d
            org.remember(cur)
            assertEquals("$s: ключи слоя", 7, cur.tracks.getValue(layer).size)
            assertEquals("$s: рисунки", 4, cur.cells.getValue(cellLayer).size)
            assertTrue("$s: проект вмещает плашку", cur.clip.end <= project)
            if (s < 1f) assertTrue("$s: замедление продлевает проект", project >= 10 + ClipRetime.lengthAt(121, s))
        }
        // 1x - в точности исходное время и исходная длина проекта (продление 0.1x снято)
        assertEquals(base, cur)
        assertEquals(140, project)
        // Undo по шагам - каждое прежнее состояние из той же базы, до самого начала
        for ((t, _) in undo.asReversed()) assertTrue(org.matches(t))
        assertEquals(base to 140, undo.first())
    }

    @Test fun projectLengthIsKeptWhenTheUserChangedItOrOtherLayersNeedIt() {
        val base = baseTiming()
        val org = ClipRetime.Origin(base, 140)
        assertEquals(140, org.lastDur)
        val (_, slow) = apply(org, 140, 0.1f)
        assertEquals(10 + 1210, slow)
        // длину проекта меняли вручную - 1x её не трогает
        assertEquals(1500 to true, ClipRetime.projectFrames(org, 1500, 10, 121, 0, 72_000))
        // не меняли - снова 140, но не короче нужного другим слоям
        assertEquals(140 to true, ClipRetime.projectFrames(org, slow, 10, 121, 0, 72_000))
        assertEquals(400 to true, ClipRetime.projectFrames(org, slow, 10, 121, 400, 72_000))
        // старые вызовы (без исходной длины) - как раньше: не короче текущей
        assertEquals(1220 to true, ClipRetime.projectFrames(ClipRetime.Origin(base), 1220, 10, 121, 0, 72_000))
        // предел проекта
        assertEquals(500 to false, ClipRetime.projectFrames(org, slow, 10, 1210, 0, 500))
    }

    @Test fun sliderSnapsTo1xAndPresetsAreExact() {
        val one = ClipSpeed.toSlider(1f)
        for (d in listOf(-0.012f, -0.006f, 0f, 0.006f, 0.012f)) assertEquals("ползунок $d", 1f, ClipSpeed.fromSlider(one + d), 0f)
        assertTrue(ClipSpeed.fromSlider(one + 0.1f) > 1.04f)
        assertTrue(ClipSpeed.fromSlider(one - 0.1f) < 0.96f)
        var prev = 0f
        for (i in 0..200) { val v = ClipSpeed.fromSlider(i / 200f); assertTrue(v >= prev); prev = v }
        // − / + из любого значения попадает ровно в 1x
        assertEquals(1f, ClipSpeed.nudge(0.95f, up = true), 0f)
        assertEquals(1f, ClipSpeed.nudge(1.05f, up = false), 0f)
        assertEquals(1f, ClipSpeed.nudge(0.97f, up = true), 0f)
        assertEquals(64, ClipRetime.PRODUCED_LIMIT)
    }

    @Test fun clipSpeedWiringRestoresTheProjectLength() {
        val vm = src("ui/MainViewModel.kt")
        val sp = body(vm, "fun setClipSpeed(speed: Float)")
        assertEquals(2, Regex("cr\\.projectFrames\\(org, st\\.durationFrames, ").findAll(sp).count())   // слой и видео/звук
        assertEquals(2, Regex("org\\.lastDur = dur").findAll(sp).count())
        assertTrue(sp.contains("ClipRetime.Origin(base, st.durationFrames)"))
        assertTrue(sp.contains("длина проекта снова \$dur кадров"))
        assertTrue(body(vm, "private fun speedKeep(ids: Set<Int>)").contains("lastKeyExcept(ids) + 1"))
        // 0.6.9 по-прежнему: база 1x, одно округление
        assertTrue(sp.contains("cr.lengthAt(base.clip.length, target)"))
        assertTrue(sp.contains("org.remember(speedTiming(id, subtree, boneIds))"))
        assertTrue(File("../tools/i18n/pairs2.py").readText().contains("длина проекта снова {} кадров|"))
    }

    @Test fun docsDescribeTheRelease() {
        fun doc(rel: String) = File("../$rel").readText()
        val log = doc("docs/CHANGELOG_RU.md")
        assertTrue(log.indexOf("## 0.7.0") in 0 until log.indexOf("## 0.6.9"))
        assertTrue(doc("docs/RELEASE_NOTES_RU.md").contains("(0.7.0)"))
        assertTrue(doc("docs/SPRINT_SETTINGS_RU.md").contains("#### 0.7.0"))
        assertTrue(doc("docs/testing/TESTING_GUIDE_RU.md").contains("## 121. 0.7.0"))
    }
}
