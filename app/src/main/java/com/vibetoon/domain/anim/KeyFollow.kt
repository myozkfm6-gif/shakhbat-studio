package com.vibetoon.domain.anim

import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.FrameMath
import com.vibetoon.domain.project.TimeKey
import com.vibetoon.domain.project.VolKey

/**
 * 0.7.7 (дополнение): ключи привязаны к своему элементу таймлайна, а не к номеру кадра.
 *
 * Было: ключи трансформации, эффектов, сетки, пинов, Warp, перспективы, пути и текста лежат на кадрах проекта, а
 * перенос рисунка покадрового слоя (перетаскивание, обмен местами, группа, сдвиг следующих при «+ Кадр», «−/+» длины,
 * вставке, подтяжке) и перенос плашки слоя меняли только рисунки / плашку - ключи оставались на старых кадрах, и
 * анимация «отрывалась» от рисунка.
 *
 * Стало:
 *  - **Рисунок покадрового слоя.** Ключи всех дорожек слоя ([TrackGroups.ids]) внутри экспозиции рисунка
 *    [start, end) едут вместе с ним: перенос и сдвиг - на ту же разницу (относительные позиции сохраняются);
 *    изменение своей длины рисунка ([FrameCell.hold]: «−/+», ручки рамки) - ключи внутри растягиваются / сжимаются
 *    пропорционально, первый кадр рисунка остаётся первым. Ключи вне рисунков (до первого рисунка, в пустых
 *    промежутках) и ключи рисунков, которые не двигались, стоят на месте. Новая экспозиция переехавшего рисунка - его: чужой ключ,
 *    оказавшийся внутри (удалённого рисунка, пустого промежутка), убирается (Undo вернёт).
 *  - **Плашка слоя** (картинка, текст, видео, аудио, группа, символ, кость): при переносе плашки все ключи слоя -
 *    дорожки [TrackGroups.ids], ключи громкости [VolKey], ключи времени символа [TimeKey] - сдвигаются на ту же разницу.
 *    У покадрового слоя рисунки при переносе плашки не двигаются - его ключи тоже (они привязаны к рисункам).
 *
 * Ключ сохраняется целиком (плавность, своя кривая, циклы, маска раздельных ключей, кривые свойств) - меняется только
 * кадр. Чистая логика; запись Undo делает вызывающий (одна на правку, вместе с рисунками / плашкой).
 */
object KeyFollow {
    /**
     * Перемещение одного рисунка: старая экспозиция [s0, e0) -> новая [s1, e1). [scale] - своя длина рисунка изменилась
     * (ключи внутри растягиваются / сжимаются), иначе - сдвиг на s1 - s0; если на новом месте экспозиция короче
     * (рисунок без своей длины тянется до следующего) - сжатие, ключи не уходят в соседний рисунок.
     */
    data class Move(val s0: Int, val e0: Int, val s1: Int, val e1: Int, val scale: Boolean) {
        /** Новый кадр ключа [f] из старой экспозиции. */
        fun map(f: Int): Int {
            val len0 = (e0 - s0).coerceAtLeast(1)
            val len1 = (e1 - s1).coerceAtLeast(1)
            // сдвиг; рисунок без своей длины на новом месте короче (до следующего рисунка ближе) - ключи сжимаются,
            // чтобы не уйти за его конец в чужой рисунок
            if (len0 == len1 || (!scale && len1 > len0)) return f + (s1 - s0)
            // первый кадр остаётся первым, ключи - на той же доле экспозиции, внутри новой [s1, e1)
            return (s1 + ((f - s0).toLong() * len1 / len0).toInt()).coerceIn(s1, s1 + len1 - 1)
        }
    }

    /**
     * Какие рисунки переехали: старые рисунки [old] (длина проекта [oldDuration]) -> новые [new] ([newDuration]).
     * Рисунок узнаётся по файлу (одинаковые файлы - по порядку). Рисунки без изменений, удалённые и новые - не в списке.
     */
    fun cellMoves(old: List<FrameCell>, oldDuration: Int, new: List<FrameCell>, newDuration: Int): List<Move> {
        if (old.isEmpty() || new.isEmpty()) return emptyList()
        val o = old.sortedBy { it.start }
        val n = new.sortedBy { it.start }
        val byFile = HashMap<String, ArrayDeque<FrameCell>>()
        for (c in n) byFile.getOrPut(c.file) { ArrayDeque() }.addLast(c)
        val out = ArrayList<Move>()
        for (c in o) {
            val c1 = byFile[c.file]?.removeFirstOrNull() ?: continue
            val s0 = c.start; val s1 = c1.start
            val e0 = FrameMath.end(o, c, oldDuration)
            val e1 = FrameMath.end(n, c1, newDuration)
            val scale = c.hold != c1.hold && c1.hold > 0
            if (s0 == s1 && (!scale || e0 == e1)) continue
            out += Move(s0, e0, s1, e1, scale)
        }
        return out
    }

    /** Новый кадр ключа [f] или null - ключ не в переехавшем рисунке (стоит на месте). */
    fun mapFrame(f: Int, moves: List<Move>): Int? {
        for (m in moves) if (f >= m.s0 && f < m.e0) return m.map(f)
        return null
    }

    /** Ключи одной дорожки после переезда рисунков [moves] (порядок по кадрам, на кадр не больше одного ключа). */
    fun followKeys(keys: List<Keyframe>, moves: List<Move>): List<Keyframe> {
        if (moves.isEmpty() || keys.isEmpty()) return keys
        val moved = LinkedHashMap<Int, Keyframe>()
        val stay = ArrayList<Keyframe>(keys.size)
        var changed = false
        for (k in keys) {
            val f = mapFrame(k.frame, moves)
            if (f == null) { stay += k; continue }
            if (f != k.frame) changed = true
            moved[f] = if (f == k.frame) k else k.copy(frame = f)   // совпали после сжатия - остаётся более поздний
        }
        if (!changed) return keys
        val out = ArrayList<Keyframe>(keys.size)
        // экспозиция переехавшего рисунка - его: чужой ключ, оказавшийся внутри (удалённого рисунка, пустого промежутка,
        // хвоста соседа без своей длины), не вмешивается в анимацию переехавшего рисунка
        for (k in stay) if (k.frame !in moved && moves.none { k.frame >= it.s1 && k.frame < it.e1 }) out += k
        out += moved.values
        out.sortBy { it.frame }
        return out
    }

    /** Дорожки слоя [layerId] после переезда его рисунков [moves]: ключи всех его дорожек ([TrackGroups.ids]). */
    fun followCells(tracks: Map<Int, AnimationTrack>, layerId: Int, moves: List<Move>): Map<Int, AnimationTrack> {
        if (moves.isEmpty()) return tracks
        var out: HashMap<Int, AnimationTrack>? = null
        for (id in TrackGroups.ids(layerId, tracks)) {
            val tr = tracks[id] ?: continue
            val keys = followKeys(tr.keys, moves)
            if (keys === tr.keys) continue
            if (out == null) out = HashMap(tracks)
            out[id] = AnimationTrack(tr.layerId, keys)
        }
        return out ?: tracks
    }

    /** То же по старым и новым рисункам слоя (см. [cellMoves]). */
    fun followCells(tracks: Map<Int, AnimationTrack>, layerId: Int, old: List<FrameCell>, oldDuration: Int,
                    new: List<FrameCell>, newDuration: Int): Map<Int, AnimationTrack> =
        followCells(tracks, layerId, cellMoves(old, oldDuration, new, newDuration))

    /** Дорожки слоёв [layerIds] со сдвигом всех ключей на [delta] кадров (перенос плашки). */
    fun shiftLayers(tracks: Map<Int, AnimationTrack>, layerIds: Collection<Int>, delta: Int): Map<Int, AnimationTrack> {
        if (delta == 0 || layerIds.isEmpty()) return tracks
        var out: HashMap<Int, AnimationTrack>? = null
        val done = HashSet<Int>()
        for (layer in layerIds) for (id in TrackGroups.ids(layer, tracks)) {
            if (!done.add(id)) continue
            val tr = tracks[id] ?: continue
            if (tr.keys.isEmpty()) continue
            if (out == null) out = HashMap(tracks)
            out[id] = AnimationTrack(tr.layerId, tr.keys.map { it.copy(frame = it.frame + delta) })
        }
        return out ?: tracks
    }

    fun shiftVolume(keys: List<VolKey>, delta: Int): List<VolKey> =
        if (delta == 0 || keys.isEmpty()) keys else keys.map { it.copy(frame = it.frame + delta) }

    fun shiftTime(keys: List<TimeKey>, delta: Int): List<TimeKey> =
        if (delta == 0 || keys.isEmpty()) keys else keys.map { it.copy(frame = it.frame + delta) }
}
