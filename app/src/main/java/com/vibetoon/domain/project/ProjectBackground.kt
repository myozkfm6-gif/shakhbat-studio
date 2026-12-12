package com.vibetoon.domain.project

/**
 * 0.3.9: фон существующего проекта (окно «Настройки → О проекте»). Хранится в ProjectMeta.background (ARGB, 0 -
 * прозрачный) - то же поле, что задаёт окно нового проекта, поэтому старые .tsproj открываются без изменений, а новые
 * читаются старыми версиями. Смена фона - шаг Undo; холст и экспорт берут новый фон сразу.
 */
object ProjectBackground {
    const val TRANSPARENT = 0L
    const val PAPER = 0xFFF5E6C8L

    /** Варианты фона: прозрачный, базовые цвета и «Бумага». Подписи переводятся через I18n. */
    val OPTIONS: List<Pair<String, Long>> = BackgroundPresets.ALL + ("Бумага" to PAPER)

    /** Канонический вид: альфа 0 - прозрачный (0L), иначе непрозрачный цвет (рендерер не смешивает фон с альфой). */
    fun normalize(argb: Long): Long {
        val v = argb and 0xFFFFFFFFL
        return if ((v ushr 24) == 0L) TRANSPARENT else v or 0xFF000000L
    }

    fun isTransparent(argb: Long): Boolean = normalize(argb) == TRANSPARENT

    /** Новые метаданные или null, если фон не меняется. */
    fun change(meta: ProjectMeta, argb: Long): ProjectMeta? {
        val next = normalize(argb)
        return if (normalize(meta.background) == next) null else meta.copy(background = next)
    }

    /** Фон, который надо поставить при Undo/Redo: null - запись старого вида или фон уже такой. */
    fun restored(current: Long?, snapshot: Long?): Long? =
        if (snapshot == null || current == null || normalize(current) == normalize(snapshot)) null else normalize(snapshot)

    /**
     * После записи на диск метаданные в памяти не откатываются к снимку начала записи: правки фона, цикла или магнита,
     * сделанные во время записи, остаются (следующая автозапись их сохранит).
     */
    fun afterSave(current: ProjectMeta?, saved: ProjectMeta): ProjectMeta =
        if (current == null || current.id != saved.id) saved else current.copy(updatedAt = saved.updatedAt)

    /** Подпись текущего фона: имя варианта или HEX своего цвета. */
    fun label(argb: Long): String {
        val n = normalize(argb)
        OPTIONS.firstOrNull { normalize(it.second) == n }?.let { return it.first }
        return "#%06X".format(n and 0xFFFFFFL)
    }
}
