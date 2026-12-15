package com.vibetoon.domain.anim

import com.vibetoon.domain.project.Clip
import com.vibetoon.domain.project.FrameCell

/**
 * 0.4.1: динамическая длина таймлайна (как в Alight Motion): длина проекта следует за содержимым у его конца.
 *
 * Было: удлинение последнего рисунка «лесенки» продлевало проект, а укорочение оставляло пустой хвост; правый край
 * плашки слоя упирался в конец проекта (дальше не тянулся), и проект не укорачивался никогда - только в диалоге
 * «Длительность».
 *
 * Стало (настройка «Авто-длина таймлайна», по умолчанию вкл.):
 *  - элемент (рисунок, плашка слоя) уходит за конец - проект удлиняется до его нового конца (не дольше [maxDuration]);
 *  - элемент, доходивший до конца проекта, укорачивается - проект укорачивается до самого длинного остального
 *    содержимого ([othersEnd]), но не короче самого элемента и 1 кадра;
 *  - плашки и сцены, доходившие до конца, тянутся за ним в обе стороны ([follow], [followScenes]); всё остальное -
 *    рисунки со своей длиной, ключи, плашки, кончающиеся раньше, начала плашек и сцен - держит длину: при укорочении
 *    ничего не обрезается и не теряется.
 *  - элемент не у конца проекта меняется - длина проекта не меняется (пустой хвост, заданный вручную, остаётся).
 *
 * Чистая логика, unit-тесты ([com.vibetoon.Release041TimelineTest]). Undo/Redo: вызывающий делает checkpoint до правки -
 * длина проекта, плашки и сцены входят в один снимок.
 */
object TimelineAutoLength {
    /** Ключ настройки «Авто-длина таймлайна» (vt_app, по умолчанию вкл.). */
    const val PREF = "auto_timeline_length"

    /**
     * Длина проекта после правки элемента, конец которого сдвинулся с [oldEnd] на [newEnd] (исключительно, кадры).
     * [auto] выкл. - прежнее поведение: длина не меняется (рост рисунков считает [com.vibetoon.domain.project.FrameRipple]).
     */
    fun resolve(duration: Int, oldEnd: Int, newEnd: Int, othersEnd: Int, maxDuration: Int, auto: Boolean = true): Int {
        val d = duration.coerceAtLeast(1)
        if (!auto) return d
        val cap = maxDuration.coerceAtLeast(1)
        val ne = newEnd.coerceIn(1, cap)
        if (ne > d) return ne
        if (oldEnd >= d && ne < oldEnd) return maxOf(ne, othersEnd.coerceAtMost(d), 1)
        return d
    }

    /**
     * 0.4.3: сдвиг плашек [clips] (переносятся вместе) на [want] кадров: начало не левее 0, конец не правее конца проекта
     * [duration] - или, с авто-длиной ([auto]), не правее [maxDuration]: плашка, растянутая до конца, едет вправо, а
     * проект растёт вслед ([resolve] с концом самой дальней плашки).
     */
    fun clampMove(clips: Collection<Clip>, want: Int, duration: Int, maxDuration: Int, auto: Boolean = true): Int {
        val limit = if (auto) maxOf(duration, maxDuration) else duration
        var delta = want
        for (c in clips) delta = delta.coerceIn(-c.start, (limit - c.end).coerceAtLeast(-c.start))
        return delta
    }

    /**
     * Конец содержимого рисунков слоя, который держит длину проекта: последний рисунок со своей длиной - его конец,
     * без длины (тянется до конца проекта) - кадр после его начала.
     */
    fun cellsHold(cells: List<FrameCell>): Int {
        val last = cells.maxByOrNull { it.start } ?: return 0
        return last.start + maxOf(1, last.hold)
    }

    /** Конец экспозиции последнего рисунка слоя при длине проекта [duration] (без своей длины - конец проекта). */
    fun cellsEnd(cells: List<FrameCell>, duration: Int): Int {
        val last = cells.maxByOrNull { it.start } ?: return 0
        return if (last.hold > 0) last.start + last.hold else maxOf(duration, last.start + 1)
    }

    /** Что держит длину плашка слоя: доходит до конца - только её начало (+1), иначе - её конец. */
    fun clipHold(c: Clip, duration: Int): Int = if (c.end >= duration) c.start + 1 else c.end

    /** Сцена держит длину своим началом (+1): укорочение проекта не удаляет сцены. */
    fun sceneHold(scenes: List<SceneRange>): Int = scenes.maxOfOrNull { it.start + 1 } ?: 0

    /**
     * Самое длинное содержимое проекта, кроме правимого элемента: [clips] (сохранённые плашки других слоёв),
     * [cells] (рисунки других покадровых слоёв), [lastKey] (последний ключ других слоёв, -1 - нет), сцены.
     */
    fun othersEnd(duration: Int, clips: Collection<Clip>, cells: Collection<List<FrameCell>>, lastKey: Int, scenes: List<SceneRange>): Int {
        var end = maxOf(0, lastKey + 1, sceneHold(scenes))
        for (c in clips) end = maxOf(end, clipHold(c, duration))
        for (cs in cells) end = maxOf(end, cellsHold(cs))
        return end
    }

    /** Плашка после смены длины проекта [oldDuration] → [newDuration]: доходившая до конца тянется за ним. */
    fun follow(c: Clip, oldDuration: Int, newDuration: Int): Clip {
        val nd = newDuration.coerceAtLeast(1)
        return when {
            c.end >= oldDuration -> Clip.clamped(c.start, nd, nd, c)
            c.end > nd -> Clip.clamped(c.start, c.end, nd, c)
            else -> c
        }
    }

    /**
     * 0.7.3: плашка после смены длины проекта не авто-длиной - диалог «Длительность», импорт секвенции/GIF/PSD/видео,
     * новая сцена. Как [follow], но звук ([grow] = false) при удлинении проекта остаётся своей длины (за концом звука -
     * тишина). Раньше такие пути меняли только длину проекта: плашка, доходившая до конца короткого проекта (например,
     * 2 с по умолчанию), так и оставалась короткой - слой «обрезался» до старой длины; при укорочении плашка торчала за
     * концом проекта.
     */
    fun resize(c: Clip, oldDuration: Int, newDuration: Int, grow: Boolean = true): Clip =
        if (!grow && newDuration > oldDuration) c else follow(c, oldDuration, newDuration)

    /** Сцены после смены длины проекта: последняя, доходившая до конца, тянется за ним; лишнее обрезается. */
    fun followScenes(scenes: List<SceneRange>, oldDuration: Int, newDuration: Int): List<SceneRange> {
        if (scenes.isEmpty()) return scenes
        val moved = scenes.map { if (it.end >= oldDuration) it.copy(end = newDuration) else it }
        return SceneMath.normalize(moved, newDuration)
    }
}
