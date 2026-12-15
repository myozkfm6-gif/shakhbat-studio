package com.shakhbat.rigui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.mersam.util.JObj
import com.mersam.util.Json
import com.shakhbat.rig.Atlas
import com.shakhbat.rig.ImportReport
import com.shakhbat.rig.RigError
import com.shakhbat.rig.RigJson
import com.shakhbat.rig.SkeletonData
import java.io.File
import java.util.zip.ZipInputStream

/**
 * مشاريع العظام المحفوظة في التطبيق: كل مشروع مجلد فيه rig.json (قابل للتحرير، غير مسطح) والأطلس وصفحاته وتقرير الاستيراد.
 * الاستيراد لا يكتب فوق مشروع موجود: عند تعارض الاسم يُضاف رقم.
 */
object RigProjects {
    data class Entry(val id: String, val name: String, val dir: File, val source: String, val created: Long, val report: String)

    /** معاينة قبل الإدراج: ما سيُستورد وما سيُفقد وسببه. لا يُحفظ شيء حتى يوافق المستخدم. */
    class Preview(val name: String, val data: SkeletonData, val atlasText: String?, val pages: Map<String, ByteArray>, val report: ImportReport, val source: String) {
        val atlas: Atlas? = atlasText?.let { Atlas.parse(it) }
        fun bitmaps(): Map<String, Bitmap> = pages.mapNotNull { (n, b) -> BitmapFactory.decodeByteArray(b, 0, b.size)?.let { n to it } }.toMap()
    }

    /** فيديو مستورد: كل الإطارات على خط زمني، ويمكن استخراج إطار أو تسلسل. */
    class VideoPreview(val name: String, val uri: Uri, val durationMs: Long, val fps: Float, val frames: Int, val width: Int, val height: Int)

    private fun root(c: Context) = File(c.filesDir, "rig_projects").apply { mkdirs() }

    fun list(c: Context): List<Entry> = root(c).listFiles()?.filter { File(it, "rig.json").isFile }?.mapNotNull { d ->
        runCatching {
            val m = JObj(Json.parse(File(d, "meta.json").readText()) as Map<String, Any?>)
            Entry(d.name, m.str("name", d.name), d, m.str("source"), m.num("created").toLong(), m.str("report"))
        }.getOrNull()
    }?.sortedByDescending { it.created }.orEmpty()

    fun load(e: Entry): Preview {
        val data = RigJson.read(File(e.dir, "rig.json").readText())
        val atlasF = e.dir.listFiles()?.firstOrNull { it.name.endsWith(".atlas") }
        val pages = e.dir.listFiles()?.filter { it.name.endsWith(".png", true) || it.name.endsWith(".webp", true) || it.name.endsWith(".jpg", true) }?.associate { it.name to it.readBytes() }.orEmpty()
        return Preview(e.name, data, atlasF?.readText(), pages, ImportReport(), e.source)
    }

    fun delete(e: Entry) { e.dir.deleteRecursively() }

    /** حفظ مشروع (جديد أو تعديل). الاسم المتعارض يأخذ رقماً بدل الكتابة فوق القديم. */
    fun save(c: Context, p: Preview, data: SkeletonData = p.data, overwriteId: String? = null): Entry {
        val names = list(c).filter { it.id != overwriteId }.map { it.name }.toSet()
        var name = p.name.trim().ifBlank { "مشروع" }
        if (name in names) { var k = 2; while ("$name ($k)" in names) k++; name = "$name ($k)" }
        val id = overwriteId ?: ("r" + System.currentTimeMillis().toString(36))
        val dir = File(root(c), id).apply { mkdirs() }
        File(dir, "rig.json.tmp").apply { writeText(RigJson.write(data.copy(name = name))); renameTo(File(dir, "rig.json")) }
        p.atlasText?.let { File(dir, "skeleton.atlas").writeText(it) }
        for ((n, b) in p.pages) File(dir, File(n).name).writeBytes(b)
        val created = list(c).firstOrNull { it.id == id }?.created ?: System.currentTimeMillis()
        File(dir, "meta.json").writeText(Json.write(mapOf("name" to name, "source" to p.source, "created" to created.toDouble(), "report" to p.report.summaryAr())))
        return Entry(id, name, dir, p.source, created, p.report.summaryAr())
    }

    private fun displayName(c: Context, u: Uri): String = c.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: (u.lastPathSegment ?: "ملف")

    private const val MAX_BYTES = 150L * 1024 * 1024

    /**
     * يقرأ ملفات مشروع (هيكل JSON + أطلس + صور، أو ZIP يحتويها، أو ملف شخبط) ويعطي معاينة. الصيغ غير المدعومة تُرفض بسبب واضح.
     */
    fun preview(c: Context, uris: List<Uri>): Any {
        val files = linkedMapOf<String, ByteArray>()
        var total = 0L
        for (u in uris) {
            val n = displayName(c, u)
            val lower = n.lowercase()
            if (lower.endsWith(".mp4") || lower.endsWith(".webm") || lower.endsWith(".mov") || lower.endsWith(".3gp") || lower.endsWith(".mkv")) return videoPreview(c, u, n)
            c.contentResolver.openInputStream(u)?.use { ins ->
                if (lower.endsWith(".zip") || lower.endsWith(".rigby")) {
                    ZipInputStream(ins).use { z ->
                        while (true) {
                            val e = z.nextEntry ?: break
                            if (e.isDirectory || e.name.contains("..")) continue
                            val b = z.readBytes(); total += b.size
                            if (total > MAX_BYTES) throw RigError("الملف المضغوط أكبر من 150 ميغابايت")
                            files[e.name.substringAfterLast('/')] = b
                            if (e.name == "project.json" && lower.endsWith(".rigby")) throw RigError("ملف محرر Rigby (.rigby) خاص بالمحرر نفسه وغير منشور كصيغة تبادل. افتحه بـ Rigby2D وصدّره JSON + أطلس ثم استورده هنا.")
                        }
                    }
                } else {
                    val b = ins.readBytes(); total += b.size
                    if (total > MAX_BYTES) throw RigError("الملفات أكبر من 150 ميغابايت")
                    files[n] = b
                }
            } ?: throw RigError("تعذر قراءة $n")
        }
        val json = files.entries.firstOrNull { (n, b) -> n.endsWith(".json", true) && String(b, 0, minOf(b.size, 4000)).let { it.contains("\"bones\"") && it.contains("\"slots\"") } }
            ?: run {
                val kinds = files.keys.joinToString("، ")
                if (files.keys.any { it.endsWith(".psd", true) || it.endsWith(".ora", true) || it.endsWith(".procreate", true) || it.endsWith(".svg", true) })
                    throw RigError("هذه ملفات رسم بطبقات ($kinds). افتحها من «لوحة فارغة» ← استيراد، حتى تبقى طبقاتها منفصلة. استيراد العظام يحتاج ملف هيكل JSON.")
                if (files.keys.any { it.endsWith(".png", true) || it.endsWith(".jpg", true) || it.endsWith(".webp", true) })
                    return imagePreview(files.entries.first { it.key.endsWith(".png", true) || it.key.endsWith(".jpg", true) || it.key.endsWith(".webp", true) })
                throw RigError("لم أجد ملف هيكل عظمي (JSON فيه bones و slots) بين: $kinds")
            }
        val r = ImportReport()
        val data = RigJson.read(String(json.value), r)
        val atlasEntry = files.entries.firstOrNull { it.key.endsWith(".atlas", true) || it.key.endsWith(".atlas.txt", true) }
        val atlas = atlasEntry?.let { Atlas.parse(String(it.value)) }
        val pages = files.filterKeys { k -> atlas?.pages?.any { it.equals(k, true) } == true }
        val needsImages = data.skins.any { sk -> sk.attachments.values.any { m -> m.values.any { it is com.shakhbat.rig.Attachment.Region || it is com.shakhbat.rig.Attachment.Mesh } } }
        if (needsImages && atlas == null) r.lost += "لا يوجد ملف أطلس (.atlas): أجزاء الصور ستظهر فارغة حتى تستورد الأطلس وصوره"
        atlas?.pages?.filter { p -> pages.keys.none { it.equals(p, true) } }?.forEach { r.lost += "صفحة الأطلس «$it» غير موجودة بين الملفات" }
        atlas?.regions?.values?.filter { it.rotate != 0 }?.takeIf { it.isNotEmpty() }?.let { r.warnings += "${it.size} منطقة مدوّرة في الأطلس: قد تظهر مقلوبة (التدوير داخل الأطلس غير مدعوم بعد)" }
        val n = json.key.substringBeforeLast('.').ifBlank { "مشروع مستورد" }
        return Preview(n, data, atlasEntry?.let { String(it.value) }, pages, r, "استيراد: " + files.keys.joinToString("، ").take(200))
    }

    /** صورة مفردة: تُستورد كجزء واحد (خلفية أو شخصية مسطحة) على عظمة جذر، مع تنبيه أنها غير مقسمة لأجزاء. */
    private fun imagePreview(e: Map.Entry<String, ByteArray>): Preview {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(e.value, 0, e.value.size, o)
        if (o.outWidth <= 0) throw RigError("تعذر قراءة الصورة ${e.key}")
        val name = e.key.substringBeforeLast('.')
        val region = com.shakhbat.rig.Attachment.Region(name, name, 0f, o.outHeight / 2f, 0f, 1f, 1f, o.outWidth.toFloat(), o.outHeight.toFloat())
        val data = SkeletonData(name, listOf(com.shakhbat.rig.BoneData("root")), listOf(com.shakhbat.rig.SlotData(name, "root", attachment = name)),
            listOf(com.shakhbat.rig.Skin("default", mapOf(name to mapOf(name to region)))))
        val atlas = "${e.key}\nsize: ${o.outWidth}, ${o.outHeight}\n$name\nbounds: 0, 0, ${o.outWidth}, ${o.outHeight}\n"
        val r = ImportReport(); r.kept += "صورة ${o.outWidth}×${o.outHeight} كجزء واحد"
        r.warnings += "الصورة مسطحة أصلاً (طبقة واحدة)؛ لتقسيمها لأجزاء وعظام اطلب من شخبط أو ارسم الأجزاء"
        return Preview(name, data, atlas, mapOf(e.key to e.value), r, "صورة: ${e.key}")
    }

    private fun videoPreview(c: Context, u: Uri, n: String): VideoPreview {
        val m = MediaMetadataRetriever()
        try {
            m.setDataSource(c, u)
            val dur = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val w = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val count = if (android.os.Build.VERSION.SDK_INT >= 28) m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull() else null
            val fps = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()
                ?: count?.let { if (dur > 0) it * 1000f / dur else null } ?: 24f
            if (dur <= 0 || w <= 0) throw RigError("الفيديو لا يحتوي مساراً مرئياً قابلاً للقراءة")
            return VideoPreview(n, u, dur, fps, count ?: (dur / 1000f * fps).toInt(), w, h)
        } finally { runCatching { m.release() } }
    }

    /** يستخرج إطاراً من الفيديو (بالرقم) بدقة مصغرة للعرض أو كاملة للحفظ. */
    fun videoFrame(c: Context, v: VideoPreview, index: Int, maxSide: Int = 320): Bitmap? {
        val m = MediaMetadataRetriever()
        return try {
            m.setDataSource(c, v.uri)
            val us = (index / v.fps * 1_000_000).toLong()
            val full = if (android.os.Build.VERSION.SDK_INT >= 28 && index < v.frames) runCatching { m.getFrameAtIndex(index) }.getOrNull() else null
            val b = full ?: m.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST) ?: return null
            val k = maxSide / maxOf(b.width, b.height).toFloat()
            if (k < 1f) Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true).also { if (it !== b) b.recycle() } else b
        } catch (e: Exception) { null } finally { runCatching { m.release() } }
    }
}
