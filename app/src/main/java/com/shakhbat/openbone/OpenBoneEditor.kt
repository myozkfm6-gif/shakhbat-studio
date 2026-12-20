package com.shakhbat.openbone

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.mersam.android.ui.Chip
import com.mersam.android.ui.LocalPal
import com.mersam.android.ui.Page
import java.io.ByteArrayInputStream
import java.io.File

/** خادم الأصول المحلي للمحرر: "/" ← assets/openbone/editor (المحرر يستعمل مسارات مطلقة /assets و/examples). */
internal object EditorAssets {
    const val HOST = "appassets.androidplatform.net"
    const val ROOT = "https://$HOST/"
    private const val DIR = "openbone/editor/"

    fun mime(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
        "html" -> "text/html"; "js", "mjs" -> "text/javascript"; "css" -> "text/css"; "json", "obone", "webmanifest" -> "application/json"
        "svg" -> "image/svg+xml"; "png" -> "image/png"; "jpg", "jpeg" -> "image/jpeg"; "webp" -> "image/webp"; "gif" -> "image/gif"; "ico" -> "image/x-icon"
        "wasm" -> "application/wasm"; "woff2" -> "font/woff2"; "woff" -> "font/woff"; "ttf" -> "font/ttf"; "otf" -> "font/otf"
        "mp3" -> "audio/mpeg"; "ogg" -> "audio/ogg"; "wav" -> "audio/wav"; "m4a" -> "audio/mp4"; "task", "tflite", "bin", "obonb" -> "application/octet-stream"
        else -> "application/octet-stream"
    }

    /** نص JS آمن داخل <script> (يهرب الاقتباس والشرطة و< حتى ما ينكسر الوسم). */
    fun js(v: String): String = buildString {
        append('"'); v.forEach { c -> when (c) { '"' -> append("\\\""); '\\' -> append("\\\\"); '<' -> append("\\u003c"); '\n' -> append("\\n"); '\r' -> append("\\r"); else -> append(c) } }; append('"')
    }

    /** يحذف الجلسة المحفوظة تلقائياً بالمحرر (بعد ما ياخذ منها نسخة) ثم يفتح المثال المطلوب. */
    fun resetPage(next: String) = """<!doctype html><meta charset="utf-8"><body style="background:#111"><script>
var r=indexedDB.open("keyval-store");r.onupgradeneeded=function(){r.result.createObjectStore("keyval")};
r.onsuccess=function(){var db=r.result;try{var t=db.transaction("keyval","readwrite"),s=t.objectStore("keyval"),g=s.get("openbone.autosave");
g.onsuccess=function(){if(g.result)s.put(g.result,"shakhbat.autosave.backup");s.delete("openbone.autosave")};
t.oncomplete=function(){location.replace(${js(next)})};t.onerror=t.oncomplete;}catch(e){location.replace(${js(next)})}};
r.onerror=function(){location.replace(${js(next)})};</script>"""

    fun handler(ctx: android.content.Context) = WebViewAssetLoader.PathHandler { path ->
        val p = path.substringBefore('?').ifEmpty { "index.html" }
        if (p == "__shakhbat/reset.html") return@PathHandler null // تنخدم من shouldInterceptRequest (تحتاج الاستعلام)
        if (p == "__shakhbat/bridge.js") return@PathHandler WebResourceResponse("text/javascript", "utf-8", ctx.assets.open("shakhbat/openbone-bridge.js"))
        if (p == "__shakhbat/ar.js") return@PathHandler WebResourceResponse("text/javascript", "utf-8", ctx.assets.open("shakhbat/openbone-ar.js"))
        val file = if (p.endsWith("/")) p + "index.html" else p
        val direct = runCatching { ctx.assets.open(DIR + file) }.getOrNull()
        val fallback = if (direct == null && !file.contains('.')) runCatching { ctx.assets.open(DIR + "index.html") }.getOrNull() else null
        val stream = direct ?: fallback ?: return@PathHandler null
        if (file.endsWith("index.html") || !file.contains('.')) {
            // نحقن الجسر قبل كود المحرر (بدون تعديل ملف المحرر الأصلي)
            val html = stream.use { it.readBytes().toString(Charsets.UTF_8) }.replaceFirst("<head>", "<head><script src=\"/__shakhbat/ar.js\"></script><script src=\"/__shakhbat/bridge.js\"></script>")
            WebResourceResponse("text/html", "utf-8", ByteArrayInputStream(html.toByteArray()))
        } else WebResourceResponse(mime(file), null, stream)
    }
}

/**
 * المحرر الأصلي الكامل لـ OpenBone (Solid.js، بناؤه من المصدر الأصلي وقت البناء) داخل التطبيق.
 * كل أدواته الأصلية: العظام، المفاتيح، الشبكات والأوزان، IK، الفيزياء، الجزيئات، آلات الحالة، السكربتات،
 * الاستيراد والتصدير. الحفظ والتصدير يرجعون للتطبيق عبر الجسر.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun OpenBoneEditorScreen(go: (Page) -> Unit) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    var note by remember { mutableStateOf<String?>(null) }
    var arabic by remember { mutableStateOf(ctx.getSharedPreferences("openbone", 0).getBoolean("arabic", true)) }
    var chooser by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        chooser?.onReceiveValue(uris.toTypedArray()); chooser = null
    }
    val pendingProject = remember { OpenBoneHandoff.pending.also { OpenBoneHandoff.pending = null } }
    val pendingExample = remember { OpenBoneHandoff.pendingExample.also { OpenBoneHandoff.pendingExample = null } }

    val web = remember {
        WebView(ctx).apply {
            val loader = WebViewAssetLoader.Builder().setDomain(EditorAssets.HOST).addPathHandler("/", EditorAssets.handler(ctx)).build()
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.setSupportZoom(false)
            settings.mediaPlaybackRequiresUserGesture = false
            addJavascriptInterface(object {
                @JavascriptInterface fun save(name: String, mime: String, b64: String) {
                    val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrElse { post { note = "تعذر قراءة الملف" }; return }
                    val msg = runCatching { EditorSaves.save(ctx, name, mime, bytes, pendingExample) }.getOrElse { "تعذر الحفظ: ${it.message}" }
                    post { note = msg }
                }
                @JavascriptInterface fun error(m: String) { post { note = "خطأ بالمحرر: ${m.take(160)}" } }
                @JavascriptInterface fun ready() { android.util.Log.i("MERSAM", "obedit bridge ready") }
                @JavascriptInterface fun openLink(url: String) {
                    if (url.startsWith("https://")) post { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
                }
            }, "ShakhbatBridge")
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    val u = request.url
                    if (u.host == EditorAssets.HOST && u.path == "/__shakhbat/reset.html")
                        return WebResourceResponse("text/html", "utf-8", ByteArrayInputStream(EditorAssets.resetPage(u.getQueryParameter("next") ?: "/").toByteArray()))
                    return loader.shouldInterceptRequest(u)
                }
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val u = request.url
                    if (u.host == EditorAssets.HOST) return false
                    if (u.scheme == "https") runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, u)) }
                    return true // المحرر ما يطلع لمواقع ثانية
                }
                override fun onPageFinished(view: WebView, url: String) {
                    android.util.Log.i("MERSAM", "obedit page ${Uri.parse(url).path}")
                    view.evaluateJavascript("window.__shakhbatLang && window.__shakhbatLang($arabic)", null)
                    val proj = pendingProjectHolder.getAndSet(null) ?: return
                    // المحرر يكمل تهيئته بعد التحميل: نعطيه لحظة ثم «نسقط» الملف عليه
                    view.postDelayed({
                        val b64 = Base64.encodeToString(proj.second, Base64.NO_WRAP)
                        view.evaluateJavascript("window.__shakhbatOpen(${EditorAssets.js(proj.first + ".obone")}, \"$b64\")", null)
                    }, 1800)
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(m: android.webkit.ConsoleMessage): Boolean {
                    if (m.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR) android.util.Log.w("MERSAM", "obedit console ${m.message().take(200)}")
                    return true
                }
                override fun onShowFileChooser(v: WebView, cb: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                    chooser?.onReceiveValue(null); chooser = cb
                    runCatching { pick.launch(arrayOf("*/*")) }.onFailure { cb.onReceiveValue(null); chooser = null }
                    return true
                }
            }
            pendingProjectHolder.set(pendingProject)
            val url = when {
                pendingExample != null -> EditorAssets.ROOT + "__shakhbat/reset.html?next=" + Uri.encode("/?example=" + pendingExample.removeSuffix(".obone"))
                else -> EditorAssets.ROOT
            }
            loadUrl(url)
        }
    }
    val activity = remember { generateSequence(ctx) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<android.app.Activity>().firstOrNull() }
    val startOrientation = remember { activity?.requestedOrientation ?: android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    var landscape by remember { mutableStateOf(false) }
    val full by com.mersam.android.ui.MersamActivity.immersive.collectAsState()
    // المحرر يحتاج مساحة: يفتح بملء الشاشة (زر الرجوع أو زر التصغير يرجّع الأشرطة)
    // والمحرر مصمم لشاشة عريضة: يفتح بالوضع الأفقي (زر «عمودي» يرجعه)
    LaunchedEffect(Unit) {
        com.mersam.android.ui.MersamActivity.immersive.value = true
        if (ctx.resources.configuration.screenWidthDp < 900) { landscape = true; activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE }
    }
    DisposableEffect(Unit) {
        onDispose {
            chooser?.onReceiveValue(null); web.stopLoading(); web.destroy()
            com.mersam.android.ui.MersamActivity.immersive.value = false
            activity?.requestedOrientation = startOrientation
        }
    }
    fun rotate() {
        landscape = !landscape
        activity?.requestedOrientation = if (landscape) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else startOrientation
    }
    fun lang() {
        arabic = !arabic; ctx.getSharedPreferences("openbone", 0).edit().putBoolean("arabic", arabic).apply()
        web.evaluateJavascript("window.__shakhbatLang && window.__shakhbatLang($arabic)", null)
    }

    Column(Modifier.fillMaxSize().padding(vertical = if (full) 0.dp else 6.dp)) {
        Row(
            Modifier.fillMaxWidth().background(if (full) p.surface2 else androidx.compose.ui.graphics.Color.Transparent).horizontalScroll(rememberScrollState())
                .padding(horizontal = if (full) 6.dp else 0.dp, vertical = if (full) 3.dp else 0.dp).padding(bottom = if (full) 0.dp else 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!full) Text("محرر OpenBone الكامل", color = p.text, fontSize = 16.sp)
            Chip(if (full) "⤡ تصغير" else "⤢ ملء الشاشة") { com.mersam.android.ui.MersamActivity.immersive.value = !full }
            Chip(if (landscape) "▯ عمودي" else "▭ أفقي") { rotate() }
            Chip(if (arabic) "ع → EN" else "EN → ع") { lang() }
            Chip("↩ الغرفة") { go(Page.OPENBONE) }
        }
        note?.let { Text(it, color = p.text, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(p.surface2).padding(8.dp)) }
        // مساحة العمل تبقى من اليسار لليمين (خطوط زمنية ومحاور) — النصوص فقط تتعرب
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(if (full) 0.dp else 14.dp))) {
            AndroidView(factory = { (web.parent as? android.view.ViewGroup)?.removeView(web); web }, modifier = Modifier.fillMaxSize())
        }
    }
}

private val pendingProjectHolder = java.util.concurrent.atomic.AtomicReference<Pair<String, ByteArray>?>(null)

/** وين يروح الي يحفظه المحرر. */
internal object EditorSaves {
    fun save(ctx: android.content.Context, name: String, mime: String, bytes: ByteArray, origin: String?): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext == "obone" || ext == "obonb") {
            val f = OpenBoneLibrary.saveProject(ctx, name.substringBeforeLast('.'), bytes, origin)
            return "✓ انحفظ المشروع ${f.name} بمكتبة غرفة العظام (ونسخة احتياطية للقديم)."
        }
        val dir = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "openbone-exports").apply { mkdirs() }
        val safe = name.replace(Regex("[\\\\/:*?\"<>|]+"), "_").ifBlank { "openbone-export" }
        val f = File(dir, safe).let { if (it.exists()) File(dir, "${System.currentTimeMillis() / 1000}-$safe") else it }
        f.writeBytes(bytes)
        val m = mime.ifBlank { EditorAssets.mime(safe) }
        val media = m.startsWith("image/") || m.startsWith("video/")
        if (media) {
            val kind = when { m.startsWith("video/") -> "video"; m == "image/gif" || ext == "apng" -> "animation"; else -> "drawing" }
            com.shakhbat.data.Works.get(ctx).addFile("OpenBone: ${f.nameWithoutExtension}", kind, "محرر OpenBone", f)
            val phone = com.shakhbat.sceneui.publishToPhoneGallery(ctx, f, m)
            return "✓ انحفظ ${f.name} بمعرض الشخابيط" + if (phone) " وبمعرض الهاتف." else "."
        }
        return "✓ انحفظ ${f.name} بمجلد التطبيق: ${dir.path}"
    }
}
