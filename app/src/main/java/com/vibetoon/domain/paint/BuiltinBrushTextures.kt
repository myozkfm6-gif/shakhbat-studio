package com.vibetoon.domain.paint

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * 0.8.18: встроенные кончики кистей - процедурные маски, считаются один раз (лениво) и не хранятся в настройках.
 * Id - хэш содержимого ([TextureId]), как у текстур своих кистей: [BrushGpu.pack] находит кончик встроенной кисти
 * по id, а своя кисть, сохранённая из встроенной, ссылается на тот же id (текстура детерминирована).
 *
 * Кончик вписывается в квадрат штампа: X - ось штампа (по движению у кистей с поворотом по траектории), Y - поперёк;
 * строка 0 - верх штампа.
 */
object BuiltinBrushTextures {
    const val SIDE = 128

    /** Хайлайтер: плотный верхний край и мягкий, менее плотный, слегка размытый низ и бока (розовый мазок референса). */
    val HIGHLIGHTER: BrushTexture by lazy { make { x, y -> highlighter(x, y) } }

    /** Гуашь: плотная щетина - волокна вдоль X разной плотности, рваные края поперёк (фактурный край мазка). */
    val BRISTLE: BrushTexture by lazy { make { x, y -> bristle(x, y) } }

    /** Уголь: мягкий овал с рваной крошащейся кромкой (зерно - отдельно, на холсте). */
    val CHARCOAL: BrushTexture by lazy { make { x, y -> charcoal(x, y) } }

    fun all(): List<BrushTexture> = listOf(HIGHLIGHTER, BRISTLE, CHARCOAL)

    private val byId: Map<String, BrushTexture> by lazy { all().associateBy { it.id } }

    fun byId(id: String?): BrushTexture? = id?.let { byId[it] }

    fun isBuiltin(id: String?): Boolean = byId(id) != null

    /**
     * [textures] своих кистей плюс встроенные кончики, на которые ссылаются [ids]: экспорт, QR и проверки «есть ли
     * кончик» видят встроенный кончик как обычную текстуру (в файл он попадает картинкой - читается и старыми версиями).
     */
    fun withBuiltins(textures: Map<String, BrushTexture>, ids: Collection<String?>): Map<String, BrushTexture> {
        val extra = ids.filter { it != null && it !in textures }.mapNotNull { id -> byId(id)?.let { id!! to it } }
        return if (extra.isEmpty()) textures else textures + extra
    }

    private inline fun make(f: (Float, Float) -> Float): BrushTexture {
        val g = ByteArray(SIDE * SIDE)
        for (j in 0 until SIDE) for (i in 0 until SIDE) {
            val x = (i + 0.5f) / SIDE * 2f - 1f
            val y = (j + 0.5f) / SIDE * 2f - 1f
            g[j * SIDE + i] = (f(x, y).coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
        }
        return BrushTexture(SIDE, SIDE, g)
    }

    private fun smooth(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

    private fun hash(i: Int, seed: Int): Float {
        var h = i * 374761393 + seed * 668265263
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFFFF) / 16777215f
    }

    /** Плавный 1D-шум по индексу полосы. */
    private fun noise1(t: Float, seed: Int): Float {
        val i = floor(t).toInt(); val f = t - i
        val s = f * f * (3f - 2f * f)
        return hash(i, seed) + (hash(i + 1, seed) - hash(i, seed)) * s
    }

    internal fun highlighter(x: Float, y: Float): Float {
        // верхний край - чёткий (сглаживание 0.06), низ - спад плотности и размытый край, бока - мягкие
        val top = smooth(-0.62f, -0.5f, y)
        val bottom = 1f - smooth(0.5f, 0.92f, y)
        val sides = 1f - smooth(0.72f, 1f, abs(x))
        val density = 1f - 0.55f * smooth(-0.1f, 0.75f, y)
        return top * bottom * sides * density
    }

    internal fun bristle(x: Float, y: Float): Float {
        val r = sqrt(x * x * 0.55f + y * y)
        // волокно: полоса по Y (около 34 на штамп) со своей плотностью и длиной кромки
        val band = (y + 1f) * 17f
        val dens = 0.78f + 0.22f * noise1(band, 71)
        val edge = 0.8f + 0.17f * noise1(band * 1.7f, 73)
        val body = 1f - smooth(edge - 0.07f, edge + 0.03f, r)
        return body * dens
    }

    internal fun charcoal(x: Float, y: Float): Float {
        val ang = kotlin.math.atan2(y, x)
        val crumb = 0.82f + 0.12f * noise1((ang + 3.1416f) * 9f, 79) + 0.05f * noise1((ang + 3.1416f) * 23f, 83)
        val r = sqrt(x * x + y * y)
        return 1f - smooth(crumb - 0.22f, crumb, r)
    }
}
