package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.AnimationTrack
import com.vibetoon.domain.anim.Channels
import com.vibetoon.domain.anim.Curve
import com.vibetoon.domain.anim.CurveCache
import com.vibetoon.domain.anim.CurveHit
import com.vibetoon.domain.anim.CurveLoop
import com.vibetoon.domain.anim.CurveNode
import com.vibetoon.domain.anim.EasingType
import com.vibetoon.domain.anim.KeyMath
import com.vibetoon.domain.anim.Keyframe
import com.vibetoon.domain.anim.LayerKeyFlow
import com.vibetoon.domain.anim.PropertyKeys
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import com.vibetoon.domain.render.LayerTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * 0.7.5: графики по образцу Alight Motion без упрощений - Безье с усиками (связанные / раздельные, острый угол,
 * перелёт ниже 0 и выше 1), циклы со сдвигом фазы, обратным ходом, отражением и балансом (асимметричная волна),
 * копирование / вставка кривых между свойствами, раздельные ключи и кривые свойств трансформации, кэш кривых
 * (таблица значений, общий разбор), совместимость .tsproj, регрессии, переводы, версия и документы.
 */
class Release075Test {

    private val layer = 100_001

    private fun src(path: String) = File("src/main/java/com/vibetoon/$path").readText()

    private fun ease(): Curve = Curve.of(EasingType.EASE_IN_OUT)

    // ---------------------------------------------------------------- 1. Безье и усики

    @Test fun bezierCurveKeepsOvershootBelowZeroAndAboveOne() {
        val back = Curve.bezier(0.68f, -0.6f, 0.32f, 1.6f)
        val ys = (1..99).map { back.eval(it / 100f) }
        assertTrue("замах ниже 0", ys.any { it < -0.05f })
        assertTrue("перелёт выше 1", ys.any { it > 1.05f })
        val again = Curve.parse(back.toList())!!
        for (i in 0..20) assertEquals(back.eval(i / 20f), again.eval(i / 20f), 1e-5f)
    }

    @Test fun linkedHandlesStayCollinearWhenDragged() {
        val c = Curve.LINEAR.insertAt(0.5f)
        val mid = c.nodes[1]
        assertTrue("новый узел гладкий", CurveHit.isLinked(mid))
        val moved = CurveHit.drag(c, CurveHit.Target(CurveHit.Kind.HANDLE_OUT, 1), mid.x + 0.1f, mid.y + 0.3f, linked = true)
        val n = moved.nodes[1]
        assertTrue("усики на одной прямой", CurveHit.isLinked(n))
        assertEquals("длина In сохранена", kotlin.math.hypot(mid.inX, mid.inY), kotlin.math.hypot(n.inX, n.inY), 1e-3f)
        // раздельно: In не двигается
        val free = CurveHit.drag(c, CurveHit.Target(CurveHit.Kind.HANDLE_OUT, 1), mid.x + 0.1f, mid.y + 0.3f, linked = false)
        assertEquals(mid.inX, free.nodes[1].inX, 0f); assertEquals(mid.inY, free.nodes[1].inY, 0f)
    }

    @Test fun linkedHandleNeverCrossesNeighbourInTime() {
        val c = Curve(listOf(CurveNode(0f, 0f, 0f, 0f, 0.1f, 0f), CurveNode(0.2f, 0.5f, -0.05f, -0.05f, 0.05f, 0.05f), CurveNode(1f, 1f, -0.3f, 0f, 0f, 0f)))
        val moved = CurveHit.drag(c, CurveHit.Target(CurveHit.Kind.HANDLE_OUT, 1), 0.9f, 1.4f, linked = true)
        val n = moved.nodes[1]
        assertTrue(n.inX <= 0f && n.x + n.inX >= -1e-5f)
    }

    @Test fun cornerSmoothAndFlatShapeTheNode() {
        val c = Curve.LINEAR.insertAt(0.5f)
        val corner = CurveHit.corner(c, 1).nodes[1]
        assertEquals(0f, corner.inX, 0f); assertEquals(0f, corner.outY, 0f)
        assertFalse("угол не связан", CurveHit.isLinked(corner))
        val smooth = CurveHit.smooth(CurveHit.corner(c, 1), 1).nodes[1]
        assertTrue(CurveHit.isLinked(smooth))
        val flat = CurveHit.flat(c, 1).nodes[1]
        assertEquals(0f, flat.inY, 0f); assertEquals(0f, flat.outY, 0f)
    }

    // ---------------------------------------------------------------- 2. Циклы: фаза, обратный ход, отражение, баланс

    @Test fun classicLoopStillUsesOldPrefixAndValues() {
        val l = CurveLoop(CurveLoop.Mode.PING_PONG, 3)
        assertTrue(l.isClassic)
        assertEquals(listOf(-2f, 2f, 3f), l.prefix())
        val c = ease().looped(l)
        assertEquals(ease().eval(0.5f), c.eval(1f / 6f), 1e-5f)
        assertEquals(1f, c.eval(1f), 1e-5f)
    }

    @Test fun extendedLoopRoundTripsThroughStorage() {
        val l = CurveLoop(CurveLoop.Mode.REPEAT, 4, phase = 0.25f, skew = 0.7f, reverse = true, invert = true)
        val c = ease().looped(l)
        val data = c.toList()
        assertEquals(CurveLoop.MARKER_EX, data[0], 0f)
        val back = Curve.parse(data)!!
        assertEquals(l, back.loop)
        for (i in 0..40) assertEquals(c.eval(i / 40f), back.eval(i / 40f), 1e-5f)
        assertTrue(CurveLoop.isLooped(data))
    }

    @Test fun corruptExtendedLoopIsRejected() {
        val body = Curve.LINEAR.toList()
        assertNull(Curve.parse(listOf(-3f, 1f, 4f, 1.5f, 0.5f, 0f) + body))   // фаза вне 0..1
        assertNull(Curve.parse(listOf(-3f, 1f, 4f, 0f, 0.99f, 0f) + body))  // баланс вне 5..95 %
        assertNull(Curve.parse(listOf(-3f, 1f, 4f, 0f, 0.5f, 7f) + body))   // неизвестные флаги
        assertNull(Curve.parse(listOf(-3f, 1f, 4f, 0f, 0.5f, 0f, -2f, 1f, 3f) + body))   // цикл в цикле
    }

    @Test fun phaseShiftsTheCycleStart() {
        val plain = Curve.LINEAR.looped(CurveLoop(CurveLoop.Mode.REPEAT, 4))
        val shifted = Curve.LINEAR.looped(CurveLoop(CurveLoop.Mode.REPEAT, 4, phase = 0.5f))
        assertEquals(0f, plain.eval(0f), 1e-5f)
        assertEquals("начало со середины цикла", 0.5f, shifted.eval(0f), 1e-4f)
        assertTrue(shifted.loop!!.jumpsAtStart())
        assertFalse(plain.loop!!.jumpsAtStart())
        // стыки сдвинуты на полцикла
        assertTrue(shifted.loop!!.boundaries().any { abs(it - 0.125f) < 1e-5f })
    }

    @Test fun reverseRunsEachCycleBackwards() {
        val c = Curve.LINEAR.looped(CurveLoop(CurveLoop.Mode.REPEAT, 2, reverse = true))
        assertEquals(1f, c.eval(0.001f), 0.01f)
        assertEquals(0.5f, c.eval(0.25f), 1e-3f)
    }

    @Test fun invertMirrorsTheShape() {
        val ein = Curve.of(EasingType.EASE_IN)
        val inv = ein.looped(CurveLoop(CurveLoop.Mode.REPEAT, 2, invert = true))
        // отражённый разгон = торможение: в начале цикла быстрее линейного
        assertTrue(inv.eval(0.1f) > 0.2f)
        assertTrue(ein.eval(0.2f) < 0.2f)
    }

    @Test fun skewMakesAsymmetricWaveAndOddCyclesStillArrive() {
        val sym = ease().looped(CurveLoop(CurveLoop.Mode.PING_PONG, 5))
        val asym = ease().looped(CurveLoop(CurveLoop.Mode.PING_PONG, 5, skew = 0.85f))
        // подъём дольше, спад короче: пик первого «туда» позже, чем у симметричной волны
        fun peak(c: Curve): Float = (0..2000).map { it / 2000f }.filter { it < 0.45f }.maxByOrNull { c.eval(it) }!!
        assertTrue(peak(asym) > peak(sym) + 0.05f)
        assertEquals("нечётное число проходов приходит к следующему ключу", 1f, asym.eval(1f), 1e-4f)
        assertFalse(asym.loop!!.jumpsAtEnd())
        assertEquals(0f, asym.eval(0f), 1e-5f)
    }

    @Test fun cyclicPresetsAreLoopedAndArrive() {
        val group = Curve.PRESET_GROUPS.first { it.first == "Циклы" }.second
        assertTrue(group.size >= 5)
        for ((name, make) in group) {
            val c = make()
            assertNotNull(name, c.loop)
            assertEquals(name, 1f, c.eval(1f), 1e-4f)
        }
        assertTrue(group.any { it.second().loop!!.skew != 0.5f })
    }

    // ---------------------------------------------------------------- 3. Кэш и оптимизация

    @Test fun fastEvalMatchesExactCurve() {
        val curves = listOf(ease(), Curve.bezier(0.34f, 1.56f, 0.64f, 1f), Curve.bezier(0.68f, -0.6f, 0.32f, 1.6f),
            ease().looped(CurveLoop(CurveLoop.Mode.PING_PONG, 7, skew = 0.3f, phase = 0.1f)))
        for (c in curves) for (i in 0..500) {
            val t = i / 500f
            assertEquals(c.eval(t), c.evalFast(t), 2e-4f)
        }
    }

    @Test fun curveCacheSharesParsedCurvesBetweenKeys() {
        CurveCache.clear()
        val data = Curve.bezier(0.2f, 0.9f, 0.4f, 1.2f).toList()
        val a = CurveCache.parse(ArrayList(data)); val b = CurveCache.parse(ArrayList(data))
        assertSame(a, b)
        assertNull(CurveCache.parse(listOf(Float.NaN)))
        // ключи с равной кривой - одна таблица на всех
        val k1 = Keyframe.of(0, LayerTransform()).copy(curve = ArrayList(data))
        val k2 = Keyframe.of(5, LayerTransform()).copy(curve = ArrayList(data))
        k1.ease(0.3f); k2.ease(0.3f)
        assertTrue(a!!.hasTable)
        assertTrue(CurveCache.size() <= CurveCache.MAX)
    }

    @Test fun trackWithFullKeysUsesOldFastPath() {
        val tr = AnimationTrack(layer, listOf(Keyframe.of(0, LayerTransform()), Keyframe.of(10, LayerTransform(dx = 100f))))
        assertFalse(tr.split)
        assertEquals(50f, tr.evaluate(5)!!.dx, 1e-4f)
    }

    // ---------------------------------------------------------------- 4. Раздельные ключи свойств

    private fun anim(vararg keys: Keyframe) = Animation(tracks = mapOf(layer to AnimationTrack(layer, keys.toList())))

    @Test fun rotationKeyDoesNotTouchPosition() {
        // X: 0 -> 100 за кадры 0..20; поворот: ключ только на 10
        var a = anim(Keyframe.of(0, LayerTransform()), Keyframe.of(20, LayerTransform(dx = 100f)))
        a = a.withKey(layer, 10, LayerTransform(dx = 999f, rotation = 1f), Channels.bit(Channels.ROTATION))
        val k = a.tracks[layer]!!.keyAt(10)!!
        assertEquals(Channels.bit(Channels.ROTATION), k.mask)
        assertEquals("значение X ключа - текущее, не 999", 50f, k.dx, 1e-3f)
        val tr = a.tracks[layer]!!
        assertTrue(tr.split)
        assertEquals("X идёт между своими ключами", 25f, tr.evaluate(5)!!.dx, 1e-3f)
        assertEquals(75f, tr.evaluate(15)!!.dx, 1e-3f)
        assertEquals(0.5f, tr.evaluate(5)!!.rotation, 1e-3f)
        assertEquals("к нулю на кадре 20", 0.5f, tr.evaluate(15)!!.rotation, 1e-3f)
        assertEquals(listOf(0, 10, 20), tr.channelFrames(Channels.ROTATION))
        assertEquals(listOf(0, 20), tr.channelFrames(Channels.X))
    }

    @Test fun channelCurveOverridesOnlyItsProperty() {
        var a = anim(Keyframe.of(0, LayerTransform()), Keyframe.of(10, LayerTransform(dx = 100f, dy = 100f)))
        a = PropertyKeys.withChannelCurve(a, layer, 0, Channels.bit(Channels.X), Curve.of(EasingType.EASE_IN).toList())
        val v = a.tracks[layer]!!.evaluate(3)!!
        assertEquals("Y - общая (линейная) кривая", 30f, v.dy, 1e-3f)
        assertTrue("X - своя кривая (разгон)", v.dx < 20f)
        val key = a.tracks[layer]!!.keyAt(0)!!
        assertTrue(PropertyKeys.hasOwnCurve(key, Channels.bit(Channels.X)))
        assertEquals(listOf(Channels.bit(Channels.X)), PropertyKeys.ownCurveGroups(key))
        val cleared = PropertyKeys.clearChannelCurves(a, layer, 0)
        assertEquals(30f, cleared.tracks[layer]!!.evaluate(3)!!.dx, 1e-3f)
        // сброс одного свойства (null) - снова общая кривая
        assertNull(PropertyKeys.withChannelCurve(a, layer, 0, Channels.bit(Channels.X), null).tracks[layer]!!.keyAt(0)!!.channelCurves)
    }

    @Test fun splitEditKeysOnlyChangedProperty() {
        val before = LayerTransform()
        // без дорожки и с автоключом: ключи только поворота на 0 и на кадре
        val a = PropertyKeys.edit(Animation(), layer, 12, before, before.copy(rotation = 2f), auto = true)!!.first
        val tr = a.tracks[layer]!!
        assertEquals(Channels.bit(Channels.ROTATION), tr.keyAt(0)!!.mask)
        assertEquals(Channels.bit(Channels.ROTATION), tr.keyAt(12)!!.mask)
        // правка X без автоключа, ключей X нет - постоянное значение во всех ключах, новых ключей нет
        val b = PropertyKeys.edit(a, layer, 6, tr.evaluate(6)!!, tr.evaluate(6)!!.copy(dx = 40f), auto = false)!!.first
        assertEquals(2, b.tracks[layer]!!.keys.size)
        assertEquals(40f, b.tracks[layer]!!.evaluate(0)!!.dx, 1e-4f)
        assertEquals(40f, b.tracks[layer]!!.evaluate(12)!!.dx, 1e-4f)
        // анимированное свойство (поворот) получает ключ на кадре даже без автоключа
        val c = PropertyKeys.edit(b, layer, 6, b.tracks[layer]!!.evaluate(6)!!, b.tracks[layer]!!.evaluate(6)!!.copy(rotation = 5f), auto = false)!!.first
        assertEquals(Channels.bit(Channels.ROTATION), c.tracks[layer]!!.keyAt(6)!!.mask)
        // без дорожки и без автоключа - правка идёт в ручную трансформацию (null)
        assertNull(PropertyKeys.edit(Animation(), layer, 3, before, before.copy(dx = 1f), auto = false))
    }

    @Test fun layerKeyFlowRoutesSplitEditsAndKeepsOldBehaviourOtherwise() {
        val before = LayerTransform()
        val split = LayerKeyFlow.transformEdit(Animation(), layer, 8, before, before.copy(opacity = 0.5f), emptyList(), auto = true, canKey = true, split = true)!!
        assertEquals(Channels.bit(Channels.OPACITY), split.tracks[layer]!!.keyAt(8)!!.mask)
        val whole = LayerKeyFlow.transformEdit(Animation(), layer, 8, before, before.copy(opacity = 0.5f), emptyList(), auto = true, canKey = true)!!
        assertEquals(Channels.ALL, whole.tracks[layer]!!.keyAt(8)!!.mask)
    }

    @Test fun addAndRemovePropertyFromKeyWithoutJumps() {
        var a = anim(Keyframe.of(0, LayerTransform()), Keyframe.of(20, LayerTransform(dx = 100f, rotation = 2f)))
        a = a.withKey(layer, 10, LayerTransform(rotation = 0.2f), Channels.bit(Channels.ROTATION))
        val shown = a.tracks[layer]!!.evaluate(10)!!
        val added = PropertyKeys.addChannels(a, layer, 10, Channels.bit(Channels.X))
        assertEquals(shown.dx, added.tracks[layer]!!.evaluate(10)!!.dx, 1e-4f)
        assertEquals(Channels.bit(Channels.ROTATION) or Channels.bit(Channels.X), added.tracks[layer]!!.keyAt(10)!!.mask)
        val removed = PropertyKeys.removeChannels(added, layer, 10, Channels.bit(Channels.ROTATION))!!
        assertEquals(Channels.bit(Channels.X), removed.tracks[layer]!!.keyAt(10)!!.mask)
        assertEquals("поворот снова между 0 и 20", 1f, removed.tracks[layer]!!.evaluate(10)!!.rotation, 1e-3f)
        // ключ без свойств удаляется; последний ключ дорожки - нельзя
        val gone = PropertyKeys.removeChannels(removed, layer, 10, Channels.bit(Channels.X))!!
        assertNull(gone.tracks[layer]!!.keyAt(10))
        val single = anim(Keyframe.of(0, LayerTransform()))
        assertNull(PropertyKeys.removeChannels(single, layer, 0, Channels.ALL))
    }

    @Test fun propertyWithoutKeysBecomesConstantAtShownValue() {
        var a = anim(Keyframe.of(0, LayerTransform()), Keyframe.of(10, LayerTransform(dx = 100f)))
        a = a.withKey(layer, 5, LayerTransform(rotation = 1f), Channels.bit(Channels.ROTATION))
        // убираем X из обоих полных ключей... X остаётся у ключа 10 - убираем и его
        a = PropertyKeys.removeChannels(a, layer, 0, Channels.bit(Channels.X))!!
        val shown = a.tracks[layer]!!.evaluate(10)!!.dx
        a = PropertyKeys.removeChannels(a, layer, 10, Channels.bit(Channels.X))!!
        val tr = a.tracks[layer]!!
        assertEquals(shown, tr.evaluate(0)!!.dx, 1e-4f)
        assertEquals(shown, tr.evaluate(7)!!.dx, 1e-4f)
    }

    @Test fun keyOperationsKeepMasksAndChannelCurves() {
        val cc = mapOf(Channels.ROTATION to Curve.of(EasingType.EASE_OUT).toList())
        val ks = listOf(Keyframe.of(0, LayerTransform()).copy(channelCurves = cc), Keyframe.of(10, LayerTransform(rotation = 1f)).copy(mask = Channels.bit(Channels.ROTATION)))
        val rev = KeyMath.reverse(ks)
        assertEquals(Channels.bit(Channels.ROTATION), rev.first { it.frame == 0 }.mask)
        assertEquals("кривая сегмента переезжает вместе с сегментом", cc, rev.first { it.frame == 0 }.channelCurves)
        // правка значения ключа не сбрасывает свои кривые свойств
        val a = Animation(tracks = mapOf(layer to AnimationTrack(layer, ks))).withKey(layer, 0, LayerTransform(dx = 3f))
        assertEquals(cc, a.tracks[layer]!!.keyAt(0)!!.channelCurves)
    }

    @Test fun projectFileKeepsMasksAndChannelCurvesAndOldFilesStayFull() {
        val cc = mapOf(Channels.X to Curve.bezier(0.3f, 1.4f, 0.6f, 1f).toList())
        val ks = listOf(Keyframe.of(0, LayerTransform()).copy(channelCurves = cc),
            Keyframe.of(12, LayerTransform(rotation = 1f)).copy(mask = Channels.bit(Channels.ROTATION)),
            Keyframe.of(24, LayerTransform(dx = 50f)))
        val data = ProjectData(ProjectMeta("p", "P", 100, 100), tracks = mapOf(layer to AnimationTrack(layer, ks)))
        val json = ProjectJson.encode(data)
        assertTrue(json.contains("\"m\"") && json.contains("\"cc\""))
        val back = ProjectJson.decode(json).getOrThrow().tracks.getValue(layer)
        assertEquals(ks, back.keys)
        for (f in 0..24) assertEquals(AnimationTrack(layer, ks).evaluate(f), back.evaluate(f))
        // ключи без раздельных свойств пишутся как раньше: без "m" и "cc"
        val plain = ProjectJson.encode(ProjectData(ProjectMeta("p", "P", 100, 100), tracks = mapOf(layer to AnimationTrack(layer, listOf(Keyframe.of(0, LayerTransform()))))))
        assertFalse(plain.contains("\"m\":") || plain.contains("\"cc\""))
    }

    @Test fun corruptChannelDataFallsBackSafely() {
        val json = ProjectJson.encode(ProjectData(ProjectMeta("p", "P", 100, 100), tracks = mapOf(layer to AnimationTrack(layer, listOf(
            Keyframe.of(0, LayerTransform()).copy(mask = Channels.bit(Channels.X), channelCurves = mapOf(Channels.X to Curve.LINEAR.toList())))))))
        val broken = json.replace("\"m\":1", "\"m\":0").replace(Regex("\"cc\":\\{[^}]*\\}"), "\"cc\":{\"9\":[1,2],\"0\":[\"x\"]}")
        val k = ProjectJson.decode(broken).getOrThrow().tracks.getValue(layer).keys.single()
        assertEquals("маска 0 читается как все свойства", Channels.ALL, k.mask)
        assertNull(k.channelCurves)
    }

    // ---------------------------------------------------------------- 5. Интерфейс и проводка

    @Test fun curveEditorHasChannelsLinkedHandlesAndLoopTweaks() {
        val ed = src("ui/timeline/CurveEditor.kt")
        for (s in listOf("Все свойства", "Связанные усики", "Сгладить", "Острый угол", "Ровно", "Сдвиг фазы", "Баланс", "Обратный ход", "Отразить форму", "Симметрично", "CurveHit.drag(mine, hit, gx(p.x), gy(p.y), linkHandles)", "exact = c.loop != null"))
            assertTrue("окно графика: $s", ed.contains(s))
        val vm = src("ui/MainViewModel.kt")
        for (s in listOf("PropertyKeys.withChannelCurve", "fun toggleKeyChannel", "fun setSplitKeys", "_splitKeys.value)", "fun clearKeyChannelCurves"))
            assertTrue("VM: $s", vm.contains(s))
        val ui = src("ui/timeline/KeyCurveUi.kt")
        assertTrue(ui.contains("Раздельные ключи") && ui.contains("Свойства ключа") && ui.contains("Сбросить кривые свойств"))
        assertTrue(src("ui/MainScreen.kt").contains("if (curveOpen) com.vibetoon.ui.timeline.CurveEditorDialog("))   // 0.7.6: без key(curveChannel)
        assertTrue(src("ui/timeline/TimelinePanel.kt").contains("k.mask != com.vibetoon.domain.anim.Channels.ALL"))
    }

    @Test fun keyframeEaseUsesSharedTable() {
        assertTrue(src("domain/anim/Keyframe.kt").contains("c.evalFast(t)"))
        assertTrue(src("domain/anim/Keyframe.kt").contains("CurveCache.parse(list)"))
    }

    // ---------------------------------------------------------------- 6. Переводы, версия и документы

    @Test fun translationsCoverNewStrings() {
        val res = File("src/main/res")
        val ru = File(res, "values/strings.xml").readText()
        for (k in listOf("Раздельные ключи", "Связанные усики", "Сдвиг фазы", "Положение X", "Асимметричная волна")) assertTrue("ru: $k", ru.contains(">$k<"))
        val en = File(res, "values-en/strings.xml").readText()
        for (s in listOf(">Separate keys<", ">Linked handles<", ">Phase shift<")) assertTrue("en: $s", en.contains(s))
        val zh = File(res, "values-zh-rCN/strings.xml").readText()
        assertTrue(zh.contains(">相位偏移<"))
        val ja = File(res, "values-ja/strings.xml").readText()
        assertTrue(ja.contains(">位相のずれ<"))
    }

    @Test fun versionAndDocsAre075() {
        val gradle = File("build.gradle.kts").readText()
        val code = Regex("versionCode = (\\d+)").find(gradle)!!.groupValues[1].toInt()
        assertTrue(code >= 75 && Regex("versionName = \"0\\.(7|8|9)\\.\\d+\"").containsMatchIn(gradle))
        assertTrue(File("../docs/RELEASE_NOTES_RU.md").readText().contains("0.7.5"))
        val log = File("../docs/CHANGELOG_RU.md").readText()
        assertTrue(log.contains("## 0.7.5") && log.contains("0.6.1–0.7.5"))
        assertTrue(File("../docs/testing/TESTING_GUIDE_RU.md").readText().contains("0.7.5"))
        assertTrue(File("../docs/SPRINT_SETTINGS_RU.md").readText().contains("0.7.5"))
    }
}
