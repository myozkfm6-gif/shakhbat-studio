package com.shakhbat.artist

import com.mersam.art.*
import kotlin.math.abs
import kotlin.math.max

/** رسم الشخصية وحدها على ورق فارغ (بلا خلفية)، بحجم اللوحة، متوسطة. */
object Solo {
    fun picture(spec: CharacterSpec, w: Int, h: Int, level: Level, pose: Pose = Poses.named(spec.signaturePose).copy(yaw = spec.signatureYaw), face: Face = Face(spec.signatureExpr)): Picture {
        val d = CharacterPainter.draw(spec, pose, face, furniture = true)
        var xf = Compose.place(spec, w / 2f, h * 0.9f, h * 0.78f)
        val b0 = Box.of(d.prims.map { it.map(xf) }) ?: return Picture(w, h, null, emptyList())
        val k = minOf(1f, (h * 0.86f) / b0.h, (w * 0.86f) / b0.w)
        if (k < 1f) xf = Xf.sAt(k, k, P(w / 2f, h * 0.9f)) * xf
        val b = Box.of(d.prims.map { it.map(xf) })!!
        xf = Xf.t(w / 2f - b.cx, h / 2f - b.cy) * xf
        return Picture(w, h, null, Compose.inks(d, level, xf))
    }
}

/**
 * مقيّم ثبات الشخصية بين الزوايا والتعابير: يرسم كل زاوية وتعبير من ملف الهوية نفسه ويقيس:
 *  1) الألوان: كل لون بالرسم لازم يكون من اللوحة المقفلة أو اللوحة المشتركة (لا لون مخترع).
 *  2) النسب: نسبة الرأس إلى الطول ثابتة بين الزوايا (فرق ≤ 8%).
 *  3) الأجزاء: الأجزاء المميزة (الشعر، الإكسسوارات) موجودة بكل زاوية يُفترض تظهر بيها.
 *  4) التعابير: حجم الرأس ما يتغير بين التعابير (فرق ≤ 5%) والوجه يتغير فعلاً.
 * النتيجة درجة 0..100 وقائمة مشاكل بالعربي. هذا فحص هندسي للبيانات، مو حكم ذوقي.
 */
object Consistency {
    data class View(val name: String, val ratio: Float, val headH: Float, val parts: Set<String>, val colors: Set<Int>, val faceSig: Int)
    data class Report(val score: Int, val issues: List<String>, val views: List<View>) {
        val ok get() = issues.isEmpty()
        fun ar(): String = if (ok) "فحص الثبات: $score/100 — الشخصية نفسها بكل الزوايا (${views.size} عرض) والألوان من اللوحة المقفلة."
            else "فحص الثبات: $score/100\n" + issues.joinToString("\n") { "• $it" }
    }

    private fun view(spec: CharacterSpec, name: String, pose: Pose, face: Face): View {
        val d = CharacterPainter.draw(spec, pose, face, furniture = false)
        val inks = Look.resolve(d.prims, Level.FLAT, spec::color, spec.seed)
        val colors = HashSet<Int>()
        inks.forEach { i -> i.fill?.let { colors += it }; i.stroke?.let { colors += it } }
        val face2 = d.prims.filter { it.part in FACE_PARTS }.sumOf { p -> p.cmds.size * 31 + p.part.hashCode() }
        return View(name, d.headBox.h / d.bounds.h, d.headBox.h, d.parts, colors, face2)
    }

    private val FACE_PARTS = setOf("mouth", "brow", "eye", "lid", "pupil", "tongue", "teeth", "tear")

    fun evaluate(spec: CharacterSpec): Report {
        val issues = ArrayList<String>()
        val allowed = HashSet<Int>().apply { addAll(spec.palette.values); addAll(Palette.COMMON.values) }
        val views = listOf(0f to "أمام", 40f to "ثلاثة أرباع", 90f to "جانب", 140f to "ثلاثة أرباع خلفي", 180f to "خلف")
            .map { (y, n) -> view(spec, n, Poses.STAND.copy(yaw = y), Face(spec.signatureExpr)) }
        val exprs = listOf(Expr.HAPPY, Expr.SAD, Expr.ANGRY, Expr.SURPRISED, Expr.LAUGH, Expr.SCARED)
            .map { e -> view(spec, "تعبير ${e.ar}", Poses.STAND.copy(yaw = spec.signatureYaw * 0.5f), Face(e)) }
        var penalty = 0
        for (v in views + exprs) {
            val bad = v.colors.filter { it !in allowed && (it or 0xFF000000.toInt()) !in allowed }
            if (bad.isNotEmpty()) { issues += "«${v.name}»: ألوان خارج اللوحة المقفلة ${bad.joinToString { "#%08X".format(it) }}"; penalty += 20 }
        }
        val base = views.first().ratio
        for (v in views.drop(1)) {
            val diff = abs(v.ratio - base) / base
            if (diff > 0.08f) { issues += "«${v.name}»: نسبة الرأس للطول تغيّرت ${"%.0f".format(diff * 100)}% عن الأمام"; penalty += 15 }
        }
        val needHair = spec.hair != HairStyle.BALD
        for (v in views) if (needHair && v.parts.none { it.startsWith("hair") || it == "hijab" || it == "beanie" || it == "fringe" }) { issues += "«${v.name}»: الشعر مفقود"; penalty += 15 }
        val accParts = mapOf(Accessory.BACKPACK to "backpack", Accessory.SCARF to "scarf", Accessory.ROUND_GLASSES to "glasses", Accessory.TIE to "tie", Accessory.MUSTACHE to "mustache")
        for ((acc, part) in accParts) if (acc in spec.accessories) {
            val seen = views.count { part in it.parts }
            if (seen == 0) { issues += "${Bible.ACC_AR[acc]} ما ظهرت بأي زاوية"; penalty += 10 }
        }
        val h0 = exprs.first().headH
        for (v in exprs.drop(1)) if (abs(v.headH - h0) / h0 > 0.05f) { issues += "«${v.name}»: حجم الرأس تغيّر بين التعابير"; penalty += 10 }
        if (exprs.map { it.faceSig }.toSet().size < max(2, exprs.size - 2)) { issues += "التعابير متشابهة: الوجه ما يتغير كفاية"; penalty += 10 }
        return Report((100 - penalty).coerceIn(0, 100), issues, views + exprs)
    }
}
