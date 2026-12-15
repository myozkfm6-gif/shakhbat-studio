package com.vibetoon.domain.anim

/**
 * 0.8.8 (Бета): 2D-контроллер параметров (как в Live2D / Keyflow) поверх сетки Mesh.
 *
 * У контроллера две оси (например «form» × «open» для рта или «X» × «Y» для зрачка). Каждая ось хранится отдельно:
 * своё имя, число делений, подписи узлов, текущее значение 0..1 и свои ключи таймлайна. [ParamPad.linked] только
 * переключает вид (одна 2D-площадка или два независимых ползунка) - пересчёта нет, ключи и формы не трогаются.
 *
 * Формы лежат в узлах сетки [ParamPad.shapes] как смещения вершин от исходной сетки: ΔV = V_k − V0 (2 числа на
 * вершину, доли слоя - как у смещений [MeshMath]). Итог на кадре всегда считается заново: V = V0 + ΔV(u, v), поэтому
 * ничего не накапливается. Всё в этом файле - чистый Kotlin без Android: проверяется юнит-тестами.
 */
class PadAxis(
    val name: String,
    /** Число делений (отрезков): узлов на оси = divisions + 1. Ось X: 1..[ParamPad.MAX_DIV]; ось Y: 0 - одна ось. */
    val divisions: Int,
    /** Подписи узлов (может быть короче числа узлов; пустая строка - без подписи). */
    val labels: List<String> = emptyList(),
    /** Значение без ключей таймлайна, 0..1. */
    val value: Float = 0f,
    /** Ключи таймлайна этой оси, по возрастанию кадра, без повторов кадра. */
    val keys: List<PadKey> = emptyList()
) {
    val nodes: Int get() = divisions + 1

    fun label(i: Int): String = labels.getOrNull(i).orEmpty()

    fun copy(name: String = this.name, divisions: Int = this.divisions, labels: List<String> = this.labels,
             value: Float = this.value, keys: List<PadKey> = this.keys) = PadAxis(name, divisions, labels, value, keys)

    /** Значение оси на кадре: есть ключи - по ним (гладко, без выбросов за 0..1), нет - [value]. */
    fun valueAt(frame: Float): Float = if (keys.isEmpty()) ParamPadMath.clamp01(value) else ParamPadMath.keyValue(keys, frame)

    fun keyAt(frame: Int): PadKey? { for (i in keys.indices) if (keys[i].frame == frame) return keys[i]; return null }

    fun withKey(frame: Int, v: Float): PadAxis {
        // 0.8.15: перезапись значения ключа сохраняет его кривую (переход к следующему ключу)
        val old = keyAt(frame)
        val k = if (old == null) PadKey(frame, ParamPadMath.clamp01(v)) else old.copy(value = ParamPadMath.clamp01(v))
        val out = ArrayList<PadKey>(keys.size + 1)
        var put = false
        for (e in keys) {
            if (!put && e.frame >= frame) { out += k; put = true }
            if (e.frame != frame) out += e
        }
        if (!put) out += k
        return copy(keys = out)
    }

    fun withoutKey(frame: Int): PadAxis = if (keyAt(frame) == null) this else copy(keys = keys.filter { it.frame != frame })

    override fun equals(other: Any?): Boolean = other is PadAxis && name == other.name && divisions == other.divisions &&
        labels == other.labels && value == other.value && keys == other.keys

    override fun hashCode(): Int = ((name.hashCode() * 31 + divisions) * 31 + labels.hashCode()) * 31 + keys.hashCode()
}

/**
 * Ключ таймлайна оси. 0.8.15: [ease] - переход к СЛЕДУЮЩЕМУ ключу ([PadEase]); по умолчанию [PadEase.SMOOTH] - прежняя
 * монотонная кубическая (старые проекты выглядят как раньше). [curve] - своя кривая ([Curve.toList]) для [PadEase.CUSTOM].
 */
data class PadKey(val frame: Int, val value: Float, val ease: Int = PadEase.SMOOTH, val curve: List<Float>? = null) {
    /** Своя кривая, разобранная один раз на ключ (горячий путь кадра не разбирает список); не входит в equals. */
    val parsed: Curve? by lazy(LazyThreadSafetyMode.PUBLICATION) { if (ease == PadEase.CUSTOM) Curve.parse(curve) else null }
}

/**
 * 0.8.15: переход ключа оси 2D-контроллера к следующему ключу - те же виды, что у обычных ключей: плавно (монотонная
 * кубическая по соседним ключам), линейно, Hold (держится до следующего ключа), плавный разгон / торможение / оба и
 * своя кривая из редактора «График…» (может перелетать между значениями; за пределы оси 0..1 значение не выходит).
 */
object PadEase {
    const val SMOOTH = 0
    const val LINEAR = 1
    const val HOLD = 2
    const val EASE_IN = 3
    const val EASE_OUT = 4
    const val EASE_IN_OUT = 5
    const val CUSTOM = 6

    fun valid(e: Int): Boolean = e in SMOOTH..CUSTOM

    /** Доля пути сегмента ключа [k] на доле времени [t] (кроме [SMOOTH] - его считает [ParamPadMath.keyValue]). */
    fun fraction(k: PadKey, t: Float): Float {
        val x = if (t.isNaN() || t < 0f) 0f else if (t > 1f) 1f else t
        return when (k.ease) {
            LINEAR -> x
            HOLD -> if (x >= 1f) 1f else 0f
            EASE_IN -> EasingType.EASE_IN.apply(x)
            EASE_OUT -> EasingType.EASE_OUT.apply(x)
            EASE_IN_OUT -> EasingType.EASE_IN_OUT.apply(x)
            CUSTOM -> k.parsed?.evalFast(x) ?: x
            else -> x
        }
    }

    /** Пресет обычных ключей -> переход ключа оси (одни и те же кнопки для всех ключей). */
    fun fromEasing(e: EasingType): Int = when (e) {
        EasingType.LINEAR -> LINEAR
        EasingType.EASE_IN -> EASE_IN
        EasingType.EASE_OUT -> EASE_OUT
        EasingType.EASE_IN_OUT -> EASE_IN_OUT
        EasingType.STEP -> HOLD
    }

    /** Кривая для редактора «График…»: своя или кривая пресета (плавно и Hold показываются линией). */
    fun curveOf(k: PadKey): Curve = when (k.ease) {
        CUSTOM -> k.parsed ?: Curve.LINEAR
        EASE_IN -> Curve.of(EasingType.EASE_IN)
        EASE_OUT -> Curve.of(EasingType.EASE_OUT)
        EASE_IN_OUT -> Curve.of(EasingType.EASE_IN_OUT)
        else -> Curve.LINEAR
    }

    /** Короткое имя для кнопок и подсказок (переводится через i18n по русскому ключу). */
    fun title(e: Int): String = when (e) {
        LINEAR -> "Линейно"
        HOLD -> "Hold"
        EASE_IN -> "Плавное начало"
        EASE_OUT -> "Плавный конец"
        EASE_IN_OUT -> "Плавно в начале и в конце"
        CUSTOM -> "Своя кривая"
        else -> "Плавно"
    }
}

/**
 * Привязанный к контроллеру слой с сеткой Mesh и его формы по узлам контроллера: ΔV_{m,k} = V_{m,k} − V_{m,0} для этого
 * слоя (у губ, зубов, кожи - своё число вершин и своя геометрия, поэтому у каждого слоя свои массивы). [vertexCount] -
 * сетка, под которую записаны формы (другая сетка - формы слоя не действуют, ничего не ломается). Неизменяемый.
 */
class PadTarget(
    val layer: Int,
    val vertexCount: Int = 0,
    /** Индекс - узел контроллера; null - у слоя нет формы в этом узле. Массивы не изменяются после записи. */
    val shapes: List<FloatArray?> = emptyList(),
    /**
     * 0.8.12: трансформация слоя в узлах (инструмент «Трансформация» при открытом контроллере): [PadXf.SIZE] чисел -
     * Δx, Δy (пиксели), ln sx, ln sy (логарифм масштаба), Δθ (радианы) от нейтрали. null - у слоя нет трансформации в
     * узле (берётся от соседних узлов с трансформацией). Слой без сетки может иметь только трансформации.
     */
    val xforms: List<FloatArray?> = emptyList()
) {
    fun shape(n: Int): FloatArray? = shapes.getOrNull(n)

    /** 0.8.12: трансформация слоя в узле [n] или null. */
    fun xform(n: Int): FloatArray? = xforms.getOrNull(n)?.takeIf { it.size >= PadXf.SIZE }

    fun isKeyed(n: Int): Boolean = shapes.getOrNull(n) != null || xform(n) != null

    /** Число узлов с формой сетки этого слоя (считается один раз). */
    val keyedCount: Int = shapes.count { it != null }

    /** 0.8.12: число узлов с трансформацией этого слоя. */
    val xfCount: Int = xforms.count { it != null && it.size >= PadXf.SIZE }

    /** Формы подходят к сетке из [count] вершин. */
    fun fits(count: Int): Boolean = count > 0 && vertexCount == count

    /** Форма узла [n] (сетка из [count] вершин); первая форма под новую сетку убирает формы прежней сетки этого слоя. */
    fun withShape(n: Int, nodeCount: Int, delta: FloatArray?, count: Int): PadTarget {
        if (n !in 0 until nodeCount) return this
        val list = ArrayList<FloatArray?>(nodeCount)
        for (i in 0 until nodeCount) list += shapes.getOrNull(i)
        if (delta != null && vertexCount != count) for (i in list.indices) list[i] = null
        list[n] = delta
        return PadTarget(layer, if (delta != null) count else vertexCount, list, xforms)
    }

    /**
     * 0.8.12: трансформация узла [n]. [restAt] - узлы контроллера с ключами: у слоя, у которого трансформаций ещё не
     * было, в этих узлах ставится нейтраль (нули), иначе единственная трансформация держалась бы по всей площадке
     * (зубы опустились бы и при закрытом рте). null - убрать трансформацию узла.
     */
    fun withXform(n: Int, nodeCount: Int, xf: FloatArray?, restAt: (Int) -> Boolean = { false }): PadTarget {
        if (n !in 0 until nodeCount) return this
        val list = ArrayList<FloatArray?>(nodeCount)
        for (i in 0 until nodeCount) list += xform(i)
        if (xf != null && xfCount == 0) for (i in 0 until nodeCount) if (i != n && restAt(i)) list[i] = FloatArray(PadXf.SIZE)
        list[n] = xf?.let { PadXf.clean(it) }
        return PadTarget(layer, vertexCount, shapes, list)
    }

    fun withShapes(list: List<FloatArray?>): PadTarget = PadTarget(layer, vertexCount, list, xforms)

    /** 0.8.12: те же формы, другие трансформации узлов. */
    fun withXforms(list: List<FloatArray?>): PadTarget = PadTarget(layer, vertexCount, shapes, list)

    override fun equals(other: Any?): Boolean {
        if (other !is PadTarget) return false
        if (layer != other.layer || vertexCount != other.vertexCount) return false
        return same(shapes, other.shapes) && same(xforms, other.xforms)
    }

    private fun same(x: List<FloatArray?>, y: List<FloatArray?>): Boolean {
        val n = maxOf(x.size, y.size)
        for (i in 0 until n) {
            val a = x.getOrNull(i); val b = y.getOrNull(i)
            if (a === b) continue
            if (a == null || b == null || !a.contentEquals(b)) return false
        }
        return true
    }

    override fun hashCode(): Int = layer * 31 + vertexCount
}

/**
 * Контроллер: id, имя, привязанные слои с сеткой ([targets], упорядочены, без повторов), оси, связаны ли оси.
 * Ключ узла n = iy * x.nodes + ix - это набор форм всех привязанных слоёв в этом узле ([keyShapes]): один ADD KEY
 * записывает сразу губы, зубы, кожу... Неизменяемый: правки возвращают новый объект (Undo/Redo - по ссылкам).
 *
 * Для совместимости с одним слоем: [layer], [vertexCount], [fits], [shape] и withShape(n, ...) относятся к первому
 * привязанному слою.
 */
class ParamPad(
    val id: Int,
    val name: String,
    val targets: List<PadTarget>,
    val x: PadAxis,
    val y: PadAxis,
    val linked: Boolean = true,
    /** 0.8.15: цвет метки контроллера (ARGB; 0 - по умолчанию из палитры [PadColors]): ключи на таймлайне этого цвета. */
    val color: Int = 0,
    /** 0.8.15: папка контроллера ([ParamFolder.id]; -1 - без папки). */
    val folder: Int = -1
) {
    val nodeCount: Int get() = x.nodes * y.nodes

    fun node(ix: Int, iy: Int): Int = iy * x.nodes + ix

    /** Id привязанных слоёв по порядку. */
    val layers: List<Int> = targets.map { it.layer }

    /** Первый привязанный слой (-1 - слоёв нет). */
    val layer: Int get() = targets.firstOrNull()?.layer ?: -1
    val vertexCount: Int get() = targets.firstOrNull()?.vertexCount ?: 0
    fun fits(count: Int): Boolean = targets.firstOrNull()?.fits(count) == true
    fun shape(n: Int): FloatArray? = targets.firstOrNull()?.shape(n)

    /** Привязанный слой [layer] или null (поиск без выделений - горячий путь). */
    fun target(layer: Int): PadTarget? {
        for (i in targets.indices) { val t = targets[i]; if (t.layer == layer) return t }
        return null
    }

    /** Узлы, где хоть у одного слоя есть форма (считается один раз). */
    private val keyedNodes: BooleanArray = BooleanArray(x.nodes * y.nodes).also { k ->
        for (t in targets) for (i in k.indices) if (t.isKeyed(i)) k[i] = true
    }

    /** В узле [n] есть ключ (форма хотя бы одного привязанного слоя). */
    fun isKeyed(n: Int): Boolean = n in keyedNodes.indices && keyedNodes[n]

    /** Число узлов с ключом. */
    val keyedCount: Int = keyedNodes.count { it }

    /** Сколько привязанных слоёв имеют форму в узле [n]. */
    fun layersKeyedAt(n: Int): Int { var c = 0; for (t in targets) if (t.isKeyed(n)) c++; return c }

    /** Ключ узла [n] как карта «слой -> ΔV» (perLayerDelta; вне горячего пути). */
    fun keyShapes(n: Int): Map<Int, FloatArray> {
        val m = LinkedHashMap<Int, FloatArray>()
        for (t in targets) t.shape(n)?.let { m[t.layer] = it }
        return m
    }

    fun copy(name: String = this.name, targets: List<PadTarget> = this.targets, x: PadAxis = this.x, y: PadAxis = this.y,
             linked: Boolean = this.linked, color: Int = this.color, folder: Int = this.folder) =
        ParamPad(id, name, targets, x, y, linked, color, folder)

    /** Форма слоя [layer] в узле [n]; слоя нет среди привязанных - без изменений. */
    fun withShape(layer: Int, n: Int, delta: FloatArray?, count: Int): ParamPad {
        if (n !in 0 until nodeCount) return this
        var hit = false
        val out = targets.map { if (it.layer == layer) { hit = true; it.withShape(n, nodeCount, delta, count) } else it }
        return if (hit) copy(targets = out) else this
    }

    /** Форма первого привязанного слоя (совместимость с одним слоем). */
    fun withShape(n: Int, delta: FloatArray?, count: Int): ParamPad =
        if (targets.isEmpty()) this else withShape(targets[0].layer, n, delta, count)

    /** Удалить ключ узла [n]: формы всех привязанных слоёв в этом узле (0.8.12: и их трансформации). */
    fun withoutNode(n: Int): ParamPad {
        if (!isKeyed(n)) return this
        return copy(targets = targets.map { t ->
            var r = t
            if (r.shape(n) != null) r = r.withShape(n, nodeCount, null, r.vertexCount)
            if (r.xform(n) != null) r = r.withXform(n, nodeCount, null)
            r
        })
    }

    /**
     * 0.8.12: трансформация слоя [layer] в узле [n] (Δx, Δy, ln sx, ln sy, Δθ). У слоя без прежних трансформаций в
     * других узлах с ключами - нейтраль. Слоя нет среди привязанных - без изменений.
     */
    fun withXform(layer: Int, n: Int, xf: FloatArray?): ParamPad {
        if (n !in 0 until nodeCount) return this
        var hit = false
        val out = targets.map { if (it.layer == layer) { hit = true; it.withXform(n, nodeCount, xf) { i -> isKeyed(i) } } else it }
        return if (hit) copy(targets = out) else this
    }

    /** 0.8.12: трансформации узла [n] как карта «слой -> (Δx, Δy, ln sx, ln sy, Δθ)» (вне горячего пути). */
    fun keyXforms(n: Int): Map<Int, FloatArray> {
        val m = LinkedHashMap<Int, FloatArray>()
        for (t in targets) t.xform(n)?.let { m[t.layer] = it }
        return m
    }

    /** Привязать слой (в конец списка); уже привязан или слоёв максимум - без изменений. */
    fun withLayer(layer: Int): ParamPad =
        if (layer < 0 || target(layer) != null || targets.size >= MAX_LAYERS) this else copy(targets = targets + PadTarget(layer))

    /**
     * 0.8.10: привязать слой с сеткой из [count] вершин к контроллеру, у которого уже есть ключи. Пока эти ключи
     * записывались, слой был виден в исходном виде - поэтому в каждом узле с ключом он получает форму «без изменений»
     * (ΔV = 0). Раньше у слоя оставался единственный ключ (тот, что записали после привязки), и этот ключ держался по
     * всей площадке: рот открывался и больше не закрывался, как ни двигай точку.
     */
    fun withRestLayer(layer: Int, count: Int): ParamPad {
        val a = withLayer(layer)
        if (a === this || count <= 0 || keyedCount == 0) return a
        val zero = FloatArray(count * 2)
        val nc = nodeCount
        return a.copy(targets = a.targets.map { t ->
            if (t.layer != layer) t else PadTarget(layer, count, List(nc) { n -> if (isKeyed(n)) zero else null }, t.xforms)
        })
    }

    /** Отвязать слой: его формы уходят вместе с ним (Undo вернёт), формы других слоёв не трогаются. */
    fun withoutLayer(layer: Int): ParamPad = if (target(layer) == null) this else copy(targets = targets.filter { it.layer != layer })

    /** Связать/развязать оси: меняется только вид; значения осей, ключи таймлайна и формы - те же объекты. */
    fun withLinked(on: Boolean): ParamPad = if (on == linked) this else copy(linked = on)

    override fun equals(other: Any?): Boolean = other is ParamPad && id == other.id && name == other.name && x == other.x &&
        y == other.y && linked == other.linked && targets == other.targets && color == other.color && folder == other.folder

    override fun hashCode(): Int = (id * 31 + name.hashCode()) * 31 + layers.hashCode()

    companion object {
        const val MAX_DIV = 8
        const val MAX_PADS = 32
        /** Слоёв на один контроллер (рот из 6-10 слоёв помещается с запасом). */
        const val MAX_LAYERS = 24
        /** Ключ переключателя «Бета» в настройках приложения (vt_app). */
        const val PREF = "beta_param_pad"
        const val MAX_NODES = (MAX_DIV + 1) * (MAX_DIV + 1)
        /** Точка нового контроллера: внизу посередине (form - центр, open - закрыто), как нейтральный рот в Live2D. */
        const val START_U = 0.5f
        const val START_V = 0f

        fun create(id: Int, name: String, layer: Int, xName: String = "X", yName: String = "Y", xDiv: Int = 2, yDiv: Int = 2): ParamPad =
            create(id, name, if (layer >= 0) listOf(layer) else emptyList(), xName, yName, xDiv, yDiv)

        fun create(id: Int, name: String, layers: List<Int>, xName: String = "X", yName: String = "Y", xDiv: Int = 2, yDiv: Int = 2): ParamPad {
            val xa = PadAxis(xName, xDiv.coerceIn(1, MAX_DIV), value = START_U)
            val ya = PadAxis(yName, yDiv.coerceIn(0, MAX_DIV), value = START_V)
            val ts = layers.filter { it >= 0 }.distinct().take(MAX_LAYERS).map { PadTarget(it) }
            return ParamPad(id, name, ts, xa, ya)
        }
    }
}

/**
 * 0.8.9 (Бета): готовые наборы параметров, как в Live2D: «Рот» (Mouth Form × Mouth Open), «Гласные» (MOUTH A/I/U/E/O
 * на одной оси), «Глаз» (Eyeball X × Eyeball Y), «Ползунок» (одна ось 0..1) и «Свой 2D» (X × Y, 3×3). Имена осей и
 * подписи узлов потом свободно меняются («Оси и деления…», «Подпись узла…»). Старт точки - нейтраль набора: у рта и
 * своего 2D - внизу посередине (рот закрыт), у глаза - в центре (взгляд прямо), у одной оси - в начале.
 */
enum class PadPreset(val title: String, val xName: String, val xDiv: Int, val xLabels: List<String>,
                     val yName: String, val yDiv: Int, val yLabels: List<String>, val startU: Float, val startV: Float) {
    CUSTOM("Свой 2D (X × Y)", "X", 2, emptyList(), "Y", 2, emptyList(), ParamPad.START_U, ParamPad.START_V),
    MOUTH("Рот: Mouth Form × Mouth Open", "Mouth Form", 2, listOf("-1", "0", "1"), "Mouth Open", 1, listOf("0", "1"), 0.5f, 0f),
    VOWELS("Гласные: MOUTH A I U E O", "Vowel", 5, listOf("—", "A", "I", "U", "E", "O"), "", 0, emptyList(), 0f, 0f),
    EYEBALL("Глаз: Eyeball X × Eyeball Y", "Eyeball X", 2, listOf("-1", "0", "1"), "Eyeball Y", 2, listOf("-1", "0", "1"), 0.5f, 0.5f),
    SLIDER("Ползунок: одна ось 0..1", "Param", 1, listOf("0", "1"), "", 0, emptyList(), 0f, 0f),
    /** 0.8.16: ползунок с опорной точкой в центре (как параметры Live2D −1..0..1: HEART_EYES, брови, наклон). */
    SLIDER_CENTER("Ползунок с центром: −1..0..1", "Param", 2, listOf("-1", "0", "1"), "", 0, emptyList(), 0.5f, 0f);

    /** Новый контроллер набора с привязанными слоями [layers]. Имя по умолчанию - название набора без пояснения. */
    fun create(id: Int, name: String, layers: List<Int>): ParamPad {
        val base = ParamPad.create(id, name, layers, xName, yName.ifEmpty { "Y" }, xDiv, yDiv)
        return base.copy(x = base.x.copy(labels = xLabels.take(base.x.nodes), value = ParamPadMath.clamp01(startU)),
            y = base.y.copy(labels = yLabels.take(base.y.nodes), value = if (base.y.divisions == 0) 0f else ParamPadMath.clamp01(startV)))
    }

    /** Короткое имя для контроллера: до двоеточия. */
    val shortName: String get() = title.substringBefore(':').substringBefore(" (")
}

/** Математика контроллера: веса узлов (3 шага), ключи таймлайна, смена сетки делений. Без выделений памяти в горячем пути. */
object ParamPadMath {
    /** Точка ближе этой доли деления к узлу считается стоящей на узле (погрешность float). */
    const val NODE_EPS = 1e-4f
    /** Отпускание пальца ближе этой доли деления к узлу примагничивает точку к узлу. */
    const val SNAP = 0.18f

    fun clamp01(v: Float): Float = if (v.isNaN()) 0f else if (v < 0f) 0f else if (v > 1f) 1f else v

    /** Координата на оси в делениях (0..div) с прилипанием к узлу при погрешности float. */
    fun grid(v: Float, div: Int): Float {
        if (div <= 0) return 0f
        val g = clamp01(v) * div
        val r = Math.round(g).toFloat()
        return if (kotlin.math.abs(g - r) < NODE_EPS) r else g
    }

    /** Ближайший узел оси, если значение стоит на нём (с допуском [tol] деления); иначе -1. */
    fun nodeOnAxis(v: Float, div: Int, tol: Float = NODE_EPS): Int {
        if (div <= 0) return 0
        val g = clamp01(v) * div
        val r = Math.round(g)
        return if (kotlin.math.abs(g - r) <= tol) r else -1
    }

    /** Узел, на котором стоит точка (u, v), или -1. */
    fun nodeAt(pad: ParamPad, u: Float, v: Float, tol: Float = NODE_EPS): Int {
        val ix = nodeOnAxis(u, pad.x.divisions, tol); if (ix < 0) return -1
        val iy = nodeOnAxis(v, pad.y.divisions, tol); if (iy < 0) return -1
        return pad.node(ix, iy)
    }

    /** Значение, примагниченное к ближайшему узлу оси, если оно ближе [SNAP] деления. */
    fun snap(v: Float, div: Int): Float {
        if (div <= 0) return 0f
        val g = clamp01(v) * div
        val r = Math.round(g)
        return if (kotlin.math.abs(g - r) <= SNAP) r.toFloat() / div else clamp01(v)
    }

    /**
     * Веса узлов в точке (u, v), сумма = 1 (или все 0, если ключей нет - тогда возвращается false).
     * [keyed] - есть ли у узла ключ формы (nx * ny), [w] - выход (не меньше nx * ny).
     *  1) точка на узле с ключом - этот узел точно (вес 1);
     *  2) ячейка со всеми ключами по углам - билинейно;
     *  3) иначе - раздельная интерполяция вдоль осей: в каждой строке (столбце) - между ближайшими ключами слева и справа,
     *     пустые строки (столбцы) заполняются по расстоянию до ближайших строк с ключами; за краем - ближайший ключ.
     *     Считаются оба порядка (сначала X, затем Y и наоборот) и усредняются - результат не зависит от того, какая
     *     ось «первая». Веса неотрицательны и нормированы, деления на ноль нет, координаты зажаты в сетку.
     *  2б) (0.8.15) три ключа в углах ячейки - четвёртый достраивается параллелограммом; вес противоположного угла
     *     может быть отрицательным (не меньше −1), сумма по-прежнему 1.
     */
    fun weights(nx: Int, ny: Int, keyed: BooleanArray, u: Float, v: Float, w: FloatArray): Boolean {
        val n = nx * ny
        for (i in 0 until n) w[i] = 0f
        if (nx <= 0 || ny <= 0) return false
        var any = false
        for (i in 0 until n) if (keyed[i]) { any = true; break }
        if (!any) return false
        val gx = grid(u, nx - 1); val gy = grid(v, ny - 1)
        val ix0 = cell(gx, nx); val iy0 = cell(gy, ny)
        val fx = gx - ix0; val fy = gy - iy0
        // шаг 1: точка на узле с ключом
        if ((fx == 0f || fx == 1f) && (fy == 0f || fy == 1f)) {
            val ix = if (fx == 1f) ix0 + 1 else ix0; val iy = if (fy == 1f) iy0 + 1 else iy0
            val k = iy * nx + ix
            if (keyed[k]) { w[k] = 1f; return true }
        }
        // шаг 2: ячейка с ключами во всех углах (у одной оси - оба конца отрезка)
        val ix1 = if (nx > 1) ix0 + 1 else ix0; val iy1 = if (ny > 1) iy0 + 1 else iy0
        val a = iy0 * nx + ix0; val b = iy0 * nx + ix1; val c = iy1 * nx + ix0; val d = iy1 * nx + ix1
        if (keyed[a] && keyed[b] && keyed[c] && keyed[d]) {
            w[a] += (1f - fx) * (1f - fy); w[b] += fx * (1f - fy)
            w[c] += (1f - fx) * fy; w[d] += fx * fy
            return true
        }
        // шаг 2б (0.8.15): ключи в трёх углах ячейки - четвёртый угол достраивается параллелограммом (D = B + C − A) и
        // дальше билинейно. Так «вверх + вправо» у глаза с ключами-крестом (центр, вверх, вправо) даёт полный сдвиг по
        // обеим осям, а не половину каждого (раньше зрачок по диагонали не доходил до угла). Сумма весов = 1, веса
        // линейны - вершины, трансформации и пины складываются той же суммой Σ w·ΔV.
        if (nx > 1 && ny > 1 && corner3(keyed, a, b, c, d, fx, fy, w)) return true
        // шаг 3: вдоль осей + заполнение по расстоянию
        separable(nx, ny, keyed, gx, gy, w, 0.5f, rowsFirst = true)
        separable(nx, ny, keyed, gx, gy, w, 0.5f, rowsFirst = false)
        normalize(w, n)
        return true
    }

    /**
     * 0.8.15: ровно три угла ячейки с ключами - веса билинейной интерполяции с достроенным углом. Углы: [a] (ix0, iy0),
     * [b] (ix1, iy0), [c] (ix0, iy1), [d] (ix1, iy1). Недостающий угол = сумма двух соседних минус противоположный.
     */
    private fun corner3(keyed: BooleanArray, a: Int, b: Int, c: Int, d: Int, fx: Float, fy: Float, w: FloatArray): Boolean {
        val ka = keyed[a]; val kb = keyed[b]; val kc = keyed[c]; val kd = keyed[d]
        var cnt = 0
        if (ka) cnt++; if (kb) cnt++; if (kc) cnt++; if (kd) cnt++
        if (cnt != 3) return false
        val wa = (1f - fx) * (1f - fy); val wb = fx * (1f - fy); val wc = (1f - fx) * fy; val wd = fx * fy
        when {
            !kd -> { w[a] += wa - wd; w[b] += wb + wd; w[c] += wc + wd }   // D = B + C − A
            !ka -> { w[b] += wb + wa; w[c] += wc + wa; w[d] += wd - wa }   // A = B + C − D
            !kb -> { w[a] += wa + wb; w[d] += wd + wb; w[c] += wc - wb }   // B = A + D − C
            else -> { w[a] += wa + wc; w[d] += wd + wc; w[b] += wb - wc }  // C = A + D − B
        }
        return true
    }

    private fun cell(g: Float, nodes: Int): Int {
        if (nodes <= 1) return 0
        val i = g.toInt()
        return if (i >= nodes - 1) nodes - 2 else if (i < 0) 0 else i
    }

    /** Сумма весов = 1 (защита от погрешности); отрицательных и NaN не бывает, но на всякий случай обнуляются. */
    private fun normalize(w: FloatArray, n: Int) {
        var s = 0f
        for (i in 0 until n) { val x = w[i]; if (x.isNaN() || x < 0f) w[i] = 0f else s += x }
        if (s <= 0f) return
        val inv = 1f / s
        for (i in 0 until n) w[i] *= inv
    }

    /**
     * Один порядок раздельной интерполяции с долей [share]: сначала вдоль «внутренней» оси в каждой линии с ключами,
     * затем вдоль «внешней» оси между ближайшими линиями с ключами (вес по расстоянию), за краем - ближайшая линия.
     */
    private fun separable(nx: Int, ny: Int, keyed: BooleanArray, gx: Float, gy: Float, w: FloatArray, share: Float, rowsFirst: Boolean) {
        val lines = if (rowsFirst) ny else nx          // линии: строки (по Y) или столбцы (по X)
        val along = if (rowsFirst) nx else ny          // узлов вдоль линии
        val gl = if (rowsFirst) gy else gx             // положение среди линий
        val ga = if (rowsFirst) gx else gy             // положение вдоль линии
        // ближайшие линии с ключами снизу (<= gl) и сверху (>= gl)
        var lo = -1; var hi = -1
        for (j in 0 until lines) {
            if (!lineHasKeys(keyed, nx, rowsFirst, j, along)) continue
            if (j <= gl) lo = j
            if (j >= gl && hi < 0) hi = j
        }
        if (lo < 0 && hi < 0) return
        if (lo < 0) lo = hi
        if (hi < 0) hi = lo
        val t = if (hi == lo) 0f else ((gl - lo) / (hi - lo)).coerceIn(0f, 1f)
        addLine(keyed, nx, rowsFirst, lo, along, ga, w, share * (1f - t))
        if (hi != lo) addLine(keyed, nx, rowsFirst, hi, along, ga, w, share * t)
    }

    private fun idx(nx: Int, rowsFirst: Boolean, line: Int, i: Int): Int = if (rowsFirst) line * nx + i else i * nx + line

    private fun lineHasKeys(keyed: BooleanArray, nx: Int, rowsFirst: Boolean, line: Int, along: Int): Boolean {
        for (i in 0 until along) if (keyed[idx(nx, rowsFirst, line, i)]) return true
        return false
    }

    /** Вдоль линии: между ближайшими ключами слева/справа (линейно), за краем - ближайший ключ. */
    private fun addLine(keyed: BooleanArray, nx: Int, rowsFirst: Boolean, line: Int, along: Int, ga: Float, w: FloatArray, share: Float) {
        if (share <= 0f) return
        var lo = -1; var hi = -1
        for (i in 0 until along) {
            if (!keyed[idx(nx, rowsFirst, line, i)]) continue
            if (i <= ga) lo = i
            if (i >= ga && hi < 0) hi = i
        }
        if (lo < 0 && hi < 0) return
        if (lo < 0) lo = hi
        if (hi < 0) hi = lo
        val t = if (hi == lo) 0f else ((ga - lo) / (hi - lo)).coerceIn(0f, 1f)
        w[idx(nx, rowsFirst, line, lo)] += share * (1f - t)
        if (hi != lo) w[idx(nx, rowsFirst, line, hi)] += share * t
    }

    /**
     * Значение оси по ключам таймлайна на (дробном) кадре: до первого и после последнего - держится; между ключами -
     * монотонная кубическая (PCHIP, Фрич-Карлсон): плавно, без выбросов за соседние значения и за 0..1.
     */
    fun keyValue(keys: List<PadKey>, frame: Float): Float {
        val n = keys.size
        if (n == 0) return 0f
        if (n == 1 || frame.isNaN() || frame <= keys[0].frame) return clamp01(keys[0].value)
        if (frame >= keys[n - 1].frame) return clamp01(keys[n - 1].value)
        var i = 0
        while (i < n - 2 && frame >= keys[i + 1].frame) i++
        val k0 = keys[i]; val k1 = keys[i + 1]
        val h = (k1.frame - k0.frame).toFloat()
        if (h <= 0f) return clamp01(k1.value)
        val t = (frame - k0.frame) / h
        val y0 = clamp01(k0.value); val y1 = clamp01(k1.value)
        // 0.8.15: свой переход сегмента (линейно, Hold, разгон/торможение, своя кривая) - без выделений памяти
        if (k0.ease != PadEase.SMOOTH) return clamp01(y0 + (y1 - y0) * PadEase.fraction(k0, t))
        val m0 = tangent(keys, i); val m1 = tangent(keys, i + 1)
        val t2 = t * t; val t3 = t2 * t
        val r = (2 * t3 - 3 * t2 + 1) * y0 + (t3 - 2 * t2 + t) * h * m0 + (-2 * t3 + 3 * t2) * y1 + (t3 - t2) * h * m1
        // монотонность между соседними ключами: результат не выходит за [min, max] двух значений
        val lo = if (y0 < y1) y0 else y1; val hi = if (y0 < y1) y1 else y0
        return if (r < lo) lo else if (r > hi) hi else r
    }

    /** Касательная PCHIP в ключе [k]; на крайних ключах - 0 (плавный старт и остановка). */
    private fun tangent(keys: List<PadKey>, k: Int): Float {
        if (k <= 0 || k >= keys.size - 1) return 0f
        val a = keys[k - 1]; val b = keys[k]; val c = keys[k + 1]
        val h0 = (b.frame - a.frame).toFloat(); val h1 = (c.frame - b.frame).toFloat()
        if (h0 <= 0f || h1 <= 0f) return 0f
        val d0 = (clamp01(b.value) - clamp01(a.value)) / h0
        val d1 = (clamp01(c.value) - clamp01(b.value)) / h1
        if (d0 == 0f || d1 == 0f || (d0 > 0f) != (d1 > 0f)) return 0f
        val w1 = 2 * h1 + h0; val w2 = h1 + 2 * h0
        val m = (w1 + w2) / (w1 / d0 + w2 / d1)
        return if (m.isNaN() || m.isInfinite()) 0f else m
    }

    /**
     * Новое число делений осей: ключи форм переносятся в узел с тем же положением (0..1) или ближайший; значения
     * ключей таймлайна не меняются (они в долях оси). Два ключа в одном узле - null (ключи не теряются молча).
     */
    fun regrid(pad: ParamPad, xDiv: Int, yDiv: Int): ParamPad? {
        val xd = xDiv.coerceIn(1, ParamPad.MAX_DIV); val yd = yDiv.coerceIn(0, ParamPad.MAX_DIV)
        if (xd == pad.x.divisions && yd == pad.y.divisions) return pad
        val nxN = xd + 1; val nyN = yd + 1
        // узел старой сетки -> узел новой (по положению 0..1); два ключа в одном узле - отказ
        val map = IntArray(pad.nodeCount) { -1 }
        val taken = BooleanArray(nxN * nyN)
        for (iy in 0 until pad.y.nodes) for (ix in 0 until pad.x.nodes) {
            val n = pad.node(ix, iy)
            if (!pad.isKeyed(n)) continue
            val fu = if (pad.x.divisions == 0) 0f else ix.toFloat() / pad.x.divisions
            val fv = if (pad.y.divisions == 0) 0f else iy.toFloat() / pad.y.divisions
            val jx = Math.round(fu * xd); val jy = if (yd == 0) 0 else Math.round(fv * yd)
            val k = jy * nxN + jx
            if (taken[k]) return null
            taken[k] = true; map[n] = k
        }
        val targets = pad.targets.map { t ->
            val out = arrayOfNulls<FloatArray>(nxN * nyN)
            val xo = arrayOfNulls<FloatArray>(nxN * nyN)
            for (n in map.indices) { val k = map[n]; if (k >= 0) { t.shape(n)?.let { out[k] = it }; t.xform(n)?.let { xo[k] = it } } }
            // 0.8.12: трансформации узлов переезжают вместе с формами
            PadTarget(t.layer, t.vertexCount, out.toList(), if (t.xfCount == 0) t.xforms else xo.toList())
        }
        fun labels(a: PadAxis, d: Int): List<String> = if (a.labels.isEmpty()) emptyList() else List(d + 1) { i ->
            // подпись остаётся у узла с тем же положением на оси
            val f = if (d == 0) 0f else i.toFloat() / d
            val src = f * a.divisions
            val r = Math.round(src)
            if (kotlin.math.abs(src - r) < 1e-3f) a.label(r) else ""
        }
        return pad.copy(x = pad.x.copy(divisions = xd, labels = labels(pad.x, xd)), y = pad.y.copy(divisions = yd, labels = labels(pad.y, yd)),
            targets = targets)
    }
}

/**
 * Сумма смещений всех контроллеров слоя на кадре: ΔV(u, v) каждого контроллера складываются (рот и глаз на одной сетке).
 * Буферы выделяются один раз на слой и переиспользуются; повторный вызов без изменений (те же объекты контроллеров,
 * те же значения осей) возвращает готовый буфер без пересчёта. Возвращённый массив изменяется следующим вызовом для
 * этого слоя: потребитель копирует его, если хранит ([stamp] меняется при каждом пересчёте).
 */
class ParamPadRig {
    private class LayerState(val layer: Int) {
        var sum = FloatArray(0)
        val w = FloatArray(ParamPad.MAX_NODES)
        val keyed = BooleanArray(ParamPad.MAX_NODES)
        var memoPads = arrayOfNulls<ParamPad>(4)
        var memoU = FloatArray(4)
        var memoV = FloatArray(4)
        var memoN = -1
        var memoCount = -1
        var has = false
        var stamp = 0L
    }

    private var states = arrayOfNulls<LayerState>(4)
    private var used = 0
    /**
     * 0.8.10: номера пересчёта - из одного счётчика, который [clear] не сбрасывает. Раньше после открытия проекта номер
     * слоя начинался заново с 1 и мог совпасть с номером из кэша редактора (тот же слой, те же V0) - сетка показывала
     * старую форму до следующего движения точки.
     */
    private var clock = 0L
    /** Число пересчётов (для тестов «нет пересчёта без изменений»). */
    var computeCount = 0L
        private set

    private fun state(layer: Int): LayerState {
        for (i in 0 until used) { val s = states[i]!!; if (s.layer == layer) return s }
        if (used == states.size) states = states.copyOf(used * 2)
        return LayerState(layer).also { states[used++] = it }
    }

    /** Номер пересчёта слоя: меняется, когда меняется содержимое буфера [delta]. */
    fun stamp(layer: Int): Long { for (i in 0 until used) { val s = states[i]!!; if (s.layer == layer) return s.stamp }; return 0L }

    /** Забыть слои, которых нет в [keep] (удалённые слои, закрытый проект). */
    fun clear() { states = arrayOfNulls(4); used = 0 }

    /**
     * ΔV слоя [layer] (сетка из [count] вершин) на кадре [frame] или null, если ни один контроллер не действует
     * (нет привязанных, нет ключей форм, формы записаны под другую сетку).
     */
    fun delta(pads: List<ParamPad>, layer: Int, count: Int, frame: Float): FloatArray? {
        if (count <= 0 || pads.isEmpty()) return null
        // сколько контроллеров действуют на этот слой
        var n = 0
        for (i in pads.indices) if (activeTarget(pads[i], layer, count) != null) n++
        if (n == 0) return null
        val s = state(layer)
        if (s.memoPads.size < n) { s.memoPads = arrayOfNulls(n * 2); s.memoU = FloatArray(n * 2); s.memoV = FloatArray(n * 2); s.memoN = -1 }
        // мемо: те же контроллеры (по ссылке) и те же значения осей - буфер уже готов
        var same = s.memoN == n && s.memoCount == count
        var j = 0
        for (i in pads.indices) {
            val p = pads[i]
            if (activeTarget(p, layer, count) == null) continue
            val u = p.x.valueAt(frame); val v = p.y.valueAt(frame)
            if (same && (s.memoPads[j] !== p || s.memoU[j] != u || s.memoV[j] != v)) same = false
            s.memoPads[j] = p; s.memoU[j] = u; s.memoV[j] = v
            j++
        }
        if (same) return if (s.has) s.sum else null
        s.memoN = n; s.memoCount = count
        computeCount++
        if (s.sum.size != count * 2) s.sum = FloatArray(count * 2) else java.util.Arrays.fill(s.sum, 0f)
        var has = false
        for (k in 0 until n) has = accumulate(s, s.memoPads[k]!!, s.memoU[k], s.memoV[k], count) || has
        s.has = has
        s.stamp = ++clock
        return if (has) s.sum else null
    }

    private fun accumulate(s: LayerState, p: ParamPad, u: Float, v: Float, count: Int): Boolean {
        val t = activeTarget(p, s.layer, count) ?: return false
        val nx = p.x.nodes; val ny = p.y.nodes; val nn = nx * ny
        if (nn > ParamPad.MAX_NODES) return false
        // веса - по узлам, где форма есть именно у этого слоя: слой без формы в узле берёт её от своих соседних ключей
        for (i in 0 until nn) s.keyed[i] = t.shape(i)?.let { it.size >= count * 2 } == true
        if (!ParamPadMath.weights(nx, ny, s.keyed, u, v, s.w)) return false
        val out = s.sum; val len = count * 2
        for (i in 0 until nn) {
            val wi = s.w[i]
            if (wi == 0f) continue
            val sh = t.shape(i) ?: continue
            for (k in 0 until len) {
                val d = sh[k]
                if (d == d) out[k] += wi * d   // NaN в форме (повреждённый файл) не портит сетку
            }
        }
        return true
    }

    private val xfBuf = FloatArray(PadXf.SIZE)
    private val xfW = FloatArray(ParamPad.MAX_NODES)
    private val xfKeyed = BooleanArray(ParamPad.MAX_NODES)

    /**
     * 0.8.12: сумма трансформаций (Δx, Δy, ln sx, ln sy, Δθ) всех контроллеров слоя [layer] на кадре [frame] - в общий
     * буфер (без выделений памяти: вызывается на каждый узел сцены каждого кадра) или null, если трансформаций нет.
     * Буфер меняется следующим вызовом. Веса - те же w_k(u, v), что у форм сетки (по узлам с трансформацией слоя).
     */
    fun xform(pads: List<ParamPad>, layer: Int, frame: Float): FloatArray? {
        if (pads.isEmpty()) return null
        var has = false
        for (i in pads.indices) {
            val p = pads[i]
            val t = xfTarget(p, layer) ?: continue
            if (!has) java.util.Arrays.fill(xfBuf, 0f)
            if (addXf(p, t, p.x.valueAt(frame), p.y.valueAt(frame), xfKeyed, xfW, xfBuf)) has = true
        }
        return if (has) xfBuf else null
    }

    companion object {
        /** Привязанный слой [layer] контроллера [p], если его формы действуют на сетку из [count] вершин. */
        fun activeTarget(p: ParamPad, layer: Int, count: Int): PadTarget? {
            val t = p.target(layer) ?: return null
            return if (t.fits(count) && t.keyedCount > 0) t else null
        }

        /** ΔV слоя [layer] контроллера в точке (u, v) в новый массив (вне горячего пути: ADD KEY, экспорт, тесты). */
        fun deltaOf(p: ParamPad, layer: Int, u: Float, v: Float, count: Int): FloatArray {
            val out = FloatArray(count * 2)
            val t = activeTarget(p, layer, count) ?: return out
            val nx = p.x.nodes; val ny = p.y.nodes
            val keyed = BooleanArray(nx * ny) { t.shape(it)?.let { s -> s.size >= count * 2 } == true }
            val w = FloatArray(nx * ny)
            if (!ParamPadMath.weights(nx, ny, keyed, u, v, w)) return out
            for (i in 0 until nx * ny) {
                val wi = w[i]; if (wi == 0f) continue
                val sh = t.shape(i) ?: continue
                for (k in 0 until count * 2) { val d = sh[k]; if (d == d) out[k] += wi * d }
            }
            return out
        }

        /** 0.8.12: привязанный слой [layer] контроллера [p], если у него есть трансформации узлов. */
        fun xfTarget(p: ParamPad, layer: Int): PadTarget? = p.target(layer)?.takeIf { it.xfCount > 0 }

        private fun addXf(p: ParamPad, t: PadTarget, u: Float, v: Float, keyed: BooleanArray, w: FloatArray, out: FloatArray): Boolean {
            val nx = p.x.nodes; val ny = p.y.nodes; val nn = nx * ny
            if (nn > keyed.size || nn > w.size) return false
            for (i in 0 until nn) keyed[i] = t.xform(i) != null
            if (!ParamPadMath.weights(nx, ny, keyed, u, v, w)) return false
            for (i in 0 until nn) {
                val wi = w[i]; if (wi == 0f) continue
                val xf = t.xform(i) ?: continue
                for (c in 0 until PadXf.SIZE) { val d = xf[c]; if (d == d) out[c] += wi * d }
            }
            return true
        }

        /** 0.8.12: трансформация слоя [layer] контроллера в точке (u, v) в новый массив (нули - нет трансформаций). */
        fun xformOf(p: ParamPad, layer: Int, u: Float, v: Float): FloatArray {
            val out = FloatArray(PadXf.SIZE)
            val t = xfTarget(p, layer) ?: return out
            val nn = p.nodeCount
            addXf(p, t, u, v, BooleanArray(nn), FloatArray(nn), out)
            return out
        }

        /** 0.8.12: сумма трансформаций контроллеров слоя на кадре в новый массив или null (экспорт - свой поток). */
        fun xformSum(pads: List<ParamPad>, layer: Int, frame: Float): FloatArray? {
            var out: FloatArray? = null
            for (p in pads) {
                if (xfTarget(p, layer) == null) continue
                val d = xformOf(p, layer, p.x.valueAt(frame), p.y.valueAt(frame))
                val o = out ?: FloatArray(PadXf.SIZE).also { out = it }
                for (c in 0 until PadXf.SIZE) o[c] += d[c]
            }
            return out
        }

        /** ΔV первого привязанного слоя (совместимость с одним слоем). */
        fun deltaOf(p: ParamPad, u: Float, v: Float, count: Int): FloatArray = deltaOf(p, p.layer, u, v, count)

        /** Сумма ΔV всех контроллеров слоя на кадре в новый массив или null (экспорт - свой поток, без общих буферов). */
        fun sumOf(pads: List<ParamPad>, layer: Int, count: Int, frame: Float): FloatArray? {
            var out: FloatArray? = null
            for (p in pads) {
                if (activeTarget(p, layer, count) == null) continue
                val d = deltaOf(p, layer, p.x.valueAt(frame), p.y.valueAt(frame), count)
                val o = out ?: FloatArray(count * 2).also { out = it }
                for (k in d.indices) o[k] += d[k]
            }
            return out
        }
    }
}

/**
 * Начало правки формы: смещения вершин слоя (ручные в base и дорожки ключей) в момент выбора узла. ADD KEY берёт
 * разницу «сейчас − начало» (правка инструментами Mesh), переносит её в форму узла и возвращает вершины слоя к началу -
 * правка не удваивается (V = V0 + ΔV), анимация других слоёв не трогается.
 *
 * 0.8.9: вместе с вершинами запоминаются смещения пинов слоя (губа, оттянутая пинами, - тоже правка формы). Раньше
 * ADD KEY видел только вершины: форма ключа выходила нулевой, а изгиб пинами оставался на слое навсегда - точка
 * контроллера ничего не анимировала. Теперь в форму идёт итоговая (видимая) сетка, пины возвращаются к началу.
 */
class PadEditRef private constructor(
    val layer: Int,
    val mesh: Mesh,
    private val base: Array<com.vibetoon.domain.render.LayerTransform?>,
    private val tracks: Array<AnimationTrack?>,
    private val pinBase: Array<com.vibetoon.domain.render.LayerTransform?> = arrayOfNulls(PuppetMath.MAX_PINS),
    private val pinTracks: Array<AnimationTrack?> = arrayOfNulls(PuppetMath.MAX_PINS)
) {
    /** Правка с начала: сейчас − начало, 2 числа на вершину (на кадре [frame]). */
    fun edit(frame: Int, fx: Boolean, nowBase: Map<Int, com.vibetoon.domain.render.LayerTransform>, nowAnim: Animation): FloatArray {
        val out = FloatArray(mesh.count * 2)
        for (k in 0 until mesh.count) diff(MeshMath.vertexId(layer, k), base[k], tracks[k], frame, fx, nowBase, nowAnim, out, k)
        return out
    }

    /** 0.8.9: правка пинов с начала (сейчас − начало), 2 числа на пин, [count] пинов. */
    fun pinEdit(count: Int, frame: Int, fx: Boolean, nowBase: Map<Int, com.vibetoon.domain.render.LayerTransform>, nowAnim: Animation): FloatArray {
        val n = count.coerceIn(0, PuppetMath.MAX_PINS)
        val out = FloatArray(n * 2)
        for (k in 0 until n) diff(PuppetMath.pinId(layer, k), pinBase[k], pinTracks[k], frame, fx, nowBase, nowAnim, out, k)
        return out
    }

    private fun diff(id: Int, b0: com.vibetoon.domain.render.LayerTransform?, t0: AnimationTrack?, frame: Int, fx: Boolean,
                     nowBase: Map<Int, com.vibetoon.domain.render.LayerTransform>, nowAnim: Animation, out: FloatArray, k: Int) {
        var dx = (nowBase[id]?.dx ?: 0f) - (b0?.dx ?: 0f)
        var dy = (nowBase[id]?.dy ?: 0f) - (b0?.dy ?: 0f)
        if (fx) {
            nowAnim.tracks[id]?.evaluate(frame)?.let { dx += it.dx; dy += it.dy }
            t0?.evaluate(frame)?.let { dx -= it.dx; dy -= it.dy }
        }
        out[k * 2] = if (dx.isNaN()) 0f else dx
        out[k * 2 + 1] = if (dy.isNaN()) 0f else dy
    }

    /**
     * Есть ли незаписанная правка (вершины или [pinCount] пинов сдвинуты с начала правки). 0.8.10: без выделений памяти и
     * с ранним выходом - вызывается подсказкой панели после каждой сборки сцены; нетронутые смещения (тот же объект в
     * base и та же дорожка) не вычисляются вовсе.
     */
    fun hasEdit(pinCount: Int, frame: Int, fx: Boolean, nowBase: Map<Int, com.vibetoon.domain.render.LayerTransform>, nowAnim: Animation): Boolean {
        for (k in 0 until mesh.count) if (moved(MeshMath.vertexId(layer, k), base[k], tracks[k], frame, fx, nowBase, nowAnim)) return true
        val n = pinCount.coerceIn(0, PuppetMath.MAX_PINS)
        for (k in 0 until n) if (moved(PuppetMath.pinId(layer, k), pinBase[k], pinTracks[k], frame, fx, nowBase, nowAnim)) return true
        return false
    }

    private fun moved(id: Int, b0: com.vibetoon.domain.render.LayerTransform?, t0: AnimationTrack?, frame: Int, fx: Boolean,
                      nowBase: Map<Int, com.vibetoon.domain.render.LayerTransform>, nowAnim: Animation): Boolean {
        val b = nowBase[id]
        val t = if (fx) nowAnim.tracks[id] else null
        if (b === b0 && (!fx || t === t0)) return false
        var dx = (b?.dx ?: 0f) - (b0?.dx ?: 0f)
        var dy = (b?.dy ?: 0f) - (b0?.dy ?: 0f)
        if (fx && t !== t0) {
            t?.evaluate(frame)?.let { dx += it.dx; dy += it.dy }
            t0?.evaluate(frame)?.let { dx -= it.dx; dy -= it.dy }
        }
        return (dx == dx && kotlin.math.abs(dx) > EDIT_EPS) || (dy == dy && kotlin.math.abs(dy) > EDIT_EPS)
    }

    /**
     * 0.8.10: та же точка начала правки для новой сетки слоя с тем же числом вершин (удаление треугольников, правка
     * связей): смещения вершин хранятся по номеру вершины, поэтому начало правки остаётся верным. Другое число вершин - null.
     */
    fun rebind(m: Mesh): PadEditRef? = when {
        m === mesh -> this
        m.count != mesh.count -> null
        else -> PadEditRef(layer, m, base, tracks, pinBase, pinTracks)
    }

    /** Вернуть вершины и пины слоя к началу правки: [base] меняется на месте, возвращается анимация с прежними дорожками. */
    fun restore(base: MutableMap<Int, com.vibetoon.domain.render.LayerTransform>, anim: Animation): Animation {
        var tracksOut: HashMap<Int, AnimationTrack>? = null
        fun back(id: Int, b: com.vibetoon.domain.render.LayerTransform?, old: AnimationTrack?) {
            if (b == null) base.remove(id) else base[id] = b
            val cur = anim.tracks[id]
            if (cur !== old) {
                val m = tracksOut ?: HashMap(anim.tracks).also { tracksOut = it }
                if (old == null) m.remove(id) else m[id] = old
            }
        }
        for (k in 0 until mesh.count) back(MeshMath.vertexId(layer, k), this.base[k], tracks[k])
        for (k in 0 until PuppetMath.MAX_PINS) back(PuppetMath.pinId(layer, k), pinBase[k], pinTracks[k])
        return tracksOut?.let { anim.copy(tracks = it) } ?: anim
    }

    companion object {
        /** Меньше этого сдвиг вершины/пина (доли слоя) - не правка. */
        const val EDIT_EPS = 1e-5f

        fun capture(layer: Int, mesh: Mesh, base: Map<Int, com.vibetoon.domain.render.LayerTransform>, anim: Animation): PadEditRef =
            PadEditRef(layer, mesh, Array(mesh.count) { base[MeshMath.vertexId(layer, it)] }, Array(mesh.count) { anim.tracks[MeshMath.vertexId(layer, it)] },
                Array(PuppetMath.MAX_PINS) { base[PuppetMath.pinId(layer, it)] }, Array(PuppetMath.MAX_PINS) { anim.tracks[PuppetMath.pinId(layer, it)] })

        /**
         * 0.8.9: правка формы с учётом пинов - разница ИТОГОВОЙ сетки (вершины + деформация пинов/пути) «сейчас» и «в
         * начале правки» при той же добавке контроллера [pad] на узле. [own] - свои смещения вершин сейчас (base + ключи),
         * [edit] - их правка с начала; [pinOff] - смещения пинов сейчас, [pinEdit] - их правка. Без пинов или если пины не
         * двигались и сетка та же - ровно [edit] (как в 0.8.8). Нечисловое - 0.
         */
        fun visibleEdit(mesh: Mesh, own: FloatArray, edit: FloatArray, pad: FloatArray, pins: List<Pin>, pinOff: FloatArray, pinEdit: FloatArray,
                        w: Float, h: Float, scaleX: Float = 1f, scaleY: Float = 1f): FloatArray {
            val len = mesh.count * 2
            if (pins.isEmpty() || own.size < len || edit.size < len || pad.size < len || pinOff.size < pins.size * 2 || pinEdit.size < pins.size * 2) return edit
            val startV = FloatArray(len) { own[it] - edit[it] }
            val startP = FloatArray(pins.size * 2) { pinOff[it] - pinEdit[it] }
            // 0.8.14: пины решаются на своей сетке слоя, форма контроллера [pad] складывается сверху (PadPins.compose) -
            // она одинакова в «сейчас» и «в начале» и в разнице сокращается: правка = PIN(сейчас) − PIN(начало)
            val now = PuppetMath.addTo(mesh, own, pins, pinOff, w, h, scaleX, scaleY)
            val start = PuppetMath.addTo(mesh, startV, pins, startP, w, h, scaleX, scaleY)
            return FloatArray(len) { k -> (now[k] - start[k]).let { if (it.isFinite()) it else 0f } }
        }
    }
}

/**
 * Начало правки формы для всех привязанных слоёв контроллера сразу (рот: губы, зубы, кожа...): ADD KEY берёт правку
 * каждого слоя и возвращает все слои к началу. Слои без сетки и удалённые слои просто не входят в набор.
 */
class PadEditSet(val refs: List<PadEditRef>) {
    fun ref(layer: Int): PadEditRef? { for (r in refs) if (r.layer == layer) return r; return null }

    /**
     * 0.8.10: привести набор к текущим сеткам [meshes] (все слои с сеткой на этом рисунке), не теряя незаписанную правку:
     *  - та же сетка - начало правки остаётся;
     *  - новая сетка с тем же числом вершин - то же начало ([PadEditRef.rebind]);
     *  - новый слой с сеткой или другое число вершин - начало = сейчас (правка с этого момента попадёт в ключ);
     *  - слоя больше нет - убирается.
     * Ничего не изменилось - возвращается тот же объект (дешёвая проверка на каждую сборку сцены).
     */
    fun sync(meshes: List<Pair<Int, Mesh>>, base: Map<Int, com.vibetoon.domain.render.LayerTransform>, anim: Animation): PadEditSet {
        if (meshes.size == refs.size) {
            var same = true
            for (i in meshes.indices) { val r = refs[i]; if (r.layer != meshes[i].first || r.mesh !== meshes[i].second) { same = false; break } }
            if (same) return this
        }
        return PadEditSet(meshes.map { (l, m) -> ref(l)?.rebind(m) ?: PadEditRef.capture(l, m, base, anim) })
    }

    /** Новое начало правки только для слоёв [layers] (после «ADD KEY только для слоя»); у остальных правка сохраняется. */
    fun recaptured(layers: Set<Int>, base: Map<Int, com.vibetoon.domain.render.LayerTransform>, anim: Animation): PadEditSet =
        PadEditSet(refs.map { r -> if (r.layer in layers) PadEditRef.capture(r.layer, r.mesh, base, anim) else r })

    companion object {
        /** [meshes] - привязанные слои, у которых сейчас есть сетка (по порядку контроллера). */
        fun capture(meshes: List<Pair<Int, Mesh>>, base: Map<Int, com.vibetoon.domain.render.LayerTransform>, anim: Animation): PadEditSet =
            PadEditSet(meshes.map { (l, m) -> PadEditRef.capture(l, m, base, anim) })
    }
}
