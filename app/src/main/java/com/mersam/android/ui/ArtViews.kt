package com.mersam.android.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import com.mersam.android.PrimCanvas
import com.mersam.art.CharacterPainter
import com.mersam.art.CharacterSpec
import com.mersam.art.Compose
import com.mersam.art.Expr
import com.mersam.art.Face
import com.mersam.art.Level
import com.mersam.art.Picture
import com.mersam.art.Poses
import com.mersam.art.Viseme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** صورة من المحرك تُرسم في الخلفية (لا تجمد الواجهة) ثم تعرض. */
@Composable
fun PictureView(key: Any, modifier: Modifier = Modifier, scale: Float = 0.5f, make: () -> Picture) {
    val bmp by produceState<Bitmap?>(null, key) { value = withContext(Dispatchers.Default) { runCatching { PrimCanvas.bitmap(make(), scale) }.getOrNull() } }
    val b = bmp
    if (b == null) Box(modifier.fillMaxWidth().aspectRatio(16f / 9f), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = LocalPal.current.accent) }
    else Image(b.asImageBitmap(), null, modifier.fillMaxWidth().aspectRatio(b.width.toFloat() / b.height), contentScale = ContentScale.Fit)
}

/** صورة من ملف (إطار، لوحة قصة، مرجع) تُقرأ مصغرة في الخلفية. */
@Composable
fun FileImage(file: File, modifier: Modifier = Modifier, stamp: Any = file.lastModified()) {
    val bmp by produceState<Bitmap?>(null, file.path, stamp) {
        value = withContext(Dispatchers.IO) { runCatching { android.graphics.BitmapFactory.decodeFile(file.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }) }.getOrNull() }
    }
    bmp?.let { Image(it.asImageBitmap(), null, modifier.fillMaxWidth().aspectRatio(it.width.toFloat() / it.height), contentScale = ContentScale.Fit) }
}

/**
 * شخصية حية: ترسم إطاراً جديداً كل 1/24 ثانية من حركة المحرك (تنفس، تكلم، تفكير، تلويح). [talking] يحرك الفم.
 */
@Composable
fun LiveCharacter(spec: CharacterSpec, motion: String, talking: Boolean = false, expr: Expr = Expr.HAPPY, yaw: Float = 22f, modifier: Modifier = Modifier) {
    var t by remember { mutableFloatStateOf(0f) }
    val ux = LocalUx.current
    LaunchedEffect(motion) {
        var last = 0L; val start = withFrameNanos { it }
        while (true) withFrameNanos { now -> if (now - last > 41_000_000L) { last = now; t = (now - start) / 1e9f * (if (ux.reduceMotion) 0.6f else 1f) } }
    }
    val m = Poses.motion(motion) ?: Poses.IDLE
    Canvas(modifier) {
        val pose = m.at(t / m.beats).let { it.copy(yaw = it.yaw + yaw) }
        val vis = if (talking) listOf(Viseme.A, Viseme.E, Viseme.O, Viseme.MBP, Viseme.I)[((t * 9).toInt()) % 5] else null
        val blink = (t % 3.3f) < 0.12f
        val d = CharacterPainter.draw(spec, pose, Face(expr, vis, blink))
        val b = d.bounds
        val px = size.height * 0.9f * spec.height / b.h.coerceAtLeast(1f)
        val xf = Compose.place(spec, size.width / 2f, size.height * 0.96f, px)
        val inks = Compose.inks(d, Level.FINAL, xf)
        drawIntoCanvas { PrimCanvas.draw(it.nativeCanvas, inks, emptyList()) }
    }
}
