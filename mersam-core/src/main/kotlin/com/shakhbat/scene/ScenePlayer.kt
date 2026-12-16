package com.shakhbat.scene

import com.mersam.art.Cmd
import com.mersam.art.Ink
import com.mersam.art.Label
import com.mersam.art.P
import com.shakhbat.rig.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** طبقة جاهزة للرسم: الحبر بإحداثيات الطبقة، وتنزاح أفقياً بـ [dx] (الكاميرا والعمق). */
class Layer(val inks: List<Ink>, val labels: List<Label> = emptyList(), val dx: Float = 0f)

/**
 * يشغّل مشروع المشهد: يبني لكل شخصية هيكلها ومقطع حركتها من الأفعال، ويرسم كل إطار طبقات:
 * سماء (يتغير لونها بالوقت) ← بعيد ← المكان ← ظلام الليل ← الأضواء ← الأغراض والشخصيات ← الأمام ← المطر.
 */
class ScenePlayer(val p: SceneProject, private val showText: Boolean = !p.noText) {
    val W = p.width.toFloat(); val H = p.height.toFloat()
    val set: SetArt = Sets.build(p.set, maxOf(p.length, W), p.width, p.height, seed = (p.id.hashCode().toLong() and 0xFFFF) + 3)
    private val ground = set.groundY

    inner class ActorRt(val a: SActor) {
        val mascot = Mascots.byId(a.who)
        val design = if (mascot == null) com.shakhbat.rig.Cast.ALL.firstOrNull { it.id == a.who } ?: com.shakhbat.rig.Cast.BUNDUQ else null
        val view = when (a.view) { "front" -> View.FRONT; "three_q" -> View.THREE_Q; else -> View.SIDE }
        // الشخصيات المرحة: أمامي بس إذا انطلب صراحة، وغير ذلك ثلاثة أرباع (الجانبي القديم يصير ثلاثة أرباع إلها)
        val data: SkeletonData = mascot?.let { MascotBuilder.build(it, if (a.view == "front") 0f else 1f) } ?: CharacterBuilder.build(design!!, view)
        val unitH = mascot?.height ?: design!!.height
        val zoom = H * a.size / unitH
        val hidden: Set<String> = if (a.sky) setOf("legL", "legR", "footL", "footR", "armL", "armR", "handL", "handR", "shadow") else emptySet()
        val clip: Clip
        /** فترات المشي (للخطوات) وأحداث الصوت التلقائية. */
        val walks = ArrayList<Triple<Float, Float, Float>>() // بداية، نهاية، زمن الخطوة
        val autoSfx = ArrayList<Pair<Float, String>>()
        private val facingKeys = ArrayList<Pair<Float, Int>>()
        val skeleton = Skeleton(data)
        private val player: Player

        init {
            facingKeys += 0f to a.facing
            clip = buildClip()
            player = Player(skeleton).apply { set(0, Track(clip.toAnimation("scene", maxOf(clip.length, p.seconds)), false)) }
        }

        /** الشخصية المرحة بثلاثة أرباع: اليد اليسرى (المحلية) هي القريبة من الكاميرا دائماً، لأن الجذر ينقلب ويا الاتجاه. */
        val turned get() = mascot != null && a.view != "front"
        fun nearSide(t: Float): String = if (turned) "L" else if (facingAt(t) > 0) "R" else "L"
        fun facingAt(t: Float): Int = facingKeys.lastOrNull { it.first <= t }?.second ?: a.facing

        private fun hold(x: Float, y: Float, d: Float) = Clip().apply { key("root", Prop.TRANSLATE, 0f, x, y); key("root", Prop.TRANSLATE, d.coerceAtLeast(0.01f), x, y) }
        private fun shifted(c: Clip, t: Float): Clip = Clip(length = t) then c

        private fun buildClip(): Clip {
            var x = a.x / zoom; var y = a.y / zoom
            var main = hold(x, y, 0.01f)
            val overlays = ArrayList<Clip>()
            val legH = (mascot?.legLen ?: (design!!.thigh + design.shin))
            for (c in a.actions.sortedBy { it.at }) {
                val gap = c.at - main.length
                val parallel = c.type in setOf("wave", "drink", "expr", "face", "talk", "dizzy", "shiver", "look")
                if (!parallel && gap > 0.001f) main = main then hold(x, y, gap)
                val start = maxOf(c.at, if (parallel) c.at else main.length)
                when (c.type) {
                    "walk", "run", "sneak" -> {
                        val tx = c.x / zoom
                        if (abs(tx - x) > 1f) {
                            facingKeys += start to (if (tx > x) 1 else -1)
                            val speed0 = when (c.type) { "run" -> 2.3f; "sneak" -> 0.55f; else -> 1f }
                            val stride = legH * (if (c.type == "run") 1.3f else 0.95f)
                            var speed = speed0
                            if (c.dur > 0f) { val steps = kotlin.math.ceil(abs(tx - x) / stride).toInt().coerceAtLeast(1); speed = (steps * 0.42f / c.dur).coerceIn(0.3f, 4f) }
                            val w = Motion.walk(x, tx, stride = stride, speed = speed, bob = legH * 0.08f)
                            val withY = if (y != 0f) w.copy().also { cl -> cl.bones[("root" to Prop.TRANSLATE)]?.replaceAll { k -> k.copy(b = y) } } else w
                            walks += Triple(start, start + w.length, 0.42f / speed)
                            main = main then withY; x = tx
                        }
                    }
                    "jump" -> {
                        val travel = (c.x / zoom - x) / c.n.coerceAtLeast(1)
                        if (travel != 0f) facingKeys += start to (if (travel > 0) 1 else -1)
                        for (k in 0 until c.n.coerceAtLeast(1)) autoSfx += (start + k * 1.14f + 0.26f) to "boing"
                        main = main then Motion.jump(c.n.coerceAtLeast(1), height = unitH * 0.45f, travel = travel, crouch = legH * 0.25f, startX = x)
                        x += travel * c.n.coerceAtLeast(1)
                    }
                    "sit" -> main = main then Motion.sit(drop = legH * 0.55f)
                    "stand" -> main = main then Motion.stand()
                    "nod" -> main = main then Motion.nod(c.n.coerceAtLeast(1), true)
                    "shake_head" -> main = main then Motion.shake(0.01f, 0f) then Motion.nod(c.n.coerceAtLeast(1), false)
                    "bounce" -> main = main then Gags.bounce(x, y, c.n.coerceAtLeast(1), unitH * 0.12f)
                    "fall" -> { main = main then Gags.fall(x, y, facingAt(start), dur = 0.55f, lie = c.dur.coerceAtLeast(0.6f)); autoSfx += (start + 0.45f) to "thud" }
                    "slip" -> { main = main then Gags.slip(x, y, facingAt(start), lie = c.dur.coerceAtLeast(0.8f)); autoSfx += start to "zip"; autoSfx += (start + 0.4f) to "thud" }
                    "spin" -> { main = main then Gags.spin(x, y, c.n.coerceAtLeast(1), c.dur.takeIf { it > 0f } ?: 0.6f * c.n.coerceAtLeast(1)); autoSfx += start to "whoosh" }
                    "flat" -> { main = main then Gags.flat(x, y, c.dur.coerceAtLeast(1f)); autoSfx += start to "bonk" }
                    "stretch" -> main = main then Gags.stretch(x, y, c.dur.coerceAtLeast(0.8f))
                    "tremble" -> main = main then Gags.tremble(x, y, c.dur.coerceAtLeast(0.8f))
                    "hide" -> main = main then Gags.scaleTo(x, y, 0.02f, c.dur.coerceAtLeast(0.3f))
                    "appear" -> { main = main then Gags.scaleTo(x, y, 1f, c.dur.coerceAtLeast(0.3f)); autoSfx += start to "pop" }
                    "move", "fly" -> {
                        val tx = c.x / zoom; val ty = c.y / zoom; val d = c.dur.coerceAtLeast(0.2f)
                        if (abs(tx - x) > 1f) facingKeys += start to (if (tx > x) 1 else -1)
                        main = main then Clip().apply { key("root", Prop.TRANSLATE, 0f, x, y); key("root", Prop.TRANSLATE, d, tx, ty, if (c.type == "fly") Curve.EASE_IN else Curve.EASE_IN_OUT) }
                        x = tx; y = ty
                    }
                    "idle" -> main = main then hold(x, y, c.dur.coerceAtLeast(0.1f))
                    "wave" -> overlays += shifted(Motion.wave(nearSide(start), c.n.coerceAtLeast(1)), start)
                    "drink" -> overlays += shifted(Gags.drink(c.n.coerceAtLeast(1)), start)
                    "expr" -> overlays += shifted(Motion.expression(c.name.ifBlank { "smile" }), start)
                    "dizzy" -> overlays += shifted(Gags.dizzy(c.dur.coerceAtLeast(1f)), start)
                    "shiver" -> overlays += shifted(Motion.shake(c.dur.coerceAtLeast(0.5f), legH * 0.06f), start)
                    "talk" -> overlays += shifted(Gags.talk(c.dur.coerceAtLeast(0.6f)), start)
                    "look" -> overlays += shifted(Motion.gaze(if (c.x >= 0) 1f else -1f, c.y.coerceIn(-1f, 1f)), start)
                    "face" -> facingKeys += start to (if (c.n >= 0) 1 else -1)
                }
            }
            if (main.length < p.seconds) main = main then hold(x, y, p.seconds - main.length)
            var out = Motion.breathe(p.seconds, 2.2f, 0.8f) with main
            for (o in overlays) out = out with o
            // رمش طبيعي غير منتظم
            var t = 1.3f + (a.id.hashCode() and 7) * 0.2f
            while (t < p.seconds) { out = out with shifted(Motion.blink(), t); t += 2.6f + ((a.id.hashCode() + t.toInt()) and 3) * 0.6f }
            facingKeys.sortBy { it.first }
            return out
        }

        fun pose(t: Float) {
            player.pose(t)
            skeleton.bone("root").scaleX = facingAt(t).toFloat()
            skeleton.updateWorld()
        }
        fun rootX() = skeleton.bone("root").x * zoom
        fun camera(camX: Float) = Camera(p.width, p.height, originX = -camX, originY = ground, zoom = zoom)
    }

    val actors = p.actors.map { ActorRt(it) }

    /** موضع الكاميرا (يسار الإطار بإحداثيات المكان). */
    fun cameraX(t: Float): Float {
        val maxX = (maxOf(p.length, W) - W).coerceAtLeast(0f)
        val c = p.camera
        return when {
            c.startsWith("follow:") -> {
                val ids = c.removePrefix("follow:").split(',')
                val list = actors.filter { it.a.id in ids }.ifEmpty { actors.take(1) }
                if (list.isEmpty()) 0f else { list.forEach { it.pose(t) }; (list.map { it.rootX() }.average().toFloat() - W * 0.45f).coerceIn(0f, maxX) }
            }
            c.startsWith("pan:") -> { val v = c.removePrefix("pan:").split(':').mapNotNull { it.toFloatOrNull() }; val k = (t / p.seconds).coerceIn(0f, 1f); val e = k * k * (3 - 2 * k); ((v.getOrElse(0) { 0f }) + ((v.getOrElse(1) { maxX }) - (v.getOrElse(0) { 0f })) * e).coerceIn(0f, maxX) }
            else -> (c.removePrefix("fixed:").toFloatOrNull() ?: 0f).coerceIn(0f, maxX)
        }
    }

    // ----------------------------------------------------------------- السماء
    private data class SkyLook(val top: Int, val bottom: Int, val dark: Float, val night: Float)
    private val LOOKS = mapOf(
        "day" to SkyLook(0xFF6EC6F0.toInt(), 0xFFD4F1FB.toInt(), 0f, 0f),
        "dawn" to SkyLook(0xFF7E8CC9.toInt(), 0xFFF9C88B.toInt(), 0.18f, 0.2f),
        "sunset" to SkyLook(0xFF5B4B9A.toInt(), 0xFFFF9E5E.toInt(), 0.25f, 0.35f),
        "night" to SkyLook(0xFF0E1A3A.toInt(), 0xFF2B3A6B.toInt(), 0.5f, 1f),
    )
    private fun mix(a: Int, b: Int, k: Float): Int {
        fun c(s: Int): Int = (((a ushr s) and 255) * (1 - k) + ((b ushr s) and 255) * k).toInt().coerceIn(0, 255) shl s
        return c(24) or c(16) or c(8) or c(0)
    }
    private fun lookAt(t: Float): SkyLook {
        val keys = p.sky.sortedBy { it.at }
        val i = keys.indexOfLast { it.at <= t }.coerceAtLeast(0)
        val cur = LOOKS[keys[i].mode] ?: LOOKS.getValue("day")
        val prev = if (i > 0) LOOKS[keys[i - 1].mode] ?: cur else cur
        val k = if (i > 0) ((t - keys[i].at) / 2.2f).coerceIn(0f, 1f) else 1f
        return SkyLook(mix(prev.top, cur.top, k), mix(prev.bottom, cur.bottom, k), prev.dark + (cur.dark - prev.dark) * k, prev.night + (cur.night - prev.night) * k)
    }
    private val stars = Sets.Rng(5).let { r -> List(70) { P(r.r(0f, W), r.r(0f, H * 0.55f)) to r.r(1.5f, 3.2f) } }
    private val clouds = Sets.Rng(9).let { r -> List(5) { Triple(r.r(0f, W * 1.5f), r.r(H * 0.06f, H * 0.3f), r.r(60f, 120f)) } }
    private val cloudShapes = clouds.mapIndexed { i, (_, _, s) -> Sets.puff(0f, 0f, s, s * 0.45f, 8, Sets.Rng(i + 20L)) }

    private fun alpha(c: Int, k: Float) = (((c ushr 24) * k).toInt().coerceIn(0, 255) shl 24) or (c and 0xFFFFFF)
    private fun moved(cmds: List<Cmd>, dx: Float, dy: Float) = cmds.map { when (it) { is Cmd.Move -> Cmd.Move(P(it.p.x + dx, it.p.y + dy)); is Cmd.Line -> Cmd.Line(P(it.p.x + dx, it.p.y + dy)); is Cmd.Cubic -> Cmd.Cubic(P(it.c1.x + dx, it.c1.y + dy), P(it.c2.x + dx, it.c2.y + dy), P(it.p.x + dx, it.p.y + dy)); else -> it } }

    private fun skyLayer(t: Float, look: SkyLook): Layer {
        val out = ArrayList<Ink>()
        val bands = 18
        for (i in 0 until bands) out += Ink(Sets.rect(-2f, H * i / bands - 1f, W + 4f, H / bands + 2f), mix(look.top, look.bottom, i / (bands - 1f)), null, 0f, "سماء")
        if (look.night > 0.05f) for ((pt, r) in stars) out += Ink(Sets.circle(pt.x, pt.y, r), alpha(0xFFFFF6D0.toInt(), look.night * (0.6f + 0.4f * sin(t * 2f + pt.x).toFloat())), null, 0f, "نجمة")
        val ca = 1f - look.night * 0.8f
        clouds.forEachIndexed { i, (x0, y, _) ->
            val x = ((x0 + t * (8f + i * 3f)) % (W * 1.6f)) - W * 0.3f
            out += Ink(moved(cloudShapes[i], x, y), alpha(0xFFFFFFFF.toInt(), ca), alpha(0x33000000, ca), 2f, "غيمة")
        }
        return Layer(out)
    }

    // ----------------------------------------------------------------- الأغراض والمطر
    private fun rainLayer(t: Float, heavy: Boolean): Layer {
        val n = if (heavy) 260 else 130; val out = ArrayList<Ink>(n + 40)
        val r = Sets.Rng(77); val len = if (heavy) 34f else 24f; val speed = if (heavy) 1500f else 1100f
        val cmds = ArrayList<Cmd>(n * 2)
        for (i in 0 until n) {
            val x0 = r.r(-100f, W + 100f); val ph = r.f()
            val y = ((ph * (H + 200f) + t * speed) % (H + 200f)) - 100f
            val x = x0 + (y / H) * -60f
            cmds += Cmd.Move(P(x, y)); cmds += Cmd.Line(P(x - 8f, y + len))
        }
        out += Ink(cmds, null, 0x99DDEBFF.toInt(), if (heavy) 2.6f else 2f, "مطر")
        // طرطشة على الأرض
        val sp = ArrayList<Cmd>()
        for (i in 0 until (if (heavy) 40 else 20)) {
            val k = (t * 7f + i * 0.37f) % 1f; val sx = Sets.Rng(i + floor(t * 7f + i * 0.37f).toLong() * 131).r(0f, W)
            val rr = 4f + k * 14f; val gy = ground + 18f + (i % 5) * 8f
            sp += Cmd.Move(P(sx - rr, gy)); sp += Cmd.Cubic(P(sx - rr * 0.6f, gy - rr * 0.6f), P(sx + rr * 0.6f, gy - rr * 0.6f), P(sx + rr, gy))
        }
        out += Ink(sp, null, 0x88FFFFFF.toInt(), 2f, "طرطشة")
        return Layer(out)
    }

    /** مظلة (شمسية) فوق راس الشخصية ممسوكة باليد. */
    private fun umbrella(ar: ActorRt, cam: Camera, items: List<DrawItem.Vec>, color: Int): List<Ink> {
        var minY = Float.MAX_VALUE; var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE
        for (d in items) for (c in d.ink.cmds) { val q = when (c) { is Cmd.Move -> c.p; is Cmd.Line -> c.p; is Cmd.Cubic -> c.p; else -> null } ?: continue; if (q.y < minY) minY = q.y; if (q.x < minX) minX = q.x; if (q.x > maxX) maxX = q.x }
        if (minY == Float.MAX_VALUE) return emptyList()
        val hand = ar.skeleton.bone("hand" + ar.nearSide(0f)).world
        val hx = cam.sx(hand.tx); val hy = cam.sy(hand.ty)
        val cx = (minX + maxX) / 2; val r = (maxX - minX) * 0.85f + H * 0.05f; val cy = minY - H * 0.04f
        val out = ArrayList<Ink>()
        out += Ink(Sets.line(cx, cy, hx, hy) , null, Sets.LINE, 4f, "عصا الشمسية")
        val dome = listOf(Cmd.Move(P(cx - r, cy)), Cmd.Cubic(P(cx - r, cy - r * 0.75f), P(cx + r, cy - r * 0.75f), P(cx + r, cy)),
            Cmd.Cubic(P(cx + r * 0.75f, cy - r * 0.12f), P(cx + r * 0.55f, cy - r * 0.12f), P(cx + r / 3, cy)),
            Cmd.Cubic(P(cx + r * 0.2f, cy - r * 0.12f), P(cx - r * 0.2f, cy - r * 0.12f), P(cx - r / 3, cy)),
            Cmd.Cubic(P(cx - r * 0.55f, cy - r * 0.12f), P(cx - r * 0.75f, cy - r * 0.12f), P(cx - r, cy)), Cmd.Close)
        out += Ink(dome, color, Sets.LINE, 4f, "شمسية")
        out += Ink(listOf(Cmd.Move(P(cx - r / 3, cy)), Cmd.Cubic(P(cx - r / 3, cy - r * 0.4f), P(cx - r * 0.12f, cy - r * 0.58f), P(cx, cy - r * 0.58f)), Cmd.Move(P(cx + r / 3, cy)), Cmd.Cubic(P(cx + r / 3, cy - r * 0.4f), P(cx + r * 0.12f, cy - r * 0.58f), P(cx, cy - r * 0.58f))), null, Sets.shade(color, 0.7f), 3f, "خطوط الشمسية")
        out += Ink(Sets.circle(cx, cy - r * 0.6f, 5f), Sets.LINE, null, 0f, "رأس الشمسية")
        out += Ink(listOf(Cmd.Move(P(hx, hy)), Cmd.Cubic(P(hx, hy + 14f), P(hx + 14f, hy + 14f), P(hx + 14f, hy + 4f))), null, Sets.LINE, 4f, "مقبض")
        return out
    }

    private fun cup(ar: ActorRt, cam: Camera): List<Ink> {
        val hand = ar.skeleton.bone("hand" + ar.nearSide(0f)).world
        val x = cam.sx(hand.tx); val y = cam.sy(hand.ty)
        val s = H * 0.03f
        return listOf(
            Ink(Sets.poly(x - s * 0.5f to y - s * 1.2f, x + s * 0.5f to y - s * 1.2f, x + s * 0.4f to y + s * 0.2f, x - s * 0.4f to y + s * 0.2f), 0xDDF7E7C1.toInt(), Sets.LINE, 3f, "استكان"),
            Ink(Sets.rect(x - s * 0.45f, y - s * 0.9f, s * 0.9f, s * 0.9f), 0xCC9B4A1E.toInt(), null, 0f, "چاي"),
        )
    }

    /** الإطار رقم [i] كطبقات. */
    /** اسم الشخصية للطبقة بمشروع الاستوديو. */
    fun actorName(ar: ActorRt): String = ar.mascot?.nameAr ?: ar.design?.nameAr ?: ar.a.id

    /**
     * نفس الإطار مقسوم لطبقات بأسماء (لتحويل المشهد لمشروع بمحرك الرسم): السماء، الخلفية، الأشياء الخلفية،
     * كل شخصية بطبقة، الأشياء الأمامية، المقدمة والطقس. الترتيب نفسه بالضبط، فالدمج يطلع نفس [frame].
     */
    fun frameParts(i: Int): List<Pair<String, List<Layer>>> {
        val t = i / p.fps.toFloat()
        val look = lookAt(t)
        val camX = cameraX(t)
        val parts = ArrayList<Pair<String, List<Layer>>>()
        parts += "السماء" to listOf(skyLayer(t, look))
        val bg = ArrayList<Layer>()
        bg += Layer(set.far, emptyList(), -camX * 0.45f)
        bg += Layer(set.near, if (showText) set.labels else emptyList(), -camX)
        if (look.dark > 0.01f) bg += Layer(listOf(Ink(Sets.rect(-10f, -10f, W + 20f, H + 20f), alpha(0xFF101A3C.toInt(), look.dark), null, 0f, "ظلام")))
        if (look.night > 0.05f) {
            bg += Layer(set.lights.filter { it.part.startsWith("far:") }.map { it.copy(fill = it.fill?.let { c -> alpha(c, look.night) }) }, emptyList(), -camX * 0.45f)
            bg += Layer(set.lights.filter { !it.part.startsWith("far:") }.map { it.copy(fill = it.fill?.let { c -> alpha(c, look.night) }) }, emptyList(), -camX)
        }
        parts += "الخلفية" to bg
        fun itemInks(front: Boolean): List<Ink> { val inks = ArrayList<Ink>(); for (it in p.items) if (it.front == front) { val st = Items.stateAt(it, t) ?: continue; inks += Items.draw(it.kind, st.x - camX, ground - st.y, it.size, it.color, st.rot, st.scale, t) }; return inks }
        parts += "أشياء خلف" to listOf(Layer(itemInks(false)))
        for (ar in actors.sortedBy { if (it.a.sky) 0 else 1 }) {
            ar.pose(t)
            val inks = ArrayList<Ink>()
            val cam = ar.camera(camX).let { c -> if (ar.a.sky || ar.a.y != 0f) c.copy(originY = ground - 0f) else c }
            val items = RigRender.items(ar.skeleton, cam, ar.hidden).filterIsInstance<DrawItem.Vec>()
            val umb = "umbrella" in ar.a.props
            if (umb) inks += umbrella(ar, cam, items, ar.a.propColor).take(1)
            inks += items.map { it.ink }
            if (umb) inks += umbrella(ar, cam, items, ar.a.propColor).drop(1)
            if ("cup" in ar.a.props) inks += cup(ar, cam)
            parts += actorName(ar) to listOf(Layer(inks))
        }
        parts += "أشياء كدام" to listOf(Layer(itemInks(true)))
        val fr = ArrayList<Layer>()
        if (set.front.isNotEmpty()) fr += Layer(set.front, emptyList(), -camX)
        if (look.dark > 0.01f) fr += Layer(listOf(Ink(Sets.rect(-10f, -10f, W + 20f, H + 20f), alpha(0xFF101A3C.toInt(), look.dark * 0.35f), null, 0f, "ظلام")))
        if (p.weather == "rain" || p.weather == "heavy_rain") fr += rainLayer(t, p.weather == "heavy_rain")
        parts += "المقدمة والطقس" to fr
        return parts
    }

    fun frame(i: Int): List<Layer> = frameParts(i).flatMap { it.second }

    /** نفس الإطار كصورة واحدة (للفحص والمعاينة على JVM). */
    fun picture(i: Int): com.mersam.art.Picture {
        val inks = ArrayList<Ink>(); val labels = ArrayList<Label>()
        for (l in frame(i)) {
            if (l.dx == 0f) inks += l.inks else inks += l.inks.map { it.copy(cmds = moved(it.cmds, l.dx, 0f)) }
            labels += l.labels.map { it.copy(x = it.x + l.dx) }
        }
        return com.mersam.art.Picture(p.width, p.height, 0xFFFFFFFF.toInt(), inks, labels)
    }

    /** كل أحداث الصوت: المكتوبة بالمشروع + التلقائية من الحركة (قفز، سقوط، خطوات). */
    fun soundPlan(): Sfx.Plan {
        val beds = ArrayList<Sfx.Bed>(); val hits = ArrayList<Pair<Float, String>>()
        for (s in p.sounds) {
            val name = s.substringBefore('@'); val range = s.substringAfter('@', "")
            if (range.isEmpty()) { beds += Sfx.Bed(name, 0f, p.seconds); continue }
            val parts = range.split('-').mapNotNull { it.toFloatOrNull() }
            if (parts.size >= 2) beds += Sfx.Bed(name, parts[0], parts[1]) else if (parts.size == 1) hits += parts[0] to name
        }
        val auto = p.sounds.any { it == "footsteps" || it == "auto" }
        for (ar in actors) {
            hits += ar.autoSfx
            if (auto && !ar.a.sky) for ((a, b, step) in ar.walks) { var t = a + step * 0.9f; while (t < b) { hits += t to "step"; t += step } }
        }
        return Sfx.Plan(p.seconds, beds.filter { it.name != "footsteps" && it.name != "auto" }, hits.filter { it.first in 0f..p.seconds }.sortedBy { it.first })
    }
}

/** حركات كوميدية تحافظ على موضع الشخصية (الجذر مطلق بالمكان). */
object Gags {
    fun bounce(x: Float, y: Float, n: Int, height: Float, period: Float = 0.45f) = Clip().apply {
        for (i in 0 until n) {
            val t = i * period
            key("root", Prop.TRANSLATE, t, x, y, Curve.EASE_OUT); key("root", Prop.TRANSLATE, t + period / 2, x, y + height, Curve.EASE_IN)
            key("body", Prop.SCALE, t, 1.12f, 0.88f, Curve.EASE_OUT); key("body", Prop.SCALE, t + period * 0.25f, 0.94f, 1.08f); key("body", Prop.SCALE, t + period * 0.8f, 1f, 1f)
        }
        key("root", Prop.TRANSLATE, n * period, x, y); key("body", Prop.SCALE, n * period + 0.1f, 1f, 1f)
    }
    fun fall(x: Float, y: Float, dir: Int, dur: Float, lie: Float) = Clip().apply {
        val a = -80f * dir
        key("root", Prop.ROTATE, 0f, 0f); key("root", Prop.ROTATE, dur * 0.8f, a * 1.06f, curve = Curve.EASE_IN); key("root", Prop.ROTATE, dur, a, curve = Curve.EASE_OUT)
        key("root", Prop.TRANSLATE, 0f, x, y); key("root", Prop.TRANSLATE, dur, x + 12f * dir, y + 6f, Curve.EASE_IN)
        key("root", Prop.ROTATE, dur + lie, a); key("root", Prop.TRANSLATE, dur + lie, x + 12f * dir, y + 6f)
        key("root", Prop.ROTATE, dur + lie + 0.45f, 0f, curve = Curve.OVERSHOOT); key("root", Prop.TRANSLATE, dur + lie + 0.45f, x, y)
        for (s in listOf("L", "R")) { key("upperArm$s", Prop.ROTATE, dur * 0.5f, if (s == "L") 130f else -130f); key("upperArm$s", Prop.ROTATE, dur + lie + 0.45f, 0f) }
        att("eyeL", dur, "closed"); att("eyeR", dur, "closed"); att("eyeL", dur + lie, "open"); att("eyeR", dur + lie, "open")
    }
    fun slip(x: Float, y: Float, dir: Int, lie: Float) = Clip().apply {
        // الرجلين تطير لقدام والجسم يوگع على ظهره
        key("root", Prop.ROTATE, 0f, 0f); key("root", Prop.ROTATE, 0.25f, 60f * dir, curve = Curve.EASE_OUT); key("root", Prop.ROTATE, 0.4f, 88f * dir, curve = Curve.EASE_IN)
        key("root", Prop.TRANSLATE, 0f, x, y); key("root", Prop.TRANSLATE, 0.2f, x + 10f * dir, y + 30f, Curve.EASE_OUT); key("root", Prop.TRANSLATE, 0.4f, x + 16f * dir, y + 8f, Curve.EASE_IN)
        key("root", Prop.ROTATE, 0.4f + lie, 88f * dir); key("root", Prop.TRANSLATE, 0.4f + lie, x + 16f * dir, y + 8f)
        key("root", Prop.ROTATE, 0.9f + lie, 0f, curve = Curve.OVERSHOOT); key("root", Prop.TRANSLATE, 0.9f + lie, x + 16f * dir, y)
        att("eyeL", 0.1f, "wide"); att("eyeR", 0.1f, "wide"); att("mouth", 0.1f, "O"); att("eyeL", 0.45f, "closed"); att("eyeR", 0.45f, "closed")
        att("eyeL", 0.4f + lie, "open"); att("eyeR", 0.4f + lie, "open"); att("mouth", 0.4f + lie, "rest")
    }
    fun spin(x: Float, y: Float, n: Int, dur: Float) = Clip().apply {
        key("root", Prop.TRANSLATE, 0f, x, y); key("root", Prop.TRANSLATE, dur, x, y)
        key("root", Prop.ROTATE, 0f, 0f, curve = Curve.Linear)
        for (k in 1..n * 4) key("root", Prop.ROTATE, dur * k / (n * 4f), -90f * k, curve = Curve.Linear)
        key("root", Prop.ROTATE, dur + 0.01f, 0f, curve = Curve.Stepped)
    }
    fun flat(x: Float, y: Float, d: Float) = Clip().apply {
        key("root", Prop.TRANSLATE, 0f, x, y); key("root", Prop.TRANSLATE, d + 0.4f, x, y)
        key("root", Prop.SCALE, 0f, 1f, 1f); key("root", Prop.SCALE, 0.08f, 1.5f, 0.3f, Curve.EASE_OUT); key("root", Prop.SCALE, d, 1.45f, 0.32f)
        key("root", Prop.SCALE, d + 0.25f, 0.85f, 1.2f, Curve.EASE_OUT); key("root", Prop.SCALE, d + 0.4f, 1f, 1f, Curve.OVERSHOOT)
        att("eyeL", 0.05f, "closed"); att("eyeR", 0.05f, "closed"); att("eyeL", d + 0.2f, "wide"); att("eyeR", d + 0.2f, "wide"); att("eyeL", d + 0.8f, "open"); att("eyeR", d + 0.8f, "open")
    }
    fun stretch(x: Float, y: Float, d: Float) = Clip().apply {
        key("root", Prop.TRANSLATE, 0f, x, y); key("root", Prop.TRANSLATE, d, x, y)
        key("body", Prop.SCALE, 0f, 1f, 1f); key("body", Prop.SCALE, d * 0.4f, 0.75f, 1.45f, Curve.EASE_OUT); key("body", Prop.SCALE, d, 1f, 1f, Curve.OVERSHOOT)
    }
    fun tremble(x: Float, y: Float, d: Float) = Clip().apply {
        key("root", Prop.TRANSLATE, 0f, x, y)
        val n = (d * 24).toInt().coerceAtLeast(2)
        for (i in 1..n) key("root", Prop.TRANSLATE, i / 24f, x + (if (i % 2 == 0) 3f else -3f), y, Curve.Linear)
        key("root", Prop.TRANSLATE, n / 24f + 0.02f, x, y)
        att("eyeL", 0f, "wide"); att("eyeR", 0f, "wide"); att("mouth", 0f, "E"); att("eyeL", d, "open"); att("eyeR", d, "open"); att("mouth", d, "rest")
    }
    fun scaleTo(x: Float, y: Float, s: Float, d: Float) = Clip().apply {
        key("root", Prop.TRANSLATE, 0f, x, y); key("root", Prop.TRANSLATE, d, x, y)
        key("root", Prop.SCALE, d, s, s, if (s > 0.5f) Curve.OVERSHOOT else Curve.EASE_IN)
    }
    fun drink(n: Int) = Clip().apply {
        var t = 0f
        repeat(n) {
            for (s in listOf("R", "L")) { key("upperArm$s", Prop.ROTATE, t, 0f) }
            key("upperArmR", Prop.ROTATE, t + 0.4f, -70f); key("foreArmR", Prop.ROTATE, t + 0.4f, -110f); key("head", Prop.ROTATE, t + 0.5f, 8f)
            att("mouth", t + 0.45f, "U"); att("mouth", t + 1.3f, "smile")
            key("upperArmR", Prop.ROTATE, t + 1.4f, -20f); key("foreArmR", Prop.ROTATE, t + 1.4f, -60f); key("head", Prop.ROTATE, t + 1.4f, 0f)
            t += 2.6f
        }
    }
    fun dizzy(d: Float) = Clip().apply {
        var t = 0f; var k = 0
        while (t < d) { key("head", Prop.ROTATE, t, if (k % 2 == 0) 9f else -9f); key("body", Prop.ROTATE, t, if (k % 2 == 0) -4f else 4f); t += 0.35f; k++ }
        key("head", Prop.ROTATE, d + 0.2f, 0f); key("body", Prop.ROTATE, d + 0.2f, 0f)
        for (s in listOf("L", "R")) { att("eye$s", 0f, "half"); att("eye$s", d, "open") }
        att("mouth", 0f, "O"); att("mouth", d, "rest")
    }
    fun talk(d: Float) = Clip().apply {
        val shapes = listOf("A", "E", "M", "O", "rest", "A", "U", "M")
        var t = 0f; var i = 0
        while (t < d) { att("mouth", t, shapes[i % shapes.size]); t += 0.12f; i++ }
        att("mouth", d, "smile")
    }
}
