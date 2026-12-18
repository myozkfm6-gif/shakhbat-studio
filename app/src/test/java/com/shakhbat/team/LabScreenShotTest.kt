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
import com.mersam.util.JObj
import com.mersam.util.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** مختبر المتخصصين كصورة حقيقية، من رد السيرفر الحقيقي (lab.json انولد من سجل المتخصصين نفسه). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h1600dp-xhdpi")
class LabScreenShotTest {
    @Suppress("UNCHECKED_CAST")
    private fun load(): JObj = JObj(Json.parse(javaClass.classLoader!!.getResource("lab.json")!!.readText()) as Map<String, Any?>)

    @Test fun parserReadsServerRegistry() {
        val o = load()
        val (items, res) = parseLab(o.obj("lab")!!)
        assertEquals(15, items.count { it.group != "studio" })
        assertTrue(items.first { it.id == "pose_analyst" }.status == "active")
        assertTrue(items.first { it.id == "pose_analyst" }.lastRun.contains("نجح"))
        assertTrue(items.filter { it.status == "blocked" }.all { it.why.isNotBlank() })
        assertTrue(res.contains("1650"))
        val st = parseStyle(o.obj("style")!!)
        assertEquals("#182020", st.lineColor); assertEquals(4, st.lineSize); assertTrue(st.palette.size >= 10)
    }

    @Test fun labRenders() {
        val o = load()
        val (items, res) = parseLab(o.obj("lab")!!)
        val st = parseStyle(o.obj("style")!!)
        val ctl = org.robolectric.Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup()
        val act = ctl.get()
        act.setContent {
            MersamTheme(Look.L, Ux(false, true)) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(Modifier.fillMaxSize().background(com.mersam.android.ui.LocalPal.current.bg)) {
                        LabContent(true, items, res, st, true, null, "✓ تحولت: 166 أمر رسم على 6 طبقات، بنفس أبعاد الصورة. انضافت للوحة شخبط.", null,
                            mapOf("photo_cartoon" to "PASS: 41 أمر، طبقات [base, shape_big, shape_mid, outline] (212 م.ث)", "object_locator" to "BLOCKED: يحتاج GPU"),
                            {}, {}, {}, {}, {}, {})
                    }
                }
            }
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(200, java.util.concurrent.TimeUnit.MILLISECONDS)
        val v = act.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val out = File(System.getProperty("shot.dir") ?: "build/shots").apply { mkdirs() }.resolve("lab.png")
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(bmp.width > 100 && bmp.height > 100)
    }
}
