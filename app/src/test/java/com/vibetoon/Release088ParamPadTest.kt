package com.vibetoon

import com.vibetoon.domain.anim.Animation
import com.vibetoon.domain.anim.AnimationTrack
import com.vibetoon.domain.anim.Keyframe
import com.vibetoon.domain.anim.Mesh
import com.vibetoon.domain.anim.MeshMath
import com.vibetoon.domain.anim.PadAxis
import com.vibetoon.domain.anim.PadEditRef
import com.vibetoon.domain.anim.PadKey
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
 * 0.8.8 (Бета): 2D-контроллер параметров - математика (3 шага интерполяции, нормированные веса, края), связь осей,
 * разреженные ключи, несколько контроллеров, ключи таймлайна, Undo-снимки, .tsproj, отсутствие выделений памяти в
 * горячем пути и подключение в редакторе (выключенная «Бета» = поведение 0.8.7).
 */
class Release088ParamPadTest {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun src(path: String) = file("src/main/$path").readText()
    private fun kt(path: String) = src("java/com/vibetoon/$path")
    private fun doc(path: String): String = (File("../docs/$path").takeIf { it.exists() } ?: File("docs/$path")).readText()
    private val vm by lazy { kt("ui/MainViewModel.kt") }

    private val count = 3   // три вершины - шесть чисел ΔV

    /** Форма: у всех вершин смещение (dx, dy). */
    private fun shape(dx: Float, dy: Float = 0f) = FloatArray(count * 2) { if (it % 2 == 0) dx else dy }

    /** Контроллер 3×3 узла (2 деления по осям) с ключами форм [keys] (узел -> dx). */
    private fun pad(keys: Map<Int, Float>, id: Int = 0, layer: Int = 7, xDiv: Int = 2, yDiv: Int = 2): ParamPad {
        var p = ParamPad.create(id, "Рот", layer, "form", "open", xDiv, yDiv)
        for ((n, dx) in keys) p = p.withShape(n, shape(dx, dx * 0.5f), count)
        return p
    }

    private fun dx(p: ParamPad, u: Float, v: Float) = ParamPadRig.deltaOf(p, u, v, count)[0]

    // ================================================================ интерполяция: 3 шага

    @Test fun noKeysGivesBaseMeshAndSingleKeyIsExactEverywhere() {
        val empty = pad(emptyMap())
        assertTrue(ParamPadRig.deltaOf(empty, 0.3f, 0.7f, count).all { it == 0f })
        assertNull(ParamPadRig().delta(listOf(empty), 7, count, 0f))
        val one = pad(mapOf(4 to 0.2f))   // только центр
        for (u in listOf(0f, 0.25f, 0.5f, 1f)) for (v in listOf(0f, 0.6f, 1f)) assertEquals(0.2f, dx(one, u, v), 1e-6f)
    }

    @Test fun exactValueAtKeyedNode() {
        val p = pad(mapOf(0 to 0.1f, 4 to 0.3f, 8 to -0.2f))
        assertEquals(0.1f, dx(p, 0f, 0f), 0f)
        assertEquals(0.3f, dx(p, 0.5f, 0.5f), 0f)
        assertEquals(-0.2f, dx(p, 1f, 1f), 0f)
        // погрешность float рядом с узлом считается узлом
        assertEquals(0.3f, dx(p, 0.5f + 1e-6f, 0.5f - 1e-6f), 1e-6f)
    }

    @Test fun bilinearInsideFullyKeyedCell() {
        // ячейка (0..1, 0..1) в делениях: узлы 0, 1, 3, 4
        val p = pad(mapOf(0 to 0f, 1 to 0.4f, 3 to 0.2f, 4 to 1f))
        assertEquals((0f + 0.4f + 0.2f + 1f) / 4f, dx(p, 0.25f, 0.25f), 1e-6f)
        // на ребре - линейно между двумя углами
        assertEquals(0.1f, dx(p, 0.125f, 0f), 1e-6f)
        val u = 0.1f; val v = 0.4f; val fx = u * 2; val fy = v * 2
        val expect = (1 - fx) * (1 - fy) * 0f + fx * (1 - fy) * 0.4f + (1 - fx) * fy * 0.2f + fx * fy * 1f
        assertEquals(expect, dx(p, u, v), 1e-5f)
    }

    @Test fun mouthOpenHalfIsExactlyHalfAndNeverAccumulates() {
        // рот: форма × открытие; закрыт (v=0) - без ключа = исходная сетка, открыт (v=1) - ключ
        var p = ParamPad.create(1, "Рот", 7, "form", "open", 2, 2)
        p = p.withShape(p.node(1, 0), shape(0f), count).withShape(p.node(1, 2), shape(0.3f, -0.1f), count)
        val rig = ParamPadRig()
        val v0 = floatArrayOf(0.01f, 0.02f, 0.03f, 0.04f, 0.05f, 0.06f)
        val p1 = p.copy(x = p.x.copy(value = 0.5f), y = p.y.copy(value = 0.5f))
        repeat(50) {
            val d = rig.delta(listOf(p1), 7, count, 0f)!!
            val v = FloatArray(6) { v0[it] + d[it] }   // V = V0 + ΔV - каждый раз от V0
            assertEquals(0.01f + 0.15f, v[0], 1e-6f)
            assertEquals(0.02f - 0.05f, v[1], 1e-6f)
        }
    }

    @Test fun sparseKeysAreSymmetricNormalizedAndClamped() {
        val p = pad(mapOf(0 to 0f, 8 to 1f))   // только диагональ
        // (1, 0) и (0, 1) равноудалены от обоих ключей - ровно середина, а не «первая ось»
        assertEquals(0.5f, dx(p, 1f, 0f), 1e-6f)
        assertEquals(0.5f, dx(p, 0f, 1f), 1e-6f)
        val w = FloatArray(ParamPad.MAX_NODES)
        val keyed = BooleanArray(9) { it == 0 || it == 8 || it == 5 }
        val rnd = java.util.Random(88)
        repeat(2000) {
            val u = rnd.nextFloat() * 3f - 1f; val v = rnd.nextFloat() * 3f - 1f
            assertTrue(ParamPadMath.weights(3, 3, keyed, u, v, w))
            var sum = 0f
            for (i in 0 until 9) { assertTrue(w[i] >= 0f && !w[i].isNaN()); if (!keyed[i]) assertEquals(0f, w[i], 0f); sum += w[i] }
            assertEquals(1f, sum, 1e-5f)
        }
        // NaN и бесконечность - зажаты, без деления на ноль
        for (bad in listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)) {
            assertTrue(ParamPadMath.weights(3, 3, keyed, bad, bad, w))
            assertEquals(1f, w.take(9).sum(), 1e-5f)
        }
    }

    @Test fun outOfRangeEqualsEdge() {
        val p = pad(mapOf(0 to 0.1f, 2 to 0.5f, 6 to -0.3f, 8 to 0.9f))
        assertEquals(dx(p, 0f, 0f), dx(p, -3f, -1f), 0f)
        assertEquals(dx(p, 1f, 1f), dx(p, 5f, 2f), 0f)
        assertEquals(dx(p, 1f, 0.3f), dx(p, 1.7f, 0.3f), 0f)
    }

    @Test fun interpolationIsContinuous() {
        val p = pad(mapOf(0 to 0.1f, 2 to 0.5f, 4 to -0.4f, 7 to 0.9f))
        val rnd = java.util.Random(7)
        repeat(3000) {
            val u = rnd.nextFloat(); val v = rnd.nextFloat()
            val a = dx(p, u, v); val b = dx(p, (u + 1e-3f).coerceAtMost(1f), v); val c = dx(p, u, (v + 1e-3f).coerceAtMost(1f))
            assertTrue("скачок в ($u, $v)", kotlin.math.abs(a - b) < 0.01f && kotlin.math.abs(a - c) < 0.01f)
        }
    }

    @Test fun singleAxisControllerWorks() {
        // Y = 0 делений: одна ось (например моргание), узлы 0..2 по X
        var p = ParamPad.create(2, "Моргание", 7, "blink", "-", 2, 0)
        assertEquals(3, p.nodeCount)
        p = p.withShape(0, shape(0f), count).withShape(2, shape(1f), count)
        assertEquals(0.5f, dx(p, 0.5f, 0.9f), 1e-6f)
        assertEquals(0.25f, dx(p, 0.25f, 0f), 1e-6f)
    }

    // ================================================================ связь осей

    @Test fun linkToggleKeepsKeysShapesAndValues() {
        val base = pad(mapOf(0 to 0.1f, 4 to 0.3f)).let {
            it.copy(x = it.x.withKey(0, 0.2f).withKey(10, 0.8f), y = it.y.copy(value = 0.6f))
        }
        val un = base.withLinked(false)
        assertFalse(un.linked)
        assertSame(base.x, un.x); assertSame(base.y, un.y); assertSame(base.targets, un.targets)
        val back = un.withLinked(true)
        assertEquals(base, back)
        for (f in listOf(0f, 3f, 10f)) assertEquals(base.x.valueAt(f), back.x.valueAt(f), 0f)
        assertEquals(dx(base, 0.25f, 0.6f), dx(un, 0.25f, 0.6f), 0f)
        assertSame(base, base.withLinked(true))
    }

    @Test fun unlinkedSliderEditsOnlyItsAxis() {
        val p = pad(mapOf(4 to 0.3f)).withLinked(false)
        val moved = p.copy(x = p.x.copy(value = 0.9f))
        assertSame(p.y, moved.y)
        // VM: ползунок оси передаёт null для другой оси, null - ось не трогается
        assertTrue(vm.contains("fun padDrag(u: Float?, v: Float?, end: Boolean)"))
        assertTrue(vm.contains("if (nv == null) return a"))
        val ui = kt("ui/ParamPadOverlay.kt")
        assertTrue(ui.contains("vm.padDrag(nv, null, false) else vm.padDrag(null, nv, false)"))
        assertTrue(ui.contains("Icons.Default.Link else Icons.Default.LinkOff"))
        assertTrue(vm.contains("checkpoint(\"pad-link\", force = true)"))
    }

    // ================================================================ несколько контроллеров

    @Test fun controllersOnOneLayerAddUpAndOthersAreIgnored() {
        val mouth = pad(mapOf(0 to 0.2f), id = 0)
        val eye = pad(mapOf(0 to 0.05f), id = 1)
        val other = pad(mapOf(0 to 9f), id = 2, layer = 8)
        val wrongMesh = ParamPad.create(3, "Глаз П", 7).withShape(0, FloatArray(10) { 5f }, 5)
        val rig = ParamPadRig()
        val d = rig.delta(listOf(mouth, eye, other, wrongMesh), 7, count, 0f)!!
        assertEquals(0.25f, d[0], 1e-6f)
        assertEquals(9f, rig.delta(listOf(mouth, other), 8, count, 0f)!![0], 0f)
        assertNull(rig.delta(listOf(wrongMesh), 7, count, 0f))
        assertNull(rig.delta(listOf(mouth), 99, count, 0f))   // слой удалён / не привязан - контроллер не действует
        assertNull(rig.delta(listOf(ParamPad.create(4, "x", -1)), -1, count, 0f))
        val sum = ParamPadRig.sumOf(listOf(mouth, eye, other), 7, count, 0f)!!
        assertEquals(0.25f, sum[0], 1e-6f)
    }

    @Test fun firstShapeForNewMeshDropsStaleShapes() {
        val p = pad(mapOf(0 to 0.1f, 1 to 0.2f))
        assertTrue(p.fits(count)); assertFalse(p.fits(4))
        val q = p.withShape(2, FloatArray(8), 4)
        assertEquals(1, q.keyedCount); assertEquals(4, q.vertexCount)
        // старый объект не изменился (история Undo хранит ссылки)
        assertEquals(2, p.keyedCount); assertEquals(count, p.vertexCount)
        val del = p.withShape(0, null, count)
        assertFalse(del.isKeyed(0)); assertTrue(p.isKeyed(0)); assertEquals(count, del.vertexCount)
    }

    // ================================================================ ключи таймлайна

    @Test fun timelineKeysAreSmoothMonotoneAndHold() {
        var a = PadAxis("open", 2, value = 0.3f)
        assertEquals(0.3f, a.valueAt(5f), 0f)
        a = a.withKey(10, 0f).withKey(0, 0.2f).withKey(20, 1f).withKey(10, 0.5f)
        assertEquals(listOf(0, 10, 20), a.keys.map { it.frame })
        assertEquals(0.5f, a.keyAt(10)!!.value, 0f)
        assertEquals(0.2f, a.valueAt(-4f), 0f)
        assertEquals(1f, a.valueAt(99f), 0f)
        assertEquals(0.5f, a.valueAt(10f), 1e-6f)
        var prev = -1f
        var f = 0f
        while (f <= 20f) {   // монотонно растёт, без выбросов, дробные кадры
            val v = a.valueAt(f)
            assertTrue(v >= prev - 1e-6f && v in 0f..1f)
            prev = v; f += 0.25f
        }
        val two = PadAxis("x", 2, keys = listOf(PadKey(0, 0f), PadKey(10, 1f)))
        assertEquals(0.5f, two.valueAt(5f), 1e-6f)   // симметрично: середина - ровно половина
        assertTrue(two.valueAt(1f) < 0.1f)            // плавный старт
        val bad = PadAxis("x", 2, keys = listOf(PadKey(0, 0f), PadKey(5, 1f), PadKey(10, 0f)))
        for (i in 0..100) assertTrue(bad.valueAt(i / 10f) in 0f..1f)
        assertEquals(1, a.withoutKey(10).withoutKey(0).keys.size)
    }

    // ================================================================ деления

    @Test fun regridKeepsKeysAtSamePositionsAndRefusesCollisions() {
        val p = pad(mapOf(0 to 0.1f, 2 to 0.2f, 8 to 0.3f))   // углы и середина нижнего края... 2 = (2,0)
        val g = ParamPadMath.regrid(p, 4, 4)!!
        assertEquals(25, g.nodeCount)
        assertEquals(0.1f, dx(g, 0f, 0f), 0f); assertEquals(0.2f, dx(g, 1f, 0f), 0f); assertEquals(0.3f, dx(g, 1f, 1f), 0f)
        val q = pad(mapOf(1 to 0.1f, 2 to 0.2f))
        assertNull(ParamPadMath.regrid(q, 1, 2))   // узлы 0.5 и 1 по X попали бы в один
        assertSame(p, ParamPadMath.regrid(p, 2, 2))
    }

    // ================================================================ .tsproj

    @Test fun padsRoundTripThroughTsproj() {
        val p = pad(mapOf(0 to 0.1f, 4 to -0.25f)).let {
            it.copy(name = "Глаз Л", x = it.x.copy(labels = listOf("лево", "", "право")).withKey(3, 0.25f).withKey(12, 1f), linked = false)
        }
        val q = pad(mapOf(8 to 0.5f), id = 5, layer = 9)
        val meta = ProjectMeta("p", "n", 100, 100, durationFrames = 48)
        val text = ProjectJson.encode(ProjectData(meta, paramPads = listOf(p, q)))
        assertTrue(Regex("\"paramPads\"\\s*:").containsMatchIn(text))
        val back = ProjectJson.decode(text).getOrThrow().paramPads
        assertEquals(listOf(p, q), back)
        assertFalse(back[0].linked); assertEquals(7, back[0].layer); assertEquals("лево", back[0].x.label(0))
        // проект без контроллеров - ключа нет, старые файлы читаются как раньше
        assertFalse(ProjectJson.encode(ProjectData(meta)).contains("paramPads"))
        assertTrue(ProjectJson.decode(ProjectJson.encode(ProjectData(meta))).getOrThrow().paramPads.isEmpty())
    }

    @Test fun damagedPadJsonIsSanitized() {
        val raw = listOf(
            mapOf("id" to 1, "n" to "a\nb", "ly" to 3, "vc" to 2, "x" to mapOf("n" to "x", "d" to 99, "v" to 7.0, "k" to listOf(5.0, 2.0, -1.0, 0.5, 2.0, 0.3)),
                "y" to mapOf("n" to "", "d" to -3), "s" to mapOf("0" to listOf(0.1, Double.NaN, 0.2, 0.3), "1" to listOf(1.0), "999" to listOf(1.0, 1.0, 1.0, 1.0))),
            mapOf("id" to 1, "x" to mapOf("d" to 2), "y" to mapOf("d" to 2)),   // повтор id
            mapOf("id" to 2)                                                    // без осей
        )
        val out = ParamPadJson.fromJson(raw)
        assertEquals(1, out.size)
        val p = out[0]
        assertEquals("a b", p.name); assertEquals(ParamPad.MAX_DIV, p.x.divisions); assertEquals(0, p.y.divisions); assertEquals("Y", p.y.name)
        assertEquals(1f, p.x.value, 0f)
        assertEquals(listOf(PadKey(2, 0.3f), PadKey(5, 1f)), p.x.keys)
        assertArrayEquals(floatArrayOf(0.1f, 0f, 0.2f, 0.3f), p.shape(0), 0f)
        assertNull(p.shape(1))
        assertTrue(ParamPadJson.fromJson("мусор").isEmpty())
    }

    // ================================================================ ADD KEY: правка переносится в форму

    @Test fun editRefMovesEditIntoShapeAndRestoresLayer() {
        val layer = 7
        val mesh = Mesh(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f), intArrayOf(0, 1, 2))
        val base = HashMap<Int, LayerTransform>()
        base[MeshMath.vertexId(layer, 1)] = LayerTransform(dx = 0.05f)
        base[MeshMath.vertexId(8, 0)] = LayerTransform(dx = 0.5f)   // другой слой не трогается
        var anim = Animation()
        val ref = PadEditRef.capture(layer, mesh, base, anim)
        // правка инструментами: FX выкл - base, FX вкл - ключи вершин
        base[MeshMath.vertexId(layer, 0)] = LayerTransform(dx = 0.1f, dy = -0.2f)
        anim = anim.copy(tracks = anim.tracks + (MeshMath.vertexId(layer, 2) to AnimationTrack(MeshMath.vertexId(layer, 2), listOf(Keyframe.of(0, LayerTransform(dx = 0.3f))))))
        val e = ref.edit(0, true, base, anim)
        assertArrayEquals(floatArrayOf(0.1f, -0.2f, 0f, 0f, 0.3f, 0f), e, 1e-6f)
        assertArrayEquals(floatArrayOf(0.1f, -0.2f, 0f, 0f, 0f, 0f), ref.edit(0, false, base, anim), 1e-6f)
        val restored = ref.restore(base, anim)
        assertNull(base[MeshMath.vertexId(layer, 0)])
        assertEquals(0.05f, base[MeshMath.vertexId(layer, 1)]!!.dx, 0f)
        assertEquals(0.5f, base[MeshMath.vertexId(8, 0)]!!.dx, 0f)
        assertNull(restored.tracks[MeshMath.vertexId(layer, 2)])
        assertTrue(ref.edit(0, true, base, restored).all { it == 0f })
        // повтор ADD KEY на том же узле: форма = видимая на узле + новая правка (обновляется, не удваивается)
        var p = ParamPad.create(0, "Рот", layer).withShape(4, e, 3)
        val shown = ParamPadRig.deltaOf(p, 0.5f, 0.5f, 3)
        p = p.withShape(4, FloatArray(6) { shown[it] + if (it == 0) 0.01f else 0f }, 3)
        assertEquals(0.11f, p.shape(4)!![0], 1e-6f)
    }

    // ================================================================ производительность

    @Test fun noRecomputeWithoutChangesAndBuffersAreReused() {
        val rig = ParamPadRig()
        val p = pad(mapOf(0 to 0.1f, 4 to 0.3f, 8 to 0.7f))
        val list = listOf(p)
        val a = rig.delta(list, 7, count, 0f)!!
        val n = rig.computeCount
        val st = rig.stamp(7)
        repeat(100) { assertSame(a, rig.delta(list, 7, count, 0f)) }
        assertEquals(n, rig.computeCount); assertEquals(st, rig.stamp(7))
        val moved = listOf(p.copy(x = p.x.copy(value = 0.3f)))
        assertSame(a, rig.delta(moved, 7, count, 0f))   // тот же буфер, новое содержимое
        assertEquals(n + 1, rig.computeCount); assertTrue(rig.stamp(7) != st)
    }

    @Test fun hotPathDoesNotAllocate() {
        val big = 400
        var p = ParamPad.create(0, "Рот", 7, "form", "open", 4, 4)
        for (n in listOf(0, 6, 12, 18, 24, 3)) p = p.withShape(n, FloatArray(big * 2) { it * 1e-4f + n }, big)
        // ось с ключами таймлайна: каждый кадр - новое значение, пересчёт в те же буферы
        p = p.copy(x = p.x.withKey(0, 0f).withKey(50, 1f).withKey(100, 0.2f), y = p.y.withKey(0, 1f).withKey(100, 0f))
        val rig = ParamPadRig()
        val list = listOf(p)
        repeat(300) { rig.delta(list, 7, big, it.toFloat()) }   // прогрев
        // счётчик выделений потока через рефлексию (в android.jar для unit-тестов нет java.lang.management)
        val tid = Thread.currentThread().id
        val allocated: () -> Long = runCatching {
            val bean = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
            val m = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
            m.isAccessible = true
            val f: () -> Long = { (m.invoke(bean, tid) as Long) }
            f.also { check(it() >= 0) }
        }.getOrElse { { -1L } }
        val before = allocated()
        val c0 = rig.computeCount
        var f = 0f
        repeat(2000) { rig.delta(list, 7, big, f); f += 0.05f }
        assertTrue(rig.computeCount - c0 >= 1900)
        if (before >= 0) {
            val after = allocated()
            assertTrue("выделено ${after - before} байт", after - before < 64 * 1024)
        }
    }

    // ================================================================ подключение в редакторе

    @Test fun betaToggleOffKeepsEditorAs087() {
        // 0.8.14: ΔV складывается поверх пинов (PadPins.compose); выключенная «Бета» или нет контроллеров - как в 0.8.7
        assertTrue(vm.contains("val pad = _padBeta.value && _pads.value.isNotEmpty()"))
        assertTrue(vm.contains("return if (pad) withPadDelta(id, m, frame, pinned) else pinned"))
        assertTrue(vm.contains("val padsExp = if (_padBeta.value) _pads.value else emptyList()"))
        assertTrue(vm.contains("if (padsExp.isNotEmpty()) com.vibetoon.domain.anim.ParamPadRig.sumOf(padsExp, lid, m.count, mf.toFloat())"))
        assertTrue(vm.contains("_padBeta.value && _pads.value.isNotEmpty() && padRig.delta("))
        val ui = kt("ui/ParamPadOverlay.kt")
        assertTrue(ui.contains("if (!beta || !open) return"))
        assertFalse(ui.contains("import android."))
        val shell = kt("ui/shell/EditorShell.kt")
        assertTrue(shell.contains("if (padBeta) {"))
        val settings = kt("ui/shell/SettingsDialog.kt")
        assertTrue(settings.contains("\"2D Parameter Controller (Beta)\" to \"2D-контроллер параметров (Бета)\""))
        assertTrue(settings.contains("st.saveParamPadBeta(); vm?.setPadBeta(it)"))
        assertEquals("beta_param_pad", ParamPad.PREF)
        assertTrue(kt("ui/theme/AppTheme.kt").contains("paramPadBeta = p.getBoolean(com.vibetoon.domain.anim.ParamPad.PREF, false)"))
        // модуль расчёта без Android
        for (f in listOf("domain/anim/ParamPad.kt", "domain/project/ParamPadJson.kt")) assertFalse(f, kt(f).contains("import android"))
    }

    @Test fun undoSnapshotSaveLoadAndDeletedLayerWired() {
        assertTrue(vm.contains("pads = _pads.value, markers = _markers.value"))
        assertTrue(vm.contains("snap.pads?.let { _pads.value = it"))
        assertTrue(vm.contains("paramPads = _pads.value,"))
        assertTrue(vm.contains("_pads.value = data.paramPads"))
        assertTrue(vm.contains("stackOrder, background, meshCells, drafts, markers, markerNames).copyPads(pads)"))
        for (k in listOf("checkpoint(\"pad-key\", force = true)", "checkpoint(\"pad-unkey\", force = true)", "checkpoint(\"pad-move-\${p.id}\")",
                "checkpoint(\"pad-tkey\", force = true)", "checkpoint(\"pad-axes\", force = true)", "checkpoint(\"pad-layer\", force = true)")) {
            assertTrue(k, vm.contains(k))
        }
        assertTrue(vm.contains("Слои контроллера удалены: контроллер не действует"))
        assertTrue(vm.contains("У слоя нет сетки: создайте её в режиме Mesh («Авто-сетка»)"))
        // перетаскивание вершины слоя с формами вычитает добавку контроллера (вершина под пальцем)
        assertTrue(vm.contains("if (!pinLayers[t].isNullOrEmpty() || padTouches(t, m)) {"))
    }

    @Test fun newStringsTranslatedAndDocsMarkedBeta() {
        val table = kt("ui/i18n/I18nTable.kt")
        for (s in listOf("2D-контроллер параметров (Бета)", "Новый контроллер", "Оси и деления…", "Слои с сеткой…", "Удалить ключ",
                "Привязать выделенные", "2D-контроллер β")) assertTrue(s, table.contains("\"$s\""))
        for (path in listOf("res/values-en/strings.xml", "res/values-zh-rCN/strings.xml", "res/values-ja/strings.xml")) {
            assertTrue(path, src(path).contains("ui_2d_parameter_controller_beta"))
        }
        for (d in listOf("CHANGELOG_RU.md", "RELEASE_NOTES_RU.md", "SPRINT_SETTINGS_RU.md", "testing/TESTING_GUIDE_RU.md")) {
            val t = doc(d)
            assertTrue(d, t.contains("0.8.8") && t.contains("Бета") && t.contains("2D-контроллер"))
        }
        assertTrue(doc("testing/TESTING_GUIDE_RU.md").contains("## 143. 0.8.8"))
        assertTrue(doc("CHANGELOG_RU.md").contains("Резервная копия вручную"))
        val gradle = file("build.gradle.kts").readText()
        // 0.8.9 - исправления 2D-контроллера поверх 0.8.8: версия 0.8.8 или новее
        assertTrue(Regex("versionName = \"0\\.(8\\.([89]|[12]\\d)|9\\.\\d+)\"").containsMatchIn(gradle))   // 0.8.8 или новее
        assertTrue(Regex("versionCode = (8[89]|9\\d|\\d{3,})\\b").containsMatchIn(gradle))
    }
}
