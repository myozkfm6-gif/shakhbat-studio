package com.mersam

import com.shakhbat.agent.ArtistAgent
import com.shakhbat.agent.Brain
import com.shakhbat.agent.Sketchbook
import com.shakhbat.ai.Llm
import com.shakhbat.dcp.Doc
import com.shakhbat.dcp.Op
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * فحص حي لعقل الفنان بنموذج حقيقي (يشتغل بس على GitHub بـ SHAKHBAT_LIVE=1، لأن الشبكة هنا ما توصل للمزود).
 * يمشي محادثة كاملة مثل المستخدم: طلب جديد مو محفوظ، «ابدأ»، تعديل جزء، رجوع، سالفة، فكرة جديدة، وتحريك.
 * كل دور يترسم كصورة (نفس منطق الطبقات بالمحرك) وينكتب سجل بنتائج الفحوص، للمراجعة بالعين.
 * ما يفشل البناء إذا النموذج ضعيف: يسجل الحقيقة بالتقرير.
 */
class LiveAgentTest {
    private val out = File("build/live").also { it.mkdirs() }
    private val log = StringBuilder()
    private var lastCall = 0L

    private val brain = Brain { system, msgs, _ ->
        val base = System.getenv("LIVE_BASE") ?: "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1"
        val model = System.getenv("LIVE_MODEL") ?: "Meta-Llama-3_3-70B-Instruct"
        val key = System.getenv("LIVE_KEY")?.takeIf { it.isNotBlank() }
        val proto = System.getenv("LIVE_PROTOCOL")?.takeIf { it.isNotBlank() } ?: "openai"
        val gap = System.getenv("LIVE_GAP")?.toLongOrNull() ?: if (key != null) 4_000L else 31_000L
        var text: String? = null
        for (attempt in 0 until 4) {
            val wait = gap - (System.currentTimeMillis() - lastCall)
            if (wait > 0) Thread.sleep(wait)
            lastCall = System.currentTimeMillis()
            try { text = Llm.chat(proto, base, model, key, system, msgs, 4000).text; break }
            catch (e: Llm.LlmError) { log.append("  (المزود: ${e.message?.take(160)}; محاولة ${attempt + 1})\n"); if (e.status !in setOf(0, 402, 429) && e.status < 500) throw e
                Thread.sleep(((Llm.retryAfterSec(e.message ?: "") ?: 20) + 3) * 1000L) }
        }
        text ?: throw IllegalStateException("المزود ما رد")
    }

    /** لوحة اختبار: طبقات × إطارات مثل المحرك. */
    private class Canvas(val w: Int, val h: Int) {
        val frames = ArrayList<LinkedHashMap<String, BufferedImage>>().apply { add(LinkedHashMap()) }
        val order = ArrayList<String>()
        var f = 0
        fun layer(k: String) = frames[f].getOrPut(k) { BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB) }
        fun apply(d: Doc) {
            var cur: String? = null; var color = 0; var size = 8f; var eraser = false
            for (o in d.ops) when (o) {
                is Op.NewLayer -> { order += o.key; cur = o.key; layer(o.key) }
                is Op.UseLayer -> cur = o.key
                is Op.SetVisible -> Unit
                is Op.ClearLayer -> frames[f][o.key] = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
                is Op.Brush -> { color = o.color; size = o.size; eraser = o.tool == "eraser" }
                is Op.Stroke -> { val g = layer(cur!!).createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                    if (eraser) g.composite = java.awt.AlphaComposite.Clear else g.color = Color(color, true)
                    for (i in 1 until o.pts.size) { g.stroke = BasicStroke(size * o.pts[i].p, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                        g.drawLine(o.pts[i - 1].x.toInt(), o.pts[i - 1].y.toInt(), o.pts[i].x.toInt(), o.pts[i].y.toInt()) }
                    g.dispose() }
                is Op.Lasso -> { val g = layer(cur!!).createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                    val p = Path2D.Float(); p.moveTo(o.poly[0], o.poly[1]); for (i in 1 until o.poly.size / 2) p.lineTo(o.poly[i * 2], o.poly[i * 2 + 1]); p.closePath()
                    g.color = Color(o.color, true); g.fill(p); g.dispose() }
                is Op.Frame -> if (o.action == "new") { f += 1; frames.add(f, LinkedHashMap()) } else f = o.index.coerceIn(0, frames.size - 1)
                is Op.Checkpoint -> Unit
            }
        }
        fun image(frame: Int = f, scale: Float = 0.5f): BufferedImage {
            val img = BufferedImage((w * scale).toInt(), (h * scale).toInt(), BufferedImage.TYPE_INT_RGB); val g = img.createGraphics()
            g.color = Color.WHITE; g.fillRect(0, 0, img.width, img.height)
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            for (k in order) frames[frame][k]?.let { g.drawImage(it, 0, 0, img.width, img.height, null) }
            g.dispose(); return img
        }
    }

    private var n = 0
    private fun conversation(name: String, mode: ArtistAgent.Mode, messages: List<String>, check: (Int, com.shakhbat.agent.AgentResult, Doc?) -> String?) {
        val agent = ArtistAgent(brain, mode)
        var book = Sketchbook()
        var canvas = Canvas(book.width, book.height)
        val history = ArrayList<Pair<String, String>>()
        log.append("\n## $name\n")
        for ((i, m) in messages.withIndex()) {
            var user = m
            log.append("\n**المستخدم:** $m\n")
            for (round in 0 until 3) {
                val t0 = System.currentTimeMillis()
                val r = runCatching { agent.respond(book, history, user) }.getOrElse { log.append("  ✗ خطأ: ${it.message}\n"); return }
                val t = r.turn
                log.append("**شخبط** (${(System.currentTimeMillis() - t0) / 1000} ث، ${t.acts.size} فعل، next=${t.next}${if (t.newCanvas) "، لوحة جديدة" else ""}): ${t.say}\n")
                if (t.rejected.isNotEmpty()) log.append("  مرفوض: ${t.rejected.take(3)}\n")
                if (r.problems.isNotEmpty()) log.append("  المحرك رفض: ${r.problems.take(3).map { it.ar }}\n")
                if (t.newCanvas) canvas = Canvas(book.width, book.height)
                r.doc?.let { d ->
                    canvas.apply(d)
                    val ops = d.ops.groupingBy { it.code }.eachCount()
                    log.append("  أوامر: $ops | أجزاء: ${book.parts.keys}\n")
                    n++; ImageIO.write(canvas.image(), "png", File(out, "%02d_%s_%d.png".format(n, name, i)))
                    if (canvas.frames.size > 1) for (fr in canvas.frames.indices) ImageIO.write(canvas.image(fr, 0.3f), "png", File(out, "%02d_%s_frame%d.png".format(n, name, fr)))
                }
                check(i, r, r.doc)?.let { log.append("  فحص: $it\n") }
                if (round == 0) history += "user" to m
                if (t.say.isNotBlank()) history += "assistant" to t.say
                if (t.next == "wait" || r.doc == null) break
                user = "(رسالة من التطبيق، مو من المستخدم) خلص تنفيذ دورك: نُفذ ${r.doc!!.ops.size} أمر. كمل الخطوة الجاية."
            }
        }
        File(out, "book_$name.json").writeText(book.toJson())
    }

    @Test fun live_conversation() {
        assumeTrue("فحص حي: يحتاج SHAKHBAT_LIVE=1", System.getenv("SHAKHBAT_LIVE") == "1")
        conversation("penguin", ArtistAgent.Mode.STUDIO, listOf(
            "هلا شخبط، أريد بطريق كيوت لابس نظارة شمسية ووشاح أحمر",
            "ابدأ",
            "كبّر عيونه وخلي فمه مفتوح",
            "لا، رجّع الفم مثل قبل",
            "شكد صارلك ترسم؟",
            "هسه فكرة ثانية تماماً: ارسم صاروخ طاير بالفضاء ويا نجوم",
        )) { i, r, d ->
            when (i) {
                2 -> d?.let { "أوامر طبقة جديدة=${it.ops.count { o -> o is Op.NewLayer }}، مسح=${it.ops.count { o -> o is Op.ClearLayer }}" }
                3 -> "رجوع=${r.turn.acts.count { it is com.shakhbat.agent.Act.Revert }}"
                4 -> if (d == null) "سالفة بدون رسم ✓" else "رسم بسالفة ✗"
                5 -> if (r.turn.newCanvas) "لوحة جديدة ✓" else "ما بدأ لوحة جديدة"
                else -> null
            }
        }
        conversation("bounce", ArtistAgent.Mode.ANIMATE, listOf(
            "حرك كرة حمرة تنط على الأرض، 4 إطارات، ابدأ",
        )) { _, r, _ -> "إطارات بالدور=${r.turn.acts.count { it is com.shakhbat.agent.Act.NewFrame }}" }
        File(out, "transcript.md").writeText(log.toString())
        println(log)
    }
}
