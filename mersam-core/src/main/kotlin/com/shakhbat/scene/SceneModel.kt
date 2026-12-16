package com.shakhbat.scene

import com.mersam.util.JObj
import com.mersam.util.Json

/**
 * مشروع مشهد جاهز وقابل للتعديل: مكان (خلفية طويلة)، وقت اليوم يتغير عبر الزمن، طقس، شخصيات بالعظام وأفعالها، وأصوات مؤثرات.
 * كله بيانات (JSON) فيتعدّل من الاستوديو ويُحفظ ويُفتح، وما بيه أي صورة جاهزة: كل إطار ينرسم من المحرك.
 */
data class SAction(
    /** walk, run, wave, jump, sit, stand, nod, shake_head, bounce, drink, expr, move, face, idle */
    val type: String,
    /** وقت البداية بالثواني. */
    val at: Float,
    /** المدة (للمشي تُحسب من المسافة إذا صفر). */
    val dur: Float = 0f,
    /** موضع الهدف (بكسل المشهد) للمشي والتحرك. */
    val x: Float = 0f,
    /** ارتفاع الهدف فوق الأرض (بكسل) لـ move. */
    val y: Float = 0f,
    /** عدد مرات (قفز، تلويح، ارتداد). */
    val n: Int = 1,
    /** اسم (تعبير: smile, laugh, sad, sleepy, sleep, surprise, angry). */
    val name: String = "",
)

data class SActor(
    val id: String,
    /** bunduq | luz | معرّف شخصية من Mascots */
    val who: String,
    val x: Float,
    /** ارتفاع فوق الأرض بالبكسل (للسماء). */
    val y: Float = 0f,
    /** ارتفاع الشخصية على الشاشة كنسبة من ارتفاع الإطار. */
    val size: Float = 0.3f,
    val facing: Int = 1,
    /** front | side | three_q (لبندق ولوز). */
    val view: String = "three_q",
    /** umbrella, cup */
    val props: List<String> = emptyList(),
    /** شخصية سماء: بلا أطراف ولا ظل. */
    val sky: Boolean = false,
    val propColor: Int = 0xFFE8504A.toInt(),
    val actions: List<SAction> = emptyList(),
)

/** مفتاح حركة غرض: موضعه (بكسل المكان، y فوق الأرض) ودورانه وحجمه وظهوره. */
data class IKey(val at: Float, val x: Float, val y: Float = 0f, val rot: Float = 0f, val scale: Float = 1f, val visible: Boolean = true, val ease: String = "smooth")

/** غرض بالمشهد (كرة، قشرة موز، صندوق، بالون، سطل...) يتحرك بمفاتيح. */
data class SItem(val id: String, val kind: String, val color: Int, val size: Float, val keys: List<IKey>, val front: Boolean = true)

/** مفتاح وقت اليوم: dawn, day, sunset, night. */
data class SkyKey(val at: Float, val mode: String)

data class SceneProject(
    val id: String,
    val title: String,
    val description: String,
    val seconds: Float,
    val fps: Int = 24,
    val width: Int = 1280,
    val height: Int = 720,
    /** street, park, beach, market, school, cafe, room, hills */
    val set: String,
    /** طول المكان بالبكسل (أطول من الشاشة = الكاميرا تمشي). */
    val length: Float = 1280f,
    val sky: List<SkyKey> = listOf(SkyKey(0f, "day")),
    /** none, rain, heavy_rain */
    val weather: String = "none",
    /** fixed:<x> | follow:<actorId> | pan:<x0>:<x1> */
    val camera: String = "fixed:0",
    /** أصوات المؤثرات: اسم[@من-إلى] مثل rain أو birds@0-5 */
    val sounds: List<String> = emptyList(),
    val actors: List<SActor> = emptyList(),
    val items: List<SItem> = emptyList(),
    /** بلا كتابة بالمشهد (لوحات المحلات تختفي). */
    val noText: Boolean = false,
    val version: Int = 1,
) {
    val frames get() = (seconds * fps).toInt()

    fun toJson(): String = Json.write(mapOf(
        "format" to "shakhbat-scene", "version" to version, "id" to id, "title" to title, "description" to description,
        "seconds" to seconds.toDouble(), "fps" to fps, "width" to width, "height" to height, "set" to set, "length" to length.toDouble(),
        "sky" to sky.map { mapOf("at" to it.at.toDouble(), "mode" to it.mode) }, "weather" to weather, "camera" to camera, "sounds" to sounds,
        "actors" to actors.map { a ->
            mapOf("id" to a.id, "who" to a.who, "x" to a.x.toDouble(), "y" to a.y.toDouble(), "size" to a.size.toDouble(), "facing" to a.facing, "view" to a.view,
                "props" to a.props, "sky" to a.sky, "propColor" to "%08X".format(a.propColor),
                "actions" to a.actions.map { c -> mapOf("type" to c.type, "at" to c.at.toDouble(), "dur" to c.dur.toDouble(), "x" to c.x.toDouble(), "y" to c.y.toDouble(), "n" to c.n, "name" to c.name) })
        },
        "noText" to noText,
        "items" to items.map { i -> mapOf("id" to i.id, "kind" to i.kind, "color" to "%08X".format(i.color), "size" to i.size.toDouble(), "front" to i.front,
            "keys" to i.keys.map { k -> mapOf("at" to k.at.toDouble(), "x" to k.x.toDouble(), "y" to k.y.toDouble(), "rot" to k.rot.toDouble(), "scale" to k.scale.toDouble(), "visible" to k.visible, "ease" to k.ease) }) },
    ), 1)

    companion object {
        fun fromJson(text: String): SceneProject {
            @Suppress("UNCHECKED_CAST")
            val o = JObj(Json.parse(text) as? Map<String, Any?> ?: throw IllegalArgumentException("ملف المشهد مو JSON صحيح"))
            require(o.str("format") == "shakhbat-scene") { "هذا الملف مو مشروع مشهد من شخبط" }
            return SceneProject(
                id = o.str("id"), title = o.str("title"), description = o.str("description"), seconds = o.float("seconds", 10f).coerceIn(1f, 600f),
                fps = o.int("fps", 24).coerceIn(6, 60), width = o.int("width", 1280), height = o.int("height", 720), set = o.str("set", "street"),
                length = o.float("length", 1280f), sky = o.objs("sky").map { SkyKey(it.float("at"), it.str("mode", "day")) }.ifEmpty { listOf(SkyKey(0f, "day")) },
                weather = o.str("weather", "none"), camera = o.str("camera", "fixed:0"), sounds = o.strs("sounds"), version = o.int("version", 1), noText = o.bool("noText"),
                items = o.objs("items").map { i -> SItem(i.str("id"), i.str("kind"), i.strOrNull("color")?.toLongOrNull(16)?.toInt() ?: 0xFFE8504A.toInt(), i.float("size", 40f), i.objs("keys").map { k ->
                    IKey(k.float("at"), k.float("x"), k.float("y"), k.float("rot"), k.float("scale", 1f), k.bool("visible", true), k.str("ease", "smooth")) }, i.bool("front", true)) },
                actors = o.objs("actors").map { a ->
                    SActor(a.str("id"), a.str("who"), a.float("x"), a.float("y"), a.float("size", 0.3f), a.int("facing", 1), a.str("view", "three_q"), a.strs("props"), a.bool("sky"),
                        a.strOrNull("propColor")?.toLongOrNull(16)?.toInt() ?: 0xFFE8504A.toInt(),
                        a.objs("actions").map { c -> SAction(c.str("type"), c.float("at"), c.float("dur"), c.float("x"), c.float("y"), c.int("n", 1), c.str("name")) })
                },
            )
        }

        /** أسماء الأفعال بالعربي للمحرر. */
        val ACTIONS_AR = linkedMapOf(
            "walk" to "يمشي", "run" to "يركض", "wave" to "يلوّح", "jump" to "يقفز", "sit" to "يگعد", "stand" to "يگوم", "nod" to "يهز راسه (إي)",
            "shake_head" to "يهز راسه (لا)", "bounce" to "يرقص/ينط", "drink" to "يشرب", "expr" to "تعبير", "move" to "يتحرك (للسماء)", "face" to "يلتفت", "idle" to "يوقف",
        )
        val EXPR_AR = linkedMapOf("smile" to "مبتسم", "laugh" to "يضحك", "sad" to "حزين", "sleepy" to "نعسان", "sleep" to "نايم", "surprise" to "متفاجئ", "angry" to "زعلان", "fear" to "خايف")
        val SETS_AR = linkedMapOf("street" to "شارع المدينة", "park" to "حديقة", "beach" to "ساحل البحر", "market" to "سوق", "school" to "ساحة المدرسة", "cafe" to "مقهى بالشارع", "room" to "غرفة", "hills" to "تلال وبيوت")
        val SKY_AR = linkedMapOf("dawn" to "فجر/شروق", "day" to "نهار", "sunset" to "غروب", "night" to "ليل")
        val WEATHER_AR = linkedMapOf("none" to "صافي", "rain" to "مطر", "heavy_rain" to "مطر قوي")
        val SOUNDS_AR = linkedMapOf(
            "birds" to "زقزقة عصافير", "rain" to "مطر", "heavy_rain" to "مطر قوي", "thunder" to "رعد", "crickets" to "صراصير الليل", "city" to "زحمة المدينة",
            "footsteps" to "خطوات", "cafe" to "جو مقهى", "waves" to "موج البحر", "wind" to "هوا", "market" to "سوق", "bell" to "جرس مدرسة", "claps" to "تصفيق",
            "chime" to "رنة سحرية", "snore" to "شخير", "rooster" to "صياح ديچ", "splash" to "طرطشة ماي",
        )
    }
}
