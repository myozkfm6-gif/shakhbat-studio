package com.vibetoon.domain.ui

import kotlin.math.max

/**
 * 0.8.22: плавающее окно выбора цвета. Круг цвета открепляется от верхней панели в окно поверх холста: его можно
 * двигать за шапку, закрывать и задвигать к краю экрана (остаётся узкий язычок - касание выдвигает окно обратно).
 * Пока окно откреплено, кружка цвета на верхней панели нет (цвет - в окне). Здесь чистая геометрия в dp: окно всегда
 * внутри области редактора, задвинутое - только язычок у своего края.
 */
object ColorWindow {
    /** Ширина окна и высота шапки (dp). */
    const val W = 300f
    const val BAR = 30f
    /** Примерная высота окна для удержания внутри области (содержимое прокручивается, если не помещается). */
    const val H = 330f
    /** Язычок задвинутого окна: ширина и высота (dp). */
    const val TAB_W = 22f
    const val TAB_H = 72f
    /** Отпущенное ближе этого к левому/правому краю окно задвигается к краю (dp). */
    const val EDGE_SNAP = 12f
    const val MARGIN = 8f
    /** 0.8.23: самое узкое окно (dp) - на узком экране (телефон в портрете, разделённый экран) окно сужается до него. */
    const val MIN_W = 220f

    const val PREF_DETACHED = "win_detached"
    const val PREF_FRAME = "win_frame"

    enum class Side { LEFT, RIGHT }

    /** Рамка окна: левый верхний угол (dp), задвинуто ли к краю и к какому. */
    data class Frame(val x: Float, val y: Float, val hidden: Boolean = false, val side: Side = Side.RIGHT)

    private fun safe(v: Float, def: Float) = if (v.isFinite()) v else def
    private fun area(v: Float) = if (v.isFinite()) max(0f, v) else 0f

    /**
     * 0.8.23: ширина окна в области [areaW]: [W], а на узком экране - не шире области с полями (но не уже [MIN_W]).
     * Раньше окно всегда было 300 dp и на узком экране уходило за правый край.
     */
    fun width(areaW: Float): Float = minOf(W, max(MIN_W, area(areaW) - 2 * MARGIN))

    /** Начальное место: у правого края (у левши - у левого), под верхней панелью. */
    fun initial(areaW: Float, areaH: Float, leftHanded: Boolean = false): Frame {
        val aw = area(areaW)
        val side = if (leftHanded) Side.LEFT else Side.RIGHT
        return clamp(Frame(if (leftHanded) MARGIN else aw - width(aw) - MARGIN, 72f, false, side), aw, area(areaH))
    }

    /** Окно целиком внутри области (если область меньше - прижато к левому верхнему углу); NaN - угол области. */
    fun clamp(f: Frame, areaW: Float, areaH: Float): Frame {
        val aw = area(areaW)
        val ah = area(areaH)
        val x = safe(f.x, 0f).coerceIn(0f, max(0f, aw - width(aw)))
        val y = safe(f.y, 0f).coerceIn(0f, max(0f, ah - if (f.hidden) TAB_H else BAR))
        return f.copy(x = x, y = y)
    }

    /** Перетаскивание за шапку: сдвиг в dp, окно не уходит за край. */
    fun moveBy(f: Frame, dx: Float, dy: Float, areaW: Float, areaH: Float): Frame =
        clamp(f.copy(x = safe(f.x, 0f) + safe(dx, 0f), y = safe(f.y, 0f) + safe(dy, 0f), hidden = false), areaW, areaH)

    /**
     * Отпустили шапку: прижатое к левому или правому краю окно задвигается к этому краю. 0.8.23: если окну некуда
     * двигаться по ширине (узкий экран - окно почти во всю ширину), оно не задвигается само при каждом отпускании -
     * только кнопкой «Задвинуть к краю».
     */
    fun release(f: Frame, areaW: Float, areaH: Float): Frame {
        val c = clamp(f, areaW, areaH)
        val aw = area(areaW)
        if (aw - width(aw) < 4 * EDGE_SNAP) return c
        return when {
            c.x <= EDGE_SNAP -> c.copy(hidden = true, side = Side.LEFT)
            c.x + width(aw) >= aw - EDGE_SNAP -> c.copy(hidden = true, side = Side.RIGHT)
            else -> c
        }
    }

    /** Кнопка «Задвинуть к краю»: к ближайшему краю. */
    fun hide(f: Frame, areaW: Float, areaH: Float): Frame {
        val c = clamp(f, areaW, areaH)
        val side = if (c.x + width(areaW) / 2f < area(areaW) / 2f) Side.LEFT else Side.RIGHT
        return c.copy(hidden = true, side = side)
    }

    /** Касание язычка: окно выдвигается у своего края, на той же высоте. */
    fun show(f: Frame, areaW: Float, areaH: Float): Frame {
        val aw = area(areaW)
        val x = if (f.side == Side.LEFT) MARGIN else aw - width(aw) - MARGIN
        return clamp(f.copy(x = x, hidden = false), aw, areaH)
    }

    /** Левый край язычка задвинутого окна (dp). */
    fun tabX(f: Frame, areaW: Float): Float = if (f.side == Side.LEFT) 0f else max(0f, area(areaW) - TAB_W)

    fun encode(f: Frame): String = "v1;%.1f;%.1f;%d;%s".format(java.util.Locale.ROOT, safe(f.x, 0f), safe(f.y, 0f), if (f.hidden) 1 else 0, f.side.name)

    fun decode(text: String?): Frame? {
        val p = text?.split(';') ?: return null
        if (p.size != 5 || p[0] != "v1") return null
        val x = p[1].toFloatOrNull()?.takeIf { it.isFinite() } ?: return null
        val y = p[2].toFloatOrNull()?.takeIf { it.isFinite() } ?: return null
        val side = runCatching { Side.valueOf(p[4]) }.getOrNull() ?: return null
        return Frame(x, y, p[3] == "1", side)
    }

    /** Кружок цвета на верхней панели виден, только пока окно не откреплено. */
    fun showOnTopBar(detached: Boolean): Boolean = !detached
}
