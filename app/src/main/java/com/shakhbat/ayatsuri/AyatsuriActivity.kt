package com.shakhbat.ayatsuri

import android.app.NativeActivity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.FileObserver
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.MimeTypeMap
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger

/**
 * محرر أياتسوري الأصلي (Rust + egui + wgpu) على الأندرويد. المحرر نفسه بمكتبة libayatsuri_android.so ويشتغل
 * بخيطه الخاص؛ هذا النشاط يعطيه نوافذ الملفات اللي يطلبها من rfd (بديل شخبط بـ ayatsuri/shakhbat/rfd-android):
 *
 * - فتح: نافذة الأندرويد، ونسخ الملف لمجلد داخلي باسمه الحقيقي (المحرر يعرف النوع من الامتداد) ونرجع المسار.
 * - حفظ: نختار المكان بنافذة الأندرويد ونرجع مسار داخلي بنفس الاسم؛ كل ما المحرر يكتب الملف أو يبدله
 *   بإعادة تسمية، المراقب ينسخه للمكان المختار.
 * - مجلد: نفس الشي لكل ملف ينكتب جوة المجلد (التصدير والرسم المتسلسل).
 *
 * هذي الدوال تنطلب من خيط المحرر وتنتظر لحد ما المستخدم يختار؛ ما تنطلب أبداً من خيط الواجهة.
 */
class AyatsuriActivity : NativeActivity() {
    private val main = Handler(Looper.getMainLooper())
    private val nextRequest = AtomicInteger(4100)
    private val waiting = HashMap<Int, (Int, Intent?) -> Unit>()
    /** المراقبات لازم تبقى بذاكرة، وإلا تنمسح وتوقف. */
    private val observers = ArrayList<FileObserver>()
    /** المجلدات الداخلية اللي تمثل مجلداً اختاره المستخدم، حتى «افتح المجلد» يفتح الأصلي. */
    private val mirrors = HashMap<String, Uri>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        synchronized(waiting) { waiting.remove(requestCode) }?.invoke(resultCode, data)
    }

    /** يفتح نافذة ويستنى نتيجتها (من خيط المحرر فقط). */
    private fun await(build: () -> Intent): Pair<Int, Intent?> {
        check(Looper.myLooper() != Looper.getMainLooper()) { "ayatsuri file dialogs must not run on the UI thread" }
        val done = CountDownLatch(1)
        var result: Pair<Int, Intent?> = RESULT_CANCELED to null
        val code = nextRequest.incrementAndGet()
        synchronized(waiting) { waiting[code] = { r, d -> result = r to d; done.countDown() } }
        main.post {
            runCatching {
                @Suppress("DEPRECATION") startActivityForResult(build(), code)
            }.onFailure {
                Log.w(TAG, "could not open the picker", it)
                synchronized(waiting) { waiting.remove(code) }
                done.countDown()
            }
        }
        done.await()
        return result
    }

    private fun mimeOf(ext: String): String? = when (ext.lowercase()) {
        "json" -> "application/json"
        "psd", "psb" -> "image/vnd.adobe.photoshop"
        else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase())
    }

    private fun nameOf(uri: Uri): String =
        runCatching { contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } }
            .getOrNull()?.takeIf { it.isNotBlank() } ?: (uri.lastPathSegment?.substringAfterLast('/') ?: "file")

    private fun fresh(kind: String): File = File(cacheDir, "ayatsuri/$kind/${System.nanoTime()}").apply { mkdirs() }

    /** من rfd: pick_file / pick_files. يرجع المسارات سطر لكل ملف، أو null إذا ألغى. */
    @Suppress("unused")
    fun shakhbatPickFile(title: String, extensions: String, multiple: Boolean): String? {
        val (code, data) = await {
            Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple).putExtra(Intent.EXTRA_TITLE, title)
        }
        if (code != RESULT_OK || data == null) return null
        val uris = buildList {
            data.clipData?.let { c -> for (i in 0 until c.itemCount) add(c.getItemAt(i).uri) }
            if (isEmpty()) data.data?.let(::add)
        }
        val dir = fresh("open")
        val paths = uris.mapNotNull { uri ->
            runCatching {
                val out = File(dir, nameOf(uri))
                contentResolver.openInputStream(uri)!!.use { i -> out.outputStream().use { o -> i.copyTo(o) } }
                out.absolutePath
            }.onFailure { Log.w(TAG, "could not read $uri", it) }.getOrNull()
        }
        return paths.joinToString("\n").ifEmpty { null }
    }

    /** من rfd: save_file. يرجع مسار داخلي يتنسخ للمكان المختار كل ما ينكتب. */
    @Suppress("unused")
    fun shakhbatSaveFile(title: String, fileName: String, extensions: String): String? {
        val ext = fileName.substringAfterLast('.', "").ifEmpty { extensions.split(',').firstOrNull().orEmpty() }
        val name = if (fileName.isNotEmpty()) fileName else "untitled" + (if (ext.isNotEmpty()) ".$ext" else "")
        val (code, data) = await {
            Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType(mimeOf(ext) ?: "application/octet-stream").putExtra(Intent.EXTRA_TITLE, name)
        }
        val target = data?.data
        if (code != RESULT_OK || target == null) return null
        val chosen = nameOf(target)
        val local = File(fresh("save"), if (chosen.contains('.')) chosen else name)
        watch(local.parentFile!!) { f -> if (f.name == local.name) copyOut(f, target) }
        return local.absolutePath
    }

    /** من rfd: pick_folder. يرجع مجلد داخلي؛ كل ملف ينكتب بيه يتنسخ للمجلد المختار. */
    @Suppress("unused")
    fun shakhbatPickFolder(title: String): String? {
        val (code, data) = await { Intent(Intent.ACTION_OPEN_DOCUMENT_TREE) }
        val tree = data?.data
        if (code != RESULT_OK || tree == null) return null
        runCatching { contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        val local = fresh("folder")
        mirrors[local.absolutePath] = tree
        val treeDoc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        watch(local) { f ->
            runCatching {
                val mime = mimeOf(f.extension) ?: "application/octet-stream"
                val doc = DocumentsContract.createDocument(contentResolver, treeDoc, mime, f.name) ?: error("createDocument")
                copyOut(f, doc)
            }.onFailure { Log.w(TAG, "could not mirror ${f.name}", it) }
        }
        return local.absolutePath
    }

    /** من render.rs (open_folder): يفتح المجلد الأصلي اللي اختاره المستخدم. */
    @Suppress("unused")
    fun shakhbatReveal(path: String): String {
        val tree = mirrors.entries.firstOrNull { path.startsWith(it.key) }?.value ?: return ""
        main.post {
            runCatching {
                val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(doc, DocumentsContract.Document.MIME_TYPE_DIR).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            }.onFailure { Log.w(TAG, "could not open the folder", it) }
        }
        return ""
    }

    private fun copyOut(f: File, target: Uri) {
        runCatching {
            contentResolver.openOutputStream(target, "wt")!!.use { o -> f.inputStream().use { i -> i.copyTo(o) } }
            Log.i(TAG, "saved ${f.name} (${f.length()} bytes)")
        }.onFailure { Log.w(TAG, "could not save ${f.name}", it) }
    }

    /** يراقب مجلد: ملف انسدّ بعد كتابة، أو انتقل له بإعادة تسمية (الحفظ الآمن). */
    private fun watch(dir: File, onWritten: (File) -> Unit) {
        @Suppress("DEPRECATION")
        val o = object : FileObserver(dir.absolutePath, CLOSE_WRITE or MOVED_TO) {
            override fun onEvent(event: Int, path: String?) {
                if (path == null || path.contains(".tmp") || path.startsWith(".")) return
                val f = File(dir, path)
                if (f.isFile) onWritten(f)
            }
        }
        o.startWatching()
        observers += o
    }

    override fun onDestroy() {
        observers.forEach { it.stopWatching() }
        super.onDestroy()
    }

    private companion object { const val TAG = "ayatsuri" }
}
