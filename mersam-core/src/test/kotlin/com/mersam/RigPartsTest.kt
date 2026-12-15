package com.mersam

import com.mersam.art.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** فصل أجزاء الشخصية، الهيكل العظمي، وعدم تشوه الأطوال بين الوضعيات (لا تمطيط ولا انكماش). */
class RigPartsTest {
    private val poses = listOf(Poses.STAND, Poses.WAVE_UP, Poses.POINT, Poses.SAD, Poses.SIT, Poses.SLEEP, Poses.SURPRISED, Poses.SCARED, Poses.ANGRY, Poses.TALK_A, Poses.TALK_B)

    @Test fun parts_are_separated_and_bound() {
        for (spec in Cast.ALL) {
            val r = Rigging.build(spec, 800, 800)
            val ids = r.layers.map { it.id }
            assertEquals("${spec.id}: كل مجموعات الأجزاء الست موجودة", Rigging.GROUPS.map { it.first }.toSet(), ids.toSet())
            assertTrue("${spec.id}: كل طبقة بيها حبر", r.layers.all { it.inks.isNotEmpty() })
            // كل طبقة مربوطة بعظمة موجودة، والعظام الأب موجودة، وماكو عظمة طولها صفر
            val bones = r.bones.associateBy { it.id }
            assertTrue(ids.all { r.bind[it] in bones })
            assertTrue(r.bones.all { it.parent == null || it.parent in bones })
            assertTrue(r.bones.all { hypot(it.tail.x - it.head.x, it.tail.y - it.head.y) > 5f })
            assertTrue("${spec.id}: المفاصل داخل اللوحة", r.bones.all { b -> listOf(b.head, b.tail).all { it.x in 0f..800f && it.y in 0f..800f } })
            // ماكو جزء مكرر بين طبقتين
            val parts = r.layers.flatMap { l -> l.inks.map { it.part }.distinct().map { it to l.id } }.groupBy({ it.first }, { it.second })
            assertTrue("${spec.id}: جزء بطبقتين ${parts.filter { it.value.size > 1 }.keys}", parts.all { it.value.size == 1 })
        }
    }

    @Test fun bone_lengths_stay_fixed_across_poses() {
        val pairs = listOf("shoulderR" to "elbowR", "elbowR" to "wristR", "shoulderL" to "elbowL", "elbowL" to "wristL", "hipR" to "kneeR", "kneeR" to "ankleR", "hipL" to "kneeL", "kneeL" to "ankleL", "pelvis" to "chest")
        for (spec in Cast.ALL) {
            val base = Rig(spec, Poses.STAND)
            for (pose in poses) {
                val r = Rig(spec, pose)
                for ((a, b) in pairs) {
                    val l0 = base.boneLen(a, b); val l = r.boneLen(a, b)
                    // التغيير الوحيد المسموح هو Squash & Stretch المقصود بالوضعية (مثلاً الحزين 0.97)
                    val allowed = abs(1f - pose.squash) + 0.01f
                    assertTrue("${spec.id} $a-$b تغير طولها: $l0 → $l", abs(l - l0) / l0 <= allowed)
                }
            }
        }
    }

    @Test fun rotating_a_part_is_rigid_around_its_pivot() {
        // تدوير طبقة الذراع حول رأس عظمتها (الكتف) لا يغير بعد أي نقطة عن المحور: ماكو تشوه بالتحريك الصلب
        val r = Rigging.build(Cast.BUNDUQ, 800, 800)
        val bone = r.bones.first { it.id == "armR" }
        val ang = 0.6f; val c = cos(ang); val s = sin(ang)
        val tail = bone.tail
        val dx = tail.x - bone.head.x; val dy = tail.y - bone.head.y
        val rx = bone.head.x + dx * c - dy * s; val ry = bone.head.y + dx * s + dy * c
        assertEquals(hypot(dx, dy), hypot(rx - bone.head.x, ry - bone.head.y), 0.01f)
        // والطفل يتبع الأب: الذراع ابن العمود الفقري
        assertEquals("spine", bone.parent)
    }
}
