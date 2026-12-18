package com.shakhbat.pixel

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * أدوات استوديو البكسل الـ15 فوق PixelDoc، وكل تعديل ينحفظ كفرق (خلية: قبل/بعد) حتى التراجع والإعادة يشتغلون بدون نسخ اللوحة كلها.
 * كل أداة ترجع المستطيل المتغيّر (dirty) حتى الواجهة تعيد رسم الجزء الي تغيّر بس.
 */
enum class PixelTool(val ar: String) {
    PENCIL("قلم"), ERASER("ممحاة"), BUCKET("دلو"), PICKER("قطارة"), LINE("خط"), RECT("مستطيل"), CIRCLE("دائرة"),
    SELECT("تحديد"), MOVE("نقل"), MIRROR("مرآة"), PALETTE("الألوان"), GRID("الشبكة"), ZOOM("تكبير"), ONION("قشر البصل"), PREVIEW("معاينة")
}

data class Dirty(val x0: Int, val y0: Int, val x1: Int, val y1: Int) {
    fun union(o: Dirty?) = if (o == null) this else Dirty(min(x0, o.x0), min(y0, o.y0), max(x1, o.x1), max(y1, o.y1))
}

class PixelEditor(var doc: PixelDoc) {
    var frame = 0
    var layer = "color"
    var color = 0                 // فهرس باللوحة
    var mirrorX = false
    var mirrorY = false
    var pixelPerfect = true       // يشيل زوايا L بضربة القلم الحرة
    var bucketDiagonal = false
    var selection: Dirty? = null

    private class Change(val frame: Int, val layer: String, val idx: IntArray, val before: IntArray, val after: IntArray)
    private val undo = ArrayDeque<List<Change>>()
    private val redo = ArrayDeque<List<Change>>()
    private var open: MutableMap<Pair<Int, String>, MutableMap<Int, Int>>? = null   // قبل-التعديل لكل خلية داخل ضربة مفتوحة
    private var strokePts = mutableListOf<Pair<Int, Int>>()
    val canUndo get() = undo.isNotEmpty()
    val canRedo get() = redo.isNotEmpty()
    var maxHistory = 200

    // ───────── سجل التعديلات ─────────
    fun begin() { if (open == null) open = linkedMapOf(); strokePts.clear() }
    fun commit(): Boolean {
        val o = open ?: return false; open = null
        val changes = o.mapNotNull { (k, before) ->
            val g = doc.cel(k.first, k.second)
            val idx = before.keys.filter { g.c[it] != before[it] }.toIntArray()
            if (idx.isEmpty()) null else Change(k.first, k.second, idx, IntArray(idx.size) { before[idx[it]]!! }, IntArray(idx.size) { g.c[idx[it]] })
        }
        if (changes.isEmpty()) return false
        undo.addLast(changes); redo.clear()
        while (undo.size > maxHistory) undo.removeFirst()
        return true
    }
    fun undo(): Boolean { val c = undo.removeLastOrNull() ?: return false; c.forEach { ch -> val g = doc.cel(ch.frame, ch.layer); ch.idx.forEachIndexed { i, p -> g.c[p] = ch.before[i] } }; redo.addLast(c); return true }
    fun redo(): Boolean { val c = redo.removeLastOrNull() ?: return false; c.forEach { ch -> val g = doc.cel(ch.frame, ch.layer); ch.idx.forEachIndexed { i, p -> g.c[p] = ch.after[i] } }; undo.addLast(c); return true }

    private fun layerLocked(name: String = layer) = doc.layers.firstOrNull { it.name == name }?.locked == true

    /** يكتب خلية (ويا المرآة) ويسجل قيمتها القديمة. يرجع false إذا الطبقة مقفولة. */
    fun put(x: Int, y: Int, v: Int, l: String = layer, f: Int = frame): Dirty? {
        if (layerLocked(l)) return null
        val g = doc.cel(f, l)
        var d: Dirty? = null
        val xs = if (mirrorX) setOf(x, doc.w - 1 - x) else setOf(x)
        val ys = if (mirrorY) setOf(y, doc.h - 1 - y) else setOf(y)
        val autoOpen = open == null
        if (autoOpen) begin()
        val rec = open!!.getOrPut(f to l) { linkedMapOf() }
        for (xx in xs) for (yy in ys) {
            if (!g.inside(xx, yy)) continue
            val p = yy * g.w + xx
            if (selection?.let { xx < it.x0 || yy < it.y0 || xx > it.x1 || yy > it.y1 } == true) continue
            rec.putIfAbsent(p, g.c[p]); g.c[p] = v
            d = Dirty(xx, yy, xx, yy).union(d)
        }
        if (autoOpen) commit()
        return d
    }

    // ───────── الأدوات ─────────
    /** ضربة قلم/ممحاة حرة: نقطة نقطة، مع Pixel-perfect (يشيل زاوية L الزايدة). */
    fun strokeTo(x: Int, y: Int, erase: Boolean = false): Dirty? {
        val v = if (erase) -1 else color
        val last = strokePts.lastOrNull()
        var d: Dirty? = null
        val pts = if (last == null) listOf(x to y) else PixelGeom.line(last.first, last.second, x, y).drop(1)
        for (p in pts) {
            d = put(p.first, p.second, v)?.union(d) ?: d
            strokePts.add(p)
            if (pixelPerfect && !erase && strokePts.size >= 3) {
                val (a, b, c) = strokePts.takeLast(3)
                // b زاوية زايدة إذا a وc متجاورين قطرياً و b يشارك كل واحد منهم محور
                if (abs(a.first - c.first) == 1 && abs(a.second - c.second) == 1 && (b.first == a.first || b.second == a.second) && (b.first == c.first || b.second == c.second)) {
                    val restore = open?.get(frame to layer)?.get(b.second * doc.w + b.first) ?: -1
                    d = put(b.first, b.second, restore)?.union(d) ?: d
                    strokePts.removeAt(strokePts.size - 2)
                }
            }
        }
        return d
    }

    fun pencil(x: Int, y: Int) = put(x, y, color)
    fun erase(x: Int, y: Int) = put(x, y, -1)
    fun pick(x: Int, y: Int): Int? {
        // القطارة تاخذ اللون الظاهر من أعلى طبقة مرئية
        val f = doc.frames.getOrNull(frame) ?: return null
        for (l in doc.layers.asReversed()) if (l.visible) { val v = f.cels[l.name]?.get(x, y) ?: -1; if (v >= 0) { color = v; return v } }
        return null
    }

    fun line(x0: Int, y0: Int, x1: Int, y1: Int) = cells(PixelGeom.line(x0, y0, x1, y1), color)
    fun rect(x0: Int, y0: Int, x1: Int, y1: Int, fill: Boolean = false) = cells(PixelGeom.rect(x0, y0, x1, y1, fill), color)
    fun ellipse(x0: Int, y0: Int, x1: Int, y1: Int, fill: Boolean = false) = cells(PixelGeom.ellipse(x0, y0, x1, y1, fill), color)

    fun bucket(x: Int, y: Int): Dirty? {
        val g = doc.cel(frame, layer)
        if (!g.inside(x, y) || g[x, y] == color) return null
        return cells(PixelGeom.flood(g, x, y, bucketDiagonal), color)
    }

    fun cells(pts: Collection<Pair<Int, Int>>, v: Int): Dirty? {
        if (pts.isEmpty()) return null
        val auto = open == null; if (auto) begin()
        var d: Dirty? = null
        for ((x, y) in pts) d = put(x, y, v)?.union(d) ?: d
        if (auto) commit()
        return d
    }

    /** ينقل محتوى التحديد (أو الطبقة كلها) بإزاحة dx,dy. */
    fun move(dx: Int, dy: Int): Dirty? {
        if (layerLocked()) return null
        val g = doc.cel(frame, layer)
        val s = selection ?: Dirty(0, 0, doc.w - 1, doc.h - 1)
        val buf = mutableListOf<Triple<Int, Int, Int>>()
        for (y in s.y0..s.y1) for (x in s.x0..s.x1) { val v = g[x, y]; if (v >= 0) buf.add(Triple(x, y, v)) }
        val sel = selection; selection = null
        begin()
        buf.forEach { (x, y, _) -> put(x, y, -1) }
        buf.forEach { (x, y, v) -> put(x + dx, y + dy, v) }
        commit()
        selection = sel?.let { Dirty(it.x0 + dx, it.y0 + dy, it.x1 + dx, it.y1 + dy) }
        return Dirty(s.x0 + min(0, dx), s.y0 + min(0, dy), s.x1 + max(0, dx), s.y1 + max(0, dy))
    }

    /** يقلب محتوى الطبقة (أو التحديد) أفقياً/عمودياً. */
    fun flip(horizontal: Boolean = true): Dirty? {
        if (layerLocked()) return null
        val g = doc.cel(frame, layer)
        val s = selection ?: Dirty(0, 0, doc.w - 1, doc.h - 1)
        val src = g.copy()
        val sel = selection; selection = null
        begin()
        for (y in s.y0..s.y1) for (x in s.x0..s.x1) {
            val sx = if (horizontal) s.x0 + s.x1 - x else x; val sy = if (horizontal) y else s.y0 + s.y1 - y
            put(x, y, src[sx, sy])
        }
        commit(); selection = sel
        return s
    }

    // ───────── اللوحة والطبقات والإطارات ─────────
    fun addColor(rgb: Int): Int { color = doc.colorIndex(rgb); return color }
    fun lockColor(i: Int, lock: Boolean = true) { if (lock) doc.lockedColors.add(i) else doc.lockedColors.remove(i) }
    /** تغيير لون باللوحة يغيّر كل خلاياه؛ اللون المقفول ما يتغير. */
    fun setPaletteColor(i: Int, rgb: Int): Boolean { if (i in doc.lockedColors || i !in doc.palette.indices) return false; doc.palette[i] = rgb and 0xFFFFFF; return true }

    fun newFrame(copy: Boolean = true): Int { frame = if (copy) doc.duplicateFrame(frame) else { val n = doc.newFrame(); n }; undo.clear(); redo.clear(); return frame }
    fun deleteFrame() { doc.deleteFrame(frame); frame = frame.coerceAtMost(doc.frames.size - 1); undo.clear(); redo.clear() }
    fun moveFrame(to: Int) { doc.moveFrame(frame, to); frame = to.coerceIn(0, doc.frames.size - 1); undo.clear(); redo.clear() }

    /**
     * صورة العرض ويا قشر البصل: الإطار السابق أحمر شفاف والتالي أزرق شفاف تحت الإطار الحالي.
     */
    fun renderWithOnion(onionPrev: Int = 1, onionNext: Int = 0, alpha: Int = 70): IntArray {
        val cur = doc.flat(frame)
        if (onionPrev + onionNext == 0) return cur
        val out = IntArray(cur.size)
        fun tint(f: Int, rgb: Int, a: Int) { val img = doc.flat(f); for (i in img.indices) if (img[i] ushr 24 != 0 && out[i] == 0) out[i] = (a shl 24) or rgb }
        for (k in 1..onionPrev) { val f = if (doc.loop) (frame - k).mod(doc.frames.size) else frame - k; if (f in doc.frames.indices && f != frame) tint(f, 0xE04040, alpha / k) }
        for (k in 1..onionNext) { val f = if (doc.loop) (frame + k).mod(doc.frames.size) else frame + k; if (f in doc.frames.indices && f != frame) tint(f, 0x4060E0, alpha / k) }
        for (i in cur.indices) if (cur[i] ushr 24 != 0) out[i] = cur[i]
        return out
    }
}

object PixelGeom {
    fun line(x0i: Int, y0i: Int, x1: Int, y1: Int): List<Pair<Int, Int>> {
        var x0 = x0i; var y0 = y0i
        val dx = abs(x1 - x0); val dy = -abs(y1 - y0)
        val sx = if (x0 < x1) 1 else -1; val sy = if (y0 < y1) 1 else -1
        var err = dx + dy; val out = mutableListOf<Pair<Int, Int>>()
        while (true) {
            out.add(x0 to y0)
            if (x0 == x1 && y0 == y1) return out
            val e2 = 2 * err
            if (e2 >= dy) { err += dy; x0 += sx }
            if (e2 <= dx) { err += dx; y0 += sy }
        }
    }

    fun rect(x0: Int, y0: Int, x1: Int, y1: Int, fill: Boolean): List<Pair<Int, Int>> {
        val (ax, bx) = min(x0, x1) to max(x0, x1); val (ay, by) = min(y0, y1) to max(y0, y1)
        val out = mutableListOf<Pair<Int, Int>>()
        for (y in ay..by) for (x in ax..bx) if (fill || x == ax || x == bx || y == ay || y == by) out.add(x to y)
        return out
    }

    /** بيضوي داخل المستطيل بفحص مركز الخلية — نفس طريقة الخادم حتى النتيجة تتطابق. */
    fun ellipse(x0: Int, y0: Int, x1: Int, y1: Int, fill: Boolean): List<Pair<Int, Int>> {
        val (ax, bx) = min(x0, x1) to max(x0, x1); val (ay, by) = min(y0, y1) to max(y0, y1)
        val cx = (ax + bx + 1) / 2.0; val cy = (ay + by + 1) / 2.0
        val rx = (bx - ax + 1) / 2.0; val ry = (by - ay + 1) / 2.0
        fun inside(x: Int, y: Int): Boolean { val nx = (x + 0.5 - cx) / rx; val ny = (y + 0.5 - cy) / ry; return nx * nx + ny * ny <= 1.0 }
        val out = mutableListOf<Pair<Int, Int>>()
        for (y in ay..by) for (x in ax..bx) if (inside(x, y)) {
            if (fill || !inside(x - 1, y) || !inside(x + 1, y) || !inside(x, y - 1) || !inside(x, y + 1)) out.add(x to y)
        }
        return out
    }

    fun flood(g: Grid, x: Int, y: Int, diagonal: Boolean): List<Pair<Int, Int>> {
        val target = g[x, y]; val seen = BooleanArray(g.w * g.h); val out = mutableListOf<Pair<Int, Int>>()
        val st = ArrayDeque<Int>(); st.add(y * g.w + x)
        val nb = if (diagonal) listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1, -1 to -1, 1 to 1, -1 to 1, 1 to -1) else listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
        while (st.isNotEmpty()) {
            val p = st.removeLast(); if (seen[p]) continue; seen[p] = true
            val px = p % g.w; val py = p / g.w
            if (g.c[p] != target) continue
            out.add(px to py)
            for ((dx, dy) in nb) { val nx = px + dx; val ny = py + dy; if (g.inside(nx, ny) && !seen[ny * g.w + nx]) st.add(ny * g.w + nx) }
        }
        return out
    }
}
