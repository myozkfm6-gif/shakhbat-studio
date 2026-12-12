package com.vibetoon.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.vibetoon.domain.ui.VectorGlyphs

/** 0.3.3: свои векторные значки (не эмодзи): геометрия - [VectorGlyphs]. */
object VtIcons {
    /** «Калька» (Onion Skin): три листа стопкой - не путается с «Слоями». */
    val OnionSkin: ImageVector by lazy {
        ImageVector.Builder("OnionSkin", 24.dp, 24.dp, VectorGlyphs.VIEWPORT, VectorGlyphs.VIEWPORT).apply {
            for (line in VectorGlyphs.onionSkin) {
                path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.7f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                    moveTo(line[0], line[1])
                    var i = 2
                    while (i + 1 < line.size) { lineTo(line[i], line[i + 1]); i += 2 }
                }
            }
        }.build()
    }

    private fun lines(name: String, glyph: List<FloatArray>): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, VectorGlyphs.VIEWPORT, VectorGlyphs.VIEWPORT).apply {
            for (line in glyph) {
                path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.7f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                    moveTo(line[0], line[1])
                    var i = 2
                    while (i + 1 < line.size) { lineTo(line[i], line[i + 1]); i += 2 }
                }
            }
        }.build()

    /** 0.4.0: «Стабилизатор» - дрожащий штрих становится плавным. */
    val Stabilizer: ImageVector by lazy { lines("Stabilizer", VectorGlyphs.stabilizer) }
    /** 0.4.0: «Линейка и симметрия». */
    val RulerSymmetry: ImageVector by lazy { lines("RulerSymmetry", VectorGlyphs.rulerSymmetry) }
    /** 0.4.0: «Меню инструментов» рисования поверх холста. */
    val ToolsMenu: ImageVector by lazy { lines("ToolsMenu", VectorGlyphs.toolsMenu) }
}
