package com.vibetoon.domain.anim

import com.vibetoon.domain.model.SceneDomain
import com.vibetoon.domain.project.OnionTween

/**
 * 0.6.6: «Отголоски кадров» у группы (и слоя) на костях и сетке.
 *
 * Причина «шлейф только от движения самой группы»: копия группы - копия узлов дерева в позе своего кадра, но кости,
 * null-объекты и слои-родители по привязке (link) - не узлы дерева копии. Привязки у копий не было, скининга тоже
 * (слой на костях без него - не деформирован), поэтому копия повторяла только трансформацию группы.
 *
 * Теперь (как у кальки твиннинга, [OnionTween]) каждая копия получает «водителей»: кости и другие водители, которые
 * движутся (ключи или эффекты у них или выше по цепочке), - виртуальные копии в позе кадра копии; неподвижные остаются
 * настоящими. Привязки и скининг копий переводятся на эти водители, листья на костях получают свой скининг (и сетку -
 * в вызывающем коде). Число водителей ограничено [MAX_DRIVERS] и свободным местом пулов копий: огромный риг не
 * подвешивает кадр, а лишние водители просто остаются настоящими (копия хотя бы деформирована текущей позой).
 *
 * Общий для редактора и экспорта: одно правило - один результат на холсте и в видео.
 */
object EchoRig {
    /** Виртуальных водителей на кадр - не больше (на все отголоски вместе). */
    const val MAX_DRIVERS = 768

    class Rig(
        /** Виртуальные водители: записи копий вне дерева (src - исходный водитель, кадр - кадр копии). */
        val drivers: List<FrameEcho.Copy>,
        /** Привязки копий (копия -> копия водителя или настоящий водитель). */
        val links: Map<Int, Int>,
        /** Скининг листьев-копий (кости переведены на копии костей). */
        val skins: Map<Int, Map<Int, Float>>,
        /** Суставы и концы виртуальных костей (поза привязки - как у исходных). */
        val heads: Map<Int, Pair<Float, Float>>,
        val tails: Map<Int, Pair<Float, Float>>,
        /** Виртуальные кости с независимым поворотом. */
        val independent: Set<Int>,
        /** Виртуальные водители - узлы дерева (null-объект, слой-родитель): копия -> исходный узел. */
        val virtualNodes: Map<Int, Int>
    ) {
        val isEmpty: Boolean get() = drivers.isEmpty() && links.isEmpty() && skins.isEmpty()
    }

    val EMPTY = Rig(emptyList(), emptyMap(), emptyMap(), emptyMap(), emptyMap(), emptySet(), emptyMap())

    /** Таблица [base] с записями [add] (без копирования, если добавлять нечего). */
    fun <V> merge(base: Map<Int, V>, add: Map<Int, V>): Map<Int, V> =
        if (add.isEmpty()) base else if (base.isEmpty()) add else HashMap<Int, V>(base.size + add.size).apply { putAll(base); putAll(add) }

    fun merge(base: Set<Int>, add: Set<Int>): Set<Int> = if (add.isEmpty()) base else if (base.isEmpty()) add else HashSet(base).apply { addAll(add) }

    /**
     * Водители копий [copies] (из [FrameEcho.copies]): [links] - привязки сцены, [skins] - скининг слоёв (слой -> кость
     * -> сила), [heads]/[tails] - суставы и концы костей, [independent] - кости с независимым поворотом, [moves] - у
     * водителя есть ключи или эффекты (поза зависит от кадра).
     */
    fun build(
        copies: List<FrameEcho.Copy>, links: Map<Int, Int>, skins: Map<Int, Map<Int, Float>>,
        heads: Map<Int, Pair<Float, Float>>, tails: Map<Int, Pair<Float, Float>>, independent: Set<Int>,
        moves: (Int) -> Boolean, maxDrivers: Int = MAX_DRIVERS
    ): Rig {
        if (copies.isEmpty() || (links.isEmpty() && skins.isEmpty())) return EMPTY
        // свободные id пулов - после узлов-копий групп этого кадра
        var nextMedia = FrameEcho.GROUP_MEDIA_BASE
        var nextPsd = FrameEcho.GROUP_PSD_BASE
        for (c in copies) {
            if (c.id in FrameEcho.GROUP_MEDIA_BASE until FrameEcho.GROUP_MEDIA_BASE + FrameEcho.GROUP_MEDIA_SIZE) nextMedia = maxOf(nextMedia, c.id + 1)
            else if (c.id in FrameEcho.GROUP_PSD_BASE until FrameEcho.GROUP_PSD_BASE + FrameEcho.GROUP_PSD_SIZE) nextPsd = maxOf(nextPsd, c.id + 1)
        }
        val endMedia = FrameEcho.GROUP_MEDIA_BASE + FrameEcho.GROUP_MEDIA_SIZE
        val endPsd = FrameEcho.GROUP_PSD_BASE + FrameEcho.GROUP_PSD_SIZE
        // одна копия = (владелец, кадр): исходный узел -> id копии; первая запись - образец (непрозрачность, тонировка)
        val groups = LinkedHashMap<Long, HashMap<Int, Int>>()
        val sample = HashMap<Long, FrameEcho.Copy>()
        for (c in copies) {
            val key = (c.owner.toLong() shl 32) or (c.frame.toLong() and 0xffffffffL)
            groups.getOrPut(key) { HashMap() }[c.src] = c.id
            sample.putIfAbsent(key, c)
        }
        val moving = HashMap<Int, Boolean>()
        fun virt(d: Int): Boolean = moving.getOrPut(d) { moves(d) || OnionTween.closure(listOf(d), links).any(moves) }
        val drivers = ArrayList<FrameEcho.Copy>()
        val outLinks = HashMap<Int, Int>()
        val outSkins = HashMap<Int, Map<Int, Float>>()
        val outHeads = HashMap<Int, Pair<Float, Float>>()
        val outTails = HashMap<Int, Pair<Float, Float>>()
        val outIndep = HashSet<Int>()
        val outVirtual = HashMap<Int, Int>()
        for ((key, map) in groups) {
            val srcs = map.keys.toList()
            // водители: цепочки привязок узлов копии, кости их скининга и цепочки этих костей (без самих узлов копии)
            val skinBones = LinkedHashSet<Int>()
            for (s in srcs) skins[s]?.keys?.let { skinBones.addAll(it) }
            val cand = OnionTween.closure(srcs + skinBones, links)
            cand.addAll(skinBones)
            val need = cand.filter { it !in map && virt(it) }
            if (need.isNotEmpty() && drivers.size + need.size <= maxDrivers) {
                val nMedia = need.count { SceneDomain.isMedia(it) }
                if (nextMedia + nMedia <= endMedia && nextPsd + (need.size - nMedia) <= endPsd) {
                    val c0 = sample.getValue(key)
                    for (d in need) {
                        val vid = if (SceneDomain.isMedia(d)) nextMedia++ else nextPsd++
                        map[d] = vid
                        drivers += FrameEcho.Copy(vid, c0.owner, c0.frame, c0.alpha, c0.tint, c0.r, c0.g, c0.b, src = d, leaf = false, top = false)
                        val h = heads[d]
                        if (h != null) {
                            outHeads[vid] = h
                            tails[d]?.let { outTails[vid] = it }
                            if (d in independent) outIndep += vid
                        } else outVirtual[vid] = d
                    }
                }
            }
            // привязки и скининг копий - к копиям водителей (если есть) или к настоящим
            for ((src, cid) in map) {
                links[src]?.let { p -> outLinks[cid] = map[p] ?: p }
                val sk = skins[src] ?: continue
                if (cid in outHeads) continue
                outSkins[cid] = if (sk.keys.none { it in map }) sk else HashMap<Int, Float>(sk.size * 2).apply { for ((b, w) in sk) put(map[b] ?: b, w) }
            }
        }
        if (drivers.isEmpty() && outLinks.isEmpty() && outSkins.isEmpty()) return EMPTY
        return Rig(drivers, outLinks, outSkins, outHeads, outTails, outIndep, outVirtual)
    }
}
