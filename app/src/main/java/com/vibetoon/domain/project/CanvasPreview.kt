package com.vibetoon.domain.project

/**
 * 0.3.0: живое превью пропорций холста на экране «Новый проект». Прямоугольник (x, y, w, h) в поле [boxW] x [boxH]:
 * пропорции холста сохраняются, рамка вписана и стоит по центру. Безопасно для любого ввода:
 *  - пусто, ноль, минус, не число - [valid] = false и нейтральный квадрат (форма не прыгает, пока вводят цифры);
 *  - огромные числа и крайние пропорции (1×4096) - сторона не тоньше [MIN_SIDE_PX], чтобы рамка оставалась видимой
 *    (тогда [clamped] = true), и не больше поля.
 */
object CanvasPreview {
    const val MIN_SIDE_PX = 3f

    data class Rect(val x: Float, val y: Float, val w: Float, val h: Float, val valid: Boolean, val clamped: Boolean)

    fun parse(s: String?): Int? = s?.trim()?.takeIf { it.isNotEmpty() && it.length <= 9 && it.all(Char::isDigit) }?.toIntOrNull()?.takeIf { it > 0 }

    fun rect(w: Int?, h: Int?, boxW: Float, boxH: Float): Rect {
        if (!(boxW > 0f && boxH > 0f) || !boxW.isFinite() || !boxH.isFinite()) return Rect(0f, 0f, 0f, 0f, false, false)
        val ok = w != null && h != null && w > 0 && h > 0
        val aspect = if (ok) w!!.toDouble() / h!!.toDouble() else 1.0
        var rw: Float; var rh: Float
        if (aspect >= boxW / boxH) { rw = boxW; rh = (boxW / aspect).toFloat() } else { rh = boxH; rw = (boxH * aspect).toFloat() }
        var clamped = false
        val minSide = minOf(MIN_SIDE_PX, boxW, boxH)
        if (rw < minSide) { rw = minSide; clamped = true }
        if (rh < minSide) { rh = minSide; clamped = true }
        rw = rw.coerceAtMost(boxW); rh = rh.coerceAtMost(boxH)
        val scale = if (ok) 0.92f else 0.6f   // поле вокруг рамки; без размеров - небольшой нейтральный квадрат
        rw *= scale; rh *= scale
        if (!ok) { val s = minOf(rw, rh); rw = s; rh = s }
        return Rect((boxW - rw) / 2f, (boxH - rh) / 2f, rw, rh, ok, clamped)
    }

    /** Подпись ориентации: «Портрет», «Ландшафт», «Квадрат»; null - размеры не заданы. */
    fun orientation(w: Int?, h: Int?): String? = when {
        w == null || h == null || w <= 0 || h <= 0 -> null
        w == h -> "Квадрат"
        w > h -> "Ландшафт"
        else -> "Портрет"
    }
}
