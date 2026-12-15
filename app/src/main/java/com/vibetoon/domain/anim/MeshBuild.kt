package com.vibetoon.domain.anim

/**
 * 0.6.1: черновик ручной сетки - точки и рёбра, которые художник ставит сам (как «Редактировать сетку вручную» в
 * Live2D). Координаты точек - доли слоя (u, v) в ИСХОДНОЙ форме рисунка (без деформации). Рёбра - пары индексов
 * (a < b), не пересекаются и не проходят через чужие точки (это держит [MeshBuild] при каждой правке).
 *
 * [src] - для каждой точки индекс вершины сетки, из которой она взята (-1 - новая точка), [srcUv] - положение той
 * вершины в момент взятия: по нему при «Автозаполнении» проверяется, что сетка с тех пор не менялась другими
 * инструментами (иначе ключи и смещения вершины не переносятся на чужую вершину). [last] - конец текущей линии
 * (следующий тап продолжает её), -1 - линии нет. [cell] - рисунок покадрового слоя, которому принадлежит черновик
 * (как сетка, см. MeshScope). [changed] - черновик отличается от сетки, из которой был взят.
 */
class MeshDraft(
    val pts: FloatArray,
    val edges: IntArray,
    val src: IntArray,
    val srcUv: FloatArray,
    val last: Int = -1,
    val cell: String? = null,
    val changed: Boolean = false
) {
    val count: Int get() = pts.size / 2
    val edgeCount: Int get() = edges.size / 2
    fun u(k: Int) = pts[k * 2]
    fun v(k: Int) = pts[k * 2 + 1]

    fun edgeIndex(a: Int, b: Int): Int {
        for (e in 0 until edgeCount) {
            val p = edges[e * 2]; val q = edges[e * 2 + 1]
            if ((p == a && q == b) || (p == b && q == a)) return e
        }
        return -1
    }

    fun hasEdge(a: Int, b: Int): Boolean = edgeIndex(a, b) >= 0

    fun copy(
        pts: FloatArray = this.pts, edges: IntArray = this.edges, src: IntArray = this.src, srcUv: FloatArray = this.srcUv,
        last: Int = this.last, cell: String? = this.cell, changed: Boolean = this.changed
    ) = MeshDraft(pts, edges, src, srcUv, last, cell, changed)
}

/**
 * 0.6.1: ручное построение сетки по точкам и линиям и «Автозаполнение» (триангуляция внутри обведённого контура).
 *
 *  - тап по пустому месту ставит точку и соединяет её ребром с концом текущей линии; тап по точке продолжает линию до
 *    неё (так контур замыкается) или начинает линию от неё; тап по ребру ставит на нём точку (ребро делится);
 *  - ребро, которое пересекло бы другое ребро или прошло бы через точку, не ставится (сетка без самопересечений);
 *  - [fill]: ограниченная триангуляция Делоне (все рёбра черновика остаются рёбрами сетки) только в областях,
 *    отрезанных рёбрами от внешней стороны - внутренние рёбра и вложенные контуры заполняются, точки и линии
 *    снаружи замкнутого контура в сетку не входят. Треугольники нулевой площади не создаются.
 *
 * Расчёты - в пикселях слоя (w x h), чтобы углы и расстояния не искажались у неквадратного слоя. Чистая логика.
 */
object MeshBuild {
    /** Точки ближе этого (пиксели слоя) - одна точка: новая не ставится. */
    const val MIN_GAP_PX = 3f
    /** Точка ближе этого к ребру лежит на нём (тап делит ребро, перемещение на ребро отклоняется). */
    const val ON_EDGE_PX = 1f
    const val MAX_POINTS = MeshMath.MAX_VERTS
    /** Внутренние точки «Автозаполнения» не ближе этой доли шага к рёбрам и точкам. */
    const val INTERIOR_GAP = 0.55f

    enum class Code { ADDED, CONNECTED, SELECTED, DESELECTED, SPLIT, REMOVED_POINT, REMOVED_EDGE, MOVED, LINE_ENDED, CROSSES, TOO_CLOSE, LIMIT, NOTHING }

    /** Итог правки: черновик (тот же объект, если ничего не изменилось) и что произошло. */
    class Step(val draft: MeshDraft, val code: Code) {
        /** Изменились точки или рёбра (нужна запись в истории Undo). */
        val edited: Boolean get() = code in EDITS
    }

    private val EDITS = setOf(Code.ADDED, Code.CONNECTED, Code.SPLIT, Code.REMOVED_POINT, Code.REMOVED_EDGE, Code.MOVED)

    enum class FillError { TOO_FEW, NOT_CLOSED, BAD_SHAPE }

    /**
     * Сетка «Автозаполнения»: [fromDraft] - для каждой вершины сетки индекс точки черновика (-1 - внутренняя точка,
     * добавленная заполнением); [dropped] - точек черновика вне замкнутых контуров; [added] - внутренних точек.
     */
    class Filled(val mesh: Mesh, val fromDraft: IntArray, val dropped: Int, val added: Int)

    class FillResult(val filled: Filled?, val error: FillError?)

    // ------------------------------------------------------------------ создание

    fun empty(cell: String? = null) = MeshDraft(FloatArray(0), IntArray(0), IntArray(0), FloatArray(0), -1, cell, false)

    /** Черновик из готовой сетки: все вершины - точки, все рёбра треугольников - рёбра (заполнение вернёт ту же сетку). */
    fun fromMesh(mesh: Mesh, cell: String? = null): MeshDraft {
        val seen = HashSet<Long>()
        val e = ArrayList<Int>()
        for (t in 0 until mesh.tris.size / 3) for (i in 0 until 3) {
            val a = mesh.tris[t * 3 + i]; val b = mesh.tris[t * 3 + (i + 1) % 3]
            if (a == b) continue
            if (seen.add(key(a, b))) { e.add(minOf(a, b)); e.add(maxOf(a, b)) }
        }
        return MeshDraft(mesh.verts.copyOf(), e.toIntArray(), IntArray(mesh.count) { it }, mesh.verts.copyOf(), -1, cell, false)
    }

    // ------------------------------------------------------------------ попадание (координаты экрана или любые)

    /** Ближайшая точка [points] (x, y подряд) к (x, y) в радиусе [max] или -1. */
    fun nearest(points: FloatArray, x: Float, y: Float, max: Float): Int {
        var best = -1; var bd = max * max
        for (k in 0 until points.size / 2) {
            val dx = points[k * 2] - x; val dy = points[k * 2 + 1] - y
            val d = dx * dx + dy * dy
            if (d <= bd) { bd = d; best = k }
        }
        return best
    }

    /** Ближайшее ребро ([edges] - пары индексов [points]) к (x, y) в радиусе [max] или -1 (рядом с концами - не ребро). */
    fun nearestEdge(points: FloatArray, edges: IntArray, x: Float, y: Float, max: Float): Int {
        var best = -1; var bd = max.toDouble()
        for (e in 0 until edges.size / 2) {
            val a = edges[e * 2]; val b = edges[e * 2 + 1]
            if (a * 2 + 1 >= points.size || b * 2 + 1 >= points.size) continue
            val (d, t) = segDist(x.toDouble(), y.toDouble(), points[a * 2].toDouble(), points[a * 2 + 1].toDouble(), points[b * 2].toDouble(), points[b * 2 + 1].toDouble())
            if (t <= 0.0 || t >= 1.0) continue
            if (d <= bd) { bd = d; best = e }
        }
        return best
    }

    // ------------------------------------------------------------------ правки

    /**
     * Тап инструментом «Точки и линии» в точке (u, v). [hitPoint] / [hitEdge] - точка или ребро под пальцем (по экрану,
     * с запасом на палец), -1 - нет. Возвращает новый черновик или прежний с причиной отказа.
     */
    fun tap(d: MeshDraft, u: Float, v: Float, w: Float, h: Float, hitPoint: Int = -1, hitEdge: Int = -1): Step {
        val uc = clampUv(u); val vc = clampUv(v)
        if (hitPoint in 0 until d.count) return tapPoint(d, hitPoint, w, h)
        if (hitEdge in 0 until d.edgeCount) return split(d, hitEdge, uc, vc, w, h)
        // точка почти на ребре - это тап по ребру (точка встаёт на ребро, а не рядом с ним)
        val onEdge = edgeUnder(d, uc * w, vc * h, ON_EDGE_PX.toDouble(), -1, w, h)
        if (onEdge >= 0) return split(d, onEdge, uc, vc, w, h)
        if (d.count >= MAX_POINTS) return Step(d, Code.LIMIT)
        if (closePoint(d, uc * w, vc * h, -1, w, h) >= 0) return Step(d, Code.TOO_CLOSE)
        val n = d.count
        val withPoint = d.copy(pts = d.pts + floatArrayOf(uc, vc), src = d.src + -1, srcUv = d.srcUv + floatArrayOf(Float.NaN, Float.NaN))
        val l = d.last
        if (l in 0 until d.count) {
            if (!edgeOk(withPoint, l, n, w, h)) return Step(d, Code.CROSSES)
            return Step(withEdge(withPoint, l, n).copy(last = n, changed = true), Code.ADDED)
        }
        return Step(withPoint.copy(last = n, changed = true), Code.ADDED)
    }

    private fun tapPoint(d: MeshDraft, k: Int, w: Float, h: Float): Step {
        val l = d.last
        if (l !in 0 until d.count) return Step(d.copy(last = k), Code.SELECTED)
        if (l == k) return Step(d.copy(last = -1), Code.DESELECTED)
        if (d.hasEdge(l, k)) return Step(d.copy(last = k), Code.SELECTED)
        if (!edgeOk(d, l, k, w, h)) return Step(d, Code.CROSSES)
        return Step(withEdge(d, l, k).copy(last = k, changed = true), Code.CONNECTED)
    }

    /** Точка на ребре [e] в проекции (u, v): ребро делится на два, линия продолжается до новой точки. */
    private fun split(d: MeshDraft, e: Int, u: Float, v: Float, w: Float, h: Float): Step {
        val a = d.edges[e * 2]; val b = d.edges[e * 2 + 1]
        val ax = d.u(a) * w.toDouble(); val ay = d.v(a) * h.toDouble()
        val bx = d.u(b) * w.toDouble(); val by = d.v(b) * h.toDouble()
        val (_, t0) = segDist(u * w.toDouble(), v * h.toDouble(), ax, ay, bx, by)
        val t = t0.coerceIn(0.0, 1.0)
        val px = ax + (bx - ax) * t; val py = ay + (by - ay) * t
        // у самого конца ребра - это тап по его точке
        if (Math.hypot(px - ax, py - ay) < MIN_GAP_PX) return tapPoint(d, a, w, h)
        if (Math.hypot(px - bx, py - by) < MIN_GAP_PX) return tapPoint(d, b, w, h)
        if (d.count >= MAX_POINTS) return Step(d, Code.LIMIT)
        if (closePoint(d, px.toFloat(), py.toFloat(), -1, w, h) >= 0) return Step(d, Code.TOO_CLOSE)
        val n = d.count
        val ne = ArrayList<Int>(d.edges.size + 4)
        for (i in 0 until d.edgeCount) if (i != e) { ne.add(d.edges[i * 2]); ne.add(d.edges[i * 2 + 1]) }
        ne.add(minOf(a, n)); ne.add(maxOf(a, n)); ne.add(minOf(b, n)); ne.add(maxOf(b, n))
        var nd = d.copy(
            pts = d.pts + floatArrayOf((px / w).toFloat(), (py / h).toFloat()), edges = ne.toIntArray(),
            src = d.src + -1, srcUv = d.srcUv + floatArrayOf(Float.NaN, Float.NaN), changed = true
        )
        val l = d.last
        if (l in 0 until d.count && l != a && l != b) {
            if (!edgeOk(nd, l, n, w, h)) return Step(d, Code.CROSSES)
            nd = withEdge(nd, l, n)
        }
        return Step(nd.copy(last = n), Code.SPLIT)
    }

    /** Режим «Удаление»: тап по точке убирает её с рёбрами, по ребру - только ребро. */
    fun removeAt(d: MeshDraft, hitPoint: Int, hitEdge: Int): Step {
        if (hitPoint in 0 until d.count) return Step(removePoint(d, hitPoint), Code.REMOVED_POINT)
        if (hitEdge in 0 until d.edgeCount) {
            val ne = IntArray(d.edges.size - 2)
            var j = 0
            for (i in 0 until d.edgeCount) if (i != hitEdge) { ne[j++] = d.edges[i * 2]; ne[j++] = d.edges[i * 2 + 1] }
            return Step(d.copy(edges = ne, changed = true), Code.REMOVED_EDGE)
        }
        return Step(d, Code.NOTHING)
    }

    fun removePoint(d: MeshDraft, k: Int): MeshDraft {
        if (k !in 0 until d.count) return d
        val n = d.count
        val pts = FloatArray((n - 1) * 2); val src = IntArray(n - 1); val suv = FloatArray((n - 1) * 2)
        var j = 0
        for (i in 0 until n) if (i != k) {
            pts[j * 2] = d.pts[i * 2]; pts[j * 2 + 1] = d.pts[i * 2 + 1]
            src[j] = d.src[i]; suv[j * 2] = d.srcUv[i * 2]; suv[j * 2 + 1] = d.srcUv[i * 2 + 1]
            j++
        }
        fun re(i: Int) = if (i > k) i - 1 else i
        val ne = ArrayList<Int>(d.edges.size)
        for (e in 0 until d.edgeCount) {
            val a = d.edges[e * 2]; val b = d.edges[e * 2 + 1]
            if (a == k || b == k) continue
            ne.add(re(a)); ne.add(re(b))
        }
        val last = if (d.last == k) -1 else if (d.last > k) d.last - 1 else d.last
        return MeshDraft(pts, ne.toIntArray(), src, suv, last, d.cell, true)
    }

    /**
     * Перетаскивание точки [k] в (u, v) (исходная форма - привязка UV к рисунку меняется). Положение, при котором ребро
     * пересекло бы другое, точка легла бы на чужое ребро или на другую точку, отклоняется - точка остаётся прежней.
     */
    fun move(d: MeshDraft, k: Int, u: Float, v: Float, w: Float, h: Float): Step {
        if (k !in 0 until d.count) return Step(d, Code.NOTHING)
        val uc = clampUv(u); val vc = clampUv(v)
        if (uc == d.u(k) && vc == d.v(k)) return Step(d, Code.NOTHING)
        val pts = d.pts.copyOf(); pts[k * 2] = uc; pts[k * 2 + 1] = vc
        val nd = d.copy(pts = pts, changed = true)
        if (closePoint(nd, uc * w, vc * h, k, w, h) >= 0) return Step(d, Code.TOO_CLOSE)
        if (edgeUnder(nd, uc * w, vc * h, ON_EDGE_PX.toDouble(), k, w, h) >= 0) return Step(d, Code.CROSSES)
        for (e in 0 until nd.edgeCount) {
            val a = nd.edges[e * 2]; val b = nd.edges[e * 2 + 1]
            if (a != k && b != k) continue
            if (!edgeOk(nd, a, b, w, h, skipSelf = e)) return Step(d, Code.CROSSES)
        }
        return Step(nd, Code.MOVED)
    }

    /** «Новая линия»: следующий тап начинает линию заново (без ребра от последней точки). */
    fun endLine(d: MeshDraft): Step = if (d.last < 0) Step(d, Code.NOTHING) else Step(d.copy(last = -1), Code.LINE_ENDED)

    // ------------------------------------------------------------------ проверки

    /** Пары пересекающихся рёбер и точек на чужих рёбрах (0 - черновик корректен). */
    fun problems(d: MeshDraft, w: Float, h: Float): Int {
        var n = 0
        for (e in 0 until d.edgeCount) {
            val a = d.edges[e * 2]; val b = d.edges[e * 2 + 1]
            val ax = d.u(a) * w.toDouble(); val ay = d.v(a) * h.toDouble(); val bx = d.u(b) * w.toDouble(); val by = d.v(b) * h.toDouble()
            for (f in e + 1 until d.edgeCount) {
                val p = d.edges[f * 2]; val q = d.edges[f * 2 + 1]
                if (p == a || p == b || q == a || q == b) continue
                if (properCross(ax, ay, bx, by, d.u(p) * w.toDouble(), d.v(p) * h.toDouble(), d.u(q) * w.toDouble(), d.v(q) * h.toDouble())) n++
            }
            for (k in 0 until d.count) {
                if (k == a || k == b) continue
                if (onInterior(d.u(k) * w.toDouble(), d.v(k) * h.toDouble(), ax, ay, bx, by, ON_EDGE_PX.toDouble() * 0.5)) n++
            }
        }
        return n
    }

    /**
     * Замкнут ли хоть один контур (у «Автозаполнения» будет что заполнить). У рёбер без пересечений и без точек на чужих
     * рёбрах любой цикл ограничивает область ненулевой площади, поэтому достаточно найти цикл (система непересекающихся
     * множеств, O(рёбер)) - проверка дешёвая и подходит для подсказки на каждом обновлении экрана.
     */
    fun closed(d: MeshDraft): Boolean {
        if (d.count < 3 || d.edgeCount < 3) return false
        val parent = IntArray(d.count) { it }
        fun root(x: Int): Int { var r = x; while (parent[r] != r) { parent[r] = parent[parent[r]]; r = parent[r] }; return r }
        for (e in 0 until d.edgeCount) {
            val a = root(d.edges[e * 2]); val b = root(d.edges[e * 2 + 1])
            if (a == b) return true
            parent[a] = b
        }
        return false
    }

    // ------------------------------------------------------------------ «Автозаполнение»

    /**
     * Сетка из черновика: треугольники внутри замкнутых контуров, все рёбра черновика сохраняются. [interior] -
     * добавить внутренние точки (шаг - медиана длины рёбер), чтобы длинные узкие треугольники не тянулись через всю
     * форму. Точки черновика сохраняют порядок; в сетку входят только точки внутри или на контуре.
     */
    fun fill(d: MeshDraft, w: Float, h: Float, interior: Boolean): FillResult {
        if (d.count < 3) return FillResult(null, FillError.TOO_FEW)
        if (d.edgeCount < 3) return FillResult(null, FillError.NOT_CLOSED)
        if (problems(d, w, h) > 0) return FillResult(null, FillError.BAD_SHAPE)
        val base = insideTriangles(d.pts, d.edges, w, h) ?: return FillResult(null, FillError.BAD_SHAPE)
        if (base.isEmpty()) return FillResult(null, FillError.NOT_CLOSED)
        var pts = d.pts
        var tris = base
        if (interior) {
            val extra = interiorPoints(d.pts, d.edges, base, w, h)
            if (extra.isNotEmpty()) {
                val all = d.pts + extra
                insideTriangles(all, d.edges, w, h)?.takeIf { it.isNotEmpty() }?.let { pts = all; tris = it }
            }
        }
        val total = pts.size / 2
        val used = BooleanArray(total)
        for (i in tris) used[i] = true
        val map = IntArray(total) { -1 }
        var n = 0
        for (i in 0 until total) if (used[i]) map[i] = n++
        val verts = FloatArray(n * 2)
        val from = IntArray(n)
        for (i in 0 until total) if (map[i] >= 0) {
            verts[map[i] * 2] = pts[i * 2]; verts[map[i] * 2 + 1] = pts[i * 2 + 1]
            from[map[i]] = if (i < d.count) i else -1
        }
        val out = IntArray(tris.size) { map[tris[it]] }
        var dropped = 0
        for (i in 0 until d.count) if (!used[i]) dropped++
        var added = 0
        for (i in d.count until total) if (used[i]) added++
        return FillResult(Filled(Mesh(verts, out), from, dropped, added), null)
    }

    /**
     * Перенос ключей и смещений: старый индекс вершины [cur] -> новый индекс в сетке заполнения (-1 - вершины больше
     * нет или точка не из этой сетки). Точка черновика считается той же вершиной, только если вершина [cur] с тех пор
     * стоит там же, где была при взятии ([MeshDraft.srcUv]).
     */
    fun carryMap(d: MeshDraft, filled: Filled, cur: Mesh?): IntArray {
        if (cur == null) return IntArray(0)
        val map = IntArray(cur.count) { -1 }
        for (j in filled.fromDraft.indices) {
            val di = filled.fromDraft[j]
            if (di < 0 || di >= d.count) continue
            val s = d.src[di]
            if (s !in 0 until cur.count || map[s] >= 0) continue
            if (cur.u(s) != d.srcUv[di * 2] || cur.v(s) != d.srcUv[di * 2 + 1]) continue
            map[s] = j
        }
        return map
    }

    /**
     * Значение поля [values] (2 числа на вершину [old]) в точке (u, v) исходной формы - барицентрически по треугольнику
     * старой сетки; null - точка вне старой сетки. Так новая вершина получает форму привязки соседей.
     */
    fun interpolate(old: Mesh, values: FloatArray, u: Float, v: Float): FloatArray? {
        if (values.size < old.count * 2) return null
        for (t in 0 until old.tris.size / 3) {
            val a = old.tris[t * 3]; val b = old.tris[t * 3 + 1]; val c = old.tris[t * 3 + 2]
            val det = (old.v(b) - old.v(c)) * (old.u(a) - old.u(c)) + (old.u(c) - old.u(b)) * (old.v(a) - old.v(c))
            if (Math.abs(det) < 1e-12f) continue
            val w1 = ((old.v(b) - old.v(c)) * (u - old.u(c)) + (old.u(c) - old.u(b)) * (v - old.v(c))) / det
            val w2 = ((old.v(c) - old.v(a)) * (u - old.u(c)) + (old.u(a) - old.u(c)) * (v - old.v(c))) / det
            val w3 = 1f - w1 - w2
            if (w1 < -1e-4f || w2 < -1e-4f || w3 < -1e-4f) continue
            return floatArrayOf(
                w1 * values[a * 2] + w2 * values[b * 2] + w3 * values[c * 2],
                w1 * values[a * 2 + 1] + w2 * values[b * 2 + 1] + w3 * values[c * 2 + 1]
            )
        }
        return null
    }

    // ------------------------------------------------------------------ запись в project.json

    fun toJson(d: MeshDraft): Map<String, Any?> = linkedMapOf<String, Any?>(
        "p" to d.pts.map { it.toDouble() }, "e" to d.edges.asList(), "s" to d.src.asList(),
        "su" to d.srcUv.map { if (it.isFinite()) it.toDouble() else -1.0 }
    ).also { o ->
        if (d.last >= 0) o["l"] = d.last
        if (d.cell != null) o["cell"] = d.cell
        if (d.changed) o["ch"] = true
    }

    /** Черновик из project.json; повреждённый (индексы вне диапазона, не числа) - null. */
    fun fromJson(o: Map<*, *>): MeshDraft? {
        val p = (o["p"] as? List<*>)?.map { (it as? Number)?.toFloat() ?: return null } ?: return null
        val e = (o["e"] as? List<*>)?.map { (it as? Number)?.toInt() ?: return null } ?: return null
        val n = p.size / 2
        if (p.size % 2 != 0 || n > MAX_POINTS || p.any { !it.isFinite() } || e.size % 2 != 0) return null
        if (e.any { it !in 0 until n }) return null
        for (i in 0 until e.size / 2) if (e[i * 2] == e[i * 2 + 1]) return null
        val s = (o["s"] as? List<*>)?.map { (it as? Number)?.toInt() ?: -1 }?.takeIf { it.size == n } ?: List(n) { -1 }
        val su = (o["su"] as? List<*>)?.map { (it as? Number)?.toFloat() ?: -1f }?.takeIf { it.size == n * 2 } ?: List(n * 2) { -1f }
        val srcUv = FloatArray(n * 2) { i -> if (s[i / 2] >= 0) su[i] else Float.NaN }
        val last = ((o["l"] as? Number)?.toInt() ?: -1).takeIf { it in 0 until n } ?: -1
        val cell = (o["cell"] as? String)?.takeIf { it.isNotEmpty() }
        return MeshDraft(p.map { it.coerceIn(0f, 1f) }.toFloatArray(), e.toIntArray(), s.toIntArray(), srcUv, last, cell, o["ch"] == true)
    }

    // ------------------------------------------------------------------ геометрия

    private fun clampUv(x: Float) = if (x.isFinite()) x.coerceIn(0f, 1f) else 0f

    private fun key(a: Int, b: Int): Long = minOf(a, b).toLong() * 100003L + maxOf(a, b)

    private fun withEdge(d: MeshDraft, a: Int, b: Int): MeshDraft =
        d.copy(edges = d.edges + intArrayOf(minOf(a, b), maxOf(a, b)))

    private fun orient(ax: Double, ay: Double, bx: Double, by: Double, cx: Double, cy: Double) = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)

    /** Отрезки пересекаются во внутренних точках (касание концом и наложение на одной прямой сюда не входят). */
    private fun properCross(x1: Double, y1: Double, x2: Double, y2: Double, x3: Double, y3: Double, x4: Double, y4: Double): Boolean {
        val d1 = orient(x3, y3, x4, y4, x1, y1); val d2 = orient(x3, y3, x4, y4, x2, y2)
        val d3 = orient(x1, y1, x2, y2, x3, y3); val d4 = orient(x1, y1, x2, y2, x4, y4)
        return ((d1 > 0 && d2 < 0) || (d1 < 0 && d2 > 0)) && ((d3 > 0 && d4 < 0) || (d3 < 0 && d4 > 0))
    }

    /** Расстояние от точки до отрезка и параметр проекции t (0 - начало, 1 - конец; до обрезки). */
    private fun segDist(px: Double, py: Double, ax: Double, ay: Double, bx: Double, by: Double): Pair<Double, Double> {
        val dx = bx - ax; val dy = by - ay
        val l2 = dx * dx + dy * dy
        if (l2 < 1e-12) return Math.hypot(px - ax, py - ay) to 0.0
        val t = ((px - ax) * dx + (py - ay) * dy) / l2
        val tc = t.coerceIn(0.0, 1.0)
        return Math.hypot(px - (ax + dx * tc), py - (ay + dy * tc)) to t
    }

    private fun onInterior(px: Double, py: Double, ax: Double, ay: Double, bx: Double, by: Double, tol: Double): Boolean {
        val (dist, t) = segDist(px, py, ax, ay, bx, by)
        return t > 1e-9 && t < 1.0 - 1e-9 && dist < tol
    }

    /** Точка (x, y пиксели) ближе [MIN_GAP_PX] к другой точке (кроме [except]) - её индекс, иначе -1. */
    private fun closePoint(d: MeshDraft, x: Float, y: Float, except: Int, w: Float, h: Float): Int {
        for (k in 0 until d.count) {
            if (k == except) continue
            if (Math.hypot((d.u(k) * w - x).toDouble(), (d.v(k) * h - y).toDouble()) < MIN_GAP_PX) return k
        }
        return -1
    }

    /** Ребро (не касающееся точки [except]), на котором почти лежит (x, y - пиксели слоя), или -1. */
    private fun edgeUnder(d: MeshDraft, x: Float, y: Float, tol: Double, except: Int, w: Float, h: Float): Int {
        for (e in 0 until d.edgeCount) {
            val a = d.edges[e * 2]; val b = d.edges[e * 2 + 1]
            if (a == except || b == except) continue
            if (onInterior(x.toDouble(), y.toDouble(), d.u(a) * w.toDouble(), d.v(a) * h.toDouble(), d.u(b) * w.toDouble(), d.v(b) * h.toDouble(), tol)) return e
        }
        return -1
    }

    /** Можно ли провести ребро a-b: не пересекает другие рёбра и не проходит через чужие точки. */
    private fun edgeOk(d: MeshDraft, a: Int, b: Int, w: Float, h: Float, skipSelf: Int = -1): Boolean {
        val ax = d.u(a) * w.toDouble(); val ay = d.v(a) * h.toDouble()
        val bx = d.u(b) * w.toDouble(); val by = d.v(b) * h.toDouble()
        if (Math.hypot(bx - ax, by - ay) < MIN_GAP_PX) return false
        for (e in 0 until d.edgeCount) {
            if (e == skipSelf) continue
            val p = d.edges[e * 2]; val q = d.edges[e * 2 + 1]
            if (p == a || p == b || q == a || q == b) continue
            if (properCross(ax, ay, bx, by, d.u(p) * w.toDouble(), d.v(p) * h.toDouble(), d.u(q) * w.toDouble(), d.v(q) * h.toDouble())) return false
        }
        for (k in 0 until d.count) {
            if (k == a || k == b) continue
            if (onInterior(d.u(k) * w.toDouble(), d.v(k) * h.toDouble(), ax, ay, bx, by, ON_EDGE_PX.toDouble())) return false
        }
        return true
    }

    // ------------------------------------------------------------------ ограниченная триангуляция Делоне

    /**
     * Треугольники (по три индекса [pts], против часовой в пикселях) внутри областей, отрезанных рёбрами [cons] от
     * внешней стороны. null - рёбра не удалось восстановить (самопересечение или точка на ребре).
     */
    internal fun insideTriangles(pts: FloatArray, cons: IntArray, w: Float, h: Float): IntArray? {
        val n = pts.size / 2
        if (n < 3) return IntArray(0)
        val xs = DoubleArray(n) { pts[it * 2] * w.toDouble() }
        val ys = DoubleArray(n) { pts[it * 2 + 1] * h.toDouble() }
        val raw = MeshMath.triangulate(pts, w, h)
        val tris = ArrayList<IntArray>(raw.size / 3)
        for (t in 0 until raw.size / 3) {
            val a = raw[t * 3]; val b = raw[t * 3 + 1]; val c = raw[t * 3 + 2]
            val o = orient(xs[a], ys[a], xs[b], ys[b], xs[c], ys[c])
            if (Math.abs(o) < 1e-9) continue
            tris.add(if (o > 0) intArrayOf(a, b, c) else intArrayOf(a, c, b))
        }
        val emap = HashMap<Long, IntArray>(tris.size * 2)
        fun link(a: Int, b: Int, t: Int) {
            val s = emap.getOrPut(key(a, b)) { intArrayOf(-1, -1) }
            if (s[0] < 0) s[0] = t else s[1] = t
        }
        for ((i, t) in tris.withIndex()) { link(t[0], t[1], i); link(t[1], t[2], i); link(t[2], t[0], i) }
        fun replace(k: Long, from: Int, to: Int) {
            val s = emap[k] ?: return
            if (s[0] == from) s[0] = to else if (s[1] == from) s[1] = to
        }
        val consKeys = HashSet<Long>()
        for (e in 0 until cons.size / 2) consKeys.add(key(cons[e * 2], cons[e * 2 + 1]))

        /** Переворот ребра x-y общего у двух треугольников; false - четырёхугольник не выпуклый. */
        fun flip(k: Long): IntArray? {
            val s = emap[k] ?: return null
            if (s[0] < 0 || s[1] < 0) return null
            val i = s[0]; val j = s[1]
            val ti = tris[i]; val tj = tris[j]
            val x = (k / 100003L).toInt(); val y = (k % 100003L).toInt()
            // ti = (p, q, r) с ребром в своём порядке обхода
            var p = -1; var q = -1; var r = -1
            for (m in 0 until 3) {
                val a = ti[m]; val b = ti[(m + 1) % 3]
                if ((a == x && b == y) || (a == y && b == x)) { p = a; q = b; r = ti[(m + 2) % 3] }
            }
            var sv = -1
            for (m in 0 until 3) if (tj[m] != p && tj[m] != q) sv = tj[m]
            if (p < 0 || r < 0 || sv < 0) return null
            // четырёхугольник p, s, q, r против часовой; новые треугольники (p, s, r) и (s, q, r)
            if (orient(xs[p], ys[p], xs[sv], ys[sv], xs[r], ys[r]) <= 1e-9) return null
            if (orient(xs[sv], ys[sv], xs[q], ys[q], xs[r], ys[r]) <= 1e-9) return null
            emap.remove(k)
            tris[i] = intArrayOf(p, sv, r)
            tris[j] = intArrayOf(sv, q, r)
            replace(key(p, sv), j, i)
            replace(key(q, r), i, j)
            emap[key(sv, r)] = intArrayOf(i, j)
            return intArrayOf(sv, r)
        }

        var guard = 0
        val limit = 200_000
        for (e in 0 until cons.size / 2) {
            val a = cons[e * 2]; val b = cons[e * 2 + 1]
            if (emap.containsKey(key(a, b))) continue
            for (k in 0 until n) if (k != a && k != b && onInterior(xs[k], ys[k], xs[a], ys[a], xs[b], ys[b], 1e-6)) return null
            val queue = ArrayDeque<Long>()
            for ((k, _) in emap) {
                val p = (k / 100003L).toInt(); val q = (k % 100003L).toInt()
                if (p == a || p == b || q == a || q == b) continue
                if (properCross(xs[a], ys[a], xs[b], ys[b], xs[p], ys[p], xs[q], ys[q])) queue.addLast(k)
            }
            while (queue.isNotEmpty()) {
                if (++guard > limit) return null
                val k = queue.removeFirst()
                if (!emap.containsKey(k)) continue
                val ne = flip(k)
                if (ne == null) { queue.addLast(k); continue }
                val p = ne[0]; val q = ne[1]
                if (p != a && p != b && q != a && q != b && properCross(xs[a], ys[a], xs[b], ys[b], xs[p], ys[p], xs[q], ys[q])) queue.addLast(key(p, q))
            }
            if (!emap.containsKey(key(a, b))) return null
        }
        // Делоне вне рёбер черновика: незаданное ребро переворачивается, если противоположная точка в описанной окружности
        var flips = 0
        val maxFlips = emap.size * 10 + 100
        var changed = true
        while (changed && flips < maxFlips) {
            changed = false
            for (k in emap.keys.toList()) {
                if (k in consKeys) continue
                val s = emap[k] ?: continue
                if (s[0] < 0 || s[1] < 0) continue
                val ti = tris[s[0]]; val tj = tris[s[1]]
                var sv = -1
                for (m in 0 until 3) if (!ti.contains(tj[m])) sv = tj[m]
                if (sv < 0) continue
                if (!inCircle(xs, ys, ti[0], ti[1], ti[2], sv)) continue
                if (flip(k) != null) { changed = true; if (++flips >= maxFlips) break }
            }
        }
        // снаружи - всё, куда можно попасть от края оболочки, не пересекая рёбер черновика
        val outside = BooleanArray(tris.size)
        val q = ArrayDeque<Int>()
        for ((k, s) in emap) if (s[1] < 0 && s[0] >= 0 && k !in consKeys && !outside[s[0]]) { outside[s[0]] = true; q.addLast(s[0]) }
        while (q.isNotEmpty()) {
            val t = q.removeFirst()
            val tr = tris[t]
            for (m in 0 until 3) {
                val k = key(tr[m], tr[(m + 1) % 3])
                if (k in consKeys) continue
                val s = emap[k] ?: continue
                val o = if (s[0] == t) s[1] else s[0]
                if (o >= 0 && !outside[o]) { outside[o] = true; q.addLast(o) }
            }
        }
        val out = ArrayList<Int>()
        for ((i, t) in tris.withIndex()) {
            if (outside[i]) continue
            if (orient(xs[t[0]], ys[t[0]], xs[t[1]], ys[t[1]], xs[t[2]], ys[t[2]]) <= 1e-9) continue   // нулевая площадь
            out.add(t[0]); out.add(t[1]); out.add(t[2])
        }
        return out.toIntArray()
    }

    /** Точка d внутри описанной окружности треугольника a, b, c (против часовой), с запасом на равные окружности. */
    private fun inCircle(xs: DoubleArray, ys: DoubleArray, a: Int, b: Int, c: Int, d: Int): Boolean {
        val adx = xs[a] - xs[d]; val ady = ys[a] - ys[d]
        val bdx = xs[b] - xs[d]; val bdy = ys[b] - ys[d]
        val cdx = xs[c] - xs[d]; val cdy = ys[c] - ys[d]
        val ad = adx * adx + ady * ady; val bd = bdx * bdx + bdy * bdy; val cd = cdx * cdx + cdy * cdy
        val det = adx * (bdy * cd - bd * cdy) - ady * (bdx * cd - bd * cdx) + ad * (bdx * cdy - bdy * cdx)
        val scale = (ad + bd + cd).let { it * it } + 1e-12
        return det > 1e-10 * scale
    }

    /**
     * Внутренние точки «Автозаполнения»: шестиугольная решётка с шагом - медианой длины рёбер (не мельче 8 px), только
     * внутри заполняемых треугольников [inside] и не ближе [INTERIOR_GAP] шага к рёбрам и точкам. Не больше свободного
     * места до [MAX_POINTS]. Возвращает (u, v) подряд.
     */
    internal fun interiorPoints(pts: FloatArray, cons: IntArray, inside: IntArray, w: Float, h: Float): FloatArray {
        val n = pts.size / 2
        val free = MAX_POINTS - n
        if (free <= 0 || cons.isEmpty() || inside.isEmpty()) return FloatArray(0)
        val xs = DoubleArray(n) { pts[it * 2] * w.toDouble() }
        val ys = DoubleArray(n) { pts[it * 2 + 1] * h.toDouble() }
        val lens = (0 until cons.size / 2).map { e -> Math.hypot(xs[cons[e * 2]] - xs[cons[e * 2 + 1]], ys[cons[e * 2]] - ys[cons[e * 2 + 1]]) }.sorted()
        var step = maxOf(8.0, lens[lens.size / 2])
        var area = 0.0
        var minX = Double.MAX_VALUE; var minY = Double.MAX_VALUE; var maxX = -Double.MAX_VALUE; var maxY = -Double.MAX_VALUE
        for (t in 0 until inside.size / 3) {
            val a = inside[t * 3]; val b = inside[t * 3 + 1]; val c = inside[t * 3 + 2]
            area += Math.abs(orient(xs[a], ys[a], xs[b], ys[b], xs[c], ys[c])) / 2
            for (k in intArrayOf(a, b, c)) { minX = minOf(minX, xs[k]); maxX = maxOf(maxX, xs[k]); minY = minOf(minY, ys[k]); maxY = maxOf(maxY, ys[k]) }
        }
        val est = area / (step * step * 0.866)
        if (est > free) step *= Math.sqrt(est / free) * 1.05
        val gap = step * INTERIOR_GAP
        val out = ArrayList<Double>()
        val dy = step * 0.866
        var row = 0
        var y = minY + dy / 2
        while (y < maxY && out.size / 2 < free) {
            var x = minX + (if (row % 2 == 0) step / 2 else step)
            while (x < maxX && out.size / 2 < free) {
                if (inAny(xs, ys, inside, x, y) && farFrom(xs, ys, cons, x, y, gap) && farFromExtra(out, x, y, gap)) { out.add(x); out.add(y) }
                x += step
            }
            y += dy; row++
        }
        return FloatArray(out.size) { i -> if (i % 2 == 0) (out[i] / w).toFloat() else (out[i] / h).toFloat() }
    }

    private fun inAny(xs: DoubleArray, ys: DoubleArray, tris: IntArray, x: Double, y: Double): Boolean {
        for (t in 0 until tris.size / 3) {
            val a = tris[t * 3]; val b = tris[t * 3 + 1]; val c = tris[t * 3 + 2]
            val d1 = orient(xs[a], ys[a], xs[b], ys[b], x, y)
            val d2 = orient(xs[b], ys[b], xs[c], ys[c], x, y)
            val d3 = orient(xs[c], ys[c], xs[a], ys[a], x, y)
            if (d1 > 0 && d2 > 0 && d3 > 0) return true
        }
        return false
    }

    private fun farFrom(xs: DoubleArray, ys: DoubleArray, cons: IntArray, x: Double, y: Double, gap: Double): Boolean {
        for (k in xs.indices) if (Math.hypot(xs[k] - x, ys[k] - y) < gap) return false
        for (e in 0 until cons.size / 2) {
            val a = cons[e * 2]; val b = cons[e * 2 + 1]
            if (segDist(x, y, xs[a], ys[a], xs[b], ys[b]).first < gap) return false
        }
        return true
    }

    private fun farFromExtra(out: List<Double>, x: Double, y: Double, gap: Double): Boolean {
        var i = 0
        while (i < out.size) { if (Math.hypot(out[i] - x, out[i + 1] - y) < gap) return false; i += 2 }
        return true
    }
}
