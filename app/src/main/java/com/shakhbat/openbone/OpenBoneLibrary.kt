package com.shakhbat.openbone

import android.content.Context
import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.openbone.android.FontSource
import com.openbone.android.ImageSource
import com.openbone.android.SoundSource
import java.io.File

/**
 * مكتبة غرفة العظام والتحريك: أمثلة OpenBone الأصلية (MIT، UX Century — من assets/openbone/editor/examples، نفس
 * النسخة الي يستعملها المحرر الأصلي، بدون تعديل) + مشاريع المستخدم بمجلد الغرفة الخاص.
 */
object OpenBoneLibrary {
    const val EXAMPLES = "openbone/editor/examples"

    data class Example(val file: String, val ar: String, val en: String, val about: String, val preview: String? = null)

    /** وصف عربي لكل مثال أصلي؛ الاسم الإنكليزي = اسمه بالمشروع الأصلي. */
    val examples = listOf(
        Example("synfig-eye-rig.obone", "عين سينفيغ بالعظام", "Synfig Eye Rig (Shakhbat)", "مثال «العين» من سينفيغ مقطّع بمحرك سينفيغ نفسه لأجزاء (بياض، قزحية، لمعة، جفن بخمس حالات، حاجب) على 7 عظام: اسحب عظمة القزحية حتى تباوع، و6 حركات (تباوع وترمش، ترمش، تدور، تنصدم، نعسانة، تغمّض) بخلفية برتقالية"),
        Example("tail-expressive.obone", "القطة البنفسجية تعبّر وتمشي", "Purple Cat (Shakhbat)", "مشروع شخبط مبني من مثال الذيل: أرجل مقطعة بعظام، جفون وفم وحاجب ودمعة، 4 حركات (تبتسم، ضايجة، ترمش، تمشي عرض اللوحة) بخلفية برتقالية"),
        Example("rocket-rig.obone", "الصاروخ بعظام دقيقة", "Rocket Rig (Shakhbat)", "مشروع شخبط من مثال الصاروخ: 8 أجزاء (رأس، جسم علوي وسفلي، شباك، 3 زعانف، محرك) و3 طبقات لهب، 17 عظمة، حركة تحليق + إطلاق وهبوط، خلفية بنفسجية"),
        Example("windswept.obone", "مهبّ الريح", "Windswept", "بنت على جرف وهوا: شعر وتنورة بفيزياء، شجرة وعشب شبكيين، ضباب وبتلات ونوارس، جملتين يابانيات بمزامنة شفاه وترجمة، موسيقى وأزرار"),
        Example("walker.obone", "المتجوّل", "Walker", "أرجل IK، وشاح شبكي، دمج وقوف/مشي بسكربت، قفزة، غابة بطبقات متحركة (اضغط الطريق يمشي، اضغطه يقفز)"),
        Example("knight.obone", "الفارس", "Knight", "يمشي على طريق قلعة، يضرب بالسيف بصوت، ويحيّي بجملة"),
        Example("aster/aster.obone", "أستر المقاتلة", "Aster", "مقاتلة بلكمات وركلات وضربة نوفا: انفجار إطار بإطار، شرارات وموسيقى طبول"),
        Example("fox.obone", "الثعلب پِپ", "Pip the fox", "مزامنة شفاه على صوت حقيقي بستة أشكال فم"),
        Example("robot.obone", "الروبوت", "Robot", "مزامنة شفاه على صوت روبوت، عيون وفم متجهين"),
        Example("tail.obone", "الذيل", "Tail", "ذيل مرسوم شبكي ينحني على مسار، قرون استشعار نابضية، حركة كاميرا بطبقة ثانية"),
        Example("rocket.obone", "الصاروخ", "Rocket", "اضغط ينطلق: جسيمات، صوت إشعال ومحرك، ويرجع ينزل على المنصة"),
        Example("slot/pearl-of-the-deep.obone", "لؤلؤة الأعماق", "Pearl of the Deep", "لعبة بكرات: بكرات بتسلسل صور بسكربت واحد، خمس خطوط، حارس بحري شبكي، عملات وموسيقى (رصيد تجريبي فقط)"),
        Example("crash.obone", "لعبة الطيران", "Crash game", "مراحل: انتظار ← إقلاع ← طيران ← انفجار أو سحب، مضاعف حي، مدخلات تحرك الطبقات"),
        Example("button.obone", "الزر", "Button", "آلة حالة بقناع قص، أصوات مرور وضغط"),
        Example("campfire.obone", "نار المخيم", "Campfire", "لهب بتسلسل صور، ضوء يرجف، شبكة لهب تنحني، صوت طقطقة"),
    )

    fun projectsDir(ctx: Context) = File(ctx.filesDir, "openbone/projects").apply { mkdirs() }
    fun backupsDir(ctx: Context) = File(ctx.filesDir, "openbone/backups").apply { mkdirs() }
    fun projects(ctx: Context): List<File> = projectsDir(ctx).listFiles { f -> f.extension == "obone" || f.extension == "obonb" }?.sortedByDescending { it.lastModified() } ?: emptyList()

    /** يحفظ مشروع؛ إذا موجود ياخذ نسخة احتياطية قبل الكتابة (ما نكتب فوق شغل بدون نسخة). */
    fun save(ctx: Context, name: String, bytes: ByteArray): File {
        val safe = name.replace(Regex("[\\\\/:*?\"<>|]+"), "_").trim().ifBlank { "project" }.removeSuffix(".obone").removeSuffix(".obonb")
        val ext = if (bytes.isNotEmpty() && bytes[0] == '{'.code.toByte()) "obone" else "obonb"
        val f = File(projectsDir(ctx), "$safe.$ext")
        if (f.exists()) f.copyTo(File(backupsDir(ctx), "${f.nameWithoutExtension}_${System.currentTimeMillis() / 1000}.${f.extension}"), overwrite = true)
        val tmp = File(f.path + ".tmp"); tmp.writeBytes(bytes); check(tmp.renameTo(f) || run { f.delete(); tmp.renameTo(f) }) { "تعذر حفظ ${f.name}" }
        return f
    }

    /** مصدر ملف: مثال من الأصول أو ملف مشروع. يرجع البايتات + مصادر الصور والصوت والخطوط بالنسبة لمجلده. */
    class Source(val name: String, val bytes: ByteArray, val images: ImageSource, val sounds: SoundSource, val fonts: FontSource, val exampleFile: String? = null)

    fun example(ctx: Context, e: Example): Source {
        val am = ctx.assets
        val path = "$EXAMPLES/${e.file}"
        val dir = path.substringBeforeLast('/')
        val bytes = am.open(path).use { it.readBytes() }
        return Source(e.ar, bytes, assetImages(am, dir), assetSounds(am, dir), FontSource { assetSounds(am, dir).load(it) }, e.file)
    }

    /** مشروع محفوظ. إذا انحفظ من مثال، صوره تنقرى من مجلد المثال بالأصول (ملف .origin جنبه) لأن المسارات نسبية. */
    fun project(ctx: Context, f: File): Source {
        val dir = f.parentFile!!
        val origin = File(dir, f.nameWithoutExtension + ".origin").takeIf { it.exists() }?.readText()?.trim()
        val am = ctx.assets
        val odir = origin?.let { "$EXAMPLES/$it".substringBeforeLast('/') }
        val fi = ImageSource.files(dir); val fs = SoundSource.files(dir)
        val images = if (odir == null) fi else { val a = assetImages(am, odir); ImageSource { s -> fi.load(s) ?: a.load(s) } }
        val sounds = if (odir == null) fs else { val a = assetSounds(am, odir); SoundSource { s -> fs.load(s) ?: a.load(s) } }
        return Source(f.nameWithoutExtension, f.readBytes(), images, sounds, FontSource { sounds.load(it) }, origin)
    }

    /** يحفظ ويسجل المثال الأصلي (إن وجد) حتى تنلقى الصور. */
    fun saveProject(ctx: Context, name: String, bytes: ByteArray, origin: String?): File {
        val f = save(ctx, name, bytes)
        val o = File(f.parentFile, f.nameWithoutExtension + ".origin")
        if (origin != null) o.writeText(origin) else if (!o.exists()) Unit
        return f
    }

    fun delete(ctx: Context, f: File) {
        // نسخة احتياطية قبل الحذف حتى يكدر يرجعه
        runCatching { f.copyTo(File(backupsDir(ctx), "deleted-${System.currentTimeMillis()}-${f.name}"), overwrite = true) }
        f.delete(); File(f.parentFile, f.nameWithoutExtension + ".origin").delete()
    }

    /** مسار نسبي فيه ../ (أمثلة بمجلدات فرعية مثل aster/) — AssetManager ما يفهم .. فنطبّعه. */
    fun normalize(dir: String, src: String): String {
        val parts = ArrayList<String>()
        (if (dir.isEmpty()) src else "$dir/$src").split('/').forEach { p -> when (p) { "", "." -> {}; ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1); else -> parts += p } }
        return parts.joinToString("/")
    }

    fun assetImages(am: AssetManager, dir: String) = ImageSource { src ->
        ImageSource.decodeDataUrl(src) ?: runCatching {
            am.open(normalize(dir, src)).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }) }
        }.getOrNull()
    }

    fun assetSounds(am: AssetManager, dir: String) = SoundSource { src ->
        SoundSource.decodeDataUrl(src) ?: runCatching { am.open(normalize(dir, src)).use { it.readBytes() } }.getOrNull()
    }
}
