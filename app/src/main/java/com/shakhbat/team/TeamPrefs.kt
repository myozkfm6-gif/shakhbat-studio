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
    )
    fun ar(id: String) = NAMES[id] ?: id

    fun remember(c: Context, r: TeamClient.Result) {
        p(c).edit().putString("last", Json.write(mapOf(
            "job" to r.jobId, "kind" to r.kind, "status" to r.status, "ms" to r.ms, "at" to System.currentTimeMillis(),
            "steps" to r.steps.map { mapOf("agent" to it.agent, "ok" to it.ok, "ms" to it.ms, "provider" to it.provider, "error" to it.error) },
            "drawing" to (r.drawingJson != null), "problems" to r.problems, "character" to r.characterSaved,
        ))).apply()
    }
    fun last(c: Context): String? = p(c).getString("last", null)
}
