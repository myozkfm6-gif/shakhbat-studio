package com.shakhbat.rig

import com.shakhbat.rig.Organic.Pt
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * تصميم شخصية أصلية بعظام قابلة للتحرير. الأسلوب: كرتون تلفزيوني مرسوم يدوياً، خط أسود متوسط بنهايات مدورة،
 * ألوان مسطحة مع ظل واحد بسيط، أشكال عضوية مطاطية، رأس كبير وعيون معبرة.
 */
data class CharacterDesign(
    val id: String,
    val nameAr: String,
    val personalityAr: String,
    val skin: Int, val accent: Int, val hair: Int,
    val accentKind: String, // "scarf" وشاح | "vest" صدرية
    val hairKind: String,   // "curls" خصلات | "sprout" برعم ورقة
    val headRx: Float, val headRy: Float, val headPoint: Float,
    val bodyW: Float, val bodyH: Float, val hipY: Float,
    val upperArm: Float, val foreArm: Float, val limbR: Float, val handR: Float,
    val thigh: Float, val shin: Float, val footL: Float,
    val eyeRx: Float, val eyeRy: Float, val eyeLon: Float, val eyeLat: Float,
    val hasNose: Boolean,
    val outline: Int = 0xFF1B1B1F.toInt(),
    val lineW: Float = 4.2f,
) {
    val height get() = hipY + bodyH + headRy * 1.95f
}

/** زوايا العرض القياسية لورقة الشخصية (yaw بالدرجات حول المحور العمودي، pitch للأعلى/الأسفل). */
enum class View(val ar: String, val yaw: Float, val pitch: Float = 0f) {
    FRONT("أمامي", 0f), THREE_Q("ثلاثة أرباع", 40f), SIDE("جانبي", 90f), THREE_Q_BACK("ثلاثة أرباع خلفي", 140f), BACK("خلفي", 180f),
    TOP("من الأعلى", 0f, 50f), BOTTOM("من الأسفل", 0f, -40f),
}

object Cast {
    val BUNDUQ = CharacterDesign(
        id = "bunduq", nameAr = "بندق",
        personalityAr = "مدوّر وحنون، سريع الضحك، يتحمس بسرعة وينسى بسرعة، يحب الأكل ويخاف من الظلام.",
        skin = 0xFFC98B55.toInt(), accent = 0xFF2C8A8F.toInt(), hair = 0xFF5B3920.toInt(),
        accentKind = "scarf", hairKind = "curls",
        headRx = 70f, headRy = 62f, headPoint = 0f, bodyW = 46f, bodyH = 58f, hipY = 58f,
        upperArm = 36f, foreArm = 32f, limbR = 9.5f, handR = 12f, thigh = 28f, shin = 24f, footL = 30f,
        eyeRx = 15f, eyeRy = 19f, eyeLon = 24f, eyeLat = 8f, hasNose = true,
    )
    val LUZ = CharacterDesign(
        id = "luz", nameAr = "لوز",
        personalityAr = "طويل ونحيف ورشيق، جدي بالشغل ودقيق، بس يحب المقالب، يقفز بدل ما يمشي لما يفرح.",
        skin = 0xFF9FD8B4.toInt(), accent = 0xFF6A63D6.toInt(), hair = 0xFF3F8F43.toInt(),
        accentKind = "vest", hairKind = "sprout",
        headRx = 54f, headRy = 70f, headPoint = 0.9f, bodyW = 36f, bodyH = 70f, hipY = 74f,
        upperArm = 42f, foreArm = 38f, limbR = 8f, handR = 11f, thigh = 36f, shin = 34f, footL = 30f,
        eyeRx = 12f, eyeRy = 18f, eyeLon = 26f, eyeLat = 12f, hasNose = false,
    )
    val ALL = listOf(BUNDUQ, LUZ)
    fun byName(s: String) = ALL.firstOrNull { s.contains(it.nameAr) || s.contains(it.id, ignoreCase = true) }
}

/** أشكال الفم لمزامنة الصوت والتعابير. */
val MOUTHS = listOf("rest", "smile", "A", "E", "O", "U", "M", "F", "L", "sad", "laugh", "surprise", "angry")
val EYES = listOf("open", "half", "closed", "happy", "wide", "angry")
val HANDS = listOf("open", "fist", "point")

object CharacterBuilder {
    private const val BLACK = 0xFF1B1B1F.toInt()

    /**
     * تقصير المنظور (foreshortening) لزاويتي «من الأعلى» و«من الأسفل»: الأقرب للكاميرا يكبر والأبعد يصغر.
     * من الأعلى: الراس أكبر، والأرجل أقصر، والقدم أصغر. من الأسفل: العكس (أرجل وأقدام أكبر، راس أصغر).
     */
    fun perspective(d: CharacterDesign, view: View): CharacterDesign {
        val t = (view.pitch / 50f).coerceAtLeast(0f); val b = (-view.pitch / 40f).coerceAtLeast(0f)
        if (t == 0f && b == 0f) return d
        val headK = 1f + 0.16f * t - 0.14f * b
        val legK = 1f - 0.42f * t + 0.12f * b
        val armK = 1f - 0.18f * t + 0.05f * b
        val footK = 1f - 0.22f * t + 0.22f * b
        val legs = d.thigh + d.shin
        return d.copy(
            headRx = d.headRx * headK, headRy = d.headRy * headK, eyeRx = d.eyeRx * headK, eyeRy = d.eyeRy * headK,
            thigh = d.thigh * legK, shin = d.shin * legK, hipY = d.hipY - legs * (1f - legK),
            upperArm = d.upperArm * armK, foreArm = d.foreArm * armK, footL = d.footL * footK,
            limbR = d.limbR * (1f - 0.06f * t + 0.06f * b),
        )
    }

    fun build(d0: CharacterDesign, view: View = View.FRONT): SkeletonData {
        val d = perspective(d0, view)
        val yaw = view.yaw; val pitch = view.pitch
        val cy = cos(yaw * DEG); val sy = sin(yaw * DEG)
        val pitchK = cos(pitch * DEG) // انضغاط عمودي بسيط عند النظر من الأعلى/الأسفل
        val depthOf = { lon: Float -> cos((lon + yaw) * DEG) }
        val xOf = { lon: Float, r: Float -> r * sin((lon + yaw) * DEG) }
        val back = cy < -0.2f

        // ---------- العظام
        val bones = mutableListOf<BoneData>()
        fun bone(n: String, p: String?, x: Float, y: Float, rot: Float, len: Float, label: String, lim: JointLimit? = null) { bones += BoneData(n, p, x, y, rot, length = len, label = label, limit = lim) }
        val headCenter = d.headRy * 0.95f
        bone("root", null, 0f, 0f, 0f, 0f, "الجذر")
        bone("hips", "root", 0f, d.hipY, 0f, 0f, "الحوض")
        bone("body", "hips", 0f, 0f, 90f, d.bodyH * pitchK, "الجذع", JointLimit(-35f, 35f))
        bone("head", "body", d.bodyH * pitchK, 0f, 0f, d.headRy * 2f, "الرأس", JointLimit(-40f, 40f))
        bone("face", "head", headCenter, 0f, -90f, 0f, "الوجه")
        // من الأعلى تنزل الملامح للأسفل ويبين تاج الراس؛ من الأسفل تصعد شوية ويبين الذقن
        val pitchShift = if (pitch >= 0f) pitch / 50f * d.headRy * 0.35f else pitch / 40f * d.headRy * 0.16f
        fun featY(lat: Float) = d.headRy * sin(lat * DEG) * pitchK - pitchShift
        bone("eyeL", "face", xOf(d.eyeLon, d.headRx * 0.8f), featY(d.eyeLat), 0f, 0f, "العين اليسرى")
        bone("eyeR", "face", xOf(-d.eyeLon, d.headRx * 0.8f), featY(d.eyeLat), 0f, 0f, "العين اليمنى")
        bone("pupilL", "eyeL", 0f, 0f, 0f, 0f, "بؤبؤ يسار")
        bone("pupilR", "eyeR", 0f, 0f, 0f, 0f, "بؤبؤ يمين")
        bone("browL", "face", xOf(d.eyeLon, d.headRx * 0.8f), featY(d.eyeLat) + d.eyeRy * 1.45f, 0f, 0f, "الحاجب الأيسر", JointLimit(-35f, 35f))
        bone("browR", "face", xOf(-d.eyeLon, d.headRx * 0.8f), featY(d.eyeLat) + d.eyeRy * 1.45f, 0f, 0f, "الحاجب الأيمن", JointLimit(-35f, 35f))
        bone("nose", "face", xOf(0f, d.headRx * 0.9f), featY(-6f), 0f, 0f, "الأنف")
        bone("jaw", "face", xOf(0f, d.headRx * 0.84f), featY(-30f), 0f, 0f, "الفك")
        bone("mouth", "jaw", 0f, 0f, 0f, 0f, "الفم")
        // من الأعلى الشعر ينزل على تاج الراس (يبين أكثر)، من الأسفل يبقى على الحافة
        // مكانه على حافة الراس المضغوط فعلياً (مركز الراس + نصف قطره بعد الانضغاط)
        val headK = pitchK.coerceAtLeast(0.7f)
        val hairAt = 0.95f + headK * (if (pitch > 0f) 0.95f - 0.15f * (pitch / 50f) else 0.95f)
        bone("hair", "head", d.headRy * hairAt, 0f, 0f, d.headRy * 0.4f, "الشعر", JointLimit(-40f, 40f))

        // الأطراف: الكتف والورك على «خط طول» ±90 حول الجسم
        val shoulderY = d.hipY + d.bodyH * 0.82f * pitchK
        for ((side, lon) in listOf("L" to 90f, "R" to -90f)) {
            val sgn = if (side == "L") 1f else -1f
            val sx = xOf(lon, d.bodyW * 1.02f)
            // ذراع متدلية للخارج قليلاً؛ زاوية العالم ← محلية بالنسبة للجذع (90)
            val armWorld = -90f + 14f * sgn * abs(cy).coerceAtLeast(0.25f) * (if (back) -1f else 1f)
            bone("upperArm$side", "body", shoulderY - d.hipY, -sx, armWorld - 90f, d.upperArm, if (side == "L") "العضد الأيسر" else "العضد الأيمن")
            bone("foreArm$side", "upperArm$side", d.upperArm, 0f, 6f * sgn, d.foreArm, if (side == "L") "الساعد الأيسر" else "الساعد الأيمن", JointLimit(if (sgn > 0) -5f else -150f, if (sgn > 0) 150f else 5f))
            bone("hand$side", "foreArm$side", d.foreArm, 0f, 0f, d.handR * 2f, if (side == "L") "اليد اليسرى" else "اليد اليمنى", JointLimit(-70f, 70f))
            val hx = xOf(lon, d.bodyW * 0.48f)
            bone("thigh$side", "hips", hx, -4f, -90f, d.thigh, if (side == "L") "الفخذ الأيسر" else "الفخذ الأيمن")
            bone("shin$side", "thigh$side", d.thigh, 0f, 0f, d.shin, if (side == "L") "الساق اليسرى" else "الساق اليمنى")
            bone("foot$side", "shin$side", d.shin, 0f, 90f, d.footL, if (side == "L") "القدم اليسرى" else "القدم اليمنى", JointLimit(60f, 120f))
            bone("footTarget$side", "root", hx, d.hipY - 4f - d.thigh - d.shin, 0f, 0f, if (side == "L") "هدف القدم اليسرى" else "هدف القدم اليمنى")
        }
        bone("shadow", "root", 0f, 0f, 0f, 0f, "ظل الأرض")

        val ik = listOf(
            IkData("legL", listOf("thighL", "shinL"), "footTargetL", bendPositive = sy > 0.3f || (abs(sy) <= 0.3f && cy >= 0f), order = 0),
            IkData("legR", listOf("thighR", "shinR"), "footTargetR", bendPositive = sy > 0.3f || (abs(sy) <= 0.3f && cy < 0f), order = 1),
        )
        val proto = SkeletonData(d.id, bones, emptyList(), emptyList(), ik)
        val setup = Skeleton(proto).apply { updateWorld() }
        val boneIdx = proto.boneIndex
        fun inv(b: String) = setup.bone(b).world.inverse()

        // تحويل نقاط مرسومة بالعالم إلى فضاء عظمة واحدة
        fun toLocal(b: String, pts: List<Pt>): List<Pt> { val m = inv(b); return pts.map { Pt(m.x(it.x, it.y), m.y(it.x, it.y)) } }
        fun cmdsLocal(b: String, cmds: List<PathCmd>): List<PathCmd> { val m = inv(b); return mapCmds(cmds) { x, y -> m.x(x, y) to m.y(x, y) } }

        // تحويل مسار بالعالم إلى شكل موزون على عدة عظام
        fun weighted(cmds: List<PathCmd>, weightOf: (Float, Float) -> List<Pair<String, Float>>): List<List<Influence>> {
            val pts = ArrayList<Pt>()
            for (c in cmds) when (c) { is PathCmd.M -> pts += Pt(c.x, c.y); is PathCmd.L -> pts += Pt(c.x, c.y); is PathCmd.C -> { pts += Pt(c.x1, c.y1); pts += Pt(c.x2, c.y2); pts += Pt(c.x, c.y) }; PathCmd.Z -> {} }
            return pts.map { p ->
                val ws = weightOf(p.x, p.y).filter { it.second > 1e-3f }
                val sum = ws.sumOf { it.second.toDouble() }.toFloat()
                ws.map { (b, w) -> val m = inv(b); Influence(boneIdx.getValue(b), m.x(p.x, p.y), m.y(p.x, p.y), w / sum) }
            }
        }

        val slots = mutableListOf<SlotData>()
        val atts = linkedMapOf<String, MutableMap<String, Attachment>>()
        fun put(slot: String, bone: String, a: Attachment, default: Boolean = true, color: Int = -1) {
            if (slots.none { it.name == slot }) slots += SlotData(slot, bone, color, if (default) a.name else null)
            else if (default) { val i = slots.indexOfFirst { it.name == slot }; slots[i] = slots[i].copy(attachment = a.name) }
            atts.getOrPut(slot) { linkedMapOf() }[a.name] = a
        }
        val shadeK = 0.8f
        val farK = 0.86f
        fun vec(name: String, cmds: List<PathCmd>, fill: Int?, stroke: Int? = d.outline, w: Float = d.lineW, weights: List<List<Influence>>? = null) =
            Attachment.Vector(name, cmds, fill, stroke, w, weights)

        // ---------- ظل الأرض
        put("shadow", "shadow", vec("shadow", Organic.closedSmooth(Organic.ellipse(0f, 0f, d.bodyW * 1.5f, 7f)), 0x33000000, null))

        // ---------- الأطراف (قريب/بعيد يحدد ترتيب الرسم)
        val limbSlots = mutableListOf<Pair<String, Float>>()
        for ((side, lon) in listOf("L" to 90f, "R" to -90f)) {
            val depth = depthOf(lon)
            val col = if (depth < -0.3f) Organic.shade(d.skin, farK) else d.skin
            // الساق: أنبوب موزون على الفخذ والساق
            val th = setup.bone("thigh$side"); val sh = setup.bone("shin$side"); val ft = setup.bone("foot$side")
            val j = listOf(Pt(th.world.tx, th.world.ty + 4f), Pt(sh.world.tx, sh.world.ty), Pt(ft.world.tx, ft.world.ty))
            val (lp, ls) = Organic.tube(j, listOf(d.limbR * 1.15f, d.limbR * 0.95f, d.limbR * 0.85f))
            val legCmds = Organic.polyline(lp, true)
            val legLen = d.thigh + d.shin
            put("leg$side", "thigh$side", vec("leg", legCmds, col, weights = weighted(legCmds) { x, y ->
                val s = ls[lp.indexOfFirst { it.x == x && it.y == y }.coerceAtLeast(0)]
                val w = Organic.smoothstep(d.thigh - 6f, d.thigh + 6f, s.coerceAtMost(legLen)); listOf("thigh$side" to 1 - w, "shin$side" to w)
            }))
            limbSlots += "leg$side" to depth
            // القدم: حذاء مدور يتجه للأمام حسب زاوية العرض
            val fwd = sy.let { if (abs(it) < 0.15f) 0f else it }
            val fl = d.footL * (0.55f + 0.45f * abs(fwd)); val fh = d.footL * 0.42f
            val fx = ft.world.tx + fwd * d.footL * 0.35f; val fy = ft.world.ty - fh * 0.25f
            val shoe = Organic.closedSmooth(Organic.bean(fx, fy, fl * 0.55f, fh * 0.55f, bulge = 0.4f, seed = 3))
            put("foot$side", "foot$side", vec("foot", cmdsLocal("foot$side", shoe), Organic.shade(d.accent, if (depth < -0.3f) farK * 0.8f else 0.8f)))
            limbSlots += "foot$side" to depth - 0.01f
            // الذراع
            val ua = setup.bone("upperArm$side"); val fa = setup.bone("foreArm$side"); val hd = setup.bone("hand$side")
            val aj = listOf(Pt(ua.world.tx, ua.world.ty), Pt(fa.world.tx, fa.world.ty), Pt(hd.world.tx, hd.world.ty))
            val (ap, as_) = Organic.tube(aj, listOf(d.limbR * 1.05f, d.limbR * 0.9f, d.limbR * 0.78f))
            val armCmds = Organic.polyline(ap, true)
            put("arm$side", "upperArm$side", vec("arm", armCmds, col, weights = weighted(armCmds) { x, y ->
                val s = as_[ap.indexOfFirst { it.x == x && it.y == y }.coerceAtLeast(0)]
                val w = Organic.smoothstep(d.upperArm - 6f, d.upperArm + 6f, s); listOf("upperArm$side" to 1 - w, "foreArm$side" to w)
            }))
            limbSlots += "arm$side" to depth + 0.02f
            // اليد: ثلاثة أشكال (مفتوحة بأصابع، قبضة، إشارة) في فضاء عظمة اليد
            val r = d.handR
            fun lobed(lobes: List<Triple<Float, Float, Float>>, cx: Float): List<PathCmd> = Organic.closedSmooth(List(28) { i ->
                val a = 360f * i / 28
                var rr = r * 0.82f
                for ((ang, ext, wdt) in lobes) { var da = kotlin.math.abs(a - ang) % 360f; if (da > 180f) da = 360f - da; rr += r * ext * kotlin.math.exp(-(da * da) / (2 * wdt * wdt)) }
                Pt(cx + kotlin.math.cos(a * DEG) * rr, kotlin.math.sin(a * DEG) * rr * 0.92f)
            }, 1f)
            // يد كرتونية: كف مدور بثلاثة أصابع ممتلئة وإبهام (أسلوب الكرتون التلفزيوني)
            val thumb = if (side == "L") 75f else -75f
            val open = lobed(listOf(Triple(-32f, 0.55f, 11f), Triple(0f, 0.65f, 11f), Triple(32f, 0.55f, 11f), Triple(thumb, 0.5f, 13f)), r * 0.9f)
            val fist = lobed(listOf(Triple(thumb, 0.18f, 22f), Triple(0f, 0.12f, 40f)), r * 0.9f)
            val point = lobed(listOf(Triple(0f, 1.15f, 8f), Triple(thumb, 0.4f, 14f), Triple(-thumb * 0.55f, 0.15f, 25f)), r * 0.9f)
            val hcol = col
            put("hand$side", "hand$side", vec("open", open, hcol))
            put("hand$side", "hand$side", vec("fist", fist, hcol), default = false)
            put("hand$side", "hand$side", vec("point", point, hcol), default = false)
            limbSlots += "hand$side" to depth + 0.03f
        }

        // ---------- الجذع: موزون بين الحوض (الأسفل) والجذع (الأعلى) حتى ينحني وينضغط بمطاطية
        val bodyTop = d.hipY + d.bodyH * pitchK
        val torso = Organic.closedSmooth(Organic.bean(0f, (d.hipY + bodyTop) / 2f + 2f, d.bodyW, (bodyTop - d.hipY) / 2f + 10f, bulge = 0.55f, seed = 2))
        val torsoW = weighted(torso) { _, y -> val w = Organic.smoothstep(d.hipY + 4f, bodyTop - 6f, y); listOf("hips" to 1 - w, "body" to w) }
        val bodySlot = "torso"
        put(bodySlot, "hips", vec("torso", torso, d.skin, weights = torsoW))
        // ظل الجذع: هلال على الجانب البعيد عن الضوء (الضوء من أعلى اليسار)
        val tShade = crescent(0f, (d.hipY + bodyTop) / 2f + 2f, d.bodyW - d.lineW * 0.6f, (bodyTop - d.hipY) / 2f + 10f - d.lineW * 0.6f, 0.5f)
        put("torsoShade", "hips", vec("shade", tShade, Organic.shade(d.skin, shadeK), null, weights = weighted(tShade) { _, y -> val w = Organic.smoothstep(d.hipY + 4f, bodyTop - 6f, y); listOf("hips" to 1 - w, "body" to w) }))

        // ---------- الملابس
        if (d.accentKind == "scarf") {
            val nY = bodyTop - 4f
            val band = Organic.closedSmooth(listOf(Pt(-d.bodyW * 0.95f, nY + 6f), Pt(0f, nY + 12f), Pt(d.bodyW * 0.95f, nY + 6f), Pt(d.bodyW * 0.85f, nY - 10f), Pt(0f, nY - 13f), Pt(-d.bodyW * 0.85f, nY - 10f)))
            put("accent", "body", vec("scarf", cmdsLocal("body", band), d.accent))
            val tx = if (back) 0f else xOf(-35f, d.bodyW * 0.8f)
            val tail = Organic.closedSmooth(listOf(Pt(tx - 8f, nY - 6f), Pt(tx + 9f, nY - 6f), Pt(tx + 12f, nY - 34f), Pt(tx + 3f, nY - 40f), Pt(tx - 6f, nY - 32f)))
            put("accentTail", "body", vec("tail", cmdsLocal("body", tail), Organic.shade(d.accent, 0.85f)))
        } else {
            val top = bodyTop - 2f; val bot = d.hipY + 10f
            val panels = if (back) listOf(Organic.closedSmooth(listOf(Pt(-d.bodyW * 0.92f, top), Pt(d.bodyW * 0.92f, top), Pt(d.bodyW * 1.05f, bot), Pt(-d.bodyW * 1.05f, bot)), 0.4f))
            else listOf(-1f, 1f).map { s ->
                val inner = xOf(s * 12f, d.bodyW * 0.95f); val outer = xOf(s * 95f, d.bodyW * 1.02f)
                Organic.closedSmooth(listOf(Pt(inner, top - 2f), Pt(outer, top), Pt(outer * 1.04f, bot), Pt(inner + s * 2f, bot + 4f)), 0.4f)
            }
            val vw = weighted(panels.flatten()) { _, y -> val w = Organic.smoothstep(d.hipY + 4f, bodyTop - 6f, y); listOf("hips" to 1 - w, "body" to w) }
            var k = 0
            panels.forEachIndexed { i, p ->
                val n = p.sumOf { RigJson.pointCount(it) }
                put("accent${if (i == 0) "" else i}", "hips", vec("vest", p, d.accent, weights = vw.subList(k, k + n))); k += n
            }
        }

        // ---------- الرأس
        val hc = setup.bone("face").world
        val hcx = hc.tx; val hcy = hc.ty
        val headPts = Organic.bean(hcx, hcy, d.headRx, d.headRy * pitchK.coerceAtLeast(0.7f), bulge = 0.18f, point = d.headPoint, seed = if (d.id == "luz") 4 else 1, n = 16)
        put("head", "head", vec("head", cmdsLocal("head", Organic.closedSmooth(headPts)), d.skin))
        put("headShade", "head", vec("shade", cmdsLocal("head", crescent(hcx, hcy, d.headRx - d.lineW * 0.6f, d.headRy * pitchK.coerceAtLeast(0.7f) - d.lineW * 0.6f, 0.42f)), Organic.shade(d.skin, shadeK), null))

        // الشعر
        val hb = setup.bone("hair").world
        val hairCmds = if (d.hairKind == "curls") {
            val pts = (0 until 3).flatMap { i -> val cx = hb.tx + (i - 1) * 16f; listOf(Pt(cx - 9f, hb.ty - 4f), Pt(cx, hb.ty + 16f + (if (i == 1) 8f else 0f))) } + Pt(hb.tx + 24f, hb.ty - 6f)
            Organic.closedSmooth(listOf(Pt(hb.tx - 26f, hb.ty - 6f)) + pts, 1.1f)
        } else {
            Organic.closedSmooth(listOf(Pt(hb.tx - 2f, hb.ty - 4f), Pt(hb.tx + 3f, hb.ty + 18f), Pt(hb.tx + 24f, hb.ty + 34f), Pt(hb.tx + 30f, hb.ty + 26f), Pt(hb.tx + 12f, hb.ty + 14f), Pt(hb.tx + 6f, hb.ty - 4f)))
        }
        put("hair", "hair", vec("hair", cmdsLocal("hair", hairCmds), d.hair))

        // الملامح: تختفي إذا صارت خلف الرأس، وتنضغط عرضياً قرب الحافة (تدوير 2.5D حقيقي وليس قلباً أفقياً)
        val faceSlots = mutableListOf<String>()
        for ((side, lon) in listOf("L" to d.eyeLon, "R" to -d.eyeLon)) {
            val dep = depthOf(lon)
            if (dep < 0.08f) continue
            val fx = (0.35f + 0.65f * dep).coerceAtMost(1f)
            val rx = d.eyeRx * fx; val ry = d.eyeRy
            put("eye$side", "eye$side", vec("open", Organic.closedSmooth(Organic.ellipse(0f, 0f, rx, ry, 10)), 0xFFFFFFFF.toInt(), w = d.lineW * 0.9f))
            put("eye$side", "eye$side", vec("half", Organic.closedSmooth(listOf(Pt(-rx, 0f), Pt(-rx * .7f, ry * .25f), Pt(0f, ry * .32f), Pt(rx * .7f, ry * .25f), Pt(rx, 0f), Pt(rx * .7f, -ry * .75f), Pt(0f, -ry), Pt(-rx * .7f, -ry * .75f))), 0xFFFFFFFF.toInt(), w = d.lineW * 0.9f), default = false)
            put("eye$side", "eye$side", vec("closed", Organic.openSmooth(listOf(Pt(-rx, -ry * .1f), Pt(0f, -ry * .38f), Pt(rx, -ry * .1f))), null, w = d.lineW * 1.05f), default = false)
            put("eye$side", "eye$side", vec("happy", Organic.openSmooth(listOf(Pt(-rx, -ry * .25f), Pt(0f, ry * .35f), Pt(rx, -ry * .25f))), null, w = d.lineW * 1.05f), default = false)
            put("eye$side", "eye$side", vec("wide", Organic.closedSmooth(Organic.ellipse(0f, 0f, rx * 1.15f, ry * 1.18f, 10)), 0xFFFFFFFF.toInt(), w = d.lineW * 0.9f), default = false)
            val s = if (side == "L") 1f else -1f
            put("eye$side", "eye$side", vec("angry", Organic.closedSmooth(listOf(Pt(-rx, ry * (0.15f + 0.45f * s.coerceAtLeast(0f))), Pt(rx, ry * (0.15f + 0.45f * (-s).coerceAtLeast(0f))), Pt(rx * .8f, -ry * .7f), Pt(0f, -ry), Pt(-rx * .8f, -ry * .7f))), 0xFFFFFFFF.toInt(), w = d.lineW * 0.9f), default = false)
            val pr = rx * 0.5f
            val px = xOf(lon, 1f) * rx * 0.25f // البؤبؤ ينحرف باتجاه الالتفاف
            put("pupil$side", "pupil$side", vec("pupil", Organic.closedSmooth(Organic.ellipse(px, -ry * 0.12f, pr, pr * 1.25f, 8)), BLACK, null))
            put("glint$side", "pupil$side", vec("glint", Organic.closedSmooth(Organic.ellipse(px - pr * 0.35f, ry * 0.12f, pr * 0.32f, pr * 0.32f, 6)), 0xFFFFFFFF.toInt(), null))
            val bw = d.eyeRx * 1.1f * fx
            put("brow$side", "brow$side", vec("brow", Organic.closedSmooth(listOf(Pt(-bw, -2f), Pt(0f, 4.5f), Pt(bw, -1f), Pt(bw * .9f, -4.5f), Pt(0f, -1f), Pt(-bw * .95f, -5.5f)), 0.8f), d.outline, null))
            faceSlots += listOf("eye$side", "pupil$side", "glint$side", "brow$side")
        }
        val mDep = depthOf(0f)
        if (mDep > -0.05f) {
            val fx = (0.4f + 0.6f * mDep).coerceIn(0.4f, 1f)
            if (d.hasNose) { put("nose", "nose", vec("nose", Organic.closedSmooth(Organic.bean(0f, 0f, 9f * fx, 7.5f, seed = 6, n = 8)), Organic.shade(d.skin, 0.9f))); faceSlots += "nose" }
            val mw = d.headRx * 0.34f * fx
            val inside = 0xFF5E1F2B.toInt()
            for (m in MOUTHS) {
                val cmds: List<PathCmd>; var fill: Int? = inside
                when (m) {
                    "rest" -> { cmds = Organic.openSmooth(listOf(Pt(-mw * .6f, 2f), Pt(0f, -3f), Pt(mw * .6f, 2f))); fill = null }
                    "smile" -> { cmds = Organic.openSmooth(listOf(Pt(-mw, 6f), Pt(-mw * .4f, -5f), Pt(mw * .4f, -5f), Pt(mw, 6f))); fill = null }
                    "sad" -> { cmds = Organic.openSmooth(listOf(Pt(-mw * .8f, -6f), Pt(0f, 3f), Pt(mw * .8f, -6f))); fill = null }
                    "M" -> { cmds = Organic.openSmooth(listOf(Pt(-mw * .55f, 0f), Pt(0f, -1f), Pt(mw * .55f, 0f))); fill = null }
                    "angry" -> { cmds = Organic.polyline(listOf(Pt(-mw * .7f, -2f), Pt(-mw * .35f, 2f), Pt(0f, -2f), Pt(mw * .35f, 2f), Pt(mw * .7f, -2f)), false); fill = null }
                    "A" -> cmds = Organic.closedSmooth(Organic.bean(0f, -6f, mw * .62f, 12f, bulge = 0.5f, seed = 7, n = 10))
                    "E" -> cmds = Organic.closedSmooth(Organic.bean(0f, -3f, mw * .85f, 6.5f, seed = 8, n = 10))
                    "O" -> cmds = Organic.closedSmooth(Organic.ellipse(0f, -5f, mw * .42f, 10f, 10))
                    "U" -> cmds = Organic.closedSmooth(Organic.ellipse(0f, -3f, mw * .25f, 6f, 8))
                    "F" -> cmds = Organic.closedSmooth(listOf(Pt(-mw * .5f, 0f), Pt(0f, 2f), Pt(mw * .5f, 0f), Pt(mw * .3f, -5f), Pt(-mw * .3f, -5f)), 0.6f)
                    "L" -> cmds = Organic.closedSmooth(Organic.bean(0f, -5f, mw * .55f, 9f, seed = 9, n = 10))
                    "laugh" -> cmds = Organic.closedSmooth(listOf(Pt(-mw, 4f), Pt(0f, 6f), Pt(mw, 4f), Pt(mw * .6f, -14f), Pt(0f, -20f), Pt(-mw * .6f, -14f)))
                    else /* surprise */ -> cmds = Organic.closedSmooth(Organic.ellipse(0f, -8f, mw * .45f, 15f, 10))
                }
                put("mouth", "mouth", vec(m, cmds, fill), default = m == "rest")
            }
            faceSlots += "mouth"
        }

        // ---------- ترتيب الرسم: البعيد خلف الجذع، القريب أمامه
        val order = mutableListOf("shadow")
        val far = limbSlots.filter { it.second < -0.3f }.sortedBy { it.second }.map { it.first }
        val near = limbSlots.filter { it.second >= -0.3f }.sortedWith(compareBy({ !it.first.startsWith("leg") && !it.first.startsWith("foot") }, { it.second })).map { it.first }
        val legsNear = near.filter { it.startsWith("leg") || it.startsWith("foot") }
        val armsNear = near.filter { it.startsWith("arm") || it.startsWith("hand") }
        order += far; order += legsNear
        if (d.accentKind == "scarf" && back) order += "accentTail"
        order += listOf("torso", "torsoShade")
        order += atts.keys.filter { it.startsWith("accent") && it != "accentTail" }
        order += listOf("head", "headShade")
        if (d.accentKind == "scarf" && !back) order += "accentTail"
        order += faceSlots
        order += "hair"
        order += armsNear
        // في العرض الأمامي يكون الشعر أعلى الرأس خلف الملامح لا يهم؛ في العرض الخلفي الشعر فوق كل شيء
        val finalSlots = order.distinct().mapNotNull { n -> slots.firstOrNull { it.name == n } }
        val missing = slots.filter { it.name !in order }
        val skin = Skin("default", atts.mapValues { it.value.toMap() })
        return SkeletonData(
            name = d.nameAr, bones = bones, slots = finalSlots + missing, skins = listOf(skin), ik = ik, fps = 24f,
            meta = mapOf("character" to d.id, "view" to view.name, "license" to "شخصية أصلية لاستوديو شخبط", "style" to "خط أسود متوسط، ألوان مسطحة، ظل واحد"),
        )
    }

    /** هلال ظل داخل إهليلج: الجزء الأيمن السفلي (الضوء من أعلى اليسار). */
    private fun crescent(cx: Float, cy: Float, rx: Float, ry: Float, k: Float): List<PathCmd> {
        val outer = (0..8).map { i -> val a = (-100f + i * 22.5f) * DEG; Pt(cx + cos(a) * rx, cy + sin(a) * ry) }
        val inner = (8 downTo 0).map { i -> val a = (-100f + i * 22.5f) * DEG; Pt(cx + cos(a) * rx * (1 - k) - rx * 0.06f, cy + sin(a) * ry * (1 - k * 0.35f) + ry * 0.04f) }
        return Organic.openSmooth(outer + inner) + PathCmd.Z
    }

    fun mapCmds(cmds: List<PathCmd>, f: (Float, Float) -> Pair<Float, Float>): List<PathCmd> = cmds.map { c ->
        when (c) {
            is PathCmd.M -> f(c.x, c.y).let { PathCmd.M(it.first, it.second) }
            is PathCmd.L -> f(c.x, c.y).let { PathCmd.L(it.first, it.second) }
            is PathCmd.C -> { val a = f(c.x1, c.y1); val b = f(c.x2, c.y2); val p = f(c.x, c.y); PathCmd.C(a.first, a.second, b.first, b.second, p.first, p.second) }
            PathCmd.Z -> PathCmd.Z
        }
    }
}
