package com.mersam.android

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.mersam.art.Cmd
import com.mersam.art.Ink
import com.mersam.art.Label
import com.mersam.art.Picture

/**
 * راسم الحبر على أندرويد: يحول مسارات المحرك (Move/Line/Quad/Cubic/Close) إلى Path ويرسمها بفرشاة ناعمة الأطراف.
 * الخطوط بأطراف ومفاصل دائرية حتى تكون مثل خط الحبر، والنصوص العربية تُرسم بـ StaticLayout (اتجاه من اليمين لليسار تلقائياً).
 */
object PrimCanvas {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    fun path(cmds: List<Cmd>, out: Path = Path()): Path {
        out.reset()
        for (c in cmds) when (c) {
            is Cmd.Move -> out.moveTo(c.p.x, c.p.y)
            is Cmd.Line -> out.lineTo(c.p.x, c.p.y)
            is Cmd.Quad -> out.quadTo(c.c.x, c.c.y, c.p.x, c.p.y)
            is Cmd.Cubic -> out.cubicTo(c.c1.x, c.c1.y, c.c2.x, c.c2.y, c.p.x, c.p.y)
            is Cmd.Close -> out.close()
        }
        return out
    }

    @Synchronized
    fun draw(canvas: Canvas, inks: List<Ink>, labels: List<Label>, scale: Float = 1f) {
        canvas.save()
        if (scale != 1f) canvas.scale(scale, scale)
        for (ink in inks) {
            path(ink.cmds, path)
            ink.fill?.let { fill.color = it; canvas.drawPath(path, fill) }
            ink.stroke?.let { if (ink.width > 0f) { stroke.color = it; stroke.strokeWidth = ink.width; canvas.drawPath(path, stroke) } }
        }
        for (l in labels) label(canvas, l)
        canvas.restore()
    }

    private fun label(canvas: Canvas, l: Label) {
        text.color = l.color
        text.textSize = l.size
        text.typeface = if (l.bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        val w = (text.measureText(l.text) + 4f).toInt().coerceAtLeast(1)
        val layout = StaticLayout.Builder.obtain(l.text, 0, l.text.length, text, w).setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build()
        canvas.save()
        val x = if (l.center) l.x - w / 2f else l.x
        // y في المحرك هو خط القاعدة تقريباً؛ نرفع بمقدار ارتفاع السطر
        canvas.translate(x, l.y - layout.height * 0.8f)
        layout.draw(canvas)
        canvas.restore()
    }

    /** يرسم صورة كاملة في Bitmap (بخلفيتها). [scale] لتصغير المعاينات. */
    fun bitmap(p: Picture, scale: Float = 1f, transparent: Boolean = false): Bitmap {
        val w = (p.width * scale).toInt().coerceAtLeast(1); val h = (p.height * scale).toInt().coerceAtLeast(1)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        if (!transparent) p.background?.let { c.drawColor(it) }
        draw(c, p.inks, p.labels, scale)
        return b
    }

    /** طبقة شفافة بمقاس الإطار (للمشروع القابل للتعديل). */
    fun layer(width: Int, height: Int, inks: List<Ink>, labels: List<Label>, reuse: Bitmap? = null): Bitmap {
        val b = reuse?.takeIf { it.width == width && it.height == height && it.isMutable }?.also { it.eraseColor(0) } ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        draw(Canvas(b), inks, labels)
        return b
    }
}
