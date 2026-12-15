package com.shakhbat.knowledge

import com.mersam.makari.Understand
import com.mersam.util.JObj
import com.mersam.util.Json

/**
 * قاعدة المعرفة الفنية لشخبط (RAG محلي): مبادئ من كتاب لوميس «Fun with a Pencil» ودليل الرسم العملي للمستخدم،
 * بصياغة أصلية مع أرقام الصفحات. الاسترجاع بالكلمات والوسوم (بلا إنترنت)، ويرجع أقرب المبادئ للمهمة مع الاستشهاد.
 * ما ترسل الكتب كاملة لأي مزود: بس المبادئ المسترجعة (قليلة) إذا المستخدم فعّل مزود.
 */
object ArtKnowledge {
    data class Entry(val id: String, val source: String, val pages: List<Int>, val title: String, val tags: List<String>, val principle: String,
                     val steps: List<String>, val test: String, val applies: String, val tools: List<String> = emptyList()) {
        fun cite(): String = "${if (source == "loomis") "لوميس، Fun with a Pencil" else "دليل الرسم العملي"} ص${pages.joinToString("،")}"
        fun ar(): String = "«$title» (${cite()}):\n$principle\n" + steps.joinToString("\n") { "• $it" } + toolsAr()
        /** كيف تتطبق القاعدة بأدوات المحرك الحقيقية (من سجل الأدوات). */
        fun toolsAr(): String {
            val ts = tools.mapNotNull { com.shakhbat.dcp.ToolRegistry.byId(it) }
            return if (ts.isEmpty()) "" else "\nتطبيقها بالمحرك: " + ts.joinToString("، ") { "${it.ar} (${it.id}, ${it.statusAr})" }
        }
    }
    data class Source(val id: String, val title: String, val author: String, val pages: Int, val rights: String)

    val entries: List<Entry>
    val sources: List<Source>

    init {
        val txt = ArtKnowledge::class.java.getResourceAsStream("/shakhbat/knowledge.json")!!.readBytes().toString(Charsets.UTF_8)
        @Suppress("UNCHECKED_CAST") val o = JObj(Json.parse(txt) as Map<String, Any?>)
        entries = o.objs("entries").map { e ->
            Entry(e.str("id"), e.str("source"), e.list("pages").map { (it as Number).toInt() }, e.str("title"), e.strs("tags"), e.str("principle"), e.strs("steps"), e.str("test"), e.str("applies"), e.strs("tools"))
        }
        sources = o.obj("sources")!!.m.map { (k, v) -> @Suppress("UNCHECKED_CAST") val s = JObj(v as Map<String, Any?>); Source(k, s.str("title"), s.str("author"), s.int("pages"), s.str("rights")) }
    }

    private fun n(s: String) = Understand.norm(s).trim()
    private fun words(s: String) = n(s).split(' ').filter { it.length >= 2 }.toSet()

    /** أقرب [k] مبادئ للنص. الوسم الموجود بالنص يحسب أكثر من كلمة بالعنوان أو المبدأ. */
    fun search(query: String, k: Int = 3): List<Entry> {
        val q = " " + n(query) + " "
        val qw = words(query)
        return entries.map { e ->
            var s = 0.0
            for (t in e.tags) { val nt = n(t); if (nt.isNotEmpty() && q.contains(nt)) s += 3.0 + nt.length / 6.0 }
            val tw = words(e.title); s += 1.5 * qw.count { it in tw }
            val pw = words(e.principle); s += 0.4 * qw.count { it.length >= 3 && it in pw }
            e to s
        }.filter { it.second >= 2.5 }.sortedByDescending { it.second }.take(k).map { it.first }
    }

    /** المبادئ الي يطبقها شخبط أثناء نمط معيّن (تنعرض بالخطة وتنرسل للمزود إن وُجد). */
    fun forTask(style: String, subject: String): List<Entry> {
        val ids = when (style) {
            "SKETCH" -> listOf("lm-form-not-line", "ad-gesture", "lm-light-then-strong")
            "LINE_ART" -> listOf("ad-clean-ink", "lm-light-then-strong", "ad-live-not-shapes")
            "FLAT", "SHADED" -> listOf("ad-color", "ad-clean-ink", "lm-light")
            "SHEET", "EXPRESSIONS" -> listOf("ad-turnaround", "lm-projection", "ad-expressions", "ad-bible")
            "FRAMES" -> listOf("ad-fbf", "ad-timing", "ad-12-principles")
            "RIG" -> listOf("ad-rigging", "ad-skinning")
            "BACKGROUND", "SCENE" -> listOf("ad-background", "ad-perspective", "lm-ground-plane")
            else -> listOf("ad-workflow")
        } + if (subject in setOf("كلب", "قطة", "عصفور", "أرنب", "سمكة")) listOf("ad-observe") else emptyList()
        return ids.mapNotNull { id -> entries.firstOrNull { it.id == id } }
    }

    /** جواب سؤال فني من القاعدة (null إذا ما أكو تطابق كافي). */
    fun answer(text: String): String? {
        val t = n(text)
        if (listOf("كتاب", "كتب", "لوميس", "مصادر", "شنو قريت", "قاعده المعرفه").any { t.contains(it) })
            return "قاعدة معرفتي: ${entries.size} مبدأ من مصدرين:\n" + sources.joinToString("\n") { "• ${it.title} — ${it.author} (${it.pages} صفحة): ${it.rights}" } + "\nاسألني مثلاً «شلون أرسم يد؟» أو «شنو دورة المشي؟»."
        val hits = search(text, 2)
        if (hits.isEmpty()) return null
        return hits.joinToString("\n\n") { it.ar() }
    }

    /** دروس وتمارين واختبارات «حَرِّكها»: كل درس مبدأ وتمرين ينفذه المستخدم أو شخبط، وسؤال فحص. */
    data class Lesson(val id: String, val title: String, val entry: Entry, val exercise: String, val check: String)

    val lessons: List<Lesson> by lazy {
        listOf(
            "ad-fbf" to "ارسم ثلاث وضعيات مفتاحية لكرة تنط: أعلى، لمسة الأرض (منضغطة)، أعلى. بعدين ضيف فاصل بين كل وحدة.",
            "ad-timing" to "سوّي نطة كرة بـ12 إطار: قرّب الإطارات بالقمة وبعّدها قرب الأرض.",
            "ad-12-principles" to "ضيف مط وضغط للكرة عند اللمسة بدون ما يتغير حجمها الكلي.",
            "ad-walk" to "دورة مشي 8 إطارات: تلامس، نزول، مرور، صعود لكل رجل.",
            "ad-run-jump" to "قفزة: انضغاط، اندفاع، قمة، هبوط وامتصاص (6–10 إطارات).",
            "ad-overlap" to "التفاتة رأس ويا شعر يتأخر ويستقر.",
            "ad-ex-headturn" to "التفاتة رأس 12 إطار: خمس وضعيات مفتاحية والباقي فواصل.",
            "ad-expressions" to "نفس الوجه بأربع تعابير بدون ما تتغير النسب.",
            "ad-turnaround" to "ورقة دوران: أمام، ثلاثة أرباع، جانب، خلف بنفس الارتفاعات.",
            "ad-lipsync" to "خمس أشكال فم وطابقها ويا كلمة «مرحبا».",
            "ad-rigging" to "جذر، حوض، عمود، رقبة، رأس، وذراع بمفصلين. اختبر كل مفصل.",
            "ad-skinning" to "اربط ذراع واثنيه لأقصى زاوية وافحص الفراغ بالمرفق.",
            "ad-secondary-physics" to "ذيل أو وشاح يتبع الجسم ويهدى بعد التوقف."
        ).mapNotNull { (id, ex) -> entries.firstOrNull { it.id == id }?.let { Lesson("l-$id", it.title, it, ex, it.test) } }
    }
}
