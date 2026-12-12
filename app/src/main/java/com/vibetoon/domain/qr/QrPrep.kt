package com.vibetoon.domain.qr

/**
 * 0.5.7: подготовка картинки к чтению QR (чистый Kotlin, без Android и ZXing - проверяется тестами на JVM).
 *
 * Чтение QR кисти с картинки шло одним проходом ZXing по исходным пикселям. Этого мало для «живых» картинок:
 * прозрачный PNG (прозрачный фон читался как чёрный), скриншот, обрезанный вплотную к коду (нет тихой зоны),
 * маленький QR на большом скриншоте окна, снимок с шумом JPEG. [candidates] даёт последовательность вариантов
 * одной картинки в оттенках серого - от исходного к всё более «нормализованным»; читатель (data/QrImages) пробует
 * их по очереди и останавливается на первом прочитанном.
 */
object QrPrep {
    /** Картинка в оттенках серого: [px] - яркость 0..255 (байт без знака), построчно, [w] x [h]. */
    class Gray(val w: Int, val h: Int, val px: ByteArray, val label: String) {
        fun at(x: Int, y: Int): Int = px[y * w + x].toInt() and 0xFF
    }

    /** Самая длинная сторона уменьшенных вариантов: модуль QR версии 40 (177 модулей) остаётся не меньше 3 пикселей. */
    const val SMALL_SIDE = 1024
    /** Меньше этой разницы яркостей «тёмного» и «светлого» на картинке кода нет. */
    const val MIN_CONTRAST = 40
    /** Полоса гистерезиса вокруг порога при подсчёте переходов «тёмное/светлое». */
    const val HYST = 16

    /** Яркость ARGB-пикселей; полупрозрачное смешивается с белым фоном (прозрачный PNG - белый лист, а не чёрный). */
    fun luminance(w: Int, h: Int, argb: IntArray): Gray {
        require(w > 0 && h > 0 && argb.size >= w * h)
        val out = ByteArray(w * h)
        for (i in 0 until w * h) {
            val c = argb[i]
            val a = c ushr 24
            var r = (c shr 16) and 0xFF; var g = (c shr 8) and 0xFF; var b = c and 0xFF
            if (a < 255) { r = (r * a + 255 * (255 - a)) / 255; g = (g * a + 255 * (255 - a)) / 255; b = (b * a + 255 * (255 - a)) / 255 }
            out[i] = ((r * 299 + g * 587 + b * 114) / 1000).toByte()
        }
        return Gray(w, h, out, "source")
    }

    /** Порог «тёмное/светлое» по гистограмме (метод Оцу) или null - картинка почти однотонная. */
    fun threshold(g: Gray): Int? {
        val hist = IntArray(256)
        for (b in g.px) hist[b.toInt() and 0xFF]++
        val total = g.px.size.toLong()
        var lo = 0; while (lo < 255 && hist[lo] * 1000L < total) lo++      // 0.1% крайних - шум
        var hi = 255; while (hi > 0 && hist[hi] * 1000L < total) hi--
        if (hi - lo < MIN_CONTRAST) return null
        var sum = 0.0; for (i in 0..255) sum += i.toDouble() * hist[i]
        // у чистой картинки (только 0 и 255) разделение одинаково хорошо на всём промежутке - берём его середину
        // (127), а не первое значение (0): иначе порог прилипал к чёрному и гистерезис не видел переходов
        var sumB = 0.0; var wB = 0L; var best = -1.0; var t0 = (lo + hi) / 2; var t1 = t0
        for (i in 0..255) {
            wB += hist[i]; if (wB == 0L) continue
            val wF = total - wB; if (wF == 0L) break
            sumB += i.toDouble() * hist[i]
            val mB = sumB / wB; val mF = (sum - sumB) / wF
            val between = wB.toDouble() * wF * (mB - mF) * (mB - mF)
            if (between > best * (1 + 1e-9)) { best = between; t0 = i; t1 = i }
            else if (between >= best * (1 - 1e-9)) t1 = i
        }
        return (t0 + t1) / 2
    }

    /**
     * Рамка QR-кода [l, t, r, b] (включительно) или null: строки и столбцы, где яркость много раз переходит
     * через порог [thr] (у QR - десятки переходов, у фона, текста и кнопок интерфейса - единицы). Так код
     * находится и на светлом, и на тёмном скриншоте (рамка по тёмным пикселям захватила бы весь тёмный фон).
     */
    fun codeBounds(g: Gray, thr: Int, minTransitions: Int = 10): IntArray? {
        // переход - только через полосу гистерезиса ±HYST вокруг порога: шум снимка и полутона на краях модулей не
        // «мигают» через порог на каждом пикселе (иначе строки по краям модулей набирали тысячи ложных переходов)
        val lo = (thr - HYST).coerceAtLeast(0); val hi = (thr + HYST).coerceAtMost(254)
        val rows = IntArray(g.h); val cols = IntArray(g.w)
        val colDark = BooleanArray(g.w) { (g.px[it].toInt() and 0xFF) <= thr }
        for (y in 0 until g.h) {
            val o = y * g.w
            var dark = (g.px[o].toInt() and 0xFF) <= thr
            for (x in 0 until g.w) {
                val v = g.px[o + x].toInt() and 0xFF
                if (dark && v > hi) { dark = false; rows[y]++ } else if (!dark && v <= lo) { dark = true; rows[y]++ }
                if (colDark[x] && v > hi) { colDark[x] = false; cols[x]++ } else if (!colDark[x] && v <= lo) { colDark[x] = true; cols[x]++ }
            }
        }
        // самая длинная сплошная полоса «занятых» строк/столбцов (короткие разрывы до 1% стороны не рвут полосу):
        // строка текста или ряд кнопок рядом с QR в рамку не попадает
        fun band(c: IntArray): IntArray? {
            val busy = c.filter { it > 0 }.sorted()
            val p90 = if (busy.isEmpty()) 0 else busy[(busy.size * 9) / 10]
            val need = maxOf(minTransitions, p90 / 4)
            val gap = maxOf(4, c.size / 100)
            var best: IntArray? = null; var start = -1; var last = -1
            for (i in c.indices) {
                if (c[i] < need) continue
                if (start < 0 || i - last > gap) start = i
                last = i
                if (best == null || last - start > best[1] - best[0]) best = intArrayOf(start, last)
            }
            return best?.takeIf { it[1] - it[0] >= 20 }
        }
        val ys = band(rows) ?: return null
        val xs = band(cols) ?: return null
        return intArrayOf(xs[0], ys[0], xs[1], ys[1])
    }

    /** Вырезка [box] с полями [margin] цвета фона от большей стороны (тихая зона QR - 4 модуля, тут с запасом). */
    fun cropWithMargin(g: Gray, box: IntArray, margin: Float = 0.12f, label: String = "crop"): Gray {
        val cw = box[2] - box[0] + 1; val ch = box[3] - box[1] + 1
        val m = (maxOf(cw, ch) * margin).toInt().coerceAtLeast(8)
        val w = cw + 2 * m; val h = ch + 2 * m
        // поля - цвета фона кода: средняя яркость кольца чуть СНАРУЖИ рамки (тихая зона). У светлого QR на тёмном
        // фоне поля тёмные, иначе белая рамка вокруг тёмной тихой зоны мешала бы найти метки в инверсии; рамка у края
        // картинки (снаружи ничего нет) - поля белые
        val d = maxOf(2, maxOf(cw, ch) / 50)
        var sum = 0L; var n = 0
        fun sample(x: Int, y: Int) { if (x in 0 until g.w && y in 0 until g.h) { sum += g.at(x, y); n++ } }
        for (x in box[0] - d..box[2] + d) { sample(x, box[1] - d); sample(x, box[3] + d) }
        for (y in box[1] - d..box[3] + d) { sample(box[0] - d, y); sample(box[2] + d, y) }
        val fill: Byte = if (n == 0 || sum / n >= 128) -1 else 0
        val out = ByteArray(w * h) { fill }
        for (y in 0 until ch) System.arraycopy(g.px, (box[1] + y) * g.w + box[0], out, (y + m) * w + m, cw)
        return Gray(w, h, out, label)
    }

    /** Белые поля вокруг всей картинки (скриншот QR, обрезанный вплотную к модулям). */
    fun withMargin(g: Gray, margin: Float = 0.12f): Gray = cropWithMargin(g, intArrayOf(0, 0, g.w - 1, g.h - 1), margin, g.label + "+margin")

    /** Уменьшение усреднением площади до [maxSide] по большей стороне (шум JPEG и зерно снимка сглаживаются). */
    fun scaled(g: Gray, maxSide: Int): Gray {
        val longest = maxOf(g.w, g.h)
        if (longest <= maxSide) return g
        val w = maxOf(1, (g.w.toLong() * maxSide / longest).toInt()); val h = maxOf(1, (g.h.toLong() * maxSide / longest).toInt())
        val out = ByteArray(w * h)
        for (y in 0 until h) {
            val y0 = y * g.h / h; val y1 = maxOf(y0 + 1, (y + 1) * g.h / h)
            for (x in 0 until w) {
                val x0 = x * g.w / w; val x1 = maxOf(x0 + 1, (x + 1) * g.w / w)
                var s = 0; for (yy in y0 until y1) { val o = yy * g.w; for (xx in x0 until x1) s += g.px[o + xx].toInt() and 0xFF }
                out[y * w + x] = (s / ((y1 - y0) * (x1 - x0))).toByte()
            }
        }
        return Gray(w, h, out, g.label + "@" + maxSide)
    }

    /** Чёрно-белая картинка по порогу [thr] (бледный, серый или цветной QR - в чистый контраст). */
    fun binarized(g: Gray, thr: Int): Gray =
        Gray(g.w, g.h, ByteArray(g.px.size) { if ((g.px[it].toInt() and 0xFF) <= thr) 0 else -1 }, g.label + "/bw")

    /**
     * Варианты для чтения - по очереди, лениво (следующий строится, только если предыдущий не прочитан):
     * исходная картинка; она же с белыми полями; вырезка по тёмной рамке с полями (маленький QR на скриншоте);
     * уменьшенные копии (шум снимка); чёрно-белая вырезка по порогу Оцу (бледный или цветной QR).
     */
    fun candidates(w: Int, h: Int, argb: IntArray): Sequence<Gray> = sequence {
        val src = luminance(w, h, argb)
        yield(src)
        yield(withMargin(src))
        val thr = threshold(src) ?: return@sequence
        val box = codeBounds(src, thr)
        val crop = box?.let { cropWithMargin(src, it) }
        if (crop != null && (crop.w < src.w * 0.9 || crop.h < src.h * 0.9)) yield(crop)
        val small = scaled(src, SMALL_SIDE)
        if (small !== src) { yield(small); yield(withMargin(small)) }
        if (crop != null) {
            val smallCrop = scaled(crop, SMALL_SIDE)
            if (smallCrop !== crop) yield(smallCrop)
            yield(binarized(smallCrop, threshold(smallCrop) ?: thr))
        } else yield(binarized(withMargin(small), thr))
    }

    // ---------------------------------------------------------------- 0.5.8: ручная рамка

    /** Рамка ручного выбора меньше этого (пикселей картинки по любой стороне) - слишком мала для QR. */
    const val MIN_REGION = 24
    /** Короткая сторона вырезки по рамке растягивается хотя бы до этого (маленький QR на скриншоте - крупнее модули). */
    const val REGION_MIN_SIDE = 720

    /**
     * Рамка ручного выбора в долях картинки ([l], [t], [r], [b]; концы в любом порядке, выход за край обрезается) ->
     * пиксели [x0, y0, x1, y1] включительно. null - рамка уже [MIN_REGION] пикселей или картинка пустая.
     */
    fun regionBox(w: Int, h: Int, l: Float, t: Float, r: Float, b: Float): IntArray? {
        if (w <= 0 || h <= 0 || !(l.isFinite() && t.isFinite() && r.isFinite() && b.isFinite())) return null
        val x0 = (minOf(l, r).coerceIn(0f, 1f) * w).toInt().coerceIn(0, w - 1)
        val y0 = (minOf(t, b).coerceIn(0f, 1f) * h).toInt().coerceIn(0, h - 1)
        val x1 = (Math.ceil((maxOf(l, r).coerceIn(0f, 1f) * w).toDouble()).toInt() - 1).coerceIn(0, w - 1)
        val y1 = (Math.ceil((maxOf(t, b).coerceIn(0f, 1f) * h).toDouble()).toInt() - 1).coerceIn(0, h - 1)
        if (x1 - x0 + 1 < MIN_REGION || y1 - y0 + 1 < MIN_REGION) return null
        return intArrayOf(x0, y0, x1, y1)
    }

    /** Увеличение (билинейно, не больше x4), пока короткая сторона меньше [minSide]; иначе та же картинка. */
    fun upscaled(g: Gray, minSide: Int): Gray {
        val shortest = minOf(g.w, g.h)
        if (shortest <= 0 || shortest >= minSide) return g
        val k = minOf(4f, minSide.toFloat() / shortest)
        val w = (g.w * k).toInt().coerceAtLeast(1); val h = (g.h * k).toInt().coerceAtLeast(1)
        val out = ByteArray(w * h)
        for (y in 0 until h) {
            val fy = ((y + 0.5f) / k - 0.5f).coerceIn(0f, (g.h - 1).toFloat())
            val y0 = fy.toInt(); val y1 = minOf(y0 + 1, g.h - 1); val ty = fy - y0
            for (x in 0 until w) {
                val fx = ((x + 0.5f) / k - 0.5f).coerceIn(0f, (g.w - 1).toFloat())
                val x0 = fx.toInt(); val x1 = minOf(x0 + 1, g.w - 1); val tx = fx - x0
                val top = g.at(x0, y0) * (1 - tx) + g.at(x1, y0) * tx
                val bot = g.at(x0, y1) * (1 - tx) + g.at(x1, y1) * tx
                out[y * w + x] = (top * (1 - ty) + bot * ty + 0.5f).toInt().coerceIn(0, 255).toByte()
            }
        }
        return Gray(w, h, out, g.label + "^" + minSide)
    }

    /**
     * Варианты для чтения ТОЛЬКО внутри рамки [box] (пиксели, см. [regionBox]): вырезка с полями цвета фона снаружи
     * рамки; она же увеличенная (маленький QR на скриншоте); тесная вырезка по модулям внутри рамки; чёрно-белая;
     * уменьшенная (крупный снимок). Остальная картинка (тёмный интерфейс, текст, другие коды) не мешает поиску меток.
     */
    fun regionCandidates(w: Int, h: Int, argb: IntArray, box: IntArray): Sequence<Gray> = sequence {
        if (box.size < 4 || box[0] < 0 || box[1] < 0 || box[2] >= w || box[3] >= h || box[2] < box[0] || box[3] < box[1]) return@sequence
        val src = luminance(w, h, argb)
        val region = cropWithMargin(src, box, 0.12f, "region")
        yield(region)
        val up = upscaled(region, REGION_MIN_SIDE)
        if (up !== region) yield(up)
        val thr = threshold(region)
        if (thr != null) {
            codeBounds(region, thr)?.let { inner ->
                if (inner[2] - inner[0] + 1 < region.w * 0.9 || inner[3] - inner[1] + 1 < region.h * 0.9) {
                    val tight = cropWithMargin(region, inner, 0.12f, "region/crop")
                    yield(tight)
                    val tightUp = upscaled(tight, REGION_MIN_SIDE)
                    if (tightUp !== tight) yield(tightUp)
                }
            }
            yield(binarized(up, threshold(up) ?: thr))
        }
        val small = scaled(region, SMALL_SIDE)
        if (small !== region) { yield(small); threshold(small)?.let { yield(binarized(small, it)) } }
    }
}
