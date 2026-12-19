package com.mersam.android.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * هوية مرسام: «حبر وكهرمان». خلفية حبرية زرقاء داكنة مريحة للسهر الطويل، ولون كهرماني دافئ للأفعال الرئيسية،
 * وفيروزي (لون وشاح بندق) للحالات والنجاح. الوضع الفاتح «ورق» بلون الورق الكريمي.
 */
object Mersam {
    // شخبط: «ليل البنفسج والبرتقال» — قريب من ڤيلرو بس أهدأ وأرتب: خلفية بنفسجية فحمية، وبرتقالي ڤيلرو للأفعال
    val Ink = Color(0xFF17161D); val Surface = Color(0xFF211F29); val Surface2 = Color(0xFF2B2934); val Line = Color(0xFF393644)
    val Amber = Color(0xFFF28B45); val AmberSoft = Color(0xFFF6B27F); val Teal = Color(0xFF5CC8B0); val Coral = Color(0xFFEF6B6B)
    val Text = Color(0xFFF3ECE4); val Text2 = Color(0xFFADA4B5)
    val Paper = Color(0xFFF8F4EE); val PaperSurface = Color(0xFFFFFFFF); val PaperSurface2 = Color(0xFFF0EAE2); val PaperLine = Color(0xFFE0D8CD); val InkText = Color(0xFF221F29); val InkText2 = Color(0xFF6E6775)
}

/**
 * ألوان الواجهة. [accent] للأزرار الرئيسية، [ai] لكل ما يخص المساعد الذكي، [ok] للنجاح والحفظ، [warn] للتنبيهات،
 * [soft] خلفية ناعمة للبطاقات الثانوية، [onAccent] لون النص فوق الزر الرئيسي.
 */
class Palette(val bg: Color, val surface: Color, val surface2: Color, val line: Color, val text: Color, val text2: Color, val accent: Color = Mersam.Amber, val ok: Color = Mersam.Teal, val bad: Color = Mersam.Coral,
              val ai: Color = Color(0xFF9B9DF0), val warn: Color = Color(0xFFF2B66D), val soft: Color = surface2, val onAccent: Color = Mersam.Ink, val dark: Boolean = true)

/** هوية شخبط الفاتحة (التكليف الشامل): قماش دافئ، حبر أسود، مرجاني للأفعال، لافندر للذكاء، نعناعي للنجاح، كهرماني للتنبيه. */
object Light {
    val Canvas = Color(0xFFF7F5F0); val White = Color(0xFFFFFFFF); val Ink = Color(0xFF202630); val Slate = Color(0xFF78818D)
    val Border = Color(0xFFE5E7EB); val Coral = Color(0xFFFF805D); val Amber = Color(0xFFF2B66D); val Mint = Color(0xFF63C7B2)
    val Lavender = Color(0xFF8F91E8); val SoftBlue = Color(0xFFEDF2F7)
}

val LocalPal = staticCompositionLocalOf { Palette(Mersam.Ink, Mersam.Surface, Mersam.Surface2, Mersam.Line, Mersam.Text, Mersam.Text2) }
val LocalUx = staticCompositionLocalOf { Ux(true, false) }

/** تفضيلات التفاعل: اهتزاز خفيف قابل للتعطيل، وحركة مخففة (أقصر وأهدأ، لكنها لا تُلغى). */
data class Ux(val haptics: Boolean, val reduceMotion: Boolean) { fun ms(base: Int) = if (reduceMotion) (base * 0.55f).toInt().coerceAtLeast(90) else base }

/**
 * ثلاث هويات قابلة للاختيار (من الإعدادات):
 *  A «ورق وفحم»: ورقي دافئ فاتح، نص فحمي، تأكيد برتقالي محروق.
 *  B «استوديو الليل»: داكن هادئ بلون تأكيد واحد (برتقالي)، مريح للسهر.
 *  C «محايد»: رمادي محايد بلا صبغة، حتى ألوان الرسم على اللوحة تنقرا صح (Canvas-first).
 */
enum class Look(val ar: String, val dark: Boolean) { L("شخبط الفاتح", false), A("ورق وفحم", false), B("استوديو الليل", true), C("محايد للوحة", true) }

fun paletteOf(look: Look): Palette = when (look) {
    Look.L -> Palette(Light.Canvas, Light.White, Light.SoftBlue, Light.Border, Light.Ink, Light.Slate, accent = Light.Coral, ok = Light.Mint, bad = Color(0xFFE5484D),
        ai = Light.Lavender, warn = Light.Amber, soft = Light.SoftBlue, onAccent = Color.White, dark = false)
    Look.A -> Palette(Color(0xFFF6F1E8), Color(0xFFFFFCF7), Color(0xFFEDE6DA), Color(0xFFD9CFBF), Color(0xFF26231F), Color(0xFF6B645A), accent = Color(0xFFB8621F), ok = Color(0xFF2F7D6B), bad = Color(0xFFB23B3B), onAccent = Color.White, dark = false)
    Look.B -> Palette(Mersam.Ink, Mersam.Surface, Mersam.Surface2, Mersam.Line, Mersam.Text, Mersam.Text2)
    Look.C -> Palette(Color(0xFF1E1E1F), Color(0xFF282829), Color(0xFF323234), Color(0xFF444446), Color(0xFFECECEC), Color(0xFFA3A3A6), accent = Color(0xFFE0E0E0), ok = Color(0xFF7FBF9A), bad = Color(0xFFE07A7A), onAccent = Color(0xFF1E1E1F))
}

@Composable
fun MersamTheme(look: Look, ux: Ux, content: @Composable () -> Unit) {
    val pal = paletteOf(look)
    val onAccent = pal.onAccent
    val scheme = if (look.dark) darkColorScheme(primary = pal.accent, onPrimary = onAccent, secondary = pal.ok, background = pal.bg, surface = pal.surface, onSurface = pal.text, onBackground = pal.text, surfaceVariant = pal.surface2, outline = pal.line, error = pal.bad)
    else lightColorScheme(primary = pal.accent, onPrimary = onAccent, secondary = pal.ok, background = pal.bg, surface = pal.surface, onSurface = pal.text, onBackground = pal.text, surfaceVariant = pal.surface2, outline = pal.line, error = pal.bad)
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalPal provides pal, LocalUx provides ux, LocalLayoutDirection provides LayoutDirection.Rtl, content = content)
    }
}

private val iconCache = HashMap<String, ImageVector>()

/** أيقونة Lucide بخط 2 وأطراف دائرية. */
fun lucide(name: String): ImageVector = iconCache.getOrPut(name) {
    val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    for (d in LUCIDE[name] ?: LUCIDE.getValue("circle-help")) b.addPath(addPathNodes(d), stroke = SolidColor(Color.White), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    b.build()
}

@Composable fun LIcon(name: String, tint: Color = LocalPal.current.text, size: Dp = 22.dp, modifier: Modifier = Modifier) = Icon(lucide(name), null, modifier.size(size), tint = tint)

/** يهتز اهتزازاً خفيفاً إن كان مفعلاً. */
@Composable fun rememberHaptic(): () -> Unit { val v = LocalView.current; val ux = LocalUx.current; return remember(ux) { { if (ux.haptics) v.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK) } } }

/**
 * زر بأيقونة متحركة: انضغاط بنابض (Spring) وموجة لمس، ودوران 360° عند اللمس للأيقونات المناسبة.
 */
@Composable
fun SpinButton(icon: String, label: String? = null, spin: Boolean = true, tint: Color = LocalPal.current.text, bg: Color = LocalPal.current.surface2, size: Dp = 44.dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val ux = LocalUx.current
    val scale by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0.88f else 1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium), label = "s")
    val rot = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Box(Modifier.size(size).scale(scale).clip(RoundedCornerShape(size / 3)).background(bg).clickable(src, ripple()) {
            haptic()
            if (spin) scope.launch { rot.snapTo(0f); rot.animateTo(360f, tween(ux.ms(520))) }
            onClick()
        }, contentAlignment = Alignment.Center) { LIcon(icon, tint, size * 0.5f, Modifier.rotate(rot.value)) }
        if (label != null) { Spacer(Modifier.height(4.dp)); Text(label, color = LocalPal.current.text2, fontSize = 11.sp, maxLines = 1) }
    }
}

/** زر رئيسي عريض. */
@Composable
fun PrimaryButton(text: String, icon: String? = null, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = LocalPal.current.accent, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0.95f else 1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "p")
    val haptic = rememberHaptic()
    Row(modifier.scale(scale).clip(RoundedCornerShape(14.dp)).background(if (enabled) color else LocalPal.current.line).clickable(src, ripple(), enabled = enabled) { haptic(); onClick() }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (icon != null) { LIcon(icon, LocalPal.current.onAccent, 18.dp); Spacer(Modifier.width(8.dp)) }
        Text(text, color = LocalPal.current.onAccent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val p = LocalPal.current
    val m = modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.surface).border(1.dp, p.line.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
    // عمود مو Box: لو البطاقة بيها أكثر من عنصر لازم ينرتبون جوه بعض، مو فوق بعض
    Column((if (onClick != null) m.clickable(onClick = onClick) else m).padding(14.dp)) { content() }
}

@Composable fun Title(t: String, sub: String? = null) {
    val p = LocalPal.current
    Column(Modifier.padding(bottom = 10.dp)) {
        Text(t, color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (sub != null) Text(sub, color = p.text2, fontSize = 13.sp)
    }
}

@Composable fun Chip(text: String, selected: Boolean = false, onClick: () -> Unit) {
    val p = LocalPal.current
    val haptic = rememberHaptic()
    Text(text, color = if (selected) p.onAccent else p.text, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(if (selected) p.accent else p.surface2).clickable { haptic(); onClick() }.padding(horizontal = 12.dp, vertical = 7.dp))
}
