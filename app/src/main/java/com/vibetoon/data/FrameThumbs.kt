package com.vibetoon.data

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.vibetoon.domain.perf.CellCacheKey
import com.vibetoon.domain.perf.FrameThumbPolicy
import com.vibetoon.domain.perf.FrameThumbStore
import java.io.File
import java.util.concurrent.Executors

/**
 * 0.3.1: миниатюры рисунков покадровых слоёв на таймлайне. Декод - один фоновый поток низкого приоритета,
 * PNG читается уменьшенным (inSampleSize) и масштабируется до [FrameThumbPolicy.THUMB_PX]. Отрисовка не ждёт:
 * пока миниатюры нет, плитка пустая (или показывает прежнюю версию); готовые пачкой просят одну перерисовку ([onReady]).
 * Правила кэша и ключей - в [FrameThumbStore] (проверяются unit-тестами).
 */
class FrameThumbs(context: Context, private val onReady: () -> Unit) {
    private val store: FrameThumbStore<ImageBitmap>
    init {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val budget = FrameThumbPolicy.budgetBytes(am?.memoryClass ?: 0, am?.isLowRamDevice == true)
        store = FrameThumbStore<ImageBitmap>(budget, { it.width.toLong() * it.height * 4L })
    }
    private val pool = Executors.newSingleThreadExecutor { r ->
        Thread(r, "vt-frame-thumbs").also { it.isDaemon = true; it.priority = Thread.MIN_PRIORITY }
    }

    private fun statOf(path: String): LongArray? {
        val f = File(path)
        return if (f.isFile) longArrayOf(f.lastModified(), f.length()) else null
    }

    /** Миниатюра файла [file] или null; [decode] - заказать декод, если её нет (не во время Play). */
    fun get(file: File, decode: Boolean): ImageBitmap? {
        val key = store.keyOf(file.absolutePath, SystemClock.uptimeMillis(), ::statOf) ?: return null
        val shown = store.show(key)
        if (decode && store.get(key) == null) request(file, key)
        return shown
    }

    private fun request(file: File, key: CellCacheKey) {
        val gen = store.begin(key) ?: return
        try {
            pool.execute {
                var img: ImageBitmap? = null
                try {
                    if (gen == store.generation) img = decode(file)?.asImageBitmap()
                } catch (t: Throwable) {
                    Log.w("VT/FrameThumbs", "thumb of ${file.name} failed: ${t.message}")
                }
                val now = statOf(file.absolutePath)?.let { CellCacheKey(file.absolutePath, it[0], it[1]) }
                val stored = store.finish(key, gen, img, now)
                if (stored || now != key) onReady()   // новая картинка или файл изменился - перерисовать и заказать снова
            }
        } catch (t: java.util.concurrent.RejectedExecutionException) {
            store.finish(key, gen, null, null)
        }
    }

    private fun decode(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = FrameThumbPolicy.sampleSize(bounds.outWidth, bounds.outHeight)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val big = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val (w, h) = FrameThumbPolicy.scaledSize(big.width, big.height).let { it[0] to it[1] }
        if (w == big.width && h == big.height) return big
        return Bitmap.createScaledBitmap(big, w, h, true).also { if (it !== big) big.recycle() }
    }

    /** Файл рисунка перезаписан: при следующей отрисовке миниатюра декодируется заново (прежняя видна до готовности). */
    fun invalidate(file: File) = store.invalidate(file.absolutePath)

    fun trim(level: Int) { if (FrameThumbPolicy.dropOnTrim(level)) store.clear() }

    /** Смена проекта. */
    fun clear() = store.clear()

    fun release() {
        store.clear()
        pool.shutdown()
    }
}
