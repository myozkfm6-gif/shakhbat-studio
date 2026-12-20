package org.umamo.render.glsl

// شخبط — طبقة أندرويد لأومامو.
// GLES 3.0 ما بيه texture buffer (يجي بـ 3.2)، فمخزن المواقع المشوّهة بالأندرويد خامة RG32F ثنائية الأبعاد
// عرضها [ES_POSITION_STORE_WIDTH]، والفهرس i ينقرا من (i % العرض، i / العرض).  هذي الدالة تحول مصدر
// شيدر Es300 الأصلي (glue وoverlay) لهالشكل بدون ما نغير ملفات الشيدر الأصلية.

/** عرض خامة مخزن المواقع بالتكسلات (GLES 3.0 يضمن خامات 2048 على الأقل). */
internal const val ES_POSITION_STORE_WIDTH: Int = 1024

private const val BUFFER_DECLARATION = "uniform samplerBuffer positionBuffer;"

/**
 * يحول شيدر Es300 الي يقرا `samplerBuffer positionBuffer` لقراءة من خامة ثنائية الأبعاد، ويضيف دقة highp
 * للعينات (خامات RG32F تحتاجها).  أي شيدر ما بيه المخزن يرجع بس مع سطر الدقة.
 *
 * @param String source مصدر Es300 كما يطلعه مولد الشيدرات الأصلي.
 * @return String مصدر يتجمع على GLES 3.0.
 */
internal fun esPositionStoreSource(source: String): String {
	val headerEnd = source.indexOf("precision highp int;\n").let { if (it < 0) -1 else it + "precision highp int;\n".length }
	val withPrecision =
		if (headerEnd > 0) {
			source.substring(0, headerEnd) + "precision highp sampler2D;\nprecision highp isampler2D;\n" + source.substring(headerEnd)
		} else {
			source
		}

	if (!withPrecision.contains(BUFFER_DECLARATION)) {
		return withPrecision
	}

	val fetch =
		"uniform highp sampler2D positionBuffer;\n" +
			"vec4 umamoFetchPosition(int index) {\n" +
			"\treturn texelFetch(positionBuffer, ivec2(index % $ES_POSITION_STORE_WIDTH, index / $ES_POSITION_STORE_WIDTH), 0);\n" +
			"}\n"

	// نبدل القراءات أولاً، بعدين نحط الدالة المساعدة (حتى ما تنبدل قراءتها هي نفسها)
	return withPrecision
		.replace("texelFetch(positionBuffer, ", "umamoFetchPosition(")
		.replace(BUFFER_DECLARATION, fetch)
}

/** كل شيدرات أومامو بلهجة Es300 بعد التحويل، للفحص (اسم، مرحلة، مصدر). */
internal fun allEsShaderSources(): List<Triple<String, String, String>> {
	val d = GlslDialect.Es300
	val list =
		listOf(
			Triple("puppet", "vert", puppetVertexShader(d)),
			Triple("puppet", "frag", puppetFragmentShader(d)),
			Triple("glue", "vert", glueVertexShader(d)),
			Triple("atlasPage", "vert", atlasPageVertexShader(d)),
			Triple("grid", "vert", gridVertexShader(d)),
			Triple("grid", "frag", gridFragmentShader(d)),
			Triple("axis", "vert", axisVertexShader(d)),
			Triple("axis", "frag", axisFragmentShader(d)),
			Triple("composite", "vert", compositeVertexShader(d)),
			Triple("composite", "frag", compositeFragmentShader(d)),
			Triple("overlayFace", "vert", overlayFaceFillVertexShader(d)),
			Triple("overlayEdge", "vert", overlayEdgeVertexShader(d)),
			Triple("overlayVertexDot", "vert", overlayDotVertexShader(d, fromFaceCentroid = false)),
			Triple("overlayFaceDot", "vert", overlayDotVertexShader(d, fromFaceCentroid = true)),
			Triple("overlayFill", "frag", overlayFragmentShader(d, OverlayShape.Fill)),
			Triple("overlayBand", "frag", overlayFragmentShader(d, OverlayShape.Band)),
			Triple("overlayRound", "frag", overlayFragmentShader(d, OverlayShape.Round)),
			Triple("tfDeform", "vert", tfDeformVertexShader(d)),
			Triple("tfDiscard", "frag", tfDiscardFragmentShader(d)),
		)

	return list.map { (name, stage, src) -> Triple(name, stage, esPositionStoreSource(src)) }
}
