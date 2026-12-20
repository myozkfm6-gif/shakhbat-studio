package com.shakhbat.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mersam.android.diag.ErrorCenter
import com.mersam.android.prod.ProductionManager
import com.mersam.android.ui.Card
import com.mersam.android.ui.LIcon
import com.mersam.android.ui.LocalPal
import com.mersam.android.ui.LocalUx
import com.mersam.android.ui.MersamActivity
import com.mersam.android.ui.Page
import com.mersam.android.ui.PrimaryButton
import com.mersam.android.ui.SectionHeader
import com.mersam.android.ui.ToggleRow
import com.mersam.android.ui.rememberHaptic

/**
 * شريط تنقل عائم بشكل كبسولة: القسم المختار يتمدد ويظهر اسمه بلون التمييز، والباقي أيقونات هادئة.
 * خفيف: لا صور ولا ظلال متحركة، حتى يبقى التنقل سلس على الأجهزة المحدودة.
 */
@Composable
fun FloatingNav(tabs: List<Page>, current: Page, go: (Page) -> Unit) {
    val p = LocalPal.current
    val ux = LocalUx.current
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.fillMaxWidth().shadow(10.dp, RoundedCornerShape(26.dp), clip = false).clip(RoundedCornerShape(26.dp)).background(p.surface)
                .border(1.dp, p.line, RoundedCornerShape(26.dp)).padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            for (t in tabs) {
                val sel = t == current
                val haptic = rememberHaptic()
                // شخبط (المساعد الذكي) لونه لافندر حسب الهوية، والباقي مرجاني
                val tint = if (t == Page.LUZ) p.ai else p.accent
                val bg by animateColorAsState(if (sel) tint else Color.Transparent, tween(ux.ms(200)), label = "nav")
                // نطة خفيفة للزر المختار (حركة مرحة وخفيفة على الهاتف)
                val bump by androidx.compose.animation.core.animateFloatAsState(if (sel) 1f else 0.94f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium), label = "bump")
                // كل زر له حصة ثابتة من العرض (المختار أعرض): ما ينضغط أي زر حتى على الشاشات الضيقة
                Row(
                    Modifier.weight(if (sel) (if (tabs.size > 5) 2.8f else 2f) else 1f).graphicsLayer { scaleX = bump; scaleY = bump }.clip(RoundedCornerShape(20.dp)).background(bg)
                        .clickable(remember { MutableInteractionSource() }, null) { haptic(); go(t) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
                ) {
                    LIcon(t.icon, if (sel) p.onAccent else p.text2, 20.dp)
                    AnimatedVisibility(sel, enter = fadeIn(tween(ux.ms(160))) + expandHorizontally(spring(stiffness = Spring.StiffnessMediumLow)), exit = fadeOut(tween(90)) + shrinkHorizontally(tween(ux.ms(140)))) {
                        Row { Spacer(Modifier.width(6.dp)); Text(t.ar, color = p.onAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                    }
                }
            }
        }
    }
}

/** بلاطة قسم فرعي: أيقونة بدائرة ملونة، عنوان، وصف قصير. */
@Composable
private fun Tile(icon: String, title: String, sub: String, tint: Color, onClick: () -> Unit) {
    val p = LocalPal.current
    Card(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(tint.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) { LIcon(icon, tint, 22.dp) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(sub, color = p.text2, fontSize = 12.sp, lineHeight = 17.sp)
            }
            LIcon("chevron-left", p.text2, 18.dp)
        }
    }
}

/** قسم الإنتاج : الفيديو، والشخصيات، والخلفيات، والأصوات، والقوالب، والمشاريع. */
@Composable
fun ProductionHub(go: (Page) -> Unit) {
    val ctx = LocalContext.current
    val mgr = remember { ProductionManager.get(ctx) }
    val p = LocalPal.current
    val live by mgr.live.collectAsState()
    var styleOpen by remember { mutableStateOf(false) }
    if (styleOpen) StyleBibleDialog { styleOpen = false }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        live.production?.let { pr ->
            item { SectionHeader("الشغل الحالي") }
            item { com.mersam.android.ui.ProductionCard(pr, live.detail, live.running, go) }
        }
        item { SectionHeader("أدوات الإنتاج") }
        item { Tile("clapperboard", "المشاريع الجاهزة", "35 مشروع: شارع، شروق وقمر، مطر، مقهى، و15 حلقة صامتة لشلة الأغبياء. تشغيل ويا الصوت، تعديل، وتصدير MP4.", Color(0xFFFF8A65)) { go(Page.SCENES) } }
        item { Tile("clapperboard", "استوديو الفيديو", "من فكرة لفيديو: سيناريو، مشاهد، لقطات، صوت، مزامنة فم، وتصدير MP4.", p.accent) { go(Page.VIDEO) } }
        item { Tile("bone", "استوديو التحريك", "حركات جاهزة إطار بإطار، وتجهيز الشخصية بالعظام.", p.ok) { go(Page.ANIMATE) } }
        item { Tile("palette", "دستور الأسلوب", "قواعد خطوطك وألوانك ونسبك وظلالك، وأمثلة مقبولة ومرفوضة. شخبط يلتزم بيها بكل رسمة.", Color(0xFFE8A25C)) { styleOpen = true } }
        item { Tile("users", "الشخصيات", "شخبط، شخبط وغيرهم: ملف هوية وألوان مقفلة بكل الإطارات.", Color(0xFFB79CF2)) { go(Page.CHARACTERS) } }
        item { Tile("image", "الخلفيات", "أماكن جاهزة بأوقات اليوم: شارع، مدرسة، حديقة، غرفة…", Color(0xFF7CC4F2)) { go(Page.BACKGROUNDS) } }
        item { Tile("music", "الأصوات", "مؤثرات وأصوات الحوار.", Color(0xFFF2C46B)) { go(Page.SOUNDS) } }
        item { Tile("layout-template", "القوالب", "أفكار جاهزة تبدأ منها فيديو أو مشهد.", Color(0xFFF28BA8)) { go(Page.TEMPLATES) } }
        item { Tile("folder-open", "أعمال شخبط", "كل الصور والفيديوهات: فتح، إعادة، حذف.", p.text2) { go(Page.PROJECTS) } }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

/** المركز : المهام، والأخطاء، والمزودون، والإعدادات، والمساعدة، والحقوق. */
@Composable
fun CenterHub(go: (Page) -> Unit) {
    val ctx = LocalContext.current
    val mgr = remember { ProductionManager.get(ctx) }
    val p = LocalPal.current
    val live by mgr.live.collectAsState()
    val errors by ErrorCenter.entries.collectAsState()
    var livePaint by remember { mutableStateOf(mgr.livePaint) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { SectionHeader("المهام") }
        item {
            Card {
                Column {
                    val pr = live.production
                    Text(if (pr == null) "ماكو مهمة هسه." else "«${pr.story.title}» — ${if (live.running) "شغالة" else live.detail}", color = p.text, fontSize = 14.sp)
                    if (live.running) { Spacer(Modifier.height(8.dp)); PrimaryButton("إيقاف المهمة", "pause", color = p.bad) { mgr.stop() } }
                }
            }
        }
        item {
            Card {
                ToggleRow("شخبط يرسم بالفرشاة داخل الاستوديو", "بعد كل صورة، يفتح المحرك ويرسمها قدامك: سكتش ثم تلوين ثم حبر. كلها ضربات حقيقية تنحفظ وتنلغى بالتراجع.", livePaint) { livePaint = it; mgr.livePaint = it }
            }
        }
        item {
            var floating by remember { mutableStateOf(com.shakhbat.device.FloatingShakhbat.running) }
            var note by remember { mutableStateOf<String?>(null) }
            Card {
                Column {
                    ToggleRow("شخبط العائم", "فقاعة فوق كل التطبيقات: اكتب لشخبط من أي مكان، ونفس المحادثة والمهام.", floating) { on ->
                        if (on) {
                            if (!com.shakhbat.device.FloatingShakhbat.canShow(ctx)) { note = "اسمح لشخبط بـ«الظهور فوق التطبيقات» وارجع فعّلها."; com.shakhbat.device.FloatingShakhbat.askPermission(ctx) }
                            else { note = com.shakhbat.device.FloatingShakhbat.start(ctx); floating = note == null }
                        } else { com.shakhbat.device.FloatingShakhbat.stop(ctx); floating = false }
                    }
                    note?.let { Text(it, color = p.text2, fontSize = 12.sp) }
                }
            }
        }
        item { SectionHeader("النظام") }
        item { Tile("bug", "مركز الأخطاء", if (errors.isEmpty()) "ماكو أخطاء مسجلة." else "${errors.size} سجل: تفاصيل، نسخ، تنزيل TXT وJSON، وإعادة المحاولة.", p.bad) { go(Page.ERRORS) } }
        item { Tile("plug", "مزودو الذكاء", "اختياري: مفاتيح محمية، اختبار الاتصال، النموذج الافتراضي والاحتياطي.", p.ok) { go(Page.PROVIDERS) } }
        item { Tile("settings", "الإعدادات", "الوضع الليلي، الاهتزاز، الحركة، الجودة والتصدير.", p.accent) { go(Page.SETTINGS) } }
        item { Tile("circle-help", "المساعدة والمعرفة", "شرح الأدوات ومعرفة شخبط من كتب الرسم.", Color(0xFF7CC4F2)) { go(Page.HELP) } }
        item { Tile("info", "حول وحقوق", "مبني على VibeToon (استخدام شخصي غير تجاري) والتراخيص.", p.text2) { go(Page.ABOUT) } }
        item { Spacer(Modifier.height(8.dp)) }
    }
}


/** محرر دستور الأسلوب: كل قسم مربع نص، سطر لكل قاعدة. */
@Composable
private fun StyleBibleDialog(close: () -> Unit) {
    val ctx = LocalContext.current
    val p = LocalPal.current
    var bible by remember { mutableStateOf(com.shakhbat.data.StyleBibles.get(ctx)) }
    val texts = remember { androidx.compose.runtime.mutableStateMapOf<com.shakhbat.artist.StyleBible.Section, String>().apply {
        com.shakhbat.artist.StyleBible.Section.entries.forEach { put(it, bible.get(it).joinToString("\n")) } } }
    var note by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = close,
        title = { Text("دستور الأسلوب (إصدار ${bible.version})", color = p.text) },
        text = {
            LazyColumn(Modifier.height(460.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Text("كل سطر قاعدة. شخبط يقرأ هذا الدستور قبل كل رسمة. هذه تعليمات للنموذج، مو تدريب له.", color = p.text2, fontSize = 12.sp) }
                com.shakhbat.artist.StyleBible.Section.entries.forEach { s ->
                    item {
                        androidx.compose.material3.OutlinedTextField(texts[s] ?: "", { texts[s] = it }, label = { Text(s.ar) },
                            modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 6)
                    }
                }
                if (note.isNotEmpty()) item { Text(note, color = p.accent, fontSize = 12.sp) }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.TextButton({
                            if (com.shakhbat.data.StyleBibles.undo(ctx)) { bible = com.shakhbat.data.StyleBibles.get(ctx); com.shakhbat.artist.StyleBible.Section.entries.forEach { texts[it] = bible.get(it).joinToString("\n") }; note = "رجعت للنسخة السابقة." }
                            else note = "ماكو نسخة سابقة."
                        }) { Text("رجوع للسابق") }
                        androidx.compose.material3.TextButton({
                            com.shakhbat.data.StyleBibles.reset(ctx); bible = com.shakhbat.data.StyleBibles.get(ctx)
                            com.shakhbat.artist.StyleBible.Section.entries.forEach { texts[it] = bible.get(it).joinToString("\n") }; note = "رجعت للدستور الافتراضي."
                        }) { Text("الافتراضي") }
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton({
                var b = bible
                com.shakhbat.artist.StyleBible.Section.entries.forEach { s ->
                    val items = (texts[s] ?: "").lines()
                    if (items.map { it.trim() }.filter { it.isNotEmpty() } != b.get(s)) b = b.with(s, items)
                }
                if (b != bible) com.shakhbat.data.StyleBibles.save(ctx, b)
                close()
            }) { Text("حفظ") }
        },
        dismissButton = { androidx.compose.material3.TextButton(close) { Text("إلغاء") } },
    )
}
