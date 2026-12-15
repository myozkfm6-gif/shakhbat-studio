package com.vibetoon.domain.qr

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * 0.8.5: несколько QR-кодов на одном фото (коллаж кистей, страница с кодами). Раньше чтение брало первый попавшийся код -
 * какая кисть импортируется, было не угадать. Теперь картинка сначала сканируется целиком ([com.vibetoon.data.QrDecoder.scan]),
 * найденные коды - «пятна» [Spot] в долях картинки. Здесь - чистая логика без ZXing и Android (проверяется на JVM):
 * слияние повторов одного кода, порядок, маршрут ([route]), рамка обрезки вокруг кода и выбор касанием.
 */
object QrScan {
    /**
     * Найденный QR: [box] - l, t, r, b в долях картинки (0..1), [text] - прочитанная строка или null (код найден по
     * меткам, но не прочитан: размыт, мал, бликует - его можно обрезать и прочитать отдельно).
     */
    class Spot(val box: FloatArray, val text: String?) {
        val cx: Float get() = (box[0] + box[2]) / 2f
        val cy: Float get() = (box[1] + box[3]) / 2f
        val w: Float get() = box[2] - box[0]
        val h: Float get() = box[3] - box[1]
        /** Код кисти VibeToon (по префиксу строки); не прочитанный код - неизвестно. */
        val isBrush: Boolean get() = text?.startsWith(BRUSH_PREFIX) == true
        override fun toString(): String = "Spot(${box.joinToString()}, ${text?.take(12)})"
    }

    /** Что делать с картинкой после сканирования. */
    enum class Route {
        /** Кодов не найдено - прежний подробный поиск по вариантам картинки, затем ручная рамка. */
        NONE,
        /** Ровно один прочитанный код - привычный импорт. */
        SINGLE,
        /** Два и больше кода - окно обрезки: пользователь выбирает нужный код. */
        CROP
    }

    /** Префикс строки QR кисти ([com.vibetoon.domain.paint.BrushQr.PREFIX]; повторён, чтобы пакет qr не зависел от paint). */
    const val BRUSH_PREFIX = "VTB1:"
    /** Больше стольких кодов в окне не подписывается (дальше - только рамкой): коллаж на 30 кисточек не загромождает окно. */
    const val MAX_SPOTS = 12
    /** Поле вокруг кода в рамке обрезки - доля его стороны (тихая зона и запас на неточность меток). */
    const val CROP_PAD = 0.18f
    /** Пятна, перекрытые больше этой доли меньшего из них, - один и тот же код (найден разными проходами). */
    const val SAME_OVERLAP = 0.5f

    fun route(spots: List<Spot>): Route = when {
        spots.size >= 2 -> Route.CROP
        spots.size == 1 && spots[0].text != null -> Route.SINGLE
        else -> Route.NONE
    }

    /** Доля площади меньшего пятна, которую перекрывает другое. */
    fun overlap(a: FloatArray, b: FloatArray): Float {
        val iw = min(a[2], b[2]) - max(a[0], b[0])
        val ih = min(a[3], b[3]) - max(a[1], b[1])
        if (iw <= 0f || ih <= 0f) return 0f
        val sa = (a[2] - a[0]) * (a[3] - a[1]); val sb = (b[2] - b[0]) * (b[3] - b[1])
        val small = min(sa, sb)
        return if (small <= 0f) 0f else iw * ih / small
    }

    /**
     * Слияние повторов: разные проходы (масштабы, инверсия, общий и поочерёдный поиск) находят один код несколько раз.
     * Повтор - сильное перекрытие или центр внутри другого пятна; остаётся прочитанное (с текстом), из двух прочитанных -
     * первое. Пятна с некорректной рамкой отбрасываются. Итог - в порядке чтения ([ordered]).
     */
    fun merge(spots: List<Spot>): List<Spot> {
        val out = ArrayList<Spot>()
        for (s in spots) {
            val b = s.box
            if (b.size < 4 || b.any { !it.isFinite() } || b[2] <= b[0] || b[3] <= b[1]) continue
            val box = floatArrayOf(b[0].coerceIn(0f, 1f), b[1].coerceIn(0f, 1f), b[2].coerceIn(0f, 1f), b[3].coerceIn(0f, 1f))
            if (box[2] <= box[0] || box[3] <= box[1]) continue
            val c = Spot(box, s.text)
            val i = out.indexOfFirst { o -> same(o, c) }
            if (i < 0) out += c
            else if (out[i].text == null && c.text != null) out[i] = Spot(out[i].box, c.text)
        }
        return ordered(out)
    }

    private fun same(a: Spot, b: Spot): Boolean {
        if (overlap(a.box, b.box) >= SAME_OVERLAP) return true
        fun inside(p: Spot, q: Spot) = p.cx in q.box[0]..q.box[2] && p.cy in q.box[1]..q.box[3]
        // разные прочитанные строки - точно разные коды, даже если рамки грубые и задевают друг друга
        if (a.text != null && b.text != null && a.text != b.text) return false
        return inside(a, b) || inside(b, a)
    }

    /**
     * Порядок чтения: строки сверху вниз, в строке - слева направо (номера «Код 1, 2…» совпадают с тем, как пользователь
     * видит коллаж). Коды в одной строке - центры по вертикали ближе половины высоты меньшего.
     */
    fun ordered(spots: List<Spot>): List<Spot> {
        val byTop = spots.sortedBy { it.cy }
        val rows = ArrayList<MutableList<Spot>>()
        for (s in byTop) {
            val row = rows.lastOrNull()
            if (row != null && row.any { abs(it.cy - s.cy) < min(it.h, s.h) / 2f }) row += s else rows += mutableListOf(s)
        }
        return rows.flatMap { r -> r.sortedBy { it.cx } }
    }

    /** Код, рамка которого открывается первой: первый код кисти, иначе первый прочитанный, иначе первый. */
    fun initial(spots: List<Spot>): Int {
        if (spots.isEmpty()) return -1
        spots.indexOfFirst { it.isBrush }.takeIf { it >= 0 }?.let { return it }
        spots.indexOfFirst { it.text != null }.takeIf { it >= 0 }?.let { return it }
        return 0
    }

    /**
     * Рамка обрезки вокруг кода: его пятно плюс [CROP_PAD] стороны с каждой стороны, но не дальше середины зазора до
     * соседних кодов (в рамку не попадает чужой код) и в пределах картинки.
     */
    fun cropRegion(spots: List<Spot>, index: Int, pad: Float = CROP_PAD): FloatArray? {
        val s = spots.getOrNull(index) ?: return null
        val side = max(s.w, s.h)
        var l = s.box[0] - side * pad; var t = s.box[1] - side * pad
        var r = s.box[2] + side * pad; var b = s.box[3] + side * pad
        for ((j, o) in spots.withIndex()) {
            if (j == index) continue
            val ob = o.box
            val vertical = ob[3] > s.box[1] && ob[1] < s.box[3]       // соседи в той же полосе по высоте
            val horizontal = ob[2] > s.box[0] && ob[0] < s.box[2]
            if (vertical) {
                if (ob[2] <= s.box[0]) l = max(l, (ob[2] + s.box[0]) / 2f)
                if (ob[0] >= s.box[2]) r = min(r, (ob[0] + s.box[2]) / 2f)
            }
            if (horizontal) {
                if (ob[3] <= s.box[1]) t = max(t, (ob[3] + s.box[1]) / 2f)
                if (ob[1] >= s.box[3]) b = min(b, (ob[1] + s.box[3]) / 2f)
            }
        }
        return floatArrayOf(l.coerceIn(0f, 1f), t.coerceIn(0f, 1f), r.coerceIn(0f, 1f), b.coerceIn(0f, 1f))
    }

    /** Код под пальцем ([u], [v] - доли картинки); из вложенных - меньший. -1 - мимо кодов. */
    fun hit(spots: List<Spot>, u: Float, v: Float, slop: Float = 0.01f): Int {
        var best = -1; var bestArea = Float.MAX_VALUE
        for ((i, s) in spots.withIndex()) {
            if (u < s.box[0] - slop || u > s.box[2] + slop || v < s.box[1] - slop || v > s.box[3] + slop) continue
            val a = s.w * s.h
            if (a < bestArea) { best = i; bestArea = a }
        }
        return best
    }

    /** Сколько кодов целиком (центром) попадает в рамку [region] - больше одного: рамку нужно сузить. */
    fun insideRegion(spots: List<Spot>, region: FloatArray): Int =
        spots.count { it.cx in region[0]..region[2] && it.cy in region[1]..region[3] }

    /** Строка единственного кода в рамке [region] (по центру) - запас, если вырезка не прочиталась; иначе null. */
    fun soleText(spots: List<Spot>, region: FloatArray): String? {
        val inside = spots.filter { it.cx in region[0]..region[2] && it.cy in region[1]..region[3] }
        return inside.singleOrNull()?.text
    }

    /**
     * Метки, найденные без чтения кода, - правдоподобный QR: три центра искателя образуют почти прямой угол
     * (60–120°) с близкими сторонами (отношение до 1,6) и не вырождены. Так случайная «рябь» фото, похожая на метки
     * (текст, плитка), не принимается за код и не уводит одиночный импорт в окно обрезки.
     * [pts] - x, y по порядку: нижний левый, верхний левый, верхний правый (как в ZXing).
     */
    fun plausibleFinders(pts: FloatArray, minSidePx: Float = 12f): Boolean {
        if (pts.size < 6 || pts.any { !it.isFinite() }) return false
        val ax = pts[0] - pts[2]; val ay = pts[1] - pts[3]          // к нижнему левому
        val bx = pts[4] - pts[2]; val by = pts[5] - pts[3]          // к верхнему правому
        val la = hypot(ax, ay); val lb = hypot(bx, by)
        if (la < minSidePx || lb < minSidePx) return false
        if (max(la, lb) / min(la, lb) > 1.6f) return false
        val cos = (ax * bx + ay * by) / (la * lb)
        return abs(cos) <= 0.5f
    }

    /**
     * Рамка кода по центрам трёх меток (x, y: нижний левый, верхний левый, верхний правый) и числу модулей [dimension]
     * (0 - неизвестно): центр метки - в 3,5 модуля от края кода; четвёртый угол достраивается параллелограммом.
     * Итог - в пикселях: x0, y0, x1, y1.
     */
    fun boxFromFinders(pts: FloatArray, dimension: Int): FloatArray? {
        if (pts.size < 6 || pts.any { !it.isFinite() }) return null
        val blx = pts[0]; val bly = pts[1]; val tlx = pts[2]; val tly = pts[3]; val trx = pts[4]; val try_ = pts[5]
        val brx = trx + blx - tlx; val bry = try_ + bly - tly
        val xs = floatArrayOf(blx, tlx, trx, brx); val ys = floatArrayOf(bly, tly, try_, bry)
        val side = max(hypot(trx - tlx, try_ - tly), hypot(blx - tlx, bly - tly))
        if (side <= 0f) return null
        // модуль: между центрами меток (dimension - 7) модулей; неизвестно - как у версии 1 (21 модуль, запас)
        val modules = if (dimension >= 21) dimension - 7 else 14
        val grow = side / modules * 3.5f * 1.05f
        return floatArrayOf(xs.min() - grow, ys.min() - grow, xs.max() + grow, ys.max() + grow)
    }

    /** Пиксельная рамка -> доли картинки [w] x [h]. */
    fun toFractions(box: FloatArray, w: Int, h: Int): FloatArray =
        floatArrayOf(box[0] / w, box[1] / h, (box[2] + 1f) / w, (box[3] + 1f) / h)
}
