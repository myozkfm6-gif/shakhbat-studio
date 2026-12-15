package com.mersam

import com.shakhbat.artist.StyleBible
import com.shakhbat.artist.StyleBible.Section
import org.junit.Assert.*
import org.junit.Test

class StyleBibleTest {
    @Test fun roundTripKeepsEverySection() {
        val b = StyleBible.DEFAULT.with(Section.COLORS, listOf("أزرق سماوي", "  ", "أزرق سماوي", "برتقالي"), now = 42)
        val r = StyleBible.parse(b.toJson())
        assertEquals(listOf("أزرق سماوي", "برتقالي"), r.colors)
        assertEquals(b.lines, r.lines); assertEquals(b.bad, r.bad)
        assertEquals(2, r.version); assertEquals(42L, r.updatedAt)
    }

    @Test fun promptListsOnlyFilledSectionsAndLetsUserOverride() {
        val b = StyleBible.DEFAULT.with(Section.SHADING, emptyList())
        val p = b.promptAr()
        assertTrue(p.contains("الخطوط")); assertTrue(p.contains("أمثلة مرفوضة"))
        assertFalse(p.contains("الظلال والإضاءة"))
        assertTrue(p.contains("اتبع المستخدم"))
    }
}
