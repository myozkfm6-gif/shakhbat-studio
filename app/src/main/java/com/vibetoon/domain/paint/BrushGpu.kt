package com.vibetoon.domain.paint

/**
 * 0.3.0: расширенные параметры кисти для GPU - массив [COUNT] float в порядке `brushext::Field` (render/BrushExtPolicy.h;
 * менять только вместе) и текстуры кончика/узора. Кисть без расширений даёт null: нативный код рисует как в 0.2.
 */
object BrushGpu {
    const val TIP_STRENGTH = 0
    const val SHAPE_SMOOTHING = 1
    const val TYPE = 2
    const val BLEND = 3
    const val PAT_MODE = 4
    const val PAT_STRENGTH = 5
    const val PAT_LOWER = 6
    const val PAT_SCALE = 7
    const val PAT_ANGLE = 8
    const val PAT_OFF_X = 9
    const val PAT_OFF_Y = 10
    const val PAT_SMOOTHING = 11
    const val HSV = 12
    const val COUNT = 16

    /** Что уходит в нативный код перед paintBegin/brushPreview. */
    class Gpu(val ext: FloatArray, val tip: BrushTexture?, val pattern: BrushTexture?) {
        val tipKey: Long get() = tip?.let { key(it.id) } ?: 0L
        val patternKey: Long get() = pattern?.let { key(it.id) } ?: 0L
    }

    /** Ключ кэша текстур в GPU: 64 бита хэша из id («t» + 16 hex); плохой id - 0 (нет текстуры). */
    fun key(id: String): Long =
        if (!TextureId.valid(id)) 0L else java.lang.Long.parseUnsignedLong(id.substring(1), 16).let { if (it == 0L) 1L else it }

    /**
     * Упаковка. [textures] - доступные текстуры: кончик/узор, которых нет (удалены, не загрузились), выключаются -
     * кисть рисует круглым штампом без узора, а не падает. Ластик игнорирует разброс цвета и режим смешивания.
     */
    fun pack(p: BrushParams, textures: Map<String, BrushTexture>): Gpu? {
        val e = p.ext
        val tip = e.tipId?.let { textures[it] }
        val pattern = e.patternId?.let { textures[it] }
        val erase = p.mode == StrokeMode.ERASE
        val hsv = !erase && (e.jitterHue > 0f || e.jitterSaturation > 0f || e.jitterBrightness > 0f)
        val blend = if (erase) BrushBlend.NORMAL else e.blend
        val type = if (e.type == BrushType.DUAL && pattern == null) BrushType.MONO else e.type
        if (tip == null && pattern == null && !hsv && blend == BrushBlend.NORMAL && type == BrushType.MONO) return null
        val v = FloatArray(COUNT)
        v[TIP_STRENGTH] = if (tip != null) e.tipStrength.coerceIn(0f, 1f) else 0f
        v[SHAPE_SMOOTHING] = e.shapeSmoothing
        v[TYPE] = type.gl.toFloat()
        v[BLEND] = blend.gl.toFloat()
        v[PAT_MODE] = if (pattern != null) (if (type == BrushType.DUAL) PatternMode.DAB.gl else e.patternMode.gl).toFloat() else 0f
        v[PAT_STRENGTH] = e.patternStrength
        v[PAT_LOWER] = e.patternLower
        v[PAT_SCALE] = e.patternScale
        v[PAT_ANGLE] = Math.toRadians(e.patternAngleDeg.toDouble()).toFloat()
        v[PAT_OFF_X] = e.patternOffsetX
        v[PAT_OFF_Y] = e.patternOffsetY
        v[PAT_SMOOTHING] = e.patternSmoothing
        v[HSV] = if (hsv) 1f else 0f
        return Gpu(v, tip, pattern)
    }
}
