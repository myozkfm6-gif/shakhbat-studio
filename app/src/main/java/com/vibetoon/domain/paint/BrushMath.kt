package com.vibetoon.domain.paint

import com.vibetoon.domain.anim.PathMath
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** Режим накопления штриха (Stroke FBO): значения совпадают с `mode` в C++ (`Renderer::paintBegin`). */
enum class StrokeMode(val gl: Int) {
    /** Маркер: GL_MAX по 4 каналам, перекрытия штампов не темнее (непрозрачность ограничена). */
    CAP_OPACITY(0),
    /** Аэрограф: premultiplied "поверх", краска копится на перекрытиях (работает Flow). */
    ACCUMULATE(1),
    /** Ластик: маска стирания копится как у маркера, на запекании - Destination-Out. */
    ERASE(2)
}

enum class BrushShape(val gl: Int) { CIRCLE(0), SQUARE(1) }

/** Поворот штампа (a_DabRotation): без поворота, случайный (зерно графита), по направлению движения (квадратный маркер). */
enum class DabRotation { NONE, RANDOM, TRAJECTORY }

/**
 * Настройки кисти. [size] - диаметр в пикселях слоя (1..1500), [spacing] - базовый шаг (доля диаметра),
 * [minSizePercent] - размер при нулевом давлении, [flow] - непрозрачность одного штампа, [opacity] - непрозрачность
 * всего штриха (применяется при запекании Stroke FBO в слой), [hardness] 0..1 (0 - аэрограф, 1 - жёсткое перо).
 */
data class BrushParams(
    val size: Float = 24f,
    val spacing: Float = 0.22f,
    val minSizePercent: Float = 0.15f,
    val flow: Float = 1f,
    val opacity: Float = 1f,
    val hardness: Float = 0.85f,
    val mode: StrokeMode = StrokeMode.CAP_OPACITY,
    val shape: BrushShape = BrushShape.CIRCLE,
    val color: Int = 0xFF000000.toInt(),
    /** Зерно (карандаш, скринтон, бумага): вид, привязка (стоит на холсте или едет со штампом), масштаб и контраст. */
    val grain: GrainKind = GrainKind.NONE,
    val grainMode: GrainMode = GrainMode.NONE,
    val grainScale: Float = 1f,
    val grainContrast: Float = 1f,
    /** Сплющивание штампа по оси Y (1 - без; квадратный маркер 0.4). */
    val roundness: Float = 1f,
    /** 1 - двойной smoothstep по краю (градиентное перо), 0 - обычный. */
    val curve: Int = 0,
    val rotation: DabRotation = DabRotation.NONE,
    /** Длина (px) плавного нарастания толщины в начале штриха (Ink Pen); 0 - без. */
    val taperPx: Float = 0f,
    /** Штампы прижимаются к сетке пикселей слоя (пиксельная кисть). */
    val pixelSnap: Boolean = false,
    /** Идентификатор пресета (для меню и превью). */
    val presetId: String = "marker",
    /** 0.3.0: расширенные параметры (форма-текстура, разброс, узор, динамика скорости и нажима, концы штриха). */
    val ext: BrushExtras = BrushExtras.DEFAULT
)

object BrushMath {
    const val MIN_SIZE = 1f
    const val MAX_SIZE = 1500f

    /** Логарифмический слайдер: Size = Min * (Max / Min)^t, t в 0..1 (можно поймать и 3 px, и 1500 px). */
    fun sizeFromSlider(t: Float, min: Float = MIN_SIZE, max: Float = MAX_SIZE): Float = min * (max / min).pow(t.coerceIn(0f, 1f))

    fun sliderFromSize(size: Float, min: Float = MIN_SIZE, max: Float = MAX_SIZE): Float =
        (ln(size.coerceIn(min, max) / min) / ln(max / min))

    /**
     * Умный шаг: чем больше кисть, тем реже штампы (иначе гигантская кисть вешает GPU):
     * EffectiveSpacing = clamp(base * (1 + R / 300), base, 0.4); если base сам больше 0.4, остаётся base.
     */
    fun effectiveSpacing(base: Float, radius: Float): Float = (base * (1f + radius / 300f)).coerceIn(base, max(base, 0.4f))

    /** Радиус штампа при давлении [pressure] 0..1: от minSizePercent до полного размера. */
    fun radiusAt(p: BrushParams, pressure: Float): Float =
        max(0.5f, p.size / 2f * (p.minSizePercent + (1f - p.minSizePercent) * pressure.coerceIn(0f, 1f)))
}

/**
 * Движок штампов: точки касания (с накопленными историческими точками между кадрами) превращаются в штампы вдоль
 * Centripetal Catmull-Rom сплайна. Координаты, давление и радиус интерполируются, шаг считается по накопителю
 * расстояния ([residual]), поэтому штампы идут равномерно и не слипаются на стыках событий. Штампы отдаются
 * плоским массивом по [STRIDE] чисел: x, y, радиус, непрозрачность, поворот (a_DabRotation, радианы), размытие края
 * (0..1) и сдвиги цвета штампа: оттенок (доли оборота), насыщенность и яркость (-1..1) - 0.3.0, разброс цвета.
 *
 * Сплайну нужна следующая точка, поэтому конец штриха отстаёт на одно событие; [end] выдаёт остаток.
 * 0.3.0: при сужении конца ([BrushExtras.endLengthPx]) последние штампы держатся, пока штрих не уйдёт дальше этой
 * длины, а в [end] получают спад толщины и непрозрачности к концу.
 */
class DabStroker(private val params: BrushParams) {
    companion object {
        const val STRIDE = 9
        /** Индексы полей штампа. */
        const val X = 0; const val Y = 1; const val R = 2; const val FLOW = 3; const val ROT = 4; const val BLUR = 5
        const val HUE = 6; const val SAT = 7; const val VAL = 8
        /**
         * 0.8.19: у кистей, которым нужен путь штриха (штриховки, волокна вдоль штриха, «Нажим → зерно» -
         * [GrainGl.usesAux]), поля HUE/SAT свободны от разброса цвета и несут длину пути от начала штриха (px) и нажим
         * (0..1): шейдер строит линии штриховки в координатах штриха и меняет зерно от нажима.
         */
        const val ARC = HUE; const val PRESSURE = SAT
        /**
         * 0.8.0: «нет новых штампов» - один общий пустой массив. Раньше каждое событие касания без штампа (сдвиг меньше
         * шага кисти, дребезг, удержание конца при сужении) создавало новый FloatArray(0): 120-240 раз в секунду у пера.
         * Пустой массив неизменяем, вызывающие получают то же содержимое (размер 0).
         */
        @JvmField val NO_DABS = FloatArray(0)
    }

    /** [s] - множитель радиуса, [f] - множитель flow, [a] - поворот штампа (NaN - по настройке кисти): спринт 40, наклон пера. */
    private class Pt(val x: Float, val y: Float, val p: Float, val s: Float = 1f, val f: Float = 1f, val a: Float = Float.NaN)

    private val ext = params.ext
    /** 0.8.19: штампы несут длину пути и нажим (поля [ARC]/[PRESSURE]) - см. [GrainGl.usesAux]. */
    private val aux = GrainGl.usesAux(params)
    /**
     * 0.8.19: поворот по штриху у первого штампа ещё не известен (направления нет, угол был 0 - у штриховки и
     * сплющенных кистей в начале штриха торчал поперечный «кусок»). Первый штамп ждёт первого отрезка и получает
     * его направление; тап без движения отдаёт штамп в [end] как раньше.
     */
    private val holdFirst = params.rotation == DabRotation.TRAJECTORY || (!BrushExtras.isPlain(ext) && ext.rotationFollow > 0f)
    private var pendingRot = false
    private var firstRotK = 0f
    /** Кисть без расширенных параметров: штрих идентичен версии 0.2. */
    private val plain = BrushExtras.isPlain(ext)   // 0.8.23: копия маркера - тот же путь
    private val ctrl = ArrayList<Pt>()
    /** Спринт 66: кривая между точками касания (StrokeCurve: OFF - отрезки, SOFT - Катмулл-Ром, STRONG - B-сплайн). */
    var curve: Int = StrokeCurve.DEFAULT
        set(v) { field = StrokeCurve.sanitize(v) }
    /** 0.3.0: ввод с нажимом (перо). 0.3.3: сужение концов действует для любого ввода (у пера - вместе с нажимом). */
    var pressureInput = false
    /** 0.3.0: сколько dp экрана в одном пикселе слоя (скорость штриха считается в dp/мс, не зависит от зума). */
    var speedUnit = 1f
        set(v) { field = if (v.isFinite() && v > 0f) v else 1f }
    private var residual = 0f
    private var out = FloatArray(256)
    private var dist = FloatArray(32)
    private var n = 0
    private var started = false
    private var traveled = 0f
    private var dirAngle = 0f
    private var rng = (System.nanoTime() and 0x7FFFFFFF).toInt() or 1
    private var tiltSize = 1f
    private var tiltFlow = 1f
    private var tiltAngle = Float.NaN
    private val speed = StrokeSpeed()
    private var speedK = 1f
    private var speedFk = 1f
    private var speedB = 0f
    private var spacingK = 1f
    /** 0.3.2: последний уже отданный штамп (сужение конца досевает штампы от него к удержанным). */
    private val lastOut = FloatArray(STRIDE)
    private var hasLast = false

    // 0.3.3: концы штриха сужаются и у пера (сужение умножается на нажим). Раньше у пера без «Принудительного
    // сужения» начало и конец не менялись - художники с планшетом видели «обычную» кисть вместо своей.
    private val endTaper: Boolean get() = ext.hasEndTaper
    private val startTaper: Boolean get() = ext.hasStartTaper

    /** Детерминированный разброс (тесты, превью). */
    fun seed(v: Int) { rng = v or 1 }

    /** Текущий множитель толщины от скорости (для отладки и тестов). */
    val speedFactor: Float get() = speedK

    /**
     * Спринт 40: наклон пера для следующих точек ([add]/[begin]): множитель радиуса, множитель flow и поворот штампа
     * (NaN - поворот по настройке кисти). Между точками значения интерполируются, как нажим. По умолчанию 1, 1, NaN -
     * штрих идентичен прежнему.
     */
    fun setTilt(sizeK: Float, flowK: Float, angle: Float) {
        tiltSize = if (sizeK.isFinite() && sizeK > 0f) sizeK.coerceIn(0.1f, 4f) else 1f
        tiltFlow = if (flowK.isFinite()) flowK.coerceIn(0f, 1f) else 1f
        tiltAngle = angle
    }

    // 0.8.20: нажим не число (сбой датчика, NaN из расчёта кривой) - полный нажим, а не штампы с NaN-радиусом до конца штриха
    private fun pressureOf(p: Float): Float {
        val v = if (p.isNaN()) 1f else p
        return if (ext.pressureGamma == 1f) v else v.coerceIn(0f, 1f).pow(ext.pressureGamma)
    }

    private fun pt(x: Float, y: Float, p: Float) = Pt(x, y, pressureOf(p), tiltSize * speedK, tiltFlow * speedFk, tiltAngle)

    private fun rand01(): Float {
        rng = rng * 1664525 + 1013904223
        return (rng ushr 8) / 16777216f
    }

    private fun rotationNow(): Float = when (params.rotation) {
        DabRotation.NONE -> 0f
        DabRotation.TRAJECTORY -> dirAngle
        DabRotation.RANDOM -> rand01() * (2f * Math.PI.toFloat())
    }

    /** Скорость по новой точке (до её добавления в [ctrl]); без времени или без динамики скорости - ничего. */
    private fun updateSpeed(x: Float, y: Float, timeMs: Long) {
        if (plain || !ext.usesSpeed || timeMs < 0) return
        val last = ctrl.lastOrNull() ?: return
        speed.sample(hypot(x - last.x, y - last.y) * speedUnit, timeMs)
        val s = speed.normalized()
        speedK = SpeedThickness.factor(ext.speedSize, s)
        speedFk = SpeedThickness.factor(ext.speedOpacity, s)
        speedB = ext.speedBlur * s
    }

    private fun emit(x: Float, y: Float, pressure: Float, sk: Float = 1f, fk: Float = 1f, angle: Float = Float.NaN) {
        if ((n + 1) * STRIDE > out.size) out = out.copyOf(out.size * 2)
        if (n + 1 > dist.size) dist = dist.copyOf(dist.size * 2)
        // 0.3.2: сужение начала и пределы толщины - в shapeRadius (по нему же считается шаг)
        var r = shapeRadius(pressure, sk)
        var flow = params.flow * fk
        var cx = x; var cy = y
        var rot = if (angle.isFinite()) angle else rotationNow()
        var blur = 0f; var dh = 0f; var ds = 0f; var dv = 0f
        if (!plain) {
            if (startTaper) {
                val t = min(1f, traveled / ext.startLengthPx)
                flow *= ext.startOpacity + (1f - ext.startOpacity) * t
            }
            if (ext.pressureOpacity > 0f) flow *= 1f - ext.pressureOpacity * (1f - pressure.coerceIn(0f, 1f))
            rot += Math.toRadians(ext.initialAngleDeg.toDouble()).toFloat() + ext.rotationFollow * dirAngle
            if (ext.hasJitter) {
                if (ext.jitterSize > 0f) r *= 1f - ext.jitterSize * rand01()
                if (ext.jitterOpacity > 0f) flow *= 1f - ext.jitterOpacity * rand01()
                if (ext.jitterAngle > 0f) rot += (rand01() * 2f - 1f) * ext.jitterAngle * Math.PI.toFloat()
                if (ext.jitterVertical > 0f) {
                    var o = (rand01() * 2f - 1f) * ext.jitterVertical * 2f * r
                    if (ext.jitterVerticalLimit) o = o.coerceIn(-r, r)
                    cx += -kotlin.math.sin(dirAngle) * o; cy += kotlin.math.cos(dirAngle) * o
                }
                if (ext.jitterHue > 0f) dh = (rand01() * 2f - 1f) * ext.jitterHue * 0.5f
                if (ext.jitterSaturation > 0f) ds = (rand01() * 2f - 1f) * ext.jitterSaturation
                if (ext.jitterBrightness > 0f) dv = (rand01() * 2f - 1f) * ext.jitterBrightness
                spacingK = if (ext.jitterSpacing > 0f) (1f + ext.jitterSpacing * (rand01() * 2f - 1f)).coerceAtLeast(0.2f) else 1f
            }
            r = r.coerceIn(max(0.5f, ext.minSizePx / 2f), max(0.5f, ext.maxSizePx / 2f))
            blur = (ext.blur + ext.pressureBlur * (1f - pressure.coerceIn(0f, 1f)) + speedB).coerceIn(0f, 1f)
        }
        if (params.pixelSnap) {
            val d = Math.round(2f * r).coerceAtLeast(1)
            r = d / 2f
            if (d % 2 == 1) { cx = kotlin.math.floor(cx) + 0.5f; cy = kotlin.math.floor(cy) + 0.5f } else { cx = Math.round(cx).toFloat(); cy = Math.round(cy).toFloat() }
        }
        if (aux) { dh = traveled; ds = pressure.coerceIn(0f, 1f) }   // 0.8.19: путь штриха и нажим для шейдера
        val o = n * STRIDE
        out[o] = cx; out[o + 1] = cy; out[o + 2] = r
        out[o + 3] = flow.coerceIn(0f, 1f)
        out[o + 4] = rot
        out[o + 5] = blur; out[o + 6] = dh; out[o + 7] = ds; out[o + 8] = dv
        if (n == 0 && pendingRot) {
            // доля угла направления в повороте первого штампа: по траектории (если не наклон пера) и «Поворот по штриху»
            firstRotK = (if (params.rotation == DabRotation.TRAJECTORY && !angle.isFinite()) 1f else 0f) +
                (if (!plain) ext.rotationFollow else 0f)
        }
        dist[n] = traveled
        n++
    }

    /**
     * Готовые штампы. При сужении конца отдаются только штампы дальше [BrushExtras.endLengthPx] от текущего конца
     * штриха (остальные ждут: им ещё может достаться спад); [final] - конец штриха: спад и все штампы.
     */
    private fun take(final: Boolean = false): FloatArray {
        if (pendingRot && !final) return NO_DABS   // 0.8.19: первый штамп ждёт направления штриха
        if (!endTaper) {
            if (n == 0) return NO_DABS
            val r = out.copyOf(n * STRIDE)
            n = 0
            return r
        }
        if (final) {
            val len = ext.endLengthPx
            if (traveled >= 1f) for (i in 0 until n) {
                val t = min(1f, (traveled - dist[i]) / len)
                val o = i * STRIDE
                out[o + 2] = max(0.5f, out[o + 2] * (ext.endThickness + (1f - ext.endThickness) * t))
                out[o + 3] = (out[o + 3] * (ext.endOpacity + (1f - ext.endOpacity) * t)).coerceIn(0f, 1f)
            }
            val r = densifyTail(out, n)
            n = 0
            return r
        }
        var k = 0
        while (k < n && dist[k] <= traveled - ext.endLengthPx) k++
        if (k == 0) return NO_DABS
        System.arraycopy(out, (k - 1) * STRIDE, lastOut, 0, STRIDE); hasLast = true
        val r = out.copyOf(k * STRIDE)
        System.arraycopy(out, k * STRIDE, out, 0, (n - k) * STRIDE)
        System.arraycopy(dist, k, dist, 0, n - k)
        n -= k
        return r
    }

    /**
     * 0.3.2: суженный конец штриха. Удержанные штампы стояли с шагом полной кисти, а после спада становились
     * маленькими - хвост распадался на точки. Между соседними штампами (и от последнего отданного) досеваются
     * промежуточные с шагом по меньшему радиусу; все поля штампа интерполируются, поворот берётся от ближнего.
     */
    private fun densifyTail(src: FloatArray, count: Int): FloatArray {
        if (count == 0) return NO_DABS
        var res = FloatArray(count * STRIDE * 2)
        var m = 0
        fun put(v: FloatArray, o: Int) {
            if ((m + 1) * STRIDE > res.size) res = res.copyOf(res.size * 2)
            System.arraycopy(v, o, res, m * STRIDE, STRIDE); m++
        }
        val tmp = FloatArray(STRIDE)
        var prev: FloatArray? = if (hasLast) lastOut else null
        var po = 0
        for (i in 0 until count) {
            val o = i * STRIDE
            val p = prev
            if (p != null) {
                val d = hypot(src[o] - p[po], src[o + 1] - p[po + 1])
                val step = stepFor(min(p[po + 2], src[o + 2]))
                if (d > step * 1.01f) {
                    val k = (ceil(d / step).toInt() - 1).coerceIn(0, 256)
                    for (j in 1..k) {
                        val u = j.toFloat() / (k + 1)
                        for (f in 0 until STRIDE) tmp[f] = p[po + f] + (src[o + f] - p[po + f]) * u
                        tmp[ROT] = if (u < 0.5f) p[po + ROT] else src[o + ROT]
                        put(tmp, 0)
                    }
                }
            }
            put(src, o)
            prev = src; po = o
        }
        return res.copyOf(m * STRIDE)
    }

    /** Радиус штампа с множителем наклона (не больше половины максимального размера кисти). */
    private fun radiusOf(pressure: Float, sk: Float): Float {
        val r = BrushMath.radiusAt(params, pressure)
        return if (sk == 1f) r else max(0.5f, min(BrushMath.MAX_SIZE / 2f, r * sk))
    }

    /**
     * 0.3.2: радиус штампа до разброса - нажим, наклон и скорость, сужение начала (Ink Pen и своя кисть) и пределы
     * «Мин./Макс. толщина». Раньше шаг считался по полному радиусу кисти: в суженном начале штампы были маленькими,
     * а шаг - как у полной кисти, и штрих начинался цепочкой точек; при «Макс. толщина» меньше размера кисти -
     * точками весь штрих. Теперь и штамп, и шаг до следующего считаются по одному радиусу.
     */
    private fun shapeRadius(pressure: Float, sk: Float): Float {
        var r = radiusOf(pressure, sk)
        if (params.taperPx > 0f) r = max(0.5f, r * (0.2f + 0.8f * min(1f, traveled / params.taperPx)))
        if (!plain) {
            if (startTaper) r *= ext.startThickness + (1f - ext.startThickness) * min(1f, traveled / ext.startLengthPx)
            r = r.coerceIn(max(0.5f, ext.minSizePx / 2f), max(0.5f, ext.maxSizePx / 2f))
        }
        return r
    }

    private fun stepAt(pressure: Float, sk: Float = 1f): Float {
        val r = shapeRadius(pressure, sk)
        return max(2f * r * BrushMath.effectiveSpacing(params.spacing, r) * spacingK, 1f)
    }

    /** Шаг между штампами радиуса [r] без разброса (досев штампов в суженном конце). */
    private fun stepFor(r: Float): Float = max(2f * r * BrushMath.effectiveSpacing(params.spacing, r), 1f)

    /** Первая точка штриха: сразу даёт штамп (тап рисует точку). [timeMs] - время точки (мс) для динамики скорости. */
    fun begin(x: Float, y: Float, pressure: Float, timeMs: Long = -1L): FloatArray {
        ctrl.clear(); residual = 0f; n = 0; started = true; traveled = 0f; dirAngle = 0f; hasLast = false
        speedK = 1f; speedFk = 1f; speedB = 0f; spacingK = 1f
        if (timeMs >= 0) speed.reset(timeMs)
        val first = pt(x, y, pressure)
        ctrl.add(first)
        pendingRot = holdFirst
        emit(x, y, first.p, first.s, first.f, first.a)
        return take()
    }

    /** Следующая точка касания (в том числе историческая); возвращает новые штампы (возможно, пустой массив). */
    fun add(x: Float, y: Float, pressure: Float, timeMs: Long = -1L): FloatArray {
        if (!started) return begin(x, y, pressure, timeMs)
        val last = ctrl.last()
        if (hypot(x - last.x, y - last.y) < 0.25f) return NO_DABS   // дребезг сенсора
        updateSpeed(x, y, timeMs)
        ctrl.add(pt(x, y, pressure))
        val k = ctrl.size
        if (k >= 3) {
            val p1 = ctrl[k - 3]; val p2 = ctrl[k - 2]; val p3 = ctrl[k - 1]
            val p0 = if (k >= 4) ctrl[k - 4] else Pt(2 * p1.x - p2.x, 2 * p1.y - p2.y, p1.p, p1.s, p1.f, p1.a)
            segment(p0, p1, p2, p3)
            if (ctrl.size > 4) ctrl.removeAt(0)
        }
        return take()
    }

    /** Конец штриха: дорисовывает последний сегмент (до последней точки). */
    fun end(): FloatArray {
        val k = ctrl.size
        if (started && k >= 2) {
            val p1 = ctrl[k - 2]; val p2 = ctrl[k - 1]
            val p0 = if (k >= 3) ctrl[k - 3] else Pt(2 * p1.x - p2.x, 2 * p1.y - p2.y, p1.p, p1.s, p1.f, p1.a)
            val p3 = Pt(2 * p2.x - p1.x, 2 * p2.y - p1.y, p2.p, p2.s, p2.f, p2.a)
            segment(p0, p1, p2, p3)
        }
        started = false
        ctrl.clear()
        pendingRot = false
        return take(final = true)
    }

    /** 0.8.19: первый штамп получает направление первого отрезка штриха (см. [holdFirst]). */
    private fun fixFirstRotation() {
        if (!pendingRot) return
        pendingRot = false
        if (n > 0 && firstRotK != 0f) out[ROT] += firstRotK * dirAngle
    }

    private fun segment(p0: Pt, p1: Pt, p2: Pt, p3: Pt) {
        val chord = hypot(p2.x - p1.x, p2.y - p1.y)
        if (chord < 1e-4f) return
        dirAngle = kotlin.math.atan2(p2.y - p1.y, p2.x - p1.x)
        fixFirstRotation()
        val minStep = min(stepAt(p1.p, p1.s), stepAt(p2.p, p2.s))
        val subs = ceil(chord / max(minStep * 0.5f, 0.5f)).toInt().coerceIn(1, 512)
        fun tt(t: Float, a: Pt, b: Pt) = t + max(hypot(b.x - a.x, b.y - a.y), 1e-4f).pow(0.5f)
        val t0 = 0f; val t1 = tt(t0, p0, p1); val t2 = tt(t1, p1, p2); val t3 = tt(t2, p2, p3)
        val mode = curve
        // B-сплайн начинает отрезок не в p1, а в своей точке (p0 + 4 p1 + p2) / 6 - там, где закончился прошлый отрезок
        var px = if (mode == StrokeCurve.STRONG) StrokeCurve.bspline(p0.x, p1.x, p2.x, p3.x, 0f) else p1.x
        var py = if (mode == StrokeCurve.STRONG) StrokeCurve.bspline(p0.y, p1.y, p2.y, p3.y, 0f) else p1.y
        var pp = p1.p; var ps = p1.s; var pf = p1.f
        val angle = if (p2.a.isFinite()) p2.a else p1.a
        for (i in 1..subs) {
            val u = i.toFloat() / subs
            val t = t1 + u * (t2 - t1)
            val cx: Float; val cy: Float
            when (mode) {
                StrokeCurve.OFF -> { cx = p1.x + (p2.x - p1.x) * u; cy = p1.y + (p2.y - p1.y) * u }
                StrokeCurve.STRONG -> { cx = StrokeCurve.bspline(p0.x, p1.x, p2.x, p3.x, u); cy = StrokeCurve.bspline(p0.y, p1.y, p2.y, p3.y, u) }
                else -> { cx = PathMath.cr(p0.x, p1.x, p2.x, p3.x, t0, t1, t2, t3, t); cy = PathMath.cr(p0.y, p1.y, p2.y, p3.y, t0, t1, t2, t3, t) }
            }
            val cp = p1.p + (p2.p - p1.p) * u
            val cs = p1.s + (p2.s - p1.s) * u
            val cf = p1.f + (p2.f - p1.f) * u
            var seg = hypot(cx - px, cy - py)
            // 0.8.19: направление - касательная кривой на этом подшаге, а не хорда между точками касания: поворот
            // штампа меняется плавно (раньше скачком на каждом событии пера - лесенка у сплющенных кистей и изломы
            // линий штриховки на изгибах). Без сглаживания (отрезки) касательная и есть хорда - угол не пересчитывается
            // (штрих тот же до бита, без лишнего atan2 на подшаг)
            if (mode != StrokeCurve.OFF && seg > 1e-4f) dirAngle = kotlin.math.atan2(cy - py, cx - px)
            while (seg > 1e-6f) {
                // 0.3.2: шаг считается один раз до штампа (по суженному радиусу); пройденный путь - точное расстояние
                // от прошлого штампа. Шаг меньше накопленного остатка (нажим ослаб) - штамп сразу, без шага назад.
                val need = max(0f, stepAt(pp, ps) - residual)  // сколько пройти до следующего штампа
                if (need > seg) break
                val f = need / seg
                px += (cx - px) * f; py += (cy - py) * f
                pp += (cp - pp) * f
                ps += (cs - ps) * f; pf += (cf - pf) * f
                traveled += residual + need
                emit(px, py, pp, ps, pf, angle)
                seg -= need
                residual = 0f
            }
            residual += seg
            px = cx; py = cy; pp = cp; ps = cs; pf = cf
        }
    }
}
