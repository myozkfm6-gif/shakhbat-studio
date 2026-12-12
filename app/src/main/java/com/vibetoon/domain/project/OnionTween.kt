package com.vibetoon.domain.project

import com.vibetoon.domain.model.GroupNode
import com.vibetoon.domain.model.LeafNode
import com.vibetoon.domain.model.Node
import com.vibetoon.domain.render.LayerTransform
import kotlin.math.abs

/**
 * 0.3.5: калька (Onion Skin) для твиннинговой анимации - анимации по ключам (трансформация, кривые и физика между
 * ключами, вершины сетки, формы символа). Отдельного рисунка на каждый кадр нет, поэтому призрак - это тот же слой
 * (или группа целиком), состояние которого вычислено на соседнем кадре `t ± шаг` (или на соседних ключах):
 * полупрозрачная копия с тонировкой «до/после», как у покадровой кальки. Текстура не копируется - призрак рисует
 * живую текстуру слоя (таблица псевдонимов), поэтому калька твиннинга не грузит файлов и не тратит память на текстуры.
 *
 * Здесь - чистые функции (JVM-тесты): на каких кадрах стоят призраки, отображение ключей в кадры проекта с учётом
 * плашки (скорость, цикл), id призраков, копия поддерева сцены и место вставки в дерево (под стопкой обтравки слоя).
 */
object OnionTween {
    /**
     * Узлов в одном призраке не больше (слой или группа с детьми, родительские группы и кости-«водители»);
     * больше - калька твиннинга не строится. 0.3.6: 32 -> 96 (персонаж на костях - десятки слоёв и костей).
     */
    const val MAX_NODES = 96
    /** Шаг между призраками в режиме «по кадрам». */
    const val MIN_GAP = 1
    const val MAX_GAP = 24
    const val DEFAULT_GAP = 3
    /** Варианты шага в окне кальки. */
    val GAP_CHOICES = listOf(1, 2, 3, 4, 6, 8, 12, 24)
    /** Ключей одной дорожки в кадрах проекта - не больше (цикл плашки повторяет ключи до конца проекта). */
    const val MAX_KEY_FRAMES = 512

    /**
     * id призраков: узлы в координатах холста (картинки, рисунки, текст, символы, медиа-группы) - из [MEDIA_POOL],
     * узлы в координатах PSD (слои и папки PSD) - из [PSD_POOL] (ниже MEDIA_ID_BASE: SceneBuilder кладёт их в
     * пространство PSD без пересчёта координат). Пулы не пересекаются с id слоёв, костей, вершин и призраков кальки рисунков.
     */
    const val MEDIA_POOL = 899_000      // сразу под GHOST_BASE (900 000) призраков кальки рисунков
    const val PSD_POOL = 99_000
    const val POOL_SIZE = OnionSkin.SLOTS_PER_LAYER * MAX_NODES

    fun isGhostId(id: Int): Boolean = id in MEDIA_POOL until MEDIA_POOL + POOL_SIZE || id in PSD_POOL until PSD_POOL + POOL_SIZE

    /** id призрака узла [index] (порядок обхода поддерева) в месте [slot] (0..7); [media] - пространство узла. */
    fun ghostId(slot: Int, index: Int, media: Boolean): Int {
        require(slot in 0 until OnionSkin.SLOTS_PER_LAYER && index in 0 until MAX_NODES)
        return (if (media) MEDIA_POOL else PSD_POOL) + slot * MAX_NODES + index
    }

    /** Призрак твиннинга: место [slot], сторона, номер (0 - ближайший), кадр проекта [frame], цвет и непрозрачность. */
    data class Ghost(val slot: Int, val before: Boolean, val index: Int, val frame: Int,
                     val r: Float, val g: Float, val b: Float, val alpha: Float, val tint: Boolean)

    /**
     * Кадры призраков на кадре [frame]. [keyFrames] - кадры ключей слоя (и его детей) в кадрах проекта; [first]..[last] -
     * видимый отрезок проекта (сцена). Режим «по ключам» ([OnionSettings.tweenByKeys]): ближайшие ключи до и после
     * (сам текущий кадр - не призрак); «по кадрам»: `frame - шаг·i` и `frame + шаг·i`. Глубина, непрозрачность, цвета,
     * затухание и тонировка - общие настройки кальки. Без ключей (слой не анимирован) призраков нет.
     */
    fun plan(frame: Int, keyFrames: Collection<Int>, first: Int, last: Int, settings: OnionSettings): List<Ghost> {
        val s = OnionSkin.normalized(settings)
        if (!s.tween || keyFrames.isEmpty() || last < first || (s.before == 0 && s.after == 0)) return emptyList()
        val prev: List<Int>; val next: List<Int>
        if (s.tweenByKeys) {
            val ks = keyFrames.filter { it in first..last }.distinct().sorted()
            prev = ks.filter { it < frame }.reversed().take(s.before)
            next = ks.filter { it > frame }.take(s.after)
        } else {
            val gap = s.tweenGap
            prev = (1..s.before).map { frame - gap * it }.filter { it >= first }
            next = (1..s.after).map { frame + gap * it }.filter { it <= last }
        }
        val out = ArrayList<Ghost>(prev.size + next.size)
        fun c(color: Int, sh: Int) = ((color shr sh) and 0xFF) / 255f
        prev.forEachIndexed { i, f -> out += Ghost(i, true, i, f, c(s.beforeColor, 16), c(s.beforeColor, 8), c(s.beforeColor, 0), OnionSkin.alpha(s.beforeAlpha, i, s.falloff), s.tint) }
        next.forEachIndexed { i, f -> out += Ghost(OnionSkin.MAX_DEPTH + i, false, i, f, c(s.afterColor, 16), c(s.afterColor, 8), c(s.afterColor, 0), OnionSkin.alpha(s.afterAlpha, i, s.falloff), s.tint) }
        return out
    }

    /**
     * Кадры ключей [keys] (время ключей) в кадрах проекта для слоя с плашкой [clip] (null - без плашки): ключ до начала
     * плашки - как есть; внутри - с учётом скорости (`start + (k - start) / speed`); цикл повторяет ключи плашки до
     * [duration]. Обратное к [Clip.animFrame]; не больше [MAX_KEY_FRAMES] кадров.
     */
    fun projectKeyFrames(keys: Collection<Int>, clip: Clip?, duration: Int): List<Int> {
        if (keys.isEmpty()) return emptyList()
        if (clip == null) return keys.distinct().sorted().take(MAX_KEY_FRAMES)
        val speed = if (clip.speed.isFinite() && clip.speed > 0f) clip.speed else 1f
        val srcLen = (clip.length * speed).coerceAtLeast(1f)
        val out = java.util.TreeSet<Int>()
        for (k in keys) {
            if (k < clip.start) { out += k; continue }
            val local = k - clip.start
            if (local > srcLen + 1e-3f) continue      // ключ за концом плашки - не виден
            val f0 = clip.start + local / speed
            if (!clip.loop) { out += Math.round(f0); continue }
            val period = clip.length.coerceAtLeast(1)
            var f = f0
            while (f < duration && out.size < MAX_KEY_FRAMES) { out += Math.round(f); f += period }
        }
        return out.take(MAX_KEY_FRAMES)
    }

    /** Узлов-призраков на кадре не больше: у группы из многих слоёв призраков меньше (ближайшие остаются). */
    const val NODE_BUDGET = 192

    /**
     * Ограничение числа призраков по бюджету узлов: при [nodesPerGhost] узлах в призраке их не больше
     * NODE_BUDGET / nodesPerGhost (минимум один - ближайший); остаются ближайшие по обе стороны поровну.
     */
    fun limit(plan: List<Ghost>, nodesPerGhost: Int): List<Ghost> {
        if (nodesPerGhost <= 0 || nodesPerGhost > MAX_NODES) return emptyList()
        val max = (NODE_BUDGET / nodesPerGhost).coerceAtLeast(1)
        if (plan.size <= max) return plan
        return plan.sortedWith(compareBy<Ghost>({ it.index }, { if (it.before) 0 else 1 })).take(max).sortedBy { it.slot }
    }

    /** Одинаковые трансформации (призрак совпал бы со слоем - не рисуется, лишние полупрозрачные копии не копятся). */
    fun same(a: LayerTransform, b: LayerTransform, eps: Float = 1e-3f): Boolean =
        abs(a.dx - b.dx) <= eps * 100 && abs(a.dy - b.dy) <= eps * 100 && abs(a.scaleX - b.scaleX) <= eps &&
            abs(a.scaleY - b.scaleY) <= eps && abs(a.rotation - b.rotation) <= eps && abs(a.opacity - b.opacity) <= eps

    /** Узел [id] в дереве [roots] или null. */
    fun find(roots: List<Node>, id: Int): Node? {
        for (n in roots) {
            if (n.id == id) return n
            if (n is GroupNode) find(n.children, id)?.let { return it }
        }
        return null
    }

    /** id узлов поддерева [node] в порядке обхода (сам узел первым); null - больше [MAX_NODES]. */
    fun subtree(node: Node): List<Int>? {
        val out = ArrayList<Int>()
        fun walk(n: Node): Boolean {
            if (out.size >= MAX_NODES) return false
            out += n.id
            if (n is GroupNode) for (c in n.children) if (!walk(c)) return false
            return true
        }
        return if (walk(node)) out else null
    }

    /**
     * Копия поддерева [node] с id из [idOf] (исходный id -> id призрака): листья без обтравки и в обычном режиме
     * наложения (призрак - ориентир, не участвует в масках и режимах), видимость и непрозрачность - как у исходных.
     */
    fun copy(node: Node, idOf: (Int) -> Int): Node = when (node) {
        is LeafNode -> node.copy(id = idOf(node.id), name = "onion", clipped = false, blend = "norm")
        is GroupNode -> node.copy(id = idOf(node.id), name = "onion", blend = "norm", children = node.children.map { copy(it, idOf) })
    }

    /**
     * Вставляет призраков [ghosts] слоя/группы [owner] в дерево [roots] рядом с ним - в ту же группу (призрак наследует
     * трансформации и деформации родительских групп) и ПОД всю стопку обтравки слоя (обтравленные слои над ним
     * по-прежнему обтравливаются им, а не призраком). Порядок: [ghosts] рисуются в переданном порядке, сразу под
     * стопкой. Слоя нет в дереве - призраки поверх всего (как у кальки рисунков).
     */
    fun insert(roots: List<Node>, owner: Int, ghosts: List<Node>): List<Node> {
        if (ghosts.isEmpty()) return roots
        var done = false
        fun place(list: List<Node>): List<Node> {
            val i = list.indexOfFirst { it.id == owner }
            if (i >= 0) {
                var base = i
                // обтравка: слой с clipped обтравливается ближайшим необтравленным ниже - призрак встаёт под основание стопки
                while (base > 0 && (list[base] as? LeafNode)?.clipped == true) base--
                done = true
                return list.subList(0, base) + ghosts + list.subList(base, list.size)
            }
            var changed = false
            val out = list.map { n ->
                if (!done && n is GroupNode) {
                    val kids = place(n.children)
                    if (kids !== n.children) { changed = true; n.copy(children = kids) } else n
                } else n
            }
            return if (changed) out else list
        }
        val r = place(roots)
        return if (done) r else roots + ghosts
    }

    // ---- 0.3.6: калька твиннинга для персонажей на костях и привязках ----
    // Причина «призраков нет» в реальных проектах: слой двигают кости (привязка link к кости) или родитель-группа, а
    // ключи стоят на костях/родителе. Раньше ключи искались только у выбранного поддерева, а копия-призрак шла за
    // костью ТЕКУЩЕГО кадра. Теперь призрак - «блок»: копия поддерева (и при необходимости родительских групп) плюс
    // виртуальные копии «водителей» (кости, null-объекты, слои по link), все - в позе кадра призрака.

    /** Блок призрака: [anchor] - узел, рядом с которым встаёт копия (null - корни сцены, перед [insertAt]). */
    data class Unit(
        val anchor: Int?,
        /** Узлы дерева, которые копируются (порядок обхода). */
        val nodes: List<Int>,
        /** Узлы, скопированные целиком (выбранные поддеревья) - у них тонировка, как раньше. */
        val full: Set<Int>,
        /** Верхушки копии: у них непрозрачность кальки. */
        val tops: List<Int>,
        /** «Водители» вне копии, найденные по привязкам и скинингу (кости, null-объекты, слои). */
        val drivers: List<Int>,
        /** Место вставки копии в дерево. */
        val insertAt: Int
    )

    /** id узлов на пути от корня до [id] (включая его) или null. */
    fun pathTo(roots: List<Node>, id: Int): List<Int>? {
        for (n in roots) {
            if (n.id == id) return listOf(id)
            if (n is GroupNode) pathTo(n.children, id)?.let { return listOf(n.id) + it }
        }
        return null
    }

    /** Цепочка привязок вверх от [start] (без самих стартовых, если они не встретились выше); циклы безопасны. */
    fun closure(start: Collection<Int>, links: Map<Int, Int>): LinkedHashSet<Int> {
        val out = LinkedHashSet<Int>()
        for (s in start) {
            var p = links[s]
            var guard = 0
            while (p != null && guard++ < 4096) {
                if (!out.add(p)) break
                p = links[p]
            }
        }
        return out
    }

    /** Все кости одного скелета с костью [bone]: от корневой кости (вверх по привязкам к костям) - вниз. */
    fun rigBones(bone: Int, links: Map<Int, Int>, bones: Set<Int>): Set<Int> {
        if (bone !in bones) return emptySet()
        fun root(b: Int): Int {
            var r = b; var guard = 0
            while (guard++ < 4096) { val p = links[r]; if (p == null || p !in bones || p == b) break; r = p }
            return r
        }
        val top = root(bone)
        return bones.filterTo(LinkedHashSet()) { root(it) == top }
    }

    /**
     * Узлы дерева, которые двигают [drivers]: привязка (link) по цепочке ведёт к одному из них или слой скиннингован
     * к одной из костей ([skins]: слой -> кости). Сами водители в ответ не входят.
     */
    fun drivenBy(roots: List<Node>, drivers: Set<Int>, links: Map<Int, Int>, skins: Map<Int, Collection<Int>> = emptyMap()): Set<Int> {
        if (drivers.isEmpty()) return emptySet()
        val out = LinkedHashSet<Int>()
        fun walk(ns: List<Node>) {
            for (n in ns) {
                if (n.id !in drivers && (closure(listOf(n.id), links).any { it in drivers } || skins[n.id]?.any { it in drivers } == true)) out += n.id
                if (n is GroupNode) walk(n.children)
            }
        }
        walk(roots)
        return out
    }

    /**
     * Блок призрака для узлов [targets]. Общий предок целей (или сама цель) копируется со своими целями; если
     * родительская группа выше движется ([moves] - есть ключи у неё или у её водителей), копия начинается с самой
     * внешней такой группы - призрак повторит и движение родителя. Цели в разных корнях - копия корней (лишнее
     * обрезано), вставка под нижним из них. null - целей нет в дереве.
     */
    fun unit(roots: List<Node>, targets: Set<Int>, links: Map<Int, Int>, skins: Map<Int, Collection<Int>>, moves: (Int) -> Boolean): Unit? {
        val paths = targets.mapNotNull { pathTo(roots, it) }
        if (paths.isEmpty()) return null
        var common = paths[0]
        for (p in paths) { var i = 0; while (i < common.size && i < p.size && common[i] == p[i]) i++; common = common.subList(0, i) }
        val lca = common.lastOrNull()
        val ancestors = if (lca != null) common.dropLast(1) else emptyList()
        val moving = ancestors.indexOfFirst { a -> moves(a) || closure(listOf(a), links).any(moves) }
        val anchor = if (moving >= 0) ancestors[moving] else lca
        val nodes = ArrayList<Int>(); val full = LinkedHashSet<Int>()
        fun prune(n: Node, inFull: Boolean): Boolean {
            val whole = inFull || n.id in targets
            if (whole) { nodes += n.id; full += n.id; if (n is GroupNode) for (c in n.children) prune(c, true); return true }
            if (n !is GroupNode || subtreeHasAny(n, targets).not()) return false
            nodes += n.id
            for (c in n.children) prune(c, false)
            return true
        }
        val tops = ArrayList<Int>()
        if (anchor != null) {
            val a = find(roots, anchor) ?: return null
            prune(a, false); tops += anchor
        } else for (r in roots) if (prune(r, false)) tops += r.id
        if (tops.isEmpty()) return null
        val nodeSet = nodes.toHashSet()
        val bones = nodes.flatMap { skins[it].orEmpty() }
        val drivers = closure(nodes + bones, links).also { it.addAll(bones); it.addAll(closure(bones, links)) }.filter { it !in nodeSet }
        return Unit(anchor, nodes, full, tops, drivers, anchor ?: tops.first())
    }

    private fun subtreeHasAny(n: Node, ids: Set<Int>): Boolean {
        if (n.id in ids) return true
        return n is GroupNode && n.children.any { subtreeHasAny(it, ids) }
    }

    /**
     * Копия блока [u] с id из [idOf]: узлы из [Unit.full] - целиком ([copy]), промежуточные группы - только с ветками,
     * где есть цели. Порядок верхушек - как в дереве.
     */
    fun copyUnit(roots: List<Node>, u: Unit, idOf: (Int) -> Int): List<Node> {
        val keep = u.nodes.toHashSet()
        fun part(n: Node): Node? = when {
            n.id in u.full -> copy(n, idOf)
            n.id !in keep -> null
            n is GroupNode -> n.copy(id = idOf(n.id), name = "onion", blend = "norm", children = n.children.mapNotNull { part(it) })
            else -> copy(n, idOf)
        }
        return u.tops.mapNotNull { t -> find(roots, t)?.let { part(it) } }
    }
}
