package com.vibetoon.domain.ui

/**
 * 0.4.8: звуковые дорожки в правой панели «Слои» режима рисования. Раньше звук был виден только на таймлайне, и в
 * чистом холсте нельзя было понять, есть ли в проекте музыка, сдвинуть её под анимацию или убрать.
 *
 * Под списком слоёв - раздел «Звук»: строка с иконкой ноты, именем, началом и длиной, кнопкой «Без звука» и меню ⋮:
 * сдвиг на кадр / на секунду раньше или позже, «Начать с текущего кадра», «Выше» / «Ниже» (порядок дорожек) и
 * «Удалить звук». Каждое действие - одна запись Undo (сдвиги подряд одной дорожки сливаются).
 *
 * Чистая логика (действия, шаги, подписи, порядок), unit-тесты ([com.vibetoon.Release048Test]).
 */
object CleanAudioSpec {
    enum class Action { EARLIER_FRAME, LATER_FRAME, EARLIER_SECOND, LATER_SECOND, TO_PLAYHEAD, UP, DOWN, DELETE }

    val ACTIONS = Action.entries.toList()

    fun title(a: Action): String = when (a) {
        Action.EARLIER_FRAME -> "На кадр раньше"
        Action.LATER_FRAME -> "На кадр позже"
        Action.EARLIER_SECOND -> "На секунду раньше"
        Action.LATER_SECOND -> "На секунду позже"
        Action.TO_PLAYHEAD -> "Начать с текущего кадра"
        Action.UP -> "Выше"
        Action.DOWN -> "Ниже"
        Action.DELETE -> "Удалить звук"
    }

    /** Сдвиг начала в кадрах для действия (0 - действие не сдвигает). */
    fun shiftFrames(a: Action, fps: Int): Int {
        val s = fps.coerceAtLeast(1)
        return when (a) {
            Action.EARLIER_FRAME -> -1
            Action.LATER_FRAME -> 1
            Action.EARLIER_SECOND -> -s
            Action.LATER_SECOND -> s
            else -> 0
        }
    }

    /** Новое начало дорожки: не раньше кадра 0 (звук до начала проекта не слышен и теряется). */
    fun shiftedStart(start: Int, delta: Int): Int = (start.toLong() + delta).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

    /** Действие доступно: сдвиг влево - если есть куда, «Выше» / «Ниже» - если дорожка не крайняя. */
    fun enabled(a: Action, start: Int, index: Int, count: Int, playhead: Int): Boolean = when (a) {
        Action.EARLIER_FRAME, Action.EARLIER_SECOND -> start > 0
        Action.TO_PLAYHEAD -> playhead != start
        Action.UP -> index > 0
        Action.DOWN -> index in 0 until count - 1
        else -> true
    }

    /**
     * Порядок дорожек после «Выше» / «Ниже»: [ids] - все id медиа проекта по порядку, [audio] - какие из них звук.
     * Дорожка [id] меняется местами с соседней звуковой (остальные медиа остаются на своих местах). null - некуда.
     */
    fun reordered(ids: List<Int>, audio: Set<Int>, id: Int, up: Boolean): List<Int>? {
        val pos = ids.indexOf(id)
        if (pos < 0 || id !in audio) return null
        val range = if (up) (pos - 1 downTo 0) else (pos + 1 until ids.size)
        val other = range.firstOrNull { ids[it] in audio } ?: return null
        return ids.toMutableList().also { it[pos] = ids[other]; it[other] = id }
    }

    /** Подпись под именем: «с 0:02 · 0:05» - начало и длина в минутах:секундах. */
    fun subtitle(startFrame: Int, lengthFrames: Int, fps: Int): String =
        "с ${clock(startFrame, fps)} · ${clock(lengthFrames, fps)}"

    fun clock(frames: Int, fps: Int): String {
        val sec = frames.coerceAtLeast(0) / fps.coerceAtLeast(1)
        return "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}"
    }
}
