package com.vibetoon

import com.vibetoon.domain.anim.Curve
import com.vibetoon.domain.anim.EasingType
import com.vibetoon.domain.anim.PadColors
import com.vibetoon.domain.anim.PadDock
import com.vibetoon.domain.anim.PadEase
import com.vibetoon.domain.anim.PadKeyEdit
import com.vibetoon.domain.anim.PadKeyRef
import com.vibetoon.domain.anim.PadOpen
import com.vibetoon.domain.anim.PadPreset
import com.vibetoon.domain.anim.PadSlider
import com.vibetoon.domain.anim.PadTimeline
import com.vibetoon.domain.anim.PadTlRow
import com.vibetoon.domain.anim.PadTlRows
import com.vibetoon.domain.anim.ParamFolder
import com.vibetoon.domain.anim.ParamPad
import com.vibetoon.domain.anim.ParamPadMath
import com.vibetoon.domain.project.ParamPadJson
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * 0.8.15 (Бета): ключи 2D-контроллеров как обычные ключи (по скриншотам «Глаз» Eyeball X/Y и «Рот», ползунок Live2D).
 * 1. Случайный ключ глаза выделяется на таймлайне и удаляется; «+◆»/«◆ Кадр» ставит ключ с ТЕКУЩЕЙ позицией точки
 *    (глаз «вверх» не сбрасывается в центр).
 * 2. Выделение (одно и несколько), перенос по кадрам, переходы (Плавно, Линейно, Hold, разгон/торможение, своя кривая).
 * 3. Таймлайн: группа «2D» со строками контроллеров/папок/осей, ключи цвета метки контроллера; группа костей.
 * 4. Ползунок Live2D с центром, первый ключ без деформации сетки, переименование осей и контроллеров.
 * 5. Несколько открытых контроллеров (2 телефон / 3 планшет), папки с цветной меткой, окно у края и в шапку.
 * 6. Диагональ «вверх + вправо» доходит до угла (три ключа ячейки - параллелограмм), без скачков на границах ячеек.
 */
class Release0815Test {
    private fun file(path: String): File = File(path).takeIf { it.exists() } ?: File("../$path").takeIf { it.exists() } ?: File("app/$path")
    private fun kt(path: String) = file("src/main/java/com/vibetoon/$path").readText()
    private fun doc(path: String): String = (File("../docs/$path").takeIf { it.exists() } ?: File("docs/$path")).readText()

    private fun eye(id: Int = 1) = PadPreset.EYEBALL.create(id, "Глаз", listOf(10)).copy(color = PadColors.forPreset(PadPreset.EYEBALL))
    private fun mouth(id: Int = 2) = PadPreset.MOUTH.create(id, "Рот", listOf(11)).copy(color = PadColors.forPreset(PadPreset.MOUTH))

    // ================================================================ 1. ключ глаза: позиция сохраняется, лишний ключ удаляется

    @Test fun keyNowKeepsCurrentPositionAndNeverRemovesKey() {
        // ключи: центр на 0 и 40; на кадре 20 глаз подняли (перетаскивание точки ставит автоключ, как padDrag)
        var p = eye()
        p = p.copy(x = p.x.withKey(0, .5f).withKey(40, .5f), y = p.y.withKey(0, .5f).withKey(40, .5f))
        p = p.copy(y = p.y.withKey(20, 1f))
        // «+◆» на том же кадре: ключ остаётся «вверху», не возвращается в центр
        val k = PadKeyEdit.keyNow(p, 20)
        assertEquals(1f, k.y.valueAt(20f), 0f)
        assertEquals(.5f, k.x.valueAt(20f), 1e-6f)
        assertNotNull(k.x.keyAt(20)); assertNotNull(k.y.keyAt(20))
        // повтор «+◆» ничего не снимает (раньше второе нажатие убирало автоключ - глаз падал в центр)
        assertEquals(k, PadKeyEdit.keyNow(k, 20))
        assertNotNull(PadKeyEdit.keyNow(k, 20).y.keyAt(20))
        // без ключей: значение оси (поставленная точка) записывается в первый ключ
        val free = eye().let { it.copy(y = it.y.copy(value = .9f)) }
        val first = PadKeyEdit.keyNow(free, 12)
        assertEquals(.9f, first.y.keyAt(12)!!.value, 1e-6f)
        assertEquals(.5f, first.x.keyAt(12)!!.value, 1e-6f)
        // одна ось (строка оси на таймлайне): вторая не трогается
        val onlyY = PadKeyEdit.keyNow(free, 12, axis = 1)
        assertNull(onlyY.x.keyAt(12)); assertNotNull(onlyY.y.keyAt(12))
        // ползунок без оси Y - ключ только на X
        val s = PadPreset.SLIDER.create(3, "Param", listOf(1)).let { it.copy(x = it.x.copy(value = .3f)) }
        val sk = PadKeyEdit.keyNow(s, 5)
        assertEquals(.3f, sk.x.keyAt(5)!!.value, 1e-6f); assertTrue(sk.y.keys.isEmpty())
    }

    @Test fun accidentalKeyIsSelectedAndDeletedWithoutJump() {
        var p = eye()
        p = p.copy(x = p.x.withKey(0, .5f).withKey(10, 1f).withKey(30, .5f), y = p.y.withKey(0, .5f).withKey(10, .8f).withKey(30, .5f))
        val pads = listOf(p, mouth())
        // строка контроллера - обе оси; строка оси - одна
        val both = PadKeyEdit.refsAt(pads, p.id, 10)
        assertEquals(setOf(PadKeyRef(p.id, 0, 10), PadKeyRef(p.id, 1, 10)), both)
        assertEquals(setOf(PadKeyRef(p.id, 1, 10)), PadKeyEdit.refsAt(pads, p.id, 10, axis = 1))
        assertTrue(PadKeyEdit.refsAt(pads, p.id, 11).isEmpty())
        // удалить случайный ключ на 10: остальные на месте, кадр 10 теперь между 0 и 30
        val del = PadKeyEdit.delete(pads, both, 10)
        val q = del.first { it.id == p.id }
        assertNull(q.x.keyAt(10)); assertNull(q.y.keyAt(10))
        assertEquals(listOf(0, 30), q.x.keys.map { it.frame })
        assertEquals(.5f, q.x.valueAt(10f), 1e-5f)
        assertSame(pads[1], del[1])  // другой контроллер - тот же объект
        // удаление последнего ключа оси: точка на плейхеде остаётся там, где была
        val one = eye().let { it.copy(y = it.y.withKey(4, .9f)) }
        val gone = PadKeyEdit.delete(listOf(one), setOf(PadKeyRef(one.id, 1, 4)), 4).single()
        assertTrue(gone.y.keys.isEmpty()); assertEquals(.9f, gone.y.valueAt(4f), 1e-6f)
        // нечего удалять - тот же список (без лишней записи Undo)
        assertSame(pads, PadKeyEdit.delete(pads, setOf(PadKeyRef(p.id, 0, 99)), 0))
        assertSame(pads, PadKeyEdit.delete(pads, emptySet(), 0))
        // выделение после удаления/Undo не указывает в пустоту
        assertEquals(setOf(PadKeyRef(p.id, 0, 0)), PadKeyEdit.prune(del, setOf(PadKeyRef(p.id, 0, 0), PadKeyRef(p.id, 0, 10))))
    }

    // ================================================================ 2. выделение, перенос, переходы

    @Test fun tapSelectsSingleAndMultipleKeys() {
        val a = setOf(PadKeyRef(1, 0, 5), PadKeyRef(1, 1, 5))
        val b = setOf(PadKeyRef(2, 0, 9))
        assertEquals(a, PadKeyEdit.tap(emptySet(), a, additive = false))
        assertEquals(b, PadKeyEdit.tap(a, b, additive = false))                 // обычный тап - только новый
        assertTrue(PadKeyEdit.tap(a, a, additive = false).isEmpty())           // повтор - снять
        assertEquals(a + b, PadKeyEdit.tap(a, b, additive = true))              // «Несколько» - добавить
        assertEquals(b, PadKeyEdit.tap(a + b, a, additive = true))              // и снять
        assertTrue(PadKeyEdit.tap(a, emptySet(), additive = false).isEmpty())  // мимо - снять всё
        assertEquals(a, PadKeyEdit.tap(a, emptySet(), additive = true))
        // «Все ключи контроллера»
        var p = eye(); p = p.copy(x = p.x.withKey(0, 0f).withKey(8, 1f), y = p.y.withKey(8, 1f))
        assertEquals(3, PadKeyEdit.allOf(p).size)
        assertEquals(setOf(PadKeyRef(p.id, 1, 8)), PadKeyEdit.allOf(p, axis = 1))
    }

    @Test fun moveSelectedKeysClampsReplacesAndFollowsSelection() {
        var p = eye()
        p = p.copy(x = p.x.withKey(0, .5f).withKey(10, 1f).withKey(20, 0f), y = p.y.withKey(10, .9f))
        val pads = listOf(p)
        val sel = PadKeyEdit.refsAt(pads, p.id, 10)
        val (moved, nsel) = PadKeyEdit.move(pads, sel, 5, 47)!!
        val q = moved.single()
        assertEquals(listOf(0, 15, 20), q.x.keys.map { it.frame })
        assertEquals(1f, q.x.keyAt(15)!!.value, 0f); assertEquals(.9f, q.y.keyAt(15)!!.value, 0f)
        assertEquals(setOf(PadKeyRef(p.id, 0, 15), PadKeyRef(p.id, 1, 15)), nsel)
        // на занятый кадр: невыделенный ключ заменяется перенесённым
        val (over, _) = PadKeyEdit.move(pads, sel, 10, 47)!!
        assertEquals(listOf(0, 20), over.single().x.keys.map { it.frame }); assertEquals(1f, over.single().x.keyAt(20)!!.value, 0f)
        // за края таймлайна не уходит
        val (left, lsel) = PadKeyEdit.move(pads, sel, -50, 47)!!
        assertEquals(0, lsel.first().frame); assertEquals(1f, left.single().x.keyAt(0)!!.value, 0f)
        val (right, rsel) = PadKeyEdit.move(pads, sel, 500, 47)!!
        assertEquals(47, rsel.first().frame); assertNotNull(right.single().y.keyAt(47))
        // несколько контроллеров разом
        val m = mouth().let { it.copy(x = it.x.withKey(10, 0f)) }
        val (two, tsel) = PadKeyEdit.move(listOf(p, m), sel + PadKeyRef(m.id, 0, 10), 2, 47)!!
        assertNotNull(two[1].x.keyAt(12)); assertEquals(3, tsel.size)
        // нет сдвига - null (без записи Undo)
        assertNull(PadKeyEdit.move(pads, sel, 0, 47))
        assertNull(PadKeyEdit.move(pads, emptySet(), 3, 47))
    }

    @Test fun easesInterpolateLikeRegularKeysAndStayInAxisRange() {
        var p = eye()
        p = p.copy(x = p.x.withKey(0, 0f).withKey(20, 1f), y = p.y.withKey(0, 0f).withKey(20, 1f))
        val pads = listOf(p)
        val k0 = PadKeyEdit.refsAt(pads, p.id, 0)
        fun x(ease: Int, f: Float, curve: List<Float>? = null) = PadKeyEdit.setEase(pads, k0, ease, curve).single().x.valueAt(f)
        // по умолчанию - прежняя плавная (старые проекты как раньше)
        assertEquals(PadEase.SMOOTH, p.x.keyAt(0)!!.ease)
        assertEquals(.5f, x(PadEase.LINEAR, 10f), 1e-5f)
        assertEquals(.25f, x(PadEase.LINEAR, 5f), 1e-5f)
        assertEquals(0f, x(PadEase.HOLD, 19.9f), 0f); assertEquals(1f, x(PadEase.HOLD, 20f), 0f)
        assertTrue(x(PadEase.EASE_IN, 5f) < .25f)
        assertTrue(x(PadEase.EASE_OUT, 5f) > .25f)
        assertEquals(.5f, x(PadEase.EASE_IN_OUT, 10f), .02f)
        // своя кривая из «График…»: перелёт зажимается в пределы оси, обе оси считаются одинаково
        val custom = Curve.of(EasingType.EASE_OUT).toList()
        val c = PadKeyEdit.setEase(pads, k0, PadEase.CUSTOM, custom).single()
        assertEquals(c.x.valueAt(7f), c.y.valueAt(7f), 1e-6f)
        assertEquals(EasingType.EASE_OUT.apply(.35f), c.x.valueAt(7f), .02f)
        for (f in 0..20) { val v = c.x.valueAt(f.toFloat()); assertTrue(v in 0f..1f) }
        assertEquals(PadEase.CUSTOM, PadKeyEdit.commonEase(listOf(c), k0))
        assertEquals(custom, PadKeyEdit.firstKey(listOf(c), k0)!!.curve)
        // разные переходы - -1; кривая не у CUSTOM не хранится
        val mixed = PadKeyEdit.setEase(pads, setOf(PadKeyRef(p.id, 0, 0)), PadEase.LINEAR)
        assertEquals(-1, PadKeyEdit.commonEase(mixed, k0))
        assertNull(PadKeyEdit.setEase(pads, k0, PadEase.LINEAR, custom).single().x.keyAt(0)!!.curve)
        // перезапись значения ключа сохраняет переход
        val lin = PadKeyEdit.setEase(pads, k0, PadEase.LINEAR).single()
        assertEquals(PadEase.LINEAR, lin.x.withKey(0, .2f).keyAt(0)!!.ease)
        assertSame(pads, PadKeyEdit.setEase(pads, k0, 42))
        // заголовки переходов переводятся по русскому ключу
        val table = kt("ui/i18n/I18nTable.kt")
        for (e in PadEase.SMOOTH..PadEase.CUSTOM) if (PadEase.title(e) != "Hold") assertTrue(PadEase.title(e), table.contains("\"" + PadEase.title(e) + "\""))
    }

    // ================================================================ 6. диагональ и непрерывность

    @Test fun diagonalReachesTheCornerWithThreeKeysAndStaysContinuous() {
        // глаз 3 x 3: ключи в центре, «вправо» и «вверх» (крест) - угол «вверх + вправо» без своего ключа
        val nx = 3; val ny = 3
        val keyed = BooleanArray(9); keyed[4] = true; keyed[5] = true; keyed[7] = true
        val dx = floatArrayOf(0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f)
        val dy = floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
        val w = FloatArray(9)
        fun look(u: Float, v: Float): Pair<Float, Float> {
            assertTrue(ParamPadMath.weights(nx, ny, keyed, u, v, w))
            assertEquals(1f, w.sum(), 1e-5f)
            var sx = 0f; var sy = 0f
            for (i in 0 until 9) { sx += w[i] * dx[i]; sy += w[i] * dy[i] }
            return sx to sy
        }
        // угол - полный сдвиг по обеим осям (раньше зрачок по диагонали не доходил)
        look(1f, 1f).let { assertEquals(1f, it.first, 1e-5f); assertEquals(1f, it.second, 1e-5f) }
        look(.75f, .75f).let { assertEquals(.5f, it.first, 1e-5f); assertEquals(.5f, it.second, 1e-5f) }
        // на осях - как раньше
        look(1f, .5f).let { assertEquals(1f, it.first, 1e-5f); assertEquals(0f, it.second, 1e-5f) }
        look(.5f, 1f).let { assertEquals(0f, it.first, 1e-5f); assertEquals(1f, it.second, 1e-5f) }
        // плотный обход: соседние точки близки (нет скачков на границах ячеек с тремя и двумя ключами)
        val n = 32
        for (i in 0..n) for (j in 0..n) {
            val a = look(i / n.toFloat(), j / n.toFloat())
            if (i < n) { val b = look((i + 1) / n.toFloat(), j / n.toFloat()); assertTrue("x $i,$j", abs(a.first - b.first) + abs(a.second - b.second) <= 4.5f / n) }
            if (j < n) { val b = look(i / n.toFloat(), (j + 1) / n.toFloat()); assertTrue("y $i,$j", abs(a.first - b.first) + abs(a.second - b.second) <= 4.5f / n) }
        }
        // все четыре угла с ключами - билинейно, веса неотрицательны
        val full = BooleanArray(9) { true }
        assertTrue(ParamPadMath.weights(nx, ny, full, .8f, .3f, w)); assertTrue(w.all { it >= 0f })
        // ровно на узле с ключом - вес 1
        assertTrue(ParamPadMath.weights(nx, ny, keyed, 1f, .5f, w)); assertEquals(1f, w[5], 0f)
    }

    // ================================================================ 3. таймлайн: группа «2D», строки, цвета

    @Test fun timelineRowsPerControllerWithFoldersAxesAndLabelColors() {
        val folders = listOf(ParamFolder(7, "Глаза", PadColors.BLUE))
        val e = eye().let { it.copy(folder = 7, x = it.x.withKey(4, 1f), y = it.y.withKey(8, 0f)) }
        val m = mouth().let { it.copy(x = it.x.withKey(4, 0f)) }
        val pads = listOf(m, e)
        val rows = PadTlRows.rows(pads, folders, emptySet(), emptySet())
        assertEquals(listOf(PadTlRow.GROUP, PadTlRow.FOLDER, PadTlRow.PAD, PadTlRow.PAD), rows.map { it.kind })
        assertEquals(listOf("2D", "Глаза", "Глаз", "Рот"), rows.map { it.label })
        assertEquals(PadColors.PURPLE, rows[3].color)                      // рот - фиолетовый, не зелёный
        assertEquals(PadColors.BLUE, rows[2].color)
        assertEquals(listOf(4, 8), rows[0].frames.toList())
        assertEquals(listOf(4, 8), rows[1].frames.toList())
        assertEquals(listOf(4), rows[3].frames.toList())
        // строки осей - у развёрнутого контроллера
        val axes = PadTlRows.rows(pads, folders, emptySet(), setOf(e.id))
        val ax = axes.filter { it.kind == PadTlRow.AXIS }
        assertEquals(listOf("Eyeball X", "Eyeball Y"), ax.map { it.label })
        assertEquals(listOf(4), ax[0].frames.toList()); assertEquals(listOf(8), ax[1].frames.toList())
        // свёрнутая папка прячет контроллеры, свёрнутый заголовок - всё
        val ff = PadTlRows.rows(pads, folders, setOf(PadTlRows.folderKey(7)), emptySet())
        assertTrue(ff.none { it.pad == e.id }); assertTrue(ff.any { it.pad == m.id })
        assertEquals(1, PadTlRows.rows(pads, folders, setOf(PadTlRows.GROUP_ID), emptySet()).size)
        assertTrue(PadTlRows.rows(emptyList(), folders, emptySet(), emptySet()).isEmpty())
        assertEquals(setOf(PadTlRows.GROUP_ID), PadTlRows.toggle(emptySet(), PadTlRows.GROUP_ID))
        assertTrue(PadTlRows.toggle(setOf(PadTlRows.GROUP_ID), PadTlRows.GROUP_ID).isEmpty())
        // ключи под пальцем: заголовок - все контроллеры, папка - свои, ось - одна
        assertEquals(2, PadTlRows.refs(rows[0], pads, 4).size)
        assertEquals(setOf(PadKeyRef(e.id, 0, 4)), PadTlRows.refs(rows[1], pads, 4))
        assertEquals(setOf(PadKeyRef(e.id, 1, 8)), PadTlRows.refs(ax[1], pads, 8))
        val sel = setOf(PadKeyRef(e.id, 1, 8))
        assertTrue(PadTlRows.selectedAt(ax[1], sel, 8)); assertFalse(PadTlRows.selectedAt(ax[0], sel, 8))
        assertFalse(PadTlRows.selectedAt(rows[3], sel, 8)); assertTrue(PadTlRows.selectedAt(rows[0], sel, 8))
        // круги: кадры активного контроллера (залитые) и всех (кольца)
        assertEquals(listOf(4, 8), PadTimeline.frames(pads, e.id).toList())
        // старый контроллер без цвета - цвет палитры по номеру, у соседей разные
        val old = ParamPad.create(1, "a", 5); val old2 = ParamPad.create(2, "b", 5)
        assertTrue(PadColors.of(old) != PadColors.of(old2))
        assertEquals(0, PadColors.clean(0)); assertEquals(0xFF123456.toInt(), PadColors.clean(0x00123456))
    }

    // ================================================================ 4-5. ползунок, первый ключ, окна, край

    @Test fun sliderFirstKeyOpenWindowsAndDock() {
        // ползунок Live2D: центр - главная точка, значение -1..1
        assertEquals(1, PadSlider.centerNode(2)); assertEquals(-1, PadSlider.centerNode(1)); assertEquals(2, PadSlider.centerNode(4))
        assertEquals(0f, PadSlider.shown(.5f, 2), 1e-6f); assertEquals(-1f, PadSlider.shown(0f, 2), 1e-6f)
        assertEquals(.5f, PadSlider.shown(.5f, 1), 1e-6f)
        assertEquals(60f, PadSlider.nodeX(1, 2, 120f, 10f), 1e-4f)
        assertEquals(.5f, PadSlider.valueAt(60f, 120f, 10f), 1e-6f); assertEquals(0f, PadSlider.valueAt(-5f, 120f, 10f), 0f)
        // первый ключ без деформации: выделенные слои с сеткой привязываются сами
        val bare = ParamPad.create(4, "S", emptyList<Int>())
        val bound = PadKeyEdit.bindForFirstKey(bare, emptySet(), listOf(21 to 40, 22 to 0))
        assertEquals(listOf(21), bound.layers)
        val already = ParamPad.create(5, "S", listOf(21))
        assertSame(already, PadKeyEdit.bindForFirstKey(already, setOf(21), listOf(22 to 40)))
        // несколько открытых: телефон 2, планшет 3, сверх лимита закрывается самый давний
        assertEquals(2, PadOpen.limit(411)); assertEquals(3, PadOpen.limit(800))
        var open = PadOpen.open(emptyList(), 1, 2); open = PadOpen.open(open, 2, 2)
        assertEquals(listOf(1, 2), open)
        assertEquals(listOf(2, 3), PadOpen.open(open, 3, 2))
        assertEquals(listOf(1, 2, 3), PadOpen.open(open, 3, 3))
        assertEquals(listOf(2), PadOpen.toggle(open, 1, 2))
        assertEquals(listOf(2), PadOpen.prune(listOf(9, 2), listOf(eye(2)), 2))
        assertEquals(listOf(3), PadOpen.prune(listOf(1, 2, 3), listOf(eye(1), eye(2), eye(3)), 1))
        // окно у края экрана
        assertEquals(PadDock.LEFT, PadDock.edge(-60f, 100f, 400f))
        assertEquals(PadDock.RIGHT, PadDock.edge(340f, 100f, 400f))
        assertEquals(PadDock.NONE, PadDock.edge(-10f, 100f, 400f))
        assertEquals(PadDock.NONE, PadDock.edge(Float.NaN, 100f, 400f))
        assertEquals(292f, PadDock.restoreX(PadDock.RIGHT, 100f, 400f, 8f), 0f)
    }

    // ================================================================ 7. .tsproj и старые файлы

    @Test fun projectKeepsColorsFoldersEasesAndOldFilesLoad() {
        val curve = Curve.of(EasingType.EASE_IN_OUT).toList()
        var e = eye().copy(folder = 3)
        e = e.copy(x = e.x.withKey(0, .5f).withKey(10, 1f), y = e.y.withKey(0, .5f).withKey(10, 1f))
        e = PadKeyEdit.setEase(listOf(e), setOf(PadKeyRef(e.id, 0, 0)), PadEase.CUSTOM, curve).single()
        e = PadKeyEdit.setEase(listOf(e), setOf(PadKeyRef(e.id, 1, 0)), PadEase.HOLD).single()
        val folders = listOf(ParamFolder(3, "Глаза", PadColors.BLUE), ParamFolder(4, "Рот"))
        val meta = ProjectMeta("p", "eye", 100, 100, durationFrames = 48)
        val back = ProjectJson.decode(ProjectJson.encode(ProjectData(meta, paramPads = listOf(e, mouth()), paramFolders = folders))).getOrThrow()
        assertEquals(listOf(e, mouth()), back.paramPads)
        assertEquals(folders, back.paramFolders)
        assertEquals(PadEase.CUSTOM, back.paramPads[0].x.keyAt(0)!!.ease)
        assertEquals(curve, back.paramPads[0].x.keyAt(0)!!.curve)
        assertEquals(PadEase.HOLD, back.paramPads[0].y.keyAt(0)!!.ease)
        assertEquals(PadColors.BLUE, back.paramPads[0].color); assertEquals(3, back.paramPads[0].folder)
        // старый файл (0.8.14): без цвета, папок и переходов - по умолчанию, ничего не теряется
        val oldPad = ParamPad.create(1, "Старый", 5).let { it.copy(x = it.x.withKey(2, 1f)) }
        val oldFile = ProjectJson.encode(ProjectData(meta, paramPads = listOf(oldPad)))
        assertFalse(oldFile.contains("paramFolders")); assertFalse(oldFile.contains("\"fd\"")); assertFalse(oldFile.contains("\"kc\""))
        val oldBack = ProjectJson.decode(oldFile).getOrThrow()
        assertTrue(oldBack.paramFolders.isEmpty())
        val old = oldBack.paramPads.single()
        assertEquals(0, old.color); assertEquals(-1, old.folder); assertEquals(PadEase.SMOOTH, old.x.keyAt(2)!!.ease)
        assertTrue(ParamPadJson.foldersFromJson(null).isEmpty())
        // в файле - короткие ключи только при отличии от умолчания
        val js = ParamPadJson.toJson(listOf(ParamPad.create(1, "a", 5))).single()
        assertFalse(js.containsKey("c")); assertFalse(js.containsKey("fd"))
    }

    // ================================================================ проводка: VM, таймлайн, окно, Undo, производительность

    @Test fun viewModelUndoAndViewOnlyState() {
        val vm = kt("ui/MainViewModel.kt")
        for (k in listOf("checkpoint(\"pad-tkey-del\", force = true)", "checkpoint(\"pad-tkey-move\", force = true)", "checkpoint(\"pad-tkey-ease\", force = true)",
                "checkpoint(\"pad-tkey\", force = true)", "checkpoint(\"pad-color\", force = true)", "checkpoint(\"pad-edit\", force = true)",
                "checkpoint(\"pad-folder\", force = true)", "checkpoint(\"pad-folder-edit\", force = true)", "checkpoint(\"pad-folder-del\", force = true)",
                "checkpoint(\"pad-axis-name\", force = true)")) assertTrue(k, vm.contains(k))
        // «◆ Кадр» больше не снимает ключ - ставит/обновляет текущую позицию
        val kf = vm.substring(vm.indexOf("fun padKeyFrame(axis: Int)"), vm.indexOf("fun padUnkeyFrame(axis: Int)"))
        assertTrue(kf.contains("padKeyNow(p.id, if (axis == 2) -1 else axis)")); assertFalse(kf.contains("withoutKey"))
        // перетаскивание точки при ключах ставит автоключ на кадре (позиция не теряется)
        assertTrue(vm.contains("return if (a.keys.isNotEmpty()) a.withKey(f, y).copy(value = y) else a.copy(value = y)"))
        // вид (свёртка, открытые окна, край, выделение ключей) - не в Undo и не в .tsproj
        for (f in listOf("fun padTlToggle(key: Int)", "fun padTlToggleAxes(id: Int)", "fun toggleBoneGroup()", "fun padToggleWinCollapsed()", "fun padSetDock(edge: Int)")) {
            val i = vm.indexOf(f); assertTrue(f, i > 0)
            val body = vm.substring(i, vm.indexOf('\n', i))
            assertFalse(f, body.contains("checkpoint(") || body.contains("markDirty()"))
        }
        // Undo восстанавливает папки, выделение и окна чистятся от удалённого
        assertTrue(vm.contains("snap.padFolders?.let { _padFolders.value = it }"))
        assertTrue(vm.contains("_padKeySel.value = com.vibetoon.domain.anim.PadKeyEdit.prune(_pads.value, _padKeySel.value)"))
        assertTrue(vm.contains("paramFolders"))
        // кривая «График…» применяется к выделенным ключам 2D
        assertTrue(vm.contains("selectedPadTargets = _padKeySel.value"))
    }

    @Test fun timelineShowsControllerRowsDeleteAndBoneGroup() {
        val tl = kt("ui/timeline/TimelinePanel.kt")
        assertTrue(tl.contains("private fun PadTimelineRow("))
        assertTrue(tl.contains("PadTimelineRow(vm, row, padList, padKeySel, padActiveId, frame, frameWPx, duration, contentW, hScroll, viewportPx"))
        assertTrue(tl.contains("vm.padTapKey(rowNow.value, hit)"))
        assertTrue(tl.contains("vm.padMoveSelectedKeys(dx)"))
        assertTrue(tl.contains("onClick = vm::padDeleteSelectedKeys"))
        assertTrue(tl.contains("vm.padSetSelectedEase(it)"))   // 0.8.16: пресеты - в меню ▾ рядом с «График…»
        assertTrue(tl.contains("onClick = vm::padOpenCurveEditor"))
        assertTrue(tl.contains("vm.padKeyNow(row.pad, row.axis)") && tl.contains("vm.padKeyNow(row.pad)"))
        assertTrue(tl.contains("vm.padTlToggleAxes(row.pad)"))
        assertTrue(tl.contains("vm.padTlToggle(com.vibetoon.domain.anim.PadTlRows.GROUP_ID)"))
        // цвет метки контроллера, маркеры: залитый - активный, кольцо с точкой - остальные
        assertTrue(tl.contains("val color = Color(row.color)"))
        assertTrue(tl.contains("if (mine) drawCircle(color, r, c)"))
        assertTrue(tl.contains("drawCircle(color, r - ring / 2f, c, style = stroke); drawCircle(color, ring * 0.7f, c)"))
        // группа костей сворачивается одной кнопкой, ключи не трогаются
        assertTrue(tl.contains("vm.toggleBoneGroup()"))
        assertTrue(tl.contains("L(\"Кости\") + \" (\" + boneRowsAll.size + \")\""))
        // производительность: только видимые кадры, строки считаются при изменении данных, Stroke вне цикла
        val row = tl.substring(tl.indexOf("private fun PadTimelineRow("), tl.indexOf("private fun DrawScope.drawDiamond("))
        assertTrue(row.contains("if (x < x0 || x > x1) continue"))
        val loop = row.substring(row.indexOf("for (i in frames.indices)"))   // 0.8.16: цвета по индексу кадра
        assertFalse(loop.substring(0, loop.indexOf("\n    }\n")).contains("Stroke("))
        assertTrue(tl.contains("val padRows = remember(padList, padFolders, padTlFolded, padTlAxes, padBeta)"))
        assertFalse(tl.contains("import android.graphics"))
    }

    @Test fun overlayHasSliderFoldersMultipleWindowsAndDock() {
        val ov = kt("ui/ParamPadOverlay.kt")
        assertTrue(ov.contains("private fun AxisSlider("))
        assertTrue(ov.contains("PadSlider.centerNode"))
        assertTrue(ov.contains("PadOpen.limit"))
        assertTrue(ov.contains("vm.padSetOpenLimit"))
        assertTrue(ov.contains("vm.padToggleWinCollapsed"))
        assertTrue(ov.contains("PadDock.edge"))
        assertTrue(ov.contains("private fun FolderRow(") && ov.contains("private fun FolderDialog("))
        assertTrue(ov.contains("vm.padFolderEdit") && ov.contains("vm.padFolderCreate") && ov.contains("vm.padFolderDelete"))
        assertTrue(ov.contains("vm.padRenameAxis") && ov.contains("vm.padEdit"))
        assertTrue(ov.contains("PadColors.PALETTE"))
        assertTrue(ov.contains("vm.padUnkeyFrame"))
        assertFalse(ov.contains("import android."))
    }

    // ================================================================ переводы, документы, версия

    @Test fun stringsTranslatedDocsAndVersion() {
        val table = kt("ui/i18n/I18nTable.kt")
        for (s in listOf("Ключи 2D", "Все ключи контроллера", "Показать строки осей", "Ключ контроллера на текущем кадре", "Ключ оси на текущем кадре",
                "Показать окно 2D-контроллера", "Свернуть окно 2D-контроллера в шапку", "Спрятать у края", "Цвет и папка…", "Новая папка…",
                "Цветная метка", "Удалить папку (контроллеры останутся)", "Ползунок оси", "Плавно в начале и в конце", "Кривая ключей 2D")) assertTrue(s, table.contains("\"$s\""))
        for (dir in listOf("values-en", "values-zh-rCN", "values-ja")) {
            val xml = file("src/main/res/$dir/strings.xml").readText()
            assertTrue(dir, xml.contains("2D") && xml.length > 1000)
        }
        val zh = file("src/main/res/values-zh-rCN/strings.xml").readText()
        assertTrue(zh.contains("控制器的全部关键帧"))
        val ja = file("src/main/res/values-ja/strings.xml").readText()
        assertTrue(ja.contains("コントローラーのすべてのキー"))
        for (d in listOf("CHANGELOG_RU.md", "RELEASE_NOTES_RU.md", "SPRINT_SETTINGS_RU.md")) assertTrue(d, doc(d).contains("0.8.15"))
        assertTrue(doc("testing/TESTING_GUIDE_RU.md").contains("## 150. 0.8.15"))
        assertTrue(doc("CHANGELOG_RU.md").contains("Резервная копия вручную"))
        val gradle = file("build.gradle.kts").readText()
        // следующие версии не ломают тест
        assertTrue(Regex("versionCode\\s*=\\s*(9[5-9]|1\\d\\d)").containsMatchIn(gradle))
    }
}
