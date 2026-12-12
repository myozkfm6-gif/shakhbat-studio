package com.mersam.makari

/**
 * قاعدة معرفة مكاري: ملفات Markdown عربية في resources/makari/<الموضوع>/... مكتوبة لهذا المشروع.
 * كل ملف درس بأقسام ثابتة (الشرح الفني، الشرح الهندسي، متى، الأدوات، الخطوات، صحيح، خطأ، السبب، الإصلاح، اختبار الإتقان).
 * الاسترجاع (RAG) محلي: ترجيح الكلمات المشتركة بين السؤال وعنوان الدرس وكلماته المفتاحية ونصه.
 * هذا ليس تدريب أوزان نموذج؛ هو معرفة منظمة يقرؤها مكاري ويرسلها للمزود عند وجوده.
 */
object Knowledge {
    data class Doc(val path: String, val folder: String, val title: String, val keys: List<String>, val body: String) {
        val sections: Map<String, String> by lazy {
            val m = LinkedHashMap<String, String>(); var cur = "مقدمة"; val sb = StringBuilder()
            for (line in body.lines()) {
                if (line.startsWith("## ")) { if (sb.isNotBlank()) m[cur] = sb.toString().trim(); sb.clear(); cur = line.removePrefix("## ").trim() } else sb.append(line).append('\n')
            }
            if (sb.isNotBlank()) m[cur] = sb.toString().trim()
            m
        }
    }

    val docs: List<Doc> by lazy { load() + toolDocs() }

    /** درس لكل أداة من سجل الأدوات (مصدر واحد للحقيقة: الوصف يطابق الدالة المنفذة). */
    private fun toolDocs(): List<Doc> = Tools.ALL.map { t ->
        val keys = (listOf(t.name, t.ar) + t.examples).map { Understand.norm(it) }
        Doc("mersam_tools/${t.name}", "mersam_tools", "أداة ${t.name} — ${t.ar}", keys, t.docAr())
    }
    fun all(): List<Doc> = docs

    private fun load(): List<Doc> {
        val cl = Knowledge::class.java.classLoader ?: return emptyList()
        val index = cl.getResourceAsStream("makari/index.txt")?.bufferedReader(Charsets.UTF_8)?.readLines() ?: return emptyList()
        return index.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.mapNotNull { path ->
            val text = cl.getResourceAsStream("makari/$path")?.bufferedReader(Charsets.UTF_8)?.readText() ?: return@mapNotNull null
            val lines = text.lines()
            val title = lines.firstOrNull { it.startsWith("# ") }?.removePrefix("# ")?.trim() ?: path
            val keys = lines.firstOrNull { it.startsWith("كلمات:") }?.removePrefix("كلمات:")?.split('،', ',')?.map { Understand.norm(it).trim() }?.filter { it.isNotEmpty() } ?: emptyList()
            Doc(path, path.substringBefore('/'), title, keys, text)
        }
    }

    private fun tokens(s: String) = Understand.norm(s).split(' ').filter { it.length >= 3 }.map { stem(it) }.toSet()

    /** تجريد بسيط: إزالة «ال» والواو وبعض اللواحق حتى تتطابق «الوجه/وجه/بالوجه». */
    private fun stem(w: String): String {
        var x = w
        for (p in listOf("وال", "بال", "كال", "فال", "لل", "ال")) if (x.startsWith(p) && x.length - p.length >= 2) { x = x.substring(p.length); break }
        if (x.length >= 3 && x.startsWith("و")) x = x.substring(1)
        for (s in listOf("ات", "ين", "ون", "ها", "ه", "ي")) if (x.endsWith(s) && x.length - s.length >= 3) { x = x.dropLast(s.length); break }
        return x
    }

    fun search(q: String, n: Int = 3): List<Pair<Doc, Float>> {
        val qt = tokens(q); if (qt.isEmpty()) return emptyList()
        val nq = Understand.norm(q)
        return docs.map { d ->
            var s = 0f
            for (k in d.keys) { if (nq.contains(k)) s += 4f else { val kt = tokens(k); if (kt.isNotEmpty() && kt.all { it in qt }) s += 4f } }
            val tt = tokens(d.title); s += 3f * qt.count { it in tt }
            val bt = tokens(d.body); s += qt.count { it in bt }.toFloat() / (1f + bt.size / 400f)
            d to s
        }.filter { it.second >= 3f }.sortedByDescending { it.second }.take(n)
    }

    /** جواب مختصر من أنسب درس: الشرح الفني والخطوات، مع اسم الدرس كمصدر. */
    fun answer(q: String): String? {
        val (d, _) = search(q, 1).firstOrNull() ?: return null
        val s = d.sections
        val main = s["الشرح الفني"] ?: s.values.firstOrNull() ?: return null
        val steps = s["الخطوات"]
        val mistakes = s["أخطاء شائعة"] ?: s["مثال خاطئ"]
        return buildString {
            append("📐 ${d.title}\n\n").append(main.take(700))
            steps?.let { append("\n\nالخطوات:\n").append(it.take(600)) }
            mistakes?.let { append("\n\nانتبه:\n").append(it.take(300)) }
            append("\n\n📚 من قاعدة معرفة أدومي: ${d.folder}/${d.path.substringAfter('/')}")
        }
    }

    /** نص سياق للمزود: أنسب الدروس للطلب (مختصرة) حتى يلتزم بقواعد الرسم والأدوات. */
    fun context(q: String, maxChars: Int = 2500): String = search(q, 3).joinToString("\n\n") { (d, _) -> "### ${d.title}\n" + d.body.take(maxChars / 3) }
}
