package com.shakhbat.haykal

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mersam.android.ui.Card
import com.mersam.android.ui.Chip
import com.mersam.android.ui.LocalPal
import com.mersam.android.ui.Page
import com.mersam.android.ui.PrimaryButton
import com.mersam.android.ui.Title
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** الملفات الي يفتحها محرر هيكل من الهاتف (يمرّرها للمحرر نفسه، وهو الي يقرر شلون يستوردها). */
internal val HAYKAL_OPENABLE = setOf("rigby", "json", "skel")

/**
 * غرفة «هيكل» للعظام والأفلام (مبنية على Rigby2D): مشاريعك المحفوظة، فتح المحرر الكامل، استيراد مشروع من الهاتف،
 * والملفات المصدّرة. الشغل الحقيقي كله داخل المحرر نفسه؛ الغرفة تدير الملفات.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HaykalRoom(go: (Page) -> Unit) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<File?>(null) }
    val projects = remember(tick) { HaykalLibrary.projects(ctx) }
    val exports = remember(tick) { HaykalLibrary.exports(ctx) }
    val fmt = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale("ar")) }

    fun open(name: String, bytes: ByteArray) { HaykalHandoff.pending = name to bytes; go(Page.HAYKAL_EDITOR) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = runCatching {
            ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull() ?: "مشروع.rigby"
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext !in HAYKAL_OPENABLE) { note = "هذا الملف ($ext) يُستورد من داخل المحرر: ملف ▸ استيراد."; return@rememberLauncherForActivityResult }
        val bytes = runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
        if (bytes == null) { note = "تعذر قراءة الملف"; return@rememberLauncherForActivityResult }
        if (ext == "rigby") HaykalLibrary.saveProject(ctx, name, bytes)
        open(name, bytes)
    }
    fun share(f: File) {
        runCatching {
            val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(HaykalAssets.mime(f.name)).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), f.name))
        }.onFailure { note = "تعذرت المشاركة: ${it.message}" }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title("غرفة هيكل للعظام والأفلام", "مبنية على Rigby2D — المحرر الكامل بواجهة عربية")
        Card {
            Text("محرر هيكل الكامل: الإعداد والتحريك، العظام والشبكات والأوزان، IK والقيود، الربط التلقائي لملفات PSD، مزامنة الشفاه، الالتفاف ثنائي ونصف الأبعاد، تأثيرات الفيلم، آلات الحالة، والحركة من الفيديو. يستورد PSD وSVG وPNG وAseprite وSpine وDragonBones، ويصدّر صوراً وفيديو وأوراق رسوم وهياكل للألعاب.", color = p.text2, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            PrimaryButton("افتح المحرر", icon = "pen-tool") { HaykalHandoff.pending = null; go(Page.HAYKAL_EDITOR) }
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("📂 افتح مشروعاً من الهاتف (.rigby، .json، .skel)") { importer.launch("*/*") }
                Chip("👥 شخصيات المحركات") { go(Page.ENGINE_CHARS) }
            }
            Text("الحفظ داخل المحرر (ملف ▸ حفظ) يرجع هنا تلقائياً، والصور والفيديو المصدّرة تنحفظ بمعرض الشخابيط.", color = p.text2, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }
        note?.let { Card { Text(it, color = p.text, fontSize = 13.sp) } }

        Card {
            Text("مشاريعي (${projects.size})", color = p.text, fontSize = 17.sp)
            if (projects.isEmpty()) Text("ما بعد حفظت مشروعاً. افتح المحرر وجرّب «ملف ▸ فتح عرض» أو استورد رسمك.", color = p.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            projects.forEach { f ->
                Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    Text(f.nameWithoutExtension, color = p.text, fontSize = 15.sp)
                    Text("${fmt.format(Date(f.lastModified()))} · ${f.length() / 1024} ك.ب", color = p.text2, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                        Chip("✏️ افتح") { open(f.name, f.readBytes()) }
                        Chip("↗ شارك") { share(f) }
                        if (confirm == f) Chip("تأكيد الحذف", selected = true) { HaykalLibrary.delete(f); confirm = null; tick++ }
                        else Chip("🗑 احذف") { confirm = f }
                    }
                }
            }
        }

        if (exports.isNotEmpty()) Card {
            Text("الملفات المصدّرة (${exports.size})", color = p.text, fontSize = 17.sp)
            exports.take(40).forEach { f ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(f.name, color = p.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Chip("↗") { share(f) }
                    Chip("🗑") { f.delete(); tick++ }
                }
            }
        }

        Card {
            Text("عن هيكل", color = p.text, fontSize = 15.sp)
            Text("هيكل نسخة من Rigby2D (ترخيص MIT أو Apache-2.0) معدّلة لاستوديو شخبط: واجهة عربية كاملة (2792 نصاً)، ومقاس للجوال، وحفظ داخل التطبيق. اسم Rigby2D وشعاراته ملك أصحابها وما مشمولة. شخصيات العرض (نيلا وريغبوترون والماموث والمشهد) مضمّنة بإذن فريق Rigby2D، © Rigby2D، وتنفتح بدون نت من «ملف ▸ فتح عرض» أو من غرفة شخصيات المحركات.", color = p.text2, fontSize = 12.sp)
        }
    }
}
