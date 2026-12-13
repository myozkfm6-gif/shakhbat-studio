package com.shakhbat.artist

import com.mersam.art.Creatures
import com.mersam.art.Expr
import com.mersam.util.JObj
import com.mersam.util.Json

/**
 * حفظ مواصفة الرسم مع المشروع: حتى «فتح بالاستوديو» والتصحيح الموضعي يرجعون لنفس الموضوع والألوان والنمط
 * بدون ما يعيد شخبط تخمين الطلب. الشخصية تنحفظ بملف هويتها كامل (مع البصمة).
 */
object ArtSpecJson {
    fun write(s: ArtSpec): String = Json.write(map(s))

    fun map(s: ArtSpec): Map<String, Any?> = mapOf(
        "v" to 1,
        "subject" to when (val sub = s.subject) {
            is Subject.Creature -> mapOf("type" to "creature", "id" to sub.id.name, "pose" to sub.pose.name)
            is Subject.Place -> mapOf("type" to "place", "id" to sub.id)
            is Subject.Person -> mapOf("type" to "person", "spec" to Bible.specMap(sub.spec), "bible" to sub.bible?.toJson())
        },
        "style" to s.style.name, "expr" to s.expr.name, "pose" to s.humanPose,
        "colors" to s.colors.mapValues { "#%08X".format(it.value) }, "notes" to s.colorNotes, "flip" to s.flip,
    )

    @Suppress("UNCHECKED_CAST")
    fun parse(text: String): ArtSpec {
        val o = JObj(Json.parse(text) as Map<String, Any?>)
        val so = o.obj("subject") ?: error("مواصفة بلا موضوع")
        val subject = when (so.str("type")) {
            "creature" -> Subject.Creature(Creatures.Id.valueOf(so.str("id")), Creatures.Pose.valueOf(so.str("pose", "STAND")))
            "place" -> Subject.Place(so.str("id"))
            "person" -> {
                val bible = so.strOrNull("bible")?.let { runCatching { Bible.parse(it) }.getOrNull() }
                Subject.Person(bible?.spec ?: Bible.specOf(so.obj("spec") ?: error("شخصية بلا مواصفات")), bible)
            }
            else -> error("نوع موضوع غير معروف")
        }
        val colors = (o.obj("colors")?.m ?: emptyMap()).mapNotNull { (k, v) ->
            (v as? String)?.removePrefix("#")?.toLongOrNull(16)?.toInt()?.let { k to it }
        }.toMap()
        return ArtSpec(subject, Style.valueOf(o.str("style")), Expr.valueOf(o.str("expr", "HAPPY")), o.strOrNull("pose"),
            colors, o.strs("notes"), o.bool("flip"))
    }
}
