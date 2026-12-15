package com.vibetoon.domain.anim

/**
 * 0.7.5: общий кэш разобранных кривых ключей. Одна и та же кривая часто стоит у сотен дорожек (ромб слоя ставит её всем
 * вершинам Mesh, пинам, точкам Warp, параметрам эффектов; «Вставить кривую» - всему выделению): раньше каждый ключ
 * разбирал список заново и держал свою копию, теперь одинаковые списки дают ОДИН объект [Curve] с одной таблицей
 * значений ([Curve.evalFast]). Ограничен [MAX] записями (вытесняются давно не использованные); кривые неизменяемые,
 * поэтому общий объект безопасен для потоков отрисовки и экспорта.
 */
object CurveCache {
    const val MAX = 512
    private val map = object : LinkedHashMap<List<Float>, Curve>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<List<Float>, Curve>?): Boolean = size > MAX
    }
    private val BAD = Curve(listOf(CurveNode(0f, 0f, 0f, 0f, 0f, 0f), CurveNode(1f, 1f, 0f, 0f, 0f, 0f)))
    @Volatile var misses = 0; private set

    /** Разобранная кривая для [list] (null - список повреждён); повторный вызов с равным списком - тот же объект. */
    fun parse(list: List<Float>): Curve? {
        synchronized(map) { map[list]?.let { return if (it === BAD) null else it } }
        val c = Curve.parse(list)
        misses++
        synchronized(map) { map[ArrayList(list)] = c ?: BAD }
        return c
    }

    fun size(): Int = synchronized(map) { map.size }
    fun clear() = synchronized(map) { map.clear() }
}
