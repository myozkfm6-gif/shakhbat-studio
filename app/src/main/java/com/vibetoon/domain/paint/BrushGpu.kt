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
    /** 0.8.17: «Обводка» - доля радиуса под кайму и насколько она темнее (brushext::kOutlineRing/kOutlineDark). */
    const val OUTLINE_RING = 13
    const val OUTLINE_DARK = 14
    /** 0.8.18: полуширина полосы ближайших штампов (доля радиуса) у зерна «вдоль штриха» (GrainGl.slab; 0 - нет). */
    const val GRAIN_SLAB = 15
    /** 0.8.19: 1 - штампы несут путь штриха и нажим (поля HUE/SAT, [GrainGl.usesAux]). */
    const val AUX = 16
    /** 0.8.19: «Нажим → зерно» (0..1) и «Объём текстуры» (0..1) - [BrushExtras.pressureGrain]/[BrushExtras.grainShade]. */
    const val PRESSURE_GRAIN = 17
    const val GRAIN_SHADE = 18
    /** 0.8.19: базовый интервал кисти - шейдер штриховки «║» знает шаг до следующего штампа (каждый штрих рисует один штамп). */
    const val HATCH_SPACING = 19
    /** 0.8.20: радиус кисти без нажима (px) - у «═» число линий постоянно, при слабом нажиме линии сходятся. */
    const val BRUSH_RADIUS = 20
    const val COUNT = 21
    const val DEFAULT_OUTLINE_RING = 0.32f
    const val DEFAULT_OUTLINE_DARK = 0.5f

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
        // 0.8.18: встроенные кончики (хайлайтер, гуашь, уголь) - по id, если своей текстуры с таким id нет
        val tip = e.tipId?.let { textures[it] ?: BuiltinBrushTextures.byId(it) }
        val pattern = e.patternId?.let { textures[it] ?: BuiltinBrushTextures.byId(it) }
        val erase = p.mode == StrokeMode.ERASE
        // 0.8.20: у «Обводки» цвет - заливка и кайма, разброс цвета не действует; поля штампа заняты путём штриха
        val hsv = !erase && e.type != BrushType.OUTLINE && (e.jitterHue > 0f || e.jitterSaturation > 0f || e.jitterBrightness > 0f)
        val blend = if (erase) BrushBlend.NORMAL else e.blend
        val type = if ((e.type == BrushType.DUAL && pattern == null) || (e.type == BrushType.OUTLINE && erase)) BrushType.MONO else e.type
        val slab = GrainGl.slab(p)
        // 0.8.19: путь и нажим в штампах, нажим -> зерно и объём текстуры (только у кисти с зерном)
        val aux = GrainGl.usesAux(p)
        val grainOn = p.grain != GrainKind.NONE && p.grainMode != GrainMode.NONE
        val pressureGrain = if (grainOn && aux && !erase) e.pressureGrain else 0f
        val shade = if (grainOn && !erase) e.grainShade else 0f
        if (tip == null && pattern == null && !hsv && blend == BrushBlend.NORMAL && type == BrushType.MONO && slab == 0f &&
            !aux && pressureGrain == 0f && shade == 0f) return null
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
        v[OUTLINE_RING] = DEFAULT_OUTLINE_RING
        v[OUTLINE_DARK] = DEFAULT_OUTLINE_DARK
        v[GRAIN_SLAB] = slab
        v[AUX] = if (aux) 1f else 0f
        v[PRESSURE_GRAIN] = pressureGrain
        v[GRAIN_SHADE] = shade
        v[HATCH_SPACING] = p.spacing
        v[BRUSH_RADIUS] = (p.size / 2f).coerceIn(0f, BrushMath.MAX_SIZE / 2f)
        return Gpu(v, tip, pattern)
    }
}
