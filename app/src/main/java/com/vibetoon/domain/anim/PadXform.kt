package com.vibetoon.domain.anim

import com.vibetoon.domain.render.LayerTransform

/**
 * 0.8.12 (Бета): трансформации слоёв в ключах 2D-контроллера (как деформаторы вращения/сдвига в Live2D). Пока
 * контроллер открыт, инструмент «Трансформация» не пишет ключи слоя на таймлайн: правка (сдвиг, масштаб, поворот)
 * копится как «незаписанная трансформация» слоя, ADD KEY переносит её в узел вместе с формами сеток.
 *
 * Трансформация узла - [SIZE] чисел от нейтрали: Δx, Δy (пиксели холста), ln sx, ln sy (логарифм множителя масштаба -
 * смешивание по весам даёт геометрическое среднее, без «провала» масштаба посередине), Δθ (радианы, без обёртки - между
 * узлами поворот идёт коротким путём, записанным в ключе). Итог кадра: T = T0 ⊕ Σ_k w_k(u, v)·X_k - всегда заново от
 * нейтрали T0, ничего не накапливается. Сложение покомпонентное и не зависит от порядка.
 *
 * Незаписанная трансформация хранится в общей таблице смещений редактора (`base`) под своим id ([id]): она попадает
 * в Undo/Redo и в «.tsproj» без новых полей снимка, переживает перемотку и закрытие панели. Хранение -
 * LayerTransform(dx, dy, scaleX = множитель, scaleY = множитель, rotation = Δθ).
 */
object PadXf {
    const val SIZE = 5
    const val DX = 0
    const val DY = 1
    const val LSX = 2
    const val LSY = 3
    const val ROT = 4
    /** Id незаписанных трансформаций в `base`: свободный диапазон (ниже - пины и пути, выше - текстуры Play). */
    const val ID_BASE = 820_000_000
    private const val SPAN = 80_000_000
    /** Предел сдвига (пиксели) и логарифма масштаба (×20 / ÷20): защита от повреждённых данных. */
    const val MOVE_MAX = 100_000f
    val LN_MAX: Float = kotlin.math.ln(20f)
    const val ROT_MAX = 64f
    /** Меньше этого - нет трансформации. */
    const val EPS = 1e-5f

    fun id(layer: Int): Int = ID_BASE + layer
    fun isId(id: Int): Boolean = id >= ID_BASE && id < ID_BASE + SPAN
    fun layerOf(id: Int): Int = id - ID_BASE

    /** Угол в (−π, π]. */
    fun wrap(a: Float): Float {
        if (!a.isFinite()) return 0f
        val pi = Math.PI.toFloat(); val tau = 2f * pi
        var r = a % tau
        if (r > pi) r -= tau
        if (r <= -pi) r += tau
        return r
    }

    private fun fin(x: Float, lim: Float): Float = if (!x.isFinite()) 0f else x.coerceIn(-lim, lim)

    /** Копия из [SIZE] чисел: нечисловое - 0, значения в пределах. */
    fun clean(d: FloatArray): FloatArray = FloatArray(SIZE) { c ->
        val x = d.getOrElse(c) { 0f }
        when (c) { DX, DY -> fin(x, MOVE_MAX); LSX, LSY -> fin(x, LN_MAX); else -> fin(x, ROT_MAX) }
    }

    fun isZero(d: FloatArray?): Boolean {
        if (d == null) return true
        for (c in 0 until minOf(SIZE, d.size)) if (kotlin.math.abs(d[c]) > EPS) return false
        return true
    }

    private fun lnRatio(to: Float, from: Float): Float {
        if (!to.isFinite() || !from.isFinite() || from == 0f) return 0f
        val r = to / from
        return if (r > 0f && r.isFinite()) fin(kotlin.math.ln(r), LN_MAX) else 0f
    }

    /** Разница «[to] ⊖ [from]»: Δx, Δy, ln(sx'/sx), ln(sy'/sy), Δθ (коротким путём). */
    fun of(from: LayerTransform, to: LayerTransform): FloatArray = floatArrayOf(
        fin(to.dx - from.dx, MOVE_MAX), fin(to.dy - from.dy, MOVE_MAX),
        lnRatio(to.scaleX, from.scaleX), lnRatio(to.scaleY, from.scaleY), wrap(to.rotation - from.rotation))

    /** Покомпонентная сумма (null - ноль). */
    fun add(a: FloatArray?, b: FloatArray?): FloatArray = FloatArray(SIZE) { c -> (a?.getOrNull(c) ?: 0f) + (b?.getOrNull(c) ?: 0f) }.let(::clean)

    /** T ⊕ d: сдвиг прибавляется, масштаб умножается на e^(ln s), поворот прибавляется. null/ноль - тот же [t]. */
    fun apply(t: LayerTransform, d: FloatArray?): LayerTransform {
        if (d == null || d.size < SIZE || isZero(d)) return t
        val sx = t.scaleX * kotlin.math.exp(fin(d[LSX], LN_MAX)); val sy = t.scaleY * kotlin.math.exp(fin(d[LSY], LN_MAX))
        return t.copy(dx = t.dx + fin(d[DX], MOVE_MAX), dy = t.dy + fin(d[DY], MOVE_MAX),
            scaleX = if (sx.isFinite()) sx else t.scaleX, scaleY = if (sy.isFinite()) sy else t.scaleY,
            rotation = t.rotation + fin(d[ROT], ROT_MAX))
    }

    /** Незаписанная трансформация -> запись `base`. */
    fun encode(d: FloatArray): LayerTransform {
        val c = clean(d)
        return LayerTransform(dx = c[DX], dy = c[DY], scaleX = kotlin.math.exp(c[LSX]), scaleY = kotlin.math.exp(c[LSY]), rotation = c[ROT])
    }

    /** Запись `base` -> Δx, Δy, ln sx, ln sy, Δθ. */
    fun decode(t: LayerTransform): FloatArray = clean(floatArrayOf(t.dx, t.dy, lnRatio(t.scaleX, 1f), lnRatio(t.scaleY, 1f), t.rotation))

    /** T ⊕ незаписанная трансформация [p] (запись `base`) без промежуточных массивов; null - тот же [t]. */
    fun applyPending(t: LayerTransform, p: LayerTransform?): LayerTransform {
        if (p == null) return t
        val ksx = if (p.scaleX > 0f && p.scaleX.isFinite()) p.scaleX else 1f
        val ksy = if (p.scaleY > 0f && p.scaleY.isFinite()) p.scaleY else 1f
        return t.copy(dx = t.dx + fin(p.dx, MOVE_MAX), dy = t.dy + fin(p.dy, MOVE_MAX), scaleX = t.scaleX * ksx, scaleY = t.scaleY * ksy,
            rotation = t.rotation + fin(p.rotation, ROT_MAX))
    }

    /** Незаписанная трансформация слоя [layer] из `base` или null (нет / нулевая). */
    fun pending(base: Map<Int, LayerTransform>, layer: Int): FloatArray? = base[id(layer)]?.let(::decode)?.takeIf { !isZero(it) }

    /**
     * Записать незаписанную трансформацию: у слоя «без контроллера» вид [raw] (ключи, база), правка инструментом дала
     * [wanted]. Хранится разница; нулевая - запись убирается. [base] меняется на месте.
     */
    fun store(base: MutableMap<Int, LayerTransform>, layer: Int, raw: LayerTransform, wanted: LayerTransform) {
        val d = of(raw, wanted)
        if (isZero(d)) base.remove(id(layer)) else base[id(layer)] = encode(d)
    }

    /**
     * 0.8.14: слои, трансформацию которых сцена обязана посчитать из-за 2D-контроллеров: слои с незаписанной
     * трансформацией (запись [id] в `base`) и слои с трансформациями в ключах узлов. Раньше в сцену попадали только
     * слои с базой/ключами таймлайна: у слоя без них (нижние зубы) «Трансформация» при открытом контроллере писала
     * незаписанную правку, точка опоры (считается через effective) ехала, а сам слой стоял - «двигается только точка».
     * [keys] - ключи `base`; добавляет в [out] и возвращает его.
     */
    fun sceneLayers(keys: Iterable<Int>, pads: List<ParamPad>, out: MutableSet<Int> = HashSet()): MutableSet<Int> {
        for (k in keys) if (isId(k)) out.add(layerOf(k))
        for (p in pads) for (t in p.targets) if (t.xfCount > 0) out.add(t.layer)
        return out
    }

    /** Слои из [layers], у которых есть незаписанная трансформация (по порядку [layers]). */
    fun pendingLayers(base: Map<Int, LayerTransform>, layers: Iterable<Int>): List<Int> {
        var out: ArrayList<Int>? = null
        for (l in layers) if (pending(base, l) != null) (out ?: ArrayList<Int>().also { out = it }).add(l)
        return out ?: emptyList()
    }

    /**
     * Вид слоя на кадре вне редактора (экспорт, проверка): T0 ⊕ незаписанная трансформация ⊕ Σ трансформаций
     * контроллеров. Без контроллеров и правок - тот же [t0].
     */
    fun withPads(t0: LayerTransform, pads: List<ParamPad>, base: Map<Int, LayerTransform>, layer: Int, frame: Float): LayerTransform {
        val t = applyPending(t0, base[id(layer)])
        if (pads.isEmpty()) return t
        return apply(t, ParamPadRig.xformSum(pads, layer, frame))
    }
}

/**
 * 0.8.12 (Бета): правка точки сетки или пина при открытом 2D-контроллере. Своё смещение точки = база + ключ дорожки
 * на кадре (FX вкл.). Чтобы точка встала в [ox], [oy] БЕЗ нового ключа на таймлайне, меняется только база:
 * база = цель − ключ кадра. Начало правки ([PadEditSet]) видит изменение базы, ADD KEY переносит его в форму узла и
 * возвращает базу (и дорожки) к началу - ни одного ромба на дорожке слоя.
 */
object PadHold {
    fun bind(ox: Float, oy: Float, track: AnimationTrack?, frame: Int, fx: Boolean): LayerTransform {
        val k = if (fx) track?.evaluate(frame) else null
        val x = ox - (k?.dx ?: 0f); val y = oy - (k?.dy ?: 0f)
        return LayerTransform(dx = if (x.isFinite()) x else 0f, dy = if (y.isFinite()) y else 0f)
    }
}
