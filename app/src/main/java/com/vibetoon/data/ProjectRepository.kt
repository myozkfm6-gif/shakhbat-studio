package com.vibetoon.data

import android.content.Context
import android.util.Log
import com.vibetoon.domain.project.BackupMath
import com.vibetoon.domain.project.NewProjectSpec
import com.vibetoon.domain.project.ProjectData
import com.vibetoon.domain.project.ProjectArchive
import com.vibetoon.domain.project.ProjectJson
import com.vibetoon.domain.project.ProjectMeta
import java.io.File
import java.util.UUID

private const val TAG = "VT/Project"

/**
 * Проекты на диске: filesDir/projects/<id>/{project.json, assets/source.psd, thumbnail.png}.
 * Все методы блокирующие - вызывать с Dispatchers.IO. project.json пишется атомарно
 * (во временный файл, затем переименование), поэтому обрыв записи не портит проект.
 */
class ProjectRepository(context: Context) {
    private val root = File(context.filesDir, "projects").apply { mkdirs() }

    private fun dir(id: String) = File(root, id)
    private fun jsonFile(id: String) = File(dir(id), "project.json")

    fun assetFile(id: String): File = File(dir(id), "assets/source.psd").also { it.parentFile?.mkdirs() }
    fun thumbnailFile(id: String): File = File(dir(id), "thumbnail.png")

    /** Файл медиа в папке проекта: assets/<имя>. */
    fun mediaFile(id: String, name: String): File = File(dir(id), "assets/$name").also { it.parentFile?.mkdirs() }

    /** Файл по относительному пути из project.json (например assets/m100000.png). */
    fun fileOf(id: String, relative: String): File = File(dir(id), relative)

    /** Папка assets проекта (библиотека ассетов). */
    fun mediaDir(id: String): File = File(dir(id), "assets").also { it.mkdirs() }

    /**
     * Все проекты, новые правки сверху. Повреждённые проекты пропускаются.
     * Спринт 46: заголовок проекта кэшируется по времени изменения и размеру project.json - повторный вход на экран
     * проектов не разбирает заново JSON всех проектов (раньше список и баннер урока пропадали на несколько секунд).
     */
    fun list(): List<ProjectMeta> =
        (root.listFiles { f -> f.isDirectory }.orEmpty()).mapNotNull { d ->
            val f = File(d, "project.json")
            if (!f.exists()) return@mapNotNull null
            val stamp = f.lastModified() to f.length()
            metaCache[d.name]?.takeIf { it.first == stamp }?.let { return@mapNotNull it.second }
            // спринт 52: только заголовок (поля верхнего уровня), слои и ключи пропускаются без разбора
            ProjectJson.decodeMeta(f.readText()).onFailure { Log.w(TAG, "skip ${d.name}: ${it.message}") }
                .getOrNull()?.also { metaCache[d.name] = stamp to it }
        }.sortedByDescending { it.updatedAt }

    /** Спринт 46: id папки проекта -> (время изменения и размер project.json, заголовок). */
    private val metaCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Pair<Long, Long>, ProjectMeta>>()

    fun load(id: String): Result<ProjectData> = runCatching {
        val f = jsonFile(id)
        if (!f.exists()) error("Проект не найден")
        ProjectJson.decode(f.readText()).getOrThrow()
    }

    fun create(spec: NewProjectSpec): ProjectMeta {
        val now = System.currentTimeMillis()
        val meta = ProjectMeta(
            id = UUID.randomUUID().toString().take(8),
            name = spec.name.ifBlank { com.vibetoon.ui.i18n.defaultName(appContext, "Новый проект") },
            width = spec.width,
            height = spec.height,
            fps = com.vibetoon.domain.anim.FrameRates.clamp(spec.fps),
            background = spec.background,
            createdAt = now,
            updatedAt = now
        )
        save(ProjectData(meta))
        return meta
    }

    /** Готовый урок создаётся на IO без GL; сохранённый пользовательский проект не перезаписывается. */
    fun createStarter(id: String): ProjectMeta {
        load(id).getOrNull()?.let { return it.meta }
        val data = com.vibetoon.domain.project.StarterProject.data(id, System.currentTimeMillis())
        com.vibetoon.domain.project.StarterProject.shapes.forEachIndexed { i, shape ->
            val bmp = android.graphics.Bitmap.createBitmap(512, 512, android.graphics.Bitmap.Config.ARGB_8888)
            try {
                val canvas = android.graphics.Canvas(bmp)
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = shape.color
                    style = android.graphics.Paint.Style.FILL
                }
                for (polygon in com.vibetoon.domain.paint.ShapeMath.polygons(shape.kind)) {
                    val path = android.graphics.Path()
                    for (n in polygon.indices step 2) {
                        if (n == 0) path.moveTo(polygon[n] * 512, polygon[n + 1] * 512)
                        else path.lineTo(polygon[n] * 512, polygon[n + 1] * 512)
                    }
                    path.close()
                    canvas.drawPath(path, paint)
                }
                mediaFile(id, "m${data.media[i].id}.png").outputStream().use {
                    check(bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
                }
            } finally { bmp.recycle() }
        }
        save(data)
        return data.meta
    }

    // 0.4.4: project.json пишется потоком (ProjectJson.encodeTo) - без строки и копии в байтах на весь файл
    fun save(data: ProjectData) = writeJsonStream(data.meta.id) { w -> ProjectJson.encodeTo(data, w) }

    /**
     * Атомарная запись project.json. Спринт 52: под общей блокировкой - быстрый перенос в папку и обратно (или перенос
     * во время автосохранения) больше не пишут один и тот же project.json.tmp одновременно.
     */
    private fun writeJson(id: String, text: String) = synchronized(writeLock) {
        dir(id).mkdirs()
        // На Android rename в одном каталоге атомарно заменяет цель. При ошибке старый JSON не трогается, а
        // спринт 63: недописанный project.json.tmp удаляется (раньше оставался после «нет места»)
        com.vibetoon.domain.project.SafeFiles.writeAtomically(jsonFile(id), File(dir(id), "project.json.tmp"), text.toByteArray(Charsets.UTF_8))
    }

    /** 0.4.4: то же, что [writeJson], но текст пишется прямо в project.json.tmp (UTF-8, буфер 64 КБ). */
    private fun writeJsonStream(id: String, write: (java.io.Writer) -> Unit) = synchronized(writeLock) {
        dir(id).mkdirs()
        com.vibetoon.domain.project.SafeFiles.writeAtomicallyStreaming(jsonFile(id), File(dir(id), "project.json.tmp"), write = write)
    }

    private companion object {
        /** Одна блокировка на все экземпляры: экран проектов и редактор держат свои репозитории. */
        val writeLock = Any()
    }

    /** Подготовленный API для copy-on-write: вызывающий сериализует доступ к проекту. */
    fun saveWithRasterVersion(data: ProjectData, layerId: Int, writePng: (File) -> Unit, verifyPng: (File) -> Boolean): ProjectData {
        require(data.media.count { it.id == layerId } == 1)
        val layer = data.media.single { it.id == layerId }
        require(layer.kind == com.vibetoon.domain.project.MediaKind.IMAGE && layer.cells.isEmpty())
        var committed: ProjectData? = null
        com.vibetoon.domain.project.VersionedRasterFiles.publish(dir(data.meta.id), writePng, verifyPng) { path ->
            data.copy(media = data.media.map { if (it.id == layerId) it.copy(file = path) else it }).also { committed = it }
                .let(ProjectJson::encode)
        }
        return checkNotNull(committed)
    }

    fun rename(id: String, name: String) {
        val clean = com.vibetoon.domain.project.ProjectListMath.cleanProjectName(name)
        if (clean.isEmpty()) return
        patchMeta(id, mapOf("name" to clean, "updatedAt" to System.currentTimeMillis())) { it.copy(name = clean) }
    }

    /**
     * Спринт 52: правка полей заголовка (папка, имя) прямо в тексте project.json: без разбора слоёв и ключей и без
     * повторной сериализации всего проекта. Кэш заголовков и размеров обновляется сразу - следующий list() не читает
     * этот проект заново. Если текст не распознан - прежний путь (полное чтение и запись). Возвращает новый заголовок.
     */
    private fun patchMeta(id: String, values: Map<String, Any?>, change: (ProjectMeta) -> ProjectMeta): ProjectMeta? = synchronized(writeLock) {
        val f = jsonFile(id)
        if (!f.exists()) return null
        val text = f.readText()
        val old = ProjectJson.decodeMeta(text).getOrNull() ?: return null
        val now = (values["updatedAt"] as? Long)?.let { change(old).copy(updatedAt = it) } ?: change(old)
        if (now == old) return old
        val stamp0 = f.lastModified() to f.length()
        val patched = ProjectJson.withTopLevel(text, values)
        if (patched != null && ProjectJson.decodeMeta(patched).getOrNull() == now) writeJson(id, patched)
        else {
            Log.w(TAG, "meta patch fallback for $id")
            val data = load(id).getOrNull() ?: return null
            writeJsonStream(id) { w -> ProjectJson.encodeTo(data.copy(meta = now), w) }
        }
        val stamp1 = f.lastModified() to f.length()
        metaCache[id] = stamp1 to now
        val assets = File(dir(id), "assets").lastModified()
        sizes.update(id, SizeStamp(stamp0.first, stamp0.second, assets), SizeStamp(stamp1.first, stamp1.second, assets)) { it - stamp0.second + stamp1.second }
        now
    }

    /** Копия проекта целиком (файлы и project.json с новым id); возвращает id копии. */
    fun duplicate(id: String): String? {
        val src = dir(id)
        if (!src.isDirectory) return null
        val data = load(id).getOrNull() ?: return null
        val newId = UUID.randomUUID().toString().take(8)
        val now = System.currentTimeMillis()
        try {
            src.copyRecursively(dir(newId), overwrite = true)
            File(dir(newId), "project.json.tmp").delete()
            save(data.copy(meta = data.meta.copy(id = newId, name = com.vibetoon.ui.i18n.defaultName(appContext, "${data.meta.name} (копия)"), createdAt = now, updatedAt = now)))
        } catch (e: Exception) {
            // спринт 61: нет места или файл не читается - недоделанная копия не остаётся в списке проектов
            runCatching { dir(newId).deleteRecursively() }
            throw e
        }
        return newId
    }

    fun delete(id: String) {
        dir(id).deleteRecursively()
        metaCache.remove(id)
        sizes.remove(id)
    }

    /** Размер проекта на диске, байты. */
    /** Размер проекта без экспортов (готовые видео/GIF/PSD лежат отдельно и не должны раздувать карточку и сортировку по размеру). */
    fun sizeOf(id: String): Long {
        val root = dir(id)
        val json = jsonFile(id)
        // спринт 52: размер пересчитывается, только если project.json или состав assets поменялись (раньше - обход папок
        // ВСЕХ проектов при каждом обновлении экрана проектов, в том числе после переноса одного проекта в папку)
        val stamp = SizeStamp(json.lastModified(), json.length(), File(root, "assets").lastModified())
        return sizes.get(id, stamp) {
            val exports = java.io.File(root, "exports")
            root.walkTopDown().filter { it.isFile && !it.startsWith(exports) }.sumOf { it.length() }
        }
    }

    private data class SizeStamp(val jsonTime: Long, val jsonLength: Long, val assetsTime: Long)
    private val sizes = com.vibetoon.domain.perf.StampCache<String, SizeStamp, Long>()

    /** Спринт 52: перенос в папку - правка одного поля заголовка, без разбора и перезаписи всего проекта. */
    fun moveToFolder(id: String, folder: String): ProjectMeta? =
        patchMeta(id, mapOf("folder" to folder.ifEmpty { null })) { it.copy(folder = folder) }

    /** Кэш, который пересоздаётся сам: волны звука (.wave) и миниатюра проекта. Возвращает освобождённые байты. */
    fun clearCache(): Long {
        var freed = 0L
        for (d in root.listFiles { f -> f.isDirectory }.orEmpty()) {
            d.walkTopDown().filter { it.isFile && (it.name.endsWith(".wave") || (it.name.endsWith(".tmp") && it.name != "project.json.tmp" && !it.name.startsWith("project.") && !it.name.startsWith("raster_"))) }.forEach { freed += it.length(); it.delete() }
        }
        return freed
    }

    /** PNG не удаляем: на них может ссылаться активная история или незавершённая запись. */
    fun orphans(id: String): List<File> {
        val json = jsonFile(id).takeIf { it.exists() }?.readText() ?: return emptyList()
        val assets = File(dir(id), "assets")
        return assets.walkTopDown().filter { it.isFile && it.name != "source.psd" && !it.name.endsWith(".png", ignoreCase = true) && !it.name.endsWith(".wave") && !json.contains(it.name) }.toList()
    }

    /** Удаляет осиротевшие ассеты всех проектов; возвращает (число файлов, байты). */
    fun deleteOrphans(): Pair<Int, Long> {
        var n = 0; var bytes = 0L
        for (d in root.listFiles { f -> f.isDirectory }.orEmpty()) {
            for (f in orphans(d.name)) { bytes += f.length(); if (f.delete()) n++ }
        }
        return n to bytes
    }

    private val appContext = context.applicationContext
    private val fontsDir get() = File(appContext.filesDir, "fonts")
    private val importRoot get() = File(appContext.filesDir, "import_tmp")

    /**
     * Резервная копия: ZIP проекта (.tsproj) с манифестом; экспорты и временные файлы не входят.
     * Пакет 13: формат 2 - в архив кладутся и импортированные шрифты, которые использует текст проекта (fonts/).
     */
    fun exportBackup(id: String, out: java.io.OutputStream) {
        val src = dir(id)
        val data = load(id).getOrNull()
        java.util.zip.ZipOutputStream(out.buffered()).use { z ->
            z.putNextEntry(java.util.zip.ZipEntry(BackupMath.MANIFEST))
            val manifest = if (data != null) ProjectArchive.manifest(ProjectJson.VERSION, data.meta.name) else BackupMath.manifest()
            z.write(manifest.toByteArray()); z.closeEntry()
            for (f in src.walkTopDown().filter { it.isFile }) {
                val rel = f.relativeTo(src).invariantSeparatorsPath
                if (!BackupMath.included(rel)) continue
                z.putNextEntry(java.util.zip.ZipEntry(rel))
                f.inputStream().use { it.copyTo(z) }
                z.closeEntry()
            }
            if (data != null) for (name in ProjectArchive.usedFontFiles(data)) {
                val f = File(fontsDir, name)
                if (!f.isFile) continue
                z.putNextEntry(java.util.zip.ZipEntry(ProjectArchive.FONTS_DIR + name))
                f.inputStream().use { it.copyTo(z) }
                z.closeEntry()
            }
        }
    }

    /** Результат импорта: готовый проект или PSD, для которого вызывающий создаёт новый проект. */
    sealed interface Imported {
        data class Project(val report: ProjectArchive.Report) : Imported
        data class Psd(val width: Int, val height: Int) : Imported
    }

    /** Остатки прерванного импорта (приложение закрыли посреди распаковки). */
    fun cleanStaleImports() { runCatching { importRoot.deleteRecursively() } }

    /**
     * Пакет 13: импорт проекта (.tsproj / .zip / project.json; PSD - распознаётся). Проект распаковывается во временную
     * папку, проверяется (версия, project.json, отсутствующие файлы), получает новый id и неповторяющееся имя и только
     * потом целиком появляется в списке. Существующие проекты не меняются. Ошибки - [ProjectArchive.ImportException].
     */
    fun importProject(open: () -> java.io.InputStream, existingNames: Collection<String>, fileName: String = ""): Imported {
        val head = ByteArray(32)
        val n = try {
            open().use { s -> var r = 0; while (r < head.size) { val k = s.read(head, r, head.size - r); if (k < 0) break; r += k }; r }
        } catch (e: java.io.IOException) { throw ProjectArchive.ImportException(ProjectArchive.Reason.READ_FAILED, e) }
        val kind = ProjectArchive.detect(head, n)
        if (kind == ProjectArchive.Kind.PSD) {
            val (w, h) = ProjectArchive.psdSize(head) ?: throw ProjectArchive.ImportException(ProjectArchive.Reason.DAMAGED)
            return Imported.Psd(w, h)
        }
        // 0.5.1: пустой файл, веб-страница, испорченный .tsproj - каждый со своей подсказкой (раньше - «формат не распознан»)
        if (kind == ProjectArchive.Kind.UNKNOWN) throw ProjectArchive.ImportException(ProjectArchive.Reason.NOT_PROJECT, null,
            com.vibetoon.domain.project.foreign.ForeignImport.rawMessage(fileName, head, n))
        val staging = File(importRoot, UUID.randomUUID().toString().take(12))
        val converted = File(importRoot, staging.name + "-p")
        val nested = File(importRoot, staging.name + "-n")   // 0.5.1: распакованный «проект в архиве»
        return try {
            staging.mkdirs()
            val input = try { open() } catch (e: Exception) { throw ProjectArchive.ImportException(ProjectArchive.Reason.READ_FAILED, e) }
            var foreign: com.vibetoon.domain.project.foreign.ForeignImport.Result? = null
            input.use { s ->
                if (kind == ProjectArchive.Kind.ZIP) {
                    // пакет 28: ZIP сначала во временный файл - центральный каталог читает и ZIP64, и записи Procreate
                    val zip = File(importRoot, staging.name + ".zip")
                    try {
                        zip.outputStream().use { s.copyTo(it, 64 * 1024) }
                        try { ProjectArchive.unzipFile(zip, staging) } catch (e: ProjectArchive.ImportException) {
                            if (e.reason != ProjectArchive.Reason.DAMAGED) throw e
                            staging.deleteRecursively(); staging.mkdirs()
                            zip.inputStream().use { z -> ProjectArchive.unzip(z, staging) }
                        }
                    } finally { zip.delete() }
                } else {
                    // 0.7.8: не больше предела в памяти - огромный файл отклоняется до чтения целиком (тот же отказ TOO_LARGE)
                    val bytes = com.vibetoon.domain.project.SafeFiles.readCapped(s, 64 * 1024 * 1024)
                        ?: throw ProjectArchive.ImportException(ProjectArchive.Reason.TOO_LARGE)
                    val text = bytes.toString(Charsets.UTF_8)
                    if (kind == ProjectArchive.Kind.XML) {
                        // спринт 36: SVG - векторный проект; другой XML - понятный отказ
                        if (!com.vibetoon.domain.vector.SvgImport.looksLike(text)) throw ProjectArchive.ImportException(ProjectArchive.Reason.NOT_PROJECT, null,
                            com.vibetoon.domain.project.foreign.ForeignImport.xmlMessage(fileName, text))
                        val name = fileName.ifBlank { "drawing.svg" }.substringAfterLast('/').let { if (it.lowercase().endsWith(".svg")) it else "$it.svg" }
                        File(staging, name).writeBytes(bytes)
                    } else if (com.vibetoon.domain.project.foreign.LottieImport.looksLike(text.trimStart('\uFEFF'))) {
                        val name = fileName.ifBlank { "animation.json" }.let { if (it.lowercase().endsWith(".json")) it else "$it.json" }
                        File(staging, name.substringAfterLast('/')).writeBytes(bytes)
                    } else File(staging, "project.json").writeBytes(bytes)
                }
            }
            // 0.5.1: «проект в архиве» (Проект.zip -> Проект.tsproj, так файл часто приходит из мессенджера) - вложенный
            // архив распаковывается ещё раз (один уровень, те же лимиты); несколько проектов - понятный отказ
            var unpacked = staging
            if (kind == ProjectArchive.Kind.ZIP && ProjectArchive.locateRoot(staging) == null) {
                ProjectArchive.nestedArchive(staging)?.let { inner ->
                    nested.mkdirs()
                    try { ProjectArchive.unzipFile(inner, nested) } catch (e: ProjectArchive.ImportException) {
                        if (e.reason != ProjectArchive.Reason.DAMAGED) throw e
                        nested.deleteRecursively(); nested.mkdirs()
                        inner.inputStream().use { z -> ProjectArchive.unzip(z, nested) }
                    }
                    Log.i(TAG, "import: project found inside archive entry ${inner.name}")
                    staging.deleteRecursively()   // место на диске: внешний архив больше не нужен
                    unpacked = nested
                }
            }
            val root = ProjectArchive.locateRoot(unpacked) ?: run {
                // пакет 28: не проект VibeToon - пробуем форматы других приложений (Procreate, Lottie, ORA, кадры...)
                foreign = com.vibetoon.domain.project.foreign.ForeignImport.toProjectDir(
                    com.vibetoon.domain.project.foreign.ForeignImport.DirSource(unpacked), converted, fileName)
                unpacked.deleteRecursively()
                converted
            }
            var newId: String
            do { newId = UUID.randomUUID().toString().take(8) } while (dir(newId).exists())
            val report0 = ProjectArchive.prepare(root, newId, System.currentTimeMillis(), existingNames)
                .let { r -> foreign?.let { f -> r.copy(app = f.app, notes = f.notes) } ?: r }
            val archiveFonts = File(root, "fonts").takeIf { it.isDirectory } ?: File(unpacked, "fonts").takeIf { it.isDirectory }
            val (restored, fontsMissing) = ProjectArchive.restoreFonts(archiveFonts, fontsDir, ProjectArchive.usedFontFiles(report0.data))
            File(root, "fonts").deleteRecursively()
            File(root, BackupMath.MANIFEST).delete()
            File(root, "project.json.tmp").delete()
            // project.json переписывается текущим форматом (новый id, имя, время), затем папка целиком встаёт на место
            val json = File(root, "project.json")
            com.vibetoon.domain.project.SafeFiles.writeAtomically(json, File(root, "project.json.new"), ProjectJson.encode(report0.data).toByteArray(Charsets.UTF_8), sync = false)
            // спринт 63: оборванная копия папки (другой том, нет места) удаляется целиком - полупроект в списке не появится
            val target = dir(newId)
            com.vibetoon.domain.project.SafeFiles.moveDir(root, target)
            if (!File(target, "project.json").isFile) { runCatching { target.deleteRecursively() }; throw ProjectArchive.ImportException(ProjectArchive.Reason.DAMAGED) }
            Log.i(TAG, "imported ${report0.data.meta.name} as $newId (v${report0.sourceVersion}, missing ${report0.missing.size}, fonts +$restored)")
            Imported.Project(report0.copy(fontsRestored = restored, fontsMissing = fontsMissing))
        } catch (e: ProjectArchive.ImportException) {
            throw e
        } catch (e: java.io.IOException) {
            throw ProjectArchive.ImportException(if (ProjectArchive.isNoSpace(e)) ProjectArchive.Reason.NO_SPACE else ProjectArchive.Reason.READ_FAILED, e)
        } catch (e: OutOfMemoryError) {
            throw ProjectArchive.ImportException(ProjectArchive.Reason.TOO_LARGE, e)
        } catch (e: StackOverflowError) {
            // спринт 63: очень глубоко вложенные данные чужого формата - понятный отказ, а не вылет
            throw ProjectArchive.ImportException(ProjectArchive.Reason.DAMAGED, e)
        } catch (e: RuntimeException) {
            Log.w(TAG, "import failed", e)
            throw ProjectArchive.ImportException(if (ProjectArchive.isNoSpace(e)) ProjectArchive.Reason.NO_SPACE else ProjectArchive.Reason.DAMAGED, e)
        } finally {
            runCatching { staging.deleteRecursively() }
            runCatching { nested.deleteRecursively() }
            runCatching { converted.deleteRecursively() }
        }
    }
}
