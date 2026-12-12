package com.vibetoon.domain.project

/**
 * Спринт 63: что делать, когда проект не сохраняется, а пользователь выходит из него (или делает действие, которому
 * нужно сохранение). Раньше выход молча отменялся - кнопка «назад» просто «не работала». Теперь всегда окно с
 * причиной и тремя путями: повторить, сохранить копию .tsproj (последнее сохранённое состояние на диске) или выйти
 * без последних правок (с предупреждением).
 */
object SaveRecovery {
    enum class Cause {
        /** Рисунок временно не читается из GPU (поверхность на паузе, текстура грузится): повтор обычно помогает. */
        PAINT_TRANSIENT,
        /** Рисунок не записан на диск (нет места, нет доступа, не совпал размер слоя). */
        PAINT_PERMANENT,
        /** Не записан project.json (нет места, ошибка диска). */
        METADATA,
        /** Состояние текстуры неизвестно после сбоя GPU: сохранять нельзя, только копия и выход. */
        RECOVERY
    }

    enum class Option { RETRY, BACKUP, DISCARD }

    fun causeOf(recoveryRequired: Boolean, paintFailed: Boolean, paintTransient: Boolean): Cause = when {
        recoveryRequired -> Cause.RECOVERY
        !paintFailed -> Cause.METADATA
        paintTransient -> Cause.PAINT_TRANSIENT
        else -> Cause.PAINT_PERMANENT
    }

    /** Кнопки окна в порядке показа. Повтор бессмыслен, пока сохранение запрещено после сбоя GPU. */
    fun options(cause: Cause): List<Option> =
        if (cause == Cause.RECOVERY) listOf(Option.BACKUP, Option.DISCARD) else listOf(Option.RETRY, Option.BACKUP, Option.DISCARD)

    fun message(cause: Cause): String = when (cause) {
        Cause.PAINT_TRANSIENT -> "Рисунок временно не читается из видеопамяти. Подождите секунду и повторите."
        Cause.PAINT_PERMANENT -> "Рисунок слоя не удалось записать на диск (нет места или доступа). Освободите место и повторите."
        Cause.METADATA -> "Файл проекта не удалось записать (нет места или ошибка памяти). Освободите место и повторите."
        Cause.RECOVERY -> "После сбоя видеопамяти сохранение остановлено, чтобы не испортить проект. Сохраните копию или выйдите."
    }

    /** Итог копии .tsproj: [saved] - перед копией проект сохранился (копия полная). */
    fun backupNote(written: Boolean, saved: Boolean, noSpace: Boolean = false): String = when {
        !written && noSpace -> "Не удалось сохранить копию .tsproj: нет места"
        !written -> "Не удалось сохранить копию .tsproj: файл не записан"
        saved -> "Резервная копия .tsproj сохранена"
        else -> "Копия .tsproj сохранена из последнего сохранения: последние правки в неё не вошли"
    }
}
