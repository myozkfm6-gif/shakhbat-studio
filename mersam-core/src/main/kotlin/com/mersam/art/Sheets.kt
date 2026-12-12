package com.mersam.art

/**
 * أوراق الشخصية (مراجع الإنتاج): ورقة الدوران، التعابير، الوضعيات، أشكال الفم، الأيادي، ومستويات الرسم.
 * يستخدمها مكاري مرجعاً ثابتاً طوال الإنتاج، وتُحفظ صوراً في مكتبة الشخصيات.
 */
object Sheets {
    private const val PAPER = 0xFFF7F3EA.toInt()
    private const val INK = 0xFF2A2A2A.toInt()
    private const val MUTED = 0xFF7B7468.toInt()

    class Cell(val title: String, val pose: Pose, val face: Face, val level: Level = Level.FINAL)

    /** شبكة خلايا لشخصية واحدة. */
    fun grid(spec: CharacterSpec, title: String, cells: List<Cell>, cols: Int, cellW: Int = 360, cellH: Int = 520, figPx: Float = 400f, colorOf: ((String) -> Int)? = null): Picture {
        val rows = (cells.size + cols - 1) / cols
        val top = 90
        val w = cols * cellW
        val h = top + rows * cellH
        val inks = ArrayList<Ink>()
        val labels = ArrayList<Label>()
        labels += Label("${spec.nameAr} — $title", w / 2f, 58f, 38f, INK, bold = true)
        cells.forEachIndexed { i, cell ->
            val cx = (i % cols) * cellW + cellW / 2f
            val cy = top + (i / cols) * cellH
            val ground = cy + cellH - 70f
            val d = CharacterPainter.draw(spec, cell.pose, cell.face, furniture = true)
            var xf = Compose.place(spec, cx, ground, figPx)
            // ملاءمة الخلية: تصغير ما يخرج عنها (القفز، النوم) ثم التوسيط
            val b0 = Box.of(d.prims.map { it.map(xf) })
            if (b0 != null) {
                val k = minOf(1f, (cellH - 110f) / b0.h, (cellW - 30f) / b0.w)
                if (k < 1f) xf = Xf.sAt(k, k, P(cx, ground)) * xf
            }
            val b = Box.of(d.prims.map { it.map(xf) })
            if (b != null) xf = Xf.t(cx - b.cx, if (b.b > ground + 4f) ground - b.b else 0f) * xf
            inks += Compose.inks(d, cell.level, xf, colorOf)
            labels += Label(cell.title, cx, ground + 52f, 26f, MUTED)
        }
        return Picture(w, h, PAPER, inks, labels)
    }

    /** ورقة الدوران: أمام، ثلاثة أرباع، جانب، ثلاثة أرباع خلفية، خلف. نفس الهيكل ونفس الألوان. */
    fun turnaround(spec: CharacterSpec, colorOf: ((String) -> Int)? = null): Picture {
        val views = listOf(0f to "أمام", 40f to "ثلاثة أرباع", 90f to "جانب", 140f to "ثلاثة أرباع خلفي", 180f to "خلف")
        return grid(spec, "ورقة الدوران", views.map { (y, t) -> Cell(t, Poses.STAND.copy(yaw = y), Face(spec.signatureExpr)) }, cols = 5, colorOf = colorOf)
    }

    fun expressions(spec: CharacterSpec): Picture {
        val list = listOf(Expr.HAPPY, Expr.NEUTRAL, Expr.LAUGH, Expr.SAD, Expr.CRY, Expr.SURPRISED, Expr.SCARED, Expr.ANGRY, Expr.THINK, Expr.CONFUSED, Expr.WORRIED, Expr.SLEEPY)
        val cells = list.map { Cell(it.ar, Poses.STAND.copy(yaw = spec.signatureYaw * 0.5f), Face(it)) }
        return headGrid(spec, "التعابير", cells, cols = 6)
    }

    fun mouths(spec: CharacterSpec): Picture {
        val names = mapOf(Viseme.REST to "راحة", Viseme.A to "آ", Viseme.E to "إي", Viseme.I to "ي", Viseme.O to "أو", Viseme.U to "و", Viseme.MBP to "م ب", Viseme.FV to "ف", Viseme.L to "ل")
        val cells = names.map { (v, t) -> Cell(t, Poses.STAND, Face(Expr.NEUTRAL, viseme = v)) }
        return headGrid(spec, "أشكال الفم للكلام", cells, cols = 5)
    }

    /** خلايا مقربة على الرأس (التعابير والفم). */
    private fun headGrid(spec: CharacterSpec, title: String, cells: List<Cell>, cols: Int): Picture {
        val cellW = 300; val cellH = 330
        val rows = (cells.size + cols - 1) / cols
        val top = 90
        val w = cols * cellW; val h = top + rows * cellH
        val inks = ArrayList<Ink>(); val labels = ArrayList<Label>()
        labels += Label("${spec.nameAr} — $title", w / 2f, 58f, 38f, INK, bold = true)
        cells.forEachIndexed { i, cell ->
            val cx = (i % cols) * cellW + cellW / 2f
            val cy = top + (i / cols) * cellH + cellH / 2f - 20f
            val d = CharacterPainter.draw(spec, cell.pose, cell.face)
            val head = d.joints["head"]!!
            val s = 230f / (spec.headH * 1.45f)
            val xf = Xf.t(cx, cy) * Xf.s(s) * Xf.t(-head.x, -head.y)
            val headParts = d.prims.filter { it.part !in BODY }
            inks += Look.resolve(headParts.map { it.map(xf) }, Level.FINAL, spec::color, spec.seed)
            labels += Label(cell.title, cx, cy + cellH / 2f + 8f, 26f, MUTED)
        }
        return Picture(w, h, PAPER, inks, labels)
    }

    private val BODY = setOf("legR", "legL", "shoeR", "shoeL", "soleR", "soleL", "hips", "skirt", "shirt", "collar", "innerShirt", "jacketEdge", "tie", "shirtShade",
        "armR", "armL", "sleeveR", "sleeveL", "handR", "handL", "prop", "backpack", "strapL", "strapR", "groundShadow", "construct", "shortsR", "shortsL", "scarfTail")

    fun poses(spec: CharacterSpec): Picture {
        val y = spec.signatureYaw
        val cells = listOf(
            Cell("الوضعية المميزة", Poses.named(spec.signaturePose).copy(yaw = y), Face(spec.signatureExpr)),
            Cell("يمشي", Poses.WALK.at(0f).copy(yaw = 90f), Face(Expr.HAPPY)),
            Cell("يركض", Poses.RUN.at(0.33f).copy(yaw = 90f), Face(Expr.SURPRISED)),
            Cell("يقفز", Poses.JUMP.at(0.5f).copy(yaw = 20f), Face(Expr.LAUGH)),
            Cell("جالس", Poses.SIT.copy(yaw = 60f), Face(Expr.NEUTRAL)),
            Cell("يلوّح", Poses.WAVE_UP.copy(yaw = 15f), Face(Expr.HAPPY)),
            Cell("يفكر", Poses.THINK.copy(yaw = -20f), Face(Expr.THINK)),
            Cell("حزين", Poses.SAD.copy(yaw = 10f), Face(Expr.SAD)),
            Cell("يرقص", Poses.DANCE.at(0f).copy(yaw = 10f), Face(Expr.LAUGH)),
            Cell("يأشّر", Poses.POINT.copy(yaw = 60f), Face(Expr.NEUTRAL)),
            Cell("خائف", Poses.SCARED.copy(yaw = 10f), Face(Expr.SCARED)),
            Cell("نايم", Poses.SLEEP.copy(yaw = 90f), Face(Expr.SLEEP))
        )
        return grid(spec, "الوضعيات", cells, cols = 6)
    }

    /** مستويات الرسم الخمسة لنفس الوضعية: من السكتش إلى النهائي. */
    fun levels(spec: CharacterSpec): Picture {
        val pose = Poses.named(spec.signaturePose).copy(yaw = spec.signatureYaw)
        val cells = Level.values().map { Cell(it.ar, pose, Face(spec.signatureExpr), it) }
        return grid(spec, "مستويات الرسم", cells, cols = 5)
    }

    fun hands(spec: CharacterSpec): Picture {
        val shapes = listOf(HandShape.OPEN to "مفتوحة", HandShape.FIST to "قبضة", HandShape.POINT to "تأشير", HandShape.WAVE to "تلويح", HandShape.HOLD to "تمسك", HandShape.RELAX to "مرتخية")
        val cellW = 240; val cellH = 260; val top = 90
        val inks = ArrayList<Ink>(); val labels = ArrayList<Label>()
        val w = cellW * shapes.size
        labels += Label("${spec.nameAr} — الأيادي", w / 2f, 58f, 38f, INK, bold = true)
        shapes.forEachIndexed { i, (hs, t) ->
            val cx = i * cellW + cellW / 2f; val cy = top + 120f
            val s = 2.4f
            val (fills, details) = Shapes.hand(P(0f, -spec.handLen * 0.5f), P(0f, 1f), spec.handLen, hs, mirror = false)
            val xf = Xf.t(cx, cy) * Xf.s(s)
            val prims = fills.map { Prim(it, "skin", "line", spec.lineWeight * 0.85f, "hand") } + details.map { Prim(it, null, "line", spec.lineWeight * 0.6f, "hand", Kind.DETAIL) }
            inks += Look.resolve(prims.map { it.map(xf) }, Level.FLAT, spec::color)
            labels += Label(t, cx, top + cellH - 20f, 26f, MUTED)
        }
        return Picture(w, top + cellH, PAPER, inks, labels)
    }
}
