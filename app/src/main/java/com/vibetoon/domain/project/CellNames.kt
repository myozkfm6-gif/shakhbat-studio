package com.vibetoon.domain.project

/**
 * Спринт 67: имя файла нового рисунка покадрового слоя («+ Кадр», «Дубль кадра», вставка картинки в рисунок).
 *
 * Было: имя искалось только среди ТЕКУЩИХ рисунков слоя (`m<id>_c<N>.png`, N = число рисунков + 1). После «Удалить
 * кадр» (последнего рисунка) следующий «+ Кадр» / «Дубль кадра» получал имя удалённого рисунка и ПЕРЕЗАПИСЫВАЛ его
 * файл: «Отменить» возвращал удалённый рисунок, но в нём был уже чистый лист или копия. Два быстрых нажатия подряд
 * (запись идёт в фоне) тоже получали одно имя.
 *
 * Стало: имя не совпадает ни с одним рисунком слоя (точное сравнение имени файла), ни с файлом на диске (его может
 * держать история Undo), ни с именем, уже выданным идущей записи ([taken]). Чистая логика, unit-тесты.
 */
object CellNames {
    /** Предел перебора: дальше - имя со случайным хвостом (не встречается на практике). */
    const val MAX_PROBE = 100_000

    fun fileName(path: String): String = path.substringAfterLast('/')

    fun next(layerId: Int, cells: List<FrameCell>, taken: (String) -> Boolean, salt: () -> String = { java.util.UUID.randomUUID().toString().take(8) }): String {
        val used = cells.mapTo(HashSet()) { fileName(it.file) }
        var k = cells.size + 1
        repeat(MAX_PROBE) {
            val n = "m${layerId}_c$k.png"
            if (n !in used && !taken(n)) return n
            k++
        }
        while (true) {
            val n = "m${layerId}_c${salt()}.png"
            if (n !in used && !taken(n)) return n
        }
    }
}
