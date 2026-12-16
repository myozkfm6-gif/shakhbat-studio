package com.shakhbat.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mersam.android.ui.FileImage
import com.mersam.android.ui.LIcon
import com.mersam.android.ui.LocalPal
import com.mersam.android.ui.Mersam
import com.mersam.android.ui.MersamActivity
import com.mersam.android.ui.Page
import com.mersam.android.ui.SpinButton
import com.shakhbat.data.Works
import com.shakhbat.paint.LivePaintStarter
import com.shakhbat.paint.LivePainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * معرض الشخابيط: الأعمال الحقيقية فقط (رسمات شخبط، مشاريع المستخدم، صور مرجعية مولدة، فيديوهات الإنتاج).
 * تحديد واحد/متعدد/الكل، حذف بتأكيد، إعادة تسمية، نقل لمجلد، مجلدات و«رسماتي»، بحث وترتيب، و«فتح بالاستوديو».
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GalleryScreen(go: (Page) -> Unit) {
    val ctx = LocalContext.current
    val db = remember { Works.get(ctx) }
    val p = LocalPal.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var folder by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(Works.Sort.NEWEST) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var works by remember { mutableStateOf(listOf<Works.Work>()) }
    var folders by remember { mutableStateOf(listOf<Works.Folder>()) }
    var dialog by remember { mutableStateOf<String?>(null) } // delete / rename / move / newfolder / missing:<id>
    LaunchedEffect(folder, query, sort, tick) {
        withContext(Dispatchers.IO) {
            if (tick == 0) runCatching { db.sync() }
            works = db.list(folder, query, sort); folders = db.folders()
        }
    }
    val refresh = { tick++ }
    val selecting = selected.isNotEmpty()

    fun open(w: Works.Work) {
        if (db.projectExists(w.projectId)) {
            // رسمة توقفت بالنص؟ نفتح المشروع ونرجع نجهز الرسم من آخر ضربة (موقف لحد ما يضغط استكمال)
            val job = w.projectId?.let { LivePainter.resumeJob(ctx, it) }
            if (job != null) LivePaintStarter.start(ctx, job) else MersamActivity.openEditor(ctx, w.projectId)
        } else dialog = "missing:${w.id}"
    }

    Column(Modifier.fillMaxSize()) {
        if (!selecting) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(query, { query = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("ابحث بالاسم", color = p.text2) },
                    leadingIcon = { LIcon("search", p.text2, 18.dp) },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = p.text, unfocusedTextColor = p.text, focusedBorderColor = p.accent, unfocusedBorderColor = p.line, cursorColor = p.accent), shape = RoundedCornerShape(14.dp))
                Spacer(Modifier.width(6.dp))
                SpinButton("arrow-down-up", spin = false, size = 40.dp) { sort = Works.Sort.entries[(sort.ordinal + 1) % Works.Sort.entries.size] }
            }
            Text("الترتيب: ${sort.ar}", color = p.text2, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
        } else {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).padding(6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SpinButton("x", spin = false, size = 36.dp) { selected = emptySet() }
                Text("${selected.size} محدد", color = p.text, modifier = Modifier.weight(1f))
                SpinButton("check-check", spin = false, size = 36.dp) { selected = if (selected.size == works.size) emptySet() else works.map { it.id }.toSet() }
                if (selected.size == 1) SpinButton("pencil", spin = false, size = 36.dp) { dialog = "rename" }
                SpinButton("folder-input", spin = false, size = 36.dp) { dialog = "move" }
                SpinButton("trash-2", spin = false, size = 36.dp, tint = p.bad) { dialog = "delete" }
            }
        }
        // المجلدات
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FolderChip("الكل", null, folder == null) { folder = null }
            folders.forEach { f -> FolderChip(f.name, f.count, folder == f.id) { folder = f.id } }
            FolderChip("+ مجلد", null, false) { dialog = "newfolder" }
        }
        if (works.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                LIcon("images", p.text2, 40.dp)
                Spacer(Modifier.height(10.dp))
                Text(if (query.isNotBlank()) "ماكو عمل بهذا الاسم." else if (folder != null) "المجلد فارغ. حدد أعمال وانقلها هنا." else "المعرض فارغ. أي رسمة يرسمها شخبط أو ترسمها إنت تظهر هنا بعد الحفظ.",
                    color = p.text2, textAlign = TextAlign.Center, fontSize = 13.sp)
            }
        }
        LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(works, key = { it.id }) { w ->
                val sel = w.id in selected
                Column(Modifier.clip(RoundedCornerShape(16.dp)).background(p.surface).border(if (sel) 2.dp else 1.dp, if (sel) p.accent else p.line.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                    .combinedClickable(onClick = { if (selecting) selected = if (sel) selected - w.id else selected + w.id else dialog = "preview:${w.id}" },
                        onLongClick = { selected = selected + w.id })) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f).background(p.surface2), contentAlignment = Alignment.Center) {
                        val thumb = w.thumb?.let { File(it) }?.takeIf { it.isFile }
                        if (thumb != null) FileImage(thumb, Modifier.fillMaxSize()) else LIcon(if (w.kind == "video") "film" else "image", p.text2, 30.dp)
                        if (w.state == "drawing") Text("قيد الرسم", color = LocalPal.current.onAccent, fontSize = 10.sp, modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(8.dp)).background(p.accent).padding(horizontal = 6.dp, vertical = 2.dp))
                        if (sel) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).clip(RoundedCornerShape(11.dp)).background(p.accent), contentAlignment = Alignment.Center) { LIcon("check", LocalPal.current.onAccent, 14.dp) }
                    }
                    Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(w.name, color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                        Text("${w.kindAr} • ${date(w.created)}" + (if (w.durationMs > 0) " • ${w.durationMs / 1000}ث" else "") + (if (w.frames > 0) " • ${w.frames} فريم" else ""),
                            color = p.text2, fontSize = 11.sp, maxLines = 1)
                        if (w.projectId != null && w.kind != "reference" && w.kind != "video") {
                            Spacer(Modifier.height(6.dp))
                            Text("فتح بالاستوديو", color = p.accent, fontSize = 12.sp, textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(p.surface2).clickable { open(w) }.padding(vertical = 5.dp))
                        }
                    }
                }
            }
        }
    }

    val d = dialog
    when {
        d == "delete" -> {
            var withProjects by remember { mutableStateOf(false) }
            val hasProjects = works.any { it.id in selected && it.projectId != null }
            AlertDialog(onDismissRequest = { dialog = null }, title = { Text("حذف ${selected.size} عمل؟") },
                text = {
                    Column {
                        Text("العمل يختفي من المعرض.")
                        if (hasProjects) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { withProjects = !withProjects }) {
                            Checkbox(withProjects, { withProjects = it }, colors = CheckboxDefaults.colors(checkedColor = p.bad))
                            Text("احذف المشاريع الأصلية وطبقاتها أيضاً (ما يرجع)", color = if (withProjects) p.bad else p.text, fontSize = 13.sp)
                        }
                    }
                },
                confirmButton = { TextButton({ val ids = selected; scope.launch { withContext(Dispatchers.IO) { db.delete(ids, withProjects) }; selected = emptySet(); dialog = null; refresh() } }) { Text("احذف", color = p.bad) } },
                dismissButton = { TextButton({ dialog = null }) { Text("لا") } })
        }
        d == "rename" -> NameDialog("إعادة تسمية", works.firstOrNull { it.id in selected }?.name.orEmpty(), { dialog = null }) { n ->
            val id = selected.first(); scope.launch { withContext(Dispatchers.IO) { db.rename(id, n) }; selected = emptySet(); dialog = null; refresh() }
        }
        d == "newfolder" -> NameDialog("مجلد جديد", "", { dialog = null }) { n -> scope.launch { withContext(Dispatchers.IO) { db.createFolder(n) }; dialog = null; refresh() } }
        d == "move" -> AlertDialog(onDismissRequest = { dialog = null }, title = { Text("نقل ${selected.size} عمل إلى…") },
            text = {
                Column {
                    folders.forEach { f -> Text(f.name, color = p.text, modifier = Modifier.fillMaxWidth().clickable { val ids = selected; scope.launch { withContext(Dispatchers.IO) { db.move(ids, f.id) }; selected = emptySet(); dialog = null; refresh() } }.padding(10.dp)) }
                    Text("خارج المجلدات (المعرض العام)", color = p.text2, modifier = Modifier.fillMaxWidth().clickable { val ids = selected; scope.launch { withContext(Dispatchers.IO) { db.move(ids, null) }; selected = emptySet(); dialog = null; refresh() } }.padding(10.dp))
                }
            }, confirmButton = { TextButton({ dialog = null }) { Text("إغلاق") } })
        d != null && d.startsWith("missing:") -> {
            val w = works.firstOrNull { it.id == d.removePrefix("missing:") }
            AlertDialog(onDismissRequest = { dialog = null }, title = { Text("المشروع الأصلي مو موجود") },
                text = {
                    Column {
                        Text("مشروع هذا العمل انحذف، فما أكدر أفتحه بطبقاته. هاي معاينة الصورة المحفوظة بس (مو قابلة للتحرير).", fontSize = 13.sp)
                        w?.thumb?.let { File(it) }?.takeIf { it.isFile }?.let { Spacer(Modifier.height(8.dp)); FileImage(it, Modifier.fillMaxWidth()) }
                    }
                }, confirmButton = { TextButton({ dialog = null }) { Text("تمام") } })
        }
        d != null && d.startsWith("preview:") -> {
            val w = works.firstOrNull { it.id == d.removePrefix("preview:") }
            if (w == null) dialog = null else AlertDialog(onDismissRequest = { dialog = null }, title = { Text(w.name) },
                text = {
                    Column {
                        val f = (w.file ?: w.thumb)?.let { File(it) }?.takeIf { it.isFile && it.extension.lowercase() in setOf("png", "jpg", "jpeg", "webp") }
                            ?: w.thumb?.let { File(it) }?.takeIf { it.isFile }
                        f?.let { FileImage(it, Modifier.fillMaxWidth()) }
                        Text("${w.kindAr} • ${date(w.created)}" + (w.review?.let { "\n$it" } ?: ""), color = p.text2, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                        if (w.kind == "reference") Text("صورة مرجعية مولدة من خدمة خارجية (FreeImgGen)، مو رسم شخبط.", color = p.text2, fontSize = 11.sp)
                    }
                },
                confirmButton = {
                    if (w.projectId != null && w.kind != "reference" && w.kind != "video") TextButton({ dialog = null; open(w) }) { Text("فتح بالاستوديو", color = p.accent) }
                    else if (w.file != null && w.kind == "video") TextButton({ dialog = null; playVideo(ctx, File(w.file)) }) { Text("تشغيل", color = p.accent) }
                    else if (w.file != null && w.kind == "frames") TextButton({ dialog = null; shareFile(ctx, File(w.file), "application/zip") }) { Text("مشاركة الملف", color = p.accent) }
                },
                dismissButton = { TextButton({ dialog = null }) { Text("إغلاق") } })
        }
    }
}

@Composable
private fun FolderChip(name: String, count: Int?, on: Boolean, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) p.accent else p.surface2).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        LIcon("folder", if (on) LocalPal.current.onAccent else p.text2, 14.dp)
        Spacer(Modifier.width(4.dp))
        Text(name + (count?.let { " ($it)" } ?: ""), color = if (on) LocalPal.current.onAccent else p.text, fontSize = 13.sp)
    }
}

@Composable
fun NameDialog(title: String, initial: String, dismiss: () -> Unit, ok: (String) -> Unit) {
    var t by remember { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = dismiss, title = { Text(title) }, text = { OutlinedTextField(t, { t = it }, singleLine = true) },
        confirmButton = { TextButton({ if (t.isNotBlank()) ok(t) }) { Text("حفظ") } }, dismissButton = { TextButton(dismiss) { Text("إلغاء") } })
}

private fun date(t: Long): String = if (t <= 0) "" else SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date(t))

fun shareFile(c: android.content.Context, f: File, mime: String) {
    runCatching {
        val uri = androidx.core.content.FileProvider.getUriForFile(c, c.packageName + ".fileprovider", f)
        c.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType(mime).putExtra(android.content.Intent.EXTRA_STREAM, uri).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION), "مشاركة").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { com.mersam.android.diag.ErrorCenter.report("المعرض", "تعذرت مشاركة الملف", it, com.mersam.android.diag.ErrorCenter.Severity.WARNING) }
}

fun playVideo(c: android.content.Context, f: File) {
    runCatching {
        val uri = androidx.core.content.FileProvider.getUriForFile(c, c.packageName + ".fileprovider", f)
        c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(uri, "video/*").addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { com.mersam.android.diag.ErrorCenter.report("المعرض", "ما لكيت مشغل فيديو بالهاتف", it, com.mersam.android.diag.ErrorCenter.Severity.WARNING) }
}
