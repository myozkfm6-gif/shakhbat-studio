package com.vibetoon.domain.anim

import com.vibetoon.domain.project.Clip
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.TimeKey
import com.vibetoon.domain.project.VolKey
import kotlin.math.roundToInt

/**
 * 0.6.9: скорость клипа без потерь.
 *
 * До 0.6.9 каждая смена скорости пересчитывала ключи, рисунки и длину плашки ОТ ТЕКУЩЕГО состояния: округление до
 * кадра, раздвигание совпавших ключей и упор в конец проекта накапливались. После нескольких смен (кнопки − / +,
 * пресеты, ползунок) возврат на 1x давал не исходную анимацию, а укороченную плашку («плашка 6 → 3 кадров») с
 * «отрезанным» хвостом. Теперь у слоя запоминается исходное время на 1x ([Origin.base]) - любая скорость считается
 * из него (одно округление), а 1x возвращает его в точности. Происхождение действительно, пока время слоя совпадает
 * с одним из полученных из него состояний ([Origin.matches]): правка ключей, сдвиг плашки или новый эффект на
 * другой скорости - и база снимается заново с текущего состояния. Undo/Redo возвращают одно из полученных
 * состояний, поэтому база остаётся действительной и после них.
 *
 * Скорости эффектов («Скорость» у «Движения по пути», Spin, частота Swing) - величины «в секунду»: при 2x они вдвое
 * больше, иначе ключи «Положения» ускорялись бы, а движение по пути - нет (рассинхрон). Применённый множитель
 * хранится в [Clip.rateSpeed].
 */
object ClipRetime {
    /** Время слоя и его потомков, которое меняет скорость клипа. Сравнивается целиком (data-классы). */
    data class Timing(
        val clip: Clip,
        val tracks: Map<Int, List<Keyframe>> = emptyMap(),
        val clips: Map<Int, Clip> = emptyMap(),
        val cells: Map<Int, List<FrameCell>> = emptyMap(),
        val timeKeys: Map<Int, List<TimeKey>> = emptyMap(),
        val volKeys: Map<Int, List<VolKey>> = emptyMap(),
        val fx: Map<Int, List<Effect>> = emptyMap()
    )

    /** Сколько полученных состояний помнит происхождение (Undo по шагам скорости). 0.7.0: 24 -> 64. */
    const val PRODUCED_LIMIT = 64

    /**
     * Исходное время слоя на 1x и состояния, полученные из него сменой скорости.
     * 0.7.0: [frames0] - длина проекта, когда снималась база; [lastDur] - длина, которую поставила последняя смена
     * скорости. Пока длину проекта не меняли вручную, 1x (и любая скорость) считает её от [frames0]: замедление
     * продлевало проект, а возврат на 1x оставлял лишние пустые кадры - Play шёл с паузой в конце, «не как было».
     */
    class Origin(val base: Timing, val frames0: Int = 0) {
        var lastDur: Int = frames0
        private val produced = ArrayList<Timing>(4).apply { add(base) }

        fun matches(t: Timing): Boolean = produced.any { it == t }

        fun remember(t: Timing) {
            if (produced.any { it == t }) return
            produced += t
            if (produced.size > PRODUCED_LIMIT) produced.removeAt(1)   // база (0) остаётся всегда
        }

        val size: Int get() = produced.size
    }

    /** Параметры-скорости эффекта (величины «в секунду»): Spin p0, частота Swing p0, «Скорость» пути p4. */
    fun rateParams(type: Int): IntArray = when (type) {
        EffectMath.SPIN, EffectMath.SWING -> intArrayOf(0)
        EffectMath.MOVE_PATH -> intArrayOf(4)
        else -> NONE
    }

    private val NONE = IntArray(0)

    /** Id дорожек ключей параметров-скоростей эффектов [fx] (слой -> цепочка). */
    fun rateTracks(fx: Map<Int, List<Effect>>): Set<Int> {
        if (fx.isEmpty()) return emptySet()
        val out = HashSet<Int>()
        for (layer in fx.keys.toList()) {
            val list = fx.getValue(layer)
            if (layer !in 0..EffectTracks.MAX_LAYER) continue
            for (e in list) if (e.slot in 0 until EffectTracks.SLOTS) for (p in rateParams(e.type)) out += EffectTracks.id(layer, e.slot, p)
        }
        return out
    }

    /**
     * Время [base] после растяжения от [anchor]: кадры ключей, рисунков, ключей времени и громкости - множитель
     * [keyFactor] (0.5x: 2, 2x: 0.5), параметры-скорости эффектов и их ключи - [rateFactor]; плашки потомков тянутся,
     * у видео и звука внутри меняется нативная скорость ([native]). Своя плашка - [ownClip]. Всё в [0, [last]].
     * [keyFactor] = 1 и [rateFactor] = 1 - то же время без единого округления.
     */
    fun retime(base: Timing, anchor: Int, keyFactor: Float, rateFactor: Float, last: Int, dur: Int, native: Set<Int>, ownClip: Clip, fps: Int = 24): Timing {
        val kf = if (keyFactor.isFinite() && keyFactor > 0f) keyFactor else 1f
        val rf = if (rateFactor.isFinite() && rateFactor > 0f) rateFactor else 1f
        if (kf == 1f && rf == 1f) return base.copy(clip = ownClip)
        val rates = if (rf == 1f) emptySet() else rateTracks(base.fx)
        fun rt(f: Int) = ClipSpeed.retime(f, anchor, kf).coerceIn(0, last.coerceAtLeast(0))
        val tracks = HashMap<Int, List<Keyframe>>(base.tracks.size * 2)
        for ((tid, keys) in base.tracks) {
            if (keys.isEmpty()) { tracks[tid] = keys; continue }
            val nf = if (kf == 1f) null else ClipSpeed.retimeAll(keys.map { it.frame }, anchor, kf, last)
            val rate = tid in rates
            tracks[tid] = keys.mapIndexed { i, k ->
                val f = nf?.get(i) ?: k.frame
                if (rate) k.copy(frame = f, dx = k.dx * rf) else if (f != k.frame) k.copy(frame = f) else k
            }
        }
        val clips = HashMap<Int, Clip>(base.clips.size * 2)
        for ((node, c) in base.clips) {
            if (kf == 1f) { clips[node] = c; continue }
            val s0 = rt(c.start); val e0 = maxOf(s0 + 1, rt(c.end)).coerceAtMost(dur)
            val nat = node in native
            clips[node] = c.copy(start = s0.coerceAtMost(dur - 1), end = e0,
                speed = if (nat) ClipSpeed.clamp(c.speed / kf) else c.speed,
                keySpeed = if (nat) c.keySpeed else ClipSpeed.clamp(c.keySpeed / kf),
                rateSpeed = if (nat) c.rateSpeed else c.rateSpeed * rf)
        }
        val cells = HashMap<Int, List<FrameCell>>(base.cells.size * 2)
        for ((mid, list) in base.cells) {
            if (kf == 1f || list.isEmpty()) { cells[mid] = list; continue }
            val sorted = list.sortedBy { it.start }
            val starts = ClipSpeed.retimeAll(sorted.map { it.start }, anchor, kf, last)
            cells[mid] = sorted.mapIndexed { k, c -> c.copy(start = starts[k], hold = if (c.hold > 0) (c.hold * kf).roundToInt().coerceAtLeast(1) else 0) }
        }
        val timeKeys = HashMap<Int, List<TimeKey>>(base.timeKeys.size * 2)
        for ((mid, list) in base.timeKeys) {
            if (kf == 1f || list.isEmpty()) { timeKeys[mid] = list; continue }
            val sorted = list.sortedBy { it.frame }
            val fr = ClipSpeed.retimeAll(sorted.map { it.frame }, anchor, kf, last)
            timeKeys[mid] = sorted.mapIndexed { k, t -> t.copy(frame = fr[k]) }
        }
        val volKeys = HashMap<Int, List<VolKey>>(base.volKeys.size * 2)
        for ((mid, list) in base.volKeys) {
            if (kf == 1f || list.isEmpty()) { volKeys[mid] = list; continue }
            // раньше distinctBy по кадру терял ключи громкости при ускорении - теперь раздвигаются, как ключи анимации
            val sorted = list.sortedBy { it.frame }
            val fr = ClipSpeed.retimeAll(sorted.map { it.frame }, anchor, kf, last)
            volKeys[mid] = sorted.mapIndexed { k, v -> v.copy(frame = fr[k]) }
        }
        val fx = HashMap<Int, List<Effect>>(base.fx.size * 2)
        for ((node, list) in base.fx) fx[node] = if (rf == 1f) list else list.map { e ->
            val ps = rateParams(e.type)
            if (ps.isEmpty()) e else e.copy(p = e.p.mapIndexed { i, v -> if (i in ps) v * rf else v })
        }
        if (rf != 1f) keepPathPlace(base, tracks, fx, anchor, fps)
        return Timing(ownClip, tracks, clips, cells, timeKeys, volKeys, fx)
    }

    /**
     * «Положение» «Движения по пути» = ключевое значение + интеграл «Скорости» с кадра 0. Скорость на 2x вдвое больше
     * и ДО начала плашки - без поправки слой на первом кадре плашки стоял бы в другой точке пути. Здесь разница
     * интегралов на кадре начала плашки [anchor] вычитается из «Положения» (значения и его ключей) - слой начинает
     * с той же точки, дальше идёт в новом темпе.
     */
    private fun keepPathPlace(base: Timing, tracks: HashMap<Int, List<Keyframe>>, fx: HashMap<Int, List<Effect>>, anchor: Int, fps: Int) {
        if (anchor <= 0) return
        for (layer in fx.keys.toList()) {
            val list = fx.getValue(layer)
            if (layer !in 0..EffectTracks.MAX_LAYER) continue
            val old = base.fx[layer] ?: continue
            for ((i, e) in list.withIndex()) {
                if (e.type != EffectMath.MOVE_PATH || e.slot !in 0 until EffectTracks.SLOTS) continue
                val e0 = old.getOrNull(i)?.takeIf { it.type == EffectMath.MOVE_PATH && it.slot == e.slot } ?: continue
                val rid = EffectTracks.id(layer, e.slot, 4)
                fun anim(t: List<Keyframe>?) = if (t == null) Animation() else Animation(tracks = mapOf(rid to AnimationTrack(rid, t)))
                val before = EffectTracks.movePercent(layer, e0, e0, anim(base.tracks[rid]), anchor, fps)
                val after = EffectTracks.movePercent(layer, e, e0, anim(tracks[rid]), anchor, fps)
                val delta = after - before
                if (!delta.isFinite() || delta == 0f) continue
                val pos = e.p.toMutableList()
                if (pos.size > 3) pos[3] = pos[3] - delta
                fx[layer] = fx.getValue(layer).toMutableList().also { l -> l[i] = e.copy(p = pos) }
                val pid = EffectTracks.id(layer, e.slot, 3)
                tracks[pid]?.let { keys -> tracks[pid] = keys.map { k -> k.copy(dx = k.dx - delta) } }
            }
        }
    }

    /**
     * 0.7.0: длина проекта для плашки [start, start + [length]) при смене скорости: от исходной длины [Origin.frames0],
     * если текущую [current] поставила прошлая смена скорости (её не меняли вручную), иначе от текущей. Не короче
     * [keep] (кадры, нужные остальным слоям) и не длиннее [max]. Пара (длина, плашка влезла целиком).
     */
    fun projectFrames(origin: Origin, current: Int, start: Int, length: Int, keep: Int, max: Int): Pair<Int, Boolean> {
        val from = if (origin.frames0 > 0 && current == origin.lastDur) maxOf(origin.frames0, keep.coerceAtMost(current)) else current
        return ClipSpeed.durationFor(start, length, from.coerceAtLeast(1), max)
    }

    /** Длина плашки на скорости [target] из длины [base] на 1x (одно округление, не короче 1). */
    fun lengthAt(base: Int, target: Float): Int =
        if (target == 1f) base.coerceAtLeast(1) else (base / ClipSpeed.clamp(target)).roundToInt().coerceAtLeast(1)
}
