package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.Mesh
import com.vibetoon.domain.anim.MeshMath
import com.vibetoon.domain.anim.PadEditRef
import com.vibetoon.domain.anim.PadEditSet
import com.vibetoon.domain.anim.PadPreset
import com.vibetoon.domain.anim.ParamPad
import com.vibetoon.domain.anim.ParamPadMath
import com.vibetoon.domain.anim.ParamPadRig
import com.vibetoon.domain.anim.PathMath
import com.vibetoon.domain.anim.Pin
import com.vibetoon.domain.anim.PinChains
import com.vibetoon.domain.anim.PuppetMath
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import com.vibetoon.domain.render.LayerTransform
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * 0.8.9 (Бета): исправления 2D-контроллера после проверки на настоящем рте из PSD (сравнение с Live2D).
 *  1. Губа, изогнутая ПИНАМИ, попадает в форму ключа (раньше ADD KEY видел только вершины - формы были нулевыми, точка
 *     контроллера ничего не анимировала, а изгиб пинами оставался на слое навсегда).
 *  2. Нижняя губа с тремя пинами (левый, правый, центр - в таком порядке): оттянутый вниз центр даёт ровную
 *     симметричную дугу; уголки стоят на пинах, ни одна сторона не «улетает» и не схлопывается.
 *  3. Готовые наборы параметров (Рот, Гласные, Глаз, Ползунок), подписи узлов, «Править слой», ADD KEY для одного слоя.
 */
class Release089Test {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun kt(path: String) = file("src/main/java/com/vibetoon/$path").readText()
    private fun doc(path: String): String = (File("../docs/$path").takeIf { it.exists() } ?: File("docs/$path")).readText()

    // ---------------------------------------------------------------- нижняя губа: 400 x 80 px, три пина
    private val lw = 400f
    private val lh = 80f
    private val lip = MeshMath.generate(400, 80, 20)
    private val left = Pin(.1f, .5f); private val right = Pin(.9f, .5f); private val center = Pin(.5f, .5f)
    /** Порядок, в котором пины ставят на губу чаще всего: уголки, потом центр. */
    private val lrc = listOf(left, right, center)
    private fun pullCenter(dy: Float) = FloatArray(6).also { it[5] = dy }

    private fun mirror(k: Int): Int {
        val u = 1f - lip.u(k); val v = lip.v(k)
        return (0 until lip.count).minByOrNull { abs(lip.u(it) - u) + abs(lip.v(it) - v) }!!
    }
    private fun near(u: Float, v: Float) = (0 until lip.count).minByOrNull { abs(lip.u(it) - u) * lw + abs(lip.v(it) - v) * lh }!!

    @Test fun lipCenterPulledDownBendsIntoSymmetricArc() {
        val out = PuppetMath.addTo(lip, FloatArray(lip.count * 2), lrc, pullCenter(.3f), lw, lh)
        assertTrue(out.all { it.isFinite() })
        // симметрия: зеркальная вершина (u -> 1 - u) опускается так же, по X - зеркально
        for (k in 0 until lip.count) {
            val m = mirror(k)
            assertEquals("dy вершины $k и зеркальной $m", out[k * 2 + 1], out[m * 2 + 1], .02f)
            assertEquals("dx вершины $k и зеркальной $m", out[k * 2], -out[m * 2], .01f)
        }
        // центр пошёл за пином, уголки стоят на своих пинах
        assertEquals(.3f, out[near(.5f, .5f) * 2 + 1], .03f)
        for (u in floatArrayOf(.1f, .9f)) {
            val k = near(u, .5f)
            assertEquals("уголок u=$u по Y", 0f, out[k * 2 + 1], .03f)
            assertEquals("уголок u=$u по X", 0f, out[k * 2], .02f)
        }
        // дуга, а не излом: средняя линия опускается плавно к центру и так же поднимается к правому уголку
        val row = (0 until lip.count).filter { abs(lip.v(it) - .5f) < 1e-3f && lip.u(it) in .1f..0.9f }.sortedBy { lip.u(it) }
        val dys = row.map { out[it * 2 + 1] }
        val mid = dys.indices.maxByOrNull { dys[it] }!!
        assertEquals(.5f, lip.u(row[mid]), .06f)
        for (i in 1..mid) assertTrue("к центру - вниз", dys[i] >= dys[i - 1] - 1e-3f)
        for (i in mid + 1 until dys.size) assertTrue("от центра - вверх", dys[i] <= dys[i - 1] + 1e-3f)
        val q1 = out[near(.3f, .5f) * 2 + 1]; val q3 = out[near(.7f, .5f) * 2 + 1]
        assertTrue("четверть губы тоже опущена: $q1", q1 in .08f..0.29f)
        assertEquals(q1, q3, .02f)
        // никто не улетает дальше, чем тянули
        for (k in 0 until lip.count) assertTrue(abs(out[k * 2 + 1]) <= .3f * 1.15f && abs(out[k * 2]) < .05f)
    }

    @Test fun pinAdditionOrderDoesNotChangeTheLipArc() {
        val a = PuppetMath.addTo(lip, FloatArray(lip.count * 2), lrc, pullCenter(.3f), lw, lh)
        val ordered = listOf(left, center, right)
        val b = PuppetMath.addTo(lip, FloatArray(lip.count * 2), ordered, FloatArray(6).also { it[3] = .3f }, lw, lh)
        assertArrayEquals(b, a, 2e-3f)
        // путь идёт левый -> центр -> правый (корень - первый добавленный пин), индексы пинов не меняются
        assertArrayEquals(intArrayOf(0, 2, 1), PinChains.pathOrder(lrc, intArrayOf(0, 1, 2), lw, lh))
        assertArrayEquals(intArrayOf(0, 2, 2, 1), PinChains.links(lrc, lw, lh))
        // начали с правого уголка - корень справа
        assertArrayEquals(intArrayOf(0, 2, 1), PinChains.pathOrder(listOf(right, left, center), intArrayOf(0, 1, 2), lw, lh))
    }

    @Test fun strandPinOrderAndTipBehaviourStayAsBefore() {
        // прядь: пины от корня к кончику - порядок кратчайший, не меняется; кончик хлещет - режим пряди (без растяжения)
        val strand = (0 until 5).map { Pin(.5f, .05f + .2f * it) }
        val g = intArrayOf(0, 1, 2, 3, 4)
        assertSame(g, PinChains.pathOrder(strand, g, 40f, 400f))
        // изогнутая прядь (хвост-крючок), поставленная от корня: тоже без перестановки
        val hook = listOf(Pin(.2f, .1f), Pin(.2f, .5f), Pin(.5f, .8f), Pin(.8f, .6f))
        val h = intArrayOf(0, 1, 2, 3)
        assertSame(h, PinChains.pathOrder(hook, h, 300f, 300f))
        val tip = FloatArray(10).also { it[8] = .5f; it[6] = .2f }
        assertEquals(0f, PuppetMath.anchorOf(tip, g, 40f, 400f), 0f)
        val wholeMove = FloatArray(10) { if (it % 2 == 0) .2f else 0f }
        assertEquals(0f, PuppetMath.anchorOf(wholeMove, g, 40f, 400f), 0f)
        // губа: кончик стоит, двигается середина - путь держится за оба конца
        assertEquals(1f, PuppetMath.anchorOf(pullCenter(.3f), intArrayOf(0, 2, 1), lw, lh), 0f)
        assertEquals(0f, PuppetMath.anchorOf(FloatArray(6), intArrayOf(0, 2, 1), lw, lh), 0f)
        // переход плавный: без скачков при постепенном сдвиге кончика
        var prev = 1f
        for (i in 0..50) {
            val po = pullCenter(.3f).also { it[2] = .3f * i / 50f * 80f / 400f }   // кончик (пин 1 = правый) по X
            val a = PuppetMath.anchorOf(po, intArrayOf(0, 2, 1), lw, lh)
            assertTrue(a in 0f..1f && a <= prev + 1e-6f && prev - a < .12f)
            prev = a
        }
    }

    @Test fun knotsAndPiecewiseRemapKeepEveryPinOnItsPin() {
        val c = PathMath.build(floatArrayOf(0f, 0f, 100f, 0f, 300f, 0f))!!
        val k = PathMath.knots(c, 3)!!
        assertEquals(0f, k[0], 1e-3f); assertEquals(100f, k[1], .5f); assertEquals(300f, k[2], .5f)
        val to = floatArrayOf(0f, 200f, 300f)
        assertEquals(200f, PathMath.remap(100f, k, to), .5f)
        assertEquals(100f, PathMath.remap(50f, k, to), 1f)          // участок 1 растянут вдвое
        assertEquals(250f, PathMath.remap(200f, k, to), 1f)         // участок 2 сжат вдвое
        assertEquals(-10f, PathMath.remap(-10f, k, to), 1e-3f)      // за корнем 1:1
        assertEquals(310f, PathMath.remap(310f, k, to), .6f)        // за кончиком 1:1
        assertEquals(null, PathMath.knots(c, 6))   // 48 сэмплов не делятся на 5 участков
    }

    // ---------------------------------------------------------------- правка пинами -> форма ключа

    private val layer = 7
    private fun pinIdC() = PuppetMath.pinId(layer, 2)

    @Test fun pinOnlyEditBecomesTheKeyShapeAndPinsReturn() {
        val base = HashMap<Int, LayerTransform>()
        val anim = Animation()
        val ref = PadEditRef.capture(layer, lip, base, anim)
        assertFalse(ref.hasEdit(3, 0, false, base, anim))
        // пользователь оттянул центральный пин вниз (вершины сами не трогал)
        base[pinIdC()] = LayerTransform(dy = .3f)
        assertTrue(ref.hasEdit(3, 0, false, base, anim))
        val vEdit = ref.edit(0, false, base, anim)
        assertTrue("вершины не двигались", vEdit.all { it == 0f })
        val pinEdit = ref.pinEdit(3, 0, false, base, anim)
        assertEquals(.3f, pinEdit[5], 0f)
        val own = MeshMath.offsets(layer, lip, 0, base, anim, false)
        val poff = PuppetMath.offsets(layer, 3, 0, base, anim, false)
        val shape = PadEditRef.visibleEdit(lip, own, vEdit, FloatArray(lip.count * 2), lrc, poff, pinEdit, lw, lh)
        // форма = видимая дуга (а не ноль, как в 0.8.8)
        val seen = PuppetMath.addTo(lip, own, lrc, poff, lw, lh)
        assertArrayEquals(seen, shape, 1e-5f)
        assertEquals(.3f, shape[near(.5f, .5f) * 2 + 1], .03f)
        // ADD KEY возвращает пины к началу: изгиб пинами больше не висит на слое
        val back = ref.restore(base, anim)
        assertFalse(base.containsKey(pinIdC()))
        assertFalse(ref.hasEdit(3, 0, false, base, back))
    }

    @Test fun vertexOnlyEditIsUnchangedFrom088() {
        val e = FloatArray(lip.count * 2) { if (it == 7) .1f else 0f }
        val z = FloatArray(lip.count * 2)
        assertSame(e, PadEditRef.visibleEdit(lip, z, e, z, emptyList(), FloatArray(0), FloatArray(0), lw, lh))
        // пины есть, но не двигались - итог тот же, что правка вершин
        val r = PadEditRef.visibleEdit(lip, e, e, z, lrc, FloatArray(6), FloatArray(6), lw, lh)
        assertArrayEquals(e, r, 1e-6f)
    }

    @Test fun pinEditUnderFxIsTakenFromTracksAndRestored() {
        val base = HashMap<Int, LayerTransform>()
        val a0 = Animation()
        val ref = PadEditRef.capture(layer, lip, base, a0)
        val a1 = a0.withKey(pinIdC(), 10, LayerTransform(dy = .2f))
        assertEquals(.2f, ref.pinEdit(3, 10, true, base, a1)[5], 1e-6f)
        val back = ref.restore(base, a1)
        assertFalse(back.tracks.containsKey(pinIdC()))
    }

    /** Полный путь: закрытый рот (узел внизу), открытый пинами (узел вверху); точка между - промежуточная форма. */
    @Test fun closedAndPinOpenedKeysAnimateWhenThePointMoves() {
        val base = HashMap<Int, LayerTransform>()
        var anim = Animation()
        var p = ParamPad.create(1, "Рот", listOf(layer), "form", "open", 2, 2)
        assertEquals(.5f, p.x.value, 0f); assertEquals(0f, p.y.value, 0f)
        val bottom = ParamPadMath.nodeAt(p, .5f, 0f); val top = ParamPadMath.nodeAt(p, .5f, 1f)
        // 1) закрытый рот - ключ без правки (нулевая форма)
        p = p.withShape(layer, bottom, FloatArray(lip.count * 2), lip.count)
        // 2) точка вверх, губа оттянута пинами, ADD KEY
        val set = PadEditSet.capture(listOf(layer to lip), base, anim)
        base[pinIdC()] = LayerTransform(dy = .3f)
        val ref = set.ref(layer)!!
        val own = MeshMath.offsets(layer, lip, 0, base, anim, false)
        val cur = ParamPadRig.deltaOf(p, layer, .5f, 1f, lip.count)
        val shape = PadEditRef.visibleEdit(lip, own, ref.edit(0, false, base, anim), cur, lrc,
            PuppetMath.offsets(layer, 3, 0, base, anim, false), ref.pinEdit(3, 0, false, base, anim), lw, lh)
        p = p.withShape(layer, top, shape, lip.count)
        anim = ref.restore(base, anim)
        assertTrue(base.isEmpty())
        // 3) точку тянут снизу вверх: форма меняется сразу и монотонно, на полпути - половина открытия
        val k = near(.5f, .5f)
        val rig = ParamPadRig()
        var prev = -1f
        for (i in 0..10) {
            val v = i / 10f
            val d = rig.delta(listOf(p.copy(y = p.y.copy(value = v))), layer, lip.count, 0f)
            val dy = d?.get(k * 2 + 1) ?: 0f
            assertTrue("v=$v: $dy после $prev", dy > prev - 1e-6f)
            prev = dy
            if (i == 5) assertEquals(shape[k * 2 + 1] * .5f, dy, 1e-4f)
        }
        assertEquals(shape[k * 2 + 1], prev, 1e-5f)
        assertTrue(prev > .25f)
    }

    // ---------------------------------------------------------------- наборы параметров и подписи

    @Test fun presetsCreateLive2dStyleParameters() {
        val mouth = PadPreset.MOUTH.create(3, PadPreset.MOUTH.shortName, listOf(1, 2))
        assertEquals("Рот", mouth.name)
        assertEquals("Mouth Form", mouth.x.name); assertEquals(2, mouth.x.divisions); assertEquals(listOf("-1", "0", "1"), mouth.x.labels)
        assertEquals("Mouth Open", mouth.y.name); assertEquals(1, mouth.y.divisions); assertEquals(listOf("0", "1"), mouth.y.labels)
        assertEquals(.5f, mouth.x.value, 0f); assertEquals(0f, mouth.y.value, 0f)            // внизу посередине: рот закрыт
        assertEquals(listOf(1, 2), mouth.layers)
        val eye = PadPreset.EYEBALL.create(4, "Глаз", emptyList())
        assertEquals("Eyeball X", eye.x.name); assertEquals("Eyeball Y", eye.y.name)
        assertEquals(.5f, eye.x.value, 0f); assertEquals(.5f, eye.y.value, 0f)              // взгляд прямо
        val vow = PadPreset.VOWELS.create(5, "Гласные", emptyList())
        assertEquals(0, vow.y.divisions); assertEquals(6, vow.x.nodes)
        assertEquals(listOf("—", "A", "I", "U", "E", "O"), vow.x.labels)
        val custom = PadPreset.CUSTOM.create(6, "2D 1", listOf(9))
        assertEquals(ParamPad.create(6, "2D 1", listOf(9)), custom)                          // как прежний «Новый контроллер»
        // имена и подписи переживают .tsproj
        val meta = ProjectMeta("p", "test", 100, 100)
        val back = ProjectJson.decode(ProjectJson.encode(ProjectData(meta, paramPads = listOf(mouth, eye, vow)))).getOrThrow().paramPads
        assertEquals(listOf(mouth, eye, vow), back)
    }

    @Test fun renamingAxesAndNodesKeepsKeys() {
        var p = PadPreset.MOUTH.create(1, "Рот", listOf(7))
        val top = ParamPadMath.nodeAt(p, .5f, 1f)
        p = p.withShape(7, top, FloatArray(lip.count * 2) { .01f }, lip.count)
        val g = ParamPadMath.regrid(p, p.x.divisions, p.y.divisions)!!
        val renamed = g.copy(x = g.x.copy(name = "Форма рта", labels = listOf("грусть", "0", "улыбка")), y = g.y.copy(name = "Открытие", labels = listOf("закрыт", "открыт")))
        assertTrue(renamed.isKeyed(top))
        assertEquals("открыт", renamed.y.label(1))
        assertArrayEquals(p.target(7)!!.shape(top), renamed.target(7)!!.shape(top), 0f)
    }

    // ---------------------------------------------------------------- проводка в приложении

    @Test fun appWiresPinShapesPendingEditsAndLayerTools() {
        val vm = kt("ui/MainViewModel.kt")
        // 0.8.10: видимая правка с пинами - в PadStudio (тот же код у редактора и тестов), масштаб слоя - из сцены
        val studio = kt("domain/anim/PadStudio.kt")
        assertTrue(studio.contains("val edit = if (ref == null) null else editOf(c, ref, cur, base, anim, frame, fx)"))
        assertTrue(studio.contains("PadEditRef.visibleEdit(c.mesh, own, edit, cur, c.pins, poff, pe, c.w, c.h, c.scaleX, c.scaleY)"))
        assertTrue(vm.contains("com.vibetoon.domain.anim.PadLayerCtx(l, m, pinLayers[l].orEmpty(), w, h, lt.scaleX, lt.scaleY)"))
        assertTrue(vm.contains("if (!force && same && ref != null && padPending(ref))"))
        assertTrue(vm.contains("?: (if (padTouches(t, m)) fullMeshOffsets(t, m, _frame.value, _fx.value) else null)"))
        assertTrue(vm.contains("fun padAddKey(only: Int? = null)"))
        assertTrue(vm.contains("fun padCreate(preset: com.vibetoon.domain.anim.PadPreset = com.vibetoon.domain.anim.PadPreset.CUSTOM)"))
        assertTrue(vm.contains("fun padEditLayer(layer: Int)") && vm.contains("fun padRenameNode(id: Int, node: Int, xLabel: String, yLabel: String)"))
        val ov = kt("ui/ParamPadOverlay.kt")
        for (s in listOf("LayerChips(vm, p, selLayer, node)", "PresetDialog(", "NodeLabelDialog(", "vm.padAddKey(only)", "drawArc(primary"))
            assertTrue(s, ov.contains(s))
        val pm = kt("domain/anim/PuppetMath.kt")
        assertTrue(pm.contains("PathDeformer.deform(q, pc.bind, cur, anchorOf(po, order, w, h), m)"))
        assertTrue(kt("ui/MainViewModel.kt").contains("PinChains.links(pins, lw, lh)"))
    }

    @Test fun newStringsAreTranslatedInAllLanguages() {
        val table = kt("ui/i18n/I18nTable.kt")
        for (s in listOf("Править слой:", "Подпись узла…", "Новый контроллер…", "ADD KEY только для слоя", "Рот: Mouth Form × Mouth Open",
            "Глаз: Eyeball X × Eyeball Y", "Гласные: MOUTH A I U E O", "Ползунок: одна ось 0..1", "Свой 2D (X × Y)",
            "Есть незаписанная правка сетки или пинов: ADD KEY запишет её в узел точки",
            "Правка сетки не записана: ADD KEY запишет её в этот узел (или Undo)"))
            assertTrue(s, table.contains("\"$s\""))
    }

    @Test fun releaseDocsAndVersion() {
        for (d in listOf("CHANGELOG_RU.md", "RELEASE_NOTES_RU.md", "SPRINT_SETTINGS_RU.md")) {
            val t = doc(d)
            assertTrue(d, t.contains("0.8.9") && t.contains("пин") && t.contains("2D-контроллер"))
        }
        assertTrue(doc("testing/TESTING_GUIDE_RU.md").contains("## 144. 0.8.9"))
        assertTrue(Regex("0\\.6\\.1–0\\.8\\.(9|1\\d)").containsMatchIn(doc("OPTIMIZATION_SUMMARY_RU.md")))   // 0.8.10: и следующие выпуски
        val gradle = file("build.gradle.kts").readText()
        assertTrue(Regex("versionName = \"0\\.(8\\.(9|[12]\\d)|9\\.\\d+)\"").containsMatchIn(gradle))   // 0.8.9 или новее
        assertTrue(Regex("versionCode = (89|9\\d|\\d{3,})\\b").containsMatchIn(gradle))
    }
}
