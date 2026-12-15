package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.Effect
import com.vibetoon.domain.anim.EffectMath
import com.vibetoon.domain.anim.EffectTracks
import com.vibetoon.domain.anim.MovePath
import com.vibetoon.domain.anim.PathLayerMath
import com.vibetoon.domain.model.LeafNode
import com.vibetoon.domain.render.LayerTransform
import com.vibetoon.domain.render.SceneBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.6.8: «Движение по пути» как в motion-редакторах: путь - неподвижная кривая (пунктир не ездит и не крутится на
 * Play и при протяжке), по нему едет опорная точка (Pivot) слоя; «По касательной» - только поворот самого объекта.
 */
class Release068Test {

    private fun src(path: String) = File("src/main/java/com/vibetoon/$path").readText()

    private fun fx(type: Int, vararg p: Pair<Int, Float>): Effect {
        val e = EffectMath.create(type)!!
        val list = e.p.toMutableList(); for ((i, v) in p) list[i] = v
        return EffectTracks.assignSlots(listOf(e.copy(p = list))).single()
    }

    private val layer = 100_011
    /** Фигура (0 круг, 1 овал, 2 прямоугольник, 3 прямая, 4 дуга), «Скорость» 25 %/с, «По касательной». */
    private fun builtIn(shape: Int, tangent: Boolean) = listOf(fx(EffectMath.MOVE_PATH, 0 to shape.toFloat(), 1 to 400f, 2 to 260f, 3 to 0f, 4 to 25f, 5 to (if (tangent) 1f else 0f)))

    /** Расстояние от точки до ломаной [g] (x, y подряд). */
    private fun distTo(g: FloatArray, closed: Boolean, x: Float, y: Float): Float {
        var best = Float.MAX_VALUE
        val n = g.size / 2
        val segs = if (closed) n else n - 1
        for (k in 0 until segs) {
            val ax = g[k * 2]; val ay = g[k * 2 + 1]; val bx = g[(k + 1) % n * 2]; val by = g[(k + 1) % n * 2 + 1]
            val dx = bx - ax; val dy = by - ay
            val l2 = dx * dx + dy * dy
            val t = if (l2 <= 1e-9f) 0f else (((x - ax) * dx + (y - ay) * dy) / l2).coerceIn(0f, 1f)
            best = minOf(best, Math.hypot((ax + t * dx - x).toDouble(), (ay + t * dy - y).toDouble()).toFloat())
        }
        return best
    }

    // ---------------------------------------------------------------- 1. путь неподвижен, опорная точка - на нём

    @Test fun builtInGuideIsFixedAndPivotStaysOnItThroughPlay() {
        for (shape in 0..4) for (tangent in listOf(false, true)) {
            val list = builtIn(shape, tangent)
            // пунктир не зависит от кадра: одна и та же фигура от опорной точки в покое
            val (g, closed) = assertNotNullPair(MovePath.restGuide(list.single().p))
            assertEquals(0f, g[0], 1.5f); assertEquals(0f, g[1], 1.5f)
            for (f in 0..96 step 4) {
                val t = EffectTracks.applyTransform(layer, list, Animation(), f, 24, LayerTransform())
                // сдвиг опорной точки на кадре f лежит на неподвижной фигуре
                assertTrue("фигура $shape, касательная $tangent, кадр $f: ${t.dx}, ${t.dy}", distTo(g, closed, t.dx, t.dy) < 1.5f)
            }
        }
    }

    private fun assertNotNullPair(p: Pair<FloatArray, Boolean>?): Pair<FloatArray, Boolean> { assertNotNull(p); return p!! }

    @Test fun pivotFollowsTheCurveEvenWhenRotatingAroundAnOffCenterPivot() {
        // слой 100×100, опорная точка в углу (10, 10): поворот по касательной - вокруг неё, точка остаётся на пути
        val leaf = LeafNode(layer, "ball", true, 1f, "norm", false, 0, 0, 100, 100)
        val list = builtIn(0, tangent = true)
        val (g, closed) = assertNotNullPair(MovePath.restGuide(list.single().p))
        for (f in listOf(0, 7, 19, 30, 55, 80)) {
            val t = EffectTracks.applyTransform(layer, list, Animation(), f, 24, LayerTransform())
            val sc = SceneBuilder.buildTree(listOf(leaf), 1000, 1000, mapOf(layer to t), leafPivots = mapOf(layer to (10f to 10f)))
            val q = sc.selectionQuads.getValue(layer)
            val px = q[0] + 0.1f * (q[2] - q[0]) + 0.1f * (q[6] - q[0]) - 10f
            val py = q[1] + 0.1f * (q[3] - q[1]) + 0.1f * (q[7] - q[1]) - 10f
            assertTrue("кадр $f: опорная точка ($px, $py) вне пути", distTo(g, closed, px, py) < 1.5f)
        }
    }

    // ---------------------------------------------------------------- 2. «По касательной» - только поворот объекта

    @Test fun alongTangentOnlyRotatesTheObjectNeverTheTrajectory() {
        val t0 = LayerTransform(rotation = 0.3f)
        for (shape in 0..4) for (f in listOf(5, 12, 33, 60)) {
            val off = EffectTracks.applyTransform(layer, builtIn(shape, false), Animation(), f, 24, t0)
            val on = EffectTracks.applyTransform(layer, builtIn(shape, true), Animation(), f, 24, t0)
            // траектория одна и та же
            assertEquals(off.dx, on.dx, 1e-3f); assertEquals(off.dy, on.dy, 1e-3f)
            // выключено - собственный поворот слоя без изменений
            assertEquals(0.3f, off.rotation, 1e-6f)
        }
        // включено на круге: поворот = разница касательных (через четверть круга - 90°)
        val quarter = EffectTracks.applyTransform(layer, listOf(fx(EffectMath.MOVE_PATH, 0 to 0f, 3 to 25f, 4 to 0f, 5 to 1f)), Animation(), 0, 24, t0)
        assertEquals((Math.PI / 2).toFloat(), Math.abs(quarter.rotation - 0.3f), 0.08f)
    }

    @Test fun customPathTangentIsDecidedByTheEffectSwitchOnly() {
        val bent = PathLayerMath.Path(floatArrayOf(0f, 0f, 100f, 0f, 100f, 100f), false)
        fun custom(t: Float) = listOf(fx(EffectMath.MOVE_PATH, 0 to MovePath.SHAPE_CUSTOM.toFloat(), 3 to 75f, 4 to 0f, 5 to t))
        val off = FloatArray(3); val on = FloatArray(3)
        assertTrue(MovePath.shiftAt(layer, custom(0f), bent, Animation(), 0, 24, 0f, off))
        assertTrue(MovePath.shiftAt(layer, custom(1f), bent, Animation(), 0, 24, 0f, on))
        assertEquals(0f, off[2], 0f)                                  // выключено - без поворота
        assertEquals((Math.PI / 2).toFloat(), on[2], 1e-3f)           // включено - по касательной
        assertEquals(off[0], on[0], 1e-4f); assertEquals(off[1], on[1], 1e-4f)   // путь тот же
    }

    @Test fun customPathPivotRidesTheFixedCurveInSceneBuilder() {
        val leaf = LeafNode(layer, "ball", true, 1f, "norm", false, 0, 0, 100, 100)
        val path = PathLayerMath.Path(floatArrayOf(200f, 300f, 300f, 300f, 300f, 400f), false)
        val g = assertNotNullArr(MovePath.customGuide(path))
        for (pos in listOf(0f, 20f, 50f, 80f, 100f)) {
            val sh = FloatArray(3)
            assertTrue(MovePath.shiftAt(layer, listOf(fx(EffectMath.MOVE_PATH, 0 to MovePath.SHAPE_CUSTOM.toFloat(), 3 to pos, 4 to 0f, 5 to 1f)), path, Animation(), 0, 24, 0f, sh))
            val sc = SceneBuilder.buildTree(listOf(leaf), 1000, 1000, emptyMap(), leafPivots = mapOf(layer to (10f to 10f)), pathShifts = mapOf(layer to sh))
            val q = sc.selectionQuads.getValue(layer)
            val px = q[0] + 0.1f * (q[2] - q[0]) + 0.1f * (q[6] - q[0]) - 10f
            val py = q[1] + 0.1f * (q[3] - q[1]) + 0.1f * (q[7] - q[1]) - 10f
            assertTrue("положение $pos: ($px, $py)", distTo(g, false, px, py) < 1e-2f)
        }
    }

    private fun assertNotNullArr(a: FloatArray?): FloatArray { assertNotNull(a); return a!! }

    // ---------------------------------------------------------------- 4. проводка

    @Test fun guidesAreBuiltFromTheRestPivotNotTheCurrentPose() {
        val vm = src("ui/MainViewModel.kt")
        val guide = vm.substringAfter("private fun movePathGuide(id: Int): PathOverlay? {").substringBefore("\n    }\n")
        assertTrue(guide, "MovePath.restGuide(cur[i].p)" in guide && "restPivot(id)" in guide)
        assertFalse(guide, "selectionQuads" in guide || "movePercent" in guide)   // текущая поза и положение не участвуют
        val custom = vm.substringAfter("private fun customPathGuide(").substringBefore("\n    }\n")
        assertTrue(custom, "MovePath.customGuide(p)" in custom && "restPivot(id)" in custom)
        assertFalse(custom, "shiftAt" in custom)
        assertTrue("anchorStroke(pts, restPivot(id))" in vm)
        assertTrue("data class PathOverlay(" in vm)   // неподвижный пунктир не перерисовывает Compose
        assertTrue("PathLayerMath.pathOfCached(it.vectors) }   // 0.6.8" in vm)
        assertFalse("pivotToContent" in vm)   // 0.6.9: опорная точка сама не переносится
        assertTrue("treeAncestors(pathId).contains(id)" in vm)
        assertFalse("a.orient, sh)" in vm)
    }

    @Test fun newMessageIsTranslatedAndDocsDescribeTheRelease() {
        val msg = "Нельзя: слой «Путь» лежит внутри этой группы"
        assertTrue(File("../tools/i18n/pairs2.py").readText().contains("$msg|Not possible: the Path layer is inside this group"))
        assertTrue(File("../tools/i18n/pairs_zh.py").readText().contains("Not possible: the Path layer is inside this group|"))
        assertTrue(File("../tools/i18n/pairs_ja.py").readText().contains("Not possible: the Path layer is inside this group|"))
        fun doc(rel: String) = File("../$rel").readText()
        val log = doc("docs/CHANGELOG_RU.md")
        assertTrue(log.indexOf("## 0.6.8") in 0 until log.indexOf("## 0.6.7"))
        assertTrue(doc("docs/RELEASE_NOTES_RU.md").contains("(0.6.8)"))
        assertTrue(doc("docs/SPRINT_SETTINGS_RU.md").contains("#### 0.6.8"))
        assertTrue(doc("docs/testing/TESTING_GUIDE_RU.md").contains("## 119. 0.6.8"))
    }
}
