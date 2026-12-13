package com.shakhbat.paint

import android.content.Context
import com.mersam.util.JObj
import com.mersam.util.Json
import com.shakhbat.dcp.Critic
import com.shakhbat.dcp.Doc
import com.shakhbat.dcp.Op
import com.shakhbat.dcp.scanlines
import com.shakhbat.dcp.Raster
import com.shakhbat.dcp.Runner
import com.shakhbat.dcp.Validator
import com.vibetoon.ui.MainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.io.File

/**
 * منفذ بروتوكول أوامر الرسم (DCP) على المحرك الحقيقي: شخبط يرسم ضربة وراء ضربة بأدوات المحرك نفسها
 * (فرشاة، ممحاة، تلوين بالحبل، طبقات) وبإحداثيات اللوحة. كل مستند يمر على [Validator] قبل التنفيذ،
 * والنموذج ما ينفذ كود حر أبداً: بس أوامر منظمة يتحقق منها المحرك.
 * إيقاف/استكمال/تراجع/إلغاء حقيقية عبر [Runner]. بعد كل مجموعة نقطة حفظ بملف جانبي للمشروع، فإذا انغلق
 * التطبيق يكمل الرسم من آخر أمر ناجح. بالنهاية الناقد يقارن لقطة اللوحة بالخطة ويكول المشاكل بصراحة.
 */
object LivePainter {
    /** مهمة تنتظر فتح المشروع. [projectId] = null: مشروع جديد؛ غيره: تصحيح أو استكمال على مشروع موجود. */
    class Pending(
        val doc: Doc, val title: String, val kind: String = "drawing", val origin: String = "studio",
        val projectId: String? = null, val snapshot: String? = null, val specJson: String? = null,
        val background: Int = -1, val workId: String? = null,
        /** للتصحيح الموضعي: طبقات المحرك الموجودة أصلاً بالمشروع (مفتاح البروتوكول ← معرف الطبقة). */
        val layers: Map<String, Int> = emptyMap(),
        /** المستند الكامل الذي يُحفظ بعد التصحيح (حتى التصحيح الجاي يبني عليه). */
        val fullDoc: Doc? = null,
        /** مهمة من الوكيل الفنان: المراجعة تفحص بس الأجزاء التي رسمها هذا الدور. */
        val agent: Boolean = false,
    )

    @Volatile var pending: Pending? = null
    /** المشروع الذي رسم فيه شخبط آخر مرة (الخروج منه يرجع للمحادثة). */
    @Volatile var lastProject: String? = null

    /** نتيجة آخر تنفيذ (للوكيل حتى يعرف شنو صار فعلاً قبل ما يكمل). */
    data class Result(val state: String, val done: Int, val total: Int, val failed: Int, val review: String?, val projectId: String?)
    @Volatile var runs = 0; private set
    @Volatile var lastResult: Result? = null; private set
    /** آخر لقطة للوحة (PNG صغيرة). ما تطلع من الجهاز إلا إذا المستخدم فعّل «إرسال لقطة اللوحة للنموذج». */
    @Volatile var lastPng: ByteArray? = null; private set

    data class Progress(
        val title: String, val stage: String, val done: Int, val total: Int, val finished: Boolean = false, val error: String? = null,
        val paused: Boolean = false, val review: String? = null, val log: List<String> = emptyList(),
    )

    private val _progress = MutableStateFlow<Progress?>(null)
    val progress: StateFlow<Progress?> = _progress

    @Volatile private var runner: Runner? = null
    @Volatile private var undoRequests = 0
    @Volatile private var groupUndo = false
    private var title = ""

    fun pause() { runner?.pause(); publish(); android.util.Log.i("MERSAM", "dcp control pause at=${runner?.cursor}") }
    fun resume() { runner?.resume(); publish(); android.util.Log.i("MERSAM", "dcp control resume at=${runner?.cursor}") }
    fun cancel() { runner?.cancel(); publish(); android.util.Log.i("MERSAM", "dcp control cancel at=${runner?.cursor}") }
    fun undo() { undoRequests++; android.util.Log.i("MERSAM", "dcp control undo") }
    fun undoGroup() { groupUndo = true }
    /** توافق: زر «إيقاف» القديم = إلغاء آمن (الرسم المنجز يبقى محفوظ). */
    fun requestStop() = cancel()
    fun dismiss() { _progress.value = null }
    val active: Boolean get() = runner?.state.let { it == Runner.State.RUNNING || it == Runner.State.PAUSED }
    val paused: Boolean get() = runner?.state == Runner.State.PAUSED

    /** سرعة الرسم: 1 متوسطة (الافتراضي، الأولوية للدقة)، 0.5 بطيئة، 2 سريعة. */
    @Volatile var speed: Float = 1f

    private fun publish(stage: String? = null, error: String? = null, review: String? = null, finished: Boolean = false) {
        val r = runner ?: return
        _progress.value = Progress(title, stage ?: r.currentGroup?.label ?: "", r.cursor, r.total, finished, error,
            paused = r.state == Runner.State.PAUSED, review = review, log = r.log.takeLast(6))
    }

    // ------------------------------------------------------------ نقاط الاستكمال (ملف جانبي لكل مشروع)

    fun sideFile(c: Context, projectId: String) = File(c.filesDir, "shakhbat/paint/$projectId.json").also { it.parentFile?.mkdirs() }

    class Side(val doc: Doc, val snapshot: String, val title: String, val kind: String, val specJson: String?, val workId: String?) {
        val finished get() = runCatching { JObj(Json.parse(snapshot) as Map<String, Any?>).str("state") == "DONE" }.getOrDefault(false)
    }

    @Suppress("UNCHECKED_CAST")
    fun loadSide(c: Context, projectId: String): Side? = runCatching {
        val f = sideFile(c, projectId)
        if (!f.isFile) return null
        val o = JObj(Json.parse(f.readText()) as Map<String, Any?>)
        Side(Doc.parse(o.str("doc")), o.str("snap"), o.str("title"), o.str("kind", "drawing"), o.strOrNull("spec"), o.strOrNull("work"))
    }.getOrNull()

    private fun saveSide(c: Context, projectId: String, job: Pending, r: Runner) {
        val f = sideFile(c, projectId)
        if (job.fullDoc != null) {
            // تصحيح: نحفظ المستند الكامل الجديد كأنه منتهي، ويا خريطة الطبقات، بس إذا التصحيح خلص
            if (r.state != Runner.State.DONE) return
            val all = Runner(job.fullDoc).also { it.layerIds.putAll(r.layerIds) }
            val snap = Json.write(mapOf("task" to job.fullDoc.taskId, "revision" to job.fullDoc.revision, "cursor" to job.fullDoc.ops.size,
                "state" to "DONE", "failed" to r.failed, "layers" to all.layerIds, "ok" to job.fullDoc.ops.map { it.seq }))
            File(f.path + ".tmp").also { it.writeText(Json.write(mapOf("doc" to job.fullDoc.toJson(), "snap" to snap, "title" to job.title,
                "kind" to job.kind, "spec" to job.specJson, "work" to job.workId))) }.renameTo(f)
            return
        }
        val tmp = File(f.path + ".tmp")
        tmp.writeText(Json.write(mapOf("doc" to r.doc.toJson(), "snap" to r.snapshot(), "title" to job.title, "kind" to job.kind,
            "spec" to job.specJson, "work" to job.workId)))
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }

    /** خريطة طبقات المحرك لمشروع رسمه شخبط (للتصحيح الموضعي). */
    @Suppress("UNCHECKED_CAST")
    fun layersOf(side: Side): Map<String, Int> = runCatching {
        (JObj(Json.parse(side.snapshot) as Map<String, Any?>).obj("layers")?.m ?: emptyMap()).mapNotNull { (k, v) -> (v as? Number)?.let { k to it.toInt() } }.toMap()
    }.getOrDefault(emptyMap())

    /** مهمة استكمال لمشروع رسمه شخبط وتوقف بالنص، أو null. */
    fun resumeJob(c: Context, projectId: String): Pending? {
        val s = loadSide(c, projectId) ?: return null
        if (s.finished) return null
        return Pending(s.doc, s.title, s.kind, "resume", projectId, s.snapshot, s.specJson, workId = s.workId)
    }

    // ------------------------------------------------------------ التنفيذ

    /** ينفذ المهمة على المشروع المفتوح [projectId]. يُستدعى من خيط الواجهة. */
    suspend fun run(c: Context, vm: MainViewModel, job: Pending, projectId: String) {
        title = job.title
        undoRequests = 0; groupUndo = false
        val problems = Validator.check(job.doc, (job.snapshot?.let { snapLayers(it) } ?: emptySet()) + job.layers.keys)
        if (problems.isNotEmpty()) {
            runner = null
            _progress.value = Progress(job.title, "رفض", 0, job.doc.ops.size, finished = true,
                error = "أوامر الرسم ما عبرت الفحص: " + problems.take(3).joinToString("؛ ") { it.ar })
            lastResult = Result("REJECTED", 0, job.doc.ops.size, job.doc.ops.size, problems.take(3).joinToString("؛ ") { it.ar }, projectId); runs++
            return
        }
        val r = job.snapshot?.let { runCatching { Runner.restore(job.doc, it) }.getOrNull() } ?: Runner(job.doc).also { it.layerIds.putAll(job.layers) }
        runner = r
        lastProject = projectId
        android.util.Log.i("MERSAM", "dcp start project=$projectId total=${r.total} known=${job.layers.size}")
        val works = com.shakhbat.data.Works.get(c)
        runCatching { works.startedPainting(job, projectId) }
        try {
            publish("تجهيز اللوحة")
            val canvas = withTimeoutOrNull(20_000) { while (vm.scriptCanvas() == null) delay(100); vm.scriptCanvas() }
                ?: throw IllegalStateException("اللوحة لم تجهز")
            val sx = canvas.first / job.doc.width.toFloat()
            val sy = canvas.second / job.doc.height.toFloat()
            val k = minOf(sx, sy)

            suspend fun ready(ms: Long) = withTimeoutOrNull(ms) { while (vm.scriptCurrentLayer() == null || !vm.scriptLayerReady()) delay(50); true } == true
            suspend fun idle() { withTimeoutOrNull(8_000) { while (vm.scriptBusy()) delay(16) } }

            // آخر فرشاة مطلوبة، حتى نرجعها بعد بديل التعبئة الصغيرة
            var lastBrush: Op.Brush? = null
            // الجزء الذي نرسم عليه هسه (حتى إذا الإطار الجديد صار طبقة رسم جديدة نربطها بنفس الجزء)
            var curKey: String? = null

            /** المحرك يرفض تعبئة القطع الصغيرة كلش (أذن، إصبع)؛ نلونها بفرشاة بخطوط أفقية داخل الشكل نفسه. */
            suspend fun dabFill(op: Op.Lasso): Boolean {
                val ys = scanlines(op.poly)
                if (ys.isEmpty()) return false
                val (col, opa) = opaque(op.color, op.opacity)
                vm.scriptBrush(col, ys.first().third * k, opa, 1f, 0f)
                var ok = true
                for ((y, xs, _) in ys) {
                    var i = 0
                    while (i + 1 < xs.size) {
                        idle()
                        if (vm.scriptDown(xs[i] * sx, y * sy, 1f)) { vm.scriptMove(xs[i + 1] * sx, y * sy, 1f); vm.scriptUp() } else ok = false
                        i += 2
                    }
                }
                idle()
                lastBrush?.let { b -> val (bc, bo) = opaque(b.color, b.opacity)
                    if (b.tool == "eraser") vm.scriptEraser(b.size * k, b.hardness) else vm.scriptBrush(bc, b.size * k, bo, b.hardness, 0.25f) }
                return ok
            }

            suspend fun exec(op: Op): Pair<Boolean, Int?> = when (op) {
                is Op.NewLayer -> {
                    ready(15_000)
                    val before = vm.scriptCurrentLayer()
                    vm.scriptNewLayer(op.label)
                    withTimeoutOrNull(10_000) { while (vm.scriptCurrentLayer() == before) delay(50) }
                    if (ready(15_000)) { curKey = op.key; true to vm.scriptCurrentLayer() } else false to null
                }
                is Op.UseLayer -> { val id = r.layerIds[op.key]; curKey = op.key; (id != null && vm.scriptUseLayer(id) && ready(10_000)) to null }
                is Op.SetVisible -> { val id = r.layerIds[op.key]; if (id != null) { vm.scriptSetVisible(id, op.visible); true to null } else false to null }
                is Op.ClearLayer -> { val id = r.layerIds[op.key]; idle(); val ok = id != null && vm.scriptClearLayer(id); idle(); ok to null }
                is Op.Brush -> {
                    // المحرك يقرأ الشفافية من «opacity» بس ويتجاهل ألفا اللون؛ نطويها بالشفافية حتى الظل الشفاف ما يطلع أسود
                    val (col, opa) = opaque(op.color, op.opacity)
                    lastBrush = op
                    if (op.tool == "eraser") vm.scriptEraser(op.size * k, op.hardness)
                    else vm.scriptBrush(col, op.size * k, opa, op.hardness, 0.25f)
                    true to null
                }
                is Op.Stroke -> {
                    idle()
                    val p = op.pts
                    if (vm.scriptPlaying()) vm.pause()
                    var ok = vm.scriptDown(p[0].x * sx, p[0].y * sy, p[0].p)
                    // بعد إطار جديد الطبقة تتحمل شوية متأخرة: نستنى ونعيد ثلاث مرات قبل ما نعتبرها مرفوضة
                    var tries = 0
                    while (!ok && tries < 3) { tries++; delay(250L * tries); ready(8_000); idle(); ok = vm.scriptDown(p[0].x * sx, p[0].y * sy, p[0].p) }
                    if (ok) {
                        // سرعة يد طبيعية: دفعات صغيرة من النقاط بكل إطار
                        val batch = (3 * speed).toInt().coerceAtLeast(1)
                        for (i in 1 until p.size) {
                            vm.scriptMove(p[i].x * sx, p[i].y * sy, p[i].p)
                            if (i % batch == 0) delay(16)
                        }
                        vm.scriptUp()
                    }
                    ok to null
                }
                is Op.Lasso -> {
                    idle()
                    val pts = FloatArray(op.poly.size) { i -> if (i % 2 == 0) op.poly[i] * sx else op.poly[i] * sy }
                    val (col, opa) = opaque(op.color, op.opacity)
                    // التعبئة غير متزامنة: نستنى نتيجتها الحقيقية، وإذا المحرك ألغاها (طبقة جديدة بعدها ما تحملت مثلاً) نعيد مرتين
                    suspend fun fill(): Boolean {
                        if (!vm.scriptLassoFill(pts, col, opa)) { ready(3_000); idle(); if (!vm.scriptLassoFill(pts, col, opa)) return false }
                        idle()
                        withTimeoutOrNull(8_000) { while (vm.scriptFillResult == null) delay(16) }
                        return vm.scriptFillResult == true
                    }
                    var ok = fill()
                    var tries = 0
                    while (!ok && tries < 2) { tries++; delay(300); ready(5_000); idle(); ok = fill() }
                    if (!ok) ok = dabFill(op)
                    delay((50 / speed).toLong())
                    ok to null
                }
                is Op.Frame -> {
                    idle()
                    if (vm.scriptPlaying()) vm.pause()
                    var ok = true
                    if (op.action == "new") {
                        val before = vm.scriptFrame(); val layerBefore = vm.scriptCurrentLayer()
                        vm.scriptAddFrame(); idle()
                        // المحرك إما يضيف خانة إطار بنفس الطبقة (يتحرك رأس التشغيل) أو، بطبقات الرسوم، طبقة رسم جديدة بعدها
                        ok = withTimeoutOrNull(8_000) { while (vm.scriptFrame() == before && vm.scriptCurrentLayer() == layerBefore) delay(50); true } == true
                        idle(); ready(8_000)
                        val now = vm.scriptCurrentLayer()
                        if (now != null && now != layerBefore) curKey?.let { r.layerIds[it] = now }
                        android.util.Log.i("MERSAM", "dcp frame new ok=$ok frame=$before->${vm.scriptFrame()} layer=$layerBefore->$now key=$curKey")
                    } else { vm.scriptGoFrame(op.index); idle(); ready(8_000) }
                    ok to null
                }
                is Op.Checkpoint -> { idle(); withContext(Dispatchers.IO) { saveSide(c, projectId, job, r) }; true to null }
            }

            if (r.state == Runner.State.READY) r.start()
            publish()
            while (true) {
                while (undoRequests > 0) {
                    undoRequests--
                    val u = r.undoLast() ?: break
                    idle(); repeat(u.second) { vm.scriptUndo() }; idle()
                    if (r.state == Runner.State.RUNNING) r.pause()
                    publish("تراجعت خطوة")
                }
                if (groupUndo) {
                    groupUndo = false
                    if (r.state == Runner.State.RUNNING) r.pause()
                    r.undoGroup()?.let { key -> r.layerIds[key]?.let { id -> idle(); vm.scriptClearLayer(id); idle() } }
                    publish("تراجعت عن المرحلة كلها")
                }
                when (r.state) {
                    Runner.State.PAUSED, Runner.State.READY -> { delay(120); continue }
                    Runner.State.CANCELLED, Runner.State.DONE, Runner.State.FAILED -> break
                    Runner.State.RUNNING -> Unit
                }
                val op = r.next() ?: continue
                val (ok, layerId) = try { exec(op) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { false to null }
                if (!ok) android.util.Log.w("MERSAM", "dcp op rejected seq=${op.seq} op=${op.code} group=${op.group}")
                r.done(op, ok, layerId, error = if (ok) null else "المحرك رفض ${op.code}")
                if (op !is Op.Brush) publish()
                // نفسح المجال لخيط الواجهة بين الأوامر حتى اللمس يبقى سريع (بدون تعليق) بالرسمات الطويلة
                kotlinx.coroutines.yield()
            }
            idle()
            withContext(Dispatchers.IO) { saveSide(c, projectId, job, r) }
            // نرجع للفرشاة (قلم 8) حتى ما يبقى إطار أداة التحويل فوق آخر جزء مرسوم
            runCatching { vm.scriptBrush(0xFF1A1A1A.toInt(), 8f, 1f, 0.9f, 0.25f) }
            runCatching { vm.scriptDeselect() }

            var review: String? = null
            var reviewOk = true
            if (r.state == Runner.State.DONE) {
                publish("أراجع الرسمة")
                val bmp = vm.scriptSnapshot(360)
                if (bmp != null) {
                    // المراجعة وحفظ المصغرة ثقيلة: برة خيط الواجهة حتى ما يعلق التطبيق (ANR) بالرسمات الكبيرة
                    val rev = withContext(Dispatchers.Default) {
                        val px = IntArray(bmp.width * bmp.height)
                        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                        runCatching { Critic.review(job.doc, Raster(bmp.width, bmp.height, px), paperOf(px)) }.getOrNull()
                    }
                    val frames = job.doc.ops.count { it is Op.Frame }
                    // الوكيل: الدور يرسم جزء من الرسمة، فـ«رسم خارج الخطة» هنا يعني بس الأجزاء القديمة؛ والتحريك اللقطة تبين آخر إطار بس
                    val shown = when {
                        rev == null -> null
                        job.agent && frames > 0 -> null
                        job.agent -> rev.copy(issues = rev.issues.filter { it.kind != "extra" })
                        else -> rev
                    }
                    review = if (job.agent && frames > 0) "رسمت ${frames + 1} إطارات؛ شغّل المعاينة حتى تشوف الحركة" else shown?.summaryAr()
                    reviewOk = shown?.ok ?: true
                    lastPng = withContext(Dispatchers.Default) { runCatching { java.io.ByteArrayOutputStream().also { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray() }.getOrNull() }
                    withContext(Dispatchers.IO) { runCatching { works.finishedPainting(job, projectId, bmp, review, r.failed) } }
                    bmp.recycle()
                } else withContext(Dispatchers.IO) { runCatching { works.finishedPainting(job, projectId, null, null, r.failed) } }
            }
            val bad = r.failed > r.total / 10
            val stage = when (r.state) {
                Runner.State.CANCELLED -> "انلغى (المرسوم محفوظ)"
                Runner.State.FAILED -> "فشل"
                Runner.State.DONE -> if (bad) "خلص ويا أخطاء" else if (reviewOk) "خلص الرسم" else "خلص، بس المراجعة لكت ملاحظات"
                else -> "توقف"
            }
            publish(stage, review = review, finished = true, error = when {
                r.state == Runner.State.FAILED -> r.lastError ?: "أمر طبقة فشل"
                bad -> "المحرك رفض ${r.failed} من ${r.total} أمر. الرسمة محفوظة؛ تكدر تكمل بإيدك أو تطلب تصحيح."
                else -> null
            })
            lastResult = Result(r.state.name, r.cursor, r.total, r.failed, review, projectId); runs++
            android.util.Log.i("MERSAM", "dcp finished state=${r.state} done=${r.cursor}/${r.total} failed=${r.failed} layers=${r.layerIds.size} review=${review?.take(120)}")
        } catch (e: kotlinx.coroutines.CancellationException) {
            runCatching { r.pause(); saveSide(c, projectId, job, r) }
            lastResult = Result("PAUSED", r.cursor, r.total, r.failed, null, projectId); runs++
            throw e
        } catch (e: Throwable) {
            runCatching { saveSide(c, projectId, job, r) }
            _progress.value = Progress(job.title, "فشل", r.cursor, r.total, finished = true, error = e.message ?: e.javaClass.simpleName)
            lastResult = Result("FAILED", r.cursor, r.total, r.failed, e.message, projectId); runs++
            android.util.Log.e("MERSAM", "dcp failed", e)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun snapLayers(snap: String): Set<String> =
        runCatching { JObj(Json.parse(snap) as Map<String, Any?>).obj("layers")?.m?.keys?.toSet() }.getOrNull() ?: emptySet()

    /** لون الورق = اللون الأكثر تكراراً باللقطة. */
    private fun paperOf(px: IntArray): Int {
        val counts = HashMap<Int, Int>()
        var i = 0
        while (i < px.size) { val c = px[i] or 0xFF000000.toInt(); counts[c] = (counts[c] ?: 0) + 1; i += 37 }
        return counts.maxByOrNull { it.value }?.key ?: -1
    }
}

/** يفتح المحرر (مشروع جديد أو الموجود) ويسلّمه مهمة الرسم. */
object LivePaintStarter {
    fun start(c: Context, job: LivePainter.Pending) {
        LivePainter.pending = job
        c.startActivity(android.content.Intent(c, com.vibetoon.MainActivity::class.java)
            .putExtra(com.vibetoon.MainActivity.EXTRA_PAINT, true)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** صورة إنتاج ثابتة (مسار مدير الإنتاج): نفس البروتوكول. */
    fun forProduction(c: Context, p: com.mersam.makari.Production) {
        val f = p.frames.firstOrNull() ?: return
        val scale = (1280f / p.output.width).coerceAtMost(1f)
        val fin = p.renderFrame(p.renderer(scale), f).picture
        val sketchOnly = p.output.level == com.mersam.art.Level.ROUGH || p.output.level == com.mersam.art.Level.CLEAN
        val rough = runCatching {
            val r = com.mersam.art.FrameRenderer(fin.width, fin.height, com.mersam.art.Level.ROUGH, overrides = p.locked)
            p.renderFrame(r, f).picture
        }.getOrNull()
        val doc = com.shakhbat.dcp.FromPlan.build(com.mersam.art.BrushPlan.of(fin, rough), "prod-" + p.id + "-" + System.currentTimeMillis(), p.id, sketchOnly)
        start(c, LivePainter.Pending(doc, p.story.title, kind = if (sketchOnly) "sketch" else "drawing", origin = "production",
            background = fin.background ?: -1))
    }

    /** طلب من محادثة شخبط: يبني المستند من مواصفة الرسم. */
    fun forArt(c: Context, spec: com.shakhbat.artist.ArtSpec, origin: String = "studio", w: Int = 1080, h: Int = 1080) {
        val id = "art-" + System.currentTimeMillis()
        val doc = com.shakhbat.artist.Painter.doc(spec, w, h, id, id)
        val kind = when (spec.style) {
            com.shakhbat.artist.Style.SKETCH -> "sketch"
            com.shakhbat.artist.Style.SHEET, com.shakhbat.artist.Style.EXPRESSIONS -> "character"
            com.shakhbat.artist.Style.BACKGROUND, com.shakhbat.artist.Style.SCENE -> "background"
            else -> "drawing"
        }
        start(c, LivePainter.Pending(doc, spec.title, kind, origin, specJson = com.shakhbat.artist.ArtSpecJson.write(spec)))
    }
}

/** يطوي ألفا اللون داخل الشفافية: المحرك يرسم اللون معتم دائماً ويطبق «opacity» وحدها. */
internal fun opaque(color: Int, opacity: Float): Pair<Int, Float> {
    val a = (color ushr 24) and 0xFF
    return (color or (0xFF shl 24)) to (opacity * a / 255f).coerceIn(0.05f, 1f)
}

