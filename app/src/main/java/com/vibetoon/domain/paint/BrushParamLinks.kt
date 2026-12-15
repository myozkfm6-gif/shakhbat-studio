package com.vibetoon.domain.paint

/**
 * 0.3.2: связи параметров конструктора кистей. На тесте с устройства «половина настроек не работала»: многие
 * ползунки действуют только вместе с другими (толщина в начале - при ненулевой «Длина начала», сила кончика - при
 * выбранной картинке, угол - у несимметричного штампа, нажим - только у пера). Здесь:
 *  - [link] - правка, которая сама по себе ничего бы не изменила, включает нужный парный параметр
 *    (толщина/непрозрачность в начале < 100 % при длине 0 - длина [AUTO_TAPER_PX]; длина > 0 при толщине и
 *    непрозрачности 100 % - толщина [AUTO_TAPER_THICKNESS]; мин. толщина не больше макс. и наоборот);
 *  - [inactive] - почему параметр сейчас не влияет на штрих (подсказка под ползунком; null - влияет).
 * Чистые функции - Release032BrushTest.
 */
object BrushParamLinks {
    const val AUTO_TAPER_PX = 80f
    const val AUTO_TAPER_THICKNESS = 0.2f

    const val NEED_TIP = "Нужна картинка кончика: «Выбрать картинку…» выше"
    const val NEED_PATTERN = "Нужна картинка узора: «Выбрать картинку…» выше"
    const val NEED_ASYMMETRY = "Угол виден у кончика-картинки, квадрата или сплющенного штампа (Соотношение сторон меньше 100%)"
    const val NEED_VERTICAL = "Действует вместе с «Положение поперёк»"
    const val NEED_PEN = "Нажим есть только у пера: пальцем не действует"
    const val NEED_WATER_PATTERN = "Двойная кисть без узора рисует как моно: выберите картинку на вкладке «Текстура узора»"
    /** 0.8.19: «Нажим → зерно» и «Объём текстуры» действуют только у кисти с зерном. */
    const val NEED_GRAIN = "Действует у кисти с зерном: карандаш, уголь, пастель, сухой маркер, гуашь"

    /** Параметры конструктора, у которых бывает «не действует». */
    enum class Key {
        TIP_STRENGTH, SHAPE_SMOOTHING, ANGLE, PATTERN, JITTER_VERTICAL_LIMIT, PRESSURE, START_TAPER, END_TAPER, DUAL,
        /** 0.8.19: параметры зерна (нажим → зерно, объём текстуры). */
        GRAIN
    }

    /**
     * Правка [new] после [old]: дополняет парный параметр, если иначе правка не изменила бы штрих. Значения, которые
     * пользователь уже настроил (длина > 0, толщина < 100 %), не трогаются.
     */
    fun link(old: BrushParams, new: BrushParams): BrushParams {
        val a = old.ext
        var e = new.ext
        // начало штриха
        val startShapeChanged = e.startThickness != a.startThickness || e.startOpacity != a.startOpacity
        if (startShapeChanged && e.startLengthPx <= 0f && (e.startThickness < 1f || e.startOpacity < 1f)) e = e.copy(startLengthPx = AUTO_TAPER_PX)
        if (e.startLengthPx > 0f && a.startLengthPx <= 0f && e.startThickness >= 1f && e.startOpacity >= 1f) e = e.copy(startThickness = AUTO_TAPER_THICKNESS)
        // конец штриха
        val endShapeChanged = e.endThickness != a.endThickness || e.endOpacity != a.endOpacity
        if (endShapeChanged && e.endLengthPx <= 0f && (e.endThickness < 1f || e.endOpacity < 1f)) e = e.copy(endLengthPx = AUTO_TAPER_PX)
        if (e.endLengthPx > 0f && a.endLengthPx <= 0f && e.endThickness >= 1f && e.endOpacity >= 1f) e = e.copy(endThickness = AUTO_TAPER_THICKNESS)
        // пределы толщины: двигаемый ползунок ведёт второй
        if (e.minSizePx > e.maxSizePx) {
            e = if (e.minSizePx != a.minSizePx) e.copy(maxSizePx = e.minSizePx) else e.copy(minSizePx = e.maxSizePx)
        }
        return if (e === new.ext) new else new.copy(ext = e)
    }

    /**
     * Почему параметр [key] сейчас не меняет штрих кисти [p]: [textures] - id доступных картинок, [pen] - последний
     * пробный мазок был пером (у пальца нет нажима). null - параметр действует.
     */
    fun inactive(key: Key, p: BrushParams, textures: Set<String>, pen: Boolean): String? {
        val e = p.ext
        val tip = e.tipId != null && (e.tipId in textures || BuiltinBrushTextures.isBuiltin(e.tipId))
        val pattern = e.patternId != null && (e.patternId in textures || BuiltinBrushTextures.isBuiltin(e.patternId))
        return when (key) {
            Key.TIP_STRENGTH, Key.SHAPE_SMOOTHING -> if (tip) null else NEED_TIP
            Key.ANGLE -> if (tip || p.shape == BrushShape.SQUARE || p.roundness < 0.999f || (pattern && e.type == BrushType.DUAL)) null else NEED_ASYMMETRY
            Key.PATTERN -> if (pattern) null else NEED_PATTERN
            Key.JITTER_VERTICAL_LIMIT -> if (e.jitterVertical > 0f) null else NEED_VERTICAL
            Key.PRESSURE -> if (pen) null else NEED_PEN
            // 0.3.3: сужение работает и у пера (умножается на нажим) - подсказка «только с принудительным» больше не нужна
            Key.START_TAPER, Key.END_TAPER -> null
            Key.DUAL -> if (e.type == BrushType.DUAL && !pattern) NEED_WATER_PATTERN else null
            Key.GRAIN -> if (p.grain != GrainKind.NONE && p.grainMode != GrainMode.NONE) null else NEED_GRAIN
        }
    }
}
