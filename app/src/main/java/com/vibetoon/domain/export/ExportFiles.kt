package com.vibetoon.domain.export

import java.io.File
import java.io.OutputStream

/** Close output before deleting an incomplete export, including on cancellation/failure. */
object ExportFiles {
    inline fun <T> write(file: File, block: (OutputStream) -> T): T {
        try {
            file.parentFile?.mkdirs()
            return file.outputStream().buffered().use(block)
        } catch (t: Throwable) {
            discard(file)
            throw t
        }
    }
    fun discard(file: File): Boolean = !file.exists() || file.delete()

    /**
     * 0.7.9: готовый [tmp] встаёт на место [target] (сборка MP4 со звуком). Сначала - rename поверх цели (на Android и
     * Linux он атомарно заменяет файл): цель ни на миг не пропадает. Раньше цель сперва удалялась, и при нехватке места
     * запасное копирование обрывалось - не оставалось ни видео со звуком, ни прежнего видео без звука.
     * Запасной путь (rename не удался) - прежний: удалить цель, rename, иначе копия и удаление [tmp].
     * Итог на успехе тот же: [target] = содержимое [tmp], [tmp] нет.
     */
    fun replace(tmp: File, target: File) {
        if (tmp.renameTo(target)) return
        if (!target.delete() || !tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true); tmp.delete()
        }
    }
}
