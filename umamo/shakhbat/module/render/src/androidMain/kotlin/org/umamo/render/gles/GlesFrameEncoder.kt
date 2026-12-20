package org.umamo.render.gles

import android.opengl.GLES30
import org.umamo.render.device.AxisLineUniforms
import org.umamo.render.device.CompositeUniforms
import org.umamo.render.device.DeformCapturePassEncoder
import org.umamo.render.device.DeformCapturePipeline
import org.umamo.render.device.DeformUniforms
import org.umamo.render.device.DeformedPositionStore
import org.umamo.render.device.DrawTextures
import org.umamo.render.device.FragmentUniforms
import org.umamo.render.device.FrameEncoder
import org.umamo.render.device.GpuMesh
import org.umamo.render.device.GpuTexture
import org.umamo.render.device.GridUniforms
import org.umamo.render.device.LoadAction
import org.umamo.render.device.OverlayDrawUniforms
import org.umamo.render.device.OverlayMeshBuffers
import org.umamo.render.device.PipelineBlend
import org.umamo.render.device.RenderPassEncoder
import org.umamo.render.device.RenderPassSpec
import org.umamo.render.device.RenderPipeline
import org.umamo.render.device.TextureFilter
import org.umamo.render.device.TextureWrap
import org.umamo.render.device.WorldToNdc
import org.umamo.render.glsl.MAX_BLEND_CORNERS
import org.umamo.render.glsl.MAX_CORNERS
import org.umamo.render.glsl.UNIT_ATLAS
import org.umamo.render.glsl.UNIT_CP
import org.umamo.render.glsl.UNIT_DELTA
import org.umamo.render.glsl.UNIT_DEST
import org.umamo.render.glsl.UNIT_DRAW_ORDER
import org.umamo.render.glsl.UNIT_LAYER
import org.umamo.render.glsl.UNIT_MASK
import org.umamo.render.glsl.UNIT_POSITION

// شخبط — نقل حرفي لـ GlFrameEncoder.kt (سطح المكتب) إلى GLES 3.0.  الفرق: مخزن المواقع خامة 2D، فالربط
// GL_TEXTURE_2D بدل GL_TEXTURE_BUFFER، وجلسة الالتقاط تنسخ ما كتبته للخامة لما تنتهي.

internal class GlesFrameEncoder(private val emptyVao: Int, private val device: GlesRenderDevice) : FrameEncoder {
	override fun beginRenderPass(spec: RenderPassSpec): RenderPassEncoder {
		val target = spec.colorTarget as GlesRenderTarget
		GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, target.framebuffer)
		GLES30.glViewport(0, 0, spec.viewportWidth, spec.viewportHeight)
		val scissor = spec.scissor

		if (scissor != null) {
			GLES30.glEnable(GLES30.GL_SCISSOR_TEST)
			GLES30.glScissor(scissor.x, spec.viewportHeight - scissor.y - scissor.height, scissor.width, scissor.height)
		} else {
			GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
		}

		val order = spec.drawOrderTarget as GlesRenderTarget?

		if (order !== target.attachedDrawOrder) {
			if (order == null) {
				listDrawBuffers(target, both = false)
			}

			GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT1, GLES30.GL_TEXTURE_2D, order?.colorTexture ?: 0, 0)
			target.attachedDrawOrder = order
		}

		if (spec.loadAction == LoadAction.Clear) {
			listDrawBuffers(target, both = false)
			GLES30.glClearColor(spec.clearRed, spec.clearGreen, spec.clearBlue, spec.clearAlpha)
			GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
		}

		if (order != null && spec.clearDrawOrder) {
			listDrawBuffers(target, both = true)
			GLES30.glClearBufferfv(GLES30.GL_COLOR, 1, ZERO_ORDER, 0)
		}

		return GlesRenderPassEncoder(emptyVao, target, hasDrawOrder = order != null)
	}

	override fun beginDeformCapturePass(pipeline: DeformCapturePipeline, store: DeformedPositionStore): DeformCapturePassEncoder {
		val glPipeline = pipeline as GlesDeformCapturePipeline
		GLES30.glUseProgram(glPipeline.program)
		GLES30.glUniform1i(glPipeline.locations.deltaTex, UNIT_DELTA)
		GLES30.glUniform1i(glPipeline.locations.cpTex, UNIT_CP)
		GLES30.glEnable(GLES30.GL_RASTERIZER_DISCARD)

		return GlesDeformCapturePassEncoder(glPipeline, store as GlesDeformedPositionStore, device)
	}

	override fun barrier(store: DeformedPositionStore) {
		// نفس قرار سطح المكتب: مزامنة كاملة، وتنادى بس بإطارات تغير الوضعية.
		GLES30.glFinish()
	}

	override fun endFrame() {
	}
}

internal class GlesRenderPassEncoder(private val emptyVao: Int, private val target: GlesRenderTarget, private val hasDrawOrder: Boolean = false) : RenderPassEncoder {
	private var pipeline: GlesRenderPipeline? = null
	private val current: GlesRenderPipeline get() = pipeline ?: error("setPipeline before drawing")
	private var cameraApplied = false
	private var glueStateApplied = false
	private var overlayStoreBound: GlesDeformedPositionStore? = null
	private val cornerCellScratch = IntArray(MAX_CORNERS)
	private val cornerWeightScratch = FloatArray(MAX_CORNERS)

	override fun setPipeline(pipeline: RenderPipeline) {
		val glPipeline = pipeline as GlesRenderPipeline

		if (glPipeline === this.pipeline) {
			return
		}

		this.pipeline = glPipeline
		cameraApplied = false
		glueStateApplied = false
		overlayStoreBound = null
		GLES30.glUseProgram(glPipeline.program)
		applyBlend(glPipeline.blend)
		applyCull(glPipeline.cullBackFaces)
		listDrawBuffers(target, both = hasDrawOrder && glPipeline.writesDrawOrder)
		val l = glPipeline.locations
		GLES30.glUniform1i(l.atlas, UNIT_ATLAS)
		GLES30.glUniform1i(l.maskTexture, UNIT_MASK)
		GLES30.glUniform1i(l.deltaTex, UNIT_DELTA)
		GLES30.glUniform1i(l.cpTex, UNIT_CP)
		GLES30.glUniform1i(l.positionBuffer, UNIT_POSITION)
		GLES30.glUniform1i(l.layerTexture, UNIT_LAYER)
		GLES30.glUniform1i(l.destTexture, UNIT_DEST)
		GLES30.glUniform1i(l.orderTexture, UNIT_DRAW_ORDER)
	}

	override fun setCamera(worldToNdc: WorldToNdc, screenTexWidth: Int, screenTexHeight: Int) {
		if (cameraApplied) {
			return
		}

		cameraApplied = true
		val l = current.locations
		GLES30.glUniform4f(l.worldToNdc, worldToNdc.scaleX, worldToNdc.scaleY, worldToNdc.offsetX, worldToNdc.offsetY)
		GLES30.glUniform2f(l.screenTexSize, screenTexWidth.toFloat(), screenTexHeight.toFloat())
	}

	override fun drawPuppetMesh(mesh: GpuMesh, deform: DeformUniforms, fragment: FragmentUniforms, textures: DrawTextures) {
		marshalDeformUniforms(current.locations, deform, textures, cornerCellScratch, cornerWeightScratch)
		setFragmentUniforms(current, fragment, textures)
		val glMesh = mesh as GlesMesh
		GLES30.glBindVertexArray(glMesh.vao)
		GLES30.glDrawElements(GLES30.GL_TRIANGLES, glMesh.indexCount, GLES30.GL_UNSIGNED_INT, 0)
	}

	override fun drawGlueMesh(
		mesh: GpuMesh,
		store: DeformedPositionStore,
		baseVertexOffset: Int,
		glueIntensities: FloatArray,
		fragment: FragmentUniforms,
		textures: DrawTextures,
	) {
		val l = current.locations

		if (!glueStateApplied) {
			glueStateApplied = true
			if (glueIntensities.isNotEmpty()) GLES30.glUniform1fv(l.glueIntensity, glueIntensities.size, glueIntensities, 0)
			GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + UNIT_POSITION)
			GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, (store as GlesDeformedPositionStore).texture)
		}

		GLES30.glUniform1i(l.baseOffset, baseVertexOffset)
		setFragmentUniforms(current, fragment, textures)
		val glMesh = mesh as GlesMesh
		GLES30.glBindVertexArray(glMesh.vao)
		GLES30.glDrawElements(GLES30.GL_TRIANGLES, glMesh.indexCount, GLES30.GL_UNSIGNED_INT, 0)
	}

	override fun drawImageQuad(texture: GpuTexture?, quadToWorld: FloatArray, fragment: FragmentUniforms) {
		val l = current.locations
		GLES30.glUniform3f(l.quadRow0, quadToWorld[0], quadToWorld[1], quadToWorld[2])
		GLES30.glUniform3f(l.quadRow1, quadToWorld[3], quadToWorld[4], quadToWorld[5])
		setFragmentUniforms(current, fragment, DrawTextures().also { it.atlas = texture })
		GLES30.glBindVertexArray(emptyVao)
		GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
	}

	override fun drawComposite(composite: CompositeUniforms, textures: DrawTextures) {
		val l = current.locations
		GLES30.glUniform1i(l.colorMode, composite.colorMode)
		GLES30.glUniform1i(l.alphaMode, composite.alphaMode)
		GLES30.glUniform1f(l.opacity, composite.opacity)
		GLES30.glUniform3f(l.multiplyColor, composite.multiplyRed, composite.multiplyGreen, composite.multiplyBlue)
		GLES30.glUniform3f(l.screenColor, composite.screenRed, composite.screenGreen, composite.screenBlue)
		GLES30.glUniform1i(l.useMask, if (composite.useMask) 1 else 0)
		GLES30.glUniform1i(l.invertMask, if (composite.invertMask) 1 else 0)
		textures.compositeLayer?.let { bindTexture2D(UNIT_LAYER, it) }
		textures.destinationSnapshot?.let { bindTexture2D(UNIT_DEST, it) }

		if (composite.useMask) {
			textures.maskCoverage?.let { bindTexture2D(UNIT_MASK, it) }
		}

		GLES30.glBindVertexArray(emptyVao)
		GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
	}

	override fun drawGrid(uniforms: GridUniforms) {
		val l = current.locations
		val a = uniforms.worldToNdc
		GLES30.glUniform4f(l.worldToNdc, a.scaleX, a.scaleY, a.offsetX, a.offsetY)
		GLES30.glUniform2f(l.viewportSize, uniforms.viewportWidth.toFloat(), uniforms.viewportHeight.toFloat())
		GLES30.glUniform2f(l.majorSpacing, uniforms.majorSpacingX, uniforms.majorSpacingY)
		GLES30.glUniform2f(l.gridOrigin, uniforms.originX, uniforms.originY)
		GLES30.glUniform1f(l.subdivisions, uniforms.subdivisions.toFloat())
		GLES30.glUniform1f(l.lineWidthPx, uniforms.lineWidthPx)
		val c = uniforms.colors
		GLES30.glUniform3f(l.backgroundColor, c.backgroundRed, c.backgroundGreen, c.backgroundBlue)
		GLES30.glUniform3f(l.majorColor, c.majorRed, c.majorGreen, c.majorBlue)
		GLES30.glUniform3f(l.minorColor, c.minorRed, c.minorGreen, c.minorBlue)
		val surface = uniforms.surface
		GLES30.glUniform1i(l.useSurface, if (surface != null) 1 else 0)

		if (surface != null) {
			GLES30.glUniform4f(l.surfaceBounds, surface.minX, surface.minY, surface.minX + surface.width, surface.minY + surface.height)
			GLES30.glUniform3f(l.surroundColor, c.surroundRed, c.surroundGreen, c.surroundBlue)
			GLES30.glUniform3f(l.frameColor, c.frameRed, c.frameGreen, c.frameBlue)
			GLES30.glUniform1f(l.frameWidthPx, uniforms.frameWidthPx)
		}

		GLES30.glBindVertexArray(emptyVao)
		GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
	}

	override fun drawAxisLine(uniforms: AxisLineUniforms) {
		val l = current.locations
		GLES30.glUniform1f(l.linePositionNdc, uniforms.linePositionNdc)
		GLES30.glUniform1f(l.lineVertical, if (uniforms.vertical) 1f else 0f)
		GLES30.glUniform3f(l.lineColor, uniforms.red, uniforms.green, uniforms.blue)
		GLES30.glBindVertexArray(emptyVao)
		GLES30.glDrawArrays(GLES30.GL_LINES, 0, 2)
	}

	override fun drawOverlayFaceFill(buffers: OverlayMeshBuffers, store: DeformedPositionStore, uniforms: OverlayDrawUniforms) {
		val b = buffers as GlesOverlayMeshBuffers
		drawOverlay(b.faceVao, b.faceCount, FACE_VERTICES, store, uniforms)
	}

	override fun drawOverlayEdges(buffers: OverlayMeshBuffers, store: DeformedPositionStore, uniforms: OverlayDrawUniforms, orderTexture: GpuTexture?) {
		val b = buffers as GlesOverlayMeshBuffers
		drawOverlay(b.edgeVao, b.edgeCount, QUAD_VERTICES, store, uniforms, orderTexture)
	}

	override fun drawOverlayVertexDots(buffers: OverlayMeshBuffers, store: DeformedPositionStore, uniforms: OverlayDrawUniforms) {
		val b = buffers as GlesOverlayMeshBuffers
		drawOverlay(b.vertexVao, b.vertexDotCount, QUAD_VERTICES, store, uniforms)
	}

	override fun drawOverlayFaceDots(buffers: OverlayMeshBuffers, store: DeformedPositionStore, uniforms: OverlayDrawUniforms) {
		val b = buffers as GlesOverlayMeshBuffers
		val own = b.faceDotVao != 0
		drawOverlay(if (own) b.faceDotVao else b.faceVao, if (own) b.faceDotCount else b.faceCount, QUAD_VERTICES, store, uniforms)
	}

	private fun drawOverlay(vao: Int, instanceCount: Int, verticesPerInstance: Int, store: DeformedPositionStore, uniforms: OverlayDrawUniforms, orderTexture: GpuTexture? = null) {
		if (vao == 0) {
			return
		}

		val glStore = store as GlesDeformedPositionStore

		if (overlayStoreBound !== glStore) {
			overlayStoreBound = glStore
			GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + UNIT_POSITION)
			GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, glStore.texture)
		}

		val l = current.locations
		GLES30.glUniform2f(l.viewportSize, uniforms.viewportWidth, uniforms.viewportHeight)
		GLES30.glUniform1i(l.baseOffset, uniforms.baseOffset)
		GLES30.glUniform1f(l.sizePx, uniforms.sizePx)
		GLES30.glUniform1i(l.fillIdle, if (uniforms.fillIdle) 1 else 0)
		GLES30.glUniform1i(l.activeDraw, if (uniforms.activeDraw) 1 else 0)
		GLES30.glUniform3i(l.activeIndices, uniforms.activeIndexA, uniforms.activeIndexB, uniforms.activeIndexC)
		GLES30.glUniform4fv(l.idleColor, 1, uniforms.idleColor, 0)
		GLES30.glUniform4fv(l.selectedColor, 1, uniforms.selectedColor, 0)
		GLES30.glUniform4fv(l.activeColor, 1, uniforms.activeColor, 0)
		GLES30.glUniform1f(l.backAlpha, uniforms.backAlpha)
		GLES30.glUniform1i(l.cullOrder, uniforms.cullOrder)

		if (orderTexture != null) {
			bindTexture2D(UNIT_DRAW_ORDER, orderTexture)
		}

		GLES30.glBindVertexArray(vao)

		if (uniforms.activeDraw) {
			GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, verticesPerInstance)
		} else if (instanceCount > 0) {
			GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLES, 0, verticesPerInstance, instanceCount)
		}
	}

	override fun end() {
		GLES30.glBindVertexArray(0)
		GLES30.glUseProgram(0)
		GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
	}

	private fun setFragmentUniforms(pipeline: GlesRenderPipeline, fragment: FragmentUniforms, textures: DrawTextures) {
		val l = pipeline.locations
		GLES30.glUniform1i(l.useTexture, if (fragment.useTexture) 1 else 0)
		val atlas = textures.atlas

		if (fragment.useTexture && atlas != null) {
			bindTexture2D(UNIT_ATLAS, atlas)
			val glAtlas = atlas as GlesTexture
			GLES30.glUniform1i(l.atlasLinear, if (glAtlas.filter == TextureFilter.Linear) 1 else 0)
			GLES30.glUniform1i(l.atlasTransparentBorder, if (glAtlas.wrap == TextureWrap.ClampToTransparentBorder) 1 else 0)
		} else {
			GLES30.glUniform4f(l.drawColor, fragment.colorRed, fragment.colorGreen, fragment.colorBlue, fragment.colorAlpha)
		}

		GLES30.glUniform1f(l.opacity, fragment.opacity)
		GLES30.glUniform3f(l.multiplyColor, fragment.multiplyRed, fragment.multiplyGreen, fragment.multiplyBlue)
		GLES30.glUniform3f(l.screenColor, fragment.screenRed, fragment.screenGreen, fragment.screenBlue)
		GLES30.glUniform1f(l.highlight, fragment.highlight)
		GLES30.glUniform3f(l.highlightColor, fragment.highlightRed, fragment.highlightGreen, fragment.highlightBlue)
		GLES30.glUniform1i(l.drawOrder, fragment.drawOrder)
		GLES30.glUniform1f(l.orderOpacity, fragment.orderOpacity)
		GLES30.glUniform3f(l.uvAffineRow0, fragment.uvAffine[0], fragment.uvAffine[1], fragment.uvAffine[2])
		GLES30.glUniform3f(l.uvAffineRow1, fragment.uvAffine[3], fragment.uvAffine[4], fragment.uvAffine[5])
		GLES30.glUniform1i(l.useMask, if (fragment.useMask) 1 else 0)
		GLES30.glUniform1i(l.invertMask, if (fragment.invertMask) 1 else 0)

		if (fragment.useMask) {
			textures.maskCoverage?.let { bindTexture2D(UNIT_MASK, it) }
		}
	}
}

/**
 * التقاط الوضعية المشوّهة (الممر 1) بالـ transform feedback للبفر، ولما تنتهي الجلسة ينسخ المدى المكتوب
 * لخامة المخزن حتى تقراه رسمات الـ glue.
 */
internal class GlesDeformCapturePassEncoder(
	private val pipeline: GlesDeformCapturePipeline,
	private val store: GlesDeformedPositionStore,
	private val device: GlesRenderDevice,
) : DeformCapturePassEncoder {
	private val cornerCellScratch = IntArray(MAX_CORNERS)
	private val cornerWeightScratch = FloatArray(MAX_CORNERS)
	private var feedbackCursor = -1
	private var writtenMin = Int.MAX_VALUE
	private var writtenMax = -1

	override fun captureDeformedPositions(
		mesh: GpuMesh,
		deform: DeformUniforms,
		textures: DrawTextures,
		destinationVertexOffset: Int,
		vertexCount: Int,
	) {
		marshalDeformUniforms(pipeline.locations, deform, textures, cornerCellScratch, cornerWeightScratch)
		GLES30.glBindVertexArray((mesh as GlesMesh).vao)

		if (feedbackCursor != destinationVertexOffset) {
			closeSession()
			GLES30.glBindBufferRange(
				GLES30.GL_TRANSFORM_FEEDBACK_BUFFER,
				0,
				store.buffer,
				destinationVertexOffset * 2 * Float.SIZE_BYTES,
				(store.vertexCapacity - destinationVertexOffset) * 2 * Float.SIZE_BYTES,
			)
			GLES30.glBeginTransformFeedback(GLES30.GL_POINTS)
			feedbackCursor = destinationVertexOffset
		}

		GLES30.glDrawArrays(GLES30.GL_POINTS, 0, vertexCount)
		writtenMin = minOf(writtenMin, destinationVertexOffset)
		writtenMax = maxOf(writtenMax, destinationVertexOffset + vertexCount)
		feedbackCursor += vertexCount
	}

	override fun end() {
		closeSession()
		GLES30.glDisable(GLES30.GL_RASTERIZER_DISCARD)
		GLES30.glBindBufferBase(GLES30.GL_TRANSFORM_FEEDBACK_BUFFER, 0, 0)

		if (writtenMax > writtenMin) {
			device.syncPositionTexture(store, writtenMin, writtenMax - writtenMin)
		}
	}

	private fun closeSession() {
		if (feedbackCursor >= 0) {
			GLES30.glEndTransformFeedback()
			feedbackCursor = -1
		}
	}
}

private fun marshalDeformUniforms(
	l: GlesUniformLocations,
	deform: DeformUniforms,
	textures: DrawTextures,
	cornerCellScratch: IntArray,
	cornerWeightScratch: FloatArray,
) {
	val cornerCount = minOf(MAX_CORNERS, deform.cornerCount)

	for (i in 0 until cornerCount) {
		cornerCellScratch[i] = deform.cornerCell[i]
		cornerWeightScratch[i] = deform.cornerWeight[i]
	}

	GLES30.glUniform1i(l.cornerCount, cornerCount)

	if (cornerCount > 0) {
		GLES30.glUniform1iv(l.cornerCell, cornerCount, cornerCellScratch, 0)
		GLES30.glUniform1fv(l.cornerWeight, cornerCount, cornerWeightScratch, 0)
	}

	val blendCount = minOf(MAX_BLEND_CORNERS, deform.blendCount)
	GLES30.glUniform1i(l.blendCount, blendCount)

	if (blendCount > 0) {
		GLES30.glUniform1iv(l.blendCell, minOf(MAX_BLEND_CORNERS, deform.blendCell.size), deform.blendCell, 0)
		GLES30.glUniform1fv(l.blendWeight, minOf(MAX_BLEND_CORNERS, deform.blendWeight.size), deform.blendWeight, 0)
	}

	GLES30.glUniform1i(l.parentType, deform.parentType)

	if (deform.parentType == 1) {
		GLES30.glUniform1fv(l.rot, deform.rotation.size, deform.rotation, 0)
	} else if (deform.parentType == 2) {
		GLES30.glUniform1i(l.warpCols, deform.warpColumns)
		GLES30.glUniform1i(l.warpRows, deform.warpRows)
		GLES30.glUniform1i(l.warpBilinear, if (deform.warpBilinear) 1 else 0)
		textures.warpControlPoints?.let { bindTexture2D(UNIT_CP, it) }
	}

	textures.deltaTexture?.let { bindTexture2D(UNIT_DELTA, it) }
}

private fun listDrawBuffers(target: GlesRenderTarget, both: Boolean) {
	if (both == target.listsBothDrawBuffers) {
		return
	}

	target.listsBothDrawBuffers = both

	if (both) {
		GLES30.glDrawBuffers(2, BOTH_DRAW_BUFFERS, 0)
	} else {
		GLES30.glDrawBuffers(1, ONLY_COLOR, 0)
	}
}

private val BOTH_DRAW_BUFFERS = intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_COLOR_ATTACHMENT1)
private val ONLY_COLOR = intArrayOf(GLES30.GL_COLOR_ATTACHMENT0)
private val ZERO_ORDER = floatArrayOf(0f, 0f, 0f, 0f)

private fun bindTexture2D(unit: Int, texture: GpuTexture) {
	GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
	GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, (texture as GlesTexture).handle)
}

private fun applyCull(cullBackFaces: Boolean) {
	if (cullBackFaces) {
		GLES30.glEnable(GLES30.GL_CULL_FACE)
		GLES30.glFrontFace(GLES30.GL_CW)
		GLES30.glCullFace(GLES30.GL_BACK)
	} else {
		GLES30.glDisable(GLES30.GL_CULL_FACE)
	}
}

private fun applyBlend(blend: PipelineBlend) {
	when (blend) {
		PipelineBlend.Opaque -> GLES30.glDisable(GLES30.GL_BLEND)
		PipelineBlend.Normal -> {
			GLES30.glEnable(GLES30.GL_BLEND)
			GLES30.glBlendFuncSeparate(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
		}
		PipelineBlend.Additive -> {
			GLES30.glEnable(GLES30.GL_BLEND)
			GLES30.glBlendFuncSeparate(GLES30.GL_ONE, GLES30.GL_ONE, GLES30.GL_ZERO, GLES30.GL_ONE)
		}
		PipelineBlend.Multiply -> {
			GLES30.glEnable(GLES30.GL_BLEND)
			GLES30.glBlendFuncSeparate(GLES30.GL_DST_COLOR, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ZERO, GLES30.GL_ONE)
		}
	}
}

private const val FACE_VERTICES = 3
private const val QUAD_VERTICES = 6
