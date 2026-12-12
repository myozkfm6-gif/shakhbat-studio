package com.mersam.art

/** نص على الصورة (عناوين أوراق الشخصيات، فقاعات الكلام). يرسمه الراسم بخط النظام مع دعم العربية. */
data class Label(val text: String, val x: Float, val y: Float, val size: Float, val color: Int, val center: Boolean = true, val bold: Boolean = false)

/** صورة كاملة جاهزة للرسم بالبكسل: خلفية وحبر ونصوص. */
class Picture(val width: Int, val height: Int, val background: Int?, val inks: List<Ink>, val labels: List<Label> = emptyList())

/** تركيب الصور: شخصية في مكان على اللوحة بحجم معين. */
object Compose {
    /** تحويل من وحدات الشخصية (القدمان على 0، الطول [CharacterSpec.height]) إلى بكسل: القدمان عند [ground] وطولها [px]. */
    fun place(spec: CharacterSpec, x: Float, ground: Float, px: Float): Xf {
        val s = px / spec.height
        return Xf.t(x, ground) * Xf.s(s)
    }

    fun inks(d: CharacterDrawing, level: Level, xf: Xf, colorOf: ((String) -> Int)? = null): List<Ink> =
        Look.resolve(d.prims.map { it.map(xf) }, level, colorOf ?: d.spec::color, d.spec.seed)
}
