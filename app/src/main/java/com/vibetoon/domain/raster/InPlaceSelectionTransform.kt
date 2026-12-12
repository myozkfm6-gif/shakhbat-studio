package com.vibetoon.domain.raster

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Спринт 64: трансформации выделения «на месте» - внутри текстуры слоя, без смены размера слоя, его рамки, ключей и
 * трансформации. Так работают покадровые (анимационные) слои: все рисунки слоя делят одну рамку, поэтому перенос,
 * отражение, поворот, масштаб, «Свободно», «Наклон», «Искажение» и жест двумя пальцами меняют только пиксели
 * выделенного фрагмента текущего рисунка. Тот же путь годится для слоёв с ключами, трансформацией и свойствами, где
 * расширять текстуру нельзя.
 *
 * Математика та же, что у [RasterMath.moveResult], [SelectionMirror], [FreeSelectionTransform] и [SelectionWarp]
 * (premultiplied RGBA, source-over): внутри границ слоя результат совпадает побайтно. Разница - в краях: при
 * [clip] = true то, что ушло за край рисунка, обрезается (как у холста), иначе операция отклоняется целиком.
 *
 * Результат - один прямоугольник «до/после» (охват старого и нового положения) для одной записи Undo, как у штриха.
 */
object InPlaceSelectionTransform {
    const val MAX_SIDE = 4096

    sealed class Op {
        data class Move(val dx: Int, val dy: Int) : Op()
        data class Mirror(val operation: SelectionMirror.Operation) : Op()
        data class Gesture(val gesture: FreeSelectionTransform.Gesture) : Op()
        data class Warp(val box: TransformBox.Box) : Op()
    }

    enum class Failure { BAD_INPUT, EMPTY_SELECTION, NO_MOVE, OUT_OF_LAYER, OFF_LAYER, DEGENERATE, MEMORY, NOTHING_SELECTED_MOVED }

    /** [mask] - новая маска выделения (размер слоя); [changed] = false - пиксели не изменились (пустое выделение). */
    class Patch(val rect: IRect, val before: ByteArray, val after: ByteArray, val mask: ByteArray, val clipped: Boolean, val changed: Boolean)

    class Outcome(val patch: Patch?, val failure: Failure?) {
        val ok get() = patch != null
    }

    /** Память на операцию: две копии охвата и маска с запасом. */
    fun budgetNeeded(width: Int, height: Int): Long = width.toLong() * height * 10L + 8L * 1024 * 1024

    private fun fail(f: Failure) = Outcome(null, f)

    fun apply(rgba: ByteArray, offset: Int, width: Int, height: Int, mask: ByteArray, op: Op, clip: Boolean,
              budget: Long = Long.MAX_VALUE): Outcome {
        val n = width.toLong() * height
        if (width !in 1..MAX_SIDE || height !in 1..MAX_SIDE || mask.size.toLong() != n || offset < 0 ||
            offset.toLong() + n * 4 > rgba.size.toLong()) return fail(Failure.BAD_INPUT)
        if (budget < budgetNeeded(width, height)) return fail(Failure.MEMORY)
        val b = RasterMath.bounds(mask, width, height) ?: return fail(Failure.EMPTY_SELECTION)

        // Область назначения (может выходить за слой) и подготовка выборки.
        var l: Long; var t: Long; var r: Long; var btm: Long
        var mirrorLeft = 0; var mirrorTop = 0; var outW = 0; var outH = 0
        var matrix: FreeSelectionTransform.Matrix? = null
        var inverse: DoubleArray? = null
        when (op) {
            is Op.Move -> {
                if (op.dx == 0 && op.dy == 0) return fail(Failure.NO_MOVE)
                l = b.x.toLong() + op.dx; t = b.y.toLong() + op.dy; r = l + b.w; btm = t + b.h
            }
            is Op.Mirror -> {
                val o = op.operation
                val rotated = o == SelectionMirror.Operation.ROTATE_CW || o == SelectionMirror.Operation.ROTATE_CCW
                val scaling = o == SelectionMirror.Operation.SCALE_HALF || o == SelectionMirror.Operation.SCALE_DOUBLE
                outW = when (o) { SelectionMirror.Operation.ROTATE_CW, SelectionMirror.Operation.ROTATE_CCW -> b.h; SelectionMirror.Operation.SCALE_HALF -> (b.w + 1) / 2; SelectionMirror.Operation.SCALE_DOUBLE -> b.w * 2; else -> b.w }
                outH = when (o) { SelectionMirror.Operation.ROTATE_CW, SelectionMirror.Operation.ROTATE_CCW -> b.w; SelectionMirror.Operation.SCALE_HALF -> (b.h + 1) / 2; SelectionMirror.Operation.SCALE_DOUBLE -> b.h * 2; else -> b.h }
                mirrorLeft = if (rotated || scaling) Math.floorDiv(2 * b.x + b.w - outW, 2) else b.x
                mirrorTop = if (rotated || scaling) Math.floorDiv(2 * b.y + b.h - outH, 2) else b.y
                l = mirrorLeft.toLong(); t = mirrorTop.toLong(); r = l + outW; btm = t + outH
            }
            is Op.Gesture -> {
                val m = FreeSelectionTransform.matrix(op.gesture) ?: return fail(Failure.DEGENERATE)
                matrix = m
                val cs = listOf(b.x.toDouble() to b.y.toDouble(), (b.x + b.w).toDouble() to b.y.toDouble(),
                    b.x.toDouble() to (b.y + b.h).toDouble(), (b.x + b.w).toDouble() to (b.y + b.h).toDouble())
                val xs = cs.map { (x, y) -> m.x(x, y) }; val ys = cs.map { (x, y) -> m.y(x, y) }
                if ((xs + ys).any { !it.isFinite() }) return fail(Failure.DEGENERATE)
                l = floor(xs.min()).toLong(); r = ceil(xs.max()).toLong(); t = floor(ys.min()).toLong(); btm = ceil(ys.max()).toLong()
            }
            is Op.Warp -> {
                val box = op.box
                if (!TransformBox.valid(box)) return fail(Failure.DEGENERATE)
                val src = box.src
                if (src.x < 0 || src.y < 0 || src.x + src.w > width || src.y + src.h > height) return fail(Failure.BAD_INPUT)
                val h = TransformBox.homography(box) ?: return fail(Failure.DEGENERATE)
                inverse = TransformBox.invert(h) ?: return fail(Failure.DEGENERATE)
                val xs = box.corners.map { it.x }; val ys = box.corners.map { it.y }
                l = floor(xs.min()).toLong(); r = ceil(xs.max()).toLong(); t = floor(ys.min()).toLong(); btm = ceil(ys.max()).toLong()
            }
        }
        if (l >= r || t >= btm) return fail(Failure.DEGENERATE)
        val outside = l < 0 || t < 0 || r > width || btm > height
        if (outside && !clip) return fail(Failure.OUT_OF_LAYER)
        val cl = max(l, 0L).toInt(); val ct = max(t, 0L).toInt()
        val cr = min(r, width.toLong()).toInt(); val cb = min(btm, height.toLong()).toInt()
        if (cl >= cr || ct >= cb) return fail(Failure.OFF_LAYER)

        // Охват изменений: старое место выделения + видимая часть нового.
        val ux = min(b.x, cl); val uy = min(b.y, ct)
        val uw = max(b.x + b.w, cr) - ux; val uh = max(b.y + b.h, cb) - uy
        val before = ByteArray(uw * uh * 4)
        for (yy in 0 until uh) System.arraycopy(rgba, offset + ((uy + yy) * width + ux) * 4, before, yy * uw * 4, uw * 4)
        val after = before.copyOf()
        // вырезали выделенное
        for (y in b.y until b.y + b.h) for (x in b.x until b.x + b.w) {
            if (mask[y * width + x].toInt() == 0) continue
            val d = ((y - uy) * uw + (x - ux)) * 4
            after[d] = 0; after[d + 1] = 0; after[d + 2] = 0; after[d + 3] = 0
        }
        val outMask = ByteArray(mask.size)
        var count = 0
        fun put(x: Int, y: Int, k: Int) {   // nearest: исходный пиксель k поверх остатка
            val d = ((y - uy) * uw + (x - ux)) * 4
            val p = offset + k * 4
            val alpha = rgba[p + 3].toInt() and 255; val inv = 255 - alpha
            for (c in 0..3) after[d + c] = min(255, (rgba[p + c].toInt() and 255) + (after[d + c].toInt() and 255) * inv / 255).toByte()
            outMask[y * width + x] = 1; count++
        }
        val acc = DoubleArray(4)
        val at = DoubleArray(6)
        // 0.4.7: ½/2× и жест - цвет билинейно/по площади (RasterSampler), как в SelectionMirror/FreeSelectionTransform
        fun putSampled(x: Int, y: Int) {
            val d = ((y - uy) * uw + (x - ux)) * 4
            RasterSampler.over(after, d, acc)
            outMask[y * width + x] = 1; count++
        }
        for (y in ct until cb) for (x in cl until cr) {
            when (op) {
                is Op.Move -> {
                    val sx = x - op.dx; val sy = y - op.dy
                    if (sx !in 0 until width || sy !in 0 until height) continue
                    val k = sy * width + sx
                    if (mask[k].toInt() != 0) put(x, y, k)
                }
                is Op.Mirror -> {
                    val u = x - mirrorLeft; val v = y - mirrorTop
                    if (u !in 0 until outW || v !in 0 until outH) continue
                    val (sx, sy) = when (op.operation) {
                        SelectionMirror.Operation.FLIP_X -> (b.w - 1 - u) to v
                        SelectionMirror.Operation.FLIP_Y -> u to (b.h - 1 - v)
                        SelectionMirror.Operation.ROTATE_CW -> v to (b.h - 1 - u)
                        SelectionMirror.Operation.ROTATE_CCW -> (b.w - 1 - v) to u
                        SelectionMirror.Operation.SCALE_HALF, SelectionMirror.Operation.SCALE_DOUBLE ->
                            (((u + .5f) * b.w / outW).toInt().coerceAtMost(b.w - 1)) to (((v + .5f) * b.h / outH).toInt().coerceAtMost(b.h - 1))
                    }
                    val k = (b.y + sy) * width + b.x + sx
                    if (mask[k].toInt() == 0) continue
                    val o = op.operation
                    if (o == SelectionMirror.Operation.SCALE_HALF || o == SelectionMirror.Operation.SCALE_DOUBLE) {
                        SelectionMirror.scaleColor(rgba, offset, width, height, mask, b, outW, outH, u, v, k, acc)
                        putSampled(x, y)
                    } else put(x, y, k)
                }
                is Op.Gesture -> {
                    val m = matrix!!
                    val d = m.a * m.a + m.b * m.b
                    val dx = x + .5 - m.tx; val dy = y + .5 - m.ty
                    val fx = (m.a * dx + m.b * dy) / d; val fy = (-m.b * dx + m.a * dy) / d
                    val sx = floor(fx).toInt(); val sy = floor(fy).toInt()
                    if (sx !in 0 until width || sy !in 0 until height) continue
                    val k = sy * width + sx
                    if (mask[k].toInt() == 0) continue
                    FreeSelectionTransform.sampleGesture(m, d, rgba, width, height, mask, fx, fy, k, acc, offset)
                    putSampled(x, y)
                }
                is Op.Warp -> {
                    if (!RasterSampler.warpAt(inverse!!, op.box.src, x + .5, y + .5, at)) continue
                    val cover = RasterSampler.sample(rgba, offset, width, height, mask, at[0], at[1], at[2], at[3], at[4], at[5], acc)
                    if (cover < .5) continue
                    putSampled(x, y)
                }
            }
        }
        if (count == 0) return fail(Failure.NOTHING_SELECTED_MOVED)
        return Outcome(Patch(IRect(ux, uy, uw, uh), before, after, outMask, outside, !before.contentEquals(after)), null)
    }

    /** Применить патч к полному снимку слоя (для проверок и предпросмотра): копия с заменённым прямоугольником. */
    fun applyTo(rgba: ByteArray, offset: Int, width: Int, patch: Patch): ByteArray {
        val out = rgba.copyOf()
        val r = patch.rect
        for (yy in 0 until r.h) System.arraycopy(patch.after, yy * r.w * 4, out, offset + ((r.y + yy) * width + r.x) * 4, r.w * 4)
        return out
    }
}
