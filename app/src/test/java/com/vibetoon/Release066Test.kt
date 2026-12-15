package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.AnimationTrack
import com.vibetoon.domain.anim.EchoRig
import com.vibetoon.domain.anim.Effect
import com.vibetoon.domain.anim.EffectMath
import com.vibetoon.domain.anim.EffectTracks
import com.vibetoon.domain.anim.FrameEcho
import com.vibetoon.domain.anim.Keyframe
import com.vibetoon.domain.anim.Mesh
import com.vibetoon.domain.model.GroupNode
import com.vibetoon.domain.model.LeafNode
import com.vibetoon.domain.model.Node
import com.vibetoon.domain.render.LayerTransform
import com.vibetoon.domain.render.SceneBuilder
import com.vibetoon.domain.render.SceneData
import com.vibetoon.domain.ui.FxTrajectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.6.6: касание текста по пути (по буквам, не по всей фигуре пути), надёжный старт «Нарисовать путь», пунктир
 * траектории эффекта на Play (настройка, по умолчанию включена), «Отголоски кадров» у группы на костях и сетке,
 * уроки по тексту на пути, шрифтам и эффектам.
 */
class Release066Test {
    private val main = File("src/main/java/com/vibetoon")
    private fun src(rel: String) = File(main, rel).readText()
    private val vm by lazy { src("ui/MainViewModel.kt") }
    private fun body(text: String, head: String): String {
        val i = text.indexOf(head)
        assertTrue("нет $head", i >= 0)
        val j = text.indexOf("\n    fun ", i + head.length).let { a -> val b = text.indexOf("\n    private fun ", i + head.length); listOf(a, b).filter { it > 0 }.minOrNull() ?: text.length }
        return text.substring(i, j)
    }

    private fun echo(n: Float = 1f, step: Float = 2f): Effect {
        val e = EffectMath.create(EffectMath.FRAME_ECHO)!!
        val p = e.p.toMutableList(); p[0] = n; p[1] = step; p[2] = 0.5f
        return EffectTracks.assignSlots(listOf(e.copy(p = p))).single()
    }

    private fun flagsOf(sc: SceneData, id: Int): Int {
        var i = 0
        while (i + 3 < sc.ops.size) { if (sc.ops[i] == SceneBuilder.OP_LAYER && sc.ops[i + 1] == id) return sc.ops[i + 3]; i += 4 }
        error("слоя $id нет в сцене")
    }

    // ---------------------------------------------------------------- 1. касание текста по пути

    @Test fun pathTextIsHitByLettersNotByTheWholePathQuad() {
        assertEquals(64, SceneBuilder.FLAG_HIT_NEAR)
        for (f in listOf(SceneBuilder.FLAG_HIT_BBOX, SceneBuilder.FLAG_GROUP_FX, SceneBuilder.FLAG_MASK_SRC))
            assertEquals(0, SceneBuilder.FLAG_HIT_NEAR and f)
        val text = LeafNode(100_001, "t", true, 1f, "norm", false, 0, 0, 100, 100)
        val plain = LeafNode(100_002, "p", true, 1f, "norm", false, 0, 0, 100, 100)
        val sc = SceneBuilder.buildTree(listOf(text, plain), 100, 100, bboxHitIds = setOf(100_001, 100_002), nearHitIds = setOf(100_001))
        // текст по пути - проверка альфы с допуском (не рамка), обычный текст - по рамке, как раньше
        assertEquals(SceneBuilder.FLAG_HIT_NEAR, flagsOf(sc, 100_001) and (SceneBuilder.FLAG_HIT_NEAR or SceneBuilder.FLAG_HIT_BBOX))
        assertEquals(SceneBuilder.FLAG_HIT_BBOX, flagsOf(sc, 100_002) and (SceneBuilder.FLAG_HIT_NEAR or SceneBuilder.FLAG_HIT_BBOX))
    }

    @Test fun nativeHitTestUsesTheNearPolicyAndViewModelMarksPathText() {
        val h = src("../../../cpp/render/HitPolicy.h")
        assertTrue("constexpr int kHitNear = 64;" in h)
        assertTrue("inline bool alphaNear(" in h && "kMaxSamples" in h && "kMaxRadius" in h)
        val r = src("../../../cpp/render/Renderer.cpp")
        assertTrue("#include \"render/HitPolicy.h\"" in r)
        assertTrue("if (it.flags & hitpolicy::kHitNear)" in r)
        assertTrue(File("src/test/cpp/HitPolicyTest.cpp").isFile)
        assertTrue(File("../.github/workflows/android-build.yml").readText().contains("app/src/test/cpp/HitPolicyTest.cpp"))
        assertTrue("nearHitIds = pathTextIds()" in vm)
        assertTrue("m.isText && m.fx.onPath" in body(vm, "private fun pathTextIds()"))
    }

    // ---------------------------------------------------------------- 2. «Нарисовать путь»

    @Test fun drawPathOwnsTheCanvasGesture() {
        assertTrue("fun pathDrawing(): Boolean = _pathDraw.value || _textPathDraw.value || _fxPathDraw.value" in vm)
        assertTrue("if (_fxPathDraw.value && !_boneMode.value) return pathDown(sx, sy)" in vm)
        // ручки рамки и опорная точка не перехватывают касание, тап не выбирает другой слой
        assertTrue("!pathDrawing()" in body(vm, "private fun pivotToolActive()"))
        assertTrue("!pathDrawing()" in body(vm, "private fun handlesActive()"))
        assertTrue("if (pathDrawing()) return" in body(vm, "fun onTap("))
        // перетаскивание и два пальца во время рисования пути не двигают и не трансформируют слой
        val screen = src("ui/MainScreen.kt")
        assertEquals(2, Regex("vm\\.hasSelection\\(\\) && !vm\\.pathDrawing\\(\\)").findAll(screen).count())
        // кнопка выключает остальные инструменты холста; случайный тап не выключает рисование; смена слоя - выключает
        val start = body(vm, "fun drawMovePath(")
        for (s in listOf("setPaintTool(null)", "setMeshMode(false)", "setWarpTool(false)", "setPerspTool(false)", "setLiquifyTool(false)")) assertTrue(s, s in start)
        assertTrue("if (pts == null || pts.size < 4) { refreshPathOverlay(); return }" in vm)
        assertTrue("if (_fxPathDraw.value && primary != fxPathTarget)" in vm)
    }

    // ---------------------------------------------------------------- 3. траектория на Play

    @Test fun effectTrajectoryOnPlayIsASettingOnByDefault() {
        assertTrue(FxTrajectory.DEFAULT)
        assertEquals("show_fx_paths_play", FxTrajectory.PREF)
        assertTrue(FxTrajectory.visible(playing = false, setting = false, boneMode = false))   // вне Play - всегда, как в 0.6.5
        assertTrue(FxTrajectory.visible(playing = true, setting = true, boneMode = false))
        assertFalse(FxTrajectory.visible(playing = true, setting = false, boneMode = false))
        assertFalse(FxTrajectory.visible(playing = false, setting = true, boneMode = true))
        val theme = src("ui/theme/AppTheme.kt")
        assertEquals(2, Regex("getBoolean\\(com\\.vibetoon\\.domain\\.ui\\.FxTrajectory\\.PREF, com\\.vibetoon\\.domain\\.ui\\.FxTrajectory\\.DEFAULT\\)").findAll(theme).count())
        assertTrue(".putBoolean(com.vibetoon.domain.ui.FxTrajectory.PREF, showFxPathsOnPlay)" in theme)
        val dlg = src("ui/shell/SettingsDialog.kt")
        assertTrue("\"Show Effect Paths on Play\" to \"Траектории эффектов при воспроизведении\"" in dlg)
        assertTrue("Switch(checked = st.showFxPathsOnPlay" in dlg)
        assertTrue(Regex("\"Show Effect Paths on Play\"").findAll(dlg).count() >= 5)   // название, вкладка, доступность, описание, переключатель
        val overlay = body(vm, "private fun refreshPathOverlay()")
        assertTrue("FxTrajectory.visible(_playing.value" in overlay)
        assertFalse("!_playing.value && fxLayers[sel] != null" in overlay)
        assertTrue(src("ui/i18n/I18nTable.kt").contains("\"Траектории эффектов при воспроизведении\" to R.string."))
    }

    // ---------------------------------------------------------------- 4. отголоски группы на костях и сетке

    private val group = 100_010
    private val leafId = 100_011
    private val bone = 200_000
    private val heads = mapOf(bone to (0f to 0f))
    private val tails = mapOf(bone to (10f to 0f))
    private val anim = Animation(tracks = mapOf(bone to AnimationTrack(bone, listOf(Keyframe.of(0, LayerTransform(dx = 0f)), Keyframe.of(8, LayerTransform(dx = 80f))))))
    private val roots = listOf(GroupNode(group, "g", true, 1f, "norm", listOf(LeafNode(leafId, "l", true, 1f, "norm", false, 0, 0, 10, 10)), 5f, 5f))
    private val moves: (Int) -> Boolean = { anim.tracks[it] != null }

    /** Сцена кадра 8 с копиями и водителями (как собирает редактор: копия - узел в позе своего кадра). */
    private fun scene(rig: EchoRig.Rig, copies: List<FrameEcho.Copy>, links: Map<Int, Int>, skins: Map<Int, Map<Int, Float>>, meshes: Map<Int, Pair<Mesh, FloatArray>>, roots: List<Node> = this.roots): SceneData {
        val all = copies + rig.drivers
        val tr = HashMap<Int, LayerTransform>()
        tr[bone] = anim.evaluate(bone, 8, null)
        for (c in all) tr[c.id] = anim.evaluate(c.src, c.frame, null)
        return SceneBuilder.buildTree(FrameEcho.insertCopies(roots, all), 100, 100, tr,
            links = EchoRig.merge(links, rig.links), bones = EchoRig.merge(heads, rig.heads), boneTails = EchoRig.merge(tails, rig.tails),
            skins = EchoRig.merge(skins, rig.skins), meshes = meshes, virtualNodes = rig.virtualNodes)
    }

    @Test fun echoOfAGroupFollowsTheBoneLinkOfItsFrame() {
        val copies = FrameEcho.copies(mapOf(group to listOf(echo())), anim, 8, roots = roots)
        val copyLeaf = copies.single { it.src == leafId }
        assertEquals(6, copyLeaf.frame)
        val links = mapOf(leafId to bone)
        val rig = EchoRig.build(copies, links, emptyMap(), heads, tails, emptySet(), moves)
        val vBone = rig.drivers.single()
        assertEquals(bone, vBone.src); assertEquals(6, vBone.frame); assertFalse(vBone.leaf); assertFalse(vBone.top)
        assertTrue(FrameEcho.isPoolId(vBone.id)); assertTrue(copies.none { it.id == vBone.id })
        assertEquals(vBone.id, rig.links[copyLeaf.id]); assertEquals(heads[bone], rig.heads[vBone.id]); assertEquals(tails[bone], rig.tails[vBone.id])
        val sc = scene(rig, copies, links, emptyMap(), emptyMap())
        assertEquals(80f, sc.selectionQuads.getValue(leafId)[0], 1e-3f)                                  // сам слой - кость кадра 8
        assertEquals(anim.evaluate(bone, 6, null).dx, sc.selectionQuads.getValue(copyLeaf.id)[0], 1e-3f)   // копия - кость кадра 6
        // без водителей (как до 0.6.6) копия не шла за костью вовсе
        val old = scene(EchoRig.EMPTY, copies, links, emptyMap(), emptyMap())
        assertEquals(0f, old.selectionQuads.getValue(copyLeaf.id)[0], 1e-3f)
    }

    @Test fun skinnedMeshInsideEchoedGroupDeformsWithTheBonePoseOfTheCopyFrame() {
        // слой 100×100: смещения сетки - в долях слоя и ограничены, 80 px = 0.8 слоя
        val big = listOf(GroupNode(group, "g", true, 1f, "norm", listOf(LeafNode(leafId, "l", true, 1f, "norm", false, 0, 0, 100, 100)), 50f, 50f))
        val copies = FrameEcho.copies(mapOf(group to listOf(echo())), anim, 8, roots = big)
        val copyLeaf = copies.single { it.src == leafId }
        val skins = mapOf(leafId to mapOf(bone to 1f))
        val rig = EchoRig.build(copies, emptyMap(), skins, heads, tails, emptySet(), moves)
        val vBone = rig.drivers.single().id
        assertEquals(mapOf(vBone to 1f), rig.skins[copyLeaf.id])
        val mesh = Mesh(floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f), intArrayOf(0, 1, 2, 0, 2, 3))
        val meshes = mapOf(leafId to (mesh to FloatArray(8)), copyLeaf.id to (mesh to FloatArray(8)))
        val sc = scene(rig, copies, emptyMap(), skins, meshes, big)
        fun dx(id: Int): Float {
            val i = sc.meshIds.indexOf(id)
            assertTrue("нет сетки $id", i >= 0)
            var off = 0
            for (j in 0 until i) off += sc.meshCounts[j * 2]
            return sc.meshVerts[off * 4 + 2] * 100f
        }
        assertEquals(80f, dx(leafId), 0.05f)
        assertEquals(anim.evaluate(bone, 6, null).dx, dx(copyLeaf.id), 0.05f)
    }

    @Test fun echoRigKeepsStillDriversRealRemapsTreeDriversAndIsBounded() {
        assertSame(EchoRig.EMPTY, EchoRig.build(emptyList(), mapOf(1 to 2), emptyMap(), heads, tails, emptySet(), moves))
        val copies = FrameEcho.copies(mapOf(group to listOf(echo(n = 3f))), anim, 8, roots = roots)
        assertSame(EchoRig.EMPTY, EchoRig.build(copies, emptyMap(), emptyMap(), heads, tails, emptySet(), moves))
        // неподвижная кость остаётся настоящей: привязка копии ведёт к ней, водителей нет
        val still = 200_005
        val r0 = EchoRig.build(copies, mapOf(leafId to still), emptyMap(), mapOf(still to (0f to 0f)), emptyMap(), emptySet(), moves)
        assertTrue(r0.drivers.isEmpty())
        for (c in copies.filter { it.src == leafId }) assertEquals(still, r0.links[c.id])
        // null-объект вне группы с ключами - виртуальный узел дерева; привязка группы-копии ведёт к нему
        val nul = 100_050
        val a2: (Int) -> Boolean = { it == nul }
        val r1 = EchoRig.build(copies, mapOf(group to nul), emptyMap(), emptyMap(), emptyMap(), emptySet(), a2)
        assertEquals(3, r1.drivers.size)   // по копии на каждый кадр отголоска
        for (d in r1.drivers) assertEquals(nul, r1.virtualNodes[d.id])
        for (c in copies.filter { it.top }) assertEquals(r1.drivers.single { it.frame == c.frame }.id, r1.links[c.id])
        assertEquals(r1.drivers.size, r1.drivers.map { it.id }.toSet().size)
        // предел: водителей нет, но скининг копии всё равно есть (к настоящим костям) - копия не «голая»
        val skins = mapOf(leafId to mapOf(bone to 1f))
        val r2 = EchoRig.build(copies, emptyMap(), skins, heads, tails, setOf(bone), moves, maxDrivers = 0)
        assertTrue(r2.drivers.isEmpty())
        for (c in copies.filter { it.src == leafId }) assertEquals(mapOf(bone to 1f), r2.skins[c.id])
        // независимый поворот переходит к копии кости
        val r3 = EchoRig.build(copies, emptyMap(), skins, heads, tails, setOf(bone), moves)
        assertEquals(r3.drivers.map { it.id }.toSet(), r3.independent)
        // стабильные id от кадра к кадру (кэш сеток и псевдонимы не пересоздаются)
        val next = FrameEcho.copies(mapOf(group to listOf(echo(n = 3f))), anim, 9, roots = roots)
        assertEquals(r3.drivers.map { it.id }, EchoRig.build(next, emptyMap(), skins, heads, tails, setOf(bone), moves).drivers.map { it.id })
    }

    @Test fun editorAndExportShareTheEchoRig() {
        assertTrue("com.vibetoon.domain.anim.EchoRig.build(list0, _links.value, effectiveSkins(), boneHeads(), boneTails(), independentBones(), ::echoMoves)" in vm)
        for (s in listOf("EchoRig.merge(tweenLinks(), rig.links)", "EchoRig.merge(tweenBones(boneHeads()), rig.heads)", "EchoRig.merge(tweenSkins(effectiveSkins()), rig.skins)",
                "EchoRig.merge(tweenBones(boneTails()), rig.tails)", "EchoRig.merge(tweenBoneSet(independentBones()), rig.independent)", "EchoRig.merge(it, rig.virtualNodes)"))
            assertTrue(s, s in vm)
        assertTrue("c.src in skinLayers && c.id !in echoRig.skins" in vm)
        // экспорт: те же водители
        assertTrue("com.vibetoon.domain.anim.FrameEcho.copies(fxf, anim, pf, roots = r)" in vm)
        assertTrue("com.vibetoon.domain.anim.EchoRig.build(echoBase, lnk, sk, bnd, btl, indep" in vm)
        for (s in listOf("EchoRig.merge(lnk, rigExp.links)", "EchoRig.merge(bnd, rigExp.heads)", "EchoRig.merge(indep, rigExp.independent)", "EchoRig.merge(btl, rigExp.tails)",
                "EchoRig.merge(sk, rigExp.skins)", "virtualNodes = rigExp.virtualNodes", "c.src in sk && c.id !in rigExp.skins"))
            assertTrue(s, s in vm)
        assertTrue(EchoRig.MAX_DRIVERS in 64..4096)
    }

    // ---------------------------------------------------------------- 5. уроки

    @Test fun tutorialsExplainTextOnPathFontsKeysAndLayerTypes() {
        val t = src("ui/projects/TutorialsScreen.kt")
        assertTrue("\"Текст по пути, шрифты и эффекты текста\"" in t)
        assertTrue("\"Эффекты: путь, отголоски и группы\"" in t)
        for (ui in listOf("«Раскладка текста»", "«По пути»", "«Текст по контуру»", "«Кисть пути»", "«Свой путь»", "«Положение на пути»", "«Скорость по пути»", "«Привязка»",
                "«По буквам»", "«По касательной»", "«◆ Добавить ключ»", "«Библиотека шрифтов»", "«Импорт шрифта (TTF, OTF)»", "«Нарисовать путь»", "«Отголоски кадров»",
                "«Траектории эффектов при воспроизведении»", "«Путь и время»", "Особенности типов слоёв"))
            assertTrue(ui, ui in t)
        // подписи в уроке совпадают с инспектором
        val insp = src("ui/inspector/InspectorPanel.kt")
        for (ui in listOf("Раскладка текста", "По пути", "Текст по контуру", "Кисть пути", "Положение на пути", "Скорость по пути", "Привязка", "По буквам", "По касательной",
                "◆ Добавить ключ", "Библиотека шрифтов", "Импорт шрифта (TTF, OTF)", "Нарисовать путь", "Отцепить от пути", "Отменить рисование"))
            assertTrue(ui, "\"$ui\"" in insp)
    }

    // ---------------------------------------------------------------- документы

    @Test fun docsDescribeTheRelease() {
        fun doc(rel: String) = File("../$rel").readText()
        val log = doc("docs/CHANGELOG_RU.md")
        assertTrue(log.indexOf("## 0.6.6") in 0 until log.indexOf("## 0.6.5"))
        assertTrue(doc("docs/RELEASE_NOTES_RU.md").contains("(0.6.6)"))
        assertTrue(doc("docs/SPRINT_SETTINGS_RU.md").contains("#### 0.6.6"))
        assertTrue(doc("docs/SPRINT_SETTINGS_RU.md").contains("show_fx_paths_play"))
        assertTrue(doc("docs/testing/TESTING_GUIDE_RU.md").contains("## 117. 0.6.6"))
        assertNotNull(log)
    }
}
