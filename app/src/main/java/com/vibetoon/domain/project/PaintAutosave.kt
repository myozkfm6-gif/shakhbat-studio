package com.vibetoon.domain.project

/**
 * 0.8.22: автосохранение не мешает рисованию. Чистые функции - Release0822Test.
 *
 * Сохранение нарисованного читает весь слой из видеопамяти (на GL-потоке) и пишет PNG. Раньше оно запускалось ровно
 * через 1,5 с после штриха - и при набросках с паузами часто совпадало с началом следующего штриха: штрих
 * подтормаживал. Теперь запись ждёт, пока штрих не закончится и перо не поднимется (но не дольше [MAX_WAIT_MS] -
 * долгий непрерывный штрих не откладывает сохранение навсегда).
 */
object PaintAutosave {
    /** Пауза после последней правки до записи. */
    const val IDLE_MS = 1500L
    /** Шаг проверки, пока идёт штрих. */
    const val POLL_MS = 250L
    /** Дольше этого запись не откладывается. */
    const val MAX_WAIT_MS = 20_000L

    /** Ждать ли ещё: [strokeActive] - идёт штрих, [penDown] - перо прижато, [waitedMs] - сколько уже ждали. */
    fun shouldWait(strokeActive: Boolean, penDown: Boolean, waitedMs: Long): Boolean =
        (strokeActive || penDown) && waitedMs < MAX_WAIT_MS

    /** Миниатюра слоя ждёт конца штриха не дольше этого (короче, чем запись: она дешёвая, но тоже читает GL). */
    const val THUMB_MAX_WAIT_MS = 3_000L

    /** Ждать ли с миниатюрой: как [shouldWait], но не дольше [THUMB_MAX_WAIT_MS]. */
    fun thumbShouldWait(strokeActive: Boolean, penDown: Boolean, waitedMs: Long): Boolean =
        (strokeActive || penDown) && waitedMs < THUMB_MAX_WAIT_MS
}
