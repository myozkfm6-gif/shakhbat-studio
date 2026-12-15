package com.vibetoon.domain.anim

import kotlin.math.hypot

/**
 * Спринт 67: точный захват в редакторе кривой плавности (по отзыву планшетного аниматора).
 *
 * Почему раньше «цеплялись» соседние точки:
 *  - усики выбранного узла (красный In, синий Out) проверялись ПЕРВЫМИ с полным радиусом 26 dp: короткий усик лежит в
 *    нескольких dp от жёлтого узла, и касание прямо по жёлтому узлу хватало усик;
 *  - узел вставал прямо под палец (без учёта того, где его взяли) - при захвате краем точка прыгала;
 *  - долгое нажатие удаляло узел ещё до того, как палец поехал: удержание перед перетягиванием удаляло узел, а дальше
 *    тянулся СОСЕДНИЙ (номер выбранного узла уже указывал на другой).
 * Теперь: побеждает ближайшая к пальцу точка (узел или усик), касание внутри видимого круга выбранного узла - всегда
 * сам узел, при равенстве - узел; невыбранные узлы не перехватывают касание у ручек выбранного, если ручка ближе.
 * Сдвиг считается от точки захвата (без прыжка), удаление - только долгое нажатие БЕЗ движения и отпускание.
 * Координаты - экранные пиксели; чистые функции, unit-тесты.
 */
object CurveHit {
    enum class Kind { NODE, HANDLE_IN, HANDLE_OUT }
    data class Target(val kind: Kind, val index: Int)
    data class P(val x: Float, val y: Float)

    /**
     * [nodes] - узлы на экране, [sel] - выбранный узел, [handleIn]/[handleOut] - концы его усиков (null - усика нет:
     * у первого узла нет In, у последнего нет Out). [reach] - радиус захвата, [core] - радиус видимого круга узла.
     * null - мимо (касание идёт прокрутке окна).
     */
    fun pick(nodes: List<P>, sel: Int, handleIn: P?, handleOut: P?, touch: P, reach: Float, core: Float): Target? {
        if (nodes.isEmpty() || !touch.x.isFinite() || !touch.y.isFinite()) return null
        val s = sel.coerceIn(0, nodes.size - 1)
        // 1) палец на самом жёлтом круге - это узел, даже если под ним лежит короткий усик
        if (dist(nodes[s], touch) <= core) return Target(Kind.NODE, s)
        // 2) ближайший кандидат в радиусе; при равенстве - узел (список узлов идёт первым, сравнение строгое)
        var best: Target? = null
        var bd = reach
        for ((i, n) in nodes.withIndex()) {
            val d = dist(n, touch)
            if (d <= bd && (best == null || d < bd)) { bd = d; best = Target(Kind.NODE, i) }
        }
        handleIn?.let { h -> if (s > 0) { val d = dist(h, touch); if (d < bd) { bd = d; best = Target(Kind.HANDLE_IN, s) } } }
        handleOut?.let { h -> if (s < nodes.size - 1) { val d = dist(h, touch); if (d < bd) { bd = d; best = Target(Kind.HANDLE_OUT, s) } } }
        return best
    }

    /**
     * 0.4.1: какой узел выбран (его усики-стрелки In/Out видны) сразу при КАСАНИИ, а не после отпускания или сдвига:
     * палец на узле - этот узел, на усике - его узел, мимо - выбор не меняется. Раньше усики нового узла появлялись
     * только после отпускания / начала перетаскивания (иногда с заметной задержкой - казалось, что стрелка «догоняет»).
     */
    fun selectedOnDown(current: Int, hit: Target?): Int = hit?.index ?: current

    /** Ближайший узел в радиусе (для выбора тапом и удаления). -1 - мимо. */
    fun nodeAt(nodes: List<P>, touch: P, reach: Float): Int {
        var best = -1; var bd = reach
        for ((i, n) in nodes.withIndex()) { val d = dist(n, touch); if (d <= bd) { bd = d; best = i } }
        return best
    }

    /**
     * Новая кривая, когда цель [t] перенесена в точку графика ([x] - время 0..1, [y] - значение). Двигается только цель:
     * соседние узлы и их усики не меняются. Крайние узлы (0,0) и (1,1) не двигаются; узел не перепрыгивает соседей;
     * усики не выходят за соседние узлы по времени.
     */
    /**
     * 0.7.5: усики узла связаны (гладкий узел, как в Alight Motion): In и Out смотрят в противоположные стороны по одной
     * прямой. У узла-угла (усики под углом или нулевой длины) усики раздельные.
     */
    fun isLinked(n: CurveNode): Boolean {
        val li = hypot(n.inX, n.inY); val lo = hypot(n.outX, n.outY)
        if (li < 1e-4f || lo < 1e-4f) return false
        val cross = (n.inX * n.outY - n.inY * n.outX) / (li * lo)
        val dot = (n.inX * n.outX + n.inY * n.outY) / (li * lo)
        return dot < 0f && kotlin.math.abs(cross) < LINK_TOLERANCE
    }

    /**
     * Перетаскивание с режимом связанных усиков: при [linked] = true и гладком узле второй усик поворачивается вслед,
     * сохраняя свою длину (по времени не выходит за соседний узел). Узел-угол и крайние узлы двигаются как раньше.
     */
    fun drag(c: Curve, t: Target, x: Float, y: Float, linked: Boolean): Curve {
        val n0 = c.nodes.getOrNull(t.index) ?: return c
        val was = linked && t.kind != Kind.NODE && t.index > 0 && t.index < c.nodes.size - 1 && isLinked(n0)
        val moved = drag(c, t, x, y)
        if (!was || moved === c) return moved
        val idx = t.index
        val n = moved.nodes[idx]
        val prevGap = n.x - moved.nodes[idx - 1].x
        val nextGap = moved.nodes[idx + 1].x - n.x
        val out = if (t.kind == Kind.HANDLE_IN) {
            val li = hypot(n.inX, n.inY); val lo = hypot(n.outX, n.outY)
            if (li < 1e-5f) return moved
            var ox = -n.inX / li * lo; var oy = -n.inY / li * lo
            if (ox > nextGap && ox > 0f) { val k = nextGap / ox; ox *= k; oy *= k }
            n.copy(outX = ox.coerceAtLeast(0f), outY = oy)
        } else {
            val lo = hypot(n.outX, n.outY); val li = hypot(n.inX, n.inY)
            if (lo < 1e-5f) return moved
            var ix = -n.outX / lo * li; var iy = -n.outY / lo * li
            if (-ix > prevGap && ix < 0f) { val k = prevGap / -ix; ix *= k; iy *= k }
            n.copy(inX = ix.coerceAtMost(0f), inY = iy)
        }
        return moved.withNode(idx, out)
    }

    /** 0.7.5: «Сгладить» - усики узла по одной прямой (наклон между соседями), длина - треть до соседа. */
    fun smooth(c: Curve, i: Int): Curve {
        if (c.proc != null || i <= 0 || i >= c.nodes.size - 1) return c
        val a = c.nodes[i - 1]; val n = c.nodes[i]; val b = c.nodes[i + 1]
        val slope = (b.y - a.y) / (b.x - a.x).coerceAtLeast(1e-5f)
        val hi = (n.x - a.x) / 3f; val ho = (b.x - n.x) / 3f
        return c.withNode(i, n.copy(inX = -hi, inY = -slope * hi, outX = ho, outY = slope * ho))
    }

    /** 0.7.5: «Острый угол» - усики узла убраны: в узле излом (резкая смена движения). */
    fun corner(c: Curve, i: Int): Curve {
        if (c.proc != null || i < 0 || i >= c.nodes.size) return c
        val n = c.nodes[i]
        return c.withNode(i, n.copy(inX = 0f, inY = 0f, outX = 0f, outY = 0f))
    }

    /** 0.7.5: «Ровно» - усики горизонтальны (в узле значение замирает на миг: пик волны, вершина прыжка). */
    fun flat(c: Curve, i: Int): Curve {
        if (c.proc != null || i < 0 || i >= c.nodes.size) return c
        val n = c.nodes[i]
        val hi = if (i > 0) -(n.x - c.nodes[i - 1].x) / 3f else 0f
        val ho = if (i < c.nodes.size - 1) (c.nodes[i + 1].x - n.x) / 3f else 0f
        return c.withNode(i, n.copy(inX = hi, inY = 0f, outX = ho, outY = 0f))
    }

    const val LINK_TOLERANCE = 0.02f

    fun drag(c: Curve, t: Target, x: Float, y: Float): Curve {
        val n = c.nodes.getOrNull(t.index) ?: return c
        if (!x.isFinite() || !y.isFinite()) return c
        val idx = t.index
        val last = c.nodes.size - 1
        val cx = x.coerceIn(0f, 1f)
        val cy = y.coerceIn(-1f, 2f)
        val nn = when (t.kind) {
            Kind.NODE -> {
                if (idx == 0 || idx == last) return c
                val lo = c.nodes[idx - 1].x + 0.01f
                val hi = c.nodes[idx + 1].x - 0.01f
                if (lo > hi) return c
                n.copy(x = cx.coerceIn(lo, hi), y = cy)
            }
            Kind.HANDLE_IN -> {
                if (idx == 0) return c
                n.copy(inX = (cx - n.x).coerceIn(-(n.x - c.nodes[idx - 1].x), 0f), inY = cy - n.y)
            }
            Kind.HANDLE_OUT -> {
                if (idx == last) return c
                n.copy(outX = (cx - n.x).coerceIn(0f, c.nodes[idx + 1].x - n.x), outY = cy - n.y)
            }
        }
        return c.withNode(idx, nn)
    }

    /** Точка графика, где сейчас стоит цель (для переноса «от точки захвата», без прыжка под палец). */
    fun positionOf(c: Curve, t: Target): Pair<Float, Float>? {
        val n = c.nodes.getOrNull(t.index) ?: return null
        return when (t.kind) {
            Kind.NODE -> n.x to n.y
            Kind.HANDLE_IN -> (n.x + n.inX) to (n.y + n.inY)
            Kind.HANDLE_OUT -> (n.x + n.outX) to (n.y + n.outY)
        }
    }

    private fun dist(a: P, b: P) = hypot(a.x - b.x, a.y - b.y)
}
