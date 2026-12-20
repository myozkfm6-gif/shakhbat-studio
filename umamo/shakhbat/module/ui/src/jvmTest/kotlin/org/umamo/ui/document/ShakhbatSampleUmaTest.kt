package org.umamo.ui.document

import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.umamo.edit.EditorSession
import org.umamo.format.uma.UmaModel
import org.umamo.ui.viewport.AtlasPageBinding
import java.io.File
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * شخبط: يفتح ملف PSD المرفق ويا أومامو (test/ret.psd) بنفس محمّل المحرر، ويحفظه دمية .uma بنفس كاتب
 * «ملف ▸ حفظ»، ويرجع يفتحها. الملف الناتج ينحفظ بـ build/shakhbat-sample/ret.uma حتى فحص المحاكي يفتحه.
 */
class ShakhbatSampleUmaTest {
	@Test
	fun theBundledPsdBecomesAPuppetFile() =
		runBlocking {
			val psd = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "test/ret.psd") }.first { it.isFile }
			val document = assertIs<PuppetDocument>(assertIs<DocumentLoad.Loaded>(loadDocument(PlatformFile(psd))).document)
			val session = EditorSession(document.puppet, document.liveParams.values)
			val binding = AtlasPageBinding(document.puppet.atlas, document.textures)
			val out = File("build/shakhbat-sample").apply { mkdirs() }
			val target = File(out, "ret.uma")
			val outcome = writeUmaDocument(document, UmaModel.create(umamoWriterInfo()), session.model.value, binding, JsonObject(emptyMap()), PlatformFile(target))
			assertIs<UmaWriteOutcome.Written>(outcome, "the save succeeds: ${(outcome as? UmaWriteOutcome.Failed)?.reason}")
			val reopened = assertIs<UmaDocument>(assertIs<DocumentLoad.Loaded>(loadDocument(target.readBytes(), target.name, target.path)).document)
			assertTrue(reopened.puppet.drawables.isNotEmpty(), "the puppet has drawables")
			println("shakhbat sample: ${target.absolutePath} ${target.length()} bytes, ${reopened.puppet.drawables.size} drawables, ${reopened.puppet.parts.size} parts")
		}
}
