package com.vibetoon.domain.paint

/**
 * 0.4.5: черновик конструктора кистей - что открыть и когда сохранять.
 *
 * Было: конструктор открывался на первой своей кисти (а не на той, которой рисуют), черновик жил только в окне, и
 * «Готово», крестик, системное «Назад», переключение на другую кисть или «Экспорт кисти…» молча выбрасывали правки:
 * песочница рисовала разброс и узор, а в списке и на холсте оставалась прежняя кисть (например, штриховка без разброса),
 * превью в меню - тоже прежнее. Казалось, что настройки «сбрасываются после сохранения».
 *
 * Стало: черновик открывается на активной кисти ([initial]) - своя кисть как есть, встроенная - несохранённой копией
 * (id [BrushExchange.ID_PREFIX], сохранение даёт новый id); правки ([dirty]) сохраняются сами перед «Готово», закрытием,
 * сменой кисти в списке, дублированием и экспортом. Нетронутая копия встроенной кисти не сохраняется (без мусора в списке).
 * Чистые функции - [com.vibetoon.Release045Test].
 */
object StudioDraft {
    /** Пара: черновик и его исходное состояние (с ним сравнивается [dirty]). */
    data class Start(val draft: BrushPreset, val base: BrushPreset)

    /** Несохранённая копия встроенной кисти - id без номера. */
    fun isUnsaved(p: BrushPreset?): Boolean = p != null && p.id == BrushExchange.ID_PREFIX

    /**
     * Черновик при открытии: активная своя кисть (по id, тот же режим кисть/ластик) или, если рисуют встроенной,
     * её несохранённая копия под именем «Своя кисть N». Цвет в кисти не хранится.
     */
    fun initial(active: BrushParams, own: List<BrushPreset>): Start {
        val eraser = active.mode == StrokeMode.ERASE
        own.firstOrNull { it.id == active.presetId && (it.params.mode == StrokeMode.ERASE) == eraser }?.let { return Start(it, it) }
        val p = PressureOpacity.carry(active).copy(color = BrushParams().color, presetId = BrushExchange.ID_PREFIX)   // 0.8.23
        val d = BrushPreset(BrushExchange.ID_PREFIX, BrushExchange.suggestName(p, own), p)
        return Start(d, d)
    }

    /** Параметры без цвета и id: сравниваются только настройки, которые меняет конструктор. */
    fun normalized(p: BrushParams): BrushParams = p.copy(color = 0, presetId = "")

    /** Есть ли несохранённые правки: настройки или имя отличаются от исходных (новая текстура меняет id кончика/узора). */
    fun dirty(draft: BrushPreset?, base: BrushPreset?): Boolean {
        if (draft == null) return false
        if (base == null || base.id != draft.id) return true
        return draft.title != base.title || normalized(draft.params) != normalized(base.params)
    }
}
