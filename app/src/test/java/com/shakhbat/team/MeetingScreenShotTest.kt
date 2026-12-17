package com.shakhbat.team

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.mersam.android.ui.Look
import com.mersam.android.ui.MersamTheme
import com.mersam.android.ui.Ux
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** غرفة الاجتماعات كصورة حقيقية (بدون محاكي): أسطر نقاش حقيقية من اختبار السيرفر. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi")
class MeetingScreenShotTest {
    @Test fun meetingRoomRenders() {
        TeamPrefs.meetingStart("ارسملي شخصية كرتونية جديدة اسمها زوزو، بنت صغيرة شعرها أحمر وتلبس فستان أصفر")
        listOf(
            Triple("supervisor", "المشرف", "هلا شباب، عدنا طلب جديد: شخصية زوزو. نبدي بالمخطط وحارس الشخصيات، وكل واحد يحجي رأيه."),
            Triple("planner", "المخطط", "اقترح نبدأ بحارس الشخصيات نحدد مواصفات زوزو، وبعدين المخرج الفني يحدد الأسلوب، والرسام يرسم."),
            Triple("character_bible", "حارس الشخصيات", "سجلت زوزو: شعر أحمر، فستان أصفر، عيون واسعة. هاي الثوابت لازم ما تتغير."),
            Triple("art_director", "المخرج الفني", "خطوط سودة واضحة وألوان مشبعة، والإيدين والرجلين كل وحدة بطبقتها حتى تتحرك."),
            Triple("drawing", "الرسام", "هسه أرسم زوزو خطوة خطوة: الراس، الشعر، الفستان، وبعدين الإيدين والرجلين."),
            Triple("critic", "الناقد", "يا الرسام، الوجه حلو بس العيون صغيرة شوية على الأسلوب الكرتوني. كبّرها وكلشي تمام."),
        ).forEach { (a, n, t) -> TeamPrefs.meetingSay(a, n, t) }
        // نشغل شاشة فارغة بـRobolectric (ما تحتاج تسجيل بالـmanifest، فملف التثبيت يبقى نظيف)
        val ctl = org.robolectric.Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup()
        val act = ctl.get()
        act.setContent {
            MersamTheme(Look.L, Ux(false, true)) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(Modifier.fillMaxSize().background(com.mersam.android.ui.LocalPal.current.bg)) { MeetingScreen() }
                }
            }
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(200, java.util.concurrent.TimeUnit.MILLISECONDS)
        // نرسم الشاشة نفسها على صورة (رسم برمجي حقيقي بمحرك أندرويد الرسومي، بدون PixelCopy)
        val v = act.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val out = File(System.getProperty("shot.dir") ?: "build/shots").apply { mkdirs() }.resolve("meeting.png")
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue("الصورة فاضية", bmp.width > 100 && bmp.height > 100)
    }
}
