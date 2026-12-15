package com.vibetoon.domain.ui

import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.paint.SpeedThickness
import com.vibetoon.domain.paint.StrokeMode
import kotlin.math.roundToInt

/**
 * 0.4.2: окно кистей режима рисования поверх холста (как «Кисти» в ibisPaint): список кистей с превью мазка и ползунки
 * размера, непрозрачности, жёсткости, сглаживания (стабилизатор) и «скорость → толщина», точная подстройка кнопками
 * «−»/«+» и «Сброс» к настройкам пресета. Здесь - чистая логика (раскладка, диапазоны, шаги), окно - CleanBrushPicker.
 */
object BrushPickerSpec {
    /** Поля окна от краёв экрана и минимальное касание. */
    const val EDGE_DP = 8f
    const val MIN_TOUCH_DP = 44f
    /** Строка кисти в списке: превью + название, не ниже касания. */
    const val ROW_DP = 52f
    const val PREVIEW_W_DP = 132f
    /** Ширина окна: одна колонка - не шире этого, две колонки (список слева, ползунки справа) - не шире [MAX_WIDE_DP]. */
    const val MAX_NARROW_DP = 480f
    const val MAX_WIDE_DP = 760f
    /** Две колонки, если окно в альбомной ориентации и колонкам хватает ширины. */
    const val SIDE_MIN_DP = 560f
    /** Строка ползунка: подпись + «−» + дорожка + «+» + число. */
    const val SLIDER_ROW_DP = 48f

    /**
     * [topInsetDp]/[sideInsetDp] (0.7.2) - область, в которой окно стоит по центру: сверху от [topInsetDp] до
     * h - [EDGE_DP], по бокам от [sideInsetDp] до w - [sideInsetDp]. Так окно не залезает под кнопки угла режима рисования.
     */
    data class Layout(val widthDp: Float, val maxHeightDp: Float, val sideBySide: Boolean, val listWidthDp: Float,
                      val topInsetDp: Float = EDGE_DP, val sideInsetDp: Float = EDGE_DP)

    /** Самая узкая колонка окна, ради которой его ещё можно сузить, чтобы обойти кнопки угла сбоку (dp). */
    const val MIN_SIDE_AVOID_DP = 300f

    fun layout(widthDp: Float, heightDp: Float): Layout = layout(widthDp, heightDp, 0f, 0f)

    /**
     * 0.7.2: окно «Кисти» не перекрывает кнопки правого верхнего угла (выход из полного экрана и круглая кнопка кисти,
     * зона [cornerWDp] × [cornerHDp]): на телефоне в портрете тогда «×» окна, кисть и стрелки лежали друг на друге.
     * Два способа - опустить окно ниже зоны угла или сузить его так, чтобы по центру оно кончалось левее зоны; берётся
     * тот, где окну достаётся больше места. Без зоны угла (0) - прежняя раскладка.
     */
    fun layout(widthDp: Float, heightDp: Float, cornerWDp: Float, cornerHDp: Float): Layout {
        val w = widthDp.coerceAtLeast(240f); val h = heightDp.coerceAtLeast(240f)
        val side = w > h && w - 2 * EDGE_DP >= SIDE_MIN_DP
        val cardW = minOf(w - 2 * EDGE_DP, if (side) MAX_WIDE_DP else MAX_NARROW_DP)
        val maxH = h - 2 * EDGE_DP
        fun make(cw: Float, mh: Float, top: Float, sideIn: Float, sbs: Boolean) =
            Layout(cw, mh, sbs, if (sbs) (cw * 0.46f).coerceAtLeast(PREVIEW_W_DP + 80f) else cw, top, sideIn)
        val cw0 = cornerWDp.coerceAtLeast(0f); val ch0 = cornerHDp.coerceAtLeast(0f)
        // окно и так кончается левее зоны угла (широкий экран) - зона не мешает
        if (cw0 <= 0f || ch0 <= 0f || (w + cardW) / 2f <= w - cw0) return make(cardW, maxH, EDGE_DP, EDGE_DP, side)
        val topIn = maxOf(EDGE_DP, ch0)
        val below = make(cardW, (h - topIn - EDGE_DP).coerceAtLeast(160f), topIn, EDGE_DP, side)
        val sideIn = maxOf(EDGE_DP, cw0)
        val narrowW = minOf(cardW, w - 2 * sideIn)
        val sideOk = narrowW >= (if (side) SIDE_MIN_DP else MIN_SIDE_AVOID_DP)
        if (!sideOk) return below
        val beside = make(narrowW, maxH, EDGE_DP, sideIn, side)
        return if (beside.widthDp * beside.maxHeightDp > below.widthDp * below.maxHeightDp) beside else below
    }

    /** Рамка окна наибольшей высоты (left, top, right, bottom; dp) - для проверки, что оно не задевает зону угла. */
    fun cardRect(widthDp: Float, heightDp: Float, l: Layout): FloatArray {
        val w = widthDp.coerceAtLeast(240f); val h = heightDp.coerceAtLeast(240f)
        val left = l.sideInsetDp + ((w - 2 * l.sideInsetDp) - l.widthDp) / 2f
        val areaH = h - l.topInsetDp - EDGE_DP
        val cardH = minOf(l.maxHeightDp, areaH)
        val top = l.topInsetDp + (areaH - cardH) / 2f
        return floatArrayOf(left, top, left + l.widthDp, top + cardH)
    }

    /** Ползунки окна (порядок сверху вниз). */
    enum class Param(val title: String) {
        SIZE("Размер"), OPACITY("Непрозрачность"), HARDNESS("Жёсткость"), SMOOTHING("Сглаживание"), SPEED("Скорость → толщина")
    }
    /** У ластика нет «скорость → толщина» в окне (он стирает ровно). */
    fun paramsFor(eraser: Boolean): List<Param> = if (eraser) Param.values().filter { it != Param.SPEED } else Param.values().toList()

    /** Диапазон значения в единицах окна: размер - px, проценты - 1..100 / 0..100, сглаживание 1..10, скорость - % толщины. */
    fun range(p: Param): ClosedFloatingPointRange<Float> = when (p) {
        Param.SIZE -> CleanDrawSliders.MIN_SIZE..CleanDrawSliders.MAX_SIZE
        Param.OPACITY -> 1f..100f
        Param.HARDNESS -> 0f..100f
        Param.SMOOTHING -> 1f..10f
        Param.SPEED -> SpeedThickness.MIN.toFloat()..SpeedThickness.SLIDER_MAX.toFloat()
    }

    /** Значение параметра кисти (сглаживание - общая настройка пера, передаётся отдельно). */
    fun value(p: Param, b: BrushParams, smoothing: Int): Float = when (p) {
        Param.SIZE -> b.size
        Param.OPACITY -> (b.opacity * 100f).roundToInt().toFloat()
        Param.HARDNESS -> (b.hardness * 100f).roundToInt().toFloat()
        Param.SMOOTHING -> smoothing.toFloat()
        Param.SPEED -> b.ext.speedSize.toFloat()
    }

    /** Новое значение в кисть (без сглаживания - его хранят настройки пера). Значения за краем диапазона прижимаются. */
    fun apply(p: Param, b: BrushParams, v: Float): BrushParams {
        if (!v.isFinite()) return b
        val r = range(p); val c = v.coerceIn(r.start, r.endInclusive)
        return when (p) {
            Param.SIZE -> b.copy(size = if (c < 10f) Math.round(c * 10f) / 10f else Math.round(c).toFloat())
            Param.OPACITY -> b.copy(opacity = (Math.round(c) / 100f).coerceIn(0.01f, 1f))
            Param.HARDNESS -> b.copy(hardness = (Math.round(c) / 100f).coerceIn(0f, 1f))
            Param.SMOOTHING -> b
            Param.SPEED -> b.copy(ext = b.ext.copy(speedSize = SpeedThickness.clamp(Math.round(c), b)))
        }
    }

    /** Точная подстройка «−»/«+»: шаг 1 (размер больше 10 px - 1 px, меньше - 0,1 px; скорость - 5 %). */
    fun step(p: Param, current: Float): Float = when (p) {
        Param.SIZE -> if (current < 10f) 0.1f else 1f
        Param.SPEED -> 5f
        else -> 1f
    }

    fun nudge(p: Param, current: Float, dir: Int): Float {
        val r = range(p)
        val s = step(p, if (dir < 0) current - 0.0001f else current)
        val n = current + dir.coerceIn(-1, 1) * s
        val rounded = if (s < 1f) Math.round(n * 10f) / 10f else Math.round(n).toFloat()
        return rounded.coerceIn(r.start, r.endInclusive)
    }

    /** Положение ползунка 0..1 и обратно: размер - логарифмически (как ползунок над панелью), остальное - линейно. */
    fun toSlider(p: Param, v: Float): Float = when (p) {
        Param.SIZE -> CleanDrawSliders.sizeToSlider(v)
        else -> { val r = range(p); ((v - r.start) / (r.endInclusive - r.start)).coerceIn(0f, 1f) }
    }
    fun fromSlider(p: Param, t: Float): Float = when (p) {
        Param.SIZE -> CleanDrawSliders.sliderToSize(t)
        else -> { val r = range(p); Math.round(r.start + t.coerceIn(0f, 1f) * (r.endInclusive - r.start)).toFloat() }
    }

    /** Подпись числа: размер в px, проценты, уровень сглаживания. */
    fun label(p: Param, v: Float): String = when (p) {
        Param.SIZE -> if (v < 10f) "${Math.round(v * 10f) / 10f}" else "${Math.round(v)}"
        Param.OPACITY, Param.HARDNESS, Param.SPEED -> "${Math.round(v)}%"
        Param.SMOOTHING -> "${Math.round(v)}"
    }

    /**
     * «Сброс»: настройки пресета, из которого сделана кисть, но цвет остаётся текущим (как при выборе кисти в списке).
     * Нет пресета (кисть удалена) - прежние настройки.
     */
    fun reset(current: BrushParams, preset: BrushParams?): BrushParams = preset?.copy(color = current.color) ?: current

    /** Отличается ли кисть от пресета по ползункам окна (кнопка «Сброс» активна). */
    fun modified(current: BrushParams, preset: BrushParams?): Boolean = preset != null &&
        (current.size != preset.size || current.opacity != preset.opacity || current.hardness != preset.hardness || current.ext.speedSize != preset.ext.speedSize)

    /** Быстрая кнопка на панели: ластик -> кисть, иначе (кисть или другой инструмент) -> ластик. */
    fun swapTarget(tool: String): String = if (tool == "ERASER") "BRUSH" else "ERASER"

    /** Окно кистей - для кисти и ластика; у других инструментов кнопка открывает их настройки, как раньше. */
    fun opensPicker(tool: String): Boolean = tool == "BRUSH" || tool == "ERASER"

    fun isEraser(b: BrushParams): Boolean = b.mode == StrokeMode.ERASE
}
