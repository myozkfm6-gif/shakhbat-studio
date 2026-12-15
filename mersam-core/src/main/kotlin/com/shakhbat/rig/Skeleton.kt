package com.shakhbat.rig

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/*
 * نواة العظام في شخبط: هيكل عظمي ثنائي الأبعاد قابل للتحرير بالكامل.
 * الاصطلاحات مطابقة لصيغة الهيكل العظمي JSON المنتشرة (الإصدار 4.2) كما يوثقها Rigby2D في docs/runtime-spec.md
 * (توثيق مرخص MIT OR Apache-2.0): الوحدات بكسل، المحور Y للأعلى، الزوايا بالدرجات عكس عقارب الساعة.
 * الكود هنا مكتوب من جديد لشخبط وليس منسوخاً من Rigby2D.
 */

const val DEG = (Math.PI / 180.0).toFloat()

/** مصفوفة تحويل: نقطة (x,y) ← (a*x + c*y + tx, b*x + d*y + ty). */
data class Mat(val a: Float = 1f, val b: Float = 0f, val c: Float = 0f, val d: Float = 1f, val tx: Float = 0f, val ty: Float = 0f) {
    fun x(px: Float, py: Float) = a * px + c * py + tx
    fun y(px: Float, py: Float) = b * px + d * py + ty
    operator fun times(o: Mat) = Mat(
        a * o.a + c * o.b, b * o.a + d * o.b,
        a * o.c + c * o.d, b * o.c + d * o.d,
        a * o.tx + c * o.ty + tx, b * o.tx + d * o.ty + ty,
    )
    /** زاوية المحور X في العالم بالدرجات. */
    val rotation get() = atan2(b, a) / DEG
    val det get() = a * d - b * c
    fun inverse(): Mat {
        val k = det.let { if (abs(it) < 1e-12f) 1e-12f else it }
        val ia = d / k; val ib = -b / k; val ic = -c / k; val id = a / k
        return Mat(ia, ib, ic, id, -(ia * tx + ic * ty), -(ib * tx + id * ty))
    }

    companion object {
        fun local(x: Float, y: Float, rot: Float, sx: Float, sy: Float, shx: Float = 0f, shy: Float = 0f): Mat {
            val rx = (rot + shx) * DEG; val ry = (rot + 90f + shy) * DEG
            return Mat(cos(rx) * sx, sin(rx) * sx, cos(ry) * sy, sin(ry) * sy, x, y)
        }
    }
}

enum class Inherit(val code: String) {
    NORMAL("normal"), ONLY_TRANSLATION("onlyTranslation"), NO_ROTATION_OR_REFLECTION("noRotationOrReflection"),
    NO_SCALE("noScale"), NO_SCALE_OR_REFLECTION("noScaleOrReflection");
    companion object { fun of(s: String?) = entries.firstOrNull { it.code == s } ?: NORMAL }
}

/** حدود مفصل: الدوران المحلي يبقى بين [min] و[max] (بالدرجات، نسبة لوضعية الإعداد). */
data class JointLimit(val min: Float, val max: Float)

/** عظمة الإعداد (Setup). [pivot] هو نقطة الارتكاز = أصل العظمة في فضاء الأب ([x],[y]). */
data class BoneData(
    val name: String,
    val parent: String? = null,
    val x: Float = 0f, val y: Float = 0f,
    val rotation: Float = 0f,
    val scaleX: Float = 1f, val scaleY: Float = 1f,
    val shearX: Float = 0f, val shearY: Float = 0f,
    val length: Float = 0f,
    val inherit: Inherit = Inherit.NORMAL,
    val limit: JointLimit? = null,
    /** اسم عربي يظهر للمستخدم وللوكيل (رأس، فك، ساعد...). */
    val label: String = "",
)

enum class Blend { NORMAL, ADDITIVE, MULTIPLY, SCREEN }

/** خانة رسم (Slot): ترتيبها في القائمة هو ترتيب الرسم من الخلف للأمام. */
data class SlotData(
    val name: String,
    val bone: String,
    val color: Int = -1,
    val attachment: String? = null,
    val blend: Blend = Blend.NORMAL,
)

/** أوامر مسار متجهي في فضاء العظمة (Y للأعلى). */
sealed interface PathCmd {
    data class M(val x: Float, val y: Float) : PathCmd
    data class L(val x: Float, val y: Float) : PathCmd
    data class C(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val x: Float, val y: Float) : PathCmd
    data object Z : PathCmd
}

sealed interface Attachment {
    val name: String

    /** صورة مستطيلة من أطلس، متمركزة على إزاحتها. */
    data class Region(
        override val name: String, val path: String?, val x: Float, val y: Float, val rotation: Float,
        val scaleX: Float, val scaleY: Float, val width: Float, val height: Float, val color: Int = -1,
    ) : Attachment

    /**
     * شبكة (Mesh). غير موزونة: [vertices] زوج x,y لكل رأس في فضاء عظمة الخانة.
     * موزونة: [weights] لكل رأس قائمة (عظمة، x، y، وزن) ومجموع الأوزان = 1.
     */
    data class Mesh(
        override val name: String, val path: String?, val uvs: FloatArray, val triangles: IntArray,
        val vertices: FloatArray?, val weights: List<List<Influence>>?, val hull: Int = 0, val color: Int = -1,
    ) : Attachment {
        val vertexCount get() = uvs.size / 2
        override fun equals(other: Any?) = other is Mesh && other.name == name && other.uvs.contentEquals(uvs) &&
            other.triangles.contentEquals(triangles) && (other.vertices?.contentEquals(vertices ?: FloatArray(0)) ?: (vertices == null)) && other.weights == weights
        override fun hashCode() = name.hashCode() * 31 + uvs.contentHashCode()
    }

    /**
     * شكل متجهي خاص بشخبط: تعبئة لون مسطح + خط أسود. يبقى قابلاً للتحرير (ليس صورة مسطحة).
     * المشغلات الأخرى تتجاهل هذا النوع كما تنص الصيغة («تجاهل الحقول غير المعروفة»).
     */
    data class Vector(
        override val name: String, val cmds: List<PathCmd>, val fill: Int?, val stroke: Int?, val width: Float,
        /** شبكة اختيارية للتشويه: كل نقطة في المسار يمكن ربطها بأكثر من عظمة. */
        val weights: List<List<Influence>>? = null,
    ) : Attachment

    /** قناع قص: يقص الخانات من خانته حتى خانة [end] بمضلع [vertices] (في فضاء عظمة الخانة، أو موزون). */
    data class Clipping(override val name: String, val end: String?, val vertices: FloatArray?, val weights: List<List<Influence>>?) : Attachment {
        override fun equals(other: Any?) = other is Clipping && other.name == name && other.end == end && (other.vertices?.contentEquals(vertices ?: FloatArray(0)) ?: (vertices == null)) && other.weights == weights
        override fun hashCode() = name.hashCode()
    }

    /** نقطة مرجعية (مثل مكان اليد لحمل السيف). */
    data class Point(override val name: String, val x: Float, val y: Float, val rotation: Float) : Attachment
}

data class Influence(val bone: Int, val x: Float, val y: Float, val weight: Float)

data class Skin(val name: String, val attachments: Map<String, Map<String, Attachment>>)

/** قيد IK بعظمة واحدة أو عظمتين. [bendPositive] اتجاه ثني المفصل الأوسط. */
data class IkData(
    val name: String, val bones: List<String>, val target: String,
    val mix: Float = 1f, val bendPositive: Boolean = true, val order: Int = 0,
)

/** بيانات الهيكل كاملة (الإعداد). العظام مرتبة بحيث تأتي كل عظمة بعد أبيها. */
data class SkeletonData(
    val name: String,
    val bones: List<BoneData>,
    val slots: List<SlotData>,
    val skins: List<Skin>,
    val ik: List<IkData> = emptyList(),
    val animations: Map<String, Animation> = emptyMap(),
    val fps: Float = 24f,
    /** معلومات تبقى مع الملف: المصدر والترخيص ونسخة شخبط. */
    val meta: Map<String, String> = emptyMap(),
) {
    val boneIndex: Map<String, Int> = bones.withIndex().associate { it.value.name to it.index }
    val slotIndex: Map<String, Int> = slots.withIndex().associate { it.value.name to it.index }

    fun bone(name: String) = bones[boneIndex[name] ?: throw RigError("لا توجد عظمة باسم «$name»")]

    /** يفحص سلامة الهيكل: الأسماء فريدة، الأب موجود وقبل الابن، الخانات على عظام موجودة. */
    fun validate(): List<String> {
        val out = mutableListOf<String>()
        val seen = HashSet<String>()
        for ((i, b) in bones.withIndex()) {
            if (!seen.add(b.name)) out += "اسم عظمة مكرر: ${b.name}"
            if (i == 0 && b.parent != null) out += "العظمة الأولى يجب أن تكون الجذر"
            if (i > 0) {
                val p = b.parent
                if (p == null) out += "العظمة ${b.name} بلا أب"
                else if ((boneIndex[p] ?: Int.MAX_VALUE) >= i) out += "أب العظمة ${b.name} غير موجود أو يأتي بعدها"
            }
            b.limit?.let { if (it.min > it.max) out += "حدود مفصل مقلوبة في ${b.name}" }
        }
        val sseen = HashSet<String>()
        for (s in slots) {
            if (!sseen.add(s.name)) out += "اسم خانة مكرر: ${s.name}"
            if (s.bone !in boneIndex) out += "الخانة ${s.name} على عظمة غير موجودة ${s.bone}"
        }
        for (sk in skins) for ((slot, m) in sk.attachments) {
            if (slot !in slotIndex) out += "الجلد ${sk.name} يشير لخانة غير موجودة $slot"
            for (a in m.values) {
                val ws = when (a) { is Attachment.Mesh -> a.weights; is Attachment.Vector -> a.weights; is Attachment.Clipping -> a.weights; else -> null } ?: continue
                for ((vi, w) in ws.withIndex()) {
                    val sum = w.sumOf { it.weight.toDouble() }
                    if (abs(sum - 1.0) > 0.02) out += "أوزان الرأس $vi في ${a.name} مجموعها ${"%.2f".format(sum)} وليس 1"
                    if (w.any { it.bone !in bones.indices }) out += "وزن يشير لعظمة غير موجودة في ${a.name}"
                }
            }
        }
        for (k in ik) {
            if (k.bones.size !in 1..2) out += "IK ${k.name}: عدد العظام يجب 1 أو 2"
            if ((k.bones + k.target).any { it !in boneIndex }) out += "IK ${k.name}: عظمة غير موجودة"
        }
        return out
    }
}

class RigError(msg: String) : Exception(msg)

/** حالة عظمة أثناء التحريك (القيم المحلية بعد تطبيق الحركات). */
class Bone(val data: BoneData, val parent: Bone?) {
    var x = data.x; var y = data.y; var rotation = data.rotation
    var scaleX = data.scaleX; var scaleY = data.scaleY; var shearX = data.shearX; var shearY = data.shearY
    var world = Mat()

    fun reset() { x = data.x; y = data.y; rotation = data.rotation; scaleX = data.scaleX; scaleY = data.scaleY; shearX = data.shearX; shearY = data.shearY }

    fun localMat() = Mat.local(x, y, rotation, scaleX, scaleY, shearX, shearY)

    fun updateWorld() {
        val l = localMat()
        val p = parent?.world
        if (p == null) { world = l; return }
        world = when (data.inherit) {
            Inherit.NORMAL -> p * l
            else -> {
                val s = hypot(p.a, p.b).let { if (it < 1e-12f) 0f else it }
                val ux = if (s == 0f) 1f else p.a / s; val uy = if (s == 0f) 0f else p.b / s
                val det = p.det
                val q = when (data.inherit) {
                    Inherit.ONLY_TRANSLATION -> Mat()
                    Inherit.NO_ROTATION_OR_REFLECTION -> Mat(s, 0f, 0f, if (s == 0f) 0f else abs(det) / s)
                    Inherit.NO_SCALE -> { val f = if (det < 0) -1f else 1f; Mat(ux, uy, -uy * f, ux * f) }
                    else -> Mat(ux, uy, -uy, ux)
                }
                val lin = q * Mat(l.a, l.b, l.c, l.d)
                Mat(lin.a, lin.b, lin.c, lin.d, p.a * l.tx + p.c * l.ty + p.tx, p.b * l.tx + p.d * l.ty + p.ty)
            }
        }
    }

    /** طرف العظمة في العالم. */
    fun tipX() = world.x(data.length, 0f)
    fun tipY() = world.y(data.length, 0f)
}

class Slot(val data: SlotData, val bone: Bone) {
    var color = data.color
    var attachment: String? = data.attachment
    fun reset() { color = data.color; attachment = data.attachment }
}

/** نسخة حية من الهيكل تُحرَّك وتُرسم. لا تغيّر [data] أبداً. */
class Skeleton(val data: SkeletonData) {
    val bones: List<Bone>
    val slots: List<Slot>
    var drawOrder: MutableList<Slot>
    var skin: Skin? = null
    /** أهداف IK يضعها الوكيل مباشرة (بالعالم) وتتقدم على عظام الأهداف. */
    val ikGoals = HashMap<String, Pair<Float, Float>>()

    init {
        val list = ArrayList<Bone>(data.bones.size)
        for (b in data.bones) list += Bone(b, b.parent?.let { p -> list[data.boneIndex.getValue(p)] })
        bones = list
        slots = data.slots.map { Slot(it, bones[data.boneIndex[it.bone] ?: throw RigError("خانة على عظمة غير موجودة")]) }
        drawOrder = slots.toMutableList()
    }

    fun bone(name: String) = bones[data.boneIndex[name] ?: throw RigError("لا توجد عظمة «$name»")]
    fun findBone(name: String) = data.boneIndex[name]?.let { bones[it] }
    fun slot(name: String) = slots[data.slotIndex[name] ?: throw RigError("لا توجد خانة «$name»")]

    fun setupPose() { bones.forEach { it.reset() }; slots.forEach { it.reset() }; drawOrder = slots.toMutableList() }

    fun attachment(slot: Slot): Attachment? {
        val n = slot.attachment ?: return null
        skin?.attachments?.get(slot.data.name)?.get(n)?.let { return it }
        return data.skins.firstOrNull { it.name == "default" }?.attachments?.get(slot.data.name)?.get(n)
    }

    /** يحسب التحويلات العالمية ثم يطبق قيود IK وحدود المفاصل. */
    fun updateWorld() {
        for (b in bones) { b.data.limit?.let { b.rotation = b.rotation.coerceIn(b.data.rotation + it.min, b.data.rotation + it.max) }; b.updateWorld() }
        for (k in data.ik.sortedBy { it.order }) solveIk(k)
    }

    private fun solveIk(k: IkData) {
        if (k.mix <= 0f) return
        val goal = ikGoals[k.name] ?: bone(k.target).let { it.world.tx to it.world.ty }
        val chain = k.bones.map { bone(it) }
        if (chain.size == 1) {
            val b = chain[0]
            val pw = b.parent?.world ?: Mat()
            val ang = atan2(goal.second - b.world.ty, goal.first - b.world.tx) / DEG
            b.rotation += wrap(ang - b.world.rotation) * k.mix * sign(pw)
            limitAndUpdateFrom(b)
            return
        }
        val (b1, b2) = chain
        val l1 = hypot(b2.world.tx - b1.world.tx, b2.world.ty - b1.world.ty)
        val l2 = b2.data.length * hypot(b2.world.a, b2.world.b)
        if (l1 < 1e-4f || l2 < 1e-4f) return
        val sol = twoBone(b1.world.tx, b1.world.ty, goal.first, goal.second, l1, l2, if (k.bendPositive) 1 else -1) ?: return
        val pw = b1.parent?.world ?: Mat()
        val sg = sign(pw)
        // الزاوية الحالية للعظمة الأولى = زاوية الاتجاه منها إلى مفصل الثانية
        val cur1 = atan2(b2.world.ty - b1.world.ty, b2.world.tx - b1.world.tx) / DEG
        b1.rotation += wrap(sol.first - cur1) * k.mix * sg
        limitAndUpdateFrom(b1)
        val cur2 = b2.world.rotation
        b2.rotation += wrap(sol.second - cur2) * k.mix * sign(b1.world)
        limitAndUpdateFrom(b2)
    }

    private fun sign(m: Mat) = if (m.det < 0) -1f else 1f

    private fun limitAndUpdateFrom(b: Bone) {
        b.data.limit?.let { b.rotation = b.rotation.coerceIn(b.data.rotation + it.min, b.data.rotation + it.max) }
        val i = bones.indexOf(b)
        // نحدّث العظمة وكل أحفادها (العظام مرتبة فالأحفاد بعدها)
        val under = HashSet<Bone>().apply { add(b) }
        for (j in i until bones.size) { val x = bones[j]; if (x === b || x.parent in under) { under += x; x.updateWorld() } }
    }

    /** نقطة رأس متجهي/شبكة في العالم (مع الأوزان إن وجدت). */
    fun worldPoints(slot: Slot, local: FloatArray, weights: List<List<Influence>>?): FloatArray {
        val out = FloatArray(local.size)
        if (weights == null) {
            val m = slot.bone.world
            for (i in local.indices step 2) { out[i] = m.x(local[i], local[i + 1]); out[i + 1] = m.y(local[i], local[i + 1]) }
        } else {
            for ((v, w) in weights.withIndex()) {
                var sx = 0f; var sy = 0f
                for (inf in w) { val m = bones[inf.bone].world; sx += m.x(inf.x, inf.y) * inf.weight; sy += m.y(inf.x, inf.y) * inf.weight }
                out[v * 2] = sx; out[v * 2 + 1] = sy
            }
        }
        return out
    }

    /** يحفظ الوضعية الحالية لكل العظام (للتراجع والمقارنة). */
    fun snapshot(): List<FloatArray> = bones.map { floatArrayOf(it.x, it.y, it.rotation, it.scaleX, it.scaleY, it.shearX, it.shearY) }
    fun restore(s: List<FloatArray>) { for ((b, v) in bones.zip(s)) { b.x = v[0]; b.y = v[1]; b.rotation = v[2]; b.scaleX = v[3]; b.scaleY = v[4]; b.shearX = v[5]; b.shearY = v[6] } }

    companion object {
        fun wrap(a: Float): Float { var x = a % 360f; if (x > 180f) x -= 360f; if (x <= -180f) x += 360f; if (abs(x + 180f) < 1e-6f) x = 180f; return x }

        /** IK بعظمتين في المستوى: زوايا العالم [العليا، السفلى] لوضع الطرف على الهدف. خارج المدى: السلسلة تشير للهدف. */
        fun twoBone(rx: Float, ry: Float, gx: Float, gy: Float, l1: Float, l2: Float, bend: Int): Pair<Float, Float>? {
            val dx = gx - rx; val dy = gy - ry
            val d = hypot(dx, dy).coerceIn(abs(l1 - l2) + 1e-4f, l1 + l2 - 1e-4f)
            if (!(d > 0f)) return null
            val base = atan2(dy, dx)
            val a = acos(((l1 * l1 + d * d - l2 * l2) / (2 * l1 * d)).coerceIn(-1f, 1f))
            val upper = base + bend * a
            val kx = rx + l1 * cos(upper); val ky = ry + l1 * sin(upper)
            val ex = rx + d * cos(base); val ey = ry + d * sin(base)
            val lower = atan2(ey - ky, ex - kx)
            return upper / DEG to lower / DEG
        }
    }
}
