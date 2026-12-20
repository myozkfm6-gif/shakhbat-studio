package org.umamo.render.gles

import android.opengl.GLES30
import org.umamo.format.raster.RasterImage
import org.umamo.render.device.DeformCapturePipeline
import org.umamo.render.device.DeformedPositionStore
import org.umamo.render.device.FrameEncoder
import org.umamo.render.device.GpuMesh
import org.umamo.render.device.GpuTexture
import org.umamo.render.device.MeshSpec
import org.umamo.render.device.OverlayMeshBuffers
import org.umamo.render.device.OverlayMeshSpec
import org.umamo.render.device.PipelinePurpose
import org.umamo.render.device.ReadbackTicket
import org.umamo.render.device.RenderDevice
import org.umamo.render.device.RenderPipeline
import org.umamo.render.device.RenderPipelineSpec
import org.umamo.render.device.RenderTarget
import org.umamo.render.device.RenderTargetSpec
import org.umamo.render.device.ScissorRect
import org.umamo.render.device.TextureFilter
import org.umamo.render.device.TextureFormat
import org.umamo.render.device.TextureWrap
import org.umamo.render.glsl.ES_POSITION_STORE_WIDTH
import org.umamo.render.glsl.GlslDialect
import org.umamo.render.glsl.OverlayShape
import org.umamo.render.glsl.atlasPageVertexShader
import org.umamo.render.glsl.axisFragmentShader
import org.umamo.render.glsl.axisVertexShader
import org.umamo.render.glsl.compositeFragmentShader
import org.umamo.render.glsl.compositeVertexShader
import org.umamo.render.glsl.esPositionStoreSource
import org.umamo.render.glsl.glueVertexShader
import org.umamo.render.glsl.gridFragmentShader
import org.umamo.render.glsl.gridVertexShader
import org.umamo.render.glsl.overlayDotVertexShader
import org.umamo.render.glsl.overlayEdgeVertexShader
import org.umamo.render.glsl.overlayFaceFillVertexShader
import org.umamo.render.glsl.overlayFragmentShader
import org.umamo.render.glsl.puppetFragmentShader
import org.umamo.render.glsl.puppetVertexShader
import org.umamo.render.glsl.tfDeformVertexShader
import org.umamo.render.glsl.tfDiscardFragmentShader
import org.umamo.render.puppet.GlueVertexAttributes
import org.umamo.render.puppet.flipRowsVertically
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer

/**
 * جهاز الرسم بالأندرويد على OpenGL ES 3.0 — شخبط نقلته حرفياً من GlRenderDevice (سطح المكتب) حسب ملاحظات
 * فريق أومامو بالملف الأصلي:
 *  - نفس الاستدعاءات بصيغة android.opengl.GLES30 (مخرجات بمصفوفات بدل القيم الراجعة).
 *  - مخزن المواقع المشوّهة: خامة RG32F ثنائية الأبعاد + transform feedback لبفر + نسخ PIXEL_UNPACK
 *    (texture buffer ما موجود بـ ES 3.0)، والشيدرات تتحول بـ [esPositionStoreSource].
 *  - خامات الفلوت دائماً NEAREST (RG32F ما يتفلتر بـ ES 3.0، والشيدرات تقراها بـ texelFetch).
 *  - CLAMP_TO_BORDER ما موجود بـ ES 3.0: الحافة الشفافة يسويها الشيدر نفسه (atlasTransparentBorder).
 * كل دالة تفترض سياق GLES حالي على نفس الخيط.
 */
class GlesRenderDevice : RenderDevice {
	private var emptyVao = 0
	private val renderPipelines = HashMap<RenderPipelineSpec, GlesRenderPipeline>()
	private var deformCapturePipeline: GlesDeformCapturePipeline? = null
	private val one = IntArray(1)

	private fun gen(block: (IntArray) -> Unit): Int {
		block(one)
		return one[0]
	}

	private fun ensureEmptyVao(): Int {
		if (emptyVao == 0) {
			emptyVao = gen { GLES30.glGenVertexArrays(1, it, 0) }
		}

		return emptyVao
	}

	override fun createTexture(
		width: Int,
		height: Int,
		format: TextureFormat,
		filter: TextureFilter,
		pixels: ByteArray?,
		wrap: TextureWrap,
	): GpuTexture {
		val handle = gen { GLES30.glGenTextures(1, it, 0) }
		GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, handle)
		setTextureParameters(if (format == TextureFormat.Rg32F) TextureFilter.Nearest else filter, wrap)
		GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
		GLES30.glTexImage2D(
			GLES30.GL_TEXTURE_2D,
			0,
			internalFormatOf(format),
			width,
			height,
			0,
			pixelFormatOf(format),
			pixelTypeOf(format),
			pixels?.let { directBytes(it) },
		)

		return GlesTexture(handle, filter, wrap)
	}

	override fun createFloatTexture(width: Int, height: Int, filter: TextureFilter, texels: FloatArray): GpuTexture {
		val handle = gen { GLES30.glGenTextures(1, it, 0) }
		GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, handle)
		setTextureParameters(TextureFilter.Nearest, TextureWrap.ClampToEdge)
		GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RG32F, width, height, 0, GLES30.GL_RG, GLES30.GL_FLOAT, scratchFloats(texels))

		return GlesTexture(handle, filter, TextureWrap.ClampToEdge)
	}

	override fun updateFloatTexture(texture: GpuTexture, width: Int, height: Int, texels: FloatArray) {
		GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, (texture as GlesTexture).handle)
		GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RG32F, width, height, 0, GLES30.GL_RG, GLES30.GL_FLOAT, scratchFloats(texels))
	}

	override fun createMesh(spec: MeshSpec): GpuMesh {
		val vao = gen { GLES30.glGenVertexArrays(1, it, 0) }
		GLES30.glBindVertexArray(vao)

		val positionVbo = uploadArrayBuffer(spec.restPositions, GLES30.GL_DYNAMIC_DRAW)
		GLES30.glEnableVertexAttribArray(0)
		GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 2 * Float.SIZE_BYTES, 0)

		val vertexCount = spec.restPositions.size / 2
		val safeUvs = if (spec.uvs.size >= vertexCount * 2) spec.uvs else FloatArray(vertexCount * 2)
		val uvVbo = uploadArrayBuffer(safeUvs, GLES30.GL_DYNAMIC_DRAW)
		GLES30.glEnableVertexAttribArray(1)
		GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 2 * Float.SIZE_BYTES, 0)

		var glueVbo = 0
		spec.glueAttributes?.let { attributes ->
			glueVbo = gen { GLES30.glGenBuffers(1, it, 0) }
			GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, glueVbo)
			val data = interleaveGlueAttributes(attributes)
			GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.remaining(), data, GLES30.GL_STATIC_DRAW)
			val stride = 3 * Int.SIZE_BYTES
			GLES30.glEnableVertexAttribArray(2)
			GLES30.glVertexAttribIPointer(2, 1, GLES30.GL_INT, stride, 0)
			GLES30.glEnableVertexAttribArray(3)
			GLES30.glVertexAttribIPointer(3, 1, GLES30.GL_INT, stride, Int.SIZE_BYTES)
			GLES30.glEnableVertexAttribArray(4)
			GLES30.glVertexAttribPointer(4, 1, GLES30.GL_FLOAT, false, stride, 2 * Int.SIZE_BYTES)
		}

		var indexEbo = 0

		if (spec.indices.isNotEmpty()) {
			val indexBuffer = directInts(spec.indices)
			indexEbo = gen { GLES30.glGenBuffers(1, it, 0) }
			GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, indexEbo)
			GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, spec.indices.size * Int.SIZE_BYTES, indexBuffer, GLES30.GL_STATIC_DRAW)
		}

		GLES30.glBindVertexArray(0)

		return GlesMesh(vao, positionVbo, uvVbo, glueVbo, indexEbo, vertexCount, spec.indices.size)
	}

	override fun updateMeshPositions(mesh: GpuMesh, restPositions: FloatArray) {
		subDataArrayBuffer((mesh as GlesMesh).positionVbo, restPositions)
	}

	override fun updateMeshUvs(mesh: GpuMesh, uvs: FloatArray) {
		subDataArrayBuffer((mesh as GlesMesh).uvVbo, uvs)
	}

	override fun createRenderTarget(spec: RenderTargetSpec): RenderTarget {
		val framebuffer = gen { GLES30.glGenFramebuffers(1, it, 0) }
		GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer)
		var colorTexture = 0
		var colorRenderbuffer = 0

		if (spec.sampled) {
			colorTexture = gen { GLES30.glGenTextures(1, it, 0) }
			GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, colorTexture)
			setTextureParameters(TextureFilter.Linear, TextureWrap.ClampToEdge)
			GLES30.glTexImage2D(
				GLES30.GL_TEXTURE_2D,
				0,
				internalFormatOf(spec.format),
				spec.width,
				spec.height,
				0,
				pixelFormatOf(spec.format),
				pixelTypeOf(spec.format),
				null,
			)
			GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, colorTexture, 0)
		} else {
			colorRenderbuffer = gen { GLES30.glGenRenderbuffers(1, it, 0) }
			GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, colorRenderbuffer)
			GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, internalFormatOf(spec.format), spec.width, spec.height)
			GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_RENDERBUFFER, colorRenderbuffer)
		}

		return GlesRenderTarget(framebuffer, colorTexture, colorRenderbuffer, spec.width, spec.height)
	}

	override fun createDeformedPositionStore(vertexCapacity: Int): DeformedPositionStore {
		val rows = maxOf(1, (vertexCapacity + ES_POSITION_STORE_WIDTH - 1) / ES_POSITION_STORE_WIDTH)
		val maxSize = maxTextureSize()
		check(rows <= maxSize) { "a deformed-position store of $vertexCapacity vertices needs $rows rows, over this GLES limit of $maxSize" }
		val bytes = rows * ES_POSITION_STORE_WIDTH * 2 * Float.SIZE_BYTES
		val buffer = gen { GLES30.glGenBuffers(1, it, 0) }
		GLES30.glBindBuffer(GLES30.GL_COPY_WRITE_BUFFER, buffer)
		GLES30.glBufferData(GLES30.GL_COPY_WRITE_BUFFER, bytes, null, GLES30.GL_DYNAMIC_COPY)
		GLES30.glBindBuffer(GLES30.GL_COPY_WRITE_BUFFER, 0)
		val texture = gen { GLES30.glGenTextures(1, it, 0) }
		GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
		setTextureParameters(TextureFilter.Nearest, TextureWrap.ClampToEdge)
		GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RG32F, ES_POSITION_STORE_WIDTH, rows, 0, GLES30.GL_RG, GLES30.GL_FLOAT, null)

		return GlesDeformedPositionStore(buffer, texture, vertexCapacity, rows)
	}

	override fun createRenderPipeline(spec: RenderPipelineSpec): RenderPipeline =
		renderPipelines.getOrPut(spec) {
			val (vertexSource, fragmentSource) = sourcesFor(spec.purpose)
			val program = linkGlesProgram(vertexSource, fragmentSource, spec.purpose.name)
			val writesDrawOrder = spec.purpose == PipelinePurpose.PuppetDeformDraw || spec.purpose == PipelinePurpose.PuppetGlueDraw
			GlesRenderPipeline(program, spec.blend, spec.cullBackFaces, GlesUniformLocations(program), writesDrawOrder)
		}

	override fun createDeformCapturePipeline(): DeformCapturePipeline =
		deformCapturePipeline ?: run {
			val program = attachGlesShaders(es(tfDeformVertexShader(DIALECT)), es(tfDiscardFragmentShader(DIALECT)))
			GLES30.glTransformFeedbackVaryings(program, arrayOf("outWorld"), GLES30.GL_INTERLEAVED_ATTRIBS)
			GLES30.glLinkProgram(program)
			GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, one, 0)
			check(one[0] != GLES30.GL_FALSE) { "deform-capture program link failed: ${GLES30.glGetProgramInfoLog(program)}" }
			GlesDeformCapturePipeline(program, GlesUniformLocations(program)).also { deformCapturePipeline = it }
		}

	override fun destroyTexture(texture: GpuTexture) {
		deleteTextures((texture as GlesTexture).handle)
	}

	override fun destroyMesh(mesh: GpuMesh) {
		val glMesh = mesh as GlesMesh
		GLES30.glDeleteVertexArrays(1, intArrayOf(glMesh.vao), 0)
		deleteBuffers(glMesh.positionVbo, glMesh.uvVbo, glMesh.glueVbo, glMesh.indexEbo)
	}

	override fun updateDeformedPositions(store: DeformedPositionStore, vertexOffset: Int, positions: FloatArray) {
		val glStore = store as GlesDeformedPositionStore
		check(positions.size % 2 == 0) { "positions come in x, y pairs: ${positions.size} floats" }
		check(vertexOffset >= 0 && vertexOffset + positions.size / 2 <= glStore.vertexCapacity) {
			"${positions.size / 2} vertices at $vertexOffset overrun a store of ${glStore.vertexCapacity}"
		}

		if (positions.isEmpty()) {
			return
		}

		GLES30.glBindBuffer(GLES30.GL_COPY_WRITE_BUFFER, glStore.buffer)
		GLES30.glBufferSubData(GLES30.GL_COPY_WRITE_BUFFER, vertexOffset * 2 * Float.SIZE_BYTES, positions.size * Float.SIZE_BYTES, scratchFloats(positions))
		GLES30.glBindBuffer(GLES30.GL_COPY_WRITE_BUFFER, 0)
		syncPositionTexture(glStore, vertexOffset, positions.size / 2)
	}

	override fun destroyDeformedPositionStore(store: DeformedPositionStore) {
		val glStore = store as GlesDeformedPositionStore
		deleteTextures(glStore.texture)
		deleteBuffers(glStore.buffer)
	}

	private fun bindInstancedIndices(vertexArray: Int, indices: IntArray, componentsPerInstance: Int, entriesPerInstance: Int = 1): Int {
		GLES30.glBindVertexArray(vertexArray)
		val buffer = uploadIntArrayBuffer(indices)
		GLES30.glEnableVertexAttribArray(0)
		GLES30.glVertexAttribIPointer(0, componentsPerInstance, GLES30.GL_INT, componentsPerInstance * Int.SIZE_BYTES * entriesPerInstance, 0)
		GLES30.glVertexAttribDivisor(0, 1)

		return buffer
	}

	override fun createOverlayMeshBuffers(spec: OverlayMeshSpec): OverlayMeshBuffers {
		val edgeCount = spec.edgeEndpoints.size / 2
		val faceCount = spec.faceCorners.size / 3
		val vertexCount = spec.vertexFlags.size
		check(spec.edgeFlags.size == edgeCount) { "one edge flag per edge: ${spec.edgeFlags.size} flags for $edgeCount edges" }
		check(spec.faceFlags.size == faceCount) { "one face flag per triangle: ${spec.faceFlags.size} flags for $faceCount triangles" }
		check(spec.faceDotCorners == null || spec.faceDotCorners.size == spec.faceCorners.size) { "one face-dot triangle per face triangle" }
		check(spec.vertexDotCount in 0..vertexCount) { "${spec.vertexDotCount} vertex dots for $vertexCount vertices" }
		check(spec.trianglesPerFaceDot == 1 || (spec.trianglesPerFaceDot > 1 && spec.faceDotCorners != null && faceCount % spec.trianglesPerFaceDot == 0)) {
			"${spec.trianglesPerFaceDot} triangles per face dot over $faceCount triangles"
		}
		var edgeVao = 0
		var edgeVbo = 0
		var edgeFlagVbo = 0

		if (edgeCount > 0) {
			edgeVao = gen { GLES30.glGenVertexArrays(1, it, 0) }
			edgeVbo = bindInstancedIndices(edgeVao, spec.edgeEndpoints, 2)
			edgeFlagVbo = uploadFlagBuffer(spec.edgeFlags)
			bindFlagAttribute()
		}

		var faceVao = 0
		var faceVbo = 0
		var faceFlagVbo = 0

		if (faceCount > 0) {
			faceVao = gen { GLES30.glGenVertexArrays(1, it, 0) }
			faceVbo = bindInstancedIndices(faceVao, spec.faceCorners, 3)
			faceFlagVbo = uploadFlagBuffer(spec.faceFlags)
			bindFlagAttribute()
		}

		var faceDotVao = 0
		var faceDotVbo = 0
		val faceDotCorners = spec.faceDotCorners

		if (faceCount > 0 && faceDotCorners != null) {
			faceDotVao = gen { GLES30.glGenVertexArrays(1, it, 0) }
			faceDotVbo = bindInstancedIndices(faceDotVao, faceDotCorners, 3, spec.trianglesPerFaceDot)
			GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, faceFlagVbo)
			bindFlagAttribute(spec.trianglesPerFaceDot)
		}

		var vertexVao = 0
		var vertexFlagVbo = 0

		if (vertexCount > 0) {
			vertexVao = gen { GLES30.glGenVertexArrays(1, it, 0) }
			GLES30.glBindVertexArray(vertexVao)
			vertexFlagVbo = uploadFlagBuffer(spec.vertexFlags)
			bindFlagAttribute()
		}

		GLES30.glBindVertexArray(0)

		return GlesOverlayMeshBuffers(
			edgeVao, edgeVbo, edgeFlagVbo, edgeCount,
			faceVao, faceVbo, faceFlagVbo, faceCount,
			vertexVao, vertexFlagVbo, vertexCount,
			faceDotVao, faceDotVbo, spec.vertexDotCount, faceCount / spec.trianglesPerFaceDot,
		)
	}

	override fun updateOverlayMeshFlags(buffers: OverlayMeshBuffers, vertexFlags: ByteArray, edgeFlags: ByteArray, faceFlags: ByteArray) {
		val glBuffers = buffers as GlesOverlayMeshBuffers
		check(vertexFlags.size == glBuffers.vertexCount) { "vertex flags must keep their size: ${vertexFlags.size} for ${glBuffers.vertexCount} vertices" }
		check(edgeFlags.size == glBuffers.edgeCount) { "edge flags must keep their size: ${edgeFlags.size} for ${glBuffers.edgeCount} edges" }
		check(faceFlags.size == glBuffers.faceCount) { "face flags must keep their size: ${faceFlags.size} for ${glBuffers.faceCount} triangles" }

		if (glBuffers.vertexFlagVbo != 0) subDataFlagBuffer(glBuffers.vertexFlagVbo, vertexFlags)
		if (glBuffers.edgeFlagVbo != 0) subDataFlagBuffer(glBuffers.edgeFlagVbo, edgeFlags)
		if (glBuffers.faceFlagVbo != 0) subDataFlagBuffer(glBuffers.faceFlagVbo, faceFlags)
	}

	override fun destroyOverlayMeshBuffers(buffers: OverlayMeshBuffers) {
		val b = buffers as GlesOverlayMeshBuffers

		for (vao in intArrayOf(b.edgeVao, b.faceVao, b.faceDotVao, b.vertexVao)) {
			if (vao != 0) GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
		}

		deleteBuffers(b.edgeVbo, b.edgeFlagVbo, b.faceVbo, b.faceFlagVbo, b.faceDotVbo, b.vertexFlagVbo)
	}

	override fun destroyRenderTarget(target: RenderTarget) {
		val glTarget = target as GlesRenderTarget
		GLES30.glDeleteFramebuffers(1, intArrayOf(glTarget.framebuffer), 0)

		if (glTarget.colorTexture != 0) deleteTextures(glTarget.colorTexture)
		if (glTarget.colorRenderbuffer != 0) GLES30.glDeleteRenderbuffers(1, intArrayOf(glTarget.colorRenderbuffer), 0)
	}

	override fun beginFrame(): FrameEncoder = GlesFrameEncoder(ensureEmptyVao(), this)

	override fun resolve(source: RenderTarget, destination: RenderTarget, region: ScissorRect?) {
		val s = source as GlesRenderTarget
		val d = destination as GlesRenderTarget
		resolveUsed(s, s.width, s.height, d, d.width, d.height, region)
	}

	override fun resolveUsed(
		source: RenderTarget,
		sourceUsedWidth: Int,
		sourceUsedHeight: Int,
		destination: RenderTarget,
		destinationUsedWidth: Int,
		destinationUsedHeight: Int,
		region: ScissorRect?,
	) {
		val glSource = source as GlesRenderTarget
		val glDestination = destination as GlesRenderTarget
		GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, glSource.framebuffer)
		GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, glDestination.framebuffer)

		if (region == null) {
			GLES30.glBlitFramebuffer(
				0, 0, sourceUsedWidth, sourceUsedHeight,
				0, 0, destinationUsedWidth, destinationUsedHeight,
				GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_LINEAR,
			)
		} else {
			val bottomUpY = sourceUsedHeight - region.y - region.height
			GLES30.glBlitFramebuffer(
				region.x, bottomUpY, region.x + region.width, bottomUpY + region.height,
				region.x, bottomUpY, region.x + region.width, bottomUpY + region.height,
				GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_NEAREST,
			)
		}

		GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, glDestination.framebuffer)
	}

	private class Pbo(val id: Int, var capacity: Int)

	private class GlesReadbackTicket(
		val pbo: Pbo,
		val fence: Long,
		val width: Int,
		val height: Int,
		var spent: Boolean = false,
	) : ReadbackTicket

	private val freePbos = ArrayDeque<Pbo>()

	override fun beginReadback(target: RenderTarget): ReadbackTicket {
		val glTarget = target as GlesRenderTarget

		return beginReadback(glTarget, glTarget.width, glTarget.height)
	}

	override fun beginReadback(target: RenderTarget, usedWidth: Int, usedHeight: Int): ReadbackTicket {
		val glTarget = target as GlesRenderTarget
		GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, glTarget.framebuffer)
		val pbo = acquirePbo(usedWidth * usedHeight * 4)
		GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, pbo.id)
		GLES30.glPixelStorei(GLES30.GL_PACK_ALIGNMENT, 4)
		GLES30.glReadPixels(0, 0, usedWidth, usedHeight, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, 0)
		GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0)
		val fence = GLES30.glFenceSync(GLES30.GL_SYNC_GPU_COMMANDS_COMPLETE, 0)
		GLES30.glFlush()

		return GlesReadbackTicket(pbo, fence, usedWidth, usedHeight)
	}

	override fun pollReadback(ticket: ReadbackTicket): RasterImage? {
		val t = ticket as GlesReadbackTicket
		check(!t.spent) { "pollReadback on a spent ticket" }
		val status = GLES30.glClientWaitSync(t.fence, 0, 0L)

		if (status != GLES30.GL_ALREADY_SIGNALED && status != GLES30.GL_CONDITION_SATISFIED) {
			return null
		}

		t.spent = true
		val rowBytes = t.width * 4
		val topDown = ByteArray(rowBytes * t.height)
		GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, t.pbo.id)
		val mapped = GLES30.glMapBufferRange(GLES30.GL_PIXEL_PACK_BUFFER, 0, rowBytes * t.height, GLES30.GL_MAP_READ_BIT) as ByteBuffer?

		if (mapped != null) {
			for (row in 0 until t.height) {
				mapped.position((t.height - 1 - row) * rowBytes)
				mapped.get(topDown, row * rowBytes, rowBytes)
			}

			GLES30.glUnmapBuffer(GLES30.GL_PIXEL_PACK_BUFFER)
		}

		GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0)
		GLES30.glDeleteSync(t.fence)
		freePbos.addLast(t.pbo)

		return RasterImage(t.width, t.height, topDown)
	}

	override fun cancelReadback(ticket: ReadbackTicket) {
		val t = ticket as GlesReadbackTicket

		if (t.spent) {
			return
		}

		t.spent = true
		GLES30.glDeleteSync(t.fence)
		freePbos.addLast(t.pbo)
	}

	private fun acquirePbo(capacity: Int): Pbo {
		val pbo = freePbos.removeFirstOrNull() ?: Pbo(gen { GLES30.glGenBuffers(1, it, 0) }, 0)

		if (pbo.capacity < capacity) {
			GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, pbo.id)
			GLES30.glBufferData(GLES30.GL_PIXEL_PACK_BUFFER, capacity, null, GLES30.GL_STREAM_READ)
			GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0)
			pbo.capacity = capacity
		}

		return pbo
	}

	override fun readPixels(target: RenderTarget): RasterImage {
		val glTarget = target as GlesRenderTarget

		return readPixels(glTarget, glTarget.width, glTarget.height)
	}

	override fun readPixels(target: RenderTarget, usedWidth: Int, usedHeight: Int): RasterImage {
		val glTarget = target as GlesRenderTarget
		GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, glTarget.framebuffer)
		val pixels = ByteBuffer.allocateDirect(usedWidth * usedHeight * 4).order(ByteOrder.nativeOrder())
		GLES30.glPixelStorei(GLES30.GL_PACK_ALIGNMENT, 4)
		GLES30.glReadPixels(0, 0, usedWidth, usedHeight, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels)
		val bottomUp = ByteArray(usedWidth * usedHeight * 4)
		pixels.get(bottomUp)

		return RasterImage(usedWidth, usedHeight, flipRowsVertically(bottomUp, usedWidth, usedHeight))
	}

	override fun maxRenderTargetSize(): Int {
		val viewportDimensions = IntArray(2)
		GLES30.glGetIntegerv(GLES30.GL_MAX_VIEWPORT_DIMS, viewportDimensions, 0)
		val renderbufferSize = IntArray(1).also { GLES30.glGetIntegerv(GLES30.GL_MAX_RENDERBUFFER_SIZE, it, 0) }[0]

		return minOf(maxTextureSize(), renderbufferSize, viewportDimensions[0], viewportDimensions[1])
	}

	override fun maxTextureSize(): Int = IntArray(1).also { GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, it, 0) }[0]

	override fun describeBackend(): String {
		val renderer = GLES30.glGetString(GLES30.GL_RENDERER)
		val version = GLES30.glGetString(GLES30.GL_VERSION)
		val vendor = GLES30.glGetString(GLES30.GL_VENDOR)
		val glsl = GLES30.glGetString(GLES30.GL_SHADING_LANGUAGE_VERSION)

		return "renderer=$renderer | version=$version | vendor=$vendor | glsl=$glsl | maxTexture=${maxTextureSize()}"
	}

	/**
	 * ينسخ الرؤوس [first]..[first]+[count] من بفر المخزن لخامته (الصفوف الي تغطيها).
	 * ربط أندرويد لـ glTexSubImage2D ما يقبل إزاحة بفر (PIXEL_UNPACK)، فنقرا الصفوف بـ glMapBufferRange
	 * (هذا ينتظر انتهاء الـ transform feedback تلقائياً) ونرفعها كبيانات عادية.
	 */
	internal fun syncPositionTexture(store: GlesDeformedPositionStore, first: Int, count: Int) {
		if (count <= 0) {
			return
		}

		val firstRow = first / ES_POSITION_STORE_WIDTH
		val lastRow = minOf(store.rows - 1, (first + count - 1) / ES_POSITION_STORE_WIDTH)
		val rowBytes = ES_POSITION_STORE_WIDTH * 2 * Float.SIZE_BYTES
		val bytes = (lastRow - firstRow + 1) * rowBytes

		if (rowScratch.capacity() < bytes) {
			rowScratch = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())
		}

		rowScratch.clear()
		GLES30.glBindBuffer(GLES30.GL_COPY_READ_BUFFER, store.buffer)
		val mapped = GLES30.glMapBufferRange(GLES30.GL_COPY_READ_BUFFER, firstRow * rowBytes, bytes, GLES30.GL_MAP_READ_BIT) as ByteBuffer?

		if (mapped != null) {
			mapped.order(ByteOrder.nativeOrder())
			mapped.limit(bytes)
			rowScratch.put(mapped)
			GLES30.glUnmapBuffer(GLES30.GL_COPY_READ_BUFFER)
		}

		GLES30.glBindBuffer(GLES30.GL_COPY_READ_BUFFER, 0)
		rowScratch.flip()
		GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 4)
		GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, store.texture)
		GLES30.glTexSubImage2D(
			GLES30.GL_TEXTURE_2D, 0, 0, firstRow, ES_POSITION_STORE_WIDTH, lastRow - firstRow + 1,
			GLES30.GL_RG, GLES30.GL_FLOAT, rowScratch,
		)
	}

	private var rowScratch: ByteBuffer = ByteBuffer.allocateDirect(0)

	private fun sourcesFor(purpose: PipelinePurpose): Pair<String, String> {
		val (v, f) =
			when (purpose) {
				PipelinePurpose.PuppetDeformDraw -> puppetVertexShader(DIALECT) to puppetFragmentShader(DIALECT)
				PipelinePurpose.PuppetGlueDraw -> glueVertexShader(DIALECT) to puppetFragmentShader(DIALECT)
				PipelinePurpose.AtlasPageDraw -> atlasPageVertexShader(DIALECT) to puppetFragmentShader(DIALECT)
				PipelinePurpose.GridBackdrop -> gridVertexShader(DIALECT) to gridFragmentShader(DIALECT)
				PipelinePurpose.WorldAxisLine -> axisVertexShader(DIALECT) to axisFragmentShader(DIALECT)
				PipelinePurpose.Composite -> compositeVertexShader(DIALECT) to compositeFragmentShader(DIALECT)
				PipelinePurpose.OverlayFaceFill -> overlayFaceFillVertexShader(DIALECT) to overlayFragmentShader(DIALECT, OverlayShape.Fill)
				PipelinePurpose.OverlayEdge -> overlayEdgeVertexShader(DIALECT) to overlayFragmentShader(DIALECT, OverlayShape.Band)
				PipelinePurpose.OverlayVertexDot -> overlayDotVertexShader(DIALECT, fromFaceCentroid = false) to overlayFragmentShader(DIALECT, OverlayShape.Round)
				PipelinePurpose.OverlayFaceDot -> overlayDotVertexShader(DIALECT, fromFaceCentroid = true) to overlayFragmentShader(DIALECT, OverlayShape.Round)
			}

		return es(v) to es(f)
	}

	private fun setTextureParameters(filter: TextureFilter, wrap: TextureWrap) {
		val glFilter = if (filter == TextureFilter.Nearest) GLES30.GL_NEAREST else GLES30.GL_LINEAR
		GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, glFilter)
		GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, glFilter)
		// ClampToTransparentBorder: الحافة الشفافة يحسبها شيدر الفن (atlasTransparentBorder)، فهنا CLAMP_TO_EDGE.
		GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
		GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
	}

	private fun internalFormatOf(format: TextureFormat): Int = if (format == TextureFormat.Rgba8) GLES30.GL_RGBA8 else GLES30.GL_RG32F

	private fun pixelFormatOf(format: TextureFormat): Int = if (format == TextureFormat.Rgba8) GLES30.GL_RGBA else GLES30.GL_RG

	private fun pixelTypeOf(format: TextureFormat): Int = if (format == TextureFormat.Rgba8) GLES30.GL_UNSIGNED_BYTE else GLES30.GL_FLOAT

	private fun uploadIntArrayBuffer(values: IntArray): Int {
		val vbo = gen { GLES30.glGenBuffers(1, it, 0) }
		GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
		GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, values.size * Int.SIZE_BYTES, directInts(values), GLES30.GL_STATIC_DRAW)

		return vbo
	}

	private fun uploadFlagBuffer(flags: ByteArray): Int {
		val vbo = gen { GLES30.glGenBuffers(1, it, 0) }
		GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
		GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, flags.size, directBytes(flags), GLES30.GL_DYNAMIC_DRAW)

		return vbo
	}

	private fun subDataFlagBuffer(vbo: Int, flags: ByteArray) {
		if (flags.isEmpty()) return
		GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
		GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, flags.size, directBytes(flags))
	}

	private fun bindFlagAttribute(flagsPerInstance: Int = 1) {
		GLES30.glEnableVertexAttribArray(1)
		GLES30.glVertexAttribIPointer(1, 1, GLES30.GL_UNSIGNED_BYTE, flagsPerInstance, 0)
		GLES30.glVertexAttribDivisor(1, 1)
	}

	private fun uploadArrayBuffer(values: FloatArray, usage: Int): Int {
		val vbo = gen { GLES30.glGenBuffers(1, it, 0) }
		GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
		GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, values.size * Float.SIZE_BYTES, scratchFloats(values), usage)

		return vbo
	}

	private var uploadScratch: FloatBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder()).asFloatBuffer()

	/** بفر مباشر مُعاد الاستخدام بالقيم [values]، جاهز للرفع. */
	private fun scratchFloats(values: FloatArray): FloatBuffer {
		if (uploadScratch.capacity() < values.size) {
			uploadScratch = ByteBuffer.allocateDirect(values.size * Float.SIZE_BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer()
		}

		uploadScratch.clear()
		uploadScratch.put(values).flip()

		return uploadScratch
	}

	private fun subDataArrayBuffer(vbo: Int, values: FloatArray) {
		if (values.isEmpty()) return
		GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
		GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, values.size * Float.SIZE_BYTES, scratchFloats(values))
	}

	private fun deleteTextures(vararg names: Int) {
		val live = names.filter { it != 0 }.toIntArray()
		if (live.isNotEmpty()) GLES30.glDeleteTextures(live.size, live, 0)
	}

	private fun deleteBuffers(vararg names: Int) {
		val live = names.filter { it != 0 }.toIntArray()
		if (live.isNotEmpty()) GLES30.glDeleteBuffers(live.size, live, 0)
	}
}

/** هذا الجهاز GLES 3.0؛ الشيدرات المشتركة تطلع بهاللهجة وبعدها تتحول لمخزن المواقع الثنائي. */
private val DIALECT = GlslDialect.Es300

private fun es(source: String): String = esPositionStoreSource(source)

internal fun directBytes(values: ByteArray): ByteBuffer =
	ByteBuffer.allocateDirect(values.size).order(ByteOrder.nativeOrder()).apply {
		put(values)
		flip()
	}

internal fun directInts(values: IntArray): IntBuffer =
	ByteBuffer.allocateDirect(values.size * Int.SIZE_BYTES).order(ByteOrder.nativeOrder()).asIntBuffer().apply {
		put(values)
		flip()
	}

private fun interleaveGlueAttributes(attributes: GlueVertexAttributes): ByteBuffer {
	val vertexCount = attributes.partnerIndex.size
	val buffer = ByteBuffer.allocateDirect(vertexCount * 3 * Int.SIZE_BYTES).order(ByteOrder.nativeOrder())

	for (vertexIndex in 0 until vertexCount) {
		buffer.putInt(attributes.partnerIndex[vertexIndex])
		buffer.putInt(attributes.glueIndex[vertexIndex])
		buffer.putFloat(attributes.weldWeight[vertexIndex])
	}

	buffer.flip()

	return buffer
}

internal fun linkGlesProgram(vertexSource: String, fragmentSource: String, label: String): Int {
	val program = attachGlesShaders(vertexSource, fragmentSource)
	GLES30.glLinkProgram(program)
	val status = IntArray(1)
	GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, status, 0)
	check(status[0] != GLES30.GL_FALSE) { "$label program link failed: ${GLES30.glGetProgramInfoLog(program)}" }

	return program
}

internal fun attachGlesShaders(vertexSource: String, fragmentSource: String): Int {
	val vertexShader = compileGlesShader(GLES30.GL_VERTEX_SHADER, vertexSource)
	val fragmentShader = compileGlesShader(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
	val program = GLES30.glCreateProgram()
	GLES30.glAttachShader(program, vertexShader)
	GLES30.glAttachShader(program, fragmentShader)

	return program
}

internal fun compileGlesShader(stage: Int, source: String): Int {
	val shader = GLES30.glCreateShader(stage)
	GLES30.glShaderSource(shader, source)
	GLES30.glCompileShader(shader)
	val status = IntArray(1)
	GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
	check(status[0] != GLES30.GL_FALSE) { "GLES shader compile failed: ${GLES30.glGetShaderInfoLog(shader)}" }

	return shader
}
