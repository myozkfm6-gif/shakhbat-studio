package com.mersam.art

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

/**
 * دور شخصية في لقطة: مكانها، اتجاهها، حركتها أو وضعيتها، تعبيرها، وهل تتكلم.
 * المواضع بنسبة من عرض الخلفية (0..1) حتى تبقى صحيحة بأي دقة.
 */
data class Role(
    val character: String,
    val x: Float,
    val toX: Float = x,
    val yaw: Float = 0f,
    val motion: String? = null,
    val pose: String? = null,
    val expr: Expr = Expr.NEUTRAL,
    val size: Float = 0.62f,
    val depth: Float = 0f,
    val ground: String? = null,
    /** إزاحة طور الحركة (جزء من الدورة) لصورة ثابتة تلتقط لحظة مفتاحية من الحركة. */
    val phase: Float = 0f,
)

/** سطر حوار بتوقيته داخل اللقطة. */
data class Line(val speaker: String, val text: String, val start: Float, val end: Float)

/** حركة الكاميرا: تكبير وإزاحة أفقية من البداية إلى النهاية، مع اهتزاز اختياري للكوميديا. */
data class Camera(val zoom0: Float = 1f, val zoom1: Float = 1f, val pan0: Float = 0.5f, val pan1: Float = 0.5f, val shake: Float = 0f) {
    val ar: String get() = when {
        zoom1 > zoom0 + 0.05f -> "تقريب"
        zoom1 < zoom0 - 0.05f -> "إبعاد"
        abs(pan1 - pan0) > 0.05f -> "تحريك أفقي"
        shake > 0f -> "اهتزاز"
        else -> "ثابتة"
    }
}

/** لقطة واحدة: خلفية، وقت، أدوار، حوار، كاميرا، ومدة. */
data class Shot(
    val id: String,
    val title: String,
    val place: String,
    val time: TimeOfDay = TimeOfDay.DAY,
    val roles: List<Role>,
    val lines: List<Line> = emptyList(),
    val camera: Camera = Camera(),
    val seconds: Float = 3f,
    val sfx: List<String> = emptyList(),
    val caption: String? = null,
)

/** المصدر الثابت للخلفيات: تُبنى مرة واحدة لكل (مكان، وقت، مقاس) بدل كل إطار. */
class BackdropCache(private val width: Float, private val height: Float, private val panorama: Float) {
    private val map = HashMap<String, Backdrop>()
    fun get(place: String, t: TimeOfDay): Backdrop = map.getOrPut("$place/$t") { Backgrounds.build(place, width * panorama, height, t) }
}

/**
 * يرسم إطاراً من لقطة: الخلفية بمنظورها، ثم الشخصيات مرتبة بالعمق، كل منها بوضعية الحركة عند هذا الزمن،
 * وفمها على الحرف الصوتي إن كانت تتكلم، ثم فقاعات الكلام. كل الألوان من لوحات مقفلة.
 */
class FrameRenderer(val width: Int, val height: Int, val level: Level = Level.FINAL, val panorama: Float = 1.25f, val overrides: Map<String, CharacterSpec> = emptyMap()) {
    private val cache = BackdropCache(width.toFloat(), height.toFloat(), panorama)

    fun spec(id: String): CharacterSpec = overrides[id] ?: Cast.byId(id) ?: error("الشخصية «$id» غير موجودة في المكتبة")

    /** ما يحتاجه المدقق: لكل شخصية رسمها وموضعها بالبكسل. */
    class Placed(val role: Role, val drawing: CharacterDrawing, val xf: Xf)

    /** شريحة طبقة من الإطار (للمشروع القابل للتعديل): الخلفية، كل شخصية، والحوار. */
    class Layer(val id: String, val nameAr: String, val inks: List<Ink>, val labels: List<Label> = emptyList())

    class Frame(val picture: Picture, val placed: List<Placed>, val layers: List<Layer> = listOf(Layer("all", "الرسم", picture.inks, picture.labels)))

    fun render(shot: Shot, t: Float, visemes: (String, Float) -> Viseme? = { _, _ -> null }): Frame {
        val w = width.toFloat(); val h = height.toFloat()
        val bd = cache.get(shot.place, shot.time)
        val u = (t / max(0.01f, shot.seconds)).coerceIn(0f, 1f)
        val cam = shot.camera
        val zoom = lerp(cam.zoom0, cam.zoom1, Ease.inOut(u))
        val pan = lerp(cam.pan0, cam.pan1, Ease.inOut(u))
        val shake = if (cam.shake > 0f) P(kotlin.math.sin(t * 47f) * cam.shake * h * 0.01f, kotlin.math.cos(t * 39f) * cam.shake * h * 0.008f) else P(0f, 0f)
        // الكادر يرى نافذة عرضها w/zoom من خلفية عرضها bd.width، مركزها عند pan
        val viewW = w / zoom
        val left = ((bd.width - viewW) * pan).coerceIn(0f, max(0f, bd.width - viewW))
        val focusY = bd.groundY - h * 0.35f
        val top = (focusY - (h / zoom) * 0.62f).coerceIn(0f, max(0f, h - h / zoom))
        val camXf = Xf.t(shake.x, shake.y) * Xf.s(zoom) * Xf.t(-left, -top)

        val inks = ArrayList<Ink>()
        inks += Backgrounds.inks(bd, level, camXf)
        val layers = ArrayList<Layer>()
        layers += Layer("bg", "الخلفية: ${bd.nameAr}", ArrayList(inks))

        val placed = ArrayList<Placed>()
        val order = shot.roles.sortedBy { it.depth }
        for (r in order) {
            val sp = spec(r.character)
            val pose = poseFor(r, t)
            val speaking = shot.lines.firstOrNull { it.speaker == r.character && t >= it.start && t < it.end }
            val vis = if (speaking != null) visemes(r.character, t) ?: Viseme.A else null
            val blink = ((t + r.character.length * 0.37f) % 3.1f) < 0.12f && r.expr != Expr.SLEEP
            val face = Face(r.expr, vis, blink)
            // الجلوس بلا قطعة أثاث في الخلفية: ارسم كرسياً تحت الشخصية حتى لا تجلس على الهواء أو على طاولة
            val d = CharacterPainter.draw(sp, pose, face, furniture = pose.support != null && abs(pose.roll) < 1f && r.ground == null)
            val travelU = if (r.toX != r.x) Ease.inOut(u) else 0f
            val anchor = r.ground?.let { bd.anchors[it] }
            val bx = anchor?.x ?: (lerp(r.x, r.toX, travelU) * bd.width)
            val gy = r.ground?.let { bd.anchors[it]?.y } ?: bd.groundY
            var px = h * r.size * (1f - r.depth * 0.25f)
            val gyy = gy - r.depth * h * 0.05f
            // لا تخرج الشخصية من أعلى الكادر (قفزة عالية): صغّرها حول قدميها حتى يبقى رأسها ظاهراً
            val topUnits = d.bounds.t
            val screenTop = camXf.map(P(0f, gyy + topUnits * px / sp.height)).y
            val minTop = h * 0.08f
            if (screenTop < minTop) { val avail = (camXf.map(P(0f, gyy)).y - minTop); val need = camXf.map(P(0f, gyy)).y - screenTop; if (need > 1f) px *= (avail / need).coerceIn(0.5f, 1f) }
            val xf = camXf * Compose.place(sp, bx, gyy, px)
            val ci = Compose.inks(d, level, xf)
            inks += ci
            layers += Layer(r.character, sp.nameAr, ci)
            placed += Placed(r, d, xf)
        }
        val labels = ArrayList<Label>()
        val dialogStart = inks.size
        for (ln in shot.lines) if (t >= ln.start && t < ln.end) {
            val p = placed.firstOrNull { it.role.character == ln.speaker } ?: continue
            val head = p.xf.map(P(p.drawing.headBox.cx, p.drawing.headBox.t))
            bubble(inks, labels, ln.text, head, w, h)
        }
        shot.caption?.let {
            val cw = min(w * 0.9f, it.length * h * 0.03f + h * 0.08f)
            inks += Ink(Path.roundRect(w / 2, h * 0.065f, cw, h * 0.075f, h * 0.02f), 0xCC1B1630.toInt(), null, 0f, "caption")
            labels += Label(it, w / 2, h * 0.078f, h * 0.042f, 0xFFFFFFFF.toInt(), bold = true)
        }
        val paper = if (level.hasFill) bd.color("sky") else 0xFFFDFBF6.toInt()
        layers += Layer("dialog", "الحوار", inks.subList(dialogStart, inks.size).toList(), labels.toList())
        return Frame(Picture(width, height, paper, inks, labels), placed, layers)
    }

    fun poseFor(r: Role, t: Float): Pose {
        val m = r.motion?.let { Poses.motion(it) }
        val base = when {
            m != null -> m.at(t / m.beats + r.phase)
            r.pose != null -> Poses.named(r.pose)
            else -> Poses.IDLE.at(t / Poses.IDLE.beats)
        }
        // الشخصية المتنقلة تنظر باتجاه حركتها دائماً (حتى لا تمشي للخلف): +yaw لليمين، −yaw لليسار
        val yaw = if (r.toX != r.x && abs(r.yaw) > 20f) abs(r.yaw) * sign(r.toX - r.x) else r.yaw
        return base.copy(yaw = yaw + base.yaw)
    }

    private fun bubble(inks: MutableList<Ink>, labels: MutableList<Label>, text: String, head: P, w: Float, h: Float) {
        val size = h * 0.04f
        val lines = wrap(text, 22)
        val bw = min(w * 0.46f, size * 0.62f * lines.maxOf { it.length } + size * 1.6f)
        val bh = size * 1.35f * lines.size + size * 0.9f
        val cx = head.x.coerceIn(bw / 2 + 8f, w - bw / 2 - 8f)
        val cy = (head.y - bh / 2 - h * 0.05f).coerceAtLeast(bh / 2 + 8f)
        val white = 0xFFFFFFFF.toInt(); val black = 0xFF111111.toInt()
        val tail = Path.polygon(listOf(P(cx - size * 0.5f, cy + bh / 2 - 2f), P(cx + size * 0.5f, cy + bh / 2 - 2f), P(head.x.coerceIn(cx - bw / 2, cx + bw / 2), min(head.y - 4f, cy + bh / 2 + h * 0.045f))))
        val lw = max(2f, h / 300f)
        inks += Ink(tail, white, black, lw, "bubble")
        inks += Ink(Path.roundRect(cx, cy, bw, bh, size * 0.8f), white, black, lw, "bubble")
        // يغطي قاعدة الذيل داخل الفقاعة حتى لا يقطع خطه النص
        inks += Ink(Path.roundRect(cx, cy + bh / 2 - lw * 2.5f, size * 1.3f, lw * 3f, 0f), white, null, 0f, "bubble")
        lines.forEachIndexed { i, s -> labels += Label(s, cx, cy - bh / 2 + size * 1.15f + i * size * 1.35f, size, black) }
    }

    companion object {
        fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

        /** لف النص العربي على عدد أحرف تقريبي من دون كسر الكلمات. */
        fun wrap(text: String, n: Int): List<String> {
            val out = ArrayList<String>(); var cur = StringBuilder()
            for (word in text.split(' ')) {
                if (cur.isNotEmpty() && cur.length + word.length + 1 > n) { out += cur.toString(); cur = StringBuilder() }
                if (cur.isNotEmpty()) cur.append(' ')
                cur.append(word)
            }
            if (cur.isNotEmpty()) out += cur.toString()
            return out.ifEmpty { listOf("") }
        }
    }
}
