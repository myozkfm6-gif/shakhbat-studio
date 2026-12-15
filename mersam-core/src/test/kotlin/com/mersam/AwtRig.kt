package com.mersam

import com.shakhbat.rig.*
import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.geom.Path2D
import java.awt.image.BufferedImage

/** راسم اختبار لعناصر الهيكل: الأشكال المتجهية + المثلثات المكسوة بصور الأطلس + أقنعة القص. */
object AwtRig {
    fun render(items: List<DrawItem>, w: Int, h: Int, bg: Int, atlas: Atlas?, pages: Map<String, BufferedImage>): BufferedImage {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        g.color = Color(bg, true); g.fillRect(0, 0, w, h)
        var clip: Path2D? = null
        for (it in items) when (it) {
            is DrawItem.ClipStart -> clip = Path2D.Float().apply { moveTo(it.xy[0], it.xy[1]); for (k in 2 until it.xy.size step 2) lineTo(it.xy[k], it.xy[k + 1]); closePath() }
            is DrawItem.ClipEnd -> clip = null
            is DrawItem.Vec -> {
                val one = AwtInk.render(com.mersam.art.Picture(w, h, null, listOf(it.ink)))
                g.clip = clip; g.drawImage(one, 0, 0, null); g.clip = null
            }
            is DrawItem.Tex -> {
                val r = atlas?.regions?.get(it.image) ?: continue
                val page = pages[r.page] ?: continue
                val a = ((it.color ushr 24) and 255) / 255f
                g.composite = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a)
                for (t in it.tri.indices step 3) {
                    val i0 = it.tri[t]; val i1 = it.tri[t + 1]; val i2 = it.tri[t + 2]
                    val su = { i: Int -> r.x + it.uv[i * 2] * r.w }
                    val sv = { i: Int -> r.y + it.uv[i * 2 + 1] * r.h }
                    val src = doubleArrayOf(su(i0).toDouble(), sv(i0).toDouble(), su(i1).toDouble(), sv(i1).toDouble(), su(i2).toDouble(), sv(i2).toDouble())
                    val dst = doubleArrayOf(it.xy[i0 * 2].toDouble(), it.xy[i0 * 2 + 1].toDouble(), it.xy[i1 * 2].toDouble(), it.xy[i1 * 2 + 1].toDouble(), it.xy[i2 * 2].toDouble(), it.xy[i2 * 2 + 1].toDouble())
                    val m = solve(src, dst) ?: continue
                    val tri = Path2D.Double().apply { moveTo(dst[0], dst[1]); lineTo(dst[2], dst[3]); lineTo(dst[4], dst[5]); closePath() }
                    // توسيع بسيط للمثلث لتفادي الشقوق بين المثلثات
                    g.clip = tri; if (clip != null) g.clip(clip)
                    g.stroke = BasicStroke(1f)
                    val old = g.transform; g.transform(m); g.drawImage(page, 0, 0, null); g.transform = old
                    g.clip = null
                }
                g.composite = AlphaComposite.SrcOver
            }
        }
        g.dispose(); return img
    }

    /** تحويل أفيني يرسل مثلث المصدر إلى مثلث الهدف. */
    private fun solve(s: DoubleArray, d: DoubleArray): AffineTransform? {
        val (x0, y0, x1, y1, x2, y2) = s.toList().let { listOf(it[0], it[1], it[2], it[3], it[4], it[5]) }.let { Six(it) }
        val det = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
        if (kotlin.math.abs(det) < 1e-9) return null
        val a = ((d[2] - d[0]) * (y2 - y0) - (d[4] - d[0]) * (y1 - y0)) / det
        val c = ((d[4] - d[0]) * (x1 - x0) - (d[2] - d[0]) * (x2 - x0)) / det
        val b = ((d[3] - d[1]) * (y2 - y0) - (d[5] - d[1]) * (y1 - y0)) / det
        val dd = ((d[5] - d[1]) * (x1 - x0) - (d[3] - d[1]) * (x2 - x0)) / det
        val tx = d[0] - a * x0 - c * y0; val ty = d[1] - b * x0 - dd * y0
        return AffineTransform(a, b, c, dd, tx, ty)
    }
    private class Six(val v: List<Double>) { operator fun component1() = v[0]; operator fun component2() = v[1]; operator fun component3() = v[2]; operator fun component4() = v[3]; operator fun component5() = v[4]; operator fun component6() = v[5] }
}
