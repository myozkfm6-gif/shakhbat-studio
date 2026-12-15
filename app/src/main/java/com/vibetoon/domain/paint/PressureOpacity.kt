package com.vibetoon.domain.paint

/**
 * 0.8.20: общая настройка пера «Нажим → прозрачность» (вкладка «Стилус» и быстрые настройки пера), как в Krita:
 * слабый нажим - кисть заметно прозрачнее, сильный - полная плотность. Значение 0..100 (%) - нижняя граница силы
 * для всех кистей: у кисти действует max(своё «Нажим → прозрачность» из «Студии кистей», общая настройка).
 * 0 - только значения самих кистей (как до 0.8.20).
 *
 * Не действует: на палец и мышь (нажим всегда 1), на маркер (ровная заливка - так задумано), на «Обводку» (поле
 * расстояния, прозрачность ломала бы кайму), на ластик и заливку. Формула в штампах - [DabStroker]:
 * flow *= 1 - k * (1 - нажим). Чистые функции - unit-тест.
 */
object PressureOpacity {
    const val PREF = "pressure_opacity"
    const val MIN = 0
    const val MAX = 100
    /** По умолчанию: при лёгком нажиме (0.2) кисть примерно на треть прозрачнее. */
    const val DEFAULT = 40

    /** Значение из настроек/резервной копии - в [MIN]..[MAX]. */
    fun sanitize(v: Int): Int = v.coerceIn(MIN, MAX)

    /** Кисти без влияния общей настройки. */
    fun exempt(p: BrushParams): Boolean =
        p.presetId == "marker" || p.ext.flatPressure || p.ext.type == BrushType.OUTLINE || p.mode == StrokeMode.ERASE

    /**
     * 0.8.23: маркер, который становится своей кистью, QR или файлом, уносит с собой [BrushExtras.flatPressure] (id у
     * копии другой - по нему маркер больше не узнать). [id] - id кисти в списке (у встроенного маркера «marker»; у
     * своих кистей совпадает с presetId). Остальные кисти - тот же объект.
     */
    fun carry(p: BrushParams, id: String = p.presetId): BrushParams =
        if (id == "marker" && !p.ext.flatPressure) p.copy(ext = p.ext.copy(flatPressure = true)) else p

    /** Действующая сила 0..1 для кисти [p] при общей настройке [global] и вводе пером [stylus]. */
    fun strength(p: BrushParams, global: Int, stylus: Boolean): Float {
        val own = p.ext.pressureOpacity.coerceIn(0f, 1f)
        if (!stylus || exempt(p)) return own
        return maxOf(own, sanitize(global) / 100f)
    }

    /** Кисть с действующей силой (без изменений - тот же объект: штрих бит в бит как раньше). */
    fun apply(p: BrushParams, global: Int, stylus: Boolean): BrushParams {
        val k = strength(p, global, stylus)
        return if (k == p.ext.pressureOpacity) p else p.copy(ext = p.ext.copy(pressureOpacity = k))
    }

    /** Множитель непрозрачности штампа при нажиме [pressure] и силе [k] (формула [DabStroker]). */
    fun factor(k: Float, pressure: Float): Float {
        val pr = if (pressure.isNaN()) 1f else pressure.coerceIn(0f, 1f)
        return 1f - k.coerceIn(0f, 1f) * (1f - pr)
    }
}
