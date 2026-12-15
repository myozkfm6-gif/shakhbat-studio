package com.vibetoon.domain.anim

import kotlin.math.abs

/**
 * 0.8.4: флажки (маркеры) таймлайна под музыку - кадры плюс необязательные подписи.
 *
 * Было: флажок - только номер кадра ([com.vibetoon.domain.project.ProjectData.markers]): поставить/убрать на плейхеде
 * и перейти к соседнему. Подписи не было, перенести флажок было нельзя (только убрать и поставить заново), Undo/Redo
 * флажки не возвращали.
 *
 * Стало: подпись флажка («припев», «поза 2») хранится отдельно по кадру ([names], в .tsproj - «markerNames»), флажок
 * переносится долгим нажатием на линейке, переименовывается и удаляется из его меню; все правки - записи Undo/Redo.
 * Список кадров остаётся прежним (те же правила «Вписать между флажками», магнит, переходы) - старые проекты и старые
 * версии приложения читают флажки как раньше. Чистая логика, без Android.
 */
object TimelineFlags {
    /** Наибольшая длина подписи флажка (символы). */
    const val MAX_NAME = 40

    /** Подпись после очистки: пробелы по краям, переводы строк, длина; пустая - подписи нет (null). */
    fun cleanName(raw: String?): String? {
        val s = raw.orEmpty().replace('\n', ' ').replace('\r', ' ').trim()
        if (s.isEmpty()) return null
        return if (s.length > MAX_NAME) s.substring(0, MAX_NAME).trimEnd() else s
    }

    /** Флажки после правки: без отрицательных и повторов, по возрастанию; подписи - только у существующих флажков. */
    fun normalize(frames: Collection<Int>, names: Map<Int, String>): Pair<List<Int>, Map<Int, String>> {
        val list = frames.filter { it >= 0 }.distinct().sorted()
        if (names.isEmpty()) return list to names
        val set = list.toHashSet()
        val kept = names.filter { (f, n) -> f in set && n.isNotBlank() }
        return list to (if (kept.size == names.size) names else kept)
    }

    /** Поставить флажок на кадре [frame] (уже есть - без изменений). */
    fun add(frames: List<Int>, frame: Int): List<Int> =
        if (frame < 0 || frame in frames) frames else (frames + frame).sorted()

    /** Убрать флажок [frame] вместе с подписью. */
    fun remove(frames: List<Int>, names: Map<Int, String>, frame: Int): Pair<List<Int>, Map<Int, String>> =
        (frames - frame) to (if (frame in names) names - frame else names)

    /**
     * Перенести флажок [from] на кадр [to] (в пределах [0, duration)). Подпись едет с ним. На месте [to] уже есть
     * флажок - переносимый с ним сливается (остаётся один, подпись - переносимого, если у него она есть). null - нечего
     * менять (нет такого флажка или кадр тот же).
     */
    fun move(frames: List<Int>, names: Map<Int, String>, from: Int, to: Int, duration: Int): Pair<List<Int>, Map<Int, String>>? {
        if (from !in frames) return null
        val t = to.coerceIn(0, (duration - 1).coerceAtLeast(0))
        if (t == from) return null
        val list = (frames - from).let { if (t in it) it else it + t }.sorted()
        val name = names[from]
        val nm = HashMap(names)
        nm.remove(from)
        if (name != null) nm[t] = name
        return list to nm
    }

    /** Подпись флажка [frame]: [raw] пустое - подпись убирается. null - флажка нет или подпись та же. */
    fun rename(frames: List<Int>, names: Map<Int, String>, frame: Int, raw: String?): Map<Int, String>? {
        if (frame !in frames) return null
        val clean = cleanName(raw)
        if (clean == names[frame]) return null
        return if (clean == null) names - frame else names + (frame to clean)
    }

    /** Флажок под пальцем на линейке: ближайший не дальше [grabPx]; null - мимо. */
    fun hit(frames: List<Int>, x: Float, frameWPx: Float, grabPx: Float): Int? {
        if (frames.isEmpty() || !(frameWPx > 0f) || !x.isFinite()) return null
        var best: Int? = null
        var bestD = Float.MAX_VALUE
        for (f in frames) {
            val d = abs(f * frameWPx - x)
            if (d < bestD) { bestD = d; best = f }
        }
        return best?.takeIf { bestD <= grabPx }
    }

    /** Кадр, на который встанет перетаскиваемый флажок: исходный + сдвиг пальца, в пределах проекта. */
    fun dragTarget(from: Int, dxPx: Float, frameWPx: Float, duration: Int): Int {
        if (!(frameWPx > 0f) || !dxPx.isFinite()) return from
        return (from + Math.round(dxPx / frameWPx)).coerceIn(0, (duration - 1).coerceAtLeast(0))
    }

    /** Подпись в меню и на линейке: своя подпись или «Флажок N» по порядку (N с 1). */
    fun title(frames: List<Int>, names: Map<Int, String>, frame: Int): String =
        names[frame] ?: "Флажок ${frames.indexOf(frame).let { if (it < 0) frames.size + 1 else it + 1 }}"

    /** Кадры флажков после сдвига всего проекта - для будущих операций; флажки за пределами длины убираются. */
    fun clampTo(frames: List<Int>, names: Map<Int, String>, duration: Int): Pair<List<Int>, Map<Int, String>> {
        if (frames.all { it < duration }) return frames to names
        return normalize(frames.filter { it < duration }, names)
    }
}
