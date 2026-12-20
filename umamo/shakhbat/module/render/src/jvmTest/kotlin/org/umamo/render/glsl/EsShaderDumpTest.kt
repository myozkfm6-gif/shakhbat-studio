package org.umamo.render.glsl

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// شخبط: يكتب شيدرات Es300 (بعد تحويل مخزن المواقع) لمجلد build حتى يفحصها glslangValidator،
// ويتأكد ما بقى أي samplerBuffer (غير موجود بـ GLES 3.0).
class EsShaderDumpTest {
	@Test
	fun dumpsCompilableEsShaders() {
		val dir = File(System.getProperty("user.dir"), "build/es-shaders").apply { mkdirs() }
		val all = allEsShaderSources()
		assertTrue(all.size >= 19)

		for ((name, stage, source) in all) {
			assertFalse(source.contains("samplerBuffer"), "$name.$stage still uses samplerBuffer")
			assertTrue(source.startsWith("#version 300 es"), "$name.$stage")
			File(dir, "$name.$stage").writeText(source)
		}
	}
}
