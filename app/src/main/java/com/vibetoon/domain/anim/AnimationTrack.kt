package com.vibetoon.domain.anim

import com.vibetoon.domain.render.LayerTransform

/** Дорожка анимации одного слоя. Неизменяемая: ключи отсортированы, на кадр не больше одного. */
class AnimationTrack(val layerId: Int, val keys: List<Keyframe> = emptyList()) {

    fun keyAt(frame: Int): Keyframe? = keys.firstOrNull { it.frame == frame }

    /** Ставит ключ; если на этом кадре уже есть, заменяет. */
    fun upsert(key: Keyframe) =
        AnimationTrack(layerId, (keys.filter { it.frame != key.frame } + key).sortedBy { it.frame })

    fun remove(frame: Int) = AnimationTrack(layerId, keys.filter { it.frame != frame })

    fun isEmpty() = keys.isEmpty()

    /**
     * Трансформация на кадре: null, если ключей нет. До первого ключа и после последнего
     * значение держится (hold). Между ключами линейная интерполяция (Lerp) всех полей;
     * поворот интерполируется как есть, без приведения к диапазону (0 -> 4π = два оборота).
     */
    fun evaluate(frame: Int): LayerTransform? = evaluate(frame.toFloat())

    /** То же для дробного кадра (ретайминг клипа: скорость, зацикливание). */
    fun evaluate(frame: Float): LayerTransform? {
        if (keys.isEmpty()) return null
        if (split) return evaluateSplit(frame)
        if (frame <= keys.first().frame) return keys.first().toTransform()
        if (frame >= keys.last().frame) return keys.last().toTransform()
        // бинарный поиск: keys[lo].frame <= frame < keys[hi].frame
        var lo = 0
        var hi = keys.size - 1
        while (hi - lo > 1) {
            val mid = (lo + hi) ushr 1
            if (keys[mid].frame <= frame) lo = mid else hi = mid
        }
        val a = keys[lo]
        val b = keys[hi]
        // плавность берётся у левого ключа сегмента
        val t = a.ease((frame - a.frame) / (b.frame - a.frame).toFloat())
        return LayerTransform(
            dx = lerp(a.dx, b.dx, t),
            dy = lerp(a.dy, b.dy, t),
            scaleX = lerp(a.scaleX, b.scaleX, t),
            scaleY = lerp(a.scaleY, b.scaleY, t),
            rotation = lerp(a.rotation, b.rotation, t),
            opacity = lerp(a.opacity, b.opacity, t)
        )
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    /**
     * 0.7.5: у дорожки есть ключи не всех свойств или свои кривые свойств ([Keyframe.split]) - считается по свойствам.
     * Флаг и индексы ключей по свойствам строятся один раз на дорожку (дорожка неизменяемая): кадр воспроизведения,
     * скраббинга и экспорта - бинарный поиск без аллокаций, как раньше. Старые проекты (все ключи полные, без своих
     * кривых свойств) идут прежним быстрым путём.
     */
    val split: Boolean by lazy(LazyThreadSafetyMode.PUBLICATION) { keys.any { it.split } }

    private val channelIndex: Array<IntArray> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        Array(Channels.COUNT) { ch ->
            var n = 0
            for (k in keys) if (k.has(ch)) n++
            val out = IntArray(n)
            var j = 0
            for ((i, k) in keys.withIndex()) if (k.has(ch)) out[j++] = i
            out
        }
    }

    /** Кадры ключей свойства [ch] (для интерфейса и тестов). */
    fun channelFrames(ch: Int): List<Int> = channelIndex.getOrNull(ch)?.map { keys[it].frame }.orEmpty()

    /** Значение свойства [ch] на дробном кадре [frame] (ключи только этого свойства, его кривая). */
    fun channelValue(ch: Int, frame: Float): Float {
        val idx = channelIndex[ch]
        // ключей свойства нет - значение постоянное: хранится в ключах (правка без ключа меняет его у всех)
        if (idx.isEmpty()) return keys.first().value(ch)
        val first = keys[idx[0]]
        if (frame <= first.frame) return first.value(ch)
        val last = keys[idx[idx.size - 1]]
        if (frame >= last.frame) return last.value(ch)
        var lo = 0
        var hi = idx.size - 1
        while (hi - lo > 1) {
            val mid = (lo + hi) ushr 1
            if (keys[idx[mid]].frame <= frame) lo = mid else hi = mid
        }
        val a = keys[idx[lo]]
        val b = keys[idx[hi]]
        val t = a.easeChannel(ch, (frame - a.frame) / (b.frame - a.frame).toFloat())
        return lerp(a.value(ch), b.value(ch), t)
    }

    private fun evaluateSplit(frame: Float) = LayerTransform(
        dx = channelValue(Channels.X, frame),
        dy = channelValue(Channels.Y, frame),
        scaleX = channelValue(Channels.SCALE_X, frame),
        scaleY = channelValue(Channels.SCALE_Y, frame),
        rotation = channelValue(Channels.ROTATION, frame),
        opacity = channelValue(Channels.OPACITY, frame)
    )
}
