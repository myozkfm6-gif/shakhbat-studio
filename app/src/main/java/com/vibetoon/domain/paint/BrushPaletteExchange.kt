package com.vibetoon.domain.paint

import com.vibetoon.domain.project.MiniJson

/**
 * Спринт 39: обмен своими кистями и палитрами через файлы (и хранение их в настройках «vt_app»,
 * поэтому они попадают в резервную копию настроек). Чистые функции - unit-тест.
 *
 * Кисти: `{"format":"vibetoon-brushes","version":1,"brushes":[{"id","title","params":{...}}]}`.
 * Палитры: `{"format":"vibetoon-palettes","version":1,"palettes":[{"name","colors":["#RRGGBB"|"#AARRGGBB"]}]}`,
 * при импорте также принимаются палитры GIMP (.gpl) и простой список HEX-цветов.
 *
 * Проверка файла: размер, JSON, формат, версия, каждая запись отдельно. Повреждённые записи пропускаются
 * (их число попадает в отчёт), числа приводятся к допустимым диапазонам, неизвестные режимы - ошибка записи.
 */
enum class ExchangeError(val ru: String) {
    EMPTY("Файл пустой"),
    TOO_BIG("Файл слишком большой (больше 4 МБ)"),
    NOT_JSON("Файл повреждён: это не JSON"),
    NOT_BRUSHES("Это не файл кистей VibeToon"),
    NOT_PALETTE("Это не файл палитры (нужен .json VibeToon, .gpl GIMP или список HEX)"),
    PALETTE_IN_BRUSHES("Это файл палитры: импортируйте его в окне цвета"),
    BRUSHES_IN_PALETTE("Это файл кистей: импортируйте его в меню кистей"),
    NEWER_VERSION("Файл из более новой версии VibeToon: обновите приложение"),
    NO_BRUSHES("В файле нет ни одной исправной кисти"),
    NO_COLORS("В файле нет ни одного цвета"),
    NOTHING_TO_EXPORT("Нечего экспортировать")
}

/** Итог импорта: значения (пусто при ошибке), сколько записей пропущено и ошибка файла целиком. */
data class ExchangeResult<T>(val items: List<T>, val skipped: Int = 0, val error: ExchangeError? = null) {
    val ok: Boolean get() = error == null && items.isNotEmpty()
}

/** Своя палитра: имя и цвета ARGB (без повторов, не больше [PaletteExchange.MAX_COLORS]). */
data class UserPalette(val name: String, val colors: List<Long>)

object BrushExchange {
    const val FORMAT = "vibetoon-brushes"
    /** 0.3.0: версия 2 - расширенные параметры («ext») и текстуры кончика/узора («textures», PNG в base64). */
    const val VERSION = 2
    /** Файл (и строка в настройках) с текстурами: не больше 4 МБ. */
    const val MAX_BYTES = 4 shl 20
    const val MAX_BRUSHES = 100
    const val MAX_TITLE = 40
    /** Ключ «vt_app»: свои кисти в том же формате, что и файл экспорта. */
    const val PREF_KEY = "custom_brushes"
    const val ID_PREFIX = "user_"

    fun isCustom(id: String): Boolean = id.startsWith(ID_PREFIX)

    /** Чтение файла не больше [MAX_BYTES] (UTF-8, BOM убирается); null - файл слишком большой. */
    fun readLimited(input: java.io.InputStream): String? {
        val buf = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(chunk)
            if (n < 0) break
            buf.write(chunk, 0, n)
            if (buf.size() > MAX_BYTES) return null
        }
        return buf.toByteArray().decodeToString().trimStart('\uFEFF')
    }

    fun paramsToMap(p: BrushParams): Map<String, Any?> = linkedMapOf<String, Any?>(
        "size" to p.size.toDouble(), "spacing" to p.spacing.toDouble(), "minSize" to p.minSizePercent.toDouble(),
        "flow" to p.flow.toDouble(), "opacity" to p.opacity.toDouble(), "hardness" to p.hardness.toDouble(),
        "mode" to p.mode.name, "shape" to p.shape.name,
        "grain" to p.grain.name, "grainMode" to p.grainMode.name, "grainScale" to p.grainScale.toDouble(), "grainContrast" to p.grainContrast.toDouble(),
        "roundness" to p.roundness.toDouble(), "curve" to p.curve, "rotation" to p.rotation.name,
        "taper" to p.taperPx.toDouble(), "pixelSnap" to p.pixelSnap
    ).also { m -> if (p.ext != BrushExtras.DEFAULT) m["ext"] = extToMap(p.ext) }

    /** 0.3.0: расширенные параметры; записываются только отличные от значений по умолчанию. */
    fun extToMap(e: BrushExtras): Map<String, Any?> {
        val d = BrushExtras.DEFAULT
        val m = linkedMapOf<String, Any?>()
        fun put(k: String, v: Float, dv: Float) { if (v != dv) m[k] = v.toDouble() }
        put("startThickness", e.startThickness, d.startThickness); put("endThickness", e.endThickness, d.endThickness)
        put("startOpacity", e.startOpacity, d.startOpacity); put("endOpacity", e.endOpacity, d.endOpacity)
        put("startLength", e.startLengthPx, d.startLengthPx); put("endLength", e.endLengthPx, d.endLengthPx)
        if (e.forcedTaper) m["forcedTaper"] = true
        put("blur", e.blur, d.blur)
        e.tipId?.let { m["tip"] = it }
        put("tipStrength", e.tipStrength, d.tipStrength); put("angle", e.initialAngleDeg, d.initialAngleDeg)
        put("rotationFollow", e.rotationFollow, d.rotationFollow); put("shapeSmoothing", e.shapeSmoothing, d.shapeSmoothing)
        put("jitterVertical", e.jitterVertical, d.jitterVertical); if (e.jitterVerticalLimit) m["jitterVerticalLimit"] = true
        put("jitterSize", e.jitterSize, d.jitterSize); put("jitterOpacity", e.jitterOpacity, d.jitterOpacity)
        put("jitterSpacing", e.jitterSpacing, d.jitterSpacing); put("jitterAngle", e.jitterAngle, d.jitterAngle)
        put("jitterHue", e.jitterHue, d.jitterHue); put("jitterSaturation", e.jitterSaturation, d.jitterSaturation)
        put("jitterBrightness", e.jitterBrightness, d.jitterBrightness)
        if (e.type != d.type) m["type"] = e.type.name
        e.patternId?.let { m["pattern"] = it }
        if (e.patternMode != d.patternMode) m["patternMode"] = e.patternMode.name
        put("patternStrength", e.patternStrength, d.patternStrength); put("patternLower", e.patternLower, d.patternLower)
        put("patternScale", e.patternScale, d.patternScale); put("patternAngle", e.patternAngleDeg, d.patternAngleDeg)
        put("patternOffsetX", e.patternOffsetX, d.patternOffsetX); put("patternOffsetY", e.patternOffsetY, d.patternOffsetY)
        put("patternSmoothing", e.patternSmoothing, d.patternSmoothing)
        if (e.speedSize != d.speedSize) m["speedSize"] = e.speedSize
        if (e.speedOpacity != d.speedOpacity) m["speedOpacity"] = e.speedOpacity
        put("speedBlur", e.speedBlur, d.speedBlur); put("pressureOpacity", e.pressureOpacity, d.pressureOpacity)
        put("pressureBlur", e.pressureBlur, d.pressureBlur); put("pressureGamma", e.pressureGamma, d.pressureGamma)
        put("pressureGrain", e.pressureGrain, d.pressureGrain); put("grainShade", e.grainShade, d.grainShade)   // 0.8.19
        put("minSize", e.minSizePx, d.minSizePx); put("maxSize", e.maxSizePx, d.maxSizePx)
        if (e.blend != d.blend) m["blend"] = e.blend.name
        if (e.flatPressure) m["flatPressure"] = true   // 0.8.23
        return m
    }

    /** Расширенные параметры из JSON; null - повреждены (не числа, неизвестный тип/режим, плохой id текстуры). */
    fun extFromMap(o: Map<*, *>, speedMax: Int): BrushExtras? {
        val d = BrushExtras.DEFAULT
        fun n(k: String, def: Float, lo: Float, hi: Float): Float? = num(o, k, def, lo, hi)
        fun b(k: String): Boolean? = (o[k] ?: false) as? Boolean
        fun tex(k: String): String?? {
            val v = o[k] ?: return null
            val id = v as? String
            return if (id != null && TextureId.valid(id)) id else "\u0000bad"
        }
        val tip = tex("tip"); val pattern = tex("pattern")
        if (tip == "\u0000bad" || pattern == "\u0000bad") return null
        fun int(k: String, def: Int, lo: Int, hi: Int): Int? {
            val v = o[k] ?: return def
            val x = (v as? Number)?.toDouble() ?: return null
            if (!x.isFinite()) return null
            return x.toInt().coerceIn(lo, hi)
        }
        val e = BrushExtras(
            startThickness = n("startThickness", d.startThickness, 0f, 1f) ?: return null,
            endThickness = n("endThickness", d.endThickness, 0f, 1f) ?: return null,
            startOpacity = n("startOpacity", d.startOpacity, 0f, 1f) ?: return null,
            endOpacity = n("endOpacity", d.endOpacity, 0f, 1f) ?: return null,
            startLengthPx = n("startLength", d.startLengthPx, 0f, BrushExtras.MAX_TAPER_PX) ?: return null,
            endLengthPx = n("endLength", d.endLengthPx, 0f, BrushExtras.MAX_END_TAPER_PX) ?: return null,
            forcedTaper = b("forcedTaper") ?: return null,
            blur = n("blur", d.blur, 0f, 1f) ?: return null,
            tipId = tip,
            tipStrength = n("tipStrength", d.tipStrength, 0f, 1f) ?: return null,
            initialAngleDeg = n("angle", d.initialAngleDeg, -180f, 180f) ?: return null,
            rotationFollow = n("rotationFollow", d.rotationFollow, 0f, 1f) ?: return null,
            shapeSmoothing = n("shapeSmoothing", d.shapeSmoothing, 0f, 1f) ?: return null,
            jitterVertical = n("jitterVertical", d.jitterVertical, 0f, 2f) ?: return null,
            jitterVerticalLimit = b("jitterVerticalLimit") ?: return null,
            jitterSize = n("jitterSize", 0f, 0f, 1f) ?: return null,
            jitterOpacity = n("jitterOpacity", 0f, 0f, 1f) ?: return null,
            jitterSpacing = n("jitterSpacing", 0f, 0f, 1f) ?: return null,
            jitterAngle = n("jitterAngle", 0f, 0f, 1f) ?: return null,
            jitterHue = n("jitterHue", 0f, 0f, 1f) ?: return null,
            jitterSaturation = n("jitterSaturation", 0f, 0f, 1f) ?: return null,
            jitterBrightness = n("jitterBrightness", 0f, 0f, 1f) ?: return null,
            type = enumOf(o["type"], d.type) ?: return null,
            patternId = pattern,
            patternMode = enumOf(o["patternMode"], d.patternMode) ?: return null,
            patternStrength = n("patternStrength", d.patternStrength, 0f, 1f) ?: return null,
            patternLower = n("patternLower", d.patternLower, 0f, 1f) ?: return null,
            patternScale = n("patternScale", d.patternScale, 0.1f, 10f) ?: return null,
            patternAngleDeg = n("patternAngle", d.patternAngleDeg, -180f, 180f) ?: return null,
            patternOffsetX = n("patternOffsetX", 0f, -4096f, 4096f) ?: return null,
            patternOffsetY = n("patternOffsetY", 0f, -4096f, 4096f) ?: return null,
            patternSmoothing = n("patternSmoothing", d.patternSmoothing, 0f, 1f) ?: return null,
            speedSize = int("speedSize", d.speedSize, SpeedThickness.MIN, speedMax) ?: return null,
            speedOpacity = int("speedOpacity", d.speedOpacity, SpeedThickness.MIN, SpeedThickness.SLIDER_MAX) ?: return null,
            speedBlur = n("speedBlur", 0f, 0f, 1f) ?: return null,
            pressureOpacity = n("pressureOpacity", 0f, 0f, 1f) ?: return null,
            pressureBlur = n("pressureBlur", 0f, 0f, 1f) ?: return null,
            pressureGamma = n("pressureGamma", 1f, 0.2f, 5f) ?: return null,
            pressureGrain = n("pressureGrain", 0f, 0f, 1f) ?: return null,
            grainShade = n("grainShade", 0f, 0f, 1f) ?: return null,
            minSizePx = n("minSize", d.minSizePx, BrushMath.MIN_SIZE, BrushMath.MAX_SIZE) ?: return null,
            maxSizePx = n("maxSize", d.maxSizePx, BrushMath.MIN_SIZE, BrushMath.MAX_SIZE) ?: return null,
            blend = enumOf(o["blend"], d.blend) ?: return null,
            flatPressure = b("flatPressure") ?: return null
        )
        return BrushExtras.sanitize(e, speedMax)
    }

    private inline fun <reified E : Enum<E>> enumOf(v: Any?, def: E): E? =
        if (v == null) def else (v as? String)?.let { s -> enumValues<E>().firstOrNull { it.name.equals(s, ignoreCase = true) } }

    private fun num(o: Map<*, *>, key: String, def: Float, min: Float, max: Float): Float? {
        val v = o[key] ?: return def
        val d = (v as? Number)?.toDouble() ?: return null
        if (d.isNaN() || d.isInfinite()) return null
        return d.toFloat().coerceIn(min, max)
    }

    /** Настройки кисти из JSON; null - запись повреждена (не числа, неизвестный режим/форма/зерно). Цвет не переносится. */
    fun paramsFromMap(o: Map<*, *>, presetId: String): BrushParams? {
        val d = BrushParams()
        val base = BrushParams(
            size = num(o, "size", d.size, BrushMath.MIN_SIZE, BrushMath.MAX_SIZE) ?: return null,
            spacing = num(o, "spacing", d.spacing, 0.01f, 3f) ?: return null,
            minSizePercent = num(o, "minSize", d.minSizePercent, 0f, 1f) ?: return null,
            flow = num(o, "flow", d.flow, 0.01f, 1f) ?: return null,
            opacity = num(o, "opacity", d.opacity, 0.01f, 1f) ?: return null,
            hardness = num(o, "hardness", d.hardness, 0f, 1f) ?: return null,
            mode = enumOf(o["mode"], d.mode) ?: return null,
            shape = enumOf(o["shape"], d.shape) ?: return null,
            grain = enumOf(o["grain"], d.grain) ?: return null,
            grainMode = enumOf(o["grainMode"], d.grainMode) ?: return null,
            grainScale = num(o, "grainScale", d.grainScale, 0.1f, 10f) ?: return null,
            grainContrast = num(o, "grainContrast", d.grainContrast, 0f, 4f) ?: return null,
            roundness = num(o, "roundness", d.roundness, 0.05f, 1f) ?: return null,
            curve = (num(o, "curve", d.curve.toFloat(), 0f, 1f) ?: return null).toInt(),
            rotation = enumOf(o["rotation"], d.rotation) ?: return null,
            taperPx = num(o, "taper", d.taperPx, 0f, 2000f) ?: return null,
            pixelSnap = (o["pixelSnap"] ?: false) as? Boolean ?: return null,
            presetId = presetId
        )
        // 0.3.0: файл версии 1 - без «ext» (миграция: значения по умолчанию, штрих как раньше)
        val em = o["ext"] ?: return base
        val ext = extFromMap(em as? Map<*, *> ?: return null, SpeedThickness.maxFor(base)) ?: return null
        return base.copy(ext = ext)
    }

    /** Текстуры, на которые ссылаются кисти (кончик и узор). */
    fun referencedTextures(list: List<BrushPreset>): Set<String> = list.flatMap { listOfNotNull(it.params.ext.tipId, it.params.ext.patternId) }.toSet()

    /**
     * Файл/строка настроек: кисти и только используемые ими текстуры (PNG в base64). 0.8.18: [embedBuiltins] - класть
     * и встроенные кончики (файл для другого устройства); строка настроек их не хранит - они есть в приложении.
     */
    fun encode(list: List<BrushPreset>, textures: Map<String, BrushTexture> = emptyMap(), embedBuiltins: Boolean = true): String {
        val root = linkedMapOf<String, Any?>(
            "format" to FORMAT, "version" to VERSION,
            "brushes" to list.map { linkedMapOf("id" to it.id, "title" to it.title, "params" to paramsToMap(PressureOpacity.carry(it.params, it.id))) }
        )
        val refs = referencedTextures(list)
        val withBuiltin = if (embedBuiltins) BuiltinBrushTextures.withBuiltins(textures, refs) else textures
        val used = refs.mapNotNull { id -> withBuiltin[id]?.let { id to BrushTextures.toBase64(it) } }
        if (used.isNotEmpty()) root["textures"] = linkedMapOf<String, Any?>().also { m -> used.sortedBy { it.first }.forEach { m[it.first] = it.second } }
        return MiniJson.stringify(root)
    }

    fun cleanTitle(t: String?, fallback: String): String =
        t.orEmpty().filter { !it.isISOControl() }.trim().take(MAX_TITLE).ifEmpty { fallback }

    /**
     * Разбор файла кистей. [existingIds] - уже занятые id (встроенные и свои): совпадающие получают новый id,
     * поэтому импорт никогда не затирает существующие кисти. Встроенные id из чужого файла тоже переименовываются.
     */
    fun decode(text: String, existingIds: Set<String> = emptySet()): ExchangeResult<BrushPreset> {
        val r = decodeFull(text, existingIds)
        return ExchangeResult(r.items, r.skipped, r.error)
    }

    /** Итог разбора версии 2: кисти, их текстуры, пропущенные записи (и сколько из них - из-за текстуры). */
    class BrushImport(val items: List<BrushPreset>, val textures: Map<String, BrushTexture>, val skipped: Int, val badTextures: Int, val error: ExchangeError?) {
        val ok: Boolean get() = error == null && items.isNotEmpty()
    }

    /** Текстуры из раздела «textures»; id пересчитывается по содержимому (подменённый id не путает кисти). */
    private fun decodeTextures(o: Map<*, *>): Pair<Map<String, BrushTexture>, Map<String, String>> {
        val tm = o["textures"] as? Map<*, *> ?: return emptyMap<String, BrushTexture>() to emptyMap()
        val out = LinkedHashMap<String, BrushTexture>(); val remap = HashMap<String, String>()
        for ((k, v) in tm) {
            val id = k as? String ?: continue
            if (!TextureId.valid(id)) continue
            val t = (v as? String)?.let { BrushTextures.fromBase64(it).texture } ?: continue
            out[t.id] = t; remap[id] = t.id
        }
        return out to remap
    }

    fun decodeFull(text: String, existingIds: Set<String> = emptySet()): BrushImport {
        fun fail(e: ExchangeError) = BrushImport(emptyList(), emptyMap(), 0, 0, e)
        if (text.isBlank()) return fail(ExchangeError.EMPTY)
        if (text.length > MAX_BYTES) return fail(ExchangeError.TOO_BIG)
        val root = runCatching { MiniJson.parse(text.trimStart('\uFEFF')) }.getOrNull()
            ?: return fail(if (PaletteExchange.looksLikeTextPalette(text)) ExchangeError.PALETTE_IN_BRUSHES else ExchangeError.NOT_JSON)
        return decodeParsed(root as? Map<*, *> ?: return fail(ExchangeError.NOT_BRUSHES), existingIds, emptyMap())
    }

    /**
     * Разбор уже прочитанного JSON. [packageTextures] - текстуры из пакета .vtbrush (файлы textures/<id>.png):
     * ключ - id из имени файла, значение - текстура (её id пересчитывается по содержимому).
     */
    fun decodeParsed(o: Map<*, *>, existingIds: Set<String>, packageTextures: Map<String, BrushTexture>): BrushImport {
        fun fail(e: ExchangeError) = BrushImport(emptyList(), emptyMap(), 0, 0, e)
        if (o["format"] == PaletteExchange.FORMAT) return fail(ExchangeError.PALETTE_IN_BRUSHES)
        if (o["format"] != FORMAT) return fail(ExchangeError.NOT_BRUSHES)
        if (((o["version"] as? Number)?.toInt() ?: 0) > VERSION) return fail(ExchangeError.NEWER_VERSION)
        val arr = o["brushes"] as? List<*> ?: return fail(ExchangeError.NOT_BRUSHES)
        val (inline, inlineRemap) = decodeTextures(o)
        val textures = LinkedHashMap(inline); val remap = HashMap(inlineRemap)
        for ((k, t) in packageTextures) { if (TextureId.valid(k)) { textures[t.id] = t; remap[k] = t.id } }
        val taken = HashSet(existingIds)
        for (b in BrushPresets.all()) taken += b.id
        val out = ArrayList<BrushPreset>()
        var skipped = 0; var badTex = 0
        for (item in arr) {
            val m = item as? Map<*, *>
            val pm = m?.get("params") as? Map<*, *>
            if (m == null || pm == null || out.size >= MAX_BRUSHES) { skipped++; continue }
            var id = (m["id"] as? String)?.filter { it.isLetterOrDigit() || it == '_' || it == '-' }?.take(48).orEmpty()
            if (!isCustom(id)) id = ID_PREFIX + id
            if (id == ID_PREFIX || id in taken) id = freshId(taken)
            var params = paramsFromMap(pm, id)
            if (params == null) { skipped++; continue }
            // текстура, которой нет в файле (или она повреждена), - кисть пропускается: рисовала бы не тем
            val tipSrc = params.ext.tipId
            val patSrc = params.ext.patternId
            // 0.8.18: встроенный кончик без картинки в файле - по id (он есть в каждой версии с 0.8.18)
            val tip = if (tipSrc != null) remap[tipSrc] ?: tipSrc.takeIf { BuiltinBrushTextures.isBuiltin(it) } else null
            val pat = if (patSrc != null) remap[patSrc] ?: patSrc.takeIf { BuiltinBrushTextures.isBuiltin(it) } else null
            if ((tipSrc != null && tip == null) || (patSrc != null && pat == null)) { skipped++; badTex++; continue }
            if (tip != params.ext.tipId || pat != params.ext.patternId) params = params.copy(ext = params.ext.copy(tipId = tip, patternId = pat))
            taken += id
            out += BrushPreset(id, cleanTitle(m["title"] as? String, if (params.mode == StrokeMode.ERASE) "Свой ластик" else "Своя кисть"), params)
        }
        val used = referencedTextures(out)
        // 0.8.19: встроенный кончик/узор, пришедший картинкой (файл, QR), - не копия в своих текстурах: он есть в приложении
        val tex = textures.filterKeys { it in used && !BuiltinBrushTextures.isBuiltin(it) }
        return if (out.isEmpty()) BrushImport(emptyList(), emptyMap(), skipped, badTex, ExchangeError.NO_BRUSHES) else BrushImport(out, tex, skipped, badTex, null)
    }

    fun freshId(taken: Set<String>): String {
        var n = 1
        while ("$ID_PREFIX$n" in taken) n++
        return "$ID_PREFIX$n"
    }

    /** Свои кисти из настроек (тихо: повреждённая строка - пустой список). */
    fun load(stored: String?): List<BrushPreset> = if (stored.isNullOrBlank()) emptyList() else decode(stored).items

    /** 0.3.0: свои кисти вместе с текстурами из настроек (id кистей сохраняются как есть). */
    fun loadFull(stored: String?): BrushImport =
        if (stored.isNullOrBlank()) BrushImport(emptyList(), emptyMap(), 0, 0, null) else decodeFull(stored).let { r -> if (r.error == ExchangeError.NO_BRUSHES) BrushImport(emptyList(), emptyMap(), r.skipped, r.badTextures, null) else r }

    /** Добавление в список своих: не больше [MAX_BRUSHES], новые в конце. */
    fun merge(current: List<BrushPreset>, added: List<BrushPreset>): List<BrushPreset> = (current + added).distinctBy { it.id }.take(MAX_BRUSHES)

    /** Текущие настройки кисти/ластика как своя кисть (цвет не сохраняется). */
    fun fromCurrent(p: BrushParams, title: String, taken: Set<String>): BrushPreset {
        val id = freshId(taken + BrushPresets.all().map { it.id })
        return BrushPreset(id, cleanTitle(title, "Своя кисть"), PressureOpacity.carry(p).copy(color = BrushParams().color, presetId = id))
    }

    fun suggestName(params: BrushParams, current: List<BrushPreset>): String {
        val base = if (params.mode == StrokeMode.ERASE) "Свой ластик" else "Своя кисть"
        var n = current.count { (it.params.mode == StrokeMode.ERASE) == (params.mode == StrokeMode.ERASE) } + 1
        // 0.8.17: имя не повторяется - после удаления кисти «Своя кисть 1» больше не появлялась дважды (считалось по
        // количеству кистей, а не по занятым именам); английский вид имени тоже считается занятым
        val taken = current.map { it.title.trim().lowercase() }.toSet()
        fun busy(k: Int) = "$base $k".lowercase() in taken || "${if (base == "Свой ластик") "custom eraser" else "custom brush"} $k" in taken
        while (busy(n) && n < 100_000) n++
        return "$base $n"
    }

    /** Текст итога импорта для сообщения (шаблоны переводятся i18n). */
    fun report(r: BrushImport): String = when {
        r.error != null -> r.error.ru
        r.badTextures > 0 -> "Импортировано кистей: ${r.items.size}, пропущено с повреждённой текстурой: ${r.badTextures}"
        r.skipped > 0 -> "Импортировано кистей: ${r.items.size}, пропущено повреждённых: ${r.skipped}"
        else -> "Импортировано кистей: ${r.items.size}"
    }

    fun report(r: ExchangeResult<BrushPreset>): String = when {
        r.error != null -> r.error.ru
        r.skipped > 0 -> "Импортировано кистей: ${r.items.size}, пропущено повреждённых: ${r.skipped}"
        else -> "Импортировано кистей: ${r.items.size}"
    }
}

object PaletteExchange {
    const val FORMAT = "vibetoon-palettes"
    const val VERSION = 1
    const val MAX_COLORS = 64
    const val MAX_PALETTES = 50
    const val MAX_NAME = 40
    /** Ключ «vt_app»: свои палитры в том же формате, что и файл экспорта. */
    const val PREF_KEY = "user_palettes"

    fun hex(c: Long): String {
        val a = (c ushr 24) and 0xFF
        val rgb = String.format("%06X", c and 0xFFFFFF)
        return if (a == 0xFFL) "#$rgb" else "#" + String.format("%02X", a) + rgb
    }

    /** #RGB, #RRGGBB, #AARRGGBB (с # или без); null - не цвет. */
    fun parseHex(s: String): Long? {
        val t = s.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
        if (t.isEmpty() || t.any { it.digitToIntOrNull(16) == null }) return null
        return when (t.length) {
            3 -> 0xFF000000L or t.map { it.toString().repeat(2) }.joinToString("").toLong(16)
            6 -> 0xFF000000L or t.toLong(16)
            8 -> t.toLong(16)
            else -> null
        }
    }

    fun encode(list: List<UserPalette>): String = MiniJson.stringify(linkedMapOf(
        "format" to FORMAT, "version" to VERSION,
        "palettes" to list.map { linkedMapOf("name" to it.name, "colors" to it.colors.map(::hex)) }
    ))

    fun cleanName(t: String?, fallback: String): String =
        t.orEmpty().filter { !it.isISOControl() }.trim().take(MAX_NAME).ifEmpty { fallback }

    private fun normColors(cs: List<Long>): List<Long> = cs.map { it and 0xFFFFFFFFL }.distinct().take(MAX_COLORS)

    fun looksLikeTextPalette(text: String): Boolean {
        val t = text.trimStart('\uFEFF').trimStart()
        return t.startsWith("GIMP Palette") || t.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.take(3).toList().let { l -> l.isNotEmpty() && l.all { line -> line.split(',', ';', ' ', '\t').filter { it.isNotBlank() }.all { parseHex(it) != null } } }
    }

    /** Палитра GIMP: «GIMP Palette», «Name: ...», строки «R G B имя», комментарии с #. */
    fun decodeGpl(text: String, fallbackName: String): ExchangeResult<UserPalette> {
        var name = fallbackName
        val colors = ArrayList<Long>()
        var skipped = 0
        for ((i, raw) in text.trimStart('\uFEFF').lines().withIndex()) {
            val line = raw.trim()
            if (i == 0 || line.isEmpty() || line.startsWith("#") || line.startsWith("Columns:")) continue
            if (line.startsWith("Name:")) { name = cleanName(line.removePrefix("Name:"), fallbackName); continue }
            val parts = line.split(Regex("\\s+"))
            val rgb = parts.take(3).map { it.toIntOrNull() }
            if (rgb.size == 3 && rgb.all { it != null && it in 0..255 }) colors += 0xFF000000L or (rgb[0]!!.toLong() shl 16) or (rgb[1]!!.toLong() shl 8) or rgb[2]!!.toLong()
            else skipped++
        }
        val cs = normColors(colors)
        return if (cs.isEmpty()) ExchangeResult(emptyList(), skipped, ExchangeError.NO_COLORS) else ExchangeResult(listOf(UserPalette(name, cs)), skipped)
    }

    /** Простой список HEX (через запятую, пробел или с новой строки). */
    fun decodeHexList(text: String, fallbackName: String): ExchangeResult<UserPalette> {
        val tokens = text.trimStart('\uFEFF').split(',', ';', ' ', '\t', '\n', '\r').filter { it.isNotBlank() }
        val cs = tokens.mapNotNull(::parseHex)
        val skipped = tokens.size - cs.size
        if (cs.isEmpty()) return ExchangeResult(emptyList(), skipped, ExchangeError.NOT_PALETTE)
        return ExchangeResult(listOf(UserPalette(fallbackName, normColors(cs))), skipped)
    }

    /** Разбор файла палитр (JSON VibeToon, GIMP .gpl или список HEX). */
    fun decode(text: String, fallbackName: String = "Палитра"): ExchangeResult<UserPalette> {
        if (text.isBlank()) return ExchangeResult(emptyList(), error = ExchangeError.EMPTY)
        if (text.length > BrushExchange.MAX_BYTES) return ExchangeResult(emptyList(), error = ExchangeError.TOO_BIG)
        val t = text.trimStart('\uFEFF').trimStart()
        if (t.startsWith("GIMP Palette")) return decodeGpl(t, fallbackName)
        if (!t.startsWith("{") && !t.startsWith("[")) return decodeHexList(t, fallbackName)
        val root = runCatching { MiniJson.parse(t) }.getOrNull() ?: return ExchangeResult(emptyList(), error = ExchangeError.NOT_JSON)
        val o = root as? Map<*, *> ?: return ExchangeResult(emptyList(), error = ExchangeError.NOT_PALETTE)
        if (o["format"] == BrushExchange.FORMAT) return ExchangeResult(emptyList(), error = ExchangeError.BRUSHES_IN_PALETTE)
        if (o["format"] != FORMAT) return ExchangeResult(emptyList(), error = ExchangeError.NOT_PALETTE)
        if (((o["version"] as? Number)?.toInt() ?: 0) > VERSION) return ExchangeResult(emptyList(), error = ExchangeError.NEWER_VERSION)
        val arr = o["palettes"] as? List<*> ?: return ExchangeResult(emptyList(), error = ExchangeError.NOT_PALETTE)
        val out = ArrayList<UserPalette>()
        var skipped = 0
        for (item in arr) {
            val m = item as? Map<*, *>
            val cl = m?.get("colors") as? List<*>
            if (m == null || cl == null || out.size >= MAX_PALETTES) { skipped++; continue }
            val cs = cl.mapNotNull { (it as? String)?.let(::parseHex) }
            if (cs.isEmpty()) { skipped++; continue }
            out += UserPalette(cleanName(m["name"] as? String, "$fallbackName ${out.size + 1}"), normColors(cs))
        }
        return if (out.isEmpty()) ExchangeResult(emptyList(), skipped, ExchangeError.NO_COLORS) else ExchangeResult(out, skipped)
    }

    fun load(stored: String?): List<UserPalette> = if (stored.isNullOrBlank()) emptyList() else decode(stored).items

    /** Добавление палитр: одинаковые имена получают номер «(2)», всего не больше [MAX_PALETTES]. */
    fun merge(current: List<UserPalette>, added: List<UserPalette>): List<UserPalette> {
        val out = current.toMutableList()
        for (p in added) {
            if (out.size >= MAX_PALETTES) break
            var name = p.name
            var n = 2
            while (out.any { it.name == name }) name = "${p.name} (${n++})".take(MAX_NAME + 6)
            out += p.copy(name = name)
        }
        return out
    }

    fun report(r: ExchangeResult<UserPalette>): String = when {
        r.error != null -> r.error.ru
        r.skipped > 0 -> "Импортировано палитр: ${r.items.size}, цветов: ${r.items.sumOf { it.colors.size }}, пропущено: ${r.skipped}"
        else -> "Импортировано палитр: ${r.items.size}, цветов: ${r.items.sumOf { it.colors.size }}"
    }
}
