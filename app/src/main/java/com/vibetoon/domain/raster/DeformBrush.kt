package com.vibetoon.domain.raster

import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 0.8.1: кисти деформации режима рисования (как особые кисти ibisPaint) - прямо по пикселям слоя, без сетки (Mesh).
 *
 * Режимы: «Сжатие» тянет содержимое к центру кисти, «Расширение» раздувает от центра, «Толкание» везёт участок по ходу
 * мазка, «Вихрь» закручивает. Внутри круга кисти считается локальное поле смещений с мягким спадом к краю; сила - от
 * ползунка и нажима пера.
 *
 * Без накопления размытия: мазок не пересэмплирует уже искажённые пиксели шаг за шагом (каждый шаг - ещё одно
 * билинейное размытие). Вместо этого копится поле смещений D (для каждого пикселя - откуда брать цвет в ИСХОДНОМ
 * рисунке до мазка), шаги кисти составляются в поле: D'(p) = s(p) + D(p + s(p)), а показ - одна выборка из исходника.
 * Поле хранится плитками 64×64 только там, где кисть прошла, в фиксированной точке 1/32 пикселя (ShortArray): у слоя
 * 2048² мазок по всему рисунку занимает 16 МБ, обычный мазок - сотни КБ. Всё считается на процессоре: одинаково на
 * Mali, Adreno и PowerVR, без шейдеров и чтения текстур посреди мазка.
 *
 * 0.8.2: быстрый шаг и показ (на планшете кисть отставала от пера):
 *  - шаг обходит только строки круга, спад - по d²/r² (без hypot), «Вихрь» - без тригонометрии на пиксель (угол
 *    меньше 0,1 рад - ряд Тейлора);
 *  - у большой кисти поле считается в узлах через 2-4 пикселя ([cellFor]) и интерполируется при показе: шаг кисти
 *    r = 200-400 в 10-15 раз дешевле, чем попиксельно;
 *  - старое поле под кистью копируется один раз в плоский буфер (переиспользуется) - билинейная выборка поля без поиска
 *    плитки и проверок края на каждый из четырёх соседей; новые значения пишутся сразу в плитки (чтение - из копии);
 *  - показ - целочисленная билинейная выборка в той же точности 1/32 px, что и поле (результат тот же), быстрый путь
 *    внутри слоя без проверок края; [renderTo] пишет участок плотно (строка = ширина участка) прямо в буфер выгрузки.
 *
 * Пиксели - RGBA premultiplied (как отдаёт GL-снимок слоя), билинейная выборка по premultiplied-каналам корректна по
 * краям прозрачности. Чистые функции и класс сессии - unit-тесты (Release081DrawingModeTest, Release082DeformRotateTest).
 */
object DeformBrush {
    enum class Mode(val id: Int, val ru: String) {
        PINCH(0, "Сжатие"), EXPAND(1, "Расширение"), PUSH(2, "Толкание"), TWIRL(3, "Вихрь");
        companion object { fun of(id: Int): Mode = entries.firstOrNull { it.id == id } ?: PINCH }
    }

    const val TILE = 64
    /** Фиксированная точка поля: 1/32 пикселя. */
    const val SCALE = 32f
    const val MAX_SHIFT = 1000f
    const val MIN_RADIUS = 2f
    const val MAX_RADIUS = 400f
    /** Доля расстояния до центра, на которую «Сжатие»/«Расширение» сдвигают точку за шаг при силе 1 в центре кисти. */
    const val PINCH_RATE = 0.08f
    /** Угол «Вихря» за шаг при силе 1 в центре кисти, радианы. */
    const val TWIRL_RATE = 0.10f
    /** 0.8.2: с этого радиуса поле считается через узел ([cellFor]); каждое удвоение радиуса удваивает шаг сетки. */
    const val CELL_RADIUS = 96f
    /** 0.8.2: самый крупный шаг сетки поля, пиксели слоя. */
    const val MAX_CELL = 4

    /**
     * 0.8.6: веса Catmull-Rom для 33 долей пикселя t = k/32 (по 4 веса, сумма каждой четвёрки ровно 256). Общая таблица
     * на процесс - выборка не выделяет память.
     */
    @JvmField val CR: IntArray = IntArray(33 * 4).also { tb ->
        for (k in 0..32) {
            val t = k / 32.0; val t2 = t * t; val t3 = t2 * t
            val f = doubleArrayOf((-t3 + 2 * t2 - t) / 2, (3 * t3 - 5 * t2 + 2) / 2, (-3 * t3 + 4 * t2 + t) / 2, (t3 - t2) / 2)
            val q = IntArray(4) { Math.round(f[it] * 256).toInt() }
            q[1] += 256 - q.sum()   // сумма ровно 256: сплошная заливка остаётся точной
            for (i in 0..3) tb[k * 4 + i] = q[i]
        }
    }
    /** Порядок каналов выборки: альфа первой (цвет premultiplied зажимается ею). */
    private val CHANNELS = intArrayOf(3, 0, 1, 2)

    /** Шаг кисти вдоль мазка в пикселях слоя: пятая часть радиуса - ровно, без «бусин». */
    fun spacing(r: Float): Float = max(1f, r * 0.2f)

    /**
     * 0.8.2: «Толкание» копит ход пера до этого пути (пиксели слоя), прежде чем сделать шаг: 240 событий пера в секунду
     * по 1-2 px давали 240 полных шагов кисти в секунду - на планшете кисть отставала и дёргалась. Десятая часть
     * радиуса - сдвиг за шаг меньше, чем видно глазом на мягком спаде; остаток пути доводится при отпускании.
     */
    fun pushMinStep(r: Float): Float = max(1f, r * 0.1f)

    /** «Толкание»: шаг не длиннее четверти радиуса - поле остаётся обратимым (без складок и разрывов). */
    fun pushMaxStep(r: Float): Float = max(1f, r * 0.25f)

    /** Мягкий спад: 1 в центре, 0 на краю круга (smoothstep). */
    fun falloff(d: Float, r: Float): Float {
        if (r <= 0f || !d.isFinite() || d >= r) return 0f
        val t = 1f - d / r
        return t * t * (3f - 2f * t)
    }

    /** Сила шага: ползунок (0..1) × нажим пера; палец и перо без датчика - нажим 1. */
    fun strength(base: Float, pressure: Float): Float {
        val p = if (!pressure.isFinite() || pressure <= 0f) 1f else pressure.coerceIn(0.05f, 1f)
        val b = if (base.isFinite()) base.coerceIn(0f, 1f) else 0f
        return b * p
    }

    /**
     * 0.8.2: доля хода пера, на которую «Толкание» везёт рисунок в центре кисти. Раньше - прямо сила (ползунок 50 % ×
     * лёгкий нажим 0,3 = 15 %): рисунок почти не ехал за пером и «отставал». Корень: при силе 1 рисунок едет ровно за
     * пером, при 0,25 - на половину хода, лёгкий нажим ослабляет, но не гасит.
     */
    fun pushFraction(base: Float, pressure: Float): Float = sqrt(strength(base, pressure))

    /** Прямоугольник пикселей, который может изменить шаг кисти; null - кисть целиком вне слоя. */
    fun rect(w: Int, h: Int, cx: Float, cy: Float, r: Float): IRect? {
        if (w <= 0 || h <= 0 || !cx.isFinite() || !cy.isFinite() || !r.isFinite() || r <= 0f) return null
        val x0 = max(0, floor(cx - r).toInt())
        val x1 = min(w - 1, floor(cx + r).toInt())
        val y0 = max(0, floor(cy - r).toInt())
        val y1 = min(h - 1, floor(cy + r).toInt())
        if (x0 > x1 || y0 > y1) return null
        return IRect(x0, y0, x1 - x0 + 1, y1 - y0 + 1)
    }

    /**
     * Смещение выборки s(p) для точки (px, py) в шаге кисти: цвет точки берётся из p + s. [k] - сила шага,
     * ([dirX], [dirY]) - сдвиг пальца за шаг (только «Толкание»). false - точка вне круга (смещения нет).
     */
    fun step(mode: Mode, px: Float, py: Float, cx: Float, cy: Float, r: Float, k: Float, dirX: Float, dirY: Float, out: FloatArray): Boolean {
        val dx = px - cx; val dy = py - cy
        val f = falloff(hypot(dx, dy), r)
        if (f <= 0f || k <= 0f) return false
        when (mode) {
            // точка показывает то, что было дальше от центра: содержимое стягивается к центру
            Mode.PINCH -> { val a = PINCH_RATE * k * f; out[0] = dx * a; out[1] = dy * a }
            // точка показывает то, что было ближе к центру: содержимое раздувается
            Mode.EXPAND -> { val a = -PINCH_RATE * k * f; out[0] = dx * a; out[1] = dy * a }
            // цвет берётся «сзади» по ходу пальца: участок едет за мазком
            Mode.PUSH -> { val a = -k * f; out[0] = dirX * a; out[1] = dirY * a }
            Mode.TWIRL -> {
                val ang = TWIRL_RATE * k * f
                val c = cos(ang); val s = sin(ang)
                out[0] = dx * c - dy * s - dx; out[1] = dx * s + dy * c - dy
            }
        }
        return out[0] != 0f || out[1] != 0f
    }

    /**
     * 0.8.2: тот же спад по t = d²/r² (0..1) - шагу кисти не нужен hypot на пиксель: smoothstep(1 - √t). Точно равен
     * [falloff] (таблица оказалась медленнее одного корня - корень в процессоре быстрее промаха кэша).
     */
    fun falloffSq(t: Float): Float {
        if (!(t >= 0f) || t >= 1f) return 0f
        val u = 1f - sqrt(t)
        return u * u * (3f - 2f * u)
    }

    /**
     * 0.8.2: самое большое смещение шага (пиксели слоя) - поле под кистью копируется с таким запасом, чтобы выборка
     * D(p + s) не выходила за копию.
     */
    fun maxShift(mode: Mode, r: Float, k: Float, dirX: Float, dirY: Float): Float = when (mode) {
        // d·f(d) ≤ r: сдвиг «Сжатия»/«Расширения» не больше PINCH_RATE·k·r, «Вихря» (хорда) - не больше угла × r
        Mode.PINCH, Mode.EXPAND -> PINCH_RATE * k * r
        Mode.TWIRL -> TWIRL_RATE * k * r
        Mode.PUSH -> k * hypot(dirX, dirY)
    }

    /** 0.8.2: приёмник шагов мазка [Stroke] (без упаковки чисел на каждый шаг). */
    fun interface Dab { fun at(x: Float, y: Float, k: Float, dirX: Float, dirY: Float) }

    /**
     * 0.8.2: точки пера -> шаги кисти (чистая логика мазка, раньше жила в MainViewModel).
     *  - «Сжатие», «Расширение», «Вихрь»: шаг в точке касания и дальше через равные [spacing] вдоль пути (сила не
     *    зависит от частоты событий пера; остаток пути переносится в следующий отрезок);
     *  - «Толкание»: ход пера копится до [pushMinStep] (дрожание и 240 Гц событий по 1 px не дают сотни шагов), путь
     *    режется на шаги не длиннее [pushMaxStep] (поле без складок), сила - [pushFraction] (рисунок едет за пером);
     *    остаток пути доводится в [finish] - конец мазка там, где отпущено перо.
     * [base] - ползунок силы (0..1), нажим - в [add].
     */
    class Stroke(val mode: Mode, r: Float, private val base: Float) {
        val radius = if (r.isFinite()) r.coerceIn(MIN_RADIUS, MAX_RADIUS) else MIN_RADIUS
        private val gap = spacing(radius)
        private val minPush = pushMinStep(radius)
        private val maxPush = pushMaxStep(radius)
        private var lastX = Float.NaN
        private var lastY = 0f
        private var carry = 0f
        // последняя точка «Толкания», до которой путь ещё не пройден
        private var curX = 0f
        private var curY = 0f
        private var curP = 1f
        private var held = false
        /** Шагов кисти за мазок (для тестов и логов). */
        var dabs = 0
            private set

        private fun k(pressure: Float): Float = if (mode == Mode.PUSH) pushFraction(base, pressure) else strength(base, pressure)

        fun add(x: Float, y: Float, pressure: Float, out: Dab) {
            if (!x.isFinite() || !y.isFinite()) return
            if (lastX.isNaN()) {
                lastX = x; lastY = y
                // «Толканию» нужен ход пера; остальные режимы действуют сразу в точке касания
                if (mode != Mode.PUSH) { out.at(x, y, k(pressure), 0f, 0f); dabs++ }
                return
            }
            val dx = x - lastX; val dy = y - lastY
            val dist = hypot(dx, dy)
            if (mode == Mode.PUSH) {
                curX = x; curY = y; curP = pressure
                if (dist < minPush) { held = true; return }
                push(dist, dx, dy, out)
                return
            }
            if (dist < 0.25f) return
            var t = gap - carry
            val kk = k(pressure)
            while (t <= dist) { out.at(lastX + dx * t / dist, lastY + dy * t / dist, kk, 0f, 0f); dabs++; t += gap }
            carry = (carry + dist) % gap
            lastX = x; lastY = y
        }

        /** Конец мазка: «Толкание» доводит накопленный остаток пути до точки, где отпущено перо. */
        fun finish(out: Dab) {
            if (mode != Mode.PUSH || !held || lastX.isNaN()) return
            val dx = curX - lastX; val dy = curY - lastY
            val dist = hypot(dx, dy)
            if (dist >= 0.25f) push(dist, dx, dy, out)
            held = false
        }

        private fun push(dist: Float, dx: Float, dy: Float, out: Dab) {
            val steps = ceil(dist / maxPush).toInt().coerceIn(1, 256)
            val sdx = dx / steps; val sdy = dy / steps
            val kk = k(curP)
            for (i in 1..steps) { out.at(lastX + sdx * i, lastY + sdy * i, kk, sdx, sdy); dabs++ }
            lastX = curX; lastY = curY
            held = false
        }
    }

    /**
     * 0.8.2: шаг сетки поля смещений (пиксели слоя) для радиуса [r]: поле гладкое на масштабе радиуса, поэтому у большой
     * кисти его достаточно считать в узлах через 2-4 пикселя и интерполировать при показе (поле отличается от
     * попиксельного на доли пикселя, у широкого «Толкания» - до 1-2 px из сотен пройденных; швов и ступенек нет).
     * Кисть r < 96 - поле в каждом пикселе, как в 0.8.1; r ≥ 96 - каждый 2-й, r ≥ 192 - каждый 4-й: шаг кисти r = 400
     * стоит ~0,3 мс вместо ~5 мс.
     */
    fun cellFor(r: Float): Int {
        val rr = if (r.isFinite()) r.coerceIn(MIN_RADIUS, MAX_RADIUS) else MIN_RADIUS
        var c = 1
        while (c < MAX_CELL && rr >= CELL_RADIUS * c) c *= 2
        return c
    }

    /**
     * Мазок кистью деформации по снимку слоя [src] (RGBA premultiplied с отступом [off], размер [w]×[h]; не меняется).
     * [dab] копит поле смещений, [render]/[renderTo] пишут результат. [cell] - шаг узлов поля (пиксели слоя), см. [cellFor].
     */
    class Session(private val src: ByteArray, private val off: Int, val w: Int, val h: Int, val cell: Int = 1) {
        init { require(w > 0 && h > 0 && src.size >= off + w * h * 4 && cell in 1..64) { "bad layer snapshot" } }
        /** 0.8.6: бикубическая (Catmull-Rom с зажимом) выборка показа; false - прежняя билинейная. */
        var bicubic: Boolean = true
        /** Узлов поля по осям: узел (i, j) - пиксель (i·cell, j·cell); последний узел за краем - для интерполяции. */
        private val fw = (w - 1) / cell + 2
        private val fh = (h - 1) / cell + 2
        private val tilesX = (fw + TILE - 1) / TILE
        private val tilesY = (fh + TILE - 1) / TILE
        private val tiles = arrayOfNulls<ShortArray>(max(0, tilesX * tilesY))
        /** Выделено плиток поля (для оценки памяти в тестах и логах). */
        var tileCount = 0
            private set
        /** 0.8.2: копия старого поля под кистью (dx, dy в пикселях) - переиспользуется между шагами. */
        private var grid = FloatArray(0)
        /** 0.8.2: две строки узлов поля для показа (dx, dy) - переиспользуются. */
        private var rowA = FloatArray(0)
        private var rowB = FloatArray(0)
        private val inv = 1f / SCALE

        /** Смещение поля в пикселе (ix, iy) (за краем - ближайший пиксель края); между узлами - билинейно. */
        fun shiftAt(ix: Int, iy: Int, out: FloatArray) {
            val x = ix.coerceIn(0, w - 1); val y = iy.coerceIn(0, h - 1)
            val i = x / cell; val j = y / cell
            val ax = (x - i * cell).toFloat() / cell; val ay = (y - j * cell).toFloat() / cell
            var sx = 0f; var sy = 0f
            for (k in 0..3) {
                val ii = i + (k and 1); val jj = j + (k shr 1)
                val wgt = (if (k and 1 == 0) 1f - ax else ax) * (if (k shr 1 == 0) 1f - ay else ay)
                if (wgt == 0f) continue
                val t = tiles[(jj / TILE) * tilesX + ii / TILE] ?: continue
                val o = ((jj % TILE) * TILE + ii % TILE) * 2
                sx += t[o] * inv * wgt; sy += t[o + 1] * inv * wgt
            }
            out[0] = sx; out[1] = sy
        }

        /** Копия узлов поля в прямоугольнике [gx0, gy0, gw, gh] (узлы за полем - край поля, как у [shiftAt]). */
        private fun copyField(gx0: Int, gy0: Int, gw: Int, gh: Int) {
            val n = gw * gh * 2
            if (grid.size < n) grid = FloatArray(n)
            val g = grid
            var o = 0
            for (gy in 0 until gh) {
                val y = (gy0 + gy).coerceIn(0, fh - 1)
                val tRow = (y / TILE) * tilesX
                val inRow = (y % TILE) * TILE
                var gx = 0
                while (gx < gw) {
                    val x = (gx0 + gx).coerceIn(0, fw - 1)
                    val t = tiles[tRow + x / TILE]
                    if (t == null) {
                        // плитки нет: до конца плитки (или края копии) - нули
                        val inside = gx0 + gx in 0 until fw
                        val run = if (inside) min(gw - gx, TILE - x % TILE) else 1
                        java.util.Arrays.fill(g, o, o + run * 2, 0f)
                        o += run * 2; gx += run
                        continue
                    }
                    val i = (inRow + x % TILE) * 2
                    g[o] = t[i] * inv; g[o + 1] = t[i + 1] * inv
                    o += 2; gx++
                }
            }
        }

        /**
         * Один шаг кисти с центром ([cx], [cy]) и радиусом [r] (пиксели слоя). Возвращает прямоугольник пикселей,
         * который мог измениться, или null. Выборка D(p + s) идёт по копии поля до шага, новые значения сразу пишутся
         * в плитки.
         */
        fun dab(mode: Mode, cx: Float, cy: Float, r: Float, k: Float, dirX: Float = 0f, dirY: Float = 0f): IRect? {
            if (!k.isFinite() || k <= 0f || !dirX.isFinite() || !dirY.isFinite()) return null
            val rr = r.coerceIn(MIN_RADIUS, MAX_RADIUS)
            if (rect(w, h, cx, cy, rr) == null) return null
            val shift = maxShift(mode, rr, k, dirX, dirY)
            if (!(shift > 0f)) return null
            val c = cell
            val cf = c.toFloat()
            // узлы, которые может задеть круг кисти
            val i0 = max(0, floor((cx - rr - 0.5f) / cf).toInt()); val i1 = min(fw - 1, ceil((cx + rr) / cf).toInt())
            val j0 = max(0, floor((cy - rr - 0.5f) / cf).toInt()); val j1 = min(fh - 1, ceil((cy + rr) / cf).toInt())
            if (i0 > i1 || j0 > j1) return null
            val m = ceil(shift / cf).toInt() + 2
            val gx0 = i0 - m; val gy0 = j0 - m
            val gw = i1 - i0 + 1 + 2 * m + 1; val gh = j1 - j0 + 1 + 2 * m + 1
            copyField(gx0, gy0, gw, gh)
            val g = grid
            val r2 = rr * rr
            val tScale = 1f / r2
            val pk = when (mode) { Mode.PINCH -> PINCH_RATE * k; Mode.EXPAND -> -PINCH_RATE * k; Mode.PUSH -> -k; Mode.TWIRL -> TWIRL_RATE * k }
            val maxGx = gw - 2; val maxGy = gh - 2
            val row2 = gw * 2
            val lim = MAX_SHIFT * SCALE
            var any = false
            var ax0 = Int.MAX_VALUE; var ay0 = Int.MAX_VALUE; var ax1 = -1; var ay1 = -1
            for (j in j0..j1) {
                val fy = j * cf + 0.5f - cy
                val fy2 = fy * fy
                if (fy2 >= r2) continue
                val half = sqrt(r2 - fy2)
                val xs = max(i0, floor((cx - half - 0.5f) / cf).toInt())
                val xe = min(i1, ceil((cx + half - 0.5f) / cf).toInt())
                val tRow = (j / TILE) * tilesX
                val inRow = (j % TILE) * TILE
                for (i in xs..xe) {
                    val fx = i * cf + 0.5f - cx
                    val f = falloffSq((fx * fx + fy2) * tScale)
                    if (f <= 0f) continue
                    val vx: Float; val vy: Float
                    when (mode) {
                        Mode.PINCH, Mode.EXPAND -> { val a = pk * f; vx = fx * a; vy = fy * a }
                        Mode.PUSH -> { val a = pk * f; vx = dirX * a; vy = dirY * a }
                        Mode.TWIRL -> {
                            val ang = pk * f   // ≤ 0,1 рад: ряд Тейлора точнее 1e-7
                            val a2 = ang * ang
                            val s = ang * (1f - a2 / 6f)
                            val cm1 = -a2 * 0.5f * (1f - a2 / 12f)
                            vx = fx * cm1 - fy * s; vy = fx * s + fy * cm1
                        }
                    }
                    if (vx == 0f && vy == 0f) continue
                    // билинейная выборка старого поля в точке p + s (координаты копии, в узлах); запас копии больше
                    // смещения - координаты положительны, toInt() = floor
                    val sx = i + vx / cf - gx0; val sy = j + vy / cf - gy0
                    var ix = sx.toInt(); var iy = sy.toInt()
                    var ax = sx - ix; var ay = sy - iy
                    if (ix < 0) { ix = 0; ax = 0f } else if (ix > maxGx) { ix = maxGx; ax = 1f }
                    if (iy < 0) { iy = 0; ay = 0f } else if (iy > maxGy) { iy = maxGy; ay = 1f }
                    val o = (iy * gw + ix) * 2
                    val o2 = o + row2
                    val w00 = (1f - ax) * (1f - ay); val w10 = ax * (1f - ay); val w01 = (1f - ax) * ay; val w11 = ax * ay
                    val nx = vx + g[o] * w00 + g[o + 2] * w10 + g[o2] * w01 + g[o2 + 2] * w11
                    val ny = vy + g[o + 1] * w00 + g[o + 3] * w10 + g[o2 + 1] * w01 + g[o2 + 3] * w11
                    val qx = (nx * SCALE).coerceIn(-lim, lim).toInt()
                    val qy = (ny * SCALE).coerceIn(-lim, lim).toInt()
                    val ti = tRow + i / TILE
                    var t = tiles[ti]
                    if (t == null) {
                        if (qx == 0 && qy == 0) continue
                        t = ShortArray(TILE * TILE * 2); tiles[ti] = t; tileCount++
                    }
                    val ii = (inRow + i % TILE) * 2
                    t[ii] = qx.toShort(); t[ii + 1] = qy.toShort()
                    any = true
                    if (i < ax0) ax0 = i; if (i > ax1) ax1 = i
                    if (j < ay0) ay0 = j; if (j > ay1) ay1 = j
                }
            }
            if (!any) return null
            // узел влияет на пиксели в пределах одного шага сетки вокруг себя
            val x0 = max(0, (ax0 - 1) * c + 1); val y0 = max(0, (ay0 - 1) * c + 1)
            val x1 = min(w - 1, (ax1 + 1) * c - 1); val y1 = min(h - 1, (ay1 + 1) * c - 1)
            if (x0 > x1 || y0 > y1) return null
            return IRect(x0, y0, x1 - x0 + 1, y1 - y0 + 1)
        }

        /** Пишет участок [rc] результата (одна выборка из исходника по полю) в [dst] (тот же формат, отступ [dstOff]). */
        fun render(dst: ByteArray, dstOff: Int, rc: IRect) {
            val x0 = max(0, rc.x); val y0 = max(0, rc.y)
            val x1 = min(w, rc.x + rc.w); val y1 = min(h, rc.y + rc.h)
            if (x0 >= x1 || y0 >= y1 || dst.size < dstOff + w * h * 4) return
            renderInto(dst, dstOff, w, 0, 0, x0, y0, x1, y1)
        }

        /**
         * 0.8.2: участок [rc] (внутри слоя) плотно в [dst]: строка - [rc].w пикселей, начало - байт 0. Так участок уходит
         * в GL без промежуточной копии всего слоя. false - участок вне слоя или буфер мал.
         */
        fun renderTo(dst: ByteArray, rc: IRect): Boolean {
            if (rc.w <= 0 || rc.h <= 0 || rc.x < 0 || rc.y < 0 || rc.x + rc.w > w || rc.y + rc.h > h) return false
            if (dst.size < rc.w * rc.h * 4) return false
            renderInto(dst, 0, rc.w, rc.x, rc.y, rc.x, rc.y, rc.x + rc.w, rc.y + rc.h)
            return true
        }

        /** Строка узлов [j] для узлов i0..i0+n-1 в [out] (dx, dy); true - есть ненулевые. */
        private fun loadRow(j: Int, i0: Int, n: Int, out: FloatArray): Boolean {
            val jj = j.coerceIn(0, fh - 1)
            val tRow = (jj / TILE) * tilesX
            val inRow = (jj % TILE) * TILE
            var any = false
            var k = 0
            while (k < n) {
                val i = min(i0 + k, fw - 1)
                val t = tiles[tRow + i / TILE]
                if (t == null) {
                    val run = max(1, min(n - k, TILE - i % TILE))
                    java.util.Arrays.fill(out, k * 2, (k + run) * 2, 0f)
                    k += run; continue
                }
                val o = (inRow + i % TILE) * 2
                val a = t[o]; val b = t[o + 1]
                out[k * 2] = a * inv; out[k * 2 + 1] = b * inv
                if (a.toInt() != 0 || b.toInt() != 0) any = true
                k++
            }
            return any
        }

        /** Пиксель (x, y) пишется в dst[dstOff + ((y - oy)·stride + (x - ox))·4]. */
        private fun renderInto(dst: ByteArray, dstOff: Int, stride: Int, ox: Int, oy: Int, x0: Int, y0: Int, x1: Int, y1: Int) {
            val c = cell
            val i0 = x0 / c
            val n = (x1 - 1) / c - i0 + 2
            if (rowA.size < n * 2) { rowA = FloatArray(n * 2); rowB = FloatArray(n * 2) }
            var loaded = Int.MIN_VALUE
            var anyA = false; var anyB = false
            for (y in y0 until y1) {
                val rowOut = dstOff + ((y - oy) * stride - ox) * 4
                val j = y / c
                if (j != loaded) {
                    if (c == 1) {
                        anyA = loadRow(j, i0, n, rowA)
                    } else if (j == loaded + 1) {   // нижняя строка прошлой пары становится верхней
                        val t = rowA; rowA = rowB; rowB = t; anyA = anyB
                        anyB = loadRow(j + 1, i0, n, rowB)
                    } else {
                        anyA = loadRow(j, i0, n, rowA)
                        anyB = loadRow(j + 1, i0, n, rowB)
                    }
                    loaded = j
                }
                if (!anyA && !anyB) {
                    // поле в этой полосе нулевое: строка исходника как есть
                    System.arraycopy(src, off + (y * w + x0) * 4, dst, rowOut + x0 * 4, (x1 - x0) * 4)
                    continue
                }
                val ay = (y - j * c).toFloat() / c
                val ra = rowA; val rb = rowB
                for (x in x0 until x1) {
                    val i = x / c
                    val k = (i - i0) * 2
                    val dx: Float; val dy: Float
                    if (c == 1) { dx = ra[k]; dy = ra[k + 1] } else {
                        val ax = (x - i * c).toFloat() / c
                        val topX = ra[k] + (ra[k + 2] - ra[k]) * ax; val topY = ra[k + 1] + (ra[k + 3] - ra[k + 1]) * ax
                        val botX = rb[k] + (rb[k + 2] - rb[k]) * ax; val botY = rb[k + 1] + (rb[k + 3] - rb[k + 1]) * ax
                        dx = topX + (botX - topX) * ay; dy = topY + (botY - topY) * ay
                    }
                    val o = rowOut + x * 4
                    val qx = Math.round(dx * SCALE); val qy = Math.round(dy * SCALE)
                    if (qx == 0 && qy == 0) {
                        val s = off + (y * w + x) * 4
                        dst[o] = src[s]; dst[o + 1] = src[s + 1]; dst[o + 2] = src[s + 2]; dst[o + 3] = src[s + 3]
                    } else sampleQ(x * 32 + qx, y * 32 + qy, dst, o)
                }
            }
        }

        /**
         * 0.8.6: выборка исходника в точке (X/32, Y/32) - бикубическая Catmull-Rom (4×4 соседа) вместо билинейной: линии
         * после «Сжатия», «Вихря» и «Толкания» остаются чёткими, как в ibisPaint (билинейная выборка размывала их на
         * полпикселя на каждом мазке). Против «звона» (светлые/тёмные ореолы у краёв, которые даёт отрицательный лепесток
         * кубики) результат каждого канала зажимается в пределы четырёх ближайших пикселей - как у билинейной, так что
         * сплошная заливка точна, а новых значений за пределами соседей не бывает. Альфа считается первой, цвет
         * premultiplied зажимается ещё и альфой - тёмных ореолов на краю прозрачности нет. Веса - целые таблицы на 32
         * доли пикселя (точность поля), без выделения памяти на пиксель. [bicubic] = false - прежняя билинейная выборка
         * (для сравнения в тестах).
         */
        private fun sampleQ(X: Int, Y: Int, dst: ByteArray, o: Int) {
            if (!bicubic) { sampleBilinear(X, Y, dst, o); return }
            val x0 = X shr 5; val y0 = Y shr 5
            val fx = X and 31; val fy = Y and 31
            if (fx == 0 && fy == 0 && x0 >= 0 && y0 >= 0 && x0 < w && y0 < h) {
                val s = off + (y0 * w + x0) * 4
                dst[o] = src[s]; dst[o + 1] = src[s + 1]; dst[o + 2] = src[s + 2]; dst[o + 3] = src[s + 3]
                return
            }
            val wx = fx * 4; val wy = fy * 4
            val inside = x0 >= 1 && y0 >= 1 && x0 < w - 2 && y0 < h - 2
            // канал 3 (альфа) первым: цвет premultiplied не ярче альфы
            var alpha = 0
            for (c in CHANNELS) {
                var acc = 0
                var lo = 255; var hi = 0
                for (j in 0..3) {
                    val yy = y0 - 1 + j
                    val wyj = CR[wy + j]
                    if (wyj == 0) {
                        if (j == 1 || j == 2) {
                            // соседи для зажима нужны и при нулевом весе строки
                            for (i in 1..2) { val v = if (inside) src[off + (yy * w + x0 - 1 + i) * 4 + c].toInt() and 0xFF else px(x0 - 1 + i, yy, c); if (v < lo) lo = v; if (v > hi) hi = v }
                        }
                        continue
                    }
                    var row = 0
                    if (inside) {
                        val base = off + (yy * w + x0 - 1) * 4 + c
                        val v0 = src[base].toInt() and 0xFF; val v1 = src[base + 4].toInt() and 0xFF
                        val v2 = src[base + 8].toInt() and 0xFF; val v3 = src[base + 12].toInt() and 0xFF
                        row = v0 * CR[wx] + v1 * CR[wx + 1] + v2 * CR[wx + 2] + v3 * CR[wx + 3]
                        if (j == 1 || j == 2) { lo = min(lo, min(v1, v2)); hi = max(hi, max(v1, v2)) }
                    } else {
                        for (i in 0..3) {
                            val v = px(x0 - 1 + i, yy, c)
                            row += v * CR[wx + i]
                            if ((j == 1 || j == 2) && (i == 1 || i == 2)) { if (v < lo) lo = v; if (v > hi) hi = v }
                        }
                    }
                    acc += row * wyj
                }
                var v = (acc + (1 shl 15)) shr 16
                if (v < lo) v = lo else if (v > hi) v = hi
                if (c == 3) { alpha = v; dst[o + 3] = v.toByte() } else dst[o + c] = min(v, alpha).toByte()
            }
        }

        /** Прежняя (0.8.2) билинейная выборка - для сравнения и запасного пути. */
        private fun sampleBilinear(X: Int, Y: Int, dst: ByteArray, o: Int) {
            val x0 = X shr 5; val y0 = Y shr 5
            val ax = X and 31; val ay = Y and 31
            val w00 = (32 - ax) * (32 - ay); val w10 = ax * (32 - ay); val w01 = (32 - ax) * ay; val w11 = ax * ay
            if (x0 >= 0 && y0 >= 0 && x0 < w - 1 && y0 < h - 1) {
                val p00 = off + (y0 * w + x0) * 4
                val p10 = p00 + 4
                val p01 = p00 + w * 4
                val p11 = p01 + 4
                val a = ((src[p00 + 3].toInt() and 0xFF) * w00 + (src[p10 + 3].toInt() and 0xFF) * w10 +
                    (src[p01 + 3].toInt() and 0xFF) * w01 + (src[p11 + 3].toInt() and 0xFF) * w11 + 512) shr 10
                for (c in 0..2) {
                    val v = ((src[p00 + c].toInt() and 0xFF) * w00 + (src[p10 + c].toInt() and 0xFF) * w10 +
                        (src[p01 + c].toInt() and 0xFF) * w01 + (src[p11 + c].toInt() and 0xFF) * w11 + 512) shr 10
                    dst[o + c] = min(v, a).toByte()
                }
                dst[o + 3] = a.toByte()
                return
            }
            // у края слоя: за краем - прозрачно
            val a = (px(x0, y0, 3) * w00 + px(x0 + 1, y0, 3) * w10 + px(x0, y0 + 1, 3) * w01 + px(x0 + 1, y0 + 1, 3) * w11 + 512) shr 10
            for (c in 0..2) {
                val v = (px(x0, y0, c) * w00 + px(x0 + 1, y0, c) * w10 + px(x0, y0 + 1, c) * w01 + px(x0 + 1, y0 + 1, c) * w11 + 512) shr 10
                dst[o + c] = min(v, a).toByte()
            }
            dst[o + 3] = a.toByte()
        }

        private fun px(x: Int, y: Int, c: Int): Int =
            if (x < 0 || y < 0 || x >= w || y >= h) 0 else src[off + (y * w + x) * 4 + c].toInt() and 0xFF
    }

    /**
     * 0.8.2: смешение участка с выделением на месте: out = до + (после - до) × покрытие (та же формула, что у
     * [SelectionClip.blend], без новых массивов). [packed] - участок [r] плотно (строка = r.w), [orig] - снимок слоя
     * с отступом [origOff] и шириной [layerW], [cov] - покрытие всего слоя.
     */
    fun blendInPlace(packed: ByteArray, r: IRect, orig: ByteArray, origOff: Int, layerW: Int, cov: ByteArray) {
        for (yy in 0 until r.h) {
            val crow = (r.y + yy) * layerW + r.x
            val prow = yy * r.w * 4
            val orow = origOff + crow * 4
            for (xx in 0 until r.w) {
                val c = cov[crow + xx].toInt() and 0xFF
                if (c == 255) continue
                val o = prow + xx * 4
                val b0 = orow + xx * 4
                if (c == 0) { packed[o] = orig[b0]; packed[o + 1] = orig[b0 + 1]; packed[o + 2] = orig[b0 + 2]; packed[o + 3] = orig[b0 + 3]; continue }
                for (k in 0 until 4) {
                    val b = orig[b0 + k].toInt() and 0xFF
                    val a = packed[o + k].toInt() and 0xFF
                    packed[o + k] = (b + ((a - b) * c + (if (a >= b) 127 else -127)) / 255).coerceIn(0, 255).toByte()
                }
            }
        }
    }
}
