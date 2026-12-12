package com.mersam

import com.mersam.art.Cmd
import com.mersam.art.Picture
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** راسم الاختبارات: نفس الحبر الذي يرسمه أندرويد، مرسوماً بـ Java2D حتى أراجع الرسم بعيني على الحاسوب. */
object AwtInk {
    fun render(pic: Picture): BufferedImage {
        val img = BufferedImage(pic.width, pic.height, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
        pic.background?.let { g.color = Color(it, true); g.fillRect(0, 0, pic.width, pic.height) }
        for (ink in pic.inks) {
            val path = Path2D.Float()
            for (c in ink.cmds) when (c) {
                is Cmd.Move -> path.moveTo(c.p.x, c.p.y)
                is Cmd.Line -> path.lineTo(c.p.x, c.p.y)
                is Cmd.Quad -> path.quadTo(c.c.x, c.c.y, c.p.x, c.p.y)
                is Cmd.Cubic -> path.curveTo(c.c1.x, c.c1.y, c.c2.x, c.c2.y, c.p.x, c.p.y)
                Cmd.Close -> path.closePath()
            }
            ink.fill?.let { g.color = Color(it, true); g.fill(path) }
            ink.stroke?.let { g.color = Color(it, true); g.stroke = BasicStroke(ink.width.coerceAtLeast(0.6f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND); g.draw(path) }
        }
        for (l in pic.labels) {
            g.font = Font(Font.SANS_SERIF, if (l.bold) Font.BOLD else Font.PLAIN, l.size.toInt())
            g.color = Color(l.color, true)
            val w = g.fontMetrics.stringWidth(l.text)
            g.drawString(l.text, if (l.center) l.x - w / 2f else l.x, l.y)
        }
        g.dispose()
        return img
    }

    fun save(pic: Picture, name: String): File? {
        val dir = System.getProperty("mersam.previews") ?: return null
        val f = File(dir, "$name.png")
        f.parentFile.mkdirs()
        ImageIO.write(render(pic), "png", f)
        return f
    }
}
