package com.vibetoon.domain.ui

/**
 * 0.4.0: раскладка «рисования поверх чистого холста» (полный экран + круглая кнопка кисти). Как в ibisPaint:
 *  - сверху компактные круглые кнопки (отмена/повтор, выделение, стабилизатор, фигуры, линейка/симметрия);
 *  - снизу панель: меню инструментов, настройки кисти, круг цвета по центру, стрелка «упростить», слои, выход;
 *  - над панелью - ползунки размера и непрозрачности (в упрощённой панели их нет);
 *  - 0.4.1: в низком ландшафте телефона ползунки встают В ОДНУ СТРОКУ с панелью (размер - слева от неё, непрозрачность -
 *    справа, [Spec.slidersInline]): раньше строка ползунков над панелью закрывала заметную часть невысокого холста.
 * Правый верхний угол занят кнопками «выход из полного экрана» и «кисть» - верхние кнопки туда не заходят.
 * В низком ландшафте верхние кнопки встают колонкой у правого края (как ibisPaint в ландшафте), освобождая высоту.
 * Всё в dp; без Android - раскладка проверяется тестами на размерах телефонов и планшетов.
 */
object CleanDrawLayout {
    /** Минимальный размер касания (Material: 48 dp, компактно - не меньше 44 dp). */
    const val MIN_TOUCH_DP = 44f
    /** Круглые кнопки угла (выход из полного экрана и кисть) - как прежняя кнопка выхода. */
    const val CORNER_BUTTON_DP = 40f
    const val EDGE_DP = 6f
    const val GAP_DP = 8f
    /** Ширина угла с двумя круглыми кнопками: отступ + кнопка + промежуток + кнопка + отступ. */
    const val CORNER_W_DP = EDGE_DP + CORNER_BUTTON_DP + GAP_DP + CORNER_BUTTON_DP + EDGE_DP
    const val CORNER_H_DP = EDGE_DP + CORNER_BUTTON_DP + EDGE_DP
    /** Высота строки ползунков над панелью. */
    const val SLIDERS_H_DP = 44f
    /** Ширина ползунков не больше этой - на планшете они не растягиваются на весь экран. */
    const val SLIDERS_MAX_W_DP = 560f
    /** 0.4.1: ползунок в строке с панелью - не уже этого (значок + дорожка не меньше 72 dp + число) и не шире [INLINE_MAX_DP]. */
    const val INLINE_MIN_DP = 132f
    const val INLINE_MAX_DP = 300f

    enum class Top { UNDO, REDO, SELECTION, STABILIZER, SHAPE, RULER }
    /** 0.4.2: [SWAP] - быстрая смена «Кисть ↔ Ластик» одним касанием (между кистью и цветом). */
    enum class Slot { TOOLS, BRUSH, SWAP, COLOR, COLLAPSE, LAYERS, EXIT }

    /** Порядок слотов нижней панели слева направо: цвет в центре, настройки кисти слева от него, меню ещё левее. */
    val FULL_BAR = listOf(Slot.TOOLS, Slot.BRUSH, Slot.SWAP, Slot.COLOR, Slot.COLLAPSE, Slot.LAYERS, Slot.EXIT)
    /** Упрощённая панель: кисть, «кисть ↔ ластик», цвет, стрелка «развернуть», выход. */
    val SIMPLE_BAR = listOf(Slot.BRUSH, Slot.SWAP, Slot.COLOR, Slot.COLLAPSE, Slot.EXIT)
    /** 0.4.2: плотная панель (узкий телефон / ползунки в строке): промежуток и поля меньше, касания не меньше 44 dp. */
    const val BAR_GAP_DP = 4f
    const val BAR_PAD_DP = 8f
    const val BAR_GAP_TIGHT_DP = 2f
    const val BAR_PAD_TIGHT_DP = 4f

    data class Spec(
        val widthDp: Float,
        val heightDp: Float,
        val simplified: Boolean,
        /** Верхние кнопки колонкой у правого края (низкий ландшафт), иначе строкой от левого края. */
        val topVertical: Boolean,
        val topButtonDp: Float,
        /** Кнопки, что помещаются; остальные - в меню «⋯» (последняя видимая кнопка). */
        val topShown: List<Top>,
        val topOverflow: List<Top>,
        val bar: List<Slot>,
        val slotDp: Float,
        val colorDp: Float,
        val barHeightDp: Float,
        /** Ширина самой панели (по центру экрана). */
        val barWidthDp: Float,
        val showSliders: Boolean,
        val slidersWidthDp: Float,
        /** 0.4.1: ползунки в одной строке с панелью (размер слева, непрозрачность справа), ширина каждого - [inlineSliderDp]. */
        val slidersInline: Boolean,
        val inlineSliderDp: Float,
        /** Всплывающие панели (слои, инструменты, настройки кисти) - не шире и не выше этого. */
        val panelWidthDp: Float,
        val panelMaxHeightDp: Float,
        val toolColumns: Int,
        /** 0.4.2: поля панели по бокам (dp); промежутки между слотами раскладка делит сама (SpaceBetween). */
        val barPadDp: Float = BAR_PAD_DP
    ) {
        /** Всё, что внизу (панель + ползунки + отступы). */
        val bottomReserveDp: Float get() = EDGE_DP + barHeightDp + (if (showSliders && !slidersInline) SLIDERS_H_DP + GAP_DP else 0f) + EDGE_DP
        /** Сколько всего занимают верхние кнопки по своей оси. */
        val topRunDp: Float get() {
            val n = topShown.size + (if (topOverflow.isNotEmpty()) 1 else 0)
            return if (n == 0) 0f else n * topButtonDp + (n - 1) * GAP_DP
        }
    }

    fun of(widthDp: Float, heightDp: Float, simplified: Boolean): Spec {
        val w = widthDp.coerceAtLeast(240f)
        val h = heightDp.coerceAtLeast(240f)
        val shortSide = minOf(w, h)
        val tablet = shortSide >= 600f
        val slot = if (tablet) 52f else 48f
        val color = if (tablet) 64f else 56f
        var bar = if (simplified) SIMPLE_BAR else FULL_BAR
        val showSliders = !simplified
        val landscape = w > h
        val topVertical = landscape && h < 520f
        // панель: слоты + круг цвета + промежутки; на узком экране слоты сжимаются до минимального касания
        var pad = BAR_PAD_DP
        var gap = BAR_GAP_DP
        fun barWidth(s: Float) = (bar.size - 1) * s + color + (bar.size - 1) * gap + 2 * pad
        val limit = w - 2 * EDGE_DP
        // 0.4.2: в низком ландшафте панель ужимается и ради ползунков в одной строке (если без этого они не влезают)
        fun inlineOk(s: Float) = !(showSliders && topVertical) || (w - barWidth(s)) / 2f - EDGE_DP - GAP_DP >= INLINE_MIN_DP
        var slotDp = slot
        while ((barWidth(slotDp) > limit || !inlineOk(slotDp)) && slotDp > MIN_TOUCH_DP) slotDp -= 1f
        if (barWidth(slotDp) > limit || !inlineOk(slotDp)) { gap = BAR_GAP_TIGHT_DP; pad = BAR_PAD_TIGHT_DP }
        // совсем узкий экран (около 320 dp): быстрая смена уходит из панели (кисть и ластик есть в окне кистей)
        if (barWidth(slotDp) > limit && Slot.SWAP in bar) bar = bar - Slot.SWAP
        val barH = color + 8f
        // 0.4.1: низкий ландшафт - ползунки по бокам панели в той же строке, если с каждой стороны хватает места
        val barW = barWidth(slotDp).coerceAtMost(w - 2 * EDGE_DP)
        val side = ((w - barW) / 2f - EDGE_DP - GAP_DP).coerceAtMost(INLINE_MAX_DP)
        val inline = showSliders && topVertical && side >= INLINE_MIN_DP
        // низкий ландшафт: строке верхних кнопок не хватает высоты рядом с панелью - колонка у правого края
        val reserveBottom = EDGE_DP + barH + (if (showSliders && !inline) SLIDERS_H_DP + GAP_DP else 0f) + EDGE_DP
        val topBtn = if (tablet) 48f else MIN_TOUCH_DP
        val all = Top.values().toList()
        val room = if (topVertical) h - CORNER_H_DP - reserveBottom - GAP_DP
            else w - CORNER_W_DP - EDGE_DP
        val fit = fitCount(room, topBtn)
        val shown: List<Top>
        val overflow: List<Top>
        if (fit >= all.size) { shown = all; overflow = emptyList() }
        else {
            // последняя позиция - «⋯» с остальными кнопками (первыми видны отмена и повтор)
            val k = (fit - 1).coerceAtLeast(0).coerceAtMost(all.size)
            shown = all.take(k); overflow = all.drop(k)
        }
        val endInset = if (topVertical) EDGE_DP + topBtn + GAP_DP else EDGE_DP
        val panelW = minOf(w - EDGE_DP - endInset, if (tablet) 380f else 340f)
        val topBlock = if (topVertical) CORNER_H_DP else CORNER_H_DP + topBtn + GAP_DP
        val panelH = (h - reserveBottom - topBlock).coerceAtLeast(160f).coerceAtMost(h - reserveBottom)
        val cols = when {
            panelW >= 360f -> 5
            panelW >= 280f -> 4
            else -> 3
        }
        return Spec(
            widthDp = w, heightDp = h, simplified = simplified, topVertical = topVertical, topButtonDp = topBtn,
            topShown = shown, topOverflow = overflow, bar = bar, slotDp = slotDp, colorDp = color, barHeightDp = barH,
            barWidthDp = barW, showSliders = showSliders,
            slidersWidthDp = minOf(w - 2 * EDGE_DP, SLIDERS_MAX_W_DP),
            slidersInline = inline, inlineSliderDp = if (inline) side else 0f,
            panelWidthDp = panelW, panelMaxHeightDp = panelH,
            toolColumns = cols, barPadDp = pad
        )
    }

    /** Сколько круглых кнопок [btn] с промежутками помещается в [room] dp. */
    fun fitCount(room: Float, btn: Float): Int = if (room < btn) 0 else (1 + ((room - btn) / (btn + GAP_DP)).toInt())

    /** Прямоугольник в dp (для проверки, что ничего не наезжает и не обрезается). */
    data class Box(val l: Float, val t: Float, val r: Float, val b: Float) {
        fun overlaps(o: Box) = l < o.r && o.l < r && t < o.b && o.t < b
        fun inside(w: Float, h: Float) = l >= 0f && t >= 0f && r <= w && b <= h
    }

    /** Где окажутся элементы (то же, что делает Compose-раскладка оверлея). */
    fun boxes(s: Spec): Map<String, Box> {
        val out = LinkedHashMap<String, Box>()
        val w = s.widthDp; val h = s.heightDp
        // угол: [кисть][выход]
        val exitL = w - EDGE_DP - CORNER_BUTTON_DP
        out["corner:exit"] = Box(exitL, EDGE_DP, exitL + CORNER_BUTTON_DP, EDGE_DP + CORNER_BUTTON_DP)
        val brushL = exitL - GAP_DP - CORNER_BUTTON_DP
        out["corner:brush"] = Box(brushL, EDGE_DP, brushL + CORNER_BUTTON_DP, EDGE_DP + CORNER_BUTTON_DP)
        val n = s.topShown.size + (if (s.topOverflow.isNotEmpty()) 1 else 0)
        for (i in 0 until n) {
            val name = if (i < s.topShown.size) "top:" + s.topShown[i].name else "top:MORE"
            out[name] = if (s.topVertical) {
                val t = CORNER_H_DP + GAP_DP + i * (s.topButtonDp + GAP_DP)
                Box(w - EDGE_DP - s.topButtonDp, t, w - EDGE_DP, t + s.topButtonDp)
            } else {
                val l = EDGE_DP + i * (s.topButtonDp + GAP_DP)
                Box(l, EDGE_DP, l + s.topButtonDp, EDGE_DP + s.topButtonDp)
            }
        }
        val barT = h - EDGE_DP - s.barHeightDp
        val barL = (w - s.barWidthDp) / 2f
        out["bar"] = Box(barL, barT, barL + s.barWidthDp, barT + s.barHeightDp)
        if (s.showSliders && s.slidersInline) {
            // 0.4.1: в строке с панелью, по центру её высоты
            val st = barT + (s.barHeightDp - SLIDERS_H_DP) / 2f
            out["sliders:size"] = Box(barL - GAP_DP - s.inlineSliderDp, st, barL - GAP_DP, st + SLIDERS_H_DP)
            out["sliders:opacity"] = Box(barL + s.barWidthDp + GAP_DP, st, barL + s.barWidthDp + GAP_DP + s.inlineSliderDp, st + SLIDERS_H_DP)
        } else if (s.showSliders) {
            val sl = (w - s.slidersWidthDp) / 2f
            val st = barT - GAP_DP - SLIDERS_H_DP
            // в колонке у правого края ползунки укорочены, чтобы не заходить под кнопки
            val sr = if (s.topVertical) minOf(sl + s.slidersWidthDp, w - EDGE_DP - s.topButtonDp - GAP_DP) else sl + s.slidersWidthDp
            out["sliders"] = Box(sl, st, sr, st + SLIDERS_H_DP)
        }
        return out
    }

    /** Ширина ползунков с учётом колонки кнопок справа (то же, что [boxes]). */
    fun slidersWidth(s: Spec): Float {
        if (s.slidersInline) return s.inlineSliderDp
        val b = boxes(s)["sliders"] ?: return 0f
        return b.r - b.l
    }

    /**
     * Инструмент при входе в рисование: если сейчас не рисующий инструмент (трансформ, warp и т. п.) - кисть;
     * при выходе возвращается прежний ([restore]).
     */
    val DRAWING_TOOLS = setOf("BRUSH", "ERASER", "SMUDGE", "FILL", "LASSO_FILL", "PIPETTE", "SELECTION", "PATH")
    fun toolOnEnter(current: String): String = if (current in DRAWING_TOOLS) current else "BRUSH"
    fun restore(before: String?, current: String): String = before ?: current

    /** Включённый режим рисования без полного экрана не бывает: выход из полного экрана выключает и рисование. */
    fun drawOn(full: Boolean, requested: Boolean): Boolean = full && requested

    /** Высота всплывающей нижней панели: от верхнего угла до ползунков/панели (не заходит под них и под угол). */
    fun bottomPanelMaxHeight(s: Spec): Float =
        (s.heightDp - s.bottomReserveDp - GAP_DP - CORNER_H_DP - GAP_DP).coerceAtLeast(120f)

    /** Высота списка слоёв во всплывающей панели (с запасом на рамку карточки). */
    fun layersHeight(s: Spec): Float = (bottomPanelMaxHeight(s) - 12f).coerceIn(108f, 520f)

    /** Ширина панели настроек инструмента (строка с прокруткой) - почти вся ширина, но не больше 720 dp. */
    fun wideCardWidth(s: Spec): Float = (s.widthDp - EDGE_DP - bottomPanelEndInset(s)).coerceAtMost(720f)

    /** Отступ нижних всплывающих панелей от правого края: в низком ландшафте - левее колонки верхних кнопок. */
    fun bottomPanelEndInset(s: Spec): Float = if (s.topVertical) EDGE_DP + s.topButtonDp + GAP_DP else EDGE_DP
}
