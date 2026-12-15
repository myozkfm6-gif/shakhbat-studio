package com.vibetoon.domain.anim

import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 0.6.0: ручная «Кисть сетки» и «Ластик сетки».
 *
 * Кисть: мазок (точки в долях слоя) с радиусом [radiusPx] (пиксели слоя) закрашивает область; в ней ставятся новые
 * вершины по треугольной решётке с шагом ~ половины радиуса (не ближе половины шага к существующим), всё
 * перетриангулируется (Делоне), и остаются треугольники, центр которых лежит в старой сетке или в закрашенной области.
 * Старые вершины сохраняют индексы (их смещения и ключи не теряются), новые получают индексы после старых.
 *
 * Ластик: треугольники, задетые кругом радиуса вдоль мазка (по деформированным позициям), удаляются; висящие
 * вершины потом убирает [MeshMath.compact] (как у «Разреза»).
 */
object MeshPaint {
    /** Шаг решётки новых вершин в долях радиуса кисти. */
    const val STEP_OF_RADIUS = 0.5f
    /** Минимальный шаг решётки, пиксели слоя (крупные слои + маленькая кисть не создают тысячи вершин). */
    const val MIN_STEP_PX = 6f
    /** Новый треугольник вне старой сетки отбрасывается, если ребро длиннее шага, умноженного на это (перемычки оболочки). */
    const val MAX_EDGE_OF_STEP = 2.6f

    class Result(val mesh: Mesh, val added: Int)

    /** Расстояние (пиксели) от точки до ломаной мазка [stroke] (u, v подряд). */
    fun distToStroke(px: Float, py: Float, stroke: FloatArray, w: Float, h: Float): Float {
        val n = stroke.size / 2
        if (n == 0) return Float.MAX_VALUE
        if (n == 1) return hypot(px - stroke[0] * w, py - stroke[1] * h)
        var best = Float.MAX_VALUE
        for (i in 0 until n - 1) {
            val ax = stroke[i * 2] * w; val ay = stroke[i * 2 + 1] * h
            val bx = stroke[i * 2 + 2] * w; val by = stroke[i * 2 + 3] * h
            val dx = bx - ax; val dy = by - ay
            val l2 = dx * dx + dy * dy
            val t = if (l2 < 1e-9f) 0f else (((px - ax) * dx + (py - ay) * dy) / l2).coerceIn(0f, 1f)
            best = min(best, hypot(px - (ax + t * dx), py - (ay + t * dy)))
        }
        return best
    }

    /** Лежит ли точка (u, v) внутри какого-либо треугольника сетки (в исходных позициях). */
    fun insideMesh(mesh: Mesh, u: Float, v: Float): Boolean {
        for (t in 0 until mesh.tris.size / 3) {
            val a = mesh.tris[t * 3]; val b = mesh.tris[t * 3 + 1]; val c = mesh.tris[t * 3 + 2]
            if (inTri(u, v, mesh.u(a), mesh.v(a), mesh.u(b), mesh.v(b), mesh.u(c), mesh.v(c))) return true
        }
        return false
    }

    private fun inTri(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float): Boolean {
        val d1 = (px - bx) * (ay - by) - (ax - bx) * (py - by)
        val d2 = (px - cx) * (by - cy) - (bx - cx) * (py - cy)
        val d3 = (px - ax) * (cy - ay) - (cx - ax) * (py - ay)
        val neg = d1 < -1e-9f || d2 < -1e-9f || d3 < -1e-9f
        val pos = d1 > 1e-9f || d2 > 1e-9f || d3 > 1e-9f
        return !(neg && pos)
    }

    /** Шаг решётки (пиксели слоя) для радиуса кисти. */
    fun step(radiusPx: Float): Float = max(MIN_STEP_PX, radiusPx * STEP_OF_RADIUS)

    /**
     * Новые точки (u, v подряд) для мазка: треугольная решётка с шагом [step] в пределах радиуса от мазка и в пределах
     * слоя (с запасом [MeshMath] для точек на краю - строго 0..1), не ближе половины шага к вершинам [mesh] и друг к другу,
     * не внутри уже существующих треугольников (там сетка уже есть). Не больше [limit] точек.
     */
    fun candidates(mesh: Mesh?, stroke: FloatArray, radiusPx: Float, w: Float, h: Float, limit: Int): FloatArray {
        if (stroke.size < 2 || w <= 0f || h <= 0f || !radiusPx.isFinite() || radiusPx <= 0f || limit <= 0) return FloatArray(0)
        val st = step(radiusPx)
        var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
        for (i in 0 until stroke.size / 2) {
            x0 = min(x0, stroke[i * 2] * w); x1 = max(x1, stroke[i * 2] * w)
            y0 = min(y0, stroke[i * 2 + 1] * h); y1 = max(y1, stroke[i * 2 + 1] * h)
        }
        x0 = max(0f, x0 - radiusPx); y0 = max(0f, y0 - radiusPx); x1 = min(w, x1 + radiusPx); y1 = min(h, y1 + radiusPx)
        if (x1 < x0 || y1 < y0) return FloatArray(0)
        val rowH = st * sqrt(3f) / 2f
        val rows = ceil((y1 - y0) / rowH).toInt() + 1
        val cols = ceil((x1 - x0) / st).toInt() + 2
        val minD = st * 0.5f
        val out = ArrayList<Float>()
        // сетка корзин для проверки «не ближе половины шага»: старые вершины + уже принятые
        val cell = max(minD, 1f)
        val bins = HashMap<Long, ArrayList<Float>>()
        fun key(x: Float, y: Float) = (Math.floorDiv(x.toInt(), cell.toInt().coerceAtLeast(1)).toLong() shl 32) xor
            (Math.floorDiv(y.toInt(), cell.toInt().coerceAtLeast(1)).toLong() and 0xffffffffL)
        fun put(x: Float, y: Float) { bins.getOrPut(key(x, y)) { ArrayList() }.apply { add(x); add(y) } }
        fun near(x: Float, y: Float): Boolean {
            val c = cell.toInt().coerceAtLeast(1)
            val bx = Math.floorDiv(x.toInt(), c); val by = Math.floorDiv(y.toInt(), c)
            for (ix in bx - 1..bx + 1) for (iy in by - 1..by + 1) {
                val l = bins[(ix.toLong() shl 32) xor (iy.toLong() and 0xffffffffL)] ?: continue
                var k = 0
                while (k < l.size) { if (hypot(l[k] - x, l[k + 1] - y) < minD) return true; k += 2 }
            }
            return false
        }
        if (mesh != null) for (k in 0 until mesh.count) put(mesh.u(k) * w, mesh.v(k) * h)
        loop@ for (r in 0 until rows) {
            val y = (y0 + r * rowH).coerceIn(0f, h)
            val shift = if (r % 2 == 1) st / 2f else 0f
            for (c in 0 until cols) {
                val x = (x0 + shift + c * st).coerceIn(0f, w)
                if (distToStroke(x, y, stroke, w, h) > radiusPx) continue
                if (near(x, y)) continue
                if (mesh != null && insideMesh(mesh, x / w, y / h)) continue
                out += x / w; out += y / h
                put(x, y)
                if (out.size / 2 >= limit) break@loop
            }
        }
        return out.toFloatArray()
    }

    /**
     * Мазок кисти: возвращает новую сетку (старые вершины - те же индексы) и число добавленных вершин; null - мазок
     * ничего не добавил (всё уже покрыто или лимит [MeshMath.MAX_VERTS]). [mesh] = null - сетки ещё нет: строится из мазка.
     */
    fun paint(mesh: Mesh?, stroke: FloatArray, radiusPx: Float, w: Float, h: Float): Result? {
        val oldCount = mesh?.count ?: 0
        val room = MeshMath.MAX_VERTS - oldCount
        if (room <= 0) return null
        val add = candidates(mesh, stroke, radiusPx, w, h, room)
        if (add.isEmpty()) return null
        val pts = (mesh?.verts ?: FloatArray(0)) + add
        val all = MeshMath.triangulate(pts, w, h)
        val st = step(radiusPx)
        val keep = ArrayList<Int>()
        for (t in 0 until all.size / 3) {
            val a = all[t * 3]; val b = all[t * 3 + 1]; val c = all[t * 3 + 2]
            val cu = (pts[a * 2] + pts[b * 2] + pts[c * 2]) / 3f
            val cv = (pts[a * 2 + 1] + pts[b * 2 + 1] + pts[c * 2 + 1]) / 3f
            val inOld = mesh != null && a < oldCount && b < oldCount && c < oldCount && insideMesh(mesh, cu, cv)
            if (!inOld) {
                // новый треугольник: центр в закрашенной области и без длинных перемычек
                if (distToStroke(cu * w, cv * h, stroke, w, h) > radiusPx + st * 0.5f && !(mesh != null && insideMesh(mesh, cu, cv))) continue
                fun len(i: Int, j: Int) = hypot((pts[i * 2] - pts[j * 2]) * w, (pts[i * 2 + 1] - pts[j * 2 + 1]) * h)
                val maxE = max(len(a, b), max(len(b, c), len(c, a)))
                if (maxE > st * MAX_EDGE_OF_STEP && !(mesh != null && insideMesh(mesh, cu, cv))) continue
            }
            keep += a; keep += b; keep += c
        }
        if (keep.isEmpty()) return null
        val nm = Mesh(pts, keep.toIntArray())
        // точки, не попавшие ни в один треугольник, убираются (индексы старых при этом не трогаются - они в хвосте нет)
        val used = BooleanArray(nm.count)
        for (i in nm.tris) used[i] = true
        if ((oldCount until nm.count).all { used[it] }) return Result(nm, add.size / 2)
        val (compact, _) = compactTail(nm, oldCount, used)
        val added = compact.count - oldCount
        return if (added <= 0 && compact.tris.size == (mesh?.tris?.size ?: -1)) null else Result(compact, added)
    }

    /** Убирает неиспользованные НОВЫЕ вершины (индексы >= [oldCount]); старые остаются на своих местах. */
    private fun compactTail(m: Mesh, oldCount: Int, used: BooleanArray): Pair<Mesh, IntArray> {
        val map = IntArray(m.count) { it }
        var next = oldCount
        val verts = ArrayList<Float>(m.verts.size)
        for (k in 0 until oldCount) { verts += m.u(k); verts += m.v(k) }
        for (k in oldCount until m.count) {
            if (!used[k]) { map[k] = -1; continue }
            map[k] = next++
            verts += m.u(k); verts += m.v(k)
        }
        val tris = IntArray(m.tris.size) { map[m.tris[it]] }
        return Mesh(verts.toFloatArray(), tris) to map
    }

    /**
     * Ластик: индексы треугольников, задетых кругом радиуса [radiusPx] при движении из A в B (доли слоя, по
     * деформированным позициям u + off). Задет - вершина или центр треугольника ближе радиуса к отрезку, либо отрезок
     * проходит через треугольник ([MeshMath.trianglesHit]).
     */
    fun eraseHits(mesh: Mesh, off: FloatArray, ax: Float, ay: Float, bx: Float, by: Float, radiusPx: Float, w: Float, h: Float): Set<Int> {
        val out = HashSet<Int>()
        if (off.size < mesh.count * 2) return out
        val seg = floatArrayOf(ax, ay, bx, by)
        fun px(k: Int) = (mesh.u(k) + off[k * 2]) * w
        fun py(k: Int) = (mesh.v(k) + off[k * 2 + 1]) * h
        for (t in 0 until mesh.tris.size / 3) {
            val a = mesh.tris[t * 3]; val b = mesh.tris[t * 3 + 1]; val c = mesh.tris[t * 3 + 2]
            val cx = (px(a) + px(b) + px(c)) / 3f; val cy = (py(a) + py(b) + py(c)) / 3f
            if (distToStroke(cx, cy, seg, w, h) <= radiusPx || distToStroke(px(a), py(a), seg, w, h) <= radiusPx ||
                distToStroke(px(b), py(b), seg, w, h) <= radiusPx || distToStroke(px(c), py(c), seg, w, h) <= radiusPx) out += t
        }
        out.addAll(MeshMath.trianglesHit(mesh, off, ax, ay, bx, by))
        return out
    }

    /** Радиус кисти/ластика сетки в экранных пикселях - те же пределы, что у «Кисти» по вершинам. */
    const val MIN_RADIUS = 30f
    const val MAX_RADIUS = 600f
    fun clampRadius(r: Float): Float = if (r.isFinite()) r.coerceIn(MIN_RADIUS, MAX_RADIUS) else 110f
}
