package com.mersam

import com.mersam.art.*
import org.junit.Test
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.sin

/**
 * فيديو القطة بمحرك شخبط نفسه (Creatures + AwtInk): سكتش ثم رسم الخطوط ضربة ضربة، تلوين، ثم تعابير ووضعيات.
 * يشتغل فقط إذا انطى -Dmersam.catvideo=<مجلد>. يطلع إطارات PNG بـ24 إطار/ث.
 */
class CatVideoTest {
    @Test fun cat_video() {
        val dir = System.getenv("MERSAM_CATVIDEO") ?: return
        val out = File(dir).apply { mkdirs() }
        val W = 720; val H = 720; var n = 0
        val bg = Color(0xFFF7F1E6.toInt())
        fun frame(pics: List<Pair<Picture, AffineTransform>>) {
            val img = BufferedImage(W, H, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.color = bg; g.fillRect(0, 0, W, H)
            g.color = Color(0xFFE6DCCB.toInt()); g.fillOval(W / 2 - 200, H - 150, 400, 40)
            for ((p, t) in pics) { val r = AwtInk.render(p); val old = g.transform; g.transform(t); g.drawImage(r, 0, 0, null); g.transform = old }
            g.dispose(); ImageIO.write(img, "png", File(out, "f%05d.png".format(n++)))
        }
        val id = AffineTransform()
        fun part(p: Picture, k: Int) = Picture(p.width, p.height, null, p.inks.take(k), p.labels)

        // 1) سكتش يتبنى ضربة ضربة (2.5 ث)
        val rough = Creatures.picture(Creatures.Id.CAT, W, H, Level.ROUGH)
        val r = rough.inks.size
        for (i in 0 until 60) frame(listOf(part(rough, ((i + 1) * r / 60).coerceAtLeast(1)) to id))
        // 2) الخطوط والتلوين فوق السكتش (3 ث)
        val fin = Creatures.picture(Creatures.Id.CAT, W, H, Level.FINAL)
        val f = fin.inks.size
        for (i in 0 until 72) frame(listOf(rough to id, part(fin, ((i + 1) * f / 72).coerceAtLeast(1)) to id))
        for (i in 0 until 12) frame(listOf(fin to id))
        // 3) تتنفس وتتمايل، وتتبدل تعابيرها (كل تعبير ثانية ونص)
        val exprs = listOf(Expr.HAPPY, Expr.SURPRISED, Expr.LAUGH, Expr.SLEEPY, Expr.ANGRY, Expr.SAD, Expr.HAPPY)
        var t = 0
        for (e in exprs) {
            val p = Creatures.picture(Creatures.Id.CAT, W, H, Level.FINAL, e)
            repeat(36) {
                val s = 1.0 + 0.025 * sin(t * 2 * PI / 24)
                val a = 0.04 * sin(t * 2 * PI / 48)
                val tr = AffineTransform().apply { translate(W / 2.0, H * 0.86); rotate(a); scale(1.0, s); translate(-W / 2.0, -H * 0.86) }
                frame(listOf(p to tr)); t++
            }
        }
        // 4) تقعد، تلف لليسار، وتقفز (3 ث)
        val sit = Creatures.picture(Creatures.Id.CAT, W, H, Level.FINAL, Expr.HAPPY, Creatures.Pose.SIT)
        repeat(24) { frame(listOf(sit to id)) }
        val flip = Creatures.picture(Creatures.Id.CAT, W, H, Level.FINAL, Expr.HAPPY, flip = true)
        repeat(48) { i ->
            val h = if (i < 30) -180.0 * sin(i / 30.0 * PI) else 0.0
            val sq = if (i in 28..36) 0.9 else 1.0
            val tr = AffineTransform().apply { translate(0.0, h); translate(W / 2.0, H * 0.86); scale(2 - sq, sq); translate(-W / 2.0, -H * 0.86) }
            frame(listOf(flip to tr))
        }
        repeat(24) { frame(listOf(Creatures.picture(Creatures.Id.CAT, W, H, Level.FINAL, Expr.SLEEP, Creatures.Pose.SIT) to id)) }
    }
}
