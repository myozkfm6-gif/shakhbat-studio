package com.vibetoon.domain.anim

import kotlin.math.ceil
import kotlin.math.floor

/**
 * 0.8.6: начальная длина нового слоя-рисунка (как в Alight Motion).
 *
 * Раньше новый слой («Рисунок», «Анимация», «Вектор», «Слой» кисти авто-режима) тянулся на весь таймлайн: на проекте в
 * 45 секунд его правый край уходил далеко за экран, и чтобы укоротить плашку, приходилось долго листать таймлайн.
 *
 * Режимы (настройка проекта рядом с «Магнитом» и «Длиной нового кадра», сохраняется в .tsproj и как значение по
 * умолчанию для новых проектов):
 *  - [Mode.FULL] «На весь таймлайн» - как раньше (плашки нет: слой виден весь проект);
 *  - [Mode.SMART] «Умная длина» (по умолчанию) - плашка от плейхеда чуть короче видимой части таймлайна: оба края
 *    видны на экране и сразу берутся пальцем. Не длиннее свободного места от плейхеда до конца проекта (или конца
 *    текущей сцены - [limit]); не короче [MIN_GRAB_DP] (край плашки должен браться пальцем при любом масштабе), справа
 *    остаётся поле [EDGE_MARGIN_DP], чтобы ручка правого края не пряталась под краем экрана.
 *
 * Чистая логика без Compose: окно таймлайна ([Window]) публикует TimelinePanel, расчёт - здесь.
 */
object NewLayerLength {
    enum class Mode(val key: String, val ru: String) {
        SMART("smart", "Умная длина (по видимому окну)"),
        FULL("full", "На весь таймлайн");
        companion object { fun of(key: String?): Mode = entries.firstOrNull { it.key == key } ?: DEFAULT }
    }

    /** Значение по умолчанию для новых проектов (vt_app). */
    const val PREF = "new_layer_length"
    val DEFAULT = Mode.SMART
    /** Ключ в project.json (.tsproj). Нет ключа - старый проект: умная длина по умолчанию приложения. */
    const val JSON_KEY = "layerLength"
    /** Самая короткая плашка, dp: край берётся пальцем (48 dp - палец, половина - на одну ручку). */
    const val MIN_GRAB_DP = 24f
    /** Поле справа от правого края новой плашки до края видимой части таймлайна, dp. */
    const val EDGE_MARGIN_DP = 16f
    /** Окно уже, чем столько кадров, - (таймлайн ещё не разложен или свёрнут) - длина считается по запасному окну. */
    const val MIN_WINDOW_FRAMES = 2f
    /** Запасная длина (кадры), если окно таймлайна неизвестно: две секунды при 24 к/с. */
    const val FALLBACK_FRAMES = 48

    /**
     * Видимая часть таймлайна: первый видимый кадр (дробный - прокрутка), ширина окна в кадрах, ширина кадра в px и
     * плотность экрана (px на dp).
     */
    data class Window(val firstFrame: Float, val visibleFrames: Float, val framePx: Float, val density: Float) {
        val valid: Boolean get() = firstFrame.isFinite() && visibleFrames.isFinite() && framePx.isFinite() && density.isFinite() &&
            firstFrame >= 0f && visibleFrames >= MIN_WINDOW_FRAMES && framePx > 0f && density > 0f
        /** Кадров на [dp] при текущем масштабе таймлайна (не меньше 1). */
        fun framesFor(dp: Float): Int = ceil(dp * density / framePx).toInt().coerceAtLeast(1)
    }

    /**
     * Плашка нового слоя [start, end) или null - «на весь таймлайн» (плашка не нужна). [playhead] - кадр плейхеда,
     * [duration] - длина проекта в кадрах, [limit] - конец свободного места (конец текущей сцены; null - конец проекта).
     */
    fun range(mode: Mode, playhead: Int, duration: Int, window: Window?, limit: Int? = null): IntRange? {
        if (mode == Mode.FULL || duration <= 1) return null
        val end0 = (limit ?: duration).coerceIn(1, duration)
        val start = playhead.coerceIn(0, end0 - 1)
        val free = end0 - start
        val len: Int = if (window == null || !window.valid) minOf(FALLBACK_FRAMES, free) else {
            val margin = window.framesFor(EDGE_MARGIN_DP)
            val minLen = window.framesFor(MIN_GRAB_DP)
            // правый край видимой части минус поле: оба края плашки на экране
            val visibleEnd = floor(window.firstFrame + window.visibleFrames).toInt() - margin
            // плейхед вне окна (таймлайн прокручен) - длина от ширины окна, как будто плейхед у левого края
            // плейхед в окне, но у самого правого края (в поле) - короткая плашка не короче MIN_GRAB_DP
            val byWindow = if (start >= floor(window.firstFrame).toInt() && start < floor(window.firstFrame + window.visibleFrames).toInt()) visibleEnd - start
                else floor(window.visibleFrames).toInt() - margin
            maxOf(byWindow, minLen).coerceAtMost(free)
        }.coerceAtLeast(1)
        val end = start + len
        // плашка на весь проект ничем не отличается от «без плашки»
        return if (start == 0 && end >= duration) null else start until end
    }
}
