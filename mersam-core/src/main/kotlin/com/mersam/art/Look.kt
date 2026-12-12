package com.mersam.art

/**
 * مستويات الرسم الخمسة. يطلب المستخدم أي مستوى وحده («سكتش فقط»، «بدون تلوين»...).
 */
enum class Level(val ar: String) {
    ROUGH("سكتش أولي"),
    CLEAN("سكتش نظيف"),
    LINE_ART("خطوط نهائية"),
    FLAT("تلوين مسطح"),
    FINAL("رسم نهائي");

    val hasFill get() = this == FLAT || this == FINAL
}

/** حبر جاهز للرسم: مسار ولون تعبئة ولون خط بقيم ARGB. هذا ما يستلمه راسم أندرويد أو راسم الاختبارات. */
data class Ink(val cmds: List<Cmd>, val fill: Int?, val stroke: Int?, val width: Float, val part: String)

/**
 * يحول عناصر الرسم إلى حبر حسب المستوى وبألوان اللوحة المقفلة. لا يخترع لوناً: كل رمز يُحل من لوحة الشخصية
 * أو اللوحة المشتركة، وإلا فخطأ صريح (حماية Color Lock).
 */
object Look {
    fun resolve(prims: List<Prim>, level: Level, colorOf: (String) -> Int, seed: Long = 1L): List<Ink> {
        val out = ArrayList<Ink>(prims.size)
        val rng = Rng(seed)
        for (p in prims) {
            when (level) {
                Level.ROUGH -> {
                    if (p.kind == Kind.SHADE || p.kind == Kind.HIGHLIGHT) continue
                    if (p.kind == Kind.CONSTRUCTION) { out += Ink(p.cmds, null, colorOf(p.stroke ?: "sketch"), p.width, p.part); continue }
                    // خطوط سكتش متكررة مهتزة قليلاً فوق البناء
                    val c = colorOf("sketch")
                    out += Ink(jitter(p.cmds, rng, 3f), null, c, p.width.coerceAtMost(4f) * 0.55f + 1.2f, p.part)
                    if (p.kind == Kind.SHAPE) out += Ink(jitter(p.cmds, rng, 4.5f), null, withAlpha(c, 0.55f), 1.6f, p.part)
                }
                Level.CLEAN -> {
                    if (p.kind != Kind.SHAPE && p.kind != Kind.DETAIL) continue
                    if (p.stroke == null && p.fill != null) { if (p.part in TINY_FILLS) out += Ink(p.cmds, colorOf("clean"), null, 0f, p.part); continue }
                    // تعبئة بلون الورق تخفي الخطوط المختفية خلف الأجزاء الأمامية (رسم خطي نظيف بلا تداخل)
                    out += Ink(p.cmds, if (p.kind == Kind.SHAPE && p.fill != null) PAPER else null, colorOf("clean"), (p.width * 0.6f).coerceAtLeast(1.5f), p.part)
                }
                Level.LINE_ART -> {
                    if (p.kind != Kind.SHAPE && p.kind != Kind.DETAIL) continue
                    if (p.stroke == null && p.fill != null) { if (p.part in TINY_FILLS) out += Ink(p.cmds, colorOf("line"), null, 0f, p.part); continue }
                    val strokeTok = if (p.stroke == "line" || p.kind == Kind.SHAPE) "line" else p.stroke ?: "line"
                    out += Ink(p.cmds, if (p.kind == Kind.SHAPE && p.fill != null) PAPER else null, colorOf(strokeTok), p.width, p.part)
                }
                Level.FLAT, Level.FINAL -> {
                    if (p.kind == Kind.CONSTRUCTION) continue
                    if (level == Level.FLAT && (p.kind == Kind.SHADE || p.kind == Kind.HIGHLIGHT)) continue
                    val fill = p.fill?.let { withAlpha(colorOf(it), p.alpha) }
                    val stroke = p.stroke?.let { withAlpha(colorOf(it), p.alpha) }
                    out += Ink(p.cmds, fill, stroke, p.width, p.part)
                }
            }
        }
        return out
    }

    /** أجزاء صغيرة تبقى معبأة حتى في الخطوط (البؤبؤ). */
    private val TINY_FILLS = setOf("pupil", "iris")
    /** لون الورق في مستويي الخطوط. */
    const val PAPER = 0xFFFFFFFF.toInt()

    fun withAlpha(c: Int, a: Float): Int {
        if (a >= 0.999f) return c
        val base = (c ushr 24) and 0xFF
        val na = (base * a).toInt().coerceIn(0, 255)
        return (na shl 24) or (c and 0xFFFFFF)
    }

    private fun jitter(cmds: List<Cmd>, rng: Rng, amp: Float): List<Cmd> {
        fun j(p: P) = P(p.x + rng.range(-amp, amp), p.y + rng.range(-amp, amp))
        return cmds.map {
            when (it) {
                is Cmd.Move -> Cmd.Move(j(it.p)); is Cmd.Line -> Cmd.Line(j(it.p))
                is Cmd.Quad -> Cmd.Quad(j(it.c), j(it.p)); is Cmd.Cubic -> Cmd.Cubic(j(it.c1), j(it.c2), j(it.p)); Cmd.Close -> Cmd.Close
            }
        }
    }
}
