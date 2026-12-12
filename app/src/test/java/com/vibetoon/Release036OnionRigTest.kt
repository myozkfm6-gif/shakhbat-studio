package com.vibetoon

import com.vibetoon.domain.model.GroupNode
import com.vibetoon.domain.model.LeafNode
import com.vibetoon.domain.project.MEDIA_ID_BASE
import com.vibetoon.domain.model.Node
import com.vibetoon.domain.project.OnionTween
import com.vibetoon.domain.render.LayerTransform
import com.vibetoon.domain.render.SceneBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.3.6: калька твиннинга в настоящем проекте - персонаж на костях. Причина «призраков нет»: слои двигают кости
 * (привязка к кости), ключи стоят на костях, а калька искала ключи только у выбранного слоя/группы, и копия шла за
 * костью ТЕКУЩЕГО кадра. Теперь призрак - блок: копия поддерева (с движущимся родителем), виртуальные копии костей и
 * других водителей в позе кадра призрака; у выбранной кости - все слои её скелета.
 */
class Release036OnionRigTest {
    private val B = com.vibetoon.domain.project.BONE_ID_BASE
    private fun leaf(id: Int, x: Int = 0) = LeafNode(id, "L$id", true, 1f, "norm", false, x, 0, 10, 10)
    private val head = leaf(MEDIA_ID_BASE + 1)
    private val arm = leaf(MEDIA_ID_BASE + 2, 20)
    private val bg = leaf(MEDIA_ID_BASE + 3)
    private val body = GroupNode(MEDIA_ID_BASE + 10, "Body", true, 1f, "norm", listOf(head, arm), 5f, 5f)
    private val roots: List<Node> = listOf(bg, body)
    /** Скелет: корень B+1 -> плечо B+2; голова привязана к корню, рука - к плечу. Ещё один скелет B+9 - чужой. */
    private val links = mapOf(B + 2 to B + 1, head.id to B + 1, arm.id to B + 2)
    private val bones = setOf(B + 1, B + 2, B + 9)

    @Test fun groupWithBoneDrivenChildrenFindsBoneKeys() {
        // выбрана группа без своих ключей: ключи - у костей, к которым привязаны её дети
        val u = OnionTween.unit(roots, setOf(body.id), links, emptyMap()) { it == B + 2 }
        assertNotNull(u)
        u!!
        assertEquals(body.id, u.anchor)
        assertEquals(listOf(body.id, head.id, arm.id), u.nodes)
        assertEquals(setOf(B + 1, B + 2), u.drivers.toSet())   // кости попадают в блок - их ключи дают кадры призраков
        assertEquals(listOf(body.id), u.tops)
    }

    @Test fun boneSelectionTargetsWholeSkeleton() {
        assertEquals(setOf(B + 1, B + 2), OnionTween.rigBones(B + 2, links, bones))
        assertEquals(setOf(B + 9), OnionTween.rigBones(B + 9, links, bones))
        assertTrue(OnionTween.rigBones(12345, links, bones).isEmpty())
        val driven = OnionTween.drivenBy(roots, setOf(B + 1, B + 2), links)
        assertEquals(setOf(head.id, arm.id), driven)
        // скининг тоже считается
        assertEquals(setOf(bg.id), OnionTween.drivenBy(roots, setOf(B + 9), links, mapOf(bg.id to listOf(B + 9))))
        // общая группа - якорь копии, фон не копируется
        val u = OnionTween.unit(roots, driven, links, emptyMap()) { false }!!
        assertEquals(body.id, u.anchor)
        assertTrue(bg.id !in u.nodes)
    }

    @Test fun targetsInDifferentRootsCopyPrunedForest() {
        val other = GroupNode(MEDIA_ID_BASE + 20, "Legs", true, 1f, "norm", listOf(leaf(MEDIA_ID_BASE + 21), leaf(MEDIA_ID_BASE + 22)), 0f, 0f)
        val rs: List<Node> = listOf(bg, body, other)
        val u = OnionTween.unit(rs, setOf(head.id, MEDIA_ID_BASE + 22), links, emptyMap()) { false }!!
        assertNull(u.anchor)
        assertEquals(listOf(body.id, other.id), u.tops)
        assertEquals(body.id, u.insertAt)   // под нижним из корней блока
        val copies = OnionTween.copyUnit(rs, u) { it + 1_000 }
        assertEquals(listOf(body.id + 1_000, other.id + 1_000), copies.map { it.id })
        assertEquals(listOf(head.id + 1_000), (copies[0] as GroupNode).children.map { it.id })     // рука не скопирована
        assertEquals(listOf(MEDIA_ID_BASE + 1_022), (copies[1] as GroupNode).children.map { it.id })
        val placed = OnionTween.insert(rs, u.insertAt, copies)
        assertEquals(listOf(bg.id, body.id + 1_000, other.id + 1_000, body.id, other.id), placed.map { it.id })
    }

    @Test fun movingParentGroupIsCopiedToo() {
        val u = OnionTween.unit(roots, setOf(arm.id), emptyMap(), emptyMap()) { it == body.id }!!
        assertEquals(body.id, u.anchor)   // родитель движется - копия начинается с него
        assertEquals(listOf(body.id, arm.id), u.nodes)
        assertEquals(setOf(arm.id), u.full)
        val still = OnionTween.unit(roots, setOf(arm.id), emptyMap(), emptyMap()) { false }!!
        assertEquals(arm.id, still.anchor)   // как в 0.3.5: копия прямо под слоем
        assertEquals(listOf(arm.id), still.nodes)
        assertNull(OnionTween.unit(roots, setOf(424242), links, emptyMap()) { true })
    }

    @Test fun closureIsCycleSafe() {
        val cyc = mapOf(1 to 2, 2 to 3, 3 to 1)
        assertEquals(setOf(2, 3, 1), OnionTween.closure(listOf(1), cyc))
        assertEquals(listOf(B + 1, B + 1).toSet(), OnionTween.closure(listOf(head.id), links))
    }

    /** Сцена: копия-призрак слоя привязана к копии кости - и двигается её позой, а не позой настоящей кости. */
    @Test fun ghostFollowsGhostBonePoseInScene() {
        val gLeaf = OnionTween.ghostId(0, 0, true)
        val gBone = OnionTween.ghostId(0, 1, true)
        val rs: List<Node> = listOf(leaf(gLeaf), head)
        val sc = SceneBuilder.buildTree(rs, 200, 200,
            transforms = mapOf(B + 1 to LayerTransform(dx = 5f), gBone to LayerTransform(dx = 40f)),
            links = mapOf(head.id to B + 1, gLeaf to gBone),
            bones = mapOf(B + 1 to (0f to 0f), gBone to (0f to 0f)))
        assertEquals(5f, sc.selectionQuads.getValue(head.id)[0], 1e-3f)
        assertEquals(40f, sc.selectionQuads.getValue(gLeaf)[0], 1e-3f)
    }

    /** Виртуальный узел: копия null-объекта вне дерева - водитель с опорной точкой исходного узла. */
    @Test fun virtualNodeDrivesGhostCopy() {
        val nul = leaf(MEDIA_ID_BASE + 5, 50)
        val gLeaf = OnionTween.ghostId(1, 0, true)
        val gNull = OnionTween.ghostId(1, 1, true)
        val rs: List<Node> = listOf(nul, leaf(gLeaf), head)
        val sc = SceneBuilder.buildTree(rs, 200, 200,
            transforms = mapOf(nul.id to LayerTransform(dx = 3f), gNull to LayerTransform(dx = 30f)),
            links = mapOf(head.id to nul.id, gLeaf to gNull),
            virtualNodes = mapOf(gNull to nul.id))
        assertEquals(3f, sc.selectionQuads.getValue(head.id)[0], 1e-3f)
        assertEquals(30f, sc.selectionQuads.getValue(gLeaf)[0], 1e-3f)
        // поворот (радианы) вокруг опорной точки исходного (центр 55,5): копия ведёт себя ровно как настоящий водитель
        val turn = Math.PI.toFloat()
        val rot = SceneBuilder.buildTree(rs, 200, 200, transforms = mapOf(gNull to LayerTransform(rotation = turn)),
            links = mapOf(gLeaf to gNull), virtualNodes = mapOf(gNull to nul.id))
        val real = SceneBuilder.buildTree(listOf(nul, head), 200, 200, transforms = mapOf(nul.id to LayerTransform(rotation = turn)),
            links = mapOf(head.id to nul.id))
        val g = rot.selectionQuads.getValue(gLeaf)
        val r = real.selectionQuads.getValue(head.id)
        for (i in g.indices) assertEquals(r[i], g[i], 1e-3f)
        // (0,0) повёрнута на 180° вокруг (55,5) -> (110,10), а не вокруг начала координат
        assertTrue(g.filterIndexed { i, _ -> i % 2 == 0 }.max() > 100f)
    }

    @Test fun poolsStayBelowGhostBaseAndMediaIds() {
        assertEquals(OnionTween.MEDIA_POOL + OnionTween.POOL_SIZE <= 900_000, true)
        assertEquals(OnionTween.PSD_POOL + OnionTween.POOL_SIZE <= MEDIA_ID_BASE, true)
        assertEquals(2, OnionTween.limit(OnionTween.plan(50, listOf(0, 100), 0, 100,
            com.vibetoon.domain.project.OnionSettings(before = 4, after = 4)), OnionTween.MAX_NODES).size)
    }

    @Test fun vmWiresRigAwareGhosts() {
        val root = listOf(File("src/main/java/com/vibetoon"), File("app/src/main/java/com/vibetoon")).first { it.isDirectory }
        val vm = File(root, "ui/MainViewModel.kt").readText()
        for (s in listOf("tweenBones(boneHeads())", "tweenBoneSet(independentBones())", "tweenMeshes(meshesNow())", "tweenBones(boneTails())",
                "tweenSkins(effectiveSkins())", "virtualNodes = tweenVirtualNodes()", "OnionTween.rigBones(sel, links, boneIds)",
                "OnionTween.copyUnit(rs, u)", "src in t.tops"))
            assertTrue(s, vm.contains(s))
    }
}
