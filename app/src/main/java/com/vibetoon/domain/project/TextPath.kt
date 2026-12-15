package com.vibetoon.domain.project

import com.vibetoon.domain.anim.PathLayerMath
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 0.6.3: единая модель пути для текста. Любая фигура (круг, овал, прямоугольник со скруглением, прямая, дуга или
 * нарисованный «Кистью пути» контур) превращается в ломаную [PathLayerMath.Path] с таблицей накопленной длины: положение
 * на пути нормировано по длине дуги (0..1 = 0..100 %), поэтому буквы идут с теми же интервалами, что и в прямой строке.
 *
 * Координаты - пиксели холста от центра текстового слоя (ось y вниз). Готовый путь кэшируется ([cached]) до смены
 * параметров фигуры: на Play и скраббинге считаются только точка и угол каждой буквы ([placeGlyph]) - без выделения
 * памяти и без перестройки контура.
 */
object TextPathMath {
    const val KIND_CIRCLE = 0
    const val KIND_OVAL = 1
    const val KIND_RECT = 2
    const val KIND_LINE = 3
    const val KIND_ARC = 4
    const val KIND_CUSTOM = 5
    val KINDS = listOf(KIND_CIRCLE, KIND_OVAL, KIND_RECT, KIND_LINE, KIND_ARC, KIND_CUSTOM)

    /** Предел размера фигуры (пиксели холста): дальше текстура всё равно уменьшится до MAX_SIDE. */
    const val MAX_DIM = 8000f
    private const val MIN_DIM = 8f

    fun closedKind(kind: Int, customClosed: Boolean) = when (kind) {
        KIND_CIRCLE, KIND_OVAL, KIND_RECT -> true
        KIND_CUSTOM -> customClosed
        else -> false
    }

    /**
     * Размер фигуры [w, h]: заданный в [TextFx.pathW]/[TextFx.pathH] или (0) подобранный по ширине строки [lineW] так,
     * чтобы текст занимал около 80 % длины замкнутого пути. [size] - кегль (нижняя граница, чтобы буквы не слипались).
     */
    fun dims(fx: TextFx, lineW: Float, size: Float): FloatArray {
        val lw = if (lineW.isFinite() && lineW > 0f) lineW else size * 4f
        val s = if (size.isFinite() && size > 0f) size else 48f
        val circle = max(lw / (0.8f * Math.PI.toFloat()), s * 2f)
        val auto = when (fx.pathKind) {
            KIND_CIRCLE -> floatArrayOf(circle, circle)
            KIND_OVAL -> floatArrayOf(circle * 1.35f, circle * 0.75f)
            KIND_RECT -> { val per = lw / 0.8f; val h = max(per / 5.2f, s * 1.5f); floatArrayOf(h * 1.6f, h) }
            KIND_LINE -> floatArrayOf(lw * 1.15f, 0f)
            KIND_ARC -> floatArrayOf(lw * 1.05f, lw * 0.3f)
            else -> floatArrayOf(lw, lw)
        }
        fun pick(v: Float, a: Float, allowNegative: Boolean = false): Float = when {
            !v.isFinite() || v == 0f -> a
            allowNegative -> v.coerceIn(-MAX_DIM, MAX_DIM)
            else -> abs(v).coerceIn(MIN_DIM, MAX_DIM)
        }
        val w = pick(fx.pathW, auto[0])
        val h = if (fx.pathKind == KIND_ARC) pick(fx.pathH, auto[1], allowNegative = true) else pick(fx.pathH, auto[1])
        return floatArrayOf(w, if (fx.pathKind == KIND_CIRCLE) w else h)
    }

    /** Ломаная фигуры [fx] (без кэша). null - путь вырожден (нарисованный путь не задан или слишком короткий). */
    fun build(fx: TextFx, lineW: Float, size: Float): PathLayerMath.Path? {
        val d = dims(fx, lineW, size)
        val w = d[0]; val h = d[1]
        var closed = closedKind(fx.pathKind, fx.pathClosed)
        var pts: FloatArray = when (fx.pathKind) {
            KIND_CIRCLE, KIND_OVAL -> ellipse(w / 2f, h / 2f)
            KIND_RECT -> roundRect(w, h, fx.pathCorner)
            KIND_LINE -> floatArrayOf(-w / 2f, 0f, w / 2f, 0f)
            KIND_ARC -> arc(w, h)
            else -> {
                val p = fx.pathPts
                if (p.size < 4 || p.any { !it.isFinite() }) return null
                closed = fx.pathClosed
                FloatArray(p.size - p.size % 2) { p[it] }
            }
        }
        if (fx.pathReverse) pts = reversed(pts, closed)
        val rot = fx.pathRot
        if (rot.isFinite() && rot % 360f != 0f) {
            val r = Math.toRadians(rot.toDouble()); val c = cos(r).toFloat(); val sn = sin(r).toFloat()
            for (k in 0 until pts.size / 2) {
                val x = pts[k * 2]; val y = pts[k * 2 + 1]
                pts[k * 2] = x * c - y * sn; pts[k * 2 + 1] = x * sn + y * c
            }
        }
        val path = PathLayerMath.Path(pts, closed && pts.size >= 6)
        return if (path.length > 1e-3f) path else null
    }

    // кэш готовых путей: фигура пересчитывается только при смене её параметров (сравнение полей; точки - по ссылке)
    private class Key(val kind: Int, val w: Float, val h: Float, val corner: Float, val rot: Float, val pts: List<Float>?,
                      val closed: Boolean, val reverse: Boolean, val lineW: Float, val size: Float) {
        fun same(o: Key) = kind == o.kind && w == o.w && h == o.h && corner == o.corner && rot == o.rot && pts === o.pts &&
            closed == o.closed && reverse == o.reverse && lineW == o.lineW && size == o.size
    }
    private const val MEMO = 16
    private val memoKeys = arrayOfNulls<Key>(MEMO)
    private val memoVals = arrayOfNulls<PathLayerMath.Path>(MEMO)
    private var memoNext = 0
    @Volatile var builds = 0
        private set

    /** Как [build], но та же фигура не пересчитывается (до [MEMO] разных путей). */
    @Synchronized
    fun cached(fx: TextFx, lineW: Float, size: Float): PathLayerMath.Path? {
        val lw = floor(lineW * 2f) / 2f   // ширина строки до 0.5 px: дрожание измерения не сбрасывает кэш
        val key = Key(fx.pathKind, fx.pathW, fx.pathH, fx.pathCorner, fx.pathRot, if (fx.pathKind == KIND_CUSTOM) fx.pathPts else null,
            fx.pathClosed, fx.pathReverse, if (fx.pathW == 0f || fx.pathH == 0f) lw else 0f, if (fx.pathW == 0f || fx.pathH == 0f) size else 0f)
        for (i in 0 until MEMO) { val k = memoKeys[i]; if (k != null && k.same(key)) return memoVals[i] }
        builds++
        val p = build(fx, lw, size)
        memoKeys[memoNext] = key; memoVals[memoNext] = p
        memoNext = (memoNext + 1) % MEMO
        return p
    }

    private fun ellipse(rx: Float, ry: Float, n: Int = 96): FloatArray = FloatArray(n * 2) { k ->
        val a = (k / 2) * 2.0 * Math.PI / n - Math.PI / 2   // старт сверху, по часовой (ось y вниз)
        if (k % 2 == 0) (rx * cos(a)).toFloat() else (ry * sin(a)).toFloat()
    }

    /** Прямоугольник w×h со скруглением [corner] (0..1), от середины верхней стороны по часовой. */
    private fun roundRect(w: Float, h: Float, corner: Float): FloatArray {
        val hw = w / 2f; val hh = h / 2f
        val r = (if (corner.isFinite()) corner.coerceIn(0f, 1f) else 0f) * min(hw, hh)
        val out = ArrayList<Float>(80)
        out += 0f; out += -hh
        // углы: правый верхний, правый нижний, левый нижний, левый верхний (центр дуги и начальный угол)
        val corners = arrayOf(floatArrayOf(hw - r, -hh + r, -90f), floatArrayOf(hw - r, hh - r, 0f), floatArrayOf(-hw + r, hh - r, 90f), floatArrayOf(-hw + r, -hh + r, 180f))
        for (c in corners) {
            if (r <= 0.01f) { out += c[0]; out += c[1]; continue }   // острый угол - одна вершина
            for (s in 0..8) {
                val a = Math.toRadians((c[2] + 90f * s / 8f).toDouble())
                out += c[0] + r * cos(a).toFloat(); out += c[1] + r * sin(a).toFloat()
            }
        }
        return out.toFloatArray()
    }

    /** Дуга окружности с хордой [w] и прогибом [h] (больше 0 - вверх, меньше 0 - вниз), слева направо. */
    private fun arc(w: Float, h: Float, n: Int = 48): FloatArray {
        val hw = w / 2f
        if (abs(h) < 0.5f) return floatArrayOf(-hw, 0f, hw, 0f)
        val a = abs(h)
        val r = (hw * hw + a * a) / (2f * a)
        val cy = r - a   // центр окружности (вверх - отрицательный y): вершина дуги в (0, -a)
        val t1 = atan2(-cy, hw)
        var t0 = atan2(-cy, -hw)
        while (t0 >= t1) t0 -= (2 * Math.PI).toFloat()   // по часовой (рост угла при оси y вниз) от левого конца к правому через верх
        val sign = if (h > 0f) 1f else -1f
        return FloatArray((n + 1) * 2) { k ->
            val ang = t0 + (t1 - t0) * (k / 2) / n
            if (k % 2 == 0) r * cos(ang) else sign * (cy + r * sin(ang))
        }
    }

    /** Обратный порядок точек; у замкнутого пути первая точка остаётся первой. */
    private fun reversed(p: FloatArray, closed: Boolean): FloatArray {
        val n = p.size / 2
        val out = FloatArray(n * 2)
        for (k in 0 until n) {
            val src = if (closed) (n - k) % n else n - 1 - k
            out[k * 2] = p[src * 2]; out[k * 2 + 1] = p[src * 2 + 1]
        }
        return out
    }

    /** Точка пути на расстоянии [d] (пиксели вдоль пути) в out[0], out[1]. Замкнутый - по кругу, открытый - false за концами. */
    fun pointAt(path: PathLayerMath.Path, d: Float, out: FloatArray): Boolean {
        val n = path.count
        val len = path.length
        if (n < 2 || len <= 0f || !d.isFinite()) return false
        var dist = d
        if (path.closed) { dist -= floor(dist / len) * len } else if (dist < -0.01f || dist > len + 0.01f) return false
        dist = dist.coerceIn(0f, len)
        val cum = path.cum
        var i = java.util.Arrays.binarySearch(cum, dist).let { if (it >= 0) it else -it - 2 }
        i = i.coerceIn(0, cum.size - 2)
        val a = i; val b = (i + 1) % n
        val seg = cum[i + 1] - cum[i]
        val t = if (seg <= 1e-6f) 0f else ((dist - cum[i]) / seg).coerceIn(0f, 1f)
        out[0] = path.pts[a * 2] + (path.pts[b * 2] - path.pts[a * 2]) * t
        out[1] = path.pts[a * 2 + 1] + (path.pts[b * 2 + 1] - path.pts[a * 2 + 1]) * t
        return true
    }

    /**
     * Угол касательной в точке [d], сглаженный по окну ±[window] (хорда, а не отрезок ломаной): на углах прямоугольника
     * и на вершинах нарисованного пути буквы поворачиваются плавно, а не прыгают. У открытого пути окно не выходит за концы.
     */
    fun angleAt(path: PathLayerMath.Path, d: Float, window: Float, tmp: FloatArray): Float {
        val len = path.length
        val w = window.coerceIn(0.5f, max(0.5f, len / 4f))
        var a = d - w; var b = d + w
        if (!path.closed) { a = a.coerceIn(0f, len); b = b.coerceIn(0f, len); if (b - a < 1e-3f) { a = (d - 0.5f).coerceIn(0f, len); b = (a + 1f).coerceAtMost(len) } }
        if (!pointAt(path, a, tmp)) return 0f
        val x0 = tmp[0]; val y0 = tmp[1]
        if (!pointAt(path, b, tmp)) return 0f
        return atan2(tmp[1] - y0, tmp[0] - x0)
    }

    /** Положение строки на пути в процентах на момент [t] секунд: ключевое смещение + скорость. */
    fun positionPercent(fx: TextFx, t: Float): Float {
        val speed = if (fx.pathSpeed.isFinite()) fx.pathSpeed else 0f
        val off = if (fx.pathOffset.isFinite()) fx.pathOffset else 0f
        return off + speed * (if (t.isFinite()) t else 0f)
    }

    /** Начало строки шириной [lineW] на пути длиной [len] (пиксели) с учётом точки привязки. */
    fun lineStart(fx: TextFx, len: Float, lineW: Float, t: Float): Float {
        val pos = positionPercent(fx, t) / 100f * len
        return when (fx.pathAnchor) {
            TextFx.ANCHOR_START -> pos
            TextFx.ANCHOR_END -> pos - lineW
            else -> pos - lineW / 2f
        }
    }

    /**
     * Положение буквы: центр буквы на [along] пикселей от начала строки (ширина строки [lineW], начало строки на пути
     * [start]), строка [lineShift] пикселей поперёк пути (следующие строки - внутрь). out = [x, y, угол в радианах].
     * false - буква за концом открытого пути (не рисуется: текст «въезжает» и «уезжает» с концов).
     * [tmp] - рабочий массив из 2 чисел (без выделения памяти на каждый кадр).
     */
    fun placeGlyph(path: PathLayerMath.Path, fx: TextFx, start: Float, along: Float, lineW: Float, lineShift: Float,
                   window: Float, out: FloatArray, tmp: FloatArray): Boolean {
        val perChar = fx.pathPerChar
        val d = if (perChar) start + along else start + lineW / 2f
        if (!pointAt(path, d, tmp)) return false
        val px = tmp[0]; val py = tmp[1]
        val tan = angleAt(path, d, if (perChar) window else max(window, lineW / 4f), tmp)
        val rot = if (fx.pathTangent) tan else 0f
        val c = cos(rot); val s = sin(rot)
        val dx = if (perChar) 0f else along - lineW / 2f   // блок: буквы по прямой через точку пути
        out[0] = px + dx * c - lineShift * s
        out[1] = py + dx * s + lineShift * c
        out[2] = rot
        return true
    }

    /** Самая дальняя от центра точка пути по x и по y: блок текста симметричен относительно центра слоя (центр не едет). */
    fun extent(path: PathLayerMath.Path): FloatArray {
        var mx = 0f; var my = 0f
        for (k in 0 until path.count) { mx = max(mx, abs(path.pts[k * 2])); my = max(my, abs(path.pts[k * 2 + 1])) }
        return floatArrayOf(mx, my)
    }

    /**
     * «Кисть пути»: точки жеста (x0,y0,…) -> гладкий путь. Близкие точки отбрасываются (дрожание пальца и стилуса),
     * ломаная упрощается и сглаживается (Чайкин), чтобы буквы на пути не дёргались. Если конец жеста рядом с началом,
     * путь замыкается. null - слишком короткий жест. Возвращает точки и признак замкнутости.
     */
    fun smoothStroke(pts: List<Float>, minLength: Float = 24f, maxPoints: Int = 400): Pair<List<Float>, Boolean>? {
        if (pts.size < 4 || pts.any { !it.isFinite() }) return null
        val filtered = ArrayList<Float>(pts.size)
        filtered += pts[0]; filtered += pts[1]
        for (k in 1 until pts.size / 2) {
            val x = pts[k * 2]; val y = pts[k * 2 + 1]
            if (kotlin.math.hypot(x - filtered[filtered.size - 2], y - filtered[filtered.size - 1]) >= 3f) { filtered += x; filtered += y }
        }
        if (filtered.size < 4) return null
        var s: List<Float> = com.vibetoon.domain.vector.VectorMath.simplify(filtered, 4f)
        val raw = PathLayerMath.Path(s.toFloatArray(), false)
        if (raw.length < minLength) return null
        val gap = kotlin.math.hypot(s[0] - s[s.size - 2], s[1] - s[s.size - 1])
        val closed = s.size >= 8 && gap < max(24f, raw.length * 0.08f)
        if (closed) s = s.dropLast(2)   // последняя точка совпадает с первой
        repeat(3) { s = chaikin(s, closed) }
        while (s.size / 2 > maxPoints) s = s.filterIndexed { i, _ -> (i / 2) % 2 == 0 || i >= s.size - 2 }
        return s to closed
    }

    private fun chaikin(p: List<Float>, closed: Boolean): List<Float> {
        val n = p.size / 2
        if (n < 3) return p
        val out = ArrayList<Float>(p.size * 2)
        if (!closed) { out += p[0]; out += p[1] }
        val segs = if (closed) n else n - 1
        for (i in 0 until segs) {
            val j = (i + 1) % n
            val x0 = p[i * 2]; val y0 = p[i * 2 + 1]; val x1 = p[j * 2]; val y1 = p[j * 2 + 1]
            out += 0.75f * x0 + 0.25f * x1; out += 0.75f * y0 + 0.25f * y1
            out += 0.25f * x0 + 0.75f * x1; out += 0.25f * y0 + 0.75f * y1
        }
        if (!closed) { out += p[p.size - 2]; out += p[p.size - 1] }
        return out
    }
}
