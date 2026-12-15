package com.shakhbat.scene

import com.mersam.art.Cmd
import com.mersam.art.Ink
import com.mersam.art.P
import kotlin.math.cos
import kotlin.math.sin

/** رسم الأغراض بنفس أسلوب الشخصيات (خط أسود وألوان مسطحة وظل واحد)، وحساب موضعها بالزمن. */
object Items {
    const val L = Sets.LINE
    val KINDS_AR = linkedMapOf(
        "ball" to "كرة", "banana" to "قشرة موز", "box" to "صندوق", "balloon" to "بالون", "bucket" to "سطل ماي", "pie" to "كيكة كريمة", "ladder" to "درج",
        "cake" to "كعكة", "rock" to "صخرة", "gift" to "هدية", "burst" to "نجمة ضربة", "dust" to "غبار", "hole" to "حفرة", "apple" to "تفاحة", "kite" to "طيارة ورق",
        "bubble" to "فقاعة", "plank" to "لوح خشب", "spring" to "زنبرك", "stars" to "نجوم دوخة", "drop" to "قطرة", "note" to "نوتة", "zzz" to "نوم", "sweat" to "عرق",
        "bulb" to "فكرة", "heart" to "قلب", "puddle" to "بركة ماي", "sock" to "جوراب", "fish" to "سمكة", "cloud_puff" to "غيمة صغيرة", "paint" to "سطل صبغ", "umbrella" to "شمسية", "chair" to "كرسي",
    )

    data class State(val x: Float, val y: Float, val rot: Float, val scale: Float, val visible: Boolean)

    fun stateAt(it: SItem, t: Float): State? {
        val ks = it.keys.sortedBy { it.at }
        if (ks.isEmpty() || t < ks.first().at) return null
        val i = ks.indexOfLast { it.at <= t }
        val a = ks[i]
        if (!a.visible) return null
        val b = ks.getOrNull(i + 1) ?: return State(a.x, a.y, a.rot, a.scale, true)
        val span = (b.at - a.at).coerceAtLeast(1e-3f)
        var k = ((t - a.at) / span).coerceIn(0f, 1f)
        k = when (b.ease) { "linear" -> k; "fall" -> k * k; "rise" -> 1 - (1 - k) * (1 - k); "jump" -> k; else -> k * k * (3 - 2 * k) }
        // "jump": قوس قفزة بين المفتاحين
        val arc = if (b.ease == "jump") 4f * k * (1 - k) * maxOf(60f, kotlin.math.abs(b.x - a.x) * 0.35f) else 0f
        return State(a.x + (b.x - a.x) * k, a.y + (b.y - a.y) * k + arc, a.rot + (b.rot - a.rot) * k, a.scale + (b.scale - a.scale) * k, true)
    }

    private fun rot(cmds: List<Cmd>, cx: Float, cy: Float, deg: Float, s: Float): List<Cmd> {
        if (deg == 0f && s == 1f) return cmds
        val r = Math.toRadians(deg.toDouble()); val c = cos(r).toFloat(); val sn = sin(r).toFloat()
        fun m(p: P) = P(cx + ((p.x - cx) * c - (p.y - cy) * sn) * s, cy + ((p.x - cx) * sn + (p.y - cy) * c) * s)
        return cmds.map { when (it) { is Cmd.Move -> Cmd.Move(m(it.p)); is Cmd.Line -> Cmd.Line(m(it.p)); is Cmd.Cubic -> Cmd.Cubic(m(it.c1), m(it.c2), m(it.p)); else -> it } }
    }

    /** يرسم الغرض بمركز (cx, cy) على الشاشة، وقاعدته على cy للأغراض الأرضية. */
    fun draw(kind: String, cx: Float, cy: Float, size: Float, color: Int, deg: Float, scale: Float, t: Float): List<Ink> {
        val s = size; val out = ArrayList<Ink>()
        fun add(c: List<Cmd>, fill: Int?, stroke: Int? = L, w: Float = 3.5f, part: String = kind) { out += Ink(rot(c, cx, cy, deg, scale), fill, stroke, w, part) }
        when (kind) {
            "ball" -> { add(Sets.circle(cx, cy - s / 2, s / 2), color); add(listOf(Cmd.Move(P(cx - s / 2, cy - s / 2)), Cmd.Cubic(P(cx - s / 4, cy - s * 0.7f), P(cx + s / 4, cy - s * 0.3f), P(cx + s / 2, cy - s / 2))), null, 0xFFFFFFFF.toInt(), 4f); add(Sets.circle(cx - s * 0.18f, cy - s * 0.72f, s * 0.08f), 0xCCFFFFFF.toInt(), null) }
            "banana" -> { add(listOf(Cmd.Move(P(cx - s / 2, cy - s * 0.05f)), Cmd.Cubic(P(cx - s * 0.3f, cy - s * 0.45f), P(cx + s * 0.3f, cy - s * 0.45f), P(cx + s / 2, cy - s * 0.05f)), Cmd.Cubic(P(cx + s * 0.25f, cy - s * 0.22f), P(cx - s * 0.25f, cy - s * 0.22f), P(cx - s / 2, cy - s * 0.05f)), Cmd.Close), 0xFFFFD43B.toInt())
                add(listOf(Cmd.Move(P(cx - s * 0.1f, cy - s * 0.2f)), Cmd.Line(P(cx - s * 0.35f, cy)), Cmd.Line(P(cx - s * 0.05f, cy - s * 0.08f)), Cmd.Close), 0xFFFFE27A.toInt()); add(listOf(Cmd.Move(P(cx + s * 0.1f, cy - s * 0.2f)), Cmd.Line(P(cx + s * 0.38f, cy)), Cmd.Line(P(cx + s * 0.05f, cy - s * 0.08f)), Cmd.Close), 0xFFFFE27A.toInt()) }
            "box" -> { add(Sets.rect(cx - s / 2, cy - s, s, s), 0xFFC9A273.toInt()); add(Sets.rect(cx + s * 0.2f, cy - s, s * 0.3f, s), Sets.shade(0xFFC9A273.toInt(), 0.85f), null); add(Sets.line(cx - s / 2, cy - s * 0.75f, cx + s / 2, cy - s * 0.75f) + Sets.line(cx, cy - s, cx, cy - s * 0.75f), null, 0xFF8C6E52.toInt(), 3f) }
            "balloon" -> { val sway = sin(t * 2.2f) * s * 0.15f; add(listOf(Cmd.Move(P(cx, cy)), Cmd.Cubic(P(cx + sway, cy - s), P(cx - sway, cy - s * 1.6f), P(cx, cy - s * 2.1f))), null, L, 2f); add(Sets.circle(cx, cy - s * 2.7f, s * 0.48f, s * 0.6f), color); add(Sets.poly(cx - 5f to cy - s * 2.08f, cx + 5f to cy - s * 2.08f, cx to cy - s * 2.16f), color, L, 2f); add(Sets.circle(cx - s * 0.16f, cy - s * 2.95f, s * 0.1f, s * 0.16f), 0xAAFFFFFF.toInt(), null) }
            "bucket" -> { add(Sets.poly(cx - s * 0.45f to cy - s, cx + s * 0.45f to cy - s, cx + s * 0.35f to cy, cx - s * 0.35f to cy), color); add(Sets.circle(cx, cy - s, s * 0.45f, s * 0.12f), 0xFF5CB8E6.toInt()); add(listOf(Cmd.Move(P(cx - s * 0.45f, cy - s)), Cmd.Cubic(P(cx - s * 0.4f, cy - s * 1.6f), P(cx + s * 0.4f, cy - s * 1.6f), P(cx + s * 0.45f, cy - s))), null, L, 3f) }
            "paint" -> { add(Sets.poly(cx - s * 0.45f to cy - s, cx + s * 0.45f to cy - s, cx + s * 0.35f to cy, cx - s * 0.35f to cy), 0xFFDDDDDD.toInt()); add(Sets.circle(cx, cy - s, s * 0.45f, s * 0.12f), color); add(listOf(Cmd.Move(P(cx - s * 0.2f, cy - s)), Cmd.Cubic(P(cx - s * 0.25f, cy - s * 0.6f), P(cx - s * 0.05f, cy - s * 0.6f), P(cx - s * 0.08f, cy - s))), color, null) }
            "pie" -> { add(Sets.roundRect(cx - s / 2, cy - s * 0.3f, s, s * 0.3f, 6f), 0xFFD9963F.toInt()); add(Sets.puff(cx, cy - s * 0.38f, s * 0.46f, s * 0.16f, 9, Sets.Rng(4)), 0xFFFFFBF0.toInt()); add(Sets.circle(cx, cy - s * 0.55f, s * 0.08f), 0xFFE8473C.toInt()) }
            "cake" -> { add(Sets.roundRect(cx - s / 2, cy - s * 0.6f, s, s * 0.6f, 8f), 0xFFF59AB8.toInt()); add(Sets.roundRect(cx - s / 2, cy - s * 0.66f, s, s * 0.16f, 8f), 0xFFFFFBF0.toInt()); add(Sets.rect(cx - 3f, cy - s * 0.95f, 6f, s * 0.3f), 0xFF5CB8E6.toInt()); add(Sets.circle(cx, cy - s - 2f + sin(t * 20f) * 2f, 5f, 8f), 0xFFFFC928.toInt(), null) }
            "ladder" -> { add(Sets.rect(cx - s * 0.3f, cy - s * 3f, 8f, s * 3f), 0xFFB86F45.toInt()); add(Sets.rect(cx + s * 0.3f - 8f, cy - s * 3f, 8f, s * 3f), 0xFFB86F45.toInt()); var y = cy - 20f; while (y > cy - s * 3f) { add(Sets.rect(cx - s * 0.3f, y, s * 0.6f, 7f), 0xFFC98B55.toInt(), L, 2.5f); y -= s * 0.45f } }
            "plank" -> { add(Sets.roundRect(cx - s * 1.5f, cy - s * 0.18f, s * 3f, s * 0.18f, 4f), 0xFFC98B55.toInt()); add(Sets.line(cx - s, cy - s * 0.1f, cx - s * 0.6f, cy - s * 0.1f) + Sets.line(cx + s * 0.3f, cy - s * 0.12f, cx + s * 0.9f, cy - s * 0.12f), null, 0xFF8C5A3C.toInt(), 2f) }
            "rock" -> { add(Sets.puff(cx, cy - s * 0.35f, s * 0.5f, s * 0.35f, 6, Sets.Rng(3)), 0xFF9A9AA4.toInt()); add(Sets.circle(cx + s * 0.18f, cy - s * 0.25f, s * 0.16f, s * 0.1f), 0xFF7E7E88.toInt(), null) }
            "gift" -> { add(Sets.rect(cx - s / 2, cy - s, s, s), color); add(Sets.rect(cx - s * 0.08f, cy - s, s * 0.16f, s), 0xFFFFC928.toInt(), null); add(Sets.circle(cx - s * 0.18f, cy - s * 1.08f, s * 0.18f, s * 0.1f) + Sets.circle(cx + s * 0.18f, cy - s * 1.08f, s * 0.18f, s * 0.1f), 0xFFFFC928.toInt()) }
            "burst" -> { val pts = (0 until 16).map { i -> val a = i * Math.PI / 8; val r = if (i % 2 == 0) s else s * 0.45f; (cx + cos(a).toFloat() * r) to (cy - s + sin(a).toFloat() * r) }; add(Sets.poly(*pts.toTypedArray()), 0xFFFFE04D.toInt(), L, 3f) }
            "dust" -> { val r = Sets.Rng(8); for (k in 0 until 4) add(Sets.circle(cx - s + k * s * 0.6f, cy - s * 0.25f - r.r(0f, s * 0.2f), s * (0.28f + r.r(0f, 0.1f))), 0xCCE8E2D4.toInt(), 0x66000000, 2f) }
            "hole" -> { add(Sets.circle(cx, cy, s, s * 0.22f), 0xFF1B1B1F.toInt(), L, 3f); add(Sets.circle(cx, cy - s * 0.02f, s * 0.8f, s * 0.14f), 0xFF000000.toInt(), null) }
            "puddle" -> { add(Sets.circle(cx, cy, s, s * 0.2f), 0xCC7FC6EE.toInt(), 0x885A9FC9.toInt(), 2.5f); add(Sets.circle(cx - s * 0.3f, cy - s * 0.04f, s * 0.2f, s * 0.04f), 0xAAFFFFFF.toInt(), null) }
            "apple" -> { add(Sets.circle(cx, cy - s / 2, s / 2, s * 0.46f), 0xFFE94B3C.toInt()); add(Sets.line(cx, cy - s, cx + 3f, cy - s * 1.2f), null, 0xFF7A4E2D.toInt(), 3f); add(Sets.circle(cx + s * 0.18f, cy - s * 1.1f, s * 0.14f, s * 0.07f), 0xFF4CAF50.toInt(), L, 2f) }
            "kite" -> { add(Sets.poly(cx to cy - s * 1.4f, cx + s * 0.6f to cy - s * 0.6f, cx to cy, cx - s * 0.6f to cy - s * 0.6f), color); add(Sets.line(cx, cy - s * 1.4f, cx, cy) + Sets.line(cx - s * 0.6f, cy - s * 0.6f, cx + s * 0.6f, cy - s * 0.6f), null, L, 2f); add(listOf(Cmd.Move(P(cx, cy)), Cmd.Cubic(P(cx - 20f, cy + 30f), P(cx + 20f, cy + 50f), P(cx - 5f + sin(t * 3f) * 10f, cy + 80f))), null, L, 2f) }
            "bubble" -> { add(Sets.circle(cx, cy - s, s), 0x334FC3F7, 0xAA9ED8F0.toInt(), 2.5f); add(Sets.circle(cx - s * 0.35f, cy - s * 1.35f, s * 0.18f, s * 0.12f), 0xCCFFFFFF.toInt(), null) }
            "spring" -> { val n = 6; val pts = ArrayList<Cmd>(); pts += Cmd.Move(P(cx - s * 0.4f, cy)); for (k in 1..n) pts += Cmd.Line(P(if (k % 2 == 0) cx - s * 0.4f else cx + s * 0.4f, cy - k * s * 0.18f)); add(pts, null, 0xFF8C8C96.toInt(), 5f); add(Sets.roundRect(cx - s * 0.5f, cy - n * s * 0.18f - 8f, s, 10f, 4f), 0xFFE8504A.toInt()) }
            "stars" -> { for (k in 0 until 3) { val a = t * 5f + k * 2.1f; val sx = cx + cos(a) * s; val sy = cy - s * 0.2f + sin(a) * s * 0.3f; val pts = (0 until 10).map { i -> val b = i * Math.PI / 5 - Math.PI / 2; val r = if (i % 2 == 0) 9f else 4f; (sx + cos(b).toFloat() * r) to (sy + sin(b).toFloat() * r) }; add(Sets.poly(*pts.toTypedArray()), 0xFFFFE04D.toInt(), L, 2f) } }
            "drop", "sweat" -> add(listOf(Cmd.Move(P(cx, cy - s)), Cmd.Cubic(P(cx + s * 0.1f, cy - s * 0.6f), P(cx + s * 0.4f, cy - s * 0.35f), P(cx + s * 0.4f, cy - s * 0.2f)), Cmd.Cubic(P(cx + s * 0.4f, cy + s * 0.05f), P(cx - s * 0.4f, cy + s * 0.05f), P(cx - s * 0.4f, cy - s * 0.2f)), Cmd.Cubic(P(cx - s * 0.4f, cy - s * 0.35f), P(cx - s * 0.1f, cy - s * 0.6f), P(cx, cy - s)), Cmd.Close), 0xFF7FC6EE.toInt(), L, 2.5f)
            "note" -> { add(Sets.circle(cx, cy, s * 0.22f, s * 0.16f), L, null); add(Sets.rect(cx + s * 0.16f, cy - s * 0.8f, 4f, s * 0.8f), L, null); add(Sets.poly(cx + s * 0.16f to cy - s * 0.8f, cx + s * 0.5f to cy - s * 0.6f, cx + s * 0.2f to cy - s * 0.55f), L, null) }
            "zzz" -> { for (k in 0 until 3) { val z = s * (0.4f + k * 0.25f); val zx = cx + k * s * 0.5f; val zy = cy - k * s * 0.6f - (t * 20f % 20f); add(listOf(Cmd.Move(P(zx, zy - z)), Cmd.Line(P(zx + z, zy - z)), Cmd.Line(P(zx, zy)), Cmd.Line(P(zx + z, zy))), null, 0xFF3D6FD6.toInt(), 4f) } }
            "bulb" -> { add(Sets.circle(cx, cy - s * 0.7f, s * 0.45f), 0xFFFFE04D.toInt()); add(Sets.rect(cx - s * 0.18f, cy - s * 0.3f, s * 0.36f, s * 0.25f), 0xFF9A9AA4.toInt()); for (k in 0 until 5) { val a = -Math.PI * (0.1 + 0.2 * k); add(Sets.line(cx + cos(a).toFloat() * s * 0.6f, cy - s * 0.7f + sin(a).toFloat() * s * 0.6f, cx + cos(a).toFloat() * s * 0.85f, cy - s * 0.7f + sin(a).toFloat() * s * 0.85f), null, L, 3f) } }
            "heart" -> add(listOf(Cmd.Move(P(cx, cy)), Cmd.Cubic(P(cx - s, cy - s * 0.6f), P(cx - s * 0.5f, cy - s * 1.3f), P(cx, cy - s * 0.8f)), Cmd.Cubic(P(cx + s * 0.5f, cy - s * 1.3f), P(cx + s, cy - s * 0.6f), P(cx, cy)), Cmd.Close), 0xFFF0567A.toInt())
            "sock" -> add(Sets.poly(cx - s * 0.2f to cy - s, cx + s * 0.2f to cy - s, cx + s * 0.2f to cy - s * 0.3f, cx + s * 0.6f to cy - s * 0.2f, cx + s * 0.6f to cy, cx - s * 0.2f to cy), color)
            "fish" -> { add(listOf(Cmd.Move(P(cx - s * 0.5f, cy - s * 0.3f)), Cmd.Cubic(P(cx - s * 0.2f, cy - s * 0.65f), P(cx + s * 0.4f, cy - s * 0.5f), P(cx + s * 0.5f, cy - s * 0.3f)), Cmd.Cubic(P(cx + s * 0.4f, cy - s * 0.1f), P(cx - s * 0.2f, cy + s * 0.05f), P(cx - s * 0.5f, cy - s * 0.3f)), Cmd.Close), color); add(Sets.poly(cx - s * 0.5f to cy - s * 0.3f, cx - s * 0.8f to cy - s * 0.5f, cx - s * 0.8f to cy - s * 0.1f), color); add(Sets.circle(cx + s * 0.28f, cy - s * 0.36f, 3f), L, null) }
            "chair" -> { val c = 0xFF8C5A3C.toInt(); add(Sets.rect(cx - s * 0.45f, cy - s * 0.5f, 8f, s * 0.5f) + Sets.rect(cx + s * 0.45f - 8f, cy - s * 0.5f, 8f, s * 0.5f), c, L, 2.5f); add(Sets.rect(cx - s * 0.45f, cy - s * 1.2f, 8f, s * 0.7f), c, L, 2.5f); add(Sets.roundRect(cx - s * 0.5f, cy - s * 0.56f, s, 12f, 4f), 0xFFB07A50.toInt(), L, 3f) }
            "umbrella" -> { add(listOf(Cmd.Move(P(cx - s, cy - s * 0.2f)), Cmd.Cubic(P(cx - s, cy - s * 1.3f), P(cx + s, cy - s * 1.3f), P(cx + s, cy - s * 0.2f)), Cmd.Cubic(P(cx + s * 0.66f, cy - s * 0.4f), P(cx + s * 0.33f, cy - s * 0.4f), P(cx, cy - s * 0.2f)), Cmd.Cubic(P(cx - s * 0.33f, cy - s * 0.4f), P(cx - s * 0.66f, cy - s * 0.4f), P(cx - s, cy - s * 0.2f)), Cmd.Close), color)
                add(listOf(Cmd.Move(P(cx, cy - s * 0.25f)), Cmd.Line(P(cx, cy + s * 0.6f)), Cmd.Cubic(P(cx, cy + s * 0.8f), P(cx + s * 0.25f, cy + s * 0.8f), P(cx + s * 0.25f, cy + s * 0.6f))), null, L, 4f) }
            "cloud_puff" -> add(Sets.puff(cx, cy - s * 0.4f, s, s * 0.45f, 8, Sets.Rng(6)), 0xFFFDFDFF.toInt(), 0x55000000, 2f)
            else -> add(Sets.circle(cx, cy - s / 2, s / 2), color)
        }
        if (kind in setOf("ball", "box", "bucket", "rock", "gift", "cake", "apple")) out.add(0, Ink(Sets.circle(cx, cy + 2f, size * 0.5f * scale, size * 0.1f * scale), 0x33000000, null, 0f, "ظل"))
        return out
    }
}
