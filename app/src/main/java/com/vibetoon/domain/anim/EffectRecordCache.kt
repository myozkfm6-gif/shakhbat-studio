package com.vibetoon.domain.anim

/**
 * 0.7.2: записи шейдера ([EffectMath.records]) для статичной цепочки эффектов слоя - одни и те же между кадрами.
 * Раньше на каждом кадре Play и прокрутки для каждого слоя с эффектами заново собирались списки записей (по 10 float на
 * эффект), хотя у слоя без ключей параметров и без эффектов, читающих время, они не меняются. Кэш отдаёт прежний
 * список, пока цепочка - тот же объект ([EffectTracks.at] без ключей возвращает исходный список) и цветокоррекция слоя
 * та же. Записи со временем (Wave, Noise, Line Boil, бегущий блик...) кэш не держит - они считаются как раньше.
 * Только для экрана (один поток); экспорт считает записи сам.
 */
class EffectRecordCache {
    private class Entry(val effects: List<Effect>, val adjust: Any?, val records: List<FloatArray>)

    private val map = HashMap<Int, Entry>()
    var hits = 0L
        private set

    /** Записи слоя [id]: [effects] - цепочка на кадре (уже с ключами), [adjust] - цветокоррекция слоя (или null). */
    fun records(id: Int, effects: List<Effect>, adjust: Any?, compute: () -> List<FloatArray>): List<FloatArray> {
        val e = map[id]
        if (e != null && e.effects === effects && e.adjust == adjust) { hits++; return e.records }
        val r = compute()
        if (isStatic(effects)) map[id] = Entry(effects, adjust, r) else map.remove(id)
        return r
    }

    /** Слои, которых больше нет среди слоёв с эффектами, - из кэша (не держим удалённые цепочки). */
    fun retain(ids: Set<Int>) {
        if (map.size > ids.size || map.keys.any { it !in ids }) map.keys.retainAll(ids)
    }

    fun clear() = map.clear()
    val size: Int get() = map.size

    companion object {
        /** Запись эффекта не зависит от времени (как в [EffectMath.records]: время 0). */
        fun isStatic(effects: List<Effect>): Boolean = effects.all { e ->
            when (e.type) {
                EffectMath.LINE_BOIL -> false
                EffectMath.EDGE_GLOW -> e.p.getOrElse(5) { 0f } <= 0f
                EffectMath.CONTOUR_GRADIENT -> e.p.getOrElse(2) { 0f } == 0f
                else -> !EffectMath.usesTime(e.type)
            }
        }
    }
}
