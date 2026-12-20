package com.shakhbat.ayatsuri

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

/**
 * غرفة أياتسوري: بوابة لمحرر Ayatsuri2D الأصلي (Rust + egui + wgpu) مبني من المصدر للأندرويد.
 * المحرر يشتغل بنشاط أصلي مستقل [AyatsuriActivity]؛ نوافذ فتح الملفات وحفظها تمر عبر نظام الأندرويد.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AyatsuriRoom(go: (Page) -> Unit) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title("غرفة أياتسوري للدمى", "محرر Ayatsuri2D الأصلي كامل بواجهة عربية")
        Card {
            Text("استوديو دمى ثنائية الأبعاد بأسلوب Live2D: استيراد PSD وكريتا وClip Studio، شبكات تلقائية ويدوية، مشوِّهات التفاف ودوران، معاملات ومفاتيح، فيزياء، عظام وIK، أقنعة وأنماط مزج، تعابير ومشاهد وخط زمني وصوت، وتصدير moc3 وcmo3 وصيغة ‎.aom، وإخراج GIF وPNG.", color = p.text2, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            PrimaryButton("افتح محرر أياتسوري", icon = "pen-tool") { ctx.startActivity(Intent(ctx, AyatsuriActivity::class.java)) }
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("👥 شخصيات المحركات") { go(Page.ENGINE_CHARS) }
                Chip("✨ غرفة أومامو") { go(Page.UMAMO) }
            }
            Text("الفتح والحفظ والتصدير من قائمة «ملف» داخل المحرر، وتختار مكان الملف من نافذة الأندرويد. اللغة من الإعدادات ▸ عام ▸ اللغة.", color = p.text2, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }
        Card {
            Text("حدود معروفة", color = p.text, fontSize = 15.sp)
            Text("• تصدير فيديو MP4/WebM/MOV يحتاج ffmpeg للحاسبة، فما يشتغل على الهاتف؛ GIF وPNG يشتغلون.\n• واجهة egui ما تعكس الاتجاه لليمين بالكامل، والنص المخلوط عربي ويا أرقام أو إنكليزي ممكن ترتيبه يتلخبط شوية.", color = p.text2, fontSize = 12.sp)
        }
        Card {
            Text("المصدر والترخيص", color = p.text, fontSize = 15.sp)
            Text("Ayatsuri2D — GPL-3.0 (وأجزاء MIT وApache-2.0)، مبني من المصدر الأصلي بموافقة أصحابه. تعديلات شخبط: نقطة دخول الأندرويد، نوافذ الملفات عبر الأندرويد، الترجمة العربية، وخط Noto Sans Arabic (OFL).", color = p.text2, fontSize = 12.sp)
        }
    }
}
