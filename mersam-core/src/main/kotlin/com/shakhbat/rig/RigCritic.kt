package com.shakhbat.rig

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * العين الناقدة للعظام والحركة (المواصفات §15). تفحص بعد المراحل المهمة (هيكل جاهز، حركة جاهزة)،
 * مو بعد كل ضربة. كل ملاحظة فيها: الخطأ، مكانه، خطورته، والتصحيح المقترح، وهل انصلح تلقائياً أو ينتظر موافقة.
 * الفحص يقيس أشياء حقيقية من الهيكل والإطارات المحسوبة؛ ما يحكم على الجمال.
 */
object RigCritic {
    enum class Severity(val ar: String) { HIGH("خطير"), MEDIUM("متوسط"), LOW("بسيط") }
    data class Finding(val code: String, val where: String, val severity: Severity, val problem: String,
                       val suggestion: String, val autoFixed: Boolean = false) {
        fun lineAr() = "[${severity.ar}] $where: $problem ← $suggestion" + if (autoFixed) " (انصلح تلقائياً)" else " (ينتظر موافقتك)"
    }
    data class Report(val findings: List<Finding>, val checked: List<String>) {
        val ok get() = findings.none { it.severity == Severity.HIGH }
        fun summaryAr(): String = buildString {
            append(if (findings.isEmpty()) "العين الناقدة: ماكو ملاحظات" else "العين الناقدة: ${findings.size} ملاحظة")
            append(" (فحصت: ${checked.joinToString("، ")})")
            findings.sortedBy { it.severity.ordinal }.forEach { append("\n• ").append(it.lineAr()) }
        }
    }

    /** فحص الهيكل نفسه: السلامة، العظام اليتيمة، الخانات الفارغة، حدود المفاصل للأطراف. */
    fun rig(d: SkeletonData): Report {
        val f = mutableListOf<Finding>()
        d.validate().forEach { f += Finding("invalid", d.name, Severity.HIGH, it, "صحّح بيانات الهيكل قبل التحريك") }
        val slotBones = d.slots.map { it.bone }.toSet()
        val ikBones = d.ik.flatMap { it.bones + it.target }.toSet()
        // عظمة ما يتعلق بيها شي هي ولا أي من أبنائها: يا تابعة لـIK، يا زايدة
        for (b in d.bones.drop(1)) {
            val hasSub = d.bones.any { isUnder(d, it.name, b.name) && it.name in slotBones }
            if (!hasSub && b.name !in ikBones && b.name != "shadow")
                f += Finding("orphan_bone", "عظمة ${b.label.ifEmpty { b.name }}", Severity.LOW, "ما يتحرك وياها أي جزء", "اربط بيها جزء أو احذفها")
        }
        val names = d.skins.flatMap { sk -> sk.attachments.flatMap { (s, m) -> m.keys.map { s to it } } }.groupBy({ it.first }, { it.second })
        for (s in d.slots) if (names[s.name].isNullOrEmpty())
            f += Finding("empty_slot", "خانة ${s.name}", Severity.MEDIUM, "ما بيها أي رسمة", "ارسم الجزء أو احذف الخانة")
        val limbWords = listOf("arm", "fore", "hand", "thigh", "shin", "foot", "leg", "neck", "head")
        for (b in d.bones) if (b.limit == null && limbWords.any { b.name.lowercase().contains(it) } && b.name !in ikBones.filter { it.endsWith("Target") })
            f += Finding("no_limit", "مفصل ${b.label.ifEmpty { b.name }}", Severity.LOW, "ما إله حدود دوران", "حط حدود حتى ما ينثني بالمقلوب")
        return Report(f, listOf("سلامة البيانات", "العظام اليتيمة", "الخانات", "حدود المفاصل"))
    }

    private fun isUnder(d: SkeletonData, child: String, of: String): Boolean {
        var c: String? = child
        while (c != null) { if (c == of) return true; c = d.bones[d.boneIndex.getValue(c)].parent }
        return false
    }

    /**
     * فحص حركة: يحسب كل إطار فعلياً ويقيس:
     * - تجاوز حدود المفاصل بقيم المفاتيح (المحرك يقصها، بس معناها الحركة مكتوبة غلط)
     * - تمدد الأجزاء الموزونة (تشوه/انفصال) مقارنة بوضعية الإعداد
     * - القفزات المفاجئة بين إطارين (pop) = خلل توقيت/تباعد
     * - التوقع (anticipation): نزول قبل كل إقلاع
     * - استمرارية التكرار: أول إطار = آخر إطار
     */
    fun motion(d: SkeletonData, anim: Animation, fps: Float = d.fps, loop: Boolean = false, heightHint: Float = 0f): Report {
        val f = mutableListOf<Finding>()
        val sk = Skeleton(d)
        val frames = max(2, (anim.duration * fps).toInt() + 1)
        val root = d.bones.firstOrNull { it.name == "hips" }?.name ?: d.bones[0].name
        // وضعية الإعداد: أطوال حواف الأجزاء الموزونة
        sk.setupPose(); sk.updateWorld()
        val h = if (heightHint > 0) heightHint else charHeight(sk)
        val restEdges = perimeters(sk)
        val pos = ArrayList<Pair<Float, Float>>(frames)
        val rots = ArrayList<FloatArray>(frames)
        var worstStretch = 1f; var worstWhere = ""; var worstT = 0f
        for (i in 0 until frames) {
            val t = i / fps
            sk.setupPose(); anim.apply(sk, t, loop); sk.updateWorld()
            val r = sk.bone(root); pos += r.world.tx to r.world.ty
            rots += FloatArray(sk.bones.size) { sk.bones[it].world.rotation }
            for ((n, len) in perimeters(sk)) {
                val len0 = restEdges[n] ?: continue
                val s = if (len0 > 1e-3f) len / len0 else 1f
                if (s > worstStretch) { worstStretch = s; worstWhere = n; worstT = t }
            }
        }
        // حدود المفاصل بالمفاتيح
        for (tl in anim.bones) if (tl.prop == Prop.ROTATE) {
            val lim = d.bones.getOrNull(d.boneIndex[tl.bone] ?: -1)?.limit ?: continue
            val bad = tl.keys.firstOrNull { it.a < lim.min - 0.5f || it.a > lim.max + 0.5f }
            if (bad != null) f += Finding("limit", "مفصل ${d.bone(tl.bone).label.ifEmpty { tl.bone }} عند ${"%.2f".format(bad.time)}ث", Severity.MEDIUM,
                "الدوران ${"%.0f".format(bad.a)}° خارج الحدود ${"%.0f".format(lim.min)}..${"%.0f".format(lim.max)}°", "قلل الدوران؛ المحرك قصّه تلقائياً", autoFixed = true)
        }
        if (worstStretch > 1.5f) f += Finding("stretch", "الجزء $worstWhere عند ${"%.2f".format(worstT)}ث", Severity.HIGH,
            "تمدد ${"%.1f".format(worstStretch)}× عن شكله الأصلي (تشوه أو انفصال)", "راجع الأوزان أو قلل دوران العظمة")
        else if (worstStretch > 1.25f) f += Finding("stretch", "الجزء $worstWhere", Severity.LOW,
            "تمدد ${"%.1f".format(worstStretch)}×", "مقبول للمط والضغط، بس تأكد إنه مقصود")
        // قفزات مفاجئة
        val popLimit = h * 0.25f
        for (i in 1 until pos.size) {
            val dd = hypot(pos[i].first - pos[i - 1].first, pos[i].second - pos[i - 1].second)
            if (dd > popLimit) {
                f += Finding("pop", "الإطار $i", Severity.MEDIUM, "الجسم نط ${"%.0f".format(dd)} بكسل بإطار واحد", "زيد إطارات بينية أو خفف التباعد"); break
            }
        }
        // التوقع قبل الإقلاع: كل صعود سريع لازم يسبقه نزول خلال 0.5ث
        val vy = (1 until pos.size).map { (pos[it].second - pos[it - 1].second) * fps }
        val launches = vy.indices.filter { vy[it] > h * 0.8f && (it == 0 || vy[it - 1] <= h * 0.8f) }
        for (li in launches) {
            val from = max(0, li - (0.5f * fps).toInt())
            val dipped = (from until li).any { vy[it] < -h * 0.15f }
            if (!dipped) f += Finding("anticipation", "إقلاع عند ${"%.2f".format(li / fps)}ث", Severity.LOW,
                "ماكو توقع (نزول) قبل القفزة", "ضيف انحناء بسيط قبل الإقلاع")
        }
        // استمرارية التكرار
        if (loop) {
            sk.setupPose(); anim.apply(sk, anim.duration, false); sk.updateWorld()
            val endPos = sk.bone(root).let { it.world.tx to it.world.ty }
            val a = rots.first(); val b = FloatArray(sk.bones.size) { sk.bones[it].world.rotation }
            pos[pos.size - 1] = endPos
            val worst = a.indices.maxByOrNull { angDiff(a[it], b[it]) } ?: 0
            val dAng = angDiff(a[worst], b[worst])
            val dPos = hypot(pos.first().first - pos.last().first, pos.first().second - pos.last().second)
            if (dAng > 6f || dPos > h * 0.05f) f += Finding("loop", "نهاية الحركة", Severity.MEDIUM,
                "آخر إطار ما يرجع لأول إطار (فرق ${"%.0f".format(dAng)}° بـ${d.bones[worst].label.ifEmpty { d.bones[worst].name }})", "خلي آخر مفتاح نفس أول مفتاح")
        }
        return Report(f, listOf("حدود المفاصل", "التشوه والانفصال", "التوقيت والتباعد", "التوقع", if (loop) "استمرارية التكرار" else "بدون تكرار"))
    }

    private fun angDiff(a: Float, b: Float): Float { var d = (a - b) % 360f; if (d > 180) d -= 360; if (d < -180) d += 360; return abs(d) }

    private fun charHeight(sk: Skeleton): Float {
        val ys = sk.bones.map { it.world.ty }
        return max(40f, (ys.maxOrNull() ?: 0f) - (ys.minOrNull() ?: 0f))
    }

    private fun weightedPoints(sk: Skeleton): Map<String, FloatArray> {
        val out = HashMap<String, FloatArray>()
        for (s in sk.slots) {
            val a = sk.attachment(s) ?: continue
            when (a) {
                is Attachment.Mesh -> a.weights?.let { out[s.data.name] = sk.worldPoints(s, a.vertices ?: FloatArray(it.size * 2), it) }
                is Attachment.Vector -> a.weights?.let { w -> out[s.data.name] = sk.worldPoints(s, FloatArray(w.size * 2), w) }
                else -> Unit
            }
        }
        return out
    }

    private fun perimeters(sk: Skeleton): Map<String, Float> = weightedPoints(sk).mapValues { (_, p) ->
        var l = 0f
        for (i in 0 until p.size / 2 - 1) l += hypot(p[2 * i + 2] - p[2 * i], p[2 * i + 3] - p[2 * i + 1])
        l
    }
}
