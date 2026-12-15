package com.shakhbat.scene

import com.mersam.art.Cmd
import com.mersam.art.Ink
import com.mersam.art.Label
import com.mersam.art.P
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * أماكن جانبية طويلة (side-scroller) بأسلوب الكرتون التلفزيوني: خط أسود واضح وألوان مسطحة وظل واحد.
 * المكان يتولّد من بذرة ثابتة، فنفس المشروع يعطي نفس الشارع كل مرة، وطوله يتبع طول المشهد.
 * [far] طبقة بعيدة تتحرك أبطأ (عمق)، [near] المكان نفسه، [lights] شبابيك ومصابيح تضوي بالليل.
 */
class SetArt(val far: List<Ink>, val near: List<Ink>, val labels: List<Label>, val lights: List<Ink>, val groundY: Float, val front: List<Ink> = emptyList())

object Sets {
    const val LINE = 0xFF1B1B1F.toInt()

    class Rng(seed: Long) { private var s = seed xor 0x5DEECE66DL; fun f(): Float { s = (s * 0x5DEECE66DL + 0xBL) and ((1L shl 48) - 1); return (s ushr 24).toFloat() / (1 shl 24) }; fun r(a: Float, b: Float) = a + (b - a) * f(); fun i(n: Int) = (f() * n).toInt().coerceIn(0, n - 1) }

    fun rect(x: Float, y: Float, w: Float, h: Float) = listOf(Cmd.Move(P(x, y)), Cmd.Line(P(x + w, y)), Cmd.Line(P(x + w, y + h)), Cmd.Line(P(x, y + h)), Cmd.Close)
    fun poly(vararg p: Pair<Float, Float>) = listOf(Cmd.Move(P(p[0].first, p[0].second))) + p.drop(1).map { Cmd.Line(P(it.first, it.second)) } + Cmd.Close
    fun line(x0: Float, y0: Float, x1: Float, y1: Float) = listOf(Cmd.Move(P(x0, y0)), Cmd.Line(P(x1, y1)))
    fun circle(cx: Float, cy: Float, rx: Float, ry: Float = rx): List<Cmd> {
        val k = 0.5523f
        return listOf(Cmd.Move(P(cx + rx, cy)), Cmd.Cubic(P(cx + rx, cy + ry * k), P(cx + rx * k, cy + ry), P(cx, cy + ry)), Cmd.Cubic(P(cx - rx * k, cy + ry), P(cx - rx, cy + ry * k), P(cx - rx, cy)),
            Cmd.Cubic(P(cx - rx, cy - ry * k), P(cx - rx * k, cy - ry), P(cx, cy - ry)), Cmd.Cubic(P(cx + rx * k, cy - ry), P(cx + rx, cy - ry * k), P(cx + rx, cy)), Cmd.Close)
    }
    fun roundRect(x: Float, y: Float, w: Float, h: Float, r: Float): List<Cmd> {
        val k = 0.5523f * r
        return listOf(Cmd.Move(P(x + r, y)), Cmd.Line(P(x + w - r, y)), Cmd.Cubic(P(x + w - r + k, y), P(x + w, y + r - k), P(x + w, y + r)), Cmd.Line(P(x + w, y + h - r)),
            Cmd.Cubic(P(x + w, y + h - r + k), P(x + w - r + k, y + h), P(x + w - r, y + h)), Cmd.Line(P(x + r, y + h)), Cmd.Cubic(P(x + r - k, y + h), P(x, y + h - r + k), P(x, y + h - r)),
            Cmd.Line(P(x, y + r)), Cmd.Cubic(P(x, y + r - k), P(x + r - k, y), P(x + r, y)), Cmd.Close)
    }
    /** كتلة ناعمة مثل تاج شجرة أو غيمة: دوائر متداخلة على محيط. */
    fun puff(cx: Float, cy: Float, rx: Float, ry: Float, bumps: Int, rng: Rng): List<Cmd> {
        val out = ArrayList<Cmd>()
        val pts = List(bumps) { i -> val a = 2 * PI.toFloat() * i / bumps; P(cx + cos(a) * rx, cy + sin(a) * ry) }
        out += Cmd.Move(pts[0])
        for (i in pts.indices) {
            val a = pts[i]; val b = pts[(i + 1) % pts.size]
            val mx = (a.x + b.x) / 2; val my = (a.y + b.y) / 2
            val ox = mx - cx; val oy = my - cy; val k = 0.38f + rng.r(0f, 0.12f)
            out += Cmd.Cubic(P(a.x + ox * k, a.y + oy * k), P(b.x + ox * k, b.y + oy * k), b)
        }
        out += Cmd.Close
        return out
    }
    fun shade(c: Int, k: Float): Int {
        fun ch(s: Int): Int = ((((c ushr s) and 255) * k).toInt().coerceIn(0, 255)) shl s
        return (c and 0xFF000000.toInt()) or ch(16) or ch(8) or ch(0)
    }

    fun build(id: String, length: Float, w: Int, h: Int, seed: Long = 7L): SetArt = when (id) {
        "park" -> park(length, w, h, seed)
        "beach" -> beach(length, w, h, seed)
        "market" -> street(length, w, h, seed, market = true)
        "school" -> school(length, w, h, seed)
        "cafe" -> street(length, w, h, seed, cafe = true)
        "room" -> room(length, w, h)
        "hills" -> hills(length, w, h, seed)
        else -> street(length, w, h, seed)
    }

    // ------------------------------------------------------------------ الشارع
    private data class Shop(val name: String, val wall: Int, val awning: Int, val sign: Int, val kind: String)
    private val SHOPS = listOf(
        Shop("مخبز الخير", 0xFFF2D9B1.toInt(), 0xFFE07A3A.toInt(), 0xFF7A4A2A.toInt(), "bakery"),
        Shop("صيدلية الشفاء", 0xFFE9F2EC.toInt(), 0xFF3FA66B.toInt(), 0xFF2F7D52.toInt(), "pharmacy"),
        Shop("حلويات الوردة", 0xFFF7D6E0.toInt(), 0xFFE0577E.toInt(), 0xFFB23A5E.toInt(), "sweets"),
        Shop("مقهى السعادة", 0xFFE8D2B4.toInt(), 0xFF8C5A3C.toInt(), 0xFF5A3A24.toInt(), "cafe"),
        Shop("أسواق النخلة", 0xFFFFF1C9.toInt(), 0xFF2F8F8A.toInt(), 0xFF1E6B67.toInt(), "grocery"),
        Shop("حلاق الأناقة", 0xFFDDE6F2.toInt(), 0xFF3D6FD6.toInt(), 0xFF26478F.toInt(), "barber"),
        Shop("مكتبة القلم", 0xFFF0E4D0.toInt(), 0xFF9B6BEA.toInt(), 0xFF5E3FA8.toInt(), "books"),
        Shop("فواكه وخضار", 0xFFEAF5D8.toInt(), 0xFFF2B33D.toInt(), 0xFF6B8F2A.toInt(), "fruit"),
    )

    fun street(length: Float, w: Int, h: Int, seed: Long, market: Boolean = false, cafe: Boolean = false): SetArt {
        val rng = Rng(seed); val H = h.toFloat()
        val far = ArrayList<Ink>(); val near = ArrayList<Ink>(); val labels = ArrayList<Label>(); val lights = ArrayList<Ink>(); val front = ArrayList<Ink>()
        val walkTop = H * 0.70f; val ground = H * 0.80f; val curb = H * 0.84f
        // ---- البعيد: أبراج المدينة بلون مزرق
        var fx = -80f
        val farLen = length * 0.5f + w
        while (fx < farLen) {
            val bw = rng.r(70f, 160f); val bh = rng.r(H * 0.25f, H * 0.5f)
            val top = walkTop - bh
            far += Ink(rect(fx, top, bw, bh), 0xFF9DB3C9.toInt(), shade(0xFF9DB3C9.toInt(), 0.8f), 2f, "برج بعيد")
            var wy = top + 14f
            while (wy < walkTop - 20f) { var wx = fx + 10f; while (wx < fx + bw - 14f) { lights += Ink(rect(wx, wy, 8f, 10f), 0xFFFFE08A.toInt(), null, 0f, "far:شباك"); wx += 18f }; wy += 22f }
            fx += bw + rng.r(4f, 30f)
        }
        // ---- الأرض: رصيف وشارع
        near += Ink(rect(-50f, walkTop, length + 100f, curb - walkTop), 0xFFD9D2C3.toInt(), null, 0f, "رصيف")
        var tx = 0f; while (tx < length) { near += Ink(line(tx, walkTop, tx - 40f, curb), null, 0x33000000, 2f, "بلاط"); tx += 90f }
        near += Ink(line(-50f, (walkTop + curb) / 2 + 6f, length + 50f, (walkTop + curb) / 2 + 6f), null, 0x22000000, 2f, "بلاط")
        near += Ink(rect(-50f, curb, length + 100f, H * 0.025f), 0xFFB9B2A4.toInt(), LINE, 3f, "حافة الرصيف")
        near += Ink(rect(-50f, curb + H * 0.025f, length + 100f, H), 0xFF4A4C55.toInt(), null, 0f, "شارع")
        var lx = 0f; while (lx < length) { near += Ink(rect(lx, H * 0.94f, 70f, 7f), 0xFFF2F0E6.toInt(), null, 0f, "خط الشارع"); lx += 150f }
        near += Ink(line(-50f, walkTop, length + 50f, walkTop), null, LINE, 4f, "حد الرصيف")
        // ---- البنايات
        var x = -30f; var i = 0
        val shopsOrder = SHOPS.shuffledBy(rng)
        var clinicPlaced = false
        while (x < length + 40f) {
            val kind = when {
                !clinicPlaced && x > w * 0.7f -> { clinicPlaced = true; "clinic" }
                market -> if (i % 3 == 1) "apartment" else "stall"
                i % 4 == 2 -> "apartment"
                i % 7 == 5 -> "billboard"
                else -> "shop"
            }
            val bw = when (kind) { "apartment" -> rng.r(230f, 320f); "clinic" -> 300f; "stall" -> rng.r(180f, 240f); "billboard" -> 260f; else -> rng.r(220f, 290f) }
            when (kind) {
                "apartment" -> apartment(near, lights, labels, x, bw, walkTop, H, rng)
                "clinic" -> clinic(near, lights, labels, x, bw, walkTop, H)
                "stall" -> stall(near, labels, x, bw, walkTop, H, rng, i)
                "billboard" -> billboard(near, lights, labels, x, bw, walkTop, H, rng)
                else -> shop(near, lights, labels, x, bw, walkTop, H, shopsOrder[i % shopsOrder.size], rng, cafe)
            }
            x += bw + rng.r(0f, 10f); i++
        }
        // ---- أعمدة الإنارة والأشجار على الرصيف
        var px = 180f
        while (px < length) {
            lamp(near, lights, px, walkTop + 8f, H)
            if (rng.f() < 0.6f) tree(near, px + 260f, walkTop + 6f, H, rng)
            px += rng.r(520f, 640f)
        }
        if (cafe) { var cx = 260f; while (cx < length) { cafeTable(front, cx, ground, H); cx += 620f } }
        return SetArt(far, near, labels, lights, ground, front)
    }

    private fun <T> List<T>.shuffledBy(r: Rng): List<T> { val l = toMutableList(); for (k in l.indices.reversed()) { val j = r.i(k + 1); val t = l[k]; l[k] = l[j]; l[j] = t }; return l }

    private fun windowsGrid(near: MutableList<Ink>, lights: MutableList<Ink>, x: Float, top: Float, bw: Float, bottom: Float, rng: Rng, frame: Int) {
        var wy = top + 26f
        while (wy < bottom - 70f) {
            var wx = x + 22f
            while (wx < x + bw - 50f) {
                near += Ink(roundRect(wx, wy, 34f, 44f, 4f), 0xFFBFE3F0.toInt(), LINE, 3f, "شباك")
                near += Ink(line(wx + 17f, wy, wx + 17f, wy + 44f) + line(wx, wy + 22f, wx + 34f, wy + 22f), null, LINE, 2f, "إطار الشباك")
                if (rng.f() < 0.65f) lights += Ink(roundRect(wx + 2f, wy + 2f, 30f, 40f, 3f), 0xFFFFD66B.toInt(), null, 0f, "شباك مضوي")
                near += Ink(rect(wx - 4f, wy + 44f, 42f, 5f), frame, LINE, 2f, "حافة")
                wx += 58f
            }
            wy += 72f
        }
    }

    private fun apartment(near: MutableList<Ink>, lights: MutableList<Ink>, labels: MutableList<Label>, x: Float, bw: Float, base: Float, H: Float, rng: Rng) {
        val colors = listOf(0xFFE8B98A.toInt(), 0xFFC9D8A8.toInt(), 0xFFB8C7E0.toInt(), 0xFFE7C6C0.toInt(), 0xFFF0DFA8.toInt())
        val c = colors[rng.i(colors.size)]
        val top = base - rng.r(H * 0.55f, H * 0.66f)
        near += Ink(rect(x, top, bw, base - top), c, LINE, 4f, "عمارة")
        near += Ink(rect(x + bw - 26f, top, 26f, base - top), shade(c, 0.85f), null, 0f, "ظل العمارة")
        near += Ink(rect(x - 8f, top - 14f, bw + 16f, 16f), shade(c, 0.7f), LINE, 3f, "سطح")
        windowsGrid(near, lights, x, top, bw, base, rng, shade(c, 0.7f))
        // شرفة
        val by = top + 26f + 72f + 50f
        if (by < base - 120f) { near += Ink(rect(x + 14f, by, bw * 0.5f, 10f), 0xFF8C8C96.toInt(), LINE, 3f, "شرفة"); var k = x + 18f; while (k < x + 14f + bw * 0.5f) { near += Ink(line(k, by, k, by - 26f), null, LINE, 2f, "حاجز"); k += 12f }; near += Ink(line(x + 14f, by - 26f, x + 14f + bw * 0.5f, by - 26f), null, LINE, 3f, "حاجز") }
        // باب العمارة
        near += Ink(roundRect(x + bw / 2 - 30f, base - 92f, 60f, 92f, 8f), 0xFF6B4A35.toInt(), LINE, 4f, "باب")
        near += Ink(circle(x + bw / 2 + 18f, base - 46f, 4f), 0xFFF2C14E.toInt(), LINE, 2f, "مقبض")
        labels += Label("عمارة ${1 + rng.i(40)}", x + bw / 2, base - 104f, 15f, LINE, bold = true)
    }

    private fun shopFront(near: MutableList<Ink>, lights: MutableList<Ink>, labels: MutableList<Label>, x: Float, bw: Float, base: Float, H: Float, wall: Int, awning: Int, sign: Int, name: String, rng: Rng) {
        val top = base - rng.r(H * 0.38f, H * 0.46f)
        near += Ink(rect(x, top, bw, base - top), wall, LINE, 4f, "محل")
        // طابق علوي بشباكين
        val upY = top + 20f
        for (k in 0 until 2) { val wx = x + bw * (0.18f + k * 0.44f); near += Ink(roundRect(wx, upY, bw * 0.22f, 46f, 6f), 0xFFBFE3F0.toInt(), LINE, 3f, "شباك"); lights += Ink(roundRect(wx + 2f, upY + 2f, bw * 0.22f - 4f, 42f, 5f), 0xFFFFD66B.toInt(), null, 0f, "شباك مضوي") }
        // اللوحة
        val sy = upY + 60f
        near += Ink(roundRect(x + 14f, sy, bw - 28f, 40f, 8f), sign, LINE, 4f, "لوحة المحل")
        labels += Label(name, x + bw / 2, sy + 27f, 21f, 0xFFFFFFFF.toInt(), bold = true)
        // المظلة المخططة
        val ay = sy + 48f; val ah = 34f
        val stripes = 7; val sw = (bw - 8f) / stripes
        for (k in 0 until stripes) near += Ink(poly(x + 4f + k * sw to ay, x + 4f + (k + 1) * sw to ay, x + 4f + (k + 1) * sw + 6f to ay + ah, x + 4f + k * sw + 6f to ay + ah), if (k % 2 == 0) awning else 0xFFFFFFFF.toInt(), null, 0f, "مظلة")
        near += Ink(rect(x + 4f, ay, bw - 8f + 6f, ah), null, LINE, 4f, "مظلة")
        // واجهة زجاجية وباب
        val gy = ay + ah + 8f
        near += Ink(rect(x + 16f, gy, bw * 0.55f, base - gy - 16f), 0xFFCFEAF4.toInt(), LINE, 4f, "واجهة زجاج")
        near += Ink(line(x + 30f, gy + 12f, x + 60f, gy + 40f) + line(x + 30f, gy + 34f, x + 46f, gy + 50f), null, 0x99FFFFFF.toInt(), 4f, "لمعة")
        lights += Ink(rect(x + 18f, gy + 2f, bw * 0.55f - 4f, base - gy - 20f), 0xCCFFE29A.toInt(), null, 0f, "ضوي المحل")
        near += Ink(roundRect(x + bw * 0.66f, gy, bw * 0.24f, base - gy, 6f), shade(awning, 0.75f), LINE, 4f, "باب المحل")
        near += Ink(rect(x + bw * 0.66f + 8f, gy + 10f, bw * 0.24f - 16f, (base - gy) * 0.45f), 0xFFCFEAF4.toInt(), LINE, 2.5f, "زجاج الباب")
        near += Ink(rect(x + 8f, base - 14f, bw - 16f, 14f), shade(wall, 0.75f), LINE, 3f, "عتبة")
    }

    private fun shop(near: MutableList<Ink>, lights: MutableList<Ink>, labels: MutableList<Label>, x: Float, bw: Float, base: Float, H: Float, s: Shop, rng: Rng, cafe: Boolean) {
        shopFront(near, lights, labels, x, bw, base, H, s.wall, s.awning, s.sign, s.name, rng)
        // تفاصيل بالواجهة حسب النوع
        val gx = x + 24f; val gy = base - 70f
        when (s.kind) {
            "bakery" -> for (k in 0 until 3) near += Ink(circle(gx + 18f + k * 34f, gy + 20f, 15f, 10f), 0xFFD9963F.toInt(), LINE, 2.5f, "صمون")
            "pharmacy" -> { near += Ink(rect(gx + 36f, gy - 30f, 16f, 46f), 0xFF3FA66B.toInt(), LINE, 2f, "صليب"); near += Ink(rect(gx + 21f, gy - 15f, 46f, 16f), 0xFF3FA66B.toInt(), LINE, 2f, "صليب") }
            "sweets" -> for (k in 0 until 3) near += Ink(circle(gx + 18f + k * 34f, gy + 14f, 13f), listOf(0xFFF59AB8.toInt(), 0xFFFFD43B.toInt(), 0xFF8BD35B.toInt())[k], LINE, 2.5f, "حلوى")
            "fruit", "grocery" -> for (k in 0 until 5) near += Ink(circle(gx + 12f + k * 22f, gy + 22f, 10f), listOf(0xFFE94B3C.toInt(), 0xFFFF9F1C.toInt(), 0xFF7BC74D.toInt(), 0xFFF4D12B.toInt(), 0xFFE94B3C.toInt())[k], LINE, 2f, "فاكهة")
            "books" -> for (k in 0 until 6) near += Ink(rect(gx + 6f + k * 17f, gy - 4f, 13f, 40f), listOf(0xFF3D6FD6.toInt(), 0xFFE8504A.toInt(), 0xFF3FA66B.toInt(), 0xFFF2B33D.toInt(), 0xFF9B6BEA.toInt(), 0xFF2BB3A6.toInt())[k], LINE, 2f, "كتب")
            "barber" -> { for (k in 0 until 4) near += Ink(rect(x + bw - 22f, base - 160f + k * 20f, 12f, 10f), if (k % 2 == 0) 0xFFE8504A.toInt() else 0xFFFFFFFF.toInt(), LINE, 1.5f, "عمود الحلاق") }
            "cafe" -> for (k in 0 until 3) near += Ink(roundRect(gx + 14f + k * 34f, gy + 8f, 18f, 22f, 4f), 0xFFFFFFFF.toInt(), LINE, 2f, "استكان")
        }
        if (cafe && s.kind == "cafe") Unit
    }

    private fun clinic(near: MutableList<Ink>, lights: MutableList<Ink>, labels: MutableList<Label>, x: Float, bw: Float, base: Float, H: Float) {
        val top = base - H * 0.6f
        val wall = 0xFFF4F6F8.toInt()
        near += Ink(rect(x, top, bw, base - top), wall, LINE, 4f, "عيادة")
        near += Ink(rect(x, top, bw, 18f), 0xFF5CB8E6.toInt(), LINE, 3f, "شريط العيادة")
        // لوحة عيادة الأطباء ورمز الهلال/الصليب
        near += Ink(roundRect(x + 20f, top + 34f, bw - 40f, 52f, 10f), 0xFFFFFFFF.toInt(), LINE, 4f, "لوحة العيادة")
        labels += Label("عيادة الأطباء", x + bw / 2 + 14f, top + 68f, 22f, 0xFF2F6FD6.toInt(), bold = true)
        near += Ink(rect(x + 34f, top + 44f, 10f, 32f), 0xFFE8473C.toInt(), null, 0f, "صليب"); near += Ink(rect(x + 23f, top + 55f, 32f, 10f), 0xFFE8473C.toInt(), null, 0f, "صليب")
        labels += Label("د. سلمى — طب الأطفال  •  د. علي — أسنان", x + bw / 2, top + 106f, 12f, 0xFF333333.toInt())
        windowsGrid(near, lights, x, top + 110f, bw, base - 40f, Rng(99), 0xFFB8C4CC.toInt())
        near += Ink(roundRect(x + bw / 2 - 44f, base - 104f, 88f, 104f, 10f), 0xFFCFEAF4.toInt(), LINE, 4f, "باب زجاج")
        near += Ink(line(x + bw / 2, base - 104f, x + bw / 2, base), null, LINE, 3f, "باب زجاج")
        lights += Ink(roundRect(x + bw / 2 - 42f, base - 102f, 84f, 100f, 9f), 0xCCFFF4C2.toInt(), null, 0f, "ضوي العيادة")
        near += Ink(rect(x + 10f, base - 12f, bw - 20f, 12f), 0xFFC8D0D6.toInt(), LINE, 3f, "درج")
    }

    private fun stall(near: MutableList<Ink>, labels: MutableList<Label>, x: Float, bw: Float, base: Float, H: Float, rng: Rng, i: Int) {
        val c = listOf(0xFFE8504A.toInt(), 0xFF2F8F8A.toInt(), 0xFFF2B33D.toInt(), 0xFF3D6FD6.toInt())[i % 4]
        val top = base - H * 0.34f
        near += Ink(rect(x + 10f, top + 40f, 8f, base - top - 40f), 0xFF8C6E52.toInt(), LINE, 3f, "عمود"); near += Ink(rect(x + bw - 18f, top + 40f, 8f, base - top - 40f), 0xFF8C6E52.toInt(), LINE, 3f, "عمود")
        near += Ink(poly(x to top + 44f, x + bw / 2 to top, x + bw to top + 44f), c, LINE, 4f, "خيمة")
        near += Ink(rect(x + 4f, base - 74f, bw - 8f, 40f), 0xFFC9A273.toInt(), LINE, 4f, "طاولة")
        val goods = listOf(0xFFE94B3C.toInt(), 0xFFFF9F1C.toInt(), 0xFF7BC74D.toInt(), 0xFFF4D12B.toInt(), 0xFF9B6BEA.toInt())
        var gx = x + 20f; while (gx < x + bw - 20f) { near += Ink(circle(gx, base - 82f, 11f), goods[rng.i(goods.size)], LINE, 2f, "بضاعة"); gx += 24f }
        labels += Label(listOf("طماطة طازجة", "رقي حلو", "تمر البصرة", "خبز حار")[i % 4], x + bw / 2, top + 34f, 16f, 0xFFFFFFFF.toInt(), bold = true)
    }

    private fun billboard(near: MutableList<Ink>, lights: MutableList<Ink>, labels: MutableList<Label>, x: Float, bw: Float, base: Float, H: Float, rng: Rng) {
        apartment(near, lights, labels, x, bw, base, H, rng)
        val top = base - H * 0.66f - 120f
        near += Ink(rect(x + 30f, top + 90f, 8f, 40f), 0xFF6B6A66.toInt(), LINE, 2f, "عمود اللوحة"); near += Ink(rect(x + bw - 38f, top + 90f, 8f, 40f), 0xFF6B6A66.toInt(), LINE, 2f, "عمود اللوحة")
        near += Ink(roundRect(x + 10f, top, bw - 20f, 92f, 8f), 0xFFFFC928.toInt(), LINE, 4f, "إعلان")
        labels += Label("استوديو شخبط — ارسم حلمك!", x + bw / 2, top + 54f, 18f, LINE, bold = true)
    }

    fun lamp(near: MutableList<Ink>, lights: MutableList<Ink>, x: Float, base: Float, H: Float) {
        val top = base - H * 0.42f
        near += Ink(rect(x - 5f, top, 10f, base - top), 0xFF3B4466.toInt(), LINE, 3f, "عمود إنارة")
        near += Ink(line(x, top, x + 34f, top - 10f), null, LINE, 6f, "ذراع الإنارة")
        near += Ink(poly(x + 22f to top - 6f, x + 50f to top - 14f, x + 54f to top, x + 26f to top + 6f), 0xFF3B4466.toInt(), LINE, 3f, "رأس الإنارة")
        lights += Ink(circle(x + 40f, top + 6f, 46f, 30f), 0x55FFE08A, null, 0f, "توهج")
        lights += Ink(circle(x + 40f, top + 2f, 12f, 8f), 0xFFFFF1B0.toInt(), null, 0f, "مصباح")
    }

    fun tree(near: MutableList<Ink>, x: Float, base: Float, H: Float, rng: Rng, big: Boolean = false) {
        val th = if (big) H * 0.3f else H * 0.2f
        near += Ink(poly(x - 9f to base, x - 6f to base - th, x + 6f to base - th, x + 9f to base), 0xFF7A4E2D.toInt(), LINE, 3.5f, "جذع")
        val r = if (big) H * 0.15f else H * 0.1f
        val g = listOf(0xFF4CAF50.toInt(), 0xFF5DBB63.toInt(), 0xFF3E9E4A.toInt())[rng.i(3)]
        near += Ink(puff(x, base - th - r * 0.6f, r * 1.1f, r, 9, rng), g, LINE, 4f, "شجرة")
        near += Ink(puff(x + r * 0.3f, base - th - r * 0.45f, r * 0.6f, r * 0.5f, 7, rng), shade(g, 0.85f), null, 0f, "ظل الشجرة")
        if (!big) near += Ink(roundRect(x - 22f, base - 18f, 44f, 22f, 6f), 0xFFB86F45.toInt(), LINE, 3f, "حوض")
    }

    private fun cafeTable(front: MutableList<Ink>, x: Float, ground: Float, H: Float) {
        val ty = ground - H * 0.13f
        front += Ink(roundRect(x - 50f, ty, 100f, 12f, 5f), 0xFFC9A273.toInt(), LINE, 3.5f, "طاولة")
        front += Ink(rect(x - 5f, ty + 12f, 10f, ground - ty - 12f), 0xFF6B4A35.toInt(), LINE, 3f, "رجل الطاولة")
        front += Ink(roundRect(x - 30f, ground - 4f, 60f, 6f, 3f), 0xFF6B4A35.toInt(), LINE, 2.5f, "قاعدة")
        // استكانات چاي على الطاولة
        front += Ink(poly(x - 26f to ty - 22f, x - 12f to ty - 22f, x - 15f to ty, x - 23f to ty), 0xCCF7E7C1.toInt(), LINE, 2.5f, "استكان")
        front += Ink(poly(x + 12f to ty - 22f, x + 26f to ty - 22f, x + 23f to ty, x + 15f to ty), 0xCCF7E7C1.toInt(), LINE, 2.5f, "استكان")
    }

    // ------------------------------------------------------------------ الحديقة
    fun park(length: Float, w: Int, h: Int, seed: Long): SetArt {
        val rng = Rng(seed); val H = h.toFloat()
        val far = ArrayList<Ink>(); val near = ArrayList<Ink>(); val labels = ArrayList<Label>(); val lights = ArrayList<Ink>()
        val ground = H * 0.82f; val horizon = H * 0.62f
        var hx = -200f; while (hx < length * 0.5f + w) { val r = rng.r(220f, 380f); far += Ink(circle(hx, horizon + 40f, r, r * 0.45f), 0xFF9CCB7A.toInt(), shade(0xFF9CCB7A.toInt(), 0.8f), 2f, "تل"); hx += r * 1.3f }
        near += Ink(rect(-50f, horizon, length + 100f, H), 0xFF8BC96A.toInt(), null, 0f, "عشب")
        near += Ink(line(-50f, horizon, length + 50f, horizon), null, LINE, 4f, "حد العشب")
        near += Ink(rect(-50f, ground - H * 0.05f, length + 100f, H * 0.09f), 0xFFE3C99A.toInt(), LINE, 3.5f, "ممر")
        var x = 120f
        while (x < length) {
            when (rng.i(4)) {
                0, 1 -> tree(near, x, horizon + rng.r(20f, 60f), H, rng, big = true)
                2 -> { // مسطبة
                    val by = ground - H * 0.08f
                    near += Ink(roundRect(x - 70f, by - 46f, 140f, 14f, 5f), 0xFFB86F45.toInt(), LINE, 3f, "مسطبة"); near += Ink(roundRect(x - 70f, by - 20f, 140f, 12f, 5f), 0xFFB86F45.toInt(), LINE, 3f, "مسطبة")
                    near += Ink(rect(x - 60f, by - 8f, 8f, 16f), 0xFF3B4466.toInt(), LINE, 2f, "رجل"); near += Ink(rect(x + 52f, by - 8f, 8f, 16f), 0xFF3B4466.toInt(), LINE, 2f, "رجل")
                }
                else -> lamp(near, lights, x, ground - H * 0.05f, H)
            }
            // ورود وشجيرات
            for (k in 0 until 3) { val fx = x + rng.r(-80f, 120f); val fy = horizon + rng.r(30f, 90f); near += Ink(circle(fx, fy, 7f), listOf(0xFFF59AB8.toInt(), 0xFFFFD43B.toInt(), 0xFFE8504A.toInt())[rng.i(3)], LINE, 2f, "وردة") }
            near += Ink(puff(x + 160f, ground - H * 0.07f, 46f, 26f, 7, rng), 0xFF4CAF50.toInt(), LINE, 3.5f, "شجيرة")
            x += rng.r(260f, 380f)
        }
        return SetArt(far, near, labels, lights, ground)
    }

    // ------------------------------------------------------------------ البحر
    fun beach(length: Float, w: Int, h: Int, seed: Long): SetArt {
        val rng = Rng(seed); val H = h.toFloat()
        val far = ArrayList<Ink>(); val near = ArrayList<Ink>(); val labels = ArrayList<Label>(); val lights = ArrayList<Ink>()
        val horizon = H * 0.5f; val shore = H * 0.66f; val ground = H * 0.84f
        far += Ink(rect(-50f, horizon, length * 0.5f + w + 100f, shore - horizon), 0xFF2E86C1.toInt(), null, 0f, "بحر")
        var wx = 0f; while (wx < length * 0.5f + w) { far += Ink(line(wx, horizon + rng.r(10f, 100f), wx + 40f, horizon + rng.r(10f, 100f)), null, 0x99FFFFFF.toInt(), 3f, "موجة"); wx += 70f }
        far += Ink(poly(200f to horizon, 260f to horizon - 40f, 330f to horizon - 20f, 380f to horizon), 0xFF7FA6B8.toInt(), LINE, 2f, "جزيرة")
        near += Ink(rect(-50f, shore, length + 100f, H), 0xFFF2D7A0.toInt(), null, 0f, "رمل")
        var fx = -50f; val foam = ArrayList<Cmd>(); foam += Cmd.Move(P(fx, shore)); while (fx < length + 50f) { foam += Cmd.Cubic(P(fx + 20f, shore + 14f), P(fx + 40f, shore + 14f), P(fx + 60f, shore)); fx += 60f }
        near += Ink(foam, null, 0xFFFFFFFF.toInt(), 5f, "رغوة")
        var x = 160f
        while (x < length) {
            if (rng.f() < 0.5f) { // مظلة شاطئ
                val c = listOf(0xFFE8504A.toInt(), 0xFF2F6FD6.toInt(), 0xFFFFC928.toInt())[rng.i(3)]
                near += Ink(line(x, ground, x - 10f, ground - H * 0.3f), null, LINE, 5f, "عمود المظلة")
                near += Ink(listOf(Cmd.Move(P(x - 110f, ground - H * 0.27f)), Cmd.Cubic(P(x - 90f, ground - H * 0.42f), P(x + 70f, ground - H * 0.42f), P(x + 90f, ground - H * 0.27f)), Cmd.Close), c, LINE, 4f, "مظلة شاطئ")
            } else { // نخلة
                near += Ink(listOf(Cmd.Move(P(x - 10f, ground)), Cmd.Cubic(P(x - 20f, ground - H * 0.2f), P(x + 10f, ground - H * 0.35f), P(x + 20f, ground - H * 0.42f)), Cmd.Line(P(x + 34f, ground - H * 0.42f)), Cmd.Cubic(P(x + 24f, ground - H * 0.34f), P(x + 6f, ground - H * 0.2f), P(x + 12f, ground)), Cmd.Close), 0xFF9B6B3F.toInt(), LINE, 3.5f, "جذع نخلة")
                for (k in 0 until 5) { val a = -2.6f + k * 0.55f; val ex = x + 27f + cos(a) * 110f; val ey = ground - H * 0.42f + sin(a) * 60f + 40f
                    near += Ink(listOf(Cmd.Move(P(x + 27f, ground - H * 0.42f)), Cmd.Cubic(P(x + 27f + cos(a) * 50f, ground - H * 0.42f + sin(a) * 50f - 20f), P(ex, ey - 30f), P(ex, ey)), Cmd.Cubic(P(ex - 10f, ey - 20f), P(x + 27f + cos(a) * 40f, ground - H * 0.42f + sin(a) * 40f), P(x + 27f, ground - H * 0.42f + 6f)), Cmd.Close), 0xFF3E9E4A.toInt(), LINE, 3f, "سعف") }
            }
            near += Ink(circle(x + 160f, ground + 10f, 14f, 9f), 0xFFF59AB8.toInt(), LINE, 2.5f, "صدفة")
            x += rng.r(380f, 520f)
        }
        return SetArt(far, near, labels, lights, ground)
    }

    // ------------------------------------------------------------------ المدرسة
    fun school(length: Float, w: Int, h: Int, seed: Long): SetArt {
        val rng = Rng(seed); val H = h.toFloat()
        val far = ArrayList<Ink>(); val near = ArrayList<Ink>(); val labels = ArrayList<Label>(); val lights = ArrayList<Ink>()
        val base = H * 0.66f; val ground = H * 0.84f
        near += Ink(rect(-50f, base, length + 100f, H), 0xFFD8C7A3.toInt(), null, 0f, "ساحة")
        near += Ink(line(-50f, base, length + 50f, base), null, LINE, 4f, "حد الساحة")
        var x = 60f
        while (x < length) {
            val bw = 520f; val top = base - H * 0.5f; val wall = 0xFFF2C46B.toInt()
            near += Ink(rect(x, top, bw, base - top), wall, LINE, 4f, "مدرسة")
            near += Ink(poly(x - 20f to top, x + bw / 2 to top - 80f, x + bw + 20f to top), 0xFFC0392B.toInt(), LINE, 4f, "سقف")
            near += Ink(circle(x + bw / 2, top - 30f, 22f), 0xFFFFFFFF.toInt(), LINE, 3f, "ساعة"); near += Ink(line(x + bw / 2, top - 30f, x + bw / 2, top - 44f) + line(x + bw / 2, top - 30f, x + bw / 2 + 10f, top - 30f), null, LINE, 3f, "عقارب")
            near += Ink(roundRect(x + 60f, top + 16f, bw - 120f, 40f, 8f), 0xFF2F6FD6.toInt(), LINE, 4f, "لوحة المدرسة")
            labels += Label("مدرسة الشخابيط الابتدائية", x + bw / 2, top + 44f, 20f, 0xFFFFFFFF.toInt(), bold = true)
            windowsGrid(near, lights, x, top + 50f, bw, base - 10f, rng, shade(wall, 0.7f))
            near += Ink(roundRect(x + bw / 2 - 50f, base - 120f, 100f, 120f, 12f), 0xFF8C5A3C.toInt(), LINE, 4f, "باب")
            // علم
            near += Ink(rect(x + bw + 60f, base - H * 0.55f, 8f, H * 0.55f), 0xFF8C8C96.toInt(), LINE, 3f, "سارية")
            near += Ink(rect(x + bw + 68f, base - H * 0.55f, 90f, 22f), 0xFFE8504A.toInt(), LINE, 2f, "علم"); near += Ink(rect(x + bw + 68f, base - H * 0.55f + 22f, 90f, 22f), 0xFFFFFFFF.toInt(), LINE, 2f, "علم"); near += Ink(rect(x + bw + 68f, base - H * 0.55f + 44f, 90f, 22f), 0xFF1B1B1F.toInt(), LINE, 2f, "علم")
            tree(near, x + bw + 260f, base, H, rng, big = true)
            x += bw + 520f
        }
        // سياج
        var fx = -40f; while (fx < length) { near += Ink(rect(fx, ground + 10f, 10f, 50f), 0xFFFFFFFF.toInt(), LINE, 2.5f, "سياج"); fx += 40f }
        near += Ink(rect(-50f, ground + 22f, length + 100f, 8f), 0xFFFFFFFF.toInt(), LINE, 2.5f, "سياج")
        return SetArt(far, near, labels, lights, ground)
    }

    // ------------------------------------------------------------------ الغرفة
    fun room(length: Float, w: Int, h: Int): SetArt {
        val H = h.toFloat(); val W = maxOf(length, w.toFloat())
        val near = ArrayList<Ink>(); val lights = ArrayList<Ink>(); val labels = ArrayList<Label>()
        val floor = H * 0.74f; val ground = H * 0.86f
        near += Ink(rect(-50f, -50f, W + 100f, floor + 50f), 0xFFE9DFC8.toInt(), null, 0f, "جدار")
        var sx = 0f; while (sx < W) { near += Ink(rect(sx, 0f, 30f, floor), 0x10000000, null, 0f, "ورق جدران"); sx += 60f }
        near += Ink(rect(-50f, floor, W + 100f, H), 0xFFB9A58A.toInt(), LINE, 4f, "أرضية")
        var fx = 0f; while (fx < W) { near += Ink(line(fx, floor, fx - 60f, H), null, 0x33000000, 2.5f, "خط أرضية"); fx += 120f }
        // نافذة كبيرة تطل على السماء (السماء طبقة خلفها)
        val wx = W * 0.56f; val wy = H * 0.1f; val ww = W * 0.3f; val wh = H * 0.4f
        near += Ink(rect(wx, wy, ww, wh), 0x00000000, LINE, 6f, "نافذة")
        near += Ink(line(wx + ww / 2, wy, wx + ww / 2, wy + wh) + line(wx, wy + wh / 2, wx + ww, wy + wh / 2), null, LINE, 5f, "إطار النافذة")
        near += Ink(rect(wx - 20f, wy + wh, ww + 40f, 14f), 0xFF8C6E52.toInt(), LINE, 4f, "عتبة")
        // سرير
        val bx = W * 0.08f
        near += Ink(roundRect(bx, floor - 40f, W * 0.34f, 90f, 12f), 0xFF6A63D6.toInt(), LINE, 4f, "سرير")
        near += Ink(roundRect(bx - 10f, floor - 140f, 30f, 200f, 10f), 0xFF8C5A3C.toInt(), LINE, 4f, "خشب السرير")
        near += Ink(roundRect(bx + 30f, floor - 70f, 110f, 40f, 16f), 0xFFFFFFFF.toInt(), LINE, 4f, "مخدة")
        // مصباح طاولة
        near += Ink(roundRect(W * 0.46f, floor - 70f, 70f, 70f, 6f), 0xFFC9A273.toInt(), LINE, 4f, "طاولة")
        near += Ink(poly(W * 0.46f + 12f to floor - 120f, W * 0.46f + 58f to floor - 120f, W * 0.46f + 66f to floor - 90f, W * 0.46f + 4f to floor - 90f), 0xFFFFC928.toInt(), LINE, 3f, "أباجورة")
        lights += Ink(circle(W * 0.46f + 35f, floor - 100f, 70f, 50f), 0x55FFE08A, null, 0f, "توهج")
        // ساعة جدار ولوحة
        near += Ink(circle(W * 0.3f, H * 0.2f, 34f), 0xFFFFFFFF.toInt(), LINE, 4f, "ساعة")
        near += Ink(line(W * 0.3f, H * 0.2f, W * 0.3f, H * 0.2f - 22f) + line(W * 0.3f, H * 0.2f, W * 0.3f + 16f, H * 0.2f + 6f), null, LINE, 3f, "عقارب")
        return SetArt(emptyList(), near, labels, lights, ground)
    }

    // ------------------------------------------------------------------ تلال وبيوت (للشروق والغروب)
    fun hills(length: Float, w: Int, h: Int, seed: Long): SetArt {
        val rng = Rng(seed); val H = h.toFloat()
        val far = ArrayList<Ink>(); val near = ArrayList<Ink>(); val lights = ArrayList<Ink>(); val labels = ArrayList<Label>()
        val ground = H * 0.9f
        var hx = -200f; while (hx < length * 0.5f + w) { val r = rng.r(260f, 420f); far += Ink(circle(hx, H * 0.78f, r, r * 0.42f), 0xFF7FB069.toInt(), shade(0xFF7FB069.toInt(), 0.8f), 2.5f, "تل بعيد"); hx += r * 1.2f }
        near += Ink(listOf(Cmd.Move(P(-50f, H * 0.8f)), Cmd.Cubic(P(length * 0.3f, H * 0.7f), P(length * 0.6f, H * 0.86f), P(length + 50f, H * 0.76f)), Cmd.Line(P(length + 50f, H)), Cmd.Line(P(-50f, H)), Cmd.Close), 0xFF8BC96A.toInt(), LINE, 4f, "تل")
        var x = 120f
        while (x < length) {
            val hy = H * 0.8f - 6f; val c = listOf(0xFFF2D9B1.toInt(), 0xFFE7C6C0.toInt(), 0xFFF0DFA8.toInt())[rng.i(3)]
            near += Ink(rect(x, hy - 70f, 90f, 70f), c, LINE, 3.5f, "بيت"); near += Ink(poly(x - 10f to hy - 70f, x + 45f to hy - 110f, x + 100f to hy - 70f), 0xFFC0392B.toInt(), LINE, 3.5f, "سقف")
            near += Ink(rect(x + 34f, hy - 40f, 22f, 40f), 0xFF8C5A3C.toInt(), LINE, 2.5f, "باب"); near += Ink(rect(x + 8f, hy - 58f, 20f, 18f), 0xFFBFE3F0.toInt(), LINE, 2.5f, "شباك")
            lights += Ink(rect(x + 10f, hy - 56f, 16f, 14f), 0xFFFFD66B.toInt(), null, 0f, "شباك مضوي")
            tree(near, x + 170f, H * 0.8f, H, rng, big = false)
            x += rng.r(320f, 460f)
        }
        return SetArt(far, near, labels, lights, ground)
    }
}
