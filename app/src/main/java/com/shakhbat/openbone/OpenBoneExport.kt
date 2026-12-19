package com.shakhbat.openbone

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import com.mersam.android.media.Mp4Writer
import com.openbone.android.CanvasRenderer
import com.openbone.runtime.OpenBoneInstance
import com.openbone.runtime.data.DocumentLoader
import com.openbone.scripting.QuickJsScriptHost
import com.vibetoon.domain.export.GifEncoder
import java.io.File

/**
 * تصدير من غرفة العظام والتحريك: نفس محرك OpenBone ونفس راسمه (CanvasRenderer) بإطارات ثابتة 1/fps،
 * فالناتج يطابق الي تشوفه. PNG (إطار)، GIF متحرك، MP4، وتسلسل PNG. تحكمات العظام تنطبق إذا موجودة.
 */
object OpenBoneExport {
    class Spec(
        val animation: String?,          // null = آلة الحالة الأولى (أو بدون حركة)
        val stateMachine: Boolean,
        val seconds: Double,
        val fps: Int = 24,
        val maxSide: Int = 720,
        val offsets: Map<String, BoneStageView.Offset> = emptyMap(),
        val transparent: Boolean = false,
    )

    private fun parseColor(s: String?): Int? = runCatching { if (s.isNullOrBlank()) null else Color.parseColor(if (s.length == 9 && s.startsWith("#")) "#" + s.substring(7) + s.substring(1, 7) else s) }.getOrNull()

    /** يرسم الإطارات وينادي [frame] لكل واحد. يرجع (عرض، ارتفاع، عدد). */
    fun render(ctx: Context, src: OpenBoneLibrary.Source, spec: Spec, frame: (Bitmap, Int) -> Unit): Triple<Int, Int, Int> {
        val doc = DocumentLoader.load(src.bytes)
        val aw = (if (doc.width > 0) doc.width else 800.0); val ah = (if (doc.height > 0) doc.height else 600.0)
        val k = spec.maxSide / maxOf(aw, ah)
        val w = ((aw * k).toInt() / 2) * 2; val h = ((ah * k).toInt() / 2) * 2
        val inst = OpenBoneInstance(doc, QuickJsScriptHost())
        try {
            when {
                spec.animation != null -> inst.play(spec.animation, true)
                spec.stateMachine && doc.stateMachines.isNotEmpty() -> inst.useStateMachine(null)
                doc.animations.isNotEmpty() -> inst.play(doc.animations[0].name, true)
            }
            val renderer = CanvasRenderer(doc, src.images, src.fonts, ctx.cacheDir)
            val m = Matrix().apply {
                setValues(floatArrayOf(1f, 0f, doc.originX.toFloat(), 0f, -1f, doc.originY.toFloat(), 0f, 0f, 1f))
                postScale(w / aw.toFloat(), h / ah.toFloat())
            }
            val bg = if (spec.transparent) Color.TRANSPARENT else parseColor(doc.background) ?: Color.WHITE
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val n = maxOf(1, (spec.seconds * spec.fps).toInt())
            val dt = 1.0 / spec.fps
            inst.advance(0.0)
            for (i in 0 until n) {
                if (i > 0) inst.advance(dt)
                val sk = inst.skeleton
                val saved = ArrayList<Pair<com.openbone.runtime.Bone, DoubleArray>>()
                for ((name, o) in spec.offsets) {
                    if (o.isZero) continue
                    val b = sk.findBone(name) ?: continue
                    saved += b to doubleArrayOf(b.rotation, b.x, b.y, b.scaleX, b.scaleY)
                    b.rotation += o.rotation; b.x += o.x; b.y += o.y; b.scaleX *= o.scale; b.scaleY *= o.scale
                }
                if (saved.isNotEmpty()) sk.updateWorldTransform()
                bmp.eraseColor(bg)
                renderer.draw(c, inst.drawList(), m)
                if (saved.isNotEmpty()) { saved.forEach { (b, s) -> b.rotation = s[0]; b.x = s[1]; b.y = s[2]; b.scaleX = s[3]; b.scaleY = s[4] }; sk.updateWorldTransform() }
                frame(bmp, i)
            }
            renderer.release()
            return Triple(w, h, n)
        } finally { inst.dispose() }
    }

    fun png(ctx: Context, src: OpenBoneLibrary.Source, spec: Spec, out: File): File {
        render(ctx, src, Spec(spec.animation, spec.stateMachine, 1.0 / spec.fps, spec.fps, 1440, spec.offsets, spec.transparent)) { b, _ -> out.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return out
    }

    fun gif(ctx: Context, src: OpenBoneLibrary.Source, spec: Spec, out: File): File {
        var enc: GifEncoder? = null
        val os = out.outputStream()
        try {
            render(ctx, src, Spec(spec.animation, spec.stateMachine, spec.seconds, minOf(spec.fps, 20), minOf(spec.maxSide, 480), spec.offsets, spec.transparent)) { b, _ ->
                val e = enc ?: GifEncoder(os, b.width, b.height, minOf(spec.fps, 20), spec.transparent).also { enc = it }
                val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height); e.addFrame(px)
            }
            enc?.finish()
        } finally { os.close() }
        return out
    }

    fun mp4(ctx: Context, src: OpenBoneLibrary.Source, spec: Spec, out: File): File {
        var wr: Mp4Writer? = null
        try {
            render(ctx, src, spec) { b, _ -> (wr ?: Mp4Writer(out, b.width, b.height, spec.fps).also { it.start(); wr = it }).frame(b) }
            wr?.finish()
        } finally { wr?.release() }
        return out
    }

    fun pngSequence(ctx: Context, src: OpenBoneLibrary.Source, spec: Spec, dir: File): File {
        dir.mkdirs()
        render(ctx, src, spec) { b, i -> File(dir, "frame_%04d.png".format(i)).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return dir
    }
}
