package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.AnimationTrack
import com.vibetoon.domain.anim.Keyframe
import com.vibetoon.domain.model.GroupNode
import com.vibetoon.domain.model.LeafNode
import com.vibetoon.domain.model.Node
import com.vibetoon.domain.project.Clip
import com.vibetoon.domain.project.MEDIA_ID_BASE
import com.vibetoon.domain.project.OnionSettings
import com.vibetoon.domain.project.OnionSkin
import com.vibetoon.domain.project.OnionTween
import com.vibetoon.domain.render.LayerTransform
import com.vibetoon.domain.settings.SettingsBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.3.5: калька (Onion Skin) для твиннинга - анимированный по ключам слой на кадрах t ± шаг или на соседних ключах.
 * Чистая часть: план призраков, ключи в кадрах проекта (плашка, скорость, цикл), бюджет узлов, id призраков,
 * копия поддерева и место вставки под стопкой обтравки, настройки (кодирование, старые строки, резервная копия).
 */
class Release035OnionTweenTest {
    private val on = OnionSettings(before = 2, after = 2, tween = true, tweenGap = 3)

    @Test fun framesModePlacesGhostsAtTPlusMinusGap() {
        val g = OnionTween.plan(10, listOf(0, 24), 0, 47, on)
        assertEquals(listOf(7, 4), g.filter { it.before }.map { it.frame })
        assertEquals(listOf(13, 16), g.filter { !it.before }.map { it.frame })
        // места: до - 0..3, после - 4..7 (как у кальки рисунков); ближайший ярче дальнего (затухание)
        assertEquals(listOf(0, 1, 4, 5), g.map { it.slot })
        val b = g.filter { it.before }
        assertTrue(b[0].alpha > b[1].alpha)
        // цвета до/после - из общих настроек: красный и зелёный по умолчанию
        assertTrue(b[0].r > 0.9f && b[0].g < 0.3f)
        assertTrue(g.last().g > 0.9f && g.last().r < 0.3f)
    }

    @Test fun framesModeClipsToProjectRange() {
        val g = OnionTween.plan(2, listOf(0, 10), 0, 9, on.copy(before = 4, after = 4))
        assertTrue(g.all { it.frame in 0..9 })
        assertTrue(g.none { it.frame == 2 })   // текущий кадр - не призрак
        assertEquals(listOf(5, 8), g.filter { !it.before }.map { it.frame })
    }

    @Test fun keysModeUsesNeighbouringKeys() {
        val s = on.copy(tweenByKeys = true)
        val g = OnionTween.plan(12, listOf(0, 6, 12, 20, 30, 40), 0, 47, s)
        assertEquals(listOf(6, 0), g.filter { it.before }.map { it.frame })
        assertEquals(listOf(20, 30), g.filter { !it.before }.map { it.frame })
        // на самом ключе он не повторяется, ключи вне видимого отрезка не берутся
        val h = OnionTween.plan(12, listOf(0, 6, 12, 20, 30, 40), 5, 25, s)
        assertEquals(listOf(6), h.filter { it.before }.map { it.frame })
        assertEquals(listOf(20), h.filter { !it.before }.map { it.frame })
    }

    @Test fun noGhostsWhenOffOrNotAnimated() {
        assertTrue(OnionTween.plan(10, listOf(0, 20), 0, 47, on.copy(tween = false)).isEmpty())
        assertTrue(OnionTween.plan(10, emptyList(), 0, 47, on).isEmpty())
        assertTrue(OnionTween.plan(10, listOf(0, 20), 0, 47, on.copy(before = 0, after = 0)).isEmpty())
        assertTrue(OnionTween.plan(10, listOf(0, 20), 5, 4, on).isEmpty())
    }

    @Test fun depthAndGapAreClamped() {
        val wild = on.copy(before = 99, after = -5, tweenGap = 999)
        val n = OnionSkin.normalized(wild)
        assertEquals(OnionSkin.MAX_DEPTH, n.before)
        assertEquals(0, n.after)
        assertEquals(OnionTween.MAX_GAP, n.tweenGap)
        assertEquals(OnionTween.MIN_GAP, OnionSkin.normalized(on.copy(tweenGap = 0)).tweenGap)
        val g = OnionTween.plan(100, listOf(0, 200), 0, 300, wild)
        assertTrue(g.size <= OnionSkin.SLOTS_PER_LAYER)
        assertTrue(g.all { it.slot in 0 until OnionSkin.SLOTS_PER_LAYER })
    }

    @Test fun keyFramesFollowClipSpeedAndLoop() {
        // без плашки - как есть, отсортированы и без повторов
        assertEquals(listOf(0, 5, 10), OnionTween.projectKeyFrames(listOf(10, 0, 5, 5), null, 100))
        // плашка 2x с кадра 10: ключи времени 10, 20, 30 видны на кадрах 10, 15, 20 (обратное Clip.animFrame)
        val fast = Clip(10, 40, speed = 2f)
        val kf = OnionTween.projectKeyFrames(listOf(10, 20, 30), fast, 100)
        assertEquals(listOf(10, 15, 20), kf)
        for (f in kf) assertTrue(listOf(10f, 20f, 30f).any { kotlin.math.abs(fast.animFrame(f) - it) < 1e-3f })
        // цикл: плашка [0, 10) с циклом повторяет ключи до конца проекта
        val loop = Clip(0, 10, loop = true)
        assertEquals(listOf(0, 4, 10, 14, 20, 24), OnionTween.projectKeyFrames(listOf(0, 4), loop, 30))
        // ключ до начала плашки - как есть
        assertEquals(listOf(2), OnionTween.projectKeyFrames(listOf(2), Clip(10, 20), 100))
        assertTrue(OnionTween.projectKeyFrames(List(5000) { it }, Clip(0, 10, loop = true), 100_000).size <= OnionTween.MAX_KEY_FRAMES)
    }

    @Test fun ghostEvaluationHonoursCurvesAndPhysics() {
        // ключи 0 -> 24 по x 0 -> 240: призрак на t+шаг стоит там, где слой будет по кривой ключа (Безье, физика),
        // а не по прямой
        val id = MEDIA_ID_BASE + 1
        fun anim(curve: List<Float>?) = Animation(tracks = mapOf(id to AnimationTrack(id, listOf(
            Keyframe(0, 0f, 0f, 1f, 1f, 0f, curve = curve), Keyframe(24, 240f, 0f, 1f, 1f, 0f)))))
        val ghosts = OnionTween.plan(9, listOf(0, 24), 0, 47, on.copy(tweenGap = 4))
        val next = ghosts.first { !it.before }
        assertEquals(13, next.frame)
        val viaLine = anim(null).evaluate(id, next.frame, null).dx
        assertEquals(130f, viaLine, 1e-3f)
        val easeIn = anim(listOf(0.42f, 0f, 1f, 1f)).evaluate(id, next.frame, null).dx
        assertTrue("Ease In отстаёт от прямой: $easeIn", easeIn < viaLine - 5f)
        val spring = anim(listOf(-1f, 3f, 1f, 2f, 0.3f)).evaluate(id, next.frame, null).dx
        assertNotEquals(viaLine, spring, 1f)
        // перелёт: значение кривой выше 100 % - призрак за конечной точкой
        val over = anim(listOf(0.34f, 1.56f, 0.64f, 1f)).evaluate(id, 20, null).dx
        assertTrue("перелёт: $over", over > 240f)
        // призраки до и после - разные позы
        val prev = ghosts.first { it.before }
        assertNotEquals(anim(null).evaluate(id, prev.frame, null).dx, viaLine, 1e-3f)
    }

    @Test fun nodeBudgetKeepsNearestGhosts() {
        val g = OnionTween.plan(50, listOf(0, 100), 0, 100, on.copy(before = 4, after = 4))
        assertEquals(8, g.size)
        assertEquals(g, OnionTween.limit(g, 1))
        val big = OnionTween.limit(g, 60)   // 0.3.6: блок из 60 узлов: 192 / 60 = 3 призрака
        assertEquals(3, big.size)
        assertTrue(big.map { it.index }.max() <= 1)
        assertEquals(2, OnionTween.limit(g, OnionTween.MAX_NODES).size)   // самая большая группа - два ближайших (до и после)
        assertEquals(setOf(true, false), OnionTween.limit(g, OnionTween.MAX_NODES).map { it.before }.toSet())
        assertTrue(OnionTween.limit(g, OnionTween.MAX_NODES + 1).isEmpty())
        assertTrue(OnionTween.limit(g, 0).isEmpty())
    }

    @Test fun ghostIdsAreDisjointAndInTheRightSpace() {
        val all = HashSet<Int>()
        for (slot in 0 until OnionSkin.SLOTS_PER_LAYER) for (i in 0 until OnionTween.MAX_NODES) for (m in listOf(true, false)) {
            val id = OnionTween.ghostId(slot, i, m)
            assertTrue(all.add(id))
            assertTrue(OnionTween.isGhostId(id))
            assertEquals("пространство координат сохраняется", m, id >= MEDIA_ID_BASE)
            assertTrue(id < 900_000)   // ниже GHOST_BASE (MainViewModel): не пересекается с призраками кальки рисунков
            assertTrue(id < com.vibetoon.domain.anim.WarpMath.ID_BASE)   // узел сцены (SceneHotPath.isNodeId)
        }
        assertFalse(OnionTween.isGhostId(MEDIA_ID_BASE))
        assertFalse(OnionTween.isGhostId(5))
        assertFalse(OnionTween.isGhostId(com.vibetoon.domain.project.BONE_ID_BASE))
    }

    private fun leaf(id: Int, clipped: Boolean = false) = LeafNode(id, "L$id", true, 1f, "mult", clipped, 0, 0, 10, 10)

    @Test fun copyAndSubtree() {
        val g = GroupNode(MEDIA_ID_BASE + 9, "G", true, 1f, "screen", listOf(leaf(MEDIA_ID_BASE + 1), leaf(MEDIA_ID_BASE + 2, clipped = true)), 5f, 5f)
        assertEquals(listOf(MEDIA_ID_BASE + 9, MEDIA_ID_BASE + 1, MEDIA_ID_BASE + 2), OnionTween.subtree(g))
        val c = OnionTween.copy(g) { it + 1000 } as GroupNode
        assertEquals(MEDIA_ID_BASE + 1009, c.id)
        assertEquals("norm", c.blend)
        assertEquals(listOf(MEDIA_ID_BASE + 1001, MEDIA_ID_BASE + 1002), c.children.map { it.id })
        assertTrue(c.children.all { (it as LeafNode).blend == "norm" && !it.clipped && it.name == "onion" })
        assertEquals(5f, c.pivotX, 0f)
        val huge = GroupNode(1, "H", true, 1f, "norm", List(OnionTween.MAX_NODES) { leaf(10 + it) }, 0f, 0f)
        assertEquals(null, OnionTween.subtree(huge))
    }

    @Test fun insertGoesUnderClippingStackInsideTheSameGroup() {
        val a = leaf(MEDIA_ID_BASE + 1); val b = leaf(MEDIA_ID_BASE + 2); val c = leaf(MEDIA_ID_BASE + 3, clipped = true)
        val grp = GroupNode(MEDIA_ID_BASE + 9, "G", true, 1f, "norm", listOf(a, b, c), 0f, 0f)
        val roots: List<Node> = listOf(leaf(7), grp)
        val ghost = leaf(OnionTween.ghostId(0, 0, true))
        // слой с обтравленным над ним: призрак встаёт ниже самого слоя (в той же группе)
        val r1 = OnionTween.insert(roots, b.id, listOf(ghost))
        val kids1 = (r1[1] as GroupNode).children.map { it.id }
        assertEquals(listOf(a.id, ghost.id, b.id, c.id), kids1)
        // выбран обтравленный слой: призрак - под основанием стопки, обтравка c по-прежнему b
        val r2 = OnionTween.insert(roots, c.id, listOf(ghost))
        assertEquals(listOf(a.id, ghost.id, b.id, c.id), (r2[1] as GroupNode).children.map { it.id })
        // корневой слой; без слоя в дереве - поверх всего; без призраков - то же дерево
        assertEquals(listOf(ghost.id, 7, grp.id), OnionTween.insert(roots, 7, listOf(ghost)).map { it.id })
        assertEquals(listOf(7, grp.id, ghost.id), OnionTween.insert(roots, 424242, listOf(ghost)).map { it.id })
        assertTrue(OnionTween.insert(roots, b.id, emptyList()) === roots)
        assertEquals(grp, OnionTween.find(roots, grp.id))
        assertEquals(b, OnionTween.find(roots, b.id))
    }

    @Test fun sameTransformDetectsIdenticalPoses() {
        val t = LayerTransform(10f, 20f, 1f, 1f, 0.5f, 1f)
        assertTrue(OnionTween.same(t, t.copy(dx = 10.01f)))
        assertFalse(OnionTween.same(t, t.copy(dx = 11f)))
        assertFalse(OnionTween.same(t, t.copy(rotation = 0.6f)))
        assertFalse(OnionTween.same(t, t.copy(opacity = 0.5f)))
    }

    @Test fun settingsEncodeDecodeOldStringsAndBackup() {
        val s = OnionSettings(before = 3, after = 1, tween = false, tweenByKeys = true, tweenGap = 8)
        val text = OnionSkin.encode(s)
        assertTrue(text.contains("tw=0") && text.contains("tk=1") && text.contains("tg=8"))
        assertEquals(s, OnionSkin.decode(text))
        val back = SettingsBackup.decode(SettingsBackup.encode(mapOf("onion_settings" to text)))!!
        assertEquals(s, OnionSkin.decode(back["onion_settings"] as String))
        // строки 0.3.4 и старше (без tw/tk/tg) читаются: калька твиннинга включена, шаг 3, «через N кадров»
        val old = OnionSkin.decode("v1;b=1;a=1;ba=35;aa=35;bc=FF3333;ac=33FF33;f=1;t=1;p=0;s=1;pl=1;ly=1")
        assertTrue(old.tween); assertFalse(old.tweenByKeys); assertEquals(OnionTween.DEFAULT_GAP, old.tweenGap)
        assertEquals(OnionTween.MAX_GAP, OnionSkin.decode("v1;tg=500").tweenGap)
        assertTrue(OnionTween.GAP_CHOICES.all { it in OnionTween.MIN_GAP..OnionTween.MAX_GAP })
    }
}
