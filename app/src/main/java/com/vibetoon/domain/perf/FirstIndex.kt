package com.vibetoon.domain.perf

/**
 * 0.7.9: индекс «первый элемент с этим ключом» - замена `list.firstOrNull { key(it) == k }` в цикле по другому списку.
 *
 * Undo/Redo тяжёлой сцены (сотни слоёв) искал прежний слой для каждого слоя снимка линейным поиском - O(n²) на каждый
 * шаг истории. Индекс строится один раз (O(n)) и отвечает ТО ЖЕ, что firstOrNull: при повторяющихся ключах - первый
 * элемент списка (а не последний, как associateBy), для отсутствующего ключа - null.
 * Это снимок списка на момент вызова: строить из неизменяемой копии (например, `media.toList()`), не хранить дольше
 * одной операции - ничего не кэширует и не держит после неё.
 */
class FirstIndex<T> private constructor(private val map: HashMap<Int, T>) {
    operator fun get(key: Int): T? = map[key]
    val size: Int get() = map.size

    companion object {
        fun <T> of(items: List<T>, key: (T) -> Int): FirstIndex<T> {
            val m = HashMap<Int, T>(maxOf(16, items.size * 2))
            for (it in items) { val k = key(it); if (!m.containsKey(k)) m[k] = it }
            return FirstIndex(m)
        }
    }
}
