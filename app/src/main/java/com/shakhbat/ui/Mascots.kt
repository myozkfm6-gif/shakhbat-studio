package com.shakhbat.ui

import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.widget.ImageView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.vibetoon.R

/**
 * الدمية (ترحيب/حالة فارغة) والسيف (علامة هوية صغيرة): الحركة الأصلية نفسها (نفس الإطارات والمدة) بخلفية
 * شفافة، بدون أي مؤثر. فك الإطارات يوقف لما الشاشة تختفي أو التطبيق يروح للخلفية، وما ينحطون فوق اللوحة.
 * إذا المستخدم فعّل «حركة مخففة» تبقى صورة ثابتة.
 */
@Composable
fun WelcomeMascot(modifier: Modifier = Modifier) = AnimatedRaw(R.raw.mascot_doll, modifier, "الدمية")

@Composable
fun SwordMark(modifier: Modifier = Modifier) = AnimatedRaw(R.raw.mascot_sword, modifier, "السيف")

@Composable
private fun AnimatedRaw(res: Int, modifier: Modifier, desc: String) {
    val ctx = LocalContext.current
    val still = com.mersam.android.ui.LocalUx.current.reduceMotion
    val owner = LocalLifecycleOwner.current
    val drawable = remember(res) {
        if (Build.VERSION.SDK_INT >= 28) runCatching {
            android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(ctx.resources, res))
        }.getOrNull()
        else runCatching { android.graphics.drawable.BitmapDrawable(ctx.resources, android.graphics.BitmapFactory.decodeStream(ctx.resources.openRawResource(res))) }.getOrNull()
    }
    DisposableEffect(owner, drawable, still) {
        val anim = if (Build.VERSION.SDK_INT >= 28) drawable as? AnimatedImageDrawable else null
        fun play(on: Boolean) { if (anim != null) { if (on && !still) anim.start() else anim.stop() } }
        val obs = LifecycleEventObserver { _, e ->
            when (e) { Lifecycle.Event.ON_RESUME -> play(true); Lifecycle.Event.ON_PAUSE -> play(false); else -> Unit }
        }
        owner.lifecycle.addObserver(obs)
        play(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        onDispose { owner.lifecycle.removeObserver(obs); play(false) }
    }
    AndroidView({ c -> ImageView(c).apply { scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = desc } }, modifier) { it.setImageDrawable(drawable) }
}

/** الزخارف المتحركة (الدمية والسيف): مطفية افتراضياً، تنشغل من الإعدادات. */
fun decorOn(c: android.content.Context) = c.getSharedPreferences("shakhbat_ui", android.content.Context.MODE_PRIVATE).getBoolean("decor", false)
fun setDecor(c: android.content.Context, v: Boolean) = c.getSharedPreferences("shakhbat_ui", android.content.Context.MODE_PRIVATE).edit().putBoolean("decor", v).apply()
