package com.shakhbat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/**
 * المواصفات §0/§22: الدمية والسيف. الحالة الأصلية مسجلة في docs/assets/mascots-manifest.json
 * (البصمة، الحجم، لوحة الرسم، عدد الإطارات، موقع وحجم ومدة وأعلام كل إطار، التكرار).
 * الاختبار يشتغل على نسخة مكررة، ثم يقارن الأصل آلياً بالحالة المسجلة: أي تغيير يُفشل البناء.
 */
class MascotGuardTest {
    private val root = File("..").canonicalFile
    private val manifest = File(root, "docs/assets/mascots-manifest.json").readText()

    private class Webp(val canvas: List<Int>, val loop: Int, val frames: List<List<Int>>)

    private fun parse(b: ByteArray): Webp {
        require(String(b, 0, 4) == "RIFF" && String(b, 8, 4) == "WEBP")
        fun u24(o: Int) = (b[o].toInt() and 255) or ((b[o + 1].toInt() and 255) shl 8) or ((b[o + 2].toInt() and 255) shl 16)
        fun u32(o: Int) = u24(o) or ((b[o + 3].toInt() and 255) shl 24)
        var i = 12; var canvas = listOf(0, 0); var loop = -1; val frames = ArrayList<List<Int>>()
        while (i + 8 <= b.size) {
            val t = String(b, i, 4); val n = u32(i + 4); val d = i + 8
            when (t) {
                "VP8X" -> canvas = listOf(u24(d + 4) + 1, u24(d + 7) + 1)
                "ANIM" -> loop = (b[d + 4].toInt() and 255) or ((b[d + 5].toInt() and 255) shl 8)
                "ANMF" -> frames += listOf(u24(d) * 2, u24(d + 3) * 2, u24(d + 6) + 1, u24(d + 9) + 1, u24(d + 12), b[d + 15].toInt() and 255)
            }
            i += 8 + n + (n and 1)
        }
        return Webp(canvas, loop, frames)
    }

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    private fun field(asset: String, key: String): String {
        val block = manifest.substringAfter("\"$asset\"")
        return Regex("\"$key\":\\s*\"?([^,\"\\n]+)").find(block)!!.groupValues[1].trim()
    }
    private fun state(b: ByteArray): Map<String, String> {
        val w = parse(b)
        return mapOf(
            "sha256" to sha(b), "bytes" to b.size.toString(), "loop" to w.loop.toString(),
            "frame_count" to w.frames.size.toString(), "duration_ms" to w.frames.sumOf { it[4] }.toString(),
            "frames_table_sha256" to sha(w.frames.joinToString(";") { it.joinToString(",") }.toByteArray()),
            "canvas" to w.canvas.joinToString(","))
    }

    @Test fun dollAndSwordKeepTheirOriginalStateAfterATestOnACopy() {
        for (asset in listOf("mascot_doll", "mascot_sword")) {
            val original = File(root, "app/src/main/res/raw/$asset.webp")
            val before = state(original.readBytes())
            // الاختبار على نسخة مكررة، مو على الأصل
            val copy = File.createTempFile(asset, ".webp").apply { deleteOnExit() }
            original.copyTo(copy, overwrite = true)
            val dup = parse(copy.readBytes())
            assertTrue("$asset: الحركة لازم تبقى (المدة مو صفر)", dup.frames.isNotEmpty() && dup.frames.all { it[4] > 0 })
            copy.writeBytes(copy.readBytes().also { it[it.size - 1] = (it.last() + 1).toByte() }) // تجربة تعديل على النسخة فقط
            // مقارنة آلية: الأصل ما تغير، ويطابق الحالة المسجلة
            val after = state(original.readBytes())
            assertEquals("$asset تغير أثناء الاختبار", before, after)
            for (k in listOf("sha256", "bytes", "loop", "frame_count", "duration_ms", "frames_table_sha256"))
                assertEquals("$asset: $k يختلف عن الحالة الأصلية المسجلة", field(asset, k), after[k])
            val canvas = Regex("\"canvas\":\\s*\\[\\s*(\\d+),\\s*(\\d+)").find(manifest.substringAfter("\"$asset\""))!!.groupValues
            assertEquals("$asset: حجم اللوحة", "${canvas[1]},${canvas[2]}", after["canvas"])
        }
    }

    @Test fun mascotsAreStillWiredToTheirOriginalNames() {
        val src = File(root, "app/src/main/java/com/shakhbat/ui/Mascots.kt").readText()
        assertTrue(src.contains("R.raw.mascot_doll") && src.contains("R.raw.mascot_sword"))
    }
}
