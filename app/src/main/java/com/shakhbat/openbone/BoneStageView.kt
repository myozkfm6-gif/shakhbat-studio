package com.shakhbat.openbone

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.view.MotionEvent
import com.openbone.android.OpenBoneView
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * لوحة غرفة العظام والتحريك: [OpenBoneView] الأصلي (بدون تعديل) + طبقة شخبط فوقه:
 *  - إصبعين: تكبير حول منتصف الإصبعين (نفس النقطة تبقى تحت الأصابع)، تحريك، ولف اختياري مع التقاط كل 15°.
 *  - إصبع واحد يروح للمحرك كما هو (مستمعات آلة الحالة: ضغط، سحب، أزرار)، بعد تحويل الإحداثيات بعكس التكبير.
 *  - تحكمات العظام: إزاحة دوران/موضع/حجم لعظمة، تنطبق فوق الحركة بكل إطار ثم ترجع، حتى ما تتراكم.
 * كل التحويلات مصفوفة وحدة ([view]) فالإحداثيات تبقى دقيقة بكل مستوى تكبير.
 */
class BoneStageView(context: Context) : OpenBoneView(context) {
    /** شاشة ← لوحة (تكبير/تحريك/لف المستخدم). */
    val view = Matrix()
    private val inverse = Matrix()
    var rotateEnabled = false
    var snapDegrees = 15f
    var onViewChanged: ((zoom: Float, degrees: Float) -> Unit)? = null

    var zoom = 1f; private set
    var degrees = 0f; private set
    private var panX = 0f
    private var panY = 0f

    /** تحكم: عظمة ← (دوران°، x، y، حجم). ينطبق كإضافة فوق الوضعية الحالية. */
    class Offset(var rotation: Double = 0.0, var x: Double = 0.0, var y: Double = 0.0, var scale: Double = 1.0) {
        val isZero get() = rotation == 0.0 && x == 0.0 && y == 0.0 && scale == 1.0
    }
    val offsets = LinkedHashMap<String, Offset>()

    private fun rebuild() {
        view.reset()
        val cx = width / 2f; val cy = height / 2f
        view.postTranslate(-cx, -cy)
        view.postScale(zoom, zoom)
        view.postRotate(degrees)
        view.postTranslate(cx + panX, cy + panY)
        view.invert(inverse)
        onViewChanged?.invoke(zoom, degrees)
        invalidate()
    }

    fun resetView() { zoom = 1f; degrees = 0f; panX = 0f; panY = 0f; rebuild() }
    fun resetRotation() { degrees = 0f; rebuild() }
    fun setZoom(z: Float) { zoom = z.coerceIn(MIN_ZOOM, MAX_ZOOM); rebuild() }

    /** يوسّط نقطة من فضاء الهيكل (مثلاً عظمة مختارة أو مركز الشخصية). */
    fun centerOnSkeleton(x: Float, y: Float) {
        val p = skeletonToView(x, y)   // بدون تكبير المستخدم
        val m = FloatArray(2).also { it[0] = p[0]; it[1] = p[1] }
        view.mapPoints(m)
        panX += width / 2f - m[0]; panY += height / 2f - m[1]
        rebuild()
    }

    /** مركز الشخصية: معدل مواضع العظام بالعالم. */
    fun centerCharacter() {
        val bones = instance?.skeleton?.bones ?: return
        if (bones.isEmpty()) return
        centerOnSkeleton(bones.map { it.worldX() }.average().toFloat(), bones.map { it.worldY() }.average().toFloat())
    }

    fun centerBone(name: String) {
        val b = instance?.skeleton?.findBone(name) ?: return
        centerOnSkeleton(b.worldX().toFloat(), b.worldY().toFloat())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { super.onSizeChanged(w, h, oldw, oldh); rebuild() }

    // ───── الرسم: نطبق تحكمات العظام لهذا الإطار فقط، نرسم بالمصفوفة، ونرجع الوضعية ─────
    override fun onDraw(canvas: Canvas) {
        val sk = instance?.skeleton
        val saved = ArrayList<DoubleArray>()
        val touched = ArrayList<com.openbone.runtime.Bone>()
        if (sk != null && offsets.isNotEmpty()) {
            for ((name, o) in offsets) {
                if (o.isZero) continue
                val b = sk.findBone(name) ?: continue
                saved += doubleArrayOf(b.rotation, b.x, b.y, b.scaleX, b.scaleY); touched += b
                b.rotation += o.rotation; b.x += o.x; b.y += o.y; b.scaleX *= o.scale; b.scaleY *= o.scale
            }
            if (touched.isNotEmpty()) sk.updateWorldTransform()
        }
        val c = canvas.save()
        canvas.concat(view)
        super.onDraw(canvas)
        canvas.restoreToCount(c)
        if (touched.isNotEmpty()) {
            touched.forEachIndexed { i, b -> val s = saved[i]; b.rotation = s[0]; b.x = s[1]; b.y = s[2]; b.scaleX = s[3]; b.scaleY = s[4] }
            sk!!.updateWorldTransform()
        }
    }

    // ───── اللمس: إصبعين = تنقل، إصبع واحد = للمحرك ─────
    private var navigating = false
    private var lastSpan = 0f
    private var lastAngle = 0f
    private var lastFx = 0f
    private var lastFy = 0f
    private var rawDegrees = 0f

    override fun onTouchEvent(event: MotionEvent): Boolean {
        // اللوحة داخل صفحة تتمرر: لا نخلي الصفحة تسرق اللمس من اللوحة
        if (event.actionMasked == MotionEvent.ACTION_DOWN) parent?.requestDisallowInterceptTouchEvent(true)
        if (event.pointerCount >= 2) {
            val x0 = event.getX(0); val y0 = event.getY(0); val x1 = event.getX(1); val y1 = event.getY(1)
            val fx = (x0 + x1) / 2f; val fy = (y0 + y1) / 2f
            val span = hypot(x1 - x0, y1 - y0)
            val ang = Math.toDegrees(atan2((y1 - y0).toDouble(), (x1 - x0).toDouble())).toFloat()
            if (!navigating || event.actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
                if (!navigating) {   // نلغي أي ضغطة بدأت بالإصبع الأول حتى ما ينضغط زر بالغلط
                    val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                    dispatchToEngine(cancel); cancel.recycle()
                }
                navigating = true; lastSpan = span; lastAngle = ang; lastFx = fx; lastFy = fy; rawDegrees = degrees
                return true
            }
            if (event.actionMasked == MotionEvent.ACTION_MOVE && lastSpan > 0f) {
                val z = (zoom * span / lastSpan).coerceIn(MIN_ZOOM, MAX_ZOOM)
                val k = z / zoom
                // تكبير حول منتصف الإصبعين: النقطة تحت الأصابع تبقى بمكانها
                val cx = width / 2f; val cy = height / 2f
                panX = (lastFx - cx) - (lastFx - cx - panX) * k + (fx - lastFx)
                panY = (lastFy - cy) - (lastFy - cy - panY) * k + (fy - lastFy)
                zoom = z
                if (rotateEnabled) {
                    var d = ang - lastAngle; if (d > 180) d -= 360; if (d < -180) d += 360
                    rawDegrees += d
                    val snapped = if (snapDegrees > 0) (rawDegrees / snapDegrees).roundToInt() * snapDegrees else rawDegrees
                    if (snapped != degrees) {   // نلف حول منتصف الإصبعين
                        val r = snapped - degrees
                        val px = fx - cx - panX; val py = fy - cy - panY
                        val rad = Math.toRadians(r.toDouble())
                        val nx = (px * Math.cos(rad) - py * Math.sin(rad)).toFloat(); val ny = (px * Math.sin(rad) + py * Math.cos(rad)).toFloat()
                        panX += px - nx; panY += py - ny
                        degrees = ((snapped % 360) + 360) % 360
                    }
                }
                lastSpan = span; lastAngle = ang; lastFx = fx; lastFy = fy
                rebuild()
            }
            return true
        }
        if (navigating) {
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) navigating = false
            return true   // بقية الإصبع الأخير بعد التنقل ما تروح للمحرك
        }
        return dispatchToEngine(event)
    }

    private fun dispatchToEngine(e: MotionEvent): Boolean {
        val m = MotionEvent.obtain(e)
        m.transform(inverse)   // شاشة ← إحداثيات اللوحة قبل التكبير، فالمحرك يحسبها لفضاء الهيكل صح
        val r = super.onTouchEvent(m)
        m.recycle()
        return r
    }

    /** شاشة ← فضاء الهيكل (مع تكبير المستخدم). */
    fun screenToSkeleton(x: Float, y: Float): FloatArray {
        val p = floatArrayOf(x, y); inverse.mapPoints(p)
        return viewToSkeleton(p[0], p[1])
    }

    companion object { const val MIN_ZOOM = 0.1f; const val MAX_ZOOM = 20f }
}
