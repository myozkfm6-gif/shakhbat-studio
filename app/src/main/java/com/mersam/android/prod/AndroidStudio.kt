package com.mersam.android.prod

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.mersam.android.PrimCanvas
import com.mersam.android.media.Audio
import com.mersam.android.media.GifWriter
import com.mersam.android.media.Mp4Writer
import com.mersam.android.media.Speech
import com.mersam.art.FrameRenderer
import com.mersam.art.Picture
import com.mersam.art.Rigging
import com.mersam.makari.FrameRef
import com.mersam.makari.Production
import com.mersam.makari.Stage
import com.mersam.makari.Studio
import com.vibetoon.data.ProjectRepository
import com.vibetoon.domain.anim.SceneRange
import com.vibetoon.domain.project.BONE_ID_BASE
import com.vibetoon.domain.project.Bone
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.MEDIA_ID_BASE
import com.vibetoon.domain.project.MediaItem
import com.vibetoon.domain.project.MediaKind
import com.vibetoon.domain.project.NewProjectSpec
import java.io.File

/**
 * تنفيذ مراحل الإنتاج على أندرويد: كل إطار يُرسم طبقات منفصلة (خلفية، كل شخصية، الحوار) تُحفظ في مشروع المحرك
 * القابل للتعديل، ويُركّب منها إطار الفيديو (JPEG). التصدير يقرأ الإطارات واحداً واحداً (ذاكرة ثابتة مهما طال الفيديو).
 */
class AndroidStudio(private val context: Context, private val store: ProductionStore, private val onProgress: (Production, Stage, String) -> Unit) : Studio {
    private val repo = ProjectRepository(context)
    private var layerBmp: Bitmap? = null
    private var frameBmp: Bitmap? = null

    fun dir(p: Production) = store.dir(p.id)
    private fun framesDir(p: Production) = File(dir(p), "frames").apply { mkdirs() }
    fun frameFile(p: Production, i: Int) = File(framesDir(p), "f%05d.jpg".format(i))
    private fun audioFile(p: Production, shot: Int) = File(dir(p), "audio/shot_$shot.wav")

    override fun progress(p: Production, stage: Stage, detail: String) = onProgress(p, stage, detail)

    override fun save(p: Production) = store.save(p)

    override fun storyboard(p: Production, boards: List<Pair<String, Picture>>) {
        val d = File(dir(p), "storyboard").apply { deleteRecursively(); mkdirs() }
        boards.forEachIndexed { i, (_, pic) -> png(PrimCanvas.bitmap(pic), File(d, "b%02d.png".format(i))) }
    }

    override fun references(p: Production, refs: List<Pair<String, Picture>>) {
        val d = File(dir(p), "refs").apply { deleteRecursively(); mkdirs() }
        refs.forEachIndexed { i, (_, pic) -> png(PrimCanvas.bitmap(pic, scale = 1f), File(d, "r%02d.png".format(i))) }
        File(d, "names.txt").writeText(refs.joinToString("\n") { it.first })
    }

    override fun speech(p: Production, shot: Int, step: Float): FloatArray? {
        val s = p.story.shots[shot]
        val sp = Speech(context)
        try {
            val canSpeak = s.lines.isNotEmpty() && sp.open()
            if (s.lines.isNotEmpty() && !canSpeak) p.note((sp.unavailableReason ?: "لا يوجد نطق") + " — الحوار يظهر بالفقاعات والفم يتحرك حسب النص، والمؤثرات تبقى")
            val frames = Math.round(s.seconds * p.output.fps)
            val len = (frames.toLong() * Audio.RATE / p.output.fps).toInt()
            val mix = FloatArray(len)
            val tmp = File(context.cacheDir, "tts_${p.id}.wav")
            if (canSpeak) {
                val newLines = ArrayList<com.mersam.art.Line>()
                var cursor = 0f
                for (l in s.lines) {
                    val pcm = runCatching { sp.say(l.text, l.speaker, tmp) }.getOrElse { p.note("تعذر نطق سطر: ${it.message}"); null }
                    if (pcm == null) { newLines += l; continue }
                    val start = maxOf(l.start, cursor)
                    val dur = pcm.size / Audio.RATE.toFloat()
                    Audio.mix(mix, pcm, (start * Audio.RATE).toInt())
                    val end = minOf(s.seconds, start + dur)
                    newLines += l.copy(start = start, end = maxOf(end, start + 0.3f))
                    cursor = end + 0.15f
                }
                tmp.delete()
                // الحوار يأخذ توقيته الحقيقي من الصوت المنطوق حتى تتطابق حركة الفم
                replaceShot(p, shot, s.copy(lines = newLines))
            }
            for (fx in s.sfx) Audio.mix(mix, Audio.sfx(fx), 0, 0.6f)
            if (!canSpeak && s.sfx.isEmpty()) return null
            Audio.writeWav(audioFile(p, shot), Audio.toPcm(mix))
            return if (canSpeak) Audio.envelope(mix, step) else null
        } finally { sp.close() }
    }

    private fun replaceShot(p: Production, index: Int, shot: com.mersam.art.Shot) {
        var k = 0
        p.story = p.story.copy(scenes = p.story.scenes.map { sc -> sc.copy(shots = sc.shots.map { if (k++ == index) shot else it }) })
    }

    // ------------------------------------------------------------------ الإطارات والطبقات

    private fun projectId(p: Production): String {
        p.projectId?.let { if (repo.thumbnailFile(it).parentFile?.isDirectory == true) return it }
        val meta = repo.create(NewProjectSpec(p.story.title.take(40), p.output.width, p.output.height, p.output.fps, 0xFFFFFFFFL))
        p.projectId = meta.id
        store.save(p)
        return meta.id
    }

    private fun layerName(p: Production, frame: Int, layer: String) = "mersam/${layer}_%05d.png".format(frame)

    override fun frame(p: Production, f: FrameRef, frame: FrameRenderer.Frame) {
        val pid = projectId(p)
        val w = p.output.width; val h = p.output.height
        val out = frameBmp?.takeIf { it.width == w && it.height == h } ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { frameBmp = it }
        val c = Canvas(out)
        c.drawColor(frame.picture.background ?: 0xFFFFFFFF.toInt())
        for (l in frame.layers) {
            val b = PrimCanvas.layer(w, h, l.inks, l.labels, layerBmp).also { layerBmp = it }
            c.drawBitmap(b, 0f, 0f, null)
            // طبقات المشروع: الخلفية كل إطار فيه حركة كاميرا أو أول إطار باللقطة؛ الشخصيات والحوار كل إطار
            val shot = p.story.shots.getOrNull(f.shot)
            val camMoves = shot != null && (shot.camera.zoom0 != shot.camera.zoom1 || shot.camera.pan0 != shot.camera.pan1 || shot.camera.shake > 0f)
            if (l.id != "bg" || f.cut || camMoves) png(b, repo.mediaFile(pid, layerName(p, f.index, l.id)))
        }
        jpeg(out, frameFile(p, f.index))
    }

    // ------------------------------------------------------------------ تركيب المشروع

    override fun assemble(p: Production) {
        val pid = projectId(p)
        val data = repo.load(pid).getOrThrow()
        val n = p.frames.size
        val w = p.output.width.toFloat(); val h = p.output.height.toFloat()
        val empty = "assets/mersam/empty.png"
        if (!repo.fileOf(pid, empty).exists()) png(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888), repo.mediaFile(pid, "mersam/empty.png"))
        val ids = LinkedHashMap<String, String>()   // معرف الطبقة → الاسم
        ids["bg"] = "الخلفية"
        for (c in p.story.characters) ids[c] = p.spec(c).nameAr
        ids["dialog"] = "الحوار"
        var nextId = MEDIA_ID_BASE
        val media = ArrayList<MediaItem>()
        for ((lid, name) in ids) {
            val cells = ArrayList<FrameCell>()
            var last: String? = null
            for (f in p.frames) {
                val rel = "assets/" + layerName(p, f.index, lid)
                val file = if (repo.fileOf(pid, rel).exists()) rel else if (lid == "bg") last ?: empty else empty
                if (file != last) { cells += FrameCell(f.index, file); last = file }
            }
            if (cells.all { it.file == empty }) continue
            media += MediaItem(nextId++, MediaKind.IMAGE, name, cells.first().file, p.output.width, p.output.height, 0f, 0f, w, h, cells = cells)
        }
        // الصوت: كل اللقطات في ملف واحد
        val audio = mergedAudio(p)
        if (audio != null) {
            val rel = "assets/mersam/audio.wav"
            audio.copyTo(repo.fileOf(pid, rel), overwrite = true)
            media += MediaItem(nextId++, MediaKind.AUDIO, "الحوار والمؤثرات", rel, durationMs = n * 1000L / p.output.fps)
        }
        var bones = emptyList<Bone>(); val links = HashMap<Int, Int>()
        if (p.isCharacterPack) {
            // طبقات الأجزاء بوضعية الربط + طبقة عظام + ربط كل طبقة بعظمتها
            val rig = Rigging.build(p.spec(p.story.characters.first()), p.output.width, p.output.height, p.output.level)
            val layerIds = HashMap<String, Int>()
            for (l in rig.layers) {
                val rel = "mersam/rig_${l.id}.png"
                png(PrimCanvas.layer(p.output.width, p.output.height, l.inks, emptyList()), repo.mediaFile(pid, rel))
                val id = nextId++; layerIds[l.id] = id
                media += MediaItem(id, MediaKind.IMAGE, "جزء: ${l.nameAr}", "assets/$rel", p.output.width, p.output.height, 0f, 0f, w, h)
            }
            val bonesLayer = nextId++
            media += MediaItem(bonesLayer, MediaKind.BONES, "عظام ${p.spec(p.story.characters.first()).nameAr}", "")
            val boneIds = rig.bones.mapIndexed { i, b -> b.id to (BONE_ID_BASE + i) }.toMap()
            bones = rig.bones.map { b -> Bone(boneIds[b.id]!!, b.nameAr, b.head.x, b.head.y, b.tail.x, b.tail.y, layer = bonesLayer) }
            for (b in rig.bones) links[boneIds[b.id]!!] = b.parent?.let { boneIds[it] } ?: bonesLayer
            for ((layer, bone) in rig.bind) { val li = layerIds[layer] ?: continue; links[li] = boneIds[bone]!! }
        }
        var start = 0; var sid = 1
        val scenes = p.story.scenes.map { sc ->
            val count = p.frames.count { f -> f.shot in sc.shots.indices.map { it + p.story.shots.indexOf(sc.shots.first()) } }
            SceneRange(sid++, sc.title, start, (start + count - 1).coerceAtLeast(start)).also { start += count }
        }
        val markers = p.frames.filter { it.cut }.map { it.index }
        val meta = data.meta.copy(name = p.story.title.take(40), width = p.output.width, height = p.output.height, fps = p.output.fps, durationFrames = n.coerceAtLeast(1), updatedAt = System.currentTimeMillis())
        repo.save(data.copy(meta = meta, media = media, bones = bones, links = links, scenes = if (p.isCharacterPack || !p.isMotion) emptyList() else scenes, markers = markers))
        // صورة مصغرة للمشروع من منتصف العمل
        frameFile(p, n / 2).takeIf { it.exists() }?.let { f -> BitmapFactory.decodeFile(f.absolutePath)?.let { b -> val s = Bitmap.createScaledBitmap(b, 480, 480 * b.height / b.width, true); png(s, repo.thumbnailFile(pid)); if (s !== b) s.recycle(); b.recycle() } }
    }

    private fun mergedAudio(p: Production): File? {
        if (p.envelopes.isEmpty() && p.story.shots.all { it.sfx.isEmpty() }) return null
        val parts = ArrayList<ShortArray>()
        p.story.shots.forEachIndexed { i, s ->
            val frames = p.frames.count { it.shot == i }
            val len = (frames.toLong() * Audio.RATE / p.output.fps).toInt()
            val f = audioFile(p, i)
            val pcm = if (f.exists()) Audio.readWav(f) else {
                val mix = FloatArray(len); for (fx in s.sfx) Audio.mix(mix, Audio.sfx(fx), 0, 0.6f); Audio.toPcm(mix)
            }
            parts += if (pcm.size >= len) pcm.copyOf(len) else pcm.copyOf(len)
        }
        val all = ShortArray(parts.sumOf { it.size }); var o = 0
        for (x in parts) { x.copyInto(all, o); o += x.size }
        val out = File(dir(p), "audio/all.wav"); Audio.writeWav(out, all)
        return out
    }

    // ------------------------------------------------------------------ التصدير

    override fun export(p: Production): String {
        val outDir = File(dir(p), "out").apply { mkdirs() }
        val name = safeName(p.story.title) + "_" + p.id.takeLast(4)
        var main = ""
        val still = !p.isMotion
        if (still) {
            val f = File(outDir, "$name.png")
            BitmapFactory.decodeFile(frameFile(p, 0).absolutePath)?.let { png(it, f) } ?: error("الإطار المرسوم غير موجود")
            main = publish(f, "image/png", Environment.DIRECTORY_PICTURES)
            return main
        }
        val formats = p.output.formats.ifEmpty { listOf("mp4") }
        if ("mp4" in formats) {
            val f = File(outDir, "$name.mp4")
            val w = p.output.width and 1.inv(); val h = p.output.height and 1.inv()
            val mw = Mp4Writer(f, w, h, p.output.fps)
            try {
                mergedAudio(p)?.takeIf { p.output.audio }?.let { mw.setAudio(Audio.readWav(it), Audio.RATE) }
                mw.start()
                val opts = BitmapFactory.Options().apply { inMutable = false }
                for (fr in p.frames) {
                    val b = BitmapFactory.decodeFile(frameFile(p, fr.index).absolutePath, opts) ?: error("الإطار ${fr.index + 1} مفقود، أعد مرحلة الرسم")
                    val bb = if (b.width != w || b.height != h) Bitmap.createScaledBitmap(b, w, h, true) else b
                    mw.frame(bb)
                    if (bb !== b) bb.recycle(); b.recycle()   // إطار واحد بالذاكرة بكل لحظة
                    if (fr.index % 24 == 0) onProgress(p, Stage.EXPORT, "ترميز الفيديو ${fr.index + 1}/${p.frames.size}")
                }
                mw.finish()
            } catch (e: Throwable) { mw.release(); throw e }
            main = publish(f, "video/mp4", Environment.DIRECTORY_MOVIES)
        }
        if ("gif" in formats) {
            val f = File(outDir, "$name.gif")
            val step = maxOf(1, p.output.fps / 10)
            GifWriter(f, 100 * step / p.output.fps).use { g ->
                for (fr in p.frames.filter { it.index % step == 0 }) {
                    val b = BitmapFactory.decodeFile(frameFile(p, fr.index).absolutePath) ?: continue
                    val s = Bitmap.createScaledBitmap(b, 480, 480 * b.height / b.width, true)
                    g.frame(s); if (s !== b) s.recycle(); b.recycle()
                }
            }
            val path = publish(f, "image/gif", Environment.DIRECTORY_PICTURES); if (main.isEmpty()) main = path
        }
        if ("png" in formats) {
            val d = File(outDir, "${name}_png").apply { mkdirs() }
            for (fr in p.frames) BitmapFactory.decodeFile(frameFile(p, fr.index).absolutePath)?.let { png(it, File(d, "%05d.png".format(fr.index + 1))); it.recycle() }
            if (main.isEmpty()) main = d.absolutePath
        }
        if ("wav" in formats) mergedAudio(p)?.let { val f = File(outDir, "$name.wav"); it.copyTo(f, true); publish(f, "audio/wav", Environment.DIRECTORY_MUSIC) }
        return main
    }

    private fun safeName(s: String) = s.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").take(40).ifBlank { "mersam" }

    /** ينسخ الملف إلى المعرض/الأفلام بمجلد «استوديو مرسام» ويرجع المسار المحلي. */
    private fun publish(f: File, mime: String, dirType: String): String {
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, f.name); put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "$dirType/ShakhbatStudio"); put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val coll = when { mime.startsWith("video") -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI; mime.startsWith("audio") -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI; else -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI }
                val uri = context.contentResolver.insert(coll, values) ?: return@runCatching
                context.contentResolver.openOutputStream(uri)?.use { o -> f.inputStream().use { it.copyTo(o) } }
                values.clear(); values.put(MediaStore.MediaColumns.IS_PENDING, 0); context.contentResolver.update(uri, values, null, null)
            }
        }
        return f.absolutePath
    }

    private fun png(b: Bitmap, f: File) { f.parentFile?.mkdirs(); val t = File(f.path + ".tmp"); t.outputStream().use { check(b.compress(Bitmap.CompressFormat.PNG, 100, it)) { "تعذر حفظ الصورة (المساحة؟)" } }; check(t.renameTo(f)) { "تعذر حفظ ${f.name}" } }
    private fun jpeg(b: Bitmap, f: File) { f.parentFile?.mkdirs(); val t = File(f.path + ".tmp"); t.outputStream().use { check(b.compress(Bitmap.CompressFormat.JPEG, 92, it)) { "تعذر حفظ الإطار (المساحة؟)" } }; check(t.renameTo(f)) { "تعذر حفظ ${f.name}" } }
}
