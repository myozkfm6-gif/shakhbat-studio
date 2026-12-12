package com.mersam.makari

import com.mersam.art.Backgrounds
import com.mersam.art.Camera
import com.mersam.art.Cast
import com.mersam.art.CharacterSpec
import com.mersam.art.Expr
import com.mersam.art.FrameRenderer
import com.mersam.art.Ik
import com.mersam.art.Level
import com.mersam.art.P
import com.mersam.art.Picture
import com.mersam.art.Pose
import com.mersam.art.Poses
import com.mersam.art.Rig
import com.mersam.art.Rigging
import com.mersam.art.Role
import com.mersam.art.Shot
import com.mersam.art.Sheets
import com.mersam.art.TimeOfDay
import com.mersam.util.JObj

/** نتيجة أداة: نجاح أو فشل بوصف عربي، وبيانات قابلة للفحص. */
data class ToolResult(val ok: Boolean, val ar: String, val data: Map<String, Any?> = emptyMap())

/** مدخل أداة: الاسم، الوصف، النوع (text/number/bool/object)، وإلزاميته. */
data class Param(val name: String, val ar: String, val type: String = "text", val required: Boolean = false)

/**
 * بيئة تنفيذ الأدوات: المشروع الحالي، مسودة القصة، الشخصيات المخصصة، الهيكل العظمي الجاري بناؤه، وستوديو المنصة
 * (على أندرويد: حفظ الإطارات والصوت والتصدير). الأدوات تعدل هذه الحالة فعلاً، ولا تكتفي بوصف ما ستفعله.
 */
class ToolCtx(
    var production: Production? = null,
    val output: Output = Output(),
    val studio: Studio? = null,
    val newId: () -> String = { "t" + System.nanoTime().toString(36) },
) {
    var story: Story? = null
    var renderer: FrameRenderer? = null
    val characters = LinkedHashMap<String, CharacterSpec>()
    val bones = ArrayList<Rigging.BoneSpec>()
    val bind = LinkedHashMap<String, String>()
    val log = ArrayList<String>()
    fun spec(id: String): CharacterSpec = characters[id] ?: production?.locked?.get(id) ?: Cast.byId(id) ?: throw ToolError("الشخصية «$id» غير موجودة")
}

class ToolError(msg: String) : Exception(msg)

/** أداة موثقة: اسمها ومكانها ووظيفتها ومدخلاتها ومخرجاتها وطريقة تنفيذها وأخطاؤها وأمثلة أوامرها، ودالة تنفيذها الحقيقية. */
class Tool(
    val name: String, val ar: String, val where: String, val does: String,
    val inputs: List<Param>, val outputs: String, val how: String, val mistakes: String,
    val whenUse: String, val whenNot: String, val examples: List<String>,
    val run: (ToolCtx, JObj) -> ToolResult,
) {
    fun docAr(): String = buildString {
        append("# أداة $name — $ar\nكلمات: $name، $ar، ${examples.joinToString("، ")}\n\n")
        append("## المكان\n$where\n\n## الوظيفة\n$does\n\n")
        append("## المدخلات\n").append(if (inputs.isEmpty()) "لا شيء" else inputs.joinToString("\n") { "- ${it.name} (${it.type}${if (it.required) "، إلزامي" else ""}): ${it.ar}" }).append("\n\n")
        append("## المخرجات\n$outputs\n\n## طريقة التنفيذ\n$how\n\n## الأخطاء الشائعة\n$mistakes\n\n")
        append("## متى تستخدم\n$whenUse\n\n## متى لا تستخدم\n$whenNot\n\n## أمثلة أوامر\n").append(examples.joinToString("\n") { "- «$it»" }).append('\n')
    }
}

/**
 * سجل أدوات مكاري (Tool Calling): كل أداة من قائمة المواصفات تنفذ عملية حقيقية على المحرك وتعيد نجاحاً أو فشلاً واضحاً.
 * [run] يتحقق من المدخلات الإلزامية وأنواعها وحالة المشروع قبل التنفيذ، ويلتقط أي استثناء كفشل موصوف.
 */
object Tools {
    private fun need(ctx: ToolCtx): Production = ctx.production ?: throw ToolError("ماكو مشروع حالي. استعمل create_project أو create_animation أولاً.")
    private fun needStory(ctx: ToolCtx): Story = ctx.story ?: ctx.production?.story ?: throw ToolError("ماكو قصة. استعمل create_story أولاً.")
    private fun needStudio(ctx: ToolCtx): Studio = ctx.studio ?: throw ToolError("هذي الأداة تحتاج ستوديو الجهاز (الصوت والملفات) ومتاحة داخل التطبيق فقط.")
    private fun level(s: String?, def: Level): Level = s?.let { n -> Level.entries.firstOrNull { it.name.equals(n, true) || it.ar == n } } ?: def
    private fun time(s: String?): TimeOfDay = s?.let { n -> TimeOfDay.entries.firstOrNull { it.name.equals(n, true) || it.ar == n } } ?: TimeOfDay.DAY
    private fun color(s: String): Int {
        Understand.COLORS[Understand.norm(s).trim()]?.let { return it.first.toInt() }
        val h = s.removePrefix("#"); require(h.length == 6 || h.length == 8) { "اللون «$s» غير مفهوم (اكتب اسماً عربياً أو #RRGGBB)" }
        return (if (h.length == 6) "FF$h" else h).toLong(16).toInt()
    }
    private fun renderer(ctx: ToolCtx, lv: Level): FrameRenderer {
        val r = ctx.renderer
        return if (r != null && r.level == lv) r else FrameRenderer(r?.width ?: ctx.output.width / 2, r?.height ?: ctx.output.height / 2, lv, overrides = ctx.characters + (ctx.production?.locked ?: emptyMap()))
    }
    private fun single(ctx: ToolCtx, a: JObj, lv: Level): ToolResult {
        val who = a.strOrNull("character") ?: "adomi"; ctx.spec(who)
        val motion = a.strOrNull("motion")?.also { m -> Poses.motion(m) ?: throw ToolError("الحركة «$m» غير موجودة") }
        val place = a.strOrNull("place") ?: "plain"
        if (Backgrounds.ALL.none { it.id == place }) throw ToolError("المكان «$place» غير موجود")
        val shot = Shot("tool", "رسم", place, time(a.strOrNull("time")), listOf(Role(who, 0.5f, yaw = -20f, motion = motion, pose = a.strOrNull("pose"), expr = Expr.HAPPY, phase = 0.3f)), seconds = 1f)
        val f = renderer(ctx, lv).render(shot, 0.3f)
        // تعبئة الورق وتعبئة الحبر (بؤبؤ العين) ليست تلويناً
        val neutral = setOf(com.mersam.art.Look.PAPER, com.mersam.art.Palette.COMMON["line"], com.mersam.art.Palette.COMMON["clean"], com.mersam.art.Palette.COMMON["sketch"])
        val fills = f.picture.inks.count { it.fill != null && it.fill !in neutral && it.part != "bg" && it.part != "paper" }
        return ToolResult(true, "${lv.ar}: ${f.picture.inks.size} عنصر حبر" + if (!lv.hasFill) " بلا أي تلوين" else "، $fills منطقة ملونة",
            mapOf("picture" to f.picture, "inks" to f.picture.inks.size, "fills" to fills, "layers" to f.layers.map { it.nameAr }))
    }
    private fun shotIndex(st: Story, a: JObj): Int = (a.numOrNull("shot")?.toInt() ?: 1).also { require(it in 1..st.shots.size) { "اللقطة لازم بين 1 و${st.shots.size}" } } - 1
    private fun replaceShot(st: Story, idx: Int, f: (Shot) -> Shot): Story {
        var k = 0
        return st.copy(scenes = st.scenes.map { sc -> sc.copy(shots = sc.shots.map { if (k++ == idx) f(it) else it }) })
    }

    val ALL: List<Tool> = listOf(
        Tool("analyze_idea", "تحليل الفكرة", "غرفة مكاري (تلقائي مع كل رسالة)", "يفهم نوع الطلب (A–F) والشخصيات والمكان والوقت والحركة والتعبير والمدة والمستوى.",
            listOf(Param("text", "نص الفكرة", required = true)), "النوع، ملخص عربي، والحقول المستنتجة.", "Understand.parse يطبع النص (بدون تشكيل) ويطابق قواميس الأسماء والأماكن والحركات والألوان.",
            "خلط السكتش بالحركة، أو اعتبار سؤال طلب رسم.", "دائماً قبل أي إنتاج.", "لا شيء.", listOf("ارسم سكتش لأدومي يركض", "أريد فيديو عن المدرسة")) { ctx, a ->
            val i = Understand.parse(a.str("text"), ctx.production != null)
            ToolResult(true, i.summaryAr(), mapOf("mode" to i.mode.code, "characters" to i.characters, "place" to i.place, "motion" to i.motion, "level" to i.level?.name, "seconds" to i.seconds))
        },
        Tool("create_project", "إنشاء مشروع", "غرفة مكاري ← لوحة الإنتاج", "ينشئ مشروع إنتاج بمراحله ويقفل هويات الشخصيات وألوانها.",
            listOf(Param("text", "الطلب", required = true)), "معرف المشروع، النوع، عدد الإطارات.", "إذا وُجدت مسودة قصة (create_story) تستعمل؛ وإلا يكتب مكاري القصة المناسبة للنوع.",
            "إنشاء مشروع فيديو بدون قصة واضحة.", "بداية أي عمل.", "للتعديل على مشروع موجود (استعمل apply_color أو render_frame).", listOf("ابدأ مشروع جديد")) { ctx, a ->
            val text = a.str("text"); val i = Understand.parse(text, false)
            val draft = ctx.story
            val p = if (draft != null) Production.create(ctx.newId(), text, i, draft, ctx.output)
            else Makari.start(text, i.copy(start = true), ctx.newId, ctx.output).production ?: throw ToolError("الطلب ما يحتاج إنتاج (نوعه ${i.mode.ar})")
            ctx.characters.forEach { (id, s) -> if (id in p.story.characters) p.locked[id] = s }
            ctx.production = p
            ToolResult(true, "انشأ المشروع «${p.story.title}» (${p.intent.mode.ar})، ${p.frames.size} إطار.", mapOf("id" to p.id, "frames" to p.frames.size, "stages" to p.stagesFor().map { it.name }))
        },
        Tool("create_story", "كتابة القصة", "غرفة مكاري ← لوحة الإنتاج ← السيناريو", "يكتب سيناريو بمشاهد ولقطات وحوار ومؤثرات بمدة محددة.",
            listOf(Param("text", "الفكرة", required = true), Param("seconds", "المدة بالثواني", "number")), "العنوان، المشاهد، اللقطات، المدة، النص.",
            "StoryWriter.write يختار قالباً حسب الموضوع ثم fit يوزع المدة.", "مدة غير واقعية (أقل من ثانيتين للقطة).", "قبل الفيديو.", "للصور الثابتة.", listOf("اكتب قصة عن يوم ممطر")) { ctx, a ->
            var i = Understand.parse(a.str("text"))
            a.numOrNull("seconds")?.let { require(it in 3.0..600.0) { "المدة لازم بين 3 و600 ثانية" }; i = i.copy(seconds = it.toFloat()) }
            val st = StoryWriter.write(i.copy(mode = Mode.VIDEO)); ctx.story = st
            ToolResult(true, "«${st.title}»: ${st.scenes.size} مشاهد، ${st.shots.size} لقطات، ${"%.0f".format(st.seconds)} ثانية.", mapOf("title" to st.title, "scenes" to st.scenes.size, "shots" to st.shots.size, "seconds" to st.seconds, "script" to st.scriptAr()))
        },
        Tool("create_scene", "إضافة مشهد", "لوحة الإنتاج ← السيناريو", "يضيف مشهداً جديداً بلقطة أساسية للشخصيات بمكان ووقت.",
            listOf(Param("title", "عنوان المشهد", required = true), Param("place", "المكان", required = true), Param("time", "الوقت"), Param("seconds", "المدة", "number")), "عدد المشاهد بعد الإضافة.",
            "يبني SceneSpec بلقطة تحوي شخصيات القصة بوضعية وقوف.", "مكان غير موجود بالمكتبة.", "تطوير القصة يدوياً.", "بعد بدء الإنتاج (أنشئ مشروعاً جديداً).", listOf("أضف مشهد بالسوق")) { ctx, a ->
            val st = needStory(ctx); val place = a.str("place")
            if (Backgrounds.ALL.none { it.id == place }) throw ToolError("المكان «$place» غير موجود")
            val chars = st.characters.ifEmpty { listOf("adomi") }
            val roles = chars.mapIndexed { k, c -> Role(c, 0.3f + 0.4f * k / maxOf(1, chars.size - 1).coerceAtLeast(1), yaw = if (k == 0) -25f else 25f, motion = "idle") }
            val sec = (a.numOrNull("seconds")?.toFloat() ?: 4f).coerceIn(1f, 30f)
            val ns = st.copy(scenes = st.scenes + SceneSpec("s${st.scenes.size + 1}", a.str("title"), listOf(Shot("", a.str("title"), place, time(a.strOrNull("time")), roles, seconds = sec))))
            ctx.story = ns
            ToolResult(true, "صار ${ns.scenes.size} مشاهد و${ns.shots.size} لقطات.", mapOf("scenes" to ns.scenes.size, "shots" to ns.shots.size))
        },
        Tool("create_shot", "إضافة لقطة", "لوحة الإنتاج ← السيناريو", "يضيف لقطة لآخر مشهد: شخصية وحركة وتعبير وحوار.",
            listOf(Param("character", "الشخصية", required = true), Param("motion", "الحركة"), Param("line", "جملة حوار"), Param("seconds", "المدة", "number")), "عدد اللقطات.",
            "Shot جديد بمكان آخر مشهد، وتوقيت الحوار يتوزع على المدة.", "حوار أطول من المدة.", "إضافة لحظة للقصة.", "للصورة الواحدة.", listOf("أضف لقطة أدومي يضحك")) { ctx, a ->
            val st = needStory(ctx); val c = a.str("character"); ctx.spec(c)
            val m = a.strOrNull("motion")?.also { Poses.motion(it) ?: throw ToolError("الحركة «$it» غير موجودة") } ?: "talk"
            val last = st.scenes.lastOrNull() ?: throw ToolError("ماكو مشاهد")
            val sec = (a.numOrNull("seconds")?.toFloat() ?: 3f).coerceIn(1f, 20f)
            val lines = a.strOrNull("line")?.let { StoryWriter.timeLines(listOf(c to it), sec) } ?: emptyList()
            val base = last.shots.last()
            val shot = Shot("", "لقطة ${st.shots.size + 1}", base.place, base.time, listOf(Role(c, 0.5f, yaw = -15f, motion = m, expr = Expr.HAPPY)), lines, Camera(1f, 1.1f), sec)
            ctx.story = st.copy(scenes = st.scenes.dropLast(1) + last.copy(shots = last.shots + shot))
            ToolResult(true, "انضافت اللقطة ${ctx.story!!.shots.size}.", mapOf("shots" to ctx.story!!.shots.size))
        },
        Tool("create_storyboard", "لوحة القصة", "لوحة الإنتاج ← لوحة القصة", "يرسم إطار منتصف كل لقطة مصغراً للمراجعة.",
            emptyList(), "صورة لكل لقطة.", "FrameRenderer بمقاس 480×270 عند منتصف زمن اللقطة.", "تخطي المراجعة.", "قبل رسم الإطارات.", "للصورة الواحدة.", listOf("ورّيني لوحة القصة")) { ctx, _ ->
            val st = needStory(ctx); val r = FrameRenderer(480, 270, Level.FLAT, overrides = ctx.characters + (ctx.production?.locked ?: emptyMap()))
            val boards = st.shots.mapIndexed { k, s -> "لقطة ${k + 1}: ${s.title}" to r.render(s, s.seconds / 2).picture }
            ctx.production?.let { p -> ctx.studio?.storyboard(p, boards) }
            ToolResult(true, "انرسمت ${boards.size} لوحة.", mapOf("boards" to boards))
        },
        Tool("create_character", "إنشاء شخصية", "الشخصيات", "ينشئ شخصية مشتقة من شخصية أساسية باسم وألوان جديدة، بهوية مقفلة وبصمة.",
            listOf(Param("base", "الشخصية الأساس", required = true), Param("id", "معرف جديد", required = true), Param("name", "الاسم العربي"), Param("colors", "ألوان {رمز: لون}", "object")), "البصمة واللوحة.",
            "copy على CharacterSpec + recolor لكل رمز.", "رمز لون غير موجود بلوحة الأساس.", "شخصية ثانوية جديدة.", "لتعديل أدومي أو مكاري (استعمل apply_color).", listOf("سوي شخصية بنت جديدة")) { ctx, a ->
            val base = ctx.spec(a.str("base")); val id = a.str("id")
            require(Regex("[a-z][a-z0-9_]{1,23}").matches(id)) { "المعرف لازم حروف إنجليزية صغيرة" }
            if (Cast.byId(id) != null) throw ToolError("المعرف «$id» محجوز")
            var s = base.copy(id = id, nameAr = a.strOrNull("name") ?: id)
            a.obj("colors")?.m?.forEach { (k, v) -> if (k !in s.palette) throw ToolError("الرمز «$k» غير موجود بلوحة ${base.nameAr}"); s = s.recolor(k, color(v.toString())) }
            ctx.characters[id] = s
            ToolResult(true, "انشأت «${s.nameAr}» (بصمة ${s.fingerprint().take(10)}).", mapOf("id" to id, "fingerprint" to s.fingerprint(), "palette" to s.palette))
        },
        Tool("create_model_sheet", "ورقة النموذج", "الشخصيات ← ورقة الشخصية", "يرسم أوراق الشخصية: الدوران، التعابير، الوضعيات، الأفواه، الأيدي، المستويات.",
            listOf(Param("character", "الشخصية", required = true), Param("sheet", "turnaround/expressions/poses/mouths/hands/levels")), "صورة أو صور.",
            "Sheets.* من ملف الشخصية المقفل.", "ورقة باسم خاطئ.", "تصميم الشخصية والمرجع.", "داخل الفيديو.", listOf("ورّيني ورقة تعابير مكاري")) { ctx, a ->
            val s = ctx.spec(a.str("character"))
            val all = mapOf("turnaround" to { Sheets.turnaround(s) }, "expressions" to { Sheets.expressions(s) }, "poses" to { Sheets.poses(s) }, "mouths" to { Sheets.mouths(s) }, "hands" to { Sheets.hands(s) }, "levels" to { Sheets.levels(s) })
            val want = a.strOrNull("sheet")?.let { n -> listOf(n to (all[n] ?: throw ToolError("الورقة «$n» غير موجودة"))) } ?: all.toList()
            val pics = want.map { (n, f) -> n to f() }
            ToolResult(true, "انرسمت ${pics.size} ورقة لـ${s.nameAr}.", mapOf("sheets" to pics))
        },
        Tool("create_background", "إنشاء خلفية", "الخلفيات", "يبني خلفية بمنظورها ونقاط ارتكازها بوقت محدد.",
            listOf(Param("place", "المكان", required = true), Param("time", "نهار/غروب/ليل")), "عدد العناصر ونقاط الارتكاز.",
            "Backgrounds.build بمقاس اللوحة × 1.25 بانوراما.", "مكان غير موجود.", "أي مشهد.", "السكتش البسيط والأوراق.", listOf("خلفية شارع بالليل")) { ctx, a ->
            val id = a.str("place"); if (Backgrounds.ALL.none { it.id == id }) throw ToolError("المكان «$id» غير موجود. المتاح: " + Backgrounds.ALL.joinToString("، ") { it.id })
            val b = Backgrounds.build(id, ctx.output.width * 1.25f, ctx.output.height.toFloat(), time(a.strOrNull("time")))
            ToolResult(true, "${b.nameAr}: ${b.prims.size} عنصر، نقاط ارتكاز: ${b.anchors.keys.joinToString("، ").ifEmpty { "لا يوجد" }}.", mapOf("prims" to b.prims.size, "anchors" to b.anchors.keys.toList()))
        },
        Tool("create_canvas", "تجهيز اللوحة", "استوديو الرسم", "يحدد مقاس لوحة الرسم ومستواها للأدوات التالية.",
            listOf(Param("width", "العرض", "number", true), Param("height", "الارتفاع", "number", true), Param("level", "المستوى")), "المقاس.",
            "FrameRenderer جديد.", "مقاس صغير جداً أو أكبر من 4K.", "قبل رسم سلسلة صور.", "—", listOf("لوحة مربعة 1080")) { ctx, a ->
            val w = a.num("width").toInt(); val h = a.num("height").toInt()
            require(w in 64..3840 && h in 64..3840) { "المقاس لازم بين 64 و3840" }
            ctx.renderer = FrameRenderer(w, h, level(a.strOrNull("level"), ctx.output.level), overrides = ctx.characters)
            ToolResult(true, "اللوحة ${w}×${h} (${ctx.renderer!!.level.ar}).", mapOf("width" to w, "height" to h))
        },
        Tool("create_layer", "طبقات الإطار", "استوديو الرسم ← الطبقات", "يفصل إطار لقطة لطبقات: خلفية، طبقة لكل شخصية، والحوار.",
            listOf(Param("shot", "رقم اللقطة", "number"), Param("t", "الزمن بالثواني", "number")), "أسماء الطبقات وعدد عناصر كل وحدة.",
            "FrameRenderer.render يرجع layers.", "لقطة خارج القصة.", "تجهيز مشروع قابل للتعديل.", "—", listOf("افصل طبقات اللقطة الأولى")) { ctx, a ->
            val st = needStory(ctx); val k = shotIndex(st, a); val s = st.shots[k]
            val f = renderer(ctx, ctx.output.level).render(s, (a.numOrNull("t")?.toFloat() ?: 0f).coerceIn(0f, s.seconds))
            ToolResult(true, f.layers.joinToString("، ") { "${it.nameAr} (${it.inks.size})" }, mapOf("layers" to f.layers.map { it.id }))
        },
        Tool("draw_sketch", "رسم سكتش", "استوديو الرسم", "سكتش أولي: خط الحركة وأشكال البناء بالأزرق والخطوط بالرصاصي، بلا تلوين.",
            listOf(Param("character", "الشخصية"), Param("motion", "الحركة"), Param("pose", "الوضعية"), Param("place", "المكان"), Param("level", "ROUGH أو CLEAN")), "صورة بلا تعبئة.",
            "المستوى ROUGH يحول الأشكال لخطوط بناء.", "تلوين السكتش.", "«سكتش»، «لا تلون».", "الصورة النهائية.", listOf("سكتش لأدومي يركض")) { ctx, a ->
            single(ctx, a, level(a.strOrNull("level"), Level.ROUGH).takeIf { !it.hasFill } ?: Level.ROUGH)
        },
        Tool("draw_line_art", "رسم الخطوط النهائية", "استوديو الرسم", "خطوط سوداء نهائية متناسقة بلا ألوان.",
            listOf(Param("character", "الشخصية"), Param("motion", "الحركة"), Param("pose", "الوضعية"), Param("place", "المكان")), "صورة خطوط.",
            "المستوى LINE_ART.", "فجوات بالخط.", "قبل التلوين اليدوي.", "إذا المطلوب ملون.", listOf("خطوط نهائية لمكاري")) { ctx, a -> single(ctx, a, Level.LINE_ART) },
        Tool("apply_color", "تلوين/تغيير لون", "الشخصيات أو المشروع الحالي", "يغير لون جزء من شخصية (رمز لوني) بكل المشاهد، ويعيد رسم إطاراتها فقط.",
            listOf(Param("character", "الشخصية", required = true), Param("part", "الرمز: shirt/pants/shoes/hair/acc1/acc2/skin", required = true), Param("color", "اسم عربي أو #RRGGBB", required = true)), "عدد الإطارات المعاد رسمها.",
            "Edit.Recolor على النسخة المقفلة؛ Production.apply يبطل إطارات الشخصية.", "تلوين اللوحة العامة بدل الشخصية.", "وضع F.", "—", listOf("غير لون قميص أدومي للأزرق")) { ctx, a ->
            val who = a.str("character"); val part = a.str("part"); val c = color(a.str("color")); val s = ctx.spec(who)
            if (part !in s.palette) throw ToolError("الرمز «$part» غير موجود بلوحة ${s.nameAr}: ${s.palette.keys.joinToString("، ")}")
            val p = ctx.production
            if (p == null) { ctx.characters[who] = s.recolor(part, c); return@Tool ToolResult(true, "تغير لون $part لـ${s.nameAr} (بدون مشروع حالي).") }
            val before = p.doneFrames.size
            val msg = p.apply(Edit.Recolor(who, part, part, c, a.str("color")))
            ToolResult(true, msg, mapOf("redraw" to before - p.doneFrames.size))
        },
        Tool("lock_palette", "قفل الألوان والهوية", "المشروع الحالي", "يقفل نسخة كل شخصية بالمشروع (الشكل والألوان) ويرجع البصمات.",
            emptyList(), "البصمة لكل شخصية.", "Production.lockCharacters.", "تعديل شخصية المكتبة أثناء الإنتاج.", "تلقائياً عند الإنشاء.", "—", listOf("اقفل ألوان الشخصيات")) { ctx, _ ->
            val p = need(ctx); p.lockCharacters()
            ToolResult(true, p.locked.values.joinToString("، ") { "${it.nameAr}: ${it.fingerprint().take(8)}" }, mapOf("locked" to p.locked.mapValues { it.value.fingerprint() }))
        },
        Tool("create_rig", "تجهيز العظام", "استوديو التحريك ← جهزه للعظام", "يفصل الشخصية لست طبقات ويبني ست عظام ويربطها.",
            listOf(Param("character", "الشخصية", required = true)), "الطبقات والعظام والروابط.", "Rigging.build من مفاصل الوضعية المحايدة.", "طبقة بلا عظم.", "وضع C.", "الرسم الإطاري البحت.", listOf("جهز مكاري للتحريك")) { ctx, a ->
            val s = ctx.spec(a.str("character")); val r = Rigging.build(s, 600, 900)
            ctx.bones.clear(); ctx.bones += r.bones; ctx.bind.clear(); ctx.bind += r.bind
            ToolResult(true, "${r.layers.size} طبقات و${r.bones.size} عظام لـ${s.nameAr}.", mapOf("layers" to r.layers.map { it.id }, "bones" to r.bones.map { it.id }, "bind" to r.bind))
        },
        Tool("create_bone", "إضافة عظم", "استوديو التحريك ← العظام", "يضيف عظماً بنقطة مفصل ونهاية وأب.",
            listOf(Param("id", "المعرف", required = true), Param("hx", "x المفصل", "number", true), Param("hy", "y المفصل", "number", true), Param("tx", "x النهاية", "number", true), Param("ty", "y النهاية", "number", true), Param("parent", "الأب")), "عدد العظام.",
            "BoneSpec بإحداثيات اللوحة، والأب لازم يكون موجوداً.", "عظم بطول صفر أو أب مفقود.", "هيكل مخصص.", "—", listOf("أضف عظم للذيل")) { ctx, a ->
            val id = a.str("id"); if (ctx.bones.any { it.id == id }) throw ToolError("العظم «$id» موجود")
            val h = P(a.num("hx").toFloat(), a.num("hy").toFloat()); val t = P(a.num("tx").toFloat(), a.num("ty").toFloat())
            if (h.dist(t) < 1f) throw ToolError("طول العظم صفر")
            val parent = a.strOrNull("parent")?.also { pp -> if (ctx.bones.none { it.id == pp }) throw ToolError("الأب «$pp» غير موجود") }
            ctx.bones += Rigging.BoneSpec(id, id, h, t, parent)
            ToolResult(true, "صار ${ctx.bones.size} عظام.", mapOf("bones" to ctx.bones.size))
        },
        Tool("bind_bone", "ربط طبقة بعظم", "استوديو التحريك ← العظام", "يربط طبقة جزء بعظم حتى تتحرك معه.",
            listOf(Param("layer", "الطبقة", required = true), Param("bone", "العظم", required = true)), "الروابط.", "خريطة طبقة ← عظم.", "ربط طبقة بعظمين.", "بعد create_rig أو create_bone.", "—", listOf("اربط الذراع بعظم الكتف")) { ctx, a ->
            val b = a.str("bone"); if (ctx.bones.none { it.id == b }) throw ToolError("العظم «$b» غير موجود")
            ctx.bind[a.str("layer")] = b
            ToolResult(true, "انربطت ${a.str("layer")} بـ$b.", mapOf("bind" to ctx.bind.toMap()))
        },
        Tool("create_pose", "وضعية", "استوديو التحريك", "يحسب مفاصل شخصية بوضعية مسماة، أو يوصل يد/قدم لهدف بالحركة العكسية.",
            listOf(Param("character", "الشخصية", required = true), Param("pose", "اسم الوضعية"), Param("ik_target_x", "هدف x للرسغ الأيمن", "number"), Param("ik_target_y", "هدف y", "number")), "مواضع المفاصل.",
            "Rig(spec, pose) ثم Ik.twoBone إذا وُجد هدف.", "وضعية جلوس بلا سند.", "قبل المفاتيح.", "—", listOf("خلي أدومي يأشر")) { ctx, a ->
            val s = ctx.spec(a.str("character")); val pose = Poses.named(a.strOrNull("pose") ?: "stand")
            val rig = Rig(s, pose); val joints = rig.p2.mapValues { listOf(it.value.x, it.value.y) }.toMutableMap()
            val tx = a.numOrNull("ik_target_x"); val ty = a.numOrNull("ik_target_y")
            var msg = "وضعية ${a.strOrNull("pose") ?: "stand"} لـ${s.nameAr}: ${joints.size} مفصل."
            if (tx != null && ty != null) {
                val sh = rig.p2["shoulderR"] ?: throw ToolError("المفصل shoulderR مفقود")
                val sol = Ik.twoBone(sh, s.upperArm, s.foreArm, P(tx.toFloat(), ty.toFloat()), bend = -1)
                joints["elbowR"] = listOf(sol.joint.x, sol.joint.y); joints["wristR"] = listOf(sol.end.x, sol.end.y)
                msg += if (sol.reached) " اليد وصلت الهدف." else " الهدف بعيد: الذراع ممدودة باتجاهه."
            }
            ToolResult(true, msg, mapOf("joints" to joints))
        },
        Tool("create_keyframe", "الإطارات المفتاحية", "استوديو التحريك ← الخط الزمني", "يرجع مفاتيح حركة (أزمنتها) من المكتبة.",
            listOf(Param("motion", "الحركة", required = true)), "عدد المفاتيح وأزمنتها.", "Motion.keys.", "حركة غير موجودة.", "تخطيط الحركة.", "—", listOf("مفاتيح دورة المشي")) { _, a ->
            val m = Poses.motion(a.str("motion")) ?: throw ToolError("الحركة «${a.str("motion")}» غير موجودة")
            ToolResult(true, "${m.ar}: ${m.keys.size} مفاتيح (${if (m.cycle) "دورية" else "مرة واحدة"}).", mapOf("keys" to m.keys.map { it.t }, "cycle" to m.cycle))
        },
        Tool("generate_inbetween", "توليد البينيات", "استوديو التحريك ← الخط الزمني", "يحسب الوضعية بين مفتاحين عند زمن نسبي بتسارع وتباطؤ.",
            listOf(Param("motion", "الحركة", required = true), Param("count", "عدد الإطارات", "number")), "زوايا الجذع والأطراف لكل إطار.",
            "Motion.at(u) مع Ease.", "عدد إطارات صفر.", "حركة سلسة.", "—", listOf("ولّد 8 إطارات مشي")) { _, a ->
            val m = Poses.motion(a.str("motion")) ?: throw ToolError("الحركة غير موجودة")
            val n = (a.numOrNull("count")?.toInt() ?: 8).also { require(it in 2..240) { "العدد لازم بين 2 و240" } }
            val poses: List<Pose> = (0 until n).map { k -> m.at(k.toFloat() / n) }
            ToolResult(true, "${n} إطار بيني لـ${m.ar}.", mapOf("frames" to poses.map { mapOf("lean" to it.lean, "armR" to it.armR.swing, "legR" to it.legR.swing, "legL" to it.legL.swing) }))
        },
        Tool("create_animation", "إنشاء حركة إطارية", "غرفة مكاري / استوديو التحريك", "ينشئ مشروع حركة إطاراً بإطار لشخصية.",
            listOf(Param("character", "الشخصية", required = true), Param("motion", "الحركة", required = true), Param("seconds", "المدة", "number")), "المشروع وعدد الإطارات.",
            "Makari.start بوضع ANIMATE.", "حركة غير موجودة.", "«حرك».", "صورة ثابتة.", listOf("حرك أدومي يمشي")) { ctx, a ->
            val c = ctx.spec(a.str("character")); val m = Poses.motion(a.str("motion")) ?: throw ToolError("الحركة غير موجودة")
            val text = "حرك ${c.nameAr} ${m.ar}" + (a.numOrNull("seconds")?.let { " مدته ${it.toInt()} ثانية" } ?: "")
            val i = Understand.parse(text).copy(mode = Mode.ANIMATE, characters = listOf(c.id), motion = m.id, start = true, frameByFrame = true)
            val p = Makari.start(text, i, ctx.newId, ctx.output).production ?: throw ToolError("تعذر إنشاء الحركة")
            ctx.production = p
            ToolResult(true, "مشروع حركة ${m.ar}: ${p.frames.size} إطار.", mapOf("id" to p.id, "frames" to p.frames.size))
        },
        Tool("add_audio", "إضافة الصوت", "استوديو الفيديو ← الصوت", "ينطق الحوار بصوت كل شخصية ويمزج المؤثرات لكل لقطة.",
            emptyList(), "عدد اللقطات بصوت.", "Studio.speech لكل لقطة (TextToSpeech + مؤثرات مولدة).", "جهاز بلا صوت عربي (الحوار يبقى بالفقاعات).", "فيديو.", "صور ثابتة.", listOf("أضف الصوت")) { ctx, _ ->
            val p = need(ctx); val st = needStudio(ctx); var n = 0
            p.story.shots.forEachIndexed { k, s -> if (s.lines.isNotEmpty() || s.sfx.isNotEmpty()) st.speech(p, k, p.envelopeStep)?.let { p.envelopes[k] = it; n++ } }
            ToolResult(true, "صوت منطوق لـ$n لقطة.", mapOf("voiced" to n))
        },
        Tool("generate_lipsync", "مزامنة الفم", "استوديو الفيديو ← مزامنة الفم", "يحول جملة عربية لتسلسل أشكال فم بتوقيتها.",
            listOf(Param("text", "الجملة", required = true), Param("start", "البداية", "number"), Param("end", "النهاية", "number")), "قائمة (زمن، شكل).",
            "LipSync.track على الحروف.", "جملة فارغة.", "أي حوار.", "—", listOf("زامن فم «شلونك»")) { _, a ->
            val s = (a.numOrNull("start") ?: 0.0).toFloat(); val e = (a.numOrNull("end") ?: (s + 1.5)).toFloat()
            require(e > s) { "النهاية لازم بعد البداية" }
            val keys = LipSync.track(a.str("text"), s, e); if (keys.isEmpty()) throw ToolError("ماكو حروف تنطق")
            ToolResult(true, "${keys.size} شكل فم.", mapOf("keys" to keys.map { listOf(it.t, it.v.name) }))
        },
        Tool("control_camera", "تحكم الكاميرا", "لوحة الإنتاج ← اللقطة", "يضبط تقريب وإزاحة واهتزاز كاميرا لقطة.",
            listOf(Param("shot", "رقم اللقطة", "number", true), Param("zoom0", "تقريب البداية", "number"), Param("zoom1", "تقريب النهاية", "number"), Param("pan0", "إزاحة البداية 0..1", "number"), Param("pan1", "إزاحة النهاية", "number"), Param("shake", "اهتزاز 0..1", "number")), "نوع الحركة.",
            "Camera بالقيم المقيدة.", "تقريب أكبر من 2.5.", "إبراز لحظة.", "كل لقطة.", listOf("قرّب الكاميرا باللقطة الثالثة")) { ctx, a ->
            val st = needStory(ctx); if (ctx.production != null) throw ToolError("الكاميرا تتعدل بالمسودة قبل الإنتاج")
            val k = shotIndex(st, a)
            fun f(n: String, d: Float, lo: Float, hi: Float) = (a.numOrNull(n)?.toFloat() ?: d).coerceIn(lo, hi)
            val cam = Camera(f("zoom0", 1f, 0.6f, 2.5f), f("zoom1", 1f, 0.6f, 2.5f), f("pan0", 0.5f, 0f, 1f), f("pan1", 0.5f, 0f, 1f), f("shake", 0f, 0f, 1f))
            ctx.story = replaceShot(st, k) { it.copy(camera = cam) }
            ToolResult(true, "كاميرا اللقطة ${k + 1}: ${cam.ar}.")
        },
        Tool("render_frame", "رسم إطار", "لوحة الإنتاج ← الإطارات", "يرسم إطاراً واحداً من خطة المشروع ويحفظه.",
            listOf(Param("index", "رقم الإطار (من 1)", "number", true)), "الإطار وطبقاته.", "Production.renderFrame ثم Studio.frame.", "رقم خارج المدى.", "«أعد رسم الإطار الخامس».", "—", listOf("ارسم الإطار 5")) { ctx, a ->
            val p = need(ctx); val n = a.num("index").toInt(); require(n in 1..p.frames.size) { "الإطار لازم بين 1 و${p.frames.size}" }
            val fr = p.frames[n - 1]; val f = p.renderFrame(p.renderer(if (ctx.studio == null) 0.25f else 1f), fr)
            ctx.studio?.frame(p, fr, f); p.doneFrames += fr.index
            ToolResult(true, "انرسم الإطار $n (${f.layers.size} طبقات).", mapOf("layers" to f.layers.map { it.id }, "picture" to f.picture))
        },
        Tool("validate_frame", "فحص الإطارات", "لوحة الإنتاج ← الفحص", "يفحص الهوية والألوان والأطراف والأطوال والقفزات.",
            listOf(Param("from", "من إطار", "number"), Param("to", "إلى إطار", "number")), "عدد المشاكل والتقرير.", "Continuity.check على كل إطار.", "تجاهل التقرير.", "قبل التركيب.", "—", listOf("افحص الإطارات")) { ctx, a ->
            val p = need(ctx); val from = (a.numOrNull("from")?.toInt() ?: 1).coerceIn(1, p.frames.size); val to = (a.numOrNull("to")?.toInt() ?: minOf(p.frames.size, from + 47)).coerceIn(from, p.frames.size)
            val c = Continuity(p.locked); val r = p.renderer(0.25f)
            for (k in from..to) { val fr = p.frames[k - 1]; c.check(fr.index, p.renderFrame(r, fr), p.output.level, fr.cut) }
            ToolResult(c.issues.none { it.kind == "identity" || it.kind == "color" }, c.reportAr(), mapOf("issues" to c.issues.size, "checked" to c.checkedFrames))
        },
        Tool("render_video", "إنتاج الفيديو", "لوحة الإنتاج", "يشغل كل المراحل المتبقية: الصوت، المزامنة، الإطارات، الفحص، التركيب، التصدير.",
            emptyList(), "النتيجة ومسار الملف.", "Director.run.", "تشغيله بلا مشروع.", "«ابدأ».", "—", listOf("نفذ الفيديو")) { ctx, _ ->
            val p = need(ctx); val r = Director(needStudio(ctx)).run(p) { false }
            ToolResult(r == Director.Result.DONE, if (r == Director.Result.DONE) "اكتمل: ${p.videoPath ?: "بدون ملف"}" else "توقف عند ${p.errorStage?.ar}: ${p.error}", mapOf("video" to p.videoPath))
        },
        Tool("export_video", "التصدير", "استوديو الفيديو ← التصدير", "يصدر MP4/GIF/PNG/WAV حسب الإعدادات وينشرها للمعرض.",
            emptyList(), "المسار.", "Studio.export.", "التصدير قبل اكتمال الإطارات.", "بعد التركيب.", "—", listOf("صدّر الفيديو")) { ctx, _ ->
            val p = need(ctx); if (p.isMotion && p.doneFrames.size < p.frames.size) throw ToolError("باقي ${p.frames.size - p.doneFrames.size} إطار ما انرسم")
            val path = needStudio(ctx).export(p); p.videoPath = path
            ToolResult(true, "انحفظ: $path", mapOf("path" to path))
        },
    )

    fun get(name: String): Tool? = ALL.firstOrNull { it.name == name }

    /**
     * أمر أداة مكتوب بالدردشة: «أداة draw_sketch character=adomi motion=run». القيم بمسافات بين «» أو "".
     * يرجع null إذا الرسالة ليست أمر أداة.
     */
    fun parseCommand(text: String): Pair<String, Map<String, Any?>>? {
        val t = text.trim()
        val rest = listOf("أداة ", "اداة ", "/tool ", "tool ").firstOrNull { t.startsWith(it) }?.let { t.substring(it.length).trim() } ?: return null
        val name = rest.substringBefore(' ').trim(); if (name.isEmpty()) return null
        val args = LinkedHashMap<String, Any?>()
        Regex("""([a-z_0-9]+)=(«[^»]*»|"[^"]*"|\S+)""").findAll(rest.substringAfter(' ', "")).forEach { m ->
            val v = m.groupValues[2].removeSurrounding("«", "»").removeSurrounding("\"")
            args[m.groupValues[1]] = v.toDoubleOrNull()?.takeIf { v.isNotBlank() && v.first().isDigit() || v.startsWith("-") } ?: when (v) { "true" -> true; "false" -> false; else -> v }
        }
        return name to args
    }

    /** قائمة الأدوات للمستخدم. */
    fun listAr(): String = "أدواتي (اكتب «أداة الاسم مدخل=قيمة»):\n" + ALL.joinToString("\n") { t -> "• ${t.name} — ${t.ar}" + t.inputs.filter { it.required }.takeIf { it.isNotEmpty() }?.let { r -> " (" + r.joinToString("، ") { it.name } + ")" }.orEmpty() }

    /** ينفذ أداة بعد التحقق من وجودها ومدخلاتها الإلزامية وأنواعها. لا يرمي استثناء أبداً. */
    fun run(name: String, args: Map<String, Any?>, ctx: ToolCtx): ToolResult {
        val t = get(name) ?: return ToolResult(false, "الأداة «$name» غير موجودة")
        for (p in t.inputs) {
            val v = args[p.name]
            if (v == null) { if (p.required) return ToolResult(false, "المدخل «${p.name}» (${p.ar}) إلزامي"); continue }
            val okType = when (p.type) { "number" -> v is Number || v.toString().toDoubleOrNull() != null; "bool" -> v is Boolean; "object" -> v is Map<*, *>; else -> v is String && v.isNotBlank() }
            if (!okType) return ToolResult(false, "المدخل «${p.name}» لازم يكون ${p.type}")
        }
        val norm = args.mapValues { (k, v) -> if (t.inputs.firstOrNull { it.name == k }?.type == "number" && v is String) v.toDouble() else v }
        return try { t.run(ctx, JObj(norm)).also { ctx.log += "$name: ${if (it.ok) "نجح" else "فشل"} — ${it.ar}" } }
        catch (e: ToolError) { ToolResult(false, e.message ?: "فشل").also { ctx.log += "$name: فشل — ${it.ar}" } }
        catch (e: IllegalArgumentException) { ToolResult(false, e.message ?: "مدخل غير صالح").also { ctx.log += "$name: فشل — ${it.ar}" } }
        catch (e: Exception) { ToolResult(false, "خطأ غير متوقع: ${e.message}").also { ctx.log += "$name: فشل — ${it.ar}" } }
    }

    /** وصف الأدوات بصيغة JSON Schema لمزودي الذكاء الذين يدعمون Tool Calling. */
    fun schema(): List<Map<String, Any?>> = ALL.map { t ->
        mapOf("name" to t.name, "description" to "${t.ar}: ${t.does}", "parameters" to mapOf("type" to "object",
            "properties" to t.inputs.associate { p -> p.name to mapOf("type" to when (p.type) { "number" -> "number"; "bool" -> "boolean"; "object" -> "object"; else -> "string" }, "description" to p.ar) },
            "required" to t.inputs.filter { it.required }.map { it.name }))
    }
}
