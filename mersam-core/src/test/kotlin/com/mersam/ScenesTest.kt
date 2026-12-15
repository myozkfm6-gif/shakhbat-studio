package com.mersam

import com.shakhbat.scene.Episodes
import com.shakhbat.scene.Items
import com.shakhbat.scene.Projects
import com.shakhbat.scene.SceneProject
import com.shakhbat.scene.ScenePlayer
import com.shakhbat.scene.Sfx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.sqrt

class ScenesTest {
    private val all get() = Projects.ALL + Episodes.ALL

    @Test fun projectsAndEpisodesAreValid() {
        assertEquals(20, Projects.ALL.size)
        assertEquals(15, Episodes.ALL.size)
        assertEquals(35, all.map { it.id }.toSet().size)
        for (p in all) {
            val back = SceneProject.fromJson(p.toJson())
            assertEquals(p.id, back.id); assertEquals(p.actors.size, back.actors.size); assertEquals(p.items.size, back.items.size)
            assertEquals(p.sounds, back.sounds); assertEquals(p.toJson(), back.toJson())
            for (a in p.actors) for (c in a.actions) assertTrue("${p.id}/${a.id}: ${c.type} at ${c.at}", c.at <= p.seconds)
            for (i in p.items) assertTrue("${p.id}: غرض غير معروف ${i.kind}", i.kind in Items.KINDS_AR)
        }
        for (e in Episodes.ALL) {
            assertTrue("${e.id} ${e.seconds}", e.seconds in 175f..200f)
            assertTrue(e.noText)
            assertTrue(e.actors.all { it.who in Episodes.CAST })
        }
        assertEquals(60f, Projects.streetWalk().seconds, 0.01f)
        assertEquals(20f, Projects.sunMoon().seconds, 0.01f)
        println("durations: " + all.joinToString { "${it.id}=${it.seconds.toInt()}s/${it.actors.sumOf { a -> a.actions.size }}act/${it.items.size}it" })
    }

    @Test fun soundsAreAudibleAndBounded() {
        for (p in listOf(Projects.rainWalk(), Projects.sunMoon(), Episodes.ALL[0], Episodes.ALL[7])) {
            val plan = ScenePlayer(p).soundPlan()
            assertTrue(p.id, plan.hits.isNotEmpty() || plan.beds.isNotEmpty())
            val t0 = System.currentTimeMillis()
            val pcm = Sfx.render(plan)
            val ms = System.currentTimeMillis() - t0
            var sum = 0.0; var peak = 0; for (v in pcm) { sum += v.toDouble() * v; if (kotlin.math.abs(v.toInt()) > peak) peak = kotlin.math.abs(v.toInt()) }
            val rms = sqrt(sum / pcm.size)
            println("audio ${p.id}: ${pcm.size / 22050}s rms=${rms.toInt()} peak=$peak beds=${plan.beds.size} hits=${plan.hits.size} in ${ms}ms")
            assertTrue("${p.id} صامت", rms > 300)
            assertTrue(peak <= 32767)
            System.getProperty("mersam.previews")?.let { writeWav(File(it, "audio_${p.id}.wav"), pcm) }
        }
        // كل ضربة وجو معروفين يطلعون صوت
        for (h in Sfx.HITS_AR.keys) { val pcm = Sfx.render(Sfx.Plan(3f, emptyList(), listOf(0.2f to h))); assertTrue(h, pcm.any { kotlin.math.abs(it.toInt()) > 500 }) }
        for (b in Sfx.BEDS_AR.keys) { val pcm = Sfx.render(Sfx.Plan(8f, listOf(Sfx.Bed(b, 0f, 8f)), emptyList())); assertTrue(b, pcm.any { kotlin.math.abs(it.toInt()) > 300 }) }
    }

    @Test fun contactSheets() {
        val dir = System.getProperty("mersam.previews") ?: return
        val pick = (Projects.ALL + Episodes.ALL)
        for (p in pick) {
            val pl = ScenePlayer(p)
            val n = 6
            val times = (0 until n).map { (it + 0.5f) * p.seconds / n }
            val tw = 426; val th = 240
            val sheet = BufferedImage(tw * 3, th * 2, BufferedImage.TYPE_INT_RGB)
            val g = sheet.createGraphics()
            val t0 = System.currentTimeMillis()
            for ((k, t) in times.withIndex()) {
                val img = AwtInk.render(pl.picture((t * p.fps).toInt()))
                g.drawImage(img, (k % 3) * tw, (k / 3) * th, tw, th, null)
            }
            g.dispose()
            ImageIO.write(sheet, "png", File(dir, "scene_${p.id}.png"))
            println("sheet ${p.id}: ${(System.currentTimeMillis() - t0) / n}ms/frame")
        }
    }

    private fun writeWav(f: File, pcm: ShortArray, rate: Int = 22050) {
        val data = java.io.ByteArrayOutputStream()
        val bb = java.nio.ByteBuffer.allocate(44 + pcm.size * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray()); bb.putInt(36 + pcm.size * 2); bb.put("WAVEfmt ".toByteArray()); bb.putInt(16); bb.putShort(1); bb.putShort(1); bb.putInt(rate); bb.putInt(rate * 2); bb.putShort(2); bb.putShort(16)
        bb.put("data".toByteArray()); bb.putInt(pcm.size * 2); for (v in pcm) bb.putShort(v)
        data.write(bb.array()); f.parentFile.mkdirs(); f.writeBytes(data.toByteArray())
    }
}
