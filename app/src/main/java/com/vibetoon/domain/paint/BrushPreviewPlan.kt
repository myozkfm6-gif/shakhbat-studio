package com.vibetoon.domain.paint

import kotlin.math.max
import kotlin.math.min

/**
 * 0.3.3: мини-мазок кисти для списка кистей (256 x 64).
 *
 * Было: превью своей кисти строилось с её размером, ужатым до высоты полоски, но всё остальное оставалось «в пикселях
 * холста»: длина сужения 300 px при длине мазка ~250 px делала мазок почти невидимым, «Мин. толщина» 50 px
 * превращала его в сплошную кляксу, скорость (время точек) не передавалась - превью выглядело как обычная кисть
 * или пустая серая плашка.
 *
 * Стало: кисть масштабируется целиком ([fit]) - размер, пределы толщины, длины сужений и скрытое сужение пресета
 * умножаются на один коэффициент; сужения дополнительно ограничены долей длины мазка, чтобы середина мазка была видна.
 * Точки мазка идут с отметками времени (динамика скорости работает) и с постоянным зерном разброса (превью одинаковое
 * при каждом открытии). Чистые функции - Release033BrushTest.
 */
object BrushPreviewPlan {
    /** Доля высоты полоски под толщину мазка. */
    const val SIZE_FRACTION = 0.42f
    const val MIN_PREVIEW_SIZE = 6f
    /** Сужения начала и конца вместе - не больше этой доли длины мазка. */
    const val MAX_TAPER_SHARE = 0.7f
    /** Шаг времени между точками мазка, мс (≈ 60 точек в секунду - «средняя» скорость руки). */
    const val STEP_MS = 16L
    const val POINTS = 48
    const val SEED = 0x5EED

    /** Длина S-образного мазка (px) в полоске [w] x [h] - по тем же точкам, что [points]. */
    fun pathLength(w: Int, h: Int): Float {
        val pts = points(w, h)
        var len = 0f
        for (i in 1 until pts.size) len += kotlin.math.hypot(pts[i][0] - pts[i - 1][0], pts[i][1] - pts[i - 1][1])
        return len
    }

    /** Точки мазка: x, y, нажим (в начале и в конце слабый, в середине полный). */
    fun points(w: Int, h: Int): List<FloatArray> {
        val ww = max(1, w).toFloat(); val hh = max(1, h).toFloat()
        val x0 = ww * 0.08f; val x1 = ww * 0.92f
        return (0..POINTS).map { i ->
            val t = i.toFloat() / POINTS
            val x = x0 + (x1 - x0) * t
            val y = hh * 0.5f + kotlin.math.sin((t * 2f - 1f) * Math.PI.toFloat()) * -hh * 0.28f
            val pressure = (kotlin.math.sin(t * Math.PI.toFloat()) * 0.95f + 0.05f).coerceIn(0.05f, 1f)
            floatArrayOf(x, y, pressure)
        }
    }

    /** Коэффициент масштаба кисти для полоски высотой [h]. */
    fun scaleFor(p: BrushParams, h: Int): Float {
        val size = if (p.size.isFinite() && p.size > 0f) p.size else 1f
        val target = size.coerceIn(MIN_PREVIEW_SIZE, max(MIN_PREVIEW_SIZE, max(1, h) * SIZE_FRACTION))
        return target / size
    }

    /** Кисть, уменьшенная (или увеличенная) целиком под полоску [w] x [h]; цвет, форма, текстуры - те же. */
    fun fit(p: BrushParams, w: Int, h: Int): BrushParams {
        val k = scaleFor(p, h)
        val e = p.ext
        val minPx = max(BrushMath.MIN_SIZE, e.minSizePx * k)
        val maxPx = if (e.maxSizePx >= BrushMath.MAX_SIZE) e.maxSizePx else max(minPx, e.maxSizePx * k)
        var start = max(0f, e.startLengthPx * k)
        var end = max(0f, e.endLengthPx * k)
        val budget = pathLength(w, h) * MAX_TAPER_SHARE
        if (start + end > budget && start + end > 0f) {
            val f = budget / (start + end)
            start *= f; end *= f
        }
        val ext = if (BrushExtras.isPlain(e)) e else e.copy(minSizePx = minPx, maxSizePx = maxPx, startLengthPx = start, endLengthPx = end)
        return p.copy(size = p.size * k, taperPx = min(max(0f, p.taperPx * k), budget), ext = ext)
    }

    /** Штампы мини-мазка ([DabStroker.STRIDE] чисел на штамп). */
    fun dabs(p: BrushParams, w: Int, h: Int): FloatArray {
        val s = DabStroker(fit(p, w, h))
        s.seed(SEED)
        val out = ArrayList<Float>()
        fun take(a: FloatArray) { for (v in a) out.add(v) }
        val pts = points(w, h)
        take(s.begin(pts[0][0], pts[0][1], pts[0][2], 0L))
        for (i in 1 until pts.size) take(s.add(pts[i][0], pts[i][1], pts[i][2], i * STEP_MS))
        take(s.end())
        return out.toFloatArray()
    }

    /**
     * 0.8.18: цвет мини-мазка в меню кистей (RGB 0..1). Все кисти - чёрные. 0.8.19: «Обводка» - строго чёрно-белая:
     * внутри светло-серая заливка, снаружи чёрный контур ([previewGpu] делает кайму чёрной). Раньше была голубой -
     * в меню из чёрных значков она выглядела цветной кистью.
     */
    fun previewRgb(p: BrushParams): FloatArray =
        if (isOutline(p)) floatArrayOf(OUTLINE_FILL, OUTLINE_FILL, OUTLINE_FILL) else floatArrayOf(0f, 0f, 0f)

    /** Серый заливки «Обводки» в превью (0..1): светлый, но отличимый от белого фона меню. */
    const val OUTLINE_FILL = 0.9f

    private fun isOutline(p: BrushParams) = p.ext.type == BrushType.OUTLINE && p.mode != StrokeMode.ERASE

    /**
     * 0.8.19: параметры GPU для мини-мазка: у «Обводки» кайма чёрная (затемнение 1), чтобы значок был чёрно-белым при любом
     * затемнении каймы на холсте. У остальных кистей - как есть (тот же объект).
     */
    fun previewGpu(p: BrushParams, g: BrushGpu.Gpu?): BrushGpu.Gpu? =
        if (g == null || !isOutline(p)) g
        else BrushGpu.Gpu(g.ext.copyOf().also { it[BrushGpu.OUTLINE_DARK] = 1f }, g.tip, g.pattern)

    /**
     * Ключ превью: меняется, когда меняется что-то видимое в мини-мазке (не цвет кисти - превью чёрное). По нему
     * список кистей понимает, что картинку пора перестроить (после правки в конструкторе, импорта, восстановления).
     */
    fun key(p: BrushParams, textures: Map<String, BrushTexture>): String {
        val tip = p.ext.tipId?.let { if (textures.containsKey(it) || BuiltinBrushTextures.isBuiltin(it)) it else "$it?" } ?: "-"
        val pat = p.ext.patternId?.let { if (textures.containsKey(it) || BuiltinBrushTextures.isBuiltin(it)) it else "$it?" } ?: "-"
        return "${p.copy(color = 0).hashCode()}:$tip:$pat"
    }
}
