package com.vibetoon.domain.anim

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Узел кривой плавности: время [x] (доля сегмента 0..1), значение [y] (доля пути; может выходить за 0..1) и два
 * вектора усиков относительно узла: входящий ([inX] <= 0) и исходящий ([outX] >= 0).
 */
data class CurveNode(val x: Float, val y: Float, val inX: Float, val inY: Float, val outX: Float, val outY: Float)

/**
 * Многоузловая кривая плавности: кубические сегменты Безье между соседними узлами, проходящие через все узлы.
 * Первый узел всегда (0, 0), последний (1, 1). Хранится в [Keyframe.curve] списком чисел:
 * `[n, x, y, inX, inY, outX, outY, ...]` (6 чисел на узел); старый формат из 4 чисел (x1, y1, x2, y2) читается как
 * два узла с усиками.
 *
 * 0.3.4: процедурная (физическая) кривая [proc] - отскок, упругость, пружина, колебания между двумя ключами - хранится
 * пятью числами `[-1, вид, амплитуда, частота, затухание]` и считается формулой ([CurveProc.eval]); [nodes] у неё -
 * приближение узлами (для превью и перехода в режим «Безье»), считается лениво.
 */
class Curve(nodes: List<CurveNode>?, val proc: CurveProc?, val loop: CurveLoop? = null) {
    constructor(nodes: List<CurveNode>) : this(nodes, null)
    constructor(proc: CurveProc) : this(null, proc)

    private val given = nodes
    /** Узлы одного цикла (у зацикленной кривой узлы правят форму цикла, а не весь отрезок). */
    val nodes: List<CurveNode> by lazy { given ?: fromFunction(BAKE_SAMPLES) { proc!!.eval(it) }.nodes }

    /** 0.3.7: та же форма без цикла (её правят узлы и вкладка «Физика»). */
    fun base(): Curve = if (loop == null) this else Curve(given, proc)

    /** 0.3.7: та же форма с циклом [l] (null или 1 цикл - без цикла). */
    fun looped(l: CurveLoop?): Curve = Curve(given, proc, l?.takeIf { it.cycles > 1 }?.clamped())

    /**
     * Значение на доле времени [t] 0..1 всего отрезка между ключами. У зацикленной кривой ([loop]) форма [evalBase]
     * повторяется [CurveLoop.cycles] раз ([CurveLoop.map]).
     */
    fun eval(t: Float): Float {
        val l = loop ?: return evalBase(t)
        return l.map(t, ::evalBase)
    }

    /** Значение формы одного цикла на доле [t] (без цикла). */
    /**
     * 0.7.5: то же, что [eval], по таблице значений одного цикла ([LUT_SIZE] + 1 точек, линейная интерполяция между ними).
     * Таблица строится один раз на кривую (кривые ключей общие через [CurveCache]), дальше вычисление кадра - O(1) без
     * поиска узла и 40 шагов деления Безье: воспроизведение, скраббинг и экспорт MP4/GIF не пересчитывают кривую.
     * Погрешность - тысячные доли процента пути (меньше пикселя на любом холсте).
     */
    fun evalFast(t: Float): Float {
        val l = loop ?: return lutBase(t)
        return l.map(t, ::lutBase)
    }

    @Volatile private var lut: FloatArray? = null

    /** Таблица построена (для тестов кэша). */
    val hasTable: Boolean get() = lut != null

    fun lutBase(t: Float): Float {
        // физика считается формулой за O(1) - таблица нужна только узлам Безье (поиск узла + деление отрезка)
        if (t <= 0f || t >= 1f || !t.isFinite() || proc != null) return evalBase(t)
        val tab = lut ?: FloatArray(LUT_SIZE + 1) { evalBase(it / LUT_SIZE.toFloat()) }.also { lut = it }
        val x = t * LUT_SIZE
        val i = x.toInt().coerceAtMost(LUT_SIZE - 1)
        val f = x - i
        return tab[i] + (tab[i + 1] - tab[i]) * f
    }

    fun evalBase(t: Float): Float {
        proc?.let { return if (t <= 0f) 0f else if (t >= 1f) 1f else it.eval(t) }
        if (t <= 0f) return nodes.first().y
        if (t >= 1f) return nodes.last().y
        var i = 0
        while (i < nodes.size - 2 && nodes[i + 1].x <= t) i++
        val a = nodes[i]; val b = nodes[i + 1]
        val span = (b.x - a.x).coerceAtLeast(1e-5f)
        // усики не могут выйти за сегмент по времени: x(s) остаётся монотонной
        val p1x = a.x + a.outX.coerceIn(0f, span); val p1y = a.y + a.outY
        val p2x = b.x + b.inX.coerceIn(-span, 0f); val p2y = b.y + b.inY
        return bezierY(a.x, p1x, p2x, b.x, a.y, p1y, p2y, b.y, t)
    }

    fun toList(): List<Float> {
        val body = proc?.toList() ?: buildList {
            add(nodes.size.toFloat())
            for (n in nodes) { add(n.x); add(n.y); add(n.inX); add(n.inY); add(n.outX); add(n.outY) }
        }
        return loop?.let { it.prefix() + body } ?: body
    }

    fun withNode(i: Int, n: CurveNode) = Curve(nodes.toMutableList().also { it[i] = n }, null, loop)

    /** Добавляет узел на кривой в момент [x] (усики по касательной, чтобы форма не изменилась). */
    fun insertAt(x: Float): Curve {
        // 0.4.9: не больше MAX_NODES - иначе parse отбросит кривую при открытии .tsproj / в «Мои кривые» (раньше узлы
        // можно было сблизить перетаскиванием и добавлять дальше; лишняя кривая молча сбрасывалась на линейную)
        if (nodes.size >= MAX_NODES) return this
        val t = x.coerceIn(0.02f, 0.98f)
        var i = 0
        while (i < nodes.size - 2 && nodes[i + 1].x <= t) i++
        val a = nodes[i]; val b = nodes[i + 1]
        if (t - a.x < 0.02f || b.x - t < 0.02f) return this
        val y = evalBase(t)
        val d = 0.001f
        val slope = (evalBase((t + d).coerceAtMost(1f)) - evalBase((t - d).coerceAtLeast(0f))) / (2f * d)
        val h = minOf(t - a.x, b.x - t) / 3f
        val n = CurveNode(t, y, -h, -slope * h, h, slope * h)
        return Curve(nodes.toMutableList().also { it.add(i + 1, n) }, null, loop)
    }

    fun without(i: Int): Curve = if (i <= 0 || i >= nodes.size - 1) this else Curve(nodes.filterIndexed { k, _ -> k != i }, null, loop)

    /** Узлы-приближение без формулы: так процедурная кривая переходит в ручную правку. */
    fun baked(): Curve = if (proc == null) this else Curve(nodes, null, loop)

    /** Наименьшее и наибольшее значение кривой и усиков (для масштаба графика и подписи перелёта). */
    fun extent(samples: Int = 96): Pair<Float, Float> {
        var lo = 0f; var hi = 1f
        for (i in 0..samples) { val v = eval(i / samples.toFloat()); if (v.isFinite()) { lo = minOf(lo, v); hi = maxOf(hi, v) } }
        if (proc == null) for (n in nodes) {
            lo = minOf(lo, n.y + n.inY, n.y + n.outY); hi = maxOf(hi, n.y + n.inY, n.y + n.outY)
        }
        return lo to hi
    }

    companion object {
        /** Узлов в приближении процедурной кривой. */
        const val BAKE_SAMPLES = 48
        /** 0.7.5: точек таблицы [evalFast] на цикл (4 КБ на уникальную кривую). */
        const val LUT_SIZE = 1024
        /** 0.4.9: предел узлов ручной кривой - один для редактора (insertAt) и чтения (parse). */
        const val MAX_NODES = 64
        val LINEAR = Curve(listOf(CurveNode(0f, 0f, 0f, 0f, 1f / 3f, 1f / 3f), CurveNode(1f, 1f, -1f / 3f, -1f / 3f, 0f, 0f)))

        /** Читает кривую из списка чисел (новый или старый формат); null, если список неверный. */
        fun parse(list: List<Float>?): Curve? {
            if (list == null || list.any { !it.isFinite() }) return null
            // 0.3.7: зацикленная кривая - `[-2, режим, циклов, ...форма]` (форма - любой формат ниже, кроме цикла)
            // 0.7.5: `[-3, режим, циклов, фаза, баланс, флаги, ...форма]` - цикл со сдвигом фазы, балансом, обратным ходом
            val pre = CurveLoop.prefixSize(list)
            if (pre > 0) {
                val l = CurveLoop.parsePrefix(list) ?: return null
                val body = list.subList(pre, list.size)
                if (CurveLoop.prefixSize(body) > 0) return null
                return parse(body)?.looped(l)
            }
            if (list.size == CurveProc.SIZE) return CurveProc.parse(list)?.let { Curve(it) }
            if (list.size == 4) {
                val (x1, y1, x2, y2) = list
                return Curve(listOf(
                    CurveNode(0f, 0f, 0f, 0f, x1.coerceIn(0f, 1f), y1),
                    CurveNode(1f, 1f, x2.coerceIn(0f, 1f) - 1f, y2 - 1f, 0f, 0f)
                ))
            }
            val n = list.firstOrNull()?.toInt() ?: return null
            if (n < 2 || n > MAX_NODES || list.size != 1 + n * 6) return null
            val nodes = List(n) { i ->
                val o = 1 + i * 6
                CurveNode(list[o].coerceIn(0f, 1f), list[o + 1], list[o + 2].coerceAtMost(0f), list[o + 3], list[o + 4].coerceAtLeast(0f), list[o + 5])
            }
            val sorted = nodes.sortedBy { it.x }
            return Curve(sorted.toMutableList().also {
                it[0] = it[0].copy(x = 0f, y = 0f)
                it[it.size - 1] = it[it.size - 1].copy(x = 1f, y = 1f)
            })
        }

        /** Кривая по типу плавности (старые пресеты). */
        fun of(e: EasingType): Curve = parse(listOf(e.x1, e.y1, e.x2, e.y2)) ?: LINEAR

        /** Кривая по функции f(t) на [0,1]: узлы по выборке, усики - по Catmull-Rom (плавно через все узлы). */
        fun fromFunction(samples: Int, f: (Float) -> Float): Curve {
            val xs = FloatArray(samples + 1) { it / samples.toFloat() }
            val ys = FloatArray(samples + 1) { f(xs[it]) }
            ys[0] = 0f; ys[samples] = 1f
            val nodes = ArrayList<CurveNode>()
            for (i in 0..samples) {
                val pi = (i - 1).coerceAtLeast(0); val ni = (i + 1).coerceAtMost(samples)
                val slope = (ys[ni] - ys[pi]) / (xs[ni] - xs[pi]).coerceAtLeast(1e-5f)
                val hIn = if (i == 0) 0f else (xs[i] - xs[i - 1]) / 3f
                val hOut = if (i == samples) 0f else (xs[i + 1] - xs[i]) / 3f
                nodes += CurveNode(xs[i], ys[i], -hIn, -slope * hIn, hOut, slope * hOut)
            }
            return Curve(nodes)
        }

        /** Кубическая кривая из двух усиков (как cubic-bezier в CSS): x усиков - внутри сегмента, y может выходить за 0..1. */
        fun bezier(x1: Float, y1: Float, x2: Float, y2: Float): Curve = parse(listOf(x1, y1, x2, y2)) ?: LINEAR

        /**
         * 0.3.4: пресеты по группам (как в Alight Motion): базовые, плавность (синус, квадрат, куб, экспонента), перелёт
         * (усики за пределами 0..1 по Y) и физика (процедурные кривые с настройкой). Названия - ключи словаря (RU/EN).
         */
        val PRESET_GROUPS: List<Pair<String, List<Pair<String, () -> Curve>>>> = listOf(
            "Базовые" to listOf(
                "Линейно" to { LINEAR },
                "Плавное начало" to { of(EasingType.EASE_IN) },
                "Плавный конец" to { of(EasingType.EASE_OUT) },
                "Плавно и там и там" to { of(EasingType.EASE_IN_OUT) }
            ),
            "Плавность" to listOf(
                "Синус: разгон" to { bezier(0.12f, 0f, 0.39f, 0f) },
                "Синус: торможение" to { bezier(0.61f, 1f, 0.88f, 1f) },
                "Синус: S-кривая" to { bezier(0.37f, 0f, 0.63f, 1f) },
                "Квадрат: разгон" to { bezier(0.11f, 0f, 0.5f, 0f) },
                "Квадрат: торможение" to { bezier(0.5f, 1f, 0.89f, 1f) },
                "Квадрат: S-кривая" to { bezier(0.45f, 0f, 0.55f, 1f) },
                "Куб: разгон" to { bezier(0.32f, 0f, 0.67f, 0f) },
                "Куб: торможение" to { bezier(0.33f, 1f, 0.68f, 1f) },
                "Куб: S-кривая" to { bezier(0.65f, 0f, 0.35f, 1f) },
                "Экспонента: разгон" to { bezier(0.7f, 0f, 0.84f, 0f) },
                "Экспонента: торможение" to { bezier(0.16f, 1f, 0.3f, 1f) },
                "Экспонента: S-кривая" to { bezier(0.87f, 0f, 0.13f, 1f) }
            ),
            "Перелёт" to listOf(
                "Замах в начале" to { bezier(0.36f, 0f, 0.66f, -0.56f) },
                "Перелёт в конце" to { bezier(0.34f, 1.56f, 0.64f, 1f) },
                "Замах и перелёт" to { bezier(0.68f, -0.6f, 0.32f, 1.6f) },
                "Back (перелёт)" to { fromFunction(12) { backOut(it) } }
            ),
            // 0.7.5: циклы как CYCLIC в Alight Motion - симметричная волна, асимметричная (быстрый спад), пила, пульс, шаги
            "Циклы" to listOf(
                "Волна" to { of(EasingType.EASE_IN_OUT).looped(CurveLoop(CurveLoop.Mode.PING_PONG, 5)) },
                "Асимметричная волна" to { of(EasingType.EASE_IN_OUT).looped(CurveLoop(CurveLoop.Mode.PING_PONG, 5, skew = 0.85f)) },
                "Пила" to { LINEAR.looped(CurveLoop(CurveLoop.Mode.REPEAT, 4)) },
                "Пульс" to { of(EasingType.EASE_OUT).looped(CurveLoop(CurveLoop.Mode.PING_PONG, 7, skew = 0.25f)) },
                "Шаги" to { of(EasingType.EASE_IN_OUT).looped(CurveLoop(CurveLoop.Mode.OFFSET, 4)) }
            ),
            "Физика" to CurveProc.Kind.values().map { k -> CurveProc.TITLES.getValue(k) to { Curve(CurveProc.defaults(k)) } }
        )

        /** Все пресеты одним списком (прежний API). */
        val PRESETS: List<Pair<String, () -> Curve>> = PRESET_GROUPS.flatMap { it.second }

        private fun backOut(x: Float): Float {
            val c1 = 1.70158f; val c3 = c1 + 1f
            return 1f + c3 * (x - 1f).pow(3) + c1 * (x - 1f).pow(2)
        }

        private fun at(a: Float, b: Float, c: Float, d: Float, s: Float): Float {
            val u = 1f - s
            return u * u * u * a + 3f * u * u * s * b + 3f * u * s * s * c + s * s * s * d
        }

        private fun bezierY(x0: Float, x1: Float, x2: Float, x3: Float, y0: Float, y1: Float, y2: Float, y3: Float, t: Float): Float {
            var lo = 0f; var hi = 1f
            var s = ((t - x0) / (x3 - x0).coerceAtLeast(1e-5f)).coerceIn(0f, 1f)
            for (i in 0 until 40) {
                val x = at(x0, x1, x2, x3, s)
                if (abs(x - t) < 1e-6f) break
                if (x < t) lo = s else hi = s
                s = (lo + hi) / 2f
            }
            return at(y0, y1, y2, y3, s)
        }
    }
}

/**
 * 0.3.4: процедурная (физическая) кривая между двумя ключами - как вкладки Bounce / Elastic / Spring в Alight Motion:
 * аниматор ставит только два ключа, а отскок, перелёт с колебаниями или дрожание считаются формулой. Начало (0, 0) и
 * конец (1, 1) точные при любых параметрах, значение ограничено [-1, 2] (как у ручной кривой).
 *
 *  - [Kind.BOUNCE] «Отскок»: доходит до цели и отскакивает назад (как мяч от пола) - [amplitude] высота первого отскока
 *    (доля пути), [frequency] число отскоков (1..10), [damping] насколько каждый следующий ниже;
 *  - [Kind.ELASTIC] «Упругость»: резкий старт, перелёт цели и затухающие колебания вокруг неё;
 *  - [Kind.SPRING] «Пружина»: плавный старт с места (скорость 0), перелёт и колебания;
 *  - [Kind.OSCILLATE] «Колебания»: значение идёт к цели, дрожа вокруг прямой.
 *  Для упругости и пружины [amplitude] - сила перелёта (0 - без колебаний, 1 - естественно, 2 - преувеличенно),
 *  [frequency] - число колебаний, [damping] - затухание 0..1.
 */
data class CurveProc(val kind: Kind, val amplitude: Float, val frequency: Float, val damping: Float) {
    enum class Kind(val code: Int) { BOUNCE(1), ELASTIC(2), SPRING(3), OSCILLATE(4) }

    fun toList(): List<Float> = listOf(MARKER, kind.code.toFloat(), amplitude, frequency, damping)

    /** Параметры в допустимых пределах вида. */
    fun clamped(): CurveProc = copy(
        amplitude = amplitude.coerceIn(ampRange(kind).start, ampRange(kind).endInclusive),
        frequency = frequency.coerceIn(freqRange(kind).start, freqRange(kind).endInclusive),
        damping = damping.coerceIn(0f, 1f)
    )

    fun eval(t: Float): Float {
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        val p = clamped()
        val v = when (kind) {
            Kind.BOUNCE -> bounce(t, p.amplitude, p.frequency, p.damping)
            Kind.ELASTIC -> blend(t, p.amplitude, 1f - (1f - t).let { it * it * it }) { x -> 1f - decay(x, p.damping) * cos(omega(p.frequency) * x) }
            Kind.SPRING -> blend(t, p.amplitude, t * t * (3f - 2f * t)) { x ->
                val w = omega(p.frequency); val l = lambda(p.damping)
                1f - decay(x, p.damping) * (cos(w * x) + l / w * sin(w * x))
            }
            Kind.OSCILLATE -> t + p.amplitude * decay(t, p.damping) * sin(omega(p.frequency) * t) * (1f - t)
        }
        return if (v.isFinite()) v.coerceIn(-1f, 2f) else t
    }

    companion object {
        const val MARKER = -1f
        const val SIZE = 5
        val TITLES: Map<Kind, String> = mapOf(Kind.BOUNCE to "Отскок", Kind.ELASTIC to "Упругость", Kind.SPRING to "Пружина", Kind.OSCILLATE to "Колебания")

        fun ampRange(k: Kind): ClosedFloatingPointRange<Float> = when (k) {
            Kind.BOUNCE -> 0.02f..1f
            Kind.OSCILLATE -> 0f..1f
            else -> 0f..2f
        }
        fun freqRange(k: Kind): ClosedFloatingPointRange<Float> = when (k) {
            Kind.BOUNCE -> 1f..10f
            Kind.OSCILLATE -> 0.5f..20f
            else -> 0.5f..10f
        }

        fun defaults(k: Kind): CurveProc = when (k) {
            Kind.BOUNCE -> CurveProc(k, 0.35f, 3f, 0.5f)
            Kind.ELASTIC -> CurveProc(k, 1f, 3f, 0.5f)
            Kind.SPRING -> CurveProc(k, 1f, 2f, 0.45f)
            Kind.OSCILLATE -> CurveProc(k, 0.25f, 4f, 0.3f)
        }

        /** Читает `[-1, вид, амплитуда, частота, затухание]`; null - не процедурная или повреждена (неизвестный вид, не числа). */
        fun parse(list: List<Float>?): CurveProc? {
            if (list == null || list.size != SIZE || list[0] != MARKER || list.any { !it.isFinite() }) return null
            val kind = Kind.values().firstOrNull { it.code.toFloat() == list[1] } ?: return null
            return CurveProc(kind, list[2], list[3], list[4]).clamped()
        }

        private fun omega(f: Float) = 2f * PI.toFloat() * f
        private fun lambda(d: Float) = d * 12f
        private fun decay(t: Float, d: Float) = exp(-lambda(d) * t)

        /**
         * Сырая формула [raw] с точным концом (остаток в t = 1 убирается линейно) и сила [a] относительно плавной
         * основы [base]: 0 - основа, 1 - формула, 2 - вдвое сильнее колебания.
         */
        private inline fun blend(t: Float, a: Float, base: Float, raw: (Float) -> Float): Float {
            val end = raw(1f) - 1f
            val r = raw(t) - t * end
            return base + a * (r - base)
        }

        private fun bounce(t: Float, amp: Float, count: Float, damping: Float): Float {
            val n = count.roundToInt().coerceIn(1, 10)
            val ratio = (1f - damping).coerceIn(0.05f, 1f)
            val h = FloatArray(n) { amp * ratio.pow(it) }
            var sum = 0f
            for (v in h) sum += sqrt(v)
            val t0 = 1f / (1f + 2f * sum)
            if (t < t0) { val u = t / t0; return u * u }
            var u = t - t0
            for (v in h) {
                val d = 2f * t0 * sqrt(v)
                if (u < d) { val s = u / d; return 1f - v * 4f * s * (1f - s) }
                u -= d
            }
            return 1f
        }
    }
}

/**
 * 0.3.7: зацикленная кривая между двумя ключами (как Loop в Alight Motion, но без дублирования ключей): форма кривой
 * повторяется [cycles] раз на отрезке до следующего ключа. Ключей на таймлайне столько же - цикл хранится в кривой
 * ключа (`[-2, режим, циклов, ...форма]`), поэтому сохраняется в проекте, копируется и вставляется вместе с кривой и
 * отменяется одной записью Undo, как любая правка кривой. Работает для всех дорожек, где есть кривая ключа (трансформация,
 * эффекты, кости, деформации, ключи времени символов).
 *  - [Mode.REPEAT] «Повтор»: каждый цикл заново от значения первого ключа до второго (пила; на стыках - скачок назад);
 *  - [Mode.PING_PONG] «Туда-обратно»: нечётные циклы - обратно по той же кривой (без скачков); при чётном числе циклов
 *    движение к концу отрезка возвращается к началу, и на следующем ключе значение перескакивает;
 *  - [Mode.OFFSET] «Со смещением»: каждый цикл продолжает с места, где закончился предыдущий, - значение идёт к
 *    следующему ключу ступенями без скачков (шаги, лестница, ходьба).
 */
data class CurveLoop(
    val mode: Mode, val cycles: Int,
    /** 0.7.5: сдвиг фазы - с какой доли цикла начинается отрезок (0..1; как «Cycle start» в Alight Motion). */
    val phase: Float = 0f,
    /** 0.7.5: баланс - на какой доле цикла приходится его середина (0.5 - симметрично; меньше - быстрый подъём, больше - быстрый спад). */
    val skew: Float = 0.5f,
    /** 0.7.5: «Обратный ход» - каждый цикл идёт от конца формы к началу. */
    val reverse: Boolean = false,
    /** 0.7.5: «Отразить форму» - форма цикла отражена (разгон становится торможением, замах - перелётом). */
    val invert: Boolean = false
) {
    enum class Mode(val code: Int) { REPEAT(1), PING_PONG(2), OFFSET(3) }

    fun clamped(): CurveLoop = copy(
        cycles = cycles.coerceIn(MIN_CYCLES, MAX_CYCLES),
        phase = if (phase.isFinite()) (phase - kotlin.math.floor(phase)).let { if (it >= 1f) 0f else it } else 0f,
        skew = if (skew.isFinite()) skew.coerceIn(MIN_SKEW, MAX_SKEW) else 0.5f
    )

    /** Цикл без 0.7.5-настроек: хранится старым префиксом `[-2, режим, циклов]` (файл читают и прежние версии). */
    val isClassic: Boolean get() = phase == 0f && skew == 0.5f && !reverse && !invert

    fun prefix(): List<Float> = if (isClassic) listOf(MARKER, mode.code.toFloat(), cycles.toFloat())
        else listOf(MARKER_EX, mode.code.toFloat(), cycles.toFloat(), phase, skew, ((if (reverse) 1 else 0) or (if (invert) 2 else 0)).toFloat())

    /** Номер цикла и доля внутри него для доли отрезка [t] (последний цикл включает t = 1). */
    fun cycleAt(t: Float): Pair<Int, Float> {
        val n = cycles.coerceIn(1, MAX_CYCLES)
        val x = t.coerceIn(0f, 1f) * n + phase
        val kMax = if (phase > 0f) n else n - 1
        val k = kotlin.math.floor(x).toInt().coerceIn(0, kMax)
        return k to (x - k).coerceIn(0f, 1f)
    }

    /** Время внутри цикла с учётом баланса: середина цикла [u] = [skew] становится серединой формы (без аллокаций). */
    fun warp(u: Float): Float = when {
        skew == 0.5f -> u
        u <= skew -> 0.5f * u / skew
        else -> 0.5f + 0.5f * (u - skew) / (1f - skew)
    }

    /** Форма цикла с «Отразить» и «Обратный ход». */
    inline fun shape(u: Float, f: (Float) -> Float): Float {
        val r = if (reverse) 1f - u else u
        return if (invert) 1f - f(1f - r) else f(r)
    }

    /** Значение зацикленной формы [f] на доле отрезка [t]. */
    inline fun map(t: Float, f: (Float) -> Float): Float {
        val n = cycles.coerceIn(1, MAX_CYCLES)
        if (isClassic) {
            val (k, u) = cycleAt(t)
            return when (mode) {
                Mode.REPEAT -> f(u)
                Mode.PING_PONG -> if (k % 2 == 0) f(u) else f(1f - u)
                Mode.OFFSET -> (k + f(u)) / n
            }
        }
        if (mode == Mode.PING_PONG) {
            // проходы «туда» длиннее или короче проходов «обратно» по балансу: туда - 2·skew, обратно - 2·(1 - skew)
            // (пара = 2, как два цикла); число проходов прежнее, нечётное число приходит ровно к концу «туда»
            val a = 2f * skew; val b = 2f * (1f - skew)
            val fwd = (n + 1) / 2; val back = n / 2
            val s = t.coerceIn(0f, 1f) * (fwd * a + back * b) + phase * 2f
            val w = s - 2f * kotlin.math.floor(s / 2f)
            return if (w < a) shape(w / a, f) else shape(1f - (w - a) / b, f)
        }
        val (k, u) = cycleAt(t)
        val v = shape(warp(u), f)
        return if (mode == Mode.OFFSET) (k + v) / n else v
    }

    /** Значение в конце отрезка (у «Туда-обратно» с чётным числом циклов - начало, 0; со сдвигом фазы - где кончился цикл). */
    fun endValue(): Float = if (isClassic) (if (mode == Mode.PING_PONG && cycles % 2 == 0) 0f else 1f) else map(1f) { it }

    /** На следующем ключе значение перескочит (чётное «Туда-обратно», сдвиг фазы, обратный ход). */
    fun jumpsAtEnd(): Boolean = kotlin.math.abs(endValue() - 1f) > 1e-4f

    /** В начале отрезка значение не равно значению ключа (сдвиг фазы, обратный ход) - на ключе будет скачок. */
    fun jumpsAtStart(): Boolean = !isClassic && kotlin.math.abs(map(0f) { it }) > 1e-4f

    /** Границы циклов (доли отрезка) без 0 и 1 - для сетки графика. */
    fun boundaries(): List<Float> {
        val n = cycles.coerceIn(1, MAX_CYCLES)
        if (phase == 0f) return (1 until n).map { it / n.toFloat() }
        return (1..n).map { (it - phase) / n }.filter { it > 0f && it < 1f }
    }

    /**
     * 0.4.8: точек на линии графика всего отрезка - не меньше [SAMPLES_PER_CYCLE] на цикл (физика и пружина видны и при
     * ×99), но не больше [MAX_GRAPH_SAMPLES] - график не тормозит при перетаскивании ползунка.
     */
    fun graphSamples(): Int = (SAMPLES_PER_CYCLE * cycles.coerceIn(1, MAX_CYCLES)).coerceIn(200, MAX_GRAPH_SAMPLES)

    /** 0.4.8: пунктир стыков рисуется, только если стыки не ближе [minGapPx] друг к другу (при ×99 - сплошная штриховка). */
    fun showBoundaries(widthPx: Float, minGapPx: Float): Boolean = widthPx / cycles.coerceIn(1, MAX_CYCLES) >= minGapPx

    companion object {
        const val MARKER = -2f
        const val PREFIX = 3
        /** 0.7.5: цикл со сдвигом фазы / балансом / обратным ходом / отражением: `[-3, режим, циклов, фаза, баланс, флаги]`. */
        const val MARKER_EX = -3f
        const val PREFIX_EX = 6
        const val MIN_CYCLES = 2
        /** 0.4.8: было 32 (ползунок - до 16); 99 - двузначное число в подписи «×99», вычисление O(1) на кадр. */
        const val MAX_CYCLES = 99
        const val MIN_SKEW = 0.05f
        const val MAX_SKEW = 0.95f
        const val SAMPLES_PER_CYCLE = 24
        const val MAX_GRAPH_SAMPLES = 2400
        val TITLES: Map<Mode, String> = mapOf(Mode.REPEAT to "Повтор", Mode.PING_PONG to "Туда-обратно", Mode.OFFSET to "Со смещением")

        /** Длина префикса цикла в начале списка (0 - не цикл). */
        fun prefixSize(list: List<Float>): Int = when {
            list.isEmpty() -> 0
            list[0] == MARKER -> PREFIX
            list[0] == MARKER_EX -> PREFIX_EX
            else -> 0
        }

        /** Читает `[-2, режим, циклов]` или `[-3, режим, циклов, фаза, баланс, флаги]` в начале списка; null - не цикл или повреждён. */
        fun parsePrefix(list: List<Float>): CurveLoop? {
            val size = prefixSize(list)
            if (size == 0 || list.size <= size) return null
            val mode = Mode.values().firstOrNull { it.code.toFloat() == list[1] } ?: return null
            val n = list[2]
            if (!n.isFinite() || n != kotlin.math.floor(n) || n < MIN_CYCLES || n > MAX_CYCLES) return null
            if (size == PREFIX) return CurveLoop(mode, n.toInt())
            val ph = list[3]; val sk = list[4]; val fl = list[5]
            if (!ph.isFinite() || ph < 0f || ph >= 1f || !sk.isFinite() || sk < MIN_SKEW || sk > MAX_SKEW) return null
            if (!fl.isFinite() || fl != kotlin.math.floor(fl) || fl < 0f || fl > 3f) return null
            val bits = fl.toInt()
            return CurveLoop(mode, n.toInt(), ph, sk, bits and 1 != 0, bits and 2 != 0)
        }

        /** Есть ли у сохранённой кривой ключа цикл (без полного разбора - для значка на таймлайне). */
        fun isLooped(curve: List<Float>?): Boolean = curve != null && prefixSize(curve).let { it > 0 && curve.size > it }
    }
}
