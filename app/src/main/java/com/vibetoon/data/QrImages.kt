package com.vibetoon.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.vibetoon.domain.qr.QrCode
import com.vibetoon.domain.qr.QrPrep

/**
 * 0.4.0: QR-коды кистей - картинка из матрицы [QrCode] и чтение QR с фото или скриншота (ZXing core, без камеры
 * и разрешений: снимок делает системная камера, файл выбирает пользователь).
 */
object QrImages {
    /** Тихая зона по стандарту - 4 модуля со всех сторон. */
    const val QUIET = 4
    /** Самая длинная сторона картинки при чтении: QR версии 40 (177 модулей) остаётся читаемым, память - умеренная. */
    private const val READ_SIDES = 2400

    /** Картинка QR: белый фон, чёрные модули, целый масштаб (каждый модуль - квадрат [px] x [px]). */
    fun render(q: QrCode, targetPx: Int = 1080): Bitmap {
        val modules = q.size + 2 * QUIET
        val px = (targetPx / modules).coerceAtLeast(2)
        val side = modules * px
        val pixels = IntArray(side * side) { -0x1 }
        for (y in 0 until q.size) for (x in 0 until q.size) {
            if (!q.get(x, y)) continue
            val ox = (x + QUIET) * px; val oy = (y + QUIET) * px
            for (dy in 0 until px) java.util.Arrays.fill(pixels, (oy + dy) * side + ox, (oy + dy) * side + ox + px, -0x1000000)
        }
        return Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888)
    }

    /** Текст QR на картинке или null (кода нет / не читается). */
    fun decode(bmp: Bitmap): String? {
        val w = bmp.width; val h = bmp.height
        if (w <= 0 || h <= 0) return null
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        return decodePixels(w, h, px)
    }

    /** 0.5.7: QR по ARGB-пикселям - [QrDecoder] (чистый JVM, проверяется тестами вместе с ZXing). */
    fun decodePixels(w: Int, h: Int, argb: IntArray): String? = QrDecoder.decodePixels(w, h, argb)

    /**
     * Итог чтения картинки: [text] - строка QR (null - кода нет); [opened] = false - файл не открылся как картинка;
     * [image] (0.5.8, только при keep = true и ненайденном коде) - открытая картинка для ручной рамки.
     */
    class UriRead(val text: String?, val opened: Boolean, val image: Bitmap? = null, val spots: List<com.vibetoon.domain.qr.QrScan.Spot> = emptyList())

    /** QR с картинки по [uri] (фото камеры, скриншот, PNG из чата): сначала крупно, затем уменьшенной. */
    fun decodeUri(ctx: Context, uri: Uri): String? = readUri(ctx, uri).text

    /** [keep] = true (0.5.8): код не найден автопоиском - картинка возвращается в [UriRead.image] для ручной рамки. */
    fun readUri(ctx: Context, uri: Uri, keep: Boolean = false): UriRead {
        // 0.5.7: размеры - отдельным проходом. Раньше результат decodeStream с inJustDecodeBounds (он ВСЕГДА null:
        // картинка не создаётся, заполняются только размеры) проверялся на null - и чтение заканчивалось, не
        // начавшись: «QR-код не найден» на любой картинке и любом снимке
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } }
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        var opened = false
        if (longest > 0) {
            // уменьшенные копии строит QrPrep.candidates - здесь одно чтение не крупнее READ_SIDES
            var sample = 1
            while (longest / (sample * 2) >= READ_SIDES) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
            val bmp = runCatching { ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } }.getOrNull()
            if (bmp != null) {
                opened = true
                found(bmp, keep)?.let { return it }
            }
        }
        // форматы, которые BitmapFactory не открыл (HEIF/AVIF и др.), - через ImageDecoder в программную память
        if (!opened && android.os.Build.VERSION.SDK_INT >= 28) {
            val bmp = runCatching {
                android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                    d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                    val l = maxOf(info.size.width, info.size.height)
                    if (l > READ_SIDES) d.setTargetSampleSize((l + READ_SIDES - 1) / READ_SIDES)
                }
            }.getOrNull()
            if (bmp != null) {
                opened = true
                found(bmp, keep)?.let { return it }
            }
        }
        return UriRead(null, opened)
    }

    /**
     * Автопоиск по всей картинке: найден код - итог; не найден - картинка для рамки ([keep]) или null (картинка освобождена).
     * 0.8.5: сначала все коды сразу ([QrDecoder.scan]): два и больше - картинка остаётся для окна обрезки ([UriRead.spots],
     * при [keep]), а не читается «первый попавшийся»; ровно один прочитанный - он; ни одного - прежний подробный поиск по
     * вариантам картинки. Пиксели картинки читаются один раз на оба прохода и после них не хранятся.
     */
    private fun found(bmp: Bitmap, keep: Boolean): UriRead? {
        val w = bmp.width; val h = bmp.height
        if (w <= 0 || h <= 0) { bmp.recycle(); return null }
        var text: String? = null
        var spots: List<com.vibetoon.domain.qr.QrScan.Spot> = emptyList()
        runCatching {
            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            spots = runCatching { QrDecoder.scan(w, h, px) }.getOrDefault(emptyList())
            text = when (com.vibetoon.domain.qr.QrScan.route(spots)) {
                com.vibetoon.domain.qr.QrScan.Route.CROP -> null
                com.vibetoon.domain.qr.QrScan.Route.SINGLE -> spots[0].text
                com.vibetoon.domain.qr.QrScan.Route.NONE -> decodePixels(w, h, px)
            }
        }
        if (spots.size >= 2) {
            if (keep) return UriRead(null, true, bmp, spots)
            bmp.recycle()
            return UriRead(null, true, null, spots)
        }
        if (text != null) { bmp.recycle(); return UriRead(text, true) }
        if (keep) return UriRead(null, true, bmp)
        bmp.recycle()
        return null
    }

    /** 0.5.8: самая длинная сторона копии картинки в окне ручной рамки (экран, а не чтение). */
    private const val PREVIEW_SIDE = 1280

    /** Копия картинки для окна ручной рамки (не крупнее [PREVIEW_SIDE]). */
    fun preview(bmp: Bitmap): Bitmap {
        val longest = maxOf(bmp.width, bmp.height)
        if (longest <= PREVIEW_SIDE) return bmp
        val k = PREVIEW_SIDE.toFloat() / longest
        return Bitmap.createScaledBitmap(bmp, maxOf(1, (bmp.width * k).toInt()), maxOf(1, (bmp.height * k).toInt()), true)
    }

    /** 0.5.8: QR только в рамке ([l], [t], [r], [b] - доли картинки) на [bmp]; null - не прочитан или рамка мала. */
    fun decodeRegion(bmp: Bitmap, l: Float, t: Float, r: Float, b: Float): String? {
        val w = bmp.width; val h = bmp.height
        val box = QrPrep.regionBox(w, h, l, t, r, b) ?: return null
        // только рамка и узкое кольцо вокруг (по нему QrPrep выбирает цвет полей) - не вся картинка до 2400 px (23 МБ)
        val ring = maxOf(2, maxOf(box[2] - box[0] + 1, box[3] - box[1] + 1) / 50) + 2
        val x0 = maxOf(0, box[0] - ring); val y0 = maxOf(0, box[1] - ring)
        val x1 = minOf(w - 1, box[2] + ring); val y1 = minOf(h - 1, box[3] + ring)
        val sw = x1 - x0 + 1; val sh = y1 - y0 + 1
        val px = IntArray(sw * sh)
        bmp.getPixels(px, 0, sw, x0, y0, sw, sh)
        return QrDecoder.decodeRegion(sw, sh, px, intArrayOf(box[0] - x0, box[1] - y0, box[2] - x0, box[3] - y0))
    }
}
