package com.mersam.art

/**
 * تجهيز الشخصية للتحريك بالعظام (الوضع C): يفصل رسم الشخصية بوضعية الربط (Bind Pose) إلى طبقات أجزاء،
 * ويبني هيكلاً عظمياً من مفاصل الـRig الحقيقية نفسها، ويحدد أي طبقة تتبع أي عظمة.
 */
object Rigging {
    class PartLayer(val id: String, val nameAr: String, val inks: List<Ink>)
    class BoneSpec(val id: String, val nameAr: String, val head: P, val tail: P, val parent: String?)
    class RigOut(val layers: List<PartLayer>, val bones: List<BoneSpec>, val bind: Map<String, String>)

    val GROUPS = listOf("legL" to "الساق اليسرى", "armL" to "الذراع اليسرى", "torso" to "الجذع", "legR" to "الساق اليمنى", "head" to "الرأس", "armR" to "الذراع اليمنى")

    fun group(part: String): String = when {
        part == "construct" || part == "groundShadow" -> "skip"
        part.endsWith("L") && (part.startsWith("leg") || part.startsWith("shoe") || part.startsWith("sole") || part.startsWith("shorts")) -> "legL"
        part.endsWith("R") && (part.startsWith("leg") || part.startsWith("shoe") || part.startsWith("sole") || part.startsWith("shorts")) -> "legR"
        part.endsWith("L") && (part.startsWith("arm") || part.startsWith("hand") || part.startsWith("sleeve")) -> "armL"
        part.endsWith("R") && (part.startsWith("arm") || part.startsWith("hand") || part.startsWith("sleeve")) -> "armR"
        part in setOf("hips", "skirt", "shirt", "collar", "innerShirt", "jacketEdge", "tie", "shirtShade", "backpack", "strapL", "strapR", "scarfTail", "neck", "prop") -> "torso"
        else -> "head"
    }

    /** يرسم الشخصية بوضعية الربط (أمامية، الذراعان مفتوحتان قليلاً) ويقسمها على لوحة [w]×[h]. */
    fun build(spec: CharacterSpec, w: Int, h: Int, level: Level = Level.FINAL): RigOut {
        val pose = Poses.STAND.copy(armR = Limb(4f, 28f, 6f), armL = Limb(-4f, 28f, 6f), legR = Leg(0f, 6f), legL = Leg(0f, 6f))
        val d = CharacterPainter.draw(spec, pose, Face(Expr.HAPPY))
        val xf = Compose.place(spec, w / 2f, h * 0.92f, h * 0.84f)
        val byGroup = LinkedHashMap<String, MutableList<Prim>>()
        for (p in d.prims) { val g = group(p.part); if (g != "skip") byGroup.getOrPut(g) { ArrayList() } += p }
        val layers = GROUPS.mapNotNull { (g, ar) -> byGroup[g]?.let { PartLayer(g, ar, Compose.inks(CharacterDrawing(spec, it, d.joints, d.headBox, d.parts), level, xf)) } }
        val j = d.joints.mapValues { xf.map(it.value) }
        fun jp(n: String) = j[n] ?: error("المفصل $n غير موجود")
        val bones = listOf(
            BoneSpec("spine", "العمود الفقري", jp("pelvis"), jp("chest"), null),
            BoneSpec("neck", "الرقبة والرأس", jp("chest"), jp("head"), "spine"),
            BoneSpec("armR", "الذراع اليمنى", jp("shoulderR"), jp("wristR"), "spine"),
            BoneSpec("armL", "الذراع اليسرى", jp("shoulderL"), jp("wristL"), "spine"),
            BoneSpec("legR", "الساق اليمنى", jp("hipR"), jp("ankleR"), null),
            BoneSpec("legL", "الساق اليسرى", jp("hipL"), jp("ankleL"), null),
        )
        val bind = mapOf("torso" to "spine", "head" to "neck", "armR" to "armR", "armL" to "armL", "legR" to "legR", "legL" to "legL")
        return RigOut(layers, bones, bind)
    }
}
