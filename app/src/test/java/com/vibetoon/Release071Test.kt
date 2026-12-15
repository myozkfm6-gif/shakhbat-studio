package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.AnimationTrack
import com.vibetoon.domain.anim.Effect
import com.vibetoon.domain.anim.EffectMath
import com.vibetoon.domain.anim.EffectTracks
import com.vibetoon.domain.anim.Keyframe
import com.vibetoon.domain.anim.Mesh
import com.vibetoon.domain.anim.MeshMath
import com.vibetoon.domain.anim.MeshTrackCache
import com.vibetoon.domain.anim.TimeQuant
import com.vibetoon.domain.render.LayerTransform
import com.vibetoon.domain.render.SceneSectionTracker
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.7.1: финальный аудит - разделы сцены без повторной отправки в native при тех же данных, «Квантование времени»
 * для сетки, пинов и Turbulent (холст и экспорт), матрица совместимости эффектов с ключами/кривыми/квантованием и
 * целостность уроков (переводы RU/EN/zh/ja, цели подсказок, новые шаги).
 */
class Release071Test {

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

    private fun key(f: Int, v: Float) = Keyframe(f, v, 0f, 1f, 1f, 0f)

    // ---------------------------------------------------------------- 1. разделы сцены: те же данные - без JNI

    @Test fun sameContentInNewArraysIsNotResentForDeformAndEffectSections() {
        val t = SceneSectionTracker()
        val ids = intArrayOf(5, 9); val counts = intArrayOf(1, 2); val data = FloatArray(30) { it * 0.5f }
        assertTrue(t.changed(SceneSectionTracker.FX, ids, counts, data))
        // следующий кадр собрал новые массивы с теми же числами (статичный Blur/Glow) - не отправляется
        assertFalse(t.changed(SceneSectionTracker.FX, ids.copyOf(), counts.copyOf(), data.copyOf()))
        assertEquals(1L, t.contentHits)
        // изменилось одно число - отправляется
        val moved = data.copyOf().also { it[17] += 0.25f }
        assertTrue(t.changed(SceneSectionTracker.FX, ids.copyOf(), counts.copyOf(), moved))
        // те же правила для сеток, Warp, перспективы, Turbulent, форм и обрезки
        for (slot in listOf(SceneSectionTracker.MESHES, SceneSectionTracker.WARPS, SceneSectionTracker.PERSP, SceneSectionTracker.TURB,
                SceneSectionTracker.ALIASES, SceneSectionTracker.CROPS)) {
            assertTrue(t.changed(slot, intArrayOf(1), FloatArray(8) { 1f }))
            assertFalse("слот $slot", t.changed(slot, intArrayOf(1), FloatArray(8) { 1f }))
        }
    }

    @Test fun sceneSectionStaysByReferenceAndEmptiesStillClearNative() {
        val t = SceneSectionTracker()
        val ops = intArrayOf(0, 1, 0, 0); val params = FloatArray(8)
        assertTrue(t.changed(SceneSectionTracker.SCENE, ops, params))
        // раздел сцены двигает часы LRU текстур в native - новый массив отправляется, как раньше
        assertTrue(t.changed(SceneSectionTracker.SCENE, ops.copyOf(), params.copyOf()))
        assertFalse(SceneSectionTracker.SCENE in SceneSectionTracker.CONTENT_SLOTS)
        assertFalse(SceneSectionTracker.CANVAS in SceneSectionTracker.CONTENT_SLOTS)
        // кадр без сеток после кадра с сеткой: пустой раздел уходит в native (сетка не «залипает»)
        assertTrue(t.changed(SceneSectionTracker.MESHES, intArrayOf(3), intArrayOf(4, 2), FloatArray(16), IntArray(6)))
        assertTrue(t.changed(SceneSectionTracker.MESHES, IntArray(0), IntArray(0), FloatArray(0), IntArray(0)))
        // побитовое сравнение: -0f и 0f - разные данные, NaN равен себе
        assertTrue(t.changed(SceneSectionTracker.TURB, intArrayOf(1), floatArrayOf(0f)))
        assertTrue(t.changed(SceneSectionTracker.TURB, intArrayOf(1), floatArrayOf(-0f)))
        assertTrue(t.changed(SceneSectionTracker.TURB, intArrayOf(1), floatArrayOf(Float.NaN)))
        assertFalse(t.changed(SceneSectionTracker.TURB, intArrayOf(1), floatArrayOf(Float.NaN)))
        // новый контекст GL - всё заново
        t.reset()
        assertTrue(t.changed(SceneSectionTracker.TURB, intArrayOf(1), floatArrayOf(Float.NaN)))
    }

    @Test fun glSurfaceStillRoutesEverySectionThroughTheTracker() {
        val gl = src("render/VtGLSurfaceView.kt")
        val apply = body(gl, "private fun applyScene(")
        for (slot in listOf("SCENE", "WARPS", "MESHES", "PERSP", "TURB", "FX", "ALIASES", "CROPS", "CANVAS"))
            assertTrue(slot, apply.contains("SceneSectionTracker.$slot"))
        assertTrue(gl.contains("sections.reset()"))
    }

    @Test fun staticEffectRecordsDoNotDependOnTimeSoTheFxCacheLivesThroughPlay() {
        for (d in EffectMath.DEFS) {
            if (EffectMath.isTransform(d.type)) continue
            val e = EffectMath.create(d.type)!!
            val a = EffectMath.records(listOf(e), 0.5f).single()
            val b = EffectMath.records(listOf(e), 7.25f).single()
            assertTrue("${d.subtitle}: конечные числа", a.all { it.isFinite() })
            if (!EffectMath.usesTime(d.type)) assertArrayEquals("${d.subtitle}: запись без времени", a, b, 0f)
        }
        // эффекты пути и времени считаются на CPU и проходов шейдера не дают
        for (t in listOf(EffectMath.MOVE_PATH, EffectMath.FRAME_ECHO, EffectMath.TIME_QUANT, EffectMath.SPIN, EffectMath.SWING, EffectMath.STRETCH_AXIS))
            assertTrue(EffectMath.records(listOf(EffectMath.create(t)!!), 1f).isEmpty())
    }

    // ---------------------------------------------------------------- 2. «Квантование времени» и сетка

    @Test fun deformFrameFollowsQuantizedFrameExceptWhileEditing() {
        val q = mapOf(10 to 6)
        assertEquals(6, TimeQuant.deformFrame(10, 9, q))
        assertEquals(9, TimeQuant.deformFrame(10, 9, q, editing = true))   // правка сетки - на текущем кадре
        assertEquals(9, TimeQuant.deformFrame(11, 9, q))                   // слой без квантования
        assertEquals(9, TimeQuant.deformFrame(10, 9, emptyMap()))
    }

    @Test fun meshVerticesAndPinsStepTogetherWithTheLayerUnderTimeQuantization() {
        val layer = 40
        val child = 41
        val m = Mesh(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f), intArrayOf(0, 1, 2))
        val vid = MeshMath.vertexId(layer, 1)
        val tq = EffectMath.create(EffectMath.TIME_QUANT)!!.let { e -> e.copy(p = e.p.toMutableList().also { it[0] = 6f }) }   // 6 обновлений/с при 24 fps
        val anim = Animation(tracks = mapOf(vid to AnimationTrack(vid, listOf(key(0, 0f), key(24, 0.24f)))))
        val frames = TimeQuant.frames(mapOf(layer to listOf(tq)), anim, 10, 24) { if (it == layer) listOf(child) else emptyList() }
        assertEquals(8, frames[layer])
        assertEquals("вложенные слои шагают так же", 8, frames[child])
        val f = TimeQuant.deformFrame(layer, 10, frames)
        val stepped = MeshMath.offsets(layer, m, f, emptyMap(), anim, true)
        assertEquals(0.08f, stepped[2], 1e-5f)
        assertNotEquals(MeshMath.offsets(layer, m, 10, emptyMap(), anim, true)[2], stepped[2], 1e-6f)
        // кэш дорожек сеток даёт то же, что прямой расчёт на ступенчатом кадре
        assertArrayEquals(stepped, MeshMath.offsets(layer, m, f, emptyMap(), anim, true, MeshTrackCache()), 0f)
        // внутри шага сетка не меняется (кадры 8..11 - одно положение): ARAP-память пинов не пересчитывает
        for (fr in 8..11) assertEquals(8, TimeQuant.deformFrame(layer, fr, TimeQuant.frames(mapOf(layer to listOf(tq)), anim, fr, 24) { emptyList() }))
    }

    @Test fun canvasAndExportUseTheSteppedFrameForMeshPinsAndTurbulent() {
        val vm = src("ui/MainViewModel.kt")
        val meshes = body(vm, "private fun meshesNow()")
        assertTrue(meshes.contains("quantFrames(f)") && meshes.contains("TimeQuant.deformFrame(id, f, tq, meshEditing(id))"))
        val turb = body(vm, "private fun turbNow()")
        assertTrue(turb.contains("quantFrames(_frame.value)") && turb.contains("TimeQuant.deformFrame("))
        assertTrue(body(vm, "private fun meshEditing(").contains("_meshMode.value"))
        // экспорт: вершины и пины - на ступенчатом кадре, Turbulent - тоже
        assertTrue(vm.contains("val mf = com.vibetoon.domain.anim.TimeQuant.deformFrame(lid, pf, tqExp)"))
        assertTrue(vm.contains("PuppetMath.offsets(lid, ps.size, mf, baseCopy, anim, true)"))
        assertTrue(vm.contains("TimeQuant.deformFrame(id, pf, tqExp).let { tf -> TurbMath.params(TurbMath.at(id, t, tf, anim), tf) }"))
    }

    // ---------------------------------------------------------------- 3. матрица: эффекты x ключи / кривые / шаги

    @Test fun everyEffectParameterAnimatesFiniteWithKeysCurvesAndQuantizedFrames() {
        val layer = 77
        for (d in EffectMath.DEFS) {
            val e = EffectMath.create(d.type)!!.copy(slot = 0)
            val tracks = HashMap<Int, AnimationTrack>()
            for (i in d.params.indices) {
                if (i >= EffectTracks.PARAMS) continue
                val id = EffectTracks.id(layer, 0, i)
                val p = d.params[i]
                // ключи на краях диапазона и кривая плавности (bezier) на сегменте
                tracks[id] = AnimationTrack(id, listOf(key(0, p.min).copy(curve = listOf(0.42f, 0f, 0.58f, 1f)), key(20, p.max)))
            }
            val anim = Animation(tracks = tracks)
            for (fr in listOf(0f, 5f, 10f, 19f, 20f, 31f)) {
                val cur = EffectTracks.at(layer, listOf(e), anim, fr).single()
                for ((i, p) in d.params.withIndex()) {
                    val v = cur.p[i]
                    assertTrue("${d.subtitle} p$i @$fr = $v", v.isFinite() && v >= p.min - 1e-3f && v <= p.max + 1e-3f)
                }
                if (!EffectMath.isTransform(d.type)) assertTrue(EffectMath.records(listOf(cur), fr / 24f).single().all { it.isFinite() })
            }
            // ступенчатый кадр квантования даёт ровно значения этого кадра
            val q = TimeQuant.frame(10, 24, 8f, 0f)
            assertEquals(9, q)
            assertEquals(EffectTracks.at(layer, listOf(e), anim, q.toFloat()).single().p, EffectTracks.at(layer, listOf(e), anim, TimeQuant.deformFrame(layer, 10, mapOf(layer to q)).toFloat()).single().p)
        }
    }

    @Test fun pathTransformStaysFiniteForEveryShapeWithKeysAndPivotUntouched() {
        val layer = 12
        val base = LayerTransform(dx = 30f, dy = -20f, rotation = 15f)
        for (shape in 0..4) {
            val e = EffectMath.create(EffectMath.MOVE_PATH)!!.let { x -> x.copy(slot = 0, p = x.p.toMutableList().also { it[0] = shape.toFloat() }) }
            val pid = EffectTracks.id(layer, 0, 3)
            val anim = Animation(tracks = mapOf(pid to AnimationTrack(pid, listOf(key(0, 0f), key(48, 100f)))))
            for (fr in 0..48 step 6) {
                val t = EffectTracks.applyTransform(layer, listOf(e), anim, fr, 24, base)
                assertTrue("фигура $shape кадр $fr", t.dx.isFinite() && t.dy.isFinite() && t.rotation.isFinite())
                // эффект двигает и поворачивает слой, но не трогает масштаб и прозрачность (опорная точка - своя у слоя)
                assertEquals(base.scaleX, t.scaleX, 0f); assertEquals(base.scaleY, t.scaleY, 0f); assertEquals(base.opacity, t.opacity, 0f)
            }
        }
    }

    // ---------------------------------------------------------------- 4. уроки: переводы, цели, новые шаги

    private fun dict(file: String, variable: String): Map<String, String> {
        val t = File("../tools/i18n/$file").readText()
        val a = t.indexOf("\"\"\"", t.indexOf("$variable = ")) + 3
        val b = t.indexOf("\n\"\"\"", a)
        val out = LinkedHashMap<String, String>()
        for (l in t.substring(a, b).split('\n')) { val i = l.indexOf('|'); if (i > 0) out.putIfAbsent(l.substring(0, i), l.substring(i + 1)) }
        return out
    }

    private fun tutorialLiterals(): Set<String> {
        val s = src("ui/projects/TutorialsScreen.kt").let { it.substring(it.indexOf("val TUTORIALS")) }
        val str = "\"((?:[^\"\\\\]|\\\\.)*)\""
        val out = LinkedHashSet<String>()
        for (r in listOf(Regex("TutorialStep\\(\\s*$str,\\s*$str"), Regex("UiButton\\([^,]+,\\s*$str,\\s*$str"), Regex("Tutorial\\(\\s*$str,\\s*$str")))
            r.findAll(s).forEach { out += it.groupValues[1]; out += it.groupValues[2] }
        Regex("tip = $str").findAll(s).forEach { out += it.groupValues[1] }
        return out
    }

    @Test fun everyTutorialStringHasRussianEnglishChineseAndJapanese() {
        val ruAll = LinkedHashMap<String, String>().apply { putAll(dict("pairs2.py", "PAIRS2")); putAll(dict("pairs.py", "PAIRS")) }
        val zh = dict("pairs_zh.py", "ZH"); val zhRu = dict("pairs_zh.py", "ZH_BY_RU")
        val ja = dict("pairs_ja.py", "JA"); val jaRu = dict("pairs_ja.py", "JA_BY_RU")
        val lits = tutorialLiterals()
        assertTrue("строк уроков: ${lits.size}", lits.size > 700)
        val cyr = Regex("[А-Яа-яЁё]")
        val noEn = lits.filter { cyr.containsMatchIn(it) && it !in ruAll }
        assertTrue("нет английского: $noEn", noEn.isEmpty())
        val noZh = lits.filter { it in ruAll && ruAll[it] !in zh && it !in zhRu }
        val noJa = lits.filter { it in ruAll && ruAll[it] !in ja && it !in jaRu }
        assertTrue("нет китайского: $noZh", noZh.isEmpty())
        assertTrue("нет японского: $noJa", noJa.isEmpty())
    }

    @Test fun tutorialsDescribeTheFinalPathPivotQuantizationAndClipSpeedLogic() {
        val t = src("ui/projects/TutorialsScreen.kt")
        val fx = t.substring(t.indexOf("\"Эффекты: путь, отголоски и группы\""), t.indexOf("\"Как работают Кости и Bind Pose\""))
        for (s in listOf("\"Размер фигуры и опорная точка\"", "Опорная точка слоя не сдвигается", "«Фигура» и «По касательной» одни на всех кадрах",
                "«Поворот фигуры, °»", "«Скругление углов»", "«Автодобавление ключей»", "только поворачивает слой вдоль линии",
                "\"Квантование времени\"", "вершины и пины сетки и Turbulent", "\"Контур, повтор и несколько эффектов\"", "после костей и сетки"))
            assertTrue("урок эффектов: $s", fx.contains(s))
        assertTrue(t.contains("опорную точку не двигают: она остаётся привязанной к объекту"))
        assertTrue(t.contains("TutorialStep(\"Скорость клипа\"") && t.contains("Значение 1x возвращает ключи точно на исходные кадры"))
        assertTrue(t.contains("coach = \"props:clip\""))
        assertTrue(src("ui/inspector/InspectorPanel.kt").contains("TAB_CLIP -> Modifier.coachTarget(\"props:clip\")"))
        // тур перечисляет все группы эффектов, а не только размытие и свечение
        assertTrue(t.contains("«Клип» (скорость) и «Эффекты»: цвет, размытие, свечение, контур и линия, повтор, путь и время, Turbulent"))
        assertFalse(t.contains("«Эффекты» (размытие, свечение, Turbulent)"))
        // названия параметров в уроке совпадают с эффектом
        val math = src("domain/anim/EffectMath.kt")
        for (p in listOf("Ширина, px", "Высота, px", "Поворот фигуры, °", "Скругление углов", "По касательной", "Кадров в секунду", "Сдвиг фазы", "Вложенные слои"))
            assertTrue(p, math.contains("\"$p\""))
    }

    @Test fun explicitCoachKeysPointAtRealTargets() {
        val ui = File("src/main/java/com/vibetoon/ui").walkTopDown().filter { it.isFile && it.extension == "kt" && it.name != "TutorialsScreen.kt" && it.name != "I18nTable.kt" }
            .joinToString("\n") { it.readText() }
        val keys = Regex("coach = \"([^\"]+)\"").findAll(src("ui/projects/TutorialsScreen.kt")).map { it.groupValues[1] }.toSet()
        // цель - литерал coachTarget(...) или подпись кнопки, которая сама становится целью (TlIcon, CoachMenuItem...)
        val missing = keys.filter { k -> !ui.contains("coachTarget(\"$k\")") && !ui.contains("\"$k\"") && !k.startsWith("studio:tab:") }
        assertTrue("нет целей: $missing", missing.isEmpty())
        val titles = Regex("Tutorial\\(\\s*\"([^\"]+)\"").findAll(src("ui/projects/TutorialsScreen.kt")).map { it.groupValues[1] }.toList()
        assertEquals("названия уроков уникальны", titles.size, titles.toSet().size)
    }

    // ---------------------------------------------------------------- 5. версия и документы

    @Test fun versionAndDocsAre071() {
        val gradle = File("build.gradle.kts").readText()
        // 0.7.2: версия - 0.7.1 или новее (versionCode не меньше 71)
        val code = Regex("versionCode = (\\d+)").find(gradle)!!.groupValues[1].toInt()
        assertTrue(code >= 71 && Regex("versionName = \"0\\.(7|8|9)\\.\\d+\"").containsMatchIn(gradle))
        val notes = File("../docs/RELEASE_NOTES_RU.md").readText()
        assertTrue(notes.contains("0.7.1"))
        assertTrue(File("../docs/CHANGELOG_RU.md").readText().contains("0.7.1"))
        val guide = File("../docs/testing/TESTING_GUIDE_RU.md").readText()
        assertTrue(guide.contains("0.7.1") && guide.contains("Матрица совместимости"))
        assertTrue(File("../docs/SPRINT_SETTINGS_RU.md").readText().contains("0.7.1"))
    }
}
