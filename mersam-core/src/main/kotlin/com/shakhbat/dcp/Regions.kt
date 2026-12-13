package com.shakhbat.dcp

import com.mersam.art.BrushPlan

/**
 * مناطق الرسمة: كل جزء (عين، شعر، قميص...) ينتمي لمنطقة، وكل منطقة تُرسم على طبقتها. هكذا يُعدَّل جزء واحد
 * («صلح العين») بمسح طبقته وإعادة أوامره فقط، ويبقى باقي الرسم كما هو.
 */
object Regions {
    val AR = linkedMapOf(
        "construct" to "سكتش البناء", "background" to "الخلفية", "shadow" to "الظل", "tail" to "الذيل", "limbs" to "الأطراف",
        "body" to "الجسم والملابس", "head" to "الرأس", "hair" to "الشعر", "face" to "ملامح الوجه", "eyes" to "العيون", "mouth" to "الفم",
        "props" to "الأغراض", "other" to "أخرى",
    )

    fun of(part: String): String = when {
        part in setOf("eye", "iris", "pupil", "lid", "glint", "white", "brow", "tear", "eye_white") -> "eyes"
        part in setOf("mouth", "teeth", "tongue", "beak") -> "mouth"
        part in setOf("nose", "blush", "dimple", "mustache", "glasses", "snout", "muzzle", "whisker", "cheek") -> "face"
        part in setOf("hair", "fringe", "ponytail", "beanie", "hijab", "mane", "crest") -> "hair"
        part in setOf("head", "ear", "neck", "ear_inner", "horn") -> "head"
        part in setOf("chest", "shirt", "collar", "tie", "scarf", "backpack", "pelvis", "hips", "pants", "skirt", "body", "belly", "spot", "fur", "shell", "wing",
            "facade", "roof", "door", "pane", "chimney", "trunk", "canopy", "petal", "center", "stem", "leaf", "wheel", "light", "apple") -> "body"
        part in setOf("skin", "arm", "leg", "hand", "foot", "paw", "shoes", "sole", "fin", "claw") -> "limbs"
        part == "tail" -> "tail"
        part == "shadow" || part == "highlight" -> "shadow"
        part.startsWith("prop") || part in setOf("bed", "book", "chair", "food", "mic", "pencil", "wood") -> "props"
        part == "construct" || part == "sketch" -> "construct"
        part.startsWith("bg") || part in setOf("sky", "ground", "sun", "moon", "cloud", "tree", "grass", "hill", "wall", "floor", "window", "house", "road", "star", "mountain", "water", "building") -> "background"
        else -> "other"
    }

    /** يفهم المنطقة المطلوب تعديلها من كلام المستخدم («صلح العين»، «غير لون الشعر»). [] إن لم تُذكر منطقة. */
    fun fromText(text: String): Set<String> {
        val t = text.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه')
        val out = LinkedHashSet<String>()
        if (Regex("عين|عيون|العين|بؤبؤ|حاجب|رمش").containsMatchIn(t)) out += "eyes"
        if (Regex("فم|ابتسام|ضحك|اسنان|لسان|منقار|شفا").containsMatchIn(t)) out += "mouth"
        if (Regex("انف|خد|شارب|نظار|خشم").containsMatchIn(t)) out += "face"
        if (Regex("وجه|ملامح|تعبير").containsMatchIn(t)) { out += "eyes"; out += "mouth"; out += "face" }
        if (Regex("شعر|غره|طاقيه|حجاب|عرف").containsMatchIn(t)) out += "hair"
        if (Regex("راس|اذن|رقبه|اذان").containsMatchIn(t)) out += "head"
        if (Regex("جسم|قميص|ملابس|بنطرون|بنطلون|تنوره|صدر|بطن|جناح|فرو").containsMatchIn(t)) out += "body"
        if (Regex("ايد|يد|رجل|رجول|ساق|ذراع|اطراف|كف|قدم|حذاء|قندره|مخلب").containsMatchIn(t)) out += "limbs"
        if (Regex("ذيل|ذيله").containsMatchIn(t)) out += "tail"
        if (Regex("خلفيه|سما|ارض|بيئه").containsMatchIn(t)) out += "background"
        if (Regex("ظل").containsMatchIn(t)) out += "shadow"
        return out
    }
}

/**
 * يحوّل خطة الفرشاة ([BrushPlan.Plan]) إلى مستند أوامر: طبقة سكتش أولاً، ثم لكل «مقطع» متتالٍ من نفس المنطقة طبقته
 * الخاصة بترتيب الرسمة من الخلف للأمام (فالذراع الخلفية تبقى خلف الجسم والأمامية أمامه)، ونقطة حفظ بعد كل مقطع.
 */
object FromPlan {
    /** أقصى عدد طبقات للرسمة الوحدة (1080² × 4 بايت ≈ 4.7 ميغا لكل طبقة). */
    const val MAX_LAYERS = 24

    fun build(plan: BrushPlan.Plan, taskId: String, documentId: String, sketchOnly: Boolean = false, inkHardness: Float = 0.9f, maxLayers: Int = MAX_LAYERS): Doc {
        val groups = ArrayList<Group>(); val ops = ArrayList<Op>()
        var seq = 0
        var lastBrush: Triple<String, Int, Float>? = null
        fun brush(g: String, tool: String, color: Int, size: Float, opacity: Float = 1f, hardness: Float = inkHardness) {
            val k = Triple(tool, color, size)
            if (k != lastBrush) { ops += Op.Brush(++seq, g, tool, color, size, opacity, hardness); lastBrush = k }
        }
        val W = plan.width.toFloat(); val H = plan.height.toFloat()
        fun cx(x: Float) = x.coerceIn(0f, W)
        fun cy(y: Float) = y.coerceIn(0f, H)
        fun stroke(g: String, s: BrushPlan.Stroke) {
            val pts = ArrayList<Pt>(s.points)
            var t = 0
            for (i in 0 until s.points) {
                if (i > 0) t += (kotlin.math.hypot(s.pts[i * 3] - s.pts[i * 3 - 3], s.pts[i * 3 + 1] - s.pts[i * 3 - 2]) / 0.6f).toInt() // ~0.6 بكسل/مللي ثانية
                pts += Pt(cx(s.pts[i * 3]), cy(s.pts[i * 3 + 1]), s.pts[i * 3 + 2], t)
            }
            ops += Op.Stroke(++seq, g, pts)
        }

        val sketchKey = "L0"
        if (plan.sketch.isNotEmpty()) {
            val g = Group("g0", "construct", Regions.AR.getValue("construct")); groups += g
            ops += Op.NewLayer(++seq, g.id, sketchKey, "سكتش")
            for (s in plan.sketch) { brush(g.id, "brush", s.color, s.size, 1f, 0.6f); stroke(g.id, s) }
            ops += Op.Checkpoint(++seq, g.id, "انتهى السكتش")
        }
        if (!sketchOnly) {
            var curRegion: String? = null; var cur: Group? = null
            val count = HashMap<String, Int>()
            val regionLayer = HashMap<String, String>()
            var layersMade = if (plan.sketch.isNotEmpty()) 1 else 0
            for (o in plan.ops) {
                val part = when (o) { is BrushPlan.Fill -> o.part; is BrushPlan.Stroke -> o.part; else -> "other" }
                val region = Regions.of(part)
                if (region != curRegion || cur == null) {
                    cur?.let { ops += Op.Checkpoint(++seq, it.id, "انتهى: ${it.label}") }
                    val n = (count[region] ?: 0) + 1; count[region] = n
                    val label = Regions.AR[region].orEmpty() + if (n > 1) " $n" else ""
                    cur = Group("g${groups.size}", region, label); groups += cur
                    // ميزانية الطبقات (ذاكرة الهاتف): بعد الحد، الأجزاء من نفس النوع تشارك طبقة أول جزء منه
                    val shared = if (layersMade >= maxLayers) regionLayer[region] else null
                    if (shared != null) ops += Op.UseLayer(++seq, cur.id, shared)
                    else { val key = "L${groups.size - 1}"; ops += Op.NewLayer(++seq, cur.id, key, label); layersMade++; regionLayer.putIfAbsent(region, key) }
                    lastBrush = null; curRegion = region
                }
                val g = cur.id
                when (o) {
                    is BrushPlan.Fill -> ops += Op.Lasso(++seq, g, FloatArray(o.poly.size) { if (it % 2 == 0) cx(o.poly[it]) else cy(o.poly[it]) }, o.color, 1f)
                    is BrushPlan.Stroke -> { brush(g, "brush", o.color, o.size); stroke(g, o) }
                }
            }
            cur?.let { ops += Op.Checkpoint(++seq, it.id, "انتهى: ${it.label}") }
            if (plan.sketch.isNotEmpty()) ops += Op.SetVisible(++seq, "g0", sketchKey, false)
        }
        return Doc(taskId, documentId, plan.width, plan.height, groups, ops)
    }
}

/**
 * التصحيح الموضعي: أوامر تمسح طبقات المناطق المطلوبة فقط وتعيد رسم أوامرها، وباقي الطبقات لا تُلمس.
 * [replacement] بديل اختياري لأوامر منطقة (مثلاً عين بتعبير جديد)؛ وإلا تُعاد نفس الأوامر.
 */
object Correction {
    /** طبقة كل مجموعة: طبقتها الجديدة، أو الطبقة المشتركة الي تستخدمها (ميزانية الطبقات). */
    fun layerOf(doc: Doc): Map<String, String> {
        val m = LinkedHashMap<String, String>()
        for (o in doc.ops) when (o) {
            is Op.NewLayer -> m.putIfAbsent(o.group, o.key)
            is Op.UseLayer -> m.putIfAbsent(o.group, o.key)
            else -> {}
        }
        return m
    }

    private fun drawOps(d: Doc, g: String) = d.opsOf(g).filter { it is Op.Brush || it is Op.Stroke || it is Op.Lasso }

    /**
     * يبني أوامر التصحيح: كل طبقة ملموسة تنمسح مرة وحدة، وبعدين تنرسم كل المجموعات الي عليها بالترتيب:
     * الملموسة من [bodyOf]، وغير الملموسة الشريكة بنفس الطبقة بأوامرها القديمة (حتى ما تضيع).
     */
    private fun build(old: Doc, regions: Set<String>, bodyOf: (Group) -> List<Op>?): List<Op>? {
        val layer = layerOf(old)
        val touched = old.groups.filter { it.region in regions && layer[it.id] != null }
        if (touched.isEmpty()) return null
        var seq = (old.ops.maxOfOrNull { it.seq } ?: 0)
        val out = ArrayList<Op>()
        for (key in touched.map { layer.getValue(it.id) }.distinct()) {
            val on = old.groups.filter { layer[it.id] == key }
            val first = on.first().id
            out += Op.ClearLayer(++seq, first, key)
            for (g in on) {
                val body = if (g in touched) bodyOf(g) ?: return null else drawOps(old, g.id)
                out += Op.UseLayer(++seq, g.id, key)
                for (o in body) out += renumber(o, ++seq, g.id)
                out += Op.Checkpoint(++seq, g.id, if (g in touched) "صُحِّح: ${g.label}" else "أُعيد: ${g.label}")
            }
        }
        return out
    }

    fun ops(doc: Doc, regions: Set<String>, replacement: Map<String, List<Op>> = emptyMap()): Doc {
        val out = build(doc, regions) { g -> replacement[g.region] ?: drawOps(doc, g.id) } ?: emptyList()
        return Doc(doc.taskId, doc.documentId, doc.width, doc.height, doc.groups, out, doc.revision + 1)
    }

    /**
     * تصحيح من مستند جديد بنفس البنية (مثلاً نفس الرسمة بلون قميص جديد): المجموعات الملموسة تاخذ أوامرها من
     * المجموعة المطابقة بالمستند الجديد (نفس المعرف ونفس المنطقة)، وكل الباقي يبقى بدون لمس.
     * ترجع null إذا البنية تغيرت (لازم إعادة رسم، مو تصحيح موضعي).
     */
    fun fromNew(old: Doc, new: Doc, regions: Set<String>): Doc? {
        val out = build(old, regions) { g ->
            val ng = new.group(g.id)
            if (ng == null || ng.region != g.region) null else drawOps(new, g.id).ifEmpty { null }
        } ?: return null
        return Doc(old.taskId + "-fix" + (old.revision + 1), old.documentId, old.width, old.height, old.groups, out, old.revision + 1)
    }

    /** المستند الكامل بعد التصحيح: أوامر المجموعات الملموسة تتبدل بأوامر المستند الجديد (حتى التصحيح الجاي يبني عليه). */
    fun merged(old: Doc, new: Doc, regions: Set<String>): Doc {
        val touched = old.groups.filter { it.region in regions }.map { it.id }.toSet()
        val ops = ArrayList<Op>()
        val added = HashSet<String>()
        for (o in old.ops) {
            if (o.group in touched && (o is Op.Brush || o is Op.Stroke || o is Op.Lasso)) continue
            ops += o
            if ((o is Op.NewLayer || o is Op.UseLayer) && o.group in touched && added.add(o.group)) ops += drawOps(new, o.group)
        }
        var seq = 0
        return Doc(old.taskId, old.documentId, old.width, old.height, old.groups, ops.map { renumber(it, ++seq, it.group) }, old.revision + 1)
    }

    fun renumber(o: Op, seq: Int, g: String): Op = when (o) {
        is Op.NewLayer -> o.copy(seq = seq, group = g); is Op.UseLayer -> o.copy(seq = seq, group = g)
        is Op.SetVisible -> o.copy(seq = seq, group = g); is Op.ClearLayer -> o.copy(seq = seq, group = g)
        is Op.Brush -> o.copy(seq = seq, group = g); is Op.Stroke -> o.copy(seq = seq, group = g)
        is Op.Lasso -> Op.Lasso(seq, g, o.poly, o.color, o.opacity); is Op.Checkpoint -> o.copy(seq = seq, group = g)
        is Op.Frame -> o.copy(seq = seq, group = g)
    }
}
