package com.shakhbat.synfig

import android.content.Context
import java.io.File
import java.nio.ByteBuffer

/**
 * ربط نواة Synfig الأصلية (synfig-core، GPL-3.0، بموافقة أصحابها) المبنية للأندرويد مع وحداتها
 * (lyr_std, lyr_freetype, mod_png, mod_gif, mod_svg, ...) عبر جسر JNI صغير (libshakhbat_synfig.so).
 * الفتح والرسم والحفظ والتصدير كلها بكود Synfig نفسه؛ هنا بس النداءات.
 */
object SynfigNative {
    /** وحدات Synfig المبنية ويا التطبيق، بنفس أسمائها الأصلية. */
    val MODULES = listOf(
        "lyr_freetype", "lyr_std", "mod_bmp", "mod_dv", "mod_example", "mod_ffmpeg", "mod_filter", "mod_geometry",
        "mod_gif", "mod_gradient", "mod_imagemagick", "mod_jpeg", "mod_noise", "mod_openexr", "mod_particle",
        "mod_png", "mod_ppm", "mod_svg", "mod_yuv420p",
    )

    val loaded: Boolean = runCatching {
        System.loadLibrary("c++_shared"); System.loadLibrary("synfig"); System.loadLibrary("shakhbat_synfig")
    }.isSuccess

    @Volatile private var ready: String? = null

    /** يشغّل Synfig مرة وحدة (يسجّل الوحدات). يرجّع نص خطأ أو فارغ. */
    @Synchronized fun start(ctx: Context): String {
        ready?.let { return it }
        if (!loaded) return "مكتبة سينفيغ ما انحملت على هذا الجهاز".also { ready = it }
        val root = File(ctx.filesDir, "synfig").apply { mkdirs() }
        val cfg = File(root, "synfig_modules.cfg").apply { writeText(MODULES.joinToString("\n", postfix = "\n")) }
        return init(cfg.absolutePath, root.absolutePath).also { ready = it }
    }

    @JvmStatic external fun init(moduleList: String, root: String): String
    @JvmStatic external fun lastError(): String
    @JvmStatic external fun moduleCount(): Int
    /** أسماء أهداف الإخراج المسجّلة (png, gif, png-spritesheet, svg ...) مفصولة بفواصل. */
    @JvmStatic external fun targets(): String
    @JvmStatic external fun open(path: String): Long
    @JvmStatic external fun free(h: Long)
    /** [عرض، طول، إطارات بالثانية، بداية، نهاية، عدد الطبقات] */
    @JvmStatic external fun info(h: Long): DoubleArray
    @JvmStatic external fun layerName(h: Long, i: Int): String
    @JvmStatic external fun layerType(h: Long, i: Int): String
    @JvmStatic external fun layerActive(h: Long, i: Int): Boolean
    @JvmStatic external fun setLayerActive(h: Long, i: Int, on: Boolean)
    @JvmStatic external fun paramCount(h: Long, i: Int): Int
    @JvmStatic external fun paramName(h: Long, i: Int, p: Int): String
    @JvmStatic external fun paramLabel(h: Long, i: Int, p: Int): String
    /** [النوع، متحرك؟، قيم...] — النوع: 1 رقم، 2 صح/خطأ، 3 عدد صحيح، 4 لون، 5 زاوية، 6 متجه */
    @JvmStatic external fun paramGet(h: Long, i: Int, p: Int): DoubleArray
    @JvmStatic external fun paramSet(h: Long, i: Int, p: Int, v: DoubleArray): Boolean
    /** يرسم إطار الزمن [time] بثواني إلى [buf] (RGBA مضروب بألفا = ARGB_8888). */
    @JvmStatic external fun render(h: Long, time: Double, buf: ByteBuffer, width: Int, height: Int): Boolean
    @JvmStatic external fun save(h: Long, path: String): Boolean
    /** يصدّر بهدف من أهداف Synfig. [single] يصدّر إطار واحد بزمن [time]. */
    @JvmStatic external fun exportTo(h: Long, target: String, path: String, width: Int, height: Int, single: Boolean, time: Double): Boolean
}

/** مستند Synfig مفتوح. */
class SynfigDoc private constructor(val handle: Long, val file: File) : AutoCloseable {
    data class Layer(val index: Int, val name: String, val type: String, var active: Boolean)
    data class Param(val index: Int, val name: String, val label: String, val kind: Int, val animated: Boolean, val values: DoubleArray)

    val width: Int; val height: Int; val fps: Double; val begin: Double; val end: Double
    val layers: List<Layer>

    init {
        val i = SynfigNative.info(handle)
        width = i[0].toInt(); height = i[1].toInt(); fps = i[2].takeIf { it > 0 } ?: 24.0; begin = i[3]; end = i[4]
        layers = (0 until i[5].toInt()).map { Layer(it, SynfigNative.layerName(handle, it), SynfigNative.layerType(handle, it), SynfigNative.layerActive(handle, it)) }
    }

    val duration get() = (end - begin).coerceAtLeast(0.0)

    fun params(layer: Int): List<Param> = (0 until SynfigNative.paramCount(handle, layer)).map { p ->
        val v = SynfigNative.paramGet(handle, layer, p)
        Param(p, SynfigNative.paramName(handle, layer, p), SynfigNative.paramLabel(handle, layer, p), v[0].toInt(), v[1] != 0.0, v.copyOfRange(2, 6))
    }

    @Volatile var closed = false; private set
    override fun close() { if (!closed) { closed = true; SynfigNative.free(handle) } }

    companion object {
        fun open(f: File): SynfigDoc {
            val h = SynfigNative.open(f.absolutePath)
            if (h == 0L) error(SynfigNative.lastError().ifBlank { "تعذّر فتح ${f.name}" })
            return SynfigDoc(h, f)
        }
    }
}

/** أسماء عربية لأنواع الطبقات والخصائص (الاسم الأصلي يبقى ظاهر جنبه). */
object SynfigAr {
    private val layers = mapOf(
        "circle" to "دائرة", "rectangle" to "مستطيل", "filled_rectangle" to "مستطيل مملوء", "region" to "منطقة", "outline" to "خط خارجي",
        "advanced_outline" to "خط خارجي متقدم", "polygon" to "مضلّع", "star" to "نجمة", "group" to "مجموعة", "PasteCanvas" to "مجموعة",
        "paste_canvas" to "مجموعة", "import" to "صورة مستوردة", "text" to "نص", "linear_gradient" to "تدرّج خطي", "radial_gradient" to "تدرّج دائري",
        "conical_gradient" to "تدرّج مخروطي", "spiral_gradient" to "تدرّج حلزوني", "curve_gradient" to "تدرّج على مسار", "noise" to "تشويش",
        "blur" to "تمويه", "radial_blur" to "تمويه دائري", "motion_blur" to "تمويه حركة", "translate" to "إزاحة", "rotate" to "تدوير",
        "zoom" to "تكبير", "stretch" to "مط", "twirl" to "دوامة", "warp" to "تشويه منظور", "shade" to "ظل", "bevel" to "حافة بارزة",
        "duplicate" to "تكرار", "skeleton" to "هيكل عظمي", "skeleton_deformation" to "تشويه بالهيكل", "SolidColor" to "لون ثابت",
        "solid_color" to "لون ثابت", "metaballs" to "كرات مندمجة", "plant" to "نبتة", "sound" to "صوت", "switch" to "مفتاح",
        "xor_pattern" to "نمط XOR", "julia" to "مجموعة جوليا", "mandelbrot" to "مجموعة ماندلبروت", "checker_board" to "رقعة شطرنج",
        "inside_out" to "قلب للداخل", "noise_distort" to "تشويه بالتشويش", "luma_key" to "مفتاح الإضاءة", "clamp" to "تقييد الألوان",
        "colorcorrect" to "تصحيح الألوان", "halftone2" to "نقاط طباعة", "halftone3" to "نقاط طباعة ملونة", "timeloop" to "حلقة زمن",
        "stroboscope" to "ستروبوسكوب", "freetime" to "زمن حر", "super_sample" to "تنعيم فائق", "filter_group" to "مجموعة مرشّحات",
        "sphere_distort" to "تشويه كروي", "free_time" to "زمن حر", "chain" to "سلسلة", "spline" to "منحنى",
    )
    private val params = mapOf(
        "amount" to "الشفافية", "blend_method" to "طريقة الدمج", "color" to "اللون", "origin" to "الأصل", "invert" to "عكس",
        "feather" to "تنعيم الحافة", "radius" to "نصف القطر", "center" to "المركز", "angle" to "الزاوية", "width" to "العرض",
        "expand" to "التمدد", "z_depth" to "العمق", "size" to "الحجم", "text" to "النص", "family" to "الخط", "point1" to "النقطة 1",
        "point2" to "النقطة 2", "offset" to "الإزاحة", "scale" to "المقياس", "falloff" to "التلاشي", "antialias" to "تنعيم الحواف",
        "sharpness" to "الحدة", "round_tip[0]" to "طرف دائري 1", "round_tip[1]" to "طرف دائري 2", "sharp_cusps" to "زوايا حادة",
        "homogeneous" to "متجانس", "time_offset" to "إزاحة الزمن", "speed" to "السرعة", "children_lock" to "قفل الأبناء",
        "outline_grow" to "نمو الخطوط", "z_range" to "مدى العمق", "transformation" to "التحويل", "focus" to "البؤرة",
        "gradient" to "التدرّج", "loop" to "تكرار", "zigzag" to "متعرّج", "seed" to "البذرة", "type" to "النوع", "fast" to "سريع",
        "rotation" to "الدوران", "skew_angle" to "زاوية الميل", "regular_polygon" to "مضلّع منتظم", "points" to "عدد الرؤوس",
        "radius1" to "نصف القطر الخارجي", "radius2" to "نصف القطر الداخلي", "weight" to "السماكة", "style" to "النمط",
        "orient" to "الاتجاه", "compress" to "الضغط", "vcompress" to "الضغط العمودي", "use_style" to "استعمال النمط",
        "kerning" to "تباعد الحروف", "grid_fit" to "ملاءمة الشبكة", "filename" to "الملف", "tl" to "أعلى اليسار", "br" to "أسفل اليمين",
        "softness" to "النعومة", "bevel" to "الحافة", "bevelboth" to "حافة بالجهتين", "height" to "الارتفاع", "dist" to "المسافة",
        "fade_out" to "تلاشي", "use_luma" to "استعمال الإضاءة", "solid_alpha" to "ألفا صلبة", "lock_selection" to "قفل التحديد",
    )
    fun layer(t: String) = layers[t]?.let { "$it ($t)" } ?: t
    fun param(n: String, label: String) = params[n] ?: label.ifBlank { n }
}
