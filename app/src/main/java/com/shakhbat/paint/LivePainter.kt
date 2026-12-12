package com.shakhbat.paint

import com.mersam.art.BrushPlan
import com.vibetoon.ui.MainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeoutOrNull

/**
 * شخبط: أدومي يرسم داخل المحرك نفسه، ضربة ضربة وأنت تشوف.
 *  1) طبقة «سكتش»: خطوط بناء زرقاء خفيفة.
 *  2) طبقة «رسم»: تلوين كل جزء بأداة الحبل ثم تحبير خطه بالفرشاة بضغط متغير، من الخلف للأمام.
 *  3) إخفاء طبقة السكتش بالنهاية (تبقى موجودة ويمكن إظهارها).
 * كل الضربات أوامر فرشاة حقيقية بالمحرك: تنحفظ بالمشروع، وتنلغى بزر التراجع.
 */
object LivePainter {
    /** خطة تنتظر فتح المشروع الجديد بالمحرر. */
    @Volatile var pending: Pending? = null
    /** المشروع الذي رسم فيه أدومي آخر مرة (الخروج منه يرجع للمحادثة). */
    @Volatile var lastProject: String? = null

    class Pending(val plan: BrushPlan.Plan, val title: String, val hideSketch: Boolean = true)

    data class Progress(val title: String, val stage: String, val done: Int, val total: Int, val finished: Boolean = false, val error: String? = null)

    private val _progress = MutableStateFlow<Progress?>(null)
    val progress: StateFlow<Progress?> = _progress

    @Volatile private var stop = false
    fun requestStop() { stop = true }
    fun dismiss() { _progress.value = null }

    /** سرعة الرسم: 1 طبيعي، أكبر أسرع. نقاط الضربة الواحدة تنرسم دفعات صغيرة بين كل إطار وإطار. */
    var speed: Float = 1f

    /** ينفذ الخطة على المشروع المفتوح. يُستدعى من خيط الواجهة. */
    suspend fun run(vm: MainViewModel, job: Pending) {
        stop = false
        val plan = job.plan
        val total = plan.sketch.size + plan.ops.size
        var done = 0
        var failed = 0
        var lastLog = -1
        fun report(stage: String) {
            _progress.value = Progress(job.title, stage, done, total)
            val q = if (total == 0) 0 else done * 4 / total
            if (q != lastLog) { lastLog = q; android.util.Log.i("MERSAM", "livepaint progress $done/$total stage=$stage") }
        }
        try {
            report("تجهيز اللوحة")
            val canvas = withTimeoutOrNull(20_000) { while (vm.scriptCanvas() == null) delay(100); vm.scriptCanvas() }
                ?: throw IllegalStateException("اللوحة لم تجهز")
            val sx = canvas.first / plan.width.toFloat()
            val sy = canvas.second / plan.height.toFloat()
            val k = minOf(sx, sy)

            suspend fun ready(ms: Long) = withTimeoutOrNull(ms) { while (vm.scriptCurrentLayer() == null || !vm.scriptLayerReady()) delay(60); true } == true
            suspend fun newLayer(name: String): Int? {
                ready(15_000)
                val before = vm.scriptCurrentLayer()
                vm.scriptNewLayer(name)
                // الطبقة الجديدة تنشأ بالخلفية: ننتظر تصير هي المحددة، وبعدين تجهز للرسم
                withTimeoutOrNull(10_000) { while (vm.scriptCurrentLayer() == before) delay(60) }
                if (!ready(15_000)) throw IllegalStateException("طبقة «$name» ما جهزت للرسم")
                return vm.scriptCurrentLayer()
            }
            suspend fun idle() { withTimeoutOrNull(8_000) { while (vm.scriptBusy()) delay(16) } }

            suspend fun stroke(s: BrushPlan.Stroke, opacity: Float) {
                vm.scriptBrush(s.color, s.size * k, opacity = opacity, hardness = 0.85f, minSizePercent = 0.25f)
                idle()
                val p = s.pts
                if (!vm.scriptDown(p[0] * sx, p[1] * sy, p[2])) {
                    // اللوحة مشغولة أو الطبقة بعدها تتجهز: ننتظر ونحاول مرة ثانية
                    ready(3_000); idle()
                    if (!vm.scriptDown(p[0] * sx, p[1] * sy, p[2])) { failed++; return }
                }
                // دفعات صغيرة من النقاط في كل إطار: الخط يتمدد قدامك بسرعة يد طبيعية
                val batch = (4 * speed).toInt().coerceAtLeast(1)
                var i = 1
                while (i < s.points) {
                    vm.scriptMove(p[i * 3] * sx, p[i * 3 + 1] * sy, p[i * 3 + 2])
                    if (i % batch == 0) delay(16)
                    i++
                }
                vm.scriptUp()
            }

            // 1) السكتش
            report("سكتش")
            val sketchLayer = if (plan.sketch.isNotEmpty()) newLayer("سكتش") else null
            for (s in plan.sketch) {
                if (stop) break
                stroke(s, 0.55f); done++; report("سكتش")
            }
            // 2) التلوين والحبر بترتيب الرسمة
            if (!stop) newLayer("رسم أدومي")
            for (o in plan.ops) {
                if (stop) break
                when (o) {
                    is BrushPlan.Fill -> {
                        report("تلوين")
                        idle()
                        val pts = FloatArray(o.poly.size) { i -> if (i % 2 == 0) o.poly[i] * sx else o.poly[i] * sy }
                        if (!vm.scriptLassoFill(pts, o.color)) { ready(3_000); idle(); if (!vm.scriptLassoFill(pts, o.color)) failed++ }
                        idle()
                        delay((60 / speed).toLong())
                    }
                    is BrushPlan.Stroke -> { report("حبر"); stroke(o, 1f) }
                }
                done++
            }
            idle()
            if (job.hideSketch && sketchLayer != null && !stop) vm.scriptSetVisible(sketchLayer, false)
            // صادق: إذا ضربات كثيرة انرفضت، الرسم ما يعتبر ناجح
            val bad = failed > total / 10
            _progress.value = Progress(job.title, if (stop) "توقف" else if (bad) "انرفضت $failed خطوة" else "خلص الرسم", done, total, finished = true,
                error = if (bad) "المحرك رفض $failed من $total خطوة. أعد المحاولة أو افتح المشروع وكمل بإيدك." else null)
            android.util.Log.i("MERSAM", "livepaint finished done=$done total=$total failed=$failed stopped=$stop canvas=${canvas.first}x${canvas.second}")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            _progress.value = Progress(job.title, "فشل", done, total, finished = true, error = e.message ?: e.javaClass.simpleName)
            android.util.Log.e("MERSAM", "livepaint failed done=$done total=$total", e)
        }
    }
}

/** يبدأ الرسم الحي لصورة إنتاج ثابت: يبني الخطة (سكتش + تلوين + حبر) ويفتح المحرر على مشروع جديد. */
object LivePaintStarter {
    fun forProduction(c: android.content.Context, p: com.mersam.makari.Production) {
        val f = p.frames.firstOrNull() ?: return
        // اللوحة بحجم 1280 عرضاً كحد أعلى: الضربات أخف على الأجهزة المحدودة
        val scale = (1280f / p.output.width).coerceAtMost(1f)
        val fin = p.renderFrame(p.renderer(scale), f).picture
        val sketchOnly = p.output.level == com.mersam.art.Level.ROUGH || p.output.level == com.mersam.art.Level.CLEAN
        val rough = if (sketchOnly) null else runCatching {
            val r = com.mersam.art.FrameRenderer(fin.width, fin.height, com.mersam.art.Level.ROUGH, overrides = p.locked)
            p.renderFrame(r, f).picture
        }.getOrNull()
        val plan = com.mersam.art.BrushPlan.of(fin, rough)
        LivePainter.pending = LivePainter.Pending(plan, p.story.title, hideSketch = !sketchOnly)
        c.startActivity(android.content.Intent(c, com.vibetoon.MainActivity::class.java)
            .putExtra(com.vibetoon.MainActivity.EXTRA_PAINT, true)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
