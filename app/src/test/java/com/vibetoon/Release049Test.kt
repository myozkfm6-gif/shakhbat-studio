package com.vibetoon

import com.vibetoon.domain.anim.BoneLayers
import com.vibetoon.domain.anim.Curve
import com.vibetoon.domain.anim.CurveNode
import com.vibetoon.domain.anim.PerspectiveMath
import com.vibetoon.domain.anim.UserCurves
import com.vibetoon.domain.render.LayerDeformInverse
import com.vibetoon.domain.render.SceneData
import com.vibetoon.domain.ui.LayerPanelAudio
import com.vibetoon.domain.ui.QuickClear
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 0.4.9: штрих на деформированном слое (Warp / Mesh / кости / перспектива) ложится под перо, звук в списке слоёв и
 * верхняя корзина (звук, кости), удаление костей чистит скининг, предел узлов своих кривых.
 */
class Release049Test {

    // ---------- помощники ----------

    /** Сетка n x n ячеек на квадрате слоя: вершины (u, v, dx, dy) и треугольники (по два на ячейку). */
    private fun grid(n: Int, offset: (Int, Int) -> Pair<Float, Float> = { _, _ -> 0f to 0f }): Pair<FloatArray, IntArray> {
        val verts = FloatArray((n + 1) * (n + 1) * 4)
        for (j in 0..n) for (i in 0..n) {
            val k = (j * (n + 1) + i) * 4
            val (dx, dy) = offset(i, j)
            verts[k] = i / n.toFloat(); verts[k + 1] = j / n.toFloat(); verts[k + 2] = dx; verts[k + 3] = dy
        }
        val tris = ArrayList<Int>()
        for (j in 0 until n) for (i in 0 until n) {
            val a = j * (n + 1) + i; val b = a + 1; val c = a + n + 1; val d = c + 1
            tris += listOf(a, b, d, a, d, c)
        }
        return verts to tris.toIntArray()
    }

    /** Прямое отображение сетки, как в шейдере: точка (u, v) -> показанная точка (барицентрика в своём треугольнике). */
    private fun meshForward(verts: FloatArray, tris: IntArray, u: Float, v: Float): FloatArray {
        for (t in 0 until tris.size / 3) {
            val a = tris[t * 3]; val b = tris[t * 3 + 1]; val c = tris[t * 3 + 2]
            val ax = verts[a * 4]; val ay = verts[a * 4 + 1]; val bx = verts[b * 4]; val by = verts[b * 4 + 1]
            val cx = verts[c * 4]; val cy = verts[c * 4 + 1]
            val det = (by - cy) * (ax - cx) + (cx - bx) * (ay - cy)
            val wa = ((by - cy) * (u - cx) + (cx - bx) * (v - cy)) / det
            val wb = ((cy - ay) * (u - cx) + (ax - cx) * (v - cy)) / det
            val wc = 1f - wa - wb
            if (wa >= -1e-5f && wb >= -1e-5f && wc >= -1e-5f) {
                fun px(k: Int) = verts[k * 4] + verts[k * 4 + 2]
                fun py(k: Int) = verts[k * 4 + 1] + verts[k * 4 + 3]
                return floatArrayOf(wa * px(a) + wb * px(b) + wc * px(c), wa * py(a) + wb * py(b) + wc * py(c))
            }
        }
        error("точка вне сетки")
    }

    /** Рамка слоя на холсте: квадрат size, повёрнутый на deg и сдвинутый в (tx, ty) - персонаж после трансформации. */
    private fun quad(size: Float, deg: Double, tx: Float, ty: Float): FloatArray {
        val c = cos(Math.toRadians(deg)).toFloat(); val s = sin(Math.toRadians(deg)).toFloat()
        fun p(u: Float, v: Float) = floatArrayOf(tx + (u * c - v * s) * size, ty + (u * s + v * c) * size)
        return p(0f, 0f) + p(1f, 0f) + p(1f, 1f) + p(0f, 1f)
    }
    private fun onQuad(q: FloatArray, u: Float, v: Float) =
        floatArrayOf(q[0] + (q[2] - q[0]) * u + (q[6] - q[0]) * v, q[1] + (q[3] - q[1]) * u + (q[7] - q[1]) * v)

    private fun near(msg: String, ex: Float, ey: Float, a: FloatArray?, tol: Float = 2e-3f) {
        assertNotNull(msg, a)
        assertTrue("$msg: ожидалось ($ex, $ey), получено (${a!![0]}, ${a[1]})", abs(a[0] - ex) <= tol && abs(a[1] - ey) <= tol)
    }

    private val warpOff = FloatArray(32).also { w ->
        // смещения контрольных точек Warp 4x4 (доли квадрата): центр тянут вправо-вниз, угол - вверх
        w[(1 * 4 + 1) * 2] = 0.12f; w[(1 * 4 + 1) * 2 + 1] = 0.08f
        w[(2 * 4 + 2) * 2] = 0.10f; w[(2 * 4 + 2) * 2 + 1] = -0.06f
        w[(0 * 4 + 3) * 2 + 1] = -0.10f
        w[(3 * 4 + 0) * 2] = -0.05f
    }

    // ---------- 1. обратная деформация ----------

    @Test fun perspectiveIsInvertedExactly() {
        val off = floatArrayOf(0.05f, 0.02f, -0.08f, 0.04f, 0.10f, -0.05f, -0.03f, 0.07f)
        val m = PerspectiveMath.matrix(off)
        val inv = LayerDeformInverse.forData(persp = m)!!
        assertTrue(inv.deformsPerspective)
        for (u in listOf(0f, 0.25f, 0.5f, 0.9f, 1f)) for (v in listOf(0f, 0.3f, 0.75f, 1f)) {
            val (x, y) = PerspectiveMath.apply(m, u, v)
            near("перспектива ($u, $v)", u, v, inv.base(x, y))
        }
    }

    @Test fun invert3GivesIdentityAndRejectsSingular() {
        val m = floatArrayOf(2f, 0.5f, 0.01f, -0.3f, 1.5f, 0.02f, 4f, -2f, 1f)
        val r = LayerDeformInverse.invert3(m)!!
        for (col in 0 until 3) for (row in 0 until 3) {
            var s = 0f
            for (k in 0 until 3) s += m[k * 3 + row] * r[col * 3 + k]
            assertEquals("M*M^-1 [$row,$col]", if (row == col) 1f else 0f, s, 1e-4f)
        }
        assertNull(LayerDeformInverse.invert3(floatArrayOf(1f, 2f, 3f, 2f, 4f, 6f, 0f, 1f, 1f)))
    }

    @Test fun meshPointUnderThePenMapsBackToTheSamePixel() {
        // центр сетки сильно сдвинут (кости / Mesh / плотный Warp - всё приходит сюда же как сетка)
        val (verts, tris) = grid(4) { i, j -> if (i in 1..3 && j in 1..3) (0.08f * (2 - abs(i - 2))) to (-0.06f * (2 - abs(j - 2))) else 0f to 0f }
        val inv = LayerDeformInverse.forData(meshVerts = verts, meshTris = tris)!!
        assertTrue(inv.deformsMesh)
        for (u in listOf(0.05f, 0.3f, 0.5f, 0.62f, 0.95f)) for (v in listOf(0.1f, 0.45f, 0.5f, 0.8f)) {
            val shown = meshForward(verts, tris, u, v)
            near("сетка ($u, $v)", u, v, inv.base(shown[0], shown[1]))
        }
    }

    @Test fun oldAffineMappingWasOffOnADeformedMesh() {
        // регрессия «штрих уезжает от пера»: без обращения сетки точка уходила на величину деформации
        val (verts, tris) = grid(2) { i, j -> if (i == 1 && j == 1) 0.2f to 0.15f else 0f to 0f }
        val shown = meshForward(verts, tris, 0.5f, 0.5f)
        assertTrue("раньше: показанная точка != пиксель картинки", abs(shown[0] - 0.5f) > 0.1f)
        near("теперь: центр", 0.5f, 0.5f, LayerDeformInverse.forData(meshVerts = verts, meshTris = tris)!!.base(shown[0], shown[1]))
    }

    @Test fun strokeContinuesJustOutsideTheMesh() {
        val (verts, tris) = grid(3) { i, j -> if (i == 1 && j == 1) 0.05f to 0.05f else 0f to 0f }
        val inv = LayerDeformInverse.forData(meshVerts = verts, meshTris = tris)!!
        // край сетки не сдвинут - продолжение ближайшего треугольника даёт ту же точку, без скачка в (0,0)
        near("слева от края", -0.04f, 0.5f, inv.base(-0.04f, 0.5f), 3e-3f)
        near("ниже края", 0.8f, 1.05f, inv.base(0.8f, 1.05f), 3e-3f)
    }

    @Test fun cubicWarpIsInvertedByNewton() {
        val inv = LayerDeformInverse.forData(warp = warpOff)!!
        assertTrue(inv.deformsWarp)
        val out = FloatArray(6)
        for (u in listOf(0f, 0.2f, 0.5f, 0.7f, 1f)) for (v in listOf(0f, 0.35f, 0.5f, 0.9f, 1f)) {
            LayerDeformInverse.warpEval(u, v, warpOff, out)
            near("Warp ($u, $v)", u, v, inv.base(out[0], out[1]))
        }
    }

    @Test fun warpEvalJacobianMatchesFiniteDifference() {
        val out = FloatArray(6); val a = FloatArray(6); val b = FloatArray(6)
        val d = 1e-3f
        LayerDeformInverse.warpEval(0.4f, 0.6f, warpOff, out)
        LayerDeformInverse.warpEval(0.4f + d, 0.6f, warpOff, a); LayerDeformInverse.warpEval(0.4f - d, 0.6f, warpOff, b)
        assertEquals((a[0] - b[0]) / (2 * d), out[2], 2e-2f)
        assertEquals((a[1] - b[1]) / (2 * d), out[4], 2e-2f)
        LayerDeformInverse.warpEval(0.4f, 0.6f + d, warpOff, a); LayerDeformInverse.warpEval(0.4f, 0.6f - d, warpOff, b)
        assertEquals((a[0] - b[0]) / (2 * d), out[3], 2e-2f)
        assertEquals((a[1] - b[1]) / (2 * d), out[5], 2e-2f)
    }

    @Test fun perspectiveOnTopOfMeshIsUndoneInTheRendererOrder() {
        // рендерер: сетка -> перспектива; обратное - перспектива^-1 -> сетка^-1
        val (verts, tris) = grid(3) { i, j -> if (i == 2 && j == 1) -0.07f to 0.09f else 0f to 0f }
        val m = PerspectiveMath.matrix(floatArrayOf(0.04f, 0f, 0f, 0.05f, -0.06f, 0f, 0f, -0.02f))
        val inv = LayerDeformInverse.forData(persp = m, meshVerts = verts, meshTris = tris)!!
        for (u in listOf(0.15f, 0.55f, 0.66f)) for (v in listOf(0.2f, 0.4f, 0.85f)) {
            val s = meshForward(verts, tris, u, v)
            val (x, y) = PerspectiveMath.apply(m, s[0], s[1])
            near("сетка+перспектива ($u, $v)", u, v, inv.base(x, y))
        }
    }

    @Test fun nothingDeformedMeansNoInverseAndTheOldPath() {
        assertNull(LayerDeformInverse.forData())
        assertNull(LayerDeformInverse.forData(persp = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)))
        assertNull(LayerDeformInverse.forData(warp = FloatArray(32)))
        val q = quad(400f, 30.0, 100f, 50f)
        val sc = SceneData(1000, 1000, IntArray(0), FloatArray(0), intArrayOf(7), selectionQuads = mapOf(7 to q),
            meshIds = intArrayOf(7), meshCounts = intArrayOf(9, 8), meshVerts = grid(2).first, meshTris = grid(2).second)
        assertNull("сетка без сдвигов - не деформация", LayerDeformInverse.of(sc, 7))
        val c = onQuad(q, 0.3f, 0.6f)
        near("прежний ответ", 0.3f, 0.6f, LayerDeformInverse.textureUnit(sc, 7, c[0], c[1], null))
    }

    @Test fun rotatedScaledCharacterWithBentMeshPaintsUnderThePen() {
        // сценарий тестировщицы: персонаж повёрнут, уменьшен и сдвинут, на кадре Warp/кости изогнули сетку
        val (verts, tris) = grid(4) { i, j -> if (j == 2) (0.1f * sin(i * 0.8f)) to 0.04f else 0f to 0f }
        val q = quad(320f, -25.0, 400f, 300f)
        val sc = SceneData(1000, 1000, IntArray(0), FloatArray(0), intArrayOf(7), selectionQuads = mapOf(7 to q),
            meshIds = intArrayOf(7), meshCounts = intArrayOf(25, 32), meshVerts = verts, meshTris = tris)
        val inv = LayerDeformInverse.of(sc, 7)
        assertNotNull(inv)
        for ((u, v) in listOf(0.2f to 0.5f, 0.5f to 0.45f, 0.8f to 0.55f, 0.5f to 0.1f)) {
            val s = meshForward(verts, tris, u, v)
            val pen = onQuad(q, s[0], s[1])
            near("перо ($u, $v)", u, v, LayerDeformInverse.textureUnit(sc, 7, pen[0], pen[1], inv))
        }
    }

    @Test fun croppedLayerMapsThroughTheCropRect() {
        val (verts, tris) = grid(2) { i, j -> if (i == 1 && j == 1) 0.1f to 0f else 0f to 0f }
        val q = quad(200f, 0.0, 0f, 0f)   // рамка ВИДИМОЙ части
        val sc = SceneData(1000, 1000, IntArray(0), FloatArray(0), intArrayOf(3), selectionQuads = mapOf(3 to q),
            meshIds = intArrayOf(3), meshCounts = intArrayOf(9, 8), meshVerts = verts, meshTris = tris)
        sc.cropIds = intArrayOf(3); sc.cropRects = floatArrayOf(0.25f, 0.1f, 0.75f, 0.9f)
        sc.textureQuads = mapOf(3 to floatArrayOf(-100f, -25f, 300f, -25f, 300f, 225f, -100f, 225f))
        val s = meshForward(verts, tris, 0.5f, 0.5f)
        val pen = onQuad(q, s[0], s[1])
        near("обрезка", 0.25f + 0.5f * 0.5f, 0.1f + 0.5f * 0.8f, LayerDeformInverse.textureUnit(sc, 3, pen[0], pen[1], LayerDeformInverse.of(sc, 3)))
    }

    @Test fun denseMeshLookupIsFastEnoughForEveryPenSample() {
        // 60x60 ячеек = 7200 треугольников; точка пера - по сетке ячеек, не перебором
        val (verts, tris) = grid(60) { i, j -> (0.01f * sin(j * 0.3f)) to (0.01f * cos(i * 0.3f)) }
        val inv = LayerDeformInverse.forData(meshVerts = verts, meshTris = tris)!!
        val s = meshForward(verts, tris, 0.37f, 0.61f)
        near("плотная сетка", 0.37f, 0.61f, inv.base(s[0], s[1]))
        val t0 = System.nanoTime()
        var acc = 0f
        for (k in 0 until 20000) { val r = inv.base((k % 200) / 200f, (k / 200) / 100f); acc += r[0] }
        val ms = (System.nanoTime() - t0) / 1e6
        assertTrue("20000 точек за $ms мс", ms < 1500 && acc.isFinite())
    }

    // ---------- 2. верхняя корзина: звук и кости ----------

    @Test fun topTrashPicksTargetBySelection() {
        val audio = setOf(9001, 9002); val bones = setOf(100001, 100002)
        fun t(vararg ids: Int) = QuickClear.target(ids.toList(), { it in audio }, { it in bones })
        assertEquals(QuickClear.Target.CLEAR, t())
        assertEquals(QuickClear.Target.CLEAR, t(5))
        assertEquals(QuickClear.Target.DELETE_AUDIO, t(9001))
        assertEquals(QuickClear.Target.DELETE_AUDIO, t(9001, 9002))
        assertEquals(QuickClear.Target.DELETE_BONES, t(100001))
        assertEquals(QuickClear.Target.DELETE_BONES, t(100001, 100002))
        assertEquals("смешанный выбор - обычная очистка слоя", QuickClear.Target.CLEAR, t(9001, 100001))
        assertEquals(QuickClear.Target.CLEAR, t(9001, 5))
        assertEquals("Удалить звуковую дорожку", QuickClear.title(QuickClear.Target.DELETE_AUDIO))
        assertEquals("Удалить кость", QuickClear.title(QuickClear.Target.DELETE_BONES))
        assertEquals("Очистить слой", QuickClear.title(QuickClear.Target.CLEAR))
        assertTrue(QuickClear.deleteEnabled(QuickClear.Target.DELETE_AUDIO, playing = false))
        assertFalse("во время Play не удаляем", QuickClear.deleteEnabled(QuickClear.Target.DELETE_BONES, playing = true))
        assertFalse(QuickClear.deleteEnabled(QuickClear.Target.CLEAR, playing = false))
    }

    @Test fun deletedBonesLeaveLayerSkins() {
        val skins = mapOf(1 to mapOf(100001 to 1f, 100002 to 0.5f), 2 to mapOf(100002 to 1f), 3 to mapOf(100003 to 1f))
        val out = BoneLayers.withoutSkinBones(skins, setOf(100002))
        assertEquals(mapOf(1 to mapOf(100001 to 1f), 3 to mapOf(100003 to 1f)), out)
        assertSame("ничего не задето - тот же объект (без лишней пересборки сцены)", skins, BoneLayers.withoutSkinBones(skins, setOf(100009)))
        assertSame(skins, BoneLayers.withoutSkinBones(skins, emptySet()))
    }

    @Test fun audioSectionHeightIsBounded() {
        assertEquals("Звук", LayerPanelAudio.header(2))
        val one = LayerPanelAudio.maxHeightDp(1); val three = LayerPanelAudio.maxHeightDp(3)
        assertTrue(one >= LayerPanelAudio.ROW_DP && three > one)
        assertEquals("больше трёх дорожек - прокрутка внутри раздела", three, LayerPanelAudio.maxHeightDp(12), 0.001f)
        assertTrue("строка не ниже 48 dp - пальцем попадаем", LayerPanelAudio.ROW_DP >= 48f)
    }

    // ---------- 3. свои кривые не теряются ----------

    private fun curveOf(n: Int): Curve = Curve(List(n) { i ->
        val x = i / (n - 1f); val h = 0.3f / (n - 1)
        CurveNode(x, x * x, if (i == 0) 0f else -h, 0f, if (i == n - 1) 0f else h, 0f)
    })

    @Test fun editorNeverAddsMoreNodesThanParseReads() {
        val full = curveOf(Curve.MAX_NODES)
        assertSame("на пределе узел не добавляется", full, full.insertAt(0.51f))
        val back = Curve.parse(full.toList())
        assertNotNull("кривая на пределе читается из .tsproj и «Моих кривых»", back)
        assertEquals(Curve.MAX_NODES, back!!.nodes.size)
        val small = curveOf(3)
        assertEquals(4, small.insertAt(0.25f).nodes.size)
    }

    @Test fun userCurveSaveRoundTripsAndRefusesUnreadable() {
        val big = curveOf(40)
        val list = UserCurves.save(emptyList(), "Пружина", big)
        val back = UserCurves.decode(UserCurves.encode(list))
        assertEquals(1, back.size)
        assertEquals(big.toList(), back[0].data)
        val tooMany = curveOf(Curve.MAX_NODES + 1)
        assertNull(Curve.parse(tooMany.toList()))
        assertSame("нечитаемую кривую не записываем - иначе пропадёт после перезапуска", list, UserCurves.save(list, "Лишняя", tooMany))
    }

    // ---------- 4. переводы: единые термины и длина подписей ----------

    private fun file(p: String): File = listOf(File(p), File("app/$p")).first { it.exists() }
    private fun res(dir: String): Map<String, String> =
        Regex("""<string name="([^"]+)">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).findAll(file("src/main/res/$dir/strings.xml").readText())
            .associate { it.groupValues[2].let { v -> it.groupValues[1] to v } }
    private fun tr(ru: String): Map<String, String> {
        val base = res("values"); val key = base.entries.firstOrNull { it.value == ru }?.key
        assertNotNull("нет в словаре: $ru", key)
        return listOf("values-en", "values-zh-rCN", "values-ja").associateWith { res(it).getValue(key!!) } + ("values" to ru)
    }
    /** Ширина подписи: иероглиф / кана / полноширинный знак - 2, остальное - 1 (как в Release048JaTest). */
    private fun width(s: String): Int { var w = 0; for (c in s) w += if (c.code >= 0x2E80) 2 else 1; return w }

    @Test fun newLabelsUseUnifiedTermsAndFitTheButtons() {
        val audio = tr("Удалить звуковую дорожку"); val bone = tr("Удалить кость"); val section = tr("Звук")
        assertEquals("Delete sound track", audio["values-en"]); assertEquals("删除音轨", audio["values-zh-rCN"]); assertEquals("音声トラックを削除", audio["values-ja"])
        assertEquals("Delete bone", bone["values-en"]); assertEquals("删除骨骼", bone["values-zh-rCN"]); assertEquals("ボーンを削除", bone["values-ja"])
        // те же термины, что в остальном интерфейсе: «Звуковая дорожка», «Кости», «Звук»
        assertTrue(tr("Звук в списке слоёв")["values-ja"]!!.contains("音声") && section["values-ja"] == "音声")
        assertTrue(tr("Звук в списке слоёв")["values-zh-rCN"]!!.contains("图层"))
        for (m in listOf(audio, bone, section)) for ((lang, v) in m) assertTrue("подпись $lang «$v» длинная", width(v) <= 26)
        // уроки упоминают кнопки так же, как они подписаны
        val stepJa = tr("Выберите кость инструментом «Кости» - корзина вверху рядом с «Отменить» станет «Удалить кость». Кость уходит вместе с дочерними, привязанные к ним слои отвязываются и возвращаются на место. «Отменить» вернёт скелет целиком.")
        assertTrue(stepJa["values-ja"]!!.contains("「ボーンを削除」") && stepJa["values-ja"]!!.contains("「元に戻す」"))
        assertTrue(stepJa["values-en"]!!.contains("“Delete bone”") && stepJa["values-zh-rCN"]!!.contains("“删除骨骼”"))
        val stepAudio = tr("Музыка и голос видны под слоями в разделе «Звук»: нота, имя, начало и длина. Тап выбирает дорожку, корзина вверху рядом с «Отменить» становится «Удалить звуковую дорожку» и убирает её сразу. Динамик глушит звук, ⋮ сдвигает дорожку. «Отменить» вернёт удалённое.")
        assertTrue(stepAudio["values-ja"]!!.contains("「音声トラックを削除」") && stepAudio["values-en"]!!.contains("“Delete sound track”") && stepAudio["values-zh-rCN"]!!.contains("“删除音轨”"))
    }

    // ---------- 5. подключение ----------

    private fun root(): File = listOf(File("src/main/java/com/vibetoon"), File("app/src/main/java/com/vibetoon")).first { it.isDirectory }
    private val vm by lazy { File(root(), "ui/MainViewModel.kt").readText() }
    private val shell by lazy { File(root(), "ui/shell/EditorShell.kt").readText() }
    private fun body(src: String, head: String): String {
        val i = src.indexOf(head); assertTrue("нет: $head", i >= 0)
        val open = src.indexOf('{', i); var depth = 0; var k = open
        while (k < src.length) { if (src[k] == '{') depth++ else if (src[k] == '}') { depth--; if (depth == 0) break }; k++ }
        return src.substring(i, k + 1)
    }

    @Test fun paintInputUsesTheDeformInverse() {
        val pu = body(vm, "private fun paintUnit(")
        assertTrue(pu.contains("LayerDeformInverse.textureUnit(") && pu.contains("deformInverse(sc, id) ?: return unitOf(q, c)"))
        assertTrue("кэш на сцену и слой", body(vm, "private fun deformInverse(").contains("deformInvScene !== sc || deformInvId != id"))
        assertTrue("кисть, ластик, линейка, наведение, заливка, выделение", Regex("""paintUnit\(""").findAll(vm).count() >= 9)
        assertTrue(body(vm, "fun layerPoint(").contains("paintUnit(id, q, toCanvas(sx, sy))"))
    }

    @Test fun topTrashDeletesAudioAndBonesDirectly() {
        val del = body(vm, "fun quickTrashDelete()")
        assertTrue(del.contains("deleteSelected()") && del.contains("_playing.value"))
        val btn = body(shell, "private fun QuickClearButton(")
        assertTrue(btn.contains("vm.quickTrashTarget()") && btn.contains("{ vm.quickTrashDelete() }"))
        assertTrue("без подтверждающего меню", btn.indexOf("vm.quickTrashDelete()") < btn.indexOf("DropdownMenu(expanded = confirm"))
        val bones = body(vm, "private fun deleteBones(")
        assertTrue(bones.contains("BoneLayers.withoutSkinBones(skinLayers, all)") && bones.contains("refreshBoneOverlay()"))
    }

    @Test fun layersPanelListsAudioTracks() {
        assertTrue(body(shell, "private fun LayersTab(").contains("PanelAudioSection(vm, selection, multi"))
        val sec = body(shell, "private fun PanelAudioSection(")
        assertTrue(sec.contains("vm.audioTracks.collectAsStateWithLifecycle()") && sec.contains("AudioRow(vm, a,"))
        assertTrue(sec.contains("vm.selectLayer(a.id)"))
        val clean = File(root(), "ui/shell/CleanLayersPanel.kt").readText()
        assertTrue(clean.contains("internal fun AudioRow(") && clean.contains("Modifier.coachTarget(\"layers:audio\")"))
        // оптимизация: панели со звуком не подписаны на кадр - кадр читается только в открытом меню ⋮
        assertFalse("раздел звука не перестраивается на каждом кадре Play", sec.contains("vm.frame.collectAsStateWithLifecycle()"))
        assertFalse(body(clean, "internal fun CleanLayersPanel(").contains("vm.frame.collectAsStateWithLifecycle()"))
        assertTrue(clean.contains("val liveFrame = if (frame >= 0) frame else vm.frame.collectAsStateWithLifecycle().value") && clean.contains("fps, -1, rowDp, thumbDp, !playing)"))
    }
}
