package com.vibetoon.data

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.vibetoon.domain.qr.QrPrep
import com.vibetoon.domain.qr.QrScan

/** 0.5.7: чтение QR с пикселей картинки (ZXing core, без Android - проверяется unit-тестами на JVM). */
object QrDecoder {
    /**
     * 0.5.7: QR по ARGB-пикселям. Варианты картинки - [QrPrep.candidates] (исходная, с белыми полями, вырезка по
     * рамке кода, уменьшенные, чёрно-белая); каждый читается обоими бинаризаторами, в инверсии (светлый QR на тёмном)
     * и - для вырезок - как «чистый» код (PURE_BARCODE: QR, сохранённый из приложения, читается и без поиска меток).
     */
    fun decodePixels(w: Int, h: Int, argb: IntArray): String? {
        for (g in QrPrep.candidates(w, h, argb)) decodeGray(g)?.let { return it }
        return null
    }

    /** 0.5.8: QR только внутри рамки [box] (пиксели [x0, y0, x1, y1], см. [QrPrep.regionBox]) - ручной выбор области. */
    fun decodeRegion(w: Int, h: Int, argb: IntArray, box: IntArray): String? {
        for (g in QrPrep.regionCandidates(w, h, argb, box)) decodeGray(g)?.let { return it }
        return null
    }

    /**
     * 0.8.5: все QR-коды на картинке ([QrScan.Spot] в долях картинки, в порядке чтения, повторы слиты). Нужен, чтобы
     * при двух и больше кодах не брать первый попавшийся, а открыть окно обрезки ([QrScan.route]).
     *
     * Проходы (каждый - по исходной яркости и, если картинка крупная, по уменьшенной до [QrPrep.SMALL_SIDE]):
     * - общий поиск нескольких кодов ZXing (метки всех кодов сразу, [com.google.zxing.multi.qrcode.QRCodeMultiReader]);
     * - поочерёдный поиск с разрезанием картинки вокруг найденного ([com.google.zxing.multi.GenericMultipleBarcodeReader]) -
     *   находит коды разного размера;
     * - поиск меток без чтения ([com.google.zxing.multi.qrcode.detector.MultiDetector]) - размытый или мелкий код тоже
     *   считается (его можно обрезать и прочитать отдельно), но только с правдоподобными метками ([QrScan.plausibleFinders]).
     * Светлый код на тёмном - тем же набором по инверсии исходной яркости. Буферы - только яркость (1 байт на пиксель)
     * и уменьшенная копия; ARGB вызывающего не копируется.
     */
    fun scan(w: Int, h: Int, argb: IntArray): List<QrScan.Spot> = scanGray(QrPrep.luminance(w, h, argb))

    fun scanGray(g: QrPrep.Gray): List<QrScan.Spot> {
        if (g.w < 21 || g.h < 21) return emptyList()
        val found = ArrayList<QrScan.Spot>()
        val variants = ArrayList<QrPrep.Gray>(2).apply {
            add(g)
            if (maxOf(g.w, g.h) > QrPrep.SMALL_SIDE * 5 / 4) add(QrPrep.scaled(g, QrPrep.SMALL_SIDE))
        }
        for ((vi, v) in variants.withIndex()) {
            val kx = g.w.toFloat() / v.w; val ky = g.h.toFloat() / v.h
            val src: LuminanceSource = PlanarYUVLuminanceSource(v.px, v.w, v.h, 0, 0, v.w, v.h, false)
            val sources = if (vi == 0) listOf(src, src.invert()) else listOf(src)
            for (s in sources) {
                val bmp = BinaryBitmap(HybridBinarizer(s))
                val detected = ArrayList<QrScan.Spot>()
                // метки без чтения: точная рамка по числу модулей
                runCatching {
                    for (d in com.google.zxing.multi.qrcode.detector.MultiDetector(bmp.blackMatrix).detectMulti(HINTS)) {
                        val pts = finderPoints(d.points, kx, ky) ?: continue
                        if (!QrScan.plausibleFinders(pts)) continue
                        val box = QrScan.boxFromFinders(pts, d.bits.width) ?: continue
                        detected += QrScan.Spot(QrScan.toFractions(box, g.w, g.h), null)
                    }
                }
                found += detected
                val results = ArrayList<com.google.zxing.Result>()
                try { results += com.google.zxing.multi.qrcode.QRCodeMultiReader().decodeMultiple(bmp, HINTS) } catch (_: Exception) { }
                try { results += com.google.zxing.multi.GenericMultipleBarcodeReader(QRCodeReader()).decodeMultiple(bmp, HINTS) } catch (_: Exception) { }
                for (r in results) {
                    val text = r.text ?: continue
                    val pts = finderPoints(r.resultPoints, kx, ky) ?: continue
                    // прочитанный код: рамка - найденная по меткам (точная), иначе по меткам результата с запасом
                    val own = detected.firstOrNull { d -> QrScan.hit(listOf(d), pts[2] / g.w, pts[3] / g.h, 0f) == 0 }
                    val box = own?.box ?: QrScan.boxFromFinders(pts, 0)?.let { QrScan.toFractions(it, g.w, g.h) } ?: continue
                    found += QrScan.Spot(box, text)
                }
            }
        }
        return QrScan.merge(found)
    }

    /** Центры трёх меток (нижний левый, верхний левый, верхний правый) в пикселях исходной картинки или null. */
    private fun finderPoints(p: Array<com.google.zxing.ResultPoint?>?, kx: Float, ky: Float): FloatArray? {
        if (p == null || p.size < 3 || p[0] == null || p[1] == null || p[2] == null) return null
        return floatArrayOf(p[0]!!.x * kx, p[0]!!.y * ky, p[1]!!.x * kx, p[1]!!.y * ky, p[2]!!.x * kx, p[2]!!.y * ky)
    }

    /** Один вариант картинки (яркость - как Y-плоскость, без копирования в ARGB). */
    fun decodeGray(g: QrPrep.Gray): String? {
        val src: LuminanceSource = PlanarYUVLuminanceSource(g.px, g.w, g.h, 0, 0, g.w, g.h, false)
        for (s in listOf(src, src.invert())) {
            for (bin in listOf(HybridBinarizer(s), GlobalHistogramBinarizer(s))) {
                try { return QRCodeReader().decode(BinaryBitmap(bin), HINTS).text } catch (_: Exception) { }
            }
        }
        if (g.label != "source") {
            try { return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(src)), PURE_HINTS).text } catch (_: Exception) { }
        }
        return null
    }

    private val HINTS = mapOf(
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.CHARACTER_SET to "UTF-8"
    )
    private val PURE_HINTS = HINTS + (DecodeHintType.PURE_BARCODE to true)

}
