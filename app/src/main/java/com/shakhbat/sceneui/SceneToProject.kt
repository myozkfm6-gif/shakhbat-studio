package com.shakhbat.sceneui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import com.mersam.android.PrimCanvas
import com.shakhbat.data.Works
import com.shakhbat.scene.Layer
import com.shakhbat.scene.ScenePlayer
import com.shakhbat.scene.SceneProject
import com.shakhbat.scene.Sfx
import com.vibetoon.data.ProjectRepository
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.MEDIA_ID_BASE
import com.vibetoon.domain.project.MediaItem
import com.vibetoon.domain.project.MediaKind
import com.vibetoon.domain.project.NewProjectSpec
import java.io.File

/**
 * يحوّل مشهداً جاهزاً لمشروع حقيقي بمحرك الرسم (الاستوديو): كل جزء طبقة إطار بإطار (السماء، الخلفية،
 * الأشياء، كل شخصية بطبقتها، المقدمة والطقس) + مسار الصوت. بعدها يتفتح بالاستوديو ويتعدل: تمسح إطار،
 * ترسم فوقه، تحذف حركة، تخفي شخصية، تغيّر التوقيت.
 *
 * حتى يبقى الحجم معقول على الهاتف: الإطار المتكرر بنفس الطبقة (شخصية واقفة، خلفية ما تتحرك) ينحفظ مرة وحدة
 * ويتمدد بالخلية (FrameCell) بدل نسخه، والطبقة الفارغة ما تنحفظ أبداً.
 */
object SceneToProject {
    data class Result(val projectId: String, val frames: Int, val layers: Int, val files: Int, val bytes: Long)

    /** تقدير تقريبي قبل التحويل (للتنبيه بالحجم). */
    fun estimate(sp: SceneProject, fps: Int): String {
        val n = (sp.seconds * fps).toInt()
        val layers = 5 + sp.actors.size
        val mb = n * (sp.actors.size + 1) * 18L / 1024 + 5
        return "$n إطار × $layers طبقة، تقريباً $mb م.ب"
    }

    fun convert(ctx: Context, sp: SceneProject, fps: Int = 12, scale: Float = 0.75f, progress: (Int) -> Unit = {}): Result {
        val repo = ProjectRepository(ctx)
        val w = (sp.width * scale).toInt() and 1.inv(); val h = (sp.height * scale).toInt() and 1.inv()
        val pl = ScenePlayer(sp)
        val n = (sp.seconds * fps).toInt().coerceAtLeast(1)
        val meta = repo.create(NewProjectSpec(sp.title.take(40), w, h, fps, 0xFFFFFFFFL))
        val pid = meta.id
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val px = IntArray(w * h)
        // لكل طبقة: الخلايا، وآخر بصمة حتى نعرف إذا الإطار تغيّر
        class Track(val name: String) { val cells = ArrayList<FrameCell>(); var lastHash = 0L; var lastEmpty = true; var files = 0 }
        val tracks = LinkedHashMap<String, Track>()
        var files = 0; var bytes = 0L
        val emptyRel = "assets/scene/empty.png"
        repo.mediaFile(pid, "scene/empty.png").outputStream().use { Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        for (i in 0 until n) {
            val src = (i * sp.fps / fps.toFloat()).toInt()   // إطار المشهد المقابل
            val parts = pl.frameParts(src)
            val seen = HashMap<String, Int>()
            for ((name0, layers) in parts) {
                // شخصيتين بنفس الاسم: نرقّمهم حتى ما تختلط طبقاتهم
                val k = (seen[name0] ?: 0) + 1; seen[name0] = k
                val name = if (k > 1) "$name0 $k" else name0
                val tr = tracks.getOrPut(name) { Track(name) }
                bmp.eraseColor(0)
                if (name0 == "السماء" || layers.any { it.inks.isNotEmpty() || it.labels.isNotEmpty() }) draw(c, layers, scale)
                bmp.getPixels(px, 0, w, 0, 0, w, h)
                var hsh = 1125899906842597L; var any = false
                var j = 0; while (j < px.size) { val v = px[j]; if (v != 0) any = true; hsh = 31 * hsh + v; j += 3 }
                if (!any) {
                    if (!tr.lastEmpty || tr.cells.isEmpty()) { tr.cells += FrameCell(i, emptyRel); tr.lastEmpty = true; tr.lastHash = 0L }
                    continue
                }
                if (!tr.lastEmpty && hsh == tr.lastHash) continue   // نفس الرسمة: الخلية السابقة تتمدد
                val rel = "scene/${safe(name)}_%05d.png".format(i)
                val f = repo.mediaFile(pid, rel)
                f.outputStream().buffered().use { check(bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) { "ما انحفظت الصورة (المساحة؟)" } }
                bytes += f.length(); files++; tr.files++
                tr.cells += FrameCell(i, "assets/$rel"); tr.lastHash = hsh; tr.lastEmpty = false
            }
            progress(((i + 1) * 95L / n).toInt())
        }
        bmp.recycle()
        var id = MEDIA_ID_BASE
        val media = ArrayList<MediaItem>()
        for (tr in tracks.values) {
            if (tr.files == 0) continue
            media += MediaItem(id++, MediaKind.IMAGE, tr.name, tr.cells.first().file, w, h, 0f, 0f, w.toFloat(), h.toFloat(), cells = tr.cells)
        }
        // الصوت (مؤثرات المشهد) بملف WAV
        runCatching {
            val pcm = Sfx.render(pl.soundPlan())
            val rel = "assets/scene/sound.wav"
            com.mersam.android.media.Audio.writeWav(repo.fileOf(pid, rel).also { it.parentFile?.mkdirs() }, pcm, 22050)
            media += MediaItem(id++, MediaKind.AUDIO, "المؤثرات الصوتية", rel, durationMs = (sp.seconds * 1000).toLong())
        }
        val data = repo.load(pid).getOrThrow()
        repo.save(data.copy(meta = data.meta.copy(durationFrames = n, updatedAt = System.currentTimeMillis()), media = media))
        // صورة مصغرة من منتصف المشهد
        runCatching {
            val tb = Bitmap.createBitmap(480, 480 * h / w, Bitmap.Config.ARGB_8888); val tc = Canvas(tb); tc.drawColor(android.graphics.Color.WHITE)
            draw(tc, pl.frame(sp.frames / 2), 480f / sp.width)
            repo.thumbnailFile(pid).outputStream().use { tb.compress(Bitmap.CompressFormat.PNG, 100, it) }; tb.recycle()
        }
        Works.get(ctx).sync()
        progress(100)
        return Result(pid, n, media.count { it.kind == MediaKind.IMAGE }, files, bytes)
    }

    private fun draw(c: Canvas, layers: List<Layer>, scale: Float) {
        c.save(); c.scale(scale, scale)
        for (l in layers) { if (l.dx != 0f) { c.save(); c.translate(l.dx, 0f) }; PrimCanvas.draw(c, l.inks, l.labels); if (l.dx != 0f) c.restore() }
        c.restore()
    }

    private fun safe(s: String) = s.replace(Regex("[^\\p{L}\\p{N}]+"), "_").take(24).ifBlank { "layer" }
}
