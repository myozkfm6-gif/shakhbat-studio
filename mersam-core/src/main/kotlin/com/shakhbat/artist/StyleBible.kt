package com.shakhbat.artist

import com.mersam.util.JObj
import com.mersam.util.Json

/**
 * دستور الأسلوب (Style Bible): قواعد الخطوط والألوان والنسب والظلال، وأمثلة مقبولة ومرفوضة.
 * يحرره المستخدم من التطبيق، ويدخل بتعليمات شخبط بكل رسمة حتى يلتزم بأسلوب صاحب المشروع.
 * هذا نص تعليمات للنموذج، مو تدريب للأوزان.
 */
data class StyleBible(
    val lines: List<String>,
    val colors: List<String>,
    val proportions: List<String>,
    val shading: List<String>,
    val good: List<String>,
    val bad: List<String>,
    val version: Int = 1,
    val updatedAt: Long = 0L,
) {
    enum class Section(val key: String, val ar: String) {
        LINES("lines", "الخطوط"), COLORS("colors", "الألوان"), PROPORTIONS("proportions", "النسب"),
        SHADING("shading", "الظلال والإضاءة"), GOOD("good", "أمثلة مقبولة"), BAD("bad", "أمثلة مرفوضة")
    }

    fun get(s: Section): List<String> = when (s) {
        Section.LINES -> lines; Section.COLORS -> colors; Section.PROPORTIONS -> proportions
        Section.SHADING -> shading; Section.GOOD -> good; Section.BAD -> bad
    }

    /** نسخة جديدة بعد تعديل قسم؛ الأسطر الفارغة تنشال والإصدار يزيد. */
    fun with(s: Section, items: List<String>, now: Long = System.currentTimeMillis()): StyleBible {
        val clean = items.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(30).map { it.take(240) }
        val b = when (s) {
            Section.LINES -> copy(lines = clean); Section.COLORS -> copy(colors = clean); Section.PROPORTIONS -> copy(proportions = clean)
            Section.SHADING -> copy(shading = clean); Section.GOOD -> copy(good = clean); Section.BAD -> copy(bad = clean)
        }
        return b.copy(version = version + 1, updatedAt = now)
    }

    /** النص الي ينضاف لتعليمات شخبط. */
    fun promptAr(): String = buildString {
        append("دستور الأسلوب الخاص بصاحب المشروع (التزم بيه بكل رسمة، وإذا تعارض ويا طلب صريح من المستخدم اتبع المستخدم):\n")
        for (s in Section.entries) {
            val items = get(s); if (items.isEmpty()) continue
            append("- ").append(s.ar).append(": ").append(items.joinToString("؛ ")).append('\n')
        }
    }

    fun toJson(): String = Json.write(mapOf("version" to version, "updatedAt" to updatedAt) + Section.entries.associate { it.key to get(it) })

    companion object {
        val DEFAULT = StyleBible(
            lines = listOf("خط خارجي أسود واضح وأثخن من الخطوط الداخلية", "خطوط واثقة بضربة وحدة، بلا خربشة مكررة", "الخطوط الداخلية (طيات، تفاصيل) أرفع وأقل"),
            colors = listOf("ألوان مسطحة مشبعة بلون أساسي واحد لكل جزء", "لوحة محدودة: 5 إلى 7 ألوان للشخصية", "نفس ألوان الشخصية بكل الإطارات والزوايا"),
            proportions = listOf("راس كبير نسبياً (كرتوني): الجسم تقريباً 3 إلى 4 رؤوس", "اليد 4 أصابع كرتونية بحجم واضح، مو صغيرة", "العيون على نص الراس تقريباً"),
            shading = listOf("ظل بسيط بدرجة وحدة أغمق (cel shading) بجهة وحدة", "مصدر الضوء ثابت بكل المشهد"),
            good = listOf("شخصية بخط أسود ثابت وألوان مسطحة وتعبير واضح من أول نظرة", "خلفية بمنظور صحيح بس بنفس خطوط وألوان الشخصيات"),
            bad = listOf("شخصيات هندسية أو آلية أو بشكل CAD", "خطوط مرتجفة أو مكررة", "ألوان تتغير بين إطار وإطار", "أيدي مشوهة أو عدد أصابع غلط"),
        )

        @Suppress("UNCHECKED_CAST")
        fun parse(json: String): StyleBible {
            val o = JObj(Json.parse(json) as Map<String, Any?>)
            fun l(k: String) = o.strs(k)
            return StyleBible(l("lines"), l("colors"), l("proportions"), l("shading"), l("good"), l("bad"),
                o.numOrNull("version")?.toInt() ?: 1, o.numOrNull("updatedAt")?.toLong() ?: 0L)
        }
    }
}
