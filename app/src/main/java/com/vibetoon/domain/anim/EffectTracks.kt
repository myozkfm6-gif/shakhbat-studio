package com.vibetoon.domain.anim

import com.vibetoon.domain.render.LayerTransform

/** Отдельные дорожки параметров; стабильный slot живёт вместе с экземпляром эффекта. */
object EffectTracks {
    const val SLOTS = 8
    const val PARAMS = 8
    const val MAX_LAYER = (Int.MAX_VALUE - 64) / (SLOTS * PARAMS)

    fun id(layer: Int, slot: Int, param: Int): Int {
        require(layer in 0..MAX_LAYER && slot in 0 until SLOTS && param in 0 until PARAMS)
        return -1 - (layer * SLOTS * PARAMS + slot * PARAMS + param)
    }
    fun belongs(id: Int, layer: Int): Boolean = id < 0 && layer in 0..MAX_LAYER && (-1L - id) / (SLOTS * PARAMS) == layer.toLong()
    fun ids(layer: Int, slot: Int): List<Int> = (0 until PARAMS).map { id(layer, slot, it) }

    /** Исправляет отсутствующие/повторные слоты старых и повреждённых файлов. */
    fun assignSlots(effects: List<Effect>): List<Effect> {
        val used = HashSet<Int>()
        return effects.take(SLOTS).map { e ->
            val slot = e.slot.takeIf { it in 0 until SLOTS && it !in used }
                ?: (0 until SLOTS).first { it !in used }
            used += slot
            e.copy(slot = slot)
        }
    }

    fun at(layer: Int, effects: List<Effect>, anim: Animation, frame: Float): List<Effect> =
        // 0.5.9 (дополнение): без ключей параметров - тот же список (раньше - копия каждого эффекта на каждом кадре Play)
        if (!animated(layer, effects, anim)) effects else effects.map { e ->
        if (layer !in 0..MAX_LAYER || e.slot !in 0 until SLOTS) e else {
            // 0.7.0: варианты «Движения по пути» (Фигура, По касательной) держатся до следующего ключа (у прочих эффектов - как раньше)
            val options = if (e.type == EffectMath.MOVE_PATH) EffectMath.optionMask(e.type) else 0
            e.copy(p = e.p.mapIndexed { i, value ->
                if (i >= PARAMS) value else anim.tracks[id(layer, e.slot, i)]?.let { tr ->
                    if (options and (1 shl i) != 0) held(tr, frame) else tr.evaluate(frame)?.dx
                } ?: value
            })
        }
    }

    /** 0.7.0: значение параметра-варианта на кадре [frame] - ключ слева (до первого ключа - первый), без интерполяции. */
    fun held(track: AnimationTrack, frame: Float): Float? {
        val keys = track.keys
        if (keys.isEmpty()) return null
        var v = keys[0].dx
        for (k in keys) if (k.frame <= frame) v = k.dx else break
        return v
    }

    /** Есть ли у эффектов [effects] слоя [layer] дорожки параметров (иначе [at] возвращает тот же список). */
    fun animated(layer: Int, effects: List<Effect>, anim: Animation): Boolean {
        if (layer !in 0..MAX_LAYER || anim.tracks.isEmpty()) return false
        for (e in effects) if (e.slot in 0 until SLOTS) for (i in 0 until PARAMS) if (anim.tracks.containsKey(id(layer, e.slot, i))) return true
        return false
    }

    /**
     * Интеграл параметра [param] эффекта по кадрам 0..[frame] (значение x кадры). Нужен скоростям (Spin, частота Swing):
     * ключ на скорости не должен скачком менять накопленный угол/фазу.
     */
    private fun integral(layer: Int, effect: Effect, param: Int, anim: Animation, frame: Int): Double {
        val end = frame.coerceAtLeast(0).toFloat()
        val track = if (layer in 0..MAX_LAYER && effect.slot in 0 until SLOTS) anim.tracks[id(layer, effect.slot, param)] else null
        if (track == null || track.keys.isEmpty()) return effect.p.getOrElse(param) { 0f } * end.toDouble()
        var acc = 0.0
        // 0.6.8: границы отрезков без списков и упаковки (вызывается на каждом кадре Play для каждого слоя с эффектом)
        val keys = track.keys
        val bounds = FloatArray(keys.size + 2)
        bounds[0] = 0f; bounds[1] = end
        for (i in keys.indices) bounds[i + 2] = keys[i].frame.toFloat().coerceIn(0f, end)
        bounds.sort()
        val n = 32
        for (j in 1 until bounds.size) {
            val a = bounds[j - 1]; val b = bounds[j]
            if (b <= a) continue
            val step = (b - a) / n
            for (i in 0 until n) acc += track.evaluate(a + (i + 0.5f) * step)!!.dx * step
        }
        return acc
    }

    /** Интеграл скорости Spin: изменение скорости не должно скачком менять угол. */
    fun spinAngle(layer: Int, effects: List<Effect>, anim: Animation, frame: Int, fps: Int): Float {
        var degreeFrames = 0.0
        for (effect in effects) if (effect.type == EffectMath.SPIN) degreeFrames += integral(layer, effect, 0, anim, frame)
        return Math.toRadians(degreeFrames / fps.coerceAtLeast(1)).toFloat()
    }

    /** Угол Swing (радианы) на кадре: фаза - интеграл частоты (ключ частоты не дёргает слой), углы и волна - с ключей. */
    fun swingAngle(layer: Int, effects: List<Effect>, anim: Animation, frame: Int, fps: Int): Float {
        if (effects.none { it.type == EffectMath.SWING }) return 0f
        val cur = at(layer, effects, anim, frame.toFloat())
        var deg = 0.0
        for ((i, e) in effects.withIndex()) if (e.type == EffectMath.SWING) {
            val cycles = integral(layer, e, 0, anim, frame) / fps.coerceAtLeast(1)
            deg += EffectMath.swingDegrees(cur[i].p, cycles)
        }
        return Math.toRadians(deg).toFloat()
    }

    /** Добавка к повороту слоя от эффектов-трансформаций (Spin + Swing), радианы. */
    fun extraRotation(layer: Int, effects: List<Effect>, anim: Animation, frame: Int, fps: Int): Float =
        spinAngle(layer, effects, anim, frame, fps) + swingAngle(layer, effects, anim, frame, fps)

    /**
     * 0.6.4: положение «Движения по пути» (проценты) на кадре: ключевое «Положение» + интеграл «Скорости» (%/с) по
     * кадрам - ключ на скорости не дёргает слой.
     */
    fun movePercent(layer: Int, effect: Effect, current: Effect, anim: Animation, frame: Int, fps: Int): Float =
        current.p.getOrElse(3) { 0f } + (integral(layer, effect, 4, anim, frame) / fps.coerceAtLeast(1)).toFloat()

    /**
     * 0.6.4: трансформация слоя [t0] с CPU-эффектами на кадре [frame]: поворот Spin + Swing и смещение/поворот
     * «Движения по пути» (по касательной). Без таких эффектов - тот же объект (без копий на каждом кадре Play).
     */
    fun applyTransform(layer: Int, effects: List<Effect>, anim: Animation, frame: Int, fps: Int, t0: LayerTransform): LayerTransform {
        // 0.7.4: эффекты-трансформации, выключенные «глазиком», объект не двигают (ключи и параметры остаются)
        if (effects.any { !it.enabled }) return applyTransform(layer, effects.filter { it.enabled }, anim, frame, fps, t0)
        var rot = 0f
        if (effects.any { it.type == EffectMath.SPIN || it.type == EffectMath.SWING }) rot = extraRotation(layer, effects, anim, frame, fps)
        var dx = 0f; var dy = 0f
        if (effects.any { it.type == EffectMath.MOVE_PATH }) {
            val cur = at(layer, effects, anim, frame.toFloat())
            val out = FloatArray(3)
            for ((i, e) in effects.withIndex()) if (e.type == EffectMath.MOVE_PATH) {
                val c = cur[i]
                if (MovePath.place(c.p, movePercent(layer, e, c, anim, frame, fps), out)) { dx += out[0]; dy += out[1]; rot += out[2] }
            }
        }
        if (rot == 0f && dx == 0f && dy == 0f) return t0
        return t0.copy(dx = t0.dx + dx, dy = t0.dy + dy, rotation = t0.rotation + rot)
    }

    /** Линейная часть всех «Осей растяжения» слоя на кадре (в осях слоя, вокруг его опорной точки) или null. */
    fun stretch(layer: Int, effects: List<Effect>, anim: Animation, frame: Int): com.vibetoon.domain.model.Affine2D? {
        if (effects.none { it.type == EffectMath.STRETCH_AXIS && it.enabled }) return null   // 0.7.4: выключенная «глазиком» ось не тянет
        var m: com.vibetoon.domain.model.Affine2D? = null
        for (e in at(layer, effects, anim, frame.toFloat())) if (e.type == EffectMath.STRETCH_AXIS && e.enabled) {
            val s = EffectMath.stretchMatrix(e.p.getOrElse(0) { 1f }, e.p.getOrElse(1) { 0f })
            m = m?.times(s) ?: s
        }
        return m
    }

    /** Растяжения всех слоёв с «Осью растяжения» (вход SceneBuilder). */
    fun stretches(fx: Map<Int, List<Effect>>, anim: Animation, frame: Int): Map<Int, com.vibetoon.domain.model.Affine2D> {
        if (fx.isEmpty()) return emptyMap()
        val out = HashMap<Int, com.vibetoon.domain.model.Affine2D>()
        for ((id, l) in fx) stretch(id, l, anim, frame)?.let { out[id] = it }
        return out
    }

    /**
     * Пакет 26: слои и группы, у которых на кадре [frame] хотя бы одна «Ось растяжения» с включённой «Маской по слою»
     * (растянутое видно только в пределах формы слоя без растяжения). Параметр можно анимировать ключами.
     */
    fun stretchMasks(fx: Map<Int, List<Effect>>, anim: Animation, frame: Int): Set<Int> {
        if (fx.isEmpty()) return emptySet()
        val out = HashSet<Int>()
        for ((id, l) in fx) {
            if (l.none { it.type == EffectMath.STRETCH_AXIS && it.enabled }) continue
            if (at(id, l, anim, frame.toFloat()).any { it.type == EffectMath.STRETCH_AXIS && it.enabled && EffectMath.stretchMasked(it.p) }) out += id
        }
        return out
    }

    fun snapshot(layer: Int, effects: List<Effect>, anim: Animation, frame: Int): Animation {
        if (layer !in 0..MAX_LAYER) return anim
        val current = at(layer, effects, anim, frame.toFloat())
        var result = anim
        for (e in current) if (e.slot in 0 until SLOTS) for (i in e.p.indices.take(PARAMS)) {
            result = result.withKey(id(layer, e.slot, i), frame, LayerTransform(dx = e.p[i]))
        }
        return result
    }

    /**
     * Пакет 9: копия дорожек параметров эффектов слоя [from] на слой [to] (тот же слот): слой, перенесённый в группу,
     * получает её общую цепочку эффектов вместе с ключами - анимация совпадает с соседями. Прежние дорожки [to] в этих
     * слотах заменяются (или удаляются, если у источника их нет).
     */
    fun copyLayerTracks(anim: Animation, from: Int, to: Int, effects: List<Effect>): Animation {
        if (from !in 0..MAX_LAYER || to !in 0..MAX_LAYER || from == to) return anim
        val tracks = anim.tracks.toMutableMap()
        for (e in effects) {
            if (e.slot !in 0 until SLOTS) continue
            for (p in 0 until PARAMS) {
                val src = anim.tracks[id(from, e.slot, p)]
                val dst = id(to, e.slot, p)
                if (src == null) tracks.remove(dst) else tracks[dst] = AnimationTrack(dst, src.keys)
            }
        }
        return anim.copy(tracks = tracks)
    }
}
