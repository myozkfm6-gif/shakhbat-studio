package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.Effect
import com.vibetoon.domain.anim.EffectMath
import com.vibetoon.domain.anim.EffectTracks
import com.vibetoon.domain.anim.FrameEcho
import com.vibetoon.domain.anim.MovePath
import com.vibetoon.domain.anim.PathFollow
import com.vibetoon.domain.anim.PathLayerMath
import com.vibetoon.domain.model.GroupNode
import com.vibetoon.domain.model.LeafNode
import com.vibetoon.domain.model.Node
import com.vibetoon.domain.project.MeshScope
import com.vibetoon.domain.render.TextureAliases
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.hypot

/**
 * 0.6.5: исправления после 0.6.4 - плавный Play у текста по пути, «пропавшая» сетка после объединения в группу,
 * «Отголоски кадров» у групп и слоёв PSD, пунктир фигуры и свой путь у «Движения по пути», нейтральный фон миниатюр
 * эффектов текста.
 */
class Release065Test {
    private val main = File("src/main/java/com/vibetoon")
    private fun src(rel: String) = File(main, rel).readText()
    private val eps = 1e-3f

    private fun fx(type: Int, vararg p: Pair<Int, Float>): Effect {
        val e = EffectMath.create(type)!!
        val list = e.p.toMutableList(); for ((i, v) in p) list[i] = v
        return EffectTracks.assignSlots(listOf(e.copy(p = list))).single()
    }

    private fun leaf(id: Int, x: Int = 0) = LeafNode(id, "l$id", true, 1f, "norm", false, x, 0, 10, 10)
    private fun ids(n: Node): List<Int> = listOf(n.id) + ((n as? GroupNode)?.children?.flatMap { ids(it) } ?: emptyList())

    // ---------------------------------------------------------------- Отголоски кадров: группы и PSD

    @Test fun frameEchoCopiesWholeGroupSubtreeFromPools() {
        val group = 100_010
        val roots = listOf(leaf(100_001), GroupNode(group, "g", true, 1f, "mul", listOf(leaf(100_011), leaf(100_012, 5)), 0f, 0f))
        val e = fx(EffectMath.FRAME_ECHO, 0 to 2f, 1 to 1f, 2 to 0.5f, 3 to 0f, 4 to 0.8f)
        val copies = FrameEcho.copies(mapOf(group to listOf(e)), Animation(), 5, roots = roots)
        assertEquals(2 * 3, copies.size)                                         // 2 копии × (группа + 2 листа)
        assertTrue(copies.all { FrameEcho.isPoolId(it.id) && FrameEcho.isAnyId(it.id) && !FrameEcho.isId(it.id) })
        assertTrue(copies.all { it.owner == group })
        assertEquals(copies.size, copies.map { it.id }.toSet().size)
        assertEquals(2, copies.count { it.top }); assertTrue(copies.filter { it.top }.all { it.src == group && !it.leaf })
        assertEquals(listOf(3, 4), copies.filter { it.top }.map { it.frame })    // дальние - первыми
        // тонировка - только у листов (у узла-группы проходов нет)
        assertTrue(copies.filter { !it.leaf }.all { it.tintRecord() == null })
        assertTrue(copies.filter { it.leaf }.all { it.tintRecord()!![0] == FrameEcho.TINT_MODE })

        val tree = FrameEcho.insertCopies(roots, copies)
        val top = tree.map { it.id }
        assertEquals(4, top.size)                                                // лист, 2 копии группы, группа
        assertEquals(group, top.last())
        val echo = tree.filter { FrameEcho.isPoolId(it.id) }.map { it as GroupNode }
        assertEquals(2, echo.size)
        assertTrue(echo.all { it.blend == "norm" && it.children.size == 2 })      // верхушка - обычный режим
        assertEquals(5, (echo[0].children[1] as LeafNode).x)                      // место листа - как у оригинала
        assertEquals(copies.map { it.id }.toSet(), echo.flatMap { ids(it) }.toSet())
        // источник - отдельное дерево: копии других отголосков внутрь не попадают
        assertEquals(tree.size, FrameEcho.insertCopies(roots, copies, roots).size)
        // одна и та же раздача id от кадра к кадру
        assertEquals(copies.map { it.id }, FrameEcho.copies(mapOf(group to listOf(e)), Animation(), 6, roots = roots).map { it.id })
    }

    @Test fun frameEchoWorksForPsdLayersAndKeepsPlainLayersAsBefore() {
        val psd = 7
        val roots = listOf<Node>(leaf(psd), leaf(100_001))
        val e = fx(EffectMath.FRAME_ECHO, 0 to 2f, 1 to 1f, 2 to 0.5f, 3 to 0f, 4 to 0f)
        val c = FrameEcho.copies(mapOf(psd to listOf(e), 100_001 to listOf(e)), Animation(), 5, roots = roots)
        val psdCopies = c.filter { it.owner == psd }
        assertEquals(2, psdCopies.size)
        assertTrue(psdCopies.all { it.id in FrameEcho.GROUP_PSD_BASE until FrameEcho.GROUP_PSD_BASE + FrameEcho.GROUP_PSD_SIZE })
        // обычный слой медиа - листья 0.6.4 (950 000 + ...)
        assertTrue(c.filter { it.owner == 100_001 }.all { FrameEcho.isId(it.id) && it.id in FrameEcho.id(100_001, 1)!!..FrameEcho.id(100_001, FrameEcho.MAX)!! })
        val tree = FrameEcho.insertCopies(roots, c)
        assertEquals(listOf(psdCopies[0].id, psdCopies[1].id, psd), tree.take(3).map { it.id })
        assertEquals(6, tree.size)
        // слоя нет в сцене (скрыт символом) - копий нет
        assertTrue(FrameEcho.copies(mapOf(100_099 to listOf(e)), Animation(), 5, roots = roots).isEmpty())
        // пулы не пересекаются с id слоёв, кальки твиннинга и копий 0.6.4
        assertTrue(FrameEcho.GROUP_PSD_BASE + FrameEcho.GROUP_PSD_SIZE <= 99_000)
        assertTrue(FrameEcho.GROUP_MEDIA_BASE + FrameEcho.GROUP_MEDIA_SIZE <= 899_000)
        assertTrue(FrameEcho.GROUP_MEDIA_BASE > 100_000 + FrameEcho.MAX_OWNER - 100_000)
        assertFalse(FrameEcho.isPoolId(100_001)); assertFalse(FrameEcho.isPoolId(FrameEcho.ID_BASE))
    }

    @Test fun frameEchoAliasesFollowTheSourceAlias() {
        val base = TextureAliases(intArrayOf(100_011), intArrayOf(555), intArrayOf(-1), floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f, 0f, 0f, 1f, 1f))
        val al = FrameEcho.aliases(base, listOf(800_001 to 100_011, 800_002 to 100_012))
        assertEquals(listOf(100_011, 800_001, 800_002), al.ids.toList())
        assertEquals(555, al.primary[1])                                          // псевдоним источника (символ, рисунок)
        assertEquals(0.1f, al.rects[8], eps)
        assertEquals(100_012, al.primary[2]); assertEquals(-1, al.fallback[2])
        assertSame(base, FrameEcho.aliases(base, emptyList()))
    }

    @Test fun viewModelWiresEchoesForGroupsOnCanvasAndExport() {
        val vm = src("ui/MainViewModel.kt")
        assertTrue("com.vibetoon.domain.anim.FrameEcho.copies(fxAt(_frame.value), _animation.value, _frame.value, roots = roots)" in vm)
        assertTrue("com.vibetoon.domain.anim.FrameEcho.insertCopies(rs, echoCopies, this.roots)" in vm)
        assertTrue("com.vibetoon.domain.anim.FrameEcho.copies(fxf, anim, pf, roots = r)" in vm)
        assertTrue("com.vibetoon.domain.anim.FrameEcho.insertCopies(r, echoExp)" in vm)
        assertTrue("com.vibetoon.domain.anim.FrameEcho.isAnyId(h)" in vm)          // копию не выбрать тапом
        assertTrue("!com.vibetoon.domain.anim.FrameEcho.isPoolId(it)" in vm)        // узлы копий - не кости в позе покоя
    }

    // ---------------------------------------------------------------- сетка в группе

    @Test fun meshedLayerInsideGroupIsFound() {
        val parent = mapOf(1 to 10, 2 to 10, 3 to 11, 11 to 10, 4 to -1)
        assertEquals(3, MeshScope.meshedInside(10, parent, setOf(3, 4), listOf(1, 2, 11, 3, 4)))   // вложено глубже
        assertEquals(2, MeshScope.meshedInside(10, parent, listOf(3, 2), listOf(1, 2, 11, 3)))     // по порядку
        assertNull(MeshScope.meshedInside(10, parent, setOf(4), listOf(1, 2, 3, 4)))
        assertNull(MeshScope.meshedInside(10, parent, emptySet(), listOf(1, 2)))
        assertNull(MeshScope.meshedInside(10, mapOf(10 to 10, 1 to 10), setOf(10), listOf(10)))    // сама группа не в счёт
        // цикл в данных не подвешивает
        assertNull(MeshScope.meshedInside(10, mapOf(1 to 2, 2 to 1), setOf(1), listOf(1)))
    }

    @Test fun meshPanelPointsToTheMeshedChildAfterGrouping() {
        val vm = src("ui/MainViewModel.kt")
        assertTrue("val meshInGroup: StateFlow<String?>" in vm)
        assertTrue("fun selectMeshChild()" in vm)
        assertTrue("com.vibetoon.domain.project.MeshScope.meshedInside(" in vm)
        assertTrue("val meshKeep = if (_meshMode.value)" in vm)
        val shell = src("ui/shell/EditorShell.kt")
        assertTrue("vm.meshInGroup.collectAsStateWithLifecycle()" in shell)
        assertTrue("onClick = vm::selectMeshChild" in shell)
        assertTrue("\"К слою с сеткой\"" in shell)
    }

    // ---------------------------------------------------------------- Движение по пути: пунктир и свой путь

    @Test fun moveAlongPathGuideStartsAtTheLayerAndCustomShapeHasNoOwnOffset() {
        val circle = fx(EffectMath.MOVE_PATH, 0 to 0f, 1 to 200f, 2 to 200f)
        val g = MovePath.guide(circle.p, 0f)!!
        assertTrue(g.second)                                                      // круг замкнут
        assertEquals(0f, hypot(g.first[0], g.first[1]), 0.5f)                     // фигура начинается на слое
        val far = (0 until g.first.size / 2).maxOf { hypot(g.first[it * 2], g.first[it * 2 + 1]) }
        assertEquals(200f, far, 3f)                                               // диаметр - «Ширина»
        // на 50 % слой напротив - пунктир сдвинут так, что слой остаётся на фигуре
        val half = MovePath.guide(circle.p, 50f)!!.first
        val near = (0 until half.size / 2).minOf { hypot(half[it * 2], half[it * 2 + 1]) }
        assertEquals(0f, near, 4f)
        val line = MovePath.guide(fx(EffectMath.MOVE_PATH, 0 to 3f, 1 to 300f).p, 0f)!!
        assertFalse(line.second)
        // свой путь: у фигуры нет геометрии, смещение даёт прикрепление к слою «Путь»
        val own = fx(EffectMath.MOVE_PATH, 0 to MovePath.SHAPE_CUSTOM.toFloat())
        assertTrue(MovePath.custom(own.p)); assertFalse(MovePath.custom(circle.p))
        assertNull(MovePath.path(own.p)); assertNull(MovePath.guide(own.p, 10f))
        assertFalse(MovePath.place(own.p, 10f, FloatArray(3)))
        assertEquals("Свой путь", EffectMath.MOVE_SHAPES[MovePath.SHAPE_CUSTOM])
        assertEquals(MovePath.SHAPE_CUSTOM.toFloat(), EffectMath.def(EffectMath.MOVE_PATH)!!.params[0].max, eps)
        val t0 = com.vibetoon.domain.render.LayerTransform(dx = 3f)
        assertSame(t0, EffectTracks.applyTransform(100_001, listOf(fx(EffectMath.MOVE_PATH, 0 to 5f, 3 to 40f)), Animation(), 0, 24, t0))
    }

    @Test fun customPathPlacesAddEffectPositionToTheAttachment() {
        val path = PathLayerMath.Path(floatArrayOf(0f, 0f, 100f, 0f), closed = false)
        val layer = 100_001; val pid = 100_002
        val places = mapOf(layer to floatArrayOf(0f, 0f, 0f))
        val attach = mapOf(layer to PathFollow.Attach(pid, false))
        val own = fx(EffectMath.MOVE_PATH, 0 to 5f, 3 to 25f, 4 to 0f, 5 to 0f)
        val out = MovePath.customPlaces(places, attach, mapOf(pid to path), mapOf(layer to listOf(own)), Animation(), 0, 24) { 0f }
        assertEquals(25f, out.getValue(layer)[0], 0.5f)
        // открытый путь - туда и обратно: 150 % = середина
        val back = MovePath.customPlaces(places, attach, mapOf(pid to path), mapOf(layer to listOf(fx(EffectMath.MOVE_PATH, 0 to 5f, 3 to 150f, 4 to 0f))), Animation(), 0, 24) { 0f }
        assertEquals(50f, back.getValue(layer)[0], 0.5f)
        // собственное положение прикрепления складывается с эффектом
        val sum = MovePath.customPlaces(places, attach, mapOf(pid to path), mapOf(layer to listOf(own)), Animation(), 0, 24) { 10f }
        assertEquals(35f, sum.getValue(layer)[0], 0.5f)
        // скорость - интеграл по времени: 24 %/с за секунду
        val run = MovePath.customPlaces(places, attach, mapOf(pid to path), mapOf(layer to listOf(fx(EffectMath.MOVE_PATH, 0 to 5f, 3 to 0f, 4 to 24f))), Animation(), 24, 24) { 0f }
        assertEquals(24f, run.getValue(layer)[0], 0.5f)
        // встроенная фигура или нет эффекта - точки без изменений (тот же объект)
        assertSame(places, MovePath.customPlaces(places, attach, mapOf(pid to path), mapOf(layer to listOf(fx(EffectMath.MOVE_PATH, 0 to 0f))), Animation(), 0, 24) { 0f })
        assertSame(places, MovePath.customPlaces(places, attach, mapOf(pid to path), emptyMap(), Animation(), 0, 24) { 0f })
        assertSame(places, MovePath.customPlaces(places, emptyMap(), mapOf(pid to path), mapOf(layer to listOf(own)), Animation(), 0, 24) { 0f })
    }

    @Test fun moveAlongPathToolsAreWiredInViewModelAndInspector() {
        val vm = src("ui/MainViewModel.kt")
        assertTrue(".let { fxPathPlaces(it, options, shifts) }" in vm)                     // холст
        // 0.6.7: экспорт - свой путь сдвигом от своего места (как на холсте)
        assertTrue("pathShifts = com.vibetoon.domain.anim.MovePath.customShifts(sceneOptions.attachments, sceneOptions.paths, fxf, anim, pf, st.fps)" in vm)
        for (f in listOf("fun drawMovePath(on: Boolean = true)", "fun chooseMovePath(pathId: Int)", "private fun movePathGuide(id: Int): PathOverlay?", "val fxPathDraw"))
            assertTrue(f, f in vm)
        assertTrue("movePathGuide(sel)?.let { g -> _pathOverlay.value = PathOverlay(g.pts, g.closed, draft, false); return }" in vm)   // пунктир
        val insp = src("ui/inspector/InspectorPanel.kt")
        assertTrue("if (e.type == com.vibetoon.domain.anim.EffectMath.MOVE_PATH) MovePathTools(vm, e, selectedId)" in insp)
        assertTrue("vm.drawMovePath(true)" in insp && "vm.chooseMovePath(pid)" in insp && "vm.detachFromPath(selectedId)" in insp)
        assertTrue("пунктир на холсте" in EffectMath.def(EffectMath.MOVE_PATH)!!.hint!!)
    }

    // ---------------------------------------------------------------- текст по пути: Play

    @Test fun animatedTextReusesBitmapsAndCachesGlyphOffsets() {
        val tr = src("data/TextRenderer.kt")
        assertTrue("fun <T> withBudget(maxSide: Float, pool: Boolean, block: () -> T): T" in tr)
        assertTrue("fun release(r: RenderedText)" in tr)
        assertTrue("if (bud?.pool == true) acquire(side[0], side[1])" in tr)
        assertTrue("val starts = if (plain) prefixWidths(paint, line, units) else null" in tr)
        assertFalse("measureText на каждый символ - квадратичная цена", "paint.measureText(line, 0, u.range.first) else before" in tr)
        assertTrue("const val PLAY_SIDE = 1024f" in tr && "const val POOL_MAX = 4" in tr)
        assertTrue("TextSizing.bitmap(totalW, totalH, MAX_SIDE)" in tr)            // прежний предел без бюджета
        val vm = src("ui/MainViewModel.kt")
        assertTrue("textRenderer.withBudget(if (reduced) TextRenderer.PLAY_SIDE else TextRenderer.MAX_SIDE, pool = animated)" in vm)
        assertTrue("textRenderer.release(r)" in vm)
        assertTrue("(if (playing) PLAY_TEXT_MARK else \"\")" in vm)               // после паузы - снова полное качество
    }

    // ---------------------------------------------------------------- миниатюры эффектов текста

    @Test fun textEffectThumbnailsUseNeutralBackground() {
        val insp = src("ui/inspector/InspectorPanel.kt")
        val start = insp.indexOf("private fun TextFxCard(")
        assertTrue(start >= 0)
        val card = insp.substring(start, insp.indexOf("\n}\n", start))
        assertFalse("0xFF2B2E4A" in card)
        assertFalse("primaryContainer" in card)
        assertTrue("background(MaterialTheme.colorScheme.surface, shape)" in card)
        assertTrue("if (active) TEXT_FX_ACCENT else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)" in card)
    }

    // ---------------------------------------------------------------- документы

    @Test fun docsDescribeTheRelease() {
        fun doc(rel: String) = File("../$rel").readText()
        val log = doc("docs/CHANGELOG_RU.md")
        assertTrue(log.indexOf("## 0.6.5") in 0 until log.indexOf("## 0.6.4"))
        assertTrue(doc("docs/RELEASE_NOTES_RU.md").contains("(0.6.5)"))
        assertTrue(doc("docs/SPRINT_SETTINGS_RU.md").contains("#### 0.6.5"))
        assertTrue(doc("docs/testing/TESTING_GUIDE_RU.md").contains("## 116. 0.6.5"))
    }
}
