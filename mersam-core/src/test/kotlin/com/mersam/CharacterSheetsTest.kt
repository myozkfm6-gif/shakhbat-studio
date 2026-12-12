package com.mersam

import com.mersam.art.Cast
import com.mersam.art.Sheets
import org.junit.Test

/** يرسم أوراق الشخصيات صوراً للمراجعة البصرية، ويفشل إن رمى الرسم أي خطأ. */
class CharacterSheetsTest {
    @Test fun adomi_and_makari_sheets_render() {
        for (c in listOf(Cast.ADOMI, Cast.MAKARI)) {
            AwtInk.save(Sheets.turnaround(c), "${c.id}_turnaround")
            AwtInk.save(Sheets.expressions(c), "${c.id}_expressions")
            AwtInk.save(Sheets.mouths(c), "${c.id}_mouths")
            AwtInk.save(Sheets.poses(c), "${c.id}_poses")
            AwtInk.save(Sheets.levels(c), "${c.id}_levels")
            AwtInk.save(Sheets.hands(c), "${c.id}_hands")
        }
    }

    @Test fun supporting_cast_turnarounds_render() {
        for (c in Cast.ALL.drop(2)) AwtInk.save(Sheets.turnaround(c), "${c.id}_turnaround")
    }
}
