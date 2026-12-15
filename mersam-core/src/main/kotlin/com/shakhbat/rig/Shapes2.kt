package com.shakhbat.rig

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** أدوات هندسية لبناء أشكال عضوية (مطاطية) بأسلوب الكرتون التلفزيوني: منحنيات ناعمة لا أشكال هندسية جامدة. */
object Organic {
    data class Pt(val x: Float, val y: Float)

    /** منحنى مغلق ناعم يمر بالنقاط (Catmull-Rom ← Bezier). */
    fun closedSmooth(pts: List<Pt>, tension: Float = 1f): List<PathCmd> {
        val n = pts.size
        val out = ArrayList<PathCmd>(n + 2)
        out += PathCmd.M(pts[0].x, pts[0].y)
        for (i in 0 until n) {
            val p0 = pts[(i - 1 + n) % n]; val p1 = pts[i]; val p2 = pts[(i + 1) % n]; val p3 = pts[(i + 2) % n]
            val k = tension / 6f
            out += PathCmd.C(p1.x + (p2.x - p0.x) * k, p1.y + (p2.y - p0.y) * k, p2.x - (p3.x - p1.x) * k, p2.y - (p3.y - p1.y) * k, p2.x, p2.y)
        }
        out += PathCmd.Z
        return out
    }

    /** منحنى مفتوح ناعم (للخطوط مثل الحواجب والفم المغلق). */
    fun openSmooth(pts: List<Pt>): List<PathCmd> {
        val out = ArrayList<PathCmd>(); out += PathCmd.M(pts[0].x, pts[0].y)
        for (i in 0 until pts.size - 1) {
            val p0 = pts[maxOf(0, i - 1)]; val p1 = pts[i]; val p2 = pts[i + 1]; val p3 = pts[minOf(pts.size - 1, i + 2)]
            out += PathCmd.C(p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f, p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f, p2.x, p2.y)
        }
        return out
    }

    /** بيضة/فاصولياء: إهليلج بتموج خفيف وانتفاخ في الأسفل [bulge] ورأس مدبب [point] (للوز). */
    fun bean(cx: Float, cy: Float, rx: Float, ry: Float, bulge: Float = 0f, point: Float = 0f, wobble: Float = 0.025f, seed: Int = 1, n: Int = 14, scaleX: Float = 1f): List<Pt> =
        List(n) { i ->
            val a = 2 * PI.toFloat() * i / n
            val s = sin(a); val c = cos(a)
            var r = 1f + wobble * sin(3 * a + seed)
            val bx = rx * (1f + bulge * (-s).coerceAtLeast(0f) * 0.5f)
            val by = ry * (1f + point * s.coerceAtLeast(0f) * s * 0.35f)
            if (point > 0f && s > 0f) r *= 1f - point * 0.18f * abs(c) * s
            Pt(cx + c * bx * r * scaleX, cy + s * by * r)
        }

    fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, n: Int = 12, rot: Float = 0f): List<Pt> = List(n) { i ->
        val a = 2 * PI.toFloat() * i / n
        val x = cos(a) * rx; val y = sin(a) * ry
        val r = rot * DEG
        Pt(cx + x * cos(r) - y * sin(r), cy + x * sin(r) + y * cos(r))
    }

    /**
     * أنبوب مطاطي لطرف (ذراع/ساق) يمر بمفاصل [joints] بأنصاف أقطار [radii]: يرجع نقاط الحافة (مغلقة) ومعامل s لكل نقطة
     * (المسافة على طول الطرف) حتى توزَّع الأوزان على العظام بنعومة عند المفصل.
     */
    fun tube(joints: List<Pt>, radii: List<Float>, perSeg: Int = 6): Pair<List<Pt>, List<Float>> {
        val center = ArrayList<Pt>(); val rad = ArrayList<Float>(); val sAt = ArrayList<Float>()
        var acc = 0f
        for (i in 0 until joints.size - 1) {
            val a = joints[i]; val b = joints[i + 1]; val len = hypot(b.x - a.x, b.y - a.y)
            for (k in 0 until perSeg) { val t = k / perSeg.toFloat(); center += Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t); rad += radii[i] + (radii[i + 1] - radii[i]) * t; sAt += acc + len * t }
            acc += len
        }
        center += joints.last(); rad += radii.last(); sAt += acc
        fun normal(i: Int): Pt {
            val p = center[maxOf(0, i - 1)]; val q = center[minOf(center.size - 1, i + 1)]
            val dx = q.x - p.x; val dy = q.y - p.y; val l = hypot(dx, dy).coerceAtLeast(1e-4f); return Pt(-dy / l, dx / l)
        }
        val left = center.indices.map { i -> val nn = normal(i); Pt(center[i].x + nn.x * rad[i], center[i].y + nn.y * rad[i]) }
        val right = center.indices.map { i -> val nn = normal(i); Pt(center[i].x - nn.x * rad[i], center[i].y - nn.y * rad[i]) }
        // نهايات مدورة: نصف دائرة عند الطرفين
        fun cap(i: Int, from: Pt, dirSign: Float): List<Pt> {
            val c = center[i]; val r = rad[i]
            val a0 = kotlin.math.atan2(from.y - c.y, from.x - c.x)
            return (1..4).map { k -> val a = a0 + dirSign * PI.toFloat() * k / 5; Pt(c.x + cos(a) * r, c.y + sin(a) * r) }
        }
        val pts = ArrayList<Pt>(); val ss = ArrayList<Float>()
        pts += left; ss += sAt
        val endCap = cap(center.size - 1, left.last(), -1f); pts += endCap; ss += List(endCap.size) { acc }
        pts += right.reversed(); ss += sAt.reversed()
        val startCap = cap(0, right.first(), -1f); pts += startCap; ss += List(startCap.size) { 0f }
        return pts to ss
    }

    fun polyline(pts: List<Pt>, closed: Boolean): List<PathCmd> = buildList {
        add(PathCmd.M(pts[0].x, pts[0].y)); for (p in pts.drop(1)) add(PathCmd.L(p.x, p.y)); if (closed) add(PathCmd.Z)
    }

    fun shade(c: Int, k: Float): Int {
        fun ch(s: Int) = (((c ushr s) and 255) * k).toInt().coerceIn(0, 255) shl s
        return (c and 0xFF000000.toInt()) or ch(16) or ch(8) or ch(0)
    }

    fun smoothstep(e0: Float, e1: Float, x: Float): Float { val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
}
