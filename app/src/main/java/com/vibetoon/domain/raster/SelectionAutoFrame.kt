package com.vibetoon.domain.raster

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * 0.8.1: выделение в режиме рисования - рамка трансформации открывается сразу по контуру выделенного (как в ibisPaint),
 * плюс правила, из-за которых раньше выделение мелкого фрагмента (глаз персонажа) не появлялось. Чистые функции -
 * unit-тест (Release081DrawingModeTest).
 */
object SelectionAutoFrame {
    /**
     * Полоса вокруг авто-рамки, где касание снаружи ещё вращает её: [BAND] × радиус ручки. Дальше нетронутая авто-рамка
     * закрывается, и касание начинает новое выделение (или снимает выделение тапом) - иначе после каждого выделения
     * холст «залипал» бы на повороте.
     */
    const val BAND = 3.0

    /** Глубина Undo/Redo правок рамки до «Применить». */
    const val HISTORY = 40

    /**
     * Открывать ли рамку сразу: выделение сделано жестом (лассо, прямоугольник, овал, палочка), режим «Новое выделение»
     * (при «Добавить/Вычесть/Пересечь» рамка мешала бы следующему контуру), слой можно трансформировать.
     */
    fun shouldOpen(byGesture: Boolean, replace: Boolean, transformable: Boolean, empty: Boolean): Boolean =
        byGesture && replace && transformable && !empty

    /**
     * Касание снаружи нетронутой авто-рамки дальше полосы поворота отпускает рамку (новое выделение / снять). Тронутую
     * рамку касание не закрывает - правки не теряются, как и у рамки, открытой кнопкой «Трансформ».
     */
    fun releasesOnTouch(auto: Boolean, pristine: Boolean, rotateHit: Boolean, outsideDistance: Double, handleRadius: Double): Boolean =
        auto && pristine && rotateHit && outsideDistance > handleRadius * BAND

    /** Расстояние от точки до рамки (0 - внутри). */
    fun outsideDistance(b: TransformBox.Box, p: TransformBox.P): Double {
        if (TransformBox.inside(b, p)) return 0.0
        var best = Double.MAX_VALUE
        val c = b.corners
        for (i in 0..3) best = min(best, segment(p, c[i], c[(i + 1) % 4]))
        return best
    }

    private fun segment(p: TransformBox.P, a: TransformBox.P, b: TransformBox.P): Double {
        val ex = b.x - a.x; val ey = b.y - a.y
        val len = ex * ex + ey * ey
        val t = if (len < 1e-12) 0.0 else (((p.x - a.x) * ex + (p.y - a.y) * ey) / len).coerceIn(0.0, 1.0)
        return hypot(p.x - (a.x + ex * t), p.y - (a.y + ey * t))
    }

    /**
     * Выход с инструмента или новое выделение при открытой рамке: тронутая авто-рамка применяется (видимый результат
     * не пропадает молча), нетронутая или ручная - отменяется, как раньше.
     */
    fun applyOnLeave(auto: Boolean, identity: Boolean, valid: Boolean): Boolean = auto && !identity && valid

    /**
     * Мягкая маска мелкого или тонкого контура: двоичная маска по порогу половины покрытия может оказаться пустой (глаз
     * в несколько пикселей слоя при сильном зуме, узкая петля) - и выделение молча снималось. Тогда берётся любое
     * ненулевое покрытие. Пустой результат - только у вырожденного контура.
     */
    fun binaryOrAny(soft: ByteArray, half: ByteArray): ByteArray {
        for (v in half) if (v.toInt() != 0) return half
        return ByteArray(soft.size) { if (soft[it].toInt() != 0) 1 else 0 }
    }

    /**
     * Лассо: точка отпускания добавляется, если палец ушёл от последней записанной точки (раньше хвост короче шага
     * записи 4 px терялся - у маленькой петли заметная часть контура).
     */
    fun keepLast(lastX: Float, lastY: Float, x: Float, y: Float): Boolean =
        x.isFinite() && y.isFinite() && hypot(x - lastX, y - lastY) >= 1f

    /** Undo/Redo правок рамки до применения (перенос, поворот, масштаб, опора, числа). */
    class History<T>(private val limit: Int = HISTORY) {
        private val undo = ArrayDeque<T>()
        private val redo = ArrayDeque<T>()
        val canUndo: Boolean get() = undo.isNotEmpty()
        val canRedo: Boolean get() = redo.isNotEmpty()

        /** Правка рамки: [before] - рамка до неё. */
        fun push(before: T) {
            undo.addLast(before); redo.clear()
            while (undo.size > max(1, limit)) undo.removeFirst()
        }

        fun undo(current: T): T? { val p = undo.removeLastOrNull() ?: return null; redo.addLast(current); return p }
        fun redo(current: T): T? { val n = redo.removeLastOrNull() ?: return null; undo.addLast(current); return n }
        fun clear() { undo.clear(); redo.clear() }
    }
}
