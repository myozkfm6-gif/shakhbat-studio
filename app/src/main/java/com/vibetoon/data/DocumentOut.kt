package com.vibetoon.data

import android.content.ContentResolver
import android.net.Uri
import java.io.OutputStream

/**
 * Спринт 63: запись в документ, выбранный пользователем (копия .tsproj, файл настроек).
 * «wt» - с усечением: если провайдер отдал существующий файл, старый хвост не остаётся в конце нового архива
 * (ZIP с мусором в конце не открывается). Провайдеры без «wt» получают обычный режим «w».
 */
object DocumentOut {
    fun open(cr: ContentResolver, uri: Uri): OutputStream? =
        try { cr.openOutputStream(uri, "wt") }
        catch (_: IllegalArgumentException) { cr.openOutputStream(uri, "w") }
        catch (_: UnsupportedOperationException) { cr.openOutputStream(uri, "w") }
        catch (_: java.io.FileNotFoundException) { cr.openOutputStream(uri, "w") }   // «Unsupported mode» у части провайдеров

    /** Недописанный файл удаляется (провайдер без удаления - файл обнуляется). */
    fun discard(cr: ContentResolver, uri: Uri) {
        val deleted = runCatching { android.provider.DocumentsContract.deleteDocument(cr, uri) }.getOrDefault(false)
        if (!deleted) runCatching { cr.openOutputStream(uri, "wt")?.close() }
        android.util.Log.w("VT/Backup", "partial document discarded: $uri deleted=$deleted")
    }
}
