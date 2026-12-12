package com.vibetoon.domain.raster

import com.vibetoon.domain.project.MediaItem
import com.vibetoon.domain.project.MediaKind
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Sprint 33: перенос выделенных пикселей в рамку [TransformBox] (масштаб, поворот, наклон, искажение по 4 углам).
 * Обратная гомография + билинейная выборка только по выделенным пикселям (premultiplied RGBA, source-over).
 * Как и FreeSelectionTransform: если рамка выходит за слой, операция отклоняется целиком (без обрезки и без смены геометрии слоя).
 */
object SelectionWarp {
    fun prepare(media: MediaItem, rgba: ByteArray, offset: Int, width: Int, height: Int, mask: ByteArray,
                box: TransformBox.Box, budget: Long): ExpandedLayerSnapshot.Change? {
        val n = width.toLong() * height
        if (media.kind != MediaKind.IMAGE || media.vector || media.background || media.cells.isNotEmpty() ||
            width !in 1..2048 || height !in 1..2048 || n > ExpandedSelectionMove.MAX_PIXELS ||
            mask.size.toLong() != n || offset < 0 || offset.toLong() + n * 4 > rgba.size || budget < n * 22 + 8L * 1024 * 1024) return null
        if (!TransformBox.valid(box)) return null
        val src = box.src
        if (src.x < 0 || src.y < 0 || src.x + src.w > width || src.y + src.h > height) return null
        val h = TransformBox.homography(box) ?: return null
        val inv = TransformBox.invert(h) ?: return null
        val xs = box.corners.map { it.x }; val ys = box.corners.map { it.y }
        val left = floor(xs.min()); val right = ceil(xs.max()); val top = floor(ys.min()); val bottom = ceil(ys.max())
        if (left < 0 || top < 0 || right > width || bottom > height || left >= right || top >= bottom) return null
        val before = rgba.copyOfRange(offset, offset + n.toInt() * 4)
        val after = before.copyOf()
        val outMask = ByteArray(mask.size)
        for (i in mask.indices) if (mask[i].toInt() != 0) for (c in 0..3) after[i * 4 + c] = 0
        val acc = DoubleArray(4)
        val at = DoubleArray(6)
        var count = 0
        for (y in top.toInt() until bottom.toInt()) for (x in left.toInt() until right.toInt()) {
            // 0.4.7: билинейно, при уменьшении - усреднение по следу пикселя (RasterSampler), без «лесенок»
            if (!RasterSampler.warpAt(inv, src, x + .5, y + .5, at)) continue
            val cover = RasterSampler.sample(before, 0, width, height, mask, at[0], at[1], at[2], at[3], at[4], at[5], acc)
            if (cover < .5) continue
            val t = y * width + x
            outMask[t] = 1; count++
            RasterSampler.over(after, t * 4, acc)
        }
        if (count == 0) return null
        return ExpandedLayerSnapshot.Change(ExpandedLayerSnapshot.State(media, width, height, before),
            ExpandedLayerSnapshot.State(media, width, height, after), outMask)
    }
}
