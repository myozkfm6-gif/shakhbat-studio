package com.vibetoon

import com.vibetoon.domain.anim.LiquifyHistory
import com.vibetoon.domain.anim.LiquifyMath
import com.vibetoon.domain.anim.LiquifySource
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.OnionPlayback
import com.vibetoon.domain.project.OnionSettings
import com.vibetoon.domain.project.OnionSkin
import com.vibetoon.domain.raster.IRect
import com.vibetoon.domain.ui.CleanLayersSpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.5.3: спринт по отзыву пользователя.
 *  1) Liquify + Undo в покадровой анимации: после вставки кадра и 4+ мазков кистью Liquify показывал ПЕРВЫЙ кадр поверх
 *     текущего, а Undo оставлял квадратные «окаймовки» мазков (LiquifySource, LiquifyMath.bounds, проводка VM);
 *  2) калька без цветного оттенка - «Призраки: Цветные / Без цвета (полупрозрачные)»;
 *  3) окно «Имя слоя» - поле в фокусе, имя выделено целиком;
 *  4) урок «Иерархия трансформаций» - пошаговые шаги, 5) минимальные и желательные требования к устройству в документах.
 */
class Release053Test {
    private fun file(p: String): File = listOf(File(p), File("app/$p"), File("../$p")).first { it.exists() }
    private fun kt(path: String) = file("src/main/java/com/vibetoon/$path").readText()
    private val vm by lazy { kt("ui/MainViewModel.kt") }
    private fun body(src: String, head: String): String {
        val i = src.indexOf(head)
        assertTrue("нет $head", i >= 0)
        val open = src.indexOf('{', i)
        var depth = 0
        for (k in open until src.length) {
            if (src[k] == '{') depth++
            if (src[k] == '}') { depth--; if (depth == 0) return src.substring(i, k + 1) }
        }
        return src.substring(i)
    }

    // ---------------------------------------------------------------- 1. Liquify: какой рисунок деформировать

    /** Слой после «+ Кадр» между рисунками: файл слоя - рисунок ПЕРВОГО кадра, на плейхеде - вставленный рисунок. */
    private val cells = listOf(FrameCell(0, "assets/f1.png"), FrameCell(4, "assets/inserted.png"), FrameCell(8, "assets/f3.png"))

    @Test fun liquifyTakesTheDrawingUnderThePlayheadNotTheLayerFile() {
        // баг: брался m.file (= assets/f1.png) - первый кадр проявлялся поверх текущего
        val pick = LiquifySource.pick("assets/f1.png", cells, 5, 24, "assets/inserted.png", swapping = false, playHold = false)
        assertEquals(LiquifySource.Pick.Drawing("assets/inserted.png"), pick)
        assertEquals(LiquifySource.Pick.Drawing("assets/f3.png"), LiquifySource.pick("assets/f1.png", cells, 9, 24, "assets/f3.png", false, false))
        assertEquals(LiquifySource.Pick.Drawing("assets/f1.png"), LiquifySource.pick("assets/f1.png", cells, 0, 24, "assets/f1.png", false, false))
        // слой без кадров - его собственный файл
        assertEquals(LiquifySource.Pick.Drawing("assets/plain.png"), LiquifySource.pick("assets/plain.png", emptyList(), 3, 24, null, false, false))
    }

    @Test fun liquifyWaitsWhileTheFrameDrawingIsNotInTheTexture() {
        // текстура ещё показывает прежний рисунок (подмена не закончилась) - мазок испортил бы чужой рисунок
        assertEquals(LiquifySource.Pick.Loading, LiquifySource.pick("assets/f1.png", cells, 5, 24, "assets/f1.png", false, false))
        assertEquals(LiquifySource.Pick.Loading, LiquifySource.pick("assets/f1.png", cells, 5, 24, "assets/inserted.png", swapping = true, playHold = false))
        // после Play полный рисунок ещё грузится (на экране - уменьшенная текстура Play)
        assertEquals(LiquifySource.Pick.Loading, LiquifySource.pick("assets/f1.png", cells, 5, 24, "assets/inserted.png", swapping = false, playHold = true))
        assertEquals(LiquifySource.Pick.Loading, LiquifySource.pick("assets/plain.png", emptyList(), 0, 24, null, swapping = true, playHold = false))
        // ничего не показано ещё ни разу
        assertEquals(LiquifySource.Pick.Loading, LiquifySource.pick("assets/f1.png", cells, 5, 24, null, false, false))
    }

    @Test fun emptyGapHasNothingToDeform() {
        val held = listOf(FrameCell(0, "assets/a.png", hold = 2), FrameCell(6, "assets/b.png", hold = 2))
        assertEquals(LiquifySource.Pick.Drawing("assets/a.png"), LiquifySource.pick("assets/a.png", held, 1, 24, "assets/a.png", false, false))
        assertEquals(LiquifySource.Pick.EmptyFrame, LiquifySource.pick("assets/a.png", held, 3, 24, "assets/a.png", false, false))
        assertEquals(LiquifySource.Pick.Drawing("assets/b.png"), LiquifySource.pick("assets/a.png", held, 7, 24, "assets/b.png", false, false))
    }

    @Test fun pixelsComeFromTheTextureWhenItIsNewerOrTheFileHasAnotherSize() {
        assertEquals(LiquifySource.From.FILE, LiquifySource.from(fileExists = true, textureNewer = false))
        assertEquals(LiquifySource.From.TEXTURE, LiquifySource.from(fileExists = true, textureNewer = true))
        assertEquals(LiquifySource.From.TEXTURE, LiquifySource.from(fileExists = false, textureNewer = false))
        // файл, уменьшенный при декодировании (MAX_SIDE), не годится для текстуры 4096x4096
        assertFalse(LiquifySource.sizeMatches(2048, 2048, intArrayOf(4096, 4096)))
        assertTrue(LiquifySource.sizeMatches(1920, 1080, intArrayOf(1920, 1080)))
        assertTrue("размер текстуры ещё не известен", LiquifySource.sizeMatches(1920, 1080, null))
        assertFalse(LiquifySource.sizeMatches(0, 10, null))
        // участки мазка - только в текстуру известного и того же размера
        assertTrue(LiquifySource.sizeKnownAndMatches(64, 32, intArrayOf(64, 32)))
        assertFalse(LiquifySource.sizeKnownAndMatches(64, 32, null))
        assertFalse(LiquifySource.sizeKnownAndMatches(64, 32, intArrayOf(32, 64)))
        assertFalse(LiquifySource.sizeKnownAndMatches(64, 32, intArrayOf(64)))
    }

    @Test fun workingBufferIsReusedOnlyForTheSameLayerDrawingAndGeneration() {
        val k = LiquifySource.Key(7, "/p/assets/inserted.png", 3)
        assertTrue(LiquifySource.reuse(k, k.copy()))
        assertFalse("другой кадр", LiquifySource.reuse(k, k.copy(file = "/p/assets/f1.png")))
        assertFalse("правка кистью, подмена рисунка или шаг Undo", LiquifySource.reuse(k, k.copy(gen = 4)))
        assertFalse("другой слой", LiquifySource.reuse(k, k.copy(layer = 8)))
        assertFalse(LiquifySource.reuse(null, k))
        // своя правка Liquify: ключ догоняет поколение
        assertEquals(k.copy(gen = 4), LiquifySource.afterOwnEdit(k, 7, 3, 4))
        // буфер уже отставал (кисть правила слой до этого) - не «оживает»
        assertEquals(k, LiquifySource.afterOwnEdit(k, 7, 5, 6))
        // правка другого слоя ключ не трогает
        assertEquals(k, LiquifySource.afterOwnEdit(k, 9, 3, 4))
        assertNull(LiquifySource.afterOwnEdit(null, 7, 3, 4))
    }

    @Test fun strokeBoundsCoverEveryPixelThePushChanges() {
        val w = 61; val h = 47
        val rnd = java.util.Random(53)
        repeat(60) {
            val px = image(w, h)
            val before = px.copyOf()
            val cx = rnd.nextFloat() * (w + 20) - 10; val cy = rnd.nextFloat() * (h + 20) - 10
            val r = 1f + rnd.nextFloat() * 20f
            val dx = rnd.nextFloat() * 8f - 4f; val dy = rnd.nextFloat() * 8f - 4f
            val n = LiquifyMath.push(px, w, h, cx, cy, r, dx, dy)
            val b = LiquifyMath.bounds(w, h, cx, cy, r)
            if (n > 0) assertNotNull(b)
            for (i in px.indices) if (px[i] != before[i]) {
                val x = i % w; val y = i / w
                assertTrue("пиксель $x,$y вне участка $b", b != null && x >= b.x && y >= b.y && x < b.x + b.w && y < b.y + b.h)
            }
        }
        assertNull(LiquifyMath.bounds(10, 10, -50f, -50f, 5f))
        assertNull(LiquifyMath.bounds(10, 10, 5f, 5f, 0f))
        assertNull(LiquifyMath.bounds(0, 10, 5f, 5f, 3f))
        val all = LiquifyMath.bounds(10, 10, 5f, 5f, 100f)!!
        assertEquals(listOf(0, 0, 10, 10), listOf(all.x, all.y, all.w, all.h))
    }

    // ---------------------------------------------------------------- 1. Liquify: история как на устройстве

    private fun image(w: Int, h: Int, seed: Int = 0): IntArray = IntArray(w * h) { i ->
        val x = i % w; val y = i / w
        val a = if ((x + y + seed) % 7 == 0) 0 else if ((x * 3 + y) % 5 == 0) 128 else 255
        (a shl 24) or (((x + seed) * 9 and 0xFF) shl 16) or (((y + seed) * 13 and 0xFF) shl 8) or ((x * y + seed) and 0xFF)
    }

    private fun premul(px: IntArray, w: Int, h: Int) = LiquifyHistory.premulRgba(px, w, IRect(0, 0, w, h))

    /** paintRestore: прямоугольник целиком заменяет пиксели текстуры (premultiplied RGBA). */
    private fun put(tex: ByteArray, texW: Int, r: IRect, data: ByteArray) {
        for (row in 0 until r.h) System.arraycopy(data, row * r.w * 4, tex, ((r.y + row) * texW + r.x) * 4, r.w * 4)
    }

    /** Запись истории: патч «до/после» прямоугольника (PaintOp). */
    private class Patch(val r: IRect, val before: ByteArray, val after: ByteArray)

    /** Модель слоя: рисунок кадра (ARGB без premultiply, как у кисти после чтения текстуры) и его текстура. */
    private class Layer(val w: Int, val h: Int, var px: IntArray) {
        val tex: ByteArray = LiquifyHistory.premulRgba(px, w, IRect(0, 0, w, h))
    }

    private fun brush(l: Layer, r: IRect, color: Int): Patch {
        val before = l.px.copyOf()
        for (y in r.y until r.y + r.h) for (x in r.x until r.x + r.w) l.px[y * l.w + x] = color
        val p = Patch(r, LiquifyHistory.premulRgba(before, l.w, r), LiquifyHistory.premulRgba(l.px, l.w, r))
        put(l.tex, l.w, r, p.after)
        return p
    }

    /** Мазок Liquify по новой схеме: буфер - пиксели этого рисунка, в текстуру - только участки шагов. */
    private fun liquify(l: Layer, buffer: IntArray, steps: List<FloatArray>): Patch? {
        val before = buffer.copyOf()
        for (s in steps) {
            if (LiquifyMath.push(buffer, l.w, l.h, s[0], s[1], s[2], s[3], s[4]) > 0) {
                val b = LiquifyMath.bounds(l.w, l.h, s[0], s[1], s[2]) ?: continue
                put(l.tex, l.w, b, LiquifyHistory.premulRgba(buffer, l.w, b))
            }
        }
        val r = LiquifyHistory.changedRect(before, buffer, l.w, l.h) ?: return null
        l.px = buffer
        return Patch(r, LiquifyHistory.premulRgba(before, l.w, r), LiquifyHistory.premulRgba(buffer, l.w, r))
    }

    private val strokeSteps = List(12) { i -> floatArrayOf(10f + i * 3f, 20f + i, 9f, 3f, 1.5f) }

    @Test fun insertedFrameFourBrushStrokesLiquifyThenUndoRedoAreExact() {
        val w = 72; val h = 54
        val first = image(w, h, seed = 1)          // рисунок первого кадра (файл слоя)
        val inserted = Layer(w, h, image(w, h, seed = 5))   // вставленный рисунок под плейхедом
        val original = inserted.tex.copyOf()
        val history = ArrayList<Patch>()
        // 4+ мазка кистью, частично там, где пройдёт Liquify
        history += brush(inserted, IRect(5, 5, 20, 12), 0xFF2040C0.toInt())
        history += brush(inserted, IRect(18, 16, 25, 10), 0xFFE03020.toInt())
        history += brush(inserted, IRect(30, 22, 14, 18), 0x80FFFFFF.toInt())
        history += brush(inserted, IRect(40, 8, 20, 30), 0xFF10A040.toInt())
        history += brush(inserted, IRect(2, 40, 50, 6), 0xFF000000.toInt())
        val afterBrush = inserted.tex.copyOf()
        // Liquify берёт пиксели этого рисунка (текстура новее файла), а не первого кадра
        val src = LiquifySource.from(fileExists = true, textureNewer = true)
        assertEquals(LiquifySource.From.TEXTURE, src)
        val lp = liquify(inserted, inserted.px.copyOf(), strokeSteps)
        assertNotNull(lp)
        history += lp!!
        // текстура после мазка = деформированный рисунок кадра (участки шагов покрыли все изменения)
        assertArrayEquals(premul(inserted.px, w, h), inserted.tex)
        // ни одного пикселя первого кадра там, где его не было
        val firstTex = premul(first, w, h)
        val final = inserted.tex.copyOf()
        // Undo: Liquify, затем все мазки - текстура ровно исходная (никаких «окаймовок»)
        put(inserted.tex, w, history.last().r, history.last().before)
        assertArrayEquals("Undo Liquify возвращает рисунок после мазков", afterBrush, inserted.tex)
        for (p in history.dropLast(1).asReversed()) put(inserted.tex, w, p.r, p.before)
        assertArrayEquals("все Undo - исходный рисунок без следов мазков", original, inserted.tex)
        // Redo всего - снова итог
        for (p in history) put(inserted.tex, w, p.r, p.after)
        assertArrayEquals(final, inserted.tex)
        assertFalse(final.contentEquals(firstTex))
    }

    @Test fun oldBehaviourReproducesTheBugFirstFrameAndBorders() {
        // прежняя схема: буфер из файла слоя (первый кадр), вся картинка загружается в текстуру
        val w = 48; val h = 36
        val first = image(w, h, seed = 1)
        val cur = Layer(w, h, image(w, h, seed = 5))
        val history = ArrayList<Patch>()
        history += brush(cur, IRect(4, 4, 16, 10), 0xFF2040C0.toInt())
        history += brush(cur, IRect(20, 10, 16, 10), 0xFFE03020.toInt())
        val original = premul(image(w, h, seed = 5), w, h)
        val buffer = first.copyOf()
        val before = buffer.copyOf()
        for (s in strokeSteps) LiquifyMath.push(buffer, w, h, s[0] * 0.6f, s[1] * 0.6f, s[2], s[3], s[4])
        System.arraycopy(premul(buffer, w, h), 0, cur.tex, 0, cur.tex.size)   // uploadBitmap всей картинки
        val r = LiquifyHistory.changedRect(before, buffer, w, h)!!
        history += Patch(r, LiquifyHistory.premulRgba(before, w, r), LiquifyHistory.premulRgba(buffer, w, r))
        // на экране - первый кадр вместо текущего рисунка
        assertTrue(cur.tex.contentEquals(premul(buffer, w, h)))
        for (p in history.asReversed()) put(cur.tex, w, p.r, p.before)
        // после всех Undo текстура не вернулась: остались прямоугольники мазков поверх первого кадра
        assertFalse("баг воспроизводится старой схемой", cur.tex.contentEquals(original))
    }

    @Test fun repeatedLiquifyStrokesAfterMoreBrushStrokesStayExact() {
        val w = 40; val h = 40
        val l = Layer(w, h, image(w, h, seed = 9))
        val original = l.tex.copyOf()
        val history = ArrayList<Patch>()
        val snapshots = ArrayList<ByteArray>()
        val rnd = java.util.Random(7)
        repeat(6) { round ->
            history += brush(l, IRect(rnd.nextInt(20), rnd.nextInt(20), 5 + rnd.nextInt(15), 5 + rnd.nextInt(15)), (0xFF shl 24) or rnd.nextInt(0xFFFFFF))
            snapshots += l.tex.copyOf()
            // буфер - всегда свежие пиксели слоя (поколение сменилось после мазка кистью)
            liquify(l, l.px.copyOf(), List(5) { floatArrayOf(5f + rnd.nextFloat() * 30f, 5f + rnd.nextFloat() * 30f, 4f + round, 2f, -1f) })?.let { history += it; snapshots += l.tex.copyOf() }
            assertArrayEquals(premul(l.px, w, h), l.tex)
        }
        for (i in history.indices.reversed()) {
            assertArrayEquals(snapshots[i], l.tex)
            put(l.tex, w, history[i].r, history[i].before)
        }
        assertArrayEquals(original, l.tex)
    }

    @Test fun viewModelWiresTheCellPickGenerationsAndRectUploads() {
        val target = body(vm, "private fun liqTarget(")
        assertTrue(target.contains("LiquifySource.pick(m.file, m.cells, _frame.value, duration(), cellShown[m.id], m.id in cellBusy, m.id in playCellHold)"))
        assertTrue(target.contains("pick.file.removePrefix(\"assets/\")"))
        assertTrue(target.contains("\"Пустой кадр: здесь нет рисунка\"") && target.contains("\"Рисунок кадра ещё загружается, повторите\""))
        val prepare = body(vm, "private fun liqPrepare(")
        assertTrue(prepare.contains("LiquifySource.reuse(liqKey, want)"))
        assertFalse("буфер больше не держится на слой", prepare.contains("if (liqLayer == tg.id && liqBmp != null) return true"))
        assertTrue(prepare.contains("LiquifySource.sizeMatches(d.bitmap.width, d.bitmap.height, paintSizes[tg.id])"))
        assertTrue(body(vm, "private fun liqFromTexture(").contains("tg.id in paintWriting"))
        val upload = body(vm, "private fun liqUpload(")
        assertTrue(upload.contains("view.paintRestore(layer, rect.x, rect.y, rect.w, rect.h, data)"))
        assertTrue(upload.contains("LiquifySource.sizeKnownAndMatches(liqW, liqH, paintSizes[layer])"))
        assertTrue(upload.contains("LiquifySource.afterOwnEdit(liqKey, layer, g0, liqGenOf(layer))"))
        assertTrue(body(vm, "private fun liquifyMove(").contains("LiquifyMath.bounds(liqW, liqH, p.first * liqW, p.second * liqH, r)"))
        val down = body(vm, "private fun liquifyDown(")
        assertTrue(down.contains("tg.block?.let"))
        assertTrue(down.contains("busy.pendingEntries > 0 || busy.pixelRestore || historyPump?.isActive == true"))
        assertTrue(body(vm, "private fun finishLiquify(").contains("if (liqRejected) { liqDropBuffer(); return }"))
        // любая правка пикселей слоя, подмена рисунка и шаг истории проходят через invalidateThumb - поколение растёт
        assertTrue(body(vm, "private fun invalidateThumb(id: Int)").contains("liqGen.merge(id, 1L)"))
        assertTrue(body(vm, "private suspend fun flushPaintSaves(").contains("try { writePaintedLayer(pid, id, view) } finally { paintWriting -= id }"))
        assertTrue(body(vm, "private fun commitLiquifyStroke(").contains("op.fromLiquify = true"))
        val save = body(vm, "private fun liqSave(")
        assertTrue(save.contains(".liq.tmp") && save.contains("cellCache.invalidate(file)"))
    }

    // ---------------------------------------------------------------- 2. Калька без цвета

    @Test fun untintedOnionKeepsNativeColoursWithAlphaEverywhere() {
        val s = OnionSettings(before = 2, after = 2, tint = false, beforeAlpha = 0.4f, afterAlpha = 0.25f, falloff = false)
        val c = listOf(FrameCell(0, "a"), FrameCell(2, "b"), FrameCell(4, "c"), FrameCell(6, "d"), FrameCell(8, "e"))
        val ghosts = OnionSkin.plan(c, 4, s)
        assertEquals(4, ghosts.size)
        assertTrue("без цвета - оттенок не применяется", ghosts.none { it.tint })
        assertEquals(setOf(0.4f, 0.25f), ghosts.map { it.alpha }.toSet())
        // облегчённая калька при Play сохраняет режим без цвета
        val light = OnionPlayback.effective(s, playing = true)
        assertFalse(light.tint)
        assertTrue(OnionSkin.plan(c, 4, light).none { it.tint })
        assertFalse(OnionPlayback.effective(s, playing = false).tint)
        // рисунки-слои лесенкой и зацикленные отрезки - тоже без цвета
        val spans = listOf(OnionSkin.Span(1, 0, 4), OnionSkin.Span(2, 4, 8), OnionSkin.Span(3, 8, 24))
        assertTrue(OnionSkin.planLayers(spans, 5, s).isNotEmpty())
        assertTrue(OnionSkin.planLayers(spans, 5, s).none { it.tint })
        // режим сохраняется в настройках и в резервной копии
        assertFalse(OnionSkin.decode(OnionSkin.encode(s)).tint)
        assertTrue(OnionSkin.decode(OnionSkin.encode(s.copy(tint = true))).tint)
        assertTrue("по умолчанию - цветные", OnionSettings().tint)
    }

    @Test fun onionDialogOffersColouredAndUntintedModesFirst() {
        val d = kt("ui/timeline/OnionSkinDialog.kt")
        assertTrue(d.contains("FilterChip(selected = s.tint, onClick = { vm.setOnionSettings(s.copy(tint = true)) }, label = { Text(\"Цветные\") })"))
        assertTrue(d.contains("FilterChip(selected = !s.tint, onClick = { vm.setOnionSettings(s.copy(tint = false)) }, label = { Text(\"Без цвета (полупрозрачные)\") })"))
        assertTrue("режим - первым пунктом", d.indexOf("Text(\"Цветные\")") < d.indexOf("OnionSide(\"Рисунки до (предыдущие)\""))
        assertFalse("старый переключатель убран", d.contains("OnionSwitch(\"Тонировать цветом"))
        assertTrue("выбор цвета выключен без оттенка", d.contains(".clickable(enabled = tint) { onColor(c) }"))
        // оттенок только через FX-таблицу и только у призраков с tint
        assertTrue(vm.contains("for (g in ghosts) if (g.tint) out[g.id] = listOf(floatArrayOf(TINT_FX"))
    }

    // ---------------------------------------------------------------- 3. Имя слоя

    @Test fun renameStartsWithTheWholeNameSelected() {
        val (text, sel) = CleanLayersSpec.renameStart("Слой 12")
        assertEquals("Слой 12", text)
        assertEquals(0, sel.first); assertEquals(7, sel.last + 1)
        val (empty, none) = CleanLayersSpec.renameStart(null)
        assertEquals("", empty); assertTrue(none.isEmpty())
        val (long, all) = CleanLayersSpec.renameStart("x".repeat(200))
        assertEquals(CleanLayersSpec.MAX_NAME, long.length); assertEquals(CleanLayersSpec.MAX_NAME, all.last + 1)
        // «Готово»: пустое и прежнее имя - нет; новое - да
        assertFalse(CleanLayersSpec.canRename("", "Слой 1"))
        assertFalse(CleanLayersSpec.canRename("   ", "Слой 1"))
        assertFalse(CleanLayersSpec.canRename("Слой 1", "Слой 1"))
        assertTrue(CleanLayersSpec.canRename("Тени", "Слой 1"))
    }

    @Test fun bothRenameDialogsFocusTheFieldAndSelectAll() {
        for (path in listOf("ui/shell/CleanLayersPanel.kt", "ui/shell/EditorShell.kt")) {
            val src = kt(path)
            val dlg = src.substring(src.indexOf("renameFor?.let { rid ->"), src.indexOf("title = { Text(\"Имя слоя\") }"))
            assertTrue(path, dlg.contains("CleanLayersSpec.renameStart(current)"))
            assertTrue(path, dlg.contains("androidx.compose.ui.text.input.TextFieldValue(text, androidx.compose.ui.text.TextRange(sel.first, sel.last + 1))"))
            assertTrue(path, dlg.contains("androidx.compose.ui.focus.FocusRequester()"))
            assertTrue(path, dlg.contains("focus.requestFocus()"))
            val field = src.substring(src.indexOf("title = { Text(\"Имя слоя\") }"), src.indexOf("dismissButton", src.indexOf("title = { Text(\"Имя слоя\") }")))
            assertTrue(path, field.contains(".focusRequester(focus)"))
            assertTrue(path, field.contains("vm.renameLayer(rid, nm.text); renameFor = null }, enabled = ok)"))
        }
    }

    // ---------------------------------------------------------------- 4-5. Урок иерархии и требования к устройству

    @Test fun transformHierarchyLessonExplainsBindWindowAnimationAndUndo() {
        val tut = kt("ui/projects/TutorialsScreen.kt")
        val lesson = tut.substring(tut.indexOf("Tutorial(\"Иерархия трансформаций\""), tut.indexOf("Tutorial(\"Ключи и траектория\""))
        for (step in listOf("Группы", "Связи", "Привяжите слой к родителю", "Окно «Иерархия трансформаций»", "Анимируйте родителя", "Отвязка и отмена", "Опорная точка"))
            assertTrue(step, lesson.contains("TutorialStep(\"$step\""))
        for (name in listOf("«Привязать к родителю (Parent)»", "«Выбрать…»", "«Отвязать всё»", "«Цепочка привязок»", "«Без родителя (Unparent)»", "«◆ Add Key»"))
            assertTrue(name, lesson.contains(name))
        // кнопки привязки подсвечиваются уроком, правая панель открывается на вкладке «Свойства»
        val inspector = kt("ui/inspector/InspectorPanel.kt")
        for (id in listOf("Привязать к родителю (Parent)", "Без родителя (Unparent)")) {
            assertTrue(id, inspector.contains("coachTarget(\"$id\")"))
            assertEquals(id, 1, com.vibetoon.domain.tutorial.CoachMenuTargets.sideTabFor(listOf(id)))
        }
        val pairs = file("../tools/i18n/pairs2.py").readText()
        val zh = file("../tools/i18n/pairs_zh.py").readText()
        val ja = file("../tools/i18n/pairs_ja.py").readText()
        assertTrue(pairs.contains("\nАнимируйте родителя|Animate the parent\n"))
        assertTrue(zh.contains("\nAnimate the parent|") && ja.contains("\nAnimate the parent|"))
        assertTrue(zh.contains("\nNo color (semi-transparent)|") && ja.contains("\nNo color (semi-transparent)|"))
    }

    @Test fun deviceRequirementsAreDocumented() {
        for (p in listOf("../docs/SPRINT_SETTINGS_RU.md", "../docs/testing/TESTING_GUIDE_RU.md", "../docs/RELEASE_NOTES_RU.md")) {
            val d = file(p).readText()
            assertTrue(p, d.contains("Требования к устройству"))
            assertTrue(p, d.contains("Android 10") && d.contains("4 ГБ") && d.contains("OpenGL ES 3.0"))
            assertTrue(p, d.contains("Android 13") && d.contains("6–8 ГБ"))
        }
        // минимальная версия сборки не повышалась: Android 10+ - рекомендация, установка возможна с Android 8
        assertTrue(file("build.gradle.kts").readText().contains("minSdk = 26"))
        assertTrue(file("src/main/AndroidManifest.xml").readText().contains("android:glEsVersion=\"0x00030000\" android:required=\"true\""))
    }
}
