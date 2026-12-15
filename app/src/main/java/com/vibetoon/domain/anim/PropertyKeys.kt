package com.vibetoon.domain.anim

import com.vibetoon.domain.render.LayerTransform

/**
 * 0.7.5: раздельные ключи и кривые свойств трансформации (как в Alight Motion: Move / Rotate / Scale / Opacity - свои
 * ромбы и свои графики). Работает поверх прежней дорожки слоя/кости: у ключа есть маска свойств ([Keyframe.mask]) и
 * свои кривые свойств ([Keyframe.channelCurves]). Старые проекты (все ключи полные) не меняются; ключи эффектов,
 * деформеров, пинов и путей - уже отдельные дорожки по параметрам и сюда не относятся.
 * Всё - чистые функции над неизменяемой [Animation]: Undo / Redo восстанавливает снимок целиком.
 */
object PropertyKeys {
    /** Настройка «Раздельные ключи свойств» (vt_app; попадает в ручную резервную копию настроек). */
    const val PREF = "split_property_keys"

    /** Дорожка трансформации слоя или кости (у неё есть свойства X, Y, масштаб, поворот, прозрачность). */
    fun isTransformTrack(id: Int): Boolean = id in 0 until WarpMath.ID_BASE

    /** Свойства, у которых на дорожке есть хоть один ключ. */
    fun keyedChannels(track: AnimationTrack?): Int {
        var m = 0
        if (track != null) for (k in track.keys) m = m or k.mask
        return m
    }

    /** Свойства ключа на кадре (0 - ключа нет). */
    fun channelsAt(anim: Animation, id: Int, frame: Int): Int = anim.tracks[id]?.keyAt(frame)?.mask ?: 0

    /**
     * Значение свойств [channels] без ключей - постоянное: записывается во все ключи дорожки (как правка неанимированного
     * свойства в AM). Свойства, у которых уже есть ключи, не трогаются.
     */
    fun setStatic(anim: Animation, id: Int, channels: Int, value: LayerTransform): Animation {
        val track = anim.tracks[id] ?: return anim
        val free = channels and keyedChannels(track).inv() and Channels.ALL
        if (free == 0 || track.isEmpty()) return anim
        val keys = track.keys.map { k ->
            val v = Channels.merge(k.toTransform(), value, free)
            k.copy(dx = v.dx, dy = v.dy, scaleX = v.scaleX, scaleY = v.scaleY, rotation = v.rotation, opacity = v.opacity)
        }
        return anim.copy(tracks = anim.tracks + (id to AnimationTrack(id, keys)))
    }

    /**
     * Правка трансформации в режиме раздельных ключей: ключ получают только изменённые свойства.
     *  - у свойства уже есть ключи - ключ на кадре (автоключ или нет, как у анимированного свойства в AM);
     *  - ключей свойства нет: с автоключом - ключ на кадре (и исходное значение на кадре 0, если кадр > 0), без
     *    автоключа - новое постоянное значение ([setStatic]);
     *  - у слоя нет дорожки и автоключ выключен - null (правка идёт в ручную трансформацию, как раньше).
     * Второе значение - поставлен ли ключ на кадре [frame] (для снимка параметров эффектов).
     */
    fun edit(anim: Animation, id: Int, frame: Int, before: LayerTransform, value: LayerTransform, auto: Boolean): Pair<Animation, Boolean>? {
        val ch = Channels.changed(before, value)
        if (ch == 0) return null
        val track = anim.tracks[id]
        if (track == null || track.isEmpty()) {
            if (!auto) return null
            var a = anim
            if (frame > 0) a = a.withKey(id, 0, before, ch)
            return a.withKey(id, frame, value, ch) to true
        }
        val keyed = keyedChannels(track)
        val animated = ch and keyed
        val fresh = ch and keyed.inv()
        var a = anim
        var keyedNow = false
        if (fresh != 0) {
            if (auto) {
                if (frame > 0) a = a.withKey(id, 0, before, fresh)
                a = a.withKey(id, frame, value, fresh); keyedNow = true
            } else a = setStatic(a, id, fresh, value)
        }
        if (animated != 0) { a = a.withKey(id, frame, value, animated); keyedNow = true }
        return a to keyedNow
    }

    /** Добавляет свойства [channels] в ключ на кадре с текущими значениями (картинка не прыгает); ключа нет - создаёт. */
    fun addChannels(anim: Animation, id: Int, frame: Int, channels: Int): Animation {
        val track = anim.tracks[id] ?: return anim
        val cur = track.evaluate(frame) ?: return anim
        return anim.withKey(id, frame, cur, channels)
    }

    /**
     * Убирает свойства [channels] из ключа на кадре. Свойство, у которого не осталось ключей, становится постоянным со
     * значением на этом кадре (не прыгает). Ключ без свойств удаляется; последний ключ дорожки не удаляется (null).
     */
    fun removeChannels(anim: Animation, id: Int, frame: Int, channels: Int): Animation? {
        val track = anim.tracks[id] ?: return null
        val key = track.keyAt(frame) ?: return null
        val left = key.mask and channels.inv() and Channels.ALL
        if (left == key.mask) return anim
        if (left == 0 && track.keys.size == 1) return null
        val shown = track.evaluate(frame) ?: return null
        val keys = if (left == 0) track.keys.filter { it.frame != frame } else track.keys.map { if (it.frame == frame) it.copy(mask = left) else it }
        var a = anim.copy(tracks = anim.tracks + (id to AnimationTrack(id, keys)))
        val gone = channels and keyedChannels(a.tracks[id]).inv() and Channels.ALL
        if (gone != 0) a = setStatic(a, id, gone, shown)
        return a
    }

    /** Своя кривая свойств [group] (маска) ключу на кадре; null - свойства снова идут по общей кривой ключа. */
    fun withChannelCurve(anim: Animation, id: Int, frame: Int, group: Int, data: List<Float>?): Animation {
        val track = anim.tracks[id] ?: return anim
        val key = track.keyAt(frame) ?: return anim
        val map = LinkedHashMap(key.channelCurves.orEmpty())
        for (ch in 0 until Channels.COUNT) if (group and Channels.bit(ch) != 0) { if (data == null) map.remove(ch) else map[ch] = data }
        val next = key.copy(channelCurves = map.takeIf { it.isNotEmpty() })
        return anim.copy(tracks = anim.tracks + (id to track.upsert(next)))
    }

    /** Кривая свойств [group] у ключа: своя кривая первого свойства группы или общая кривая ключа. */
    fun curveOf(key: Keyframe, group: Int): Curve {
        if (group != Channels.ALL) for (ch in 0 until Channels.COUNT) if (group and Channels.bit(ch) != 0) {
            key.channelCurves?.get(ch)?.let { list -> Curve.parse(list)?.let { return it } }
            break
        }
        return key.curve?.let { Curve.parse(it) } ?: Curve.of(key.easing)
    }

    /** Есть ли у свойств [group] ключа своя кривая. */
    fun hasOwnCurve(key: Keyframe?, group: Int): Boolean =
        key?.channelCurves?.keys?.any { group != Channels.ALL && group and Channels.bit(it) != 0 } == true

    /** Группы свойств ([Channels.GROUPS]) со своими кривыми у ключа - для подписи «Свои кривые: …». */
    fun ownCurveGroups(key: Keyframe?): List<Int> = Channels.GROUPS.map { it.first }.filter { hasOwnCurve(key, it) }

    /** Сбрасывает все свои кривые свойств ключа (свойства идут по общей кривой). */
    fun clearChannelCurves(anim: Animation, id: Int, frame: Int): Animation {
        val track = anim.tracks[id] ?: return anim
        val key = track.keyAt(frame) ?: return anim
        if (key.channelCurves == null) return anim
        return anim.copy(tracks = anim.tracks + (id to track.upsert(key.copy(channelCurves = null))))
    }

    /** Ключи дорожки, где есть свойства группы [group] - кадры (для подписи «Ключи поворота: 3»). */
    fun framesOf(track: AnimationTrack?, group: Int): List<Int> =
        track?.keys?.filter { it.mask and group != 0 }?.map { it.frame }.orEmpty()
}
