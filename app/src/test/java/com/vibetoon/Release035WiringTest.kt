package com.vibetoon

import com.vibetoon.domain.anim.PathLayerMath
import com.vibetoon.domain.vector.VecKind
import com.vibetoon.domain.vector.VectorShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.3.5: подключение кальки твиннинга в редакторе (сцена, трансформации, псевдонимы текстур, тонировка, касание,
 * окно кальки, урок, переводы) и исправления аудита производительности (путь слоя-пути без пересчёта на каждом кадре,
 * листья перехода сцены только при переходе, призраки без кэша эффектов, призраки кальки в Bind Pose).
 */
class Release035WiringTest {
    private fun root(): File = listOf(File("src/main/java/com/vibetoon"), File("app/src/main/java/com/vibetoon")).first { it.isDirectory }
    private fun app(): File = root().absoluteFile.parentFile.parentFile.parentFile.parentFile.parentFile
    private fun kt(path: String) = File(root(), path).readText()
    private val vm by lazy { kt("ui/MainViewModel.kt") }
    private fun body(src: String, head: String): String {
        val i = src.indexOf(head)
        assertTrue("нет $head", i >= 0)
        val open = src.indexOf('{', i)
        var depth = 0
        for (k in open until src.length) {
            if (src[k] == '{') depth++ else if (src[k] == '}') { depth--; if (depth == 0) return src.substring(i, k + 1) }
        }
        return src.substring(i)
    }

    @Test fun sceneBuildComputesTweenGhostsOncePerScene() {
        val raw = body(vm, "private fun buildEditorSceneRaw(")
        assertTrue(raw.indexOf("updateTweenGhosts()") in 0 until raw.indexOf("transformsNow()"))
        assertTrue(raw.contains("leafPivots = withTweenGhosts(pivotOverrides)") && raw.contains("crops = cropTable()"))
        assertTrue(body(vm, "private fun cropTable(").contains("withTweenGhosts("))
        assertTrue(raw.contains("tweenLinks()") && raw.contains("withTweenGhosts(options.depths)") && raw.contains("+ tweenPathPlaces(options)"))
        assertTrue(body(vm, "private fun tweenGhostTransform(").contains("if (src in tweenSilent) return lt.copy(opacity = 0f)"))
        assertTrue(body(vm, "private fun sceneRoots(").contains("withTweenRoots(this.roots)"))
        assertTrue(body(vm, "private fun transformsNow(").contains("tweenGhostTransform(id)?.let"))
        assertTrue(body(vm, "private fun fxNow(").contains("tweenGhostNodes"))
        assertTrue(body(vm, "private fun buildAliases(").contains("formKey(im, def, t.g.frame)"))
        // кэш сцен Play: псевдонимы призраков - этого кадра
        assertTrue(body(vm, "private fun pushScene(").contains("if (cached != null && _onion.value) updateTweenGhosts()"))
    }

    @Test fun ghostsEvaluateKeysAtGhostFrameWithoutLiveEdit() {
        val at = body(vm, "private fun transformAt(")
        assertTrue(at.contains("it.animFrame(f)") && at.contains("anim.evaluate(id, f, base[id])"))
        assertTrue(!at.contains("override["))   // живая правка текущего кадра призраки не двигает
        val now = body(vm, "private fun tweenGhostsNow(")
        assertTrue(now.contains("OnionSkin.activeNow(_onion.value, _playing.value, st)"))   // Play без кальки - без призраков
        assertTrue(body(vm, "private fun tweenTargets(").contains("m.cells.size > 1"))   // рисунки-кадры - обычная калька (0.3.6: в целях кальки)
        assertTrue(now.contains("OnionTween.limit("))  // бюджет узлов
        assertTrue(now.contains("OnionTween.same("))   // совпадающий со слоем призрак не рисуется
    }

    @Test fun refreshOnionDoesNotRebuildTwiceAfterSetFrame() {
        val r = body(vm, "private fun refreshOnion(")
        assertTrue(r.contains("tweenStampNow().sameAs(tweenStamp)"))
        val sf = body(vm, "fun setFrame(frame: Int)")
        assertTrue(sf.indexOf("pushScene()") < sf.indexOf("refreshOnion()"))
    }

    @Test fun tapOnGhostSelectsOwnerAndBindPoseKeepsGhosts() {
        assertTrue(vm.contains("val h = tweenGhostOwner(hit) ?: hit"))
        assertTrue(body(vm, "private fun transformsNow(").contains("it < GHOST_BASE && !com.vibetoon.domain.project.OnionTween.isGhostId(it)"))
    }

    @Test fun dialogTutorialAndTranslations() {
        val d = kt("ui/timeline/OnionSkinDialog.kt")
        for (s in listOf("s.copy(tween = it)", "s.copy(tweenByKeys = true)", "s.copy(tweenByKeys = false)", "s.copy(tweenGap = g)", "OnionTween.GAP_CHOICES", "app.showMotionPath = it; app.saveSprint68()"))
            assertTrue(d, d.contains(s))
        val tut = kt("ui/projects/TutorialsScreen.kt")
        assertTrue(tut.contains("TutorialStep(\"Калька для анимации по ключам\""))
        val table = kt("ui/i18n/I18nTable.kt")
        val en = File(app(), "src/main/res/values-en/strings.xml").readText()
        for (s in listOf("Onion skin for key animation", "Every N frames", "On neighboring keys", "Frames between ghosts:", "Motion path and key points", "Tweening (key animation)"))
            assertTrue(s, en.contains(s) || table.contains(s))
    }

    @Test fun nativeSkipsFxCacheForGhosts() {
        val cpp = File(app(), "src/main/cpp/render/Renderer.cpp").readText()
        assertTrue(cpp.contains("!fxcache::onionGhost(it.layerId)"))
        val h = File(app(), "src/main/cpp/render/FxCachePolicy.h").readText()
        assertTrue(h.contains("id >= 899000 && id < 1000000") && h.contains("id >= 99000 && id < 99768"))
        // диапазоны C++ совпадают с Kotlin
        assertEquals(899_000, com.vibetoon.domain.project.OnionTween.MEDIA_POOL)
        assertEquals(99_000, com.vibetoon.domain.project.OnionTween.PSD_POOL)
        assertEquals(768, com.vibetoon.domain.project.OnionTween.POOL_SIZE)
    }

    @Test fun pathLayerIsNotRetessellatedEveryFrame() {
        val shapes = listOf(VectorShape(VecKind.ELLIPSE, listOf(0f, 0f, 100f, 50f)))
        val a = PathLayerMath.pathOfCached(shapes)
        val b = PathLayerMath.pathOfCached(shapes)
        assertTrue("тот же список - тот же путь", a != null && a === b)
        val other = listOf(VectorShape(VecKind.ELLIPSE, listOf(0f, 0f, 100f, 50f)))
        assertTrue("новый список - новый путь", PathLayerMath.pathOfCached(other) !== a)
        assertEquals(a!!.length, PathLayerMath.pathOf(shapes)!!.length, 1e-3f)
        assertTrue(kt("domain/render/SceneOptions.kt").contains("PathLayerMath.pathOfCached(m.vectors)"))
    }

    @Test fun sceneLookLeavesOnlyDuringTransition() {
        val fx = body(vm, "private fun fxNow(")
        assertTrue(fx.contains("if (look.overlay > 0f) leafIdsForLook() else emptySet()"))
        assertTrue(body(vm, "private fun leafIdsForLook(").contains("if (k === ls) return v"))
    }
}
