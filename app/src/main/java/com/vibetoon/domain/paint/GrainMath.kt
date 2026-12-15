package com.vibetoon.domain.paint

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Вид текстуры зерна кисти (значения совпадают с `grainKind` в C++). */
enum class GrainKind(val gl: Int, val title: String) {
    NONE(0, "Без зерна"),
    PENCIL(1, "Карандаш"),
    SCREENTONE(2, "Скринтон"),
    PAPER(3, "Бумага"),
    SCREENTONE_COARSE(4, "Скринтон крупный"),
    HLINES(5, "Горизонтальные линии"),
    VLINES(6, "Вертикальные линии"),
    /** 0.8.17: перекрёстная штриховка - диагонали в обе стороны (кисть «Перекрёстная штриховка»). */
    CROSSHATCH(7, "Перекрёстная штриховка"),
    /** 0.8.18: волокна - тонкие продольные полосы (сухой маркер, гуашь): вдоль штриха при повороте по траектории. */
    STREAKS(8, "Волокна"),
    /** 0.8.18: мел/пастель - зерно бумаги с белыми крапинками по всему мазку. */
    CHALK(9, "Мел")
}

/**
 * 0.8.18: режим зерна для GPU (`uGrainMode` в шейдере штампа). Сверх [GrainMode.gl]:
 * - [GL_FIXED] (3) - зерно на холсте без поворота. Для CANVAS у кисти со случайным поворотом штампа: раньше UV холста
 *   поворачивались на угол каждого штампа вокруг начала координат, и соседние штампы брали зерно из разных мест -
 *   у быстрого штриха крупные дыры кусками, у медленного «каша» из наложений;
 * - [GL_ALONG] (4) - зерно в осях штампа, повёрнутого по траектории, и каждый пиксель берёт его только у ближайших
 *   штампов (полоса шириной [slab] радиуса поперёк движения): линии штриховки и волокна идут ровно вдоль штриха,
 *   соседние штампы не накладывают сдвинутые копии (муар). Для MOVING-зерна линий/волокон с поворотом по траектории.
 * Вертикальная штриховка (линии поперёк движения) с поворотом по траектории - на холсте без поворота: ровные
 * читаемые штрихи при любой скорости пера.
 */
object GrainGl {
    const val GL_FIXED = 3
    const val GL_ALONG = 4
    /**
     * 0.8.19: текстура зерна в координатах штриха: X - длина пути от начала штриха, Y - поперёк (оси штампа,
     * повёрнутого по касательной). Соседние штампы берут одно и то же зерно - волокна сухого маркера и гуаши
     * непрерывно изгибаются вместе со штрихом, без полос-кусков и без маски полосы (край штриха гладкий).
     */
    const val GL_STROKE = 5
    /** 0.8.19: штриховка «═» - процедурные параллельные линии вдоль штриха (как грабли): изгибаются и поворачиваются за пером. */
    const val GL_HATCH_ALONG = 6
    /** 0.8.19: штриховка «║» - процедурные штрихи поперёк пути через равный шаг по длине пути, каждый рисует один штамп. */
    const val GL_HATCH_ACROSS = 7
    /** 0.8.19: перекрёстная штриховка - диагонали ±45° в координатах штриха (сетка изгибается вместе со штрихом). */
    const val GL_HATCH_CROSS = 8

    /**
     * 0.8.20: сухой маркер - плоская прямоугольная лента вдоль штриха (кисть квадратной формы с волокнами по траектории):
     * мягкий край без лесенки, квадратные концы, мягкие размытые волокна. Рисуется связанными штампами, как штриховки.
     */
    const val GL_RIBBON = 9

    /** Период линий штриховки (px) при масштабе зерна 1 - как у текстуры линий (8 px). */
    const val HATCH_PERIOD = 8f

    /** Поля HUE/SAT штампа свободны (нет разброса цвета) - в них можно передать путь штриха и нажим. */
    fun auxFree(p: BrushParams): Boolean = p.ext.type == BrushType.OUTLINE ||
        (p.ext.jitterHue <= 0f && p.ext.jitterSaturation <= 0f && p.ext.jitterBrightness <= 0f)

    private fun grainOn(p: BrushParams) = p.grain != GrainKind.NONE && p.grainMode != GrainMode.NONE

    fun mode(p: BrushParams): Int {
        if (!grainOn(p)) return p.grainMode.gl
        val traj = p.rotation == DabRotation.TRAJECTORY
        val moving = p.grainMode == GrainMode.MOVING && traj
        val aux = auxFree(p)
        return when {
            p.grainMode == GrainMode.CANVAS && p.rotation == DabRotation.RANDOM -> GL_FIXED
            // 0.8.19: штриховки и волокна по пути штриха (нужны путь и нажим в штампе - без разброса цвета)
            moving && aux && p.grain == GrainKind.HLINES -> GL_HATCH_ALONG
            moving && aux && p.grain == GrainKind.VLINES -> GL_HATCH_ACROSS
            moving && aux && p.grain == GrainKind.CROSSHATCH -> GL_HATCH_CROSS
            moving && aux && p.grain == GrainKind.STREAKS && p.shape == BrushShape.SQUARE -> GL_RIBBON
            moving && aux && p.grain == GrainKind.STREAKS -> GL_STROKE
            // с разбросом цвета - как в 0.8.18
            moving && (p.grain == GrainKind.HLINES || p.grain == GrainKind.STREAKS) -> GL_ALONG
            moving && (p.grain == GrainKind.VLINES || p.grain == GrainKind.CROSSHATCH) -> GL_FIXED
            else -> p.grainMode.gl
        }
    }

    /** Процедурная штриховка (линии считает шейдер, а не текстура). */
    fun isHatch(p: BrushParams): Boolean = mode(p) in GL_HATCH_ALONG..GL_HATCH_CROSS

    /**
     * Штампы несут путь штриха и нажим ([DabStroker.ARC]/[DabStroker.PRESSURE]): штриховки, зерно по штриху, «Нажим → зерно».
     * 0.8.20: и «Обводка» (не ластик) - её капсулы связывают соседние штампы по пути.
     */
    fun usesAux(p: BrushParams): Boolean {
        if (p.ext.type == BrushType.OUTLINE && p.mode != StrokeMode.ERASE) return true
        if (!auxFree(p) || !grainOn(p)) return false
        val m = mode(p)
        return m in GL_STROKE..GL_RIBBON || p.ext.pressureGrain > 0f
    }

    /**
     * 0.8.20: кисть рисуется связанными кусками между соседними штампами штриха (brushext::linkMode): штриховки и сухой
     * маркер - лентой, «Обводка» - капсулами. Нужен путь в штампах ([usesAux]).
     */
    fun linked(p: BrushParams): Boolean = usesAux(p) &&
        ((p.ext.type == BrushType.OUTLINE && p.mode != StrokeMode.ERASE) || mode(p) in GL_HATCH_ALONG..GL_RIBBON)

    /**
     * Полуширина полосы ближайших штампов в долях радиуса (0 - без полосы): 0.85 шага кисти - соседние полосы
     * перекрываются на 70 % (без щелей и светлых швов на изгибах), но пиксель почти всегда берёт зерно одного штампа: тонкие
     * волокна не «заливаются» максимумом из чуть повёрнутых копий.
     */
    fun slab(p: BrushParams): Float =
        if (mode(p) != GL_ALONG) 0f else (1.7f * BrushMath.effectiveSpacing(p.spacing, p.size / 2f)).coerceIn(0.08f, 2f)
}

/**
 * Привязка зерна: MOVING - зерно едет вместе со штампом; CANVAS - зерно неподвижно в координатах холста (слоя):
 * `grainUV = worldPos / (grainTextureSize * grainScale)`. Для карандаша и скринтона нужен CANVAS, иначе при тонкой
 * линии текстура «мылится» и растягивается вместе со штампом.
 */
enum class GrainMode(val gl: Int) { NONE(0), MOVING(1), CANVAS(2) }

/**
 * Процедурные текстуры зерна: [SIZE] x [SIZE], один байт на пиксель (0 - краска не ложится, 255 - ложится полностью),
 * бесшовные (периодические), чтобы работал GL_REPEAT. Генерируются один раз и передаются в GL как R8.
 */
object GrainMath {
    const val SIZE = 256
    private val cache = java.util.concurrent.ConcurrentHashMap<GrainKind, ByteArray>()   // 0.8.18: превью кистей и холст - из разных потоков

    @Synchronized
    fun texture(kind: GrainKind): ByteArray? = if (kind == GrainKind.NONE) null else cache.getOrPut(kind) { generate(kind) }

    private fun hash(x: Int, y: Int, seed: Int): Float {
        var h = x * 374761393 + y * 668265263 + seed * 1274126177
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFFFF) / 16777215f
    }

    /** Периодический value-noise: решётка [cells] x [cells] с замыканием, сглаженная интерполяция. */
    private fun noise(u: Float, v: Float, cells: Int, seed: Int): Float {
        val x = u * cells; val y = v * cells
        val x0 = floor(x).toInt(); val y0 = floor(y).toInt()
        val fx = x - x0; val fy = y - y0
        val sx = fx * fx * (3f - 2f * fx); val sy = fy * fy * (3f - 2f * fy)
        fun h(i: Int, j: Int) = hash(Math.floorMod(i, cells), Math.floorMod(j, cells), seed)
        val a = h(x0, y0) + (h(x0 + 1, y0) - h(x0, y0)) * sx
        val b = h(x0, y0 + 1) + (h(x0 + 1, y0 + 1) - h(x0, y0 + 1)) * sx
        return a + (b - a) * sy
    }

    /** 0.8.18: value-noise с разным числом ячеек по X и Y (вытянутые волокна), тоже бесшовный. */
    private fun noise2(u: Float, v: Float, cx: Int, cy: Int, seed: Int): Float {
        val x = u * cx; val y = v * cy
        val x0 = floor(x).toInt(); val y0 = floor(y).toInt()
        val fx = x - x0; val fy = y - y0
        val sx = fx * fx * (3f - 2f * fx); val sy = fy * fy * (3f - 2f * fy)
        fun h(i: Int, j: Int) = hash(Math.floorMod(i, cx), Math.floorMod(j, cy), seed)
        val a = h(x0, y0) + (h(x0 + 1, y0) - h(x0, y0)) * sx
        val b = h(x0, y0 + 1) + (h(x0 + 1, y0 + 1) - h(x0, y0 + 1)) * sx
        return a + (b - a) * sy
    }

    private fun fbm(u: Float, v: Float, seed: Int) = noise(u, v, 16, seed) * 0.5f + noise(u, v, 32, seed + 1) * 0.3f + noise(u, v, 64, seed + 2) * 0.2f

    private fun smooth(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

    fun generate(kind: GrainKind, size: Int = SIZE): ByteArray {
        val out = ByteArray(size * size)
        for (y in 0 until size) for (x in 0 until size) {
            val u = x.toFloat() / size; val v = y.toFloat() / size
            val value = when (kind) {
                GrainKind.NONE -> 1f
                // карандаш: зерно бумаги (3 октавы) с резким порогом и мелкой крапинкой
                GrainKind.PENCIL -> {
                    val g = fbm(u, v, 11)
                    val speck = hash(x, y, 5) * 0.25f
                    (0.18f + 0.82f * smooth(0.32f, 0.68f, g + speck - 0.12f)).coerceIn(0f, 1f)
                }
                // бумага: слабая крупная фактура, краска всегда ложится
                GrainKind.PAPER -> 0.72f + 0.28f * fbm(u, v, 23)
                // крупный скринтон: период 64 px, точки около 40% площади (комиксы, манга)
                GrainKind.SCREENTONE_COARSE -> {
                    val s = (x + y) / 64f; val t = (x - y) / 64f
                    val ds = s - Math.round(s); val dt = t - Math.round(t)
                    val dist = 45.255f * sqrt(ds * ds + dt * dt)
                    (COARSE_DOT_RADIUS + 0.5f - dist).coerceIn(0f, 1f)
                }
                // штриховка: линии толщиной 3 px через 8 px (горизонтальные / вертикальные)
                GrainKind.HLINES -> (1.5f + 0.5f - kotlin.math.abs((y % 8) - 3.5f)).coerceIn(0f, 1f)
                GrainKind.VLINES -> (1.5f + 0.5f - kotlin.math.abs((x % 8) - 3.5f)).coerceIn(0f, 1f)
                // 0.8.17: перекрёстная штриховка - диагонали под 45 и -45 градусов, линия 2 px через 8 px (бесшовно: 256 / 8)
                GrainKind.CROSSHATCH -> maxOf(
                    (1f + 0.5f - kotlin.math.abs(((x + y) % 8) - 3.5f)).coerceIn(0f, 1f),
                    (1f + 0.5f - kotlin.math.abs(((x - y + size * 8) % 8) - 3.5f)).coerceIn(0f, 1f))
                // 0.8.18: волокна - полосы вдоль X (ширина 1-3 px, разная плотность), почти не меняются вдоль полосы
                GrainKind.STREAKS -> {
                    val fine = noise2(u, v, 3, 128, 31)
                    val coarse = noise2(u, v, 2, 24, 37)
                    // плотная основа 0.5..1, светлые волокна и редкие сухие просветы там, где оба шума низкие
                    (0.5f + 0.5f * smooth(0.1f, 0.62f, fine) - 0.35f * (1f - smooth(0.08f, 0.36f, fine * 0.7f + coarse * 0.5f))).coerceIn(0f, 1f)
                }
                // 0.8.18: мел - крупная фактура бумаги и частые белые крапинки (пастель на шершавой бумаге)
                GrainKind.CHALK -> {
                    val g = fbm(u, v, 53)
                    val speck = noise(u, v, 128, 59)
                    (smooth(0.28f, 0.6f, g) * 0.25f + 0.75f) * smooth(0.1f, 0.3f, speck)
                }
                // скринтон: решётка точек под 45 градусов с периодом 32 px по осям (векторы решётки (16,16) и (16,-16))
                GrainKind.SCREENTONE -> {
                    val s = (x + y) / 32f; val t = (x - y) / 32f
                    val ds = s - Math.round(s); val dt = t - Math.round(t)
                    val dist = 22.627f * sqrt(ds * ds + dt * dt)
                    (DOT_RADIUS + 0.5f - dist).coerceIn(0f, 1f)
                }
            }
            out[y * size + x] = (value * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
        }
        return out
    }

    /** Радиус точки скринтона (px): покрытие около 30% площади. */
    const val DOT_RADIUS = 7f
    const val COARSE_DOT_RADIUS = 16f

    /** Доля пикселей с покрытием выше половины - для проверок и отображения. */
    fun coverage(tex: ByteArray): Float = tex.count { (it.toInt() and 0xFF) > 127 }.toFloat() / tex.size

    fun min(tex: ByteArray) = tex.minOf { it.toInt() and 0xFF }
    fun max(tex: ByteArray) = tex.maxOf { it.toInt() and 0xFF }
}
