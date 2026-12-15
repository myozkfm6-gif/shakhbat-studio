package com.shakhbat.rig

import com.mersam.art.Cmd
import com.mersam.art.Ink
import com.mersam.art.P
import com.mersam.art.Picture
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * تحريك إطار بإطار (Frame-by-Frame): كل إطار رسم متجهي مستقل قابل للتحرير، مع تعريض (Exposure: كم إطاراً يبقى الرسم)،
 * وقشرة بصل (Onion skin) لعرض الإطارات المجاورة بشفافية، وجدول توقيت. عدد الإطارات = المدة × FPS.
 */
class FrameSequence(val width: Int, val height: Int, val fps: Int, val background: Int?) {
    class Drawing(val inks: MutableList<Ink>, var exposure: Int = 1, var note: String = "")
    val drawings = mutableListOf<Drawing>()
    var loop = false

    /** عدد إطارات الفيديو الفعلي (مجموع التعريضات). */
    val frameCount get() = drawings.sumOf { it.exposure }
    val duration get() = frameCount / fps.toFloat()

    fun add(inks: List<Ink>, exposure: Int = 1, note: String = "") { drawings += Drawing(inks.toMutableList(), exposure, note) }

    /** الرسم المعروض في الإطار [frame] (مع احتساب التعريض والتكرار). */
    fun drawingAt(frame: Int): Int {
        val n = frameCount; if (n == 0) return -1
        var f = if (loop) ((frame % n) + n) % n else frame.coerceIn(0, n - 1)
        for ((i, d) in drawings.withIndex()) { if (f < d.exposure) return i; f -= d.exposure }
        return drawings.lastIndex
    }

    fun picture(frame: Int): Picture = Picture(width, height, background, drawings.getOrNull(drawingAt(frame))?.inks ?: emptyList())

    /** قشرة بصل: الرسومات السابقة بالأحمر والتالية بالأخضر بشفافية متناقصة، تحت الرسم الحالي. */
    fun onion(drawing: Int, before: Int = 2, after: Int = 1): Picture {
        val out = ArrayList<Ink>()
        fun ghost(i: Int, color: Int, alpha: Int) {
            val idx = if (loop) ((i % drawings.size) + drawings.size) % drawings.size else i
            drawings.getOrNull(idx)?.inks?.forEach { out += it.copy(fill = it.fill?.let { (alpha shl 24) or (color and 0xFFFFFF) }, stroke = (alpha shl 24) or (color and 0xFFFFFF)) }
        }
        for (k in before downTo 1) ghost(drawing - k, 0xFFE04040.toInt(), 70 / k)
        for (k in 1..after) ghost(drawing + k, 0xFF30A050.toInt(), 70 / k)
        out += drawings[drawing].inks
        return Picture(width, height, background, out)
    }

    /** جدول التوقيت: سطر لكل رسم (رقمه، من أي إطار، كم إطاراً، ملاحظة). */
    fun timingChart(): List<String> { var f = 0; return drawings.mapIndexed { i, d -> "رسم ${i + 1}: الإطارات ${f + 1}–${f + d.exposure} (${d.exposure}) ${d.note}".also { f += d.exposure } } }

    /** هل الحلقة بلا قفزة؟ يقارن آخر رسم بالأول عبر «الرسم التالي المتوقع» الذي يعطيه المولّد. */
    fun seamlessWith(next: List<Ink>, tolerance: Float = 0.5f): Boolean = inksClose(drawings.first().inks, next, tolerance)

    companion object {
        fun inksClose(a: List<Ink>, b: List<Ink>, tol: Float): Boolean {
            if (a.size != b.size) return false
            for ((x, y) in a.zip(b)) {
                if (x.fill != y.fill || x.cmds.size != y.cmds.size) return false
                for ((c, d) in x.cmds.zip(y.cmds)) { val p = endPoint(c); val q = endPoint(d); if (p != null && q != null && (abs(p.x - q.x) > tol || abs(p.y - q.y) > tol)) return false }
            }
            return true
        }
        private fun endPoint(c: Cmd): P? = when (c) { is Cmd.Move -> c.p; is Cmd.Line -> c.p; is Cmd.Quad -> c.p; is Cmd.Cubic -> c.p; Cmd.Close -> null }
    }
}

/**
 * اختبار قطرة الدم (§12.3): قطرة دم حمراء تسقط من الأعلى باستمرار، إطاراً بإطار، حلقة بلا توقف.
 * الدم وليس الماء: أحمر داكن معتم كثيف، يتجمع ببطء ويتمطط بعنق لزج قبل الانفصال، بلمعة صغيرة؛ بلا ارتداد إلا إذا طُلب.
 * التصميم: دورة واحدة طولها [cycle] ثانية بحيث تقسم المدة الكلية بالضبط، فالإطار الأخير يتصل بالأول بلا قفزة.
 */
object BloodDrop {
    val RED = 0xFFA3121C.toInt()
    val DARK = 0xFF6E0A12.toInt()
    val SHINE = 0xCCFFE2E2.toInt()
    val OUTLINE = 0xFF1B1B1F.toInt()

    data class Spec(val width: Int = 1920, val height: Int = 1080, val fps: Int = 24, val seconds: Float = 15f, val cycle: Float = 1.25f, val bounce: Boolean = false, val background: Int = 0xFFEDE6DA.toInt())

    fun sequence(s: Spec = Spec()): FrameSequence {
        val frames = (s.seconds * s.fps).toInt()
        val perCycle = (s.cycle * s.fps).toInt()
        require(frames % perCycle == 0) { "طول الدورة يجب أن يقسم المدة بالضبط حتى تكون الحلقة بلا قفزة" }
        val seq = FrameSequence(s.width, s.height, s.fps, s.background)
        seq.loop = true
        for (f in 0 until frames) seq.add(frame(s, (f % perCycle) / perCycle.toFloat()), 1, if (f % perCycle == 0) "بداية تكوّن القطرة" else "")
        return seq
    }

    /** رسم إطار واحد عند الطور [u] من 0 إلى 1 (0 و 1 نفس الرسم). */
    fun frame(s: Spec, u: Float): List<Ink> {
        val w = s.width.toFloat(); val h = s.height.toFloat()
        val cx = w / 2; val r = h * 0.05f
        val inks = ArrayList<Ink>()
        // المصدر: حافة سقف/أنبوب مرسومة بخط الأسلوب، ومنها يتدلى الدم
        val topY = h * 0.08f
        inks += Ink(rect(cx - w * 0.08f, 0f, w * 0.16f, topY), 0xFF8D8478.toInt(), OUTLINE, 5f, "مصدر")
        // تجمع دائم صغير عند المصدر (حتى بعد الانفصال يبقى أثر)
        val form = 0.42f; val stretch = 0.55f
        when {
            u < form -> { // تتكوّن ببطء (كثافة الدم)
                val g = ease(u / form)
                inks += hanging(cx, topY, r * (0.35f + 0.65f * g), r * (0.5f + 0.9f * g), 0f)
            }
            u < stretch -> { // تتمطط بعنق لزج
                val g = (u - form) / (stretch - form)
                inks += hanging(cx, topY, r, r * (1.4f + 1.1f * g), g)
            }
            else -> { // انفصلت: تسقط بتسارع الجاذبية وتخرج من أسفل الإطار
                val g = (u - stretch) / (1f - stretch)
                val y0 = topY + r * 2.5f; val y1 = h + r * 4f
                val y = y0 + (y1 - y0) * g * g
                val v = g // السرعة تزيد التمطط
                val len = r * (1.35f + 0.6f * v)
                if (y - len < h) inks += teardrop(cx, y, r * (1f - 0.12f * v), len) // خرجت كلياً من الإطار: لا تُرسم
                // بقايا عند المصدر تعود لحجمها الأولي (تبدأ الدورة التالية من نفس الشكل تماماً)
                val back = ease(g)
                inks += hanging(cx, topY, r * (0.35f + (0.12f) * (1 - back)), r * (0.5f + 0.25f * (1 - back)), 0f).map { it }
                if (s.bounce && y > h * 0.9f) inks += splash(cx, h * 0.92f, r, (y - h * 0.9f) / (h * 0.1f))
            }
        }
        return inks
    }

    private fun ease(t: Float) = t * t * (3 - 2 * t)

    private fun rect(x: Float, y: Float, w: Float, h: Float) = listOf(Cmd.Move(P(x, y)), Cmd.Line(P(x + w, y)), Cmd.Line(P(x + w, y + h)), Cmd.Line(P(x, y + h)), Cmd.Close)

    /** قطرة متدلية من المصدر: كتلة مستديرة بعنق ([neck] من 0 إلى 1). */
    private fun hanging(cx: Float, top: Float, rx: Float, len: Float, neck: Float): List<Ink> {
        val by = top + len
        val nw = rx * (0.75f - 0.55f * neck)
        val cmds = listOf(
            Cmd.Move(P(cx - nw, top)),
            Cmd.Cubic(P(cx - nw, top + len * 0.35f), P(cx - rx * 1.05f, by - rx * 1.2f), P(cx - rx, by - rx * 0.4f)),
            Cmd.Cubic(P(cx - rx * 0.95f, by + rx * 0.55f), P(cx + rx * 0.95f, by + rx * 0.55f), P(cx + rx, by - rx * 0.4f)),
            Cmd.Cubic(P(cx + rx * 1.05f, by - rx * 1.2f), P(cx + nw, top + len * 0.35f), P(cx + nw, top)),
            Cmd.Close,
        )
        return listOf(Ink(cmds, RED, OUTLINE, 4.5f, "قطرة"), shade(cx, by - rx * 0.4f, rx), shine(cx - rx * 0.38f, by - rx * 0.75f, rx))
    }

    /** قطرة ساقطة: رأس مدبب للأعلى وقاع مستدير. */
    private fun teardrop(cx: Float, cy: Float, rx: Float, len: Float): List<Ink> {
        val tip = cy - len
        val cmds = listOf(
            Cmd.Move(P(cx, tip)),
            Cmd.Cubic(P(cx + rx * 0.25f, tip + len * 0.35f), P(cx + rx * 1.05f, cy - rx * 0.9f), P(cx + rx, cy)),
            Cmd.Cubic(P(cx + rx * 0.95f, cy + rx * 1.25f), P(cx - rx * 0.95f, cy + rx * 1.25f), P(cx - rx, cy)),
            Cmd.Cubic(P(cx - rx * 1.05f, cy - rx * 0.9f), P(cx - rx * 0.25f, tip + len * 0.35f), P(cx, tip)),
            Cmd.Close,
        )
        return listOf(Ink(cmds, RED, OUTLINE, 4.5f, "قطرة"), shade(cx, cy, rx), shine(cx - rx * 0.4f, cy - rx * 0.35f, rx))
    }

    /** ظل واحد بسيط على الجانب الأيمن السفلي (أحمر أدكن). */
    private fun shade(cx: Float, cy: Float, rx: Float): Ink {
        val cmds = listOf(
            Cmd.Move(P(cx + rx * 0.82f, cy - rx * 0.3f)),
            Cmd.Cubic(P(cx + rx * 0.82f, cy + rx * 0.75f), P(cx - rx * 0.2f, cy + rx * 0.92f), P(cx - rx * 0.45f, cy + rx * 0.78f)),
            Cmd.Cubic(P(cx + rx * 0.1f, cy + rx * 0.6f), P(cx + rx * 0.6f, cy + rx * 0.35f), P(cx + rx * 0.82f, cy - rx * 0.3f)),
            Cmd.Close,
        )
        return Ink(cmds, DARK, null, 0f, "ظل")
    }

    private fun shine(x: Float, y: Float, rx: Float): Ink {
        val a = rx * 0.16f; val b = rx * 0.3f
        val cmds = (0..8).map { i -> val t = i / 8f * 2 * Math.PI.toFloat(); P(x + cos(t) * a, y + sin(t) * b) }
        return Ink(listOf(Cmd.Move(cmds[0])) + cmds.drop(1).map { Cmd.Line(it) } + Cmd.Close, SHINE, null, 0f, "لمعة")
    }

    private fun splash(cx: Float, y: Float, r: Float, k: Float): List<Ink> {
        val s = max(0f, k)
        return listOf(Ink(listOf(Cmd.Move(P(cx - r * 2 * s, y)), Cmd.Quad(P(cx, y - r * s), P(cx + r * 2 * s, y)), Cmd.Close), RED, OUTLINE, 3f, "ارتداد"))
    }

    /** فحص أن الدم «دم»: لون أحمر داكن معتم (ليس أزرق شفافاً كالماء). */
    fun looksLikeBlood(c: Int): Boolean {
        val a = (c ushr 24) and 255; val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
        return a == 255 && r > 120 && g < 60 && b < 60 && sqrt((r * r + g * g + b * b).toFloat()) < 230f
    }
}
