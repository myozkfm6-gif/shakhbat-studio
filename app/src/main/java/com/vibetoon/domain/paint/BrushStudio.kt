package com.vibetoon.domain.paint

/**
 * 0.3.0: конструктор своих кистей - операции со списком (создать, дублировать, переименовать, удалить, сохранить
 * черновик) с проверками лимитов. Чистые функции: список и текстуры на входе, новый список (или ошибка) на выходе;
 * ViewModel только сохраняет результат. Ошибка - русский текст (переводится i18n), список при ошибке не меняется.
 */
object BrushStudio {
    class Result(val list: List<BrushPreset>, val textures: Map<String, BrushTexture>, val error: String? = null, val selected: String? = null) {
        val ok: Boolean get() = error == null
    }

    const val ERR_FULL = "Своих кистей уже 100: удалите ненужные"
    const val ERR_MISSING = "Кисть не найдена"

    /** Новая кисть из настроек [p] (цвет не хранится) - в конец списка. */
    fun create(list: List<BrushPreset>, textures: Map<String, BrushTexture>, p: BrushParams): Result {
        if (list.size >= BrushExchange.MAX_BRUSHES) return Result(list, textures, ERR_FULL)
        val b = BrushExchange.fromCurrent(p, BrushExchange.suggestName(p, list), list.map { it.id }.toSet())
        return Result(list + b, textures, selected = b.id)
    }

    /** Копия кисти (те же текстуры) сразу после оригинала. */
    fun duplicate(list: List<BrushPreset>, textures: Map<String, BrushTexture>, id: String): Result {
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return Result(list, textures, ERR_MISSING)
        if (list.size >= BrushExchange.MAX_BRUSHES) return Result(list, textures, ERR_FULL)
        val src = list[i]
        val nid = BrushExchange.freshId(list.map { it.id }.toSet() + BrushPresets.all().map { it.id })
        val copy = BrushPreset(nid, BrushExchange.cleanTitle("${src.title.take(BrushExchange.MAX_TITLE - 9)} (копия)", src.title), src.params.copy(presetId = nid))
        return Result(list.subList(0, i + 1) + copy + list.subList(i + 1, list.size), textures, selected = nid)
    }

    /** Новое имя: управляющие символы убираются, пустое имя оставляет прежнее. */
    fun rename(list: List<BrushPreset>, textures: Map<String, BrushTexture>, id: String, title: String): Result {
        if (list.none { it.id == id }) return Result(list, textures, ERR_MISSING)
        return Result(list.map { if (it.id == id) it.copy(title = BrushExchange.cleanTitle(title, it.title)) else it }, textures, selected = id)
    }

    /** Удаление; текстуры, на которые больше никто не ссылается, тоже уходят. */
    fun delete(list: List<BrushPreset>, textures: Map<String, BrushTexture>, id: String): Result {
        if (list.none { it.id == id }) return Result(list, textures, ERR_MISSING)
        val out = list.filter { it.id != id }
        return Result(out, prune(out, textures), selected = out.firstOrNull()?.id)
    }

    /**
     * Сохранение черновика [draft] (новая или существующая кисть) с текстурами черновика [draftTextures]: параметры
     * проверяются ([BrushExtras.sanitize]), кончик/узор без текстуры выключаются, бюджет текстур - [BrushTextures.BUDGET_BYTES].
     */
    fun save(list: List<BrushPreset>, textures: Map<String, BrushTexture>, draft: BrushPreset, draftTextures: Map<String, BrushTexture>): Result {
        val exists = list.any { it.id == draft.id }
        if (!exists && list.size >= BrushExchange.MAX_BRUSHES) return Result(list, textures, ERR_FULL)
        val all = textures + draftTextures
        var e = BrushExtras.sanitize(draft.params.ext, SpeedThickness.maxFor(draft.params))
        // 0.8.18: встроенный кончик (хайлайтер, гуашь, уголь) всегда доступен - не выключается и не хранится в настройках
        if (e.tipId != null && all[e.tipId] == null && !BuiltinBrushTextures.isBuiltin(e.tipId)) e = e.copy(tipId = null)
        if (e.patternId != null && all[e.patternId] == null && !BuiltinBrushTextures.isBuiltin(e.patternId)) e = e.copy(patternId = null)
        val id = if (BrushExchange.isCustom(draft.id) && draft.id != BrushExchange.ID_PREFIX) draft.id else BrushExchange.freshId(list.map { it.id }.toSet() + BrushPresets.all().map { it.id })
        val fixed = BrushPreset(id, BrushExchange.cleanTitle(draft.title, BrushExchange.suggestName(draft.params, list)),
            draft.params.copy(presetId = id, color = BrushParams().color, ext = e))
        val out = if (list.any { it.id == id }) list.map { if (it.id == id) fixed else it } else list + fixed
        val tex = prune(out, all)
        if (BrushTextures.encodedSize(tex.values) > BrushTextures.BUDGET_BYTES) return Result(list, textures, TextureError.BUDGET.ru)
        return Result(out, tex, selected = id)
    }

    /** «Сбросить кисть»: все расширенные параметры по умолчанию (штрих как у обычной кисти 0.2). */
    fun reset(p: BrushParams): BrushParams = p.copy(ext = BrushExtras.resetOf(p.ext))

    /**
     * 0.3.2: «Сбросить кисть» - все параметры, которые меняет конструктор, к значениям по умолчанию: толщина,
     * непрозрачность, жёсткость, интервал, соотношение сторон, нажим → толщина, скрытое сужение пресета (taperPx) и
     * все расширенные. Раньше сбрасывались только расширенные - «Интервал», «Жёсткость», «Толщина» оставались прежними,
     * и казалось, что сброс не работает. Режим (кисть/ластик), цвет, форма, зерно и пресет-основа сохраняются.
     */
    fun resetAll(p: BrushParams): BrushParams {
        val d = BrushParams()
        return p.copy(size = d.size, spacing = d.spacing, minSizePercent = d.minSizePercent, flow = d.flow, opacity = d.opacity,
            hardness = d.hardness, roundness = d.roundness, taperPx = d.taperPx, ext = BrushExtras.resetOf(p.ext))
    }

    /** Только используемые текстуры. */
    fun prune(list: List<BrushPreset>, textures: Map<String, BrushTexture>): Map<String, BrushTexture> {
        val used = BrushExchange.referencedTextures(list)
        return textures.filterKeys { it in used }
    }
}

/**
 * Песочница конструктора: штампы пробных мазков копятся здесь (не в проекте) и рисуются во временную цель GPU.
 * Предел [maxDabs] - защита памяти: переполненная песочница не принимает новые штампы, пока её не очистят.
 *
 * 0.3.2: размер цели следует за размером поля на экране ([fitSize], [resize]) - картинка рисуется пиксель в пиксель,
 * без растягивания 640x360 в «кашу» на плотных экранах; предел площади [MAX_PIXELS] держит память и чтение с GPU.
 * Каждый мазок помнит, с какого штампа начался ([beginStroke], [strokeStarts]): мазки запекаются по одному, как на
 * холсте, - видны непрозрачность штриха и режим смешивания (мазок поверх мазка). Точки касания мазков тоже хранятся
 * ([record], [replay]): после любого ползунка пробные мазки пересчитываются новой кистью - видно, что меняет параметр.
 */
class BrushSandbox(width: Int = 640, height: Int = 360, private val maxDabs: Int = 40000) {
    companion object {
        /** Предел площади цели: 1.5 Мп (6 МБ RGBA) - и для памяти, и для чтения пикселей с GPU на каждый кадр мазка. */
        const val MAX_PIXELS = 1_500_000
        const val MAX_SIDE = 2048
        const val MIN_SIDE = 64
        const val MAX_STROKES = 4096
        /** Предел хранимых точек касания (x, y, нажим, время): больше - новые мазки не записываются для пересчёта. */
        const val MAX_POINTS = 200_000

        /** Зерно разброса мазка [i]: пересчёт даёт те же случайные штампы, что и при рисовании. */
        fun seedFor(i: Int): Int = i * 7919 + 17

        /**
         * Размер цели под поле [viewW] x [viewH] px экрана: пиксель в пиксель, пропорции поля, площадь не больше
         * [maxPixels], сторона в [MIN_SIDE]..[MAX_SIDE]. Неверный размер поля - null (оставить прежний).
         */
        fun fitSize(viewW: Float, viewH: Float, maxPixels: Int = MAX_PIXELS): IntArray? {
            if (!(viewW.isFinite() && viewH.isFinite()) || viewW < 1f || viewH < 1f) return null
            var k = 1.0
            val area = viewW.toDouble() * viewH
            if (area > maxPixels) k = kotlin.math.sqrt(maxPixels / area)
            val side = maxOf(viewW, viewH) * k
            if (side > MAX_SIDE) k *= MAX_SIDE / side
            val w = (viewW * k).toInt().coerceIn(MIN_SIDE, MAX_SIDE)
            val h = (viewH * k).toInt().coerceIn(MIN_SIDE, MAX_SIDE)
            return intArrayOf(w, h)
        }
    }

    var width: Int = width.coerceAtLeast(1)
        private set
    var height: Int = height.coerceAtLeast(1)
        private set
    private var data = FloatArray(DabStroker.STRIDE * 1024)
    var count = 0
        private set
    private var starts = IntArray(64)
    private var strokes = 0
    val full: Boolean get() = count >= maxDabs

    /** Точки касания одного мазка: x, y, нажим (уже после кривой), время мс от начала мазка. */
    private class Input(val stylus: Boolean) { var pts = FloatArray(64); var n = 0 }
    private val inputs = ArrayList<Input>()
    private var points = 0
    /** Сколько мазков можно пересчитать (все записаны целиком). */
    val replayable: Boolean get() = inputs.isNotEmpty() && !inputsTruncated
    private var inputsTruncated = false
    private var strokeT0 = 0L
    val strokeCount: Int get() = inputs.size

    /**
     * Точка касания для пересчёта: [first] - начало мазка ([stylus] - пером), время [timeMs] - абсолютное (мс).
     * Сверх [MAX_POINTS] точки не пишутся, и пересчёт выключается (мазки остаются как нарисованы).
     */
    fun record(first: Boolean, stylus: Boolean, x: Float, y: Float, pressure: Float, timeMs: Long) {
        if (inputsTruncated) return
        if (points >= MAX_POINTS || (first && inputs.size >= MAX_STROKES)) { inputsTruncated = true; return }
        if (first) { inputs += Input(stylus); strokeT0 = timeMs }
        val inp = inputs.lastOrNull() ?: return
        if ((inp.n + 1) * 4 > inp.pts.size) inp.pts = inp.pts.copyOf(inp.pts.size * 2)
        val o = inp.n * 4
        inp.pts[o] = x; inp.pts[o + 1] = y; inp.pts[o + 2] = pressure; inp.pts[o + 3] = (timeMs - strokeT0).toFloat()
        inp.n++; points++
    }

    /**
     * Пересчёт всех мазков новой кистью: [make] даёт движок для мазка (перо ли, номер мазка). Штампы и мазки
     * заменяются, точки касания остаются. false - пересчитывать нечего или песочница переполнилась (обрезано).
     */
    fun replay(make: (stylus: Boolean, index: Int) -> DabStroker): Boolean {
        if (!replayable) return false
        count = 0; strokes = 0
        var ok = true
        for ((i, inp) in inputs.withIndex()) {
            if (inp.n == 0) continue
            val st = make(inp.stylus, i)
            beginStroke()
            ok = add(st.begin(inp.pts[0], inp.pts[1], inp.pts[2], inp.pts[3].toLong())) && ok
            for (k in 1 until inp.n) {
                val o = k * 4
                ok = add(st.add(inp.pts[o], inp.pts[o + 1], inp.pts[o + 2], inp.pts[o + 3].toLong())) && ok
            }
            ok = add(st.end()) && ok
        }
        return ok
    }

    /**
     * Новый размер цели (поворот экрана, другое окно). Штампы сбрасываются, записанные точки касания масштабируются
     * в новые координаты - [replay] нарисует те же мазки на новом месте. false - размер тот же или неверный.
     */
    fun resize(w: Int, h: Int): Boolean {
        if (w < 1 || h < 1 || (w == width && h == height)) return false
        val sx = w.toFloat() / width
        val sy = h.toFloat() / height
        width = w; height = h
        count = 0; strokes = 0
        if (inputsTruncated) { inputs.clear(); points = 0; inputsTruncated = false }
        else for (inp in inputs) for (k in 0 until inp.n) { inp.pts[k * 4] *= sx; inp.pts[k * 4 + 1] *= sy }
        return true
    }

    /** Начало мазка: следующие штампы - новый мазок (запекается отдельно). Пустой прошлый мазок не копится. */
    fun beginStroke() {
        if (strokes > 0 && starts[strokes - 1] == count) return
        if (strokes >= MAX_STROKES) return   // дальше мазки сливаются с последним - память не растёт
        if (strokes == starts.size) starts = starts.copyOf(starts.size * 2)
        starts[strokes++] = count
    }

    /** Индексы первых штампов мазков (по возрастанию; первый - 0). */
    fun strokeStarts(): IntArray {
        if (count == 0) return IntArray(0)
        val list = ArrayList<Int>(strokes + 1)
        if (strokes == 0 || starts[0] != 0) list += 0
        for (i in 0 until strokes) if (starts[i] < count && (list.isEmpty() || starts[i] > list.last())) list += starts[i]
        return list.toIntArray()
    }

    /** Добавляет штампы; false - песочница заполнена (лишнее отброшено). */
    fun add(dabs: FloatArray): Boolean {
        val n = dabs.size / DabStroker.STRIDE
        if (n == 0) return true
        val room = maxDabs - count
        val take = minOf(n, room.coerceAtLeast(0))
        if (take > 0) {
            val need = (count + take) * DabStroker.STRIDE
            if (need > data.size) data = data.copyOf(maxOf(need, data.size * 2))
            System.arraycopy(dabs, 0, data, count * DabStroker.STRIDE, take * DabStroker.STRIDE)
            count += take
        }
        return take == n
    }

    fun clear() { count = 0; strokes = 0; inputs.clear(); points = 0; inputsTruncated = false }

    fun snapshot(): FloatArray = data.copyOf(count * DabStroker.STRIDE)

    /**
     * Точка касания в области [viewW] x [viewH] (картинка песочницы вписана с сохранением пропорций и по центру) ->
     * пиксели песочницы; null - мимо картинки или неверный размер области.
     */
    fun toSandbox(x: Float, y: Float, viewW: Float, viewH: Float): Pair<Float, Float>? {
        if (!(viewW > 0f && viewH > 0f) || !x.isFinite() || !y.isFinite()) return null
        val k = minOf(viewW / width, viewH / height)
        val ox = (viewW - width * k) / 2f; val oy = (viewH - height * k) / 2f
        val sx = (x - ox) / k; val sy = (y - oy) / k
        if (sx < -1f || sy < -1f || sx > width + 1f || sy > height + 1f) return null
        return sx.coerceIn(0f, width.toFloat()) to sy.coerceIn(0f, height.toFloat())
    }

    /** Экранных px в пикселе песочницы (для единицы скорости). */
    fun scale(viewW: Float, viewH: Float): Float = if (viewW > 0f && viewH > 0f) minOf(viewW / width, viewH / height) else 1f
}
