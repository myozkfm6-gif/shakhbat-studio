package com.vibetoon.domain.perf

import kotlin.math.max
import kotlin.math.min

/**
 * 0.3.1: миниатюры рисунков покадровых слоёв на таймлайне (как плитки кадров в Aseprite / Wick Editor).
 *
 * Правила без Android - проверяются unit-тестами:
 * - миниатюра декодируется уменьшенной (inSampleSize + масштаб до [THUMB_PX]) один раз и живёт в LRU по байтам;
 * - ключ - путь + время изменения + размер файла ([CellCacheKey]): после сохранения кисти ключ другой, старая картинка
 *   не показывается как свежая, но остаётся на экране, пока новая не готова (нет мигания пустой плиткой);
 * - заказываются только видимые плитки достаточной ширины и не во время Play (декод не отнимает кадры у воспроизведения);
 * - прокрутка таймлайна ничего не декодирует повторно: плитка берёт готовую картинку из кэша.
 */
object FrameThumbPolicy {
    /** Длинная сторона миниатюры, px. Плитка на таймлайне ~21 dp - 64 px хватает до xxxhdpi. */
    const val THUMB_PX = 64
    /** Уже этой ширины (dp) плитка не рисуется: остаётся прежний цветной квадрат начала рисунка. */
    const val MIN_TILE_DP = 10f
    /** Одновременно декодируемых миниатюр (остальные заказываются при следующей отрисовке). */
    const val MAX_IN_FLIGHT = 4
    /** Как долго (мс) верить запомненным времени изменения и размеру файла без повторного stat. */
    const val STAT_TTL_MS = 2000L

    /** Бюджет кэша миниатюр: 64x64x4 = 16 КБ на рисунок, 4 МБ - около 250 рисунков. */
    fun budgetBytes(memoryClassMb: Int, lowRam: Boolean): Long = when {
        lowRam || memoryClassMb in 1..127 -> 2L * 1024 * 1024
        memoryClassMb >= 384 -> 8L * 1024 * 1024
        else -> 4L * 1024 * 1024
    }

    /** onTrimMemory: начиная с RUNNING_CRITICAL (15) миниатюры выбрасываются - их легко декодировать снова. */
    fun dropOnTrim(level: Int): Boolean = level >= 15

    /** Степень двойки для BitmapFactory.inSampleSize: декод не меньше [target] по длинной стороне. */
    fun sampleSize(srcW: Int, srcH: Int, target: Int = THUMB_PX): Int {
        val side = max(srcW, srcH)
        if (side <= 0 || target <= 0) return 1
        var s = 1
        while (s < (1 shl 20) && side / (s * 2) >= target) s *= 2
        return s
    }

    /** Итоговый размер миниатюры: длинная сторона не больше [target], без увеличения, пропорции сохраняются. */
    fun scaledSize(w: Int, h: Int, target: Int = THUMB_PX): IntArray {
        if (w <= 0 || h <= 0) return intArrayOf(1, 1)
        val side = max(w, h)
        if (side <= target) return intArrayOf(w, h)
        val k = target.toDouble() / side
        return intArrayOf(max(1, Math.round(w * k).toInt()), max(1, Math.round(h * k).toInt()))
    }

    /** Картинка [srcW]x[srcH] вписана в плитку [boxW]x[boxH] по центру: [dx, dy, w, h]. */
    fun fit(srcW: Int, srcH: Int, boxW: Float, boxH: Float): FloatArray {
        if (srcW <= 0 || srcH <= 0 || boxW <= 0f || boxH <= 0f) return floatArrayOf(0f, 0f, 0f, 0f)
        val k = min(boxW / srcW, boxH / srcH)
        val w = srcW * k
        val h = srcH * k
        return floatArrayOf((boxW - w) / 2f, (boxH - h) / 2f, w, h)
    }

    /** Ширина плитки: по пропорциям холста, но не шире самой экспозиции (минус зазор). */
    fun tileWidth(spanPx: Float, tileH: Float, aspect: Float, gapPx: Float): Float {
        if (!spanPx.isFinite() || !tileH.isFinite() || tileH <= 0f) return 0f
        val a = if (aspect.isFinite() && aspect > 0f) aspect.coerceIn(0.25f, 4f) else 1f
        return min(spanPx - gapPx, tileH * a).coerceAtLeast(0f)
    }

    /** Плитку стоит рисовать (и заказывать миниатюру), только если она видна и не уже [minTilePx]. */
    fun drawable(x0: Float, tileW: Float, minTilePx: Float, vis0: Float, vis1: Float): Boolean =
        tileW >= minTilePx && x0 + tileW >= vis0 && x0 <= vis1

    /** Заказывать декод можно на паузе; во время Play показываются только готовые миниатюры. */
    fun mayDecode(playing: Boolean): Boolean = !playing

    /** Экспозиции [start, end), пересекающие видимую часть дорожки [vis0, vis1] (px), при ширине кадра [frameW]. */
    fun visibleSpans(spans: List<IntArray>, frameW: Float, vis0: Float, vis1: Float): List<IntArray> {
        if (frameW <= 0f || vis1 < vis0) return emptyList()
        return spans.filter { it.size >= 2 && it[1] * frameW >= vis0 && it[0] * frameW <= vis1 }
    }

    /**
     * Начало рисунка, видимого на кадре [frame] (для рамки выбранного кадра): экспозиция, в которую попал кадр;
     * до первого рисунка - первый (он удерживается назад, как в [com.vibetoon.domain.project.FrameMath.visible]);
     * в пустом промежутке после длины рисунка - null (рамки нет).
     */
    fun spanAt(spans: List<IntArray>, frame: Int): Int? {
        if (spans.isEmpty()) return null
        val first = spans.minByOrNull { it[0] } ?: return null
        if (frame < first[0]) return first[0]
        return spans.firstOrNull { it.size >= 2 && frame >= it[0] && frame < it[1] }?.get(0)
    }
}

/**
 * Кэш миниатюр рисунков: LRU по байтам + заказ декода без повторов. [V] - картинка (ImageBitmap в приложении,
 * строка/массив в тестах). Потокобезопасен: отрисовка спрашивает с UI-потока, декод завершается в фоне.
 */
class FrameThumbStore<V : Any>(
    budgetBytes: Long,
    private val sizeOf: (V) -> Long,
    private val maxInFlight: Int = FrameThumbPolicy.MAX_IN_FLIGHT,
    private val statTtlMs: Long = FrameThumbPolicy.STAT_TTL_MS
) {
    private val lru = BudgetLru<CellCacheKey, V>(budgetBytes, sizeOf)
    private class Stat(val key: CellCacheKey?, val at: Long)
    private val stats = HashMap<String, Stat>()
    /** Последняя закэшированная версия каждого файла - показывается, пока новая декодируется. */
    private val latest = HashMap<String, CellCacheKey>()
    private val inFlight = HashSet<CellCacheKey>()
    private val failed = HashSet<CellCacheKey>()
    @Volatile var generation: Int = 0
        private set

    val sizeBytes: Long get() = lru.sizeBytes
    val budgetBytes: Long get() = lru.budgetBytes
    @get:Synchronized val inFlightCount: Int get() = inFlight.size

    /**
     * Ключ файла [path]: stat не чаще раза в [statTtlMs] (отрисовка при прокрутке не ходит в файловую систему на каждый кадр).
     * [stat] возвращает [время изменения, размер] или null (файла нет).
     */
    @Synchronized fun keyOf(path: String, nowMs: Long, stat: (String) -> LongArray?): CellCacheKey? {
        stats[path]?.let { if (nowMs - it.at in 0 until statTtlMs) return it.key }
        val s = stat(path)
        val key = if (s == null || s.size < 2) null else CellCacheKey(path, s[0], s[1])
        stats[path] = Stat(key, nowMs)
        return key
    }

    /** Готовая миниатюра ровно этой версии файла. */
    fun get(key: CellCacheKey): V? = lru.get(key)

    /** Миниатюра для показа: эта версия или (пока она декодируется) предыдущая версия того же файла. */
    fun show(key: CellCacheKey): V? {
        lru.get(key)?.let { return it }
        val prev = synchronized(this) { latest[key.path] } ?: return null
        return if (prev != key) lru.get(prev) else null
    }

    /**
     * Нужно ли начинать декод [key]: нет в кэше, ещё не декодируется, раньше не падал, есть свободный слот.
     * Возвращает поколение для [finish] или null.
     */
    @Synchronized fun begin(key: CellCacheKey): Int? {
        if (lru.contains(key) || key in inFlight || key in failed || inFlight.size >= maxInFlight) return null
        inFlight += key
        return generation
    }

    /**
     * Декод [key] закончен. [value] null - ошибка (повтор только для новой версии файла). [current] - ключ файла после
     * декода: если файл успели перезаписать, картинка не кэшируется (могла прочитаться наполовину). true - сохранено.
     */
    fun finish(key: CellCacheKey, gen: Int, value: V?, current: CellCacheKey?): Boolean {
        synchronized(this) {
            inFlight.remove(key)
            if (gen != generation) return false
            if (value == null) { failed += key; return false }
            if (current != key) { stats.remove(key.path); return false }
        }
        val v: V = value ?: return false
        if (!lru.put(key, v)) return false
        synchronized(this) {
            latest[key.path] = key
            stats[key.path] = Stat(key, Long.MIN_VALUE / 2)   // свежий stat при следующем запросе
        }
        lru.removeIf { it.path == key.path && it != key }   // прежние версии больше не нужны
        return true
    }

    /**
     * Файл [path] перезаписан (сохранение кисти, Undo рисунка): запомненный stat и ошибки забываются. Прежняя миниатюра
     * остаётся для показа, пока новая не декодирована.
     */
    @Synchronized fun invalidate(path: String) {
        stats.remove(path)
        failed.removeAll { it.path == path }
    }

    /** Файл удалён или больше не нужен: все версии выбрасываются. */
    fun forget(path: String) {
        synchronized(this) { stats.remove(path); latest.remove(path); failed.removeAll { it.path == path } }
        lru.removeIf { it.path == path }
    }

    /** Смена проекта / нехватка памяти: всё сбрасывается, незавершённые декоды не попадут в кэш. */
    fun clear() {
        synchronized(this) {
            generation++
            stats.clear(); latest.clear(); inFlight.clear(); failed.clear()
        }
        lru.clear()
    }
}
