package com.shakhbat.scene

import kotlin.math.abs

/**
 * لغة صغيرة لكتابة المشاهد كقصة: كل شخصية عندها «مؤشر وقت» يمشي وياها خطوة بخطوة،
 * فتُكتب الأحداث بالترتيب (يمشي، يزلگ، يدوخ...) والأوقات تنحسب تلقائياً، والأغراض والأصوات تنربط بنفس الأوقات.
 * الناتج [SceneProject] عادي (JSON) يتعدّل من الاستوديو.
 */
class SceneB(val id: String, val title: String, val description: String, val set: String, var length: Float, var seconds: Float) {
    val H = 720f
    val actors = LinkedHashMap<String, ActB>()
    val items = ArrayList<ItemB>()
    val sounds = ArrayList<String>()
    var sky = mutableListOf(SkyKey(0f, "day"))
    var weather = "none"
    var camera = "fixed:0"
    var noText = false
    private var itemSeq = 0

    fun actor(id: String, who: String, x: Float, size: Float = 0.3f, facing: Int = 1, view: String = "three_q", props: List<String> = emptyList(), sky: Boolean = false, y: Float = 0f, propColor: Int = 0xFFE8504A.toInt()) =
        ActB(this, id, who, x, y, size, facing, view, props, sky, propColor).also { actors[id] = it }

    fun item(kind: String, color: Int = 0xFFE8504A.toInt(), size: Float = 40f, front: Boolean = true) = ItemB("i${itemSeq++}_$kind", kind, color, size, front).also { items += it }

    /** ضربة صوت بلحظة. */
    fun hit(t: Float, name: String) { if (t >= 0f) sounds += "$name@${"%.2f".format(java.util.Locale.US, t)}" }
    /** صوت جو من وقت لوقت. */
    fun bed(name: String, a: Float, b: Float) { sounds += "$name@${"%.2f".format(java.util.Locale.US, a)}-${"%.2f".format(java.util.Locale.US, b)}" }

    /** يوحّد مؤشر الوقت لعدة شخصيات (ينتظرون بعض). */
    fun sync(vararg a: ActB): Float { val m = a.maxOf { it.t }; a.forEach { it.t = m }; return m }
    fun syncAll(): Float = sync(*actors.values.toTypedArray())

    /** نجوم دوخة فوق راس شخصية. */
    fun stars(a: ActB, at: Float, dur: Float = 2.2f) { item("stars", size = 26f).apply { key(at, a.x, a.h * 1.02f); hideAt(at + dur) } }
    /** نجمة ضربة بمكان. */
    fun burst(x: Float, y: Float, at: Float, dur: Float = 0.35f, size: Float = 50f) { item("burst", size = size).apply { key(at, x, y, scale = 0.5f); key(at + 0.12f, x, y, scale = 1.1f); hideAt(at + dur) } }
    /** غبار ركض. */
    fun dust(x: Float, at: Float, dur: Float = 0.6f) { item("dust", size = 30f, front = false).apply { key(at, x, 0f, scale = 0.6f); key(at + dur, x, 8f, scale = 1.3f); hideAt(at + dur) } }

    fun build(): SceneProject {
        val end = actors.values.maxOfOrNull { it.t } ?: 0f
        if (end > seconds) seconds = end + 0.5f
        // المكان لازم يكفي لأبعد نقطة توصلها الشخصيات أو الأغراض
        val far = maxOf(actors.values.maxOfOrNull { it.maxX } ?: 0f, items.maxOfOrNull { i -> i.keys.maxOfOrNull { it.x } ?: 0f } ?: 0f)
        if (far + 900f > length) length = far + 900f
        return SceneProject(id = id, title = title, description = description, seconds = seconds, set = set, length = length, sky = sky, weather = weather, camera = camera,
            sounds = sounds.toList(), actors = actors.values.map { it.toActor() }, items = items.map { it.toItem() }, noText = noText)
    }
}

class ItemB(val id: String, val kind: String, val color: Int, val size: Float, val front: Boolean) {
    val keys = ArrayList<IKey>()
    fun key(at: Float, x: Float, y: Float = 0f, rot: Float = 0f, scale: Float = 1f, ease: String = "smooth") = apply { keys += IKey(at, x, y, rot, scale, true, ease) }
    fun hideAt(at: Float) = apply { val l = keys.lastOrNull(); keys += IKey(at, l?.x ?: 0f, l?.y ?: 0f, l?.rot ?: 0f, l?.scale ?: 1f, false) }
    fun toItem() = SItem(id, kind, color, size, keys.sortedBy { it.at }, front)
}

class ActB(val s: SceneB, val id: String, val who: String, x0: Float, y0: Float, val size: Float, val facing: Int, val view: String, val props: List<String>, val sky: Boolean, val propColor: Int) {
    var t = 0f
    var x = x0; private set(v) { field = v; if (v > maxX) maxX = v }
    var maxX = x0; private set
    var y = y0; private set
    val x0 = x0; val y0 = y0
    /** ارتفاع الشخصية على الشاشة بالبكسل. */
    val h get() = s.H * size
    private val acts = ArrayList<SAction>()
    private fun a(type: String, dur: Float = 0f, x: Float = 0f, y: Float = 0f, n: Int = 1, name: String = "") { acts += SAction(type, t, dur, x, y, n, name) }

    fun wait(d: Float) = apply { t += d }
    fun at(time: Float) = apply { if (time > t) t = time }
    fun walk(tx: Float, speed: Float = 150f) = apply { val d = (abs(tx - x) / speed).coerceAtLeast(0.5f); a("walk", d, tx); t += d; x = tx }
    fun run(tx: Float, speed: Float = 420f) = apply { val d = (abs(tx - x) / speed).coerceAtLeast(0.4f); a("run", d, tx); t += d; x = tx }
    fun sneak(tx: Float, speed: Float = 70f) = apply { val d = (abs(tx - x) / speed).coerceAtLeast(0.8f); a("sneak", d, tx); t += d; x = tx }
    fun jump(n: Int = 1, tx: Float = x) = apply { a("jump", x = tx, n = n); t += 1.14f * n + 0.05f; x = tx }
    fun fall(lie: Float = 1.2f) = apply { a("fall", lie); t += 0.55f + lie + 0.5f }
    fun slip(lie: Float = 1.2f) = apply { a("slip", lie); t += 0.9f + lie + 0.05f }
    fun spin(n: Int = 2, d: Float = 0.5f * n) = apply { a("spin", d, n = n); t += d + 0.02f }
    fun flat(d: Float = 1.2f) = apply { a("flat", d); t += d + 0.45f }
    fun bounce(n: Int = 3) = apply { a("bounce", n = n); t += n * 0.45f + 0.15f }
    fun stretch(d: Float = 0.9f) = apply { a("stretch", d); t += d }
    fun tremble(d: Float = 1.2f) = apply { a("tremble", d); t += d + 0.05f }
    fun hide(d: Float = 0.3f) = apply { a("hide", d); t += d }
    fun appear(d: Float = 0.35f) = apply { a("appear", d); t += d }
    fun sit() = apply { a("sit"); t += 0.65f }
    fun stand() = apply { a("stand"); t += 0.55f }
    fun nod(n: Int = 2) = apply { a("nod", n = n); t += 0.5f * n + 0.2f }
    fun no(n: Int = 2) = apply { a("shake_head", n = n); t += 0.5f * n + 0.2f }
    fun move(tx: Float, ty: Float, d: Float) = apply { a("move", d, tx, ty); t += d; x = tx; y = ty }
    fun fly(tx: Float, ty: Float, d: Float) = apply { a("fly", d, tx, ty); t += d; x = tx; y = ty }
    fun idle(d: Float) = apply { a("idle", d); t += d }
    // أفعال موازية (ما تحرك المؤشر)
    fun wave(n: Int = 2) = apply { a("wave", n = n) }
    fun expr(name: String) = apply { a("expr", name = name) }
    fun dizzy(d: Float = 2f) = apply { a("dizzy", d) }
    fun shiver(d: Float = 1f) = apply { a("shiver", d) }
    fun talk(d: Float = 1f) = apply { a("talk", d) }
    fun look(dir: Int, up: Float = 0f) = apply { a("look", x = dir.toFloat(), y = up) }
    fun face(dir: Int) = apply { a("face", n = dir) }
    fun drink(n: Int = 1) = apply { a("drink", n = n) }

    fun toActor() = SActor(id, who, x0, y0, size, facing, view, props, sky, propColor, acts.toList())
}
