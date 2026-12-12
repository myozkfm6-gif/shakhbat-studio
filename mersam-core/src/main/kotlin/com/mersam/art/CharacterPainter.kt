package com.mersam.art

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt

/** وجه الشخصية في إطار: تعبير، وشكل فم الكلام إن كانت تتكلم، ورمش، واتجاه النظر. */
data class Face(val expr: Expr = Expr.NEUTRAL, val viseme: Viseme? = null, val blink: Boolean = false, val lookX: Float = 0f, val lookY: Float = 0f)

/** نتيجة رسم شخصية: العناصر، الحدود، ومواضع المفاصل (لفحص الاستمرارية وتركيب العظام). */
class CharacterDrawing(val spec: CharacterSpec, val prims: List<Prim>, val joints: Map<String, P>, val headBox: Box, val parts: Set<String>) {
    val bounds: Box get() = Box.of(prims) ?: Box(0f, 0f, 1f, 1f)
}

/**
 * يرسم الشخصية من هويتها المقفلة ووضعيتها ووجهها. يرتب الأجزاء بالعمق (البعيد أولاً)، ويولد معها خطوط البناء
 * الهندسية (للسكتش) والظلال (للرسم النهائي). كل لون رمز من لوحة الشخصية.
 */
object CharacterPainter {
    private class Layered(val depth: Float, val order: Int, val prims: List<Prim>)

    /** [furniture]: ارسم الكرسي/الفراش مع الشخصية (أوراق الشخصية فقط؛ المشاهد ترسم أثاثها بنفسها حتى لا يتكرر). */
    fun draw(spec: CharacterSpec, pose: Pose, face: Face, furniture: Boolean = false): CharacterDrawing {
        val rig = Rig(spec, pose)
        val lw = spec.lineWeight
        val layers = ArrayList<Layered>()
        var order = 0
        fun add(depth: Float, prims: List<Prim>) { if (prims.isNotEmpty()) layers += Layered(depth, order++, prims) }
        val p = rig.p2
        val parts = HashSet<String>()

        // ------------------------------------------------ الساقان والقدمان
        for (k in listOf("R", "L")) {
            val legDepth = rig.avgDepth("hip$k", "knee$k", "ankle$k") - 2f
            val pts = listOf(p["hip$k"]!!, p["knee$k"]!!, p["ankle$k"]!!)
            val prims = ArrayList<Prim>()
            val shoe = Shapes.shoe(p["heel$k"]!!, p["toe$k"]!!, p["ankle$k"]!!, spec.footH * 1.25f, spec.legR * 2f)
            when (spec.legwear) {
                Legwear.PANTS -> prims += Prim(Shapes.limb(pts, listOf(spec.legR, spec.legR * 0.96f, spec.legR * 0.9f)), "pants", "line", lw, "leg$k")
                Legwear.SHORTS -> {
                    prims += Prim(Shapes.limb(pts, listOf(spec.legR * 0.75f, spec.legR * 0.7f, spec.legR * 0.62f)), "skin", "line", lw, "leg$k")
                    val kneeUp = p["hip$k"]!!.lerp(p["knee$k"]!!, 0.75f)
                    prims += Prim(Shapes.limb(listOf(p["hip$k"]!!, kneeUp), listOf(spec.legR * 1.05f, spec.legR)), "pants", "line", lw, "shorts$k")
                }
                Legwear.SKIRT -> prims += Prim(Shapes.limb(pts, listOf(spec.legR * 0.72f, spec.legR * 0.68f, spec.legR * 0.6f)), "skin", "line", lw, "leg$k")
                Legwear.ROBE -> prims += Prim(Shapes.limb(listOf(p["knee$k"]!!, p["ankle$k"]!!), listOf(spec.legR * 0.7f, spec.legR * 0.62f)), "skin", "line", lw, "leg$k")
            }
            prims += Prim(shoe, "shoes", "line", lw, "shoe$k")
            if (spec.palette.containsKey("sole")) {
                val h = p["heel$k"]!!; val t = p["toe$k"]!!
                val y = max(h.y, t.y) + spec.footH * 0.18f
                prims += Prim(Path.smooth(listOf(P(min(h.x, t.x) - spec.footH * 0.2f, y), P(max(h.x, t.x) + spec.footH * 0.2f, y))), null, "sole", lw * 1.2f, "sole$k", Kind.DETAIL)
            }
            add(legDepth, prims)
            parts += "leg$k"; parts += "shoe$k"
        }

        // ------------------------------------------------ الحوض والجذع
        val chest = p["chest"]!!; val pelvis = p["pelvis"]!!
        val axis = (pelvis - chest).norm()
        val side = axis.perp()
        val wTop = rig.seenHalf(spec.shoulderHalfW + spec.armR * 0.5f, spec.chestDepth / 2f)
        val wBot = rig.seenHalf(spec.hipHalfW + spec.legR * 0.55f, spec.chestDepth * 0.45f)
        val torsoDepth = rig.avgDepth("chest", "pelvis")
        val torso = ArrayList<Prim>()
        // الحوض (يصل الساقين)
        val pelvisShape = Path.ellipse(pelvis.x, pelvis.y + spec.legR * 0.2f, wBot * 1.02f, spec.legR * 1.25f, axis.angle() - 90f)
        torso += Prim(pelvisShape, if (spec.legwear == Legwear.PANTS || spec.legwear == Legwear.SHORTS) "pants" else "shirt", "line", lw, "hips")
        if (spec.legwear == Legwear.SKIRT || spec.legwear == Legwear.ROBE) {
            val len = if (spec.legwear == Legwear.ROBE) spec.legLen * 0.92f else spec.legLen * 0.42f
            val flare = if (spec.legwear == Legwear.ROBE) 1.25f else 1.6f
            val a = pelvis + axis * (-spec.legR * 0.2f)
            val b = pelvis + axis * len
            val skirt = Path.smooth(listOf(a + side * wBot, b + side * (wBot * flare), b - side * (wBot * flare), a - side * wBot), closed = true, tension = 0.35f)
            torso += Prim(skirt, "pants", "line", lw, "skirt")
            parts += "skirt"
        }
        val shoulderY = spec.armR * 0.75f
        val hem = pelvis + axis * (spec.legR * 0.55f)
        val neckL = chest + side * (wTop * 0.32f)
        val neckR = chest - side * (wTop * 0.32f)
        val shL = chest + side * wTop + axis * shoulderY
        val shR = chest - side * wTop + axis * shoulderY
        val midL = chest.lerp(hem, 0.58f) + side * (wTop * 0.97f)
        val midR = chest.lerp(hem, 0.58f) - side * (wTop * 0.97f)
        val hemL = hem + side * (wBot * 1.06f)
        val hemR = hem - side * (wBot * 1.06f)
        val shirt = Path.smooth(listOf(neckL, shL, midL, hemL, hemR, midR, shR, neckR), closed = true, tension = 0.45f)
        torso += Prim(shirt, "shirt", "line", lw, "shirt")
        parts += "shirt"
        if (rig.faceC > -0.3f) {
            // فتحة الرقبة
            val c = rig.faceC.coerceAtLeast(0.2f)
            val collar = Path.smooth(listOf(neckL, chest + axis * (spec.armR * 1.6f * c), neckR))
            torso += Prim(collar, null, "line", lw * 0.8f, "collar", Kind.DETAIL)
        }
        if (spec.sleeves == Sleeves.JACKET && rig.faceC > 0.1f) {
            val inW = wTop * 0.3f * rig.faceC
            val shift = side * (-rig.faceU * wTop * 0.25f)
            val inner = Path.polygon(listOf(chest + shift + side * inW, hem + shift + side * (inW * 0.9f), hem + shift - side * (inW * 0.9f), chest + shift - side * inW))
            torso += Prim(inner, "shirt2", "line", lw * 0.8f, "innerShirt")
            torso += Prim(Path.smooth(listOf(chest + shift + side * inW, hem + shift + side * (inW * 0.9f))), null, "line", lw * 0.6f, "jacketEdge", Kind.DETAIL)
        }
        if (Accessory.TIE in spec.accessories && rig.faceC > 0.2f) {
            val t0 = chest + axis * (spec.armR * 1.2f)
            val tie = Path.polygon(listOf(t0 + side * 8f, t0 - side * 8f, t0 + axis * 90f - side * 14f, t0 + axis * 110f, t0 + axis * 90f + side * 14f))
            torso += Prim(tie, "acc1", "line", lw * 0.8f, "tie")
        }
        // ظل الجذع (الرسم النهائي): الضوء من أعلى اليسار
        torso += Prim(Path.smooth(listOf(shR + side * (wTop * 0.15f), midR + side * (wTop * 0.22f), hemR + side * (wBot * 0.25f), hemR, midR, shR), closed = true), "shadow", null, 0f, "shirtShade", Kind.SHADE, 0.45f)
        add(torsoDepth, torso)

        // حقيبة الظهر: خلف الجذع من الأمام، وفوقه من الخلف
        if (Accessory.BACKPACK in spec.accessories) {
            val bc = chest.lerp(pelvis, 0.45f) + side * (rig.sinY * wTop * 0.6f)
            val bag = Path.roundRect(bc.x, bc.y, wTop * 1.5f, spec.torsoLen * 0.62f, 22f, axis.angle() - 90f)
            add(torsoDepth - spec.chestDepth * rig.cosY, listOf(Prim(bag, "acc1", "line", lw, "backpack")))
            if (rig.cosY > 0.3f) {
                add(torsoDepth + 1f, listOf(
                    Prim(Path.smooth(listOf(shL - side * 12f, shL.lerp(midL, 0.7f) - side * 18f)), null, "acc1", lw * 1.6f, "strapL", Kind.DETAIL),
                    Prim(Path.smooth(listOf(shR + side * 12f, shR.lerp(midR, 0.7f) + side * 18f)), null, "acc1", lw * 1.6f, "strapR", Kind.DETAIL)
                ))
            }
            parts += "backpack"
        }

        // ------------------------------------------------ الذراعان
        val sleeveLong = spec.sleeves != Sleeves.SHORT
        for (k in listOf("R", "L")) {
            val sh = p["shoulder$k"]!!; val el = p["elbow$k"]!!; val wr = p["wrist$k"]!!
            var dep = rig.avgDepth("shoulder$k", "elbow$k", "wrist$k")
            if (pose.crossed) dep = torsoDepth + 10f + (if (k == "R") 6f else 3f)
            val prims = ArrayList<Prim>()
            val armColor = if (sleeveLong) "shirt" else "skin"
            prims += Prim(Shapes.limb(listOf(sh, el, wr), listOf(spec.armR * (if (sleeveLong) 1.15f else 1f), spec.armR * 0.95f, spec.armR * 0.85f)), armColor, "line", lw, "arm$k")
            if (!sleeveLong) {
                val sEnd = sh.lerp(el, 0.5f)
                prims += Prim(Shapes.limb(listOf(sh, sEnd), listOf(spec.armR * 1.45f, spec.armR * 1.35f)), "shirt", "line", lw, "sleeve$k")
            }
            val hs = if (k == "R") pose.handR else pose.handL
            val (hf, hd) = Shapes.hand(wr, wr - el, spec.handLen, hs, mirror = (k == "L") xor (rig.cosY < 0f))
            if (!(pose.crossed && k == "L")) {
                hf.forEach { prims += Prim(it, "skin", "line", lw * 0.85f, "hand$k") }
                hd.forEach { prims += Prim(it, null, "line", lw * 0.6f, "hand$k", Kind.DETAIL) }
            }
            if (k == "R" && pose.prop != null) prims += propPrims(pose.prop, wr + (wr - el).norm() * (spec.handLen * 0.6f), lw)
            add(dep, prims)
            parts += "arm$k"; parts += "hand$k"
        }

        // ------------------------------------------------ الرقبة والرأس
        val headC = p["head"]!!
        val neckBase = p["neck"]!!
        val headDepth = max(rig.d("head"), torsoDepth) + 4f
        val neckRad = spec.headW * 0.11f
        add(torsoDepth + 0.5f, listOf(Prim(Path.capsule(chest + axis * (spec.armR * 0.3f), neckBase + axis * (-spec.headH * 0.1f), neckRad, neckRad), "skin", "line", lw, "neck"),
            Prim(Path.ellipse(neckBase.x, neckBase.y - 2f, neckRad * 1.1f, neckRad * 0.5f), "shadow", null, 0f, "neckShade", Kind.SHADE, 0.5f)))
        val head = headPrims(spec, rig, face, headC, lw)
        add(headDepth, head.first)
        parts += head.second

        // ------------------------------------------------ وشاح مكاري (فوق الرقبة وتحت الذقن)
        if (Accessory.SCARF in spec.accessories) {
            val sc = neckBase.lerp(chest, 0.55f)
            val w = rig.seenHalf(spec.headW * 0.42f, spec.headD * 0.38f)
            val ring = Path.roundRect(sc.x, sc.y, w * 2f, spec.headH * 0.17f, 20f, axis.angle() - 90f)
            val tailX = if (rig.cosY >= 0f) -rig.sinY * w * 0.5f + w * 0.35f else w * 0.2f
            val tail = Path.roundRect(sc.x + tailX, sc.y + spec.headH * 0.2f, spec.headW * 0.13f, spec.headH * 0.32f, 10f, 6f)
            add(headDepth - 1f, if (rig.cosY < -0.2f) listOf(Prim(ring, "acc2", "line", lw, "scarf")) else listOf(Prim(tail, "acc2", "line", lw, "scarfTail"), Prim(ring, "acc2", "line", lw, "scarf")))
            parts += "scarf"
        }

        if (furniture && pose.support != null) {
            val pv = p["pelvis"]!!
            if (pose.roll == 0f) {
                val seatY = pv.y + spec.legR * 0.9f
                val sw = spec.hipHalfW * 2.4f
                val stool = ArrayList<Prim>()
                for (dx in listOf(-0.8f, 0.8f)) stool += Prim(Path.capsule(P(pv.x + dx * sw / 2, seatY), P(pv.x + dx * sw / 2 * 1.1f, 0f), 9f, 9f), "prop_wood", "line", lw * 0.8f, "chair")
                stool += Prim(Path.roundRect(pv.x, seatY, sw * 1.1f, 26f, 10f), "prop_wood", "line", lw * 0.8f, "chair")
                add(-1000f, stool)
            } else {
                val bedTop = -pose.support + spec.chestDepth * 0.55f
                add(-1000f, listOf(Prim(Path.roundRect(pv.x, bedTop + 45f, spec.height * 1.15f, 90f, 24f), "prop_bed", "line", lw, "bed")))
            }
        }
        // الترتيب: البعيد أولاً
        val sorted = layers.sortedWith(compareBy({ it.depth }, { it.order }))
        val all = ArrayList<Prim>()
        // ظل الأرض تحت القدمين
        val feetY = max(p["ankleR"]!!.y, p["ankleL"]!!.y) + spec.footH
        if (pose.roll == 0f) {
            val fx = (p["ankleR"]!!.x + p["ankleL"]!!.x) / 2f
            val sw = 1f / (1f + pose.air / 300f)
            all += Prim(Path.ellipse(fx, -pose.air.coerceAtLeast(0f) * 0f + if (pose.support != null) 0f else 0f, spec.shoulderHalfW * 1.6f * sw, spec.footH * 0.55f * sw), "shadow", null, 0f, "groundShadow", Kind.SHADE, 0.6f)
        }
        all += construction(spec, rig, lw)
        sorted.forEach { all += it.prims }
        if (feetY.isNaN()) error("قدم غير صالحة")
        return CharacterDrawing(spec, all, HashMap(p), Box(headC.x - spec.headW / 2, headC.y - spec.headH / 2, headC.x + spec.headW / 2, headC.y + spec.headH / 2), parts)
    }

    /** أغراض في اليد. */
    private fun propPrims(prop: String, at: P, lw: Float): List<Prim> = when (prop) {
        "food" -> listOf(Prim(Path.ellipse(at.x, at.y, 26f, 20f), "prop_food", "line", lw * 0.8f, "prop"))
        "book" -> listOf(Prim(Path.roundRect(at.x, at.y, 90f, 64f, 6f, -10f), "prop_book", "line", lw * 0.8f, "prop"))
        "mic" -> listOf(Prim(Path.capsule(at, at + P(0f, -70f), 10f, 16f), "prop_mic", "line", lw * 0.8f, "prop"))
        "pencil" -> listOf(Prim(Path.capsule(at, at + P(60f, -60f), 7f, 7f), "acc3", "line", lw * 0.7f, "prop"))
        else -> emptyList()
    }

    // ================================================================ الرأس والوجه

    private fun headPrims(spec: CharacterSpec, rig: Rig, face: Face, c: P, lw: Float): Pair<List<Prim>, Set<String>> {
        val pose = rig.pose
        val tilt = spec.headTiltDeg + pose.headRoll + pose.roll
        val hw = rig.seenHalf(spec.headW / 2f, spec.headD / 2f)
        val hh = spec.headH / 2f
        val u = rig.faceU; val fc = rig.faceC
        val toWorld = Xf.t(c.x, c.y) * Xf.r(tilt)
        val out = ArrayList<Prim>()
        val parts = HashSet<String>()
        fun add(cmds: List<Cmd>, fill: String?, stroke: String?, w: Float, part: String, kind: Kind = Kind.SHAPE, alpha: Float = 1f) {
            out += Prim(cmds, fill, stroke, w, part, kind, alpha).map(toWorld)
            parts += part
        }
        val rng = Rng(spec.seed)

        // ما خلف الرأس: ذيل الحصان، الحجاب، الشعر الطويل
        when (spec.hair) {
            HairStyle.PONYTAIL -> {
                val bx = -u * hw * 0.9f
                add(Path.ellipse(bx, -hh * 0.05f, hw * 0.45f, hh * 0.62f, -u * 20f), "hair", "line", lw, "ponytail")
            }
            HairStyle.HIJAB -> {
                add(Path.smooth(listOf(P(-hw * 1.18f, -hh * 0.1f), P(-hw * 1.05f, -hh * 0.95f), P(0f, -hh * 1.18f), P(hw * 1.05f, -hh * 0.95f), P(hw * 1.18f, -hh * 0.1f),
                    P(hw * 1.4f, hh * 1.25f), P(-hw * 1.4f, hh * 1.25f)), closed = true, tension = 0.7f), "hair", "line", lw, "hijab")
            }
            HairStyle.LONG -> add(Path.roundRect(-u * hw * 0.2f, hh * 0.25f, hw * 2.3f, hh * 2.1f, hw * 0.6f), "hair", "line", lw, "hairBack")
            else -> {}
        }
        // الأذنان (خلف شكل الرأس)
        val earL = -(-spec.headW / 2f) * rig.cosY  // أذن يسار الشخصية: x = -headW/2
        val earR = -(spec.headW / 2f) * rig.cosY
        val earDepthR = (spec.headW / 2f) * rig.sinY
        if (spec.ears && spec.hair != HairStyle.HIJAB) {
            for ((ex, dz) in listOf(earR to earDepthR, earL to -earDepthR)) {
                if (dz < -spec.headW * 0.35f) continue
                add(Path.ellipse(ex * 0.98f, hh * 0.05f, spec.headW * 0.08f, spec.headH * 0.11f), "skin", "line", lw * 0.9f, "ear")
            }
        }

        // شكل الرأس
        val headShape: List<Cmd> = when (spec.head) {
            // «مربع مستدير» ناعم (squircle): زوايا مستديرة واسعة، وخدّان ممتلئان أسفل الرأس، بدون حواف حادة
            HeadShape.ROUNDED_SQUARE -> Path.smooth((0 until 28).map { i ->
                val a = i / 28f * 2f * PI.toFloat()
                val c = kotlin.math.cos(a); val s = kotlin.math.sin(a)
                val ex = 2f / 3.1f
                val y = hh * sign(s) * abs(s).pow(ex)
                val cheek = 1f + 0.05f * (y / hh).coerceAtLeast(0f)
                P(hw * sign(c) * abs(c).pow(ex) * cheek, y)
            }, closed = true, tension = 1f)
            HeadShape.EGG -> Path.smooth(listOf(
                P(0f, -hh), P(hw * 0.86f, -hh * 0.72f), P(hw, -hh * 0.05f), P(hw * 0.8f, hh * 0.62f), P(0f, hh),
                P(-hw * 0.8f, hh * 0.62f), P(-hw, -hh * 0.05f), P(-hw * 0.86f, -hh * 0.72f)
            ), closed = true, tension = 0.95f)
            HeadShape.ROUND -> Path.ellipse(0f, 0f, hw, hh)
            HeadShape.OVAL_WIDE -> Path.smooth(listOf(P(0f, -hh), P(hw * 0.92f, -hh * 0.6f), P(hw, hh * 0.15f), P(hw * 0.72f, hh * 0.8f), P(0f, hh),
                P(-hw * 0.72f, hh * 0.8f), P(-hw, hh * 0.15f), P(-hw * 0.92f, -hh * 0.6f)), closed = true, tension = 0.95f)
        }
        val faceOnly = spec.hair == HairStyle.HIJAB
        if (faceOnly) add(Path.ellipse(u * hw * 0.25f, hh * 0.08f, hw * 0.78f * (0.6f + 0.4f * abs(fc)), hh * 0.8f), "skin", "line", lw, "head")
        else add(headShape, "skin", "line", lw, "head")
        // ظل تحت الشعر/على جانب الرأس

        // ------------------------------- الوجه
        if (rig.faceVisible) faceFeatures(spec, face, hw, hh, u, fc, lw, rng) { cmds, fill, stroke, w, part, kind, alpha -> add(cmds, fill, stroke, w, part, kind, alpha) }

        // ------------------------------- الشعر (فوق الرأس)
        val hairRng = Rng(spec.seed * 31 + 7)
        when (spec.hair) {
            HairStyle.CURLY_SCRIBBLE -> {
                val back = fc < -0.3f
                val shift = -u * hw * 0.12f
                val curls = ArrayList<Pair<P, Float>>()
                // صف فوق الرأس يتجاوز الحافة، ثم صف داخلي، ثم جانبان نازلان حتى منتصف الرأس
                for (i in 0 until 15) { val t = i / 14f; curls += P(shift + (-hw * 1.08f + 2.16f * hw * t), -hh * (1.02f + 0.1f * kotlin.math.sin(t * 3.14f)) ) to hairRng.range(hw * 0.1f, hw * 0.16f) }
                for (i in 0 until 12) { val t = i / 11f; curls += P(shift + (-hw * 0.9f + 1.8f * hw * t), -hh * 0.78f + hairRng.range(-8f, 8f)) to hairRng.range(hw * 0.08f, hw * 0.13f) }
                for (i in 0 until 5) { curls += P(shift + hairRng.range(-hw * 0.6f, hw * 0.6f), -hh * 1.2f + hairRng.range(0f, hh * 0.12f)) to hairRng.range(hw * 0.08f, hw * 0.12f) }
                val prof = abs(u) > 0.7f
                for (s in listOf(-1f, 1f)) for (i in 0 until 6) {
                    val t = i / 5f
                    val r = hairRng.range(hw * 0.09f, hw * 0.14f)
                    val jx = hairRng.next()
                    if (prof) {
                        // من الجانب: الشعر يغطي مؤخرة الرأس (عكس جهة الوجه)
                        val back = -sign(u)
                        val x = back * hw * (if (s < 0) 1.02f + 0.06f * jx else 0.55f + 0.25f * jx)
                        curls += P(x, -hh * 0.7f + t * hh * 0.8f) to r
                    } else curls += P(s * hw * (1.04f + 0.06f * jx) + shift * 0.5f, -hh * 0.7f + t * hh * 0.75f) to r
                }
                if (back) for (r in 0 until 5) for (i in 0 until 8) curls += P(-hw * 0.85f + i * hw * 0.24f + hairRng.range(-6f, 6f), -hh * 0.6f + r * hh * 0.32f) to hairRng.range(hw * 0.1f, hw * 0.14f)
                // كتلة الشعر: شكل داكن ممتلئ بحافة متموجة (حلقات)، حتى يكون للشعر حجم مو مجرد خربشة
                run {
                    val pts = ArrayList<P>()
                    fun wav(i: Int) = if (i % 2 == 0) 1.1f else 1.03f
                    if (back) {
                        // من الخلف: الشعر يغطي الرأس كله تقريباً، وحافته السفلى متموجة عند القفا
                        val n = 30
                        for (i in 0 until n) { val a = i / n.toFloat() * 2f * PI.toFloat()
                            val y = (kotlin.math.sin(a) * hh * 1.08f * wav(i)).coerceAtMost(hh * 0.55f + (if (i % 2 == 0) hh * 0.08f else 0f))
                            pts += P(kotlin.math.cos(a) * hw * 1.08f * wav(i) + shift, y) }
                    } else if (abs(u) > 0.7f) {
                        // من الجانب: الشعر فوق الرأس ونازل على مؤخرته، والجبهة والوجه مكشوفان
                        val f = sign(u); val b = -f
                        for (i in 0..16) { val tt = i / 16f; val a = PI.toFloat() * (1.5f + f * (0.3f - 0.8f * tt))
                            pts += P(kotlin.math.cos(a) * hw * 1.08f * wav(i), kotlin.math.sin(a) * hh * 1.08f * wav(i)) }
                        pts += P(b * hw * 1.02f, hh * 0.3f); pts += P(b * hw * 0.62f, hh * 0.22f)
                        pts += P(b * hw * 0.15f, -hh * 0.35f); pts += P(f * hw * 0.35f, -hh * 0.45f); pts += P(f * hw * 0.62f, -hh * 0.5f)
                    } else {
                        val steps = 22
                        for (i in 0..steps) { val tt = i / steps.toFloat(); val a = PI.toFloat() * (1f + tt)
                            pts += P(kotlin.math.cos(a) * hw * 1.08f * wav(i) + shift, (kotlin.math.sin(a) * hh * 1.08f * wav(i)).coerceAtMost(-hh * 0.18f)) }
                        val n2 = 9
                        for (i in 0..n2) { val tt = i / n2.toFloat()
                            pts += P(hw * (0.92f - 1.84f * tt) + shift, -hh * 0.5f + (if (i % 2 == 0) hh * 0.1f else -hh * 0.02f)) }
                    }
                    add(Path.smooth(pts, closed = true, tension = 0.85f), "hair", "line", lw * 0.8f, "hairMass")
                }
                curls.forEachIndexed { i, (cc, rr) -> if (!back && abs(u) <= 0.7f && (cc.y < -hh * 0.45f || abs(cc.x) > hw * 0.95f)) add(Shapes.curl(cc, rr, hairRng, open = i % 5 == 3), "hair", "line", lw * 0.55f, "hair", Kind.DETAIL) }
                // لمعة حلقات داخل الكتلة
                for (i in 0 until 7) { val cx = shift + hairRng.range(-hw * 0.7f, hw * 0.7f); val cy = hairRng.range(-hh * 0.98f, -hh * 0.62f)
                    add(Shapes.curl(P(cx, cy), hairRng.range(hw * 0.05f, hw * 0.08f), hairRng, open = true), null, "highlight", lw * 0.45f, "hairCurlShine", Kind.HIGHLIGHT, 0.35f) }
                // الخصلة الشاردة
                add(Path.smooth(listOf(P(shift - hw * 0.05f, -hh * 1.06f), P(shift + hw * 0.3f, -hh * 1.26f), P(shift + hw * 0.62f, -hh * 1.22f))), null, "hair", lw * 0.6f, "hair", Kind.DETAIL)
                add(Path.smooth(listOf(P(-hw * 0.2f, -hh * 1.1f), P(hw * 0.3f, -hh * 1.2f))), null, "highlight", lw * 0.6f, "hairShine", Kind.HIGHLIGHT, 0.6f)
            }
            HairStyle.BEANIE_FRINGE -> {
                val bandY = -hh * 0.52f
                val shift = -u * hw * 0.08f
                // غرة مدببة تحت الحافة
                if (fc > -0.3f) {
                    val tufts = ArrayList<P>()
                    tufts += P(-hw * 0.95f, bandY)
                    for (i in 0..5) { val x = -hw * 0.9f + i * hw * 0.36f + shift; tufts += P(x, bandY + hh * (if (i % 2 == 0) 0.3f else 0.2f)) ; tufts += P(x + hw * 0.18f, bandY + hh * 0.08f) }
                    tufts += P(hw * 0.95f, bandY)
                    add(Path.polygon(tufts), "hair", "line", lw * 0.8f, "fringe")
                } else add(Path.smooth(listOf(P(-hw * 0.98f, bandY), P(hw * 0.98f, bandY), P(hw * 0.9f, hh * 0.35f), P(0f, hh * 0.55f), P(-hw * 0.9f, hh * 0.35f)), closed = true, tension = 0.5f), "hair", "line", lw * 0.8f, "hairNape")
                // القبة
                val dome = Path.smooth(listOf(P(-hw * 1.04f, bandY), P(-hw * 0.95f, -hh * 0.95f), P(shift, -hh * 1.22f), P(hw * 0.95f, -hh * 0.95f), P(hw * 1.04f, bandY)), closed = true, tension = 0.8f)
                add(dome, "acc1", "line", lw, "beanie")
                add(Path.roundRect(0f, bandY, hw * 2.14f, hh * 0.22f, 14f), "acc1", "line", lw, "beanieBand")
                for (i in 0 until 9) { val x = -hw * 0.95f + i * hw * 0.237f; add(Path.smooth(listOf(P(x, bandY - hh * 0.08f), P(x, bandY + hh * 0.08f))), null, "line", lw * 0.5f, "beanieRib", Kind.DETAIL) }
                add(Path.smooth(listOf(P(-hw * 0.5f, -hh * 0.9f), P(-hw * 0.1f, -hh * 1.05f))), null, "highlight", lw * 0.8f, "beanieShine", Kind.HIGHLIGHT, 0.5f)
            }
            HairStyle.SHORT_SPIKY -> {
                val pts = ArrayList<P>()
                pts += P(-hw * 1.02f, -hh * 0.2f)
                for (i in 0..8) { val t = i / 8f; val x = -hw + 2 * hw * t; val top = -hh * (0.92f + 0.12f * kotlin.math.sin(t * 3.14f)); pts += P(x, top - (if (i % 2 == 0) hh * 0.18f else 0f)) }
                pts += P(hw * 1.02f, -hh * 0.2f); pts += P(hw * 0.7f, -hh * 0.5f); pts += P(-hw * 0.7f, -hh * 0.5f)
                add(Path.polygon(pts), "hair", "line", lw * 0.85f, "hair")
            }
            HairStyle.SHORT_NEAT, HairStyle.PONYTAIL, HairStyle.LONG -> {
                val cap = Path.smooth(listOf(P(-hw * 1.03f, -hh * 0.1f), P(-hw * 0.95f, -hh * 0.85f), P(0f, -hh * 1.08f), P(hw * 0.95f, -hh * 0.85f), P(hw * 1.03f, -hh * 0.1f),
                    P(hw * 0.8f, -hh * 0.45f), P(-u * hw * 0.3f, -hh * 0.62f), P(-hw * 0.8f, -hh * 0.45f)), closed = true, tension = 0.75f)
                add(cap, "hair", "line", lw * 0.85f, "hair")
                if (spec.hair == HairStyle.PONYTAIL) add(Path.ellipse(-u * hw * 0.75f, -hh * 0.4f, 14f, 14f), "acc1", "line", lw * 0.7f, "hairTie")
                add(Path.smooth(listOf(P(-hw * 0.4f, -hh * 0.88f), P(hw * 0.1f, -hh * 0.98f))), null, "highlight", lw * 0.7f, "hairShine", Kind.HIGHLIGHT, 0.5f)
            }
            HairStyle.HIJAB, HairStyle.BALD -> {}
        }

        // قلم الرصاص خلف أذن مكاري اليمنى
        if (Accessory.PENCIL_EAR in spec.accessories && earDepthR > -spec.headW * 0.3f) {
            val ex = earR
            val a = P(ex - 10f, -hh * 0.35f); val b = P(ex + 30f, hh * 0.25f)
            add(Path.capsule(a, b, 7f, 7f), "acc3", "line", lw * 0.6f, "pencil")
            add(Path.polygon(listOf(b + P(-7f, 0f), b + P(7f, 0f), b + P(10f, 18f))), "skin", "line", lw * 0.5f, "pencilTip")
        }
        return out to parts
    }

    private fun faceFeatures(
        spec: CharacterSpec, face: Face, hw: Float, hh: Float, u: Float, fc: Float, lw: Float, rng: Rng,
        add: (List<Cmd>, String?, String?, Float, String, Kind, Float) -> Unit
    ) {
        val c = fc.coerceIn(0f, 1f)
        val profile = abs(u) > 0.82f
        val sgn = if (u == 0f) 1f else sign(u)
        val fx = u * hw * 0.58f
        val adomi = spec.eyes == EyeStyle.HAPPY_ARCS
        val eyeY = if (adomi) -hh * 0.1f else if (Accessory.ROUND_GLASSES in spec.accessories) hh * 0.0f else -hh * 0.06f
        val sep = spec.headW * (if (adomi) 0.2f else 0.19f)
        val eyes = ArrayList<Pair<P, Float>>()   // المركز ومعامل الانضغاط
        if (profile) eyes += P(sgn * hw * 0.5f, eyeY) to 0.75f
        else {
            val near = 1f; val far = 1f - 0.45f * abs(u)
            eyes += P(fx - sep * c, eyeY) to (if (u > 0) far else near)
            eyes += P(fx + sep * c, eyeY) to (if (u > 0) near else far)
        }
        val expr = if (face.blink) Expr.SLEEP else face.expr
        val ew = spec.headW * (if (spec.eyes == EyeStyle.BIG_OVAL) 0.078f else 0.07f)
        val eh = spec.headH * (if (spec.eyes == EyeStyle.BIG_OVAL) 0.1f else 0.06f)
        val sw = lw * 0.75f
        for ((i, e) in eyes.withIndex()) {
            val (ec, k) = e
            val w = ew * k
            fun arcUp() = add(Path.smooth(Path.arc(ec, w, eh * 0.75f, 200f, 340f)), null, "line", sw, "eye", Kind.DETAIL, 1f)
            fun arcDown() = add(Path.smooth(Path.arc(ec + P(0f, -eh * 0.4f), w, eh * 0.6f, 20f, 160f)), null, "line", sw, "eye", Kind.DETAIL, 1f)
            fun closedLine() = add(Path.smooth(listOf(ec + P(-w, 0f), ec + P(w, eh * 0.1f))), null, "line", sw, "eye", Kind.DETAIL, 1f)
            fun openEye(scale: Float, pupil: Float) {
                if (spec.eyes == EyeStyle.DOTS) { add(Path.ellipse(ec.x + face.lookX * w * 0.2f, ec.y, w * 0.5f * scale, eh * 0.8f * scale), "iris", null, 0f, "eye", Kind.SHAPE, 1f); return }
                if (spec.eyes == EyeStyle.HAPPY_ARCS) {
                    add(Path.ellipse(ec.x, ec.y, w * 0.6f * scale, w * 0.66f * scale), "eye", "line", sw, "eye", Kind.SHAPE, 1f)
                    add(Path.ellipse(ec.x + face.lookX * w * 0.2f, ec.y, w * 0.24f * pupil, w * 0.26f * pupil), "iris", null, 0f, "pupil", Kind.SHAPE, 1f)
                    return
                }
                add(Path.ellipse(ec.x, ec.y, w * scale, eh * scale), "eye", "line", sw, "eye", Kind.SHAPE, 1f)
                val px = ec.x + (face.lookX * 0.35f + u * 0.25f) * w
                val py = ec.y + face.lookY * eh * 0.3f
                add(Path.ellipse(px, py, w * 0.42f * pupil, eh * 0.45f * pupil), "iris", null, 0f, "pupil", Kind.SHAPE, 1f)
                add(Path.ellipse(px - w * 0.15f, py - eh * 0.2f, w * 0.12f, w * 0.12f), "white", null, 0f, "glint", Kind.SHAPE, 1f)
            }
            when (expr) {
                Expr.HAPPY, Expr.LAUGH -> if (adomi || expr == Expr.LAUGH) arcUp() else openEye(1f, 1f)
                Expr.NEUTRAL -> if (adomi) arcUp() else openEye(1f, 1f)
                Expr.SAD, Expr.CRY -> if (adomi) arcDown() else { openEye(0.9f, 0.9f); add(Path.polygon(listOf(ec + P(-w * 1.1f, -eh * 1.1f), ec + P(w * 1.1f, -eh * 1.1f), ec + P(w * 1.1f, -eh * 0.2f), ec + P(-w * 1.1f, -eh * 0.6f))), "skin", "line", sw, "lid", Kind.SHAPE, 1f) }
                Expr.SURPRISED, Expr.SCARED -> openEye(1.25f, 0.6f)
                Expr.ANGRY -> { openEye(0.95f, 0.85f); if (!adomi) add(Path.polygon(listOf(ec + P(-w * 1.1f, -eh * 1.1f), ec + P(w * 1.1f, -eh * 1.1f), ec + P(if (i == 0) w * 1.1f else -w * 1.1f, -eh * 0.1f))), "skin", "line", sw, "lid", Kind.SHAPE, 1f) }
                Expr.SLEEPY -> if (adomi) closedLine() else { openEye(1f, 0.9f); add(Path.polygon(listOf(ec + P(-w * 1.1f, -eh * 1.1f), ec + P(w * 1.1f, -eh * 1.1f), ec + P(w * 1.1f, 0f), ec + P(-w * 1.1f, 0f))), "skin", "line", sw, "lid", Kind.SHAPE, 1f) }
                Expr.SLEEP -> closedLine()
                Expr.THINK -> if (i == 0 && adomi) arcUp() else openEye(1f, 0.9f)
                Expr.CONFUSED -> if (i == 1) openEye(1.1f, 0.8f) else if (adomi) arcUp() else openEye(0.85f, 0.9f)
                Expr.WORRIED -> openEye(1f, 0.8f)
            }
            // الحاجب
            val by = ec.y - eh * (if (adomi) 2.1f else if (Accessory.ROUND_GLASSES in spec.accessories) 1.75f else 1.6f)
            val inner = if (i == 0) w else -w   // جهة الأنف
            val (lift, innerLift) = when (expr) {
                Expr.SURPRISED, Expr.SCARED -> -eh * 0.9f to 0f
                Expr.ANGRY -> 0f to eh * 0.9f
                Expr.SAD, Expr.CRY, Expr.WORRIED -> 0f to -eh * 0.8f
                Expr.CONFUSED -> (if (i == 1) -eh * 0.7f else eh * 0.2f) to 0f
                Expr.THINK -> (if (i == 1) -eh * 0.5f else 0f) to 0f
                else -> 0f to 0f
            }
            val b0 = P(ec.x - inner * 1.05f, by + lift)
            val b1 = P(ec.x, by + lift - eh * 0.35f)
            val b2 = P(ec.x + inner * 1.05f, by + lift + innerLift)
            add(Path.smooth(listOf(b0, b1, b2)), null, "line", sw * (if (adomi) 0.95f else 1.1f), "brow", Kind.DETAIL, 1f)
            if (expr == Expr.CRY) add(Path.smooth(listOf(ec + P(0f, eh), ec + P(-w * 0.2f, eh * 3.2f))), null, "tear", lw * 1.6f, "tear", Kind.DETAIL, 1f)
        }
        // النظارة الدائرية
        if (Accessory.ROUND_GLASSES in spec.accessories) {
            val r = ew * 1.45f
            for ((ec, k) in eyes) add(Path.ellipse(ec.x, ec.y, r * k, r), null, "line", lw * 0.8f, "glasses", Kind.DETAIL, 1f)
            if (eyes.size == 2) add(Path.smooth(listOf(eyes[0].first + P(ew * 1.5f * eyes[0].second, 0f), (eyes[0].first.lerp(eyes[1].first, 0.5f)) + P(0f, -6f), eyes[1].first - P(ew * 1.5f * eyes[1].second, 0f))), null, "line", lw * 0.7f, "glasses", Kind.DETAIL, 1f)
            else add(Path.smooth(listOf(eyes[0].first - P(sgn * r, 0f), P(-sgn * hw * 0.55f, eyeY - 6f))), null, "line", lw * 0.7f, "glasses", Kind.DETAIL, 1f)
        }

        // الأنف
        val nose = P(fx + u * hw * 0.16f, hh * (if (adomi) 0.12f else 0.1f))
        when (spec.nose) {
            NoseStyle.ROUND_CURL -> {
                val r = spec.headW * 0.065f
                val np = if (profile) P(sgn * hw * 0.98f, nose.y) else nose
                add(Path.ellipse(np.x, np.y, r * (1f + 0.15f * abs(u)), r * 0.85f), "skin", "line", lw * 0.8f, "nose", Kind.SHAPE, 1f)
                add(Path.smooth(listOf(np + P(-r * 0.3f * sgn, r * 0.1f), np + P(r * 0.15f * sgn, -r * 0.25f), np + P(r * 0.55f * sgn, r * 0.15f))), null, "line", lw * 0.55f, "nose", Kind.DETAIL, 1f)
            }
            NoseStyle.SMALL_L -> {
                val np = if (profile) P(sgn * hw * 0.97f, nose.y) else nose
                add(Path.smooth(listOf(np + P(0f, -hh * 0.12f), np + P(sgn * hw * 0.12f, hh * 0.02f), np + P(-sgn * hw * 0.02f, hh * 0.04f))), null, "line", lw * 0.75f, "nose", Kind.DETAIL, 1f)
            }
            NoseStyle.BUTTON -> {
                val np = if (profile) P(sgn * hw * 0.98f, nose.y) else nose
                add(Path.ellipse(np.x, np.y, spec.headW * 0.045f, spec.headH * 0.035f), "skin", "line", lw * 0.7f, "nose", Kind.SHAPE, 1f)
            }
            NoseStyle.TRIANGLE -> add(Path.polygon(listOf(nose + P(0f, -hh * 0.1f), nose + P(sgn * hw * 0.1f, hh * 0.04f), nose + P(-sgn * hw * 0.04f, hh * 0.04f)), false), null, "line", lw * 0.7f, "nose", Kind.DETAIL, 1f)
        }
        // الشارب
        if (Accessory.MUSTACHE in spec.accessories) {
            val m = P(nose.x, nose.y + hh * 0.13f)
            add(Path.smooth(listOf(m + P(-hw * 0.32f * c, hh * 0.05f), m + P(-hw * 0.15f, -hh * 0.05f), m, m + P(hw * 0.15f, -hh * 0.05f), m + P(hw * 0.32f * c, hh * 0.05f), m + P(0f, hh * 0.05f)), closed = true, tension = 0.6f), "hair", "line", lw * 0.7f, "mustache", Kind.SHAPE, 1f)
        }

        // الفم
        val mc = P(fx + u * hw * (if (adomi) 0.12f else 0.08f) - (if (adomi && !profile) hw * 0.06f * sgn else 0f), hh * (if (adomi) 0.42f else 0.4f))
        val mw = spec.headW * (if (adomi) 0.27f else 0.16f) * (if (profile) 0.45f else (0.55f + 0.45f * c))
        val mp = if (profile) P(sgn * hw * 0.72f, mc.y) else mc
        mouth(spec, face, expr, mp, mw, hh, lw, sgn, add)
        if (adomi && !profile && (expr == Expr.HAPPY || expr == Expr.LAUGH)) {
            for (s in listOf(-1f, 1f)) add(Path.smooth(Path.arc(mp + P(s * mw * 1.08f, -hh * 0.02f), 7f, 9f, if (s < 0) 120f else -60f, if (s < 0) 240f else 60f, 5)), null, "line", lw * 0.55f, "dimple", Kind.DETAIL, 1f)
        }
        if (spec.palette.containsKey("blush") && (expr == Expr.HAPPY || expr == Expr.LAUGH) && !adomi) {
            for ((ec, _) in eyes) add(Path.ellipse(ec.x, ec.y + eh * 1.9f, ew * 0.9f, eh * 0.45f), "blush", null, 0f, "blush", Kind.SHAPE, 1f)
        }
        rng.next()
    }

    private fun mouth(spec: CharacterSpec, face: Face, expr: Expr, m: P, w: Float, hh: Float, lw: Float, sgn: Float, add: (List<Cmd>, String?, String?, Float, String, Kind, Float) -> Unit) {
        val sw = lw * 0.8f
        fun open(top: List<P>, bottom: List<P>, tongue: Boolean = true) {
            add(Path.smooth(top + bottom.reversed(), closed = true, tension = 0.7f), "mouth", "line", sw, "mouth", Kind.SHAPE, 1f)
            if (tongue) {
                val b = bottom[bottom.size / 2]
                add(Path.ellipse(b.x, b.y - hh * 0.035f, w * 0.32f, hh * 0.035f), "tongue", null, 0f, "tongue", Kind.SHAPE, 1f)
            }
        }
        fun line(pts: List<P>) = add(Path.smooth(pts), null, "line", sw, "mouth", Kind.DETAIL, 1f)
        val v = face.viseme
        if (v != null && v != Viseme.REST) {
            when (v) {
                Viseme.A -> open(listOf(m + P(-w * 0.6f, 0f), m + P(0f, -hh * 0.04f), m + P(w * 0.6f, 0f)), listOf(m + P(-w * 0.6f, 0f), m + P(0f, hh * 0.2f), m + P(w * 0.6f, 0f)))
                Viseme.E -> open(listOf(m + P(-w * 0.8f, 0f), m + P(0f, -hh * 0.03f), m + P(w * 0.8f, 0f)), listOf(m + P(-w * 0.8f, 0f), m + P(0f, hh * 0.1f), m + P(w * 0.8f, 0f)), tongue = false).also {
                    add(Path.polygon(listOf(m + P(-w * 0.6f, -hh * 0.015f), m + P(w * 0.6f, -hh * 0.015f), m + P(w * 0.55f, hh * 0.035f), m + P(-w * 0.55f, hh * 0.035f))), "teeth", null, 0f, "teeth", Kind.SHAPE, 1f)
                }
                Viseme.I -> open(listOf(m + P(-w * 0.75f, -hh * 0.02f), m + P(0f, 0f), m + P(w * 0.75f, -hh * 0.02f)), listOf(m + P(-w * 0.75f, -hh * 0.02f), m + P(0f, hh * 0.08f), m + P(w * 0.75f, -hh * 0.02f)), tongue = false)
                Viseme.O -> add(Path.ellipse(m.x, m.y + hh * 0.05f, w * 0.35f, hh * 0.11f), "mouth", "line", sw, "mouth", Kind.SHAPE, 1f)
                Viseme.U -> add(Path.ellipse(m.x, m.y + hh * 0.03f, w * 0.2f, hh * 0.06f), "mouth", "line", sw, "mouth", Kind.SHAPE, 1f)
                Viseme.MBP -> line(listOf(m + P(-w * 0.5f, 0f), m + P(0f, hh * 0.01f), m + P(w * 0.5f, 0f)))
                Viseme.FV -> { open(listOf(m + P(-w * 0.55f, 0f), m + P(w * 0.55f, 0f)), listOf(m + P(-w * 0.55f, 0f), m + P(0f, hh * 0.06f), m + P(w * 0.55f, 0f)), tongue = false)
                    add(Path.polygon(listOf(m + P(-w * 0.35f, -hh * 0.005f), m + P(w * 0.35f, -hh * 0.005f), m + P(w * 0.3f, hh * 0.03f), m + P(-w * 0.3f, hh * 0.03f))), "teeth", null, 0f, "teeth", Kind.SHAPE, 1f) }
                Viseme.L -> open(listOf(m + P(-w * 0.55f, 0f), m + P(w * 0.55f, 0f)), listOf(m + P(-w * 0.55f, 0f), m + P(0f, hh * 0.14f), m + P(w * 0.55f, 0f)))
                Viseme.REST -> {}
            }
            return
        }
        when (expr) {
            Expr.HAPPY -> if (spec.eyes == EyeStyle.HAPPY_ARCS)
                open(listOf(m + P(-w, -hh * 0.03f), m + P(0f, hh * 0.02f), m + P(w, -hh * 0.06f)), listOf(m + P(-w, -hh * 0.03f), m + P(-w * 0.2f, hh * 0.14f), m + P(w, -hh * 0.06f)), tongue = false)
            else line(listOf(m + P(-w * 0.6f, -hh * 0.02f), m + P(0f, hh * 0.04f), m + P(w * 0.6f, -hh * 0.02f)))
            Expr.LAUGH -> open(listOf(m + P(-w, -hh * 0.04f), m + P(0f, -hh * 0.01f), m + P(w, -hh * 0.04f)), listOf(m + P(-w, -hh * 0.04f), m + P(0f, hh * 0.24f), m + P(w, -hh * 0.04f)))
            Expr.NEUTRAL, Expr.THINK -> line(listOf(m + P(-w * 0.45f, 0f), m + P(w * 0.1f, hh * 0.008f), m + P(w * 0.45f, -hh * 0.01f)))
            Expr.SAD -> line(listOf(m + P(-w * 0.5f, hh * 0.04f), m + P(0f, -hh * 0.02f), m + P(w * 0.5f, hh * 0.04f)))
            Expr.CRY -> open(listOf(m + P(-w * 0.6f, hh * 0.04f), m + P(0f, -hh * 0.04f), m + P(w * 0.6f, hh * 0.04f)), listOf(m + P(-w * 0.6f, hh * 0.04f), m + P(0f, hh * 0.16f), m + P(w * 0.6f, hh * 0.04f)))
            Expr.SURPRISED, Expr.SCARED -> add(Path.ellipse(m.x, m.y + hh * 0.05f, w * 0.3f, hh * 0.1f), "mouth", "line", sw, "mouth", Kind.SHAPE, 1f)
            Expr.ANGRY -> { add(Path.roundRect(m.x, m.y + hh * 0.03f, w * 1.1f, hh * 0.09f, 6f), "teeth", "line", sw, "mouth", Kind.SHAPE, 1f)
                line(listOf(m + P(-w * 0.55f, hh * 0.03f), m + P(w * 0.55f, hh * 0.03f))) }
            Expr.CONFUSED, Expr.WORRIED -> line(listOf(m + P(-w * 0.45f, hh * 0.02f), m + P(-w * 0.15f, -hh * 0.01f), m + P(w * 0.15f, hh * 0.025f), m + P(w * 0.45f, 0f)))
            Expr.SLEEPY -> line(listOf(m + P(-w * 0.3f, 0f), m + P(w * 0.3f, hh * 0.01f)))
            Expr.SLEEP -> add(Path.ellipse(m.x, m.y + hh * 0.02f, w * 0.12f, hh * 0.035f), "mouth", "line", sw * 0.8f, "mouth", Kind.SHAPE, 1f)
        }
    }

    // ================================================================ خطوط البناء

    /**
     * خطوط البناء الهندسية: خط الحركة، شكل الرأس مع محوري الوجه، كتلة الجذع، دوائر المفاصل، خطوط الأطراف، خط الأرض.
     * تظهر في مستوى السكتش الأولي فقط.
     */
    private fun construction(spec: CharacterSpec, rig: Rig, lw: Float): List<Prim> {
        val p = rig.p2
        val w = lw * 0.55f
        val out = ArrayList<Prim>()
        fun line(pts: List<P>) { out += Prim(Path.smooth(pts), null, "sketch", w, "construct", Kind.CONSTRUCTION) }
        fun circ(c: P, r: Float) { out += Prim(Path.circle(c, r), null, "sketch2", w, "construct", Kind.CONSTRUCTION) }
        val support = if ((p["ankleR"]!!.y) >= (p["ankleL"]!!.y)) "ankleR" else "ankleL"
        val headTop = p["head"]!! + P(0f, -spec.headH / 2f)
        line(listOf(headTop, p["chest"]!!, p["pelvis"]!!, p[support]!!))   // خط الحركة
        val hc = p["head"]!!
        val hw = rig.seenHalf(spec.headW / 2f, spec.headD / 2f)
        out += Prim(Path.ellipse(hc.x, hc.y, hw, spec.headH / 2f, spec.headTiltDeg + rig.pose.headRoll), null, "sketch", w, "construct", Kind.CONSTRUCTION)
        val u = rig.faceU
        line(listOf(hc + P(u * hw * 0.5f, -spec.headH / 2f), hc + P(u * hw * 0.62f, 0f), hc + P(u * hw * 0.5f, spec.headH / 2f)))
        line(listOf(hc + P(-hw, -spec.headH * 0.06f), hc + P(hw, -spec.headH * 0.06f)))
        val ch = p["chest"]!!; val pv = p["pelvis"]!!
        out += Prim(Path.ellipse(ch.x, ch.y + spec.torsoLen * 0.2f, rig.seenHalf(spec.shoulderHalfW, spec.chestDepth / 2f), spec.torsoLen * 0.32f), null, "sketch2", w, "construct", Kind.CONSTRUCTION)
        out += Prim(Path.ellipse(pv.x, pv.y - spec.torsoLen * 0.1f, rig.seenHalf(spec.hipHalfW * 1.2f, spec.chestDepth / 2f), spec.torsoLen * 0.2f), null, "sketch2", w, "construct", Kind.CONSTRUCTION)
        for (k in listOf("R", "L")) {
            line(listOf(p["shoulder$k"]!!, p["elbow$k"]!!, p["wrist$k"]!!))
            line(listOf(p["hip$k"]!!, p["knee$k"]!!, p["ankle$k"]!!, p["toe$k"]!!))
            listOf("shoulder$k", "elbow$k", "wrist$k", "hip$k", "knee$k", "ankle$k").forEach { circ(p[it]!!, spec.armR * 0.45f) }
        }
        line(listOf(P(min(p["toeR"]!!.x, p["heelL"]!!.x) - 120f, 0f), P(max(p["toeR"]!!.x, p["heelL"]!!.x) + 120f, 0f)))
        return out
    }

    /** طول بصري للتحقق: المسافة بين مفصلين على الشاشة. */
    fun dist(a: P, b: P) = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))
}
