package com.vibetoon.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.vibetoon.domain.project.TextBidi
import com.vibetoon.domain.project.TextFx
import com.vibetoon.domain.project.TextFxMath
import com.vibetoon.domain.project.TextPathMath
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

/** Результат отрисовки текста: Bitmap для текстуры и размер блока в пикселях холста. */
class RenderedText(val bitmap: Bitmap, val layoutWidth: Float, val layoutHeight: Float) {
    /** 0.6.5: картинка из пула [TextRenderer] - вернуть [TextRenderer.release] вместо recycle(). */
    var pooled: Boolean = false
        internal set
}

/**
 * Текст -> Bitmap средствами Android (TextPaint и StaticLayout), без нативного рендера шрифтов.
 * Дальше Bitmap уходит в C++ как обычная текстура, поэтому текст работает с трансформациями и
 * ключами. Размер блока в пикселях холста не зависит от разрешения текстуры: если блок больше
 * [MAX_SIDE], текстура рисуется с уменьшением, а на холсте остаётся тот же размер.
 */
class TextRenderer(private val fonts: FontRegistry) {

    fun render(
        text: String, color: Int, fontKey: String, sizePx: Float,
        gradient: List<Long> = emptyList(), gradientAngle: Float = 0f,
        strokeWidth: Float = 0f, strokeColor: Int = 0xFF000000.toInt(),
        align: Int = 0, lineSpacing: Float = 1f, letterSpacing: Float = 0f, direction: Int = TextBidi.AUTO
    ): RenderedText {
        val size = com.vibetoon.domain.project.TextSizing.size(sizePx, MIN_SIZE, MAX_SIZE)   // спринт 65: NaN -> размер по умолчанию
        val content = text.ifEmpty { " " }
        val dir = TextBidi.coerce(direction)
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = fonts.typeface(fontKey)
            this.letterSpacing = com.vibetoon.domain.project.TextSizing.letterSpacing(letterSpacing)
        }
        // спринт 39: выравнивание в модели физическое (слева/справа), а StaticLayout считает его от направления абзаца,
        // поэтому каждому абзацу ставится свой AlignmentSpan (в режиме «Авто» абзацы могут быть разного направления)
        val firstRtl = TextBidi.paragraphRtl(dir, content.substringBefore('\n'))
        val alignment = layoutAlignment(TextBidi.layoutAlign(align, firstRtl))
        val heuristic = when (dir) {
            TextBidi.RTL -> android.text.TextDirectionHeuristics.RTL
            TextBidi.LTR -> android.text.TextDirectionHeuristics.LTR
            else -> android.text.TextDirectionHeuristics.FIRSTSTRONG_LTR
        }
        val spanned = android.text.SpannableStringBuilder(content)
        var paraStart = 0
        for (para in content.split('\n')) {
            val end = paraStart + para.length
            val a = layoutAlignment(TextBidi.layoutAlign(align, TextBidi.paragraphRtl(dir, para)))
            val spanEnd = minOf(content.length, end + 1)   // абзац вместе с его \n: границы PARAGRAPH-спана
            if (spanEnd > paraStart) spanned.setSpan(android.text.style.AlignmentSpan.Standard(a), paraStart, spanEnd, android.text.Spanned.SPAN_PARAGRAPH)
            paraStart = end + 1
        }
        val lineMul = com.vibetoon.domain.project.TextSizing.lineSpacing(lineSpacing)
        // Без переноса по ширине: ширина блока = самая длинная строка (переносы только по Enter)
        val longest = content.split('\n').maxOf { paint.measureText(it) }
        val sw = com.vibetoon.domain.project.TextSizing.stroke(strokeWidth, MAX_STROKE)
        val pad = size * 0.12f + sw
        val layoutW = max(1, ceil(longest).toInt() + 1)
        val layout = StaticLayout.Builder.obtain(spanned, 0, spanned.length, paint, layoutW)
            .setAlignment(alignment)
            .setTextDirection(heuristic)
            .setLineSpacing(0f, lineMul)
            .setIncludePad(false)
            .build()
        // Градиентная заливка: линейный градиент вдоль угла через весь блок текста
        if (gradient.size >= 2) {
            val e = gradientEnds(com.vibetoon.domain.project.TextSizing.angle(gradientAngle), layoutW.toFloat(), layout.height.toFloat())
            paint.shader = android.graphics.LinearGradient(
                e[0], e[1], e[2], e[3],
                gradient.map { it.toInt() }.toIntArray(), null, android.graphics.Shader.TileMode.CLAMP
            )
        }
        val totalW = layoutW + 2 * pad
        val totalH = layout.height + 2 * pad

        val side = com.vibetoon.domain.project.TextSizing.bitmap(totalW, totalH, MAX_SIDE)
        val bw = side[0]
        val bh = side[1]
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)   // premultiplied
        val canvas = Canvas(bmp)
        canvas.scale(bw / totalW, bh / totalH)
        canvas.translate(pad, pad)
        if (sw > 0f) {   // обводка рисуется ДО заливки: снаружи букв остаётся sw px контура
            val sp = TextPaint(paint).apply {
                shader = null; this.color = strokeColor
                style = android.graphics.Paint.Style.STROKE; this.strokeWidth = 2f * sw; strokeJoin = android.graphics.Paint.Join.ROUND
            }
            StaticLayout.Builder.obtain(spanned, 0, spanned.length, sp, layoutW)
                .setAlignment(alignment).setTextDirection(heuristic).setLineSpacing(0f, lineMul).setIncludePad(false).build().draw(canvas)   // тот же layout, что и у заливки: обводка не разъезжается
        }
        layout.draw(canvas)
        return RenderedText(bmp, totalW, totalH)
    }

    /**
     * Текст с эффектами на момент [t] (секунды проекта): печать, счётчик, тряска, контур, толщина,
     * рандомизатор. Размер блока считается по самой длинной возможной строке и не зависит от [t],
     * поэтому слой не «дышит». Буквы рисуются по одной (каждая со своим смещением и углом).
     */
    fun renderFx(
        text: String, color: Int, fontKey: String, sizePx: Float,
        gradient: List<Long>, gradientAngle: Float, fx: TextFx, t: Float, fps: Int,
        strokeWidth: Float = 0f, strokeColor: Int = 0xFF000000.toInt(),
        align: Int = 0, lineSpacing: Float = 1f, letterSpacing: Float = 0f, direction: Int = TextBidi.AUTO,
        /** 0.6.3: эффекты для размера блока (самые большие значения ключей) - размер текстуры не зависит от кадра. */
        box: TextFx = fx
    ): RenderedText {
        // выравнивание и интервалы работают без текстовых эффектов; с эффектами буквы рисуются по одной и остаются с обычными интервалами
        if (!fx.active && !box.active) return render(text, color, fontKey, sizePx, gradient, gradientAngle, strokeWidth, strokeColor, align, lineSpacing, letterSpacing, direction)
        val sw = com.vibetoon.domain.project.TextSizing.stroke(strokeWidth, MAX_STROKE)
        val size = com.vibetoon.domain.project.TextSizing.size(sizePx, MIN_SIZE, MAX_SIZE)   // спринт 65: NaN -> размер по умолчанию
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = fonts.typeface(fontKey)
        }
        val template = (if (fx.counter) TextFxMath.counterWidest(text, fx, fps) else text).ifEmpty { " " }
        val metrics = paint.fontMetrics
        val lineH = metrics.descent - metrics.ascent
        val tLines = template.split('\n')
        val layoutW = max(1f, ceil(tLines.maxOf { paint.measureText(it) }) + 1f)
        val layoutH = lineH * tLines.size
        val strokeMax = size * 0.06f
        // 0.6.3: текст по пути - фигура из кэша (пересчёт только при смене её параметров); не задан путь - обычная строка
        val path = if (fx.onPath) TextPathMath.cached(fx, layoutW, size) else null
        val shakePad = max(fx.shake, box.shake) * size * 0.25f
        val pad = size * 0.12f + max(if (fx.onPath) 0f else TextFxMath.pathPad(layoutW, max(abs(fx.pathBend), abs(box.pathBend))), shakePad) + strokeMax + sw
        val totalW: Float
        val totalH: Float
        if (path != null) {
            // блок симметричен относительно центра слоя (там центр пути): правка фигуры не сдвигает текст на холсте
            val ext = TextPathMath.extent(path)
            val margin = (if (fx.pathPerChar) size * 0.75f else layoutW / 2f) + lineH * tLines.size + pad
            totalW = 2f * (ext[0] + margin)
            totalH = 2f * (ext[1] + margin)
        } else {
            totalW = layoutW + 2 * pad
            totalH = layoutH + 2 * pad
        }
        val gx = if (path != null) 0f else pad
        val gw0 = if (path != null) totalW else layoutW
        val gh0 = if (path != null) totalH else layoutH
        var gradShader: android.graphics.Shader? = null
        if (gradient.size >= 2) {
            val e = gradientEnds(com.vibetoon.domain.project.TextSizing.angle(gradientAngle), gw0, gh0)
            gradShader = android.graphics.LinearGradient(
                e[0] + gx, e[1] + gx, e[2] + gx, e[3] + gx,
                gradient.map { it.toInt() }.toIntArray(), null, android.graphics.Shader.TileMode.CLAMP
            )
            paint.shader = gradShader
        }
        val inv = android.graphics.Matrix()
        val strokePaint = if (sw > 0f) TextPaint(paint).apply {
            shader = null; this.color = strokeColor
            style = android.graphics.Paint.Style.STROKE; this.strokeWidth = 2f * sw + (if (fx.weight) paint.strokeWidth else 0f); strokeJoin = android.graphics.Paint.Join.ROUND
        } else null
        if (fx.weight) {
            paint.style = android.graphics.Paint.Style.FILL_AND_STROKE
            paint.strokeWidth = strokeMax * (TextFxMath.weightAt(fx, t) - TextFxMath.WEIGHT_MIN) / (TextFxMath.WEIGHT_MAX - TextFxMath.WEIGHT_MIN)
            paint.strokeJoin = android.graphics.Paint.Join.ROUND
        }
        // 0.6.5: в Play у текста на пути (картинка - вся фигура пути, до 2048²) - меньший предел стороны и картинка из пула:
        // раньше каждый кадр выделялось и заливалось до 16 МБ, отсюда падение FPS. Размер слоя (в единицах раскладки) тот же.
        val bud = budget.get()
        val side = if (bud != null && bud.maxSide < MAX_SIDE) com.vibetoon.domain.project.TextSizing.bitmap(totalW, totalH, bud.maxSide)
            else com.vibetoon.domain.project.TextSizing.bitmap(totalW, totalH, MAX_SIDE)
        val bmp = if (bud?.pool == true) acquire(side[0], side[1]) else Bitmap.createBitmap(side[0], side[1], Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.scale(bmp.width / totalW, bmp.height / totalH)
        val geometry = TextFxMath.display(text, fx.copy(progress = false), t, fps).split('\n')   // раскладка без обрезки печати
        val masked = TextFxMath.display(text, fx, t, fps).split('\n')
        val off = FloatArray(2)
        val arc = FloatArray(3)
        val tmp = FloatArray(2)
        val ox = totalW / 2f
        val oy = totalH / 2f
        var glyph = 0
        // спринт 39: буквы рисуются в визуальном порядке (TextBidi): в RTL-абзаце справа налево, числа и латиница внутри -
        // слева направо, скобки зеркалятся; связанные арабские буквы рисуются словом, чтобы шрифт собрал их формы.
        // Строка встаёт по выравниванию (слева/по центру/справа), счётчик - как раньше по центру.
        val dir = TextBidi.coerce(direction)
        for ((li, line) in geometry.withIndex()) {
            val rtl = TextBidi.paragraphRtl(dir, line)
            val units = TextBidi.visualUnits(line, rtl)
            // спринт 40: невидимые знаки направления (LRM/RLM, изоляты LRI…PDI, встраивания) не рисуются и не занимают места
            val widths = FloatArray(units.size) { ui -> if (TextBidi.isControlUnit(line, units[ui].range)) 0f else paint.measureText(line, units[ui].range.first, units[ui].range.last + 1) }
            // строка без RTL - позиции как раньше, по ширине начала строки (с кернингом)
            val plain = units.all { it.level == 0 }
            val lineW = if (plain) paint.measureText(line) else widths.sum()
            // 0.6.5: позиции начала букв - один раз на строку (раньше measureText от начала строки для каждой буквы: n²)
            val starts = if (plain) prefixWidths(paint, line, units) else null
            val startX = if (fx.counter) (layoutW - lineW) / 2f else TextBidi.lineStartX(align, layoutW, lineW)
            val baseY = pad - metrics.ascent + li * lineH
            val maskLine = masked.getOrNull(li)
            val pathStart = if (path != null) TextPathMath.lineStart(fx, path.length, lineW, t) else 0f
            var before = 0f
            for ((ui, u) in units.withIndex()) {
                val gw = widths[ui]
                val center = startX + (if (starts != null) starts[ui] else before) + gw / 2f
                before += gw
                if (TextBidi.isControlUnit(line, u.range)) continue
                // счёт букв для тряски идёт по логическому порядку, как и раньше (первая введённая буква - первая)
                val gi = glyph + u.range.first
                val visible = u.range.count { maskLine?.getOrNull(it) != '\u0000' }
                if (visible == 0) continue
                val full = line.substring(u.range.first, u.range.last + 1)
                val ch = when {
                    visible < full.length -> full.substring(0, visible)   // печать: видна логически первая часть слова
                    u.rtl && full.length == 1 -> TextBidi.mirror(full[0]).toString()
                    else -> full
                }
                val cw = if (ch.length == full.length) gw else paint.measureText(ch)
                // часть RTL-слова прижата к его правому краю (начало слова справа), LTR - к левому
                val dx = when {
                    ch.length == full.length -> -gw / 2f
                    u.rtl -> gw / 2f - cw
                    else -> -gw / 2f
                }
                TextFxMath.shakeOffset(gi, fx, t, size, off)
                canvas.save()
                var tx = pad + center + off[0]
                var ty = baseY + off[1]
                var deg = 0f
                if (path != null) {
                    // буква на пути: центр буквы на её расстоянии от начала строки, строки - поперёк пути
                    if (!TextPathMath.placeGlyph(path, fx, pathStart, center - startX, lineW, li * lineH, gw / 2f, arc, tmp)) { canvas.restore(); continue }
                    tx = ox + arc[0] + off[0]; ty = oy + arc[1] + off[1]
                    deg = Math.toDegrees(arc[2].toDouble()).toFloat()
                } else if (!fx.onPath && fx.pathBend != 0f) {   // изгиб дуги - только у прямой строки
                    TextFxMath.onArc(center, layoutW, fx.pathBend, arc)
                    tx = pad + arc[0] + off[0]; ty = baseY + arc[1] + off[1]
                    deg = Math.toDegrees(arc[2].toDouble()).toFloat()
                }
                canvas.translate(tx, ty)
                if (deg != 0f) canvas.rotate(deg)
                if (gradShader != null) {   // градиент общий для всего блока, а не едет за буквой
                    inv.setTranslate(-tx, -ty); inv.postRotate(-deg)
                    gradShader.setLocalMatrix(inv)
                }
                if (strokePaint != null) drawUnit(canvas, ch, dx, u.rtl, strokePaint)   // обводка до заливки
                drawUnit(canvas, ch, dx, u.rtl, paint)
                canvas.restore()
            }
            glyph += line.length
        }
        return RenderedText(bmp, totalW, totalH).also { it.pooled = bud?.pool == true }
    }

    // ---- 0.6.5: бюджет картинок текста в Play ----
    private class Budget(val maxSide: Float, val pool: Boolean)
    private val budget = ThreadLocal<Budget?>()
    private val free = ArrayList<Bitmap>()

    /**
     * Рисование текста в [block] с пределом стороны картинки [maxSide] и (при [pool]) картинками из пула: результат с
     * [RenderedText.pooled] возвращается [release] после заливки в текстуру. Настройка - только для текущего потока.
     */
    fun <T> withBudget(maxSide: Float, pool: Boolean, block: () -> T): T {
        val prev = budget.get()
        budget.set(Budget(maxSide.coerceIn(MIN_PLAY_SIDE, MAX_SIDE), pool))
        try { return block() } finally { budget.set(prev) }
    }

    /** Картинка нужного размера из пула (очищенная) или новая. */
    private fun acquire(w: Int, h: Int): Bitmap {
        synchronized(free) {
            val i = free.indexOfFirst { it.width == w && it.height == h && !it.isRecycled }
            if (i >= 0) return free.removeAt(i).also { it.eraseColor(0) }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    }

    /** Вернуть картинку текста: из пула - обратно в пул (не больше [POOL_MAX] штук), иначе recycle(). */
    fun release(r: RenderedText) {
        val b = r.bitmap
        if (!r.pooled || b.isRecycled) { if (!b.isRecycled) b.recycle(); return }
        val drop = synchronized(free) {
            free += b
            if (free.size > POOL_MAX) free.removeAt(0) else null
        }
        drop?.recycle()
    }

    /**
     * Ширина строки до начала каждой единицы - ровно как прежний measureText(line, 0, start) (с кернингом), но один раз на
     * строку и шрифт: в Play текст на пути перерисовывается каждый кадр, а раскладка строк не меняется.
     */
    private fun prefixWidths(paint: TextPaint, line: String, units: List<TextBidi.VisualUnit>): FloatArray {
        val key = PrefixKey(System.identityHashCode(paint.typeface), paint.textSize, paint.letterSpacing, line)
        synchronized(prefixCache) { prefixCache[key]?.let { if (it.size == units.size) return it } }
        val out = FloatArray(units.size) { ui -> paint.measureText(line, 0, units[ui].range.first) }
        synchronized(prefixCache) { prefixCache[key] = out }
        return out
    }
    private data class PrefixKey(val face: Int, val size: Float, val spacing: Float, val line: String)
    private val prefixCache = object : LinkedHashMap<PrefixKey, FloatArray>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<PrefixKey, FloatArray>?): Boolean = size > 128
    }

    /** Единица текста: RTL-слово рисуется как RTL-ран (формы арабских букв), остальное - обычным drawText. */
    private fun drawUnit(canvas: Canvas, s: String, x: Float, rtl: Boolean, p: android.graphics.Paint) {
        if (rtl && s.length > 1) canvas.drawTextRun(s, 0, s.length, 0, s.length, x, 0f, true, p)
        else canvas.drawText(s, x, 0f, p)
    }

    /** 0 NORMAL, 1 CENTER, 2 OPPOSITE (TextBidi.layoutAlign) -> Layout.Alignment. */
    private fun layoutAlignment(code: Int): Layout.Alignment = when (code) {
        1 -> Layout.Alignment.ALIGN_CENTER
        2 -> Layout.Alignment.ALIGN_OPPOSITE
        else -> Layout.Alignment.ALIGN_NORMAL
    }

    companion object {
        /**
         * Концы линии градиента [x0, y0, x1, y1] для угла в градусах (0 - слева направо, 90 - сверху вниз) в блоке w x h.
         * Линия проходит через центр и достаточно длинная, чтобы углы блока получили крайние цвета.
         */
        fun gradientEnds(angleDeg: Float, w: Float, h: Float): FloatArray {
            val rad = Math.toRadians(angleDeg.toDouble())
            val dx = Math.cos(rad).toFloat()
            val dy = Math.sin(rad).toFloat()
            val half = (kotlin.math.abs(dx) * w + kotlin.math.abs(dy) * h) / 2f
            val cx = w / 2f
            val cy = h / 2f
            return floatArrayOf(cx - dx * half, cy - dy * half, cx + dx * half, cy + dy * half)
        }

        const val MAX_STROKE = 50f
        const val MAX_SIDE = 2048f
        /** 0.6.5: предел стороны картинки анимированного текста в Play (вся фигура пути - до 4 раз меньше пикселей). */
        const val PLAY_SIDE = 1024f
        const val MIN_PLAY_SIDE = 256f
        const val POOL_MAX = 4
        const val MIN_SIZE = 4f
        const val MAX_SIZE = 1500f
    }
}
