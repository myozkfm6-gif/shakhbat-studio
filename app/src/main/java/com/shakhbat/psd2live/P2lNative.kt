package com.shakhbat.psd2live

import java.nio.ByteBuffer

/**
 * ربط مشغّل PSD2Live الأصلي (Rust، p2l_runtime، MIT) عبر جسر JNI صغير (libshakhbat_p2l.so).
 * كل التشويه والفيزياء والمقاطع والرسم من المشغل نفسه؛ هنا بس النداءات.
 */
object P2lNative {
    val loaded: Boolean = runCatching { System.loadLibrary("shakhbat_p2l") }.isSuccess

    @JvmStatic external fun version(): String
    @JvmStatic external fun load(data: ByteArray): Long
    @JvmStatic external fun lastError(): String
    @JvmStatic external fun failure(h: Long): String
    @JvmStatic external fun free(h: Long)
    @JvmStatic external fun canvas(h: Long): FloatArray
    @JvmStatic external fun parameterCount(h: Long): Int
    @JvmStatic external fun parameterId(h: Long, i: Int): String
    @JvmStatic external fun parameterName(h: Long, i: Int): String
    /** [أدنى، أعلى، افتراضي، الحالي] */
    @JvmStatic external fun parameterRange(h: Long, i: Int): FloatArray
    @JvmStatic external fun setParameter(h: Long, i: Int, v: Float)
    @JvmStatic external fun clipCount(h: Long): Int
    @JvmStatic external fun clipName(h: Long, i: Int): String
    @JvmStatic external fun play(h: Long, i: Int)
    @JvmStatic external fun playing(h: Long): Int
    /** 1 رمش، 2 تنفس، 4 نظر، 8 مزامنة شفاه */
    @JvmStatic external fun behaviors(h: Long, flags: Int)
    @JvmStatic external fun lookAt(h: Long, x: Float, y: Float)
    @JvmStatic external fun resetPhysics(h: Long)
    @JvmStatic external fun update(h: Long, dt: Float)
    /** يرسم بالراسم البرمجي الأصلي إلى [buf] مباشر (RGBA مضروب بألفا = ARGB_8888 بالأندرويد). */
    @JvmStatic external fun render(h: Long, buf: ByteBuffer, width: Int, height: Int): Boolean

    // رقصات جاهزة (.p2ldance): معاملات فريم بفريم + أذرع بعظمتين (كتف وكوع) + القدمين ثابتات
    /** يربط نص الرقصة بالدمية [h]؛ يرجّع 0 إذا الدمية ما تناسب الرقصة (السبب بـ [lastError]). */
    @JvmStatic external fun danceLoad(h: Long, text: String): Long
    @JvmStatic external fun danceFrames(d: Long): Int
    @JvmStatic external fun danceFps(d: Long): Float
    @JvmStatic external fun danceName(d: Long): String
    /** يطبّق فريم [frame] ويرسمه؛ لازم تمشي الفريمات بالتسلسل حتى فيزياء الشعر والذيل تكون صح. */
    @JvmStatic external fun danceStep(d: Long, h: Long, frame: Int, buf: ByteBuffer, width: Int, height: Int): Boolean
    @JvmStatic external fun danceFree(d: Long)
}

/** دمية محمّلة بالمشغل؛ تنقفل بـ [close]. */
class P2lRig private constructor(val handle: Long) : AutoCloseable {
    data class Param(val index: Int, val id: String, val name: String, val min: Float, val max: Float, val default: Float)

    val canvas: FloatArray = P2lNative.canvas(handle)
    val params: List<Param> = (0 until P2lNative.parameterCount(handle)).map { i ->
        val r = P2lNative.parameterRange(handle, i)
        Param(i, P2lNative.parameterId(handle, i), P2lNative.parameterName(handle, i).ifBlank { P2lNative.parameterId(handle, i) }, r[0], r[1], r[2])
    }
    val clips: List<String> = (0 until P2lNative.clipCount(handle)).map { P2lNative.clipName(handle, it) }
    fun value(i: Int): Float = P2lNative.parameterRange(handle, i)[3]

    private var closed = false
    override fun close() { if (!closed) { closed = true; P2lNative.free(handle) } }

    companion object {
        fun load(bytes: ByteArray): P2lRig {
            check(P2lNative.loaded) { "مكتبة مشغّل PSD2Live ما انحملت" }
            val h = P2lNative.load(bytes)
            if (h == 0L) error(P2lNative.lastError().ifBlank { "فشل تحميل الدمية" })
            return P2lRig(h)
        }
    }
}
