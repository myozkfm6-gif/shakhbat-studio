package com.vibetoon

import com.vibetoon.domain.anim.Curve
import com.vibetoon.domain.anim.CurveHit
import com.vibetoon.domain.anim.CurveLoop
import com.vibetoon.domain.anim.CurveNode
import com.vibetoon.domain.ui.CurveEditorLayout
import com.vibetoon.domain.ui.CurvePreviewBall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * 0.6.1:
 *  1) ручная сетка «Точки и линии» и «Автозаполнение» - математика в [MeshBuildTest], здесь - подключение к панели,
 *     проекту и истории;
 *  2) шарик-предпросмотр сразу следует за ручной правкой кривой (узлы, усики, добавление/удаление, ввод X/Y, цикл)
 *     в портрете и в ландшафте;
 *  3) безопасный путь mip-уровней на Mali / Immortalis во время штриха (render/StrokeMipPolicy.h, проверки -
 *     app/src/test/cpp/StrokeMipPolicyTest.cpp) - здесь подключение в Paint.cpp / Renderer.cpp и CI.
 */
class Release061Test {

    // ================================================================ шарик кривой

    private val ms = longArrayOf(0L, 150L, 300L, 600L, 900L, 1199L)

    /** Шарик в момент [t] - ровно точка кривой графика (то же значение и то же окно). */
    private fun assertBallFollows(c: Curve, lo: Float, hi: Float, what: String) {
        for (m in ms) {
            val t = CurvePreviewBall.timeAt(m)
            val want = CurvePreviewBall.position(c.eval(t), lo, hi)
            assertEquals("$what @$m", want, CurvePreviewBall.at(c, m, lo, hi), 1e-5f)
        }
    }

    private fun differs(a: Curve, b: Curve, lo: Float = -0.5f, hi: Float = 1.5f): Boolean =
        ms.any { abs(CurvePreviewBall.at(a, it, lo, hi) - CurvePreviewBall.at(b, it, lo, hi)) > 1e-3f }

    private val base = Curve(listOf(
        CurveNode(0f, 0f, 0f, 0f, 0.15f, 0.2f),
        CurveNode(0.5f, 0.6f, -0.15f, -0.1f, 0.15f, 0.1f),
        CurveNode(1f, 1f, -0.15f, -0.1f, 0f, 0f)))

    @Test fun ballFollowsNodeDrag() {
        val dragged = CurveHit.drag(base, CurveHit.Target(CurveHit.Kind.NODE, 1), 0.5f, 1.2f)
        assertTrue("перетаскивание узла меняет положение шарика сразу", differs(base, dragged))
        assertBallFollows(dragged, -0.5f, 1.5f, "узел")
        // середина прохода - выше прежней (узел подняли)
        assertTrue(CurvePreviewBall.at(dragged, 600L, -0.5f, 1.5f) > CurvePreviewBall.at(base, 600L, -0.5f, 1.5f))
    }

    @Test fun ballFollowsHandleDrag() {
        val out = CurveHit.drag(base, CurveHit.Target(CurveHit.Kind.HANDLE_OUT, 0), 0.15f, 0.9f)
        assertTrue("усик выхода", differs(base, out))
        assertBallFollows(out, -0.5f, 1.5f, "усик выхода")
        val inn = CurveHit.drag(base, CurveHit.Target(CurveHit.Kind.HANDLE_IN, 2), 0.85f, 0.2f)
        assertTrue("усик входа", differs(base, inn))
        assertBallFollows(inn, -0.5f, 1.5f, "усик входа")
    }

    @Test fun ballFollowsInsertAndDelete() {
        val ins = base.insertAt(0.25f)
        assertEquals(4, ins.nodes.size)
        assertBallFollows(ins, -0.5f, 1.5f, "добавлен узел")
        // добавленный узел форму не меняет (усики по касательной) - шарик там же
        assertFalse(differs(base, ins))
        // а его перетаскивание - меняет
        val moved = ins.withNode(1, ins.nodes[1].copy(y = 0.9f))
        assertTrue(differs(ins, moved))
        val del = moved.without(1)
        assertEquals(3, del.nodes.size)
        assertBallFollows(del, -0.5f, 1.5f, "удалён узел")
        assertTrue("после удаления шарик сразу на новой кривой", differs(moved, del))
    }

    @Test fun ballFollowsTypedXAndY() {
        // поле Y: число из поля сразу в кривой и в шарике
        val y = base.withNode(1, base.nodes[1].copy(y = 1.25f))
        assertBallFollows(y, -0.5f, 1.5f, "ввод Y")
        assertTrue(differs(base, y))
        val x = base.withNode(1, base.nodes[1].copy(x = 0.2f))
        assertBallFollows(x, -0.5f, 1.5f, "ввод X")
        assertTrue(differs(base, x))
        // поле не затирает набираемый текст тем же числом и подставляет число, изменённое перетаскиванием
        assertTrue(CurvePreviewBall.sameNumber("1.25", 1.25f))
        assertTrue(CurvePreviewBall.sameNumber("1,25", 1.25f))
        assertTrue(CurvePreviewBall.sameNumber(" 1.2500 ", 1.25f))
        assertTrue(CurvePreviewBall.sameNumber("0.600", 0.6f))
        assertFalse(CurvePreviewBall.sameNumber("1.2", 1.25f))
        assertFalse(CurvePreviewBall.sameNumber("", 0f))
        assertFalse(CurvePreviewBall.sameNumber("-", 0f))
        assertFalse(CurvePreviewBall.sameNumber("abc", 0f))
    }

    @Test fun ballFollowsLoopChange() {
        val loop = CurveLoop(CurveLoop.Mode.REPEAT, 3)
        val shown = CurvePreviewBall.shown(base, loop)
        assertEquals(3, shown.loop?.cycles)
        assertTrue("цикл виден в шарике сразу", differs(base, shown))
        assertBallFollows(shown, -0.5f, 1.5f, "цикл")
        // 1 цикл и null - без цикла (как в ключах)
        assertEquals(null, CurvePreviewBall.shown(base, CurveLoop(CurveLoop.Mode.REPEAT, 1)).loop)
        assertEquals(null, CurvePreviewBall.shown(base, null).loop)
        // форма редактора с циклом - ровно то, что уходит в ключи
        assertEquals(base.looped(loop).toList(), shown.toList())
    }

    @Test fun ballUsesTheGraphWindowInBothOrientations() {
        val portrait = CurveEditorLayout.plan(360f, 640f)
        val landscape = CurveEditorLayout.plan(800f, 360f)
        val ap = CurvePreviewBall.split(portrait).axis
        val al = CurvePreviewBall.split(landscape).axis
        assertNotEquals("портрет и ландшафт - разные дорожки", ap, al)
        // окно значений общее с графиком: перелёт виден одинаково на обеих дорожках
        val over = base.withNode(1, base.nodes[1].copy(y = 1.4f))
        val (lo, hi) = over.extent()
        for (m in ms) {
            val p = CurvePreviewBall.at(over, m, lo, hi)
            assertTrue(p in 0f..1f)
            assertEquals(CurvePreviewBall.position(over.eval(CurvePreviewBall.timeAt(m)), lo, hi), p, 1e-6f)
        }
        // перелёт выше отметки 100 %
        assertTrue(ms.any { CurvePreviewBall.at(over, it, lo, hi) > CurvePreviewBall.position(1f, lo, hi) + 1e-3f })
    }

    @Test fun ballSurvivesBrokenInput() {
        assertEquals(0f, CurvePreviewBall.at(base, 300L, 1f, 1f), 0f)          // пустое окно
        assertEquals(0f, CurvePreviewBall.at(base, 300L, Float.NaN, 1f), 0f)
        val p = CurvePreviewBall.at(base, -5000L, -0.5f, 1.5f)                // отрицательное время
        assertTrue(p in 0f..1f)
    }

    @Test fun ballIsWiredToTheLiveCurve() {
        val ed = kt("ui/timeline/CurveEditor.kt")
        assertTrue("шарик - от текущей формы, без запомненной копии", ed.contains("CurvePreviewBall.shown(curve, loop)"))
        assertFalse(ed.contains("remember(curve, loop) { curve.looped(loop) }"))
        assertTrue("дорожка читает кривую при рисовании", ed.contains("rememberUpdatedState(curve)"))
        assertTrue(ed.contains("CurvePreviewBall.at(curveNow.value, clock.value.toLong(), lo, hi)"))
        assertTrue("ввод X/Y - как перетаскивание: сразу в кривой", ed.contains("slide(\"x\$s\""))
        assertTrue(ed.contains("slide(\"y\$s\""))
        assertTrue("поле не пересоздаёт текст на каждое значение", ed.contains("remember { mutableStateOf(\"%.3f\".format(value)) }"))
        assertTrue(ed.contains("CurvePreviewBall.sameNumber(text, value)"))
    }

    // ================================================================ ручная сетка: подключение

    @Test fun manualMeshIsWiredIntoThePanelAndProject() {
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("/** 0.6.0 */ PAINT, /** 0.6.0 */ ERASE, /** 0.6.1: точки и линии */ BUILD }"))
        assertTrue(vm.contains("if (_meshTool.value == MeshTool.BUILD) return meshBuildDown(t, sx, sy)"))
        assertTrue("каждый шаг - в Undo", vm.contains("checkpoint(\"mesh-build\", force = true)"))
        assertTrue(vm.contains("checkpoint(\"mesh-build-fill\", force = true)"))
        assertTrue(vm.contains("checkpoint(\"mesh-build-clear\", force = true)"))
        assertTrue("черновик в снимке истории", vm.contains("drafts = meshDrafts)"))
        assertTrue(vm.contains("meshDrafts = snap.drafts"))
        assertTrue("черновик привязан к рисунку (MeshScope)", vm.contains("MeshScope.afterCells(dr.cell, old, new, file, renamed)"))
        assertTrue(vm.contains("fun meshBuildFill()"))
        assertTrue(vm.contains("fun meshBuildNewLine()"))
        assertTrue(vm.contains("fun meshBuildClear()"))
        val shell = kt("ui/shell/EditorShell.kt")
        assertTrue(shell.contains("\"Точки и линии\", meshTool == MeshTool.BUILD"))
        assertTrue(shell.contains("onClick = vm::meshBuildFill"))
        assertTrue(shell.contains("Text(\"Автозаполнение\""))
        // прежние инструменты сетки на месте
        assertTrue(shell.contains("\"Кисть сетки\", meshTool == MeshTool.PAINT"))
        assertTrue(shell.contains("\"Ластик сетки\", meshTool == MeshTool.ERASE"))
        assertTrue(kt("ui/MainScreen.kt").contains("if (ov.build) {"))
        val json = kt("domain/project/ProjectJson.kt")
        assertTrue(json.contains("meshDrafts"))
    }

    // ================================================================ Mali: безопасный путь mip-уровней

    @Test fun maliStrokeIsShownFromLevelZeroAndMipsBuiltOnceAtTheEnd() {
        val pol = cpp("render/StrokeMipPolicy.h")
        assertTrue(pol.contains("inline bool lod0DuringStroke(bool safeMips)"))
        assertTrue(pol.contains("inline bool mipsAfterBatch(bool lod0Active)"))
        assertTrue(pol.contains("inline bool canRestore(unsigned tex, unsigned current)"))
        val uv = cpp("render/UploadVerifyPolicy.h")
        assertTrue("Mali / Immortalis / неизвестный GPU", uv.contains("s.safeMips = s.byGpu || unknownGpu(renderer);"))
        assertTrue(uv.contains("inline bool mipsByBlit(const State& s) { return s.byGpu || s.safeMips; }"))
        val paint = cpp("render/Paint.cpp")
        assertTrue(paint.contains("glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, strokemip::maxLevelDuringStroke(true));"))
        assertTrue(paint.contains("glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, strokemip::maxLevelAtRest());"))
        assertTrue("начало штриха", paint.contains("strokeLodBegin(paintTexId_);"))
        // пакет штампов на безопасном пути mip-уровни не трогает; на остальных GPU - как раньше (glGenerateMipmap последним)
        val bake = body(paint, "void Renderer::paintBake(int x, int y, int w, int h)")
        assertTrue(bake.contains("if (!strokemip::mipsAfterBatch(strokeLod0_)) return;"))
        assertTrue(bake.indexOf("mipsAfterBatch") < bake.indexOf("if (uploadverify::mipsByBlit(uploadVerify_)) { refreshMips("))
        assertTrue(bake.trimEnd().removeSuffix("}").trimEnd().endsWith("glGenerateMipmap(GL_TEXTURE_2D);"))
        // каждый конец штриха возвращает диапазон уровней: запись, отмена, асинхронная запись, сброс, отказ
        assertTrue(body(paint, "bool Renderer::paintEnd(bool commit").contains("strokeLodEnd();"))
        assertTrue(body(paint, "bool Renderer::paintEndAsync(int layerId)").contains("strokeLodEnd();"))
        assertTrue(body(paint, "void Renderer::dropPaintWork()").contains("strokeLodEnd();"))
        assertTrue(body(paint, "void Renderer::paintAbort(const char* why)").contains("strokeLodEnd();"))
        val end = body(paint, "void Renderer::strokeLodEnd()")
        assertTrue("текстура открепляется от FBO рисования до сборки уровней",
            end.indexOf("GL_TEXTURE_2D, 0, 0)") in 0 until end.indexOf("refreshMips(tex"))
        assertTrue(end.indexOf("maxLevelAtRest()") < end.indexOf("refreshMips(tex"))
        assertTrue("подменённая текстура не трогается", end.contains("strokemip::canRestore(tex, current)"))
        assertTrue(body(paint, "bool Renderer::paintRestore(").contains("strokemip::mipsAfterPatch(strokeLod0_"))
        val r = cpp("render/Renderer.cpp")
        assertTrue("новый контекст - без состояния прошлого", r.contains("strokeLod0_ = false; strokeLodTex_ = 0;"))
        val ci = File(app(), "../../../.github/workflows/android-build.yml").readText()
        assertTrue(ci.contains("app/src/test/cpp/StrokeMipPolicyTest.cpp"))
    }

    // ================================================================ переводы и документы

    @Test fun newStringsAreTranslatedIntoFourLanguages() {
        val table = kt("ui/i18n/I18nTable.kt")
        for (ru in listOf("Точки и линии", "Точки", "Удаление", "Новая линия", "Внутренние точки", "Автозаполнение", "Очистить точки",
            "Ставьте точки по контуру: каждая соединяется с предыдущей", "Контур замкнут: нажмите «Автозаполнение»",
            "Автозаполнение: нужно хотя бы 3 точки", "Автозаполнение: линии пересекаются - исправьте контур",
            "Линия пересекла бы другую линию - не проведена", "Точка не сдвинулась дальше: линии пересеклись бы", "Слишком близко к другой точке")) {
            assertTrue(ru, table.contains("\"$ru\" to R.string."))
        }
        // шаблоны с числами
        assertTrue(table.contains("\"^Автозаполнение:\\\\ (.+?)\\\\ вершин,\\\\ (.+?)\\\\ треугольников\\$\""))
        assertTrue(table.contains("\"^Точек:\\\\ (.+?)\\\\ ·\\\\ замкните"))
        val res = File(app(), "res")
        assertTrue(File(res, "values-en/strings.xml").readText().contains(">Auto-fill<"))
        assertTrue(File(res, "values-zh-rCN/strings.xml").readText().contains(">自动填充<"))
        assertTrue(File(res, "values-ja/strings.xml").readText().contains(">自動塗りつぶし<"))
        assertTrue(File(res, "values-ja/strings.xml").readText().contains(">点と線<"))
    }

    @Test fun docsDescribeTheRelease() {
        fun doc(path: String) = File(app(), "../../../$path").readText()
        val log = doc("docs/CHANGELOG_RU.md")
        assertTrue(log.indexOf("## 0.6.1") in 0 until log.indexOf("## 0.6.0"))
        assertTrue(doc("docs/RELEASE_NOTES_RU.md").contains("(0.6.1)"))
        assertTrue(doc("docs/testing/TESTING_GUIDE_RU.md").contains("## 112. 0.6.1"))
        assertTrue(doc("docs/SPRINT_SETTINGS_RU.md").contains("#### 0.6.1"))
    }

    // ================================================================ сохранность

    @Test fun earlierFeaturesStayIntact() {
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("MeshScope"))
        assertTrue(vm.contains("staleAfterPlay += id"))
        assertTrue(vm.contains("return meshPaintDown(t, sx, sy)"))
        assertTrue(File(app(), "java/com/vibetoon/domain/qr/QrPrep.kt").exists())
        val uv = cpp("render/UploadVerifyPolicy.h")
        assertTrue(uv.contains("if (rewriteUnsafeGpu(renderer)) { s.reuseOff = true; s.byGpu = true; }"))
    }

    private fun body(src: String, head: String): String {
        val i = src.indexOf(head)
        assertTrue("нет $head", i >= 0)
        val open = src.indexOf('{', i)
        var depth = 0
        for (k in open until src.length) {
            if (src[k] == '{') depth++
            if (src[k] == '}') { depth--; if (depth == 0) return src.substring(open, k + 1) }
        }
        return src.substring(open)
    }

    private fun app(): File = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }
    private fun kt(path: String) = File(app(), "java/com/vibetoon/$path").readText()
    private fun cpp(path: String) = File(app(), "cpp/$path").readText()
}
