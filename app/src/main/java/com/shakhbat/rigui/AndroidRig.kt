package com.shakhbat.rigui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.media.MediaMetadataRetriever
import com.mersam.android.PrimCanvas
import com.mersam.android.media.Mp4Writer
import com.shakhbat.rig.Atlas
import com.shakhbat.rig.DrawItem
import java.io.File

/** راسم عناصر الهيكل على Canvas أندرويد: أشكال متجهية، مثلثات مكسوة بصور الأطلس، وأقنعة قص. */
/** صيغ التصدير المدعومة فعلاً. MOV غير مدعومة. */
enum class VideoFormat(val ext: String, val ar: String) { MP4("mp4", "MP4"), WEBM("webm", "WebM"), PNG("zip", "PNG شفاف") }

class AndroidRig(private val atlas: Atlas? = null, private val pages: Map<String, Bitmap> = emptyMap()) {
    private val texPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shaders = HashMap<String, BitmapShader>()
    private val clipPath = Path()

    fun draw(c: Canvas, items: List<DrawItem>) {
        var clipped = false
        for (it in items) when (it) {
            is DrawItem.ClipStart -> {
                if (clipped) c.restore()
                clipPath.reset(); clipPath.moveTo(it.xy[0], it.xy[1]); for (k in 2 until it.xy.size step 2) clipPath.lineTo(it.xy[k], it.xy[k + 1]); clipPath.close()
                c.save(); c.clipPath(clipPath); clipped = true
            }
            is DrawItem.ClipEnd -> if (clipped) { c.restore(); clipped = false }
            is DrawItem.Vec -> PrimCanvas.draw(c, listOf(it.ink), emptyList())
            is DrawItem.Tex -> drawTex(c, it)
        }
        if (clipped) c.restore()
    }

    private fun drawTex(c: Canvas, t: DrawItem.Tex) {
        val r = atlas?.regions?.get(t.image) ?: return
        val page = pages[r.page] ?: return
        texPaint.shader = shaders.getOrPut(r.page) { BitmapShader(page, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        texPaint.alpha = (t.color ushr 24) and 255
        val n = t.xy.size / 2
        val tex = FloatArray(n * 2) { k -> if (k % 2 == 0) r.x + t.uv[k] * r.w else r.y + t.uv[k] * r.h }
        val idx = ShortArray(t.tri.size) { t.tri[it].toShort() }
        c.drawVertices(Canvas.VertexMode.TRIANGLES, n * 2, t.xy, 0, tex, 0, null, 0, idx, 0, idx.size, texPaint)
    }

    companion object {
        /**
         * يصدّر فيديو MP4 إطاراً إطاراً ثم يتحقق من الملف الناتج (المدة، المقاس، عدد الإطارات) ويرجع تقرير التحقق.
         * [frame] يرسم الإطار رقم i على Canvas بحجم width×height.
         */
        fun exportMp4(out: File, width: Int, height: Int, fps: Int, frames: Int, progress: (Int) -> Unit = {}, cancelled: () -> Boolean = { false }, frame: (Int, Canvas) -> Unit): String =
            exportVideo(out, VideoFormat.MP4, width, height, fps, frames, progress, cancelled) { i, c, _ -> frame(i, c) }

        /**
         * تصدير بالصيغة المختارة: MP4 (H.264)، WebM (VP8، بلا صوت)، أو تسلسل PNG بخلفية شفافة داخل ملف ZIP.
         * [frame] يستلم (رقم الإطار، اللوحة، شفاف؟)؛ عند الشفافية لا يرسم الخلفية.
         * بعد التصدير يُفحص الملف الناتج فعلياً ويرجع تقرير الفحص.
         */
        fun exportVideo(out: File, fmt: VideoFormat, width: Int, height: Int, fps: Int, frames: Int, progress: (Int) -> Unit = {}, cancelled: () -> Boolean = { false }, audio: ShortArray? = null, audioRate: Int = 22050, frame: (Int, Canvas, Boolean) -> Unit): String {
            val w = width and 1.inv(); val h = height and 1.inv()
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            if (fmt == VideoFormat.PNG) {
                try {
                    out.parentFile?.mkdirs()
                    java.util.zip.ZipOutputStream(out.outputStream().buffered()).use { z ->
                        for (i in 0 until frames) {
                            if (cancelled()) throw InterruptedException("أُلغي التصدير")
                            bmp.eraseColor(android.graphics.Color.TRANSPARENT)
                            frame(i, c, true)
                            z.putNextEntry(java.util.zip.ZipEntry("frame_%04d.png".format(i)))
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, z); z.closeEntry()
                            if (i % 6 == 0) progress(i * 100 / frames)
                        }
                    }
                } catch (e: Throwable) { out.delete(); throw e } finally { bmp.recycle() }
                return verifyPng(out, w, h, frames)
            }
            val wr = Mp4Writer(out, w, h, fps, webm = fmt == VideoFormat.WEBM)
            try {
                if (audio != null && audio.isNotEmpty()) wr.setAudio(audio, audioRate)
                wr.start()
                for (i in 0 until frames) {
                    if (cancelled()) throw InterruptedException("أُلغي التصدير")
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    frame(i, c, false)
                    wr.frame(bmp)
                    if (i % 6 == 0) progress(i * 100 / frames)
                }
                wr.finish()
            } catch (e: Throwable) { wr.release(); out.delete(); throw e } finally { bmp.recycle() }
            return verify(out, w, h, frames / fps.toFloat(), frames)
        }

        /** فحص تسلسل PNG: عدد الملفات، مقاس أول وآخر إطار، ووجود شفافية فعلية. */
        fun verifyPng(f: File, w: Int, h: Int, frames: Int): String = try {
            java.util.zip.ZipFile(f).use { z ->
                val names = z.entries().toList().map { it.name }.filter { it.endsWith(".png") }.sorted()
                fun dec(n: String) = z.getInputStream(z.getEntry(n)).use { android.graphics.BitmapFactory.decodeStream(it) }
                val first = names.firstOrNull()?.let { dec(it) }; val last = names.lastOrNull()?.let { dec(it) }
                val okSize = first != null && last != null && first.width == w && first.height == h && last.width == w && last.height == h
                val alpha = first?.let { b -> b.hasAlpha() && b.getPixel(0, 0) ushr 24 == 0 } ?: false
                first?.recycle(); last?.recycle()
                val ok = okSize && names.size == frames
                (if (ok) "✓ تم التحقق من تسلسل PNG: " else "⚠ تسلسل PNG لا يطابق المطلوب: ") +
                    "${names.size} صورة (المطلوب $frames)، المقاس ${w}×$h، " + (if (alpha) "الخلفية شفافة" else "تنبيه: الزاوية ليست شفافة")
            }
        } catch (e: Exception) { "⚠ تعذر فحص تسلسل PNG: ${e.message}" }

        /** فحص الفيديو الناتج فعلياً بعد التصدير. */
        fun verify(f: File, w: Int, h: Int, seconds: Float, frames: Int): String {
            val m = MediaMetadataRetriever()
            return try {
                m.setDataSource(f.absolutePath)
                val dur = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val vw = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                val vh = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val n = if (android.os.Build.VERSION.SDK_INT >= 28) m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull() else null
                val okDur = kotlin.math.abs(dur / 1000f - seconds) <= 0.15f
                val okSize = vw == w && vh == h
                val okFrames = n == null || kotlin.math.abs(n - frames) <= 1
                val hasAudio = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
                buildString {
                    append(if (okDur && okSize && okFrames) "✓ تم التحقق من الفيديو: " else "⚠ الفيديو لا يطابق المطلوب: ")
                    append("المدة ${"%.2f".format(dur / 1000f)} ث (المطلوب ${"%.2f".format(seconds)})، المقاس ${vw}×$vh (المطلوب ${w}×$h)")
                    append(if (n != null) "، الإطارات $n (المطلوب $frames)" else "، عدد الإطارات غير متاح بهذا الإصدار من أندرويد")
                    append(if (hasAudio) "، فيه صوت" else "، بلا صوت")
                }
            } catch (e: Exception) { "⚠ تعذر فحص الفيديو: ${e.message}" } finally { runCatching { m.release() } }
        }
    }
}
