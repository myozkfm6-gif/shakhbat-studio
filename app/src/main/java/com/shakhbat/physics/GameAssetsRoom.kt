package com.shakhbat.physics

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mersam.android.ai.ProviderStore
import com.mersam.android.diag.ErrorCenter
import com.mersam.android.ui.Card
import com.mersam.android.ui.Chip
import com.mersam.android.ui.LIcon
import com.mersam.android.ui.LocalPal
import com.mersam.android.ui.PrimaryButton
import com.mersam.util.Json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * غرفة أصول الألعاب: تحول رسوماتك لأصول جاهزة لمحركات الألعاب (حسابياً على السيرفر، بدون نماذج):
 * بلاطة ← أطلس 47 بلاطة تلقائي (Autotile)، رسمة ← خريطة عمودية للإضاءة 2D، صور ← أطلس واحد ويا JSON.
 * أجزاء مكيّفة من GameAssetStudio (MIT). تصدير البكسل لـAseprite/Godot موجود باستوديو البكسل.
 */
@Composable
fun GameAssetsRoom() {
    val ctx = LocalContext.current
    val p = LocalPal.current
    val scope = rememberCoroutineScope()
    val client = remember { ProviderStore.get(ctx).teamClient() }
    var busy by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var ts by remember { mutableStateOf(32) }
    var lastFiles by remember { mutableStateOf<List<File>>(emptyList()) }

    fun read(uri: android.net.Uri): ByteArray = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.also { require(it.size <= 15 shl 20) { "الصورة أكبر من 15 م.ب" } } ?: error("ما انقرت الصورة")
    fun dec(b64: String) = java.util.Base64.getDecoder().decode(b64)

    fun run(label: String, block: suspend (com.shakhbat.team.TeamClient, File) -> Pair<String, List<File>>) {
        val tc = client ?: run { note = "⚠️ الغرفة تحتاج سيرفر شخبط (اربطه من «النماذج والاتصال»)."; return }
        scope.launch {
            busy = label; note = null
            runCatching {
                withContext(Dispatchers.IO) {
                    val out = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "game_assets/${System.currentTimeMillis() / 1000}").apply { mkdirs() }
                    block(tc, out)
                }
            }.onSuccess { (msg, files) ->
                note = "✓ $msg\nانحفظ: ${files.joinToString("، ") { it.name }}"; lastFiles = files
                files.firstOrNull { it.extension == "png" }?.let { f -> preview = BitmapFactory.decodeFile(f.path) }
            }.onFailure { e -> ErrorCenter.report("غرفة أصول الألعاب", label, e, ErrorCenter.Severity.WARNING); note = "⚠️ " + ErrorCenter.mask(e.message ?: e.javaClass.simpleName) }
            busy = null
        }
    }

    val pickTile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) run("دا أسوي 47 بلاطة…") { tc, out ->
            val r = tc.assetsAutotile(read(uri), ts)
            val png = File(out, "autotile47.png").apply { writeBytes(dec(r.str("atlas_png_b64"))) }
            val js = File(out, "autotile47.json").apply { writeText(Json.write(r.obj("meta")?.m ?: emptyMap<String, Any?>())) }
            r.str("say") to listOf(png, js)
        }
    }
    val pickNormal = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) run("دا أطلع الخريطة العمودية…") { tc, out ->
            val r = tc.assetsNormal(read(uri))
            val lit = File(out, "lit_preview.png").apply { writeBytes(dec(r.str("lit_png_b64"))) }
            val n = File(out, "normal.png").apply { writeBytes(dec(r.str("normal_png_b64"))) }
            val h = File(out, "height.png").apply { writeBytes(dec(r.str("height_png_b64"))) }
            r.str("say") to listOf(lit, n, h)
        }
    }
    val pickMany = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) run("دا أرص ${uris.size} صورة بأطلس…") { tc, out ->
            val r = tc.assetsAtlas(uris.take(200).mapIndexed { i, u -> "sprite_$i" to read(u) })
            val png = File(out, "atlas.png").apply { writeBytes(dec(r.str("atlas_png_b64"))) }
            val js = File(out, "atlas.json").apply { writeText(Json.write(r.obj("meta")?.m ?: emptyMap<String, Any?>())) }
            val fill = r.obj("meta")?.obj("meta")?.num("fill") ?: 0.0
            "رصيت ${uris.size} صورة بأطلس واحد (امتلاء ${(fill * 100).toInt()}%) ويا JSON يقراه Phaser/Pixi/Godot." to listOf(png, js)
        }
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LIcon("grid-3x3", Color(0xFFF97316), 26.dp); Spacer(Modifier.width(8.dp))
                    Text("غرفة أصول الألعاب · Game Assets", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                Text("حول رسوماتك لأصول جاهزة لـGodot وUnity وPhaser. حسابية بالكامل على سيرفرك (بدون نماذج ولا رفع لأي مكان ثاني).",
                    color = p.text2, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
        item {
            Card {
                Text("بلاط تلقائي 47 (Autotile)", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("ارفع بلاطة مادة وحدة (عشب، حجر، ماي…) ويطلعلك 47 بلاطة بكل الحواف والزوايا الداخلية والخارجية، ويا ملف يحدد البلاطة حسب الجيران.", color = p.text2, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    listOf(16, 32, 48, 64).forEach { s -> Chip("$s بكسل", ts == s) { ts = s } }
                }
                PrimaryButton("اختار بلاطة", "image-plus", enabled = busy == null) { pickTile.launch("image/*") }
            }
        }
        item {
            Card {
                Text("خريطة عمودية (إضاءة 2D)", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("ارفع شخصية أو غرض، ويطلع خريطة Normal وخريطة ارتفاع ومعاينة مضاءة، حتى الضوء بالمحرك يحس بالشكل.", color = p.text2, fontSize = 12.sp)
                PrimaryButton("اختار رسمة", "image-plus", Modifier.padding(top = 6.dp), enabled = busy == null) { pickNormal.launch("image/*") }
            }
        }
        item {
            Card {
                Text("أطلس الصور (Sprite Atlas)", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("اختار عدة صور وتنرص بصورة وحدة بحجم قوة 2، ويا JSON بالمواقع (صيغة TexturePacker).", color = p.text2, fontSize = 12.sp)
                PrimaryButton("اختار صور", "images", Modifier.padding(top = 6.dp), enabled = busy == null) { pickMany.launch("image/*") }
            }
        }
        item {
            Card {
                busy?.let { Text("⏳ $it", color = p.text, fontSize = 13.sp) }
                note?.let { Text(it, color = p.text, fontSize = 13.sp, lineHeight = 18.sp) }
                preview?.let { bmp ->
                    Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth().heightIn(max = 360.dp).padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF4EFE6)),
                        contentScale = ContentScale.Fit, filterQuality = FilterQuality.None)
                }
                if (lastFiles.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                    lastFiles.forEach { f -> Chip("شارك ${f.name}") { com.shakhbat.ui.shareFile(ctx, f, if (f.extension == "png") "image/png" else "application/json") } }
                }
                if (busy == null && note == null && preview == null) Text("النتيجة تطلع هنا.", color = p.text2, fontSize = 12.sp)
            }
        }
        item { Spacer(Modifier.height(90.dp)) }
    }
}
