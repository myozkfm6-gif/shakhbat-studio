package com.vibetoon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Спринт 67: проводка (текстом исходников) там, где UI/ViewModel не собираются в unit-тестах. Поведение - в
 * Sprint67HardeningTest (CurveHit, CellNames, SceneMath.playStart/clampTo, TextureBudget для 32 бит).
 */
class Sprint67HardeningWiringTest {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun text(path: String) = file(path).readText()
    private val vm by lazy { text("src/main/java/com/vibetoon/ui/MainViewModel.kt") }
    private val editor by lazy { text("src/main/java/com/vibetoon/ui/timeline/CurveEditor.kt") }
    private val tut by lazy { text("src/main/java/com/vibetoon/ui/projects/TutorialsScreen.kt") }

    private fun body(src: String, start: String, end: String = "\n    }\n"): String {
        val i = src.indexOf(start)
        assertTrue("нет: $start", i >= 0)
        val s = src.substring(i)
        return s.substring(0, s.indexOf(end).let { if (it < 0) s.length else it })
    }

    /** Один обработчик жеста: цель выбирается один раз CurveHit.pick и держится до отпускания. */
    @Test fun curveEditorLocksOneTargetPerGesture() {
        assertFalse("прежние раздельные детекторы тапа и перетаскивания", editor.contains("detectDragGestures(") || editor.contains("detectTapGestures("))
        assertEquals("один обработчик на холсте графика", 1, Regex("""awaitEachGesture \{""").findAll(editor).count())
        assertTrue(editor.contains("val hit = CurveHit.pick("))
        assertTrue(editor.contains("val updated = CurveHit.drag(mine, hit, gx(p.x), gy(p.y), linkHandles)"))   // 0.7.5: связанные усики
        // сдвиг от точки захвата (без прыжка), жест прерывается, если кривую заменили (пресет, вставка, Undo)
        assertTrue(editor.contains("val grab = down.position - Offset(px(at.first), py(at.second))"))
        assertTrue(editor.contains("if (curve !== mine) break"))
        // удаление - только долгое нажатие без движения И отпускание; тот же узел, что взят касанием
        val longPress = body(editor, "if (phase == G_LONG) {", "if (phase == G_UP) {")
        assertTrue(longPress.contains("if (!ch.pressed) { r = G_LONG; break }"))
        assertTrue(longPress.contains("i == hit.index"))
        assertTrue(editor.contains("private const val CORE_DP = 12f"))
    }

    /** «Дублировать» не портит буфер обмена ключей; смешанная вставка проверяется целиком до записи. */
    @Test fun keyClipboardEdgeCases() {
        val dup = body(vm, "fun duplicateSelectedKeys()")
        assertTrue(dup.contains("val savedClip = keyClip; val savedTime = timeKeyClip; val savedHas = _hasKeyClip.value"))
        assertTrue(dup.contains("} finally {") && dup.contains("keyClip = savedClip; timeKeyClip = savedTime; _hasKeyClip.value = savedHas"))
        val paste = body(vm, "private fun pasteKeysAt(cur: Int)", "\n    // ----")
        val plan = paste.indexOf("val timePlan = planTimeKeyPaste(cur) ?: run")
        val cp = paste.lastIndexOf("checkpoint(\"keypaste\", force = true)")
        assertTrue("план ключей времени до записи Undo и ключей", plan in 0 until cp)
        assertFalse("прежняя вставка ключей времени после записи", paste.contains("pasteTimeKeysAt(cur)?.let { picked += it }"))
    }

    /** Имена рисунков: не совпадают с файлами на диске и с выданными идущим записям. */
    @Test fun newDrawingNamesUseCellNames() {
        val f = body(vm, "private fun newCellName(m: MediaItem): String")
        assertTrue(f.contains("com.vibetoon.domain.project.CellNames.next(m.id, m.cells"))
        assertTrue(f.contains("n in cellNamesInFlight || (pid != null && projects.fileOf(pid, \"assets/\$n\").exists())"))
        assertFalse(vm.contains("while (m.cells.any { it.file.endsWith(\"m\${m.id}_c\$k.png\") }) k++"))
        // прерванная запись не оставляет файл
        assertEquals(2, Regex("""withContext\(Dispatchers\.IO\) \{ projects\.mediaFile\(pid, name\)\.delete\(\) \}""").findAll(vm).count())
    }

    @Test fun scenePlaybackStartAndClamp() {
        val play = body(vm, "    fun play() {")
        assertTrue(play.contains("com.vibetoon.domain.anim.SceneMath.clampTo(it, settings.durationFrames)"))
        assertTrue(play.contains("scene != null -> com.vibetoon.domain.anim.SceneMath.playStart(_frame.value, scene, looping)"))
    }

    @Test fun textureBudgetKnowsProcessBitness() {
        assertTrue(text("src/main/java/com/vibetoon/render/VtGLSurfaceView.kt")
            .contains("TextureBudget.compute(mi.totalMem, mi.availMem, am.isLowRamDevice, maxTex, android.os.Process.is64Bit())"))
    }

    /** Обучение: шаги про копирование ключей и графики - в туре и отдельным уроком. */
    @Test fun tutorialsTeachKeyClipboardAndGraphs() {
        val tour = tut.substring(tut.indexOf("\"Обзор приложения\""), tut.indexOf("\"Ключи и графики\", \"Копировать"))
        val step = tour.substring(tour.indexOf("TutorialStep(\"Ключи: копировать, вставить, график\""))
        for (s in listOf("«Копировать»", "«Вырезать»", "«Вставить»", "«Дублировать»", "«Кривые (Easing)»", "кадра плейхеда"))
            assertTrue("тур: $s", step.substringBefore("TutorialStep(\"Покадровая анимация\"").contains(s))
        val lesson = tut.substring(tut.indexOf("\"Ключи и графики\", \"Копировать"), tut.indexOf("\"Покадровая анимация\", \"Рисунки"))
        assertTrue(lesson.contains("lesson = true"))
        for (s in listOf("«Выделение ключей рамкой»", "«Вырезать»", "самый ранний ключ встанет на кадр плейхеда", "Вставка на другой слой",
            "трансформация", "не переносятся", "«Дублировать»", "Скопированное раньше при этом остаётся", "«Кривые (Easing)»", "«Пресеты»",
            "«Кривая ключа»", "«График…»", "«Общая кривая»", "красный усик (In)", "синий (Out)", "соседние точки не сдвигаются",
            "Двойной тап по линии", "без движения", "«Копировать кривую»", "«Мои кривые»"))
            assertTrue("урок: $s", lesson.contains(s))
        // цели подсказок: кнопки строки ключей подсвечиваются в редакторе
        val tl = text("src/main/java/com/vibetoon/ui/timeline/TimelinePanel.kt")
        for (id in listOf("keys:copy", "keys:duplicate", "keys:copycurve")) {
            assertTrue(tl.contains("coachTarget(\"$id\")"))
            assertTrue(lesson.contains("coach = \"$id\""))
        }
    }
}
