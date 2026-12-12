package com.vibetoon

import com.vibetoon.domain.anim.LiquifyHistory
import com.vibetoon.domain.anim.LiquifyMath
import com.vibetoon.domain.paint.PaintOp
import com.vibetoon.domain.raster.IRect
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.3.4, баг тестера: мазок Liquify не отменялся общей кнопкой Undo. Теперь мазок - патч общей истории («до/после»
 * изменённого прямоугольника, как штрих кисти). Здесь проверяется, что патч точно возвращает текстуру слоя: «текстура»
 * моделируется массивом RGBA premultiplied (как после загрузки Bitmap), Undo/Redo кладут прямоугольник патча поверх.
 */
class Release034LiquifyUndoTest {
    private fun image(w: Int, h: Int): IntArray = IntArray(w * h) { i ->
        val x = i % w; val y = i / w
        val a = if ((x + y) % 7 == 0) 0 else if ((x * 3 + y) % 5 == 0) 128 else 255
        (a shl 24) or ((x * 9 and 0xFF) shl 16) or ((y * 13 and 0xFF) shl 8) or ((x * y) and 0xFF)
    }

    private fun full(px: IntArray, w: Int, h: Int) = LiquifyHistory.premulRgba(px, w, IRect(0, 0, w, h))

    /** paintRestore: прямоугольник патча целиком заменяет пиксели текстуры (без смешивания). */
    private fun restore(tex: ByteArray, texW: Int, r: IRect, patch: ByteArray) {
        for (row in 0 until r.h) System.arraycopy(patch, row * r.w * 4, tex, ((r.y + row) * texW + r.x) * 4, r.w * 4)
    }

    @Test fun undoPatchRestoresTextureExactlyAndRedoReappliesStroke() {
        val w = 64; val h = 48
        val before = image(w, h)
        val px = before.copyOf()
        // мазок из нескольких шагов, как liquifyMove
        var cx = 20f; var cy = 20f
        repeat(6) { LiquifyMath.push(px, w, h, cx, cy, 9f, 2.5f, 1f); cx += 2.5f; cy += 1f }
        val r = LiquifyHistory.changedRect(before, px, w, h)!!
        // прямоугольник накрывает все изменённые пиксели и только окрестность мазка
        for (i in px.indices) if (px[i] != before[i]) { val x = i % w; val y = i / w; assertTrue(x in r.x until r.x + r.w && y in r.y until r.y + r.h) }
        assertTrue("патч - не весь слой", r.w * r.h < w * h / 2)
        val op = PaintOp(7, r.x, r.y, r.w, r.h, LiquifyHistory.premulRgba(before, w, r), LiquifyHistory.premulRgba(px, w, r))
        op.texW = w; op.texH = h
        assertTrue(op.fitsTexture(w, h))
        op.compress()   // как в приложении: в истории хранится сжатая копия
        val tex = full(px, w, h)                    // текстура после мазка (liqUpload)
        restore(tex, w, r, op.before()!!)           // Undo
        assertArrayEquals("Undo возвращает слой до мазка", full(before, w, h), tex)
        restore(tex, w, r, op.after()!!)            // Redo
        assertArrayEquals("Redo возвращает мазок", full(px, w, h), tex)
    }

    @Test fun twoStrokesUndoInReverseOrder() {
        val w = 40; val h = 40
        val s0 = image(w, h)
        val s1 = s0.copyOf().also { LiquifyMath.push(it, w, h, 10f, 10f, 6f, 3f, 0f) }
        val s2 = s1.copyOf().also { LiquifyMath.push(it, w, h, 14f, 12f, 8f, -2f, 3f) }   // пересекается с первым
        val r1 = LiquifyHistory.changedRect(s0, s1, w, h)!!
        val r2 = LiquifyHistory.changedRect(s1, s2, w, h)!!
        val tex = full(s2, w, h)
        restore(tex, w, r2, LiquifyHistory.premulRgba(s1, w, r2))
        assertArrayEquals(full(s1, w, h), tex)
        restore(tex, w, r1, LiquifyHistory.premulRgba(s0, w, r1))
        assertArrayEquals(full(s0, w, h), tex)
    }

    @Test fun strokeThatChangesNothingMakesNoHistoryEntry() {
        val w = 16; val h = 16
        val clear = IntArray(w * h)
        val px = clear.copyOf()
        LiquifyMath.push(px, w, h, 8f, 8f, 5f, 2f, 2f)        // прозрачное остаётся прозрачным
        assertNull(LiquifyHistory.changedRect(clear, px, w, h))
        assertNull(LiquifyHistory.changedRect(clear, IntArray(5), w, h))      // буфер другого размера
        assertNull(LiquifyHistory.changedRect(clear, px, 0, h))
    }

    @Test fun changedRectIsTight() {
        val w = 10; val h = 8
        val a = IntArray(w * h); val b = a.copyOf()
        b[3 * w + 2] = -1; b[5 * w + 7] = 0x11223344
        val r = LiquifyHistory.changedRect(a, b, w, h)!!
        assertEquals(listOf(2, 3, 6, 3), listOf(r.x, r.y, r.w, r.h))
        val one = a.copyOf().also { it[w * h - 1] = 5 }
        val r1 = LiquifyHistory.changedRect(a, one, w, h)!!
        assertEquals(listOf(9, 7, 1, 1), listOf(r1.x, r1.y, r1.w, r1.h))
    }

    @Test fun premultiplyMatchesAndroidRoundingForEveryValue() {
        for (a in 0..255) for (c in 0..255) assertEquals("c=$c a=$a", Math.round(c * a / 255.0).toInt(), LiquifyHistory.mul(c, a))
        val px = intArrayOf(0xFF102030.toInt(), 0x80FF8040.toInt(), 0x00FFFFFF)
        val b = LiquifyHistory.premulRgba(px, 3, IRect(0, 0, 3, 1))
        assertArrayEquals(byteArrayOf(0x10, 0x20, 0x30, 0xFF.toByte(), 0x80.toByte(), 0x40, 0x20, 0x80.toByte(), 0, 0, 0, 0), b)
        try { LiquifyHistory.premulRgba(px, 3, IRect(2, 0, 2, 1)); throw AssertionError("прямоугольник вне буфера") } catch (e: IllegalArgumentException) { }
    }

    @Test fun patchOfOtherTextureSizeIsRefused() {
        val op = PaintOp(1, 0, 0, 4, 4, ByteArray(64), ByteArray(64))
        op.texW = 100; op.texH = 80
        assertTrue(op.fitsTexture(100, 80))
        assertTrue("после смены размера рисунка патч не кладётся", !op.fitsTexture(50, 40))
    }

    // ------------------------------------------------------------ подключение в редакторе (по исходникам)

    private fun src(p: String) = listOf(File("src/main/java/com/vibetoon/$p"), File("app/src/main/java/com/vibetoon/$p")).first { it.exists() }.readText()
    private fun body(s: String, start: String): String { val i = s.indexOf(start); assertTrue(start, i >= 0); val t = s.substring(i); return t.substring(0, t.indexOf("\n    }\n").let { if (it < 0) t.length else it }) }

    @Test fun liquifyStrokeGoesToGlobalHistoryAndUndoButtonIsGlobalUndo() {
        val vm = src("ui/MainViewModel.kt")
        val finish = body(vm, "private fun finishLiquify()")
        assertTrue(finish.contains("commitLiquifyStroke(before)"))
        val commit = body(vm, "private fun commitLiquifyStroke(")
        assertTrue(commit.contains("LiquifyHistory.changedRect(before, liqPx, liqW, liqH)"))
        assertTrue(commit.contains("finishPaintEntry(reservePaintEntry(), op)"))
        assertTrue(commit.contains("op.texW = liqW; op.texH = liqH"))
        assertTrue(vm.contains("fun liquifyUndo() = undo()"))
        assertTrue("собственный список из 3 мазков убран", !vm.contains("liqUndo.addLast"))
        // Undo ждёт конца мазка; после шага истории буфер Liquify берётся из текстуры заново
        assertTrue(vm.contains("stroke = stroker != null || vecLayer >= 0 || smudgeCh != null || liqLast != null"))
        assertTrue(vm.contains("pixels?.join()\n                liqAfterHistory()"))
        assertTrue(body(vm, "private fun liqFromTexture(").contains("tg.id in paintDirty"))
        assertTrue(body(vm, "private fun liqPrepare(").contains("if (tg.file.exists() && !liqFromTexture(tg))"))
        val shell = src("ui/shell/EditorShell.kt")
        val row = shell.substring(shell.indexOf("private fun LiquifyToolRow("))
        assertTrue(row.contains("val undo by vm.canUndo.collectAsStateWithLifecycle()"))
        assertTrue(row.contains("OutlinedButton(onClick = vm::liquifyUndo, enabled = undo,"))
        assertNotNull(Regex("мазок отменяется кнопкой Undo").find(vm))
    }
}
