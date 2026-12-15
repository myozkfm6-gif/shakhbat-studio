package com.vibetoon.domain.render

/**
 * Спринт 65: согласованность пакетов сцены перед JNI (Kotlin -> C++ / OpenGL ES 3.0).
 *
 * Формат пакетов (см. RenderNative и render/PackPolicy.h):
 *  - сцена: ops по 4 int, params по 8 float на операцию;
 *  - Warp: 32 float на слой; перспектива: 9 float на слой; Turbulent Displace: 4 float на слой;
 *  - эффекты: counts[i] записей по FX_STRIDE (0.7.3: 18, было 10) float на слой, записи слоя идут подряд в порядке стека (снизу вверх: первая
 *    применяется первой); native применяет их тем же порядком, буфер A -> B на каждую запись;
 *  - сетки: [вершин, треугольников] на слой, 4 float на вершину, 3 индекса на треугольник.
 *
 * Native с этого спринта применяет самый длинный целый префикс и отбрасывает записи с NaN — но рассогласование
 * означает ошибку сборки сцены, поэтому редактор пишет его в журнал (один раз на вид ошибки), а тесты проверяют, что
 * SceneBuilder таких пакетов не делает. Чистый класс — unit-тест.
 */
object ScenePack {
    const val OP_STRIDE = 4
    const val PARAM_STRIDE = 8
    const val WARP_STRIDE = 32
    const val PERSP_STRIDE = 9
    const val TURB_STRIDE = 4
    const val FX_STRIDE = com.vibetoon.domain.anim.EffectMath.RECORD   // 0.7.3: 18 (было 10), = vt::pack::kFxStride

    /**
     * Найденные рассогласования (пустой список — пакет согласован). [deep] = false — только длины (дёшево, на каждой
     * новой сцене в GL-потоке); true — ещё индексы треугольников и конечность чисел (тесты, диагностика).
     */
    fun problems(s: SceneData, deep: Boolean = true): List<String> {
        val out = ArrayList<String>()
        if (s.ops.size % OP_STRIDE != 0 || s.params.size != s.ops.size / OP_STRIDE * PARAM_STRIDE) out += "scene"
        if (s.warpData.size != s.warpIds.size * WARP_STRIDE) out += "warps"
        if (s.perspData.size != s.perspIds.size * PERSP_STRIDE) out += "persp"
        if (s.turbData.size != s.turbIds.size * TURB_STRIDE) out += "turb"
        if (s.fxCounts.size != s.fxIds.size || s.fxCounts.any { it < 0 } ||
            s.fxData.size.toLong() != s.fxCounts.sumOf { it.toLong() } * FX_STRIDE) out += "fx"
        if (s.meshCounts.size != s.meshIds.size * 2) out += "meshes"
        else {
            var v = 0L; var t = 0L
            for (i in s.meshIds.indices) {
                val vc = s.meshCounts[i * 2]; val tc = s.meshCounts[i * 2 + 1]
                if (vc <= 0 || vc > 65535 || tc <= 0) { out += "mesh-counts"; break }
                v += vc * 4L; t += tc * 3L
            }
            if (v != s.meshVerts.size.toLong() || t != s.meshTris.size.toLong()) out += "mesh-data"
            else if (deep) {
                var to = 0
                for (i in s.meshIds.indices) {
                    val vc = s.meshCounts[i * 2]; val n = s.meshCounts[i * 2 + 1] * 3
                    if ((to until to + n).any { s.meshTris[it] !in 0 until vc }) { out += "mesh-index"; break }
                    to += n
                }
            }
        }
        if (deep && !(finite(s.warpData) && finite(s.perspData) && finite(s.turbData) && finite(s.fxData) && finite(s.params))) out += "non-finite"
        return out
    }

    /** Записи эффектов слоя [id] в порядке применения (как их прочтёт native). */
    fun effectsOf(s: SceneData, id: Int): List<FloatArray> {
        var o = 0
        for (i in s.fxIds.indices) {
            val c = s.fxCounts.getOrElse(i) { 0 }.coerceAtLeast(0)
            if (s.fxIds[i] == id) return List(c) { k -> s.fxData.copyOfRange(o + k * FX_STRIDE, o + (k + 1) * FX_STRIDE) }
            o += c * FX_STRIDE
        }
        return emptyList()
    }

    private fun finite(a: FloatArray): Boolean { for (x in a) if (!x.isFinite()) return false; return true }
}
