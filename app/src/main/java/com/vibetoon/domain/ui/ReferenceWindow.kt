package com.vibetoon.domain.ui

import kotlin.math.max
import kotlin.math.min

/**
 * Спринт 56: плавающее окно референса (как в ibisPaint). Картинка-образец поверх редактора: её можно двигать за
 * шапку, менять размер за уголок, сворачивать в полоску и закрывать. Это только окно интерфейса - в сцену, кадр,
 * проект и экспорт картинка не попадает. Здесь чистая геометрия в dp (рамка всегда внутри области редактора).
 */
object ReferenceWindow {
    /** Высота шапки (перетаскивание, кнопки) - она же вся высота свёрнутого окна. */
    const val BAR = 32f
    const val MIN_W = 140f
    /** Окно не шире этой доли области редактора. */
    const val MAX_FRACTION = 0.6f
    const val DEFAULT_W = 260f
    const val MARGIN = 8f
    /** Длинная сторона картинки после загрузки, px: окно маленькое, память не тратим. */
    const val MAX_SIDE_PX = 1024

    /** Самая низкая область картинки (0.5.2: высота окна меняется за нижний край и нижние уголки). */
    const val MIN_H = 60f

    /**
     * Рамка окна в dp. [h] - 0.5.2: высота области картинки, заданная пользователем (край/уголок); 0 - по пропорциям
     * картинки (как раньше).
     */
    data class Frame(val x: Float, val y: Float, val w: Float, val collapsed: Boolean = false, val h: Float = 0f)

    /** 0.5.2: за что тянут окно: стороны и нижние уголки (верх - шапка, она двигает окно). */
    enum class Edge(val left: Boolean, val right: Boolean, val bottom: Boolean) {
        LEFT(true, false, false), RIGHT(false, true, false), BOTTOM(false, false, true),
        BOTTOM_LEFT(true, false, true), BOTTOM_RIGHT(false, true, true)
    }

    private fun aspectOf(aspect: Float) = if (aspect.isFinite() && aspect > 0.05f) aspect.coerceAtMost(20f) else 1f

    private fun maxW(areaW: Float) = max(MIN_W, areaW * MAX_FRACTION)

    /** Размер окна (ширина, высота) с шапкой: картинка вписана по ширине, высота не больше области. */
    fun size(f: Frame, aspect: Float, areaW: Float, areaH: Float): Pair<Float, Float> {
        val w = f.w.coerceIn(MIN_W, maxW(areaW))
        if (f.collapsed) return w to BAR
        val imgH = if (f.h.isFinite() && f.h > 0f) max(MIN_H, f.h) else w / aspectOf(aspect)
        val h = min(BAR + imgH, max(BAR + 40f, areaH - 2 * MARGIN))
        return w to h
    }

    /** Окно целиком внутри области (если область меньше окна - прижато к левому верхнему углу). */
    fun clamp(f: Frame, aspect: Float, areaW: Float, areaH: Float): Frame {
        // спринт 61: нечисловые координаты (область ещё не измерена при повороте, испорченная рамка) раньше проходили
        // coerceIn как NaN - окно исчезало с экрана, и вернуть его было нельзя; теперь - угол области и ширина по умолчанию
        val aw = if (areaW.isFinite()) max(0f, areaW) else 0f
        val ah = if (areaH.isFinite()) max(0f, areaH) else 0f
        val w = (if (f.w.isFinite()) f.w else DEFAULT_W).coerceIn(MIN_W, maxW(aw))
        val (_, h) = size(f.copy(w = w), aspect, aw, ah)
        val x = (if (f.x.isFinite()) f.x else 0f).coerceIn(0f, max(0f, aw - w))
        val y = (if (f.y.isFinite()) f.y else 0f).coerceIn(0f, max(0f, ah - h))
        return f.copy(x = x, y = y, w = w)
    }

    /** Верх окна при первом появлении: под верхней строкой (44 dp) и строкой режимов (38 dp), чтобы не закрывать их кнопки. */
    const val TOP_INSET = 90f

    /**
     * Первое появление: сверху у края, противоположного колонке инструментов - справа, а в режиме левши (инструменты
     * справа) - слева (спринт 60). Ниже верхней строки и строки режимов ([topInset]); всегда внутри области.
     */
    fun initial(aspect: Float, areaW: Float, areaH: Float, leftHanded: Boolean = false, topInset: Float = TOP_INSET): Frame {
        val w = DEFAULT_W.coerceIn(MIN_W, maxW(areaW))
        val x = if (leftHanded) MARGIN else areaW - w - MARGIN
        return clamp(Frame(x, if (topInset.isFinite()) max(0f, topInset) else TOP_INSET, w), aspect, areaW, areaH)
    }

    fun moveBy(f: Frame, dx: Float, dy: Float, aspect: Float, areaW: Float, areaH: Float): Frame =
        clamp(f.copy(x = f.x + dx, y = f.y + dy), aspect, areaW, areaH)

    /** Уголок справа снизу: ширина меняется, пропорции картинки сохраняются, окно не вылезает за область. */
    fun resizeBy(f: Frame, dw: Float, aspect: Float, areaW: Float, areaH: Float): Frame {
        if (f.collapsed) return f
        val roomW = max(MIN_W, areaW - f.x)
        val w = (f.w + dw).coerceIn(MIN_W, min(maxW(areaW), roomW))
        return clamp(f.copy(w = w), aspect, areaW, areaH)
    }

    /**
     * 0.5.2: размер за сторону или уголок ([dx], [dy] - сдвиг пальца, dp). Левая сторона двигает левый край (правый
     * стоит на месте), правая - правый, нижняя - высоту области картинки (дальше картинка вписывается в окно и
     * её можно двигать, масштабировать и поворачивать внутри). Ширина - от [MIN_W] до доли [MAX_FRACTION] области,
     * высота - от [MIN_H] до низа области; окно всегда целиком внутри.
     */
    fun resizeEdge(f: Frame, edge: Edge, dx: Float, dy: Float, aspect: Float, areaW: Float, areaH: Float): Frame {
        if (f.collapsed || !dx.isFinite() || !dy.isFinite()) return f
        val c = clamp(f, aspect, areaW, areaH)
        var x = c.x; var w = c.w
        val top = maxW(areaW)
        if (edge.right) w = (w + dx).coerceIn(MIN_W, min(top, max(MIN_W, areaW - x)))
        if (edge.left) {
            val right = x + w
            w = (w - dx).coerceIn(MIN_W, min(top, max(MIN_W, right)))
            x = right - w
        }
        var h = c.h
        if (edge.bottom) {
            val now = size(c, aspect, areaW, areaH).second - BAR
            h = (now + dy).coerceIn(MIN_H, max(MIN_H, areaH - c.y - BAR))
        }
        return clamp(c.copy(x = x, w = w, h = h), aspect, areaW, areaH)
    }

    fun toggleCollapsed(f: Frame, aspect: Float, areaW: Float, areaH: Float): Frame =
        clamp(f.copy(collapsed = !f.collapsed), aspect, areaW, areaH)

    /** Шаг прореживания при декодировании (степень двойки), чтобы длинная сторона была не больше [maxSide]. */
    fun sampleSize(width: Int, height: Int, maxSide: Int = MAX_SIDE_PX): Int {
        if (width <= 0 || height <= 0 || maxSide <= 0) return 1
        var s = 1
        while (max(width, height) / (s * 2) >= maxSide) s *= 2
        return s
    }
}
