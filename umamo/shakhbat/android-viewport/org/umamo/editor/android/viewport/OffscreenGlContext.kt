package org.umamo.editor.android.viewport

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import org.umamo.render.gles.GlesRenderDevice

// شخبط — بديل OffscreenGlContext/GlfwOffscreenGlContext بسطح المكتب: سياق EGL بسطح pbuffer صغير (1×1)
// على خيط الرسم.  الرسم كله يصير بـ framebuffers داخلية (SupersampledSurface) وينقرا للذاكرة، فالسطح بس
// حتى يصير السياق "حالي".  نفس الواجهة الي يستعملها OffscreenRenderEngine الأصلي.

internal interface OffscreenGlContext {
	val backendName: String

	fun createAndMakeCurrent(): Boolean

	fun failureReason(): String?

	fun describeContext(): String

	fun destroy()
}

internal fun createOffscreenGlContext(): OffscreenGlContext = EglOffscreenGlContext()

internal class EglOffscreenGlContext : OffscreenGlContext {
	override val backendName: String = "EGL (GLES 3.0)"

	private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
	private var context: EGLContext = EGL14.EGL_NO_CONTEXT
	private var surface: EGLSurface = EGL14.EGL_NO_SURFACE
	private var failure: String? = null

	override fun createAndMakeCurrent(): Boolean {
		failure = null
		display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)

		if (display == EGL14.EGL_NO_DISPLAY) {
			failure = "eglGetDisplay failed: 0x${Integer.toHexString(EGL14.eglGetError())}"
			return false
		}

		val version = IntArray(2)

		if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
			failure = "eglInitialize failed: 0x${Integer.toHexString(EGL14.eglGetError())}"
			return false
		}

		val attributes =
			intArrayOf(
				EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
				EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
				EGL14.EGL_RED_SIZE, 8,
				EGL14.EGL_GREEN_SIZE, 8,
				EGL14.EGL_BLUE_SIZE, 8,
				EGL14.EGL_ALPHA_SIZE, 8,
				EGL14.EGL_NONE,
			)
		val configs = arrayOfNulls<EGLConfig>(1)
		val count = IntArray(1)

		if (!EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0) || count[0] == 0 || configs[0] == null) {
			failure = "no EGL config with GLES 3 + pbuffer: 0x${Integer.toHexString(EGL14.eglGetError())}"
			destroy()
			return false
		}

		context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)

		if (context == EGL14.EGL_NO_CONTEXT) {
			failure = "eglCreateContext (GLES 3) failed: 0x${Integer.toHexString(EGL14.eglGetError())}"
			destroy()
			return false
		}

		surface = EGL14.eglCreatePbufferSurface(display, configs[0], intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)

		if (surface == EGL14.EGL_NO_SURFACE) {
			failure = "eglCreatePbufferSurface failed: 0x${Integer.toHexString(EGL14.eglGetError())}"
			destroy()
			return false
		}

		if (!EGL14.eglMakeCurrent(display, surface, surface, context)) {
			failure = "eglMakeCurrent failed: 0x${Integer.toHexString(EGL14.eglGetError())}"
			destroy()
			return false
		}

		return true
	}

	override fun failureReason(): String? = failure

	override fun describeContext(): String = GlesRenderDevice().describeBackend()

	override fun destroy() {
		if (display != EGL14.EGL_NO_DISPLAY) {
			EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)

			if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
			if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)

			EGL14.eglReleaseThread()
			EGL14.eglTerminate(display)
		}

		display = EGL14.EGL_NO_DISPLAY
		context = EGL14.EGL_NO_CONTEXT
		surface = EGL14.EGL_NO_SURFACE
	}
}
