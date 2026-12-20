package com.shakhbat.pixel

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mersam.android.ui.Card
import com.mersam.android.ui.Chip
import com.mersam.android.ui.LIcon
import com.mersam.android.ui.LocalPal
import com.mersam.android.ui.Page
import com.shakhbat.characters.CharsFilter
import com.shakhbat.characters.EngineCharacters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** محرك كبير بغرف max: غرفته، محرر/محرك الرسم مالته، وشخصياته وأمثلته المضمّنة بالتطبيق. */
private data class MaxRoom(
    val ar: String, val en: String, val icon: String, val tint: Long, val what: String,
    val room: Page, val draw: Pair<String, Page>?, val chars: EngineCharacters.Engine?, val extra: List<Pair<String, () -> Unit>> = emptyList(),
)

/** غرف max: المحركات الكاملة المنقولة بمكان واحد، كل واحد بغرفته ومحرك رسمه وأمثلته. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoomsMax(go: (Page) -> Unit) {
    val p = LocalPal.current
    val rooms = remember {
        listOf(
            MaxRoom("OpenBone", "OpenBone", "bone", 0xFF10B981, "عظام وحركات وآلات حالة وجويستك على العظام، ومثال «العين» من سينفيغ مربوط بالعظام.", Page.OPENBONE, "محرر OpenBone (رسم وعظام)" to Page.OPENBONE_EDITOR, null),
            MaxRoom("هيكل", "Rigby2D", "bone", 0xFF0EA5A4, "المحرر الكامل: رسم الأجزاء، عظام وشبكات وأوزان وIK، فيلم ومشاهد.", Page.HAYKAL, "محرر هيكل (رسم وتحريك)" to Page.HAYKAL_EDITOR, EngineCharacters.Engine.RIGBY),
            MaxRoom("أومامو", "Umamo", "sparkles", 0xFFF97316, "دمى حية من طبقات PSD: شبكات ومشوِّهات ومعاملات. المحرر نفسه بي أدوات الرسم والتعديل.", Page.UMAMO, null, EngineCharacters.Engine.UMAMO),
            MaxRoom("أياتسوري", "Ayatsuri2D", "drama", 0xFF8B5CF6, "محرر الدمى الأصلي (Rust): شبكات وعظام وفيزياء وتعابير وخط زمني.", Page.AYATSURI, null, null),
            MaxRoom("PSD2Live", "PSD2Live", "layers", 0xFFEC4899, "6 دمى جاهزة مضمّنة بالفيزياء والرمش والتنفس، ورقصات جاهزة.", Page.PSD2LIVE, null, EngineCharacters.Engine.PSD2LIVE),
            MaxRoom("سينفيغ", "Synfig", "spline", 0xFFF97316, "نواة سينفيغ الأصلية: ترسم المتجهات، تشغّل الحركة، تعدّل الطبقات وتصدّر.", Page.SYNFIG, null, EngineCharacters.Engine.SYNFIG),
        )
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(Modifier.padding(vertical = 6.dp)) {
                Text("غرف max", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("المحركات الكاملة بمكان واحد. كل الشخصيات والأمثلة داخل التطبيق، تشتغل بدون نت.", color = p.text2, fontSize = 12.sp)
            }
        }
        items(rooms, key = { it.en }) { r ->
            val tint = Color(r.tint)
            Card {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.clickable { go(r.room) }, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(tint.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) { LIcon(r.icon, tint, 28.dp) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(r.ar, color = p.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(6.dp)); Text(r.en, color = tint, fontSize = 12.sp)
                            }
                            Text(r.what, color = p.text2, fontSize = 12.sp, lineHeight = 17.sp)
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip("▶ افتح الغرفة", selected = true) { go(r.room) }
                        r.draw?.let { (label, pg) -> Chip("✏ $label") { go(pg) } }
                        r.chars?.let { e -> Chip("👥 الشخصيات والفيديوهات") { CharsFilter.engine = e; go(Page.ENGINE_CHARS) } }
                    }
                    r.chars?.let { e -> Thumbs(e) { c ->
                        when {
                            c.rig != null -> { com.shakhbat.psd2live.P2lOpen.asset = c.rig; go(Page.PSD2LIVE) }
                            else -> { CharsFilter.engine = e; go(Page.ENGINE_CHARS) }
                        }
                    } }
                }
            }
        }
        item {
            Card(onClick = { go(Page.ENGINES) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LIcon("cpu", p.text2, 22.dp); Spacer(Modifier.width(10.dp))
                    Text("كل محركات الاستوديو (الرسم، البكسل، الفيزياء…)", color = p.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    LIcon("chevron-left", p.text2, 18.dp)
                }
            }
        }
        item { Spacer(Modifier.height(90.dp)) }
    }
}

/** صور مصغرة لشخصيات محرك (من assets، تنقرى بالخلفية حتى ما تعلّك الواجهة). */
@Composable
private fun Thumbs(e: EngineCharacters.Engine, open: (EngineCharacters.Character) -> Unit) {
    val ctx = LocalContext.current
    val p = LocalPal.current
    val list = remember(e) { EngineCharacters.all.filter { it.engine == e } }
    var imgs by remember(e) { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    LaunchedEffect(e) {
        imgs = withContext(Dispatchers.IO) {
            list.mapNotNull { c ->
                runCatching {
                    ctx.assets.open(c.thumb).use { s ->
                        BitmapFactory.decodeStream(s, null, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap()
                    }
                }.getOrNull()?.let { c.id to it }
            }.toMap()
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (c in list) {
            Column(Modifier.width(84.dp).clickable { open(c) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(84.dp).clip(RoundedCornerShape(14.dp)).background(p.surface2), contentAlignment = Alignment.Center) {
                    imgs[c.id]?.let { Image(it, c.name, Modifier.size(84.dp), contentScale = ContentScale.Crop) } ?: LIcon("image", p.text2, 22.dp)
                    if (c.video != null) Box(Modifier.align(Alignment.BottomStart).padding(4.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 4.dp)) { Text("▶", color = Color.White, fontSize = 11.sp) }
                    if (c.rig != null) Box(Modifier.align(Alignment.BottomStart).padding(4.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 4.dp)) { Text("🎭", fontSize = 11.sp) }
                }
                Text(c.name, color = p.text, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
