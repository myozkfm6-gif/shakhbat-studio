package com.vibetoon.domain.anim

import kotlin.math.pow

/**
 * 0.7.3: настройки «Контурного градиента», которых нет среди 8 параметров эффекта (ключи параметров - только p0..p7):
 * сторона контура (внутри / снаружи / с обеих сторон), течение цветов (волной вдоль контура / по очереди всем контуром)
 * и свои цвета (палитра «Свои цвета», от 2 до 5 цветов).
 *
 * Хранятся в [Effect.x] (8 чисел, сохраняются в project.json как "x") и идут в запись шейдера после времени:
 * запись = [тип, p0..p7, время, x0..x7] ([EffectMath.RECORD] = 18), в шейдере - uP2 (x0..x3) и uP3 (x4..x7).
 * Раскладка x: 0 - сторона, 1 - течение, 2 - число своих цветов, 3..7 - цвета 0xRRGGBB (целое число в float - точно:
 * 24 бита помещаются в мантиссу float, шейдер читает их в highp и раскладывает побитово).
 *
 * У старых проектов x пустой: сторона «Внутри», течение «Волной», своих цветов нет - эффект выглядит как в 0.6.4.
 * Формулы [mixCustom], [sequenceT], [insideWeight], [outsideWeight] повторяют шейдер (kFragFx, uMode 27) - для тестов.
 */
object ContourStyle {
    const val SIDE_INSIDE = 0; const val SIDE_OUTSIDE = 1; const val SIDE_BOTH = 2
    val SIDES = listOf("Внутри", "Снаружи", "Оба")
    const val FLOW_WAVE = 0; const val FLOW_SEQUENCE = 1
    val FLOWS = listOf("Волной", "По очереди")
    const val MIN_COLORS = 2; const val MAX_COLORS = 5
    /** Индекс палитры «Свои цвета» в [EffectMath.PALETTES]. */
    const val PALETTE_CUSTOM = 5
    /** Свои цвета при первом выборе палитры: коралловый, жёлтый, бирюзовый. */
    val DEFAULT_COLORS = listOf(0xFF5252, 0xFFD740, 0x18FFFF)

    const val X_SIDE = 0; const val X_FLOW = 1; const val X_COUNT = 2; const val X_COLORS = 3

    fun applies(e: Effect): Boolean = e.type == EffectMath.CONTOUR_GRADIENT

    fun side(e: Effect): Int = e.x.getOrElse(X_SIDE) { 0f }.let { if (it.isFinite()) kotlin.math.round(it).toInt().coerceIn(0, 2) else 0 }
    fun flow(e: Effect): Int = e.x.getOrElse(X_FLOW) { 0f }.let { if (it.isFinite()) kotlin.math.round(it).toInt().coerceIn(0, 1) else 0 }
    fun custom(e: Effect): Boolean = kotlin.math.round(e.p.getOrElse(4) { 0f }).toInt() == PALETTE_CUSTOM

    /** Свои цвета эффекта (0xRRGGBB), 0..5 штук. */
    fun colors(e: Effect): List<Int> {
        val n = e.x.getOrElse(X_COUNT) { 0f }.let { if (it.isFinite()) kotlin.math.round(it).toInt().coerceIn(0, MAX_COLORS) else 0 }
        return List(n) { i -> unpack(e.x.getOrElse(X_COLORS + i) { 0f }) }
    }

    /** Цвета, которые видит пользователь у палитры «Свои цвета»: свои или (ещё не заданы) цвета по умолчанию. */
    fun shownColors(e: Effect): List<Int> = colors(e).takeIf { it.size >= MIN_COLORS } ?: DEFAULT_COLORS

    fun pack(rgb: Int): Float = (rgb and 0xFFFFFF).toFloat()
    fun unpack(v: Float): Int = if (!v.isFinite()) 0 else kotlin.math.round(v).toInt().coerceIn(0, 0xFFFFFF)

    /** Расширение эффекта: сторона, течение, цвета (обрезаются до [MAX_COLORS]). */
    fun extras(side: Int, flow: Int, colors: List<Int>): List<Float> {
        val c = colors.take(MAX_COLORS)
        return List(EffectMath.EXTRA) { i ->
            when (i) {
                X_SIDE -> side.coerceIn(0, 2).toFloat()
                X_FLOW -> flow.coerceIn(0, 1).toFloat()
                X_COUNT -> c.size.toFloat()
                else -> c.getOrNull(i - X_COLORS)?.let { pack(it) } ?: 0f
            }
        }
    }

    fun withSide(e: Effect, side: Int): Effect = if (!applies(e)) e else e.copy(x = extras(side, flow(e), colors(e)))
    fun withFlow(e: Effect, flow: Int): Effect = if (!applies(e)) e else e.copy(x = extras(side(e), flow, colors(e)))
    fun withColors(e: Effect, colors: List<Int>): Effect = if (!applies(e)) e else e.copy(x = extras(side(e), flow(e), colors))

    /** Палитра «Свои цвета»: если цветов ещё нет - ставятся [DEFAULT_COLORS], чтобы эффект сразу был виден. */
    fun ensureColors(e: Effect): Effect = if (!applies(e) || colors(e).size >= MIN_COLORS) e else withColors(e, DEFAULT_COLORS)

    /** Цвет [i] заменён на [rgb]; цвета ещё не заданы - сначала цвета по умолчанию. */
    fun setColor(e: Effect, i: Int, rgb: Int): Effect {
        val c = shownColors(e).toMutableList()
        if (i !in c.indices) return e
        c[i] = rgb and 0xFFFFFF
        return withColors(e, c)
    }

    /** Ещё один цвет (не больше [MAX_COLORS]): копия последнего с другим оттенком - видно, что цвет добавился. */
    fun addColor(e: Effect): Effect {
        val c = shownColors(e)
        if (c.size >= MAX_COLORS) return e
        val last = c.last()
        val next = ((last and 0xFF) shl 16) or (last shr 8 and 0xFFFF)   // r <- b, g <- r, b <- g: заметно другой цвет
        return withColors(e, c + (if (next == last) 0xFFFFFF - last else next))
    }

    /** Убрать цвет [i] (не меньше [MIN_COLORS]). */
    fun removeColor(e: Effect, i: Int): Effect {
        val c = shownColors(e)
        if (c.size <= MIN_COLORS || i !in c.indices) return e
        return withColors(e, c.filterIndexed { k, _ -> k != i })
    }

    /** Чтение из project.json: только у «Контурного градиента», числа в пределах (мусор и NaN - значения по умолчанию). */
    fun sanitize(type: Int, raw: List<Float>): List<Float> {
        if (type != EffectMath.CONTOUR_GRADIENT || raw.isEmpty()) return emptyList()
        val tmp = Effect(type, emptyList(), x = raw)
        val n = raw.getOrElse(X_COUNT) { 0f }.let { if (it.isFinite()) kotlin.math.round(it).toInt().coerceIn(0, MAX_COLORS) else 0 }
        return extras(side(tmp), flow(tmp), List(n) { i -> unpack(raw.getOrElse(X_COLORS + i) { 0f }) })
    }

    // ---- те же формулы, что в шейдере ----

    private fun ch(rgb: Int, shift: Int) = ((rgb shr shift) and 0xFF) / 255f

    /**
     * 0.7.7: доля каждого своего цвета, в которой он держится чистым (остаток доли - переход к следующему). Раньше переход
     * занимал всю долю, и чистым цвет был только в одной точке - рядом с ярким соседом (фиолетовый и зелёный, жёлтый и
     * синий) он почти не читался. То же число - FX_HOLD в шейдере.
     */
    const val HOLD = 0.6f

    /**
     * Свои цвета по кругу (конец переходит в начало без шва): [t] 0..1 вдоль контура, цвета делят круг поровну; в своей
     * доле цвет держится чистым первые [HOLD], затем плавно (smoothstep, OKLCh) переходит в следующий. Возвращает r, g, b (0..1).
     */
    fun mixCustom(colors: List<Int>, t: Float): FloatArray {
        if (colors.isEmpty()) return floatArrayOf(0f, 0f, 0f)
        val n = colors.size
        val f = (t - kotlin.math.floor(t)) * n
        val i = kotlin.math.floor(f).toInt().coerceIn(0, n - 1)
        val a = f - i
        val c0 = rgbOf(colors[i])
        if (a <= HOLD) return c0
        val u = ((a - HOLD) / (1f - HOLD)).coerceIn(0f, 1f)
        val w = u * u * (3f - 2f * u)
        val c1 = rgbOf(colors[(i + 1) % n])
        if (w >= 1f) return c1
        return Ok.mixHue(c0, c1, w)
    }

    /** Доля, на которой цвет [i] из [n] своих цветов чистый: [начало, конец) по [t] (для тестов и подсказок). */
    fun pureRange(i: Int, n: Int): ClosedFloatingPointRange<Float> = (i.toFloat() / n)..((i + HOLD) / n)

    /** 0.7.6: смешение цвета рисунка [c0] с цветом палитры [c1] у края (OKLab: без тёмного кольца на стыке), как okMix шейдера. */
    fun mixEdge(c0: FloatArray, c1: FloatArray, w: Float): FloatArray = when {
        w <= 0f -> c0.copyOf()
        w >= 1f -> c1.copyOf()
        else -> Ok.rgb(Ok.lerp(Ok.lab(c0), Ok.lab(c1), w))
    }

    fun rgbOf(rgb: Int): FloatArray = floatArrayOf(ch(rgb, 16), ch(rgb, 8), ch(rgb, 0))

    /**
     * 0.7.6: OKLab / OKLCh (Björn Ottosson) - те же числа, что okLab / okRgb / okMixHue в шейдере эффектов. Переход
     * между своими цветами идёт по оттенку (кратчайшая дуга), яркость и насыщенность - линейно: красный -> зелёный через
     * оранжевый и жёлтый, а не через грязно-оливковый; фиолетовый -> зелёный через синий и бирюзовый, без серого.
     */
    object Ok {
        private fun lin(c: Float) = c.coerceAtLeast(0f).toDouble().pow(2.2).toFloat()
        private fun srgb(c: Float) = c.coerceIn(0f, 1f).toDouble().pow(1.0 / 2.2).toFloat()
        private fun cbrt(v: Float) = Math.cbrt(v.toDouble()).toFloat()

        fun lab(rgb: FloatArray): FloatArray {
            val r = lin(rgb[0]); val g = lin(rgb[1]); val b = lin(rgb[2])
            val l = cbrt(0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b)
            val m = cbrt(0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b)
            val s = cbrt(0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b)
            return floatArrayOf(
                0.2104542553f * l + 0.7936177850f * m - 0.0040720468f * s,
                1.9779984951f * l - 2.4285922050f * m + 0.4505937099f * s,
                0.0259040371f * l + 0.7827717662f * m - 0.8086757660f * s)
        }

        private fun linRgb(L: Float, a: Float, b: Float): FloatArray {
            val l0 = L + 0.3963377774f * a + 0.2158037573f * b
            val m0 = L - 0.1055613458f * a - 0.0638541728f * b
            val s0 = L - 0.0894841775f * a - 1.2914855480f * b
            val l = l0 * l0 * l0; val m = m0 * m0 * m0; val s = s0 * s0 * s0
            return floatArrayOf(
                4.0767416621f * l - 3.3077115913f * m + 0.2309699292f * s,
                -1.2684380046f * l + 2.6097574011f * m - 0.3413193965f * s,
                -0.0041960863f * l - 0.7034186147f * m + 1.7076147010f * s)
        }

        /**
         * OKLab -> sRGB; цвет вне охвата экрана смещается к серому той же яркости (L³) ровно до края охвата: насыщенность
         * уменьшается, яркость и оттенок остаются (обрезка каналов темнила). Без итераций и непрерывно - как okRgb шейдера.
         */
        fun rgb(lab: FloatArray): FloatArray {
            val L = lab[0].coerceIn(0f, 1f)
            val c = linRgb(L, lab[1], lab[2])
            val g = L * L * L
            var s = 1f
            for (k in 0..2) {
                if (c[k] > 1f) s = minOf(s, (1f - g) / maxOf(c[k] - g, 1e-6f))
                else if (c[k] < 0f) s = minOf(s, g / maxOf(g - c[k], 1e-6f))
            }
            return FloatArray(3) { srgb(g + (c[it] - g) * s) }
        }

        fun lerp(a: FloatArray, b: FloatArray, w: Float) = FloatArray(3) { a[it] + (b[it] - a[it]) * w }

        fun mixHue(c0: FloatArray, c1: FloatArray, w: Float): FloatArray {
            val a = lab(c0); val b = lab(c1)
            val ca = kotlin.math.hypot(a[1], a[2]); val cb = kotlin.math.hypot(b[1], b[2])
            if (ca < 0.02f && cb < 0.02f) return rgb(lerp(a, b, w))
            val ha = if (ca < 0.02f) kotlin.math.atan2(b[2], b[1]) else kotlin.math.atan2(a[2], a[1])
            val hb = if (cb < 0.02f) ha else kotlin.math.atan2(b[2], b[1])
            var dh = hb - ha
            val tau = (2 * Math.PI).toFloat()
            dh -= tau * kotlin.math.floor((dh + Math.PI.toFloat()) / tau)
            // 0.7.7: оттенок держится у концов и быстро проходит середину (как wh в шейдере)
            val wh = w * w * (3f - 2f * w)
            val h = ha + dh * wh
            val c = ca + (cb - ca) * w
            return rgb(floatArrayOf(a[0] + (b[0] - a[0]) * w, c * kotlin.math.cos(h), c * kotlin.math.sin(h)))
        }

        /** Относительная яркость (для тестов «не тускнеет»). */
        fun luma(rgb: FloatArray): Float = 0.2126f * lin(rgb[0]) + 0.7152f * lin(rgb[1]) + 0.0722f * lin(rgb[2])

        /** Насыщенность HSV: (max - min) / max. */
        fun saturation(rgb: FloatArray): Float { val mx = maxOf(rgb[0], rgb[1], rgb[2]); val mn = minOf(rgb[0], rgb[1], rgb[2]); return if (mx <= 0f) 0f else (mx - mn) / mx }
    }

    /**
     * Положение на палитре: «Волной» - угол вокруг центра x повторов + сдвиг + скорость x время (все цвета сразу бегут
     * по контуру); «По очереди» - без угла: весь контур одного цвета, цвета сменяют друг друга по сдвигу и времени.
     */
    fun paletteT(flow: Int, angleTurns: Float, repeats: Float, shift: Float, speed: Float, time: Float): Float =
        if (flow == FLOW_SEQUENCE) shift + speed * time else angleTurns * repeats.coerceIn(1f, 8f) + shift + speed * time

    /** Внутренняя полоса: 1 у края рисунка, 0 глубже ширины ([blurredAlpha] - альфа, размытая на ширину). */
    fun insideWeight(alpha: Float, blurredAlpha: Float, fullFill: Boolean): Float =
        if (alpha <= 0.0001f) 0f else if (fullFill) 1f else ((1f - blurredAlpha) * 2f).coerceIn(0f, 1f)

    /** Внешняя полоса: 1 у края рисунка, 0 дальше ширины. Ложится ПОД рисунок (видна там, где рисунка нет). */
    fun outsideWeight(blurredAlpha: Float): Float = (blurredAlpha * 2f).coerceIn(0f, 1f)

    /** Итог пикселя (premultiplied r, g, b, a): внутренняя часть [inner] поверх внешней полосы [glow] (оба premultiplied). */
    fun under(inner: FloatArray, glow: FloatArray): FloatArray = FloatArray(4) { i -> inner[i] + glow[i] * (1f - inner[3]) }
}
