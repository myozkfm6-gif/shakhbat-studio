package com.vibetoon

import com.vibetoon.data.QrDecoder
import com.vibetoon.domain.anim.ClipGroupEdge
import com.vibetoon.domain.anim.TimelineFlags
import com.vibetoon.domain.model.LayerProps
import com.vibetoon.domain.model.LayerTree
import com.vibetoon.domain.project.Clip
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import com.vibetoon.domain.project.TimelineSplit
import com.vibetoon.domain.qr.QrCode
import com.vibetoon.domain.qr.QrScan
import com.vibetoon.domain.ui.CleanLayersSpec
import com.vibetoon.domain.ui.RowTapGate
import com.vibetoon.nativebridge.LayerInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.8.5: несколько QR-кодов кистей на одном фото (окно обрезки вместо «первого попавшегося»), свёртка групп и имена
 * слоёв (двойной тап без задержки обычного тапа), флажки / ножницы / края плашек на границах проекта.
 */
class Release085MultiQrTest {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun src(path: String) = file("src/main/$path").readText()
    private fun kt(path: String) = src("java/com/vibetoon/$path")
    private val vm by lazy { kt("ui/MainViewModel.kt") }
    private val tl by lazy { kt("ui/timeline/TimelinePanel.kt") }
    private val dlg by lazy { kt("ui/shell/BrushTransferChoice.kt") }

    private fun between(text: String, a: String, b: String): String {
        val i = text.indexOf(a)
        assertTrue("нет $a", i >= 0)
        val j = text.indexOf(b, i + a.length)
        assertTrue("нет $b после $a", j > i)
        return text.substring(i, j)
    }

    private fun spot(l: Float, t: Float, r: Float, b: Float, text: String? = null) = QrScan.Spot(floatArrayOf(l, t, r, b), text)
    private fun layer(id: Int, parent: Int = -1, kind: Int = 0) = LayerInfo(id, "L$id", 0, 0, if (kind == 0) 10 else 0, if (kind == 0) 10 else 0, 1f, true, kind, parent, "norm", false)

    // ---------------------------------------------------------------- картинки с кодами (как фото коллажа, без Android)

    private fun canvas(w: Int, h: Int) = IntArray(w * h) { -1 }
    private fun draw(px: IntArray, w: Int, q: QrCode, ox: Int, oy: Int, m: Int) {
        val h = px.size / w
        for (my in 0 until q.size) for (mx in 0 until q.size) {
            if (!q.get(mx, my)) continue
            for (y in 0 until m) for (x in 0 until m) {
                val X = ox + mx * m + x; val Y = oy + my * m + y
                if (X in 0 until w && Y in 0 until h) px[Y * w + X] = -0x1000000
            }
        }
    }
    private val brushA by lazy { QrCode.encodeText(QrScan.BRUSH_PREFIX + "A".repeat(160), QrCode.Ecc.M) }
    private val brushB by lazy { QrCode.encodeText(QrScan.BRUSH_PREFIX + "B".repeat(90), QrCode.Ecc.M) }
    private val other by lazy { QrCode.encodeText("https://example.com/not-a-brush", QrCode.Ecc.M) }

    // ================================================================ 1. маршрут: 0 / 1 / 2+ кода

    @Test fun routeDependsOnNumberOfCodes() {
        assertEquals(QrScan.Route.NONE, QrScan.route(emptyList()))
        assertEquals(QrScan.Route.SINGLE, QrScan.route(listOf(spot(0.1f, 0.1f, 0.4f, 0.4f, "VTB1:x"))))
        // один код найден по меткам, но не прочитан - прежний подробный поиск, затем ручная рамка
        assertEquals(QrScan.Route.NONE, QrScan.route(listOf(spot(0.1f, 0.1f, 0.4f, 0.4f))))
        // два кода - окно обрезки, даже если прочитан только один
        assertEquals(QrScan.Route.CROP, QrScan.route(listOf(spot(0.0f, 0.0f, 0.3f, 0.3f, "VTB1:a"), spot(0.6f, 0.0f, 0.9f, 0.3f))))
        assertTrue(spot(0f, 0f, 1f, 1f, "VTB1:z").isBrush)
        assertFalse(spot(0f, 0f, 1f, 1f, "https://x").isBrush)
        assertFalse(spot(0f, 0f, 1f, 1f).isBrush)
    }

    @Test fun mergeDropsDuplicatesAndBadBoxesAndKeepsReadingOrder() {
        val a = spot(0.55f, 0.05f, 0.85f, 0.35f, "VTB1:b")
        val aAgain = spot(0.56f, 0.06f, 0.84f, 0.34f)              // тот же код вторым проходом, не прочитан
        val b = spot(0.05f, 0.05f, 0.35f, 0.35f)
        val bRead = spot(0.06f, 0.04f, 0.36f, 0.36f, "VTB1:a")      // повтор, прочитанный - текст переходит к первому
        val c = spot(0.1f, 0.6f, 0.4f, 0.9f, "https://x")
        val bad = spot(0.5f, 0.5f, 0.4f, 0.9f, "VTB1:bad")          // r < l
        val nan = QrScan.Spot(floatArrayOf(Float.NaN, 0f, 1f, 1f), "VTB1:nan")
        val m = QrScan.merge(listOf(a, aAgain, b, bRead, c, bad, nan))
        assertEquals(3, m.size)
        // строки сверху вниз, в строке слева направо
        assertEquals(listOf("VTB1:a", "VTB1:b", "https://x"), m.map { it.text })
        // рамки зажаты в 0..1
        val out = QrScan.merge(listOf(spot(-0.2f, -0.1f, 0.3f, 0.2f, "VTB1:c")))
        assertEquals(0f, out[0].box[0], 0f); assertEquals(0f, out[0].box[1], 0f)
        // разные прочитанные строки - разные коды, даже если грубые рамки задевают друг друга
        val near = QrScan.merge(listOf(spot(0.1f, 0.1f, 0.5f, 0.5f, "VTB1:1"), spot(0.3f, 0.3f, 0.8f, 0.8f, "VTB1:2")))
        assertEquals(2, near.size)
    }

    @Test fun initialFramePrefersBrushCode() {
        val s = listOf(spot(0f, 0f, 0.2f, 0.2f), spot(0.3f, 0f, 0.5f, 0.2f, "https://x"), spot(0.6f, 0f, 0.8f, 0.2f, "VTB1:k"))
        assertEquals(2, QrScan.initial(s))
        assertEquals(1, QrScan.initial(s.take(2)))
        assertEquals(0, QrScan.initial(s.take(1)))
        assertEquals(-1, QrScan.initial(emptyList()))
    }

    @Test fun cropRegionNeverReachesTheNeighbour() {
        // два кода рядом с узким зазором: поле вокруг кода не заходит дальше середины зазора
        val left = spot(0.10f, 0.20f, 0.45f, 0.70f, "VTB1:l")
        val right = spot(0.50f, 0.25f, 0.85f, 0.75f, "VTB1:r")
        val below = spot(0.12f, 0.80f, 0.40f, 0.98f, "https://x")
        val s = listOf(left, right, below)
        val r0 = QrScan.cropRegion(s, 0)!!
        assertTrue("правый край рамки - не дальше середины зазора", r0[2] <= 0.475f + 1e-6f)
        assertTrue("нижний край - не дальше середины зазора до кода снизу", r0[3] <= 0.75f + 1e-6f)
        assertTrue(r0[0] < left.box[0] && r0[1] < left.box[1])     // поле есть там, где соседей нет
        assertEquals(1, QrScan.insideRegion(s, r0))
        assertEquals("VTB1:l", QrScan.soleText(s, r0))
        val r1 = QrScan.cropRegion(s, 1)!!
        assertTrue(r1[0] >= 0.475f - 1e-6f)
        assertEquals("VTB1:r", QrScan.soleText(s, r1))
        for (r in listOf(r0, r1, QrScan.cropRegion(s, 2)!!)) for (v in r) assertTrue(v in 0f..1f)
        assertNull(QrScan.cropRegion(s, 5))
        assertNull(QrScan.cropRegion(s, -1))
        // рамка «Весь кадр» - все три кода: «Распознать» откажет, запасной строки нет
        assertEquals(3, QrScan.insideRegion(s, floatArrayOf(0f, 0f, 1f, 1f)))
        assertNull(QrScan.soleText(s, floatArrayOf(0f, 0f, 1f, 1f)))
    }

    @Test fun tapPicksTheCodeUnderTheFinger() {
        val big = spot(0.1f, 0.1f, 0.6f, 0.6f, "VTB1:big")
        val small = spot(0.3f, 0.3f, 0.4f, 0.4f, "VTB1:small")      // вложенный - выигрывает меньший
        val s = listOf(big, small)
        assertEquals(1, QrScan.hit(s, 0.35f, 0.35f))
        assertEquals(0, QrScan.hit(s, 0.15f, 0.5f))
        assertEquals(-1, QrScan.hit(s, 0.9f, 0.9f))
        assertEquals(0, QrScan.hit(s, 0.605f, 0.3f))                // небольшой допуск у края
    }

    @Test fun finderGeometryRejectsRandomTexture() {
        // нижний левый, верхний левый, верхний правый
        assertTrue(QrScan.plausibleFinders(floatArrayOf(10f, 110f, 10f, 10f, 110f, 10f)))
        assertTrue(QrScan.plausibleFinders(floatArrayOf(20f, 115f, 10f, 15f, 112f, 22f)))      // слегка повёрнут
        assertFalse("почти на одной прямой", QrScan.plausibleFinders(floatArrayOf(110f, 20f, 10f, 10f, 120f, 5f)))
        assertFalse("стороны 1:3", QrScan.plausibleFinders(floatArrayOf(10f, 40f, 10f, 10f, 110f, 10f)))
        assertFalse("крошечный", QrScan.plausibleFinders(floatArrayOf(0f, 5f, 0f, 0f, 5f, 0f)))
        assertFalse(QrScan.plausibleFinders(floatArrayOf(Float.NaN, 0f, 0f, 0f, 1f, 1f)))
        assertFalse(QrScan.plausibleFinders(floatArrayOf(1f, 2f)))
        // рамка по меткам: версия 1 (21 модуль), центры меток на 3,5 модуля от краёв
        val box = QrScan.boxFromFinders(floatArrayOf(35f, 175f, 35f, 35f, 175f, 35f), 21)!!
        assertEquals(0f, box[0], 2f); assertEquals(0f, box[1], 2f)
        assertEquals(210f, box[2], 3f); assertEquals(210f, box[3], 3f)
        assertNull(QrScan.boxFromFinders(floatArrayOf(1f, 1f, 1f, 1f, 1f, 1f), 21))
        val f = QrScan.toFractions(floatArrayOf(0f, 0f, 99f, 49f), 200, 100)
        assertEquals(0.5f, f[2], 1e-6f); assertEquals(0.5f, f[3], 1e-6f)
    }

    // ================================================================ 2. настоящее сканирование ZXing

    @Test fun scanFindsEveryCodeOnACollage() {
        val w = 1500; val h = 760
        val px = canvas(w, h)
        draw(px, w, brushA, 60, 60, 6)
        draw(px, w, brushB, 820, 100, 7)
        val spots = QrDecoder.scan(w, h, px)
        assertEquals(QrScan.Route.CROP, QrScan.route(spots))
        assertEquals(2, spots.size)
        // порядок чтения: левый код - «Код 1»
        assertTrue(spots[0].text!!.startsWith(QrScan.BRUSH_PREFIX + "A"))
        assertTrue(spots[1].text!!.startsWith(QrScan.BRUSH_PREFIX + "B"))
        assertTrue(spots[0].cx < 0.5f && spots[1].cx > 0.5f)
        // рамка вокруг кода 1 читает только его (в рамке один код)
        val r = QrScan.cropRegion(spots, 0)!!
        assertEquals(1, QrScan.insideRegion(spots, r))
        val x0 = (r[0] * w).toInt(); val y0 = (r[1] * h).toInt(); val x1 = (r[2] * w).toInt().coerceAtMost(w - 1); val y1 = (r[3] * h).toInt().coerceAtMost(h - 1)
        val sw = x1 - x0 + 1; val sh = y1 - y0 + 1
        val cut = IntArray(sw * sh) { i -> px[(y0 + i / sw) * w + x0 + i % sw] }
        val text = QrDecoder.decodeRegion(sw, sh, cut, intArrayOf(0, 0, sw - 1, sh - 1))
        assertNotNull(text)
        assertTrue(text!!.startsWith(QrScan.BRUSH_PREFIX + "A"))
    }

    @Test fun scanThreeCodesWithForeignOne() {
        val w = 1800; val h = 1200
        val px = canvas(w, h)
        draw(px, w, other, 80, 80, 8)
        draw(px, w, brushB, 900, 90, 7)
        draw(px, w, brushA, 300, 650, 6)
        val spots = QrDecoder.scan(w, h, px)
        assertEquals(3, spots.size)
        assertEquals(QrScan.Route.CROP, QrScan.route(spots))
        // окно открывается на первом коде кисти, а не на чужом QR
        val first = QrScan.initial(spots)
        assertTrue(spots[first].isBrush)
        assertEquals(1, spots.count { !it.isBrush && it.text != null })
    }

    @Test fun scanSingleAndEmptyImages() {
        val w = 1000; val h = 700
        val one = canvas(w, h).also { draw(it, w, brushB, 200, 120, 8) }
        val s1 = QrDecoder.scan(w, h, one)
        assertEquals(QrScan.Route.SINGLE, QrScan.route(s1))
        assertTrue(s1[0].isBrush)
        // чужой единственный QR - обычный путь, его отклонит BrushQr (NOT_BRUSH), без падения
        val foreign = canvas(w, h).also { draw(it, w, other, 200, 120, 9) }
        val s2 = QrDecoder.scan(w, h, foreign)
        assertEquals(QrScan.Route.SINGLE, QrScan.route(s2))
        assertFalse(s2[0].isBrush)
        assertNull(com.vibetoon.domain.paint.BrushQr.decode(s2[0].text!!, emptySet(), emptyMap()).result)
        // кодов нет - пусто, без исключений; крошечная картинка - пусто
        assertTrue(QrDecoder.scan(w, h, canvas(w, h)).isEmpty())
        assertTrue(QrDecoder.scan(10, 10, IntArray(100) { -1 }).isEmpty())
        // шум с крупными пятнами не даёт ложных кодов
        val rnd = java.util.Random(11)
        val noise = IntArray(800 * 600)
        for (by in 0 until 30) for (bx in 0 until 40) {
            val v = if (rnd.nextBoolean()) -0x1000000 else -1
            for (y in 0 until 20) for (x in 0 until 20) noise[(by * 20 + y) * 800 + bx * 20 + x] = v
        }
        assertTrue(QrDecoder.scan(800, 600, noise).size <= 1)
    }

    // ================================================================ 3. проводка: модель, окно, память

    @Test fun viewModelRoutesSeveralCodesToTheCropWindow() {
        val from = between(vm, "    fun importBrushQrFrom(uri: Uri) {", "    fun decodeBrushQrRegion(")
        assertTrue(from.contains("val several = read?.spots.orEmpty().take(com.vibetoon.domain.qr.QrScan.MAX_SPOTS)"))
        assertTrue(from.contains(".let { if (several.size >= 2) it.copy(frame = it.frame?.copy(spots = several)) else it }"))
        // копия для окна не получилась - исходник освобождается сразу
        assertTrue(from.contains("img?.recycle()"))
        val region = between(vm, "    fun decodeBrushQrRegion(l: Float, t: Float, r: Float, b: Float) {", "    fun importBrushQrText(")
        assertTrue(region.contains("com.vibetoon.domain.qr.QrScan.insideRegion(frame.spots, floatArrayOf(l, t, r, b)) >= 2"))
        assertTrue(region.contains("_brushImportStatus.value = st.copy(error = QR_FRAME_SEVERAL)"))
        assertTrue(region.contains("com.vibetoon.data.QrImages.decodeRegion(src, l, t, r, b) }.getOrNull() ?: known"))
        // проверка «несколько кодов в рамке» - до чтения (не тратит время и память на заведомо неверную рамку)
        assertTrue(region.indexOf("QR_FRAME_SEVERAL") < region.indexOf("viewModelScope.launch"))
        assertTrue(vm.contains("val multi: Boolean get() = spots.size >= 2"))
        assertTrue(vm.contains("fun dismissBrushImportStatus() { qrFrameSource = null; _brushImportStatus.value = null }"))
    }

    @Test fun imageReaderScansOnceAndFreesBitmaps() {
        val img = kt("data/QrImages.kt")
        val found = between(img, "    private fun found(bmp: Bitmap, keep: Boolean): UriRead? {", "\n    }\n")
        // пиксели читаются один раз: и общий скан, и прежний подробный поиск работают по одному массиву
        assertEquals(1, Regex("bmp\\.getPixels\\(").findAll(found).count())
        assertTrue(found.contains("QrDecoder.scan(w, h, px)"))
        assertTrue(found.contains("com.vibetoon.domain.qr.QrScan.Route.NONE -> decodePixels(w, h, px)"))
        // картинка не нужна дальше - освобождается в каждой ветке
        assertTrue(found.contains("if (keep) return UriRead(null, true, bmp, spots)\n            bmp.recycle()"))
        assertTrue(found.contains("if (text != null) { bmp.recycle(); return UriRead(text, true) }"))
        val dec = kt("data/QrDecoder.kt")
        assertFalse(dec.contains("import android"))
        assertTrue(dec.contains("fun scan(w: Int, h: Int, argb: IntArray): List<QrScan.Spot>"))
    }

    @Test fun cropWindowShowsCodesAndLetsPickByTap() {
        assertTrue(dlg.contains("if (frame.multi) {"))
        assertTrue(dlg.contains("Text(\"На фото несколько QR-кодов: \${spots.size}. Коснитесь нужного кода или обведите его рамкой и нажмите «Распознать»\""))
        assertTrue(dlg.contains("spot.isBrush -> \"Код \${i + 1} · кисть\""))
        assertTrue(dlg.contains("com.vibetoon.domain.qr.QrScan.cropRegion(spots, i)?.let { picked = i; region = it }"))
        assertTrue(dlg.contains("com.vibetoon.domain.qr.QrScan.hit(curSpots, p.x / size.width.coerceAtLeast(1), p.y / size.height.coerceAtLeast(1))"))
        // ручная правка рамки снимает выбор кода
        assertTrue(dlg.contains("{ region = it; picked = -1 }"))
        // одиночный режим (0.5.8) не изменился
        assertTrue(dlg.contains("Text(\"Автопоиск не нашёл QR-код. Обведите код рамкой и нажмите «Распознать»\""))
    }

    // ================================================================ 4. свёртка групп - только вид; имена

    @Test fun collapseIsViewOnly() {
        // `collapsed` используется только при сборке строк панели (не в рендере, ключах, текстурах и снимках Undo)
        val allowed = listOf("private var collapsed: Set<Int> = emptySet()", "collapsed = emptySet()", "collapsed = LayerTree.defaultCollapsed(",
            "TimelineReveal.expandFor(fresh, layers, collapsed)", "LayerTree.flatten(shownLayers(), collapsed)",
            "collapsed = if (collapse)", "collapsed = if (id in collapsed) collapsed - id else collapsed + id")
        val uses = vm.lines().filter { Regex("(?<![\\w.])collapsed(?!\\w)").containsMatchIn(it) && !it.contains("copy(collapsed") }
        assertTrue(uses.isNotEmpty())
        for (u in uses) assertTrue("лишнее использование свёртки: $u", allowed.any { u.contains(it) })
        val snap = between(vm, "    private fun snapshot() = Snapshot(", "\n")
        assertFalse(snap.contains("collapsed"))
        val toggle = between(vm, "    fun toggleGroup(id: Int) {", "\n    }")
        assertFalse(toggle.contains("pushScene") || toggle.contains("checkpoint") || toggle.contains("markDirty"))
        // свёрнутая группа: вложенные строки скрыты, видимость на холсте та же
        val ls = listOf(layer(3, 2), layer(2, 1, kind = 1), layer(1, -1, kind = 1), layer(4))
        assertEquals(listOf(4, 1), LayerTree.flatten(ls, setOf(1)).map { it.layer.id })
        assertTrue(LayerTree.isEffectivelyVisible(3, ls.associateBy { it.id }))
    }

    @Test fun doubleTapRenamesWithoutDelayingSingleTap() {
        val g = RowTapGate()
        // первый тап - сразу обычный (выбор / свёртка), без ожидания второго
        assertFalse(g.onTap(7, 1000, willToggle = true).double)
        // второй по той же строке в окне - имя; свёртку первого тапа вернуть
        val t = g.onTap(7, 1200, willToggle = true)
        assertTrue(t.double && t.revertToggle)
        // третий тап подряд - снова первый
        assertFalse(g.onTap(7, 1300, willToggle = true).double)
        // другая строка или поздно - не двойной
        assertFalse(g.onTap(8, 1350, willToggle = false).double)
        assertFalse(g.onTap(8, 1350 + RowTapGate.DOUBLE_TAP_MS + 1, willToggle = false).double)
        val s = g.onTap(8, 1350 + RowTapGate.DOUBLE_TAP_MS + 100, willToggle = false)
        assertTrue(s.double && !s.revertToggle)
        // сброс (долгое нажатие) - следующий тап первый
        g.onTap(9, 5000, false); g.reset()
        assertFalse(g.onTap(9, 5050, false).double)
        // часы назад (перезапуск) - не двойной
        g.onTap(10, 9000, false)
        assertFalse(g.onTap(10, 8000, false).double)
    }

    @Test fun renameIsWiredInTimelineAndBothLayerPanels() {
        assertTrue(tl.contains("val rowTaps = remember { com.vibetoon.domain.ui.RowTapGate() }"))
        assertFalse("onDoubleClick задерживал каждый тап на ~300 мс", between(tl, "for ((ri, r) in shownRows.withIndex())", "if (r.isGroup) Icon(").contains("onDoubleClick"))
        for (p in listOf("ui/shell/CleanLayersPanel.kt", "ui/shell/EditorShell.kt")) {
            val s = kt(p)
            assertTrue(p, s.contains("val rowTaps = remember { com.vibetoon.domain.ui.RowTapGate() }"))
            assertTrue(p, s.contains("if (t != null && t.double) { if (t.revertToggle) vm.toggleGroup(l.id); renameFor = l.id }"))
            assertTrue(p, s.contains("vm.renameLayer(rid, nm.text)"))
        }
        val ren = between(vm, "    fun renameLayer(id: Int, name: String) {", "    fun layerNameOrNull(")
        assertTrue(ren.contains("checkpoint(\"rename\$id\", force = true)") && ren.contains("markDirty()"))
        // Undo/Redo возвращают имя: свойства слоёв - в снимке истории
        assertTrue(between(vm, "    private fun snapshot() = Snapshot(", "\n").contains("layerProps"))
        assertTrue(between(vm, "    private fun restore(snap: Snapshot) {", "\n    }\n").contains("setProps(snap.lprops)"))
        assertEquals("Голова", CleanLayersSpec.renamed("  Голова\n", "Слой 1"))
        assertNull("то же имя - без записи в историю", CleanLayersSpec.renamed("Слой 1", "Слой 1"))
        assertNull(CleanLayersSpec.renamed("   ", "Слой 1"))
    }

    @Test fun layerAndGroupNamesRoundTripInTsproj() {
        val meta = ProjectMeta("p", "n", 100, 100)
        val props = mapOf(5 to LayerProps(name = "Рука левая"), 900001 to LayerProps(name = "Персонаж · поза 2", visible = false))
        val back = ProjectJson.decode(ProjectJson.encode(ProjectData(meta, layerProps = props))).getOrThrow()
        assertEquals("Рука левая", back.layerProps[5]?.name)
        assertEquals("Персонаж · поза 2", back.layerProps[900001]?.name)
        assertEquals(false, back.layerProps[900001]?.visible)
    }

    // ================================================================ 5. флажки, ножницы и края - граничные случаи

    @Test fun flagsScissorsAndEdgesAtProjectBounds() {
        val dur = 96
        // флажки на краях проекта и за ними
        assertEquals(listOf(0, 95), TimelineFlags.add(TimelineFlags.add(emptyList(), 0), 95))
        val (cl, cn) = TimelineFlags.clampTo(listOf(0, 50, 120), mapOf(120 to "хвост", 50 to "припев"), dur)
        assertTrue(cl.all { it in 0 until dur })
        assertEquals("припев", cn[50])
        // перенос на занятый кадр - флажки сливаются, подпись переносимого остаётся; за край - на последний кадр
        assertEquals(listOf(20) to mapOf(20 to "a"), TimelineFlags.move(listOf(10, 20), mapOf(10 to "a"), 10, 20, dur))
        assertEquals(listOf(95), TimelineFlags.move(listOf(10), emptyMap(), 10, 500, dur)!!.first)
        assertNull(TimelineFlags.move(listOf(10), emptyMap(), 11, 30, dur))
        // ножницы: на краю плашки не режут, внутри - режут
        val clips = listOf(Clip(0, 24), Clip(24, 48))
        assertTrue(TimelineSplit.clipsInside(clips, 24).isEmpty())
        assertTrue(TimelineSplit.clipsInside(clips, 0).isEmpty())
        assertEquals(setOf(1), TimelineSplit.clipsInside(clips, 30).keys)
        val cells = listOf(FrameCell(0, "a.png"), FrameCell(12, "b.png", hold = 6))
        assertNull("плейхед на начале рисунка", TimelineSplit.cells(cells, setOf(12), 12, dur) { "x.png" })
        val cut = TimelineSplit.cells(cells, setOf(12), 15, dur) { "b2.png" }!!
        assertEquals(listOf(0, 12, 15), cut.cells.map { it.start })
        assertEquals(3, cut.cells[1].hold); assertEquals(3, cut.cells[2].hold)
        // края группы плашек: не раньше 0, не дальше конца проекта, не короче минимальной длины
        val sel = mapOf(1 to Clip(4, 40), 2 to Clip(10, 90))
        assertEquals(-4, ClipGroupEdge.clampDelta(sel.values, ClipGroupEdge.START, -50, dur))
        assertEquals(6, ClipGroupEdge.clampDelta(sel.values, ClipGroupEdge.END, 50, dur))
        val shrink = ClipGroupEdge.clampDelta(sel.values, ClipGroupEdge.END, -500, dur)
        for (c in ClipGroupEdge.apply(sel, ClipGroupEdge.END, shrink).values) assertTrue(c.end - c.start >= Clip.MIN_LENGTH)
        assertEquals(0, ClipGroupEdge.clampDelta(emptyList(), ClipGroupEdge.END, 5, dur))
    }

    @Test fun heavyCharacterScenarioKeepsNamesFlagsAndClips() {
        // персонаж: группа «Персонаж» -> группа «Поза 1» -> части тела; музыка; флажки по долям; ножницы и края по выделению
        val ls = listOf(layer(11, 10), layer(12, 10), layer(13, 10), layer(10, 1, kind = 1), layer(21, 20), layer(20, 1, kind = 1), layer(1, -1, kind = 1), layer(30))
        val open = LayerTree.flatten(ls, emptySet()).map { it.layer.id }
        val shut = LayerTree.flatten(ls, setOf(10, 20)).map { it.layer.id }
        assertTrue(shut.containsAll(listOf(1, 10, 20, 30)) && 11 !in shut && 21 !in shut)
        assertEquals(open, LayerTree.flatten(ls, emptySet()).map { it.layer.id })
        // свёрнутые части по-прежнему видимы на холсте и в Play
        val byId = ls.associateBy { it.id }
        for (id in listOf(11, 12, 13, 21)) assertTrue(LayerTree.isEffectivelyVisible(id, byId))
        var flags = listOf(0, 24, 48, 72)
        var names = mapOf(24 to "куплет", 48 to "припев")
        val parts = mapOf(11 to Clip(0, 48), 12 to Clip(24, 72), 13 to Clip(24, 96))
        val cut = TimelineSplit.clipsInside(parts.values.toList(), 36)
        assertEquals(3, cut.size)
        val grown = ClipGroupEdge.apply(parts, ClipGroupEdge.END, ClipGroupEdge.clampDelta(parts.values, ClipGroupEdge.END, 12, 96))
        assertEquals(parts, grown)                                         // плашка 13 уже у конца - сдвиг 0, ничего не меняется
        names = TimelineFlags.rename(flags, names, 72, "финал")!!
        val moved = TimelineFlags.move(flags, names, 72, 70, 96)!!
        flags = moved.first; names = moved.second
        assertEquals(listOf(0, 24, 48, 70), flags)
        assertEquals("финал", names[70])
        // всё вместе переживает сохранение в .tsproj
        val meta = ProjectMeta("p", "n", 100, 100)
        val props = mapOf(10 to LayerProps(name = "Поза 1"), 11 to LayerProps(name = "Голова"))
        val data = ProjectData(meta, clips = grown, markers = flags, markerNames = names, layerProps = props)
        val back = ProjectJson.decode(ProjectJson.encode(data)).getOrThrow()
        assertEquals(flags, back.markers)
        assertEquals(names, back.markerNames)
        assertEquals("Поза 1", back.layerProps[10]?.name)
        assertEquals(grown.mapValues { it.value.start to it.value.end }, back.clips.mapValues { it.value.start to it.value.end })
    }

    // ================================================================ 6. переводы и документы

    @Test fun newStringsTranslated() {
        val ruXml = src("res/values/strings.xml")
        for (ru in listOf("На фото несколько QR-кодов: {}. Коснитесь нужного кода или обведите его рамкой и нажмите «Распознать»",
                "Код {} · кисть", "Код {} · другой QR", "Код {} · не прочитан",
                "В рамке несколько QR-кодов: оставьте в ней один код кисти",
                "Ни один из найденных кодов не похож на код кисти VibeToon",
                "Не удалось открыть картинку: выберите PNG или JPEG с QR-кодом")) {
            val name = Regex("<string name=\"(\\w+)\">" + Regex.escape(ru) + "</string>").find(ruXml)?.groupValues?.get(1)
            assertNotNull(ru, name)
            for (dir in listOf("values-en", "values-ja", "values-zh-rCN"))
                assertTrue("$dir: $ru", src("res/$dir/strings.xml").contains("name=\"$name\""))
        }
    }

    @Test fun docsDescribeTheRelease() {
        fun doc(path: String) = file("../docs/$path").takeIf { it.exists() }?.readText() ?: File("docs/$path").readText()
        assertTrue(doc("CHANGELOG_RU.md").contains("## 0.8.5"))
        assertTrue(doc("RELEASE_NOTES_RU.md").contains("# VibeToon 0.8."))
        assertTrue(doc("RELEASE_NOTES_RU.md").contains("0.6.1–0.8.5"))
        assertTrue(doc("testing/TESTING_GUIDE_RU.md").contains("## 139. 0.8.5"))
        assertTrue(doc("SPRINT_SETTINGS_RU.md").contains("#### 0.8.5"))
    }
}
