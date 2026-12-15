package com.shakhbat.rig

/**
 * قارئ ملف الأطلس (.atlas) الشائع: صفحات صور ومناطق مسماة. يدعم bounds/xy/size و offsets/orig و rotate.
 * يستعمله الاستيراد لربط مرفقات الصور بمناطقها في صفحة PNG دون تسطيح.
 */
data class AtlasRegion(val name: String, val page: String, val x: Int, val y: Int, val w: Int, val h: Int, val rotate: Int,
                       val offX: Int, val offY: Int, val origW: Int, val origH: Int)

data class Atlas(val pages: List<String>, val regions: Map<String, AtlasRegion>) {
    companion object {
        fun parse(text: String): Atlas {
            val pages = mutableListOf<String>(); val regions = linkedMapOf<String, AtlasRegion>()
            var page: String? = null
            var cur: MutableMap<String, String>? = null; var curName: String? = null
            fun flush() {
                val n = curName ?: return; val m = cur ?: return; val p = page ?: return
                fun ints(k: String) = m[k]?.split(',')?.map { it.trim().toIntOrNull() ?: 0 }
                val b = ints("bounds") ?: (ints("xy").orEmpty() + ints("size").orEmpty())
                if (b.size < 4) return
                val off = ints("offsets") ?: (ints("offset").orEmpty() + ints("orig").orEmpty()).takeIf { it.size == 4 }
                val rot = when (val r = m["rotate"]?.trim()) { null, "false" -> 0; "true" -> 90; else -> r.toIntOrNull() ?: 0 }
                regions[n] = AtlasRegion(n, p, b[0], b[1], b[2], b[3], rot, off?.getOrNull(0) ?: 0, off?.getOrNull(1) ?: 0, off?.getOrNull(2) ?: b[2], off?.getOrNull(3) ?: b[3])
                curName = null; cur = null
            }
            val lines = text.lines()
            var i = 0
            while (i < lines.size) {
                val raw = lines[i]; val line = raw.trim(); i++
                if (line.isEmpty()) { flush(); page = null; continue }
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val k = line.substring(0, colon).trim(); val v = line.substring(colon + 1).trim()
                    if (cur != null) cur!![k] = v
                    continue
                }
                if (page == null) { flush(); page = line; pages += line; continue }
                flush(); curName = line; cur = linkedMapOf()
            }
            flush()
            return Atlas(pages, regions)
        }
    }
}
