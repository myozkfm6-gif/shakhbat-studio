package com.vibetoon.domain.ui

import kotlin.math.cos
import kotlin.math.sin

/**
 * 0.5.2: вид картинки внутри окна референса - как камера холста: сдвиг, масштаб и поворот пальцами или пером, кнопка
 * «Сбросить вид». Картинка сначала вписывается в область окна (как ContentScale.Fit), потом вокруг центра области
 * масштабируется [View.zoom], поворачивается на [View.rotation] (градусы, по часовой) и сдвигается на (panX, panY).
 * Все координаты - пиксели области картинки окна. Точка экрана s = C + T + R(rot) * zoom * fit * (p - центр картинки).
 * Чистые функции - JVM-тесты; та же формула у graphicsLayer (центр трансформации - центр области).
 */
object ReferenceView {
    const val MIN_ZOOM = 0.25f
    const val MAX_ZOOM = 16f

    data class View(val zoom: Float = 1f, val panX: Float = 0f, val panY: Float = 0f, val rotation: Float = 0f) {
        val isIdentity: Boolean get() = zoom == 1f && panX == 0f && panY == 0f && rotation == 0f
    }

    val IDENTITY = View()

    /** Масштаб вписывания картинки [imgW]x[imgH] в область [boxW]x[boxH] (0 - размеров нет). */
    fun fit(boxW: Float, boxH: Float, imgW: Float, imgH: Float): Float {
        if (!(boxW > 0f && boxH > 0f && imgW > 0f && imgH > 0f)) return 0f
        return minOf(boxW / imgW, boxH / imgH)
    }

    /**
     * Жест двумя (или одним) пальцами: центр жеста [cx], [cy] (координаты области), сдвиг центра [dx], [dy], множитель
     * масштаба [zoom] и поворот [rotDeg] за событие. Точка под пальцами остаётся под пальцами.
     */
    fun gesture(v: View, boxW: Float, boxH: Float, cx: Float, cy: Float, dx: Float, dy: Float, zoom: Float, rotDeg: Float): View {
        val z0 = if (zoom.isFinite() && zoom > 0f) zoom else 1f
        val nz = (v.zoom * z0).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val z = nz / v.zoom
        val r = if (rotDeg.isFinite()) rotDeg else 0f
        val ddx = if (dx.isFinite()) dx else 0f
        val ddy = if (dy.isFinite()) dy else 0f
        if (!cx.isFinite() || !cy.isFinite()) return v.copy(panX = v.panX + ddx, panY = v.panY + ddy)
        // T' = c + d + R(r) z (C + T - c) - C
        val ccx = boxW / 2f; val ccy = boxH / 2f
        val ax = ccx + v.panX - cx; val ay = ccy + v.panY - cy
        val rad = Math.toRadians(r.toDouble())
        val cs = cos(rad).toFloat(); val sn = sin(rad).toFloat()
        val bx = (cs * ax - sn * ay) * z; val by = (sn * ax + cs * ay) * z
        return View(nz, cx + ddx + bx - ccx, cy + ddy + by - ccy, normalizeDeg(v.rotation + r))
    }

    /** Угол в (-180, 180]. */
    fun normalizeDeg(d: Float): Float {
        if (!d.isFinite()) return 0f
        var a = d % 360f
        if (a > 180f) a -= 360f
        if (a <= -180f) a += 360f
        return a
    }

    /**
     * Точка области окна ([sx], [sy]) -> пиксель картинки (x, y) или null - мимо картинки (пустое поле окна).
     * Для пипетки по референсу.
     */
    fun toImage(sx: Float, sy: Float, boxW: Float, boxH: Float, imgW: Int, imgH: Int, v: View): Pair<Int, Int>? {
        val k = fit(boxW, boxH, imgW.toFloat(), imgH.toFloat()) * v.zoom
        if (!(k > 0f) || !sx.isFinite() || !sy.isFinite()) return null
        val qx = sx - boxW / 2f - v.panX; val qy = sy - boxH / 2f - v.panY
        val rad = Math.toRadians(-v.rotation.toDouble())
        val cs = cos(rad).toFloat(); val sn = sin(rad).toFloat()
        val px = (cs * qx - sn * qy) / k + imgW / 2f
        val py = (sn * qx + cs * qy) / k + imgH / 2f
        if (!(px >= 0f && py >= 0f && px < imgW && py < imgH)) return null
        return px.toInt().coerceIn(0, imgW - 1) to py.toInt().coerceIn(0, imgH - 1)
    }

    /** Пиксель картинки -> точка области окна (обратная [toImage]; для тестов и подсказок). */
    fun toBox(px: Float, py: Float, boxW: Float, boxH: Float, imgW: Int, imgH: Int, v: View): Pair<Float, Float> {
        val k = fit(boxW, boxH, imgW.toFloat(), imgH.toFloat()) * v.zoom
        val qx = (px - imgW / 2f) * k; val qy = (py - imgH / 2f) * k
        val rad = Math.toRadians(v.rotation.toDouble())
        val cs = cos(rad).toFloat(); val sn = sin(rad).toFloat()
        return (cs * qx - sn * qy + boxW / 2f + v.panX) to (sn * qx + cs * qy + boxH / 2f + v.panY)
    }
}
