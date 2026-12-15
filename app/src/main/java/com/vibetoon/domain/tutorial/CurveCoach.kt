package com.vibetoon.domain.tutorial

/**
 * 0.3.8: урок «Ключи и графики» внутри окна графика (CurveEditorDialog). Цели шагов - `curve:*`; окно рисует подсказки
 * урока у себя (у диалога своё окно) и само переключает вкладку под шаг, чтобы подсвеченная кнопка была на экране.
 */
object CurveCoach {
    const val BEZIER = 0
    const val PRESETS = 1
    const val PHYSICS = 2
    const val LOOP = 3

    /** Цель внутри окна графика. */
    fun inDialog(id: String): Boolean = id.startsWith("curve:")

    /** Вкладка окна для целей шага или null (шаг не про вкладку - вкладку выбирает пользователь). */
    fun tabFor(targets: List<String>?): Int? {
        if (targets.isNullOrEmpty()) return null
        for (t in targets) when {
            t == "curve:tab:bezier" || t == "curve:nodexy" || t.startsWith("curve:node:") -> return BEZIER   // 0.7.6: усики и форма узла
            t == "curve:tab:presets" -> return PRESETS
            t == "curve:tab:physics" || t == "curve:physics" -> return PHYSICS
            t == "curve:tab:loop" || t.startsWith("curve:loop:") -> return LOOP
        }
        return null   // 0.7.6: «curve:channels» (чипы свойств) - над вкладками, вкладку не меняет
    }
}
