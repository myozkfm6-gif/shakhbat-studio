package com.shakhbat.data

import android.content.Context
import com.shakhbat.artist.StyleBible
import java.io.File

/** حفظ دستور الأسلوب على الجهاز (نسخة حالية + نسخة سابقة للرجوع). */
object StyleBibles {
    private fun file(c: Context) = File(c.filesDir, "shakhbat/style_bible.json").also { it.parentFile?.mkdirs() }
    private fun prev(c: Context) = File(c.filesDir, "shakhbat/style_bible.prev.json")
    @Volatile private var cache: StyleBible? = null

    fun get(c: Context): StyleBible = cache ?: (runCatching { StyleBible.parse(file(c).readText()) }.getOrNull() ?: StyleBible.DEFAULT).also { cache = it }

    fun save(c: Context, b: StyleBible) {
        val f = file(c)
        if (f.exists()) f.copyTo(prev(c), overwrite = true)
        val tmp = File(f.path + ".tmp"); tmp.writeText(b.toJson()); tmp.renameTo(f)
        cache = b
    }

    /** يرجع للنسخة السابقة (إذا موجودة). */
    fun undo(c: Context): Boolean {
        val p = prev(c); if (!p.exists()) return false
        val b = runCatching { StyleBible.parse(p.readText()) }.getOrNull() ?: return false
        file(c).writeText(b.toJson()); p.delete(); cache = b; return true
    }

    fun reset(c: Context) = save(c, StyleBible.DEFAULT.copy(version = get(c).version + 1, updatedAt = System.currentTimeMillis()))
}
