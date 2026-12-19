package com.shakhbat.characters

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.GZIPInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EngineCharactersTest {
    private fun asset(p: String) = listOf(File("app/src/main/assets/$p"), File("src/main/assets/$p")).firstOrNull { it.exists() } ?: File("src/main/assets/$p")

    @Test fun everyBundledCharacterHasItsFilesAndThumbnail() {
        val all = EngineCharacters.all
        assertEquals("ids unique", all.size, all.map { it.id }.toSet().size)
        all.forEach { c ->
            assertTrue("thumb ${c.thumb}", asset(c.thumb).length() > 0)
            if (c.bundled && c.kind != EngineCharacters.Kind.HAYKAL) assertTrue("main ${c.main}", asset(c.main).length() > 0)
            c.video?.let { assertTrue("video $it", asset(it).length() > 1000) }
        }
    }

    @Test fun bundledPsdFilesAreRealPhotoshopFiles() {
        EngineCharacters.all.filter { it.kind == EngineCharacters.Kind.PSD && it.bundled }.forEach { c ->
            val head = asset(c.main).inputStream().use { it.readNBytes(4) }
            assertEquals(c.id, "8BPS", String(head))
        }
    }

    @Test fun synfigScenesAreValidCompressedSynfigFiles() {
        EngineCharacters.all.filter { it.kind == EngineCharacters.Kind.SYNFIG }.forEach { c ->
            val text = GZIPInputStream(asset(c.main).inputStream()).use { it.readNBytes(400) }.toString(Charsets.UTF_8)
            assertTrue(c.id, text.contains("<canvas"))
        }
    }

    @Test fun downloadsHaveOfficialUrlAndChecksum() {
        EngineCharacters.all.filter { !it.bundled }.forEach { c ->
            assertTrue(c.id, c.pack!!.url.startsWith("https://github.com/tsunehimatoi/psd2live-examples/releases/download/"))
            assertTrue(c.id, Regex("[0-9a-f]{64}").matches(EngineCharacters.sha(c)))
        }
    }

    @Test fun rigbyDemosAreBundledInTheHaykalSource() {
        val root = listOf(File("rigby2d/upstream/branding"), File("../rigby2d/upstream/branding")).first { it.exists() }
        EngineCharacters.all.filter { it.kind == EngineCharacters.Kind.HAYKAL }.forEach { c ->
            assertTrue(c.id, File(root, "${c.main}/${c.main}.rigby").length() > 0)
        }
        assertTrue(File(root, "DEMO-LICENSE.md").exists())
    }

    @Test fun unzipSkipsHistoryCmo3AndPathsOutsideTheFolder() {
        val bytes = ByteArrayOutputStream().also { b -> ZipOutputStream(b).use { z ->
            for ((n, d) in listOf("x/psd-input/x.psd" to "8BPS", "x/history/v1/old.psd" to "old", "x/m.cmo3" to "c", "../evil.txt" to "e")) {
                z.putNextEntry(ZipEntry(n)); z.write(d.toByteArray()); z.closeEntry()
            }
        } }.toByteArray()
        val out = Files.createTempDirectory("chars").toFile()
        val n = EngineCharacters.unzip(ByteArrayInputStream(bytes), File(out, "c").apply { mkdirs() })
        assertEquals(1, n)
        assertTrue(File(out, "c/x/psd-input/x.psd").exists())
        assertFalse(File(out, "evil.txt").exists())
    }
}
