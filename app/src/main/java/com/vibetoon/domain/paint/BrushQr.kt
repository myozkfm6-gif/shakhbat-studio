package com.vibetoon.domain.paint

import com.vibetoon.domain.project.MiniJson
import com.vibetoon.domain.qr.Base45
import com.vibetoon.domain.qr.QrCode

/**
 * 0.4.0: обмен кистью через QR-код (как в ibisPaint). В QR - компактный JSON одной кисти: только параметры, отличные
 * от значений по умолчанию, без цвета. JSON сжимается (Deflate) и кодируется Base45 - буквенно-цифровой режим QR,
 * самый плотный для таких данных. Строка начинается с [PREFIX], чтобы чужой QR не принимался за кисть.
 *
 * Ёмкость: версия 40 с коррекцией M - [CAPACITY] символов (~2,2 КБ сжатых данных, обычно 6–10 КБ JSON). Коррекция M
 * держит до 15 % повреждений (блик на экране, неровное фото).
 *
 * Текстуры (PNG кончика и узора): маленькие кладутся в QR целиком, если помещаются; остальные - только ссылкой:
 * id текстуры (это и контрольная сумма - хеш её содержимого), роль и размер. При импорте ссылка находит текстуру среди
 * своих кистей; если её нет - кисть импортируется без этой текстуры (ничего не падает и не теряется молча), а
 * сообщение просит загрузить пакет .vtbrush с текстурой.
 */
object BrushQr {
    const val PREFIX = "VTB1:"
    const val FORMAT = "vtqr"
    const val VERSION = 1
    val ECC = QrCode.Ecc.M
    /** Сколько символов помещается в самый большой QR (версия 40, коррекция M). */
    val CAPACITY: Int = QrCode.alphanumericCapacity(QrCode.MAX_VERSION, ECC)
    /** Распакованный JSON больше этого - не кисть (защита от «бомбы» сжатия). */
    const val MAX_INFLATED = 256 * 1024

    enum class Role { TIP, PATTERN }

    /** Текстура кисти в QR: [embedded] - PNG внутри QR, иначе только ссылка (id = хеш содержимого). */
    data class TexRef(val id: String, val role: Role, val w: Int, val h: Int, val embedded: Boolean)

    /** [reducedSide] - 0.4.8: текстуры в QR уменьшены до этой длинной стороны, чтобы поместиться (0 - как есть). */
    class Encoded(val text: String, val textures: List<TexRef>, val reducedSide: Int = 0) {
        val chars: Int get() = text.length
        val version: Int get() = QrCode.versionFor(text, ECC) ?: QrCode.MAX_VERSION
        /** Текстуры, которых в QR нет (только ссылка): получатель без них увидит кисть без текстуры. */
        val referencedOnly: List<TexRef> get() = textures.filter { !it.embedded }
        fun qr(): QrCode = QrCode.encodeText(text, ECC)
    }

    enum class QrError(val ru: String) {
        NOT_BRUSH("Это не QR-код кисти VibeToon"),
        DAMAGED("QR-код кисти повреждён: отсканируйте ещё раз"),
        NEWER_VERSION("QR-код из более новой версии VibeToon: обновите приложение"),
        NO_CODE("На картинке не найден QR-код: снимите его крупнее и ровнее")
    }

    class QrImport(val result: BrushExchange.BrushImport?, val missingTextures: List<TexRef>, val error: QrError?) {
        val ok: Boolean get() = error == null && result?.ok == true
    }

    // ---------------------------------------------------------------- экспорт

    /** Параметры без значений по умолчанию (импорт подставит их сам). */
    fun compactParams(p: BrushParams): Map<String, Any?> {
        val full = BrushExchange.paramsToMap(p)
        val def = BrushExchange.paramsToMap(BrushParams())
        val out = linkedMapOf<String, Any?>()
        for ((k, v) in full) if (k == "ext" || def[k] != v) out[k] = shortNumbers(v)
        return out
    }

    /**
     * Числа короче: параметры кисти - Float, поэтому достаточно кратчайшей записи Float («0.22», а не
     * «0.2199999988079071»), целые - без «.0». Значение при чтении то же самое (toFloat даёт тот же Float).
     */
    internal fun shortNumbers(v: Any?): Any? = when (v) {
        is Double -> { val f = v.toFloat(); if (f.isFinite() && f == kotlin.math.floor(f) && kotlin.math.abs(f) < 1e9f) f.toLong() else f.toString().toDouble() }
        is Float -> shortNumbers(v.toDouble())
        is Map<*, *> -> LinkedHashMap<Any?, Any?>().also { m -> for ((k, x) in v) m[k] = shortNumbers(x) }
        is List<*> -> v.map { shortNumbers(it) }
        else -> v
    }

    fun refs(p: BrushParams, textures: Map<String, BrushTexture>): List<TexRef> = listOfNotNull(
        p.ext.tipId?.let { id -> TexRef(id, Role.TIP, textures[id]?.w ?: 0, textures[id]?.h ?: 0, false) },
        p.ext.patternId?.takeIf { it != p.ext.tipId }?.let { id -> TexRef(id, Role.PATTERN, textures[id]?.w ?: 0, textures[id]?.h ?: 0, false) }
    )

    private fun payload(preset: BrushPreset, refs: List<TexRef>, embed: Map<String, BrushTexture>, builtins: Map<String, String> = emptyMap()): String {
        val root = linkedMapOf<String, Any?>(
            "f" to FORMAT, "v" to VERSION,
            "t" to BrushExchange.cleanTitle(preset.title, "Своя кисть"),
            "p" to compactParams(PressureOpacity.carry(preset.params, preset.id))   // 0.8.23: копия маркера остаётся маркером
        )
        if (refs.isNotEmpty()) root["x"] = refs.map { r -> linkedMapOf<String, Any?>("id" to r.id, "r" to r.role.name.lowercase(), "w" to r.w, "h" to r.h) }
        if (embed.isNotEmpty()) root["tx"] = linkedMapOf<String, Any?>().also { m -> embed.keys.sorted().forEach { id -> m[id] = BrushTextures.toBase64(embed.getValue(id)) } }
        if (builtins.isNotEmpty()) root[BUILTIN_KEY] = LinkedHashMap<String, Any?>(builtins)
        return MiniJson.stringify(root, pretty = false)
    }

    fun pack(json: String): String = PREFIX + Base45.encode(deflate(json.encodeToByteArray()))

    /** 0.4.8: стороны, до которых уменьшаются текстуры, если в исходном размере они не помещаются в QR. */
    val REDUCED_SIDES = intArrayOf(128, 96, 64, 48, 32, 24, 16)

    /**
     * QR-строка кисти. Сначала - со всеми известными текстурами внутри. 0.4.8: не помещаются - текстуры уменьшаются
     * ([REDUCED_SIDES], узор сохраняет масштаб на холсте: patternScale растёт во столько же раз), и только если не
     * помещается даже 16 px - часть текстур идёт ссылкой (сначала кладутся меньшие), затем - только ссылки.
     * Раньше крупная текстура сразу уходила ссылкой: на другом устройстве (телефон -> планшет) её не было, и кисть
     * рисовала простым круглым штампом. null - не помещается даже без текстур (не бывает у обычных кистей).
     */
    fun encode(preset: BrushPreset, userTextures: Map<String, BrushTexture>, capacity: Int = CAPACITY): Encoded? {
        // 0.8.18: встроенный кончик идёт картинкой, как свой (на устройстве со старой версией его нет)
        val textures = BuiltinBrushTextures.withBuiltins(userTextures, listOf(preset.params.ext.tipId, preset.params.ext.patternId))
        val refs = refs(preset.params, textures)
        val known = refs.mapNotNull { r -> textures[r.id]?.let { r.id to it } }.sortedBy { it.second.gray.size }
        if (known.isNotEmpty()) {
            val all = known.toMap()
            val text = pack(payload(preset, refs, all))
            if (text.length <= capacity) return Encoded(text, refs.map { it.copy(embedded = it.id in all) })
            for (side in REDUCED_SIDES) reduced(preset, all, side)?.let { (p2, tex2) ->
                val refs2 = refs(p2.params, tex2)
                val text2 = pack(payload(p2, refs2, tex2.filterKeys { k -> refs2.any { it.id == k } }, builtinOrigins(preset.params.ext, p2.params.ext)))
                if (text2.length <= capacity) return Encoded(text2, refs2.map { it.copy(embedded = it.id in tex2) }, side)
            }
        }
        // от «все внутри» до «ни одной»: меньшие текстуры кладутся первыми
        for (n in known.size - 1 downTo 0) {
            val embed = known.take(n).toMap()
            val text = pack(payload(preset, refs, embed))
            if (text.length <= capacity) return Encoded(text, refs.map { it.copy(embedded = it.id in embed) })
        }
        return if (known.isEmpty()) pack(payload(preset, refs, emptyMap())).takeIf { it.length <= capacity }?.let { Encoded(it, refs) } else null
    }

    /**
     * Кисть с текстурами, уменьшенными до [side] по длинной стороне: ссылки кончика и узора - на новые id (хеш нового
     * содержимого), масштаб узора увеличен на столько же (узор на холсте того же размера). null - уменьшать нечего.
     */
    internal fun reduced(preset: BrushPreset, textures: Map<String, BrushTexture>, side: Int): Pair<BrushPreset, Map<String, BrushTexture>>? {
        if (textures.values.none { maxOf(it.w, it.h) > side }) return null
        val map = HashMap<String, BrushTexture>()
        val ids = HashMap<String, String>()
        for ((id, t) in textures) { val r = BrushTextures.resample(t, side); map[r.id] = r; ids[id] = r.id }
        val e = preset.params.ext
        // узор, привязанный к холсту (CANVAS, не DUAL), считается в пикселях текстуры - масштаб растёт во столько раз,
        // во сколько уменьшилась текстура; узор по штампу (DAB, DUAL) тянется по штампу и масштаб не меняет
        val pat = e.patternId?.let { textures[it] }
        val small = e.patternId?.let { ids[it] }?.let { map[it] }
        val canvasPattern = e.patternMode == PatternMode.CANVAS && e.type != BrushType.DUAL
        val patK = if (pat != null && small != null && canvasPattern) maxOf(pat.w, pat.h).toFloat() / maxOf(1, maxOf(small.w, small.h)) else 1f
        val ext = e.copy(tipId = e.tipId?.let { ids[it] ?: it }, patternId = e.patternId?.let { ids[it] ?: it },
            patternScale = (e.patternScale * patK).coerceIn(0.1f, 10f))
        return preset.copy(params = preset.params.copy(ext = ext)) to map
    }

    /**
     * 0.8.19: ключ «уменьшенная картинка -> встроенный кончик/узор». Встроенный кончик 128 px не помещается в QR целиком
     * и уходит уменьшенной копией с новым id - после сканирования кисть получала свою текстуру хуже качеством вместо
     * встроенной (гуашь, уголь, хайлайтер). Версия 0.8.19+ по этому ключу берёт встроенную текстуру в полном размере;
     * старые версии ключ не читают и рисуют уменьшенной копией, как раньше.
     */
    const val BUILTIN_KEY = "bt"

    internal fun builtinOrigins(src: BrushExtras, reduced: BrushExtras): Map<String, String> {
        val m = LinkedHashMap<String, String>()
        val tip = src.tipId; val rTip = reduced.tipId
        if (tip != null && rTip != null && rTip != tip && BuiltinBrushTextures.isBuiltin(tip)) m[rTip] = tip
        val pat = src.patternId; val rPat = reduced.patternId
        if (pat != null && rPat != null && rPat != pat && BuiltinBrushTextures.isBuiltin(pat)) m[rPat] = pat
        return m
    }

    // ---------------------------------------------------------------- импорт

    /** JSON из строки QR: «VTB1:» + Base45(Deflate(JSON)) или сам JSON (файл кистей, вставленный в QR текстом). */
    fun unpack(text: String): String? {
        val t = text.trim().trimStart('\uFEFF')
        if (t.startsWith(PREFIX)) {
            val raw = Base45.decode(t.substring(PREFIX.length)) ?: return null
            return inflate(raw, MAX_INFLATED)?.decodeToString()
        }
        return if (t.startsWith("{")) t else null
    }

    /**
     * Строка из QR -> кисть. [localTextures] - текстуры своих кистей на этом устройстве (по id-хешу находят ссылки).
     * Кисть всегда получает новый id (существующие не затираются).
     */
    fun decode(text: String, existingIds: Set<String>, localTextures: Map<String, BrushTexture>): QrImport {
        val t = text.trim()
        if (t.isEmpty()) return QrImport(null, emptyList(), QrError.NO_CODE)
        if (!t.startsWith(PREFIX) && !t.startsWith("{")) return QrImport(null, emptyList(), QrError.NOT_BRUSH)
        val json = unpack(t) ?: return QrImport(null, emptyList(), QrError.DAMAGED)
        val root = runCatching { MiniJson.parse(json) }.getOrNull() as? Map<*, *> ?: return QrImport(null, emptyList(), QrError.DAMAGED)
        // целый файл кистей (формат vibetoon-brushes) в QR - разбирается как файл
        if (root["format"] == BrushExchange.FORMAT) {
            val r = BrushExchange.decodeParsed(root, existingIds, emptyMap())
            return QrImport(r, emptyList(), null)
        }
        if (root["f"] != FORMAT) return QrImport(null, emptyList(), QrError.NOT_BRUSH)
        if (((root["v"] as? Number)?.toInt() ?: 0) > VERSION) return QrImport(null, emptyList(), QrError.NEWER_VERSION)
        val rawParams = (root["p"] as? Map<*, *>) ?: return QrImport(null, emptyList(), QrError.DAMAGED)
        // 0.8.19: уменьшенная копия встроенного кончика/узора -> сам встроенный (полный размер, тот же id, что у пресета)
        val origins = (root[BUILTIN_KEY] as? Map<*, *>).orEmpty().mapNotNull { (k, v) ->
            val from = k as? String ?: return@mapNotNull null
            val to = (v as? String)?.takeIf { BuiltinBrushTextures.isBuiltin(it) } ?: return@mapNotNull null
            from to to
        }.toMap()
        val params: Map<*, *> = if (origins.isEmpty()) rawParams else {
            val ext = LinkedHashMap((rawParams["ext"] as? Map<*, *>).orEmpty())
            for (key in listOf("tip", "pattern")) (ext[key] as? String)?.let { id -> origins[id]?.let { ext[key] = it } }
            LinkedHashMap(rawParams).also { it["ext"] = ext }
        }
        val refs = (root["x"] as? List<*>).orEmpty().mapNotNull { e ->
            val m = e as? Map<*, *> ?: return@mapNotNull null
            val id = (m["id"] as? String)?.takeIf { TextureId.valid(it) } ?: return@mapNotNull null
            val role = if ((m["r"] as? String) == "pattern") Role.PATTERN else Role.TIP
            TexRef(id, role, (m["w"] as? Number)?.toInt() ?: 0, (m["h"] as? Number)?.toInt() ?: 0, false)
        }
        // встроенные PNG: id пересчитывается по содержимому - это контрольная сумма (испорченный PNG не подменит кисть)
        val embedded = HashMap<String, BrushTexture>()
        (root["tx"] as? Map<*, *>)?.forEach { (k, v) ->
            val id = k as? String ?: return@forEach
            val tex = (v as? String)?.let { BrushTextures.fromBase64(it).texture } ?: return@forEach
            if (tex.id == id) embedded[id] = tex
        }
        val available = HashMap<String, BrushTexture>()
        for (r in refs) (embedded[r.id] ?: localTextures[r.id]?.takeIf { it.id == r.id })?.let { available[r.id] = it }
        val referenced = setOfNotNull((params["ext"] as? Map<*, *>)?.get("tip") as? String, (params["ext"] as? Map<*, *>)?.get("pattern") as? String)
        val missing = referenced.filter { it !in available && !BuiltinBrushTextures.isBuiltin(it) }.map { id -> refs.firstOrNull { it.id == id } ?: TexRef(id, Role.TIP, 0, 0, false) }
        // текстуры нет - кисть без неё (а не пропуск кисти): параметры кончика/узора остаются, ссылка убирается
        val fixedParams: Map<*, *> = if (missing.isEmpty()) params else {
            val ext = LinkedHashMap((params["ext"] as? Map<*, *>).orEmpty())
            for (m in missing) { if (ext["tip"] == m.id) ext.remove("tip"); if (ext["pattern"] == m.id) ext.remove("pattern") }
            LinkedHashMap(params).also { it["ext"] = ext }
        }
        val std = linkedMapOf<String, Any?>(
            "format" to BrushExchange.FORMAT, "version" to BrushExchange.VERSION,
            "brushes" to listOf(linkedMapOf("id" to "qr", "title" to (root["t"] as? String), "params" to fixedParams))
        )
        val r = BrushExchange.decodeParsed(std, existingIds, available)
        return QrImport(r, missing, null)
    }

    /** Текст итога импорта из QR (шаблоны переводятся i18n). */
    fun report(q: QrImport): String = when {
        q.error != null -> q.error.ru
        q.result == null -> QrError.DAMAGED.ru
        !q.result.ok -> BrushExchange.report(q.result)
        q.missingTextures.isNotEmpty() -> "Кисть «${q.result.items.first().title}» импортирована без текстуры: её нет в QR-коде и на этом устройстве, поэтому штамп круглый. Загрузите пакет .vtbrush с этой кистью, чтобы получить текстуру"   // 0.4.8: явно, почему штамп простой
        else -> "Кисть из QR-кода добавлена: ${q.result.items.first().title}"
    }

    // ---------------------------------------------------------------- сжатие

    private fun deflate(b: ByteArray): ByteArray {
        val d = java.util.zip.Deflater(9, true)
        try {
            d.setInput(b); d.finish()
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (!d.finished()) { val n = d.deflate(buf); out.write(buf, 0, n) }
            return out.toByteArray()
        } finally { d.end() }
    }

    private fun inflate(b: ByteArray, max: Int): ByteArray? {
        val inf = java.util.zip.Inflater(true)
        try {
            inf.setInput(b + 0.toByte())   // «nowrap»: zlib ждёт лишний байт в конце
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (!inf.finished()) {
                val n = try { inf.inflate(buf) } catch (e: java.util.zip.DataFormatException) { return null }
                if (n == 0) { if (inf.needsInput() || inf.needsDictionary()) return null }
                out.write(buf, 0, n)
                if (out.size() > max) return null
            }
            return out.toByteArray()
        } finally { inf.end() }
    }
}
