package com.shakhbat.rig

import com.mersam.util.JObj

/**
 * طبقة أدوات الوكيل للعظام والتحريك (§7). كل عملية ترجع غلافاً موحداً:
 * operation_id، status، affected_objects، validation_report، ثم undo_token أو error.
 * لا كود حر: الوكيل يستدعي أدوات معرّفة بمعاملات محددة فقط، وكل عملية قابلة للتراجع.
 */
class RigDocument(initial: SkeletonData) {
    var data: SkeletonData = initial
        private set
    private val undo = ArrayDeque<Pair<String, SkeletonData>>()
    private val redo = ArrayDeque<Pair<String, SkeletonData>>()
    private var seq = 0
    val log = mutableListOf<String>()

    data class Result(val operationId: String, val status: String, val affected: List<String>, val validation: List<String>, val undoToken: String?, val error: String?) {
        fun toMap(): Map<String, Any?> = linkedMapOf("operation_id" to operationId, "status" to status, "affected_objects" to affected, "validation_report" to validation, "undo_token" to undoToken, "error" to error)
    }

    /** وصف الأدوات للوكيل (الاسم، المعاملات، الوصف بالعربية). */
    val tools: List<Triple<String, String, String>> = listOf(
        Triple("add_bone", "name, parent, x, y, rotation, length, label?", "إضافة عظمة تحت أب"),
        Triple("set_parent", "bone, parent", "تغيير أب العظمة (يحافظ على مكانها بالعالم)"),
        Triple("set_pivot", "bone, x, y", "تحريك نقطة الارتكاز في فضاء الأب"),
        Triple("set_rest", "bone, rotation?, scaleX?, scaleY?, length?", "تعديل وضعية الإعداد للعظمة"),
        Triple("set_limit", "bone, min, max", "حدود المفصل بالدرجات"),
        Triple("remove_bone", "bone", "حذف عظمة بلا أبناء ولا خانات"),
        Triple("set_draw_order", "order[]", "ترتيب الرسم من الخلف للأمام (كل الخانات)"),
        Triple("move_slot", "slot, before?", "نقل خانة قبل أخرى في ترتيب الرسم"),
        Triple("set_slot_visible", "slot, visible", "إظهار/إخفاء جزء"),
        Triple("set_attachment", "slot, attachment", "تبديل شكل الجزء (عين مغمضة، فم O...)"),
        Triple("set_slot_color", "slot, color", "لون/شفافية الجزء #RRGGBBAA"),
        Triple("add_key", "animation, bone, prop(rotate|translate|scale|shear), time, a, b?, curve?", "مفتاح تحريك"),
        Triple("delete_key", "animation, bone, prop, time", "حذف مفتاح"),
        Triple("apply_motion", "animation, motion, params{}", "توليد سلوك من مكتبة الحركة وإضافته"),
        Triple("set_ik", "name, mix?, bendPositive?", "تعديل قيد IK"),
        Triple("delete_animation", "animation", "حذف حركة"),
    )

    fun canUndo() = undo.isNotEmpty()
    fun canRedo() = redo.isNotEmpty()

    fun undo(): Result {
        val (id, prev) = undo.removeLastOrNull() ?: return Result(nextId(), "failed", emptyList(), emptyList(), null, "لا يوجد ما يُتراجع عنه")
        redo.addLast(id to data); data = prev; log += "تراجع عن $id"
        return Result(nextId(), "ok", listOf(id), data.validate(), null, null)
    }

    fun redo(): Result {
        val (id, next) = redo.removeLastOrNull() ?: return Result(nextId(), "failed", emptyList(), emptyList(), null, "لا يوجد ما يُعاد")
        undo.addLast(id to data); data = next; log += "إعادة $id"
        return Result(nextId(), "ok", listOf(id), data.validate(), id, null)
    }

    private fun nextId() = "op-${++seq}"

    /** ينفذ أداة باسمها ومعاملاتها (كما يرسلها الوكيل بـ JSON). لا يغير شيئاً إذا فشل الفحص. */
    fun run(op: String, args: Map<String, Any?>): Result {
        val id = nextId()
        val a = JObj(args)
        return try {
            val (next, affected) = apply(op, a)
            val problems = next.validate()
            if (problems.isNotEmpty()) return Result(id, "rejected", affected, problems, null, "العملية تكسر الهيكل فلم تُطبق")
            undo.addLast(id to data); redo.clear(); data = next
            log += "$id $op ${affected.joinToString(",")}"
            Result(id, "ok", affected, emptyList(), id, null)
        } catch (e: RigError) {
            Result(id, "failed", emptyList(), emptyList(), null, e.message)
        } catch (e: RuntimeException) {
            Result(id, "failed", emptyList(), emptyList(), null, "معاملات غير صالحة لـ $op: ${e.message}")
        }
    }

    private fun need(a: JObj, k: String) = a.strOrNull(k)?.takeIf { it.isNotBlank() } ?: throw RigError("ينقص المعامل «$k»")
    private fun boneOf(d: SkeletonData, n: String) = d.boneIndex[n] ?: throw RigError("لا توجد عظمة «$n»")

    private fun apply(op: String, a: JObj): Pair<SkeletonData, List<String>> {
        val d = data
        return when (op) {
            "add_bone" -> {
                val n = need(a, "name"); val p = need(a, "parent")
                if (n in d.boneIndex) throw RigError("العظمة «$n» موجودة")
                val pi = boneOf(d, p)
                // تُدرج بعد آخر حفيد للأب حتى يبقى الترتيب صحيحاً
                val list = d.bones.toMutableList(); list.add(lastDescendant(d, pi) + 1, BoneData(n, p, a.float("x"), a.float("y"), a.float("rotation"), length = a.float("length"), label = a.str("label")))
                remapIndices(d, list) to listOf(n)
            }
            "set_parent" -> {
                val b = need(a, "bone"); val p = need(a, "parent")
                val bi = boneOf(d, b); val pi = boneOf(d, p)
                if (bi == 0) throw RigError("لا يمكن تغيير أب الجذر")
                if (isDescendant(d, pi, bi)) throw RigError("لا يمكن جعل الابن أباً لأبيه (حلقة)")
                // نحافظ على مكان العظمة بالعالم: محلي جديد = معكوس(عالم الأب الجديد) × عالم العظمة
                val sk = Skeleton(d).apply { setupPose(); bones.forEach { it.updateWorld() } }
                val w = sk.bones[bi].world; val pw = sk.bones[pi].world
                val l = pw.inverse() * w
                val nb = d.bones[bi].copy(parent = p, x = l.tx, y = l.ty, rotation = l.rotation)
                val moved = d.bones.toMutableList().apply { removeAt(bi) }
                val sub = subtree(d, bi).filter { it != bi }.map { d.bones[it] }
                moved.removeAll(sub.toSet())
                val at = moved.indexOfFirst { it.name == p }.let { pIdx -> lastDescendantIn(moved, pIdx) + 1 }
                moved.addAll(at, listOf(nb) + sub)
                remapIndices(d, moved) to listOf(b)
            }
            "set_pivot" -> { val b = need(a, "bone"); val i = boneOf(d, b); d.copy(bones = d.bones.toMutableList().apply { this[i] = this[i].copy(x = a.float("x"), y = a.float("y")) }) to listOf(b) }
            "set_rest" -> {
                val b = need(a, "bone"); val i = boneOf(d, b); val o = d.bones[i]
                d.copy(bones = d.bones.toMutableList().apply { this[i] = o.copy(rotation = a.float("rotation", o.rotation), scaleX = a.float("scaleX", o.scaleX), scaleY = a.float("scaleY", o.scaleY), length = a.float("length", o.length)) }) to listOf(b)
            }
            "set_limit" -> {
                val b = need(a, "bone"); val i = boneOf(d, b); val mn = a.float("min", -180f); val mx = a.float("max", 180f)
                if (mn > mx) throw RigError("الحد الأدنى أكبر من الأعلى")
                d.copy(bones = d.bones.toMutableList().apply { this[i] = this[i].copy(limit = JointLimit(mn, mx)) }) to listOf(b)
            }
            "remove_bone" -> {
                val b = need(a, "bone"); val i = boneOf(d, b)
                if (i == 0) throw RigError("لا يمكن حذف الجذر")
                if (d.bones.any { it.parent == b }) throw RigError("للعظمة أبناء؛ انقلهم أولاً")
                if (d.slots.any { it.bone == b }) throw RigError("عليها أجزاء مرسومة؛ انقلها أولاً")
                if (d.ik.any { b in it.bones || it.target == b }) throw RigError("مستخدمة في قيد IK")
                remapIndices(d, d.bones.filterIndexed { k, _ -> k != i }) to listOf(b)
            }
            "set_draw_order" -> {
                val order = a.strs("order")
                if (order.toSet() != d.slots.map { it.name }.toSet() || order.size != d.slots.size) throw RigError("الترتيب يجب أن يحتوي كل الخانات مرة واحدة")
                d.copy(slots = order.map { n -> d.slots.first { it.name == n } }) to order
            }
            "move_slot" -> {
                val s = need(a, "slot"); val before = a.strOrNull("before")
                val sl = d.slots.firstOrNull { it.name == s } ?: throw RigError("لا توجد خانة «$s»")
                val rest = d.slots.filter { it.name != s }.toMutableList()
                val at = if (before == null) rest.size else rest.indexOfFirst { it.name == before }.also { if (it < 0) throw RigError("لا توجد خانة «$before»") }
                rest.add(at, sl); d.copy(slots = rest) to listOf(s)
            }
            "set_slot_visible" -> slotEdit(d, need(a, "slot")) { it.copy(color = if (a.bool("visible", true)) it.color or 0xFF000000.toInt() else it.color and 0x00FFFFFF) }
            "set_slot_color" -> slotEdit(d, need(a, "slot")) { it.copy(color = RigJson.parseColor(need(a, "color"))) }
            "set_attachment" -> {
                val s = need(a, "slot"); val att = a.strOrNull("attachment")
                if (att != null && d.skins.none { it.attachments[s]?.containsKey(att) == true }) throw RigError("الجزء «$s» لا يملك شكلاً باسم «$att»؛ المتاح: ${d.skins.flatMap { it.attachments[s]?.keys.orEmpty() }.joinToString("، ")}")
                slotEdit(d, s) { it.copy(attachment = att) }
            }
            "add_key", "delete_key" -> {
                val an = need(a, "animation"); val b = need(a, "bone"); boneOf(d, b)
                val prop = when (need(a, "prop")) { "rotate" -> Prop.ROTATE; "translate" -> Prop.TRANSLATE; "scale" -> Prop.SCALE; "shear" -> Prop.SHEAR; else -> throw RigError("خاصية غير معروفة") }
                val t = a.float("time").also { if (it < 0f || it > 600f) throw RigError("الزمن خارج 0..600 ثانية") }
                val anim = d.animations[an] ?: Animation(an)
                val tls = anim.bones.toMutableList()
                val i = tls.indexOfFirst { it.bone == b && it.prop == prop }
                val keys = (if (i >= 0) tls[i].keys else emptyList()).filter { kotlin.math.abs(it.time - t) > 1e-4f }.toMutableList()
                if (op == "add_key") {
                    val def = if (prop == Prop.SCALE) 1f else 0f
                    val curve = when (a.str("curve")) { "stepped" -> Curve.Stepped; "ease" -> Curve.EASE_IN_OUT; "ease_in" -> Curve.EASE_IN; "ease_out" -> Curve.EASE_OUT; "overshoot" -> Curve.OVERSHOOT; "clamped", "smooth" -> Curve.Clamped; "tcb" -> Curve.Tcb(a.float("tension"), a.float("continuity"), a.float("bias")); else -> Curve.Linear }
                    keys += Key(t, a.float("a", def), a.float("b", def), curve)
                } else if (keys.size == (if (i >= 0) tls[i].keys.size else 0)) throw RigError("لا يوجد مفتاح عند $t")
                keys.sortBy { it.time }
                val tl = BoneTimeline(b, prop, keys)
                if (i >= 0) { if (keys.isEmpty()) tls.removeAt(i) else tls[i] = tl } else tls += tl
                d.copy(animations = d.animations + (an to anim.copy(bones = tls))) to listOf("$an/$b/${prop.name.lowercase()}@$t")
            }
            "apply_motion" -> {
                val an = need(a, "animation"); val m = need(a, "motion"); val p = a.obj("params") ?: JObj(emptyMap())
                val clip = when (m) {
                    "blink" -> Motion.blink(p.float("at"), p.bool("double"))
                    "gaze" -> Motion.gaze(p.float("dx"), p.float("dy"), p.float("at"))
                    "breathe" -> Motion.breathe(p.float("duration", 4f))
                    "wave" -> Motion.wave(p.str("side", "L"), p.int("repeats", 3), p.float("speed", 1f))
                    "jump" -> Motion.jump(p.int("count", 1), p.float("height", 90f), p.float("travel"), speed = p.float("speed", 1f))
                    "walk" -> Motion.walk(p.float("from"), p.float("to", 200f), speed = p.float("speed", 1f))
                    "nod" -> Motion.nod(p.int("repeats", 2), p.bool("yes", true))
                    "shake" -> Motion.shake(p.float("duration", 0.5f), p.float("intensity", 6f))
                    "bounce" -> Motion.bounce(p.int("repeats", 3))
                    "sit" -> Motion.sit(); "stand" -> Motion.stand(); "fall" -> Motion.fall()
                    "expression" -> Motion.expression(p.str("name", "smile"))
                    else -> throw RigError("سلوك غير موجود «$m»؛ المتاح: blink gaze breathe wave jump walk nod shake bounce sit stand fall expression")
                }
                val prev = d.animations[an]
                val anim = if (prev == null) clip.toAnimation(an) else Animation(an, prev.bones + clip.toAnimation(an).bones.map { tl -> tl.copy(keys = tl.keys.map { it.copy(time = it.time + prev.duration) }) },
                    prev.slots + clip.toAnimation(an).slots.map { st -> st.copy(attachments = st.attachments.map { it.copy(time = it.time + prev.duration) }, colors = st.colors.map { it.copy(time = it.time + prev.duration) }) })
                d.copy(animations = d.animations + (an to anim)) to listOf("$an:$m")
            }
            "set_ik" -> {
                val n = need(a, "name"); val i = d.ik.indexOfFirst { it.name == n }.also { if (it < 0) throw RigError("لا يوجد قيد IK «$n»") }
                d.copy(ik = d.ik.toMutableList().apply { this[i] = this[i].copy(mix = a.float("mix", this[i].mix).coerceIn(0f, 1f), bendPositive = a.bool("bendPositive", this[i].bendPositive)) }) to listOf(n)
            }
            "delete_animation" -> { val n = need(a, "animation"); if (n !in d.animations) throw RigError("لا توجد حركة «$n»"); d.copy(animations = d.animations - n) to listOf(n) }
            else -> throw RigError("أداة غير معروفة «$op»")
        }
    }

    private fun slotEdit(d: SkeletonData, s: String, f: (SlotData) -> SlotData): Pair<SkeletonData, List<String>> {
        val i = d.slots.indexOfFirst { it.name == s }.also { if (it < 0) throw RigError("لا توجد خانة «$s»") }
        return d.copy(slots = d.slots.toMutableList().apply { this[i] = f(this[i]) }) to listOf(s)
    }

    private fun isDescendant(d: SkeletonData, child: Int, of: Int): Boolean { var c: String? = d.bones[child].name; while (c != null) { if (c == d.bones[of].name) return true; c = d.bones[d.boneIndex.getValue(c)].parent }; return false }
    private fun subtree(d: SkeletonData, i: Int): List<Int> = d.bones.indices.filter { isDescendant(d, it, i) }
    private fun lastDescendant(d: SkeletonData, i: Int) = subtree(d, i).maxOrNull() ?: i
    private fun lastDescendantIn(list: List<BoneData>, pIdx: Int): Int {
        val names = HashSet<String>().apply { add(list[pIdx].name) }; var last = pIdx
        for (k in pIdx + 1 until list.size) if (list[k].parent in names) { names += list[k].name; last = k }
        return last
    }

    /** بعد تغيير ترتيب العظام تُصحح فهارس الأوزان في كل المرفقات. */
    private fun remapIndices(d: SkeletonData, newBones: List<BoneData>): SkeletonData {
        val newIdx = newBones.withIndex().associate { it.value.name to it.index }
        val map = d.bones.mapIndexed { i, b -> i to (newIdx[b.name] ?: -1) }.toMap()
        fun fix(ws: List<List<Influence>>?) = ws?.map { v -> v.map { it.copy(bone = map.getValue(it.bone)) } }
        val skins = d.skins.map { sk -> sk.copy(attachments = sk.attachments.mapValues { (_, m) -> m.mapValues { (_, at) ->
            when (at) { is Attachment.Mesh -> at.copy(weights = fix(at.weights)); is Attachment.Vector -> at.copy(weights = fix(at.weights)); else -> at }
        } }) }
        if (map.values.any { it < 0 } && d.skins.any { sk -> sk.attachments.values.any { m -> m.values.any { at -> (at as? Attachment.Vector)?.weights?.any { v -> v.any { map[it.bone] == -1 } } == true } } })
            throw RigError("العظمة عليها أوزان؛ لا يمكن حذفها")
        return d.copy(bones = newBones, skins = skins)
    }
}

/**
 * مقارنة وحماية التحويلات (§0/§22): تسجيل التحويل الأصلي لكل عظمة وخانة قبل الاختبار، والاختبار على نسخة،
 * ثم التحقق آلياً أن الأصل لم يتغير.
 */
object TransformGuard {
    data class Record(val bones: List<BoneData>, val slots: List<SlotData>, val animations: Set<String>, val hash: Int)

    fun record(d: SkeletonData) = Record(d.bones, d.slots, d.animations.keys, RigJson.write(d).hashCode())

    /** يرجع قائمة الفروقات (فارغة = مطابق تماماً). */
    fun diff(before: Record, after: SkeletonData): List<String> {
        val out = mutableListOf<String>()
        for ((a, b) in before.bones.zip(after.bones)) if (a != b) out += "العظمة ${a.name} تغيرت: $a → $b"
        if (before.bones.size != after.bones.size) out += "عدد العظام تغير ${before.bones.size} → ${after.bones.size}"
        if (before.slots != after.slots) out += "الخانات أو ترتيب الرسم أو الظهور تغير"
        if (before.animations != after.animations.keys) out += "قائمة الحركات تغيرت"
        if (out.isEmpty() && before.hash != RigJson.write(after).hashCode()) out += "تغيير في المرفقات أو المفاتيح"
        return out
    }
}
