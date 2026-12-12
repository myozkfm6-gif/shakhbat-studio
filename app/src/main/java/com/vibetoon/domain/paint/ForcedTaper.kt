package com.vibetoon.domain.paint

/**
 * 0.4.8: «Принудительное ослабление» (как «Forced Fade-in/out» в ibisPaint) - общая настройка рисования, а не свойство
 * одной кисти. У пальца, мыши и пассивного пера нет датчика нажима, поэтому линия везде одной толщины. С этой настройкой
 * начало и конец каждого штриха кисти сами сужаются (и, если нужно, бледнеют), а толщина может зависеть от скорости.
 *
 *  - [Mode.NO_PRESSURE] (рекомендуется): только штрихи без нажима - палец, мышь, перо без датчика; настоящий стилус
 *    рисует как раньше, нажимом;
 *  - [Mode.ALWAYS]: и для стилуса - сужение умножается на нажим (как «Принудительно» в ibisPaint).
 *
 * Длины задаются в dp экрана ([Settings.startDp], [Settings.endDp]) и переводятся в пиксели слоя на начало штриха -
 * одинаковое сужение на любом холсте и при любом зуме. Своё сужение кисти (конструктор кистей, «Тушь» с нарастанием)
 * важнее: принудительное ослабление дополняет только тот конец, где у кисти сужения нет. Скорость ([Settings.speed],
 * шкала [SpeedThickness]: 100 - выкл, меньше - быстрый штрих тоньше) действует, только если у кисти и в общей
 * настройке «Скорость → толщина» скорость выключена. Ластик, пиксельная кисть, градиент и векторы не меняются.
 * Все значения хранятся в настройках приложения (Manual Backup) - ключи [PREF]...
 *
 * В самой кисти - флаг [BrushExtras.forcedTaper] («Принудительное ослабление у этой кисти» в конструкторе, сохраняется
 * в кисти, .vtbrush и QR): такая кисть сужается всегда, даже когда общая настройка выключена, и у стилуса тоже;
 * длины, толщина и непрозрачность концов - из общей настройки.
 */
object ForcedTaper {
    const val PREF = "forced_taper"
    const val PREF_START = "forced_taper_start"
    const val PREF_END = "forced_taper_end"
    const val PREF_TIP = "forced_taper_tip"
    const val PREF_FADE = "forced_taper_fade"
    const val PREF_SPEED = "forced_taper_speed"

    const val MAX_DP = 300
    const val DEFAULT_START_DP = 40
    const val DEFAULT_END_DP = 60
    const val DEFAULT_TIP = 10
    const val DEFAULT_FADE = 100
    /** Скорость по умолчанию - «быстрый штрих тоньше», как росчерк пером (100 было бы выкл). */
    const val DEFAULT_SPEED = 70

    enum class Mode(val id: Int, val ru: String) {
        OFF(0, "Выкл"), NO_PRESSURE(1, "Без нажима"), ALWAYS(2, "Всегда");

        companion object { fun of(id: Int): Mode = entries.firstOrNull { it.id == id } ?: OFF }
    }

    /** [tip] - толщина на самом конце в % (0 - острый кончик, 100 - без сужения), [fade] - непрозрачность конца в %. */
    data class Settings(
        val mode: Mode = Mode.OFF,
        val startDp: Int = DEFAULT_START_DP,
        val endDp: Int = DEFAULT_END_DP,
        val tip: Int = DEFAULT_TIP,
        val fade: Int = DEFAULT_FADE,
        val speed: Int = DEFAULT_SPEED,
    ) {
        fun sanitized(): Settings = Settings(mode, startDp.coerceIn(0, MAX_DP), endDp.coerceIn(0, MAX_DP), tip.coerceIn(0, 100),
            fade.coerceIn(0, 100), speed.coerceIn(SpeedThickness.MIN, SpeedThickness.SLIDER_MAX))
    }

    /** Действует ли ослабление на этот штрих: [stylus] - штрих пером с датчиком нажима, [brushForced] - флаг кисти. */
    fun active(s: Settings, stylus: Boolean, brushForced: Boolean = false): Boolean = brushForced || when (s.mode) {
        Mode.OFF -> false
        Mode.NO_PRESSURE -> !stylus
        Mode.ALWAYS -> true
    }

    /** Кисть, к которой ослабление не применяется: ластик и пиксельная кисть (концы в 1 px не сужаются). */
    fun applies(p: BrushParams): Boolean = p.mode != StrokeMode.ERASE && !p.pixelSnap

    /**
     * Кисть для штриха с принудительным ослаблением. [dpPerPx] - dp экрана в пикселе слоя (как
     * [DabStroker.speedUnit]); [globalSpeed] - общая настройка «Скорость → толщина». Без изменений возвращает тот же
     * объект [p] (штрих пиксель в пиксель прежний).
     */
    fun apply(p: BrushParams, settings: Settings, stylus: Boolean, dpPerPx: Float, globalSpeed: Int = SpeedThickness.NEUTRAL): BrushParams {
        val s = settings.sanitized()
        if (!active(s, stylus, p.ext.forcedTaper) || !applies(p)) return p
        val unit = if (dpPerPx.isFinite() && dpPerPx > 0f) dpPerPx else 1f
        val tip = s.tip / 100f
        val fade = s.fade / 100f
        val shapes = tip < 1f || fade < 1f
        var e = p.ext
        val ownStart = e.hasStartTaper || p.taperPx > 0f
        if (!ownStart && shapes && s.startDp > 0)
            e = e.copy(startThickness = tip, startOpacity = fade, startLengthPx = (s.startDp / unit).coerceIn(1f, BrushExtras.MAX_TAPER_PX))
        if (!e.hasEndTaper && shapes && s.endDp > 0)
            e = e.copy(endThickness = tip, endOpacity = fade, endLengthPx = (s.endDp / unit).coerceIn(1f, BrushExtras.MAX_END_TAPER_PX))
        if (s.speed != SpeedThickness.NEUTRAL && e.speedSize == SpeedThickness.NEUTRAL && SpeedThickness.sanitizePref(globalSpeed) == SpeedThickness.NEUTRAL)
            e = e.copy(speedSize = SpeedThickness.clamp(s.speed, p))
        return if (e == p.ext) p else p.copy(ext = e)
    }

    /** Короткая подпись текущей настройки для строки панели («Без нажима · 40/60 dp»). */
    fun summary(s: Settings): String = if (s.mode == Mode.OFF) s.mode.ru else "${s.mode.ru} · ${s.startDp}/${s.endDp} dp"
}
