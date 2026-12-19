package com.shakhbat.haykal

import android.annotation.SuppressLint
import android.content.Context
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.mersam.android.ui.Chip
import com.mersam.android.ui.LocalPal
import com.mersam.android.ui.MersamActivity
import com.mersam.android.ui.Page
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/**
 * خادم أصول محرر «هيكل»: "/" ← assets/rigby2d/editor (المحرر يستعمل مسارات مطلقة /assets و/mediapipe و/pyodide).
 * نطاق مستقل عن محرر OpenBone حتى تبقى ذاكرة كل محرر (الحفظ التلقائي، التفضيلات) منفصلة.
 */
internal object HaykalAssets {
    const val HOST = "haykal.appassets.androidplatform.net"
    const val ROOT = "https://$HOST/"
    const val DIR = "rigby2d/editor/"

    fun mime(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
        "html" -> "text/html"; "js", "mjs" -> "text/javascript"; "css" -> "text/css"; "json", "webmanifest", "map" -> "application/json"
        "svg" -> "image/svg+xml"; "png" -> "image/png"; "jpg", "jpeg" -> "image/jpeg"; "webp" -> "image/webp"; "gif" -> "image/gif"; "ico" -> "image/x-icon"
        "wasm" -> "application/wasm"; "woff2" -> "font/woff2"; "woff" -> "font/woff"; "ttf" -> "font/ttf"; "otf" -> "font/otf"
        "mp3" -> "audio/mpeg"; "ogg" -> "audio/ogg"; "wav" -> "audio/wav"; "m4a" -> "audio/mp4"; "mp4" -> "video/mp4"; "webm" -> "video/webm"
        "zip" -> "application/zip"; "py" -> "text/x-python"; "txt" -> "text/plain"
        else -> "application/octet-stream"
    }

    fun js(v: String): String = buildString {
        append('"'); v.forEach { c -> when (c) { '"' -> append("\\\""); '\\' -> append("\\\\"); '<' -> append("\\u003c"); '\n' -> append("\\n"); '\r' -> append("\\r"); else -> append(c) } }; append('"')
    }

    fun handler(ctx: Context) = WebViewAssetLoader.PathHandler { path ->
        val p = path.substringBefore('?').ifEmpty { "index.html" }
        if (p == "__shakhbat/bridge.js") return@PathHandler WebResourceResponse("text/javascript", "utf-8", ctx.assets.open("shakhbat/haykal-bridge.js"))
        val file = if (p.endsWith("/")) p + "index.html" else p
        val stream = runCatching { ctx.assets.open(DIR + file) }.getOrNull() ?: return@PathHandler null
        if (file.endsWith(".html")) {
            val html = stream.use { it.readBytes().toString(Charsets.UTF_8) }.replaceFirst("<head>", "<head><script src=\"/__shakhbat/bridge.js\"></script>")
            WebResourceResponse("text/html", "utf-8", ByteArrayInputStream(html.toByteArray()))
        } else WebResourceResponse(mime(file), null, stream)
    }
}

/** مشروع ينتظر الفتح بالمحرر (اسم + بايتات). تحطه الغرفة قبل ما تنتقل للمحرر. */
object HaykalHandoff { @Volatile var pending: Pair<String, ByteArray>? = null }

/** مكتبة مشاريع «هيكل» داخل التطبيق: ملفات .rigby، مع نسخة احتياطية للنسخة السابقة عند الحفظ فوقها. */
object HaykalLibrary {
    fun projectsDir(ctx: Context) = File(ctx.filesDir, "haykal/projects").apply { mkdirs() }
    fun exportsDir(ctx: Context) = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "haykal-exports").apply { mkdirs() }
    fun projects(ctx: Context): List<File> = projectsDir(ctx).listFiles { f -> f.extension == "rigby" }?.sortedByDescending { it.lastModified() } ?: emptyList()
    fun exports(ctx: Context): List<File> = exportsDir(ctx).listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList()
    fun safe(name: String) = name.replace(Regex("[\\\\/:*?\"<>|]+"), "_").trim().ifBlank { "مشروع" }

    fun saveProject(ctx: Context, name: String, bytes: ByteArray): File {
        val f = File(projectsDir(ctx), safe(name.removeSuffix(".rigby")) + ".rigby")
        if (f.exists()) {
            val bak = File(projectsDir(ctx), "backup").apply { mkdirs() }
            f.copyTo(File(bak, "${f.nameWithoutExtension}-${System.currentTimeMillis() / 1000}.rigby"), overwrite = true)
            bak.listFiles()?.sortedByDescending { it.lastModified() }?.drop(30)?.forEach { it.delete() }
        }
        f.writeBytes(bytes)
        return f
    }

    fun delete(f: File) { f.delete() }

    /** وين يروح الي يحفظه المحرر: المشاريع للمكتبة، الصور والفيديو للمعرض، والباقي (ZIP، JSON، .skel) لمجلد التصدير. */
    fun receive(ctx: Context, name: String, mime: String, bytes: ByteArray): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext == "rigby") return "✓ انحفظ المشروع ${saveProject(ctx, name, bytes).name} بمكتبة غرفة هيكل."
        val dir = exportsDir(ctx)
        val s = safe(name)
        val f = File(dir, s).let { if (it.exists()) File(dir, "${System.currentTimeMillis() / 1000}-$s") else it }
        f.writeBytes(bytes)
        val m = mime.ifBlank { HaykalAssets.mime(s) }.let { if (it == "application/octet-stream") HaykalAssets.mime(s) else it }
        if (m.startsWith("image/") || m.startsWith("video/")) {
            val kind = when { m.startsWith("video/") -> "video"; m == "image/gif" -> "animation"; else -> "drawing" }
            com.shakhbat.data.Works.get(ctx).addFile("هيكل: ${f.nameWithoutExtension}", kind, "محرر هيكل", f)
            val phone = com.shakhbat.sceneui.publishToPhoneGallery(ctx, f, m)
            return "✓ انحفظ ${f.name} بمعرض الشخابيط" + if (phone) " وبمعرض الهاتف." else "."
        }
        return "✓ انحفظ ${f.name} بمجلد تصدير هيكل."
    }
}

private val pendingOpen = AtomicReference<Pair<String, ByteArray>?>(null)

/**
 * محرر «هيكل» الكامل (مبني على Rigby2D، يُبنى من المصدر وقت البناء) داخل التطبيق: الإعداد والتحريك، العظام والشبكات
 * والأوزان، IK والقيود، الربط التلقائي، مزامنة الشفاه، الالتفاف 2.5D، تأثيرات الفيلم، آلات الحالة، الاستيراد (PSD، SVG،
 * PNG، Aseprite، Spine، DragonBones) والتصدير، بواجهة عربية كاملة. الحفظ والتصدير يرجعون للتطبيق عبر الجسر.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HaykalEditorScreen(go: (Page) -> Unit) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    var note by remember { mutableStateOf<String?>(null) }
    var chooser by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        chooser?.onReceiveValue(uris.toTypedArray()); chooser = null
    }
    val web = remember {
        pendingOpen.set(HaykalHandoff.pending.also { HaykalHandoff.pending = null })
        WebView(ctx).apply {
            val loader = WebViewAssetLoader.Builder().setDomain(HaykalAssets.HOST).addPathHandler("/", HaykalAssets.handler(ctx)).build()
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
                    val msg = runCatching { HaykalLibrary.receive(ctx, name, mime, bytes) }.getOrElse { "تعذر الحفظ: ${it.message}" }
                    android.util.Log.i("MERSAM", "haykal save $name ${bytes.size}")
                    post { note = msg }
                }
                @JavascriptInterface fun error(m: String) { android.util.Log.w("MERSAM", "haykal error ${m.take(200)}") }
                @JavascriptInterface fun ready() { android.util.Log.i("MERSAM", "haykal bridge ready") }
                @JavascriptInterface fun openLink(url: String) {
                    if (url.startsWith("https://")) post { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
                }
            }, "ShakhbatBridge")
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? = loader.shouldInterceptRequest(request.url)
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val u = request.url
                    if (u.host == HaykalAssets.HOST) return false
                    if (u.scheme == "https") runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, u)) }
                    return true
                }
                override fun onPageFinished(view: WebView, url: String) {
                    android.util.Log.i("MERSAM", "haykal page ${Uri.parse(url).path}")
                    val proj = pendingOpen.getAndSet(null) ?: return
                    view.postDelayed({
                        val b64 = Base64.encodeToString(proj.second, Base64.NO_WRAP)
                        val fn = if (proj.first.endsWith(".psd", true)) "__shakhbatImportPsd" else "__shakhbatOpen"
                        view.evaluateJavascript("window.$fn(${HaykalAssets.js(proj.first)}, \"$b64\")", null)
                        android.util.Log.i("MERSAM", "haykal open ${proj.first} ${proj.second.size}")
                    }, 2500)
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(m: android.webkit.ConsoleMessage): Boolean {
                    if (m.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR) android.util.Log.w("MERSAM", "haykal console ${m.message().take(200)}")
                    return true
                }
                override fun onShowFileChooser(v: WebView, cb: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                    chooser?.onReceiveValue(null); chooser = cb
                    runCatching { pick.launch(arrayOf("*/*")) }.onFailure { cb.onReceiveValue(null); chooser = null }
                    return true
                }
            }
            loadUrl(HaykalAssets.ROOT)
        }
    }
    val activity = remember { generateSequence(ctx) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<android.app.Activity>().firstOrNull() }
    val startOrientation = remember { activity?.requestedOrientation ?: android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    var landscape by remember { mutableStateOf(false) }
    val full by MersamActivity.immersive.collectAsState()
    LaunchedEffect(Unit) {
        MersamActivity.immersive.value = true
        if (ctx.resources.configuration.screenWidthDp < 900) { landscape = true; activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE }
    }
    DisposableEffect(Unit) {
        onDispose {
            chooser?.onReceiveValue(null); web.stopLoading(); web.destroy()
            MersamActivity.immersive.value = false
            activity?.requestedOrientation = startOrientation
        }
    }
    fun rotate() {
        landscape = !landscape
        activity?.requestedOrientation = if (landscape) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else startOrientation
    }
    Column(Modifier.fillMaxSize().padding(vertical = if (full) 0.dp else 6.dp)) {
        Row(
            Modifier.fillMaxWidth().background(if (full) p.surface2 else Color.Transparent).horizontalScroll(rememberScrollState())
                .padding(horizontal = if (full) 6.dp else 0.dp, vertical = if (full) 3.dp else 0.dp).padding(bottom = if (full) 0.dp else 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!full) Text("محرر هيكل", color = p.text, fontSize = 16.sp)
            Chip(if (full) "⤡ تصغير" else "⤢ ملء الشاشة") { MersamActivity.immersive.value = !full }
            Chip(if (landscape) "▯ عمودي" else "▭ أفقي") { rotate() }
            Chip("↩ الغرفة") { go(Page.HAYKAL) }
        }
        note?.let { Text(it, color = p.text, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(p.surface2).padding(8.dp)) }
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(if (full) 0.dp else 14.dp))) {
            AndroidView(factory = { (web.parent as? android.view.ViewGroup)?.removeView(web); web }, modifier = Modifier.fillMaxSize())
        }
    }
}
