package com.vibetoon.domain.ui

/**
 * 0.4.4: быстрые настройки пера рядом со стабилизатором (панель «Стабилизатор» чистого холста, кнопка «Стилус» на панели
 * кисти). Это не новые настройки, а короткий вход в существующие из вкладки «Стилус» - те же ключи AppSettings
 * (и Manual Backup). Порядок пунктов - от самых частых при рисовании к редким.
 */
object StylusQuick {
    enum class Item(val ru: String, val pref: String) {
        STABILIZATION("Стабилизация", "stabilization"),
        PRESSURE_CURVE("Чувствительность стилуса", "pressure_curve"),
        INTERPOLATION("Интерполяция штриха", com.vibetoon.domain.paint.StrokeCurve.PREF),
        SPEED("Скорость → толщина", com.vibetoon.domain.paint.SpeedThickness.PREF),
        PRESSURE_OPACITY("Нажим → прозрачность", com.vibetoon.domain.paint.PressureOpacity.PREF),   // 0.8.20
        FORCED_TAPER("Принудительное ослабление", com.vibetoon.domain.paint.ForcedTaper.PREF),   // 0.4.8
        TILT("Наклон пера", "stylus_tilt"),
        ERASER_TIP("Ластик на обратном конце пера", "stylus_eraser_tip"),
        TOUCH_DETECTION("Определение касаний", "touch_detection"),
        FINGER_DRAWING("Рисование пальцем", "finger_drawing"),
        TOUCH_PAINT_AUTO("Пальцем не рисовать после пера", "touch_paint_auto"),   // 0.8.22
        PALM_CONTACT("Ладонь по размеру касания", "palm_contact_filter"),   // 0.8.22
        PEN_PANEL("Отклик пера на панелях", "pen_panel_response"),   // 0.8.22
        PRESSURE_HUD("Показывать нажим при рисовании", "pressure_hud"),
    }

    /** Пункты панели: в панели «Стабилизатор» ползунок стабилизации уже есть сверху - второй раз не показывается. */
    fun items(stabilizerAbove: Boolean): List<Item> =
        Item.entries.filter { !(stabilizerAbove && it == Item.STABILIZATION) }

    /** Режимы интерполяции штриха (как во вкладке «Стилус»). */
    val INTERPOLATION: List<Pair<Int, String>> = listOf(
        com.vibetoon.domain.paint.StrokeCurve.OFF to "Выкл",
        com.vibetoon.domain.paint.StrokeCurve.SOFT to "Мягкая",
        com.vibetoon.domain.paint.StrokeCurve.STRONG to "Сильная",
    )
}
