package com.vibetoon.domain.anim

import com.vibetoon.domain.project.Clip
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.FrameMath

/**
 * 0.8.7: плашка группы на таймлайне = отрезок её вложенных слоёв, а не весь таймлайн.
 *
 * Было: у группы без своей записи в «clips» плашка шла от 0 до конца проекта (Clip по умолчанию), даже если внутри
 * короткие слои (умная длина 0.8.6, обрезка, флажки) - группа «растягивалась» на всю шкалу и закрывала соседние плашки.
 *
 * Стало: начало плашки - самое раннее начало вложенного слоя, конец - самый поздний конец (вложенные группы считаются
 * так же, рекурсивно). Пустая группа - короткая безопасная плашка [fallbackLen] кадров с начала (не весь таймлайн).
 * Своя запись группы в «clips» (обрезка края группы) - «ворота»: показывается пересечение ворот и содержимого.
 * Плашка считается из модели при каждом изменении слоёв/плашек/рисунков, поэтому сворачивание папки, перенос,
 * растяжение и обрезка вложенных слоёв, Undo/Redo и загрузка .tsproj сразу дают верную плашку; в файл ничего нового
 * не пишется (старые версии видят проект как раньше). Сворачивание - только вид: на рендер, ключи и GPU не влияет.
 *
 * Чистая логика, unit-тесты (Release087Test).
 */
object GroupSpan {
    /** Короткая плашка пустой группы: 1 секунда проекта (не меньше кадра и не длиннее проекта). */
    fun fallback(duration: Int, fallbackLen: Int): Clip {
        val d = duration.coerceAtLeast(1)
        return Clip(0, fallbackLen.coerceIn(1, d))
    }

    /**
     * Видимый отрезок слоя-листа: его плашка [clip]; цикл - до конца проекта. Покадровый слой ([cells] не пустые) без
     * цикла заканчивается вместе с последним рисунком, если тот короче плашки (своя длина [FrameCell.hold]).
     */
    fun leafRange(clip: Clip, cells: List<FrameCell>, duration: Int): IntArray {
        val d = duration.coerceAtLeast(1)
        val s = clip.start.coerceIn(0, d - 1)
        var e = if (clip.loop) d else clip.end.coerceIn(s + 1, d)
        if (cells.isNotEmpty() && !clip.loop && clip.speed == 1f && !clip.reverse && !clip.freeze) {
            // финальный аудит 0.8.7: концы за один проход, без массива на каждый рисунок
            val ends = FrameMath.endsSorted(cells.sortedBy { it.start }, d)
            var last = Int.MIN_VALUE
            for (x in ends) if (x > last) last = x
            if (last in (s + 1) until e) e = last
        }
        return intArrayOf(s, e)
    }

    /**
     * Отрезок содержимого группы [groupId] без её собственных «ворот»: объединение отрезков детей ([childrenOf]);
     * дети-группы ([isGroup]) - их отрезок с их воротами. null - внутри ничего нет. Повтор id (повреждённый файл)
     * не зацикливает обход.
     */
    fun contentRange(groupId: Int, childrenOf: (Int) -> List<Int>, isGroup: (Int) -> Boolean,
                     leaf: (Int) -> IntArray?, gate: (Int) -> Clip?, duration: Int,
                     seen: MutableSet<Int> = HashSet()): IntArray? {
        if (!seen.add(groupId)) return null
        var s = Int.MAX_VALUE
        var e = Int.MIN_VALUE
        for (c in childrenOf(groupId)) {
            val r = if (isGroup(c)) contentRange(c, childrenOf, isGroup, leaf, gate, duration, seen)?.let { gated(it, gate(c), duration) }
                    else leaf(c)
            if (r == null || r.size < 2 || r[1] <= r[0]) continue
            if (r[0] < s) s = r[0]
            if (r[1] > e) e = r[1]
        }
        return if (s == Int.MAX_VALUE) null else intArrayOf(s, e)
    }

    /** Пересечение содержимого [content] и ворот группы [gate]; пустое пересечение - сами ворота (их видно и можно тянуть). */
    fun gated(content: IntArray, gate: Clip?, duration: Int): IntArray {
        if (gate == null) return content
        val d = duration.coerceAtLeast(1)
        val ge = if (gate.loop) d else gate.end
        val s = maxOf(content[0], gate.start)
        val e = minOf(content[1], ge)
        return if (e > s) intArrayOf(s, e) else intArrayOf(gate.start.coerceIn(0, d - 1), ge.coerceIn(gate.start + 1, d))
    }

    /** Плашка группы для таймлайна (см. описание объекта). Остальные поля - от ворот (если есть). */
    fun bar(groupId: Int, childrenOf: (Int) -> List<Int>, isGroup: (Int) -> Boolean, leaf: (Int) -> IntArray?,
            gate: (Int) -> Clip?, duration: Int, fallbackLen: Int): Clip =
        barOf(contentRange(groupId, childrenOf, isGroup, leaf, gate, duration), gate(groupId), duration, fallbackLen)

    /** Плашка группы по уже посчитанному содержимому [content] (null - пусто) и её воротам [own] - как [bar]. */
    fun barOf(content: IntArray?, own: Clip?, duration: Int, fallbackLen: Int): Clip {
        if (content == null) return own?.let { Clip.clamped(it.start, if (it.loop) duration else it.end, duration, it) } ?: fallback(duration, fallbackLen)
        val r = gated(content, own, duration)
        return (own ?: Clip(r[0], r[1])).copy(start = r[0], end = r[1], loop = false)
    }

    /**
     * Финальный аудит 0.8.7: содержимое ([contentRange]) всех групп [groups] за один обход дерева - отрезок каждой
     * вложенной группы и каждого слоя считается один раз (раньше - заново для каждого предка и ещё раз для плашки:
     * O(групп × глубина) на большом персонаже). Для дерева без циклов результат тот же, что у [contentRange];
     * повреждённый файл с циклом не зацикливает обход (группа «в работе» даёт null).
     */
    fun contentAll(groups: Collection<Int>, childrenOf: (Int) -> List<Int>, isGroup: (Int) -> Boolean,
                   leaf: (Int) -> IntArray?, gate: (Int) -> Clip?, duration: Int): Map<Int, IntArray?> {
        val memo = HashMap<Int, IntArray?>(groups.size * 2)
        val busy = HashSet<Int>()
        fun content(g: Int): IntArray? {
            if (memo.containsKey(g)) return memo[g]
            if (!busy.add(g)) return null
            var s = Int.MAX_VALUE
            var e = Int.MIN_VALUE
            for (c in childrenOf(g)) {
                val r = if (isGroup(c)) content(c)?.let { gated(it, gate(c), duration) } else leaf(c)
                if (r == null || r.size < 2 || r[1] <= r[0]) continue
                if (r[0] < s) s = r[0]
                if (r[1] > e) e = r[1]
            }
            busy.remove(g)
            val out = if (s == Int.MAX_VALUE) null else intArrayOf(s, e)
            memo[g] = out
            return out
        }
        for (g in groups) content(g)
        return memo
    }

    /**
     * Край плашки группы тянут пальцем: новые ворота группы. [edge] 1 - начало ([value] - новый кадр начала), 2 - конец.
     * Край, отпущенный за содержимое ([content]), ворот с этой стороны не ставит (0 или конец проекта): позже удлинённый
     * вложенный слой не прячется за старым краем группы. Обе стороны открыты - null (ворота снимаются, группа снова
     * просто следует за содержимым).
     */
    fun trimGate(old: Clip?, content: IntArray?, edge: Int, value: Int, duration: Int): Clip? {
        val d = duration.coerceAtLeast(1)
        val cs = content?.getOrNull(0) ?: 0
        val ce = content?.getOrNull(1) ?: d
        var s = old?.start ?: 0
        var e = if (old == null || old.loop) d else old.end
        when (edge) {
            1 -> s = value.coerceIn(0, maxOf(0, minOf(ce, e) - 1))
            2 -> e = value.coerceIn(minOf(d, maxOf(cs, s) + 1), d)
            else -> return old
        }
        if (s <= cs) s = 0
        if (e >= ce) e = d
        if (s <= 0 && e >= d) return null
        return Clip.clamped(s, e, d, old?.copy(loop = false))
    }
}
