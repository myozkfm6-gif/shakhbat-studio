package com.vibetoon.domain.ui

import kotlin.math.max
import kotlin.math.min

/**
 * Спринт 60: раскладка редактора по реальному размеру окна (dp) и ориентации - вместо «ширина меньше 800 dp = телефон».
 *
 * Раньше телефон в ландшафте (например 891 x 411 dp) считался планшетом: правая панель 236-320 dp вставала в строку,
 * таймлайн занимал 40 % высоты, и холсту оставалась узкая полоска; портрета не было вовсе (активность была закреплена
 * в sensorLandscape). Теперь класс окна определяется по короткой стороне (как sw600dp у Android):
 *  - телефон: короткая сторона < 600 dp; портрет - высота >= ширины;
 *  - телефон в портрете: инструменты строкой ПОД холстом (а не колонкой сбоку), компактная шапка, таймлайн ~28 % высоты;
 *  - телефон в ландшафте: правая панель - выезжающий слой не шире 42 % окна (не закрывает весь холст), таймлайн ~34 %;
 *  - планшет: как раньше (широкий - от 840 dp).
 * Режим левши зеркалит стороны: колонка инструментов, строка инструментов и индикатор инструмента.
 * Чистые функции - unit-тест.
 */
object EditorLayout {
    const val PHONE_SHORT_SIDE_DP = 600f
    const val WIDE_DP = 840f
    /** Ниже этой высоты режимы «Объект / Кости / Сетка» живут в верхней строке (отдельная строка съела бы холст). */
    const val MODES_ROW_MIN_HEIGHT_DP = 480f
    const val TOP_BAR_DP = 44f
    const val MODE_BAR_DP = 38f
    const val TOOL_STRIP_DP = 52f
    const val TIMELINE_GRIP_DP = 18f
    /** Холсту остаётся не меньше этой доли высоты окна при любых панелях. */
    const val MIN_CANVAS_FRACTION = 0.3f

    data class Spec(
        val phone: Boolean,
        val portrait: Boolean,
        val wide: Boolean,
        /** Инструменты строкой под холстом (телефон в портрете), иначе колонкой у края. */
        val toolbarBottom: Boolean,
        val modesInTopBar: Boolean,
        /** Компактная шапка: второстепенное - в меню «Ещё». */
        val compactHeader: Boolean,
        /** Правая панель - выезжающий слой поверх холста (телефон), а не место в строке (планшет). */
        val sidePanelOverlay: Boolean,
        val sidePanelDp: Float,
        val railDp: Float,
        val timelineFraction: Float,
        val timelineMinDp: Float,
        val timelineMaxDp: Float,
        /** Колонка инструментов у правого края (режим левши), строка инструментов - справа налево. */
        val toolsAtEnd: Boolean,
        /** Индикатор инструмента у левого края (режим левши): не над колонкой/строкой инструментов и не по центру. */
        val indicatorAtStart: Boolean,
        /** Длина подписей (инструмент, символ) до сокращения. */
        val labelMaxChars: Int
    )

    /**
     * 0.3.9.1: телефон становится планшетом от [PHONE_SHORT_SIDE_DP], а планшет телефоном - только ниже этого порога
     * (запас против дрожания у границы: окно 601 dp, на миг ставшее 590, остаётся планшетом).
     */
    const val TABLET_TO_PHONE_DP = 560f

    /**
     * 0.3.9.1: класс окна (телефон или планшет) по ПОЛНОМУ размеру окна редактора - без отступов системных панелей.
     * Раньше класс считался по месту ПОСЛЕ отступов: у Galaxy Tab A7 Lite (около 1007 x 601 dp) открытое меню «+» на
     * правой панели выводило панель задач Samsung, высота падала примерно до 553 dp, редактор на миг становился
     * «телефоном» и закрывал правую панель вместе с меню. [wasPhone] - прежний класс (null - первый расчёт).
     */
    fun phoneClass(fullWidthDp: Float, fullHeightDp: Float, wasPhone: Boolean?): Boolean {
        val w = if (fullWidthDp.isFinite()) max(0f, fullWidthDp) else 0f
        val h = if (fullHeightDp.isFinite()) max(0f, fullHeightDp) else 0f
        val short = min(w, h)
        if (short <= 0f) return wasPhone ?: true   // окно ещё не измерено - класс не меняется
        return if (wasPhone == false) short < TABLET_TO_PHONE_DP else short < PHONE_SHORT_SIDE_DP
    }

    /**
     * 0.3.9.1: правая панель при смене класса окна. Вход в телефон закрывает её (холст на всю ширину) и запоминает,
     * была ли она открыта; возврат в планшет возвращает запомненное. Раньше панель закрывалась навсегда.
     * Возвращает (открыта ли панель, что запомнить); [saved] null - запоминать нечего.
     */
    fun sidePanelOnClassChange(phone: Boolean, open: Boolean, saved: Boolean?): Pair<Boolean, Boolean?> = when {
        phone -> false to (saved ?: open)
        saved != null -> saved to null
        else -> open to null
    }

    fun of(widthDp: Float, heightDp: Float, leftHanded: Boolean, phoneOverride: Boolean? = null): Spec {
        val w = if (widthDp.isFinite()) max(0f, widthDp) else 0f
        val h = if (heightDp.isFinite()) max(0f, heightDp) else 0f
        val phone = phoneOverride ?: (min(w, h) < PHONE_SHORT_SIDE_DP)
        val portrait = h >= w
        val wide = !phone && w >= WIDE_DP
        val toolbarBottom = phone && portrait
        val side = when {
            !phone -> if (wide) 320f else 236f
            portrait -> min(w * 0.8f, 320f)
            else -> min(w * 0.42f, 280f)
        }
        val (frac, tMin, tMaxCap) = when {
            !phone -> Triple(0.4f, 150f, 340f)
            portrait -> Triple(0.28f, 104f, 300f)
            else -> Triple(0.34f, 88f, 200f)
        }
        val chrome = TOP_BAR_DP + (if (h < MODES_ROW_MIN_HEIGHT_DP) 0f else MODE_BAR_DP) + (if (toolbarBottom) TOOL_STRIP_DP else 0f) + TIMELINE_GRIP_DP
        // таймлайн не съедает холст: потолок - то, что остаётся после шапки, строки инструментов и минимума холста
        val room = max(0f, h - chrome - h * MIN_CANVAS_FRACTION)
        val tMax = max(min(tMin, room), min(tMaxCap, room))
        return Spec(
            phone = phone, portrait = portrait, wide = wide, toolbarBottom = toolbarBottom,
            modesInTopBar = h < MODES_ROW_MIN_HEIGHT_DP,
            compactHeader = phone || w < 700f,
            sidePanelOverlay = phone, sidePanelDp = side,
            railDp = if (wide) 60f else if (phone) 48f else 52f,
            timelineFraction = frac, timelineMinDp = min(tMin, tMax), timelineMaxDp = tMax,
            toolsAtEnd = leftHanded, indicatorAtStart = leftHanded,
            labelMaxChars = if (phone) (if (portrait) 18 else 24) else 40
        )
    }

    /** Высота таймлайна: заданная хватом ([userDp] > 0) или доля окна, всегда в пределах [Spec]. */
    fun timelineHeight(spec: Spec, heightDp: Float, userDp: Float): Float {
        val h = if (heightDp.isFinite()) max(0f, heightDp) else 0f
        val want = if (userDp > 0f && userDp.isFinite()) userDp else h * spec.timelineFraction
        return want.coerceIn(spec.timelineMinDp, max(spec.timelineMinDp, spec.timelineMaxDp))
    }

    /** Пределы перетаскивания хвата таймлайна (те же, что у [timelineHeight]). */
    fun timelineDragRange(spec: Spec): ClosedFloatingPointRange<Float> =
        spec.timelineMinDp..max(spec.timelineMinDp, spec.timelineMaxDp)

    /**
     * Аккуратное сокращение длинной подписи: по границе слова, с многоточием; короткие и пустые - как есть.
     * «Кости: точечный выбор» при 14 -> «Кости: точечный…»; одно длинное слово режется по символам.
     */
    fun shortLabel(text: String, maxChars: Int): String {
        val t = text.trim()
        if (maxChars <= 1) return if (t.isEmpty()) t else "…"
        if (t.length <= maxChars) return t
        val cut = t.substring(0, maxChars - 1)
        val space = cut.lastIndexOf(' ')
        val head = if (space >= maxChars / 2) cut.substring(0, space) else cut
        return head.trimEnd(' ', ':', ',', '-', '–', '—', '.') + "…"
    }

    /** Порядок кнопок строки инструментов слева направо: у левши - зеркально (основные инструменты у правого края). */
    fun <T> stripOrder(items: List<T>, spec: Spec): List<T> = if (spec.toolsAtEnd) items.asReversed() else items
}
