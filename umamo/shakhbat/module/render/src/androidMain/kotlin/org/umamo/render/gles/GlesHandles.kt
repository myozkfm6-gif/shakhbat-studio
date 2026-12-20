package org.umamo.render.gles

import android.opengl.GLES30
import org.umamo.render.device.DeformCapturePipeline
import org.umamo.render.device.DeformedPositionStore
import org.umamo.render.device.GpuMesh
import org.umamo.render.device.GpuTexture
import org.umamo.render.device.OverlayMeshBuffers
import org.umamo.render.device.PipelineBlend
import org.umamo.render.device.RenderPipeline
import org.umamo.render.device.RenderTarget
import org.umamo.render.device.TextureFilter
import org.umamo.render.device.TextureWrap

// شخبط — مقابض جهاز GLES 3.0، نقل حرفي لـ GlHandles.kt بسطح المكتب.  الفرق الوحيد: مخزن المواقع خامة 2D
// (RG32F) مع بفر وسيط، لأن texture buffer مو موجود بـ GLES 3.0.

internal class GlesTexture(val handle: Int, val filter: TextureFilter, val wrap: TextureWrap) : GpuTexture

internal class GlesMesh(
	val vao: Int,
	val positionVbo: Int,
	val uvVbo: Int,
	val glueVbo: Int,
	val indexEbo: Int,
	val vertexCount: Int,
	val indexCount: Int,
) : GpuMesh

internal class GlesRenderTarget(
	val framebuffer: Int,
	val colorTexture: Int,
	val colorRenderbuffer: Int,
	val width: Int,
	val height: Int,
) : RenderTarget {
	override val sampledTexture: GpuTexture? = if (colorTexture != 0) GlesTexture(colorTexture, TextureFilter.Linear, TextureWrap.ClampToEdge) else null
	var attachedDrawOrder: GlesRenderTarget? = null
	var listsBothDrawBuffers: Boolean = false
}

/**
 * مخزن المواقع المشوّهة: [buffer] يكتب بيه الـ transform feedback وglBufferSubData، و[texture] (RG32F بعرض
 * ES_POSITION_STORE_WIDTH) تقرا منه الشيدرات بـ texelFetch.  النسخ من البفر للخامة عبر PIXEL_UNPACK_BUFFER.
 */
internal class GlesDeformedPositionStore(
	val buffer: Int,
	val texture: Int,
	val vertexCapacity: Int,
	val rows: Int,
) : DeformedPositionStore

internal class GlesUniformLocations(private val program: Int) {
	private fun at(name: String) = GLES30.glGetUniformLocation(program, name)

	val worldToNdc = at("worldToNdc")
	val viewportSize = at("viewportSize")
	val screenTexSize = at("screenTexSize")
	val atlas = at("atlas")
	val maskTexture = at("maskTexture")
	val deltaTex = at("deltaTex")
	val cpTex = at("cpTex")
	val positionBuffer = at("positionBuffer")
	val cornerCount = at("cornerCount")
	val cornerCell = at("cornerCell")
	val cornerWeight = at("cornerWeight")
	val blendCount = at("blendCount")
	val blendCell = at("blendCell")
	val blendWeight = at("blendWeight")
	val parentType = at("parentType")
	val rot = at("rot")
	val warpCols = at("warpCols")
	val warpRows = at("warpRows")
	val warpBilinear = at("warpBilinear")
	val baseOffset = at("baseOffset")
	val glueIntensity = at("glueIntensity")
	val useTexture = at("useTexture")
	val drawColor = at("drawColor")
	val opacity = at("opacity")
	val useMask = at("useMask")
	val invertMask = at("invertMask")
	val highlight = at("highlight")
	val highlightColor = at("highlightColor")
	val uvAffineRow0 = at("uvAffineRow0")
	val uvAffineRow1 = at("uvAffineRow1")
	val atlasLinear = at("atlasLinear")
	val atlasTransparentBorder = at("atlasTransparentBorder")
	val drawOrder = at("drawOrder")
	val orderOpacity = at("orderOpacity")
	val quadRow0 = at("quadRow0")
	val quadRow1 = at("quadRow1")
	val layerTexture = at("layerTexture")
	val destTexture = at("destTexture")
	val colorMode = at("colorMode")
	val alphaMode = at("alphaMode")
	val multiplyColor = at("multiplyColor")
	val screenColor = at("screenColor")
	val majorSpacing = at("majorSpacing")
	val subdivisions = at("subdivisions")
	val lineWidthPx = at("lineWidthPx")
	val backgroundColor = at("backgroundColor")
	val majorColor = at("majorColor")
	val minorColor = at("minorColor")
	val gridOrigin = at("gridOrigin")
	val useSurface = at("useSurface")
	val surfaceBounds = at("surfaceBounds")
	val surroundColor = at("surroundColor")
	val frameColor = at("frameColor")
	val frameWidthPx = at("frameWidthPx")
	val linePositionNdc = at("linePositionNdc")
	val lineVertical = at("lineVertical")
	val lineColor = at("lineColor")
	val sizePx = at("sizePx")
	val fillIdle = at("fillIdle")
	val activeDraw = at("activeDraw")
	val activeIndices = at("activeIndices")
	val idleColor = at("idleColor")
	val selectedColor = at("selectedColor")
	val activeColor = at("activeColor")
	val orderTexture = at("orderTexture")
	val cullOrder = at("cullOrder")
	val backAlpha = at("backAlpha")
}

internal class GlesOverlayMeshBuffers(
	val edgeVao: Int,
	val edgeVbo: Int,
	val edgeFlagVbo: Int,
	val edgeCount: Int,
	val faceVao: Int,
	val faceVbo: Int,
	val faceFlagVbo: Int,
	val faceCount: Int,
	val vertexVao: Int,
	val vertexFlagVbo: Int,
	val vertexCount: Int,
	val faceDotVao: Int = 0,
	val faceDotVbo: Int = 0,
	val vertexDotCount: Int = vertexCount,
	val faceDotCount: Int = faceCount,
) : OverlayMeshBuffers

internal class GlesRenderPipeline(
	val program: Int,
	val blend: PipelineBlend,
	val cullBackFaces: Boolean,
	val locations: GlesUniformLocations,
	val writesDrawOrder: Boolean,
) : RenderPipeline

internal class GlesDeformCapturePipeline(
	val program: Int,
	val locations: GlesUniformLocations,
) : DeformCapturePipeline
