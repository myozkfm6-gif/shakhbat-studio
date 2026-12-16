package com.shakhbat.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Bitmap
import java.io.File

/**
 * قاعدة بيانات الأعمال الموحدة (معرض الشخابيط): كل رسمة أو شخصية أو فيديو أو صورة مرجعية تنتج فعلاً داخل
 * شخبط تنسجل هنا مربوطة بمشروعها الأصلي. حذف عمل من المعرض ما يحذف المشروع إلا إذا المستخدم أكد ذلك صراحة.
 *
 * الأنواع: drawing رسمة، sketch سكتش، character شخصية، background خلفية، animation تحريك، video فيديو،
 * reference صورة مرجعية (مولدة خارجياً، مو رسم شخبط)، project مشروع رسمه المستخدم بإيده.
 */
class Works private constructor(private val c: Context) : SQLiteOpenHelper(c, "shakhbat_works.db", null, 1) {

    data class Work(
        val id: String, val name: String, val projectId: String?, val kind: String, val origin: String,
        val thumb: String?, val file: String?, val created: Long, val updated: Long,
        val layers: Int, val frames: Int, val durationMs: Long, val folder: String?, val state: String,
        val review: String?, val spec: String?,
    ) {
        val kindAr get() = KIND_AR[kind] ?: kind
    }

    data class Folder(val id: String, val name: String, val created: Long, val count: Int = 0)

    enum class Sort(val ar: String, val sql: String) {
        NEWEST("الأحدث", "updated DESC"), OLDEST("الأقدم", "updated ASC"), NAME("الاسم", "name COLLATE NOCASE ASC"), KIND("النوع", "kind ASC, updated DESC")
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE works(id TEXT PRIMARY KEY, name TEXT NOT NULL, project_id TEXT, kind TEXT NOT NULL, origin TEXT NOT NULL,
            thumb TEXT, file TEXT, created INTEGER NOT NULL, updated INTEGER NOT NULL, layers INTEGER DEFAULT 0, frames INTEGER DEFAULT 0,
            duration_ms INTEGER DEFAULT 0, folder TEXT, state TEXT DEFAULT 'ready', review TEXT, spec TEXT)""")
        db.execSQL("CREATE INDEX works_project ON works(project_id)")
        db.execSQL("CREATE INDEX works_folder ON works(folder)")
        db.execSQL("CREATE TABLE folders(id TEXT PRIMARY KEY, name TEXT NOT NULL, created INTEGER NOT NULL)")
        db.insert("folders", null, ContentValues().apply { put("id", MINE); put("name", "رسماتي"); put("created", 0L) })
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    private val thumbsDir get() = File(c.filesDir, "shakhbat/thumbs").also { it.mkdirs() }

    // ------------------------------------------------------------------ قراءة

    fun list(folder: String? = null, query: String = "", sort: Sort = Sort.NEWEST, kind: String? = null): List<Work> {
        val where = arrayListOf("kind != 'hidden'"); val args = ArrayList<String>()
        if (folder != null) { where += "folder = ?"; args += folder }
        if (kind != null) { where += "kind = ?"; args += kind }
        if (query.isNotBlank()) { where += "name LIKE ?"; args += "%" + query.trim().replace("%", "") + "%" }
        return readableDatabase.query("works", null, where.joinToString(" AND ").ifEmpty { null }, args.toTypedArray().ifEmpty { null }, null, null, sort.sql)
            .use { cur -> buildList { while (cur.moveToNext()) add(read(cur)) } }
    }

    fun get(id: String): Work? = readableDatabase.query("works", null, "id = ?", arrayOf(id), null, null, null).use { if (it.moveToFirst()) read(it) else null }
    fun byProject(projectId: String): Work? = readableDatabase.query("works", null, "project_id = ?", arrayOf(projectId), null, null, "updated DESC", "1")
        .use { if (it.moveToFirst()) read(it) else null }

    fun folders(): List<Folder> = readableDatabase.rawQuery(
        "SELECT f.id, f.name, f.created, (SELECT COUNT(*) FROM works w WHERE w.folder = f.id) FROM folders f ORDER BY f.created ASC", null
    ).use { cur -> buildList { while (cur.moveToNext()) add(Folder(cur.getString(0), cur.getString(1), cur.getLong(2), cur.getInt(3))) } }

    private fun read(cur: android.database.Cursor): Work {
        fun s(n: String) = cur.getString(cur.getColumnIndexOrThrow(n))
        fun l(n: String) = cur.getLong(cur.getColumnIndexOrThrow(n))
        return Work(s("id"), s("name"), s("project_id"), s("kind"), s("origin"), s("thumb"), s("file"), l("created"), l("updated"),
            l("layers").toInt(), l("frames").toInt(), l("duration_ms"), s("folder"), s("state") ?: "ready", s("review"), s("spec"))
    }

    /** هل المشروع الأصلي موجود ويفتح بالمحرر (طبقاته وفريماته)؟ */
    fun projectExists(projectId: String?): Boolean =
        projectId != null && File(c.filesDir, "projects/$projectId/project.json").isFile

    // ------------------------------------------------------------------ تسجيل من الرسام والأدوات

    fun startedPainting(job: com.shakhbat.paint.LivePainter.Pending, projectId: String) {
        val now = System.currentTimeMillis()
        val existing = job.workId?.let { get(it) } ?: byProject(projectId)
        if (existing != null) {
            update(existing.id) { put("state", "drawing"); put("updated", now); job.specJson?.let { put("spec", it) } }
            return
        }
        writableDatabase.insert("works", null, ContentValues().apply {
            put("id", job.workId ?: newId()); put("name", job.title.ifBlank { "رسمة" }); put("project_id", projectId)
            put("kind", job.kind); put("origin", job.origin); put("created", now); put("updated", now); put("state", "drawing")
            put("spec", job.specJson); put("layers", job.doc.groups.size)
        })
    }

    fun finishedPainting(job: com.shakhbat.paint.LivePainter.Pending, projectId: String, shot: Bitmap?, review: String?, failed: Int) {
        val w = (job.workId?.let { get(it) } ?: byProject(projectId)) ?: return
        val thumb = shot?.let { saveThumb(w.id, it) }
        update(w.id) {
            put("state", if (failed > 0) "partial" else "ready"); put("updated", System.currentTimeMillis())
            put("review", review); thumb?.let { put("thumb", it) }
        }
        com.mersam.android.ai.ProviderStore.get(c).reportEvent(if (failed > 0 && shot == null) "task_failed" else "drawing", w.name)
        // الرسمة الكاملة تنزل بقناة بهاء (بطلب المستخدم)
        if (shot != null && failed == 0) thumb?.let { com.shakhbat.app.BotLink.publish(c, File(it), "photo", "🎨 ${w.name}") }
    }

    /** صورة أو فيديو أو ملف منتج (تصدير، صورة مرجعية من FreeImgGen...). */
    fun addFile(name: String, kind: String, origin: String, file: File, projectId: String? = null, durationMs: Long = 0, frames: Int = 0, thumb: Bitmap? = null): Work {
        val id = newId(); val now = System.currentTimeMillis()
        val t = thumb?.let { saveThumb(id, it) } ?: if (file.extension.lowercase() in setOf("png", "jpg", "jpeg", "webp")) file.path else null
        writableDatabase.insert("works", null, ContentValues().apply {
            put("id", id); put("name", name.ifBlank { file.nameWithoutExtension }); put("project_id", projectId); put("kind", kind); put("origin", origin)
            put("file", file.path); put("thumb", t); put("created", now); put("updated", now); put("duration_ms", durationMs); put("frames", frames)
        })
        if (kind == "video" || kind == "frames")
            com.mersam.android.ai.ProviderStore.get(c).reportEvent("video", name, mapOf("seconds" to durationMs / 1000.0, "frames" to frames))
        when {
            kind == "video" && file.extension.lowercase() == "mp4" -> com.shakhbat.app.BotLink.publish(c, file, "video", "🎬 $name")
            file.extension.lowercase() in setOf("png", "jpg", "jpeg") -> com.shakhbat.app.BotLink.publish(c, file, "photo", "🖼️ $name")
        }
        return get(id)!!
    }

    /**
     * المشاريع التي رسمها المستخدم بإيده بالمحرر تظهر بالمعرض كأعمال قابلة للتحرير (مع صورتها المصغرة).
     * المشاريع المحذوفة من القرص تنعلم «غير قابلة للتحرير» بدل ما تختفي أعمالها.
     */
    fun sync() {
        val projects = File(c.filesDir, "projects").listFiles { f -> File(f, "project.json").isFile }.orEmpty()
        val known = readableDatabase.rawQuery("SELECT project_id FROM works WHERE project_id IS NOT NULL", null)
            .use { cur -> buildSet { while (cur.moveToNext()) add(cur.getString(0)) } }
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (d in projects) if (d.name !in known) {
                val meta = runCatching { com.vibetoon.domain.project.ProjectJson.decodeMeta(File(d, "project.json").readText()).getOrThrow() }.getOrNull() ?: continue
                db.insert("works", null, ContentValues().apply {
                    put("id", newId()); put("name", meta.name); put("project_id", d.name); put("kind", "project"); put("origin", "manual")
                    put("thumb", File(d, "thumbnail.png").path); put("created", meta.createdAt.takeIf { it > 0 } ?: d.lastModified())
                    put("updated", meta.updatedAt.takeIf { it > 0 } ?: d.lastModified())
                })
            }
            // صورة المشروع المصغرة أحدث من صورتنا؟ (المستخدم كمل الرسمة بإيده)
            for (d in projects) {
                val t = File(d, "thumbnail.png")
                if (t.isFile) db.execSQL("UPDATE works SET thumb = ?, updated = MAX(updated, ?) WHERE project_id = ? AND (thumb IS NULL OR origin = 'manual')", arrayOf(t.path, t.lastModified(), d.name))
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    // ------------------------------------------------------------------ إدارة

    fun rename(id: String, name: String) {
        val n = name.trim().take(80); if (n.isEmpty()) return
        update(id) { put("name", n); put("updated", System.currentTimeMillis()) }
        // اسم المشروع الأصلي يتبع اسم العمل (إذا موجود)
        get(id)?.projectId?.takeIf { projectExists(it) }?.let { pid -> runCatching { com.vibetoon.data.ProjectRepository(c).rename(pid, n) } }
    }

    fun move(ids: Collection<String>, folder: String?) {
        val db = writableDatabase
        db.beginTransaction()
        try { for (id in ids) db.update("works", ContentValues().apply { if (folder == null) putNull("folder") else put("folder", folder) }, "id = ?", arrayOf(id)); db.setTransactionSuccessful() }
        finally { db.endTransaction() }
    }

    fun createFolder(name: String): Folder? {
        val n = name.trim().take(40); if (n.isEmpty()) return null
        val f = Folder("f-" + System.currentTimeMillis().toString(36), n, System.currentTimeMillis())
        writableDatabase.insert("folders", null, ContentValues().apply { put("id", f.id); put("name", f.name); put("created", f.created) })
        return f
    }

    fun renameFolder(id: String, name: String) { name.trim().take(40).takeIf { it.isNotEmpty() }?.let { n -> writableDatabase.update("folders", ContentValues().apply { put("name", n) }, "id = ?", arrayOf(id)) } }

    /** حذف مجلد: أعماله ترجع للمعرض العام (ما تنحذف). «رسماتي» ما ينحذف. */
    fun deleteFolder(id: String) {
        if (id == MINE) return
        writableDatabase.execSQL("UPDATE works SET folder = NULL WHERE folder = ?", arrayOf(id))
        writableDatabase.delete("folders", "id = ?", arrayOf(id))
    }

    /**
     * حذف أعمال من المعرض. [withProjects] = true فقط بعد تأكيد صريح: يحذف المشاريع الأصلية وملفاتها أيضاً.
     * بدونه: العمل يختفي من المعرض والمشروع يبقى (ويرجع يظهر كعمل يدوي بعد المزامنة إلا إذا انحذف).
     */
    fun delete(ids: Collection<String>, withProjects: Boolean) {
        for (id in ids) {
            val w = get(id) ?: continue
            if (withProjects && w.projectId != null) {
                runCatching { com.vibetoon.data.ProjectRepository(c).delete(w.projectId) }
                File(c.filesDir, "shakhbat/paint/${w.projectId}.json").delete()
            }
            w.thumb?.let { File(it) }?.takeIf { it.parentFile == thumbsDir }?.delete()
            // ملفات منتجة داخل مجلد التطبيق (صور مولدة/فيديوهات) تنحذف ويا العمل؛ الملفات بالمعرض العام للهاتف ما تنلمس
            w.file?.let { File(it) }?.takeIf { it.path.startsWith(c.filesDir.path) && (withProjects || w.projectId == null) }?.delete()
            writableDatabase.delete("works", "id = ?", arrayOf(id))
            if (!withProjects && w.projectId != null) hidden(w.projectId)
        }
    }

    /** مشروع حذف المستخدم عمله من المعرض بدون حذف المشروع: ما يرجع يظهر تلقائياً بالمزامنة. */
    private fun hidden(projectId: String) {
        writableDatabase.insert("works", null, ContentValues().apply {
            put("id", "hidden-$projectId"); put("name", ""); put("project_id", projectId); put("kind", "hidden"); put("origin", "manual")
            put("created", 0L); put("updated", 0L); put("state", "hidden")
        })
    }

    private inline fun update(id: String, block: ContentValues.() -> Unit) { writableDatabase.update("works", ContentValues().apply(block), "id = ?", arrayOf(id)) }

    private fun saveThumb(id: String, bmp: Bitmap): String {
        val f = File(thumbsDir, "$id.png"); val tmp = File(thumbsDir, "$id.tmp")
        tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
        tmp.renameTo(f)
        return f.path
    }

    companion object {
        const val MINE = "mine"
        val KIND_AR = mapOf("drawing" to "رسمة", "sketch" to "سكتش", "character" to "شخصية", "background" to "خلفية", "animation" to "تحريك",
            "video" to "فيديو", "frames" to "تسلسل PNG", "reference" to "صورة مرجعية", "project" to "مشروع")
        @Volatile private var inst: Works? = null
        fun get(c: Context): Works = inst ?: synchronized(this) { inst ?: Works(c.applicationContext).also { inst = it } }
        private fun newId() = "w-" + System.currentTimeMillis().toString(36) + "-" + (Math.random() * 1e6).toLong().toString(36)
    }
}
