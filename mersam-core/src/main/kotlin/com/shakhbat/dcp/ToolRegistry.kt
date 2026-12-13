package com.shakhbat.dcp

import com.mersam.util.JObj
import com.mersam.util.Json

/**
 * سجل أدوات المحرك: معرف ثابت لكل أداة، اسمها، وظيفتها، مدخلاتها ومخرجاتها، قيودها، حالات فشلها، الدوال الداخلية
 * التي تنفذها، وكيف يُتحقق منها، وهل تعمل بدون إنترنت، وحالتها (ينفذها شخبط / يدوية فقط / بالإنتاج / غير مدعومة).
 * مبني من مصدر المحرك الحقيقي (الاختبار يتأكد أن كل دالة مذكورة موجودة فعلاً بالكود).
 */
object ToolRegistry {
    data class Tool(
        val id: String, val ar: String, val function: String, val inputs: List<String>, val outputs: List<String>,
        val limits: List<String>, val failures: List<String>, val api: List<String>, val validation: String,
        val offline: Boolean, val status: String, val dcp: List<String>,
    ) {
        val statusAr get() = STATUS_AR[status] ?: status
    }
    data class Missing(val id: String, val ar: String, val note: String)

    val STATUS_AR = mapOf("supported" to "ينفذها شخبط", "ui_only" to "يدوية من المحرك", "production" to "بخط الإنتاج", "unsupported" to "غير مدعومة")

    val tools: List<Tool> by lazy { load().first }
    val unsupported: List<Missing> by lazy { load().second }

    fun byId(id: String) = tools.firstOrNull { it.id == id }
    /** الأداة التي تنفذ أمر بروتوكول [code]. */
    fun forOp(code: String) = tools.firstOrNull { code in it.dcp }

    private fun load(): Pair<List<Tool>, List<Missing>> {
        val text = ToolRegistry::class.java.getResourceAsStream("/shakhbat/tools.json")!!.bufferedReader().readText()
        @Suppress("UNCHECKED_CAST") val o = JObj(Json.parse(text) as Map<String, Any?>)
        val tools = o.objs("tools").map {
            Tool(it.str("id"), it.str("ar"), it.str("function"), it.strs("inputs"), it.strs("outputs"), it.strs("limits"), it.strs("failures"),
                it.strs("api"), it.str("validation"), it.bool("offline", true), it.str("status"), it.strs("dcp"))
        }
        return tools to o.objs("unsupported").map { Missing(it.str("id"), it.str("ar"), it.str("note")) }
    }

    /** وصف مختصر يُعطى للنموذج حتى يعرف الأدوات الحقيقية فقط (لا يخترع أداة). */
    fun promptAr(): String = buildString {
        append("أدوات المحرك الحقيقية (لا تذكر غيرها):\n")
        for (t in tools) append("- ").append(t.id).append(" «").append(t.ar).append("»: ").append(t.function).append(" [").append(t.statusAr).append("]\n")
        append("غير مدعوم حالياً: ").append(unsupported.joinToString("، ") { it.ar })
    }
}
