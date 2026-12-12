package com.vibetoon.domain.anim

import com.vibetoon.domain.render.LayerTransform

/** Ключевой кадр: номер кадра и трансформация слоя (позиция, масштаб, поворот в радианах). */
data class Keyframe(
    val frame: Int,
    val dx: Float,
    val dy: Float,
    val scaleX: Float,
    val scaleY: Float,
    val rotation: Float,
    val opacity: Float = 1f,
    /** Плавность сегмента от этого ключа к следующему. */
    val easing: EasingType = EasingType.LINEAR,
    /**
     * Своя многоузловая кривая сегмента (формат см. [Curve]; старый формат из 4 чисел тоже читается).
     * Если задана, она важнее [easing].
     */
    val curve: List<Float>? = null
) {
    /** Доля пути значения для доли времени [t] этого сегмента. */
    fun ease(t: Float): Float {
        val c = parsedCurve ?: return easing.apply(t)
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        return c.eval(t)
    }

    /**
     * 0.3.7: кривая сегмента, разобранная один раз на ключ (раньше [Curve.parse] шёл на каждое вычисление кадра каждой
     * дорожки - при скраббинге и воспроизведении это тысячи разборов списка в секунду). Ключ неизменяемый: [copy] даёт
     * новый ключ с новым разбором. В equals / hashCode не входит (свойство тела класса).
     */
    private val parsedCurve: Curve?
        get() {
            val list = curve ?: return null
            val m = memo
            if (m === NO_CURVE) return null
            if (m is Curve) return m
            val c = Curve.parse(list)
            memo = c ?: NO_CURVE   // одна запись ссылки: гонка потоков безвредна (разбор одинаковый)
            return c
        }
    @Transient private var memo: Any? = null

    fun toTransform() = LayerTransform(dx, dy, scaleX, scaleY, rotation, opacity)

    companion object {
        private val NO_CURVE = Any()
        fun of(frame: Int, t: LayerTransform, easing: EasingType = EasingType.LINEAR) =
            Keyframe(frame, t.dx, t.dy, t.scaleX, t.scaleY, t.rotation, t.opacity, easing)
    }
}
