package com.vibetoon.domain.ui

import com.vibetoon.domain.raster.RasterMath
import kotlin.math.abs

/**
 * 0.6.0: «Рамка трансформации по рисунку». Рамка с ручками ([LayerHandles]) строится по границам НАРИСОВАННОГО
 * (по альфе), а не по рамке слоя: у слоя-рисунка размером с холст (и у группы из таких слоёв) рамка раньше
 * прилипала к краям холста - ручки уходили за экран, а маленький рисунок нельзя было удобно повернуть и масштабировать.
 *
 * Рамка остаётся в осях слоя (поворот и наклон слоя сохраняются): содержимое переводится в доли (u, v) четырёхугольника
 * слоя, берутся крайние доли, и по ним вырезается часть того же четырёхугольника. Ручка поворота - над верхней
 * стороной этой рамки, поворачивает без масштаба (как и раньше). Выключено - рамка по слою, как до 0.6.0.
 */
object HandleFrame {
    const val PREF = "transform_frame_by_drawing"
    const val DEFAULT = true

    /** Доли (u, v) точки ([x], [y]) в четырёхугольнике [q] (оси - углы 0->1 и 0->3); null - рамка вырождена. */
    fun local(q: FloatArray, x: Float, y: Float): FloatArray? {
        if (q.size < 8) return null
        val ex = q[2] - q[0]; val ey = q[3] - q[1]
        val fx = q[6] - q[0]; val fy = q[7] - q[1]
        val det = ex * fy - ey * fx
        if (!det.isFinite() || abs(det) < 1e-6f) return null
        val dx = x - q[0]; val dy = y - q[1]
        val u = (dx * fy - dy * fx) / det
        val v = (ex * dy - ey * dx) / det
        return if (u.isFinite() && v.isFinite()) floatArrayOf(u, v) else null
    }

    /** Крайние доли [u0, v0, u1, v1] всех углов частей [parts] (по 8 float) в осях [q]; null - частей нет. */
    fun boundsIn(q: FloatArray, parts: List<FloatArray>): FloatArray? {
        var u0 = Float.MAX_VALUE; var v0 = Float.MAX_VALUE; var u1 = -Float.MAX_VALUE; var v1 = -Float.MAX_VALUE
        var any = false
        for (p in parts) {
            if (p.size < 8) continue
            for (i in 0 until 4) {
                val uv = local(q, p[i * 2], p[i * 2 + 1]) ?: return null
                u0 = minOf(u0, uv[0]); v0 = minOf(v0, uv[1]); u1 = maxOf(u1, uv[0]); v1 = maxOf(v1, uv[1])
                any = true
            }
        }
        return if (any) floatArrayOf(u0, v0, u1, v1) else null
    }

    /**
     * Рамка ручек по содержимому: [q] - рамка слоя/группы, [parts] - четырёхугольники нарисованного (у слоя - один, у
     * группы - по одному на слой внутри). null - содержимого нет или оно вырождено (вызывающий берёт рамку слоя).
     */
    fun fit(q: FloatArray, parts: List<FloatArray>): FloatArray? {
        val b = boundsIn(q, parts) ?: return null
        if (b[2] - b[0] < 1e-4f || b[3] - b[1] < 1e-4f) return null
        val out = RasterMath.subQuad(q, b)
        return if (out.all { it.isFinite() }) out else null
    }

    /** Какая рамка у ручек: по рисунку (если включено и содержимое известно) или по слою. */
    fun choose(byDrawing: Boolean, layerQuad: FloatArray, content: FloatArray?): FloatArray =
        if (byDrawing && content != null && content.size >= 8 && content.all { it.isFinite() }) content else layerQuad
}
