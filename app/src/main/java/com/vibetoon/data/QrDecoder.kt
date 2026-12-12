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
