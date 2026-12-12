package com.mersam.makari

import com.mersam.art.Backgrounds
import com.mersam.art.Camera
import com.mersam.art.Cast
import com.mersam.art.Expr
import com.mersam.art.Line
import com.mersam.art.Poses
import com.mersam.art.Role
import com.mersam.art.Shot
import com.mersam.art.TimeOfDay
import com.mersam.util.JObj
import com.mersam.util.Json

/** مشهد = مجموعة لقطات في مكان واحد. */
data class SceneSpec(val id: String, val title: String, val shots: List<Shot>)

/** القصة الكاملة الجاهزة للإنتاج: سيناريو مقسم إلى مشاهد ولقطات بتوقيت وحوار وكاميرا. */
data class Story(val title: String, val logline: String, val scenes: List<SceneSpec>, val source: String) {
    val shots: List<Shot> get() = scenes.flatMap { it.shots }
    val seconds: Float get() = shots.sumOf { it.seconds.toDouble() }.toFloat()
    val characters: List<String> get() = shots.flatMap { s -> s.roles.map { it.character } }.distinct()

    /** السيناريو مكتوباً للمراجعة. */
    fun scriptAr(): String = buildString {
        append("«$title»\n$logline\n")
        var n = 1
        for (sc in scenes) {
            append("\nالمشهد ${sc.id}: ${sc.title}\n")
            for (s in sc.shots) {
                append("  لقطة $n (${"%.1f".format(s.seconds)} ث، ${Backgrounds.info(s.place).ar}، كاميرا ${s.camera.ar}): ${s.title}\n")
                for (l in s.lines) append("    ${Understand.nameAr(l.speaker)}: ${l.text}\n")
                n++
            }
        }
    }

    fun toJson(): Map<String, Any?> = mapOf(
        "title" to title, "logline" to logline, "source" to source,
        "scenes" to scenes.map { sc -> mapOf("id" to sc.id, "title" to sc.title, "shots" to sc.shots.map(StoryIO::shotJson)) }
    )
}

/** قراءة وكتابة القصة بصيغة JSON (للحفظ ولقبول خطط النماذج بعد التحقق الصارم). */
object StoryIO {
    fun shotJson(s: Shot): Map<String, Any?> = mapOf(
        "id" to s.id, "title" to s.title, "place" to s.place, "time" to s.time.name, "seconds" to s.seconds, "caption" to s.caption, "sfx" to s.sfx,
        "camera" to mapOf("zoom0" to s.camera.zoom0, "zoom1" to s.camera.zoom1, "pan0" to s.camera.pan0, "pan1" to s.camera.pan1, "shake" to s.camera.shake),
        "roles" to s.roles.map { r -> mapOf("character" to r.character, "x" to r.x, "toX" to r.toX, "yaw" to r.yaw, "motion" to r.motion, "pose" to r.pose, "expr" to r.expr.name, "size" to r.size, "depth" to r.depth, "ground" to r.ground) },
        "lines" to s.lines.map { l -> mapOf("speaker" to l.speaker, "text" to l.text, "start" to l.start, "end" to l.end) }
    )

    /**
     * يبني القصة من JSON (محفوظ أو من نموذج). كل قيمة تُفحص: الشخصيات من المكتبة فقط، الأماكن من مكتبة الخلفيات،
     * الحركات والوضعيات من المتاح فعلاً، المدد والمواضع ضمن حدود. أي شيء غير معروف يُستبدل بقيمة آمنة ويُسجل تحذيراً.
     */
    fun parse(json: Map<String, Any?>, warnings: MutableList<String> = ArrayList()): Story {
        val o = JObj(json)
        val scenes = o.objs("scenes").mapIndexed { si, sc ->
            val shots = sc.objs("shots").mapIndexed { i, s -> parseShot(s, "${si + 1}.${i + 1}", warnings) }
            SceneSpec(sc.str("id", "${si + 1}"), sc.str("title", "مشهد ${si + 1}"), shots)
        }.filter { it.shots.isNotEmpty() }
        if (scenes.isEmpty()) throw Json.Error("القصة بلا مشاهد صالحة")
        return Story(o.str("title", "بلا عنوان"), o.str("logline"), scenes, o.str("source", "json"))
    }

    private val PLACES = Backgrounds.ALL.map { it.id }.toSet()
    private val MOTIONS = Poses.ALL.map { it.id }.toSet()
    private val POSES = setOf("stand", "crossed", "crossed_arms", "think", "wave", "point", "sad", "sit", "sleep", "surprised", "scared", "angry", "talk")

    fun parseShot(s: JObj, defId: String, warn: MutableList<String>): Shot {
        var place = s.str("place", "plain")
        if (place !in PLACES) { warn += "مكان غير معروف «$place» → ${Backgrounds.guess(Understand.norm(place)) ?: "plain"}"; place = Backgrounds.guess(Understand.norm(place)) ?: "plain" }
        val time = runCatching { TimeOfDay.valueOf(s.str("time", "DAY").uppercase()) }.getOrDefault(TimeOfDay.DAY)
        val sec = s.float("seconds", 4f).coerceIn(1f, 20f)
        val roles = s.objs("roles").mapNotNull { r ->
            val id = r.str("character")
            if (Cast.byId(id) == null) { warn += "شخصية غير موجودة «$id» حُذفت من اللقطة"; return@mapNotNull null }
            var motion = r.strOrNull("motion")
            if (motion != null && motion !in MOTIONS) { warn += "حركة غير متاحة «$motion» → واقف"; motion = null }
            var pose = r.strOrNull("pose")
            if (pose != null && pose !in POSES) { warn += "وضعية غير متاحة «$pose» → واقف"; pose = null }
            val expr = runCatching { Expr.valueOf(r.str("expr", "NEUTRAL").uppercase()) }.getOrDefault(Expr.NEUTRAL)
            Role(id, r.float("x", 0.5f).coerceIn(0.05f, 0.95f), r.float("toX", r.float("x", 0.5f)).coerceIn(0.02f, 0.98f), r.float("yaw", 0f).coerceIn(-180f, 180f),
                motion, pose, expr, r.float("size", 0.62f).coerceIn(0.2f, 1.2f), r.float("depth", 0f).coerceIn(0f, 1f), r.strOrNull("ground"))
        }.distinctBy { it.character }
        val ids = roles.map { it.character }.toSet()
        val lines = s.objs("lines").mapNotNull { l ->
            val sp = l.str("speaker"); val tx = l.str("text").trim()
            if (sp !in ids || tx.isEmpty()) null
            else Line(sp, tx.take(120), l.float("start", 0f).coerceIn(0f, sec), l.float("end", sec).coerceIn(0f, sec))
        }.filter { it.end > it.start }
        val cam = s.obj("camera")
        val camera = if (cam == null) Camera() else Camera(cam.float("zoom0", 1f).coerceIn(0.8f, 2.5f), cam.float("zoom1", 1f).coerceIn(0.8f, 2.5f), cam.float("pan0", 0.5f).coerceIn(0f, 1f), cam.float("pan1", 0.5f).coerceIn(0f, 1f), cam.float("shake", 0f).coerceIn(0f, 2f))
        return Shot(s.str("id", defId), s.str("title", "لقطة"), place, time, roles, lines, camera, sec, s.strs("sfx"), s.strOrNull("caption"))
    }
}

/**
 * كاتب القصص المحلي: يعمل بلا مزود ولا إنترنت. يبني سيناريو كوميدياً قصيراً بلهجة عراقية من فهم الطلب،
 * مقسماً إلى مشاهد ولقطات، بحوارات ومؤثرات وكاميرا، ثم يضبط المدد على المدة المطلوبة.
 */
object StoryWriter {
    private fun two(a: String, b: String, place: String, title: String, sec: Float, lines: List<Pair<String, String>>, ma: String? = "talk", mb: String? = "idle", ea: Expr = Expr.NEUTRAL, eb: Expr = Expr.NEUTRAL, time: TimeOfDay = TimeOfDay.DAY, cam: Camera = Camera(1f, 1.08f), sfx: List<String> = emptyList(), caption: String? = null): Shot {
        val ls = timeLines(lines, sec)
        return Shot("", title, place, time, listOf(Role(a, 0.36f, yaw = -28f, motion = ma, expr = ea), Role(b, 0.64f, yaw = 28f, motion = mb, expr = eb)), ls, cam, sec, sfx, caption)
    }

    /** يوزع الحوار على مدة اللقطة بحسب طول كل جملة، مع فراغ قصير بين الجمل. */
    fun timeLines(lines: List<Pair<String, String>>, sec: Float): List<Line> {
        if (lines.isEmpty()) return emptyList()
        val total = lines.sumOf { it.second.length + 6 }.toFloat()
        var t = 0.25f; val usable = sec - 0.5f
        return lines.map { (sp, tx) -> val d = usable * (tx.length + 6) / total; Line(sp, tx, t, (t + d - 0.15f).coerceAtLeast(t + 0.4f)).also { t += d } }
    }

    fun write(i: Intent): Story {
        val cs = i.characters.ifEmpty { listOf("adomi", "makari") }
        val a = cs[0]; val b = cs.getOrElse(1) { if (a == "makari") "adomi" else "makari" }
        val story = when (i.theme) {
            "school_late" -> schoolLate(a, b)
            "rain" -> rain(a, b)
            "market" -> market(a, b, i.place ?: "market")
            else -> generic(a, b, i)
        }
        return fit(story, i.seconds ?: story.seconds)
    }

    /** يضبط مدد اللقطات على المدة المطلوبة (كل لقطة بين 2.5 و12 ثانية) ويعيد توقيت الحوار. */
    fun fit(s: Story, target: Float): Story {
        val k = (target / s.seconds).coerceIn(0.4f, 3f)
        var n = 0
        val scenes = s.scenes.map { sc -> sc.copy(shots = sc.shots.map { sh ->
            n++
            val sec = (sh.seconds * k).coerceIn(2.5f, 12f)
            val f = sec / sh.seconds
            sh.copy(id = "$n", seconds = sec, lines = sh.lines.map { it.copy(start = it.start * f, end = it.end * f) })
        }) }
        return s.copy(scenes = scenes)
    }

    private fun schoolLate(a: String, b: String): Story {
        val A = Understand.nameAr(a); val B = Understand.nameAr(b)
        val s1 = SceneSpec("1", "الصبح بالبيت", listOf(
            Shot("", "$A نايم والمنبه يرن", "bedroom", TimeOfDay.DAY, listOf(Role(a, 0.31f, yaw = 0f, pose = "sleep", expr = Expr.SLEEP, size = 0.5f, ground = "bed")), emptyList(), Camera(1.15f, 1.3f, 0.2f, 0.25f), 4.5f, listOf("alarm"), "الساعة سبعة ونص الصبح"),
            Shot("", "$A يصحى مفزوع", "bedroom", TimeOfDay.DAY, listOf(Role(a, 0.42f, yaw = -15f, motion = "jump", expr = Expr.SURPRISED)), timeLines(listOf(a to "يا ويلي! الساعة ثمانية! تأخرت!"), 4f), Camera(1.25f, 1.25f, 0.35f, 0.35f, shake = 0.6f), 4f, listOf("boing")),
        ))
        val s2 = SceneSpec("2", "فطور على السريع", listOf(
            two(a, b, "kitchen", "$B يستعجله و$A ياكل بسرعة", 6f, listOf(b to "$A! الباص راح من زمان!", a to "بس لقمة وحدة... لقمتين... ثلاث!"), ma = "eat", mb = "talk", ea = Expr.HAPPY, eb = Expr.WORRIED),
        ))
        val s3 = SceneSpec("3", "سباق بالشارع", listOf(
            Shot("", "$A يركض والكاميرا وراه", "street", TimeOfDay.DAY, listOf(Role(a, 0.15f, 0.82f, yaw = -72f, motion = "run", expr = Expr.SCARED), Role(b, 0.05f, 0.65f, yaw = -72f, motion = "run", expr = Expr.WORRIED, depth = 0.4f)), timeLines(listOf(b to "على كيفك! انتظرني!"), 5f), Camera(1f, 1f, 0f, 0.9f), 5f, listOf("whoosh")),
            Shot("", "$A يطيح على وجهه", "street", TimeOfDay.DAY, listOf(Role(a, 0.45f, yaw = -60f, motion = "fall", expr = Expr.CRY), Role(b, 0.7f, yaw = 40f, motion = "laugh", expr = Expr.LAUGH)), timeLines(listOf(a to "آخ! منو حاط هالحجارة هنا؟", b to "هههه هاي الحجارة من أيام جدك!"), 5f), Camera(1.1f, 1.3f, 0.45f, 0.5f, shake = 0.4f), 5f, listOf("thud", "laugh")),
        ))
        val s4 = SceneSpec("4", "باب المدرسة", listOf(
            two(a, b, "school", "الباب مسدود", 5.5f, listOf(a to "الباب مسدود! شنسوي هسه؟", b to "عندي فكرة... نكول للأستاذ إن الساعة نامت!"), ma = "sad", mb = "think", ea = Expr.SAD, eb = Expr.THINK),
        ))
        val s5 = SceneSpec("5", "بالصف", listOf(
            Shot("", "الأستاذ يسأل", "classroom", TimeOfDay.DAY, listOf(Role("teacher", 0.78f, yaw = 35f, motion = "talk", expr = Expr.ANGRY), Role(a, 0.33f, yaw = -30f, pose = "scared", expr = Expr.WORRIED), Role(b, 0.52f, yaw = -20f, motion = "idle", expr = Expr.WORRIED, depth = 0.3f)), timeLines(listOf("teacher" to "$A! ليش متأخر هالمرة؟", a to "أستاذ... الساعة هي الي نامت، مو آني!"), 6f), Camera(1f, 1.15f, 0.5f, 0.45f), 6f),
            Shot("", "الكل يضحك", "classroom", TimeOfDay.DAY, listOf(Role("teacher", 0.78f, yaw = 35f, motion = "laugh", expr = Expr.LAUGH), Role(a, 0.33f, yaw = -10f, motion = "laugh", expr = Expr.LAUGH), Role(b, 0.52f, yaw = -10f, motion = "dance", expr = Expr.HAPPY, depth = 0.3f)), timeLines(listOf("teacher" to "زين، باجر جيب الساعة وياك حتى أعاقبها هي!"), 5f), Camera(1.2f, 1f, 0.5f, 0.5f), 5f, listOf("laugh")),
            two(a, b, "classroom", "الختام", 4.5f, listOf(b to "وباجر شتسوي؟", a to "باجر أنام بالمدرسة من البارحة!"), ma = "wave", mb = "laugh", ea = Expr.HAPPY, eb = Expr.LAUGH, caption = "النهاية"),
        ))
        return Story("$A يتأخر عالمدرسة", "$A ينام وينسى المنبه، ويركض ويا $B حتى يلحق المدرسة، وتصير مواقف تضحك.", listOf(s1, s2, s3, s4, s5), "offline:school_late")
    }

    private fun rain(a: String, b: String): Story {
        val A = Understand.nameAr(a); val B = Understand.nameAr(b)
        return Story("$A والمطر", "$A ينسى المظلة و$B يحاول يساعده.", listOf(
            SceneSpec("1", "الطريق", listOf(
                two(a, b, "street", "السماء تغيم", 5f, listOf(a to "شوف الغيوم! راح تمطر؟", b to "لا لا، الجو حلو"), ea = Expr.WORRIED, eb = Expr.HAPPY, time = TimeOfDay.SUNSET),
                Shot("", "المطر يبدي ويركضون", "street", TimeOfDay.SUNSET, listOf(Role(a, 0.15f, 0.8f, yaw = -72f, motion = "run", expr = Expr.SCARED), Role(b, 0.05f, 0.6f, yaw = -72f, motion = "run", expr = Expr.SURPRISED, depth = 0.4f)), timeLines(listOf(a to "قلتلك راح تمطر!"), 5f), Camera(1f, 1f, 0f, 0.9f), 5f, listOf("rain")),
            )),
            SceneSpec("2", "البيت", listOf(two(a, b, "living", "يتنشفون ويضحكون", 5f, listOf(b to "صرنا مثل البط!", a to "باجر آني أجيب المظلة"), ma = "laugh", mb = "laugh", ea = Expr.LAUGH, eb = Expr.LAUGH, caption = "النهاية"))),
        ), "offline:rain")
    }

    private fun market(a: String, b: String, place: String): Story {
        val A = Understand.nameAr(a); val B = Understand.nameAr(b)
        return Story("$A بالسوق", "$A يروح يتسوق وينسى شنو يريد.", listOf(
            SceneSpec("1", "السوق", listOf(
                two(a, b, place, "وصول السوق", 5f, listOf(b to "شنو وصتك أمك تجيب؟", a to "طماطة... لا، تفاح... لا، نسيت!"), ma = "think", ea = Expr.CONFUSED, eb = Expr.NEUTRAL),
                two(a, b, place, "يشتري كلشي", 5f, listOf(a to "خل أجيب كلشي حتى ما أغلط", b to "هسه تشيل كل هاي وحدك؟"), ma = "dance", mb = "talk", ea = Expr.HAPPY, eb = Expr.SURPRISED),
                Shot("", "$A يطيح من الثقل", place, TimeOfDay.DAY, listOf(Role(a, 0.45f, yaw = -40f, motion = "fall", expr = Expr.CRY), Role(b, 0.7f, yaw = 40f, motion = "laugh", expr = Expr.LAUGH)), timeLines(listOf(b to "قلتلك!"), 4f), Camera(1.1f, 1.25f), 4f, listOf("thud"), "النهاية"),
            ))), "offline:market")
    }

    /** قصة عامة بثلاث لحظات (تقديم، موقف، نهاية) من المكان والحركة المذكورين. */
    private fun generic(a: String, b: String, i: Intent): Story {
        val A = Understand.nameAr(a); val B = Understand.nameAr(b)
        val place = i.place ?: "park"
        val act = i.motion ?: "dance"
        val actAr = Understand.motionAr(act)
        val travel = act == "walk" || act == "run"
        return Story("$A و$B", "مغامرة قصيرة في ${Backgrounds.info(place).ar}.", listOf(
            SceneSpec("1", Backgrounds.info(place).ar, listOf(
                two(a, b, place, "لقاء", 5f, listOf(a to "هلو $B! شلونك اليوم؟", b to "تمام! شنسوي اليوم؟"), ma = "wave", mb = "wave", ea = Expr.HAPPY, eb = Expr.HAPPY, time = i.time),
                Shot("", "$A $actAr", place, i.time, listOf(Role(a, if (travel) 0.15f else 0.42f, if (travel) 0.8f else 0.42f, yaw = if (travel) -72f else -15f, motion = act, expr = Expr.HAPPY), Role(b, 0.72f, yaw = 30f, motion = "laugh", expr = Expr.LAUGH, depth = 0.3f)), timeLines(listOf(b to "شوفوا $A شلون $actAr!"), 5f), if (travel) Camera(1f, 1f, 0.1f, 0.8f) else Camera(1f, 1.15f), 5f),
                two(a, b, place, "النهاية", 4.5f, listOf(a to "يوم حلو!", b to "باجر نعيدها!"), ma = "laugh", mb = "wave", ea = Expr.LAUGH, eb = Expr.HAPPY, time = i.time, caption = "النهاية"),
            ))), "offline:generic")
    }

    /** اختبار المفاصل للوضع C: لقطات قصيرة على خلفية سادة تثني الكوع والركبة وتلف الرأس والجسم. */
    fun rigTest(c: String): Story {
        val n = Understand.nameAr(c)
        fun s(title: String, motion: String, sec: Float, yaw: Float = -20f) = Shot("", title, "plain", TimeOfDay.DAY, listOf(Role(c, 0.4f, yaw = yaw, motion = motion, expr = Expr.HAPPY, size = 0.72f)), emptyList(), Camera(), sec)
        return Story("تجهيز $n للتحريك", "أوراق مرجعية كاملة لـ$n، وطبقات أجزاء مربوطة بالعظام، واختبار المفاصل.", listOf(SceneSpec("1", "اختبار المفاصل", listOf(
            s("ثني الكوع: تلويح", "wave", 2f), s("الساقان والركبتان: مشي", "walk", 2f, -70f), s("ثني الورك والركبة: جلوس", "sit_down", 1.6f),
            s("الضغط والمط: قفزة", "jump", 1.6f), s("الرأس والجذع: تفكير", "think", 2f, 30f)))), "rig_test")
    }

    /** لقطة واحدة لطلبات الصورة والسكتش والمشهد والتحريك القصير. */
    fun single(i: Intent): Story {
        val cs = i.characters
        val place = i.place ?: if (i.mode == Mode.SKETCH || i.mode == Mode.CHARACTER || cs.isNotEmpty() && i.place == null && i.mode != Mode.SCENE) "plain" else "park"
        val motion = i.motion?.takeIf { i.mode == Mode.ANIMATE || i.mode == Mode.SCENE && i.frameByFrame }
        val still = i.mode != Mode.ANIMATE
        val travel = motion == "walk" || motion == "run"
        val roles = cs.mapIndexed { k, c ->
            val n = cs.size
            val x = if (n == 1) 0.5f else 0.3f + 0.4f * k / (n - 1)
            val yaw = if (n == 1) (if (travel) -72f else -20f) else if (k < n / 2) -28f else 28f
            val pose = i.pose ?: if (still && n >= 2 && i.motion == "talk") "talk" else if (still && n == 1 && i.motion == null) "crossed_arms" else null
            val keyPose = if (still) (pose ?: stillPose(i.motion)) else null
            val mo = if (still) (if (keyPose == null) i.motion else null) else (motion ?: "idle")
            Role(c, if (travel && k == 0 && !still) 0.12f else x, if (travel && k == 0 && !still) 0.85f else x, yaw, mo, keyPose,
                i.expr ?: Expr.HAPPY, size = if (i.motion == "sleep") 0.5f else if (place == "plain") 0.78f else 0.62f, ground = if (i.motion == "sleep" && place == "bedroom") "bed" else null, phase = if (still && mo != null) 0.3f else 0f)
        }
        val sec = if (still) 0.5f else (i.seconds ?: if (travel) 4f else 3f).coerceIn(1f, 20f)
        val cam = if (travel && !still) Camera(1f, 1f, 0.1f, 0.85f) else Camera()
        val shot = Shot("1", i.text.take(40), place, i.time, roles, emptyList(), cam, sec)
        return Story(i.text.take(40), i.summaryAr(), listOf(SceneSpec("1", "لقطة", listOf(shot))), "single:${i.mode.code}")
    }

    /** وضعية ثابتة تعبر عن الفعل في صورة واحدة (لقطة «مفتاحية» من منتصف الحركة). */
    private fun stillPose(m: String?): String? = when (m) {
        "sleep" -> "sleep"; "sit_down" -> "sit"; "think" -> "think"; "sad" -> "sad"; "wave" -> "wave"; "talk" -> "talk"; null -> null; else -> null
    }
}
