package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.Mesh
import com.vibetoon.domain.anim.MeshMath
import com.vibetoon.domain.anim.PadEditSet
import com.vibetoon.domain.anim.PadTarget
import com.vibetoon.domain.anim.ParamPad
import com.vibetoon.domain.anim.ParamPadMath
import com.vibetoon.domain.anim.ParamPadRig
import com.vibetoon.domain.project.ParamPadJson
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import com.vibetoon.domain.render.LayerTransform
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.8.8 (Бета): один 2D-контроллер - много слоёв с сеткой (рот из 6 слоёв: верхняя и нижняя губа, внутренняя часть,
 * кожа, верхние и нижние зубы). Один ключ узла хранит ΔV каждого слоя отдельно (своё число вершин), итог каждого слоя -
 * V_m = V_m0 + Σ w_k ΔV_mk; старт точки - внизу посередине; разреженные ключи слоя, удалённый слой / другая сетка,
 * Undo-неизменяемость, .tsproj (и чтение ранней однослойной записи), отсутствие выделений памяти в горячем пути.
 */
class Release088MultiMeshTest {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun kt(path: String) = file("src/main/java/com/vibetoon/$path").readText()
    private fun doc(path: String): String = (File("../docs/$path").takeIf { it.exists() } ?: File("docs/$path")).readText()

    /** Рот: слой -> число вершин (у каждого слоя своя сетка). */
    private val mouth = linkedMapOf(21 to 5, 22 to 7, 23 to 4, 24 to 9, 25 to 3, 26 to 6)

    /** Форма слоя [layer]: вершина k смещена на (a * (1 + layer % 5) + k * 0.001, -a). Слои различимы, вершины тоже. */
    private fun form(layer: Int, a: Float): FloatArray {
        val n = mouth.getValue(layer)
        return FloatArray(n * 2) { i -> if (i % 2 == 0) a * (1 + layer % 5) + (i / 2) * 0.001f * (if (a == 0f) 0f else 1f) else -a }
    }

    /** Контроллер рта «form» × «open» 3×3 со всеми шестью слоями. */
    private fun mouthPad(): ParamPad = ParamPad.create(1, "Рот", mouth.keys.toList(), "form", "open", 2, 2)

    /** ADD KEY в узле [n]: формы всех слоёв с амплитудой [a]. */
    private fun key(p: ParamPad, n: Int, a: Float): ParamPad {
        var q = p
        for ((l, c) in mouth) q = q.withShape(l, n, form(l, a), c)
        return q
    }

    private fun d(p: ParamPad, layer: Int, u: Float, v: Float) = ParamPadRig.deltaOf(p, layer, u, v, mouth.getValue(layer))

    // ================================================================ старт и привязка

    @Test fun newControllerStartsBottomMiddle() {
        val p = mouthPad()
        assertEquals(0.5f, p.x.value, 0f); assertEquals(0f, p.y.value, 0f)
        assertEquals(ParamPad.START_U, p.x.valueAt(0f), 0f); assertEquals(ParamPad.START_V, p.y.valueAt(0f), 0f)
        // нейтраль / закрыто - узел внизу посередине: первый ADD KEY ставится сразу в него
        assertEquals(p.node(1, 0), ParamPadMath.nodeAt(p, p.x.valueAt(0f), p.y.valueAt(0f)))
        val big = ParamPad.create(2, "Глаз", 3, xDiv = 4, yDiv = 4)
        assertEquals(big.node(2, 0), ParamPadMath.nodeAt(big, big.x.value, big.y.value))
        // нечётное число делений: точка всё равно внизу посередине (между узлами), ничего не ломается
        val odd = ParamPad.create(3, "x", 3, xDiv = 3, yDiv = 1)
        assertEquals(0.5f, odd.x.value, 0f); assertEquals(0f, odd.y.value, 0f)
    }

    @Test fun manyLayersBindInOrderWithoutDuplicates() {
        val p = mouthPad()
        assertEquals(listOf(21, 22, 23, 24, 25, 26), p.layers)
        assertEquals(21, p.layer)
        assertSame(p, p.withLayer(22))                      // уже привязан
        assertSame(p, p.withLayer(-1))
        val q = p.withLayer(30)
        assertEquals(30, q.layers.last()); assertEquals(7, q.targets.size)
        assertEquals(listOf(21, 23, 24, 25, 26, 30), q.withoutLayer(22).layers)
        var full = ParamPad.create(4, "много", (0 until ParamPad.MAX_LAYERS + 5).toList())
        assertEquals(ParamPad.MAX_LAYERS, full.targets.size)
        assertSame(full, full.withLayer(999))
        full = ParamPad.create(5, "дубли", listOf(3, 3, 4, -2, 4))
        assertEquals(listOf(3, 4), full.layers)
    }

    // ================================================================ один ключ - формы всех слоёв

    @Test fun oneKeyStoresEveryMeshSeparately() {
        val n = mouthPad().node(1, 2)   // открыт
        val p = key(mouthPad(), n, 0.2f)
        assertTrue(p.isKeyed(n)); assertEquals(1, p.keyedCount); assertEquals(6, p.layersKeyedAt(n))
        val shapes = p.keyShapes(n)
        assertEquals(mouth.keys.toList(), shapes.keys.toList())
        for ((l, c) in mouth) {
            assertEquals("слой $l", c * 2, shapes.getValue(l).size)
            assertTrue(p.target(l)!!.fits(c)); assertFalse(p.target(l)!!.fits(c + 1))
            // на узле - точно форма этого слоя
            assertArrayEquals(form(l, 0.2f), d(p, l, 0.5f, 1f), 1e-6f)
        }
        // другой узел без ключей - тот же единственный ключ (ближайший)
        for (l in mouth.keys) assertArrayEquals(form(l, 0.2f), d(p, l, 0f, 0f), 1e-6f)
    }

    @Test fun halfOpenMouthIsHalfForEveryLayerTogether() {
        var p = mouthPad()
        p = key(p, p.node(1, 0), 0f)       // нейтраль закрыт: формы нулевые (база)
        p = key(p, p.node(1, 2), 0.3f)     // нейтраль открыт
        val rig = ParamPadRig()
        val half = listOf(p.copy(y = p.y.copy(value = 0.5f)))
        for ((l, c) in mouth) {
            val open = form(l, 0.3f)
            val got = rig.delta(half, l, c, 0f)!!
            assertEquals(c * 2, got.size)
            for (k in got.indices) assertEquals("слой $l, $k", open[k] * 0.5f, got[k], 1e-6f)
            // четверть открытия - четверть формы: все слои согласованно, без накопления
            val q = d(p.copy(y = p.y.copy(value = 0.25f)), l, 0.5f, 0.25f)
            for (k in q.indices) assertEquals(open[k] * 0.25f, q[k], 1e-6f)
        }
    }

    @Test fun emotionGridNeutralSmileSadClosedHalfOpen() {
        // строки: закрыт / полуоткрыт / открыт; столбцы: грусть / нейтраль / улыбка - все 9 ключей у всех слоёв
        var p = mouthPad()
        val amp = Array(3) { iy -> FloatArray(3) { ix -> (ix - 1) * 0.1f + iy * 0.05f } }
        for (iy in 0..2) for (ix in 0..2) p = key(p, p.node(ix, iy), amp[iy][ix])
        assertEquals(9, p.keyedCount)
        // точно в узлах
        for (l in mouth.keys) for (iy in 0..2) for (ix in 0..2) {
            assertArrayEquals(form(l, amp[iy][ix]), d(p, l, ix / 2f, iy / 2f), 1e-6f)
        }
        // между улыбкой и нейтралью, между полуоткрытым и открытым - билинейно, у каждого слоя по его форме
        val u = 0.75f; val v = 0.8f
        val fx = 0.5f; val fy = 0.6f   // внутри ячейки (1..2, 1..2)
        for (l in mouth.keys) {
            val a00 = form(l, amp[1][1]); val a10 = form(l, amp[1][2]); val a01 = form(l, amp[2][1]); val a11 = form(l, amp[2][2])
            val got = d(p, l, u, v)
            for (k in got.indices) {
                val e = a00[k] * (1 - fx) * (1 - fy) + a10[k] * fx * (1 - fy) + a01[k] * (1 - fx) * fy + a11[k] * fx * fy
                assertEquals("слой $l, $k", e, got[k], 1e-5f)
            }
        }
    }

    @Test fun layerWithoutShapeInKeyUsesItsOwnNeighbours() {
        var p = mouthPad()
        val closed = p.node(1, 0); val open = p.node(1, 2); val smile = p.node(2, 2)
        p = key(p, closed, 0f); p = key(p, open, 0.3f)
        // улыбка записана только для губ (21) - зубы (25) в этом узле формы не имеют
        p = p.withShape(21, smile, form(21, 0.9f), 5)
        assertEquals(1, p.layersKeyedAt(smile)); assertTrue(p.isKeyed(smile))
        assertEquals(setOf(21), p.keyShapes(smile).keys)
        // губы в улыбке - точно улыбка; зубы - по своим ключам (столбец «нейтраль»), без провала к базе
        assertArrayEquals(form(21, 0.9f), d(p, 21, 1f, 1f), 1e-6f)
        assertArrayEquals(form(25, 0.3f), d(p, 25, 1f, 1f), 1e-6f)
        // слой, привязанный позже (без форм), не действует и не мешает остальным
        val later = p.withLayer(40)
        assertNull(ParamPadRig().delta(listOf(later), 40, 8, 0f))
        assertNotNull(ParamPadRig().delta(listOf(later), 21, 5, 0f))
    }

    @Test fun updatingOneLayerOnSameNodeKeepsOtherLayers() {
        var p = mouthPad()
        val n = p.node(1, 2)
        p = key(p, n, 0.2f)
        val before = p.keyShapes(n)
        // правка только верхних зубов (25) и повторный ADD KEY: обновилась форма зубов, остальные - те же массивы
        val q = p.withShape(25, n, form(25, 0.5f), 3)
        val after = q.keyShapes(n)
        assertArrayEquals(form(25, 0.5f), after.getValue(25), 0f)
        for (l in mouth.keys) if (l != 25) assertSame(before.getValue(l), after.getValue(l))
        // исходный объект не изменился (Undo хранит ссылки)
        assertArrayEquals(form(25, 0.2f), p.keyShapes(n).getValue(25), 0f)
        assertFalse(p == q)
    }

    @Test fun deleteKeyRemovesAllLayersAndUnbindDropsOnlyThatLayer() {
        var p = mouthPad()
        p = key(p, p.node(1, 0), 0f); p = key(p, p.node(1, 2), 0.3f)
        val noOpen = p.withoutNode(p.node(1, 2))
        assertFalse(noOpen.isKeyed(p.node(1, 2))); assertEquals(1, noOpen.keyedCount)
        for (t in noOpen.targets) assertNull(t.shape(p.node(1, 2)))
        assertSame(noOpen, noOpen.withoutNode(p.node(0, 0)))   // пустой узел - без изменений
        val noTeeth = p.withoutLayer(26)
        assertNull(noTeeth.target(26)); assertEquals(5, noTeeth.targets.size)
        assertEquals(2, noTeeth.keyedCount)
        assertNull(ParamPadRig().delta(listOf(noTeeth), 26, 6, 0f))
        assertArrayEquals(form(21, 0.3f), d(noTeeth, 21, 0.5f, 1f), 1e-6f)
    }

    @Test fun deletedLayerOrChangedMeshIsInertOthersKeepWorking() {
        var p = mouthPad()
        p = key(p, p.node(1, 2), 0.2f)
        val rig = ParamPadRig()
        // сетка нижней губы пересобрана (другое число вершин) - её формы не действуют, без падений
        assertNull(rig.delta(listOf(p), 22, 8, 0f))
        assertNull(rig.delta(listOf(p), 22, 0, 0f))
        // слой, которого нет в контроллере (удалён из проекта) - ничего
        assertNull(rig.delta(listOf(p), 99, 5, 0f))
        // остальные слои работают
        assertArrayEquals(form(23, 0.2f), rig.delta(listOf(p), 23, 4, 0f)!!, 1e-6f)
        // первая форма под новую сетку убирает старые формы только этого слоя
        val re = p.withShape(22, p.node(1, 0), FloatArray(16), 8)
        assertTrue(re.target(22)!!.fits(8)); assertEquals(1, re.target(22)!!.keyedCount)
        assertEquals(1, re.target(21)!!.keyedCount); assertEquals(2, re.keyedCount)
        // формы с NaN (повреждённый файл) не портят сетку
        val bad = p.withShape(24, p.node(1, 2), FloatArray(18) { if (it == 3) Float.NaN else 0.1f }, 9)
        assertTrue(rig.delta(listOf(bad), 24, 9, 0f)!!.all { it.isFinite() })
    }

    @Test fun twoControllersOnSharedLayersAddUp() {
        var mouthP = mouthPad(); mouthP = key(mouthP, mouthP.node(1, 0), 0.1f)
        // «Улыбка щёк» тоже двигает кожу (24): смещения двух контроллеров складываются
        var cheek = ParamPad.create(2, "Щёки", listOf(24, 50), "x", "-", 1, 0)
        cheek = cheek.withShape(24, 0, FloatArray(18) { 0.05f }, 9)
        val sum = ParamPadRig().delta(listOf(mouthP, cheek), 24, 9, 0f)!!
        val e = form(24, 0.1f)
        for (k in sum.indices) assertEquals(e[k] + 0.05f, sum[k], 1e-6f)
        val exp = ParamPadRig.sumOf(listOf(mouthP, cheek), 24, 9, 0f)!!
        assertArrayEquals(sum, exp, 1e-6f)
    }

    @Test fun regridMovesEveryLayerAndRefusesCollisions() {
        var p = mouthPad()
        p = key(p, p.node(1, 0), 0f); p = key(p, p.node(1, 2), 0.3f)
        p = p.withShape(21, p.node(2, 2), form(21, 0.9f), 5)
        val g = ParamPadMath.regrid(p, 4, 4)!!
        assertEquals(6, g.targets.size)
        for (l in mouth.keys) assertArrayEquals(form(l, 0.3f), g.target(l)!!.shape(g.node(2, 4)), 0f)
        assertArrayEquals(form(21, 0.9f), g.target(21)!!.shape(g.node(4, 4)), 0f)
        assertNull(g.target(25)!!.shape(g.node(4, 4)))
        // 4 -> 1 деление по X: столбцы 1 и 2 сливаются (у губ ключи в обоих) - отказ, ключи не теряются
        assertNull(ParamPadMath.regrid(p, 1, 2))
    }

    // ================================================================ .tsproj

    @Test fun manyLayersRoundTripThroughTsproj() {
        var p = mouthPad()
        p = key(p, p.node(1, 0), 0f); p = key(p, p.node(1, 2), 0.3f)
        p = p.withShape(21, p.node(2, 2), form(21, 0.9f), 5).withLinked(false).withLayer(77)
        val meta = ProjectMeta("p", "n", 100, 100, durationFrames = 48)
        val back = ProjectJson.decode(ProjectJson.encode(ProjectData(meta, paramPads = listOf(p)))).getOrThrow().paramPads
        assertEquals(listOf(p), back)
        val b = back[0]
        assertEquals(listOf(21, 22, 23, 24, 25, 26, 77), b.layers)
        assertFalse(b.linked); assertEquals(0.5f, b.x.value, 0f); assertEquals(0f, b.y.value, 0f)
        assertEquals(6, b.layersKeyedAt(b.node(1, 2))); assertEquals(1, b.layersKeyedAt(b.node(2, 2)))
        assertEquals(0, b.target(77)!!.keyedCount)
    }

    @Test fun earlySingleLayerRecordAndDamagedTargetsAreRead() {
        val axes = mapOf("x" to mapOf("d" to 2, "v" to 0.5), "y" to mapOf("d" to 2, "v" to 0.0))
        // ранняя запись: один слой «ly» / «vc» / «s»
        val old = ParamPadJson.fromJson(listOf(axes + mapOf("id" to 1, "n" to "Рот", "ly" to 7, "vc" to 2, "s" to mapOf("4" to listOf(0.1, 0.2, 0.3, 0.4)))))
        assertEquals(listOf(7), old[0].layers)
        assertArrayEquals(floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f), old[0].target(7)!!.shape(4), 1e-6f)
        // новая запись: повтор слоя, отрицательный слой, мусор и форма неверной длины пропускаются
        val raw = axes + mapOf("id" to 2, "t" to listOf(
            mapOf("ly" to 3, "vc" to 1, "s" to mapOf("0" to listOf(1.0, 2.0), "1" to listOf(1.0))),
            mapOf("ly" to 3, "vc" to 1), mapOf("ly" to -4), "мусор", mapOf("vc" to 2),
            mapOf("ly" to 5, "vc" to 1, "s" to mapOf("8" to listOf(0.5, Double.NaN)))))
        val p = ParamPadJson.fromJson(listOf(raw))[0]
        assertEquals(listOf(3, 5), p.layers)
        assertArrayEquals(floatArrayOf(1f, 2f), p.target(3)!!.shape(0), 0f)
        assertNull(p.target(3)!!.shape(1))
        assertArrayEquals(floatArrayOf(0.5f, 0f), p.target(5)!!.shape(8), 0f)
        // без слоёв - контроллер читается, но ни на что не действует
        val none = ParamPadJson.fromJson(listOf(axes + mapOf("id" to 3, "t" to emptyList<Any>())))[0]
        assertTrue(none.targets.isEmpty()); assertEquals(-1, none.layer)
    }

    // ================================================================ ADD KEY для всех слоёв сразу

    @Test fun editSetCapturesEveryBoundMeshAndRestoresAll() {
        val m1 = Mesh(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f), intArrayOf(0, 1, 2))
        val m2 = Mesh(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f), intArrayOf(0, 1, 2, 1, 3, 2))
        val base = HashMap<Int, LayerTransform>()
        val anim = Animation()
        val set = PadEditSet.capture(listOf(21 to m1, 25 to m2), base, anim)
        assertEquals(listOf(21, 25), set.refs.map { it.layer })
        assertNull(set.ref(99))
        // правка губ и зубов инструментами Mesh
        base[MeshMath.vertexId(21, 1)] = LayerTransform(dx = 0.1f)
        base[MeshMath.vertexId(25, 3)] = LayerTransform(dy = -0.2f)
        assertArrayEquals(floatArrayOf(0f, 0f, 0.1f, 0f, 0f, 0f), set.ref(21)!!.edit(0, false, base, anim), 1e-6f)
        assertArrayEquals(floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, -0.2f), set.ref(25)!!.edit(0, false, base, anim), 1e-6f)
        for (r in set.refs) r.restore(base, anim)
        assertTrue(base.isEmpty())
    }

    // ================================================================ производительность

    @Test fun noRecomputeWithoutChangesPerLayer() {
        var p = mouthPad(); p = key(p, p.node(1, 0), 0f); p = key(p, p.node(1, 2), 0.3f)
        val rig = ParamPadRig()
        val list = listOf(p)
        val bufs = mouth.map { (l, c) -> rig.delta(list, l, c, 0f)!! }
        val n = rig.computeCount
        repeat(50) { mouth.entries.forEachIndexed { i, (l, c) -> assertSame(bufs[i], rig.delta(list, l, c, 0f)) } }
        assertEquals(n, rig.computeCount)
        val moved = listOf(p.copy(y = p.y.copy(value = 0.5f)))
        mouth.entries.forEachIndexed { i, (l, c) -> assertSame(bufs[i], rig.delta(moved, l, c, 0f)) }
        assertEquals(n + mouth.size, rig.computeCount)
    }

    @Test fun hotPathDoesNotAllocateWithSixLayers() {
        val counts = mouth.keys.associateWith { 300 }
        var p = ParamPad.create(0, "Рот", mouth.keys.toList(), "form", "open", 2, 2)
        for (n in 0 until 9) for (l in mouth.keys) p = p.withShape(l, n, FloatArray(600) { it * 1e-4f + n + l }, 300)
        p = p.copy(x = p.x.withKey(0, 0f).withKey(60, 1f), y = p.y.withKey(0, 0f).withKey(60, 1f))
        val rig = ParamPadRig()
        val list = listOf(p)
        var f = 0f
        repeat(200) { for ((l, c) in counts) rig.delta(list, l, c, f); f += 0.1f }   // прогрев
        val tid = Thread.currentThread().id
        val allocated: () -> Long = runCatching {
            val bean = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
            val m = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
            m.isAccessible = true
            val g: () -> Long = { (m.invoke(bean, tid) as Long) }
            g.also { check(it() >= 0) }
        }.getOrElse { { -1L } }
        val layersArr = mouth.keys.toIntArray()
        val before = allocated()
        val c0 = rig.computeCount
        for (i in 0 until 1000) { for (l in layersArr) rig.delta(list, l, 300, f); f += 0.03f }
        assertTrue(rig.computeCount - c0 >= 5000)
        if (before >= 0) {
            val after = allocated()
            assertTrue("выделено ${after - before} байт", after - before < 64 * 1024)
        }
    }

    // ================================================================ редактор, переводы, документы

    @Test fun editorWiresManyLayersPerController() {
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("private var padEditRef: com.vibetoon.domain.anim.PadEditSet? = null"))
        assertTrue(vm.contains("private fun padMeshes(p: com.vibetoon.domain.anim.ParamPad): List<Pair<Int, Mesh>>"))
        assertTrue(vm.contains("padEditRef = com.vibetoon.domain.anim.PadEditSet.capture(ms, base, _animation.value)"))
        // 0.8.9: новый контроллер - набор параметров (CUSTOM = прежний «2D N» 3×3 внизу посередине)
        assertTrue(vm.contains("if (preset == com.vibetoon.domain.anim.PadPreset.CUSTOM) \"2D \${list.size + 1}\" else preset.shortName"))
        assertTrue(vm.contains("_pads.value = list + preset.create(id, name, bound)"))
        val add = vm.substring(vm.indexOf("    fun padAddKey(only: Int? = null) {"), vm.indexOf("    /** «Удалить ключ»: форма узла"))
        // 0.8.10: расчёт ключа - в PadStudio (общий код с тестами): все слои, форма каждого, возврат после снимка Undo
        val studio = kt("domain/anim/PadStudio.kt")
        assertTrue(studio.contains("for (c in ctx) {"))
        assertTrue(studio.contains("n = n.withShape(c.layer, spot.node, shape, count)"))
        assertTrue(studio.contains("ParamPadRig.deltaOf(p, c.layer, u0, v0, count)"))
        assertTrue(add.indexOf("checkpoint(\"pad-key\", force = true)") < add.indexOf("PadStudio.restore(b, base, _animation.value)"))
        assertTrue(vm.contains("replacePad(p.withoutNode(node))"))
        assertTrue(vm.contains("fun padToggleLayer(id: Int, layer: Int)"))
        assertTrue(vm.contains("fun padBindSelection(id: Int)"))
        assertFalse(vm.contains("fun padSetLayer("))
        val ui = kt("ui/ParamPadOverlay.kt")
        assertTrue(ui.contains("androidx.compose.material3.Checkbox(checked = on, onCheckedChange = { vm.padToggleLayer(p.id, id) })"))
        assertTrue(ui.contains("k < p.targets.size ->"))
        assertTrue(ui.contains("vm.padBindSelection(p.id)"))
    }

    @Test fun stringsTranslatedAndDocsDescribeManyLayers() {
        val table = kt("ui/i18n/I18nTable.kt")
        for (s in listOf("Слои с сеткой", "Привязать выделенные", "Отвязать", "Слой удалён", "не действует",
                "Привяжите слои с сеткой: ≡ → «Слои с сеткой»", "Слои контроллера удалены: контроллер не действует. ≡ → «Слои с сеткой»",
                "У привязанных слоёв нет сетки: создайте её в режиме Mesh («Авто-сетка»)", "Слоёв на контроллере уже максимум",
                "Среди выделенных нет новых слоёв с сеткой", "Слой отвязан: его формы удалены (Undo вернёт)")) {
            assertTrue(s, table.contains("\"$s\""))
        }
        for (t in listOf("Ключ формы добавлен: слоёв ", "Ключ узла обновлён: слоёв ", "Привязано слоёв с сеткой: ", "Слоёв с сеткой: ")) {
            // шаблоны хранятся как регулярные выражения: пробелы экранированы
            assertTrue(t, table.contains(t.replace(" ", "\\\\ ")))
        }
        for (d in listOf("CHANGELOG_RU.md", "RELEASE_NOTES_RU.md", "SPRINT_SETTINGS_RU.md", "testing/TESTING_GUIDE_RU.md")) {
            val text = doc(d)
            assertTrue(d, text.contains("несколько слоёв") && text.contains("внизу посередине"))
        }
    }
}
