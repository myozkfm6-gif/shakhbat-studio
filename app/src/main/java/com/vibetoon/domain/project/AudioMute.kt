package com.vibetoon.domain.project

/**
 * 0.3.1: кнопка «Без звука» рядом с дорожкой на таймлайне. Звук есть у аудио-слоёв и у видео (его звуковая дорожка);
 * переключение - одна запись Undo, сохраняется в проекте (поле MediaItem.muted, "mu" в project.json).
 */
object AudioMute {
    /** id слоёв со звуком: у них на таймлайне есть кнопка звука. */
    fun soundIds(media: List<MediaItem>): Set<Int> = media.filter { it.hasSoundTrack }.mapTo(LinkedHashSet()) { it.id }

    /** id слоёв с выключенным звуком (для движка звука, экспорта и иконки на таймлайне). */
    fun mutedIds(media: List<MediaItem>): Set<Int> = media.filter { it.hasSoundTrack && it.muted }.mapTo(LinkedHashSet()) { it.id }

    /**
     * Список медиа с новым состоянием звука слоя [id], или null, если менять нечего: слоя нет, у него нет звука или
     * состояние уже такое (тогда не создаётся пустая запись Undo и проект не помечается изменённым).
     */
    fun set(media: List<MediaItem>, id: Int, on: Boolean): List<MediaItem>? {
        val i = media.indexOfFirst { it.id == id && it.hasSoundTrack }
        if (i < 0 || media[i].muted == on) return null
        return media.toMutableList().also { it[i] = it[i].copy(muted = on) }
    }

    /** Кнопка на таймлайне: переключает текущее состояние. null - у слоя нет звука. */
    fun toggle(media: List<MediaItem>, id: Int): List<MediaItem>? {
        val m = media.firstOrNull { it.id == id && it.hasSoundTrack } ?: return null
        return set(media, id, !m.muted)
    }

    /** Подпись кнопки (RU-ключ перевода): что произойдёт по нажатию. */
    fun actionLabel(muted: Boolean): String = if (muted) "Включить звук" else "Выключить звук"
}
