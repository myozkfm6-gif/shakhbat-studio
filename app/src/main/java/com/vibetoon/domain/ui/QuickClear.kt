package com.vibetoon.domain.ui

/**
 * Спринт 62: быстрая очистка выбранного слоя кнопкой рядом с «Отменить / Повторить» в верхней строке редактора
 * (на телефоне в портрете раньше приходилось открывать панель слоёв → меню слоя → «Очистить» и закрывать панель).
 *
 * Защита от случайного нажатия: кнопка открывает подтверждение прямо под собой («Очистить слой «…»?»), а сама
 * очистка - одна запись истории, «Отменить» рядом возвращает рисунок. Кнопка неактивна, когда чистить нечего или
 * нельзя. Чистые функции - Sprint62Test.
 */
object QuickClear {
    enum class Kind { NONE, RASTER, VECTOR, OTHER }
    enum class State { NO_LAYER, NOT_PAINTABLE, LOCKED, PLAYING, EMPTY, READY }

    /**
     * Состояние кнопки для выбранного слоя: [kind] - рисованный слой (картинка/PSD), векторный или другой (текст,
     * видео, группа, кость); [locked] - замок; [playing] - идёт воспроизведение; [vectorCount] - примитивов у векторного.
     */
    fun state(kind: Kind, locked: Boolean, playing: Boolean, vectorCount: Int = 0): State = when {
        kind == Kind.NONE -> State.NO_LAYER
        kind == Kind.OTHER -> State.NOT_PAINTABLE
        playing -> State.PLAYING
        locked -> State.LOCKED
        kind == Kind.VECTOR && vectorCount <= 0 -> State.EMPTY
        else -> State.READY
    }

    fun enabled(s: State): Boolean = s == State.READY

    /** Пояснение, почему очистить нельзя (подсказка кнопки и сообщение при нажатии); у READY - вопрос подтверждения. */
    fun reason(s: State): String = when (s) {
        State.NO_LAYER -> "Выберите слой, чтобы очистить его"
        State.NOT_PAINTABLE -> "Очистить можно рисованный или векторный слой"
        State.LOCKED -> "Слой заблокирован"
        State.PLAYING -> "Остановите воспроизведение"
        State.EMPTY -> "Слой уже пуст"
        State.READY -> "Очистить слой"
    }

    /**
     * 0.4.9: что делает верхняя корзина. Выбран звук (дорожка в панели слоёв или на таймлайне) - удаляет его; выбраны
     * кости - удаляет их (с дочерними костями, как корзина правой панели); иначе - прежняя очистка рисованного слоя.
     * Удаление звука и костей - сразу, одной записью «Отменить» (без лишнего меню), очистка - с подтверждением.
     */
    enum class Target { CLEAR, DELETE_AUDIO, DELETE_BONES }

    fun target(selection: Collection<Int>, isAudio: (Int) -> Boolean, isBone: (Int) -> Boolean): Target = when {
        selection.isEmpty() -> Target.CLEAR
        selection.all(isBone) -> Target.DELETE_BONES
        selection.all(isAudio) -> Target.DELETE_AUDIO
        else -> Target.CLEAR
    }

    /** Подпись кнопки (русский ключ словаря; она же цель подсветки урока). */
    fun title(t: Target): String = when (t) {
        Target.CLEAR -> "Очистить слой"
        Target.DELETE_AUDIO -> "Удалить звуковую дорожку"
        Target.DELETE_BONES -> "Удалить кость"
    }

    /** Удаление доступно, пока не идёт воспроизведение (очистка - по [State]). */
    fun deleteEnabled(t: Target, playing: Boolean): Boolean = t != Target.CLEAR && !playing
}
