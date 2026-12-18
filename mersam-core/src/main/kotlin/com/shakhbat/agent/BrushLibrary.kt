package com.shakhbat.agent

import com.mersam.util.JObj
import com.mersam.util.Json

/**
 * مكتبة فرش ڤيلرو (48 فرشاة من ToonCraft، رخصة MIT أو Apache-2.0) محولة لإعدادات محرك شخبط.
 * الوكيل يكدر يطلب فرشاة باسمها: {"t":"brush","preset":"hb_pencil","color":"#333333"}.
 * فرش السكتش (قلم رصاص) سقفها 5 بكسل دائماً حتى خطوط التخطيط تبقى رفيعة ونظيفة.
 */
object BrushLibrary {
    const val SKETCH_MAX_PX = 5f
    data class Preset(val id: String, val name: String, val nameAr: String, val set: String, val setAr: String, val tool: String,
                      val size: Float, val maxSize: Float, val opacity: Float, val hardness: Float, val spacing: Float, val smoothing: Float,
                      val sizePressure: Float, val pixelPerfect: Boolean)

    val presets: List<Preset> by lazy {
        val text = BrushLibrary::class.java.getResourceAsStream("/brushes/velro.json")?.use { it.readBytes().toString(Charsets.UTF_8) } ?: return@lazy emptyList()
        @Suppress("UNCHECKED_CAST") val o = JObj(Json.parse(text) as Map<String, Any?>)
        o.objs("sets").flatMap { s ->
            s.objs("brushes").map { b ->
                Preset(b.str("id"), b.str("name"), b.str("name_ar"), s.str("id"), s.str("name_ar"), b.str("tool"), b.float("size", 8f), b.float("max_size", 80f),
                    b.float("opacity", 1f), b.float("hardness", 0.9f), b.float("spacing", 0.1f), b.float("smoothing", 0.1f), b.float("size_pressure"), b.bool("pixel_perfect"))
            }
        }
    }
    private val byId by lazy { presets.associateBy { it.id } }
    fun get(id: String): Preset? = byId[id.trim().lowercase().replace(' ', '_')] ?: presets.firstOrNull { it.name.equals(id.trim(), true) || it.nameAr == id.trim() }

    /** أسماء الفرش المتاحة للرسم بالمحرك الأساسي (البكسل والتعبئة لهم أدواتهم الخاصة). */
    fun forPrompt(): String = presets.filter { it.tool in AgentProtocol.BRUSHES }.groupBy { it.setAr }
        .entries.joinToString("\n") { (set, l) -> "$set: " + l.joinToString("، ") { "${it.id} (${it.nameAr}${if (it.tool == "pencil") "، ≤5px" else ""})" } }

    /** يطبق حد السكتش: القلم الرصاص ما يتجاوز 5 بكسل. */
    fun clampSketch(tool: String, size: Float) = if (tool == "pencil") size.coerceAtMost(SKETCH_MAX_PX) else size
}
