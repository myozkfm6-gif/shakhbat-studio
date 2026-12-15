package com.shakhbat.dcp

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** صورة بكسلات ARGB (لقطة اللوحة أو معاينة). */
class Raster(val w: Int, val h: Int, val px: IntArray) {
    operator fun get(x: Int, y: Int) = px[y * w + x]
}

/** ملاحظة من الناقد: المنطقة ونوع المشكلة والسبب بالعربي ودرجة الخطورة 0..1. */
data class Issue(val region: String, val kind: String, val ar: String, val score: Float)

data class Review(val issues: List<Issue>, val coverage: Map<String, Float>, val extra: Float, val checkedGroups: Int) {
    val ok get() = issues.isEmpty()
    /** المناطق التي تحتاج تصحيحاً موضعياً. */
    val regions get() = issues.filter { it.region != "*" }.map { it.region }.toSet()
    fun summaryAr(): String = if (ok) "المراجعة: كل المناطق مطابقة للخطة" else "المراجعة: " + issues.joinToString("؛ ") { it.ar }
}

/**
 * الناقد البصري المحلي: يقارن لقطة اللوحة بالخطة بعد كل مرحلة، بدون مزود خارجي.
 *  - اكتمال كل منطقة: هل امتلأت الأماكن التي يجب تلوينها؟
 *  - اللون: هل لون المنطقة قريب من لون الخطة (Color Lock)؟
 *  - الخطوط: هل يوجد حبر على مسارات الضربات؟
 *  - عناصر غير مطلوبة: رسم خارج كل الأماكن المتوقعة (مثل خلفية لم تُطلب).
 * يعمل على شبكة مصغرة (افتراضياً 160 خلية بالعرض) حتى يكون سريعاً على هاتف محدود.
 */
object Critic {
    const val MIN_COVERAGE = 0.82f
    const val MAX_EXTRA = 0.04f
    const val MAX_COLOR_DIST = 70

    fun review(doc: Doc, shot: Raster, paper: Int, upToSeq: Int = Int.MAX_VALUE, grid: Int = 160): Review {
        val gw = grid; val gh = max(1, (grid * doc.height / doc.width.toFloat()).roundToInt())
        val sx = doc.width / gw.toFloat(); val sy = doc.height / gh.toFloat()
        // اللقطة قد تكون بحجم مختلف عن اللوحة: نأخذ عينة بنفس النسبة
        fun shotAt(cx: Int, cy: Int): Int {
            val x = ((cx + 0.5f) * shot.w / gw).toInt().coerceIn(0, shot.w - 1)
            val y = ((cy + 0.5f) * shot.h / gh).toInt().coerceIn(0, shot.h - 1)
            return shot[x, y]
        }
        val painted = BooleanArray(gw * gh) { i -> differs(shotAt(i % gw, i / gw), paper) }
        val expectedAll = BooleanArray(gw * gh)
        val issues = ArrayList<Issue>(); val coverage = LinkedHashMap<String, Float>()
        val hidden = doc.ops.filterIsInstance<Op.SetVisible>().filter { !it.visible && it.seq <= upToSeq }.map { it.key }.toSet()
        val layerOfGroup = doc.ops.filterIsInstance<Op.NewLayer>().associate { it.group to it.key }
        var checked = 0
        // أقنعة التعبئة لكل مجموعة باللون المتوقع لكل خلية، ثم المرئي منها فقط (المجموعات اللاحقة تغطي السابقة)
        val active = doc.groups.filter { layerOfGroup[it.id] !in hidden }
        val fillColor = active.associate { g ->
            val cells = IntArray(gw * gh)
            for (f in doc.opsOf(g.id).filter { it.seq <= upToSeq }.filterIsInstance<Op.Lasso>()) {
                val m = BooleanArray(gw * gh); rasterPoly(f.poly, gw, gh, sx, sy, m)
                val c = if (f.opacity >= 0.95f) f.color else (f.color and 0xFFFFFF) or (0x80 shl 24)
                for (i in m.indices) if (m[i]) cells[i] = c
            }
            g.id to cells
        }
        // خلايا تمر بها خطوط الحبر: لونها أسود لا لون التعبئة، فتُستثنى من فحص اللون
        val inkCells = BooleanArray(gw * gh)
        val strokeColor = HashMap<Int, Int>()
        run {
            var size = 1f; var color = 0xFF000000.toInt()
            for (o in doc.ops) {
                if (o.seq > upToSeq) break
                if (o is Op.Brush) { size = o.size; color = o.color }
                if (o is Op.Stroke) strokeColor[o.seq] = color
                if (o is Op.Stroke && layerOfGroup[o.group] !in hidden) {
                    val r = (size / 2f / minOf(sx, sy) + 1f).toInt()
                    for (p in o.pts) { val cx = (p.x / sx).toInt(); val cy = (p.y / sy).toInt()
                        for (dy in -r..r) for (dx in -r..r) { val xx = cx + dx; val yy = cy + dy; if (xx in 0 until gw && yy in 0 until gh) inkCells[yy * gw + xx] = true } }
                }
            }
        }
        val coveredLater = BooleanArray(gw * gh)
        val visibleFill = HashMap<String, IntArray>()
        // خلايا تغطيها تعبئة مجموعة لاحقة (مثل الشعر فوق حد الراس): خط تحتها مخفي بالرسم الصحيح فما يُحسب ناقص
        val hiddenByLater = HashMap<String, BooleanArray>()
        for (g in active.reversed()) {
            val cells = fillColor.getValue(g.id)
            visibleFill[g.id] = IntArray(gw * gh) { if (cells[it] != 0 && !coveredLater[it]) cells[it] else 0 }
            hiddenByLater[g.id] = coveredLater.copyOf()
            for (i in cells.indices) if (cells[i] != 0) coveredLater[i] = true
        }
        for (g in active) {
            val ops = doc.opsOf(g.id).filter { it.seq <= upToSeq }
            val strokes = ops.filterIsInstance<Op.Stroke>()
            val cells = fillColor.getValue(g.id)
            if (cells.all { it == 0 } && strokes.isEmpty()) continue
            checked++
            for (i in cells.indices) if (cells[i] != 0) expectedAll[i] = true
            for (s in strokes) for (p in s.pts) { val cx = (p.x / sx).toInt(); val cy = (p.y / sy).toInt(); if (cx in 0 until gw && cy in 0 until gh) expectedAll[cy * gw + cx] = true }
            // اكتمال التلوين ولونه: على الخلايا الظاهرة فقط، ولون الخلية مقارن بلون التعبئة المخطط لها
            val vis = visibleFill.getValue(g.id)
            val need = vis.indices.filter { vis[it] != 0 && differs(vis[it], paper) }
            if (need.size >= 4) {
                val got = need.count { painted[it] }
                val cov = got / need.size.toFloat()
                coverage[g.id] = cov
                if (cov < MIN_COVERAGE) issues += Issue(g.region, "coverage", "«${g.label}» ناقصة التلوين (${(cov * 100).roundToInt()}٪)", 1f - cov)
                val sampled = need.filter { painted[it] && !inkCells[it] && (vis[it] ushr 24) >= 0xF0 }
                if (sampled.size >= 4) {
                    val match = sampled.count { dist(shotAt(it % gw, it / gw), vis[it]) <= MAX_COLOR_DIST } / sampled.size.toFloat()
                    if (match < 0.6f) issues += Issue(g.region, "color", "لون «${g.label}» ابتعد عن لون الخطة (${(match * 100).roundToInt()}٪ مطابق)", 1f - match)
                }
            }
            // الخطوط: نسبة نقاط الضربات التي تحتها حبر
            if (strokes.isNotEmpty()) {
                var hit = 0; var all = 0
                val under = hiddenByLater.getValue(g.id)
                for (s in strokes) for (k in s.pts.indices step 4) {
                    val p = s.pts[k]
                    val cx = (p.x / sx).toInt().coerceIn(0, gw - 1); val cy = (p.y / sy).toInt().coerceIn(0, gh - 1)
                    if (under[cy * gw + cx]) continue
                    all++
                    val want = strokeColor[s.seq] ?: 0xFF000000.toInt()
                    if (nearColor(gw, gh, cx, cy) { dist(shotAt(it % gw, it / gw), want) <= 90 }) hit++
                }
                val r = if (all == 0) 1f else hit / all.toFloat()
                if (r < 0.7f) issues += Issue(g.region, "lines", "خطوط «${g.label}» ناقصة (${(r * 100).roundToInt()}٪)", 1f - r)
            }
        }
        // عناصر غير مطلوبة: رسم بعيد عن كل المتوقع (بهامش خليتين)
        val grown = dilate(expectedAll, gw, gh, 2)
        val paintedCount = painted.count { it }
        val extraCount = painted.indices.count { painted[it] && !grown[it] }
        val extra = if (paintedCount == 0) 0f else extraCount / paintedCount.toFloat()
        if (extra > MAX_EXTRA && extraCount > 12) issues += Issue("*", "extra", "يوجد رسم خارج الخطة (${(extra * 100).roundToInt()}٪ من الرسم) — عنصر لم يُطلب", extra)
        val merged = issues.groupBy { it.region to it.kind }.map { (_, v) -> v.maxBy { it.score } }
        return Review(merged, coverage, extra, checked)
    }

    private fun differs(c: Int, paper: Int): Boolean {
        val a = (c ushr 24) and 0xFF
        if (a < 24) return false
        return dist(c or (0xFF shl 24), paper or (0xFF shl 24)) > 24
    }

    fun dist(a: Int, b: Int): Int {
        val dr = ((a shr 16) and 0xFF) - ((b shr 16) and 0xFF); val dg = ((a shr 8) and 0xFF) - ((b shr 8) and 0xFF); val db = (a and 0xFF) - (b and 0xFF)
        return max(abs(dr), max(abs(dg), abs(db)))
    }

    private inline fun nearColor(w: Int, h: Int, x: Int, y: Int, ok: (Int) -> Boolean): Boolean {
        for (dy in -1..1) for (dx in -1..1) { val xx = x + dx; val yy = y + dy; if (xx in 0 until w && yy in 0 until h && ok(yy * w + xx)) return true }
        return false
    }

    private fun near(m: BooleanArray, w: Int, h: Int, x: Int, y: Int): Boolean {
        for (dy in -1..1) for (dx in -1..1) { val xx = x + dx; val yy = y + dy; if (xx in 0 until w && yy in 0 until h && m[yy * w + xx]) return true }
        return false
    }

    private fun dilate(m: BooleanArray, w: Int, h: Int, r: Int): BooleanArray {
        val out = BooleanArray(m.size)
        for (y in 0 until h) for (x in 0 until w) if (m[y * w + x]) for (dy in -r..r) for (dx in -r..r) {
            val xx = x + dx; val yy = y + dy; if (xx in 0 until w && yy in 0 until h) out[yy * w + xx] = true
        }
        return out
    }

    /** تعبئة مضلع على الشبكة (نقطة مركز الخلية داخل المضلع؟ قاعدة الزوجي-الفردي). */
    fun rasterPoly(poly: FloatArray, gw: Int, gh: Int, sx: Float, sy: Float, out: BooleanArray) {
        val n = poly.size / 2; if (n < 3) return
        var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        for (i in 0 until n) { minY = min(minY, poly[i * 2 + 1]); maxY = max(maxY, poly[i * 2 + 1]) }
        val y0 = (minY / sy).toInt().coerceIn(0, gh - 1); val y1 = (maxY / sy).toInt().coerceIn(0, gh - 1)
        val xs = FloatArray(n)
        for (cy in y0..y1) {
            val y = (cy + 0.5f) * sy
            var k = 0
            for (i in 0 until n) {
                val j = (i + 1) % n
                val ay = poly[i * 2 + 1]; val by = poly[j * 2 + 1]
                if ((ay <= y && by > y) || (by <= y && ay > y)) {
                    val ax = poly[i * 2]; val bx = poly[j * 2]
                    xs[k++] = ax + (y - ay) / (by - ay) * (bx - ax)
                }
            }
            java.util.Arrays.sort(xs, 0, k)
            var i = 0
            while (i + 1 < k) {
                val a = ((xs[i] / sx) - 0.5f).toInt().coerceAtLeast(0); val b = ((xs[i + 1] / sx) - 0.5f).toInt().coerceAtMost(gw - 1)
                for (cx in a..b) { val c = (cx + 0.5f) * sx; if (c >= xs[i] && c <= xs[i + 1]) out[cy * gw + cx] = true }
                i += 2
            }
        }
    }
}
