package com.vibetoon.domain.anim

/**
 * 0.8.11 (Бета): ключи 2D-контроллеров на таймлайне - отдельная полоса «2D» под линейкой с КРУГЛЫМИ метками (круг не
 * занят другими метками: ключи слоёв - ромбы, флажки - треугольные метки на линейке, маркеры форм - фиолетовые флажки).
 * Кадр с ключом любой оси любого контроллера - один круг; у активного контроллера круг залит, у остальных - кольцо.
 * Без Android: расчёт кадров, попадание пальцем и переход к соседнему ключу проверяются юнит-тестами.
 */
object PadTimeline {
    private val NONE = IntArray(0)

    /** Кадры с ключами осей контроллеров [pads] (по возрастанию, без повторов); [only] - только этот контроллер. */
    fun frames(pads: List<ParamPad>, only: Int? = null): IntArray {
        var n = 0
        for (p in pads) if (only == null || p.id == only) n += p.x.keys.size + p.y.keys.size
        if (n == 0) return NONE
        val all = IntArray(n)
        var i = 0
        for (p in pads) {
            if (only != null && p.id != only) continue
            for (k in p.x.keys) all[i++] = k.frame
            for (k in p.y.keys) all[i++] = k.frame
        }
        all.sort()
        var w = 0
        for (r in all.indices) if (r == 0 || all[r] != all[r - 1]) all[w++] = all[r]
        return if (w == all.size) all else all.copyOf(w)
    }

    /** Соседний ключ после ([forward]) или до кадра [frame]; null - дальше ключей нет. */
    fun next(frames: IntArray, frame: Int, forward: Boolean): Int? {
        if (frames.isEmpty()) return null
        if (forward) { for (f in frames) if (f > frame) return f; return null }
        for (i in frames.indices.reversed()) if (frames[i] < frame) return frames[i]
        return null
    }

    /** Ключ под пальцем в точке [x] полосы (пиксели), [frameW] - ширина кадра, [grab] - радиус попадания; null - мимо. */
    fun hit(frames: IntArray, x: Float, frameW: Float, grab: Float): Int? {
        if (frames.isEmpty() || !(frameW > 0f) || !x.isFinite()) return null
        var best = -1; var bd = Float.MAX_VALUE
        for (f in frames) { val d = kotlin.math.abs(f * frameW - x); if (d < bd) { bd = d; best = f } }
        return if (best >= 0 && bd <= grab) best else null
    }

    /** Контроллеры с ключом оси на кадре [frame] (подпись и заливка круга). */
    fun ownersAt(pads: List<ParamPad>, frame: Int): List<ParamPad> =
        pads.filter { it.x.keyAt(frame) != null || it.y.keyAt(frame) != null }
}

/**
 * 0.8.11 (Бета): свёрнутые контроллеры панели (как группы параметров в Live2D). Только вид: набор хранится в редакторе,
 * не входит в Undo, .tsproj, сборку кадра и формы - свёртка не меняет ни картинку, ни ключи, ни GPU. Развёрнут и активен -
 * видно тело контроллера (площадка/ползунки, слои, ADD KEY); развёрнут, но не активен - одна строка значений; свёрнут -
 * только заголовок со стрелкой.
 */
object PadFold {
    fun toggle(folded: Set<Int>, id: Int): Set<Int> = if (id in folded) folded - id else folded + id

    /** Убрать номера удалённых контроллеров; ничего не изменилось - тот же объект (без лишней перерисовки). */
    fun prune(folded: Set<Int>, pads: List<ParamPad>): Set<Int> {
        if (folded.isEmpty()) return folded
        var keep: HashSet<Int>? = null
        for (id in folded) if (pads.none { it.id == id }) { keep = HashSet(folded); break }
        if (keep == null) return folded
        keep.retainAll(pads.mapTo(HashSet()) { it.id })
        return keep
    }

    fun expanded(folded: Set<Int>, id: Int): Boolean = id !in folded

    /** Тело (площадка, слои, ADD KEY) - только у активного развёрнутого контроллера: одна площадка на панели. */
    fun bodyVisible(folded: Set<Int>, active: Int, id: Int): Boolean = id == active && id !in folded

    fun collapseAll(pads: List<ParamPad>): Set<Int> = pads.mapTo(HashSet()) { it.id }

    /** Стрелка заголовка: ▾ - развёрнут, ▸ - свёрнут. */
    fun chevron(folded: Set<Int>, id: Int): String = if (id in folded) "▸" else "▾"
}
