package com.shakhbat.team

import android.content.Context
import com.mersam.util.Json

/** إعدادات فريق الوكلاء بالتطبيق وآخر مهمة (للعرض بشاشة الفريق). */
object TeamPrefs {
    private fun p(c: Context) = c.getSharedPreferences("shakhbat_team", Context.MODE_PRIVATE)

    /** الفريق مفعل افتراضياً إذا سيرفرك مربوط؛ المستخدم يكدر يطفيه ويرجع للعقل المباشر. */
    fun enabled(c: Context) = p(c).getBoolean("on", true)
    fun setEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("on", v).apply()

    val NAMES = mapOf(
        "planner" to "المخطط", "art_director" to "المخرج الفني", "drawing" to "الرسام", "character_bible" to "حارس الشخصيات",
        "animator" to "المحرك", "storyboard" to "الستوري بورد", "background" to "الخلفيات", "dialogue" to "الحوار", "critic" to "الناقد",
        "researcher" to "الباحث", "production" to "الإنتاج", "code_engineer" to "مهندس الكود", "qa" to "ضمان الجودة",
        "comedy_director" to "مخرج الكوميديا", "scene_breakdown" to "مقطّع المشاهد", "camera_director" to "مدير الكاميرا",
        "hands" to "خبير الأيادي", "physics" to "فيزياء الكرتون", "geometry" to "عقل الأشكال", "turnaround" to "مولّد الزوايا",
        "world_keeper" to "حارس العالم", "continuity" to "مدير الاستمرارية", "photo_cartoon" to "صورة ← كرتون", "pose" to "فيديو ← هيكل",
    )

    /** أسلوب الرسم المعتمد (فارغ = بدون دليل) ومعرّف المشروع لذاكرة العالم على السيرفر. */
    fun style(c: Context): String = p(c).getString("style", "") ?: ""
    fun setStyle(c: Context, v: String) = p(c).edit().putString("style", v).apply()
    fun project(c: Context): String = p(c).getString("project", "default") ?: "default"
    fun setProject(c: Context, v: String) = p(c).edit().putString("project", v.trim().take(60).ifBlank { "default" }).apply()
    fun ar(id: String) = NAMES[id] ?: id

    fun remember(c: Context, r: TeamClient.Result) {
        p(c).edit().putString("last", Json.write(mapOf(
            "job" to r.jobId, "kind" to r.kind, "status" to r.status, "ms" to r.ms, "at" to System.currentTimeMillis(),
            "steps" to r.steps.map { mapOf("agent" to it.agent, "ok" to it.ok, "ms" to it.ms, "provider" to it.provider, "error" to it.error) },
            "drawing" to (r.drawingJson != null), "problems" to r.problems, "character" to r.characterSaved,
        ))).apply()
    }
    fun last(c: Context): String? = p(c).getString("last", null)

    /** غرفة الاجتماعات: كلام الوكلاء الحي أثناء المهمة الحالية (وآخر مهمة بعدها). */
    val meeting = kotlinx.coroutines.flow.MutableStateFlow<List<TeamClient.Line>>(emptyList())
    val meetingLive = kotlinx.coroutines.flow.MutableStateFlow(false)
    fun meetingStart(request: String) { meeting.value = emptyList(); meetingLive.value = true; meetingTopic.value = request }
    val meetingTopic = kotlinx.coroutines.flow.MutableStateFlow("")
    fun meetingSay(agent: String, nameAr: String, text: String) { if (text.isNotBlank()) meeting.value = (meeting.value + TeamClient.Line(agent, nameAr, text)).takeLast(60) }
    fun meetingEnd(c: Context, lines: List<TeamClient.Line>?) {
        if (!lines.isNullOrEmpty()) meeting.value = lines
        meetingLive.value = false
        android.util.Log.i("MERSAM", "meeting end lines=${meeting.value.size} agents=${meeting.value.map { it.agent }.distinct().joinToString(",")}")
        p(c).edit().putString("meeting", Json.write(mapOf("topic" to meetingTopic.value,
            "lines" to meeting.value.map { mapOf("agent" to it.agent, "name_ar" to it.nameAr, "text" to it.text) }))).apply()
    }
    /** آخر اجتماع محفوظ (إذا التطبيق انفتح من جديد). */
    fun loadMeeting(c: Context) {
        if (meeting.value.isNotEmpty() || meetingLive.value) return
        val t = p(c).getString("meeting", null) ?: return
        @Suppress("UNCHECKED_CAST") val o = runCatching { com.mersam.util.JObj(Json.parse(t) as Map<String, Any?>) }.getOrNull() ?: return
        meetingTopic.value = o.str("topic")
        meeting.value = o.objs("lines").map { TeamClient.Line(it.str("agent"), it.str("name_ar"), it.str("text")) }
    }
}
