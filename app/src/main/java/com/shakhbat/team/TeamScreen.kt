package com.shakhbat.team

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mersam.android.ai.ProviderStore
import com.mersam.android.ui.Card
import com.mersam.android.ui.LocalPal
import com.mersam.android.ui.PrimaryButton
import com.mersam.android.ui.ToggleRow
import com.mersam.util.JObj
import com.mersam.util.Json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** شاشة «فريق الوكلاء»: الحالة، الوكلاء الـ13 وأدوارهم من السيرفر، آخر مهمة بخطواتها، وذاكرة الشخصيات. */
@Composable
fun TeamScreen() {
    val ctx = LocalContext.current
    val p = LocalPal.current
    var on by remember { mutableStateOf(TeamPrefs.enabled(ctx)) }
    var tick by remember { mutableIntStateOf(0) }
    var health by remember { mutableStateOf<String?>(null) }
    var agents by remember { mutableStateOf<List<JObj>>(emptyList()) }
    var chars by remember { mutableStateOf<List<JObj>>(emptyList()) }
    var err by remember { mutableStateOf<String?>(null) }
    val client = remember(tick) { ProviderStore.get(ctx).teamClient() }
    LaunchedEffect(tick) {
        err = null
        if (client == null) { err = "سيرفرك مو مربوط. اربطه من «النماذج والاتصال» برمز /app من البوت."; return@LaunchedEffect }
        withContext(Dispatchers.IO) {
            runCatching {
                val h = client.health()
                health = "الوكلاء: ${h.int("agents")} • المهام الشغالة: ${h.int("active_jobs")} • العقل المشترك: " +
                    h.objs("providers").joinToString(" ← ") { it.str("id") + "/" + it.str("model") + if (it.int("benched_seconds") > 0) " (متوقف مؤقتاً)" else "" }
                agents = client.agents(); chars = client.characters()
            }.onFailure { err = it.message ?: "ما وصلت لخادم الوكلاء" }
        }
    }
    val last = remember(tick) { TeamPrefs.last(ctx)?.let { runCatching { @Suppress("UNCHECKED_CAST") JObj(Json.parse(it) as Map<String, Any?>) }.getOrNull() } }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card {
                Column {
                    ToggleRow("فريق الوكلاء على سيرفرك", "شخبط يسلّم طلبات الرسم والقصص والبحث لفريق من 13 وكيل يشتغلون بعقل واحد على السيرفر: المشرف يختار الفريق المناسب، والرسام يرجّع أوامر رسم تنفذ هنا ضربة ضربة. إذا طفيته، شخبط يرسم بالعقل المباشر.", on) { on = it; TeamPrefs.setEnabled(ctx, it) }
                    Text(health ?: if (err == null) "يفحص الاتصال…" else "", color = p.text2, fontSize = 12.sp)
                    err?.let { Text(it, color = p.bad, fontSize = 12.sp) }
                    PrimaryButton("تحديث", "refresh-cw") { tick++ }
                }
            }
        }
        if (last != null) item {
            Card {
                Column {
                    Text("آخر مهمة (${last.str("kind")}) • ${last.str("status")} • ${last.num("ms").toLong() / 1000} ث", color = p.text, fontWeight = FontWeight.Bold)
                    last.objs("steps").forEach { s ->
                        Text((if (s.bool("ok")) "✓ " else "✗ ") + TeamPrefs.ar(s.str("agent")) + " — ${s.num("ms").toLong() / 1000} ث • ${s.str("provider")}" +
                            (s.strOrNull("error")?.let { " • $it" } ?: ""), color = if (s.bool("ok")) p.text2 else p.bad, fontSize = 12.sp)
                    }
                    last.strOrNull("character")?.let { Text("💾 ملف شخصية انحفظ: $it", color = p.text2, fontSize = 12.sp) }
                }
            }
        }
        items(agents, key = { it.str("id") }) { a ->
            Card {
                Column {
                    Text(a.str("name_ar") + "  (" + a.str("id") + ")", color = p.text, fontWeight = FontWeight.Bold)
                    Text(a.str("role"), color = p.text2, fontSize = 12.sp)
                    val tools = a.strs("tools")
                    Text("الأدوات: " + (if (tools.isEmpty()) "—" else tools.joinToString("، ")) +
                        (if (a.obj("permissions")?.bool("write_characters") == true) " • يكتب بذاكرة الشخصيات" else "") + " • ما يعدل ملفات ولا ينفذ أوامر", color = p.text2, fontSize = 11.sp)
                }
            }
        }
        if (chars.isNotEmpty()) item {
            Card {
                Column {
                    Text("ذاكرة الشخصيات على السيرفر", color = p.text, fontWeight = FontWeight.Bold)
                    chars.forEach { Text("• ${it.str("name")} — نسخة ${it.int("version")}", color = p.text2, fontSize = 12.sp) }
                }
            }
        }
    }
}
