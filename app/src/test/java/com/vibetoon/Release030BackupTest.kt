package com.vibetoon

import com.vibetoon.domain.paint.BrushExchange
import com.vibetoon.domain.paint.SpeedThickness
import com.vibetoon.domain.project.SafeFiles
import com.vibetoon.domain.settings.SettingsBackup
import com.vibetoon.domain.ui.SelectionFrameVisibility
import com.vibetoon.domain.ui.UiScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.3.0: новые настройки (свои кисти, скорость → толщина, масштаб интерфейса, скрытие рамки) попадают в ручную
 * резервную копию и возвращаются из неё; полная копия со своими кистями не упирается в предел размера файла;
 * испорченные значения при восстановлении приводятся к допустимым.
 */
class Release030BackupTest {
    private fun bigBrushesJson(): String {
        // худший случай: строка кистей на пределе BrushExchange, с кавычками и обратными слэшами - они экранируются ещё раз
        val sb = StringBuilder(BrushExchange.MAX_BYTES)
        val chunk = "{\"name\":\"Кисть \\\\ 1\",\"tex\":\"" + "A".repeat(80) + "\"},"
        while (sb.length + chunk.length < BrushExchange.MAX_BYTES - 16) sb.append(chunk)
        return "[" + sb.toString().trimEnd(',') + "]"
    }

    @Test fun newSettingsRoundTripThroughBackup() {
        val brushes = bigBrushesJson()
        val prefs = mapOf<String, Any?>(
            BrushExchange.PREF_KEY to brushes,
            SpeedThickness.PREF to 150,
            UiScale.PREF to 110,
            SelectionFrameVisibility.PREF to true,
            "onboarded" to true
        )
        val text = SettingsBackup.encode(prefs)
        val bytes = text.encodeToByteArray()
        assertTrue("копия ${bytes.size} байт должна открываться обратно", bytes.size <= SettingsBackup.MAX_BYTES)
        assertNotNull(SafeFiles.readCapped(bytes.inputStream(), SettingsBackup.MAX_BYTES))
        val back = SettingsBackup.decode(text)!!
        assertEquals(brushes, back[BrushExchange.PREF_KEY])
        assertEquals(150, back[SpeedThickness.PREF])
        assertEquals(110, back[UiScale.PREF])
        assertEquals(true, back[SelectionFrameVisibility.PREF])
        assertNull("служебный ключ не переносится", back["onboarded"])
        // запись рядом с текущими значениями тех же типов
        assertEquals(150, SettingsBackup.restorable(100, back.getValue(SpeedThickness.PREF)))
        assertEquals(110, SettingsBackup.restorable(100, back.getValue(UiScale.PREF)))
        assertEquals(true, SettingsBackup.restorable(false, back.getValue(SelectionFrameVisibility.PREF)))
        assertEquals(brushes, SettingsBackup.restorable(null, back.getValue(BrushExchange.PREF_KEY)))
    }

    @Test fun damagedValuesAreSanitizedOnRestore() {
        val text = SettingsBackup.encode(mapOf(SpeedThickness.PREF to 5000, UiScale.PREF to 999, SelectionFrameVisibility.PREF to "да"))
        val back = SettingsBackup.decode(text)!!
        // числа типа не те - не пишутся; числа вне пределов приводятся при чтении настройки
        assertNull(SettingsBackup.restorable(100, 1.5f))
        assertNull("строка вместо флажка не пишется", SettingsBackup.restorable(false, back.getValue(SelectionFrameVisibility.PREF)))
        assertEquals(SpeedThickness.MAX_SPRAY, SpeedThickness.sanitizePref(back.getValue(SpeedThickness.PREF) as Int))
        assertEquals(UiScale.DEFAULT, UiScale.sanitize(back.getValue(UiScale.PREF) as Int))
        assertEquals(SpeedThickness.MIN, SpeedThickness.sanitizePref(Int.MIN_VALUE))
    }

    @Test fun tooBigFileIsStillRejected() {
        val big = ByteArray(SettingsBackup.MAX_BYTES + 1) { 'a'.code.toByte() }
        assertNull(SafeFiles.readCapped(big.inputStream(), SettingsBackup.MAX_BYTES))
        assertNull(SettingsBackup.decode("{\"format\":\"other\",\"prefs\":{}}"))
    }
}
