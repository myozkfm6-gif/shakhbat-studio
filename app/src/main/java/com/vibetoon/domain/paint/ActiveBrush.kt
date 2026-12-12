package com.vibetoon.domain.paint

import com.vibetoon.domain.project.MiniJson

/**
 * 0.3.3: активная кисть и ластик переживают перезапуск приложения и открытие другого проекта.
 *
 * Было: кисть жила только в памяти и при каждом запуске начиналась с «Маркера» (BrushParams() по умолчанию).
 * Художник выбирал свою кисть, закрывал проект, открывал снова - и рисовал маркером, хотя помнил, что выбрал свою.
 * Текстуры своих кистей загружались только при открытии меню кистей - штрих до этого шёл без кончика и узора.
 *
 * Стало: настройки активной кисти (вместе с расширенными параметрами v2) хранятся в «vt_app». При восстановлении
 * своя кисть берётся из списка своих кистей по id (актуальная версия после правок в конструкторе); удалённая -
 * остаются сохранённые настройки, без ссылки на удалённую кисть. Повреждённая запись - кисть по умолчанию.
 * Чистые функции - Release033BrushTest.
 */
object ActiveBrush {
    const val PREF_BRUSH = "active_brush_v1"
    const val PREF_ERASER = "active_eraser_v1"
    const val FORMAT = "vibetoon-active-brush"
    /** Запись больше этого - не наша (защита от мусора в настройках). */
    const val MAX_CHARS = 64 * 1024

    fun encode(p: BrushParams): String = MiniJson.stringify(linkedMapOf<String, Any?>(
        "format" to FORMAT, "id" to p.presetId, "color" to (p.color.toLong() and 0xFFFFFFFFL), "params" to BrushExchange.paramsToMap(p)
    ), pretty = false)

    /** Сохранённые настройки или null (нет записи, повреждена, или ластик вместо кисти и наоборот). */
    fun decode(text: String?, eraser: Boolean): BrushParams? {
        if (text.isNullOrBlank() || text.length > MAX_CHARS) return null
        val o = runCatching { MiniJson.parse(text) }.getOrNull() as? Map<*, *> ?: return null
        if (o["format"] != FORMAT) return null
        val id = (o["id"] as? String)?.takeIf { it.isNotBlank() && it.length <= 64 } ?: return null
        val pm = o["params"] as? Map<*, *> ?: return null
        val p = runCatching { BrushExchange.paramsFromMap(pm, id) }.getOrNull() ?: return null
        if ((p.mode == StrokeMode.ERASE) != eraser) return null
        val color = (o["color"] as? Number)?.toLong()?.takeIf { it in 0L..0xFFFFFFFFL }?.toInt()
        return if (color != null && !eraser) p.copy(color = color or (0xFF shl 24)) else p
    }

    /**
     * Что поставить активным: [stored] - из настроек, [custom] - свои кисти, [builtin] - встроенные. Своя кисть с тем
     * же id - её свежие параметры (цвет кисти - сохранённый); встроенная - сохранённые настройки (размер и т. п.,
     * которые пользователь подстроил); удалённая своя - сохранённые настройки под id встроенной [fallback].
     */
    fun resolve(stored: BrushParams?, custom: List<BrushPreset>, builtin: List<BrushPreset>, fallback: BrushParams): BrushParams {
        val s = stored ?: return fallback
        val eraser = s.mode == StrokeMode.ERASE
        if (BrushExchange.isCustom(s.presetId)) {
            val own = custom.firstOrNull { it.id == s.presetId && (it.params.mode == StrokeMode.ERASE) == eraser }
            return if (own != null) own.params.copy(color = s.color, presetId = own.id)
            else s.copy(presetId = fallback.presetId)
        }
        return if (builtin.any { it.id == s.presetId }) s else s.copy(presetId = fallback.presetId)
    }
}
