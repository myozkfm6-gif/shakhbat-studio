package com.vibetoon

import com.vibetoon.domain.model.LayerProps
import com.vibetoon.domain.paint.BrushTexture
import com.vibetoon.domain.paint.TextureThumb
import com.vibetoon.domain.project.ProjectArchive
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import com.vibetoon.domain.tutorial.CoachMenuTargets
import com.vibetoon.domain.ui.CleanLayersSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.4.6: финальный проход перед публикацией - новый урок «Векторы» (урок сам выбирает векторный слой и включает кисть
 * или перо, кнопки подсвечиваются), градиент на панели кисти в уроке «Рисование», имя слоя в уроке о слоях, шаг тура
 * о рисовании и чистом холсте; миниатюры текстур кисти без полноразмерных картинок; имена и наложение слоёв в .tsproj.
 */
class Release046Test {
    private fun root(): File = listOf(File("src/main/java/com/vibetoon"), File("app/src/main/java/com/vibetoon")).first { it.isDirectory }
    private fun kt(path: String) = File(root(), path).readText()
    private fun i18n(name: String): File = listOf(File("../tools/i18n/$name"), File("tools/i18n/$name")).first { it.isFile }
    private fun pairs(vararg names: String): Map<String, String> {
        val out = HashMap<String, String>()
        for (n in names) for (l in i18n(n).readLines()) if ('|' in l) out.putIfAbsent(l.substringBefore('|'), l.substringAfter('|'))
        return out
    }

    private val tutorials by lazy { kt("ui/projects/TutorialsScreen.kt").let { it.substring(it.indexOf("val TUTORIALS"), it.indexOf("/** Ряд карточек")) } }
    private fun lesson(title: String): String {
        val starts = Regex("""Tutorial\(\s*"([^"]+)"""").findAll(tutorials).toList()
        val i = starts.indexOfFirst { it.groupValues[1] == title }
        assertTrue("урок «$title»", i >= 0)
        return tutorials.substring(starts[i].range.first, starts.getOrNull(i + 1)?.range?.first ?: tutorials.length)
    }
    private class Step(val title: String, val text: String, val plates: List<Pair<String, String?>>)
    private fun steps(block: String): List<Step> {
        val ms = Regex("""TutorialStep\("([^"]+)",\s*"((?:[^"\\]|\\.)*)"""").findAll(block).toList()
        return ms.mapIndexed { i, m ->
            val part = block.substring(m.range.first, ms.getOrNull(i + 1)?.range?.first ?: block.length)
            val plates = Regex("""UiButton\([^,]+, "([^"]+)", "([^"]*)"([^)]*)\)""").findAll(part).map { b ->
                b.groupValues[1] to Regex("""coach = "([^"]+)"""").find(b.groupValues[3])?.groupValues?.get(1)
            }.toList()
            Step(m.groupValues[1], m.groupValues[2], plates)
        }
    }

    // ---------- урок «Векторы»: структура и подсветка ----------

    @Test fun vectorToolIsChosenByStepTargetsPenFirst() {
        assertNull(CoachMenuTargets.vectorToolFor(null))
        assertNull(CoachMenuTargets.vectorToolFor(listOf("Добавить слой", "Слои")))
        assertEquals(CoachMenuTargets.VectorTool.BRUSH, CoachMenuTargets.vectorToolFor(listOf("Кисть", "vec:kind", "vec:fill")))
        assertEquals(CoachMenuTargets.VectorTool.BRUSH, CoachMenuTargets.vectorToolFor(listOf("vec:clear")))
        assertEquals(CoachMenuTargets.VectorTool.PEN, CoachMenuTargets.vectorToolFor(listOf("Путь", "vec:pen")))
        // перо важнее кисти: на шаге с обеими целями включается перо
        assertEquals(CoachMenuTargets.VectorTool.PEN, CoachMenuTargets.vectorToolFor(listOf("vec:shapes", "vec:bool")))
        assertTrue(CoachMenuTargets.VECTOR_BRUSH.intersect(CoachMenuTargets.VECTOR_PEN.toSet()).isEmpty())
        assertTrue(CoachMenuTargets.VECTOR_BRUSH.all { it.startsWith("vec:") } && CoachMenuTargets.VECTOR_PEN.all { it.startsWith("vec:") })
    }

    @Test fun everyVectorTargetIsRegisteredInTheEditor() {
        val shell = kt("ui/shell/EditorShell.kt")
        for (id in CoachMenuTargets.VECTOR_BRUSH + CoachMenuTargets.VECTOR_PEN)
            assertEquals("цель $id - ровно одна", 1, Regex(Regex.escape("coachTarget(\"$id\")")).findAll(shell).count())
        // кисть векторного слоя - в PaintToolRow, перо - в RasterToolRow
        val paintRow = shell.substring(shell.indexOf("private fun PaintToolRow("), shell.indexOf("\n}\n", shell.indexOf("private fun PaintToolRow(")))
        for (id in CoachMenuTargets.VECTOR_BRUSH) assertTrue(id, paintRow.contains("coachTarget(\"$id\")"))
        val rasterRow = shell.substring(shell.indexOf("private fun RasterToolRow("), shell.indexOf("\n}\n", shell.indexOf("private fun RasterToolRow(")))
        for (id in CoachMenuTargets.VECTOR_PEN) assertTrue(id, rasterRow.contains("coachTarget(\"$id\")"))
        // урок сам выбирает или создаёт векторный слой и включает инструмент
        assertTrue(shell.contains("CoachMenuTargets.vectorToolFor(brushCoach)"))
        assertTrue(shell.contains("vm.coachVectorLayer()"))
        val vm = kt("ui/MainViewModel.kt")
        val body = vm.substring(vm.indexOf("fun coachVectorLayer()")).let { it.substring(0, it.indexOf("\n    }\n")) }
        assertTrue(body.contains("selectedVectorId() != null"))
        assertTrue("заблокированный слой не выбирается", body.contains("!isLockedId(it.id)"))
        assertTrue("второй слой не создаётся, пока первый в пути", body.contains("coachVectorAddedAt"))
    }

    @Test fun vectorLessonCoversCreateDrawEditAndExport() {
        val blk = lesson("Векторы")
        assertTrue(blk.contains("DiagramKind.VECTOR"))
        assertTrue(blk.contains("lesson = true"))
        assertFalse(blk.contains("tour = true"))
        val st = steps(blk)
        assertTrue("шагов: ${st.size}", st.size >= 8)
        val coaches = st.flatMap { s -> s.plates.mapNotNull { it.second } }.toSet()
        // каждая цель кисти и пера показана хотя бы на одном шаге
        for (id in CoachMenuTargets.VECTOR_BRUSH + CoachMenuTargets.VECTOR_PEN) assertTrue("нет шага с $id", id in coaches)
        // первый шаг - создание слоя (⊕ → «Векторный»), последний - SVG из меню «Действия»
        assertTrue(st.first().plates.any { it.first == "Векторный" })
        assertEquals("SVG в текущий проект (векторные слои)", st.last().plates.first().first)   // главная цель - урок раскрывает меню «Действия»
        assertTrue(CoachMenuTargets.inActionsMenu("SVG в текущий проект (векторные слои)"))
        // шаги про кисть и перо включают нужный инструмент
        for (s in st) {
            val ids = s.plates.map { it.second ?: it.first }
            val tool = CoachMenuTargets.vectorToolFor(ids)
            if (ids.any { it in CoachMenuTargets.VECTOR_PEN }) assertEquals(s.title, CoachMenuTargets.VectorTool.PEN, tool)
            else if (ids.any { it in CoachMenuTargets.VECTOR_BRUSH }) assertEquals(s.title, CoachMenuTargets.VectorTool.BRUSH, tool)
            assertTrue("${s.title}: ${s.text.length}", s.text.length <= 380)
        }
    }

    @Test fun vectorLessonNamesOnlyRealButtonsOfTheSameStep() {
        val src = root().walkTopDown().filter { it.isFile && it.extension == "kt" && !it.path.replace('\\', '/').contains("/ui/i18n/") }
            .joinToString("\n") { it.readText() }.replace(tutorials, "")
        for (s in steps(lesson("Векторы"))) {
            val labels = s.plates.map { it.first }.toSet()
            for (q in Regex("«([^»]+)»").findAll(s.text).map { it.groupValues[1] }) {
                assertTrue("${s.title}: «$q» - подпись из интерфейса", src.contains("\"$q\"") || src.contains("Text(\"$q\""))
            }
            // кнопки панели вектора, названные в тексте, - плашки этого шага
            for (b in listOf("Путь", "Заливка", "Фигуры", "Убрать последнюю", "Цвет/толщина", "Сгладить узел", "Удалить узел",
                "Объединить", "Наклон/искажение фигуры", "Все фигуры слоя", "Векторный", "Кисть", "Действия", "◆ Add Key"))
                if (s.text.contains("«$b»")) assertTrue("${s.title}: «$b» без плашки", b in labels)
        }
    }

    // ---------- «Рисование»: градиент на панели кисти; тур; слои ----------

    @Test fun drawingLessonShowsBrushBarGradientAndTurnsItOn() {
        val st = steps(lesson("Рисование"))
        val g = st.first { s -> s.plates.any { it.second == "paint:gradient" } }
        assertTrue(g.plates.any { it.second == "paint:gradientopts" })
        for (w in listOf("«Градиент»", "«Линейный»", "«Радиальный»", "«Стирающий»")) assertTrue(w, g.text.contains(w))
        assertTrue(CoachMenuTargets.needsPaintGradient(g.plates.map { it.second ?: it.first }))
        assertTrue(CoachMenuTargets.needsPaintRow(listOf("paint:gradient")))
        assertFalse(CoachMenuTargets.needsPaintGradient(listOf("paint:gradient")))   // строка настроек - только на её шаге
        assertFalse(CoachMenuTargets.needsPaintGradient(null))
        val row = kt("ui/shell/EditorShell.kt").let { it.substring(it.indexOf("private fun PaintToolRow("), it.indexOf("\n}\n", it.indexOf("private fun PaintToolRow("))) }
        assertTrue(row.contains("coachTarget(\"paint:gradient\")") && row.contains("coachTarget(\"paint:gradientopts\")"))
        // setPaintTool сбрасывает градиент - урок включает градиент после выбора кисти
        val shell = kt("ui/shell/EditorShell.kt")
        assertTrue(shell.contains("vm.setPaintTool(MainViewModel.PaintTool.BRUSH); vm.toggleGradient()"))
        // последний шаг ведёт в урок «Векторы»
        assertTrue(st.last().text.contains("„Векторы“"))
    }

    @Test fun tourMentionsDrawingSelectionMaskAndCleanCanvas() {
        val blk = lesson("Обзор приложения")
        val s = steps(blk).first { it.title == "Рисование и чистый холст" }
        assertTrue(s.text.contains("выделение"))
        assertTrue(s.plates.map { it.first }.containsAll(listOf("Кисть", "Полный экран")))
        assertEquals(1, Regex("tour = true").findAll(tutorials).count())
        assertTrue(blk.contains("TutorialStep(\"Покадровая анимация\""))
    }

    @Test fun layersLessonExplainsRenameAndUndo() {
        val s = steps(lesson("Слои и группы")).first { it.title == "Имя слоя" }
        assertTrue(s.text.contains("«Переименовать»") && s.text.contains("«Отменить»"))
        assertTrue(s.plates.map { it.first }.containsAll(listOf("Слои", "Переименовать", "Отменить")))
        assertTrue(steps(lesson("Типы слоёв и слой Камера")).any { it.text.contains("„Векторы“") })
    }

    @Test fun newLessonTextIsTranslatedToEnglishAndChinese() {
        val en = pairs("pairs.py", "pairs2.py")
        val zh = pairs("pairs_zh.py")
        val cyr = Regex("[А-Яа-яЁё]")
        val strings = ArrayList<String>()
        val blk = lesson("Векторы")
        strings += Regex("\"([^\"\\n]*)\"").findAll(blk).map { it.groupValues[1] }.filter { cyr.containsMatchIn(it) }
        for (t in listOf("Рисование", "Обзор приложения", "Слои и группы"))
            for (s in steps(lesson(t))) if (s.title in setOf("Градиент на панели кисти", "Рисование и чистый холст", "Имя слоя")) strings += listOf(s.title, s.text)
        assertTrue(strings.size >= 40)
        for (ru in strings.toSet()) {
            val e = en[ru]
            assertNotNull("EN: $ru", e)
            assertFalse("EN без кириллицы: $e", cyr.containsMatchIn(e!!))
            val z = zh[e]
            assertNotNull("zh: $e", z)
            assertFalse("zh без кириллицы: $z", cyr.containsMatchIn(z!!))
        }
        // EN-текст шага называет кнопки так же, как EN-подписи плашек
        for (s in steps(blk)) for ((label, _) in s.plates) {
            val el = en[label] ?: continue
            if (s.text.contains("«$label»")) assertTrue("${s.title}: “$el”", en.getValue(s.text).contains("“$el”"))
        }
    }

    // ---------- оптимизация: миниатюры текстур, ключи remember ----------

    @Test fun textureThumbIsSmallAndKeepsTheShape() {
        val w = 1024; val h = 512
        val gray = ByteArray(w * h) { i -> if ((i % w) < w / 2) 255.toByte() else 0 }
        val t = TextureThumb.alpha(gray, w, h)!!
        assertTrue(t.w <= TextureThumb.MAX && t.h <= TextureThumb.MAX)
        assertEquals(t.w * t.h, t.argb.size)
        assertEquals(255, t.argb[0] ushr 24)                // левая половина - краска
        assertEquals(0, t.argb[t.w - 1] ushr 24)            // правая - пусто
        assertTrue("миниатюра в сотни раз меньше: ${t.argb.size}", t.argb.size * 50 < w * h)
        // маленькая текстура не увеличивается и не теряет пикселей
        val small = TextureThumb.alpha(ByteArray(16) { (it * 16).toByte() }, 4, 4)!!
        assertEquals(4, small.w); assertEquals(4, small.h); assertEquals(0xF0, small.argb[15] ushr 24)
        // неполный край усредняется по своей площади
        val odd = TextureThumb.alpha(ByteArray(97 * 3) { 200.toByte() }, 97, 3, max = 48)!!
        assertTrue(odd.argb.all { (it ushr 24) == 200 })
        assertNull(TextureThumb.alpha(ByteArray(3), 2, 2))
        assertNull(TextureThumb.alpha(ByteArray(0), 0, 0))
        assertTrue(kt("ui/shell/BrushStudioDialog.kt").contains("TextureThumb.alpha(t.gray, t.w, t.h)"))
    }

    @Test fun brushTextureEqualityShortCircuitsAndHashIsStable() {
        val g = ByteArray(64 * 64) { (it % 251).toByte() }
        val a = BrushTexture(64, 64, g)
        val b = BrushTexture(64, 64, g.copyOf())
        assertTrue(a == a); assertTrue(a == b); assertEquals(a.hashCode(), b.hashCode())
        assertEquals(a.hashCode(), a.hashCode())
        val c = BrushTexture(64, 64, g.copyOf().also { it[100] = 7 })
        assertFalse(a == c)
        assertFalse(a == BrushTexture(32, 128, g.copyOf()))
        assertEquals(setOf(a), setOf(b))
    }

    // ---------- экспорт / импорт: имена и наложение слоёв после правок ----------

    @Test fun renamedLayersAndBlendModesSurviveTsprojImport() {
        val meta = ProjectMeta("p", "Сцена", 1920, 1080)
        val long = "Тень «лицо» \"глаза\" / 影子 🎨 ".repeat(6)
        val names = mapOf(1 to CleanLayersSpec.renamed("  Контур\nлица  ", null)!!, 2 to CleanLayersSpec.renamed(long, null)!!, 3 to "Фон")
        assertEquals("Контур лица", names[1])
        assertTrue(names.getValue(2).length <= CleanLayersSpec.MAX_NAME)
        val props = mapOf(
            1 to LayerProps(0.7f, "mul ", alphaLock = true, name = names[1]),
            2 to LayerProps(1f, "scrn", clip = true, name = names[2]),
            3 to LayerProps(0.5f, "over", locked = true, visible = false, name = names[3])
        ).mapValues { it.value.normalized() }
        val json = ProjectJson.encode(ProjectData(meta, layerProps = props))
        val back = ProjectArchive.prepareJson(json, "new-id", 1L, listOf("Другой")) { true }.data.layerProps
        for ((id, p) in props) {
            val q = back.getValue(id)
            assertEquals(p.name, q.name); assertEquals(p.blend, q.blend)
            assertEquals(p.opacity, q.opacity, 1e-6f); assertEquals(p.alphaLock, q.alphaLock); assertEquals(p.clip, q.clip)
            assertEquals(p.locked, q.locked); assertEquals(p.visible, q.visible)
        }
        // повторное сохранение после импорта ничего не меняет
        val again = ProjectJson.decode(ProjectJson.encode(ProjectData(meta, layerProps = back))).getOrThrow().layerProps
        assertEquals(props.mapValues { it.value.name to it.value.blend }, again.mapValues { it.value.name to it.value.blend })
    }
}
