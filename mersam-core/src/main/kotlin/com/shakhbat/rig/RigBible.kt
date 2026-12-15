package com.shakhbat.rig

import com.mersam.util.Json

/**
 * ملف هوية شخصية بالعظام (Character Bible §9/§14): النسب، الألوان، الأشكال، الزوايا، التعابير، أشكال الفم، اليدين،
 * القواعد، مع إصدارات معتمدة قابلة للرجوع، وتصحيحات لكل منها مصدر ونطاق ويمكن تعديلها أو حذفها.
 */
data class Correction(val id: String, val text: String, val source: String, val scope: String, val at: Long)

data class RigBible(
    val design: CharacterDesign,
    val version: Int = 1,
    val approved: Boolean = false,
    val approvedVersions: List<CharacterDesign> = emptyList(),
    val corrections: List<Correction> = emptyList(),
    val history: List<String> = listOf("إنشاء الإصدار 1"),
) {
    val rules: List<String> get() = listOf(
        "الرأس ≈ ${"%.0f".format(design.headRy * 2 / design.height * 100)}٪ من الطول الكلي (${"%.1f".format(design.height / (design.headRy * 2))} رأس)",
        "خط خارجي أسود ${design.lineW} بنهايات مدورة لكل الأجزاء",
        "ألوان مسطحة مع ظل واحد على الجانب الأيمن السفلي (الضوء من أعلى اليسار)",
        "الأطراف أنابيب مطاطية بلا مفاصل حادة، والأيدي ثلاثة أصابع وإبهام",
        if (design.hasNose) "أنف مدور صغير" else "بلا أنف",
        "الدوران بين الزوايا يحرك الملامح على سطح الرأس (2.5D) ولا يقلب الصورة",
    ) + corrections.map { "تصحيح (${it.scope}): ${it.text}" }

    fun palette() = linkedMapOf("البشرة" to design.skin, "الظل" to Organic.shade(design.skin, 0.8f), "الملابس" to design.accent, "الشعر/البرعم" to design.hair, "الخط" to design.outline)

    fun approve() = copy(approved = true, approvedVersions = approvedVersions + design, history = history + "اعتماد الإصدار $version")

    fun revise(newDesign: CharacterDesign, note: String) = copy(design = newDesign, version = version + 1, approved = false, history = history + "إصدار ${version + 1}: $note")

    /** رجوع لآخر إصدار معتمد (أو لإصدار معين). */
    fun rollback(index: Int = approvedVersions.lastIndex): RigBible {
        val target = approvedVersions.getOrNull(index) ?: throw RigError("لا يوجد إصدار معتمد للرجوع إليه")
        return copy(design = target, version = version + 1, approved = true, history = history + "رجوع إلى الإصدار المعتمد ${index + 1}")
    }

    fun addCorrection(c: Correction) = copy(corrections = corrections + c, history = history + "تصحيح ${c.id} من ${c.source}")
    fun editCorrection(id: String, text: String) = copy(corrections = corrections.map { if (it.id == id) it.copy(text = text) else it })
    fun deleteCorrection(id: String) = copy(corrections = corrections.filter { it.id != id }, history = history + "حذف التصحيح $id")

    fun summaryAr() = buildString {
        appendLine("«${design.nameAr}» — إصدار $version${if (approved) " (معتمد)" else ""}")
        appendLine("الشخصية: ${design.personalityAr}")
        appendLine("الألوان: " + palette().entries.joinToString("، ") { "${it.key} #%06X".format(it.value and 0xFFFFFF) })
        appendLine("الزوايا: " + View.entries.joinToString("، ") { it.ar })
        appendLine("التعابير: ابتسامة، ضحك، غضب، حزن، خوف، تفاجؤ")
        appendLine("أشكال الفم: " + MOUTHS.joinToString(" "))
        appendLine("اليدان: مفتوحة، قبضة، إشارة")
        rules.forEach { appendLine("• $it") }
    }.trimEnd()

    fun toJson(): String = Json.write(linkedMapOf(
        "rigBible" to 1, "id" to design.id, "name" to design.nameAr, "version" to version, "approved" to approved,
        "personality" to design.personalityAr, "palette" to palette().mapValues { "#%08X".format(it.value) },
        "proportions" to mapOf("height" to design.height.toDouble(), "headRx" to design.headRx.toDouble(), "headRy" to design.headRy.toDouble(), "bodyW" to design.bodyW.toDouble(), "bodyH" to design.bodyH.toDouble()),
        "views" to View.entries.map { it.name }, "mouths" to MOUTHS, "eyes" to EYES, "hands" to HANDS,
        "rules" to rules, "corrections" to corrections.map { mapOf("id" to it.id, "text" to it.text, "source" to it.source, "scope" to it.scope, "at" to it.at.toDouble()) },
        "history" to history,
    ), 1)
}
