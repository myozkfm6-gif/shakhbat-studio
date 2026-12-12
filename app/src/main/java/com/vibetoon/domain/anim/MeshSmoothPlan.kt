package com.vibetoon.domain.anim

import java.util.WeakHashMap

/**
 * Спринт 43: «план» сглаживания деформации сетки ([MeshMath.smooth]). Топология (новые вершины, их соседи и
 * треугольники) зависит только от сетки, а не от смещений кадра, поэтому считается один раз на сетку и уровень, а на
 * каждом кадре Play/скраббинга остаётся линейный проход по смещениям - без HashMap, боксинга и списков.
 *
 * 0.5.8: правило середины ребра заменено. Раньше было правило ребра Loop без правила вершины
 * (3/8 (a + b) + 1/8 (c + d), на границе - среднее): оно НЕ воспроизводит даже линейное поле смещений, поэтому на
 * неравномерной сетке «по контуру» поворот или растяжение пряди давали рябь размером с треугольник («волны»), а граница
 * оставалась ломаной и при изгибе шла «лесенкой» («обгрызенный» край). Теперь середина ребра считается кубическим
 * интерполянтом Эрмита вдоль ребра: f(m) = (f(a) + f(b)) / 2 + (G(a) - G(b)) * (b - a) / 8, где G - градиент поля
 * смещений в вершине (взвешенные наименьшие квадраты по 1-кольцу; у новых вершин - среднее концов ребра). Свойства:
 *  - исходные вершины остаются на месте (интерполяция, ручные точки не «уплывают»);
 *  - любое аффинное поле (сдвиг, поворот, масштаб, наклон) воспроизводится ТОЧНО на любой сетке - без ряби;
 *  - изгиб (квадратичное поле) - тоже точно при точных градиентах; граница изгибается гладкой кривой, а не ломаной;
 *  - поправка ограничена ([LIMIT]) - одиночная вытянутая вершина не даёт выбросов.
 */
class MeshSmoothPlan private constructor(
    /** Итоговая сетка (u, v и треугольники) после всех уровней. */
    val mesh: Mesh,
    /** CSR соседей исходной сетки: начало списка вершины k - [nbStart][k], конец - [nbStart][k + 1]. */
    private val nbStart: IntArray,
    private val nbIdx: IntArray,
    /** Веса градиента: по 2 числа на соседа (G(k) = sum (f(j) - f(k)) * w). */
    private val nbW: FloatArray,
    /** По уровням: число вершин до уровня, по 2 индекса на новую вершину (a, b) и вектор ребра b - a (2 числа). */
    private val levels: List<Level>
) {
    private class Level(val count: Int, val ab: IntArray, val edge: FloatArray)

    /** Смещения вершин итоговой сетки для смещений [off] исходной сетки (2 числа на вершину). */
    fun apply(off: FloatArray): FloatArray {
        if (levels.isEmpty()) return off.copyOf()
        val n0 = nbStart.size - 1
        // градиент поля смещений: 4 числа на вершину (dX/du, dX/dv, dY/du, dY/dv)
        var g = FloatArray(n0 * 4)
        for (k in 0 until n0) {
            val fx = off.getOrElse(k * 2) { 0f }; val fy = off.getOrElse(k * 2 + 1) { 0f }
            var a = 0f; var b = 0f; var c = 0f; var d = 0f
            for (p in nbStart[k] until nbStart[k + 1]) {
                val j = nbIdx[p]
                val dx = off.getOrElse(j * 2) { 0f } - fx; val dy = off.getOrElse(j * 2 + 1) { 0f } - fy
                val wu = nbW[p * 2]; val wv = nbW[p * 2 + 1]
                a += dx * wu; b += dx * wv; c += dy * wu; d += dy * wv
            }
            g[k * 4] = a; g[k * 4 + 1] = b; g[k * 4 + 2] = c; g[k * 4 + 3] = d
        }
        var o = off
        for ((li, lv) in levels.withIndex()) {
            val count = lv.count
            val mids = lv.ab.size / 2
            val n = count + mids
            val out = FloatArray(n * 2)
            System.arraycopy(o, 0, out, 0, minOf(o.size, count * 2))
            // градиенты новых вершин нужны только следующему уровню: на последнем (самом крупном) массив не создаётся
            val last = li == levels.size - 1
            val ng = if (last) g else FloatArray(n * 4)
            if (!last) System.arraycopy(g, 0, ng, 0, minOf(g.size, count * 4))
            for (i in 0 until mids) {
                val a = lv.ab[i * 2]; val b = lv.ab[i * 2 + 1]
                val eu = lv.edge[i * 2]; val ev = lv.edge[i * 2 + 1]
                val w = count + i
                for (axis in 0..1) {
                    val fa = o[a * 2 + axis]; val fb = o[b * 2 + axis]
                    val da = g[a * 4 + axis * 2] * eu + g[a * 4 + axis * 2 + 1] * ev
                    val db = g[b * 4 + axis * 2] * eu + g[b * 4 + axis * 2 + 1] * ev
                    val lim = LIMIT * (Math.abs(fb - fa) + Math.abs(da) + Math.abs(db))
                    val corr = ((da - db) / 8f).coerceIn(-lim, lim)
                    out[w * 2 + axis] = (fa + fb) / 2f + corr
                }
                if (!last) for (q in 0..3) ng[w * 4 + q] = (g[a * 4 + q] + g[b * 4 + q]) / 2f
            }
            o = out; g = ng
        }
        for (i in o.indices) if (!o[i].isFinite()) o[i] = 0f
        return o
    }

    companion object {
        /** Предел поправки Эрмита относительно |f(b) - f(a)| + |G(a) e| + |G(b) e| (изгиб проходит, выбросы - нет). */
        const val LIMIT = 0.25f

        /** Наибольшее число уровней. */
        const val MAX_LEVELS = 3

        /**
         * Уровни деления для своей сетки слоя из [count] вершин: чем реже сетка, тем больше уровней (гладкий изгиб без
         * ломаных). Итог - не больше ~6.5 тыс. вершин на слой (было до ~4.8 тыс.): сетка слоя заново уходит в GPU при
         * каждой отрисовке, на Mali-G76/G52 это заметно. 0.5.8: было 2 уровня до 300 вершин, иначе 1.
         */
        fun levelsFor(count: Int): Int = when {
            count <= 0 -> 0
            count <= 80 -> 3
            count <= 400 -> 2
            else -> 1
        }

        private val cache = WeakHashMap<Mesh, Array<MeshSmoothPlan?>>()

        /** План для [mesh] и [levels] уровней (кэшируется по сетке: сетка неизменяема). */
        fun of(mesh: Mesh, levels: Int): MeshSmoothPlan {
            val lv = levels.coerceIn(0, MAX_LEVELS)
            synchronized(cache) { cache[mesh]?.get(lv)?.let { return it } }
            val plan = build(mesh, lv)
            synchronized(cache) { cache.getOrPut(mesh) { arrayOfNulls(MAX_LEVELS + 1) }[lv] = plan }
            return plan
        }

        private fun key(a: Int, b: Int) = minOf(a, b).toLong() * 1000003L + maxOf(a, b)

        /** Соседи (по рёбрам треугольников) и веса взвешенных наименьших квадратов для градиента в каждой вершине. */
        private fun gradientWeights(m: Mesh): Triple<IntArray, IntArray, FloatArray> {
            val n = m.count
            val sets = Array(n) { LinkedHashSet<Int>() }
            val t = m.tris
            for (i in 0 until t.size / 3) {
                val a = t[i * 3]; val b = t[i * 3 + 1]; val c = t[i * 3 + 2]
                if (a !in 0 until n || b !in 0 until n || c !in 0 until n) continue
                sets[a].add(b); sets[a].add(c); sets[b].add(a); sets[b].add(c); sets[c].add(a); sets[c].add(b)
            }
            val start = IntArray(n + 1)
            for (k in 0 until n) start[k + 1] = start[k] + sets[k].size
            val idx = IntArray(start[n])
            val w = FloatArray(start[n] * 2)
            for (k in 0 until n) {
                var p = start[k]
                for (j in sets[k]) idx[p++] = j
                // M = sum om d d^T, om = 1 / |d|^2 (ближние соседи важнее); G = sum (f_j - f_k) (om M^-1 d)^T
                var m00 = 0.0; var m01 = 0.0; var m11 = 0.0
                for (q in start[k] until start[k + 1]) {
                    val du = (m.u(idx[q]) - m.u(k)).toDouble(); val dv = (m.v(idx[q]) - m.v(k)).toDouble()
                    val l2 = du * du + dv * dv
                    if (l2 <= 1e-18) continue
                    val om = 1.0 / l2
                    m00 += om * du * du; m01 += om * du * dv; m11 += om * dv * dv
                }
                val det = m00 * m11 - m01 * m01
                val tr = m00 + m11
                if (tr <= 0.0 || det <= 1e-6 * tr * tr) continue   // соседи на одной прямой: градиент 0 (линейная середина)
                val i00 = m11 / det; val i01 = -m01 / det; val i11 = m00 / det
                for (q in start[k] until start[k + 1]) {
                    val du = (m.u(idx[q]) - m.u(k)).toDouble(); val dv = (m.v(idx[q]) - m.v(k)).toDouble()
                    val l2 = du * du + dv * dv
                    if (l2 <= 1e-18) continue
                    val om = 1.0 / l2
                    w[q * 2] = (om * (i00 * du + i01 * dv)).toFloat()
                    w[q * 2 + 1] = (om * (i01 * du + i11 * dv)).toFloat()
                }
            }
            return Triple(start, idx, w)
        }

        private fun build(mesh: Mesh, levels: Int): MeshSmoothPlan {
            var m = mesh
            val out = ArrayList<Level>()
            for (lv in 0 until levels) {
                if (m.count * 4 > 60000 || m.tris.isEmpty()) break
                val tri = m.tris
                val count = m.count
                val mid = HashMap<Long, Int>(tri.size * 2)
                val verts = FloatArray(count * 2 + tri.size * 2)
                System.arraycopy(m.verts, 0, verts, 0, count * 2)
                val ab = IntArray(tri.size * 2)
                val edge = FloatArray(tri.size * 2)
                var next = count
                fun midOf(a: Int, b: Int): Int {
                    val k = key(a, b)
                    mid[k]?.let { return it }
                    val i = next++
                    verts[i * 2] = (m.u(a) + m.u(b)) / 2f; verts[i * 2 + 1] = (m.v(a) + m.v(b)) / 2f
                    val j = i - count
                    ab[j * 2] = a; ab[j * 2 + 1] = b
                    edge[j * 2] = m.u(b) - m.u(a); edge[j * 2 + 1] = m.v(b) - m.v(a)
                    mid[k] = i
                    return i
                }
                val tris = IntArray(tri.size * 4)
                var p = 0
                for (t in 0 until tri.size / 3) {
                    val a = tri[t * 3]; val b = tri[t * 3 + 1]; val c = tri[t * 3 + 2]
                    val mab = midOf(a, b); val mbc = midOf(b, c); val mca = midOf(c, a)
                    tris[p++] = a; tris[p++] = mab; tris[p++] = mca
                    tris[p++] = mab; tris[p++] = b; tris[p++] = mbc
                    tris[p++] = mca; tris[p++] = mbc; tris[p++] = c
                    tris[p++] = mab; tris[p++] = mbc; tris[p++] = mca
                }
                val made = next - count
                out += Level(count, ab.copyOf(made * 2), edge.copyOf(made * 2))
                m = Mesh(verts.copyOf(next * 2), tris)
            }
            val (s, i, w) = if (out.isEmpty()) Triple(IntArray(mesh.count + 1), IntArray(0), FloatArray(0)) else gradientWeights(mesh)
            return MeshSmoothPlan(m, s, i, w, out)
        }
    }
}
