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
    val curve: List<Float>? = null,
    /**
     * 0.7.5: какие свойства этот ключ задаёт ([Channels], биты X, Y, масштаб X/Y, поворот, прозрачность). По умолчанию -
     * все (как все ключи до 0.7.5). Ключ только поворота не трогает положение: для X значение идёт между ключами,
     * у которых есть бит X. Значения незаданных свойств хранятся (текущее значение на момент ключа) - старые версии
     * приложения, не знающие маски, читают такой ключ без скачков.
     */
    val mask: Int = Channels.ALL,
    /**
     * 0.7.5: свои кривые отдельных свойств сегмента (номер свойства [Channels] -> кривая в формате [Curve]). Свойство
     * без своей кривой идёт по общей [curve] / [easing]. null - своих кривых нет.
     */
    val channelCurves: Map<Int, List<Float>>? = null
) {
    /** Доля пути значения для доли времени [t] этого сегмента. */
    fun ease(t: Float): Float {
        val c = parsedCurve ?: return easing.apply(t)
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        return c.evalFast(t)
    }

    /** 0.7.5: доля пути свойства [ch] (своя кривая свойства, иначе общая). */
    fun easeChannel(ch: Int, t: Float): Float {
        val cc = channelCurves ?: return ease(t)
        val list = cc[ch] ?: return ease(t)
        val c = channelCurve(ch, list) ?: return ease(t)
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        return c.evalFast(t)
    }

    /** Есть ли у ключа свойство [ch]. */
    fun has(ch: Int): Boolean = mask and (1 shl ch) != 0

    /** Значение свойства [ch] ([Channels]). */
    fun value(ch: Int): Float = when (ch) {
        Channels.X -> dx
        Channels.Y -> dy
        Channels.SCALE_X -> scaleX
        Channels.SCALE_Y -> scaleY
        Channels.ROTATION -> rotation
        else -> opacity
    }

    /** Ключ задаёт не все свойства или у него есть свои кривые свойств - дорожке нужен поканальный расчёт. */
    val split: Boolean get() = mask != Channels.ALL || channelCurves != null

    /**
     * 0.3.7: кривая сегмента, разобранная один раз на ключ (раньше [Curve.parse] шёл на каждое вычисление кадра каждой
     * дорожки - при скраббинге и воспроизведении это тысячи разборов списка в секунду). Ключ неизменяемый: [copy] даёт
     * новый ключ с новым разбором. В equals / hashCode не входит (свойство тела класса).
     * 0.7.5: разбор общий для одинаковых списков ([CurveCache]) - у сотен дорожек ромба одна кривая и одна таблица.
     */
    private val parsedCurve: Curve?
        get() {
            val list = curve ?: return null
            val m = memo
            if (m === NO_CURVE) return null
            if (m is Curve) return m
            val c = CurveCache.parse(list)
            memo = c ?: NO_CURVE   // одна запись ссылки: гонка потоков безвредна (разбор одинаковый)
            return c
        }
    @Transient private var memo: Any? = null
    @Transient private var chMemo: Array<Any?>? = null

    private fun channelCurve(ch: Int, list: List<Float>): Curve? {
        if (ch !in 0 until Channels.COUNT) return null
        val arr = chMemo ?: arrayOfNulls<Any?>(Channels.COUNT).also { chMemo = it }
        val m = arr[ch]
        if (m === NO_CURVE) return null
        if (m is Curve) return m
        val c = CurveCache.parse(list)
        arr[ch] = c ?: NO_CURVE
        return c
    }

    fun toTransform() = LayerTransform(dx, dy, scaleX, scaleY, rotation, opacity)

    companion object {
        private val NO_CURVE = Any()
        fun of(frame: Int, t: LayerTransform, easing: EasingType = EasingType.LINEAR) =
            Keyframe(frame, t.dx, t.dy, t.scaleX, t.scaleY, t.rotation, t.opacity, easing)
    }
}

/**
 * 0.7.5: свойства трансформации как отдельные дорожки ключей (как в Alight Motion: у Move, Rotate, Scale, Opacity - свои
 * ключи и свои графики). Номера - биты [Keyframe.mask]; группы для интерфейса - [GROUPS] (масштаб X и Y - одно свойство
 * «Масштаб», как в AM; при неравномерном масштабе их кривые всё равно общие у группы).
 */
object Channels {
    const val X = 0
    const val Y = 1
    const val SCALE_X = 2
    const val SCALE_Y = 3
    const val ROTATION = 4
    const val OPACITY = 5
    const val COUNT = 6
    const val ALL = (1 shl COUNT) - 1
    const val POSITION = (1 shl X) or (1 shl Y)
    const val SCALE = (1 shl SCALE_X) or (1 shl SCALE_Y)

    fun bit(ch: Int): Int = 1 shl ch

    /** Группы свойств для интерфейса: маска -> название. */
    val GROUPS: List<Pair<Int, String>> = listOf(
        bit(X) to "Положение X", bit(Y) to "Положение Y", bit(ROTATION) to "Поворот",
        SCALE to "Масштаб", bit(OPACITY) to "Прозрачность"
    )

    fun title(group: Int): String = if (group == ALL) "Все свойства" else GROUPS.firstOrNull { it.first == group }?.second ?: "Свойства"

    /** Свойства, которые отличаются у [a] и [b] (правка жестом или числом меняет только их). */
    fun changed(a: LayerTransform, b: LayerTransform): Int {
        var m = 0
        if (a.dx != b.dx) m = m or bit(X)
        if (a.dy != b.dy) m = m or bit(Y)
        if (a.scaleX != b.scaleX) m = m or bit(SCALE_X)
        if (a.scaleY != b.scaleY) m = m or bit(SCALE_Y)
        if (a.rotation != b.rotation) m = m or bit(ROTATION)
        if (a.opacity != b.opacity) m = m or bit(OPACITY)
        return m
    }

    /** Трансформация: свойства из маски [m] - из [src], остальные - из [rest]. */
    fun merge(rest: LayerTransform, src: LayerTransform, m: Int) = LayerTransform(
        dx = if (m and bit(X) != 0) src.dx else rest.dx,
        dy = if (m and bit(Y) != 0) src.dy else rest.dy,
        scaleX = if (m and bit(SCALE_X) != 0) src.scaleX else rest.scaleX,
        scaleY = if (m and bit(SCALE_Y) != 0) src.scaleY else rest.scaleY,
        rotation = if (m and bit(ROTATION) != 0) src.rotation else rest.rotation,
        opacity = if (m and bit(OPACITY) != 0) src.opacity else rest.opacity
    )
}
