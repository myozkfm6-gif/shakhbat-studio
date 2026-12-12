package com.vibetoon

import com.vibetoon.domain.ui.EditorLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.3.9.1: Galaxy Tab A7 Lite (около 1007 x 601 dp) - меню «+» на правой панели выводило панель задач Samsung, место
 * после отступов падало примерно до 553 dp, редактор становился «телефоном» и закрывал правую панель вместе с меню.
 */
class Release0391LayoutTest {
    private val shell by lazy { File("src/main/java/com/vibetoon/ui/shell/EditorShell.kt").readText() }

    @Test fun tabA7LiteStaysTabletWhenTaskbarAppears() {
        val first = EditorLayout.phoneClass(1007f, 601f, null)
        assertFalse(first)
        // полный размер окна не меняется от панели задач - класс тот же
        assertFalse(EditorLayout.phoneClass(1007f, 601f, first))
        // даже если окно на миг стало ниже 600 (раздельный экран, плавающее окно) - запас до 560 dp
        assertFalse(EditorLayout.phoneClass(1007f, 553f + 40f, false))
        assertFalse(EditorLayout.phoneClass(1007f, 561f, false))
        assertTrue(EditorLayout.phoneClass(1007f, 559f, false))
    }

    @Test fun phoneBecomesTabletOnlyFrom600() {
        assertTrue(EditorLayout.phoneClass(891f, 411f, null))
        assertTrue(EditorLayout.phoneClass(891f, 590f, true))
        assertFalse(EditorLayout.phoneClass(891f, 600f, true))
        assertTrue(EditorLayout.phoneClass(1007f, 599f, null))
    }

    @Test fun unmeasuredWindowKeepsClass() {
        assertFalse(EditorLayout.phoneClass(0f, 0f, false))
        assertTrue(EditorLayout.phoneClass(Float.NaN, 700f, true))
        assertTrue(EditorLayout.phoneClass(0f, 0f, null))
    }

    @Test fun overrideDrivesSpec() {
        // место после отступов 553 dp, но класс - планшет: правая панель в строке, шапка планшета
        val s = EditorLayout.of(1007f, 553f, false, phoneOverride = false)
        assertFalse(s.phone); assertFalse(s.sidePanelOverlay); assertTrue(s.wide); assertFalse(s.compactHeader)
        assertEquals(320f, s.sidePanelDp)
        // без подсказки - прежнее правило
        assertTrue(EditorLayout.of(1007f, 553f, false).phone)
    }

    @Test fun sidePanelIsRestoredAfterPhone() {
        // планшет с открытой панелью -> телефон: закрыта, запомнено «открыта»
        val (o1, s1) = EditorLayout.sidePanelOnClassChange(phone = true, open = true, saved = null)
        assertFalse(o1); assertEquals(true, s1)
        // в телефоне открыли и закрыли поверх холста - запомненное не меняется
        val (o2, s2) = EditorLayout.sidePanelOnClassChange(phone = true, open = false, saved = s1)
        assertFalse(o2); assertEquals(true, s2)
        // обратно в планшет - панель снова открыта
        val (o3, s3) = EditorLayout.sidePanelOnClassChange(phone = false, open = false, saved = s2)
        assertTrue(o3); assertNull(s3)
        // планшет на старте - ничего не меняется
        assertEquals(false to null, EditorLayout.sidePanelOnClassChange(phone = false, open = false, saved = null))
        assertEquals(true to null, EditorLayout.sidePanelOnClassChange(phone = false, open = true, saved = null))
        // закрытая на планшете панель остаётся закрытой после телефона
        val (_, s4) = EditorLayout.sidePanelOnClassChange(phone = true, open = false, saved = null)
        assertEquals(false to null, EditorLayout.sidePanelOnClassChange(phone = false, open = false, saved = s4))
    }

    @Test fun shellUsesFullWindowClassAndRestoresPanel() {
        assertTrue(shell.contains("EditorLayout.phoneClass(maxWidth.value, fullH, phoneClassState.value)"))
        assertTrue(shell.contains("barInsets.getTop(dens) + barInsets.getBottom(dens)"))
        assertTrue(shell.contains("EditorLayout.sidePanelOnClassChange(phone, rightOpen, rightOpenBeforePhone)"))
        assertFalse("панель больше не закрывается навсегда", shell.contains("LaunchedEffect(phone) { if (phone) rightOpen = false }"))
    }
}
