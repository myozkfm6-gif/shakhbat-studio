package com.vibetoon.domain.tutorial

/**
 * 0.3.0: цели подсветки шага урока. Подсвечиваются ВСЕ кнопки, упомянутые плашками шага (а не только первая):
 *  - id цели: своё имя `coach` у плашки или подпись (чипы режимов - «chip:…», FX - «Эффекты (FX)»);
 *  - кнопки без цели в редакторе ([noTarget]) не подсвечиваются - для них остаётся текст шага;
 *  - кнопка не на экране (другой режим, свёрнутая панель, подменю) - в окне подсказки «где её найти» из плашки;
 *  - пункты меню «Действия» подсвечиваются внутри самого меню ([CoachMenuTargets]), меню открывает урок.
 */
object CoachTargets {
    /** Плашка кнопки шага: подпись, чип ли это, своё имя цели, где искать. */
    class Plate(val label: String, val chip: Boolean = false, val coach: String? = null, val where: String = "")

    fun idFor(label: String, chip: Boolean, coach: String?): String = coach ?: when (label) {
        "Кости" -> if (chip) "chip:Кости" else "Кости"
        "Сетка" -> "chip:Сетка"
        "Объект" -> "chip:Объект"
        "FX" -> "Эффекты (FX)"
        else -> label
    }

    /** Цели шага по порядку плашек, без повторов; первая - главная (по ней ставится окно подсказки). */
    fun forStep(plates: List<Plate>, noTarget: Set<String>): List<String> =
        plates.filter { it.label !in noTarget }.map { idFor(it.label, it.chip, it.coach) }.distinct()

    /** Где искать каждую цель (подпись плашки и место) - для подсказки о скрытой кнопке. */
    fun hints(plates: List<Plate>, noTarget: Set<String>): Map<String, Pair<String, String>> =
        plates.filter { it.label !in noTarget }.associate { idFor(it.label, it.chip, it.coach) to (it.label to it.where) }

    class Status(val shown: List<String>, val hidden: List<String>) {
        /** Ни одной цели не видно - нужна общая подсказка «кнопка сейчас не видна». */
        val allHidden: Boolean get() = shown.isEmpty() && hidden.isNotEmpty()
    }

    /**
     * Что видно сейчас: [onScreen] - цель зарегистрирована и в пределах области редактора; пункты меню «Действия»
     * видны, если меню открыто и пункт измерен ([menuVisible]).
     */
    fun status(targets: List<String>, onScreen: (String) -> Boolean, menuVisible: Boolean): Status {
        val shown = ArrayList<String>(); val hidden = ArrayList<String>()
        for (t in targets) {
            val ok = if (CoachMenuTargets.inActionsMenu(t)) menuVisible else onScreen(t)
            if (ok) shown += t else hidden += t
        }
        return Status(shown, hidden)
    }
}
