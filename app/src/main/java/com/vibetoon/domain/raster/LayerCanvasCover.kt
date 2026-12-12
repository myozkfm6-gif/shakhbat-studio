package com.vibetoon.domain.raster

import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.MediaItem
import com.vibetoon.domain.project.MediaKind
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * 0.3.9: границы рисования после поворота, уменьшения или сдвига слоя. Пиксели слоя живут в его текстуре, а текстура -
 * в прямоугольнике слоя: после поворота/уменьшения часть холста оказывалась вне текстуры, и мазок обрывался о старую
 * рамку («невидимая стена»). Перед мазком текстура дополняется прозрачными полями так, чтобы покрыть весь видимый холст
 * (в пределах 2048 px по стороне и 4 Мп). Плотность пикселей и опорная точка слоя не меняются - картинка, ключи анимации
 * и трансформация остаются на месте, меняется только размер буфера. Чистая логика без GL и файлов.
 */
object LayerCanvasCover {
    const val MAX_SIDE = ExpandedSelectionMove.MAX_SIDE
    const val MAX_PIXELS = ExpandedSelectionMove.MAX_PIXELS.toLong()
    /** Запас за краем холста (пиксели текстуры): мазок кистью у края не упирается в границу буфера. */
    const val MARGIN = 2
    /** Холст выходит за текстуру меньше чем на столько пикселей - расширение не нужно (округления сетки). */
    const val TOLERANCE = 1.0

    data class Pad(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val isZero: Boolean get() = left == 0 && top == 0 && right == 0 && bottom == 0
        fun width(w: Int) = w + left + right
        fun height(h: Int) = h + top + bottom
        /** Те же поля для рисунка кадра другого размера (поля пропорциональны его плотности пикселей). */
        fun scaledTo(fromW: Int, fromH: Int, toW: Int, toH: Int): Pad = if (fromW == toW && fromH == toH) this else Pad(
            (left.toLong() * toW / fromW).toInt(), (top.toLong() * toH / fromH).toInt(),
            (right.toLong() * toW / fromW).toInt(), (bottom.toLong() * toH / fromH).toInt())
    }

    /**
     * Поля текстуры [texW]x[texH], чтобы она покрыла холст [canvasW]x[canvasH]. [quad] - углы текстуры на холсте
     * (8 float: (0,0), (1,0), (1,1), (0,1) единичного квадрата; аффинно - как SceneData.texQuad). null - холст уже покрыт,
     * расширять некуда (предел) или геометрия вырождена.
     */
    fun plan(quad: FloatArray, texW: Int, texH: Int, canvasW: Int, canvasH: Int,
             maxSide: Int = MAX_SIDE, maxPixels: Long = MAX_PIXELS, margin: Int = MARGIN): Pad? {
        if (quad.size < 8 || texW <= 0 || texH <= 0 || canvasW <= 0 || canvasH <= 0 || quad.any { !it.isFinite() }) return null
        val ex = (quad[2] - quad[0]).toDouble(); val ey = (quad[3] - quad[1]).toDouble()
        val fx = (quad[6] - quad[0]).toDouble(); val fy = (quad[7] - quad[1]).toDouble()
        val det = ex * fy - ey * fx
        if (kotlin.math.abs(det) < 1e-9) return null
        var minX = Double.MAX_VALUE; var minY = Double.MAX_VALUE; var maxX = -Double.MAX_VALUE; var maxY = -Double.MAX_VALUE
        for ((cx, cy) in listOf(0.0 to 0.0, canvasW.toDouble() to 0.0, canvasW.toDouble() to canvasH.toDouble(), 0.0 to canvasH.toDouble())) {
            val px = cx - quad[0]; val py = cy - quad[1]
            val u = (px * fy - py * fx) / det * texW
            val v = (ex * py - ey * px) / det * texH
            minX = minOf(minX, u); maxX = maxOf(maxX, u); minY = minOf(minY, v); maxY = maxOf(maxY, v)
        }
        fun need(over: Double): Int = if (over <= TOLERANCE) 0 else (ceil(over) + margin).coerceAtMost(1e7).toInt()
        var l = need(-minX); var r = need(maxX - texW); var t = need(-minY); var b = need(maxY - texH)
        if (l == 0 && r == 0 && t == 0 && b == 0) return null
        // предел стороны: свободное место делится между краями пропорционально нехватке
        fun fit(a: Int, c: Int, size: Int): Pair<Int, Int> {
            val room = (maxSide - size).coerceAtLeast(0)
            if (a + c <= room) return a to c
            if (room == 0) return 0 to 0
            val na = floor(a.toDouble() * room / (a + c)).toInt()
            return na to (room - na).coerceAtMost(c)
        }
        fit(l, r, texW).let { l = it.first; r = it.second }
        fit(t, b, texH).let { t = it.first; b = it.second }
        // предел площади: общий множитель полей (бинарный поиск)
        fun area(k: Double) = (texW + floor(l * k) + floor(r * k)) * (texH + floor(t * k) + floor(b * k))
        if (area(1.0) > maxPixels) {
            if (texW.toLong() * texH >= maxPixels) return null
            var lo = 0.0; var hi = 1.0
            repeat(40) { val mid = (lo + hi) / 2; if (area(mid) <= maxPixels) lo = mid else hi = mid }
            l = floor(l * lo).toInt(); r = floor(r * lo).toInt(); t = floor(t * lo).toInt(); b = floor(b * lo).toInt()
        }
        val pad = Pad(l, t, r, b)
        return if (pad.isZero) null else pad
    }

    /** RGBA (премультиплированные байты, строка 0 - верх) с прозрачными полями [pad]; исходник копируется без изменений. */
    fun padRgba(src: ByteArray, offset: Int, w: Int, h: Int, pad: Pad): ByteArray? {
        if (w <= 0 || h <= 0 || offset < 0 || offset.toLong() + w.toLong() * h * 4 > src.size) return null
        val nw = pad.width(w); val nh = pad.height(h)
        if (nw <= 0 || nh <= 0 || nw.toLong() * nh > Int.MAX_VALUE / 4) return null
        val out = ByteArray(nw * nh * 4)
        for (y in 0 until h) System.arraycopy(src, offset + y * w * 4, out, ((y + pad.top) * nw + pad.left) * 4, w * 4)
        return out
    }

    /**
     * Новый прямоугольник слоя: та же плотность (единиц холста на пиксель текстуры), рамка шире на поля. [texW]/[texH] -
     * текущий размер текстуры. null - слой не растровый или геометрия некорректна.
     */
    fun grownMedia(m: MediaItem, texW: Int, texH: Int, pad: Pad): MediaItem? {
        if (m.kind != MediaKind.IMAGE || m.vector || texW <= 0 || texH <= 0 || m.w <= 0f || m.h <= 0f ||
            !m.x.isFinite() || !m.y.isFinite() || !m.w.isFinite() || !m.h.isFinite()) return null
        val sx = m.w / texW; val sy = m.h / texH
        val x = m.x - pad.left * sx; val y = m.y - pad.top * sy
        val w = m.w + (pad.left + pad.right) * sx; val h = m.h + (pad.top + pad.bottom) * sy
        if (!x.isFinite() || !y.isFinite() || !w.isFinite() || !h.isFinite() || w <= 0f || h <= 0f) return null
        return m.copy(srcWidth = pad.width(texW), srcHeight = pad.height(texH), x = x, y = y, w = w, h = h)
    }

    /** Опорная точка, которую слой сохраняет после расширения: своя (если задана) или центр прежней рамки (как SceneTree). */
    fun keptPivot(m: MediaItem, override: Pair<Float, Float>?): Pair<Float, Float> = override ?: run {
        val x = m.x.roundToInt(); val y = m.y.roundToInt()
        val w = m.w.roundToInt().coerceAtLeast(1); val h = m.h.roundToInt().coerceAtLeast(1)
        (x + w / 2f) to (y + h / 2f)
    }

    /** Покадровый слой: те же рисунки под новыми именами файлов ([rename] - старое имя -> новое). */
    fun renamedCells(cells: List<FrameCell>, rename: Map<String, String>): List<FrameCell>? {
        val out = cells.map { c -> c.copy(file = rename[c.file] ?: return null) }
        return out
    }

    /**
     * Почему слой нельзя расширить (null - можно). Деформеры, сетки, кости и обрезка привязаны к прежнему
     * прямоугольнику слоя: для них мазок остаётся в старых границах, как раньше.
     */
    enum class Reason { NOT_RASTER, DEFORMED, CROPPED }
    fun rejection(m: MediaItem?, deformed: Boolean, cropped: Boolean): Reason? = when {
        m == null || m.kind != MediaKind.IMAGE || m.vector -> Reason.NOT_RASTER
        deformed -> Reason.DEFORMED
        cropped -> Reason.CROPPED
        else -> null
    }
}
