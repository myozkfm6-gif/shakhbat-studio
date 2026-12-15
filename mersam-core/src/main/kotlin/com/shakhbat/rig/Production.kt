package com.shakhbat.rig

import com.mersam.art.Cmd
import com.mersam.art.Ink
import com.mersam.art.P
import com.mersam.art.Picture

/** طريقة التحريك المختارة. */
enum class Method(val ar: String) { BONES("تحريك بالعظام"), FBF("إطار بإطار") }

/**
 * خطة تُعرض على المستخدم قبل المهام الكبيرة (§16): الشخصيات، الخلفية، الطريقة، المدة، FPS، المقاس، الأجزاء، العظام، عدد الإطارات.
 * الوكيل لا يبدأ التنفيذ الكبير إلا بعد الموافقة (أو في الوضع التلقائي إذا فعّله المستخدم).
 */
data class ShotPlan(
    val title: String,
    val method: Method,
    val characters: List<String>,
    val background: String,
    val seconds: Float,
    val fps: Int,
    val width: Int, val height: Int,
    val loop: Boolean,
    val steps: List<String>,
    val parts: Int = 0, val bones: Int = 0,
    val params: Map<String, String> = emptyMap(),
) {
    val frames get() = (seconds * fps).toInt()
    fun summaryAr() = buildString {
        appendLine("الخطة: $title")
        appendLine("• الطريقة: ${method.ar}")
        if (characters.isNotEmpty()) appendLine("• الشخصيات: ${characters.joinToString("، ")}${if (bones > 0) " ($parts جزء، $bones عظمة)" else ""}")
        appendLine("• الخلفية: $background")
        appendLine("• المدة: ${"%.1f".format(seconds)} ثانية × $fps إطار/ثانية = $frames إطار")
        appendLine("• المقاس: ${width}×$height${if (loop) " — حلقة بلا توقف" else ""}")
        steps.forEachIndexed { i, s -> appendLine("${i + 1}. $s") }
    }.trimEnd()
}

/** فهم الأوامر الطبيعية بالعربية للتحريك (الأوامر الحرة، ليست قائمة جاهزة: يستخرج المعاني والأرقام من الجملة). */
object MotionCommand {
    private val words = mapOf(
        "مرة" to 1, "مره" to 1, "واحدة" to 1, "مرتين" to 2, "مرتان" to 2, "ثنتين" to 2, "ثلاث" to 3, "ثلاثة" to 3, "ثلاثه" to 3, "تلات" to 3,
        "أربع" to 4, "اربع" to 4, "خمس" to 5, "ست" to 6, "سبع" to 7, "ثمان" to 8, "تسع" to 9, "عشر" to 10,
    )

    fun normalizeDigits(s: String) = s.map { c -> if (c in '٠'..'٩') ('0' + (c - '٠')) else if (c in '۰'..'۹') ('0' + (c - '۰')) else c }.joinToString("")

    fun countNear(text: String, verbRegex: Regex): Int? {
        val t = normalizeDigits(text)
        val m = verbRegex.find(t) ?: return null
        val after = t.substring(m.range.last + 1).take(18)
        Regex("(\\d+)").find(after)?.let { return it.groupValues[1].toInt() }
        for ((w, n) in words.entries.sortedByDescending { it.key.length }) if (after.contains(w)) return n
        return 1
    }

    fun seconds(text: String): Float? {
        val t = normalizeDigits(text)
        Regex("(\\d+(?:\\.\\d+)?)\\s*(ثانية|ثانيه|ثواني|ثوان|ث\\b|sec|s\\b)").find(t)?.let { return it.groupValues[1].toFloat() }
        Regex("(\\d+(?:\\.\\d+)?)\\s*(دقيقة|دقيقه|دقائق)").find(t)?.let { return it.groupValues[1].toFloat() * 60f }
        if (t.contains("دقيقة") || t.contains("دقيقه")) return 60f
        return null
    }

    fun ratio(text: String): Pair<Int, Int> {
        val t = normalizeDigits(text)
        return when {
            t.contains("9:16") || t.contains("9/16") || t.contains("طولي") -> 1080 to 1920
            t.contains("1:1") || t.contains("مربع") -> 1080 to 1080
            t.contains("4:3") -> 1440 to 1080
            else -> 1920 to 1080
        }
    }

    /** يحلل الأمر إلى خطة. يرجع null إذا الأمر ليس طلب تحريك مفهوماً (عندها يسأل الوكيل بدل التخمين). */
    fun plan(text: String): ShotPlan? {
        val t = normalizeDigits(text)
        val (w, h) = ratio(t)
        val fps = Regex("(\\d+)\\s*(fps|إطار|اطار|فريم)").find(t)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(6, 60) ?: 24
        val loop = listOf("تكرر", "يتكرر", "بلا توقف", "باستمرار", "حلقة", "لوب", "loop").any { t.contains(it) }
        if (t.contains("قطرة") || t.contains("قطره") || t.contains("قطرات")) {
            val blood = t.contains("دم")
            val bounce = listOf("ترتد", "ارتداد", "تنط", "ترش").any { t.contains(it) }
            val secs = seconds(t) ?: 15f
            return ShotPlan(
                title = if (blood) "قطرة دم تسقط" else "قطرة تسقط", method = Method.FBF, characters = emptyList(),
                background = "سطح فاتح بسيط ومصدر في الأعلى", seconds = secs, fps = fps, width = w, height = h, loop = loop || true,
                steps = listOf("رسم مصدر القطرة", "تكوّن القطرة ببطء (كثافة الدم)", "تمطط العنق اللزج ثم الانفصال", "سقوط متسارع بالجاذبية حتى أسفل الإطار",
                    if (bounce) "ارتداد عند الملامسة" else "بدون ارتداد (غير مطلوب)", "حلقة: آخر إطار يتصل بالأول"),
                params = mapOf("liquid" to if (blood) "blood" else "water", "bounce" to bounce.toString()),
            )
        }
        val who = Cast.byName(t)
        val jumps = if (Regex("يقفز|يقفزان|قفز|ينط|نط").containsMatchIn(t)) countNear(t, Regex("يقفز|قفزات|قفز|ينط|نط")) else null
        val toEnd = Regex("نهاية الصفحة|نهايه الصفحه|آخر الصفحة|اخر الصفحة|نهاية المشهد|طرف الصفحة|إلى النهاية|الى النهاية").containsMatchIn(t)
        val walk = Regex("يمشي|يتحرك|يروح|يركض|يتمشى|يذهب").containsMatchIn(t)
        if (who == null && jumps == null && !walk) return null
        val ch = who ?: Cast.LUZ
        val steps = mutableListOf<String>()
        jumps?.let { n -> repeat(n) { i -> steps += "قفزة ${i + 1}: تحضير، إقلاع، صعود، هبوط، تلامس (ضغط وتمدد)" } }
        if (walk || toEnd) steps += if (toEnd) "يمشي من مكانه إلى نهاية الصفحة (وزن وتوازن وأقواس)" else "يمشي للأمام"
        val est = (jumps ?: 0) * 1.14f + (if (walk || toEnd) 4.5f else 0f) + 0.5f
        val data = CharacterBuilder.build(ch, View.SIDE)
        return ShotPlan(
            title = "${ch.nameAr}: " + steps.joinToString(" ثم ") { it.substringBefore(":") }, method = Method.BONES, characters = listOf(ch.nameAr),
            background = "غرفة بسيطة بمنظور صحيح بأسلوب الرسم", seconds = seconds(t) ?: est, fps = fps, width = w, height = h, loop = loop,
            steps = steps.ifEmpty { listOf("حركة بسيطة") }, parts = data.slots.size, bones = data.bones.size,
            params = mapOf("character" to ch.id, "jumps" to (jumps ?: 0).toString(), "toEnd" to toEnd.toString(), "walk" to (walk || toEnd).toString()),
        )
    }
}

/** مشهد بالعظام: شخصية + خلفية + كاميرا، يعطي صورة لكل إطار. */
class BoneShot(val plan: ShotPlan, val design: CharacterDesign, val view: View, val clip: Clip, val cam: Camera, val background: List<Ink>) {
    val data = CharacterBuilder.build(design, view).let { it.copy(animations = it.animations + ("shot" to clip.toAnimation("shot"))) }
    val skeleton = Skeleton(data)
    private val player = Player(skeleton).apply { set(0, Track(data.animations.getValue("shot"), plan.loop)) }

    fun poseAt(frame: Int) = player.pose(frame / plan.fps.toFloat())
    fun picture(frame: Int): Picture { poseAt(frame); return Picture(cam.width, cam.height, 0xFFF4EFE6.toInt(), background + RigRender.items(skeleton, cam).filterIsInstance<DrawItem.Vec>().map { it.ink }) }

    /** عيّنة للفحص الآلي: موضع الجذر وارتفاع الحوض وتحجيم الجذع لكل إطار. */
    data class Sample(val frame: Int, val rootX: Float, val rootY: Float, val hipsDy: Float, val bodySx: Float, val bodySy: Float, val footY: Float)
    fun samples(): List<Sample> = (0 until plan.frames).map { f ->
        poseAt(f)
        val r = skeleton.bone("root"); val hp = skeleton.bone("hips"); val b = skeleton.bone("body")
        Sample(f, r.x, r.y, hp.y - hp.data.y, b.scaleX, b.scaleY, minOf(skeleton.bone("footL").world.ty, skeleton.bone("footR").world.ty))
    }

    companion object {
        /** يبني اللقطة من الخطة: القفزات ثم المشي إلى نهاية الصفحة. */
        fun fromPlan(plan: ShotPlan): BoneShot {
            val d = Cast.ALL.first { it.id == plan.params["character"] }
            val zoom = plan.height * 0.4f / d.height
            val cam = Camera(plan.width, plan.height, originX = plan.width / 2f, originY = plan.height * 0.86f, zoom = zoom)
            val halfWorld = plan.width / 2f / zoom
            val startX = -halfWorld * 0.62f
            val endX = halfWorld - d.headRx * 1.3f
            var clip = Clip().apply { key("root", Prop.TRANSLATE, 0f, startX, 0f) } then (Motion.breathe(0.4f, 0.4f))
            val jumps = plan.params["jumps"]?.toIntOrNull() ?: 0
            if (jumps > 0) clip = clip then Motion.jump(jumps, height = d.height * 0.36f, travel = 0f, crouch = d.hipY * 0.22f, startX = startX)
            if (plan.params["walk"] == "true") clip = clip then Motion.walk(startX, if (plan.params["toEnd"] == "true") endX else startX + halfWorld * 0.5f)
            clip = clip with Motion.blink(at = 0.9f) with Motion.expression("smile", 0.2f)
            val secs = maxOf(plan.seconds, clip.length + 0.3f)
            val p2 = plan.copy(seconds = secs)
            return BoneShot(p2, d, View.SIDE, clip, cam, Backdrop.room(plan.width, plan.height, cam.originY))
        }
    }
}

/** خلفيات بسيطة بأسلوب الرسم: هندسية بمنظور صحيح لكن بخط اليد نفسه (ليست رسماً هندسياً جافاً). */
object Backdrop {
    private val LINE = 0xFF1B1B1F.toInt()
    fun room(w: Int, h: Int, floorY: Float): List<Ink> {
        val W = w.toFloat(); val H = h.toFloat()
        fun poly(vararg p: Pair<Float, Float>) = listOf(Cmd.Move(P(p[0].first, p[0].second))) + p.drop(1).map { Cmd.Line(P(it.first, it.second)) } + Cmd.Close
        val out = ArrayList<Ink>()
        out += Ink(poly(0f to 0f, W to 0f, W to floorY - H * 0.06f, 0f to floorY - H * 0.06f), 0xFFE9DFC8.toInt(), null, 0f, "جدار")
        out += Ink(poly(0f to floorY - H * 0.06f, W to floorY - H * 0.06f, W to H, 0f to H), 0xFFB9A58A.toInt(), LINE, 4f, "أرضية")
        // خطوط الأرضية تتجه لنقطة تلاشٍ في منتصف الأفق (منظور نقطة واحدة)
        val vx = W / 2; val vy = H * 0.35f
        for (i in -6..6) {
            val bx = W / 2 + i * W * 0.16f
            val t = (floorY - H * 0.06f - vy) / (H - vy)
            val tx = vx + (bx - vx) * t
            out += Ink(listOf(Cmd.Move(P(tx, floorY - H * 0.06f)), Cmd.Line(P(bx, H))), null, 0x55000000, 2.5f, "خط أرضية")
        }
        out += Ink(poly(0f to floorY - H * 0.085f, W to floorY - H * 0.085f, W to floorY - H * 0.06f, 0f to floorY - H * 0.06f), 0xFF8C6E52.toInt(), LINE, 4f, "إطار الجدار")
        // نافذة
        val wx = W * 0.62f; val wy = H * 0.12f; val ww = W * 0.18f; val wh = H * 0.3f
        out += Ink(poly(wx to wy, wx + ww to wy, wx + ww to wy + wh, wx to wy + wh), 0xFFBFE3F0.toInt(), LINE, 5f, "نافذة")
        out += Ink(listOf(Cmd.Move(P(wx + ww / 2, wy)), Cmd.Line(P(wx + ww / 2, wy + wh)), Cmd.Move(P(wx, wy + wh / 2)), Cmd.Line(P(wx + ww, wy + wh / 2))), null, LINE, 4f, "إطار النافذة")
        // لوحة على الجدار
        val px = W * 0.16f; val py = H * 0.16f
        out += Ink(poly(px to py, px + W * 0.12f to py, px + W * 0.12f to py + H * 0.18f, px to py + H * 0.18f), 0xFFF2C46B.toInt(), LINE, 5f, "لوحة")
        return out
    }
}
