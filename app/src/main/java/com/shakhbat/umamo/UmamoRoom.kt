package com.shakhbat.umamo

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
 * غرفة أومامو: بوابة لمحرر أومامو الأصلي (Kotlin Multiplatform + Compose) المبني من المصدر داخل شخبط.
 * المحرر نفسه يشتغل بنشاط مستقل [UmamoActivity] لأنه تطبيق Compose كامل بإعداداته وسمته ونوافذه، وعارضه
 * يرسم بمحرك أومامو الأصلي فوق OpenGL ES 3.0.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UmamoRoom(go: (Page) -> Unit) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    fun launch(uri: Uri? = null) {
        val i = Intent(ctx, UmamoActivity::class.java)
        if (uri != null) i.setAction(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.umamo.uma+zip").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(i)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? -> if (uri != null) launch(uri) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title("غرفة أومامو للدمى الحية", "محرر أومامو الأصلي كامل بواجهة عربية")
        Card {
            Text("يحوّل رسمة PSD بطبقات إلى دمية حية: رسمات وأجزاء، شبكات تتولد من الرسم، مشوِّهات التفاف ودوران، معاملات وأشكال مفتاحية وأشكال مزج، لصق، أقنعة وأوضاع مزج، محرر UV وحزم الأطلس، إعادة ربط الطبقات لما يتغير الملف، وتصدير MOC3 وملفات .uma.", color = p.text2, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            PrimaryButton("افتح محرر أومامو", icon = "pen-tool") { launch() }
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("🎭 افتح الدمية المثال (ريت PSD)") { ctx.startActivity(Intent(ctx, UmamoActivity::class.java).putExtra(UmamoActivity.EXTRA_SAMPLE, "characters/umamo/ret.psd")) }
                Chip("📂 افتح دمية .uma من الهاتف") { picker.launch(arrayOf("*/*")) }
                Chip("👥 شخصيات المحركات") { go(Page.ENGINE_CHARS) }
            }
            Text("الحفظ والفتح والتصدير من قائمة «ملف» داخل المحرر، وتختار مكان الملف بنفسك. اللغة من الإعدادات ▸ الواجهة ▸ اللغة.", color = p.text2, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }
        Card {
            Text("المصدر والترخيص", color = p.text, fontSize = 15.sp)
            Text("Umamo — GPL-3.0، مبني من المصدر الأصلي بموافقة أصحابه. التعديلات الوحيدة: عارض OpenGL ES بدل OpenGL المكتبي، والترجمة العربية، وحذف خطوط CJK الكبيرة (الجهاز يعرض الصينية واليابانية والكورية بخطوطه).", color = p.text2, fontSize = 12.sp)
        }
    }
}
