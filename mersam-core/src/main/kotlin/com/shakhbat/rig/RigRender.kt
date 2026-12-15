package com.shakhbat.rig

import com.mersam.art.Cmd
import com.mersam.art.Ink
import com.mersam.art.P
import com.mersam.art.Picture

/** كاميرا المشهد: تحويل من العالم (Y للأعلى) إلى بكسل الشاشة (Y للأسفل) مع تحريك وتكبير. */
data class Camera(val width: Int, val height: Int, val cx: Float = 0f, val cy: Float = 0f, val zoom: Float = 1f, val originX: Float = width / 2f, val originY: Float = height * 0.85f) {
    fun sx(x: Float) = originX + (x - cx) * zoom
    fun sy(y: Float) = originY - (y - cy) * zoom
}

/** ما يُرسم لخانة واحدة: شكل متجهي جاهز، أو مثلثات بصورة من الأطلس (يرسمها المنصة نفسها). */
sealed interface DrawItem {
    val slot: String
    data class Vec(override val slot: String, val ink: Ink) : DrawItem
    /** بداية قناع قص بمضلع [xy] (شاشة) ينتهي عند [ClipEnd]. */
    data class ClipStart(override val slot: String, val xy: FloatArray) : DrawItem { override fun equals(other: Any?) = this === other; override fun hashCode() = System.identityHashCode(this) }
    data class ClipEnd(override val slot: String) : DrawItem
    /** [xy] إحداثيات الشاشة لكل رأس، [uv] إحداثيات الصورة 0..1، [tri] المثلثات. */
    data class Tex(override val slot: String, val image: String, val xy: FloatArray, val uv: FloatArray, val tri: IntArray, val color: Int, val blend: Blend) : DrawItem {
        override fun equals(other: Any?) = this === other
        override fun hashCode() = System.identityHashCode(this)
    }
}

object RigRender {
    /** يحوّل الهيكل (بعد [Skeleton.updateWorld]) إلى عناصر رسم بترتيب الرسم. لا يُسطّح شيئاً: كل خانة عنصر مستقل. */
    fun items(sk: Skeleton, cam: Camera, hidden: Set<String> = emptySet()): List<DrawItem> {
        val out = ArrayList<DrawItem>()
        var clipEnd: String? = null
        fun endClipAfter(slot: Slot) { if (clipEnd != null && slot.data.name == clipEnd) { out += DrawItem.ClipEnd(slot.data.name); clipEnd = null } }
        for (slot in sk.drawOrder) {
            if (slot.data.name in hidden) { endClipAfter(slot); continue }
            val a = sk.attachment(slot) ?: run { endClipAfter(slot); null } ?: continue
            val alpha = (slot.color ushr 24) and 255
            if (alpha == 0 && a !is Attachment.Clipping) { endClipAfter(slot); continue }
            when (a) {
                is Attachment.Vector -> {
                    val local = FloatArray(a.cmds.sumOf { RigJson.pointCount(it) } * 2)
                    var i = 0
                    for (c in a.cmds) when (c) {
                        is PathCmd.M -> { local[i++] = c.x; local[i++] = c.y }
                        is PathCmd.L -> { local[i++] = c.x; local[i++] = c.y }
                        is PathCmd.C -> { local[i++] = c.x1; local[i++] = c.y1; local[i++] = c.x2; local[i++] = c.y2; local[i++] = c.x; local[i++] = c.y }
                        PathCmd.Z -> {}
                    }
                    val w = sk.worldPoints(slot, local, a.weights)
                    var j = 0
                    fun nxt(): P { val p = P(cam.sx(w[j]), cam.sy(w[j + 1])); j += 2; return p }
                    val cmds = a.cmds.map { c ->
                        when (c) {
                            is PathCmd.M -> Cmd.Move(nxt()); is PathCmd.L -> Cmd.Line(nxt())
                            is PathCmd.C -> Cmd.Cubic(nxt(), nxt(), nxt()); PathCmd.Z -> Cmd.Close
                        }
                    }
                    val scale = kotlin.math.sqrt(kotlin.math.abs(slot.bone.world.det)).coerceIn(0.2f, 5f)
                    out += DrawItem.Vec(slot.data.name, Ink(cmds, a.fill?.let { tint(it, slot.color) }, a.stroke?.let { tint(it, slot.color) }, a.width * cam.zoom * scale, slot.data.name))
                }
                is Attachment.Region -> {
                    val m = slot.bone.world * Mat.local(a.x, a.y, a.rotation, a.scaleX, a.scaleY)
                    val hw = a.width / 2; val hh = a.height / 2
                    val corners = floatArrayOf(-hw, hh, hw, hh, hw, -hh, -hw, -hh)
                    val xy = FloatArray(8) { k -> if (k % 2 == 0) cam.sx(m.x(corners[k], corners[k + 1])) else cam.sy(m.y(corners[k - 1], corners[k])) }
                    out += DrawItem.Tex(slot.data.name, a.path ?: a.name, xy, floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f), intArrayOf(0, 1, 2, 0, 2, 3), tint(a.color, slot.color), slot.data.blend)
                }
                is Attachment.Mesh -> {
                    val w = sk.worldPoints(slot, a.vertices ?: FloatArray(a.vertexCount * 2), a.weights)
                    val xy = FloatArray(w.size) { k -> if (k % 2 == 0) cam.sx(w[k]) else cam.sy(w[k]) }
                    out += DrawItem.Tex(slot.data.name, a.path ?: a.name, xy, a.uvs, a.triangles, tint(a.color, slot.color), slot.data.blend)
                }
                is Attachment.Clipping -> {
                    if (clipEnd != null) out += DrawItem.ClipEnd(slot.data.name)
                    val w = sk.worldPoints(slot, a.vertices ?: FloatArray(a.weights!!.size * 2), a.weights)
                    out += DrawItem.ClipStart(slot.data.name, FloatArray(w.size) { k -> if (k % 2 == 0) cam.sx(w[k]) else cam.sy(w[k]) })
                    clipEnd = a.end
                }
                is Attachment.Point -> {}
            }
            endClipAfter(slot)
        }
        if (clipEnd != null) out += DrawItem.ClipEnd("")
        return out
    }

    /** صورة متجهية كاملة (الأشكال المتجهية فقط) لعرضها أو تصديرها. */
    fun picture(sk: Skeleton, cam: Camera, background: Int? = 0xFFFFFFFF.toInt(), extra: List<Ink> = emptyList()): Picture =
        Picture(cam.width, cam.height, background, extra + items(sk, cam).filterIsInstance<DrawItem.Vec>().map { it.ink })

    fun tint(c: Int, slot: Int): Int {
        if (slot == -1) return c
        fun ch(s: Int) = ((((c ushr s) and 255) * ((slot ushr s) and 255)) / 255) shl s
        return ch(24) or ch(16) or ch(8) or ch(0)
    }
}
