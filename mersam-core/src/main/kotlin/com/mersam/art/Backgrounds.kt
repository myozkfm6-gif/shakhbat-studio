package com.mersam.art

import kotlin.math.max
import kotlin.math.min

/** وقت اليوم يغير ألوان الخلفية لا شكلها. */
enum class TimeOfDay(val ar: String) { DAY("نهار"), SUNSET("غروب"), NIGHT("ليل") }

/**
 * خلفية مرسومة: العناصر، وخط الأفق، وخط الأرض، ونقاط ارتكاز يحتاجها الإخراج (مكان السرير، الكرسي، الباب...).
 * [width] قد تكون أعرض من الكادر لتحريك الكاميرا (خلفية عملاقة).
 */
class Backdrop(val id: String, val nameAr: String, val width: Float, val height: Float, val horizonY: Float, val groundY: Float, val prims: List<Prim>, val anchors: Map<String, P>, val palette: Map<String, Int>) {
    fun color(t: String): Int = palette[t] ?: Palette.COMMON[t] ?: error("لون الخلفية «$t» غير معرّف")
}

/**
 * مكتبة الخلفيات بأسلوب المسلسلات الكرتونية التلفزيونية: خطوط سوداء سميكة وألوان مسطحة ومنظور واضح بنقطة تلاشي.
 * كل خلفية دالة من المقاس ووقت اليوم، فتُرسم بأي دقة (720p حتى 4K) وبعرض أكبر للبانوراما.
 */
object Backgrounds {
    class Info(val id: String, val ar: String, val words: List<String>)

    val ALL = listOf(
        Info("bedroom", "غرفة نوم", listOf("غرفة", "غرفته", "نوم", "سرير", "ينام", "نايم", "يصحى", "منبه")),
        Info("street", "شارع", listOf("شارع", "طريق", "الطريق", "درب", "حي", "محلة", "يمشي")),
        Info("school", "باب المدرسة", listOf("مدرسة", "المدرسة", "مدرسه", "المدرسه", "دوام")),
        Info("classroom", "صف دراسي", listOf("صف", "الصف", "فصل", "سبورة", "سبوره", "درس", "معلم", "استاذ", "أستاذ")),
        Info("park", "حديقة", listOf("حديقة", "حديقه", "منتزه", "متنزه", "شجر", "عشب")),
        Info("kitchen", "مطبخ", listOf("مطبخ", "أكل", "اكل", "ياكل", "فطور", "غدا", "عشا", "طبخ")),
        Info("living", "غرفة جلوس", listOf("صالة", "صاله", "هول", "تلفزيون", "كنبة", "قنفة", "بيت", "البيت")),
        Info("market", "سوق", listOf("سوق", "السوق", "دكان", "محل", "خضرة", "فواكه")),
        Info("desert", "صحراء", listOf("صحراء", "صحرا", "رمل", "جمل", "بادية")),
        Info("beach", "بحر", listOf("بحر", "البحر", "شاطئ", "شط", "سباحة", "موج")),
        Info("mountains", "جبال", listOf("جبل", "جبال", "قلعة", "قلعه", "تل")),
        Info("city_night", "مدينة ليلاً", listOf("مدينة", "مدينه", "عمارات", "بنايات")),
        Info("studio", "استوديو مرسام", listOf("استوديو", "مرسم", "رسام", "لوحة رسم")),
        Info("plain", "خلفية سادة", listOf("سادة", "ساده", "فارغة"))
    )

    fun info(id: String) = ALL.firstOrNull { it.id == id } ?: ALL.last()

    fun palette(t: TimeOfDay): Map<String, Int> {
        val day = mapOf(
            "sky" to 0xFF8FD0F0, "sky2" to 0xFFC9ECFA, "cloud" to 0xFFFFFFFF, "sun" to 0xFFFFD45C,
            "grass" to 0xFF7CC459, "grass2" to 0xFF5FA845, "tree" to 0xFF4E9B47, "tree2" to 0xFF3B7E38, "trunk" to 0xFF8A5A3B,
            "road" to 0xFF6E6F76, "walk" to 0xFFC7C2B5, "mark" to 0xFFF2F0E6, "wall" to 0xFFF3DDB6, "wall2" to 0xFFE6C796, "wall3" to 0xFFD9A86C,
            "floor" to 0xFFC79A6B, "floor2" to 0xFFB5865A, "wood" to 0xFFA8743F, "wood2" to 0xFF8A5C30, "window" to 0xFFBEE6F7, "frame" to 0xFFFFFFFF,
            "red" to 0xFFD9534F, "blue" to 0xFF4F7FD9, "green" to 0xFF3E9B5B, "yellow" to 0xFFF2C94C, "orange" to 0xFFF08A3C, "purple" to 0xFF8A5FBF,
            "board" to 0xFF2F5D4A, "chalk" to 0xFFEDEDE4, "metal" to 0xFF9AA3AE, "sand" to 0xFFF0D08C, "sand2" to 0xFFE0B868, "sea" to 0xFF3FA9D6, "sea2" to 0xFF2E86B8,
            "rock" to 0xFF9C8B7A, "rock2" to 0xFF7F6F60, "snow" to 0xFFFFFFFF, "lamp" to 0xFFFFE9A6, "bldg" to 0xFF7F8DA6, "bldg2" to 0xFF5F6C85,
            "fabric" to 0xFF5E7FC2, "fabric2" to 0xFFE9EEF7, "rug" to 0xFFB2503E, "dark" to 0xFF3A3A44, "paper" to 0xFFFDFBF6, "plain" to 0xFFE9E1D2
        ).mapValues { it.value.toInt() }
        return when (t) {
            TimeOfDay.DAY -> day
            TimeOfDay.SUNSET -> day + mapOf("sky" to 0xFFF29A6B, "sky2" to 0xFFF8D28A, "sun" to 0xFFFF7A45, "cloud" to 0xFFFFE1C4,
                "window" to 0xFFF6C08E, "grass" to 0xFF8BAE55, "grass2" to 0xFF6F9444, "sea" to 0xFFD9845E, "sea2" to 0xFFB8684A).mapValues { it.value.toInt() }
            TimeOfDay.NIGHT -> day + mapOf("sky" to 0xFF1E2350, "sky2" to 0xFF33397A, "sun" to 0xFFF4F1D0, "cloud" to 0xFF4A507F,
                "window" to 0xFF2C3366, "grass" to 0xFF2F5B3A, "grass2" to 0xFF244A2E, "tree" to 0xFF234A2E, "tree2" to 0xFF1B3A24, "road" to 0xFF3A3B45,
                "walk" to 0xFF6B6A66, "wall" to 0xFFB8A587, "wall2" to 0xFFA08C6C, "floor" to 0xFF8C6A4A, "sea" to 0xFF1E3D6B, "sea2" to 0xFF162E52,
                "sand" to 0xFFA8925E, "bldg" to 0xFF3B4466, "bldg2" to 0xFF2C3350, "lamp" to 0xFFFFE08A).mapValues { it.value.toInt() }
        }
    }

    fun build(id: String, w: Float, h: Float, t: TimeOfDay = TimeOfDay.DAY, seed: Long = 11L): Backdrop {
        val b = Builder(w, h, Rng(seed + id.hashCode()), t)
        when (id) {
            "bedroom" -> b.bedroom(); "street" -> b.street(); "school" -> b.school(); "classroom" -> b.classroom(); "park" -> b.park()
            "kitchen" -> b.kitchen(); "living" -> b.living(); "market" -> b.market(); "desert" -> b.desert(); "beach" -> b.beach()
            "mountains" -> b.mountains(); "city_night" -> b.cityNight(); "studio" -> b.studio(); else -> b.plain()
        }
        return Backdrop(id, info(id).ar, w, h, b.horizon, b.ground, b.out, b.anchors, palette(if (id == "city_night") TimeOfDay.NIGHT else t))
    }

    /** أداة البناء: تحفظ العناصر ونقاط الارتكاز، وتعرف خط الأفق ونقطة التلاشي للمنظور. */
    private class Builder(val w: Float, val h: Float, val rng: Rng, val t: TimeOfDay) {
        val out = ArrayList<Prim>()
        val anchors = HashMap<String, P>()
        var horizon = h * 0.45f
        var ground = h * 0.86f
        val lw = max(3f, h / 220f)

        fun shape(c: List<Cmd>, fill: String?, stroke: String? = "line", width: Float = lw, part: String = "bg", kind: Kind = Kind.SHAPE) { out += Prim(c, fill, stroke, width, part, kind) }
        fun rect(x: Float, y: Float, ww: Float, hh: Float, fill: String, stroke: String? = "line", part: String = "bg") = shape(Path.polygon(listOf(P(x, y), P(x + ww, y), P(x + ww, y + hh), P(x, y + hh))), fill, stroke, lw, part)
        fun rrect(cx: Float, cy: Float, ww: Float, hh: Float, r: Float, fill: String, stroke: String? = "line", part: String = "bg") = shape(Path.roundRect(cx, cy, ww, hh, r), fill, stroke, lw, part)
        fun poly(pts: List<P>, fill: String?, stroke: String? = "line", part: String = "bg") = shape(Path.polygon(pts), fill, stroke, lw, part)
        fun line(pts: List<P>, stroke: String = "line", width: Float = lw, kind: Kind = Kind.DETAIL) { out += Prim(Path.smooth(pts), null, stroke, width, "bgLine", kind) }
        fun construct(pts: List<P>) { out += Prim(Path.polygon(pts, closed = false), null, "sketch", lw * 0.6f, "construct", Kind.CONSTRUCTION) }
        fun ell(cx: Float, cy: Float, rx: Float, ry: Float, fill: String, stroke: String? = "line") = shape(Path.ellipse(cx, cy, rx, ry), fill, stroke)

        /** خطوط المنظور (تظهر في السكتش): من نقطة التلاشي إلى أطراف الأرض. */
        fun perspectiveGuides(vp: P) { for (i in 0..8) construct(listOf(vp, P(w * i / 8f, h))); construct(listOf(P(0f, vp.y), P(w, vp.y))) }

        fun sky() {
            rect(0f, 0f, w, horizon + 2f, "sky", null)
            rect(0f, horizon * 0.55f, w, horizon * 0.45f + 2f, "sky2", null)
            if (t == TimeOfDay.NIGHT) {
                ell(w * 0.82f, h * 0.14f, h * 0.06f, h * 0.06f, "sun")
                repeat(40) { val x = rng.next() * w; val y = rng.next() * horizon * 0.9f; shape(Path.circle(P(x, y), lw * 0.6f), "cloud", null) }
            } else ell(w * 0.82f, h * 0.14f, h * 0.07f, h * 0.07f, "sun")
            repeat(3) { cloud(w * (0.12f + 0.3f * it) + rng.range(-40f, 40f), h * (0.1f + 0.06f * (it % 2)), h * 0.05f) }
        }

        fun cloud(x: Float, y: Float, r: Float) {
            val pts = listOf(P(x - r * 2, y + r * 0.5f), P(x - r * 1.6f, y - r * 0.3f), P(x - r * 0.6f, y - r * 0.9f), P(x + r * 0.5f, y - r * 1.1f), P(x + r * 1.5f, y - r * 0.4f), P(x + r * 2.1f, y + r * 0.5f))
            shape(Path.smooth(pts, closed = true, tension = 1.2f), "cloud", "line", lw * 0.8f)
        }

        fun tree(x: Float, base: Float, s: Float) {
            rect(x - s * 0.08f, base - s * 0.55f, s * 0.16f, s * 0.55f, "trunk")
            val c = P(x, base - s * 0.85f)
            shape(Path.smooth(listOf(c + P(-s * 0.5f, s * 0.2f), c + P(-s * 0.55f, -s * 0.25f), c + P(-s * 0.2f, -s * 0.55f), c + P(s * 0.25f, -s * 0.5f), c + P(s * 0.55f, -s * 0.15f), c + P(s * 0.45f, s * 0.25f)), closed = true, tension = 1.1f), "tree")
            shape(Path.smooth(listOf(c + P(s * 0.05f, s * 0.15f), c + P(s * 0.4f, -s * 0.05f), c + P(s * 0.38f, s * 0.22f)), closed = true), "tree2", null, kind = Kind.SHADE)
        }

        fun palm(x: Float, base: Float, s: Float) {
            val top = P(x + s * 0.08f, base - s)
            shape(Path.capsule(P(x, base), top, s * 0.06f, s * 0.04f), "trunk")
            for (a in listOf(-160f, -120f, -60f, -20f, 20f)) {
                val d = P(1f, 0f).rot(a)
                val tip = top + d * (s * 0.45f) + P(0f, s * 0.12f)
                shape(Path.smooth(listOf(top, top + d * (s * 0.25f) + P(0f, -s * 0.06f), tip, top + d * (s * 0.2f) + P(0f, s * 0.04f)), closed = true), "tree")
            }
        }

        fun window(x: Float, y: Float, ww: Float, hh: Float) {
            rect(x - lw, y - lw, ww + 2 * lw, hh + 2 * lw, "frame")
            rect(x, y, ww, hh, "window")
            line(listOf(P(x + ww / 2, y), P(x + ww / 2, y + hh)), width = lw * 0.8f)
            line(listOf(P(x, y + hh / 2), P(x + ww, y + hh / 2)), width = lw * 0.8f)
            line(listOf(P(x + ww * 0.12f, y + hh * 0.3f), P(x + ww * 0.3f, y + hh * 0.12f)), "highlight", lw * 1.2f, Kind.HIGHLIGHT)
        }

        /** غرفة داخلية بمنظور نقطة واحدة: جدار خلفي، جداران جانبيان، أرضية وسقف. */
        fun room(wallTok: String = "wall", floorTok: String = "floor") {
            horizon = h * 0.5f; ground = h * 0.88f
            val vp = P(w * 0.5f, horizon)
            val bl = P(w * 0.18f, h * 0.68f); val br = P(w * 0.82f, h * 0.68f)
            val tl = P(w * 0.18f, h * 0.08f); val tr = P(w * 0.82f, h * 0.08f)
            perspectiveGuides(vp)
            rect(0f, 0f, w, h, "wall2", null)
            poly(listOf(tl, tr, br, bl), wallTok)                       // الجدار الخلفي
            poly(listOf(P(0f, h), bl, br, P(w, h)), floorTok)            // الأرضية
            poly(listOf(P(0f, 0f), tl, bl, P(0f, h)), "wall2")           // الجدار الأيسر
            poly(listOf(P(w, 0f), tr, br, P(w, h)), "wall2")             // الجدار الأيمن
            for (i in 1..6) line(listOf(P(bl.x + (br.x - bl.x) * i / 7f, bl.y), P(w * i / 7f - w * 0.05f + (i - 3.5f) * w * 0.12f, h)), "floor2", lw * 0.7f)
            rect(0f, bl.y - lw, w, lw * 0.0f + 1f, floorTok, null)
            anchors["floorBack"] = P(w * 0.5f, bl.y); anchors["vp"] = vp
        }

        // ------------------------------------------------------------------ المشاهد

        fun plain() { horizon = h * 0.8f; ground = h * 0.86f; rect(0f, 0f, w, h, "plain", null); line(listOf(P(0f, ground + 6f), P(w, ground + 6f)), "wall3", lw * 0.6f) }

        fun bedroom() {
            room("wall", "floor")
            window(w * 0.56f, h * 0.17f, w * 0.18f, h * 0.24f)
            rrect(w * 0.36f, h * 0.27f, w * 0.1f, h * 0.15f, 6f, "yellow")        // ملصق
            ell(w * 0.36f, h * 0.27f, w * 0.025f, w * 0.025f, "orange")
            // السرير (سرير واحد فقط)، وطاولة جانبية بمنبه
            val bx = w * 0.1f; val by = h * 0.62f; val bw = w * 0.42f; val bh = h * 0.1f
            rect(bx - w * 0.02f, by - h * 0.16f, w * 0.03f, h * 0.27f, "wood2")
            rrect(bx + bw / 2, by + bh * 0.5f, bw, bh * 1.2f, 16f, "wood")
            rrect(bx + bw / 2, by, bw, bh * 0.7f, 20f, "fabric2")
            rrect(bx + bw * 0.6f, by + bh * 0.05f, bw * 0.75f, bh * 0.75f, 22f, "fabric")
            rrect(bx + bw * 0.12f, by - bh * 0.2f, bw * 0.18f, bh * 0.5f, 18f, "paper")
            anchors["bed"] = P(bx + bw * 0.5f, by + bh * 0.2f); anchors["bedHead"] = P(bx + bw * 0.12f, by - bh * 0.2f)
            rect(w * 0.55f, h * 0.6f, w * 0.08f, h * 0.12f, "wood")
            ell(w * 0.59f, h * 0.575f, w * 0.022f, w * 0.022f, "red"); ell(w * 0.59f, h * 0.575f, w * 0.015f, w * 0.015f, "paper")
            line(listOf(P(w * 0.59f, h * 0.575f), P(w * 0.59f, h * 0.565f)), width = lw * 0.7f)
            anchors["clock"] = P(w * 0.59f, h * 0.575f)
            rrect(w * 0.72f, h * 0.83f, w * 0.3f, h * 0.06f, 30f, "rug")
            anchors["door"] = P(w * 0.92f, h * 0.6f)
        }

        fun street() {
            horizon = h * 0.52f; ground = h * 0.9f
            sky()
            val vp = P(w * 0.5f, horizon)
            perspectiveGuides(vp)
            // صف بيوت بسقوف مستوية وشرفات
            var x = -w * 0.02f
            var k = 0
            while (x < w) {
                val bw = w * rng.range(0.14f, 0.2f); val bh = h * rng.range(0.28f, 0.38f)
                val tok = listOf("wall", "wall2", "wall3")[k % 3]
                val top = horizon + h * 0.08f - bh
                rect(x, top, bw, bh, tok)
                rect(x - lw, top - h * 0.02f, bw + 2 * lw, h * 0.02f, "wood2")
                window(x + bw * 0.15f, top + bh * 0.18f, bw * 0.25f, bh * 0.22f)
                window(x + bw * 0.6f, top + bh * 0.18f, bw * 0.25f, bh * 0.22f)
                if (k % 2 == 0) { rect(x + bw * 0.38f, top + bh * 0.55f, bw * 0.24f, bh * 0.45f, "wood"); ell(x + bw * 0.57f, top + bh * 0.78f, lw, lw, "yellow") }
                else rect(x + bw * 0.1f, top + bh * 0.48f, bw * 0.8f, bh * 0.06f, "metal")
                x += bw; k++
            }
            rect(0f, horizon + h * 0.08f, w, h * 0.12f, "walk")
            poly(listOf(P(0f, horizon + h * 0.2f), P(w, horizon + h * 0.2f), P(w, h), P(0f, h)), "road")
            for (i in 0..6) rect(w * i / 6f - w * 0.04f, h * 0.83f, w * 0.08f, h * 0.012f, "mark", null)
            rect(0f, horizon + h * 0.19f, w, h * 0.018f, "metal")
            palm(w * 0.08f, horizon + h * 0.14f, h * 0.42f)
            palm(w * 0.88f, horizon + h * 0.14f, h * 0.4f)
            rect(w * 0.7f, horizon - h * 0.2f, w * 0.008f, h * 0.34f, "metal"); ell(w * 0.704f, horizon - h * 0.21f, w * 0.018f, h * 0.012f, "lamp")
            ground = horizon + h * 0.17f
            anchors["left"] = P(w * 0.1f, ground); anchors["right"] = P(w * 0.9f, ground)
        }

        fun school() {
            horizon = h * 0.55f; ground = h * 0.9f
            sky()
            rect(0f, horizon - h * 0.28f, w, h * 0.36f, "wall2")
            for (i in 0 until 10) rect(i * w / 10f, horizon - h * 0.28f, w / 10f, h * 0.03f, "wall3")
            rect(w * 0.34f, horizon - h * 0.42f, w * 0.32f, h * 0.12f, "blue")
            out += Prim(emptyList(), null, null, 0f, "sign")
            anchors["sign"] = P(w * 0.5f, horizon - h * 0.36f)
            // البوابة الحديدية
            rect(w * 0.36f, horizon - h * 0.25f, w * 0.28f, h * 0.33f, "metal")
            for (i in 0..8) line(listOf(P(w * (0.37f + i * 0.0325f), horizon - h * 0.24f), P(w * (0.37f + i * 0.0325f), horizon + h * 0.07f)), "dark", lw * 1.4f)
            line(listOf(P(w * 0.5f, horizon - h * 0.25f), P(w * 0.5f, horizon + h * 0.08f)), "line", lw * 1.5f)
            // العلم
            rect(w * 0.82f, horizon - h * 0.45f, w * 0.006f, h * 0.45f, "metal")
            rect(w * 0.826f, horizon - h * 0.45f, w * 0.07f, h * 0.025f, "red"); rect(w * 0.826f, horizon - h * 0.425f, w * 0.07f, h * 0.025f, "paper"); rect(w * 0.826f, horizon - h * 0.4f, w * 0.07f, h * 0.025f, "dark")
            tree(w * 0.12f, horizon + h * 0.08f, h * 0.35f)
            rect(0f, horizon + h * 0.08f, w, h - horizon, "walk")
            for (i in 0..10) line(listOf(P(w * i / 10f, horizon + h * 0.08f), P(w * i / 10f + (i - 5) * w * 0.03f, h)), "wall3", lw * 0.6f)
            ground = h * 0.88f
            anchors["gate"] = P(w * 0.5f, horizon + h * 0.08f)
        }

        fun classroom() {
            room("wall", "floor")
            rect(w * 0.26f, h * 0.14f, w * 0.48f, h * 0.24f, "board")
            rect(w * 0.26f, h * 0.38f, w * 0.48f, h * 0.012f, "wood2")
            line(listOf(P(w * 0.32f, h * 0.22f), P(w * 0.42f, h * 0.2f), P(w * 0.52f, h * 0.23f)), "chalk", lw * 0.8f)
            line(listOf(P(w * 0.34f, h * 0.3f), P(w * 0.6f, h * 0.29f)), "chalk", lw * 0.8f)
            window(w * 0.05f, h * 0.18f, w * 0.08f, h * 0.22f)
            // صفوف الرحلات بالمنظور
            for (row in 0..1) for (col in 0..2) {
                val cx = w * (0.28f + col * 0.22f) + (col - 1) * row * w * 0.05f
                val cy = h * (0.72f + row * 0.11f)
                val s = 1f + row * 0.25f
                rect(cx - w * 0.07f * s, cy - h * 0.03f * s, w * 0.14f * s, h * 0.025f * s, "wood")
                rect(cx - w * 0.06f * s, cy - h * 0.005f * s, w * 0.012f * s, h * 0.06f * s, "wood2")
                rect(cx + w * 0.048f * s, cy - h * 0.005f * s, w * 0.012f * s, h * 0.06f * s, "wood2")
            }
            rect(w * 0.76f, h * 0.6f, w * 0.14f, h * 0.08f, "wood")
            anchors["teacher"] = P(w * 0.8f, h * 0.68f); anchors["board"] = P(w * 0.5f, h * 0.26f)
        }

        fun park() {
            horizon = h * 0.48f; ground = h * 0.9f
            sky()
            shape(Path.smooth(listOf(P(0f, horizon + 20f), P(w * 0.3f, horizon - h * 0.06f), P(w * 0.6f, horizon + 10f), P(w, horizon - h * 0.05f), P(w, h), P(0f, h)), closed = true, tension = 0.6f), "grass2")
            rect(0f, horizon + h * 0.05f, w, h, "grass", null)
            line(listOf(P(0f, horizon + h * 0.05f), P(w, horizon + h * 0.05f)), "grass2", lw)
            shape(Path.smooth(listOf(P(w * 0.45f, horizon + h * 0.05f), P(w * 0.55f, horizon + h * 0.05f), P(w * 0.8f, h), P(w * 0.2f, h)), closed = true, tension = 0.3f), "walk")
            tree(w * 0.12f, horizon + h * 0.12f, h * 0.4f); tree(w * 0.86f, horizon + h * 0.1f, h * 0.45f); tree(w * 0.68f, horizon + h * 0.04f, h * 0.25f)
            // مصطبة
            rect(w * 0.16f, h * 0.7f, w * 0.18f, h * 0.025f, "wood"); rect(w * 0.16f, h * 0.65f, w * 0.18f, h * 0.025f, "wood")
            rect(w * 0.17f, h * 0.725f, w * 0.012f, h * 0.06f, "dark"); rect(w * 0.32f, h * 0.725f, w * 0.012f, h * 0.06f, "dark")
            anchors["bench"] = P(w * 0.25f, h * 0.7f)
            repeat(14) { val x = rng.next() * w; val y = horizon + h * 0.1f + rng.next() * h * 0.4f; ell(x, y, lw * 1.4f, lw * 1.4f, listOf("red", "yellow", "paper")[it % 3], null) }
        }

        fun kitchen() {
            room("wall", "floor")
            for (i in 0 until 12) for (j in 0 until 4) rect(w * (0.18f + i * 0.053f), h * (0.32f + j * 0.06f), w * 0.053f, h * 0.06f, if ((i + j) % 2 == 0) "paper" else "fabric2", "wall3")
            rect(w * 0.18f, h * 0.48f, w * 0.64f, h * 0.2f, "wood")
            rect(w * 0.18f, h * 0.47f, w * 0.64f, h * 0.02f, "metal")
            rect(w * 0.66f, h * 0.12f, w * 0.14f, h * 0.56f, "paper")
            line(listOf(P(w * 0.66f, h * 0.3f), P(w * 0.8f, h * 0.3f)))
            window(w * 0.3f, h * 0.12f, w * 0.16f, h * 0.17f)
            // طاولة أكل وكرسيان
            rrect(w * 0.48f, h * 0.78f, w * 0.34f, h * 0.035f, 8f, "wood")
            rect(w * 0.33f, h * 0.795f, w * 0.015f, h * 0.12f, "wood2"); rect(w * 0.62f, h * 0.795f, w * 0.015f, h * 0.12f, "wood2")
            ell(w * 0.44f, h * 0.755f, w * 0.04f, h * 0.012f, "paper"); ell(w * 0.53f, h * 0.755f, w * 0.04f, h * 0.012f, "paper")
            anchors["table"] = P(w * 0.48f, h * 0.78f); anchors["seatL"] = P(w * 0.28f, h * 0.92f); anchors["seatR"] = P(w * 0.7f, h * 0.92f)
        }

        fun living() {
            room("wall", "floor")
            rrect(w * 0.5f, h * 0.84f, w * 0.56f, h * 0.08f, 40f, "rug")
            rect(w * 0.6f, h * 0.24f, w * 0.18f, h * 0.13f, "dark"); rect(w * 0.615f, h * 0.25f, w * 0.15f, h * 0.11f, "sky2")
            rect(w * 0.58f, h * 0.5f, w * 0.22f, h * 0.12f, "wood")
            rrect(w * 0.3f, h * 0.6f, w * 0.3f, h * 0.16f, 24f, "fabric")
            rrect(w * 0.3f, h * 0.52f, w * 0.3f, h * 0.06f, 20f, "fabric")
            window(w * 0.22f, h * 0.14f, w * 0.14f, h * 0.2f)
            anchors["sofa"] = P(w * 0.3f, h * 0.6f)
        }

        fun market() {
            horizon = h * 0.5f; ground = h * 0.9f
            sky()
            rect(0f, horizon - h * 0.2f, w, h * 0.28f, "wall2")
            val n = 4
            for (i in 0 until n) {
                val x = w * (0.03f + i * 0.245f); val sw = w * 0.22f
                val c = listOf("red", "green", "blue", "orange")[i]
                for (j in 0 until 6) poly(listOf(P(x + j * sw / 6, horizon - h * 0.22f), P(x + (j + 1) * sw / 6, horizon - h * 0.22f), P(x + (j + 1) * sw / 6, horizon - h * 0.14f), P(x + j * sw / 6, horizon - h * 0.12f)), if (j % 2 == 0) c else "paper")
                rect(x, horizon + h * 0.02f, sw, h * 0.1f, "wood")
                repeat(7) { ell(x + sw * (0.1f + it * 0.13f), horizon + h * 0.015f, w * 0.014f, w * 0.014f, listOf("red", "orange", "yellow", "green")[(it + i) % 4]) }
            }
            rect(0f, horizon + h * 0.12f, w, h, "walk")
            ground = h * 0.9f
        }

        fun desert() {
            horizon = h * 0.55f; ground = h * 0.9f
            sky()
            shape(Path.smooth(listOf(P(0f, horizon), P(w * 0.25f, horizon - h * 0.1f), P(w * 0.5f, horizon + h * 0.02f), P(w * 0.8f, horizon - h * 0.12f), P(w, horizon), P(w, h), P(0f, h)), closed = true, tension = 0.7f), "sand2")
            shape(Path.smooth(listOf(P(0f, horizon + h * 0.12f), P(w * 0.4f, horizon + h * 0.05f), P(w, horizon + h * 0.15f), P(w, h), P(0f, h)), closed = true, tension = 0.7f), "sand")
            for (cx in listOf(w * 0.15f, w * 0.78f)) { rect(cx, horizon - h * 0.05f, w * 0.02f, h * 0.2f, "tree"); rect(cx - w * 0.025f, horizon, w * 0.025f, h * 0.012f, "tree"); rect(cx - w * 0.025f, horizon - h * 0.06f, w * 0.01f, h * 0.06f, "tree") }
        }

        fun beach() {
            horizon = h * 0.45f; ground = h * 0.9f
            sky()
            rect(0f, horizon, w, h * 0.25f, "sea")
            for (i in 0..5) line(listOf(P(w * i / 5f - w * 0.05f, horizon + h * 0.08f), P(w * i / 5f + w * 0.05f, horizon + h * 0.07f)), "sea2", lw)
            shape(Path.smooth(listOf(P(0f, horizon + h * 0.22f), P(w * 0.5f, horizon + h * 0.18f), P(w, horizon + h * 0.24f), P(w, h), P(0f, h)), closed = true, tension = 0.5f), "sand")
            palm(w * 0.12f, h * 0.8f, h * 0.55f)
            rrect(w * 0.75f, h * 0.82f, w * 0.12f, h * 0.03f, 8f, "red")
            line(listOf(P(w * 0.75f, h * 0.82f), P(w * 0.75f, h * 0.6f)), "wood2", lw * 1.5f)
            shape(Path.smooth(listOf(P(w * 0.65f, h * 0.62f), P(w * 0.75f, h * 0.52f), P(w * 0.85f, h * 0.62f)), closed = true), "yellow")
        }

        fun mountains() {
            horizon = h * 0.6f; ground = h * 0.9f
            sky()
            poly(listOf(P(-w * 0.1f, horizon + 10f), P(w * 0.2f, h * 0.18f), P(w * 0.5f, horizon + 10f)), "rock")
            poly(listOf(P(w * 0.3f, horizon + 10f), P(w * 0.62f, h * 0.1f), P(w * 1.0f, horizon + 10f)), "rock2")
            poly(listOf(P(w * 0.55f, h * 0.2f), P(w * 0.62f, h * 0.1f), P(w * 0.69f, h * 0.2f), P(w * 0.64f, h * 0.18f), P(w * 0.6f, h * 0.22f)), "snow")
            // قلعة على قمة الجبل
            rect(w * 0.16f, h * 0.12f, w * 0.08f, h * 0.08f, "wall3"); for (i in 0..3) rect(w * (0.16f + i * 0.022f), h * 0.105f, w * 0.012f, h * 0.018f, "wall3")
            shape(Path.smooth(listOf(P(0f, horizon), P(w * 0.4f, horizon - h * 0.04f), P(w, horizon + 4f), P(w, h), P(0f, h)), closed = true, tension = 0.5f), "grass")
            tree(w * 0.8f, h * 0.78f, h * 0.3f)
        }

        fun cityNight() {
            horizon = h * 0.62f; ground = h * 0.9f
            rect(0f, 0f, w, horizon, "sky", null); rect(0f, horizon * 0.5f, w, horizon * 0.5f, "sky2", null)
            ell(w * 0.8f, h * 0.13f, h * 0.055f, h * 0.055f, "sun")
            repeat(50) { shape(Path.circle(P(rng.next() * w, rng.next() * horizon * 0.7f), lw * 0.5f), "cloud", null) }
            var x = 0f
            while (x < w) {
                val bw = w * rng.range(0.07f, 0.13f); val bh = h * rng.range(0.25f, 0.5f)
                rect(x, horizon - bh, bw, bh + 4f, if (rng.next() > 0.5f) "bldg" else "bldg2")
                var yy = horizon - bh + h * 0.03f
                while (yy < horizon - h * 0.03f) { var xx = x + bw * 0.15f; while (xx < x + bw * 0.8f) { if (rng.next() > 0.35f) rect(xx, yy, bw * 0.14f, h * 0.02f, "lamp", null); xx += bw * 0.25f }; yy += h * 0.045f }
                x += bw
            }
            rect(0f, horizon, w, h, "road")
            for (i in 0..6) rect(w * i / 6f, h * 0.8f, w * 0.07f, h * 0.01f, "mark", null)
        }

        fun studio() {
            room("wall", "floor")
            window(w * 0.22f, h * 0.14f, w * 0.16f, h * 0.24f)
            // حامل رسم وطاولة رسام
            poly(listOf(P(w * 0.62f, h * 0.2f), P(w * 0.78f, h * 0.2f), P(w * 0.78f, h * 0.42f), P(w * 0.62f, h * 0.42f)), "paper")
            line(listOf(P(w * 0.65f, h * 0.36f), P(w * 0.69f, h * 0.27f), P(w * 0.74f, h * 0.33f)), "blue", lw)
            ell(w * 0.71f, h * 0.26f, w * 0.015f, w * 0.015f, "yellow")
            line(listOf(P(w * 0.66f, h * 0.42f), P(w * 0.63f, h * 0.68f)), "wood2", lw * 2f); line(listOf(P(w * 0.74f, h * 0.42f), P(w * 0.77f, h * 0.68f)), "wood2", lw * 2f)
            rect(w * 0.3f, h * 0.58f, w * 0.22f, h * 0.03f, "wood"); rect(w * 0.31f, h * 0.61f, w * 0.012f, h * 0.09f, "wood2"); rect(w * 0.5f, h * 0.61f, w * 0.012f, h * 0.09f, "wood2")
            listOf("red", "yellow", "blue", "green").forEachIndexed { i, c -> ell(w * (0.34f + i * 0.04f), h * 0.57f, w * 0.012f, h * 0.008f, c) }
            anchors["easel"] = P(w * 0.7f, h * 0.68f); anchors["desk"] = P(w * 0.41f, h * 0.58f)
        }
    }

    fun inks(b: Backdrop, level: Level, xf: Xf = Xf.ID): List<Ink> = Look.resolve(b.prims.filter { it.cmds.isNotEmpty() }.map { it.map(xf) }, level, b::color, 99L)

    /** يقترح خلفية من كلمات النص. */
    fun guess(text: String): String? {
        var best: String? = null; var score = 0
        for (i in ALL) { val s = i.words.count { text.contains(it) }; if (s > score) { score = s; best = i.id } }
        return best
    }

    @Suppress("unused") private fun clamp(v: Float, a: Float, b: Float) = min(max(v, a), b)
}
