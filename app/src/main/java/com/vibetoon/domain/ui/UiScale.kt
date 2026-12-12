package com.vibetoon.domain.ui

import kotlin.math.ceil
import kotlin.math.floor

/**
 * 0.3.0: масштаб интерфейса (проценты; 100 - как в системе). Пределы зависят от устройства и ориентации:
 *  - телефон, портрет: 85..120; телефон, ландшафт: 80..110 (по высоте мало места - крупнее нельзя, панели наедут);
 *  - планшет (наименьшая сторона от 600 dp): 90..125 в любой ориентации.
 * Дополнительно: после увеличения наименьшая сторона окна должна оставаться не меньше [MIN_LAYOUT_DP] (на неё
 * рассчитаны раскладки) - иначе масштаб ограничивается, но не ниже 100. Уменьшение не делает кнопки меньше
 * [MIN_TOUCH_DP] настоящих dp: минимальная область касания растёт обратно масштабу ([minTouchDp]).
 * Значение хранится как Int (проценты) - без ошибок округления float в настройках и в резервной копии.
 */
object UiScale {
    const val PREF = "ui_scale_percent"
    const val DEFAULT = 100
    const val STEP = 5
    const val TABLET_DP = 600
    const val MIN_LAYOUT_DP = 320
    const val MIN_TOUCH_DP = 48f

    fun isTablet(smallestWidthDp: Int): Boolean = smallestWidthDp >= TABLET_DP

    /** Допустимые проценты для устройства. */
    fun range(tablet: Boolean, landscape: Boolean): IntRange = when {
        tablet -> 90..125
        landscape -> 80..110
        else -> 85..120
    }

    /** Сохранённое значение - в общие пределы (повреждённое/чужое - 100), шаг [STEP]. */
    fun sanitize(pct: Int): Int {
        if (pct < 50 || pct > 200) return DEFAULT
        val stepped = Math.round(pct / STEP.toFloat()) * STEP
        return stepped.coerceIn(80, 125)
    }

    /**
     * Действующий масштаб для окна [widthDp] x [heightDp] (настоящие dp, без масштаба приложения): процент из настроек,
     * ограниченный пределами устройства и местом на экране. Неверные размеры окна - 1.0 (без масштаба).
     */
    fun effective(pct: Int, widthDp: Int, heightDp: Int): Float {
        if (widthDp <= 0 || heightDp <= 0) return 1f
        val smallest = minOf(widthDp, heightDp)
        val r = range(isTablet(smallest), widthDp > heightDp)
        var p = sanitize(pct).coerceIn(r.first, r.last)
        if (p > 100) {
            val room = floor(smallest * 100f / MIN_LAYOUT_DP).toInt() / STEP * STEP
            p = minOf(p, maxOf(100, room))
        }
        return p / 100f
    }

    /** Минимальная область касания в dp приложения: при масштабе меньше 1 растёт, чтобы на экране было не меньше 48 dp. */
    fun minTouchDp(scale: Float): Float {
        if (!scale.isFinite() || scale <= 0f) return MIN_TOUCH_DP
        return if (scale >= 1f) MIN_TOUCH_DP else ceil(MIN_TOUCH_DP / scale)
    }

    /** Размер окна в dp приложения (для раскладок): настоящие dp / масштаб. */
    fun scaledDp(dp: Int, scale: Float): Int = if (scale > 0f && scale.isFinite()) maxOf(1, floor(dp / scale.toDouble() + 1e-4).toInt()) else dp
}

/**
 * 0.3.0: настройка «Скрывать рамку выделения при рисовании»: жёлтая рамка выбранного слоя не рисуется, пока выбрана
 * кисть или ластик. Только отображение: выделение, Undo и сохранение не меняются.
 */
object SelectionFrameVisibility {
    const val PREF = "hide_selection_frame_painting"

    fun visible(hideWhilePainting: Boolean, paintToolActive: Boolean): Boolean = !(hideWhilePainting && paintToolActive)

    /** Рамки для GPU: null - не рисовать. */
    fun quads(all: FloatArray?, hideWhilePainting: Boolean, paintToolActive: Boolean): FloatArray? =
        if (all == null || all.isEmpty() || !visible(hideWhilePainting, paintToolActive)) null else all
}
