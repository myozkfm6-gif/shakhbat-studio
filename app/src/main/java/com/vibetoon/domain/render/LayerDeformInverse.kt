package com.vibetoon.domain.render

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sqrt

/**
 * 0.4.9: точка касания -> пиксель картинки слоя, когда слой деформирован (Warp, плотный Warp, Mesh, скининг костями,
 * перспектива, групповые деформеры).
 *
 * Рендерер рисует слой так (см. kVertex в Renderer.cpp): исходная точка квадрата слоя (u, v) -> сетка (Mesh: вершина
 * сдвинута на свои dx, dy) или кубический Warp 4x4 (смещения контрольных точек по Бернштейну) -> гомография
 * перспективы uH -> аффинная матрица слоя (рамка выделения). Раньше кисть, ластик, заливка и выделение обращали только
 * аффинную часть: на деформированном слое штрих ложился туда, где точка была бы БЕЗ деформации, - на экране он
 * «уезжал» от пера (тем дальше, чем сильнее сетка искажена; на соседних кадрах без деформации всё было ровно).
 *
 * Здесь обращаются все шаги по порядку: аффинная рамка (как раньше) -> обратная гомография -> треугольник сетки,
 * в который попала точка (барицентрические координаты -> исходные u, v), или метод Ньютона для кубического Warp.
 * Поиск треугольника - по равномерной сетке ячеек (строится один раз на сцену и слой), поэтому на плотной сетке
 * (тысячи треугольников) точка пера стоит микросекунды. Вне сетки - продолжение ближайшего треугольника (штрих не рвётся
 * у края). Чистые функции - Release049Test.
 */
class LayerDeformInverse internal constructor(
    /** Обратная гомография перспективы (9 чисел по столбцам) или null. */
    private val hInv: FloatArray?,
    /** Mesh: показанные позиции вершин (x, y) и исходные (u, v), треугольники - индексы вершин. */
    private val pos: FloatArray?,
    private val uv: FloatArray?,
    private val tris: IntArray?,
    /** Кубический Warp без сетки: 32 смещения 16 контрольных точек (j * 4 + i, доли квадрата слоя). */
    private val warp: FloatArray?
) {
    private var gx0 = 0f; private var gy0 = 0f; private var gsx = 1f; private var gsy = 1f; private var gn = 1
    private var cellStart = IntArray(0)
    private var cellTris = IntArray(0)

    init { if (pos != null && tris != null && tris.size >= 3) buildGrid(pos, tris) }

    val deformsMesh: Boolean get() = tris != null
    val deformsWarp: Boolean get() = warp != null && tris == null
    val deformsPerspective: Boolean get() = hInv != null

    /**
     * Точка квадрата слоя ПОСЛЕ деформации (то, что даёт обращение аффинной рамки) -> исходная точка квадрата (u, v),
     * то есть доля картинки слоя, которая показана в этом месте.
     */
    fun base(x: Float, y: Float): FloatArray {
        var px = x; var py = y
        hInv?.let { m ->
            val w = m[2] * px + m[5] * py + m[8]
            if (abs(w) > 1e-9f) {
                val nx = (m[0] * px + m[3] * py + m[6]) / w
                val ny = (m[1] * px + m[4] * py + m[7]) / w
                if (nx.isFinite() && ny.isFinite()) { px = nx; py = ny }
            }
        }
        if (pos != null && uv != null && tris != null && tris.size >= 3) return meshBase(px, py, pos, uv, tris)
        if (warp != null) return warpBase(px, py, warp)
        return floatArrayOf(px, py)
    }

    // ---- Mesh ----

    private fun buildGrid(p: FloatArray, t: IntArray) {
        val nTri = t.size / 3
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        for (k in 0 until p.size / 2) {
            val x = p[k * 2]; val y = p[k * 2 + 1]
            if (!x.isFinite() || !y.isFinite()) continue
            if (x < minX) minX = x; if (x > maxX) maxX = x
            if (y < minY) minY = y; if (y > maxY) maxY = y
        }
        if (minX > maxX || minY > maxY) return
        gn = ceil(sqrt(nTri / 2.0)).toInt().coerceIn(1, MAX_GRID)
        gx0 = minX; gy0 = minY
        gsx = ((maxX - minX) / gn).coerceAtLeast(1e-6f)
        gsy = ((maxY - minY) / gn).coerceAtLeast(1e-6f)
        val counts = IntArray(gn * gn + 1)
        forEachCell(p, t) { _, c -> counts[c + 1]++ }
        for (i in 1..gn * gn) counts[i] += counts[i - 1]
        cellStart = counts.copyOf()
        val fill = counts.copyOf()
        cellTris = IntArray(counts[gn * gn])
        forEachCell(p, t) { tri, c -> cellTris[fill[c]++] = tri }
    }

    private inline fun forEachCell(p: FloatArray, t: IntArray, f: (Int, Int) -> Unit) {
        for (tri in 0 until t.size / 3) {
            val a = t[tri * 3]; val b = t[tri * 3 + 1]; val c = t[tri * 3 + 2]
            if (a * 2 + 1 >= p.size || b * 2 + 1 >= p.size || c * 2 + 1 >= p.size || a < 0 || b < 0 || c < 0) continue
            val x0 = minOf(p[a * 2], p[b * 2], p[c * 2]); val x1 = maxOf(p[a * 2], p[b * 2], p[c * 2])
            val y0 = minOf(p[a * 2 + 1], p[b * 2 + 1], p[c * 2 + 1]); val y1 = maxOf(p[a * 2 + 1], p[b * 2 + 1], p[c * 2 + 1])
            if (!x0.isFinite() || !x1.isFinite() || !y0.isFinite() || !y1.isFinite()) continue
            val cx0 = cellX(x0); val cx1 = cellX(x1); val cy0 = cellY(y0); val cy1 = cellY(y1)
            for (cy in cy0..cy1) for (cx in cx0..cx1) f(tri, cy * gn + cx)
        }
    }

    private fun cellX(x: Float) = ((x - gx0) / gsx).toInt().coerceIn(0, gn - 1)
    private fun cellY(y: Float) = ((y - gy0) / gsy).toInt().coerceIn(0, gn - 1)

    private fun meshBase(x: Float, y: Float, p: FloatArray, q: FloatArray, t: IntArray): FloatArray {
        val w = FloatArray(3)
        if (cellTris.isNotEmpty() && x >= gx0 && y >= gy0 && x <= gx0 + gsx * gn && y <= gy0 + gsy * gn) {
            val c = cellY(y) * gn + cellX(x)
            // позже нарисованный треугольник лежит сверху: на сложенной сетке берём видимый
            for (k in cellStart[c + 1] - 1 downTo cellStart[c]) {
                val tri = cellTris[k]
                if (bary(p, t, tri, x, y, w) && w[0] >= -EPS && w[1] >= -EPS && w[2] >= -EPS) return mapUv(q, t, tri, w)
            }
        }
        // вне сетки: ближайший треугольник, его барицентрические координаты продолжаются наружу
        var best = -1; var bestD = Float.MAX_VALUE
        for (tri in 0 until t.size / 3) {
            val d = distToTri(p, t, tri, x, y)
            if (d < bestD) { bestD = d; best = tri }
        }
        if (best >= 0 && bary(p, t, best, x, y, w)) return mapUv(q, t, best, w)
        return floatArrayOf(x, y)
    }

    private fun bary(p: FloatArray, t: IntArray, tri: Int, x: Float, y: Float, out: FloatArray): Boolean {
        val a = t[tri * 3]; val b = t[tri * 3 + 1]; val c = t[tri * 3 + 2]
        if (a < 0 || b < 0 || c < 0 || a * 2 + 1 >= p.size || b * 2 + 1 >= p.size || c * 2 + 1 >= p.size) return false
        val ax = p[a * 2]; val ay = p[a * 2 + 1]
        val bx = p[b * 2] - ax; val by = p[b * 2 + 1] - ay
        val cx = p[c * 2] - ax; val cy = p[c * 2 + 1] - ay
        val det = bx * cy - by * cx
        if (abs(det) < 1e-12f || !det.isFinite()) return false
        val px = x - ax; val py = y - ay
        val wb = (px * cy - py * cx) / det
        val wc = (bx * py - by * px) / det
        out[0] = 1f - wb - wc; out[1] = wb; out[2] = wc
        return true
    }

    private fun mapUv(q: FloatArray, t: IntArray, tri: Int, w: FloatArray): FloatArray {
        val a = t[tri * 3]; val b = t[tri * 3 + 1]; val c = t[tri * 3 + 2]
        return floatArrayOf(
            w[0] * q[a * 2] + w[1] * q[b * 2] + w[2] * q[c * 2],
            w[0] * q[a * 2 + 1] + w[1] * q[b * 2 + 1] + w[2] * q[c * 2 + 1]
        )
    }

    private fun distToTri(p: FloatArray, t: IntArray, tri: Int, x: Float, y: Float): Float {
        val a = t[tri * 3]; val b = t[tri * 3 + 1]; val c = t[tri * 3 + 2]
        if (a < 0 || b < 0 || c < 0 || a * 2 + 1 >= p.size || b * 2 + 1 >= p.size || c * 2 + 1 >= p.size) return Float.MAX_VALUE
        fun seg(i: Int, j: Int): Float {
            val x0 = p[i * 2]; val y0 = p[i * 2 + 1]; val dx = p[j * 2] - x0; val dy = p[j * 2 + 1] - y0
            val l = dx * dx + dy * dy
            val s = if (l < 1e-12f) 0f else (((x - x0) * dx + (y - y0) * dy) / l).coerceIn(0f, 1f)
            val ex = x - (x0 + s * dx); val ey = y - (y0 + s * dy)
            return ex * ex + ey * ey
        }
        val d = minOf(seg(a, b), seg(b, c), seg(c, a))
        return if (d.isFinite()) d else Float.MAX_VALUE
    }

    // ---- кубический Warp ----

    private fun warpBase(x: Float, y: Float, off: FloatArray): FloatArray {
        val f = FloatArray(6)
        fun newton(u0: Float, v0: Float): FloatArray? {
            var u = u0; var v = v0
            repeat(MAX_NEWTON) {
                warpEval(u, v, off, f)
                val rx = f[0] - x; val ry = f[1] - y
                if (rx * rx + ry * ry < TOL * TOL) return floatArrayOf(u, v)
                val det = f[2] * f[5] - f[3] * f[4]
                if (abs(det) < 1e-8f || !det.isFinite()) return null
                val du = (rx * f[5] - ry * f[3]) / det
                val dv = (f[2] * ry - f[4] * rx) / det
                u -= du; v -= dv
                if (!u.isFinite() || !v.isFinite() || abs(u) > 8f || abs(v) > 8f) return null
            }
            warpEval(u, v, off, f)
            val rx = f[0] - x; val ry = f[1] - y
            return if (rx * rx + ry * ry < 1e-6f) floatArrayOf(u, v) else null
        }
        // старт: точка минус смещение в ней (для обычного Warp сразу рядом с ответом)
        warpEval(x, y, off, f)
        newton(x - (f[0] - x), y - (f[1] - y))?.let { return it }
        newton(x, y)?.let { return it }
        // запасной путь (сильно перекрученная сетка): ближайший узел грубой выборки, затем Ньютон от него
        var bu = x; var bv = y; var bd = Float.MAX_VALUE
        for (j in 0..SEARCH) for (i in 0..SEARCH) {
            val u = -0.25f + 1.5f * i / SEARCH; val v = -0.25f + 1.5f * j / SEARCH
            warpEval(u, v, off, f)
            val d = (f[0] - x) * (f[0] - x) + (f[1] - y) * (f[1] - y)
            if (d < bd) { bd = d; bu = u; bv = v }
        }
        return newton(bu, bv) ?: floatArrayOf(bu, bv)
    }

    companion object {
        private const val EPS = 1e-4f
        private const val TOL = 1e-5f
        private const val MAX_NEWTON = 24
        private const val SEARCH = 32
        const val MAX_GRID = 64

        /** Позиция и якобиан кубического Warp в (u, v): out = [x, y, dx/du, dx/dv, dy/du, dy/dv]. */
        fun warpEval(u: Float, v: Float, off: FloatArray, out: FloatArray) {
            val bu = bern(u); val bv = bern(v); val du = dBern(u); val dv = dBern(v)
            var x = u; var y = v; var xu = 1f; var xv = 0f; var yu = 0f; var yv = 1f
            for (j in 0 until 4) for (i in 0 until 4) {
                val k = (j * 4 + i) * 2
                val ox = off[k]; val oy = off[k + 1]
                x += bu[i] * bv[j] * ox; y += bu[i] * bv[j] * oy
                xu += du[i] * bv[j] * ox; xv += bu[i] * dv[j] * ox
                yu += du[i] * bv[j] * oy; yv += bu[i] * dv[j] * oy
            }
            out[0] = x; out[1] = y; out[2] = xu; out[3] = xv; out[4] = yu; out[5] = yv
        }

        private fun bern(t: Float): FloatArray { val s = 1f - t; return floatArrayOf(s * s * s, 3f * s * s * t, 3f * s * t * t, t * t * t) }
        private fun dBern(t: Float): FloatArray { val s = 1f - t; return floatArrayOf(-3f * s * s, 3f * s * s - 6f * s * t, 6f * s * t - 3f * t * t, 3f * t * t) }

        /** Обратная матрица 3x3 (по столбцам); null - вырожденная. */
        fun invert3(m: FloatArray): FloatArray? {
            val a = m[0].toDouble(); val b = m[3].toDouble(); val c = m[6].toDouble()
            val d = m[1].toDouble(); val e = m[4].toDouble(); val f = m[7].toDouble()
            val g = m[2].toDouble(); val h = m[5].toDouble(); val i = m[8].toDouble()
            val det = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g)
            if (abs(det) < 1e-12 || !det.isFinite()) return null
            val r = doubleArrayOf(
                (e * i - f * h), -(d * i - f * g), (d * h - e * g),
                -(b * i - c * h), (a * i - c * g), -(a * h - b * g),
                (b * f - c * e), -(a * f - c * d), (a * e - b * d)
            )
            // r по столбцам: столбец k = (r[k*3], r[k*3+1], r[k*3+2]) - сопряжённая матрица (транспонированная)
            return FloatArray(9) { (r[it] / det).toFloat() }
        }

        /** Обратная деформация слоя [id] по сцене; null - слой не деформирован (хватает аффинной рамки). */
        fun of(scene: SceneData, id: Int): LayerDeformInverse? {
            var h: FloatArray? = null
            val pi = scene.perspIds.indexOf(id)
            if (pi >= 0 && scene.perspData.size >= pi * 9 + 9) {
                val m = scene.perspData.copyOfRange(pi * 9, pi * 9 + 9)
                if (!isIdentity3(m)) h = invert3(m)
            }
            var pos: FloatArray? = null; var uv: FloatArray? = null; var tris: IntArray? = null
            var vOff = 0; var tOff = 0
            for (k in scene.meshIds.indices) {
                val nv = scene.meshCounts.getOrElse(k * 2) { 0 }; val nt = scene.meshCounts.getOrElse(k * 2 + 1) { 0 }
                if (scene.meshIds[k] == id && nv > 0 && nt > 0 &&
                    scene.meshVerts.size >= (vOff + nv) * 4 && scene.meshTris.size >= (tOff + nt) * 3) {
                    val p = FloatArray(nv * 2); val q = FloatArray(nv * 2)
                    var moved = false
                    for (v in 0 until nv) {
                        val o = (vOff + v) * 4
                        val u0 = scene.meshVerts[o]; val v0 = scene.meshVerts[o + 1]
                        val dx = scene.meshVerts[o + 2]; val dy = scene.meshVerts[o + 3]
                        q[v * 2] = u0; q[v * 2 + 1] = v0
                        p[v * 2] = u0 + dx; p[v * 2 + 1] = v0 + dy
                        if (dx != 0f || dy != 0f) moved = true
                    }
                    if (moved) { pos = p; uv = q; tris = scene.meshTris.copyOfRange(tOff * 3, (tOff + nt) * 3) }
                    break
                }
                vOff += nv; tOff += nt
            }
            var warp: FloatArray? = null
            if (tris == null) {
                val wi = scene.warpIds.indexOf(id)
                if (wi >= 0 && scene.warpData.size >= wi * 32 + 32) {
                    val w = scene.warpData.copyOfRange(wi * 32, wi * 32 + 32)
                    if (w.all { it.isFinite() } && w.any { it != 0f }) warp = w
                }
            }
            if (h == null && tris == null && warp == null) return null
            return LayerDeformInverse(h, pos, uv, tris, warp)
        }

        /** Тестам и редактору: обратная деформация по готовым данным (Mesh: по 4 числа на вершину u, v, dx, dy). */
        fun forData(persp: FloatArray? = null, meshVerts: FloatArray? = null, meshTris: IntArray? = null, warp: FloatArray? = null): LayerDeformInverse? {
            val h = persp?.takeIf { !isIdentity3(it) }?.let { invert3(it) }
            var pos: FloatArray? = null; var uv: FloatArray? = null
            if (meshVerts != null && meshTris != null && meshTris.size >= 3) {
                val n = meshVerts.size / 4
                pos = FloatArray(n * 2) { val v = it / 2; meshVerts[v * 4 + (it % 2)] + meshVerts[v * 4 + 2 + (it % 2)] }
                uv = FloatArray(n * 2) { val v = it / 2; meshVerts[v * 4 + (it % 2)] }
            }
            val w = warp?.takeIf { it.size >= 32 && it.any { v -> v != 0f } }
            if (h == null && pos == null && w == null) return null
            return LayerDeformInverse(h, pos, uv, if (pos != null) meshTris else null, w)
        }

        private fun isIdentity3(m: FloatArray): Boolean =
            m.size >= 9 && m[0] == 1f && m[1] == 0f && m[2] == 0f && m[3] == 0f && m[4] == 1f && m[5] == 0f && m[6] == 0f && m[7] == 0f && m[8] == 1f

        /**
         * Углы рамки p00, p10, (p11), p01 (8 чисел, как [SceneData.selectionQuads]) -> доли (u, v) точки холста по
         * аффинной части (p00, p10, p01); null - вырожденная рамка. То же, что MainViewModel.unitOf.
         */
        fun affineUnit(q: FloatArray, x: Float, y: Float): FloatArray? {
            val ex = q[2] - q[0]; val ey = q[3] - q[1]
            val fx = q[6] - q[0]; val fy = q[7] - q[1]
            val det = ex * fy - ey * fx
            if (abs(det) < 1e-6f) return null
            val px = x - q[0]; val py = y - q[1]
            return floatArrayOf((px * fy - py * fx) / det, (ex * py - ey * px) / det)
        }

        /**
         * Точка холста (x, y) -> доли КАРТИНКИ слоя [id] (как раньше давал unitOf по [SceneData.texQuad]), с учётом
         * деформации [inv] и обрезки слоя: рамка видимой части -> обратная деформация -> доли картинки через
         * прямоугольник обрезки (l, t, r, b). Без деформации - прежний ответ.
         */
        fun textureUnit(scene: SceneData, id: Int, x: Float, y: Float, inv: LayerDeformInverse?): FloatArray? {
            if (inv == null) return scene.texQuad(id)?.let { affineUnit(it, x, y) }
            val q = scene.selectionQuads[id] ?: return scene.texQuad(id)?.let { affineUnit(it, x, y) }
            val p = affineUnit(q, x, y) ?: return null
            val b = inv.base(p[0], p[1])
            val ci = scene.cropIds.indexOf(id)
            if (ci >= 0 && scene.cropRects.size >= ci * 4 + 4) {
                val l = scene.cropRects[ci * 4]; val t = scene.cropRects[ci * 4 + 1]
                val r = scene.cropRects[ci * 4 + 2]; val bt = scene.cropRects[ci * 4 + 3]
                return floatArrayOf(l + b[0] * (r - l), t + b[1] * (bt - t))
            }
            return b
        }
    }
}
