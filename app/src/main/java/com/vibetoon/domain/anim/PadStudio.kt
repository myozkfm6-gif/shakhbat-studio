package com.vibetoon.domain.anim

import com.vibetoon.domain.render.LayerTransform

/**
 * 0.8.10 (Бета): весь путь 2D-контроллера от правки сетки до кадра, одним модулем без Android - редактор вызывает
 * эти функции, а юнит-тесты проходят тот же путь целиком (рот из нескольких слоёв, пины, промежуточные положения).
 *
 *  1. Начало правки ([PadEditSet]): смещения вершин и пинов ВСЕХ слоёв с сеткой на этом рисунке в момент выбора узла.
 *     Раньше снимались только привязанные слои: правка непривязанного слоя (нижняя губа, когда к контроллеру привязана
 *     верхняя) не попадала в ключ, а пины этого слоя оставались согнутыми навсегда - точка ничего не анимировала.
 *  2. Куда пишет ADD KEY ([keySpot]): узел под точкой; точка между узлами - на оси добавляется узел (деления
 *     умножаются, ключи остаются на своих местах: «полуоткрыт» = Mouth Open 0.5); иначе - ближайший узел.
 *  3. Запись ([bake]): форма каждого слоя = видимое сейчас (ΔV в точке + правка с начала, с учётом пинов). Слой с
 *     правкой, но без привязки, привязывается автоматически (как ключ параметра в Live2D). Правка уходит из вершин и
 *     пинов (V = V0 + ΔV, без удвоения).
 *  4. Кадр ([visible]): V_m = V_m0 + Σ ΔV_m(u, v), затем пины - ровно то, что рисует редактор и экспорт.
 */
class PadLayerCtx(
    val layer: Int,
    val mesh: Mesh,
    val pins: List<Pin> = emptyList(),
    val w: Float = 1f,
    val h: Float = 1f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f
)

/** Куда записывается ключ: контроллер (возможно, с добавленным узлом), узел и значения осей узла. */
class PadKeySpot(val pad: ParamPad, val node: Int, val u: Float, val v: Float, val refined: Boolean, val snapped: Boolean)

/**
 * Итог ADD KEY: новый контроллер, узел, слои с записанной формой, автоматически привязанные слои, слои со сброшенными
 * формами (сетка сменилась) и начала правки, к которым возвращаются вершины и пины ([PadEditRef.restore]).
 */
class PadBake(
    val pad: ParamPad,
    val node: Int,
    val keyed: List<Int>,
    val bound: List<Int>,
    val reset: Int,
    val restore: List<PadEditRef>,
    val refined: Boolean,
    val snapped: Boolean,
    /** 0.8.12: слои, у которых в узел записана трансформация. */
    val xfKeyed: List<Int> = emptyList(),
    /** 0.8.12: слои, чья незаписанная трансформация перенесена в ключ (убирается из `base` в [PadStudio.restore]). */
    val xfCleared: List<Int> = emptyList()
)

object PadStudio {
    /** Точка ближе этой доли оси к узлу более мелкой сетки - ключ ложится в новый узел (0.5 ± 0.04 -> узел 0.5). */
    const val REFINE_TOL = 0.04f
    /**
     * Предел сдвига вершины в форме у квадратного слоя (доли слоя): защита от «улёта» при повреждённых данных.
     * 0.8.14: = [DeformLimit.SPAN]; у вытянутого слоя предел по короткой стороне больше (пиксели от большей стороны).
     */
    const val SHAPE_LIMIT = DeformLimit.SPAN

    /**
     * Узел для ADD KEY на кадре [frame]. Точка на узле - он сам. Между узлами: для каждой оси ищется наименьшее
     * кратное число делений (до [ParamPad.MAX_DIV]), у которого узел ближе [REFINE_TOL] к точке, - сетка мельчает,
     * старые ключи остаются на тех же положениях; не нашлось (или [refine] = false) - ближайший узел. Ось с ключами
     * таймлайна получает ключ на кадре в значении узла (точка встаёт ровно на узел - картинка не прыгает).
     */
    fun keySpot(p: ParamPad, frame: Int, refine: Boolean = true): PadKeySpot? {
        val ff = frame.toFloat()
        val u = p.x.valueAt(ff); val v = p.y.valueAt(ff)
        val n0 = ParamPadMath.nodeAt(p, u, v)
        if (n0 >= 0) return PadKeySpot(p, n0, u, v, refined = false, snapped = false)
        var refined = false; var snapped = false
        fun fix(a: PadAxis, value: Float): Pair<Int, Float> {
            val div = a.divisions
            if (div <= 0) return 0 to 0f
            val on = ParamPadMath.nodeOnAxis(value, div)
            if (on >= 0) return div to on.toFloat() / div
            if (refine) {
                var d = div * 2
                while (d <= ParamPad.MAX_DIV) {
                    val r = Math.round(ParamPadMath.clamp01(value) * d)
                    if (kotlin.math.abs(value - r.toFloat() / d) <= REFINE_TOL) { refined = true; return d to r.toFloat() / d }
                    d += div
                }
            }
            snapped = true
            return div to Math.round(ParamPadMath.clamp01(value) * div).toFloat() / div
        }
        val (xd, xu) = fix(p.x, u)
        val (yd, yv) = fix(p.y, v)
        val g = ParamPadMath.regrid(p, xd, yd) ?: return null
        fun put(a: PadAxis, value: Float): PadAxis = if (a.keys.isNotEmpty()) a.withKey(frame, value).copy(value = value) else a.copy(value = value)
        val q = g.copy(x = put(g.x, xu), y = if (g.y.divisions == 0) g.y else put(g.y, yv))
        val n = ParamPadMath.nodeAt(q, q.x.valueAt(ff), q.y.valueAt(ff))
        if (n < 0) return null
        return PadKeySpot(q, n, q.x.valueAt(ff), q.y.valueAt(ff), refined, snapped)
    }

    /** Слои из [ctx], у которых с начала правки [set] сдвинуты вершины или пины. */
    fun pendingLayers(set: PadEditSet?, ctx: List<PadLayerCtx>, base: Map<Int, LayerTransform>, anim: Animation, frame: Int, fx: Boolean): List<Int> {
        if (set == null) return emptyList()
        var out: ArrayList<Int>? = null
        for (c in ctx) {
            val r = set.ref(c.layer)?.takeIf { it.mesh === c.mesh } ?: continue
            if (r.hasEdit(c.pins.size, frame, fx, base, anim)) (out ?: ArrayList<Int>().also { out = it }).add(c.layer)
        }
        return out ?: emptyList()
    }

    /** Правка слоя с начала [ref] как видимая разница итоговой сетки (вершины + пины) при добавке контроллера [cur]. */
    fun editOf(c: PadLayerCtx, ref: PadEditRef, cur: FloatArray, base: Map<Int, LayerTransform>, anim: Animation, frame: Int, fx: Boolean): FloatArray {
        val edit = ref.edit(frame, fx, base, anim)
        if (c.pins.isEmpty()) return edit
        val own = MeshMath.offsets(c.layer, c.mesh, frame, base, anim, fx)
        val poff = PuppetMath.offsets(c.layer, c.pins.size, frame, base, anim, fx)
        val pe = ref.pinEdit(c.pins.size, frame, fx, base, anim)
        // 0.8.11: пины лежат на ВИДИМОЙ форме (покой пути = пин + сдвиг формы cur в точке пина, см. PadPins) - внутри visibleEdit
        return PadEditRef.visibleEdit(c.mesh, own, edit, cur, c.pins, poff, pe, c.w, c.h, c.scaleX, c.scaleY)
    }

    /**
     * ADD KEY для контроллера [p] на кадре [frame]. [ctx] - слои с сеткой на этом рисунке (все, не только привязанные),
     * [set] - начало правки. [only] - «ADD KEY только для слоя». [autoBind] - слой с правкой без привязки привязывается.
     * Ничего не меняет: вершины и пины возвращает вызывающий ([PadBake.restore]) после записи Undo. null - некуда писать
     * (нет ни одного привязанного слоя с сеткой и нет правки).
     */
    fun bake(p: ParamPad, set: PadEditSet?, ctx: List<PadLayerCtx>, base: Map<Int, LayerTransform>, anim: Animation,
             frame: Int, fx: Boolean, only: Int? = null, autoBind: Boolean = true, xfPending: Map<Int, FloatArray> = emptyMap()): PadBake? {
        val spot = keySpot(p, frame) ?: return null
        val ff = frame.toFloat()
        val u0 = p.x.valueAt(ff); val v0 = p.y.valueAt(ff)
        // какие слои получают форму: привязанные + (автоматически) слои с правкой без привязки
        val extra = ArrayList<Int>()
        if (only != null) {
            if (p.target(only) == null && (ctx.any { it.layer == only } || xfPending.containsKey(only))) extra += only
        } else if (autoBind) {
            for (l in pendingLayers(set, ctx, base, anim, frame, fx)) if (p.target(l) == null) extra += l
            // 0.8.12: слой, сдвинутый/повёрнутый «Трансформацией» при открытом контроллере, тоже привязывается сам
            for (l in xfPending.keys) if (p.target(l) == null && l !in extra) extra += l
        }
        var n = spot.pad
        val bound = ArrayList<Int>()
        // новый слой: в узлах, где ключи уже есть, - исходный вид (ΔV = 0), иначе его единственный ключ держался бы везде
        for (l in extra) {
            val count = ctx.firstOrNull { it.layer == l }?.mesh?.count
            // 0.8.12: слой без сетки (только трансформация) - просто привязка; нейтраль в старых узлах ставит withXform
            val m = if (count != null) n.withRestLayer(l, count) else n.withLayer(l)
            if (m !== n) { bound += l; n = m }
        }
        val keyed = ArrayList<Int>(); val restore = ArrayList<PadEditRef>()
        var reset = 0
        for (c in ctx) {
            if (only != null && c.layer != only) continue
            val tg = n.target(c.layer) ?: continue
            val count = c.mesh.count
            val fits = tg.fits(count)
            if (!fits && tg.keyedCount > 0) reset++
            // видимое сейчас: ΔV в точке (по сетке до добавления узла - формы те же) + правка с начала
            val cur = if (fits) ParamPadRig.deltaOf(p, c.layer, u0, v0, count) else FloatArray(count * 2)
            val ref = set?.ref(c.layer)?.takeIf { it.mesh === c.mesh }
            val edit = if (ref == null) null else editOf(c, ref, cur, base, anim, frame, fx)
            // 0.8.13: форма хранится ровно такой, какой её видно (без поправок): ключ и показ до записи совпадают
            val shape = FloatArray(count * 2) { k ->
                val x = cur[k] + (edit?.getOrNull(k) ?: 0f)
                // 0.8.14: предел - только от «улёта», в пикселях от большей стороны слоя (тонкая губа не упирается в рамку)
                if (k % 2 == 0) DeformLimit.clamp(x, c.w, c.h) else DeformLimit.clamp(x, c.h, c.w)
            }
            n = n.withShape(c.layer, spot.node, shape, count)
            keyed += c.layer
            if (ref != null) restore += ref
        }
        // 0.8.12: трансформации узла - у привязанных слоёв с трансформациями и у слоёв с незаписанной трансформацией:
        // значение = видимое сейчас (сумма по весам в точке) + незаписанная правка; правка уходит из слоя (restore)
        val xfKeyed = ArrayList<Int>(); val xfCleared = ArrayList<Int>()
        for (t in n.targets) {
            val l = t.layer
            if (only != null && l != only) continue
            val pend = xfPending[l]?.takeIf { !PadXf.isZero(it) }
            if (pend == null && t.xfCount == 0) continue
            val cur = ParamPadRig.xformOf(p, l, u0, v0)
            n = n.withXform(l, spot.node, PadXf.add(cur, pend))
            xfKeyed += l
            if (pend != null) xfCleared += l
        }
        if (keyed.isEmpty() && xfKeyed.isEmpty()) return null
        return PadBake(n, spot.node, keyed, bound, reset, restore, spot.refined, spot.snapped, xfKeyed, xfCleared)
    }

    /** Вернуть вершины и пины слоёв итога [b] к началу правки: [base] меняется на месте, возвращается анимация. */
    fun restore(b: PadBake, base: MutableMap<Int, LayerTransform>, anim: Animation): Animation {
        var a = anim
        for (r in b.restore) a = r.restore(base, a)
        for (l in b.xfCleared) base.remove(PadXf.id(l))   // 0.8.12: трансформация теперь в ключе - слой к нейтрали
        return a
    }

    /**
     * Итоговые смещения вершин слоя на кадре - то же, что рисует редактор: свои смещения (ручные + ключи вершин),
     * плюс ΔV всех контроллеров слоя в их точках на кадре, плюс деформация пинов. Вне горячего пути (тесты, проверка).
     */
    fun visible(pads: List<ParamPad>, c: PadLayerCtx, base: Map<Int, LayerTransform>, anim: Animation, frame: Int, fx: Boolean): FloatArray {
        val v0 = MeshMath.offsets(c.layer, c.mesh, frame, base, anim, fx)
        val d = ParamPadRig.sumOf(pads, c.layer, c.mesh.count, frame.toFloat())
        val poff = if (c.pins.isEmpty()) FloatArray(0) else PuppetMath.offsets(c.layer, c.pins.size, frame, base, anim, fx)
        // 0.8.14: как в Live2D - пины на своей сетке, формы ключей складываются сверху (PadPins.compose)
        return PadPins.compose(c.mesh, v0, d, c.pins, poff, c.w, c.h, c.scaleX, c.scaleY)
    }
}

/**
 * 0.8.11 (Бета): пины на форме 2D-контроллера. Пин хранится в исходной сетке (u, v), а рисуется и тянется со сдвигом
 * формы ΔV в своей точке (0.8.10). Раньше путь через пины привязывался к ИСХОДНОМУ положению пинов, а вершины - к
 * видимой (уже открытой) форме: у открытого рта путь шёл по закрытой линии губ, вершины нижней губы оказывались далеко
 * от него по нормали, и лёгкий сдвиг среднего пина гнул уголки и сминал треугольники у верхней губы. Теперь покой пути =
 * пин + сдвиг формы в точке пина (та же вершина, что у рисования и перетаскивания): путь лежит на видимой губе, и
 * деформация плавная при любом открытии. Без контроллера (сдвига нет) - те же самые пины (тот же объект, 0.8.10).
 */
object PadPins {
    private class Memo(val pins: List<Pin>, val near: IntArray)
    private val memo = java.util.WeakHashMap<Mesh, Memo>()

    /** Ближайшая к точке (u, v) исходной сетки вершина; -1 - вершин нет. */
    fun nearest(mesh: Mesh, u: Float, v: Float): Int {
        var best = -1; var bd = Float.MAX_VALUE
        for (k in 0 until mesh.count) { val du = mesh.u(k) - u; val dv = mesh.v(k) - v; val dd = du * du + dv * dv; if (dd < bd) { bd = dd; best = k } }
        return best
    }

    /** Ближайшие вершины всех пинов (запоминаются по сетке и списку пинов: в покое и при анимации - без перебора). */
    fun anchors(mesh: Mesh, pins: List<Pin>): IntArray {
        synchronized(memo) { memo[mesh]?.let { if (it.pins === pins || it.pins == pins) return it.near } }
        val near = IntArray(pins.size) { nearest(mesh, pins[it].u, pins[it].v) }
        synchronized(memo) { memo[mesh] = Memo(pins, near) }
        return near
    }

    /** Сдвиг формы [delta] (2 числа на вершину, доли слоя) в точке пина [i]; нечисловое - 0. */
    fun shiftAt(mesh: Mesh, pins: List<Pin>, delta: FloatArray, i: Int, out: FloatArray) {
        out[0] = 0f; out[1] = 0f
        val k = anchors(mesh, pins).getOrElse(i) { -1 }
        if (k < 0 || k * 2 + 1 >= delta.size) return
        val x = delta[k * 2]; val y = delta[k * 2 + 1]
        if (x.isFinite() && y.isFinite()) { out[0] = x; out[1] = y }
    }

    /**
     * 0.8.14: итоговая сетка слоя - как в Live2D: V = PIN(V0) + Σ w·ΔV. Пины (путь/ARAP) решаются на СВОИХ
     * смещениях слоя [own] (база + ключи вершин), их поле сдвига от узла контроллера не зависит; формы ключей [delta]
     * складываются сверху линейно.
     *
     * Раньше (0.8.11-0.8.13) покой пути ехал за формой (пин + ΔV в его точке), а вершины решались на видимой форме:
     * поле пинов зависело от узла нелинейно. При открытии рта и между узлами смещения пинов в базе давали РАЗНЫЙ сдвиг
     * на каждом промежуточном положении - кусок губы «уезжал» вместе с пинами, у соседних слоёв (кожа, зубы) без пинов
     * появлялась щель. Теперь поле пинов одно на все узлы: интерполяция - ровно смесь записанных форм, без «убегания».
     * Пин по-прежнему рисуется и тянется на видимой губе: ближайшая к пину вершина = V0 + смещение пина + ΔV в ней.
     * [delta] null/другой длины - только пины (как в 0.8.7); пинов нет - [own] + [delta]. Решение пинов - то же
     * [PuppetMath.addTo] (локальное, без скрытых поправок, 0.8.13).
     */
    fun compose(mesh: Mesh, own: FloatArray, delta: FloatArray?, pins: List<Pin>, pinOff: FloatArray, w: Float, h: Float,
                scaleX: Float = 1f, scaleY: Float = 1f): FloatArray {
        val p = if (pins.isEmpty() || pinOff.size < pins.size * 2) own else PuppetMath.addTo(mesh, own, pins, pinOff, w, h, scaleX, scaleY)
        if (delta == null || delta.size != p.size) return p
        return FloatArray(p.size) { k -> (p[k] + delta[k]).let { if (it.isFinite()) it else p[k] } }
    }

    /** Пины в покое на форме [delta]: (u + ΔV, v + ΔV) в точке каждого пина. null/пусто/нулевой сдвиг - те же [pins]. */
    fun shift(mesh: Mesh, pins: List<Pin>, delta: FloatArray?): List<Pin> {
        if (delta == null || pins.isEmpty() || mesh.count == 0 || delta.size < mesh.count * 2) return pins
        val near = anchors(mesh, pins)
        var out: ArrayList<Pin>? = null
        for ((i, p) in pins.withIndex()) {
            val k = near.getOrElse(i) { -1 }
            if (k < 0) continue
            val x = delta[k * 2]; val y = delta[k * 2 + 1]
            if (!x.isFinite() || !y.isFinite() || (kotlin.math.abs(x) < 1e-7f && kotlin.math.abs(y) < 1e-7f)) continue
            val o = out ?: ArrayList(pins).also { out = it }
            o[i] = p.copy(u = p.u + x, v = p.v + y)
        }
        return out ?: pins
    }
}
