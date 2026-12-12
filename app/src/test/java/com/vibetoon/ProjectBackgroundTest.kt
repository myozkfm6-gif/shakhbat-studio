package com.vibetoon

import com.vibetoon.domain.project.ProjectBackground
import com.vibetoon.domain.project.ProjectMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.3.9: фон существующего проекта меняется в окне «О проекте», Undo/Redo, сохранение. */
class ProjectBackgroundTest {
    private val meta = ProjectMeta("p", "n", 100, 100, background = 0xFFFFFFFFL)

    @Test fun normalizeKeepsOnlyOpaqueOrTransparent() {
        assertEquals(0L, ProjectBackground.normalize(0x00FFFFFFL))
        assertEquals(0xFF336699L, ProjectBackground.normalize(0x80336699L))
        assertEquals(0xFF000000L, ProjectBackground.normalize(0xFF000000L))
        // знаковый Int, расширенный до Long, не ломает значение
        assertEquals(0xFFFFFFFFL, ProjectBackground.normalize((-1).toLong()))
        assertTrue(ProjectBackground.isTransparent(0x00123456L))
        assertFalse(ProjectBackground.isTransparent(0xFF000000L))
    }

    @Test fun changeOnlyWhenDifferent() {
        assertNull(ProjectBackground.change(meta, 0xFFFFFFFFL))
        val next = ProjectBackground.change(meta, 0L)
        assertNotNull(next)
        assertEquals(0L, next!!.background)
        assertEquals(meta.copy(background = 0L), next)
        assertEquals(ProjectBackground.PAPER, ProjectBackground.change(meta, ProjectBackground.PAPER)!!.background)
    }

    @Test fun undoRestoresPreviousBackground() {
        assertEquals(0xFFFFFFFFL, ProjectBackground.restored(0L, 0xFFFFFFFFL))
        assertNull(ProjectBackground.restored(0L, 0L))
        assertNull("снимок старого формата без фона", ProjectBackground.restored(0L, null))
        assertNull(ProjectBackground.restored(null, 0L))
    }

    @Test fun saveDoesNotRevertConcurrentEdit() {
        val saved = meta.copy(updatedAt = 42L)
        val edited = meta.copy(background = 0L)
        val after = ProjectBackground.afterSave(edited, saved)
        assertEquals(0L, after.background)
        assertEquals(42L, after.updatedAt)
        assertEquals(saved, ProjectBackground.afterSave(null, saved))
        assertEquals(saved, ProjectBackground.afterSave(edited.copy(id = "other"), saved))
    }

    @Test fun optionsAndLabels() {
        assertTrue(ProjectBackground.OPTIONS.any { ProjectBackground.isTransparent(it.second) })
        assertTrue(ProjectBackground.OPTIONS.any { it.second == ProjectBackground.PAPER })
        assertEquals("Прозрачный", ProjectBackground.label(0L))
        assertEquals("Бумага", ProjectBackground.label(ProjectBackground.PAPER))
        assertEquals("#123456", ProjectBackground.label(0xFF123456L))
    }
}
