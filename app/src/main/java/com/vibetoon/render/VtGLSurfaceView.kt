package com.vibetoon.render

import android.content.Context
import android.opengl.GLSurfaceView
import android.util.Log
import com.vibetoon.domain.render.Camera
import com.vibetoon.domain.render.SceneData
import com.vibetoon.nativebridge.RenderNative
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

private const val TAG_GL = "VT/GL"

/** Параметры кадра, которые UI меняет в любой момент: камера и рамка выделения. */
data class FrameParams(
    val camera: Camera = Camera(),
    val selectionQuad: FloatArray? = null,
    val background: Int = 0,
    /** Идёт жест камеры (пан/зум/поворот): нативный кэш эффектов можно рисовать с преобразованием вида. */
    val interactive: Boolean = false,
    /** Спринт 42: видимая область холста на поверхности (см. ViewRectFit) или null - вся поверхность. */
    val viewRect: FloatArray? = null,
    /** Спринт 42: область плавно меняется (выезд панели) - кэш эффектов рисуется с преобразованием, как при жесте. */
    val viewRectMoving: Boolean = false,
    /** 0.4.0: идёт Play - загрузки рисунков кадра не делятся между кадрами GL. */
    val playback: Boolean = false,
    /** 0.5.0: «Разрешение при Play» - доля стороны буфера сцены во время Play (PlaybackScalePolicy.h); вне Play не действует. */
    val playbackScale: Float = 1f
)

/** Адаптер колбэков GLSurfaceView -> C++. Работает на GL-потоке. */
class VtRenderer(
    private val takeScene: () -> SceneData?,
    private val frameParams: () -> FrameParams,
    private val requestRender: () -> Unit,
    private val onReady: () -> Unit,
    private val onContextRecreated: () -> Unit = {},
    /** Пакет 29: бюджет текстур по памяти устройства (аргумент - GL_MAX_TEXTURE_SIZE). */
    private val textureBudget: (Int) -> Long = { com.vibetoon.domain.render.TextureBudget.DEFAULT },
    /** Пакет 29: события памяти текстур (вытеснение, отказ) - вызывается ИЗ GL-потока. */
    private val onTextureEvents: (IntArray) -> Unit = {}
) : GLSurfaceView.Renderer {
    private var handle = 0L
    @Volatile private var disposed = false
    fun deactivate() { disposed = true }
    private var lastScene: SceneData? = null
    /** Спринт 55: в native сейчас сцена снимка (форма, миниатюра), а не редактора - вернуть перед кадром/hit-test. */
    private var editorSceneStale = false
    /** Спринт 55: разделы сцены, уже отправленные в native (без повторной отправки тех же массивов). */
    private val sections = com.vibetoon.domain.render.SceneSectionTracker()
    private var sampleReq: Triple<Int, Int, (Int) -> Unit>? = null
    private val afterFrameChecks = ArrayList<Pair<Int, (IntArray?) -> Unit>>()
    fun checkTextureAfterFrame(id: Int, callback: (IntArray?) -> Unit) { afterFrameChecks.add(id to callback) }

    /** Пипетка: цвет пикселя после ближайшего кадра (в GL-потоке). */
    fun sampleColor(x: Int, y: Int, cb: (Int) -> Unit) { sampleReq = Triple(x, y, cb) }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        if (disposed) return
        // Пакет 27: контекст пересоздан посреди экспорта - его FBO и поверхность кодека недействительны.
        deferredViewport = null
        exportJob?.contextLost()
        // Контекст мог быть потерян: старый рендерер освобождаем и создаём заново.
        if (handle != 0L) RenderNative.destroy(handle)
        handle = RenderNative.create()
        sections.reset()   // новый рендерер: в нём ещё ничего нет
        val maxTex = RenderNative.initGL(handle)
        Log.i(TAG_GL, "initGL maxTexture=$maxTex")
        // пакет 29: бюджет текстур по памяти устройства; список вытесняемых - тот же, что у прежнего рендерера
        // 0.7.7: бюджет, уже поднятый во время работы (TextureMemoryHost.grownBytes), новый контекст не уменьшает
        val budget = maxOf(textureBudget(maxTex), TextureMemoryHost.grownBytes)
        RenderNative.setTextureBudget(handle, budget)
        TextureMemoryHost.budgetBytes = budget
        TextureMemoryHost.maxTextureSize = maxTex
        Log.i(TAG_GL, "texture budget ${budget / (1024 * 1024)} MB")
        lastEvictable?.let { RenderNative.setEvictable(handle, it) }
        // Текстуры потеряны вместе с контекстом; сцену отправим заново, слои перезагружает MainViewModel.onGlContextRecreated (scheduleGlRestore).
        lastScene?.let { applyScene(it) }
        editorSceneStale = false
        onReady()
        onContextRecreated()
    }

    // спринт 42: размер буфера GL - для пересчёта области холста (ViewRectFit) и координат касаний
    private var bufW = 0
    private var bufH = 0

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        if (disposed || handle == 0L) return
        bufW = width; bufH = height
        if (exportJob != null) { deferredViewport = width to height; return }   // вид экспорта не меняем
        RenderNative.setViewport(handle, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (disposed || handle == 0L) return
        if (exportJob != null) {
            // Идёт экспорт: рендерер в виде экспорта, кадр редактора не рисуем (окно закрыто диалогом экспорта).
            // Кадр сюда попадает только при пересоздании/смене размера окна - заливаем фоном редактора, без мусора.
            android.opengl.GLES30.glBindFramebuffer(android.opengl.GLES30.GL_FRAMEBUFFER, 0)
            android.opengl.GLES30.glDisable(android.opengl.GLES30.GL_SCISSOR_TEST)
            android.opengl.GLES30.glClearColor(0.2f, 0.2f, 0.22f, 1f)
            android.opengl.GLES30.glClear(android.opengl.GLES30.GL_COLOR_BUFFER_BIT)
            return
        }
        val fresh = takeScene()
        if (fresh != null) { lastScene = fresh; applyScene(fresh); editorSceneStale = false } else ensureEditorScene()
        val p = frameParams()
        // спринт 42: камера пользователя задана для видимой области холста, рендерер рисует всю поверхность
        val cam = com.vibetoon.domain.render.ViewRectFit.effective(p.camera, p.viewRect, bufW, bufH,
            lastScene?.canvasWidth ?: 0, lastScene?.canvasHeight ?: 0)
        RenderNative.setCamera(handle, cam.zoom, cam.panX, cam.panY, cam.rotDeg, cam.flipX, cam.flipY)
        RenderNative.setInteractive(handle, p.interactive || p.viewRectMoving)
        RenderNative.setPlayback(handle, p.playback)
        RenderNative.setPlaybackScale(handle, p.playbackScale)
        RenderNative.setSelection(handle, p.selectionQuad)
        RenderNative.setBackground(handle, lastScene?.backgroundOverride ?: p.background)
        val t0 = if (RenderMetrics.enabled) System.nanoTime() else 0L
        val more = RenderNative.drawFrame(handle)
        if (RenderMetrics.enabled) {
            RenderMetrics.drawMs = (System.nanoTime() - t0) / 1e6f
            RenderNative.frameStats(handle)?.let { st ->
                if (st.size >= 4) { RenderMetrics.drawn = st[0]; RenderMetrics.culled = st[1]; RenderMetrics.scissoredFx = st[2]; RenderMetrics.fxPasses = st[3] }
                if (st.size >= 5) RenderMetrics.fxCached = st[4]
                if (st.size >= 7) RenderMetrics.groupCached = st[6]
            }
        }
        pollTextureEvents()
        sampleReq?.let { (x, y, cb) ->
            sampleReq = null
            val (bx, by) = com.vibetoon.domain.render.ViewRectFit.toBuffer(x.toFloat(), y.toFloat(), p.viewRect, bufW, bufH)
            cb(RenderNative.readPixel(handle, bx.toInt(), by.toInt()))
        }
        if (afterFrameChecks.isNotEmpty()) {   // спринт 55: без нового списка на каждом кадре
            val checks = afterFrameChecks.toList(); afterFrameChecks.clear()
            checks.forEach { (id, callback) -> callback(layerSize(id)) }
        }
        if (more) requestRender() // в очереди остались загрузки
    }

    // ---- пакет 29: память текстур ----
    private var lastEvictable: IntArray? = null
    /** 0.7.7: новый бюджет текстур (только GL-поток). */
    fun applyTextureBudget(bytes: Long) {
        TextureMemoryHost.grownBytes = maxOf(TextureMemoryHost.grownBytes, bytes)
        if (handle != 0L) RenderNative.setTextureBudget(handle, bytes)
        TextureMemoryHost.budgetBytes = bytes
        Log.i(TAG_GL, "texture budget raised to ${bytes / (1024 * 1024)} MB")
    }

    /** 0.7.7: освободить текстуры (скрытые слои, далёкие плашки); события «вытеснена» уходят ViewModel (только GL-поток). */
    fun releaseTextures(ids: IntArray) {
        if (handle == 0L || ids.isEmpty()) return
        RenderNative.releaseTextures(handle, ids)
        RenderNative.textureMemory(handle)?.let { if (it.size >= 2) { TextureMemoryHost.usedBytes = it[0]; TextureMemoryHost.budgetBytes = it[1] } }
        RenderNative.takeTextureEvents(handle)?.let { ev -> runCatching { onTextureEvents(ev) } }
    }

    /** Какие текстуры можно вытеснять (только GL-поток); переживает пересоздание контекста. */
    fun setEvictable(ids: IntArray) {
        lastEvictable = ids
        if (handle != 0L) RenderNative.setEvictable(handle, ids)
    }

    /** Забрать события памяти текстур после кадра и отдать ViewModel (только GL-поток). */
    private fun pollTextureEvents() {
        if (handle == 0L) return
        val ev = RenderNative.takeTextureEvents(handle) ?: return
        RenderNative.textureMemory(handle)?.let { if (it.size >= 2) { TextureMemoryHost.usedBytes = it[0]; TextureMemoryHost.budgetBytes = it[1] } }
        runCatching { onTextureEvents(ev) }
    }

    /** Снимок кадра: при [scene] != null временно подставляет её, потом возвращает прежнюю. Только из GL-потока. */
    fun capture(scene: SceneData?, width: Int, height: Int, transparent: Boolean, background: Int, flags: Int = 0): ByteArray? {
        if (handle == 0L || exportJob != null) return null   // посреди экспорта MP4 сцена и вид заняты им
        if (scene != null) { applyScene(scene); scene.beforeDraw?.invoke() } else ensureEditorScene()
        // 0.3.9: прозрачный фон проекта в снимке без альфы - определённая заливка, а не серый цвет подложки редактора
        RenderNative.setBackground(handle, com.vibetoon.domain.export.ExportBackground.forCapture(scene?.backgroundOverride ?: background, transparent, background))
        val r = RenderNative.captureFrame(handle, width, height, transparent, flags)
        pollTextureEvents()
        // спринт 55: сцена редактора возвращается лениво - перед следующим кадром или hit-test. Снимки форм во время
        // Play идут подряд: раньше после каждого вся сцена редактора заново уходила через JNI
        if (scene != null) editorSceneStale = true
        return r
    }

    /** Пакет 29: снимок сцены прямо в текстуру [id] (см. RenderNative.captureToTexture). Только из GL-потока. */
    fun captureToTexture(scene: SceneData, id: Int, width: Int, height: Int, transparent: Boolean, background: Int, flags: Int): Int {
        if (handle == 0L || exportJob != null) return -1
        applyScene(scene)
        RenderNative.setBackground(handle, com.vibetoon.domain.export.ExportBackground.forCapture(scene.backgroundOverride ?: background, transparent, background))
        val r = RenderNative.captureToTexture(handle, id, width, height, transparent, flags)
        pollTextureEvents()
        editorSceneStale = true   // спринт 55: см. capture
        return r
    }

    /** Только из GL-потока. */
    fun hitTest(x: Float, y: Float): Int {
        if (handle == 0L) return -1
        ensureEditorScene()   // спринт 55: hit-test - по сцене редактора, а не по последнему снимку формы
        val (bx, by) = com.vibetoon.domain.render.ViewRectFit.toBuffer(x, y, frameParams().viewRect, bufW, bufH)
        return RenderNative.hitTest(handle, bx, by)
    }

    fun layerThumb(layerId: Int, size: Int): ByteArray? = if (handle == 0L) null else { ensureEditorScene(); RenderNative.layerThumb(handle, layerId, size) }

    fun layerPixels(layerId: Int): ByteArray? = if (handle == 0L) null else RenderNative.layerPixels(handle, layerId)

    /** Только из GL-потока. */
    fun layerAlpha(layerId: Int): ByteArray? = if (handle == 0L) null else RenderNative.layerAlpha(handle, layerId)

    fun layerSize(layerId: Int): IntArray? = if (handle == 0L) null else RenderNative.layerSize(handle, layerId)

    fun clearTextures() { if (handle != 0L) RenderNative.clearTextures(handle) }

    // ---- рисование (только из GL-потока) ----
    fun paintBegin(layerId: Int, mode: Int, opacity: Float, alphaLock: Boolean, r: Float, g: Float, b: Float, shape: Int, hardness: Float,
                   grainKind: Int, grainMode: Int, grainScale: Float, grainContrast: Float, roundness: Float, curve: Int, grain: ByteArray?): Boolean =
        handle != 0L && RenderNative.paintBegin(handle, layerId, mode, opacity, alphaLock, r, g, b, shape, hardness, grainKind, grainMode, grainScale, grainContrast, roundness, curve, grain)
    fun brushPreview(mode: Int, r: Float, g: Float, b: Float, shape: Int, hardness: Float, grainKind: Int, grainMode: Int,
                     grainScale: Float, grainContrast: Float, roundness: Float, curve: Int, grain: ByteArray?, dabs: FloatArray, count: Int, w: Int, h: Int): ByteArray? =
        if (handle == 0L) null else RenderNative.brushPreview(handle, mode, r, g, b, shape, hardness, grainKind, grainMode, grainScale, grainContrast, roundness, curve, grain, dabs, count, w, h)
    fun brushSandbox(mode: Int, r: Float, g: Float, b: Float, shape: Int, hardness: Float, grainKind: Int, grainMode: Int,
                     grainScale: Float, grainContrast: Float, roundness: Float, curve: Int, grain: ByteArray?, dabs: FloatArray, count: Int,
                     starts: IntArray?, opacity: Float, w: Int, h: Int): ByteArray? =
        if (handle == 0L) null else RenderNative.brushSandbox(handle, mode, r, g, b, shape, hardness, grainKind, grainMode, grainScale, grainContrast, roundness, curve, grain, dabs, count, starts, opacity, w, h)
    fun brushSandboxLive(mode: Int, r: Float, g: Float, b: Float, shape: Int, hardness: Float, grainKind: Int, grainMode: Int,
                         grainScale: Float, grainContrast: Float, roundness: Float, curve: Int, grain: ByteArray?, dabs: FloatArray, count: Int,
                         flags: Int, opacity: Float, w: Int, h: Int, rect: IntArray): ByteArray? =
        if (handle == 0L) null else RenderNative.brushSandboxLive(handle, mode, r, g, b, shape, hardness, grainKind, grainMode, grainScale, grainContrast, roundness, curve, grain, dabs, count, flags, opacity, w, h, rect)
    fun paintDabs(dabs: FloatArray, count: Int) { if (handle != 0L) RenderNative.paintDabs(handle, dabs, count) }
    fun paintClip(layerId: Int, key: Long, w: Int, h: Int, bounds: IntArray?, cov: ByteArray?): Boolean =
        handle != 0L && RenderNative.paintClip(handle, layerId, key, w, h, bounds, cov)
    /** 0.3.0: кончик/узор/режим своей кисти для следующего paintBegin/brushPreview; null - кисть как в 0.2. */
    fun stageBrushExt(gpu: com.vibetoon.domain.paint.BrushGpu.Gpu?) {
        if (handle == 0L) return
        RenderNative.stageBrushExt(handle, gpu?.ext, gpu?.tipKey ?: 0L, gpu?.tip?.gray, gpu?.tip?.w ?: 0, gpu?.tip?.h ?: 0,
            gpu?.patternKey ?: 0L, gpu?.pattern?.gray, gpu?.pattern?.w ?: 0, gpu?.pattern?.h ?: 0)
    }
    fun paintGradient(layerId: Int, geometry: FloatArray): Boolean = handle != 0L && RenderNative.paintGradient(handle, layerId, geometry)
    /** 0.6.0: причина последнего отказа paintBegin / paintGradient (domain/paint/PaintRefusal); нет рендерера - «GL не готов». */
    fun paintRefusal(): Int = if (handle == 0L) com.vibetoon.domain.paint.PaintRefusal.NO_CONTEXT else RenderNative.paintRefusal(handle)
    fun paintEnd(commit: Boolean): ByteArray? = if (handle == 0L) null else RenderNative.paintEnd(handle, commit)
    fun paintEndAsync(layerId: Int): Boolean = handle != 0L && RenderNative.paintEndAsync(handle, layerId)
    fun paintPoll(): ByteArray? = if (handle == 0L) null else RenderNative.paintPoll(handle)
    fun paintRestore(layerId: Int, x: Int, y: Int, w: Int, h: Int, data: ByteArray): Boolean =
        handle != 0L && RenderNative.paintRestore(handle, layerId, x, y, w, h, data)
    fun livePatchBegin(layerId: Int): Boolean = handle != 0L && RenderNative.livePatchBegin(handle, layerId)
    fun livePatch(layerId: Int, x: Int, y: Int, w: Int, h: Int, data: ByteArray): Boolean =
        handle != 0L && RenderNative.livePatch(handle, layerId, x, y, w, h, data)
    fun livePatchEnd(layerId: Int, rebuild: Boolean) { if (handle != 0L) RenderNative.livePatchEnd(handle, layerId, rebuild) }

    fun replaceTextureChecked(layerId: Int, expectedW: Int, expectedH: Int, width: Int, height: Int, data: ByteArray): Int =
        if (handle == 0L) -2 else RenderNative.replaceTextureChecked(handle, layerId, expectedW, expectedH, width, height, data)

    /** Спринт 55: вернуть в native сцену редактора, если её подменял снимок. Только GL-поток. */
    private fun ensureEditorScene() {
        if (!editorSceneStale) return
        editorSceneStale = false
        lastScene?.let { applyScene(it) }
    }

    /** Спринт 65: виды рассогласования пакетов сцены, уже записанные в журнал (по разу на вид). */
    private val packWarned = HashSet<String>()

    private fun applyScene(s: SceneData) {
        for (p in com.vibetoon.domain.render.ScenePack.problems(s, deep = false))
            if (packWarned.add(p)) Log.w(TAG_GL, "scene pack mismatch: $p (native applies the whole-record prefix)")
        // спринт 55: разделы с теми же массивами (или пустые, как в прошлый раз) не отправляются заново
        val t = sections
        if (t.changed(com.vibetoon.domain.render.SceneSectionTracker.CANVAS, s.canvasWidth, s.canvasHeight))
            RenderNative.setCanvas(handle, s.canvasWidth, s.canvasHeight)
        if (t.changed(com.vibetoon.domain.render.SceneSectionTracker.SCENE, s.ops, s.params))
            RenderNative.setScene(handle, s.ops, s.params)
        if (t.changed(com.vibetoon.domain.render.SceneSectionTracker.WARPS, s.warpIds, s.warpData))
            RenderNative.setWarps(handle, s.warpIds, s.warpData)
        if (t.changed(com.vibetoon.domain.render.SceneSectionTracker.MESHES, s.meshIds, s.meshCounts, s.meshVerts, s.meshTris))
            RenderNative.setMeshes(handle, s.meshIds, s.meshCounts, s.meshVerts, s.meshTris)
        if (t.changed(com.vibetoon.domain.render.SceneSectionTracker.PERSP, s.perspIds, s.perspData))
            RenderNative.setPerspectives(handle, s.perspIds, s.perspData)
        if (t.changed(com.vibetoon.domain.render.SceneSectionTracker.TURB, s.turbIds, s.turbData))
            RenderNative.setTurbulence(handle, s.turbIds, s.turbData)
        if (t.changed(com.vibetoon.domain.render.SceneSectionTracker.FX, s.fxIds, s.fxCounts, s.fxData))
            RenderNative.setEffects(handle, s.fxIds, s.fxCounts, s.fxData)
        val a = s.aliases   // неизменяемый набор: формы и сцена применяются одним кадром
        if (t.changed(com.vibetoon.domain.render.SceneSectionTracker.ALIASES, a.ids, a.primary, a.fallback, a.rects))
            RenderNative.setTextureAliases(handle, a.ids, a.primary, a.fallback, a.rects)
        if (t.changed(com.vibetoon.domain.render.SceneSectionTracker.CROPS, s.cropIds, s.cropRects))
            RenderNative.setCrops(handle, s.cropIds, s.cropRects)   // спринт 45: обрезка слоёв - вместе со сценой
    }

    /** Только из GL-потока. */
    fun dropTextures(ids: IntArray) { if (handle != 0L && ids.isNotEmpty()) RenderNative.dropTextures(handle, ids) }

    // ---- пакет 27: экспорт MP4 покадровыми задачами GL-потока ----
    private var exportJob: Mp4ExportJob? = null
    /** Размер окна, пришедший посреди экспорта: применяется после него (вид экспорта не трогаем). */
    private var deferredViewport: Pair<Int, Int>? = null
    val exportRunning: Boolean get() = exportJob != null

    /** Начинает экспорт MP4 (только из GL-потока). Дальше VtGLSurfaceView вызывает [exportStep] по задаче на кадр. */
    fun startExport(
        spec: ExportSpec, background: Int, sceneAt: (Int) -> SceneData, onProgress: (Int) -> Unit,
        cancel: java.util.concurrent.atomic.AtomicBoolean, interrupted: () -> Boolean, onDone: (Result<Unit>) -> Unit
    ) {
        if (handle == 0L || exportJob != null) { onDone(Result.failure(IllegalStateException("Рендерер не готов"))); return }
        exportJob = Mp4ExportJob(spec, sceneAt, onProgress, cancel, { r -> finishExport(); onDone(r) }) { job, yuv ->
            VideoExporter.sink(spec, exportHooks(job, background, interrupted), cancel, interrupted, yuv)
        }
    }

    /** Одна задача экспорта. true - сразу ставить следующую. */
    fun exportStep(paused: Boolean): Boolean = exportJob?.step(paused) ?: false

    private fun finishExport() {
        exportJob = null
        deferredViewport?.let { (w, h) -> if (handle != 0L) RenderNative.setViewport(handle, w, h) }
        deferredViewport = null
    }

    private fun exportHooks(job: Mp4ExportJob, background: Int, interrupted: () -> Boolean) = object : ExportHooks {
        override fun begin(width: Int, height: Int) {
            RenderNative.beginExport(handle, width, height)
            RenderNative.setBackground(handle, com.vibetoon.domain.export.ExportBackground.opaque(background))
            RenderNative.setSelection(handle, null)
        }

        override fun readFrame(index: Int, width: Int, height: Int): ByteArray? {
            if (interrupted()) return null
            val s = job.prefetch.get(index)
            applyScene(s)
            s.beforeDraw?.invoke()   // пакет 29: картинки именно этого кадра - прямо перед его отрисовкой
            RenderNative.setBackground(handle, com.vibetoon.domain.export.ExportBackground.opaque(s.backgroundOverride ?: background, background))
            RenderNative.setSelection(handle, null)
            return RenderNative.captureFrame(handle, width, height, false, 0).also { pollTextureEvents() }
        }

        override fun drawFrame(index: Int): Boolean {
            val s = job.prefetch.get(index)
            applyScene(s)
            s.beforeDraw?.invoke()   // пакет 29: картинки именно этого кадра - прямо перед его отрисовкой
            RenderNative.setBackground(handle, com.vibetoon.domain.export.ExportBackground.opaque(s.backgroundOverride ?: background, background))   // пакет 24; 0.3.9: MP4 без серого
            // пока в очереди есть загрузки текстур, кадр рисуется повторно (лимит от зависания); пауза/отмена прерывают
            // кадр - он не уходит в кодек и будет нарисован заново
            var guard = 0
            while (RenderNative.drawFrame(handle) && guard++ < 500) {
                if (job.cancel.get() || interrupted()) { pollTextureEvents(); return false }
            }
            pollTextureEvents()
            return true
        }

        override fun end() {
            RenderNative.endExport(handle)
            lastScene?.let { applyScene(it) }
            editorSceneStale = false
        }
    }

    /** Вызывать из GL-потока (через queueEvent). */
    fun release() {
        if (handle != 0L) RenderNative.destroy(handle)
        handle = 0L
    }
}

class VtGLSurfaceView(context: Context) : GLSurfaceView(context) {
    private val pendingScene = AtomicReference<SceneData?>(null)
    private val params = AtomicReference(FrameParams())
    private val rendererReady = kotlinx.coroutines.CompletableDeferred<Unit>()
    var onContextRecreated: (() -> Unit)? = null
    /** Пакет 29: события памяти текстур (пары [вид, id], см. TextureEvents); вызывается ИЗ GL-потока. */
    var onTextureEvents: ((IntArray) -> Unit)? = null
    // 0.4.0: новая сцена забирается, когда рисунки её кадра поставлены в очередь загрузки (ScenePresentFence):
    // сцена и рисунки покадровых слоёв появляются в одном кадре GL
    private val vtRenderer = VtRenderer({ takePresentableScene() }, { params.get() }, { requestRender() }, { rendererReady.complete(Unit) },
        { onContextRecreated?.invoke() }, ::computeTextureBudget, { ev -> onTextureEvents?.invoke(ev) })

    /** Пакет 29: бюджет текстур по памяти устройства (ActivityManager) и возможностям GPU. */
    private fun computeTextureBudget(maxTex: Int): Long = runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val mi = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        com.vibetoon.domain.render.TextureBudget.compute(mi.totalMem, mi.availMem, am.isLowRamDevice, maxTex, android.os.Process.is64Bit())
    }.getOrDefault(com.vibetoon.domain.render.TextureBudget.DEFAULT)

    /** Пакет 29: список текстур, которые рендерер может вытеснить (применяется в GL-потоке). */
    fun setEvictable(ids: IntArray) {
        queueEvent { vtRenderer.setEvictable(ids) }
    }

    /** 0.7.7: освободить текстуры скрытых слоёв и далёких от кадра плашек (в GL-потоке; закреплённые рендерер не трогает). */
    fun releaseTextures(ids: IntArray) {
        if (ids.isEmpty()) return
        queueEvent { vtRenderer.releaseTextures(ids) }
        requestRender()
    }

    /**
     * 0.7.7 (Honor Pad 10, Adreno): загрузка не поместилась в бюджет, а у устройства сейчас есть свободная память -
     * бюджет поднимается (TextureBudget.grow, до TextureBudget.ceiling). Главный поток; новый бюджет или null.
     */
    fun growTextureBudget(): Long? = runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val mi = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val cur = TextureMemoryHost.budgetBytes
        val next = com.vibetoon.domain.render.TextureBudget.grow(cur, mi.totalMem, mi.availMem, mi.threshold, mi.lowMemory,
            am.isLowRamDevice, TextureMemoryHost.maxTextureSize, android.os.Process.is64Bit())
        if (next <= cur) null else {
            TextureMemoryHost.budgetBytes = next
            queueEvent { vtRenderer.applyTextureBudget(next) }
            next
        }
    }.getOrNull()

    /**
     * Поверхность уходит на паузу. GLSurfaceView.onPause ждёт GL-поток, а тот сначала выполняет ВСЕ события очереди
     * (queueEvent) и только потом замечает паузу: накопленные снимки символов держали главный поток секундами - ANR при
     * сворачивании/возврате. Пока флаг стоит, тяжёлые события из очереди сразу отдают null (вызывающий повторит позже).
     */
    @Volatile var surfacePaused = false
        private set

    // ---- пакет 27: экспорт MP4 по задаче GL-потока на кадр ----
    private val exportLock = Any()
    /** Цепочка задач экспорта остановлена на паузе и ждёт возврата приложения (под [exportLock]). */
    private var exportParked = false
    /** Идёт экспорт: кадры редактора не запрашиваются (рендерер в виде экспорта); в конце кадр редактора запрашивается сам. */
    @Volatile private var exportActive = false

    // ---- спринт 41: экспорт продолжается, когда приложение свёрнуто ----
    /**
     * Идёт смена состояния GLSurfaceView (пауза, возврат, создание/смена/потеря поверхности, перерисовка). Главный поток
     * ждёт GL-поток, а тот сначала выполняет всю очередь событий: пока переход не закончился, цепочка экспорта паркуется
     * (иначе она бесконечно пополняла бы очередь - «Приложение не отвечает»). Под [exportLock].
     */
    private var transitions = 0
    /** Внеэкранный контекст в фоне не получился (контекст потерян, нет pbuffer): до возврата - парковка. */
    @Volatile private var backgroundUnavailable = false
    private var bgDisplay: android.opengl.EGLDisplay? = null
    private var bgContext: android.opengl.EGLContext? = null
    private var bgSurface: android.opengl.EGLSurface? = null

    /** Можно ли рисовать в фоне: идёт служба фоновой работы (импорт/экспорт) и настройка не выключена. */
    val backgroundRenderAllowed: Boolean get() = com.vibetoon.work.BackgroundWork.running

    private fun mustParkLocked(): Boolean =
        com.vibetoon.domain.export.BackgroundRender.mustPark(transitions, surfacePaused, !backgroundUnavailable, backgroundRenderAllowed)

    private fun mustPark(): Boolean = synchronized(exportLock) { mustParkLocked() }

    private fun beginTransition() { synchronized(exportLock) { transitions++ } }

    private fun endTransition() {
        val kick = synchronized(exportLock) {
            transitions = (transitions - 1).coerceAtLeast(0)
            if (exportParked && !mustParkLocked()) { exportParked = false; true } else false
        }
        if (kick) queueEvent { exportTask() }   // экспорт продолжается с того же кадра (в фоне - во внеэкранном контексте)
    }

    private inline fun transition(block: () -> Unit) {
        beginTransition()
        try { block() } finally { endTransition() }
    }

    override fun onPause() {
        // Флаг до super.onPause: очередная задача экспорта увидит паузу и «запаркуется», очередь GL опустеет и
        // GLSurfaceView подтвердит паузу через один кадр, а не после всего экспорта (раньше экспорт приходилось отменять).
        synchronized(exportLock) { surfacePaused = true }
        transition { super.onPause() }
    }

    override fun onResume() {
        transition {
            super.onResume()
            synchronized(exportLock) { surfacePaused = false }
            backgroundUnavailable = false
        }
    }

    override fun surfaceCreated(holder: android.view.SurfaceHolder) = transition { super.surfaceCreated(holder) }
    override fun surfaceDestroyed(holder: android.view.SurfaceHolder) = transition { super.surfaceDestroyed(holder) }
    override fun surfaceChanged(holder: android.view.SurfaceHolder, format: Int, w: Int, h: Int) = transition { super.surfaceChanged(holder, format, w, h) }
    @Deprecated("GLSurfaceView API")
    override fun surfaceRedrawNeeded(holder: android.view.SurfaceHolder) = transition { @Suppress("DEPRECATION") super.surfaceRedrawNeeded(holder) }

    /** GL-поток, контекст текущий: запомнить контекст для фоновой работы (меняется при пересоздании контекста). */
    private fun rememberEgl() {
        val d = android.opengl.EGL14.eglGetCurrentDisplay()
        val c = android.opengl.EGL14.eglGetCurrentContext()
        if (d == android.opengl.EGL14.EGL_NO_DISPLAY || c == android.opengl.EGL14.EGL_NO_CONTEXT) return
        if (c != bgContext) {
            bgSurface?.let { old -> bgDisplay?.let { runCatching { android.opengl.EGL14.eglDestroySurface(it, old) } } }
            bgSurface = null
        }
        bgDisplay = d; bgContext = c
    }

    /**
     * GL-поток: в фоне (поверхность окна снята, контекст сохранён - preserveEGLContextOnPause) делает контекст текущим
     * с pbuffer 1x1 или без поверхности (EGL_KHR_surfaceless_context). Экспорт рисует в свои FBO и в Surface кодека,
     * поэтому окно ему не нужно. false - не вышло, работа ждёт возврата.
     */
    private fun ensureBackgroundCurrent(): Boolean {
        if (android.opengl.EGL14.eglGetCurrentContext() != android.opengl.EGL14.EGL_NO_CONTEXT) return true
        val d = bgDisplay ?: return false
        val c = bgContext ?: return false
        val surf = bgSurface ?: run {
            val id = IntArray(1); val n = IntArray(1); val cfg = arrayOfNulls<android.opengl.EGLConfig>(1)
            val pb = if (android.opengl.EGL14.eglQueryContext(d, c, android.opengl.EGL14.EGL_CONFIG_ID, id, 0) &&
                android.opengl.EGL14.eglChooseConfig(d, intArrayOf(android.opengl.EGL14.EGL_CONFIG_ID, id[0], android.opengl.EGL14.EGL_NONE), 0, cfg, 0, 1, n, 0) && n[0] > 0)
                android.opengl.EGL14.eglCreatePbufferSurface(d, cfg[0], intArrayOf(android.opengl.EGL14.EGL_WIDTH, 1, android.opengl.EGL14.EGL_HEIGHT, 1, android.opengl.EGL14.EGL_NONE), 0)
            else android.opengl.EGL14.EGL_NO_SURFACE
            val ext = android.opengl.EGL14.eglQueryString(d, android.opengl.EGL14.EGL_EXTENSIONS).orEmpty()
            if (pb == android.opengl.EGL14.EGL_NO_SURFACE && "EGL_KHR_surfaceless_context" !in ext) { backgroundUnavailable = true; return false }
            pb.also { bgSurface = it }
        }
        val ok = android.opengl.EGL14.eglMakeCurrent(d, surf, surf, c)
        if (!ok) { Log.w("VT/GL", "background context unavailable: ${android.opengl.EGL14.eglGetError()}"); backgroundUnavailable = true }
        return ok
    }

    override fun requestRender() {
        if (exportActive) return
        super.requestRender()
    }

    // ---- спринт 41: размер поверхности не меняется на каждом кадре анимации панелей ----
    /**
     * Выезд/скрытие таймлайна и нижнего меню меняет высоту вида на каждом кадре анимации. Раньше каждая смена
     * пересоздавала буфер окна и все цели рендера (setViewport -> releaseTargets, сброс кэша эффектов), и пока
     * SurfaceFlinger показывал буфер старого размера, посреди экрана появлялась перевёрнутая копия холста. Теперь буфер
     * держит последний устоявшийся размер (SurfaceHolder.setFixedSize; на время анимации система просто масштабирует
     * его), а новый размер применяется один раз - когда вид перестал меняться [RESIZE_SETTLE_MS] мс.
     */
    private var bufferW = 0
    private var bufferH = 0
    private val applySettledSize = Runnable {
        val w = width; val h = height
        if (w > 0 && h > 0 && (w != bufferW || h != bufferH)) {
            bufferW = w; bufferH = h
            holder.setFixedSize(w, h)
            requestRender()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        if (RenderHost.view === this) RenderHost.reapply(this)   // спринт 42: область холста в новых размерах вида
        removeCallbacks(applySettledSize)
        if (com.vibetoon.domain.render.ResizeSettle.applyNow(bufferW, bufferH, w, h)) {
            bufferW = w; bufferH = h
            holder.setFixedSize(w, h)
        } else postDelayed(applySettledSize, com.vibetoon.domain.render.ResizeSettle.SETTLE_MS)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(applySettledSize)
        super.onDetachedFromWindow()
    }

    /** View инициализирована не сразу: загрузка проекта ждёт реального создания GL-контекста. */
    suspend fun awaitRendererReady() = rendererReady.await()

    /** Барьер на GL-потоке: старые текстуры удалены до постановки новых в глобальную очередь. */
    suspend fun clearTexturesAndWait() {
        val done = kotlinx.coroutines.CompletableDeferred<Unit>()
        queueEvent {
            try { vtRenderer.clearTextures(); paintReads.abandon().forEach { it() }; done.complete(Unit) }
            catch (t: Throwable) { done.completeExceptionally(t) }
        }
        requestRender()
        done.await()
    }

    init {
        setEGLContextClientVersion(3)
        preserveEGLContextOnPause = true
        setRenderer(vtRenderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    /** GL-поток: сцена, если барьер показа снят; иначе null (кадр рисуется с прежней сценой) и перепроверка по таймауту. */
    private fun takePresentableScene(): SceneData? {
        val fence = RenderHost.presentFence
        if (pendingScene.get() == null) return null
        if (!fence.settled()) {
            val waitMs = (fence.remainingNanos() / 1_000_000L).coerceIn(1L, 100L)
            postDelayed({ requestRender() }, waitMs)
            return null
        }
        return pendingScene.getAndSet(null)
    }

    /** 0.4.0: идёт Play - рендерер грузит рисунки кадра за один vsync (UploadBudgetPolicy), а не частями. */
    fun setPlayback(on: Boolean) {
        val prev = params.getAndUpdate { it.copy(playback = on) }
        if (prev.playback != on) requestRender()
    }

    /** 0.5.0: «Разрешение при Play» - доля стороны буфера сцены во время Play (1 = 100%). Пауза и экспорт - всегда 100%. */
    fun setPlaybackScale(scale: Float) {
        val prev = params.getAndUpdate { it.copy(playbackScale = scale) }
        if (prev.playbackScale != scale) requestRender()
    }

    /** Из любого потока: новая сцена применится на ближайшем кадре. */
    fun setScene(scene: SceneData) {
        pendingScene.set(scene)
        requestRender()
    }

    fun setCamera(camera: Camera) {
        params.updateAndGet { it.copy(camera = camera) }
        requestRender()
    }

    /**
     * Спринт 42: видимая область холста (x, y, w, h в пикселях этого вида), куда вписывается холст. Поверхность
     * занимает всё окно редактора и при движении панелей размер не меняет - меняется только эта область.
     */
    fun setViewRect(x: Float, y: Float, w: Float, h: Float, moving: Boolean) {
        val r = com.vibetoon.domain.render.ViewRectFit.rect(x, y, w, h, width.toFloat(), height.toFloat())
        if (!com.vibetoon.domain.render.ViewRectFit.valid(r)) return
        val prev = params.getAndUpdate { it.copy(viewRect = r, viewRectMoving = moving) }
        if (!com.vibetoon.domain.render.ViewRectFit.same(prev.viewRect, r) || prev.viewRectMoving != moving) requestRender()
    }

    /** Начало/конец жеста камеры. После жеста кадр перерисовывается точно (без растянутого кэша эффектов). */
    fun setInteractive(on: Boolean) {
        val prev = params.getAndUpdate { it.copy(interactive = on) }
        if (prev.interactive != on) requestRender()
    }

    /** Цвет фона холста проекта (ARGB). */
    fun setBackground(argb: Int) {
        params.updateAndGet { it.copy(background = argb) }
        requestRender()
    }

    /** Рамка выделения слоя или группы (8 float) либо null. */
    fun setSelection(quad: FloatArray?) {
        params.updateAndGet { it.copy(selectionQuad = quad) }
        requestRender()
    }

    /** Пипетка: результат (ARGB) придёт в callback ИЗ GL-потока. */
    fun sampleColor(x: Int, y: Int, callback: (Int) -> Unit) {
        queueEvent { vtRenderer.sampleColor(x, y, callback) }
        requestRender()
    }

    /** Карта прозрачности слоя (см. RenderNative.layerAlpha); callback вызывается ИЗ GL-потока. */
    fun layerAlpha(layerId: Int, callback: (ByteArray?) -> Unit) {
        queueEvent { callback(vtRenderer.layerAlpha(layerId)) }
    }

    /** Миниатюра слоя (см. RenderNative.layerThumb); callback вызывается ИЗ GL-потока. */
    fun layerThumb(layerId: Int, size: Int, callback: (ByteArray?) -> Unit) {
        queueEvent { callback(vtRenderer.layerThumb(layerId, size)) }
    }

    /** Пиксели слоя (см. RenderNative.layerPixels); callback вызывается ИЗ GL-потока. */
    /** Спринт 41: синхронное чтение пикселей слоя - ТОЛЬКО из GL-потока (событие queueEvent). */
    fun layerPixelsNow(layerId: Int): ByteArray? = vtRenderer.layerPixels(layerId)

    fun layerPixels(layerId: Int, callback: (ByteArray?) -> Unit) {
        queueEvent { callback(vtRenderer.layerPixels(layerId)) }
    }

    /** Смена проекта: текстуры прежних слоёв удаляются на GL-потоке. */
    fun clearTextures() {
        queueEvent { vtRenderer.clearTextures(); paintReads.abandon().forEach { it() } }
    }

    /** Размер текстуры слоя [w, h]; callback ИЗ GL-потока (null - слой ещё не загружен). */
    fun layerSize(layerId: Int, callback: (IntArray?) -> Unit) {
        queueEvent { callback(vtRenderer.layerSize(layerId)) }
    }

    /**
     * Спринт 65: размер текстуры слоя, когда в очереди не осталось его загрузок (проверка после каждого кадра: загрузки
     * ограничены байтами на кадр). [callback] ИЗ GL-потока; без кадров (свёрнуто) ответа нет - вызывающий ждёт с таймаутом.
     */
    fun textureAfterUploads(layerId: Int, callback: (IntArray?) -> Unit) {
        fun check(left: Int) {
            vtRenderer.checkTextureAfterFrame(layerId) { size ->
                if (left > 0 && RenderNative.uploadPendingFor(layerId)) { check(left - 1); requestRender() } else callback(size)
            }
        }
        queueEvent { check(240); requestRender() }
        requestRender()
    }

    /** После кадра очередь загрузки уже обработана; не путать постановку bitmap с успешным созданием GL-текстуры. */
    fun layerSizeAfterFrame(layerId: Int, callback: (IntArray?) -> Unit) {
        queueEvent { vtRenderer.checkTextureAfterFrame(layerId, callback); requestRender() }
        requestRender()
    }

    /** Результат замены приходит из GL-потока; вызывающий сериализует редактирование слоя. */
    fun replaceTextureChecked(layerId: Int, expectedW: Int, expectedH: Int, width: Int, height: Int, data: ByteArray, callback: (com.vibetoon.domain.raster.TextureReplaceResult) -> Unit): com.vibetoon.domain.raster.QueuedGlRequest {
        val request = com.vibetoon.domain.raster.QueuedGlRequest()
        queueEvent {
            if (request.tryStart()) {
                val code = vtRenderer.replaceTextureChecked(layerId, expectedW, expectedH, width, height, data)
                request.finish()
                callback(com.vibetoon.domain.raster.TextureReplaceResult.fromCode(code)); requestRender()
            }
        }
        requestRender()
        return request
    }

    /** Начало штриха; [callback] получает успех ИЗ GL-потока. */
    fun paintBegin(
        layerId: Int, mode: Int, opacity: Float, alphaLock: Boolean, r: Float, g: Float, b: Float, shape: Int, hardness: Float,
        grainKind: Int, grainMode: Int, grainScale: Float, grainContrast: Float, roundness: Float, curve: Int, grain: ByteArray?,
        gpu: com.vibetoon.domain.paint.BrushGpu.Gpu? = null, callback: (Boolean) -> Unit
    ) {
        queueEvent {
            flushDabs(); vtRenderer.stageBrushExt(gpu)
            val ok = vtRenderer.paintBegin(layerId, mode, opacity, alphaLock, r, g, b, shape, hardness, grainKind, grainMode, grainScale, grainContrast, roundness, curve, grain)
            // 0.6.0: причина отказа читается в том же событии GL-потока (до следующего штриха)
            lastPaintRefusal = if (ok) 0 else vtRenderer.paintRefusal()
            callback(ok); requestRender()
        }
    }

    /** 0.6.0: причина последнего отказа начала штриха / градиента (domain/paint/PaintRefusal); пишется GL-потоком до ответа. */
    @Volatile var lastPaintRefusal: Int = 0
        private set

    /** Превью кисти w x h (см. RenderNative.brushPreview); callback ИЗ GL-потока. */
    fun brushPreview(
        mode: Int, r: Float, g: Float, b: Float, shape: Int, hardness: Float, grainKind: Int, grainMode: Int,
        grainScale: Float, grainContrast: Float, roundness: Float, curve: Int, grain: ByteArray?, dabs: FloatArray, count: Int, w: Int, h: Int,
        gpu: com.vibetoon.domain.paint.BrushGpu.Gpu? = null, callback: (ByteArray?) -> Unit
    ) {
        queueEvent { vtRenderer.stageBrushExt(gpu); callback(vtRenderer.brushPreview(mode, r, g, b, shape, hardness, grainKind, grainMode, grainScale, grainContrast, roundness, curve, grain, dabs, count, w, h)) }
    }

    /** 0.3.2: песочница конструктора (см. RenderNative.brushSandbox); callback ИЗ GL-потока. */
    fun brushSandbox(
        mode: Int, r: Float, g: Float, b: Float, shape: Int, hardness: Float, grainKind: Int, grainMode: Int,
        grainScale: Float, grainContrast: Float, roundness: Float, curve: Int, grain: ByteArray?, dabs: FloatArray, count: Int,
        starts: IntArray?, opacity: Float, w: Int, h: Int, gpu: com.vibetoon.domain.paint.BrushGpu.Gpu? = null, callback: (ByteArray?) -> Unit
    ) {
        queueEvent { vtRenderer.stageBrushExt(gpu); callback(vtRenderer.brushSandbox(mode, r, g, b, shape, hardness, grainKind, grainMode, grainScale, grainContrast, roundness, curve, grain, dabs, count, starts, opacity, w, h)) }
    }

    /** 0.3.3: живой мазок песочницы (см. RenderNative.brushSandboxLive); callback ИЗ GL-потока: rect и пиксели прямоугольника. */
    fun brushSandboxLive(
        mode: Int, r: Float, g: Float, b: Float, shape: Int, hardness: Float, grainKind: Int, grainMode: Int,
        grainScale: Float, grainContrast: Float, roundness: Float, curve: Int, grain: ByteArray?, dabs: FloatArray, count: Int,
        flags: Int, opacity: Float, w: Int, h: Int, gpu: com.vibetoon.domain.paint.BrushGpu.Gpu? = null, callback: (IntArray, ByteArray?) -> Unit
    ) {
        queueEvent {
            vtRenderer.stageBrushExt(gpu)
            val rect = IntArray(4)
            val px = vtRenderer.brushSandboxLive(mode, r, g, b, shape, hardness, grainKind, grainMode, grainScale, grainContrast, roundness, curve, grain, dabs, count, flags, opacity, w, h, rect)
            callback(rect, px)
        }
    }

    /**
     * 0.4.4: маска выделения для следующих штрихов (ставится в очередь GL перед paintBegin). [clip] null - маски нет.
     */
    fun paintClip(layerId: Int, clip: com.vibetoon.domain.raster.SelectionClip.Gpu?) {
        queueEvent {
            if (clip == null) vtRenderer.paintClip(layerId, 0L, 0, 0, null, null)
            else vtRenderer.paintClip(layerId, clip.key, clip.w, clip.h, clip.bounds, clip.coverage)
        }
    }

    /**
     * Пакет штампов (DabStroker.STRIDE float на штамп); превью запекается в слой. 0.4.5: штампы копятся в [dabBatch] и
     * уходят в native одной задачей на кадр GL (одно запекание и одни mip-уровни вместо запекания на каждую точку пера).
     */
    fun paintDabs(dabs: FloatArray, count: Int) {
        if (dabBatch.add(dabs, count)) {
            queueEvent { flushDabs() }
            requestRender()
        }
    }

    private val dabBatch = com.vibetoon.domain.paint.DabBatch()

    /** Только GL-поток: накопленные штампы - в native одним пакетом (перед концом/отменой штриха - обязательно). */
    private fun flushDabs() {
        val d = dabBatch.take() ?: return
        vtRenderer.paintDabs(d, d.size / com.vibetoon.domain.paint.DabStroker.STRIDE)
    }

    /** Конец штриха; [callback] получает пиксели "до" и "после" (см. RenderNative.paintEnd) ИЗ GL-потока. */
    fun paintEnd(commit: Boolean, callback: (ByteArray?) -> Unit) {
        queueEvent { flushDabs(); callback(vtRenderer.paintEnd(commit)); requestRender() }
    }

    /**
     * Конец штриха без остановки рендера: чтение "до"/"после" идёт через PBO, результат приходит в [callback] ИЗ GL-потока,
     * когда GPU закончит (обычно через 1-3 кадра). Если асинхронное чтение недоступно, работает прежний синхронный путь.
     */
    fun paintEndSoft(layerId: Int, callback: (ByteArray?) -> Unit) {
        queueEvent {
            flushDabs()
            if (!vtRenderer.paintEndAsync(layerId)) { paintReady(callback, vtRenderer.paintEnd(true)); requestRender(); return@queueEvent }
            paintReads.enqueueAsync(callback)
            pumpPaintReads()
        }
    }

    /** One GL queue operation: failed gradients are cancelled, never committed without history. */
    fun paintGradientEnd(layerId: Int, geometry: FloatArray, callback: (ByteArray?) -> Unit) {
        queueEvent {
            flushDabs()
            if (!vtRenderer.paintGradient(layerId, geometry)) {
                lastPaintRefusal = vtRenderer.paintRefusal()   // 0.6.0
                vtRenderer.paintEnd(false); paintReady(callback, null); requestRender(); return@queueEvent
            }
            if (!vtRenderer.paintEndAsync(layerId)) { paintReady(callback, vtRenderer.paintEnd(true)); requestRender(); return@queueEvent }
            paintReads.enqueueAsync(callback)
            pumpPaintReads()
            requestRender()
        }
    }

    /**
     * Спринт 65: ответы GL на концы штрихов связаны с получателями очередью ([com.vibetoon.domain.paint.ReadbackFifo]).
     * Раньше у каждого штриха был свой цикл опроса, и голову native-очереди забирал тот, кто спросил первым: при двух
     * быстрых штрихах второй получал пиксели первого. Один цикл опроса; синхронный конец штриха ждёт ранние. Только GL-поток.
     */
    private val paintReads = com.vibetoon.domain.paint.ReadbackFifo<ByteArray>()
    private var paintPollScheduled = false

    private fun paintReady(callback: (ByteArray?) -> Unit, value: ByteArray?) {
        paintReads.enqueueReady(callback, value).forEach { it() }
    }

    private fun pumpPaintReads() {
        while (paintReads.awaitingNative()) {
            val r = vtRenderer.paintPoll()
            if (r != null && r.isEmpty()) {   // GPU ещё читает: следующий опрос через 6 мс (один на все штрихи)
                if (!paintPollScheduled) {
                    paintPollScheduled = true
                    postDelayed({ queueEvent { paintPollScheduled = false; pumpPaintReads() } }, 6)
                }
                return
            }
            paintReads.deliver(r).forEach { it() }
            requestRender()
        }
    }

    /** Undo/Redo: перезапись прямоугольника слоя; [callback] из GL-потока. */
    fun paintRestore(layerId: Int, x: Int, y: Int, w: Int, h: Int, data: ByteArray, callback: (Boolean) -> Unit = {}) {
        queueEvent { callback(vtRenderer.paintRestore(layerId, x, y, w, h, data)); requestRender() }
    }

    /** 0.8.2: начало живого показа кисти деформации (LivePatchPolicy); [callback] из GL-потока. */
    fun livePatchBegin(layerId: Int, callback: (Boolean) -> Unit) {
        queueEvent { callback(try { vtRenderer.livePatchBegin(layerId) } catch (_: Throwable) { false }) }
    }

    /**
     * 0.8.2: участок мазка деформации в уровень 0 слоя (без mip-уровней); [data] нельзя менять до [callback] (из GL-потока,
     * перед ближайшим кадром) - так показ идёт не чаще кадра: следующий участок готовится, пока этот рисуется.
     */
    fun livePatch(layerId: Int, x: Int, y: Int, w: Int, h: Int, data: ByteArray, callback: (Boolean) -> Unit) {
        queueEvent { val ok = try { vtRenderer.livePatch(layerId, x, y, w, h, data) } catch (_: Throwable) { false }; callback(ok); requestRender() }
    }

    /** 0.8.2: конец живого показа; [rebuild] = false - mip-уровни соберёт следующий paintRestore (запись мазка). */
    fun livePatchEnd(layerId: Int, rebuild: Boolean) {
        queueEvent { try { vtRenderer.livePatchEnd(layerId, rebuild) } catch (_: Throwable) { }; requestRender() }
    }

    /** Запрос нельзя объявлять отменённым после начала выполнения на GL. */
    fun paintRestoreChecked(layerId: Int, x: Int, y: Int, w: Int, h: Int, data: ByteArray, callback: (Boolean) -> Unit): com.vibetoon.domain.raster.QueuedGlRequest {
        val request = com.vibetoon.domain.raster.QueuedGlRequest()
        queueEvent {
            if (request.tryStart()) {
                val ok = try { vtRenderer.paintRestore(layerId, x, y, w, h, data) } catch (_: Throwable) { false }
                request.finish(); callback(ok); requestRender()
            }
        }
        requestRender()
        return request
    }

    /** Снимок кадра холста w x h (RGBA premultiplied, строка 0 - низ); [callback] из GL-потока. */
    fun capture(scene: SceneData?, width: Int, height: Int, transparent: Boolean, background: Int, flags: Int = 0, callback: (ByteArray?) -> Unit) {
        if (mustPark()) { callback(null); return }
        queueEvent {
            // спринт 41: в фоне (идёт служба импорта/экспорта) снимок делается во внеэкранном контексте
            if (mustPark() || (surfacePaused && !ensureBackgroundCurrent())) { callback(null); return@queueEvent }
            if (!surfacePaused) rememberEgl()
            callback(vtRenderer.capture(scene, width, height, transparent, background, flags)); requestRender()
        }
    }

    /** Пакет 29: снимок в текстуру [id] в GL-потоке; результат (1/0/-1/-2) придёт в callback ИЗ GL-потока. */
    fun captureToTexture(scene: SceneData, id: Int, width: Int, height: Int, transparent: Boolean, background: Int, flags: Int, callback: (Int) -> Unit) {
        if (surfacePaused) { callback(-1); return }
        queueEvent {
            if (surfacePaused) { callback(-1); return@queueEvent }
            callback(vtRenderer.captureToTexture(scene, id, width, height, transparent, background, flags)); requestRender()
        }
    }

    /** Hit-test выполняется в GL-потоке; результат придёт в callback ИЗ GL-потока. */
    fun hitTest(x: Float, y: Float, callback: (Int) -> Unit) {
        queueEvent { callback(vtRenderer.hitTest(x, y)) }
    }

    /**
     * Запускает экспорт MP4: по задаче GL-потока на кадр (пакет 27). Между кадрами поток свободен: пауза приложения
     * останавливает экспорт на текущем кадре, возврат продолжает его. [onProgress] и [onDone] вызываются из GL-потока.
     */
    fun exportVideo(
        spec: ExportSpec, background: Int, sceneAt: (Int) -> SceneData,
        onProgress: (Int) -> Unit, cancel: java.util.concurrent.atomic.AtomicBoolean, onDone: (Result<Unit>) -> Unit
    ) {
        exportActive = true
        // спринт 56: итог доставляется ровно один раз - из GL-потока (готово/ошибка/отмена) или при закрытии вида
        val delivered = java.util.concurrent.atomic.AtomicBoolean(false)
        val deliver: (Result<Unit>) -> Unit = { r -> if (delivered.compareAndSet(false, true)) onDone(r) }
        exportAbandon = {
            if (!delivered.get()) {
                cancel.set(true)   // если GL-поток ещё жив, ближайшая задача освободит кодек
                exportActive = false
                deliver(Result.failure(com.vibetoon.domain.export.ExportInterrupted(com.vibetoon.domain.export.ExportOutcome.REASON_VIEW_CLOSED)))
            }
        }
        queueEvent {
            if (!surfacePaused) rememberEgl()   // спринт 41: контекст для продолжения в фоне
            vtRenderer.startExport(spec, background, sceneAt, onProgress, cancel, { exportInterrupted() }) { r ->
                exportActive = false
                exportAbandon = null
                setParked(false)
                deliver(r)
                super.requestRender()   // кадр редактора после экспорта
            }
            exportTask()
        }
    }

    /** Спринт 56: закрытие вида посреди экспорта (вызывается до остановки GL-потока): итог «прерван», без GL-вызовов. */
    @Volatile private var exportAbandon: (() -> Unit)? = null

    /** Спринт 56: цепочка экспорта запаркована/снова идёт - для подписи «ждёт» в уведомлении. Вызывается из любого потока. */
    var onExportParked: ((Boolean) -> Unit)? = null
    @Volatile private var parkedReported = false

    private fun setParked(on: Boolean) {
        if (parkedReported == on) return
        parkedReported = on
        onExportParked?.invoke(on)
    }

    /** Кадр экспорта сейчас сделать нельзя: переход состояния или фон без внеэкранного контекста. */
    private fun exportInterrupted(): Boolean =
        mustPark() || (surfacePaused && android.opengl.EGL14.eglGetCurrentContext() == android.opengl.EGL14.EGL_NO_CONTEXT)

    /**
     * Одна задача экспорта (GL-поток); ставит следующую или паркует цепочку. Спринт 41: в фоне при работающей службе
     * цепочка не паркуется, а идёт во внеэкранном контексте; паркуется только на время переходов состояния.
     */
    private fun exportTask() {
        var park = mustPark()
        if (!park && surfacePaused && !ensureBackgroundCurrent()) park = true
        if (vtRenderer.exportStep(park)) { if (parkedReported) setParked(false); queueEvent { exportTask() }; return }
        if (!vtRenderer.exportRunning) return
        // Задача ничего не сделала (пауза/переход): ждём конца перехода или возврата; если он уже прошёл - продолжаем.
        val resumeNow = synchronized(exportLock) {
            if (mustParkLocked() || (surfacePaused && backgroundUnavailable)) { exportParked = true; false } else true
        }
        // спринт 56: запаркованный в фоне экспорт (нет внеэкранного контекста) - уведомление подписывает «ждёт»
        setParked(!resumeNow && surfacePaused)
        if (resumeNow) queueEvent { exportTask() }
    }

    /** Спринт 41: служба фоновой работы запущена/остановлена - запаркованный в фоне экспорт продолжается или ждёт. */
    fun backgroundWorkChanged() {
        val kick = synchronized(exportLock) { if (exportParked && !mustParkLocked()) { exportParked = false; true } else false }
        if (kick) queueEvent { exportTask() }
    }

    /** Отмена экспорта, пока цепочка запаркована (приложение свёрнуто): одна задача освободит кодек. */
    fun kickExport() {
        val kick = synchronized(exportLock) { exportParked.also { exportParked = false } }
        if (kick) queueEvent { exportTask() }
    }

    /** Удаляет текстуры форм символов в GL-потоке. */
    fun dropTextures(ids: IntArray) {
        if (ids.isEmpty()) return
        queueEvent { vtRenderer.dropTextures(ids) }
    }

    /** Освобождает нативные GL-объекты в GL-потоке. */
    fun releaseNative() {
        // спринт 56: вид закрывается посреди экспорта - GL-поток сейчас остановится, и цепочка кадров не продолжится.
        // Раньше экспорт молча пропадал: окно и уведомление навсегда оставались на прежнем проценте.
        exportAbandon?.invoke()
        exportAbandon = null
        vtRenderer.deactivate()
        queueEvent { vtRenderer.release() }
    }
}

/** Доступ к текущему GL-виду из ViewModel (ставится при создании вида, снимается при release). */
object RenderHost {
    @Volatile
    var view: VtGLSurfaceView? = null

    /** 0.4.0: барьер показа сцены кадра вместе с его рисунками; переживает пересоздание вида. */
    val presentFence = com.vibetoon.domain.render.ScenePresentFence().apply { onSettled = { view?.requestRender() } }

    /** Спринт 42: последняя видимая область холста (x, y, w, h) - переживает пересоздание вида. */
    @Volatile
    var viewRect: FloatArray? = null
        private set

    fun setViewRect(x: Float, y: Float, w: Float, h: Float, moving: Boolean) {
        viewRect = floatArrayOf(x, y, w, h, if (moving) 1f else 0f)
        view?.setViewRect(x, y, w, h, moving)
    }

    /** Вид получил размер (создан/повёрнут): применить последнюю область. */
    fun reapply(v: VtGLSurfaceView) {
        val r = viewRect ?: return
        if (r.size >= 5) v.setViewRect(r[0], r[1], r[2], r[3], r[4] > 0f)
    }
}
