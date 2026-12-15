package com.vibetoon.domain.render

import com.vibetoon.domain.project.Clip

/**
 * 0.7.7 (Honor Pad 10, ~46 картинок и символов): активное освобождение памяти GPU.
 *
 * Раньше текстура скрытого слоя (глаз) или слоя, чья плашка далеко от текущего кадра, оставалась в GPU: вытеснение
 * было только «ленивым» - когда новой загрузке не хватало места, и только среди разрешённых. Формы скрытых символов
 * вообще были закреплены (pinnedForms учитывал все экземпляры, даже скрытые). Отклонённые загрузки повторялись лишь по
 * таймеру и при новой сборке сцены - после «Скройте лишние слои» показ не восстанавливался до перезапуска.
 *
 * Теперь ViewModel после каждой сборки сцены (с задержкой, чтобы быстрые щелчки глазом не гоняли загрузки) просит
 * рендерер освободить:
 *  - текстуры СКРЫТЫХ слоёв (сам слой или любая его группа выключены глазом) - сразу;
 *  - текстуры слоёв, чья плашка дальше [farFrames] от кадра, - когда память занята больше чем на [PRESSURE] или
 *    какая-то загрузка ждёт места.
 * Освобождаются только восстановимые без потерь текстуры (тот же список, что разрешён к вытеснению - TextureEviction),
 * и никогда - текстуры текущей сцены и закреплённые ([keep]: участники видимых символов, формы видимых экземпляров).
 * Рендерер ещё раз проверяет каждую (texbudget::releasable): в сцене, под кистью, изменённые на месте - не трогает.
 * Освобождённая текстура вернётся сама, как только слой снова появится в сцене (TextureResidency.toReload).
 * Здесь - чистая логика (без Android и GL), её проверяют JVM-тесты.
 */
object TextureRelease {
    /** Доля занятого бюджета, после которой освобождаются и текстуры далёких от кадра плашек. */
    const val PRESSURE = 0.7

    /** Задержка освобождения после сборки сцены (мс): повторный щелчок глазом не выгружает и не грузит слой заново. */
    const val DELAY_MS = 700L

    /** «Далеко от кадра»: дальше двух секунд проекта (не меньше 24 кадров). */
    fun farFrames(fps: Int): Int = maxOf(24, fps.coerceAtLeast(1) * 2)

    /** Расстояние (в кадрах) от кадра [frame] до плашки [clip]; 0 - кадр на плашке или плашки нет (слой виден весь проект). */
    fun distance(clip: Clip?, frame: Int): Int {
        if (clip == null || clip.visibleAt(frame)) return 0
        return if (frame < clip.start) clip.start - frame else frame - clip.end + 1
    }

    /** Скрыт ли [id] глазом: сам или любой его предок (группа) по [parentOf]. */
    fun hidden(id: Int, parentOf: (Int) -> Int?, visible: (Int) -> Boolean): Boolean {
        var cur: Int? = id
        var guard = 0
        while (cur != null && cur >= 0 && guard++ < 256) {
            if (!visible(cur)) return true
            cur = parentOf(cur)
        }
        return false
    }

    /** Расстояние до плашки с учётом плашек групп-предков (слой в группе виден только на плашке группы). */
    fun chainDistance(id: Int, frame: Int, parentOf: (Int) -> Int?, clipOf: (Int) -> Clip?): Int {
        var cur: Int? = id
        var d = 0
        var guard = 0
        while (cur != null && cur >= 0 && guard++ < 256) {
            d = maxOf(d, distance(clipOf(cur), frame))
            cur = parentOf(cur)
        }
        return d
    }

    /** Память под давлением: занято не меньше [PRESSURE] бюджета или есть загрузки, ждущие места. */
    fun pressure(used: Long, budget: Long, waiting: Boolean): Boolean =
        waiting || (budget > 0L && used.toDouble() >= budget * PRESSURE)

    /**
     * Что освободить сейчас.
     * [candidates] - восстановимые текстуры, которые сейчас в GPU; [scene] - текстуры текущей сцены; [keep] - закреплённые;
     * [isHidden] / [distanceOf] - для каждого кандидата; [used] / [budget] - занятость памяти текстур;
     * [waiting] - есть загрузки, отклонённые по бюджету (ждут места). Результат отсортирован.
     */
    fun plan(
        candidates: Collection<Int>, scene: Set<Int>, keep: Set<Int>,
        isHidden: (Int) -> Boolean, distanceOf: (Int) -> Int, far: Int,
        used: Long, budget: Long, waiting: Boolean
    ): IntArray {
        val pressure = pressure(used, budget, waiting)
        val out = ArrayList<Int>()
        for (id in candidates) {
            if (id in scene || id in keep) continue
            if (isHidden(id) || (pressure && distanceOf(id) >= far)) out += id
        }
        out.sort()
        return out.toIntArray()
    }

    /**
     * Символы, чьи формы и рисунки участников можно освободить: ни один экземпляр не показан в текущей сцене, и все
     * экземпляры скрыты глазом - или (при давлении на память) все плашки экземпляров далеко от кадра.
     * [instances] - пары (экземпляр, определение); символ без экземпляров сюда не попадает (его решает [plan]).
     */
    fun releasableDefs(
        instances: List<Pair<Int, Int>>, scene: Set<Int>,
        isHidden: (Int) -> Boolean, distanceOf: (Int) -> Int, far: Int, pressure: Boolean
    ): Set<Int> {
        val byDef = LinkedHashMap<Int, MutableList<Int>>()
        for ((inst, def) in instances) byDef.getOrPut(def) { ArrayList() } += inst
        val out = HashSet<Int>()
        for ((def, insts) in byDef) {
            if (insts.any { it in scene }) continue
            val allHidden = insts.all(isHidden)
            val allFar = pressure && insts.all { isHidden(it) || distanceOf(it) >= far }
            if (allHidden || allFar) out += def
        }
        return out
    }

    /** Текстуры форм символов [defs] (кроме закреплённых [pinned]); [formDefs] - текстура формы -> определение. */
    fun formsOf(formDefs: Map<Int, Int>, defs: Set<Int>, pinned: Set<Int>): IntArray {
        if (defs.isEmpty()) return IntArray(0)
        val out = ArrayList<Int>()
        for ((tex, def) in formDefs) if (def in defs && tex !in pinned) out += tex
        out.sort()
        return out.toIntArray()
    }
}
