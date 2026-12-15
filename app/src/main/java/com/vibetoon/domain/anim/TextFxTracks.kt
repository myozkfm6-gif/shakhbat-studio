package com.vibetoon.domain.anim

import com.vibetoon.domain.project.TextFx
import com.vibetoon.domain.render.LayerTransform
import kotlin.math.abs
import kotlin.math.max

/**
 * 0.6.3: ключи параметров текстовых эффектов - обычные дорожки анимации под «виртуальными» id слоя (как параметры
 * Turbulent и положение на пути). Значение ключа - в [LayerTransform.dx], поэтому интерполяция, плавности, своя кривая
 * Безье, пресеты и физика, редактор кривых с шариком, копирование, сдвиг и удаление ключей работают так же, как у
 * трансформации ([TrackGroups] относит дорожки к слою).
 *
 * Значение параметра на кадре: дорожка с ключами > base (остаётся после удаления последнего ключа) > поле [TextFx].
 */
object TextFxTracks {
    const val ID_BASE = 700_000_000
    /** Мест под параметры на слой (занято [COUNT], остальное - запас без смены id). */
    const val PARAMS = 8
    private const val SPAN = 100_000_000

    const val SHAKE = 0
    const val SHAKE_HZ = 1
    const val BEND = 2
    const val PATH = 3
    const val COUNT = 4

    fun id(layerId: Int, k: Int): Int = ID_BASE + layerId * PARAMS + k
    fun isId(id: Int): Boolean = id >= ID_BASE && id < ID_BASE + SPAN
    fun layerOf(id: Int): Int = (id - ID_BASE) / PARAMS
    fun paramOf(id: Int): Int = (id - ID_BASE) % PARAMS
    fun ids(layerId: Int): IntArray = IntArray(COUNT) { id(layerId, it) }

    /** Значение параметра [k] в самом [TextFx] (без ключей). */
    fun get(fx: TextFx, k: Int): Float = when (k) {
        SHAKE -> fx.shake
        SHAKE_HZ -> fx.shakeHz
        BEND -> fx.pathBend
        PATH -> fx.pathOffset
        else -> 0f
    }

    /** Допустимый диапазон значения: тряска 0..1, частота 1..30 Гц, изгиб -100..100, положение на пути - любое (циклы). */
    fun clamp(k: Int, v: Float): Float {
        val x = if (v.isFinite()) v else 0f
        return when (k) {
            SHAKE -> x.coerceIn(0f, 1f)
            SHAKE_HZ -> x.coerceIn(1f, 30f)
            BEND -> x.coerceIn(-100f, 100f)
            PATH -> x.coerceIn(-10000f, 10000f)
            else -> x
        }
    }

    fun set(fx: TextFx, k: Int, v: Float): TextFx {
        val c = clamp(k, v)
        return when (k) {
            SHAKE -> fx.copy(shake = c)
            SHAKE_HZ -> fx.copy(shakeHz = c)
            BEND -> fx.copy(pathBend = c)
            PATH -> fx.copy(pathOffset = c)
            else -> fx
        }
    }

    /** Значение параметра [k] слоя [layerId] на (дробном) кадре [frame]. */
    fun value(layerId: Int, fx: TextFx, k: Int, frame: Float, tracks: Map<Int, AnimationTrack>, base: Map<Int, LayerTransform>): Float {
        val id = id(layerId, k)
        val tr = tracks[id]
        val v = if (tr != null && !tr.isEmpty()) tr.evaluate(frame)?.dx else base[id]?.dx
        return clamp(k, v ?: get(fx, k))
    }

    /** Есть ли у слоя ключи хоть одного параметра текста. */
    fun has(layerId: Int, tracks: Map<Int, AnimationTrack>): Boolean =
        (0 until COUNT).any { tracks[id(layerId, it)]?.isEmpty() == false }

    /** Задано ли значение параметров дорожками или base (иначе - поля [TextFx]). */
    fun overridden(layerId: Int, tracks: Map<Int, AnimationTrack>, base: Map<Int, LayerTransform>): Boolean =
        (0 until COUNT).any { val i = id(layerId, it); tracks[i]?.isEmpty() == false || base[i] != null }

    /** [fx] со значениями параметров на кадре [frame] (ключи подставлены). Без ключей и base - тот же объект. */
    fun at(layerId: Int, fx: TextFx, frame: Float, tracks: Map<Int, AnimationTrack>, base: Map<Int, LayerTransform>): TextFx {
        if (!overridden(layerId, tracks, base)) return fx
        var out = fx
        for (k in 0 until COUNT) {
            val v = value(layerId, fx, k, frame, tracks, base)
            if (v != get(out, k)) out = set(out, k, v)
        }
        return out
    }

    /**
     * Эффекты для размера блока: тряска и изгиб - самые большие из всех ключей. Размер текстуры не зависит от кадра,
     * поэтому слой не «дышит» и не прыгает, пока ключи меняют силу тряски или изгиб.
     */
    fun box(layerId: Int, fx: TextFx, tracks: Map<Int, AnimationTrack>, base: Map<Int, LayerTransform>): TextFx {
        if (!overridden(layerId, tracks, base)) return fx
        var shake = fx.shake
        var bend = abs(fx.pathBend)
        fun scan(k: Int, f: (Float) -> Unit) {
            val i = id(layerId, k)
            tracks[i]?.keys?.forEach { f(it.dx) }
            base[i]?.let { f(it.dx) }
        }
        scan(SHAKE) { shake = max(shake, clamp(SHAKE, it)) }
        scan(BEND) { bend = max(bend, abs(clamp(BEND, it))) }
        // кривые с выбросом (упругость, перелёт) могут на миг выйти за значение ключа: небольшой запас
        val hasShakeKeys = tracks[id(layerId, SHAKE)]?.isEmpty() == false
        val hasBendKeys = tracks[id(layerId, BEND)]?.isEmpty() == false
        return fx.copy(
            shake = if (hasShakeKeys) (shake * 1.25f).coerceAtMost(1f) else shake,
            pathBend = if (hasBendKeys) (bend * 1.25f).coerceAtMost(100f) else bend   // для запаса высоты важен только модуль
        )
    }

    /**
     * Ключ состояния картинки на кадре: пока он не поменялся, текст не перерисовывается. [now] - эффекты на этом кадре
     * (с ключами), [keyed] - у слоя есть ключи текста. Без ключей и анимации - «static» (как раньше).
     */
    fun stateKey(now: TextFx, keyed: Boolean, t: Float, fps: Int): String {
        val base = now.stateKey(t, fps)
        if (!keyed) return base
        // значения ключей определяют картинку; номер кадра нужен, только если она меняется и без ключей (тряска, скорость)
        return base + ":k" + now.shake + ":" + now.shakeHz + ":" + now.pathBend + ":" + now.pathOffset
    }
}
