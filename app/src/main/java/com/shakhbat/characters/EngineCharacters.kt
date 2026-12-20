package com.shakhbat.characters

import android.content.Context
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * مكتبة شخصيات المحركات: كل شخصية وجدناها داخل المحركات الخمسة (وOpenBone عنده مكتبته بغرفته)، مع مصدرها وترخيصها.
 * - مضمّنة بالتطبيق: ملفاتها تحت assets/characters/ (أو داخل محرر هيكل لعروض Rigby2D).
 * - كل شخصيات PSD2Live مضمّنة كدمى جاهزة للتحريك (.p2lrt، مصدّرة بأداة PSD2Live نفسها).
 * - اختياري: ملف PSD الأصلي بطبقاته للتعديل (حزم كبيرة) يتنزّل من إصدار مستودعها الرسمي عند الطلب، ونتحقق من SHA-256.
 */
object EngineCharacters {

    enum class Engine(val label: String) { PSD2LIVE("PSD2Live"), RIGBY("هيكل (Rigby2D)"), SYNFIG("سينفيغ"), UMAMO("أومامو"), }

    /** ماذا تحتوي الشخصية: ملف طبقات PSD يفتح بشخبط وهيكل، مشروع هيكل، أو مشهد سينفيغ مع فيديو مُخرج منه. */
    enum class Kind { PSD, HAYKAL, SYNFIG }

    data class Pack(val url: String, val bytes: Long, val sha256: String)

    data class Character(
        val id: String,
        val name: String,
        val about: String,
        val engine: Engine,
        val kind: Kind,
        val license: String,
        val credit: String,
        /** مسار الملف الرئيسي داخل assets (للمضمّن)، أو داخل الحزمة بعد التنزيل. */
        val main: String,
        val video: String? = null,
        val pack: Pack? = null,
        /** دمية PSD2Live جاهزة للتحريك مضمّنة بالتطبيق (assets)، مصدّرة بأداة PSD2Live من مشروع الشخصية. */
        val rig: String? = null,
    ) {
        val thumb get() = "characters/thumbs/${engine.name.lowercase()}-$id.png"
        val bundled get() = pack == null
    }

    private const val P2L = "https://github.com/tsunehimatoi/psd2live-examples/releases/download"
    private const val P2L_CREDIT = "أمثلة PSD2Live (psd2live-examples)"
    private const val SYN = "Synfig Studio — أمثلة synfig-core (GPL-3.0، بموافقة)"

    val all: List<Character> = listOf(
        // PSD2Live: شخصيات بطبقات PSD + نموذج Live2D (moc3) بحركات رمش/خمول/إيماء/هز وفيزياء
        Character("tml", "تي إم إل", "شخصية بطبقات PSD مع نموذج متحرك: رمش وخمول وإيماء وهز رأس وفيزياء.", Engine.PSD2LIVE, Kind.PSD, "CC0-1.0", "$P2L_CREDIT — مولّدة بالذكاء الاصطناعي حسب وصف المؤلف", "characters/psd2live/tml/tml.psd", rig = "psd2live/rigs/tml.p2lrt"),
        Character("ds", "السمكة السمينة", "مثال الحركات والفيزياء: شخصية مجتمعية (ليست شعاراً رسمياً لأي جهة).", Engine.PSD2LIVE, Kind.PSD, "CC0-1.0", P2L_CREDIT, "characters/psd2live/ds/ds.psd", rig = "psd2live/rigs/ds.p2lrt"),
        Character("star_lan", "ستار لان", "مثال المفاصل والخامات: شخصية أصلية مقسّمة بطبقات PSD.", Engine.PSD2LIVE, Kind.PSD, "CC0-1.0", P2L_CREDIT, "star_lan/psd-input/star_lan.psd",
            pack = Pack("$P2L/assets-v1/star_lan-1.0.0.zip", 97_000_000, ""), rig = "psd2live/rigs/star_lan.p2lrt"),
        Character("kirishima-mio", "كيريشيما ميو", "شخصية بجسم كامل مقسّمة بطبقات، مع تصدير Cubism وVTube Studio.", Engine.PSD2LIVE, Kind.PSD, "CC0-1.0", P2L_CREDIT, "kirishima-mio/kirishima_mio_fullbody_layers.psd",
            pack = Pack("$P2L/assets-v2/kirishima-mio-1.0.0.zip", 86_000_000, ""), rig = "psd2live/rigs/kirishima-mio.p2lrt"),
        Character("hiakari-inori", "هياكاري إينوري", "أكبر مثال: محاكاة معقدة و13 حركة (تشجيع، قفز، تلويح، خجل، ركلة...). الحزمة كبيرة جداً.", Engine.PSD2LIVE, Kind.PSD, "CC0-1.0", P2L_CREDIT, "hiakari-inori/psd-input/hiakari_inori_layers_v3.psd",
            pack = Pack("$P2L/assets-v2/hiakari-inori-1.0.0.zip", 659_000_000, ""), rig = "psd2live/rigs/hiakari-inori.p2lrt"),
        Character("ds-girl", "فتاة الحوت", "شخصية Live2D كاملة. ترخيصها غير تجاري: للتعلم والاستخدام غير التجاري فقط.", Engine.PSD2LIVE, Kind.PSD, "CC-BY-NC-4.0", "النمذجة: Ruka2 — المرجع الأصلي: Earmer Carey — بمساعدة PSD2Live", "ds-girl/psd-input/ds-girl.psd",
            pack = Pack("$P2L/assets-v3/ds-girl-1.0.0.zip", 228_000_000, ""), rig = "psd2live/rigs/ds-girl.p2lrt"),
        // Rigby2D: عروض الشخصيات (بإذن فريق Rigby2D، docs/licenses/rigby2d-permission)
        Character("nila", "نيلا", "شخصية Rigby2D الأنثى: مشروع كامل بالعظام والحركات والتعابير.", Engine.RIGBY, Kind.HAYKAL, "Rigby2D Demo Content License (بإذن)", "© Rigby2D", "nila"),
        Character("rigbytron", "ريغبوترون", "الروبوت التعليمي لـ Rigby2D: هيكل عظمي كامل وحركات.", Engine.RIGBY, Kind.HAYKAL, "Rigby2D Demo Content License (بإذن)", "© Rigby2D", "rigbytron"),
        Character("mammoth", "الماموث", "شخصية الماموث وفيلمها: مشروع تحريك كامل.", Engine.RIGBY, Kind.HAYKAL, "Rigby2D Demo Content License (بإذن)", "© Rigby2D", "mammoth"),
        Character("scene", "المشهد", "مشهد عرض بخلفيات مرسومة وشخصيات.", Engine.RIGBY, Kind.HAYKAL, "Rigby2D Demo Content License (بإذن)", "© Rigby2D", "scene"),
        // Synfig: مشاهد الأمثلة، أُخرجت بمحرك سينفيغ نفسه لفيديو داخل التطبيق
        Character("walk", "مشي بسيط", "دورة مشي بأربع وضعيات.", Engine.SYNFIG, Kind.SYNFIG, "GPL-3.0", SYN, "characters/synfig/walk.sifz", "characters/synfig/walk.mp4"),
        Character("stickman", "رجل العصا", "رجل عصا بهيكل عظمي (إضافة الهيكل البسيط).", Engine.SYNFIG, Kind.SYNFIG, "GPL-3.0", SYN, "characters/synfig/stickman.sifz", "characters/synfig/stickman.mp4"),
        Character("prologue_kid", "الطفل", "شخصية طفل متحركة من مقدمة سينفيغ.", Engine.SYNFIG, Kind.SYNFIG, "GPL-3.0", SYN, "characters/synfig/prologue_kid.sifz", "characters/synfig/prologue_kid.mp4"),
        Character("eye", "العين", "عين متحركة بتفاصيل.", Engine.SYNFIG, Kind.SYNFIG, "GPL-3.0", SYN, "characters/synfig/eye.sifz", "characters/synfig/eye.mp4"),
        Character("headmo", "الرأس", "رأس شخصية مرسوم بالمتجهات.", Engine.SYNFIG, Kind.SYNFIG, "GPL-3.0", SYN, "characters/synfig/headmo.sifz"),
        Character("eyes", "العيون", "زوج عيون.", Engine.SYNFIG, Kind.SYNFIG, "GPL-3.0", SYN, "characters/synfig/eyes.sifz"),
        Character("pirates", "القراصنة", "مشهد قراصنة كبير.", Engine.SYNFIG, Kind.SYNFIG, "GPL-3.0", SYN, "characters/synfig/pirates.sifz"),
        Character("macwolfen", "ماك وولفن", "شخصية ذئب مرسومة.", Engine.SYNFIG, Kind.SYNFIG, "GPL-3.0", SYN, "characters/synfig/macwolfen.sifz"),
        Character("preambletaffy", "حلوى التافي", "مقدمة متحركة.", Engine.SYNFIG, Kind.SYNFIG, "GPL-3.0", SYN, "characters/synfig/preambletaffy.sifz", "characters/synfig/preambletaffy.mp4"),
        Character("star", "النجمة", "نجمة متحركة.", Engine.SYNFIG, Kind.SYNFIG, "GPL-3.0", SYN, "characters/synfig/star.sifz", "characters/synfig/star.mp4"),
        Character("candy", "الحلوى", "رسم حلوى بالمتجهات.", Engine.SYNFIG, Kind.SYNFIG, "GPL-3.0", SYN, "characters/synfig/candy.sifz"),
        Character("japan", "اليابان", "مشهد بالمتجهات.", Engine.SYNFIG, Kind.SYNFIG, "GPL-3.0", SYN, "characters/synfig/japan.sifz"),
        // Umamo: ملف الطبقات الوحيد بالمستودع (ملف اختبار)
        Character("ret", "ملف طبقات أومامو", "ملف PSD تجريبي من مستودع أومامو (500×500).", Engine.UMAMO, Kind.PSD, "GPL-3.0", "Umamo — test/ret.psd", "characters/umamo/ret.psd"),
    )

    /** بصمات SHA-256 لحزم التنزيل، من ملفات manifest الرسمية (psd2live-examples/cases/<id>/manifest.json). */
    private val SHA = mapOf(
        "star_lan" to "9485008ffd52c165dbdcf6ec8dd035d882bbd0dfdc54404c65bf3230453b52fe",
        "kirishima-mio" to "ce09667ec781f05df5ff9a41451299f6090d5b0ab207d1c575ae2f8a7be84390",
        "hiakari-inori" to "71a2b25b75763d50d1d2bcd72f683915c0138a583ede8fa4bcdc895e00778f64",
        "ds-girl" to "517f34e406b54686b89c0dfbd55234166f5a60a5abc4e16b634e6e6dcf96371d",
    )

    fun sha(c: Character) = c.pack?.sha256?.ifBlank { SHA[c.id].orEmpty() }.orEmpty()

    fun dir(ctx: Context, c: Character) = File(ctx.filesDir, "characters/${c.id}")

    /** الملف الرئيسي جاهز على الجهاز؟ المضمّن ينسخ من assets عند أول فتح. */
    fun localFile(ctx: Context, c: Character): File? {
        if (c.kind == Kind.HAYKAL) return null
        if (c.bundled) {
            val f = File(dir(ctx, c), c.main.substringAfterLast('/'))
            if (!f.exists() || f.length() == 0L) { f.parentFile?.mkdirs(); ctx.assets.open(c.main).use { i -> f.outputStream().use { i.copyTo(it) } } }
            return f
        }
        return File(dir(ctx, c), c.main).takeIf { it.exists() }
    }

    fun downloaded(ctx: Context, c: Character) = c.bundled || File(dir(ctx, c), c.main).exists()

    /** مشروع عرض هيكل من داخل المحرر المبني (assets/rigby2d/editor/assets/<id>-<hash>.rigby). */
    fun haykalDemo(ctx: Context, c: Character): Pair<String, ByteArray>? {
        val base = "rigby2d/editor/assets"
        val name = ctx.assets.list(base)?.firstOrNull { it.startsWith("${c.main}-") && it.endsWith(".rigby") } ?: return null
        return "${c.main}.rigby" to ctx.assets.open("$base/$name").use { it.readBytes() }
    }

    /**
     * ينزّل الحزمة ويتحقق من بصمتها ثم يفك ملفات الشخصية (PSD ونماذج التصدير والحركات والترخيص). يتخطى مجلد history/
     * (نسخ قديمة من نفس الشخصية) وملفات .cmo3 (مصدر محرر Cubism لسطح المكتب) حتى ما يمتلي الهاتف. يرجع عدد الملفات.
     */
    fun download(ctx: Context, c: Character, progress: (Long, Long) -> Unit): Int {
        val pack = c.pack ?: return 0
        val out = dir(ctx, c).apply { mkdirs() }
        val zip = File(ctx.cacheDir, "char-${c.id}.zip")
        val md = MessageDigest.getInstance("SHA-256")
        var url = URL(pack.url)
        var conn: HttpURLConnection
        var hops = 0
        while (true) {
            conn = url.openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 20_000; conn.readTimeout = 60_000
            val code = conn.responseCode
            if (code in 300..399 && hops++ < 6) { url = URL(url, conn.getHeaderField("Location")); conn.disconnect(); continue }
            if (code != 200) throw IllegalStateException("الخادم رد بـ $code")
            break
        }
        val total = conn.contentLengthLong.takeIf { it > 0 } ?: pack.bytes
        conn.inputStream.use { inp -> zip.outputStream().use { o ->
            val buf = ByteArray(256 * 1024); var n: Int; var got = 0L
            while (inp.read(buf).also { n = it } > 0) { o.write(buf, 0, n); md.update(buf, 0, n); got += n; progress(got, total) }
        } }
        val hex = md.digest().joinToString("") { "%02x".format(it) }
        val want = sha(c)
        if (want.isNotBlank() && hex != want) { zip.delete(); throw IllegalStateException("بصمة الملف ما تطابق (الحزمة تالفة أو تغيّرت)") }
        val count = unzip(zip.inputStream(), out)
        zip.delete()
        return count
    }

    internal fun unzip(input: InputStream, out: File): Int {
        var count = 0
        val root = out.canonicalPath + File.separator
        ZipInputStream(input.buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val n = e.name
                if (e.isDirectory || "/history/" in n || n.endsWith(".cmo3", true)) continue
                val f = File(out, n)
                if (!f.canonicalPath.startsWith(root)) continue   // حماية من مسارات تطلع برا المجلد
                f.parentFile?.mkdirs()
                f.outputStream().use { z.copyTo(it) }
                count++
            }
        }
        return count
    }

    fun remove(ctx: Context, c: Character) { if (!c.bundled) dir(ctx, c).deleteRecursively() }
}
