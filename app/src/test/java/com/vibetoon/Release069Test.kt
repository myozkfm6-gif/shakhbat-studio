package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.ClipRetime
import com.vibetoon.domain.anim.ClipSpeed
import com.vibetoon.domain.anim.Effect
import com.vibetoon.domain.anim.EffectMath
import com.vibetoon.domain.anim.EffectTracks
import com.vibetoon.domain.anim.Keyframe
import com.vibetoon.domain.anim.MovePath
import com.vibetoon.domain.anim.PathLayerMath
import com.vibetoon.domain.model.GroupNode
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
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.6.9: опорная точка при «Движении по пути» остаётся своей и показывается там, где объект нарисован; скорость клипа
 * без потерь - возврат на 1x даёт исходную анимацию; кнопки «Клипа» без эмодзи.
 */
class Release069Test {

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
    private val group = 100_020

    /** Точка слоя 100×100 в его координатах (lx, ly) на холсте - по рамке сцены (как нарисовано). */
    private fun drawn(q: FloatArray, lx: Float, ly: Float): Pair<Float, Float> {
        val u = lx / 100f; val v = ly / 100f
        return (q[0] + u * (q[2] - q[0]) + v * (q[6] - q[0])) to (q[1] + u * (q[3] - q[1]) + v * (q[7] - q[1]))
    }

    private fun near(msg: String, a: Pair<Float, Float>, b: Pair<Float, Float>, eps: Float = 1e-2f) {
        assertTrue("$msg: $a vs $b", Math.hypot((a.first - b.first).toDouble(), (a.second - b.second).toDouble()) < eps)
    }

    // ---------------------------------------------------------------- 1. опорная точка на пути

    @Test fun livePivotIsWhereTheObjectIsDrawnOnACustomPathInATransformedGroup() {
        val leaf = LeafNode(layer, "ball", true, 1f, "norm", false, 0, 0, 100, 100)
        val roots = listOf(GroupNode(group, "g", true, 1f, "norm", listOf(leaf), 50f, 50f))
        val own = LayerTransform(dx = 10f, dy = -5f, rotation = 0.2f)
        val transforms = mapOf(group to LayerTransform(dx = 120f, dy = 40f, scaleX = 1.5f, scaleY = 1.5f, rotation = 0.5f), layer to own)
        val path = PathLayerMath.Path(floatArrayOf(0f, 0f, 150f, 0f, 150f, 120f), false)
        val list = EffectTracks.assignSlots(listOf(fx(EffectMath.MOVE_PATH, 0 to MovePath.SHAPE_CUSTOM.toFloat(), 4 to 0f, 5 to 1f)))
        for (pos in listOf(0f, 25f, 60f, 100f)) {
            val l = list.map { it.copy(p = it.p.toMutableList().also { p -> p[3] = pos }) }
            val sh = FloatArray(3)
            assertTrue(MovePath.shiftAt(layer, l, path, Animation(), 0, 24, 0f, sh))
            val sc = SceneBuilder.buildTree(roots, 1000, 1000, transforms, leafPivots = mapOf(layer to (30f to 40f)), pathShifts = mapOf(layer to sh))
            val q = sc.selectionQuads.getValue(layer)
            val pw = sc.parentWorlds.getValue(layer)
            val live = MovePath.withShift(own, pw, sh)
            // прицел - на опорной точке нарисованного объекта, а она - в точке пути: покой + C(s) - C(0)
            val wp = PivotMath.world(pw, live, 30f, 40f)
            near("положение $pos: прицел", wp, drawn(q, 30f, 40f))
            val rest = PivotMath.world(pw, own, 30f, 40f)
            near("положение $pos: точка пути", wp, (rest.first + sh[0]) to (rest.second + sh[1]))
            // палец в центре нарисованного шарика -> опорная точка ровно в центре шарика (а не со сдвигом пути)
            val finger = drawn(q, 50f, 50f)
            val lp = PivotMath.toLocal(pw, live, 30f, 40f, finger.first, finger.second)!!
            near("положение $pos: перенос пальцем", lp, 50f to 50f)
            if (pos > 0f) {
                // как было до 0.6.9 (поза без эффекта): точка уезжала на величину сдвига пути
                val old = PivotMath.toLocal(pw, own, 30f, 40f, finger.first, finger.second)!!
                assertTrue("положение $pos: старый расчёт совпал", Math.hypot((old.first - 50f).toDouble(), (old.second - 50f).toDouble()) > 5.0)
            }
        }
    }

    @Test fun livePivotFollowsBuiltInShapesWithAndWithoutTangent() {
        val leaf = LeafNode(layer, "ball", true, 1f, "norm", false, 0, 0, 100, 100)
        for (shape in 0..4) for (tangent in listOf(false, true)) {
            val list = EffectTracks.assignSlots(listOf(fx(EffectMath.MOVE_PATH, 0 to shape.toFloat(), 1 to 400f, 2 to 260f, 3 to 0f, 4 to 25f, 5 to (if (tangent) 1f else 0f))))
            val (g, closed) = MovePath.restGuide(list.single().p)!!
            for (f in listOf(0, 9, 31, 70)) {
                val t = EffectTracks.applyTransform(layer, list, Animation(), f, 24, LayerTransform())
                val sc = SceneBuilder.buildTree(listOf(leaf), 1000, 1000, mapOf(layer to t), leafPivots = mapOf(layer to (50f to 50f)))
                val pw = sc.parentWorlds.getValue(layer)
                val wp = PivotMath.world(pw, t, 50f, 50f)
                near("фигура $shape, кадр $f", wp, drawn(sc.selectionQuads.getValue(layer), 50f, 50f))
                // центр объекта (опорная точка) - на неподвижном пунктире, начатом в опорной точке в покое (50, 50)
                var best = Float.MAX_VALUE
                val n = g.size / 2
                for (k in 0 until (if (closed) n else n - 1)) {
                    val ax = 50f + g[k * 2]; val ay = 50f + g[k * 2 + 1]; val bx = 50f + g[(k + 1) % n * 2]; val by = 50f + g[(k + 1) % n * 2 + 1]
                    val dx = bx - ax; val dy = by - ay; val l2 = dx * dx + dy * dy
                    val u = if (l2 < 1e-9f) 0f else (((wp.first - ax) * dx + (wp.second - ay) * dy) / l2).coerceIn(0f, 1f)
                    best = minOf(best, Math.hypot((ax + u * dx - wp.first).toDouble(), (ay + u * dy - wp.second).toDouble()).toFloat())
                }
                assertTrue("фигура $shape, касательная $tangent, кадр $f: $best", best < 1.5f)
            }
        }
    }

    @Test fun pivotIsNeverMovedAutomaticallyAndTheCrosshairUsesTheDrawnPose() {
        val vm = src("ui/MainViewModel.kt")
        assertFalse(vm.contains("pivotToContent"))
        assertFalse(src("domain/anim/LayerFx.kt").contains("fun contentPivot("))
        assertTrue(body(vm, "fun pivotScreen(id: Int)").contains("livePivotWorld(id)"))
        assertTrue(body(vm, "fun pivotDown(sx: Float, sy: Float)").contains("livePivotWorld(id)"))
        assertTrue(body(vm, "fun layerHandleFrame()").contains("livePivotWorld(id)"))
        assertTrue(body(vm, "fun pivotMove(sx: Float, sy: Float)").contains("PivotMath.toLocal(pw, liveTransform(id, pw), px, py, x, y)"))
        assertTrue(body(vm, "private fun liveTransform(").contains("MovePath.withShift(t, pw, sh)"))
        // путь по-прежнему от опорной точки в покое (неподвижный пунктир 0.6.8)
        assertTrue(body(vm, "private fun restPivot(").contains("pivotWorld(id)?.let { return it }"))
    }

    // ---------------------------------------------------------------- 2. скорость клипа без потерь

    private val child = 100_030
    private val cellLayer = 100_031
    private val symbol = 100_032
    private val audio = 100_033

    private fun key(f: Int, v: Float = f.toFloat()) = Keyframe(f, v, 0f, 1f, 1f, 0f)

    private fun baseTiming(): Pair<ClipRetime.Timing, Int> {
        val move = EffectTracks.assignSlots(listOf(fx(EffectMath.MOVE_PATH, 3 to 0f, 4 to 25f), fx(EffectMath.SPIN, 0 to 90f)))
        val rateTid = EffectTracks.id(layer, move[0].slot, 4)
        val t = ClipRetime.Timing(
            Clip(10, 131),
            tracks = mapOf(layer to listOf(key(10), key(11), key(12), key(13), key(20), key(57), key(130)),
                rateTid to listOf(key(10, 25f), key(70, 50f))),
            clips = mapOf(child to Clip(20, 100)),
            cells = mapOf(cellLayer to listOf(FrameCell(10, "a"), FrameCell(11, "b", 2), FrameCell(13, "c"))),
            timeKeys = mapOf(symbol to listOf(TimeKey(10, 0), TimeKey(40, 12))),
            volKeys = mapOf(audio to listOf(VolKey(10, 1f), VolKey(11, 0.5f), VolKey(12, 0.2f))),
            fx = mapOf(layer to move))
        return t to rateTid
    }

    /** Как VM: скорость [target] из базы 1x (одно округление), 1x - сама база. */
    private fun at(base: ClipRetime.Timing, target: Float): ClipRetime.Timing {
        val anchor = base.clip.start
        val len = ClipRetime.lengthAt(base.clip.length, target)
        val (dur, _) = ClipSpeed.durationFor(anchor, len, 131, 72_000)
        val end = anchor + minOf(len, dur - anchor)
        return if (target == 1f) base.copy(clip = base.clip.copy(end = end))
            else ClipRetime.retime(base, anchor, 1f / target, target, dur - 1, dur, emptySet(), base.clip.copy(end = end, keySpeed = target, rateSpeed = target), 24)
    }

    @Test fun backTo1xRestoresTheOriginalTimingAfterAnySequence() {
        val (base, rateTid) = baseTiming()
        val org = ClipRetime.Origin(base)
        var cur = base
        for (sp in listOf(1.5f, 3f, 0.1f, 0.55f, 0.6f, 2f, 0.25f, 1f)) {
            assertTrue("состояние до $sp - из этой базы", org.matches(cur))
            cur = at(org.base, sp)
            org.remember(cur)
            // ни один ключ, рисунок или ключ громкости не теряется
            assertEquals(7, cur.tracks.getValue(layer).size)
            assertEquals(3, cur.cells.getValue(cellLayer).size)
            assertEquals(3, cur.volKeys.getValue(audio).size)
            assertEquals(sp, cur.clip.keySpeed.takeIf { sp != 1f } ?: sp, 1e-6f)
        }
        // 1x - в точности исходное: плашка, ключи, рисунки, ключи времени, громкость, плашки потомков, скорости эффектов
        assertEquals(base, cur)
        assertEquals(121, cur.clip.length)
        assertEquals(base.tracks.getValue(rateTid), cur.tracks.getValue(rateTid))
    }

    @Test fun oldRelativeRetimingDriftedAndTheNewOneDoesNot() {
        // до 0.6.9: каждая смена - от текущей длины: 121 -> 1.5x 81 -> 3x 41 -> 1x 123 (или короче после упора/округлений)
        var len = 121; var k = 1f
        for (sp in listOf(1.5f, 3f, 1f)) { len = ClipSpeed.length(len, ClipSpeed.factors(k, 1f, sp).length); k = sp }
        assertTrue("старый расчёт вдруг точен: $len", len != 121)
        // 0.6.9: из базы 1x
        assertEquals(81, ClipRetime.lengthAt(121, 1.5f))
        assertEquals(40, ClipRetime.lengthAt(121, 3f))
        assertEquals(1210, ClipRetime.lengthAt(121, 0.1f))
        assertEquals(121, ClipRetime.lengthAt(121, 1f))
    }

    @Test fun effectSpeedsScaleWithTheClipSoThePathMotionStaysInSync() {
        val (base, rateTid) = baseTiming()
        val x2 = at(base, 2f)
        val move = x2.fx.getValue(layer)
        assertEquals(50f, move[0].p[4], 1e-4f)                // «Скорость» пути: 25 -> 50 %/с
        assertEquals(base.fx.getValue(layer)[0].p[1], move[0].p[1], 0f)   // ширина фигуры - без изменений
        assertEquals(180f, move[1].p[0], 1e-4f)               // Spin: 90 -> 180 °/с
        assertEquals(listOf(50f, 100f), x2.tracks.getValue(rateTid).map { it.dx })   // ключи скорости - тоже
        assertEquals(listOf(10, 40), x2.tracks.getValue(rateTid).map { it.frame })  // и сжаты по времени
        assertEquals(2f, x2.clip.rateSpeed, 0f)
        // обычные ключи - только время, значения те же
        assertEquals(base.tracks.getValue(layer).map { it.dx }, x2.tracks.getValue(layer).map { it.dx })
        assertEquals(setOf(rateTid, EffectTracks.id(layer, base.fx.getValue(layer)[1].slot, 0)), ClipRetime.rateTracks(base.fx))
        // интеграл скорости за плашку тот же: на 2x путь проходится за половину кадров
        fun travelled(t: ClipRetime.Timing, frames: Int): Double {
            val a = Animation(tracks = t.tracks.mapValues { (id, k) -> com.vibetoon.domain.anim.AnimationTrack(id, k) })
            val e = t.fx.getValue(layer)[0]
            return EffectTracks.movePercent(layer, e, e, a, frames, 24).toDouble()
        }
        // с первого кадра плашки (10) слой в той же точке пути, дальше - вдвое быстрее (поправка «Положения»)
        assertEquals(travelled(base, 10), travelled(x2, 10), 1e-3)
        assertEquals(travelled(base, 130), travelled(x2, 70), 0.5)
        assertEquals(travelled(base, 70), travelled(x2, 40), 0.5)
    }

    @Test fun originRemembersProducedStatesForUndoAndKeepsTheBase() {
        val (base, _) = baseTiming()
        val org = ClipRetime.Origin(base)
        val x2 = at(base, 2f)
        assertFalse(org.matches(x2))
        org.remember(x2)
        assertTrue(org.matches(x2)); assertTrue(org.matches(base))
        // правка на другой скорости - уже не из этой базы
        val edited = x2.copy(tracks = x2.tracks + (layer to listOf(key(10), key(15))))
        assertFalse(org.matches(edited))
        for (i in 0 until ClipRetime.PRODUCED_LIMIT * 2) org.remember(at(base, 0.1f + i * 0.05f))
        assertTrue(org.size <= ClipRetime.PRODUCED_LIMIT)
        assertTrue(org.matches(base))   // база не вытесняется
    }

    @Test fun clipSpeedWiringUsesTheOriginAndPersistsEffectRates() {
        val vm = src("ui/MainViewModel.kt")
        val sp = body(vm, "fun setClipSpeed(speed: Float)")
        assertTrue(sp.contains("speedOrigins[id]?.takeIf { it.base.clip.start == anchor && it.matches(cur) }"))
        assertTrue(sp.contains("cr.lengthAt(base.clip.length, target)"))
        assertTrue(sp.contains("org.remember(speedTiming(id, subtree, boneIds))"))
        assertTrue(sp.contains("1f / clip.rateSpeed"))
        assertTrue(sp.contains("fxLayers = fx"))
        assertEquals(2, Regex("speedOrigins\\.clear\\(\\)").findAll(vm).count())   // открытие и закрытие проекта
        val json = src("domain/project/ProjectJson.kt")
        assertTrue(json.contains("it[\"rspeed\"] = c.rateSpeed.toDouble()"))
        assertTrue(json.contains("o.dbl(\"rspeed\", 1.0)"))
    }

    // ---------------------------------------------------------------- 3. кнопки «Клипа» без эмодзи

    @Test fun clipTabButtonsUseVectorIconsInsteadOfEmoji() {
        val insp = src("ui/inspector/InspectorPanel.kt")
        val tab = body(insp, "private fun ClipTab(") + body(insp, "private fun ClipSpeedControl(")
        assertFalse(tab.contains("⏪"))
        assertTrue(tab.contains("IconText(Icons.Default.FastRewind, \"Реверс\", 14.sp)"))
        assertTrue(tab.contains("IconText(Icons.Default.AcUnit, \"Стоп-кадр\", 14.sp)"))
        assertTrue(tab.contains("IconText(Icons.Default.Repeat, \"Цикл\", 14.sp)"))
        assertFalse(tab.contains("Text(\"−\", fontSize = 18.sp)") || tab.contains("Text(\"+\", fontSize = 18.sp)"))
        // ни одного символа из блоков эмодзи и пиктограмм
        val emoji = tab.codePoints().toArray().filter { it in 0x2300..0x23FF || it in 0x2600..0x27BF || it in 0x2B00..0x2BFF || it >= 0x1F000 }
        assertTrue("эмодзи: ${emoji.joinToString { Integer.toHexString(it) }}", emoji.isEmpty())
        assertTrue(File("../tools/i18n/pairs2.py").readText().contains("Реверс|"))
    }

    @Test fun docsDescribeTheRelease() {
        fun doc(rel: String) = File("../$rel").readText()
        val log = doc("docs/CHANGELOG_RU.md")
        assertTrue(log.indexOf("## 0.6.9") in 0 until log.indexOf("## 0.6.8"))
        assertTrue(doc("docs/RELEASE_NOTES_RU.md").contains("(0.6.9)"))
        assertTrue(doc("docs/SPRINT_SETTINGS_RU.md").contains("#### 0.6.9"))
        assertTrue(doc("docs/testing/TESTING_GUIDE_RU.md").contains("## 120. 0.6.9"))
    }
}
