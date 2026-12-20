package com.shakhbat.pixel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mersam.android.ui.Card
import com.mersam.android.ui.LIcon
import com.mersam.android.ui.LocalPal
import com.mersam.android.ui.Page

/** محرك من محركات الاستوديو: اسم عربي وإنكليزي، أيقونة ولون مميز، وصف صادق لشنو يسوي فعلاً، والمصدر/الترخيص. */
data class Engine(val ar: String, val en: String, val icon: String, val tint: Long, val what: String, val origin: String, val page: Page)

val ENGINES = listOf(
    Engine("محرك الرسم الأساسي", "Paint Engine", "brush", 0xFFF59E0B, "رسم بالفرشاة والطبقات والتحريك فريم بفريم. شخبط يرسم بيه ضربات حقيقية تنحفظ وتنلغى بالتراجع.", "VibeToon (استعمال شخصي غير تجاري)", Page.DRAW),
    Engine("استوديو البكسل", "Pixel Studio", "grid-3x3", 0xFF8B5CF6, "شبكة خلايا حقيقية 16–512، 15 أداة، طبقات وإطارات وقشر البصل، تصدير PNG/GIF/ورقة/MP4، ورسام بكسل يرسم ويفحص.", "محرك شخبط (أفكار PerfectPixel MIT وPixelorama MIT)", Page.PIXEL),
    Engine("غرفة الفيزياء", "Physics Room", "atom", 0xFF14B8A6, "14 نظام محاكاة حقيقي على سيرفرك: قماش، شعر، عضلات، سوائل، رمل، نار ودخان، مشي بقدم ثابتة، وفيزياء كرتونية. تنعدل بالكلام وتنصدر فيديو وإطارات وعظام.", "محرك شخبط (خوارزميات XPBD/PBF مدروسة من PhysStudio Apache-2.0، بدون نسخ كود)", Page.PHYSICS),
    Engine("غرفة العظام والتحريك", "OpenBone Studio", "bone", 0xFF10B981, "مشغّل OpenBone الأصلي: 12 مثال بالعربي، مشاريعك، لوحة بإصبعين (تكبير وتحريك ولف)، الحركات وآلات الحالة والأزياء، جويستك 360 على العظام الحقيقية، وتصدير PNG/GIF/MP4 للمعرض.", "OpenBone (MIT، UXCentury) — منقول كامل بدون تعديل", Page.OPENBONE),
    Engine("محرر OpenBone الكامل", "OpenBone Editor", "pen-tool", 0xFF059669, "المحرر الأصلي كامل داخل التطبيق: عظام ومفاتيح وشبكات وأوزان وIK وفيزياء وجزيئات وآلات حالة وسكربتات واستيراد وتصدير، بواجهة معرّبة والحفظ يرجع للاستوديو.", "OpenBone (MIT) — مبني من المصدر الأصلي", Page.OPENBONE_EDITOR),
    Engine("غرفة هيكل للعظام والأفلام", "Haykal (based on Rigby2D)", "bone", 0xFF0EA5A4, "المحرر الكامل بواجهة عربية: عظام وشبكات وأوزان وIK وقيود، ربط تلقائي لملفات PSD، مزامنة الشفاه، التفاف 2.5D، تأثيرات الفيلم، آلات الحالة، الحركة من الفيديو، استيراد PSD/SVG/Aseprite/Spine/DragonBones وتصدير صور وفيديو وهياكل للألعاب.", "Rigby2D (MIT أو Apache-2.0) — مبني من المصدر، وشخصيات عرضه بإذن فريقه", Page.HAYKAL),
    Engine("غرفة أومامو للدمى الحية", "Umamo", "sparkles", 0xFFF97316, "محرر أومامو الأصلي كامل: يحول PSD بطبقات إلى دمية حية بشبكات ومشوِّهات ومعاملات وأشكال مفتاحية وأشكال مزج ولصق وأقنعة، محرر UV وأطلس، إعادة ربط الطبقات، وتصدير MOC3 و.uma. العارض بمحرك أومامو نفسه على OpenGL ES.", "Umamo (GPL-3.0، بموافقة) — مبني من المصدر الأصلي", Page.UMAMO),
    Engine("غرفة أياتسوري للدمى", "Ayatsuri2D", "drama", 0xFF8B5CF6, "محرر Ayatsuri2D الأصلي كامل (Rust + egui + wgpu): استيراد PSD وكريتا، شبكات ومشوِّهات ومعاملات ومفاتيح، فيزياء وعظام وIK، أقنعة ومزج، تعابير ومشاهد وخط زمني وصوت، وتصدير moc3 وcmo3 و.aom وGIF وPNG.", "Ayatsuri2D (GPL-3.0، بموافقة) — مبني من المصدر الأصلي", Page.AYATSURI),
    Engine("غرفة PSD2Live", "PSD2Live", "layers", 0xFFEC4899, "مشغّل PSD2Live الأصلي (Rust p2l_runtime) على الهاتف: يشغّل دمى .p2lrt بالفيزياء والمقاطع والرمش والتنفس والنظر، وكل المعاملات بمنزلقات، بالراسم البرمجي الأصلي.", "PSD2Live (المحرر GPL-3.0 والمشغل MIT، بموافقة)", Page.PSD2LIVE),
    Engine("غرفة سينفيغ", "Synfig", "spline", 0xFFF97316, "نواة Synfig الأصلية ووحداتها الـ19 مبنية للهاتف: تفتح ملفات .sif/.sifz/.sfg وترسم بمحرك سينفيغ، تشغّل الحركة، تفعّل الطبقات وتعدّل خصائصها، تحفظ بصيغة سينفيغ وتصدّر GIF وPNG وورقة رسوم.", "Synfig (GPL-3.0، بموافقة)", Page.SYNFIG),
    Engine("شخصيات المحركات", "Engine Characters", "users", 0xFFEC4899, "كل شخصيات المحركات بمكان واحد: 6 من PSD2Live بطبقات وحركات، نيلا وريغبوترون والماموث والمشهد من هيكل، 12 مشهداً من سينفيغ مع فيديوهاتها، وملف أومامو. تنفتح بشخبط أو بهيكل.", "PSD2Live (CC0) وRigby2D (بإذن) وSynfig وUmamo (GPL-3.0، بموافقة)", Page.ENGINE_CHARS),
    Engine("أصول الألعاب", "Game Assets", "grid-3x3", 0xFFF97316, "بلاط تلقائي 47، خرائط عمودية للإضاءة 2D، أطلس صور، وتصدير البكسل لـAseprite وGodot.", "محرك شخبط (أجزاء مكيّفة من GameAssetStudio MIT)", Page.GAME_ASSETS),
    Engine("استوديو التحريك", "Animation Studio", "film", 0xFF06B6D4, "خط زمني وإطارات وسيطة وتحريك اللوحة.", "VibeToon + أدوات شخبط", Page.ANIMATE),
    Engine("استوديو العظام", "Bones & Rig", "bone", 0xFF22C55E, "هيكل عظمي، IK، أوزان، مكتبة حركات للشخصيات.", "محرك شخبط (مفاهيم مدروسة من Synfig بدون نسخ كود GPL)", Page.RIG),
    Engine("مختبر المتخصصين", "Specialists Lab", "scan-eye", 0xFFEF4444, "صورة ← كرتون بطبقات، فيديو ← هيكل حركة، دليل الأسلوب، وحالة كل أداة على السيرفر بصدق.", "خادم وكلاء شخبط (OpenCV، MediaPipe)", Page.LAB),
    Engine("استوديو الفيديو", "Video Studio", "clapperboard", 0xFF3B82F6, "تجميع المشاهد والصوت والتصدير فيديو.", "محرك شخبط", Page.VIDEO),
    Engine("فريق الوكلاء", "Agents Team", "users", 0xFFEC4899, "المخرج والرسام والناقد والمتخصصين يشتغلون سوة على مشروعك، ويا غرفة الاجتماعات.", "خادم وكلاء شخبط", Page.TEAM),
)

/** مركز المحركات: كل محرك بأيقونته واسمه بالعربي والإنكليزي، وينفتح بضغطة. */
@Composable
fun EnginesHub(go: (Page) -> Unit) {
    val p = LocalPal.current
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.padding(vertical = 6.dp)) {
                Text("مركز المحركات · Engines", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("كل محرك يحفظ شغله بمشروعه، وشخبط يفهم بأي محرك إنت ويشتغل بأدواته.", color = p.text2, fontSize = 12.sp)
            }
        }
        items(ENGINES) { e ->
            val tint = Color(e.tint)
            Card(onClick = { go(e.page) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(tint.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) { LIcon(e.icon, tint, 26.dp) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(e.ar, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(6.dp))
                            Text(e.en, color = tint, fontSize = 12.sp)
                        }
                        Text(e.what, color = p.text2, fontSize = 12.sp, lineHeight = 17.sp)
                        Text(e.origin, color = p.text2.copy(alpha = 0.7f), fontSize = 10.sp)
                    }
                    LIcon("chevron-left", p.text2, 18.dp)
                }
            }
        }
        item { Spacer(Modifier.height(90.dp)) }
    }
}
