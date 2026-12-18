package com.shakhbat.agent

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * مفتش جودة الرسم للمحرك الأساسي: يفحص أوامر الرسم نفسها (قبل ما تنرسم) مو الصورة.
 * يكمّل الناقد البصري (Critic) الي يقارن اللقطة بالخطة. يرجع درجة 0..1 وملاحظات عربية يقدر الوكيل يصلحها.
 */
object DrawingInspector {
    data class Issue(val kind: String, val ar: String, val weight: Float)
    data class Report(val score: Float, val issues: List<Issue>, val strokes: Int, val fills: Int) {
        val ok get() = score >= 0.7f && issues.none { it.weight >= 0.3f }
        fun summaryAr() = if (issues.isEmpty()) "جودة الرسم: ممتازة" else "جودة الرسم ${(score * 100).toInt()}٪: " + issues.joinToString("؛ ") { it.ar }
    }

    private val COLOR_WORDS = Regex("لون|ألوان|الوان|لوّن|ملون|ملوّن|تلوين|color|colour|أحمر|احمر|أزرق|ازرق|أخضر|اخضر|أصفر|اصفر|برتقالي|بنفسجي|وردي|بني|ذهبي")

    /** هل اللون رمادي (رصاص/حبر) أو أبيض؟ ما يحسب تلوين. */
    private fun neutral(c: Int): Boolean {
        val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255
        return maxOf(r, g, b) - minOf(r, g, b) < 24
    }

    fun inspect(acts: List<Act>, user: String = ""): Report {
        val issues = ArrayList<Issue>()
        var brush: Act.Brush? = null
        val lines = ArrayList<Pair<Act.Line, Act.Brush?>>()
        var fills = 0; var colored = 0
        for (a in acts) when (a) {
            is Act.Brush -> brush = a
            is Act.Line -> lines += a to brush
            is Act.Ellipse -> Unit
            is Act.Fill -> { fills++; if (!neutral(a.color)) colored++ }
            is Act.FillEllipse -> { fills++; if (!neutral(a.color)) colored++ }
            else -> Unit
        }
        val strokes = lines.size + acts.count { it is Act.Ellipse }

        // 1) سكتش رفيع: القلم الرصاص لازم ≤5 بكسل
        val thick = lines.count { (_, b) -> b?.tool == "pencil" && b.size > BrushLibrary.SKETCH_MAX_PX }
        if (thick > 0) issues += Issue("sketch_width", "$thick خط سكتش أعرض من 5 بكسل (انقص الحجم)", 0.15f)

        // 2) لون بدون طلب
        if (colored > 0 && user.isNotBlank() && !COLOR_WORDS.containsMatchIn(user))
            issues += Issue("unrequested_color", "لونت $colored منطقة بدون ما ينطلب لون؛ خلي الرسم خطوط بس", 0.3f)

        // 3) خطوط مرتجفة: انعكاسات اتجاه كثيرة بين المقاطع المتتالية
        val shaky = lines.count { (l, _) -> shakiness(l.pts) > 0.35f }
        if (shaky > 0) issues += Issue("shaky", "$shaky خط مرتجف (زكزاك)؛ استعمل نقاط أقل على منحنى ناعم", (0.1f * shaky).coerceAtMost(0.35f))

        // 4) ضربات قصيرة مكسرة بدل خط واحد واثق
        val tiny = lines.count { (l, _) -> length(l.pts) < 12f }
        if (lines.size >= 5 && tiny > lines.size * 0.3f) issues += Issue("broken", "$tiny ضربة قصيرة مكسرة؛ ارسم الحد بخط واحد طويل", 0.2f)

        // 5) تكرار نفس الخط
        val dup = lines.size - lines.map { (l, _) -> l.pts.map { (x, y) -> (x / 4).toInt() to (y / 4).toInt() } }.distinct().size
        if (dup > 0) issues += Issue("duplicate", "$dup خط مكرر فوق نفسه", 0.1f)

        // 6) رسم ناقص: طلب رسم بس الخطوط قليلة جداً
        if (Regex("ارسم|أرسم|رسمة|سكتش|اسكتش").containsMatchIn(user) && strokes in 1..2 && fills == 0)
            issues += Issue("too_little", "الرسم ناقص ($strokes ضربة بس)", 0.25f)

        // 7) نقاط على حافة اللوحة بالضبط (كانت برا وانقصت)
        val clipped = lines.sumOf { (l, _) -> l.pts.count { (x, y) -> x <= 0f || y <= 0f || x >= 1000f || y >= 1000f } }
        if (clipped > 3) issues += Issue("clipped", "$clipped نقطة طالعة برا اللوحة", 0.1f)

        val score = (1f - issues.sumOf { it.weight.toDouble() }.toFloat()).coerceIn(0f, 1f)
        return Report(score, issues, strokes, fills)
    }

    private fun length(p: List<Pair<Float, Float>>) = p.zipWithNext().sumOf { (a, b) -> hypot((b.first - a.first).toDouble(), (b.second - a.second).toDouble()) }.toFloat()

    /** نسبة المنعطفات الحادة (>120°) بين المقاطع المتتالية. */
    fun shakiness(p: List<Pair<Float, Float>>): Float {
        if (p.size < 5) return 0f
        val segs = p.zipWithNext().filter { (a, b) -> a != b }
        if (segs.size < 4) return 0f
        var sharp = 0
        for (i in 1 until segs.size) {
            val (a0, a1) = segs[i - 1]; val (b0, b1) = segs[i]
            val t0 = atan2(a1.second - a0.second, a1.first - a0.first); val t1 = atan2(b1.second - b0.second, b1.first - b0.first)
            var d = abs(t1 - t0); if (d > Math.PI) d = (2 * Math.PI - d).toFloat()
            if (d > 2.1f) sharp++
        }
        return sharp / (segs.size - 1f)
    }
}
