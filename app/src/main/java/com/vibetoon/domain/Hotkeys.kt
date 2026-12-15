package com.vibetoon.domain

/** Горячие клавиши физической клавиатуры: чистая раскладка (коды Android KeyEvent), без зависимости от Android. */
/** 0.6.2: COPY / CUT / PASTE - буфер выделенного фрагмента (Ctrl+C / Ctrl+X / Ctrl+V), работают вместе с Ctrl, как Undo/Redo. */
enum class HotkeyAction { UNDO, REDO, PLAY_PAUSE, BRUSH, ERASER, SELECT, BRUSH_SMALLER, BRUSH_BIGGER, DELETE, COPY, CUT, PASTE }

object Hotkeys {
    const val KEY_Z = 54; const val KEY_Y = 53; const val KEY_SPACE = 62; const val KEY_B = 30; const val KEY_E = 33
    const val KEY_V = 50; const val KEY_LBRACKET = 71; const val KEY_RBRACKET = 72; const val KEY_DEL = 67; const val KEY_FWD_DEL = 112
    const val KEY_C = 31; const val KEY_X = 52

    /** 0.6.2: действия, которые срабатывают только вместе с Ctrl (без Ctrl та же клавиша - своё действие: V - «Снять инструмент»). */
    val CTRL_ACTIONS: Set<HotkeyAction> = setOf(HotkeyAction.UNDO, HotkeyAction.REDO, HotkeyAction.COPY, HotkeyAction.CUT, HotkeyAction.PASTE)

    /** Клавиши по умолчанию: Undo и Redo работают вместе с Ctrl (Redo - ещё и Ctrl+Shift+клавиша Undo), остальные - сами по себе. */
    val DEFAULTS: Map<HotkeyAction, Int> = mapOf(
        HotkeyAction.UNDO to KEY_Z, HotkeyAction.REDO to KEY_Y, HotkeyAction.PLAY_PAUSE to KEY_SPACE, HotkeyAction.BRUSH to KEY_B,
        HotkeyAction.ERASER to KEY_E, HotkeyAction.SELECT to KEY_V, HotkeyAction.BRUSH_SMALLER to KEY_LBRACKET,
        HotkeyAction.BRUSH_BIGGER to KEY_RBRACKET, HotkeyAction.DELETE to KEY_DEL,
        HotkeyAction.COPY to KEY_C, HotkeyAction.CUT to KEY_X, HotkeyAction.PASTE to KEY_V
    )

    /** Действие по нажатию с учётом пользовательской раскладки [custom] (действие -> код клавиши; чего нет, берётся по умолчанию). */
    fun mapCustom(keyCode: Int, ctrl: Boolean, shift: Boolean, custom: Map<HotkeyAction, Int>): HotkeyAction? {
        val keys = DEFAULTS + custom
        if (ctrl) {
            if (keyCode == keys.getValue(HotkeyAction.UNDO)) return if (shift) HotkeyAction.REDO else HotkeyAction.UNDO
            if (keyCode == keys.getValue(HotkeyAction.REDO)) return HotkeyAction.REDO
            if (shift) return null
            for (a in listOf(HotkeyAction.COPY, HotkeyAction.CUT, HotkeyAction.PASTE)) if (keyCode == keys.getValue(a)) return a
            return null
        }
        for (a in HotkeyAction.values()) {
            if (a in CTRL_ACTIONS) continue
            if (keyCode == keys.getValue(a)) return a
        }
        if (keyCode == KEY_FWD_DEL && keys.getValue(HotkeyAction.DELETE) == KEY_DEL) return HotkeyAction.DELETE
        return null
    }

    fun map(keyCode: Int, ctrl: Boolean, shift: Boolean): HotkeyAction? = when {
        ctrl && keyCode == KEY_Z -> if (shift) HotkeyAction.REDO else HotkeyAction.UNDO
        ctrl && keyCode == KEY_Y -> HotkeyAction.REDO
        ctrl && !shift && keyCode == KEY_C -> HotkeyAction.COPY
        ctrl && !shift && keyCode == KEY_X -> HotkeyAction.CUT
        ctrl && !shift && keyCode == KEY_V -> HotkeyAction.PASTE
        ctrl -> null
        keyCode == KEY_SPACE -> HotkeyAction.PLAY_PAUSE
        keyCode == KEY_B -> HotkeyAction.BRUSH
        keyCode == KEY_E -> HotkeyAction.ERASER
        keyCode == KEY_V -> HotkeyAction.SELECT
        keyCode == KEY_LBRACKET -> HotkeyAction.BRUSH_SMALLER
        keyCode == KEY_RBRACKET -> HotkeyAction.BRUSH_BIGGER
        keyCode == KEY_DEL || keyCode == KEY_FWD_DEL -> HotkeyAction.DELETE
        else -> null
    }

    /** Размер кисти шагом в ~15% (размер логарифмический), в пределах 1..1500. */
    /** Клавиши [ ]: размер ×/÷ 1.15 в пределах 1..1500; испорченный размер (NaN) возвращается к 24 px (спринт 62). */
    fun resize(size: Float, bigger: Boolean): Float {
        if (!size.isFinite()) return 24f
        return (if (bigger) size * 1.15f + 0.5f else size / 1.15f - 0.5f).coerceIn(1f, 1500f)
    }
}
