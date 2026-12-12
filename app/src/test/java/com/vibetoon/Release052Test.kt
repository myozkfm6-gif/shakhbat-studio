package com.vibetoon

import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.OnionPlayback
import com.vibetoon.domain.project.OnionSettings
import com.vibetoon.domain.project.OnionSkin
import com.vibetoon.domain.ui.EyedropperSession
import com.vibetoon.domain.ui.ReferenceView
import com.vibetoon.domain.ui.ReferenceWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.5.2: калька при Play без рассинхрона и загрузок (призраки - текстуры Play своих рисунков в таблице псевдонимов,
 * считаются до сборки сцены кадра, без готовой текстуры - скрыты, облегчённый режим), окно референса (размер за
 * стороны и уголки, сдвиг/масштаб/поворот картинки, «Сбросить вид», пипетка по референсу) и пипетка с каплей
 * (цвет на лету, запросы к GL не копятся, цвет применяется при отпускании).
 */
class Release052Test {

    private fun file(p: String): File = listOf(File(p), File("app/$p")).first { it.exists() }
    private fun kt(p: String) = file("src/main/java/com/vibetoon/$p").readText()
    private fun cpp(p: String) = file("src/main/cpp/$p").readText()

    private fun body(text: String, start: String): String {
        val i = text.indexOf(start)
        assertTrue("нет $start", i >= 0)
        var depth = 0; var j = text.indexOf('{', i); val from = j
        while (j < text.length) {
            if (text[j] == '{') depth++ else if (text[j] == '}') { depth--; if (depth == 0) break }
            j++
        }
        return text.substring(from, j + 1)
    }

    private val vm by lazy { kt("ui/MainViewModel.kt") }

    // ---------------------------------------------------------------- 1. калька при Play

    private val cells = listOf(FrameCell(0, "a.png"), FrameCell(4, "b.png"), FrameCell(8, "c.png"), FrameCell(12, "d.png"), FrameCell(16, "e.png"))

    @Test fun lightPlaybackCapsDepthOnlyDuringPlay() {
        val s = OnionSettings(before = 3, after = 2)
        assertEquals(s, OnionPlayback.effective(s, playing = false))   // пауза - всё по настройкам
        val p = OnionPlayback.effective(s, playing = true)
        assertEquals(1, p.before); assertEquals(1, p.after)
        assertEquals(0, OnionPlayback.effective(s.copy(before = 0), true).before)   // 0 остаётся 0
        assertEquals(s.copy(playLight = false), OnionPlayback.effective(s.copy(playLight = false), true))
        // при Play облегчённо: по одному призраку с каждой стороны, на паузе - все
        assertEquals(2, OnionSkin.plan(cells, 9, p).size)
        assertEquals(4, OnionSkin.plan(cells, 9, s).size)   // до: b, a; после: d, e
    }

    @Test fun ghostsAlwaysMatchTheShownFrame() {
        // Play кадр за кадром: призраки кадра f - соседи именно рисунка кадра f (ни прошлого, ни следующего кадра)
        val s = OnionPlayback.effective(OnionSettings(), playing = true)
        for (f in 0 until 20) {
            val active = cells.indexOfLast { it.start <= f }
            val g = OnionSkin.plan(cells, f, s)
            val before = g.filter { it.before }.map { it.cell.file }
            val after = g.filter { !it.before }.map { it.cell.file }
            assertEquals("кадр $f", cells.getOrNull(active - 1)?.let { listOf(it.file) } ?: emptyList<String>(), before)
            assertEquals("кадр $f", cells.getOrNull(active + 1)?.let { listOf(it.file) } ?: emptyList<String>(), after)
            assertFalse("призрак не совпадает с текущим рисунком", g.any { it.cell.file == cells[active].file })
        }
    }

    @Test fun ghostAliasDuringPlayIsPlayTextureOrHidden() {
        // Play: только текстура Play этого рисунка, иначе скрыт (не прошлый рисунок места призрака)
        assertEquals(OnionPlayback.Alias(1_400_000_123, OnionPlayback.HIDE), OnionPlayback.alias(true, 1_400_000_123, slotCurrent = false))
        assertEquals(OnionPlayback.Alias(1_400_000_123, OnionPlayback.HIDE), OnionPlayback.alias(true, 1_400_000_123, slotCurrent = true))
        assertEquals(OnionPlayback.Alias(OnionPlayback.OWN, OnionPlayback.HIDE), OnionPlayback.alias(true, null, slotCurrent = true))
        // пауза: рисунок уже в своей текстуре - полное качество, без подмены
        assertNull(OnionPlayback.alias(false, 1_400_000_123, slotCurrent = true))
        // пауза: полный рисунок ещё грузится - текстура Play того же рисунка, затем своя
        assertEquals(OnionPlayback.Alias(1_400_000_123, OnionPlayback.OWN), OnionPlayback.alias(false, 1_400_000_123, slotCurrent = false))
        assertNull(OnionPlayback.alias(false, null, slotCurrent = false))
        // призрак слоя без кадров - живая текстура слоя (своя подмена)
        assertNull(OnionPlayback.alias(true, 5, slotCurrent = false, live = true))
    }

    @Test fun noGhostUploadsDuringPlay() {
        assertFalse(OnionPlayback.needsUpload(playing = true, live = false, shownFile = "a.png", file = "b.png"))
        assertTrue(OnionPlayback.needsUpload(playing = false, live = false, shownFile = "a.png", file = "b.png"))
        assertFalse(OnionPlayback.needsUpload(playing = false, live = false, shownFile = "b.png", file = "b.png"))
        assertFalse(OnionPlayback.needsUpload(playing = false, live = true, shownFile = null, file = "live:1"))
    }

    @Test fun prefetchCoversGhostsAhead() {
        assertEquals(2, OnionPlayback.prefetchAhead(2, onionShown = false, settings = OnionSettings(after = 4, step = 4)))
        assertEquals(2, OnionPlayback.prefetchAhead(2, true, OnionSettings(after = 1)))
        assertEquals(5, OnionPlayback.prefetchAhead(2, true, OnionSettings(after = 2, step = 2)))
        assertEquals(17, OnionPlayback.prefetchAhead(2, true, OnionSettings(after = 4, step = 4)))
        assertEquals(2, OnionPlayback.prefetchAhead(2, true, OnionPlayback.effective(OnionSettings(after = 4, step = 1), true)))
    }

    @Test fun playLightSettingPersists() {
        val s = OnionSettings(playLight = false)
        val text = OnionSkin.encode(s)
        assertTrue(text.contains("lt=0"))
        assertEquals(s, OnionSkin.decode(text))
        assertTrue("старые строки - облегчённо по умолчанию", OnionSkin.decode("v1;b=2;a=2;pl=1").playLight)
        assertTrue(OnionSettings().playLight)
    }

    @Test fun hideConstantMatchesNative() {
        assertEquals(-2, OnionPlayback.HIDE)
        val h = cpp("render/TexAlias.h")
        assertTrue(h.contains("constexpr int kHideWhenMissing = -2;"))
        val r = body(cpp("render/Renderer.cpp"), "const Renderer::Tex* Renderer::resolveTex(int layerId, float rect[4]) const {")
        assertTrue(r.contains("if (texalias::hideWhenMissing(al.fallback)) return nullptr;"))
        // скрытый призрак не считается «нехваткой текстуры» (кадр экспорта/снимка не ждёт его)
        assertTrue(cpp("render/Renderer.cpp").contains("if (it.opacity > 0.001f && !aliasHidden(it.layerId)) ++stats_.missing;"))
        assertTrue(file("src/test/cpp/TexAliasTest.cpp").readText().contains("hideWhenMissing(kHideWhenMissing)"))
    }

    @Test fun onionWiringSyncWithFrame() {
        val sf = body(vm, "fun setFrame(frame: Int)")
        assertTrue(sf.contains("ghosts = onionGhostsAt(f)"))
        assertTrue("призраки кадра - до сборки его сцены", sf.indexOf("ghosts = onionGhostsAt(f)") < sf.indexOf("pushScene()"))
        val r = body(vm, "private fun refreshOnion()")
        assertTrue(r.contains("if (playing) { pushScene(); RenderHost.view?.requestRender(); return }"))
        assertTrue("при Play нет загрузок", r.indexOf("if (playing) {") < r.indexOf("viewModelScope.launch"))
        val al = body(vm, "private fun onionGhostAliases()")
        assertTrue(al.contains("ensurePlayCell(pid, m, g.file, key, holdFrame = false)"))
        assertTrue(al.contains("OnionPlayback.alias(playing, tex, ghostShown[g.id] == g.file)"))
        assertTrue(body(vm, "private fun buildAliases(").contains("val onionAl = onionGhostAliases()"))
        val pre = body(vm, "private fun prebuildPlayScene(")
        assertTrue(pre.contains("ghosts = onionGhostsAt(f)") && pre.contains("ghosts = keepGhosts"))
        assertTrue(body(vm, "private fun prefetchPlayCells(").contains("OnionPlayback.prefetchAhead(PLAY_CELL_AHEAD"))
        assertTrue(body(vm, "fun play()").contains("if (_onion.value) refreshOnion()"))
        assertTrue(body(vm, "private fun onionGhostsAt(").contains("OnionPlayback.effective(st, _playing.value)"))
        assertTrue(vm.contains("if (e.id >= GHOST_BASE && e.id < FORM_TEX_BASE) ghostShown.remove(e.id)"))
        assertTrue(kt("ui/timeline/OnionSkinDialog.kt").contains("s.copy(playLight = it)"))
    }

    // ---------------------------------------------------------------- 2. окно референса

    @Test fun referenceWindowResizesByEdgesAndCorners() {
        val f = ReferenceWindow.Frame(200f, 100f, 300f)
        val a = 1.5f
        val right = ReferenceWindow.resizeEdge(f, ReferenceWindow.Edge.RIGHT, 50f, 0f, a, 1000f, 700f)
        assertEquals(200f, right.x, 0.01f); assertEquals(350f, right.w, 0.01f)
        assertEquals(0f, right.h, 0.01f)   // ширина без нижнего края - высота по пропорциям, как раньше
        val left = ReferenceWindow.resizeEdge(f, ReferenceWindow.Edge.LEFT, -40f, 0f, a, 1000f, 700f)
        assertEquals(160f, left.x, 0.01f); assertEquals(340f, left.w, 0.01f)   // правый край на месте
        val bottom = ReferenceWindow.resizeEdge(f, ReferenceWindow.Edge.BOTTOM, 0f, 80f, a, 1000f, 700f)
        assertEquals(200f + 80f, bottom.h, 0.01f)
        assertEquals(ReferenceWindow.BAR + 280f, ReferenceWindow.size(bottom, a, 1000f, 700f).second, 0.01f)
        val corner = ReferenceWindow.resizeEdge(f, ReferenceWindow.Edge.BOTTOM_LEFT, 30f, -100f, a, 1000f, 700f)
        assertEquals(230f, corner.x, 0.01f); assertEquals(270f, corner.w, 0.01f); assertEquals(100f, corner.h, 0.01f)
        val br = ReferenceWindow.resizeEdge(f, ReferenceWindow.Edge.BOTTOM_RIGHT, 20f, 20f, a, 1000f, 700f)
        assertEquals(320f, br.w, 0.01f); assertEquals(220f, br.h, 0.01f)
    }

    @Test fun referenceWindowResizeLimits() {
        val f = ReferenceWindow.Frame(200f, 100f, 300f)
        assertEquals(ReferenceWindow.MIN_W, ReferenceWindow.resizeEdge(f, ReferenceWindow.Edge.RIGHT, -999f, 0f, 1f, 1000f, 700f).w, 0.01f)
        assertEquals(1000f * ReferenceWindow.MAX_FRACTION, ReferenceWindow.resizeEdge(f, ReferenceWindow.Edge.RIGHT, 9999f, 0f, 1f, 1000f, 700f).w, 0.01f)
        val l = ReferenceWindow.resizeEdge(f, ReferenceWindow.Edge.LEFT, -9999f, 0f, 1f, 1000f, 700f)
        assertTrue(l.x >= 0f && l.w <= 1000f * ReferenceWindow.MAX_FRACTION + 0.01f)
        assertEquals(500f, l.x + l.w, 0.01f)
        val low = ReferenceWindow.resizeEdge(f, ReferenceWindow.Edge.BOTTOM, 0f, -9999f, 1f, 1000f, 700f)
        assertEquals(ReferenceWindow.MIN_H, low.h, 0.01f)
        val tall = ReferenceWindow.resizeEdge(f, ReferenceWindow.Edge.BOTTOM, 0f, 9999f, 1f, 1000f, 700f)
        val (_, h) = ReferenceWindow.size(tall, 1f, 1000f, 700f)
        assertTrue(tall.y + h <= 700f + 0.01f)
        val c = f.copy(collapsed = true)
        assertEquals(c, ReferenceWindow.resizeEdge(c, ReferenceWindow.Edge.BOTTOM_RIGHT, 50f, 50f, 1f, 1000f, 700f))
        assertEquals(f, ReferenceWindow.resizeEdge(f, ReferenceWindow.Edge.RIGHT, Float.NaN, 0f, 1f, 1000f, 700f))
        // старые рамки (без h) читаются как раньше
        assertEquals(ReferenceWindow.BAR + 300f, ReferenceWindow.size(ReferenceWindow.Frame(0f, 0f, 300f), 1f, 1000f, 700f).second, 0.01f)
    }

    @Test fun referenceViewGestureKeepsPointUnderFingers() {
        val boxW = 300f; val boxH = 200f; val iw = 600; val ih = 400
        // без жестов: центр области - центр картинки
        assertEquals(300 to 200, ReferenceView.toImage(150f, 100f, boxW, boxH, iw, ih, ReferenceView.IDENTITY))
        // щипок вокруг (60, 50): масштаб x2 и поворот 30°; пиксель под центром жеста остаётся там же
        val before = ReferenceView.toImage(60f, 50f, boxW, boxH, iw, ih, ReferenceView.IDENTITY)!!
        val v = ReferenceView.gesture(ReferenceView.IDENTITY, boxW, boxH, 60f, 50f, 0f, 0f, 2f, 30f)
        assertEquals(2f, v.zoom, 1e-4f); assertEquals(30f, v.rotation, 1e-4f)
        val (sx, sy) = ReferenceView.toBox(before.first + 0.5f, before.second + 0.5f, boxW, boxH, iw, ih, v)
        assertEquals(60f, sx, 1.5f); assertEquals(50f, sy, 1.5f)
        // сдвиг двигает картинку вместе с пальцем
        val moved = ReferenceView.gesture(v, boxW, boxH, 60f, 50f, 25f, -10f, 1f, 0f)
        assertEquals(v.panX + 25f, moved.panX, 1e-3f); assertEquals(v.panY - 10f, moved.panY, 1e-3f)
        // обратимость точка <-> пиксель на повёрнутом виде
        val p = ReferenceView.toImage(200f, 120f, boxW, boxH, iw, ih, v)
        assertNotNull(p)
        val back = ReferenceView.toBox(p!!.first + 0.5f, p.second + 0.5f, boxW, boxH, iw, ih, v)
        assertEquals(200f, back.first, 2f); assertEquals(120f, back.second, 2f)
    }

    @Test fun referenceViewLimitsAndOutside() {
        val far = ReferenceView.gesture(ReferenceView.IDENTITY, 300f, 200f, 0f, 0f, 0f, 0f, 1000f, 0f)
        assertEquals(ReferenceView.MAX_ZOOM, far.zoom, 1e-4f)
        assertEquals(ReferenceView.MIN_ZOOM, ReferenceView.gesture(ReferenceView.IDENTITY, 300f, 200f, 0f, 0f, 0f, 0f, 0.0001f, 0f).zoom, 1e-4f)
        assertEquals(-170f, ReferenceView.normalizeDeg(190f), 1e-4f)
        assertEquals(ReferenceView.IDENTITY, ReferenceView.gesture(ReferenceView.IDENTITY, 300f, 200f, 10f, 10f, Float.NaN, 0f, Float.NaN, Float.NaN))
        // картинка 600x200 вписана в 300x200 по ширине: поля сверху и снизу - мимо картинки
        assertNull(ReferenceView.toImage(150f, 10f, 300f, 200f, 600, 200, ReferenceView.IDENTITY))
        assertNotNull(ReferenceView.toImage(150f, 100f, 300f, 200f, 600, 200, ReferenceView.IDENTITY))
        assertNull(ReferenceView.toImage(150f, 100f, 0f, 0f, 600, 200, ReferenceView.IDENTITY))
        assertTrue(ReferenceView.IDENTITY.isIdentity)
    }

    @Test fun referenceWindowWiring() {
        val ov = kt("ui/ReferenceWindowOverlay.kt")
        assertTrue(ov.contains("ReferenceWindow.resizeEdge(f, edge, drag.x / density, drag.y / density, aspect, areaW, areaH)"))
        for (e in listOf("LEFT", "RIGHT", "BOTTOM", "BOTTOM_LEFT", "BOTTOM_RIGHT")) assertTrue(e, ov.contains("handle(ReferenceWindow.Edge.$e,"))
        assertTrue(ov.contains("ReferenceView.gesture(v, boxW, boxH, centroid.x, centroid.y, pan.x, pan.y, zoom, rot)"))
        assertTrue(ov.contains("rotationZ = view.rotation"))
        assertTrue(ov.contains("L(\"Сбросить вид\")") && ov.contains("vm::resetReferenceView"))
        assertTrue(ov.contains("vm.referencePickByTool()") && ov.contains("withTimeoutOrNull(holdMs)"))
        assertTrue(ov.contains("EyedropperLoupeLayer(vm, EyedropperSession.Source.REFERENCE)"))
        for (bad in listOf("RenderHost", "setScene", "markDirty", "SceneData", "RenderNative")) assertFalse(bad, ov.contains(bad))
        assertTrue(body(vm, "fun loadReference(").contains("_referenceView.value = com.vibetoon.domain.ui.ReferenceView.IDENTITY"))
        assertTrue(body(vm, "fun referencePixel(").contains("asAndroidBitmap().getPixel(x, y)"))
        assertTrue(vm.contains("fun referencePickByTool(): Boolean = _eyedropper.value || _rasterTool.value == RasterTool.PIPETTE"))
    }

    // ---------------------------------------------------------------- 3. пипетка с каплей

    @Test fun eyedropperCoalescesSamplesAndCommitsOnRelease() {
        val s = EyedropperSession()
        val p0 = s.begin(EyedropperSession.Source.CANVAS, 10f, 20f)
        assertEquals(EyedropperSession.Point(10f, 20f), p0)
        val t = s.token
        // пока ответа нет, сдвиги только запоминаются (последний)
        assertNull(s.move(11f, 21f)); assertNull(s.move(15f, 25f))
        assertEquals(15f, s.loupe!!.x, 0f)   // капля сразу идёт за пальцем
        val st = s.result(t, 0xFF112233.toInt())
        assertEquals(EyedropperSession.Point(15f, 25f), st.next)   // свежая точка - сразу после ответа
        assertEquals(0xFF112233.toInt(), s.loupe!!.color)   // цвет на лету
        // палец отпущен, а ответ на последнюю точку ещё в пути - цвет применится, когда он придёт
        assertNull(s.end(commit = true))
        assertTrue(s.waitingToCommit)
        val done = s.result(t, 0xFF445566.toInt())
        assertEquals(0xFF445566.toInt(), done.commit)
        assertFalse(s.active)
    }

    @Test fun eyedropperCancelStaleAndOutside() {
        val s = EyedropperSession()
        s.begin(EyedropperSession.Source.CANVAS, 0f, 0f)
        val old = s.token
        s.result(old, 0xFF000000.toInt())
        assertNull("отмена - цвет не меняется", s.end(commit = false))
        s.begin(EyedropperSession.Source.REFERENCE, 0f, 0f)
        assertEquals(EyedropperSession.Step(null, null), s.result(old, 0xFFFFFFFF.toInt()))   // ответ прошлого сеанса
        s.result(s.token, null)   // мимо картинки
        assertNull(s.loupe!!.color)
        assertNull("нет цвета - нечего применять", s.end(true))
        // ответ GL не пришёл - страховка берёт последний показанный цвет
        s.begin(EyedropperSession.Source.CANVAS, 0f, 0f)
        val t = s.token
        s.result(t, 0xFFABCDEF.toInt())
        s.move(5f, 5f)
        assertNull(s.end(true))
        assertEquals(0xFFABCDEF.toInt(), s.forceEnd(t))
        assertNull(s.forceEnd(t))
    }

    @Test fun referencePixelAlpha() {
        assertNull(EyedropperSession.opaqueOrNull(0x00FF0000))
        assertEquals(0xFF336699.toInt(), EyedropperSession.opaqueOrNull(0x80336699.toInt()))   // настоящий цвет, непрозрачным
        assertEquals(0xFF336699.toInt(), EyedropperSession.opaqueOrNull(0xFF336699.toInt()))
    }

    @Test fun eyedropperWiring() {
        val down = body(vm, "fun rasterDown(")
        assertTrue(down.contains("canvasPickBegin(sx, sy)") && down.contains("rasterMode = 10"))
        assertTrue(body(vm, "fun rasterMove(").contains("if (rasterMode == 10) { canvasPickMove(sx, sy); return }"))
        assertTrue(body(vm, "fun rasterUp(").contains("if (rasterMode == 10) canvasPickEnd(commit = true)"))
        assertTrue(body(vm, "fun rasterCancel(").contains("if (rasterMode == 10) canvasPickEnd(commit = false)"))
        assertTrue(body(vm, "fun pickBrushOnLongPress(").contains("canvasPickBegin(x, y)"))
        assertTrue(body(vm, "fun finishCanvasGesture(").contains("canvasPickEnd(commit = true)"))
        val req = body(vm, "private fun requestCanvasSample(")
        assertTrue("мимо холста - нет цвета", req.contains("c.first in 0f..canvasW.toFloat() && c.second in 0f..canvasH.toFloat()"))
        assertTrue(req.contains("view!!.sampleColor(p.x.toInt(), p.y.toInt())"))
        val main = kt("ui/MainScreen.kt")
        assertTrue(main.contains("EyedropperLoupeLayer(vm, com.vibetoon.domain.ui.EyedropperSession.Source.CANVAS)"))
        assertTrue(main.contains("vm.canvasPickMove(it.position.x, it.position.y)"))
        val loupe = kt("ui/EyedropperLoupe.kt")
        assertTrue(loupe.contains("drawCircle(Color(color or (0xFF shl 24)), r, center)"))
        assertTrue(loupe.contains("val below = tip.y - lift - outer < 0f"))
        // пипетка палитры (текст/эффект) получает цвет капли, а не кисть
        assertTrue(body(vm, "private fun commitPick(").contains("applyPickedColor(c.toLong() and 0xFFFFFFFFL)"))
    }

    // ---------------------------------------------------------------- переводы и уроки

    private val newStrings = listOf(
        "Облегчённо при Play: по 1 рисунку до и после", "Сбросить вид", "Пипетка: ведите по холсту, отпустите - цвет взят",
        "Приблизьте и поверните образец", "Цвет с референса"
    )

    @Test fun translationsInFourLanguages() {
        val v = listOf("values", "values-en", "values-zh-rCN", "values-ja").associateWith { file("src/main/res/$it/strings.xml").readText() }
        for (s in newStrings) assertTrue(s, v.getValue("values").contains(s))
        val en = mapOf("Reset view" to "表示をリセット", "Light during Play: 1 drawing before and after" to "再生中は軽量表示：前後1枚ずつ",
            "Color from the reference" to "資料から色を取る", "Zoom and rotate the reference" to "資料を拡大・回転する")
        for ((e, j) in en) { assertTrue(e, v.getValue("values-en").contains(e)); assertTrue(j, v.getValue("values-ja").contains(j)) }
        for (z in listOf("重置视图", "播放时精简：前后各 1 张绘画", "从参考图取色", "缩放和旋转参考图", "取色器：在画布上拖动，松开即取色"))
            assertTrue(z, v.getValue("values-zh-rCN").contains(z))
        val table = kt("ui/i18n/I18nTable.kt")
        for (s in newStrings) assertTrue(s, table.contains("\"$s\""))
        // короткие подписи помещаются: переключатель в диалоге кальки и подсказка инструмента в одну строку
        for (s in listOf("Light during Play: 1 drawing before and after", "再生中は軽量表示：前後1枚ずつ", "播放时精简：前后各 1 张绘画")) assertTrue(s, s.length <= 48)
        for (s in listOf("Color Picker: drag over the canvas, release to pick the color", "スポイト：キャンバスをなぞり、離すと色を取得")) assertTrue(s, s.length <= 64)
    }

    @Test fun tutorialsUpdated() {
        val t = kt("ui/projects/TutorialsScreen.kt")
        assertTrue(t.contains("TutorialStep(\"Приблизьте и поверните образец\""))
        assertTrue(t.contains("TutorialStep(\"Цвет с референса\""))
        assertTrue(t.contains("за левую, правую или нижнюю сторону и за нижние уголки"))
        assertTrue(t.contains("над ним появится капля с цветом под остриём"))
        assertTrue(t.contains("«Облегчённо при Play…»"))
        // шаги не длиннее 380 знаков (карточка урока)
        val step = Regex("TutorialStep\\(\"[^\"]+\", \"([^\"]+)\"")
        for (m in step.findAll(t)) {
            val text = m.groupValues[1]
            if (text.contains("капля") || text.contains("Облегчённо") || text.contains("Сбросить вид") || text.contains("нижние уголки"))
                assertTrue(text.take(40), text.length <= 380)
        }
    }
}
