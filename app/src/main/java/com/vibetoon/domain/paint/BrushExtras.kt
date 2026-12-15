package com.vibetoon.domain.paint

/** 0.3.0: тип кисти (как в ibisPaint): обычная, акварель (мокрый край, без накопления), двойная (вторая форма из текстуры), обводка (0.8.17). */
enum class BrushType(val gl: Int) { MONO(0), WATERCOLOR(1), DUAL(2),
    /** 0.8.17: «Обводка» - внутри цвет кисти, снаружи кайма темнее; мазок, перекрывший сам себя, - один контур. */
    OUTLINE(3) }

/**
 * 0.3.0: режим смешивания штриха со слоем (запекание Stroke FBO). Все режимы точны для premultiplied-альфы:
 * NORMAL - «поверх», ADD - осветление (линейное), SCREEN - экран, BEHIND - «под» (рисует только по прозрачному).
 */
enum class BrushBlend(val gl: Int) { NORMAL(0), ADD(1), SCREEN(2), BEHIND(3) }

/** Привязка текстуры узора: на холсте (стоит на месте) или к штампу (едет и вращается вместе с ним). */
enum class PatternMode(val gl: Int) { CANVAS(1), DAB(2) }

/**
 * 0.3.0: расширенные параметры кисти (группы как в ibisPaint). Все значения по умолчанию дают прежний штрих -
 * старые кисти и пресеты рисуют пиксель в пиксель так же. Диапазоны - [BrushExtras.sanitize].
 *
 * Базовые: [startThickness]/[endThickness] и [startOpacity]/[endOpacity] - доли толщины/непрозрачности на концах
 * штриха, [startLengthPx]/[endLengthPx] - длина нарастания/спада, [forcedTaper] - 0.4.8: принудительное ослабление
 * для этой кисти включено всегда (палец, мышь и перо), даже если общий режим в «Стилус» выключен; длины сужения без
 * своих у кисти берутся из общих настроек (ForcedTaper), свои start/end у кисти важнее. [blur] - размытие края.
 * Форма: [tipId] - текстура кончика (null - круг/квадрат), [tipStrength] - насколько видна текстура, [initialAngleDeg] -
 * начальный угол, [rotationFollow] - доля поворота вслед за штрихом, [shapeSmoothing] - сглаживание края текстуры.
 * Разброс: [jitterVertical] (поперёк штриха, в диаметрах), [jitterVerticalLimit] (не дальше толщины кисти),
 * [jitterSize], [jitterOpacity], [jitterSpacing], [jitterAngle], [jitterHue], [jitterSaturation], [jitterBrightness].
 * Узор: [patternId], [patternMode], [patternStrength], [patternLower] (нижний предел альфы), [patternScale],
 * [patternAngleDeg], [patternOffsetX]/[patternOffsetY] (px), [patternSmoothing].
 * Динамика: [speedSize] (-100..1000, 100 - нейтрально, см. [SpeedThickness]), [speedOpacity], [speedBlur],
 * [pressureOpacity], [pressureBlur], [pressureGamma] (подстройка нажима).
 * 0.8.19: [pressureGrain] - нажим меняет зерно (как в Krita): слабый нажим - рассыпчатая, зернистая текстура (краска
 * ложится только на «вершины» зерна, к краю штампа - ещё реже), сильный - насыщенная, плотная. [grainShade] - объём
 * текстуры: зерно становится рельефом - густая краска закрывает впадины (покрытие тянется к 1), а впадины темнее
 * цвета кисти (фактура гуаши, мягкие волокна сухого маркера) вместо прозрачных дыр.
 * Настройки: [minSizePx]/[maxSizePx] - пределы толщины, [blend] - режим смешивания.
 */
data class BrushExtras(
    val startThickness: Float = 1f,
    val endThickness: Float = 1f,
    val startOpacity: Float = 1f,
    val endOpacity: Float = 1f,
    val startLengthPx: Float = 0f,
    val endLengthPx: Float = 0f,
    val forcedTaper: Boolean = false,
    val blur: Float = 0f,
    val tipId: String? = null,
    val tipStrength: Float = 1f,
    val initialAngleDeg: Float = 0f,
    val rotationFollow: Float = 0f,
    val shapeSmoothing: Float = 1f,
    val jitterVertical: Float = 0f,
    val jitterVerticalLimit: Boolean = false,
    val jitterSize: Float = 0f,
    val jitterOpacity: Float = 0f,
    val jitterSpacing: Float = 0f,
    val jitterAngle: Float = 0f,
    val jitterHue: Float = 0f,
    val jitterSaturation: Float = 0f,
    val jitterBrightness: Float = 0f,
    val type: BrushType = BrushType.MONO,
    val patternId: String? = null,
    val patternMode: PatternMode = PatternMode.CANVAS,
    val patternStrength: Float = 1f,
    val patternLower: Float = 0f,
    val patternScale: Float = 1f,
    val patternAngleDeg: Float = 0f,
    val patternOffsetX: Float = 0f,
    val patternOffsetY: Float = 0f,
    val patternSmoothing: Float = 1f,
    val speedSize: Int = SpeedThickness.NEUTRAL,
    val speedOpacity: Int = SpeedThickness.NEUTRAL,
    val speedBlur: Float = 0f,
    val pressureOpacity: Float = 0f,
    val pressureBlur: Float = 0f,
    val pressureGamma: Float = 1f,
    val pressureGrain: Float = 0f,
    val grainShade: Float = 0f,
    val minSizePx: Float = BrushMath.MIN_SIZE,
    val maxSizePx: Float = BrushMath.MAX_SIZE,
    val blend: BrushBlend = BrushBlend.NORMAL,
    /**
     * 0.8.23: копия маркера (своя кисть, QR, файл) - общая настройка «Нажим → прозрачность» на неё не действует, как на
     * сам маркер ([PressureOpacity.exempt]). Раньше копия получала новый id и на пере рисовала прозрачнее оригинала.
     * Отдельного ползунка нет: это свойство переходит от маркера к его копиям.
     */
    val flatPressure: Boolean = false
) {
    /** Нужна ли скорость штриха (время точек): экономит работу, когда динамика скорости выключена. */
    val usesSpeed: Boolean get() = speedSize != SpeedThickness.NEUTRAL || speedOpacity != SpeedThickness.NEUTRAL || speedBlur > 0f
    val hasJitter: Boolean get() = jitterVertical > 0f || jitterSize > 0f || jitterOpacity > 0f || jitterSpacing > 0f || jitterAngle > 0f ||
        jitterHue > 0f || jitterSaturation > 0f || jitterBrightness > 0f
    val hasEndTaper: Boolean get() = endLengthPx > 0f && (endThickness < 1f || endOpacity < 1f)
    val hasStartTaper: Boolean get() = startLengthPx > 0f && (startThickness < 1f || startOpacity < 1f)

    companion object {
        const val MAX_TAPER_PX = 2000f
        const val MAX_END_TAPER_PX = 400f   // конец штриха ждёт столько пикселей: больше - заметная задержка
        val DEFAULT = BrushExtras()
        /** 0.8.23: копия маркера без других расширенных параметров - штрих тот же, что у [DEFAULT] (путь версии 0.2). */
        val FLAT = BrushExtras(flatPressure = true)

        /** Без расширенных параметров (флаг маркера [flatPressure] на штрих не влияет). */
        fun isPlain(e: BrushExtras): Boolean = e == DEFAULT || e == FLAT

        /** Сброс расширенных параметров с сохранением флага маркера. */
        fun resetOf(e: BrushExtras): BrushExtras = if (e.flatPressure) FLAT else DEFAULT

        private fun f(v: Float, lo: Float, hi: Float, def: Float): Float = if (v.isNaN()) def else v.coerceIn(lo, hi)

        /** Все числа - в допустимые диапазоны (NaN - значение по умолчанию), min ≤ max толщины. */
        fun sanitize(e: BrushExtras, speedMax: Int = SpeedThickness.MAX_SPRAY): BrushExtras {
            val lo = f(e.minSizePx, BrushMath.MIN_SIZE, BrushMath.MAX_SIZE, BrushMath.MIN_SIZE)
            val hi = f(e.maxSizePx, BrushMath.MIN_SIZE, BrushMath.MAX_SIZE, BrushMath.MAX_SIZE)
            return e.copy(
                startThickness = f(e.startThickness, 0f, 1f, 1f), endThickness = f(e.endThickness, 0f, 1f, 1f),
                startOpacity = f(e.startOpacity, 0f, 1f, 1f), endOpacity = f(e.endOpacity, 0f, 1f, 1f),
                startLengthPx = f(e.startLengthPx, 0f, MAX_TAPER_PX, 0f), endLengthPx = f(e.endLengthPx, 0f, MAX_END_TAPER_PX, 0f),
                blur = f(e.blur, 0f, 1f, 0f),
                tipId = e.tipId?.takeIf { TextureId.valid(it) }, tipStrength = f(e.tipStrength, 0f, 1f, 1f),
                initialAngleDeg = f(e.initialAngleDeg, -180f, 180f, 0f), rotationFollow = f(e.rotationFollow, 0f, 1f, 0f),
                shapeSmoothing = f(e.shapeSmoothing, 0f, 1f, 1f),
                jitterVertical = f(e.jitterVertical, 0f, 2f, 0f), jitterSize = f(e.jitterSize, 0f, 1f, 0f),
                jitterOpacity = f(e.jitterOpacity, 0f, 1f, 0f), jitterSpacing = f(e.jitterSpacing, 0f, 1f, 0f),
                jitterAngle = f(e.jitterAngle, 0f, 1f, 0f), jitterHue = f(e.jitterHue, 0f, 1f, 0f),
                jitterSaturation = f(e.jitterSaturation, 0f, 1f, 0f), jitterBrightness = f(e.jitterBrightness, 0f, 1f, 0f),
                patternId = e.patternId?.takeIf { TextureId.valid(it) }, patternStrength = f(e.patternStrength, 0f, 1f, 1f),
                patternLower = f(e.patternLower, 0f, 1f, 0f), patternScale = f(e.patternScale, 0.1f, 10f, 1f),
                patternAngleDeg = f(e.patternAngleDeg, -180f, 180f, 0f),
                patternOffsetX = f(e.patternOffsetX, -4096f, 4096f, 0f), patternOffsetY = f(e.patternOffsetY, -4096f, 4096f, 0f),
                patternSmoothing = f(e.patternSmoothing, 0f, 1f, 1f),
                speedSize = e.speedSize.coerceIn(SpeedThickness.MIN, speedMax),
                speedOpacity = e.speedOpacity.coerceIn(SpeedThickness.MIN, SpeedThickness.SLIDER_MAX),
                speedBlur = f(e.speedBlur, 0f, 1f, 0f), pressureOpacity = f(e.pressureOpacity, 0f, 1f, 0f),
                pressureBlur = f(e.pressureBlur, 0f, 1f, 0f), pressureGamma = f(e.pressureGamma, 0.2f, 5f, 1f),
                pressureGrain = f(e.pressureGrain, 0f, 1f, 0f), grainShade = f(e.grainShade, 0f, 1f, 0f),
                minSizePx = minOf(lo, hi), maxSizePx = maxOf(lo, hi)
            )
        }
    }
}

/** Идентификатор текстуры кисти: «t» + 16 hex (хэш содержимого) - одинаковые картинки хранятся один раз. */
object TextureId {
    private val RE = Regex("^t[0-9a-f]{16}$")
    fun valid(id: String): Boolean = RE.matches(id)

    /** FNV-1a 64 бит по размеру и байтам яркости. */
    fun of(w: Int, h: Int, gray: ByteArray): String {
        var x = -0x340d631b7bdddcdbL
        fun mix(b: Int) { x = (x xor (b.toLong() and 0xFF)) * 0x100000001b3L }
        mix(w); mix(w shr 8); mix(h); mix(h shr 8)
        for (b in gray) mix(b.toInt())
        return "t" + java.lang.Long.toHexString(x).padStart(16, '0')
    }
}
