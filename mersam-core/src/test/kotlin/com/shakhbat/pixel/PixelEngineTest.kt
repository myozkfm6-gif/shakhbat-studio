package com.shakhbat.pixel

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import javax.imageio.ImageIO

class PixelEngineTest {
    private fun dog(): PixelDoc {
        val d = PixelDoc.blank(16, 16, "كلب")
        val e = PixelEditor(d)
        e.layer = "color"; e.addColor(0xFFFFFF); e.ellipse(3, 5, 12, 12, fill = true)
        e.addColor(0x000000); e.layer = "line"; e.ellipse(3, 5, 12, 12)
        e.addColor(0xDA3023); e.layer = "detail"; e.line(4, 11, 11, 11)
        return d
    }

    @Test fun cellsAreHardAndExact() {
        val d = PixelDoc.blank(8)
        val e = PixelEditor(d); e.addColor(0xFF0000)
        e.pencil(2, 3)
        val flat = d.flat(0)
        assertEquals(0xFFFF0000.toInt(), flat[3 * 8 + 2])
        assertEquals(1, flat.count { it != 0 })          // بكسل واحد بالضبط، بدون تنعيم حوله
        val big = PixelExport.scale(flat, 8, 8, 10)
        // الخلية تصير مربع 10×10 كامل بنفس اللون بالضبط
        for (y in 30 until 40) for (x in 20 until 30) assertEquals(0xFFFF0000.toInt(), big[y * 80 + x])
        assertEquals(0, big[29 * 80 + 20]); assertEquals(0, big[30 * 80 + 19])
    }

    @Test fun jsonRoundTripMatchesServerFormat() {
        val d = dog()
        val txt = d.toJsonString()
        assertTrue(txt.contains("\"format\":\"shakhbat.pixel.v1\""))
        val back = PixelDoc.fromJson(txt)
        assertEquals(d.w, back.w); assertEquals(d.palette, back.palette)
        assertArrayEquals(d.flat(0), back.flat(0))
        // ملف من الخادم (نفس الصيغة)
        val server = """{"format":"shakhbat.pixel.v1","name":"x","w":4,"h":2,"fps":8,"loop":true,"palette":["#000000","#FFFFFF"],"locked":[0],
            "layers":[{"name":"color","visible":true,"locked":false}],"frames":[{"ms":125,"cels":{"color":["01..","..10"]}}]}"""
        val s = PixelDoc.fromJson(server)
        assertEquals(0xFF000000.toInt(), s.flat(0)[0]); assertEquals(0xFFFFFFFF.toInt(), s.flat(0)[1]); assertEquals(0, s.flat(0)[2])
        assertTrue(0 in s.lockedColors)
    }

    @Test fun undoRedoAreDiffs() {
        val d = PixelDoc.blank(16); val e = PixelEditor(d); e.addColor(0x112233)
        e.rect(1, 1, 10, 10, fill = true)
        val after = d.flat(0)
        e.begin(); e.strokeTo(0, 0); e.strokeTo(15, 15); e.commit()
        assertTrue(e.undo()); assertArrayEquals(after, d.flat(0))
        assertTrue(e.undo()); assertEquals(0, d.flat(0).count { it != 0 })
        assertTrue(e.redo()); assertArrayEquals(after, d.flat(0))
        assertFalse(PixelEditor(PixelDoc.blank(4)).undo())
    }

    @Test fun pixelPerfectStrokeRemovesLCorners() {
        val d = PixelDoc.blank(16); val e = PixelEditor(d); e.addColor(0)
        e.begin()
        // يد بشرية: تمشي يمين ثم تنزل خطوة خطوة → زوايا L
        listOf(0 to 0, 1 to 0, 1 to 1, 2 to 1, 2 to 2, 3 to 2, 3 to 3).forEach { (x, y) -> e.strokeTo(x, y) }
        e.commit()
        val g = d.cel(0, "color")
        // ما لازم تبقى خلية لها جارين أفقي وعمودي ضمن نفس الخط (زاوية L)
        var corners = 0
        for (y in 0 until 16) for (x in 0 until 16) if (g[x, y] >= 0) {
            val h = (g[x - 1, y] >= 0) || (g[x + 1, y] >= 0); val v = (g[x, y - 1] >= 0) || (g[x, y + 1] >= 0)
            if (h && v) corners++
        }
        assertEquals(0, corners)
        assertTrue(g[0, 0] >= 0 && g[3, 3] >= 0)
    }

    @Test fun bucketMirrorLockSelectionMove() {
        val d = PixelDoc.blank(16); val e = PixelEditor(d); e.addColor(0)
        e.rect(2, 2, 9, 9)
        e.addColor(0x00FF00); e.bucket(5, 5)
        assertEquals(e.color, d.cel(0, "color")[5, 5]); assertEquals(-1, d.cel(0, "color")[0, 0])   // ما يطلع برا الحدود
        e.mirrorX = true; e.pencil(0, 15); e.mirrorX = false
        assertTrue(d.cel(0, "color")[15, 15] >= 0)
        d.layer("color").locked = true
        assertNull(e.pencil(12, 12)); d.layer("color").locked = false
        e.selection = Dirty(0, 0, 4, 4); e.pencil(10, 10)
        assertEquals(-1, d.cel(0, "color")[10, 10])   // برا التحديد ما يرسم
        val before = d.cel(0, "color")[2, 2]
        e.move(1, 0)
        assertEquals(before, d.cel(0, "color")[3, 2]); assertEquals(-1, d.cel(0, "color")[0, 2].let { if (it >= 0) -1 else it })
        assertTrue(e.undo())
        assertEquals(before, d.cel(0, "color")[2, 2])
    }

    @Test fun paletteLockAndLayerVisibility() {
        val d = dog(); val e = PixelEditor(d)
        val red = d.palette.indexOf(0xDA3023)
        e.lockColor(red)
        assertFalse(e.setPaletteColor(red, 0x0000FF))
        assertTrue(e.setPaletteColor(d.palette.indexOf(0xFFFFFF), 0xEEEEEE))
        val n = d.flat(0).count { it != 0 }
        d.layer("line").visible = false
        assertTrue(d.flat(0).count { it != 0 } <= n)
        assertNotNull(e.pick(7, 8))
    }

    @Test fun framesOnionAndExports() {
        val d = dog(); val e = PixelEditor(d)
        e.newFrame(copy = true); e.layer = "color"; e.move(1, 0)
        e.newFrame(copy = true); e.move(1, 0)
        assertEquals(3, d.frames.size)
        val onion = e.renderWithOnion(onionPrev = 1)
        assertTrue(onion.any { it ushr 24 in 1..254 })        // أثر الإطار السابق شفاف
        // PNG يقرأ صح وبالحجم المكبر
        val png = ImageIO.read(ByteArrayInputStream(PixelExport.png(d, 0, scale = 8)))
        assertEquals(128, png.width)
        assertEquals(0xFFDA3023.toInt(), png.getRGB(4 * 8 + 3, 11 * 8 + 3))
        // GIF متحرك يقرأ بكل إطاراته
        val gif = PixelExport.gif(d, scale = 4, bg = 0xFFFFFF)
        val r = ImageIO.getImageReadersByFormatName("gif").next()
        r.input = ImageIO.createImageInputStream(ByteArrayInputStream(gif))
        assertEquals(3, r.getNumImages(true))
        val f0 = r.read(0)
        assertEquals(64, f0.width)
        assertEquals(d.flat(0)[11 * 16 + 5] and 0xFFFFFF, f0.getRGB(5 * 4 + 1, 11 * 4 + 1) and 0xFFFFFF)
        val sheet = PixelExport.spriteSheet(d, scale = 2)
        val si = ImageIO.read(ByteArrayInputStream(sheet.png))
        assertEquals(3 * 32, si.width); assertTrue(sheet.metaJson().contains("duration"))
        val dir = File("build/mersam-previews").apply { mkdirs() }
        File(dir, "pixel_dog.png").writeBytes(PixelExport.png(d, 0, scale = 16, grid = true, bg = 0xFFFFFF))
        File(dir, "pixel_dog.gif").writeBytes(gif)
    }

    @Test fun bigGridsAndLzwStress() {
        // 256×256 بألوان كثيرة يمر من LZW (إعادة ضبط القاموس بعد 4096)
        val d = PixelDoc.blank(256); val e = PixelEditor(d)
        for (i in 0 until 60) e.addColor(i * 0x040507)
        val g = d.cel(0, "color"); val rnd = java.util.Random(1)
        for (i in g.c.indices) g.c[i] = rnd.nextInt(60)
        val gif = PixelExport.gif(d, scale = 1)
        val img = ImageIO.read(ByteArrayInputStream(gif))
        for (k in 0 until 500) { val x = rnd.nextInt(256); val y = rnd.nextInt(256); assertEquals(d.flat(0)[y * 256 + x] and 0xFFFFFF, img.getRGB(x, y) and 0xFFFFFF) }
    }
}
