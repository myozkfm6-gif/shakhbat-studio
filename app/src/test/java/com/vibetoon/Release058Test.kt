package com.vibetoon

import com.vibetoon.data.QrDecoder
import com.vibetoon.domain.anim.Mesh
import com.vibetoon.domain.anim.MeshMath
import com.vibetoon.domain.anim.MeshSmoothPlan
import com.vibetoon.domain.paint.BrushQr
import com.vibetoon.domain.qr.QrCode
import com.vibetoon.domain.qr.QrPrep
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.5.8 (перед слиянием PR #11 и тегом):
 *  1) импорт QR: быстрый автопоиск по всей картинке -> не найден: ручная рамка в окне импорта, читается только она ->
 *     не прочитано: понятная ошибка в том же окне (скриншот QR не читался, чистый PNG - читался);
 *  2) Mesh: «волны» и «обгрызенный» край при деформации пряди. Правило середины ребра Loop без правила вершины не
 *     воспроизводило даже поворот на неравномерной сетке «по контуру» (рябь до 4 px), а граница делилась линейно
 *     (ломаная). Теперь - кубический интерполянт Эрмита по градиентам поля смещений (MeshSmoothPlan).
 */
class Release058Test {
    // ================================================================ 2. Mesh

    private val W = 800f
    private val H = 800f

    /** Прядь волос: дуга шириной 40 px карты (как на скриншоте пользователя - гладкий контур, изгиб). */
    private fun strandMesh(high: Boolean): Mesh {
        val aw = 400; val ah = 400
        val alpha = ByteArray(aw * ah) { i ->
            val x = i % aw; val y = i / aw
            val d = Math.hypot(x - 380.0, y - 60.0)
            if (d in 250.0..290.0 && x < 380 && y > 60) 255.toByte() else 0
        }
        return MeshMath.fromContourAuto(800, 800, alpha, aw, ah, high)!!
    }

    /** Поле смещений (доли слоя): 0 - поворот на 30° вокруг корня пряди, 1 - изгиб (угол растёт к кончику). */
    private fun field(kind: Int, u: Float, v: Float): FloatArray {
        val px = (u - 0.95f) * W; val py = (v - 0.15f) * H
        val th = if (kind == 0) Math.toRadians(30.0) else 1.2 * Math.pow(Math.hypot(px.toDouble(), py.toDouble()) / 600.0, 2.0)
        val c = Math.cos(th); val s = Math.sin(th)
        return floatArrayOf(((c * px - s * py - px) / W).toFloat(), ((s * px + c * py - py) / H).toFloat())
    }

    private fun offsets(m: Mesh, kind: Int) = FloatArray(m.count * 2).also { o ->
        for (k in 0 until m.count) { val f = field(kind, m.u(k), m.v(k)); o[k * 2] = f[0]; o[k * 2 + 1] = f[1] }
    }

    /** Наибольшее отклонение (px) сглаженных смещений новых вершин от точного поля. */
    private fun maxErrorPx(m: Mesh, kind: Int, levels: Int): Double {
        val plan = MeshSmoothPlan.of(m, levels)
        val out = plan.apply(offsets(m, kind))
        var e = 0.0
        for (k in m.count until plan.mesh.count) {
            val f = field(kind, plan.mesh.u(k), plan.mesh.v(k))
            e = maxOf(e, Math.hypot(((out[k * 2] - f[0]) * W).toDouble(), ((out[k * 2 + 1] - f[1]) * H).toDouble()))
        }
        return e
    }

    @Test fun rotationOfAContourMeshHasNoRipple() {
        // было: до 3.75 px ряби на повороте пряди (Standard) и до 4 px (High); теперь аффинное поле - точно
        for (high in listOf(false, true)) {
            val m = strandMesh(high)
            for (levels in 1..2) assertTrue("high=$high L$levels", maxErrorPx(m, 0, levels) < 0.05)
        }
    }

    @Test fun anyAffineFieldIsReproducedExactly() {
        val m = strandMesh(false)
        val off = FloatArray(m.count * 2)
        // сдвиг + масштаб + наклон: смещение = A (u, v) + t
        for (k in 0 until m.count) { off[k * 2] = 0.3f * m.u(k) - 0.2f * m.v(k) + 0.05f; off[k * 2 + 1] = 0.1f * m.u(k) + 0.25f * m.v(k) - 0.02f }
        val plan = MeshSmoothPlan.of(m, 2)
        val out = plan.apply(off)
        for (k in 0 until plan.mesh.count) {
            val u = plan.mesh.u(k); val v = plan.mesh.v(k)
            assertEquals(0.3f * u - 0.2f * v + 0.05f, out[k * 2], 1e-4f)
            assertEquals(0.1f * u + 0.25f * v - 0.02f, out[k * 2 + 1], 1e-4f)
        }
    }

    @Test fun bendingIsSmoothAndClose() {
        // изгиб пряди: было до 12 px отклонения (волны и «лесенка»), теперь меньше 1.5 px
        for (high in listOf(false, true)) {
            val m = strandMesh(high)
            assertTrue("high=$high", maxErrorPx(m, 1, MeshSmoothPlan.levelsFor(m.count)) < 1.5)
        }
    }

    @Test fun boundaryCurvesInsteadOfAPolyline() {
        // граница: середина граничного ребра при изгибе уходит с хорды (раньше - ровно посередине, ломаная)
        val m = strandMesh(false)
        val plan = MeshSmoothPlan.of(m, 1)
        val off = offsets(m, 1)
        val out = plan.apply(off)
        val edgeUse = HashMap<Long, Int>()
        fun key(a: Int, b: Int) = minOf(a, b).toLong() * 1000003L + maxOf(a, b)
        for (t in 0 until m.tris.size / 3) for (e in 0..2) {
            val a = m.tris[t * 3 + e]; val b = m.tris[t * 3 + (e + 1) % 3]
            edgeUse.merge(key(a, b), 1, Int::plus)
        }
        var curved = 0; var boundary = 0
        for (k in m.count until plan.mesh.count) {
            // концы ребра новой вершины: исходные вершины, у которых середина совпадает
            val u = plan.mesh.u(k); val v = plan.mesh.v(k)
            for (t in 0 until m.tris.size / 3) for (e in 0..2) {
                val a = m.tris[t * 3 + e]; val b = m.tris[t * 3 + (e + 1) % 3]
                if (edgeUse[key(a, b)] != 1) continue
                if (Math.abs((m.u(a) + m.u(b)) / 2 - u) > 1e-6f || Math.abs((m.v(a) + m.v(b)) / 2 - v) > 1e-6f) continue
                boundary++
                val lin = (off[a * 2] + off[b * 2]) / 2
                if (Math.abs(out[k * 2] - lin) * W > 0.01f) curved++
            }
        }
        assertTrue("граничных середин $boundary", boundary > 20)
        assertTrue("изогнуто $curved из $boundary", curved > boundary / 2)
    }

    @Test fun originalVerticesStayAndASingleDraggedVertexDoesNotOvershoot() {
        val m = MeshMath.generate(100, 100, 4)
        val off = FloatArray(m.count * 2)
        val k0 = (0 until m.count).minByOrNull { Math.hypot(m.u(it) - 0.5, m.v(it) - 0.5) }!!
        off[k0 * 2] = 0.2f
        val plan = MeshSmoothPlan.of(m, 2)
        val out = plan.apply(off)
        assertEquals(0.2f, out[k0 * 2], 0f)                                  // ручная точка на месте
        for (k in 0 until m.count) if (k != k0) assertEquals(0f, out[k * 2], 0f)
        // поправка ограничена: середины не вылетают за смещение самой вершины и не уходят заметно в минус
        assertTrue(out.all { it.isFinite() })
        assertTrue(out.indices.filter { it % 2 == 0 }.all { out[it] <= 0.2f + 1e-5f && out[it] >= -0.03f })
    }

    @Test fun smoothIsThePlanAndLevelsDependOnDensity() {
        val m = strandMesh(false)
        val off = offsets(m, 1)
        val (sm, so) = MeshMath.smooth(m, off, 2)
        val plan = MeshSmoothPlan.of(m, 2)
        assertArrayEquals(plan.mesh.verts, sm.verts, 0f)
        assertArrayEquals(plan.apply(off), so, 0f)
        assertEquals(3, MeshSmoothPlan.levelsFor(60))
        assertEquals(2, MeshSmoothPlan.levelsFor(300))
        assertEquals(1, MeshSmoothPlan.levelsFor(500))
        assertEquals(1, MeshSmoothPlan.levelsFor(1024))
        assertEquals(0, MeshSmoothPlan.levelsFor(0))
        // бюджет вершин после деления на слой (сетка уходит в GPU при каждой отрисовке): не больше ~6.5 тыс.
        for (n in listOf(20, 64, 81, 196, 400, 441, 1024)) {
            val side = Math.max(2, Math.sqrt(n.toDouble()).toInt())
            val verts = FloatArray(side * side * 2) { i -> val k = i / 2; if (i % 2 == 0) (k % side) / (side - 1f) else (k / side) / (side - 1f) }
            val tris = ArrayList<Int>()
            for (y in 0 until side - 1) for (x in 0 until side - 1) { val a = y * side + x; tris += listOf(a, a + 1, a + side, a + 1, a + side + 1, a + side) }
            val m = Mesh(verts, tris.toIntArray())
            val out = MeshSmoothPlan.of(m, MeshSmoothPlan.levelsFor(m.count)).mesh.count
            assertTrue("сетка ${m.count} -> $out вершин", out <= 6600)
        }
        val scene = kt("domain/render/SceneBuilder.kt")
        assertTrue(scene.contains("if (own != null) com.vibetoon.domain.anim.MeshSmoothPlan.levelsFor(own.first.count) else 0,"))
        assertFalse(scene.contains("own.first.count <= 300"))
        val plan2 = kt("domain/anim/MeshSmoothPlan.kt")
        assertFalse("правило Loop 3/8 + 1/8 убрано", plan2.contains("3f / 8f"))
    }

    @Test fun softBrushGlowIsInsideTheContourMesh() {
        // мягкое свечение кисти (альфа 3..15) больше не срезается краем сетки (порог как у сетки по ячейкам)
        val aw = 200; val ah = 200
        val alpha = ByteArray(aw * ah) { i ->
            val x = i % aw; val y = i / aw
            val d = Math.hypot(x - 100.0, y - 100.0)
            when { d < 40 -> 255; d < 70 -> 10; else -> 0 }.toByte()
        }
        val mask = MeshMath.contourMask(alpha, aw, ah)!!
        assertTrue(mask[100 * aw + 100 + 65])
        assertTrue(kt("domain/anim/MeshMath.kt").contains("(alpha[it].toInt() and 0xFF) > ALPHA_CELL_MIN }"))
    }

    // ================================================================ 1. QR: рамка

    private val USER_QR = "VTB1:WZ8VJO0WGEP2-CVZ0PL*L-JKSH84:8RN7UWGSVE4YKL+JH0P:R9%.4FWE-QS4GV:2M\$L1FB0PHP194-WLM1KY5C:SNZ.1VA4.+JES6X7TL 1XMGVX8 \$FA9K9DQE4OR4O4BMH\$C5/JR/A3GF.49.Z38ST*MK9DCZH1QHH5/1%RE3UEEHD+3H/CUB%29:0K0LN.LBXOEFLLR66QC0IPMMK0ARQFBP04XWF/CEOUU0*NPYG8VU3-3V%L \$G6JAF1FWE2J52.74*47\$H3G1SX639TMBHKA.8E%A\$H9GKNN.T-JRLH9.6PCCW-YJGW7QG4S5KU2BZCSPKULVDX%QI\$EA:QEYLX%C*S6WIC*2I21"

    private fun gray(v: Int): Int = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    private class Shot(val w: Int, val h: Int, val px: IntArray, val qrX: Int, val qrY: Int, val qrSide: Int)

    /**
     * Скриншот: тёмное окно, пёстрые плашки и 60 ложных «меток поиска» (значки 1:1:3:1:1) вокруг; QR модулем 3 px,
     * уменьшен до 0.8 (билинейно, модуль 2.4 px) и зашумлён.
     */
    private fun busyScreenshot(): Shot {
        val q = QrCode.encodeText(USER_QR, BrushQr.ECC)
        val m = 3; val k = 0.8
        val side = (q.size + 8) * m
        val qr = IntArray(side * side) { if (q.get(it % side / m - 4, it / side / m - 4)) 0 else 255 }
        val s2 = (side * k).toInt()
        val w = 1080; val h = 2400
        val px = IntArray(w * h) { gray(40) }
        val rnd = java.util.Random(3)
        for (y in 0 until 140) for (x in 0 until w) px[y * w + x] = gray(25)
        val ox = 300; val oy = 1000
        for (b in 0 until 30) {
            val bx = rnd.nextInt(w - 120); val by = 160 + rnd.nextInt(h - 300); val c = 120 + rnd.nextInt(135)
            if (by in 900..1500) continue
            for (y in by until by + 60) for (x in bx until bx + 110) px[y * w + x] = gray(if ((x / 6 + y / 6) % 2 == 0) c else 255 - c)
        }
        val fm = 2
        for (f in 0 until 60) {
            var fx: Int; var fy: Int
            do { fx = 160 + rnd.nextInt(w - 320); fy = 700 + rnd.nextInt(900) } while (fx in ox - 20..ox + s2 + 6 && fy in oy - 20..oy + s2 + 6)
            for (yy in 0 until 7 * fm) for (xx in 0 until 7 * fm) {
                val a = xx / fm; val b = yy / fm
                px[(fy + yy) * w + fx + xx] = gray(if (a == 0 || a == 6 || b == 0 || b == 6 || (a in 2..4 && b in 2..4)) 10 else 245)
            }
        }
        for (y in 0 until s2) for (x in 0 until s2) {
            val fx = x / k; val fy = y / k
            val x0 = fx.toInt().coerceIn(0, side - 1); val y0 = fy.toInt().coerceIn(0, side - 1)
            val x1 = minOf(x0 + 1, side - 1); val y1 = minOf(y0 + 1, side - 1)
            val tx = fx - x0; val ty = fy - y0
            val v = qr[y0 * side + x0] * (1 - tx) * (1 - ty) + qr[y0 * side + x1] * tx * (1 - ty) + qr[y1 * side + x0] * (1 - tx) * ty + qr[y1 * side + x1] * tx * ty
            px[(oy + y) * w + ox + x] = gray((v * 0.8 + 25 + (rnd.nextDouble() - 0.5) * 50).toInt().coerceIn(0, 255))
        }
        return Shot(w, h, px, ox, oy, s2)
    }

    /** Рамка пользователя вокруг кода с запасом [pad] стороны кода. */
    private fun userBox(s: Shot, pad: Float = 0.15f): IntArray = QrPrep.regionBox(s.w, s.h,
        (s.qrX - s.qrSide * pad) / s.w, (s.qrY - s.qrSide * pad) / s.h,
        (s.qrX + s.qrSide * (1 + pad)) / s.w, (s.qrY + s.qrSide * (1 + pad)) / s.h)!!

    @Test fun regionBoxIsOrderedClampedAndRejectsTinyFrames() {
        assertArrayEquals(intArrayOf(100, 50, 299, 149), QrPrep.regionBox(1000, 500, 0.3f, 0.3f, 0.1f, 0.1f))
        assertArrayEquals(intArrayOf(0, 0, 999, 499), QrPrep.regionBox(1000, 500, -1f, -0.5f, 2f, 1.5f))
        assertNull(QrPrep.regionBox(1000, 500, 0.5f, 0.5f, 0.51f, 0.9f))          // 10 px в ширину
        assertNull(QrPrep.regionBox(0, 500, 0f, 0f, 1f, 1f))
        assertNull(QrPrep.regionBox(100, 100, Float.NaN, 0f, 1f, 1f))
    }

    @Test fun regionCandidatesSeeOnlyTheFrameAndEnlargeSmallCodes() {
        val s = busyScreenshot()
        val box = userBox(s)
        val list = QrPrep.regionCandidates(s.w, s.h, s.px, box).toList()
        val first = list.first()
        assertEquals("region", first.label)
        val bw = box[2] - box[0] + 1
        // вырезка рамки + поля 12% (не вся картинка 1080x2400)
        assertEquals(bw + 2 * (bw * 0.12f).toInt().coerceAtLeast(8), first.w)
        assertTrue(list.any { it.label.startsWith("region^") && minOf(it.w, it.h) >= QrPrep.REGION_MIN_SIDE - 1 })
        assertTrue(list.any { it.label.endsWith("/bw") })
        assertTrue(list.all { it.w < s.w || it.h < s.h })
        // увеличение: билинейно, концы сохраняются, не больше x4
        val g = QrPrep.Gray(2, 1, byteArrayOf(0, -1), "t")
        val up = QrPrep.upscaled(g, 4)
        assertEquals(8, up.w); assertEquals(4, up.h)
        assertEquals(0, up.at(0, 0)); assertEquals(255, up.at(7, 0))
        assertTrue(QrPrep.upscaled(up, 4) === up)
    }

    @Test fun subRectWithRingGivesTheSameCandidatesAsTheWholePicture() {
        // QrImages.decodeRegion берёт пиксели рамки + кольцо: варианты те же, что по всей картинке (цвет полей - по кольцу)
        val s = busyScreenshot()
        val box = userBox(s)
        val ring = maxOf(2, maxOf(box[2] - box[0] + 1, box[3] - box[1] + 1) / 50) + 2
        val x0 = box[0] - ring; val y0 = box[1] - ring; val sw = box[2] - box[0] + 1 + 2 * ring; val sh = box[3] - box[1] + 1 + 2 * ring
        val sub = IntArray(sw * sh) { s.px[(y0 + it / sw) * s.w + x0 + it % sw] }
        val full = QrPrep.regionCandidates(s.w, s.h, s.px, box).toList()
        val part = QrPrep.regionCandidates(sw, sh, sub, intArrayOf(box[0] - x0, box[1] - y0, box[2] - x0, box[3] - y0)).toList()
        assertEquals(full.size, part.size)
        for (i in full.indices) {
            assertEquals(full[i].label, part[i].label)
            assertTrue(full[i].label, full[i].px.contentEquals(part[i].px))
        }
    }

    // ZXing - как в приложении (те же пиксели и варианты)

    @Test fun manualFrameReadsTheCodeOnABusyScreenshot() {
        val s = busyScreenshot()
        assertEquals(USER_QR, QrDecoder.decodeRegion(s.w, s.h, s.px, userBox(s)))
        // рамка с большим запасом и рамка почти вплотную - тоже
        assertEquals(USER_QR, QrDecoder.decodeRegion(s.w, s.h, s.px, userBox(s, 0.6f)))
        assertEquals(USER_QR, QrDecoder.decodeRegion(s.w, s.h, s.px, userBox(s, 0.02f)))
    }

    @Test fun frameWithoutTheCodeGivesNull() {
        val s = busyScreenshot()
        assertNull(QrDecoder.decodeRegion(s.w, s.h, s.px, intArrayOf(20, 160, 400, 600)))
        assertNull(QrDecoder.decodeRegion(s.w, s.h, s.px, intArrayOf(-5, 0, 10, 10)))   // рамка вне картинки
    }

    // ---------------------------------------------------------------- проводка

    @Test fun autoSearchThenManualFrameThenErrorInTheImportWindow() {
        val vm = kt("ui/MainViewModel.kt")
        val from = body(vm, "fun importBrushQrFrom(uri: Uri)")
        assertTrue(from.contains("com.vibetoon.data.QrImages.readUri(getApplication(), uri, keep = true)"))
        assertTrue(from.contains("_brushImportStatus.value = BrushImportStatus(qr = true, reading = false, frame = QrFrame(preview))"))
        assertTrue(from.indexOf("frame = QrFrame(preview)") < from.indexOf("brushImportFailed(true"))
        val region = body(vm, "fun decodeBrushQrRegion(l: Float, t: Float, r: Float, b: Float)")
        assertTrue(region.contains("com.vibetoon.data.QrImages.decodeRegion(src, l, t, r, b)"))
        assertTrue(region.contains("val err = if (text == null) QR_FRAME_NOT_READ else importBrushQrText(text)"))
        assertTrue(region.contains("if (_brushImportStatus.value?.frame?.preview !== frame.preview) return@launch"))
        assertTrue(region.contains("_brushImportStatus.value = st.copy(error = QR_FRAME_TOO_SMALL)"))
        assertTrue(vm.contains("\"QR-код не распознан. Попробуйте более чёткий кадр или скриншот либо исходный PNG\""))
        assertTrue(vm.contains("fun dismissBrushImportStatus() { qrFrameSource = null; _brushImportStatus.value = null }"))
        val img = kt("data/QrImages.kt")
        assertTrue(img.contains("if (keep) return UriRead(null, true, bmp)"))
        // читается только рамка с узким кольцом (не вся картинка до 2400 px)
        assertTrue(img.contains("bmp.getPixels(px, 0, sw, x0, y0, sw, sh)"))
        assertTrue(img.contains("return QrDecoder.decodeRegion(sw, sh, px, intArrayOf(box[0] - x0, box[1] - y0, box[2] - x0, box[3] - y0))"))
        val dlg = kt("ui/shell/BrushTransferChoice.kt")
        assertTrue(dlg.contains("onRegion: (Float, Float, Float, Float) -> Unit"))
        // 0.8.5: тот же редактор рамки, плюс найденные коды (spots) для выбора касанием
        assertTrue(dlg.contains("QrFrameEditor(frame.preview, region, enabled = !frame.busy, spots = spots, picked = picked, onPick = ::pick) { region = it; picked = -1 }"))
        assertTrue(dlg.contains("Text(\"Распознать\")") && dlg.contains("Text(\"Весь кадр\")"))
        assertTrue(dlg.contains("detectDragGestures("))
        // окно и в конструкторе, и в редакторе (меню ⋮) передаёт рамку модели
        assertTrue(kt("ui/shell/BrushStudioDialog.kt").contains("onRegion = vm::decodeBrushQrRegion)"))
        assertTrue(kt("ui/shell/EditorShell.kt").contains("onRegion = vm::decodeBrushQrRegion)"))
    }

    @Test fun newStringsTranslated() {
        val table = kt("ui/i18n/I18nTable.kt")
        val res = File(app(), "res")
        for (ru in listOf("Автопоиск не нашёл QR-код. Обведите код рамкой и нажмите «Распознать»", "Читаю выбранную область…",
                "Распознать", "Весь кадр", "QR-код не распознан. Попробуйте более чёткий кадр или скриншот либо исходный PNG",
                "Рамка слишком мала: обведите QR-код целиком")) {
            val name = Regex("\"" + Regex.escape(ru) + "\" to R\\.string\\.(\\w+)").find(table)?.groupValues?.get(1)
            assertNotNull(ru, name)
            for (dir in listOf("values-en", "values-ja", "values-zh-rCN"))
                assertTrue("$dir: $ru", File(res, "$dir/strings.xml").readText().contains("name=\"$name\""))
        }
    }

    @Test fun docsDescribeTheRelease() {
        fun doc(path: String) = File(app(), "../../../$path").readText()
        assertTrue(doc("docs/CHANGELOG_RU.md").contains("## 0.5.8"))
        assertTrue(doc("docs/testing/TESTING_GUIDE_RU.md").contains("## 108."))
        assertTrue(doc("docs/RELEASE_NOTES_RU.md").contains("(0.5.8)"))
        assertTrue(doc("docs/SPRINT_SETTINGS_RU.md").contains("#### 0.5.8"))
    }

    // ---------------------------------------------------------------- исходники

    private fun app(): File = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }
    private fun kt(path: String) = File(app(), "java/com/vibetoon/$path").readText()
    private fun body(src: String, head: String): String {
        val i = src.indexOf(head)
        assertTrue("нет $head", i >= 0)
        var depth = 0
        var j = src.indexOf('{', i)
        val start = j
        while (j < src.length) {
            when (src[j]) { '{' -> depth++; '}' -> { depth--; if (depth == 0) return src.substring(start, j + 1) } }
            j++
        }
        return src.substring(start)
    }
}
