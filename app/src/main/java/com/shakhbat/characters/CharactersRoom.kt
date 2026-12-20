package com.shakhbat.characters

import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.mersam.android.ui.Card
import com.mersam.android.ui.Chip
import com.mersam.android.ui.LocalPal
import com.mersam.android.ui.Page
import com.mersam.android.ui.Title
import com.shakhbat.characters.EngineCharacters.Character
import com.shakhbat.characters.EngineCharacters.Engine
import com.shakhbat.characters.EngineCharacters.Kind
import com.shakhbat.haykal.HaykalHandoff
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * غرفة «شخصيات المحركات»: كل شخصية بالمحركات الخمسة بمكان واحد. افتحها بشخبط (طبقات PSD)، أو بهيكل للعظام
 * (PSD أو مشاريع العرض)، أو شغّل فيديو سينفيغ المُخرج منها، أو شاركها. الكبيرة تتنزل عند الطلب.
 */
@OptIn(ExperimentalLayoutApi::class)
/** فلتر يجي من «غرف max»: يفتح الغرفة على شخصيات محرك واحد. */
object CharsFilter { @Volatile var engine: Engine? = null }

@Composable
fun CharactersRoom(go: (Page) -> Unit) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf<Engine?>(CharsFilter.engine.also { CharsFilter.engine = null }) }
    var note by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    val progress = remember { mutableStateMapOf<String, String>() }

    fun uriOf(f: File) = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)

    fun openShakhbat(c: Character) = scope.launch {
        val f = withContext(Dispatchers.IO) { runCatching { EngineCharacters.localFile(ctx, c) }.getOrNull() }
            ?: run { note = "الملف مو موجود على الجهاز"; return@launch }
        ctx.startActivity(Intent(ctx, com.vibetoon.MainActivity::class.java)
            .putExtra(com.vibetoon.MainActivity.EXTRA_IMPORT, uriOf(f).toString())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    fun openHaykal(c: Character) = scope.launch {
        val data = withContext(Dispatchers.IO) {
            runCatching {
                if (c.kind == Kind.HAYKAL) EngineCharacters.haykalDemo(ctx, c)
                else EngineCharacters.localFile(ctx, c)?.let { it.name to it.readBytes() }
            }.getOrNull()
        } ?: run { note = "تعذر تجهيز ${c.name} لهيكل"; return@launch }
        HaykalHandoff.pending = data
        go(Page.HAYKAL_EDITOR)
    }

    fun play(c: Character) = scope.launch {
        val v = c.video ?: return@launch
        val f = withContext(Dispatchers.IO) {
            File(EngineCharacters.dir(ctx, c), v.substringAfterLast('/')).also { f ->
                if (!f.exists()) { f.parentFile?.mkdirs(); ctx.assets.open(v).use { i -> f.outputStream().use { i.copyTo(it) } } }
            }
        }
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uriOf(f), "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
            .onFailure { note = "ما لكيت مشغل فيديو" }
    }

    fun share(c: Character) = scope.launch {
        val f = withContext(Dispatchers.IO) {
            runCatching {
                when (c.kind) {
                    Kind.HAYKAL -> EngineCharacters.haykalDemo(ctx, c)?.let { (n, b) -> File(EngineCharacters.dir(ctx, c).apply { mkdirs() }, n).apply { writeBytes(b) } }
                    Kind.SYNFIG -> File(EngineCharacters.dir(ctx, c).apply { mkdirs() }, c.main.substringAfterLast('/')).also { f ->
                        if (!f.exists()) ctx.assets.open(c.main).use { i -> f.outputStream().use { i.copyTo(it) } }
                    }
                    Kind.PSD -> EngineCharacters.localFile(ctx, c)
                }
            }.getOrNull()
        } ?: run { note = "تعذرت المشاركة"; return@launch }
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/octet-stream")
            .putExtra(Intent.EXTRA_STREAM, uriOf(f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), f.name))
    }

    fun download(c: Character) {
        if (progress.containsKey(c.id)) return
        progress[c.id] = "يبدأ التنزيل…"
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    EngineCharacters.download(ctx, c) { got, total ->
                        progress[c.id] = "ينزل ${got / 1_000_000} من ${total / 1_000_000} م.ب"
                    }
                }
            }
            progress.remove(c.id)
            note = r.fold({ "✓ نزلت ${c.name} ($it ملف)" }, { "تعذر تنزيل ${c.name}: ${it.message}" })
            tick++
        }
    }

    val list = remember(filter) { EngineCharacters.all.filter { filter == null || it.engine == filter } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title("شخصيات المحركات", "${EngineCharacters.all.size} شخصية ومشهداً من PSD2Live وهيكل وسينفيغ وأومامو")
        Card {
            Text("كل شخصية تنفتح بالمحرك الي يناسبها: ملفات الطبقات (PSD) تنفتح بشخبط مشروعاً بطبقاته، أو بهيكل حتى تركّب لها عظاماً وتحركها. مشاريع هيكل تنفتح كاملة بعظامها وحركاتها. مشاهد سينفيغ أُخرجت بمحرك سينفيغ نفسه فيديوهات تشوفها هنا، وملفاتها الأصلية محفوظة للمشاركة.", color = p.text2, fontSize = 13.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                Chip("الكل", selected = filter == null) { filter = null }
                Engine.entries.forEach { e -> Chip(e.label, selected = filter == e) { filter = e } }
            }
        }
        note?.let { Card { Text(it, color = p.text, fontSize = 13.sp) } }

        list.forEach { c ->
            val ready = remember(c.id, tick) { EngineCharacters.downloaded(ctx, c) }
            Card {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val bmp = remember(c.id) { runCatching { ctx.assets.open(c.thumb).use { BitmapFactory.decodeStream(it) } }.getOrNull() }
                    bmp?.let { Image(it.asImageBitmap(), c.name, Modifier.size(88.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop) }
                    Column(Modifier.weight(1f)) {
                        Text(c.name, color = p.text, fontSize = 16.sp)
                        Text("${c.engine.label} · ${c.license}", color = p.accent, fontSize = 11.sp)
                        Text(c.about, color = p.text2, fontSize = 12.sp)
                        Text(c.credit, color = p.text2, fontSize = 10.sp)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    val busy = progress[c.id]
                    // الدمية الجاهزة مضمّنة بالتطبيق: تتحرك فوراً بدون أي تنزيل
                    c.rig?.let { rig -> Chip("🎭 حرّكها بـPSD2Live") { com.shakhbat.psd2live.P2lOpen.asset = rig; go(Page.PSD2LIVE) } }
                    when {
                        busy != null -> Text(busy, color = p.text, fontSize = 12.sp)
                        !ready -> Chip("⬇ ملف PSD الأصلي للتعديل (اختياري، ${(c.pack?.bytes ?: 0) / 1_000_000} م.ب)") { download(c) }
                        else -> {
                            if (c.kind == Kind.PSD) Chip("🎨 افتح بشخبط") { openShakhbat(c) }
                            if (c.kind == Kind.PSD || c.kind == Kind.HAYKAL) Chip("🦴 افتح بهيكل") { openHaykal(c) }
                            if (c.video != null) Chip("▶ شغّل الفيديو") { play(c) }
                            Chip("↗ شارك") { share(c) }
                            if (!c.bundled) Chip("🗑 احذف التنزيل") { EngineCharacters.remove(ctx, c); tick++ }
                        }
                    }
                }
            }
        }
        Card {
            Text("المصادر والتراخيص", color = p.text, fontSize = 15.sp)
            Text("PSD2Live: أمثلة CC0-1.0 (فتاة الحوت CC-BY-NC-4.0: غير تجاري). هيكل: عروض Rigby2D بإذن فريقها، © Rigby2D. سينفيغ وأومامو: GPL-3.0 بموافقة أصحابها. التفاصيل بشاشة التراخيص وبملف THIRD_PARTY_NOTICES.", color = p.text2, fontSize = 12.sp)
        }
    }
}
