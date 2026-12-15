package com.vibetoon.domain.input

/**
 * 0.8.22: касание двумя пальцами (Undo) и тремя (Redo) - строже, чем [com.vibetoon.domain.MultiTap].
 * Чистые функции - Release0822Test.
 *
 * Было (до 0.8.22): касание считалось по итогам жеста - сколько пальцев, сколько длился жест, насколько сдвинулся
 * каждый палец. Короткий щипок или сдвиг холста, у которого пальцы почти не сдвинулись (или второй палец лёг позже и
 * быстро поднялся), а также повторный быстрый захват холста посреди масштабирования выглядели как «касание двумя
 * пальцами» - и отменяли последний штрих.
 *
 * Стало: касание - только если
 *  - пальцы легли почти одновременно (разница не больше [MAX_ARRIVAL_MS]);
 *  - жест короткий ([com.vibetoon.domain.MultiTap.MAX_MS]) и ни один палец не сдвинулся дальше порога;
 *  - расстояние между пальцами не изменилось дальше порога (это не начало щипка);
 *  - в этом жесте камера/слой не двигались, и предыдущий жест холста (щипок, сдвиг) закончился не меньше
 *    [AFTER_TRANSFORM_MS] назад - повторный захват при масштабировании не отменяет штрих;
 *  - в жесте не было пера и касания ладонью (крупное пятно, [TouchPaintPolicy.palmContact]).
 */
object TwoFingerTap {
    /** Пальцы касания ложатся почти одновременно: больше - это щипок, начатый одним пальцем. */
    const val MAX_ARRIVAL_MS = 150L
    /** Столько мс после конца щипка/сдвига холста касание двумя пальцами не отменяет штрих. */
    const val AFTER_TRANSFORM_MS = 400L

    /**
     * Сколько пальцев в касании: 2 или 3; 0 - это не касание. [maxPointers] - наибольшее число прижатых пальцев,
     * [durationMs] - от первого касания до отпускания всех, [arrivalSpreadMs] - разница между первым и последним
     * легшим пальцем, [maxMovePx] - наибольший сдвиг пальца от его точки касания, [spreadChangePx] - наибольшее
     * изменение расстояния между первыми двумя пальцами, [slopPx] - порог сдвига. [transformed] - камера или слой
     * сдвинулись в этом жесте, [sinceTransformMs] - сколько мс назад закончился прошлый жест холста (отрицательное
     * или Long.MAX_VALUE - не было), [pen] - в жесте было перо, [palm] - касание ладонью.
     */
    fun decide(
        maxPointers: Int, durationMs: Long, arrivalSpreadMs: Long, maxMovePx: Float, spreadChangePx: Float, slopPx: Float,
        transformed: Boolean, sinceTransformMs: Long, pen: Boolean, palm: Boolean
    ): Int {
        if (maxPointers !in 2..3 || pen || palm || transformed) return 0
        if (durationMs < 0L || durationMs > com.vibetoon.domain.MultiTap.MAX_MS) return 0
        if (arrivalSpreadMs < 0L || arrivalSpreadMs > MAX_ARRIVAL_MS) return 0
        val slop = if (slopPx.isFinite()) maxOf(0f, slopPx) else 0f
        if (!maxMovePx.isFinite() || maxMovePx > slop) return 0
        if (!spreadChangePx.isFinite() || spreadChangePx > slop) return 0
        if (sinceTransformMs in 0L until AFTER_TRANSFORM_MS) return 0
        return maxPointers
    }
}
