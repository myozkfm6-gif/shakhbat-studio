package com.vibetoon

import com.vibetoon.domain.project.ProjectArchive
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import com.vibetoon.domain.project.foreign.ForeignImport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 0.5.1: белые «ступеньки» вместо штриха (копия слоя «до штриха» на части GPU не делалась - теперь шейдером, со сверкой
 * и запасным путём), «Import failed» у .tsproj из мессенджера (проект внутри ZIP, папка проекта рядом с другими,
 * понятные сообщения для пустого файла, веб-страницы и испорченного .tsproj) и «Авто» при Play не снижает качество из-за
 * подгрузки рисунков.
 */
class Release051Test {

    private fun file(p: String): File = listOf(File(p), File("app/$p")).first { it.exists() }
    private fun kt(p: String) = file("src/main/java/com/vibetoon/$p").readText()
    private fun cpp(p: String) = file("src/main/cpp/$p").readText()

    /** Тело функции: от первой «{» после [start] до парной «}». */
    private fun body(text: String, start: String): String {
        val i = text.indexOf(start)
        assertTrue("нет $start", i >= 0)
        var depth = 0; var j = text.indexOf('{', i); val from = j
        while (j < text.length) {
            if (text[j] == '{') depth++ else if (text[j] == '}') { depth--; if (depth == 0) break }
            j++
        }
        return text.substring(from, j + 1)
    }

    private fun tmp(): File = File(System.getProperty("java.io.tmpdir"), "vt051_" + System.nanoTime()).also { it.mkdirs() }

    private fun zip(entries: List<Pair<String, ByteArray>>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z -> for ((n, b) in entries) { z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
        return bos.toByteArray()
    }

    private fun projectJson(name: String = "Мини") = ProjectJson.encode(ProjectData(ProjectMeta("p1", name, 640, 360))).toByteArray()

    /** .tsproj как его пишет «Резервная копия»: манифест + project.json в корне. */
    private fun tsproj(name: String = "Мини"): ByteArray = zip(listOf(
        "tsproj.json" to ProjectArchive.manifest(ProjectJson.VERSION, name).toByteArray(),
        "project.json" to projectJson(name)
    ))

    private fun unzipTo(bytes: ByteArray): File = tmp().also { ProjectArchive.unzip(bytes.inputStream(), it) }

    private fun many(block: () -> Unit) {
        try { block(); fail("ожидался отказ «несколько проектов»") } catch (e: ProjectArchive.ImportException) {
            assertEquals(ProjectArchive.MSG_MANY_PROJECTS, e.text)
        }
    }

    // ---------- 2. .tsproj из мессенджера ----------

    @Test fun tsprojInsideZipIsFoundAndImported() {
        // Мессенджер или менеджер файлов упаковал .tsproj в ZIP: раньше - «Формат не распознан»
        val outer = zip(listOf("My project.tsproj" to tsproj("Мой проект")))
        assertEquals(ProjectArchive.Kind.ZIP, ProjectArchive.detect(outer))
        val staging = unzipTo(outer)
        assertNull("в корне внешнего архива проекта нет", ProjectArchive.locateRoot(staging))
        val inner = ProjectArchive.nestedArchive(staging)
        assertNotNull(inner)
        assertEquals("My project.tsproj", inner!!.name)
        val nested = tmp()
        ProjectArchive.unzipFile(inner, nested)
        val root = ProjectArchive.locateRoot(nested)
        assertEquals(nested, root)
        val r = ProjectArchive.prepare(root!!, "n51", 1L, listOf("Другой"))
        assertEquals("Мой проект", r.data.meta.name)
        assertEquals("n51", r.data.meta.id)
        staging.deleteRecursively(); nested.deleteRecursively()
    }

    @Test fun nestedArchiveRules() {
        // рядом - readme и служебные файлы архиваторов: это всё ещё «проект в архиве»
        val s1 = unzipTo(zip(listOf("a/Project.tsproj" to tsproj(), "readme.txt" to ByteArray(5),
            "__MACOSX/a/._Project.tsproj" to ByteArray(4), ".DS_Store" to ByteArray(3))))
        assertEquals("Project.tsproj", ProjectArchive.nestedArchive(s1)?.name)
        // переименованный в .zip проект внутри ZIP - тоже
        val s2 = unzipTo(zip(listOf("backup.zip" to tsproj())))
        assertEquals("backup.zip", ProjectArchive.nestedArchive(s2)?.name)
        // архив среди кадров - это не «проект в архиве» (кадры импортируются как последовательность)
        val s3 = unzipTo(zip(listOf("frames.zip" to tsproj(), "f1.png" to ByteArray(10))))
        assertNull(ProjectArchive.nestedArchive(s3))
        // слишком много посторонних файлов
        val s4 = unzipTo(zip(listOf("p.tsproj" to tsproj()) + (1..ProjectArchive.MAX_NESTED_EXTRAS + 1).map { "n$it.txt" to ByteArray(2) }))
        assertNull(ProjectArchive.nestedArchive(s4))
        // .tsproj, который не ZIP, вложенным архивом не считается (по содержимому, а не по имени)
        val s5 = unzipTo(zip(listOf("fake.tsproj" to "hello".toByteArray())))
        assertNull(ProjectArchive.nestedArchive(s5))
        // несколько проектов - понятный отказ (их импортируют по одному)
        many { ProjectArchive.nestedArchive(unzipTo(zip(listOf("a.tsproj" to tsproj("A"), "b.tsproj" to tsproj("B"))))) }
        many { ProjectArchive.nestedArchive(unzipTo(zip(listOf("A/project.json" to projectJson("A"), "B/project.json" to projectJson("B"))))) }
        listOf(s1, s2, s3, s4, s5).forEach { it.deleteRecursively() }
    }

    @Test fun projectFolderBesideOtherFolders() {
        // архив собран вручную: папка проекта рядом с другими папками/файлами (раньше locateRoot = null)
        val s = unzipTo(zip(listOf("Export/Mini/project.json" to projectJson(), "Export/Mini/assets/a.png" to ByteArray(4),
            "notes/readme.txt" to ByteArray(3), "cover.txt" to ByteArray(2))))
        assertEquals(File(s, "Export/Mini"), ProjectArchive.locateRoot(s))
        // прежние раскладки работают как раньше
        val flat = unzipTo(tsproj())
        assertEquals(flat, ProjectArchive.locateRoot(flat))
        val one = unzipTo(zip(listOf("Mini/project.json" to projectJson())))
        assertEquals(File(one, "Mini"), ProjectArchive.locateRoot(one))
        // чужой project.json (без метки формата VibeToon) в глубине не принимается за проект
        val lottie = unzipTo(zip(listOf("anim/src/project.json" to "{\"v\":\"5.7\",\"layers\":[]}".toByteArray(), "x/readme.txt" to ByteArray(1))))
        assertNull(ProjectArchive.locateRoot(lottie))
        // ZIP без проекта - по-прежнему null
        val photos = unzipTo(zip(listOf("photo.png" to ByteArray(10))))
        assertNull(ProjectArchive.locateRoot(photos))
        listOf(s, flat, one, lottie, photos).forEach { it.deleteRecursively() }
    }

    @Test fun zipIsRecognisedByContent() {
        val d = tmp()
        val renamed = File(d, "document_1234.bin").also { it.writeBytes(tsproj()) }
        assertTrue(ProjectArchive.isZipFile(renamed))
        assertFalse(ProjectArchive.isZipFile(File(d, "t.tsproj").also { it.writeText("not a zip") }))
        assertFalse(ProjectArchive.isZipFile(File(d, "e.tsproj").also { it.writeBytes(ByteArray(0)) }))
        assertFalse(ProjectArchive.isZipFile(File(d, "missing.tsproj")))
        assertTrue(ProjectArchive.looksLikeProjectJson(File(d, "project.json").also { it.writeBytes(projectJson()) }))
        assertFalse(ProjectArchive.looksLikeProjectJson(File(d, "other.json").also { it.writeText("{\"layers\":[]}") }))
        d.deleteRecursively()
    }

    @Test fun clearMessagesForEmptyWebPageAndBrokenTsproj() {
        // пустой файл (не докачан из мессенджера/облака)
        assertEquals(ForeignImport.MSG_EMPTY_FILE, ForeignImport.rawMessage("Мой.tsproj", ByteArray(32), 0))
        assertEquals(ForeignImport.MSG_EMPTY_FILE, ForeignImport.rawMessage("", ByteArray(0), 0))
        // .tsproj, который не ZIP: обрезан или испорчен при пересылке (а не «проект ToonSquid»)
        val junk = "garbage-bytes-here".toByteArray()
        assertEquals(ForeignImport.MSG_TSPROJ_BROKEN, ForeignImport.rawMessage("Walk.tsproj", junk, junk.size))
        assertEquals(ForeignImport.MSG_TSPROJ_BROKEN, ForeignImport.rawMessage("Walk.TSPROJ ", junk, junk.size))
        // прочие файлы - как раньше
        assertEquals(ForeignImport.MSG_UNKNOWN, ForeignImport.rawMessage("a.bin", junk, junk.size))
        assertEquals(ForeignImport.MSG_ROUGH, ForeignImport.rawMessage("w.roughanimator", junk, junk.size))
        assertNull(ForeignImport.rawMessage("x.ora", junk, junk.size))
        // веб-страница вместо файла (ссылка на облако)
        val html = "<!DOCTYPE html><html><head>".toByteArray()
        assertEquals(ForeignImport.MSG_WEB_PAGE, ForeignImport.rawMessage("Walk.tsproj", html, html.size))
        assertTrue(ForeignImport.looksLikeHtml("\uFEFF  <html lang=\"en\"><head>"))
        assertTrue(ForeignImport.looksLikeHtml("<!-- x --><html>"))
        assertFalse(ForeignImport.looksLikeHtml("<svg xmlns=\"http://www.w3.org/2000/svg\"/>"))
        assertFalse(ForeignImport.looksLikeHtml("<?xml version=\"1.0\"?><svg/>"))
        // XML, но не SVG
        assertEquals(ForeignImport.MSG_WEB_PAGE, ForeignImport.xmlMessage("file.tsproj", "<!doctype html><title>Drive</title>"))
        assertEquals(ForeignImport.MSG_TSPROJ_BROKEN, ForeignImport.xmlMessage("file.tsproj", "<?xml version=\"1.0\"?><plist/>"))
        assertEquals(ForeignImport.MSG_UNKNOWN, ForeignImport.xmlMessage("data.xml", "<?xml version=\"1.0\"?><plist/>"))
        // ZIP без проекта с именем .tsproj - по-прежнему подсказка ToonSquid (у него то же расширение)
        assertEquals(ForeignImport.MSG_TOONSQUID, ForeignImport.unknownMessage("a.tsproj"))
    }

    @Test fun realToonSquidLayoutIsRecognisedEvenWhenRenamed() {
        // настоящий .tsproj ToonSquid: ZIP с базами SQLite (data, Animations/*.tsanim) и текстурами DVTX
        val ts = ForeignImport.MapSource(mapOf("data" to ByteArray(16), "Animations/4F2A.tsanim" to ByteArray(8), "Textures/1.dvtx" to ByteArray(8)))
        assertEquals(ForeignImport.Kind.TOONSQUID, ForeignImport.detect(ts))
        // мессенджер переименовал файл - подсказка всё равно про ToonSquid, а не «формат не распознан»
        try { ForeignImport.convert(ts, ForeignImport.MapSink(), "document.zip"); fail() } catch (e: ForeignImport.Unsupported) {
            assertEquals(ForeignImport.MSG_TOONSQUID, e.message)
        }
        val anim = ForeignImport.MapSource(mapOf("data" to ByteArray(16), "Animations/a.tsanim" to ByteArray(8)))
        assertEquals(ForeignImport.Kind.TOONSQUID, ForeignImport.detect(anim))
    }

    @Test fun importWiring() {
        val repo = kt("data/ProjectRepository.kt")
        val imp = body(repo, "fun importProject(")
        assertTrue(imp.contains("ForeignImport.rawMessage(fileName, head, n)"))
        assertTrue(imp.contains("ForeignImport.xmlMessage(fileName, text)"))
        assertFalse("старое сообщение по одному имени файла не используется", imp.contains("ForeignImport.unknownMessage(fileName)"))
        val nestedAt = imp.indexOf("ProjectArchive.nestedArchive(staging)")
        assertTrue(nestedAt >= 0)
        assertTrue("вложенный архив - до чужих форматов", nestedAt < imp.indexOf("ForeignImport.toProjectDir("))
        assertTrue(imp.contains("ProjectArchive.locateRoot(unpacked)"))
        assertTrue(imp.contains("DirSource(unpacked)"))
        assertTrue("временная папка вложенного архива удаляется", imp.contains("runCatching { nested.deleteRecursively() }"))
    }

    // ---------- 1. белые «ступеньки» вместо штриха ----------

    @Test fun strokeBackupCopyIsReliable() {
        val paint = cpp("render/Paint.cpp")
        val begin = body(paint, "bool Renderer::paintBegin(")
        assertFalse("копия «до» не blit-ом напрямую", begin.contains("glBlitFramebuffer"))
        assertTrue(begin.contains("paintCopy(t->second.id, layerFbo_, backupFbo_, 0, 0, w, h)"))
        assertTrue("сверка копии со слоем", begin.contains("paintBackupMatches(w, h)"))
        assertTrue(begin.contains("paintbackup::beginSucceeded(copied, checkGl(\"paintBegin copy\"))"))
        assertTrue("ошибка - штрих закрыт", begin.contains("paintAbort(\"GL error at begin\")"))
        assertTrue(begin.indexOf("paintTexId_ = t->second.id;") < begin.indexOf("paintActive_ = true;"))
        val bake = body(paint, "void Renderer::paintBake(")
        assertFalse(bake.contains("glBlitFramebuffer"))
        assertTrue(bake.contains("paintCopy(backupTex_, backupFbo_, layerFbo_, x, y, w, h)"))
        val copy = body(paint, "bool Renderer::paintCopy(")
        assertTrue(copy.contains("glUseProgram(progCopy_)"))
        assertTrue(copy.contains("paintbackup::useShader(copyMode_)"))
        assertTrue(copy.contains("glDisable(GL_BLEND)"))
        assertTrue(paint.contains("texelFetch(uSrc, ivec2(gl_FragCoord.xy), 0)"))
        val ensure = body(paint, "bool Renderer::paintEnsureTargets(")
        assertTrue("новые цели очищаются", ensure.contains("glClear(GL_COLOR_BUFFER_BIT)") && ensure.contains("paintbackup::clearOnCreate(true)"))
        // подменённая посреди штриха текстура слоя не получает ни штампов, ни записи
        for (fn in listOf("void Renderer::paintDabs(", "bool Renderer::paintGradient(", "bool Renderer::paintEnd(", "bool Renderer::paintEndAsync("))
            assertTrue(fn, body(paint, fn).contains("if (!paintTargetValid())"))
        val r = cpp("render/Renderer.cpp")
        assertTrue("новый контекст - способ копии проверяется заново", r.contains("copyMode_ = 0; copyChecks_ = 0;"))
        assertTrue(r.contains("if (progCopy_) glDeleteProgram(progCopy_);"))
        val ci = file("../.github/workflows/android-build.yml").readText()
        assertTrue(ci.contains("app/src/test/cpp/PaintBackupPolicyTest.cpp"))
        assertTrue("и в 32-битном прогоне", ci.contains("PlaybackScalePolicyTest PaintBackupPolicyTest UploadBufferPolicyTest"))
    }

    @Test fun refusedStrokeIsReportedToTheArtist() {
        val vm = kt("ui/MainViewModel.kt")
        val down = body(vm, "private fun paintDownCore(")
        assertTrue(down.contains("gpu = gpuFor(params)\n        ) { begun ->"))
        // 0.6.0: отказ по-прежнему сообщается, теперь с точной причиной (PaintRefusal; общее сообщение - для неизвестной)
        assertTrue(down.contains("if (stroker === st) recoverPaintLayer(id, why)"))
        assertTrue(kt("domain/paint/PaintRefusal.kt").contains("const val GENERIC = \"Слой не готов к рисованию: штрих отменён, повторите\""))
    }

    // ---------- 3. Play ----------

    @Test fun autoIgnoresTicksWaitingForDrawings() {
        val vm = kt("ui/MainViewModel.kt")
        val play = body(vm, "fun play()")
        assertTrue(play.contains("Mode.AUTO && ready && playAuto.onTick(if (target >= f) target - f else 0)"))
    }

    // ---------- переводы ----------

    @Test fun translations() {
        val v = listOf("values", "values-en", "values-zh-rCN", "values-ja").associateWith { file("src/main/res/$it/strings.xml").readText() }
        assertTrue(v.getValue("values").contains("В архиве несколько проектов"))
        assertTrue(v.getValue("values").contains("Слой не готов к рисованию"))
        assertTrue(v.getValue("values-en").contains("The archive contains several projects"))
        assertTrue(v.getValue("values-en").contains("This is a web page, not a project file"))
        assertTrue(v.getValue("values-zh-rCN").contains("压缩包内有多个项目"))
        assertTrue(v.getValue("values-zh-rCN").contains("图层尚未准备好绘画"))
        assertTrue(v.getValue("values-ja").contains("アーカイブに複数のプロジェクトが含まれています"))
        assertTrue(v.getValue("values-ja").contains("レイヤーはまだ描画できません"))
        val table = kt("ui/i18n/I18nTable.kt")
        for (ru in listOf(ProjectArchive.MSG_MANY_PROJECTS, ForeignImport.MSG_EMPTY_FILE, ForeignImport.MSG_WEB_PAGE, ForeignImport.MSG_TSPROJ_BROKEN,
                "Слой не готов к рисованию: штрих отменён, повторите"))
            assertTrue(ru, table.contains(ru))
    }
}
