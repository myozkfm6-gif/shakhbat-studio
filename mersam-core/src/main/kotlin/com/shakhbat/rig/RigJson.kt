package com.shakhbat.rig

import com.mersam.util.JObj
import com.mersam.util.Json

/**
 * قراءة وكتابة الهيكل العظمي بصيغة JSON الشائعة (4.2) مع امتداد شخبط للأشكال المتجهية.
 * الاستيراد لا يُسطّح أي شيء بصمت: كل ما لم يُفهم يُسجَّل في [ImportReport] مع السبب.
 */
data class ImportReport(
    val kept: MutableList<String> = mutableListOf(),
    val lost: MutableList<String> = mutableListOf(),
    val warnings: MutableList<String> = mutableListOf(),
) {
    fun summaryAr(): String = buildString {
        append("تم الاحتفاظ بـ: ").append(kept.joinToString("، ").ifBlank { "لا شيء" })
        if (lost.isNotEmpty()) append("\nلم يُستورد (مع السبب):\n").append(lost.joinToString("\n") { "• $it" })
        if (warnings.isNotEmpty()) append("\nتنبيهات:\n").append(warnings.joinToString("\n") { "• $it" })
    }
}

object RigJson {
    const val FORMAT = "shakhbat-rig"
    const val VERSION = "4.2.0"

    @Suppress("UNCHECKED_CAST")
    fun read(text: String, report: ImportReport = ImportReport()): SkeletonData {
        val root = JObj(Json.parse(text) as? Map<String, Any?> ?: throw RigError("الملف ليس كائن JSON"))
        val head = root.obj("skeleton")
        val ver = head?.str("spine").orEmpty()
        if (ver.isNotBlank() && !ver.startsWith("4.") && !ver.startsWith("3.8")) report.warnings += "إصدار الصيغة $ver غير مختبر؛ قد تختلف بعض القيم"
        val fps = head?.float("fps", 30f) ?: 30f

        val bones = root.objs("bones").map { b ->
            BoneData(
                name = b.str("name"), parent = b.strOrNull("parent"),
                x = b.float("x"), y = b.float("y"), rotation = b.float("rotation"),
                scaleX = b.float("scaleX", 1f), scaleY = b.float("scaleY", 1f),
                shearX = b.float("shearX"), shearY = b.float("shearY"), length = b.float("length"),
                inherit = Inherit.of(b.strOrNull("inherit") ?: b.strOrNull("transform")),
                limit = b.obj("shakhbat")?.let { s -> s.numOrNull("min")?.let { JointLimit(it.toFloat(), s.float("max", it.toFloat())) } },
                label = b.obj("shakhbat")?.str("label").orEmpty(),
            ).also { if (b.bool("skin")) report.warnings += "العظمة ${it.name} مرتبطة بجلد؛ تُعامل كعظمة دائمة" }
        }
        if (bones.isEmpty()) throw RigError("لا توجد عظام في الملف")
        val boneIdx = bones.withIndex().associate { it.value.name to it.index }

        val slots = root.objs("slots").map { s ->
            SlotData(s.str("name"), s.str("bone"), parseColor(s.strOrNull("color")), s.strOrNull("attachment"),
                when (s.str("blend")) { "additive" -> Blend.ADDITIVE; "multiply" -> Blend.MULTIPLY; "screen" -> Blend.SCREEN; else -> Blend.NORMAL })
                .also { if (s.strOrNull("dark") != null) report.lost += "الخانة ${it.name}: اللون الداكن (tint black) غير مدعوم بعد" }
        }

        val skinsRaw: List<Pair<String, JObj>> = when (val sk = root.m["skins"]) {
            is List<*> -> sk.mapNotNull { (it as? Map<String, Any?>)?.let(::JObj) }.map { it.str("name", "default") to (it.obj("attachments") ?: JObj(emptyMap())) }
            is Map<*, *> -> (sk as Map<String, Any?>).map { (k, v) -> k to JObj(v as? Map<String, Any?> ?: emptyMap()) }
            else -> emptyList()
        }
        val skins = skinsRaw.map { (name, atts) ->
            Skin(name, atts.m.mapValues { (slot, v) ->
                JObj(v as? Map<String, Any?> ?: emptyMap()).m.mapNotNull { (an, av) ->
                    val a = JObj(av as? Map<String, Any?> ?: emptyMap())
                    readAttachment(an, a, boneIdx, report, "$name/$slot")?.let { an to it }
                }.toMap()
            })
        }

        val ik = root.objs("ik").map { k ->
            IkData(k.str("name"), k.strs("bones"), k.str("target"), k.float("mix", 1f), k.bool("bendPositive", true), k.int("order"))
        }
        for (kind in listOf("transform", "path", "physics")) if (root.list(kind).isNotEmpty())
            report.lost += "قيود «$kind» (${root.list(kind).size}): غير منفذة بعد في محرك شخبط، تبقى العظام بلا هذا القيد"
        if (root.obj("events") != null) report.warnings += "الأحداث تُقرأ كمؤشرات زمنية فقط"

        val anims = root.obj("animations")?.m?.mapNotNull { (n, v) ->
            (v as? Map<String, Any?>)?.let { n to readAnimation(n, JObj(it), report, slots.associate { s -> s.name to s.color }) }
        }?.toMap().orEmpty()

        val data = SkeletonData(root.obj("shakhbat")?.str("name")?.ifBlank { null } ?: head?.str("name")?.ifBlank { null } ?: "مستورد",
            bones, slots, skins, ik, anims, fps,
            root.obj("shakhbat")?.obj("meta")?.m?.mapValues { it.value.toString() }.orEmpty())
        val problems = data.validate()
        if (problems.isNotEmpty()) throw RigError("الهيكل غير سليم: " + problems.take(5).joinToString("؛ "))
        report.kept += "${bones.size} عظمة"
        report.kept += "${slots.size} خانة"
        report.kept += "${skins.sumOf { s -> s.attachments.values.sumOf { it.size } }} مرفق"
        if (ik.isNotEmpty()) report.kept += "${ik.size} قيد IK"
        report.kept += "${anims.size} حركة"
        return data
    }

    private fun readAttachment(name: String, a: JObj, boneIdx: Map<String, Int>, r: ImportReport, where: String): Attachment? =
        when (val type = a.str("type", "region")) {
            "region" -> Attachment.Region(name, a.strOrNull("path"), a.float("x"), a.float("y"), a.float("rotation"),
                a.float("scaleX", 1f), a.float("scaleY", 1f), a.float("width"), a.float("height"), parseColor(a.strOrNull("color")))
            "mesh" -> {
                val uvs = a.list("uvs").map { (it as Number).toFloat() }.toFloatArray()
                val verts = a.list("vertices").map { (it as Number).toFloat() }
                val tris = a.list("triangles").map { (it as Number).toInt() }.toIntArray()
                if (verts.size == uvs.size) Attachment.Mesh(name, a.strOrNull("path"), uvs, tris, verts.toFloatArray(), null, a.int("hull"), parseColor(a.strOrNull("color")))
                else Attachment.Mesh(name, a.strOrNull("path"), uvs, tris, null, readWeights(verts, uvs.size / 2), a.int("hull"), parseColor(a.strOrNull("color")))
            }
            "point" -> Attachment.Point(name, a.float("x"), a.float("y"), a.float("rotation"))
            "shakhbat-vector" -> {
                val cmds = a.list("cmds").mapNotNull { c ->
                    val l = (c as? List<*>) ?: return@mapNotNull null
                    val n = l.drop(1).map { (it as Number).toFloat() }
                    when (l[0]) { "M" -> PathCmd.M(n[0], n[1]); "L" -> PathCmd.L(n[0], n[1]); "C" -> PathCmd.C(n[0], n[1], n[2], n[3], n[4], n[5]); "Z" -> PathCmd.Z; else -> null }
                }
                val w = a.list("weights").takeIf { it.isNotEmpty() }?.map { (it as Number).toFloat() }
                val pts = cmds.sumOf { pointCount(it) }
                Attachment.Vector(name, cmds, a.strOrNull("fill")?.let(::parseColor), a.strOrNull("stroke")?.let(::parseColor), a.float("width", 3f),
                    w?.let { readWeights(it, pts) })
            }
            "linkedmesh" -> { r.lost += "$where/$name: شبكة مرتبطة (linkedmesh) — تحتاج دعم المشاركة، لم تُستورد"; null }
            "clipping" -> {
                val verts = a.list("vertices").map { (it as Number).toFloat() }
                val n = a.int("vertexCount", verts.size / 2)
                if (verts.size == n * 2) Attachment.Clipping(name, a.strOrNull("end"), verts.toFloatArray(), null) else Attachment.Clipping(name, a.strOrNull("end"), null, readWeights(verts, n))
            }
            "path" -> { r.lost += "$where/$name: مسار حركة (path) غير منفذ بعد"; null }
            "boundingbox" -> null.also { r.warnings += "$where/$name: صندوق تصادم لا يُرسم، تم تجاهله" }
            else -> { r.lost += "$where/$name: نوع مرفق غير معروف «$type»"; null }
        }

    fun pointCount(c: PathCmd) = when (c) { is PathCmd.M, is PathCmd.L -> 1; is PathCmd.C -> 3; PathCmd.Z -> 0 }

    private fun readWeights(v: List<Float>, count: Int): List<List<Influence>> {
        val out = ArrayList<List<Influence>>(count); var i = 0
        repeat(count) {
            val n = v[i++].toInt()
            out += List(n) { Influence(v[i].toInt(), v[i + 1], v[i + 2], v[i + 3]).also { i += 4 } }
        }
        return out
    }

    private fun readCurve(k: JObj): Curve = if (k.m["curve"] == "stepped") Curve.Stepped else Curve.Linear

    private fun readAnimation(name: String, a: JObj, r: ImportReport, slotColors: Map<String, Int>): Animation {
        val bones = mutableListOf<BoneTimeline>()
        a.obj("bones")?.m?.forEach { (bone, v) ->
            val tls = JObj(v as Map<String, Any?>)
            for ((kind, keysAny) in tls.m) {
                val keys = (keysAny as? List<*>)?.mapNotNull { (it as? Map<String, Any?>)?.let(::JObj) } ?: continue
                val prop = when (kind) {
                    "rotate" -> Prop.ROTATE; "translate", "translatex", "translatey" -> Prop.TRANSLATE
                    "scale", "scalex", "scaley" -> Prop.SCALE; "shear", "shearx", "sheary" -> Prop.SHEAR
                    else -> { r.lost += "حركة $name/$bone: مسار «$kind» غير مدعوم"; null }
                } ?: continue
                val def = if (prop == Prop.SCALE) 1f else 0f
                val raw = keys.map { k ->
                    val t = k.float("time")
                    when (kind) {
                        "rotate" -> Triple(t, k.float("value", k.float("angle", 0f)), 0f)
                        "translatex", "scalex", "shearx" -> Triple(t, k.float("value", def), def)
                        "translatey", "scaley", "sheary" -> Triple(t, def, k.float("value", def))
                        else -> Triple(t, k.float("x", def), k.float("y", def))
                    }
                }
                val out = raw.mapIndexed { i, (t, va, vb) ->
                    val next = raw.getOrNull(i + 1)
                    val c = keys[i].m["curve"]
                    val curve = when {
                        c == "stepped" -> Curve.Stepped
                        c == "clamped" -> Curve.Clamped
                        c is Map<*, *> && c["type"] == "tcb" -> Curve.Tcb((c["t"] as? Number)?.toFloat() ?: 0f, (c["c"] as? Number)?.toFloat() ?: 0f, (c["b"] as? Number)?.toFloat() ?: 0f)
                        c is List<*> && next != null -> {
                            // الصيغة: [cx1, cy1, cx2, cy2] بالثواني وبوحدات القيمة؛ نطبّعها على المكوّن الأول المتغير
                            val n = c.map { (it as Number).toFloat() }
                            val useB = (va == next.second) && n.size >= 8
                            val off = if (useB) 4 else 0
                            val v0 = if (useB) vb else va; val v1 = if (useB) next.third else next.second
                            val dt = (next.first - t).coerceAtLeast(1e-6f); val dv = v1 - v0
                            if (kotlin.math.abs(dv) < 1e-9f) Curve.Linear
                            else Curve.Bezier((n[off] - t) / dt, (n[off + 1] - v0) / dv, (n[off + 2] - t) / dt, (n[off + 3] - v0) / dv)
                        }
                        else -> Curve.Linear
                    }
                    Key(t, va, vb, curve)
                }
                bones += BoneTimeline(bone, prop, out)
            }
        }
        val slots = a.obj("slots")?.m?.map { (slot, v) ->
            val s = JObj(v as Map<String, Any?>)
            val att = s.objs("attachment").map { AttachmentKey(it.float("time"), it.strOrNull("name")) }
            val col = when {
                s.objs("rgba").isNotEmpty() || s.objs("color").isNotEmpty() -> s.objs("rgba").ifEmpty { s.objs("color") }.map { ColorKey(it.float("time"), parseColor(it.strOrNull("color")), readCurve(it)) }
                // rgb بلا شفافية، alpha شفافية فقط: نحوّلهما لمفاتيح لون كاملة مع لون الخانة الأصلي
                s.objs("rgb").isNotEmpty() -> s.objs("rgb").map { ColorKey(it.float("time"), parseColor(it.strOrNull("color")) or 0xFF000000.toInt(), readCurve(it)) }
                s.objs("alpha").isNotEmpty() -> { val base = slotColors[slot] ?: -1; s.objs("alpha").map { ColorKey(it.float("time"), ((it.float("value", 1f) * 255).toInt().coerceIn(0, 255) shl 24) or (base and 0xFFFFFF), readCurve(it)) } }
                else -> emptyList()
            }
            for (k in s.m.keys - setOf("attachment", "rgba", "color", "rgb", "alpha")) r.lost += "حركة $name/$slot: مسار خانة «$k» غير مدعوم"
            SlotTimeline(slot, att, col)
        }.orEmpty()
        val order = a.objs("drawOrder").ifEmpty { a.objs("draworder") }
        if (order.isNotEmpty()) r.warnings += "حركة $name: ترتيب الرسم بالإزاحات يُقرأ كأوامر ترتيب كاملة عند التطبيق"
        for (k in a.m.keys - setOf("bones", "slots", "drawOrder", "draworder", "events")) r.lost += "حركة $name: «$k» غير مدعوم بعد"
        val events = a.objs("events").map { EventKey(it.float("time"), it.str("name"), it.str("string")) }
        return Animation(name, bones, slots, emptyList(), events)
    }

    fun parseColor(s: String?): Int {
        if (s.isNullOrBlank()) return -1
        val h = s.removePrefix("#")
        val v = h.toLongOrNull(16) ?: return -1
        return when (h.length) {
            8 -> { val r = (v shr 24) and 255; val g = (v shr 16) and 255; val b = (v shr 8) and 255; val a = v and 255; ((a shl 24) or (r shl 16) or (g shl 8) or b).toInt() }
            6 -> (0xFF000000L or v).toInt()
            else -> -1
        }
    }

    fun colorHex(c: Int): String { val a = (c ushr 24) and 255; return "%02X%02X%02X%02X".format((c shr 16) and 255, (c shr 8) and 255, c and 255, a) }

    // ---------------------------------------------------------------- كتابة

    fun write(d: SkeletonData, pretty: Boolean = false): String {
        fun f(v: Float) = v.toDouble()
        val root = linkedMapOf<String, Any?>()
        root["skeleton"] = linkedMapOf("hash" to "", "spine" to VERSION, "fps" to f(d.fps), "name" to d.name)
        root["shakhbat"] = linkedMapOf("format" to FORMAT, "name" to d.name, "meta" to d.meta)
        root["bones"] = d.bones.map { b ->
            linkedMapOf<String, Any?>("name" to b.name).apply {
                b.parent?.let { put("parent", it) }
                if (b.length != 0f) put("length", f(b.length)); if (b.x != 0f) put("x", f(b.x)); if (b.y != 0f) put("y", f(b.y))
                if (b.rotation != 0f) put("rotation", f(b.rotation)); if (b.scaleX != 1f) put("scaleX", f(b.scaleX)); if (b.scaleY != 1f) put("scaleY", f(b.scaleY))
                if (b.shearX != 0f) put("shearX", f(b.shearX)); if (b.shearY != 0f) put("shearY", f(b.shearY))
                if (b.inherit != Inherit.NORMAL) put("inherit", b.inherit.code)
                if (b.limit != null || b.label.isNotBlank()) put("shakhbat", linkedMapOf<String, Any?>().apply {
                    b.limit?.let { put("min", f(it.min)); put("max", f(it.max)) }; if (b.label.isNotBlank()) put("label", b.label)
                })
            }
        }
        root["slots"] = d.slots.map { s ->
            linkedMapOf<String, Any?>("name" to s.name, "bone" to s.bone).apply {
                if (s.color != -1) put("color", colorHex(s.color)); s.attachment?.let { put("attachment", it) }
                if (s.blend != Blend.NORMAL) put("blend", s.blend.name.lowercase())
            }
        }
        if (d.ik.isNotEmpty()) root["ik"] = d.ik.map { k ->
            linkedMapOf("name" to k.name, "order" to k.order, "bones" to k.bones, "target" to k.target, "mix" to f(k.mix), "bendPositive" to k.bendPositive)
        }
        root["skins"] = d.skins.map { sk ->
            linkedMapOf("name" to sk.name, "attachments" to sk.attachments.mapValues { (_, m) -> m.mapValues { (_, a) -> writeAttachment(a) } })
        }
        root["animations"] = d.animations.mapValues { (_, a) -> writeAnimation(a) }
        return Json.write(root, if (pretty) 1 else -1)
    }

    private fun weightsFlat(w: List<List<Influence>>) = w.flatMap { v -> listOf(v.size.toDouble()) + v.flatMap { listOf(it.bone.toDouble(), it.x.toDouble(), it.y.toDouble(), it.weight.toDouble()) } }

    private fun writeAttachment(a: Attachment): Map<String, Any?> = when (a) {
        is Attachment.Region -> linkedMapOf<String, Any?>("x" to a.x.toDouble(), "y" to a.y.toDouble(), "rotation" to a.rotation.toDouble(),
            "scaleX" to a.scaleX.toDouble(), "scaleY" to a.scaleY.toDouble(), "width" to a.width.toDouble(), "height" to a.height.toDouble()).apply {
            a.path?.let { put("path", it) }; if (a.color != -1) put("color", colorHex(a.color)) }
        is Attachment.Mesh -> linkedMapOf<String, Any?>("type" to "mesh", "uvs" to a.uvs.map { it.toDouble() }, "triangles" to a.triangles.toList(),
            "vertices" to (a.vertices?.map { it.toDouble() } ?: weightsFlat(a.weights!!)), "hull" to a.hull).apply { a.path?.let { put("path", it) } }
        is Attachment.Clipping -> linkedMapOf<String, Any?>("type" to "clipping", "vertexCount" to (a.vertices?.size?.div(2) ?: a.weights!!.size),
            "vertices" to (a.vertices?.map { it.toDouble() } ?: weightsFlat(a.weights!!))).apply { a.end?.let { put("end", it) } }
        is Attachment.Point -> linkedMapOf("type" to "point", "x" to a.x.toDouble(), "y" to a.y.toDouble(), "rotation" to a.rotation.toDouble())
        is Attachment.Vector -> linkedMapOf<String, Any?>("type" to "shakhbat-vector", "width" to a.width.toDouble(), "cmds" to a.cmds.map { c ->
            when (c) { is PathCmd.M -> listOf("M", c.x, c.y); is PathCmd.L -> listOf("L", c.x, c.y); is PathCmd.C -> listOf("C", c.x1, c.y1, c.x2, c.y2, c.x, c.y); PathCmd.Z -> listOf("Z") }
        }).apply { a.fill?.let { put("fill", colorHex(it)) }; a.stroke?.let { put("stroke", colorHex(it)) }; a.weights?.let { put("weights", weightsFlat(it)) } }
    }

    private fun writeAnimation(a: Animation): Map<String, Any?> {
        val out = linkedMapOf<String, Any?>()
        if (a.bones.isNotEmpty()) out["bones"] = a.bones.groupBy { it.bone }.mapValues { (_, tls) ->
            tls.associate { tl ->
                val kind = tl.prop.name.lowercase()
                kind to tl.keys.mapIndexed { i, k ->
                    linkedMapOf<String, Any?>("time" to k.time.toDouble()).apply {
                        if (tl.prop == Prop.ROTATE) put("value", k.a.toDouble()) else { put("x", k.a.toDouble()); put("y", k.b.toDouble()) }
                        val next = tl.keys.getOrNull(i + 1)
                        when (val c = k.curve) {
                            Curve.Stepped -> put("curve", "stepped")
                            is Curve.Bezier -> if (next != null) {
                                val dt = next.time - k.time
                                fun abs4(v0: Float, v1: Float) = listOf(k.time + c.x1 * dt, v0 + c.y1 * (v1 - v0), k.time + c.x2 * dt, v0 + c.y2 * (v1 - v0)).map { it.toDouble() }
                                put("curve", if (tl.prop == Prop.ROTATE) abs4(k.a, next.a) else abs4(k.a, next.a) + abs4(k.b, next.b))
                            }
                            Curve.Linear -> {}
                            Curve.Clamped -> put("curve", "clamped")
                            is Curve.Tcb -> put("curve", linkedMapOf("type" to "tcb", "t" to c.tension.toDouble(), "c" to c.continuity.toDouble(), "b" to c.bias.toDouble()))
                        }
                    }
                }
            }
        }
        if (a.slots.isNotEmpty()) out["slots"] = a.slots.associate { s ->
            s.slot to linkedMapOf<String, Any?>().apply {
                if (s.attachments.isNotEmpty()) put("attachment", s.attachments.map { linkedMapOf("time" to it.time.toDouble(), "name" to it.name) })
                if (s.colors.isNotEmpty()) put("rgba", s.colors.map { linkedMapOf<String, Any?>("time" to it.time.toDouble(), "color" to colorHex(it.color)).apply { if (it.curve == Curve.Stepped) put("curve", "stepped") } })
            }
        }
        if (a.events.isNotEmpty()) out["events"] = a.events.map { linkedMapOf("time" to it.time.toDouble(), "name" to it.name, "string" to it.text) }
        return out
    }
}
