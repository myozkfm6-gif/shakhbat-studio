package com.vibetoon.domain.anim

/**
 * 0.6.0: несколько независимых цепочек пинов на одном рисунке (две пряди, хвост и ухо, две руки). Пины одной цепочки
 * (одинаковый [Pin.chain]) образуют свой путь (Deform Path) или, если пин в цепочке один, - свой ARAP-деформер;
 * цепочки считаются от одной и той же формы, их вклады складываются ([PuppetMath.addTo]). Пины не переупорядочиваются:
 * индексы пинов (ключи и смещения под [PuppetMath.pinId]) не меняются, порядок точек пути - порядок добавления
 * (0.8.9: если он даёт петлю - кратчайший путь, см. [pathOrder]).
 */
object PinChains {
    /** Наибольший номер цепочки (не больше числа пинов). */
    const val MAX_CHAIN = PuppetMath.MAX_PINS - 1

    fun clampChain(c: Int): Int = c.coerceIn(0, MAX_CHAIN)

    /** Индексы пинов по цепочкам в порядке первого появления цепочки; внутри цепочки - порядок пинов. */
    fun groups(pins: List<Pin>): List<IntArray> {
        if (pins.isEmpty()) return emptyList()
        val order = LinkedHashMap<Int, ArrayList<Int>>()
        for ((i, p) in pins.withIndex()) order.getOrPut(p.chain) { ArrayList() }.add(i)
        return order.values.map { it.toIntArray() }
    }

    /** Сколько цепочек на рисунке. */
    fun count(pins: List<Pin>): Int = pins.mapTo(HashSet()) { it.chain }.size

    /** Номер для новой цепочки: на 1 больше наибольшего занятого (0 - пинов нет). */
    fun next(pins: List<Pin>): Int = if (pins.isEmpty()) 0 else clampChain((pins.maxOf { it.chain }) + 1)

    /**
     * Цепочка, в которую ляжет новый пин: [current] (выбранная или только что начатая кнопкой «Новая цепочка»), если она
     * допустима; иначе - цепочка выбранного пина [selected], иначе 0.
     */
    fun target(pins: List<Pin>, current: Int?, selected: Int): Int =
        current?.let { clampChain(it) } ?: pins.getOrNull(selected)?.chain ?: 0

    /** Номер цепочки по порядку (1, 2, ...) для подписи «Цепочка 2/3»; -1 - такой цепочки ещё нет (новая). */
    fun ordinal(pins: List<Pin>, chain: Int): Int {
        val ids = groups(pins).map { pins[it[0]].chain }
        val i = ids.indexOf(chain)
        return if (i < 0) -1 else i + 1
    }

    /**
     * Отрезки цепочек для оверлея: пары индексов пинов (a, b) подряд внутри каждой цепочки - линия пути через пины.
     * 0.8.9: в порядке точек пути ([pathOrder]) - линия на экране совпадает с путём деформации.
     */
    fun links(pins: List<Pin>, w: Float = 1f, h: Float = 1f): IntArray {
        val out = ArrayList<Int>()
        for (g0 in groups(pins)) { val g = pathOrder(pins, g0, w, h); for (i in 0 until g.size - 1) { out += g[i]; out += g[i + 1] } }
        return out.toIntArray()
    }

    /** Во сколько раз путь по порядку добавления должен быть длиннее кратчайшего, чтобы точки пути переупорядочились. */
    const val REORDER_RATIO = 1.25f

    /**
     * 0.8.9: порядок точек пути цепочки [g] (индексы пинов). Раньше путь шёл строго в порядке добавления: губа с пинами
     * «левый, правый, центр» давала петлю левый → правый → центр, и при оттягивании центра одна сторона улетала.
     * Теперь, если путь по порядку добавления заметно длиннее кратчайшего ([REORDER_RATIO]), точки идут по кратчайшему
     * пути (левый → центр → правый); корень - конец, ближний к первому добавленному пину. Пряди, где пины ставились от
     * корня к кончику, не меняются (их порядок уже кратчайший). Индексы пинов, ключи и смещения не меняются.
     */
    fun pathOrder(pins: List<Pin>, g: IntArray, w: Float = 1f, h: Float = 1f): IntArray {
        val m = g.size
        if (m <= 2) return g
        val ww = if (w.isFinite() && w > 0f) w else 1f; val hh = if (h.isFinite() && h > 0f) h else 1f
        val x = FloatArray(m) { pins[g[it]].u * ww }; val y = FloatArray(m) { pins[g[it]].v * hh }
        if (x.any { !it.isFinite() } || y.any { !it.isFinite() }) return g
        fun len(o: IntArray): Float { var s = 0f; for (i in 0 until o.size - 1) s += kotlin.math.hypot(x[o[i + 1]] - x[o[i]], y[o[i + 1]] - y[o[i]]); return s }
        val id = IntArray(m) { it }
        val idLen = len(id)
        val best = shortestOpenPath(m, x, y) ?: return g
        val bestLen = len(best)
        if (!(bestLen * REORDER_RATIO < idLen)) return g
        // корень - тот конец, ближе к которому стоит первый добавленный пин
        val at0 = best.indexOf(0)
        val o = if (at0 * 2 > m - 1) best.reversedArray() else best
        return IntArray(m) { g[o[it]] }
    }

    /** Кратчайший незамкнутый путь через точки: перебор до 7 точек, дальше - ближайший сосед + 2-opt. */
    private fun shortestOpenPath(m: Int, x: FloatArray, y: FloatArray): IntArray? {
        fun d(a: Int, b: Int) = kotlin.math.hypot(x[a] - x[b], y[a] - y[b])
        if (m <= 7) {
            val cur = IntArray(m) { it }; var best: IntArray? = null; var bestLen = Float.MAX_VALUE
            fun permute(k: Int) {
                if (k == m) {
                    if (cur[0] > cur[m - 1]) return   // путь и обратный - одно и то же
                    var s = 0f; for (i in 0 until m - 1) s += d(cur[i], cur[i + 1])
                    if (s < bestLen - 1e-4f) { bestLen = s; best = cur.copyOf() }
                    return
                }
                for (i in k until m) {
                    var t = cur[k]; cur[k] = cur[i]; cur[i] = t
                    permute(k + 1)
                    t = cur[k]; cur[k] = cur[i]; cur[i] = t
                }
            }
            permute(0)
            return best
        }
        var bestOrder: IntArray? = null; var bestLen = Float.MAX_VALUE
        for (start in 0 until m) {
            val used = BooleanArray(m); val o = IntArray(m); o[0] = start; used[start] = true
            for (i in 1 until m) {
                var bj = -1; var bd = Float.MAX_VALUE
                for (j in 0 until m) if (!used[j]) { val dd = d(o[i - 1], j); if (dd < bd) { bd = dd; bj = j } }
                o[i] = bj; used[bj] = true
            }
            var improved = true; var guard = 0
            while (improved && guard++ < 50) {
                improved = false
                for (i in 0 until m - 2) for (j in i + 2 until m) {
                    val a = o[i]; val b = o[i + 1]; val c = o[j]; val e = if (j + 1 < m) o[j + 1] else -1
                    val before = d(a, b) + (if (e >= 0) d(c, e) else 0f)
                    val after = d(a, c) + (if (e >= 0) d(b, e) else 0f)
                    if (after < before - 1e-4f) { o.reverse(i + 1, j + 1); improved = true }
                }
            }
            var s = 0f; for (i in 0 until m - 1) s += d(o[i], o[i + 1])
            if (s < bestLen) { bestLen = s; bestOrder = o }
        }
        return bestOrder
    }
}
