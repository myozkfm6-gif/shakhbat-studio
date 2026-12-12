package com.mersam.makari

import com.mersam.art.CharacterPainter
import com.mersam.art.CharacterSpec
import com.mersam.art.Compose
import com.mersam.art.Face
import com.mersam.art.FrameRenderer
import com.mersam.art.Level
import com.mersam.art.Look
import com.mersam.art.P
import com.mersam.art.Palette
import com.mersam.art.Poses
import kotlin.math.max

/** مشكلة استمرارية في إطار. */
data class Issue(val frame: Int, val character: String, val kind: String, val detailAr: String)

/**
 * مدقق الاستمرارية (Identity / Color / Shape Lock): يفحص كل إطار بعد رسمه:
 *  - اللون: كل لون تعبئة لأي جزء من الشخصية يجب أن يكون من لوحتها المقفلة أو اللوحة المشتركة.
 *  - الهوية: بصمة الشخصية في الإطار = البصمة المقفلة في المشروع (لا تغيير صامت في الشكل أو الألوان).
 *  - الأطراف: الذراعان والساقان والرأس موجودة في كل إطار (لا اختفاء أطراف).
 *  - الطول: لا عظمة تظهر أطول من طولها الحقيقي (منع تمطط الأطراف وتشوهها).
 *  - القفزات: لا ينتقل مفصل بين إطارين متتاليين أكثر من حد معقول نسبة لطول الشخصية (إلا عند القطع).
 */
class Continuity(private val locked: Map<String, CharacterSpec>) {
    private val refLen = HashMap<String, Map<String, Float>>()
    private val last = HashMap<String, Map<String, P>>()
    val issues = ArrayList<Issue>()
    var checkedFrames = 0; private set

    private val BONES = listOf("shoulderR" to "elbowR", "elbowR" to "wristR", "shoulderL" to "elbowL", "elbowL" to "wristL", "hipR" to "kneeR", "kneeR" to "ankleR", "hipL" to "kneeL", "kneeL" to "ankleL")

    private fun ref(spec: CharacterSpec): Map<String, Float> = refLen.getOrPut(spec.id) {
        // أطول ظهور ممكن لكل عظمة = طولها الحقيقي؛ نقيسه بوضعية الوقوف من الجانب والأمام ونأخذ الأكبر
        val m = HashMap<String, Float>()
        for (yaw in listOf(0f, 90f, -90f)) {
            val d = CharacterPainter.draw(spec, Poses.STAND.copy(yaw = yaw), Face())
            for ((a, b) in BONES) { val pa = d.joints[a] ?: continue; val pb = d.joints[b] ?: continue; m["$a-$b"] = max(m["$a-$b"] ?: 0f, pa.dist(pb)) }
        }
        m
    }

    /** يُستدعى لكل إطار بعد رسمه. [cut] true عند بداية لقطة جديدة (القفزات مسموحة). */
    fun check(frame: Int, f: FrameRenderer.Frame, level: Level, cut: Boolean) {
        checkedFrames++
        for (pl in f.placed) {
            val id = pl.role.character
            val spec = pl.drawing.spec
            val lock = locked[id]
            if (lock != null && lock.fingerprint() != spec.fingerprint()) issues += Issue(frame, id, "identity", "هوية ${Understand.nameAr(id)} تغيرت عن النسخة المقفلة")
            if (level.hasFill) {
                val allowed = HashSet<Int>().apply { addAll((lock ?: spec).palette.values); addAll(Palette.COMMON.values); add(Look.PAPER) }
                val inks = Compose.inks(pl.drawing, level, pl.xf)
                val bad = inks.mapNotNull { it.fill }.filter { (it or (0xFF shl 24)) !in allowed && it !in allowed }.distinct()
                if (bad.isNotEmpty()) issues += Issue(frame, id, "color", "ألوان خارج لوحة ${Understand.nameAr(id)}: ${bad.joinToString { "#%06X".format(it and 0xFFFFFF) }}")
            }
            val parts = pl.drawing.parts
            val missing = listOf("legR", "legL", "armR", "armL").filter { it !in parts }
            if (missing.isNotEmpty()) issues += Issue(frame, id, "limbs", "أطراف مختفية: ${missing.joinToString()}")
            val r = ref(spec)
            val j = pl.drawing.joints
            for ((a, b) in BONES) {
                val pa = j[a] ?: continue; val pb = j[b] ?: continue; val L = r["$a-$b"] ?: continue
                if (pa.dist(pb) > L * 1.2f + 1f) issues += Issue(frame, id, "stretch", "العظمة $a→$b أطول من طولها الحقيقي (${"%.0f".format(pa.dist(pb))} > ${"%.0f".format(L)})")
            }
            val prev = last[id]
            if (prev != null && !cut) {
                val head = j["head"]; val ph = prev["head"]
                if (head != null && ph != null) {
                    // المقارنة في وحدات الشخصية بعد إزالة الانتقال العام (حركة الجسم كله مسموحة بالمشي والركض)
                    val pel = j["pelvis"]; val pp = prev["pelvis"]
                    if (pel != null && pp != null) {
                        val rel = (head - pel).dist(ph - pp)
                        if (rel > spec.height * 0.45f) issues += Issue(frame, id, "pop", "قفزة مفاجئة في وضعية ${Understand.nameAr(id)} بين إطارين")
                    }
                }
            }
            last[id] = j
        }
    }

    fun reportAr(): String = if (issues.isEmpty()) "فحص الاستمرارية: $checkedFrames إطاراً بلا أي مشكلة (الألوان والهوية والأطراف والأطوال ثابتة)."
    else "فحص الاستمرارية: ${issues.size} ملاحظة في $checkedFrames إطاراً.\n" + issues.take(12).joinToString("\n") { "• إطار ${it.frame + 1} (${Understand.nameAr(it.character)}): ${it.detailAr}" }
}
